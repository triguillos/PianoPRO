package com.pianopro.core

import com.pianopro.core.curriculum.PieceSource
import com.pianopro.core.curriculum.UnitCourses
import com.pianopro.core.notation.PopArranger
import com.pianopro.core.practice.GuidedCoach
import com.pianopro.core.practice.GuidedStage
import com.pianopro.core.practice.HardSpot
import com.pianopro.core.practice.Phrase
import com.pianopro.core.practice.PhraseFinder
import com.pianopro.core.practice.PracticeStep
import com.pianopro.core.practice.TimedNote
import com.pianopro.core.practice.TimedScorer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Ensayo guiado: primera lectura, pasaje difícil, repaso de otro día, escalones compartidos y aviso de ritmo. */
class GuidedReviewTest {
    private val four = (0 until 4).map { Phrase(it * 4 + 1, it * 4 + 4) }
    private fun coach(hard: IntRange? = 9..10) = GuidedCoach(four, 16, hasLeft = true, hasRight = true, explore = true, hardBars = hard, alternate = true)

    @Test fun startsReadingThenHardSpot() {
        val c = coach()
        assertEquals(GuidedStage.READ, c.stage); assertEquals(1..16, c.task.let { it.fromBar..it.toBar }); assertFalse(c.task.atTempo)
        c.onRound(40, mapOf(2 to 5, 6 to 4))                    // lo que más ha fallado pasada la primera frase
        assertEquals(GuidedStage.HARD, c.stage); assertEquals(6..7, c.task.let { it.fromBar..it.toBar })
        repeat(3) { c.onRound(92, emptyMap()) }
        assertEquals(GuidedStage.RIGHT, c.stage); assertEquals(0, c.phraseIndex)
        val d = coach(); d.skip(); assertEquals(GuidedStage.RIGHT, d.stage)      // saltar la lectura: directo a la primera frase
        val e = coach(2..3); e.onRound(100, emptyMap()); assertEquals(GuidedStage.RIGHT, e.stage)   // ya está en la primera frase
        val long = GuidedCoach(four, 60, true, true, explore = true, hardBars = 9..10); assertEquals(GuidedStage.HARD, long.stage)
    }

    @Test fun reviewsOnlyWhatFails() {
        val c = coach(); c.restore("3;LEFT;0.45")
        assertEquals(3, c.learned); assertTrue(c.startReview(0))
        assertEquals(1..12, c.task.let { it.fromBar..it.toBar }); assertTrue(c.task.atTempo); assertEquals(0.6, c.task.speed, 1e-9)
        c.onRound(80, mapOf(6 to 3))
        assertEquals(GuidedStage.REVIEW, c.stage); assertEquals(5..8, c.task.let { it.fromBar..it.toBar })
        assertEquals("3;LEFT;0.45", c.save())
        c.onRound(60, mapOf(6 to 4)); assertEquals(0.5, c.speed, 1e-9)
        c.onRound(95, emptyMap()); c.onRound(95, emptyMap()); assertEquals(GuidedStage.REVIEW, c.stage)
        c.onRound(95, emptyMap())
        assertEquals(GuidedStage.LEFT, c.stage); assertEquals(0.45, c.speed, 1e-9)
        val ok = coach(); ok.restore("2;RIGHT;0.4"); ok.startReview(1); assertEquals(5, ok.task.fromBar); ok.onRound(95, emptyMap())
        assertEquals(GuidedStage.RIGHT, ok.stage)
        val none = coach(); assertFalse(none.startReview(0))
        val whole = coach(); whole.restore("3;WHOLE;0.5"); assertFalse(whole.startReview(0))
    }

    @Test fun alternatesAnEarlierPhraseBeforeChaining() {
        val c = coach(); c.restore("2;BOTH_TEMPO;0.6")
        c.onRound(100, emptyMap()); c.advanceNow()
        assertEquals(GuidedStage.REVIEW, c.stage); assertEquals(1, c.task.fromBar)
        c.onRound(95, emptyMap()); assertEquals(GuidedStage.CHAIN, c.stage); assertEquals(0.5, c.speed, 1e-9)
    }

    @Test fun tempoStagesShareTheRehearsal() {
        val c = coach(); c.restore("3;DONE;1.0", 0.6 / 0.8)
        assertEquals(GuidedStage.POLISH, c.stage); assertEquals(0.75, c.speed, 1e-9)
        val same = coach(); same.restore("3;DONE;1.0"); assertEquals(GuidedStage.DONE, same.stage)
        val down = coach(); down.restore("1;CHAIN;0.7", 1 / 0.6); assertEquals(1.0, down.speed, 1e-9)
    }

    @Test fun bigJumpIsUndoneIfItFails() {
        val c = coach(); c.restore("0;BOTH_TEMPO;0.4")
        c.onRound(100, emptyMap()); assertEquals(0.50, c.speed, 1e-9)
        c.onRound(80, emptyMap()); assertEquals(0.45, c.speed, 1e-9)
        c.onRound(80, emptyMap()); assertEquals(0.45, c.speed, 1e-9)
    }

    @Test fun warnsAboutRhythm() {
        val steps = (0 until 16).map { PracticeStep(it.toDouble(), setOf(60 + it), it / 4 + 1) }
        val ms = steps.map { it.beat * 600 }
        fun note(off: (Int) -> Double) = TimedScorer.score(steps, ms, steps.mapIndexed { i, s -> TimedNote(s.pitches.first(), ms[i] + off(i)) }, 210.0)
            .also { assertEquals(100, it.percent) }.rhythmAdvice(600.0)
        assertNull(note { 0.0 }); assertNull(note { if (it % 2 == 0) 20.0 else -20.0 })
        assertTrue("no es preciso" in assertNotNull(note { if (it % 2 == 0) 90.0 else -90.0 }))
        assertTrue("adelantado" in assertNotNull(note { -100.0 }))
        assertTrue("corriendo" in assertNotNull(note { -it * 10.0 }))
    }

    @Test fun hardSpotsInCoursesAndLessRounds() {
        val scores = UnitCourses.course("pop")!!.units.take(8).flatMap { it.step.items }.filter { it.kind != com.pianopro.core.curriculum.ItemKind.TU_CANCION }.flatMap { it.options }
            .mapNotNull { p -> (p.source as? PieceSource.Pop)?.let { PopArranger.build(it.spec, p.title) } }
        for (s in scores) HardSpot.find(s)?.let { assertTrue(it.first >= 1 && it.last <= s.totalMeasures() && it.last - it.first <= 3) }
        // Un alumno perfecto que pulsa «Progresar» en cuanto puede
        val s = scores.first { it.title == "Martinillo" || "Martinillo" in it.title }
        val c = GuidedCoach(PhraseFinder.find(s), s.totalMeasures(), s.hasLeftHand, s.hasRightHand, explore = true, hardBars = HardSpot.find(s), alternate = true)
        var n = 0
        while (c.stage != GuidedStage.DONE && n < 200) { c.onRound(100, emptyMap()); n++; if (c.ready) c.advanceNow() }
        println("Martinillo: $n vueltas, ${PhraseFinder.find(s).size} frases"); assertTrue(n < 45, "$n")
    }
}
