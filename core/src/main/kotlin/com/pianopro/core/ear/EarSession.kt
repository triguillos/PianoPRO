package com.pianopro.core.ear

/**
 * Una tanda de preguntas de oído. Cada pregunta cuenta una sola vez: después de contestarla se puede volver a oír, pero
 * no a contestar, y solo se pasa a la siguiente cuando está contestada.
 */
@kotlinx.serialization.Serializable
data class EarSession(
    val spec: EarSpec,
    /** Pregunta en curso, desde 0. */
    val round: Int = 0,
    val correct: Int = 0,
    /** Si la pregunta en curso se ha acertado; null = sin contestar. */
    val answered: Boolean? = null,
    val finished: Boolean = false,
    /** En los de elegir: la respuesta buena y la dada, de cada fallo. */
    val misses: List<Pair<String, String>> = emptyList(),
    /** Acaba de llegar a los aciertos que hacen falta y quedan preguntas: el alumno elige si seguir hasta el final o dejarlo. */
    val offer: Boolean = false,
) {
    val last: Boolean get() = round + 1 >= spec.rounds
    val passed: Boolean get() = correct >= spec.pass
    val nota: Double get() = 10.0 * correct / spec.rounds

    /** Hay que guardarlo ahora: al llegar a los aciertos que hacen falta y, al final, si no se había guardado o la nota es mejor. */
    fun shouldSave(saved: Double?): Boolean = (passed || finished) && (saved == null || nota > saved) && (finished || correct == spec.pass)

    fun answer(ok: Boolean, miss: Pair<String, String>? = null): EarSession =
        if (answered != null || finished) this
        else copy(answered = ok, correct = if (ok) correct + 1 else correct, misses = if (!ok && miss != null) misses + miss else misses,
            offer = ok && correct + 1 == spec.pass && !last)

    fun next(): EarSession = when {
        answered == null || finished -> this
        last -> copy(finished = true)
        else -> copy(round = round + 1, answered = null, offer = false)
    }
}
