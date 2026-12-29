package com.pianopro.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pianopro.app.audio.Output
import com.pianopro.app.audio.PlaylistSong
import com.pianopro.app.ui.MainViewModel
import com.pianopro.app.ui.Navy
import com.pianopro.app.ui.PScaffold
import com.pianopro.app.ui.SectionCard
import kotlinx.coroutines.launch

/** Una playlist del modo diversión: nombre, canciones (ids de FunPiece, en orden) y descanso entre canciones. */
data class FunPlaylist(val id: String, val name: String, val songs: List<String>, val rest: Int = 5)

/** Ajustes del modo diversión: orden de la lista y playlists (de cada usuario). */
object FunPrefs {
    private var prefs: android.content.SharedPreferences? = null
    /** Orden de la lista de canciones. */
    enum class Order(val code: String, val label: String) { DATE("fecha", "Fecha de agregado"), ALPHABETICAL("alfabetico", "Alfabético"), DIFFICULTY("dificultad", "Dificultad") }
    var order by mutableStateOf(Order.DATE); private set
    /** Descanso por defecto (el de antes de haber varias playlists); se usa para las playlists nuevas. */
    var restSeconds by mutableIntStateOf(5); private set
    /** Reproducción aleatoria: baraja el orden de la playlist (en cada vuelta). */
    var shuffle by mutableStateOf(false); private set
    /** Reproducción continua: al acabar la playlist vuelve a empezar. */
    var loop by mutableStateOf(false); private set
    /** Playlists de cada usuario. */
    private val lists = mutableStateMapOf<String, List<FunPlaylist>>()
    /** Playlist elegida en la pantalla Playlist, por usuario. */
    private val selected = mutableStateMapOf<String, String>()

    /** Última canción abierta de cada usuario («id|momento») y canciones fijadas con la chincheta (la última fijada, primero). */
    private val lastSongs = mutableStateMapOf<String, String>()
    private val pins = mutableStateMapOf<String, List<String>>()

    fun init(ctx: android.content.Context) {
        if (prefs != null) return
        read(ctx.getSharedPreferences("ajustes", android.content.Context.MODE_PRIVATE))
    }
    /** Vuelve a leerlo todo cuando llega algo de otro dispositivo (ver CloudSync). */
    fun reload() { val p = prefs ?: return; lists.clear(); lastSongs.clear(); pins.clear(); read(p) }

    private fun read(pr: android.content.SharedPreferences) {
        prefs = pr
        order = pr.getString("diversion_orden", null).let { c -> Order.entries.firstOrNull { it.code == c } } ?: Order.DATE
        restSeconds = pr.getInt("playlist_descanso", 5)
        shuffle = pr.getBoolean("lista_aleatoria", false)
        loop = pr.getBoolean("lista_continua", false)
        for ((k, v) in pr.all) {
            if (v !is String) continue
            when {
                k.startsWith("playlists_") -> lists[k.removePrefix("playlists_")] = decode(v)
                k.startsWith("diversion_ultima_") -> lastSongs[k.removePrefix("diversion_ultima_")] = v
                k.startsWith("diversion_fijadas_") -> pins[k.removePrefix("diversion_fijadas_")] = v.split(',').filter { it.isNotBlank() }
                k.startsWith("playlist_sel_") -> selected[k.removePrefix("playlist_sel_")] = v
            }
        }
        // De la versión con una sola playlist: se convierte en «Mi playlist» (una sola vez)
        for ((k, v) in pr.all) if (k.startsWith("playlist_") && k != "playlist_descanso" && !k.startsWith("playlist_sel_") && v is String) {
            val uid = k.removePrefix("playlist_")
            if (uid in lists) continue
            val ids = v.split(',').filter { it.isNotBlank() }
            save(uid, listOf(FunPlaylist(java.util.UUID.randomUUID().toString(), "Mi playlist", ids, restSeconds)))
        }
    }

