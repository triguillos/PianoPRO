package com.pianopro.app.ui.screens

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pianopro.app.PianoProApp
import com.pianopro.app.social.Friend
import com.pianopro.app.social.LiveMode
import com.pianopro.app.social.LiveState
import com.pianopro.app.ui.Dot
import com.pianopro.app.ui.Label
import com.pianopro.app.ui.MainViewModel
import com.pianopro.app.ui.Navy
import com.pianopro.app.ui.PScaffold
import com.pianopro.app.ui.SectionCard
import com.pianopro.core.remote.LiveRoute
import kotlinx.coroutines.launch

/** Amigos: cuenta de Google, solicitudes, canciones compartidas y tocar a distancia (escuchar o a 4 manos). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FriendsScreen(vm: MainViewModel) {
    val ctx = LocalContext.current
    val app = ctx.applicationContext as PianoProApp
    val social = app.social
    val me by social.me.collectAsStateWithLifecycle()
    val friends by social.friends.collectAsStateWithLifecycle()
    val inbox by social.inbox.collectAsStateWithLifecycle()
    val live by app.live.state.collectAsStateWithLifecycle()
    val data by vm.store.data.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var sendTo by remember { mutableStateOf<Friend?>(null) }
    // Llamada al tocar juntos: se pide permiso de micro (y cámara) justo antes de invitar
    var callKind by remember { mutableStateOf(com.pianopro.app.social.CallKind.VIDEO) }
    var pendingStart by remember { mutableStateOf<Pair<Friend, LiveMode>?>(null) }
    val callPerms = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()) { res ->
        val (f, m) = pendingStart ?: return@rememberLauncherForActivityResult
        pendingStart = null
        val mic = res[android.Manifest.permission.RECORD_AUDIO] == true || hasPerm(ctx, android.Manifest.permission.RECORD_AUDIO)
        val cam = res[android.Manifest.permission.CAMERA] == true || hasPerm(ctx, android.Manifest.permission.CAMERA)
        val k = when {
            !mic -> com.pianopro.app.social.CallKind.NONE
            callKind == com.pianopro.app.social.CallKind.VIDEO && !cam -> com.pianopro.app.social.CallKind.AUDIO
            else -> callKind
        }
        if (k != callKind) vm.toast = "Sin permiso de ${if (!mic) "micrófono" else "cámara"}: la sesión va ${if (k == com.pianopro.app.social.CallKind.NONE) "sin llamada" else "solo con voz"}."
        app.live.start(f, m, k)
    }
    fun startLive(f: Friend, m: LiveMode) {
        if (callKind == com.pianopro.app.social.CallKind.NONE) { app.live.start(f, m); return }
        pendingStart = f to m
        callPerms.launch(callPermissions(callKind))
    }
    // Permiso de notificaciones (Android 13+), pedido una vez al entrar con la cuenta
    val notifPerm = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) {}
    androidx.compose.runtime.LaunchedEffect(me?.uid) {
        if (me != null && android.os.Build.VERSION.SDK_INT >= 33 &&
            androidx.core.content.ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED)
            notifPerm.launch(android.Manifest.permission.POST_NOTIFICATIONS)
    }

    PScaffold(vm, "Amigos") {
        val user = me
        if (user == null) {
            SectionCard {
                Text("Toca con tus amigos o tu profesor", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Navy)
                Text("Entra con tu cuenta de Google para añadir amigos por su correo, enviaros canciones y tocar a distancia: " +
                    "escuchar lo que toca el otro en tu propio piano, o tocar a 4 manos cada uno en su casa.", style = MaterialTheme.typography.bodyMedium)
                Button(enabled = !busy, onClick = {
                    busy = true
                    scope.launch {
                        runCatching { social.signIn(ctx) }.onFailure { vm.toast = "No se pudo entrar: ${it.message ?: it.javaClass.simpleName}" }
                        busy = false
                    }
                }) { Text(if (busy) "Entrando…" else "Entrar con Google") }
            }
            return@PScaffold
        }

        var metroDialog by remember { mutableStateOf(false) }
        live?.let { LiveCard(it, onEnd = { app.live.end() }, onClose = { app.live.dismiss() }, onMetro = { on, bpm, beats -> app.live.setMetro(on, bpm, beats) },
            onMetroSettings = { metroDialog = true }) }
        if (metroDialog) live?.let { LiveMetroDialog(vm, it) { metroDialog = false } }
        val call by app.live.call.collectAsStateWithLifecycle()
        call?.let { if (live?.phase == "live") CallPanel(it) }

        // ---------------- canciones recibidas
        val loose = inbox.filter { !it.isPlaylist && it.group == null }
        val lists = inbox.filter { it.isPlaylist }
        if (loose.isNotEmpty() || lists.isNotEmpty()) SectionCard(container = MaterialTheme.colorScheme.secondaryContainer) {
            Label("Canciones que te han enviado")
            // Playlists compartidas: se guardan todas sus canciones (las que ya tenías no se repiten) y la playlist
            for (pl in lists) {
                val songs = inbox.filter { !it.isPlaylist && it.group == pl.group }.sortedBy { it.pos }
                Text("Playlist «${pl.title}» · de ${pl.fromName} · ${pl.count} canciones", fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(enabled = !busy, onClick = {
                        busy = true
                        scope.launch {
                            runCatching {
                                val files = songs.map { s -> s.fileName to social.takeSong(s) }
                                val ids = vm.importFunMany(files, songs.map { it.title })
                                val uid = vm.store.currentUser?.id ?: error("No hay usuario")
                                val taken = com.pianopro.app.ui.screens.FunPrefs.playlists(uid).map { it.name }
                                val name = if (pl.title in taken) "${pl.title} (de ${pl.fromName})" else pl.title
                                val created = com.pianopro.app.ui.screens.FunPrefs.create(uid, name)
                                com.pianopro.app.ui.screens.FunPrefs.setSongs(uid, created.id, ids.filterNotNull().distinct())
                                social.discardSong(pl)
                                name
                            }.onSuccess { vm.toast = "Playlist «$it» guardada en tu Modo diversión." }.onFailure { vm.toast = it.message }
                            busy = false
                        }
                    }) { Text("Guardar playlist") }
                    TextButton(onClick = { scope.launch { songs.forEach { social.discardSong(it) }; social.discardSong(pl) } }) { Text("Descartar") }
                }
            }
            if (loose.size > 1) Button(enabled = !busy, onClick = {
                busy = true
                scope.launch {
                    runCatching {
                        val files = loose.map { s -> s.fileName to social.takeSong(s) }
                        vm.importFunMany(files, loose.map { it.title })
                    }.onFailure { vm.toast = it.message }
                    busy = false
                }
            }) { Text("Guardar todas (${loose.size})") }
            for (s in loose) {
                Text("«${s.title}» · de ${s.fromName}", fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        scope.launch {
                            runCatching { social.takeSong(s) }
                                .onSuccess { bytes -> vm.importFun(s.fileName, bytes, forcedTitle = s.title) }
                                .onFailure { vm.toast = it.message }
                        }
                    }) { Text("Guardar en Modo diversión") }
                    TextButton(onClick = { scope.launch { social.discardSong(s) } }) { Text("Descartar") }
                }
            }
        }

        // ---------------- solicitudes recibidas
        val requests = friends.filter { it.pendingForMe }
        if (requests.isNotEmpty()) SectionCard(container = MaterialTheme.colorScheme.secondaryContainer) {
            Label("Solicitudes de amistad")
            for (f in requests) {
                Text("${f.name} (${f.email}) quiere añadirte", fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { scope.launch { runCatching { social.accept(f.uid) } } }) { Text("Aceptar") }
                    TextButton(onClick = { scope.launch { runCatching { social.remove(f.uid) } } }) { Text("Rechazar") }
                }
            }
        }

        // ---------------- amigos
        val mine = friends.filter { it.isFriend }
        SectionCard {
            Label("Tus amigos")
            if (friends.any { it.isFriend }) {
                Text("Al tocar juntos:", style = MaterialTheme.typography.bodySmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (k in com.pianopro.app.social.CallKind.entries)
                        androidx.compose.material3.FilterChip(selected = callKind == k, onClick = { callKind = k }, label = { Text(k.label) })
                }
            }
            if (mine.isEmpty()) Text("Todavía no tienes amigos añadidos. Escribe abajo el Gmail de tu alumna, tu profesor o un amigo.", style = MaterialTheme.typography.bodySmall)
            for (f in mine) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Dot(if (f.online) Color(0xFF2E7D32) else Color(0xFFBDBDBD))
                        Column(Modifier.weight(1f)) {
                            Text(f.name, fontWeight = FontWeight.Bold)
                            Text(if (f.online) "Conectado ahora" else "No conectado", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { sendTo = f }) { Text("Enviar canción") }
                        OutlinedButton(enabled = live == null, onClick = { startLive(f, LiveMode.LISTEN) }) { Text("Escucharle") }
                        OutlinedButton(enabled = live == null, onClick = { startLive(f, LiveMode.SHOW) }) { Text("Que me escuche") }
                        Button(enabled = live == null, onClick = { startLive(f, LiveMode.DUO) }) { Text("A 4 manos") }
                    }
                    if (!f.online) Text("Para tocar juntos, ${f.name} tiene que tener PianoPRO abierto. Las canciones le llegarán aunque no lo esté.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
                }
            }
        }

        // ---------------- modo profesor
        if (mine.isNotEmpty()) SectionCard(onClick = { vm.go(com.pianopro.app.ui.Screen.Classroom) }) {
            Text("Profesor y alumnos  ›", fontWeight = FontWeight.Bold, color = Navy)
            Text("Si alguno es tu alumno o tu profesor, aquí se ve el progreso (con permiso del alumno) y se mandan los deberes.", style = MaterialTheme.typography.bodySmall)
        }

        // ---------------- añadir
        SectionCard {
            Label("Añadir amigo")
            var email by remember { mutableStateOf("") }
            OutlinedTextField(email, { email = it }, label = { Text("Su Gmail") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email), modifier = Modifier.fillMaxWidth())
            Button(enabled = email.contains('@') && !busy, onClick = {
                busy = true
                scope.launch {
                    vm.toast = runCatching { social.addFriend(email) }.getOrElse { "No se pudo: ${it.message}" }
                    email = ""; busy = false
                }
            }) { Text("Enviar solicitud") }
            Text("La otra persona tiene que haber entrado al menos una vez en Amigos con esa cuenta de Google.", style = MaterialTheme.typography.bodySmall)
            for (f in friends.filter { it.sentByMe }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Esperando a ${f.name} (${f.email})", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = { scope.launch { runCatching { social.remove(f.uid) } } }) { Text("Cancelar") }
                }
            }
        }

        SectionCard {
            Label("Tu cuenta")
            Text("${user.name} · ${user.email}")
            TextButton(onClick = { app.live.end(); social.signOut() }) { Text("Cerrar sesión") }
        }
    }

    // ---------------- elegir canción para enviar
    // ---------------- elegir canciones para enviar (en orden alfabético, con casillas para enviar varias)
    sendTo?.let { f ->
        val collator = remember { java.text.Collator.getInstance(java.util.Locale("es", "ES")).apply { strength = java.text.Collator.PRIMARY } }
        val songs = data.currentUser?.funPieces.orEmpty().sortedWith { a, b -> collator.compare(a.title.trim(), b.title.trim()) }
        val chosen = remember(f.uid) { androidx.compose.runtime.mutableStateListOf<String>() }
        AlertDialog(onDismissRequest = { sendTo = null },
            title = { Text("Enviar a ${f.name}") },
            text = {
                Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                    if (songs.isEmpty()) Text("No tienes canciones en el Modo diversión. Importa allí un MIDI y podrás enviarlo.")
                    else Row(verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.material3.Checkbox(checked = chosen.size == songs.size,
                            onCheckedChange = { all -> chosen.clear(); if (all) chosen.addAll(songs.map { it.id }) })
                        Text("Todas", fontWeight = FontWeight.Bold)
                    }
                    for (p in songs) Row(verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.material3.Checkbox(checked = p.id in chosen, onCheckedChange = { on -> if (on) chosen += p.id else chosen -= p.id })
                        Text(p.title, Modifier.weight(1f))
                    }
                }
            },
            confirmButton = {
                Button(enabled = chosen.isNotEmpty(), onClick = {
                    val pick = songs.filter { it.id in chosen }
                    sendTo = null
                    scope.launch {
                        var ok = 0; val failed = ArrayList<String>()
                        for (p in pick) runCatching {
                            social.sendSong(f.uid, p.title, p.fileName, java.io.File(vm.store.funDir, p.fileName).readBytes())
                        }.onSuccess { ok++ }.onFailure { failed += p.title }
                        vm.toast = (if (ok == 1) "1 canción enviada a ${f.name}." else "$ok canciones enviadas a ${f.name}.") +
                            if (failed.isNotEmpty()) " No se pudieron enviar: ${failed.joinToString(", ")}." else ""
                    }
                }) { Text(if (chosen.size <= 1) "Enviar" else "Enviar ${chosen.size}") }
            },
            dismissButton = { TextButton(onClick = { sendTo = null }) { Text("Cancelar") } })
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LiveCard(s: LiveState, onEnd: () -> Unit, onClose: () -> Unit, onMetro: (Boolean, Int, Int) -> Unit, onMetroSettings: () -> Unit) {
    SectionCard(container = Navy) {
        Label(when (s.mode) { LiveMode.DUO -> "A 4 manos"; else -> "Modo escucha" }, Color(0xFFE8C766))
        val what = when {
            s.mode == LiveMode.DUO -> "Lo que toquéis los dos suena en los dos pianos."
            s.receives -> "Lo que toque ${s.friendName} suena también en tu piano."
            else -> "Lo que toques suena también en el piano de ${s.friendName}."
        }
        Text(what, color = Color.White)
        val status = when (s.phase) {
            "waiting" -> "Esperando a que ${s.friendName} acepte…"
            "connecting" -> "Conectando…"
            "live" -> when (s.route) {
                LiveRoute.CONNECTING -> "Conectando…"
                LiveRoute.DIRECT -> "Conectados directamente" + (s.delayMs?.let { " · retraso $it ms" } ?: "")
                LiveRoute.RELAY -> "Conectados por el servidor" + (s.delayMs?.let { " · retraso $it ms" } ?: "")
            }
            else -> s.message ?: "Sesión terminada."
        }
        Text(status, color = Color(0xFFDCE3EE), style = MaterialTheme.typography.bodyMedium)
        if (s.phase == "live" && s.mode == LiveMode.DUO) s.delayMs?.let { d ->
            Text(when {
                d <= 30 -> "Retraso bajo: se puede tocar a la vez."
                d <= 60 -> "Retraso notable: mejor obras lentas, o que uno lleve el pulso y el otro le siga."
                else -> "Retraso alto: para tocar a la vez se notará; el modo escucha funciona bien."
            }, color = Color(0xFFDCE3EE), style = MaterialTheme.typography.bodySmall)
        }
        // Metrónomo común: lo enciende o cambia cualquiera de los dos y suena a la vez en los dos móviles
        if (s.phase == "live") {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                androidx.compose.material3.Switch(checked = s.metroOn, onCheckedChange = { onMetro(it, s.metroBpm, s.metroBeats) })
                Text("Metrónomo común", color = Color.White, modifier = Modifier.weight(1f))
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for (d in listOf(-10, -1)) TextButton(onClick = { onMetro(s.metroOn, (s.metroBpm + d).coerceIn(30, 240), s.metroBeats) }) { Text("$d", color = Color.White) }
                Text("♩ = ${s.metroBpm}", color = Color.White, fontWeight = FontWeight.Bold)
                for (d in listOf(1, 10)) TextButton(onClick = { onMetro(s.metroOn, (s.metroBpm + d).coerceIn(30, 240), s.metroBeats) }) { Text("+$d", color = Color.White) }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (b in listOf(2, 3, 4, 6)) androidx.compose.material3.FilterChip(selected = s.metroBeats == b,
                    onClick = { onMetro(s.metroOn, s.metroBpm, b) }, label = { Text("$b/4", color = Color.White) })
            }
            OutlinedButton(onClick = onMetroSettings) { Text("Sonido y ajustes del metrónomo", color = Color.White) }
            Text("Suena a la vez en los dos pianos, ajustado al retraso de la conexión. Cualquiera de los dos puede encenderlo o cambiar el tempo; el volumen y el sonido los elige cada uno para el suyo.",
                color = Color(0xFFBDBDBD), style = MaterialTheme.typography.bodySmall)
        }
        if (s.phase == "ended") Button(onClick = onClose) { Text("Cerrar") }
        else Button(onClick = onEnd, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFC62828))) { Text("Terminar") }
    }
}

/** Aviso, en cualquier pantalla, de que un amigo te invita a tocar. */
@Composable
fun LiveInviteDialog(vm: MainViewModel) {
    val app = LocalContext.current.applicationContext as PianoProApp
    val invites by app.social.invites.collectAsStateWithLifecycle()
    val live by app.live.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val inv = invites.firstOrNull() ?: return
    if (live != null && live?.phase != "ended") return
    val text = when (inv.mode) {
        LiveMode.LISTEN -> "${inv.fromName} quiere escucharte: lo que toques sonará también en su piano."
        LiveMode.SHOW -> "${inv.fromName} quiere que le escuches: lo que toque sonará también en tu piano."
        LiveMode.DUO -> "${inv.fromName} te invita a tocar a 4 manos: lo que toquéis los dos sonará en los dos pianos."
    }
    val ctx = LocalContext.current
    fun go(withCall: Boolean) {
        app.live.dismiss(); app.live.accept(inv, withCall)
        if (vm.current != com.pianopro.app.ui.Screen.Friends) vm.go(com.pianopro.app.ui.Screen.Friends)
    }
    val perms = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()) {
        go(withCall = hasPerm(ctx, android.Manifest.permission.RECORD_AUDIO))
    }
    val withCall = inv.call != com.pianopro.app.social.CallKind.NONE
    AlertDialog(onDismissRequest = {},
        title = { Text("Invitación de ${inv.fromName}") },
        text = { Text(text + when (inv.call) {
            com.pianopro.app.social.CallKind.VIDEO -> " Con videollamada."
            com.pianopro.app.social.CallKind.AUDIO -> " Con llamada de voz."
            else -> ""
        }) },
        confirmButton = { Button(onClick = { if (withCall) perms.launch(callPermissions(inv.call)) else go(false) }) { Text("Aceptar") } },
        dismissButton = {
            Row {
                if (withCall) TextButton(onClick = { go(false) }) { Text("Sin llamada") }
                TextButton(onClick = { scope.launch { app.social.dismissInvite(inv, accepted = false) } }) { Text("Ahora no") }
            }
        })
}

