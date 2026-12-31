package com.pianopro.app.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.TextButton
import androidx.compose.runtime.DisposableEffect
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pianopro.app.audio.Output
import com.pianopro.app.ui.BadRed
import com.pianopro.app.ui.Gold
import com.pianopro.app.ui.GradeBadge
import com.pianopro.app.ui.Label
import com.pianopro.app.ui.MainViewModel
import com.pianopro.app.ui.Navy
import com.pianopro.app.ui.OkGreen
import com.pianopro.app.ui.PScaffold
import com.pianopro.app.ui.PianoRoll
import com.pianopro.app.ui.SheetMusic
import com.pianopro.app.ui.Dot
import com.pianopro.core.progress.Retention
import com.pianopro.core.eval.EvalMarks
import com.pianopro.app.ui.RecState
import com.pianopro.app.ui.Screen
import com.pianopro.app.ui.SectionCard
import com.pianopro.app.ui.fmtGrade
import com.pianopro.app.ui.gradeColor
import com.pianopro.core.curriculum.Piece
import com.pianopro.core.curriculum.PieceSource
import com.pianopro.app.ui.text
import com.pianopro.core.model.HandSelection
import com.pianopro.core.model.Score
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/** Carga la partitura de una pieza mostrando progreso o error. [keep]: al cambiar de arreglo se sigue viendo la de antes hasta tener la nueva. */
@Composable
internal fun WithScore(vm: MainViewModel, piece: Piece, arranger: Boolean = true, keep: Boolean = false, content: @Composable (Score) -> Unit) {
    val arrangement = com.pianopro.app.ui.Arrangements.get(piece.id)
    var score by remember(piece.id, if (keep) null else arrangement) { mutableStateOf<Score?>(null) }
    var error by remember(piece.id) { mutableStateOf<String?>(null) }
    var attempt by remember(piece.id) { mutableIntStateOf(0) }
    if (arranger) com.pianopro.app.ui.ArrangerSelector(piece, vm = vm)
    com.pianopro.app.ui.PlayabilityCard(vm, piece)
    com.pianopro.app.ui.screens.HandFitCard(vm, piece)
    LaunchedEffect(piece.id, attempt, arrangement) {
        // Al girar la tablet la pantalla se crea otra vez: si se está tocando con la banda, la banda sigue
        if (vm.rec !is RecState.Waiting && vm.rec !is RecState.Recording) vm.stop()
        error = null
        runCatching { vm.loadScore(piece) }.onSuccess { score = it }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it; score = null; error = it.message ?: it.toString() }
    }
    when {
        score != null -> content(score!!)
        error != null -> SectionCard {
            Text("No se pudo cargar la partitura: $error", color = BadRed)
            if (piece.source is PieceSource.Mutopia) Text("La primera vez hace falta conexión a Internet para descargarla de Mutopia.", style = MaterialTheme.typography.bodySmall)
            Button(onClick = { attempt++ }) { Text("Reintentar") }
        }
        else -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            CircularProgressIndicator(Modifier.width(24.dp).height(24.dp)); Text("Cargando partitura…")
        }
    }
}

@Composable
private fun HandChips(vm: MainViewModel, score: Score) {
    if (!(score.hasLeftHand && score.hasRightHand)) { vm.hands = HandSelection.BOTH; return }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (h in HandSelection.values()) FilterChip(selected = vm.hands == h, onClick = { vm.hands = h }, label = { Text(h.etiqueta) })
    }
}

@Composable
fun PieceScreen(vm: MainViewModel, pieceId: String, itemId: String) {
    val ctx = LocalContext.current
    val piece = vm.piece(pieceId) ?: return
    val playState by vm.player.state.collectAsStateWithLifecycle()
    val canSend by vm.midi.canSend.collectAsStateWithLifecycle()
    val data by vm.store.data.collectAsStateWithLifecycle()
    val history = data.currentUser?.history.orEmpty().filter { it.pieceId == pieceId }.sortedByDescending { it.timestamp }
    var teacher by remember { mutableStateOf(false) }
    var pdf by remember { mutableStateOf(false) }
    // «Opciones»: si está abierto, qué fila se ve desplegada y si se enseña el rollo. Aquí, para que no se pierda al girar ni al cambiar de arreglo
    var menuOpen by androidx.compose.runtime.saveable.rememberSaveable(pieceId) { mutableStateOf(false) }
    var menuRow by androidx.compose.runtime.saveable.rememberSaveable(pieceId) { mutableStateOf<String?>(null) }
    var rollOn by androidx.compose.runtime.saveable.rememberSaveable(pieceId) { mutableStateOf(false) }
    PScaffold(vm, piece.title, sheetButton = false) {
        Text(piece.composer + (piece.note?.let { com.pianopro.app.ui.ExerciseHints.inReview(it, com.pianopro.app.ui.NextStep.freshToday(vm, itemId, piece.id)) }?.let { " · $it" } ?: ""), style = MaterialTheme.typography.bodyMedium, color = Color(0xFF5A6270))
        // La obra sustituye a la recomendada, que no se puede incluir: se dice con claridad
        piece.aviso?.let { SectionCard(container = MaterialTheme.colorScheme.secondaryContainer) { Text("ℹ️ $it", style = MaterialTheme.typography.bodyMedium) } }
        StudyCard(vm, piece.id)
        WithScore(vm, piece, arranger = false, keep = true) { score ->
            val target = vm.scores.targetTempo(piece, score)
            val playing = playState.playing && playState.pieceKey == piece.id
            com.pianopro.app.ui.StarRating(vm, piece, score)
            if (pdf) com.pianopro.app.ui.PdfExportDialog(score, piece.title, piece.composer) { pdf = false }
            if (teacher) com.pianopro.app.ui.TeacherDialog(score, target, piece.title, piece.composer,
                errorsKey = com.pianopro.app.ui.Arrangements.progressKey(piece),
                onExercise = { spec -> teacher = false; vm.go(Screen.PieceS(com.pianopro.app.ui.TeacherLink.openExercise(spec), MainViewModel.FUN_ITEM)) },
                onPractice = { f, t, h ->
                    teacher = false
                    com.pianopro.app.ui.TeacherLink.pending = com.pianopro.app.ui.TeacherLink.Passage(piece.id, f, t, h)
                    vm.go(Screen.PracticeS(piece.id, itemId))
                }, onTutor = { teacher = false; vm.go(Screen.TutorS(piece.id, itemId)) },
                onDismiss = { teacher = false })
            val startOfDay = remember { java.time.LocalDate.now().atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli() }
            // Qué se pide en este ejercicio y la teoría de su unidad (solo en los ejercicios de una lección)
            com.pianopro.app.ui.ExerciseBrief(vm, piece, itemId, review = Retention.today(history, startOfDay) == Retention.Today.PENDING)
            // Un botón principal, el del siguiente paso: ensayar hasta tenerla, evaluar, y pasar a la siguiente cuando está superada
            // En la prueba de nivel se evalúa sin ensayar, y aunque la pieza ya se superara antes
            val placement = remember(piece.id, itemId, data) { com.pianopro.app.ui.NextStep.placementCourse(vm, piece.id, itemId) }
            val testing = placement != null
            val tried = placement?.let { c -> data.currentUser?.placement?.get(c)?.let { t -> history.any { it.timestamp >= t.startedAt } } } == true
            val ready = testing || remember(piece.id, com.pianopro.app.ui.Arrangements.get(piece.id), history.size) {
                // La técnica es corta: basta con haberla ensayado una vez
                piece.source is PieceSource.Tecnica && (history.isNotEmpty() || GuidedStore.rehearsed(ctx.getSharedPreferences("ensayo_guiado", android.content.Context.MODE_PRIVATE), data.currentUser?.id, com.pianopro.app.ui.Arrangements.progressKey(piece))) || history.any { it.nota >= 6.0 } ||
                    GuidedStore.ready(ctx.getSharedPreferences("ensayo_guiado", android.content.Context.MODE_PRIVATE), com.pianopro.app.ui.Arrangements.progressKey(piece), target, piece.id)
            }
            val wasPassed = !testing && history.any { it.superado }
            // Superada otro día y sin tocar hoy: lo que toca es repasarla evaluándola una vez
            val today = if (testing) Retention.Today.NEW else Retention.today(history, startOfDay)
            val review = wasPassed && today == Retention.Today.PENDING
            val passed = wasPassed && !review
            val pianoOn = vm.midi.connected.collectAsStateWithLifecycle().value != null
            val pad = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp)
            SectionCard {
                var sending by androidx.compose.runtime.saveable.rememberSaveable(piece.id) { mutableStateOf(false) }
                val hasStudents = canSendWhole(piece.id)
                val evaluate = { vm.go(Screen.EvaluateS(piece.id, itemId)) }
                val rehearse = { vm.go(Screen.PracticeS(piece.id, itemId)) }
                // Siempre la misma forma: un botón principal, el Tutor, escucharla y, en «Más», lo demás
                if (!pianoOn && testing) Text("Para hacer la prueba de nivel, conecta el piano por USB.")
                else if (!pianoOn) NoPianoButtons(vm, piece.id, itemId)
                else if (passed) OutlinedButton(onClick = evaluate, modifier = Modifier.fillMaxWidth().height(50.dp)) { Text("Repetirla", fontSize = 17.sp, fontWeight = FontWeight.Bold) }
                else Button(onClick = if (ready || review) evaluate else rehearse, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                    Text(if (review) "Tocarla" else if (ready) "Evaluar" else "Ensayar", fontSize = 17.sp, fontWeight = FontWeight.Bold) }
                when {
                    today == Retention.Today.ROUGH -> "Ya la has tocado hoy. Ha costado un poco más, y es normal. Puedes repetirla, ensayar un trozo o seguir con lo siguiente."
                    passed && today == Retention.Today.HELD -> "Ya la has tocado hoy, y ha salido. Puedes repetirla o pasar a lo siguiente."
                    passed -> "Ya la tienes superada. Puedes seguir puliéndola o pasar a lo siguiente."
                    review -> "Ya es tuya. Tócala de principio a fin para que no se te olvide: con eso ya cuenta, y vale la mejor del día."
                    testing -> if (tried) "Prueba de nivel: ya la has evaluado. Sigue con la prueba." else "Prueba de nivel: evalúala cuando quieras."
                    !pianoOn -> null   // sin piano, el botón principal es otro
                    ready -> "Ya puedes evaluarla."
                    else -> "Aquí la practicas paso a paso. Cuando la tengas, este botón será «Evaluar». Si prefieres que te la enseñe, abre el Tutor."
                }?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Color(0xFF5A6270)) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (pianoOn) Button(onClick = { vm.go(Screen.TutorS(piece.id, itemId)) }, contentPadding = pad, modifier = Modifier.weight(1f).height(48.dp),
                        colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Navy)) {
                        Text("👩‍🏫  Tutor", maxLines = 1, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(onClick = {
                        if (playing) vm.stop() else {
                            val s = if (target < score.baseTempo) score.copy(tempos = score.tempos.map { it.copy(bpm = it.bpm * target / score.baseTempo) }) else score
                            vm.play(piece, s)
                        }
                    }, contentPadding = pad, modifier = Modifier.weight(1f).height(48.dp)) { Text(if (playing) "■ Parar" else "▶ Escuchar", maxLines = 1) }
                    MoreButton(Modifier.weight(1f), pad, listOfNotNull(
                        More("Ensayar", "la practicas por partes, a tu ritmo", rehearse).takeIf { ready || review || passed || !pianoOn },
                        More("Evaluar", "la tocas entera y te digo cómo ha ido", evaluate).takeIf { !pianoOn || !(ready || review || passed) },
                        More("Consejos", "qué tiene de difícil y cómo practicarlo") { teacher = true },
                        More("Mandar a un alumno", "como deberes, entera o con un arreglo") { sending = true }.takeIf { hasStudents && !testing }))
                }
                if (sending) SendWhole(vm, piece.id, itemId) { sending = false }
                if (placement != null && tried) Button(onClick = { com.pianopro.app.ui.NextStep.backToPlacement(vm, placement) }, modifier = Modifier.fillMaxWidth()) { Text("Seguir con la prueba") }
                // «Al siguiente» de la lección (sale siempre, superada o no)
                com.pianopro.app.ui.NextStepButton(vm, piece.id, itemId, primary = passed)
            }
            // Encendido, suena mientras la ficha esté a la vista, también con el menú cerrado
            MetronomeSound(vm, piece.id, target, score.beatsPerMeasureNum)
            AppScore(score, options = {
                OptionsMenu(menuOpen, { menuOpen = it }) {
                    fun toggle(row: String) { menuRow = if (menuRow == row) null else row }
                    if (com.pianopro.app.ui.Arrangements.applies(piece)) {
                        val arr = com.pianopro.app.ui.Arrangements.get(piece.id)
                        OptionRow("Arreglo", if (arr.isOriginal) "la obra original" else com.pianopro.app.ui.Arrangements.describe(arr), menuRow, ::toggle) {
                            com.pianopro.app.ui.ArrangerSelector(piece, vm = vm, wrap = true)
                        }
                    }
                    OptionRow("Cómo se escucha", "${if (vm.output == Output.PIANO && canSend) "mi piano" else "altavoz"} · ${vm.hands.etiqueta.lowercase()} · ${(vm.speed * 100).roundToInt()} %", menuRow, ::toggle) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(selected = vm.output == Output.ALTAVOZ, onClick = { vm.output = Output.ALTAVOZ }, label = { Text("Altavoz") })
                            FilterChip(selected = vm.output == Output.PIANO, onClick = { if (canSend) vm.output = Output.PIANO else vm.toast = "Conecta el piano por USB para que suene en él" },
                                label = { Text(if (canSend) "Mi piano" else "Mi piano (no conectado)") })
                        }
                        HandChips(vm, score)
                        val vLabel by vm.player.virtuosoLabel.collectAsStateWithLifecycle()
                        if (vm.isFunPiece(piece.id)) VirtuosoSwitch(playing, vLabel)
                        VolumeSlider(vm)
                        Text("Velocidad: ${(vm.speed * 100).roundToInt()} % (${(target * vm.speed).roundToInt()} negras/min)")
                        Slider(value = vm.speed.toFloat(), onValueChange = { vm.speed = (it * 20).roundToInt() / 20.0 }, valueRange = 0.4f..1.2f, steps = 15)
                    }
                    OptionRow("Metrónomo", if (vm.metronomeOn) "suena a ${vm.metroBpm}" else "apagado", menuRow, ::toggle) { MetronomeControls(vm) }
                    if (!review) OptionRow("Ejercicios recomendados", "qué practicar antes de tocarla", menuRow, ::toggle) {
                        com.pianopro.app.ui.RecommendedExercises(piece, score, target) { spec -> menuOpen = false; vm.go(Screen.PieceS(com.pianopro.app.ui.TeacherLink.openExercise(spec), MainViewModel.FUN_ITEM)) }
                    }
                    OptionRow("Cómo se ve la partitura", sheetSummary(), menuRow, ::toggle) { SheetSettings() }
                    OptionAction("Exportar a PDF", "para imprimirla, guardarla o compartirla") { menuOpen = false; pdf = true }
                    OptionSwitch("Rollo de piano", "se ve debajo de la partitura", rollOn) { rollOn = it }
                }
            }) {
                SheetMusic(score, cursorBeat = if (playing) playState.beat else null, bars = com.pianopro.app.ui.rememberBarMenu(vm, piece.id, itemId))
            }
            Text("Compás ${score.beatsPerMeasureNum}/${score.beatUnit} · ${score.totalMeasures()} compases · tempo objetivo ${target.roundToInt()} negras/min",
                style = MaterialTheme.typography.bodySmall)
            if (rollOn) SectionCard {
                Label("Rollo de piano")
                PianoRoll(remember(score, vm.hands) { score.filterHands(vm.hands) }, playheadBeat = if (playing) playState.beat else null)
            }
        }
        // Fuera de la partitura: también hace falta si es ella la que no se carga
        com.pianopro.app.ui.PostponeButton(vm, itemId, pieceId)
        PieceSourceInfo(vm, piece)
        EvolutionButton(vm, pieceId)
        if (history.isNotEmpty()) Fold("Tus intentos", "${history.size}, el mejor con un ${fmtGrade(history.maxOf { it.nota })}") {
            val fmt = SimpleDateFormat("d MMM yyyy, HH:mm", Locale("es", "ES"))
            for (h in history.take(8)) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GradeBadge(h.nota)
                Text("${fmt.format(Date(h.timestamp))} · ${h.manos} · ${h.tempoTocado.roundToInt()} negras/min", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                if (h.superado) Icon(Icons.Filled.CheckCircle, "Superado", tint = OkGreen)
            }
        }
    }
}

