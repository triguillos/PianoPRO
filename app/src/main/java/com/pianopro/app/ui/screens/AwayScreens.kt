package com.pianopro.app.ui.screens

import android.os.SystemClock
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pianopro.app.audio.MetroSound
import com.pianopro.app.audio.Output
import com.pianopro.app.midi.MidiIn
import com.pianopro.app.ui.AwayStore
import com.pianopro.app.ui.BadRed
import com.pianopro.app.ui.FigView
import com.pianopro.app.ui.Gold
import com.pianopro.app.ui.GroupTitle
import com.pianopro.app.ui.KeyboardView
import com.pianopro.app.ui.Label
import com.pianopro.app.ui.LastActivity
import com.pianopro.app.ui.MainViewModel
import com.pianopro.app.ui.Navy
import com.pianopro.app.ui.OkGreen
import com.pianopro.app.ui.PScaffold
import com.pianopro.app.ui.Screen
import com.pianopro.app.ui.SectionCard
import com.pianopro.app.ui.SheetMusic
import com.pianopro.app.ui.StaffView
import com.pianopro.app.ui.Tile
import com.pianopro.app.ui.TileGrid
import com.pianopro.app.ui.UiPrefs
import com.pianopro.app.ui.VolumeNoticeBar
import com.pianopro.core.away.AwayBlock
import com.pianopro.core.away.AwayEar
import com.pianopro.core.away.AwayPlanner
import com.pianopro.core.away.AwayProfile
import com.pianopro.core.away.AwayProfiles
import com.pianopro.core.away.AwayTask
import com.pianopro.core.away.Fig
import com.pianopro.core.away.NoteNames
import com.pianopro.core.away.RhythmTap
import com.pianopro.core.away.TapResult
import com.pianopro.core.away.TapStatus
import com.pianopro.core.curriculum.ItemKind
import com.pianopro.core.curriculum.Piece
import com.pianopro.core.curriculum.PieceSource
import com.pianopro.core.ear.EarKind
import com.pianopro.core.ear.EarNote
import com.pianopro.core.ear.EarSpec
import com.pianopro.core.ear.EarTraining
import com.pianopro.core.model.HandSelection
import com.pianopro.core.model.Score
import com.pianopro.core.model.ScoreNote
import com.pianopro.core.model.TempoChange
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.random.Random

private val GoodBg = Color(0xFFEFF7EF)
private val BadBg = Color(0xFFFFEBEE)
private val Early = Color(0xFF1E88E5)
private val Late = Color(0xFFEF6C00)

/** Lo que el alumno ya ha visto en el curso que sigue (ver [AwayProfiles.levelCourse]). */
private fun profileOf(vm: MainViewModel): AwayProfile {
    val user = vm.store.currentUser ?: return AwayProfiles.beginner
    val owner = LastActivity.get(user.id)?.let { LastActivity.owner(it.screen) }?.takeIf { com.pianopro.core.curriculum.UnitCourses.course(it) != null }
    return runCatching { AwayProfiles.of(user, owner) }.getOrDefault(AwayProfiles.beginner)
}

/** Lo que se escucha (oído y piezas) y el teclado de la pantalla van al piano si está conectado y elegido. */
@Composable
private fun soundsOnPiano(vm: MainViewModel): Boolean {
    val canSend by vm.midi.canSend.collectAsStateWithLifecycle()
    return vm.output == Output.PIANO && canSend
}

/** Tarjeta de Inicio: sin el piano delante es lo primero que se ofrece. */
@Composable
fun AwayHomeCard(vm: MainViewModel, uid: String, pianoOff: Boolean, modifier: Modifier = Modifier) {
    AwayStore.version
    val due = remember(uid, AwayStore.version, vm.store.currentUser?.history?.size) { AwayPlanner(profileOf(vm), AwayStore.get(uid), AwayStore.today()).dueCount() }
    SectionCard(modifier, onClick = { vm.go(Screen.Away) }, container = if (pianoOff) MaterialTheme.colorScheme.secondaryContainer else Color.White) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("📱", fontSize = 28.sp)
            Column(Modifier.weight(1f)) {
                Text("Sin piano", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Navy)
                Text(if (due > 0) "Tienes $due ${if (due == 1) "cosa" else "cosas"} que repasar hoy" else "Lectura, ritmo, teoría y oído, solo con la pantalla",
                    style = MaterialTheme.typography.bodyMedium, color = Color(0xFF5A6270))
            }
            Text("›", style = MaterialTheme.typography.headlineMedium, color = Navy)
        }
    }
}

