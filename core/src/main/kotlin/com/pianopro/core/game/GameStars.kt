package com.pianopro.core.game

/** Las estrellas de las pantallas de un juego, tal como se guardan: «1=3;2=2». */
object GameStars {
    fun parse(s: String?): Map<Int, Int> = s.orEmpty().split(';').mapNotNull { e ->
        val k = e.substringBefore('=').toIntOrNull() ?: return@mapNotNull null
        val v = e.substringAfter('=', "").toIntOrNull() ?: return@mapNotNull null
        k to v.coerceIn(0, 3)
    }.toMap()
    fun write(m: Map<Int, Int>) = m.toSortedMap().entries.joinToString(";") { "${it.key}=${it.value}" }
    /** La pantalla por la que se va: la primera sin superar. */
    fun next(m: Map<Int, Int>, count: Int): Int = (1..count).firstOrNull { (m[it] ?: 0) == 0 } ?: count
}