private fun hasPerm(ctx: android.content.Context, p: String) =
    androidx.core.content.ContextCompat.checkSelfPermission(ctx, p) == android.content.pm.PackageManager.PERMISSION_GRANTED

private fun callPermissions(k: com.pianopro.app.social.CallKind) =
    if (k == com.pianopro.app.social.CallKind.VIDEO) arrayOf(android.Manifest.permission.RECORD_AUDIO, android.Manifest.permission.CAMERA)
    else arrayOf(android.Manifest.permission.RECORD_AUDIO)

/** Vídeo del otro en grande, tu cámara en pequeño y los botones de micro y cámara. */
@Composable
private fun CallPanel(call: com.pianopro.app.social.VideoCall) {
    val app = LocalContext.current.applicationContext as PianoProApp
    val st by call.state.collectAsStateWithLifecycle()
    SectionCard(container = Color.Black) {
        androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth().height(280.dp)) {
            // Vídeo del otro (con su cara centrada)
            RemoteVideo(call, st.remoteVideo, st.centerRemote, overlay = false, scaling = org.webrtc.RendererCommon.ScalingType.SCALE_ASPECT_FIT,
                modifier = Modifier.fillMaxSize())
            if (!st.remoteVideo) Text(if (st.connected) "Sin vídeo del otro lado" else "Conectando la llamada…",
                color = Color.White, modifier = Modifier.align(Alignment.Center))
            // Tu cámara
            call.localVideo?.let { local ->
                if (st.camOn) androidx.compose.ui.viewinterop.AndroidView(
                    factory = { c -> org.webrtc.SurfaceViewRenderer(c).apply {
                        init(call.egl.eglBaseContext, null); setMirror(true); setZOrderMediaOverlay(true)
                        setScalingType(org.webrtc.RendererCommon.ScalingType.SCALE_ASPECT_FILL)
                        local.addSink(this)
                    } },
                    onRelease = { r -> runCatching { local.removeSink(r) }; r.release() },
                    modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp).width(90.dp).height(120.dp),
                )
            }
        }
        st.error?.let { Text(it, color = Color(0xFFFFCDD2), style = MaterialTheme.typography.bodySmall) }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { call.setMic(!st.micOn) }) { Text(if (st.micOn) "Silenciar micro" else "Activar micro", color = Color.White) }
            OutlinedButton(onClick = { call.setPianoGate(!st.pianoGate) }) {
                Text(if (st.pianoGate) "Micro mientras tocáis: cortado" else "Micro mientras tocáis: abierto", color = Color.White)
            }
            if (call.localVideo != null) {
                OutlinedButton(onClick = { call.setCamera(!st.camOn) }) { Text(if (st.camOn) "Apagar cámara" else "Encender cámara", color = Color.White) }
                OutlinedButton(onClick = { call.switchCamera() }) { Text("Girar cámara", color = Color.White) }
                OutlinedButton(onClick = { call.setAutoFrame(!st.autoFrame) }) { Text(if (st.autoFrame) "Encuadre automático: sí" else "Encuadre automático: no", color = Color.White) }
            }
            if (st.remoteVideo) OutlinedButton(onClick = { call.setCenterRemote(!st.centerRemote) }) {
                Text(if (st.centerRemote) "Centrar su cara: sí" else "Centrar su cara: no", color = Color.White)
            }
            OutlinedButton(onClick = { call.setVoiceFilter(!st.voiceFilter) }) {
                Text(if (st.voiceFilter) "Filtro de voz: puesto" else "Filtro de voz: quitado", color = Color.White)
            }
            OutlinedButton(onClick = { app.live.hangUp() }) { Text("Colgar (el piano sigue)", color = Color(0xFFFF8A80)) }
        }
        VoiceFilterNote(st.voiceFilter)
        if (st.pianoGate && st.gated && st.micOn) Text("Suena el piano: tu micro está en pausa y vuelve solo al parar.",
            color = Color(0xFFFFE082), style = MaterialTheme.typography.bodySmall)
        Text(if (st.pianoGate) "Mientras suena el piano (el tuyo o el del otro) tu micro se corta, y mientras suena el suyo se baja su voz, para que por la llamada solo vaya la voz: el piano ya lo oís cada uno en el suyo por MIDI, sin retraso."
            else "Con el micro abierto mientras tocáis, el otro puede oír tu piano repetido por la llamada.",
            color = Color(0xFFBDBDBD), style = MaterialTheme.typography.bodySmall)
    }
}

