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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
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
import com.pianopro.core.model.HandSelection
import com.pianopro.core.model.Score
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/** Carga la partitura de una pieza mostrando progreso o error. [playability]: decir si se puede tocar con un piano. [keep]: al cambiar de arreglo se sigue viendo la de antes hasta tener la nueva. */
@Composable
internal fun WithScore(vm: MainViewModel, piece: Piece, arranger: Boolean = true, keep: Boolean = false, playability: Boolean = true, content: @Composable (Score) -> Unit) {
    val arrangement = com.pianopro.app.ui.Arrangements.get(piece.id)
    var score by remember(piece.id, if (keep) null else arrangement) { mutableStateOf<Score?>(null) }
    var error by remember(piece.id) { mutableStateOf<String?>(null) }
    var attempt by remember(piece.id) { mutableIntStateOf(0) }
    if (arranger) com.pianopro.app.ui.ArrangerSelector(piece, vm = vm)
    if (playability) com.pianopro.app.ui.PlayabilityCard(vm, piece)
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
            // Se resalta el siguiente paso: ensayar hasta tenerla, evaluar, y pasar a la siguiente cuando está superada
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
                val send = sendState(piece.id)
                val evaluate = { vm.go(Screen.EvaluateS(piece.id, itemId)) }
                val rehearse = { vm.go(Screen.PracticeS(piece.id, itemId)) }
                // Siempre los mismos botones y en el mismo sitio: solo cambia el azul, que pasa de Ensayar a Evaluar cuando está ensayada.
                // Sin piano, los dos salen apagados
                val now = if (testing || ready || review || passed) "Evaluar" else "Ensayar"
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MainButton("Ensayar", now, pianoOn, Modifier.weight(1f), rehearse)
                    MainButton("Tutor", now, true, Modifier.weight(1f)) { vm.go(Screen.TutorS(piece.id, itemId)) }
                    MainButton("Evaluar", now, pianoOn, Modifier.weight(1f), evaluate)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(onClick = {
                        if (playing) vm.stop() else {
                            val s = if (target < score.baseTempo) score.copy(tempos = score.tempos.map { it.copy(bpm = it.bpm * target / score.baseTempo) }) else score
                            vm.play(piece, s)
                        }
                    }, contentPadding = pad, modifier = Modifier.weight(1f).height(48.dp)) { FitText(if (playing) "■ Parar" else "▶ Escuchar") }
                    OutlinedButton(onClick = { teacher = true }, contentPadding = pad, modifier = Modifier.weight(1f).height(48.dp)) { FitText("Consejos") }
                    // Sale siempre, para que las dos filas vayan alineadas; si no se puede mandar, dice por qué
                    MoreButton(Modifier.weight(1f), pad, listOf(when (send) {
                        SendState.READY -> More("Mandar a un alumno", "como deberes, entera o con un arreglo") { sending = true }
                        SendState.NO_STUDENTS -> More("Mandar a un alumno", "aún no tienes alumnos", null)
                        SendState.ONLY_HERE -> More("Mandar a un alumno", "esta no se puede mandar: solo existe en esta tablet", null)
                    }))
                }
                when {
                    testing && !pianoOn -> "Para hacer la prueba de nivel, conecta el piano por USB."
                    testing -> if (tried) "Prueba de nivel: ya la has evaluado. Sigue con la prueba." else "Prueba de nivel: evalúala cuando quieras."
                    !pianoOn -> "Para ensayarla y evaluarla, conecta el piano por USB. Sin él, el Tutor te la enseña y puedes preparar las notas y los ritmos."
                    today == Retention.Today.ROUGH -> "Ya la has tocado hoy. Ha costado un poco más, y es normal. Puedes repetirla, ensayar un trozo o seguir con lo siguiente."
                    passed && today == Retention.Today.HELD -> "Ya la has tocado hoy, y ha salido. Puedes repetirla o pasar a lo siguiente."
                    passed -> "Ya la tienes superada. Puedes seguir puliéndola o pasar a lo siguiente."
                    review -> "Ya es tuya. Pulsa «Evaluar» y tócala de principio a fin para que no se te olvide: con eso ya cuenta, y vale la mejor del día."
                    ready -> "Ya puedes evaluarla."
                    else -> "Ensáyala paso a paso y, cuando la tengas, evalúala. Si prefieres que te la enseñe, abre el Tutor."
                }.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Color(0xFF5A6270)) }
                if (!pianoOn && !testing) OutlinedButton(onClick = { vm.go(Screen.AwayPieceS(piece.id)) }, modifier = Modifier.fillMaxWidth().height(48.dp)) { Text("Prepararla sin piano: notas y ritmos") }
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

