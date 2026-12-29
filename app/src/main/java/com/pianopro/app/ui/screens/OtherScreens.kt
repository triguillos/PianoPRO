package com.pianopro.app.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.padding
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pianopro.app.ui.Dot
import com.pianopro.app.ui.GradeBadge
import com.pianopro.app.ui.Label
import com.pianopro.app.ui.MainViewModel
import com.pianopro.app.ui.Navy
import com.pianopro.app.ui.OkGreen
import com.pianopro.app.ui.PScaffold
import com.pianopro.app.ui.Screen
import com.pianopro.app.ui.SectionCard
import com.pianopro.core.curriculum.CurriculumData
import com.pianopro.core.progress.LevelRef
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun displayName(ctx: android.content.Context, uri: Uri): String =
    ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
        if (c.moveToFirst()) c.getString(0) else null
    } ?: uri.lastPathSegment ?: "pieza"

// ------------------------------------------------------------------ Modo diversión
@Composable
fun FunScreen(vm: MainViewModel) {
    val ctx = LocalContext.current
    val data by vm.store.data.collectAsStateWithLifecycle()
    val pieces = data.currentUser?.funPieces.orEmpty()
    // Se pueden elegir varias canciones a la vez (mantén pulsado un fichero y marca los demás).
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        val files = uris.mapNotNull { uri ->
            ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() }?.let { displayName(ctx, uri) to it }
        }
        if (files.size == 1) vm.importFun(files[0].first, files[0].second)
        else if (files.size > 1) vm.importFunMany(files)
    }
    var confirmDelete by remember { mutableStateOf<String?>(null) }
    // Selección de varias canciones: añadirlas de golpe a una playlist o enviarlas a un amigo
    var selecting by remember { mutableStateOf(false) }
    val chosen = remember { androidx.compose.runtime.mutableStateListOf<String>() }
    var plMenu by remember { mutableStateOf(false) }
    var newPl by remember { mutableStateOf(false) }
    var pickFriend by remember { mutableStateOf(false) }
    var recitalMenu by remember { mutableStateOf(false) }
    var newRecital by remember { mutableStateOf(false) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val uid = data.currentUser?.id
    PScaffold(vm, "Modo diversión") {
        // Arriba del todo: la última canción (para seguir ensayándola sin buscarla) y las fijadas con la chincheta
        val byId = pieces.associateBy { it.id }
        val last = uid?.let { u ->
            FunPrefs.lastSong(u)?.takeIf { it.first in byId }
                // Antes de esta función no se apuntaba: vale la última canción evaluada
                ?: data.currentUser?.history.orEmpty().filter { it.pieceId.removePrefix("fun-") in byId }.maxByOrNull { it.timestamp }?.let { it.pieceId.removePrefix("fun-") to it.timestamp }
        }
        if (uid != null && last != null) byId[last.first]?.let { p -> LastSongCard(vm, uid, p, last.second) }
        val pinned = uid?.let { FunPrefs.pinned(it) }.orEmpty().mapNotNull { byId[it] }.filter { it.id != last?.first }
        if (uid != null && pinned.isNotEmpty()) SectionCard {
            Label("📌 Fijadas")
            for (p in pinned) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(p.title, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f).clickable { vm.go(Screen.PieceS("fun-${p.id}", MainViewModel.FUN_ITEM)) }.padding(vertical = 12.dp))
                com.pianopro.app.ui.StarLine(vm, vm.piece("fun-${p.id}"))
                TextButton(onClick = { vm.go(Screen.PracticeS("fun-${p.id}", MainViewModel.FUN_ITEM)) }) { Text("Ensayar") }
                PinButton(uid, p.id)
            }
        }
        Text("Toca lo que te apetezca, sin subir de nivel. Busca una canción en las webs de partituras en formato MIDI, MusicXML o MuseScore (.mscz), impórtala (o compártela con PianoPRO desde el navegador o la carpeta de descargas) y la app te la reproducirá y evaluará igual que las de los cursos.")
        Button(onClick = { importLauncher.launch(arrayOf("audio/midi", "audio/x-midi", "audio/mid", "application/x-midi", "application/vnd.recordare.musicxml+xml", "application/vnd.recordare.musicxml", "application/xml", "text/xml", "application/octet-stream", "*/*")) },
            modifier = Modifier.fillMaxWidth()) { Text("Importar MIDI, MusicXML o MuseScore (una o varias)") }
        Button(onClick = { vm.go(Screen.FreeScores) }, modifier = Modifier.fillMaxWidth()) { Text("Buscar partituras") }
        val nLists = uid?.let { FunPrefs.playlists(it).size } ?: 0
        OutlinedButton(onClick = { vm.go(Screen.Playlist) }, modifier = Modifier.fillMaxWidth()) {
            Text(if (nLists == 0) "Playlists" else "Playlists ($nLists)")
        }
        val nRecitals = uid?.let { com.pianopro.app.ui.Recitals.all(it).size } ?: 0
        OutlinedButton(onClick = { vm.go(Screen.Recitals) }, modifier = Modifier.fillMaxWidth()) {
            Text(com.pianopro.app.ui.Recitals.MANY + if (nRecitals == 0) "" else " ($nRecitals)")
        }
        if (pieces.isEmpty()) Text("Aún no has importado ninguna canción.")
        else Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Ordenar:", style = MaterialTheme.typography.bodyMedium)
            for (o in FunPrefs.Order.entries) FilterChip(selected = FunPrefs.order == o, onClick = { FunPrefs.chooseOrder(o) }, label = { Text(o.label) })
        }
        if (pieces.isNotEmpty()) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = selecting, onClick = { selecting = !selecting; chosen.clear() }, label = { Text("Seleccionar varias") })
            if (selecting) TextButton(onClick = { if (chosen.size == pieces.size) chosen.clear() else { chosen.clear(); chosen.addAll(pieces.map { it.id }) } }) {
                Text(if (chosen.size == pieces.size) "Ninguna" else "Todas")
            }
        }
        if (selecting && uid != null) SectionCard(container = MaterialTheme.colorScheme.secondaryContainer) {
            Text(if (chosen.isEmpty()) "Marca las canciones" else "${chosen.size} marcadas", fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                androidx.compose.foundation.layout.Box {
                    Button(enabled = chosen.isNotEmpty(), onClick = { plMenu = true }) { Text("Añadir a playlist") }
                    androidx.compose.material3.DropdownMenu(expanded = plMenu, onDismissRequest = { plMenu = false }) {
                        for (pl in FunPrefs.playlists(uid)) androidx.compose.material3.DropdownMenuItem(text = { Text(pl.name) }, onClick = {
                            plMenu = false
                            val before = pl.songs.size
                            chosen.forEach { FunPrefs.add(uid, pl.id, it) }
                            val added = FunPrefs.playlists(uid).firstOrNull { it.id == pl.id }?.songs?.size?.minus(before) ?: 0
                            vm.toast = "$added añadidas a «${pl.name}»" + if (added < chosen.size) " (las demás ya estaban)." else "."
                            selecting = false; chosen.clear()
                        })
                        androidx.compose.material3.DropdownMenuItem(text = { Text("Nueva playlist…") }, onClick = { plMenu = false; newPl = true })
                    }
                }
                OutlinedButton(enabled = chosen.isNotEmpty(), onClick = { pickFriend = true }) { Text("Enviar a un amigo") }
            }
            // Añadirlas a un recital, en el orden en que se han marcado
            val rc = com.pianopro.app.ui.Recitals
            fun addTo(r: com.pianopro.core.concert.Recital) {
                rc.edit(uid, r.id) { it.add(chosen.map { id -> "fun-$id" }) }
                vm.toast = "Añadidas a «${r.name}»."
                selecting = false; chosen.clear()
            }
            androidx.compose.foundation.layout.Box {
                OutlinedButton(enabled = chosen.isNotEmpty(), onClick = { recitalMenu = true }) { Text("Añadir a un ${rc.ONE.lowercase()}") }
                androidx.compose.material3.DropdownMenu(expanded = recitalMenu, onDismissRequest = { recitalMenu = false }) {
                    for (r in rc.all(uid)) androidx.compose.material3.DropdownMenuItem(text = { Text(r.name) }, onClick = { recitalMenu = false; addTo(r) })
                    androidx.compose.material3.DropdownMenuItem(text = { Text("Nuevo ${rc.ONE.lowercase()}…") }, onClick = { recitalMenu = false; newRecital = true })
                }
            }
            if (newRecital) PlaylistNameDialog("Nuevo ${rc.ONE.lowercase()}", "", { newRecital = false }) { name -> newRecital = false; addTo(rc.create(uid, name)) }
        }
        val collator = remember { java.text.Collator.getInstance(Locale("es", "ES")).apply { strength = java.text.Collator.PRIMARY } }
        val byTitle = Comparator<com.pianopro.core.progress.FunPiece> { a, b -> collator.compare(a.title.trim(), b.title.trim()) }
        val sorted = when (FunPrefs.order) {
            FunPrefs.Order.DATE -> pieces.sortedByDescending { it.addedAt }
            FunPrefs.Order.ALPHABETICAL -> pieces.sortedWith(byTitle)
            // De la más fácil a la más difícil; las que aún no se han calculado, al final
            FunPrefs.Order.DIFFICULTY -> pieces.associateWith { p -> vm.piece("fun-${p.id}")?.let { com.pianopro.app.ui.Stars.of(it) } ?: 99 }
                .let { stars -> pieces.sortedWith(compareBy<com.pianopro.core.progress.FunPiece> { stars.getValue(it) }.then(byTitle)) }
        }
        for (p in sorted) {
            val best = data.currentUser?.history?.filter { it.pieceId == "fun-${p.id}" }?.maxOfOrNull { it.nota }
            SectionCard(onClick = {
                if (selecting) { if (p.id in chosen) chosen -= p.id else chosen += p.id }
                else vm.go(Screen.PieceS("fun-${p.id}", MainViewModel.FUN_ITEM))
            }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (selecting) androidx.compose.material3.Checkbox(checked = p.id in chosen, onCheckedChange = { on -> if (on) chosen += p.id else chosen -= p.id })
                    Column(Modifier.weight(1f)) {
                        Text(p.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        com.pianopro.app.ui.StarLine(vm, vm.piece("fun-${p.id}"), p.format.uppercase())
                    }
                    GradeBadge(best)
                    if (uid != null) PinButton(uid, p.id)
                    IconButton(onClick = { confirmDelete = p.id }) { Icon(Icons.Filled.Delete, "Borrar") }
                }
                Row {
                    TextButton(onClick = { vm.go(Screen.MySongS(p.id)) }) { Text("Tocarla con acordes") }
                    if (uid != null) AddToPlaylistButton(uid, p.id)
                }
            }
        }
    }
    if (newPl) data.currentUser?.id?.let { uid ->
        PlaylistNameDialog("Nueva playlist", "", { newPl = false }) { name ->
            val pl = FunPrefs.create(uid, name)
            FunPrefs.setSongs(uid, pl.id, pieces.map { it.id }.filter { it in chosen })
            vm.toast = "${chosen.size} canciones en la nueva playlist «${pl.name}»."
            newPl = false; selecting = false; chosen.clear()
        }
    }
    if (pickFriend) PickFriendDialog("Enviar ${chosen.size} canciones a…", { pickFriend = false }) { f ->
        pickFriend = false
        val pick = pieces.filter { it.id in chosen }
        selecting = false; chosen.clear()
        val social = (ctx.applicationContext as com.pianopro.app.PianoProApp).social
        scope.launch {
            var ok = 0; val failed = ArrayList<String>()
            for (p in pick) runCatching { social.sendSong(f.uid, p.title, p.fileName, java.io.File(vm.store.funDir, p.fileName).readBytes()) }
                .onSuccess { ok++ }.onFailure { failed += p.title }
            vm.toast = (if (ok == 1) "1 canción enviada a ${f.name}." else "$ok canciones enviadas a ${f.name}.") +
                if (failed.isNotEmpty()) " No se pudieron enviar: ${failed.joinToString(", ")}." else ""
        }
    }
    confirmDelete?.let { id ->
        AlertDialog(onDismissRequest = { confirmDelete = null },
            title = { Text("¿Borrar esta canción?") }, text = { Text("Se quitará de tu biblioteca. Tus notas anteriores se conservan en el historial.") },
            confirmButton = { TextButton(onClick = { vm.store.removeFunPiece(id); confirmDelete = null }) { Text("Borrar") } },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text("Cancelar") } })
    }
}