/**
 * Ventanita flotante con el vídeo del otro mientras hay videollamada y se está en otra pantalla de la app
 * (una partitura, el modo diversión…). Empieza abajo a la derecha, se puede arrastrar, y al tocarla se vuelve a Amigos.
 */
@Composable
fun FloatingCall(vm: MainViewModel = androidx.lifecycle.viewmodel.compose.viewModel()) {
    val app = LocalContext.current.applicationContext as PianoProApp
    val call by app.live.call.collectAsStateWithLifecycle()
    val live by app.live.state.collectAsStateWithLifecycle()
    val c = call ?: return
    if (live?.phase != "live" || vm.current == com.pianopro.app.ui.Screen.Friends) return
    val st by c.state.collectAsStateWithLifecycle()
    var dx by remember { mutableStateOf(0f) }
    var dy by remember { mutableStateOf(0f) }
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize().padding(12.dp)) {
        val density = androidx.compose.ui.platform.LocalDensity.current
        val btn = 24.dp
        val buttons = if (c.localVideo != null) 6 else 5
        var metroDialog by remember { mutableStateOf(false) }
        if (metroDialog) live?.let { LiveMetroDialog(vm, it) { metroDialog = false } }
        val w = maxOf(110.dp, btn * buttons + 3.dp * (buttons - 1) + 8.dp)
        val vh = 150.dp
        val h = vh + btn + 8.dp
        // Límites para no sacarla de la pantalla (se mueve desde la esquina inferior derecha)
        val maxX = with(density) { (maxWidth - w).toPx() }
        val maxY = with(density) { (maxHeight - h - 56.dp).toPx() }
        Column(
            Modifier.align(Alignment.BottomEnd).padding(bottom = 56.dp)
                .offset { androidx.compose.ui.unit.IntOffset(dx.toInt(), dy.toInt()) }
                .width(w)
                .clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                .background(Color(0xE6101418)),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth().height(vh).background(Color.Black)) {
                RemoteVideo(c, st.remoteVideo, st.centerRemote, overlay = true, scaling = org.webrtc.RendererCommon.ScalingType.SCALE_ASPECT_FILL,
                    modifier = Modifier.fillMaxSize())
                if (!st.remoteVideo) Text(live?.friendName ?: "", color = Color.White, style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.align(Alignment.Center).padding(4.dp))
                if (!st.micOn) Text("Micro silenciado", color = Color.White, style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.align(Alignment.BottomCenter).background(Color(0x99000000)).padding(2.dp))
                else if (st.pianoGate && st.gated) Text("Suena el piano", color = Color(0xFFFFE082), style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.align(Alignment.BottomCenter).background(Color(0x99000000)).padding(2.dp))
                // Capa transparente encima del vídeo para arrastrar y tocar (el visor de vídeo no se queda los toques)
                androidx.compose.foundation.layout.Box(Modifier.matchParentSize()
                    .pointerInput(maxX, maxY) {
                        detectDragGestures { change, drag ->
                            change.consume()
                            dx = (dx + drag.x).coerceIn(-maxX, 0f)
                            dy = (dy + drag.y).coerceIn(-maxY, 0f)
                        }
                    }
                    .pointerInput(Unit) { detectTapGestures { vm.go(com.pianopro.app.ui.Screen.Friends) } })
            }
            CallControlsRow(c, btn, onHangUp = { app.live.end() }, metroOn = live?.metroOn == true, onMetro = { metroDialog = true })
        }
    }
}

