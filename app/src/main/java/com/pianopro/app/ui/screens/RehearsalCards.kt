package com.pianopro.app.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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

/** Ensayo libre: mano, frases, compases y modo. */
@Composable
internal fun Rehearsal.FreeCard() {
    SectionCard {
        Label("Qué ensayas")
        if (twoHands) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (h in HandSelection.values()) FilterChip(selected = hand == h, onClick = { hand = h }, label = { Text(h.etiqueta) })
        }
        val phrases = remember(score) { com.pianopro.core.practice.PhraseFinder.find(score) }
        if (phrases.size > 1) {
            Text("Frases (las detecta la app)", fontWeight = FontWeight.Medium)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                phrases.forEachIndexed { i, ph ->
                    FilterChip(selected = fromBar == ph.fromBar && toBar == ph.toBar,
                        onClick = { fromBar = ph.fromBar; toBar = ph.toBar },
                        label = { Text("Frase ${i + 1} · c. ${ph.fromBar}–${ph.toBar}") })
                }
            }
            val cur = phrases.indexOfFirst { it.fromBar == fromBar && it.toBar == toBar }
            if (cur >= 0) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (cur + 1 < phrases.size) TextButton(onClick = { val n = phrases[cur + 1]; fromBar = n.fromBar; toBar = n.toBar }) { Text("Frase siguiente ›") }
                if (cur + 1 < phrases.size) TextButton(onClick = { val n = phrases[cur + 1]; toBar = n.toBar }) { Text("Unir con la siguiente") }
            }
        }
        Text("Compases", fontWeight = FontWeight.Medium)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("del")
            OutlinedButton(onClick = { fromBar = maxOf(minBar, fromBar - 1) }) { Text("−") }
            Text("$fromBar", fontWeight = FontWeight.Bold)
            OutlinedButton(onClick = { fromBar = minOf(total, fromBar + 1); if (toBar < fromBar) toBar = fromBar }) { Text("+") }
            Text("al")
            OutlinedButton(onClick = { toBar = maxOf(fromBar, toBar - 1) }) { Text("−") }
            Text("$toBar", fontWeight = FontWeight.Bold)
            OutlinedButton(onClick = { toBar = minOf(total, toBar + 1) }) { Text("+") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = { fromBar = minBar; toBar = total }) { Text("Toda la obra ($total)") }
            TextButton(onClick = { toBar = minOf(total, fromBar + 3) }) { Text("4 compases") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (m in PracticeMode.values()) FilterChip(selected = mode == m, onClick = { mode = m }, label = { Text(m.etiqueta) })
        }
        OutlinedButton(onClick = { fromBar = minBar; toBar = total; startFree() }, enabled = connected != null, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("▶ Ensayar la obra completa", fontSize = 16.sp) }
        Button(onClick = { startFree() }, enabled = connected != null, modifier = Modifier.fillMaxWidth().height(56.dp)) { Text("▶ Ensayar compases $fromBar–$toBar", fontSize = 17.sp) }
    }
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
