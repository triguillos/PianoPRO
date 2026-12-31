package com.pianopro.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pianopro.app.practice.PracticeMode
import com.pianopro.app.ui.BadRed
import com.pianopro.app.ui.Label
import com.pianopro.app.ui.MainViewModel
import com.pianopro.app.ui.Navy
import com.pianopro.app.ui.OkGreen
import com.pianopro.app.ui.PScaffold
import com.pianopro.app.ui.PianoRoll
import com.pianopro.app.ui.Screen
import com.pianopro.app.ui.SectionCard
import com.pianopro.app.ui.SheetMusic

/**
 * Modo ensayo: eliges mano y compases; la app toca la otra mano, espera tus notas o te sigue al ritmo,
 * repite en bucle, sube el tempo cuando aciertas y te dice qué compases te cuestan más.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PracticeScreen(vm: MainViewModel, pieceId: String, itemId: String) {
    val piece = vm.piece(pieceId) ?: return
    val pr = vm.practice
    val connected = vm.midi.connected.collectAsStateWithLifecycle()
    val canSend = vm.midi.canSend.collectAsStateWithLifecycle()
    DisposableEffect(Unit) { onDispose { pr.stop() } }
    // Botón «Progresar» abajo, fuera de la zona de la partitura (no la tapa): aparece cuando el paso está superado.
    val progressBtn = remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }
    // Hay un ensayo en marcha: abajo, siempre a mano, el botón «Pausa» / «Continuar».
    val sessionOn = remember { mutableStateOf(false) }
    var teacher by remember { mutableStateOf(false) }
    // Fuera de la partitura: al elegir otro arreglo se carga otra vez, y los ajustes tienen que seguir abiertos
    var settingsOpen by androidx.compose.runtime.saveable.rememberSaveable(pieceId) { mutableStateOf(false) }
    PScaffold(vm, "Ensayar: ${piece.title}", actions = { com.pianopro.app.ui.TeacherButton { teacher = true } }, sheetButton = false, bottomBar = { RehearsalBar(vm, progressBtn.value, sessionOn.value) }) {
        WithScore(vm, piece, arranger = false, playability = false) { score ->
            val r = rememberRehearsal(vm, piece, pieceId, itemId, score, connected, canSend)
            r.Effects(progressBtn, sessionOn)
            r.RestDialog()
            if (teacher) com.pianopro.app.ui.TeacherDialog(score, r.target, piece.title, piece.composer, errorsKey = r.progKey,
                errorsByBar = if (pr.running) pr.errorsByBar else emptyMap(),
                onPractice = { f, t, h -> teacher = false; r.practicePassage(f, t, h) },
                onExercise = { spec -> teacher = false; pr.stop(); vm.go(Screen.PieceS(com.pianopro.app.ui.TeacherLink.openExercise(spec), MainViewModel.FUN_ITEM)) },
                onDismiss = { teacher = false })

            if (r.connected == null) SectionCard {
                Text("Conecta el piano por USB: el ensayo necesita oír lo que tocas.", color = BadRed)
                NoPianoButtons(vm, piece.id, itemId)
            }
            HomeworkPracticeCard(vm, piece, score, r.session, r.connected != null) { bars -> r.startHomework(bars) }
            if (!r.session) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = r.guided, onClick = { r.guided = true }, label = { Text("Ensayo guiado") })
                FilterChip(selected = !r.guided, onClick = { r.guided = false; r.guideOn = false }, label = { Text("Ensayo libre") })
                FilterChip(selected = settingsOpen, onClick = { settingsOpen = !settingsOpen }, label = { Text(if (settingsOpen) "Ajustes ▴" else "Ajustes ▾") })
            }
            if (r.session) r.SessionCard() else if (r.guided) r.GuidedCard() else r.FreeCard()
            r.PaceCards(settingsOpen)
            r.Settings(settingsOpen)
            r.Sheet()
            if (!r.session) r.Tips()
        }
    }
}

/** Abajo, siempre a mano: «Pausa» / «Continuar» con el ensayo en marcha y «Progresar» cuando el paso está superado. */
@Composable
private fun RehearsalBar(vm: MainViewModel, pb: Pair<String, () -> Unit>?, sessionOn: Boolean) {
    val pr = vm.practice
    val paused = com.pianopro.app.practice.PauseClock.paused
    if (pb != null || sessionOn) androidx.compose.material3.Surface(shadowElevation = 8.dp, color = MaterialTheme.colorScheme.surface) {
        // navigationBarsPadding: la app dibuja bajo las barras del sistema; sin esto el botón quedaba tapado
        Column(Modifier.navigationBarsPadding().fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (sessionOn && paused) Text("⏸  EN PAUSA · no escucho lo que tocas", modifier = Modifier.fillMaxWidth()
                .background(Color(0xFFFFE08A), androidx.compose.foundation.shape.RoundedCornerShape(8.dp)).padding(vertical = 6.dp),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center, fontWeight = FontWeight.Bold, color = Navy, fontSize = 18.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (sessionOn) Button(onClick = { pr.togglePause() }, modifier = Modifier.weight(1f).height(52.dp),
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = if (paused) OkGreen else Navy)) {
                    Text(if (paused) "▶ Continuar" else "⏸ Pausa", fontSize = 17.sp, fontWeight = FontWeight.Bold)
                }
                if (pb != null) Button(onClick = pb.second, modifier = Modifier.weight(if (sessionOn) 1.4f else 1f).height(52.dp),
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = OkGreen)) {
                    Text("Progresar ▶  ${pb.first}", fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 2)
                }
            }
        }
    }
}

