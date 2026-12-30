package com.pianopro.core.teaching

import com.pianopro.core.arrange.Arrangement
import com.pianopro.core.curriculum.CurriculumData
import com.pianopro.core.curriculum.MethodsData
import com.pianopro.core.curriculum.Piece
import com.pianopro.core.curriculum.Step
import com.pianopro.core.curriculum.UnitCourses
import com.pianopro.core.curriculum.stageBase
import com.pianopro.core.progress.EvalRecord
import com.pianopro.core.progress.Locks
import com.pianopro.core.progress.Postponing
import com.pianopro.core.progress.PracticeTime
import com.pianopro.core.progress.ProgressCalculator
import com.pianopro.core.progress.UserProfile
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.Instant
import java.time.ZoneId

/**
 * Modo profesor. El papel va por cada relación: la misma persona puede ser profesor de unos y alumno de otro. Solo viaja
 * en un sentido: el alumno que ha dado permiso sube este resumen y su profesor lo lee; lo del profesor no se sube por serlo.
 */
@Serializable
data class StudentReport(
    val name: String,
    val at: Long,
    /** Minutos de estudio por día (día = días desde 1970), solo los días en que estudió. */
    val days: List<DayMinutes> = emptyList(),
    val courses: List<CourseLine> = emptyList(),
    /** Lo estudiado últimamente, de lo más reciente a lo más antiguo. */
    val pieces: List<PieceLine> = emptyList(),
    val evals: List<EvalLine> = emptyList(),
    /** Grabaciones, solo si el alumno ha dado permiso para oírlas. */
    val takes: List<com.pianopro.core.progress.SharedTake> = emptyList(),
    /** Lo que ha comprobado la app de cada encargo; null si su versión todavía no lo hace. */
    val homework: List<HomeworkLog>? = null,
    /** Ejercicios que ha aplazado, los más recientes primero; null si su versión todavía no lo hace. */
    val notices: List<ExerciseNotice>? = null,
    /** Versión de la app del alumno (versionCode); null en las anteriores a la 0.34.0. */
    val app: Int? = null,
) {
    /** Su app sabe abrir unos deberes con un arreglo (0.44.0). */
    val knowsArrangements: Boolean get() = (app ?: 0) >= 201

    fun minutes(from: Long, to: Long): Int = days.filter { it.day in from..to }.sumOf { it.minutes }
    fun daysStudied(from: Long, to: Long): Int = days.count { it.day in from..to && it.minutes > 0 }

    /** Obras en las que tropieza, primero lo que ha tocado hace menos. */
    val stumbles: List<PieceLine> get() = pieces.filter { it.bars.isNotEmpty() }

    fun encode(): String = json.encodeToString(serializer(), this)

    /**
     * El mismo resumen con las grabaciones que quepan ([list], por orden de importancia). Se mide el texto entero ya escrito: las
     * reglas de la base de datos rechazan el resumen si llega a 500 000 caracteres, y antes se quedan fuera las tomas que el resumen.
     */
    fun withTakes(list: List<com.pianopro.core.progress.SharedTake>): StudentReport {
        var n = list.size
        while (n > 0) { val r = copy(takes = list.take(n)); if (r.encode().length <= MAX_CHARS) return r; n /= 2 }
        return copy(takes = emptyList())
    }

    /**
     * El mismo resumen con los intentos de los deberes, los más recientes primero. Sin permiso para oírlos ([sound] false), o si no
     * caben, van sin lo tocado: quedan la velocidad, los fallos y si está hecho.
     */
    fun withHomework(logs: Collection<HomeworkLog>, sound: Boolean): StudentReport {
        var left = if (sound) HOMEWORK_CHARS else 0
        return copy(homework = logs.sortedByDescending { it.last?.at ?: it.passedAt ?: 0 }.take(HOMEWORK_LINES).map { log ->
            val one = if (log.best?.at == log.last?.at) log.copy(best = null) else log
            left -= one.chars
            if (left >= 0) one else { left += one.chars; one.silent() }
        })
    }

    companion object {
        /** Sitio para lo tocado en los deberes (caracteres) y cuántos encargos se mandan. */
        const val HOMEWORK_CHARS = 150_000
        private const val HOMEWORK_LINES = 40
        /** Con margen sobre el límite de las reglas (500 000). */
        const val MAX_CHARS = 480_000
        private val json = Json { ignoreUnknownKeys = true }
        fun decode(s: String?): StudentReport? = s?.let { runCatching { json.decodeFromString(serializer(), it) }.getOrNull() }
    }
}

