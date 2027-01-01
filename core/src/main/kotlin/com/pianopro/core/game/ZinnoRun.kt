package com.pianopro.core.game

import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/**
 * Una partida de una pantalla. No sabe nada de la tablet: se le dice en qué pulso va la música y qué teclas se tocan.
 *
 * Cada acorde tiene su tramo de música: al empezar, la armonía cambia a ese acorde y Zinno tira algo; al acabar, le llega a Hathor.
 * Si el acorde se toca dentro del tramo, lo salta en el siguiente pulso. Así, se toque cuando se toque, suena con la música.
 * [calm] (0 a 1) baja la velocidad cuando la pantalla se resiste.
 */
class ZinnoRun(val level: ZinnoLevel, val calm: Double = 1.0, val hands: GameHands = GameHands.UNA, rnd: Random = Random.Default) : GameRun {
    enum class State { JUGANDO, SUBIENDO, GANADA, PERDIDA }

    class Throw(val index: Int, val chord: GameChord, /** Dónde se pide (null = donde sea). */ val octave: Int?, val from: Double, val until: Double, val target: Double, val kind: ZinnoSprites.Rolling) {
        /** Pulso en que se cruza con Hathor. */ var meet = until; internal set
        var solved: Double? = null; internal set
        var hit = false; internal set
        internal var bendAt = from; internal var bendU = 0.0
        /** Cuánto lleva de su viaje, de 0 (en la mano de Zinno) a 1 (a los pies de Hathor). */
        fun trip(beat: Double) = if (beat >= meet) 1.0 else bendU + (1 - bendU) * ((beat - bendAt) / (meet - bendAt)).coerceIn(0.0, 1.0)
    }

    override val bpm = level.bpm * calm
    val beatsPerChord = level.beatsPerChord
    private val places = level.places(rnd)
    val throws: List<Throw> = level.order(rnd).mapIndexed { i, c ->
        val a = INTRO + i * beatsPerChord.toDouble()
        Throw(i, c, places[i], a, a + beatsPerChord, ZinnoPath.target(i, level.length), ZinnoSprites.Rolling.entries[(i + level.id) % 2])
    }
    val end = INTRO + throws.size * beatsPerChord.toDouble()

    var state = State.JUGANDO; private set
    var bones = MAX_BONES; private set
    var hits = 0; private set
    var streak = 0; private set
    override var beat = 0.0; private set
    /** Último golpe, y último intento equivocado (para que el cartel lo diga). */
    var hitAt = NEVER; private set
    var wrongAt = NEVER; private set
    var wrongWhy = ChordEar.Verdict.OTRO; private set
    /** Pulso en que acabó, ganada o perdida. */
    var overAt = Double.MAX_VALUE; private set
    /** Los acordes que han fallado, para practicarlos. */
    override val missed = LinkedHashSet<String>()
    private val helped = HashSet<String>()
    private val seen = HashMap<String, Int>()

    val ear = ChordEar()
    private val cues = ArrayList<Pair<GameCue, Double>>()
    private var index = -1
    private var judged = 0
    private var walkS0 = 0.0; private var walkS1 = 0.0; private var walkB0 = 0.0; private var walkB1 = 0.0

    /** El acorde que se pide ahora (null en la entrada y al final). */
    val now: Throw? get() = throws.getOrNull(index)
    val next: Throw? get() = throws.getOrNull(index + 1)
    override val stars get() = if (state != State.GANADA) 0 else when (hits) { 0 -> 3; 1 -> 2; else -> 1 }
    /** Se enseñan las teclas: las dos primeras veces de un acorde recién aprendido, y tras fallarlo hasta que sale. */
    val hint: Boolean get() = now?.let { it.solved == null && (it.chord.symbol in helped || (seen[it.chord.symbol] ?: 0) <= 2 && level.fresh.any { f -> f.symbol == it.chord.symbol }) } == true
    override val won get() = state == State.GANADA
    override val keysToShow get() = if (hint) now?.let { it.chord.fingering(it.octave, hands) }.orEmpty() else emptyMap()
    override val over get() = beat >= overAt

    /** Lo que tiene que sonar desde la última vez, con su pulso. */
    override fun takeCues(): List<Pair<GameCue, Double>> = cues.toList().also { cues.clear() }

