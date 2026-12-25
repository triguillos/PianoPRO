package com.pianopro.core

import com.pianopro.core.fingering.FingerLogData
import com.pianopro.core.fingering.FingerSource
import com.pianopro.core.fingering.what
import com.pianopro.core.fingering.where
import com.pianopro.core.model.Hand
import com.pianopro.core.model.Score
import com.pianopro.core.model.ScoreNote
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FingerLogTest {
    // 3/4 con anacrusa de una negra: Sol4 | Do5 Re5 Mi5 | Fa5…
    private val pitches = listOf(67, 72, 74, 76, 77, 79)
    private val score = Score("Prueba", pitches.mapIndexed { i, p -> ScoreNote(p, i.toDouble(), 1.0) } + ScoreNote(48, 1.0, 3.0, hand = Hand.LEFT),
        beatsPerMeasureNum = 3, pickupBeats = 1.0)
    private val fingers = score.notes.withIndex().associate { (i, n) -> n to (i % 5 + 1) }

    private fun change(i: Int, after: Int?, at: Long, source: FingerSource = FingerSource.AUTOMATICO, shown: Map<ScoreNote, Int> = fingers) =
        FingerLogData.change(score, score.notes[i], shown, source, after, "id$at", at, "Javier")

    @Test fun apuntaCompasNotaYDedos() {
        val c = change(3, 2, 1000)
        assertEquals("compás 1, pulso 3, Mi5 (mano derecha)", c.where)
        assertEquals("4 → 2", c.what)
        assertEquals("Sol4(1) Do5(2) Re5(3) [Mi5(4)] Fa5(5) Sol5(1)", c.passage)
        assertEquals("anacrusa, pulso 1, Sol4 (mano derecha)", change(0, 3, 1).where)
        assertEquals("compás 1, pulso 1, Do3 (mano izquierda)", change(6, 5, 1).where)
    }

    @Test fun pulsoTrasCambioDeCompas() {
        val s = Score("6/8", listOf(ScoreNote(60, 4.0, 0.5), ScoreNote(62, 5.5, 0.5)), meters = listOf(com.pianopro.core.model.MeterChange(4.0, 6, 8)))
        val c = FingerLogData.change(s, s.notes[1], emptyMap(), FingerSource.AUTOMATICO, 2, "a", 1, "x")
        assertEquals("compás 2, pulso 4, Re4 (mano derecha)", c.where)
    }

    @Test fun probarVariosDedosSeguidosEsUnSoloCambio() {
        var d = FingerLogData().record(change(3, 2, 1000))
        d = d.record(change(3, 3, 2000, FingerSource.TUYO, fingers + (score.notes[3] to 2)))
        assertEquals(1, d.changes.size)
        assertEquals("4 → 3", d.changes[0].what)
        assertEquals(FingerSource.AUTOMATICO, d.changes[0].source)
        // Se deja como estaba: no queda nada apuntado
        assertTrue(d.record(change(3, null, 3000, FingerSource.TUYO)).changes.isEmpty())
        assertTrue(FingerLogData().record(change(3, 4, 1)).changes.isEmpty())
    }

    @Test fun otroDiaOConMotivoEsOtroCambio() {
        val d = FingerLogData().record(change(3, 2, 1000))
        val mine = fingers + (score.notes[3] to 2)
        assertEquals(2, d.record(change(3, null, 1001 + FingerLogData.MERGE_MS, FingerSource.TUYO, mine)).changes.size)
        assertEquals(2, d.explain(setOf("id1000"), "Más cómodo", "g").record(change(3, 1, 2000, FingerSource.TUYO, mine)).changes.size)
    }

    @Test fun unMotivoParaVariasNotas() {
        val d = FingerLogData().record(change(1, 1, 1)).record(change(2, 2, 2)).record(change(3, 3, 3)).explain(setOf("id1", "id3"), " Llego más cómodo ", "g")
        val g = d.groups()
        assertEquals(listOf("Llego más cómodo", null), g.map { it.first })
        assertEquals(listOf("id1", "id3"), g[0].second.map { it.id })
        assertNull(d.explain(setOf("id1"), "  ", "h").changes.first { it.id == "id1" }.reason)
        val t = d.text { "hoy" }
        assertTrue(t.startsWith("Prueba\n- hoy · compás 1, pulso 1, Do5"), t)
        assertTrue("Motivo: Llego más cómodo" in t && "Motivo: sin escribir" in t)
    }

    @Test fun borrarLoLeidoConservaLoNuevoYSeGuardaIgual() {
        val d = FingerLogData().record(change(1, 1, 10)).record(change(2, 2, 20))
        assertEquals(listOf("id20"), d.purge(10).changes.map { it.id })
        assertEquals(d, FingerLogData.decode(d.encode()))
    }
}
