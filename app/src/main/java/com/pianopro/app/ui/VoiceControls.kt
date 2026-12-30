package com.pianopro.app.ui

import android.app.Activity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pianopro.core.curriculum.Lesson
import com.pianopro.core.curriculum.LessonSection
import com.pianopro.core.eval.EvaluationResult
import com.pianopro.core.eval.SpokenResult

/**
 * La voz de la app para una pantalla: se calla al salir de ella, al dejar la app y cuando empieza a sonar música.
 * [keepOnRotate] = al girar la tablet sigue por donde iba.
 */
@Composable
fun rememberVoice(keepOnRotate: Boolean = true): TutorVoice {
    val ctx = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val voice = remember { TutorVoice.open(ctx) }
    DisposableEffect(voice, owner) {
        fun rotating() = keepOnRotate && (ctx as? Activity)?.isChangingConfigurations == true
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_STOP && !rotating()) voice.stop() }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs); voice.leave(rotating()) }
    }
    return voice
}

@Composable
private fun SilenceWithMusic(vm: MainViewModel, voice: TutorVoice) {
    val playing = vm.player.state.collectAsStateWithLifecycle().value.playing
    LaunchedEffect(playing) { if (playing) voice.stop() }
}

/** Por dónde sale la voz y su volumen (los mismos ajustes que en el tutor). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VoiceSettings(voice: TutorVoice) {
    val ctx = LocalContext.current
    var onTablet by remember { mutableStateOf(TutorProgress.voiceOnTablet(ctx)) }
    var volume by remember { mutableStateOf(TutorProgress.voiceVolume(ctx) / 100f) }
    Column {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for ((tablet, label) in listOf(true to "Voz por la tablet", false to "Voz por el piano"))
                FilterChip(selected = onTablet == tablet, onClick = { onTablet = tablet; TutorProgress.setVoiceOnTablet(ctx, tablet); voice.outputChanged() }, label = { Text(label) })
        }
        Text("Volumen de la voz: ${Math.round(volume * 100)} %", style = MaterialTheme.typography.bodySmall)
        Slider(value = volume, onValueChange = { volume = it; TutorProgress.setVoiceVolume(ctx, Math.round(it * 100)); voice.volumeChanged() }, valueRange = 0.1f..1f)
    }
}

@Composable
private fun NoVoice() = Text("Este aparato no tiene voz en español. Se instala en Ajustes de Android > Salida de texto a voz.",
    style = MaterialTheme.typography.bodySmall, color = Color.Gray)

/** Comentario hablado del resultado: suena solo al terminar de evaluar y se puede callar, repetir o apagar para siempre. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ResultVoice(vm: MainViewModel, r: EvaluationResult, says: String? = null, written: Boolean = true) {
    val ctx = LocalContext.current
    val voice = rememberVoice()
    val text = remember(r, vm.lastEvalScore, says) { says ?: SpokenResult.of(r, vm.lastEvalScore) }
    if (text.isBlank()) return
    var on by remember { mutableStateOf(TutorProgress.resultVoice(ctx)) }
    var settings by remember { mutableStateOf(false) }
    SilenceWithMusic(vm, voice)
    LaunchedEffect(r) {
        if (vm.sayResult) { vm.sayResult = false; if (on) voice.say(text) }
    }
    SectionCard {
        if (written) Text(text)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(selected = on, onClick = {
                on = !on; TutorProgress.setResultVoice(ctx, on)
                if (on) { vm.stop(); voice.say(text) } else voice.stop()
            }, label = { Text(if (on) "🔊 Voz" else "🔇 Voz") })
            if (on && voice.available == true) AssistChip(onClick = { if (voice.speaking) voice.stop() else { vm.stop(); voice.say(text) } },
                label = { Text(if (voice.speaking) "Callar" else "Oír otra vez") })
            if (on && voice.available != false) FilterChip(selected = settings, onClick = { settings = !settings }, label = { Text("Ajustes de la voz") })
        }
        if (settings && on && voice.available != false) VoiceSettings(voice)
        if (on && voice.available == false) NoVoice()
    }
}

private const val ALL = "clase"
private fun spoken(s: LessonSection) = s.title.trimEnd('.', ':') + ". " + s.text

/** Botón para escuchar la clase entera (los apartados y cómo estudiarla); vuelve a pulsarse para callarla. */
@Composable
fun LessonVoiceBar(vm: MainViewModel, voice: TutorVoice, lesson: Lesson) {
    var settings by remember { mutableStateOf(false) }
    SilenceWithMusic(vm, voice)
    if (voice.available == false) { NoVoice(); return }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = {
            if (voice.speaking) voice.stop() else {
                vm.stop()
                voice.say(lesson.sections.joinToString("\n") { spoken(it) } + "\nCómo estudiarla. " + lesson.practice, ALL)
            }
        }) { Text(if (voice.speaking) "■  Callar" else "🔊  Escuchar la clase") }
        FilterChip(selected = settings, onClick = { settings = !settings }, label = { Text("Ajustes de la voz") })
    }
    if (settings) VoiceSettings(voice)
}

/** Título de un apartado de la clase, con su altavoz para escuchar solo ese. */
@Composable
fun SpokenTitle(vm: MainViewModel, voice: TutorVoice, s: LessonSection) {
    val mine = voice.speaking && voice.saying == s.title
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(s.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Navy, modifier = Modifier.weight(1f))
        if (voice.available != false) TextButton(onClick = { if (mine) voice.stop() else { vm.stop(); voice.say(spoken(s), s.title) } },
            modifier = Modifier.semantics { contentDescription = if (mine) "Callar" else "Escuchar «${s.title}»" }) { Text(if (mine) "■" else "🔊") }
    }
}
