package com.pianopro.core.progress

import com.pianopro.core.curriculum.CurriculumData
import com.pianopro.core.curriculum.Item
import com.pianopro.core.curriculum.ItemKind
import com.pianopro.core.curriculum.MethodsData
import com.pianopro.core.curriculum.Step
import com.pianopro.core.curriculum.UnitCourse
import com.pianopro.core.curriculum.UnitCourses

/** Qué hacer al acabar la lección de hoy; [repeat] = lo que conviene repetir (ejercicio y pieza), null si nada. */
data class Advice(val text: String, val repeat: Pair<Item, String>? = null, val repeatTitle: String = "")

/**
 * Lo que se acaba con una evaluación. Son dos cosas distintas y cada una se dice con su nombre:
 *  - [unit]: la unidad (o lección) entera, con todo lo obligatorio superado (o aplazado sin cerrar el paso); suele llevar varios días;
 *  - [today]: la lista de «Sesión de hoy», repasos incluidos.
 * [next] = lo siguiente del recorrido (null si el curso o método está terminado); [left] = lo que falta de la sesión de hoy cuando la unidad se
 * acaba antes; [days] = por qué día va en la unidad si aún no la ha terminado; [advice] = qué hacer ahora, si se ha acabado lo de hoy.
 */
data class DayEnd(
    val unit: Step?,
    val today: Boolean,
    val next: Pair<Step, Item>?,
    val left: List<SessionTask> = emptyList(),
    val days: UnitDays? = null,
    val advice: Advice? = null,
    val course: UnitCourse? = null,
    /** Ejercicios de [unit] que se han quedado aplazados. */
    val pending: Int = 0,
    /** Opcionales de [unit] sin hacer: se pregunta si se quieren hacer antes de pasar a la siguiente (ver [Optionals]). */
    val optionals: List<Item> = emptyList(),
) {
    /** true si de la sesión de hoy solo quedan repasos: antes de la lección siguiente van ellos. */
    val onlyReviewsLeft get() = left.isNotEmpty() && left.all { it.must }


    /** «¡Unidad 1.4 completada!» o «¡Sesión de hoy terminada!». */
    val title get() = unit?.let { if (pending > 0) "${name(it)}: ya puedes pasar a lo siguiente" else "¡${name(it)} ${if (Lessons.article(it) == "el") "completado" else "completada"}!" } ?: "¡Sesión de hoy terminada!"

    /** Los párrafos del aviso. */
    val lines: List<String> get() = buildList {
        if (unit != null) {
            add((if (UnitCourses.isReview(unit)) "Has terminado los días de repaso. Lo que no haya salido volverá en tus próximos repasos."
                else if (pending > 0) "Has hecho todo lo obligatorio de «${unit.title}» menos ${if (pending == 1) "un ejercicio aplazado, que queda pendiente" else "$pending ejercicios aplazados, que quedan pendientes"}."
                else "Has superado todo lo obligatorio de «${unit.title}».") + if (next == null) " ¡Y con esto has terminado todo el curso!" else "")
            if (today) add("También has terminado la sesión de hoy.")
            else if (left.isNotEmpty()) add("De la sesión de hoy te queda${if (left.size == 1) "" else "n"} ${left.size} ${if (left.size == 1) "paso" else "pasos"}, ${left.sumOf { it.minutes }.let { if (it == 1) "1 minuto" else "unos $it minutos" }}.")
        } else days?.let { add("${it.label}." + if (it.finished) "" else if (UnitCourses.isReview(it.unit)) " Mañana sigues con el siguiente." else " Aún te queda parte de la unidad.") }
        advice?.let { add(it.text) }
    }

    /** «Unidad 1.3, ejercicio 1 · Cinco dedos en Sol». */
    val nextLabel: String? get() = next?.let { (s, i) -> if (UnitCourses.isReview(s)) s.title else "${name(s)}, ejercicio ${Lessons.exerciseNumber(s, i)} · ${i.title}" }

    companion object {
        private fun name(s: Step) = Lessons.label(s).replaceFirstChar { it.uppercase() }

        /** Menos de estos minutos sueltos no son «terminar antes». */
        private const val SPARE = 5

        /** Los cursos a los que puede afectar una evaluación: el suyo y, si era un repaso de un curso anterior de la Escuela, los que la traen hoy. */
        fun courses(user: UserProfile, itemId: String): List<UnitCourse> {
            val own = UnitCourses.courseOfItem(itemId)
            val calc = ProgressCalculator(user)
            return (listOfNotNull(own) + UnitCourses.all.filter { it.id != own?.id && calc.unitCourseStarted(it) }).distinctBy { it.id }
        }

        /** Lecciones de método y trimestres, que no tienen sesión diaria: avisa si [itemId] ha terminado la suya. */
        fun check(before: UserProfile, after: UserProfile, itemId: String): DayEnd? {
            val step = CurriculumData.allSteps.firstOrNull { s -> s.items.any { it.id == itemId } } ?: return null
            if (UnitCourses.courseOfStep(step.id) != null || Locks(before).passable(step) || !Locks(after).passable(step)) return null
            val calc = ProgressCalculator(after)
            return DayEnd(step, false, MethodsData.methods.firstOrNull { m -> m.lessons.any { it.id == step.id } }?.let { calc.methodNext(it) } ?: calc.nextItem(),
                pending = Locks(after).waitingIn(step).size, optionals = Optionals(after).toOffer(step))
        }

        /**
         * Compara el alumno antes ([before]) y después ([after]) de una evaluación, superada o no: un repaso cuenta para la lección de hoy salga como
         * salga. [plan] y [days] = la sesión de hoy y el día de la unidad de cada uno, hechos con los mismos datos.
         */
        fun check(before: UserProfile, after: UserProfile, course: UnitCourse, startOfDay: Long,
                  days: UnitDays?, plan: (UserProfile) -> List<SessionTask>): DayEnd? {
            val was = Locks(before); val now = Locks(after)
            val unit = course.units.map { it.step }.firstOrNull { !was.passable(it) && now.passable(it) }
            val a = plan(before); val b = plan(after)
            val today = SessionPlanner.current(a) != null && SessionPlanner.current(b) == null
            if (unit == null && !today) return null
            val left = b.filter { (!it.extra || it.must) && !it.done && !it.resting }
            return DayEnd(unit, today, ProgressCalculator(after).unitCourseNext(course), left, days?.takeIf { !now.passable(it.unit) },
                if (today) advice(after, course, b, startOfDay) else null, course, unit?.let { now.waitingIn(it).size } ?: 0,
                unit?.let { Optionals(after).toOffer(it) }.orEmpty())
        }

        /**
         * Consejo al acabar lo de hoy: repetir lo que haya salido justo o seguir. No propone repasar lo de otros días, que ya vuelve solo (ver
         * Retention).
         */
        fun advice(user: UserProfile, course: UnitCourse, tasks: List<SessionTask>, startOfDay: Long): Advice {
            val today = user.history.filter { it.timestamp >= startOfDay }
            // Lo estudiado de verdad en el curso, sin las canciones de Diversión; sin tiempo guardado no se sabe si ha terminado antes
            val real = user.practice.filter { it.start >= startOfDay && !PracticeTime.isFun(it.pieceId) }.sumOf { it.seconds } / 60
            val spare = if (real > 0) course.dailyMinutes - real else 0
            val early = spare >= SPARE
            val time = if (early) "Has tardado $real ${if (real == 1) "minuto" else "minutos"}, y la sesión es de unos ${course.dailyMinutes}. " else ""
            fun item(t: SessionTask) = CurriculumData.item(t.itemId!!)
            // Un repaso que hoy ha costado
            for (t in tasks.filter { it.must && it.done }) {
                if (t.rough) return Advice(time + if (early) "«${t.title}» hoy ha costado un poco más, y es normal. Si te apetece, tócala un rato más, sin prisa; la volvemos a tocar en unos días."
                    else "«${t.title}» hoy ha costado un poco más, y es normal: la volvemos a tocar en unos días.", (item(t) to t.pieceId!!).takeIf { early }, t.title)
            }
            // En una unidad de repaso basta con haberlo tocado, pero se dice qué ha fallado
            tasks.firstOrNull { it.once && it.rough }?.let { t -> return Advice(time + if (early) "«${t.title}» hoy ha costado un poco más, y es normal. Si te apetece, tócala un rato más, sin prisa; la volvemos a tocar otro día."
                else "«${t.title}» hoy ha costado un poco más, y es normal: la volvemos a tocar otro día.", (item(t) to t.pieceId!!).takeIf { early }, t.title) }
            // Lo nuevo que ha salido justo: por poca nota o tras varios intentos. De una canción por escalones cuenta el último paso
            val passed = tasks.filter { !it.extra && it.done && it.itemId != null && it.pieceId != null }.groupBy { if (it.once) it.pieceId else it.itemId }.map { (_, l) -> l.last() }
                .filter { item(it).kind !in setOf(ItemKind.OIDO, ItemKind.PRIMERA_VISTA, ItemKind.TU_CANCION) }
            val tight = passed.mapNotNull { t ->
                val tries = today.filter { it.pieceId == t.pieceId }.sortedBy { it.timestamp }
                val at = tries.indexOfFirst { it.superado }
                if (at < 0) return@mapNotNull null
                // Si después la ha vuelto a tocar bien, ya no está justa
                val best = tries.filter { it.superado }.maxOf { it.nota }
                if (best < TIGHT || at + 1 >= TRIES && tries.count { it.superado } == 1) Triple(t, best, at + 1) else null
            }.minByOrNull { it.second }
            if (tight != null) {
                val (t, nota, n) = tight
                val title = t.title.removeSuffix(" · a tempo (100 %)")
                val why = "un ${String.format(java.util.Locale.forLanguageTag("es-ES"), "%.1f", nota)}" + if (n > 1) ", al intento $n" else ""
                return Advice(time + if (early) "«$title» ha salido justo ($why): repítela un par de veces, despacio, antes de seguir."
                    else "«$title» ha salido justo ($why). Si te quedan ganas, repítela un par de veces, despacio; si no, déjalo aquí.",
                    item(t) to t.pieceId!!, title)
            }
            return Advice(time + if (early) "Ha salido bien: si tienes ganas, avanza. No hace falta que repases lo de otros días, vuelve solo cuando toca."
                else "Puedes dejarlo aquí y mañana sigues por donde ibas.")
        }

        private const val TIGHT = 8.0
        private const val TRIES = 3
    }
}
