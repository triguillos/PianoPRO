package com.pianopro.core.technique

import com.pianopro.core.model.Hand
import com.pianopro.core.model.ScoreNote

/**
 * Digitación clásica de los ejercicios de técnica, la de los libros de escalas y arpegios de conservatorio
 * (la misma que piden los programas de examen). No se calcula: se escribe nota a nota a partir de tablas.
 *
 * - Escalas mayores y menores armónicas: la digitación tradicional de cada tonalidad (Do: 123 1234 5 / 54321 321;
 *   Fa: 1234 1234 en la derecha; las tonalidades con negras, con el pulgar siempre en tecla blanca…).
 * - Arpegios de tres notas: 123 5 / 5421 o 5321, y 2124 / 2142 cuando la fundamental es negra.
 * - Arpegios de séptima (dominante y disminuida): 1234 5 con el pulgar en la primera tecla blanca.
 * - Escala cromática: 3 en las negras y 1 en las blancas, 2 en Fa y Do (derecha) o en Mi y Si (izquierda).
 * - Octavas: 1-5, y 1-4 en las teclas negras.
 * - Terceras dobles: 1-3, 2-4, 3-5 en grupos de 3+2+2 (Do: 13 24 35 | 13 24 | 13 24 | 35), con el pulgar en
 *   blanca; la izquierda en espejo.
 * - Cinco dedos y estudios de cinco dedos: un dedo por tecla.
 */
object ClassicalFingering {

    /** Digitación de una tonalidad: dedo de cada grado (0 = tónica) y dedos de la nota más grave y la más aguda. */
    private class Table(val cycle: IntArray, val bottom: Int, val top: Int)
    private class HandTables(val rh: Table, val lh: Table)

    private fun t(cycle: String, bottom: Int, top: Int) = Table(cycle.map { it - '0' }.toIntArray(), bottom, top)

    // ---- Escalas ----
    private val S_C = HandTables(t("1231234", 1, 5), t("1432132", 5, 1))
    private val S_B = HandTables(t("1231234", 1, 5), t("1321432", 4, 1))
    private val S_F = HandTables(t("1234123", 1, 4), t("1432132", 5, 1))
    private val LH_FLAT = t("3214321", 3, 3)

    private val SCALE_MAJOR: Map<Int, HandTables> = mapOf(
        0 to S_C, 7 to S_C, 2 to S_C, 9 to S_C, 4 to S_C,
        11 to S_B,
        5 to S_F,
        10 to HandTables(t("4123123", 2, 4), LH_FLAT),
        3 to HandTables(t("3123412", 3, 3), LH_FLAT),
        8 to HandTables(t("3412312", 3, 3), LH_FLAT),
        1 to HandTables(t("2312341", 2, 2), LH_FLAT),
        6 to HandTables(t("2341231", 2, 2), t("4321321", 4, 4)),
    )
    private val SCALE_MINOR: Map<Int, HandTables> = mapOf(
        9 to S_C, 4 to S_C, 2 to S_C, 7 to S_C, 0 to S_C,
        11 to S_B,
        5 to S_F,
        6 to HandTables(t("3412312", 3, 3), t("4321321", 4, 4)),
        1 to HandTables(t("3412312", 3, 3), LH_FLAT),
        8 to HandTables(t("3412312", 3, 3), t("3213214", 3, 3)),
        3 to HandTables(t("3123412", 3, 3), t("2143213", 2, 2)),
        10 to HandTables(t("4123123", 2, 4), t("2132143", 2, 2)),
    )

    // ---- Arpegios de tres notas (fundamental, tercera, quinta) ----
    private val A_C = HandTables(t("123", 1, 5), t("142", 5, 1))
    private val A_D = HandTables(t("123", 1, 5), t("132", 5, 1))
    private val A_BLACK = HandTables(t("412", 2, 4), t("214", 2, 2))
    private val ARP_MAJOR: Map<Int, HandTables> = mapOf(
        0 to A_C, 7 to A_C, 5 to A_C,
        2 to A_D, 9 to A_D, 4 to A_D, 11 to A_D, 6 to A_D,
        3 to A_BLACK, 8 to A_BLACK, 1 to A_BLACK,
        10 to HandTables(t("412", 2, 4), t("321", 3, 3)),
    )
    private val ARP_MINOR: Map<Int, HandTables> = mapOf(
        9 to A_C, 2 to A_C, 4 to A_C, 0 to A_C, 5 to A_C, 7 to A_C, 11 to A_C, 3 to A_C,
        6 to A_BLACK, 1 to A_BLACK, 8 to A_BLACK,
        10 to HandTables(t("231", 2, 2), t("321", 3, 3)),
    )

