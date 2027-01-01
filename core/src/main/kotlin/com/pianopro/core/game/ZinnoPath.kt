package com.pianopro.core.game

/** El camino de Hathor por la fachada: cinco plantas en zigzag, con una escalera al final de cada una, y la azotea. */
object ZinnoPath {
    const val LEFT = 34; const val RIGHT = 262
    const val GROUND = 226; const val FLOOR = 34; const val FLOORS = 5
    private const val RUN = (RIGHT - LEFT).toDouble()
    private const val STAGE = RUN + FLOOR
    /** Donde acaba, al lado de Zinna. */ const val END_X = 108
    const val LENGTH = FLOORS * STAGE + (RIGHT - END_X)

    class Spot(val x: Int, val feet: Int, val left: Boolean, val climbing: Boolean)
    fun at(s: Double): Spot {
        val d = s.coerceIn(0.0, LENGTH); val k = (d / STAGE).toInt().coerceAtMost(FLOORS); val r = d - k * STAGE
        val left = k % 2 == 1; val feet = GROUND - k * FLOOR
        return if (r <= RUN) Spot((if (left) RIGHT - r else LEFT + r).toInt(), feet, left, false)
        else Spot(if (left) LEFT else RIGHT, (feet - (r - RUN)).toInt(), left, true)
    }

    /** Sitio del cruce número [i] de [n]: repartidos por las cinco plantas y lejos de las escaleras. */
    fun target(i: Int, n: Int): Double {
        val s = 50 + (FLOORS * STAGE - 100) * i / (n - 1.0)
        val k = (s / STAGE).toInt()
        return k * STAGE + (s - k * STAGE).coerceIn(34.0, RUN - 34)
    }
}
