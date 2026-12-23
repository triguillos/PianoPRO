package com.pianopro.app.ui.screens

import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pianopro.app.midi.MidiIn
import com.pianopro.app.ui.Arrangements
import com.pianopro.app.ui.Gold
import com.pianopro.app.ui.Label
import com.pianopro.app.ui.MainViewModel
import com.pianopro.app.ui.Navy
import com.pianopro.app.ui.OkGreen
import com.pianopro.app.ui.PScaffold
import com.pianopro.app.ui.SectionCard
import com.pianopro.core.curriculum.Piece
import com.pianopro.core.fingering.HandFit
import com.pianopro.core.fingering.HandProfile
import com.pianopro.core.fingering.HandSize
import com.pianopro.core.fingering.HandSpan
import com.pianopro.core.fingering.SpanCapture
import com.pianopro.core.model.Hand
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val LEAST = 4   // una quinta: menos no es una mano abierta

/** «novena, cómoda la octava». */
internal fun reachText(h: HandSize): String {
    val max = HandSpan.steps(h.max15); val easy = HandSpan.steps(h.comfort15)
    return HandSpan.name(max) + if (easy == max) " cómoda" else ", cómoda la ${HandSpan.name(easy)}"
}

private fun HandProfile.of(hand: Hand) = if (hand == Hand.RIGHT) right else left
private fun HandProfile.with(hand: Hand, h: HandSize) = if (hand == Hand.RIGHT) copy(right = h) else copy(left = h)
private fun handName(hand: Hand) = if (hand == Hand.RIGHT) "derecha" else "izquierda"

/** Cambia la apertura máxima; la cómoda nunca la pasa. */
private fun HandSize.withMax(steps: Int): HandSize {
    val s = HandSpan.semitones(steps)
    return copy(max15 = s, comfort15 = minOf(comfort15, s))
}
private fun HandSize.withComfort(steps: Int): HandSize {
    val s = HandSpan.semitones(steps)
    return copy(comfort15 = s, max15 = maxOf(max15, s))
}

private enum class Measure(val minSteps: Int) { MAX(LEAST), COMFORT(LEAST), THUMB_INDEX(2) }
private class MeasureStep(val hand: Hand, val what: Measure)
private val STEPS = listOf(Hand.RIGHT, Hand.LEFT).flatMap { h -> Measure.entries.map { MeasureStep(h, it) } }

