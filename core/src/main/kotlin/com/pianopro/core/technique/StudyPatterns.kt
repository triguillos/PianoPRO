package com.pianopro.core.technique

import com.pianopro.core.model.Hand
import com.pianopro.core.model.ScoreNote

/**
 * Estudios de cinco dedos (al estilo de los primeros estudios de Beyer o Czerny): la mano no se mueve,
 * cada dedo toca siempre la misma tecla. Grados 0-4 = dedos 1-5 en la mano derecha.
 * Notación: grado + duración (w h q e, '.' = puntillo); 'r' = silencio; '|' = compás.
 */
object StudyPatterns {
    private val PATTERNS: List<Pair<String, String>> = listOf(
        "Escalones" to "0q 1q 2q 3q | 4q 3q 2q 1q | 0q 1q 2q 3q | 4w | 4q 3q 2q 1q | 0q 1q 2q 3q | 4q 3q 2q 1q | 0w",
        "Notas repetidas" to "0q 0q 1q 1q | 2q 2q 3q 3q | 4q 4q 3q 3q | 2h 2h | 2q 2q 1q 1q | 0q 0q 1q 1q | 2q 2q 1q 1q | 0w",
        "Blancas y negras" to "0h 1h | 2q 3q 4h | 4h 3h | 2q 1q 0h | 2h 3h | 4q 3q 2h | 1h 2q 1q | 0w",
        "Terceras" to "0q 2q 1q 3q | 2q 4q 2h | 4q 2q 3q 1q | 2q 0q 2h | 0q 2q 4q 2q | 1q 3q 2h | 3q 1q 2q 1q | 0w",
        "Saltos" to "0q 2q 4q 2q | 0h 4h | 4q 2q 0q 2q | 4w | 0q 4q 2q 4q | 0h 2h | 4q 3q 2q 1q | 0w",
        "Puntillo" to "0q. 1e 2q 2q | 3q. 2e 1h | 2q. 3e 4q 4q | 3q. 2e 1h | 0q. 1e 2q 3q | 4q. 3e 2h | 3q. 2e 1q 1q | 0w",
        "Corcheas" to "0e 1e 2e 3e 4q 4q | 4e 3e 2e 1e 0q 0q | 0e 2e 1e 3e 2q 2q | 2e 3e 4e 3e 2h | 4e 3e 2e 1e 0q 0q | 0e 1e 2e 3e 4q 4q | 4e 3e 2e 1e 2e 1e 0q | 0w",
        "Bordados" to "2q 3q 2q 1q | 2h 2h | 2q 1q 2q 3q | 2w | 0q 1q 0q 1q | 2q 3q 2q 3q | 4q 3q 2q 1q | 0w",
    )

    val count get() = PATTERNS.size
    fun name(i: Int) = PATTERNS[i.mod(PATTERNS.size)].first

    private class N(val deg: Int, val start: Double, val dur: Double)

    private fun parse(i: Int): List<N> {
        val out = mutableListOf<N>()
        var t = 0.0
        for (tok in PATTERNS[i.mod(PATTERNS.size)].second.replace("|", " ").split(Regex("\\s+")).filter { it.isNotEmpty() }) {
            val dotted = tok.endsWith(".")
            val core = tok.removeSuffix(".")
            val base = when (core.last()) { 'w' -> 4.0; 'h' -> 2.0; 'q' -> 1.0; 'e' -> 0.5; else -> 1.0 }
            val d = if (dotted) base * 1.5 else base
            if (core[0] != 'r') out += N(core.dropLast(1).toInt(), t, d)
            t += d
        }
        return out
    }

    fun build(spec: TechniqueSpec, scale: IntArray, rhRoot: Int, lhRoot: Int): List<ScoreNote> {
        val ns = parse(spec.pattern)
        val five = (0..4).map { scale[it] }
        val play = if (spec.staccato) 0.45 else 0.95
        val out = mutableListOf<ScoreNote>()
        fun add(n: N, root: Int, deg: Int, hand: Hand, offset: Double = 0.0) {
            val last = n === ns.last()
            out += ScoreNote(root + five[deg], n.start + offset, n.dur * (if (last || n.dur >= 2.0) 0.95 else play), if (hand == Hand.RIGHT) 82 else 74, hand)
        }
        when (spec.hands) {
            TechniqueHands.MD -> ns.forEach { add(it, rhRoot, it.deg, Hand.RIGHT) }
            // Mano izquierda: el pulgar en la nota más aguda, así que se invierte el sentido (dedo 1 = grado 4)
            TechniqueHands.MI -> ns.forEach { add(it, lhRoot, 4 - it.deg, Hand.LEFT) }
            TechniqueHands.MJ -> when (spec.mode) {
                StudyMode.PARALELO -> ns.forEach { add(it, rhRoot, it.deg, Hand.RIGHT); add(it, lhRoot, it.deg, Hand.LEFT) }
                StudyMode.CONTRARIO -> ns.forEach { add(it, rhRoot, it.deg, Hand.RIGHT); add(it, lhRoot, 4 - it.deg, Hand.LEFT) }
                StudyMode.ALTERNO -> {
                    // La derecha toca los compases 1-2, la izquierda los repite (compases 3-4), y así sucesivamente
                    val firstHalf = ns.filter { it.start < 16.0 }
                    for (phrase in 0 until 2) {
                        val seg = firstHalf.filter { it.start >= phrase * 8.0 && it.start < phrase * 8.0 + 8.0 }
                        seg.forEach { n ->
                            add(N(n.deg, n.start + phrase * 8.0, n.dur), rhRoot, n.deg, Hand.RIGHT)
                            add(N(n.deg, n.start + phrase * 8.0 + 8.0, n.dur), lhRoot, n.deg, Hand.LEFT)
                        }
                    }
                    // final juntas
                    out += ScoreNote(rhRoot, 32.0, 3.8, 82, Hand.RIGHT)
                    out += ScoreNote(lhRoot, 32.0, 3.8, 74, Hand.LEFT)
                }
            }
        }
        return out
    }
}
