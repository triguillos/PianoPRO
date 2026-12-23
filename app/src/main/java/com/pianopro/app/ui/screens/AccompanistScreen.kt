package com.pianopro.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pianopro.app.audio.AccompanistMode
import com.pianopro.app.ui.Dot
import com.pianopro.app.ui.Gold
import com.pianopro.app.ui.Label
import com.pianopro.app.ui.MainViewModel
import com.pianopro.app.ui.Navy
import com.pianopro.app.ui.OkGreen
import com.pianopro.app.ui.PScaffold
import com.pianopro.app.ui.SectionCard
import com.pianopro.core.accomp.AccState
import com.pianopro.core.accomp.AccompStyle
import com.pianopro.core.accomp.ChangeRate
import com.pianopro.core.accomp.HarmonySource
import com.pianopro.core.accomp.PC_NAMES
import com.pianopro.core.audio.InstrumentCatalog

private val AccBlue = Color(0xFF7FB3FF)

/** Acompañador: improvisa con la derecha y la app te acompaña. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AccompanistScreen(vm: MainViewModel) {
    val acc = vm.accompanist
    val scope = rememberCoroutineScope()
    val settings by acc.settings.collectAsStateWithLifecycle()
    val status by acc.status.collectAsStateWithLifecycle()
    val held by acc.held.collectAsStateWithLifecycle()
    val accHeld by acc.accHeld.collectAsStateWithLifecycle()
    val output by acc.output.collectAsStateWithLifecycle()
    val instrument by acc.instrument.collectAsStateWithLifecycle()
    val pianoName by vm.midi.connected.collectAsStateWithLifecycle()
    val canSend by vm.midi.canSend.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current.lifecycle

    // Activo solo con la pantalla a la vista
    DisposableEffect(lifecycle) {
        val obs = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_START -> acc.start(scope)
                Lifecycle.Event.ON_STOP -> acc.stop()
                else -> {}
            }
        }
        lifecycle.addObserver(obs)
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) acc.start(scope)
        onDispose { lifecycle.removeObserver(obs); acc.stop() }
    }
    var volume by remember { mutableFloatStateOf(acc.volume) }

    PScaffold(vm, "Acompañador") {
        SectionCard(container = Navy) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Column(Modifier.weight(1f)) {
                    Label(when (status.state) { AccState.PLAYING -> "Acorde"; AccState.LISTENING -> "Escuchando"; else -> "Esperando" }, Gold)
                    Text(if (status.state == AccState.PLAYING) status.chord?.name ?: "…" else if (status.state == AccState.LISTENING) "Sigue tocando" else "Toca y te sigo",
                        color = Color.White, fontWeight = FontWeight.Bold, fontSize = 40.sp)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Label("Tonalidad", Gold)
                    Text(when (settings.source) {
                        HarmonySource.LEFT_HAND -> "La marcas tú"
                        else -> status.key?.name ?: "Escuchando…"
                    }, color = Color.White, style = MaterialTheme.typography.titleMedium)
                    if (status.state == AccState.PLAYING && settings.style != AccompStyle.LIBRE)
                        Text("${status.bpm.toInt()} pulsos/min", color = Color(0xFFDCE3EE), style = MaterialTheme.typography.bodySmall)
                }
            }
            if (settings.style != AccompStyle.LIBRE) BeatDots(settings.meter, if (status.state == AccState.PLAYING) status.beat else -1)
            AccKeyStrip(held, accHeld)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Dot(if (pianoName != null) OkGreen else Color.Gray)
                Text(if (pianoName != null) "Improvisa con la derecha: en dorado lo que tocas, en azul el acompañamiento"
                    else "Conecta el piano por USB para que el acompañador te oiga",
                    color = Color.White, style = MaterialTheme.typography.bodySmall)
            }
        }
        Text((if (settings.source == HarmonySource.AUTO && settings.listenBars > 0) "Primero te escucha ${settings.listenBars} compases para saber la tonalidad y luego entra. " else "Empieza cuando tocas la primera nota. ") + "Si dejas de tocar ${settings.silenceBars} compases, se calla y espera a que vuelvas.",
            style = MaterialTheme.typography.bodySmall, color = Color.Gray)

        SectionCard {
            Text("¿En qué tonalidad vas a tocar?", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (h in HarmonySource.entries) FilterChip(selected = settings.source == h, onClick = { acc.update { it.copy(source = h) } }, label = { Text(when (h) { HarmonySource.AUTO -> "No lo sé: escúchame"; HarmonySource.FIXED -> "La elijo yo"; HarmonySource.LEFT_HAND -> "Marco los acordes con la izquierda" }) })
            }
            Text(when (settings.source) {
                HarmonySource.AUTO -> "Te escucha callado unos compases, deduce la tonalidad y entra al empezar un compás. Si sabes la tonalidad, elígela tú y entra desde la primera nota."
                HarmonySource.FIXED -> "Solo usa los acordes de la tonalidad que elijas (y alguno de fuera si tu melodía lo pide)."
                HarmonySource.LEFT_HAND -> "Pulsa el acorde con la izquierda por debajo del Sol2 (con una sola tecla vale: hace el acorde mayor) y el acompañador lo toca con el estilo elegido."
            }, style = MaterialTheme.typography.bodySmall)
            if (settings.source == HarmonySource.FIXED) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    for (pc in 0..11) FilterChip(selected = settings.fixedKey.tonic == pc,
                        onClick = { acc.update { it.copy(fixedKey = it.fixedKey.copy(tonic = pc)) } }, label = { Text(PC_NAMES[pc]) })
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = !settings.fixedKey.minor, onClick = { acc.update { it.copy(fixedKey = it.fixedKey.copy(minor = false)) } }, label = { Text("Mayor") })
                    FilterChip(selected = settings.fixedKey.minor, onClick = { acc.update { it.copy(fixedKey = it.fixedKey.copy(minor = true)) } }, label = { Text("Menor") })
                }
            }
            if (settings.source == HarmonySource.AUTO && settings.style != AccompStyle.LIBRE) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for ((n, t) in listOf(1 to "Escuchar 1 compás", 2 to "2 compases", 4 to "4 compases", 0 to "Entrar ya"))
                    FilterChip(selected = settings.listenBars == n, onClick = { acc.update { it.copy(listenBars = n) } }, label = { Text(t) })
            }
            if (settings.source != HarmonySource.LEFT_HAND) {
                Text("Cambios de acorde", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (c in ChangeRate.entries) FilterChip(selected = settings.changeRate == c, onClick = { acc.update { it.copy(changeRate = c) } }, label = { Text(c.label) })
                }
            }
            if (settings.source == HarmonySource.AUTO)
                OutlinedButton(onClick = { acc.reset() }) { Text("Olvidar la tonalidad y volver a escuchar") }
        }

        SectionCard {
            Text("Estilo", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                for (st in AccompStyle.entries) FilterChip(selected = settings.style == st, onClick = { acc.update { it.copy(style = st) } }, label = { Text(st.label) })
            }
            Text(settings.style.description, style = MaterialTheme.typography.bodySmall)
        }

        if (settings.style != AccompStyle.LIBRE) SectionCard {
            Text("Tempo: ${settings.bpm.toInt()} pulsos por minuto", style = MaterialTheme.typography.titleSmall)
            Slider(value = settings.bpm.toFloat(), onValueChange = { v -> acc.update { it.copy(bpm = Math.round(v).toDouble()) } }, valueRange = 40f..160f)
            if (settings.style.meter == null) {
                Text("Compás", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = settings.beatsPerBar == 4, onClick = { acc.update { it.copy(beatsPerBar = 4) } }, label = { Text("4/4") })
                    FilterChip(selected = settings.beatsPerBar == 3, onClick = { acc.update { it.copy(beatsPerBar = 3) } }, label = { Text("3/4") })
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Seguir mi tempo", style = MaterialTheme.typography.titleSmall)
                    Text("Si tocas más deprisa o más despacio, el acompañamiento se va ajustando a ti.", style = MaterialTheme.typography.bodySmall)
                }
                Switch(checked = settings.followTempo, onCheckedChange = { v -> acc.update { it.copy(followTempo = v) } })
            }
        }

        SectionCard {
            Text("Dónde suena el acompañamiento", style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = output == AccompanistMode.Out.PIANO, onClick = { acc.setOutput(scope, AccompanistMode.Out.PIANO) }, label = { Text("En el piano") })
                FilterChip(selected = output == AccompanistMode.Out.APP, onClick = { acc.setOutput(scope, AccompanistMode.Out.APP) }, label = { Text("En la app") })
            }
            if (output == AccompanistMode.Out.PIANO && !canSend)
                Text("El piano no está conectado para recibir notas: conéctalo por USB o elige «En la app».", style = MaterialTheme.typography.bodySmall, color = Color(0xFFB00020))
            if (output == AccompanistMode.Out.APP) {
                Text("Instrumento", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    FilterChip(selected = instrument == null, onClick = { acc.setInstrument(scope, null) }, label = { Text("Piano sencillo") })
                    for (id in AccompanistMode.ACCOMP_INSTRUMENTS) {
                        val d = InstrumentCatalog.byId(id) ?: continue
                        FilterChip(selected = instrument?.id == id, onClick = { acc.setInstrument(scope, d) }, label = { Text(d.name) })
                    }
                }
            }
            Text("Volumen del acompañamiento", style = MaterialTheme.typography.titleSmall)
            Slider(value = volume, onValueChange = { volume = it; acc.volume = it }, valueRange = 0.1f..1f)
            Text("Tu melodía siempre suena en el piano. El acompañamiento toca más suave que tú y sigue la fuerza con la que tocas.",
                style = MaterialTheme.typography.bodySmall, color = Color.Gray)
        }
    }
}

/** Puntos del compás: se ilumina el pulso que suena. */
@Composable
private fun BeatDots(meter: Int, beat: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        for (i in 0 until meter) Box(Modifier.size(if (i == 0) 16.dp else 12.dp).clip(CircleShape)
            .background(if (i == beat) Gold else Color(0x55FFFFFF)))
    }
}

