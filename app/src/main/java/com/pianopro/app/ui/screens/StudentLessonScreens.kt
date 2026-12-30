package com.pianopro.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pianopro.app.PianoProApp
import com.pianopro.app.audio.Output
import com.pianopro.app.midi.MidiIn
import com.pianopro.app.social.ClassLink
import com.pianopro.app.social.ClassSync
import com.pianopro.app.ui.BadRed
import com.pianopro.app.ui.GradeBadge
import com.pianopro.app.ui.GroupTitle
import com.pianopro.app.ui.Label
import com.pianopro.app.ui.LastActivity
import com.pianopro.app.ui.MainViewModel
import com.pianopro.app.ui.Navy
import com.pianopro.app.ui.OkGreen
import com.pianopro.app.ui.PScaffold
import com.pianopro.app.ui.Progress
import com.pianopro.app.ui.Screen
import com.pianopro.app.ui.SectionCard
import com.pianopro.app.ui.SheetMusic
import com.pianopro.core.curriculum.Item
import com.pianopro.core.curriculum.ItemKind
import com.pianopro.core.curriculum.Piece
import com.pianopro.core.curriculum.PieceSource
import com.pianopro.core.curriculum.Step
import com.pianopro.core.curriculum.UnitCourses
import com.pianopro.core.curriculum.stageBase
import com.pianopro.core.eval.ScoreFollower
import com.pianopro.core.model.HandSelection
import com.pianopro.core.model.Score
import com.pianopro.core.progress.Lessons
import com.pianopro.core.teaching.Bars
import com.pianopro.core.teaching.CourseLine
import com.pianopro.core.teaching.ExerciseNotice
import com.pianopro.core.teaching.ExerciseState
import com.pianopro.core.teaching.HomeworkTask
import com.pianopro.core.teaching.StudentLessons
import com.pianopro.core.teaching.StudentReport

/*
 * Vista de profesor: las lecciones de un alumno, como las ve él. Son pantallas aparte de las del curso propio, y por eso nada de
 * lo que se hace en ellas cuenta para el profesor: ni notas, ni minutos (PracticeClock), ni «Retomar», ni lecciones abiertas.
 */

private val Soft = Color(0xFF5A6270)

