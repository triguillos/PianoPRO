package com.pianopro.core.curriculum

/**
 * Cursos por unidades didácticas («Piano moderno» y, más adelante, la Escuela).
 * Cada unidad es un [Step] (así el progreso, las pantallas de elección y la evaluación funcionan igual que en el programa)
 * con una [Lesson]: la clase que explica el concepto antes de tocar.
 * Los ids de las unidades son estables ("<curso>-p<NN>", con NN = nivel y unidad) para no perder el progreso al añadir unidades.
 */
data class LessonSection(val title: String, val text: String)

/** Algo de la app que la clase propone abrir. */
enum class LessonAction(val label: String) { ACOMPANADOR("Abrir el acompañador e improvisar") }

data class Lesson(
    /** Lo que sabrás hacer al terminar la unidad. */
    val goals: List<String>,
    val sections: List<LessonSection>,
    /** Cómo estudiar la unidad (orden, tempo, en qué fijarse). */
    val practice: String,
    /** Tarea para ir más allá (no se evalúa). */
    val creative: String? = null,
    val action: LessonAction? = null,
)

data class StudyUnit(val step: Step, val lesson: Lesson, val minutes: Int = 15) {
    val id get() = step.id
}

data class UnitLevel(val number: Int, val title: String, val goal: String, val weeks: String, val units: List<StudyUnit>)

data class UnitCourse(
    val id: String,
    val title: String,
    val subtitle: String,
    val description: String,
    val forWhom: String,
    val sources: String,
    /** Minutos al día que pide el curso. */
    val dailyMinutes: Int,
    val levels: List<UnitLevel>,
) {
    val units: List<StudyUnit> get() = levels.flatMap { it.units }
    fun unit(stepId: String): StudyUnit? = units.firstOrNull { it.id == stepId }
    fun levelOf(stepId: String): UnitLevel? = levels.firstOrNull { l -> l.units.any { it.id == stepId } }
}

/** Constructor cómodo de unidades: ids estables y elementos con ids "<unidad>-a", "-b"… */
internal class UnitBuilder(private val courseId: String) {
    val levels = mutableListOf<UnitLevel>()
    private var current = mutableListOf<StudyUnit>()

    fun level(number: Int, title: String, goal: String, weeks: String, body: UnitBuilder.() -> Unit) {
        current = mutableListOf()
        body()
        levels += UnitLevel(number, title, goal, weeks, current.toList())
    }

    /** [n] = número estable de la unidad (p. ej. 11 = nivel 1, unidad 1). */
    fun unit(n: Int, title: String, summary: String, lesson: Lesson, minutes: Int = 15, vararg items: (String) -> Item) {
        val stepId = "$courseId-p$n"
        val keys = "abcdefgh"
        current += StudyUnit(Step(courseId, n, title, summary, items.mapIndexed { i, f -> f("$stepId-${keys[i]}") }), lesson, minutes)
    }

    fun exercise(piece: Piece, note: String? = null): (String) -> Item = { id -> Item(id, ItemKind.ACORDES, piece.title, listOf(piece), note = note ?: piece.note) }
    fun song(piece: Piece, note: String? = null): (String) -> Item = { id -> Item(id, ItemKind.CANCION, piece.title, listOf(piece), note = note ?: piece.note) }
    fun choose(kind: ItemKind, title: String, options: List<Piece>, required: Int, note: String? = null): (String) -> Item = { id ->
        Item(id, kind, "$title (elige $required de ${options.size})", options, required, note = note)
    }
}

object UnitCourses {
    val all: List<UnitCourse> by lazy { listOf(ModernCourse.course) }

    fun course(id: String): UnitCourse? = all.firstOrNull { it.id == id }
    fun courseOfStep(stepId: String): UnitCourse? = all.firstOrNull { c -> c.units.any { it.id == stepId } }
    fun courseOfItem(itemId: String): UnitCourse? = all.firstOrNull { itemId.startsWith(it.id + "-p") }
    fun unit(stepId: String): StudyUnit? = all.firstNotNullOfOrNull { it.unit(stepId) }
    fun isUnitItem(itemId: String) = courseOfItem(itemId) != null
    val allSteps: List<Step> get() = all.flatMap { c -> c.units.map { it.step } }
}
