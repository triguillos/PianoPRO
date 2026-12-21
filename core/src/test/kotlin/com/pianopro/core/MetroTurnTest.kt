package com.pianopro.core

import com.pianopro.core.model.Score
import com.pianopro.core.model.ScoreNote
import com.pianopro.core.model.TempoChange
import com.pianopro.core.practice.BandEntry
import com.pianopro.core.practice.MetroTurn
import com.pianopro.core.practice.MetroTurn.Owner
import kotlin.test.Test
import kotlin.test.assertEquals

class MetroTurnTest {
    private fun sounding(t: MetroTurn) = Owner.entries.filter { t.mayClick(it) }

    @Test fun elDelEjercicioCallaAlLibreYLuegoVuelve() {
        val t = MetroTurn()
        t.take(Owner.FREE)
        assertEquals(true, t.mayClick(Owner.FREE))
        t.take(Owner.EXERCISE)
        assertEquals(listOf(Owner.EXERCISE), sounding(t))
        t.release(Owner.EXERCISE)
        assertEquals(true, t.mayClick(Owner.FREE))
    }

    @Test fun conTresEnMarchaSoloSuenaUno() {
        val t = MetroTurn()
        Owner.entries.forEach { t.take(it) }
        assertEquals(listOf(Owner.EXERCISE), sounding(t))
        t.release(Owner.EXERCISE)
        assertEquals(false, t.mayClick(Owner.FREE))
        assertEquals(true, t.mayClick(Owner.SHARED))
    }

    @Test fun losGolpesConLaBandaVanConElCompas() {
        val s = Score("t", listOf(ScoreNote(60, 0.0, 8.0)), listOf(TempoChange(0.0, 60.0), TempoChange(4.0, 120.0)))
        val c = BandEntry.clicksFrom(s, 2.0)
        assertEquals(listOf(0.0, 1000.0, 2000.0, 2500.0, 3000.0, 3500.0), c.map { it.ms })
        assertEquals(listOf(false, false, true, false, false, false), c.map { it.accent })
    }

    @Test fun conAnacrusaElAcentoCaeEnElPrimerCompas() {
        val s = Score("t", listOf(ScoreNote(60, 0.0, 1.0), ScoreNote(62, 1.0, 4.0)), listOf(TempoChange(0.0, 60.0)), pickupBeats = 1.0)
        val c = BandEntry.clicksFrom(s, 0.0)
        assertEquals(listOf(0.0, 1000.0, 2000.0, 3000.0, 4000.0), c.map { it.ms })
        assertEquals(listOf(false, true, false, false, false), c.map { it.accent })
    }
}
