package com.pianopro.app.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pianopro.app.audio.Output
import com.pianopro.app.midi.MidiIn
import com.pianopro.app.practice.PauseClock
import com.pianopro.app.practice.PracticeMode
import com.pianopro.app.ui.Arrangements
import com.pianopro.app.ui.BadRed
import com.pianopro.app.ui.Gold
import com.pianopro.app.ui.KeyRange
import com.pianopro.app.ui.Label
import com.pianopro.app.ui.MainViewModel
import com.pianopro.app.ui.Navy
import com.pianopro.app.ui.OkGreen
import com.pianopro.app.ui.PScaffold
import com.pianopro.app.ui.Progress
import com.pianopro.app.ui.SectionCard
import com.pianopro.app.ui.SheetMusic
import com.pianopro.app.ui.TeacherErrors
import com.pianopro.app.ui.TutorKeyboard
import com.pianopro.app.ui.TutorLessons
import com.pianopro.app.ui.TutorProgress
import com.pianopro.app.ui.TutorVoice
import com.pianopro.core.model.HandSelection
import com.pianopro.core.notation.ScoreWindow
import com.pianopro.core.practice.PracticePlan
import com.pianopro.core.tutor.Lesson
import com.pianopro.core.tutor.Technique
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private const val KEY = "tutor"
/** Vueltas limpias seguidas para dar un paso por superado. */
private const val CLEAN_ROUNDS = 3