/** La última canción que has abierto en el modo diversión: un toque para seguir ensayándola. */
@Composable
private fun LastSongCard(vm: MainViewModel, uid: String, p: com.pianopro.core.progress.FunPiece, time: Long) {
    val open = { vm.go(Screen.PieceS("fun-${p.id}", MainViewModel.FUN_ITEM)) }
    SectionCard(onClick = open, container = Navy) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Label("Última canción · " + com.pianopro.app.ui.LastActivity.whenLabel(time), com.pianopro.app.ui.Gold)
                Text(p.title, style = MaterialTheme.typography.titleLarge, color = Color.White, fontWeight = FontWeight.Bold)
                com.pianopro.app.ui.StarLine(vm, vm.piece("fun-${p.id}"), onDark = true)
            }
            PinButton(uid, p.id, onDark = true)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { vm.go(Screen.PracticeS("fun-${p.id}", MainViewModel.FUN_ITEM)) }, modifier = Modifier.weight(1f),
                colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = com.pianopro.app.ui.Gold, contentColor = Navy)) { Text("Seguir ensayando", fontWeight = FontWeight.Bold) }
            OutlinedButton(onClick = open, modifier = Modifier.weight(1f)) { Text("Abrir", color = Color.White) }
        }
    }
}

/** Chincheta: fija la canción arriba del modo diversión, o la suelta. */
@Composable
private fun PinButton(uid: String, songId: String, onDark: Boolean = false) {
    val on = songId in FunPrefs.pinned(uid)
    val back = if (!on) Color.Transparent else if (onDark) Color(0x55FFFFFF) else MaterialTheme.colorScheme.secondaryContainer
    IconButton(onClick = { FunPrefs.togglePin(uid, songId) },
        colors = androidx.compose.material3.IconButtonDefaults.iconButtonColors(containerColor = back),
        modifier = Modifier.semantics { contentDescription = if (on) "Soltar: quitar de las fijadas" else "Fijar arriba" }) {
        Text("📌", modifier = Modifier.alpha(if (on) 1f else 0.45f))
    }
}

