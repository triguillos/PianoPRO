package com.pianopro.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pianopro.app.audio.AccompanistMode
import com.pianopro.app.audio.Output
import com.pianopro.app.ui.BarsPerLineControl
import com.pianopro.app.ui.LETTER_NAMES
import com.pianopro.app.ui.MainViewModel
import com.pianopro.app.ui.Navy
import com.pianopro.app.ui.NoteColors
import com.pianopro.app.ui.SUBDIVISIONS
import com.pianopro.app.ui.Screen
import com.pianopro.app.ui.SectionCard
import com.pianopro.app.ui.UiPrefs
import com.pianopro.core.fingering.FingeringLevel
import kotlin.math.roundToInt

/**
 * Todo lo configurable de la app en un solo sitio (pantalla Configuración). Son los mismos ajustes que hay en cada
 * pantalla, no copias: cambiarlos aquí los cambia allí. Cada apartado se abre y se cierra tocando su título.
 */
@Composable
fun ConfigSections(vm: MainViewModel) {
    HandsSection(vm)
    VolumeSection(vm)
    Fold("⏱", "Metrónomo", "Encendido, volumen, tono y sonido del clic", open = true) {
        SwitchRow("Metrónomo encendido", "Suena al abrir una canción o un ejercicio, a su tempo. El tempo se cambia allí. Nunca suenan dos a la vez: si el ejercicio trae el suyo, manda ese.",
            vm.metronomeOn) { vm.metronomeOn = it }
        MetroSoundSettings(vm)
    }
    SheetSection(vm)
    Fold("🎹", "Cómo toca la app", "Pianista virtuoso al escuchar canciones y playlists de Diversión (en los cursos suena siempre exacto)") { VirtuosoSwitch() }
    PracticeSection()
    Fold("🎉", "Diversión y playlists", "Orden de tus canciones, aleatoria y continua") {
        Text("Orden de las canciones")
        Chips(FunPrefs.Order.entries.map { it to it.label }, FunPrefs.order) { FunPrefs.chooseOrder(it) }
        SwitchRow("Playlist aleatoria", "Toca las canciones en orden al azar", FunPrefs.shuffle) { FunPrefs.changeShuffle(it) }
        SwitchRow("Playlist continua", "Al terminar la playlist vuelve a empezar", FunPrefs.loop) { FunPrefs.changeLoop(it) }
    }
    OrchestraSection(vm)
    AccompanistSection(vm)
}

