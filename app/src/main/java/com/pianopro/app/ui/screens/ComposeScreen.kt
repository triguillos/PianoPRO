package com.pianopro.app.ui.screens

import android.os.Handler
import android.os.Looper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pianopro.app.audio.Output
import com.pianopro.app.midi.MidiIn
import com.pianopro.app.ui.ComposeLab
import com.pianopro.app.ui.ComposeTab
import com.pianopro.app.ui.Dot
import com.pianopro.app.ui.Gold
import com.pianopro.app.ui.Label
import com.pianopro.app.ui.MainViewModel
import com.pianopro.app.ui.Navy
import com.pianopro.app.ui.OkGreen
import com.pianopro.app.ui.PScaffold
import com.pianopro.app.ui.Screen
import com.pianopro.app.ui.SectionCard
import com.pianopro.core.accomp.PC_NAMES
import com.pianopro.core.compose.ClassicalComposer
import com.pianopro.core.compose.ClassicalForm
import com.pianopro.core.compose.ClassicalRequest
import com.pianopro.core.compose.ComposeRequest
import com.pianopro.core.compose.ComposeStyle
import com.pianopro.core.compose.Composer
import com.pianopro.core.compose.Composition
import com.pianopro.core.compose.IdeaCompleter
import com.pianopro.core.compose.Key
import com.pianopro.core.compose.MidiWriter
import com.pianopro.core.compose.PieceLength
import com.pianopro.core.compose.PlayedNote
import com.pianopro.core.compose.Scale
import com.pianopro.core.compose.Skill
import com.pianopro.core.compose.Styles
import com.pianopro.core.compose.TailoredExercises
import com.pianopro.core.model.Score
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Compositor: la app compone por estilos (o en Automático), escribe obras clásicas, termina una idea que tocas,
 * improvisa sola sin fin y escribe ejercicios a medida de lo que te cuesta. Todo lo compuesto se puede escuchar
 * y guardar como MIDI (que queda en el Modo diversión para tocarlo); lo improvisado no se guarda.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ComposeScreen(vm: MainViewModel, startTab: ComposeTab?) {
    val lab = vm.composeLab
    remember(startTab) { if (startTab != null) lab.tab = startTab; 0 }
    val scope = rememberCoroutineScope()
    var saved by remember { mutableStateOf<Pair<String, Score>?>(null) }   // id en Modo diversión y partitura guardada

    // Al salir de la pantalla se calla todo
    DisposableEffect(Unit) { onDispose { lab.improvise.stop(); vm.player.stop() } }

    PScaffold(vm, "Compositor") {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            for (t in ComposeTab.entries) FilterChip(selected = lab.tab == t, onClick = {
                if (t != lab.tab) { vm.player.stop() }
                lab.tab = t
            }, label = { Text(t.emoji + " " + t.label) })
        }
        val save: (Score) -> Unit = { sc ->
            val title = sc.title.ifBlank { "Composición" }
            val id = vm.importFun(title.replace(Regex("[\\\\/:*?\"<>|]"), "") + ".mid", MidiWriter.write(sc), title)
            if (id != null) saved = id to sc
        }
        when (lab.tab) {
            ComposeTab.ESTILOS -> StylesTab(vm, lab, scope, save)
            ComposeTab.CLASICO -> ClassicTab(vm, lab, scope, save)
            ComposeTab.IDEA -> IdeaTab(vm, lab, scope, save)
            ComposeTab.IMPROVISAR -> ImproviseTab(vm, lab, scope)
            ComposeTab.MEDIDA -> TailoredTab(vm, lab, scope, save)
        }
    }
    saved?.let { (id, sc) -> SavedDialog(vm, id, sc) { saved = null } }
}

private fun outputOf(vm: MainViewModel) = if (vm.output == Output.PIANO && vm.midi.canSend.value) Output.PIANO else Output.ALTAVOZ

