package com.pianopro.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pianopro.app.PianoProApp
import com.pianopro.app.data.CloudBackup
import com.pianopro.app.ui.DeviceLock
import com.pianopro.app.ui.Label
import com.pianopro.app.ui.MainViewModel
import com.pianopro.app.ui.SectionCard
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

/**
 * «Copia en la nube»: entrar con la cuenta de Google, guardar ahora, copia automática al salir de la app
 * y recuperar una copia (de esta tablet o de otra con la misma cuenta).
 * [welcome] = en la pantalla de bienvenida de una instalación nueva (solo se ofrece recuperar).
 */
@Composable
fun CloudCard(vm: MainViewModel, welcome: Boolean = false) {
    val ctx = LocalContext.current
    val app = ctx.applicationContext as PianoProApp
    val me by app.social.me.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf<String?>(null) }
    var copies by remember { mutableStateOf<List<CloudBackup.Copy>?>(null) }
    var auto by remember { mutableStateOf(CloudBackup.auto(ctx)) }
    var last by remember { mutableLongStateOf(CloudBackup.lastAt(ctx)) }
    var confirm by remember { mutableStateOf<CloudBackup.Copy?>(null) }
    var deleting by remember { mutableStateOf<CloudBackup.Copy?>(null) }
    val fmt = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT) }

    fun refresh() = scope.launch { copies = runCatching { CloudBackup.list(ctx) }.getOrElse { vm.toast = "No se pudo leer la nube: ${it.message}"; emptyList() }; last = CloudBackup.lastAt(ctx) }
    LaunchedEffect(me?.uid) { if (me != null) refresh() else copies = null }

    SectionCard {
        Label(if (welcome) "¿Ya usabas PianoPRO en otra tablet?" else "Copia en la nube")
        val user = me
        if (user == null) {
            Text(if (welcome) "Entra con tu cuenta de Google para recuperar todos los usuarios, su progreso, las canciones del modo diversión y las playlists que guardaste en la nube."
                else "Entra con tu cuenta de Google y se guardarán en la nube todos los usuarios de esta tablet con su progreso, las canciones del modo diversión (MIDI y MusicXML), las playlists, las grabaciones de las evaluaciones y los ajustes. Al instalar PianoPRO en otra tablet con la misma cuenta, lo recuperas todo. Es la misma cuenta que la de Amigos.",
                style = MaterialTheme.typography.bodySmall)
            Button(enabled = busy == null, onClick = {
                busy = "Entrando…"
                scope.launch {
                    runCatching { app.social.signIn(ctx) }.onFailure { vm.toast = "No se pudo entrar: ${it.message ?: it.javaClass.simpleName}" }
                    busy = null
                }
            }, modifier = Modifier.fillMaxWidth()) { Text(busy ?: "Entrar con Google") }
            return@SectionCard
        }
        Text("Cuenta: ${user.email}", style = MaterialTheme.typography.bodySmall)
        if (!welcome) {
            Text(if (last > 0) "Última copia de esta tablet: ${fmt.format(Date(last))}" else "Esta tablet aún no tiene copia en la nube.", style = MaterialTheme.typography.bodyMedium)
            Button(enabled = busy == null, onClick = {
                busy = "Guardando…"
                scope.launch {
                    runCatching { CloudBackup.backup(ctx, force = true) }
                        .onSuccess { vm.toast = it; last = CloudBackup.lastAt(ctx); refresh() }
                        .onFailure { vm.toast = "No se pudo guardar la copia: ${it.message}" }
                    busy = null
                }
            }, modifier = Modifier.fillMaxWidth()) { Text(busy ?: "Guardar copia ahora") }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Copia automática al salir de la app (con internet)", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                Switch(checked = auto, onCheckedChange = { auto = it; CloudBackup.setAuto(ctx, it) })
            }
        }
        val list = copies
        when {
            list == null -> Text("Buscando copias…", style = MaterialTheme.typography.bodySmall)
            list.isEmpty() -> Text(if (welcome) "No hay ninguna copia guardada con esta cuenta." else "Todavía no hay copias con esta cuenta.", style = MaterialTheme.typography.bodySmall)
            else -> {
                Text("Copias guardadas con esta cuenta:", fontWeight = FontWeight.Bold)
                for (c in list) Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text((if (c.mine) "Esta tablet · " else "") + c.name + " · " + fmt.format(Date(c.atMs)), fontWeight = FontWeight.SemiBold)
                    Text("Usuarios: ${c.users.joinToString(", ").ifEmpty { "ninguno" }} · ${c.songs} canciones · ${mb(c.bytes)}", style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(enabled = busy == null, onClick = { confirm = c }) { Text("Recuperar") }
                        if (!welcome) TextButton(enabled = busy == null, onClick = { deleting = c }) { Text("Borrar") }
                    }
                }
            }
        }
        if (!welcome) TextButton(onClick = { app.social.signOut(); copies = null }) { Text("Salir de la cuenta") }
    }

    if (!welcome && me != null) SyncCard(vm)

    confirm?.let { c ->
        AlertDialog(onDismissRequest = { confirm = null }, title = { Text("¿Recuperar esta copia?") },
            text = { Text("Se añadirán a esta tablet los usuarios de la copia (${c.users.joinToString(", ")}) con su progreso, sus canciones y playlists. " +
                (if (welcome) "Los ajustes serán los de la copia. " else "Si un usuario ya está aquí, se junta todo lo suyo: no se borra nada y, en lo que sea distinto, vale lo más reciente. Los ajustes de esta tablet no cambian. ") +
                "La app se reiniciará al terminar.") },
            confirmButton = { TextButton(onClick = {
                confirm = null; busy = "Recuperando…"
                scope.launch {
                    runCatching { CloudBackup.restore(ctx, c.device) }
                        .onSuccess { msg -> vm.toast = msg; kotlinx.coroutines.delay(1200); CloudBackup.restartApp(ctx) }
                        .onFailure { vm.toast = "No se pudo recuperar: ${it.message}"; busy = null }
                }
            }) { Text("Recuperar") } },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("Cancelar") } })
    }
    deleting?.let { c ->
        DeleteCopyDialog(c, onlyOne = copies?.size == 1, auto = auto, date = fmt.format(Date(c.atMs)), onDismiss = { deleting = null }) {
            deleting = null; busy = "Borrando…"
            scope.launch {
                // Con bloqueo de pantalla se pide aquí; sin él, el aviso ya ha hecho escribir la palabra
                if (DeviceLock.available(ctx) && !DeviceLock.confirm(ctx, "Borrar la copia de la nube", "Confirma que quieres borrar la copia de «${c.name}»")) {
                    vm.toast = "No se ha borrado nada."
                } else {
                    runCatching { CloudBackup.delete(ctx, c.device) }
                        .onSuccess { vm.toast = "Copia de «${c.name}» borrada." }
                        .onFailure { vm.toast = "No se pudo borrar la copia. Comprueba que hay internet y vuelve a intentarlo." }
                    refresh()
                }
                busy = null
            }
        }
    }
}

