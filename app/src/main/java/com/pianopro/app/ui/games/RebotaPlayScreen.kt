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
import com.pianopro.core.game.RebotaLevel
import com.pianopro.core.game.RebotaLevels
import com.pianopro.core.game.RebotaMusic
import com.pianopro.core.game.RebotaRun
import com.pianopro.core.game.RebotaScene
import com.pianopro.core.game.ScaleHand

/** «Rebota, Zinna»: los cinco dedos, con la mano quieta. */
object RebotaGame : GameDef("Rebota, Zinna", GameStore.REBOTA,
    "Para que cada dedo vaya por su cuenta. La mano se queda quieta en cinco teclas y cada dedo hace rebotar una pelota que va tirando el muro.", "Zinno se ha quedado encerrado. Tira el muro a pelotazos") {
    override val settings get() = GameStore.scaleHand
    override val rows get() = RebotaLevels.all.chunked(3).map { w ->
        GameRow(w[0].place.title, w.map { GameItem(it.number, it.id, it.speed, it.place.title.replaceFirstChar { c -> c.lowercase() }, it.fresh) })
    }
    override fun stage(number: Int): Stage? = RebotaLevels.level(number)?.let { RebotaStage(it, GameStore.scaleHand) }
    override fun sample() = RebotaScene(RebotaRun(RebotaLevels.all[4], rnd = kotlin.random.Random(3)).apply {
        for (b in beats.take(4)) { update(b.at); keys(b).keys.forEach { keyDown(it, b.at) } }
        update(beats[3].at + 0.4)
    }).draw()
}

private class RebotaStage(private val level: RebotaLevel, private val hand: ScaleHand) : Stage {
    private val place = level.place; private val scale = place.scale
    override val id get() = level.id
    override val speed get() = level.speed
    override val fresh get() = level.fresh
    override val keys = handKeys(if (hand == ScaleHand.DERECHA) scale.right else scale.left, (if (hand == ScaleHand.IZQUIERDA) scale.left else scale.right) + scale.steps.last())
    /** La nota que se mantiene, si la hay. */
    private val holdName = place.hold?.let { scale.noteNames[place.lane(it, hand)] }
    override fun run(calm: Double) = RebotaRun(level, calm, hand)
    override fun score(run: GameRun) = RebotaMusic(run as RebotaRun)
    override fun scene(run: GameRun) = RebotaScene(run as RebotaRun)
    override val review = "Repasar los dedos"
    override fun wonText(run: GameRun) = "Zinno ya puede salir, después de ${(run as RebotaRun).hits} rebotes." + (run.evenness?.let { e ->
        "\nNotas igualadas: $e %. " + if (e >= 85) "¡Qué dedos tan finos!" else "Los dedos 4 y 5 suelen llegar tarde: prepáralos sobre su tecla antes de tocar."
    } ?: "")
    override fun lostText(run: GameRun) = "El muro ha aguantado esta vez, con ${(run as RebotaRun).hits.let { if (it == 1) "1 rebote" else "$it rebotes" }}." +
        (if (holdName != null && run.looseAt > 0) " Recuerda dejar apretado el $holdName." else "") + if (run.missed.isEmpty()) "" else " Se resiste: ${run.missed.take(3).joinToString(", ")}."

    @Composable override fun Lesson(on: LessonKeys, only: Set<String>?, onDone: () -> Unit) {
        val notes = remember(level, hand) { (place.cells[0] + place.cells.first { it !== place.cells[0] && it[0] != place.cells[0].last() }).map { n -> n.map { place.lane(it, hand) }.sorted() } }
        fun name(n: List<Int>) = n.joinToString(" y ") { scale.noteNames[it] }
        val dedos = { f: List<Int> -> scale.noteNames.indices.joinToString("  ") { "${scale.noteNames[it]} ${f[it]}" } }
        PathLesson(on, "Lo nuevo", place.title, notes.joinToString(" – ") { name(it) }, place.tip, fingerText(hand, dedos(scale.fingersRight), dedos(scale.fingersLeft)),
            remember(level, hand) { notes.map { place.keys(it + listOfNotNull(place.hold?.let { f -> place.lane(f, hand) }), hand) } }, keys, 420,
            say = { i -> if (holdName == null) "Toca ${name(notes[i])}" else if (i == 0) "Aprieta el $holdName, no lo sueltes, y toca ${name(notes[0])}" else "Sin soltar el $holdName: ${name(notes[i])}" }, onDone,
            sound = remember(level, hand) { notes.map { n -> n.map { (if (hand == ScaleHand.IZQUIERDA) scale.left else scale.right) + scale.steps[it] } } })
    }

    @Composable override fun ColumnScope.Ready() {
        Text(place.title, fontSize = 20.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Text("Pon un dedo en cada una de las cinco teclas y no muevas la mano. Toca la tecla iluminada justo cuando caiga la pelota.", textAlign = TextAlign.Center)
        if (holdName != null) Text("Aprieta el $holdName antes de empezar y no lo sueltes.", fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        HandChips()
        Text(if (hand == ScaleHand.DOS) "Las dos manos tocan lo mismo, a una octava. En cada tecla, primero el dedo de la izquierda y luego el de la derecha." else "Vale en cualquier octava.", style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
    }
}
