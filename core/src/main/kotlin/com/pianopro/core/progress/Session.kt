package com.pianopro.core.progress

import com.pianopro.core.curriculum.CurriculumData
import com.pianopro.core.curriculum.Item
import com.pianopro.core.curriculum.ItemKind
import com.pianopro.core.curriculum.LessonAction
import com.pianopro.core.curriculum.PieceSource
import com.pianopro.core.curriculum.StudyUnit
import com.pianopro.core.curriculum.UnitCourse
import com.pianopro.core.curriculum.UnitCourses
import com.pianopro.core.technique.TechniqueType

enum class SessionKind(val label: String) {
    CLASE("Clase"),
    CALENTAMIENTO("Calentamiento"),
    RUTINA("Rutina de técnica"),
    REPASO("Repaso"),
    NUEVO("Trabajo nuevo"),
    OIDO("Oído y ritmo"),
    LECTURA("Lectura"),
    IMPROVISAR("Improvisación"),
    A_MEDIDA("Estudio a tu medida"),
    TU_CANCION("Tu canción, si te apetece"),
    PRIMERA_VISTA("Leer algo nuevo, si te apetece"),
    APLAZADO("Pendiente"),
}

/**
 * Una tarea de la sesión de hoy. [itemId]/[pieceId] dicen qué abrir; si son null, se abre la unidad [stepId].
 * [label] es el tipo que se enseña («Técnica», «Lectura», «Clase»…); [where] dice dónde está («Lección 1.1, ejercicio 3»).
 * [extra] = repaso de lo ya superado, que va aparte y no bloquea nada.
 */
data class SessionTask(
    val kind: SessionKind,
    val title: String,
    val detail: String,
    val minutes: Int,
    val stepId: String,
    val itemId: String? = null,
    val pieceId: String? = null,
    val done: Boolean = false,
    val label: String = kind.label,
    val where: String = "",
    val extra: Boolean = false,
    /** Repaso obligatorio: la sesión empieza por él y no se da por hecha sin él (no cierra ningún ejercicio del curso). */
    val must: Boolean = false,
    /** Repaso hecho hoy que ha costado: cuenta como hecho igual, y vuelve en unos días. */
    val rough: Boolean = false,
    /** Obra con un tramo aprendido hoy: por hoy ya está, y se sigue por lo siguiente. */
    val resting: Boolean = false,
    /** De una unidad de repaso: basta con evaluarla una vez, salga como salga. */
    val once: Boolean = false,
)

/** Día [day] de unos [of] en una unidad ([of] = null si aún no se puede calcular); [finished] = la ha terminado hoy. */
data class UnitDays(val unit: com.pianopro.core.curriculum.Step, val day: Int, val of: Int?, val finished: Boolean = false) {
    /** «Unidad 1.4 · día 2 de unos 4». */
    val label get() = Lessons.label(unit).replaceFirstChar { it.uppercase() } + if (finished) " · completada hoy" else " · día $day" + when {
        of == null -> ""
        UnitCourses.isReview(unit) -> " de $of"
        of > day -> " de unos $of"
        day > 1 -> ", quizá el último"
        else -> ", quizá te baste con hoy"
    }
}

/** El estudio de hoy para lo que más le cuesta al alumno (lo escribe la app; ver TailoredExercises). */
data class DailyStudy(val pieceId: String, val title: String, val why: String)

/**
 * La sesión diaria. Es exactamente el camino que luego se abre: el primer ejercicio sin superar del curso y los que
 * le siguen, en el mismo orden que la lista de la lección y que el botón «Al siguiente» (cada escalón de una canción
 * al 60, 80 y 100 % es una tarea), hasta llenar los minutos del día. Un ejercicio por escalones entra siempre entero:
 * los minutos nunca lo cortan entre un paso y el siguiente. Delante de cada lección nueva va su clase.
 * Lo superado hoy se queda en la lista marcado como hecho, para que la lista no cambie a mitad de la sesión.
 * Aparte, y sin formar parte del camino, una técnica de la rutina diaria y el repaso de obras ya superadas para que maduren
 * (ver Retention): es corto y obligatorio, y la sesión empieza por él.
 * Lo aplazado (ver Postpone.kt) sale del camino. Si es porque no sale, vuelve al final de su unidad, que no se pasa sin superarlo; y,
 * sea por lo que sea, a los pocos días se propone aparte.
 */