    private fun decode(json: String): List<FunPlaylist> = runCatching {
        val a = org.json.JSONArray(json)
        (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            val songs = o.optJSONArray("songs")
            FunPlaylist(o.getString("id"), o.optString("name", "Playlist"),
                if (songs == null) emptyList() else (0 until songs.length()).map { songs.getString(it) }, o.optInt("rest", 5))
        }
    }.getOrDefault(emptyList())

    private fun save(uid: String, l: List<FunPlaylist>) {
        lists[uid] = l
        val a = org.json.JSONArray()
        for (p in l) a.put(org.json.JSONObject().put("id", p.id).put("name", p.name).put("rest", p.rest)
            .put("songs", org.json.JSONArray(p.songs)))
        prefs?.edit()?.putString("playlists_$uid", a.toString())?.apply()
    }

    fun chooseOrder(v: Order) { order = v; prefs?.edit()?.putString("diversion_orden", v.code)?.apply() }
    fun changeShuffle(v: Boolean) { shuffle = v; prefs?.edit()?.putBoolean("lista_aleatoria", v)?.apply() }
    fun changeLoop(v: Boolean) { loop = v; prefs?.edit()?.putBoolean("lista_continua", v)?.apply() }

    /** Se abre una canción: pasa a ser «la última» del usuario. */
    fun recordSong(uid: String, songId: String) {
        val v = "$songId|${System.currentTimeMillis()}"
        lastSongs[uid] = v; prefs?.edit()?.putString("diversion_ultima_$uid", v)?.apply()
    }
    /** Última canción abierta y cuándo (null si aún no hay). */
    fun lastSong(uid: String): Pair<String, Long>? = lastSongs[uid]?.let { it.substringBefore('|') to (it.substringAfter('|').toLongOrNull() ?: 0L) }
    fun pinned(uid: String): List<String> = pins[uid].orEmpty()
    fun togglePin(uid: String, songId: String) {
        val l = pinned(uid).let { if (songId in it) it - songId else listOf(songId) + it }
        pins[uid] = l; prefs?.edit()?.putString("diversion_fijadas_$uid", l.joinToString(","))?.apply()
    }

    fun playlists(uid: String): List<FunPlaylist> = lists[uid].orEmpty()
    /** La playlist que se ve en la pantalla Playlist (la elegida, o la primera). */
    fun current(uid: String): FunPlaylist? = playlists(uid).let { l -> l.firstOrNull { it.id == selected[uid] } ?: l.firstOrNull() }
    fun select(uid: String, id: String) { selected[uid] = id; prefs?.edit()?.putString("playlist_sel_$uid", id)?.apply() }

    private fun edit(uid: String, id: String, f: (FunPlaylist) -> FunPlaylist) = save(uid, playlists(uid).map { if (it.id == id) f(it) else it })

    fun create(uid: String, name: String): FunPlaylist {
        val p = FunPlaylist(java.util.UUID.randomUUID().toString(), name.trim().ifEmpty { "Playlist ${playlists(uid).size + 1}" }, emptyList(), restSeconds)
        save(uid, playlists(uid) + p)
        select(uid, p.id)
        return p
    }
    fun rename(uid: String, id: String, name: String) = edit(uid, id) { it.copy(name = name.trim().ifEmpty { it.name }) }
    fun delete(uid: String, id: String) = save(uid, playlists(uid).filter { it.id != id })
    fun setSongs(uid: String, id: String, songs: List<String>) = edit(uid, id) { it.copy(songs = songs) }
    fun setRest(uid: String, id: String, s: Int) = edit(uid, id) { it.copy(rest = s.coerceIn(0, 3600)) }
    /** Añade la canción a la playlist o la quita si ya estaba. */
    fun toggle(uid: String, id: String, songId: String) = edit(uid, id) { p -> p.copy(songs = if (songId in p.songs) p.songs - songId else p.songs + songId) }
    fun add(uid: String, id: String, songId: String) = edit(uid, id) { p -> if (songId in p.songs) p else p.copy(songs = p.songs + songId) }
}

