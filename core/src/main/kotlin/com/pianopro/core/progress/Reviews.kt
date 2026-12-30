package com.pianopro.core.progress

import com.pianopro.core.curriculum.CurriculumData
import com.pianopro.core.curriculum.Item
import com.pianopro.core.curriculum.ItemKind
import com.pianopro.core.curriculum.LessonNav
import com.pianopro.core.curriculum.Piece
import com.pianopro.core.curriculum.Step
import com.pianopro.core.curriculum.StudyUnit
import com.pianopro.core.curriculum.UnitCourse
import com.pianopro.core.curriculum.UnitCourses
import com.pianopro.core.curriculum.isSlowStage
import com.pianopro.core.curriculum.stageTitle
import kotlinx.serialization.Serializable

/** Algo que toca un día de repaso. [fresh] = no es de lo ya superado, sino una pieza sin tocar con lo mismo que se ha aprendido. */
@Serializable
data class ReviewPick(val itemId: String, val pieceId: String, val fresh: Boolean = false)

/**
 * Un día de una unidad de repaso, tal como quedó al empezarlo: la lista ya no cambia. [n] = 1, 2, 3…; [at] = cuándo se empezó.
 * No tiene por qué hacerse en una sola fecha: sigue abierto hasta que se toca todo.
 */
@Serializable
data class ReviewDay(val stepId: String, val n: Int, val at: Long, val picks: List<ReviewPick>) {
    val id get() = "$stepId#$n"

    companion object {
        /** El mismo día empezado en dos dispositivos: vale el que se empezó antes. */
        fun join(a: ReviewDay, b: ReviewDay) = if (b.at < a.at) b else a
    }
}

/** Una línea del día: qué es, si ya se ha tocado y si ha salido en algún intento (null = sin tocar o es algo nuevo). */
data class ReviewLine(val pick: ReviewPick, val item: Item, val piece: Piece, val doneAt: Long?, val held: Boolean?) {
    val done get() = doneAt != null
    val title get() = stageTitle(piece.title)
}

/** Un día de repaso para enseñarlo; [started] = ya hay algo tocado (o se ha adelantado a mano). */
data class ReviewDayView(val n: Int, val lines: List<ReviewLine>, val started: Boolean) {
    val done get() = lines.isNotEmpty() && lines.all { it.done }
    val next get() = lines.firstOrNull { !it.done }
}

/**
 * La unidad de repaso con la que acaba cada nivel o trimestre, en lugar de un examen. Son unos días ([base]) en los que cada día se tocan
 * obras ya superadas (primero las que tocaba repasar y las que peor van), técnica, lectura y oído de ese nivel, y algo nuevo del mismo
 * temario. Se avanza por hacer los días, sin nota. Si al acabarlos queda algo que no ha vuelto a salir, se añade otro día solo con eso,
 * hasta [MAX_DAYS] en total; después se avanza igual, y las obras que no salen siguen volviendo como siempre (ver [Retention]).
 */
class Reviews(private val user: UserProfile, private val unit: StudyUnit, private val course: UnitCourse) {
    val base: Int = unit.step.items.first { it.kind == ItemKind.REPASO_UNIDAD }.required

    /** Los días empezados, en orden. */
    val days: List<ReviewDay> = user.reviews.filter { it.stepId == unit.id }.sortedBy { it.n }

    private fun after(day: ReviewDay, pieceId: String) = user.history.filter { it.pieceId == pieceId && it.timestamp >= day.at && it.arreglo == null }

    fun complete(day: ReviewDay): Boolean = day.picks.all { after(day, it.pieceId).isNotEmpty() }

    /** Cuándo se tocó lo último que faltaba de un día terminado. */
    private fun endOf(day: ReviewDay): Long = day.picks.maxOf { p -> after(day, p.pieceId).minOf { it.timestamp } }

    val completed: Int get() = days.count { complete(it) }

    /** Lo que se ha tocado en el repaso y no ha llegado a salir en ningún intento desde entonces. Lo nuevo no cuenta: nadie lo ha aprendido aún. */
    fun weak(): List<ReviewPick> = days.flatMap { d -> d.picks.filter { p -> !p.fresh && after(d, p.pieceId).let { l -> l.isNotEmpty() && l.none(Retention::holds) } } }
        .distinctBy { it.pieceId }
        .filter { p -> days.none { d -> d.picks.any { it.pieceId == p.pieceId } && after(d, p.pieceId).any(Retention::holds) } }

