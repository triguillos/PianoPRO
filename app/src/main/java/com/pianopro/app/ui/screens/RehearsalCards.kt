package com.pianopro.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pianopro.app.practice.PracticeMode
import com.pianopro.app.ui.BadRed
import com.pianopro.app.ui.Label
import com.pianopro.app.ui.Navy
import com.pianopro.app.ui.Screen
import com.pianopro.app.ui.SectionCard
import com.pianopro.app.ui.TramoStore
import com.pianopro.app.ui.text
import com.pianopro.core.model.HandSelection
import com.pianopro.core.practice.GuidedCoach
import com.pianopro.core.practice.GuidedStage
import kotlin.math.roundToInt

/** «Déjalo por hoy»: recomienda parar, pero se puede seguir. */
@Composable
internal fun Rehearsal.RestDialog() {
    askRest?.let { why ->
        val day = TramoStore.today()
        fun close(go: Boolean) { askRest = null; restOk = go; coach.keepGoing(); coachMsg = coach.instruction(); coachTick++; if (go) startGuidedRound() }
        androidx.compose.material3.AlertDialog(onDismissRequest = { close(false) },
            title = { Text(if (why == GuidedCoach.Rest.APRENDIDO) "Lo nuevo, por hoy, ya está" else "Déjalo descansar") },
            text = { Text(if (why == GuidedCoach.Rest.APRENDIDO)
                (tramos?.today(day)?.let { t -> "Has ${if (t.slipped) "reparado" else "aprendido"} los ${t.text()}. " } ?: "") + "Aprender más ahora puede borrar parte de lo de hoy. Mañana lo tocas una vez, sin calentar, y si sale empiezas otro tramo." +
                    (vm.store.currentUser?.let { u -> runCatching { com.pianopro.core.progress.Locks(u).openedByResting(itemId) }.getOrNull() }?.let { " Mientras reposa, hoy tienes abierto el ejercicio siguiente: «${it.title}»." } ?: "")
                else if (coach.canMove) "Es el segundo día que este pasaje no mejora. No lo aplaces más: pasa a lo siguiente y vuelve a él cuando tengas más soltura."
                else (coach.stuckBar?.let { "El compás $it se resiste hoy. " } ?: "Llevas un rato sin mejorar en los compases ${task.fromBar}–${task.toBar}. ") +
                    "Suele salir mejor después de dormir: mañana sigues donde lo dejas. Si mañana tampoco sale, podrás avanzar igual." + (if (coach.stuckBar != null) " También puedes verlo en el Tutor, con ejercicios para esa dificultad." else "")) },
            confirmButton = { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                coach.stuckBar?.let { b -> TextButton(onClick = { close(false); com.pianopro.app.ui.TeacherLink.pendingTutor = piece.id to b..b; vm.go(Screen.TutorS(piece.id, itemId)) }) { Text("Verlo en el Tutor") } }
                if (coach.canMove) Button(onClick = { askRest = null; coachMsg = coach.moveOn(); saveCoach(); coachTick++ }) { Text("Pasar a lo siguiente") }
                else Button(onClick = { close(false) }) { Text("Dejarlo por hoy") }
            } },
            dismissButton = { TextButton(onClick = { close(true) }, enabled = connected != null) { Text("Seguir de todos modos") } })
    }
}

