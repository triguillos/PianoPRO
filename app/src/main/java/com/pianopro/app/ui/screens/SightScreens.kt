package com.pianopro.app.ui.screens

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pianopro.app.audio.Output
import com.pianopro.app.midi.MidiIn
import com.pianopro.app.ui.Gold
import com.pianopro.app.ui.KeyboardView
import com.pianopro.app.ui.Label
import com.pianopro.app.ui.MainViewModel
import com.pianopro.app.ui.Navy
import com.pianopro.app.ui.NextStepButton
import com.pianopro.app.ui.OkGreen
import com.pianopro.app.ui.PScaffold
import com.pianopro.app.ui.RecState
import com.pianopro.app.ui.ResultVoice
import com.pianopro.app.ui.Screen
import com.pianopro.app.ui.SectionCard
import com.pianopro.app.ui.SheetMusic
import com.pianopro.app.ui.TutorProgress
import com.pianopro.app.ui.rememberVoice
import com.pianopro.core.away.AwayTask
import com.pianopro.core.curriculum.Piece
import com.pianopro.core.curriculum.SightReading
import com.pianopro.core.eval.EvalKind
import com.pianopro.core.eval.EvalMarks
import com.pianopro.core.eval.Evaluator
import com.pianopro.core.eval.PerformanceRecorder
import com.pianopro.core.eval.SightFeedback
import com.pianopro.core.model.HandSelection
import com.pianopro.core.model.Score
import com.pianopro.core.sight.SightGuide
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private val Soft = Color(0xFF5A6270)

/** Lo que se recuerda de una lectura a otra: la velocidad elegida, si suena el metrónomo y cuántas veces ha enseñado el Tutor. */
private object SightPrefs {
    /** Se empieza despacio: nadie lee algo nuevo a tempo. */
    private const val START = 60
    private const val MIN_BPM = 30
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("ajustes", Context.MODE_PRIVATE)
    private fun key(vm: MainViewModel, what: String) = "vista_${what}_" + (vm.store.currentUser?.id ?: "")

    fun bpm(ctx: Context, vm: MainViewModel, full: Double): Int =
        (full * prefs(ctx).getFloat(key(vm, "velocidad"), START.toFloat()) / 100).roundToInt().coerceIn(minOf(MIN_BPM, full.roundToInt()), full.roundToInt())
    fun setBpm(ctx: Context, vm: MainViewModel, bpm: Int, full: Double) = prefs(ctx).edit().putFloat(key(vm, "velocidad"), (bpm * 100 / full).toFloat()).apply()
    /** Un toque de −5 o +5, sin pasarse del tempo de la pieza. */
    fun step(bpm: Int, delta: Int, full: Double) = (bpm + delta).coerceIn(minOf(MIN_BPM, full.roundToInt()), full.roundToInt())

    fun clicks(ctx: Context, vm: MainViewModel) = prefs(ctx).getBoolean(key(vm, "metronomo"), true)
    fun setClicks(ctx: Context, vm: MainViewModel, on: Boolean) = prefs(ctx).edit().putBoolean(key(vm, "metronomo"), on).apply()

    fun lessons(ctx: Context, vm: MainViewModel) = prefs(ctx).getInt(key(vm, "tutor"), 0)
    fun addLesson(ctx: Context, vm: MainViewModel) = prefs(ctx).edit().putInt(key(vm, "tutor"), lessons(ctx, vm) + 1).apply()
}

/** Velocidad de la lectura: manda sobre la cuenta, la banda y lo que se mira al acabar. */
@Composable
private fun SpeedRow(bpm: Int, full: Double, enabled: Boolean = true, onChange: (Int) -> Unit) {
    val pad = PaddingValues(horizontal = 12.dp)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1f)) {
            Text("Velocidad", fontWeight = FontWeight.Medium)
            Text("${(bpm * 100 / full).roundToInt()} % de la pieza", style = MaterialTheme.typography.bodySmall, color = Soft)
        }
        OutlinedButton(onClick = { onChange(SightPrefs.step(bpm, -5, full)) }, enabled = enabled && SightPrefs.step(bpm, -5, full) != bpm, contentPadding = pad) { Text("−5", fontSize = 17.sp) }
        Text("$bpm", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Navy)
        OutlinedButton(onClick = { onChange(SightPrefs.step(bpm, 5, full)) }, enabled = enabled && SightPrefs.step(bpm, 5, full) != bpm, contentPadding = pad) { Text("+5", fontSize = 17.sp) }
    }
}