    /** Cuántos días lleva la unidad, según cómo va saliendo. Con los días hechos ya no puede crecer, así que lo terminado no se vuelve a abrir. */
    val needed: Int get() = completed.let { k -> when { k < base -> base; k < MAX_DAYS && weak().isNotEmpty() -> k + 1; else -> k } }

    val finished: Boolean get() = completed >= needed

    /** El día que está a medias; null si no hay ninguno. */
    private val open: ReviewDay? get() = days.firstOrNull { !complete(it) }

    /** Lo que se enseña hoy: el día a medias, el que se ha terminado hoy o el que toca empezar. null = la unidad se terminó otro día. */
    fun today(startOfDay: Long): ReviewDayView? {
        open?.let { return view(it) }
        days.lastOrNull()?.takeIf { endOf(it) >= startOfDay }?.let { return view(it) }
        return next(startOfDay)
    }

    /** true si el día que toca se empieza solo, al tocar algo de su lista; si la unidad se ha abierto hoy, hay que empezarlo a mano (ver [settle]). */
    fun ready(startOfDay: Long): Boolean = Locks(SessionPlanner.morning(user, startOfDay)).lessonLock(unit.step) == null

    /** El día siguiente, si falta alguno y no hay otro a medias. */
    fun next(startOfDay: Long): ReviewDayView? {
        if (open != null || finished) return null
        val n = completed + 1
        return ReviewDayView(n, lines(preview(n, startOfDay), null), false)
    }

    fun view(day: ReviewDay) = ReviewDayView(day.n, lines(day.picks, day), true)

    private fun lines(picks: List<ReviewPick>, day: ReviewDay?): List<ReviewLine> = picks.mapNotNull { p ->
        val item = runCatching { CurriculumData.item(p.itemId) }.getOrNull() ?: return@mapNotNull null
        val piece = item.options.firstOrNull { it.id == p.pieceId } ?: return@mapNotNull null
        val tries = day?.let { after(it, p.pieceId) }.orEmpty()
        ReviewLine(p, item, piece, tries.minOfOrNull { it.timestamp }, if (p.fresh || tries.isEmpty()) null else tries.any(Retention::holds))
    }

    /**
     * Qué entraría en el día [n] si se empezara ahora. Se decide con lo que había al empezar la fecha de hoy, para que la lista no cambie
     * antes de estrenarla.
     */
    private fun preview(n: Int, startOfDay: Long): List<ReviewPick> {
        val weak = weak()
        val size = Size.of(course.dailyMinutes)
        if (n > base) return weak.take(size.total)
        val used = days.flatMap { it.picks }.map { it.pieceId }.toSet() - weak.map { it.pieceId }.toSet()
        val morning = user.copy(history = user.history.filter { it.timestamp < startOfDay })
        val level = course.levelOf(unit.id)!!.units.takeWhile { it.id != unit.id }
        val known = known(user, morning, level)
        val again = weak.map { it.pieceId }.toSet()
        // Lo tocado hoy ya está repasado (solo pasa al empezar el repaso a mano, el mismo día en que se abre)
        val now = user.history.filter { it.timestamp >= startOfDay && it.arreglo == null }.map { it.pieceId }.toSet() - again
        fun of(kinds: Set<ItemKind>) = known.filter { it.item.kind in kinds && it.piece.id !in used && it.piece.id !in now }.sortedBy { it.piece.id !in again }.map { ReviewPick(it.item.id, it.piece.id) }

        // Las obras que ya tocaba repasar hoy cuentan dentro de la unidad; las de niveles o cursos anteriores, sin llenar más de la mitad
        val (here, older) = Retention.dueToday(user, course, startOfDay).filter { it.piece.id !in used && it.piece.id !in now }.partition { d -> level.any { it.id == d.unitId } }
        val due = (older.take(size.works / 2) + here).map { ReviewPick(it.item.id, it.piece.id) }
        val works = distinctWorks(of(Retention.WORKS).filter { it.pieceId in again } + due + of(Retention.WORKS))
        val technique = of(TECHNIQUE); val reading = of(setOf(ItemKind.LECTURA)); val ear = of(setOf(ItemKind.OIDO))
        val chosen = mutableListOf<ReviewPick>()
        chosen += technique.take(size.technique) + works.take(size.works) + reading.take(size.reading) + ear.take(1)
        // Si de algo no hay bastante (Piano moderno casi no tiene lecturas), se completa con lo demás
        val rest = (works.drop(size.works).zipAll(technique.drop(size.technique)) + reading.drop(size.reading) + ear.drop(1)).filter { it !in chosen }
        chosen += rest.take(maxOf(0, size.total - 1 - chosen.size))
        fresh(level, used + chosen.map { it.pieceId }, chosen.map(::titleOf).toSet())?.let { chosen += it }
        if (chosen.isNotEmpty()) return order(chosen)
        // Sin nada tocado en este nivel (viene de la prueba de nivel) o con todo ya repasado: lo obligatorio, desde el principio
        val must = level.flatMap { it.step.items }.filter { Lessons.counts(it) && it.options.isNotEmpty() && it.kind != ItemKind.TU_CANCION && !it.optional }
        return must.filter { it.kind in Retention.WORKS }.ifEmpty { must }.drop((n - 1) * size.works).ifEmpty { must }.take(size.works).map { ReviewPick(it.id, it.options.last().id) }
    }

