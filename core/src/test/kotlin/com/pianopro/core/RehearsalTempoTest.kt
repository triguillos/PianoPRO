package com.pianopro.core

import com.pianopro.core.midi.MidiFileReader
import com.pianopro.core.model.Hand
import com.pianopro.core.model.HandSelection
import com.pianopro.core.model.Score
import com.pianopro.core.model.ScoreNote
import com.pianopro.core.model.TempoChange
import com.pianopro.core.practice.GuidedCoach
import com.pianopro.core.practice.GuidedStage
import com.pianopro.core.practice.Phrase
import com.pianopro.core.practice.PhraseFinder
import com.pianopro.core.practice.RehearsalTempo
import com.pianopro.core.practice.TempoPlan
import com.pianopro.core.practice.metronomeAfter
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** La velocidad de los ensayos sale de lo que cuesta cada pasaje, no de un 40-60 % para todo. */
class RehearsalTempoTest {
    private fun scale(perBeat: Int, bpm: Double, bars: Int = 8, hand: Hand = Hand.RIGHT) = Score("escala",
        (0 until bars * 4 * perBeat).map { i -> ScoreNote(60 + i % 8, i / perBeat.toDouble(), 1.0 / perBeat, hand = hand) }, listOf(TempoChange(0.0, bpm)))
    private fun whole(s: Score, h: HandSelection = HandSelection.BOTH, bpm: Double = s.baseTempo) = RehearsalTempo(s, bpm).plan(1, s.totalMeasures(), h)
    private fun piece(name: String) = File("../app/src/main/assets/repertorio/$name.mid").let { MidiFileReader.read(it.readBytes(), name) }

    @Test fun simpleGoesAlmostAtTempoAndFastStartsBelowForty() {
        assertEquals(TempoPlan(1.0, 1.0), whole(scale(1, 100.0)))
        assertTrue(whole(piece("beyer-10")).start >= 0.8)
        for (n in listOf("chopin-10-04", "beethoven-claro-luna-3")) {
            val s = piece(n)
            assertTrue(whole(s).start < 0.3, n)
            assertTrue(whole(s, HandSelection.RIGHT).start < 0.4, "$n, una mano")
        }
    }

    /** Javier, 25-12-2026: Game of Thrones empezaba al 45 % y no daba tiempo a afianzar las notas. */
    @Test fun demandingPiecesStartSlowerThanBeforeAndEasyOnesStayLight() {
        val got = Score("got", (0 until 8).flatMap { b -> val q = b * 3.0
            listOf(ScoreNote(67, q, 1.0), ScoreNote(60, q + 1, 1.0), ScoreNote(63, q + 2, 0.5), ScoreNote(65, q + 2.5, 0.5), ScoreNote(36, q, 3.0, hand = Hand.LEFT)) },
            listOf(TempoChange(0.0, 200.0)), beatsPerMeasureNum = 3, beatUnit = 4)
        val t = RehearsalTempo(got)
        assertEquals(0.45, t.previous(1, 8, HandSelection.BOTH).start, 1e-9)
        assertTrue(t.plan(1, 8, HandSelection.BOTH).start in 0.3..0.35, "${t.plan(1, 8, HandSelection.BOTH)}")
        for (n in listOf("beyer-09", "beyer-08", "pop-himno-alegria")) assertTrue(whole(piece(n)).start >= 0.85, n)
    }

    @Test fun slowTemposClimbInSmallSteps() {
        assertEquals(0.05, GuidedCoach.raise(100, 0.3), 1e-9); assertEquals(0.10, GuidedCoach.raise(100, 0.45), 1e-9)
        assertEquals(0.15, GuidedCoach.raise(100, 0.6), 1e-9); assertEquals(0.05, GuidedCoach.raise(92, 0.8), 1e-9)
    }

    @Test fun fasterTargetMeansLowerPercentage() {
        val s = scale(2, 120.0)
        val slow = whole(s, bpm = 72.0); val fast = whole(s, bpm = 200.0)
        assertTrue(slow.start > whole(s).start && whole(s).start > fast.start, "$slow ${whole(s)} $fast")
    }

    @Test fun eachHandAndEachPassageHasItsOwn() {
        val easy = scale(1, 100.0); val hard = scale(4, 100.0)
        val s = easy.copy(notes = easy.notes + hard.notes.map { it.copy(startBeat = it.startBeat + 32) } + (0 until 16).map { ScoreNote(40, it * 4.0, 4.0, hand = Hand.LEFT) })
        val t = RehearsalTempo(s)
        assertEquals(1.0, t.plan(1, 8, HandSelection.BOTH).start); assertTrue(t.plan(9, 16, HandSelection.BOTH).start < 0.5)
        assertEquals(1.0, t.plan(9, 16, HandSelection.LEFT).start)
        assertTrue(t.plan(9, 16, HandSelection.RIGHT).start >= t.plan(9, 16, HandSelection.BOTH).start)
    }

