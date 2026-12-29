package com.pianopro.core

import com.pianopro.core.ear.EarKind
import com.pianopro.core.ear.EarSession
import com.pianopro.core.ear.EarSpec
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class EarSessionTest {
    private val spec = EarSpec(EarKind.GRADOS, listOf("I", "V"))

    @Test fun answeringTheSameQuestionAgainDoesNotCount() {
        var s = EarSession(spec)
        repeat(13) { s = s.answer(true) }
        assertEquals(1, s.correct)
        assertEquals(0, s.round)
        // Ni un fallo se arregla, ni un acierto se estropea, contestando otra vez
        s = s.next().answer(false, "V" to "I").answer(true).answer(false, "V" to "I")
        assertEquals(1, s.correct)
        assertEquals(listOf("V" to "I"), s.misses)
    }

    @Test fun nextNeedsAnAnswer() {
        val s = EarSession(spec)
        assertEquals(s, s.next())
        val n = s.answer(true).next()
        assertEquals(1, n.round)
        assertNull(n.answered)
        assertEquals(n, n.next())
    }

    @Test fun passingIsSavedAtOnceAndOnlyAgainIfBetter() {
        var s = EarSession(spec); var saved: Double? = null; val notes = ArrayList<Double>()
        fun save() { if (s.shouldSave(saved)) { saved = s.nota; notes += s.nota } }
        repeat(7) { s = s.answer(true); save(); assertFalse(s.offer); s = s.next(); save() }
        assertTrue(notes.isEmpty())
        s = s.answer(true); save()
        assertTrue(s.offer); assertEquals(listOf(8.0), notes)
        s = s.next(); assertFalse(s.offer); assertFalse(s.finished)
        s = s.answer(true); save(); assertFalse(s.offer); s = s.next()
        s = s.answer(false); save(); s = s.next(); save()
        assertEquals(listOf(8.0, 9.0), notes)
    }

    @Test fun reachingItInTheLastQuestionSavesWithoutOffering() {
        var s = EarSession(spec)
        repeat(9) { i -> s = s.answer(i >= 2).next() }
        s = s.answer(true)
        assertFalse(s.offer); assertTrue(s.shouldSave(null)); assertFalse(s.next().shouldSave(s.nota))
    }

    @Test fun tenQuestionsEndTheExercise() {
        for (hits in 0..10) {
            var s = EarSession(spec)
            repeat(10) { i -> assertFalse(s.finished); s = s.answer(i < hits).next() }
            assertTrue(s.finished)
            assertEquals(hits >= 8, s.passed)
            assertEquals(hits.toDouble(), s.nota)
            assertEquals(s, s.answer(true).next())
        }
    }
}
