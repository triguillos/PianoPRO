package com.pianopro.core.fingering

import com.pianopro.core.model.Hand
import java.io.InputStream

/**
 * Lo aprendido de digitaciones escritas por pianistas: con qué dedo se toca una nota según el dedo y la tecla de la
 * nota anterior. La tabla (`fingering/transitions.tsv`) la genera el test `FingeringTrain`; cada fila lleva
 * mano, intervalo, negra anterior, negra actual, dedo anterior y los cinco costes (-ln de la probabilidad).
 * El intervalo va en semitonos hacia el meñique, así que en la mano izquierda es positivo hacia el grave.
 * Sin tabla el coste es 0 y manda solo el modelo de reglas.
 */
object LearnedFingering {
    const val MAX_STEP = 14
    private const val STEPS = 2 * MAX_STEP + 1
    private const val SIZE = 2 * STEPS * 2 * 2 * 5 * 5

    private val table: FloatArray? by lazy {
        val file = System.getenv("FINGER_TABLE") // para entrenar y medir sin tocar el recurso
        val input = if (file != null) java.io.File(file).takeIf { it.isFile }?.inputStream()
            else LearnedFingering::class.java.getResourceAsStream("/fingering/transitions.tsv")
        input?.use { runCatching { parse(it) }.getOrNull() }
    }

    val available: Boolean get() = table != null

    /** Posición en la tabla de un paso de [d] semitonos (hacia el meñique) del dedo [f1] al [f2]. */
    fun index(hand: Hand, d: Int, black1: Boolean, black2: Boolean, f1: Int, f2: Int): Int {
        var k = if (hand == Hand.RIGHT) 0 else 1
        k = k * STEPS + d.coerceIn(-MAX_STEP, MAX_STEP) + MAX_STEP
        k = k * 2 + if (black1) 1 else 0
        k = k * 2 + if (black2) 1 else 0
        return (k * 5 + f1 - 1) * 5 + f2 - 1
    }

    fun cost(hand: Hand, d: Int, black1: Boolean, black2: Boolean, f1: Int, f2: Int): Double =
        table?.get(index(hand, d, black1, black2, f1, f2))?.toDouble() ?: 0.0

    private fun parse(input: InputStream): FloatArray {
        val t = FloatArray(SIZE)
        var rows = 0
        for (line in input.bufferedReader().lineSequence()) {
            if (line.isBlank() || line.startsWith("#")) continue
            val c = line.split('\t')
            val k = index(if (c[0] == "R") Hand.RIGHT else Hand.LEFT, c[1].toInt(), c[2] == "1", c[3] == "1", c[4].toInt(), 1)
            for (f in 0 until 5) t[k + f] = c[5 + f].toFloat()
            rows++
        }
        require(rows == SIZE / 5) { "Tabla de digitación incompleta: $rows filas" }
        return t
    }
}