/** Lo común a las tres pantallas: el permiso, de quién es la lección y si las dos tablets llevan la misma versión. */
@Composable
private fun StudentView(vm: MainViewModel, uid: String, title: String, content: @Composable ColumnScope.(ClassLink, StudentReport?) -> Unit) {
    val app = LocalContext.current.applicationContext as PianoProApp
    val students by app.classroom.students.collectAsStateWithLifecycle()
    val link = students.firstOrNull { it.uid == uid && it.active }
    PScaffold(vm, title) {
        // Al entrar desde un aviso, la lista de alumnos tarda un momento en llegar
        if (link == null) { Text(if (students.isEmpty()) "Buscando a tu alumno… Si no aparece, es que ahora no tienes permiso para ver su progreso." else "Ahora mismo no tienes permiso para ver su progreso."); return@PScaffold }
        val report by remember(uid) { app.classroom.report(uid) }.collectAsState(null)
        SectionCard(container = MaterialTheme.colorScheme.secondaryContainer) {
            Text("Viendo la lección de ${link.name}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Navy)
            Text("Nada de lo que hagas aquí cuenta en tu curso.", style = MaterialTheme.typography.bodySmall)
            val mine = remember { ClassSync.appVersion(app) }
            report?.let { r ->
                if (r.app != mine) Text("${link.name} tiene otra versión de PianoPRO: puede que alguna lección no sea igual en las dos tablets" +
                    (if (r.app == null) ", y aquí no se ve cómo lleva cada ejercicio" else "") + ". Actualizad las dos.", style = MaterialTheme.typography.bodySmall, color = BadRed)
            } ?: Text("Esperando los datos de ${link.name}…", style = MaterialTheme.typography.bodySmall)
        }
        content(link, report)
    }
}

/** El curso de [step] en el resumen del alumno; si no lo ha empezado, sin nada hecho. */
private fun lessonsOf(r: StudentReport?, step: Step): StudentLessons =
    StudentLessons(r?.courses?.firstOrNull { c -> StudentLessons.steps(c.id).any { it.id == step.id } } ?: CourseLine(step.courseId, "", "", 0.0))

/** El alumno todavía no puede abrir esa pieza de un curso. */
internal fun closedFor(r: StudentReport, itemId: String, pieceId: String): Boolean {
    val step = StudentLessons.stepOf(itemId) ?: return false
    val item = step.items.firstOrNull { it.id == itemId } ?: return false
    return lessonsOf(r, step).closed(step, item, pieceId)
}

/** El aplazamiento de un ejercicio que el alumno sigue sin superar. */
private fun pendingNotice(r: StudentReport?, itemId: String): ExerciseNotice? = r?.notices?.firstOrNull { it.itemId == itemId && it.resolvedAt == null }

@Composable
private fun StateMark(state: ExerciseState, best: Double?) = when (state) {
    ExerciseState.DONE, ExerciseState.PLACED -> Icon(Icons.Filled.CheckCircle, "Superado", tint = OkGreen)
    else -> GradeBadge(best)
}

/** Cómo lo lleva, en una línea. */
private fun stateText(v: StudentLessons, step: Step, item: Item, notice: ExerciseNotice?): String? {
    val l = v.of(item)
    val state = when (v.state(step, item)) {
        ExerciseState.DONE -> "Superado"
        ExerciseState.PLACED -> "Superado en la prueba de nivel"
        ExerciseState.OPEN -> if (notice != null) "Aplazado: ${notice.label.lowercase()}" else if ((l?.tries ?: 0) > 0) "Pendiente" else "Sin evaluar"
        ExerciseState.CLOSED -> "Todavía no lo tiene abierto"
        ExerciseState.UNKNOWN -> return null
    }
    val tries = l?.tries ?: 0
    return listOfNotNull(state, if (tries > 0) tries(tries) else null, l?.lastAt?.let { "el último, ${LastActivity.whenLabel(it)}" },
        if (l != null && l.passed.isNotEmpty()) if (item.kind == ItemKind.REPASO_UNIDAD) "${l.passed.size} ${if (l.passed.size == 1) "día hecho" else "días hechos"}" else "superadas ${l.passed.size} de ${item.required}" else null).joinToString(" · ")
}

// ------------------------------------------------------------------ el curso
/** Todas las lecciones del curso del alumno, para mirar las anteriores y preparar las siguientes. */
@Composable
fun StudentCourseScreen(vm: MainViewModel, uid: String, courseId: String) {
    val steps = remember(courseId) { StudentLessons.steps(courseId) }
    StudentView(vm, uid, LastActivity.ownerTitle(courseId)) { _, r ->
        val v = remember(r, courseId) { StudentLessons(r?.courses?.firstOrNull { it.id == courseId } ?: CourseLine(courseId, "", "", 0.0)) }
        val levels = remember(courseId) { UnitCourses.course(courseId)?.levels?.map { l -> "Nivel ${l.number} · ${l.title}" to l.units.map { it.step } } ?: listOf("Lecciones" to steps) }
        if (steps.isEmpty()) Text("Este curso no está en tu versión de PianoPRO.")
        for ((title, list) in levels) {
            GroupTitle(title)
            for (s in list) {
                val now = s.id == v.current?.id
                val (done, all) = v.count(s)
                SectionCard(onClick = { vm.go(Screen.StudentLessonS(uid, s.id)) }, container = if (now) MaterialTheme.colorScheme.secondaryContainer else Color.White) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(StudentLessons.heading(s), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        if (now) Text("Va por aquí", color = Navy, fontWeight = FontWeight.Bold)
                        else if (v.known && all > 0 && done == all) Icon(Icons.Filled.CheckCircle, "Completada", tint = OkGreen)
                    }
                    Text(s.description, style = MaterialTheme.typography.bodySmall)
                    if (v.known && done in 1 until all) Text("Superados: $done de $all", style = MaterialTheme.typography.bodySmall, color = Soft)
                }
            }
        }
    }
}