/** Un ejercicio aplazado por el alumno. [reason] = clave de PostponeReason; [resolvedAt] = cuándo lo superó (null = sigue pendiente). */
@Serializable
data class ExerciseNotice(
    val id: String, val itemId: String,
    /** null si el ejercicio es de elegir y no había elegido. */
    val pieceId: String? = null,
    val title: String, val reason: String, val comment: String = "",
    val at: Long, val resolvedAt: Long? = null,
    /** «Unidad 1.3, ejercicio 2». */
    val where: String = "",
) {
    /** «No me sale». */
    val label: String get() = com.pianopro.core.progress.PostponeReason.of(reason)?.label ?: "Aplazado"
}

@Serializable data class DayMinutes(val day: Long, val minutes: Int)

/** Un curso empezado: por dónde va y qué puede tocar ya de su unidad. */
@Serializable
data class CourseLine(
    val id: String, val title: String, val unit: String, val progress: Double, val next: List<PieceRef> = emptyList(),
    /** La lección por la que va; null si ha terminado el curso (o en versiones anteriores a la 0.34.0). */
    val unitId: String? = null,
    /** Cuántas lecciones, las primeras, dio por superadas la prueba de nivel. */
    val placed: Int = 0,
    /** Cuántas lecciones, las primeras, tiene abiertas (con lo aplazado puede haber alguna abierta después de otra sin terminar). */
    val opened: Int = 0,
    /** Cómo lleva los ejercicios (ver [StudentLessons]); null en versiones anteriores a la 0.34.0. */
    val items: List<ItemLine>? = null,
)

@Serializable data class PieceRef(val pieceId: String, val itemId: String, val title: String)

/** [bars] = compases en los que tropieza ahora, de menor a mayor. */
@Serializable
data class PieceLine(
    val pieceId: String, val itemId: String, val title: String,
    val lastAt: Long,
    val byDay: List<DayMinutes> = emptyList(),
    val tries: Int = 0, val best: Double? = null, val last: Double? = null, val passed: Boolean = false,
    val bars: List<Int> = emptyList(),
    /** Huella del fichero si es una canción suya, para reconocerla en otra tablet. */
    val hash: String? = null,
) {
    val minutes get() = byDay.sumOf { it.minutes }
    val ref get() = PieceRef(pieceId, itemId, title)
}

@Serializable
data class EvalLine(val at: Long, val pieceId: String, val title: String, val nota: Double, val passed: Boolean, val hands: String,
                    val summary: String = "", val bars: List<Int> = emptyList(),
                    /** En qué falló; null si no se sabe (sin grabación, con un arreglo o en versiones anteriores a la 0.34.0). */
                    val detail: EvalDetail? = null,
                    /** Una lectura a primera vista: es práctica y no lleva nota. */
                    val reading: Boolean = false)

/** Prepara el resumen que ve el profesor. */
object StudentReports {
    const val DAYS = 56L
    private const val PIECES = 40
    /** Evaluaciones que se mandan. */
    const val EVALS = 40
    private const val DETAIL_CHARS = 60_000
    private const val NEXT = 15
    private const val NOTICES = 30
    const val FUN_ITEM = "fun"

    /**
     * [trouble] = compases difíciles de una obra según sus ensayos (por el id de la obra, sin escalón de tempo);
     * [barsOf] = compases fallados en una evaluación (vacío si no se puede saber).
     */
    fun build(user: UserProfile, now: Long, zone: ZoneId, trouble: (String) -> List<Int>, barsOf: (EvalRecord) -> List<Int>, detailOf: (EvalRecord) -> EvalDetail? = { null }): StudentReport {
        // El detalle, de las más recientes: hasta donde quepa
        var left = DETAIL_CHARS
        fun detail(r: EvalRecord) = detailOf(r)?.takeIf { d -> !d.isEmpty && left > 0 && d.chars.let { left -= it; left >= 0 } }
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val first = today.minusDays(DAYS - 1)
        val since = first.atStartOfDay(zone).toInstant().toEpochMilli()
        val perDay = PracticeTime.byDay(user, first.toEpochDay(), today.toEpochDay(), zone)
        val recent = user.history.filter { it.timestamp >= since }
        val evals = recent.sortedByDescending { it.timestamp }.take(EVALS)
            .map { EvalLine(it.timestamp, it.pieceId, it.pieceTitle, it.nota, it.superado, it.manos, it.resumen, barsOf(it), detail(it),
                com.pianopro.core.curriculum.SightReading.isReading(it.itemId, it.pieceId)) }

        // Los pasos del 60 y el 80 % son la misma obra: se juntan
        val lastAt = HashMap<String, Long>()
        for (e in user.practice) if (e.start >= since) lastAt.merge(e.pieceId, e.start, ::maxOf)
        for (r in recent) lastAt.merge(r.pieceId, r.timestamp, ::maxOf)
        val works = lastAt.keys.groupBy { stageBase(it) }
        val finder = Finder(user)
        val pieces = works.entries.sortedByDescending { (_, ids) -> ids.maxOf { lastAt.getValue(it) } }.mapNotNull { (base, ids) ->
            // Se abre por el escalón que tocó el último
            val ref = finder.ref(ids.maxBy { lastAt.getValue(it) }, user.funPieces.firstOrNull { "fun-${it.id}" == base }?.title) ?: return@mapNotNull null
            val recs = user.history.filter { stageBase(it.pieceId) == base }
            val graded = recs.filter { !com.pianopro.core.curriculum.SightReading.isReading(it.itemId, it.pieceId) }
            PieceLine(ref.pieceId, ref.itemId, ref.title, ids.maxOf { lastAt.getValue(it) },
                byDay = perDay.mapNotNull { (d, m) -> rounded(ids.sumOf { m[it] ?: 0.0 })?.let { DayMinutes(d, it) } },
                tries = recs.size, best = graded.maxOfOrNull { it.nota }, last = graded.maxByOrNull { it.timestamp }?.nota,
                passed = recs.any { it.superado && it.pieceId == base }, bars = trouble(base).distinct().sorted(),
                hash = user.funPieces.firstOrNull { "fun-${it.id}" == base }?.hash)
        }.take(PIECES)

        return StudentReport(user.name, now,
            days = perDay.mapNotNull { (d, m) -> rounded(m.values.sum())?.let { DayMinutes(d, it) } },
            courses = courses(user), pieces = pieces, evals = evals, notices = notices(user, since))
    }