/** Una entrada del menú «Más» de la ficha. */
private class More(val title: String, val detail: String, val go: () -> Unit)

/** «Más»: lo que se usa de vez en cuando con una obra, para que a la vista queden solo los botones de siempre. */
@Composable
private fun MoreButton(modifier: Modifier, pad: androidx.compose.foundation.layout.PaddingValues, entries: List<More>) {
    var open by remember { mutableStateOf(false) }
    androidx.compose.foundation.layout.Box(modifier) {
        OutlinedButton(onClick = { open = true }, contentPadding = pad, modifier = Modifier.fillMaxWidth().height(48.dp)) { Text("Más ▾", maxLines = 1) }
        androidx.compose.material3.DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            for (e in entries) androidx.compose.material3.DropdownMenuItem(onClick = { open = false; e.go() }, text = {
                Column(Modifier.padding(vertical = 6.dp)) {
                    Text(e.title, style = MaterialTheme.typography.titleSmall)
                    Text(e.detail, style = MaterialTheme.typography.bodySmall, color = Color(0xFF5A6270))
                }
            })
        }
    }
}

/** Lo que se puede hacer con una pieza cuando no hay piano conectado. */
@Composable
private fun NoPianoButtons(vm: MainViewModel, pieceId: String, itemId: String) {
    Text("Para ensayarla y evaluarla, conecta el piano por USB. Sin él puedes:", style = MaterialTheme.typography.bodyMedium)
    Button(onClick = { vm.go(Screen.TutorS(pieceId, itemId)) }, modifier = Modifier.fillMaxWidth().height(56.dp)) { Text("Aprenderla con el Tutor", fontSize = 17.sp, fontWeight = FontWeight.Bold) }
    OutlinedButton(onClick = { vm.go(Screen.AwayPieceS(pieceId)) }, modifier = Modifier.fillMaxWidth().height(48.dp)) { Text("Prepararla sin piano: notas y ritmos") }
}

/** Una sección plegada de la ficha: título, resumen de lo que hay dentro y, al tocarla, el contenido. */
@Composable
internal fun Fold(title: String, summary: String, open: Boolean? = null, onOpen: ((Boolean) -> Unit)? = null, content: @Composable () -> Unit) {
    var own by androidx.compose.runtime.saveable.rememberSaveable(title) { mutableStateOf(false) }
    val shown = open ?: own
    SectionCard {
        Row(Modifier.fillMaxWidth().clickable { if (onOpen != null) onOpen(!shown) else own = !shown }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(summary, style = MaterialTheme.typography.bodySmall, color = Color(0xFF5A6270))
            }
            Text(if (shown) "▴" else "▾", style = MaterialTheme.typography.titleMedium, color = Navy)
        }
        if (shown) content()
    }
}

/** De dónde sale la partitura (Mutopia, IMSLP…) y qué toca cada mano: va debajo, para dejar arriba los controles y la partitura. */
@Composable
private fun PieceSourceInfo(vm: MainViewModel, piece: Piece) {
    val ctx = LocalContext.current
    when (val src = piece.source) {
        is PieceSource.Mutopia -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(src.pdfUrl))) }) { Text("Ver partitura (PDF)") }
            OutlinedButton(onClick = { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(src.infoUrl))) }) { Text("Ficha en Mutopia") }
        }
        is PieceSource.Repertorio -> {
            Text("Partitura real incluida en la app: transcripción de MuseScore de dominio público (conjunto PDMX, CC BY 4.0).", style = MaterialTheme.typography.bodySmall)
            OutlinedButton(onClick = { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(src.pdfUrl))) }) { Text("Buscar la edición original en IMSLP (PDF)") }
        }
        is PieceSource.Importada -> {}
        is PieceSource.Oido -> {}
        is PieceSource.AMedida -> {}
        is PieceSource.Escrita -> Text("Lectura de la Escuela PianoPRO. Antes de tocar, mira la clave, el compás, la primera nota de cada mano y dónde se repite la música.", style = MaterialTheme.typography.bodySmall)
        is PieceSource.Pop -> Text(if (src.spec.lead) "Lead sheet: la partitura trae la melodía y el cifrado. Tú tocas la melodía y acompañas con la izquierda a tu manera leyendo los acordes; la app evalúa solo la melodía." else when (src.spec.texture) {
            com.pianopro.core.notation.PopTexture.ACORDES -> "Tú tocas el bajo con la izquierda y el acorde con la derecha" + (if (src.spec.songId != null || src.spec.melody != null || src.spec.funFile != null) "; la app hace de banda y toca la melodía." else ".")
            com.pianopro.core.notation.PopTexture.SOLO_MELODIA -> "Tú tocas la melodía con la derecha; la app hace de banda y toca los acordes."
            com.pianopro.core.notation.PopTexture.MELODIA -> "Melodía con la derecha y acompañamiento con la izquierda."
        } + " El cifrado va encima de la partitura.", style = MaterialTheme.typography.bodySmall)
        is PieceSource.Cancion -> Text("Arreglo generado por PianoPRO. En el rollo, amarillo = mano derecha y azul = mano izquierda.", style = MaterialTheme.typography.bodySmall)
        is PieceSource.Tecnica -> Text(
            if (src.spec.type == com.pianopro.core.technique.TechniqueType.ESTUDIO) "Estudio de cinco dedos: la mano no se mueve, cada dedo se queda sobre su tecla (dedo 1 = pulgar sobre la primera nota de la posición en la derecha)."
            else "Ejercicio generado: sube y baja sin parar, con digitación de escala.",
            style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
fun EvaluateScreen(vm: MainViewModel, pieceId: String, itemId: String) {
    val piece = vm.piece(pieceId) ?: return
    val pianoName by vm.midi.connected.collectAsStateWithLifecycle()
    PScaffold(vm, "Evaluar", sheetButton = false) {
        Text(piece.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Navy)
        if (pianoName == null) {
            SectionCard(container = MaterialTheme.colorScheme.secondaryContainer) {
                Label("Piano no conectado")
                Text("Para evaluar, conecta el piano a este aparato con un cable USB OTG (en el Yamaha Arius YDP-145, el puerto USB TO HOST, con un cable USB-B a USB-C). La app lo detecta sola.")
                OutlinedButton(onClick = { vm.midi.ensureConnected("buscar de nuevo") }) { Text("Buscar de nuevo") }
            }
            SectionCard { NoPianoButtons(vm, piece.id, itemId) }
            return@PScaffold
        }
        // Una obra que ya superó otro día: tocarla ya cuenta, sin aprobado ni suspenso
        val review = com.pianopro.app.ui.NextStep.placementCourse(vm, piece.id, itemId) == null && itemId != MainViewModel.FUN_ITEM &&
            Retention.today(vm.store.currentUser?.history.orEmpty().filter { it.pieceId == pieceId }, com.pianopro.app.ui.startOfToday()) != Retention.Today.NEW
        WithScore(vm, piece) { score ->
            val target = vm.scores.targetTempo(piece, score)
            SectionCard { if (score.backing.isEmpty()) MetronomeBar(vm, piece.id, target, score.beatsPerMeasureNum) else BandMetronome(vm, piece.id, score) }
            val r = vm.rec
            if (r == RecState.Analyzing) {
                BigStatus("Analizando tu interpretación…", "Comparando notas, ritmo, tempo, dinámica y coordinación.") { CircularProgressIndicator() }
                return@WithScore
            }
            // Lo de encima de la partitura cambia según el momento, pero la partitura es siempre la misma (un solo sitio
            // en la composición): antes había una por estado y, al pulsar «Estoy listo» o tocar la primera nota, se creaba
            // otra WebView y la partitura desaparecía y se volvía a dibujar.
            // Al pulsar «Estoy listo» la partitura se coloca a la vista sin esperar a la primera nota (el cursor se pone en
            // la primera nota y [SheetMusic] baja hasta él). Al abrir el ejercicio no se mueve nada. Con la primera nota solo
            // se recoloca si la has desplazado y ya no se ve; si está a la vista, se queda quieta.
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when (r) {
                    is RecState.Recording -> BigStatus("Grabando… ${r.seconds / 60}:${"%02d".format(r.seconds % 60)}", "${r.notes} notas tocadas de ${score.filterHands(vm.hands).notes.size}. Al tocar la última nota y soltar las teclas, la evaluación termina sola.") {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { vm.finishRecording() }, modifier = Modifier.height(48.dp)) { Text("He terminado", fontSize = 17.sp) }
                            OutlinedButton(onClick = { vm.stopRecording(cancel = true) }, modifier = Modifier.height(48.dp)) { Text("Cancelar") }
                        }
                    }
                    RecState.Waiting -> BigStatus("Empieza cuando quieras", "La grabación arranca con la primera nota que toques en $pianoName.") {
                        OutlinedButton(onClick = { vm.stopRecording(cancel = true) }, modifier = Modifier.height(48.dp)) { Text("Cancelar") }
                    }
                    else -> {
                        SectionCard {
                            Label("Antes de empezar")
                            HandChips(vm, score)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("La toco de memoria (sin partitura)", modifier = Modifier.weight(1f)); Switch(vm.fromMemory, { vm.fromMemory = it })
                            }
                            if (review) Text("Ya la tienes superada: con tocarla entera cuenta como hecha, salga como salga. Si la repites, vale la mejor del día.", style = MaterialTheme.typography.bodySmall)
                            else Text("Para superarla: nota de 7 o más, ${mistakesRule(score.filterHands(vm.hands))}, sin parones, cada criterio con al menos un 7 y tempo de al menos ${(target * 0.8).roundToInt()} negras/min (el 80 % de ${target.roundToInt()}). Toca la pieza sin repeticiones.",
                                style = MaterialTheme.typography.bodySmall)
                        }
                        Button(onClick = { vm.startRecording(piece, itemId, score) }, modifier = Modifier.fillMaxWidth().height(56.dp)) { Text("Estoy listo", fontSize = 17.sp) }
                    }
                }
                EvalSheet(vm, score)
            }
        }
    }
}