    private fun isBlack(pitch: Int) = Math.floorMod(pitch, 12) in intArrayOf(1, 3, 6, 8, 10)

    /** Digitación de un acorde de cuatro sonidos (séptima): pulgar en la fundamental si es blanca, si no en la primera
     * blanca por encima (derecha) o en la blanca más aguda (izquierda). */
    private fun seventh(rootPc: Int, intervals: IntArray): HandTables {
        val pcs = intervals.map { Math.floorMod(rootPc + it, 12) }
        val whites = pcs.indices.filter { !isBlack(pcs[it]) }
        val tr = if (!isBlack(pcs[0])) 0 else whites.firstOrNull() ?: 0
        val tl = if (!isBlack(pcs[0])) 0 else whites.lastOrNull() ?: 0
        val rh = IntArray(4) { d -> Math.floorMod(d - tr, 4) + 1 }
        val lh = IntArray(4) { d -> Math.floorMod(tl - d, 4) + 1 }
        return HandTables(Table(rh, if (rh[0] >= 4) 2 else rh[0], if (rh[0] == 1) 5 else rh[0]),
            Table(lh, if (lh[0] == 1) 5 else lh[0], lh[0]))
    }

    /**
     * Pone el dedo a cada nota del ejercicio. [tonicPc] es la tónica (0 = Do); [scale], los intervalos de la escala.
     */
    fun apply(spec: TechniqueSpec, notes: List<ScoreNote>, tonicPc: Int, scale: IntArray): List<ScoreNote> {
        val minor = spec.key.endsWith("m")
        val out = HashMap<ScoreNote, Int>()
        for (hand in Hand.entries) {
            val ns = notes.filter { it.hand == hand }
            if (ns.isEmpty()) continue
            val right = hand == Hand.RIGHT
            fun degreeIn(pcs: IntArray, root: Int, p: Int): Int = pcs.indexOf(Math.floorMod(p - root, 12))
            when (spec.type) {
                TechniqueType.ESCALA, TechniqueType.ESCALA_CONTRARIA, TechniqueType.ESCALA_DECIMAS -> {
                    val tb = (if (minor) SCALE_MINOR else SCALE_MAJOR).getValue(tonicPc)
                    linear(ns, if (right) tb.rh else tb.lh, right, out) { degreeIn(scale, tonicPc, it) }
                }
                TechniqueType.ARPEGIO -> {
                    val tb = (if (minor) ARP_MINOR else ARP_MAJOR).getValue(tonicPc)
                    val tri = if (minor) intArrayOf(0, 3, 7) else intArrayOf(0, 4, 7)
                    linear(ns, if (right) tb.rh else tb.lh, right, out) { degreeIn(tri, tonicPc, it) }
                }
                TechniqueType.ARPEGIO_7, TechniqueType.ARPEGIO_DIS7 -> {
                    val dim = spec.type == TechniqueType.ARPEGIO_DIS7
                    val root = Math.floorMod(tonicPc + if (dim) 11 else 7, 12)
                    val iv = if (dim) intArrayOf(0, 3, 6, 9) else intArrayOf(0, 4, 7, 10)
                    val tb = seventh(root, iv)
                    linear(ns, if (right) tb.rh else tb.lh, right, out) { degreeIn(iv, root, it) }
                }
                TechniqueType.CROMATICA -> chromatic(ns, right, out)
                TechniqueType.ESCALA_OCTAVAS -> for (g in ns.groupBy { it.startBeat }.values) {
                    val lo = g.minBy { it.pitch }; val hi = g.maxBy { it.pitch }
                    if (right) { out[lo] = 1; out[hi] = if (isBlack(hi.pitch)) 4 else 5 }
                    else { out[hi] = 1; out[lo] = if (isBlack(lo.pitch)) 4 else 5 }
                }
                TechniqueType.ESCALA_TERCERAS -> thirds(ns, right, tonicPc, scale, out)
                TechniqueType.CINCO_DEDOS, TechniqueType.ESTUDIO -> {
                    val low = ns.minOf { it.pitch }
                    val lowDeg = degreeIn(scale, tonicPc, low)
                    for (n in ns) {
                        // grado dentro de la posición de cinco dedos (0 = la nota más grave)
                        var k = degreeIn(scale, tonicPc, n.pitch) - lowDeg
                        k = Math.floorMod(k, 7)
                        out[n] = if (right) k + 1 else 5 - k
                    }
                }
                TechniqueType.ACORDES -> chords(ns, right, out)
            }
        }
        return notes.map { n -> out[n]?.takeIf { it in 1..5 }?.let { n.copy(finger = it) } ?: n }
    }

