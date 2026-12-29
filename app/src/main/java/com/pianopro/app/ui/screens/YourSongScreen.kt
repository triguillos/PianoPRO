package com.pianopro.app.ui.screens

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pianopro.app.ui.Label
import com.pianopro.app.ui.MainViewModel
import com.pianopro.app.ui.Navy
import com.pianopro.app.ui.PScaffold
import com.pianopro.app.ui.Screen
import com.pianopro.app.ui.SectionCard
import com.pianopro.core.curriculum.LessonNav
import com.pianopro.core.curriculum.PieceSource
import com.pianopro.core.notation.PopTexture
import com.pianopro.core.progress.AppSongs

private const val FEW = 6

/** El ejercicio «Tu canción» de Piano moderno: qué se pide y con qué canción hacerlo, una tuya o una de la app. */
@Composable
fun YourSongScreen(vm: MainViewModel, itemId: String) {
    val user = vm.store.data.collectAsStateWithLifecycle().value.currentUser ?: return
    val item = vm.item(itemId) ?: return
    val spec = (item.options.firstOrNull()?.source as? PieceSource.Pop)?.spec ?: return
    val done = vm.calculator()?.let { c -> LessonNav.stepOfItem(itemId)?.let { c.itemState(item, it).done } } == true
    val app = remember(itemId) { AppSongs.suggestions(item) }
    val mine = user.funPieces.sortedByDescending { it.addedAt }
    var all by rememberSaveable { mutableStateOf(false) }
    PScaffold(vm, item.title) {
        SectionCard(container = Color(0xFFFFF8EA)) {
            Label("Qué hay que hacer")
            Text("Toca una canción en ${spec.style.label.lowercase()}, el estilo de esta unidad. " + when (spec.texture) {
                PopTexture.ACORDES -> "Tú pones los acordes y la app, la melodía."
                PopTexture.SOLO_MELODIA -> "Tú tocas la melodía y la app, los acordes."
                PopTexture.MELODIA -> "Tú tocas la melodía y el acompañamiento."
            })
            Text(if (done) "Ya lo tienes superado. Puedes repetirlo con otra canción." else "Es opcional: puedes dejarlo para otro día y seguir con la unidad siguiente.",
                style = MaterialTheme.typography.bodySmall, color = Color(0xFF5A6270))
        }
        Label("Con una canción tuya")
        if (mine.isEmpty()) {
            Text("Todavía no has importado ninguna. Se añaden en el Modo diversión, desde un archivo o buscándolas en internet.")
            OutlinedButton(onClick = { vm.go(Screen.Fun) }, modifier = Modifier.fillMaxWidth()) { Text("Ir al Modo diversión") }
        }
        for (p in if (all) mine else mine.take(FEW)) SectionCard(onClick = { vm.go(Screen.MySongS(p.id, itemId)) }) {
            Text(p.title, fontWeight = FontWeight.Bold, color = Navy)
        }
        if (mine.size > FEW && !all) OutlinedButton(onClick = { all = true }, modifier = Modifier.fillMaxWidth()) { Text("Ver todas (${mine.size})") }
        if (app.isNotEmpty()) Label("Con una canción de la app")
        for (p in app) SectionCard(onClick = { vm.go(Screen.PieceS(p.id, MainViewModel.FUN_ITEM)) }) {
            Text(p.title, fontWeight = FontWeight.Bold, color = Navy)
            Text(p.composer, style = MaterialTheme.typography.bodySmall)
        }
        if (!done) Button(onClick = { vm.back() }, modifier = Modifier.fillMaxWidth()) { Text("Dejarlo para otro día") }
        // Si se están haciendo los opcionales de una unidad terminada, lo que sigue
        val step = LessonNav.stepOfItem(itemId)
        if (step != null && com.pianopro.core.progress.Optionals(user).walking(item, step)) com.pianopro.app.ui.NextStepButton(vm, item.options.first().id, itemId, primary = false)
    }
}