/**
 * Metrónomo: se activa y desactiva, empieza al tempo de la obra y se ajusta de 5 en 5.
 */
@Composable
fun MetronomeBar(vm: MainViewModel, key: String, defaultBpm: Double, beatsPerBar: Int) {
    MetronomeSound(vm, key, defaultBpm, beatsPerBar)
    MetronomeControls(vm)
}

/** El sonido del metrónomo: mientras esté en pantalla, suena si está encendido. */
@Composable
private fun MetronomeSound(vm: MainViewModel, key: String, defaultBpm: Double, beatsPerBar: Int) {
    LaunchedEffect(key, defaultBpm) { vm.initMetronome(key, defaultBpm) }
    DisposableEffect(vm.metronomeOn, vm.metroBpm, beatsPerBar) {
        if (vm.metronomeOn) vm.startMetronome(beatsPerBar) else vm.stopMetronome()
        onDispose { vm.stopMetronome() }
    }
}

/** Los mandos del metrónomo, sin el sonido (ver [MetronomeSound]). */
@Composable
private fun MetronomeControls(vm: MainViewModel) {
    // Una sola fila (interruptor y tempo); el sonido se abre con «Ajustes», para no empujar la partitura hacia abajo
    var open by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        Switch(vm.metronomeOn, { vm.metronomeOn = it })
        Text("Metrónomo", fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 6.dp).weight(1f), maxLines = 1)
        TextButton(onClick = { vm.changeMetronome(-5) }, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp)) { Text("−5", fontSize = 16.sp) }
        Text("${vm.metroBpm}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Navy)
        TextButton(onClick = { vm.changeMetronome(5) }, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp)) { Text("+5", fontSize = 16.sp) }
        androidx.compose.material3.IconButton(onClick = { open = !open }) {
            Icon(if (open) Icons.Filled.KeyboardArrowUp else Icons.Filled.Settings, if (open) "Ocultar ajustes del metrónomo" else "Ajustes del metrónomo", tint = Navy)
        }
    }
    if (open) {
        Text("negras por minuto", style = MaterialTheme.typography.bodySmall)
        if (vm.metroBpm != vm.metroDefault) TextButton(onClick = { vm.metroBpm = vm.metroDefault }) { Text("Volver al tempo de la obra (${vm.metroDefault})") }
        MetroSoundSettings(vm)
    } else if (vm.metroBpm != vm.metroDefault) TextButton(onClick = { vm.metroBpm = vm.metroDefault }) { Text("Volver al tempo de la obra (${vm.metroDefault})") }
    val live by (LocalContext.current.applicationContext as com.pianopro.app.PianoProApp).live.state.collectAsStateWithLifecycle()
    if (vm.metronomeOn && live?.metroOn == true) Text("Suena el metrónomo común con ${live?.friendName}; este vuelve cuando lo apaguéis.",
        style = MaterialTheme.typography.bodySmall, color = Color.Gray)
}

/**
 * El pulso de una canción con banda al evaluarla: la cuenta y la banda van a la velocidad del paso, que es fija. No se enseñan botones de
 * velocidad, porque no podrían cambiarla; el interruptor dice si los clics siguen sonando con la banda.
 */
@Composable
private fun BandMetronome(vm: MainViewModel, key: String, score: Score) {
    val bpm = score.baseTempo.roundToInt()
    LaunchedEffect(key, bpm) { vm.initMetronome(key, bpm.toDouble()); vm.metroBpm = bpm }
    var open by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Switch(vm.metronomeOn, { vm.metronomeOn = it })
        Text("Clics también con la banda", fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
        Text("$bpm", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Navy)
        androidx.compose.material3.IconButton(onClick = { open = !open }) {
            Icon(if (open) Icons.Filled.KeyboardArrowUp else Icons.Filled.Settings, if (open) "Ocultar ajustes del metrónomo" else "Ajustes del metrónomo", tint = Navy)
        }
    }
    if (open) MetroSoundSettings(vm)
    Text("La velocidad de este paso es fija: $bpm negras por minuto. Al pulsar «Estoy listo» se marca el pulso hasta que entras y luego toca la banda. Para ir más despacio, usa «Ensayar».",
        style = MaterialTheme.typography.bodySmall, color = Color.Gray)
}

/** Sonido del metrónomo: volumen del clic y doble tono (acento en el primer pulso) o tono simple. */
@Composable
fun MetroSoundSettings(vm: MainViewModel) {
    val up = com.pianopro.app.ui.UiPrefs
    var vol by remember { mutableStateOf(up.metroVolume.toFloat()) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Volumen", style = MaterialTheme.typography.bodySmall, modifier = Modifier.width(64.dp))
        Slider(value = vol, onValueChange = { vol = it; up.changeMetroVolume(Math.round(it / 5f) * 5) },
            onValueChangeFinished = { if (!vm.metronomeRunning) vm.clicker.click(true) },
            valueRange = 0f..200f, modifier = Modifier.weight(1f))
        Text(if (up.metroVolume == 0) "Mudo" else "${up.metroVolume} %", style = MaterialTheme.typography.bodySmall, modifier = Modifier.width(48.dp))
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Tono", style = MaterialTheme.typography.bodySmall, modifier = Modifier.width(64.dp))
        FilterChip(selected = up.metroAccentTone, onClick = { up.changeMetroAccentTone(true) }, label = { Text("Doble (acento)") })
        FilterChip(selected = !up.metroAccentTone, onClick = { up.changeMetroAccentTone(false) }, label = { Text("Simple") })
    }
    Text("Sonido por el piano (toca uno para oírlo; si alguno no suena, tu piano no lo tiene)", style = MaterialTheme.typography.bodySmall)
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (s in com.pianopro.app.audio.MetroSound.entries)
            FilterChip(selected = up.metroSound == s.id, onClick = {
                up.changeMetroSound(s.id)
                if (!vm.metronomeRunning) { vm.clicker.click(true); android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ vm.clicker.click(false) }, 450) }
            }, label = { Text(s.label) })
    }
}

