package com.pianopro.app.ui.screens

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pianopro.app.ui.Label
import com.pianopro.app.ui.MainViewModel
import com.pianopro.app.ui.PScaffold
import com.pianopro.app.ui.Screen
import com.pianopro.app.ui.SectionCard
import com.pianopro.core.curriculum.UnitCourse
import com.pianopro.core.curriculum.UnitCourses
import com.pianopro.core.progress.Placement
import com.pianopro.core.progress.PlacementTest
import com.pianopro.core.progress.UserProfile

/** Entrada a la prueba de nivel en la pantalla del curso (o lo que ya convalidó, con la opción de quitarlo). */
@Composable
fun PlacementCard(vm: MainViewModel, c: UnitCourse, user: UserProfile) {
    val placed = user.placedUnits[c.id] ?: 0
    var undo by remember { mutableStateOf(false) }
    SectionCard {
        Text(if (placed > 0) "Prueba de nivel hecha" else "¿Ya sabes tocar?", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        Text(if (placed > 0) "Se dan por superadas todas las unidades hasta «${c.units[minOf(placed, c.units.size) - 1].step.title}»."
            else "Haz la prueba de nivel: tocas unas pocas obras del curso y te saltas las unidades que ya dominas. Son unos 15 minutos.",
            style = MaterialTheme.typography.bodySmall)
        OutlinedButton(onClick = { vm.go(Screen.PlacementS(c.id)) }) {
            Text(if (c.id in user.placement) "Seguir con la prueba de nivel" else if (placed > 0) "Repetir la prueba de nivel" else "Hacer la prueba de nivel") }
        if (placed > 0) TextButton(onClick = { undo = true }) { Text("Quitar la convalidación") }
    }
    if (undo) AlertDialog(onDismissRequest = { undo = false },
        title = { Text("¿Quitar la convalidación?") },
        text = { Text("Las unidades que te saltaste vuelven a estar pendientes. Lo que hayas superado tocando no se pierde.") },
        confirmButton = { TextButton(onClick = { undo = false; vm.store.setPlacedUnits(c.id, 0) }) { Text("Quitar") } },
        dismissButton = { TextButton(onClick = { undo = false }) { Text("Cancelar") } })
}

/** La prueba de nivel: una obra cada vez, y al final por dónde empezar. */
@Composable
fun PlacementScreen(vm: MainViewModel, courseId: String) {
    val user = vm.store.data.collectAsStateWithLifecycle().value.currentUser ?: return
    val c = UnitCourses.course(courseId) ?: return
    val test = user.placement[courseId]
    PScaffold(vm, "Prueba de nivel") {
        if (test == null) {
            SectionCard {
                Label(c.title)
                Text("Te propongo una obra del curso. Mírala, pruébala un momento si quieres y evalúala. Según cómo salga, la siguiente será más difícil o más fácil.")
                Text("Para darla por buena basta un 7, con las dos manos y al 80 % del tempo. Tienes ${Placement.TRIES} intentos en cada una. Si ves que no te sale, dilo y pasamos a una más fácil.")
                Text("Al final, las unidades que ya dominas quedan superadas y empiezas por la siguiente. Puedes dejarla a medias y seguir otro día.", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
            }
            Button(onClick = { vm.store.setPlacement(courseId, PlacementTest(System.currentTimeMillis())) }, modifier = Modifier.fillMaxWidth()) { Text("Empezar la prueba") }
            return@PScaffold
        }
        when (val s = remember(user, test) { Placement.state(user, c, test) }) {
            is Placement.State.Ask -> {
                SectionCard(container = MaterialTheme.colorScheme.secondaryContainer) {
                    Label("Obra ${s.asked + 1}" + if (s.tried > 0) " · te queda ${Placement.TRIES - s.tried} intento" else "")
                    Text(s.piece.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("De la unidad «${s.unit.step.title}»", style = MaterialTheme.typography.bodySmall)
                    Button(onClick = { vm.go(Screen.PieceS(s.piece.id, MainViewModel.FUN_ITEM)) }, modifier = Modifier.fillMaxWidth()) { Text("Abrir la obra y evaluarla") }
                    OutlinedButton(onClick = { vm.store.setPlacement(courseId, test.copy(skipped = test.skipped + s.piece.id)) }, modifier = Modifier.fillMaxWidth()) {
                        Text("No me sale: probar una más fácil") }
                }
                Text("Después de evaluarla, pulsa «Seguir con la prueba» y te propongo la siguiente.", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                TextButton(onClick = { vm.store.setPlacement(courseId, null); vm.back() }) { Text("Dejar la prueba sin cambiar nada") }
            }
            is Placement.State.Done -> {
                SectionCard(container = MaterialTheme.colorScheme.secondaryContainer) {
                    Label("Resultado")
                    Text(if (s.units == 0) "Lo mejor es empezar el curso desde la primera unidad." else if (s.next == null) "Dominas todo el curso." else "Puedes empezar por «${s.next!!.step.title}».",
                        style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    if (s.units > 0) Text("Las unidades anteriores quedan superadas. Puedes abrirlas cuando quieras, y quitar la convalidación desde la pantalla del curso.", style = MaterialTheme.typography.bodySmall)
                    Button(onClick = { vm.store.setPlacedUnits(courseId, s.units); vm.back() }, modifier = Modifier.fillMaxWidth()) { Text(if (s.units == 0) "Entendido" else "Aceptar y empezar por ahí") }
                    if (s.units > 0) OutlinedButton(onClick = { vm.store.setPlacement(courseId, null); vm.back() }, modifier = Modifier.fillMaxWidth()) { Text("Prefiero no saltarme nada") }
                }
            }
        }
    }
}