@Composable
fun AwayScreen(vm: MainViewModel) {
    vm.store.data.collectAsStateWithLifecycle().value
    val uid = vm.store.currentUser?.id ?: return
    val state = remember(uid, AwayStore.version) { AwayStore.get(uid) }
    val profile = remember(uid, vm.store.currentUser?.history?.size) { profileOf(vm) }
    val today = AwayStore.today()
    // En «Piano moderno» el pentagrama llega más tarde: hasta entonces no hay notas que leer
    val readsNotes = profile.treble.isNotEmpty() || profile.bass.isNotEmpty()
    PScaffold(vm, "Sin piano") {
        Text("Para practicar cuando no tienes el piano: leer, medir y escuchar. Funciona sin internet. No sustituye al piano para los dedos.", style = MaterialTheme.typography.bodyMedium)
        // Aunque haya piano, el teclado en pantalla suena por la app
        VolumeNoticeBar(toPiano = false)
        SectionCard(container = Navy) {
            Label(profile.unitLabel?.let { "Según tu curso · $it" } ?: "Desde el principio", Gold)
            Text("Repaso sin piano", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Color.White)
            val due = remember(profile, state, today) { AwayPlanner(profile, state, today).dueCount() }
            Text((if (readsNotes) "Notas, ritmo, teoría y oído" else "Ritmo, teoría y oído") + ", solo con lo que ya has visto en el curso: entre 5 y 10 minutos." + if (due > 0) " Empieza por $due ${if (due == 1) "cosa que fallaste" else "cosas que fallaste"}." else "", color = Color(0xFFDCE3EE))
            Button(onClick = { vm.go(Screen.AwayRunS()) }, colors = ButtonDefaults.buttonColors(containerColor = Gold), modifier = Modifier.fillMaxWidth()) { Text("Empezar", fontWeight = FontWeight.Bold) }
            val streak = state.streak(today)
            val done = (state.days[today]?.sessions ?: 0) > 0
            if (done || streak > 1) Text((if (done) "Hoy ya has practicado. " else "") + (if (streak > 1) "Llevas $streak días seguidos." else ""), color = Gold, style = MaterialTheme.typography.bodyMedium)
        }
        GroupTitle("Practicar solo una cosa")
        TileGrid(listOfNotNull(
            if (!readsNotes) null else Tile("🎼", "Leer notas", "Toca en el teclado la nota escrita, cada vez con menos tiempo") { vm.go(Screen.AwayRunS(AwayBlock.NOTAS)) },
            Tile("👏", "Ritmo", "Lee el compás y márcalo con golpecitos") { vm.go(Screen.AwayRunS(AwayBlock.RITMO)) },
            Tile("💡", "Teoría", "Preguntas con dibujos y su explicación") { vm.go(Screen.AwayRunS(AwayBlock.TEORIA)) },
            Tile("👂", "Oído", "Escucha y elige qué ha sonado") { vm.go(Screen.AwayRunS(AwayBlock.OIDO)) },
        ))
        GroupTitle("Preparar tu próxima pieza")
        val next = remember(uid, vm.store.currentUser?.history?.size) { upcoming(vm) }
        if (next.isEmpty()) Text("Cuando empieces un curso, aquí aparecerán las piezas que te tocan.", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
        for (p in next) SectionCard(onClick = { vm.go(Screen.AwayPieceS(p.id)) }) {
            Text(p.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text(p.composer, style = MaterialTheme.typography.bodySmall)
        }
    }
}

private val NOT_AWAY = setOf(ItemKind.TECNICA, ItemKind.ACORDES, ItemKind.OIDO, ItemKind.PRIMERA_VISTA, ItemKind.TU_CANCION)

/** Las piezas que vienen ahora en el curso: las de la unidad en curso sin superar (sin técnica ni oído), y si no hay curso, las últimas canciones importadas. */
private fun upcoming(vm: MainViewModel): List<Piece> {
    val user = vm.store.currentUser ?: return emptyList()
    val calc = vm.calculator() ?: return emptyList()
    val owner = LastActivity.get(user.id)?.let { LastActivity.owner(it.screen) }
    // Las del curso que marca su nivel; si ya lo ha terminado, las del que tenga abierto
    val course = AwayProfiles.levelCourse(user, owner)?.let { if (calc.currentUnit(it) != null) it else AwayProfiles.courseOf(user, owner) }
    val out = mutableListOf<Piece>()
    if (course != null) calc.currentUnit(course)?.let { u ->
        // En un repaso, las obras que tocan hoy
        com.pianopro.core.progress.Reviews.active(user, course, com.pianopro.app.ui.startOfToday())?.second?.lines?.filter { !it.done && it.item.kind !in NOT_AWAY }?.mapTo(out) { it.piece }
        for (st in calc.stepState(u.step).items) {
            val it = st.item
            // A primera vista no se prepara: perdería su gracia
            if (st.done || it.optional || it.kind in NOT_AWAY || it.options.isEmpty()) continue
            // De una obra por escalones basta con la versión a tempo; de las que se eligen, la elegida
            val chosen = user.choices[it.id].orEmpty().firstNotNullOfOrNull { c -> it.options.firstOrNull { p -> p.id == c } }
            (if (com.pianopro.core.progress.Lessons.sequential(it)) it.options.last() else chosen ?: it.options.first()).let { p -> if (p.source !is PieceSource.Oido) out += p }
        }
    }
    if (out.isEmpty()) out += user.funPieces.sortedByDescending { it.addedAt }.take(3).mapNotNull { vm.piece("fun-" + it.id) }
    return out.distinctBy { it.id }.take(4)
}

// ====================================================================== sesión

/** Las preguntas de una sesión, una a una. [pieceId] = solo lo de esa pieza ([block] dice si notas o ritmos). */
@Composable
fun AwayRunScreen(vm: MainViewModel, block: AwayBlock?, pieceId: String?) {
    val uid = vm.store.currentUser?.id ?: return
    val today = remember { AwayStore.today() }
    val queue = remember { mutableStateListOf<AwayTask>() }
    var ready by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var round by remember { mutableIntStateOf(0) }
    var index by remember { mutableIntStateOf(0) }
    var hits by remember { mutableIntStateOf(0) }
    var total by remember { mutableIntStateOf(0) }
    var state by remember { mutableStateOf(AwayStore.get(uid)) }
    val failed = remember { mutableStateListOf<AwayTask>() }
    // Bloques de los que nunca ha contestado nada, según estaba al entrar
    val firstTime = remember { AwayStore.get(uid).cards.keys.map { it.substringBefore(':') }.toSet().let { seen -> AwayBlock.entries.filter { b ->
        when (b) { AwayBlock.NOTAS -> "nota"; AwayBlock.RITMO -> "ritmo"; AwayBlock.TEORIA -> "teoria"; AwayBlock.OIDO -> "oido" } !in seen } } }

    LaunchedEffect(round) {
        ready = false; index = 0; hits = 0; total = 0; failed.clear(); queue.clear()
        runCatching {
            val planner = AwayPlanner(profileOf(vm), state, today)
            if (pieceId != null) {
                val p = vm.piece(pieceId) ?: error("Pieza no encontrada")
                val s = vm.loadScore(p)
                withContext(Dispatchers.Default) { AwayProfiles.ofPiece(s).let { st -> if (block == AwayBlock.RITMO) planner.pieceRhythms(st, vm.scores.targetTempo(p, s) * 0.7) else planner.pieceNotes(st) } }
            } else withContext(Dispatchers.Default) { if (block == null) planner.session() else planner.block(block) }
        }.onSuccess { queue += it }.onFailure { error = it.message }
        ready = true
    }
    // La pantalla no se apaga mientras se piensa la respuesta
    val view = LocalView.current
    DisposableEffect(Unit) { val before = view.keepScreenOn; view.keepScreenOn = true; onDispose { view.keepScreenOn = before; vm.player.stop() } }

    fun answer(t: AwayTask, right: Boolean, slow: Boolean) {
        state = state.answered(t, right, today, slow)
        AwayStore.save(uid, state)
        if (!t.again) { total++; if (right) hits++ else failed += t }
        // Lo fallado vuelve una vez al final de su bloque, antes de cambiar de tema (o de clave), con un tope para que no se alargue sin fin
        if (!right && !t.again) {
            if (queue.count { it.again && it.block == t.block } >= AwayPlanner.maxRepeats(queue.count { !it.again && it.block == t.block })) return
            fun same(o: AwayTask) = o.block == t.block && (t !is AwayTask.Note || (o as AwayTask.Note).clef == t.clef)
            var at = index + 1
            while (at < queue.size && same(queue[at])) at++
            queue.add(at, t.repeated())
        }
    }
    fun next() {
        vm.player.stop()
        if (index + 1 >= queue.size) { state = state.sessionDone(today); AwayStore.save(uid, state) }
        index++
    }

    // «Siguiente» va fijo abajo: así se ve siempre, también con la tablet en horizontal y una explicación larga
    var onward by remember { mutableStateOf<(() -> Unit)?>(null) }
    PScaffold(vm, block?.label ?: "Repaso sin piano", bottomBar = {
        onward?.let { go ->
            Box(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).navigationBarsPadding().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                Button(onClick = { onward = null; go() }, modifier = Modifier.widthIn(max = com.pianopro.app.ui.MaxContentWidth).fillMaxWidth().padding(horizontal = 16.dp).height(54.dp)) { Text("Siguiente", fontSize = 17.sp) }
            }
        }
    }) {
        if (!ready) { Text("Preparando…", color = Color.Gray); return@PScaffold }
        if (queue.isEmpty()) {
            Text(error?.let { "No se ha podido preparar: $it" } ?: if (block == AwayBlock.RITMO) "Los ritmos de esta pieza (tresillos, compases compuestos o notas ligadas) no se pueden marcar con golpecitos todavía. Escúchala siguiendo la partitura."
                else "No hay nada que preguntar todavía.")
            OutlinedButton(onClick = { vm.back() }) { Text("Volver") }
            return@PScaffold
        }
        val task = queue.getOrNull(index)
        if (task == null) { Summary(vm, hits, total, failed, state.streak(today), again = { round++ }); return@PScaffold }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(task.block.label + if (task.again) " · otra vez" else "", fontWeight = FontWeight.Bold, color = Navy)
            LinearProgressIndicator(progress = { index.toFloat() / queue.size }, modifier = Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(4.dp)), color = Gold, trackColor = Color(0xFFE6E0D4))
            Text("${index + 1} de ${queue.size}", style = MaterialTheme.typography.bodySmall)
        }
        // La primera vez que sale cada tipo de pregunta se explica cómo va
        if (task.block in firstTime && queue.indexOfFirst { it.block == task.block } == index) SectionCard(container = Color(0xFFFFF8EA)) {
            Label("Cómo va")
            Text(when (task.block) {
                AwayBlock.NOTAS -> if ((task as? AwayTask.Note)?.clef == 'b') "Cada línea y cada espacio del pentagrama es una nota. La clave de fa marca el Fa en la cuarta línea, contando desde abajo; desde ahí, cada paso hacia arriba o hacia abajo es la nota vecina. Toca en el teclado la que veas."
                    else "Cada línea y cada espacio del pentagrama es una nota. La clave de sol marca el Sol en la segunda línea, contando desde abajo; desde ahí, cada paso hacia arriba o hacia abajo es la nota vecina. El Do central va debajo, en una línea suelta. Toca en el teclado la que veas."
                AwayBlock.RITMO -> "Lee el compás, espera a la cuenta y márcalo con golpecitos en la pantalla, un golpe por nota. Lo que importa es cuándo tocas."
                AwayBlock.TEORIA -> "Elige una respuesta. Si fallas no pasa nada: te explico por qué y mañana vuelve a salir."
                AwayBlock.OIDO -> "Escucha y elige lo que ha sonado. Puedes repetirlo las veces que quieras."
            })
        }
        key(round, index) {
            val offer: () -> Unit = { onward = ::next }
            DisposableEffect(Unit) { onDispose { onward = null } }
            when (task) {
                is AwayTask.Note -> {
                    val pool = queue.filterIsInstance<AwayTask.Note>().filter { it.clef == task.clef }.map { it.pitch }
                    NoteTask(vm, task, minOf(60, pool.min()), maxOf(64, pool.max()), state.paceMs, { r, s -> answer(task, r, s) }, ::next, offer)
                }
                is AwayTask.Rhythm -> RhythmTask(vm, task, { answer(task, it, false) }, offer)
                is AwayTask.Theory -> TheoryTask(task, { answer(task, it, false) }, offer)
                is AwayTask.Ear -> EarTask(vm, task, { answer(task, it, false) }, offer)
            }
        }
    }
}