/** Partitura mientras se evalúa (se oculta si el alumno la toca de memoria). */
@Composable
private fun EvalSheet(vm: MainViewModel, score: Score) {
    if (vm.fromMemory) {
        Text("Partitura oculta: has indicado que la tocas de memoria.", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
        return
    }
    AppScoreHead(score)
    val shown = remember(score, vm.hands) { score.filterHands(vm.hands) }
    // Esperando tu primera nota el cursor ya está en el principio: así la partitura se coloca al pulsar «Estoy listo»
    val rec = vm.rec
    SheetMusic(shown, zoom = 0.85, cursorBeat = when (rec) {
        RecState.Waiting -> 0.0
        is RecState.Recording -> vm.followBeat ?: 0.0
        else -> null
    }, recenter = rec is RecState.Recording)
}

@Composable
internal fun BigStatus(title: String, text: String, actions: @Composable () -> Unit) {
    SectionCard(container = Navy) {
        Text(title, style = MaterialTheme.typography.headlineSmall, color = Color.White, fontWeight = FontWeight.Bold)
        Text(text, color = Color(0xFFDCE3EE), minLines = 2)
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) { actions() }
}

/** Lo que se pide en notas según la dificultad: «sin fallos (pieza muy sencilla)» o «como mucho 2 fallos, …». */
private fun mistakesRule(score: com.pianopro.core.model.Score): String {
    val e = com.pianopro.core.eval.Exigencia.de(score)
    val n = score.notes.size
    return if (e.fallosAdmitidos(n) == 0) "sin fallos (pieza ${e.etiqueta})"
    else "como mucho ${e.textoFallos(n)} (pieza ${e.etiqueta} de $n notas), sin repetirlos en el mismo sitio"
}

@Composable
fun ResultScreen(vm: MainViewModel, pieceId: String, itemId: String) {
    val piece = vm.piece(pieceId) ?: return
    val r = vm.lastResult ?: return
    val user = vm.store.data.collectAsStateWithLifecycle().value.currentUser
    val placement = remember(pieceId, itemId, user) { com.pianopro.app.ui.NextStep.placementCourse(vm, pieceId, itemId) }
    val history = user?.history.orEmpty().filter { it.pieceId == pieceId }
    val today = if (placement != null) Retention.Today.NEW else Retention.today(history, remember { java.time.LocalDate.now().atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli() })
    val reviewed = history.maxByOrNull { it.timestamp }
    // Solo se habla de avanzar en lo que es de un curso o método: en Diversión no hay nivel que subir
    val place = when { itemId == MainViewModel.FUN_ITEM -> null; com.pianopro.core.curriculum.MethodsData.isMethodItem(itemId) -> "el método"; else -> "el curso" }
    // Lo que ya era suyo se cuenta de otra manera: primero lo que va bien, una cosa que pulir y, plegado, la nota con todo el detalle
    val note = remember(r, pieceId) { if (place == null || today == Retention.Today.NEW || r.criterios.isEmpty()) null else com.pianopro.core.progress.ReviewNote.of(r, vm.lastEvalScore,
        history.filter { it !== reviewed }, reviewed?.manos ?: vm.hands.etiqueta, today, Retention.comesBack(itemId, com.pianopro.core.curriculum.stageBase(pieceId))) }
    // Una evaluación normal se cuenta igual de ordenada: la nota, lo bueno, una sola cosa que mejorar y qué hacer ahora
    val first = remember(r) { com.pianopro.core.eval.ResultNote.of(r, vm.lastEvalScore) }
    var details by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    PScaffold(vm, if (note == null) "Resultado" else "Repaso") {
        Text(piece.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        val gradeCard = @Composable { SectionCard(container = gradeColor(r.nota)) {
            Text(fmtGrade(r.nota), fontSize = 48.sp, fontWeight = FontWeight.Bold, color = Color.White, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            Text(r.calificacion, color = Color.White, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(), style = MaterialTheme.typography.titleMedium)
            Text(when {
                placement != null -> if (reviewed?.let(com.pianopro.core.progress.Placement::passes) == true) "Vale para la prueba de nivel." else "Para la prueba de nivel hace falta un 7, con las dos manos y al 80 % del tempo."
                !r.superado && today != Retention.Today.NEW -> "La sigues teniendo superada."
                r.dominada -> "¡Dominada! Superada sin un solo fallo."
                r.superado -> (if (place == null || today != Retention.Today.NEW) "¡Superada!" else "¡Superada! Cuenta para avanzar en $place.") + if (r.fallos > 0) " Has tenido ${r.textoFallos()} y se admitía${if (r.fallosAdmitidos == 1) "" else "n"} ${r.fallosAdmitidos}: tócala limpia para dominarla." else ""
                r.aprobado -> if (place == null) "Casi: todavía no está superada." else "Casi: todavía no cuenta para avanzar."
                else -> "Aún no está lista. ¡Sigue practicando!"
            }, color = Color.White, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        } }
        if (note != null) SectionCard(container = Navy) { Text(note.headline, color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
        else gradeCard()
        val good = note?.good ?: first.good
        if (good.isNotEmpty()) SectionCard {
            Label("Lo que va bien", OkGreen)
            good.forEach { Text("• $it") }
        }
        (if (note != null) note.polish else first.improve)?.let { p -> SectionCard {
            if (note == null) Label("Lo primero que mejorar")
            Text(p)
            (if (note != null) note.bars else first.bars)?.let { b -> OutlinedButton(onClick = {
                com.pianopro.app.ui.TeacherLink.pending = com.pianopro.app.ui.TeacherLink.Passage(piece.id, b.first, b.last, null)
                vm.back(); vm.go(Screen.PracticeS(piece.id, itemId))
            }) { Text("Practicar este trocito") } }
        } }
        com.pianopro.app.ui.ResultVoice(vm, r, note?.spoken, written = false)
        HomeworkResultCard(vm, pieceId)
        ResultActions(vm, pieceId, itemId, placement, onward = note != null || r.superado)
        if (r.criterios.isNotEmpty()) Fold(if (note != null) "La nota y el detalle" else "El detalle",
            if (note == null && !r.superado && r.motivosNoSuperado.isNotEmpty()) "qué te falta para superarla, los fallos sobre la partitura y escuchar lo que has tocado" else "los criterios, los fallos sobre la partitura y escuchar lo que has tocado",
            details, { details = it }) {}
        if (details || r.criterios.isEmpty()) {
        if (note != null) gradeCard()
        if (!r.superado && r.motivosNoSuperado.isNotEmpty()) SectionCard {
            Label(if (today == Retention.Today.NEW) "Para superarla te falta" else "Qué se puede pulir", BadRed)
            r.motivosNoSuperado.forEach { Text("• $it") }
        }
        if (r.criterios.isNotEmpty()) SectionCard {
            Label("Criterios")
            for (c in r.criterios) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(c.nombre, modifier = Modifier.weight(1f), fontWeight = FontWeight.Medium)
                    if (c.nota != null) GradeBadge(Math.round(c.nota!! * 4) / 4.0) else Text("—", color = Color.Gray)
                }
                Text(c.detalle, style = MaterialTheme.typography.bodySmall, color = Color.DarkGray)
            }
        }
        if (r.problemas.isNotEmpty()) SectionCard {
            Label("Dónde has fallado", BadRed)
            r.problemas.forEach { Text("• $it") }
        }
        if (r.consejos.isNotEmpty()) SectionCard {
            Label("Cómo mejorar")
            r.consejos.forEach { Text("• $it") }
        }
        val evalScore = vm.lastEvalScore
        if (r.estadoNotas.isNotEmpty() && evalScore != null) {
            val expColors = remember(r, evalScore) { EvalMarks.expectedColors(evalScore, r) }
            val played = remember(r, evalScore) { EvalMarks.playedScore(evalScore, r) }
            Label("Tus fallos sobre la partitura")
            SheetMusic(evalScore, colors = expColors, bars = com.pianopro.app.ui.rememberBarMenu(vm, pieceId, itemId, whole = false))
            MarksLegend(withExtra = false)
            if (r.tocadas.isNotEmpty()) {
                Label("Lo que has tocado")
                SheetMusic(played.first, colors = played.second, fingering = false)
                MarksLegend(withExtra = true)
                Text("Las notas que tocaste a tiempo se escriben con el ritmo de la partitura; las adelantadas o retrasadas, donde cayeron (redondeado a semicorchea).",
                    style = MaterialTheme.typography.bodySmall, color = Color.Gray)
            }
            vm.lastPerformance?.let { perf ->
                val playState by vm.player.state.collectAsStateWithLifecycle()
                val playingRec = playState.playing && playState.pieceKey == MainViewModel.REC_KEY
                OutlinedButton(onClick = { if (playingRec) vm.stop() else vm.playPerformance(perf) }, modifier = Modifier.fillMaxWidth()) {
                    Text(if (playingRec) "■ Parar" else "▶ Escuchar mi interpretación")
                }
                EvolutionButton(vm, pieceId, atLeast = 2)
            }
        }
        }
        Text("La nota es orientativa: el sistema escucha lo que llega por MIDI, pero no ve tu postura ni el carácter de la obra.", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
    }
}

/** Qué hacer ahora. Si ya se puede seguir ([onward]), lo principal es «Al siguiente»; si no, volver a intentarlo. */
@Composable
private fun ResultActions(vm: MainViewModel, pieceId: String, itemId: String, placement: String?, onward: Boolean) {
    val again = { vm.back(); vm.go(Screen.EvaluateS(pieceId, itemId)) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (onward || placement != null) OutlinedButton(onClick = again, modifier = Modifier.weight(1f)) { Text("Repetir") }
        else Button(onClick = again, modifier = Modifier.weight(1f)) { Text("Repetir") }
        OutlinedButton(onClick = { vm.back() }, modifier = Modifier.weight(1f)) { Text("Volver") }
    }
    // «Al siguiente» siempre (superada o no), dejando la lección detrás para que «Atrás» vuelva a ella
    if (placement != null) Button(onClick = { com.pianopro.app.ui.NextStep.backToPlacement(vm, placement) }, modifier = Modifier.fillMaxWidth()) { Text("Seguir con la prueba") }
    com.pianopro.app.ui.NextStepButton(vm, pieceId, itemId, primary = onward)
    com.pianopro.app.ui.PostponeButton(vm, itemId, pieceId)
}

@Composable
internal fun MarksLegend(withExtra: Boolean) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        LegendDot(Color(0xFF000000), "bien")
        LegendDot(Color(0xFFD32F2F), "equivocada")
        if (withExtra) LegendDot(Color(0xFF8E24AA), "de más") else LegendDot(Color(0xFFA0A0A0), "omitida")
        LegendDot(Color(0xFFEF6C00), "a destiempo")
    }
}

@Composable
private fun LegendDot(c: Color, t: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Dot(c); Text(t, style = MaterialTheme.typography.bodySmall)
    }
}

@Suppress("unused") private val keep = listOf(Gold)


/**
 * «Pianista virtuoso»: Apagado (lee el MIDI al pie de la letra), Normal (el pianista de siempre) o PRO
 * (entiende la forma, la armonía y el estilo; con pianistas, expresión y detalles finos).
 * [playing] = está sonando: el cambio se nota al volver a darle a Reproducir (o en la siguiente canción de la playlist).
 * [label] = estilo y pianista de lo que suena en modo PRO.
 */
@Composable
fun VirtuosoSwitch(playing: Boolean = false, label: String? = null) {
    val prefs = com.pianopro.app.ui.UiPrefs
    val level = if (!prefs.virtuoso) 0 else if (prefs.virtuosoPro) 2 else 1
    val gray = androidx.compose.ui.graphics.Color.Gray
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("🎹 Pianista virtuoso", fontWeight = androidx.compose.ui.text.font.FontWeight.Medium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = level == 0, onClick = { prefs.changeVirtuoso(false) }, label = { Text("Apagado") })
            FilterChip(selected = level == 1, onClick = { prefs.changeVirtuoso(true); prefs.changeVirtuosoPro(false) }, label = { Text("Normal") })
            FilterChip(selected = level == 2, onClick = { prefs.changeVirtuoso(true); prefs.changeVirtuosoPro(true) }, label = { Text("PRO") })
        }
        Text(
            when {
                playing && level != virtuosoAtStart.value -> "Se aplica en la próxima reproducción"
                level == 0 -> "Suena tal cual está escrito en el MIDI."
                level == 1 -> "Toca como un pianista: fraseo, rubato, matices, pedal y pequeñas imprecisiones humanas. Nunca suena dos veces igual."
                else -> "Además entiende la obra: frases, repeticiones y clímax, la armonía (disonancias, cadencias, acordes sorpresa), el estilo, " +
                    "medio pedal, una corda, voces interiores y adornos. En la playlist su ánimo cambia de canción en canción."
            },
            style = MaterialTheme.typography.bodySmall, color = gray)
        Text("Solo en Diversión y la playlist. En los cursos y métodos la app toca siempre la partitura exacta, para no confundirte al estudiar.",
            style = MaterialTheme.typography.bodySmall, color = gray)
        if (level == 2) {
            Text("Pianista", style = MaterialTheme.typography.labelMedium)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = prefs.proPianist == "auto", onClick = { prefs.changeProPianist("auto") }, label = { Text("Automático") })
                for (p in com.pianopro.core.perform.Pianists.all)
                    FilterChip(selected = prefs.proPianist == p.id, onClick = { prefs.changeProPianist(p.id) }, label = { Text(p.name) })
            }
            Text(if (prefs.proPianist == "auto") "Elige el pianista que mejor encaja con la obra: Lucas en lo romántico, Marta en barroco y pop, Teo en impresionista y jazz, Elena en clásico y vals."
                else com.pianopro.core.perform.Pianists.byId(prefs.proPianist).description, style = MaterialTheme.typography.bodySmall, color = gray)
            Text("Estilo", style = MaterialTheme.typography.labelMedium)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (st in com.pianopro.core.perform.ProStyle.entries)
                    FilterChip(selected = prefs.proStyle == st.id, onClick = { prefs.changeProStyle(st.id) }, label = { Text(st.label) })
            }
            Text(com.pianopro.core.perform.ProStyle.byId(prefs.proStyle).description, style = MaterialTheme.typography.bodySmall, color = gray)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (prefs.proPassionAuto) "Expresión: automática"
                    else "Expresión: ${when { prefs.proPassion < 0.3f -> "contenida"; prefs.proPassion < 0.7f -> "equilibrada"; else -> "apasionada" }}",
                    style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
                FilterChip(selected = prefs.proPassionAuto, onClick = { prefs.changeProPassionAuto(!prefs.proPassionAuto) }, label = { Text("Automática") })
            }
            if (prefs.proPassionAuto) Text("La ajusta según la obra, su estilo y el pianista: más en lo lento, cantable o en menor; menos en lo rápido y rítmico.",
                style = MaterialTheme.typography.bodySmall, color = gray)
            else Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Contenido", style = MaterialTheme.typography.bodySmall, color = gray)
                Slider(value = prefs.proPassion, onValueChange = { prefs.changeProPassion(it) }, valueRange = 0f..1f, modifier = Modifier.weight(1f).padding(horizontal = 8.dp))
                Text("Apasionado", style = MaterialTheme.typography.bodySmall, color = gray)
            }
            if (playing && label != null) Text("Sonando: $label", style = MaterialTheme.typography.bodySmall)
        }
    }
    if (!playing) virtuosoAtStart.value = level
}
private val virtuosoAtStart = androidx.compose.runtime.mutableIntStateOf(0)

/** Volumen de lo que toca la app (también lo que se manda al piano). */
@Composable
fun VolumeSlider(vm: MainViewModel) {
    PianoVolumeControls(vm)
    Text("Volumen de la app: ${(vm.volume * 100).roundToInt()} %")
    Slider(value = vm.volume, onValueChange = { vm.changeVolume((it * 20).roundToInt() / 20f) }, valueRange = 0.1f..1f, steps = 17)
}

/**
 * Volumen general del piano conectado, desde la app (como la rueda de volumen, pero sin tocarla):
 * cambia a la vez lo que tocas tú y lo que toca la app. El metrónomo no cambia (lo compensa).
 */
@Composable
fun PianoVolumeControls(vm: MainViewModel) {
    val canSend by vm.midi.canSend.collectAsStateWithLifecycle()
    if (!canSend) return
    val prefs = com.pianopro.app.ui.UiPrefs
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Volumen del piano desde la app")
            Text("Sube o baja lo que tocas tú y lo que toca la app en el piano, además de la rueda. 100 % = volumen de fábrica. El metrónomo que suena por el piano también sube y baja.",
                style = MaterialTheme.typography.bodySmall, color = Color.Gray)
        }
        Switch(checked = prefs.pianoVolumeOn, onCheckedChange = { vm.changePianoVolumeOn(it) })
    }
    if (prefs.pianoVolumeOn) {
        Text("Volumen del piano: ${prefs.pianoVolume} %")
        Slider(value = prefs.pianoVolume.toFloat(), onValueChange = { vm.changePianoVolume((it / 5).roundToInt() * 5) }, valueRange = 10f..125f, steps = 22)
    }
}

/**
 * Volumen del acompañamiento en el ensayo: con «Autonivel» sigue la fuerza con la que tocas
 * (y el deslizador fija cuánto, respecto a ti); sin él, el volumen fijo de la app.
 * [volumes] = con los demás volúmenes debajo (en Configuración ya están aparte).
 */
@Composable
fun AccompLevelControls(vm: MainViewModel, volumes: Boolean = true) {
    val prefs = com.pianopro.app.ui.UiPrefs
    if (volumes && prefs.accompAutoLevel) PianoVolumeControls(vm)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Autonivel del acompañamiento")
            Text("Sigue la fuerza con la que tocas tú; con el deslizador eliges cuánto", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
        }
        Switch(checked = prefs.accompAutoLevel, onCheckedChange = { prefs.changeAccompAutoLevel(it) })
    }
    if (prefs.accompAutoLevel) {
        val b = prefs.accompBalance
        Text("Acompañamiento: $b % de tu fuerza" + when { b < 85 -> " (más bajo que tú)"; b <= 110 -> " (parejo)"; else -> " (más fuerte que tú)" })
        Slider(value = b.toFloat(), onValueChange = { prefs.changeAccompBalance(((it / 5).roundToInt() * 5)) }, valueRange = 50f..160f, steps = 21)
    } else if (volumes) VolumeSlider(vm)
}

/**
 * Modo ensayo: eliges mano y compases; la app toca la otra mano, espera tus notas o te sigue al ritmo,
 * repite en bucle, sube el tempo cuando aciertas y te dice qué compases te cuestan más.
 */