/** Teclado: en dorado lo que tocas, en azul lo que toca el acompañador. */
@Composable
private fun AccKeyStrip(held: Set<Int>, acc: Set<Int>) {
    val colorMode = com.pianopro.app.ui.NoteColors.letters
    Canvas(Modifier.fillMaxWidth().height(36.dp)) {
        val blacks = setOf(1, 3, 6, 8, 10)
        val whites = (21..108).filter { it % 12 !in blacks }
        val w = size.width / whites.size
        fun col(k: Int, base: Color) = if (k in held) Gold else if (k in acc) AccBlue else base
        whites.forEachIndexed { i, k ->
            drawRect(col(k, Color.White), Offset(i * w, 0f), Size(w - 1f, size.height))
            // Colores de notas: una «pegatina» en la parte de abajo de la tecla
            com.pianopro.app.ui.NoteColors.keyColor(k, colorMode)?.let { drawRect(it, Offset(i * w, size.height * 0.68f), Size(w - 1f, size.height * 0.32f)) }
        }
        whites.forEachIndexed { i, k ->
            val b = k + 1
            if (b <= 108 && b % 12 in blacks) drawRect(col(b, Color(0xFF111111)), Offset(i * w + w * 0.65f, 0f), Size(w * 0.7f, size.height * 0.6f))
        }
    }
}
