package com.pianopro.core.audio

import java.nio.ShortBuffer
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow

/**
 * Grabaciones del piano (ver tools/piano_muestras.py): una nota de cada tres teclas, con varias capas de fuerza.
 * [pcm] = todas las muestras seguidas, estéreo intercalado de 16 bits; puede ser un fichero mapeado en memoria.
 */
class PianoBank private constructor(val zones: List<Zone>, val rate: Int, val pcm: ShortBuffer) {
    /** [start] y [frames] en muestras estéreo; [velHi] = última fuerza con la que suena esta capa. */
    class Zone(val key: Int, val velHi: Int, val start: Int, val frames: Int, val gain: Float)

    private val table: Array<List<Zone>> = Array(128) { k ->
        val nearest = zones.minByOrNull { abs(it.key - k) }!!.key
        zones.filter { it.key == nearest }.sortedBy { it.velHi }
    }

    fun zoneFor(key: Int, vel: Int): Zone = table[key.coerceIn(0, 127)].let { l -> l.firstOrNull { vel <= it.velHi } ?: l.last() }

    /** Cabecera del índice: frecuencia, posición del chasquido de sincronía y muestras estéreo que tiene que haber. */
    class Header(val rate: Int, val sync: Int, val frames: Int)

    companion object {
        fun header(index: String): Header {
            val h = index.lineSequence().first().trim().split(' ')
            require(h.size == 4 && h[0] == "PIANO1") { "Índice del piano no válido" }
            return Header(h[1].toInt(), h[2].toInt(), h[3].toInt())
        }

        /** Lee el índice y comprueba que [pcm] está completo y alineado (si no, las notas empezarían a destiempo). */
        fun read(index: String, pcm: ShortBuffer): PianoBank {
            val h = header(index)
            require(pcm.limit() / 2 >= h.frames) { "Faltan muestras del piano: ${pcm.limit() / 2} de ${h.frames}" }
            var best = 0; var at = -1
            for (i in 0 until h.sync * 2) { val a = abs(pcm.get(2 * i).toInt()); if (a > best) { best = a; at = i } }
            require(best > 8000 && abs(at - h.sync) < h.sync) { "No se encuentra la sincronía del piano" }
            val shift = at - h.sync
            val zones = index.lineSequence().drop(1).filter { it.isNotBlank() }.map { line ->
                val f = line.trim().split(' ')
                Zone(f[0].toInt(), f[1].toInt(), f[2].toInt() + shift, f[3].toInt(), f[4].toFloat())
            }.toList()
            require(zones.isNotEmpty() && zones.all { it.start > 0 && it.start + it.frames + 4 < pcm.limit() / 2 }) { "Índice del piano fuera de rango" }
            return PianoBank(zones, h.rate, pcm)
        }
    }
}

/**
 * Piano de la app con grabaciones de un piano de cola. Lógica pura (sin Android).
 * No es seguro entre hilos: salvo [bank], todo se llama desde el hilo de audio.
 */
class PianoSampler(private val rate: Int) {
    /** Grabaciones; mientras sea null, no hay piano (aún se están preparando). */
    @Volatile var bank: PianoBank? = null

    private class Voice(val key: Int, val zone: PianoBank.Zone, val bank: PianoBank, val inc: Double, val gain: Float) {
        var pos = 0.0
        var env = 1f
        var mul = 1f              // caída por muestra (1 = la nota suena libre)
        var held = true           // la tecla sigue pulsada
        var damped = false
        val done get() = env < 0.0003f || pos >= zone.frames - 1
    }

    private val voices = ArrayList<Voice>()
    private var pedal = false
    private val reverb = Reverb(rate)
    private var send = FloatArray(0)
    private var scratch = ShortArray(0)

    val active: Boolean get() = voices.isNotEmpty() || reverb.tail > 0
    val voiceCount: Int get() = voices.size

    private fun fall(seconds: Float) = exp(-1.0 / (seconds * rate)).toFloat()

    private fun damp(v: Voice, seconds: Float) { v.damped = true; v.mul = minOf(v.mul, fall(seconds)) }
    /** El apagador tarda algo más en parar las cuerdas graves. */
    private fun damper(key: Int) = 0.10f - 0.06f * ((key - 21) / 87f).coerceIn(0f, 1f)

