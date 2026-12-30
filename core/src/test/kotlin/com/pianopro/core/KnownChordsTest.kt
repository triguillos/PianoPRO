package com.pianopro.core

import com.pianopro.core.curriculum.ItemKind
import com.pianopro.core.curriculum.PieceSource
import com.pianopro.core.curriculum.UnitCourses
import com.pianopro.core.model.Hand
import com.pianopro.core.model.ScoreNote
import com.pianopro.core.notation.PopArranger
import com.pianopro.core.notation.PopSpec
import com.pianopro.core.notation.PopStyle
import com.pianopro.core.progress.AppSongs
import com.pianopro.core.progress.ChordGuide
import com.pianopro.core.progress.EvalRecord
import com.pianopro.core.progress.KnownChords
import com.pianopro.core.progress.SongFit
import com.pianopro.core.progress.UserProfile
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** «Tu canción» solo propone lo que se puede tocar con los acordes ya vistos. */
class KnownChordsTest {
    private val pop = UnitCourses.course("pop")!!
    private fun unit(n: Int) = pop.units.first { it.id == "pop-p$n" }
    private fun song(n: Int) = unit(n).step.items.first { it.kind == ItemKind.TU_CANCION }
    /** Con todo lo obligatorio hecho hasta esa unidad, incluida. */
    private fun after(n: Int?) = UserProfile("u", "Ana", 0, history = if (n == null) emptyList() else pop.units.takeWhile { it.id != "pop-p$n" }.plus(unit(n)).flatMap { it.step.items }.filter { !it.optional }
        .flatMap { i -> i.options.map { EvalRecord(i.id, it.id, it.title, 1000, 9.0, true, 80.0, 80.0, "Ambas manos") } })
    private fun names(c: Collection<com.pianopro.core.progress.Triad>) = c.map { it.name }.toSet()
    private val hers = "Fm | Cm | Gm | Bb | Fm7 | Cm | Gm7 | Bb | Ebmaj7 Gm7 | Bb"

    @Test fun acordesVistosEnCadaUnidad() {
        assertEquals(setOf("C", "G"), names(ChordGuide(after(13), song(13)).known))
        assertEquals(setOf("C", "G", "F"), names(ChordGuide(after(14), song(13)).known))
        assertEquals(setOf("C", "G", "F", "Am"), names(ChordGuide(after(15), song(15)).known))
        // A mitad de la 1.4, con el ejercicio de Fa superado, Fa ya cuenta
        val i = unit(14).step.items.first { it.kind == ItemKind.ACORDES }
        val half = after(13).let { it.copy(history = it.history + EvalRecord(i.id, i.options[0].id, "", 2000, 9.0, true, 60.0, 60.0, "Ambas manos")) }
        assertEquals(setOf("C", "G", "F"), names(ChordGuide(half, song(13)).known))
    }

    @Test fun laCancionDeLaFotoLlegaConLaUnidad21() {
        val f = ChordGuide(after(14), song(13)).fit(hers) as SongFit.Later
        assertEquals("pop-p21", f.step.id); assertEquals(-3, f.transpose)
        assertEquals(setOf("Dm", "Am", "Em", "G", "C"), names(f.chords))
        val now = ChordGuide(after(21), song(21)).fit(hers) as SongFit.Now
        assertEquals(-3, now.transpose)
        assertEquals(0, KnownChords.fifths(-2, -3, now.chords))
    }

    @Test fun enSuTonoSiSePuedeYEnElMasCercanoSiNo() {
        val g = ChordGuide(after(14), song(14))
        assertEquals(0, (g.fit("C | F | G7 | C") as SongFit.Now).transpose)
        assertEquals(-2, (g.fit("D | G | A | D") as SongFit.Now).transpose)
        assertTrue(g.fit("Bdim | Caug") !is SongFit.Now)
    }

    @Test fun lasInversionesNoSalenAntesDeEnsenarlas() {
        for (n in listOf(13, 14, 15)) assertFalse(ChordGuide(after(n), song(n)).inversions, "$n")
        assertTrue(ChordGuide(after(16), song(16)).inversions)
    }

    @Test fun lasCancionesDeLaAppVanConAcordesVistos() {
        for (u in pop.units.filter { u -> u.step.items.any { it.kind == ItemKind.TU_CANCION } }) {
            val n = u.id.removePrefix("pop-p").toInt(); val i = song(n); val g = ChordGuide(after(n), i)
            val offered = AppSongs.suggestions(i, g)
            assertTrue(offered.isNotEmpty(), u.id)
            for (p in offered) {
                val s = (p.source as PieceSource.Pop).spec
                val fit = g.fit(s.chords.ifBlank { com.pianopro.core.notation.PopSongs.song(s.songId!!).chords })
                assertTrue(fit is SongFit.Now && fit.transpose == 0, "${u.id} ${p.id}: $fit")
            }
        }
    }

    @Test fun cambiadaDeTonoSuenaIgualDesplazada() {
        val mel = listOf(ScoreNote(65, 0.0, 4.0, 84, Hand.RIGHT), ScoreNote(67, 4.0, 4.0, 84, Hand.RIGHT))
        fun build(t: Int) = PopArranger.buildWith(PopSpec(PopStyle.BLOQUES, transpose = t, inversions = false), "x", mel, 4, "Fm | Cm", 80.0, if (t == 0) -3 else 0)
        val a = build(0); val b = build(-3)
        assertEquals(listOf("Dm", "Am"), b.chords.map { it.text })
        assertEquals(a.notes.map { (it.pitch - 3).mod(12) }.toSet(), b.notes.map { it.pitch.mod(12) }.toSet())
    }
}