/** Compone fuera del hilo principal, con la rueda de «pensando» mientras tanto. */
private fun CoroutineScope.composeAsync(vm: MainViewModel, lab: ComposeLab, work: () -> Composition?, done: (Composition) -> Unit) {
    if (lab.busy) return
    lab.busy = true
    vm.player.stop()
    launch {
        val r = withContext(Dispatchers.Default) { runCatching(work) }
        lab.busy = false
        r.onSuccess { it?.let(done) }.onFailure { vm.toast = "No he podido componerla: ${it.message}" }
    }
}

// ------------------------------------------------------------------ Por estilos

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StylesTab(vm: MainViewModel, lab: ComposeLab, scope: CoroutineScope, save: (Score) -> Unit) {
    Text("Elige un estilo (o deja que la app lo elija) y la app compone una pieza nueva para piano: melodía, armonía y mano izquierda. Cada vez sale una distinta.",
        style = MaterialTheme.typography.bodySmall, color = Color.Gray)
    SectionCard {
        Text("Estilo", style = MaterialTheme.typography.titleSmall)
        StylePicker(lab.family, { lab.family = it }, lab.styleId, { lab.styleId = it; lab.bpm = null }, allowAuto = true)
    }
    val style = Styles.byId(lab.styleId)
    SectionCard {
        KeyPicker(lab.tonic, { lab.tonic = it }, lab.minor, { lab.minor = it })
        Text("Tempo", style = MaterialTheme.typography.titleSmall)
        TempoPicker(lab.bpm, { lab.bpm = it }, style?.bpm)
        LengthPicker(lab.length) { lab.length = it }
    }
    val compose = {
        scope.composeAsync(vm, lab, {
            Composer.compose(ComposeRequest(style = Styles.byId(lab.styleId), tonic = lab.tonic, minor = lab.minor, bpm = lab.bpm, length = lab.length))
        }) { lab.styleResult = it }
    }
    ComposeButton(lab, if (lab.styleResult == null) "🎼 Componer" else "🎼 Componer otra", compose)
    lab.styleResult?.let { ResultCard(vm, lab, scope, it, "estilo", save) }
}

// ------------------------------------------------------------------ Clásico

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ClassicTab(vm: MainViewModel, lab: ComposeLab, scope: CoroutineScope, save: (Score) -> Unit) {
    Text("Obras a la manera de los grandes maestros: contrapunto de Bach, formas clásicas de Mozart y Beethoven, el canto de Chopin. " +
        "La app cuida la armonía, la conducción de las voces y la forma de cada género.",
        style = MaterialTheme.typography.bodySmall, color = Color.Gray)
    SectionCard {
        Text("Forma", style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            FilterChip(selected = lab.form == null, onClick = { lab.form = null }, label = { Text("✨ Automático") })
            for (f in ClassicalForm.entries) FilterChip(selected = lab.form == f, onClick = { lab.form = f }, label = { Text("${f.emoji} ${f.label}") })
        }
        val f = lab.form
        Text(if (f == null) "La app elige la forma, la tonalidad y el carácter." else "${f.master}. ${f.description}", style = MaterialTheme.typography.bodySmall)
    }
    SectionCard {
        KeyPicker(lab.cTonic, { lab.cTonic = it }, lab.cMinor, { lab.cMinor = it })
        LengthPicker(lab.cLength) { lab.cLength = it }
    }
    val compose = {
        scope.composeAsync(vm, lab, {
            ClassicalComposer.compose(ClassicalRequest(form = lab.form, tonic = lab.cTonic, minor = lab.cMinor, length = lab.cLength))
        }) { lab.classicResult = it }
    }
    ComposeButton(lab, if (lab.classicResult == null) "🏛️ Componer la obra" else "🏛️ Componer otra", compose)
    lab.classicResult?.let { ResultCard(vm, lab, scope, it, "clasico", save) }
}