/** Mi mano: cuánto abarca cada mano, medido en el piano, con una regla o puesto a mano. */
@Composable
fun MyHandsScreen(vm: MainViewModel) {
    val data by vm.store.data.collectAsStateWithLifecycle()
    val connected by vm.midi.connected.collectAsStateWithLifecycle()
    val saved = data.currentUser?.hands
    val hands = saved ?: HandProfile()
    val save = { h: HandProfile -> vm.store.setHands(h.copy(updatedAt = System.currentTimeMillis())) }
    var measuring by remember { mutableStateOf(false) }

    PScaffold(vm, "Mi mano", imeAware = true) {
        Text("Dile a la app cuánto abarca cada mano. La medida se guarda en tu usuario, y la app la usa para avisarte en cada pieza de los acordes que no te caben o te van justos.")
        SectionCard {
            Label("Medir con el piano")
            when {
                connected == null -> Text("Conecta el piano por USB para medir tocando. Mientras tanto puedes usar una regla o ponerlo a mano, más abajo.")
                measuring -> MeasureWizard(vm, hands, onCancel = { measuring = false }) { save(it); measuring = false; vm.toast = "Medida guardada." }
                else -> {
                    Text("Son seis pruebas cortas, tres por mano, siempre con teclas blancas. Abre la mano sin forzar: si duele, es demasiado.")
                    Button(onClick = { measuring = true }, modifier = Modifier.fillMaxWidth()) { Text(if (saved == null) "Empezar" else "Medir otra vez") }
                }
            }
        }
        if (!measuring) {
            if (saved == null) Text("Aún no has medido tus manos: estos son los valores de una mano media.", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
            HandCard("Mano derecha", hands.right) { save(hands.copy(right = it, rightSpanMm = null)) }
            HandCard("Mano izquierda", hands.left) { save(hands.copy(left = it, leftSpanMm = null)) }
            RulerCard(hands, save)
            if (saved != null) TextButton(onClick = { vm.store.setHands(null) }) { Text("Borrar mis medidas") }
        }
    }
}

/** Las pruebas una a una. Cada una se da por buena al mantener las dos teclas y soltarlas. */
@Composable
private fun MeasureWizard(vm: MainViewModel, start: HandProfile, onCancel: () -> Unit, onDone: (HandProfile) -> Unit) {
    var index by remember { mutableIntStateOf(0) }
    var draft by remember { mutableStateOf(start) }
    val step = STEPS[index]
    val capture = remember(index) { SpanCapture(step.what.minSteps) }
    var hint by remember(index) { mutableStateOf(SpanCapture.Hint.PLAY) }
    var got by remember(index) { mutableStateOf<Int?>(null) }
    val scope = rememberCoroutineScope()

    fun next(result: HandProfile) { draft = result; if (index == STEPS.lastIndex) onDone(result) else index++ }
    fun refresh() {
        hint = capture.hint; got = capture.captured
        val n = capture.captured
        if (!capture.done || n == null) return
        val h = draft.of(step.hand)
        val measured = when (step.what) {
            // Primero se mide el máximo: la comodidad anterior se ajusta para no pasarlo
            Measure.MAX -> h.withMax(n)
            Measure.COMFORT -> h.copy(comfort15 = minOf(HandSpan.semitones(n), h.max15))
            Measure.THUMB_INDEX -> h.copy(comfort12 = HandSpan.semitones(n))
        }
        val r = draft.with(step.hand, measured)
        next(if (step.hand == Hand.RIGHT) r.copy(rightSpanMm = null) else r.copy(leftSpanMm = null))
    }

    DisposableEffect(capture) {
        // Los eventos llegan por el hilo del MIDI: se pasan al principal, en orden
        val l: (MidiIn) -> Unit = { ev ->
            scope.launch(Dispatchers.Main) {
                val now = SystemClock.elapsedRealtime()
                when (ev) {
                    is MidiIn.NoteOn -> if (ev.velocity > 0) capture.noteOn(ev.pitch, now) else capture.noteOff(ev.pitch, now)
                    is MidiIn.NoteOff -> capture.noteOff(ev.pitch, now)
                    is MidiIn.Control -> return@launch
                }
                refresh()
            }
        }
        vm.midi.addListener(l)
        onDispose { vm.midi.removeListener(l) }
    }
    LaunchedEffect(capture) { while (!capture.done) { delay(100); capture.tick(SystemClock.elapsedRealtime()); hint = capture.hint; got = capture.captured } }

    Text("Mano ${handName(step.hand)} · prueba ${index + 1} de ${STEPS.size}", color = Gold, fontWeight = FontWeight.Bold)
    Text(when (step.what) {
        Measure.MAX -> "Lo máximo que alcanzas"
        Measure.COMFORT -> "Lo que alcanzas cómodo"
        Measure.THUMB_INDEX -> "Entre el pulgar y el índice"
    }, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Navy)
    Text(when (step.what) {
        Measure.MAX -> "Toca a la vez, con el pulgar y el meñique, las dos teclas blancas más separadas a las que llegues sin rozar otras. Mantenlas un segundo y suelta."
        Measure.COMFORT -> "Ahora la apertura con la que podrías tocar un buen rato sin tensión, también con el pulgar y el meñique. Mantén un segundo y suelta."
        Measure.THUMB_INDEX -> "Con el pulgar y el índice, las dos teclas blancas más separadas que tocas cómodo. Mantén un segundo y suelta."
    })
    val n = got
    Text(when (hint) {
        SpanCapture.Hint.PLAY -> "Esperando tus dos teclas…"
        SpanCapture.Hint.HOLD -> "Mantén…"
        SpanCapture.Hint.RELEASE -> "✓ ${HandSpan.name(n ?: 0).replaceFirstChar { it.uppercase() }}. Suelta las teclas."
        SpanCapture.Hint.BLACK_KEY -> "Usa solo teclas blancas."
        SpanCapture.Hint.TOO_CLOSE -> "Están muy juntas: abre más la mano."
    }, style = MaterialTheme.typography.titleMedium, color = if (hint == SpanCapture.Hint.RELEASE) OkGreen else Color.Unspecified)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (index > 0) OutlinedButton(onClick = { index-- }) { Text("Anterior") }
        OutlinedButton(onClick = { next(draft) }) { Text("Saltar") }
        TextButton(onClick = onCancel) { Text("Cancelar") }
    }
}

