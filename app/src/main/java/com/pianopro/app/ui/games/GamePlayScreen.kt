package com.pianopro.app.ui.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pianopro.app.audio.Output
import com.pianopro.app.midi.MidiIn
import com.pianopro.app.ui.KeyRange
import com.pianopro.app.ui.MainViewModel
import com.pianopro.app.ui.OkGreen
import com.pianopro.app.ui.PScaffold
import com.pianopro.app.ui.TutorProgress
import com.pianopro.app.ui.tabletSpeaker
import com.pianopro.core.game.GameNote
import com.pianopro.core.game.GameRun
import com.pianopro.core.game.GameScene
import com.pianopro.core.game.GameScore
import com.pianopro.core.game.GameSpeed
import com.pianopro.core.game.PixelCanvas
import com.pianopro.core.midi.ScreenKeys

private enum class Phase { EXPLICA, PREPARADO, JUEGA, PAUSA, FIN }

/** Lo que hace falta para enseñar algo antes de jugar: qué se aprieta y con qué se toca (null = con el piano). */
class LessonKeys(val vm: MainViewModel, val pressed: Set<Int>, val onKey: ((Int, Boolean) -> Unit)?, val modifier: Modifier)

/** Una pantalla de un juego: con qué reglas se juega, qué se ve, qué suena y qué se cuenta. */
interface Stage {
    /** Con qué número se guardan sus estrellas. */ val id: Int
    val speed: GameSpeed
    /** Trae algo nuevo, que se enseña antes de empezar. */ val fresh: Boolean
    /** Teclas que se ven. */ val keys: KeyRange
    fun run(calm: Double): GameRun
    fun score(run: GameRun): GameScore
    fun scene(run: GameRun): GameScene
    /** Enseña lo nuevo de la pantalla; con [only], lo que se ha resistido o, si va vacío, todo lo que sale. */
    @Composable fun Lesson(on: LessonKeys, only: Set<String>?, onDone: () -> Unit)
    /** La tarjeta de antes de empezar, sin los botones. */
    @Composable fun ColumnScope.Ready()
    /** El botón para volver a ver la explicación. */ val review: String
    fun wonText(run: GameRun): String
    fun lostText(run: GameRun): String
}

/** Una pantalla en la lista: su número, el de sus estrellas ([id]) y qué hay que tocar en ella. */
class GameItem(val number: Int, val id: Int, val speed: GameSpeed, val uses: String, val fresh: Boolean)
/** Algo nuevo y sus pantallas. */
class GameRow(val title: String, val items: List<GameItem>)

/** Un juego del Modo Juego. [store] es el nombre con el que se guarda; [settings], lo que cambia sus pantallas: si cambia, se vuelven a hacer. */
abstract class GameDef(val title: String, val store: String, /** De qué va, para la lista de juegos. */ val about: String, /** Lo que se lee antes de la primera partida. */ val story: String) {
    abstract val settings: Any
    abstract val rows: List<GameRow>
    abstract fun stage(number: Int): Stage?
    /** Una escena de muestra. */ abstract fun sample(): PixelCanvas
    /** Ajustes del juego, encima de la lista de pantallas. */
    @Composable open fun Options() {}
    val items get() = rows.flatMap { it.items }
    /** La pantalla por la que se va: la primera sin superar. */
    fun next(stars: Map<Int, Int>): GameItem = items.let { all -> all.firstOrNull { (stars[it.id] ?: 0) == 0 } ?: all.last() }
}

