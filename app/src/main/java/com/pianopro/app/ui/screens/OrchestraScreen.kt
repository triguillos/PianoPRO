package com.pianopro.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pianopro.app.ui.Dot
import com.pianopro.app.ui.Gold
import com.pianopro.app.ui.Label
import com.pianopro.app.ui.MainViewModel
import com.pianopro.app.ui.Navy
import com.pianopro.app.ui.OkGreen
import com.pianopro.app.ui.PScaffold
import com.pianopro.app.ui.SectionCard
import com.pianopro.core.audio.InstrumentCatalog
import kotlinx.coroutines.delay

/** Modo orquesta: elige un instrumento y toca el piano; suena por la app (y por los altavoces del piano si hace de tarjeta de sonido). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OrchestraScreen(vm: MainViewModel) {
    val orch = vm.orchestra
    val scope = rememberCoroutineScope()
    val selected by orch.selected.collectAsStateWithLifecycle()
    val loading by orch.loading.collectAsStateWithLifecycle()
    val held by orch.held.collectAsStateWithLifecycle()
    val pianoName by vm.midi.connected.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current.lifecycle

    // Activo solo mientras la pantalla está a la vista: al salir o al pasar la app a segundo plano, el piano vuelve a sonar solo.
    DisposableEffect(lifecycle) {
        val obs = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_START -> orch.start(scope)
                Lifecycle.Event.ON_STOP -> orch.stop()
                else -> {}
            }
        }
        lifecycle.addObserver(obs)
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) orch.start(scope)
        onDispose { lifecycle.removeObserver(obs); orch.stop() }
    }
    // Si el piano se conecta con la pantalla abierta, se le manda el Local Off
    LaunchedEffect(pianoName) { if (pianoName != null) orch.resendLocal() }

    var localOff by remember { mutableStateOf(orch.localOff) }
    var sensitive by remember { mutableStateOf(orch.velocitySensitive) }
    var search by remember { mutableStateOf("") }
    var octave by remember { mutableIntStateOf(orch.octave) }
    var width by remember { mutableFloatStateOf(orch.width) }
    var volume by remember { mutableFloatStateOf(orch.volume) }
    var latency by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { latency = orch.latencyMs; delay(1000) } }

    PScaffold(vm, "Modo orquesta") {
        SectionCard(container = Navy) {
            Label("Suena ahora", Gold)
            Text(selected.name + if (loading) " (cargando…)" else "", style = MaterialTheme.typography.titleLarge, color = Color.White, fontWeight = FontWeight.Bold)
            Text(selected.description, color = Color(0xFFDCE3EE), style = MaterialTheme.typography.bodyMedium)
            KeyStrip(held)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Dot(if (pianoName != null) OkGreen else Color.Gray)
                Text(if (pianoName != null) "Toca el piano: $pianoName" else "Conecta el piano por USB para tocar con este instrumento",
                    color = Color.White, style = MaterialTheme.typography.bodySmall)
            }
        }
        androidx.compose.material3.OutlinedTextField(value = search, onValueChange = { search = it }, singleLine = true,
            label = { Text("Buscar instrumento (${InstrumentCatalog.all.size})") }, modifier = Modifier.fillMaxWidth())
        val q = search.trim().lowercase()
        // Sin buscar nada se ven los más usados; el resto, buscando o con «Ver todos»
        var showAll by remember { mutableStateOf(false) }
        val shown = if (q.isEmpty() && !showAll) InstrumentCatalog.favourites.let { f -> if (selected in f) f else f + selected } else if (q.isEmpty()) InstrumentCatalog.all else InstrumentCatalog.all.filter { q in it.name.lowercase() || q in it.group.lowercase() || q in it.description.lowercase() }
        for (group in shown.map { it.group }.distinct()) {
            Label(group)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                for (d in shown.filter { it.group == group }) {
                    FilterChip(selected = d.id == selected.id, onClick = { orch.select(scope, d) }, label = { Text(d.name) })
                }
            }
        }
        if (q.isEmpty()) androidx.compose.material3.TextButton(onClick = { showAll = !showAll }) {
            Text(if (showAll) "Ver solo los más usados" else "Ver los ${InstrumentCatalog.all.size} instrumentos") }
        else if (shown.isEmpty()) Text("Ningún instrumento con ese nombre.", style = MaterialTheme.typography.bodySmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { orch.demo(scope) }, modifier = Modifier.weight(1f)) { Text("Escuchar cómo suena") }
            OutlinedButton(onClick = { orch.restartAudio(scope); vm.toast = "Reiniciando el sonido: vuelve en unos 4 segundos" }, modifier = Modifier.weight(1f)) { Text("Reiniciar sonido") }
        }
        Text("Si deja de sonar, pulsa «Reiniciar sonido»: cierra y vuelve a abrir la conexión de audio con el piano (tarda unos 4 s).",
            style = MaterialTheme.typography.bodySmall, color = Color.Gray)

        SectionCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column1(Modifier.weight(1f)) {
                    Text("Silenciar el sonido del piano", style = MaterialTheme.typography.titleSmall)
                    Text("Manda «Local Off» al piano: sus teclas solo hacen sonar la app. Al salir de esta pantalla vuelve a sonar normal.",
                        style = MaterialTheme.typography.bodySmall)
                }
                Switch(checked = localOff, onCheckedChange = { localOff = it; orch.localOff = it })
            }
            Text("Si tu piano no hiciera caso: mantén pulsados DEMO/SONG y PIANO/VOICE y pulsa la tecla Si3 (B3). Al apagarlo se restablece.",
                style = MaterialTheme.typography.bodySmall, color = Color.Gray)
        }
        SectionCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column1(Modifier.weight(1f)) {
                    Text("Sensible a la fuerza de pulsación", style = MaterialTheme.typography.titleSmall)
                    Text(if (sensitive) "Cuanto más fuerte tocas, más fuerte suena (y en muchos instrumentos, más brillante)."
                        else "Todas las notas suenan igual de fuertes, toques como toques, como en un órgano.",
                        style = MaterialTheme.typography.bodySmall)
                }
                Switch(checked = sensitive, onCheckedChange = { sensitive = it; orch.velocitySensitive = it })
            }
            Text("Octava", style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (o in -2..2) FilterChip(selected = octave == o, onClick = { octave = o; orch.octave = o },
                    label = { Text(if (o == 0) "Normal" else (if (o > 0) "+$o" else "$o")) })
            }
            Text("Volumen del instrumento", style = MaterialTheme.typography.titleSmall)
            Slider(value = volume, onValueChange = { volume = it; orch.volume = it }, valueRange = 0.1f..1f)
            Text("Estéreo por teclas (graves a la izquierda, agudos a la derecha)", style = MaterialTheme.typography.titleSmall)
            Slider(value = width, onValueChange = { width = it; orch.width = it }, valueRange = 0f..1f)
            Text("Retraso del búfer de audio de la app: unos $latency ms. A eso se suma el de la tablet y el USB.", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
        }
        Text("Instrumentos de muestras: GeneralUser GS, de S. Christian Collins (licencia libre). Handpan, tambor de lengüetas, sonidos retro y de sintetizador: hechos por PianoPRO. Piano de la app: Salamander Grand Piano, de Alexander Holm (CC BY 3.0).",
            style = MaterialTheme.typography.bodySmall, color = Color.Gray)
    }
}

@Composable
private fun Column1(modifier: Modifier, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) =
    androidx.compose.foundation.layout.Column(modifier, content = content)

/** Teclado de 88 teclas que ilumina las notas que suenan. */
@Composable
private fun KeyStrip(held: Set<Int>) {
    val colorMode = com.pianopro.app.ui.NoteColors.letters
    Canvas(Modifier.fillMaxWidth().height(36.dp)) {
        val whites = (21..108).filter { it % 12 !in setOf(1, 3, 6, 8, 10) }
        val w = size.width / whites.size
        whites.forEachIndexed { i, k ->
            drawRect(if (k in held) Gold else Color.White, Offset(i * w, 0f), Size(w - 1f, size.height))
            // Colores de notas: una «pegatina» en la parte de abajo de la tecla
            com.pianopro.app.ui.NoteColors.keyColor(k, colorMode)?.let { drawRect(it, Offset(i * w, size.height * 0.68f), Size(w - 1f, size.height * 0.32f)) }
        }
        whites.forEachIndexed { i, k ->
            val b = k + 1
            if (b <= 108 && b % 12 in setOf(1, 3, 6, 8, 10)) drawRect(if (b in held) Gold else Color(0xFF111111), Offset(i * w + w * 0.65f, 0f), Size(w * 0.7f, size.height * 0.6f))
        }
    }
}
