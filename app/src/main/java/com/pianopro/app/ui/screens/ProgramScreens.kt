package com.pianopro.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.unit.sp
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
import com.pianopro.app.ui.tourSpot
import com.pianopro.core.curriculum.Course
import com.pianopro.core.curriculum.CurriculumData
import com.pianopro.core.curriculum.ItemKind
import com.pianopro.core.curriculum.MethodsData
import com.pianopro.core.tour.TourSpot

@Composable
fun HomeScreen(vm: MainViewModel) {
    val data by vm.store.data.collectAsStateWithLifecycle()
    val pianoName by vm.midi.connected.collectAsStateWithLifecycle()
    val user = data.currentUser ?: return
    val calc = vm.calculator() ?: return
    com.pianopro.app.ui.LastActivity.version
    PScaffold(vm, "PianoPRO", bottomBar = { com.pianopro.app.ui.WelcomeTourPanel(vm) }, actions = {
        IconButton(onClick = { vm.go(Screen.Users) }) { Icon(Icons.Filled.Person, "Usuarios") }
        IconButton(onClick = { vm.go(Screen.Help) }, modifier = Modifier.tourSpot(vm, TourSpot.AYUDA)) { Icon(Icons.Filled.Info, "Ayuda") }
        androidx.compose.material3.TextButton(onClick = { vm.go(Screen.Settings) }) {
            Icon(Icons.Filled.Settings, null, tint = Color.White)
            Text(" Configuración", color = Color.White)
        }
    }) {
        // Saludo y estado del piano (tocar el aviso lleva a los ajustes del piano)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Hola, ${user.name}", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = Navy, modifier = Modifier.weight(1f))
            androidx.compose.material3.AssistChip(onClick = { vm.go(Screen.Settings) }, modifier = Modifier.tourSpot(vm, TourSpot.PIANO, frame = false),
                border = if (vm.tour.spot == TourSpot.PIANO) androidx.compose.foundation.BorderStroke(4.dp, Gold) else androidx.compose.material3.AssistChipDefaults.assistChipBorder(true),
                label = { Text(if (pianoName != null) "Piano conectado" else "Piano sin conectar", maxLines = 1) },
                leadingIcon = { Dot(if (pianoName != null) OkGreen else Color.Gray) })
        }
        if (pianoName == null) Text("Conecta el piano por USB (cable OTG) para que la app evalúe cómo tocas.", style = MaterialTheme.typography.bodySmall, color = Color.Gray)

        // Deberes que ha mandado el profesor
        HomeworkHomeCard(vm, user.id)

        // 1. Lo que toca hoy en tu curso: el único botón para estudiar
        val main = todayOwner(user.id, calc)
        TodayCard(vm)
        LastWeekCard(vm, user)

        // 2. Métodos de enseñanza, «Sin piano» y los demás cursos empezados
        val narrow = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp < 600
        CardPair(stacked = narrow || main == null, first = { mod ->
            SectionCard(mod.tourSpot(vm, TourSpot.METODOS), onClick = { vm.go(Screen.Methods) }, container = if (main == null) Navy else Color.White) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("🎓", fontSize = 28.sp)
                    Column(Modifier.weight(1f)) {
                        Text("Métodos de enseñanza", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = if (main == null) Color.White else Navy)
                        Text(if (main == null) "Iniciación · Piano moderno · Conservatorio (10 cursos)" else "Todos los cursos, para cambiar o empezar otro", style = MaterialTheme.typography.bodyMedium,
                            color = if (main == null) Color(0xFFDCE3EE) else Color(0xFF5A6270))
                    }
                    Text("›", style = MaterialTheme.typography.headlineMedium, color = if (main == null) Gold else Navy)
                }
                if (main == null) Text("Empieza aquí: elige tu curso y la app te prepara la sesión de cada día.", color = Gold, fontWeight = FontWeight.Bold)
            }
        }, second = { mod -> AwayHomeCard(vm, user.id, pianoOff = pianoName == null, mod.tourSpot(vm, TourSpot.SIN_PIANO)) })

        // El curso de la tarjeta de hoy no se repite aquí
        val started = com.pianopro.core.curriculum.UnitCourses.all.filter { calc.unitCourseStarted(it) && it.id != main }
        val startedMethods = MethodsData.methods.filter { calc.methodStarted(it) && it.id != main }
        if (started.isNotEmpty() || startedMethods.isNotEmpty()) {
            com.pianopro.app.ui.GroupTitle(if (main != null) "Tus otros cursos" else "Tus cursos")
            CardGrid(started.size + startedMethods.size, minWidth = 300.dp) { i, mod ->
                if (i < started.size) {
                    val c = started[i]
                    val p = calc.unitCourseProgress(c)
                    androidx.compose.material3.Card(onClick = { vm.go(Screen.UnitCourseS(c.id)) }, modifier = mod,
                        colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = Color.White),
                        elevation = androidx.compose.material3.CardDefaults.cardElevation(1.dp)) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(com.pianopro.app.ui.LastActivity.shortTitle(c.title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Navy)
                            Progress(p)
                            Text("${(p * 100).toInt()} % · ${c.countLabel(calc.completedUnits(c))}", style = MaterialTheme.typography.bodySmall)
                            androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
                            if (calc.currentUnit(c) != null) SessionButton(vm, user, c) else Text("¡Curso terminado!", color = OkGreen, fontWeight = FontWeight.Bold)
                        }
                    }
                } else {
                    val m = startedMethods[i - started.size]
                    val p = calc.methodProgress(m)
                    androidx.compose.material3.Card(onClick = { vm.go(Screen.MethodDetail(m.id)) }, modifier = mod,
                        colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = Color.White),
                        elevation = androidx.compose.material3.CardDefaults.cardElevation(1.dp)) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(m.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Navy)
                            Progress(p)
                            Text("${(p * 100).toInt()} % · ${calc.completedLessons(m)} de ${m.lessons.size} lecciones", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }

        // 3. Tocar por gusto
        val uid = user.id
        val nLists = FunPrefs.playlists(uid).size
        com.pianopro.app.ui.GroupTitle("Tocar por gusto")
        com.pianopro.app.ui.TileGrid(listOf(
            com.pianopro.app.ui.Tile("🎉", "Modo diversión", "Tus canciones: importa, toca y evalúa", modifier = Modifier.tourSpot(vm, TourSpot.DIVERSION)) { vm.go(Screen.Fun) },
            com.pianopro.app.ui.Tile("🎮", "Modo Juego", "Acordes y escalas, jugando", picture = com.pianopro.app.ui.games.gamepadIcon) { vm.go(Screen.Games) },
            com.pianopro.app.ui.Tile("🔎", "Buscar partituras", "Busca y descarga obras gratis") { vm.go(Screen.FreeScores) },
            com.pianopro.app.ui.Tile("🎶", "Playlists", if (nLists == 0) "Escucha tus canciones seguidas" else "$nLists playlist${if (nLists == 1) "" else "s"}") { vm.go(Screen.Playlist) },
            com.pianopro.app.ui.Tile("🎤", com.pianopro.app.ui.Recitals.MANY, "Toca varias obras seguidas para alguien") { vm.go(Screen.Recitals) },
            com.pianopro.app.ui.Tile("🎻", "Modo orquesta", "Toca con acompañamiento de orquesta") { vm.go(Screen.Orchestra) },
            com.pianopro.app.ui.Tile("🥁", "Acompañador", "Una banda que te sigue al improvisar") { vm.go(Screen.Accompanist) },
            com.pianopro.app.ui.Tile("🎼", "Compositor", "La app compone, improvisa y crea desde tus ideas") { vm.go(Screen.ComposeS()) },
            com.pianopro.app.ui.Tile("👥", "Amigos", "Comparte canciones y toca a distancia") { vm.go(Screen.Friends) },
        ))

        // 4. Tu progreso
        com.pianopro.app.ui.GroupTitle("Tu progreso")
        com.pianopro.app.ui.TileGrid(listOf(
            com.pianopro.app.ui.Tile("🗓️", "Tu semana", "Cuánto has tocado, qué ha mejorado y qué toca ahora", modifier = Modifier.tourSpot(vm, TourSpot.PROGRESO)) { vm.go(Screen.WeekS()) },
            com.pianopro.app.ui.Tile("⭐", "Repasar lo superado", "Vuelve a tocar tus obras superadas") { vm.go(Screen.Review) },
            com.pianopro.app.ui.Tile("📈", "Historial", "${user.history.size} evaluaciones") { vm.go(Screen.History) },
            com.pianopro.app.ui.Tile("🎯", "Ejercicios a medida", "Estudios escritos para lo que te cuesta") { vm.go(Screen.ComposeS(com.pianopro.app.ui.ComposeTab.MEDIDA)) },
            com.pianopro.app.ui.Tile("🧑‍🏫", "Profesor y alumnos", "Deberes y progreso compartido con permiso") { vm.go(Screen.Classroom) },
        ))

    }
}

