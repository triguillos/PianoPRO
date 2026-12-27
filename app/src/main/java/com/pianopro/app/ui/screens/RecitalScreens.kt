package com.pianopro.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pianopro.app.ui.BadRed
import com.pianopro.app.ui.ConcertItem
import com.pianopro.app.ui.Gold
import com.pianopro.app.ui.GradeBadge
import com.pianopro.app.ui.Label
import com.pianopro.app.ui.LastActivity
import com.pianopro.app.ui.MainViewModel
import com.pianopro.app.ui.Navy
import com.pianopro.app.ui.OkGreen
import com.pianopro.app.ui.PScaffold
import com.pianopro.app.ui.Recitals
import com.pianopro.app.ui.Screen
import com.pianopro.app.ui.SectionCard
import com.pianopro.app.ui.SheetMusic
import com.pianopro.app.ui.fmtGrade
import com.pianopro.app.ui.gradeColor
import com.pianopro.core.eval.EvalMarks
import kotlin.math.roundToInt

private val one = Recitals.ONE.lowercase()

// ------------------------------------------------------------------ la lista de recitales
@Composable
fun RecitalsScreen(vm: MainViewModel) {
    val uid = vm.store.data.collectAsStateWithLifecycle().value.currentUser?.id ?: return
    var naming by remember { mutableStateOf(false) }
    val all = Recitals.all(uid)
    PScaffold(vm, Recitals.MANY) {
        Text("Prepara varias obras para tocarlas seguidas delante de alguien. Las partituras salen una detrás de otra, en el orden que elijas.")
        Button(onClick = { naming = true }, modifier = Modifier.fillMaxWidth()) { Text("Nuevo $one") }
        for (r in all) {
            val n = r.pieces.count { vm.piece(it) != null }
            SectionCard(onClick = { vm.go(Screen.RecitalDetail(r.id)) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(r.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Navy)
                        Text(when (n) { 0 -> "Sin obras todavía"; 1 -> "1 obra"; else -> "$n obras" } +
                            (r.concerts.lastOrNull()?.let { " · último concierto: ${LastActivity.whenLabel(it.at)}" } ?: ""), style = MaterialTheme.typography.bodySmall)
                    }
                    GradeBadge(r.concerts.lastOrNull()?.nota)
                }
            }
        }
    }
    if (naming) PlaylistNameDialog("Nuevo $one", "", { naming = false }) { name -> naming = false; vm.go(Screen.RecitalDetail(Recitals.create(uid, name).id)) }
}

