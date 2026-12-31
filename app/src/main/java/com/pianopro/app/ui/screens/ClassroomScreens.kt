package com.pianopro.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.pianopro.app.PianoProApp
import com.pianopro.app.social.ClassLink
import com.pianopro.app.ui.BadRed
import com.pianopro.app.ui.Dot
import com.pianopro.app.ui.Gold
import com.pianopro.app.ui.GradeBadge
import com.pianopro.app.ui.Label
import com.pianopro.app.ui.LastActivity
import com.pianopro.app.ui.MainViewModel
import com.pianopro.app.ui.Navy
import com.pianopro.app.ui.OkGreen
import com.pianopro.app.ui.PScaffold
import com.pianopro.app.ui.Progress
import com.pianopro.app.ui.Screen
import com.pianopro.app.ui.SectionCard
import com.pianopro.app.ui.TeacherLink
import com.pianopro.core.teaching.Bars
import com.pianopro.core.teaching.Homework
import com.pianopro.core.teaching.HomeworkTask
import com.pianopro.core.teaching.HomeworkTrace
import com.pianopro.core.teaching.PieceRef
import com.pianopro.core.teaching.StudentReport
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val ES = Locale("es", "ES")
private val Soft = Color(0xFF5A6270)
private fun today() = LocalDate.now().toEpochDay()
private fun dayText(day: Long): String = when (day - today()) {
    0L -> "hoy"; 1L -> "mañana"; -1L -> "ayer"
    else -> LocalDate.ofEpochDay(day).format(DateTimeFormatter.ofPattern("EEEE d 'de' MMMM", ES))
}
/** Con «para»: «para mañana», «para el martes 22 de diciembre». */
private fun forDay(day: Long) = if (day - today() in -1L..1L) dayText(day) else "el " + dayText(day)
private fun minutesText(m: Int) = if (m < 60) "$m min" else "${m / 60} h" + if (m % 60 > 0) " ${m % 60} min" else ""

/** Lanza algo de internet y avisa si falla. No depende de la pantalla: una tarjeta de deberes se quita antes de que conteste el servidor. */
private fun online(vm: MainViewModel, ok: String? = null, f: suspend () -> Unit) = vm.viewModelScope.launch {
    runCatching { f() }.onSuccess { if (ok != null) vm.toast = ok }
        .onFailure {
            if (it is CancellationException) throw it
            vm.toast = if (it.message.orEmpty().contains("ermission")) "El servidor no lo permite. Comprobad que seguís siendo amigos y que el permiso está dado."
                else "No se pudo hacer: ${it.message ?: it.javaClass.simpleName}"
        }
}

