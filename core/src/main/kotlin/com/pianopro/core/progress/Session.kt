package com.pianopro.core.progress

import com.pianopro.core.curriculum.ItemKind
import com.pianopro.core.curriculum.LessonAction
import com.pianopro.core.curriculum.UnitCourse

enum class SessionKind(val label: String) {
    CLASE("Clase"),
    CALENTAMIENTO("Calentamiento"),
    REPASO("Repaso"),
    NUEVO("Trabajo nuevo"),
    OIDO("Oído y ritmo"),
    IMPROVISAR("Improvisación"),
}

/** Una tarea de la sesión de hoy. [itemId]/[pieceId] dicen qué abrir; si son null, se abre la unidad [stepId]. */
data class SessionTask(
    val kind: SessionKind,
    val title: String,
    val detail: String,
    val minutes: Int,
    val stepId: String,
    val itemId: String? = null,
    val pieceId: String? = null,
    val done: Boolean = false,
)

/**
 * La sesión diaria, como la mandaría un profesor: clase si la unidad es nueva, calentamiento con el ejercicio de la unidad,
 * una pieza antigua de repaso (repetición espaciada: cada vez que la superas, el siguiente repaso se aleja: 1, 2, 4, 7, 14, 30 y 60 días)
 * y el trabajo nuevo de la unidad. Alternar tareas cuesta más en el momento, pero se retiene mejor que repetir una sola cosa.
 */
object SessionPlanner {
    private val INTERVAL_DAYS = intArrayOf(1, 2, 4, 7, 14, 30, 60)
    private const val DAY = 24L * 3600 * 1000

    fun plan(user: UserProfile, course: UnitCourse, now: Long, startOfDay: Long): List<SessionTask> {
        val calc = ProgressCalculator(user)
        val today = user.history.filter { it.timestamp >= startOfDay }
        val out = mutableListOf<SessionTask>()
        val unit = calc.currentUnit(course)
        val unitIdx = if (unit == null) course.units.size else course.units.indexOf(unit)

        if (unit != null) {
            val started = user.history.any { it.itemId.startsWith(unit.id + "-") }
            out += SessionTask(SessionKind.CLASE, "Clase: ${unit.step.title}",
                if (started) "Vuelve a leerla si algo no te queda claro." else "Lee la clase antes de tocar: qué vas a aprender y cómo estudiarlo.",
                if (started) 2 else 5, unit.id, done = started && today.any { it.itemId.startsWith(unit.id + "-") })

            // Calentamiento: el ejercicio de la unidad (o el último de las anteriores)
            val warm = unit.step.items.firstOrNull { it.kind == ItemKind.ACORDES || it.kind == ItemKind.TECNICA }
                ?: course.units.take(unitIdx).flatMap { it.step.items }.lastOrNull { it.kind == ItemKind.ACORDES || it.kind == ItemKind.TECNICA }
            if (warm != null) {
                val wStep = course.units.first { u -> u.step.items.any { it.id == warm.id } }
                out += SessionTask(SessionKind.CALENTAMIENTO, warm.title, "Despacio y sin tensión, para despertar las manos.", 4, wStep.id,
                    warm.id, warm.options.singleOrNull()?.id, done = today.any { it.itemId == warm.id })
            }
        }

        // Repaso espaciado: de lo ya superado en el curso (fuera de la unidad actual), lo que más tiempo lleva esperando
        val unitPrefix = unit?.let { it.id + "-" }
        // (solo canciones y ejercicios a tempo: ni los pasos al 60-80 %, ni el oído, ni tus canciones)
        val noReview = course.units.flatMap { u -> u.step.items.filter { it.kind == ItemKind.OIDO || it.kind == ItemKind.TU_CANCION }.map { it.id } }.toSet()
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
            val step = course.units.firstOrNull { u -> u.step.items.any { it.id == r.itemId } }
            if (step != null) out += SessionTask(SessionKind.REPASO, r.pieceTitle,
                "Ya la superaste: tócala de principio a fin, sin pararte, a tempo. Repasar a intervalos crecientes es lo que la fija en la memoria.",
                4, step.id, r.itemId, r.pieceId, done = reviewedToday != null)
        }

        if (unit != null) {
            val st = calc.stepState(unit.step)
            // Oído: unos minutos cada día hasta superarlo
            val ear = st.items.firstOrNull { !it.done && it.item.kind == ItemKind.OIDO }
            if (ear != null) out += SessionTask(SessionKind.OIDO, ear.item.title, ear.item.note ?: "Escucha y responde.", 3, unit.id,
                ear.item.id, ear.item.options.singleOrNull()?.id, done = today.any { it.itemId == ear.item.id })
            val skip = setOf(ItemKind.ACORDES, ItemKind.TECNICA, ItemKind.OIDO)
            val next = st.items.firstOrNull { !it.done && !it.item.optional && it.item.kind !in skip }
                ?: st.items.firstOrNull { !it.done && !it.item.optional && it.item.kind != ItemKind.OIDO }
            if (next != null) {
                val used = out.sumOf { it.minutes }
                // Canción por escalones: el primer paso sin superar (60 %, luego 80 %, luego a tempo)
                val staged = next.item.required > 1 && next.item.required == next.item.options.size
                val pieceId = next.item.options.singleOrNull()?.id ?: if (staged) next.item.options.firstOrNull { it.id !in next.passedPieces }?.id else null
                val detail = when (next.item.kind) {
                    ItemKind.TU_CANCION -> "Abre Diversión, elige una canción tuya y pulsa «Piano moderno»: tócala en el estilo de la unidad."
                    ItemKind.PRIMERA_VISTA -> "Léela un minuto en silencio y evalúala sin ensayar: así se entrena la lectura."
                    else -> if (staged) "Paso a paso: primero al 60 %, luego al 80 % y por fin a tempo. Ensaya con el ensayo guiado y evalúa cuando te salga."
                        else "Ensáyala con el ensayo guiado y, cuando te salga, evalúala. Si te atascas en unos compases, trabaja solo esos."
                }
                out += SessionTask(SessionKind.NUEVO, pieceId?.let { id -> next.item.options.first { it.id == id }.title } ?: next.item.title, detail,
                    maxOf(6, unit.minutes + 5 - used), unit.id, next.item.id, pieceId,
                    done = today.any { it.itemId == next.item.id })
            }
            if (unit.lesson.action == LessonAction.ACOMPANADOR) out += SessionTask(SessionKind.IMPROVISAR, "Improvisa con el acompañador",
                "Cinco minutos de improvisación libre con la escala de la unidad, sin evaluar.", 5, unit.id)
        }
        return out
    }
}