    fun noteOn(key: Int, vel: Int) {
        val b = bank ?: return
        // La misma cuerda vuelve a sonar: lo anterior se apaga deprisa pero sin chasquido
        for (v in voices) if (v.key == key) { v.held = false; damp(v, 0.02f) }
        val free = voices.count { !it.damped }
        if (free >= MAX_VOICES) (voices.firstOrNull { !it.damped && !it.held } ?: voices.first { !it.damped }).let { it.held = false; damp(it, 0.008f) }
        val z = b.zoneFor(key, vel)
        val inc = 2.0.pow((key - z.key) / 12.0) * b.rate / rate
        voices += Voice(key, z, b, inc, z.gain * (vel.coerceIn(1, 127) / 127f).pow(1.4f) * LEVEL)
    }

    fun noteOff(key: Int) {
        for (v in voices) if (v.key == key && v.held) {
            v.held = false
            // Las teclas más agudas de un piano no tienen apagador
            if (!pedal && key < NO_DAMPER) damp(v, damper(key))
        }
    }

    fun setPedal(down: Boolean) {
        pedal = down
        if (!down) for (v in voices) if (!v.held && !v.damped && v.key < NO_DAMPER) damp(v, damper(v.key))
    }

    /** Calla todo (al parar): también las agudas sin apagador, y suelta el pedal. */
    fun allOff() {
        pedal = false
        for (v in voices) { v.held = false; if (!v.damped) damp(v, damper(v.key)) }
    }

    /** Suma [n] muestras en [l] y [r] (no borra lo que ya haya). */
    fun render(l: FloatArray, r: FloatArray, n: Int) {
        if (send.size < n) send = FloatArray(n)
        java.util.Arrays.fill(send, 0, n, 0f)
        for (v in voices) render(v, l, r, n)
        voices.removeAll { it.done }
        reverb.process(send, l, r, n, 0.2f)
    }

    private fun render(v: Voice, l: FloatArray, r: FloatArray, n: Int) {
        // Se copia de golpe el trozo que hace falta (leer muestra a muestra de un fichero mapeado es mucho más lento)
        val first = v.pos.toInt()
        val need = ((v.pos - first) + n * v.inc).toInt() + 4
        if (scratch.size < need * 2) scratch = ShortArray(need * 2)
        val s = scratch
        val from = v.zone.start + first - 1
        val have = minOf(need, v.bank.pcm.limit() / 2 - from)
        val view = v.bank.pcm.duplicate()
        view.position(from * 2)
        view.get(s, 0, have * 2)
        java.util.Arrays.fill(s, have * 2, need * 2, 0)
        var env = v.env
        val g = v.gain / 32768f
        var p = v.pos - first
        val last = v.zone.frames - 1 - first
        for (i in 0 until n) {
            val ip = p.toInt()
            if (ip >= last) break
            val f = (p - ip).toFloat()
            val a = g * env
            val o = 2 * ip
            val x = hermite(s[o].toFloat(), s[o + 2].toFloat(), s[o + 4].toFloat(), s[o + 6].toFloat(), f) * a
            val y = hermite(s[o + 1].toFloat(), s[o + 3].toFloat(), s[o + 5].toFloat(), s[o + 7].toFloat(), f) * a
            l[i] += x; r[i] += y; send[i] += (x + y) * 0.25f
            env *= v.mul
            p += v.inc
        }
        v.env = env
        v.pos += n * v.inc
    }

    /** Interpolación cúbica entre b y c. */
    private fun hermite(a: Float, b: Float, c: Float, d: Float, f: Float): Float {
        val c1 = 0.5f * (c - a)
        val c2 = a - 2.5f * b + 2f * c - 0.5f * d
        val c3 = 0.5f * (d - a) + 1.5f * (b - c)
        return ((c3 * f + c2) * f + c1) * f + b
    }

    companion object {
        const val MAX_VOICES = 48
        const val NO_DAMPER = 90
        private const val LEVEL = 1.25f
    }
}
