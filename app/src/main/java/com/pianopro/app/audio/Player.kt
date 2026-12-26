package com.pianopro.app.audio

import com.pianopro.app.midi.MidiController
import com.pianopro.core.model.HandSelection
import com.pianopro.core.model.Score
import com.pianopro.core.perform.PerfKind
import com.pianopro.core.perform.Mood
import com.pianopro.core.practice.MetroTurn
import com.pianopro.core.perform.Virtuoso
import com.pianopro.core.perform.VirtuosoPro
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class Output { ALTAVOZ, PIANO }

data class PlayState(val playing: Boolean = false, val pieceKey: String? = null, val beat: Double = 0.0)

/** Reproduce una partitura por el altavoz (sintetizador) o por el piano conectado por USB. */
class Player(private val synth: Synth, private val midi: MidiController) {
    private val _state = MutableStateFlow(PlayState())
    val state: StateFlow<PlayState> = _state
    private var job: Job? = null
    private var output = Output.ALTAVOZ
    /** Volumen de lo que toca la app (0.1-1): escala la fuerza (velocity) de cada nota, también en el piano. */
    @Volatile var volume: Float = 0.7f
    /** Lo que tarda en oírse por el altavoz lo que toca la app, en ms (0 = aún no se ha medido). */
    val outputDelayMs: Int get() = synth.outputDelayMs
    /** Pausa (de la playlist): congela la reproducción en el punto en que está y suelta las notas que suenan. */
    @Volatile var paused: Boolean = false

    private data class Ev(val ms: Double, val on: Boolean, val pitch: Int, val vel: Int)
    private companion object { const val PEDAL = -1; const val SOFT = -2 }
    /** Estilo y pianista de la última interpretación PRO (para enseñarlo en pantalla); null si no era PRO. */
    val virtuosoLabel = MutableStateFlow<String?>(null)
    /** Ánimo de la playlist: evoluciona de canción en canción mientras se toca seguida. */
    private var mood = Mood()