/** Metrónomo encendido mientras dure esta pantalla y [on]; al salir, el del alumno queda como estaba. */
@Composable
private fun SightClicks(vm: MainViewModel, on: Boolean, bpm: Int, beats: Int) {
    DisposableEffect(on, bpm, beats) {
        if (on) { vm.metroBpm = bpm; vm.startMetronome(beats) }
        onDispose { if (on) vm.stopMetronome() }
    }
}

/**
 * Lectura a primera vista de una unidad: qué es y por qué no se ensaya, la partitura para mirarla el tiempo que haga falta, la velocidad y el
 * Tutor, que enseña a leer con otra pieza. Cada vez propone una que no se ha leído; las ya leídas se pueden escuchar y ensayar.
 */
@Composable
fun SightScreen(vm: MainViewModel, itemId: String) {
    val ctx = LocalContext.current
    val item = vm.item(itemId) ?: return
    val data by vm.store.data.collectAsStateWithLifecycle()
    val history = data.currentUser?.history.orEmpty()
    val piece = remember(itemId, history.size, data.currentUser?.id) { SightReading.next(item, history) }
    val read = remember(itemId, history.size, data.currentUser?.id) { SightReading.read(item, history) }
    val taught = remember(data.currentUser?.id) { SightPrefs.lessons(ctx, vm) } > 0
    val pianoOn = vm.midi.connected.collectAsStateWithLifecycle().value != null
    PScaffold(vm, "Lectura a primera vista") {
        SectionCard(container = MaterialTheme.colorScheme.secondaryContainer) {
            Text("Aquí no se ensaya: es para ver cómo lees algo nuevo", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Navy)
            Text("Mírala el tiempo que quieras y, cuando te sientas a gusto, tócala una vez, despacio y sin pararte aunque falles. No lleva nota y no cierra el paso.")
        }
        WithScore(vm, piece, arranger = false) { score ->
            val full = score.baseTempo
            var bpm by remember(piece.id) { mutableIntStateOf(SightPrefs.bpm(ctx, vm, full)) }
            SectionCard {
                val go = { vm.go(Screen.EvaluateS(piece.id, itemId)) }
                val teach = { vm.go(Screen.SightTutorS(itemId)) }
                val big = Modifier.fillMaxWidth().height(56.dp)
                // La primera vez lo que toca es aprender cómo se hace
                val gold = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Navy)
                if (!taught) Button(onClick = teach, modifier = big, colors = gold) { Text("👩‍🏫  Enséñame a leer a primera vista", fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
                if (pianoOn) {
                    if (taught) Button(onClick = go, modifier = big) { Text("Leer ahora", fontSize = 17.sp, fontWeight = FontWeight.Bold) }
                    else OutlinedButton(onClick = go, modifier = big) { Text("Leer ahora", fontSize = 17.sp) }
                } else Text("Para leerla, conecta el piano por USB. El Tutor puedes hacerlo también sin él.", style = MaterialTheme.typography.bodyMedium)
                if (taught) OutlinedButton(onClick = teach, modifier = Modifier.fillMaxWidth().height(48.dp)) { Text("👩‍🏫  Enséñame a leer a primera vista", maxLines = 1) }
                SpeedRow(bpm, full) { bpm = it; SightPrefs.setBpm(ctx, vm, it, full) }
                Text("Leer despacio es lo normal y no resta. " + if (score.backing.isEmpty()) "El metrónomo irá a esta velocidad." else "La cuenta y la banda irán a esta velocidad.", style = MaterialTheme.typography.bodySmall, color = Soft)
            }
            Label("Qué mirar antes: el compás, dónde empieza la mano y qué cambia o se repite")
            SheetMusic(score, zoom = 0.85)
        }
        if (read.isNotEmpty()) SectionCard {
            Label("Las que ya has leído")
            Text("Ya no son nuevas: puedes escucharlas y ensayarlas.", style = MaterialTheme.typography.bodySmall, color = Soft)
            for (p in read.take(6)) OutlinedButton(onClick = { vm.go(Screen.PieceS(p.id, MainViewModel.FUN_ITEM)) }, modifier = Modifier.fillMaxWidth()) { Text(p.title, maxLines = 2) }
        }
        NextStepButton(vm, piece.id, itemId, primary = false)
    }
}

/** La lectura: la cuenta marca la velocidad elegida hasta que el alumno entra; se toca una vez y se acaba sola. */
@Composable
fun SightReadScreen(vm: MainViewModel, pieceId: String, itemId: String) {
    val ctx = LocalContext.current
    val piece = vm.piece(pieceId) ?: return
    val piano by vm.midi.connected.collectAsStateWithLifecycle()
    PScaffold(vm, "Leer a primera vista") {
        if (piano == null) {
            SectionCard(container = MaterialTheme.colorScheme.secondaryContainer) {
                Label("Piano no conectado")
                Text("Conecta el piano a este aparato con un cable USB. La app lo detecta sola.")
                OutlinedButton(onClick = { vm.midi.ensureConnected("buscar de nuevo") }) { Text("Buscar de nuevo") }
            }
            return@PScaffold
        }
        WithScore(vm, piece, arranger = false) { score ->
            val full = score.baseTempo
            var bpm by remember(piece.id) { mutableIntStateOf(SightPrefs.bpm(ctx, vm, full)) }
            var clicks by remember { mutableStateOf(SightPrefs.clicks(ctx, vm)) }
            val slow = remember(score, bpm) { score.atTempo(bpm.toDouble()) }
            val rec = vm.rec
            // Con banda, si después de entrar siguen sonando los clics lo dice este mismo interruptor
            DisposableEffect(clicks) { val was = vm.metronomeOn; vm.metronomeOn = clicks; onDispose { vm.metronomeOn = was } }
            SightClicks(vm, clicks && score.backing.isEmpty() && (rec is RecState.Waiting || rec is RecState.Recording), bpm, score.beatsPerMeasureNum)
            // Empieza a escuchar en cuanto está la partitura; al cambiar la velocidad antes de entrar, la cuenta vuelve a empezar con la nueva
            // Al girar la tablet en plena lectura no se empieza de nuevo: se perdería lo ya tocado
            LaunchedEffect(slow) {
                if (vm.rec is RecState.Recording || vm.rec == RecState.Analyzing) return@LaunchedEffect
                vm.hands = HandSelection.BOTH; vm.fromMemory = false; vm.startRecording(piece, itemId, slow)
            }
            when (rec) {
                RecState.Analyzing -> { BigStatus("Ya está", "Mirando cómo has llevado el pulso…") { CircularProgressIndicator() }; return@WithScore }
                is RecState.Recording -> BigStatus("Sigue, sin pararte", "Si se te escapa una nota, déjala ir: lo que importa es no perder el pulso.") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { vm.finishRecording() }, modifier = Modifier.height(48.dp)) { Text("He terminado", fontSize = 17.sp) }
                        OutlinedButton(onClick = { vm.back() }, modifier = Modifier.height(48.dp)) { Text("Dejarlo") }
                    }
                }
                else -> BigStatus("Entra cuando quieras", if (score.backing.isNotEmpty()) "Cuenta con los clics los compases que necesites. Con tu primera nota entra la banda." else "Cuenta los compases que necesites y toca: empiezo a escuchar con tu primera nota.") {
                    OutlinedButton(onClick = { vm.back() }, modifier = Modifier.height(48.dp)) { Text("Mirarla un rato más") }
                }
            }
            if (rec !is RecState.Recording) SectionCard {
                SpeedRow(bpm, full) { bpm = it; SightPrefs.setBpm(ctx, vm, it, full) }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(if (score.backing.isEmpty()) "Metrónomo" else "Metrónomo también mientras tocas", modifier = Modifier.weight(1f))
                    Switch(clicks, { clicks = it; SightPrefs.setClicks(ctx, vm, it) })
                }
            }
            SheetMusic(score, zoom = 0.85, cursorBeat = when (rec) { RecState.Waiting -> 0.0; is RecState.Recording -> vm.followBeat ?: 0.0; else -> null }, recenter = rec is RecState.Recording)
        }
    }
}