private fun describe(t: AwayTask): String = when (t) {
    is AwayTask.Note -> "${NoteNames.es(t.name)} en clave de ${if (t.clef == 't') "sol" else "fa"}, ${NoteNames.place(t.name, t.clef)}"
    is AwayTask.Rhythm -> "un ritmo de ${t.beats}/4"
    is AwayTask.Theory -> t.question.topic + ": " + t.question.options.first().replaceFirstChar { it.lowercase() }
    is AwayTask.Ear -> "oído: " + when (t.kind) { AwayEar.COMPAS -> "reconocer un ritmo"; else -> earLabel(t.kind, t.answer).lowercase() }
}

@Composable
private fun Summary(vm: MainViewModel, hits: Int, total: Int, failed: List<AwayTask>, streak: Int, again: () -> Unit) {
    SectionCard(container = GoodBg) {
        Text("¡Repaso terminado!", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = OkGreen)
        Text("$hits aciertos de $total a la primera.")
        if (streak > 1) Text("Llevas $streak días seguidos.", fontWeight = FontWeight.Bold, color = Navy)
    }
    if (failed.isNotEmpty()) SectionCard {
        Label("Mañana vuelve a salir")
        val lines = failed.distinctBy { it.key }.groupingBy { describe(it) }.eachCount().entries.toList()
        for ((what, n) in lines.take(8)) Text("• " + what + if (n > 1) " ($n distintos)" else "")
        if (lines.size > 8) Text("…y ${lines.drop(8).sumOf { it.value }} más", color = Color.Gray)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = again, modifier = Modifier.weight(1f)) { Text("Otra tanda") }
        OutlinedButton(onClick = { vm.back() }, modifier = Modifier.weight(1f)) { Text("Terminar") }
    }
}