// ------------------------------------------------------------------ una lección
/** La lección como la ve el alumno (la clase y los ejercicios), con cómo lleva cada uno. */
@Composable
fun StudentLessonScreen(vm: MainViewModel, uid: String, stepId: String) {
    val step = remember(stepId) { StudentLessons.steps(stepId.substringBeforeLast("-p")).firstOrNull { it.id == stepId } ?: com.pianopro.core.curriculum.CurriculumData.allSteps.firstOrNull { it.id == stepId } }
    StudentView(vm, uid, step?.let { StudentLessons.heading(it) } ?: "Lección") { link, r ->
        if (step == null) { Text("Esta lección no está en tu versión de PianoPRO. Actualízala para verla."); return@StudentView }
        val v = remember(r, stepId) { lessonsOf(r, step) }
        val unit = UnitCourses.unit(stepId)
        Label(LastActivity.ownerTitle(step.courseId))
        Text(step.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Navy)
        if (v.known) {
            val (done, all) = v.count(step)
            if (all > 0) Progress(done.toDouble() / all)
            Text((if (v.current?.id == stepId) "${link.name} va por aquí · " else "") + "$done de $all ejercicios superados", style = MaterialTheme.typography.bodySmall)
        }
        GroupTitle("Ejercicios")
        step.items.forEachIndexed { i, item ->
            val state = v.state(step, item)
            val notice = pendingNotice(r, item.id)
            SectionCard(onClick = { vm.go(Screen.StudentExerciseS(uid, item.id)) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Label("${i + 1}. ${item.kind.etiqueta}" + if (item.optional) " · opcional" else "")
                        Text(item.title, style = MaterialTheme.typography.titleSmall)
                        item.note?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Color.Gray) }
                    }
                    StateMark(state, v.of(item)?.best)
                }
                stateText(v, step, item, notice)?.let { Text(it, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = if (state == ExerciseState.CLOSED) Color.Gray else Navy) }
                notice?.comment?.takeIf { it.isNotBlank() }?.let { Text("«$it»", style = MaterialTheme.typography.bodySmall) }
            }
        }
        if (unit != null) {
            SectionCard { Label("Al terminar sabrá"); for (g in unit.lesson.goals) Text("• $g") }
            LessonClass(vm, unit.lesson)
            unit.lesson.after?.let { SectionCard { Label("Y después"); Text(it) } }
        }
        val i = v.steps.indexOfFirst { it.id == stepId }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            v.steps.getOrNull(i - 1)?.let { p -> OutlinedButton(onClick = { vm.back(); vm.go(Screen.StudentLessonS(uid, p.id)) }, modifier = Modifier.weight(1f)) { Text("◀ La anterior") } }
            if (i >= 0) v.steps.getOrNull(i + 1)?.let { n -> OutlinedButton(onClick = { vm.back(); vm.go(Screen.StudentLessonS(uid, n.id)) }, modifier = Modifier.weight(1f)) { Text("La siguiente ▶") } }
        }
        OutlinedButton(onClick = { val s = Screen.StudentCourseS(uid, step.courseId); if (vm.stack.getOrNull(vm.stack.lastIndex - 1) == s) vm.back() else vm.go(s) },
            modifier = Modifier.fillMaxWidth()) { Text("Ver todas las lecciones del curso") }
    }
}

