package com.pianopro.core.concert

import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/** Nota de una obra en un concierto; null = se la saltó. */
@Serializable
data class PieceGrade(val title: String, val nota: Double?)

/** Resumen de una vez que se tocó el recital en modo concierto. */
@Serializable
data class ConcertRecord(val at: Long, val nota: Double, val pieces: List<PieceGrade>)

/** Un recital: obras en el orden en que se van a tocar ([pieces] = ids de pieza, los mismos que usa la app para abrirlas). */
@Serializable
data class Recital(
    val id: String,
    val name: String,
    val pieces: List<String> = emptyList(),
    /** Las veces que se ha tocado en modo concierto, de la más antigua a la más reciente. */
    val concerts: List<ConcertRecord> = emptyList(),
) {
    /** Las obras no se repiten: las que ya estaban se quedan en su sitio. */
    fun add(ids: Collection<String>): Recital = copy(pieces = (pieces + ids).distinct())
    fun remove(pieceId: String): Recital = copy(pieces = pieces - pieceId)

    /**
     * Mueve una obra [step] puestos entre las que se ven. Las de [hidden] (canciones que ya no están en la biblioteca) se saltan:
     * si contaran, al pulsar «subir» parecería que no pasa nada.
     */
    fun move(pieceId: String, step: Int, hidden: Set<String> = emptySet()): Recital {
        val shown = pieces.filter { it !in hidden }.toMutableList()
        val i = shown.indexOf(pieceId)
        val j = i + step
        if (i < 0 || j !in shown.indices) return this
        shown.removeAt(i); shown.add(j, pieceId)
        return copy(pieces = shown + pieces.filter { it in hidden })
    }

    fun played(r: ConcertRecord): Recital = copy(concerts = (concerts + r).takeLast(MAX_CONCERTS))

    companion object {
        const val MAX_CONCERTS = 30
        private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }
        fun encode(l: List<Recital>): String = json.encodeToString(ListSerializer(serializer()), l)
        fun decode(s: String): List<Recital> = json.decodeFromString(ListSerializer(serializer()), s)
    }
}
