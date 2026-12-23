package com.pianopro.core.progress

import com.pianopro.core.curriculum.Item
import com.pianopro.core.curriculum.ItemKind
import com.pianopro.core.curriculum.LessonAction
import com.pianopro.core.curriculum.PieceSource
import com.pianopro.core.curriculum.StudyUnit
import com.pianopro.core.curriculum.UnitCourse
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
)

/** El estudio de hoy para lo que más le cuesta al alumno (lo escribe la app; ver TailoredExercises). */
data class DailyStudy(val pieceId: String, val title: String, val why: String)

/**
 * La sesión diaria. Es exactamente el camino que luego se abre: el primer ejercicio sin superar del curso y los que
 * le siguen, en el mismo orden que la lista de la lección y que el botón «Al siguiente» (cada escalón de una canción
 * al 60, 80 y 100 % es una tarea), hasta llenar los minutos del día. Un ejercicio por escalones entra siempre entero:
 * los minutos nunca lo cortan entre un paso y el siguiente. Delante de cada lección nueva va su clase.
 * Lo superado hoy se queda en la lista marcado como hecho, para que la lista no cambie a mitad de la sesión.
 * Aparte, al final, el repaso de lo ya superado (repetición espaciada: 1, 2, 4, 7, 14, 30 y 60 días) y una técnica
 * de la rutina diaria, que no forman parte del camino. La pieza de repaso es corta y obligatoria: la sesión empieza por ella.
 */
object SessionPlanner {
    private val INTERVAL_DAYS = intArrayOf(1, 2, 4, 7, 14, 30, 60)
    private const val DAY = 24L * 3600 * 1000
    private val OBRAS = setOf(ItemKind.CANCION, ItemKind.METODO, ItemKind.ESTUDIO, ItemKind.BARROCA, ItemKind.CLASICA,
        ItemKind.ROMANTICA, ItemKind.MODERNA, ItemKind.ESPANOLA, ItemKind.REPASO)

    /**
     * La tarea por la que sigue el alumno (null si no queda nada): el repaso obligatorio y luego el camino. Si hoy ya ha empezado
     * lo nuevo, no se le corta a medias (por ejemplo, entre el 60 y el 80 %): el repaso queda para el final.
     */
    fun current(tasks: List<SessionTask>): SessionTask? {
        val review = tasks.firstOrNull { it.must && !it.done }
        val path = tasks.filter { !it.extra }
        val next = path.firstOrNull { !it.done }
        return if (path.any { it.done && it.itemId != null }) next ?: review else review ?: next
    }

    private fun minutesOf(item: Item, stage: Boolean): Int = when (item.kind) {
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
        ItemKind.PRIMERA_VISTA -> "Léela un minuto en silencio y evalúala sin ensayar: así se entrena la lectura."
        ItemKind.TU_CANCION -> "Abre Diversión, elige una canción tuya y pulsa «Piano moderno»: tócala en el estilo de la unidad."
        ItemKind.EXAMEN -> "Elige las obras del examen y tócalas como en un examen: de principio a fin y sin pararte."
        else -> when {
            stage -> "Paso a paso: primero al 60 %, luego al 80 % y por fin a tempo. Ensaya con el ensayo guiado y evalúa cuando te salga."
            item.options.size > 1 -> "Escucha las propuestas, elige y supera ${item.required}. Ensaya con el ensayo guiado y evalúa cuando te salga."
            else -> "Ensáyala con el ensayo guiado y, cuando te salga, evalúala. Si te atascas en unos compases, trabaja solo esos."
        }
    }

    fun plan(user: UserProfile, course: UnitCourse, now: Long, startOfDay: Long, classSeen: Set<String> = emptySet(), study: DailyStudy? = null): List<SessionTask> {
        val locks = Locks(user)
        val today = user.history.filter { it.timestamp >= startOfDay }
        val passedToday = today.filter { it.superado }.map { it.pieceId }.toSet()
        val extras = extras(user, course, now, startOfDay, study)
        val budget = maxOf(course.dailyMinutes - extras.sumOf { it.minutes }, (course.dailyMinutes + 1) / 2)
        val out = mutableListOf<SessionTask>()
        var used = 0
        var closed = false
        // Los minutos cuentan también lo ya hecho hoy: cuando lo hecho llena el día, la sesión de hoy está terminada
        fun full() = out.isNotEmpty() && used >= budget
        fun add(t: SessionTask) { out += t; used += t.minutes }

        for (u in course.units) {
            if (closed || full()) break
            val st = locks.state(u.step)
            val lesson = Lessons.label(u.step).replaceFirstChar { it.uppercase() }
            val tasks = mutableListOf<SessionTask>()
            for (its in st.items) {
                val item = its.item
                if (!Lessons.counts(item)) continue
                val where = "$lesson, ejercicio ${Lessons.exerciseNumber(u.step, item)}"
                if (Lessons.sequential(item)) {
                    for (p in item.options) {
                        val passed = p.id in its.passedPieces
                        if (passed && p.id !in passedToday) continue
                        tasks += SessionTask(SessionKind.NUEVO, p.title, detailOf(item, true), minutesOf(item, true), u.id, item.id, p.id,
                            done = passed, label = item.kind.etiqueta, where = where)
                    }
                } else {
                    val doneToday = its.done && (item.options.any { it.id in passedToday } || today.any { it.itemId == item.id && it.superado })
                    if (its.done && !doneToday) continue
                    val chosen = user.choices[item.id].orEmpty().firstOrNull { c -> c !in its.passedPieces && item.options.any { it.id == c } }
                    val pid = item.options.singleOrNull()?.id ?: chosen
                    val title = if (item.options.size > 1 && pid != null) item.options.first { it.id == pid }.title else item.title
                    tasks += SessionTask(SessionKind.NUEVO, title, detailOf(item, false), minutesOf(item, false), u.id, item.id, pid,
                        done = its.done, label = item.kind.etiqueta, where = where)
                }
            }
            if (tasks.isEmpty()) continue
            // La clase, delante de una lección que no se ha empezado antes de hoy
            val startedBefore = user.history.any { it.itemId.startsWith(u.id + "-") && it.timestamp < startOfDay }
            if (!startedBefore && !full()) add(SessionTask(SessionKind.CLASE, if (u.step.title.startsWith("Clase")) u.step.title else "Clase: ${u.step.title}",
                "Lee la clase antes de tocar: qué vas a aprender y cómo estudiarlo.", 5, u.id,
                done = u.id in classSeen || today.any { it.itemId.startsWith(u.id + "-") }, where = "$lesson, clase"))
            for (t in tasks) {
                // El día lleno corta entre ejercicios, nunca entre los pasos (60, 80 y 100 %) de un mismo ejercicio; por eso
                // uno por escalones solo se empieza si cabe al menos la mitad (o si es lo primero del día)
                if (!t.done && out.lastOrNull()?.itemId != t.itemId) {
                    val whole = tasks.filter { it.itemId == t.itemId }.sumOf { it.minutes }
                    val tooLong = whole > t.minutes && out.any { it.itemId != null } && used + whole / 2 > budget
                    if (full() || tooLong) { closed = true; break }
                }
                add(t)
            }
        }
        return out + extras
    }