/** Palabra que hay que escribir para borrar la copia en una tablet sin PIN ni huella. */
private const val DELETE_WORD = "BORRAR"

/** Qué se pierde al borrar una copia de la nube. Al aceptar, [onAccept] pide el bloqueo de la tablet si lo tiene. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DeleteCopyDialog(c: CloudBackup.Copy, onlyOne: Boolean, auto: Boolean, date: String, onDismiss: () -> Unit, onAccept: () -> Unit) {
    val ctx = LocalContext.current
    val locked = remember { DeviceLock.available(ctx) }
    var word by remember { mutableStateOf("") }
    // En un móvil en horizontal, con el teclado abierto solo cabe el campo: lo demás vuelve al cerrarlo
    val short = LocalConfiguration.current.screenHeightDp < 480
    var onlyField by remember { mutableStateOf(false) }
    // Con el teclado abierto (para escribir la palabra) el aviso se encoge y sus botones quedan por encima
    AlertDialog(onDismissRequest = onDismiss, modifier = Modifier.imePadding(), properties = DialogProperties(decorFitsSystemWindows = false),
        title = if (onlyField) null else { { Text("¿Borrar la copia de «${c.name}»?") } },
        text = {
            val typing = short && WindowInsets.isImeVisible
            LaunchedEffect(typing) { onlyField = typing }
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!onlyField) {
                    Text("Es la copia del $date, con el progreso, las canciones, las playlists, las grabaciones y los ajustes de: ${c.users.joinToString(", ").ifEmpty { "ningún usuario" }}.")
                    Text("Se borra para siempre y no se puede deshacer." + if (onlyOne) " Es la única copia que hay en esta cuenta." else "", fontWeight = FontWeight.Bold)
                    Text(if (c.mine) "Si después pierdes esta tablet, se estropea o desinstalas la app, no podrás recuperar lo que había en la copia."
                        else "Si ya no tienes ese aparato, o has desinstalado la app en él, no podrás recuperar lo que había en la copia.")
                    Text("Lo que hay ahora en tus aparatos no se borra. " + when {
                        !c.mine -> "Si ese aparato sigue usando PianoPRO con la copia automática activada, guardará una copia nueva."
                        auto -> "Como tienes activada la copia automática, al salir de la app se guardará una copia nueva."
                        else -> "La copia automática está apagada: no habrá otra hasta que pulses «Guardar copia ahora»."
                    })
                }
                if (locked) Text("Si sigues, te pediremos la huella o el PIN de este aparato.")
                else {
                    if (!onlyField) Text("Este aparato no tiene PIN ni huella. Para confirmarlo, escribe $DELETE_WORD:")
                    OutlinedTextField(word, { word = it }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            }
        },
        confirmButton = {
            if (!onlyField) TextButton(enabled = locked || word.trim().equals(DELETE_WORD, ignoreCase = true), onClick = onAccept,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) { Text("Borrar la copia") }
        },
        dismissButton = { if (!onlyField) Button(onClick = onDismiss) { Text("Conservarla") } })
}

private fun mb(b: Long) = if (b < 1024 * 1024) "${maxOf(1, b / 1024)} KB" else String.format("%.1f MB", b / 1048576.0)