// ------------------------------------------------------------------ Profesor y alumnos
/** Quién es mi profesor, de quién soy profesor y los deberes. El papel va por cada persona: se puede ser las dos cosas. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ClassroomScreen(vm: MainViewModel) {
    val app = LocalContext.current.applicationContext as PianoProApp
    val room = app.classroom
    val me by app.social.me.collectAsStateWithLifecycle()
    val friends by app.social.friends.collectAsStateWithLifecycle()
    val students by room.students.collectAsStateWithLifecycle()
    val teachers by room.teachers.collectAsStateWithLifecycle()
    val homework by room.homework.collectAsStateWithLifecycle()
    val blocked by room.blocked.collectAsStateWithLifecycle()
    val shared by room.shared.collectAsStateWithLifecycle()
    val sharesTakes by room.sharesTakes.collectAsStateWithLifecycle()
    val data by vm.store.data.collectAsStateWithLifecycle()
    var allow by remember { mutableStateOf<Pair<String, String>?>(null) }
    var leaving by remember { mutableStateOf<ClassLink?>(null) }
    var pickUser by remember { mutableStateOf(false) }

    PScaffold(vm, "Profesor y alumnos") {
        if (me == null) {
            SectionCard {
                Text("Estudia con tu profesor o acompaña a tus alumnos", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Navy)
                Text("El profesor ve lo que estudia su alumno, cuánto tiempo y en qué compases tropieza, y le manda deberes. Para empezar, entra en Amigos con tu cuenta de Google.")
                Button(onClick = { vm.go(Screen.Friends) }) { Text("Ir a Amigos") }
            }
            return@PScaffold
        }
        if (blocked) SectionCard(container = MaterialTheme.colorScheme.secondaryContainer) {
            Text("El servidor todavía no admite el modo profesor.", fontWeight = FontWeight.Bold)
            Text("Faltan por publicar las reglas nuevas de la base de datos. Cuando estén, cierra la app y vuelve a abrirla.")
        }

        // Peticiones: decide el alumno
        for (t in teachers.filter { !it.active }) SectionCard(container = MaterialTheme.colorScheme.secondaryContainer) {
            Text("${t.name} quiere ser tu profesor", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { allow = t.uid to t.name }) { Text("Ver qué compartiría") }
                TextButton(onClick = { online(vm) { room.removeTeacher(t.uid) } }) { Text("No, gracias") }
            }
        }

        val mine = teachers.filter { it.active }
        val names = teachers.associate { it.uid to it.name }
        if (homework.isNotEmpty()) {
            com.pianopro.app.ui.GroupTitle("Tus deberes")
            for (h in homework.filter { !it.done }) key(h.id) { HomeworkCard(vm, h, names[h.teacher]) }
            val done = homework.filter { it.done }.sortedByDescending { it.doneAt }
            if (done.isNotEmpty()) SectionCard {
                Label("Hechos")
                for (h in done.take(8)) Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${h.task.title} · ${LastActivity.whenLabel(h.doneAt ?: 0)}", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    TextButton(onClick = { online(vm) { room.markDone(h, false) } }) { Text("Deshacer") }
                }
            }
        }

        com.pianopro.app.ui.GroupTitle("Mis alumnos")
        if (students.isEmpty()) Text("Todavía no tienes alumnos.", style = MaterialTheme.typography.bodyMedium)
        for (s in students) SectionCard(onClick = if (s.active) ({ vm.go(Screen.StudentS(s.uid)) }) else null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(s.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(if (s.active) "Ver su progreso y mandarle deberes" else "Esperando a que te dé permiso", style = MaterialTheme.typography.bodySmall)
                }
                if (s.active) Text("›", style = MaterialTheme.typography.headlineMedium, color = Navy)
                else TextButton(onClick = { online(vm) { room.removeStudent(s.uid) } }) { Text("Cancelar") }
            }
        }

        com.pianopro.app.ui.GroupTitle("Mis profesores")
        if (mine.isEmpty()) Text("Nadie ve tu progreso.", style = MaterialTheme.typography.bodyMedium)
        for (t in mine) SectionCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(t.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("Ve tu progreso y puede mandarte deberes", style = MaterialTheme.typography.bodySmall)
                }
                TextButton(onClick = { leaving = t }) { Text("Quitar permiso") }
            }
        }
        if (mine.isNotEmpty()) {
            val user = data.users.firstOrNull { it.id == shared }
            SectionCard(container = if (user == null) MaterialTheme.colorScheme.secondaryContainer else Color.White) {
                Text(if (user == null) "En esta tablet no se está enviando el progreso de nadie. Elige qué usuario eres."
                    else "Se envía el progreso del usuario «${user.name}» de esta tablet.", style = MaterialTheme.typography.bodyMedium)
                if (user == null || data.users.size > 1) OutlinedButton(onClick = { pickUser = true }) { Text(if (user == null) "Elegir usuario" else "Cambiar de usuario") }
                if (user != null) Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Pueden oír mis grabaciones", fontWeight = FontWeight.Bold)
                        Text(if (sharesTakes) "Oyen, de cada obra, la primera toma, la mejor y la última; y de los deberes, la mejor y la última. Al apagarlo dejan de tenerlas." else "Ahora no oyen lo que tocas.", style = MaterialTheme.typography.bodySmall)
                    }
                    androidx.compose.material3.Switch(sharesTakes, { on -> online(vm) { room.shareTakes(on) } })
                }
            }
        }

        // Añadir: solo entre amigos, y un solo papel con cada uno (también cuenta la petición sin contestar)
        val free = friends.filter { it.isFriend }
        val linked = (students + teachers).map { it.uid }.toSet()
        val addable = free.filter { it.uid !in linked }
        SectionCard {
            Label("Añadir")
            if (free.isEmpty()) {
                Text("Primero añade en Amigos a tu alumno o a tu profesor.")
                OutlinedButton(onClick = { vm.go(Screen.Friends) }) { Text("Ir a Amigos") }
            } else {
                if (addable.isEmpty()) Text("Ya tienes puestos a todos tus amigos.")
                for (f in addable) {
                    Text(f.name, fontWeight = FontWeight.Bold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(enabled = !blocked, onClick = {
                            online(vm, "Petición enviada. ${f.name} tiene que darte permiso.") { room.ask(f.uid) }
                        }) { Text("Es mi alumno") }
                        OutlinedButton(enabled = !blocked, onClick = { allow = f.uid to f.name }) { Text("Es mi profesor") }
                    }
                }
                Text("El alumno siempre decide si da permiso y puede quitarlo cuando quiera. El profesor ve el progreso del alumno, y el alumno no ve el del profesor. Para cambiar los papeles con alguien, primero hay que terminar la relación que ya tenéis.",
                    style = MaterialTheme.typography.bodySmall, color = Soft)
            }
        }
    }

    allow?.let { (uid, name) ->
        AllowDialog(name, sharesTakes, data.users.map { it.id to it.name }, shared?.takeIf { s -> data.users.any { it.id == s } } ?: data.currentUser?.id, { allow = null }) { local ->
            allow = null
            online(vm, "$name ya puede ver tu progreso.") { room.allow(uid, local) }
        }
    }
    leaving?.let { t ->
        AlertDialog(onDismissRequest = { leaving = null }, title = { Text("¿Quitar el permiso a ${t.name}?") },
            text = { Text("Dejará de ver tu progreso y se borrarán los deberes que te mandó. Lo que has estudiado no se toca.") },
            confirmButton = { TextButton(onClick = { leaving = null; online(vm) { room.removeTeacher(t.uid) } }) { Text("Quitar") } },
            dismissButton = { TextButton(onClick = { leaving = null }) { Text("Cancelar") } })
    }
    if (pickUser) AlertDialog(onDismissRequest = { pickUser = false }, title = { Text("¿Qué usuario eres?") },
        text = { Column { for (u in data.users) TextButton(onClick = { pickUser = false; online(vm, "Se enviará el progreso de «${u.name}».") { room.share(u.id) } }) { Text(u.name) } } },
        confirmButton = { TextButton(onClick = { pickUser = false }) { Text("Cancelar") } })
}

/** El permiso, con todo lo que se comparte dicho claramente. */
@Composable
private fun AllowDialog(name: String, takes: Boolean, users: List<Pair<String, String>>, initial: String?, onDismiss: () -> Unit, onAllow: (String) -> Unit) {
    var user by remember { mutableStateOf(initial ?: users.firstOrNull()?.first) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("¿Dejar que $name vea tu progreso?") },
        text = {
            Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("$name verá:", fontWeight = FontWeight.Bold)
                Text("• Los días que estudias y cuánto tiempo.\n• Las obras que tocas, también las de Diversión, y tus cursos.\n• Tus notas, los compases donde tropiezas y cómo llevas cada ejercicio de tu curso.")
                Text("Y podrá mandarte deberes. No verá las medidas de tu mano, y tú no verás su progreso.")
                Text(if (takes) "También podrá oír tus grabaciones, porque ya tienes dado ese permiso a tus profesores." else "No podrá oír tus grabaciones, salvo que después se lo permitas.")
                Text("Puedes quitar el permiso cuando quieras.", color = Soft)
                if (users.size > 1) {
                    Text("Usuario que se comparte:", fontWeight = FontWeight.Bold)
                    for ((id, n) in users) Row(Modifier.fillMaxWidth().clickable { user = id }, verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = user == id, onClick = { user = id }); Text(n)
                    }
                }
            }
        },
        confirmButton = { Button(enabled = user != null, onClick = { user?.let(onAllow) }) { Text("Dar permiso") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Ahora no") } })
}

// ------------------------------------------------------------------ deberes del alumno
/** Aviso en Inicio con los deberes pendientes (solo para el usuario que se comparte con el profesor). */
@Composable
fun HomeworkHomeCard(vm: MainViewModel, userId: String) {
    if (com.google.firebase.auth.FirebaseAuth.getInstance().currentUser == null) return
    val app = LocalContext.current.applicationContext as PianoProApp
    val homework by app.classroom.homework.collectAsStateWithLifecycle()
    val teachers by app.classroom.teachers.collectAsStateWithLifecycle()
    val shared by app.classroom.shared.collectAsStateWithLifecycle()
    if (shared != userId) return
    val pending = homework.filter { !it.done }
    val h = pending.firstOrNull() ?: return
    key(h.id) { HomeworkCard(vm, h, teachers.firstOrNull { it.uid == h.teacher }?.name) }
    if (pending.size > 1) TextButton(onClick = { vm.go(Screen.Classroom) }) { Text("Ver todos los deberes (${pending.size})") }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HomeworkCard(vm: MainViewModel, h: Homework, teacher: String?) {
    val app = LocalContext.current.applicationContext as PianoProApp
    val scope = rememberCoroutineScope()
    val shared by app.classroom.shared.collectAsStateWithLifecycle()
    var busy by remember { mutableStateOf(false) }
    val t = h.task
    SectionCard(container = MaterialTheme.colorScheme.secondaryContainer) {
        Label("Deberes" + (teacher?.let { " de $it" } ?: ""))
        Text(t.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Navy)
        listOfNotNull(barsOf(t), versionOf(t)).joinToString(" · ").takeIf { it.isNotEmpty() }?.let { Text(it.replaceFirstChar { c -> c.uppercase() }) }
        if (t.note.isNotBlank()) Text(t.note)
        if (t.check) {
            val log = app.classroom.logs.collectAsStateWithLifecycle().value[h.id]
            Text("Se marca como hecho al tocarlo bien" + (t.minTempo?.let { ", al $it % de su velocidad o más" } ?: "") + "." +
                (log?.let { " Llevas ${tries(it.tries)}." } ?: ""), style = MaterialTheme.typography.bodySmall)
        }
        t.due?.let { Text("Para ${forDay(it)}", color = if (h.late(today())) BadRed else Soft, fontWeight = FontWeight.SemiBold) }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (t.pieceId != null || t.hash != null) Button(enabled = !busy, onClick = {
                val me = vm.store.currentUser
                if (shared != null && me?.id != shared) { vm.toast = "Estos deberes son de otro usuario de la tablet: cámbialo antes en Inicio."; return@Button }
                busy = true
                scope.launch { runCatching { openTask(vm, app, t) }.onFailure { if (it is CancellationException) throw it; vm.toast = "No se pudo abrir: ${it.message}" }; busy = false }
            }) { Text(if (t.fromBar != null) "Ensayar esos compases" else "Abrir") }
            OutlinedButton(onClick = { online(vm, "Hecho. Tu profesor lo verá.") { app.classroom.markDone(h, true) } }) { Text("Ya está hecho") }
        }
    }
}

internal fun tries(n: Int) = if (n == 1) "1 intento" else "$n intentos"

internal fun barsOf(t: HomeworkTask): String? {
    val from = t.fromBar ?: return null
    return Bars.text((from..maxOf(from, t.toBar ?: from)).toList())
}

/** «con el arreglo medio», o null si es la obra original. */
internal fun versionOf(t: HomeworkTask): String? = if (t.arrangement == null) null else t.version?.let { "con el arreglo ${it.describe}" } ?: "con un arreglo que tu versión de PianoPRO no conoce"

/** Pone la versión de la obra que mandó el profesor. El ensayo de cada arreglo se guarda aparte: no se pierde nada. */
internal fun useVersionOf(vm: MainViewModel, pieceId: String, t: HomeworkTask) {
    val piece = vm.piece(pieceId) ?: return
    if (!t.check || !com.pianopro.app.ui.Arrangements.applies(piece)) return
    val v = t.version ?: run { vm.toast = "Estos deberes llevan un arreglo que tu versión de PianoPRO no conoce. Actualízala."; return }
    if (t.isFor(com.pianopro.app.ui.Arrangements.get(pieceId))) return
    com.pianopro.app.ui.Arrangements.set(pieceId, v)
    vm.toast = if (v.isOriginal) "Se ha puesto la obra original, que es lo que te han mandado." else "Se ha puesto el arreglo ${v.describe}, que es lo que te han mandado."
}

/** Abre la pieza de unos deberes; si es una canción que mandó el profesor y aún no se ha guardado, la guarda antes. */
private suspend fun openTask(vm: MainViewModel, app: PianoProApp, t: HomeworkTask) {
    var pieceId = t.pieceId
    if (pieceId == null || vm.piece(pieceId) == null) {
        // Leer y guardar la canción, fuera del hilo de la pantalla
        val own = t.hash?.let { withContext(Dispatchers.IO) { vm.store.findFunByHash(it)?.id } }
        val id = own ?: t.sharedId?.let { app.social.shared(it) }?.let { s ->
            val bytes = app.social.takeSong(s)
            // Ya no está en la bandeja: se guarda aunque se cambie de pantalla mientras tanto
            withContext(NonCancellable + Dispatchers.IO) { vm.importFun(s.fileName, bytes, forcedTitle = s.title) }
        }
        if (id == null) { vm.toast = "Esta pieza no está en tu tablet. Pide a tu profesor que te la mande otra vez."; return }
        pieceId = "fun-$id"
    }
    val itemId = if (pieceId.startsWith("fun-")) MainViewModel.FUN_ITEM else t.itemId ?: MainViewModel.FUN_ITEM
    val target = if (t.fromBar != null) Screen.PracticeS(pieceId, itemId) else Screen.PieceS(pieceId, itemId)
    // Si la lección está cerrada, «go» lo explica: los compases no se dejan pendientes para otra vez
    if (vm.lockOf(target) == null) {
        useVersionOf(vm, pieceId, t)
        t.fromBar?.let { TeacherLink.pending = TeacherLink.Passage(pieceId, it, maxOf(it, t.toBar ?: it), null) }
    }
    vm.go(target)
}

// ------------------------------------------------------------------ el progreso de un alumno
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudentScreen(vm: MainViewModel, uid: String) {
    val app = LocalContext.current.applicationContext as PianoProApp
    val room = app.classroom
    val students by room.students.collectAsStateWithLifecycle()
    val link = students.firstOrNull { it.uid == uid && it.active }
    var sending by remember { mutableStateOf<HomeworkTask?>(null) }
    var leaving by remember { mutableStateOf(false) }
    PScaffold(vm, link?.name ?: "Alumno") {
        if (link == null) { Text("Ahora mismo no tienes permiso para ver su progreso."); return@PScaffold }
        val report by remember(uid) { room.report(uid) }.collectAsState(null)
        val homework by remember(uid) { room.sentHomework(uid) }.collectAsState(emptyList())
        Button(onClick = { sending = HomeworkTask("") }, modifier = Modifier.fillMaxWidth()) { Text("Mandar deberes") }
        val r = report
        if (homework.isNotEmpty()) SentHomework(vm, link.name, homework, r) { h -> online(vm) { room.removeHomework(uid, h.id) } }
        if (r == null) {
            SectionCard { Text("Todavía no ha llegado su progreso. Llega solo cuando ${link.name} abre PianoPRO con internet.") }
        } else {
            Text("Último dato: ${LastActivity.whenLabel(r.at)}", style = MaterialTheme.typography.bodySmall, color = Soft)
            NoticesCard(r) { itemId, pieceId -> vm.go(Screen.StudentExerciseS(uid, itemId, pieceId)) }
            TimeCard(r)
            SectionCard {
                Label("Dónde tropieza")
                val list = r.stumbles
                if (list.isEmpty()) Text("Ahora no hay compases en los que falle una y otra vez.")
                else Text("Compases en los que falla en varias vueltas del ensayo. Al tocarlos bien desaparecen.", style = MaterialTheme.typography.bodySmall, color = Soft)
                for (p in list.take(8)) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(p.title, fontWeight = FontWeight.Bold)
                        Text(Bars.text(p.bars).replaceFirstChar { it.uppercase() })
                    }
                    OutlinedButton(onClick = {
                        val b = Bars.passage(p.bars)
                        sending = HomeworkTask(p.title, pieceId = p.pieceId, itemId = p.itemId, hash = p.hash, fromBar = b?.first, toBar = b?.last)
                    }) { Text("Mandar") }
                }
            }
            if (r.courses.isNotEmpty()) SectionCard {
                Label("Por dónde va")
                for (c in r.courses) {
                    Text(c.title, fontWeight = FontWeight.Bold)
                    Progress(c.progress)
                    Text("${(c.progress * 100).toInt()} % · ${c.unit}", style = MaterialTheme.typography.bodySmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val now = remember(c) { com.pianopro.core.teaching.StudentLessons(c).current }
                        if (now != null) Button(onClick = { vm.go(Screen.StudentLessonS(uid, now.id)) }) { Text("Ver su lección") }
                        OutlinedButton(onClick = { vm.go(Screen.StudentCourseS(uid, c.id)) }) { Text("Todas las lecciones") }
                    }
                }
            }
            PiecesCard(r) { p -> vm.go(Screen.StudentExerciseS(uid, p.itemId, p.pieceId)) }
            TakesCard(vm, r)
            EvalsCard(r)
        }
        TextButton(onClick = { leaving = true }) { Text("Dejar de ser su profesor") }
        sending?.let { start ->
            HomeworkDialog(vm, link.name, r, start, { sending = null }) { task, song ->
                sending = null
                sendHomework(vm, app, link, task, song)
            }
        }
    }
    if (leaving) AlertDialog(onDismissRequest = { leaving = false }, title = { Text("¿Dejar de ser su profesor?") },
        text = { Text("Dejarás de ver su progreso y se borrarán los deberes que le mandaste. Seguiréis siendo amigos.") },
        confirmButton = { TextButton(onClick = { leaving = false; online(vm) { room.removeStudent(uid); if (vm.current == Screen.StudentS(uid)) vm.back() } }) { Text("Dejarlo") } },
        dismissButton = { TextButton(onClick = { leaving = false }) { Text("Cancelar") } })
}