object SessionPlanner {
    /** Obras que se comprueban en frío cada día: dos; tres en los cursos de una hora o más (se aprenden más a la semana) o si se van acumulando. */
    private fun reviewsToday(course: UnitCourse, due: List<Settled>) = due.take(if (course.dailyMinutes >= 60 || due.size >= 5) 3 else 2)
        // Se empieza por lo que sale mejor
        .sortedBy { it.rough }
    private const val DAY = 24L * 3600 * 1000
    private const val LONG = "Es larga y te llevará varios días: hoy trabaja solo un trozo. "
    private const val START = "Hoy puede que no te dé tiempo a terminarla: empiézala y mañana sigues. "
    /** Pasarse de los minutos del día en esto o menos no merece partir una obra en dos días. */
    private const val SPILL = 5
    /**
     * La tarea por la que sigue el alumno (null si no queda nada): el repaso obligatorio y luego el camino. Si hoy ya ha empezado
     * lo nuevo, no se le corta a medias (por ejemplo, entre el 60 y el 80 %): el repaso queda para el final.
     * [at] = ejercicio que tiene o tenía abierto hoy: si es de lo que toca y sigue sin hacer, se sigue por él.
     */
    fun current(tasks: List<SessionTask>, at: String? = null): SessionTask? {
        val review = tasks.firstOrNull { it.must && !it.done }
        val path = tasks.filter { !it.extra }
        val next = path.firstOrNull { !it.done && !it.resting }
        if (at != null) (next?.takeIf { it.itemId == at } ?: tasks.firstOrNull { it.must && !it.done && it.itemId == at })?.let { return it }
        return if (path.any { (it.done || it.resting) && it.itemId != null }) next ?: review else review ?: next
    }

    /**
     * Minutos de una tarea: los que pide su partitura al ritmo del alumno, menos los que ya le dedicó otros días. Si hay que elegir entre
     * varias piezas, la media de las propuestas. Sin partitura a mano, los de siempre.
     */
    private fun minutesOf(item: Item, pieces: List<String>, stage: Boolean, times: SessionTimes): Int {
        val known = pieces.mapNotNull { id -> times.pieces[id]?.let { it.total * times.pace - (times.spent[id] ?: 0.0) } }
        if (known.isEmpty()) return usualMinutes(item, stage)
        val n = if (pieces.size == 1) 1 else item.required
        return maxOf(if (pieces.size == 1 && (times.spent[pieces[0]] ?: 0.0) > 0) MIN_LEFT else 1, Math.round(known.average() * n).toInt())
    }

    /** A una obra ya empezada se le reservan siempre unos minutos, aunque lleve más tiempo del previsto. */
    private const val MIN_LEFT = 5

    private fun usualMinutes(item: Item, stage: Boolean): Int = when (item.kind) {
        ItemKind.TECNICA, ItemKind.ACORDES -> 4
        ItemKind.OIDO -> 4
        ItemKind.LECTURA -> 5
        ItemKind.PRIMERA_VISTA -> 3
        ItemKind.TU_CANCION -> 10
        ItemKind.EXAMEN -> 15
        else -> if (stage) 8 else 10
    }

