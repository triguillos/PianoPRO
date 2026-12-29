package com.pianopro.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pianopro.app.audio.Output
import com.pianopro.app.ui.Gold
import com.pianopro.app.ui.GradeBadge
import com.pianopro.app.ui.Label
import com.pianopro.app.ui.MainViewModel
import com.pianopro.app.ui.Navy
import com.pianopro.app.ui.PScaffold
import com.pianopro.app.ui.Screen
import com.pianopro.app.ui.SectionCard
import com.pianopro.app.ui.fmtGrade
import com.pianopro.app.ui.gradeColor
import com.pianopro.core.curriculum.stageBase
import com.pianopro.core.curriculum.stageTitle
import com.pianopro.core.progress.Take
import com.pianopro.core.progress.Takes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val ES = Locale("es", "ES")
private val Soft = Color(0xFF5A6270)
private fun day(at: Long) = SimpleDateFormat("d MMM yyyy", ES).format(Date(at))
private fun count(n: Int) = if (n == 1) "1 grabación" else "$n grabaciones"
private fun size(bytes: Long) = if (bytes < 1_000_000) "${maxOf(1, bytes / 1000)} KB" else "%.1f MB".format(ES, bytes / 1e6)

/** Las grabaciones que se pueden oír ahora mismo; null mientras se miran. */
@Composable
private fun takesOf(vm: MainViewModel): List<Take>? {
    val user = vm.store.data.collectAsStateWithLifecycle().value.currentUser
    val list by produceState<List<Take>?>(null, user?.id, user?.history, user?.recitalTakes, user?.starredTakes) {
        value = withContext(Dispatchers.IO) { user?.let { vm.takes.of(it) }.orEmpty() }
    }
    return list
}

/** Entrada desde la ficha de una pieza o desde un resultado; no sale si hay menos de [atLeast] tomas. */
@Composable
fun EvolutionButton(vm: MainViewModel, pieceId: String, atLeast: Int = 1) {
    val n = takesOf(vm)?.count { it.work == stageBase(pieceId) } ?: return
    if (n >= atLeast) OutlinedButton(onClick = { vm.go(Screen.EvolutionS(stageBase(pieceId))) }, modifier = Modifier.fillMaxWidth()) {
        Text("🎧  Escuchar mi evolución (${count(n)})")
    }
}

/** Todas las obras grabadas ([work] null) o la línea de tiempo de una. */
@Composable
fun EvolutionScreen(vm: MainViewModel, work: String?) {
    val all = takesOf(vm)
    DisposableEffect(work) { onDispose { vm.stopTakes() } }
    if (work == null) PScaffold(vm, "Tu evolución") {
        if (all == null) return@PScaffold
        if (all.isEmpty()) { Text("Todavía no hay grabaciones. Se graba solo lo que tocas al evaluarte y en los recitales."); return@PScaffold }
        val bytes by produceState(0L, all) { value = withContext(Dispatchers.IO) { vm.takes.size(all) } }
        Text("${count(all.size)}" + if (bytes > 0) " · ${size(bytes)}" else "")
        for (l in Takes.works(all)) SectionCard(onClick = { vm.go(Screen.EvolutionS(l.first().work)) }) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(stageTitle(l.last().title), fontWeight = FontWeight.Bold)
                    Text(if (l.size == 1) day(l[0].at) else "${count(l.size)} · del ${day(l.first().at)} al ${day(l.last().at)}", style = MaterialTheme.typography.bodySmall)
                }
                GradeBadge(Takes.top(l)?.nota)
            }
        }
        Rules()
    } else {
        val takes = all?.filter { it.work == work }
        PScaffold(vm, (takes?.lastOrNull()?.title ?: vm.piece(work)?.title)?.let { stageTitle(it) } ?: "Tu evolución") {
            if (takes == null) return@PScaffold
            if (takes.isEmpty()) { Text("Ya no hay grabaciones de esta obra."); return@PScaffold }
            val state by vm.player.state.collectAsStateWithLifecycle()
            val playing = takes.firstOrNull { state.playing && state.pieceKey == vm.takeKey(it.file) }
            BeforeAndNow(vm, takes, playing)
            OutputChips(vm)
            Label("Tus tomas")
            val best = Takes.top(takes)
            Column {
                takes.asReversed().forEachIndexed { i, t ->
                    TakeRow(vm, t, listOfNotNull("la mejor".takeIf { takes.size > 1 && t === best }, "la primera".takeIf { takes.size > 1 && i == takes.lastIndex }), playing === t, first = i == 0, last = i == takes.lastIndex)
                }
            }
            Rules()
        }
    }
}

