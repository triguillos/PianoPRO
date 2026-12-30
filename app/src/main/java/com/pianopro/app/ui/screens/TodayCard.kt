package com.pianopro.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pianopro.app.ui.Label
import com.pianopro.app.ui.LastActivity
import com.pianopro.app.ui.MainViewModel
import com.pianopro.app.ui.Navy
import com.pianopro.app.ui.NextStep
import com.pianopro.app.ui.Screen
import com.pianopro.app.ui.SectionCard
import com.pianopro.app.ui.startOfToday
import com.pianopro.core.curriculum.UnitCourse
import com.pianopro.core.curriculum.UnitCourses
import com.pianopro.core.progress.HomeToday
import com.pianopro.core.progress.Lessons
import com.pianopro.core.progress.ProgressCalculator
import com.pianopro.core.progress.SessionPlanner
import com.pianopro.core.progress.SessionTask
import com.pianopro.core.progress.TodayRow
import com.pianopro.core.progress.UserProfile

/** Dorado claro: el de la app no se lee bien sobre azul marino en letra pequeña. */
private val GoldOnNavy = Color(0xFFE0B05A)
private val Soft = Color(0xFFDCE3EE)
private val Dim = Color(0xFFB9C6DA)

/** Curso o método de la tarjeta de hoy: el último que se ha usado o, si no se sabe, el último curso empezado. null = aún no hay ninguno. */
internal fun todayOwner(uid: String, calc: ProgressCalculator): String? =
    LastActivity.get(uid)?.let { LastActivity.owner(it.screen) } ?: UnitCourses.all.lastOrNull { calc.unitCourseStarted(it) }?.id

/**
 * El único botón para estudiar (Inicio y Métodos de enseñanza): la sesión de hoy del curso en el que está el alumno, con su lista,
 * y un botón que empieza, sigue por donde lo dejó o avanza si ya la ha terminado. Todo se abre dentro de la sesión, para que
 * «Al siguiente» siga su lista, repasos incluidos.
 */
@Composable
fun TodayCard(vm: MainViewModel) {
    val user = vm.store.data.collectAsStateWithLifecycle().value.currentUser ?: return
    LastActivity.version
    val calc = vm.calculator() ?: return
    val owner = todayOwner(user.id, calc) ?: return
    val c = UnitCourses.course(owner)
    if (c != null) SessionToday(vm, user, calc, c) else MethodToday(vm, user)
}

/** Los métodos cortos no tienen sesión diaria: se sigue por donde se dejó. */
@Composable
private fun MethodToday(vm: MainViewModel, user: UserProfile) {
    val last = LastActivity.get(user.id) ?: return
    val (where, what) = LastActivity.describe(last.screen) { id -> vm.piece(id)?.title }
    TodayFrame(where + " · " + LastActivity.whenLabel(last.time), what.ifBlank { where }, "Seguir", { vm.resume(last.screen) })
}

@Composable
private fun SessionToday(vm: MainViewModel, user: UserProfile, calc: ProgressCalculator, c: UnitCourse) {
    val tasks = sessionOf(vm, user, c)
    val name = LastActivity.shortTitle(c.title)
    val seeCourse = "Ver el curso (${(calc.unitCourseProgress(c) * 100).toInt()} %)" to { vm.go(Screen.UnitCourseS(c.id)) }
    if (tasks == null) { TodayFrame(name, "Sesión de hoy", null, {}, links = listOf(seeCourse)) { Text("Preparando la sesión…", color = Soft) }; return }
    val today = HomeToday.of(tasks, LastActivity.itemToday(user.id))
    val days = SessionPlanner.unitDays(user, c, System.currentTimeMillis(), startOfToday(), vm.dailyStudy(c.id), vm.sessionTimes(user))
    val label = listOfNotNull(name, days?.label).joinToString(" · ")
    fun open(t: SessionTask) { vm.go(Screen.SessionS(c.id)); openTask(vm, t) }
    val now = today.now
    val links = listOf("Ver la sesión entera" to { vm.go(Screen.SessionS(c.id)) }, seeCourse)
    if (now != null) {
        TodayFrame(label, "Sesión de hoy · " + if (today.begun) "te quedan ${today.minutesLeft} min" else "${today.minutes} min", today.button, { open(now) },
            second = today.skipTo?.let { t -> "Empezar por lo nuevo" to { open(t) } }, links = links) {
            val review = @Composable { if (today.review.isNotEmpty()) Rows(today.reviewTitle, today.review) }
            if (!today.reviewLast) review()
            if (today.fresh.isNotEmpty()) tasks.any { it.once }.let { rep -> Rows(if (rep) "Repaso" else "Lo nuevo", today.fresh, if (rep) "Volverá" else "Vuelve mañana") }
            if (today.reviewLast) review()
        }
        return
    }
    val next = calc.unitCourseNext(c)
    if (next == null) { TodayFrame(name, "¡Curso terminado!", "Ver el curso", seeCourse.second); return }
    val (step, item) = next
    // Una unidad sin empezar se abre por su clase, igual que en «Seguir avanzando» al acabar el día
    val started = step.id in LastActivity.classSeen(user.id) || user.history.any { it.itemId.startsWith(step.id + "-") } || user.reviews.any { it.stepId == step.id }
    TodayFrame(label, "✓ Sesión de hoy terminada", today.button, {
        vm.resume(if (started) NextStep.target(com.pianopro.core.curriculum.LessonNav.Next.NextItem(item)) ?: NextStep.lessonScreen(step) else NextStep.lessonScreen(step))
    }, links = links) {
        Text("Lo siguiente, otro día o ahora si te apetece", style = MaterialTheme.typography.bodySmall, color = Dim)
        Text(if (UnitCourses.isReview(step)) step.title else "${Lessons.label(step).replaceFirstChar { it.uppercase() }} · ${item.title}", color = Color.White, fontWeight = FontWeight.Medium)
    }
}