// ------------------------------------------------------------------ Terminar mi idea

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun IdeaTab(vm: MainViewModel, lab: ComposeLab, scope: CoroutineScope, save: (Score) -> Unit) {
    val pianoName by vm.midi.connected.collectAsStateWithLifecycle()
    var held by remember { mutableStateOf<Set<Int>>(emptySet()) }
    // Escucha el piano: cada nota que tocas se apunta (de la primera a la última)
    DisposableEffect(Unit) {
        val main = Handler(Looper.getMainLooper())
        val open = HashMap<Int, Pair<Double, Int>>()
        val l: (MidiIn) -> Unit = { e ->
            main.post {
                when (e) {
                    is MidiIn.NoteOn -> if (e.velocity > 0) {
                        open[e.pitch] = e.timeNanos / 1e6 to e.velocity; held = held + e.pitch
                    } else closeNote(lab, open, e.pitch, e.timeNanos / 1e6).also { held = held - e.pitch }
                    is MidiIn.NoteOff -> { closeNote(lab, open, e.pitch, e.timeNanos / 1e6); held = held - e.pitch }
                    else -> {}
                }
            }
        }
        vm.midi.addListener(l)
        onDispose { vm.midi.removeListener(l) }
    }
    Text("Toca con la derecha una melodía corta (dos a cuatro compases, a tu tempo) y la app compone una obra nueva a partir de ella: " +
        "toma el dibujo de tu melodía como semilla y lo transforma (otro ritmo, otro tempo, más rápido o más lento, invertido, al revés, variado) " +
        "con la armonía, la forma y los matices del estilo que elijas.",
        style = MaterialTheme.typography.bodySmall, color = Color.Gray)
    SectionCard(container = Navy) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Dot(if (pianoName != null) OkGreen else Color.Gray)
            Text(if (pianoName != null) "Toca tu idea en el piano" else "Sin piano conectado: toca la idea en el teclado de abajo",
                color = Color.White, style = MaterialTheme.typography.bodyMedium)
        }
        Label(if (lab.ideaNotes.isEmpty()) "Esperando la primera nota…" else "${lab.ideaNotes.size} notas apuntadas", Gold)
        IdeaStrip(lab.ideaNotes)
        val screenKeys = remember { com.pianopro.core.midi.ScreenKeys(Output.ALTAVOZ, Output.PIANO) }
        DisposableEffect(Unit) { onDispose { screenKeys.clear().forEach { (p, out) -> vm.player.noteOffTo(out, p) } } }
        ScreenKeyboard(held) { p, on ->
            val t = System.nanoTime() / 1e6
            if (on) { vm.player.noteOnTo(screenKeys.down(p, outputOf(vm) == Output.PIANO), p, 90); lab.ideaNotes += PlayedNote(p, t, t + 300, 80); held = held + p }
            else {
                screenKeys.up(p)?.let { vm.player.noteOffTo(it, p) }; held = held - p
                val i = lab.ideaNotes.indexOfLast { it.pitch == p }
                if (i >= 0) lab.ideaNotes[i] = lab.ideaNotes[i].copy(offMs = maxOf(lab.ideaNotes[i].onMs + 60, t))
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { lab.ideaNotes.clear(); lab.idea = null }, enabled = lab.ideaNotes.isNotEmpty(),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)) { Text("Borrar y volver a tocar") }
        }
    }
    SectionCard {
        Text("Cómo usar tu idea", style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = lab.ideaAsSeed, onClick = { lab.ideaAsSeed = true }, label = { Text("🌱 Como base para algo nuevo") })
            FilterChip(selected = !lab.ideaAsSeed, onClick = { lab.ideaAsSeed = false }, label = { Text("📌 Tal cual, y que la complete") })
        }
        Text(if (lab.ideaAsSeed) "La app compone desde cero usando tus motivos: cambia su ritmo, su tempo y su carácter para que encajen en el estilo."
            else "Tu melodía abre la obra exactamente como la tocaste, con tu tempo, y la app la armoniza y la completa.",
            style = MaterialTheme.typography.bodySmall)
        Text("Compás de tu idea", style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = lab.ideaMeter == null, onClick = { lab.ideaMeter = null }, label = { Text("Que lo deduzca") })
            FilterChip(selected = lab.ideaMeter == 4, onClick = { lab.ideaMeter = 4 }, label = { Text("4/4") })
            FilterChip(selected = lab.ideaMeter == 3, onClick = { lab.ideaMeter = 3 }, label = { Text("3/4") })
        }
        Text("Estilo de la pieza", style = MaterialTheme.typography.titleSmall)
        StylePicker(lab.ideaFamily, { lab.ideaFamily = it }, lab.ideaStyleId, { lab.ideaStyleId = it }, allowAuto = true,
            autoText = "La app elige el estilo que mejor le va a tu melodía (por su compás, su ritmo y su escala).")
        if (lab.ideaAsSeed) {
            Text("Tempo", style = MaterialTheme.typography.titleSmall)
            TempoPicker(lab.ideaBpm, { lab.ideaBpm = it }, Styles.byId(lab.ideaStyleId)?.bpm)
        }
        LengthPicker(lab.ideaLength) { lab.ideaLength = it }
    }
    val compose = {
        val played = lab.ideaNotes.toList()
        val idea = IdeaCompleter.understand(played, lab.ideaMeter)
        if (idea == null) vm.toast = "Toca al menos tres o cuatro notas para que entienda la idea."
        else {
            lab.idea = idea
            scope.composeAsync(vm, lab, {
                if (lab.ideaAsSeed) IdeaCompleter.inspire(idea, Styles.byId(lab.ideaStyleId), lab.ideaLength, System.nanoTime(), lab.ideaBpm)
                else IdeaCompleter.complete(idea, Styles.byId(lab.ideaStyleId), lab.ideaLength, System.nanoTime())
            }) { lab.ideaResult = it }
        }
    }
    ComposeButton(lab, if (lab.ideaResult == null) (if (lab.ideaAsSeed) "💡 Componer desde mi idea" else "💡 Listo: termina mi idea") else "💡 Otra versión", compose, enabled = lab.ideaNotes.size >= 3)
    lab.idea?.let { Text("He entendido: ${it.description}", style = MaterialTheme.typography.bodySmall, color = Color.Gray) }
    lab.ideaResult?.let { ResultCard(vm, lab, scope, it, "idea", save) }
}