@Composable
private fun HandsSection(vm: MainViewModel) {
    val data by vm.store.data.collectAsStateWithLifecycle()
    val hands = data.currentUser?.hands
    Fold("✋", "Mi mano", hands?.let { "Derecha: ${reachText(it.right)} · Izquierda: ${reachText(it.left)}" } ?: "Sin medir: la app supone una mano media", open = hands == null) {
        Text("Cuántas teclas abarca cada mano. Con eso, la app te avisa en cada pieza de los acordes que no te caben.", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
        OutlinedButton(onClick = { vm.go(Screen.MyHands) }, modifier = Modifier.fillMaxWidth()) { Text(if (hands == null) "Medir mi mano" else "Ver o cambiar") }
    }
}

@Composable
private fun VolumeSection(vm: MainViewModel) {
    val canSend by vm.midi.canSend.collectAsStateWithLifecycle()
    Fold("🔊", "Sonido y volumen", "Por dónde suena y todos los volúmenes", open = true) {
        Text("La app suena por")
        Chips(listOf(Output.ALTAVOZ to "Altavoz", Output.PIANO to if (canSend) "Mi piano" else "Mi piano (no conectado)"), vm.output) {
            if (it == Output.PIANO && !canSend) vm.toast = "Conecta el piano por USB para que suene en él" else vm.output = it
        }
        VolumeSlider(vm)
        AccompLevelControls(vm, volumes = false)
        var orq by remember { mutableFloatStateOf(vm.orchestra.volume) }
        VolumeRow("Modo orquesta", orq) { orq = it; vm.orchestra.volume = it }
        var acc by remember { mutableFloatStateOf(vm.accompanist.volume) }
        VolumeRow("Acompañador", acc) { acc = it; vm.accompanist.volume = it }
        val ctx = androidx.compose.ui.platform.LocalContext.current
        var voice by remember { mutableFloatStateOf(com.pianopro.app.ui.TutorProgress.voiceVolume(ctx) / 100f) }
        VolumeRow("Voz (tutor, resultados y teoría)", voice) { voice = it; com.pianopro.app.ui.TutorProgress.setVoiceVolume(ctx, (it * 100).roundToInt()) }
        var onTablet by remember { mutableStateOf(com.pianopro.app.ui.TutorProgress.voiceOnTablet(ctx)) }
        Text("La voz y los juegos suenan por")
        Chips(listOf(true to "La tablet", false to "El piano, si está conectado"), onTablet) { onTablet = it; com.pianopro.app.ui.TutorProgress.setVoiceOnTablet(ctx, it) }
        var spoken by remember { mutableStateOf(com.pianopro.app.ui.TutorProgress.resultVoice(ctx)) }
        SwitchRow("Decir el resultado al evaluar", "Al terminar, la app te dice qué ha salido bien y qué corregir", spoken) { spoken = !spoken; com.pianopro.app.ui.TutorProgress.setResultVoice(ctx, spoken) }
        Text("El volumen del metrónomo está en su apartado, justo debajo.", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
    }
}

@Composable
private fun SheetSection(vm: MainViewModel) {
    Fold("🎼", "Partitura", "Cursor, digitación, colores, compases por línea y duraciones") {
        SheetSettings()
        OutlinedButton(onClick = { vm.go(Screen.FingerLogS) }, modifier = Modifier.fillMaxWidth()) { Text("Registro de digitación") }
    }
}

/** Cómo se ve la partitura (vale para toda la app): lo mismo en Configuración y en «Opciones» de cada pantalla con partitura. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SheetSettings() = Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    SwitchRow("Cursor", "Marca en la partitura por dónde vas", UiPrefs.showCursor) { UiPrefs.toggleCursor() }
    SwitchRow("Números de compás", null, UiPrefs.measureNumbers) { UiPrefs.toggleMeasureNumbers() }
    Text("Digitación (números de dedo)")
    Chips(FingeringLevel.entries.map { it to it.etiqueta.replaceFirstChar(Char::uppercase) }, UiPrefs.fingeringLevel) { UiPrefs.changeFingeringLevel(it) }
    BarsPerLineControl(Modifier.fillMaxWidth())
    Text("Colores de las notas")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (i in 0..6) FilterChip(selected = i in NoteColors.letters, onClick = { NoteColors.toggle(i) },
            label = { Text(LETTER_NAMES[i], color = if (i in NoteColors.letters) NoteColors.PALETTE[i] else Color.Unspecified, fontWeight = FontWeight.Bold) })
        FilterChip(selected = false, onClick = { NoteColors.setAll(NoteColors.letters.size < 7) }, label = { Text(if (NoteColors.letters.size < 7) "Todas" else "Ninguna") })
    }
    SwitchRow("Notas proporcionales", "Cada nota lleva una barra tan larga como lo que dura", UiPrefs.proportional) { UiPrefs.toggleProportional() }
    SwitchRow("Armadura nota a nota", "Un (♯) o (♭) junto a cada nota que altera la armadura", UiPrefs.keyByNote) { UiPrefs.toggleKeyByNote() }
    Text("Subdividir compases con líneas")
    Chips(SUBDIVISIONS, UiPrefs.subdivision) { UiPrefs.changeSubdivision(it) }
}

/** Ajustes del ensayo que valen para todas las obras (los de cada obra se eligen en su ensayo). */
@Composable
private fun PracticeSection() {
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("ensayo_guiado", android.content.Context.MODE_PRIVATE) }
    Fold("🎯", "Ensayo", "Seguimiento, velocidad y ensayo guiado") {
        Text("Seguimiento en la partitura")
        Chips(listOf(0 to "Normal", 1 to "Cursor que avanza", 2 to "Notas que se mueven"), UiPrefs.followMode) { UiPrefs.changeFollowMode(it) }
        var wait by remember { mutableIntStateOf(prefs.getInt("velocidadEspera", 60)) }
        StepRow("Velocidad en «Esperar mis notas»", wait, 30, 120) { wait = it; prefs.edit().putInt("velocidadEspera", it).apply() }
        var start by remember { mutableIntStateOf(prefs.getInt("inicio", 40)) }
        var goal by remember { mutableIntStateOf(prefs.getInt("objetivo", 60)) }
        var tailored by remember { mutableStateOf(prefs.getBoolean("aMedida", true)) }
        SwitchRow("Ensayo guiado: velocidad a medida de cada obra", "La app la calcula para cada pasaje y se puede ajustar en cada obra. Apagado, vale la misma para todas.", tailored) { tailored = it; prefs.edit().putBoolean("aMedida", it).apply() }
        if (!tailored) StepRow("Ensayo guiado: cada frase empieza al", start, 25, goal) { start = it; prefs.edit().putInt("inicio", it).apply() }
        if (!tailored) StepRow("Ensayo guiado: pasa a la siguiente al", goal, start, 100) { goal = it; prefs.edit().putInt("objetivo", it).apply() }
        var slow by remember { mutableStateOf(prefs.getBoolean("bajarAlFallar", true)) }
        SwitchRow("Bajar la velocidad al fallar", "Si una vuelta al ritmo sale mal, baja un poco el tempo", slow) { slow = it; prefs.edit().putBoolean("bajarAlFallar", it).apply() }
        var accomp by remember { mutableStateOf(prefs.getBoolean("acompañar", false)) }
        SwitchRow("Ensayo guiado con acompañamiento", "Cuando ensayas una mano, la app toca la otra", accomp) { accomp = it; prefs.edit().putBoolean("acompañar", it).apply() }
    }
}

@Composable
private fun OrchestraSection(vm: MainViewModel) {
    val orch = vm.orchestra
    val selected by orch.selected.collectAsStateWithLifecycle()
    Fold("🎻", "Modo orquesta", "Instrumento: ${selected.name}") {
        var localOff by remember { mutableStateOf(orch.localOff) }
        SwitchRow("Silenciar el sonido del piano", "En el modo orquesta, las teclas solo hacen sonar la app", localOff) { localOff = it; orch.localOff = it }
        var sensitive by remember { mutableStateOf(orch.velocitySensitive) }
        SwitchRow("Sensible a la fuerza de pulsación", null, sensitive) { sensitive = it; orch.velocitySensitive = it }
        Text("Octava")
        var octave by remember { mutableIntStateOf(orch.octave) }
        Chips((-2..2).map { it to if (it == 0) "Normal" else if (it > 0) "+$it" else "$it" }, octave) { octave = it; orch.octave = it }
        Text("Estéreo por teclas")
        var width by remember { mutableFloatStateOf(orch.width) }
        Slider(value = width, onValueChange = { width = it; orch.width = it }, valueRange = 0f..1f)
        OutlinedButton(onClick = { vm.go(Screen.Orchestra) }, modifier = Modifier.fillMaxWidth()) { Text("Elegir instrumento") }
    }
}

@Composable
private fun AccompanistSection(vm: MainViewModel) {
    val acc = vm.accompanist
    val settings by acc.settings.collectAsStateWithLifecycle()
    val out by acc.output.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    Fold("🥁", "Acompañador", "Estilo: ${settings.style.label} · ${settings.bpm.roundToInt()} negras/min") {
        Text("El acompañamiento suena")
        Chips(listOf(AccompanistMode.Out.PIANO to "En el piano", AccompanistMode.Out.APP to "En la app"), out) { acc.setOutput(scope, it) }
        SwitchRow("Seguir mi tempo", null, settings.followTempo) { v -> acc.update { it.copy(followTempo = v) } }
        OutlinedButton(onClick = { vm.go(Screen.Accompanist) }, modifier = Modifier.fillMaxWidth()) { Text("Estilo, armonía, compás e instrumento") }
    }
}

// ------------------------------------------------------------------ piezas de la pantalla
/** Apartado que se abre y se cierra tocando el título. */
@Composable
private fun Fold(icon: String, title: String, summary: String, open: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    var isOpen by rememberSaveable { mutableStateOf(open) }
    SectionCard {
        Row(Modifier.fillMaxWidth().clickable { isOpen = !isOpen }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(icon, style = MaterialTheme.typography.titleLarge)
            Column(Modifier.weight(1f).padding(vertical = 4.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Navy)
                Text(summary, style = MaterialTheme.typography.bodySmall, color = Color.Gray)
            }
            Icon(if (isOpen) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, if (isOpen) "Cerrar" else "Abrir", tint = Navy)
        }
        if (isOpen) content()
    }
}

@Composable
private fun SwitchRow(title: String, detail: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title)
            if (detail != null) Text(detail, style = MaterialTheme.typography.bodySmall, color = Color.Gray)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun VolumeRow(title: String, value: Float, onChange: (Float) -> Unit) {
    Text("$title: ${(value * 100).roundToInt()} %")
    Slider(value = value, onValueChange = onChange, valueRange = 0.1f..1f)
}

@Composable
private fun StepRow(title: String, value: Int, min: Int, max: Int, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, modifier = Modifier.weight(1f))
        OutlinedButton(onClick = { onChange(maxOf(min, value - 5)) }) { Text("−") }
        Text("$value %", fontWeight = FontWeight.Bold)
        OutlinedButton(onClick = { onChange(minOf(max, value + 5)) }) { Text("+") }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> Chips(options: List<Pair<T, String>>, selected: T, onPick: (T) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for ((v, name) in options) FilterChip(selected = v == selected, onClick = { onPick(v) }, label = { Text(name) })
    }
}