/** La tarjeta: a la izquierda la lista y a la derecha el botón; en una pantalla estrecha, el botón debajo. */
@Composable
private fun TodayFrame(
    label: String, title: String, button: String?, onButton: () -> Unit,
    second: Pair<String, () -> Unit>? = null, links: List<Pair<String, () -> Unit>> = emptyList(), content: (@Composable () -> Unit)? = null,
) = SectionCard(container = Navy) {
    Label(label, GoldOnNavy)
    Text(title, style = MaterialTheme.typography.headlineSmall, color = Color.White, fontWeight = FontWeight.Bold)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val wide = maxWidth >= 620.dp
        val list = @Composable { mod: Modifier -> Column(mod, verticalArrangement = Arrangement.spacedBy(2.dp)) { content?.invoke() } }
        val buttons = @Composable { mod: Modifier ->
            Column(mod, horizontalAlignment = Alignment.CenterHorizontally) {
                if (button != null) Button(onClick = onButton, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = GoldOnNavy, contentColor = Navy)) {
                    Icon(Icons.Filled.PlayArrow, null)
                    Text(" $button", fontSize = 17.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                second?.let { (text, go) -> TextButton(onClick = go) { Text(text, color = Color.White) } }
            }
        }
        if (wide) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(24.dp)) { list(Modifier.weight(1f)); buttons(Modifier.width(300.dp)) }
        else Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { list(Modifier); buttons(Modifier.fillMaxWidth()) }
    }
    if (links.isNotEmpty()) {
        HorizontalDivider(color = Color(0x2AFFFFFF))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            links.forEach { (text, go) -> TextButton(onClick = go, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp)) { Text("$text ›", color = Soft) } }
        }
    }
}

/** Cuántas líneas de cada grupo caben sin que la tarjeta se coma Inicio; el resto se ve en «Ver la sesión entera». */
private const val MAX_ROWS = 5

@Composable
private fun Rows(title: String, rows: List<TodayRow>, back: String = "Vuelve mañana") {
    Text(title, style = MaterialTheme.typography.bodySmall, color = Dim, modifier = Modifier.padding(top = 4.dp))
    // Con muchas, lo ya hecho deja sitio a lo que toca
    val from = (rows.indexOfFirst { it.state == TodayRow.State.AHORA } - 1).coerceIn(0, maxOf(0, rows.size - MAX_ROWS))
    val shown = rows.drop(from).take(MAX_ROWS)
    shown.forEach { r ->
        val now = r.state == TodayRow.State.AHORA
        val open = now || r.state == TodayRow.State.DESPUES
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(if (now) Color(0x1CFFFFFF) else Color.Transparent).padding(horizontal = 8.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            when {
                now -> Icon(Icons.Filled.PlayArrow, "Ahora", tint = GoldOnNavy, modifier = Modifier.width(20.dp))
                open -> Text("•", color = GoldOnNavy, textAlign = TextAlign.Center, modifier = Modifier.width(20.dp))
                else -> Icon(Icons.Filled.Check, "Hecha", tint = GoldOnNavy, modifier = Modifier.width(20.dp))
            }
            Text(r.title, color = if (open) Color.White else Dim, fontWeight = if (now) FontWeight.Bold else FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Text(when (r.state) { TodayRow.State.NO_SALIO -> back; TodayRow.State.REPOSA -> "Reposando"; TodayRow.State.HECHA -> ""; else -> "${r.minutes} min" }, color = Dim, style = MaterialTheme.typography.bodyMedium)
        }
    }
    if (rows.size > shown.size) Text("y ${rows.size - shown.size} más", color = Dim, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(start = 36.dp))
}
