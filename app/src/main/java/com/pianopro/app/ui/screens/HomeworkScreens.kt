package com.pianopro.app.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pianopro.app.PianoProApp
import com.pianopro.app.audio.Output
import com.pianopro.app.ui.BadRed
import com.pianopro.app.ui.Label
import com.pianopro.app.ui.LastActivity
import com.pianopro.app.ui.MainViewModel
import com.pianopro.app.ui.Navy
import com.pianopro.app.ui.OkGreen
import com.pianopro.app.ui.PScaffold
import com.pianopro.app.ui.Screen
import com.pianopro.app.ui.SectionCard
import com.pianopro.app.ui.SheetMusic
import com.pianopro.core.compose.MidiWriter
import com.pianopro.core.curriculum.Piece
import com.pianopro.core.eval.EvalMarks
import com.pianopro.core.eval.EvaluationResult
import com.pianopro.core.eval.NoteStatus
import com.pianopro.core.eval.Performance
import com.pianopro.core.eval.PlayedStatus
import com.pianopro.core.model.Score
import com.pianopro.core.teaching.Bars
import com.pianopro.core.teaching.HomeworkAttempt
import com.pianopro.core.teaching.HomeworkCheck
import com.pianopro.core.teaching.HomeworkLog
import com.pianopro.core.teaching.HomeworkTask
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val Soft = Color(0xFF5A6270)
private fun mistakes(n: Int) = when (n) { 0 -> "sin fallos"; 1 -> "1 fallo"; else -> "$n fallos" }

// ------------------------------------------------------------------ el alumno, en Ensayar
/**
 * Deberes de la obra que se ensaya: qué hay que tocar para que cuenten, un botón para hacerlo y cómo ha ido el último intento.
 * Los hechos hace poco salen debajo, más discretos: lo que se toque sigue llegando al profesor, y el alumno tiene que saberlo.
 */
