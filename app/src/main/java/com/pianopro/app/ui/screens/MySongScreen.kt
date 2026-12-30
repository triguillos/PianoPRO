package com.pianopro.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pianopro.app.ui.MainViewModel
import com.pianopro.app.ui.PScaffold
import com.pianopro.app.ui.Screen
import com.pianopro.app.ui.SectionCard
import com.pianopro.core.notation.ExtractedSong
import com.pianopro.core.notation.PopArranger
import com.pianopro.core.notation.PopStyle
import com.pianopro.core.notation.PopTexture

/** Una canción del modo diversión llevada a «Piano moderno»: revisar el cifrado y tocarla al nivel de cada uno. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MySongScreen(vm: MainViewModel, funId: String, asked: com.pianopro.core.notation.PopSpec? = null, itemId: String? = null) {
    val data by vm.store.data.collectAsStateWithLifecycle()
    val fp = data.currentUser?.funPieces?.firstOrNull { it.id == funId }
    var ex by remember(funId) { mutableStateOf<ExtractedSong?>(null) }
    var error by remember(funId) { mutableStateOf<String?>(null) }
    LaunchedEffect(funId) { runCatching { vm.extractSong(funId) }.onSuccess { ex = it }.onFailure { error = it.message ?: "No se pudo leer la canción" } }
    PScaffold(vm, fp?.title ?: "Tu canción") {
        if (fp == null) { Text("Canción no encontrada."); return@PScaffold }
        val song = ex
        if (error != null) { Text("No se pudo leer la canción: $error"); return@PScaffold }
        if (song == null) { Text("Sacando la melodía y los acordes…"); return@PScaffold }

        Text("La app ha sacado de tu fichero la melodía (la línea más aguda) y un acorde por compás. Revísalo: en pop y canciones populares suele acertar, pero en piezas muy cargadas o con armonía rica puede equivocarse.")
        SectionCard {
            Text("Tonalidad aproximada: ${song.keyName} · compás de ${song.beatsPerBar} tiempos · ${song.tempo.toInt()} negras/min",
                style = MaterialTheme.typography.bodySmall)
            var text by remember(fp.chords, song) { mutableStateOf(fp.chords ?: song.chords) }
            val valid = remember(text) { runCatching { PopArranger.parseProgression(text).flatten().forEach { PopArranger.parseChord(it) }; text.isNotBlank() }.getOrDefault(false) }
            OutlinedTextField(text, { text = it }, label = { Text("Cifrado (compases separados por «|»)") },
                textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                isError = !valid, modifier = Modifier.fillMaxWidth(), minLines = 4)
            if (!valid) Text("Hay algún acorde que no entiendo. Usa nombres como C, Am, G7, Fmaj7, Dsus4 o Bdim.", color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall)
            Text("Un acorde por compás, o dos si cambia a mitad: «C | G | Am F | G». Puedes comparar con el cifrado de una web de acordes y corregirlo aquí.",
                style = MaterialTheme.typography.bodySmall, color = Color.Gray)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(enabled = valid && text.trim() != (fp.chords ?: song.chords).trim(), onClick = { vm.saveSongChords(funId, if (text.trim() == song.chords.trim()) null else text) }) { Text("Guardar cifrado") }
                if (fp.chords != null) TextButton(onClick = { vm.saveSongChords(funId, null); text = song.chords }) { Text("Volver al de la app") }
            }
        }

        if (asked != null) Text(if (asked.style == PopStyle.VALS && song.beatsPerBar != 3) "La unidad pide un vals y esta canción no lleva tres tiempos por compás: elige otra para que cuente."
            else "Ya está puesto lo que pide la unidad: ${asked.style.label.lowercase()}. Si cambias de estilo, no contará para ese ejercicio.",
            fontWeight = FontWeight.Bold, color = com.pianopro.app.ui.Navy)
        // Desde el ejercicio de una unidad: en el tono en el que todos los acordes son conocidos y sin inversiones hasta que se enseñan
        val user = data.currentUser
        val guide = remember(itemId, user?.history?.size) { itemId?.let { vm.item(it) }?.let { i -> user?.let { com.pianopro.core.progress.ChordGuide(it, i) } } }
        val fit = remember(guide, fp.chords, song) { guide?.let { g -> runCatching { g.fit(fp.chords ?: song.chords) }.getOrNull() } }
        if (asked != null && fit != null) Text(fitText(fit), color = if (fit is com.pianopro.core.progress.SongFit.Now) com.pianopro.app.ui.OkGreen else Color(0xFF7A4E00))
        Text("Tócala a tu nivel", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        var texture by remember { mutableStateOf(asked?.texture ?: PopTexture.ACORDES) }
        var style by remember { mutableStateOf(asked?.style?.takeIf { song.beatsPerBar == 3 || it != PopStyle.VALS } ?: if (song.beatsPerBar == 3) PopStyle.VALS else PopStyle.BLOQUES) }
        var simple by remember { mutableStateOf(true) }
        Text("Qué tocas tú", fontWeight = FontWeight.Bold)
        for ((t, label) in listOf(
            PopTexture.ACORDES to "Los acordes, y la app la melodía (niveles 1 y 2)",
            PopTexture.SOLO_MELODIA to "La melodía, y la app los acordes (nivel 3)",
            PopTexture.MELODIA to "Melodía y acompañamiento tú solo (niveles 3 a 5)",
        )) FilterChip(selected = texture == t, onClick = { texture = t }, label = { Text(label) }, modifier = Modifier.fillMaxWidth())
        Text("Estilo del acompañamiento", fontWeight = FontWeight.Bold)
        val styles = PopStyle.entries.filter { song.beatsPerBar == 3 || it != PopStyle.VALS }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (st in styles) FilterChip(selected = style == st, onClick = { style = st }, label = { Text(st.label) })
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Acordes simplificados (sin séptimas)", Modifier.weight(1f))
            Switch(simple, { simple = it })
        }
        Button(onClick = { vm.go(Screen.PieceS(vm.mySongId(funId, texture, style, simple, (fit as? com.pianopro.core.progress.SongFit.Now)?.transpose ?: 0, guide?.inversions ?: true), MainViewModel.FUN_ITEM)) }, modifier = Modifier.fillMaxWidth()) {
            Text("Tocar «${fp.title}»")
        }
        OutlinedButton(onClick = { vm.go(Screen.UnitCourseS("pop")) }, modifier = Modifier.fillMaxWidth()) { Text("Ir al curso Piano moderno") }
        Text("Consejo: aprende cada estilo en su unidad del curso y luego aplícalo aquí a tus canciones.", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
    }
}
