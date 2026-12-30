package com.pianopro.core.progress

import com.pianopro.core.curriculum.Course
import com.pianopro.core.curriculum.CurriculumData
import com.pianopro.core.curriculum.Item
import com.pianopro.core.curriculum.ItemKind
import com.pianopro.core.curriculum.MethodsData
import com.pianopro.core.curriculum.TeachingMethod
import com.pianopro.core.curriculum.Piece
import com.pianopro.core.curriculum.Step
import com.pianopro.core.fingering.HandProfile
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Registro de una evaluación. */
@Serializable
data class EvalRecord(
    val itemId: String,
    val pieceId: String,
    val pieceTitle: String,
    val timestamp: Long,
    val nota: Double,
    val superado: Boolean,
    val tempoTocado: Double,
    val tempoObjetivo: Double,
    val manos: String,
    val resumen: String = "",
    /** Fichero con la grabación (lo tocado) en filesDir/grabaciones, si se guardó. */
    val grabacion: String? = null,
    /** Dónde se falló (pulsos de la partitura), para ver si en el siguiente intento se repite el fallo. */
    val fallos: List<Double> = emptyList(),
    /** Superada sin un solo fallo. */
    val dominada: Boolean = false,
    /** Índice de dificultad (0 a 10, ver Exigencia) de lo que se tocó. */
    val dificultad: Double? = null,
    /** Grado del Arreglador con el que se tocó (nombre de ArrangePreset, o "MANOS" si se eligió por manos); null = la obra original. */
    val arreglo: String? = null,
    /** Con un arreglo: tocado tan bien como para pasar al siguiente grado (la obra no cuenta como superada). */
    val arregloDominado: Boolean = false,
)

/** Pieza importada en el modo diversión. [dataBase64] solo se rellena al exportar. */
@Serializable
data class FunPiece(
    val id: String,
    val title: String,
    val fileName: String,
    val format: String,
    val pdfUri: String? = null,
    val addedAt: Long,
    /** Cifrado revisado por el alumno para tocarla en «Piano moderno» (null = el que saca la app). */
    val chords: String? = null,
    val dataBase64: String? = null,
    /** Huella (SHA-256) del fichero, para no guardar dos veces la misma canción. null en las antiguas hasta que se calcula. */
    val hash: String? = null,
)

/** Nivel indicado a mano: se consideran convalidados todos los trimestres anteriores. */
@Serializable
data class LevelRef(val courseId: String, val step: Int)

@Serializable
data class UserProfile(
    val id: String,
    val name: String,
    val createdAt: Long,
    val manualLevel: LevelRef? = null,
    val history: List<EvalRecord> = emptyList(),
    /** Pieza elegida por el alumno en cada hueco (itemId -> pieceIds elegidas). */
    val choices: Map<String, List<String>> = emptyMap(),
    val funPieces: List<FunPiece> = emptyList(),
    /** Prueba de nivel en marcha en cada curso por unidades. */
    val placement: Map<String, PlacementTest> = emptyMap(),
    /** Unidades que la prueba de nivel ha dado por superadas en cada curso (las primeras n, con sus exámenes). */
    val placedUnits: Map<String, Int> = emptyMap(),
    /** Lo que abarcan sus manos (pantalla «Mi mano»); null = sin medir. */
    val hands: HandProfile? = null,
    /** Tiempo de estudio de verdad, por pieza y día (ver PracticeTime). */
    val practice: List<PracticeEntry> = emptyList(),
    /** Lo tocado en los recitales (las grabaciones de las evaluaciones están en [history]). */
    val recitalTakes: List<RecitalTake> = emptyList(),
    /** Grabaciones con estrella (nombre del fichero): no se borran nunca. */
    val starredTakes: Set<String> = emptySet(),
    /** Ejercicios aplazados, también los que después se superaron (ver Postpone.kt). */
    val postponed: List<Postponed> = emptyList(),
    /** Obras con un tramo reposando: ejercicio y día (epochDay) en que se aprendió. Ese día dejan abrir el ejercicio siguiente (ver [Locks]). */
    val resting: Map<String, Long> = emptyMap(),
    /** Estudios a medida que ha abierto desde la sesión (ver [Studies]). */
    val studies: List<StudyNote> = emptyList(),
    /** Días empezados de las unidades de repaso (ver [Reviews]). */
    val reviews: List<ReviewDay> = emptyList(),
) {
    /** Todas las piezas superadas alguna vez, con las nuevas que sustituyen a otras ya superadas (ver Substitutions). */
    fun passedPieceIds(): Set<String> =
        history.filter { it.superado }.flatMapTo(mutableSetOf()) { com.pianopro.core.curriculum.Substitutions.passedBy(it.pieceId, it.timestamp) }
}

