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
    /** Con qué se sigue después; solo al final de cada curso. Las unidades no llevan propuestas de texto: lo que piden se practica en la app. */
    val after: String? = null,
    val action: LessonAction? = null,
)

data class StudyUnit(val step: Step, val lesson: Lesson, val minutes: Int = 15) {
    val id get() = step.id
    /** true si es el simulacro de una prueba de acceso (no cuenta como unidad en los totales). */
    val isExam get() = step.items.any { it.kind == ItemKind.EXAMEN }
    /** true si son los días de repaso con los que acaba un nivel (tampoco cuenta como unidad). */
    val isReview get() = UnitCourses.isReview(step)
    /** true si es una unidad normal, con su clase y sus ejercicios. */
    val isStudy get() = !isExam && !isReview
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
    /** Texto con el número de unidades y repasos, p. ej. «26 unidades y 5 repasos» o «12 unidades, 2 repasos y 1 simulacro». */
    fun countLabel(done: Int? = null): String {
        val n = units.count { it.isStudy }; val r = units.count { it.isReview }; val e = units.count { it.isExam }
        val parts = listOfNotNull("$n unidades", if (r > 0) "$r ${if (r == 1) "repaso" else "repasos"}" else null, if (e > 0) "$e ${if (e == 1) "simulacro" else "simulacros"}" else null)
        return (if (done != null) "$done de " else "") + if (parts.size == 1) parts[0] else parts.dropLast(1).joinToString(", ") + " y " + parts.last()
    }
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
        val keys = "abcdefghijklmnopqrstuvwx"
        val all = items.mapIndexed { i, f -> f("$stepId-${keys[i]}") }.filterNot { it.kind == ItemKind.PRIMERA_VISTA && it.required == 0 }
        // Al final, para que los demás ejercicios conserven su id (y el alumno, su progreso)
        val more = if (courseId == ModernCourse.ID || all.any { it.kind == ItemKind.EXAMEN }) null
            else Extras.technique(courseId, n, all)?.let { warmup(it)("$stepId-${keys[items.size]}").copy(optional = true) }
        current += StudyUnit(Step(courseId, n, title, summary, all + listOfNotNull(more)), lesson, minutes)
    }

    /**
     * Los días de repaso con los que acaba cada nivel, bloque o trimestre ([scope]): [days] días de base (ver Reviews). [tip] = un consejo
     * para tocar esos días; [after] = con qué se sigue, si es el último del curso.
     */
    fun repaso(n: Int, title: String, scope: String, days: Int, minutes: Int, after: String? = null, tip: String? = null) {
        val stepId = "$courseId-p$n"
        val lesson = Lesson(
            listOf("Volver a tocar lo que peor te salió de este $scope, para que quede", "Repasar técnica, lectura y oído", "Probar algo nuevo con lo que ya sabes"),
            listOfNotNull(
                LessonSection("Cómo va", "Son unos $days días. Cada día hay una lista corta: obras que ya superaste, empezando por las que más flojean o llevan más tiempo sin tocarse; " +
                    "técnica, lectura y oído de este $scope, y algo que no has tocado, con lo mismo que has aprendido."),
                LessonSection("Sin nota de examen", "Para avanzar basta con hacer los días: toca cada cosa de la lista y evalúala una vez, salga como salga. " +
                    "Si al acabarlos algo no ha vuelto a salir, se añade un día solo con eso, hasta cinco en total. Lo que se resista no te cierra el paso: volverá en tus repasos."),
                tip?.let { LessonSection("Un consejo", it) },
            ),
            "Toca cada obra entera, a la primera y sin ensayarla antes: así se ve si de verdad ha quedado. Si falla un trozo, ensaya solo ese y vuelve a probar.", after)
        val item = Item("$stepId-r", ItemKind.REPASO_UNIDAD, title, emptyList(), days)
        current += StudyUnit(Step(courseId, n, title, "Unos $days días para afianzar lo aprendido en este $scope antes de seguir. Sin examen ni nota.", listOf(item)), lesson, minutes)
    }

    fun exercise(piece: Piece, note: String? = null): (String) -> Item = { id -> Item(id, ItemKind.ACORDES, piece.title, listOf(piece), note = note ?: piece.note) }
    fun warmup(piece: Piece, note: String? = null): (String) -> Item = { id -> Item(id, ItemKind.TECNICA, piece.title, listOf(piece), note = note ?: piece.note) }
    fun piece(kind: ItemKind, piece: Piece, note: String? = null): (String) -> Item = { id -> Item(id, kind, piece.title, listOf(piece), note = note ?: piece.note) }
    /** Una obra por escalones de tempo (60, 80 y 100 %), con el tipo de elemento que se quiera. */
    fun stagedAs(kind: ItemKind, piece: Piece, note: String? = null): (String) -> Item = { id ->
        Item(id, kind, piece.title, stagedPieces(piece), 3, note = note ?: piece.note)
    }
    /** Elementos opcionales de cualquier tipo. */
    fun optional(kind: ItemKind, title: String, options: List<Piece>, note: String? = null): (String) -> Item = { id ->
        Item(id, kind, title, options, 1, optional = true, note = note ?: "Opcionales: no hace falta tocarlas para pasar de unidad.")
    }
    /** Un ejercicio más, opcional, con lo mismo que enseña la unidad. */
    fun extra(piece: Piece): (String) -> Item = { id ->
        Item(id, if ("-tec-" in piece.id) ItemKind.TECNICA else if (piece.id.startsWith("pop-mas-")) ItemKind.ACORDES else ItemKind.CANCION, piece.title, listOf(piece), optional = true,
            note = listOfNotNull(piece.note, "Es opcional: no hace falta para pasar de unidad.").joinToString(" "))
    }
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
        SightReading.register(piece)
        Item(id, ItemKind.PRIMERA_VISTA, piece.title, listOf(piece), optional = true, note = SightReading.NOTE)
    }

    /**
     * El sitio que ocupaba en un examen la prueba a primera vista: ya no se examina, pero los demás ejercicios conservan su id (y el alumno,
     * su progreso) y las grabaciones de quien la hizo se siguen pudiendo abrir.
     */
    fun antes(sight: (String) -> Item): (String) -> Item = { id -> sight(id).copy(required = 0) }

    /** Aplicar la unidad a una canción propia del modo diversión, en el estilo [piece] (vale cualquier canción tuya superada con ese estilo). */
    fun yourSong(piece: Piece): (String) -> Item = { id -> Item(id, ItemKind.TU_CANCION, piece.title, listOf(piece), optional = true, note = piece.note) }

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
    val full = when (val s = piece.source) {
        is PieceSource.Pop -> s.spec.tempo
        is PieceSource.Escrita -> s.spec.tempo
        else -> piece.maxTempo ?: return listOf(piece)
    }
    fun at(pct: Int): Piece {
        val t = Math.round(full * pct / 100.0).toDouble()
        val src = when (val s = piece.source) {
            is PieceSource.Pop -> PieceSource.Pop(s.spec.copy(tempo = t))
            is PieceSource.Escrita -> PieceSource.Escrita(s.spec.copy(tempo = t))
            else -> s
        }
        return piece.copy(id = "${piece.id}-t$pct", title = "${piece.title} · al $pct %", source = src, maxTempo = t)
    }
    return listOf(at(60), at(80), piece.copy(title = "${piece.title} · a tempo (100 %)"))
}