@Composable
internal fun Feedback(right: Boolean, text: String, picture: String? = null, pictureHeight: Dp = 260.dp) {
    SectionCard(container = if (right) GoodBg else BadBg) {
        Text(if (right) "¡Bien!" else "No era esa", fontWeight = FontWeight.Bold, color = if (right) OkGreen else BadRed)
        if (text.isNotBlank()) Text(text)
        if (picture != null) TheoryPicture(picture, pictureHeight)
    }
}

@Composable
private fun isWide() = LocalConfiguration.current.screenWidthDp >= 800

/** Pregunta y corrección: una debajo de otra o, si la pantalla es ancha, una al lado de la otra (para no tener que deslizar). */
@Composable
private fun SideBySide(left: @Composable () -> Unit, right: (@Composable () -> Unit)?) {
    if (isWide() && right != null) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) { left() }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) { right() }
    } else Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { left(); right?.invoke() }
}

/** Dibujo de la teoría (los mismos que en las lecciones), de assets/teoria. */
@Composable
private fun TheoryPicture(id: String, maxHeight: Dp = 260.dp) {
    val ctx = LocalContext.current
    val img = remember(id) { runCatching { ctx.assets.open("teoria/$id.png").use { android.graphics.BitmapFactory.decodeStream(it) }.asImageBitmap() }.getOrNull() } ?: return
    var big by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(Color.White).clickable { big = true }.padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Image(img, null, modifier = Modifier.fillMaxWidth().heightIn(max = maxHeight), contentScale = ContentScale.Fit)
        Text("Toca el dibujo para verlo grande", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
    }
    if (big) Dialog(onDismissRequest = { big = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Image(img, "Dibujo ampliado. Toca para cerrar", modifier = Modifier.fillMaxWidth(0.96f).clip(RoundedCornerShape(12.dp)).background(Color.White).clickable { big = false }.padding(12.dp), contentScale = ContentScale.FillWidth)
    }
}

// ---------------------------------------------------------------------- notas

@Composable
private fun NoteTask(vm: MainViewModel, t: AwayTask.Note, from: Int, to: Int, paceMs: Double, onAnswer: (Boolean, Boolean) -> Unit, onNext: () -> Unit, offer: () -> Unit) {
    val scope = rememberCoroutineScope()
    var pressed by remember { mutableStateOf<Int?>(null) }
    var slow by remember { mutableStateOf(false) }
    var left by remember { mutableFloatStateOf(1f) }
    val start = remember { SystemClock.uptimeMillis() }
    val goNext by rememberUpdatedState(onNext)
    LaunchedEffect(Unit) {
        while (pressed == null) {
            left = (1f - (SystemClock.uptimeMillis() - start) / paceMs.toFloat()).coerceAtLeast(0f)
            if (left == 0f) { slow = true; break }
            delay(33)
        }
    }
    val onPiano = soundsOnPiano(vm)
    fun press(p: Int, sound: Boolean) {
        val out = if (onPiano) Output.PIANO else Output.ALTAVOZ
        if (sound) scope.launch { vm.player.noteOnTo(out, p, 90); try { delay(600) } finally { vm.player.noteOffTo(out, p) } }
        if (pressed != null) return
        pressed = p
        val right = p == t.pitch
        onAnswer(right, slow)
        // Al acertar se sigue sola; al fallar, espera a que se lea la corrección
        if (right) scope.launch { delay(if (slow) 1100 else 650); goNext() } else offer()
    }
    // Si el piano está conectado, también vale responder en él
    DisposableEffect(Unit) {
        val l: (MidiIn) -> Unit = { ev -> if (ev is MidiIn.NoteOn && ev.velocity > 0) scope.launch { press(ev.pitch, false) } }
        vm.midi.addListener(l); onDispose { vm.midi.removeListener(l) }
    }
    val p = pressed
    VolumeNoticeBar(toPiano = onPiano, hold = p == null)
    LinearProgressIndicator(progress = { left }, modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)), color = if (left > 0.3f) OkGreen else Late, trackColor = Color(0xFFE6E0D4))
    // En pantallas anchas el dibujo de la clave va dentro de la corrección, para que quepa todo sin deslizar
    val wide = isWide()
    val clefPicture = if (t.clef == 't') "clave-sol" else "clave-fa"
    SideBySide({
        SectionCard {
            StaffView(remember(t) { Fig.Staff(t.clef, t.name + "w") }, space = 17.dp, noteColors = if (p == null) emptyMap() else mapOf(0 to if (p == t.pitch) OkGreen else BadRed))
        }
    }, if (p == null || p == t.pitch) null else ({
        Feedback(false, (if (p % 12 == t.pitch % 12) "Es ${NoteNames.es(t.name)}, pero de otra octava. " else "Era ${NoteNames.es(t.name)}. ") +
            "Está escrita en clave de ${if (t.clef == 't') "sol" else "fa"}: ${NoteNames.place(t.name, t.clef)}. En verde, su tecla.", if (wide) clefPicture else null, 130.dp)
    }))
    KeyboardView(from, to, heightDp = 200, labels = AwayStore.keyNames,
        marks = if (p == null) emptyMap() else if (p == t.pitch) mapOf(p to OkGreen) else mapOf(p to BadRed, t.pitch to OkGreen), onKey = { press(it, true) })
    if (p == null) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Toca esta nota. El punto dorado es el Do central.", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        FilterChip(selected = AwayStore.keyNames, onClick = { AwayStore.changeKeyNames(!AwayStore.keyNames) }, label = { Text("Nombres en las teclas") })
    } else if (p == t.pitch) Text("¡${NoteNames.es(t.name)}!" + if (slow) " Bien, aunque despacio: mañana la repasamos." else "", fontWeight = FontWeight.Bold, color = OkGreen, fontSize = 20.sp)
    else if (!wide) TheoryPicture(clefPicture)
}

