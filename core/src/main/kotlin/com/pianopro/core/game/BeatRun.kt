package com.pianopro.core.game

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** Una pantalla de un juego al compás. */
abstract class BeatLevel(val number: Int, val speed: GameSpeed, /** Tandas de notas, con un respiro entre una y otra. */ val phrases: Int, /** Lo que dura cada nota. */ val step: Double, val bpm: Double) {
    val id get() = number
    /** Trae algo nuevo. */
    val fresh get() = speed == GameSpeed.LENTA
    /** Notas de cada tanda: siempre queda al menos un pulso para respirar. */
    val notesPerPhrase = (7 / step).toInt().let { if (step < 1) it - 1 else it }
    /** Notas de cada tanda que se perdonan. */
    val slack = if (step < 1) 3 else 1
}

/** Una nota de la partida, o varias a la vez: [rels] son los semitonos desde la nota de abajo de la mano, y [hold], las que se mantienen apretadas mientras tanto. */
open class Beat(val index: Int, val phrase: Int, val at: Double, val first: Boolean, val last: Boolean, val rels: List<Int>, val hold: List<Int> = emptyList()) {
    var solved: Double? = null; internal set
    var hit = false; internal set
    /** Mano y nota de las que ya se han tocado. */ internal val down = HashSet<Pair<Int, Int>>()
    val judged get() = solved != null || hit
}

/**
 * Las reglas de los juegos en los que se toca al compás: cada nota tiene su momento, y hay un margen antes y después. Van por tandas, con un
 * respiro entre una y otra. En cada tanda se perdona algún fallo; si hay más, se pierde la tanda, y con tres se acaba la partida.
 * Una tecla equivocada no cuenta si la buena llega a tiempo.
 */
abstract class BeatRun<B : Beat>(val level: BeatLevel, calm: Double, val hand: ScaleHand, /** Nota de abajo de cada mano. */ private val right: Int, private val left: Int, val beats: List<B>) : GameRun {
    enum class State { JUGANDO, GANADA, PERDIDA }

    override val bpm = level.bpm * calm
    val end = INTRO + level.phrases * PHRASE
    /** Cuánto se puede adelantar o retrasar cada nota, en pulsos. */
    val window = 0.45 * level.step
    private val showAll = level.fresh

    var state = State.JUGANDO; private set
    final override var beat = 0.0; private set
    /** Tandas que se han perdido. */ val falls = ArrayList<Int>()
    /** Notas hechas. */ var hits = 0; private set
    var slipAt = NEVER; private set
    var fallAt = NEVER; private set
    private var judged = 0
    /** Teclas apretadas ahora mismo. */ private val held = HashSet<Int>()
    private var overAt = Double.MAX_VALUE
    private var help = false
    /** Por mano: a cuánto está de su sitio, en octavas. Se decide con la primera nota. */
    private val shift = arrayOfNulls<Int>(2)
    private val lags = ArrayList<Double>()
    private val uneven = ArrayList<Double>()
    override val missed = LinkedHashSet<String>()
    private val cues = ArrayList<Pair<GameCue, Double>>()
    private val lanes = when (hand) { ScaleHand.DERECHA -> listOf(1); ScaleHand.IZQUIERDA -> listOf(0); ScaleHand.DOS -> listOf(0, 1) }

    /** La nota a la que toca llegar. */
    val target: B? get() = if (state == State.JUGANDO) beats.getOrNull(judged) else null
    /** Se ha soltado la tecla que había que mantener. */
    var looseAt = NEVER; private set
    override val won get() = state == State.GANADA
    override val over get() = beat >= overAt
    override val stars get() = if (!won) 0 else max(1, 3 - falls.size)
    /** De 0 a 100, lo parejas que han salido las notas. */
    val evenness: Int? get() = if (uneven.size < 2) null else (100 * (1 - uneven.average())).toInt().coerceIn(0, 100)
    override val keysToShow: Map<Int, Int> get() = target?.takeIf { (help || showAll) && it.at - beat < 2 }?.let { keys(it) }.orEmpty()
    override fun takeCues() = cues.toList().also { cues.clear() }

    /** Dónde está una nota en cada mano: 1, la derecha; 0, la izquierda. */
    private fun home(lane: Int, rel: Int) = (if (lane == 1) right else left) + rel
    /** Las teclas de una nota, con su dedo: las que se tocan y las que se mantienen. */
    abstract fun keys(b: B): Map<Int, Int>
    /** Cómo se llama lo que se ha resistido. */
    protected abstract fun missName(b: B): String

    override fun keyDown(pitch: Int, at: Double) {
        held += pitch
        if (state != State.JUGANDO) return
        settle(at)
        val p = target ?: return
        if (at < p.at - window) return
        // De las que faltan, la que está en su sitio; si la mano aún no ha tocado, vale en cualquier octava y manda la más cercana
        val best = lanes.flatMap { l -> p.rels.map { l to it } }.filter { it !in p.down }.filter { (l, r) ->
            val d = pitch - home(l, r); val s = shift[l]
            if (s != null) d == s else d % 12 == 0 && lanes.none { o -> o != l && shift[o] != null && p.rels.any { home(o, it) + shift[o]!! == pitch } }
        }.minByOrNull { (l, r) -> abs(pitch - home(l, r)) }
        if (best == null) { if (p.hold.none { (pitch - right - it) % 12 == 0 }) { slipAt = at; return } }
        else { shift[best.first] = pitch - home(best.first, best.second); p.down += best }
        if (p.down.size < lanes.size * p.rels.size) return
        if (lanes.any { l -> p.hold.any { home(l, it) + (shift[l] ?: 0) !in held } }) { looseAt = at; return }
        p.solved = at; hits++; help = false; lags += at - p.at; judged++; if (p.last) finish(p, at)
    }
    override fun keyUp(pitch: Int, at: Double) { held -= pitch }
    override fun alreadyDown(pitches: Set<Int>) { held.clear(); held += pitches }

    /** Da por falladas las que ya no llegan. */
    private fun settle(b: Double) {
        while (state == State.JUGANDO) {
            val p = beats.getOrNull(judged) ?: return
            if (b <= p.at + window) return
            p.hit = true; help = true; judged++; shift.fill(null)
            missed += missName(p)
            if (beats.count { it.phrase == p.phrase && it.hit } == level.slack + 1) {
                falls += p.phrase; fallAt = b
                if (falls.size >= LIMIT) { state = State.PERDIDA; overAt = b + 4; cues += GameCue.DERROTA to b; return }
                cues += GameCue.GOLPE to b
            }
            if (p.last) finish(p, b)
        }
    }

    private fun finish(p: B, b: Double) {
        if (lags.size >= 4) { val gaps = lags.zipWithNext { x, y -> (y - x) / level.step }; uneven += min(1.0, sqrt(gaps.sumOf { it * it } / gaps.size)) }
        lags.clear(); shift.fill(null)
        if (p.phrase !in falls) cues += (if (beats.none { it.phrase == p.phrase && it.hit }) GameCue.SALTO else GameCue.HUESO) to ceil(b - 1e-6)
    }

    override fun update(b: Double) {
        if (b <= beat) return
        beat = b; settle(b)
        if (state == State.JUGANDO && b >= end) { state = State.GANADA; overAt = end + 9; cues += GameCue.VICTORIA to max(end + 1, b) }
    }

    companion object {
        const val INTRO = 6.0; const val PHRASE = 8.0; const val LIMIT = 3; const val NEVER = -100.0
    }
}