// ------------------------------------------------------------------ un recital: sus obras y su orden
@Composable
fun RecitalScreen(vm: MainViewModel, id: String) {
    val user = vm.store.data.collectAsStateWithLifecycle().value.currentUser ?: return
    val uid = user.id
    val r = Recitals.get(uid, id) ?: return
    val pianoOn = vm.midi.connected.collectAsStateWithLifecycle().value != null
    var adding by rememberSaveable { mutableStateOf(false) }
    if (adding) { PickPieces(vm, id) { adding = false }; return }
    var renaming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    // Las canciones borradas de la biblioteca se saltan
    val pieces = r.pieces.mapNotNull { vm.piece(it) }
    val hidden = r.pieces.toSet() - pieces.map { it.id }.toSet()
    // Lo que dura cada obra, según su partitura
    val seconds = remember { mutableStateMapOf<String, Int>() }
    LaunchedEffect(r.pieces) {
        for (p in pieces) if (p.id !in seconds && vm.scores.isCached(p))
            runCatching { vm.loadScore(p).let { (it.beatToMs(it.endBeat) / 1000).roundToInt() } }.onSuccess { seconds[p.id] = it }
    }
    PScaffold(vm, r.name) {
        val total = pieces.sumOf { seconds[it.id] ?: 0 }
        Text(when (pieces.size) { 0 -> "Aún no tiene obras."; 1 -> "1 obra"; else -> "${pieces.size} obras" } +
            if (total > 0) " · unos ${maxOf(1, (total / 60.0).roundToInt())} min de música" else "")
        if (pieces.isNotEmpty()) SectionCard {
            Button(onClick = { vm.go(Screen.StageS(id, false)) }, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("▶ Tocar para alguien", fontSize = 17.sp) }
            Text(if (pianoOn) "Sin notas ni puntuación. Al terminar cada obra sale sola la siguiente." else "Sin notas ni puntuación. Con el piano conectado las partituras pasan solas; sin él, pásalas con los botones.",
                style = MaterialTheme.typography.bodySmall)
            OutlinedButton(onClick = { vm.go(Screen.StageS(id, true)) }, enabled = pianoOn, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("Modo concierto", fontSize = 17.sp) }
            Text("El ensayo general: todo seguido, sin dedos, colores ni cursor, y al final te doy la valoración." + if (pianoOn) "" else " Necesita el piano conectado.",
                style = MaterialTheme.typography.bodySmall)
        }
        Button(onClick = { adding = true }, modifier = Modifier.fillMaxWidth()) { Text("Añadir obras") }
        pieces.forEachIndexed { i, p ->
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${i + 1}.", fontWeight = FontWeight.Bold, modifier = Modifier.width(32.dp))
                    Column(Modifier.weight(1f)) {
                        Text(p.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        seconds[p.id]?.let { Text(clock(it), style = MaterialTheme.typography.bodySmall) }
                    }
                    IconButton(onClick = { Recitals.edit(uid, id) { it.move(p.id, -1, hidden) } }, enabled = i > 0) { Icon(Icons.Filled.KeyboardArrowUp, "Subir") }
                    IconButton(onClick = { Recitals.edit(uid, id) { it.move(p.id, 1, hidden) } }, enabled = i < pieces.lastIndex) { Icon(Icons.Filled.KeyboardArrowDown, "Bajar") }
                    IconButton(onClick = { Recitals.edit(uid, id) { it.remove(p.id) } }) { Icon(Icons.Filled.Delete, "Quitar del $one") }
                }
            }
        }
        if (r.concerts.isNotEmpty()) SectionCard {
            Label("Tus conciertos")
            for (c in r.concerts.takeLast(10).reversed()) Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${LastActivity.whenLabel(c.at).replaceFirstChar { it.uppercase() }} · ${c.pieces.count { it.nota != null }} de ${c.pieces.size} obras", Modifier.weight(1f))
                GradeBadge(c.nota)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = { renaming = true }) { Text("Cambiar nombre") }
            TextButton(onClick = { deleting = true }) { Text("Borrar $one") }
        }
    }
    if (renaming) PlaylistNameDialog("Cambiar nombre", r.name, { renaming = false }) { name -> Recitals.rename(uid, id, name); renaming = false }
    if (deleting) AlertDialog(onDismissRequest = { deleting = false }, title = { Text("¿Borrar «${r.name}»?") },
        text = { Text("Se borran la lista y las notas de sus conciertos. Las obras siguen en tu biblioteca y en tus cursos.") },
        confirmButton = { TextButton(onClick = { deleting = false; vm.back(); Recitals.delete(uid, id) }) { Text("Borrar") } },
        dismissButton = { TextButton(onClick = { deleting = false }) { Text("Cancelar") } })
}

private fun clock(s: Int) = "${s / 60}:${"%02d".format(s % 60)}"