@Composable
fun HomeworkPracticeCard(vm: MainViewModel, piece: Piece, score: Score, playing: Boolean, connected: Boolean, onStart: (IntRange) -> Unit) {
    if (com.google.firebase.auth.FirebaseAuth.getInstance().currentUser == null) return
    val room = (LocalContext.current.applicationContext as PianoProApp).classroom
    // Se leen para que la tarjeta se ponga al día al llegar unos deberes, al darlos por hechos o al cambiar el permiso
    val homework by room.homework.collectAsStateWithLifecycle()
    val logs by room.logs.collectAsStateWithLifecycle()
    val shared by room.shared.collectAsStateWithLifecycle()
    val teachers by room.teachers.collectAsStateWithLifecycle()
    val hears by room.sharesTakes.collectAsStateWithLifecycle()
    val arr = com.pianopro.app.ui.Arrangements.get(piece.id)
    val (pending, done) = remember(homework, logs, shared, piece.id, arr) { vm.homeworkOf(piece).partition { HomeworkCheck.pending(it, logs[it.id]) } }
    val outcome = vm.homeworkOutcome?.takeIf { it.pieceId == piece.id }
    DisposableEffect(piece.id) { onDispose { vm.homeworkOutcome = null } }
    // Con otra versión puesta, lo que se toque no cuenta: se dice y se cambia con un botón
    if (!playing) for (h in remember(homework, logs, shared, piece.id, arr) { vm.homeworkElsewhere(piece) }) SectionCard {
        Label("Deberes de ${teachers.firstOrNull { it.uid == h.teacher }?.name ?: "tu profesor"}")
        Text("Son ${versionOf(h.task) ?: "con la obra original"}, y ahora tienes puesta otra versión: lo que toques así no cuenta.")
        if (h.task.version != null) OutlinedButton(onClick = { useVersionOf(vm, piece.id, h.task) }) { Text("Poner la de los deberes") }
    }
    for (h in pending) {
        val t = h.task
        val teacher = teachers.firstOrNull { it.uid == h.teacher }?.name ?: "Tu profesor"
        val bars = remember(score, t) { HomeworkCheck.bars(score, t) }
        val target = vm.scores.targetTempo(t.pieceId?.let { vm.piece(it) } ?: piece, score)
        val notes = remember(score, bars) { HomeworkCheck.passage(score, bars).notes.size }
        val tries = logs[h.id]?.tries ?: 0
        SectionCard(container = MaterialTheme.colorScheme.secondaryContainer) {
            Label("Deberes de $teacher")
            Text(passageText(t).replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Navy)
            if (!playing) {
                if (t.note.isNotBlank()) Text(t.note)
                val limit = HomeworkCheck.allowed(notes)
                Text("Quedan hechos cuando lo toques entero y seguido" + (if (score.hasLeftHand && score.hasRightHand) ", con las dos manos" else "") +
                    ", sin pararte y con $limit ${if (limit == 1) "fallo" else "fallos"} como mucho" + (HomeworkCheck.minTempo(t, target)?.let { ", a $it negras/min o más" } ?: "") + ".")
            }
            outcome?.takeIf { it.homework.id == h.id }?.let { o ->
                val a = o.attempt
                if (a == null) Text("Esa vuelta no cuenta: hay que tocarlo del principio al final.", color = BadRed)
                else Text("Intento $tries: a ${a.tempo} negras/min, ${mistakes(a.errors)}. Para darlo por hecho falta esto: ${a.why.joinToString("; ")}.", color = BadRed)
            } ?: if (tries > 0) Text("Llevas ${tries(tries)}.") else Unit
            if (!playing) {
                Button(onClick = { vm.homeworkOutcome = null; onStart(bars) }, enabled = connected, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("▶ Tocar los deberes", fontSize = 17.sp) }
                if (hears) Text("Cada vuelta entera se graba, y $teacher puede oír la mejor y la última.", style = MaterialTheme.typography.bodySmall, color = Soft)
                else Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("$teacher verá cómo te ha ido, pero no puede oírte.", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = Soft)
                    TextButton(onClick = { vm.go(Screen.Classroom) }) { Text("Cambiarlo") }
                }
            }
        }
    }
    for (h in done) SectionCard {
        val teacher = teachers.firstOrNull { it.uid == h.teacher }?.name ?: "tu profesor"
        val bars = remember(score, h.task) { HomeworkCheck.bars(score, h.task) }
        Label("Deberes hechos", OkGreen)
        Text(passageText(h.task).replaceFirstChar { it.uppercase() }, fontWeight = FontWeight.Bold)
        outcome?.takeIf { it.homework.id == h.id }?.let { o ->
            Text(o.attempt?.let { "Has tocado ${withArticle(passageText(h.task))} a ${it.tempo} negras/min, ${mistakes(it.errors)}." }
                ?: "Esa vuelta no se guarda: hay que tocarlo del principio al final.")
        }
        if (!playing) {
            Text(if (hears) "Si vuelves a tocarlos enteros, $teacher recibe la mejor toma y la última."
                else "Si vuelves a tocarlos enteros, $teacher verá cómo te ha ido, pero no puede oírte.", style = MaterialTheme.typography.bodySmall, color = Soft)
            OutlinedButton(onClick = { vm.homeworkOutcome = null; onStart(bars) }, enabled = connected) { Text("▶ Tocar los deberes") }
        }
    }
}

/** Tras una evaluación: si la obra entera eran unos deberes, cómo han quedado. */
@Composable
fun HomeworkResultCard(vm: MainViewModel, pieceId: String) {
    val o = vm.homeworkOutcome?.takeIf { it.pieceId == pieceId } ?: return
    SectionCard {
        Label("Tus deberes", if (o.again || o.attempt?.passed == true) OkGreen else BadRed)
        Text(when {
            o.again -> if (o.attempt != null) "Ya estaban hechos. Tu profesor verá también cómo te ha ido esta vez." else "Ya estaban hechos. Esta vez no la has tocado entera y no se guarda."
            o.attempt == null -> "No cuenta para los deberes: hay que tocar la obra del principio al final."
            o.attempt.passed -> "¡Hechos! Tu profesor lo verá."
            else -> "Todavía no están hechos. Falta esto: ${o.attempt.why.joinToString("; ")}."
        })
    }
}