    // ---- Para la digitación automática de las obras: pasajes de escala, arpegio o cromática ----

    private val MAJOR = intArrayOf(0, 2, 4, 5, 7, 9, 11)
    private val HARM_MINOR = intArrayOf(0, 2, 3, 5, 7, 8, 11)
    private val MEL_MINOR = intArrayOf(0, 2, 3, 5, 7, 9, 11)

    /** Dedos de libro para un pasaje de escala (notas de una mano, en orden) en la tonalidad [tonicPc]. */
    internal fun scaleRun(ns: List<ScoreNote>, tonicPc: Int, minor: Boolean, melodic: Boolean, right: Boolean): Map<ScoreNote, Int> {
        val tb = (if (minor) SCALE_MINOR else SCALE_MAJOR).getValue(Math.floorMod(tonicPc, 12))
        val sc = if (!minor) MAJOR else if (melodic) MEL_MINOR else HARM_MINOR
        val out = HashMap<ScoreNote, Int>()
        linear(ns, if (right) tb.rh else tb.lh, right, out) { sc.indexOf(Math.floorMod(it - tonicPc, 12)) }
        return out
    }

    /** Dedos de libro para un arpegio en estado fundamental sobre [rootPc]. */
    internal fun arpeggioRun(ns: List<ScoreNote>, rootPc: Int, minor: Boolean, right: Boolean): Map<ScoreNote, Int> {
        val tb = (if (minor) ARP_MINOR else ARP_MAJOR).getValue(Math.floorMod(rootPc, 12))
        val tri = if (minor) intArrayOf(0, 3, 7) else intArrayOf(0, 4, 7)
        val out = HashMap<ScoreNote, Int>()
        linear(ns, if (right) tb.rh else tb.lh, right, out) { tri.indexOf(Math.floorMod(it - rootPc, 12)) }
        return out
    }

    internal fun chromaticRun(ns: List<ScoreNote>, right: Boolean): Map<ScoreNote, Int> =
        HashMap<ScoreNote, Int>().also { chromatic(ns, right, it) }

    /**
     * Tonalidad de un pasaje de escala: las que contienen todas sus notas (mayor, menor armónica o melódica),
     * prefiriendo la de la obra, la que empieza o acaba en su tónica y la más cercana en el círculo de quintas.
     * Devuelve (tónica, menor, melódica) o null si ninguna encaja.
     */
    internal fun scaleKey(pitches: List<Int>, keyFifths: Int?, keyMinor: Boolean): Triple<Int, Boolean, Boolean>? {
        val pcs = pitches.map { Math.floorMod(it, 12) }.toSet()
        val homeMajor = keyFifths?.let { Math.floorMod(it * 7, 12) }
        val home = homeMajor?.let { if (keyMinor) Math.floorMod(it + 9, 12) else it }
        var best: Triple<Int, Boolean, Boolean>? = null; var bestScore = -1e9
        for (t in 0 until 12) for ((mode, sc) in listOf(0 to MAJOR, 1 to HARM_MINOR, 2 to MEL_MINOR)) {
            if (!pcs.all { Math.floorMod(it - t, 12) in sc }) continue
            val minor = mode > 0
            var score = 0.0
            if (home != null && t == home && minor == keyMinor) score += 4.0
            if (Math.floorMod(pitches.first(), 12) == t) score += 1.0
            if (Math.floorMod(pitches.last(), 12) == t) score += 1.5
            if (mode == 2) score -= 0.5
            if (homeMajor != null) {
                val f = (0 until 12).first { Math.floorMod(it * 7, 12) == Math.floorMod(t + if (minor) 3 else 0, 12) }.let { if (it > 6) it - 12 else it }
                val d = Math.abs(f - keyFifths!!).let { minOf(it, 12 - it) }
                score -= 0.4 * d
            }
            if (score > bestScore) { bestScore = score; best = Triple(t, minor, mode == 2) }
        }
        return best
    }