    @Test fun wholeRepertoireStaysInRange() {
        val files = File("../app/src/main/assets/repertorio").listFiles { f -> f.extension == "mid" }!!
        assertTrue(files.size > 50)
        for (f in files) {
            val s = piece(f.nameWithoutExtension); val t = RehearsalTempo(s)
            for (p in PhraseFinder.find(s)) for (h in HandSelection.entries) t.plan(p.fromBar, p.toBar, h).let {
                assertTrue(it.start in 0.2..1.0 && it.goal in it.start..1.0, "${f.name} $p $it") }
        }
    }

    private fun coach(plan: (Int, Int, HandSelection) -> TempoPlan) =
        GuidedCoach(listOf(Phrase(1, 4), Phrase(5, 8)), 8, hasLeft = true, hasRight = true, tempoOf = plan)

    @Test fun coachUsesThePlanOfEachPassage() {
        val c = coach { from, to, _ -> if (from >= 5) TempoPlan(0.25, 0.4) else if (to <= 4) TempoPlan(0.8, 1.0) else TempoPlan(0.3, 0.45) }
        c.restore("0;BOTH_WAIT;0.4"); c.advanceNow()
        assertEquals(GuidedStage.BOTH_TEMPO, c.stage); assertEquals(0.8, c.speed, 1e-9)
        c.advanceNow(); assertEquals(1, c.phraseIndex)
        repeat(3) { c.advanceNow() }
        assertEquals(GuidedStage.BOTH_TEMPO, c.stage); assertEquals(0.25, c.speed, 1e-9)
        c.onRound(100, emptyMap()); assertEquals(0.3, c.speed, 1e-9)
        c.advanceNow(); assertEquals(GuidedStage.CHAIN, c.stage); assertEquals(0.3, c.speed, 1e-9)
        c.advanceNow(); assertEquals(GuidedStage.WHOLE, c.stage); assertEquals(0.3, c.speed, 1e-9)
        c.advanceNow(); assertEquals(GuidedStage.POLISH, c.stage); assertEquals(0.5, c.speed, 1e-9)
    }

    @Test fun easyPieceAlreadyAtTempoNeedsNoPolish() {
        val c = coach { _, _, _ -> TempoPlan(1.0, 1.0) }
        c.restore("1;WHOLE;1.0"); c.onRound(95, emptyMap())
        assertTrue(c.ready); assertEquals("terminar", c.nextLabel())
        c.advanceNow(); assertEquals(GuidedStage.DONE, c.stage)
    }

    @Test fun manualChangesCount() {
        var shift = 0.0
        val c = coach { _, _, _ -> TempoPlan(0.5 + shift, 0.7 + shift) }
        c.restore("0;BOTH_TEMPO;0.5"); shift = -0.1; c.retune()
        assertEquals(0.4, c.speed, 1e-9); assertEquals(0.6, c.plan.goal, 1e-9)
        c.choose(0.55); assertEquals(0.55, c.task.speed, 1e-9)
        c.onRound(95, emptyMap()); assertEquals(0.6, c.speed, 1e-9); c.onRound(95, emptyMap()); assertTrue(c.ready)
    }

    @Test fun oneHandLabelsDoNotMentionBothHands() {
        fun coach(left: Boolean) = GuidedCoach(listOf(Phrase(1, 4), Phrase(5, 8)), 8, hasLeft = left, hasRight = true)
        val one = coach(false); val two = coach(true)
        assertEquals("Sin prisa", one.label(GuidedStage.BOTH_WAIT)); assertEquals("Al ritmo", one.label(GuidedStage.BOTH_TEMPO))
        for (s in GuidedStage.entries) { assertEquals(s.etiqueta, two.label(s)); assertTrue("juntas" !in one.label(s), s.name) }
        one.restore("0;BOTH_WAIT;0.4"); assertEquals("al ritmo", one.nextLabel())
        two.restore("0;LEFT;0.4"); assertEquals("manos juntas, sin prisa", two.nextLabel())
        assertTrue(one.save().contains("BOTH_WAIT"))   // lo que se guarda no cambia
    }

    @Test fun metronomeFollowsTheTempoUnlessChangedByHand() {
        assertEquals(57, metronomeAfter(34, 34, 57))   // «Cinco dedos»: se abría al 60 % y se quedaba en 34
        assertEquals(57, metronomeAfter(57, 34, 57))   // ya puesto al nuevo
        assertEquals(80, metronomeAfter(80, 34, 57))   // elegido a mano
    }
}
