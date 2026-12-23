package com.pianopro.core.musicxml

import com.pianopro.core.model.KeyChange
import com.pianopro.core.model.Score
import com.pianopro.core.model.ScoreNote
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Armaduras con las que se escribe una partitura, de principio a fin. Mandan las que trae el fichero, con todos sus cambios. Si no trae
 * ninguna, o solo dice «Do» (lo que ponen muchos programas cuando nadie la ha elegido), se deduce de las notas; y si la pieza pasa claramente
 * de un tono a otro, se deduce por tramos.
 */
object KeyPlan {
    /** La primera armadura (pulso 0) y sus cambios, sin repetidos. */
    fun of(score: Score): List<KeyChange> {
        val declared = score.keyFifths
        val written = clean(listOf(KeyChange(0.0, declared ?: 0, score.minor)) + score.keys)
        if (written.size > 1 || (declared != null && declared != 0)) return written
        val single = MusicXmlWriter.singleKey(score)
        return segments(score, single) ?: listOf(KeyChange(0.0, single, score.minor))
    }

    /**
     * Las piezas que compone la app se guardaban con una sola armadura aunque el tema estuviera en menor y el puente en mayor.
     * Si la escrita deja muchas alteraciones y por tramos quedan bastantes menos, se corrige; si no, la partitura sale igual.
     */
    fun fixOwn(score: Score): Score {
        val f = score.keyFifths ?: return score
        if (f == 0 || score.keys.isNotEmpty() || outside(score.notes, f) < OWN_MIN) return score
        val k = segments(score, f) ?: return score
        return score.copy(keyFifths = k.first().fifths, minor = k.first().minor, keys = k.drop(1))
    }

    /** Los cambios que quedan detrás de la armadura inicial, sin repetidos. */
    fun changes(first: Int?, minor: Boolean, keys: List<KeyChange>): List<KeyChange> =
        if (first == null) emptyList() else clean(listOf(KeyChange(0.0, first, minor)) + keys).drop(1)

    /** Quita los cambios que no cambian nada; si dos caen en el mismo sitio, vale el último. */
    fun clean(keys: List<KeyChange>): List<KeyChange> {
        val out = ArrayList<KeyChange>()
        for (k in keys.sortedBy { it.beat }) {
            if (out.isNotEmpty() && k.beat <= out.last().beat + 1e-6) out.removeAt(out.lastIndex)
            if (out.isEmpty() || out.last().fifths != k.fifths) out += k
        }
        return out
    }

    /** Parte del tiempo que suenan notas fuera de la escala mayor de [fifths]. */
    private fun outside(notes: List<ScoreNote>, fifths: Int): Double {
        val total = notes.sumOf { it.durationBeats }
        return if (total <= 0) 0.0 else notes.filter { !inScale(it.pitch, fifths) }.sumOf { it.durationBeats } / total
    }

    private fun tonic(fifths: Int) = Math.floorMod(fifths * 7, 12)
    private fun inScale(pitch: Int, fifths: Int) = Math.floorMod(pitch - tonic(fifths), 12) in MAJOR

