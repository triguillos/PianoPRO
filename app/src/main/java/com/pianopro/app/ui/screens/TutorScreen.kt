package com.pianopro.app.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import com.pianopro.app.ui.text
import com.pianopro.core.model.HandSelection
import com.pianopro.core.notation.ScoreWindow
import com.pianopro.core.practice.PracticePlan
import com.pianopro.core.tutor.Lesson
import com.pianopro.core.tutor.RoundPlayed
import com.pianopro.core.tutor.StepRules
import com.pianopro.core.tutor.Technique
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private const val KEY = "tutor"
private const val EXTRA_NOTICE = "Para quien ya conoce la obra. Si todavía la estás aprendiendo, sigue antes los pasos del Tutor."

/** El tutor de una obra: la enseña paso a paso, con voz, manos sobre el teclado y ejercicios para tocar. */
@Composable
fun TutorScreen(vm: MainViewModel, pieceId: String, itemId: String) {
    val piece = vm.piece(pieceId) ?: return
    val ctx = LocalContext.current
    val progKey = Arrangements.progressKey(piece)
    var lesson by remember(progKey) { mutableStateOf<Lesson?>(null) }
    var error by remember(progKey) { mutableStateOf<String?>(null) }
    var tramos by remember(progKey) { mutableStateOf<com.pianopro.core.practice.Tramos?>(null) }
    var phrases by remember(progKey) { mutableStateOf(emptyList<com.pianopro.core.practice.Phrase>()) }
    var attempt by remember { mutableIntStateOf(0) }
    // Al cambiar dedos desde la partitura, la lección se rehace con ellos sin dejar de verse la de antes
    var fingers by remember { mutableIntStateOf(com.pianopro.app.ui.FingerOverrides.version) }
    LaunchedEffect(progKey, attempt, fingers) {
        error = null
        runCatching {
            val score = vm.loadScore(piece)
            val target = vm.scores.targetTempo(piece, score)
            val errors = TeacherErrors.get(ctx, progKey)
            TutorProgress.recheck(ctx, vm.store.currentUser?.id, progKey, errors)
            val reach = com.pianopro.core.tutor.Reach.of(vm.store.currentUser?.hands)
            val uid = vm.store.currentUser?.id
            val (l, ph) = withContext(Dispatchers.Default) { TutorLessons.get(score, target, errors, piece.title, piece.composer, reach) to com.pianopro.core.practice.PhraseFinder.find(score) }
            phrases = ph
            // Lo aprendido en el ensayo guiado ya está superado aquí
            tramos = com.pianopro.app.ui.TramoStore.load(ctx, uid, progKey, piece, itemId, score, target, ph)?.also { com.pianopro.app.ui.TramoStore.toTutor(ctx, uid, progKey, it, l) }
            l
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
            else -> LessonView(vm, l, tramos, phrases, progKey, pieceId, itemId, onFingers = { fingers = com.pianopro.app.ui.FingerOverrides.version }) { vm.go(com.pianopro.app.ui.Screen.EvaluateS(pieceId, itemId)) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
private fun LessonView(vm: MainViewModel, lesson: Lesson, tramos: com.pianopro.core.practice.Tramos?, phrases: List<com.pianopro.core.practice.Phrase>, progKey: String, pieceId: String, itemId: String, onFingers: () -> Unit, onEvaluate: () -> Unit) {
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
    var stepId by rememberSaveable(progKey) { mutableStateOf(asked?.let { com.pianopro.core.tutor.LessonPlace.of(lesson, it)?.step?.id } ?: StepRules.resume(lesson, TutorProgress.last(ctx, uid, progKey), TutorProgress.done(ctx, uid, progKey))) }
    // La lección se ha rehecho con otros dedos: se sigue en el mismo sitio
    var before by remember(progKey) { mutableStateOf(lesson) }
    if (before !== lesson) { com.pianopro.core.tutor.LessonPlace.same(before, lesson, stepId)?.let { stepId = it }; before = lesson }
    val index = steps.indexOfFirst { it.id == stepId }.coerceAtLeast(0)
    /** El extra abierto («De memoria»), si lo hay. Va aparte: [stepId] sigue siendo el paso por el que va la lección. */
    var extraId by rememberSaveable(progKey) { mutableStateOf<String?>(null) }
    val extra = lesson.extras.firstOrNull { it.id == extraId }
    val step = extra ?: steps[index]
    val chapter = lesson.chapters.firstOrNull { c -> c.steps.any { it.id == step.id } }
    val done = remember(TutorProgress.version, progKey) { TutorProgress.done(ctx, uid, progKey) }

    // Lo que se aprende aquí lo sabe el ensayo guiado, que sigue desde ahí
    val known = remember(done, lesson, phrases) { com.pianopro.core.tutor.LessonKnown.of(lesson, done, phrases) }
    var shared by remember(progKey) { mutableStateOf(known) }
    LaunchedEffect(known) {
        if (known != shared || com.pianopro.app.ui.TramoStore.known(ctx, uid, progKey) == null) com.pianopro.app.ui.TramoStore.saveKnown(ctx, uid, progKey, known)
        shared = known
    }
    val today = remember(step.id) { com.pianopro.app.ui.TramoStore.today() }
    val tramo = tramos?.let { t -> (step.toBar ?: step.fromBar)?.let { b -> t.list.getOrNull(t.at(b)) } }
    /** Todas las frases del tramo salen ya con las dos manos y a tempo, y falta afianzarlo ensayando. */
    fun toSettle(t: com.pianopro.core.practice.Tramo) = t.learned == null && phrases.withIndex().filter { (_, p) -> p.fromBar >= t.from && p.toBar <= t.to }.all { (i, _) -> known.getOrNull(i) == com.pianopro.core.practice.Known.JUNTAS }
    var settle by remember { mutableStateOf<com.pianopro.core.practice.Tramo?>(null) }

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
    // Al alternar pasajes, la cuenta sigue de uno a otro
    val counting = if (step.rotate) -1 else drillIdx
    var clean by remember(step.id, counting) { mutableIntStateOf(0) }
    /** Con qué se está tocando (modo, velocidad y manos): si cambia, las vueltas seguidas empiezan de cero. */
    var playedWith by remember(step.id, counting) { mutableStateOf<Any?>(null) }
    var mode by remember { mutableStateOf(PracticeMode.WAIT) }
    /** Ensayo que arranca en cuanto se ponga el ejercicio siguiente. */
    var startNext by remember { mutableStateOf<PracticeMode?>(null) }
    var peek by remember(step.id, drillIdx) { mutableStateOf(false) }
    var peeked by remember(step.id, drillIdx) { mutableStateOf(false) }
    var finish by remember { mutableStateOf(false) }
    var seenOk by remember { mutableIntStateOf(0) }
    var seenWrong by remember { mutableIntStateOf(0) }
    var seenErrors by remember { mutableStateOf(emptyMap<Int, Int>()) }
    /** Para no dar por buenas vueltas que fallan siempre en el mismo compás; al alternar, cada pasaje lleva su cuenta. */
    val same = remember(step.id, counting) { HashMap<Int, com.pianopro.core.practice.SameBar>() }
    var result by remember(step.id, counting) { mutableStateOf<String?>(null) }

    val voice = remember { TutorVoice.open(ctx) }
    var listenJob by remember { mutableStateOf<Job?>(null) }
    val goToBars = remember { arrayOf<(IntRange) -> Boolean>({ false }) }
    val menu = com.pianopro.app.ui.rememberBarMenu(vm, pieceId, itemId, first = drill.sourceBar, around = step.fromBar?.let { it..(step.toBar ?: it) }, whole = false, voice = voice,
        onTutor = { goToBars[0](it) }, onFingers = onFingers, fingerHint = "El Tutor puede pasar alguna nota a la otra mano: esas llevan el dedo que él propone.")
    val listening = listenJob != null
    val spokenText = if (extra != null) "$EXTRA_NOTICE ${step.say}" else step.say
    fun silence() { startNext = null; listenJob?.cancel(); listenJob = null; vm.player.stop(); pr.stop(); voice.stop() }
    // El ensayo es el mismo de toda la app: al salir se le devuelve la velocidad que tenía
    DisposableEffect(Unit) {
        val s0 = pr.speed; val w0 = pr.waitSpeed
        onDispose { listenJob?.cancel(); vm.player.stop(); pr.stop(); voice.leave((ctx as? android.app.Activity)?.isChangingConfigurations == true); pr.speed = s0; pr.waitSpeed = w0 }
    }
    val head = remember { BringIntoViewRequester() }
    val stage = remember { BringIntoViewRequester() }   // partitura y teclado
    var spoken by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(step.id) {
        if (extra == null) TutorProgress.setLast(ctx, uid, progKey, step.id)
        // Al girar la tablet no se empieza otra vez: la voz sigue por donde iba
        if (voiceOn && spoken != step.id) voice.say(step.title + ". " + spokenText)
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
                val t0 = System.nanoTime()
                vm.player.play(scope, KEY, heard, output(), speed, writtenPedal = drill.pedal).join()
                // Escuchado hasta el final (si otra cosa corta la reproducción, no)
                val whole = heard.beatToMs(heard.notes.maxOf { it.startBeat }) / speed
                if (step.listenOnly && (System.nanoTime() - t0) / 1e6 >= whole * 0.9) TutorProgress.setDone(ctx, uid, progKey, setOf(step.id), true)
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
    fun practice(how: PracticeMode) {
        silence(); mode = how; peeked = peek
        val with = listOf(how, speed, hand)
        if (with != playedWith) { clean = 0; same.clear(); playedWith = with }
        if (!step.rotate) result = null
        seenOk = 0; seenWrong = 0; seenErrors = emptyMap()
        pr.speed = speed; pr.waitSpeed = speed
        val plan = PracticePlan(score, hand, 1, score.totalMeasures(), ease)
        pr.start(plan, how, accompany = hand != HandSelection.BOTH, loop = true, ramp = false, clicks = true, output = output(),
            targetTempo = score.baseTempo, continueOnError = false, following = true,
            togetherMs = if (pianoName != null) StepRules.TOGETHER_MS else StepRules.TOGETHER_SCREEN_MS, onPasses = keepPasses())
    }
    LaunchedEffect(step.id, drillIdx, startNext) { startNext?.let { practice(it) } }
    fun open(id: String) { silence(); if (lesson.extras.any { it.id == id }) extraId = id else { extraId = null; stepId = id } }
    goToBars[0] = go@{ bars ->
        val name = com.pianopro.core.teaching.Bars.text(bars.toList())
        val p = com.pianopro.core.tutor.LessonPlace.of(lesson, bars)
        if (p == null) { vm.toast = "El Tutor no tiene un paso para ${if (bars.count() == 1) "el" else "los"} $name."; return@go false }
        val moves = extra != null || p.step.id != stepId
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

    // ---- Vueltas del ensayo: cada ejercicio lleva su cuenta (ver StepRules)
    LaunchedEffect(pr.loops) {
        if (!pr.running || pr.loops == 0) return@LaunchedEffect
        val ok = pr.correct - seenOk; val bad = pr.wrong - seenWrong
        seenOk = pr.correct; seenWrong = pr.wrong
        val pct = if (ok + bad <= 0) 0 else 100 * ok / (ok + bad)
        val both = twoHands && hand == HandSelection.BOTH
        val why = StepRules.notCounted(step, drill, RoundPlayed(pct, speed, mode == PracticeMode.TEMPO, !twoHands || both, peeked))
        peeked = peek
        val needed = StepRules.roundsFor(step)
        val failed = pr.errorsByBar.mapValues { (b, n) -> n - (seenErrors[b] ?: 0) }.filterValues { it > 0 }; seenErrors = pr.errorsByBar
        val again = same.getOrPut(drillIdx) { com.pianopro.core.practice.SameBar() }.lap(failed)
        val ok90 = pct >= StepRules.CLEAN && again == null
        if (!ok90) clean = 0 else if (why == null) clean++
        val made = clean >= needed && ok90 && why == null
        val marks = if (made) StepRules.marks(step, drill, done) else emptySet()
        if (made) TutorProgress.setDone(ctx, uid, progKey, marks, true)
        val now = done + marks
        result = "Vuelta con un $pct %. " + when {
            pct >= StepRules.CLEAN && again != null -> "Pero siempre tropiezas en el compás ${(drill.sourceBar ?: 1) + again - 1}: no cuenta hasta que lo corrijas. Déjalo pulsado en la partitura y elige «Ensayar» para tocarlo suelto."
            !ok90 -> StepRules.advice(mode == PracticeMode.TEMPO, speed, both)
            why != null -> why
            made && step.id in marks -> "¡Paso superado!"
            made -> "¡Ejercicio hecho!" + (StepRules.next(step, drillIdx, now)?.takeIf { step.id !in now }?.let { " Sigue con «${step.drills[it].label}»." } ?: "")
            step.rotate -> "Van $clean de $needed pasajes limpios seguidos."
            else -> "Van $clean de $needed seguidas."
        }
        if (step.rotate) {
            val how = mode
            delay(900)   // que se apague la última nota y se lea el resultado
            while (menu.isOpen) delay(50)
            if (!pr.running) return@LaunchedEffect
            if (made) silence() else { silence(); drillIdx = StepRules.rotation(step, drillIdx); startNext = how }
        }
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

    fun rehearse() { silence(); com.pianopro.app.ui.TeacherLink.pendingGuided = pieceId; vm.go(com.pianopro.app.ui.Screen.PracticeS(pieceId, itemId)) }
    settle?.let { t -> AlertDialog(onDismissRequest = { settle = null }, title = { Text("Ya tocas los ${t.text()}") },
        text = { Text("Ahora toca afianzarlos en «Ensayar», que empieza ya con las dos manos. Después, déjalos reposar: mañana compruebas si salen a la primera y empiezas lo siguiente." + if (pianoName == null) " Para ensayar hace falta el piano conectado." else "") },
        confirmButton = { Button(onClick = { settle = null; rehearse() }) { Text("Ir a Ensayar") } },
        dismissButton = { TextButton(onClick = { settle = null; if (index < steps.lastIndex) open(steps[index + 1].id) else finish = true }) { Text("Seguir de todos modos") } }) }
    if (outline) OutlineDialog(lesson, step.id, done, onOpen = { outline = false; open(it) }) { outline = false }
    if (finish) FinishDialog(lesson, done, pianoName != null, onOpen = { finish = false; open(it) }, onEvaluate = { finish = false; silence(); onEvaluate() }) { finish = false }
    technique?.let { t ->
        AlertDialog(onDismissRequest = { technique = null }, title = { Text(t.title) },
            text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { Text(t.how); Text("Cuándo se usa: " + t.whenToUse, color = Color(0xFF5A6270)) } },
            confirmButton = { TextButton(onClick = { technique = null }) { Text("Entendido") } })
    }

    val counted = remember(lesson) { StepRules.counted(lesson) }
    val passed = counted.count { it.id in done }
    val screenH = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp
    val headTop = remember(screenH) { floatArrayOf(0f, 0f) }   // cabecera ahora y sin desplazar la pantalla
    val headButtons: @Composable () -> Unit = {
        if (extra != null) OutlinedButton(onClick = { open(stepId) }) { Text("Volver al paso ${index + 1}", maxLines = 1) }
        else if (lesson.extras.isNotEmpty()) OutlinedButton(onClick = { open(lesson.extras.first().id) }) { Text("De memoria", maxLines = 1) }
        OutlinedButton(onClick = { outline = true }) { Text("Índice", maxLines = 1) }
    }
    val narrow = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp < 600
    Row(Modifier.bringIntoViewRequester(head).onGloballyPositioned { headTop[0] = it.positionInRoot().y; headTop[1] = maxOf(headTop[1], headTop[0]) }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (chapter == null) Column(Modifier.weight(1f)) {
            Text("Extra · De memoria", style = MaterialTheme.typography.bodyMedium, color = Color(0xFF5A6270))
            Text("Opcional: no cuenta en los pasos de la lección", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
        } else Column(Modifier.weight(1f)) {
            Text(chapter.title + " · " + chapter.subtitle, style = MaterialTheme.typography.bodyMedium, color = Color(0xFF5A6270))
            val bars = step.fromBar?.let { f -> if (step.toBar == null || step.toBar == f) " · compás $f de la obra" else " · compases $f a ${step.toBar} de la obra" } ?: ""
            Text("Paso ${index + 1} de ${steps.size}" + bars + if (counted.isNotEmpty()) " · " + StepRules.remaining(lesson, done) else "", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
        }
        if (!narrow) headButtons()
    }
    if (narrow) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { headButtons() }
    Progress(passed.toDouble() / maxOf(1, counted.size))

    // Antes de algo nuevo: comprobar lo de otro día o, si hoy ya se ha aprendido un tramo, dejarlo reposar. Es un consejo: no cierra nada
    if (tramos != null && tramo != null && tramo.learned == null && !tramos.isCopy(tramos.list.indexOf(tramo)) && !pr.running) {
        val due = tramos.due(today).firstOrNull()?.let { tramos.list[it] }; val rest = tramos.today(today).takeIf { tramos.full(today) }
        if (due != null || rest != null) SectionCard(container = Color(0xFFFFF1D6)) {
            // En la misma línea: en horizontal, el teclado tiene que caber debajo
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (due != null) "Antes de empezar algo nuevo, comprueba en «Ensayar» si los ${due.text()} salen a la primera." else "Hoy ya has aprendido los ${rest!!.text()}. Lo mejor es dejarlos reposar y empezar estos mañana, pero puedes seguir.", modifier = Modifier.weight(1f))
                if (due != null) TextButton(onClick = { rehearse() }) { Text("Comprobarlo en Ensayar") }
            }
        }
    }

    val explain: @Composable () -> Unit = {
        SectionCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(step.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Navy, modifier = Modifier.weight(1f))
                if (step.id in done) Icon(Icons.Filled.CheckCircle, if (step.listenOnly) "Escuchado" else "Paso superado", tint = OkGreen)
            }
            if (extra != null) {
                Text(EXTRA_NOTICE, fontWeight = FontWeight.SemiBold, color = Color(0xFF8A5A00))
                if (lesson.extras.size > 1) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (e in lesson.extras) FilterChip(selected = e.id == extra.id, onClick = { open(e.id) }, label = { Text((if (e.id in done) "✓ " else "") + e.title) })
                }
            }
            Text(step.say, fontSize = 17.sp, lineHeight = 24.sp)
            Text("💡 " + step.check, style = MaterialTheme.typography.bodyMedium, color = Color(0xFF5A6270))
            Text(StepRules.condition(step), style = MaterialTheme.typography.bodyMedium, color = Color(0xFF2E6B34))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(selected = voiceOn, onClick = {
                    voiceOn = !voiceOn; TutorProgress.setVoice(ctx, voiceOn)
                    if (voiceOn) voice.say(spokenText) else voice.stop()
                }, label = { Text(if (voiceOn) "🔊 Voz" else "🔇 Voz") })
                if (voiceOn && voice.available == true) AssistChip(onClick = { if (voice.speaking) voice.stop() else { vm.player.stop(); voice.say(spokenText) } },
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
                    // En dorado, lo que cuenta para este ejercicio
                    val gold = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Navy)
                    val modes = listOf(PracticeMode.WAIT to "🎹 Ahora tú", PracticeMode.TEMPO to if (drill.timing) "🎹 Al ritmo" else "Al ritmo")
                    for ((m, label) in modes) if ((m == PracticeMode.TEMPO) == drill.timing) Button(onClick = { practice(m) }, modifier = Modifier.height(50.dp), colors = gold) { Text(label, maxLines = 1, fontWeight = FontWeight.Bold) }
                    else OutlinedButton(onClick = { practice(m) }, modifier = Modifier.height(50.dp)) { Text(label, maxLines = 1) }
                }
            }
        }
    }
    // Qué toca ahora y cómo ha ido la última vuelta.
    val hidden = step.memory && !peek && !playing
    val ahead = if (step.listenOnly || step.rotate || pr.running) null else StepRules.next(step, drillIdx, done)?.takeIf { drill.listenOnly || (StepRules.key(step, drill) in done && step.id !in done) }
    val status: @Composable () -> Unit = {
        Column {
            when {
                pr.running && hidden -> Text(if (pr.cursorWrong) "Esa no es. Prueba otra vez." else "Toca de memoria: ${drill.label.replaceFirstChar { it.lowercase() }}", fontWeight = FontWeight.SemiBold, color = if (pr.cursorWrong) BadRed else Navy)
                pr.running -> Text(pr.prompt, fontWeight = FontWeight.SemiBold, color = if (pr.cursorWrong) BadRed else Navy)
                drill.listenOnly && ahead != null -> Text("Primero escúchalo. Después lo tocas tú.", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                drill.listenOnly -> Text("Este ejercicio es solo para escuchar.", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                else -> Text("«Ahora tú» espera a que aciertes cada nota; «Al ritmo» no se para. " + if (pianoName != null) "Toca en tu piano." else "Toca en tu piano conectado o en las teclas de la pantalla.",
                    style = MaterialTheme.typography.bodySmall, color = Color.Gray)
            }
            result?.let { Text(it, fontWeight = FontWeight.SemiBold, color = if (clean > 0) OkGreen else Color(0xFF8A5A00)) }
            ahead?.let { i -> OutlinedButton(onClick = { silence(); drillIdx = i }) { Text("Ahora te toca: ${step.drills[i].label}") } }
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
            if (twoHands && !drill.listenOnly && !step.rotate) FlowRow(itemVerticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Tú tocas", style = MaterialTheme.typography.bodySmall)
                for (h in HandSelection.values()) FilterChip(selected = hand == h, onClick = { if (pr.running) silence(); hand = h }, label = { Text(h.etiqueta) })
            }
        }
    }
    val stepButtons: @Composable () -> Unit = {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (extra == null) OutlinedButton(onClick = { open(steps[index - 1].id) }, enabled = index > 0, modifier = Modifier.weight(1f).height(50.dp)) { Text("Anterior", maxLines = 1) }
            if (step.listenOnly) Text(if (step.id in done) "✓ Escuchado" else "", Modifier.weight(1f), color = OkGreen, textAlign = androidx.compose.ui.text.style.TextAlign.Center, maxLines = 1)
            else OutlinedButton(onClick = {
                // Al quitar la marca del paso se quitan también las de sus ejercicios
                if (step.id in done) { clean = 0; TutorProgress.setDone(ctx, uid, progKey, step.drills.map { StepRules.key(step, it) }.toSet() + step.id, false) }
                else TutorProgress.setDone(ctx, uid, progKey, setOf(step.id), true)
            }, modifier = Modifier.weight(1f).height(50.dp)) {
                Text(if (step.id in done) "✓ Superado" else "Ya me sale", maxLines = 1)
            }
            if (extra != null) Button(onClick = { open(stepId) }, modifier = Modifier.weight(1f).height(50.dp)) { Text("Volver al paso ${index + 1}", maxLines = 1) }
            else Button(onClick = {
                val next = steps.getOrNull(index + 1)
                // Al salir de un tramo que ya sale entero, se propone afianzarlo antes de aprender más
                if (tramo != null && tramos?.isCopy(tramos.list.indexOf(tramo)) != true && toSettle(tramo) && (next?.toBar ?: next?.fromBar)?.let { it in tramo.bars } != true) settle = tramo
                else if (index < steps.lastIndex) open(steps[index + 1].id) else { silence(); finish = true } }, modifier = Modifier.weight(1f).height(50.dp)) { Text(if (index < steps.lastIndex) "Siguiente" else "Terminar", maxLines = 1) }
        }
    }
    val play: @Composable (Boolean) -> Unit = { wide ->
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (step.drills.size > 1) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                step.drills.forEachIndexed { i, d -> FilterChip(selected = i == drillIdx, onClick = { silence(); drillIdx = i }, label = { Text((if (StepRules.key(step, d) in done) "✓ " else "") + d.label) }) }
            }
            // En horizontal hay poca altura: los botones y lo que toca ahora van arriba, a la vista con la partitura y el teclado
            if (wide) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) { actions(); status() }
            if (step.memory && !drill.listenOnly) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(if (peek) "Con la partitura a la vista, la vuelta no cuenta." else "Tócalo de memoria: la partitura está oculta.", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                OutlinedButton(onClick = { peek = !peek; if (peek) peeked = true }) { Text(if (peek) "Ocultar" else "Ver la partitura") }
            }
            val fall = if (!wide) (if (sheetOn) 100.dp else 130.dp) else if (sheetOn) 48.dp else 88.dp
            val keyHeight = if (wide) 100.dp else 118.dp; val handRoom = if (wide) 50.dp else 62.dp
            val room = if (sheetTop < 0) usualSheet else maxOf(usualSheet, with(density) { (pageEnd - sheetTop).toDp() - (fall + keyHeight + handRoom) - 12.dp }.value.toInt())
            val sheetH = ScoreWindow.height(systems, room, usualSheet)
            // Obras de notas muy separadas: ni con la partitura pequeña cabe todo. Al sonar se baja lo justo para ver partitura y teclado enteros
            LaunchedEffect(playing, pr.running, sheetH > room, drillIdx) { if (sheetOn && !hidden && sheetH > room && (playing || pr.running)) { withFrameNanos { }; stage.bringIntoView() } }
            Column(Modifier.bringIntoViewRequester(stage), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // Mientras suena no se vuelve a medir: un aviso de otra línea no debe redibujar la partitura
            if (sheetOn && !hidden) Column(Modifier.fillMaxWidth().onGloballyPositioned { if (!playing && !pr.running) sheetTop = (it.positionInRoot().y - headTop[0] + headTop[1]).roundToInt() }
                .heightIn(max = sheetH.dp).verticalScroll(sheetScroll)) {
                SheetMusic(score, cursorBeat = if (playing) playState.beat else if (pr.running) pr.cursorBeat else null,
                    cursorWrong = pr.running && pr.cursorWrong, cursorHint = pr.running && pr.cursorHint, window = sheetScroll, windowRoom = room, onSystems = { systems = it }, bars = menu)
            }
            TutorKeyboard(score, keys, beat = { beat.doubleValue }, showPedal = drill.pedal, pressed = pressed, fall = fall,
                keyHeight = keyHeight, handRoom = handRoom, hidden = hidden, onKey = { p, d -> touch(p, d) })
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
    val rows = remember(lesson) {
        val extra = com.pianopro.core.tutor.Chapter("extra", "Extra", "De memoria. Opcional, para quien ya conoce la obra", lesson.extras)
        (lesson.chapters + listOfNotNull(extra.takeIf { it.steps.isNotEmpty() })).flatMap { c -> listOf<Any>(c) + c.steps }
    }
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
                    if (r.listenOnly) Text(if (r.id in done) "Escuchado" else "Escuchar", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                    else if (r.id in done) Icon(Icons.Filled.CheckCircle, "Superado", tint = OkGreen, modifier = Modifier.size(20.dp))
                }
            }
        }
    })
}

