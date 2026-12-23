package com.pianopro.core.fingering

import com.pianopro.core.model.Hand
import com.pianopro.core.model.Score
import com.pianopro.core.model.ScoreNote
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Mano simulada sobre un teclado de medidas reales, en milímetros. Sirve para dos cosas: medir cuánto se mueve y se tensa la
 * mano con una digitación ([measure]) y decirle a [AutoFingering] dónde queda la mano al tocar cada nota con cada dedo ([place]).
 *
 * Todo va en coordenadas de mano derecha: x crece del pulgar al meñique e y hacia la tapa. La izquierda se refleja.
 */
object HandSim {
    /** Ancho de una tecla blanca. */
    const val WHITE = 23.5
    const val OCTAVE = 7 * WHITE
    /** Ancho de una tecla negra (en la base). */
    private const val BLACK = 13.7
    /** Cuánto más adentro se toca una negra que una blanca. */
    const val BLACK_DEPTH = 45.0

    /**
     * Centro de cada tecla dentro de la octava. Las negras no caen en el centro del hueco: entre Do y Mi las tres blancas dejan
     * libre el mismo ancho junto a las dos negras, y lo mismo las cuatro de Fa a Si con sus tres.
     */
    private val CENTER: DoubleArray = run {
        val a = (3 * WHITE - 2 * BLACK) / 3
        val b = (4 * WHITE - 3 * BLACK) / 4
        val f = 3 * WHITE
        fun white(i: Int) = (i + 0.5) * WHITE
        doubleArrayOf(white(0), a + BLACK / 2, white(1), 2 * a + 1.5 * BLACK, white(2),
            white(3), f + b + BLACK / 2, white(4), f + 2 * b + 1.5 * BLACK, white(5), f + 3 * b + 2.5 * BLACK, white(6))
    }

    fun black(pitch: Int) = when (Math.floorMod(pitch, 12)) { 1, 3, 6, 8, 10 -> true; else -> false }
    /** Centro de la tecla, en mm desde el Do más grave (nota MIDI 0). */
    fun keyX(pitch: Int): Double = Math.floorDiv(pitch, 12) * OCTAVE + CENTER[Math.floorMod(pitch, 12)]
    fun keyY(pitch: Int): Double = if (black(pitch)) BLACK_DEPTH else 0.0

    /** Dónde cae cada dedo (1..5) respecto al centro de la mano, relajada, en una mano media: un dedo por tecla blanca. */
    private val REST_X = doubleArrayOf(0.0, -47.0, -23.5, 0.0, 23.5, 47.0)
    /** El pulgar y el meñique son más cortos: con la mano en su sitio tocan más afuera. */
    private val REST_Y = doubleArrayOf(0.0, -28.0, -3.0, 0.0, -3.0, -16.0)
    /** Lo que cuesta apartar cada dedo de su sitio. El pulgar es el más suelto; el 4, el que menos se mueve solo. */
    private val STIFF = doubleArrayOf(0.0, 0.6, 1.0, 1.1, 1.2, 0.9)

    /** Una mano concreta: la media ([HandSize] por defecto) o la de un alumno, en proporción a lo que abarca. */
    class Shape(size: HandSize = HandSize()) {
        val scale: Double = (0.5 * size.comfort15 / 12.0 + 0.5 * size.max15 / 15.0).coerceIn(0.75, 1.3)
        internal val restX = DoubleArray(6) { REST_X[it] * scale }
        internal val restY = DoubleArray(6) { REST_Y[it] * scale }
        /** Lo más que se abre cómodamente y como mucho del pulgar al meñique, en mm. */
        val comfort: Double = size.comfort15 * OCTAVE / 12
        val reach: Double = size.max15 * OCTAVE / 12
    }

    /** Centro de la mano que menos aparta los dedos de su sitio al tocar esas teclas con esos dedos: (x, y). */
    fun place(shape: Shape, xs: DoubleArray, ys: DoubleArray, fingers: IntArray): Pair<Double, Double> {
        var w = 0.0; var x = 0.0; var y = 0.0
        for (i in xs.indices) { val f = fingers[i]; val k = STIFF[f]; w += k; x += k * (xs[i] - shape.restX[f]); y += k * (ys[i] - shape.restY[f]) }
        return x / w to y / w
    }

