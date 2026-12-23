package com.pianopro.app.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.pianopro.app.debug.DebugLog
import com.pianopro.core.audio.LoadedInstrument
import com.pianopro.core.audio.Orchestra
import com.pianopro.core.audio.PianoBank
import com.pianopro.core.audio.PianoSampler
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tanh

/**
 * Sintetizador de la app: el piano (grabaciones de un piano de cola, ver [PianoSampler] y [PianoSamples]) y, encima,
 * el modo orquesta (instrumentos de muestras y sintetizados, ver core/audio/Orchestra).
 * Mientras las grabaciones no están listas (el primer arranque), el piano suena con unas tablas de onda sencillas.
 * Sale en estéreo: cada nota se coloca según su tecla, graves a la izquierda y agudos a la derecha, como en el piano.
 * Funciona en un hilo propio con AudioTrack; se detiene solo tras un rato de silencio (salvo en el modo orquesta).
 */
class Synth(nativeRate: Int = 48000, nativeBurst: Int = 192) {
    /** Frecuencia nativa de la salida: si coincide, Android usa la vía rápida de audio (sin remuestrear, menos retraso). */
    private val rate = if (nativeRate in 22050..96000) nativeRate else 48000
    /** Tamaño de bloque = ráfaga nativa del dispositivo (unos 2-5 ms). */
    private val burst = if (nativeBurst in 32..1024) nativeBurst else 192
    private val tableSize = 2048
    private val soft = FloatArray(tableSize)
    private val bright = FloatArray(tableSize)

    private sealed class Cmd {
        data class On(val p: Int, val v: Int, val click: Boolean, val gain: Float = 1f) : Cmd(); data class Off(val p: Int) : Cmd(); object AllOff : Cmd()
        data class Pedal(val down: Boolean) : Cmd()
        data class OrchOn(val p: Int, val v: Int) : Cmd(); data class OrchOff(val p: Int) : Cmd(); data class OrchPedal(val down: Boolean) : Cmd()
        data class OrchSet(val inst: LoadedInstrument?) : Cmd(); data class OrchTranspose(val semis: Int) : Cmd(); data class OrchWidth(val w: Float) : Cmd()
        data class AccOn(val p: Int, val v: Int) : Cmd(); data class AccOff(val p: Int) : Cmd(); data class AccSet(val inst: LoadedInstrument?) : Cmd(); object AccAllOff : Cmd()
    }
    private val queue = ConcurrentLinkedQueue<Cmd>()

    private class Voice(val pitch: Int, val inc: Double, var amp: Float, val decay: Float, val mix: Float, val click: Boolean, val gl: Float, val gr: Float) {
        var phase = 0.0; var env = 0f; var attack = true; var releasing = false; var killed = false
    }
    private val voices = ArrayList<Voice>()
    @Volatile private var thread: Thread? = null
    /** Generación del hilo de audio: si un hilo se queda colgado (p. ej. dentro de write() con el USB atascado), se abandona y se crea otro. */
    @Volatile private var generation = 0
    /** Momento (nanoTime) en que el hilo de audio terminó de escribir su último bloque. */
    @Volatile private var lastWriteNanos = 0L
    @Volatile private var inWrite = false
    @Volatile private var currentTrack: AudioTrack? = null
    /** Espera antes de abrir la salida nueva: deja que Android cierre del todo la salida USB anterior (pasa a reposo a los ~3 s sin pistas). */
    @Volatile private var openDelayMs = 0L
    private var watchdog: Thread? = null
    /** Solo un hilo a la vez calcula sonido (por si al sustituir un hilo el viejo aún estaba a mitad de bloque). */
    private val renderLock = java.util.concurrent.locks.ReentrantLock()
    private val piano = PianoSampler(rate)
    /** Pone las grabaciones del piano (cuando terminan de prepararse). */
    fun setPiano(bank: PianoBank) { piano.bank = bank }
    private val orchestra = Orchestra(rate)
    /** Segundo instrumento, para el acompañador (suena a la vez que el del modo orquesta, con su propio volumen). */
    private val accomp = Orchestra(rate)
    /** Volumen del acompañador cuando suena por la app (0-1). */
    @Volatile var accompVolume = 0.7f

