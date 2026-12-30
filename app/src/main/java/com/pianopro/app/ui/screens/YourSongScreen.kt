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
import com.pianopro.core.notation.PopStyle
import com.pianopro.core.progress.AppSongs
import com.pianopro.core.progress.ChordGuide
import com.pianopro.core.progress.FunPiece
import com.pianopro.core.progress.Lessons
import com.pianopro.core.progress.SongFit

private const val FEW = 6
private const val FEW_LATER = 3

/** Una canción importada y cómo le va al alumno; [fit] = null si no se ha podido leer o no tiene el compás del estilo. */
private class SongRow(val song: FunPiece, val fit: SongFit?)

/** «3 semitonos más grave». */
internal fun transposeText(t: Int) = "${Math.abs(t)} ${if (Math.abs(t) == 1) "semitono" else "semitonos"} más ${if (t < 0) "grave" else "aguda"}"

/** Qué pasa con una canción en este ejercicio, en una frase. */
internal fun fitText(f: SongFit?): String = when (f) {
    is SongFit.Now -> (if (f.chords.isEmpty()) "Puedes tocarla ya" else "Puedes tocarla ya: " + f.chords.joinToString(", ") { it.name }) + if (f.transpose != 0) ". La app la pone ${transposeText(f.transpose)}, para que uses acordes que conoces." else "."
    is SongFit.Later -> "Podrás tocarla al acabar ${Lessons.article(f.step)} ${Lessons.label(f.step)}: te faltan acordes por aprender."
    is SongFit.Never -> "Lleva acordes que este curso no enseña. Puedes tocar solo la melodía, o revisar el cifrado."
    null -> "Esta no encaja con el estilo de la unidad."
}

@Composable
private fun SongCard(vm: MainViewModel, r: SongRow, itemId: String) = SectionCard(onClick = { vm.go(Screen.MySongS(r.song.id, itemId)) }) {
    Text(r.song.title, fontWeight = FontWeight.Bold, color = if (r.fit is SongFit.Now) Navy else Color(0xFF5A6270))
    Text(fitText(r.fit), style = MaterialTheme.typography.bodySmall)
}

/** El ejercicio «Tu canción» de Piano moderno: qué se pide y con qué canción hacerlo, una tuya o una de la app. */
@Composable
fun YourSongScreen(vm: MainViewModel, itemId: String) {
    val user = vm.store.data.collectAsStateWithLifecycle().value.currentUser ?: return
    val item = vm.item(itemId) ?: return
    val spec = (item.options.firstOrNull()?.source as? PieceSource.Pop)?.spec ?: return
    val done = vm.calculator()?.let { c -> LessonNav.stepOfItem(itemId)?.let { c.itemState(item, it).done } } == true
    val app = remember(itemId, user.history.size) { AppSongs.suggestions(item, ChordGuide(user, item)) }
    val mine = user.funPieces.sortedByDescending { it.addedAt }
    var all by rememberSaveable { mutableStateOf(false) }
    var allLater by rememberSaveable { mutableStateOf(false) }
    // Cuáles puede tocar ya con los acordes que conoce, y cuándo llegarán las demás
    val fits by androidx.compose.runtime.produceState<List<SongRow>?>(null, itemId, user.funPieces, user.history.size) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            val guide = ChordGuide(user, item)
            mine.map { p -> SongRow(p, vm.songOutline(p)?.let { (chords, beats) ->
                if (spec.style == PopStyle.VALS && beats != 3) null else runCatching { guide.fit(chords) }.getOrNull() }) }
        }
    }
    PScaffold(vm, item.title) {
        SectionCard(container = Color(0xFFFFF8EA)) {
            Label("Qué hay que hacer")
            Text("Toca una canción en ${spec.style.label.lowercase()}, el estilo de esta unidad. " + when (spec.texture) {
                PopTexture.ACORDES -> "Tú pones los acordes y la app, la melodía."
                PopTexture.SOLO_MELODIA -> "Tú tocas la melodía y la app, los acordes."
                PopTexture.MELODIA -> "Tú tocas la melodía y el acompañamiento."
            })
            if (spec.texture != PopTexture.SOLO_MELODIA) Text("Aquí salen primero las canciones que puedes tocar con los acordes que ya conoces.")
            Text(if (done) "Ya lo tienes superado. Puedes repetirlo con otra canción." else "Es opcional: puedes dejarlo para otro día y seguir con la unidad siguiente.",
                style = MaterialTheme.typography.bodySmall, color = Color(0xFF5A6270))
        }
        Label("Con una canción tuya")
        if (mine.isEmpty()) {
            Text("Todavía no has importado ninguna. Se añaden en el Modo diversión, desde un archivo o buscándolas en internet.")
            OutlinedButton(onClick = { vm.go(Screen.Fun) }, modifier = Modifier.fillMaxWidth()) { Text("Ir al Modo diversión") }
        }
        val rows = fits
        val now = rows.orEmpty().filter { it.fit is SongFit.Now }
        // Las que antes van a llegar, primero
        val later = rows.orEmpty().filter { it.fit !is SongFit.Now }.sortedBy { r -> when (val f = r.fit) { is SongFit.Later -> f.step.number; is SongFit.Never -> 1000; else -> 2000 } }
        if (mine.isNotEmpty() && rows == null) Text("Mirando qué canciones puedes tocar ya…", color = Color(0xFF5A6270))
        if (rows != null && mine.isNotEmpty() && now.isEmpty()) Text("Ninguna de tus canciones va todavía solo con los acordes que conoces. Prueba con una de la app: las tuyas irán llegando.")
        for (r in if (all) now else now.take(FEW)) SongCard(vm, r, itemId)
        if (now.size > FEW && !all) OutlinedButton(onClick = { all = true }, modifier = Modifier.fillMaxWidth()) { Text("Ver todas (${now.size})") }
        if (app.isNotEmpty()) Label("Con una canción de la app")
        for (p in app) SectionCard(onClick = { vm.go(Screen.PieceS(p.id, MainViewModel.FUN_ITEM)) }) {
            Text(p.title, fontWeight = FontWeight.Bold, color = Navy)
            Text(p.composer, style = MaterialTheme.typography.bodySmall)
        }
        if (later.isNotEmpty()) {
            Label("Tus canciones, más adelante")
            for (r in if (allLater) later else later.take(FEW_LATER)) SongCard(vm, r, itemId)
            if (later.size > FEW_LATER && !allLater) OutlinedButton(onClick = { allLater = true }, modifier = Modifier.fillMaxWidth()) { Text("Ver todas (${later.size})") }
        }
        if (!done) Button(onClick = { vm.back() }, modifier = Modifier.fillMaxWidth()) { Text("Dejarlo para otro día") }
        // Si se están haciendo los opcionales de una unidad terminada, lo que sigue
        val step = LessonNav.stepOfItem(itemId)
        if (step != null && com.pianopro.core.progress.Optionals(user).walking(item, step)) com.pianopro.app.ui.NextStepButton(vm, item.options.first().id, itemId, primary = false)
    }
}
