package com.pianopro.core

import com.pianopro.core.fingering.AutoFingering
import com.pianopro.core.fingering.FingerRepeats
import com.pianopro.core.fingering.HandSize
import com.pianopro.core.model.Hand
import com.pianopro.core.model.MeterChange
import com.pianopro.core.model.Score
import com.pianopro.core.model.ScoreNote
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FingerRepeatsTest {
    private val bar = listOf(67, 60, 64, 65)
    /** Compases 1, 2 y 4 iguales; el 3 es distinto. */
    private val score = Score("r", (0 until 4).flatMap { b -> (if (b == 2) listOf(62, 64, 65, 67) else bar).mapIndexed { i, p -> ScoreNote(p, b * 4.0 + i, 1.0) } })

    @Test fun correccionPasaALosCompasesIguales() {
        // Fa del compás 1 con el 5: pasa a los compases 2 y 4, no al 3
        val ext = FingerRepeats.extend(score, mapOf(3 to 5))
        assertEquals(mapOf(7 to 5, 15 to 5), ext)
        val fixed = score.copy(notes = score.notes.mapIndexed { i, n -> (if (i == 3) 5 else ext[i])?.let { n.copy(finger = it) } ?: n })
        val f = AutoFingering.compute(fixed)
        for (i in listOf(3, 7, 15)) assertEquals(5, f[fixed.notes[i]])
    }

    @Test fun loPuestoAManoYLoEscritoMandan() {
        // El compás 4 tiene su propio dedo; el 2 trae uno escrito en la partitura
        val written = score.copy(notes = score.notes.mapIndexed { i, n -> if (i == 7) n.copy(finger = 4) else n })
        assertEquals(emptyMap(), FingerRepeats.extend(written, mapOf(3 to 5, 15 to 3)))
        // Dos correcciones distintas: el compás 2 copia la del 1 (la última de antes)
        assertEquals(mapOf(7 to 5), FingerRepeats.extend(score, mapOf(3 to 5, 15 to 3)))
        // Corregir otra nota de un compás igual no le quita lo que ya copiaba
        assertEquals(mapOf(7 to 5, 15 to 5, 2 to 2, 14 to 2), FingerRepeats.extend(score, mapOf(3 to 5, 6 to 2)))
    }

    @Test fun ritmoOManoDistintosNoCuentan() {
        val other = score.copy(notes = score.notes.mapIndexed { i, n -> if (i == 7) n.copy(durationBeats = 0.5) else n })
        assertEquals(setOf(15), FingerRepeats.extend(other, mapOf(3 to 5)).keys)
        val left = score.copy(notes = score.notes.mapIndexed { i, n -> if (i in 4..7) n.copy(hand = Hand.LEFT) else n })
        assertEquals(setOf(15), FingerRepeats.extend(left, mapOf(3 to 5)).keys)
    }

    @Test fun compasesQueCambianDeLongitud() {
        // Un compás de 4/4 y después 3/4: los compases iguales de 3/4 llevan los mismos dedos y la corrección se copia
        val three = listOf(67, 60, 64)
        val notes = bar.mapIndexed { i, p -> ScoreNote(p, i.toDouble(), 1.0) } +
            (0 until 3).flatMap { b -> three.mapIndexed { i, p -> ScoreNote(p, 4.0 + b * 3 + i, 1.0) } }
        val s = Score("m", notes, meters = listOf(MeterChange(4.0, 3, 4)))
        val f = AutoFingering.compute(s)
        val fs = notes.map { f[it] }
        assertEquals(fs.subList(4, 7), fs.subList(7, 10)); assertEquals(fs.subList(7, 10), fs.subList(10, 13))
        assertEquals(mapOf(9 to 4, 12 to 4), FingerRepeats.extend(s, mapOf(6 to 4)))
    }

    @Test fun tamanoDeMano() {
        // Do–Sol–Do–Re–Do…: con la mano de serie nada cambia; una mano grande no pasa a cruzar o saltar más que una pequeña
        val s = Score("h", listOf(60, 67, 74, 67, 60, 67, 75, 67).mapIndexed { i, p -> ScoreNote(p, i * 0.5, 0.5) })
        assertEquals(AutoFingering.compute(s), AutoFingering.compute(s, HandSize(12, 15), HandSize(12, 15)))
        val big = AutoFingering.compute(s, HandSize(16, 19)); val small = AutoFingering.compute(s, HandSize(9, 11))
        assertTrue(s.notes.all { it in big && it in small })
        assertEquals(1, big[s.notes[0]]); assertEquals(5, big[s.notes[2]])
        // La medida de la izquierda no toca la derecha
        assertEquals(AutoFingering.compute(s), AutoFingering.compute(s, left = HandSize(16, 19, 12)))
    }
}
