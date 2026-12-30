package com.pianopro.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pianopro.app.ui.GradeBadge
import com.pianopro.app.ui.Label
import com.pianopro.app.ui.LastActivity
import com.pianopro.app.ui.MainViewModel
import com.pianopro.app.ui.PScaffold
import com.pianopro.app.ui.Screen
import com.pianopro.app.ui.SectionCard
import com.pianopro.core.compose.Skill
import com.pianopro.core.progress.Studies

private val Soft = Color(0xFF5A6270)

private fun focusOf(id: String): String? = runCatching { Skill.valueOf(id.split('~')[1]).focus }.getOrNull()

/** Los estudios a medida que se han abierto: siguen aquí, superados o no, hasta que el alumno los quita. */
@Composable
fun StudiesScreen(vm: MainViewModel) {
    val user = vm.store.data.collectAsStateWithLifecycle().value.currentUser ?: return
    val list = remember(user.studies, user.history, user.practice) { Studies.list(user) }
    val now = vm.currentStudy()
    var removing by remember { mutableStateOf<String?>(null) }
    PScaffold(vm, "Mis estudios a medida") {
        Text("Cada día que te toca uno nuevo, la app escribe ocho compases para algo de lo que más te cuesta. Aquí están los que has abierto, para repetirlos o mandarlos a un alumno.",
            style = MaterialTheme.typography.bodyMedium)
        if (list.isEmpty()) Text("Todavía no has abierto ninguno. Salen en la sesión de hoy, en «Además, para hoy».")
        for (e in list) {
            val piece = remember(e.id) { vm.piece(e.id) } ?: continue
            SectionCard(onClick = { vm.go(Screen.PieceS(e.id, MainViewModel.FUN_ITEM)) }) {
                if (e.id == now && !e.passed) Label("En tu sesión")
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(piece.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        focusOf(e.id)?.let { Text("Para $it.", style = MaterialTheme.typography.bodyMedium) }
                        Text("${LastActivity.whenLabel(e.at).replaceFirstChar { it.uppercase() }} · " + when { e.passed -> "superado"; vm.studyStarted(e.id) -> "empezado"; else -> "sin empezar" },
                            style = MaterialTheme.typography.bodySmall, color = Soft)
                    }
                    if (e.best != null) GradeBadge(e.best)
                    TextButton(onClick = { removing = e.id }) { Text("Quitar") }
                }
            }
        }
    }
    removing?.let { id ->
        AlertDialog(onDismissRequest = { removing = null }, title = { Text("¿Quitar este estudio de la lista?") },
            text = { Text("Tus evaluaciones siguen en el historial, y si se lo mandaste a un alumno, lo conserva." + if (id == now) " Es el de tu sesión: te propondrá otro." else "") },
            confirmButton = { TextButton(onClick = { vm.deleteStudy(id); removing = null }) { Text("Quitar") } },
            dismissButton = { TextButton(onClick = { removing = null }) { Text("Cancelar") } })
    }
}

/** Entrada a la lista, si hay alguno. */
@Composable
internal fun StudiesLink(vm: MainViewModel) {
    val user = vm.store.data.collectAsStateWithLifecycle().value.currentUser ?: return
    val n = remember(user.studies, user.history, user.practice) { Studies.list(user).size }
    if (n > 0) OutlinedButton(onClick = { vm.go(Screen.StudiesS) }, modifier = Modifier.fillMaxWidth()) { Text("Mis estudios a medida ($n)") }
}

/** En la ficha de un estudio: hasta cuándo sigue en la sesión, y cambiarlo por otro. */
@Composable
internal fun StudyCard(vm: MainViewModel, pieceId: String) {
    if (!Studies.isStudy(pieceId)) return
    val user = vm.store.data.collectAsStateWithLifecycle().value.currentUser ?: return
    val passed = user.history.any { it.pieceId == pieceId && it.superado }
    val inSession = !passed && vm.currentStudy() == pieceId
    SectionCard {
        focusOf(pieceId)?.let { Text("Ocho compases escritos por PianoPRO para $it.") }
        if (inSession) Text(if (vm.studyStarted(pieceId)) "Sigue en tu sesión hasta que lo superes en la evaluación."
            else "Si hoy lo ensayas o lo evalúas, seguirá en tu sesión hasta que lo superes. Si no, mañana te propongo otro y este queda en tu lista.",
            style = MaterialTheme.typography.bodySmall, color = Soft)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (inSession) TextButton(onClick = { vm.changeStudy(pieceId) }) { Text("Cambiar por otro") }
            TextButton(onClick = { vm.go(Screen.StudiesS) }) { Text("Mis estudios a medida") }
        }
    }
}
