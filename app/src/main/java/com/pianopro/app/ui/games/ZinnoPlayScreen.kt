package com.pianopro.app.ui.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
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
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pianopro.app.audio.Output
import com.pianopro.app.midi.MidiIn
import com.pianopro.app.ui.MainViewModel
import com.pianopro.app.ui.Navy
import com.pianopro.app.ui.OkGreen
import com.pianopro.app.ui.PScaffold
import com.pianopro.core.game.ChordEar
import com.pianopro.core.game.GameChord
import com.pianopro.core.game.GameHands
import com.pianopro.core.game.GameNote
import com.pianopro.core.game.ZinnoLevel
import com.pianopro.core.game.ZinnoLevels
import com.pianopro.core.game.ZinnoRun
import com.pianopro.core.game.ZinnoScene
import com.pianopro.core.midi.ScreenKeys
import kotlinx.coroutines.delay

private enum class Phase { EXPLICA, PREPARADO, JUEGA, PAUSA, FIN }

/** Una pantalla de «Zinno Kong»: explica los acordes nuevos, se juega y, al acabar, se sigue con la siguiente sin salir. */
@Composable
fun ZinnoPlayScreen(vm: MainViewModel, first: Int) {
    val uid = vm.store.currentUser?.id ?: return
    val piano by vm.midi.connected.collectAsStateWithLifecycle()
    val canSend by vm.midi.canSend.collectAsStateWithLifecycle()
    var number by remember { mutableIntStateOf(first) }
    val levels = ZinnoLevels.of(GameStore.zinnoExtras)
    val level = levels.level(number) ?: return
    var phase by remember { mutableStateOf(if (level.fresh.isEmpty()) Phase.PREPARADO else Phase.EXPLICA) }
    var lesson by remember { mutableStateOf(level.fresh) }
    /** Veces que se ha perdido cada pantalla en esta visita: va un poco más despacio. */
    val lost = remember { mutableStateMapOf<Int, Int>() }
    val calm = 1.0 - 0.08 * (lost[number] ?: 0).coerceAtMost(3)
    var take by remember { mutableIntStateOf(0) }                       // cada partida, nueva
    val hands = GameStore.hands
    val run = remember(number, take, calm, hands) { ZinnoRun(level, calm, hands) }
    val scene = remember(run) { ZinnoScene(run) }
    val toPiano = canSend && !GameStore.retro
    val bitmap = remember { android.graphics.Bitmap.createBitmap(ZinnoScene.WIDTH, ZinnoScene.HEIGHT, android.graphics.Bitmap.Config.ARGB_8888) }
    var frame by remember { mutableIntStateOf(0) }
    var pressed by remember { mutableStateOf(emptySet<Int>()) }
    var hint by remember { mutableStateOf(emptyMap<Int, Int>()) }
    val keys = gameKeys(level.octaves.isNotEmpty(), hands == GameHands.DOS)
    val clock = remember(run) { longArrayOf(0L) }                       // hora del pulso 0
    val sound = remember(run) { arrayOfNulls<GameSound>(1) }
    val nanosPerBeat = 60e9 / run.bpm

    fun paint() { val c = scene.draw(); bitmap.setPixels(c.pixels, 0, c.width, 0, 0, c.width, c.height); frame++ }
    fun pause() { if (phase == Phase.JUEGA) { phase = Phase.PAUSA; sound[0]?.silence() } }
    fun play() {
        vm.player.stop()
        val now = System.nanoTime()
        clock[0] = now - (run.beat * nanosPerBeat).toLong()
        val s = sound[0]
        if (s == null) sound[0] = GameSound(vm.synth, vm.midi, run, toPiano).also { it.start(clock[0]) } else s.resume(clock[0], run.beat)
        phase = Phase.JUEGA
    }
    fun open(n: Int) { number = n; lesson = levels.level(n)!!.fresh; take++; phase = if (lesson.isEmpty()) Phase.PREPARADO else Phase.EXPLICA }

    // Lo que se toca, en el piano o en la pantalla (que entra por el mismo sitio)
    val heard = rememberUpdatedState<(MidiIn) -> Unit> { ev ->
        val at = (ev.timeNanos - clock[0]) / nanosPerBeat
        when (ev) {
            is MidiIn.NoteOn -> { pressed = pressed + ev.pitch; if (phase == Phase.JUEGA) run.keyDown(ev.pitch, at) }
            is MidiIn.NoteOff -> { pressed = pressed - ev.pitch; if (phase == Phase.JUEGA || phase == Phase.PAUSA) run.keyUp(ev.pitch, run.beat) }
            else -> {}
        }
    }
    DisposableEffect(Unit) {
        val main = android.os.Handler(android.os.Looper.getMainLooper())
        val l: (MidiIn) -> Unit = { ev -> main.post { heard.value(ev) } }
        vm.midi.addListener(l)
        // Una nota muda: la salida de sonido se abre ya y al empezar está medida
        vm.synth.game(GameNote.Part.EFECTO, 60, 0f, System.nanoTime() + 50_000_000, 6_000_000_000)
        onDispose { vm.midi.removeListener(l); sound[0]?.silence(); vm.synth.chip.clear() }
    }
    val screenKeys = remember { ScreenKeys(Output.ALTAVOZ, Output.PIANO) }
    DisposableEffect(Unit) { onDispose { screenKeys.clear().forEach { (p, out) -> vm.player.noteOffTo(out, p) } } }
    fun touch(p: Int, down: Boolean) {
        if (down) { vm.player.noteOnTo(screenKeys.down(p, canSend), p, 96); vm.midi.inject(MidiIn.NoteOn(p, 80, System.nanoTime())) }
        else { screenKeys.up(p)?.let { vm.player.noteOffTo(it, p) }; vm.midi.inject(MidiIn.NoteOff(p, System.nanoTime())) }
    }
    // Se va a otra app: la partida espera. Y mientras se juega, la pantalla no se apaga
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { pause() }
    val view = LocalView.current
    DisposableEffect(Unit) { val before = view.keepScreenOn; view.keepScreenOn = true; onDispose { view.keepScreenOn = before } }

    DisposableEffect(run) { paint(); hint = emptyMap(); onDispose { sound[0]?.silence() } }
    LaunchedEffect(run, phase) {
        if (phase != Phase.JUEGA) return@LaunchedEffect
        while (true) {
            withFrameNanos { }
            val now = System.nanoTime()
            run.update((now - clock[0]) / nanosPerBeat)
            sound[0]?.update(now, run.takeCues())
            hint = if (run.hint) run.now?.let { it.chord.fingering(it.octave, hands) }.orEmpty() else emptyMap()
            paint()
            if (run.over) {
                if (run.state == ZinnoRun.State.GANADA) GameStore.save(uid, GameStore.ZINNO, level.id, run.stars)
                sound[0]?.silence(); phase = Phase.FIN
                break
            }
        }
    }

    // En el móvil, con «Pausa» al lado, el título entero no cabe
    val title = if (phase == Phase.JUEGA && LocalConfiguration.current.screenWidthDp < 600) "Pantalla $number" else "$ZINNO_TITLE · Pantalla $number"
    PScaffold(vm, title, scroll = false, actions = {
        if (phase == Phase.JUEGA) TextButton(onClick = { pause() }) { Text("Pausa", color = Color.White) }
    }) {
        if (phase == Phase.EXPLICA) {
            Lesson(vm, lesson, hands, pressed, onKey = if (piano == null) ::touch else null, Modifier.weight(1f)) { phase = Phase.PREPARADO }
            return@PScaffold
        }
        val screenH = LocalConfiguration.current.screenHeightDp
        Box(Modifier.fillMaxWidth().weight(1f).background(Color(0xFF17142B), androidx.compose.foundation.shape.RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                frame
                val k = minOf(size.width / ZinnoScene.WIDTH, size.height / ZinnoScene.HEIGHT); val w = (ZinnoScene.WIDTH * k).toInt(); val h = (ZinnoScene.HEIGHT * k).toInt()
                drawImage(bitmap.asImageBitmap(), dstOffset = IntOffset(((size.width - w) / 2).toInt(), ((size.height - h) / 2).toInt()), dstSize = IntSize(w, h), filterQuality = FilterQuality.None)
            }
            Column(Modifier.verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
                when (phase) {
                    Phase.PREPARADO -> GameCard("Pantalla $number, ${level.speed.label}") {
                        Text("Acordes: " + level.pool.joinToString(", ") { it.symbol }, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        Text("Toca el del cartel antes de que se acabe la barra, con las notas en el orden que quieras." + if (level.octaves.isEmpty()) " Vale en cualquier octava." else "", textAlign = TextAlign.Center)
                        if (level.pool.any { it.inversion > 0 }) Text("Si lleva barra, la nota de detrás tiene que ser la más grave. Sin barra, vale cualquier posición.", textAlign = TextAlign.Center, color = Navy)
                        if (level.octaves.isNotEmpty()) Text((if (level.newOctave) "Novedad: el" else "El") + " cartel dice en qué octava. La 4 empieza en el Do central" + (if (3 in level.octaves) ", la 3 está debajo" else "") + " y la 5, encima. Cuenta la nota más baja del acorde.", textAlign = TextAlign.Center, color = Navy, fontWeight = if (level.newOctave) FontWeight.Bold else FontWeight.Normal)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            for ((h, label) in listOf(GameHands.UNA to "Una mano", GameHands.DOS to "Dos manos"))
                                androidx.compose.material3.FilterChip(selected = hands == h, onClick = { GameStore.hands = h }, label = { Text(label) })
                        }
                        if (hands == GameHands.DOS) Text("Como en Piano moderno: el acorde con la derecha y, a la vez, el bajo con la izquierda (la nota que da nombre al acorde o, si lleva barra, la de detrás).", style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
                        if (calm < 1) Text("Esta vez va un poco más despacio.", color = OkGreen, fontWeight = FontWeight.Bold)
                        if (canSend) SoundSwitch()
                        Button(onClick = { play() }, modifier = Modifier.fillMaxWidth()) { Text("¡A jugar!") }
                        TextButton(onClick = { lesson = level.pool; phase = Phase.EXPLICA }) { Text("Repasar los acordes") }
                    }
                    Phase.PAUSA -> GameCard("En pausa") {
                        Button(onClick = { play() }, modifier = Modifier.fillMaxWidth()) { Text("Seguir") }
                        OutlinedButton(onClick = { take++; phase = Phase.PREPARADO }, modifier = Modifier.fillMaxWidth()) { Text("Empezar de nuevo") }
                        TextButton(onClick = { vm.back() }) { Text("Salir") }
                    }
                    Phase.FIN -> if (run.state == ZinnoRun.State.GANADA) GameCard("★".repeat(run.stars) + "☆".repeat(3 - run.stars)) {
                        Text(if (number == levels.count) "¡Zinna está a salvo y te sabes todos los acordes!" else if (level.speed == ZinnoLevel.Speed.RAPIDA) "¡Zinna está a salvo! Hasta que Zinno vuelva a las andadas…" else "¡Bien! Zinno se ha escapado en globo con Zinna. ¡A por él!", textAlign = TextAlign.Center)
                        if (run.missed.isNotEmpty()) Text("Para repasar: ${run.missed.joinToString(", ")}", color = Color(0xFF5A6270))
                        if (number < levels.count) Button(onClick = { open(number + 1) }, modifier = Modifier.fillMaxWidth()) { Text("Siguiente pantalla") }
                        OutlinedButton(onClick = { take++; phase = Phase.PREPARADO }, modifier = Modifier.fillMaxWidth()) { Text("Otra vez") }
                    } else GameCard("¡Casi!") {
                        Text("Hator recupera el aliento. Has saltado ${run.throws.count { it.solved != null }}, y se resiste ${run.missed.joinToString(", ")}.", textAlign = TextAlign.Center)
                        val again = { p: Phase -> lesson = run.missed.map { GameChord.of(it) }; lost[number] = (lost[number] ?: 0) + 1; take++; phase = p }
                        Button(onClick = { again(Phase.EXPLICA) }, modifier = Modifier.fillMaxWidth()) { Text("Practicarlo sin prisa") }
                        OutlinedButton(onClick = { again(Phase.PREPARADO) }, modifier = Modifier.fillMaxWidth()) { Text("Otra vez, un poco más despacio") }
                    }
                    else -> {}
                }
            }
        }
        val keysH = if (piano != null) (screenH * 0.14f).coerceIn(56f, 100f) else (screenH * 0.27f).coerceIn(90f, 210f)
        GameKeyboard(hint, pressed, keysH.dp, keys = keys, onKey = if (piano == null) ::touch else null)
    }
}

/** Por dónde suena la música del juego con el piano conectado. */
@Composable
private fun SoundSwitch() = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
    Text(if (GameStore.retro) "Música de consola antigua" else "La música la toca tu piano", Modifier.weight(1f))
    Switch(checked = GameStore.retro, onCheckedChange = { GameStore.retro = it })
}

