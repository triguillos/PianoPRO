package com.pianopro.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pianopro.app.audio.Output
import com.pianopro.app.midi.MidiIn
import com.pianopro.app.ui.Label
import com.pianopro.app.ui.MainViewModel
import com.pianopro.app.ui.Navy
import com.pianopro.app.ui.OkGreen
import com.pianopro.app.ui.PScaffold
import com.pianopro.app.ui.SectionCard
import com.pianopro.core.curriculum.Piece
import com.pianopro.core.curriculum.PieceSource
import com.pianopro.core.ear.EarKind
import com.pianopro.core.ear.EarNote
import com.pianopro.core.ear.EarQuestion
import com.pianopro.core.ear.EarSession
import com.pianopro.core.ear.EarTraining
import com.pianopro.core.model.Score
import com.pianopro.core.model.ScoreNote
import com.pianopro.core.model.TempoChange
import com.pianopro.core.progress.EvalRecord
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.random.Random

private val NOTE_ES = arrayOf("Do", "Do#", "Re", "Mi♭", "Mi", "Fa", "Fa#", "Sol", "La♭", "La", "Si♭", "Si")

/** Guarda un estado como texto para que sobreviva al giro de la tablet. */
private inline fun <reified T : Any> jsonSaver() = androidx.compose.runtime.saveable.Saver<T, String>(
    save = { kotlinx.serialization.json.Json.encodeToString(it) }, restore = { kotlinx.serialization.json.Json.decodeFromString<T>(it) })