/**
 * Vídeo del otro, con su cara centrada si [center] (el encuadre se hace aquí, sobre lo que llega).
 * [overlay] para la ventanita, que va por encima del resto de la pantalla.
 */
@Composable
private fun RemoteVideo(call: com.pianopro.app.social.VideoCall, hasVideo: Boolean, center: Boolean, overlay: Boolean,
                        scaling: org.webrtc.RendererCommon.ScalingType, modifier: Modifier) {
    androidx.compose.ui.viewinterop.AndroidView(
        factory = { ctx -> org.webrtc.SurfaceViewRenderer(ctx).apply {
            init(call.egl.eglBaseContext, null)
            if (overlay) setZOrderMediaOverlay(true)
            setScalingType(scaling)
            tag = com.pianopro.app.social.FaceFramer.Sink(this)
        } },
        update = { r ->
            val sink = r.tag as com.pianopro.app.social.FaceFramer.Sink
            sink.on = center
            if (hasVideo) call.attachRemote(sink)
            call.onRemoteVideo = { t -> r.post { if (!call.closed) runCatching { t?.addSink(sink) } } }
        },
        onRelease = { r ->
            val sink = r.tag as com.pianopro.app.social.FaceFramer.Sink
            call.detachRemote(sink); sink.close(); r.release()
        },
        modifier = modifier,
    )
}

