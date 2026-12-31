package com.pianopro.app.ui.games

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pianopro.app.ui.KeyRange
import com.pianopro.app.ui.Navy
import com.pianopro.app.ui.OkGreen
import com.pianopro.core.game.GameNote
import com.pianopro.core.game.GameRun
import com.pianopro.core.game.GameScale
import com.pianopro.core.game.ScaleHand
import com.pianopro.core.game.TristeLevel
import com.pianopro.core.game.TristeLevels
import com.pianopro.core.game.TristeMusic
import com.pianopro.core.game.TristeRun
import com.pianopro.core.game.TristeScene
import kotlinx.coroutines.delay

/** «Triste»: las escalas. */
object TristeGame : GameDef("Triste", GameStore.TRISTE,
    "Para las escalas. Caen trozos de escala: tócalos en orden y con sus dedos para completar la fila. Cada fila le quita un nubarrón a Zinno.", "Zinno está triste. Anímalo con escalas") {
    override val settings get() = GameStore.scaleHand
    override val rows get() = TristeLevels.all.chunked(3).map { w ->
        val name = if (w[0].scale.five) "Cinco notas de ${w[0].scale.name}" else w[0].scale.name
        GameRow(name, w.map { GameItem(it.number, it.id, it.speed, if (it.scale.five) name else "la escala de $name", it.fresh) })
    }
    override fun stage(number: Int): Stage? = TristeLevels.level(number)?.let { TristeStage(it, GameStore.scaleHand) }
    override fun sample() = TristeScene(TristeRun(TristeLevels.all[4], rnd = kotlin.random.Random(3)).apply {
        for (p in pieces.take(3)) { update(p.from + 0.8); p.cols.take(if (p.index == 2) 2 else 4).forEach { keyDown(level.scale.right + level.scale.steps[it], p.from + 0.9) } }
        update(pieces[2].from + 1.6)
    }).draw()
}

private class TristeStage(private val level: TristeLevel, private val hand: ScaleHand) : Stage {
    private val scale = level.scale
    override val id get() = level.id
    override val speed get() = level.speed
    override val fresh get() = level.fresh
    override val keys = scaleKeys(scale, hand)
    override fun run(calm: Double) = TristeRun(level, calm, hand)
    override fun score(run: GameRun) = TristeMusic(run as TristeRun)
    override fun scene(run: GameRun) = TristeScene(run as TristeRun)
    override val review = "Repasar la escala"
    override fun wonText(run: GameRun) = "Zinno ha dejado de estar triste." + ((run as TristeRun).evenness?.let { e ->
        "\nNotas igualadas: $e %. " + if (e >= 85) "¡Suena parejo!" else "Para que suene más parejo, cuenta por dentro y no corras al pasar el pulgar."
    } ?: "")
    override fun lostText(run: GameRun) = "Ha vuelto a llover sobre Zinno. Has completado ${(run as TristeRun).cleared.let { if (it == 1) "1 fila" else "$it filas" }}, y se resiste ${run.missed.joinToString(" y ")}."

    @Composable override fun Lesson(on: LessonKeys, only: Set<String>?, onDone: () -> Unit) = ScaleLesson(on, level, hand, onDone)

