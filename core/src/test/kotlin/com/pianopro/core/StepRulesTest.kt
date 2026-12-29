package com.pianopro.core

import com.pianopro.core.model.Hand
import com.pianopro.core.model.Score
import com.pianopro.core.model.ScoreNote
import com.pianopro.core.model.TempoChange
import com.pianopro.core.practice.PracticeStep
import com.pianopro.core.practice.WaitFollower
import com.pianopro.core.practice.WaitResult
import com.pianopro.core.tutor.Chapter
import com.pianopro.core.tutor.Drill
import com.pianopro.core.tutor.Lesson
import com.pianopro.core.tutor.RoundPlayed
import com.pianopro.core.tutor.SongTutor
import com.pianopro.core.tutor.StepRules
import com.pianopro.core.tutor.TutorStep
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class StepRulesTest {
    private val sc = Score("x", listOf(ScoreNote(60, 0.0, 1.0, 80, Hand.RIGHT)), listOf(TempoChange(0.0, 60.0)), 4, 4)
    private fun d(l: String, listen: Boolean = false, goal: Boolean = false, timing: Boolean = false) = Drill(l, sc, listenOnly = listen, goal = goal, timing = timing)
    private fun st(vararg d: Drill, id: String = "s", rotate: Boolean = false, memory: Boolean = false) = TutorStep(id, id, "", "", d.toList(), rotate = rotate, memory = memory)

    @Test fun `la preparacion no supera el paso y el ejercicio final si`() {
        val s = st(d("Juntos"), d("Desplegados", goal = true))
        assertEquals(setOf("s#Juntos"), StepRules.marks(s, s.drills[0], emptySet()))
        assertEquals(setOf("s#Desplegados", "s"), StepRules.marks(s, s.drills[1], emptySet()))
        assertEquals(1, StepRules.next(s, 0, setOf("s#Juntos")))
        assertNull(StepRules.next(s, 1, setOf("s#Juntos", "s#Desplegados")))
    }

    @Test fun `con dos finales hacen falta los dos`() {
        val s = st(d("Oír", listen = true), d("Derecha", goal = true), d("Izquierda", goal = true))
        assertFalse("s" in StepRules.marks(s, s.drills[1], emptySet()))
        assertTrue("s" in StepRules.marks(s, s.drills[2], setOf("s#Derecha")))
    }

    @Test fun `que vueltas cuentan`() {
        val s = st(d("A"), d("B", goal = true, timing = true)); val a = s.drills[0]; val b = s.drills[1]
        assertNull(StepRules.notCounted(s, a, RoundPlayed(95, 0.5, false, true)))
        assertNotNull(StepRules.notCounted(s, a, RoundPlayed(95, 1.0, false, false)))
        assertNotNull(StepRules.notCounted(s, b, RoundPlayed(95, 1.0, false, true)))
        assertNotNull(StepRules.notCounted(s, b, RoundPlayed(95, 0.75, true, true)))
        assertNull(StepRules.notCounted(s, b, RoundPlayed(95, 1.0, true, true)))
        assertNotNull(StepRules.notCounted(st(a, memory = true), a, RoundPlayed(95, 1.0, false, true, peeked = true)))
    }

    @Test fun `al alternar se marcan todos y se vuelve al primero`() {
        val s = st(d("A", goal = true), d("B", goal = true), d("C", goal = true), rotate = true)
        assertEquals(9, StepRules.roundsFor(s)); assertEquals(1, StepRules.rotation(s, 0)); assertEquals(0, StepRules.rotation(s, 2))
        assertEquals(setOf("s", "s#A", "s#B", "s#C"), StepRules.marks(s, s.drills[2], emptySet()))
    }

    @Test fun `si el ultimo paso ya no existe se sigue por el primero sin superar`() {
        val l = Lesson(listOf(Chapter("c", "", "", listOf(st(d("oír", listen = true), id = "e"), st(d("x"), id = "a"), st(d("x"), id = "b")))))
        assertEquals("b", StepRules.resume(l, "fallo-3", setOf("a"))); assertEquals("a", StepRules.resume(l, "a", setOf("a"))); assertEquals("e", StepRules.resume(l, null, emptySet()))
        assertEquals(2, StepRules.counted(l).size)
        assertEquals("te quedan 2 por superar", StepRules.remaining(l, emptySet())); assertEquals("te queda 1 por superar", StepRules.remaining(l, setOf("a", "e")))
        assertEquals("todo superado", StepRules.remaining(l, setOf("a", "b")))
    }

    @Test fun `un compas superado vuelve si se tropieza otra vez`() {
        val done = setOf("f0-manos", "fallo-3", "fallo-3#Solo ese compás", "fallo-8")
        assertEquals(done to mapOf(3 to 2, 8 to 2), StepRules.recheck(done, mapOf(3 to 2, 8 to 2), mapOf(3 to 4)))
        assertEquals(setOf("f0-manos", "fallo-8"), StepRules.recheck(done, mapOf(3 to 3, 8 to 2), mapOf(3 to 2, 8 to 2)).first)
        assertEquals(setOf("f0-manos"), StepRules.recheck(done, emptyMap(), mapOf(3 to 2)).first)
    }

    @Test fun `las notas de un acorde tienen que ir a la vez`() {
        fun chord(rolled: Boolean = false) = listOf(PracticeStep(0.0, setOf(60, 64, 67), 1, rolled = rolled), PracticeStep(1.0, setOf(65), 1))
        val f = WaitFollower(chord(), togetherMs = 300.0)
        f.onNote(60, 0.0); f.onNote(64, 80.0); assertEquals(WaitResult.STEP_DONE, f.onNote(67, 150.0)); assertEquals(0, f.wrong)
        val g = WaitFollower(chord(), togetherMs = 300.0)
        g.onNote(60, 0.0); assertEquals(WaitResult.SPREAD, g.onNote(64, 500.0)); g.onNote(67, 1000.0)
        assertEquals(0, g.index); assertEquals(1, g.wrong)
        g.onNote(60, 3000.0); g.onNote(64, 3010.0); assertEquals(WaitResult.STEP_DONE, g.onNote(67, 3020.0))
        assertEquals(3, g.correct); assertEquals(1, g.wrong); assertEquals(WaitResult.FINISHED, g.onNote(65, 9000.0))
        // El que no se abarca se puede arpegiar, y fuera del tutor no se mira
        for (h in listOf(WaitFollower(chord(true), togetherMs = 300.0), WaitFollower(chord()))) { h.onNote(60, 0.0); h.onNote(64, 900.0); assertEquals(WaitResult.STEP_DONE, h.onNote(67, 1800.0)) }
    }

    @Test fun `cada paso que se toca tiene final y sus ejercicios no se confunden`() {
        for (f in listOf("bach_anh114.mid", "czerny821_1.mid")) {
            val s = com.pianopro.core.midi.MidiFileReader.read(javaClass.getResourceAsStream("/$f")!!.readBytes())
            for (x in SongTutor.lesson(s, errors = mapOf(3 to 3)).steps) {
                assertEquals(x.drills.size, x.drills.map { it.label }.distinct().size, x.id)
                assertEquals(x.listenOnly, x.drills.none { it.goal }, x.id)
                assertTrue(x.drills.none { it.goal && it.listenOnly }, x.id)
            }
        }
    }
}
