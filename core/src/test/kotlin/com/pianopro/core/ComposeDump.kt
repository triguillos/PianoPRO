package com.pianopro.core

import com.pianopro.core.compose.ComposeRequest
import com.pianopro.core.compose.Composer
import com.pianopro.core.compose.Styles
import com.pianopro.core.model.Hand
import com.pianopro.core.model.Score
import com.pianopro.core.model.pitchName
import kotlin.test.Test

/** COMPOSE_SHOW=<estilo> imprime la obra compás a compás (acordes, derecha e izquierda). */
class ComposeDump {
    @Test fun showClassical() {
        val f = System.getenv("CLASSIC_SHOW") ?: return
        val c = com.pianopro.core.compose.ClassicalComposer.compose(com.pianopro.core.compose.ClassicalRequest(form = com.pianopro.core.compose.ClassicalForm.valueOf(f), seed = (System.getenv("SEED") ?: "1").toLong()))
        println(c.summary); c.details.forEach { println("  $it") }
        dump(c.score)
    }
    @Test fun show() {
        val id = System.getenv("COMPOSE_SHOW") ?: return
        val c = Composer.compose(ComposeRequest(style = Styles.byId(id), seed = (System.getenv("SEED") ?: "1").toLong()))
        println(c.summary); c.details.forEach { println("  $it") }
        dump(c.score)
    }
    companion object {
        fun dump(s: Score) {
            for (b in 1..s.totalMeasures()) {
                val a = s.measureStart(b); val e = s.measureStart(b + 1)
                val ch = s.chords.filter { it.beat >= a - 1e-6 && it.beat < e - 1e-6 }.joinToString(" ") { it.text }
                fun h(x: Hand) = s.notes.filter { it.hand == x && it.startBeat >= a - 1e-6 && it.startBeat < e - 1e-6 }
                    .groupBy { it.startBeat }.entries.joinToString(" ") { (t, ns) -> "%.2f:".format(t - a) + ns.joinToString("+") { pitchName(it.pitch) } + "/" + "%.2f".format(ns[0].durationBeats) }
                println("%3d %-12s RH %s".format(b, ch, h(Hand.RIGHT)))
                println("    %-12s LH %s".format("", h(Hand.LEFT)))
            }
        }
    }
}
