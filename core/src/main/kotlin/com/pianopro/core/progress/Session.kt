package com.pianopro.core.progress

import com.pianopro.core.curriculum.ItemKind
import com.pianopro.core.curriculum.LessonAction
import com.pianopro.core.curriculum.UnitCourse

enum class SessionKind(val label: String) {
    CLASE("Clase"),
    CALENTAMIENTO("Calentamiento"),
    RUTINA("Rutina de técnica"),
    REPASO("Repaso"),
    NUEVO("Trabajo nuevo"),
    OIDO("Oído y ritmo"),
    LECTURA("Lectura"),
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

            // Calentamiento: primero la técnica nueva de la unidad (hasta superarla) y después la rutina diaria:
            // la técnica de todo lo estudiado hasta ahora (escalas, cinco dedos, acordes…), que no se «termina» nunca y va rotando cada día.
            val warmKinds = setOf(ItemKind.ACORDES, ItemKind.TECNICA)
            val stNow = calc.stepState(unit.step)
            val warmDone = stNow.items.filter { it.done }.map { it.item.id }.toSet()
            val newWarm = unit.step.items.firstOrNull { it.kind in warmKinds && it.id !in warmDone && !it.optional }
            if (newWarm != null) {
                out += SessionTask(SessionKind.CALENTAMIENTO, newWarm.title, "La técnica nueva de la unidad: despacio y sin tensión, hasta que te salga limpia.", 4, unit.id,
                    newWarm.id, newWarm.options.singleOrNull()?.id, done = today.any { it.itemId == newWarm.id })
            }
            val pool = course.units.take(unitIdx + 1).flatMap { u -> u.step.items.filter { it.kind in warmKinds && !it.optional && it.options.size == 1 }.map { u to it } }
                .filter { it.second.id != newWarm?.id }
                .filter { (u, it) -> u.id != unit.id || it.id in warmDone }
            if (pool.isNotEmpty()) {
                // Lo más relacionado con la unidad primero: la misma tonalidad, el mismo tipo de ejercicio y, si ya las conoces, una escala
                val day = (now / DAY).toInt()
                val n = if (newWarm != null) 1 else 2
                fun spec(i: com.pianopro.core.curriculum.Item) = (i.options.single().source as? com.pianopro.core.curriculum.PieceSource.Tecnica)?.spec
                val unitSpecs = unit.step.items.filter { it.kind in warmKinds && it.options.size == 1 }.mapNotNull { spec(it) }
                val keys = unitSpecs.map { it.key }.toSet()
                val types = unitSpecs.map { it.type }.toSet()
                fun score(i: com.pianopro.core.curriculum.Item): Int {
                    val sp = spec(i) ?: return 0
                    return (if (sp.key in keys) 2 else 0) + (if (sp.type in types) 2 else 0) + (if (sp.type == com.pianopro.core.technique.TechniqueType.ESCALA) 1 else 0)
                }
                val ranked = pool.sortedWith(compareByDescending<Pair<com.pianopro.core.curriculum.StudyUnit, com.pianopro.core.curriculum.Item>> { score(it.second) }
                    .thenByDescending { course.units.indexOf(it.first) })
                val picks = mutableListOf<Pair<com.pianopro.core.curriculum.StudyUnit, com.pianopro.core.curriculum.Item>>()
                // 1) una escala siempre que haya alguna (rota entre las más relacionadas con la unidad)
                val scales = ranked.filter { spec(it.second)?.type == com.pianopro.core.technique.TechniqueType.ESCALA }
                if (scales.isNotEmpty()) { val top = scales.filter { score(it.second) == score(scales[0].second) }; picks += top[day.mod(top.size)] }
                // 2) el resto, rotando entre lo más relacionado (las cuatro primeras), sin repetir
                val rest = ranked.filter { it !in picks }.take(4)
                var k = 0
                while (picks.size < n && k < rest.size) { picks += rest[(day + k).mod(rest.size)]; k++ }
                for ((u, it) in picks) out += SessionTask(SessionKind.RUTINA, it.title,
                    "Rutina diaria de técnica, escogida según la unidad: ya la superaste, pero como las escalas de un pianista no se deja nunca. Tócala bien, sin prisa.",
                    3, u.id, it.id, it.options.single().id, done = today.any { r -> r.pieceId == it.options.single().id && r.timestamp >= startOfDay })
            }
        }

        // Repaso espaciado: de lo ya superado en el curso (fuera de la unidad actual), lo que más tiempo lleva esperando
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
            // Lectura: unos minutos cada día con la siguiente lectura de la unidad
            val reading = st.items.firstOrNull { !it.done && !it.item.optional && it.item.kind == ItemKind.LECTURA }
            if (reading != null) {
                val stagedR = reading.item.required > 1 && reading.item.required == reading.item.options.size
                val rp = reading.item.options.singleOrNull()?.id ?: if (stagedR) reading.item.options.firstOrNull { it.id !in reading.passedPieces }?.id else null
                out += SessionTask(SessionKind.LECTURA, rp?.let { id -> reading.item.options.first { it.id == id }.title } ?: reading.item.title,
                    "Antes de tocar, nombra las notas del primer compás de cada mano y busca lo que se repite. Despacio y sin pararte.", 5, unit.id,
                    reading.item.id, rp, done = today.any { it.itemId == reading.item.id })
            }
            val skip = setOf(ItemKind.ACORDES, ItemKind.TECNICA, ItemKind.OIDO, ItemKind.LECTURA)
            val next = st.items.firstOrNull { !it.done && !it.item.optional && it.item.kind !in skip }
                ?: st.items.firstOrNull { !it.done && !it.item.optional && it.item.kind != ItemKind.OIDO && it.item.kind != ItemKind.LECTURA }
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
