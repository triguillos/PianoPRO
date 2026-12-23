package com.pianopro.core.accomp

import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sqrt

/** Nombres de las 12 notas (con la grafía más corriente en el piano). */
val PC_NAMES = arrayOf("Do", "Do#", "Re", "Mib", "Mi", "Fa", "Fa#", "Sol", "Lab", "La", "Sib", "Si")

enum class ChordQuality(val suffix: String, val intervals: IntArray) {
    MAJ("", intArrayOf(0, 4, 7)),
    MIN("m", intArrayOf(0, 3, 7)),
    DIM("°", intArrayOf(0, 3, 6)),
    DOM7("7", intArrayOf(0, 4, 7, 10)),
}

/** Acorde: fundamental (0 = Do) y tipo. */
data class Chord(val root: Int, val quality: ChordQuality) {
    val pcs: List<Int> get() = quality.intervals.map { (root + it) % 12 }
    val name: String get() = PC_NAMES[root] + quality.suffix
    val third: Int get() = quality.intervals[1]
    val fifth: Int get() = quality.intervals[2]
    override fun toString() = name
}

/** Tonalidad. */
data class MusicalKey(val tonic: Int, val minor: Boolean) {
    val name: String get() = PC_NAMES[tonic] + if (minor) " menor" else " mayor"
    val tonicChord: Chord get() = Chord(tonic, if (minor) ChordQuality.MIN else ChordQuality.MAJ)
    override fun toString() = name
    companion object {
        val all: List<MusicalKey> = (0..11).map { MusicalKey(it, false) } + (0..11).map { MusicalKey(it, true) }
    }
}

/**
 * Detecta la tonalidad de lo que se va tocando (algoritmo de Krumhansl-Schmuckler): cuenta cuánto suena cada nota,
 * con las más recientes pesando más, y lo compara con el perfil típico de cada tonalidad.
 * Para no ir dando bandazos, solo cambia de tonalidad si la nueva encaja claramente mejor.
 */
class KeyDetector(private val halfLifeMs: Double = 25_000.0) {
    private val w = DoubleArray(12)
    private var lastT = Double.NaN
    private var firstPc = -1
    var notes = 0; private set
    var current: MusicalKey? = null; private set

    fun reset() { w.fill(0.0); lastT = Double.NaN; firstPc = -1; notes = 0; current = null }

    private fun decay(t: Double) {
        if (lastT.isNaN()) { lastT = t; return }
        if (t > lastT) { val f = 0.5.pow((t - lastT) / halfLifeMs); for (i in 0..11) w[i] *= f; lastT = t }
    }

    fun noteOn(pitch: Int, t: Double) {
        decay(t)
        val pc = pitch.mod(12)
        if (firstPc < 0) firstPc = pc
        w[pc] += 1.0
        notes++
        update()
    }

    fun noteOff(pitch: Int, durMs: Double, t: Double) {
        decay(t)
        w[pitch.mod(12)] += 0.6 * durMs.coerceIn(0.0, 2000.0) / 1000.0
        update()
    }

    /** Correlación de lo tocado con cada una de las 24 tonalidades. */
    fun scores(): Map<MusicalKey, Double> = MusicalKey.all.associateWith { k ->
        val prof = if (k.minor) MINOR else MAJOR
        corr(DoubleArray(12) { prof[(it - k.tonic).mod(12)] }, w) + (if (k.minor) 0.0 else 0.02) - 0.6 * outside(k)
    }

    /** Parte de lo tocado que no es de la escala de [k] (en menor valen también el sexto y el séptimo grados subidos). */
    private fun outside(k: MusicalKey): Double {
        val total = w.sum(); if (total <= 0) return 0.0
        val scale = if (k.minor) setOf(0, 2, 3, 5, 7, 8, 9, 10, 11) else setOf(0, 2, 4, 5, 7, 9, 11)
        return (0..11).sumOf { if ((it - k.tonic).mod(12) in scale) 0.0 else w[it] } / total
    }

    /** true si la tonalidad va claramente por delante de las demás (sin contar su relativa, que tiene las mismas notas). */
    val confident: Boolean get() {
        val k = current ?: return false
        if (notes < 5) return false
        val s = scores()
        val relative = if (k.minor) MusicalKey((k.tonic + 3) % 12, false) else MusicalKey((k.tonic + 9) % 12, true)
        return s.getValue(k) - s.filterKeys { it != k && it != relative }.values.max() > 0.06
    }

