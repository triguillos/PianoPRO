package com.pianopro.core

import com.pianopro.core.analysis.Playability
import com.pianopro.core.midi.MidiFileReader
import com.pianopro.core.model.Hand
import com.pianopro.core.model.Score
import com.pianopro.core.model.ScoreNote
import com.pianopro.core.model.TempoChange
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PlayabilityTest {
    private fun score(vararg n: ScoreNote, bpm: Double = 100.0) = Score("t", n.toList(), tempos = listOf(TempoChange(0.0, bpm)))

    @Test fun simplePieceIsPlayable() {
        val notes = (0 until 32).flatMap { i -> listOf(ScoreNote(60 + i % 8, i * 1.0, 1.0), ScoreNote(48, i * 1.0, 1.0, hand = Hand.LEFT)) }
        assertEquals(Playability.Verdict.PLAYABLE, Playability.analyze(score(*notes.toTypedArray())).verdict)
    }

    @Test fun threeFarApartVoicesAreNotPlayable() {
        // Bajo, acorde medio y melodía muy aguda a la vez, en cada pulso: harían falta tres manos
        val notes = (0 until 32).flatMap { i -> listOf(ScoreNote(30, i * 1.0, 1.0), ScoreNote(60, i * 1.0, 1.0), ScoreNote(64, i * 1.0, 1.0), ScoreNote(96, i * 1.0, 1.0)) }
        val r = Playability.analyze(score(*notes.toTypedArray()))
        assertEquals(Playability.Verdict.NOT_PLAYABLE, r.verdict)
        assertTrue(r.issues.any { it.kind == Playability.Kind.TOO_WIDE })
        val sug = Playability.suggest(score(*notes.toTypedArray()), r)
        println("sugerencia: ${sug?.preset} ${sug?.report?.verdict}")
    }

    @Test fun outOfKeyboard() {
        val r = Playability.analyze(score(ScoreNote(12, 0.0, 1.0), ScoreNote(60, 1.0, 1.0)))
        assertTrue(r.issues.any { it.kind == Playability.Kind.OUT_OF_RANGE })
        assertTrue(!r.verdict.ok)
    }

    @Test fun impossibleJump() {
        // Las dos manos tienen que saltar más de dos octavas en cada fusa a 160 lpm
        val notes = (0 until 64).flatMap { i -> listOf(ScoreNote(if (i % 2 == 0) 30 else 60, i * 0.125, 0.1), ScoreNote(if (i % 2 == 0) 64 else 98, i * 0.125, 0.1)) }
        val r = Playability.analyze(score(*notes.toTypedArray(), bpm = 160.0))
        assertTrue(!r.verdict.ok, r.toString())
    }

    @Test fun debugOne() {
        val name = System.getenv("PLAYABILITY_ONE") ?: return
        val f = File(name)
        val s = MidiFileReader.read(f.readBytes(), f.nameWithoutExtension)
        Playability.analyze(s) { println("DBG $it") }
    }

    /** PLAYABILITY_DUMP=1: informe de los MIDIs del repertorio, de Diversión copiados de la tablet y de Descargas. */
    @Test fun dump() {
        if (System.getenv("PLAYABILITY_DUMP") == null) return
        val dirs = listOf(File("../app/src/main/assets/repertorio"), File("../tablet-dump-1212/files/fun"), File(System.getProperty("user.home"), "Downloads"))
        for (d in dirs) for (f in (d.listFiles { x -> x.name.lowercase().endsWith(".mid") } ?: emptyArray()).sorted()) {
            val s = runCatching { MidiFileReader.read(f.readBytes(), f.nameWithoutExtension) }.getOrNull() ?: continue
            val t0 = System.nanoTime()
            val r = Playability.analyze(s)
            val sug = Playability.suggest(s, r)
            val ms = (System.nanoTime() - t0) / 1_000_000
            println("PLAY ${d.name}/${f.name}: ${r.verdict} (${r.impossibleMoments}/${r.moments}, roll ${r.issues.filter { it.kind == Playability.Kind.ROLL }.sumOf { it.count }}, stretch ${r.issues.filter { it.kind == Playability.Kind.STRETCH }.sumOf { it.count }}, máx ${r.maxTogether} a la vez) [$ms ms] — ${r.summary}" +
                (sug?.let { " → ${it.preset} ${it.report.verdict} (${it.report.impossibleMoments}) ${it.report.summary}" } ?: ""))
        }
    }
}
