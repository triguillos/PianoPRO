package com.pianopro.core

import com.pianopro.core.ear.EarKind
import com.pianopro.core.ear.EarQuestion
import com.pianopro.core.ear.EarSpec
import com.pianopro.core.ear.EarTraining
import com.pianopro.core.ear.RhythmVerdict
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class EarTrainingTest {
    @Test fun ritmosSumanElCompas() {
        val rnd = Random(1)
        for (figs in listOf(listOf("w", "h", "q"), listOf("h", "q", "e", "rq"), listOf("q", "e", "q.", "re"))) for (bars in 1..2) repeat(200) {
            val q = EarTraining.question(EarSpec(EarKind.RITMO, figs, length = bars), rnd)
            val end = q.notes.maxOf { it.beat + it.beats / 0.9 }
            assertTrue(end <= bars * 4.0 + 1e-6, "se pasa del compás: ${q.notes}")
            for (b in 0 until bars) assertTrue(q.onsets.any { Math.abs(it - b * 4.0) < 1e-6 }, "el compás $b no empieza con nota: ${q.onsets}")
        }
    }

    private fun ritmo(vararg beats: Double): EarQuestion { var t = 0.0; val on = beats.map { b -> t.also { t += b } }
        return EarQuestion(emptyList(), emptyList(), "", on, lengths = beats.toList()) }
    private fun verdict(q: EarQuestion, holds: List<Double>, scale: Double = 1.0) =
        EarTraining.checkRhythm(q, q.onsets.map { it * scale }, holds.map { it * scale })

    /** Una sola nota, o la última: no basta con pulsarla, hay que sostenerla lo que vale. */
    @Test fun laUltimaNotaTambienDura() {
        val figs = listOf(4.0, 3.0, 2.0, 1.5, 1.0, 0.5)
        for (v in figs) {
            val q = ritmo(v)
            for (k in listOf(0.8, 0.9, 1.0, 1.15)) assertTrue(verdict(q, listOf(v * k)).ok, "$v sostenida $k")
            assertEquals(RhythmVerdict.CORTA, verdict(q, listOf(v / 2)).verdict, "$v como la mitad")
            assertEquals(RhythmVerdict.LARGA, verdict(q, listOf(v * 2)).verdict, "$v como el doble")
        }
        assertEquals(RhythmVerdict.CORTA, verdict(ritmo(2.0), listOf(0.45)).verdict)      // blanca tocada como corchea
        val r = verdict(ritmo(1.0, 1.0, 2.0), listOf(0.9, 0.9, 0.45))
        assertEquals(RhythmVerdict.CORTA, r.verdict); assertEquals(2, r.note)
        assertTrue("La última nota era una blanca" in EarTraining.explain(ritmo(1.0, 1.0, 2.0), r))
        assertEquals(0, verdict(ritmo(2.0, 2.0), listOf(0.5, 1.8)).note)                  // y las demás también
        assertTrue(verdict(ritmo(1.0, 1.0, 2.0), listOf(0.8, 0.8, 1.7), 1.12).ok)         // algo más lento en conjunto
    }

    @Test fun cadaPreguntaDiceLoQueDuraCadaNota() {
        val rnd = Random(5)
        repeat(300) {
            val q = EarTraining.question(EarSpec(EarKind.RITMO, listOf("w", "h", "h.", "q", "q.", "e", "rq", "re"), length = 2), rnd)
            assertEquals(q.onsets.size, q.lengths.size)
            assertTrue(EarTraining.checkRhythm(q, q.onsets, q.notes.map { it.beats }).ok)
            for (i in 1 until q.onsets.size) assertTrue(EarTraining.nextTapWait(q, i) > q.onsets[i] - q.onsets[i - 1])
        }
    }

    @Test fun corregirRitmo() {
        val e = listOf(0.0, 1.0, 2.0, 2.5, 3.0)
        assertTrue(EarTraining.rhythmOk(e, e.map { it + 7.3 }))
        assertTrue(EarTraining.rhythmOk(e, listOf(0.0, 1.1, 2.05, 2.6, 3.1)))
        assertTrue(EarTraining.rhythmOk(e, e.map { it * 1.1 }))           // un poco más lento en conjunto
        assertFalse(EarTraining.rhythmOk(e, listOf(0.0, 1.0, 2.0, 3.0)))   // falta una
        assertFalse(EarTraining.rhythmOk(e, listOf(0.0, 1.0, 1.5, 2.5, 3.0)))
    }

    @Test fun preguntas() {
        val rnd = Random(2)
        for (k in EarKind.entries) {
            val spec = when (k) {
                EarKind.CALIDAD -> EarSpec(k, listOf("", "m", "7"))
                EarKind.GRADOS -> EarSpec(k, listOf("I", "IV", "V", "vi"))
                EarKind.RITMO -> EarSpec(k, listOf("q", "h"))
                EarKind.MELODIA -> EarSpec(k, listOf("C4", "D4", "E4", "F4", "G4"), length = 4)
                EarKind.INTERVALO -> EarSpec(k, listOf("2m", "3M", "5J", "8J"))
            }
            repeat(50) {
                val q = EarTraining.question(spec, rnd)
                assertTrue(q.notes.isNotEmpty())
                if (k == EarKind.MELODIA) { assertEquals(4, q.pitches.size); assertEquals(60, q.pitches.first()) }
                if (k == EarKind.CALIDAD || k == EarKind.GRADOS || k == EarKind.INTERVALO) assertTrue(q.answer in spec.options)
            }
        }
    }
}