/** El id de la obra, sin el escalón de tempo. */
fun stageBase(pieceId: String) = pieceId.removeSuffix("-t60").removeSuffix("-t80")

/** Escalón de tempo de la pieza: 0.6, 0.8 o 1. */
fun stageTempo(pieceId: String) = when { pieceId.endsWith("-t60") -> 0.6; pieceId.endsWith("-t80") -> 0.8; else -> 1.0 }

/** El título de la obra, sin el escalón de tempo que lleva cada paso (ver [stagedPieces]). */
fun stageTitle(title: String) = title.removeSuffix(" · al 60 %").removeSuffix(" · al 80 %").removeSuffix(" · a tempo (100 %)")

/** true si es un paso lento (60 u 80 %) de una canción por escalones. */
fun isSlowStage(pieceId: String) = pieceId.endsWith("-t60") || pieceId.endsWith("-t80")

object UnitCourses {
    val all: List<UnitCourse> by lazy { listOf(SchoolCourse.course, SchoolEB1.course, SchoolEB2.course, SchoolEB3.course, SchoolEB4.course, SchoolEP1.course, SchoolEP2.course, SchoolEP3.course, SchoolEP4.course, SchoolEP5.course, SchoolEP6.course, ModernCourse.course) }

    fun course(id: String): UnitCourse? = all.firstOrNull { it.id == id }
    fun courseOfStep(stepId: String): UnitCourse? = all.firstOrNull { c -> c.units.any { it.id == stepId } }
    fun courseOfItem(itemId: String): UnitCourse? = all.firstOrNull { itemId.startsWith(it.id + "-p") }
    fun unit(stepId: String): StudyUnit? = all.firstNotNullOfOrNull { it.unit(stepId) }
    fun isUnitItem(itemId: String) = courseOfItem(itemId) != null

    fun isReview(step: Step) = step.items.any { it.kind == ItemKind.REPASO_UNIDAD }

    /** Número de unidad que ve el alumno («1.3»), o null en los repasos y simulacros: su número interno (x.9) solo sirve para que los ids sean estables. */
    fun displayNumber(step: Step): String? = if (isReview(step) || step.items.any { it.kind == ItemKind.EXAMEN }) null else "${step.number / 10}.${step.number % 10}"
    /** «1.3 · Leer el ritmo», o solo el título en los repasos («Repaso del nivel 1»). */
    fun heading(step: Step): String = displayNumber(step)?.let { "$it · ${step.title}" } ?: step.title
    val allSteps: List<Step> get() = all.flatMap { c -> c.units.map { it.step } }
}
