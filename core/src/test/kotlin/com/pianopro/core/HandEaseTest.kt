package com.pianopro.core

import com.pianopro.core.eval.EvalMarks
import com.pianopro.core.eval.Evaluator
import com.pianopro.core.eval.PedalEvent
import com.pianopro.core.eval.Performance
import com.pianopro.core.eval.PlayedNote
import com.pianopro.core.fingering.HandEase
import com.pianopro.core.fingering.HandProfile
import com.pianopro.core.fingering.HandSize
import com.pianopro.core.model.Hand
import com.pianopro.core.model.HandSelection
import com.pianopro.core.model.Score
import com.pianopro.core.model.ScoreNote
import com.pianopro.core.model.TempoChange
import com.pianopro.core.musicxml.MusicXmlWriter
import com.pianopro.core.practice.PracticePlan
import com.pianopro.core.practice.TimedNote
import com.pianopro.core.practice.TimedScorer
import com.pianopro.core.practice.WaitFollower
import com.pianopro.core.practice.WaitResult
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Acordes que la mano no abarca: arpegiarlos o dejar una nota interior no es un fallo. */
class HandEaseTest {
    private val small = HandProfile(HandSize(12, 14), HandSize(12, 14))
    private val chord = listOf(43, 50, 59)          // Sol-Re-Si: 16 semitonos
    private val mpb = 750.0

    private val score = Score("x", buildList {
        val mel = listOf(72, 74, 76, 77, 79, 77, 76, 74)
        for (b in 0 until 16) {
            for (k in 0..3) add(ScoreNote(mel[(b * 4 + k) % 8], b * 4.0 + k, 1.0, 80, Hand.RIGHT))
            for (p in chord) add(ScoreNote(p, b * 4.0, 4.0, 64, Hand.LEFT))
        }
    }, listOf(TempoChange(0.0, 80.0)))

    private fun play(s: Score = score, roll: Double = 0.0, fromTop: Boolean = false, skip: Set<Int> = emptySet(), pedal: Boolean = false, release: Double? = null): Performance {
        val rnd = java.util.Random(3)
        val l = s.notes.mapNotNull { n ->
            val i = if (n.hand == Hand.LEFT) chord.indexOf(n.pitch) else -1
            if (i >= 0 && n.pitch in skip) return@mapNotNull null
            val on = 2000 + n.startBeat * mpb + (if (i < 0) 0.0 else (if (fromTop) i - 2 else i) * roll) + rnd.nextGaussian() * 8
            val off = if (i >= 0 && release != null) on + release else 2000 + (n.startBeat + n.durationBeats) * mpb - 40
            PlayedNote(n.pitch, on, off, (if (n.hand == Hand.RIGHT) 84 else 66) + rnd.nextInt(5))
        }
        val ped = if (!pedal) emptyList() else (0 until 16).flatMap { listOf(PedalEvent(2000 + it * 4 * mpb + 30, true), PedalEvent(2000 + (it + 1) * 4 * mpb - 30, false)) }
        return Performance(l.sortedBy { it.onsetMs }, ped)
    }

    @Test fun rollingWideChordsPasses() {
        val ease = HandEase.of(score, small)
        assertFalse(Evaluator.evaluate(score, play(roll = 70.0)).superado, "sin tener en cuenta la mano no se supera")
        for (r in listOf(40.0, 70.0, 120.0, 200.0)) for (top in listOf(false, true)) {
            val e = Evaluator.evaluate(score, play(roll = r, fromTop = top, pedal = true, release = 300.0), ease = ease)
            assertTrue(e.superado, "arpegio de $r ms: ${e.nota} ${e.motivosNoSuperado}")
            assertTrue(e.desfases.all { it != null && abs(it) < Evaluator.DESFASE_MARCADO }, "$r $top")
        }
    }

    @Test fun rollingWorksWithOneHandAndUnmeasured() {
        val left = score.filterHands(HandSelection.LEFT)
        for (top in listOf(false, true)) {
            val e = Evaluator.evaluate(left, play(left, roll = 70.0, fromTop = top), ease = HandEase.of(score, small))
            assertTrue(e.superado, "$top ${e.motivosNoSuperado}")
        }
        assertTrue(Evaluator.evaluate(score, play(roll = 70.0), ease = HandEase.of(score, null)).superado)
    }

    @Test fun onlyOneInnerNoteMayBeLeft() {
        val ease = HandEase.of(score, small)
        fun eval(skip: Set<Int>, e: HandEase = ease) = Evaluator.evaluate(score, play(skip = skip), ease = e)
        val ok = eval(setOf(50))
        assertTrue(ok.superado, ok.motivosNoSuperado.toString()); assertEquals(16, ok.perdonadas.size); assertEquals(0, ok.fallos)
        assertEquals(96, ok.notasEsperadas); assertTrue(ok.fortalezas.any { "no abarca" in it })
        assertTrue(EvalMarks.expectedColors(score, ok).isEmpty(), "no se pinta como omitida")
        assertFalse(eval(setOf(59)).superado, "la tercera no: es la que hace mayor el acorde")
        assertFalse(eval(setOf(43)).superado, "el bajo no")
        assertFalse(eval(setOf(50, 59)).superado, "dos no")
        assertFalse(eval(setOf(50), HandEase.of(score, null)).superado, "sin medir la mano, no")
        assertFalse(eval(setOf(50), HandEase.of(score, HandProfile(HandSize(16, 17), HandSize(16, 17)))).superado, "si la abarca, no")
    }

