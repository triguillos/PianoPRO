package com.pianopro.app.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.pianopro.app.PianoProApp
import com.pianopro.app.audio.Metronome
import com.pianopro.app.audio.Output
import com.pianopro.app.data.ScoreRepository
import com.pianopro.app.midi.MidiIn
import com.pianopro.core.curriculum.CurriculumData
import com.pianopro.core.curriculum.Item
import com.pianopro.core.curriculum.ItemKind
import com.pianopro.core.curriculum.Piece
import com.pianopro.core.curriculum.PieceSource
import com.pianopro.core.eval.EvalKind
import com.pianopro.core.eval.EvaluationResult
import com.pianopro.core.eval.Evaluator
import com.pianopro.core.eval.Performance
import com.pianopro.core.progress.asPlayable
import com.pianopro.core.eval.PerformanceRecorder
import com.pianopro.core.eval.ScoreFollower
import com.pianopro.core.model.HandSelection
import com.pianopro.core.model.Score
import com.pianopro.core.practice.MetroTurn
import com.pianopro.core.progress.EvalRecord
import com.pianopro.core.progress.ProgressCalculator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Pantallas de la app. */
sealed class Screen {
    /** Enseña una partitura: usa todo el ancho y lleva sus opciones en la barra. */
    val hasScore get() = this is PieceS || this is PracticeS || this is EvaluateS || this is ResultS || this is TutorS || this is SightTutorS || this is HomeworkTakeS || this is StudentExerciseS
    object Home : Screen()
    object Users : Screen()
    data class StepS(val stepId: String) : Screen()
    data class ItemS(val itemId: String) : Screen()
    data class PieceS(val pieceId: String, val itemId: String) : Screen()
    data class EvaluateS(val pieceId: String, val itemId: String) : Screen()
    /** Tutor de lectura a primera vista: enseña con otra pieza corta a leer la de ese ejercicio. */
    data class SightTutorS(val itemId: String) : Screen()
    data class ResultS(val pieceId: String, val itemId: String) : Screen()
    object Fun : Screen()
    object Playlist : Screen()
    /** Recitales: la lista, uno (sus obras y su orden), tocarlo de principio a fin y la valoración del modo concierto. */
    object Recitals : Screen()
    data class RecitalDetail(val recitalId: String) : Screen()
    data class StageS(val recitalId: String, val graded: Boolean) : Screen()
    data class ConcertResultS(val recitalId: String) : Screen()
    /** Escuchar tu evolución: todas las obras grabadas (null) o las tomas de una. */
    data class EvolutionS(val work: String? = null) : Screen()
    data class PracticeS(val pieceId: String, val itemId: String) : Screen()
    /** Tutor: enseña la obra paso a paso. */
    data class TutorS(val pieceId: String, val itemId: String) : Screen()
    object Browser : Screen()
    object FreeScores : Screen()
    object History : Screen()
    object Review : Screen()
    /** Resumen semanal; [back] = semanas hacia atrás (0 = la de ahora). */
    data class WeekS(val back: Int = 0) : Screen()
    object Settings : Screen()
    object Orchestra : Screen()
    object Accompanist : Screen()
    object Methods : Screen()
    /** Conservatorio: los 10 cursos de la Escuela (Enseñanzas Básicas y Profesionales). */
    object Conservatory : Screen()
    object Help : Screen()
    object Friends : Screen()
    /** Modo profesor: mis alumnos, mis profesores y los deberes; y el progreso de un alumno (su cuenta). */
    object Classroom : Screen()
    data class StudentS(val uid: String) : Screen()
    /** Vista de profesor: el curso de un alumno, una lección y un ejercicio, como los lleva él. Nada cuenta en el curso propio. */
    data class StudentCourseS(val uid: String, val courseId: String) : Screen()
    data class StudentLessonS(val uid: String, val stepId: String) : Screen()
    data class StudentExerciseS(val uid: String, val itemId: String, val pieceId: String? = null) : Screen()
    /** Una toma de unos deberes, para el profesor: se oye y se ven los fallos sobre la partitura (la que dice [MainViewModel.homeworkTake]). */
    object HomeworkTakeS : Screen()
    /** Mi mano: cuánto abarca cada mano. */
    object MyHands : Screen()
    /** Mis estudios a medida: los que se han abierto, para repetirlos o mandarlos. */
    object StudiesS : Screen()
    /** Registro de digitación: los dedos cambiados a mano y por qué. */
    object FingerLogS : Screen()
    data class MethodDetail(val methodId: String) : Screen()
    /** Curso por unidades (Piano moderno, Escuela), una unidad y la sesión de hoy. */
    data class UnitCourseS(val courseId: String) : Screen()
    data class UnitS(val stepId: String) : Screen()
    data class SessionS(val courseId: String) : Screen()
    /** Prueba de nivel de un curso por unidades. */
    data class PlacementS(val courseId: String) : Screen()
    /** Una canción importada llevada a «Piano moderno»: su cifrado y sus versiones por nivel. */
    data class MySongS(val funId: String, val itemId: String? = null) : Screen()
    /** Compositor: por estilos, clásico, terminar una idea, improvisar y ejercicios a medida. */
    data class ComposeS(val tab: ComposeTab? = null) : Screen()
    /** «Sin piano»: portada, una sesión (entera, de un solo tipo o de una pieza) y preparar una pieza. */
    object Away : Screen()
    data class AwayRunS(val block: com.pianopro.core.away.AwayBlock? = null, val pieceId: String? = null) : Screen()
    data class AwayPieceS(val pieceId: String) : Screen()
}

