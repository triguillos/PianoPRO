package com.pianopro.app.ui.games

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import com.pianopro.core.game.CorreLevel
import com.pianopro.core.game.CorreLevels
import com.pianopro.core.game.CorreMusic
import com.pianopro.core.game.CorreRun
import com.pianopro.core.game.CorreScene
import com.pianopro.core.game.GameRun
import com.pianopro.core.game.RunPlace
import com.pianopro.core.game.ScaleHand

/** «Corre, Hathor»: notas seguidas para correr e intervalos para saltar. */
object CorreGame : GameDef("Corre, Hathor", GameStore.CORRE,
    "Para correr y saltar por el teclado. Cada tejado es una nota: tócala cuando Hathor llegue. Las notas seguidas son escalones, y los intervalos, saltos.", "Hathor corre por los tejados a por su premio") {
    override val settings get() = GameStore.scaleHand
    override val rows get() = CorreLevels.all.chunked(3).map { w ->
        GameRow(w[0].place.title, w.map { GameItem(it.number, it.id, it.speed, it.place.title.replaceFirstChar { c -> c.lowercase() }, it.fresh) })
    }
    override fun stage(number: Int): Stage? = CorreLevels.level(number)?.let { CorreStage(it, GameStore.scaleHand) }
    override fun sample() = CorreScene(CorreRun(CorreLevels.all[4], rnd = kotlin.random.Random(3)).apply {
        for (p in pads.take(4)) { update(p.at); keyDown(place.right + place.rel[p.note], p.at) }
        update(pads[3].at + 0.15)
    }).draw()
}

private class CorreStage(private val level: CorreLevel, private val hand: ScaleHand) : Stage {
    private val place = level.place
    override val id get() = level.id
    override val speed get() = level.speed
    override val fresh get() = level.fresh
    override val keys = handKeys(if (hand == ScaleHand.DERECHA) place.right else place.left, (if (hand == ScaleHand.IZQUIERDA) place.left else place.right) + place.rel.last())
    override fun run(calm: Double) = CorreRun(level, calm, hand)
    override fun score(run: GameRun) = CorreMusic(run as CorreRun)
    override fun scene(run: GameRun) = CorreScene(run as CorreRun)
    override val review = "Repasar los saltos"
    override fun wonText(run: GameRun) = "Hathor ha llegado a la azotea con ${(run as CorreRun).hits.let { if (it == 1) "1 hueso" else "$it huesos" }}." + (run.evenness?.let { e ->
        "\nNotas igualadas: $e %. " + if (e >= 85) "¡Vas como un reloj!" else "Para que salga más parejo, sigue el bombo y no te adelantes en los saltos."
    } ?: "")
    override fun lostText(run: GameRun) = "Hathor se ha quedado a media carrera, con ${(run as CorreRun).hits.let { if (it == 1) "1 hueso" else "$it huesos" }}." + if (run.missed.isEmpty()) "" else " Se resiste: ${run.missed.take(3).joinToString(", ")}."

    @Composable override fun Lesson(on: LessonKeys, only: Set<String>?, onDone: () -> Unit) {
        // Un trocito para cada idea: los dos primeros de los que saldrán
        val notes = remember(level) { val a = place.cells[0]; a + place.cells.first { it !== a && it[0] != a.last() } }
        fun dedos(right: Boolean) = place.names.indices.joinToString("  ") { "${place.names[it]} ${if (right) place.fingersRight[it] else place.fingersLeft[it]}" }
        PathLesson(on, "Lo nuevo", place.title, notes.joinToString(" – ") { place.names[it] }, place.tip, fingerText(hand, dedos(true), dedos(false)),
            remember(level, hand) { notes.map { place.keys(it, hand) } }, keys, 420,
            say = { i -> if (i == 0) "Empieza por ${place.names[notes[0]]}" else { val n = place.interval(notes[i - 1], notes[i]); (if (n > 2) "Salta una ${RunPlace.INTERVALS[n]}, a " else "Un paso, a ") + place.names[notes[i]] } }, onDone)
    }

    @Composable override fun ColumnScope.Ready() {
        Text(place.title, fontSize = 20.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Text("Toca cada nota justo cuando Hathor llegue a su tejado, al compás de la música. El número es el dedo. Si te equivocas de tecla, aún puedes corregirte.", textAlign = TextAlign.Center)
        HandChips()
        Text(if (hand == ScaleHand.DOS) "Las dos manos tocan lo mismo, a una octava. En cada tejado, primero el dedo de la izquierda y luego el de la derecha." else "Vale en cualquier octava, pero sin cambiar a mitad de carrera.", style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
    }
}