    @Test fun leavesTheNoteThatIsLeastMissed() {
        fun left(lh: List<Int>, top: Int): Set<Int> {
            val s = Score("x", lh.map { ScoreNote(it, 0.0, 4.0, 64, Hand.LEFT) } + ScoreNote(top, 0.0, 4.0, 80, Hand.RIGHT))
            return HandEase.of(s, small).droppable.flatMap { d -> d.inner.map { it.pitch } }.toSet()
        }
        assertEquals(setOf(50), left(listOf(43, 50, 59), 74))         // Re suena también en la melodía
        assertEquals(setOf(50), left(listOf(43, 50, 59), 67))         // la quinta antes que la tercera
        assertEquals(setOf(48), left(listOf(36, 48, 52), 67))         // el bajo doblado
        assertEquals(setOf(58), left(listOf(36, 52, 58), 60))         // sin quinta: la séptima antes que la tercera
        assertEquals(setOf(52), left(listOf(45, 52, 60), 69))         // La menor: la quinta (Mi)
        assertTrue(left(listOf(43, 59), 74).isEmpty(), "de dos notas no se deja ninguna")
    }

    @Test fun coordinationStillCountsElsewhere() {
        // La mano izquierda entera 150 ms tarde no es un arpegio
        val p = play().let { x -> x.copy(notes = x.notes.map { if (it.pitch in chord) it.copy(onsetMs = it.onsetMs + 150) else it }.sortedBy { it.onsetMs }) }
        assertFalse(Evaluator.evaluate(score, p, ease = HandEase.of(score, small)).superado)
    }

    @Test fun practiceGoesOnWithoutTheInnerNote() {
        val plan = PracticePlan(score, HandSelection.LEFT, 1, 3, HandEase.of(score, small))
        for (cont in listOf(false, true)) {
            val f = WaitFollower(plan.steps, cont)
            assertEquals(WaitResult.PARTIAL, f.onNote(43)); assertEquals(WaitResult.PARTIAL, f.onNote(59))
            assertTrue(f.skippable)
            assertEquals(WaitResult.PARTIAL, f.onNote(43)); assertEquals(1, f.index)     // el bajo del acorde siguiente
            assertEquals(WaitResult.PARTIAL, f.onNote(50)); assertEquals(WaitResult.STEP_DONE, f.onNote(59))
            f.onNote(43); assertFalse(f.skippable); f.onNote(59); f.skip()
            assertTrue(f.finished); assertEquals(0, f.wrong)
        }
        val strict = WaitFollower(PracticePlan(score, HandSelection.LEFT, 1, 3).steps)
        strict.onNote(43); strict.onNote(59); assertFalse(strict.skippable); strict.onNote(43); assertEquals(0, strict.index)
        val ms = plan.steps.map { it.beat * mpb }
        val r = TimedScorer.score(plan.steps, ms, ms.flatMap { listOf(TimedNote(43, it), TimedNote(59, it + 90)) }, 200.0)
        assertEquals(100, r.percent); assertTrue(r.errorsByBar.isEmpty())
        val noBass = TimedScorer.score(plan.steps, ms, ms.flatMap { listOf(TimedNote(50, it), TimedNote(59, it)) }, 200.0)
        assertTrue(noBass.percent < 70 && noBass.errorsByBar.size == 3)
    }

    @Test fun signAndRolledPlayback() {
        val ease = HandEase.of(score, small)
        val xml = MusicXmlWriter.write(score, arpeggiated = ease.arpeggiated)
        assertEquals(48, "<arpeggiate/>".toRegex().findAll(xml).count())
        assertFalse("<arpeggiate/>" in MusicXmlWriter.write(score))
        java.io.File("build/arpegio.musicxml").writeText(xml)
        val r = ease.roll(score)
        assertEquals(score.notes.size, r.notes.size)
        val first = r.notes.filter { it.hand == Hand.LEFT && it.startBeat < 1 }.sortedBy { it.pitch }
        assertEquals(0.0, first[0].startBeat); assertTrue(first[1].startBeat > 0.05 && first[2].startBeat > first[1].startBeat)
        assertTrue(first.all { abs(it.startBeat + it.durationBeats - 4.0) < 1e-6 })
        assertEquals(emptySet(), HandEase.of(score, HandProfile(HandSize(16, 17), HandSize(16, 17))).arpeggiated)
    }
}
