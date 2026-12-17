package com.pianopro.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pianopro.app.ui.Dot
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
import com.pianopro.core.curriculum.Course
import com.pianopro.core.curriculum.CurriculumData
import com.pianopro.core.curriculum.ItemKind
import com.pianopro.core.curriculum.MethodsData

@Composable
fun HomeScreen(vm: MainViewModel) {
    val data by vm.store.data.collectAsStateWithLifecycle()
    val pianoName by vm.midi.connected.collectAsStateWithLifecycle()
    val user = data.currentUser ?: return
    val calc = vm.calculator() ?: return
    val level = calc.level()
    PScaffold(vm, "PianoPRO", actions = {
        IconButton(onClick = { vm.go(Screen.Users) }) { Icon(Icons.Filled.Person, "Usuarios") }
        IconButton(onClick = { vm.go(Screen.Help) }) { Icon(Icons.Filled.Info, "Ayuda") }
        IconButton(onClick = { vm.go(Screen.Settings) }) { Icon(Icons.Filled.Settings, "Ajustes") }
    }) {
        Text("Hola, ${user.name}", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = Navy)
        SectionCard(container = Navy) {
            Label("Tu nivel aproximado", Gold)
            Text(level.course.longName, style = MaterialTheme.typography.titleLarge, color = Color.White, fontWeight = FontWeight.Bold)
            Text(level.course.steps.getOrNull(level.stepNumber - 1)?.title ?: "", color = Color(0xFFDCE3EE))
            Progress(level.courseProgress)
            Text("${(level.courseProgress * 100).toInt()} % del curso completado" + if (user.manualLevel != null) " · nivel de partida indicado a mano" else "",
                style = MaterialTheme.typography.bodySmall, color = Color(0xFFDCE3EE))
        }
        val next = vm.nextRecommendation()
        if (next != null) {
            SectionCard(onClick = { vm.go(next.second) }, container = MaterialTheme.colorScheme.secondaryContainer) {
                Label("Siguiente paso")
                Text(next.first, style = MaterialTheme.typography.titleMedium)
                Row(verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Filled.PlayArrow, null, tint = Navy); Text("Continuar", color = Navy, fontWeight = FontWeight.Bold) }
            }
        } else if (!level.course.available) {
            SectionCard { Text("¡Has completado todo el contenido disponible! Los siguientes cursos están en preparación. Mientras tanto, disfruta del modo diversión.") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = { vm.go(Screen.Courses) }, modifier = Modifier.weight(1f)) { Text("Programa") }
            Button(onClick = { vm.go(Screen.Fun) }, modifier = Modifier.weight(1f)) { Text("Modo diversión") }
        }
        Button(onClick = { vm.go(Screen.Methods) }, modifier = Modifier.fillMaxWidth()) { Text("Métodos de enseñanza") }
        OutlinedButton(onClick = { vm.go(Screen.Friends) }, modifier = Modifier.fillMaxWidth()) { Text("Amigos · compartir y tocar a distancia") }
        // Cursos por unidades (Piano moderno): progreso y sesión de hoy
        for (c in com.pianopro.core.curriculum.UnitCourses.all) {
            val p = calc.unitCourseProgress(c)
            val started = calc.unitCourseStarted(c)
            SectionCard(onClick = { vm.go(Screen.UnitCourseS(c.id)) }, container = if (started) MaterialTheme.colorScheme.secondaryContainer else Color.White) {
                Label(if (started) "Tu curso" else "Curso nuevo")
                Text(c.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Navy)
                Text(c.subtitle, style = MaterialTheme.typography.bodySmall)
                if (started) {
                    Progress(p)
                    Text("${(p * 100).toInt()} % · ${c.countLabel(calc.completedUnits(c))}", style = MaterialTheme.typography.bodySmall)
                    Button(onClick = { vm.go(Screen.SessionS(c.id)) }) { Text("Sesión de hoy (${c.dailyMinutes} min)") }
                }
            }
        }
        // Métodos empezados: su barra de progreso y un acceso directo
        for (m in MethodsData.methods.filter { calc.methodStarted(it) }) {
            val p = calc.methodProgress(m)
            SectionCard(onClick = { vm.go(Screen.MethodDetail(m.id)) }) {
                Label("Método de enseñanza")
                Text(m.title, style = MaterialTheme.typography.titleMedium)
                Progress(p)
                Text("${(p * 100).toInt()} % completado · ${calc.completedLessons(m)} de ${m.lessons.size} lecciones", style = MaterialTheme.typography.bodySmall)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = { vm.go(Screen.Review) }, modifier = Modifier.weight(1f)) { Text("Repasar lo superado") }
            OutlinedButton(onClick = { vm.go(Screen.History) }, modifier = Modifier.weight(1f)) { Text("Historial") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = { vm.go(Screen.Orchestra) }, modifier = Modifier.weight(1f)) { Text("Modo orquesta") }
            OutlinedButton(onClick = { vm.go(Screen.Accompanist) }, modifier = Modifier.weight(1f)) { Text("Acompañador") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = { vm.go(Screen.Settings) }, modifier = Modifier.weight(1f)) { Text("Piano y ajustes") }
            OutlinedButton(onClick = { vm.go(Screen.Help) }, modifier = Modifier.weight(1f)) { Text("Ayuda") }
        }
        AtrilCard()
        SectionCard {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Dot(if (pianoName != null) OkGreen else Color.Gray)
                Text(if (pianoName != null) "Piano conectado: $pianoName" else "Piano no conectado. Conéctalo por USB (cable OTG) para evaluar tus interpretaciones.",
                    style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
fun CoursesScreen(vm: MainViewModel) {
    vm.store.data.collectAsStateWithLifecycle().value
    val calc = vm.calculator() ?: return
    PScaffold(vm, "Programa de estudios") {
        for (stage in listOf(Course.ETAPA_BASICAS, Course.ETAPA_PROFESIONALES)) {
            Label(stage)
            for (c in CurriculumData.courses.filter { it.stage == stage }) {
                SectionCard(onClick = { vm.go(Screen.CourseDetail(c.id)) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${c.number}.º curso", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        if (!c.available) { Icon(Icons.Filled.Lock, null, tint = Color.Gray); Text(" Próximamente", color = Color.Gray) }
                    }
                    if (c.available) Progress(calc.courseProgress(c))
                }
            }
        }
    }
}

@Composable
fun CourseScreen(vm: MainViewModel, courseId: String) {
    vm.store.data.collectAsStateWithLifecycle().value
    val calc = vm.calculator() ?: return
    val course = CurriculumData.course(courseId)
    PScaffold(vm, course.longName) {
        if (!course.available) SectionCard { Text("Este curso está en preparación. El repertorio se irá añadiendo.") }
        for (s in course.steps) {
            val st = calc.stepState(s)
            SectionCard(onClick = if (course.available) ({ vm.go(Screen.StepS(s.id)) }) else null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(s.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    if (st.done) Icon(Icons.Filled.CheckCircle, "Completado", tint = OkGreen)
                }
                Text(s.description, style = MaterialTheme.typography.bodySmall)
                if (course.available) Progress(st.progress)
            }
        }
    }
}

@Composable
fun StepScreen(vm: MainViewModel, stepId: String) {
    vm.store.data.collectAsStateWithLifecycle().value
    val calc = vm.calculator() ?: return
    val step = CurriculumData.step(stepId)
    val st = calc.stepState(step)
    val method = MethodsData.methodOrNull(step.courseId)
    val prefix = method?.title?.let { "Lección ${step.number}" } ?: CurriculumData.course(step.courseId).shortName
    PScaffold(vm, "$prefix · ${step.title}") {
        Text(step.description)
        Progress(st.progress)
        Text("${(st.progress * 100).toInt()} % " + (if (method != null) "de la lección" else "del trimestre") + if (st.done) " · ¡completado!" else "", style = MaterialTheme.typography.bodySmall)
        for (its in st.items) {
            val item = its.item
            val single = item.options.singleOrNull()
            SectionCard(onClick = {
                if (item.kind == ItemKind.TECNICA && single != null) vm.go(Screen.PieceS(single.id, item.id)) else vm.go(Screen.ItemS(item.id))
            }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Label(item.kind.etiqueta)
                        Text(item.title, style = MaterialTheme.typography.titleSmall)
                    }
                    if (its.done) Icon(Icons.Filled.CheckCircle, "Superado", tint = OkGreen)
                    else GradeBadge(its.bestGrades.values.maxOrNull())
                }
                if (item.required > 1 || item.kind == ItemKind.REPASO) Text("Superadas: ${its.passedPieces.size} de ${item.required}", style = MaterialTheme.typography.bodySmall)
                if (item.optional) Text("Opcional en esta versión", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                if (its.convalidated) Text("Convalidado por tu nivel de partida", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
            }
        }
    }
}

@Composable
fun ItemScreen(vm: MainViewModel, itemId: String) {
    val data by vm.store.data.collectAsStateWithLifecycle()
    val playState by vm.player.state.collectAsStateWithLifecycle()
    val calc = vm.calculator() ?: return
    val item = CurriculumData.item(itemId)
    val step = CurriculumData.allSteps.first { s -> s.items.any { it.id == itemId } }
    val st = calc.itemState(item, step)
    val options = calc.optionsFor(item)
    val chosen = data.currentUser?.choices?.get(itemId).orEmpty()
    PScaffold(vm, item.kind.etiqueta) {
        Text(item.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        item.note?.let { Text(it) }
        when {
            item.kind == ItemKind.REPASO && options.isEmpty() -> Text("Aún no has superado obras en este curso. Cuando las superes aparecerán aquí para el repaso final.")
            item.kind == ItemKind.REPASO -> Text("Como en un examen de fin de curso: vuelve a tocar ${item.required} de las obras que ya superaste y vuelve a superarlas.")
            item.required > 1 && item.required == options.size -> Text("Por escalones de tempo: supera primero el paso al 60 %, luego el del 80 % y por fin a tempo. Cada paso cuenta.")
            options.size > 1 -> Text("Escucha las ${options.size} propuestas y elige ${if (item.required == 1) "la que más te guste" else "las ${item.required} que más te gusten"}. Necesitas superar ${item.required}.")
        }
        Text("Superadas: ${st.passedPieces.size} de ${item.required}", style = MaterialTheme.typography.bodySmall)
        for (p in options) {
            val isChosen = p.id in chosen
            val passed = p.id in st.passedPieces
            val previewing = playState.playing && playState.pieceKey == p.id
            SectionCard(container = if (isChosen) MaterialTheme.colorScheme.secondaryContainer else Color.White) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(p.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(p.composer, style = MaterialTheme.typography.bodySmall)
                        p.note?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Color.Gray) }
                    }
                    if (passed) Icon(Icons.Filled.CheckCircle, "Superada", tint = OkGreen)
                    else GradeBadge(st.bestGrades[p.id])
                    if (isChosen) Icon(Icons.Filled.Star, "Elegida", tint = Gold)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PreviewButton(vm, p, previewing)
                    Button(onClick = {
                        if (!isChosen && item.kind != ItemKind.REPASO) vm.store.setChoice(itemId, (chosen + p.id).takeLast(maxOf(1, item.required)))
                        vm.go(Screen.PieceS(p.id, itemId))
                    }) { Text(if (isChosen || passed || item.kind == ItemKind.REPASO || item.required == options.size) "Abrir" else "Elegir esta") }
                }
            }
        }
    }
}