@Serializable
data class AppData(val version: Int = 1, val users: List<UserProfile> = emptyList(), val currentUserId: String? = null) {
    val currentUser: UserProfile? get() = users.firstOrNull { it.id == currentUserId } ?: users.firstOrNull()
}

/** Fichero de exportación del historial de uno o varios usuarios. */
@Serializable
data class ExportFile(val app: String = "PianoPRO", val version: Int = 1, val exportedAt: Long, val users: List<UserProfile>)

object ProgressJson {
    val json = Json { ignoreUnknownKeys = true; prettyPrint = true; encodeDefaults = true }
    fun encode(d: AppData) = json.encodeToString(AppData.serializer(), d)
    fun decode(s: String) = json.decodeFromString(AppData.serializer(), s)
    fun encodeExport(e: ExportFile) = json.encodeToString(ExportFile.serializer(), e)
    fun decodeExport(s: String): ExportFile {
        val e = json.decodeFromString(ExportFile.serializer(), s)
        require(e.app == "PianoPRO") { "El fichero no es un historial de PianoPRO" }
        return e
    }

    /** Une dos perfiles del mismo alumno sin duplicar evaluaciones. */
    fun merge(a: UserProfile, b: UserProfile): UserProfile = a.copy(
        history = (a.history + b.history).distinctBy { Triple(it.itemId, it.pieceId, it.timestamp) }.sortedBy { it.timestamp },
        choices = b.choices + a.choices,
        funPieces = (a.funPieces + b.funPieces).distinctBy { it.id },
        manualLevel = a.manualLevel ?: b.manualLevel,
        practice = PracticeTime.merge(a.practice, b.practice),
        recitalTakes = (a.recitalTakes + b.recitalTakes).distinctBy { it.grabacion }.sortedBy { it.timestamp },
        starredTakes = a.starredTakes + b.starredTakes,
        placedUnits = (a.placedUnits.keys + b.placedUnits.keys).associateWith { maxOf(a.placedUnits[it] ?: 0, b.placedUnits[it] ?: 0) },
        placement = b.placement + a.placement,
        postponed = (a.postponed + b.postponed).distinctBy { it.id }.sortedBy { it.at },
        resting = (a.resting.keys + b.resting.keys).associateWith { maxOf(a.resting[it] ?: 0, b.resting[it] ?: 0) },
        studies = (a.studies + b.studies).groupBy { it.id }.map { (_, l) -> l.reduce(StudyNote::join) }.sortedBy { it.at },
        reviews = (a.reviews + b.reviews).groupBy { it.id }.map { (_, l) -> l.reduce(ReviewDay::join) }.sortedBy { it.at },
        hands = listOfNotNull(a.hands, b.hands).maxByOrNull { it.updatedAt },
    )
}

/** Estado de un elemento del programa para un alumno. */
data class ItemState(val item: Item, val passedPieces: Set<String>, val bestGrades: Map<String, Double>, val convalidated: Boolean,
                     /** Cuántas hay que superar; en una unidad de repaso, los días que lleva, que pueden ser más de los previstos. */
                     val required: Int = item.required) {
    val done: Boolean get() = convalidated || passedPieces.size >= required
    val missing: Int get() = if (done) 0 else required - passedPieces.size
    val progress: Double get() = if (convalidated) 1.0 else minOf(1.0, passedPieces.size.toDouble() / maxOf(1, required))
}

data class StepState(val step: Step, val items: List<ItemState>) {
    private val counted get() = items.filter { !it.item.optional }
    val progress: Double get() = if (counted.isEmpty()) 0.0 else counted.sumOf { it.progress } / counted.size
    val done: Boolean get() = counted.isNotEmpty() && counted.all { it.done }
}

data class Level(val course: Course, val stepNumber: Int, val courseProgress: Double, val totalCompletedSteps: Int) {
    val label get() = "${course.longName} · " + (course.steps.getOrNull(stepNumber - 1)?.title ?: "")
    val shortLabel get() = "${course.shortName} · T$stepNumber"
}

/** Cálculos de progreso a partir del historial. */
class ProgressCalculator(private val user: UserProfile) {

    private val courses = CurriculumData.courses
    private val order: List<Step> = courses.flatMap { it.steps }

