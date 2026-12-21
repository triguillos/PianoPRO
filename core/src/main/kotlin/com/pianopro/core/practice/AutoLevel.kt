package com.pianopro.core.practice

import kotlin.math.roundToInt

/**
 * Autonivel del acompañamiento: sigue la fuerza (velocity) con la que tocas y calcula la de las notas que toca
 * la app para que suenen parejas a las tuyas, en vez de con un volumen fijo.
 *
 * - Tu fuerza es una media que se va moviendo con tus últimas notas (las notas sueltas muy flojas o muy fuertes
 *   apenas la mueven), así el acompañamiento no da saltos.
 * - El acompañamiento conserva sus propios matices: una nota que en la partitura es más suave que las demás
 *   sigue siéndolo, solo que alrededor de tu nivel.
 * - [balance] = el acompañamiento respecto a ti (0.9 = un poco por debajo, para que tu melodía se oiga encima).
 */
class AutoLevel(start: Double = DEFAULT_PLAYER) {
    /** Tu fuerza media (1-127). */
    var player: Double = start.coerceIn(MIN, MAX); private set
    private var heard = 0

    /** Apunta una nota tuya. */
    fun onPlayed(velocity: Int) {
        if (velocity <= 0) return
        val v = velocity.toDouble().coerceIn(MIN, MAX)
        // Las primeras notas pesan más: el nivel se encuentra enseguida y luego solo se ajusta poco a poco.
        val a = if (heard < 4) 0.5 else ALPHA
        player += a * (v - player)
        heard++
    }

    /**
     * Fuerza para una nota del acompañamiento: [noteVel] es la de la partitura y [reference] la fuerza típica
     * del acompañamiento (ver [reference]).
     */
    fun velocityFor(noteVel: Int, reference: Double, balance: Double): Int {
        val rel = if (reference > 0) (noteVel / reference).coerceIn(0.5, 1.5) else 1.0
        return (player * balance * rel).roundToInt().coerceIn(MIN_OUT, 127)
    }

    companion object {
        const val DEFAULT_PLAYER = 72.0
        const val ALPHA = 0.15
        private const val MIN = 15.0
        private const val MAX = 127.0
        /** Ni siquiera tocando muy suave baja de aquí: que el acompañamiento no desaparezca. */
        const val MIN_OUT = 20

        /** Fuerza típica de unas notas (la mediana: unos acentos sueltos no la cambian). */
        fun reference(velocities: List<Int>): Double {
            if (velocities.isEmpty()) return 0.0
            val s = velocities.sorted()
            return if (s.size % 2 == 1) s[s.size / 2].toDouble() else (s[s.size / 2 - 1] + s[s.size / 2]) / 2.0
        }
    }
}
