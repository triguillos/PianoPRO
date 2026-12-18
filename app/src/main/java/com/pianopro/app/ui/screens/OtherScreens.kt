package com.pianopro.app.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
    var pdfFor by remember { mutableStateOf<String?>(null) }
    // Se pueden elegir varias canciones a la vez (mantén pulsado un fichero y marca los demás).
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        val files = uris.mapNotNull { uri ->
            ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() }?.let { displayName(ctx, uri) to it }
        }
        if (files.size == 1) vm.importFun(files[0].first, files[0].second)
        else if (files.size > 1) vm.importFunMany(files)
    }
    val pdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val id = pdfFor
        if (uri != null && id != null) {
            runCatching { ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            vm.store.setFunPdf(id, uri.toString())
        }
        pdfFor = null
    }
    var confirmDelete by remember { mutableStateOf<String?>(null) }
    // Selección de varias canciones: añadirlas de golpe a una playlist o enviarlas a un amigo
    var selecting by remember { mutableStateOf(false) }
    val chosen = remember { androidx.compose.runtime.mutableStateListOf<String>() }
    var plMenu by remember { mutableStateOf(false) }
    var newPl by remember { mutableStateOf(false) }
    var pickFriend by remember { mutableStateOf(false) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    PScaffold(vm, "Modo diversión") {
        Text("Toca lo que te apetezca, sin subir de nivel. Busca una canción en las webs de partituras en formato MIDI, MusicXML o MuseScore (.mscz), impórtala (o compártela con PianoPRO desde el navegador o la carpeta de descargas) y la app te la reproducirá y evaluará igual que las del programa.")
        Text("El PDF solo sirve para leer la partitura: para evaluar hace falta el MIDI o el MusicXML de la misma canción.", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
        Button(onClick = { importLauncher.launch(arrayOf("audio/midi", "audio/x-midi", "audio/mid", "application/x-midi", "application/vnd.recordare.musicxml+xml", "application/vnd.recordare.musicxml", "application/xml", "text/xml", "application/octet-stream", "*/*")) },
            modifier = Modifier.fillMaxWidth()) { Text("Importar MIDI, MusicXML o MuseScore (una o varias)") }
        Button(onClick = { vm.go(Screen.FreeScores) }, modifier = Modifier.fillMaxWidth()) { Text("Buscar partituras libres (descarga directa)") }
        OutlinedButton(onClick = { vm.go(Screen.Browser) }, modifier = Modifier.fillMaxWidth()) { Text("Navegar por webs de partituras") }
        val uid = data.currentUser?.id
        val nLists = uid?.let { FunPrefs.playlists(it).size } ?: 0
        OutlinedButton(onClick = { vm.go(Screen.Playlist) }, modifier = Modifier.fillMaxWidth()) {
            Text(if (nLists == 0) "Playlists" else "Playlists ($nLists)")
        }
        if (pieces.isEmpty()) Text("Aún no has importado ninguna canción.")
        else Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Ordenar:", style = MaterialTheme.typography.bodyMedium)
            FilterChip(selected = !FunPrefs.alphabetical, onClick = { FunPrefs.chooseAlphabetical(false) }, label = { Text("Fecha de agregado") })
            FilterChip(selected = FunPrefs.alphabetical, onClick = { FunPrefs.chooseAlphabetical(true) }, label = { Text("Alfabético") })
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
        }
        val collator = remember { java.text.Collator.getInstance(Locale("es", "ES")).apply { strength = java.text.Collator.PRIMARY } }
        val sorted = if (FunPrefs.alphabetical) pieces.sortedWith { a, b -> collator.compare(a.title.trim(), b.title.trim()) }
            else pieces.sortedByDescending { it.addedAt }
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
                        Text(p.format.uppercase() + if (p.pdfUri != null) " · con PDF" else "", style = MaterialTheme.typography.bodySmall)
                    }
                    GradeBadge(best)
                    IconButton(onClick = { confirmDelete = p.id }) { Icon(Icons.Filled.Delete, "Borrar") }
                }
                Row {
                    TextButton(onClick = { pdfFor = p.id; pdfLauncher.launch(arrayOf("application/pdf")) }) { Text(if (p.pdfUri == null) "Asociar PDF" else "Cambiar PDF") }
                    TextButton(onClick = { vm.go(Screen.MySongS(p.id)) }) { Text("Piano moderno") }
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

// ------------------------------------------------------------------ Historial
@Composable
fun HistoryScreen(vm: MainViewModel) {
    val data by vm.store.data.collectAsStateWithLifecycle()
    val hist = data.currentUser?.history.orEmpty().sortedByDescending { it.timestamp }
    val fmt = remember { SimpleDateFormat("d MMM yyyy, HH:mm", Locale("es", "ES")) }
    PScaffold(vm, "Historial") {
        if (hist.isEmpty()) Text("Todavía no hay evaluaciones.")
        else {
            Text("${hist.size} evaluaciones · ${hist.count { it.superado }} superadas · media ${"%.2f".format(hist.map { it.nota }.average()).replace('.', ',')}")
        }
        if (hist.any { it.grabacion != null }) Text("Toca una evaluación para volver a ver tus fallos sobre la partitura y escuchar lo que tocaste.",
            style = MaterialTheme.typography.bodySmall)
        for (h in hist) SectionCard(onClick = if (h.grabacion != null) ({ vm.openRecording(h) }) else null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GradeBadge(h.nota)
                Column(Modifier.weight(1f)) {
                    Text(h.pieceTitle, fontWeight = FontWeight.Bold)
                    Text("${fmt.format(Date(h.timestamp))} · ${h.manos} · ${h.resumen}", style = MaterialTheme.typography.bodySmall)
                }
                if (h.superado) Icon(Icons.Filled.CheckCircle, "Superado", tint = OkGreen)
            }
        }
    }
}