    /** Dónde está Hathor en el recorrido. */
    fun hathorAt(b: Double = beat): Double = if (walkB1 <= walkB0) walkS1 else walkS0 + (walkS1 - walkS0) * ((b - walkB0) / (walkB1 - walkB0)).coerceIn(0.0, 1.0)
    fun walking(b: Double = beat) = b < walkB1 && walkS0 != walkS1
    private fun walk(to: Double, from: Double, until: Double) { walkS0 = hathorAt(from); walkS1 = to; walkB0 = from; walkB1 = until }

    override fun keyDown(pitch: Int, at: Double) {
        ear.down(pitch, at); check(at)
        val n = now ?: return
        if (state != State.JUGANDO || n.solved != null || at < n.from) return
        val why = ear.judge(n.chord, n.from - EARLY, n.octave, hands)
        if (why != ChordEar.Verdict.NADA && why != ChordEar.Verdict.BIEN) { wrongAt = at; wrongWhy = why }
    }
    override fun keyUp(pitch: Int, at: Double) { ear.up(pitch); check(at) }

    private fun check(at: Double) {
        if (state != State.JUGANDO) return
        // Justo al cambiar de acorde todavía vale el anterior, si no se tocó
        for (t in listOfNotNull(throws.getOrNull(judged), now).distinct()) {
            if (t.solved != null || t.hit || at < t.from || at > t.until + GRACE || !ear.plays(t.chord, t.from - EARLY, t.octave, hands)) continue
            solve(t, at); return
        }
    }

    private fun solve(t: Throw, at: Double) {
        t.solved = at
        val u = t.trip(at)
        t.meet = max(min(ceil(at + 0.4), t.until), at + 0.15)
        t.bendAt = at; t.bendU = u
        if (hathorAt(at) != t.target && t.index == index) walk(t.target, at, t.meet)
        helped -= t.chord.symbol
        streak++
        cues += GameCue.ACIERTO to at
        cues += GameCue.SALTO to t.meet
        if (streak % BONUS == 0 && bones < MAX_BONES) { bones++; cues += GameCue.HUESO to t.meet + 1 }
    }

    /** Avanza la partida hasta el pulso [b]. */
    override fun update(b: Double) {
        if (b <= beat) return
        beat = b
        if (state == State.JUGANDO) {
            // El golpe del anterior, antes de abrir el siguiente
            while (judged < throws.size) {
                val t = throws[judged]
                if (t.solved == null && b < t.until + GRACE) break
                if (t.solved != null && b < t.meet) break
                if (t.solved == null) hit(t, b)
                judged++
                if (state != State.JUGANDO) return
            }
            while (index + 1 < throws.size && b >= throws[index + 1].from) {
                index++
                val t = throws[index]
                seen.merge(t.chord.symbol, 1, Int::plus)
                walk(t.target, t.from, t.from + beatsPerChord * 0.4)
            }
            check(b)
            if (judged >= throws.size && b >= end + 1) { state = State.SUBIENDO; index = throws.size; walk(ZinnoPath.LENGTH, b, end + 5); cues += GameCue.VICTORIA to end + 1 + CADENCE }
        }
        if (state == State.SUBIENDO && b >= end + 5) { state = State.GANADA; overAt = end + 11 }
    }

    private fun hit(t: Throw, b: Double) {
        t.hit = true; hits++; streak = 0; bones--; hitAt = b
        missed += t.chord.symbol; helped += t.chord.symbol
        if (bones <= 0) { state = State.PERDIDA; overAt = b + 4; cues += GameCue.DERROTA to b } else cues += GameCue.GOLPE to b
    }

    companion object {
        const val INTRO = 4.0
        const val MAX_BONES = 3
        /** Aciertos seguidos que devuelven un hueso. */ const val BONUS = 4
        /** Pulsos de margen: tocar un pelo tarde, o adelantarse un poco al cambio de acorde. */
        const val GRACE = 0.3; const val EARLY = 0.6
        const val NEVER = -100.0
        /** La cadencia final empieza al acabar el último acorde y resuelve en la tónica a los dos pulsos. */
        const val CADENCE = 1.0
    }
}