/** Al acabar: qué tal el pulso y una o dos cosas que mirar mejor. Sin nota. */
@Composable
fun SightResultScreen(vm: MainViewModel, pieceId: String, itemId: String) {
    val r = vm.lastResult ?: return
    val piece = vm.piece(pieceId) ?: return
    val score = vm.lastEvalScore ?: return
    val feedback = remember(r, score) { SightFeedback.of(r, score) }
    PScaffold(vm, "Tu lectura") {
        Text(piece.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        SectionCard(container = Navy) {
            Text("El pulso", color = Color(0xFFDCE3EE), style = MaterialTheme.typography.titleSmall)
            Text(feedback.pulse, color = Color.White, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            if (r.tempoObjetivo > 0) Text("Leída a ${r.tempoObjetivo.roundToInt()} negras por minuto. Es práctica: no lleva nota.", color = Color(0xFFDCE3EE), style = MaterialTheme.typography.bodySmall)
        }
        if (feedback.tips.isNotEmpty()) SectionCard {
            Label("Para la próxima")
            for (t in feedback.tips) Text("• $t")
        }
        ResultVoice(vm, r, feedback.spoken)
        val again = { vm.back(); if ((vm.current as? Screen.PieceS)?.itemId != itemId) vm.go(Screen.PieceS(SightReading.baseOf(pieceId), itemId)) }
        if (vm.item(itemId) != null) Button(onClick = again, modifier = Modifier.fillMaxWidth().height(56.dp)) { Text("Leer otra nueva", fontSize = 17.sp, fontWeight = FontWeight.Bold) }
        OutlinedButton(onClick = { vm.go(Screen.PieceS(piece.id, MainViewModel.FUN_ITEM)) }, modifier = Modifier.fillMaxWidth().height(48.dp)) { Text("Escuchar y ensayar esta") }
        if (r.estadoNotas.isNotEmpty()) {
            Label("Lo que has leído")
            SheetMusic(score, colors = remember(r, score) { EvalMarks.expectedColors(score, r) })
            MarksLegend(withExtra = false)
            vm.lastPerformance?.let { perf ->
                val playState by vm.player.state.collectAsStateWithLifecycle()
                val mine = playState.playing && playState.pieceKey == MainViewModel.REC_KEY
                OutlinedButton(onClick = { if (mine) vm.stop() else vm.playPerformance(perf) }, modifier = Modifier.fillMaxWidth()) { Text(if (mine) "■ Parar" else "▶ Escuchar lo que he tocado") }
            }
        }
        NextStepButton(vm, pieceId, itemId, primary = false)
    }
}

// ---------------------------------------------------------------------- Tutor de lectura

private enum class GuideStep(val label: String, val intro: String) {
    LOOK("Mirar", "Esta es otra pieza corta, distinta de la que vas a leer. Antes de tocar nada se mira. Busca en la partitura lo que te pregunto."),
    RHYTHM("Ritmo", "Ahora solo el ritmo. Son dos compases de la pieza: escucha la entrada y márcalo en una sola tecla del piano o en la pantalla."),
    HANDS("Manos", "Prepara las manos antes de empezar. Busca cada posición sin prisa: si ya sabes dónde caen, luego no tendrás que mirarlas."),
    PLAY("Tocar", "Y ahora, seguida. Va despacio y no espera: si fallas, sigue con la nota siguiente. Voy tapando lo que ya ha pasado para que mires hacia delante."),
}

/** El Tutor enseña a leer a primera vista con una pieza corta que no es la del ejercicio: mirar, marcar el ritmo, preparar las manos y tocar sin parar. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SightTutorScreen(vm: MainViewModel, itemId: String) {
    val ctx = LocalContext.current
    val item = vm.item(itemId) ?: return
    val before = rememberSaveable { SightPrefs.lessons(ctx, vm) }
    var n by rememberSaveable { mutableIntStateOf(before) }
    val piece = remember(itemId, n) { vm.piece(SightReading.guideId(item, n)) } ?: return
    val voice = rememberVoice()
    var voiceOn by remember { mutableStateOf(TutorProgress.resultVoice(ctx)) }
    DisposableEffect(Unit) { onDispose { voice.stop(); vm.stop() } }
    PScaffold(vm, "Tutor: leer algo nuevo") {
        WithScore(vm, piece, arranger = false) { score ->
            val rhythm = remember(score) { SightGuide.rhythm(score) }
            val steps = remember(score) { GuideStep.entries.filter { it != GuideStep.RHYTHM || rhythm != null } }
            var at by rememberSaveable(piece.id) { mutableIntStateOf(0) }
            var reached by rememberSaveable(piece.id) { mutableIntStateOf(0) }
            val step = steps[at]
            fun open(i: Int) { voice.stop(); vm.stop(); at = i; reached = maxOf(reached, i) }
            // La primera vez va en orden; después, cada parte es una ayuda que se abre si hace falta
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                steps.forEachIndexed { i, s -> FilterChip(selected = i == at, enabled = before > 0 || i <= reached, onClick = { open(i) }, label = { Text("${i + 1}. ${s.label}") }) }
                FilterChip(selected = voiceOn, onClick = { voiceOn = !voiceOn; TutorProgress.setResultVoice(ctx, voiceOn); if (voiceOn) voice.say(step.intro) else voice.stop() }, label = { Text(if (voiceOn) "🔊 Voz" else "🔇 Voz") })
            }
            LaunchedEffect(piece.id, step) { if (voiceOn) voice.say(step.intro) }
            SectionCard(container = MaterialTheme.colorScheme.secondaryContainer) { Text(step.intro) }
            val next = { open(minOf(at + 1, steps.lastIndex)) }
            when (step) {
                GuideStep.LOOK -> LookStep(score, next)
                GuideStep.RHYTHM -> {
                    val r = rhythm!!
                    var done by remember(piece.id) { mutableStateOf(false) }
                    Text("Compases ${r.bar} y ${r.bar + 1}", fontWeight = FontWeight.Medium)
                    RhythmTask(vm, AwayTask.Rhythm(r.pattern, r.beats, 60.0), onAnswer = {}, offer = { done = true }, piano = true)
                    if (done) Button(onClick = next, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("Seguir: preparar las manos") }
                    else TextButton(onClick = next) { Text("Saltar el ritmo") }
                }
                GuideStep.HANDS -> HandsStep(vm, score, next)
                GuideStep.PLAY -> PlayStep(vm, score, onStart = { voice.stop() }, onSay = { if (voiceOn) voice.say(it) }, onDone = { SightPrefs.addLesson(ctx, vm) },
                    onAnother = { n = maxOf(n + 1, SightPrefs.lessons(ctx, vm)) }, onMine = { vm.back() })
            }
        }
    }
}

/** Preguntas sobre la partitura, de una en una; al contestar se señala dónde estaba la respuesta. */
@Composable
private fun LookStep(score: Score, onDone: () -> Unit) {
    val questions = remember(score) { SightGuide.look(score) }
    var i by rememberSaveable(score.title, score.notes.size) { mutableIntStateOf(0) }
    val q = questions[i.coerceAtMost(questions.lastIndex)]
    var chosen by remember(q) { mutableStateOf<String?>(null) }
    SheetMusic(score, zoom = 0.85, shadeBars = q.bars.takeIf { chosen != null })
    SectionCard {
        Label("${i + 1} de ${questions.size}")
        Text(q.text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    }
    Options(q.options, q.options, q.options[q.answer], chosen) { chosen = it }
    chosen?.let {
        Feedback(it == q.options[q.answer], q.explain)
        Button(onClick = { if (i < questions.lastIndex) i++ else onDone() }, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text(if (i < questions.lastIndex) "Siguiente" else "Ya sé qué mirar: seguir") }
    }
}

/** Las posiciones de la pieza, para buscarlas en el teclado: con el piano se apretan a la vez; en la pantalla, una tecla detrás de otra. */
@Composable
private fun HandsStep(vm: MainViewModel, score: Score, onDone: () -> Unit) {
    val targets = remember(score) { SightGuide.targets(score) }
    val pianoOn = vm.midi.connected.collectAsStateWithLifecycle().value != null
    var i by remember(score) { mutableIntStateOf(0) }
    var held by remember { mutableStateOf(emptySet<Int>()) }
    var tapped by remember(i, score) { mutableStateOf(emptySet<Int>()) }
    DisposableEffect(Unit) {
        val main = android.os.Handler(android.os.Looper.getMainLooper())
        val l: (MidiIn) -> Unit = { ev -> main.post { when (ev) {
            is MidiIn.NoteOn -> held = held + ev.pitch
            is MidiIn.NoteOff -> held = held - ev.pitch
            else -> {}
        } } }
        vm.midi.addListener(l)
        onDispose { vm.midi.removeListener(l) }
    }
    val t = targets.getOrNull(i)
    val lo = targets.minOf { it.pitches.min() } - 3; val hi = maxOf(targets.maxOf { it.pitches.max() } + 3, lo + 19)
    if (t != null) {
        val ok = held.containsAll(t.pitches) || tapped.containsAll(t.pitches)
        LaunchedEffect(ok, i) { if (ok) { delay(900); i++ } }
        SectionCard {
            Label("${i + 1} de ${targets.size}")
            Text(t.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(t.detail)
            Text(if (ok) "¡Eso es!" else if (pianoOn) "Colócala en el piano y aprieta las teclas a la vez." else "Toca esas teclas en la pantalla, una detrás de otra.", color = if (ok) OkGreen else Soft, fontWeight = if (ok) FontWeight.Bold else null)
        }
        val down = held + tapped
        KeyboardView(lo, hi, heightDp = 170, labels = true, marks = (t.pitches + down).associateWith { p -> when { p in t.pitches && p in down -> Color(0xFF6CC174); p in t.pitches -> Color(0xFFFFD36B); else -> Color(0xFFE57373) } },
            onKey = { p -> if (p in t.pitches) tapped = tapped + p })
        TextButton(onClick = { i++ }) { Text("Ya la tengo: siguiente") }
    } else {
        SectionCard { Text("Manos preparadas.", fontWeight = FontWeight.Bold, color = OkGreen); Text("Ya sabes dónde cae todo: a tocar, sin mirar las teclas.") }
        Button(onClick = onDone, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("Seguir: tocarla sin parar") }
        TextButton(onClick = { i = 0 }) { Text("Repasar las posiciones") }
    }
    SheetMusic(score, zoom = 0.85)
}

/** Tocarla de principio a fin con la partitura avanzando sola: no espera a nadie y tapa lo que ya ha pasado. */
@Composable
private fun PlayStep(vm: MainViewModel, score: Score, onStart: () -> Unit, onSay: (String) -> Unit, onDone: () -> Unit, onAnother: () -> Unit, onMine: () -> Unit) {
    val scope = rememberCoroutineScope()
    var bpm by remember(score) { mutableIntStateOf((score.baseTempo / 2).roundToInt().coerceAtLeast(minOf(40, score.baseTempo.roundToInt()))) }
    var job by remember { mutableStateOf<Job?>(null) }
    var beat by remember { mutableStateOf<Double?>(null) }
    var count by remember { mutableIntStateOf(0) }
    var feedback by remember(score) { mutableStateOf<SightFeedback?>(null) }
    var counted by remember(score) { mutableStateOf(false) }
    val listener = remember { arrayOf<((MidiIn) -> Unit)?>(null) }
    fun quiet() { listener[0]?.let { vm.midi.removeListener(it) }; listener[0] = null; vm.player.stop() }
    DisposableEffect(score) { onDispose { job?.cancel(); quiet() } }

    fun start() {
        job?.cancel(); quiet(); onStart(); feedback = null
        val slow = score.atTempo(bpm.toDouble())
        val beats = score.beatsPerMeasureNum
        val beatMs = 60_000.0 / bpm * 4 / score.beatUnit
        val quarter = 4.0 / score.beatUnit
        val total = (score.totalMeasures() * score.measureLengthBeats / quarter).roundToInt()
        val recorder = PerformanceRecorder()
        val t0 = System.nanoTime() + 600_000_000L
        val origin = t0 + (beats * beatMs * 1e6).toLong()
        // Lo tocado justo antes de la entrada (la primera nota, un poco adelantada) también cuenta
        val l: (MidiIn) -> Unit = { ev ->
            val ms = (ev.timeNanos - origin) / 1e6 + beatMs
            if (ms >= 0) when (ev) {
                is MidiIn.NoteOn -> recorder.noteOn(ev.pitch, ev.velocity, ms)
                is MidiIn.NoteOff -> recorder.noteOff(ev.pitch, ms)
                is MidiIn.Control -> if (ev.controller == 64) recorder.sustain(ev.value, ms)
            }
        }
        listener[0] = l; vm.midi.addListener(l)
        job = scope.launch {
            suspend fun until(ns: Long) { while (isActive) { val w = (ns - System.nanoTime()) / 1_000_000; if (w <= 0) break; delay(minOf(w, 6L)) } }
            for (i in 0 until beats + total) {
                until(t0 + (i * beatMs * 1e6).toLong())
                vm.clicker.click(i % beats == 0)
                if (i < beats) { count = i + 1; beat = 0.0 } else {
                    if (i == beats && score.backing.isNotEmpty())
                        vm.player.play(scope, "guia", com.pianopro.core.practice.BandEntry.backingFrom(slow, 0.0), if (vm.output == Output.PIANO && vm.midi.canSend.value) Output.PIANO else Output.ALTAVOZ, 1.0, fromZero = true)
                    count = 0; beat = (i - beats) * quarter
                    // Entre clic y clic el cursor pasa también por las corcheas
                    until(t0 + ((i + 0.5) * beatMs * 1e6).toLong()); beat = (i - beats + 0.5) * quarter
                }
            }
            until(origin + ((total + 0.4) * beatMs * 1e6).toLong())
            quiet(); beat = null
            val perf = recorder.finish((total + 1.4) * beatMs, false)
            val f = if (perf.notes.size < 3) SightFeedback("Has llegado al final sin parar la partitura.", listOf("Con el piano conectado te digo también qué tal llevas el pulso."))
                else withContext(Dispatchers.Default) { SightFeedback.of(Evaluator.evaluate(slow, perf, EvalKind.PRIMERA_VISTA, slow.baseTempo), slow) }
            feedback = f; onSay(f.spoken)
            if (!counted) { counted = true; onDone() }
            job = null
        }
    }

    val f = feedback
    val running = job != null
    if (running) SectionCard(container = Navy) {
        Text(if (count > 0) "Entrada: $count" else "Sigue, sin pararte", style = MaterialTheme.typography.headlineSmall, color = Color.White, fontWeight = FontWeight.Bold)
        TextButton(onClick = { job?.cancel(); job = null; quiet(); beat = null; count = 0 }) { Text("■ Parar", color = Color.White) }
    } else {
        if (f != null) {
            SectionCard(container = Navy) {
                Text(f.pulse, color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                for (t in f.tips) Text(t, color = Color(0xFFDCE3EE))
            }
            SectionCard {
                Text("Así se lee algo nuevo: mirar, ritmo, manos y tocar sin parar. Ahora, la tuya.")
                Button(onClick = onMine, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("Ir a mi lectura", fontWeight = FontWeight.Bold) }
                OutlinedButton(onClick = onAnother, modifier = Modifier.fillMaxWidth()) { Text("Probar con otra pieza corta") }
            }
        }
        SectionCard {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Velocidad", modifier = Modifier.weight(1f), fontWeight = FontWeight.Medium)
                OutlinedButton(onClick = { bpm = SightPrefs.step(bpm, -5, score.baseTempo) }) { Text("−5") }
                Text("$bpm", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Navy)
                OutlinedButton(onClick = { bpm = SightPrefs.step(bpm, 5, score.baseTempo) }) { Text("+5") }
            }
            val label = if (f == null) "Empezar" else "Tocar esta otra vez"
            if (f == null) Button(onClick = { start() }, modifier = Modifier.fillMaxWidth().height(56.dp)) { Text(label, fontSize = 17.sp) }
            else OutlinedButton(onClick = { start() }, modifier = Modifier.fillMaxWidth()) { Text(label) }
            Text("Oirás un compás de entrada: ${score.beatsPerMeasureNum} golpes, y entras.", style = MaterialTheme.typography.bodySmall, color = Soft)
        }
    }
    val b = beat
    SheetMusic(score, zoom = 0.85, cursorBeat = b, coverTo = if (b == null) 0 else maxOf(0, score.measureOf(b + 1e-6) - 1), recenter = running)
}