/** Enseña los acordes de uno en uno: qué notas son, con qué dedos, cómo suena, y tres veces sin prisa. */
@Composable
private fun Lesson(vm: MainViewModel, chords: List<GameChord>, hands: GameHands, pressed: Set<Int>, onKey: ((Int, Boolean) -> Unit)?, modifier: Modifier, onDone: () -> Unit) {
    var index by remember(chords) { mutableIntStateOf(0) }
    val chord = chords.getOrNull(index) ?: return
    var times by remember(chords, index) { mutableIntStateOf(0) }
    var released by remember(chords, index) { mutableStateOf(false) }
    val next = { if (index < chords.lastIndex) index++ else onDone() }
    fun listen() {
        chord.keys.forEachIndexed { i, p -> vm.synth.game(GameNote.Part.MELODIA, p, 0.9f, System.nanoTime() + i * 350_000_000L, 320_000_000) }
        chord.keys.forEach { p -> vm.synth.game(GameNote.Part.MELODIA, p, 0.8f, System.nanoTime() + chord.keys.size * 350_000_000L + 100_000_000, 1_400_000_000) }
    }
    LaunchedEffect(chords, index) { delay(500); listen() }
    LaunchedEffect(pressed, index) {
        if (pressed.isEmpty()) { released = true; return@LaunchedEffect }
        val ear = ChordEar().apply { pressed.forEach { down(it, 1.0) } }
        if (released && times < 3 && ear.plays(chord, 0.0, null, hands)) { released = false; times++ }
    }
    LaunchedEffect(times) { if (times >= 3) { delay(900); next() } }
    Column(modifier.fillMaxWidth().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(if (chords.size > 1) "Acorde ${index + 1} de ${chords.size}" else if (chord.inversion > 0) "Tu inversión" else "Tu acorde", color = Color(0xFF5A6270))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(chord.symbol, fontSize = 64.sp, fontWeight = FontWeight.Bold, color = Navy)
            Column {
                Text(chord.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Navy)
                Text(chord.noteNames.joinToString(" – "), style = MaterialTheme.typography.titleMedium)
            }
        }
        Text(chord.how, Modifier.widthIn(max = 640.dp), textAlign = TextAlign.Center)
        Text(if (hands == GameHands.DOS) "La derecha toca el acorde con los dedos ${chord.plain.fingersRight.joinToString("-")} y la izquierda, a la vez, el bajo (${chord.bassName}) con el 5."
            else "Dedos: derecha ${chord.fingersRight.joinToString("-")}, izquierda ${chord.fingersLeft.joinToString("-")}. En el juego vale con cualquiera de las dos.", Modifier.widthIn(max = 640.dp), textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
        Text(if (times >= 3) "¡Ya lo tienes!" else "Tócalo tres veces, sin prisa: $times de 3", fontWeight = FontWeight.Bold, color = if (times > 0) OkGreen else Navy, style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { listen() }) { Text("Escuchar") }
            TextButton(onClick = { next() }) { Text("Ya me lo sé") }
        }
    }
    GameKeyboard(chord.fingering(hands = hands), pressed, (LocalConfiguration.current.screenHeightDp * 0.27f).coerceIn(90f, 210f).dp, keys = gameKeys(false, hands == GameHands.DOS), onKey = onKey)
}

