package com.pianopro.core.progress

import com.pianopro.core.curriculum.stageBase
import com.pianopro.core.eval.PedalEvent
import com.pianopro.core.eval.Performance
import com.pianopro.core.eval.PlayedNote
import com.pianopro.core.model.HandSelection
import com.pianopro.core.model.PedalSpan
import com.pianopro.core.model.Score
import com.pianopro.core.model.ScoreNote
import com.pianopro.core.model.TempoChange
import kotlinx.serialization.Serializable
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.util.Base64
import java.util.zip.DeflaterOutputStream
import java.util.zip.InflaterInputStream

/** Una obra tocada en un recital. Va aparte del historial, porque un recital no cambia el progreso. */
@Serializable
data class RecitalTake(
    val pieceId: String,
    val pieceTitle: String,
    val timestamp: Long,
    /** Fichero en filesDir/grabaciones. */
    val grabacion: String,
    /** Nota en modo concierto; null al tocar para alguien, que no se puntúa. */
    val nota: Double? = null,
    val recital: String = "",
    val arreglo: String? = null,
)

/** Una grabación guardada: de una evaluación ([eval]) o de un recital ([recital] = su nombre). */
data class Take(
    val file: String,
    val at: Long,
    val pieceId: String,
    val title: String,
    val nota: Double?,
    val manos: String,
    val arreglo: String? = null,
    val recital: String? = null,
    val eval: EvalRecord? = null,
    val starred: Boolean = false,
) {
    /** La obra, sin el escalón de tempo: tocarla al 60 % y al 100 % es la misma evolución. */
    val work: String get() = stageBase(pieceId)
    /** Solo se comparan entre sí las tomas de lo mismo: las mismas manos y el mismo arreglo. */
    val version: Pair<String, String?> get() = manos to arreglo
    /** La obra entera: las dos manos y sin arreglo. */
    val complete: Boolean get() = manos == HandSelection.BOTH.etiqueta && arreglo == null
}

/** Las grabaciones del alumno: cuáles hay, cuáles se conservan y qué dos se comparan. */
object Takes {
    /** Lo que no es ni la primera, ni la mejor, ni la última, ni la del mes, ni tiene estrella, se borra pasados estos meses. */
    const val KEEP_MONTHS = 3L

    /** Todas las grabaciones anotadas, de la más antigua a la más reciente. */
    fun of(user: UserProfile): List<Take> {
        val evals = user.history.mapNotNull { r ->
            Take(r.grabacion ?: return@mapNotNull null, r.timestamp, r.pieceId, r.pieceTitle, r.nota, r.manos, r.arreglo, eval = r, starred = r.grabacion in user.starredTakes)
        }
        val recitals = user.recitalTakes.map {
            Take(it.grabacion, it.timestamp, it.pieceId, it.pieceTitle, it.nota, HandSelection.BOTH.etiqueta, it.arreglo, recital = it.recital, starred = it.grabacion in user.starredTakes)
        }
        return (evals + recitals).distinctBy { it.file }.sortedBy { it.at }
    }

    /**
     * Las que ya no hace falta guardar. De cada obra (y de cada forma de tocarla: manos y arreglo) se quedan siempre la primera, la
     * mejor, la última y la mejor de cada mes, además de las que tienen estrella y de todo lo de los últimos [KEEP_MONTHS] meses.
     * [takes] = solo las que siguen en la tablet: así, si falta alguna, su sitio lo ocupa otra que sí se puede oír.
     */
    fun expired(takes: List<Take>, now: Long, zone: ZoneId): List<Take> {
        val limit = Instant.ofEpochMilli(now).atZone(zone).minusMonths(KEEP_MONTHS).toInstant().toEpochMilli()
        val keep = HashSet<String>()
        for (group in takes.groupBy { it.work to it.version }.values) {
            keep += group.minBy { it.at }.file
            keep += group.maxBy { it.at }.file
            best(group)?.let { keep += it.file }
            for (month in group.groupBy { YearMonth.from(Instant.ofEpochMilli(it.at).atZone(zone)) }.values)
                keep += (best(month) ?: month.maxBy { it.at }).file
        }
        return takes.filter { it.at < limit && !it.starred && it.file !in keep }
    }

    /** La de mejor nota y, entre iguales, la más reciente; null si ninguna tiene nota. */
    fun best(takes: List<Take>): Take? = takes.filter { it.nota != null }.maxWithOrNull(compareBy({ it.nota }, { it.at }))

    /**
     * «Antes y ahora»: la primera y la última toma de una obra tocadas igual. Se prefiere la obra entera; si solo se ha repetido con
     * una mano o con un arreglo, se compara eso. null si todavía no hay dos.
     */
    fun beforeAndNow(takes: List<Take>): Pair<Take, Take>? {
        val groups = takes.groupBy { it.version }.values.filter { it.size >= 2 }
        val g = groups.firstOrNull { it.first().complete } ?: groups.maxByOrNull { l -> l.maxOf { it.at } } ?: return null
        return g.minBy { it.at } to g.maxBy { it.at }
    }

    /** Por obras, primero la última que se ha tocado. */
    fun works(takes: List<Take>): List<List<Take>> = takes.groupBy { it.work }.values.sortedByDescending { l -> l.maxOf { it.at } }

