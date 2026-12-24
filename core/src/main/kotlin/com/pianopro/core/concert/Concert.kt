package com.pianopro.core.concert

import com.pianopro.core.eval.EvaluationResult
import com.pianopro.core.eval.SpokenResult
import com.pianopro.core.model.Score

/** Cuándo se da por terminada una obra cuando se tocan varias seguidas, para sacar la siguiente sin tocar la pantalla. */
object StageEnd {
    /** Silencio tras el último acorde: da tiempo a que se apague antes de cambiar de partitura. */
    const val AFTER_END_MS = 2500.0
    /** Si el último acorde no se ha reconocido (se falló), hay que estar más seguro de que se ha acabado. */
    const val NEAR_END_MS = 6000.0

    /**
     * Un silencio en mitad de la obra nunca la termina: puede ser un parón o un calderón, y sacar la siguiente partitura
     * en pleno recital sería peor que tener que pulsar «Siguiente».
     */
    fun finished(reachedEnd: Boolean, progress: Double, keysDown: Int, silenceMs: Double): Boolean =
        keysDown == 0 && ((reachedEnd && silenceMs >= AFTER_END_MS) || (progress >= 0.95 && silenceMs >= NEAR_END_MS))
}

/** Una obra del concierto ya tocada: [result] null = se la saltó. [score] = la partitura evaluada. */
class ConcertPiece(val title: String, val result: EvaluationResult?, val score: Score? = null)

/** Valoración de un concierto entero: la media de las obras y lo que solo se ve al tocarlas seguidas. */
data class ConcertReview(
    /** Media de las obras tocadas (0 si no se tocó ninguna). */
    val nota: Double,
    val tocadas: Int,
    val total: Int,
    /** Resumen en una frase: si está listo para tocarse delante de alguien. */
    val veredicto: String,
    val bien: List<String>,
    val mejorar: List<String>,
) {
    companion object {
        /** Diferencia de nota que ya se nota entre unas obras y otras. */
        private const val GAP = 0.75

        fun of(pieces: List<ConcertPiece>): ConcertReview {
            val played = pieces.mapNotNull { p -> p.result?.let { p to it } }
            val nota = if (played.isEmpty()) 0.0 else Math.round(played.map { it.second.nota }.average() * 4) / 4.0
            val good = ArrayList<String>()
            val todo = ArrayList<String>()

            val stops = played.filter { it.second.parones.isNotEmpty() }
            val unfinished = played.filter { it.second.cobertura < 0.9 }
            val skipped = pieces.filter { it.result == null }

            // Lo primero en un concierto es no pararse y llegar al final
            if (played.isNotEmpty() && stops.isEmpty() && unfinished.isEmpty())
                good += if (played.size == 1) "No te has parado en ningún momento." else "No te has parado ni una vez en las ${played.size} obras."
            for ((p, r) in stops) todo += "«${p.title}»: te has parado en ${bars(r.parones)}. Ensaya cómo seguir desde ahí sin volver atrás."
            for ((p, _) in unfinished) todo += "«${p.title}»: no has llegado al final."
            if (skipped.isNotEmpty()) todo += (if (skipped.size == 1) "Te ha faltado una obra: " else "Te han faltado ${skipped.size} obras: ") +
                skipped.joinToString(", ") { "«${it.title}»" } + (if (skipped.size == 1) ". No cuenta en la nota." else ". No cuentan en la nota.")

            // Nervios al salir y cansancio al final: solo se ven con varias obras
            if (played.size >= 3) {
                val first = played.first().second.nota
                val rest = played.drop(1).map { it.second.nota }.average()
                val half = played.size / 2
                val drop = played.take(half).map { it.second.nota }.average() - played.takeLast(half).map { it.second.nota }.average()
                when {
                    rest - first >= GAP -> todo += "La primera obra te ha salido peor que las demás. Empieza por una que te dé mucha seguridad."
                    drop >= GAP -> todo += "Has ido de más a menos. Pon las obras más difíciles antes y practica el programa entero seguido."
                    -drop >= GAP -> good += "Has ido de menos a más: el final ha sido lo mejor."
                    played.maxOf { it.second.nota } - played.minOf { it.second.nota } < GAP -> good += "Todas las obras te han salido a un nivel muy parecido."
                }
            }
            // Tocar al tempo escrito nunca es correr, aunque el curso pida menos
            val fast = played.filter { (p, r) -> r.tempoObjetivo > 0 && r.tempoTocado / r.tempoObjetivo > 1.12 && (p.score == null || r.tempoTocado > p.score.baseTempo * 1.1) }
            if (fast.isNotEmpty()) todo += "Has corrido más de la cuenta en ${fast.joinToString(", ") { "«${it.first.title}»" }}. Con público se tiende a acelerar: respira y piensa el tempo antes de empezar."

            if (played.size >= 2) {
                val best = played.maxBy { it.second.nota }
                val worst = played.minBy { it.second.nota }
                if (best.second.nota >= 7) good += "Tu mejor obra: «${best.first.title}»."
                if (worst.second.nota < best.second.nota) todo += "La que más trabajo necesita: «${worst.first.title}». ${advice(worst.first)}"
            } else played.firstOrNull()?.let { todo += advice(it.first) }

            return ConcertReview(nota, played.size, pieces.size, verdict(pieces, played.map { it.second }, nota), good, todo.filter { it.isNotBlank() })
        }

        /** El consejo principal de la obra, sin la parte buena (es lo que se dice en voz alta al evaluarla). */
        private fun advice(p: ConcertPiece): String = p.result?.let { SpokenResult.advice(it, p.score) }.orEmpty()

        private fun verdict(all: List<ConcertPiece>, played: List<EvaluationResult>, nota: Double): String = when {
            played.isEmpty() -> "No has tocado ninguna obra."
            played.size < all.size -> "Aún no has tocado el programa entero."
            played.any { it.cobertura < 0.9 } -> "Todavía no: alguna obra se ha quedado sin terminar."
            played.all { it.nota >= 7 && it.parones.isEmpty() } -> "¡Programa listo! Ya puedes tocarlo delante de quien quieras."
            nota >= 7 -> "Casi listo: solo quedan detalles."
            nota >= 5 -> "Va por buen camino: el programa ya sale entero."
            else -> "Todavía necesita ensayo antes de tocarlo para alguien."
        }

        private fun bars(l: List<Int>): String = l.distinct().take(4).let { b ->
            if (b.size == 1) "el compás ${b[0]}" else "los compases ${b.dropLast(1).joinToString(", ")} y ${b.last()}" }
    }
}
