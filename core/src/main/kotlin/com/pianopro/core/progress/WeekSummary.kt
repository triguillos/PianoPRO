package com.pianopro.core.progress

import com.pianopro.core.compose.Skill
import com.pianopro.core.curriculum.CurriculumData
import com.pianopro.core.curriculum.Item
import com.pianopro.core.curriculum.MethodsData
import com.pianopro.core.curriculum.Step
import com.pianopro.core.curriculum.UnitCourses
import com.pianopro.core.curriculum.isSlowStage
import com.pianopro.core.curriculum.stageBase
import com.pianopro.core.model.HandSelection
import com.pianopro.core.model.Score
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

/** Una semana, de lunes a domingo, en la hora del alumno. */
data class Week(val monday: LocalDate) {
    val sunday: LocalDate get() = monday.plusDays(6)
    fun plus(weeks: Long) = Week(monday.plusWeeks(weeks))
    fun startOf(day: Int, zone: ZoneId): Long = monday.plusDays(day.toLong()).atStartOfDay(zone).toInstant().toEpochMilli()
    fun start(zone: ZoneId) = startOf(0, zone)
    fun end(zone: ZoneId) = startOf(7, zone)

    companion object {
        fun of(d: LocalDate) = Week(d.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)))
        fun at(t: Long, zone: ZoneId) = of(Instant.ofEpochMilli(t).atZone(zone).toLocalDate())
    }
}

/** Una obra que ha subido: de [before] a [after] (nota), y de qué parte de su tempo a cuál. */
data class Improvement(val pieceId: String, val itemId: String, val title: String, val before: Double, val after: Double, val tempoBefore: Double, val tempoAfter: Double) {
    val faster get() = tempoAfter >= tempoBefore + WeekSummary.TEMPO_UP
    val better get() = after >= before + WeekSummary.GRADE_UP
}

/** Una obra superada o asentada en la semana. */
data class WeekPiece(val pieceId: String, val itemId: String, val title: String, val grade: Double)

enum class FocusKind { REPASAR, ATASCADA, DESTREZA, SEGUIR, REPARTIR }

/** En qué centrarse: [title] = qué y [why] = por qué y cómo. [attempts] = los intentos de la semana, para sacar de la partitura los compases que se resisten. */
data class WeekFocus(val kind: FocusKind, val title: String, val why: String, val pieceId: String? = null, val itemId: String? = null, val attempts: List<EvalRecord> = emptyList())

/**
 * El resumen de una semana: cuánto se ha tocado, qué ha mejorado y en qué centrarse después. Todo sale de lo que la app ya guarda.
 * Lo de cada semana se calcula con lo que había al acabarla, para que el resumen de una semana pasada no cambie con lo que se toque después.
 */