private fun closeNote(lab: ComposeLab, open: HashMap<Int, Pair<Double, Int>>, pitch: Int, t: Double) {
    val (on, v) = open.remove(pitch) ?: return
    lab.ideaNotes += PlayedNote(pitch, on, maxOf(on + 30, t), v)
    // Las notas se ordenan por cuándo empezaron (se apuntan al soltarlas)
    val sorted = lab.ideaNotes.sortedBy { it.onMs }
    lab.ideaNotes.clear(); lab.ideaNotes.addAll(sorted)
}

/** Las notas de la idea, como un rollo de piano pequeño. */
@Composable
private fun IdeaStrip(notes: List<PlayedNote>) {
    if (notes.isEmpty()) return
    Canvas(Modifier.fillMaxWidth().height(56.dp)) {
        val t0 = notes.minOf { it.onMs }; val t1 = maxOf(notes.maxOf { it.offMs }, t0 + 1000)
        val lo = notes.minOf { it.pitch } - 2; val hi = notes.maxOf { it.pitch } + 2
        val h = size.height / (hi - lo + 1)
        for (n in notes) {
            val x = ((n.onMs - t0) / (t1 - t0) * size.width).toFloat()
            val w = maxOf(4f, ((n.offMs - n.onMs) / (t1 - t0) * size.width).toFloat())
            drawRect(Gold, Offset(x, (hi - n.pitch) * h), Size(w, maxOf(3f, h)))
        }
    }
}

