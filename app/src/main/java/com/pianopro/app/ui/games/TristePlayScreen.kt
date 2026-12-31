package com.pianopro.app.ui.games

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import com.pianopro.core.game.GameRun
import com.pianopro.core.game.GameScale
import com.pianopro.core.game.ScaleHand
import com.pianopro.core.game.TristeLevel
import com.pianopro.core.game.TristeLevels
import com.pianopro.core.game.TristeMusic
import com.pianopro.core.game.TristeRun
import com.pianopro.core.game.TristeScene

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
        HandChips()
        if (hand == ScaleHand.DOS) Text("Las dos manos tocan lo mismo, a una octava. En cada bloque, primero el dedo de la izquierda y luego el de la derecha.", style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
        else Text("Vale en cualquier octava.", style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
    }
}

private fun scaleKeys(s: GameScale, hand: ScaleHand) = handKeys(if (hand == ScaleHand.DERECHA) s.right else s.left, (if (hand == ScaleHand.IZQUIERDA) s.left else s.right) + s.steps.last())

/** Enseña la escala: sus notas, los dedos, dónde pasa el pulgar, cómo suena, y a tocarla despacio, subiendo y bajando. */
@Composable
private fun ScaleLesson(on: LessonKeys, level: TristeLevel, hand: ScaleHand, onDone: () -> Unit) {
    val s = level.scale; val n = s.steps.size
    val path = remember(level) { s.steps.indices.toList() + s.steps.indices.reversed().drop(1) }
    fun fingers(right: Boolean): String {
        val f = if (right) s.fingersRight else s.fingersLeft
        return s.positions(if (right) ScaleHand.DERECHA else ScaleHand.IZQUIERDA).joinToString("  |  ") { r -> r.joinToString("-") { "${f[it]}" } }
    }
    PathLesson(on, if (s.five) "Tus cinco notas" else "Tu escala", s.name, s.noteNames.joinToString(" – "), level.tip, fingerText(hand, fingers(true), fingers(false)),
        remember(level, hand) { path.map { s.keys(listOf(it), hand) } }, remember(s, hand) { scaleKeys(s, hand) }, 330,
        say = { if (it < n) "Tócala despacio, subiendo: ${s.noteNames[path[it]]}" else "Y ahora bajando: ${s.noteNames[path[it]]}" }, onDone)
}
