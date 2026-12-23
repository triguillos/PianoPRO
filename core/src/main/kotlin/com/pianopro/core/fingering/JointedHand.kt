package com.pianopro.core.fingering

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Mano articulada sobre un teclado de medidas reales. Cada dedo tiene su metacarpo, el abanico y la flexión del nudillo y las dos
 * articulaciones de los dedos (se doblan juntas, 3 a 2); el pulgar, el giro y la elevación de su base y su doblez. Para cada sitio
 * de la mano (a lo ancho, hacia dentro y girada) se calcula la postura que deja la yema en la tecla y cuánto cuesta a cada
 * articulación apartarse de su sitio natural, mucho más cerca del límite. Lo que cuesta cada cosa se aprende de las
 * digitaciones de pianistas (tools/digitador_mano.py) con una mano adulta media; la de cada alumno es la misma a escala.
 *
 * Huesos (metacarpo, falanges y yema, en mm): Buryanov y Kotiuk, «Proportions of hand segments», Int. J. Morphol. 28(3):755-758,
 * 2010, tabla I (radiografías de 66 adultos). Límites de los dedos: Bullock, Borràs y Dollar, «Assessing assumptions in kinematic
 * hand models: a review», BioRob 2012. Dónde nace cada metacarpo, el abanico de la palma y los límites de la base del pulgar son
 * estimaciones: no hay medidas publicadas que los den completos.
 */
internal class JointedHand private constructor(private val p: Params, val scale: Double) {
    /** Lo aprendido: peso y postura natural de cada articulación por dedo, fuerza de cada dedo y lo que cuesta mover la mano. */
    private class Params(text: String) {
        private val m = text.lines().filter { it.isNotBlank() }.associate { l -> val w = l.trim().split('\t'); w[0] to DoubleArray(w.size - 1) { w[it + 1].toDouble() } }
        val lw = m.getValue("lw"); val neutral = m.getValue("neutral"); val h = m.getValue("h")[0]; val force = m.getValue("force")
        val wx = m.getValue("wx"); val dtx = m.getValue("dtx"); val lyaw = m.getValue("lyaw")[0]; val lim = exp(m.getValue("lim")[0])
    }

    /** Esfuerzo de tocar con cada dedo una tecla según dónde está la mano: [dedo * 2 + negra][tecla respecto a la mano * PN + postura]. */
    private val effort: Array<FloatArray> = Array(10) { k -> fingerTable(k / 2 + 1, k % 2) }