@Composable
private fun BeforeAndNow(vm: MainViewModel, takes: List<Take>, playing: Take?) {
    val pair = Takes.beforeAndNow(takes)
    SectionCard(container = Navy) {
        Label("Antes y ahora", Gold)
        if (pair == null) { Text(if (takes.size == 1) "Cuando vuelvas a grabarla podrás oír las dos tomas seguidas y notar la diferencia." else "Tus tomas son de manos o arreglos distintos. Cuando repitas una de la misma forma podrás oír las dos seguidas.", color = Color.White); return@SectionCard }
        val (a, b) = pair
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            for ((name, t) in listOf("Antes" to a, "Ahora" to b)) Column(Modifier.weight(1f)) {
                val on = playing?.file == t.file
                Text((if (on) "♪ " else "") + name, color = if (on) Gold else Color.White, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(day(t.at) + (t.nota?.let { " · ${fmtGrade(it)}" } ?: ""), color = Color(0xFFDCE3EE))
                val speed = Take.speedText(t.percent, t.bpm)
                if (speed.isNotEmpty()) Text(speed.replaceFirstChar { it.uppercase() }, color = Color(0xFFDCE3EE), style = MaterialTheme.typography.bodySmall)
            }
        }
        if (!a.complete) Text(how(a).replaceFirstChar { it.uppercase() }, color = Color(0xFFDCE3EE), style = MaterialTheme.typography.bodySmall)
        val on = playing != null
        Button(onClick = { if (on) vm.stopTakes() else vm.playTakes(listOf(a.file, b.file)) }, modifier = Modifier.fillMaxWidth().height(52.dp),
            colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Navy)) {
            Text(if (on) "■ Parar" else "▶ Escuchar las dos seguidas", fontSize = 17.sp, fontWeight = FontWeight.Bold)
        }
        if (playing?.file == a.file) TextButton(onClick = { vm.playTakes(listOf(b.file)) }, modifier = Modifier.fillMaxWidth()) { Text("Pasar a la de ahora", color = Color.White) }
    }
}

@Composable
private fun OutputChips(vm: MainViewModel) {
    val canSend by vm.midi.canSend.collectAsStateWithLifecycle()
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = vm.output == Output.ALTAVOZ || !canSend, onClick = { vm.stopTakes(); vm.output = Output.ALTAVOZ }, label = { Text("Por la tablet") })
        FilterChip(selected = vm.output == Output.PIANO && canSend, onClick = { if (canSend) { vm.stopTakes(); vm.output = Output.PIANO } else vm.toast = "Conecta el piano por USB para que suene en él" },
            label = { Text(if (canSend) "Por mi piano" else "Por mi piano (no conectado)") })
    }
}

/** Cómo se tocó, si no es la obra entera sin más. */
private fun how(t: Take): String = listOfNotNull(
    t.manos.lowercase().takeIf { it != com.pianopro.core.model.HandSelection.BOTH.etiqueta.lowercase() }, "con arreglo".takeIf { t.arreglo != null }).joinToString(" · ")

/** Una toma en la línea de tiempo: su punto, la fecha, la nota y los botones. */
@Composable
private fun TakeRow(vm: MainViewModel, t: Take, tags: List<String>, on: Boolean, first: Boolean, last: Boolean) {
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
        Column(Modifier.width(24.dp).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.width(2.dp).height(22.dp).background(if (first) Color.Transparent else Color(0xFFD9D4C8)))
            Box(Modifier.size(14.dp).clip(CircleShape).background(gradeColor(t.nota)))
            Box(Modifier.width(2.dp).weight(1f).background(if (last) Color.Transparent else Color(0xFFD9D4C8)))
        }
        Column(Modifier.weight(1f).padding(start = 8.dp, top = 8.dp, bottom = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(SimpleDateFormat("d MMM yyyy, HH:mm", ES).format(Date(t.at)), fontWeight = FontWeight.Bold)
                    val detail = (tags + listOfNotNull(how(t).ifBlank { null }, t.recital?.let { if (it.isBlank()) "recital" else "recital «$it»" },
                        Take.speedText(t.percent, t.bpm).ifEmpty { null })).joinToString(" · ")
                    if (detail.isNotBlank()) Text(detail.replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.bodySmall, color = Soft)
                }
                if (t.nota != null) GradeBadge(t.nota)
                IconButton(onClick = { vm.store.starTake(t.file, !t.starred) },
                    modifier = Modifier.semantics { contentDescription = if (t.starred) "Quitar la estrella" else "Marcar con estrella para guardarla siempre" }) {
                    Text(if (t.starred) "★" else "☆", fontSize = 24.sp, color = if (t.starred) Gold else Soft, textAlign = TextAlign.Center)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { if (on) vm.stopTakes() else vm.playTakes(listOf(t.file)) }) { Text(if (on) "■ Parar" else "▶ Escuchar") }
                t.eval?.let { r -> TextButton(onClick = { vm.openRecording(r) }) { Text("Ver los fallos") } }
            }
        }
    }
}

@Composable
private fun Rules() = Text("De cada obra se guardan siempre la primera toma, la última, la mejor y la última a tempo, y una de cada mes. Las demás se borran a los ${Takes.KEEP_MONTHS} meses, salvo las que marques con ☆.",
    style = MaterialTheme.typography.bodySmall, color = Soft)