// ------------------------------------------------------------------ Historial
@Composable
fun HistoryScreen(vm: MainViewModel) {
    val data by vm.store.data.collectAsStateWithLifecycle()
    val hist = data.currentUser?.history.orEmpty().sortedByDescending { it.timestamp }
    val fmt = remember { SimpleDateFormat("d MMM yyyy, HH:mm", Locale("es", "ES")) }
    // Las lecturas a primera vista son práctica: salen en la lista, pero no llevan nota ni cuentan en la media
    fun reading(r: com.pianopro.core.progress.EvalRecord) = com.pianopro.core.curriculum.SightReading.isReading(r.itemId, r.pieceId)
    PScaffold(vm, "Historial") {
        if (hist.isEmpty()) Text("Todavía no hay evaluaciones.")
        else {
            val graded = hist.filter { !reading(it) }; val reads = hist.size - graded.size
            Text(listOfNotNull(if (graded.isEmpty()) null else "${graded.size} evaluaciones · ${graded.count { it.superado }} superadas · media ${"%.2f".format(graded.map { it.nota }.average()).replace('.', ',')}",
                if (reads == 0) null else if (reads == 1) "1 lectura a primera vista" else "$reads lecturas a primera vista").joinToString(" · "))
        }
        if (hist.any { it.grabacion != null } || data.currentUser?.recitalTakes?.isNotEmpty() == true) OutlinedButton(onClick = { vm.go(Screen.EvolutionS()) }, modifier = Modifier.fillMaxWidth()) { Text("🎧  Escuchar mi evolución") }
        if (hist.any { it.grabacion != null }) Text("Toca una evaluación para volver a ver tus fallos sobre la partitura y escuchar lo que tocaste.",
            style = MaterialTheme.typography.bodySmall)
        for (h in hist) SectionCard(onClick = if (h.grabacion != null) ({ vm.openRecording(h) }) else null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (reading(h)) Text("👀", modifier = Modifier.padding(horizontal = 10.dp)) else GradeBadge(h.nota)
                Column(Modifier.weight(1f)) {
                    Text(h.pieceTitle, fontWeight = FontWeight.Bold)
                    Text("${fmt.format(Date(h.timestamp))} · ${h.manos} · ${h.resumen}", style = MaterialTheme.typography.bodySmall)
                }
                if (h.superado && !reading(h)) Icon(Icons.Filled.CheckCircle, "Superado", tint = OkGreen)
            }
        }
    }
}