// ------------------------------------------------------------------ un ejercicio
/** Un ejercicio del alumno: cómo lo lleva, su partitura para escucharla o tocarla, y mandarlo como deberes. */
@Composable
fun StudentExerciseScreen(vm: MainViewModel, uid: String, itemId: String, pieceId: String?) {
    val app = LocalContext.current.applicationContext as PianoProApp
    val step = remember(itemId) { StudentLessons.stepOf(itemId) }
    val item = step?.items?.firstOrNull { it.id == itemId }
    var sending by remember { mutableStateOf<HomeworkTask?>(null) }
    var chosen by rememberSaveable(itemId) { mutableStateOf(pieceId) }
    StudentView(vm, uid, item?.title ?: "Ejercicio") { link, r ->
        if (step == null || item == null) { Text("Este ejercicio no está en tu versión de PianoPRO. Actualízala para verlo."); return@StudentView }
        val v = remember(r, itemId) { lessonsOf(r, step) }
        Text("${StudentLessons.heading(step)} · ejercicio ${Lessons.exerciseNumber(step, item)}", style = MaterialTheme.typography.bodyMedium, color = Soft)
        // Lo que tiene a medias o, si no hay nada, lo primero
        val piece = item.options.firstOrNull { it.id == chosen }
            ?: item.options.firstOrNull { Lessons.sequential(item) && it.id !in v.of(item)?.passed.orEmpty() } ?: item.options.firstOrNull()
        SectionCard {
            val notice = pendingNotice(r, item.id)
            Label("Cómo lo lleva ${link.name}")
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stateText(v, step, item, notice) ?: "No se sabe todavía.", Modifier.weight(1f), fontWeight = FontWeight.Bold)
                StateMark(v.state(step, item), v.of(item)?.best)
            }
            notice?.let { Text((if (it.comment.isBlank()) "Lo aplazó" else "Escribió: «${it.comment}»") + " · ${LastActivity.whenLabel(it.at)}") }
            val ids = item.options.map { stageBase(it.id) }.toSet()
            for (p in r?.pieces.orEmpty()) if (stageBase(p.pieceId) in ids && p.bars.isNotEmpty())
                Text("Tropieza en ${if (p.bars.size == 1) "el" else "los"} ${Bars.text(p.bars)}" + (if (item.options.size > 1) " de «${p.title}»." else "."))
        }
        val evals = r?.evals.orEmpty().filter { e -> item.options.any { stageBase(it.id) == stageBase(e.pieceId) } }
        if (evals.isNotEmpty()) SectionCard {
            var all by rememberSaveable(itemId) { mutableStateOf(false) }
            Label("Sus evaluaciones")
            for (e in if (all) evals else evals.take(3)) EvalRow(e, title = item.options.size > 1)
            if (evals.size > 3) androidx.compose.material3.TextButton(onClick = { all = !all }) { Text(if (all) "Ver menos" else "Ver todas (${evals.size})") }
        }
        item.note?.let { Text(it) }
        if (piece == null) { Text(if (item.kind == ItemKind.REPASO_UNIDAD) "Son unos ${item.required} días de repaso, hasta cinco si algo no sale. Cada día la app elige obras, técnica, lectura y oído que ya superó, empezando por lo que más flojea, y algo nuevo del mismo nivel." else if (item.kind == ItemKind.REPASO) "Es un repaso: vuelve a tocar obras del curso que ya superó." else "Este ejercicio no tiene partitura."); return@StudentView }
        if (item.options.size > 1) SectionCard {
            Label(if (Lessons.sequential(item)) "Se tocan todas, en este orden" else "Tiene que elegir ${item.required}")
            for (p in item.options) Row(Modifier.fillMaxWidth().clickable { vm.stop(); chosen = p.id }, verticalAlignment = Alignment.CenterVertically) {
                RadioButton(selected = p.id == piece.id, onClick = { vm.stop(); chosen = p.id })
                Text(p.title, Modifier.weight(1f))
                if (p.id in v.of(item)?.passed.orEmpty()) Icon(Icons.Filled.CheckCircle, "Superada", tint = OkGreen)
            }
        }
        piece.aviso?.let { Text("ℹ️ $it", style = MaterialTheme.typography.bodySmall) }
        val noScore = piece.source is PieceSource.Oido || item.kind == ItemKind.TU_CANCION
        Button(onClick = { sending = HomeworkTask(piece.title, pieceId = piece.id, itemId = item.id) }, modifier = Modifier.fillMaxWidth().height(50.dp)) { Text("Mandar como deberes") }
        if (v.closed(step, item, piece.id)) Text("${link.name} todavía no puede abrirlo: si se lo mandas, podrá tocarlo cuando llegue a él.", style = MaterialTheme.typography.bodySmall, color = Soft)
        when {
            item.kind == ItemKind.TU_CANCION -> Text("${link.name} lo toca con una canción que elige, así que no hay una partitura fija.")
            piece.source is PieceSource.Oido -> EarSummary(piece)
            else -> ExerciseScore(vm, piece)
        }
        sending?.let { start ->
            HomeworkDialog(vm, link.name, null, start, { sending = null }, checks = !noScore) { task, song -> sending = null; sendHomework(vm, app, link, task, song) }
        }
    }
}

/** Un ejercicio de oído no tiene partitura: qué se le pregunta. */
@Composable
private fun EarSummary(piece: Piece) {
    val spec = (piece.source as PieceSource.Oido).spec
    SectionCard {
        Label("Ejercicio de oído")
        Text(spec.kind.label, fontWeight = FontWeight.Bold)
        Text("${spec.rounds} preguntas al azar; lo supera con ${spec.pass} aciertos.")
    }
}