@Composable
fun PracticeScreen(vm: MainViewModel, pieceId: String, itemId: String) {
    val piece = vm.piece(pieceId) ?: return
    val pr = vm.practice
    val connected by vm.midi.connected.collectAsStateWithLifecycle()
    val canSend by vm.midi.canSend.collectAsStateWithLifecycle()
    DisposableEffect(Unit) { onDispose { pr.stop() } }
    // Botón «Progresar» abajo, fuera de la zona de la partitura (no la tapa): aparece cuando el paso está superado.
    val progressBtn = remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }
    // Hay un ensayo en marcha: abajo, siempre a mano, el botón «Pausa» / «Continuar».
    val sessionOn = remember { mutableStateOf(false) }
    val paused = com.pianopro.app.practice.PauseClock.paused
    var teacher by remember { mutableStateOf(false) }
    // Fuera de la partitura: al elegir otro arreglo se carga otra vez, y los ajustes tienen que seguir abiertos
    var settingsOpen by androidx.compose.runtime.saveable.rememberSaveable(pieceId) { mutableStateOf(false) }
    PScaffold(vm, "Ensayar: ${piece.title}", actions = { com.pianopro.app.ui.TeacherButton { teacher = true } }, sheetButton = false, bottomBar = {
        val pb = progressBtn.value
        if (pb != null || sessionOn.value) androidx.compose.material3.Surface(shadowElevation = 8.dp, color = MaterialTheme.colorScheme.surface) {
            // navigationBarsPadding: la app dibuja bajo las barras del sistema; sin esto el botón quedaba tapado
            Column(Modifier.navigationBarsPadding().fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (sessionOn.value && paused) Text("⏸  EN PAUSA · no escucho lo que tocas", modifier = Modifier.fillMaxWidth()
                    .background(Color(0xFFFFE08A), androidx.compose.foundation.shape.RoundedCornerShape(8.dp)).padding(vertical = 6.dp),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center, fontWeight = FontWeight.Bold, color = Navy, fontSize = 18.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (sessionOn.value) Button(onClick = { pr.togglePause() }, modifier = Modifier.weight(1f).height(52.dp),
                        colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = if (paused) OkGreen else Navy)) {
                        Text(if (paused) "▶ Continuar" else "⏸ Pausa", fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    }
                    if (pb != null) Button(onClick = pb.second, modifier = Modifier.weight(if (sessionOn.value) 1.4f else 1f).height(52.dp),
                        colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = OkGreen)) {
                        Text("Progresar ▶  ${pb.first}", fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 2)
                    }
                }
            }
        }
    }) {
        WithScore(vm, piece, arranger = false) { score ->
            val target = vm.scores.targetTempo(piece, score)
            val total = maxOf(1, score.totalMeasures())
            val twoHands = score.hasLeftHand && score.hasRightHand
            // Ejercicios de Piano moderno: lo que se enseña es a menudo el ritmo, así que no se ensayan a paso de tortuga.
            // Como mínimo, el 75 % del tempo (o 60 negras por minuto si la pieza ya es lenta).
            val minSpeed = if (piece.source is com.pianopro.core.curriculum.PieceSource.Pop) (60.0 / target).coerceIn(0.75, 1.0) else 0.0
            // Cómo quedó el ensayo la última vez (se guarda por obra)
            val ctx = androidx.compose.ui.platform.LocalContext.current
            val guidePrefs = remember { ctx.getSharedPreferences("ensayo_guiado", android.content.Context.MODE_PRIVATE) }
            val saved = remember(pieceId) { guidePrefs.getString("$pieceId.ajustes", null)?.split("|")?.takeIf { it.size >= 11 } }
            fun sv(i: Int) = saved?.getOrNull(i)
            // El aprendizaje se guarda aparte para la obra original y para cada arreglo
            val progKey = com.pianopro.app.ui.Arrangements.progressKey(piece)
            var confirmForget by remember { mutableStateOf(false) }
            var hand by remember(pieceId) { mutableStateOf(sv(1)?.let { runCatching { HandSelection.valueOf(it) }.getOrNull() }
                ?.takeIf { twoHands || it == HandSelection.BOTH } ?: if (twoHands) HandSelection.RIGHT else HandSelection.BOTH) }
            var accompany by remember(pieceId) { mutableStateOf(sv(2)?.toBoolean() ?: true) }
            var mode by remember(pieceId) { mutableStateOf(sv(3)?.let { runCatching { com.pianopro.app.practice.PracticeMode.valueOf(it) }.getOrNull() } ?: com.pianopro.app.practice.PracticeMode.WAIT) }
            val minBar = 1   // compases desde 1 (la anacrusa va con el 1), intervalos con los dos extremos incluidos
            var fromBar by remember(pieceId) { mutableIntStateOf((sv(4)?.toIntOrNull() ?: minBar).coerceIn(minBar, total)) }
            var toBar by remember(pieceId) { mutableIntStateOf((sv(5)?.toIntOrNull() ?: minOf(total, 4)).coerceIn(fromBar, total)) }
            var loop by remember(pieceId) { mutableStateOf(sv(6)?.toBoolean() ?: true) }
            var ramp by remember(pieceId) { mutableStateOf(sv(7)?.toBoolean() ?: true) }
            var clicks by remember(pieceId) { mutableStateOf(sv(8)?.toBoolean() ?: true) }
            var keepGoing by remember(pieceId) { mutableStateOf(sv(9)?.toBoolean() ?: true) }
            LaunchedEffect(pieceId) {
                sv(10)?.toDoubleOrNull()?.let { pr.speed = it.coerceIn(0.3, 1.2) }
                if (pr.speed < minSpeed) pr.speed = minSpeed
            }
            // Velocidad del modo espera (vale para todas las obras); se puede cambiar también en plena vuelta
            LaunchedEffect(pieceId) { pr.changeWaitSpeed(maxOf(guidePrefs.getInt("velocidadEspera", 60) / 100.0, minSpeed)) }
            // Velocidad a medida: la app propone la de cada pasaje según lo que cuesta, y el ajuste a mano de esta obra se le suma
            val measured = remember(score, target) { com.pianopro.core.practice.RehearsalTempo(score, target) }
            var tailored by remember { mutableStateOf(guidePrefs.getBoolean("aMedida", true)) }
            val shifts = remember(pieceId) {
                val stored = guidePrefs.getString("$pieceId.velocidad", null)?.split(";")?.map { it.toIntOrNull() ?: 0 }.orEmpty()
                // Lo ajustado a mano hasta la 0.25.0 era sobre una propuesta más rápida: se conserva la velocidad elegida, no la diferencia
                if (guidePrefs.getBoolean("$pieceId.ajuste2", false)) stored else {
                    val old = measured.previous(1, total, HandSelection.BOTH); val new = measured.plan(1, total, HandSelection.BOTH)
                    val start = ((old.start - new.start) * 100).roundToInt(); val goal = ((old.goal - new.goal) * 100).roundToInt()
                    val kept = stored.mapIndexed { i, v -> if (v == 0) 0 else v + (if (i == 1) goal else start) }
                    guidePrefs.edit().putBoolean("$pieceId.ajuste2", true)
                        .apply { if (kept.isNotEmpty()) putString("$pieceId.velocidad", kept.joinToString(";")) }.apply()
                    kept
                }
            }
            var startShift by remember(pieceId) { mutableIntStateOf(shifts.getOrElse(0) { 0 }) }
            var goalShift by remember(pieceId) { mutableIntStateOf(shifts.getOrElse(1) { 0 }) }
            var waitShift by remember(pieceId) { mutableIntStateOf(shifts.getOrElse(2) { 0 }) }
            fun saveShifts() = guidePrefs.edit().putString("$pieceId.velocidad", "$startShift;$goalShift;$waitShift").apply()
            fun tempoFor(from: Int, to: Int, h: HandSelection): com.pianopro.core.practice.TempoPlan {
                val p = measured.plan(from, to, h)
                val start = (p.start + startShift / 100.0).coerceIn(com.pianopro.core.practice.GuidedCoach.MIN_SPEED, 1.0).coerceAtLeast(minSpeed)
                return com.pianopro.core.practice.TempoPlan(start, (p.goal + goalShift / 100.0).coerceIn(start, 1.0))
            }
            fun setWaitSpeed(v: Double) {
                pr.changeWaitSpeed(v); guidePrefs.edit().putInt("velocidadEspera", (pr.waitSpeed * 100).roundToInt()).apply()
                // Esperando tus notas, la partitura va al paso del metrónomo si suena: los dos cambian juntos
                if (vm.metronomeOn) vm.metroBpm = (target * pr.waitSpeed).roundToInt()
            }

            // ---- Ensayo guiado: la app decide qué toca ensayar y cuándo pasar al siguiente paso
            val allPhrases = remember(score) { com.pianopro.core.practice.PhraseFinder.find(score) }
            // Por tramos: se aprende uno, reposa y otro día se comprueba. El Tutor comparte ese progreso
            val uid = vm.store.currentUser?.id
            val tramos = remember(score) { com.pianopro.app.ui.TramoStore.load(ctx, uid, progKey, piece, itemId, score, target, allPhrases) }
            var known by remember(score) { mutableStateOf(com.pianopro.app.ui.TramoStore.known(ctx, uid, progKey)) }
            val coach = remember(score) {
                val stored = GuidedStore.load(guidePrefs, progKey, target, piece.id)
                com.pianopro.core.practice.GuidedCoach(allPhrases, total, score.hasLeftHand, score.hasRightHand,
                    startSpeed = maxOf(guidePrefs.getInt("inicio", 40) / 100.0, minSpeed), phraseSpeed = maxOf(guidePrefs.getInt("objetivo", 60) / 100.0, minSpeed),
                    tempoOf = if (tailored) ::tempoFor else null,
                    slowDownOnMistakes = guidePrefs.getBoolean("bajarAlFallar", true),
                    explore = true, hardBars = if (stored == null || ";READ;" in stored.first || ";HARD;" in stored.first) com.pianopro.core.practice.HardSpot.find(score, target) else null, alternate = true,
                    plays = { f, t, h -> com.pianopro.core.practice.PracticePlan.plays(score, f, t, h) },
                    tramos = tramos, knownOf = { i -> known?.getOrNull(i) ?: com.pianopro.core.practice.Known.NADA }, today = com.pianopro.app.ui.TramoStore::today,
                    trouble = { com.pianopro.app.ui.TeacherErrors.get(ctx, progKey).keys })
                    .also { c ->
                        stored?.let { (s, ratio) -> c.restore(s, ratio) }
                        if (stored != null && !com.pianopro.app.ui.TramoStore.saved(ctx, uid, progKey)) c.adopt()
                        c.follow()
                        // Un paso que seguía en la velocidad que se proponía antes pasa a la de ahora; si ya había subido, se queda
                        if (!guidePrefs.getBoolean("$progKey.calculo2", false)) {
                            val t = c.task
                            if (tailored && startShift == 0 && kotlin.math.abs(c.speed - maxOf(measured.previous(t.fromBar, t.toBar, t.hand).start, minSpeed)) < 0.011) c.retune()
                            guidePrefs.edit().putBoolean("$progKey.calculo2", true).apply()
                        }
                    }
            }
            fun saveCoach() { GuidedStore.save(guidePrefs, progKey, target, coach); tramos?.let { com.pianopro.app.ui.TramoStore.save(ctx, uid, progKey, it) } }
            var guided by remember(pieceId) { mutableStateOf(sv(0)?.toBoolean() ?: true) }   // pestaña: guiado o libre
            var guideWithAccomp by remember { mutableStateOf(guidePrefs.getBoolean("acompañar", false)) }
            // «Bajar la velocidad al fallar» (vale para todas las obras, en el ensayo guiado y en el libre)
            var slowDown by remember { mutableStateOf(guidePrefs.getBoolean("bajarAlFallar", true)) }
            LaunchedEffect(slowDown) { pr.slowDownOnMistakes = slowDown; coach.slowDownOnMistakes = slowDown }
            fun changeSlowDown(v: Boolean) { slowDown = v; guidePrefs.edit().putBoolean("bajarAlFallar", v).apply() }
            var guideOn by remember { mutableStateOf(false) }          // hay una sesión guiada en marcha
            var guidedLoops by remember { mutableIntStateOf(0) }       // vueltas de esta sesión guiada (el controlador empieza de cero en cada una)
            var guideRound by remember { mutableStateOf(false) }       // la vuelta actual la lanzó el ensayo guiado
            var coachMsg by remember(score) { mutableStateOf(coach.instruction()) }
            var coachTick by remember { mutableIntStateOf(0) }
            var stageChanged by remember { mutableStateOf(false) }
            // Recomendación de dejarlo por hoy: se puede seguir igual, y ya no se vuelve a preguntar hasta aprender otro tramo
            var askRest by remember(score) { mutableStateOf<com.pianopro.core.practice.GuidedCoach.Rest?>(null) }
            var restOk by remember(score) { mutableStateOf(false) }
            // Lo aprendido en el Tutor antes de que compartieran el progreso
            LaunchedEffect(score) {
                if (tramos == null || known != null) return@LaunchedEffect
                val done = com.pianopro.app.ui.TutorProgress.done(ctx, uid, progKey)
                if (done.isEmpty()) return@LaunchedEffect
                val lesson = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                    runCatching { com.pianopro.app.ui.TutorLessons.get(score, target, com.pianopro.app.ui.TeacherErrors.get(ctx, progKey), piece.title, piece.composer, com.pianopro.core.tutor.Reach.of(vm.store.currentUser?.hands)) }.getOrNull()
                } ?: return@LaunchedEffect
                known = com.pianopro.core.tutor.LessonKnown.of(lesson, done, allPhrases).also { com.pianopro.app.ui.TramoStore.saveKnown(ctx, uid, progKey, it) }
                if (!guideOn && !pr.running) { coach.follow(); coachMsg = coach.instruction(); coachTick++ }
            }
            val task = remember(coachTick, score) { coach.task }
            var chosenSpeed by remember(score) { mutableStateOf<Double?>(null) }   // tempo elegido a mano en plena vuelta: vale desde la siguiente
            /** Esperando tus notas, en el ensayo guiado: la velocidad de este pasaje y esta mano, más lo que hayas ajustado. */
            fun tailoredWait(t: com.pianopro.core.practice.GuidedTask) =
                (measured.plan(t.fromBar, t.toBar, t.hand).start + waitShift / 100.0).coerceIn(0.3, 1.0).coerceAtLeast(minSpeed)
            fun applyWaitSpeed(v: Double) {
                if (kotlin.math.abs(v - pr.waitSpeed) < 0.001) return
                pr.changeWaitSpeed(v)   // el metrónomo la sigue solo (initMetronome), salvo que lo hayas puesto a mano
            }
            /** Botones de velocidad mientras se espera: a medida, el cambio se guarda solo para esta obra. */
            fun adjustWait(v: Double) {
                if (!guided || !tailored) return setWaitSpeed(v)
                val t = coach.task
                applyWaitSpeed(v)
                if (vm.metronomeOn) vm.metroBpm = (target * pr.waitSpeed).roundToInt()
                waitShift = ((pr.waitSpeed - measured.plan(t.fromBar, t.toBar, t.hand).start) * 100).roundToInt(); saveShifts()
            }
            LaunchedEffect(guided, tailored, coachTick) {
                if (guided && tailored) { if (!coach.task.atTempo) applyWaitSpeed(tailoredWait(coach.task)) }
                else applyWaitSpeed(maxOf(guidePrefs.getInt("velocidadEspera", 60) / 100.0, minSpeed))
            }
            // Los compases donde se tropieza se guardan para que los comenten el profesor y el tutor
            val appCtx = ctx.applicationContext
            val keepPasses: (com.pianopro.core.practice.PracticePlan, List<com.pianopro.core.practice.BarPass>) -> Unit = { p, l ->
                com.pianopro.app.ui.TeacherErrors.add(appCtx, progKey, l, cleanCounts = !twoHands || p.practiced == HandSelection.BOTH)
            }
            // Las vueltas que recorren justo lo que mandó el profesor, con todas las manos, cuentan para los deberes
            val keepTake: (com.pianopro.core.practice.PracticePlan, com.pianopro.core.eval.Performance) -> Unit = { p, perf ->
                if (!twoHands || p.practiced == HandSelection.BOTH) vm.checkHomework(piece, score, p.fromBar..p.toBar, perf)
            }
            val lostTake: (com.pianopro.core.practice.PracticePlan, Boolean) -> Unit = { p, paused ->
                if (!twoHands || p.practiced == HandSelection.BOTH) vm.homeworkLost(piece, score, p.fromBar..p.toBar, paused)
            }
            fun startGuidedRound() {
                if (!guideOn) guidedLoops = 0
                // Primera vuelta del día: se comprueba si recuerdas lo que aprendiste otro día
                if (!guideOn && GuidedStore.newDay(guidePrefs, progKey, coach)) { coachMsg = coach.instruction(); coachTick++ }
                chosenSpeed?.let { coach.choose(it); chosenSpeed = null; saveCoach(); coachTick++ }
                val t = coach.task
                if (t.stage == com.pianopro.core.practice.GuidedStage.DONE) { guideOn = false; return }
                if (t.atTempo) pr.speed = t.speed else if (tailored) applyWaitSpeed(tailoredWait(t))
                val plan = com.pianopro.core.practice.PracticePlan(score, t.hand, t.fromBar, t.toBar, com.pianopro.core.fingering.HandEase.of(score, vm.store.currentUser?.hands))
                val out = if (vm.output == Output.PIANO && canSend) Output.PIANO else Output.ALTAVOZ
                guideRound = true; guideOn = true; stageChanged = false
                pr.start(plan, if (t.atTempo) com.pianopro.app.practice.PracticeMode.TEMPO else com.pianopro.app.practice.PracticeMode.WAIT,
                    (score.backing.isNotEmpty() || (guideWithAccomp && twoHands && t.hand != HandSelection.BOTH)), false, false, true, out, target, true, onPasses = keepPasses, onTake = keepTake, onLost = lostTake)
                if (!pr.running) { guideRound = false; guideOn = false }
            }
            // Al acabar cada vuelta: el profesor la evalúa, decide el siguiente paso y, si sigue en el mismo, lanza otra vuelta.
            // Solo depende de pr.running: si dependiera también de guideRound, al ponerlo a false aquí dentro
            // Compose cancelaría esta misma corrutina y la siguiente vuelta no llegaría a empezar.
            LaunchedEffect(pr.running) {
                if (pr.running || !guideRound) return@LaunchedEffect
                guideRound = false
                val pct = pr.lastPercent
                if (pct == null || !guideOn) { guideOn = false; return@LaunchedEffect }
                guidedLoops++
                val before = coach.stage to coach.phraseIndex
                coachMsg = coach.onRound(pct, pr.errorsByBar, pr.steady) + (pr.rhythmNote?.let { " $it" } ?: "")
                com.pianopro.app.debug.DebugLog.log("guiado", "vuelta $pct % -> frase ${coach.phraseIndex + 1} paso ${coach.stage} tempo ${Math.round(coach.speed * 100)}% listo=${coach.ready}: $coachMsg")
                saveCoach()
                // Con un tramo aprendido hoy, el ejercicio siguiente queda abierto mientras este reposa
                if (itemId != MainViewModel.FUN_ITEM && tramos?.today(com.pianopro.app.ui.TramoStore.today()) != null) vm.store.rest(itemId, com.pianopro.app.ui.TramoStore.today())
                coachTick++
                stageChanged = (coach.stage to coach.phraseIndex) != before
                if (stageChanged) chosenSpeed = null
                if (coach.stage == com.pianopro.core.practice.GuidedStage.DONE) { guideOn = false; return@LaunchedEffect }
                coach.rest?.let { askRest = it; restOk = false; guideOn = false; return@LaunchedEffect }
                // Sigue solo: un momento para leer el comentario (algo más si cambia de paso) y otra vuelta.
                // (En pausa, esta espera también se congela y la vuelta no empieza hasta pulsar «Continuar».)
                com.pianopro.app.practice.PauseClock.delayMs(if (stageChanged) 4500.0 else 2500.0)
                com.pianopro.app.practice.PauseClock.awaitRunning()
                if (guideOn && !pr.running) startGuidedRound()
            }
            val shownHand = if (guided) task.hand else hand
            // «Progresar»: pasa al siguiente paso; si había una vuelta en marcha, se corta y empieza la del paso nuevo.
            val readyNow = remember(coachTick) { coach.ready }
            LaunchedEffect(guided, readyNow, coachTick, guideOn) {
                progressBtn.value = if (guided && readyNow) (coach.nextLabel() to {
                    val wasOn = guideOn || pr.running
                    guideRound = false
                    if (pr.running) pr.stop()
                    chosenSpeed = null
                    coachMsg = coach.advanceNow()
                    com.pianopro.app.debug.DebugLog.log("guiado", "Progresar pulsado -> frase ${coach.phraseIndex + 1} paso ${coach.stage}")
                    saveCoach()
                    coachTick++
                    if (wasOn) startGuidedRound()
                }) else null
            }
            DisposableEffect(Unit) { onDispose { progressBtn.value = null } }
            // El profesor manda ensayar un pasaje: ensayo libre en esos compases (y con esa mano si es cosa de una sola)
            fun practicePassage(f: Int, t: Int, h: com.pianopro.core.model.Hand?) {
                if (pr.running) pr.stop()
                guideOn = false; guideRound = false
                guided = false
                fromBar = f.coerceIn(minBar, total); toBar = t.coerceIn(fromBar, total); loop = true
                if (twoHands && h != null) hand = if (h == com.pianopro.core.model.Hand.RIGHT) HandSelection.RIGHT else HandSelection.LEFT
                vm.toast = "Ensayo libre: " + (if (fromBar == toBar) "compás $fromBar" else "compases $fromBar–$toBar") + ". Pulsa «Ensayar compases» cuando quieras."
            }
            LaunchedEffect(pieceId) { if (com.pianopro.app.ui.TeacherLink.takeGuided(pieceId)) guided = true }
            askRest?.let { why ->
                val day = com.pianopro.app.ui.TramoStore.today()
                fun close(go: Boolean) { askRest = null; restOk = go; coach.keepGoing(); coachMsg = coach.instruction(); coachTick++; if (go) startGuidedRound() }
                androidx.compose.material3.AlertDialog(onDismissRequest = { close(false) },
                    title = { Text(if (why == com.pianopro.core.practice.GuidedCoach.Rest.APRENDIDO) "Lo nuevo, por hoy, ya está" else "Déjalo descansar") },
                    text = { Text(if (why == com.pianopro.core.practice.GuidedCoach.Rest.APRENDIDO)
                        (tramos?.today(day)?.let { t -> "Has ${if (t.slipped) "reparado" else "aprendido"} los ${t.text()}. " } ?: "") + "Aprender más ahora puede borrar parte de lo de hoy. Mañana lo tocas una vez, sin calentar, y si sale empiezas otro tramo." +
                            (vm.store.currentUser?.let { u -> runCatching { com.pianopro.core.progress.Locks(u).openedByResting(itemId) }.getOrNull() }?.let { " Mientras reposa, hoy tienes abierto el ejercicio siguiente: «${it.title}»." } ?: "")
                        else if (coach.canMove) "Es el segundo día que este pasaje no mejora. No lo aplaces más: pasa a lo siguiente y vuelve a él cuando tengas más soltura."
                        else (coach.stuckBar?.let { "El compás $it se resiste hoy. " } ?: "Llevas un rato sin mejorar en los compases ${task.fromBar}–${task.toBar}. ") +
                            "Suele salir mejor después de dormir: mañana sigues donde lo dejas. Si mañana tampoco sale, podrás avanzar igual." + (if (coach.stuckBar != null) " También puedes verlo en el Tutor, con ejercicios para esa dificultad." else "")) },
                    confirmButton = { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        coach.stuckBar?.let { b -> TextButton(onClick = { close(false); com.pianopro.app.ui.TeacherLink.pendingTutor = piece.id to b..b; vm.go(Screen.TutorS(piece.id, itemId)) }) { Text("Verlo en el Tutor") } }
                        if (coach.canMove) Button(onClick = { askRest = null; coachMsg = coach.moveOn(); saveCoach(); coachTick++ }) { Text("Pasar a lo siguiente") }
                        else Button(onClick = { close(false) }) { Text("Dejarlo por hoy") }
                    } },
                    dismissButton = { TextButton(onClick = { close(true) }, enabled = connected != null) { Text("Seguir de todos modos") } })
            }
            LaunchedEffect(pieceId) { com.pianopro.app.ui.TeacherLink.take(pieceId)?.let { practicePassage(it.fromBar, it.toBar, it.hand) } }
            if (teacher) com.pianopro.app.ui.TeacherDialog(score, target, piece.title, piece.composer, errorsKey = progKey,
                errorsByBar = if (pr.running) pr.errorsByBar else emptyMap(),
                onPractice = { f, t, h -> teacher = false; practicePassage(f, t, h) },
                onExercise = { spec -> teacher = false; pr.stop(); vm.go(Screen.PieceS(com.pianopro.app.ui.TeacherLink.openExercise(spec), MainViewModel.FUN_ITEM)) },
                onDismiss = { teacher = false })
            LaunchedEffect(guided, hand, accompany, mode, fromBar, toBar, loop, ramp, clicks, keepGoing, pr.speed) {
                guidePrefs.edit().putString("$pieceId.ajustes",
                    listOf(guided, hand.name, accompany, mode.name, fromBar, toBar, loop, ramp, clicks, keepGoing, pr.speed).joinToString("|")).apply()
            }
            val session = pr.running || guideOn
            LaunchedEffect(session) { sessionOn.value = session; if (session) GuidedStore.markRehearsed(guidePrefs, vm.store.currentUser?.id, progKey); if (!session) com.pianopro.app.practice.PauseClock.reset() }
            DisposableEffect(Unit) { onDispose { sessionOn.value = false; com.pianopro.app.practice.PauseClock.reset() } }

            if (connected == null) SectionCard {
                Text("Conecta el piano por USB: el ensayo necesita oír lo que tocas.", color = BadRed)
                NoPianoButtons(vm, piece.id, itemId)
            }
            HomeworkPracticeCard(vm, piece, score, session, connected != null) { bars ->
                guideOn = false; guideRound = false; guided = false
                hand = HandSelection.BOTH; fromBar = bars.first; toBar = bars.last; loop = true
                mode = com.pianopro.app.practice.PracticeMode.WAIT; keepGoing = true
                val plan = com.pianopro.core.practice.PracticePlan(score, hand, fromBar, toBar, com.pianopro.core.fingering.HandEase.of(score, vm.store.currentUser?.hands))
                val out = if (vm.output == Output.PIANO && canSend) Output.PIANO else Output.ALTAVOZ
                pr.start(plan, mode, accompany && score.backing.isNotEmpty(), loop, ramp, clicks, out, target, keepGoing, onPasses = keepPasses, onTake = keepTake, onLost = lostTake)
            }
            if (!session) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = guided, onClick = { guided = true }, label = { Text("Ensayo guiado") })
                FilterChip(selected = !guided, onClick = { guided = false; guideOn = false }, label = { Text("Ensayo libre") })
            }
            if (!session && guided) SectionCard {
                Label("Qué toca ahora")
                val prog = remember(coachTick) { coach.progress }
                androidx.compose.material3.LinearProgressIndicator(progress = { prog }, modifier = Modifier.fillMaxWidth())
                if (tramos != null) { val l = remember(coachTick) { tramos.list }; com.pianopro.app.ui.TramoStrip(l, l.indexOfFirst { task.toBar in it.bars })
                    val p = remember(coachTick) { tramos.pending.sorted() }
                    if (p.isNotEmpty()) Text("Pendiente: ${com.pianopro.core.teaching.Bars.text(p)}. Se toca suelto un poco cada día.", style = MaterialTheme.typography.bodySmall, color = Color(0xFF7A4E00)) }
                val t = task
                Text(if (t.stage == com.pianopro.core.practice.GuidedStage.DONE) "Obra completada"
                    else if (t.stage in listOf(com.pianopro.core.practice.GuidedStage.JOIN, com.pianopro.core.practice.GuidedStage.REVIEW, com.pianopro.core.practice.GuidedStage.READ, com.pianopro.core.practice.GuidedStage.HARD,
                        com.pianopro.core.practice.GuidedStage.SETTLE, com.pianopro.core.practice.GuidedStage.OTHER, com.pianopro.core.practice.GuidedStage.SECTION))
                        "${coach.label(t.stage)} · compases ${t.fromBar}–${t.toBar}" + (if (t.atTempo) " · ${(t.speed * 100).roundToInt()} % del tempo" else "")
                    else "Frase ${t.phraseIndex + 1} de ${allPhrases.size} · ${coach.label(t.stage)} · compases ${t.fromBar}–${t.toBar}" +
                        (if (t.atTempo) " · ${(t.speed * 100).roundToInt()} % del tempo" else ""),
                    fontWeight = FontWeight.Medium)
                Text(coachMsg)
                if (t.stage != com.pianopro.core.practice.GuidedStage.DONE) {
                    Button(onClick = { if (!restOk && coach.due().isEmpty() && coach.enoughToday()) askRest = com.pianopro.core.practice.GuidedCoach.Rest.APRENDIDO else startGuidedRound() }, enabled = connected != null, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                        Text(if (prog > 0f || coach.rounds > 0) "▶ Continuar el ensayo guiado" else "▶ Empezar el ensayo guiado", fontSize = 17.sp)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { coachMsg = coach.skip(); saveCoach(); coachTick++; guideOn = false }) { Text("Ya me lo sé: saltar paso") }
                        TextButton(onClick = { coachMsg = coach.restartPhrase(); saveCoach(); coachTick++; guideOn = false }) { Text("Repetir la frase desde el principio") }
                    }
                }
            }
            if (!session && !guided) SectionCard {
                Label("Qué ensayas")
                if (twoHands) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (h in HandSelection.values()) FilterChip(selected = hand == h, onClick = { hand = h }, label = { Text(h.etiqueta) })
                }
                val phrases = remember(score) { com.pianopro.core.practice.PhraseFinder.find(score) }
                if (phrases.size > 1) {
                    Text("Frases (las detecta la app)", fontWeight = FontWeight.Medium)
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        phrases.forEachIndexed { i, ph ->
                            FilterChip(selected = fromBar == ph.fromBar && toBar == ph.toBar,
                                onClick = { fromBar = ph.fromBar; toBar = ph.toBar },
                                label = { Text("Frase ${i + 1} · c. ${ph.fromBar}–${ph.toBar}") })
                        }
                    }
                    val cur = phrases.indexOfFirst { it.fromBar == fromBar && it.toBar == toBar }
                    if (cur >= 0) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (cur + 1 < phrases.size) TextButton(onClick = { val n = phrases[cur + 1]; fromBar = n.fromBar; toBar = n.toBar }) { Text("Frase siguiente ›") }
                        if (cur + 1 < phrases.size) TextButton(onClick = { val n = phrases[cur + 1]; toBar = n.toBar }) { Text("Unir con la siguiente") }
                    }
                }
                Text("Compases", fontWeight = FontWeight.Medium)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("del")
                    OutlinedButton(onClick = { fromBar = maxOf(minBar, fromBar - 1) }) { Text("−") }
                    Text("$fromBar", fontWeight = FontWeight.Bold)
                    OutlinedButton(onClick = { fromBar = minOf(total, fromBar + 1); if (toBar < fromBar) toBar = fromBar }) { Text("+") }
                    Text("al")
                    OutlinedButton(onClick = { toBar = maxOf(fromBar, toBar - 1) }) { Text("−") }
                    Text("$toBar", fontWeight = FontWeight.Bold)
                    OutlinedButton(onClick = { toBar = minOf(total, toBar + 1) }) { Text("+") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { fromBar = minBar; toBar = total }) { Text("Toda la obra ($total)") }
                    TextButton(onClick = { toBar = minOf(total, fromBar + 3) }) { Text("4 compases") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (m in com.pianopro.app.practice.PracticeMode.values()) FilterChip(selected = mode == m, onClick = { mode = m }, label = { Text(m.etiqueta) })
                }
                OutlinedButton(onClick = {
                    fromBar = minBar; toBar = total
                    val plan = com.pianopro.core.practice.PracticePlan(score, hand, minBar, total, com.pianopro.core.fingering.HandEase.of(score, vm.store.currentUser?.hands))
                    val out = if (vm.output == Output.PIANO && canSend) Output.PIANO else Output.ALTAVOZ
                    pr.start(plan, mode, accompany && (score.backing.isNotEmpty() || (twoHands && hand != HandSelection.BOTH)), loop, ramp, clicks, out, target, keepGoing, onPasses = keepPasses, onTake = keepTake, onLost = lostTake)
                }, enabled = connected != null, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("▶ Ensayar la obra completa", fontSize = 16.sp) }
                Button(onClick = {
                    val plan = com.pianopro.core.practice.PracticePlan(score, hand, fromBar, toBar, com.pianopro.core.fingering.HandEase.of(score, vm.store.currentUser?.hands))
                    val out = if (vm.output == Output.PIANO && canSend) Output.PIANO else Output.ALTAVOZ
                    pr.start(plan, mode, accompany && (score.backing.isNotEmpty() || (twoHands && hand != HandSelection.BOTH)), loop, ramp, clicks, out, target, keepGoing, onPasses = keepPasses, onTake = keepTake, onLost = lostTake)
                }, enabled = connected != null, modifier = Modifier.fillMaxWidth().height(56.dp)) { Text("▶ Ensayar compases $fromBar–$toBar", fontSize = 17.sp) }
            }
            if (session) {
                SectionCard {
                    val recentWrong = System.currentTimeMillis() - pr.lastWrongAt < 600
                    if (paused) Text("⏸ EN PAUSA", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = BadRed)
                    else Text(if (pr.running) pr.prompt else "Siguiente vuelta en un momento…", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = if (recentWrong) BadRed else Navy)
                    Text("Aciertos ${pr.correct} · Fallos ${pr.wrong} · Vueltas ${if (guided && guideOn) guidedLoops else pr.loops}" + (pr.lastPercent?.let { " · Última: $it %" } ?: ""),
                        style = MaterialTheme.typography.bodyMedium)
                    if (guided && guideOn) {
                        Text(if (task.stage == com.pianopro.core.practice.GuidedStage.JOIN) "Unión · compases ${task.fromBar}–${task.toBar}"
                            else if (task.stage in listOf(com.pianopro.core.practice.GuidedStage.REVIEW, com.pianopro.core.practice.GuidedStage.SETTLE, com.pianopro.core.practice.GuidedStage.OTHER, com.pianopro.core.practice.GuidedStage.SECTION)) coach.label(task.stage)
                            else "Frase ${task.phraseIndex + 1} de ${allPhrases.size} · ${coach.label(task.stage)}", fontWeight = FontWeight.Medium)
                        Text("Compases ${task.fromBar}–${task.toBar} · tempo ${((if (task.atTempo) pr.speed else pr.waitSpeed) * 100).roundToInt()} %", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                        Text(coachMsg, style = MaterialTheme.typography.bodyMedium)
                    } else Text("Compases $fromBar–$toBar · tempo ${((if (mode == com.pianopro.app.practice.PracticeMode.WAIT) pr.waitSpeed else pr.speed) * 100).roundToInt()} %", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                    // Velocidad en plena vuelta: esperando tus notas cambia al momento; al ritmo, desde la vuelta siguiente
                    val waitingRound = if (guided && guideOn) !task.atTempo else mode == com.pianopro.app.practice.PracticeMode.WAIT
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        val sp = if (waitingRound) pr.waitSpeed else chosenSpeed ?: pr.speed
                        fun change(v: Double) { if (waitingRound) adjustWait(v) else if (guided) chosenSpeed = v.coerceIn(0.2, 1.0) else pr.speed = v.coerceIn(0.3, 1.2) }
                        Text("Velocidad", modifier = Modifier.weight(1f))
                        OutlinedButton(onClick = { change(sp - 0.05) }) { Text("−") }
                        Text("${(sp * 100).roundToInt()} %", fontWeight = FontWeight.Bold)
                        OutlinedButton(onClick = { change(sp + 0.05) }) { Text("+") }
                    }
                    if (!waitingRound) Text("Al ritmo, el cambio vale desde la vuelta siguiente.", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                    if (paused) Text("El metrónomo y el acompañamiento están congelados y no analizo lo que tocas. Pulsa «Continuar» (abajo) para seguir desde el mismo punto.",
                        style = MaterialTheme.typography.bodySmall)
                    Button(onClick = { guideOn = false; guideRound = false; pr.stop(byButton = true) }, modifier = Modifier.fillMaxWidth()) { Text("■ Parar ensayo") }
                }
            }
            // Metrónomo libre (como en el resto de la app) para «Esperar mis notas»; en «Al ritmo» el ensayo lleva
            // su propio metrónomo, que sigue al tempo del ensayo cuando sube.
            if (if (guided) !task.atTempo else mode == com.pianopro.app.practice.PracticeMode.WAIT) SectionCard {
                MetronomeBar(vm, "ensayo-${piece.id}", target * pr.waitSpeed, score.beatsPerMeasureNum)
            }
            if (!guided) pr.message?.let { msg -> SectionCard { Label("Cómo vas"); Text(msg) } }
            val worst = pr.errorsByBar.entries.sortedByDescending { it.value }.firstOrNull()?.takeIf { it.value >= 2 }
            if (!pr.running && !guided && worst != null) OutlinedButton(onClick = { fromBar = worst.key; toBar = worst.key; loop = true; mode = com.pianopro.app.practice.PracticeMode.WAIT }) {
                Text("Ensayar solo el compás ${worst.key}")
            }
            // Todo lo que no hace falta para empezar: se abre solo si se quiere cambiar algo
            val speedText = if (guided) (if (tailored) "velocidad a medida" else "la misma velocidad en todas las obras")
                else "al ${((if (mode == com.pianopro.app.practice.PracticeMode.WAIT) pr.waitSpeed else pr.speed) * 100).roundToInt()} % del tempo"
            val followText = listOf("seguimiento normal", "cursor que avanza", "notas que se mueven").getOrElse(com.pianopro.app.ui.UiPrefs.followMode) { "seguimiento normal" }
            if (!session) Fold("Ajustes del ensayo", listOfNotNull(speedText, if (guided && twoHands) (if (guideWithAccomp) "con acompañamiento" else "sin acompañamiento") else null, followText,
                com.pianopro.app.ui.Arrangements.get(piece.id).takeIf { com.pianopro.app.ui.Arrangements.applies(piece) && !it.isOriginal }?.let { com.pianopro.app.ui.Arrangements.describe(it) }).joinToString(" · "), settingsOpen, { settingsOpen = it }) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    com.pianopro.app.ui.ArrangerSelector(piece, vm = vm)
                    if (guided) {
                        if (twoHands) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(selected = !guideWithAccomp, onClick = { guideWithAccomp = false; guidePrefs.edit().putBoolean("acompañar", false).apply() },
                                label = { Text("Sin acompañamiento") })
                            FilterChip(selected = guideWithAccomp, onClick = { guideWithAccomp = true; guidePrefs.edit().putBoolean("acompañar", true).apply() },
                                label = { Text("Con acompañamiento") })
                        }
                        if (twoHands) Text(if (guideWithAccomp) "Cuando ensayas una mano, la app toca la otra." else "La app no toca nada: te dice qué ensayar, te escucha y te evalúa.",
                            style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                        // Tempos del ensayo guiado (valen para todas las obras)
                        var startPct by remember { mutableIntStateOf(guidePrefs.getInt("inicio", 40)) }
                        var goalPct by remember { mutableIntStateOf(guidePrefs.getInt("objetivo", 60)) }
                        fun refreshTempos() { coach.retune(); saveCoach(); coachMsg = coach.instruction(); coachTick++ }
                        fun saveTempos() {
                            guidePrefs.edit().putInt("inicio", startPct).putInt("objetivo", goalPct).apply()
                            coach.startSpeed = maxOf(startPct / 100.0, minSpeed); coach.phraseSpeed = maxOf(goalPct / 100.0, minSpeed); refreshTempos()
                        }
                        if (minSpeed > 0) Text("En Piano moderno el ritmo es parte de lo que se aprende: este ejercicio se ensaya como mínimo al ${(minSpeed * 100).roundToInt()} % del tempo (${(target * minSpeed).roundToInt()} negras por minuto).",
                            style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Velocidad a medida de la obra", modifier = Modifier.weight(1f))
                            Switch(checked = tailored, onCheckedChange = {
                                tailored = it; guidePrefs.edit().putBoolean("aMedida", it).apply()
                                coach.tempoOf = if (it) ::tempoFor else null; refreshTempos()
                            })
                        }
                        if (tailored) {
                            // Lo que se ensaya ahora, con las dos manos y al ritmo: es lo que se ve y se ajusta
                            val now = remember(coachTick, startShift, goalShift) { coach.task.let { tempoFor(it.fromBar, it.toBar, HandSelection.BOTH) } }
                            val s = (now.start * 100).roundToInt(); val g = (now.goal * 100).roundToInt()
                            Text("Calculo la velocidad de cada pasaje según lo rápido que va, los saltos${if (twoHands) ", los acordes y lo que cuesta juntar las manos" else " y los acordes"}. Compases ${task.fromBar}–${task.toBar}${if (twoHands) ", manos juntas" else ""}: ${if (s == g) "al $s %" else "del $s % al $g %"}. Si no te va bien, cámbiala: el ajuste vale para todos los pasajes de esta obra.",
                                style = MaterialTheme.typography.bodySmall)
                            fun shift(start: Int, goal: Int) {
                                val p = measured.plan(task.fromBar, task.toBar, HandSelection.BOTH)
                                val moved = start != s
                                startShift = start - (p.start * 100).roundToInt(); goalShift = maxOf(start, goal) - (p.goal * 100).roundToInt(); saveShifts()
                                if (moved) refreshTempos() else { coachMsg = coach.instruction(); coachTick++ }
                            }
                            val lowest = maxOf(20, (minSpeed * 100).roundToInt())
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Empieza al")
                                OutlinedButton(onClick = { shift(maxOf(lowest, s - 5), g) }) { Text("−") }
                                Text("$s %", fontWeight = FontWeight.Bold)
                                OutlinedButton(onClick = { shift(minOf(100, s + 5), g) }) { Text("+") }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Pasa al")
                                OutlinedButton(onClick = { shift(s, maxOf(s, g - 5)) }) { Text("−") }
                                Text("$g %", fontWeight = FontWeight.Bold)
                                OutlinedButton(onClick = { shift(s, minOf(100, g + 5)) }) { Text("+") }
                            }
                            if (startShift != 0 || goalShift != 0 || waitShift != 0) TextButton(onClick = {
                                startShift = 0; goalShift = 0; waitShift = 0; saveShifts(); refreshTempos()
                            }) { Text("Volver a la velocidad recomendada") }
                        } else Text("Tempo de cada frase: empieza al $startPct % y la doy por buena al $goalPct %. Con la obra completa al $goalPct %, subimos hasta el 100 %.",
                            style = MaterialTheme.typography.bodySmall)
                        if (!tailored) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Empieza al")
                            OutlinedButton(onClick = { startPct = maxOf(25, startPct - 5); saveTempos() }) { Text("−") }
                            Text("$startPct %", fontWeight = FontWeight.Bold)
                            OutlinedButton(onClick = { startPct = minOf(goalPct, startPct + 5); saveTempos() }) { Text("+") }
                        }
                        if (!tailored) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Pasa al")
                            OutlinedButton(onClick = { goalPct = maxOf(startPct, goalPct - 5); saveTempos() }) { Text("−") }
                            Text("$goalPct %", fontWeight = FontWeight.Bold)
                            OutlinedButton(onClick = { goalPct = minOf(100, goalPct + 5); saveTempos() }) { Text("+") }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Bajar la velocidad al fallar", modifier = Modifier.weight(1f)); Switch(checked = slowDown, onCheckedChange = { changeSlowDown(it) })
                        }
                        Text(if (slowDown) "Si una vuelta al ritmo sale mal (menos del 70 %), bajo el tempo un 5 %."
                            else "Aunque falles, no bajo el tempo: se queda igual hasta que vuelva a salir bien, y entonces sigue subiendo.",
                            style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                        Text("Aprendizaje de ${com.pianopro.app.ui.Arrangements.versionName(piece)} (cada arreglo lleva el suyo)",
                            style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                        OutlinedButton(onClick = { confirmForget = true }) { Text("Olvidar el aprendizaje y empezar de cero") }
                        if (confirmForget) androidx.compose.material3.AlertDialog(
                            onDismissRequest = { confirmForget = false },
                            title = { Text("¿Olvidar el aprendizaje?") },
                            text = { Text("Se borra lo que llevas aprendido de ${com.pianopro.app.ui.Arrangements.versionName(piece)} en el ensayo guiado y vuelves a empezar por la primera frase. Las notas de tus evaluaciones y lo superado en el Tutor no se borran.") },
                            confirmButton = { TextButton(onClick = {
                                confirmForget = false
                                GuidedStore.forget(guidePrefs, progKey)
                                known = emptyList(); com.pianopro.app.ui.TramoStore.forget(ctx, uid, progKey)
                                coach.reset()
                                coachMsg = coach.instruction(); coachTick++; guideOn = false
                            }) { Text("Olvidar") } },
                            dismissButton = { TextButton(onClick = { confirmForget = false }) { Text("Cancelar") } })
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(selected = vm.output == Output.ALTAVOZ, onClick = { vm.output = Output.ALTAVOZ }, label = { Text("Metrónomo por el altavoz") })
                            FilterChip(selected = vm.output == Output.PIANO, onClick = { if (canSend) vm.output = Output.PIANO else vm.toast = "Conecta el piano por USB" }, label = { Text("Por mi piano") })
                        }
                        // Mismos controles que en el ensayo libre; sin acompañamiento, solo el volumen general del piano
                        if (twoHands && guideWithAccomp) AccompLevelControls(vm) else PianoVolumeControls(vm)
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Repetir en bucle", modifier = Modifier.weight(1f)); Switch(checked = loop, onCheckedChange = { loop = it })
                        }
                        if (twoHands && hand != HandSelection.BOTH) Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("La app toca la ${if (hand == HandSelection.RIGHT) "mano izquierda" else "mano derecha"}", modifier = Modifier.weight(1f))
                            Switch(checked = accompany, onCheckedChange = { accompany = it })
                        }
                        else if (score.backing.isNotEmpty()) Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("La app toca la banda (la melodía) mientras tú acompañas", modifier = Modifier.weight(1f))
                            Switch(checked = accompany, onCheckedChange = { accompany = it })
                        }
                        if (mode == com.pianopro.app.practice.PracticeMode.WAIT) Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Si fallo una nota, seguir adelante", modifier = Modifier.weight(1f)); Switch(checked = keepGoing, onCheckedChange = { keepGoing = it })
                        }
                        Text(if (mode == com.pianopro.app.practice.PracticeMode.WAIT) {
                            if (keepGoing) "La partitura te espera, sin prisa. Si fallas una nota, se apunta el fallo y sigues con la siguiente, como al tocar una obra."
                            else "La partitura no avanza hasta que tocas la nota (o el acorde) correcta. Ideal para aprender las notas de un pasaje difícil."
                        } else "Un compás de cuenta y a tocar a tempo. Al terminar cada vuelta te digo el porcentaje de acierto.",
                            style = MaterialTheme.typography.bodySmall)
                        val waitMode = mode == com.pianopro.app.practice.PracticeMode.WAIT
                        val sp = if (waitMode) pr.waitSpeed else pr.speed
                        Text("${if (waitMode) "Velocidad" else "Tempo"}: ${(sp * 100).roundToInt()} % (${(target * sp).roundToInt()} negras/min)")
                        Slider(value = sp.toFloat(), onValueChange = { val v = (it * 20).roundToInt() / 20.0; if (waitMode) setWaitSpeed(v) else pr.speed = v }, valueRange = 0.3f..1.2f, steps = 17)
                        val advised = remember(score, fromBar, toBar, hand) { measured.plan(fromBar, toBar, hand).start.coerceAtLeast(maxOf(0.3, minSpeed)) }
                        if (kotlin.math.abs(sp - advised) > 0.01) TextButton(onClick = { if (waitMode) setWaitSpeed(advised) else pr.speed = advised }) {
                            Text("Recomendada para empezar estos compases: ${(advised * 100).roundToInt()} %") }
                        if (mode == com.pianopro.app.practice.PracticeMode.TEMPO) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Subir el tempo cuando aciertes (+5 % con 90 % o más)", modifier = Modifier.weight(1f)); Switch(checked = ramp, onCheckedChange = { ramp = it })
                            }
                            if (ramp) Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Bajar la velocidad al fallar", modifier = Modifier.weight(1f)); Switch(checked = slowDown, onCheckedChange = { changeSlowDown(it) })
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Metrónomo mientras tocas", modifier = Modifier.weight(1f)); Switch(checked = clicks, onCheckedChange = { clicks = it })
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(selected = vm.output == Output.ALTAVOZ, onClick = { vm.output = Output.ALTAVOZ }, label = { Text("Acompañamiento por el altavoz") })
                            FilterChip(selected = vm.output == Output.PIANO, onClick = { if (canSend) vm.output = Output.PIANO else vm.toast = "Conecta el piano por USB" }, label = { Text("Por mi piano") })
                        }
                        AccompLevelControls(vm)
                    }
                    FollowModes()
                }
            }
            else Fold("Seguimiento", followText.removePrefix("seguimiento ")) { FollowModes(label = false) }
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
            if (!session) Fold(if (guided) "Cómo funciona el ensayo guiado" else "Consejos para ensayar", if (guided) "los pasos y algunos consejos" else "cómo repartir el trabajo") {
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
    }
}


