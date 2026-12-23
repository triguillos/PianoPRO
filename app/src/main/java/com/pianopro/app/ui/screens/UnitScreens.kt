package com.pianopro.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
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
import com.pianopro.core.progress.Lessons
import com.pianopro.core.progress.Locks
import com.pianopro.core.progress.ProgressCalculator
import com.pianopro.core.progress.SessionPlanner
import com.pianopro.core.progress.SessionTask

/** Inicio del día (para la sesión de hoy). */
private fun startOfToday(): Long = java.util.Calendar.getInstance().apply {
    set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0); set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
}.timeInMillis

/** Abre lo que dice una tarea de la sesión (la pieza, la elección o la clase). */
private fun openTask(vm: MainViewModel, t: SessionTask) {
    val item = t.itemId?.let { vm.item(it) }
    when {
        t.kind == com.pianopro.core.progress.SessionKind.IMPROVISAR -> vm.go(Screen.Accompanist)
        t.kind == com.pianopro.core.progress.SessionKind.A_MEDIDA -> vm.go(Screen.PieceS(t.pieceId!!, MainViewModel.FUN_ITEM))
        item == null -> vm.go(Screen.UnitS(t.stepId))
        t.pieceId != null -> vm.go(Screen.PieceS(t.pieceId!!, item.id))
        else -> openItem(vm, item)
    }
}