private fun passageText(t: HomeworkTask) = (barsOf(t) ?: "la obra entera") + (versionOf(t)?.let { " $it" } ?: "")
private fun withArticle(bars: String) = when { bars.startsWith("compases") -> "los $bars"; bars.startsWith("compás") -> "el $bars"; else -> bars }

// ------------------------------------------------------------------ el profesor
/** Los intentos de unos deberes en la ficha del alumno: la mejor toma y la última, o una sola si son la misma. */
@Composable
fun HomeworkAttempts(vm: MainViewModel, student: String, t: HomeworkTask, log: HomeworkLog) {
    Column(Modifier.fillMaxWidth().padding(start = 20.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("${tries(log.tries).replaceFirstChar { it.uppercase() }} de principio a fin", style = MaterialTheme.typography.bodySmall, color = Soft)
        val shown = log.shown
        for ((i, a) in shown.withIndex()) {
            val label = when { log.tries == 1 -> "Su intento"; shown.size == 1 -> "La mejor y la última"; i == 0 -> "La mejor"; else -> "La última" }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("$label · ${LastActivity.whenLabel(a.at)}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    Text(summary(a), style = MaterialTheme.typography.bodySmall)
                }
                if (a.data != null) OutlinedButton(onClick = { vm.homeworkTake = MainViewModel.HomeworkTake(student, label, t, a); vm.go(Screen.HomeworkTakeS) }) { Text("Oír y ver") }
            }
        }
        if (shown.isNotEmpty() && shown.all { it.data == null }) Text("Para oírla, $student tiene que activar «Pueden oír mis grabaciones» en Profesor y alumnos.",
            style = MaterialTheme.typography.bodySmall, color = Soft)
    }
}

private fun summary(a: HomeworkAttempt) = "a ${a.tempo} negras/min (la obra va a ${a.target}), ${mistakes(a.errors)}" +
    (if (a.bars.isEmpty()) "" else " en ${withArticle(Bars.text(a.bars))}") + if (a.passed) ". Vale." else ". No vale: ${a.why.joinToString("; ", transform = ::ofStudent)}."

/** El motivo está escrito para el alumno («te has parado»): dicho al profesor. */
private fun ofStudent(why: String) = why.replace("te has parado", "se ha parado").replace("vas a ", "va a ")

private class Marked(val pieceId: String, val passage: Score, val result: EvaluationResult)

