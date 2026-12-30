package com.pianopro.core.progress

import com.pianopro.core.eval.EvaluationResult
import com.pianopro.core.eval.SpokenResult
import com.pianopro.core.model.Score
import kotlin.math.roundToInt

/**
 * Lo que se le dice al alumno tras volver a tocar una obra que ya superó: primero lo que va bien ([good]) y después una sola cosa que pulir
 * ([polish]), con el trozo que ensayar ([bars]) si está en un sitio concreto. Aquí no hay aprobado ni suspenso (ver [Retention]).
 */
data class ReviewNote(val headline: String, val good: List<String>, val polish: String?, val bars: IntRange?) {
    /** Lo mismo, dicho en voz alta: más corto. */
    val spoken get() = listOfNotNull(headline, good.firstOrNull(), polish).joinToString(" ")

    companion object {
        private const val MAX_GOOD = 3
        private const val FASTER = 1.05
        private const val BETTER = 0.5

        /**
         * [before] = los intentos anteriores de la misma obra; [today] = cómo va hoy contando este intento; [again] = la app la vuelve a traer.
         * Solo se dice lo que es verdad: si no hay nada que comparar, se valora que la haya vuelto a tocar.
         */
        fun of(r: EvaluationResult, score: Score?, before: List<EvalRecord>, hands: String, today: Retention.Today, again: Boolean): ReviewNote {
            val held = today != Retention.Today.ROUGH
            val headline = if (held) "¡Hecho! Hoy ha salido." else
                "¡Hecho! Hoy ha costado un poco más, y es normal: lo aprendido va y viene al principio." + if (again) " La volvemos a tocar en unos días." else ""
            val whole = r.cobertura >= 0.9
            fun bar(beat: Double) = maxOf(1, score!!.measureOf(beat))
            val failed = if (score == null) emptyList() else r.sitiosFallo.map(::bar)
            val same = before.filter { it.arreglo == null && it.manos == hands }.sortedBy { it.timestamp }
            val learned = same.firstOrNull { it.superado }
            val good = mutableListOf<String>()
            if (whole) {
                if (r.dominada) good += "La has tocado sin un solo fallo."
                if (score != null) same.lastOrNull()?.let { last ->
                    val fixed = last.fallos.map(::bar).distinct().sorted() - failed.toSet() - r.parones.toSet()
                    if (fixed.isNotEmpty()) good += if (fixed.size == 1) "El compás ${fixed[0]}, que la última vez falló, hoy ha salido."
                        else "${fixed.size} compases que la última vez fallaron hoy han salido."
                }
                if (learned != null) when {
                    r.nota >= learned.nota + BETTER -> good += "Suena mejor que el día que la aprendiste."
                    r.tempoTocado >= learned.tempoTocado * FASTER && r.nota >= learned.nota - BETTER ->
                        good += "Vas más rápido que el día que la aprendiste: de ${learned.tempoTocado.roundToInt()} a ${r.tempoTocado.roundToInt()} negras por minuto."
                }
                if (score != null && !r.dominada) {
                    val all = score.notes.map { bar(it.startBeat) }.toSet()
                    val clean = (all - failed.toSet() - r.parones.toSet()).size
                    if (clean * 2 >= all.size && clean > 0) good += if (clean == all.size) "Todos los compases tienen las notas en su sitio." else "$clean de ${all.size} compases ya te salen limpios."
                }
            }
            if (good.isEmpty()) r.fortalezas.firstOrNull()?.let { good += it }
            if (good.isEmpty()) good += "Has vuelto a tocarla, y así es como se queda en los dedos."

            // Una sola cosa: el compás con más fallos o, si no hay, donde se ha parado
            val worst = failed.groupingBy { it }.eachCount().entries.sortedWith(compareBy({ -it.value }, { it.key })).firstOrNull()?.key ?: r.parones.firstOrNull()
            val last = score?.totalMeasures() ?: 0
            val polish = when {
                r.dominada -> null
                !whole -> "Si te apetece, tócala hasta el final, aunque sea más despacio."
                worst != null -> "Si te apetece pulir algo, prueba con el compás $worst, despacio y con los de al lado."
                else -> SpokenResult.advice(r, score).takeIf { it.isNotBlank() && "que cuente" !in it }
            }
            return ReviewNote(headline, good.take(MAX_GOOD), polish, if (whole && worst != null && score != null) maxOf(1, worst - 1)..minOf(last, worst + 1) else null)
        }
    }
}
