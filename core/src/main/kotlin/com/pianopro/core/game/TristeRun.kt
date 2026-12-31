package com.pianopro.core.game

import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Una partida de «Triste». Cae un trozo de escala y hay que tocarlo, nota a nota y en orden, antes de que llegue abajo. Si sale, encaja;
 * con la fila completa, la fila se va y Zinno se alegra un poco. Si no, queda un hueco y la fila se queda ahí, ocupando sitio.
 *
 * Los trozos de una fila son seguidos: al terminar uno se puede seguir con el siguiente sin esperar, y así sale la escala entera. Una nota
 * equivocada por trozo se perdona; a la segunda, el trozo se empieza otra vez.
 */
class TristeRun(val level: TristeLevel, val calm: Double = 1.0, val hand: ScaleHand = ScaleHand.DERECHA, rnd: Random = Random.Default) : GameRun {
    enum class State { JUGANDO, GANADA, PERDIDA }

    class Piece(val index: Int, val row: Int, /** Columnas, en el orden en que se tocan. */ val cols: List<Int>, val from: Double, val until: Double, /** Último de su fila. */ val last: Boolean, lanes: Int) {
        val up get() = cols.first() < cols.last()
        /** Una por mano: dónde se está tocando y por qué nota va. */
        internal val lanes = List(lanes) { Lane() }
        /** Notas hechas (a dos manos, las que llevan las dos). */
        val done get() = lanes.minOf { it.k }
        var solved: Double? = null; internal set
        var hit = false; internal set
        /** Pulso en que se posa. */ var land = until; internal set
        internal var slips = 0
    }
    internal class Lane { var base = -1; var k = 0; val times = ArrayList<Double>(); fun reset() { base = -1; k = 0; times.clear() } }

    private val scale = level.scale
    override val bpm = level.bpm * calm
    val pieces: List<Piece> = buildList {
        val parts = level.pieces(hand); var t = INTRO; var ups = 0; var downs = 0
        for (r in 0 until level.rows) {
            // Primero sube; luego sube o baja, sin repetir más de dos veces. En la lenta, dos y dos
            val up = when { level.speed == GameSpeed.LENTA -> r < level.rows / 2; r == 0 || downs == 2 -> true; ups == 2 -> false; else -> rnd.nextBoolean() }
            if (up) { ups++; downs = 0 } else { downs++; ups = 0 }
            val order = if (up) parts.map { it.toList() } else parts.reversed().map { it.reversed().toList() }
            for ((i, c) in order.withIndex()) { add(Piece(size, r, c, t, t + level.beatsPerPiece, i == order.lastIndex, if (hand == ScaleHand.DOS) 2 else 1)); t += level.beatsPerPiece }
        }
    }
    val end = pieces.last().until

    var state = State.JUGANDO; private set
    override var beat = 0.0; private set
    /** Filas con huecos, de abajo arriba: qué columnas tienen bloque. */
    val broken = ArrayList<Set<Int>>()
    var spoiled = 0; private set
    var cleared = 0; private set
    /** La última fila completa, y cuándo se fue. */ var clearAt = NEVER; private set
    var hitAt = NEVER; private set
    var slipAt = NEVER; private set
    private var streak = 0
    private var overAt = Double.MAX_VALUE
    private var index = -1
    private var judged = 0
    private var help = false
    private val uneven = ArrayList<Double>()
    override val missed = LinkedHashSet<String>()
    private val cues = ArrayList<Pair<GameCue, Double>>()

    /** El trozo que está cayendo. */
    val now: Piece? get() = pieces.getOrNull(index)
    val next: Piece? get() = pieces.getOrNull(index + 1)
    /** El que se está tocando: el primero sin hacer. */
    val playing: Piece? get() = pieces.drop(max(0, judged)).firstOrNull { it.solved == null && !it.hit }?.takeIf { it.index <= index || open(it, beat) }
    override val won get() = state == State.GANADA
    override val stars get() = if (!won) 0 else when (spoiled) { 0 -> 3; 1 -> 2; else -> 1 }
    override val over get() = beat >= overAt
    /** De 0 a 100, lo parejas que han salido las notas. Null si no hay bastantes para saberlo. */
    val evenness: Int? get() = if (uneven.size < 3) null else (100 * (1 - uneven.average())).toInt().coerceIn(0, 100)
    /** Lo contento que está Zinno, de 0 a 1. */
    val mood get() = if (won) 1.0 else cleared.toDouble() / level.rows