/** El tutor de una obra: la enseña paso a paso, con voz, manos sobre el teclado y ejercicios para tocar. */
@Composable
fun TutorScreen(vm: MainViewModel, pieceId: String, itemId: String) {
    val piece = vm.piece(pieceId) ?: return
    val ctx = LocalContext.current
    val progKey = Arrangements.progressKey(piece)
    var lesson by remember(progKey) { mutableStateOf<Lesson?>(null) }
    var error by remember(progKey) { mutableStateOf<String?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    // Al cambiar dedos desde la partitura, la lección se rehace con ellos sin dejar de verse la de antes
    var fingers by remember { mutableIntStateOf(com.pianopro.app.ui.FingerOverrides.version) }
    LaunchedEffect(progKey, attempt, fingers) {
        error = null
        runCatching {
            val score = vm.loadScore(piece)
            val target = vm.scores.targetTempo(piece, score)
            val errors = TeacherErrors.get(ctx, progKey)
            val reach = com.pianopro.core.tutor.Reach.of(vm.store.currentUser?.hands)
            withContext(Dispatchers.Default) { TutorLessons.get(score, target, errors, piece.title, piece.composer, reach) }
        }.onSuccess { lesson = it }.onFailure {
            if (it is kotlinx.coroutines.CancellationException) throw it
            error = it.message ?: it.toString(); com.pianopro.app.debug.DebugLog.log("tutor", "no se pudo preparar la lección: $it")
        }
    }
    val l = lesson
    PScaffold(vm, "Tutor · ${piece.title}") {
        when {
            error != null -> SectionCard {
                Text("No he podido preparar la lección: $error", color = BadRed)
                Button(onClick = { attempt++ }) { Text("Reintentar") }
            }
            l == null -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CircularProgressIndicator(Modifier.size(24.dp)); Text("Preparando la lección de «${piece.title}»…")
            }
            l.steps.isEmpty() -> Text("Esta partitura no tiene notas de piano que enseñar.")
            else -> LessonView(vm, l, progKey, pieceId, itemId) { fingers = com.pianopro.app.ui.FingerOverrides.version }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
private fun LessonView(vm: MainViewModel, lesson: Lesson, progKey: String, pieceId: String, itemId: String, onFingers: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val uid = vm.store.currentUser?.id
    val pr = vm.practice
    val steps = lesson.steps
    val playState by vm.player.state.collectAsStateWithLifecycle()
    val canSend by vm.midi.canSend.collectAsStateWithLifecycle()
    val pianoName by vm.midi.connected.collectAsStateWithLifecycle()

    // Unos compases pedidos desde el menú de una partitura: se empieza por el paso que los enseña
    val asked = remember(progKey) { com.pianopro.app.ui.TeacherLink.takeTutor(pieceId) }
    var stepId by rememberSaveable(progKey) { mutableStateOf(asked?.let { com.pianopro.core.tutor.LessonPlace.of(lesson, it)?.step?.id } ?: TutorProgress.last(ctx, uid, progKey) ?: steps.first().id) }
    // La lección se ha rehecho con otros dedos: se sigue en el mismo sitio
    var before by remember(progKey) { mutableStateOf(lesson) }
    if (before !== lesson) { com.pianopro.core.tutor.LessonPlace.same(before, lesson, stepId)?.let { stepId = it }; before = lesson }
    val index = steps.indexOfFirst { it.id == stepId }.coerceAtLeast(0)
    val step = steps[index]
    val chapter = lesson.chapters.first { c -> c.steps.any { it.id == step.id } }
    val done = remember(TutorProgress.version, progKey) { TutorProgress.done(ctx, uid, progKey) }

    var drillIdx by rememberSaveable(step.id) { mutableIntStateOf(0) }
    val drill = step.drills[drillIdx.coerceIn(0, step.drills.lastIndex)]
    val score = drill.score
    // Los acordes que tu mano no abarca: se escuchan arpegiados y se puede dejar una nota interior
    val ease = remember(score) { com.pianopro.core.fingering.HandEase.of(score, vm.store.currentUser?.hands) }
    val heard = remember(score) { ease.roll(score) }
    val keys = remember(step.id) { KeyRange.of(step.drills.map { it.score }) }
    var speed by rememberSaveable { mutableStateOf(1.0) }
    var repeat by rememberSaveable { mutableStateOf(false) }
    var voiceOn by remember { mutableStateOf(TutorProgress.voice(ctx)) }
    var voiceSettings by remember { mutableStateOf(false) }
    var sheetOn by remember { mutableStateOf(TutorProgress.sheet(ctx)) }
    val twoHands = score.hasLeftHand && score.hasRightHand
    var hand by remember(step.id, drillIdx) { mutableStateOf(HandSelection.BOTH) }
    var outline by remember { mutableStateOf(false) }
    var technique by remember { mutableStateOf<Technique?>(null) }
    var clean by remember(step.id, drillIdx) { mutableIntStateOf(0) }
    var seenOk by remember { mutableIntStateOf(0) }
    var seenWrong by remember { mutableIntStateOf(0) }
    var result by remember(step.id, drillIdx) { mutableStateOf<String?>(null) }

    val voice = remember { TutorVoice.open(ctx) }
    var listenJob by remember { mutableStateOf<Job?>(null) }
    val goToBars = remember { arrayOf<(IntRange) -> Boolean>({ false }) }
    val menu = com.pianopro.app.ui.rememberBarMenu(vm, pieceId, itemId, first = drill.sourceBar, around = step.fromBar?.let { it..(step.toBar ?: it) }, whole = false, voice = voice,
        onTutor = { goToBars[0](it) }, onFingers = onFingers, fingerHint = "El Tutor puede pasar alguna nota a la otra mano: esas llevan el dedo que él propone.")
    val listening = listenJob != null
    fun silence() { listenJob?.cancel(); listenJob = null; vm.player.stop(); pr.stop(); voice.stop() }
    // El ensayo es el mismo de toda la app: al salir se le devuelve la velocidad que tenía
    DisposableEffect(Unit) {
        val s0 = pr.speed; val w0 = pr.waitSpeed
        onDispose { listenJob?.cancel(); vm.player.stop(); pr.stop(); voice.leave((ctx as? android.app.Activity)?.isChangingConfigurations == true); pr.speed = s0; pr.waitSpeed = w0 }
    }
    val head = remember { BringIntoViewRequester() }
    val stage = remember { BringIntoViewRequester() }   // partitura y teclado
    var spoken by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(step.id) {
        TutorProgress.setLast(ctx, uid, progKey, step.id)
        // Al girar la tablet no se empieza otra vez: la voz sigue por donde iba
        if (voiceOn && spoken != step.id) voice.say(step.title + ". " + step.say)
        spoken = step.id
        // El paso nuevo se empieza a leer por su título
        withFrameNanos { }; head.bringIntoView()
    }

    fun output() = if (vm.output == Output.PIANO && canSend) Output.PIANO else Output.ALTAVOZ
    fun listen() {
        silence()
        lateinit var me: Job
        me = scope.launch {
            try { do {
                while (menu.isOpen) delay(50)
                vm.player.play(scope, KEY, heard, output(), speed, writtenPedal = drill.pedal).join()
                delay(500)
            } while (isActive && repeat) } finally { if (listenJob === me) listenJob = null }
        }
        listenJob = me
    }
    // Los tropiezos en compases de la obra cuentan para «Donde tropiezas» y para el profesor
    fun keepPasses(): ((PracticePlan, List<com.pianopro.core.practice.BarPass>) -> Unit)? {
        val shift = (drill.originalBar ?: return null) - 1; val app = ctx.applicationContext
        val whole = !drill.partial && (!twoHands || hand == HandSelection.BOTH)
        return { _, l -> TeacherErrors.add(app, progKey, l.map { it.shift(shift) }, cleanCounts = whole) }
    }
    fun practice(mode: PracticeMode) {
        silence(); result = null; seenOk = 0; seenWrong = 0
        pr.speed = speed; pr.waitSpeed = speed
        val plan = PracticePlan(score, hand, 1, score.totalMeasures(), ease)
        pr.start(plan, mode, accompany = hand != HandSelection.BOTH, loop = true, ramp = false, clicks = true, output = output(),
            targetTempo = score.baseTempo, continueOnError = false, following = true, onPasses = keepPasses())
    }
    fun open(id: String) { silence(); stepId = id }
    goToBars[0] = go@{ bars ->
        val name = com.pianopro.core.teaching.Bars.text(bars.toList())
        val p = com.pianopro.core.tutor.LessonPlace.of(lesson, bars)
        if (p == null) { vm.toast = "El Tutor no tiene un paso para ${if (bars.count() == 1) "el" else "los"} $name."; return@go false }
        val moves = p.step.id != stepId
        if (moves) open(p.step.id)
        vm.toast = if (p.repeated) "${name.replaceFirstChar { it.uppercase() }}: igual que ${com.pianopro.core.teaching.Bars.text(p.bars.toList())}, que se aprende aquí." else "Tutor, $name: «${p.step.title}»."
        moves
    }
    LaunchedEffect(Unit) { asked?.let { goToBars[0](it) } }

    // ---- Pulso que se ve en el teclado: el de la reproducción, el del ensayo o el principio del ejercicio
    val firstBeat = remember(score) { score.notes.minOfOrNull { it.startBeat } ?: 0.0 }
    val playing = playState.playing && playState.pieceKey == KEY
    val beat = remember { mutableDoubleStateOf(0.0) }
    LaunchedEffect(playing, playState.beat, pr.running, firstBeat) {
        if (playing) beat.doubleValue = playState.beat else if (!pr.running) beat.doubleValue = firstBeat
    }
    LaunchedEffect(pr.running) {
        while (pr.running) { withFrameNanos { }; pr.follow.clock?.let { beat.doubleValue = it.beatAt(PauseClock.nanos()) } }
    }

    // ---- Vueltas del ensayo: tres seguidas limpias superan el paso
    LaunchedEffect(pr.loops) {
        if (!pr.running || pr.loops == 0) return@LaunchedEffect
        val ok = pr.correct - seenOk; val bad = pr.wrong - seenWrong
        seenOk = pr.correct; seenWrong = pr.wrong
        val pct = if (ok + bad <= 0) 0 else 100 * ok / (ok + bad)
        clean = if (pct >= 90) clean + 1 else 0
        result = when {
            clean >= CLEAN_ROUNDS -> "Vuelta con un $pct %. ¡Paso superado!"
            pct >= 90 -> "Vuelta con un $pct %. Van $clean de $CLEAN_ROUNDS seguidas."
            else -> "Vuelta con un $pct %. " + if (speed > 0.55) "Baja la velocidad y ve más tranquilo." else "Tócala con cada mano por separado antes de seguir."
        }
        if (clean >= CLEAN_ROUNDS && step.id !in done) TutorProgress.setDone(ctx, uid, progKey, step.id, true)
    }
    // ---- Teclas que aprieta el alumno (en el piano o en la pantalla)
    var pressed by remember { mutableStateOf(emptySet<Int>()) }
    DisposableEffect(Unit) {
        val main = android.os.Handler(android.os.Looper.getMainLooper())
        val l: (MidiIn) -> Unit = { ev -> main.post { when (ev) {
            is MidiIn.NoteOn -> pressed = pressed + ev.pitch
            is MidiIn.NoteOff -> pressed = pressed - ev.pitch
            else -> {}
        } } }
        vm.midi.addListener(l)
        onDispose { vm.midi.removeListener(l) }
    }
    val screenKeys = remember { com.pianopro.core.midi.ScreenKeys(Output.ALTAVOZ, Output.PIANO) }
    DisposableEffect(Unit) { onDispose { screenKeys.clear().forEach { (p, out) -> vm.player.noteOffTo(out, p) } } }
    fun touch(p: Int, down: Boolean) {
        if (down) { vm.player.noteOnTo(screenKeys.down(p, output() == Output.PIANO), p, 96); vm.midi.inject(MidiIn.NoteOn(p, 80, System.nanoTime())) }
        else { screenKeys.up(p)?.let { vm.player.noteOffTo(it, p) }; vm.midi.inject(MidiIn.NoteOff(p, System.nanoTime())) }
    }

    if (outline) OutlineDialog(lesson, step.id, done, onOpen = { outline = false; open(it) }) { outline = false }
    technique?.let { t ->
        AlertDialog(onDismissRequest = { technique = null }, title = { Text(t.title) },
            text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { Text(t.how); Text("Cuándo se usa: " + t.whenToUse, color = Color(0xFF5A6270)) } },
            confirmButton = { TextButton(onClick = { technique = null }) { Text("Entendido") } })
    }

    val screenH = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp
    val headTop = remember(screenH) { floatArrayOf(0f, 0f) }   // cabecera ahora y sin desplazar la pantalla
    Row(Modifier.bringIntoViewRequester(head).onGloballyPositioned { headTop[0] = it.positionInRoot().y; headTop[1] = maxOf(headTop[1], headTop[0]) }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1f)) {
            Text(chapter.title + " · " + chapter.subtitle, style = MaterialTheme.typography.bodyMedium, color = Color(0xFF5A6270))
            val bars = step.fromBar?.let { f -> if (step.toBar == null || step.toBar == f) " · compás $f de la obra" else " · compases $f a ${step.toBar} de la obra" } ?: ""
            Text("Paso ${index + 1} de ${steps.size}" + bars + if (done.isNotEmpty()) " · ${steps.count { it.id in done }} superados" else "", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
        }
        OutlinedButton(onClick = { outline = true }) { Text("Índice") }
    }
    Progress(steps.count { it.id in done }.toDouble() / steps.size)

    val explain: @Composable () -> Unit = {
        SectionCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(step.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Navy, modifier = Modifier.weight(1f))
                if (step.id in done) Icon(Icons.Filled.CheckCircle, "Paso superado", tint = OkGreen)
            }
            Text(step.say, fontSize = 17.sp, lineHeight = 24.sp)
            Text("✓ " + step.check, style = MaterialTheme.typography.bodyMedium, color = Color(0xFF2E6B34))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(selected = voiceOn, onClick = {
                    voiceOn = !voiceOn; TutorProgress.setVoice(ctx, voiceOn)
                    if (voiceOn) voice.say(step.say) else voice.stop()
                }, label = { Text(if (voiceOn) "🔊 Voz" else "🔇 Voz") })
                if (voiceOn && voice.available == true) AssistChip(onClick = { if (voice.speaking) voice.stop() else { vm.player.stop(); voice.say(step.say) } },
                    modifier = Modifier.widthIn(min = 124.dp), label = { Text(if (voice.speaking) "Callar" else "Oír otra vez") })
                if (voiceOn && voice.available != false) FilterChip(selected = voiceSettings, onClick = { voiceSettings = !voiceSettings }, label = { Text("Ajustes de la voz") })
                for (t in step.techniques) AssistChip(onClick = { technique = t }, label = { Text(t.title) })
            }
            if (voiceSettings && voiceOn && voice.available != false) {
                var onTablet by remember { mutableStateOf(TutorProgress.voiceOnTablet(ctx)) }
                var volume by remember { mutableStateOf(TutorProgress.voiceVolume(ctx) / 100f) }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for ((tablet, label) in listOf(true to "Voz por la tablet", false to "Voz por el piano"))
                        FilterChip(selected = onTablet == tablet, onClick = { onTablet = tablet; TutorProgress.setVoiceOnTablet(ctx, tablet); voice.outputChanged() }, label = { Text(label) })
                }
                Text("Volumen de la voz: ${Math.round(volume * 100)} %", style = MaterialTheme.typography.bodySmall)
                androidx.compose.material3.Slider(value = volume, onValueChange = { volume = it; TutorProgress.setVoiceVolume(ctx, Math.round(it * 100)); voice.volumeChanged() }, valueRange = 0.1f..1f)
            }
            if (voiceOn && voice.available == false) Text("Este aparato no tiene voz en español. Se instala en Ajustes de Android > Salida de texto a voz.", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
        }
    }
    // La partitura va pegada al teclado, en una ventana que sigue sola al compás que suena
    val sheetScroll = rememberScrollState()
    LaunchedEffect(step.id, drillIdx) { sheetScroll.scrollTo(0) }
    // Alto de esa ventana: el que necesita el sistema más alto, sin que el teclado de debajo se salga de la pantalla
    val density = androidx.compose.ui.platform.LocalDensity.current
    val pageEnd = androidx.compose.ui.platform.LocalWindowInfo.current.containerSize.height - WindowInsets.systemBars.getBottom(density)
    val usualSheet = (screenH * 0.27f).coerceIn(150f, 270f).toInt()
    var sheetTop by remember(screenH) { mutableIntStateOf(-1) }   // dónde empieza la ventana con la pantalla sin desplazar (px)
    var systems by remember(score) { mutableStateOf(emptyList<com.pianopro.core.notation.SystemBox>()) }
    val actions: @Composable () -> Unit = {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Button(onClick = { if (listening) silence() else listen() }, modifier = Modifier.height(50.dp)) { Text(if (listening) "■ Parar" else "▶ Ver y escuchar", maxLines = 1) }
            if (!drill.listenOnly) {
                if (pr.running) Button(onClick = { silence() }, modifier = Modifier.height(50.dp), colors = ButtonDefaults.buttonColors(containerColor = BadRed)) { Text("■ Parar") }
                else {
                    Button(onClick = { practice(PracticeMode.WAIT) }, modifier = Modifier.height(50.dp), colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Navy)) { Text("🎹 Ahora tú", maxLines = 1, fontWeight = FontWeight.Bold) }
                    OutlinedButton(onClick = { practice(PracticeMode.TEMPO) }, modifier = Modifier.height(50.dp)) { Text("Al ritmo", maxLines = 1) }
                }
            }
        }
    }
    // Qué toca ahora y cómo ha ido la última vuelta.
    val status: @Composable () -> Unit = {
        Column {
            when {
                pr.running -> Text(pr.prompt, fontWeight = FontWeight.SemiBold, color = if (pr.cursorWrong) BadRed else Navy)
                drill.listenOnly -> Text("Este ejercicio es solo para escuchar.", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                else -> Text("«Ahora tú» espera a que aciertes cada nota; «Al ritmo» no se para. " + if (pianoName != null) "Toca en tu piano." else "Toca en tu piano conectado o en las teclas de la pantalla.",
                    style = MaterialTheme.typography.bodySmall, color = Color.Gray)
            }
            result?.let { Text(it, fontWeight = FontWeight.SemiBold, color = if (clean > 0) OkGreen else Color(0xFF8A5A00)) }
        }
    }
    val options: @Composable () -> Unit = {
        Column {
            FlowRow(itemVerticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Velocidad", style = MaterialTheme.typography.bodySmall)
                for (v in listOf(0.5, 0.75, 1.0)) FilterChip(selected = speed == v, onClick = { speed = v; if (listening) listen() else if (pr.running) silence() },
                    label = { Text("${(v * 100).roundToInt()} %") })
                Text("${(score.baseTempo * speed).roundToInt()} negras/min", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                FilterChip(selected = repeat, onClick = { repeat = !repeat }, label = { Text("Repetir") })
                FilterChip(selected = sheetOn, onClick = { sheetOn = !sheetOn; TutorProgress.setSheet(ctx, sheetOn) }, label = { Text("Partitura") })
                if (canSend) FilterChip(selected = vm.output == Output.PIANO, onClick = { silence(); vm.output = if (vm.output == Output.PIANO) Output.ALTAVOZ else Output.PIANO }, label = { Text("Sonar en mi piano") })
            }
            if (twoHands && !drill.listenOnly) FlowRow(itemVerticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Tú tocas", style = MaterialTheme.typography.bodySmall)
                for (h in HandSelection.values()) FilterChip(selected = hand == h, onClick = { if (pr.running) silence(); hand = h }, label = { Text(h.etiqueta) })
            }
        }
    }
    val stepButtons: @Composable () -> Unit = {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = { open(steps[index - 1].id) }, enabled = index > 0, modifier = Modifier.weight(1f).height(50.dp)) { Text("Anterior", maxLines = 1) }
            OutlinedButton(onClick = { TutorProgress.setDone(ctx, uid, progKey, step.id, step.id !in done) }, modifier = Modifier.weight(1f).height(50.dp)) {
                Text(if (step.id in done) "✓ Superado" else "Ya me sale", maxLines = 1)
            }
            Button(onClick = { open(steps[index + 1].id) }, enabled = index < steps.lastIndex, modifier = Modifier.weight(1f).height(50.dp)) { Text("Siguiente", maxLines = 1) }
        }
    }
    val play: @Composable (Boolean) -> Unit = { wide ->
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (step.drills.size > 1) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                step.drills.forEachIndexed { i, d -> FilterChip(selected = i == drillIdx, onClick = { silence(); drillIdx = i }, label = { Text(d.label) }) }
            }
            // En horizontal hay poca altura: los botones y lo que toca ahora van arriba, a la vista con la partitura y el teclado
            if (wide) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) { actions(); status() }
            val fall = if (!wide) (if (sheetOn) 100.dp else 130.dp) else if (sheetOn) 48.dp else 88.dp
            val keyHeight = if (wide) 100.dp else 118.dp; val handRoom = if (wide) 50.dp else 62.dp
            val room = if (sheetTop < 0) usualSheet else maxOf(usualSheet, with(density) { (pageEnd - sheetTop).toDp() - (fall + keyHeight + handRoom) - 12.dp }.value.toInt())
            val sheetH = ScoreWindow.height(systems, room, usualSheet)
            // Obras de notas muy separadas: ni con la partitura pequeña cabe todo. Al sonar se baja lo justo para ver partitura y teclado enteros
            LaunchedEffect(playing, pr.running, sheetH > room, drillIdx) { if (sheetOn && sheetH > room && (playing || pr.running)) { withFrameNanos { }; stage.bringIntoView() } }
            Column(Modifier.bringIntoViewRequester(stage), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // Mientras suena no se vuelve a medir: un aviso de otra línea no debe redibujar la partitura
            if (sheetOn) Column(Modifier.fillMaxWidth().onGloballyPositioned { if (!playing && !pr.running) sheetTop = (it.positionInRoot().y - headTop[0] + headTop[1]).roundToInt() }
                .heightIn(max = sheetH.dp).verticalScroll(sheetScroll)) {
                SheetMusic(score, cursorBeat = if (playing) playState.beat else if (pr.running) pr.cursorBeat else null,
                    cursorWrong = pr.running && pr.cursorWrong, cursorHint = pr.running && pr.cursorHint, window = sheetScroll, windowRoom = room, onSystems = { systems = it }, bars = menu)
            }
            TutorKeyboard(score, keys, beat = { beat.doubleValue }, showPedal = drill.pedal, pressed = pressed, fall = fall,
                keyHeight = keyHeight, handRoom = handRoom, onKey = { p, d -> touch(p, d) })
            }
            if (!wide) { actions(); status(); options() }
        }
    }
    // En la tablet en horizontal, la explicación va al lado del teclado
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth >= 840.dp) Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(Modifier.weight(0.36f), verticalArrangement = Arrangement.spacedBy(12.dp)) { explain(); stepButtons(); options() }
            Column(Modifier.weight(0.64f)) { play(true) }
        } else Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { explain(); play(false); stepButtons() }
    }
    if (!lesson.written) Text("Lección preparada a partir de las notas de la partitura. Los dedos y el reparto entre manos son una propuesta: cámbialos si tu mano pide otros.",
        style = MaterialTheme.typography.bodySmall, color = Color.Gray)
}