data class WeekSummary(
    val week: Week,
    /** Minutos de cada día en los cursos y métodos, de lunes a domingo. */
    val study: List<Double>,
    /** Minutos de cada día en las canciones del modo diversión. */
    val songs: List<Double>,
    /** Minutos de la semana en cada pieza, con sus pasos de tempo juntos (o en la clase de una unidad, con su id), de más a menos. */
    val byPiece: List<Pair<String, Double>>,
    /** true si el tiempo, o parte, se ha estimado por las evaluaciones (la app aún no lo medía). */
    val estimated: Boolean,
    /** Minutos de la semana anterior (null si no se puede comparar: sin datos o con otra forma de medir). */
    val previous: Double?,
    val evaluations: Int,
    /** Días en los que se ha tocado algo. */
    val days: Int,
    val passed: List<WeekPiece>,
    /** Técnica, lecturas, oído y pasos lentos superados por primera vez. */
    val exercises: Int,
    val settled: List<WeekPiece>,
    val improved: List<Improvement>,
    val focus: List<WeekFocus>,
) {
    val minutes get() = study.sum() + songs.sum()
    val empty get() = evaluations == 0 && minutes < 1

    companion object {
        /** Lo que tiene que subir la nota, o el tempo, para decir que una obra ha mejorado y no que ha salido un poco distinta. */
        const val GRADE_UP = 1.0
        const val TEMPO_UP = 0.1
        private const val TRIES = 3
        private const val FOCUS = 3
        private const val STAGE = " · a tempo (100 %)"

        private val places: Map<String, Pair<Step, Item>> by lazy { CurriculumData.allSteps.flatMap { s -> s.items.map { it.id to (s to it) } }.toMap() }

        private fun isWork(r: EvalRecord): Boolean {
            if (isSlowStage(r.pieceId)) return false
            val kind = places[r.itemId]?.second?.kind ?: return PracticeTime.isFun(r.pieceId)
            return kind in Retention.WORKS || PracticeTime.isFun(r.pieceId)
        }
        private fun tempo(r: EvalRecord) = if (r.tempoObjetivo > 0) r.tempoTocado / r.tempoObjetivo else 1.0
        private fun title(r: EvalRecord) = r.pieceTitle.removeSuffix(STAGE)
        private fun oneHand(r: EvalRecord) = r.manos == HandSelection.LEFT.etiqueta || r.manos == HandSelection.RIGHT.etiqueta

        /**
         * Compases que se resisten: los que fallan en al menos dos de los intentos [recs] de una obra, los peores primero.
         * Dentro de un intento un compás cuenta una vez, por muchas notas que fallen.
         */
        fun hardBars(recs: List<EvalRecord>, score: Score, max: Int = 3): List<Int> =
            recs.flatMap { r -> r.fallos.map { maxOf(1, score.measureOf(it)) }.distinct() }.groupingBy { it }.eachCount()
                .filterValues { it >= 2 }.entries.sortedWith(compareBy({ -it.value }, { it.key })).take(max).map { it.key }

        /** Minutos de cada pieza en cada día, de lunes a domingo. */
        private fun byDay(user: UserProfile, week: Week, zone: ZoneId): List<Map<String, Double>> =
            week.monday.toEpochDay().let { d -> PracticeTime.byDay(user, d, d + 6, zone).toSortedMap().values.toList() }

        fun minutes(user: UserProfile, week: Week, zone: ZoneId) = byDay(user, week, zone).sumOf { it.values.sum() }

        /** [skill] = la destreza que más cuesta ahora (ver WeaknessProfile); solo tiene sentido en la semana en curso o la que acaba de terminar. */
        fun of(user: UserProfile, week: Week, now: Long, zone: ZoneId, skill: Skill? = null): WeekSummary {
            val start = week.start(zone); val end = week.end(zone)
            val then = user.copy(history = user.history.filter { it.timestamp < end }.sortedBy { it.timestamp }, practice = user.practice.filter { it.start < end })
            val before = then.history.filter { it.timestamp < start }
            val inWeek = then.history.filter { it.timestamp >= start }

            // Tiempo
            val byDay = byDay(user, week, zone)
            val measured = user.practice.filter { !PracticeTime.isFun(it.pieceId) }.minOfOrNull { it.start } ?: Long.MAX_VALUE
            val total = byDay.sumOf { it.values.sum() }
            val prev = week.plus(-1)
            val previous = if (end > now || prev.start(zone) < measured) null else minutes(user, prev, zone).takeIf { it >= 1 }
            val byPiece = byDay.flatMap { it.entries }.groupBy({ stageBase(it.key) }, { it.value }).map { it.key to it.value.sum() }.sortedByDescending { it.second }
            val dates = inWeek.map { Instant.ofEpochMilli(it.timestamp).atZone(zone).toLocalDate() }.toSet()
            val days = (0..6).count { byDay[it].values.sum() >= 1 || week.monday.plusDays(it.toLong()) in dates }

            // Lo superado por primera vez
            val old = before.filter { it.superado }.map { it.pieceId }.toSet()
            val fresh = inWeek.filter { it.superado && it.pieceId !in old }.groupBy { it.pieceId }.values
            val passed = fresh.filter { isWork(it.first()) }.map { l -> WeekPiece(l[0].pieceId, l[0].itemId, title(l[0]), l.maxOf { it.nota }) }

            // Lo que además ha quedado asentado
            val courses = UnitCourses.all.filter { c -> then.history.any { it.itemId.startsWith(c.id + "-p") } }
            val lastDay = week.startOf(6, zone)
            fun retention(u: UserProfile) = courses.flatMap { Retention.of(u, it, lastDay) }.distinctBy { it.piece.id }
            val now2 = retention(then)
            val settledBefore = retention(then.copy(history = before)).filter { it.settled }.map { it.piece.title }.toSet()
            val settled = now2.filter { it.settled && it.piece.title !in settledBefore }.map { s ->
                WeekPiece(s.piece.id, s.item.id, s.piece.title.removeSuffix(STAGE), then.history.last { it.pieceId == s.piece.id }.nota) }

            // Lo que ha subido: la misma pieza, con las mismas manos y el mismo arreglo, frente a lo mejor de antes (o al primer intento)
            val listed = (passed + settled).map { it.pieceId }.toSet()
            val improved = then.history.groupBy { Triple(it.pieceId, it.manos, it.arreglo) }.mapNotNull { (key, l) ->
                if (key.first in listed) return@mapNotNull null
                val mine = l.filter { it.timestamp >= start }
                val base = l.filter { it.timestamp < start }.maxByOrNull { it.nota } ?: mine.firstOrNull() ?: return@mapNotNull null
                val best = mine.filter { it !== base }.maxWithOrNull(compareBy({ it.nota }, { tempo(it) })) ?: return@mapNotNull null
                Improvement(best.pieceId, best.itemId, title(best), base.nota, best.nota, tempo(base), tempo(best))
                    // Más nota tocando bastante más lento, o más deprisa y peor, no es mejorar
                    .takeIf { i -> i.better && i.tempoAfter > i.tempoBefore - TEMPO_UP || i.faster && i.after >= i.before - 0.25 }
            }.sortedByDescending { (it.after - it.before) + 5 * (it.tempoAfter - it.tempoBefore) }.distinctBy { it.pieceId }

            return WeekSummary(week, byDay.map { d -> d.filterKeys { !PracticeTime.isFun(it) }.values.sum() }, byDay.map { d -> d.filterKeys(PracticeTime::isFun).values.sum() },
                byPiece, total > 0 && start < measured, previous, inWeek.size, days, passed, fresh.size - passed.size, settled, improved,
                focus(then, inWeek, now2, days, total, end <= now, skill))
        }

        private fun focus(user: UserProfile, inWeek: List<EvalRecord>, works: List<Settled>, days: Int, minutes: Double, over: Boolean, skill: Skill?): List<WeekFocus> {
            if (user.history.isEmpty()) return emptyList()
            val out = mutableListOf<WeekFocus>()
            // Lo que más se ha resistido: varios intentos y sigue sin salir
            val passed = user.passedPieceIds()
            inWeek.filter { it.arreglo == null && it.pieceId !in passed && !(oneHand(it) && it.nota >= 7) }.groupBy { it.pieceId }.values
                .filter { it.size >= TRIES }.maxByOrNull { it.size }?.let { l ->
                    val r = l.last()
                    out += WeekFocus(FocusKind.ATASCADA, title(r), "La has evaluado ${l.size} veces en la semana y todavía no sale. Antes de volver a evaluarla, ensaya despacio solo lo que falla.",
                        r.pieceId, r.itemId, l)
                }
            // Lo que ya se sabía y se está resistiendo
            works.filter { it.struggling }.maxByOrNull { s -> user.history.last { it.pieceId == s.piece.id }.timestamp }?.let {
                out += WeekFocus(FocusKind.REPASAR, it.piece.title.removeSuffix(STAGE), "Lleva unos días costando, y es normal que lo aprendido vaya y venga. Tócala despacio o por trozos, sin prisa.", it.piece.id, it.item.id)
            }
            // Todo en uno o dos días cunde menos que repartido
            if (over && days in 1..2 && minutes >= 40) out += WeekFocus(FocusKind.REPARTIR, "Reparte el tiempo en más días",
                "Has tocado ${if (days == 1) "un solo día" else "dos días"}. El mismo tiempo, en ratos cortos repartidos por la semana, se aprovecha mejor.")
            val next = next(user)
            if (skill != null && out.size < FOCUS - (if (next == null) 0 else 1))
                out += WeekFocus(FocusKind.DESTREZA, skill.label, "Es lo que más te cuesta en tus evaluaciones: ${skill.focus}. Tienes estudios cortos para eso en «Ejercicios a medida».")
            return out.take(if (next == null) FOCUS else FOCUS - 1) + listOfNotNull(next)
        }

        /** Por dónde sigue el último curso o método en el que se ha evaluado algo. */
        private fun next(user: UserProfile): WeekFocus? {
            val calc = ProgressCalculator(user)
            for (r in user.history.asReversed()) {
                val step = places[r.itemId]?.first ?: continue
                val (s, i) = UnitCourses.courseOfStep(step.id)?.let { return@let calc.unitCourseNext(it) }
                    ?: MethodsData.methods.firstOrNull { m -> m.lessons.any { it.id == step.id } }?.let { calc.methodNext(it) } ?: return null
                return WeekFocus(FocusKind.SEGUIR, i.title, "Lo siguiente de tu curso: ${Lessons.label(s)}, «${s.title}», ejercicio ${Lessons.exerciseNumber(s, i)}.", i.options.singleOrNull()?.id, i.id)
            }
            return null
        }
    }
}