    /** Primero la técnica, para calentar; las obras; la lectura; el oído, y al final lo nuevo. */
    private fun order(picks: List<ReviewPick>): List<ReviewPick> = picks.sortedBy { p ->
        val k = CurriculumData.item(p.itemId).kind
        when { p.fresh -> 4; k in TECHNIQUE -> 0; k in Retention.WORKS -> 1; k == ItemKind.LECTURA -> 2; else -> 3 }
    }

    /** Una pieza opcional de este nivel que no se ha tocado nunca; lo corto antes que las obras, y de las unidades más recientes. */
    private fun fresh(level: List<StudyUnit>, not: Set<String>, titles: Set<String>): ReviewPick? {
        val touched = user.history.map { it.pieceId }.toSet()
        return level.asReversed().flatMap { it.step.items }.filter { it.optional && it.kind in FRESH }.sortedBy { FRESH.indexOf(it.kind) }
            .firstNotNullOfOrNull { i -> i.options.firstOrNull { it.id !in touched && it.id !in not && stageTitle(it.title) !in titles }?.let { ReviewPick(i.id, it.id, fresh = true) } }
    }

    private class Known(val item: Item, val piece: Piece)

    /** Lo superado de esas unidades, empezando por lo que peor va: lo que no salió la última vez, lo que se superó justo y lo que hace más que no se toca. */
    private fun known(user: UserProfile, morning: UserProfile, level: List<StudyUnit>): List<Known> {
        val passed = user.passedPieceIds()
        val calc = ProgressCalculator(user)
        val byPiece = morning.history.filter { it.arreglo == null }.groupBy { it.pieceId }
        return level.flatMap { u -> u.step.items.flatMap { i -> val all = i.options.filter { it.id in passed && !isSlowStage(it.id) }
            // Lo que ha dado por sabido la prueba de nivel también se repasa, aunque nunca se haya tocado aquí
            (if (all.isEmpty() && Lessons.counts(i) && calc.itemState(i, u.step).convalidated) i.options.takeLast(1) else all).map { Known(i, it) } } }.distinctBy { it.piece.id }
            .sortedWith(compareBy({ k -> byPiece[k.piece.id]?.maxByOrNull { it.timestamp }?.let(Retention::holds) != false },
                { k -> !tight(byPiece[k.piece.id].orEmpty()) }, { k -> byPiece[k.piece.id]?.maxOfOrNull { it.timestamp } ?: 0L }))
    }

    private fun tight(tries: List<EvalRecord>): Boolean {
        val sorted = tries.sortedBy { it.timestamp }
        val at = sorted.indexOfFirst { it.superado }
        return at >= 0 && (sorted[at].nota < TIGHT || at + 1 >= TRIES)
    }

    /** La misma obra puede estar en dos sitios con otro tempo: solo entra una vez. Y dos versiones de una canción, mejor en días distintos. */
    private fun distinctWorks(l: List<ReviewPick>) = l.distinctBy { p -> CurriculumData.allPieces[p.pieceId]?.let(Retention::work) ?: p.pieceId }.distinctBy(::titleOf)

