package com.pianopro.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pianopro.app.ui.Gold
import com.pianopro.app.ui.GradeBadge
import com.pianopro.app.ui.Label
import com.pianopro.app.ui.MainViewModel
import com.pianopro.app.ui.Navy
import com.pianopro.app.ui.OkGreen
import com.pianopro.app.ui.PScaffold
import com.pianopro.app.ui.Progress
import com.pianopro.app.ui.Screen
import com.pianopro.app.ui.SectionCard
import com.pianopro.core.curriculum.Item
import com.pianopro.core.curriculum.LessonAction
import com.pianopro.core.curriculum.UnitCourses
import com.pianopro.core.progress.SessionPlanner

/** Abre un elemento: si tiene una sola pieza, directamente la pieza; si hay que elegir, la pantalla de elección. */
private fun openItem(vm: MainViewModel, item: Item) {
    val single = item.options.singleOrNull()
    vm.go(if (single != null) Screen.PieceS(single.id, item.id) else Screen.ItemS(item.id))
}

/** Un curso por unidades: presentación, sesión de hoy y niveles con sus unidades. */
@Composable
fun UnitCourseScreen(vm: MainViewModel, courseId: String) {
    vm.store.data.collectAsStateWithLifecycle().value
    val calc = vm.calculator() ?: return
    val c = UnitCourses.course(courseId) ?: return
    val p = calc.unitCourseProgress(c)
    val current = calc.currentUnit(c)
    val short = com.pianopro.app.ui.LastActivity.shortTitle(c.title)
    PScaffold(vm, short) {
        SectionCard(container = Navy) {
            Label(if (short != c.title) "Escuela PianoPRO" else "Curso", Gold)
            Text(short, style = MaterialTheme.typography.titleLarge, color = Color.White, fontWeight = FontWeight.Bold)
            Text(c.subtitle, style = MaterialTheme.typography.bodyMedium, color = Color(0xFFDCE3EE))
            Progress(p)
            Text("${(p * 100).toInt()} % del curso · ${c.countLabel(calc.completedUnits(c))} · unos ${c.dailyMinutes} min al día",
                style = MaterialTheme.typography.bodySmall, color = Color(0xFFDCE3EE))
        }
        if (current != null) SectionCard(onClick = { vm.go(Screen.SessionS(c.id)) }, container = MaterialTheme.colorScheme.secondaryContainer) {
            Label("Sesión de hoy · unos ${c.dailyMinutes} minutos")
            Text("Unidad: ${current.step.title}", style = MaterialTheme.typography.titleMedium)
            Text("Clase, calentamiento, repaso y trabajo nuevo, en el orden de un profesor.", style = MaterialTheme.typography.bodySmall)
            Row(verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Filled.PlayArrow, null, tint = Navy); Text("Empezar", color = Navy, fontWeight = FontWeight.Bold) }
        } else SectionCard {
            Text("¡Has terminado el curso! Sigue repasando tu repertorio o pasa al curso siguiente.")
            val path = com.pianopro.app.ui.LastActivity.schoolPath
            val nextId = path.getOrNull(path.indexOf(c.id) + 1).takeIf { c.id in path }
            nextId?.let { UnitCourses.course(it) }?.let { nc ->
                Button(onClick = { vm.go(Screen.UnitCourseS(nc.id)) }) { Text("Curso siguiente: " + com.pianopro.app.ui.LastActivity.shortTitle(nc.title)) }
            }
        }
        // La presentación del curso, plegada para que la sesión de hoy y las unidades queden arriba
        var about by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
        SectionCard(onClick = { about = !about }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Sobre este curso", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Navy, modifier = Modifier.weight(1f))
                Text(if (about) "▴" else "▾", color = Navy)
            }
            if (about) {
                Text(c.description)
                Text(c.forWhom, style = MaterialTheme.typography.bodySmall, color = Color.Gray)
            } else Text(c.forWhom, style = MaterialTheme.typography.bodySmall, color = Color.Gray, maxLines = 2)
        }
        for (l in c.levels) {
            com.pianopro.app.ui.GroupTitle("Nivel ${l.number} · ${l.title}")
            Text(l.weeks, style = MaterialTheme.typography.bodySmall, color = Color.Gray)
            Text(l.goal, style = MaterialTheme.typography.bodySmall)
            for (u in l.units) {
                val st = calc.stepState(u.step)
                SectionCard(onClick = { vm.go(Screen.UnitS(u.id)) },
                    container = if (u == current) MaterialTheme.colorScheme.secondaryContainer else Color.White) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${u.step.number / 10}.${u.step.number % 10} · ${u.step.title}", style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        if (st.done) Icon(Icons.Filled.CheckCircle, "Completada", tint = OkGreen)
                        else if (u == current) Text("Ahora", color = Navy, fontWeight = FontWeight.Bold)
                    }
                    Text(u.step.description, style = MaterialTheme.typography.bodySmall)
                    Progress(st.progress)
                }
            }
        }
        Text("Material: ${c.sources}", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
    }
}