/**
 * Metrónomo común de la sesión con todos sus ajustes: encenderlo, tempo y compás (compartidos con tu amigo)
 * y volumen, tono y sonido del clic (solo en tu aparato, los mismos de Ajustes del metrónomo).
 */
@Composable
private fun LiveMetroDialog(vm: MainViewModel, s: LiveState, onDismiss: () -> Unit) {
    val app = LocalContext.current.applicationContext as PianoProApp
    val live by app.live.state.collectAsStateWithLifecycle()
    val st = live ?: s
    fun set(on: Boolean = st.metroOn, bpm: Int = st.metroBpm, beats: Int = st.metroBeats) = app.live.setMetro(on, bpm.coerceIn(30, 240), beats)
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Metrónomo común") },
        text = {
            Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.material3.Switch(checked = st.metroOn, onCheckedChange = { set(on = it) })
                    Text(if (st.metroOn) "Encendido (suena en los dos)" else "Apagado", Modifier.padding(start = 8.dp))
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    for (d in listOf(-10, -1)) TextButton(onClick = { set(bpm = st.metroBpm + d) }) { Text("$d") }
                    Text("♩ = ${st.metroBpm}", fontWeight = FontWeight.Bold, color = Navy)
                    for (d in listOf(1, 10)) TextButton(onClick = { set(bpm = st.metroBpm + d) }) { Text("+$d") }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (b in listOf(2, 3, 4, 6)) androidx.compose.material3.FilterChip(selected = st.metroBeats == b,
                        onClick = { set(beats = b) }, label = { Text("$b/4") })
                }
                Text("Solo en tu aparato", fontWeight = FontWeight.Bold, color = Navy)
                MetroSoundSettings(vm)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cerrar") } })
}