/** La partitura para el profesor: se oye y, al tocarla en el piano, el cursor le sigue. No se evalúa ni se guarda nada. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExerciseScore(vm: MainViewModel, piece: Piece) {
    var score by remember(piece.id) { mutableStateOf<Score?>(null) }
    var error by remember(piece.id) { mutableStateOf<String?>(null) }
    var attempt by remember(piece.id) { mutableIntStateOf(0) }
    LaunchedEffect(piece.id, attempt) {
        error = null
        try { score = vm.scores.load(piece) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { error = e.message ?: e.toString() }
    }
    val s = score
    if (s == null) {
        if (error == null) CircularProgressIndicator()
        else SectionCard {
            Text("No se pudo cargar la partitura: $error", color = BadRed)
            if (piece.source is PieceSource.Mutopia) Text("La primera vez hace falta internet para descargarla.", style = MaterialTheme.typography.bodySmall)
            Button(onClick = { attempt++ }) { Text("Reintentar") }
        }
        return
    }
    val target = vm.scores.targetTempo(piece, s)
    val state by vm.player.state.collectAsStateWithLifecycle()
    val canSend by vm.midi.canSend.collectAsStateWithLifecycle()
    val connected by vm.midi.connected.collectAsStateWithLifecycle()
    val playing = state.playing && state.pieceKey == piece.id
    val twoHands = s.hasLeftHand && s.hasRightHand
    LaunchedEffect(piece.id) { if (!twoHands) vm.hands = HandSelection.BOTH }

    // Al tocar, el cursor va por donde va el profesor; tras acabar o parar un rato, empieza otra vez por el principio
    var beat by remember(piece.id) { mutableStateOf<Double?>(null) }
    DisposableEffect(piece.id, s, vm.hands) {
        val part = s.filterHands(vm.hands)
        var follower = ScoreFollower(part)
        var t0 = 0L; var last = 0L
        val l: (MidiIn) -> Unit = { ev ->
            if (ev is MidiIn.NoteOn && ev.velocity > 0 && !vm.player.state.value.playing) {
                val quiet = (ev.timeNanos - last) / 1e9
                if (last == 0L || quiet > 8 || follower.reachedEnd && quiet > 1.5) { follower = ScoreFollower(part); t0 = ev.timeNanos }
                last = ev.timeNanos
                follower.onNote(ev.pitch, (ev.timeNanos - t0) / 1e6)
                beat = follower.beat
            }
        }
        vm.midi.addListener(l)
        onDispose { vm.midi.removeListener(l); beat = null }
    }

    SectionCard {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = {
                if (playing) vm.stop() else {
                    beat = null
                    vm.play(piece, if (target < s.baseTempo) s.copy(tempos = s.tempos.map { it.copy(bpm = it.bpm * target / s.baseTempo) }) else s)
                }
            }) { Text(if (playing) "■ Parar" else "▶ Escuchar") }
            FilterChip(selected = vm.output == Output.ALTAVOZ || !canSend, onClick = { vm.stop(); vm.output = Output.ALTAVOZ }, label = { Text("Por la tablet") })
            if (canSend) FilterChip(selected = vm.output == Output.PIANO, onClick = { vm.stop(); vm.output = Output.PIANO }, label = { Text("Por mi piano") })
            if (twoHands) for (h in HandSelection.values()) FilterChip(selected = vm.hands == h, onClick = { vm.stop(); vm.hands = h }, label = { Text(h.etiqueta) })
        }
        Text(if (connected != null) "Tócala en tu piano y el cursor te sigue. No se evalúa ni se guarda." else "Si conectas el piano, puedes tocarla aquí y el cursor te sigue.",
            style = MaterialTheme.typography.bodySmall, color = Soft)
    }
    SheetMusic(s, cursorBeat = if (playing) state.beat else beat)
    Text("Compás ${s.beatsPerMeasureNum}/${s.beatUnit} · ${s.totalMeasures()} compases · ${Math.round(target)} negras/min", style = MaterialTheme.typography.bodySmall)
}
