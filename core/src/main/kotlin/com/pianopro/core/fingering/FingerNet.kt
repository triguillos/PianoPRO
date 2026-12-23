package com.pianopro.core.fingering

import java.io.DataInputStream
import java.io.InputStream
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min

/**
 * Red neuronal pequeña que propone el dedo de cada nota leyendo la frase entera: de cada nota ve las de alrededor (cuatro notas
 * o acordes antes y después) y dos lectores (GRU) recorren la mano, uno hacia delante y otro hacia atrás, recordando lo que ha
 * pasado. Da dos opiniones: qué dedo pondría sin saber nada más, y qué dedo pondría según el que lleve la nota anterior. De
 * encadenarlos se encarga [AutoFingering], que suma las dos a las reglas.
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

    /** Pesos de [outputs] filas por [inputs] columnas, traspuestos: seguidos los de una misma entrada. */
    private class Layer(val inputs: Int, val outputs: Int, val w: FloatArray, val b: FloatArray) {
        fun addTo(x: FloatArray, out: FloatArray) {
            // De dos en dos entradas, saltando las que son cero (casi todas en la primera capa)
            var i = 0
            while (i < x.size) {
                if (x[i] == 0f) { i++; continue }
                var j = i + 1; while (j < x.size && x[j] == 0f) j++
                val v = x[i]; val r = i * outputs
                if (j < x.size) { val u = x[j]; val q = j * outputs; for (o in 0 until outputs) out[o] += v * w[r + o] + u * w[q + o] }
                else for (o in 0 until outputs) out[o] += v * w[r + o]
                i = j + 1
            }
        }
    }

    /** Un lector de la frase: con lo nuevo ([input]) y lo que recordaba ([memory]) decide cuánto olvida y qué guarda. */
    private class Reader(val input: Layer, val memory: Layer) {
        private val size = memory.inputs
        fun read(xs: List<FloatArray>, back: Boolean): Array<FloatArray> {
            val out = Array(xs.size) { FloatArray(0) }; var h = FloatArray(size)
            for (i in if (back) xs.indices.reversed() else xs.indices) {
                val a = input.b.copyOf(); input.addTo(xs[i], a)
                val m = memory.b.copyOf(); memory.addTo(h, m)
                h = FloatArray(size) { k ->
                    val reset = sigmoid(a[k] + m[k]); val keep = sigmoid(a[size + k] + m[size + k])
                    (1 - keep) * (2 * sigmoid(2 * (a[2 * size + k] + reset * m[2 * size + k])) - 1) + keep * h[k]
                }
                out[i] = h
            }
            return out
        }
        private fun sigmoid(v: Float): Float {
            val at = (v + 12f) * 128f
            if (at <= 0f) return 0f
            if (at >= SIGMOID.size - 1) return 1f
            val i = at.toInt(); return SIGMOID[i] + (at - i) * (SIGMOID[i + 1] - SIGMOID[i])
        }
    }

    /** 1 / (1 + e^-x) de -12 a 12, para no calcularla en cada nota. */
    private val SIGMOID = FloatArray(24 * 128 + 1) { (1 / (1 + exp(12.0 - it / 128.0))).toFloat() }

    private class Net(val first: Layer, val forward: Reader, val backward: Reader, val last: Layer)

    private val net: Net? by lazy {
        val file = System.getProperty("finger.net") ?: System.getenv("FINGER_NET") // para medir sin tocar el recurso
        val input = if (file != null) java.io.File(file).takeIf { it.isFile }?.inputStream() else FingerNet::class.java.getResourceAsStream("/fingering/net.bin")
        input?.use { runCatching { read(it) }.getOrNull() }
    }
    val available: Boolean get() = net != null

    /**
     * Opinión sobre una nota. [alone]: coste (-ln de la probabilidad) de cada dedo 1..5. [after]: lo que cambia ese coste al saber
     * el dedo de la nota anterior, en [(dedo anterior - 1) * 5 + dedo - 1]. La anterior es, en un acorde, la vecina hacia el
     * pulgar; si no, la más cercana de lo que se tocó antes.
     */
    class Opinion(val alone: FloatArray, val after: FloatArray)

    /** Opinión sobre cada nota de los acordes [which] de una mano, que se leen seguidos: [acorde][nota]. Null si no hay red. */
    fun read(line: Line, which: List<Int>): List<List<Opinion>>? {
        val n = net ?: return null
        val xs = which.flatMap { j -> line.keys[j].indices.map { k ->
            val a = n.first.b.copyOf(); n.first.addTo(features(line, j, k), a)
            for (o in a.indices) if (a[o] < 0f) a[o] = 0f
            a
        } }
        val (f, b) = both({ n.forward.read(xs, false) }, { n.backward.read(xs, true) }, xs.size > 200)
        var i = 0
        return which.map { j -> line.keys[j].map {
            val out = n.last.b.copyOf(); n.last.addTo(f[i] + b[i] + xs[i], out); i++
            val alone = costs(out, 0)
            Opinion(alone, FloatArray(25).also { a -> for (p in 0 until 5) { val c = costs(out, 5 + 5 * p); for (q in 0 until 5) a[p * 5 + q] = c[q] - alone[q] } })
        } }
    }

    /** Hace las dos cosas a la vez si merece la pena ([worth]): en una obra larga se nota. */
    internal fun <A, B> both(a: () -> A, b: () -> B, worth: Boolean): Pair<A, B> {
        if (!worth) return a() to b()
        val other = java.util.concurrent.FutureTask(b); Thread(other, "digitador").start()
        val first = a()
        return try { first to other.get() } catch (e: java.util.concurrent.ExecutionException) { throw e.cause ?: e }
    }

    /** -ln de la probabilidad de cada uno de los cinco dedos que empiezan en [at]. */
    private fun costs(out: FloatArray, at: Int): FloatArray {
        var top = out[at]; var sum = 0.0
        for (i in 1 until 5) top = max(top, out[at + i])
        for (i in 0 until 5) sum += exp((out[at + i] - top).toDouble())
        return FloatArray(5) { (-ln(max(0.002, exp((out[at + it] - top).toDouble()) / sum))).toFloat() }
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

    /**
     * Seis capas (la primera; entrada y memoria del lector hacia delante; lo mismo hacia atrás; la última), cada una con sus
     * entradas, salidas, escala y pesos en enteros de 16 bits; luego los sesgos.
     */
    private fun read(input: InputStream): Net {
        val d = DataInputStream(input.buffered())
        val l = List(d.readInt()) {
            val i = d.readInt(); val o = d.readInt(); val s = d.readFloat()
            val w = FloatArray(i * o) { d.readShort() * s }
            Layer(i, o, w, FloatArray(o) { d.readFloat() })
        }
        require(l.size == 6 && l[0].inputs == INPUTS)
        return Net(l[0], Reader(l[1], l[2]), Reader(l[3], l[4]), l[5])
    }
}
