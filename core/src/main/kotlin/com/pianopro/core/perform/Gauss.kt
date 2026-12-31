package com.pianopro.core.perform

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.sqrt
import kotlin.random.Random

/** Azar «humano» (campana de Gauss, Box-Muller), recortado a ±3 desviaciones para que no haya sorpresas. Lo usan los dos pianistas. */
internal fun gauss(r: Random): Double {
    val u = r.nextDouble().coerceAtLeast(1e-12)
    val v = r.nextDouble()
    return (sqrt(-2 * ln(u)) * cos(2 * PI * v)).coerceIn(-3.0, 3.0)
}
