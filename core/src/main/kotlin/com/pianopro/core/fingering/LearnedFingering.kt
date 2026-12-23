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
    /** Lo más que se cuenta (en semitonos) hasta la nota más grave o más aguda del entorno. */
    const val MAX_REACH = 12
    private const val PLACES = 2 * (MAX_REACH + 1) * (MAX_REACH + 1) * 2
    /** Entorno de una nota: tantas notas (o acordes) antes y después, si empiezan a menos de [NEAR_BEATS] pulsos. */
    val NEAR = System.getenv("P_NEAR")?.toInt() ?: 3
    private const val NEAR_BEATS = 2.0

    private val table: FloatArray? by lazy {
        val file = System.getenv("FINGER_TABLE") // para entrenar y medir sin tocar el recurso
        val input = if (file != null) java.io.File(file).takeIf { it.isFile }?.inputStream()
            else LearnedFingering::class.java.getResourceAsStream("/fingering/transitions.tsv")
        input?.use { runCatching { parse(it) }.getOrNull() }
    }

    val available: Boolean get() = table != null

    // ---- Tres notas seguidas y acordes (filas T y C de la tabla) ----
    private val threes = HashMap<Int, IntArray>()
    private val chords = HashMap<String, FloatArray>()

    /** Intervalo de un grupo de tres notas: exacto hasta la quinta; más allá, por tramos. */
    fun threeStep(d: Int): Int { val a = kotlin.math.abs(d); return Integer.signum(d) * if (a <= 7) a else if (a <= 11) 8 else if (a == 12) 9 else 10 }
    private fun threeKey(f1: Int, f2: Int, d1: Int, d2: Int) = ((f1 * 6 + f2) * 21 + threeStep(d1) + 10) * 21 + threeStep(d2) + 10

    /** Lo que cambia el coste del dedo [f3] al saber también el dedo de dos notas antes; [two] son los cinco costes sin saberlo. */
    fun threeCost(f1: Int, f2: Int, d1: Int, d2: Int, f3: Int, two: DoubleArray, k: Double): Double {
        table ?: return 0.0
        val n = threes[threeKey(f1, f2, d1, d2)] ?: return 0.0
        val kinds = k * n.count { it > 0 }
        val p2 = Math.exp(-two[f3 - 1])
        return -Math.log(maxOf(0.001, (n[f3 - 1] + kinds * p2) / (n.sum() + kinds))) - two[f3 - 1]
    }

    /** Clave de un acorde: semitonos entre notas vecinas (hacia el meñique) y cuáles son negras. */
    fun chordKey(ys: List<Int>, blacks: List<Boolean>): String = ys.zipWithNext { a, b -> b - a }.joinToString(",") + ":" + blacks.joinToString("") { if (it) "1" else "0" }
    /** Costes de todas las formas de poner los dedos en un acorde (en el orden de [combos]), de lo concreto a lo general. */
    fun chordCosts(hand: Hand, ys: List<Int>, blacks: List<Boolean>): FloatArray? {
        table ?: return null
        val full = chordKey(ys, blacks); val span = ys.last() - ys.first()
        return chords[(if (hand == Hand.RIGHT) "R" else "L") + full] ?: chords["*" + full] ?: chords["*" + full.substringBefore(':')] ?: chords["${ys.size}s$span"] ?: chords["${ys.size}"]
    }
    /** Todas las formas de elegir [k] dedos de 1..5 en orden creciente. */
    fun combos(k: Int): List<List<Int>> = (1 until 32).filter { Integer.bitCount(it) == k }.map { m -> (1..5).filter { m shr (it - 1) and 1 == 1 } }.sortedWith { a, b -> a.indices.map { a[it] - b[it] }.firstOrNull { it != 0 } ?: 0 }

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

    /** Posición de la fila de una nota suelta que tiene [below] semitonos por debajo (lado del pulgar) y [above] por encima. */
    private fun place(hand: Hand, below: Int, above: Int, black: Boolean): Int =
        (((if (hand == Hand.RIGHT) 0 else 1) * (MAX_REACH + 1) + below) * (MAX_REACH + 1) + above) * 2 + if (black) 1 else 0

    /** Coste de tocar con el dedo [f] una nota según el sitio que ocupa en su entorno ([reaches]). */
    fun placeCost(hand: Hand, below: Int, above: Int, black: Boolean, f: Int): Double =
        table?.get(SIZE + place(hand, below, above, black) * 5 + f - 1)?.toDouble() ?: 0.0

    /**
     * Para cada nota o acorde, los semitonos hasta la nota más cercana al pulgar y la más cercana al meñique de su
     * entorno, o null si no hay que mirarlo: acordes, notas sin nada alrededor y repeticiones de la misma nota (una nota
     * repetida cuenta una sola vez, para que no cambie de dedo a mitad).
     * [onset], [low] y [high]: comienzo y extremos de cada uno, con las alturas crecientes hacia el meñique.
     */
    fun reaches(n: Int, onset: (Int) -> Double, low: (Int) -> Int, high: (Int) -> Int): List<Pair<Int, Int>?> {
        val out = arrayOfNulls<Pair<Int, Int>>(n)
        val groups = mutableListOf<IntRange>()
        for (i in 0 until n) {
            val g = groups.lastOrNull()
            if (g != null && low(i) == low(g.first) && high(i) == high(g.first) && onset(i) - onset(g.last) < NEAR_BEATS) groups[groups.lastIndex] = g.first..i
            else groups += i..i
        }
        for ((k, g) in groups.withIndex()) {
            val y = low(g.first)
            if (high(g.first) != y) continue
            var lo = y; var hi = y
            for (m in maxOf(0, k - NEAR)..minOf(groups.lastIndex, k + NEAR)) {
                val o = groups[m]
                val gap = if (m < k) onset(g.first) - onset(o.last) else onset(o.first) - onset(g.last)
                if (gap < NEAR_BEATS) { lo = minOf(lo, low(o.first)); hi = maxOf(hi, high(o.first)) }
            }
            if (lo != y || hi != y) out[g.first] = minOf(MAX_REACH, y - lo) to minOf(MAX_REACH, hi - y)
        }
        return out.toList()
    }

    private fun parse(input: InputStream): FloatArray {
        val t = FloatArray(SIZE + PLACES * 5)
        var rows = 0
        for (line in input.bufferedReader().lineSequence()) {
            if (line.isBlank() || line.startsWith("#")) continue
            val c = line.split('\t')
            when (c[0]) {
                "T" -> { threes[((c[1].toInt() * 6 + c[2].toInt()) * 21 + c[3].toInt() + 10) * 21 + c[4].toInt() + 10] = IntArray(5) { c[5 + it].toInt() }; continue }
                "C" -> { chords[c[1]] = FloatArray(c.size - 2) { c[2 + it].toFloat() }; continue }
            }
            if (c[0] == "PR" || c[0] == "PL") {
                val k = SIZE + place(if (c[0] == "PR") Hand.RIGHT else Hand.LEFT, c[1].toInt(), c[2].toInt(), c[3] == "1") * 5
                for (f in 0 until 5) t[k + f] = c[4 + f].toFloat()
                rows++
                continue
            }
            val k = index(if (c[0] == "R") Hand.RIGHT else Hand.LEFT, c[1].toInt(), c[2] == "1", c[3] == "1", c[4].toInt(), 1)
            for (f in 0 until 5) t[k + f] = c[5 + f].toFloat()
            rows++
        }
        require(rows == SIZE / 5 + PLACES) { "Tabla de digitación incompleta: $rows filas" }
        return t
    }
}