    /** Lo de aparte: una técnica de la rutina diaria y una pieza de repaso, las dos ya superadas. */
    private fun extras(user: UserProfile, course: UnitCourse, now: Long, startOfDay: Long, study: DailyStudy?): List<SessionTask> {
        val calc = ProgressCalculator(user)
        val out = mutableListOf<SessionTask>()
        val unit = calc.currentUnit(course)
        val unitIdx = if (unit == null) course.units.size else course.units.indexOf(unit)
        val day = (now / DAY).toInt()

        // Rutina: una técnica ya superada de lo estudiado (escalas primero, lo más relacionado con la lección actual), rotando cada día
        if (unit != null) {
            val warmKinds = setOf(ItemKind.ACORDES, ItemKind.TECNICA)
            val passedIds = user.history.filter { it.superado }.map { it.pieceId }.toSet()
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

        // Repaso espaciado: de lo ya superado en el curso (fuera de la lección actual), lo que más tiempo lleva esperando
        val unitPrefix = unit?.let { it.id + "-" }
        // (solo canciones y ejercicios a tempo: ni los pasos al 60-80 %, ni el oído, ni tus canciones)
        val noReview = course.units.flatMap { u -> u.step.items.filter { it.kind == ItemKind.OIDO || it.kind == ItemKind.TU_CANCION ||
            it.kind == ItemKind.TECNICA || it.kind == ItemKind.LECTURA || it.kind == ItemKind.PRIMERA_VISTA || it.kind == ItemKind.ACORDES && it.options.firstOrNull()?.id?.startsWith("pop-tec") == true }.map { it.id } }.toSet()
        val passed = user.history.filter { it.superado && it.itemId.startsWith(course.id + "-p") && (unitPrefix == null || !it.itemId.startsWith(unitPrefix)) &&
            it.itemId !in noReview && !com.pianopro.core.curriculum.isSlowStage(it.pieceId) }
        val candidates = passed.groupBy { it.pieceId }.map { (pieceId, recs) ->
            val days = recs.map { it.timestamp / DAY }.distinct().size
            val last = user.history.filter { it.pieceId == pieceId }.maxOf { it.timestamp }
            val due = last + INTERVAL_DAYS[minOf(days - 1, INTERVAL_DAYS.lastIndex)] * DAY
            Triple(recs.maxBy { it.timestamp }, due, last)
        }
        val reviewedToday = candidates.firstOrNull { it.third >= startOfDay }
        val review = reviewedToday ?: candidates.filter { it.second <= now }.minByOrNull { it.second }
        if (review != null) {
            val r = review.first
            val u = course.units.firstOrNull { u -> u.step.items.any { it.id == r.itemId } }
            if (u != null) out += SessionTask(SessionKind.REPASO, r.pieceTitle,
                "Ya la superaste: tócala de principio a fin, sin pararte, a tempo. Repasar a intervalos crecientes es lo que la fija en la memoria.",
                4, u.id, r.itemId, r.pieceId, done = reviewedToday != null, where = Lessons.label(u.step).replaceFirstChar { c -> c.uppercase() }, extra = true, must = true)
        }
        if (study != null && unit != null) out += SessionTask(SessionKind.A_MEDIDA, study.title, study.why, 4, unit.id, null, study.pieceId,
            done = user.history.any { it.pieceId == study.pieceId && it.timestamp >= startOfDay }, extra = true)
        if (unit?.lesson?.action == LessonAction.ACOMPANADOR) out += SessionTask(SessionKind.IMPROVISAR, "Improvisa con el acompañador",
            "Cinco minutos de improvisación libre con la escala de la unidad, sin evaluar.", 5, unit.id, extra = true)
        return out
    }
}