    private fun detailOf(item: Item, stage: Boolean): String = when (item.kind) {
        ItemKind.TECNICA, ItemKind.ACORDES -> "Despacio y sin tensión, hasta que te salga limpio. Cuando te salga, evalúalo."
        ItemKind.OIDO -> item.note ?: "Escucha y responde."
        ItemKind.LECTURA -> "Antes de tocar, nombra las notas del primer compás de cada mano y busca lo que se repite. Despacio y sin pararte."
        ItemKind.PRIMERA_VISTA -> "Mírala el tiempo que quieras y tócala despacio, sin pararte. No lleva nota."
        ItemKind.TU_CANCION -> "Lo de la unidad, en una canción tuya o en una de la app, con los acordes que ya conoces."
        ItemKind.EXAMEN -> "Elige las obras y tócalas como en la prueba: de principio a fin y sin pararte."
        else -> when {
            stage -> "Paso a paso: primero al 60 %, luego al 80 % y por fin a tempo. Ensaya con el ensayo guiado y evalúa cuando te salga."
            item.options.size > 1 -> "Escucha las propuestas, elige y supera ${item.required}. Ensaya con el ensayo guiado y evalúa cuando te salga."
            else -> "Ensáyala con el ensayo guiado y, cuando te salga, evalúala. Si te atascas en unos compases, trabaja solo esos."
        }
    }

    fun plan(user: UserProfile, course: UnitCourse, now: Long, startOfDay: Long, classSeen: Set<String> = emptySet(), study: DailyStudy? = null,
             times: SessionTimes = SessionTimes()): List<SessionTask> {
        val day = Math.floorDiv(startOfDay + java.util.TimeZone.getDefault().getOffset(startOfDay), DAY)
        val locks = Locks(user, day)
        val today = user.history.filter { it.timestamp >= startOfDay }
        // Nuevo de hoy es lo superado hoy por primera vez: repasar una obra ya superada no la vuelve a poner en el camino
        val morning = morning(user, startOfDay)
        val before = Locks(morning)
        val passedToday = today.filter { it.superado }.map { it.pieceId }.toSet() - morning.passedPieceIds()
        val extras = extras(user, course, now, startOfDay, study, times)
        val budget = budget(course, extras)
        val out = mutableListOf<SessionTask>()
        var used = 0
        var closed = false
        // Los minutos cuentan también lo ya hecho hoy: cuando lo hecho llena el día, la sesión de hoy está terminada
        fun full() = out.isNotEmpty() && used >= budget
        fun add(t: SessionTask) { out += t; used += t.minutes }

        // Cuando ya no queda más curso, lo aplazado es lo que queda
        val onlyWaiting = course.units.all { locks.passable(it.step) }
        for (u in course.units) {
            val review = if (u.isReview) Reviews.of(user, u.id)!!.today(startOfDay)?.takeIf { it.started || !locks.passable(u.step) } else null
            if (closed || full() && review?.started != true) break
            if (u.isReview) {
                if (review == null) continue
                // El repaso empieza un día limpio, no a continuación de lo que se acaba de aprender (salvo que se empiece a mano)
                if (review.started || out.isEmpty()) reviewTasks(u, review, startOfDay, times, course).forEach(::add)
                closed = true
                continue
            }
            val lesson = Lessons.label(u.step).replaceFirstChar { it.uppercase() }
            val tasks = unitTasks(u, user, locks, before, passedToday, times, onlyWaiting, startOfDay)
            if (tasks.isEmpty()) continue
            // La clase, delante de una lección que no se ha empezado antes de hoy
            val startedBefore = user.history.any { it.itemId.startsWith(u.id + "-") && it.timestamp < startOfDay }
            if (!startedBefore && !full()) add(SessionTask(SessionKind.CLASE, if (u.step.title.startsWith("Clase")) u.step.title else "Clase: ${u.step.title}",
                "Lee la clase antes de tocar: qué vas a aprender y cómo estudiarlo.", CLASS_MINUTES, u.id,
                done = u.id in classSeen || today.any { it.itemId.startsWith(u.id + "-") }, where = "$lesson, clase"))
            var share = 1.0
            for (t in tasks) {
                // El día lleno corta entre ejercicios, nunca entre los pasos (60, 80 y 100 %) de un mismo ejercicio; por eso
                // uno por escalones solo se empieza si cabe al menos la mitad (o si es lo primero del día)
                if (!t.done && out.lastOrNull()?.itemId != t.itemId) {
                    val whole = tasks.filter { it.itemId == t.itemId }.sumOf { it.minutes }
                    val tooLong = whole > t.minutes && out.any { it.itemId != null && !it.resting } && used + whole / 2 > budget
                    if (full() || tooLong) { closed = true; break }
                }
                // Una obra que no cabe en un día se reparte en varios: hoy se le da lo que queda, entre todos sus pasos
                val steps = tasks.filter { it.itemId == t.itemId }
                val whole = steps.sumOf { it.minutes }
                val left = maxOf(MIN_LEFT, budget - used)
                if (steps.first() == t && whole > (if (steps.size == 1) left + SPILL else budget)) share = left.toDouble() / whole
                else if (steps.first() == t) share = 1.0
                add(if (share < 1) t.copy(minutes = maxOf(1, (t.minutes * share).toInt()), detail = (if (steps.first() != t) "" else if (whole > budget) LONG else START) + t.detail) else t)
            }
            // Con una obra reposando, la unidad no está terminada: la siguiente sigue cerrada
            if (tasks.any { it.resting }) closed = true
        }
        val inPath = out.filter { it.once }.map { it.pieceId }.toSet()
        return out + extras.filter { it.done || !it.must || it.pieceId !in inPath } + postponed(user, course, locks, startOfDay, times).filter { p -> out.none { it.itemId == p.itemId } }
    }