    /** Si las alturas son un acorde perfecto mayor o menor, su fundamental y si es menor. */
    internal fun triad(pcs: Set<Int>): Pair<Int, Boolean>? {
        if (pcs.size != 3) return null
        for (r in pcs) {
            val rel = pcs.map { Math.floorMod(it - r, 12) }.toSet()
            if (rel == setOf(0, 4, 7)) return r to false
            if (rel == setOf(0, 3, 7)) return r to true
        }
        return null
    }

    /**
     * Escalas y arpegios de una voz: el dedo de cada grado según la tabla, y en los extremos el dedo de empezar y de
     * terminar (Do mayor: la tónica de abajo con 1 en la derecha y 5 en la izquierda, la de arriba con 5 y 1).
     */
    private fun linear(ns: List<ScoreNote>, tb: Table, right: Boolean, out: MutableMap<ScoreNote, Int>, degree: (Int) -> Int) {
        val sorted = ns.sortedBy { it.startBeat }
        val lo = sorted.minOf { it.pitch }; val hi = sorted.maxOf { it.pitch }
        val f = IntArray(sorted.size) { i -> degree(sorted[i].pitch).let { d -> if (d < 0) 0 else tb.cycle[d] } }
        for (i in sorted.indices) {
            val n = sorted[i]
            val d = degree(n.pitch)
            if (d < 0) continue
            val neighbour = (sorted.getOrNull(i + 1) ?: sorted.getOrNull(i - 1))?.let { f[sorted.indexOf(it)] }
            f[i] = when {
                n.pitch == lo && d == 0 -> tb.bottom
                n.pitch == hi && d == 0 -> tb.top
                // Extremos que no son la tónica (escala en décimas): no dar la vuelta con el pulgar
                right && n.pitch == hi && f[i] == 1 -> minOf(5, (sorted.getOrNull(i - 1)?.let { f[i - 1] } ?: 4) + 1)
                !right && n.pitch == lo && f[i] == 1 -> minOf(5, (neighbour ?: 4) + 1)
                else -> f[i]
            }
        }
        sorted.forEachIndexed { i, n -> out[n] = f[i] }
    }

    /** Cromática: 3 en las negras, 1 en las blancas; 2 en Fa y Do (derecha) o en Mi y Si (izquierda). */
    private fun chromatic(ns: List<ScoreNote>, right: Boolean, out: MutableMap<ScoreNote, Int>) {
        val lo = ns.minOf { it.pitch }
        for (n in ns) {
            val pc = Math.floorMod(n.pitch, 12)
            out[n] = when {
                isBlack(n.pitch) -> 3
                right && (pc == 5 || pc == 0) -> if (n.pitch == lo) 1 else 2
                !right && (pc == 4 || pc == 11) -> 2
                else -> 1
            }
        }
    }