// ------------------------------------------------------------------ Usuarios
@Composable
fun UsersScreen(vm: MainViewModel, firstRun: Boolean) {
    val data by vm.store.data.collectAsStateWithLifecycle()
    var adding by remember { mutableStateOf(firstRun) }
    var name by remember { mutableStateOf("") }
    var renaming by remember { mutableStateOf<Pair<String, String>?>(null) }
    var deleting by remember { mutableStateOf<String?>(null) }
    val ctx = LocalContext.current
    var exporting by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        val id = exporting
        if (uri != null && id != null) runCatching { ctx.contentResolver.openOutputStream(uri)?.use { it.write(vm.store.exportJson(listOf(id)).toByteArray()) } }
            .onSuccess { vm.toast = "Historial exportado." }.onFailure { vm.toast = "Error al exportar: ${it.message}" }
    }
    PScaffold(vm, if (firstRun) "Bienvenido a PianoPRO" else "Usuarios") {
        if (firstRun) {
            Text("PianoPRO te guía en el estudio del piano como en un conservatorio (Iniciación, Enseñanzas Básicas y Profesionales) o con Piano moderno, y evalúa cómo tocas conectando tu piano por USB.")
        }
        if (!firstRun) for (u in data.users) {
            val selected = u.id == data.currentUser?.id
            SectionCard(onClick = { vm.store.selectUser(u.id); vm.tour.close(); vm.home() }, container = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.White) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(u.name, fontWeight = FontWeight.Bold)
                        com.pianopro.app.ui.LastActivity.get(u.id)?.let { e -> Text("Último: " + com.pianopro.app.ui.LastActivity.ownerTitle(com.pianopro.app.ui.LastActivity.owner(e.screen) ?: "") + " · " + com.pianopro.app.ui.LastActivity.whenLabel(e.time), style = MaterialTheme.typography.bodySmall) }
                        Text("${u.history.size} evaluaciones", style = MaterialTheme.typography.bodySmall)
                    }
                    if (selected) Dot(OkGreen)
                    IconButton(onClick = { renaming = u.id to u.name }) { Icon(Icons.Filled.Edit, "Renombrar") }
                    IconButton(onClick = { deleting = u.id }) { Icon(Icons.Filled.Delete, "Borrar") }
                }
            }
        }
        if (adding) SectionCard {
            Label(if (firstRun) "Crea tu perfil" else "Nuevo usuario")
            OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Nombre") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Text("Después elige tu curso en Métodos de enseñanza: Iniciación si empiezas de cero, o directamente el curso de conservatorio que te corresponda.", style = MaterialTheme.typography.bodySmall)
            Button(onClick = {
                vm.store.addUser(name, null)
                adding = false; name = ""; vm.home(); vm.tour.start()
            }, enabled = name.isNotBlank(), modifier = Modifier.fillMaxWidth()) { Text("Crear") }
        } else Button(onClick = { adding = true }, modifier = Modifier.fillMaxWidth()) { Text("Añadir usuario") }
        // Instalación nueva: recuperar lo guardado en la nube desde otra tablet
        if (firstRun) CloudCard(vm, welcome = true)
    }
    renaming?.let { (id, old) ->
        var n by remember(id) { mutableStateOf(old) }
        AlertDialog(onDismissRequest = { renaming = null }, title = { Text("Renombrar") },
            text = { OutlinedTextField(n, { n = it }, singleLine = true) },
            confirmButton = { TextButton(onClick = { vm.store.renameUser(id, n); renaming = null }) { Text("Guardar") } },
            dismissButton = { TextButton(onClick = { renaming = null }) { Text("Cancelar") } })
    }
    deleting?.let { id ->
        AlertDialog(onDismissRequest = { deleting = null }, title = { Text("¿Borrar este usuario?") },
            text = { Column {
                Text("Se borrará su historial de este aparato. Si quieres conservarlo, expórtalo antes.")
                TextButton(onClick = { exporting = id; exportLauncher.launch("pianopro-${data.users.firstOrNull { it.id == id }?.name ?: "historial"}.json") }) { Text("Exportar su historial") }
            } },
            confirmButton = { TextButton(onClick = { vm.store.deleteUser(id); deleting = null }) { Text("Borrar") } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancelar") } })
    }
}

// ------------------------------------------------------------------ Configuración (los ajustes de uso, en ConfigSections.kt)
@Composable
fun SettingsScreen(vm: MainViewModel) {
    val ctx = LocalContext.current
    val data by vm.store.data.collectAsStateWithLifecycle()
    val devices by vm.midi.devices.collectAsStateWithLifecycle()
    val connected by vm.midi.connected.collectAsStateWithLifecycle()
    val canSend by vm.midi.canSend.collectAsStateWithLifecycle()
    val user = data.currentUser
    var exportAll by remember { mutableStateOf(false) }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) runCatching {
            val ids = if (exportAll) data.users.map { it.id } else listOfNotNull(user?.id)
            ctx.contentResolver.openOutputStream(uri)?.use { it.write(vm.store.exportJson(ids).toByteArray()) }
        }.onSuccess { vm.toast = "Historial exportado." }.onFailure { vm.toast = "Error al exportar: ${it.message}" }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) runCatching {
            val txt = ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes().toString(Charsets.UTF_8) }
            vm.store.importJson(txt)
        }.onSuccess { vm.toast = "Importado. $it" }.onFailure { vm.toast = "No se pudo importar: ${it.message}" }
    }
    PScaffold(vm, "Configuración") {
        SectionCard {
            Label("Piano (MIDI por USB)")
            if (!vm.midi.supported) Text("Este dispositivo no admite MIDI.", color = Color.Red)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Dot(if (connected != null) OkGreen else Color.Gray)
                Text(connected?.let { "Conectado: $it" + if (canSend) "" else " (solo entrada)" } ?: "Sin conectar")
            }
            for (d in devices) Row(verticalAlignment = Alignment.CenterVertically) {
                Text(d.name, modifier = Modifier.weight(1f))
                TextButton(onClick = { vm.midi.connect(d.info) }) { Text("Conectar") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { vm.midi.refresh() }) { Text("Buscar") }
                if (canSend) OutlinedButton(onClick = {
                    vm.midi.noteOn(60, 80); vm.midi.noteOn(64, 80); vm.midi.noteOn(67, 80)
                    android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ vm.midi.allNotesOff(); listOf(60, 64, 67).forEach { vm.midi.noteOff(it) } }, 1200)
                }) { Text("Probar sonido en el piano") }
            }
            Text("Conecta el puerto USB TO HOST del piano a este aparato con un cable USB-B a USB-C (OTG). En el YDP-145 no hace falta configurar nada.", style = MaterialTheme.typography.bodySmall)
        }
        ConfigSections(vm)
        SectionCard {
            Label("Usuarios e historial")
            OutlinedButton(onClick = { vm.go(Screen.Users) }, modifier = Modifier.fillMaxWidth()) { Text("Gestionar usuarios") }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { exportAll = false; exportLauncher.launch("pianopro-${user?.name ?: "historial"}.json") }, modifier = Modifier.weight(1f)) { Text("Exportar mi historial") }
                OutlinedButton(onClick = { exportAll = true; exportLauncher.launch("pianopro-todos.json") }, modifier = Modifier.weight(1f)) { Text("Exportar todos") }
            }
            OutlinedButton(onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "application/octet-stream", "*/*")) }, modifier = Modifier.fillMaxWidth()) { Text("Importar historial") }
            Text("El fichero incluye las evaluaciones, el nivel y las canciones del modo diversión. Al importar, si el usuario ya existe se combinan los historiales.", style = MaterialTheme.typography.bodySmall)
        }
        CloudCard(vm)
        SectionCard {
            Label("Acerca de")
            val appCtx = LocalContext.current
            val appVersion = remember { runCatching { appCtx.packageManager.getPackageInfo(appCtx.packageName, 0).versionName }.getOrNull() ?: "?" }
            Text("PianoPRO $appVersion · Partituras reales de dominio público: Mutopia Project y transcripciones de MuseScore del conjunto PDMX (Long et al., 2024, CC BY 4.0). Solo los ejercicios de técnica (escalas, arpegios y acordes) los genera la app.", style = MaterialTheme.typography.bodySmall)
            TextButton(onClick = { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.mutopiaproject.org"))) }) { Text("mutopiaproject.org", color = Navy) }
        }
        SectionCard {
            Label("Actualizaciones")
            val updScope = androidx.compose.runtime.rememberCoroutineScope()
            val checking = com.pianopro.app.update.Updater.state is com.pianopro.app.update.Updater.State.Checking
            Text("La app mira al abrirse si hay una versión nueva publicada en GitHub y te ofrece instalarla.", style = MaterialTheme.typography.bodySmall)
            Button(onClick = { com.pianopro.app.update.Updater.check(ctx, updScope, manual = true) }, enabled = !checking, modifier = Modifier.fillMaxWidth()) {
                Text(if (checking) "Buscando…" else "Buscar actualizaciones")
            }
        }
    }
}