/** Teclado en pantalla (dos octavas desde el Do central) para quien no tiene el piano conectado. */
@Composable
private fun ScreenKeyboard(held: Set<Int>, onKey: (Int, Boolean) -> Unit) {
    val blacks = setOf(1, 3, 6, 8, 10)
    val whites = (60..84).filter { it % 12 !in blacks }
    Canvas(Modifier.fillMaxWidth().height(110.dp).pointerInput(Unit) {
        detectTapGestures(onPress = { pos ->
            val w = size.width.toFloat() / whites.size
            val i = (pos.x / w).toInt().coerceIn(0, whites.size - 1)
            var key = whites[i]
            if (pos.y < size.height * 0.6f) {
                val frac = pos.x / w - i
                if (frac > 0.65f && (key + 1) % 12 in blacks && key + 1 <= 84) key += 1
                else if (frac < 0.35f && (key - 1) % 12 in blacks && i > 0) key -= 1
            }
            onKey(key, true)
            tryAwaitRelease()
            onKey(key, false)
        })
    }) {
        val w = size.width / whites.size
        whites.forEachIndexed { i, k -> drawRect(if (k in held) Gold else Color.White, Offset(i * w, 0f), Size(w - 2f, size.height)) }
        whites.forEachIndexed { i, k ->
            val b = k + 1
            if (b <= 84 && b % 12 in blacks) drawRect(if (b in held) Gold else Color(0xFF111111), Offset(i * w + w * 0.65f, 0f), Size(w * 0.7f, size.height * 0.6f))
        }
    }
}

// ------------------------------------------------------------------ Improvisar

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ImproviseTab(vm: MainViewModel, lab: ComposeLab, scope: CoroutineScope) {
    val imp = lab.improvise
    val st by imp.status.collectAsStateWithLifecycle()
    val canSend by vm.midi.canSend.collectAsStateWithLifecycle()
    val style = Styles.byId(lab.impStyleId) ?: Styles.all.first()
    val bpm = lab.impBpm ?: ((style.bpm.first + style.bpm.last) / 2)
    fun key(): Key? = lab.impTonic?.let { Key(it, if (lab.impMinor) Scale.MENOR else Scale.MAYOR) }

    Text("La app improvisa sola, sin parar, en el estilo que elijas: escúchala o toca encima. Puedes cambiarle el estilo, la tonalidad, el tempo " +
        "o la energía mientras suena. Lo improvisado no se guarda: cada vez es distinto.",
        style = MaterialTheme.typography.bodySmall, color = Color.Gray)
    SectionCard(container = Navy) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Label(if (st.playing) (if (st.ending) "Terminando…" else "Sección ${st.section}") else "En silencio", Gold)
                Text(if (st.playing) st.chord.ifBlank { "…" } else "Pulsa Empezar", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 36.sp)
            }
            if (st.playing) Column(horizontalAlignment = Alignment.End) {
                Text(st.style, color = Color.White, style = MaterialTheme.typography.titleSmall)
                Text(st.key, color = Color(0xFFDCE3EE), style = MaterialTheme.typography.bodySmall)
                Text("Compás ${st.bar}", color = Color(0xFFDCE3EE), style = MaterialTheme.typography.bodySmall)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!st.playing) Button(onClick = {
                vm.player.stop()
                imp.start(scope, style, key(), bpm.toDouble(), outputOf(vm), lab.impEnergy)
            }, colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Navy)) { Text("▶ Empezar") }
            else {
                Button(onClick = { imp.finish() }, enabled = !st.ending, colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Navy)) { Text("Terminar con un final") }
                OutlinedButton(onClick = { imp.stop() }, colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)) { Text("■ Parar ya") }
            }
        }
        Text(if (vm.output == Output.PIANO && canSend) "Suena por tu piano" else "Suena por la tablet" +
            (if (canSend) " (en Configuración puedes hacer que suene por el piano)" else ""), color = Color(0xFFDCE3EE), style = MaterialTheme.typography.bodySmall)
    }
    SectionCard {
        Text("Estilo", style = MaterialTheme.typography.titleSmall)
        StylePicker(lab.impFamily, { lab.impFamily = it }, lab.impStyleId, { id ->
            val s = Styles.byId(id) ?: return@StylePicker
            lab.impStyleId = s.id; lab.impBpm = null
            if (st.playing) { imp.changeStyle(s); imp.bpm = ((s.bpm.first + s.bpm.last) / 2).toDouble() }
        }, allowAuto = false)
    }
    SectionCard {
        Text("Energía", style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Tranquila", "Normal", "Intensa").forEachIndexed { i, s ->
                FilterChip(selected = lab.impEnergy == i, onClick = { lab.impEnergy = i; imp.setEnergy(i) }, label = { Text(s) })
            }
        }
        Text("Tempo: $bpm pulsos/min", style = MaterialTheme.typography.titleSmall)
        Slider(value = bpm.toFloat(), onValueChange = { lab.impBpm = it.toInt(); imp.bpm = it.toDouble() }, valueRange = 40f..200f)
        Text("Tonalidad", style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            FilterChip(selected = lab.impTonic == null, onClick = { lab.impTonic = null; if (st.playing) imp.changeKey(null) },
                label = { Text("Libre (va modulando)") })
            for (pc in 0..11) FilterChip(selected = lab.impTonic == pc, onClick = { lab.impTonic = pc; if (st.playing) imp.changeKey(key()) }, label = { Text(PC_NAMES[pc]) })
        }
        if (lab.impTonic != null) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = !lab.impMinor, onClick = { lab.impMinor = false; if (st.playing) imp.changeKey(key()) }, label = { Text("Mayor") })
            FilterChip(selected = lab.impMinor, onClick = { lab.impMinor = true; if (st.playing) imp.changeKey(key()) }, label = { Text("Menor") })
        }
        Text("Con la tonalidad fija se queda en ella (si la cambias mientras suena, entra en la sección siguiente). En «Libre» modula de vez en cuando.",
            style = MaterialTheme.typography.bodySmall, color = Color.Gray)
    }
}

