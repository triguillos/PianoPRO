package com.pianopro.core.game

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Una partida de «Corre, Hator». Hator corre por los tejados al compás de la música: cada plataforma es una nota, y hay que tocarla justo
 * cuando llega a ella. Las notas seguidas son escalones; los saltos, huecos entre tejados, más anchos cuanto más grande el salto.
 *
 * Va por carreras cortas, con un respiro entre una y otra. En cada una se perdona algún tropiezo; si hay más, Hator se cae de esa carrera.
 * Con tres caídas se acaba. Una tecla equivocada no cuenta si la buena llega a tiempo.
 */
class CorreRun(val level: CorreLevel, val calm: Double = 1.0, val hand: ScaleHand = ScaleHand.DERECHA, rnd: Random = Random.Default) : GameRun {
    enum class State { JUGANDO, GANADA, PERDIDA }

    /** Una plataforma. [from] es de qué nota se viene (la misma, si empieza la carrera). */
    class Pad(val index: Int, val phrase: Int, val note: Int, val from: Int, val at: Double, val first: Boolean, val last: Boolean) {
        var solved: Double? = null; internal set
        var hit = false; internal set
        internal val down = HashSet<Int>()
        val judged get() = solved != null || hit
    }

    val place = level.place
    override val bpm = level.bpm * calm
    val pads: List<Pad> = buildList {
        var last = -1
        for (f in 0 until level.phrases) {
            val notes = ArrayList<Int>()
            while (notes.size < level.notesPerPhrase) {
                // La primera carrera empieza por lo que se acaba de explicar
                val opts = place.cells.filter { it[0] != (notes.lastOrNull() ?: last) && (notes.isEmpty() || place.interval(notes.last(), it[0]) <= place.widest) }
                notes += if (isEmpty() && notes.isEmpty()) place.cells[0] else opts.random(rnd)
            }
            while (notes.size > level.notesPerPhrase) notes.removeAt(notes.lastIndex)
            // La última acaba en casa
            if (f == level.phrases - 1 && notes[notes.size - 2] != 0 && place.interval(notes[notes.size - 2], 0) <= place.widest) notes[notes.lastIndex] = 0
            for ((i, n) in notes.withIndex()) add(Pad(size, f, n, if (i == 0) n else notes[i - 1], INTRO + f * PHRASE + i * level.step, i == 0, i == notes.lastIndex))
            last = notes.last()
        }
    }
    val end = INTRO + level.phrases * PHRASE
    /** Cuánto se puede adelantar o retrasar cada nota, en pulsos. */
    val window = 0.45 * level.step

    var state = State.JUGANDO; private set
    override var beat = 0.0; private set
    /** Carreras de las que se ha caído. */ val falls = ArrayList<Int>()
    var bones = 0; private set
    var slipAt = NEVER; private set
    var fallAt = NEVER; private set
    private var judged = 0
    private var overAt = Double.MAX_VALUE
    private var help = false
    /** Por mano: a cuánto está de su sitio, en octavas. Se decide con la primera nota. */
    private val shift = arrayOfNulls<Int>(2)
    private val lags = ArrayList<Double>()
    private val uneven = ArrayList<Double>()
    override val missed = LinkedHashSet<String>()
    private val cues = ArrayList<Pair<GameCue, Double>>()
    private val lanes = when (hand) { ScaleHand.DERECHA -> listOf(1); ScaleHand.IZQUIERDA -> listOf(0); ScaleHand.DOS -> listOf(0, 1) }

    /** La plataforma a la que toca llegar. */
    val target: Pad? get() = if (state == State.JUGANDO) pads.getOrNull(judged) else null
    override val won get() = state == State.GANADA
    override val over get() = beat >= overAt
    override val stars get() = if (!won) 0 else max(1, 3 - falls.size)
    /** De 0 a 100, lo parejas que han salido las notas. */
    val evenness: Int? get() = if (uneven.size < 2) null else (100 * (1 - uneven.average())).toInt().coerceIn(0, 100)
    override val keysToShow: Map<Int, Int> get() = target?.takeIf { (help || level.fresh) && it.at - beat < 2 }?.let { place.keys(it.note, hand) }.orEmpty()
    override fun takeCues() = cues.toList().also { cues.clear() }

    override fun keyDown(pitch: Int, at: Double) {
        if (state != State.JUGANDO) return
        settle(at)
        val p = target ?: return
        if (at < p.at - window) return
        val rel = place.rel[p.note]
        fun home(l: Int) = (if (l == 1) place.right else place.left) + rel
        val lane = lanes.firstOrNull { it !in p.down && shift[it] == pitch - home(it) }
            ?: lanes.firstOrNull { l -> l !in p.down && shift[l] == null && Math.floorMod(pitch - home(l), 12) == 0 && lanes.none { o -> o != l && shift[o] != null && home(o) + shift[o]!! == pitch } }
        // Primera nota a dos manos: cada tecla, a la mano que le pega
        val best = if (lane != null && shift[lane] == null && lanes.size == 2) lanes.filter { it !in p.down && shift[it] == null }.minBy { abs(pitch - home(it)) } else lane
        if (best == null) { slipAt = at; return }
        shift[best] = pitch - home(best); p.down += best
        if (p.down.size == lanes.size) { p.solved = at; bones++; help = false; lags += at - p.at; judged++; if (p.last) finish(p, at) }
    }
    override fun keyUp(pitch: Int, at: Double) {}

    /** Da por falladas las que ya no llegan. */
    private fun settle(b: Double) {
        while (state == State.JUGANDO) {
            val p = pads.getOrNull(judged) ?: return
            if (b <= p.at + window) return
            p.hit = true; help = true; judged++; shift.fill(null)
            missed += if (p.first) place.names[p.note] else "${RunPlace.INTERVALS[place.interval(p.from, p.note)]} ${place.names[p.from]}–${place.names[p.note]}"
            if (pads.count { it.phrase == p.phrase && it.hit } == level.slack + 1) {
                falls += p.phrase; fallAt = b
                if (falls.size >= LIMIT) { state = State.PERDIDA; overAt = b + 4; cues += GameCue.DERROTA to b; return }
                cues += GameCue.GOLPE to b
            }
            if (p.last) finish(p, b)
        }
    }

    private fun finish(p: Pad, b: Double) {
        if (lags.size >= 4) { val gaps = lags.zipWithNext { x, y -> (y - x) / level.step }; uneven += min(1.0, sqrt(gaps.sumOf { it * it } / gaps.size)) }
        lags.clear(); shift.fill(null)
        if (p.phrase !in falls) cues += (if (pads.none { it.phrase == p.phrase && it.hit }) GameCue.SALTO else GameCue.HUESO) to ceil(b - 1e-6)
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
