package com.pianopro.core.notation

import com.pianopro.core.accomp.KeyDetector
import com.pianopro.core.model.Hand
import com.pianopro.core.model.Score
import com.pianopro.core.model.ScoreNote
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Melodía y cifrado sacados de una canción importada, listos para el curso «Piano moderno». */
data class ExtractedSong(
    val melody: List<ScoreNote>,
    /** Cifrado americano por compases: "C | G | Am F | ...". */
    val chords: String,
    val beatsPerBar: Int,
    val tempo: Double,
    val keyFifths: Int,
    val minor: Boolean,
    val keyName: String,
)

/**
 * Saca de un MIDI o MusicXML la melodía (la línea más aguda de la mano derecha) y un acorde por compás
 * (o dos, si el compás cambia claramente a mitad). Son heurísticas: el alumno puede corregir el cifrado.
 */
object SongExtractor {
    private class Q(val sym: String, val iv: IntArray, val cost: Double)
    private val QS = listOf(
        Q("", intArrayOf(0, 4, 7), 0.0), Q("m", intArrayOf(0, 3, 7), 0.0), Q("7", intArrayOf(0, 4, 7, 10), 0.05),
        Q("m7", intArrayOf(0, 3, 7, 10), 0.10), Q("maj7", intArrayOf(0, 4, 7, 11), 0.15), Q("dim", intArrayOf(0, 3, 6), 0.10),
        Q("sus4", intArrayOf(0, 5, 7), 0.22),
    )
    private val SHARP = arrayOf("C", "C#", "D", "Eb", "E", "F", "F#", "G", "G#", "A", "Bb", "B")
    private val FLAT = arrayOf("C", "Db", "D", "Eb", "E", "F", "Gb", "G", "Ab", "A", "Bb", "B")
    private val ES = arrayOf("Do", "Do#", "Re", "Mi♭", "Mi", "Fa", "Fa#", "Sol", "La♭", "La", "Si♭", "Si")

    private fun q(x: Double) = (x * 4).roundToInt() / 4.0

    fun extract(score: Score): ExtractedSong {
        val barLen = score.measureLengthBeats
        val meter = maxOf(2, barLen.roundToInt())
        val bar = meter.toDouble()
        // La anacrusa queda al final de un compás 0 (con silencio delante)
        val shift = if (score.pickupBeats > 1e-6) bar - score.pickupBeats else 0.0
        val all = score.notes.map { it.copy(startBeat = it.startBeat + shift) }.sortedBy { it.startBeat }
        val firstOnset = all.firstOrNull()?.startBeat ?: 0.0
        // Si la música empieza tarde (compases vacíos al principio), se quitan
        val skip = Math.floor((firstOnset + 1e-6) / bar) * bar
        val notes = all.map { it.copy(startBeat = it.startBeat - skip) }

        // ---------------- tonalidad
        val w = DoubleArray(12)
        for (n in notes) w[n.pitch.mod(12)] += minOf(n.durationBeats, 4.0) + 0.25
        var bestT = 0; var bestMinor = false; var bestS = Double.NEGATIVE_INFINITY
        for (t in 0..11) for (m in listOf(false, true)) {
            val prof = if (m) KeyDetector.MINOR else KeyDetector.MAJOR
            val s = corr(DoubleArray(12) { prof[(it - t).mod(12)] }, w) + if (m) 0.0 else 0.02
            if (s > bestS) { bestS = s; bestT = t; bestMinor = m }
        }
        val majorPc = if (bestMinor) (bestT + 3) % 12 else bestT
        val fifths = (majorPc * 7).mod(12).let { if (it > 5) it - 12 else it }
        val scale = (if (bestMinor) intArrayOf(0, 2, 3, 5, 7, 8, 10, 11) else intArrayOf(0, 2, 4, 5, 7, 9, 11)).map { (bestT + it) % 12 }.toSet()
        val names = if (fifths < 0) FLAT else SHARP

        // ---------------- melodía: la nota más aguda de cada ataque de la derecha
        val src = if (score.hasLeftHand && score.hasRightHand) notes.filter { it.hand == Hand.RIGHT } else notes
        val tops = src.groupBy { q(it.startBeat) }.toSortedMap().map { (t, g) -> t to g.maxBy { it.pitch } }
        val mel = mutableListOf<ScoreNote>()
        for ((t, n) in tops) {
            val prev = mel.lastOrNull()
            // Una nota más grave mientras la melodía sigue sonando es acompañamiento de la misma mano
            if (prev != null && prev.startBeat + prev.durationBeats > t + 0.1 && prev.pitch > n.pitch) continue
            if (prev != null && prev.startBeat + prev.durationBeats > t) mel[mel.lastIndex] = prev.copy(durationBeats = maxOf(0.25, t - prev.startBeat))
            mel += ScoreNote(n.pitch, t, maxOf(0.25, q(n.durationBeats)), 84, Hand.RIGHT)
        }
        // A la altura cómoda de la derecha (alrededor de Sol4)
        val med = mel.map { it.pitch }.sorted().let { if (it.isEmpty()) 67 else it[it.size / 2] }
        var oct = 0
        while (med + oct > 76) oct -= 12
        while (med + oct < 62) oct += 12
        val melody = mel.map { it.copy(pitch = it.pitch + oct) }

        // ---------------- acordes
        val end = notes.maxOfOrNull { it.startBeat + it.durationBeats } ?: bar
        val nBars = maxOf(1, Math.ceil(end / bar - 1e-6).toInt())
        val out = ArrayList<String>()
        var last: String? = null
        for (b in 0 until nBars) {
            val s = b * bar; val e = s + bar
            val whole = best(notes, s, e, scale, names)
            var chosen = listOfNotNull(whole?.first)
            if (bar >= 4.0) {
                val c1 = best(notes, s, s + bar / 2, scale, names); val c2 = best(notes, s + bar / 2, e, scale, names)
                if (c1 != null && c2 != null && c1.first != c2.first && c1.second > 0.45 && c2.second > 0.45 &&
                    (whole == null || (c1.second + c2.second) / 2 > whole.second + 0.08)) chosen = listOf(c1.first, c2.first)
            }
            if (chosen.isEmpty()) chosen = listOf(last ?: names[bestT] + if (bestMinor) "m" else "")
            last = chosen.last()
            out += chosen.joinToString(" ")
        }
        return ExtractedSong(melody, out.joinToString(" | "), meter, score.baseTempo, fifths, bestMinor,
            ES[bestT] + if (bestMinor) " menor" else " mayor")
    }

