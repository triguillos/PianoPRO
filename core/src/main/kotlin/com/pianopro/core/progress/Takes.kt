package com.pianopro.core.progress

import com.pianopro.core.curriculum.stageBase
import com.pianopro.core.curriculum.stageTempo
import com.pianopro.core.curriculum.stageTitle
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

    /** El tempo tocado respecto al que se pedía en ese paso; null si no se sabe (un recital). */
    private val ratio: Double? get() = eval?.takeIf { it.tempoObjetivo > 0 && it.tempoTocado > 0 }?.let { it.tempoTocado / it.tempoObjetivo }

    /**
     * A qué velocidad cuenta: 100 = a tempo, 80 y 60 = los pasos lentos, 0 = más despacio de lo que pide la obra. La nota se pone según
     * lo que pide cada paso, así que solo se comparan notas del mismo nivel: un 10 al 60 % no es mejor que un 9 a tempo.
     */
    val level: Int get() {
        val stage = Math.round(stageTempo(pieceId) * 100).toInt()
        return if (stage < 100 || eval?.superado == true || (ratio ?: 1.0) >= A_TEMPO) stage else 0
    }

    /** El tempo tocado, en % del de la obra; si se queda a un paso del que se pedía, ese. null si no se sabe. */
    val percent: Int? get() {
        val stage = stageTempo(pieceId) * 100
        val real = Math.round((ratio ?: return null) * stage).toInt()
        return if (Math.abs(real - stage) <= 5) Math.round(stage).toInt() else real
    }
    val bpm: Int? get() = eval?.tempoTocado?.takeIf { it > 0 }?.let { Math.round(it).toInt() }

    companion object {
        private const val A_TEMPO = 0.9
        /** «al 100 % · 76 negras/min»; vacío si no se sabe. */
        fun speedText(percent: Int?, bpm: Int?): String = listOfNotNull(percent?.let { "al $it %" }, bpm?.let { "$it negras/min" }).joinToString(" · ")
    }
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
     * última, la mejor y la última de las que van a tempo (ver [focus]) y la mejor de cada mes, además de las que tienen estrella y de todo lo de los últimos [KEEP_MONTHS] meses.
     * [takes] = solo las que siguen en la tablet: así, si falta alguna, su sitio lo ocupa otra que sí se puede oír.
     */
    fun expired(takes: List<Take>, now: Long, zone: ZoneId): List<Take> {
        val limit = Instant.ofEpochMilli(now).atZone(zone).minusMonths(KEEP_MONTHS).toInstant().toEpochMilli()
        val keep = HashSet<String>()
        for (group in takes.groupBy { it.work to it.version }.values) {
            keep += group.minBy { it.at }.file
            keep += group.maxBy { it.at }.file
            val top = focus(group)
            keep += top.maxBy { it.at }.file
            best(top)?.let { keep += it.file }
            for (month in group.groupBy { YearMonth.from(Instant.ofEpochMilli(it.at).atZone(zone)) }.values)
                keep += focus(month).let { best(it) ?: it.maxBy { t -> t.at } }.file
        }
        return takes.filter { it.at < limit && !it.starred && it.file !in keep }
    }

    /**
     * Las tomas que dicen cómo toca hoy la obra: las que van a tempo. Si aún no hay ninguna, las de la velocidad más alta que haya
     * superado y, si no ha superado ninguna, las de la más alta que haya tocado.
     */
    fun focus(takes: List<Take>): List<Take> {
        val levels = takes.groupBy { it.level }
        val level = 100.takeIf { it in levels }
            ?: levels.filterValues { l -> l.any { it.eval?.superado == true || it.eval?.arregloDominado == true } }.keys.maxOrNull() ?: levels.keys.maxOrNull()
        return levels[level].orEmpty()
    }

    /** Las tomas de la obra entera; si solo se ha tocado con una mano o con un arreglo, las hechas como la última. */
    fun main(takes: List<Take>): List<Take> = takes.filter { it.complete }.ifEmpty { takes.maxByOrNull { it.at }?.let { l -> takes.filter { it.version == l.version } }.orEmpty() }

    /** La mejor de una obra: entre las que van a tempo, tocadas igual. */
    fun top(takes: List<Take>): Take? = best(focus(main(takes)))

    /** La de mejor nota y, entre iguales, la más reciente; null si ninguna tiene nota. */
    fun best(takes: List<Take>): Take? = takes.filter { it.nota != null }.maxWithOrNull(compareBy({ it.nota }, { it.at }))

    /**
     * «Antes y ahora»: la primera toma de una obra y la última a tempo (ver [focus]), tocadas igual. Se prefiere la obra entera; si solo se ha repetido con
     * una mano o con un arreglo, se compara eso. null si todavía no hay dos.
     */
    fun beforeAndNow(takes: List<Take>): Pair<Take, Take>? {
        val groups = takes.groupBy { it.version }.values.filter { it.size >= 2 }
        val g = groups.firstOrNull { it.first().complete } ?: groups.maxByOrNull { l -> l.maxOf { it.at } } ?: return null
        val first = g.minBy { it.at }
        return first to (focus(g).maxBy { it.at }.takeIf { it != first } ?: g.maxBy { it.at })
    }

    /** Por obras, primero la última que se ha tocado. */
    fun works(takes: List<Take>): List<List<Take>> = takes.groupBy { it.work }.values.sortedByDescending { l -> l.maxOf { it.at } }

    /**
     * Lo que oye el profesor de cada obra: la mejor y la última a tempo (ver [focus]) y la primera, para comparar. Van por orden de
     * importancia (la mejor de cada obra, la última de cada una y, al final, las primeras), con las obras más recientes delante, y para
     * al llenar [budget] caracteres. [load] = lo tocado en esa toma, o null si no se puede leer.
     */
    fun share(takes: List<Take>, budget: Int, load: (Take) -> Performance?): List<SharedTake> {
        val works = works(takes).map { work ->
            val same = main(work)
            val top = focus(same)
            val last = top.maxBy { it.at }
            Triple(best(top) ?: last, last, same.minBy { it.at })
        }
        val out = ArrayList<SharedTake>()
        var left = budget
        for (t in (works.map { it.first } + works.map { it.second } + works.map { it.third }).distinctBy { it.file }) {
            val (best, last, first) = works.first { it.first.work == t.work }
            val data = TakeCodec.encode(load(t) ?: continue)
            left -= data.length + SharedTake.OVERHEAD
            if (left < 0) return out
            val role = listOfNotNull("la mejor".takeIf { t.file == best.file && t.nota != null }, "la última".takeIf { t.file == last.file }, "la primera".takeIf { t.file == first.file })
            out += SharedTake(t.at, t.work, stageTitle(t.title), t.nota, listOfNotNull(t.manos.takeIf { !t.complete && it != HandSelection.BOTH.etiqueta },
                "con arreglo".takeIf { t.arreglo != null }, t.recital?.let { "recital" }).joinToString(" · "), data, t.percent, t.bpm,
                // Una sola toma no necesita apellidos
                if (best.file == first.file && last.file == first.file) "" else role.joinToString(" y "))
        }
        return out
    }
}

/**
 * Una grabación en el resumen que recibe el profesor. [how] = cómo la tocó, si no es la obra entera («Mano derecha», «recital»);
 * [percent] y [bpm] = a qué velocidad; [role] = «la mejor», «la última», «la primera» (los tres, desde la 0.39.1).
 */
@Serializable
data class SharedTake(val at: Long, val work: String, val title: String, val nota: Double?, val how: String = "", val data: String,
                      val percent: Int? = null, val bpm: Int? = null, val role: String = "") {
    fun performance(): Performance? = TakeCodec.decode(data)
    /** «al 100 % · 76 negras/min». En las tomas de versiones anteriores la velocidad solo consta en el título del paso. */
    val speed: String get() = Take.speedText(percent ?: when {
        title.endsWith(" · al 60 %") -> 60
        title.endsWith(" · al 80 %") -> 80
        title.endsWith(" · a tempo (100 %)") -> 100
        else -> null
    }, bpm)
    internal companion object { const val OVERHEAD = 330 }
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
