package com.pianopro.core.fingering

import com.pianopro.core.model.Hand
import com.pianopro.core.model.MeterChange
import com.pianopro.core.model.Score
import com.pianopro.core.model.ScoreNote
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** De dónde salía el dedo que había antes de cambiarlo. */
enum class FingerSource(val etiqueta: String) { AUTOMATICO("automático"), COPIADO("copiado de un compás igual"), PARTITURA("escrito en la partitura"), TUYO("puesto por ti") }

/** Un dedo cambiado a mano. [after] = null si se ha vuelto al automático. */
@Serializable
data class FingerChange(
    val id: String,
    val at: Long,
    /** Usuario de la app que lo ha cambiado. */
    val who: String,
    val piece: String,
    /** Compás (0 = anacrusa) y pulso dentro del compás, empezando en 1. */
    val bar: Int,
    val beat: Double,
    val hand: Hand,
    val pitch: Int,
    val note: String,
    val before: Int?,
    val source: FingerSource,
    val after: Int?,
    /** Las notas de alrededor en la misma mano, con los dedos que había. */
    val passage: String,
    /** Los cambios hechos por el mismo motivo comparten [group] y [reason]. */
    val group: String? = null,
    val reason: String? = null,
)

/**
 * Registro de los dedos que se cambian a mano, con su motivo: sirve para revisar después el digitador.
 * Es solo la lista y sus reglas; la app la guarda (ver FingerLog en la app).
 */
@Serializable
data class FingerLogData(val v: Int = 1, val changes: List<FingerChange> = emptyList()) {

    /**
     * Apunta un cambio. Si la misma nota se acaba de cambiar (y aún no tiene motivo), los dos cambios son uno solo:
     * del dedo que había al principio al último elegido; si vuelve a quedar como estaba, no se apunta nada.
     */
    fun record(c: FingerChange): FingerLogData {
        val last = changes.lastOrNull { it.sameNote(c) }?.takeIf { it.reason == null && c.at - it.at in 0..MERGE_MS }
        val merged = if (last == null) c else c.copy(id = last.id, before = last.before, source = last.source, passage = last.passage)
        val rest = if (last == null) changes else changes - last
        return copy(changes = if (merged.isNoChange) rest else rest + merged)
    }

    /** Pone el mismo motivo a varios cambios; con un texto vacío se lo quita. */
    fun explain(ids: Set<String>, text: String, group: String): FingerLogData {
        val t = text.trim().ifEmpty { null }
        return copy(changes = changes.map { if (it.id in ids) it.copy(reason = t, group = if (t == null) null else group) else it })
    }

    /** Quita lo apuntado hasta [until] (incluido): así, al borrar lo ya leído, no se pierde lo apuntado después. */
    fun purge(until: Long): FingerLogData = copy(changes = changes.filter { it.at > until })

    /** Los cambios juntados por motivo, en el orden en que se hicieron; los que no tienen motivo, al final. */
    fun groups(): List<Pair<String?, List<FingerChange>>> {
        val (with, without) = changes.sortedBy { it.at }.partition { it.reason != null }
        return with.groupBy { it.group ?: it.id }.values.map { it.first().reason to it } + (if (without.isEmpty()) emptyList() else listOf(null to without))
    }

    /** El registro en texto, para compartirlo. */
    fun text(date: (Long) -> String): String = buildString {
        for ((piece, list) in changes.groupBy { it.piece }) {
            if (isNotEmpty()) append("\n\n")
            append(piece)
            for ((reason, cs) in FingerLogData(changes = list).groups()) {
                for (c in cs) append("\n- ${date(c.at)} · ${c.where}: ${c.what}. Pasaje: ${c.passage}")
                append("\n  Motivo: ${reason ?: "sin escribir"}")
            }
        }
    }

    fun encode(): String = json.encodeToString(this)

    companion object {
        const val MERGE_MS = 10 * 60_000L
        private val json = Json { ignoreUnknownKeys = true; prettyPrint = true; encodeDefaults = true }
        fun decode(s: String): FingerLogData = json.decodeFromString(s)

        /** Describe el cambio de dedo de [note]; [fingers] son los dedos que se veían antes de cambiarlo. */
        fun change(score: Score, note: ScoreNote, fingers: Map<ScoreNote, Int>, source: FingerSource, after: Int?, id: String, at: Long, who: String): FingerChange =
            FingerChange(id, at, who, score.title, score.measureOf(note.startBeat), beatInBar(score, note.startBeat), note.hand, note.pitch,
                noteName(note.pitch), fingers[note], source, after, passage(score, note, fingers))

        private val NAMES = listOf("Do", "Do#", "Re", "Mi♭", "Mi", "Fa", "Fa#", "Sol", "La♭", "La", "Si♭", "Si")
        fun noteName(pitch: Int): String = NAMES[Math.floorMod(pitch, 12)] + (Math.floorDiv(pitch, 12) - 1)

        private fun beatInBar(score: Score, beat: Double): Double {
            val m = score.meters.filter { it.beat <= beat + 1e-6 }.maxByOrNull { it.beat } ?: MeterChange(0.0, score.beatsPerMeasureNum, score.beatUnit)
            val start = score.measureStart(score.measureOf(beat))
            return Math.round(((beat - start) * m.den / 4.0 + 1) * 100) / 100.0
        }

        /** Hasta cuatro notas antes y cuatro después en la misma mano; la cambiada va entre corchetes. */
        private fun passage(score: Score, note: ScoreNote, fingers: Map<ScoreNote, Int>): String {
            val hand = score.notes.filter { it.hand == note.hand }.sortedWith(compareBy({ it.startBeat }, { it.pitch }))
            val i = hand.indexOf(note)
            if (i < 0) return ""
            return (maxOf(0, i - 4)..minOf(hand.lastIndex, i + 4)).joinToString(" ") { k ->
                val n = hand[k]
                val s = "${noteName(n.pitch)}(${fingers[n] ?: "-"})"
                // «+» une las notas que se tocan a la vez
                (if (k > maxOf(0, i - 4) && hand[k - 1].startBeat == n.startBeat) "+" else "") + if (k == i) "[$s]" else s
            }
        }
    }
}

private fun FingerChange.sameNote(o: FingerChange) =
    piece == o.piece && who == o.who && hand == o.hand && pitch == o.pitch && bar == o.bar && beat == o.beat

private val FingerChange.isNoChange get() = if (after == null) source != FingerSource.TUYO else after == before

val FingerChange.barText: String get() = if (bar == 0) "anacrusa" else "compás $bar"

/** «compás 5, pulso 2,5, Mi4 (mano derecha)» */
val FingerChange.where: String get() {
    val b = if (beat % 1.0 == 0.0) beat.toInt().toString() else beat.toString().replace('.', ',')
    return "$barText, pulso $b, $note (${hand.etiqueta})"
}

/** «3 → 2» */
val FingerChange.what: String get() = "${before ?: "-"} → ${after ?: "automático"}"