/** Aviso del filtro de voz si en este aparato no ha podido ponerse. */
@Composable
private fun VoiceFilterNote(on: Boolean) {
    var slow by remember { mutableStateOf(false) }
    var ready by remember { mutableStateOf(true) }
    var failed by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(on) {
        while (true) {
            slow = com.pianopro.app.social.VoiceFilter.tooSlow
            ready = com.pianopro.app.social.VoiceFilter.ready
            failed = com.pianopro.app.social.VoiceFilter.failed
            kotlinx.coroutines.delay(1000)
        }
    }
    val msg = when {
        !on -> null
        failed -> "El filtro de voz no está disponible en este aparato: la voz va sin filtro."
        slow -> "El filtro de voz va demasiado lento en este aparato y se ha apartado: la voz va sin filtro."
        !ready -> "Preparando el filtro de voz…"
        else -> "Filtro de voz puesto: deja pasar tu voz y apaga el resto (el piano que se cuele, ruidos). Retrasa un poco solo la voz, nunca las notas ni el metrónomo."
    }
    msg?.let { Text(it, color = Color(0xFFBDBDBD), style = MaterialTheme.typography.bodySmall) }
}

/**
 * Elegir un amigo (para compartirle una playlist). Si no has entrado en Amigos o no tienes amigos, lo explica.
 */
@Composable
fun PickFriendDialog(title: String, onDismiss: () -> Unit, onPick: (Friend) -> Unit) {
    val app = LocalContext.current.applicationContext as PianoProApp
    val me by app.social.me.collectAsStateWithLifecycle()
    val friends by app.social.friends.collectAsStateWithLifecycle()
    val mine = friends.filter { it.isFriend }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(title) },
        text = {
            Column(Modifier.heightIn(max = 400.dp).verticalScroll(rememberScrollState())) {
                when {
                    me == null -> Text("Primero entra con tu cuenta de Google en Amigos (desde la pantalla de inicio).")
                    mine.isEmpty() -> Text("Todavía no tienes amigos añadidos. Añádelos en Amigos con su Gmail.")
                }
                for (f in mine) TextButton(onClick = { onPick(f) }) {
                    Text(f.name + if (f.online) " · conectado" else "", Modifier.fillMaxWidth())
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } })
}