    /** Modo orquesta activo: búfer de audio corto (menos retraso al tocar) y el hilo no se para. */
    @Volatile var liveMode = false
        set(v) { field = v; if (v) ensureRunning() }
    /** Volumen del modo orquesta (0-1). */
    @Volatile var orchestraVolume = 0.8f
    /** Retraso aproximado del búfer de audio en ms (para mostrarlo en el modo orquesta). */
    @Volatile var latencyMs = 0
        private set
    /** Pide cerrar y volver a abrir la salida de audio (por si el USB se ha quedado colgado). */
    @Volatile private var restartRequested = false
    private var crashes = 0
    fun restartAudio() { restartRequested = true; ensureRunning() }
    /** Abre una salida de audio nueva aunque el hilo anterior esté colgado (al entrar en el modo orquesta y con «Reiniciar sonido»). */
    fun forceNewOutput(reason: String, standby: Boolean) = replaceThread(reason, standby)

    /**
     * Cierra la salida de audio y abre otra. Con [standby], espera unos segundos entre medias para que Android cierre también
     * la conexión de audio USB con el piano (si esa conexión se queda colgada, una pista nueva sola no la arregla).
     */
    @Synchronized private fun replaceThread(reason: String, standby: Boolean) {
        DebugLog.log("audio", "Salida de audio nueva: $reason${if (standby) " (con pausa para reiniciar el USB)" else ""}")
        generation++                       // el hilo anterior verá que ya no es el suyo y se cerrará
        // pause() hace que un write() bloqueado vuelva enseguida; el propio hilo viejo libera luego su pista
        runCatching { currentTrack?.pause() }
        currentTrack = null
        thread = null
        crashes = 0
        openDelayMs = if (standby) 3500L else 0L
        ensureRunning()
    }

    /** Vigilante: si el hilo de audio lleva más de medio segundo sin poder escribir, se sustituye por otro con una salida nueva. */
    @Synchronized private fun ensureWatchdog() {
        if (watchdog != null) return
        watchdog = Thread({
            while (true) {
                runCatching { Thread.sleep(250) }
                val t = thread ?: continue
                val stuck = (System.nanoTime() - lastWriteNanos) / 1_000_000
                if (t.isAlive && lastWriteNanos != 0L && stuck > 400 && inWrite) {
                    DebugLog.log("audio", "La salida de audio lleva $stuck ms sin aceptar sonido")
                    lastWriteNanos = System.nanoTime() + 4_000_000_000L
                    replaceThread("salida atascada", standby = true)
                }
            }
        }, "PianoPRO-audio-vigilante").apply { isDaemon = true; start() }
    }

    init {
        for (i in 0 until tableSize) {
            val x = 2 * PI * i / tableSize
            soft[i] = (sin(x) + 0.45 * sin(2 * x) + 0.2 * sin(3 * x) + 0.08 * sin(4 * x)).toFloat() / 1.6f
            var b = 0.0
            for (h in 1..9) b += sin(h * x) / h.toDouble().pow(1.1) * (if (h == 1) 1.0 else 0.8)
            bright[i] = (b / 2.4).toFloat()
        }
    }

    fun noteOn(pitch: Int, velocity: Int) { queue += Cmd.On(pitch, velocity, false); ensureRunning() }
    fun noteOff(pitch: Int) { queue += Cmd.Off(pitch) }
    /** Pedal de resonancia del piano de la app ([allOff] lo suelta). */
    fun pedal(down: Boolean) { queue += Cmd.Pedal(down) }
    /** Clic del metrónomo: [gain] multiplica su volumen (1 = el de siempre). */
    fun click(accent: Boolean, gain: Float = 1f) { queue += Cmd.On(if (accent) 100 else 93, if (accent) 110 else 80, true, gain); ensureRunning() }
    fun allOff() { queue += Cmd.AllOff }

