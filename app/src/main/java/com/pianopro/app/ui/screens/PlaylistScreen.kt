package com.pianopro.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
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

/** Ajustes del modo diversión: orden de la lista, playlist (por usuario) y descanso entre canciones. */
object FunPrefs {
    private var prefs: android.content.SharedPreferences? = null
    /** Orden de la lista: false = fecha de agregado (lo más nuevo primero), true = alfabético. */
    var alphabetical by mutableStateOf(false); private set
    var restSeconds by mutableIntStateOf(5); private set
    /** Reproducción aleatoria: baraja el orden de la playlist (en cada vuelta). */
    var shuffle by mutableStateOf(false); private set
    /** Reproducción continua: al acabar la playlist vuelve a empezar. */
    var loop by mutableStateOf(false); private set
    private val playlists = mutableStateMapOf<String, List<String>>()

    fun init(ctx: android.content.Context) {
        if (prefs != null) return
        prefs = ctx.getSharedPreferences("ajustes", android.content.Context.MODE_PRIVATE)
        alphabetical = prefs!!.getString("diversion_orden", "fecha") == "alfabetico"
        restSeconds = prefs!!.getInt("playlist_descanso", 5)
        shuffle = prefs!!.getBoolean("lista_aleatoria", false)
        loop = prefs!!.getBoolean("lista_continua", false)
        for ((k, v) in prefs!!.all) if (k.startsWith("playlist_") && k != "playlist_descanso" && v is String)
            playlists[k.removePrefix("playlist_")] = v.split(',').filter { it.isNotBlank() }
    }

    fun chooseAlphabetical(v: Boolean) { alphabetical = v; prefs?.edit()?.putString("diversion_orden", if (v) "alfabetico" else "fecha")?.apply() }
    fun changeShuffle(v: Boolean) { shuffle = v; prefs?.edit()?.putBoolean("lista_aleatoria", v)?.apply() }
    fun changeLoop(v: Boolean) { loop = v; prefs?.edit()?.putBoolean("lista_continua", v)?.apply() }
    fun setRest(s: Int) { restSeconds = s.coerceIn(0, 3600); prefs?.edit()?.putInt("playlist_descanso", restSeconds)?.apply() }

    /** Ids (de FunPiece) de la playlist del usuario, en orden. */
    fun playlist(userId: String): List<String> = playlists[userId].orEmpty()
    fun setPlaylist(userId: String, ids: List<String>) {
        playlists[userId] = ids
        prefs?.edit()?.putString("playlist_$userId", ids.joinToString(","))?.apply()
    }
    fun toggle(userId: String, id: String) {
        val l = playlist(userId)
        setPlaylist(userId, if (id in l) l.filter { it != id } else l + id)
    }
}

// ------------------------------------------------------------------ Playlist del modo diversión
@Composable
fun PlaylistScreen(vm: MainViewModel) {
    val data by vm.store.data.collectAsStateWithLifecycle()
    val user = data.currentUser
    val st by vm.playlist.state.collectAsStateWithLifecycle()
    val pianoOk by vm.midi.canSend.collectAsStateWithLifecycle()
    val byId = user?.funPieces.orEmpty().associateBy { it.id }
    // Las canciones borradas de la biblioteca se saltan
    val ids = user?.let { FunPrefs.playlist(it.id) }.orEmpty().filter { it in byId }
    var restText by remember { mutableStateOf(FunPrefs.restSeconds.toString()) }
    var confirmClear by remember { mutableStateOf(false) }

    fun move(i: Int, d: Int) {
        val u = user ?: return
        val j = i + d
        if (j !in ids.indices) return
        val l = ids.toMutableList(); val t = l[i]; l[i] = l[j]; l[j] = t
        FunPrefs.setPlaylist(u.id, l)
    }

    PScaffold(vm, "Playlist") {
        Text("Toca las canciones de la lista una detrás de otra tal y como vienen en el MIDI o MusicXML original: sin arreglos, a velocidad normal y con las dos manos.")
        Text(if (pianoOk && vm.output == Output.PIANO) "Sonará por tu piano." else "Sonará por el altavoz de la tablet.",
            style = MaterialTheme.typography.bodySmall, color = Color.Gray)
        OutlinedTextField(
            value = restText,
            onValueChange = { t ->
                val clean = t.filter { it.isDigit() }.take(4)
                restText = clean
                clean.toIntOrNull()?.let { FunPrefs.setRest(it) }
            },
            label = { Text("Descanso entre canciones (segundos)") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth(),
        )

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
        VirtuosoSwitch(st.running)

        if (st.running) {
            SectionCard(container = Color(0xFFFFF5DC)) {
                Text("Canción ${st.index + 1} de ${st.total}" + if (st.round > 1) " · vuelta ${st.round}" else "", style = MaterialTheme.typography.labelMedium)
                if (st.restLeft != null) {
                    Text("Descanso: ${st.restLeft} s", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = Navy)
                    Text("A continuación: ${st.title}")
                } else {
                    Text("Sonando: ${st.title}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Navy)
                }
                st.error?.let { Text(it, color = Color(0xFFC62828), style = MaterialTheme.typography.bodySmall) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { vm.playlist.stop() }, modifier = Modifier.weight(1f)) { Text("Detener") }
                    OutlinedButton(onClick = { vm.playlist.next() }, enabled = st.index + 1 < st.total || st.restLeft != null || FunPrefs.loop,
                        modifier = Modifier.weight(1f)) { Text("Siguiente") }
                }
            }
        } else {
            Button(onClick = { vm.playPlaylist(ids.mapNotNull { id -> byId[id]?.let { PlaylistSong(id, it.title) { vm.loadOriginal("fun-$id") } } }) },
                enabled = ids.isNotEmpty(), modifier = Modifier.fillMaxWidth()) { Text("Reproducir playlist") }
        }

        if (ids.isEmpty()) Text("La playlist está vacía. Añade canciones desde la lista del modo diversión con «Añadir a playlist».")
        for ((i, id) in ids.withIndex()) {
            val p = byId[id] ?: continue
            val playing = st.running && st.songId == id
            SectionCard(container = if (playing) Color(0xFFE3F2FD) else Color.White) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${i + 1}.", fontWeight = FontWeight.Bold, modifier = Modifier.width(32.dp))
                    Column(Modifier.weight(1f)) {
                        Text(p.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(p.format.uppercase(), style = MaterialTheme.typography.bodySmall)
                    }
                    IconButton(onClick = { move(i, -1) }, enabled = !st.running && i > 0) { Icon(Icons.Filled.KeyboardArrowUp, "Subir") }
                    IconButton(onClick = { move(i, 1) }, enabled = !st.running && i < ids.lastIndex) { Icon(Icons.Filled.KeyboardArrowDown, "Bajar") }
                    IconButton(onClick = { user?.let { FunPrefs.setPlaylist(it.id, ids.filter { x -> x != id }) } }, enabled = !st.running) {
                        Icon(Icons.Filled.Delete, "Quitar de la playlist")
                    }
                }
            }
        }
        if (ids.isNotEmpty()) TextButton(onClick = { confirmClear = true }, enabled = !st.running) { Text("Vaciar playlist") }
    }
    if (confirmClear) AlertDialog(onDismissRequest = { confirmClear = false },
        title = { Text("¿Vaciar la playlist?") }, text = { Text("Se quitan todas las canciones de la playlist (siguen en tu biblioteca del modo diversión).") },
        confirmButton = { TextButton(onClick = { user?.let { FunPrefs.setPlaylist(it.id, emptyList()) }; confirmClear = false }) { Text("Vaciar") } },
        dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancelar") } })
}