/** Elegir obras: tus canciones y lo de los cursos que ya te sale. Al marcar una entra al final de la lista. */
@Composable
private fun PickPieces(vm: MainViewModel, id: String, onDone: () -> Unit) {
    val user = vm.store.data.collectAsStateWithLifecycle().value.currentUser ?: return
    val r = Recitals.get(user.id, id) ?: return
    BackHandler { onDone() }
    var query by rememberSaveable { mutableStateOf("") }
    val songs = remember(user.funPieces) { user.funPieces.sortedByDescending { it.addedAt }.map { "fun-${it.id}" to it.title } }
    val course = remember(user.history) {
        user.history.asReversed().filter { it.nota >= 5 && !it.pieceId.startsWith("fun-") }.distinctBy { it.pieceId }
            .mapNotNull { h -> vm.piece(h.pieceId)?.takeIf { Recitals.playable(it) }?.let { it.id to it.title } }
    }
    fun plain(s: String) = java.text.Normalizer.normalize(s.lowercase(), java.text.Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")
    PScaffold(vm, "Añadir a «${r.name}»", imeAware = true, bottomBar = {
        Row(Modifier.fillMaxWidth().background(Color.White).navigationBarsPadding().padding(12.dp)) {
            Button(onClick = onDone, modifier = Modifier.fillMaxWidth().height(48.dp)) { Text("Listo (${r.pieces.count { vm.piece(it) != null }})") }
        }
    }) {
        if (songs.isEmpty() && course.isEmpty()) Text("Todavía no hay nada que añadir. Importa canciones en el Modo diversión o evalúa alguna obra de tus cursos.")
        else OutlinedTextField(query, { query = it }, label = { Text("Buscar por título") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        for ((title, list) in listOf("Tus canciones" to songs, "Obras de tus cursos" to course)) {
            val shown = list.filter { plain(query.trim()) in plain(it.second) }
            if (shown.isEmpty()) continue
            Label(title)
            for ((pid, name) in shown) {
                val on = pid in r.pieces
                val toggle = { Recitals.edit(user.id, id) { if (on) it.remove(pid) else it.add(listOf(pid)) } }
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { toggle() }, verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = on, onCheckedChange = { toggle() })
                    Text(name, Modifier.weight(1f))
                }
            }
        }
    }
}

// ------------------------------------------------------------------ el escenario
/** Pantalla completa: solo la partitura, qué obra es y los botones de pasar. */
@Composable
fun StageScreen(vm: MainViewModel, id: String, graded: Boolean) {
    val stage = vm.stage
    LaunchedEffect(id, graded) { stage.start(id, graded) }
    val pianoOn = vm.midi.connected.collectAsStateWithLifecycle().value != null
    var leaving by remember { mutableStateOf(false) }
    val s = stage.state
    val leave = { if (s == null || s.ended) { vm.back(); Unit } else if (!s.reviewing) leaving = true }
    BackHandler { leave() }

    // Sin barras del sistema y con la pantalla encendida mientras dura (al salir, como estaba)
    val activity = LocalActivity.current
    val view = LocalView.current
    val connected by androidx.compose.runtime.rememberUpdatedState(pianoOn)
    DisposableEffect(pianoOn) { view.keepScreenOn = true; onDispose { view.keepScreenOn = connected } }
    DisposableEffect(activity) {
        val c = activity?.window?.let { WindowCompat.getInsetsController(it, view) }
        c?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        c?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose { c?.show(WindowInsetsCompat.Type.systemBars()) }
    }

    Scaffold(containerColor = Color.White,
        topBar = {
            Row(Modifier.fillMaxWidth().background(Navy).statusBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (s != null && !s.ended && !s.reviewing) {
                    Text(s.now.title, color = Color.White, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Text("${s.index + 1} de ${s.pieces.size}", color = Gold, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 12.dp))
                } else Text(Recitals.get(vm.store.currentUser?.id, id)?.name.orEmpty(), color = Color.White, fontWeight = FontWeight.Bold)
            }
        },
        bottomBar = {
            Row(Modifier.fillMaxWidth().background(Color.White).navigationBarsPadding().padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = leave) { Text("Salir") }
                Text(when {
                    s == null || s.ended || s.reviewing -> ""
                    graded && !pianoOn -> "Piano desconectado"
                    s.next != null -> "Después: ${s.next!!.title}"
                    else -> "Es la última"
                }, style = MaterialTheme.typography.bodySmall, color = if (graded && !pianoOn) BadRed else Color.Gray, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                if (s != null && !s.ended && !s.reviewing) {
                    if (!graded) OutlinedButton(onClick = { stage.previous() }, enabled = s.index > 0) { Text("Anterior") }
                    Button(onClick = { stage.next() }) { Text(if (s.next != null) "Siguiente" else "Terminar") }
                }
            }
        }) { pad ->
        val scroll = rememberScrollState()
        LaunchedEffect(s?.index) { scroll.scrollTo(0) }
        Column(Modifier.fillMaxSize().padding(pad).verticalScroll(scroll).padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            when {
                stage.error != null -> Text(stage.error!!, color = BadRed)
                s == null -> Waiting("Preparando las partituras…")
                s.reviewing -> Waiting("Preparando tu valoración…")
                s.ended -> Column(Modifier.fillMaxWidth().padding(top = 64.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text("Fin del $one", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold, color = Navy)
                    Text(if (s.pieces.size == 1) "1 obra" else "${s.pieces.size} obras", color = Color.Gray)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { stage.previous() }) { Text("Volver a la última") }
                        OutlinedButton(onClick = { stage.again() }) { Text("Desde el principio") }
                    }
                }
                // Una sola partitura en la composición para todas las obras: cambia lo que dibuja, no se crea otra
                else -> SheetMusic(s.now.score, zoom = 0.85, cursorBeat = stage.beat ?: 0.0, recenter = s.index to s.started, aids = !graded)
            }
        }
    }
    if (leaving) AlertDialog(onDismissRequest = { leaving = false },
        title = { Text(if (graded) "¿Dejar el concierto?" else "¿Salir del $one?") },
        text = { if (graded) Text(if (stage.hasSomething) "Puedes ver la valoración de lo que has tocado hasta ahora o salir sin ella." else "Todavía no has tocado nada.") },
        confirmButton = {
            if (graded && stage.hasSomething) TextButton(onClick = { leaving = false; stage.finishNow() }) { Text("Ver la valoración") }
            else TextButton(onClick = { leaving = false; vm.back() }) { Text("Salir") }
        },
        dismissButton = {
            Row {
                if (graded && stage.hasSomething) TextButton(onClick = { leaving = false; vm.back() }) { Text("Salir sin valorar") }
                TextButton(onClick = { leaving = false }) { Text("Seguir") }
            }
        })
}

