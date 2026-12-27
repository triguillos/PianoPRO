package com.pianopro.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.pianopro.app.data.FingerLog
import com.pianopro.app.ui.MainViewModel
import com.pianopro.app.ui.PScaffold
import com.pianopro.app.ui.SectionCard
import com.pianopro.app.ui.UiPrefs
import com.pianopro.core.fingering.FingerChange
import com.pianopro.core.fingering.FingerLogData
import com.pianopro.core.fingering.what
import com.pianopro.core.fingering.where

private fun line(c: FingerChange) = c.where.replaceFirstChar(Char::uppercase) + ": " + c.what

/** Cuadro para escribir por qué se han cambiado unos dedos: un motivo vale para todas las notas marcadas. */
@Composable
fun FingerReasonDialog() {
    val list = FingerLog.asking ?: return
    // Se conservan al girar la tablet
    var checked by rememberSaveable(list) { mutableStateOf(list.map { it.id }.toSet()) }
    // Al corregir un motivo ya escrito, sale el que tenía
    var text by rememberSaveable(list) { mutableStateOf(list.first().reason.orEmpty()) }
    val close = { FingerLog.closeAsking(forget = !UiPrefs.editFingers) }
    val severalPieces = list.any { it.piece != list.first().piece }
    AlertDialog(
        onDismissRequest = close,
        // El cuadro ocupa solo lo que deja libre el teclado: se encoge la lista y los botones quedan siempre a la vista
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
        modifier = Modifier.safeDrawingPadding().padding(16.dp).widthIn(max = 560.dp),
        title = { Text(if (list.size == 1) "¿Por qué has cambiado este dedo?" else "¿Por qué has cambiado estos dedos?") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), label = { Text("Motivo") }, placeholder = { Text("Por ejemplo: llego más cómodo con el 2") }, maxLines = 4)
                if (list.size > 1) Text("Vale para todas las notas marcadas. Si alguna es por otro motivo, desmárcala: te preguntaré por ella después.", style = MaterialTheme.typography.bodySmall)
                Column {
                    for (c in list) {
                        val toggle = { checked = if (c.id in checked) checked - c.id else checked + c.id }
                        Row(Modifier.fillMaxWidth().then(if (list.size > 1) Modifier.clickable(onClick = toggle) else Modifier), verticalAlignment = Alignment.CenterVertically) {
                            if (list.size > 1) Checkbox(checked = c.id in checked, onCheckedChange = { toggle() })
                            Text((if (severalPieces) c.piece + " · " else "") + line(c), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = text.isNotBlank() && checked.isNotEmpty(), onClick = {
                FingerLog.explain(checked, text)
                val rest = list.filter { it.id !in checked }
                if (rest.isEmpty()) close() else FingerLog.ask(rest)
            }) { Text("Guardar motivo") }
        },
        dismissButton = { TextButton(onClick = close) { Text("Ahora no") } },
    )
}

/** Registro de digitación: los dedos cambiados a mano en cada obra y por qué. */
@Composable
fun FingerLogScreen(vm: MainViewModel) {
    val ctx = LocalContext.current
    val data = FingerLog.data
    var askClear by remember { mutableStateOf(false) }
    PScaffold(vm, "Registro de digitación") {
        Text("Cada dedo que cambias, con «Corregir dedos» o dejando pulsado un compás, se apunta aquí, con el motivo si lo escribes. No se borra al actualizar la app.", style = MaterialTheme.typography.bodyMedium)
        if (data.changes.isEmpty()) { Text("Todavía no hay ningún cambio apuntado.", color = Color.Gray); return@PScaffold }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { FingerLog.share(ctx) }) { Text("Compartir") }
            OutlinedButton(onClick = { askClear = true }) { Text("Borrar registro") }
        }
        // Primero, la obra con el cambio más reciente
        for ((piece, changes) in data.changes.groupBy { it.piece }.entries.sortedByDescending { e -> e.value.maxOf { it.at } }) SectionCard {
            Text(piece, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            FingerLogData(changes = changes).groups().forEachIndexed { i, (reason, list) ->
                if (i > 0) HorizontalDivider(Modifier.padding(vertical = 4.dp))
                for (c in list) Text(line(c), style = MaterialTheme.typography.bodyMedium)
                Text(FingerLog.date(list.last().at), style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(if (reason == null) "Sin motivo" else "Motivo: $reason", modifier = Modifier.weight(1f), fontWeight = FontWeight.Medium, color = if (reason == null) Color.Gray else Color.Unspecified)
                    TextButton(onClick = { FingerLog.ask(list) }) { Text(if (reason == null) "Escribir motivo" else "Cambiar") }
                }
            }
        }
    }
    if (askClear) AlertDialog(
        onDismissRequest = { askClear = false },
        title = { Text("Borrar registro") },
        text = { Text("¿Borrar todo lo apuntado? Tus dedos corregidos se quedan como están en las partituras.") },
        confirmButton = { TextButton(onClick = { askClear = false; FingerLog.clear() }) { Text("Borrar") } },
        dismissButton = { TextButton(onClick = { askClear = false }) { Text("Cancelar") } },
    )
}