    private fun titleOf(p: ReviewPick) = CurriculumData.allPieces[p.pieceId]?.let { stageTitle(it.title) } ?: p.pieceId

    /** Cuánto entra cada día según lo larga que es la sesión del curso. */
    private class Size(val works: Int, val technique: Int, val reading: Int) {
        val total = works + technique + reading + 2   // uno de oído y uno nuevo
        companion object {
            fun of(minutes: Int) = when { minutes < 30 -> Size(2, 1, 1); minutes < 45 -> Size(3, 1, 1); minutes < 75 -> Size(4, 2, 2); else -> Size(5, 3, 2) }
        }
    }

    companion object {
        const val MAX_DAYS = 5
        private const val TIGHT = 8.0
        private const val TRIES = 3
        private val TECHNIQUE = setOf(ItemKind.TECNICA, ItemKind.ACORDES)
        private val FRESH = listOf(ItemKind.LECTURA, ItemKind.ACORDES, ItemKind.TECNICA, ItemKind.CANCION, ItemKind.METODO)

        private fun <T> List<T>.zipAll(b: List<T>): List<T> = (0 until maxOf(size, b.size)).flatMap { listOfNotNull(getOrNull(it), b.getOrNull(it)) }

        /** El repaso de esa unidad; null si no es una unidad de repaso. */
        fun of(user: UserProfile, stepId: String): Reviews? {
            val course = UnitCourses.courseOfStep(stepId) ?: return null
            val unit = course.unit(stepId)!!
            return if (unit.isReview) Reviews(user, unit, course) else null
        }

        /** El día de repaso que se puede tocar hoy en ese curso (empezado o por empezar), con su unidad; null si no está en un repaso. */
        fun active(user: UserProfile, course: UnitCourse, startOfDay: Long): Pair<StudyUnit, ReviewDayView>? {
            val locks = Locks(user)
            return course.units.filter { it.isReview && locks.lessonLock(it.step) == null }.firstNotNullOfOrNull { u ->
                Reviews(user, u, course).today(startOfDay)?.takeIf { it.started || !locks.passable(u.step) }?.let { u to it }
            }
        }

        /**
         * Apunta el día de repaso que se estrena al tocar [r]: el primero, o el siguiente si el anterior se terminó otra fecha. Si la
         * unidad se ha abierto hoy mismo no se estrena sola, porque podría ser una pieza que se repite sin más; para eso está [start].
         */
        fun settle(user: UserProfile, r: EvalRecord, startOfDay: Long): UserProfile {
            if (r.arreglo != null) return user
            val new = UnitCourses.all.filter { c -> c.id in user.placedUnits || r.itemId.startsWith(c.id + "-p") || user.history.any { it.itemId.startsWith(c.id + "-p") } }.mapNotNull { c ->
                val unit = ProgressCalculator(user).currentUnit(c)?.takeIf { it.isReview } ?: return@mapNotNull null
                val rev = Reviews(user, unit, c)
                if (!rev.ready(startOfDay) || rev.today(startOfDay)?.started != false) return@mapNotNull null
                val n = rev.completed + 1
                rev.preview(n, startOfDay).takeIf { l -> l.any { it.pieceId == r.pieceId } }?.let { ReviewDay(unit.id, n, r.timestamp, it) }
            }
            return if (new.isEmpty()) user else user.copy(reviews = user.reviews + new)
        }

        /** true si antes de haber repasos ya se aprobó ahí el examen que había y se siguió adelante: no se vuelve a abrir. */
        fun examPassed(user: UserProfile, step: Step): Boolean =
            user.history.any { it.superado && it.itemId.startsWith("${step.id}-") } &&
                LessonNav.nextLesson(step)?.items?.map { it.id }?.toSet()?.let { ids -> user.history.any { it.itemId in ids } } == true

        /** Empieza a mano el día siguiente, sin esperar a mañana. */
        fun start(user: UserProfile, stepId: String, now: Long, startOfDay: Long): UserProfile {
            val rev = of(user, stepId) ?: return user
            if (rev.next(startOfDay) == null) return user
            val n = rev.completed + 1
            return user.copy(reviews = user.reviews + ReviewDay(stepId, n, now, rev.preview(n, startOfDay)))
        }
    }
}