// ------------------------------------------------------------------ Selector de nivel
@Composable
fun LevelPicker(courseId: String, step: Int, onChange: (String, Int) -> Unit) {
    Text("Curso", fontWeight = FontWeight.Medium)
    for (c in CurriculumData.courses) Row(verticalAlignment = Alignment.CenterVertically) {
        RadioButton(selected = c.id == courseId, onClick = { onChange(c.id, step) })
        Text(c.longName + if (!c.available) " (próximamente)" else "", style = MaterialTheme.typography.bodyMedium)
    }
    Text("Trimestre", fontWeight = FontWeight.Medium)
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (st in CurriculumData.course(courseId).steps) FilterChip(selected = st.number == step, onClick = { onChange(courseId, st.number) }, label = { Text(st.title) })
    }
}

// ------------------------------------------------------------------ Usuarios
@Composable
fun UsersScreen(vm: MainViewModel, firstRun: Boolean) {
    val data by vm.store.data.collectAsStateWithLifecycle()
    var adding by remember { mutableStateOf(firstRun) }
    var name by remember { mutableStateOf("") }
    var fromZero by remember { mutableStateOf(true) }
    var courseId by remember { mutableStateOf("eb1") }
    var step by remember { mutableStateOf(1) }
    var renaming by remember { mutableStateOf<Pair<String, String>?>(null) }
    var deleting by remember { mutableStateOf<String?>(null) }
    PScaffold(vm, if (firstRun) "Bienvenido a PianoPRO" else "Usuarios") {
        if (firstRun) {
            Text("PianoPRO te guía en el estudio del piano como en un conservatorio: cursos y trimestres con su técnica, estudios y obras, como en el programa oficial, y evalúa cómo tocas conectando tu piano por USB.")
        }
        if (!firstRun) for (u in data.users) {
            val selected = u.id == data.currentUser?.id
            SectionCard(onClick = { vm.store.selectUser(u.id); vm.home() }, container = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.White) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(u.name, fontWeight = FontWeight.Bold)
                        Text(com.pianopro.core.progress.ProgressCalculator(u).level().label, style = MaterialTheme.typography.bodySmall)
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
            Row(verticalAlignment = Alignment.CenterVertically) { RadioButton(fromZero, { fromZero = true }); Text("Empiezo desde cero") }
            Row(verticalAlignment = Alignment.CenterVertically) { RadioButton(!fromZero, { fromZero = false }); Text("Ya tengo nivel: elegir curso y trimestre") }
            if (!fromZero) LevelPicker(courseId, step) { c, s -> courseId = c; step = s }
            Button(onClick = {
                vm.store.addUser(name, if (fromZero) null else LevelRef(courseId, step))
                adding = false; name = ""; vm.home()
            }, enabled = name.isNotBlank(), modifier = Modifier.fillMaxWidth()) { Text("Crear") }
        } else Button(onClick = { adding = true }, modifier = Modifier.fillMaxWidth()) { Text("Añadir usuario") }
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
            text = { Text("Se borrará su historial de este dispositivo. Si quieres conservarlo, exporta antes el historial desde Ajustes.") },
            confirmButton = { TextButton(onClick = { vm.store.deleteUser(id); deleting = null }) { Text("Borrar") } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancelar") } })
    }
}

// ------------------------------------------------------------------ Ajustes
@Composable
fun SettingsScreen(vm: MainViewModel) {
    val ctx = LocalContext.current
    val data by vm.store.data.collectAsStateWithLifecycle()
    val devices by vm.midi.devices.collectAsStateWithLifecycle()
    val connected by vm.midi.connected.collectAsStateWithLifecycle()
    val canSend by vm.midi.canSend.collectAsStateWithLifecycle()
    val user = data.currentUser
    var lvlCourse by remember { mutableStateOf(user?.manualLevel?.courseId ?: "eb1") }
    var lvlStep by remember { mutableStateOf(user?.manualLevel?.step ?: 1) }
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
    PScaffold(vm, "Piano y ajustes") {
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
            Text("Conecta el puerto USB TO HOST del piano al móvil con un cable USB-B a USB-C (OTG). En el YDP-145 no hace falta configurar nada.", style = MaterialTheme.typography.bodySmall)
        }
        if (user != null) SectionCard {
            Label("Nivel de ${user.name}")
            Text("Si no empiezas desde cero, indica tu curso y trimestre: los anteriores se darán por superados.", style = MaterialTheme.typography.bodySmall)
            LevelPicker(lvlCourse, lvlStep) { c, s -> lvlCourse = c; lvlStep = s }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { vm.store.setManualLevel(LevelRef(lvlCourse, lvlStep)); vm.toast = "Nivel actualizado." }) { Text("Aplicar") }
                if (user.manualLevel != null) OutlinedButton(onClick = { vm.store.setManualLevel(null); vm.toast = "Se calcula solo con tus evaluaciones." }) { Text("Quitar nivel manual") }
            }
        }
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