    private fun fingerTable(f: Int, col: Int): FloatArray {
        val b = BONES[f]; val h = p.h * 10 * scale; val reach = scale * (CARPAL + 64.6 + 58)
        val links = if (f == 1) DoubleArray(3) { scale * b[it] } else DoubleArray(3) { scale * b[it + 1] }
        val m = scale * (CARPAL + b[0]); val fan = FAN[f] * RAD
        val bx = if (f == 1) scale * CMC[0] else m * sin(fan); val by = if (f == 1) scale * CMC[1] else m * cos(fan); val bz = if (f == 1) scale * CMC[2] else 0.0
        val rest = links.sum() * if (f == 1) .88 else .72
        // Distancia de la base a la yema y ángulo con la primera falange, según el doblez
        val dist = DoubleArray(BENDS); val phi = DoubleArray(BENDS)
        for (i in 0 until BENDS) {
            val t = i * BEND; val q = t * if (f == 1) .6 else 2.0 / 3; val first = if (f == 1) q else t
            val x = links[0] + links[1] * cos(first) + links[2] * cos(t + q); val z = links[1] * sin(first) + links[2] * sin(t + q)
            dist[i] = sqrt(x * x + z * z); phi[i] = atan2(z, x)
        }
        val limits = if (f == 1) THUMB_LIMITS else FINGER_LIMITS
        val out = FloatArray(RXN * PN); val a = DoubleArray(3)
        for (pose in 0 until PN) {
            val gy = GY[pose / GW.size]; val gw = GW[pose % GW.size]; val c = cos(gw); val s = sin(gw)
            val baseX = -s * reach + c * bx + s * by; val baseY = gy - c * reach - s * bx + c * by
            for (r in 0 until RXN) {
                val vx = RX0 + r * RXD - baseX
                // En el largo de la tecla el dedo cae donde le viene mejor
                val vy = (baseY + sqrt(max(1.0, rest * rest - vx * vx)) * .9).coerceIn(FRONT[col], BACK[col]) - baseY
                val hh = h + bz - HEIGHT[col]
                val flat = sqrt(vx * vx + vy * vy + 1); val d = sqrt(flat * flat + hh * hh)
                var i = 1; while (i < BENDS - 1 && dist[i] > d) i++
                val w = ((dist[i - 1] - d) / (dist[i - 1] - dist[i])).coerceIn(0.0, 1.0)
                a[0] = atan2(vx, vy) - gw - if (f == 1) 0.0 else fan * .55
                a[1] = atan2(hh, flat) - (phi[i - 1] + w * (phi[i] - phi[i - 1]))
                a[2] = (i - 1 + w) * BEND
                val away = (max(0.0, d - dist[0]) + max(0.0, dist[BENDS - 1] - d)) / 10
                var e = p.lim * away * away
                for (j in 0..2) {
                    val x = (a[j] - p.neutral[(f - 1) * 3 + j]) / (15 * RAD); e += exp(p.lw[(f - 1) * 3 + j]) * x * x * .15
                    val over = (max(0.0, a[j] - limits[j * 2 + 1] * RAD) + max(0.0, limits[j * 2] * RAD - a[j])) / (8 * RAD); e += p.lim * over * over * .3
                }
                out[r * PN + pose] = (min(e, 60.0) + p.force[(f - 1) * 2 + col]).toFloat()
            }
        }
        return out
    }

    /** Lo que cuesta sostener unas teclas con unos dedos con la mano en cada sitio: el mejor, y cuánto más en los demás. */
    class Grip(val cost: Float, val over: FloatArray)

    /** [xs]: teclas (mm, en coordenadas de mano derecha) respecto al centro del acorde. */
    fun grip(xs: DoubleArray, black: BooleanArray, fingers: IntArray): Grip {
        val out = FloatArray(GRID); var best = Float.MAX_VALUE
        val yawCost = exp(p.lyaw) * .1
        for (x in 0 until XN) for (y in GY.indices) {
            var low = Float.MAX_VALUE
            for (w in GW.indices) {
                val pose = y * GW.size + w; var e = (yawCost * (GW[w] / GW[2]) * (GW[w] / GW[2])).toFloat()
                for (i in xs.indices) {
                    val at = ((xs[i] - GX0 - x * GXD - RX0) / RXD).coerceIn(0.0, RXN - 1.001); val k = at.toInt(); val f = (at - k).toFloat()
                    val t = effort[(fingers[i] - 1) * 2 + if (black[i]) 1 else 0]
                    e += t[k * PN + pose] * (1 - f) + t[(k + 1) * PN + pose] * f
                }
                if (e < low) low = e
            }
            out[x * GY.size + y] = low; if (low < best) best = low
        }
        for (i in out.indices) out[i] -= best
        return Grip(best, out)
    }