/** Al terminar el último paso: lo que queda por superar y el salto a evaluar la obra. */
@Composable
private fun FinishDialog(lesson: Lesson, done: Set<String>, piano: Boolean, onOpen: (String) -> Unit, onEvaluate: () -> Unit, onDismiss: () -> Unit) {
    val left = remember(lesson, done) { StepRules.pending(lesson, done) }
    val total = remember(lesson) { StepRules.counted(lesson).size }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(if (left.isEmpty()) "¡Lección completa!" else "Has llegado al final") },
        // Mientras quede algo, lo principal es seguir; evaluar se puede siempre, en segundo plano
        confirmButton = {
            if (left.isNotEmpty()) Button(onClick = { onOpen(left.first().id) }) { Text("Seguir con lo que falta") }
            else if (piano) Button(onClick = onEvaluate) { Text("Evaluar la obra") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cerrar") }
            if (left.isNotEmpty() && piano) TextButton(onClick = onEvaluate) { Text("Evaluar la obra") }
        }, text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (left.isEmpty()) "Has superado los $total pasos." else "Has superado ${total - left.size} de $total pasos. " + (if (left.size == 1) "Te queda este. Tócalo para abrirlo:" else "Te quedan estos. Toca uno para abrirlo:"))
                if (!piano) Text("Para evaluar la obra, conecta el piano.", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                if (left.isNotEmpty()) LazyColumn(Modifier.heightIn(max = 320.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(left) { s ->
                        val c = lesson.chapters.first { c -> c.steps.any { it.id == s.id } }
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
                            .clickable { onOpen(s.id) }.heightIn(min = 48.dp).padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) { Text(s.title); Text(c.title, style = MaterialTheme.typography.bodySmall, color = Color.Gray) }
                            Text("›", fontSize = 24.sp, color = Navy)
                        }
                    }
                }
                if (lesson.extras.isNotEmpty()) Text("Pulsa el botón «De memoria» si quieres que te ayude a memorizar la obra.")
            }
        })
}