/** Lo que el alumno ha aplazado: por qué, su comentario y si ya lo ha superado. [onOpen] = abrir ese ejercicio. */
@Composable
internal fun NoticesCard(r: StudentReport, onOpen: ((itemId: String, pieceId: String?) -> Unit)? = null) {
    val list = r.notices.orEmpty()
    if (list.isEmpty()) return
    var all by remember { mutableStateOf(false) }
    // Lo pendiente, entero; lo ya superado, al desplegar
    val pending = list.filter { it.resolvedAt == null }
    SectionCard {
        Label("Ejercicios aplazados")
        if (pending.isEmpty()) Text("Ahora no tiene ninguno pendiente.")
        for (n in if (all) list else pending) Column(if (onOpen == null) Modifier.fillMaxWidth() else Modifier.fillMaxWidth().clickable { onOpen(n.itemId, n.pieceId) }) {
            Text(n.title, fontWeight = FontWeight.Bold)
            Text(listOf(n.where, LastActivity.whenLabel(n.at), if (n.resolvedAt != null) "ya superado" else "").filter { it.isNotBlank() }.joinToString(" · "), style = MaterialTheme.typography.bodySmall)
            Text(n.label + if (n.comment.isBlank()) "" else ": «${n.comment}»")
            if (onOpen != null) Text("Ver el ejercicio ›", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, color = Navy)
        }
        if (list.size > pending.size) TextButton(onClick = { all = !all }) { Text(if (all) "Ver solo lo pendiente" else "Ver también lo superado") }
    }
}