/** Juega una pantalla: explica lo nuevo, se juega y, al acabar, se sigue con la siguiente sin salir. */
@Composable
fun GamePlayScreen(vm: MainViewModel, game: GameDef, first: Int) {
    val uid = vm.store.currentUser?.id ?: return
    val piano by vm.midi.connected.collectAsStateWithLifecycle()
    val canSend by vm.midi.canSend.collectAsStateWithLifecycle()
    var number by remember { mutableIntStateOf(first) }
    val settings = game.settings
    val stage = remember(number, settings) { game.stage(number) } ?: return
    var phase by remember { mutableStateOf(if (stage.fresh) Phase.EXPLICA else Phase.PREPARADO) }
    /** Qué se explica: ver [Stage.Lesson]. */
    var only by remember { mutableStateOf<Set<String>?>(null) }
    /** Veces que se ha perdido cada pantalla en esta visita: va un poco más despacio. */
    val lost = remember { mutableStateMapOf<Int, Int>() }
    val calm = 1.0 - 0.08 * (lost[number] ?: 0).coerceAtMost(3)
    var take by remember { mutableIntStateOf(0) }                       // cada partida, nueva
    val run = remember(stage, take, calm) { stage.run(calm) }
    val scene = remember(run) { stage.scene(run) }
    val toPiano = canSend && !GameStore.retro
    val bitmap = remember { android.graphics.Bitmap.createBitmap(GameScene.WIDTH, GameScene.HEIGHT, android.graphics.Bitmap.Config.ARGB_8888) }
    var frame by remember { mutableIntStateOf(0) }
    var pressed by remember { mutableStateOf(emptySet<Int>()) }
    var hint by remember { mutableStateOf(emptyMap<Int, Int>()) }
    val clock = remember(run) { longArrayOf(0L) }                       // hora del pulso 0
    val sound = remember(run) { arrayOfNulls<GameSound>(1) }
    val nanosPerBeat = 60e9 / run.bpm

    fun paint() { val c = scene.draw(); bitmap.setPixels(c.pixels, 0, c.width, 0, 0, c.width, c.height); frame++ }
    fun pause() { if (phase == Phase.JUEGA) { phase = Phase.PAUSA; sound[0]?.silence() } }
    fun play() {
        vm.player.stop()
        run.alreadyDown(pressed)
        val now = System.nanoTime()
        clock[0] = now - (run.beat * nanosPerBeat).toLong()
        val s = sound[0]
        if (s == null) sound[0] = GameSound(vm.synth, vm.midi, stage.score(run), run.bpm, toPiano).also { it.start(clock[0]) } else s.resume(clock[0], run.beat)
        phase = Phase.JUEGA
    }
    fun open(n: Int) { number = n; only = null; take++; phase = if (game.stage(n)?.fresh == true) Phase.EXPLICA else Phase.PREPARADO }

    // Lo que se toca, en el piano o en la pantalla (que entra por el mismo sitio)
    val heard = rememberUpdatedState<(MidiIn) -> Unit> { ev ->
        val at = (ev.timeNanos - clock[0]) / nanosPerBeat
        when (ev) {
            is MidiIn.NoteOn -> { pressed = pressed + ev.pitch; if (phase == Phase.JUEGA) run.keyDown(ev.pitch, at) }
            is MidiIn.NoteOff -> { pressed = pressed - ev.pitch; if (phase == Phase.JUEGA || phase == Phase.PAUSA) run.keyUp(ev.pitch, run.beat) }
            else -> {}
        }
    }
    val view = LocalView.current
    DisposableEffect(Unit) {
        val main = android.os.Handler(android.os.Looper.getMainLooper())
        val l: (MidiIn) -> Unit = { ev -> main.post { heard.value(ev) } }
        vm.midi.addListener(l)
        // Por el altavoz de la tablet, como la voz, aunque el piano esté conectado
        if (TutorProgress.voiceOnTablet(view.context)) vm.synth.speaker = tabletSpeaker(view.context)
        // Una nota muda: la salida de sonido se abre ya y al empezar está medida
        vm.synth.game(GameNote.Part.EFECTO, 60, 0f, System.nanoTime() + 50_000_000, 6_000_000_000)
        onDispose { vm.midi.removeListener(l); sound[0]?.silence(); vm.synth.chip.clear(); vm.synth.speaker = null }
    }
    val screenKeys = remember { ScreenKeys(Output.ALTAVOZ, Output.PIANO) }
    DisposableEffect(Unit) { onDispose { screenKeys.clear().forEach { (p, out) -> vm.player.noteOffTo(out, p) } } }
    fun touch(p: Int, down: Boolean) {
        if (down) { vm.player.noteOnTo(screenKeys.down(p, canSend), p, 96); vm.midi.inject(MidiIn.NoteOn(p, 80, System.nanoTime())) }
        else { screenKeys.up(p)?.let { vm.player.noteOffTo(it, p) }; vm.midi.inject(MidiIn.NoteOff(p, System.nanoTime())) }
    }
    // Se va a otra app: la partida espera. Y mientras se juega, la pantalla no se apaga
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { pause() }
    DisposableEffect(Unit) { val before = view.keepScreenOn; view.keepScreenOn = true; onDispose { view.keepScreenOn = before } }

    DisposableEffect(run) { paint(); hint = emptyMap(); onDispose { sound[0]?.silence() } }
    LaunchedEffect(run, phase) {
        if (phase != Phase.JUEGA) return@LaunchedEffect
        while (true) {
            withFrameNanos { }
            val now = System.nanoTime()
            run.update((now - clock[0]) / nanosPerBeat)
            sound[0]?.update(now, run.takeCues())
            hint = run.keysToShow
            paint()
            if (run.over) {
                if (run.won) GameStore.save(uid, game.store, stage.id, run.stars)
                sound[0]?.silence(); phase = Phase.FIN
                break
            }
        }
    }

    // En el móvil, con «Pausa» al lado, el título entero no cabe
    val title = if (phase == Phase.JUEGA && LocalConfiguration.current.screenWidthDp < 600) "Pantalla $number" else "${game.title} · Pantalla $number"
    PScaffold(vm, title, scroll = false, actions = {
        if (phase == Phase.JUEGA) TextButton(onClick = { pause() }) { Text("Pausa", color = Color.White) }
    }) {
        if (phase == Phase.EXPLICA) {
            stage.Lesson(LessonKeys(vm, pressed, if (piano == null) ::touch else null, Modifier.weight(1f)), only) { phase = Phase.PREPARADO }
            return@PScaffold
        }
        val screenH = LocalConfiguration.current.screenHeightDp
        Box(Modifier.fillMaxWidth().weight(1f).background(Color(0xFF17142B), androidx.compose.foundation.shape.RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                frame
                val k = minOf(size.width / GameScene.WIDTH, size.height / GameScene.HEIGHT); val w = (GameScene.WIDTH * k).toInt(); val h = (GameScene.HEIGHT * k).toInt()
                drawImage(bitmap.asImageBitmap(), dstOffset = IntOffset(((size.width - w) / 2).toInt(), ((size.height - h) / 2).toInt()), dstSize = IntSize(w, h), filterQuality = FilterQuality.None)
            }
            Column(Modifier.verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
                when (phase) {
                    Phase.PREPARADO -> GameCard("Pantalla $number, ${stage.speed.label}") {
                        with(stage) { Ready() }
                        if (calm < 1) Text("Esta vez va un poco más despacio.", color = OkGreen, fontWeight = FontWeight.Bold)
                        if (canSend) SoundSwitch()
                        Button(onClick = { play() }, modifier = Modifier.fillMaxWidth()) { Text("¡A jugar!") }
                        TextButton(onClick = { only = emptySet(); phase = Phase.EXPLICA }) { Text(stage.review) }
                    }
                    Phase.PAUSA -> GameCard("En pausa") {
                        Button(onClick = { play() }, modifier = Modifier.fillMaxWidth()) { Text("Seguir") }
                        OutlinedButton(onClick = { take++; phase = Phase.PREPARADO }, modifier = Modifier.fillMaxWidth()) { Text("Empezar de nuevo") }
                        TextButton(onClick = { vm.back() }) { Text("Salir") }
                    }
                    Phase.FIN -> if (run.won) GameCard("★".repeat(run.stars) + "☆".repeat(3 - run.stars)) {
                        Text(stage.wonText(run), textAlign = TextAlign.Center)
                        if (run.missed.isNotEmpty()) Text("Para repasar: ${run.missed.joinToString(", ")}", color = Color(0xFF5A6270))
                        if (number < game.items.size) Button(onClick = { open(number + 1) }, modifier = Modifier.fillMaxWidth()) { Text("Siguiente pantalla") }
                        OutlinedButton(onClick = { take++; phase = Phase.PREPARADO }, modifier = Modifier.fillMaxWidth()) { Text("Otra vez") }
                    } else GameCard("¡Casi!") {
                        Text(stage.lostText(run), textAlign = TextAlign.Center)
                        val again = { p: Phase -> only = run.missed; lost[number] = (lost[number] ?: 0) + 1; take++; phase = p }
                        Button(onClick = { again(Phase.EXPLICA) }, modifier = Modifier.fillMaxWidth()) { Text("Practicarlo sin prisa") }
                        OutlinedButton(onClick = { again(Phase.PREPARADO) }, modifier = Modifier.fillMaxWidth()) { Text("Otra vez, un poco más despacio") }
                    }
                    else -> {}
                }
            }
        }
        val keysH = if (piano != null) (screenH * 0.14f).coerceIn(56f, 100f) else (screenH * 0.27f).coerceIn(90f, 210f)
        GameKeyboard(hint, pressed, keysH.dp, keys = stage.keys, onKey = if (piano == null) ::touch else null)
    }
}

/** Por dónde suena la música del juego con el piano conectado. */
@Composable
private fun SoundSwitch() = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
    Text(if (GameStore.retro) "Música de consola antigua, por " + (if (TutorProgress.voiceOnTablet(LocalView.current.context)) "la tablet" else "el piano") else "La música la toca tu piano", Modifier.weight(1f))
    Switch(checked = GameStore.retro, onCheckedChange = { GameStore.retro = it })
}