/** El texto de un botón de la ficha, en una línea: si no cabe (móvil estrecho con la letra grande), encoge lo justo en vez de cortarse. */
@Composable
private fun FitText(text: String, size: androidx.compose.ui.unit.TextUnit = 14.sp, weight: FontWeight = FontWeight.Medium) =
    androidx.compose.foundation.text.BasicText(text, maxLines = 1, softWrap = false,
        style = androidx.compose.material3.LocalTextStyle.current.copy(color = androidx.compose.material3.LocalContentColor.current, fontWeight = weight),
        autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = size, stepSize = 0.5.sp))

/** Ensayar, Tutor o Evaluar: los tres del mismo tamaño, y en azul el que toca ahora ([now]). El Tutor es siempre amarillo y con su dibujo. */
@Composable
private fun MainButton(title: String, now: String, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val pad = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp)
    val label: @Composable () -> Unit = { FitText(if (title == "Tutor") "👩‍🏫  Tutor" else title, 17.sp, FontWeight.Bold) }
    if (title == "Tutor") Button(onClick = onClick, enabled = enabled, contentPadding = pad, modifier = modifier.height(56.dp),
        colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Navy)) { label() }
    else if (title == now && enabled) Button(onClick = onClick, enabled = enabled, contentPadding = pad, modifier = modifier.height(56.dp)) { label() }
    else OutlinedButton(onClick = onClick, enabled = enabled, contentPadding = pad, modifier = modifier.height(56.dp)) { label() }
}

/** Una entrada del menú «Más» de la ficha. Sin [go], sale en pálido y no se puede pulsar. */
private class More(val title: String, val detail: String, val go: (() -> Unit)?)

/** «Más»: lo que se usa de vez en cuando con una obra, para que a la vista queden solo los botones de siempre. */
@Composable
private fun MoreButton(modifier: Modifier, pad: androidx.compose.foundation.layout.PaddingValues, entries: List<More>) {
    var open by remember { mutableStateOf(false) }
    androidx.compose.foundation.layout.Box(modifier) {
        OutlinedButton(onClick = { open = true }, contentPadding = pad, modifier = Modifier.fillMaxWidth().height(48.dp)) { FitText("Más ▾") }
        androidx.compose.material3.DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            for (e in entries) androidx.compose.material3.DropdownMenuItem(onClick = { open = false; e.go?.invoke() }, enabled = e.go != null, text = {
                Column(Modifier.padding(vertical = 6.dp)) {
                    Text(e.title, style = MaterialTheme.typography.titleSmall)
                    Text(e.detail, style = MaterialTheme.typography.bodySmall, color = if (e.go != null) Color(0xFF5A6270) else Color.Unspecified)
                }
            })
        }
    }
}

/** Lo que se puede hacer con una pieza cuando no hay piano conectado. */
@Composable
internal fun NoPianoButtons(vm: MainViewModel, pieceId: String, itemId: String) {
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
internal fun MetronomeSound(vm: MainViewModel, key: String, defaultBpm: Double, beatsPerBar: Int) {
    LaunchedEffect(key, defaultBpm) { vm.initMetronome(key, defaultBpm) }
    DisposableEffect(vm.metronomeOn, vm.metroBpm, beatsPerBar) {
        if (vm.metronomeOn) vm.startMetronome(beatsPerBar) else vm.stopMetronome()
        onDispose { vm.stopMetronome() }
    }
}

/** Los mandos del metrónomo, sin el sonido (ver [MetronomeSound]). */
@Composable
internal fun MetronomeControls(vm: MainViewModel) {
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

/** Partitura dibujada por la app. */
@Composable
internal fun AppScore(score: Score, options: @Composable () -> Unit = { SheetOptions() }, appScore: @Composable () -> Unit) {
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