/**
 * Ejercicio de oído y ritmo de «Piano moderno»: la app hace sonar algo y el alumno responde
 * (con botones, o tocando en el piano en los de ritmo y melodía). Se supera con [EarSpec.pass] aciertos.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EarScreen(vm: MainViewModel, piece: Piece, itemId: String) {
    val spec = (piece.source as PieceSource.Oido).spec
    val scope = rememberCoroutineScope()
    val rnd = remember { Random(System.nanoTime()) }
    // Al girar la tablet la pantalla se crea de nuevo: la tanda sigue por donde iba
    var session by rememberSaveable(stateSaver = jsonSaver<EarSession>()) { mutableStateOf(EarSession(spec)) }
    val round = session.round; val correct = session.correct; val answered = session.answered; val finished = session.finished
    var saved by rememberSaveable { mutableStateOf<Double?>(null) }   // nota ya guardada en esta tanda
    var question by rememberSaveable(stateSaver = jsonSaver<EarQuestion>()) { mutableStateOf(EarTraining.question(spec, rnd)) }
    var playing by remember { mutableStateOf(false) }
    val playId = remember { mutableIntStateOf(0) }         // cuál es la última que se ha puesto a sonar
    var listening by remember { mutableStateOf(false) }     // esperando lo que toque el alumno (ritmo / melodía)
    val taps = remember { mutableStateListOf<Long>() }      // nanos de cada ataque
    val keys = remember { mutableStateListOf<Int>() }       // tecla de cada ataque (-1 = el botón)
    val holds = remember { mutableStateListOf<Long>() }     // nanos que se ha mantenido cada uno (0 = sigue pulsado)
    val notes = remember { mutableStateListOf<Int>() }
    var lastMsg by rememberSaveable { mutableStateOf("") }
    val beatNs = 60e9 / spec.tempo

    fun toScore(list: List<EarNote>, offset: Double): List<ScoreNote> = list.map { ScoreNote(it.pitch, it.beat + offset, it.beats, if (it.pitch >= 90) 70 else 80) }

    fun play(q: EarQuestion, then: () -> Unit = {}) {
        val introLen = if (q.intro.isEmpty()) 0.0 else q.intro.maxOf { it.beat + it.beats } + 0.6
        val all = toScore(q.intro, 0.0) + toScore(q.notes, introLen)
        if (all.isEmpty()) { then(); return }
        val s = Score(title = "Oído", notes = all, tempos = listOf(TempoChange(0.0, spec.tempo)))
        val out = if (vm.output == Output.PIANO && vm.midi.canSend.value) Output.PIANO else Output.ALTAVOZ
        playing = true
        val id = ++playId.intValue
        vm.player.play(scope, "oido", s, out, 1.0)
        val endBeats = all.maxOf { it.startBeat + it.durationBeats }
        scope.launch {
            delay((endBeats * beatNs / 1e6).toLong() + 150)
            if (id != playId.intValue) return@launch   // ya suena otra
            playing = false
            then()
        }
    }

    fun startListening() { taps.clear(); keys.clear(); holds.clear(); notes.clear(); listening = true }

    fun ask(q: EarQuestion) {
        lastMsg = ""
        play(q) { if (spec.kind == EarKind.RITMO || spec.kind == EarKind.MELODIA) startListening() }
    }

    /** Se guarda en cuanto está superado: salir antes de la última pregunta no lo pierde. */
    fun save() {
        if (!session.shouldSave(saved)) return
        saved = session.nota
        val asked = session.round + 1
        vm.addRecord(EvalRecord(itemId, piece.id, piece.title, System.currentTimeMillis(), session.nota, session.passed, 0.0, 0.0, "—",
            listOf("Oído: ${session.correct} de $asked aciertos", EarTraining.confusions(spec.kind, session.misses)).filter { it.isNotEmpty() }.joinToString(" · ")))
    }

    fun grade(ok: Boolean, msg: String, miss: Pair<String, String>? = null) {
        listening = false
        if (session.answered != null) return
        session = session.answer(ok, miss)
        lastMsg = msg
        save()
    }

    fun next() {
        if (session.answered == null || session.finished) return
        session = session.next()
        if (session.finished) { save(); return }
        question = EarTraining.question(spec, rnd, question)
        ask(question)
    }

    // Ritmo: se corrige cuando ha tocado tantas notas como el modelo y ha soltado la última (o ya la ha mantenido de más)
    fun checkRhythm(now: Long, force: Boolean = false) {
        if (taps.size < question.onsets.size || (!force && holds.any { it == 0L })) return
        val r = EarTraining.checkRhythm(question, taps.map { (it - taps.first()) / beatNs },
            holds.mapIndexed { i, h -> (if (h == 0L) now - taps[i] else h) / beatNs })
        grade(r.ok, EarTraining.explain(question, r))
    }

    fun checkMelody() {
        val exp = question.pitches
        if (notes.size < exp.size) return
        val ok = notes.take(exp.size).zip(exp).all { (a, b) -> a % 12 == b % 12 }
        grade(ok, (if (ok) "¡Bien! " else "No era esa. ") + "Era: " + exp.joinToString(" – ") { NOTE_ES[it % 12] })
    }

    fun tap(pitch: Int?, nanos: Long) {
        if (!listening || session.answered != null) return
        when (spec.kind) {
            EarKind.RITMO -> {
                val key = pitch ?: -1
                keys.indices.lastOrNull { keys[it] == key && holds[it] == 0L }?.let { holds[it] = maxOf(1L, nanos - taps[it]) }
                taps += nanos; keys += key; holds += 0L
            }
            EarKind.MELODIA -> if (pitch != null) { notes += pitch; checkMelody() }
            else -> {}
        }
    }

    fun release(pitch: Int?, nanos: Long) {
        if (!listening || session.answered != null || spec.kind != EarKind.RITMO) return
        val i = keys.indices.lastOrNull { keys[it] == (pitch ?: -1) && holds[it] == 0L } ?: return
        holds[i] = maxOf(1L, nanos - taps[i])
        checkRhythm(nanos)
    }

    // Lo que se toca en el piano cuenta como respuesta
    DisposableEffect(Unit) {
        val l: (MidiIn) -> Unit = { ev ->
            if (ev is MidiIn.NoteOn && ev.velocity > 0) { if (!playing) tap(ev.pitch, System.nanoTime()) }
            else if (ev is MidiIn.NoteOn) release(ev.pitch, System.nanoTime())
            else if (ev is MidiIn.NoteOff) release(ev.pitch, System.nanoTime())
        }
        vm.midi.addListener(l)
        onDispose { vm.midi.removeListener(l); vm.player.stop() }
    }
    // Ritmo con menos golpes de los debidos: se corrige tras una pausa
    LaunchedEffect(taps.size, listening) {
        if (spec.kind == EarKind.RITMO && listening && taps.isNotEmpty() && answered == null) {
            if (taps.size >= question.onsets.size) {
                // La última sigue pulsada: no hace falta esperar más allá de lo que puede durar (con el margen de quien va lento)
                delay((EarTraining.maxHold(question.lengths.last()) * 1.2 * beatNs / 1e6).toLong())
                if (listening && session.answered == null) checkRhythm(System.nanoTime(), force = true)
                return@LaunchedEffect
            }
            delay(maxOf(2500L, (EarTraining.nextTapWait(question, taps.size) * beatNs / 1e6).toLong()))
            if (listening && session.answered == null)
                grade(false, "Faltan golpes: el ritmo tenía ${question.onsets.size} notas y has tocado ${taps.size}.")
        }
    }
    // Si ya está contestada (se ha girado la tablet), no se vuelve a preguntar
    LaunchedEffect(Unit) { delay(400); if (session.answered == null && !session.finished) ask(question) }
    // Al acertar se sigue sola; al fallar, espera a que se lea la corrección. En ritmo y melodía, un poco más: se están soltando las teclas
    LaunchedEffect(session) {
        if (session.answered == true && !session.finished && !session.offer) {
            delay(if (spec.kind == EarKind.RITMO || spec.kind == EarKind.MELODIA) 1600 else 1000)
            next()
        }
    }

    // Tras un fallo, «Siguiente» va fijo abajo: siempre a la vista
    PScaffold(vm, spec.kind.label, bottomBar = {
        if (answered == false && !finished) androidx.compose.material3.Surface(shadowElevation = 8.dp) {
            Button(onClick = { next() }, modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp).height(52.dp)) { Text(if (session.last) "Ver resultado" else "Siguiente") }
        }
    }) {
        Text(piece.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Navy)
        piece.note?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        com.pianopro.app.ui.ExerciseBrief(vm, piece, itemId)
        if (finished) {
            val passed = session.passed
            SectionCard(container = if (passed) Color(0xFFEFF7EF) else Color(0xFFFFF3E0)) {
                Text(if (passed) "¡Superado!" else "Casi", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = if (passed) OkGreen else Color(0xFFB45309))
                Text("$correct aciertos de ${spec.rounds} (hacían falta ${spec.pass}).")
                if (!passed) Text("El oído mejora con unos minutos cada día: vuelve a intentarlo mañana, o ahora si te apetece.", style = MaterialTheme.typography.bodySmall)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { session = EarSession(spec); saved = null; question = EarTraining.question(spec, rnd); ask(question) }, modifier = Modifier.weight(1f)) { Text("Otra vez") }
                OutlinedButton(onClick = { vm.back() }, modifier = Modifier.weight(1f)) { Text("Volver") }
            }
            com.pianopro.app.ui.NextStepButton(vm, piece.id, itemId)
            com.pianopro.app.ui.PostponeButton(vm, itemId, piece.id)
            return@PScaffold
        }
        if (session.offer) {
            SectionCard(container = Color(0xFFEFF7EF)) {
                Text("¡Superado!", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = OkGreen)
                Text("Ya tienes los ${spec.pass} aciertos que hacían falta y queda guardado.")
                val left = spec.rounds - round - 1
                Text(if (left == 1) "Si quieres, haz la pregunta que queda para subir la nota." else "Si quieres, haz las $left preguntas que quedan para subir la nota.", style = MaterialTheme.typography.bodySmall)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { next() }, modifier = Modifier.weight(1f)) { Text("Seguir hasta la ${spec.rounds}") }
                OutlinedButton(onClick = { vm.back() }, modifier = Modifier.weight(1f)) { Text("Volver") }
            }
            com.pianopro.app.ui.NextStepButton(vm, piece.id, itemId)
            return@PScaffold
        }
        Label("Pregunta ${round + 1} de ${spec.rounds} · aciertos: $correct " + if (session.passed) "(superado y guardado)" else "(necesitas ${spec.pass})")
        val howTo = when (spec.kind) {
            EarKind.CALIDAD -> "Escucha el acorde (primero nota a nota, luego junto) y elige qué tipo es."
            EarKind.INTERVALO -> "Suenan dos notas, primero una tras otra y luego juntas. ¿Qué intervalo forman? Cántalo por dentro: la distancia se reconoce mejor cantando."
            EarKind.GRADOS -> "Primero suena la cadencia de Do mayor (Do–Fa–Sol–Do) para situarte; después, un acorde. ¿Qué grado es?"
            EarKind.RITMO -> "Cuatro golpes de entrada y el ritmo. Cuando acabe, repítelo en cualquier tecla del piano o con el botón grande, al mismo tempo. Mantén cada nota lo que dura, también la última."
            EarKind.MELODIA -> "Escucha las notas (la primera es siempre Do) y repítelas en el piano o con los botones."
        }
        Text(howTo, style = MaterialTheme.typography.bodyMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { if (answered == null) { listening = false; ask(question) } else play(question) }, enabled = !playing && answered != true) { Text("Repetir") }
            if (playing) Text("Escucha…", color = Color.Gray)
            else if (listening) Text("Tu turno", color = OkGreen, fontWeight = FontWeight.Bold)
        }
        when (spec.kind) {
            EarKind.CALIDAD, EarKind.GRADOS, EarKind.INTERVALO -> FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (o in spec.options) {
                    val isAnswer = answered != null && o == question.answer
                    Button(onClick = {
                        if (answered == null && !playing) {
                            grade(o == question.answer,
                                if (o == question.answer) "¡Bien!" else "Era ${EarTraining.label(spec.kind, question.answer)}. Pulsa «Repetir» para volver a oírlo.", question.answer to o)
                        }
                    }, enabled = !playing && answered == null,   // apagados mientras suena y una vez contestada; la buena, en verde
                        colors = if (isAnswer) ButtonDefaults.buttonColors(disabledContainerColor = OkGreen, disabledContentColor = Color.White) else ButtonDefaults.buttonColors()) {
                        Text(EarTraining.label(spec.kind, o))
                    }
                }
            }
            EarKind.RITMO -> HoldPad("Toca aquí el ritmo (${taps.size})", listening && answered == null,
                { tap(null, System.nanoTime()) }, { release(null, System.nanoTime()) })
            EarKind.MELODIA -> {
                val pool = spec.options.map { com.pianopro.core.notation.SimpleNotation.pitchOf(it) }.sorted()
                Text("Tus notas: " + notes.joinToString(" – ") { NOTE_ES[it % 12] }.ifEmpty { "…" })
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (p in pool) OutlinedButton(onClick = { tap(p, System.nanoTime()) }, enabled = listening && answered == null) { Text(NOTE_ES[p % 12]) }
                }
            }
        }
        if (answered != null) {
            SectionCard(container = if (answered == true) Color(0xFFEFF7EF) else Color(0xFFFFEBEE)) {
                Text(lastMsg, fontWeight = FontWeight.Bold, color = if (answered == true) OkGreen else Color(0xFFC62828))
            }
        }
        com.pianopro.app.ui.PostponeButton(vm, itemId, piece.id)
    }
}

/** Botón grande que distingue pulsar de soltar: lo que se mantiene es lo que dura la nota. */
@Composable
private fun HoldPad(label: String, enabled: Boolean, onDown: () -> Unit, onUp: () -> Unit) {
    val down by rememberUpdatedState(onDown)
    val up by rememberUpdatedState(onUp)
    var held by remember { mutableStateOf(false) }
    val color = if (!enabled) Color(0xFFD9DCE1) else if (held) OkGreen else Navy
    Box(Modifier.fillMaxWidth().height(110.dp).clip(RoundedCornerShape(20.dp)).background(color).pointerInput(enabled) {
        if (enabled) awaitEachGesture {
            val first = awaitFirstDown(requireUnconsumed = false)
            first.consume(); held = true; down()
            try {
                // Mover el dedo sin levantarlo no suelta la nota
                do { val e = awaitPointerEvent(); e.changes.forEach { it.consume() } } while (e.changes.any { it.id == first.id && it.pressed })
            } finally { held = false; up() }
        }
    }, contentAlignment = Alignment.Center) { Text(label, fontSize = 20.sp, color = if (enabled) Color.White else Color.Gray) }
}