@Composable
private fun HandCard(title: String, h: HandSize, onChange: (HandSize) -> Unit) {
    val max = HandSpan.steps(h.max15); val easy = HandSpan.steps(h.comfort15)
    SectionCard {
        Label(title)
        Text("Abarca ${max + 1} teclas blancas: ${HandSpan.name(max)} (${HandSpan.example(max)})", fontWeight = FontWeight.Bold)
        ReachKeyboard(easy, max)
        ReachRow("Máximo", max, LEAST) { onChange(h.withMax(it)) }
        ReachRow("Cómodo", easy, LEAST) { onChange(h.withComfort(it)) }
        val index = h.comfort12
        if (index != null) ReachRow("Pulgar–índice, cómodo", HandSpan.steps(index), 2) { onChange(h.copy(comfort12 = HandSpan.semitones(it))) }
    }
}

@Composable
private fun ReachRow(title: String, steps: Int, min: Int, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("$title: ${HandSpan.name(steps)}", modifier = Modifier.weight(1f))
        OutlinedButton(enabled = steps > min, onClick = { onChange(steps - 1) }) { Text("−") }
        OutlinedButton(enabled = steps < HandSpan.MAX_STEPS, onClick = { onChange(steps + 1) }) { Text("+") }
    }
}

/** Teclado desde Do con lo que la mano abarca cómoda (verde) y forzando (dorado). */
@Composable
private fun ReachKeyboard(easy: Int, max: Int) {
    val keys = HandSpan.MAX_STEPS + 1
    Canvas(Modifier.fillMaxWidth().height(72.dp).semantics { contentDescription = "Cómodo hasta la ${HandSpan.name(easy)}, máximo la ${HandSpan.name(max)}" }) {
        val w = size.width / keys
        for (i in 0 until keys) {
            drawRect(when { i <= easy -> OkGreen.copy(alpha = 0.45f); i <= max -> Gold.copy(alpha = 0.55f); else -> Color.White }, Offset(i * w, 0f), Size(w, size.height))
            drawRect(Color.Gray, Offset(i * w, 0f), Size(w, size.height), style = Stroke(1.dp.toPx()))
        }
        for (i in 0 until keys - 1) if (i % 7 != 2 && i % 7 != 6)
            drawRect(Color(0xFF222222), Offset((i + 1) * w - w * 0.3f, 0f), Size(w * 0.6f, size.height * 0.6f))
    }
    Text("Verde: cómodo. Dorado: llegas, pero justo.", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RulerCard(hands: HandProfile, onSave: (HandProfile) -> Unit) {
    fun show(mm: Int?) = mm?.let { "%.1f".format(java.util.Locale("es", "ES"), it / 10.0) } ?: ""
    var right by rememberSaveable(hands.rightSpanMm) { mutableStateOf(show(hands.rightSpanMm)) }
    var left by rememberSaveable(hands.leftSpanMm) { mutableStateOf(show(hands.leftSpanMm)) }
    // Palmos posibles de un adulto o un niño: fuera de ahí es una errata
    fun mm(s: String): Int? = s.trim().replace(',', '.').toDoubleOrNull()?.let { Math.round(it * 10).toInt() }?.takeIf { it in 110..320 }
    SectionCard {
        Label("Medir con una regla")
        Text("Apoya la mano en la mesa, abierta del todo, y mide de la punta del pulgar a la del meñique. La app calcula lo que abarcas; en el piano sale más exacto.")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(right, { right = it }, label = { Text("Derecha (cm)") }, singleLine = true, isError = right.isNotBlank() && mm(right) == null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next))
            OutlinedTextField(left, { left = it }, label = { Text("Izquierda (cm)") }, singleLine = true, isError = left.isNotBlank() && mm(left) == null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done))
        }
        val r = mm(right); val l = mm(left)
        val valid = (r != null || l != null) && (r != null || right.isBlank()) && (l != null || left.isBlank())
        Button(enabled = valid, modifier = Modifier.fillMaxWidth(), onClick = {
            var h = hands
            if (r != null) h = h.copy(rightSpanMm = r, right = HandSpan.fromSpan(r).copy(comfort12 = h.right.comfort12))
            if (l != null) h = h.copy(leftSpanMm = l, left = HandSpan.fromSpan(l).copy(comfort12 = h.left.comfort12))
            onSave(h)
        }) { Text("Usar estas medidas") }
    }
}

