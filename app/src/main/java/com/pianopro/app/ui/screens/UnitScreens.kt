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
import com.pianopro.app.ui.startOfToday
import com.pianopro.core.curriculum.Item
import com.pianopro.core.curriculum.LessonAction
import com.pianopro.core.curriculum.UnitCourses
import com.pianopro.core.progress.Lessons
import com.pianopro.core.progress.Locks
import com.pianopro.core.progress.ProgressCalculator
import com.pianopro.core.progress.SessionPlanner
import com.pianopro.core.progress.SessionTask

/** La sesión de hoy con el tiempo de este alumno; null mientras se miran las partituras (un momento, la primera vez). */
@Composable
internal fun sessionOf(vm: MainViewModel, user: com.pianopro.core.progress.UserProfile, c: com.pianopro.core.curriculum.UnitCourse): List<SessionTask>? {
    var ready by androidx.compose.runtime.remember(user.id, c.id) { androidx.compose.runtime.mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(user.id, c.id, user.history.size, user.reviews.size, startOfToday()) { vm.measurePieces(c); ready = true }
    if (!ready) return null
    return SessionPlanner.plan(user, c, System.currentTimeMillis(), startOfToday(), com.pianopro.app.ui.LastActivity.classSeen(user.id), vm.dailyStudy(c.id), vm.sessionTimes(user))
}

/** Abre lo que dice una tarea de la sesión (la pieza, la elección o la clase). */
internal fun openTask(vm: MainViewModel, t: SessionTask) {
    val item = t.itemId?.let { vm.item(it) }
    when {
        t.kind == com.pianopro.core.progress.SessionKind.IMPROVISAR -> vm.go(Screen.Accompanist)
        t.kind == com.pianopro.core.progress.SessionKind.A_MEDIDA -> vm.openStudy(t.pieceId!!)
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
        val today = user?.let { sessionOf(vm, it, c) }
        val now = today?.let { SessionPlanner.current(it, com.pianopro.app.ui.LastActivity.itemToday(user.id)) }
        if (current != null) SectionCard(onClick = { vm.go(Screen.SessionS(c.id)) }, container = MaterialTheme.colorScheme.secondaryContainer) {
            Label("Sesión de hoy" + (today?.let { " · unos ${SessionPlanner.minutes(it)} minutos" } ?: ""))
            Text((if (current.isReview) "" else "Unidad: ") + current.step.title, style = MaterialTheme.typography.titleMedium)
            if (now != null) Text("Sigues por: ${now.where} · ${now.title}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
            Row(verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Filled.PlayArrow, null, tint = Navy); Text("Empezar", color = Navy, fontWeight = FontWeight.Bold) }
        } else SectionCard {
            Text("¡Has terminado el curso! Sigue repasando tu repertorio o pasa al curso siguiente.")
            val path = com.pianopro.app.ui.LastActivity.schoolPath
            val nextId = path.getOrNull(path.indexOf(c.id) + 1).takeIf { c.id in path }
            nextId?.let { UnitCourses.course(it) }?.let { nc ->
                Button(onClick = { vm.go(Screen.UnitCourseS(nc.id)) }) { Text("Curso siguiente: " + com.pianopro.app.ui.LastActivity.shortTitle(nc.title)) }
            }
            // Mientras no se empiece el curso siguiente (que ya trae estos repasos), se siguen haciendo desde aquí
            if (now != null) OutlinedButton(onClick = { vm.go(Screen.SessionS(c.id)) }) { Text("Repaso de hoy: ${now.title}") }
        }
        if (user != null) SettledCard(user, c)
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

/** La clase de una unidad: sus apartados, que se pueden escuchar, los dibujos y cómo estudiarla. */
@Composable
internal fun LessonClass(vm: MainViewModel, lesson: com.pianopro.core.curriculum.Lesson) {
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
        Text(if (u.isReview) (if (st.done) "¡Repaso completado!" else st.items.first().let { "${it.passedPieces.size} de ${it.required} días hechos" })
            else "${(st.progress * 100).toInt()} % de la unidad" + if (st.done) " · ¡completada!" else "", style = MaterialTheme.typography.bodySmall)

        SectionCard {
            Label(if (u.isReview) "Para qué sirve" else "Al terminar sabrás")
            for (g in lesson.goals) Text("• $g")
        }
        if (u.isReview) ReviewDays(vm, stepId)
        LessonClass(vm, lesson)
        if (!u.isReview) Label("Para tocar")
        if (!u.isReview) Text("Por orden: cada ejercicio se abre al superar el anterior (los opcionales, cuando quieras). Si no puedes seguir con uno, ábrelo y aplázalo.", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
        val locks = vm.store.currentUser?.let { Locks(it) }
        if (!u.isReview) st.items.forEachIndexed { i, its ->
            val item = its.item
            val lock = locks?.itemLock(item, u.step)
            SectionCard(onClick = { openItem(vm, item) }, container = if (lock != null) Color(0xFFF2F2F2) else Color.White) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Label("${i + 1}. ${item.kind.etiqueta}" + if (item.optional) " · opcional" else "")
                        Text(item.title, style = MaterialTheme.typography.titleSmall, color = if (lock != null) Color.Gray else Color.Unspecified)
                        item.note?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Color.Gray) }
                        if (!item.optional) item.options.firstOrNull()?.aviso?.let { Text("ℹ️ $it", style = MaterialTheme.typography.bodySmall) }
                    }
                    if (its.done) Icon(Icons.Filled.CheckCircle, "Superado", tint = OkGreen)
                    else if (lock != null) Icon(Icons.Filled.Lock, "Bloqueado", tint = Color.Gray)
                    else if (locks?.resting(its) == true) Text("Reposando", color = Color(0xFF7A4E00), fontWeight = FontWeight.Bold)
                    else if (locks?.waiting(its) != null) com.pianopro.app.ui.WaitingBadge()
                    else GradeBadge(its.bestGrades.values.maxOrNull())
                }
                if (item.required > 1) Text("Superadas: ${its.passedPieces.size} de ${item.required}", style = MaterialTheme.typography.bodySmall)
                if (lock != null) LockLine(lock.reason)
                locks?.waiting(its)?.let { com.pianopro.app.ui.WaitingLine(it) }
            }
        }
        lesson.after?.let {
            SectionCard {
                Label("Y después")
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
    val tasks = sessionOf(vm, user, c)
    if (tasks == null) { PScaffold(vm, "Sesión de hoy") { Text("Preparando la sesión…") }; return }
    val path = tasks.filter { !it.extra }
    val review = tasks.filter { it.must }
    val warmup = tasks.filter { it.kind == com.pianopro.core.progress.SessionKind.RUTINA }
    val extras = tasks.filter { it.extra && !it.must && it !in warmup }
    val now = SessionPlanner.current(tasks, com.pianopro.app.ui.LastActivity.itemToday(user.id))
    val days = SessionPlanner.unitDays(user, c, System.currentTimeMillis(), startOfToday(), vm.dailyStudy(c.id), vm.sessionTimes(user))
    PScaffold(vm, "Sesión de hoy") {
        val optional = SessionPlanner.optionalMinutes(tasks)
        val steps = review + path
        val done = steps.count { it.done || it.resting }
        // Lo estudiado hoy de verdad, según el reloj de la app
        val real = user.practice.filter { it.start >= startOfToday() && !com.pianopro.core.progress.PracticeTime.isFun(it.pieceId) }.sumOf { it.seconds } / 60
        SectionCard(container = Navy) {
            Label(c.title, Gold)
            Text("Unos ${SessionPlanner.minutes(tasks)} minutos", style = MaterialTheme.typography.titleLarge, color = Color.White, fontWeight = FontWeight.Bold)
            // Una unidad suele durar varios días: aquí se ve por cuál va
            if (optional > 0) Text("Y unos $optional más con lo opcional", style = MaterialTheme.typography.bodySmall, color = Color(0xFFDCE3EE))
            days?.let { Text(it.label, style = MaterialTheme.typography.titleSmall, color = Color.White) }
            Progress(if (steps.isEmpty()) 1.0 else done.toDouble() / steps.size)
            Text("$done de ${steps.size} pasos hechos hoy" + if (real > 0) " · llevas $real min de estudio" else "", style = MaterialTheme.typography.bodySmall, color = Color(0xFFDCE3EE))
        }
        if (now != null && vm.midi.connected.collectAsStateWithLifecycle().value == null) SectionCard {
            Text("Conecta el piano para la sesión de hoy", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text("Hace falta para ensayar y evaluar. Si ahora no lo tienes a mano, puedes leer la clase, aprender una obra con el Tutor o repasar en «Sin piano».", style = MaterialTheme.typography.bodySmall)
            OutlinedButton(onClick = { vm.go(Screen.Away) }) { Text("Ir a «Sin piano»") }
        }
        if (now != null) SectionCard(onClick = { openTask(vm, now) }, container = MaterialTheme.colorScheme.secondaryContainer) {
            Label("Sigues por")
            Text(now.where.replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Navy)
            Text(now.title, style = MaterialTheme.typography.titleSmall)
            Row(verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Filled.PlayArrow, null, tint = Navy); Text(if (done == 0) "Empezar" else "Seguir", color = Navy, fontWeight = FontWeight.Bold) }
        } else if (path.isNotEmpty()) {
            val calc = ProgressCalculator(user)
            val next = calc.unitCourseNext(c)
            val item = next?.second
            SectionCard(onClick = item?.let { { openItem(vm, it) } }) {
                Text("Sesión de hoy terminada", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Navy)
                val advice = com.pianopro.core.progress.DayEnd.advice(user, c, tasks, startOfToday())
                Text(advice.text)
                advice.repeat?.let { (i, pid) -> Button(onClick = { vm.go(Screen.PieceS(pid, i.id)) }) { Text("Repetir «${advice.repeatTitle}»") } }
                if (next != null) Text(if (UnitCourses.isReview(next.first)) "Lo siguiente: ${next.first.title}" else "Lo siguiente: ${Lessons.label(next.first)}, ejercicio ${Lessons.exerciseNumber(next.first, next.second)} · ${next.second.title}",
                    fontWeight = FontWeight.Bold, color = Navy)
            }
        }
        else SectionCard { Text("¡Has terminado el curso!") }
        if (warmup.isNotEmpty()) {
            com.pianopro.app.ui.GroupTitle("Para calentar")
            warmup.forEach { t -> TaskCard(vm, null, t, isNow = false, locked = false) }
        }
        // Igual que en Inicio: si se ha empezado por lo nuevo, el repaso que falta va detrás
        val home = com.pianopro.core.progress.HomeToday.of(tasks, com.pianopro.app.ui.LastActivity.itemToday(user.id))
        val reviews = @Composable { if (review.isNotEmpty()) {
            com.pianopro.app.ui.GroupTitle(home.reviewTitle)
            Text("Obras que ya superaste, para ver si de verdad han quedado. Evalúa cada una una vez, sin ensayarla antes y salga como salga" + (if (home.reviewLast) ". " else ", y sigue con lo nuevo. ") +
                "Vuelven al día siguiente, a los 3 días y a la semana; si alguna no sale, vuelve mañana.", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
            review.forEach { t -> TaskCard(vm, null, t, isNow = t == now, locked = false) }
        } }
        if (!home.reviewLast) reviews()
        val reviewing = path.any { it.once }
        if (reviewing) com.pianopro.app.ui.GroupTitle(days?.unit?.title ?: "Repaso")
        else if (review.isNotEmpty() || warmup.isNotEmpty()) com.pianopro.app.ui.GroupTitle("Lo nuevo")
        Text(if (reviewing) "Toca cada cosa entera y evalúala una vez, salga como salga. No hay nota de examen: el día está hecho cuando has pasado por todo. Puedes cambiar el orden."
            else "Es el mismo orden de la unidad: cada paso se abre al superar el anterior, y al terminar uno el botón «Al siguiente» te lleva a lo siguiente de esta lista.",
            style = MaterialTheme.typography.bodySmall)
        path.forEachIndexed { i, t -> TaskCard(vm, i + 1, t, isNow = t == now, locked = !t.once && !t.done && !t.resting && t != now) }
        if (home.reviewLast) reviews()
        val waiting = extras.filter { it.kind == com.pianopro.core.progress.SessionKind.APLAZADO }
        if (waiting.isNotEmpty()) {
            com.pianopro.app.ui.GroupTitle("Lo que tienes pendiente")
            Text("Ejercicios que aplazaste. Prueba alguno si te queda tiempo.", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
            waiting.forEach { t -> TaskCard(vm, null, t, isNow = false, locked = false) }
        }
        if (extras.size > waiting.size) {
            com.pianopro.app.ui.GroupTitle("Además, para hoy")
            Text("Opcional: hazlo si te queda tiempo. No bloquea nada.", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
            extras.filter { it.kind != com.pianopro.core.progress.SessionKind.APLAZADO }.forEach { t -> TaskCard(vm, null, t, isNow = false, locked = false) }
        }
        StudiesLink(vm)
        OutlinedButton(onClick = { vm.go(Screen.UnitCourseS(c.id)) }, modifier = Modifier.fillMaxWidth()) { Text("Ver el curso completo") }
    }
}

/** Cuántas obras del curso, además de superadas, siguen saliendo días después. */
@Composable
private fun SettledCard(user: com.pianopro.core.progress.UserProfile, c: com.pianopro.core.curriculum.UnitCourse) {
    val here = c.units.map { it.id }.toSet()
    val works = com.pianopro.core.progress.Retention.of(user, c, startOfToday()).filter { it.unitId in here }
    if (works.isEmpty()) return
    val ok = works.count { it.settled }
    SectionCard {
        Text("Obras asentadas: $ok de ${works.size}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Navy)
        Progress(ok.toDouble() / works.size)
        Text("Una obra superada queda asentada cuando vuelve a salir a la primera tres días distintos, el último pasada una semana. Es aparte de superarla: no bloquea nada.",
            style = MaterialTheme.typography.bodySmall, color = Color.Gray)
    }
}

@Composable
private fun TaskCard(vm: MainViewModel, n: Int?, t: SessionTask, isNow: Boolean, locked: Boolean) {
    SectionCard(onClick = { openTask(vm, t) }, container = when {
        t.failed -> Color(0xFFFFF3E0)
        t.done -> Color(0xFFEFF7EF)
        t.resting -> Color(0xFFFFF1D6)
        isNow -> MaterialTheme.colorScheme.secondaryContainer
        locked -> Color(0xFFF2F2F2)
        else -> Color.White
    }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Label((n?.let { "$it. " } ?: "") + "${t.label} · ${t.minutes} min" + if (t.where.isNotEmpty()) " · ${t.where}" else "")
                Text(t.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = if (locked) Color.Gray else Color.Unspecified)
                Text(if (t.failed && t.once) "Hoy no ha salido. No pasa nada: volverá en otro repaso." else if (t.failed) "Hoy no ha salido a la primera. Mañana vuelve a intentarlo." else t.detail, style = MaterialTheme.typography.bodySmall)
            }
            when {
                t.failed -> Text(if (t.once) "Volverá" else "Vuelve mañana", color = Color(0xFFB45309), fontWeight = FontWeight.Bold)
                t.done -> Icon(Icons.Filled.CheckCircle, "Hecha", tint = OkGreen)
                t.resting -> Text("Reposando", color = Color(0xFF7A4E00), fontWeight = FontWeight.Bold)
                isNow -> Text("Ahora", color = Navy, fontWeight = FontWeight.Bold)
                locked -> Icon(Icons.Filled.Lock, "Después", tint = Color.Gray)
            }
        }
    }
}
