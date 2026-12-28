package com.pianopro.core.teaching

import com.pianopro.core.eval.EvaluationResult
import com.pianopro.core.eval.Evaluator
import kotlinx.serialization.Serializable

/** Un criterio de la evaluación, con su nota y lo que se midió. */
@Serializable data class CriterionLine(val name: String, val nota: Double? = null, val text: String = "")

/**
 * En qué falló una evaluación, para el profesor. [fails] = en pocas palabras, de lo más importante a lo menos; [why] (por qué no está
 * superada) y [problems] (dónde) son las mismas frases que leyó el alumno.
 */
@Serializable
data class EvalDetail(val fails: List<String> = emptyList(), val why: List<String> = emptyList(), val problems: List<String> = emptyList(),
                      val criteria: List<CriterionLine> = emptyList()) {
    val isEmpty get() = fails.isEmpty() && why.isEmpty() && problems.isEmpty() && criteria.isEmpty()

    /** Lo que ocupa en el resumen, más o menos. */
    internal val chars get() = 40 + (fails + why + problems).sumOf { it.length + 4 } + criteria.sumOf { it.name.length + it.text.length + 40 }

    companion object {
        private const val PROBLEMS = 6

        fun of(r: EvaluationResult): EvalDetail {
            val weak = r.criterios.filter { (it.nota ?: 10.0) < Evaluator.NOTA_SUPERADO }.sortedBy { it.nota }
            val slow = r.tempoTocado > 0 && Math.round(r.tempoTocado) < Math.round(r.tempoObjetivo * Evaluator.TEMPO_MINIMO_SUPERADO)
            val fails = listOfNotNull(
                if (r.cobertura < 0.9) "no la toca entera (${Math.round(r.cobertura * 100)} %)" else null,
                if (r.fallos > 0) "notas: " + r.textoFallos() else null,
                if (r.parones.isNotEmpty()) "se para en ${if (r.parones.distinct().size == 1) "el" else "los"} ${Bars.text(r.parones)}" else null,
                if (slow) "velocidad: a ${Math.round(r.tempoTocado)} negras/min, y la obra va a ${Math.round(r.tempoObjetivo)}" else null,
                if (r.finalCortado) "suelta la última nota antes de tiempo" else null,
            ) + weak.filter { !(it.id == "notas" && r.fallos > 0) && !(it.id == "velocidad" && slow) }.map { "${it.nombre.replaceFirstChar { c -> c.lowercase() }} (${grade(it.nota!!)})" }
            return EvalDetail(fails, r.motivosNoSuperado, r.problemas.take(PROBLEMS), r.criterios.map { CriterionLine(it.nombre, it.nota, it.detalle) })
        }

        private fun grade(n: Double) = (Math.round(n * 4) / 4.0).let { if (it % 1.0 == 0.0) "${it.toInt()}" else "$it".replace('.', ',') }
    }
}
