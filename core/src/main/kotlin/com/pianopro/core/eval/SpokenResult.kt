package com.pianopro.core.eval

import com.pianopro.core.model.Score
import kotlin.math.abs

/**
 * Lo que la app dice en voz alta al acabar una evaluación, como una profesora: qué ha salido bien y lo más importante que
 * corregir, con sus compases. Dos o tres frases cortas; las notas y los porcentajes se quedan en la pantalla.
 */
object SpokenResult {
    private const val BARS = 3

    /** [score] = la partitura evaluada (ya filtrada por manos), para saber en qué compases están los fallos. */
    fun of(r: EvaluationResult, score: Score?): String {
        // Sin notas no hay nada que valorar: solo qué ha pasado
        if (r.criterios.isEmpty()) return r.problemas.firstOrNull().orEmpty()
        return good(r) + " " + improve(r, score)
    }

    /** Solo lo más importante que corregir (o lo que ha pasado, si no hay nada que valorar). */
    fun advice(r: EvaluationResult, score: Score?): String = if (r.criterios.isEmpty()) r.problemas.firstOrNull().orEmpty() else improve(r, score)

    private fun grade(r: EvaluationResult, id: String) = r.criterios.firstOrNull { it.id == id }?.nota

    private fun good(r: EvaluationResult): String {
        if (r.dominada) return "¡Enhorabuena! La has tocado sin un solo fallo."
        val best = listOf(
            "notas" to "has leído muy bien las notas",
            "pulso" to "has llevado muy bien el pulso",
            "coordinacion" to "las notas que van juntas han sonado muy juntas",
            "velocidad" to "has ido al tempo que toca",
            "articulacion" to "has dado a cada nota su duración",
            "dinamica" to "has cuidado bien los matices",
            "sonido" to "el sonido te ha salido muy regular",
        ).firstOrNull { (id, _) -> (grade(r, id) ?: 0.0) >= 8.5 &&
            // No se elogia lo mismo que se va a corregir
            !(id == "notas" && r.fallos > 0 && !r.superado) && !(id == "pulso" && r.parones.isNotEmpty()) }?.second
        return when {
            r.superado && best != null -> "¡Muy bien, superada! " + best.replaceFirstChar { it.uppercase() } + "."
            r.superado -> "¡Muy bien, superada!"
            best != null -> "Lo mejor: $best."
            else -> "Todavía le falta un poco de trabajo, y es normal."
        }
    }

    private fun improve(r: EvaluationResult, score: Score?): String {
        val failed = if (score == null) emptyList() else worst(r.sitiosFallo.map { bar(score, it) })
        if (r.cobertura < 0.9) return "Ahora lo más importante es llegar al final: tócala entera, aunque sea más despacio."
        if (r.superado) return when {
            r.fallos > 0 && failed.isNotEmpty() -> "Para dejarla limpia, repasa ${bars(failed)}."
            else -> weakest(r, score, below = 8.5) ?: offBeat(r, score).takeIf { it.isNotEmpty() }?.let { rhythm(it) }
                ?: "Ahora puedes cuidar la expresión: el fraseo y los matices."
        }
        // Todo bien, pero con una sola mano o con un arreglo: el último consejo dice qué falta para que cuente
        if (r.motivosNoSuperado.isEmpty()) r.consejos.lastOrNull { it.startsWith("Has evaluado solo") || it.startsWith("Has tocado el arreglo") }?.let { return it }
        val slow = r.motivosNoSuperado.any { it.startsWith("Tempo:") }
        return when {
            // Al pararse suele fallar también esa nota: la causa es el parón
            r.parones.isNotEmpty() && failed.all { it in r.parones } -> stopped(r)
            r.fallos > r.fallosAdmitidos && failed.isNotEmpty() ->
                "Lo más importante ahora son las notas: ensaya despacio ${bars(failed)}."
            r.parones.isNotEmpty() -> stopped(r)
            r.finalCortado && r.motivosNoSuperado.size == 1 -> "Ahora cuida el final: mantén la última nota todo su valor."
            else -> weakest(r, score, below = Evaluator.NOTA_SUPERADO, slow = slow)
                ?: if (failed.isNotEmpty()) "Repasa despacio ${bars(failed)}, donde has fallado, y vuelve a evaluarla."
                else "Vuelve a evaluarla para que cuente."
        }
    }