    /**
     * Terceras dobles: cada octava se reparte en grupos de 3+2+2 grados; en cada grupo la derecha toca 1-3, 2-4, 3-5
     * (el pulgar pasa por debajo para empezar el grupo siguiente) y la izquierda, en espejo, 5-3, 4-2, 3-1 subiendo.
     * Se elige el reparto que deja el pulgar en teclas blancas (y, si se puede, en la tónica).
     */
    private fun thirds(ns: List<ScoreNote>, right: Boolean, tonicPc: Int, scale: IntArray, out: MutableMap<ScoreNote, Int>) {
        fun pcOf(d: Int) = Math.floorMod(tonicPc + scale[Math.floorMod(d, 7)], 12)
        fun black(pc: Int) = pc in intArrayOf(1, 3, 6, 8, 10)
        // pos[d]: posición del grado d dentro de su grupo (0 = el primero subiendo) y tamaño del grupo
        var best: IntArray? = null; var bestSize: IntArray? = null; var bestCost = Double.MAX_VALUE
        for (start in 0 until 7) for (pattern in listOf(intArrayOf(3, 2, 2), intArrayOf(2, 3, 2), intArrayOf(2, 2, 3))) {
            val pos = IntArray(7); val size = IntArray(7)
            var d = start
            for (len in pattern) for (k in 0 until len) { pos[Math.floorMod(d, 7)] = k; size[Math.floorMod(d, 7)] = len; d++ }
            var cost = 0.0
            for (deg in 0 until 7) {
                val lowPc = pcOf(deg); val highPc = pcOf(deg + 2)
                if (right) {
                    // pulgar (nota de abajo) al empezar cada grupo; 5 (nota de arriba) al acabar uno de tres
                    if (pos[deg] == 0 && black(lowPc)) cost += 3.0
                    if (pos[deg] == 2 && black(highPc)) cost += 1.0
                    if (pos[deg] == 0 && deg == 0) cost -= 0.5
                    if (pos[deg] == 0 && size[deg] == 3 && deg == 0) cost -= 0.3
                } else {
                    // izquierda: pulgar (nota de arriba) al acabar cada grupo; 5 (nota de abajo) al empezar uno de tres
                    val last = pos[deg] == size[deg] - 1
                    if (last && black(highPc)) cost += 3.0
                    if (pos[deg] == 0 && size[deg] == 3 && black(lowPc)) cost += 1.0
                    if (last && deg == 0) cost -= 0.5
                    if (last && size[deg] == 3 && deg == 0) cost -= 0.3
                }
            }
            if (cost < bestCost - 1e-9) { bestCost = cost; best = pos; bestSize = size }
        }
        val pos = best!!; val size = bestSize!!
        // dedos (abajo, arriba) de cada grado
        fun pair(deg: Int): Pair<Int, Int> {
            val d = Math.floorMod(deg, 7)
            return if (right) (pos[d] + 1) to (pos[d] + 3)
            else { val fromEnd = size[d] - 1 - pos[d]; (fromEnd + 3) to (fromEnd + 1) }
        }
        val groups = ns.groupBy { it.startBeat }.toSortedMap().values.toList()
        val lowNotes = groups.map { g -> g.minBy { it.pitch } }
        val minLow = lowNotes.minOf { it.pitch }; val maxLow = lowNotes.maxOf { it.pitch }
        for (g in groups) {
            val lo = g.minBy { it.pitch }; val hi = g.maxBy { it.pitch }
            val idx = scale.indexOf(Math.floorMod(lo.pitch - tonicPc, 12)).let { if (it < 0) 0 else it }
            var (fl, fh) = pair(idx)
            if (right && lo.pitch == maxLow && fl == 1) {
                // arriba del todo no se pasa el pulgar: se sigue el grupo anterior (2-4 → 3-5)
                val prev = pair(idx - 1); if (prev.first < 3) { fl = prev.first + 1; fh = prev.second + 1 }
            }
            if (!right && lo.pitch == minLow && fh == 1) {
                val next = pair(idx + 1); if (next.first < 5) { fl = next.first + 1; fh = next.second + 1 }
            }
            out[lo] = fl; if (hi !== lo) out[hi] = fh
        }
    }

    /** Acordes I-IV-I-V-I: la derecha 1-3-5 en el I y 1-2-5 en el IV y el V; la izquierda, bajos de una nota. */
    private fun chords(ns: List<ScoreNote>, right: Boolean, out: MutableMap<ScoreNote, Int>) {
        val groups = ns.groupBy { it.startBeat }.toSortedMap().values.toList()
        if (right) {
            groups.forEachIndexed { i, g ->
                val s = g.sortedBy { it.pitch }
                val fs = when (s.size) { 1 -> listOf(1); 2 -> listOf(1, 5); else -> listOf(1, if (i % 2 == 0) 3 else 2, 5) }
                s.forEachIndexed { k, n -> out[n] = fs.getOrElse(k) { 5 } }
            }
        } else {
            val pitches = ns.map { it.pitch }.distinct().sorted()
            val lo = pitches.first(); val hi = pitches.last()
            for (n in ns) out[n] = when (n.pitch) {
                lo -> 5
                hi -> 1
                else -> if (hi - n.pitch <= 2) 2 else 3
            }
        }
    }
}