/** En la ficha de una pieza: acordes que no le caben al alumno. Sin medida o sin problemas no sale nada. */
@Composable
fun HandFitCard(vm: MainViewModel, piece: Piece) {
    val data by vm.store.data.collectAsStateWithLifecycle()
    val hands = data.currentUser?.hands ?: return
    val arr = Arrangements.get(piece.id)
    var chords by remember(piece.id) { mutableStateOf<List<HandFit.Chord>>(emptyList()) }
    // Nota que se puede dejar en cada acorde al que no llega: mano, compás y nombre
    var leave by remember(piece.id) { mutableStateOf<List<Triple<Hand, Int, String>>>(emptyList()) }
    LaunchedEffect(piece.id, arr, hands) {
        val r = runCatching { withContext(Dispatchers.Default) {
            val s = vm.loadScore(piece)
            HandFit.check(s, hands) to com.pianopro.core.fingering.HandEase.of(s, hands).droppable.map { d ->
                val n = d.inner.first()
                Triple(n.hand, s.measureOf(n.startBeat + 1e-6), d.inner.sortedBy { it.pitch }.joinToString(" o ") { com.pianopro.core.model.pitchName(it.pitch) })
            }.distinct()
        } }.getOrNull()
        chords = r?.first.orEmpty(); leave = r?.second.orEmpty()
    }
    if (chords.isEmpty()) return
    fun bars(l: List<HandFit.Chord>): String {
        val b = l.map { it.bar }.distinct().sorted()
        return (if (b.size == 1) "compás " else "compases ") + b.take(8).joinToString(", ") + if (b.size > 8) "…" else ""
    }
    SectionCard {
        Label("✋ Para tu mano")
        for (hand in listOf(Hand.RIGHT, Hand.LEFT)) {
            val no = chords.filter { it.hand == hand && it.fit == HandFit.Fit.UNREACHABLE }
            val wide = chords.filter { it.hand == hand && it.fit == HandFit.Fit.WIDE }
            if (no.isNotEmpty()) Text("Mano ${handName(hand)}: no llegas a ${if (no.size == 1) "un acorde" else "${no.size} acordes"} (${bars(no)}). " +
                "Tócalos arpegiados, de grave a agudo y con pedal, o pasa una nota a la otra mano. " +
                leave.filter { it.first == hand }.let { l -> if (l.isEmpty()) "" else "También puedes dejar una nota de dentro, y sigue sonando bien: " +
                    l.take(6).joinToString("; ") { "compás ${it.second}, ${it.third}" } + (if (l.size > 6) "… " else ". ") } +
                "Es el límite de tu mano, no un fallo: la evaluación lo da por bueno.")
            if (wide.isNotEmpty()) Text("Mano ${handName(hand)}: ${if (wide.size == 1) "un acorde te va justo" else "${wide.size} acordes te van justos"} (${bars(wide)}). " +
                "Suelta la mano en cuanto suenen; no la dejes abierta.", style = MaterialTheme.typography.bodySmall)
        }
    }
}