/** Una unidad: objetivos, la clase, cómo estudiarla, sus ejercicios y canciones, y la tarea creativa. */
@Composable
fun UnitScreen(vm: MainViewModel, stepId: String) {
    vm.store.data.collectAsStateWithLifecycle().value
    val calc = vm.calculator() ?: return
    val c = UnitCourses.courseOfStep(stepId) ?: return
    val u = c.unit(stepId) ?: return
    val lvl = c.levelOf(stepId)
    val st = calc.stepState(u.step)
    val lesson = u.lesson
    PScaffold(vm, "${u.step.number / 10}.${u.step.number % 10} · ${u.step.title}") {
        lvl?.let { Label("${c.title} · Nivel ${it.number}: ${it.title}") }
        Text(u.step.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Navy)
        Progress(st.progress)
        Text("${(st.progress * 100).toInt()} % de la unidad" + if (st.done) " · ¡completada!" else "", style = MaterialTheme.typography.bodySmall)

        SectionCard {
            Label("Al terminar sabrás")
            for (g in lesson.goals) Text("• $g")
        }
        Label("Clase")
        for (s in lesson.sections) SectionCard {
            Text(s.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Navy)
            Text(s.text)
        }
        SectionCard(container = MaterialTheme.colorScheme.secondaryContainer) {
            Label("Cómo estudiarla")
            Text(lesson.practice)
        }
        Label("Para tocar")
        for (its in st.items) {
            val item = its.item
            SectionCard(onClick = { openItem(vm, item) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Label(item.kind.etiqueta)
                        Text(item.title, style = MaterialTheme.typography.titleSmall)
                        item.note?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Color.Gray) }
                    }
                    if (its.done) Icon(Icons.Filled.CheckCircle, "Superado", tint = OkGreen)
                    else GradeBadge(its.bestGrades.values.maxOrNull())
                }
                if (item.required > 1) Text("Superadas: ${its.passedPieces.size} de ${item.required}", style = MaterialTheme.typography.bodySmall)
            }
        }
        lesson.creative?.let {
            SectionCard {
                Label("Para ir más allá (no se evalúa)")
                Text(it)
            }
        }
        if (lesson.action == LessonAction.ACOMPANADOR) Button(onClick = { vm.go(Screen.Accompanist) }, modifier = Modifier.fillMaxWidth()) { Text(LessonAction.ACOMPANADOR.label) }
        val idx = c.units.indexOf(u)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (idx > 0) OutlinedButton(onClick = { vm.back(); vm.go(Screen.UnitS(c.units[idx - 1].id)) }, modifier = Modifier.weight(1f)) { Text("◀ Unidad anterior") }
            if (idx < c.units.lastIndex) OutlinedButton(onClick = { vm.back(); vm.go(Screen.UnitS(c.units[idx + 1].id)) }, modifier = Modifier.weight(1f)) { Text("Unidad siguiente ▶") }
        }
    }
}

/** La sesión de hoy: lista de tareas en orden, con su tiempo y si ya están hechas hoy. */
@Composable
fun SessionScreen(vm: MainViewModel, courseId: String) {
    val data = vm.store.data.collectAsStateWithLifecycle().value
    val user = data.currentUser ?: return
    val c = UnitCourses.course(courseId) ?: return
    val now = System.currentTimeMillis()
    val startOfDay = java.util.Calendar.getInstance().apply {
        set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0); set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
    }.timeInMillis
    val tasks = SessionPlanner.plan(user, c, now, startOfDay)
    PScaffold(vm, "Sesión de hoy") {
        val total = tasks.sumOf { it.minutes }
        val done = tasks.count { it.done }
        SectionCard(container = Navy) {
            Label(c.title, Gold)
            Text("Unos $total minutos", style = MaterialTheme.typography.titleLarge, color = Color.White, fontWeight = FontWeight.Bold)
            Progress(if (tasks.isEmpty()) 1.0 else done.toDouble() / tasks.size)
            Text("$done de ${tasks.size} tareas hechas hoy", style = MaterialTheme.typography.bodySmall, color = Color(0xFFDCE3EE))
        }
        Text("Hazlas en este orden. Una tarea cuenta como hecha cuando evalúas esa pieza hoy (aunque no la superes): " +
            "lo que importa es practicar un poco cada día.", style = MaterialTheme.typography.bodySmall)
        if (tasks.isEmpty()) SectionCard { Text("¡Has terminado el curso y no tienes nada pendiente de repaso hoy!") }
        tasks.forEachIndexed { i, t ->
            SectionCard(onClick = {
                val item = t.itemId?.let { vm.item(it) }
                when {
                    t.kind == com.pianopro.core.progress.SessionKind.IMPROVISAR -> vm.go(Screen.Accompanist)
                    item == null -> vm.go(Screen.UnitS(t.stepId))
                    t.pieceId != null -> vm.go(Screen.PieceS(t.pieceId!!, item.id))
                    else -> openItem(vm, item)
                }
            }, container = if (t.done) Color(0xFFEFF7EF) else Color.White) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Label("${i + 1}. ${t.kind.label} · ${t.minutes} min")
                        Text(t.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(t.detail, style = MaterialTheme.typography.bodySmall)
                    }
                    if (t.done) Icon(Icons.Filled.CheckCircle, "Hecha", tint = OkGreen)
                }
            }
        }
        OutlinedButton(onClick = { vm.go(Screen.UnitCourseS(c.id)) }, modifier = Modifier.fillMaxWidth()) { Text("Ver el curso completo") }
    }
}