/** Metrónomo, cómo va el ensayo libre y el compás que más cuesta. */
@Composable
private fun Rehearsal.PaceCards(settingsOpen: Boolean) {
    // Metrónomo libre (como en el resto de la app) para «Esperar mis notas»; en «Al ritmo» el ensayo lleva
    // su propio metrónomo, que sigue al tempo del ensayo cuando sube.
    // Antes de empezar, sus mandos están en «Ajustes», salvo que ya esté sonando.
    if (if (guided) !task.atTempo else mode == PracticeMode.WAIT) {
        MetronomeSound(vm, "ensayo-${piece.id}", target * pr.waitSpeed, score.beatsPerMeasureNum)
        if (session || settingsOpen || vm.metronomeOn) SectionCard { MetronomeControls(vm) }
    }
    if (!guided) pr.message?.let { msg -> SectionCard { Label("Cómo vas"); Text(msg) } }
    val worst = pr.errorsByBar.entries.sortedByDescending { it.value }.firstOrNull()?.takeIf { it.value >= 2 }
    if (!pr.running && !guided && worst != null) OutlinedButton(onClick = { fromBar = worst.key; toBar = worst.key; loop = true; mode = PracticeMode.WAIT }) {
        Text("Ensayar solo el compás ${worst.key}")
    }
}

/** La partitura, lo que viene detrás y el rollo de piano. */
@Composable
private fun Rehearsal.Sheet() {
    val shownFrom = if (guided) task.fromBar else fromBar
    AppScore(score) {
        // Siempre las dos manos; los compases que tocas, sombreados solo en la mano que ensayas
        SheetMusic(score, cursorBeat = pr.cursorBeat, cursorWrong = pr.cursorWrong, cursorHint = pr.cursorHint,
            shadeBars = if (guided) task.fromBar..task.toBar else fromBar..toBar,
            shadeHand = shownHand, follow = pr.follow,
            followIdleBeat = if (shownFrom <= 1) 0.0 else score.measureStart(shownFrom),
            bars = com.pianopro.app.ui.rememberBarMenu(vm, piece.id, itemId, rehearsing = { pr.running || guideOn }, onRehearse = { practicePassage(it.first, it.last, null); true }))
    }
    if (!pr.running) com.pianopro.app.ui.RecommendedExercises(piece, score, target) { spec -> pr.stop(); vm.go(Screen.PieceS(com.pianopro.app.ui.TeacherLink.openExercise(spec), MainViewModel.FUN_ITEM)) }
    if (!pr.running) com.pianopro.app.ui.NextStepButton(vm, piece.id, itemId, primary = false)
    Fold("Rollo de piano", "las notas como en un vídeo") {
        PianoRoll(remember(score, shownHand) { score.filterHands(shownHand) }, playheadBeat = pr.cursorBeat)
    }
}

/** Cómo funciona el ensayo y algunos consejos. */
@Composable
private fun Rehearsal.Tips() {
    Fold(if (guided) "Cómo funciona el ensayo guiado" else "Consejos para ensayar", if (guided) "los pasos y algunos consejos" else "cómo repartir el trabajo") {
        if (guided) Text("Primero una pasada para conocer la obra y lo más difícil; después, frase a frase: ${if (twoHands) "mano derecha, mano izquierda, manos juntas sin prisa, manos juntas al ritmo" else "sin prisa, al ritmo"} y encadenar con la anterior. " +
                (if (tramos != null) "La obra va por tramos: al acabar uno lo afianzas, lo dejas reposar y otro día compruebas si sale a la primera. Lo que ya has superado en el Tutor no se repite. " else "") +
                "Cuando lo tocas bien varias veces seguidas aparece abajo el botón «Progresar»; si no lo pulsas, seguimos con lo mismo. Si te atascas en un compás, lo ensayamos aparte; y si tropiezas al pasar de una frase a otra, ensayamos esa unión.",
                style = MaterialTheme.typography.bodySmall)
        Text("• Primero cada mano por separado y despacio; cuando salga sin fallos, las dos juntas.\n" +
            "• Ensaya en trozos de 2 a 4 compases y únelos poco a poco.\n" +
            "• Sube el tempo solo cuando aciertes casi todo: la velocidad llega sola.\n" +
            "• Fíjate en las frases: respira al final de cada una, como si cantaras, y no cortes en medio.",
            style = MaterialTheme.typography.bodySmall)
    }
}