    /** Lo que toca hoy de una unidad de repaso, entero: es corto, y los minutos no lo cortan. */
    private fun reviewTasks(u: StudyUnit, day: ReviewDayView, startOfDay: Long, times: SessionTimes, course: UnitCourse): List<SessionTask> =
        day.lines.filter { it.doneAt == null || it.doneAt >= startOfDay }.map { l ->
            val from = CurriculumData.allSteps.first { s -> s.items.any { it.id == l.item.id } }
            SessionTask(if (l.pick.fresh) SessionKind.NUEVO else SessionKind.REPASO, l.title, when {
                l.pick.fresh -> "No la has tocado nunca, y todo lo que lleva ya lo sabes. Ensáyala solo este rato y evalúala una vez, salga como salga."
                l.item.kind == ItemKind.OIDO -> "Ya lo superaste. Escucha y responde, a ver si sigue saliendo."
                else -> "Ya la superaste. Vuelve a tocarla entera; si te apetece, repítela."
            }, if (l.pick.fresh) minOf(minutesOf(l.item, listOf(l.piece.id), false, times), maxOf(5, course.dailyMinutes / 4)) else reviewMinutes(l, times), u.id, l.item.id, l.piece.id, done = l.done,
                label = if (l.pick.fresh) "Algo nuevo" else l.item.kind.etiqueta, where = "Repaso, de ${Lessons.article(from)} ${Lessons.label(from)}".replace("de el ", "del "),
                rough = l.held == false, once = true)
        }

    private fun reviewMinutes(l: ReviewLine, times: SessionTimes): Int =
        if (l.item.kind == ItemKind.OIDO) 4 else times.pieces[l.piece.id]?.let { maxOf(2, Math.ceil(it.play + 1).toInt()) } ?: if (l.item.kind in Retention.WORKS) 4 else 3