/** Dos tarjetas a la par (tablet) o una debajo de otra ([stacked]). */
@Composable
private fun CardPair(stacked: Boolean, first: @Composable (Modifier) -> Unit, second: @Composable (Modifier) -> Unit) {
    if (stacked) { first(Modifier); second(Modifier) }
    else CardGrid(2, minWidth = 260.dp, maxCols = 2) { i, mod -> if (i == 0) first(mod) else second(mod) }
}

/** «Sesión de hoy» de otro curso empezado, con los mismos minutos que se ven dentro. */
@Composable
private fun SessionButton(vm: MainViewModel, user: com.pianopro.core.progress.UserProfile, c: com.pianopro.core.curriculum.UnitCourse) {
    val minutes = sessionOf(vm, user, c)?.let { com.pianopro.core.progress.SessionPlanner.minutes(it) }
    Button(onClick = { vm.go(Screen.SessionS(c.id)) }, modifier = Modifier.fillMaxWidth()) {
        Icon(Icons.Filled.PlayArrow, null); Text(" Sesión de hoy" + (minutes?.let { " · $it min" } ?: ""))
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
        Text("Por orden: cada ejercicio se abre al superar el anterior (los opcionales, cuando quieras). Si no puedes seguir con uno, ábrelo y aplázalo.", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
        val locks = vm.store.currentUser?.let { com.pianopro.core.progress.Locks(it) }
        st.items.forEachIndexed { i, its ->
            val item = its.item
            val single = item.options.singleOrNull()
            val lock = locks?.itemLock(item, step)
            SectionCard(onClick = {
                if (item.kind == ItemKind.TECNICA && single != null) vm.go(Screen.PieceS(single.id, item.id)) else vm.go(Screen.ItemS(item.id))
            }, container = if (lock != null) Color(0xFFF2F2F2) else Color.White) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Label("${i + 1}. ${item.kind.etiqueta}")
                        Text(item.title, style = MaterialTheme.typography.titleSmall, color = if (lock != null) Color.Gray else Color.Unspecified)
                    }
                    if (its.done) Icon(Icons.Filled.CheckCircle, "Superado", tint = OkGreen)
                    else if (lock != null) Icon(Icons.Filled.Lock, "Bloqueado", tint = Color.Gray)
                    else if (locks?.waiting(its) != null) com.pianopro.app.ui.WaitingBadge()
                    else GradeBadge(its.bestGrades.values.maxOrNull())
                }
                if (lock != null) Text("🔒 " + lock.reason, style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                if (item.required > 1 || item.kind == ItemKind.REPASO) Text("Superadas: ${its.passedPieces.size} de ${item.required}", style = MaterialTheme.typography.bodySmall)
                locks?.waiting(its)?.let { com.pianopro.app.ui.WaitingLine(it) }
                if (item.optional) Text("Opcional", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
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
    if (item.kind == ItemKind.REPASO_UNIDAD) { ReviewScreen(vm, step); return }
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
        val locks = data.currentUser?.let { com.pianopro.core.progress.Locks(it) }
        // Por escalones se tocan todos: no hay nada que elegir, así que ni estrella ni color de «elegida»
        val stages = com.pianopro.core.progress.Lessons.sequential(item)
        for (p in options) {
            val lock = locks?.pieceLock(item, step, p.id)
            val isChosen = !stages && p.id in chosen
            val passed = p.id in st.passedPieces
            val previewing = playState.playing && playState.pieceKey == p.id
            SectionCard(container = if (isChosen) MaterialTheme.colorScheme.secondaryContainer else Color.White) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(p.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        com.pianopro.app.ui.StarLine(vm, p, p.composer)
                        p.note?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Color.Gray) }
                        p.aviso?.takeIf { p.id == options.first().id || !stages }?.let { Text("ℹ️ $it", style = MaterialTheme.typography.bodySmall) }
                    }
                    // La nota se enseña también en lo superado, para que se vea que la evaluación está guardada
                    if (lock == null) GradeBadge(st.bestGrades[p.id], Modifier.padding(end = 6.dp))
                    if (passed) Icon(Icons.Filled.CheckCircle, "Superada", tint = OkGreen)
                    else if (lock != null) Icon(Icons.Filled.Lock, "Bloqueada", tint = Color.Gray)
                    if (isChosen) Text("Elegida", style = MaterialTheme.typography.labelLarge, color = Navy, fontWeight = FontWeight.Bold)
                }
                if (lock != null) Text("🔒 " + lock.reason, style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PreviewButton(vm, p, previewing)
                    Button(enabled = lock == null, onClick = {
                        if (!isChosen && !stages && item.kind != ItemKind.REPASO) vm.store.setChoice(itemId, (chosen + p.id).takeLast(maxOf(1, item.required)))
                        vm.go(Screen.PieceS(p.id, itemId))
                    }) { Text(if (isChosen || passed || item.kind == ItemKind.REPASO || item.required == options.size) "Abrir" else "Elegir esta") }
                }
            }
        }
        com.pianopro.app.ui.PostponeButton(vm, itemId, null)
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
            SectionCard { Text("Todavía no has superado ninguna pieza. Cuando la superes (un 7 o más, sin más fallos de los que admite su dificultad y cada criterio con al menos un 7), aparecerá aquí.") }
            return@PScaffold
        }
        val sections = com.pianopro.core.curriculum.UnitCourses.all.flatMap { c -> c.units.map { "${com.pianopro.app.ui.LastActivity.shortTitle(c.title)} · ${it.step.title}" to it.step } } +
            MethodsData.methods.flatMap { m -> m.lessons.map { "${m.title} · ${it.title}" to it } } +
            CurriculumData.courses.flatMap { c -> c.steps.map { "Otras obras superadas" to it } }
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
                            com.pianopro.app.ui.StarLine(vm, p, "${p.composer} · ${recs.size} intento${if (recs.size == 1) "" else "s"} · último: ${fmt.format(java.util.Date(last))}")
                        }
                        GradeBadge(best)
                    }
                    PreviewButton(vm, p, playState.playing && playState.pieceKey == p.id)
                }
            }
        }
    }
}

