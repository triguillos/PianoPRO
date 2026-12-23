package com.pianopro.core.fingering

import java.io.DataInputStream
import java.io.InputStream
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min

/**
 * Red neuronal pequeña que propone el dedo de cada nota mirando las notas de alrededor (cuatro notas o acordes antes y
 * después). No sabe qué dedos llevan las demás: de encadenarlos se encarga [AutoFingering], que suma su opinión a las reglas.
 *
 * Está entrenada con las mismas digitaciones de pianistas que [LearnedFingering]. La genera `tools/digitador_red.py` con lo
 * que vuelca el test `FingeringNetDump` y se guarda en `fingering/net.bin`. Sin ese fichero no opina.
 */
object FingerNet {
    /** Notas o acordes que se miran a cada lado. */
    private const val W = 4
    private const val NEAR_BEATS = 8.0
    private const val INPUTS = 253

    /**
     * Una mano entera: las teclas de cada nota o acorde de menor a mayor hacia el meñique. La izquierda va en espejo
     * (124 - tecla), que conserva cuáles son blancas y negras, así que las dos manos comparten lo aprendido.
     */
    class Line(val right: Boolean, val keys: List<IntArray>, val onset: DoubleArray, val end: DoubleArray, val seconds: DoubleArray, val lengths: List<DoubleArray>)

    private class Layer(val inputs: Int, val outputs: Int, val w: FloatArray, val b: FloatArray)

    private val layers: List<Layer>? by lazy {
        val file = System.getProperty("finger.net") ?: System.getenv("FINGER_NET") // para medir sin tocar el recurso
        val input = if (file != null) java.io.File(file).takeIf { it.isFile }?.inputStream() else FingerNet::class.java.getResourceAsStream("/fingering/net.bin")
        input?.use { runCatching { read(it) }.getOrNull() }
    }
    val available: Boolean get() = layers != null

    /** Costes (-ln de la probabilidad) de los dedos 1..5 para la nota [k] del acorde [j], o null si no hay red. */
    fun costs(line: Line, j: Int, k: Int): FloatArray? {
        var a = (layers ?: return null).let { features(line, j, k) }
        for ((n, l) in layers!!.withIndex()) {
            val out = l.b.copyOf()
            for (i in a.indices) { val v = a[i]; if (v != 0f) { val r = i * l.outputs; for (o in out.indices) out[o] += v * l.w[r + o] } }
            if (n < layers!!.lastIndex) for (o in out.indices) if (out[o] < 0f) out[o] = 0f
            a = out
        }
        val top = a.max(); var sum = 0.0
        for (v in a) sum += exp((v - top).toDouble())
        return FloatArray(5) { (-ln(max(0.002, exp((a[it] - top).toDouble()) / sum))).toFloat() }
    }

    private val WHITE = doubleArrayOf(0.0, 0.5, 1.0, 1.5, 2.0, 3.0, 3.5, 4.0, 4.5, 5.0, 5.5, 6.0)
    private fun black(y: Int) = when (Math.floorMod(y, 12)) { 1, 3, 6, 8, 10 -> 1f; else -> 0f }
    private fun x(y: Int) = Math.floorDiv(y, 12) * 7 + WHITE[Math.floorMod(y, 12)]

    /** Lo que ve la red de una nota: su tecla, el acorde y las notas de alrededor, siempre en relación con ella. */
    fun features(line: Line, j: Int, k: Int): FloatArray {
        val out = FloatArray(INPUTS); var p = 0
        fun put(v: Float) { out[p++] = v }
        fun add(v: Double) = put(v.toFloat())
        fun oneHot(v: Int, n: Int) { if (v in 0 until n) out[p + v] = 1f; p += n }
        val chord = line.keys[j]; val y = chord[k]
        fun at(o: Int): Int? = (j + o).takeIf { it in line.keys.indices && abs(line.onset[it] - line.onset[j]) < NEAR_BEATS }
        fun near(q: Int) = line.keys[q].minBy { abs(it - y) }
        add(if (line.right) 1.0 else 0.0); put(black(y)); oneHot(Math.floorMod(y, 12), 12)
        add((y - 64) / 24.0); add(min(line.lengths[j][k], 4.0) / 2); add(min(chord.size, 5) / 2.0); add(k / 2.0); add((chord.size - 1 - k) / 2.0)
        oneHot(if (k > 0) min(13, y - chord[k - 1]) else 0, 14); oneHot(if (k < chord.size - 1) min(13, chord[k + 1] - y) else 0, 14)
        add((y - chord[0]) / 12.0); add((chord.last() - y) / 12.0)
        fun reach(d: Double) = (d / 12).coerceIn(-1.5, 1.5)
        for (o in -W..W) {
            if (o == 0) continue
            val q = at(o); if (q == null) { p += 8; continue }
            val c = line.keys[q]; val n = near(q)
            add(1.0); add(reach((c[0] - y).toDouble())); add(reach((c.last() - y).toDouble())); add(reach((x(n) - x(y)) * 12 / 7)); put(black(n))
            add(if (n == y) 1.0 else 0.0); add(if (c.size > 1) 1.0 else 0.0); add(min(3.0, abs(line.seconds[q] - line.seconds[j])) / 1.5)
        }
        for (o in intArrayOf(-2, -1, 1, 2)) oneHot(at(o)?.let { (near(it) - y).coerceIn(-13, 13) + 13 } ?: 27, 28)
        fun span(ks: List<Int>) { add(min(18, y - ks.min()) / 12.0); add(min(18, ks.max() - y) / 12.0) }
        for (w in 1..W) {
            val ks = (-w..w).flatMap { o -> at(o)?.let { line.keys[it].asList() } ?: emptyList() }
            span(ks)
            val sorted = ks.distinct().sorted(); val i = sorted.indexOf(y)
            add(min(5, i) / 4.0); add(min(5, sorted.size - 1 - i) / 4.0)
        }
        for (w in intArrayOf(2, W)) for (dir in intArrayOf(-1, 1)) span((1..w).flatMap { o -> at(o * dir)?.let { line.keys[it].asList() } ?: emptyList() } + y)
        val before = if (j > 0) line.onset[j] - line.end[j - 1] else 4.0
        val after = if (j < line.keys.lastIndex) line.onset[j + 1] - line.end[j] else 4.0
        add(before.coerceIn(-1.0, 2.0)); add(after.coerceIn(-1.0, 2.0)); add(if (before > 0.45) 1.0 else 0.0); add(if (after > 0.45) 1.0 else 0.0)
        check(p == INPUTS)
        return out
    }

    /** Capas: entradas, salidas, escala y pesos en enteros de 16 bits; luego los sesgos. */
    private fun read(input: InputStream): List<Layer> {
        val d = DataInputStream(input.buffered())
        return List(d.readInt()) {
            val i = d.readInt(); val o = d.readInt(); val s = d.readFloat()
            val w = FloatArray(i * o) { d.readShort() * s }
            Layer(i, o, w, FloatArray(o) { d.readFloat() })
        }
    }
}