/** Diálogo para poner nombre a una playlist (nueva o al renombrarla). */
@Composable
fun PlaylistNameDialog(title: String, initial: String, onDismiss: () -> Unit, onOk: (String) -> Unit) {
    var name by remember { mutableStateOf(initial) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(title) },
        text = { OutlinedTextField(name, { name = it.take(60) }, label = { Text("Nombre") }, singleLine = true, modifier = Modifier.fillMaxWidth()) },
        confirmButton = { TextButton(onClick = { onOk(name) }, enabled = name.isNotBlank()) { Text("Aceptar") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } })
}

/**
 * Botón «Añadir a playlist» de cada canción: despliega las playlists (marcadas las que ya la tienen; al tocar una
 * se añade o se quita) y «Nueva playlist…», que la crea y añade la canción.
 */
@Composable
fun AddToPlaylistButton(uid: String, songId: String) {
    var open by remember { mutableStateOf(false) }
    var naming by remember { mutableStateOf(false) }
    val all = FunPrefs.playlists(uid)
    val inCount = all.count { songId in it.songs }
    Box {
        TextButton(onClick = { open = true }) { Text(if (inCount == 0) "Añadir a playlist" else "Playlists ($inCount)") }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            for (p in all) DropdownMenuItem(
                text = { Text(p.name) },
                leadingIcon = { if (songId in p.songs) Icon(Icons.Filled.Check, "Está en esta playlist") else Box(Modifier.width(24.dp)) },
                onClick = { FunPrefs.toggle(uid, p.id, songId) })   // el menú sigue abierto para marcar varias
            DropdownMenuItem(text = { Text("Nueva playlist…") }, onClick = { open = false; naming = true })
        }
    }
    if (naming) PlaylistNameDialog("Nueva playlist", "", { naming = false }) { name ->
        val p = FunPrefs.create(uid, name); FunPrefs.add(uid, p.id, songId); naming = false
    }
}