    /** De cada ejercicio aplazado, la última vez: lo pendiente, primero; de lo ya superado, solo lo de las últimas semanas. */
    private fun notices(user: UserProfile, since: Long): List<ExerciseNotice> =
        user.postponed.groupBy { it.itemId }.values.map { l -> l.maxBy { it.at } }.map { p ->
            ExerciseNotice(p.id, p.itemId, p.pieceId, p.title, p.reason, p.comment, p.at, Postponing.resolvedAt(user, p), Postponing.where(p.itemId))
        }.filter { it.resolvedAt == null || it.at >= since }.sortedWith(compareBy({ it.resolvedAt != null }, { -it.at })).take(NOTICES)

    /** Minutos redondeados; algo de estudio, por poco que sea, cuenta como 1. */
    private fun rounded(m: Double): Int? = if (m < 0.2) null else maxOf(1, Math.round(m).toInt())

    private fun courses(user: UserProfile): List<CourseLine> {
        val calc = ProgressCalculator(user)
        val locks = Locks(user)
        fun open(step: Step): List<PieceRef> = step.items.filter { it.options.isNotEmpty() }.flatMap { item ->
            item.options.filter { locks.pieceLock(item, step, it.id) == null }.map { PieceRef(it.id, item.id, it.title) }
        }.distinctBy { it.pieceId }.take(NEXT)
        val units = UnitCourses.all.filter { calc.unitCourseStarted(it) }.map { c ->
            val u = calc.currentUnit(c)
            CourseLine(c.id, c.title.substringAfter("Escuela PianoPRO · "), u?.let { UnitCourses.heading(it.step) } ?: "Curso terminado",
                calc.unitCourseProgress(c), u?.let { open(it.step) }.orEmpty(), u?.id, user.placedUnits[c.id] ?: 0, StudentLessons.opened(c.units.map { it.step }, locks),
                StudentLessons.lines(user, c.units.map { it.step }, u?.step, user.placedUnits[c.id] ?: 0, locks))
        }
        val methods = MethodsData.methods.filter { calc.methodStarted(it) }.map { m ->
            val s = calc.methodNext(m)?.first
            CourseLine(m.id, m.title, s?.let { "Lección ${it.number} · ${it.title}" } ?: "Terminado", calc.methodProgress(m), s?.let { open(it) }.orEmpty(),
                s?.id, 0, StudentLessons.opened(m.lessons, locks), StudentLessons.lines(user, m.lessons, s, 0, locks))
        }
        return units + methods
    }

    /** Dónde está cada pieza y cómo se llama. */
    private class Finder(private val user: UserProfile) {
        private val places: Map<String, Pair<String, Piece>> by lazy {
            val out = HashMap<String, Pair<String, Piece>>()
            for (s in CurriculumData.allSteps) for (i in s.items) for (p in i.options) out.putIfAbsent(p.id, i.id to p)
            out
        }
        fun ref(id: String, funTitle: String?): PieceRef? {
            if (funTitle != null) return PieceRef(id, FUN_ITEM, funTitle)
            val rec = user.history.lastOrNull { it.pieceId == id }
            val place = places[id]
            // Sin sitio ni evaluación es la clase de una unidad: su tiempo cuenta en el día, pero no es una obra
            return PieceRef(id, rec?.itemId ?: place?.first ?: return null, place?.second?.title ?: rec?.pieceTitle ?: return null)
        }
    }
}

