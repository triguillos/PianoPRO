package com.pianopro.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pianopro.app.ui.Label
import com.pianopro.app.ui.MainViewModel
import com.pianopro.app.ui.Navy
import com.pianopro.app.ui.OkGreen
import com.pianopro.app.ui.PScaffold
import com.pianopro.app.ui.Progress
import com.pianopro.app.ui.Screen
import com.pianopro.app.ui.SectionCard
import com.pianopro.app.ui.startOfToday
import com.pianopro.core.curriculum.Step
import com.pianopro.core.progress.Locks
import com.pianopro.core.progress.ProgressCalculator
import com.pianopro.core.progress.ReviewDayView
import com.pianopro.core.progress.ReviewLine
import com.pianopro.core.progress.Reviews

/** Un repaso abierto desde «Al siguiente» o desde la lista del curso: solo sus días. */
@Composable
internal fun ReviewScreen(vm: MainViewModel, step: Step) {
    val user = vm.store.data.collectAsStateWithLifecycle().value.currentUser ?: return
    val st = ProgressCalculator(user).stepState(step)
    PScaffold(vm, step.title) {
        Text(step.description)
        Progress(st.progress)
        ReviewDays(vm, step.id)
    }
}

/** Los días de un repaso: lo que toca hoy, con lo que ya se ha tocado, y los días hechos. */
@Composable
internal fun ReviewDays(vm: MainViewModel, stepId: String) {
    val user = vm.store.data.collectAsStateWithLifecycle().value.currentUser ?: return
    val rev = remember(user, stepId) { Reviews.of(user, stepId) } ?: return
    val step = com.pianopro.core.curriculum.UnitCourses.unit(stepId)!!.step
    val locks = remember(user) { Locks(user) }
    val lock = locks.lessonLock(step)
    if (lock != null) {
        SectionCard(container = Color(0xFFF2F2F2)) { Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Lock, "Bloqueado", tint = Color.Gray); Text(" " + lock.reason, color = Color.Gray)
        } }
        return
    }
    val today = startOfToday()
    val done = locks.passable(step)
    val day = rev.today(today)?.takeIf { it.started || !done }
    if (day != null) {
        val ready = day.started || rev.ready(today)
        val left = day.lines.count { !it.done }
        // El botón, delante de la lista: en la tablet en horizontal, debajo no se vería
        if (!ready) {
            Text("Puedes empezarlo ahora o dejarlo para mañana, que descansado se nota mejor lo que ha quedado.", style = MaterialTheme.typography.bodySmall)
            Button(onClick = { vm.store.startReview(stepId) }, modifier = Modifier.fillMaxWidth()) { Text("Empezar el repaso") }
        } else if (day.done && !done) {
            Text("El día ${day.n + 1} te espera mañana en la sesión de hoy" + (if (day.n + 1 > rev.base) ", solo con lo que no ha salido." else "."), style = MaterialTheme.typography.bodySmall)
            Button(onClick = { vm.store.startReview(stepId) }, modifier = Modifier.fillMaxWidth()) { Text("Adelantar el día ${day.n + 1}") }
        }
        DayCard(vm, day, "Día ${day.n} de ${maxOf(day.n, rev.needed)} · " + when {
            left == 0 -> "hecho"
            day.started -> if (left == 1) "te queda una cosa" else "te quedan $left cosas"
            else -> "${day.lines.size} cosas"
        }) { l ->
            // Tocar una pieza de un día sin empezar también lo empieza
            if (!ready) vm.store.startReview(stepId)
            vm.go(Screen.PieceS(l.piece.id, l.item.id))
        }
    }
    if (done) Text("Repaso completado. Lo que no haya salido volverá en tus repasos de cada día.", fontWeight = FontWeight.Bold, color = Navy)
    rev.days.asReversed().filter { it.n != day?.n }.forEach { d -> DayCard(vm, rev.view(d), "Día ${d.n} · hecho") { l -> vm.go(Screen.PieceS(l.piece.id, l.item.id)) } }
}

@Composable
private fun DayCard(vm: MainViewModel, day: ReviewDayView, title: String, onOpen: (ReviewLine) -> Unit) = SectionCard {
    Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Navy)
    val next = day.next
    if (!day.done) Text("Evalúa cada una una vez, salga como salga.", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
    for (l in day.lines) LineRow(l, now = l == next) { onOpen(l) }
}

@Composable
private fun LineRow(l: ReviewLine, now: Boolean, onClick: () -> Unit) {
    Row(Modifier.clickable(onClick = onClick).fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            val unit = com.pianopro.core.curriculum.LessonNav.stepOfItem(l.item.id)?.let { com.pianopro.core.progress.Lessons.label(it) }
            Label(listOfNotNull(if (l.pick.fresh) "Algo nuevo" else null, l.item.kind.etiqueta, unit).joinToString(" · "))
            Text(l.title, fontWeight = if (now) FontWeight.Bold else FontWeight.Normal)
        }
        when {
            l.held == false -> Text("Volverá", color = Color(0xFFB45309), fontWeight = FontWeight.Bold)
            l.done -> Icon(Icons.Filled.CheckCircle, "Hecha", tint = OkGreen)
            now -> Icon(Icons.Filled.PlayArrow, "Ahora", tint = Navy)
        }
    }
}
