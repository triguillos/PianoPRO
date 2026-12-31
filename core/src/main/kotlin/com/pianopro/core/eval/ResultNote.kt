package com.pianopro.core.eval

import com.pianopro.core.model.Score

/**
 * Lo primero que se ve al acabar una evaluación: lo que ha salido bien ([good]) y una sola cosa que mejorar ([improve]), con el trozo
 * que ensayar ([bars]) si está en un sitio concreto. La lista completa de motivos, criterios y fallos va aparte, en el detalle.
 */
data class ResultNote(val good: List<String>, val improve: String?, val bars: IntRange?) {
    companion object {
        private const val MAX_GOOD = 3

        /** [score] = la partitura evaluada (ya filtrada por manos); sin ella no se señala ningún compás. */
        fun of(r: EvaluationResult, score: Score?): ResultNote {
            val improve = SpokenResult.advice(r, score).ifBlank { null }
            return ResultNote(good(r, score), improve, if (score == null || improve == null) null else passage(r, score, improve))
        }

        private fun good(r: EvaluationResult, score: Score?): List<String> {
            if (r.criterios.isEmpty()) return emptyList()
            // No se elogia lo mismo que se va a corregir
            val strong = r.fortalezas.filterNot { (it.startsWith("Lectura") && r.fallos > 0 && !r.superado) || (it.startsWith("Pulso") && r.parones.isNotEmpty()) }
            val good = (if (r.dominada) listOf("La has tocado sin un solo fallo.") else emptyList()) + strong
            if (good.isNotEmpty()) return good.take(MAX_GOOD)
            val whole = r.cobertura >= 0.9
            if (score != null && whole) {
                val all = score.notes.map { bar(score, it.startBeat) }.toSet()
                val clean = (all - r.sitiosFallo.map { bar(score, it) }.toSet() - r.parones.toSet()).size
                if (clean * 2 >= all.size && clean > 0) return listOf(if (clean == all.size) "Todos los compases tienen las notas en su sitio." else "$clean de ${all.size} compases ya te salen limpios.")
            }
            return if (whole) listOf("La has tocado hasta el final.") else emptyList()
        }

        /** El trozo solo se ofrece si el consejo habla de ese compás: el botón y el texto dicen lo mismo. */
        private fun passage(r: EvaluationResult, score: Score, improve: String): IntRange? {
            if ("compás" !in improve && "compases" !in improve) return null
            val named = Regex("\\d+").findAll(improve).map { it.value.toInt() }.toSet()
            val worst = (r.sitiosFallo.map { bar(score, it) } + r.parones).filter { it in named }.groupingBy { it }.eachCount()
                .entries.sortedWith(compareBy({ -it.value }, { it.key })).firstOrNull()?.key ?: named.minOrNull() ?: return null
            return maxOf(1, worst - 1)..minOf(maxOf(worst, score.totalMeasures()), worst + 1)
        }

        private fun bar(score: Score, beat: Double) = maxOf(1, score.measureOf(beat))
    }
}