/** Ensayo guiado: qué toca ahora y el botón para empezar. */
@Composable
internal fun Rehearsal.GuidedCard() {
    SectionCard {
        Label("Qué toca ahora")
        val prog = remember(coachTick) { coach.progress }
        androidx.compose.material3.LinearProgressIndicator(progress = { prog }, modifier = Modifier.fillMaxWidth())
        if (tramos != null) { val l = remember(coachTick) { tramos.list }; com.pianopro.app.ui.TramoStrip(l, l.indexOfFirst { task.toBar in it.bars })
            val p = remember(coachTick) { tramos.pending.sorted() }
            if (p.isNotEmpty()) Text("Pendiente: ${com.pianopro.core.teaching.Bars.text(p)}. Se toca suelto un poco cada día.", style = MaterialTheme.typography.bodySmall, color = Color(0xFF7A4E00)) }
        val t = task
        Text(if (t.stage == GuidedStage.DONE) "Obra completada"
            else if (t.stage in listOf(GuidedStage.JOIN, GuidedStage.REVIEW, GuidedStage.READ, GuidedStage.HARD,
                GuidedStage.SETTLE, GuidedStage.OTHER, GuidedStage.SECTION))
                "${coach.label(t.stage)} · compases ${t.fromBar}–${t.toBar}" + (if (t.atTempo) " · ${(t.speed * 100).roundToInt()} % del tempo" else "")
            else "Frase ${t.phraseIndex + 1} de ${allPhrases.size} · ${coach.label(t.stage)} · compases ${t.fromBar}–${t.toBar}" +
                (if (t.atTempo) " · ${(t.speed * 100).roundToInt()} % del tempo" else ""),
            fontWeight = FontWeight.Medium)
        Text(coachMsg)
        if (t.stage != GuidedStage.DONE) {
            Button(onClick = { if (!restOk && coach.due().isEmpty() && coach.enoughToday()) askRest = GuidedCoach.Rest.APRENDIDO else startGuidedRound() }, enabled = connected != null, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                Text(if (prog > 0f || coach.rounds > 0) "▶ Continuar el ensayo guiado" else "▶ Empezar el ensayo guiado", fontSize = 17.sp)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { coachMsg = coach.skip(); saveCoach(); coachTick++; guideOn = false }) { Text("Ya me lo sé: saltar paso") }
                TextButton(onClick = { coachMsg = coach.restartPhrase(); saveCoach(); coachTick++; guideOn = false }) { Text("Repetir la frase desde el principio") }
            }
        }
    }
}

/** Ensayo libre: la mano, qué compases, cómo y a empezar. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun Rehearsal.FreeCard() {
    SectionCard {
        if (twoHands) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (h in HandSelection.values()) FilterChip(selected = hand == h, onClick = { hand = h }, label = { Text(h.etiqueta) })
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BarsPicker()
            ModePicker()
        }
        Button(onClick = { startFree() }, enabled = connected != null, modifier = Modifier.fillMaxWidth().height(56.dp)) { Text("▶ Empezar", fontSize = 17.sp) }
    }
}

/** Desplegable con lo que se ensaya: toda la obra, unos compases o una frase. */
@Composable
private fun Rehearsal.BarsPicker() {
    var open by rememberSaveable { mutableStateOf(false) }
    val phrases = allPhrases
    val whole = fromBar == minBar && toBar == total
    val cur = phrases.indexOfFirst { it.fromBar == fromBar && it.toBar == toBar }
    val bars = if (fromBar == toBar) "compás $fromBar" else "compases $fromBar–$toBar"
    Box {
        FilterChip(selected = false, onClick = { open = true }, label = {
            Text((if (whole) "Toda la obra" else if (cur >= 0 && phrases.size > 1) "Frase ${cur + 1} · $bars" else bars.replaceFirstChar { it.uppercase() }) + " ▾") })
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            fun pick(from: Int, to: Int) { fromBar = from; toBar = to; open = false }
            MenuChoice("Toda la obra", if (total == 1) "1 compás" else "$total compases", whole) { pick(minBar, total) }
            Column(Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
                Text("Compases", fontWeight = FontWeight.Medium)
                BarStepper("del", fromBar, { fromBar = maxOf(minBar, fromBar - 1) }) { fromBar = minOf(total, fromBar + 1); if (toBar < fromBar) toBar = fromBar }
                BarStepper("al", toBar, { toBar = maxOf(fromBar, toBar - 1) }) { toBar = minOf(total, toBar + 1) }
                Row {
                    if (total > 4) TextButton(onClick = { toBar = minOf(total, fromBar + 3) }) { Text("4 compases") }
                    if (cur >= 0 && cur + 1 < phrases.size) TextButton(onClick = { toBar = phrases[cur + 1].toBar }) { Text("Unir con la frase siguiente") }
                }
            }
            if (phrases.size > 1) {
                Text("Frases (las detecta la app)", fontWeight = FontWeight.Medium, modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
                phrases.forEachIndexed { i, ph -> MenuChoice("Frase ${i + 1}", if (ph.fromBar == ph.toBar) "compás ${ph.fromBar}" else "compases ${ph.fromBar}–${ph.toBar}", i == cur) { pick(ph.fromBar, ph.toBar) } }
            }
        }
    }
}