    private fun update() {
        if (notes < 3) { if (current == null && firstPc >= 0) current = MusicalKey(firstPc, false); return }
        val s = scores()
        val best = s.maxBy { it.value }.key
        val cur = current
        val margin = if (notes < 8) 0.0 else 0.07
        if (cur == null || (best != cur && s.getValue(best) - s.getValue(cur) > margin)) current = best
    }

    companion object {
        val MAJOR = doubleArrayOf(6.35, 2.23, 3.48, 2.33, 4.38, 4.09, 2.52, 5.19, 2.39, 3.66, 2.29, 2.88)
        val MINOR = doubleArrayOf(6.33, 2.68, 3.52, 5.38, 2.60, 3.53, 2.54, 4.75, 3.98, 2.69, 3.34, 3.17)
        private fun corr(a: DoubleArray, b: DoubleArray): Double {
            val ma = a.average(); val mb = b.average()
            var n = 0.0; var da = 0.0; var db = 0.0
            for (i in 0..11) { val x = a[i] - ma; val y = b[i] - mb; n += x * y; da += x * x; db += y * y }
            return if (da == 0.0 || db == 0.0) 0.0 else n / sqrt(da * db)
        }
    }
}

/** Un acorde posible dentro de la tonalidad, con lo «normal» que es ([prior]) y, si es una dominante, a qué fundamental resuelve. */
data class Candidate(val chord: Chord, val prior: Double, val resolvesTo: Int? = null)

/**
 * Elige el acorde que mejor acompaña a las notas de la melodía, dentro de la tonalidad.
 * Puntúa cada acorde por cuántas notas de la melodía forman parte de él (las notas largas o en tiempo fuerte pesan más),
 * le suma lo habitual que es en la tonalidad (I, IV y V primero) y premia los enlaces naturales (V → I).
 */
object Harmonizer {
    fun candidates(k: MusicalKey): List<Candidate> {
        val t = k.tonic
        fun c(off: Int, q: ChordQuality, prior: Double, to: Int? = null) = Candidate(Chord((t + off) % 12, q), prior, to?.let { (t + it) % 12 })
        return if (!k.minor) listOf(
            c(0, ChordQuality.MAJ, 0.34),
            c(5, ChordQuality.MAJ, 0.22),
            c(7, ChordQuality.MAJ, 0.22, 0),
            c(7, ChordQuality.DOM7, 0.17, 0),
            c(9, ChordQuality.MIN, 0.12),
            c(2, ChordQuality.MIN, 0.05),
            c(4, ChordQuality.MIN, 0.0),
            // Fuera de la tonalidad: solo si la melodía lo pide
            c(2, ChordQuality.DOM7, -0.12, 7),    // dominante de la dominante (Re7 en Do)
            c(4, ChordQuality.DOM7, -0.12, 9),    // dominante del VI (Mi7 en Do)
            c(0, ChordQuality.DOM7, -0.15, 5),    // dominante del IV (Do7 en Do)
            c(5, ChordQuality.MIN, -0.15),        // iv prestado (Fam en Do)
            c(10, ChordQuality.MAJ, -0.15),       // VII bemol (Sib en Do)
        ) else listOf(
            c(0, ChordQuality.MIN, 0.30),
            c(5, ChordQuality.MIN, 0.20),
            c(7, ChordQuality.MAJ, 0.20, 0),
            c(7, ChordQuality.DOM7, 0.17, 0),
            c(8, ChordQuality.MAJ, 0.12),
            c(3, ChordQuality.MAJ, 0.10),
            c(10, ChordQuality.MAJ, 0.08, 3),
            c(2, ChordQuality.DIM, -0.05, 0),
            c(5, ChordQuality.MAJ, -0.10),        // IV dórico
            c(7, ChordQuality.MIN, -0.08),        // v natural
            c(0, ChordQuality.DOM7, -0.15, 5),    // dominante del iv
            c(10, ChordQuality.DOM7, -0.12, 3),   // dominante del III
        )
    }

    /** Lo bien que suena la nota [pc] sobre el acorde: positivo si es del acorde, negativo si choca. */
    fun fit(pc: Int, ch: Chord): Double {
        val iv = (pc - ch.root).mod(12)
        val idx = ch.quality.intervals.indexOf(iv)
        if (idx == 0) return 1.0
        if (idx == 1) return 1.0
        if (idx == 2) return 0.9
        if (idx == 3) return 0.7
        // A un semitono de una nota del acorde choca más
        val semitone = ch.pcs.any { abs((it - pc).mod(12)).let { d -> d == 1 || d == 11 } }
        return if (semitone) -0.8 else -0.35
    }