    private fun isConvalidated(step: Step): Boolean {
        user.placedUnits[step.courseId]?.let { n ->
            if (com.pianopro.core.curriculum.UnitCourses.course(step.courseId)?.units?.take(n)?.any { it.id == step.id } == true) return true
        }
        val lvl = user.manualLevel ?: return false
        var target = order.indexOfFirst { it.courseId == lvl.courseId && it.number == lvl.step }
        // Niveles guardados con el programa antiguo (5 peldaños): si ese trimestre no existe, se toma el último del curso.
        if (target < 0) target = order.indexOfLast { it.courseId == lvl.courseId }
        val idx = order.indexOf(step)   // -1 para las lecciones de los métodos: nunca se convalidan
        return target >= 0 && idx >= 0 && idx < target
    }

    fun bestGrade(itemId: String, pieceId: String): Double? =
        user.history.filter { it.itemId == itemId && it.pieceId == pieceId }.maxOfOrNull { it.nota }

    /** Obras (no técnica) superadas en un curso: opciones para el repaso final. */
    fun passedCoursePieces(courseId: String): List<Piece> {
        val items = CurriculumData.course(courseId).steps.flatMap { it.items }.filter { it.kind != ItemKind.TECNICA && it.kind != ItemKind.REPASO }
        val ids = items.map { it.id }.toSet()
        val passed = user.history.filter { it.itemId in ids && it.superado }.map { it.pieceId }.toSet()
        return items.flatMap { it.options }.filter { it.id in passed }.distinctBy { it.id }
    }

    fun optionsFor(item: Item): List<Piece> =
        if (item.kind == ItemKind.REPASO) passedCoursePieces(item.id.substringBefore("-p")) else item.options

    fun itemState(item: Item, step: Step): ItemState {
        val recs = user.history.filter { it.itemId == item.id }
        // En los métodos de enseñanza, una pieza superada en cualquier sitio (programa u otro método) cuenta también aquí
        if (item.kind == com.pianopro.core.curriculum.ItemKind.TU_CANCION) {
            // Vale cualquier canción propia («mysong~<canción>~<textura>~<estilo>~…») o de la app (ver AppSongs) superada en el estilo pedido
            val want = (item.options.firstOrNull()?.source as? com.pianopro.core.curriculum.PieceSource.Pop)?.spec
            val mine = user.history.filter { r -> (r.pieceId.startsWith("mysong~") || r.pieceId.startsWith(AppSongs.PREFIX)) &&
                r.pieceId.split('~').let { p -> p.size >= 4 && (want == null || p[3] == want.style.name) } }
            val passedTu = if (mine.any { it.superado }) item.options.map { it.id }.toSet() else emptySet()
            return ItemState(item, passedTu, item.options.associate { it.id to (mine.maxOfOrNull { it.nota } ?: 0.0) }.filterValues { it > 0 }, isConvalidated(step))
        }
        if (item.kind == ItemKind.REPASO_UNIDAD) {
            val rev = Reviews.of(user, step.id)
            val days = (1..(rev?.completed ?: 0)).map { "${step.id}#$it" }.toSet()
            return ItemState(item, days, emptyMap(), isConvalidated(step) || Reviews.examPassed(user, step), rev?.needed ?: item.required)
        }
        // En un simulacro no cuenta lo superado antes: hay que tocarlo ahí
        val passed = if (item.kind != ItemKind.EXAMEN && (MethodsData.isMethodItem(item.id) || com.pianopro.core.curriculum.UnitCourses.isUnitItem(item.id))) {
            val ids = item.options.map { it.id }.toSet()
            val now = user.passedPieceIds().filterTo(mutableSetOf()) { it in ids }
            // La primera vista es práctica: con haber leído una ya está hecha, saliera como saliera
            if (now.isEmpty() && item.kind == ItemKind.PRIMERA_VISTA && recs.isNotEmpty()) ids else now
        } else recs.filter { it.superado }.map { it.pieceId }.toSet()
        // Tampoco lleva nota
        val best = if (item.kind == ItemKind.PRIMERA_VISTA) emptyMap() else recs.groupBy { it.pieceId }.mapValues { (_, l) -> l.maxOf { it.nota } }
        return ItemState(item, passed, best, isConvalidated(step))
    }

    fun stepState(step: Step) = StepState(step, step.items.map { itemState(it, step) })

    private val postponed: Map<String, Postponed> by lazy { user.postponed.groupBy { it.itemId }.mapValues { (_, l) -> l.maxBy { it.at } } }