    /**
     * [virtuoso] = «Pianista virtuoso»: en vez de la lectura exacta del MIDI, una interpretación humana
     * (fraseo, rubato, matices, pedal e imprecisiones) que se sortea de nuevo cada vez.
     * [writtenPedal] = usa el pedal de [Score.pedal] (tutor): en el piano se pisa de verdad; en el altavoz, las notas siguen sonando.
     * [fromZero] = respeta el silencio inicial (la banda, que se cuenta desde tu entrada); si no, empieza en la primera nota.
     */
    fun play(scope: CoroutineScope, key: String, score: Score, out: Output, speed: Double, hands: HandSelection = HandSelection.BOTH, virtuoso: Boolean = false, vary: Boolean = false, fromZero: Boolean = false, writtenPedal: Boolean = false): Job {
        val previousLabel = virtuosoLabel.value
        stop()
        paused = false
        output = out
        val s = score.filterHands(hands).let { f -> if (f.backing.isEmpty()) f else f.copy(notes = f.notes + f.backing) }
        val first = s.notes.minOfOrNull { it.startBeat } ?: 0.0
        /** Prepara los sucesos (la interpretación del virtuoso tarda algo en calcularse: se hace fuera del hilo principal). */
        fun prepare(): Pair<List<Ev>, List<Pair<Double, Double>>> {
            val evs = ArrayList<Ev>()
            val beatTimes: List<Pair<Double, Double>>
            if (virtuoso) {
                // Normal = el pianista de siempre; PRO = entiende la forma, la armonía y el estilo (ver VirtuosoPro)
                var pro = com.pianopro.app.ui.UiPrefs.proConfig()
                // «Reiniciar» en la playlist: otro sorteo, y que no suene como la vez anterior. Si el estilo o el pianista
                // están en Automático (que siempre deducen lo mismo de la obra), se sortean entre los demás.
                if (vary && pro != null) {
                    val prevStyle = previousLabel?.let { l -> com.pianopro.core.perform.ProStyle.entries.firstOrNull { it != com.pianopro.core.perform.ProStyle.AUTO && l.startsWith(it.label) } }
                    val prevPianist = previousLabel?.substringAfter(" · ", "")
                    if (pro.style == com.pianopro.core.perform.ProStyle.AUTO)
                        pro = pro.copy(style = com.pianopro.core.perform.ProStyle.entries.filter { it != com.pianopro.core.perform.ProStyle.AUTO && it != prevStyle }.random())
                    if (pro.autoPianist)
                        pro = pro.copy(autoPianist = false, pianist = com.pianopro.core.perform.Pianists.all.filter { it.name != prevPianist }.random())
                    mood = Mood(kotlin.random.Random.nextDouble(-1.0, 1.0), kotlin.random.Random.nextDouble(-1.0, 1.0))
                }
                val plan = if (pro != null) {
                    if (vary) Unit else if (key == PlaylistMode.KEY) mood = mood.next() else mood = Mood()
                    VirtuosoPro.perform(s, speed, pedalOnInstrument = out == Output.PIANO, config = pro.copy(mood = mood))
                } else Virtuoso.perform(s, speed, pedalOnInstrument = out == Output.PIANO)
                virtuosoLabel.value = plan.label
                for (e in plan.events) evs += when (e.kind) {
                    PerfKind.ON -> Ev(e.ms, true, e.pitch, e.value)
                    PerfKind.OFF -> Ev(e.ms, false, e.pitch, 0)
                    PerfKind.PEDAL -> Ev(e.ms, false, PEDAL, e.value)
                    PerfKind.SOFT -> Ev(e.ms, false, SOFT, e.value)
                }
                beatTimes = plan.beatTimes
            } else {
                val offset = if (fromZero) 0.0 else s.beatToMs(first, speed)
                val spans = if (writtenPedal) s.pedal else emptyList()
                val onsets = if (spans.isEmpty() || out == Output.PIANO) emptyMap() else s.notes.groupBy({ it.pitch }, { it.startBeat }).mapValues { it.value.sorted() }
                for (n in s.notes) {
                    val on = s.beatToMs(n.startBeat, speed) - offset
                    var end = n.startBeat + n.durationBeats
                    // En el altavoz no hay pedal: la nota se alarga hasta que se levanta (o hasta que se repite la tecla)
                    if (out != Output.PIANO) spans.firstOrNull { end > it.startBeat && end < it.endBeat }?.let { p ->
                        end = minOf(p.endBeat, onsets[n.pitch]?.firstOrNull { it > n.startBeat + 1e-3 } ?: Double.MAX_VALUE)
                    }
                    val off = s.beatToMs(end, speed) - offset
                    evs += Ev(on, true, n.pitch, n.velocity)
                    evs += Ev(maxOf(on + 20, off - 5), false, n.pitch, 0)
                }
                if (out == Output.PIANO) for (p in spans) {
                    evs += Ev(s.beatToMs(p.startBeat, speed) - offset, false, PEDAL, 100)
                    evs += Ev(s.beatToMs(p.endBeat, speed) - offset, false, PEDAL, 0)
                }
                evs.sortWith(compareBy({ it.ms }, { if (it.on) 1 else 0 }))
                // Para la línea de reproducción: tiempos -> pulsos
                beatTimes = s.notes.map { it.startBeat }.distinct().sorted().map { it to s.beatToMs(it, speed) - offset }
            }
            if (!virtuoso) virtuosoLabel.value = null
            return evs to beatTimes
        }
        val usesPedal = (virtuoso || writtenPedal) && out == Output.PIANO
        job = scope.launch(Dispatchers.Default) {
            _state.value = PlayState(true, key, first)
            val (evs, beatTimes) = prepare()
            val t0 = System.nanoTime()
            var i = 0
            var pausedAt = 0L
            var pausedTotal = 0L
            try {
                while (isActive && i < evs.size) {
                    if (paused) {
                        if (pausedAt == 0L) {
                            pausedAt = System.nanoTime()
                            if (usesPedal) { midi.send(byteArrayOf(0xB0.toByte(), 64, 0)); midi.send(byteArrayOf(0xB0.toByte(), 67, 0)) }
                            allOff()   // en pausa no se queda ninguna nota sonando
                        }
                        delay(20); continue
                    }
                    if (pausedAt != 0L) { pausedTotal += System.nanoTime() - pausedAt; pausedAt = 0L }
                    val now = (System.nanoTime() - t0 - pausedTotal) / 1e6
                    while (i < evs.size && evs[i].ms <= now) {
                        val e = evs[i]
                        when {
                            e.pitch == PEDAL -> pedal(e.vel)
                            e.pitch == SOFT -> softPedal(e.vel)
                            e.on -> noteOn(e.pitch, e.vel)
                            else -> noteOff(e.pitch)
                        }
                        i++
                    }
                    _state.value = PlayState(true, key, beatAt(beatTimes, now))
                    delay(3)
                }
                delay(600)
            } finally {
                if (usesPedal) {   // que el piano no se quede con los pedales pisados
                    midi.send(byteArrayOf(0xB0.toByte(), 64, 0))
                    midi.send(byteArrayOf(0xB0.toByte(), 67, 0))
                }
                allOff()
                _state.value = PlayState(false, null, 0.0)
            }
        }
        return job!!
    }