/** Tarjeta de un elemento bloqueado: candado y qué falta. */
@Composable
private fun LockLine(reason: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Filled.Lock, "Bloqueado", tint = Color.Gray)
        Text(" $reason", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
    }
}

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
        val user = vm.store.currentUser
        val now = SessionPlanner.current(if (current != null && user != null)
            SessionPlanner.plan(user, c, System.currentTimeMillis(), startOfToday(), com.pianopro.app.ui.LastActivity.classSeen(user.id), vm.dailyStudy(c.id)) else emptyList())
        if (current != null) SectionCard(onClick = { vm.go(Screen.SessionS(c.id)) }, container = MaterialTheme.colorScheme.secondaryContainer) {
            Label("Sesión de hoy · unos ${c.dailyMinutes} minutos")
            Text("Unidad: ${current.step.title}", style = MaterialTheme.typography.titleMedium)
            if (now != null) Text("Sigues por: ${now.where} · ${now.title}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
            Row(verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Filled.PlayArrow, null, tint = Navy); Text("Empezar", color = Navy, fontWeight = FontWeight.Bold) }
        } else SectionCard {
            Text("¡Has terminado el curso! Sigue repasando tu repertorio o pasa al curso siguiente.")
            val path = com.pianopro.app.ui.LastActivity.schoolPath
            val nextId = path.getOrNull(path.indexOf(c.id) + 1).takeIf { c.id in path }
            nextId?.let { UnitCourses.course(it) }?.let { nc ->
                Button(onClick = { vm.go(Screen.UnitCourseS(nc.id)) }) { Text("Curso siguiente: " + com.pianopro.app.ui.LastActivity.shortTitle(nc.title)) }
            }
        }
        if (user != null && current != null) PlacementCard(vm, c, user)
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
        val locks = user?.let { Locks(it) }
        for (l in c.levels) {
            com.pianopro.app.ui.GroupTitle("Nivel ${l.number} · ${l.title}")
            Text(l.weeks, style = MaterialTheme.typography.bodySmall, color = Color.Gray)
            Text(l.goal, style = MaterialTheme.typography.bodySmall)
            for (u in l.units) {
                val st = calc.stepState(u.step)
                val lock = locks?.lessonLock(u.step)
                SectionCard(onClick = { vm.go(Screen.UnitS(u.id)) },
                    container = if (u == current) MaterialTheme.colorScheme.secondaryContainer else if (lock != null) Color(0xFFF2F2F2) else Color.White) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(UnitCourses.heading(u.step), style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        if (st.done) Icon(Icons.Filled.CheckCircle, "Completada", tint = OkGreen)
                        else if (u == current) Text("Ahora", color = Navy, fontWeight = FontWeight.Bold)
                        else if (lock != null) Icon(Icons.Filled.Lock, "Bloqueada", tint = Color.Gray)
                    }
                    Text(u.step.description, style = MaterialTheme.typography.bodySmall)
                    if (lock != null && u == c.units.getOrNull(c.units.indexOf(current) + 1)) LockLine("Se abre al terminar ${Lessons.article(current!!.step)} ${Lessons.label(current.step)}.")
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
    PScaffold(vm, UnitCourses.heading(u.step)) {
        lvl?.let { Label("${c.title} · Nivel ${it.number}: ${it.title}") }
        Text(u.step.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Navy)
        Progress(st.progress)
        Text("${(st.progress * 100).toInt()} % de la unidad" + if (st.done) " · ¡completada!" else "", style = MaterialTheme.typography.bodySmall)

        SectionCard {
            Label("Al terminar sabrás")
            for (g in lesson.goals) Text("• $g")
        }
        val voice = com.pianopro.app.ui.rememberVoice()
        Label("Clase")
        com.pianopro.app.ui.LessonVoiceBar(vm, voice, lesson)
        val figures = androidx.compose.runtime.remember(lesson) { com.pianopro.core.curriculum.TheoryFigures.forLesson(lesson) }
        lesson.sections.forEachIndexed { i, s -> SectionCard {
            com.pianopro.app.ui.SpokenTitle(vm, voice, s)
            Text(s.text)
            for (f in figures[i]) com.pianopro.app.ui.TheoryFigure(f.id)
        } }
        SectionCard(container = MaterialTheme.colorScheme.secondaryContainer) {
            Label("Cómo estudiarla")
            Text(lesson.practice)
        }
        Label("Para tocar")
        Text("Por orden: cada ejercicio se abre al superar el anterior (los opcionales, cuando quieras).", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
        val locks = vm.store.currentUser?.let { Locks(it) }
        st.items.forEachIndexed { i, its ->
            val item = its.item
            val lock = locks?.itemLock(item, u.step)
            SectionCard(onClick = { openItem(vm, item) }, container = if (lock != null) Color(0xFFF2F2F2) else Color.White) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Label("${i + 1}. ${item.kind.etiqueta}" + if (item.optional) " · opcional" else "")
                        Text(item.title, style = MaterialTheme.typography.titleSmall, color = if (lock != null) Color.Gray else Color.Unspecified)
                        item.note?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Color.Gray) }
                    }
                    if (its.done) Icon(Icons.Filled.CheckCircle, "Superado", tint = OkGreen)
                    else if (lock != null) Icon(Icons.Filled.Lock, "Bloqueado", tint = Color.Gray)
                    else GradeBadge(its.bestGrades.values.maxOrNull())
                }
                if (item.required > 1) Text("Superadas: ${its.passedPieces.size} de ${item.required}", style = MaterialTheme.typography.bodySmall)
                if (lock != null) LockLine(lock.reason)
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
            if (idx < c.units.lastIndex) {
                val nextLock = locks?.lessonLock(c.units[idx + 1].step)
                OutlinedButton(onClick = { vm.back(); vm.go(Screen.UnitS(c.units[idx + 1].id)) }, enabled = nextLock == null, modifier = Modifier.weight(1f)) {
                    if (nextLock != null) Icon(Icons.Filled.Lock, null)
                    Text("Unidad siguiente ▶")
                }
            }
        }
    }
}

/**
 * La sesión de hoy: el camino exacto que se va a abrir (el primer ejercicio sin superar y los siguientes, en el mismo orden
 * que la lección y que «Al siguiente»), y aparte el repaso de lo ya superado.
 */