@Composable
private fun BarStepper(label: String, value: Int, onLess: () -> Unit, onMore: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, modifier = Modifier.width(28.dp))
        OutlinedButton(onClick = onLess) { Text("−") }
        Text("$value", fontWeight = FontWeight.Bold, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.width(36.dp))
        OutlinedButton(onClick = onMore) { Text("+") }
    }
}

/** Desplegable con cómo se ensaya: esperando tus notas o al ritmo. */
@Composable
private fun Rehearsal.ModePicker() {
    var open by rememberSaveable { mutableStateOf(false) }
    Box {
        FilterChip(selected = false, onClick = { open = true }, label = { Text("${mode.etiqueta} ▾") })
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            for (m in PracticeMode.values()) MenuChoice(m.etiqueta, if (m == PracticeMode.WAIT) "la partitura avanza cuando tocas" else "un compás de cuenta y a tempo", mode == m) { mode = m; open = false }
        }
    }
}

@Composable
private fun MenuChoice(title: String, detail: String, selected: Boolean, onClick: () -> Unit) {
    DropdownMenuItem(onClick = onClick, trailingIcon = if (selected) ({ Text("✓", fontWeight = FontWeight.Bold, color = Navy) }) else null, text = {
        Column(Modifier.padding(vertical = 4.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = Color(0xFF5A6270))
        }
    })
}

/** Con el ensayo en marcha: qué tocar, aciertos, velocidad y «Parar ensayo». */
@Composable
internal fun Rehearsal.SessionCard() {
    SectionCard {
        val recentWrong = System.currentTimeMillis() - pr.lastWrongAt < 600
        if (paused) Text("⏸ EN PAUSA", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = BadRed)
        else Text(if (pr.running) pr.prompt else "Siguiente vuelta en un momento…", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = if (recentWrong) BadRed else Navy)
        Text("Aciertos ${pr.correct} · Fallos ${pr.wrong} · Vueltas ${if (guided && guideOn) guidedLoops else pr.loops}" + (pr.lastPercent?.let { " · Última: $it %" } ?: ""),
            style = MaterialTheme.typography.bodyMedium)
        if (guided && guideOn) {
            Text(if (task.stage == GuidedStage.JOIN) "Unión · compases ${task.fromBar}–${task.toBar}"
                else if (task.stage in listOf(GuidedStage.REVIEW, GuidedStage.SETTLE, GuidedStage.OTHER, GuidedStage.SECTION)) coach.label(task.stage)
                else "Frase ${task.phraseIndex + 1} de ${allPhrases.size} · ${coach.label(task.stage)}", fontWeight = FontWeight.Medium)
            Text("Compases ${task.fromBar}–${task.toBar} · tempo ${((if (task.atTempo) pr.speed else pr.waitSpeed) * 100).roundToInt()} %", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
            Text(coachMsg, style = MaterialTheme.typography.bodyMedium)
        } else Text("Compases $fromBar–$toBar · tempo ${((if (mode == PracticeMode.WAIT) pr.waitSpeed else pr.speed) * 100).roundToInt()} %", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
        // Velocidad en plena vuelta: esperando tus notas cambia al momento; al ritmo, desde la vuelta siguiente
        val waitingRound = if (guided && guideOn) !task.atTempo else mode == PracticeMode.WAIT
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            val sp = if (waitingRound) pr.waitSpeed else chosenSpeed ?: pr.speed
            fun change(v: Double) { if (waitingRound) adjustWait(v) else if (guided) chosenSpeed = v.coerceIn(0.2, 1.0) else pr.speed = v.coerceIn(0.3, 1.2) }
            Text("Velocidad", modifier = Modifier.weight(1f))
            OutlinedButton(onClick = { change(sp - 0.05) }) { Text("−") }
            Text("${(sp * 100).roundToInt()} %", fontWeight = FontWeight.Bold)
            OutlinedButton(onClick = { change(sp + 0.05) }) { Text("+") }
        }
        if (!waitingRound) Text("Al ritmo, el cambio vale desde la vuelta siguiente.", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
        if (paused) Text("El metrónomo y el acompañamiento están congelados y no analizo lo que tocas. Pulsa «Continuar» (abajo) para seguir desde el mismo punto.",
            style = MaterialTheme.typography.bodySmall)
        Button(onClick = { guideOn = false; guideRound = false; pr.stop(byButton = true) }, modifier = Modifier.fillMaxWidth()) { Text("■ Parar ensayo") }
    }
}