/** Un encargo del profesor: una pieza (entera o unos compases) o un texto libre. */
@Serializable
data class HomeworkTask(
    val title: String,
    val note: String = "",
    val pieceId: String? = null,
    val itemId: String? = null,
    /** Canción que manda el profesor: su huella y el envío en el que va. */
    val hash: String? = null,
    val sharedId: String? = null,
    val fromBar: Int? = null,
    val toBar: Int? = null,
    /** Último día para hacerlo (días desde 1970), o null. */
    val due: Long? = null,
    /** La app lo marca como hecho cuando el alumno lo toca bien (ver [HomeworkCheck]). Los de antes de la 0.27.0, no. */
    val check: Boolean = false,
    /** Velocidad mínima para darlo por hecho, en % del tempo de la obra; null = cualquiera. */
    val minTempo: Int? = null,
    /** El arreglo con el que hay que tocarla (ver Arrangement.code); null = la obra original. Las versiones anteriores a la 0.44.0 no lo conocen. */
    val arrangement: String? = null,
) {
    /** Con qué versión de la obra se hacen; null si el arreglo es de una versión más nueva de la app. */
    val version: Arrangement? get() = if (arrangement == null) Arrangement() else Arrangement.parse(arrangement)
    /** Si se está tocando la versión que se mandó. */
    fun isFor(playing: Arrangement): Boolean = version?.let { it == playing || it.isOriginal && playing.isOriginal } == true

    fun encode(): String = json.encodeToString(serializer(), this)
    companion object {
        private val json = Json { ignoreUnknownKeys = true }
        fun decode(s: String?): HomeworkTask? = s?.let { runCatching { json.decodeFromString(serializer(), it) }.getOrNull() }
    }
}

/** El encargo ya enviado. */
data class Homework(val id: String, val teacher: String, val task: HomeworkTask, val at: Long, val doneAt: Long? = null) {
    val done get() = doneAt != null
    fun late(today: Long) = !done && task.due != null && today > task.due
}

/** Lo que consta de un encargo en el resumen del alumno, lo marque él como hecho o no. */
data class HomeworkTrace(val minutes: Int, val tries: Int, val best: Double?) {
    companion object {
        fun of(h: Homework, r: StudentReport, zone: ZoneId): HomeworkTrace? {
            val t = h.task
            val line = r.pieces.firstOrNull { t.pieceId != null && stageBase(it.pieceId) == stageBase(t.pieceId) || t.hash != null && it.hash == t.hash }
                ?: return if (t.pieceId != null || t.hash != null) HomeworkTrace(0, 0, null) else null
            val day = Instant.ofEpochMilli(h.at).atZone(zone).toLocalDate().toEpochDay()
            val evals = r.evals.filter { it.at >= h.at && stageBase(it.pieceId) == stageBase(line.pieceId) }
            return HomeworkTrace(line.byDay.filter { it.day >= day }.sumOf { it.minutes }, evals.size, evals.maxOfOrNull { it.nota })
        }
    }
}

object Bars {
    /** «compás 5», «compases 5 y 6», «compases 5 a 8 y 12». */
    fun text(bars: Collection<Int>): String {
        val b = bars.distinct().sorted()
        if (b.isEmpty()) return ""
        val runs = ArrayList<IntRange>()
        for (x in b) { val l = runs.lastOrNull(); if (l != null && x == l.last + 1) runs[runs.lastIndex] = l.first..x else runs += x..x }
        val parts = runs.flatMap { r -> when { r.first == r.last -> listOf("${r.first}"); r.last == r.first + 1 -> listOf("${r.first}", "${r.last}"); else -> listOf("${r.first} a ${r.last}") } }
        val list = if (parts.size == 1) parts[0] else parts.dropLast(1).joinToString(", ") + " y " + parts.last()
        return (if (b.size == 1) "compás " else "compases ") + list
    }

    /** El trozo que conviene mandar: el grupo de compases difíciles más junto y numeroso, con hueco para entrar y salir. */
    fun passage(bars: Collection<Int>): IntRange? {
        val b = bars.distinct().sorted()
        if (b.isEmpty()) return null
        val groups = ArrayList<MutableList<Int>>()
        for (x in b) if (groups.isNotEmpty() && x - groups.last().last() <= 2) groups.last() += x else groups += mutableListOf(x)
        val g = groups.maxBy { it.size }
        return maxOf(1, g.first() - 1)..g.last()
    }
}