/** Una toma de unos deberes: suena tal como se tocó y los fallos salen sobre la partitura. */
@Composable
fun HomeworkTakeScreen(vm: MainViewModel) {
    val take = vm.homeworkTake ?: return
    val a = take.attempt
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val perf = remember(take) { a.performance() }
    DisposableEffect(take) { onDispose { vm.stopTakes() } }
    // La partitura: del curso o, si es una canción, la mía con la misma huella
    val marked by produceState<Result<Marked>?>(null, take) {
        value = try {
            val p = perf ?: error("la grabación no se puede leer")
            val t = take.task
            val piece = t.hash?.let { h -> withContext(Dispatchers.IO) { vm.store.findFunByHash(h) } }?.let { vm.piece("fun-${it.id}") }
                ?: t.pieceId?.takeIf { !it.startsWith("fun-") }?.let { vm.piece(it) } ?: error("esta canción no está en tu tablet")
            val version = t.version ?: error("lleva un arreglo que tu versión de PianoPRO no conoce")
            val score = vm.scores.load(piece).let { s -> if (com.pianopro.app.ui.Arrangements.applies(piece)) withContext(Dispatchers.Default) { com.pianopro.core.arrange.Arranger.arrange(s, version) } else s }
            withContext(Dispatchers.Default) {
                val passage = HomeworkCheck.passage(score, HomeworkCheck.bars(score, t))
                // Lo que su mano no alcanza se corrigió en su tablet: aquí no se sabe
                Result.success(Marked(piece.id, passage, HomeworkCheck.evaluate(passage, p, a.target.toDouble()).copy(perdonadas = a.forgiven)))
            }
        } catch (e: CancellationException) { throw e } catch (e: Exception) { Result.failure(e) }
    }
    val m = marked?.getOrNull()
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("audio/midi")) { uri ->
        if (uri != null && perf != null) scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val bytes = MidiWriter.performance("${take.task.title} · ${take.student}", perf, m?.result?.let(HomeworkCheck::wrongKeys).orEmpty())
                    ctx.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(bytes) }
                }.isSuccess
            }
            vm.toast = if (ok) "MIDI guardado" else "No se pudo guardar el MIDI"
        }
    }
    PScaffold(vm, "Deberes de ${take.student}") {
        Text(listOfNotNull(take.task.title, barsOf(take.task), versionOf(take.task)).joinToString(" · "), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Navy)
        SectionCard {
            Label("${take.label} · ${LastActivity.whenLabel(a.at)}", if (a.passed) OkGreen else BadRed)
            Text(summary(a).replaceFirstChar { it.uppercase() })
        }
        if (perf == null) { Text("Esta grabación no se puede leer."); return@PScaffold }
        val canSend by vm.midi.canSend.collectAsStateWithLifecycle()
        val state by vm.player.state.collectAsStateWithLifecycle()
        val key = "deberes-${a.at}"
        val on = state.playing && state.pieceKey == key
        Button(onClick = { if (on) vm.stopTakes() else { vm.stopTakes(); vm.playPerformance(perf, key) } }, modifier = Modifier.fillMaxWidth().height(56.dp)) {
            Text(if (on) "■ Parar" else "▶ Escuchar tal como lo tocó", fontSize = 17.sp)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            FilterChip(selected = vm.output == Output.ALTAVOZ || !canSend, onClick = { vm.stopTakes(); vm.output = Output.ALTAVOZ }, label = { Text("Por la tablet") })
            if (canSend) FilterChip(selected = vm.output == Output.PIANO, onClick = { vm.stopTakes(); vm.output = Output.PIANO }, label = { Text("Por mi piano") })
            OutlinedButton(enabled = marked != null, onClick = {
                save.launch("${take.task.title} - ${take.student}".replace(Regex("[\\\\/:*?\"<>|]"), "") + ".mid")
            }) { Text("Guardar MIDI") }
        }
        when {
            marked == null -> CircularProgressIndicator()
            m == null -> Text("No se pueden marcar los fallos en la partitura: ${marked?.exceptionOrNull()?.message}.", color = BadRed)
            else -> {
                // Mientras suena, el cursor va por donde iba el alumno; en rojo, donde falló
                val t0 = remember(perf) { perf.notes.minOf { it.onsetMs } }
                val steps = remember(m) { m.result.tocadas.filter { it.esperada >= 0 }.sortedBy { it.ms } }
                val now = if (on) steps.lastOrNull { it.ms - t0 <= state.beat * 1000 + 1 } else null
                val colors = remember(m) { EvalMarks.expectedColors(m.passage, m.result) }
                val played = remember(m) { EvalMarks.playedScore(m.passage, m.result) }
                Label("Sus fallos sobre la partitura")
                // Sin nada en color arriba, parecería que no ha fallado
                if (m.result.tocadas.any { it.estado == PlayedStatus.DE_MAS } && m.result.estadoNotas.none { it == NoteStatus.EQUIVOCADA || it == NoteStatus.OMITIDA })
                    Text("Ha tocado todas las notas; sus fallos son teclas de más, que salen abajo en «Lo que ha tocado».", style = MaterialTheme.typography.bodySmall, color = Soft)
                SheetMusic(m.passage, colors = colors, cursorBeat = now?.let { it.beat - it.desfase }, cursorWrong = now?.estado == PlayedStatus.EQUIVOCADA,
                    bars = com.pianopro.app.ui.rememberBarMenu(vm, m.pieceId, first = m.passage.firstBar, whole = false))
                MarksLegend(withExtra = false)
                Label("Lo que ha tocado")
                SheetMusic(played.first, colors = played.second, fingering = false)
                MarksLegend(withExtra = true)
            }
        }
    }
}
