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
        val keys = "abcdefghijklmnop"
        current += StudyUnit(Step(courseId, n, title, summary, items.mapIndexed { i, f -> f("$stepId-${keys[i]}") }), lesson, minutes)
    }

    fun exercise(piece: Piece, note: String? = null): (String) -> Item = { id -> Item(id, ItemKind.ACORDES, piece.title, listOf(piece), note = note ?: piece.note) }
    fun song(piece: Piece, note: String? = null): (String) -> Item = { id -> Item(id, ItemKind.CANCION, piece.title, listOf(piece), note = note ?: piece.note) }
    fun choose(kind: ItemKind, title: String, options: List<Piece>, required: Int, note: String? = null): (String) -> Item = { id ->
        Item(id, kind, "$title (elige $required de ${options.size})", options, required, note = note)
    }

    /**
     * Una canción por escalones de tempo: al 60 %, al 80 % y al 100 %, en ese orden (las tres cuentan).
     * La del 100 % conserva el id de la pieza; las otras llevan "-t60" y "-t80".
     */
    fun staged(piece: Piece, note: String? = null): (String) -> Item = { id ->
        Item(id, ItemKind.CANCION, piece.title, stagedPieces(piece), 3, note = note ?: piece.note)
    }

    fun ear(piece: Piece): (String) -> Item = { id -> Item(id, ItemKind.OIDO, piece.title, listOf(piece), note = piece.note) }

    fun sight(piece: Piece): (String) -> Item = { id ->
        Item(id, ItemKind.PRIMERA_VISTA, piece.title, listOf(piece),
            note = "Léela antes en silencio (cifrado, ritmo, dónde cambia la mano) y evalúala sin ensayarla: así se entrena la lectura. ${piece.note ?: ""}".trim())
    }

    /** Aplicar la unidad a una canción propia del modo diversión, en el estilo [piece] (vale cualquier canción tuya superada con ese estilo). */
    fun yourSong(piece: Piece): (String) -> Item = { id -> Item(id, ItemKind.TU_CANCION, piece.title, listOf(piece), note = piece.note) }

    fun extras(options: List<Piece>): (String) -> Item = { id ->
        Item(id, ItemKind.CANCION, "Más canciones, si te quedas con ganas", options, 1, optional = true,
            note = "Opcionales: no hace falta tocarlas para pasar de unidad.")
    }

    fun exam(title: String, options: List<Piece>, required: Int, note: String? = null): (String) -> Item = { id ->
        Item(id, ItemKind.EXAMEN, "$title (elige $required de ${options.size})", options, required, note = note)
    }
}

/** Las tres piezas de una canción por escalones (60 %, 80 % y 100 % del tempo). */
fun stagedPieces(piece: Piece): List<Piece> {
    val src = piece.source as? PieceSource.Pop ?: return listOf(piece)
    val full = src.spec.tempo
    fun at(pct: Int): Piece {
        val t = Math.round(full * pct / 100.0).toDouble()
        return piece.copy(id = "${piece.id}-t$pct", title = "${piece.title} · al $pct %",
            source = PieceSource.Pop(src.spec.copy(tempo = t)), maxTempo = t)
    }
    return listOf(at(60), at(80), piece.copy(title = "${piece.title} · a tempo (100 %)"))
}

/** true si es un paso lento (60 u 80 %) de una canción por escalones. */
fun isSlowStage(pieceId: String) = pieceId.endsWith("-t60") || pieceId.endsWith("-t80")

object UnitCourses {
    val all: List<UnitCourse> by lazy { listOf(ModernCourse.course) }

    fun course(id: String): UnitCourse? = all.firstOrNull { it.id == id }
    fun courseOfStep(stepId: String): UnitCourse? = all.firstOrNull { c -> c.units.any { it.id == stepId } }
    fun courseOfItem(itemId: String): UnitCourse? = all.firstOrNull { itemId.startsWith(it.id + "-p") }
    fun unit(stepId: String): StudyUnit? = all.firstNotNullOfOrNull { it.unit(stepId) }
    fun isUnitItem(itemId: String) = courseOfItem(itemId) != null
    val allSteps: List<Step> get() = all.flatMap { c -> c.units.map { it.step } }
}
