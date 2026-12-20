package com.pianopro.core

import com.pianopro.core.model.Score
import com.pianopro.core.model.ScoreNote
import com.pianopro.core.model.TempoChange
import com.pianopro.core.practice.BandEntry
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BandEntryTest {
    private fun score(notes: List<ScoreNote>, backing: List<ScoreNote>, tempos: List<TempoChange> = listOf(TempoChange(0.0, 80.0))) =
        Score("t", notes, tempos, backing = backing)

    @Test fun laBandaEntraConTuPrimeraNota() {
        // El alumno empieza en el pulso 0: la banda entera, sin compás de cuenta delante
        val s = score(listOf(ScoreNote(60, 0.0, 1.0), ScoreNote(64, 1.0, 1.0)), listOf(ScoreNote(72, 0.0, 2.0), ScoreNote(74, 2.0, 2.0)))
        val e = BandEntry.entryBeat(s)
        assertEquals(0.0, e)
        val b = BandEntry.backingFrom(s, e)
        assertEquals(listOf(0.0, 2.0), b.notes.map { it.startBeat })
        assertTrue(b.backing.isEmpty())
        assertEquals(750.0, BandEntry.clickMs(s, e), 1e-6)   // 80 negras/min en 4/4
    }

    @Test fun conAnacrusaLaBandaSeAlineaConTuEntrada() {
        // El alumno entra en el pulso 3: la banda suena desde ahí; la nota larga que ya sonaba se recorta
        val s = score(listOf(ScoreNote(60, 3.0, 1.0)), listOf(ScoreNote(48, 0.0, 4.0), ScoreNote(50, 1.0, 1.0), ScoreNote(52, 4.0, 2.0)),
            listOf(TempoChange(0.0, 60.0), TempoChange(2.0, 120.0), TempoChange(6.0, 90.0)))
        val e = BandEntry.entryBeat(s)
        assertEquals(3.0, e)
        val b = BandEntry.backingFrom(s, e)
        assertEquals(listOf(48 to 0.0, 52 to 1.0), b.notes.map { it.pitch to it.startBeat })
        assertEquals(1.0, b.notes.first().durationBeats, 1e-9)
        assertEquals(listOf(TempoChange(0.0, 120.0), TempoChange(3.0, 90.0)), b.tempos)
        assertEquals(500.0, BandEntry.clickMs(s, e), 1e-6)   // la cuenta va al tempo en que entras
    }
}