// ------------------------------------------------------------------ Playlist del modo diversión
@Composable
fun PlaylistScreen(vm: MainViewModel) {
    val data by vm.store.data.collectAsStateWithLifecycle()
    val user = data.currentUser
    val uid = user?.id
    val st by vm.playlist.state.collectAsStateWithLifecycle()
    val pianoOk by vm.midi.canSend.collectAsStateWithLifecycle()
    val byId = user?.funPieces.orEmpty().associateBy { it.id }
    val all = uid?.let { FunPrefs.playlists(it) }.orEmpty()
    val pl = uid?.let { FunPrefs.current(it) }
    // Las canciones borradas de la biblioteca se saltan
    val ids = pl?.songs.orEmpty().filter { it in byId }
    var restText by remember(pl?.id) { mutableStateOf((pl?.rest ?: FunPrefs.restSeconds).toString()) }
    var confirmClear by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var naming by remember { mutableStateOf<String?>(null) }   // "nueva" o "renombrar"
    var menu by remember { mutableStateOf(false) }
    var sharing by remember { mutableStateOf(false) }
    var sendingTo by remember { mutableStateOf<String?>(null) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val app = androidx.compose.ui.platform.LocalContext.current.applicationContext as com.pianopro.app.PianoProApp

    fun move(i: Int, d: Int) {
        val u = uid ?: return; val p = pl ?: return
        val j = i + d
        if (j !in ids.indices) return
        val l = ids.toMutableList(); val t = l[i]; l[i] = l[j]; l[j] = t
        FunPrefs.setSongs(u, p.id, l)
    }

    PScaffold(vm, "Playlist") {
        Text("Toca las canciones de la lista una detrás de otra tal y como vienen en el MIDI o MusicXML original: sin arreglos, a velocidad normal y con las dos manos.")
        Text(if (pianoOk && vm.output == Output.PIANO) "Sonará por tu piano." else "Sonará por el altavoz de la tablet.",
            style = MaterialTheme.typography.bodySmall, color = Color.Gray)

        // Selector de playlist y botones para crear, renombrar y borrar
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.weight(1f)) {
                OutlinedButton(onClick = { menu = true }, enabled = !st.running && all.isNotEmpty(), modifier = Modifier.fillMaxWidth()) {
                    Text(pl?.name ?: "Sin playlists", modifier = Modifier.weight(1f), maxLines = 1)
                    Icon(Icons.Filled.ArrowDropDown, "Elegir playlist")
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    for (p in all) DropdownMenuItem(
                        text = { Text("${p.name} (${p.songs.count { it in byId }})") },
                        leadingIcon = { if (p.id == pl?.id) Icon(Icons.Filled.Check, null) },
                        onClick = { uid?.let { FunPrefs.select(it, p.id) }; menu = false })
                }
            }
            TextButton(onClick = { naming = "nueva" }, enabled = !st.running && uid != null) { Text("Nueva") }
        }
        if (pl != null) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = { naming = "renombrar" }, enabled = !st.running) { Text("Renombrar") }
            TextButton(onClick = { confirmDelete = true }, enabled = !st.running) { Text("Borrar playlist") }
        }
        if (pl != null) OutlinedButton(onClick = { sharing = true }, enabled = ids.isNotEmpty() && sendingTo == null, modifier = Modifier.fillMaxWidth()) {
            Text(sendingTo?.let { "Enviando a $it…" } ?: "Compartir con un amigo")
        }

        if (pl == null) {
            Text("Aún no tienes ninguna playlist. Crea una con «Nueva» y añade canciones desde la lista del modo diversión con «Añadir a playlist».")
        } else {
            OutlinedTextField(
                value = restText,
                onValueChange = { t ->
                    val clean = t.filter { it.isDigit() }.take(4)
                    restText = clean
                    clean.toIntOrNull()?.let { v -> uid?.let { FunPrefs.setRest(it, pl.id, v) } }
                },
                label = { Text("Descanso entre canciones (segundos)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
            )
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Aleatoria", fontWeight = FontWeight.Medium)
                Text("Toca las canciones en orden al azar", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
            }
            Switch(FunPrefs.shuffle, { FunPrefs.changeShuffle(it) })
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Continua", fontWeight = FontWeight.Medium)
                Text("Al terminar la playlist vuelve a empezar", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
            }
            Switch(FunPrefs.loop, { FunPrefs.changeLoop(it) })
        }
        val vLabel by vm.player.virtuosoLabel.collectAsStateWithLifecycle()
        VirtuosoSwitch(st.running, vLabel)
        VolumeSlider(vm)

        if (st.running) {
            SectionCard(container = Color(0xFFFFF5DC)) {
                Text("Canción ${st.index + 1} de ${st.total}" + if (st.round > 1) " · vuelta ${st.round}" else "", style = MaterialTheme.typography.labelMedium)
                if (st.restLeft != null) {
                    Text("Descanso: ${st.restLeft} s", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = Navy)
                    Text("A continuación: ${st.title}")
                } else {
                    Text("Sonando: ${st.title}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Navy)
                }
                if (st.paused) Text("En pausa", fontWeight = FontWeight.Bold, color = Color(0xFFE65100))
                st.error?.let { Text(it, color = Color(0xFFC62828), style = MaterialTheme.typography.bodySmall) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { vm.playlist.togglePause() }, modifier = Modifier.weight(1f)) { Text(if (st.paused) "Reanudar" else "Pausa") }
                    OutlinedButton(onClick = { vm.playlist.stop() }, modifier = Modifier.weight(1f)) { Text("Detener") }
                    OutlinedButton(onClick = { vm.playlist.next() }, enabled = st.index + 1 < st.total || st.restLeft != null || FunPrefs.loop,
                        modifier = Modifier.weight(1f)) { Text("Siguiente") }
                }
                if (st.restLeft == null) OutlinedButton(onClick = { vm.playlist.restart() }, modifier = Modifier.fillMaxWidth()) {
                    Text("↻ Reiniciar canción (otra interpretación)")
                }
                if (st.restLeft == null && vLabel != null) Text("Interpretación: $vLabel", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
            }
        } else if (pl != null) {
            Button(onClick = { vm.playPlaylist(ids.mapNotNull { id -> byId[id]?.let { PlaylistSong(id, it.title) { vm.loadOriginal("fun-$id") } } }, pl.rest) },
                enabled = ids.isNotEmpty(), modifier = Modifier.fillMaxWidth()) { Text("Reproducir «${pl.name}»") }
        }

        if (pl != null && ids.isEmpty()) Text("Esta playlist está vacía. Añade canciones desde la lista del modo diversión con «Añadir a playlist».")
        for ((i, id) in ids.withIndex()) {
            val p = byId[id] ?: continue
            val playing = st.running && st.songId == id
            SectionCard(container = if (playing) Color(0xFFE3F2FD) else Color.White) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${i + 1}.", fontWeight = FontWeight.Bold, modifier = Modifier.width(32.dp))
                    Column(Modifier.weight(1f)) {
                        Text(p.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        com.pianopro.app.ui.StarLine(vm, vm.piece("fun-${p.id}"), p.format.uppercase())
                    }
                    IconButton(onClick = { move(i, -1) }, enabled = !st.running && i > 0) { Icon(Icons.Filled.KeyboardArrowUp, "Subir") }
                    IconButton(onClick = { move(i, 1) }, enabled = !st.running && i < ids.lastIndex) { Icon(Icons.Filled.KeyboardArrowDown, "Bajar") }
                    IconButton(onClick = { if (uid != null && pl != null) FunPrefs.setSongs(uid, pl.id, ids.filter { x -> x != id }) }, enabled = !st.running) {
                        Icon(Icons.Filled.Delete, "Quitar de la playlist")
                    }
                }
            }
        }
        if (ids.isNotEmpty()) TextButton(onClick = { confirmClear = true }, enabled = !st.running) { Text("Vaciar playlist") }
    }
    if (confirmClear && pl != null) AlertDialog(onDismissRequest = { confirmClear = false },
        title = { Text("¿Vaciar «${pl.name}»?") }, text = { Text("Se quitan todas las canciones de esta playlist (siguen en tu biblioteca del modo diversión).") },
        confirmButton = { TextButton(onClick = { uid?.let { FunPrefs.setSongs(it, pl.id, emptyList()) }; confirmClear = false }) { Text("Vaciar") } },
        dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancelar") } })
    if (confirmDelete && pl != null) AlertDialog(onDismissRequest = { confirmDelete = false },
        title = { Text("¿Borrar la playlist «${pl.name}»?") }, text = { Text("Solo se borra la lista: las canciones siguen en tu biblioteca y en las demás playlists.") },
        confirmButton = { TextButton(onClick = { uid?.let { FunPrefs.delete(it, pl.id) }; confirmDelete = false }) { Text("Borrar") } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancelar") } })
    // Compartir: le llegan a tu amigo todas las canciones (las que ya tenga no se le repiten) y la playlist con este nombre
    if (sharing && pl != null) PickFriendDialog("Compartir «${pl.name}»", { sharing = false }) { f ->
        sharing = false
        val songs = ids.mapNotNull { byId[it] }
        sendingTo = f.name
        scope.launch {
            runCatching {
                app.social.sendPlaylist(f.uid, pl.name, songs.map { Triple(it.title, it.fileName, java.io.File(vm.store.funDir, it.fileName).readBytes()) })
            }.onSuccess { vm.toast = "Playlist «${pl.name}» compartida con ${f.name} (${songs.size} canciones)." }
                .onFailure { vm.toast = "No se pudo compartir: ${it.message}" }
            sendingTo = null
        }
    }
    naming?.let { mode ->
        if (mode == "nueva") PlaylistNameDialog("Nueva playlist", "", { naming = null }) { name -> uid?.let { FunPrefs.create(it, name) }; naming = null }
        else if (pl != null) PlaylistNameDialog("Renombrar playlist", pl.name, { naming = null }) { name -> uid?.let { FunPrefs.rename(it, pl.id, name) }; naming = null }
    }
}
