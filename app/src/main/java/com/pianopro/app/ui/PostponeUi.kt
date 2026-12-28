package com.pianopro.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pianopro.app.PianoProApp
import com.pianopro.core.curriculum.ItemKind
import com.pianopro.core.curriculum.LessonNav
import com.pianopro.core.curriculum.UnitCourses
import com.pianopro.core.progress.Lessons
import com.pianopro.core.progress.Postponed
import com.pianopro.core.progress.PostponeReason
import com.pianopro.core.progress.Postponing

internal val Waiting = Color(0xFFB45309)
private val Soft = Color(0xFF5A6270)

/** Marca de un ejercicio aplazado en las listas de una lección. */
@Composable
fun WaitingBadge() = Text("Pendiente", color = Waiting, fontWeight = FontWeight.Bold)

/** Debajo del nombre, en las listas: por qué se aplazó. */
@Composable
fun WaitingLine(p: Postponed) = Text("Aplazado: ${p.label.replaceFirstChar { it.lowercase() }}", style = MaterialTheme.typography.bodySmall, color = Waiting)

/**
 * «No puedo seguir con este ejercicio»: sale en los ejercicios obligatorios de una lección mientras no se superan. Si ya está aplazado,
 * lo dice y deja cambiar el motivo. [pieceId] = null si aún no se ha elegido pieza.
 */
@Composable
fun PostponeButton(vm: MainViewModel, itemId: String, pieceId: String?) {
    if (itemId == MainViewModel.FUN_ITEM) return
    val user = vm.store.data.collectAsStateWithLifecycle().value.currentUser ?: return
    val rules = remember(user.id, user.history.size, user.postponed, itemId) { Postponing(user).takeIf { it.applies(itemId) } } ?: return
    val waiting = remember(rules) { rules.pending.firstOrNull { it.itemId == itemId } }
    var open by rememberSaveable(itemId) { mutableStateOf(false) }
    if (waiting != null) SectionCard(container = Color(0xFFFFF3E0)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Pendiente", fontWeight = FontWeight.Bold, color = Waiting)
                Text("Lo aplazaste: ${waiting.label.replaceFirstChar { it.lowercase() }}." + if (waiting.comment.isEmpty()) "" else " «${waiting.comment}»")
                Text(if (waiting.blocksLesson) "Puedes seguir con lo demás de ${lessonOf(itemId)}, pero para pasar a lo siguiente tienes que superarlo."
                    else "Puedes seguir adelante. Volverá a salirte en unos días.", style = MaterialTheme.typography.bodySmall, color = Soft)
            }
            TextButton(onClick = { open = true }) { Text("Cambiar el motivo") }
        }
    } else TextButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) { Text("No puedo seguir con este ejercicio") }
    if (open) PostponeDialog(vm, itemId, pieceId, rules, waiting) { open = false }
}

/** «la unidad 1.3», «el trimestre 2». */
private fun lessonOf(itemId: String): String = LessonNav.stepOfItem(itemId)?.let { "${Lessons.article(it)} ${Lessons.label(it)}" } ?: "la lección"

@Composable
private fun PostponeDialog(vm: MainViewModel, itemId: String, pieceId: String?, rules: Postponing, waiting: Postponed?, onClose: () -> Unit) {
    val item = vm.item(itemId) ?: return
    val step = remember(itemId) { LessonNav.stepOfItem(itemId) } ?: return
    val unit = remember(step.id) { UnitCourses.unit(step.id) }
    val app = LocalContext.current.applicationContext as PianoProApp
    val teachers = app.classroom.teachers.collectAsStateWithLifecycle().value.filter { it.active }
    val shared = app.classroom.shared.collectAsStateWithLifecycle().value
    val told = teachers.takeIf { it.isNotEmpty() && shared == vm.store.currentUser?.id }?.joinToString(" y ") { it.name }
    var why by rememberSaveable { mutableStateOf<PostponeReason?>(null) }
    var comment by rememberSaveable { mutableStateOf("") }
    var read by rememberSaveable { mutableStateOf(false) }
    var theory by remember { mutableStateOf(false) }
    val hard = remember(rules, itemId) { rules.cannotPostponeHard(itemId) }
    // El oído y la primera vista no se ensayan
    val rehearse = pieceId != null && item.kind != ItemKind.OIDO && item.kind != ItemKind.PRIMERA_VISTA
    val same = waiting != null && why?.key == waiting.reason && why != PostponeReason.FALLA
    val ready = !same && when (why) {
        null -> false
        PostponeReason.EXPLICACION -> read || unit == null
        PostponeReason.FALLA -> comment.isNotBlank()
        PostponeReason.NO_SALE -> hard == null
    }
    // Se encoge con el teclado: así el botón no queda debajo, tampoco en horizontal
    AlertDialog(onDismissRequest = onClose, title = { Text("¿Qué te pasa con este ejercicio?") },
        modifier = Modifier.safeDrawingPadding(), properties = DialogProperties(decorFitsSystemWindows = false),
        text = {
            Column(Modifier.heightIn(max = 640.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Aplazarlo no es superarlo: sigues con lo demás y este queda pendiente.", style = MaterialTheme.typography.bodySmall, color = Soft)
                for (r in PostponeReason.entries) {
                    Row(Modifier.fillMaxWidth().clickable { why = r }, verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = why == r, onClick = { why = r }); Text(r.label, fontWeight = if (why == r) FontWeight.Bold else null)
                    }
                    if (why == r) when (r) {
                        PostponeReason.EXPLICACION -> if (unit != null) {
                            Text("Puede que esté en la teoría de la unidad. Échale un vistazo y, si sigue sin quedar claro, aplázalo.")
                            OutlinedButton(onClick = { theory = true; read = true }, modifier = Modifier.fillMaxWidth()) { Text("📖  Ver la teoría de la unidad") }
                        } else Text(step.description)
                        PostponeReason.NO_SALE -> {
                            Text(hard ?: "Te quedará pendiente: podrás seguir con ${lessonOf(itemId)}, pero no pasar a lo siguiente sin superarlo. Como mucho, ${Postponing.MAX_HARD} a la vez.")
                            if (rehearse) {
                                Text("Antes, prueba a tocarlo más despacio o paso a paso:", style = MaterialTheme.typography.bodySmall, color = Soft)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(onClick = { onClose(); vm.go(Screen.PracticeS(pieceId!!, itemId)) }, modifier = Modifier.weight(1f)) { Text("Ensayar") }
                                    OutlinedButton(onClick = { onClose(); vm.go(Screen.TutorS(pieceId!!, itemId)) }, modifier = Modifier.weight(1f)) { Text("Tutor") }
                                }
                            }
                        }
                        PostponeReason.FALLA -> OutlinedTextField(comment, { comment = it.take(500) }, label = { Text("¿Qué es lo que falla?") },
                            placeholder = { Text("Por ejemplo: toco bien el Sol y me lo cuenta mal") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                    }
                }
                if (told != null && ready) Text("Se avisará a $told.", style = MaterialTheme.typography.bodySmall, color = Soft)
            }
        },
        confirmButton = {
            Button(enabled = ready, onClick = {
                val r = why ?: return@Button
                vm.store.postpone(Postponed(java.util.UUID.randomUUID().toString(), itemId, pieceId, item.title, r.key,
                    if (r == PostponeReason.FALLA) comment.trim() else "", System.currentTimeMillis()))
                onClose()
                vm.toast = "Aplazado. Ya puedes seguir con lo siguiente."
            }) { Text("Aplazarlo") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancelar") } })
    if (theory && unit != null) UnitTheoryDialog(vm, unit) { theory = false }
}