@Composable
private fun Waiting(text: String) = Row(Modifier.padding(24.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    CircularProgressIndicator(Modifier.width(24.dp).height(24.dp)); Text(text)
}

// ------------------------------------------------------------------ la valoración del concierto
@Composable
fun ConcertResultScreen(vm: MainViewModel, id: String) {
    val o = vm.stage.outcome?.takeIf { it.recitalId == id }
    val v = o?.review
    var open by rememberSaveable { mutableIntStateOf(-1) }
    PScaffold(vm, "Tu concierto") {
        if (o == null || v == null) { Text("La valoración ya no está disponible. Tus notas siguen en el $one."); return@PScaffold }
        Text(o.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        SectionCard(container = if (v.tocadas == 0) Color.Gray else gradeColor(v.nota)) {
            Text(if (v.tocadas == 0) "—" else fmtGrade(v.nota), fontSize = 64.sp, fontWeight = FontWeight.Bold, color = Color.White, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            Text(v.veredicto, color = Color.White, textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium, modifier = Modifier.fillMaxWidth())
            Text("${v.tocadas} de ${v.total} obras", color = Color.White, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        }
        if (v.bien.isNotEmpty()) SectionCard { Label("Lo que has hecho bien", OkGreen); v.bien.forEach { Text("• $it") } }
        if (v.mejorar.isNotEmpty()) SectionCard { Label("Para el próximo"); v.mejorar.forEach { Text("• $it") } }
        Label("Obra por obra")
        o.items.forEachIndexed { i, it ->
            SectionCard(onClick = { if (it.result != null) open = if (open == i) -1 else i }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${i + 1}. ${it.title}", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    if (it.result != null) GradeBadge(it.result.nota) else Text("Sin tocar", color = Color.Gray, style = MaterialTheme.typography.bodySmall)
                    if (it.result != null) Icon(if (open == i) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, if (open == i) "Cerrar" else "Ver detalles")
                }
                if (open == i) ItemDetail(vm, it)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { vm.back(); vm.go(Screen.StageS(id, true)) }, modifier = Modifier.weight(1f)) { Text("Repetir") }
            OutlinedButton(onClick = { vm.back() }, modifier = Modifier.weight(1f)) { Text("Volver") }
        }
        Text("Esta nota es solo del concierto: no cambia tu progreso en los cursos.", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
    }
}

@Composable
private fun ItemDetail(vm: MainViewModel, item: ConcertItem) {
    val r = item.result ?: return
    for (c in r.criterios) if (c.nota != null) Row(verticalAlignment = Alignment.CenterVertically) {
        Text(c.nombre, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        GradeBadge(Math.round(c.nota!! * 4) / 4.0)
    }
    if (r.problemas.isNotEmpty()) { Label("Dónde has fallado", BadRed); r.problemas.forEach { Text("• $it") } }
    item.performance?.let { perf ->
        val st by vm.player.state.collectAsStateWithLifecycle()
        val playing = st.playing && st.pieceKey == MainViewModel.REC_KEY
        OutlinedButton(onClick = { if (playing) vm.stop() else vm.playPerformance(perf) }, modifier = Modifier.fillMaxWidth()) {
            Text(if (playing) "■ Parar" else "▶ Escuchar cómo la has tocado")
        }
    }
    Label("Tus fallos sobre la partitura")
    SheetMusic(item.score, colors = remember(item) { EvalMarks.expectedColors(item.score, r) }, fingering = false, bars = com.pianopro.app.ui.rememberBarMenu(vm, item.pieceId))
    Text("Rojo: equivocada · gris: sin tocar · naranja: a destiempo.", style = MaterialTheme.typography.bodySmall)
}