    private fun stopped(r: EvaluationResult) = "Te has parado en ${bars(r.parones.take(BARS))}. Si fallas una nota, sigue adelante sin detenerte."

    /** Qué hacer con el criterio más flojo, si baja de [below]. */
    private fun weakest(r: EvaluationResult, score: Score?, below: Double, slow: Boolean = false): String? {
        val id = r.criterios.filter { it.id in ADVICE && (it.nota ?: 10.0) < below }.minByOrNull { it.nota!! }?.id ?: if (slow) "velocidad" else return null
        return when (id) {
            "pulso" -> offBeat(r, score).let { b ->
                if (b.isEmpty()) "Ahora cuida el pulso: practícala con el metrónomo, sin correr en lo fácil ni frenar en lo difícil."
                else rhythm(b)
            }
            "velocidad" -> if (r.tempoTocado > r.tempoObjetivo) "Has ido más rápido de lo que pide: tócala con más calma."
                else "Ahora sube el tempo poco a poco, con el metrónomo."
            "articulacion" -> if (r.criterios.first { it.id == id }.detalle.contains("alargar")) "Ahora cuida los finales: sueltas algunas teclas tarde."
                else if (r.criterios.first { it.id == id }.detalle.contains("cortar")) "Ahora cuida la duración: mantén cada tecla todo su valor."
                else "Ahora cuida la duración de cada nota: ni más corta ni más larga."
            else -> ADVICE.getValue(id)
        }
    }

    private fun rhythm(b: List<Int>) = "Ahora cuida el ritmo en ${bars(b)}: practica con el metrónomo y cuenta en voz alta."

    private val ADVICE = mapOf(
        "notas" to "Ahora repasa las notas despacio, con cada mano por separado.",
        "pulso" to "", "velocidad" to "", "articulacion" to "",
        "coordinacion" to "Ahora cuida que las notas que van juntas suenen a la vez: practícalas despacio.",
        "dinamica" to "Ahora cuida los matices: que se oiga más la melodía y haya más contraste.",
        "sonido" to "Ahora busca un sonido más igual, con el mismo peso en todos los dedos.",
        "pedal" to "Ahora cuida el pedal, para que los sonidos no se mezclen.",
    )

    /** Compases con el ritmo impreciso (el mismo criterio que la lista «Dónde has fallado»). */
    private fun offBeat(r: EvaluationResult, score: Score?): List<Int> {
        if (score == null) return emptyList()
        val exp = score.notes.sortedWith(compareBy({ it.startBeat }, { it.pitch }))
        if (r.desfases.size != exp.size) return emptyList()
        return exp.indices.mapNotNull { i -> r.desfases[i]?.let { bar(score, exp[i].startBeat) to abs(it) } }
            .groupBy({ it.first }, { it.second }).filter { it.value.size >= 2 && it.value.average() > Evaluator.DESFASE_MARCADO }
            .entries.sortedByDescending { it.value.average() }.take(BARS).map { it.key }.sorted()
    }

    private fun bar(score: Score, beat: Double) = maxOf(1, score.measureOf(beat))
    /** Los compases con más fallos, en el orden de la obra. */
    private fun worst(all: List<Int>) = all.groupingBy { it }.eachCount().entries.sortedWith(compareBy({ -it.value }, { it.key })).take(BARS).map { it.key }.sorted()
    private fun bars(l: List<Int>) = if (l.size == 1) "el compás ${l[0]}" else "los compases ${l.dropLast(1).joinToString(", ")} y ${l.last()}"
}