    // ---- modo orquesta
    fun orchestraNoteOn(pitch: Int, velocity: Int) { queue += Cmd.OrchOn(pitch, velocity); ensureRunning() }
    fun orchestraNoteOff(pitch: Int) { queue += Cmd.OrchOff(pitch) }
    fun orchestraPedal(down: Boolean) { queue += Cmd.OrchPedal(down) }
    fun setInstrument(inst: LoadedInstrument?) { queue += Cmd.OrchSet(inst); ensureRunning() }
    fun setTranspose(semis: Int) { queue += Cmd.OrchTranspose(semis) }
    fun setStereoWidth(w: Float) { queue += Cmd.OrchWidth(w) }

    // ---- acompañador (instrumento propio; suena tal cual, sin transponer)
    fun accompNoteOn(pitch: Int, velocity: Int) { queue += Cmd.AccOn(pitch, velocity); ensureRunning() }
    fun accompNoteOff(pitch: Int) { queue += Cmd.AccOff(pitch) }
    fun setAccompInstrument(inst: LoadedInstrument?) { queue += Cmd.AccSet(inst); ensureRunning() }
    fun accompAllOff() { queue += Cmd.AccAllOff }

    @Synchronized private fun ensureRunning() {
        if (thread != null) return
        ensureWatchdog()
        val gen = generation
        lastWriteNanos = System.nanoTime()
        thread = Thread({ run(gen) }, "PianoPRO-synth-$gen").apply { priority = Thread.MAX_PRIORITY; start() }
    }

    /** Ganancias izquierda/derecha del sonido de piano según la tecla (más suave que en el modo orquesta). */
    private fun keyGains(p: Int): Pair<Float, Float> {
        val pan = ((p - 64.5f) / 43.5f * 0.6f).coerceIn(-1f, 1f)
        val a = (pan + 1f) * (PI / 4).toFloat()
        return cos(a) * 1.4142f to sin(a) * 1.4142f
    }