    /** Lo aplazado en este curso que ya toca volver a probar: opcional, no gasta los minutos del día. */
    private fun postponed(user: UserProfile, course: UnitCourse, locks: Locks, startOfDay: Long, times: SessionTimes): List<SessionTask> =
        course.units.flatMap { u -> locks.waitingIn(u.step).map { u to it } }.mapNotNull { (u, its) ->
            val p = locks.waiting(its)!!
            val last = maxOf(p.at, user.history.filter { it.itemId == p.itemId }.maxOfOrNull { it.timestamp } ?: 0L)
            if (last >= startOfDay - (Postponing.BACK_DAYS - 1) * DAY) return@mapNotNull null
            val item = its.item
            val piece = if (Lessons.sequential(item)) item.options.firstOrNull { it.id !in its.passedPieces } else item.options.singleOrNull()
            SessionTask(SessionKind.APLAZADO, piece?.title ?: item.title, "Lo aplazaste («${p.label}»). Prueba otra vez: cuando lo superes dejará de estar pendiente.",
                minutesOf(item, piece?.let { listOf(it.id) } ?: item.options.map { it.id }, Lessons.sequential(item), times), u.id, item.id, piece?.id,
                where = "${Lessons.label(u.step).replaceFirstChar { it.uppercase() }}, ejercicio ${Lessons.exerciseNumber(u.step, item)}", extra = true)
        }

    /** Minutos de lo que hay que hacer hoy: los repasos y lo nuevo. */
    fun minutes(tasks: List<SessionTask>): Int = tasks.filter { !it.extra || it.must }.sumOf { it.minutes }

    /** Minutos de lo que se puede hacer además, sin que haga falta. */
    fun optionalMinutes(tasks: List<SessionTask>): Int = tasks.filter { it.extra && !it.must }.sumOf { it.minutes }

    /** Minutos del día para lo nuevo, quitado lo de aparte. */
    private fun budget(course: UnitCourse, extras: List<SessionTask>) = maxOf(course.dailyMinutes - extras.filter { it.kind != SessionKind.TU_CANCION && it.kind != SessionKind.PRIMERA_VISTA }.sumOf { it.minutes }, (course.dailyMinutes + 1) / 2)

    /** Lo que queda de una unidad (y lo superado hoy), en orden: cada paso de un ejercicio por escalones es una tarea. */
    private fun unitTasks(u: StudyUnit, user: UserProfile, locks: Locks, before: Locks, passedToday: Set<String>, times: SessionTimes,
                          onlyWaiting: Boolean = false, startOfDay: Long = Long.MAX_VALUE): List<SessionTask> {
        val lesson = Lessons.label(u.step).replaceFirstChar { it.uppercase() }
        val tasks = mutableListOf<SessionTask>()
        val was = before.state(u.step).items.filter { it.done }.map { it.item.id }.toSet()
        // Lo aplazado porque no sale, al final de la unidad: hay que superarlo para pasar a la siguiente. Lo demás no estorba
        val (waiting, open) = locks.state(u.step).items.partition { locks.waiting(it) != null }
        for (its in open + waiting.filter { onlyWaiting || locks.waiting(it)!!.blocksLesson }) {
            val item = its.item
            // Lo que la prueba de nivel ha dado por sabido no se pide, tampoco los escalones de una canción
            if (!Lessons.counts(item) || its.convalidated) continue
            val where = "$lesson, ejercicio ${Lessons.exerciseNumber(u.step, item)}"
            if (locks.resting(its)) {
                // Hoy ya se ha aprendido un tramo: de los minutos del día gasta lo que se ha tardado, y lo que sobra es para lo siguiente
                val ids = item.options.map { it.id }.toSet()
                val passed = item.options.filter { it.id in its.passedPieces && it.id in passedToday }
                if (Lessons.sequential(item)) for (p in passed) tasks += SessionTask(SessionKind.NUEVO, p.title, detailOf(item, true), minutesOf(item, listOf(p.id), true, times),
                    u.id, item.id, p.id, done = true, label = item.kind.etiqueta, where = where)
                val p = (if (Lessons.sequential(item)) item.options.firstOrNull { it.id !in its.passedPieces } else item.options.singleOrNull()
                    ?: user.choices[item.id].orEmpty().firstNotNullOfOrNull { c -> item.options.firstOrNull { it.id == c && c !in its.passedPieces } })
                val real = user.practice.filter { it.start >= startOfDay && it.pieceId in ids }.sumOf { it.seconds } / 60
                tasks += SessionTask(SessionKind.NUEVO, p?.title ?: item.title, "Hoy ya has aprendido un tramo. Déjalo reposar y sigue con lo siguiente; si te apetece, también puedes continuar con ella.",
                    maxOf(1, real - passed.sumOf { minutesOf(item, listOf(it.id), true, times) }), u.id, item.id, p?.id, label = item.kind.etiqueta, where = where, resting = true)
                continue
            }
            if (Lessons.sequential(item)) {
                for (p in item.options) {
                    val passed = p.id in its.passedPieces
                    if (passed && p.id !in passedToday) continue
                    tasks += SessionTask(SessionKind.NUEVO, p.title, detailOf(item, true), minutesOf(item, listOf(p.id), true, times), u.id, item.id, p.id,
                        done = passed, label = item.kind.etiqueta, where = where)
                }
            } else {
                if (its.done && item.id in was) continue
                val chosen = user.choices[item.id].orEmpty().firstOrNull { c -> c !in its.passedPieces && item.options.any { it.id == c } }
                val pid = item.options.singleOrNull()?.id ?: chosen
                val title = if (item.options.size > 1 && pid != null) item.options.first { it.id == pid }.title else item.title
                tasks += SessionTask(SessionKind.NUEVO, title, detailOf(item, false),
                    minutesOf(item, pid?.let { listOf(it) } ?: item.options.map { it.id }, false, times), u.id, item.id, pid,
                    done = its.done, label = item.kind.etiqueta, where = where)
            }
        }
        return tasks
    }