/** Lo estudiado en las dos últimas semanas. Al tocar un día se ven sus minutos. */
@Composable
private fun TimeCard(r: StudentReport) {
    val t = today()
    val week = r.minutes(t - 6, t); val before = r.minutes(t - 13, t - 7)
    var picked by remember { mutableIntStateOf(13) }
    val days = remember(r, t) { (0L..13L).map { i -> (t - 13 + i).let { d -> d to r.minutes(d, d) } } }
    val top = maxOf(10, days.maxOf { it.second })
    SectionCard {
        Label("Tiempo de estudio")
        Text(minutesText(week), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = Navy)
        Text("en los últimos 7 días, repartidos en ${r.daysStudied(t - 6, t)}. Los 7 anteriores: ${minutesText(before)}.", style = MaterialTheme.typography.bodyMedium)
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            days.forEachIndexed { i, (d, m) ->
                Column(Modifier.weight(1f).clickable { picked = i }.semantics { contentDescription = "${dayText(d)}: ${minutesText(m)}" }, horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.fillMaxWidth().height(90.dp), contentAlignment = Alignment.BottomCenter) {
                        if (m > 0) Box(Modifier.width(18.dp).height((90f * m / top).coerceAtLeast(3f).dp)
                            .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp)).background(if (i == picked) Gold else Navy))
                    }
                    Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFFD9D4C8)))
                    Text(LocalDate.ofEpochDay(d).format(DateTimeFormatter.ofPattern("EEEEE", ES)), fontSize = 11.sp, color = Soft, textAlign = TextAlign.Center)
                }
            }
        }
        val (d, m) = days[picked]
        Text("${dayText(d).replaceFirstChar { it.uppercase() }}: ${if (m == 0) "sin estudio" else minutesText(m)}", style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun PiecesCard(r: StudentReport, onOpen: (com.pianopro.core.teaching.PieceLine) -> Unit) {
    if (r.pieces.isEmpty()) return
    var all by remember { mutableStateOf(false) }
    SectionCard {
        Label("Qué ha estudiado")
        for (p in if (all) r.pieces else r.pieces.take(6)) {
            // Lo de un curso se abre: ahí está el ejercicio entero, con sus evaluaciones
            val exercise = remember(p.itemId) { com.pianopro.core.teaching.StudentLessons.stepOf(p.itemId) != null }
            Row(if (exercise) Modifier.clickable { onOpen(p) } else Modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f)) {
                Text(p.title + if (exercise) " ›" else "", fontWeight = FontWeight.Bold)
                Text(listOfNotNull(LastActivity.whenLabel(p.lastAt), if (p.minutes > 0) minutesText(p.minutes) else null,
                    when (p.tries) { 0 -> "sin evaluar"; 1 -> "1 evaluación"; else -> "${p.tries} evaluaciones" }, if (p.passed) "superada" else null).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall)
                r.evals.firstOrNull { com.pianopro.core.curriculum.stageBase(it.pieceId) == com.pianopro.core.curriculum.stageBase(p.pieceId) }?.let { FailsLine(it, "En la última falla en") }
            }
            GradeBadge(p.best)
            }
        }
        if (r.pieces.size > 6) TextButton(onClick = { all = !all }) { Text(if (all) "Ver menos" else "Ver todas (${r.pieces.size})") }
        Text("El tiempo es de las últimas 8 semanas y la nota es la mejor.", style = MaterialTheme.typography.bodySmall, color = Soft)
    }
}