@Composable
fun PreviewButton(vm: MainViewModel, p: com.pianopro.core.curriculum.Piece, previewing: Boolean) {
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    OutlinedButton(onClick = {
        if (previewing) vm.stop() else scope.launch {
            runCatching { vm.loadScore(p) }.onSuccess { vm.hands = com.pianopro.core.model.HandSelection.BOTH; vm.play(p, it) }
                .onFailure { vm.toast = "No se pudo cargar: ${it.message}" }
        }
    }) { Text(if (previewing) "■ Parar" else "▶ Escuchar") }
}


/** Repaso libre de todo lo ya superado, ordenado por curso y trimestre. */
@Composable
fun ReviewScreen(vm: MainViewModel) {
    val data by vm.store.data.collectAsStateWithLifecycle()
    val playState by vm.player.state.collectAsStateWithLifecycle()
    val hist = data.currentUser?.history.orEmpty().filter { it.itemId != MainViewModel.FUN_ITEM }
    val passedIds = hist.filter { it.superado }.map { it.pieceId }.toSet()
    val fmt = androidx.compose.runtime.remember { java.text.SimpleDateFormat("d MMM yyyy", java.util.Locale("es", "ES")) }
    PScaffold(vm, "Repasar lo superado") {
        Text("Aquí tienes todas las obras y ejercicios que ya has superado. Puedes volver a tocarlos y evaluarlos cuando quieras: " +
            "una nota más baja no te quita lo que ya tenías superado.", style = MaterialTheme.typography.bodyMedium)
        if (passedIds.isEmpty()) {
            SectionCard { Text("Todavía no has superado ninguna pieza. Cuando la superes (un 7 o más, todas las notas bien y cada criterio con al menos un 7), aparecerá aquí.") }
            return@PScaffold
        }
        val sections = CurriculumData.courses.flatMap { c -> c.steps.map { "${c.shortName} · ${it.title}" to it } } +
            MethodsData.methods.flatMap { m -> m.lessons.map { "${m.title} · ${it.title}" to it } }
        val shown = mutableSetOf<String>()
        for ((label, step) in sections) {
            val entries = step.items.flatMap { item -> item.options.filter { it.id in passedIds }.map { item to it } }.distinctBy { it.second.id }
                .filter { shown.add(it.second.id) }   // cada pieza una sola vez, aunque esté en el programa y en un método
            if (entries.isEmpty()) continue
            Label(label)
            for ((item, p) in entries) {
                val recs = hist.filter { it.pieceId == p.id }
                val best = recs.maxOf { it.nota }
                val last = recs.maxOf { it.timestamp }
                SectionCard(onClick = { vm.go(Screen.PieceS(p.id, item.id)) }) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(Modifier.weight(1f)) {
                            Label(item.kind.etiqueta)
                            Text(p.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text("${p.composer} · ${recs.size} intento${if (recs.size == 1) "" else "s"} · último: ${fmt.format(java.util.Date(last))}",
                                style = MaterialTheme.typography.bodySmall)
                        }
                        GradeBadge(best)
                    }
                    PreviewButton(vm, p, playState.playing && playState.pieceKey == p.id)
                }
            }
        }
    }
}