    /**
     * Reparte la pieza en tramos de al menos [MIN_BARS] compases, cada uno con su armadura, o null si no compensa frente a la única [single].
     * Medido con 763 obras de un solo tono que no se usaron para ajustarlo: inventa cambios en 2.
     */
    private fun segments(score: Score, single: Int): List<KeyChange>? {
        val starts = ArrayList<Double>()
        var b = if (score.pickupBeats > 1e-6) 0 else 1
        val end = score.endBeat
        while (starts.size < 5000) { val s = score.measureStart(b++); if (s >= end - 1e-6 && starts.isNotEmpty()) break; starts += s }
        val n = starts.size
        if (n < 2 * MIN_BARS) return null
        val hist = Array(n) { DoubleArray(12) }
        for (x in score.notes) {
            val i = starts.binarySearch(x.startBeat + 1e-6).let { if (it >= 0) it else -it - 2 }.coerceIn(0, n - 1)
            hist[i][Math.floorMod(x.pitch, 12)] += sqrt(x.durationBeats.coerceIn(0.1, 4.0))
        }
        // Camino más probable: cada compás está en un tono (12) y un modo (3); cambiar de tono cuesta, para que no lo haga por un acorde de paso
        val modes = LOG_P.size
        fun fit(i: Int, f: Int, k: Int): Double { val t = tonic(f); var s = 0.0; for (p in 0 until 12) s += hist[i][(p + t) % 12] * LOG_P[k][p]; return s * WEIGHT }
        var v = Array(12) { f -> DoubleArray(modes) { k -> fit(0, f, k) + LOG_MODE[k] } }
        val back = ArrayList<Array<IntArray>>()
        for (i in 1 until n) {
            val mode = IntArray(12) { f -> v[f].indices.maxBy { v[f][it] } }
            val top = (0 until 12).maxBy { v[it][mode[it]] }
            val from = Array(12) { IntArray(modes) }
            val old = v
            v = Array(12) { f -> DoubleArray(modes) { k ->
                val stay = old[f][k]; val turn = old[f][mode[f]] - MODE_COST; val move = old[top][mode[top]] - KEY_COST
                val best = maxOf(stay, turn, move)
                from[f][k] = when (best) { stay -> f * modes + k; turn -> f * modes + mode[f]; else -> top * modes + mode[top] }
                best + fit(i, f, k)
            } }
            back += from
        }
        val path = IntArray(n); val minorAt = BooleanArray(n)
        var state = (0 until 12 * modes).maxBy { v[it / modes][it % modes] }
        for (i in n - 1 downTo 0) { path[i] = state / modes; minorAt[i] = state % modes == 1; if (i > 0) state = back[i - 1][state / modes][state % modes] }

        // Los tramos cortos se unen al vecino con el que dejan menos alteraciones
        fun inside(from: Int, to: Int, f: Int): Double { var s = 0.0; for (i in from until to) for (p in 0 until 12) if (inScale(p, f)) s += hist[i][p]; return s }
        while (true) {
            val cut = listOf(0) + (1 until n).filter { path[it] != path[it - 1] } + n
            val k = (0 until cut.size - 1).minBy { cut[it + 1] - cut[it] }
            if (cut.size == 2 || cut[k + 1] - cut[k] >= MIN_BARS) break
            val options = listOf(k - 1, k + 1).filter { it in 0 until cut.size - 1 }.map { path[cut[it]] }
            val f = options.maxBy { inside(cut[k], cut[k + 1], it) }
            for (i in cut[k] until cut[k + 1]) path[i] = f
        }
        val cuts = (0 until n).filter { it == 0 || path[it] != path[it - 1] }
        if (cuts.size < 2) return null
        val total = hist.sumOf { it.sum() }
        val one = 1 - inside(0, n, single) / total
        val many = 1 - cuts.withIndex().sumOf { (j, c) -> inside(c, cuts.getOrElse(j + 1) { n }, path[c]) } / total
        if (many > one * MAX_LEFT || one - many < MIN_SAVED) return null

        // Con 5, 6 o 7 alteraciones hay dos formas de escribirlo: la más cercana a la armadura anterior (o a la siguiente, al empezar)
        val raw = cuts.map { if (path[it] > 6) path[it] - 12 else path[it] }
        val out = ArrayList<KeyChange>()
        for ((j, f) in raw.withIndex()) {
            val near = if (j > 0) out.last().fifths else raw[1]
            val best = listOf(f, f - 12, f + 12).filter { abs(it) <= 6 }.minBy { abs(it - near) }
            out += KeyChange(if (j == 0) 0.0 else starts[cuts[j]], best, minor = (cuts[j] until cuts.getOrElse(j + 1) { n }).let { r -> 2 * r.count { minorAt[it] } > r.count() })
        }
        return out
    }

    private const val MIN_BARS = 8
    private const val WEIGHT = 0.6
    private const val MODE_COST = 3.0
    private const val KEY_COST = 10.0
    /** Por tramos deben quedar como mucho 6 de cada 10 alteraciones, y ahorrarse al menos 4 de cada 100 notas. */
    private const val MAX_LEFT = 0.6
    private const val MIN_SAVED = 0.04
    /** Por debajo de esta parte de notas alteradas no se toca la armadura de una pieza de la app. */
    private const val OWN_MIN = 0.15
    private val MAJOR = setOf(0, 2, 4, 5, 7, 9, 11)
    /** Logaritmo de cuánto suena cada grado sobre la tónica mayor, en obras mayores, menores y de otros modos (3.366 obras con armadura). */
    private val LOG_P = arrayOf(
        doubleArrayOf(-1.42, -6.7, -2.04, -6.83, -1.79, -2.37, -5.29, -1.62, -6.63, -2.43, -6.0, -2.65),
        doubleArrayOf(-1.82, -5.39, -1.9, -5.86, -1.78, -2.9, -4.84, -2.16, -4.15, -1.59, -5.76, -2.2),
        doubleArrayOf(-1.84, -3.3, -2.4, -2.48, -2.78, -1.99, -4.26, -2.02, -2.76, -2.52, -2.2, -3.53))
    private val LOG_MODE = doubleArrayOf(-0.26, -1.58, -3.85)
}