    /**
     * Acorde para las notas [evidence] (clase de nota → peso). [current] es el acorde que suena ahora;
     * [stay] es la ventaja que se le da para que no cambie a cada nota de paso.
     */
    fun choose(k: MusicalKey, evidence: Map<Int, Double>, current: Chord?, stay: Double): Chord {
        val total = evidence.values.sum()
        if (total <= 0.0) return current ?: k.tonicChord
        val cands = candidates(k)
        val curCand = current?.let { c -> cands.firstOrNull { it.chord == c } }
        var best: Chord = current ?: k.tonicChord
        var bestScore = Double.NEGATIVE_INFINITY
        val all = if (current != null && curCand == null) cands + Candidate(current, -0.1) else cands
        for (c in all) {
            var s = evidence.entries.sumOf { (pc, w) -> w * fit(pc, c.chord) } / maxOf(total, 1.0)
            s += c.prior
            if (current != null) {
                if (c.chord == current) s += stay
                // Enlaces naturales: la dominante resuelve, y el ii o el IV llevan a la dominante
                if (curCand?.resolvesTo != null && c.chord.root == curCand.resolvesTo) s += 0.15
                val dom = (k.tonic + 7) % 12
                if (c.chord.root == dom && curCand != null && (current.root == (k.tonic + 5) % 12 || current.root == (k.tonic + 2) % 12)) s += 0.06
            }
            if (s > bestScore) { bestScore = s; best = c.chord }
        }
        return best
    }

    /**
     * Reconoce el acorde que se toca con la mano izquierda. Con una sola tecla, acorde mayor de esa nota
     * (como el modo «un dedo» de los teclados con acompañamiento).
     */
    fun recognize(pitches: Collection<Int>): Chord? {
        if (pitches.isEmpty()) return null
        val pcs = pitches.map { it.mod(12) }.toSet()
        val bass = pitches.min().mod(12)
        if (pcs.size == 1) return Chord(bass, ChordQuality.MAJ)
        var best: Chord? = null; var bestScore = Double.NEGATIVE_INFINITY
        for (root in 0..11) for (q in ChordQuality.entries) {
            val ch = Chord(root, q)
            val tones = ch.pcs.toSet()
            val inside = pcs.count { it in tones }
            val outside = pcs.size - inside
            var s = inside * 1.0 - outside * 1.5 - (tones.size - inside) * 0.3
            if (root !in pcs) s -= 1.0
            if (root == bass) s += 0.5
            if (q == ChordQuality.DOM7 && (root + 10) % 12 !in pcs) s -= 0.5
            if (q == ChordQuality.DIM) s -= 0.2
            if (s > bestScore) { bestScore = s; best = ch }
        }
        return best
    }
}

/**
 * Coloca las notas del acompañamiento en el teclado: el bajo en la octava grave y el acorde en posición cerrada
 * por debajo de la melodía, moviéndose lo menos posible de un acorde al siguiente (como lo haría un pianista).
 */
class Voicer {
    private var prev: IntArray? = null
    private var prevBass = 43

    fun reset() { prev = null; prevBass = 43 }

    fun voice(ch: Chord, melodyLow: Int): IntArray {
        val pcs = ch.pcs
        val top = (melodyLow - 1).coerceIn(57, 69)
        var best: IntArray? = null; var bestScore = Double.MAX_VALUE
        for (rot in pcs.indices) {
            val order = List(pcs.size) { pcs[(rot + it) % pcs.size] }
            for (low in 45..60) {
                if (low.mod(12) != order[0]) continue
                val v = IntArray(order.size); v[0] = low
                for (i in 1 until order.size) { var p = v[i - 1] + 1; while (p.mod(12) != order[i]) p++; v[i] = p }
                val p0 = prev
                var s = 0.0
                s += if (p0 != null) movement(p0, v) else abs(v.average() - 55.0)
                s += 0.15 * abs(v.average() - 55.0)
                if (v.last() > top) s += 8.0 + (v.last() - top)
                if (v.first() < 47) s += 3.0
                if (s < bestScore) { bestScore = s; best = v }
            }
        }
        return best!!.also { prev = it }
    }

    private fun movement(a: IntArray, b: IntArray): Double {
        // Suma de lo que se mueve cada nota hasta la más cercana del acorde nuevo
        var s = 0.0
        for (x in b) s += a.minOf { abs(it - x) }
        for (x in a) s += b.minOf { abs(it - x) } * 0.5
        return s
    }

    fun bass(ch: Chord): Int {
        val b = (33..47).filter { it.mod(12) == ch.root }.minBy { abs(it - prevBass) + 0.3 * abs(it - 40) }
        prevBass = b
        return b
    }
}
