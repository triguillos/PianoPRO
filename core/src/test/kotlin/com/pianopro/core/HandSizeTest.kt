package com.pianopro.core

import com.pianopro.core.analysis.Playability
import com.pianopro.core.fingering.HandFit
import com.pianopro.core.fingering.HandProfile
import com.pianopro.core.fingering.HandSize
import com.pianopro.core.fingering.HandSpan
import com.pianopro.core.fingering.SpanCapture
import com.pianopro.core.model.Hand
import com.pianopro.core.model.Score
import com.pianopro.core.model.ScoreNote
import com.pianopro.core.progress.AppData
import com.pianopro.core.progress.ProgressJson
import com.pianopro.core.progress.UserProfile
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class HandSizeTest {
    @Test fun whiteKeysAndSemitones() {
        assertEquals(7, HandSpan.whiteSteps(60, 72))
        assertEquals(9, HandSpan.whiteSteps(60, 76))   // Do–Mi y Mi–Sol: la misma décima
        assertEquals(9, HandSpan.whiteSteps(64, 79))
        assertNull(HandSpan.whiteSteps(61, 72))
        for (n in 0..HandSpan.MAX_STEPS) assertEquals(n, HandSpan.steps(HandSpan.semitones(n)))
        assertEquals("novena", HandSpan.name(HandSpan.steps(HandSize().max15)))
        assertEquals("octava", HandSpan.name(HandSpan.steps(HandSize().comfort15)))
    }

    @Test fun rulerMatchesPublishedThresholds() {
        assertEquals(6, HandSpan.reachFromSpan(169))
        assertEquals(7, HandSpan.reachFromSpan(170)); assertEquals(7, HandSpan.reachFromSpan(192))
        assertEquals(8, HandSpan.reachFromSpan(193)); assertEquals(9, HandSpan.reachFromSpan(216))
        assertEquals(10, HandSpan.reachFromSpan(239))
        assertEquals(HandSize(14, 16), HandSpan.fromSpan(220))
    }

    @Test fun captureNeedsAHeldWideSpan() {
        val c = SpanCapture(4)
        c.noteOn(60, 1000); c.noteOn(74, 1040); c.tick(1300)
        assertEquals(SpanCapture.Hint.HOLD, c.hint); assertNull(c.captured)
        c.tick(1700); assertEquals(8, c.captured); assertEquals(SpanCapture.Hint.RELEASE, c.hint)
        c.noteOff(60, 1800); assertTrue(!c.done); assertEquals(8, c.captured)
        c.noteOff(74, 1810); assertTrue(c.done)
        // Un toque corto, unas teclas juntas o una negra no valen
        val d = SpanCapture(4)
        d.noteOn(60, 0); d.noteOn(76, 0); d.noteOff(60, 200); d.noteOff(76, 210); assertTrue(!d.done && d.captured == null)
        d.noteOn(60, 1000); d.noteOn(64, 1000); d.tick(3000); assertEquals(SpanCapture.Hint.TOO_CLOSE, d.hint); assertNull(d.captured)
        d.noteOn(73, 3000); d.tick(5000); assertEquals(SpanCapture.Hint.BLACK_KEY, d.hint); assertNull(d.captured)
    }

    @Test fun fitUsesEachHand() {
        val s = Score("x", listOf(ScoreNote(60, 0.0, 1.0), ScoreNote(76, 0.0, 1.0), ScoreNote(36, 4.0, 1.0, hand = Hand.LEFT), ScoreNote(50, 4.0, 1.0, hand = Hand.LEFT)))
        val f = HandFit.check(s, HandProfile(right = HandSize(12, 14), left = HandSize(12, 14)))
        assertEquals(listOf(HandFit.Fit.UNREACHABLE to 1, HandFit.Fit.WIDE to 2), f.map { it.fit to it.bar })
        assertTrue(HandFit.check(s, HandProfile(HandSize(16, 17), HandSize(14, 16))).isEmpty())
    }

    @Test fun playabilityFollowsTheHand() {
        // Décimas en cada mano: una mano grande las toca, una de octava tiene que arpegiarlas
        val notes = (0 until 4).flatMap { b -> listOf(40, 55, 72, 88).map { ScoreNote(it, b * 4.0, 2.0) } }
        val s = Score("x", notes)
        fun kinds(h: HandProfile?) = Playability.analyze(s, h).issues.map { it.kind }.toSet()
        assertEquals(kinds(null), kinds(HandProfile(HandSize(12, 16), HandSize(12, 16))))
        assertTrue(Playability.Kind.ROLL in kinds(HandProfile(HandSize(11, 12), HandSize(11, 12))))
        assertTrue(kinds(HandProfile(HandSize(16, 17), HandSize(16, 17))).isEmpty())
    }

    @Test fun profileIsSavedAndMerged() {
        val old = UserProfile("u", "Ana", 0, hands = HandProfile(updatedAt = 1))
        val new = old.copy(hands = HandProfile(right = HandSize(14, 16, 9), updatedAt = 2))
        assertEquals(new.hands, ProgressJson.merge(old, new).hands)
        assertEquals(new.hands, ProgressJson.merge(new, old).hands)
        assertEquals(new.hands, ProgressJson.merge(UserProfile("u", "Ana", 0), new).hands)
        val d = AppData(users = listOf(new), currentUserId = "u")
        assertEquals(d, ProgressJson.decode(ProgressJson.encode(d)))
        assertNull(ProgressJson.decode("""{"users":[{"id":"u","name":"Ana","createdAt":0}]}""").currentUser!!.hands)
    }
}
