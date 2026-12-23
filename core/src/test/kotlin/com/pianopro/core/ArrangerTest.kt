package com.pianopro.core

import com.pianopro.core.arrange.ArrangePreset
import com.pianopro.core.arrange.Arrangement
import com.pianopro.core.arrange.LeftLevel
import com.pianopro.core.arrange.RightLevel
import com.pianopro.core.arrange.Arranger
import com.pianopro.core.model.Hand
import com.pianopro.core.model.Score
import com.pianopro.core.model.ScoreNote
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ArrangerTest {

    private fun r(p: Int, s: Double, d: Double) = ScoreNote(p, s, d, 80, Hand.RIGHT)
    private fun l(p: Int, s: Double, d: Double) = ScoreNote(p, s, d, 80, Hand.LEFT)

    @Test fun sinArregloDevuelveLaMisma() {
        val s = Score("x", listOf(r(60, 0.0, 1.0)))
        assertTrue(Arranger.arrange(s, ArrangePreset.NONE) === s)
    }

    @Test fun ligeroQuitaApoyaturaYTrino() {
        // Apoyatura Re antes de Do; trino Mi-Fa en semifusas durante una negra
        val trill = (0 until 8).map { r(if (it % 2 == 0) 64 else 65, 1.0 + it * 0.125, 0.125) }
        val s = Score("x", listOf(r(62, -0.0, 0.1), r(60, 0.1, 0.9)) + trill + listOf(r(67, 2.0, 1.0)))
        val a = Arranger.arrange(s, ArrangePreset.LIGHT).notes.sortedBy { it.startBeat }
        assertEquals(listOf(60, 64, 67), a.map { it.pitch })
        assertEquals(1.0, a[1].durationBeats, 1e-6)
    }

    @Test fun ligeroDejaAcordesDeDosEnUnaOctava() {
        val s = Score("x", listOf(r(60, 0.0, 1.0), r(64, 0.0, 1.0), r(67, 0.0, 1.0), r(72, 0.0, 1.0), r(76, 0.0, 1.0),
            l(36, 0.0, 1.0), l(48, 0.0, 1.0), l(55, 0.0, 1.0), l(52, 0.0, 1.0)))
        val a = Arranger.arrange(s, ArrangePreset.LIGHT).notes
        val rh = a.filter { it.hand == Hand.RIGHT }.map { it.pitch }.sorted()
        val lh = a.filter { it.hand == Hand.LEFT }.map { it.pitch }.sorted()
        assertEquals(76, rh.max()); assertTrue(rh.size <= 2); assertTrue(rh.max() - rh.min() <= 12)
        assertEquals(36, lh.min()); assertTrue(lh.size <= 2); assertTrue(lh.max() - lh.min() <= 12)
    }

    @Test fun medioConvierteAlbertiEnBajoYTercera() {
        // Bajo Alberti Do-Sol-Mi-Sol en corcheas, dos compases de 4/4
        val alb = (0 until 16).map { i -> l(intArrayOf(48, 55, 52, 55)[i % 4], i * 0.5, 0.5) }
        val s = Score("x", listOf(r(72, 0.0, 8.0)) + alb)
        val lh = Arranger.arrange(s, ArrangePreset.MEDIUM).notes.filter { it.hand == Hand.LEFT }
        // La derecha no toca la tercera: Do + Mi, alargados porque se repiten
        assertEquals(setOf(48, 52), lh.map { it.pitch }.toSet())
        // Si la derecha ya toca el Mi, la izquierda da la quinta
        val lh2 = Arranger.arrange(Score("x", listOf(r(76, 0.0, 8.0)) + alb), ArrangePreset.MEDIUM).notes.filter { it.hand == Hand.LEFT }
        assertEquals(setOf(48, 55), lh2.map { it.pitch }.toSet())
        assertTrue(lh.size <= 4, "demasiadas notas: $lh")
    }

    @Test fun soloLosCompasesDificiles() {
        // Ocho compases tranquilos salvo el 4 y el 5, con semicorcheas en la izquierda
        val right = (0 until 16).map { r(72, it * 2.0, 2.0) }
        val left = (0 until 8).flatMap { b -> if (b in 3..4) (0 until 16).map { l(intArrayOf(48, 55, 52, 55)[it % 4], b * 4 + it * 0.25, 0.25) } else listOf(l(48, b * 4.0, 2.0), l(43, b * 4 + 2.0, 2.0)) }
        val s = Score("x", right + left)
        assertEquals(setOf(4, 5), Arranger.hardBars(s))
        val a = Arranger.arrange(s, ArrangePreset.MEDIUM.arrangement.copy(onlyHard = true))
        fun of(x: Score, bars: IntRange) = x.notes.filter { x.measureOf(it.startBeat + 1e-6) in bars }.map { Triple(it.startBeat, it.pitch, it.durationBeats) }.toSet()
        assertEquals(of(s, 1..3), of(a, 1..3)); assertEquals(of(s, 6..8), of(a, 6..8))
        assertTrue(of(a, 4..5).size < 16); assertTrue(a.notes.filter { it.hand == Hand.LEFT }.zipWithNext().all { (x, y) -> x.startBeat + x.durationBeats <= y.startBeat + 1e-6 || x.startBeat == y.startBeat })
        assertEquals(emptySet(), Arranger.hardBars(Score("x", right)))
    }

    @Test fun soloLoDificilEnTodasLasCanciones() {
        val specs = com.pianopro.core.curriculum.UnitCourses.course("pop")!!.units.flatMap { it.step.items }.flatMap { it.options }
            .mapNotNull { (it.source as? com.pianopro.core.curriculum.PieceSource.Pop)?.spec }.filter { it.songId != null }.distinct()
        var some = 0
        for (sp in specs) {
            val s = com.pianopro.core.notation.PopArranger.build(sp, "x"); val hard = Arranger.hardBars(s)
            if (hard.isNotEmpty()) some++
            for (p in ArrangePreset.entries.drop(1)) for (only in listOf(false, true)) {
                val a = Arranger.arrange(s, p.arrangement.copy(onlyHard = only))
                assertTrue(a.notes.isNotEmpty() && a.notes.all { it.durationBeats > 0 && it.pitch in 21..108 }, "${sp.songId} $p")
                if (only && hard.isEmpty()) assertEquals(s.notes.size, a.notes.size)
            }
        }
        println("con compases difíciles: $some de ${specs.size}"); assertTrue(some in 1 until specs.size)
    }

    @Test fun recomiendaYProponeElSiguiente() {
        val s = com.pianopro.core.notation.SongBook.songs.first().let { com.pianopro.core.notation.PopArranger.build(
            (com.pianopro.core.curriculum.UnitCourses.course("pop")!!.units.last { !it.isExam }.step.items.flatMap { it.options }.first { it.source is com.pianopro.core.curriculum.PieceSource.Pop }.source as com.pianopro.core.curriculum.PieceSource.Pop).spec, it.title) }
        assertEquals(ArrangePreset.NONE, Arranger.recommend(s, 10.0)); assertEquals(ArrangePreset.DEEP, Arranger.recommend(s, -5.0))
        val order = listOf(0.0, 2.0, 4.0, 6.0, 8.0).map { Arranger.recommend(s, it).ordinal }
        assertEquals(order.sortedDescending(), order)
        var p: ArrangePreset? = ArrangePreset.DEEP; var n = 0
        while (p != null && p != ArrangePreset.NONE) { val q = Arranger.next(s, p)!!; assertTrue(q.ordinal < p.ordinal); p = q; n++ }
        assertTrue(n in 1..4); assertEquals(null, Arranger.next(s, ArrangePreset.NONE))
    }

    @Test fun profundoMelodiaSolaBajoCadaMedioCompas() {
        // Re mayor (2 sostenidos): melodía en semicorcheas con acordes y bajo en corcheas
        val mel = (0 until 32).map { i -> r(74 + intArrayOf(0, 2, 4, 2)[i % 4], i * 0.25, 0.25) } +
            (0 until 8).map { r(66, it * 1.0, 1.0) }
        val bass = (0 until 16).map { i -> l(if (i < 8) 50 else 45, i * 0.5, 0.5) }
        val s = Score("x", mel + bass, keyFifths = 2)
        val a = Arranger.arrange(s, ArrangePreset.DEEP)
        assertEquals(2, a.keyFifths)                  // sin transportar: suena como el original
        // La melodía se conserva entera (mismas notas, mismo ritmo)
        assertEquals(mel.filter { it.pitch != 66 }.map { it.pitch to it.startBeat }, a.notes.filter { it.hand == Hand.RIGHT }.map { it.pitch to it.startBeat })
        assertEquals(0, Arranger.arrange(s, Arrangement(RightLevel.MELODY, LeftLevel.BASS, easyKey = true)).keyFifths)
        val rh = a.notes.filter { it.hand == Hand.RIGHT }
        val lh = a.notes.filter { it.hand == Hand.LEFT }
        assertTrue(rh.groupBy { it.startBeat }.values.all { it.size == 1 }, "acordes: $rh")
        assertTrue(rh.all { (it.startBeat * 4) % 1.0 == 0.0 }, "rejilla: $rh")
        assertTrue(rh.zipWithNext().all { (x, y) -> x.startBeat + x.durationBeats <= y.startBeat + 1e-9 }, "solapes: $rh")
        assertTrue(lh.size <= 4, "izquierda: $lh")
        assertTrue(lh.all { (it.startBeat / 2.0) % 1.0 == 0.0 }, "izq: $lh")
    }

    @Test fun intermedioDejaLaDerechaYPasaElAlbertiAAcordes() {
        val alb = (0 until 16).map { i -> l(intArrayOf(48, 55, 52, 55)[i % 4], i * 0.5, 0.5) }
        val mel = listOf(r(72, 0.0, 0.5), r(74, 0.5, 0.5), r(76, 1.0, 3.0), r(77, 4.0, 4.0))
        val a = Arranger.arrange(Score("x", mel + alb), ArrangePreset.INTERMEDIATE).notes
        assertEquals(mel, a.filter { it.hand == Hand.RIGHT })
        val lh = a.filter { it.hand == Hand.LEFT }
        // Un acorde Do-Mi-Sol en cada pulso: 8 pulsos x 3 notas
        assertEquals(24, lh.size)
        assertTrue(lh.groupBy { it.startBeat }.values.all { g -> g.map { it.pitch }.sorted() == listOf(48, 52, 55) })
    }

    @Test fun porManosLaIzquierdaPuedeQuedarseOriginal() {
        val leftMel = (0 until 8).map { l(48 + it, it * 0.5, 0.5) }
        val right = listOf(r(72, 0.0, 1.0), r(76, 0.0, 1.0), r(79, 0.0, 1.0), r(84, 0.0, 1.0))
        val a = Arranger.arrange(Score("x", right + leftMel), Arrangement(RightLevel.MELODY, LeftLevel.ORIGINAL)).notes
        assertEquals(leftMel, a.filter { it.hand == Hand.LEFT })
        assertEquals(listOf(84), a.filter { it.hand == Hand.RIGHT }.map { it.pitch })
    }

    @Test fun ligeroQuitaOctavasDobladas() {
        val s = Score("x", listOf(r(60, 0.0, 1.0), r(72, 0.0, 1.0), l(36, 0.0, 1.0), l(48, 0.0, 1.0)))
        val a = Arranger.arrange(s, ArrangePreset.LIGHT).notes
        assertEquals(listOf(36, 72), a.map { it.pitch }.sorted())
    }
}