/** Todos los pasos de la lección, para saltar a cualquiera. */
@Composable
private fun OutlineDialog(lesson: Lesson, current: String, done: Set<String>, onOpen: (String) -> Unit, onDismiss: () -> Unit) {
    val rows = remember(lesson) { lesson.chapters.flatMap { c -> listOf<Any>(c) + c.steps } }
    val state = rememberLazyListState(initialFirstVisibleItemIndex = maxOf(0, rows.indexOfFirst { it is com.pianopro.core.tutor.TutorStep && it.id == current } - 2))
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Índice de la lección") }, confirmButton = { TextButton(onClick = onDismiss) { Text("Cerrar") } }, text = {
        LazyColumn(Modifier.heightIn(max = 460.dp), state = state) {
            items(rows) { r ->
                if (r is com.pianopro.core.tutor.Chapter) Column(Modifier.padding(top = 12.dp, bottom = 2.dp)) {
                    Label(r.title); Text(r.subtitle, style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                }
                else if (r is com.pianopro.core.tutor.TutorStep) Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(if (r.id == current) Color(0xFFFFF1D6) else Color.Transparent)
                    .clickable { onOpen(r.id) }.heightIn(min = 44.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(r.title, modifier = Modifier.weight(1f), fontWeight = if (r.id == current) FontWeight.Bold else FontWeight.Normal)
                    if (r.id in done) Icon(Icons.Filled.CheckCircle, "Superado", tint = OkGreen, modifier = Modifier.size(20.dp))
                }
            }
        }
    })
}