    private fun run(gen: Int) {
        val delay = openDelayMs
        if (delay > 0) { openDelayMs = 0; runCatching { Thread.sleep(delay) }; lastWriteNanos = System.nanoTime() }
        if (gen != generation) return
        val minBuf = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT)
        val track = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
            .setAudioFormat(AudioFormat.Builder().setSampleRate(rate).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build())
            .setBufferSizeInBytes(maxOf(minBuf * 2, 4096 * 4))   // capacidad con margen; en el modo orquesta solo se usa una parte
            .setTransferMode(AudioTrack.MODE_STREAM)
            .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
            .build()
        // Bloques pequeños (un cuarto de ráfaga): las notas que llegan se empiezan a oír antes
        val block = (burst / 4).coerceIn(48, 256)
        val capacity = track.bufferCapacityInFrames
        // Búfer adaptativo en el modo orquesta: empieza corto y crece solo si hay cortes (como el ajuste de latencia de Oboe)
        // En el modo orquesta el búfer empieza en una sola ráfaga del dispositivo (lo mínimo posible) y crece solo si hay cortes
        var liveFrames = maxOf(burst * 2, block * 4)
        var applied = -1
        var lastWant = -1
        var underruns = track.underrunCount
        currentTrack = track
        track.play()
        var lastHead = 0L
        val out = ShortArray(block * 2)
        val bl = FloatArray(block); val br = FloatArray(block)
        var idle = 0
        val attackStep = 1f / (0.004f * rate)
        var crashed = false
        // Estadísticas para el registro: cada 5 s con notas, cuántas y el pico de salida (para saber si la app suena)
        var statNotes = 0; var statPeak = 0f; var statFrames = 0; var lastFaults = 0
        DebugLog.log("audio", "Salida abierta: $rate Hz, bloque $block, capacidad $capacity, ruta ${runCatching { track.routedDevice?.productName }.getOrNull()}")
        try {
            while (true) {
                if (gen != generation) { DebugLog.log("audio", "Hilo de audio antiguo ($gen) cerrado"); break }
                if (restartRequested) { restartRequested = false; DebugLog.log("audio", "Reinicio de la salida pedido"); break }
                renderLock.lock()
                try {
                if (gen != generation) break
                while (true) {
                    when (val c = queue.poll() ?: break) {
                        is Cmd.On -> if (!c.click && piano.bank != null) { piano.noteOn(c.p, c.v); statNotes++ } else {
                            // Sin cortes bruscos (que suenan como un «pet»): la voz que se sustituye se apaga en unos milisegundos.
                            voices.forEach { if (it.pitch == c.p && !it.click && !c.click) it.killed = true }
                            if (voices.count { !it.killed } > 24) voices.firstOrNull { !it.killed }?.killed = true
                            if (voices.size > 64) voices.removeAt(0)
                            val f = 440.0 * 2.0.pow((c.p - 69) / 12.0)
                            val tau = if (c.click) 0.025 else (2.8 * 2.0.pow(-(c.p - 48) / 20.0)).coerceIn(0.35, 5.0)
                            val vel = c.v / 127f
                            val (gl, gr) = if (c.click) 1f to 1f else keyGains(c.p)
                            voices += Voice(c.p, f * tableSize / rate, (if (c.click) 0.14f * c.gain else 0.22f) * vel.pow(1.6f), exp(-1.0 / (tau * rate)).toFloat(), vel.coerceIn(0f, 1f), c.click, gl, gr)
                        }
                        is Cmd.Off -> voices.forEach { if (it.pitch == c.p && !it.click) it.releasing = true }.also { piano.noteOff(c.p) }
                        Cmd.AllOff -> { voices.forEach { it.releasing = true }; piano.allOff() }
                        is Cmd.Pedal -> piano.setPedal(c.down)
                        is Cmd.OrchOn -> { orchestra.noteOn(c.p, c.v); statNotes++ }
                        is Cmd.OrchOff -> orchestra.noteOff(c.p)
                        is Cmd.OrchPedal -> orchestra.setPedal(c.down)
                        is Cmd.OrchSet -> orchestra.setInstrument(c.inst)
                        is Cmd.OrchTranspose -> orchestra.transpose = c.semis
                        is Cmd.OrchWidth -> orchestra.panWidth = c.w
                        is Cmd.AccOn -> { accomp.noteOn(c.p, c.v); statNotes++ }
                        is Cmd.AccOff -> accomp.noteOff(c.p)
                        is Cmd.AccSet -> { accomp.setInstrument(c.inst); accomp.transpose = 0; accomp.panWidth = 0.5f }
                        Cmd.AccAllOff -> accomp.allOff()
                    }
                }
                // Tamaño del búfer según el modo
                val want = if (liveMode) liveFrames.coerceAtMost(capacity) else capacity
                if (want != lastWant) { runCatching { track.bufferSizeInFrames = want }; applied = track.bufferSizeInFrames; lastWant = want }
                if (liveMode) {
                    val u = track.underrunCount
                    if (u > underruns) { liveFrames = (liveFrames + block).coerceAtMost(capacity); underruns = u; com.pianopro.app.debug.DebugLog.log("audio", "Cortes de audio: búfer a $liveFrames muestras") }
                }
                latencyMs = applied.coerceAtLeast(block) * 1000 / rate

                val relDecay = exp(-1.0 / (0.07 * rate)).toFloat()
                val killDecay = exp(-1.0 / (0.006 * rate)).toFloat()
                for (i in 0 until block) {
                    var sl = 0f; var sr = 0f
                    for (v in voices) {
                        if (v.attack) { v.env += attackStep; if (v.env >= 1f) { v.env = 1f; v.attack = false } }
                        else v.env *= if (v.killed) killDecay else if (v.releasing) relDecay else v.decay
                        if (v.killed && v.attack) { v.attack = false }
                        val idx = v.phase.toInt() and (tableSize - 1)
                        val w = if (v.click) soft[idx] else soft[idx] * (1 - v.mix) + bright[idx] * v.mix
                        val s = w * v.amp * v.env
                        sl += s * v.gl; sr += s * v.gr
                        v.phase += v.inc
                        if (v.phase >= tableSize) v.phase -= tableSize
                    }
                    bl[i] = sl; br[i] = sr
                }
                voices.removeAll { !it.attack && it.env < 0.0005f }
                if (piano.active) piano.render(bl, br, block)
                orchestra.gain = orchestraVolume
                if (orchestra.active) orchestra.render(bl, br, block)
                accomp.gain = accompVolume
                if (accomp.active) accomp.render(bl, br, block)
                for (i in 0 until block) {
                    // Volumen general más bajo y limitador suave: varias notas a la vez ya no saturan (no «petan»).
                    val a = bl[i]; val b = br[i]
                    if (a > statPeak) statPeak = a; if (-a > statPeak) statPeak = -a
                    out[2 * i] = (tanh(a * 0.55) * 30000).toInt().toShort()
                    out[2 * i + 1] = (tanh(b * 0.55) * 30000).toInt().toShort()
                }
                } finally { renderLock.unlock() }
                if (gen != generation) break      // por si se ha sustituido este hilo mientras calculaba
                inWrite = true
                val written = track.write(out, 0, out.size)
                inWrite = false
                if (gen != generation) break
                lastWriteNanos = System.nanoTime()
                if (written < 0) { DebugLog.log("audio", "La salida de audio ha fallado ($written): se vuelve a abrir"); break }
                if (orchestra.faults != lastFaults) { lastFaults = orchestra.faults; DebugLog.log("audio", "Orquesta: valor no válido en el sonido, reiniciado (${orchestra.faults})") }
                statFrames += block
                if (statFrames >= rate * 5) {
                    val head = track.playbackHeadPosition.toLong() and 0xFFFFFFFFL
                    if (statNotes > 0) DebugLog.log("audio", "Sonido: $statNotes notas, pico ${"%.2f".format(statPeak)}, búfer ${latencyMs} ms, cortes ${track.underrunCount}, reproducido ${(head - lastHead) * 1000 / rate} ms de 5000, ruta ${runCatching { track.routedDevice?.productName }.getOrNull()}")
                    lastHead = head
                    statNotes = 0; statPeak = 0f; statFrames = 0
                }
                if (voices.isEmpty() && queue.isEmpty() && !piano.active && !orchestra.active && !accomp.active && !liveMode) {
                    idle += block
                    // Se para tras 60 s de silencio (arrancar el audio a menudo también puede sonar a «pet»); con el cerrojo para no perder una nota que llegue justo ahora.
                    if (idle > rate * 60) { var exit = false; synchronized(this) { if (queue.isEmpty() && !liveMode) { thread = null; exit = true } }; if (exit) break }
                } else idle = 0
            }
        } catch (t: Throwable) {
            android.util.Log.e("PianoPRO", "Sintetizador", t)
            DebugLog.log("audio", "Sintetizador: $t")
            crashed = true
        } finally {
            runCatching { track.pause(); track.flush() }; runCatching { track.stop() }; runCatching { track.release() }
            if (currentTrack === track) currentTrack = null
            if (gen != generation) return      // hilo abandonado: no toca nada más (ya hay otro hilo con su propia salida)
            voices.clear()
            synchronized(this) { if (thread === Thread.currentThread()) thread = null }
            // Tras un fallo se reintenta unas pocas veces (para no quedarse mudo), sin entrar en un bucle sin fin
            if (crashed) crashes++
            if ((!crashed || crashes <= 3) && (queue.isNotEmpty() || liveMode)) ensureRunning()
        }
    }
}