    /** Se enseñan las teclas en las dos primeras filas de una escala nueva, y tras un fallo hasta que sale. */
    override val keysToShow: Map<Int, Int> get() {
        val p = if (state == State.JUGANDO) playing else null
        return if (p == null || !(help || level.fresh && p.row < 2)) emptyMap() else scale.keys(p.cols.drop(p.done), hand)
    }
    override fun takeCues() = cues.toList().also { cues.clear() }

    /** ¿Se puede tocar ya? En cuanto empieza a caer, un pelo antes, o en cuanto sale el anterior de su fila. */
    private fun open(p: Piece, at: Double): Boolean {
        val before = pieces.getOrNull(p.index - 1)
        return at >= p.from - EARLY && (before == null || before.solved != null || before.hit || at > before.until) || before != null && before.row == p.row && before.solved != null
    }

    override fun keyDown(pitch: Int, at: Double) {
        if (state != State.JUGANDO) return
        for (i in judged until pieces.size) {
            val p = pieces[i]
            if (p.solved != null || p.hit) continue
            if (at <= p.until + GRACE && open(p, at)) feed(p, pitch, at)
            return
        }
    }
    override fun keyUp(pitch: Int, at: Double) {}

    private fun feed(p: Piece, pitch: Int, at: Double) {
        if (!step(p, pitch, at)) {
            slipAt = at
            if (++p.slips < 2) return
            p.slips = 0; p.lanes.forEach { it.reset() }
            step(p, pitch, at)
            return
        }
        if (p.lanes.all { it.k == p.cols.size }) solve(p, at)
    }
    private fun step(p: Piece, pitch: Int, at: Double): Boolean {
        fun rel(k: Int) = scale.steps[p.cols[k]]
        p.lanes.firstOrNull { it.base >= 0 && it.k < p.cols.size && it.base + rel(it.k) == pitch }?.let { it.k++; it.times += at; return true }
        // Una mano que empieza: vale en cualquier octava, pero cada una en la suya
        val base = pitch - rel(0)
        if (Math.floorMod(base - scale.tonic, 12) != 0 || p.lanes.any { it.base == base }) return false
        val lane = p.lanes.firstOrNull { it.base < 0 } ?: return false
        lane.base = base; lane.k = 1; lane.times += at
        return true
    }

    private fun solve(p: Piece, at: Double) {
        p.solved = at; help = false
        p.land = if (at < p.from) p.from + 1 else max(min(ceil(at + 0.3), p.until), at + 0.15)
        cues += GameCue.ACIERTO to at
        for (l in p.lanes) if (l.times.size >= 3) {
            val gaps = l.times.zipWithNext { a, b -> b - a }; val mean = gaps.average()
            uneven += min(1.0, sqrt(gaps.sumOf { (it - mean) * (it - mean) } / gaps.size) / max(0.02, mean))
        }
    }

    override fun update(b: Double) {
        if (b <= beat) return
        beat = b
        if (state != State.JUGANDO) return
        while (judged < pieces.size) {
            val p = pieces[judged]
            if (if (p.solved == null) b < p.until + GRACE else b < p.land) break
            if (p.solved == null) miss(p, b)
            judged++
            if (p.last) row(p, b)
            if (state != State.JUGANDO) return
        }
        while (index + 1 < pieces.size && b >= pieces[index + 1].from) index++
        if (judged >= pieces.size && b >= end) { state = State.GANADA; overAt = end + 10; index = pieces.size; cues += GameCue.VICTORIA to max(end + 2, b) }
    }

    private fun miss(p: Piece, b: Double) {
        p.hit = true; hitAt = b; help = true
        missed += if (p.up) "la subida" else "la bajada"
        cues += GameCue.GOLPE to b
    }
    private fun row(last: Piece, b: Double) {
        val row = pieces.filter { it.row == last.row }
        if (row.none { it.hit }) {
            cleared++; streak++; clearAt = b; cues += GameCue.SALTO to ceil(b - 1e-6)
            // Tres filas limpias seguidas se llevan una de las estropeadas
            if (streak % BONUS == 0 && broken.isNotEmpty()) { broken.removeAt(broken.lastIndex); cues += GameCue.HUESO to ceil(b - 1e-6) + 1 }
            return
        }
        streak = 0; spoiled++
        broken += row.filter { !it.hit }.flatMap { it.cols }.toSet()
        if (broken.size >= LIMIT) { state = State.PERDIDA; overAt = b + 4; cues.removeAll { it.first == GameCue.GOLPE && it.second == b }; cues += GameCue.DERROTA to b }
    }

    companion object {
        const val INTRO = 4.0
        /** Filas estropeadas que caben. */ const val LIMIT = 3
        const val BONUS = 3
        const val GRACE = 0.3; const val EARLY = 0.6
        const val NEVER = -100.0
    }
}
