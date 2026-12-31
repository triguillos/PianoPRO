package com.pianopro.core.game

import kotlin.random.Random

/** Lo que se puede añadir al juego, cada cosa con su interruptor: que pida el acorde en una octava, y que salgan inversiones. */
data class ZinnoExtras(val octaves: Boolean = false, val inversions: Boolean = false)

/** Una pantalla del juego. Cada tres hay acorde nuevo: primero lenta, luego media y luego rápida. */
data class ZinnoLevel(
    /** Con qué número se guardan sus estrellas: no cambia nunca, se jueguen o no inversiones. */ val id: Int,
    /** Qué número de pantalla se ve. */ val number: Int, val speed: Speed,
    /** Los que se enseñan antes de empezar (solo en la lenta). */ val fresh: List<GameChord>,
    /** El acorde (o los dos) que trae su grupo de tres pantallas: sale más que los otros. */ val star: List<GameChord>,
    /** Cuántos acordes hay que tocar. */ val length: Int,
    /** Los que usa esta pantalla, sin repetir. */ val pool: List<GameChord>,
    /** Nota de la tonalidad (0 = Do), siempre mayor. */ val key: Int,
    val bpm: Double, val beatsPerChord: Int,
    /** Octavas en las que se pide el acorde (vacío = vale cualquiera). */ val octaves: List<Int> = emptyList(),
    /** Es la primera pantalla que pide una octava nueva: hay que contarlo antes. */ val newOctave: Boolean = false,
) {
    enum class Speed(val label: String) { LENTA("lenta"), MEDIA("media"), RAPIDA("rápida") }
    val secondsPerChord get() = beatsPerChord * 60 / bpm

    /** La octava de cada acorde de la partida: la primera vez la central, y luego van cambiando. */
    fun places(rnd: Random): List<Int?> = List(length) { if (octaves.isEmpty()) null else if (it == 0) 4 else octaves.random(rnd) }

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

/** Las pantallas del juego, según lo que se haya activado. */
class ZinnoLevels private constructor(val extras: ZinnoExtras) {
    val all: List<ZinnoLevel> = buildList {
        val known = HashSet<Int>()
        for (d in WORLDS) {
            if (d.slash && !extras.inversions) continue
            val round = d.pool.split(' ').map { GameChord.of(it) }
            val fresh = d.fresh.split(' ').map { GameChord.of(it) }
            for (s in ZinnoLevel.Speed.entries) {
                val (bpm, beats, rounds) = when (s) {
                    ZinnoLevel.Speed.LENTA -> Triple(72.0, 8, 2); ZinnoLevel.Speed.MEDIA -> Triple(92.0, 8, 3); ZinnoLevel.Speed.RAPIDA -> Triple(84.0, 4, 4)
                }
                val octaves = if (extras.octaves) octaves(d, s) else emptyList()
                add(ZinnoLevel(d.id + s.ordinal, size + 1, s, if (s == ZinnoLevel.Speed.LENTA) fresh else emptyList(),
                    round.filter { r -> fresh.any { it.symbol == r.symbol } }, rounds * 4, round, d.key, bpm + d.lift, beats, octaves, known.addAll(octaves)))
            }
        }
    }
    val count get() = all.size
    fun level(n: Int) = all.getOrNull(n - 1)
    /** La pantalla por la que se va: la primera sin superar. */
    fun next(stars: Map<Int, Int>): Int = all.firstOrNull { (stars[it.id] ?: 0) == 0 }?.number ?: count

    /**
     * Un acorde nuevo y sus tres pantallas, que guardan las estrellas en [id] y los dos siguientes. [octaves]: 0 = no se piden, 1 = la 4 y
     * la 5, 2 = también la 3.
     */
    private class World(val id: Int, val fresh: String, val key: Int, val pool: String, val octaves: Int) {
        val slash = '/' in fresh
        /** Las del principio van un pelo más despacio. */
        val lift = if (slash) 4 else id / 3
    }

    companion object {
        /**
         * Cada uno trae algo nuevo y se junta con acordes de su misma tonalidad, el de casa primero. El orden es el de «Piano moderno». Las
         * inversiones (la barra) llegan como en su unidad 16: de un acorde que ya se sabe y de una en una.
         */
        private val WORLDS = listOf(
            World(1, "C", 0, "C", 0),
            World(4, "G", 0, "C G", 0),
            World(7, "F", 0, "C F G", 0),
            World(10, "Am", 0, "C Am F G", 1),
            World(101, "C/E", 0, "C C/E F G", 0),
            World(104, "G/B", 0, "C G/B Am F", 0),
            World(13, "Dm", 0, "C Am Dm G", 1),
            World(107, "C/G", 0, "C F C/G G", 0),
            World(110, "F/C", 0, "C F/C G/B Am", 0),
            World(16, "Em", 0, "C Em F G", 1),
            World(19, "G7", 0, "C F G7", 2),
            World(22, "D", 7, "G D Em C", 2),
            World(113, "D/F#", 7, "G D/F# Em C", 1),
            World(25, "A", 2, "D G A", 2),
            World(116, "Am/C", 0, "C Am/C F G/B", 1),
            World(28, "E", 9, "A D E", 2),
            World(31, "Bb", 5, "F Bb C", 2),
            World(34, "Am7 Dm7", 0, "C Am7 Dm7 G7", 2),
            World(37, "Cmaj7", 0, "Cmaj7 Am7 Dm7 G7", 2),
        )

        /**
         * Las octavas llegan poco a poco: primero la central y la de arriba, luego también la de abajo. En la lenta, donde se aprende el
         * acorde, tardan más, y con las inversiones solo se juntan al final, en las rápidas.
         */
        private fun octaves(d: World, s: ZinnoLevel.Speed): List<Int> = when {
            d.octaves == 0 || d.slash && s != ZinnoLevel.Speed.RAPIDA -> emptyList()
            s == ZinnoLevel.Speed.LENTA -> if (d.id >= 28) listOf(4, 5) else emptyList()
            d.octaves == 2 -> listOf(3, 4, 5)
            else -> listOf(4, 5)
        }

        private val made = HashMap<ZinnoExtras, ZinnoLevels>()
        fun of(extras: ZinnoExtras = ZinnoExtras()): ZinnoLevels = synchronized(made) { made.getOrPut(extras) { ZinnoLevels(extras) } }
    }
}