    private fun beatAt(bt: List<Pair<Double, Double>>, ms: Double): Double {
        if (bt.isEmpty()) return 0.0
        var lo = 0; var hi = bt.size - 1
        if (ms <= bt[0].second) return bt[0].first
        if (ms >= bt[hi].second) return bt[hi].first
        while (hi - lo > 1) { val m = (lo + hi) / 2; if (bt[m].second <= ms) lo = m else hi = m }
        val f = (ms - bt[lo].second) / (bt[hi].second - bt[lo].second)
        return bt[lo].first + f * (bt[hi].first - bt[lo].first)
    }

    private fun noteOn(p: Int, v: Int) = noteOnTo(output, p, v)
    private fun noteOff(p: Int) = noteOffTo(output, p)
    private fun allOff() { synth.allOff(); if (output == Output.PIANO) midi.allNotesOff() }
    /** Pedal de resonancia (CC 64) en el piano conectado. */
    private fun pedal(v: Int) { if (output == Output.PIANO) midi.send(byteArrayOf(0xB0.toByte(), 64, v.coerceIn(0, 127).toByte())) }
    /** Pedal izquierdo, una corda (CC 67), que usa el modo PRO en los pianísimos. */
    private fun softPedal(v: Int) { if (output == Output.PIANO) midi.send(byteArrayOf(0xB0.toByte(), 67, v.coerceIn(0, 127).toByte())) }

    fun scaled(v: Int): Int = Math.round(v * volume).coerceIn(1, 127)
    /** Para el modo ensayo: tocar notas sueltas con el volumen elegido. */
    fun noteOnTo(out: Output, p: Int, v: Int) { val sv = scaled(v); if (out == Output.PIANO) midi.noteOn(p, sv) else synth.noteOn(p, sv) }
    /** Sin aplicar [volume]: para el autonivel del acompañamiento, que ya calcula la fuerza a partir de la tuya. */
    fun noteOnRawTo(out: Output, p: Int, v: Int) { val sv = v.coerceIn(1, 127); if (out == Output.PIANO) midi.noteOn(p, sv) else synth.noteOn(p, sv) }
    fun noteOffTo(out: Output, p: Int) { if (out == Output.PIANO) midi.noteOff(p) else synth.noteOff(p) }
    fun allOffTo(out: Output) { synth.allOff(); if (out == Output.PIANO) midi.allNotesOff() }

    fun stop() { job?.cancel(); job = null; paused = false }
}

/**
 * Clic del metrónomo: por el piano (notas muy agudas y cortas, que suenan en cualquier piano digital)
 * cuando está conectado y se ha elegido «Mi piano»; si no, por el altavoz.
 */