/** Lo que el alumno deja oír: de cada obra, la mejor y la última a tempo y con qué empezó. */
@Composable
private fun TakesCard(vm: MainViewModel, r: StudentReport) {
    if (r.takes.isEmpty()) return
    var all by remember { mutableStateOf(false) }
    val state by vm.player.state.collectAsStateWithLifecycle()
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { vm.stopTakes() } }
    val works = remember(r) { r.takes.groupBy { it.work }.values.map { l ->
        // En el orden en que llegan: la mejor, la última y la primera. Las de versiones anteriores no lo dicen: la más reciente, delante
        if (l.all { it.role.isEmpty() }) l.sortedByDescending { it.at } else l
    } }
    SectionCard {
        Label("Escuchar cómo toca")
        for (w in if (all) works else works.take(4)) {
            Text(com.pianopro.core.curriculum.stageTitle(w.first().title), fontWeight = FontWeight.Bold)
            for (t in w) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val key = "alumno-${t.at}"
                val on = state.playing && state.pieceKey == key
                Column(Modifier.weight(1f)) {
                    Text(listOf(t.role, t.speed).filter { it.isNotBlank() }.joinToString(" · ").replaceFirstChar { it.uppercase() }.ifEmpty { "Grabación" }, style = MaterialTheme.typography.bodyMedium)
                    Text(listOf(LastActivity.whenLabel(t.at), t.how).filter { it.isNotBlank() }.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = Soft)
                }
                GradeBadge(t.nota)
                TextButton(onClick = {
                    vm.stopTakes()
                    if (!on) t.performance()?.let { vm.playPerformance(it, key) } ?: run { vm.toast = "Esta grabación no se puede leer." }
                }) { Text(if (on) "■ Parar" else "▶ Escuchar") }
            }
        }
        if (works.size > 4) TextButton(onClick = { all = !all }) { Text(if (all) "Ver menos" else "Ver todas (${works.size})") }
    }
}

