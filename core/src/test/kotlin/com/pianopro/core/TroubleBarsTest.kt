package com.pianopro.core

import com.pianopro.core.fingering.HandEase
import com.pianopro.core.fingering.HandProfile
import com.pianopro.core.fingering.HandSize
import com.pianopro.core.model.Hand
import com.pianopro.core.model.Score
import com.pianopro.core.model.ScoreNote
import com.pianopro.core.musicxml.MusicXmlWriter
import com.pianopro.core.practice.BarPass
import com.pianopro.core.model.HandSelection
import com.pianopro.core.practice.PracticePlan
import com.pianopro.core.practice.TimedNote
import com.pianopro.core.practice.TimedScorer
import com.pianopro.core.practice.TroubleBars
import com.pianopro.core.practice.WaitFollower
import com.pianopro.core.tutor.SongTutor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TroubleBarsTest {
    private val fail = BarPass(setOf(3), emptySet())
    private val clean = BarPass(emptySet(), setOf(3))
    private fun shown(vararg p: BarPass, cleanCounts: Boolean = true) = TroubleBars.shown(TroubleBars.update(emptyMap(), p.toList(), cleanCounts)).keys

    private val score = Score("x", (0 until 16).map { ScoreNote(60 + it % 8, it.toDouble(), 1.0, 80, Hand.RIGHT) })
    private val steps = PracticePlan(score, HandSelection.BOTH, 1, 4).steps

    @Test fun onlyRepeatedStumblesCount() {
        assertTrue(shown(fail).isEmpty(), "una vez le pasa a cualquiera")
        assertEquals(setOf(3), shown(fail, fail))
        assertEquals(setOf(3), shown(fail, clean, fail, clean, fail), "unas veces sale y otras no")
        assertTrue(shown(fail, fail, clean).isEmpty()); assertTrue(shown(fail, fail, fail, clean, clean).isEmpty())
        assertEquals(setOf(3), shown(fail, fail, clean, clean, cleanCounts = false), "con una sola mano no se borra")
        val many = TroubleBars.update(emptyMap(), List(50) { fail })
        assertTrue(TroubleBars.shown(TroubleBars.update(many, List(2) { clean })).isEmpty(), "se borra pronto aunque haya costado mucho")
    }

    @Test fun savedAndRead() {
        val m = mapOf(3 to 1.25, 12 to 5.0)
        assertEquals(m, TroubleBars.decode(TroubleBars.encode(m)))
        assertTrue(TroubleBars.decode(null).isEmpty() && TroubleBars.decode("").isEmpty() && TroubleBars.decode("a:b,3").isEmpty())
    }

    @Test fun waitingPassCountsBarsNotKeys() {
        val f = WaitFollower(steps)
        assertTrue(f.barPass().isEmpty)
        for (i in 0 until 6) {                       // compás 1 bien; en el 2, a la primera nota le busca la tecla
            if (i == 4) for (p in listOf(50, 51, 52, 53)) f.onNote(p)
            f.onNote(60 + i % 8)
        }
        assertEquals(BarPass(setOf(2), setOf(1)), f.barPass())   // a medias: el 3 y el 4 ni se mencionan
        assertTrue(TroubleBars.shown(TroubleBars.update(emptyMap(), listOf(f.barPass()))).isEmpty())
    }

    @Test fun timedPassIgnoresWhatWasNotPlayed() {
        val ms = steps.map { it.beat * 500 }
        fun pass(beats: IntRange, wrong: Set<Int> = emptySet()) =
            TimedScorer.score(steps, ms, beats.map { TimedNote(if (it in wrong) 30 else 60 + it % 8, it * 500.0) }, 150.0).pass
        assertTrue(TimedScorer.score(steps, ms, emptyList(), 150.0).pass.isEmpty, "no tocar nada no es fallar")
        assertEquals(BarPass(emptySet(), setOf(1, 2)), pass(0..8), "lo deja en el tercero")
        assertEquals(BarPass(setOf(2), setOf(1, 3, 4)), pass(0..15, setOf(5)))
    }

    @Test fun oneHandDrillsArePartial() {
        val two = score.copy(notes = score.notes + (0 until 4).map { ScoreNote(48, it * 4.0, 4.0, 60, Hand.LEFT) })
        val drills = SongTutor.lesson(two).steps.flatMap { it.drills }.filter { it.originalBar != null }
        assertTrue(drills.any { it.partial } && drills.any { !it.partial })
        for (d in drills) assertEquals(!(d.score.hasLeftHand && d.score.hasRightHand), d.partial, d.label)
    }

    @Test fun oneArpeggioSignPerChordAlsoInTwoVoices() {
        // Izquierda: el bajo se mantiene (blanca con puntillo o redonda) y encima se mueve otra voz
        val s = Score("x", (0 until 8).flatMap { b -> listOf(
            ScoreNote(72, b * 4.0, 4.0, 80, Hand.RIGHT), ScoreNote(36, b * 4.0, 4.0, 60, Hand.LEFT),
            ScoreNote(55, b * 4.0, 1.0, 60, Hand.LEFT)) + (if (b % 2 == 0) listOf(ScoreNote(60, b * 4.0, 1.0, 60, Hand.LEFT)) else emptyList()) +
            (1..3).map { ScoreNote(52 + it, b * 4.0 + it, 1.0, 60, Hand.LEFT) } })
        val small = HandProfile(HandSize(12, 14), HandSize(12, 14))
        val xml = MusicXmlWriter.write(s, arpeggiated = HandEase.of(s, small).arpeggiated)
        assertTrue("<voice>6</voice>" in xml, "está escrito en dos voces")
        // Cada nota con signo está en la misma voz que las demás de su acorde: un solo signo
        val perBar = xml.split("<measure ").drop(1).map { m -> m.split("<note").filter { "<arpeggiate/>" in it }.map { Regex("<voice>(\\d)</voice>").find(it)!!.groupValues[1] } }
        assertEquals(8, perBar.size); assertTrue(perBar.all { it.isNotEmpty() && it.toSet().size == 1 }, perBar.toString())
    }
}