/** Cómo se sigue la partitura al ensayar: parada, con el cursor que avanza o con las notas que se mueven. */
@Composable
private fun FollowModes(label: Boolean = true) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    // La partitura marca cuándo tocar cada nota (las notas van hacia una línea fija o el cursor avanza)
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (label) Text("Seguimiento", fontWeight = FontWeight.Medium)
        for ((m, name) in listOf(0 to "Normal", 1 to "Cursor que avanza", 2 to "Notas que se mueven"))
            FilterChip(selected = com.pianopro.app.ui.UiPrefs.followMode == m, onClick = { com.pianopro.app.ui.UiPrefs.changeFollowMode(m) }, label = { Text(name) })
    }
    if (com.pianopro.app.ui.UiPrefs.followMode > 0) Text(
        (if (com.pianopro.app.ui.UiPrefs.followMode == 2) "Las notas avanzan hacia la línea azul: tócalas justo cuando la crucen. "
            else "El cursor se desliza por la partitura al tempo: toca cada nota cuando la alcance. ") +
            "Se encienden al acercarse; verde si aciertas, rojo si fallas o llegas tarde. «Al ritmo» empieza con un compás de cuenta; " +
            "con «Esperar mis notas» la partitura se para en cada nota hasta que la tocas.",
        style = MaterialTheme.typography.bodySmall, color = Color.Gray)
    }
}

/** Partitura dibujada por la app. */
@Composable
private fun AppScore(score: Score, options: @Composable () -> Unit = { SheetOptions() }, appScore: @Composable () -> Unit) {
    AppScoreHead(score, options)
    appScore()
}

/** La fila de encima de la partitura: «Corregir dedos» y «Opciones», que lleva todo lo demás. */
@Composable
private fun AppScoreHead(score: Score, options: @Composable () -> Unit = { SheetOptions() }) {
    // Las opciones quedan fuera de lo que se desplaza: se ven siempre, también en vertical y en el móvil
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Label("Partitura")
            com.pianopro.app.ui.EditFingersButton(score)
        }
        options()
    }
}