// ---------------------------------------------------------------------- ritmo

@Composable
internal fun RhythmTask(vm: MainViewModel, t: AwayTask.Rhythm, onAnswer: (Boolean) -> Unit, offer: () -> Unit, /** También valen las teclas del piano. */ piano: Boolean = false) {
    val scope = rememberCoroutineScope()
    val fig = remember(t) { Fig.rhythm(t.pattern, t.beats) }
    val expected = remember(t) { RhythmTap.onsets(t.pattern) }
    val beatMs = 60000.0 / t.tempo
    val length = remember(t) { RhythmTap.beats(t.pattern) }
    var job by remember { mutableStateOf<Job?>(null) }
    var count by remember { mutableStateOf<String?>(null) }
    var result by remember { mutableStateOf<TapResult?>(null) }
    var graded by remember { mutableStateOf(false) }
    val taps = remember { mutableStateListOf<Long>() }
    // Con piano, los clics de la cuenta pueden sonar en él (ver Clicker)
    val clicksOnPiano = soundsOnPiano(vm) && MetroSound.byId(UiPrefs.metroSound) != MetroSound.APP
    DisposableEffect(Unit) { onDispose { job?.cancel() } }
    DisposableEffect(piano) {
        val main = android.os.Handler(android.os.Looper.getMainLooper())
        val l: (com.pianopro.app.midi.MidiIn) -> Unit = { ev -> if (ev is com.pianopro.app.midi.MidiIn.NoteOn) { val at = ev.timeNanos / 1_000_000; main.post { if (job != null) taps += at } } }
        if (piano) vm.midi.addListener(l)
        onDispose { vm.midi.removeListener(l) }
    }

    fun start() {
        job?.cancel(); vm.player.stop(); taps.clear(); result = null
        job = scope.launch {
            // Compás de entrada y, sin parar, el ritmo: el clic sigue marcando el pulso
            val t0 = SystemClock.uptimeMillis() + 500
            val origin = t0 + t.beats * beatMs
            for (i in 0 until t.beats + length.toInt()) {
                val at = t0 + (i * beatMs)
                while (isActive) { val w = at - SystemClock.uptimeMillis(); if (w <= 0) break; delay(minOf(w.toLong() + 1, 6L)) }
                vm.clicker.click(i % t.beats == 0)
                count = if (i < t.beats) "Entrada: ${i + 1}" else "${(i % t.beats) + 1}"
            }
            // Se espera un poco a los golpes que lleguen tarde
            delay((beatMs * 1.45).toLong())
            count = null
            val r = RhythmTap.grade(expected.map { it * beatMs }, taps.map { it - origin }.filter { it > -0.5 * beatMs }, beatMs, if (clicksOnPiano) 0.0 else vm.player.outputDelayMs.toDouble())
            result = r
            if (!graded) { graded = true; onAnswer(r.ok) }
            offer()
            job = null
        }
    }
    fun listen() {
        val notes = expected.indices.map { ScoreNote(72, expected[it], maxOf(0.2, ((expected.getOrNull(it + 1) ?: length) - expected[it]) * 0.85), 85) }
        vm.player.play(scope, "sin-piano", Score("Ritmo", notes + EarTraining.clicks(length.toInt()).map { ScoreNote(it.pitch, it.beat, it.beats, 45) }, listOf(TempoChange(0.0, t.tempo))), Output.ALTAVOZ, 1.0)
    }
    val r = result
    // «Escuchar cómo es» suena siempre por la app
    VolumeNoticeBar(toPiano = r == null && clicksOnPiano, hold = job != null)
    SectionCard {
        val colors = r?.notes.orEmpty().mapIndexed { i, n -> i to when (n.status) { TapStatus.BIEN -> OkGreen; TapStatus.ANTES -> Early; TapStatus.TARDE -> Late; TapStatus.FALTA -> BadRed } }.toMap()
        StaffView(fig, space = 15.dp, noteColors = colors)
        if (r != null && !r.ok) Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            for ((s, c, l) in listOf(Triple(TapStatus.ANTES, Early, "antes de tiempo"), Triple(TapStatus.TARDE, Late, "tarde"), Triple(TapStatus.FALTA, BadRed, "sin tocar")))
                if (r.notes.any { it.status == s }) Text("● $l", color = c, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
        }
    }
    if (r == null) {
        if (job == null) {
            Text("Léelo primero en silencio. Al empezar oirás ${t.beats} golpes de entrada; después, toca una vez por cada nota.")
            Button(onClick = { start() }, modifier = Modifier.fillMaxWidth().height(64.dp)) { Text("Empezar", fontSize = 18.sp) }
        } else {
            Text(count ?: "…", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Navy, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
            TapPad(Modifier.height(210.dp)) { taps += it }
        }
        return
    }
    SectionCard(container = if (r.ok) GoodBg else BadBg) { Text(r.message, fontWeight = FontWeight.Bold, color = if (r.ok) OkGreen else BadRed) }
    if (!r.ok) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { listen() }, modifier = Modifier.weight(1f)) { Text("Escuchar cómo es") }
        OutlinedButton(onClick = { start() }, modifier = Modifier.weight(1f)) { Text("Probar otra vez") }
    }
}