@Composable
fun SessionScreen(vm: MainViewModel, courseId: String) {
    val data = vm.store.data.collectAsStateWithLifecycle().value
    com.pianopro.app.ui.LastActivity.version
    val user = data.currentUser ?: return
    val c = UnitCourses.course(courseId) ?: return
    val tasks = SessionPlanner.plan(user, c, System.currentTimeMillis(), startOfToday(), com.pianopro.app.ui.LastActivity.classSeen(user.id), vm.dailyStudy(c.id))
    val path = tasks.filter { !it.extra }
    val review = tasks.filter { it.must }
    val extras = tasks.filter { it.extra && !it.must }
    val now = SessionPlanner.current(tasks)
    PScaffold(vm, "Sesión de hoy") {
        val total = tasks.sumOf { it.minutes }
        val steps = review + path
        val done = steps.count { it.done }
        SectionCard(container = Navy) {
            Label(c.title, Gold)
            Text("Unos $total minutos", style = MaterialTheme.typography.titleLarge, color = Color.White, fontWeight = FontWeight.Bold)
            Progress(if (steps.isEmpty()) 1.0 else done.toDouble() / steps.size)
            Text("$done de ${steps.size} pasos hechos hoy", style = MaterialTheme.typography.bodySmall, color = Color(0xFFDCE3EE))
        }
        if (now != null) SectionCard(onClick = { openTask(vm, now) }, container = MaterialTheme.colorScheme.secondaryContainer) {
            Label("Sigues por")
            Text(now.where, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Navy)
            Text(now.title, style = MaterialTheme.typography.titleSmall)
            Row(verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Filled.PlayArrow, null, tint = Navy); Text(if (done == 0) "Empezar" else "Seguir", color = Navy, fontWeight = FontWeight.Bold) }
        } else if (path.isNotEmpty()) {
            val calc = ProgressCalculator(user)
            val next = calc.unitCourseNext(c)
            val item = next?.second
            SectionCard(onClick = item?.let { { openItem(vm, it) } }) {
                Text("Has hecho lo previsto para hoy. Puedes hacer lo de abajo, seguir ahora o dejarlo para mañana.")
                if (next != null) Text("Lo siguiente: ${Lessons.label(next.first)}, ejercicio ${Lessons.exerciseNumber(next.first, next.second)} · ${next.second.title}",
                    fontWeight = FontWeight.Bold, color = Navy)
            }
        }
        else SectionCard { Text("¡Has terminado el curso!") }
        if (review.isNotEmpty()) {
            com.pianopro.app.ui.GroupTitle("Primero, un repaso corto")
            Text("Cada día empieza por una pieza que ya superaste. Evalúala una vez, salga como salga, y sigue con lo nuevo.", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
            review.forEach { t -> TaskCard(vm, null, t, isNow = t == now, locked = false) }
            com.pianopro.app.ui.GroupTitle("Lo nuevo")
        }
        Text("Es el mismo orden de la unidad: cada paso se abre al superar el anterior, y al terminar uno el botón «Al siguiente» te lleva al siguiente de esta lista.",
            style = MaterialTheme.typography.bodySmall)
        path.forEachIndexed { i, t -> TaskCard(vm, i + 1, t, isNow = t == now, locked = !t.done && t != now) }
        if (extras.isNotEmpty()) {
            com.pianopro.app.ui.GroupTitle("Además, para hoy")
            Text("La técnica de siempre y un estudio para lo que más te cuesta. No bloquea nada: hazlo al principio para calentar o al final.", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
            extras.forEach { t -> TaskCard(vm, null, t, isNow = false, locked = false) }
        }
        OutlinedButton(onClick = { vm.go(Screen.UnitCourseS(c.id)) }, modifier = Modifier.fillMaxWidth()) { Text("Ver el curso completo") }
    }
}

@Composable
private fun TaskCard(vm: MainViewModel, n: Int?, t: SessionTask, isNow: Boolean, locked: Boolean) {
    SectionCard(onClick = { openTask(vm, t) }, container = when {
        t.done -> Color(0xFFEFF7EF)
        isNow -> MaterialTheme.colorScheme.secondaryContainer
        locked -> Color(0xFFF2F2F2)
        else -> Color.White
    }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Label((n?.let { "$it. " } ?: "") + "${t.label} · ${t.minutes} min" + if (t.where.isNotEmpty()) " · ${t.where}" else "")
                Text(t.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = if (locked) Color.Gray else Color.Unspecified)
                Text(t.detail, style = MaterialTheme.typography.bodySmall)
            }
            when {
                t.done -> Icon(Icons.Filled.CheckCircle, "Hecha", tint = OkGreen)
                isNow -> Text("Ahora", color = Navy, fontWeight = FontWeight.Bold)
                locked -> Icon(Icons.Filled.Lock, "Después", tint = Color.Gray)
            }
        }
    }
}