    /**
     * Por qué día va el alumno en la unidad con la que ha empezado hoy y cuántos se calculan en total. Se mira con lo que había al empezar
     * el día, para que no cambie mientras estudia. null = curso terminado.
     */
    fun unitDays(user: UserProfile, course: UnitCourse, now: Long, startOfDay: Long, study: DailyStudy? = null, times: SessionTimes = SessionTimes()): UnitDays? {
        val morning = morning(user, startOfDay)
        val unit = ProgressCalculator(morning).currentUnit(course) ?: return null
        Reviews.of(user, unit.id)?.let { r ->
            val now = r.today(startOfDay)?.n ?: r.completed
            return UnitDays(unit.step, now, maxOf(now, r.needed), Locks(user).passable(unit.step))
        }
        val ids = unit.step.items.flatMap { it.options }.map { it.id }.toSet()
        fun day(t: Long) = Math.floorDiv(t - startOfDay, DAY)
        // Días en que la trabajó: con alguna evaluación suya, leyendo su clase o ensayando algo que aún no tenía superado
        val firstPass = morning.history.filter { it.superado && it.pieceId in ids }.groupBy { it.pieceId }.mapValues { (_, l) -> l.minOf { it.timestamp } }
        val before = morning.history.filter { it.itemId.startsWith(unit.id + "-") }.map { day(it.timestamp) } +
            user.practice.filter { it.start < startOfDay && it.seconds >= 60 && (it.pieceId == unit.id || it.pieceId in ids && it.start < (firstPass[it.pieceId] ?: Long.MAX_VALUE)) }.map { day(it.start) }
        val worked = before.distinct().size
        val left = Locks(morning).let { unitTasks(unit, morning, it, it, emptySet(), times) }
        // Sin la partitura de alguna obra (aún no se ha descargado) no se sabe cuánto queda: mejor no dar un número
        val blind = left.any { t -> val i = unit.step.items.first { it.id == t.itemId }
            i.kind != ItemKind.OIDO && i.kind != ItemKind.TU_CANCION && i.options.none { it.id in times.pieces } }
        val perDay = budget(course, extras(user, course, now, startOfDay, study, times))
        val minutes = left.sumOf { it.minutes } + if (before.isEmpty()) CLASS_MINUTES else 0
        // Mientras una obra reposa se avanza en otra: manda la que más días pide, no la suma
        val rests = left.maxOfOrNull { t -> (if (t.pieceId != null) listOf(t.pieceId) else unit.step.items.first { it.id == t.itemId }.options.map { it.id })
            .minOf { times.tramoDays[it] ?: 0 } } ?: 0
        return UnitDays(unit.step, worked + 1, if (blind) null else worked + maxOf(1, rests, Math.ceil(minutes.toDouble() / perDay).toInt()),
            Locks(user).passable(unit.step))
    }