/** Zona grande para marcar el ritmo: cuenta el instante en que el dedo toca la pantalla, no cuando se levanta. */
@Composable
private fun TapPad(modifier: Modifier = Modifier, onTap: (Long) -> Unit) {
    var hits by remember { mutableIntStateOf(0) }
    val tap by rememberUpdatedState(onTap)
    val flash by androidx.compose.animation.animateColorAsState(if (hits % 2 == 0) Color(0xFFF3E3C4) else Color(0xFFEFD9A8), label = "golpe")
    Box(modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(flash).pointerInput(Unit) {
        awaitEachGesture { val d = awaitFirstDown(requireUnconsumed = false); d.consume(); hits++; tap(d.uptimeMillis) }
    }, contentAlignment = Alignment.Center) { Text("Toca aquí", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Color(0xFF4A3410)) }
}

// ---------------------------------------------------------------------- teoría

@Composable
private fun TheoryTask(t: AwayTask.Theory, onAnswer: (Boolean) -> Unit, offer: () -> Unit) {
    val q = t.question
    val options = remember(t) { q.options.shuffled() }
    var chosen by remember { mutableStateOf<String?>(null) }
    SideBySide({
        SectionCard {
            Label(q.topic)
            Text(q.text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            q.fig?.let { FigView(it) }
        }
        Options(options, options, q.options.first(), chosen) { chosen = it; onAnswer(it == q.options.first()); offer() }
    }, chosen?.let { c -> { Feedback(c == q.options.first(), q.explain, q.picture) } })
}

/** Botones de respuesta: al contestar, la correcta queda en verde y la elegida, si falla, en rojo. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun Options(options: List<String>, labels: List<String>, right: String, chosen: String?, enabled: Boolean = true, onChoose: (String) -> Unit) {
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), maxItemsInEachRow = 2) {
        options.forEachIndexed { i, o ->
            val color = when { chosen == null -> Navy; o == right -> OkGreen; o == chosen -> BadRed; else -> Color(0xFF9AA3B0) }
            Button(onClick = { if (chosen == null) onChoose(o) }, enabled = enabled || chosen != null, colors = ButtonDefaults.buttonColors(containerColor = color), shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f).heightIn(min = 56.dp)) { Text(labels[i], textAlign = TextAlign.Center) }
        }
        if (options.size % 2 == 1) Box(Modifier.weight(1f))
    }
}

// ---------------------------------------------------------------------- oído

private fun earLabel(k: AwayEar, o: String): String = when (k) {
    AwayEar.CALIDAD -> EarTraining.label(EarKind.CALIDAD, o)
    AwayEar.INTERVALO -> EarTraining.label(EarKind.INTERVALO, o)
    AwayEar.GRADOS -> EarTraining.label(EarKind.GRADOS, o)
    else -> o
}

/** Lo que suena en una pregunta de oído, con el tempo al que suena. */
private fun earNotes(t: AwayTask.Ear): Pair<List<EarNote>, Double> {
    fun of(k: EarKind) = EarTraining.question(EarSpec(k, listOf(t.answer)), Random.Default).let { q ->
        val intro = if (q.intro.isEmpty()) 0.0 else q.intro.maxOf { it.beat + it.beats } + 0.6
        q.intro + q.notes.map { it.copy(beat = it.beat + intro) }
    }
    return when (t.kind) {
        AwayEar.CALIDAD -> of(EarKind.CALIDAD) to 80.0
        AwayEar.INTERVALO -> of(EarKind.INTERVALO) to 80.0
        AwayEar.GRADOS -> of(EarKind.GRADOS) to 80.0
        AwayEar.DIRECCION -> {
            val a = Random.nextInt(58, 72); val d = Random.nextInt(2, 10)
            listOf(EarNote(a, 0.0, 1.0), EarNote(when (t.answer) { "Sube" -> a + d; "Baja" -> a - d; else -> a }, 1.2, 1.4)) to 72.0
        }
        AwayEar.COMPAS -> {
            val on = RhythmTap.onsets(t.answer); val len = RhythmTap.beats(t.answer); val b = len.toInt()
            // Un compás de clics de entrada, y el clic sigue debajo del ritmo
            (EarTraining.clicks(b) + EarTraining.clicks(b).map { it.copy(beat = it.beat + b) } + on.mapIndexed { i, x -> EarNote(72, b + x, ((on.getOrNull(i + 1) ?: len) - x) * 0.85) }) to 80.0
        }
    }
}

@Composable
private fun EarTask(vm: MainViewModel, t: AwayTask.Ear, onAnswer: (Boolean) -> Unit, offer: () -> Unit) {
    val scope = rememberCoroutineScope()
    val sound = remember(t) { earNotes(t) }
    var chosen by remember { mutableStateOf<String?>(null) }
    val playing by vm.player.state.collectAsStateWithLifecycle()
    fun play() {
        val s = Score("Oído", sound.first.map { ScoreNote(it.pitch, it.beat, it.beats, if (it.pitch >= 90) 50 else 85) }, listOf(TempoChange(0.0, sound.second)))
        vm.player.play(scope, "sin-piano", s, if (vm.output == Output.PIANO && vm.midi.canSend.value) Output.PIANO else Output.ALTAVOZ, 1.0)
    }
    LaunchedEffect(Unit) { delay(350); play() }
    VolumeNoticeBar(toPiano = soundsOnPiano(vm))
    SectionCard {
        Text(t.kind.question, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        OutlinedButton(onClick = { play() }, modifier = Modifier.fillMaxWidth().height(56.dp)) { Text(if (playing.playing) "Escucha…" else "▶ Oírlo otra vez", fontSize = 17.sp) }
    }
    if (t.kind == AwayEar.COMPAS) {
        val beats = remember(t) { RhythmTap.beats(t.answer).toInt() }
        for (o in t.options) {
            val bg = when { chosen == null -> Color.White; o == t.answer -> GoodBg; o == chosen -> BadBg; else -> Color(0xFFF2F2F2) }
            Card(onClick = { if (chosen == null) { chosen = o; onAnswer(o == t.answer); offer() } }, modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = bg), elevation = CardDefaults.cardElevation(1.dp)) {
                StaffView(remember(o) { Fig.rhythm(o, beats) }, Modifier.padding(horizontal = 12.dp, vertical = 10.dp), space = 12.dp)
            }
        }
    } else Options(t.options, t.options.map { earLabel(t.kind, it) }, t.answer, chosen) { chosen = it; onAnswer(it == t.answer); offer() }
    chosen?.let { c ->
        val right = c == t.answer
        val text = when {
            t.kind == AwayEar.COMPAS -> if (right) "" else "El que sonaba está en verde. Vuelve a oírlo siguiéndolo con el dedo."
            right -> ""
            else -> "Era: ${earLabel(t.kind, t.answer)}. Vuelve a oírlo sabiendo la respuesta: así se aprende."
        }
        Feedback(right, text)
    }
}

// ====================================================================== preparar una pieza

@Composable
fun AwayPieceScreen(vm: MainViewModel, pieceId: String) {
    val piece = vm.piece(pieceId) ?: return
    var score by remember { mutableStateOf<Score?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var speed by remember { mutableStateOf(0.8) }
    var hands by remember { mutableStateOf(HandSelection.BOTH) }
    val scope = rememberCoroutineScope()
    val play by vm.player.state.collectAsStateWithLifecycle()
    LaunchedEffect(pieceId) { runCatching { vm.loadScore(piece) }.onSuccess { score = it }.onFailure { error = if (vm.scores.isCached(piece)) it.message else "Esta partitura se descarga la primera vez que se abre. Ábrela una vez con internet y luego la tendrás siempre." } }
    PScaffold(vm, "Preparar una pieza") {
        Text(piece.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Navy)
        val s = score
        if (s == null) { Text(error ?: "Abriendo la partitura…", color = if (error != null) BadRed else Color.Gray); return@PScaffold }
        val study = remember(s) { AwayProfiles.ofPiece(s) }
        val uid = vm.store.currentUser?.id
        AwayStore.version
        val weak = remember(s, AwayStore.version) {
            val st = uid?.let { AwayStore.get(it) }
            uid?.let { AwayPlanner(profileOf(vm), st!!, AwayStore.today()).pieceNotes(study, 40) }.orEmpty().filterIsInstance<AwayTask.Note>().distinctBy { it.key }.filter { (st?.cards?.get(it.key)?.box ?: 0) < 2 }
        }
        SectionCard {
            Label("1. Sus notas")
            Text(if (weak.isEmpty()) "Ya reconoces bien todas las notas de esta pieza." else "Todavía por asegurar: " + weak.take(10).joinToString(", ") { NoteNames.es(it.name) + if (it.clef == 't') " (sol)" else " (fa)" } + if (weak.size > 10) "…" else ".")
            Button(onClick = { vm.go(Screen.AwayRunS(AwayBlock.NOTAS, pieceId)) }, modifier = Modifier.fillMaxWidth()) { Text("Practicar sus notas") }
        }
        if (study.rhythms.isNotEmpty()) SectionCard {
            Label("2. Sus ritmos")
            Text("Los compases con más miga, más despacio que en la pieza.")
            Button(onClick = { vm.go(Screen.AwayRunS(AwayBlock.RITMO, pieceId)) }, modifier = Modifier.fillMaxWidth()) { Text("Marcar sus ritmos") }
        }
        SectionCard {
            Label((if (study.rhythms.isNotEmpty()) "3" else "2") + ". Escucharla leyendo")
            Text("Sigue la partitura con la vista mientras suena. Primero una mano, luego las dos.")
            VolumeNoticeBar(toPiano = soundsOnPiano(vm))
            if (s.hasLeftHand && s.hasRightHand) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (h in listOf(HandSelection.RIGHT, HandSelection.LEFT, HandSelection.BOTH)) FilterChip(selected = hands == h, onClick = { hands = h; vm.player.stop() }, label = { Text(h.etiqueta) })
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                for (v in listOf(0.6, 0.8, 1.0)) FilterChip(selected = speed == v, onClick = { speed = v; vm.player.stop() }, label = { Text("${(v * 100).toInt()} %") })
                Button(onClick = {
                    if (play.playing) vm.player.stop()
                    else vm.player.play(scope, pieceId, s, if (vm.output == Output.PIANO && vm.midi.canSend.value) Output.PIANO else Output.ALTAVOZ, speed, hands)
                }, modifier = Modifier.weight(1f)) { Text(if (play.playing) "■ Parar" else "▶ Escuchar") }
            }
        }
        SheetMusic(s, cursorBeat = if (play.playing && play.pieceKey == pieceId) play.beat else null, fingering = false, bars = com.pianopro.app.ui.rememberBarMenu(vm, pieceId))
    }
}