    /**
     * Lo que oye el profesor de cada obra: con qué empezó, la mejor y la última. Empieza por las obras más recientes y para al llenar
     * [budget] caracteres. [load] = lo tocado en esa toma, o null si no se puede leer.
     */
    fun share(takes: List<Take>, budget: Int, load: (Take) -> Performance?): List<SharedTake> {
        val out = ArrayList<SharedTake>()
        var left = budget
        for (work in works(takes)) {
            val pair = beforeAndNow(work)
            val chosen = listOfNotNull(work.maxBy { it.at }, pair?.second, pair?.first, best(work)).distinctBy { it.file }
            for (t in chosen) {
                val data = TakeCodec.encode(load(t) ?: continue)
                left -= data.length + SharedTake.OVERHEAD
                if (left < 0) return out
                out += SharedTake(t.at, t.work, t.title, t.nota, listOfNotNull(t.manos.takeIf { !t.complete && it != HandSelection.BOTH.etiqueta },
                    "con arreglo".takeIf { t.arreglo != null }, t.recital?.let { "recital" }).joinToString(" · "), data)
            }
        }
        return out
    }
}

/** Una grabación en el resumen que recibe el profesor. [how] = cómo la tocó, si no es la obra entera («Mano derecha», «recital»). */
@Serializable
data class SharedTake(val at: Long, val work: String, val title: String, val nota: Double?, val how: String = "", val data: String) {
    fun performance(): Performance? = TakeCodec.decode(data)
    internal companion object { const val OVERHEAD = 250 }
}

/** Lo tocado en muy poco sitio, para mandarlo por internet: tiempos al milisegundo, comprimido y en texto. */
object TakeCodec {
    private const val VERSION = 1
    /** Tope al leer: ninguna obra llega, y un dato estropeado no puede llenar la memoria. */
    private const val MAX = 200_000

    fun encode(p: Performance): String {
        val bytes = ByteArrayOutputStream()
        DeflaterOutputStream(bytes).use { o ->
            fun put(v: Long) { var x = v; while (x >= 0x80) { o.write((x and 0x7F or 0x80).toInt()); x = x ushr 7 }; o.write(x.toInt()) }
            fun ms(d: Double) = Math.round(d).coerceAtLeast(0)
            put(VERSION.toLong())
            val notes = p.notes.sortedBy { it.onsetMs }
            put(notes.size.toLong())
            var last = 0L
            for (n in notes) {
                val on = ms(n.onsetMs)
                put(on - last); put((ms(n.offsetMs) - on).coerceAtLeast(1)); put(n.pitch.coerceIn(0, 127).toLong()); put(n.velocity.coerceIn(0, 127).toLong())
                last = on
            }
            val pedal = p.pedal.sortedBy { it.timeMs }
            put(pedal.size.toLong())
            last = 0L
            for (e in pedal) { val t = ms(e.timeMs); put((t - last) * 2 + if (e.down) 1 else 0); last = t }
        }
        return Base64.getEncoder().encodeToString(bytes.toByteArray())
    }

    fun decode(s: String): Performance? = runCatching {
        InflaterInputStream(ByteArrayInputStream(Base64.getDecoder().decode(s))).buffered().use { i ->
            fun get(): Long {
                var r = 0L; var shift = 0
                while (true) { val b = i.read(); require(b >= 0 && shift < 63); r = r or ((b and 0x7F).toLong() shl shift); if (b < 0x80) return r; shift += 7 }
            }
            fun count() = get().also { require(it <= MAX) }.toInt()
            require(get() == VERSION.toLong())
            var t = 0L
            val notes = List(count()) { t += get(); val len = get(); PlayedNote(get().toInt(), t.toDouble(), (t + len).toDouble(), get().toInt()) }
            require(notes.all { it.pitch in 0..127 && it.velocity in 0..127 })
            t = 0L
            Performance(notes, List(count()) { val v = get(); t += v / 2; PedalEvent(t.toDouble(), v % 2 == 1L) })
        }
    }.getOrNull()
}

/** Lo tocado, como partitura para volver a sonar tal cual, con su pedal (1 pulso = 1 segundo). Empieza en la primera nota. */
fun Performance.asPlayable(): Score? {
    val t0 = notes.minOfOrNull { it.onsetMs } ?: return null
    val end = notes.maxOf { it.offsetMs }
    fun at(ms: Double) = maxOf(0.0, (ms - t0) / 1000.0)
    val spans = ArrayList<PedalSpan>()
    var down: Double? = null
    for (e in pedal.sortedBy { it.timeMs }) {
        if (e.down) { if (down == null) down = e.timeMs }
        else { down?.let { d -> if (at(e.timeMs) > at(d)) spans += PedalSpan(at(d), at(e.timeMs)) }; down = null }
    }
    down?.let { d -> if (at(end) > at(d)) spans += PedalSpan(at(d), at(end)) }
    return Score("Grabación", notes.map { ScoreNote(it.pitch, at(it.onsetMs), maxOf(0.05, (it.offsetMs - it.onsetMs) / 1000.0), it.velocity) },
        listOf(TempoChange(0.0, 60.0)), pedal = spans)
}