    /** Mejor acorde entre [s, e): nombre y ajuste (0-1 aprox.), o null si no suena casi nada. */
    private fun best(notes: List<ScoreNote>, s: Double, e: Double, scale: Set<Int>, names: Array<String>): Pair<String, Double>? {
        val w = DoubleArray(12)
        var bass: Int? = null
        val len = e - s
        for (n in notes) {
            if (n.startBeat >= e) break
            val ov = minOf(n.startBeat + n.durationBeats, e) - maxOf(n.startBeat, s)
            if (ov <= 1e-6) continue
            val onBeat = abs(n.startBeat - Math.round(n.startBeat)) < 0.05
            w[n.pitch.mod(12)] += ov * (if (onBeat) 1.3 else 1.0) + if (n.startBeat >= s - 1e-6) 0.1 * len else 0.0
            if (ov >= 0.25 * len && (bass == null || n.pitch < bass)) bass = n.pitch
        }
        val tot = w.sum()
        if (tot <= 1e-6 || w.count { it > 0.06 * tot } < 2) return null
        var bestName = ""; var bestS = Double.NEGATIVE_INFINITY
        for (root in 0..11) for (qq in QS) {
            val tones = qq.iv.map { (root + it) % 12 }
            var inside = 0.0; var outside = 0.0
            for (pc in 0..11) if (pc in tones) inside += w[pc] else outside += w[pc]
            var sc = (inside - 0.75 * outside) / tot - qq.cost
            for ((j, t) in tones.withIndex()) if (w[t] < 0.03 * tot) sc -= if (j == 0) 0.25 else if (j == 2 && qq.iv.size == 3) 0.06 else 0.14
            if (bass?.mod(12) == root) sc += 0.18
            if (tones.all { it in scale }) sc += 0.05
            if (sc > bestS) { bestS = sc; bestName = names[root] + qq.sym }
        }
        return bestName to bestS
    }

    /** Quita séptimas y suspensiones: acordes de tres notas, más fáciles para empezar. */
    fun simplify(chords: String): String = chords.split('|').joinToString(" | ") { bar ->
        bar.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.joinToString(" ") { c ->
            val m = Regex("^([A-G][#b]?)(.*)$").find(c) ?: return@joinToString c
            m.groupValues[1] + when (m.groupValues[2]) { "m7", "m6" -> "m"; "dim", "dim7" -> "dim"; "m" -> "m"; else -> "" }
        }
    }

    private fun corr(a: DoubleArray, b: DoubleArray): Double {
        val ma = a.average(); val mb = b.average()
        var n = 0.0; var da = 0.0; var db = 0.0
        for (i in 0..11) { val x = a[i] - ma; val y = b[i] - mb; n += x * y; da += x * x; db += y * y }
        return if (da == 0.0 || db == 0.0) 0.0 else n / sqrt(da * db)
    }
}