// ------------------------------------------------------------------ Ejercicios a medida

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TailoredTab(vm: MainViewModel, lab: ComposeLab, scope: CoroutineScope, save: (Score) -> Unit) {
    val user = vm.store.currentUser ?: return
    val profile = remember(user.history.size) { lab.profile(user.id) }
    val levelDiff = remember(user.history.size) {
        val n = vm.calculator()?.level()?.totalCompletedSteps ?: 0
        when { n < 4 -> 1; n < 10 -> 2; n < 18 -> 3; n < 28 -> 4; else -> 5 }
    }
    val diff = lab.exDifficulty ?: levelDiff
    val ranked = profile.ranked()
    val playState by vm.player.state.collectAsStateWithLifecycle()

    Text("Estudios cortos escritos para ti: la app mira en qué notas fallas al evaluarte (saltos, acordes, notas rápidas, la izquierda, el pulso…) " +
        "y te escribe ejercicios de tu nivel que trabajan justo eso. Guárdalos y evalúate con ellos: cuanto más te evalúes, más afina.",
        style = MaterialTheme.typography.bodySmall, color = Color.Gray)
    SectionCard {
        Text("Lo que más te cuesta", style = MaterialTheme.typography.titleSmall)
        if (ranked.isEmpty()) Text(if (profile.evaluations == 0) "Aún no tengo evaluaciones tuyas desde esta versión. Mientras tanto te propongo ejercicios generales de tu nivel; " +
            "cada vez que evalúes una obra aprendo qué te cuesta." else "Aún tengo pocas notas tuyas para sacar conclusiones (${profile.evaluations} evaluaciones). Sigue evaluándote.",
            style = MaterialTheme.typography.bodySmall)
        else ranked.take(4).forEachIndexed { i, (s, _) ->
            val stt = profile.stat(s)!!
            val pct = Math.round(stt.rate * 100)
            Text("${i + 1}. ${s.label}: " + if (s == Skill.VELOCIDAD) "te quedas al ${100 - pct} % del tempo" else "fallas el $pct % de estas notas",
                style = MaterialTheme.typography.bodyMedium)
        }
        if (profile.evaluations > 0) Text("Fallos de media: ${Math.round(profile.global * 100)} % · ${profile.evaluations} evaluaciones analizadas",
            style = MaterialTheme.typography.bodySmall, color = Color.Gray)
    }
    SectionCard {
        Text("Trabajar", style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            FilterChip(selected = lab.exSkill == null, onClick = { lab.exSkill = null }, label = { Text("✨ Lo que más me cuesta") })
            for (s in Skill.entries) FilterChip(selected = lab.exSkill == s, onClick = { lab.exSkill = s }, label = { Text(s.label) })
        }
        Text("Dificultad", style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (d in 1..5) FilterChip(selected = diff == d, onClick = { lab.exDifficulty = d }, label = { Text("$d" + if (d == levelDiff) " (tu nivel)" else "") })
        }
    }
    StudiesLink(vm)
    ComposeButton(lab, if (lab.exercises.isEmpty()) "🎯 Escribir mis ejercicios" else "🎯 Escribir otros", {
        lab.exercises = TailoredExercises.make(profile, diff, System.nanoTime(), count = if (lab.exSkill == null) 3 else 2, only = lab.exSkill)
    })
    lab.exercises.forEachIndexed { i, ex ->
        val key = "medida-$i-${ex.score.title}"
        val playing = playState.playing && playState.pieceKey == key
        SectionCard {
            Label(ex.skill.label)
            Text(ex.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(ex.why, style = MaterialTheme.typography.bodySmall)
            Text("💡 " + ex.tip, style = MaterialTheme.typography.bodySmall, color = Color.Gray)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = {
                    if (playing) vm.player.stop() else vm.player.play(scope, key, ex.score, outputOf(vm), 1.0)
                }) { Text(if (playing) "■ Parar" else "▶ Escuchar") }
                Button(onClick = { save(ex.score) }) { Text("💾 Guardar MIDI y tocarlo") }
            }
        }
    }
}

