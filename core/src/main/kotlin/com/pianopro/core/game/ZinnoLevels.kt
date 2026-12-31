package com.pianopro.core.game

import kotlin.random.Random

/** Una pantalla del juego. Cada tres hay acorde nuevo: primero lenta, luego media y luego rápida. */
data class ZinnoLevel(
    val number: Int, val world: Int, val speed: Speed,
    /** Los que se enseñan antes de empezar (solo en la lenta). */ val fresh: List<GameChord>,
    /** El acorde (o los dos) que trae su grupo de tres pantallas: sale más que los otros. */ val star: List<GameChord>,
    /** Cuántos acordes hay que tocar. */ val length: Int,
    /** Los que usa esta pantalla, sin repetir. */ val pool: List<GameChord>,
    /** Nota de la tonalidad (0 = Do), siempre mayor. */ val key: Int,
    val bpm: Double, val beatsPerChord: Int,
) {
    enum class Speed(val label: String) { LENTA("lenta"), MEDIA("media"), RAPIDA("rápida") }
    val secondsPerChord get() = beatsPerChord * 60 / bpm

    /**
     * El orden en que salen los acordes, distinto en cada partida para que se aprendan ellos y no la secuencia. Empieza en casa, salen
     * todos, el nuevo más que los demás, y ninguno más de dos veces seguidas. Todos son de la misma tonalidad: la música, que se hace
     * con este orden, encaja siempre.
     */
    fun order(rnd: Random): List<GameChord> {
        if (pool.size == 1) return List(length) { pool[0] }
        while (true) {
            val out = arrayListOf(pool[0])
            while (out.size < length) {
                val last = out.last()
                val odds = pool.map { c -> (if (c in star) 1.8 else 1.0) * when { c != last -> 1.0; out.size > 1 && out[out.size - 2] == c -> 0.0; else -> 0.35 } }
                var x = rnd.nextDouble() * odds.sum(); var i = 0
                while (i < odds.lastIndex && x >= odds[i]) { x -= odds[i]; i++ }
                out += pool[i]
            }
            if (pool.all { it in out } && star.all { s -> out.count { it == s } >= length / pool.size }) return out
        }
    }
}

object ZinnoLevels {
    private class World(val fresh: String, val key: Int, val pool: String)

    /** Cada mundo trae algo nuevo y se junta con acordes de su misma tonalidad, el de casa primero. El orden es el de «Piano moderno». */
    private val worlds = listOf(
        World("C", 0, "C"),
        World("G", 0, "C G"),
        World("F", 0, "C F G"),
        World("Am", 0, "C Am F G"),
        World("Dm", 0, "C Am Dm G"),
        World("Em", 0, "C Em F G"),
        World("G7", 0, "C F G7"),
        World("D", 7, "G D Em C"),
        World("A", 2, "D G A"),
        World("E", 9, "A D E"),
        World("Bb", 5, "F Bb C"),
        World("Am7 Dm7", 0, "C Am7 Dm7 G7"),
        World("Cmaj7", 0, "Cmaj7 Am7 Dm7 G7"),
    )

    val all: List<ZinnoLevel> = worlds.flatMapIndexed { w, d ->
        val round = d.pool.split(' ').map { GameChord.of(it) }
        val fresh = d.fresh.split(' ').map { GameChord.of(it) }
        ZinnoLevel.Speed.entries.map { s ->
            val (bpm, beats, rounds) = when (s) {
                ZinnoLevel.Speed.LENTA -> Triple(72.0, 8, 2); ZinnoLevel.Speed.MEDIA -> Triple(92.0, 8, 3); ZinnoLevel.Speed.RAPIDA -> Triple(84.0, 4, 4)
            }
            ZinnoLevel(w * 3 + s.ordinal + 1, w, s, if (s == ZinnoLevel.Speed.LENTA) fresh else emptyList(),
                round.filter { r -> fresh.any { it.symbol == r.symbol } }, rounds * 4, round, d.key, bpm + w, beats)
        }
    }
    fun level(n: Int) = all.getOrNull(n - 1)
    val count get() = all.size
}