    /** Lo que mide [measure] de cada nota o acorde de una mano (el primero no cuenta en lo que es paso). */
    class Report(
        /** Lo que se desplaza la mano a lo ancho desde el anterior (mm). */
        val shift: DoubleArray,
        /** Lo que entra o sale entre las teclas (mm). */
        val depth: DoubleArray,
        /** Velocidad de la mano (mm/s). */
        val speed: DoubleArray,
        /** Cuánto se apartan los dedos de su sitio relajado (mm de media). */
        val strain: DoubleArray,
        /** Pasos de pulgar o cruces. */
        val crossings: Int,
        /** Notas de más de medio segundo con el 4 o el 5 solos. */
        val weakLong: Int,
        val events: Int,
    )

    /**
     * Mueve la mano por toda la música de una mano con unos dedos dados. La mano reparte el esfuerzo: puede quedarse quieta y
     * estirar un dedo, o desplazarse y llevarlo relajado; lo primero sale mejor cuando hay prisa. La trayectoria que hace
     * mínima la suma de las dos cosas se calcula de una vez (es un sistema de ecuaciones de tres diagonales).
     */
    fun measure(notes: List<ScoreNote>, hand: Hand, finger: (ScoreNote) -> Int?, seconds: (Double) -> Double, size: HandSize = HandSize()): Report? {
        val shape = Shape(size); val sign = if (hand == Hand.RIGHT) 1 else -1
        val ev = mutableListOf<MutableList<ScoreNote>>()
        for (n in notes.filter { it.hand == hand && finger(it) in 1..5 }.sortedWith(compareBy({ it.startBeat }, { it.pitch })))
            if (ev.isNotEmpty() && n.startBeat - ev.last()[0].startBeat <= 0.06) ev.last() += n else ev += mutableListOf(n)
        if (ev.size < 2) return null
        val at = DoubleArray(ev.size) { seconds(ev[it][0].startBeat) }
        fun solve(target: (ScoreNote) -> Double, rest: DoubleArray): DoubleArray {
            val n = ev.size; val diag = DoubleArray(n); val rhs = DoubleArray(n); val off = DoubleArray(n)
            for (i in 0 until n) for (e in ev[i]) { val f = finger(e)!!; diag[i] += STIFF[f]; rhs[i] += STIFF[f] * (target(e) - rest[f]) }
            for (i in 1 until n) { val m = inertia(at[i] - at[i - 1]); diag[i] += m; diag[i - 1] += m; off[i] = -m }
            for (i in 1 until n) { val q = off[i] / diag[i - 1]; diag[i] -= q * off[i]; rhs[i] -= q * rhs[i - 1] }
            val w = DoubleArray(n)
            for (i in n - 1 downTo 0) w[i] = (rhs[i] - if (i + 1 < n) off[i + 1] * w[i + 1] else 0.0) / diag[i]
            return w
        }
        val wx = solve({ sign * keyX(it.pitch) }, shape.restX); val wy = solve({ keyY(it.pitch) }, shape.restY)
        var crossings = 0; var weak = 0
        val strain = DoubleArray(ev.size) { i ->
            ev[i].sumOf { e -> val f = finger(e)!!; val dx = sign * keyX(e.pitch) - shape.restX[f] - wx[i]; val dy = keyY(e.pitch) - shape.restY[f] - wy[i]; sqrt(dx * dx + dy * dy) } / ev[i].size
        }
        for (i in ev.indices) {
            val e = ev[i]
            if (e.size == 1 && finger(e[0])!! >= 4 && seconds(e[0].startBeat + e[0].durationBeats) - at[i] > 0.5) weak++
            if (i > 0 && e.size == 1 && ev[i - 1].size == 1) {
                val d = sign * (e[0].pitch - ev[i - 1][0].pitch); val f1 = finger(ev[i - 1][0])!!; val f2 = finger(e[0])!!
                if (d != 0 && f1 != f2 && min(f1, f2) == 1 && (d > 0) != (f2 > f1)) crossings++
            }
        }
        val steps = 1 until ev.size
        return Report(steps.map { abs(wx[it] - wx[it - 1]) }.toDoubleArray(), steps.map { abs(wy[it] - wy[it - 1]) }.toDoubleArray(),
            steps.map { abs(wx[it] - wx[it - 1]) / max(0.03, at[it] - at[it - 1]) }.toDoubleArray(), strain, crossings, weak, ev.size)
    }

    /** Resistencia de la mano a cambiar de sitio en [dt] segundos: a 0,15 s cuesta igual que apartar un dedo; con tiempo, nada. */
    fun inertia(dt: Double): Double = min(5.0, 0.15 / max(0.03, dt)).let { if (dt > 1.0) it * 0.3 else it }
}