/** Estado de la grabación para evaluar. */
sealed class RecState {
    object Idle : RecState()
    object Waiting : RecState()
    data class Recording(val notes: Int, val seconds: Int) : RecState()
    object Analyzing : RecState()
}

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val pp = app as PianoProApp
    val store = pp.store
    val midi = pp.midi
    val player = pp.player
    val scores = pp.scores
    val orchestra = pp.orchestra
    val accompanist = pp.accompanist
    init { viewModelScope.launch { store.data.collect { FingeringCache.hands = it.currentUser?.hands } } }
    val composeLab by lazy { ComposeLab(app, pp.player) }
    val clicker = com.pianopro.app.audio.Clicker(pp.synth, pp.midi, pp.player)
    private val metronome = Metronome(clicker)

    // ---------------- navegación
    val stack = mutableStateListOf<Screen>(Screen.Home)
    val current: Screen get() = stack.last()
    // Lo de otros dispositivos solo se pone con Inicio delante: en una obra o un curso cambiaría lo que se está usando
    private val atHome: () -> Boolean = { stack.size == 1 }
    init {
        com.pianopro.app.data.CloudSync.ready = atHome
        viewModelScope.launch { androidx.compose.runtime.snapshotFlow { stack.size == 1 }.collect { if (it) com.pianopro.app.data.CloudSync.request(pp) } }
    }
    fun go(s: Screen) {
        // Lo bloqueado no se abre: se avisa de qué hay que superar antes
        lockOf(s)?.let { toast = "🔒 " + it.reason; return }
        // Al salir de «Evaluar» sin terminar se corta también la cuenta del metrónomo (antes seguía sonando debajo)
        playlist.stop(); player.stop(); practice.stop(); stopRecording(cancel = true); stack += s
        LastActivity.record(store.currentUser?.id, s)
        funSongOf(s)?.let { id -> store.currentUser?.id?.let { com.pianopro.app.ui.screens.FunPrefs.recordSong(it, id) } }
    }

    /** Canción del modo diversión que se abre en una pantalla (ficha, ensayo, evaluación o Piano moderno), o null. */
    private fun funSongOf(s: Screen): String? {
        val pieceId = when (s) {
            is Screen.PieceS -> s.pieceId
            is Screen.PracticeS -> s.pieceId
            is Screen.EvaluateS -> s.pieceId
            is Screen.TutorS -> s.pieceId
            is Screen.MySongS -> return s.funId
            else -> return null
        }
        val id = if (pieceId.startsWith("mysong~")) pieceId.split('~').getOrNull(1) else pieceId.removePrefix("fun-").takeIf { it != pieceId }
        return id?.takeIf { store.currentUser?.funPieces.orEmpty().any { p -> p.id == it } }
    }

    /** Bloqueo de una pantalla de lección, ejercicio o pieza (null si se puede abrir o no es de ninguna lección). */
    fun lockOf(s: Screen): com.pianopro.core.progress.Lock? {
        val user = store.currentUser ?: return null
        return runCatching {
            val locks = com.pianopro.core.progress.Locks(user)
            when (s) {
                is Screen.UnitS -> locks.lessonLock(s.stepId)
                is Screen.StepS -> locks.lessonLock(s.stepId)
                is Screen.ItemS -> locks.itemLock(s.itemId)
                is Screen.PieceS -> locks.pieceLock(s.itemId, s.pieceId)
                is Screen.PracticeS -> locks.pieceLock(s.itemId, s.pieceId)
                is Screen.EvaluateS -> locks.pieceLock(s.itemId, s.pieceId)
                is Screen.TutorS -> locks.pieceLock(s.itemId, s.pieceId)
                else -> null
            }
        }.getOrNull()
    }
    /** Vuelve a una actividad guardada, con la pila de pantallas de su curso detrás (para que «Atrás» lleve a la unidad y al curso). */
    fun resume(s: Screen) {
        playlist.stop(); player.stop(); practice.stop(); stopRecording(cancel = true)
        val path = LastActivity.path(s)
        stack.clear(); stack.addAll(path)
        LastActivity.record(store.currentUser?.id, s)
    }
    fun back(): Boolean { if (stack.size <= 1) return false; playlist.stop(); player.stop(); practice.stop(); stopRecording(cancel = true); stack.removeAt(stack.lastIndex); return true }
    fun home() { playlist.stop(); player.stop(); practice.stop(); stopRecording(cancel = true); while (stack.size > 1) stack.removeAt(stack.lastIndex) }

    var toast by mutableStateOf<String?>(null)
    /** Recorrido de bienvenida: se pone en marcha al crear un usuario o desde Ayuda. */
    val tour = TourState()
    private val clock = PracticeClock(this).also { it.run(viewModelScope) }

    // ---------------- piezas
    fun piece(id: String): Piece? = CurriculumData.allPieces[id] ?: funPiece(id) ?: mySongPiece(id) ?: com.pianopro.core.progress.AppSongs.piece(id) ?: com.pianopro.core.curriculum.SightReading.piece(id) ?: TeacherLink.techPiece(id) ?: studyPiece(id)

    /** Estudio a medida de la sesión (id "medida~<destreza>~<dificultad>~<semilla>"). */
    private fun studyPiece(id: String): Piece? = runCatching {
        val p = id.split('~'); if (p.size != 4 || p[0] != "medida") return null
        val src = PieceSource.AMedida(p[1], p[2].toInt(), p[3].toLong())
        val ex = src.build()
        Piece(id, ex.title, "Estudio escrito para ti", src, null, ex.tip)
    }.getOrNull()

    // ---------------- tiempo de las sesiones
    private var pieceMinutes by mutableStateOf<Map<String, com.pianopro.core.progress.PieceMinutes>>(emptyMap())
    private val measured = mutableSetOf<String>()

    /**
     * Calcula con las partituras lo que se tarda en las piezas de la unidad en curso y las siguientes, en los repasos y en las últimas
     * superadas (de ellas sale el ritmo). Lo que ya se miró no se repite: así la sesión no cambia si hoy se descarga una partitura.
     */
    suspend fun measurePieces(c: com.pianopro.core.curriculum.UnitCourse) {
        val user = store.currentUser ?: return
        val today = startOfToday()
        val known = measured.toSet()
        val found = withContext(Dispatchers.Default) {
            val unit = calculator()?.currentUnit(c)
            val from = if (unit == null) c.units.size else c.units.indexOf(unit)
            val wanted = LinkedHashMap<String, Pair<Item, Piece>>()
            for (u in c.units.drop(from).take(4)) for (i in u.step.items) if (com.pianopro.core.progress.Lessons.counts(i)) for (p in i.options) wanted[p.id] = i to p
            com.pianopro.core.progress.Reviews.active(user, c, today)?.second?.lines?.forEach { wanted[it.piece.id] = it.item to it.piece }
            for (s in com.pianopro.core.progress.Retention.dueToday(user, c, today).take(3)) wanted[s.piece.id] = s.item to s.piece
            for (id in com.pianopro.core.progress.PracticeTime.paceSample(user, today)) {
                val i = user.history.last { it.pieceId == id }.itemId.let { iid -> runCatching { item(iid) }.getOrNull() } ?: continue
                i.options.firstOrNull { it.id == id }?.let { wanted[id] = i to it }
            }
            wanted.filterKeys { it !in known }.mapValues { (_, ip) ->
                val (i, p) = ip
                com.pianopro.core.progress.PracticeTime.ofEar(p)
                    ?: if (scores.isCached(p)) runCatching { com.pianopro.core.progress.PracticeTime.of(i, p, scores.load(p)) }.getOrNull() else null
            }
        }
        measured += found.keys
        pieceMinutes = pieceMinutes + found.mapNotNull { (k, v) -> v?.let { k to it } }
    }

    fun sessionTimes(user: com.pianopro.core.progress.UserProfile) = com.pianopro.core.progress.PracticeTime.times(user, pieceMinutes, startOfToday()).copy(
        tramoDays = pieceMinutes.filterValues { it.tramos > 1 }.mapNotNull { (id, m) ->
            val p = CurriculumData.allPieces[id] ?: return@mapNotNull null
            val perDay = com.pianopro.core.practice.Tramos.perDay(com.pianopro.core.curriculum.UnitCourses.all.firstOrNull { c -> id.startsWith(c.id + "-") }?.dailyMinutes)
            id to ((TramoStore.left(getApplication<Application>(), user.id, Arrangements.progressKey(p)) ?: m.tramos) + perDay - 1) / perDay
        }.toMap())

    private fun rehearsedStudy(uid: String, id: String): Boolean = getApplication<Application>().getSharedPreferences("ensayo_guiado", android.content.Context.MODE_PRIVATE)
        .all.keys.any { it.startsWith(id) && it.endsWith(".ensayada.$uid") }

    /** El estudio que toca seguir, si hay alguno empezado o abierto hoy (ver Studies). */
    fun currentStudy(): String? = store.currentUser?.let { u -> com.pianopro.core.progress.Studies.current(u, startOfToday()) { rehearsedStudy(u.id, it) } }
    /** Si el alumno lo ha ensayado o evaluado alguna vez. */
    fun studyStarted(id: String): Boolean = store.currentUser?.let { u -> u.history.any { it.pieceId == id } || rehearsedStudy(u.id, id) } == true

    /**
     * El estudio de la sesión: el que está empezado, hasta que se supera, o uno nuevo para una de las dos cosas que más le cuestan al
     * alumno, por turnos (null si aún no hay datos suyos). El que se propone hoy se apunta: no cambia aunque cambie lo que más cuesta.
     */
    fun dailyStudy(courseId: String): com.pianopro.core.progress.DailyStudy? = runCatching {
        val user = store.currentUser ?: return null
        val today = java.time.LocalDate.now().toEpochDay()
        val c = com.pianopro.core.curriculum.UnitCourses.course(courseId) ?: return null
        val unit = calculator()?.currentUnit(c) ?: return null
        val going = currentStudy()
        val prefs = getApplication<Application>().getSharedPreferences(com.pianopro.app.ui.ComposeLab.PREFS, android.content.Context.MODE_PRIVATE)
        val proposed = prefs.getString("hoy_${user.id}", null)?.takeIf { it.substringBefore('|') == today.toString() }?.substringAfter('|')
        val id = going ?: proposed?.takeIf { com.pianopro.core.progress.Studies.usable(user, it) } ?: run {
            // Dificultad: la del curso (los profesionales empiezan más arriba) y, en los demás, según lo avanzado
            val diff = when { courseId.startsWith("ep") -> 4; courseId in listOf("esc3", "esc4") -> 3; courseId in listOf("esc1", "esc2") -> 2; else -> 1 + (c.units.indexOf(unit) * 2) / c.units.size }
            com.pianopro.core.progress.Studies.fresh(user, composeLab.profile(user.id).ranked().take(2).map { it.first.name }, diff, today)
                ?.also { prefs.edit().putString("hoy_${user.id}", "$today|$it").apply() } ?: return null
        }
        val p = piece(id) ?: return null
        val focus = com.pianopro.core.compose.Skill.valueOf(id.split('~')[1]).focus
        val since = user.studies.firstOrNull { it.id == id }?.at?.takeIf { going != null && it < startOfToday() }
        com.pianopro.core.progress.DailyStudy(id, p.title, if (since == null) "Ocho compases escritos hoy para lo que más te cuesta: $focus."
            else "Lo empezaste ${LastActivity.whenLabel(since)} y sigue aquí hasta que lo superes. Trabaja $focus.")
    }.getOrNull()

    /** Abre el estudio de la sesión: desde ahora está en «Mis estudios a medida». */
    fun openStudy(id: String) { store.noteStudy(id); go(Screen.PieceS(id, FUN_ITEM)) }

    /** Cambia el estudio de la sesión, que se está viendo, por otro. El de antes queda en la lista. */
    fun changeStudy(id: String) {
        val user = store.currentUser ?: return
        val course = stack.asReversed().firstNotNullOfOrNull { (it as? Screen.SessionS)?.courseId } ?: calculator()?.let { com.pianopro.app.ui.screens.todayOwner(user.id, it) }
        store.noteStudy(id) { it.copy(dropped = true) }
        val next = course?.let { dailyStudy(it) }
        if (next == null) { toast = "Hecho. Mañana la sesión te propondrá otro."; return }
        if ((current as? Screen.PieceS)?.pieceId == id) back()
        openStudy(next.pieceId)
        toast = "Estudio nuevo. El de antes sigue en «Mis estudios a medida»."
    }

    /** Quita un estudio de la lista. Si era el de la sesión, la sesión propone otro. */
    fun deleteStudy(id: String) = store.noteStudy(id) { it.copy(deleted = true) }

    /**
     * Dificultad (índice de Exigencia) de lo que el alumno ya toca bien: la tercera más alta de lo que ha superado hace poco, para
     * que una sola pieza no la dispare. En lo evaluado antes de guardar la dificultad, se calcula con la partitura. null = aún no se sabe.
     */
    suspend fun pupilDifficulty(): Double? = withContext(Dispatchers.Default) {
        val ok = store.currentUser?.history.orEmpty().filter { it.superado || it.arregloDominado }.takeLast(60)
        val known = ok.mapNotNull { it.dificultad }.toMutableList()
        if (known.size < 3) for (id in ok.filter { it.dificultad == null }.map { it.pieceId }.distinct().takeLast(12)) {
            val p = piece(id) ?: continue
            if (p.source is PieceSource.Mutopia || p.source is PieceSource.Importada) continue   // sin descargas
            runCatching { known += com.pianopro.core.eval.Exigencia.indice(scores.load(p)) }
        }
        known.sortedDescending().let { it.getOrNull(2) ?: it.lastOrNull() }
    }

    /** Cómo se evalúa una pieza en un ejercicio. */
    fun kindOf(p: Piece, itemId: String): EvalKind = when {
        p.source is PieceSource.Tecnica -> EvalKind.TECNICA
        com.pianopro.core.curriculum.SightReading.isReading(itemId, p.id) -> EvalKind.PRIMERA_VISTA
        else -> EvalKind.PIEZA
    }

    /** Una canción del modo diversión tocada en «Piano moderno» (id "mysong~<canción>~<textura>~<estilo>~<s|f>[semitonos][r]"; r = sin inversiones). */
    private fun mySongPiece(id: String): Piece? {
        val parts = id.split('~')
        if (parts.size != 5 || parts[0] != "mysong") return null
        val fp = store.currentUser?.funPieces?.firstOrNull { it.id == parts[1] } ?: return null
        val texture = runCatching { com.pianopro.core.notation.PopTexture.valueOf(parts[2]) }.getOrNull() ?: return null
        val style = runCatching { com.pianopro.core.notation.PopStyle.valueOf(parts[3]) }.getOrNull() ?: return null
        val how = Regex("([sf])(-?\\d+)?(r)?").matchEntire(parts[4]) ?: return null
        val simple = how.groupValues[1] == "s"
        val transpose = how.groupValues[2].toIntOrNull() ?: 0
        val what = when (texture) {
            com.pianopro.core.notation.PopTexture.ACORDES -> "Tú tocas los acordes y la banda la melodía."
            com.pianopro.core.notation.PopTexture.SOLO_MELODIA -> "Tú tocas la melodía y la banda los acordes."
            com.pianopro.core.notation.PopTexture.MELODIA -> "Tú tocas melodía y acompañamiento."
        }
        return Piece(id, "${fp.title} · ${style.label}", "Tu canción, con acordes",
            PieceSource.Pop(com.pianopro.core.notation.PopSpec(style, texture, fp.chords ?: "", funFile = fp.fileName, simple = simple,
                transpose = transpose, inversions = how.groupValues[3].isEmpty())),
            null, what + (if (simple) " Acordes simplificados." else "") + if (transpose != 0) " En otro tono: ${com.pianopro.app.ui.screens.transposeText(transpose)}." else "")
    }

    /** Melodía y cifrado que la app saca de una canción importada (para revisarlos antes de tocarla). */
    suspend fun extractSong(funId: String): com.pianopro.core.notation.ExtractedSong = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
        val fp = store.currentUser?.funPieces?.firstOrNull { it.id == funId } ?: error("Canción no encontrada")
        val f = java.io.File(store.funDir, fp.fileName)
        com.pianopro.core.notation.SongExtractor.extract(com.pianopro.app.data.ScoreRepository.parseFile(f.readBytes(), fp.fileName, fp.title))
    }

    /** Guarda el cifrado corregido (null = volver al que saca la app) y olvida las versiones ya generadas. */
    fun saveSongChords(funId: String, chords: String?) {
        store.setFunChords(funId, chords?.trim()?.ifBlank { null })
        scores.forget("mysong~$funId~")
    }

    fun mySongId(funId: String, texture: com.pianopro.core.notation.PopTexture, style: com.pianopro.core.notation.PopStyle, simple: Boolean, transpose: Int = 0, inversions: Boolean = true) =
        "mysong~$funId~${texture.name}~${style.name}~${if (simple) "s" else "f"}${if (transpose != 0) "$transpose" else ""}${if (inversions) "" else "r"}"

    /** Cifrado y tiempos por compás de una canción importada, para saber si el alumno ya puede tocarla. Se guarda: sacarlos de cada fichero tarda. */
    suspend fun songOutline(fp: com.pianopro.core.progress.FunPiece): Pair<String, Int>? = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
        val saved = getApplication<Application>().getSharedPreferences("tu_cancion_1", android.content.Context.MODE_PRIVATE)
        val (beats, chords) = (saved.getString(fp.fileName, null) ?: runCatching { extractSong(fp.id) }.getOrNull()?.let { ex ->
            "${ex.beatsPerBar};${ex.chords}".also { saved.edit().putString(fp.fileName, it).apply() } } ?: return@withContext null).split(";", limit = 2)
        (fp.chords ?: chords) to beats.toInt()
    }

    private fun funPiece(id: String): Piece? {
        val fp = store.currentUser?.funPieces?.firstOrNull { "fun-${it.id}" == id } ?: return null
        return Piece("fun-${fp.id}", fp.title, "Modo diversión", PieceSource.Importada(fp.fileName, fp.pdfUri))
    }

    fun item(id: String): Item? = if (id == FUN_ITEM) null else runCatching { CurriculumData.item(id) }.getOrNull()

    fun calculator(): ProgressCalculator? = store.currentUser?.let { ProgressCalculator(it) }

    /** Partitura de la pieza, ya arreglada si has elegido un grado de arreglo para ella. */
    suspend fun loadScore(p: Piece): Score = Arrangements.apply(p, scores.load(p))

    // ---------------- reproducción
    /** Por dónde suena lo que toca la app. Por defecto, por el piano en cuanto está conectado. */
    var output by mutableStateOf(Output.ALTAVOZ)
    var speed by mutableStateOf(1.0)
    var hands by mutableStateOf(HandSelection.BOTH)

    fun play(p: Piece, s: Score) {
        val out = if (output == Output.PIANO && midi.canSend.value) Output.PIANO else Output.ALTAVOZ
        // El Pianista virtuoso solo toca en Diversión: en cursos y métodos el alumno escucha la partitura exacta
        player.play(viewModelScope, p.id, s, out, speed, hands, virtuoso = com.pianopro.app.ui.UiPrefs.virtuoso && isFunPiece(p.id))
    }
    /** Pieza del modo Diversión (no de un curso ni de un método). */
    fun isFunPiece(id: String) = id.startsWith("fun-")
    fun stop() = player.stop()

    // ---------------- playlist del modo diversión
    val playlist = com.pianopro.app.audio.PlaylistMode(pp.player)
    /** Partitura tal y como se importó: sin arreglos (para la playlist). */
    suspend fun loadOriginal(pieceId: String): Score = scores.load(piece(pieceId) ?: error("Canción no encontrada"))
    fun playPlaylist(songs: List<com.pianopro.app.audio.PlaylistSong>, restSeconds: Int) {
        player.stop()
        val fp = com.pianopro.app.ui.screens.FunPrefs
        playlist.start(viewModelScope, songs, restSeconds, shuffle = { fp.shuffle }, loop = { fp.loop }, virtuoso = { com.pianopro.app.ui.UiPrefs.virtuoso }) {
            if (output == Output.PIANO && midi.canSend.value) Output.PIANO else Output.ALTAVOZ
        }
    }

    // ---------------- volumen y modo ensayo
    private val prefs = app.getSharedPreferences("ajustes", android.content.Context.MODE_PRIVATE)
    init { UiPrefs.init(app); Arrangements.init(app); com.pianopro.app.debug.DebugLog.init(app); com.pianopro.app.ui.screens.FunPrefs.init(app); LastActivity.init(app); Recitals.init(app); AwayStore.init(app) }
    /** Volumen de lo que toca la app (10-100 %), por el altavoz y por el piano. */
    var volume by mutableStateOf(prefs.getFloat("volumen", 0.6f).also { pp.player.volume = it })
        private set
    /** Volumen general del piano (lo que tocas tú y lo que toca la app), por MIDI. */
    fun changePianoVolume(pct: Int) { UiPrefs.changePianoVolume(pct); if (UiPrefs.pianoVolumeOn) midi.masterVolume(UiPrefs.pianoVolume / 100f) }
    fun changePianoVolumeOn(on: Boolean) {
        UiPrefs.changePianoVolumeOn(on)
        midi.masterVolume(if (on) UiPrefs.pianoVolume / 100f else 1f)   // al desactivarlo, el piano vuelve a su volumen normal
    }
    fun changeVolume(v: Float) {
        val nv = v.coerceIn(0.1f, 1f)
        volume = nv; player.volume = nv
        prefs.edit().putFloat("volumen", nv).apply()
    }
    init {
        viewModelScope.launch {
            midi.canSend.collect { can ->
                output = if (can) Output.PIANO else Output.ALTAVOZ
                // Al conectar el piano, se le pone el volumen general elegido en la app
                if (can && UiPrefs.pianoVolumeOn) midi.masterVolume(UiPrefs.pianoVolume / 100f)
            }
        }
        viewModelScope.launch {
            androidx.compose.runtime.snapshotFlow { output }.collect { clicker.toPiano = it == Output.PIANO }
        }
    }
    val practice = com.pianopro.app.practice.PracticeController(pp.player, clicker, pp.midi, viewModelScope)

    // ---------------- recitales y modo concierto
    val stage = Stage(this, viewModelScope)

    /** Lo grabado en evaluaciones y recitales. */
    val takes = pp.takes

    // ---------------- evaluación
    var rec by mutableStateOf<RecState>(RecState.Idle)
    var lastResult by mutableStateOf<EvaluationResult?>(null)
    /** Recién evaluada: la pantalla de resultado la comenta en voz alta una vez (al abrirla del historial, no). */
    var sayResult = false
    var lastEvalHands by mutableStateOf(HandSelection.BOTH)
    /** Partitura evaluada (ya filtrada por manos) y lo que se tocó, para la pantalla de resultado. */
    var lastEvalScore by mutableStateOf<Score?>(null)
    var lastPerformance by mutableStateOf<Performance?>(null)
    var fromMemory by mutableStateOf(false)
    var metronomeOn by mutableStateOf(false)
    /** Velocidad del metrónomo (negras por minuto); se pone al tempo de cada obra al abrirla. */
    var metroBpm by mutableStateOf(80)
    private var metroKey: String? = null
    var metroDefault by mutableStateOf(80)

    fun initMetronome(key: String, defaultBpm: Double) {
        val d = Math.round(defaultBpm).toInt()
        if (metroKey != key) { metroKey = key; metroBpm = d }
        else metroBpm = com.pianopro.core.practice.metronomeAfter(metroBpm, metroDefault, d)
        metroDefault = d
    }
    fun changeMetronome(delta: Int) { metroBpm = (metroBpm + delta).coerceIn(30, 240) }
    fun startMetronome(beatsPerBar: Int) = metronome.start(viewModelScope, metroBpm.toDouble(), beatsPerBar)
    fun stopMetronome() = metronome.stop()
    /** El metrónomo libre está en marcha ahora (hay una tarjeta Metrónomo en pantalla y está encendido). */
    val metronomeRunning: Boolean get() = metronome.running
    private var recorder: PerformanceRecorder? = null
    private var follower: ScoreFollower? = null
    /** Por dónde va el alumno en la partitura mientras se le evalúa (en negras). */
    var followBeat by mutableStateOf<Double?>(null)
    private var listener: ((MidiIn) -> Unit)? = null
    private var t0Nanos = 0L
    private var lastEventNanos = 0L
    private var watchJob: Job? = null
    private var evalScore: Score? = null
    private var evalPiece: Piece? = null
    private var evalItemId: String = ""

    fun startRecording(p: Piece, itemId: String, score: Score) {
        stopRecording(cancel = true)
        player.stop()
        evalPiece = p; evalItemId = itemId; evalScore = score
        homeworkOutcome = null
        val r = PerformanceRecorder()
        recorder = r
        val fol = ScoreFollower(score.filterHands(hands))
        follower = fol
        followBeat = null   // el cursor aparece con tu primera nota y marca lo último que has tocado
        t0Nanos = 0L
        rec = RecState.Waiting
        startBand(score, com.pianopro.core.practice.BandEntry.entryBeat(score.filterHands(hands)))
        // «Lead sheet» de Piano moderno: se evalúa la melodía; lo que toques por debajo (tu acompañamiento) no cuenta
        val leadSplit = (p.source as? PieceSource.Pop)?.spec?.takeIf { it.lead }?.let { (score.notes.minOfOrNull { n -> n.pitch } ?: 60) - 2 }
        val l: (MidiIn) -> Unit = l@{ ev ->
            if (leadSplit != null && ((ev is MidiIn.NoteOn && ev.pitch < leadSplit) || (ev is MidiIn.NoteOff && ev.pitch < leadSplit))) return@l
            // El pedal pisado antes de la primera nota ya cuenta
            if (t0Nanos == 0L && ev is MidiIn.Control && ev.controller == 64) r.sustain(ev.value, 0.0)
            // Tu primera nota: empieza la evaluación y, si hay banda, para la cuenta y entra la banda en ese instante
            if (t0Nanos == 0L && ev is MidiIn.NoteOn && ev.velocity > 0) { t0Nanos = ev.timeNanos; enterBand() }
            if (t0Nanos != 0L) {
                val ms = (ev.timeNanos - t0Nanos) / 1e6
                when (ev) {
                    is MidiIn.NoteOn -> { r.noteOn(ev.pitch, ev.velocity, ms); if (ev.velocity > 0) fol.onNote(ev.pitch, ms) }
                    is MidiIn.NoteOff -> r.noteOff(ev.pitch, ms)
                    is MidiIn.Control -> if (ev.controller == 64) r.sustain(ev.value, ms)
                }
                lastEventNanos = System.nanoTime()
            }
        }
        listener = l
        midi.addListener(l)
        val target = scores.targetTempo(p, score)
        watchJob = viewModelScope.launch {
            while (isActive) {
                delay(100)
                if (t0Nanos != 0L) {
                    val secs = ((System.nanoTime() - t0Nanos) / 1e9).toInt()
                    val n = r.noteCount()
                    val st = RecState.Recording(n, secs)
                    if (rec != st) rec = st
                    fol.beat?.let { if (it != followBeat) followBeat = it }
                    val silence = (System.nanoTime() - lastEventNanos) / 1e6
                    if (fol.finished(silence, r.openCount(), n, target)) { finishRecording(); break }
                }
            }
        }
    }

    /**
     * «Banda»: si la partitura la trae (p. ej. la melodía mientras el alumno acompaña con acordes), el metrónomo marca el
     * pulso sin parar hasta que el alumno toca su primera nota; en ese instante se calla, empieza la evaluación y entra la
     * banda, alineada con su entrada (ver [com.pianopro.core.practice.BandEntry]). Esperar no cuenta: la nota no se pone hasta que entras.
     * Mientras tanto no suena otro metrónomo; si el alumno tiene puesto el suyo, tras la entrada sigue este, a la vez que la banda.
     */
    private var bandOn = false
    private var countJob: Job? = null
    @Volatile private var pendingBand: Score? = null
    private var bandClicks: List<com.pianopro.core.practice.BandEntry.Click> = emptyList()
    private var bandBeatQ = 1.0
    private fun startBand(score: Score, entry: Double) {
        if (score.backing.isEmpty()) return
        val beats = score.beatsPerMeasureNum
        val period = com.pianopro.core.practice.BandEntry.clickMs(score, entry)
        val beatQ = com.pianopro.core.practice.BandEntry.clickBeats(score)
        pendingBand = com.pianopro.core.practice.BandEntry.backingFrom(score, entry)
        bandClicks = com.pianopro.core.practice.BandEntry.clicksFrom(score, entry); bandBeatQ = beatQ
        bandOn = true
        clicker.take(MetroTurn.Owner.EXERCISE)
        countJob = viewModelScope.launch(Dispatchers.Default) {
            val t0 = System.nanoTime()
            var n = 0L
            while (isActive && pendingBand != null) {
                clicker.beat(MetroTurn.Owner.EXERCISE, n % beats == 0L, period, beatQ / 4.0)
                n++
                val target = t0 + (n * period * 1e6).toLong()
                while (isActive && pendingBand != null) {
                    val wait = (target - System.nanoTime()) / 1_000_000
                    if (wait <= 0) break
                    delay(minOf(wait, 5))
                }
            }
        }
    }
    /** Entrada del alumno: se acaba la cuenta y entra la banda. */
    private fun enterBand() {
        val s = pendingBand ?: return
        pendingBand = null
        countJob?.cancel()
        val t0 = System.nanoTime()
        val out = if (output == Output.PIANO && midi.canSend.value) Output.PIANO else Output.ALTAVOZ
        player.play(viewModelScope, REC_KEY, s, out, 1.0, fromZero = true)
        val clicks = bandClicks; val beatQ = bandBeatQ
        countJob = viewModelScope.launch(Dispatchers.Default) {
            clicks.forEachIndexed { i, c ->
                while (isActive) {
                    val wait = c.ms - (System.nanoTime() - t0) / 1e6
                    if (wait <= 0) break
                    delay(minOf(wait.toLong() + 1, 5L))
                }
                val period = clicks.getOrNull(i + 1)?.let { it.ms - c.ms } ?: 500.0
                if (isActive && metronomeOn) clicker.beat(MetroTurn.Owner.EXERCISE, c.accent, period, beatQ / 4.0)
            }
        }
    }
    private fun stopBand() {
        pendingBand = null
        countJob?.cancel(); countJob = null
        if (bandOn) { bandOn = false; clicker.release(MetroTurn.Owner.EXERCISE); player.stop() }
    }

    fun finishRecording() {
        val r = recorder ?: return
        val s = evalScore ?: return
        val p = evalPiece ?: return
        val itemId = evalItemId
        val endMs = if (t0Nanos == 0L) 0.0 else (System.nanoTime() - t0Nanos) / 1e6
        stopRecording(cancel = false)
        rec = RecState.Analyzing
        viewModelScope.launch {
            val perf = r.finish(endMs, fromMemory)
            val sel = hands
            // Los fallos del intento anterior de esta pieza: repetirlos en el mismo sitio no deja superarla
            val previous = if (Arrangements.isArranged(p)) emptyList() else store.currentUser?.history
                ?.lastOrNull { it.pieceId == p.id && it.itemId == itemId && it.manos == sel.etiqueta }?.fallos.orEmpty()
            val result = withContext(Dispatchers.Default) {
                val kind = kindOf(p, itemId)
                Evaluator.evaluate(s.filterHands(sel), perf, kind, scores.targetTempo(p, s), previous,
                    ease = com.pianopro.core.fingering.HandEase.of(s, store.currentUser?.hands))
            }
            // En piezas a dos manos, tocar una sola mano no cuenta para avanzar
            val handsOk = sel == HandSelection.BOTH || !(s.hasLeftHand && s.hasRightHand)
            val handsResult = if (handsOk) result else result.copy(superado = false, dominada = false,
                consejos = result.consejos + "Has evaluado solo la ${sel.etiqueta.lowercase()}. Para superar la pieza tócala con las dos manos.")
            // Un arreglo simplificado sirve para practicar, pero no cuenta para superar la pieza
            val finalResult = if (!Arrangements.isArranged(p)) handsResult
                else handsResult.copy(superado = false, dominada = false, consejos = handsResult.consejos + "Has tocado el arreglo ${Arrangements.describe(Arrangements.get(p.id))}. Para superar la pieza tócala sin arreglo.")
            lastResult = finalResult
            lastEvalHands = sel
            lastEvalScore = s.filterHands(sel)
            lastPerformance = perf
            if (perf.notes.isNotEmpty()) {
                val ts = System.currentTimeMillis()
                val file = takes.save(ts, perf)
                val before = store.currentUser
                addRecord(EvalRecord(itemId, p.id, p.title, ts, finalResult.nota, finalResult.superado,
                    finalResult.tempoTocado, finalResult.tempoObjetivo, sel.etiqueta,
                    if (kindOf(p, itemId) == EvalKind.PRIMERA_VISTA) "a ${Math.round(finalResult.tempoObjetivo)} negras/min, sin nota"
                        else "${finalResult.notasCorrectas}/${finalResult.notasEsperadas} notas · ${finalResult.calificacion}", file,
                    fallos = if (Arrangements.isArranged(p)) emptyList() else finalResult.sitiosFallo, dominada = finalResult.dominada,
                    dificultad = com.pianopro.core.eval.Exigencia.indice(s.filterHands(sel)),
                    arreglo = Arrangements.recordName(p),
                    arregloDominado = Arrangements.isArranged(p) && handsResult.superado))
                // Ejercicios a medida: aprender qué notas le cuestan al alumno
                before?.id?.let { uid -> composeLab.recordEvaluation(uid, s.filterHands(sel), finalResult) }
            }
            if (handsOk) checkHomework(p, s, 1..maxOf(1, s.totalMeasures()), perf)
            rec = RecState.Idle
            sayResult = true
            stack.removeAt(stack.lastIndex)
            stack += Screen.ResultS(p.id, itemId)
        }
    }

    // ---------------- deberes que se comprueban solos
    /** Cómo ha ido la última vuelta de unos deberes; [attempt] null = no los ha recorrido enteros; [again] = ya estaban hechos. */
    class HomeworkOutcome(val pieceId: String, val homework: com.pianopro.core.teaching.Homework, val attempt: com.pianopro.core.teaching.HomeworkAttempt?, val again: Boolean = false)
    var homeworkOutcome by mutableStateOf<HomeworkOutcome?>(null)
    /** Lo que mira el profesor en [Screen.HomeworkTakeS]. */
    class HomeworkTake(val student: String, val label: String, val task: com.pianopro.core.teaching.HomeworkTask, val attempt: com.pianopro.core.teaching.HomeworkAttempt)
    var homeworkTake by mutableStateOf<HomeworkTake?>(null)

    /** Deberes de esta pieza que la app puede comprobar, pendientes o hechos hace poco. Solo los del arreglo puesto (o los de la original): tocar otra versión no es lo que mandó el profesor. */
    fun homeworkOf(p: Piece): List<com.pianopro.core.teaching.Homework> {
        val playing = Arrangements.get(p.id)
        return allHomeworkOf(p).filter { it.task.isFor(playing) }
    }

    /** Los pendientes de esta pieza que se mandaron con otro arreglo que el que hay puesto: lo que se toque ahora no cuenta para ellos. */
    fun homeworkElsewhere(p: Piece): List<com.pianopro.core.teaching.Homework> {
        val playing = Arrangements.get(p.id)
        return allHomeworkOf(p).filter { isPending(it) && !it.task.isFor(playing) }
    }

    private fun allHomeworkOf(p: Piece): List<com.pianopro.core.teaching.Homework> {
        if (com.google.firebase.auth.FirebaseAuth.getInstance().currentUser == null) return emptyList()
        val user = store.currentUser ?: return emptyList()
        return pp.classroom.toCheck(user.id, p.id, user.funPieces.firstOrNull { "fun-${it.id}" == p.id }?.hash)
    }

    private fun isPending(h: com.pianopro.core.teaching.Homework) = com.pianopro.core.teaching.HomeworkCheck.pending(h, pp.classroom.logs.value[h.id])

    /** Una vuelta de los deberes que no cuenta: con «Pausa» ([paused]) o parada a medias. Se dice, pero no es un intento. */
    fun homeworkLost(p: Piece, score: Score, bars: IntRange, paused: Boolean) = viewModelScope.launch {
        if (homeworkOf(p).any { isPending(it) && com.pianopro.core.teaching.HomeworkCheck.bars(score, it.task) == bars })
            toast = if (paused) "Esa vuelta no cuenta para los deberes: has usado «Pausa»." else "Esa vuelta no cuenta para los deberes: la has parado a medias."
    }

    /** Comprueba si lo tocado ([bars] enteros, con todas las manos de la obra) son los deberes de esa pieza. */
    fun checkHomework(p: Piece, score: Score, bars: IntRange, perf: Performance) = viewModelScope.launch {
        // Los pendientes, al final: si el mismo pasaje está también hecho, lo que se dice es lo de los pendientes
        for (h in homeworkOf(p).sortedBy { isPending(it) }) {
            if (com.pianopro.core.teaching.HomeworkCheck.bars(score, h.task) != bars) continue
            val target = scores.targetTempo(h.task.pieceId?.let { piece(it) } ?: p, score)
            val at = System.currentTimeMillis()
            val again = !isPending(h)
            val a = withContext(Dispatchers.Default) {
                runCatching {
                    val passage = com.pianopro.core.teaching.HomeworkCheck.passage(score, bars)
                    com.pianopro.core.teaching.HomeworkCheck.judge(h.task, passage, perf, target, at, com.pianopro.core.fingering.HandEase.of(passage, store.currentUser?.hands))
                }.onFailure { com.pianopro.app.debug.DebugLog.log("deberes", "no se pudo comprobar: $it") }.getOrNull()
            }
            com.pianopro.app.debug.DebugLog.log("deberes", "compases $bars: " + (a?.let { "tempo=${it.tempo}/${it.target} fallos=${it.errors}/${it.notes} vale=${it.passed} ${it.why}" } ?: "no es un intento entero"))
            if (a != null) pp.classroom.attempt(h, a)
            homeworkOutcome = HomeworkOutcome(p.id, h, a, again)
            if (again) continue   // ya se celebró: la tarjeta lo cuenta sin más avisos
            // Ensayando, la tarjeta queda arriba, fuera de la vista: el motivo se dice también en un aviso
            if (a?.passed == true) toast = "¡Deberes hechos! Tu profesor lo verá."
            else if (current is Screen.PracticeS) toast = if (a == null) "Esa vuelta no cuenta para los deberes: hay que tocarlos del principio al final."
                else "Deberes, todavía no: ${a.why.joinToString("; ")}."
        }
    }

    // ---------------- grabaciones
    /** Vuelve a abrir una evaluación del historial: carga lo grabado y lo corrige de nuevo. */
    fun openRecording(r: EvalRecord) {
        val p = piece(r.pieceId) ?: run { toast = "Esta pieza ya no está disponible"; return }
        val f = r.grabacion
        if (f == null || !takes.exists(f)) { toast = "La grabación de esta evaluación ya no se guarda."; return }
        viewModelScope.launch {
            runCatching {
                val perf = takes.load(f) ?: error("no se puede leer")
                val kind = kindOf(p, r.itemId)
                // La lectura, a la velocidad que se eligió aquel día
                val s = loadScore(p).let { if (kind == EvalKind.PRIMERA_VISTA && r.tempoObjetivo > 0) it.atTempo(r.tempoObjetivo) else it }
                val sel = HandSelection.values().firstOrNull { it.etiqueta == r.manos } ?: HandSelection.BOTH
                val res = withContext(Dispatchers.Default) {
                    Evaluator.evaluate(s.filterHands(sel), perf, kind, scores.targetTempo(p, s), ease = com.pianopro.core.fingering.HandEase.of(s, store.currentUser?.hands))
                }
                val shown = res.copy(nota = r.nota, superado = r.superado, dominada = r.dominada, calificacion = Evaluator.calificacion(r.nota))
                // Si no se superó y al corregirla de nuevo no sale ningún motivo, se explica por qué no contó
                lastResult = if (r.superado || kind == EvalKind.PRIMERA_VISTA || res.motivosNoSuperado.isNotEmpty()) shown else {
                    val why = listOfNotNull(
                        if (sel != HandSelection.BOTH && s.hasLeftHand && s.hasRightHand)
                            "Has evaluado solo la ${sel.etiqueta.lowercase()}. Para superar la pieza tócala con las dos manos." else null,
                        if (r.arreglo != null) "Has tocado el arreglo de esta pieza. Para superarla tócala sin arreglo." else null)
                    if (why.isNotEmpty()) shown.copy(consejos = shown.consejos + why)
                    else shown.copy(motivosNoSuperado = listOf("Aquel día no contó para avanzar. Al corregirla de nuevo no queda ningún motivo a la vista: vuelve a evaluarla."))
                }
                lastEvalHands = sel; lastEvalScore = s.filterHands(sel); lastPerformance = perf
                sayResult = false
                homeworkOutcome = null
                go(Screen.ResultS(p.id, r.itemId))
            }.onFailure { toast = "No se pudo abrir la grabación: ${it.message}" }
        }
    }

    /** Reproduce lo que tocó el alumno tal cual, con sus tiempos y su pedal. [key] = qué toma es, para marcarla en la pantalla. */
    fun playPerformance(perf: Performance, key: String = REC_KEY): Job? {
        val s = perf.asPlayable() ?: return null
        val out = if (output == Output.PIANO && midi.canSend.value) Output.PIANO else Output.ALTAVOZ
        return player.play(viewModelScope, key, s, out, 1.0, writtenPedal = true)
    }

    // ---------------- escuchar tu evolución
    private var takesJob: Job? = null
    /** Toca unas tomas, una detrás de otra («Antes y ahora»). Cada una suena con [takeKey] como clave. */
    fun playTakes(files: List<String>) {
        stopTakes()
        takesJob = viewModelScope.launch {
            for ((i, f) in files.withIndex()) {
                val perf = takes.load(f) ?: run { toast = "Esta grabación ya no está en la tablet."; return@launch }
                if (i > 0) delay(1500)
                val job = playPerformance(perf, takeKey(f)) ?: continue
                job.join()
                if (job.isCancelled) return@launch   // se ha parado a mano: no se sigue con la otra
            }
        }
    }
    fun stopTakes() { takesJob?.cancel(); takesJob = null; player.stop() }
    fun takeKey(file: String) = "toma-$file"

    /** Aviso de unidad completada o de lección de hoy terminada, pendiente de mostrar (ver [com.pianopro.core.progress.DayEnd]). */
    var dayEnd by mutableStateOf<com.pianopro.core.progress.DayEnd?>(null)

    /** Guarda una evaluación y avisa si con ella se acaba la unidad o la lección de hoy. */
    fun addRecord(r: EvalRecord) {
        val before = store.currentUser
        store.addRecord(r)
        // Tocarla entera y superarla también comprueba sus tramos
        if (r.superado || r.arregloDominado) runCatching { piece(r.pieceId)?.let { TramoStore.passed(getApplication<Application>(), before?.id, Arrangements.progressKey(it)) } }
        checkDayEnd(before, r)
    }

    private fun checkDayEnd(before: com.pianopro.core.progress.UserProfile?, r: EvalRecord) {
        val after = store.currentUser ?: return
        // En plena prueba de nivel no se avisa. Del modo diversión solo cuentan las canciones tocadas como pide un ejercicio del curso
        if (before == null || r.itemId == FUN_ITEM && !r.pieceId.startsWith("mysong~") && !r.pieceId.startsWith(com.pianopro.core.progress.AppSongs.PREFIX)) return
        val today = startOfToday()
        viewModelScope.launch {
            dayEnd = runCatching {
                com.pianopro.core.progress.DayEnd.check(before, after, r.itemId) ?: com.pianopro.core.progress.DayEnd.courses(after, r.itemId).filter { it.id !in after.placement }.firstNotNullOfOrNull { c ->
                    measurePieces(c)
                    withContext(Dispatchers.Default) {
                        // Los mismos datos para antes y después: solo cambia lo que se acaba de tocar
                        val now = System.currentTimeMillis()
                        val study = dailyStudy(c.id); val times = sessionTimes(after); val seen = LastActivity.classSeen(after.id)
                        com.pianopro.core.progress.DayEnd.check(before, after, c, today, com.pianopro.core.progress.SessionPlanner.unitDays(after, c, now, today, study, times)) {
                            com.pianopro.core.progress.SessionPlanner.plan(it, c, now, today, seen, study, times)
                        }
                    }
                }
            }.getOrNull() ?: return@launch
        }
    }

    /** Quita las pantallas del ejercicio que se acaba de hacer. */
    private fun leaveExercise() {
        while (stack.size > 1 && (current is Screen.ResultS || current is Screen.PieceS || current is Screen.ItemS || current is Screen.EvaluateS || current is Screen.PracticeS)) if (!back()) break
    }

    /** «Seguir»: lo que falta de la sesión de hoy o, si ya está hecha, lo siguiente (una unidad nueva empieza por su clase). */
    fun keepGoing() {
        val d = dayEnd ?: return
        dayEnd = null
        val c = d.course
        if (c != null && d.left.isNotEmpty()) {
            leaveExercise()
            if (current != Screen.SessionS(c.id)) go(Screen.SessionS(c.id))
            return
        }
        val (step, item) = d.next ?: return
        leaveExercise()
        val lesson = NextStep.lessonScreen(step)
        if (current != lesson) { if (current is Screen.UnitS || current is Screen.StepS) back(); go(lesson) }
        if (d.unit == null) go(item.options.singleOrNull()?.let { Screen.PieceS(it.id, item.id) } ?: Screen.ItemS(item.id))
    }

    /** «No, pasar a la siguiente lección»: abre la lección siguiente; si de hoy solo quedan repasos, la sesión, que empieza por ellos. */
    fun skipOptionals() {
        val d = dayEnd ?: return
        if (d.onlyReviewsLeft) { keepGoing(); return }
        dayEnd = null
        val (step, _) = d.next ?: return
        NextStep.leaveLesson(this)
        go(NextStep.lessonScreen(step))
    }

    /** «Sí, realizar los opcionales»: abre el primero; los demás van saliendo con «Al siguiente». */
    fun doOptionals() {
        val d = dayEnd ?: return
        dayEnd = null
        val step = d.unit ?: return
        NextStep.openOptional(this, step, d.optionals.firstOrNull() ?: return)
    }

    /** «Repetir»: abre lo que ha salido justo. */
    fun repeatAdvised() {
        val (item, pieceId) = dayEnd?.advice?.repeat ?: return
        dayEnd = null
        leaveExercise()
        go(Screen.PieceS(pieceId, item.id))
    }

    /** «Terminar por hoy»: vuelve a la pantalla principal. */
    fun endForToday() { dayEnd = null; home() }

    fun stopRecording(cancel: Boolean) {
        stopBand()
        followBeat = null; follower = null
        watchJob?.cancel(); watchJob = null
        listener?.let { midi.removeListener(it) }; listener = null
        if (cancel) stage.stop()   // al cambiar de pantalla también se acaba el recital
        if (cancel) { recorder = null; if (rec != RecState.Analyzing) rec = RecState.Idle }
    }

    /** Siguiente elemento recomendado tras una evaluación (del método de enseñanza si [itemId] es de uno, si no del programa). */
    fun nextRecommendation(itemId: String? = null): Pair<String, Screen>? {
        val calc = calculator() ?: return null
        val method = itemId?.let { com.pianopro.core.curriculum.MethodsData.methodOfItem(it) }
        val unitCourse = itemId?.let { com.pianopro.core.curriculum.UnitCourses.courseOfItem(it) }
        val (step, item) = (when {
            unitCourse != null -> calc.unitCourseNext(unitCourse)
            method != null -> calc.methodNext(method)
            else -> calc.nextItem()
        }) ?: return null
        return "${step.title}: ${item.title}" to itemScreen(item)
    }

    fun itemScreen(item: Item): Screen {
        val single = item.options.singleOrNull()
        return if (item.kind == ItemKind.TECNICA && single != null) Screen.PieceS(single.id, item.id) else Screen.ItemS(item.id)
    }

    // ---------------- modo diversión

    /** Importa un MIDI/MusicXML al modo diversión; devuelve el id de la canción creada (o null si falla). */
    fun importFun(name: String, bytes: ByteArray, forcedTitle: String? = null): String? {
        // La misma canción (mismo fichero) no se guarda dos veces: se usa la que ya había
        store.findFunByHash(com.pianopro.app.data.AppStore.hashOf(bytes))?.let {
            lastImportDuplicate = true
            toast = "«${it.title}» ya estaba en tu Modo diversión."
            return it.id
        }
        lastImportDuplicate = false
        try {
            val score = ScoreRepository.parseFile(bytes, name.lowercase(), name)
            val ext = when {
                String(bytes, 0, minOf(4, bytes.size), Charsets.ISO_8859_1).let { it == "MThd" || it == "RIFF" } -> "mid"
                com.pianopro.core.musicxml.MscxReader.looksLikeMuseScore(bytes) -> if (bytes[0] == 'P'.code.toByte()) "mscz" else "mscx"
                bytes.size > 1 && bytes[0] == 'P'.code.toByte() -> "mxl"
                else -> "musicxml"
            }
            val title = forcedTitle ?: (if (score.title != name) score.title else null) ?: name.substringBeforeLast('.')
            val fp = store.addFunPiece(title, bytes, ext, null)
            toast = "«$title» añadida (${score.notes.size} notas)."
            return fp.id
        } catch (e: Exception) {
            toast = "No se pudo leer el fichero: ${e.message}"
            return null
        }
    }

    /** true si la última [importFun] encontró la canción ya guardada (no añadió nada). */
    var lastImportDuplicate = false; private set

    /**
     * Importa varias canciones de golpe y resume el resultado en un solo aviso. [titles] (opcional) da el título de cada una.
     * Devuelve los ids en el mismo orden (null en las que no se pudieron leer); las repetidas dan el id de la que ya había.
     */
    fun importFunMany(files: List<Pair<String, ByteArray>>, titles: List<String?>? = null): List<String?> {
        val failed = ArrayList<String>()
        var ok = 0; var dup = 0
        val ids = files.mapIndexed { i, (name, bytes) ->
            val id = importFun(name, bytes, titles?.getOrNull(i))
            when { id == null -> failed += name; lastImportDuplicate -> dup++; else -> ok++ }
            id
        }
        toast = buildString {
            append(if (ok == 1) "1 canción añadida." else "$ok canciones añadidas.")
            if (dup > 0) append(if (dup == 1) " 1 ya la tenías." else " $dup ya las tenías.")
            if (failed.isNotEmpty()) append(" No se pudieron leer: ${failed.joinToString(", ")}.")
        }
        return ids
    }

    override fun onCleared() { if (com.pianopro.app.data.CloudSync.ready === atHome) com.pianopro.app.data.CloudSync.ready = null; clock.stop(); stage.stop(); playlist.stop(); player.stop(); metronome.stop(); super.onCleared() }

    companion object { const val FUN_ITEM = "fun"; const val REC_KEY = "grabacion" }
}
