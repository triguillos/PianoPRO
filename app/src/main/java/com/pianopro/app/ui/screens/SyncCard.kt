package com.pianopro.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.pianopro.app.PianoProApp
import com.pianopro.app.data.CloudSync
import com.pianopro.app.ui.Label
import com.pianopro.app.ui.MainViewModel
import com.pianopro.app.ui.SectionCard
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

/** «El mismo progreso en todos tus dispositivos»: activarlo, ver con quién se comparte, quitarlo y deshacerlo (ver [CloudSync]). */
@Composable
fun SyncCard(vm: MainViewModel) {
    val app = LocalContext.current.applicationContext as PianoProApp
    val data by app.store.data.collectAsStateWithLifecycle()
    val on = remember(CloudSync.version) { CloudSync.on(app) }
    val before = remember(CloudSync.version) { CloudSync.beforeAt(app) }
    var ask by remember { mutableStateOf<Ask?>(null) }
    val fmt = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT) }
    val busy = CloudSync.busy
    LaunchedEffect(on) { if (on) CloudSync.request(app) else CloudSync.look(app) }

    fun say(r: CloudSync.Result) {
        vm.toast = when (r) {
            CloudSync.Result.OK -> "Todo al día."
            CloudSync.Result.WAITING -> "Lo de tus otros dispositivos aparecerá al volver a Inicio."
            else -> "No hay conexión con la nube. Se juntará solo cuando vuelva internet."
        }
    }
    // Sigue aunque se salga de Configuración
    fun act(f: suspend () -> Unit) { vm.viewModelScope.launch { runCatching { f() }.onFailure { vm.toast = "No se ha podido: ${it.message ?: "comprueba que hay internet"}" } } }

    SectionCard {
        Label("El mismo progreso en todos tus dispositivos")
        if (!on) {
            Text("Lo que hagas en este dispositivo aparecerá en los demás, y al revés: evaluaciones, tramos, tiempo de estudio, dedos, listas, canciones y grabaciones. " +
                "Actívalo en cada tablet o móvil que uses con esta cuenta. Los ajustes de sonido y pantalla siguen siendo de cada uno.", style = MaterialTheme.typography.bodySmall)
            if (CloudSync.others.isNotEmpty()) Text("Ya está activado en: ${CloudSync.others.joinToString(", ") { it.name }}.", style = MaterialTheme.typography.bodyMedium)
            Button(enabled = !busy, onClick = { ask = Ask.On }, modifier = Modifier.fillMaxWidth()) { Text(if (busy) "Juntando…" else "Activar en este dispositivo") }
        } else {
            Text(when {
                busy -> "Juntando…"
                CloudSync.last == CloudSync.Result.WAITING -> "Hay cosas nuevas de otro dispositivo: aparecerán al volver a Inicio."
                CloudSync.last == CloudSync.Result.OFFLINE -> "Sin conexión con la nube. Se juntará solo cuando vuelva internet."
                CloudSync.lastAt > 0 -> "Al día. Última vez: ${fmt.format(Date(CloudSync.lastAt))}"
                else -> "Activado."
            }, style = MaterialTheme.typography.bodyMedium)
            if (CloudSync.others.isEmpty()) Text("Falta activarlo en tus otros dispositivos: en cada uno, con esta misma cuenta, en Configuración.", style = MaterialTheme.typography.bodySmall)
            for (o in CloudSync.others) Text("${o.name} · ${fmt.format(Date(o.atMs))}" + if (o.newer) " · Actualiza PianoPRO en este dispositivo para recibir lo suyo." else "", style = MaterialTheme.typography.bodySmall)
            // Usuarios que están en otro dispositivo y aquí no
            val here = data.users.map { it.id }.toSet()
            val away = CloudSync.others.flatMap { o -> o.users.map { (id, name) -> Triple(id, name, o.name) } }.filter { it.first !in here }.distinctBy { it.first }
            for ((id, name, device) in away) Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("«$name» está en $device y aquí no.", fontWeight = FontWeight.SemiBold)
                for (u in data.users) if (CloudSync.others.none { u.id in it.users }) OutlinedButton(enabled = !busy, onClick = { ask = Ask.Same(u.id, u.name, id, name) }, modifier = Modifier.fillMaxWidth()) { Text("Es el mismo que «${u.name}» de aquí") }
                OutlinedButton(enabled = !busy, onClick = { act { say(CloudSync.bring(app, id, name)) } }, modifier = Modifier.fillMaxWidth()) { Text("Añadirlo a este dispositivo") }
            }
            Button(enabled = !busy, onClick = { act { say(CloudSync.now(app)) } }, modifier = Modifier.fillMaxWidth()) { Text("Ponerse al día ahora") }
            TextButton(enabled = !busy, onClick = { ask = Ask.Off }) { Text("Dejar de compartir en este dispositivo") }
            if (before != null) TextButton(enabled = !busy, onClick = { ask = Ask.Undo }) { Text("Volver a como estaba antes de activarlo") }
        }
    }

    ask?.let { a ->
        val title: String; val text: String; val button: String; val go: () -> Unit
        when (a) {
            Ask.On -> {
                title = "¿Activarlo en este dispositivo?"; button = "Activar"
                text = "El progreso de este dispositivo se juntará con el de los demás que lo tengan activado con tu cuenta. El historial y el tiempo de estudio se suman; en lo que sea distinto, vale lo del dispositivo en el que estudiaste más tarde. " +
                    "A partir de ahora, lo que borres en uno se borra en todos.\n\nAntes se guarda cómo está todo aquí, por si quieres volver atrás."
                go = { act { say(CloudSync.enable(app)) } }
            }
            Ask.Off -> {
                title = "¿Dejar de compartir?"; button = "Dejar de compartir"
                text = "Este dispositivo se queda con lo que tiene ahora, y lo que hagas en él ya no aparecerá en los demás. Los demás no cambian."
                go = { act { CloudSync.disable(app); vm.toast = "Este dispositivo ya no comparte su progreso." } }
            }
            Ask.Undo -> {
                title = "¿Volver a como estaba?"; button = "Volver atrás"
                text = "Los usuarios de este dispositivo vuelven a como estaban el ${before?.let { fmt.format(Date(it)) }}, y deja de compartir. Lo que se ha hecho aquí desde entonces se pierde en este dispositivo. " +
                    "Los demás no cambian y conservan todo lo que ya habían recibido. Las grabaciones y canciones borradas desde entonces no vuelven."
                go = { act { CloudSync.undo(app); vm.toast = "Este dispositivo está como antes de activarlo." } }
            }
            is Ask.Same -> {
                title = "¿Son la misma persona?"; button = "Sí, juntarlos"
                text = "El progreso de «${a.localName}», de este dispositivo, y el de «${a.name}», del otro, quedarán juntos en un solo usuario en los dos. Hazlo solo si son la misma persona."
                go = { act { say(CloudSync.same(app, a.local, a.id)) } }
            }
        }
        AlertDialog(onDismissRequest = { ask = null }, title = { Text(title) }, text = { Text(text, Modifier.verticalScroll(rememberScrollState())) },
            confirmButton = { TextButton(onClick = { ask = null; go() }) { Text(button) } },
            dismissButton = { TextButton(onClick = { ask = null }) { Text("Cancelar") } })
    }
}

private sealed interface Ask {
    data object On : Ask
    data object Off : Ask
    data object Undo : Ask
    data class Same(val local: String, val localName: String, val id: String, val name: String) : Ask
}