    /** Lo mínimo que cuesta pasar de cada agarre de [a] a cada uno de [b], con [dx] mm entre sus centros y [dt] segundos: mover la mano o estirar los dedos. */
    fun moves(a: List<Grip>, b: List<Grip>, dx: Double, dt: Double): Array<FloatArray> {
        val hurry = ln(dt.coerceIn(.05, 1.5) / .25)
        val gx = exp(p.wx[0] - p.dtx[0] * hurry); val gy = exp(p.wx[1] - p.dtx[1] * hurry)
        // (cuesta lo mismo ir de x a x+n que de y a y+n)
        val side = FloatArray(2 * XN - 1) { val u = (dx + (it - XN + 1) * GXD) / 60; (gx * (sqrt(1 + u * u) - 1) * 2).toFloat() }
        val deep = Array(GY.size) { i -> FloatArray(GY.size) { j -> val u = (GY[j] - GY[i]) / 40; (gy * u * u).toFloat() } }
        val n = GY.size; val mid = FloatArray(GRID); val end = FloatArray(GRID)
        return Array(a.size) { sa ->
            val from = a[sa].over
            mid.fill(Float.MAX_VALUE)
            for (x in 0 until XN) for (z in 0 until XN) { val c = side[z - x + XN - 1]; for (y in 0 until n) { val v = from[x * n + y] + c; if (v < mid[z * n + y]) mid[z * n + y] = v } }
            for (z in 0 until XN) for (y in 0 until n) { var m = Float.MAX_VALUE; for (q in 0 until n) { val v = mid[z * n + q] + deep[q][y]; if (v < m) m = v }; end[z * n + y] = m }
            FloatArray(b.size) { sb -> val to = b[sb].over; var m = Float.MAX_VALUE; for (i in 0 until GRID) { val v = end[i] + to[i]; if (v < m) m = v }; m }
        }
    }

    companion object {
        private const val RAD = PI / 180
        private const val CARPAL = 25.0
        private val BONES = arrayOf(doubleArrayOf(), doubleArrayOf(46.22, 31.57, 21.67 + 5.67), doubleArrayOf(68.12, 39.78, 22.38, 15.82 + 3.84),
            doubleArrayOf(64.60, 44.63, 26.33, 17.40 + 3.95), doubleArrayOf(58.00, 41.37, 25.65, 17.30 + 3.95), doubleArrayOf(53.69, 32.74, 18.11, 15.96 + 3.73))
        private val FAN = doubleArrayOf(0.0, 0.0, -16.0, 0.0, 13.0, 25.0)
        private val CMC = doubleArrayOf(-22.0, 18.0, -12.0)
        private val THUMB_LIMITS = doubleArrayOf(-75.0, 35.0, -25.0, 55.0, -15.0, 80.0)
        private val FINGER_LIMITS = doubleArrayOf(-16.0, 16.0, -30.0, 90.0, 0.0, 100.0)
        /** Dónde se puede tocar (mm desde el borde de las blancas) y altura: blanca y negra. */
        private val FRONT = doubleArrayOf(8.0, 58.0); private val BACK = doubleArrayOf(48.0, 95.0); private val HEIGHT = doubleArrayOf(0.0, 12.0)
        private const val BENDS = 56; private const val BEND = 110 * RAD / 55
        /** Sitios de la mano que se prueban: a lo ancho, hacia dentro y girada. */
        private const val XN = 27; private const val GX0 = -104.0; private const val GXD = 8.0
        private val GY = doubleArrayOf(10.0, 30.0, 50.0, 72.0); private val GW = doubleArrayOf(-14 * RAD, 0.0, 14 * RAD)
        private const val PN = 12; private const val GRID = XN * 4
        private const val RXN = 133; private const val RX0 = -264.0; private const val RXD = 4.0

        private val params: Params? by lazy {
            val f = System.getProperty("finger.hand") ?: System.getenv("FINGER_HAND")
            (if (f != null) java.io.File(f).readText() else JointedHand::class.java.getResource("/fingering/hand.tsv")?.readText())?.let { Params(it) }
        }
        /** Si está lo aprendido. */
        val available: Boolean get() = params != null
        private val made = java.util.concurrent.ConcurrentHashMap<Int, JointedHand>()

        /** La mano de un tamaño (por centésimas de la media), o null si no está lo aprendido. */
        fun of(size: HandSize): JointedHand? {
            val p = params ?: return null
            val k = Math.round(HandSim.Shape(size).scale * 100).toInt()
            return made.getOrPut(k) { JointedHand(p, k / 100.0) }
        }
    }
}
