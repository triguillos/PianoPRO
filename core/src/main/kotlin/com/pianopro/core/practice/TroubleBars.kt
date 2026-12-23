package com.pianopro.core.practice

/** Lo que se ha tocado en una vuelta del ensayo: compases con algún fallo y compases enteros sin ninguno. */
data class BarPass(val failed: Set<Int>, val clean: Set<Int>) {
    fun shift(by: Int) = if (by == 0) this else BarPass(failed.map { it + by }.toSet(), clean.map { it + by }.toSet())
    val isEmpty: Boolean get() = failed.isEmpty() && clean.isEmpty()
    companion object { val NONE = BarPass(emptySet(), emptySet()) }
}

/**
 * Los compases donde el alumno tropieza de verdad. Cuenta vueltas, no notas: atascarse una vez en un compás, por muchas
 * teclas que se prueben, es un solo tropiezo. Hace falta repetirlo para que el compás cuente como difícil ([SHOWN]) y
 * tocarlo bien lo va borrando.
 */
object TroubleBars {
    /** Desde aquí se le enseña al alumno: dos vueltas seguidas con fallos, o tres si unas salen y otras no. */
    const val SHOWN = 1.7
    private const val MAX = 5.0

    /**
     * [cleanCounts] = false si se ha tocado una sola mano de una obra a dos: que salga así no quiere decir que salga entera.
     */
    fun update(before: Map<Int, Double>, passes: List<BarPass>, cleanCounts: Boolean = true): Map<Int, Double> {
        val m = HashMap(before)
        for (p in passes) {
            for (b in p.failed) m[b] = minOf(MAX, (m[b] ?: 0.0) + 1)
            if (cleanCounts) for (b in p.clean) m[b]?.let { v -> if (v / 2 < 0.3) m.remove(b) else m[b] = v / 2 }
        }
        return m
    }

    /** Los que hay que enseñar, con su peso. */
    fun shown(m: Map<Int, Double>): Map<Int, Int> = m.filterValues { it >= SHOWN }.mapValues { Math.round(it.value).toInt() }

    fun encode(m: Map<Int, Double>): String = m.toSortedMap().entries.joinToString(",") { "${it.key}:${Math.round(it.value * 1000) / 1000.0}" }
    fun decode(s: String?): Map<Int, Double> = s.orEmpty().split(",").mapNotNull { e ->
        val (b, v) = e.split(":").takeIf { it.size == 2 } ?: return@mapNotNull null
        (b.toIntOrNull() ?: return@mapNotNull null) to (v.toDoubleOrNull()?.takeIf { it > 0 } ?: return@mapNotNull null)
    }.toMap()
}