    @Composable override fun ColumnScope.Ready() {
        Text(if (scale.five) "Cinco notas de ${scale.name}" else "Escala de ${scale.name}", fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Text("Toca cada trozo nota a nota, en el sentido de la flecha, antes de que llegue abajo. Los números son los dedos. Si terminas uno, puedes seguir con el de al lado sin esperar.", textAlign = TextAlign.Center)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (h in ScaleHand.entries) FilterChip(selected = hand == h, onClick = { GameStore.scaleHand = h }, label = { Text(h.label) })
        }
        if (hand == ScaleHand.DOS) Text("Las dos manos tocan lo mismo, a una octava. En cada bloque, primero el dedo de la izquierda y luego el de la derecha.", style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
        else Text("Vale en cualquier octava.", style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
    }
}

private fun scaleKeys(s: GameScale, hand: ScaleHand): KeyRange {
    var lo = (if (hand == ScaleHand.DERECHA) s.right else s.left) - 1; var hi = (if (hand == ScaleHand.IZQUIERDA) s.left else s.right) + s.steps.last() + 1
    while (hi - lo < 19) { lo--; hi++ }
    // Los extremos, en tecla blanca que no deje media negra fuera
    while (lo % 12 != 0 && lo % 12 != 5) lo--
    while (hi % 12 != 4 && hi % 12 != 11) hi++
    return KeyRange(lo, hi)
}

/** Enseña la escala: sus notas, los dedos, dónde pasa el pulgar, cómo suena, y a tocarla despacio, subiendo y bajando. */
@Composable
private fun ScaleLesson(on: LessonKeys, level: TristeLevel, hand: ScaleHand, onDone: () -> Unit) {
    val s = level.scale; val n = s.steps.size
    /** Subida y bajada, nota a nota. */
    val path = remember(level) { s.steps.indices.toList() + s.steps.indices.reversed().drop(1) }
    var at by remember(level, hand) { mutableIntStateOf(0) }
    var before by remember { mutableStateOf(on.pressed) }
    fun listen() = path.forEachIndexed { i, c -> on.vm.synth.game(GameNote.Part.MELODIA, (if (hand == ScaleHand.IZQUIERDA) s.left else s.right) + s.steps[c], 0.8f, System.nanoTime() + i * 330_000_000L, 310_000_000) }
    LaunchedEffect(level) { delay(500); listen() }
    LaunchedEffect(on.pressed) {
        val fresh = on.pressed - before; before = on.pressed
        val c = path.getOrNull(at) ?: return@LaunchedEffect
        // Vale en cualquier octava; a dos manos, con las dos teclas apretadas a la vez
        val pc = (s.tonic + s.steps[c]) % 12
        if (fresh.any { it % 12 == pc } && on.pressed.count { it % 12 == pc } >= (if (hand == ScaleHand.DOS) 2 else 1)) at++
    }
    LaunchedEffect(at) { if (at >= path.size) { delay(900); onDone() } }
    Column(on.modifier.fillMaxWidth().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(if (s.five) "Tus cinco notas" else "Tu escala", color = Color(0xFF5A6270))
        Text(s.name, fontSize = 40.sp, fontWeight = FontWeight.Bold, color = Navy, textAlign = TextAlign.Center)
        Text(s.noteNames.joinToString(" – "), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Text(level.tip, Modifier.widthIn(max = 640.dp), textAlign = TextAlign.Center)
        fun fingers(right: Boolean): String {
            val f = if (right) s.fingersRight else s.fingersLeft
            return s.positions(if (right) ScaleHand.DERECHA else ScaleHand.IZQUIERDA).joinToString("  |  ") { r -> r.joinToString("-") { "${f[it]}" } }
        }
        Text(when (hand) { ScaleHand.DERECHA -> "Dedos de la derecha: ${fingers(true)}"; ScaleHand.IZQUIERDA -> "Dedos de la izquierda: ${fingers(false)}"; ScaleHand.DOS -> "Derecha: ${fingers(true)}\nIzquierda: ${fingers(false)}" }, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Text(if (at >= path.size) "¡Ya la tienes!" else if (at < n) "Tócala despacio, subiendo: ${s.noteNames[path[at]]}" else "Y ahora bajando: ${s.noteNames[path[at]]}", fontWeight = FontWeight.Bold, color = if (at > 0) OkGreen else Navy, style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { listen() }) { Text("Escuchar") }
            TextButton(onClick = onDone) { Text("Ya me la sé") }
        }
    }
    GameKeyboard(path.getOrNull(at)?.let { s.keys(listOf(it), hand) }.orEmpty(), on.pressed, (LocalConfiguration.current.screenHeightDp * 0.27f).coerceIn(90f, 210f).dp, keys = remember(s, hand) { scaleKeys(s, hand) }, onKey = on.onKey)
}
