package com.pianopro.core.notation

import com.pianopro.core.model.Score
import com.pianopro.core.practice.PhraseFinder

/**
 * Dónde empieza cada línea (sistema) de la partitura.
 *
 * - [perLine] = 0: automático (lo decide el dibujo según el ancho de la pantalla).
 * - Normal: una línea nueva cada [perLine] compases.
 * - Inteligente: las líneas empiezan y acaban con frases completas, metiendo en cada línea todas las frases
 *   que quepan sin pasar de [perLine] compases. Las líneas pueden tener distinto número de compases.
 *   Una frase más larga que [perLine] se parte en trozos iguales (si no, no se leería bien).
 *
 * Devuelve los números de compás (1 = primer compás completo; la anacrusa va con el 1) que empiezan línea,
 * sin contar el primero.
 */
object SystemBreaks {
    fun compute(score: Score, perLine: Int, smart: Boolean): Set<Int> {
        if (perLine <= 0) return emptySet()
        val total = maxOf(1, score.measureOf(maxOf(0.0, score.endBeat - 1e-3)))
        if (!smart) return (1 + perLine..total step perLine).toSet()
        val out = mutableSetOf<Int>()
        var lineLen = 0
        for (ph in PhraseFinder.find(score)) {
            val len = ph.toBar - ph.fromBar + 1
            if (len > perLine) {
                // Frase demasiado larga: en trozos iguales que quepan; el último queda abierto por si cabe la siguiente
                if (lineLen > 0) out += ph.fromBar
                val pieces = (len + perLine - 1) / perLine
                var bar = ph.fromBar; var left = len; var size = 0
                for (k in 0 until pieces) {
                    size = (left + (pieces - k) - 1) / (pieces - k)
                    if (k > 0) out += bar
                    bar += size; left -= size
                }
                lineLen = size
                continue
            }
            if (lineLen > 0 && lineLen + len > perLine) { out += ph.fromBar; lineLen = 0 }
            lineLen += len
        }
        return out.filter { it in 2..total }.toSet()
    }
}