    /** El alumno tal como estaba al empezar el día. */
    internal fun morning(user: UserProfile, startOfDay: Long) = user.copy(history = user.history.filter { it.timestamp < startOfDay },
        postponed = user.postponed.filter { it.at < startOfDay }, resting = emptyMap())

    private const val CLASS_MINUTES = 5

    /** Lo de aparte: una técnica de la rutina diaria y las obras que toca comprobar, todo ya superado. */
    private fun extras(user: UserProfile, course: UnitCourse, now: Long, startOfDay: Long, study: DailyStudy?, times: SessionTimes): List<SessionTask> {
        // Con lo superado al empezar el día: si no, al terminar la unidad cambiaría a mitad de la sesión
        val morning = morning(user, startOfDay)
        val calc = ProgressCalculator(morning)
        val out = mutableListOf<SessionTask>()
        val unit = calc.currentUnit(course)
        val unitIdx = if (unit == null) course.units.size else course.units.indexOf(unit)
        val day = (now / DAY).toInt()

        // Rutina: una técnica ya superada de lo estudiado (escalas primero, lo más relacionado con la lección actual), rotando cada día
        if (unit != null && !unit.isReview) {
            val warmKinds = setOf(ItemKind.ACORDES, ItemKind.TECNICA)
            val passedIds = morning.passedPieceIds()
            fun spec(i: Item) = (i.options.single().source as? PieceSource.Tecnica)?.spec
            val pool = course.units.take(unitIdx + 1).flatMap { u -> u.step.items.filter { it.kind in warmKinds && !it.optional && it.options.size == 1 }.map { u to it } }
                .filter { (_, it) -> it.options.single().id in passedIds && spec(it) != null }
            if (pool.isNotEmpty()) {
                val unitSpecs = unit.step.items.filter { it.kind in warmKinds && it.options.size == 1 }.mapNotNull { spec(it) }
                val keys = unitSpecs.map { it.key }.toSet()
                val types = unitSpecs.map { it.type }.toSet()
                fun score(i: Item): Int {
                    val sp = spec(i) ?: return 0
                    return (if (sp.key in keys) 2 else 0) + (if (sp.type in types) 2 else 0) + (if (sp.type == TechniqueType.ESCALA) 1 else 0)
                }
                val ranked = pool.sortedWith(compareByDescending<Pair<StudyUnit, Item>> { score(it.second) }.thenByDescending { course.units.indexOf(it.first) })
                val scales = ranked.filter { spec(it.second)?.type == TechniqueType.ESCALA }
                val pick = if (scales.isNotEmpty()) scales.filter { score(it.second) == score(scales[0].second) }.let { it[day.mod(it.size)] }
                    else ranked.take(4).let { it[day.mod(it.size)] }
                val (u, it) = pick
                out += SessionTask(SessionKind.RUTINA, it.title,
                    "Rutina diaria de técnica: ya la superaste, pero como las escalas de un pianista no se deja nunca. Tócala bien, sin prisa.",
                    3, u.id, it.id, it.options.single().id, done = user.history.any { r -> r.pieceId == it.options.single().id && r.timestamp >= startOfDay },
                    where = Lessons.label(u.step).replaceFirstChar { c -> c.uppercase() }, extra = true)
            }
        }

        // Maduración: obras superadas otro día que hoy toca volver a tocar (ver Retention)
        // En una unidad de repaso ya entran en la lista de cada día
        if (unit?.isReview != true) for (r in reviewsToday(course, Retention.dueToday(user, course, startOfDay))) {
            val step = UnitCourses.unit(r.unitId)!!.step
            val c = UnitCourses.courseOfStep(r.unitId)!!
            out += SessionTask(SessionKind.REPASO, r.piece.title.removeSuffix(" · a tempo (100 %)"), when {
                r.struggling && r.play.id != r.piece.id -> "Hoy, más despacio: al 80 % y sin prisa. Otro día vuelves a su tempo."
                r.struggling -> "Esta va poco a poco. Si te apetece, ensaya antes un trozo; después tócala entera, a la velocidad que te resulte cómoda."
                r.rough > 0 -> "Vuelve a tocarla entera, con calma. Puedes repetirla las veces que quieras."
                r.level == 0 -> "La aprendiste hace poco. Tócala entera para que no se te olvide; puedes repetirla las veces que quieras."
                r.level < Retention.SETTLED -> "Ya lleva ${r.level} ${if (r.level == 1) "día bueno" else "días buenos"}. Con ${Retention.SETTLED} queda asentada."
                else -> "Asentada: de vez en cuando se toca para no perderla."
            }, times.pieces[r.piece.id]?.let { maxOf(2, Math.ceil(it.play + 1).toInt()) } ?: maxOf(3, course.dailyMinutes / 12), r.unitId, r.item.id, r.play.id, done = user.history.any { h -> (h.pieceId == r.piece.id || h.pieceId == r.play.id) && h.timestamp >= startOfDay },
                where = (if (c.id != course.id) c.title.substringAfter("· ") + ", " else "") + Lessons.label(step), extra = true, must = true,
                rough = Retention.today(user.history.filter { h -> h.pieceId == r.piece.id || h.pieceId == r.play.id }, startOfDay) == Retention.Today.ROUGH)
        }
        if (study != null && unit != null) out += SessionTask(SessionKind.A_MEDIDA, study.title, study.why, 4, unit.id, null, study.pieceId,
            done = user.history.any { it.pieceId == study.pieceId && it.timestamp >= startOfDay }, extra = true)
        // La lectura a primera vista y «Tu canción» de la última unidad terminada: son opcionales y no gastan los minutos del día
        course.units.take(unitIdx).lastOrNull()?.let { u ->
            calc.stepState(u.step).items.firstOrNull { it.item.kind == ItemKind.PRIMERA_VISTA && !it.done }?.item?.let { sight ->
                out += SessionTask(SessionKind.PRIMERA_VISTA, sight.title, detailOf(sight, false), usualMinutes(sight, false), u.id, sight.id, sight.options.first().id,
                    done = ProgressCalculator(user).itemState(sight, u.step).done, where = Lessons.label(u.step).replaceFirstChar { it.uppercase() }, extra = true)
            }
            val song = calc.stepState(u.step).items.firstOrNull { it.item.kind == ItemKind.TU_CANCION && !it.done }?.item ?: return@let
            out += SessionTask(SessionKind.TU_CANCION, song.title, detailOf(song, false), usualMinutes(song, false), u.id, song.id, song.options.first().id,
                done = ProgressCalculator(user).itemState(song, u.step).done, where = Lessons.label(u.step).replaceFirstChar { it.uppercase() }, extra = true)
        }
        if (unit?.lesson?.action == LessonAction.ACOMPANADOR) out += SessionTask(SessionKind.IMPROVISAR, "Improvisa con el acompañador",
            "Cinco minutos de improvisación libre con la escala de la unidad, sin evaluar.", 5, unit.id, extra = true)
        return out
    }
}
