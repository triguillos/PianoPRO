package com.pianopro.core.model

import kotlin.math.sqrt

/** Correlación de Pearson (de -1 a 1) entre dos listas del mismo tamaño; 0 si alguna no varía. Se usa para deducir la tonalidad. */
internal fun correlation(a: DoubleArray, b: DoubleArray): Double {
    val ma = a.average(); val mb = b.average()
    var n = 0.0; var da = 0.0; var db = 0.0
    for (i in a.indices) { val x = a[i] - ma; val y = b[i] - mb; n += x * y; da += x * x; db += y * y }
    return if (da == 0.0 || db == 0.0) 0.0 else n / sqrt(da * db)
}