/** Interruptor del modo Atril: ver la partitura del móvil en otra pantalla (tablet) por la wifi. */
@Composable
private fun AtrilCard() {
    val a = com.pianopro.app.atril.Atril
    // Si el móvil cambia de wifi o activa su punto de acceso, la dirección se actualiza sola
    if (a.running) androidx.compose.runtime.LaunchedEffect(Unit) { while (true) { a.refreshUrls(); kotlinx.coroutines.delay(3000) } }
    SectionCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Modo Atril", style = MaterialTheme.typography.titleMedium)
                Text("Ver la partitura en una tablet u otra pantalla por la wifi", style = MaterialTheme.typography.bodySmall)
            }
            androidx.compose.material3.Switch(checked = a.running, onCheckedChange = { a.setEnabled(it) })
        }
        a.error?.let { Text(it, color = Color.Red) }
        if (a.running) {
            if (a.urls.isEmpty()) Text("Sin red local: conecta el móvil y la tablet a la misma wifi, o activa el punto de acceso del móvil y conecta a él la tablet.", color = Color.Red)
            else {
                Text("En la tablet (misma wifi, o conectada al punto de acceso del móvil), abre el navegador y escribe:", style = MaterialTheme.typography.bodySmall)
                for (u in a.urls) Text(u, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Navy)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Dot(if (a.clients > 0) OkGreen else Color.Gray)
                Text(if (a.clients > 0) "Pantallas conectadas: ${a.clients}" else "Ninguna pantalla conectada todavía", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