/** En qué falló una evaluación, en una línea. */
@Composable
private fun FailsLine(e: com.pianopro.core.teaching.EvalLine, label: String) {
    val fails = e.detail?.fails.orEmpty()
    if (fails.isNotEmpty()) Text("$label: ${fails.joinToString("; ")}.", style = MaterialTheme.typography.bodySmall)
}

/** Una evaluación del alumno: la nota, en qué falló y, al tocarla, cada criterio y lo que le dijo la app. */
@Composable
internal fun EvalRow(e: com.pianopro.core.teaching.EvalLine, title: Boolean = true) {
    var open by androidx.compose.runtime.saveable.rememberSaveable(e.at) { mutableStateOf(false) }
    val d = e.detail
    Column(if (d == null) Modifier.fillMaxWidth() else Modifier.fillMaxWidth().clickable { open = !open }, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!e.reading) GradeBadge(e.nota)
            Column(Modifier.weight(1f)) {
                if (title) Text(e.title, fontWeight = FontWeight.Bold)
                Text(listOf(LastActivity.whenLabel(e.at), e.hands, e.summary).filter { it.isNotBlank() && it != "—" }.joinToString(" · "), style = MaterialTheme.typography.bodySmall)
                if (e.reading) Text("Lectura a primera vista, sin nota.", style = MaterialTheme.typography.bodySmall) else FailsLine(e, "Falla en")
                if (e.bars.isNotEmpty()) Text("Dónde: " + Bars.text(e.bars), style = MaterialTheme.typography.bodySmall)
            }
            if (e.passed) Text("Superada", color = OkGreen, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
            if (d != null) Text(if (open) "▴" else "▾", color = Navy, modifier = Modifier.semantics { contentDescription = if (open) "Ocultar el detalle" else "Ver el detalle" })
        }
        if (open && d != null) {
            for (c in d.criteria) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(c.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    if (c.nota != null) GradeBadge(Math.round(c.nota!! * 4) / 4.0) else Text("—", color = Soft)
                }
                if (c.text.isNotBlank()) Text(c.text, style = MaterialTheme.typography.bodySmall, color = Soft)
            }
            val said = (d.why + d.problems).distinct()
            if (said.isNotEmpty()) {
                Text("Lo que le dijo la app:", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                for (t in said) Text("• $t", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun EvalsCard(r: StudentReport) {
    if (r.evals.isEmpty()) return
    var all by remember { mutableStateOf(false) }
    SectionCard {
        Label("Últimas evaluaciones")
        for (e in if (all) r.evals else r.evals.take(5)) EvalRow(e)
        if (r.evals.size > 5) TextButton(onClick = { all = !all }) { Text(if (all) "Ver menos" else "Ver más") }
    }
}

@Composable
private fun SentHomework(vm: MainViewModel, student: String, list: List<Homework>, r: StudentReport?, onRemove: (Homework) -> Unit) {
    SectionCard {
        Label("Deberes que le has mandado")
        for (h in list.take(12)) {
            val log = r?.homework?.firstOrNull { it.id == h.id }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Dot(if (h.done) OkGreen else if (h.late(today())) BadRed else Gold)
            Column(Modifier.weight(1f)) {
                Text(listOfNotNull(h.task.title, barsOf(h.task), versionOf(h.task)).joinToString(" · "), fontWeight = FontWeight.Bold)
                val state = h.doneAt?.let { at -> "Hecho: ${LastActivity.whenLabel(at)}" + when {
                    !h.task.check -> ""
                    log?.checkedLater(at) == true -> ", marcado a mano, y después comprobado por la app"
                    log?.passedAt != null -> ", comprobado por la app"
                    r?.homework != null && r.at >= at -> ", marcado a mano"
                    else -> ""
                } } ?: h.task.due?.let { (if (h.late(today())) "Sin hacer, era para " else "Para ") + forDay(it) } ?: "Pendiente"
                // Lo que consta en su progreso, lo marque o no
                val trace = r?.let { HomeworkTrace.of(h, it, ZoneId.systemDefault()) }?.let { x ->
                    if (x.minutes == 0 && x.tries == 0) "aún no la ha tocado desde entonces".takeIf { (log?.tries ?: 0) == 0 }
                    else listOfNotNull(if (x.minutes > 0) "${minutesText(x.minutes)} desde entonces" else null,
                        x.best?.takeIf { h.task.fromBar == null }?.let { "mejor nota ${com.pianopro.app.ui.fmtGrade(it)}" }).joinToString(", ")
                }
                Text(listOfNotNull(state, trace).joinToString(" · "), style = MaterialTheme.typography.bodySmall)
            }
            TextButton(onClick = { onRemove(h) }) { Text("Quitar") }
        }
            if (log != null && log.tries > 0) HomeworkAttempts(vm, student, h.task, log)
        }
    }
}

private enum class Source(val label: String) { STUDYING("Lo que estudia"), MINE("Una canción mía"), TEXT("Otra cosa") }

internal fun sendHomework(vm: MainViewModel, app: PianoProApp, to: ClassLink, task: HomeworkTask, song: com.pianopro.core.progress.FunPiece?) =
    online(vm, "Deberes enviados a ${to.name}.") {
        // Una canción mía viaja por la bandeja de Amigos y los deberes dicen cuál es
        if (song == null) app.classroom.send(to.uid, task)
        else {
            val (bytes, hash) = withContext(Dispatchers.IO) { java.io.File(vm.store.funDir, song.fileName).readBytes().let { it to com.pianopro.app.data.AppStore.hashOf(it) } }
            app.classroom.send(to.uid, task.copy(hash = hash, sharedId = app.social.sendSong(to.uid, song.title, song.fileName, bytes)))
        }
    }

/** En la ficha de una obra: si se puede mandar entera a un alumno. [NO_STUDENTS] = no hay ninguno (o no se ha entrado con la cuenta). */
internal enum class SendState { READY, NO_STUDENTS, ONLY_HERE }

@Composable
internal fun sendState(pieceId: String): SendState {
    val app = LocalContext.current.applicationContext as PianoProApp
    val students by app.classroom.students.collectAsStateWithLifecycle()
    val signedIn = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser != null
    return if (!com.pianopro.core.practice.BarMenu.sendable(pieceId)) SendState.ONLY_HERE else if (signedIn && students.any { it.active }) SendState.READY else SendState.NO_STUDENTS
}

@Composable
internal fun SendWhole(vm: MainViewModel, pieceId: String, itemId: String, onDone: () -> Unit) = SendPassage(vm, pieceId, itemId, null, onDone)

/**
 * Mandar como deberes una partitura abierta, entera o los compases [bars]: primero a quién y con qué arreglo, luego lo de siempre, y nada
 * sale hasta pulsar «Enviar».
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SendPassage(vm: MainViewModel, pieceId: String, itemId: String, bars: IntRange?, onDone: () -> Unit) {
    val app = LocalContext.current.applicationContext as PianoProApp
    val all by app.classroom.students.collectAsStateWithLifecycle()
    val students = all.filter { it.active }
    val piece = vm.piece(pieceId) ?: return
    val song = vm.store.currentUser?.funPieces?.firstOrNull { "fun-${it.id}" == pieceId }
    var chosen by remember { mutableStateOf(students.singleOrNull()?.uid) }
    var ready by remember { mutableStateOf(false) }
    val mine = com.pianopro.app.ui.Arrangements.get(pieceId).takeIf { com.pianopro.app.ui.Arrangements.isArranged(piece) }
    var arranged by remember { mutableStateOf(mine != null) }
    val to = students.firstOrNull { it.uid == chosen }
    if (!ready || to == null) AlertDialog(onDismissRequest = onDone, title = { Text(if (bars == null) "¿A quién se la mandas?" else "¿A quién se los mandas?") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("${piece.title}, ${bars?.let { Bars.text(it.toList()) } ?: "la obra entera"}")
                PickList(students.map { it.uid to it.name }, chosen) { chosen = it }
                val report by remember(chosen) { chosen?.let { app.classroom.report(it) } ?: kotlinx.coroutines.flow.flowOf(null) }.collectAsState(null)
                if (mine != null) {
                    Text("Tienes puesto un arreglo. ¿Qué le mandas?", style = MaterialTheme.typography.bodyMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = arranged, onClick = { arranged = true }, label = { Text("Con este arreglo (${mine.describe})") })
                        FilterChip(selected = !arranged, onClick = { arranged = false }, label = { Text("La original") })
                    }
                    if (arranged && to != null && report?.knowsArrangements == false) Text("${to.name} tiene una versión de PianoPRO que no sabe abrir arreglos: le saldría la original. Tiene que actualizarla antes.",
                        style = MaterialTheme.typography.bodySmall, color = BadRed)
                }
                val r = report
                if (to != null && r != null && closedFor(r, itemId, pieceId)) Text("${to.name} todavía no tiene abierto este ejercicio: si se lo mandas, podrá tocarlo cuando llegue a él.",
                    style = MaterialTheme.typography.bodySmall, color = Soft)
            }
        },
        confirmButton = { Button(enabled = to != null, onClick = { ready = true }) { Text("Siguiente") } },
        dismissButton = { TextButton(onClick = onDone) { Text("Cancelar") } })
    else HomeworkDialog(vm, to.name, null, HomeworkTask(piece.title, pieceId = pieceId.takeIf { song == null }, itemId = itemId.takeIf { song == null && it != MainViewModel.FUN_ITEM },
        fromBar = bars?.first, toBar = bars?.last, arrangement = mine?.code?.takeIf { arranged }), onDone, song) { task, fun0 -> sendHomework(vm, app, to, task, fun0); onDone() }
}

/** Mandar deberes: una pieza suya o de su unidad, una canción mía o un texto, con compases, nota y fecha si hacen falta. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun HomeworkDialog(vm: MainViewModel, name: String, r: StudentReport?, start: HomeworkTask, onDismiss: () -> Unit, /** Son compases de esta canción mía. */ mine: com.pianopro.core.progress.FunPiece? = null,
                           /** false = la app no puede comprobarlo (oído, su canción): lo marca el alumno. */ checks: Boolean = true,
                           onSend: (HomeworkTask, com.pianopro.core.progress.FunPiece?) -> Unit) {
    val preset = start.pieceId != null || mine != null
    val refs = remember(r) { (r?.courses.orEmpty().flatMap { it.next } + r?.pieces.orEmpty().map { it.ref }).distinctBy { it.pieceId } }
    val songs = vm.store.currentUser?.funPieces.orEmpty().sortedBy { it.title.trim().lowercase() }
    var source by remember { mutableStateOf(if (refs.isNotEmpty()) Source.STUDYING else Source.TEXT) }
    var piece by remember { mutableStateOf<PieceRef?>(null) }
    var songId by remember { mutableStateOf<String?>(null) }
    var text by remember { mutableStateOf("") }
    var note by remember { mutableStateOf(start.note) }
    var onlyBars by remember { mutableStateOf(start.fromBar != null) }
    var from by remember { mutableStateOf(start.fromBar?.toString() ?: "") }
    var to by remember { mutableStateOf(start.toBar?.toString() ?: "") }
    var due by remember { mutableStateOf<Int?>(null) }
    var speed by remember { mutableStateOf<Int?>(70) }
    val song = songs.firstOrNull { it.id == songId }
    val withPiece = checks && (preset || source != Source.TEXT)
    val f = from.toIntOrNull(); val t = to.toIntOrNull()
    val barsOk = !withPiece || !onlyBars || (f != null && f >= 1 && (to.isBlank() || t != null && t >= f))
    val ready = barsOk && (preset || when (source) { Source.STUDYING -> piece != null; Source.MINE -> song != null; Source.TEXT -> text.isNotBlank() })

    // El diálogo se encoge con el teclado: así «Enviar» no queda debajo, tampoco en horizontal
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Deberes para $name") },
        modifier = Modifier.safeDrawingPadding(), properties = DialogProperties(decorFitsSystemWindows = false),
        text = {
            Column(Modifier.heightIn(max = 640.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (preset) {
                    Text(start.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    versionOf(start)?.let { Text(it.replaceFirstChar { c -> c.uppercase() } + ".", style = MaterialTheme.typography.bodyMedium) }
                    if (mine != null) Text("Se le envía la canción junto con los deberes.", style = MaterialTheme.typography.bodySmall)
                }
                else {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { for (s in Source.entries) FilterChip(selected = source == s, onClick = { source = s }, label = { Text(s.label) }) }
                    when (source) {
                        Source.STUDYING -> if (refs.isEmpty()) Text("Aún no ha llegado lo que estudia.")
                            else PickList(refs.map { it.pieceId to it.title }, piece?.pieceId) { id -> piece = refs.first { it.pieceId == id } }
                        Source.MINE -> if (songs.isEmpty()) Text("No tienes canciones en el Modo diversión.")
                            else { Text("Se le envía la canción junto con los deberes.", style = MaterialTheme.typography.bodySmall); PickList(songs.map { it.id to it.title }, songId) { songId = it } }
                        Source.TEXT -> OutlinedTextField(text, { text = it.take(200) }, label = { Text("Qué tiene que hacer") }, modifier = Modifier.fillMaxWidth())
                    }
                }
                if (withPiece) {
                    Row(Modifier.clickable { onlyBars = !onlyBars }, verticalAlignment = Alignment.CenterVertically) { Checkbox(onlyBars, { onlyBars = it }); Text("Solo unos compases") }
                    if (onlyBars) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(from, { from = it.filter(Char::isDigit).take(4) }, label = { Text("Del") }, singleLine = true, isError = !barsOk,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.width(110.dp))
                        OutlinedTextField(to, { to = it.filter(Char::isDigit).take(4) }, label = { Text("Al") }, singleLine = true, isError = !barsOk,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.width(110.dp))
                    }
                }
                if (withPiece) {
                    Text("Velocidad mínima para darlo por hecho:", style = MaterialTheme.typography.bodyMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (n in listOf(50, 60, 70, 80, 100, null)) FilterChip(selected = speed == n, onClick = { speed = n }, label = { Text(n?.let { "$it %" } ?: "Cualquiera") })
                    }
                    Text("Se marca solo cuando lo toca entero y seguido, sin pararse y con pocos fallos, a esa parte del tempo de la obra o más. Verás sus intentos.",
                        style = MaterialTheme.typography.bodySmall, color = Soft)
                }
                OutlinedTextField(note, { note = it.take(1000) }, label = { Text("Indicaciones (si hacen falta)") }, modifier = Modifier.fillMaxWidth())
                Text("Para cuándo:", style = MaterialTheme.typography.bodyMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for ((n, l) in listOf(null to "Sin fecha", 1 to "Mañana", 3 to "En 3 días", 7 to "En una semana", 14 to "En dos semanas"))
                        FilterChip(selected = due == n, onClick = { due = n }, label = { Text(l) })
                }
            }
        },
        confirmButton = {
            Button(enabled = ready, onClick = {
                val base = when {
                    preset -> start
                    source == Source.STUDYING -> piece!!.let { p -> HomeworkTask(p.title, pieceId = p.pieceId, itemId = p.itemId, hash = r?.pieces?.firstOrNull { it.pieceId == p.pieceId }?.hash) }
                    source == Source.MINE -> HomeworkTask(song!!.title)
                    else -> HomeworkTask(text.trim())
                }
                val bars = withPiece && onlyBars
                onSend(base.copy(note = note.trim(), fromBar = if (bars) f else null, toBar = if (bars) t ?: f else null, due = due?.let { today() + it },
                    check = withPiece, minTempo = speed.takeIf { withPiece }),
                    mine ?: song.takeIf { !preset && source == Source.MINE })
            }) { Text("Enviar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } })
}

@Composable
private fun PickList(options: List<Pair<String, String>>, chosen: String?, onPick: (String) -> Unit) {
    Column(Modifier.fillMaxWidth().heightIn(max = 220.dp).verticalScroll(rememberScrollState())) {
        for ((id, title) in options) Row(Modifier.fillMaxWidth().clickable { onPick(id) }, verticalAlignment = Alignment.CenterVertically) {
            RadioButton(selected = id == chosen, onClick = { onPick(id) }); Text(title, Modifier.weight(1f))
        }
    }
}