// ------------------------------------------------------------------ piezas comunes

@Composable
private fun ComposeButton(lab: ComposeLab, text: String, onClick: () -> Unit, enabled: Boolean = true) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Button(onClick = onClick, enabled = enabled && !lab.busy, colors = ButtonDefaults.buttonColors(containerColor = Navy)) { Text(text) }
        if (lab.busy) { CircularProgressIndicator(Modifier.size(24.dp)); Text("Componiendo…", style = MaterialTheme.typography.bodySmall) }
    }
}

/** Resultado: título, resumen, cómo está hecha, Escuchar y Guardar MIDI. */
@Composable
private fun ResultCard(vm: MainViewModel, lab: ComposeLab, scope: CoroutineScope, c: Composition, kind: String, save: (Score) -> Unit) {
    val playState by vm.player.state.collectAsStateWithLifecycle()
    val label by vm.player.virtuosoLabel.collectAsStateWithLifecycle()
    val key = "componer-$kind-${c.seed}"
    val playing = playState.playing && playState.pieceKey == key
    var more by remember(c.seed) { mutableStateOf(false) }
    SectionCard(container = Color(0xFFFFF8E6)) {
        Label("Nueva composición")
        Text(c.score.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(c.summary, style = MaterialTheme.typography.bodyMedium)
        if (playing) {
            val beats = c.score.notes.maxOfOrNull { it.startBeat + it.durationBeats } ?: 1.0
            androidx.compose.material3.LinearProgressIndicator(progress = { (playState.beat / beats).toFloat().coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
            if (lab.virtuoso && label != null) Text("Interpreta: $label", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(onClick = {
                if (playing) vm.player.stop() else vm.player.play(scope, key, c.score, outputOf(vm), 1.0, virtuoso = lab.virtuoso)
            }, colors = ButtonDefaults.buttonColors(containerColor = Navy)) { Text(if (playing) "■ Parar" else "▶ Escuchar") }
            Button(onClick = { save(c.score) }) { Text("💾 Guardar MIDI") }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Switch(checked = lab.virtuoso, onCheckedChange = { lab.virtuoso = it })
            Text("Que la toque el pianista virtuoso (con fraseo, rubato y pedal)", style = MaterialTheme.typography.bodySmall)
        }
        TextButton(onClick = { more = !more }) { Text(if (more) "Ocultar cómo está hecha" else "Cómo está hecha") }
        if (more) for (d in c.details) Text("• $d", style = MaterialTheme.typography.bodySmall)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StylePicker(family: String?, onFamily: (String?) -> Unit, styleId: String?, onStyle: (String?) -> Unit, allowAuto: Boolean, autoText: String? = null) {
    val current = Styles.byId(styleId)
    val fam = family ?: current?.family ?: if (allowAuto) null else Styles.families.first()
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (allowAuto) FilterChip(selected = styleId == null, onClick = { onStyle(null); onFamily(null) }, label = { Text("✨ Automático") })
        for (f in Styles.families) FilterChip(selected = fam == f, onClick = { onFamily(f) }, label = { Text(f) })
    }
    if (fam != null) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        for (s in Styles.all.filter { it.family == fam }) FilterChip(selected = styleId == s.id, onClick = { onStyle(s.id) }, label = { Text("${s.emoji} ${s.label}") },
            colors = androidx.compose.material3.FilterChipDefaults.filterChipColors(selectedContainerColor = Gold.copy(alpha = 0.5f)))
    }
    Text(when {
        current != null -> "${current.emoji} ${current.label}: ${current.description}"
        styleId == null && allowAuto -> autoText ?: "La app elige el estilo entre los ${Styles.all.size} que conoce."
        else -> "Elige un estilo."
    }, style = MaterialTheme.typography.bodySmall)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun KeyPicker(tonic: Int?, onTonic: (Int?) -> Unit, minor: Boolean?, onMinor: (Boolean?) -> Unit) {
    Text("Tonalidad", style = MaterialTheme.typography.titleSmall)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        FilterChip(selected = tonic == null, onClick = { onTonic(null) }, label = { Text("Automática") })
        for (pc in 0..11) FilterChip(selected = tonic == pc, onClick = { onTonic(pc) }, label = { Text(PC_NAMES[pc]) })
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = minor == null, onClick = { onMinor(null) }, label = { Text("Mayor o menor") })
        FilterChip(selected = minor == false, onClick = { onMinor(false) }, label = { Text("Mayor") })
        FilterChip(selected = minor == true, onClick = { onMinor(true) }, label = { Text("Menor") })
    }
}

@Composable
private fun TempoPicker(bpm: Int?, onBpm: (Int?) -> Unit, styleRange: IntRange?) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = bpm == null, onClick = { onBpm(if (bpm == null) (styleRange?.let { (it.first + it.last) / 2 } ?: 100) else null) },
            label = { Text("Automático") })
        Text(if (bpm == null) (styleRange?.let { "el del estilo (${it.first}-${it.last} pulsos/min)" } ?: "el del estilo") else "$bpm pulsos/min",
            style = MaterialTheme.typography.bodySmall)
    }
    if (bpm != null) Slider(value = bpm.toFloat(), onValueChange = { onBpm(it.toInt()) }, valueRange = 40f..200f)
}

