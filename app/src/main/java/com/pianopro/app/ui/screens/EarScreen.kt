package com.pianopro.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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
import com.pianopro.core.ear.EarTraining
import com.pianopro.core.model.Score
import com.pianopro.core.model.ScoreNote
import com.pianopro.core.model.TempoChange
import com.pianopro.core.progress.EvalRecord
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.random.Random

private val NOTE_ES = arrayOf("Do", "Do#", "Re", "Mi♭", "Mi", "Fa", "Fa#", "Sol", "La♭", "La", "Si♭", "Si")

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
    var round by remember { mutableIntStateOf(0) }          // 0-based
    var correct by remember { mutableIntStateOf(0) }
    var question by remember { mutableStateOf(EarTraining.question(spec, rnd)) }
    var answered by remember { mutableStateOf<Boolean?>(null) }   // null = sin responder
    var finished by remember { mutableStateOf(false) }
    var playing by remember { mutableStateOf(false) }
    var listening by remember { mutableStateOf(false) }     // esperando lo que toque el alumno (ritmo / melodía)
    val taps = remember { mutableStateListOf<Long>() }      // nanos de cada ataque
    val notes = remember { mutableStateListOf<Int>() }
    var lastMsg by remember { mutableStateOf("") }
    val beatNs = 60e9 / spec.tempo

    fun toScore(list: List<EarNote>, offset: Double): List<ScoreNote> = list.map { ScoreNote(it.pitch, it.beat + offset, it.beats, if (it.pitch >= 90) 70 else 80) }

    fun play(q: EarQuestion, then: () -> Unit = {}) {
        val introLen = if (q.intro.isEmpty()) 0.0 else q.intro.maxOf { it.beat + it.beats } + 0.6
        val all = toScore(q.intro, 0.0) + toScore(q.notes, introLen)
        if (all.isEmpty()) { then(); return }
        val s = Score(title = "Oído", notes = all, tempos = listOf(TempoChange(0.0, spec.tempo)))
        val out = if (vm.output == Output.PIANO && vm.midi.canSend.value) Output.PIANO else Output.ALTAVOZ
        playing = true
        vm.player.play(scope, "oido", s, out, 1.0)
        val endBeats = all.maxOf { it.startBeat + it.durationBeats }
        scope.launch {
            delay((endBeats * beatNs / 1e6).toLong() + 150)
            playing = false
            then()
        }
    }

    fun startListening() { taps.clear(); notes.clear(); listening = true }

    fun ask(q: EarQuestion) {
        answered = null; lastMsg = ""
        play(q) { if (spec.kind == EarKind.RITMO || spec.kind == EarKind.MELODIA) startListening() }
    }

    fun grade(ok: Boolean, msg: String) {
        listening = false
        answered = ok
        if (ok) correct++
        lastMsg = msg
    }

    fun next() {
        if (round + 1 >= spec.rounds) {
            finished = true
            val nota = 10.0 * correct / spec.rounds
            val passed = correct >= spec.pass
            vm.store.addRecord(EvalRecord(itemId, piece.id, piece.title, System.currentTimeMillis(), nota, passed, 0.0, 0.0, "—",
                "Oído: $correct de ${spec.rounds} aciertos"))
            return
        }
        round++
        question = EarTraining.question(spec, rnd, question)
        ask(question)
    }

    // Ritmo: se corrige cuando ha tocado tantas notas como el modelo (o 2,5 s después del último golpe)
    fun checkRhythm() {
        val exp = question.onsets
        if (taps.size < exp.size) return
        val played = taps.map { (it - taps.first()) / beatNs }
        val ok = EarTraining.rhythmOk(exp, played.take(exp.size)) && taps.size == exp.size
        grade(ok, if (ok) "¡Bien! Mismo ritmo." else "No era exactamente ese ritmo. Escúchalo otra vez con «Repetir» antes de seguir.")
    }

    fun checkMelody() {
        val exp = question.pitches
        if (notes.size < exp.size) return
        val ok = notes.take(exp.size).zip(exp).all { (a, b) -> a % 12 == b % 12 }
        grade(ok, (if (ok) "¡Bien! " else "No era esa. ") + "Era: " + exp.joinToString(" – ") { NOTE_ES[it % 12] })
    }

    fun tap(pitch: Int?, nanos: Long) {
        if (!listening || answered != null) return
        when (spec.kind) {
            EarKind.RITMO -> { taps += nanos; checkRhythm() }
            EarKind.MELODIA -> if (pitch != null) { notes += pitch; checkMelody() }
            else -> {}
        }
    }

    // Lo que se toca en el piano cuenta como respuesta
    DisposableEffect(Unit) {
        val l: (MidiIn) -> Unit = { ev -> if (ev is MidiIn.NoteOn && ev.velocity > 0 && !playing) tap(ev.pitch, System.nanoTime()) }
        vm.midi.addListener(l)
        onDispose { vm.midi.removeListener(l); vm.player.stop() }
    }
    // Ritmo con menos golpes de los debidos: se corrige tras una pausa
    LaunchedEffect(taps.size, listening) {
        if (spec.kind == EarKind.RITMO && listening && taps.isNotEmpty() && answered == null) {
            delay(2500)
            if (listening && answered == null && taps.size < question.onsets.size)
                grade(false, "Faltan golpes: el ritmo tenía ${question.onsets.size} notas y has tocado ${taps.size}.")
        }
    }
    LaunchedEffect(Unit) { delay(400); ask(question) }

    PScaffold(vm, spec.kind.label) {
        Text(piece.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Navy)
        piece.note?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        com.pianopro.app.ui.ExerciseBrief(vm, piece, itemId)
        if (finished) {
            val passed = correct >= spec.pass
            SectionCard(container = if (passed) Color(0xFFEFF7EF) else Color(0xFFFFF3E0)) {
                Text(if (passed) "¡Superado!" else "Casi", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = if (passed) OkGreen else Color(0xFFB45309))
                Text("$correct aciertos de ${spec.rounds} (hacían falta ${spec.pass}).")
                if (!passed) Text("El oído mejora con unos minutos cada día: vuelve a intentarlo mañana, o ahora si te apetece.", style = MaterialTheme.typography.bodySmall)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { round = 0; correct = 0; finished = false; question = EarTraining.question(spec, rnd); ask(question) }, modifier = Modifier.weight(1f)) { Text("Otra vez") }
                OutlinedButton(onClick = { vm.back() }, modifier = Modifier.weight(1f)) { Text("Volver") }
            }
            return@PScaffold
        }
        Label("Pregunta ${round + 1} de ${spec.rounds} · aciertos: $correct (necesitas ${spec.pass})")
        val howTo = when (spec.kind) {
            EarKind.CALIDAD -> "Escucha el acorde (primero nota a nota, luego junto) y elige qué tipo es."
            EarKind.INTERVALO -> "Suenan dos notas, primero una tras otra y luego juntas. ¿Qué intervalo forman? Cántalo por dentro: la distancia se reconoce mejor cantando."
            EarKind.GRADOS -> "Primero suena la cadencia de Do mayor (Do–Fa–Sol–Do) para situarte; después, un acorde. ¿Qué grado es?"
            EarKind.RITMO -> "Cuatro golpes de entrada y el ritmo. Cuando acabe, repítelo en cualquier tecla del piano o con el botón grande, al mismo tempo."
            EarKind.MELODIA -> "Escucha las notas (la primera es siempre Do) y repítelas en el piano o con los botones."
        }
        Text(howTo, style = MaterialTheme.typography.bodyMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { listening = false; ask(question) }, enabled = !playing) { Text("Repetir") }
            if (playing) Text("Escucha…", color = Color.Gray)
            else if (listening) Text("Tu turno", color = OkGreen, fontWeight = FontWeight.Bold)
        }
        when (spec.kind) {
            EarKind.CALIDAD, EarKind.GRADOS, EarKind.INTERVALO -> FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (o in spec.options) {
                    val isAnswer = answered != null && o == question.answer
                    Button(onClick = {
                        if (answered == null && !playing) grade(o == question.answer,
                            if (o == question.answer) "¡Bien!" else "Era ${EarTraining.label(spec.kind, question.answer)}. Pulsa «Repetir» para volver a oírlo.")
                    }, colors = if (isAnswer) ButtonDefaults.buttonColors(containerColor = OkGreen) else ButtonDefaults.buttonColors()) {
                        Text(EarTraining.label(spec.kind, o))
                    }
                }
            }
            EarKind.RITMO -> Button(onClick = { tap(null, System.nanoTime()) }, enabled = listening && answered == null,
                modifier = Modifier.fillMaxWidth().height(110.dp)) { Text("Toca aquí el ritmo (${taps.size})", fontSize = 20.sp) }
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
            Button(onClick = { next() }, modifier = Modifier.fillMaxWidth()) { Text(if (round + 1 >= spec.rounds) "Ver resultado" else "Siguiente") }
        }
    }
}
