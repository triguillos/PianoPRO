package com.pianopro.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pianopro.app.ui.Gold
import com.pianopro.app.ui.GroupTitle
import com.pianopro.app.ui.Label
import com.pianopro.app.ui.LastActivity
import com.pianopro.app.ui.MainViewModel
import com.pianopro.app.ui.Navy
import com.pianopro.app.ui.OkGreen
import com.pianopro.app.ui.PScaffold
import com.pianopro.app.ui.Progress
import com.pianopro.app.ui.ResumeCard
import com.pianopro.app.ui.Screen
import com.pianopro.app.ui.SectionCard
import com.pianopro.core.curriculum.MethodsData
import com.pianopro.core.curriculum.UnitCourses
import com.pianopro.core.progress.ProgressCalculator

/** Reparte [count] tarjetas en filas de igual altura: 1 columna en el móvil en vertical y más cuanto más ancha es la pantalla. */
@Composable
internal fun CardGrid(count: Int, minWidth: Dp = 300.dp, maxCols: Int = 3, card: @Composable (Int, Modifier) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val cols = (maxWidth / minWidth).toInt().coerceIn(1, maxCols).coerceAtMost(maxOf(1, count))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            for (row in (0 until count).chunked(cols)) Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                for (i in row) card(i, Modifier.weight(1f).fillMaxHeight())
                repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** Estado de un curso o método para el alumno: «Nuevo», «En curso» o «Completado». */
private enum class PathState(val label: String) { NUEVO("Nuevo"), EN_CURSO("En curso"), HECHO("Completado") }

/** Tarjeta de un camino de estudio (curso o método), con su icono, explicación y progreso. */
@Composable
private fun PathCard(
    modifier: Modifier, icon: String, title: String, subtitle: String, detail: String?,
    progress: Double?, state: PathState, current: Boolean = false, onClick: () -> Unit,
) {
    Card(onClick = onClick, modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = if (current) MaterialTheme.colorScheme.secondaryContainer else Color.White),
        elevation = CardDefaults.cardElevation(1.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.size(44.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
                    Text(icon, fontSize = if (icon.length > 3) 15.sp else 22.sp, fontWeight = FontWeight.Bold, color = Navy)
                }
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Navy, modifier = Modifier.weight(1f))
                when (state) {
                    PathState.HECHO -> Icon(Icons.Filled.CheckCircle, "Completado", tint = OkGreen)
                    PathState.EN_CURSO -> StateChip(if (current) "Ahora" else state.label)
                    PathState.NUEVO -> {}
                }
            }
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
            detail?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Color(0xFF5A6270)) }
            Spacer(Modifier.weight(1f))
            if (progress != null && state != PathState.NUEVO) {
                Progress(progress)
                Text("${(progress * 100).toInt()} % completado", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun StateChip(text: String) {
    Box(Modifier.clip(RoundedCornerShape(8.dp)).background(Navy).padding(horizontal = 8.dp, vertical = 2.dp)) {
        Text(text, color = Color.White, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
    }
}

private fun unitState(calc: ProgressCalculator, id: String): PathState {
    val c = UnitCourses.course(id) ?: return PathState.NUEVO
    return when {
        calc.currentUnit(c) == null -> PathState.HECHO
        calc.unitCourseStarted(c) -> PathState.EN_CURSO
        else -> PathState.NUEVO
    }
}

/** Curso de la Escuela en el que está el alumno: el de su última actividad o, si no, el último que ha empezado. */
private fun currentSchoolCourse(vm: MainViewModel, calc: ProgressCalculator): String? {
    val last = LastActivity.get(vm.store.currentUser?.id)?.let { LastActivity.owner(it.screen) }
    if (last != null && last in LastActivity.schoolPath) return last
    return LastActivity.schoolPath.lastOrNull { unitState(calc, it) == PathState.EN_CURSO }
}

@Composable
private fun StartOption(answer: String, where: String, onClick: () -> Unit) = SectionCard(onClick = onClick) {
    Text(answer, fontWeight = FontWeight.Bold, color = Navy)
    Text(where, style = MaterialTheme.typography.bodySmall, color = Color(0xFF5A6270))
}

/** «Métodos de enseñanza»: Iniciación, Piano moderno y Conservatorio (con sus 10 cursos), y los métodos complementarios. */
@Composable
fun MethodsScreen(vm: MainViewModel) {
    vm.store.data.collectAsStateWithLifecycle().value
    LastActivity.version
    val calc = vm.calculator() ?: return
    PScaffold(vm, "Métodos de enseñanza") {
        ResumeCard(vm)
        // A quien no ha empezado nada se le aconseja por dónde
        if (vm.store.currentUser?.let { it.placedUnits.values.none { n -> n > 0 } && it.placement.isEmpty() } == true &&
            UnitCourses.all.none { calc.unitCourseStarted(it) } && MethodsData.methods.none { calc.methodStarted(it) })
            SectionCard(container = MaterialTheme.colorScheme.secondaryContainer) {
                Text("¿Has tocado antes?", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Navy)
                StartOption("Nunca he tocado", "Iniciación: desde cero, con lectura y técnica") { vm.go(Screen.UnitCourseS("esc")) }
                StartOption("Quiero tocar canciones con acordes", "Piano moderno: para adultos con poco tiempo") { vm.go(Screen.UnitCourseS("pop")) }
                StartOption("Ya sé tocar", "Elige tu curso del Conservatorio: con su prueba de nivel te saltas lo que ya dominas") { vm.go(Screen.Conservatory) }
            }
        Text("Elige un camino. Cada curso tiene su sesión de cada día, sus unidades y sus exámenes; puedes llevar varios a la vez " +
            "y lo que superes en uno cuenta también en los demás.", style = MaterialTheme.typography.bodyMedium)
        val esc = UnitCourses.course("esc")
        val pop = UnitCourses.course("pop")
        val cons = LastActivity.conservatory.mapNotNull { UnitCourses.course(it) }
        val consStarted = cons.filter { calc.unitCourseStarted(it) }
        val consState = when {
            cons.isNotEmpty() && cons.all { calc.currentUnit(it) == null } -> PathState.HECHO
            consStarted.isNotEmpty() -> PathState.EN_CURSO
            else -> PathState.NUEVO
        }
        val consNow = currentSchoolCourse(vm, calc)?.takeIf { it in LastActivity.conservatory }?.let { UnitCourses.course(it) }
        CardGrid(3, minWidth = 260.dp) { i, mod ->
            when (i) {
                0 -> if (esc != null) PathCard(mod, "🌱", "Iniciación", "El curso preparatorio del conservatorio, desde cero: lectura, técnica, oído y tus primeras obras.",
                    "Unos ${esc.dailyMinutes} min al día · ${esc.countLabel()}", calc.unitCourseProgress(esc), unitState(calc, esc.id)) { vm.go(Screen.UnitCourseS(esc.id)) }
                1 -> if (pop != null) PathCard(mod, "🎸", "Piano moderno", "Para adultos con poco tiempo: acordes, cifrado americano y canciones con la banda de la app.",
                    "Unos ${pop.dailyMinutes} min al día · ${pop.countLabel()}", calc.unitCourseProgress(pop), unitState(calc, pop.id)) { vm.go(Screen.UnitCourseS(pop.id)) }
                else -> PathCard(mod, "🎓", "Conservatorio", "Los 10 cursos del plan oficial: 4 de Enseñanzas Básicas y 6 de Enseñanzas Profesionales, hasta la prueba de acceso al Superior.",
                    consNow?.let { "Ahora: " + LastActivity.shortTitle(it.title) } ?: "De 30 minutos a 2 horas al día, según el curso",
                    consNow?.let { calc.unitCourseProgress(it) }, if (consNow == null && consState == PathState.EN_CURSO) PathState.NUEVO else consState) { vm.go(Screen.Conservatory) }
            }
        }
        val extra = MethodsData.visible
        if (extra.isNotEmpty()) {
            GroupTitle("Métodos complementarios")
            Text("Recorridos cortos por lecciones, sin exámenes, para reforzar o como complemento.", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
            CardGrid(extra.size, minWidth = 300.dp, maxCols = 2) { i, mod ->
                val m = extra[i]
                val done = calc.completedLessons(m)
                val st = when { done == m.lessons.size -> PathState.HECHO; calc.methodStarted(m) -> PathState.EN_CURSO; else -> PathState.NUEVO }
                PathCard(mod, if (i == 0) "🎼" else "🎹", m.title, m.subtitle, "${m.lessons.size} lecciones · ${m.forWhom}",
                    calc.methodProgress(m), st) { vm.go(Screen.MethodDetail(m.id)) }
            }
        }
    }
}

/** Conservatorio: los 4 cursos de Enseñanzas Básicas y los 6 de Profesionales de la Escuela PianoPRO. */
@Composable
fun ConservatoryScreen(vm: MainViewModel) {
    vm.store.data.collectAsStateWithLifecycle().value
    LastActivity.version
    val calc = vm.calculator() ?: return
    val now = currentSchoolCourse(vm, calc)
    PScaffold(vm, "Conservatorio") {
        SectionCard(container = Navy) {
            Label("Escuela PianoPRO", Gold)
            Text("Conservatorio", style = MaterialTheme.typography.titleLarge, color = Color.White, fontWeight = FontWeight.Bold)
            Text("Los 10 cursos de las enseñanzas oficiales de piano, como en un conservatorio: cada curso dura un año académico, " +
                "con tres trimestres de unidades y un examen al final de cada uno. Si partes de cero, empieza por Iniciación.",
                style = MaterialTheme.typography.bodyMedium, color = Color(0xFFDCE3EE))
        }
        UnitCourses.course("esc")?.let { esc ->
            if (unitState(calc, "esc") != PathState.HECHO) SectionCard(onClick = { vm.go(Screen.UnitCourseS("esc")) }) {
                Text("¿Empiezas de cero? Haz antes la Iniciación (curso preparatorio)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Navy)
                Text("${esc.countLabel()} · unos ${esc.dailyMinutes} min al día", style = MaterialTheme.typography.bodySmall)
            }
        }
        for ((stage, ids) in listOf("Enseñanzas Básicas" to LastActivity.conservatory.take(4), "Enseñanzas Profesionales" to LastActivity.conservatory.drop(4))) {
            GroupTitle(stage)
            val courses = ids.mapNotNull { UnitCourses.course(it) }
            CardGrid(courses.size, minWidth = 280.dp) { i, mod ->
                val c = courses[i]
                val num = LastActivity.shortTitle(c.title).substringBefore(" ")
                PathCard(mod, num, LastActivity.shortTitle(c.title), c.subtitle,
                    "${c.dailyMinutes} min al día · ${c.countLabel()}", calc.unitCourseProgress(c), unitState(calc, c.id), current = c.id == now) {
                    vm.go(Screen.UnitCourseS(c.id))
                }
            }
        }
    }
}

/** Un método complementario: su barra de progreso, el siguiente paso y sus lecciones. */
@Composable
fun MethodScreen(vm: MainViewModel, methodId: String) {
    vm.store.data.collectAsStateWithLifecycle().value
    val calc = vm.calculator() ?: return
    val m = MethodsData.methodOrNull(methodId) ?: return
    val p = calc.methodProgress(m)
    PScaffold(vm, m.title) {
        SectionCard(container = Navy) {
            Label(m.subtitle, Gold)
            Text(m.title, style = MaterialTheme.typography.titleLarge, color = Color.White, fontWeight = FontWeight.Bold)
            Progress(p)
            Text("${(p * 100).toInt()} % del método · ${calc.completedLessons(m)} de ${m.lessons.size} lecciones",
                style = MaterialTheme.typography.bodySmall, color = Color(0xFFDCE3EE))
        }
        Text(m.description)
        val next = calc.methodNext(m)
        if (next != null) {
            val (lesson, item) = next
            SectionCard(onClick = { vm.go(vm.itemScreen(item)) }, container = MaterialTheme.colorScheme.secondaryContainer) {
                Label("Siguiente paso")
                Text("Lección ${lesson.number}: ${item.title}", style = MaterialTheme.typography.titleMedium)
                Row(verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Filled.PlayArrow, null, tint = Navy); Text("Continuar", color = Navy, fontWeight = FontWeight.Bold) }
            }
        } else {
            SectionCard { Text("¡Has terminado este método! Prueba otro o sigue con los cursos de Métodos de enseñanza.") }
        }
        GroupTitle("Lecciones")
        val locks = vm.store.currentUser?.let { com.pianopro.core.progress.Locks(it) }
        for (l in m.lessons) {
            val st = calc.stepState(l)
            val lock = locks?.lessonLock(l)
            SectionCard(onClick = { vm.go(Screen.StepS(l.id)) }, container = if (lock != null) Color(0xFFF2F2F2) else Color.White) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${l.number}. ${l.title}", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f),
                        color = if (lock != null) Color.Gray else Color.Unspecified)
                    if (st.done) Icon(Icons.Filled.CheckCircle, "Completada", tint = OkGreen)
                    else if (lock != null) Icon(Icons.Filled.Lock, "Bloqueada", tint = Color.Gray)
                }
                Text(l.description, style = MaterialTheme.typography.bodySmall)
                Progress(st.progress)
            }
        }
        Text("Material: ${m.sources}", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
    }
}