@Composable
private fun LengthPicker(length: PieceLength, onLength: (PieceLength) -> Unit) {
    Text("Duración", style = MaterialTheme.typography.titleSmall)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (l in PieceLength.entries) FilterChip(selected = length == l, onClick = { onLength(l) }, label = { Text(l.label) })
    }
}

/** Tras guardar: ya está en el Modo diversión; se puede abrir para tocarla o exportar el .mid. */
@Composable
private fun SavedDialog(vm: MainViewModel, id: String, score: Score, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("audio/midi")) { uri ->
        if (uri != null) {
            val ok = runCatching { ctx.contentResolver.openOutputStream(uri)?.use { it.write(MidiWriter.write(score)) } != null }.getOrDefault(false)
            vm.toast = if (ok) "MIDI exportado." else "No se pudo guardar el archivo."
        }
        onClose()
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Guardada") },
        text = { Text("«${score.title}» está en tu Modo diversión: ábrela para verla en partitura, practicarla y evaluarte. " +
            "También puedes guardar el archivo .mid donde quieras para compartirlo o abrirlo en otro programa.") },
        confirmButton = { TextButton(onClick = { onClose(); vm.player.stop(); vm.go(Screen.PieceS("fun-$id", MainViewModel.FUN_ITEM)) }) { Text("Tocarla ahora") } },
        dismissButton = {
            Row {
                TextButton(onClick = { export.launch(score.title.replace(Regex("[\\\\/:*?\"<>|]"), "").ifBlank { "composicion" } + ".mid") }) { Text("Exportar .mid") }
                TextButton(onClick = onClose) { Text("Cerrar") }
            }
        },
    )
}