    /** El aplazamiento de un ejercicio que sigue sin superar; null si está superado o no se ha aplazado. */
    fun waiting(s: ItemState): Postponed? = if (s.done) null else postponed[s.item.id]

    /** true si la lección deja pasar a la siguiente: todo superado, o lo que falta está aplazado por un motivo que no cierra el paso. */
    private fun cleared(step: Step): Boolean =
        stepState(step).items.filter { !it.item.optional }.let { l -> l.isNotEmpty() && l.all { it.done || waiting(it)?.blocksLesson == false } }

    /** Lo siguiente de una lección: lo que no se ha aplazado y, al final, lo aplazado (primero lo que cierra el paso). null = todo superado. */
    private fun nextIn(step: Step): Item? {
        val left = stepState(step).items.filter { !it.done && !it.item.optional }
        return (left.firstOrNull { waiting(it) == null } ?: left.firstOrNull { waiting(it)!!.blocksLesson } ?: left.firstOrNull())?.item
    }

    fun courseProgress(course: Course): Double {
        val states = course.steps.map { stepState(it) }.filter { it.step.items.isNotEmpty() }
        return if (states.isEmpty()) 0.0 else states.sumOf { if (isConvalidated(it.step)) 1.0 else it.progress } / states.size
    }

    // ---------------- métodos de enseñanza
    /** Progreso de un método (0-1): media de sus lecciones. */
    fun methodProgress(m: TeachingMethod): Double =
        if (m.lessons.isEmpty()) 0.0 else m.lessons.sumOf { stepState(it).progress } / m.lessons.size

    fun completedLessons(m: TeachingMethod): Int = m.lessons.count { stepState(it).done }

    /** true si el alumno ha evaluado algo de este método. */
    fun methodStarted(m: TeachingMethod): Boolean = user.history.any { it.itemId.startsWith(m.id + "-p") }

    /** Siguiente elemento del método: el primero sin completar de la primera lección sin terminar. */
    fun methodNext(m: TeachingMethod): Pair<Step, Item>? {
        // Lo aplazado que no cierra el paso queda para cuando no haya nada más
        val (behind, ahead) = m.lessons.partition { cleared(it) }
        return (ahead + behind).firstNotNullOfOrNull { l -> nextIn(l)?.let { l to it } }
    }

    // ---------------- cursos por unidades (Piano moderno, Escuela)
    fun unitCourseProgress(c: com.pianopro.core.curriculum.UnitCourse): Double =
        c.units.let { us -> if (us.isEmpty()) 0.0 else us.sumOf { stepState(it.step).progress } / us.size }

    fun completedUnits(c: com.pianopro.core.curriculum.UnitCourse): Int = c.units.count { it.isStudy && stepState(it.step).done }

    fun unitCourseStarted(c: com.pianopro.core.curriculum.UnitCourse): Boolean = user.history.any { it.itemId.startsWith(c.id + "-p") }

    /** Unidad en curso: la primera que no deja pasar a la siguiente o, si ya no hay, la primera con algo aplazado (null si el curso está terminado). */
    fun currentUnit(c: com.pianopro.core.curriculum.UnitCourse): com.pianopro.core.curriculum.StudyUnit? =
        c.units.firstOrNull { !cleared(it.step) } ?: c.units.firstOrNull { !stepState(it.step).done }

    /** Siguiente elemento del curso: el primero sin completar de la unidad en curso. */
    fun unitCourseNext(c: com.pianopro.core.curriculum.UnitCourse): Pair<Step, Item>? {
        val u = currentUnit(c) ?: return null
        return u.step to (nextIn(u.step) ?: return null)
    }

    /** Nivel aproximado: primer trimestre no completado del programa. */
    fun level(): Level {
        var completed = 0
        for (s in order) {
            if (s.items.isEmpty()) break
            if (isConvalidated(s) || cleared(s)) { completed++; continue }
            break
        }
        val idx = minOf(completed, order.lastIndex)
        val step = order[idx]
        val course = courses.first { it.id == step.courseId }
        return Level(course, step.number, courseProgress(course), completed)
    }

    /** Siguiente cosa recomendada: primer elemento sin completar del trimestre actual. */
    fun nextItem(): Pair<Step, Item>? {
        val lvl = level()
        val step = lvl.course.steps.getOrNull(lvl.stepNumber - 1) ?: return null
        return step to (nextIn(step) ?: return null)
    }
}