class Clicker(private val synth: Synth, private val midi: MidiController, private val player: Player) {
    @Volatile var toPiano: Boolean = false
    private val turn = MetroTurn.app
    /** Un metrónomo empieza o acaba de llevar el pulso (ver [MetroTurn]: solo suena uno a la vez). */
    fun take(owner: MetroTurn.Owner) = turn.take(owner)
    fun release(owner: MetroTurn.Owner) { turn.release(owner); com.pianopro.app.ui.VisualMetro.stop(owner) }

    /** Golpe del metrónomo [owner]: solo suena si le toca. [beatWhole] = lo que dura el pulso en redondas (0,25 = negra). */
    fun beat(owner: MetroTurn.Owner, accent: Boolean, periodMs: Double, beatWhole: Double) {
        if (!turn.mayClick(owner)) return
        click(accent)
        com.pianopro.app.ui.VisualMetro.beat(owner, periodMs, accent, beatWhole)
    }

    /**
     * Clic suelto (también para probar el sonido en los ajustes); los metrónomos usan [beat].
     * [accent] = primer pulso del compás. Con «Tono simple» todos los clics suenan igual.
     * El volumen sale de Ajustes del metrónomo (0 = sin sonido; 100 % = el volumen de siempre; hasta 200 %).
     */
    fun click(accent: Boolean) {
        val prefs = com.pianopro.app.ui.UiPrefs
        val gain = prefs.metroVolume / 100f
        if (gain <= 0f) return
        val a = accent && prefs.metroAccentTone
        val sound = MetroSound.byId(prefs.metroSound)
        if (toPiano && midi.canSend.value && sound != MetroSound.APP) {
            val ch = sound.channel
            val p = if (a) sound.accentNote else sound.note
            midi.noteOnCh(ch, p, Math.round((if (a) 70 else 50) * gain * sound.boost).coerceIn(1, 127))
            Thread { runCatching { Thread.sleep(40) }; midi.noteOffCh(ch, p) }.start()
        } else synth.click(a, gain)
    }
}

/**
 * Sonido del clic cuando suena por el piano. Los de percusión van por el canal 10 de MIDI (el de batería):
 * si el piano no tiene batería, pueden no sonar o sonar como nota de piano; por eso se pueden probar todos.
 */
enum class MetroSound(val id: String, val label: String, val channel: Int, val note: Int, val accentNote: Int, val boost: Float = 1f) {
    AGUDO("agudo", "Notas agudas", 0, 103, 108),
    METRONOMO("metronomo", "Metrónomo", 9, 33, 34, 1.4f),
    MADERA("madera", "Madera", 9, 77, 76, 1.3f),
    CLAVES("claves", "Claves", 9, 75, 75, 1.3f),
    BAQUETA("baqueta", "Baqueta", 9, 37, 37, 1.3f),
    APP("app", "Altavoz de la app", 0, 0, 0);
    companion object { fun byId(id: String?) = entries.firstOrNull { it.id == id } ?: AGUDO }
}

/** Metrónomo libre (el de la tarjeta Metrónomo). Se calla mientras marca el pulso el del ejercicio o el común. */
class Metronome(private val clicker: Clicker) {
    private var job: Job? = null
    val running: Boolean get() = job != null
    fun start(scope: CoroutineScope, bpm: Double, beatsPerBar: Int) {
        stop()
        clicker.take(MetroTurn.Owner.FREE)
        job = scope.launch(Dispatchers.Default) {
            val period = 60000.0 / bpm
            // Reloj con pausa: en la pausa del ensayo el metrónomo se congela y sigue desde el mismo punto del pulso.
            val clock = com.pianopro.app.practice.PauseClock
            val t0 = clock.nanos()
            var n = 0L
            while (isActive) {
                clock.awaitRunning()
                clicker.beat(MetroTurn.Owner.FREE, n % beatsPerBar == 0L, period, 0.25)
                n++
                val target = t0 + (n * period * 1e6).toLong()
                while (isActive) {
                    val wait = (target - clock.nanos()) / 1_000_000
                    if (wait <= 0) break
                    delay(if (clock.isPausedNow) 20 else minOf(wait, 20))
                }
            }
        }
    }
    fun stop() { if (job == null) return; job?.cancel(); job = null; clicker.release(MetroTurn.Owner.FREE) }
}
