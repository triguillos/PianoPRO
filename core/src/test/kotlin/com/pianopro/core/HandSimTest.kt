package com.pianopro.core

import com.pianopro.core.fingering.AutoFingering
import com.pianopro.core.fingering.HandEase
import com.pianopro.core.fingering.HandProfile
import com.pianopro.core.fingering.HandSim
import com.pianopro.core.fingering.HandSize
import com.pianopro.core.model.Hand
import com.pianopro.core.model.Score
import com.pianopro.core.model.ScoreNote
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class HandSimTest {
    private val small = HandSize(comfort15 = 11, max15 = 12)
    private val large = HandSize(comfort15 = 16, max15 = 18)

    @Test fun `el teclado tiene medidas reales`() {
        assertEquals(164.5, HandSim.keyX(72) - HandSim.keyX(60), 1e-9)
        assertEquals(23.5, HandSim.keyX(62) - HandSim.keyX(60), 1e-9)
        // El Do sostenido cae un poco a la izquierda del hueco entre Do y Re; el Sol sostenido, justo en medio
        assertTrue(HandSim.keyX(61) - HandSim.keyX(60) < 11.75)
        assertEquals((HandSim.keyX(67) + HandSim.keyX(69)) / 2, HandSim.keyX(68), 1e-9)
        for (p in 21 until 108) assertTrue(HandSim.keyX(p + 1) > HandSim.keyX(p))
    }

    private fun report(pitches: List<Int>, fingers: List<Int>, hand: Hand = Hand.RIGHT, beat: Double = 0.25): HandSim.Report {
        val ns = pitches.mapIndexed { i, p -> ScoreNote(p, i * beat, beat, hand = hand, finger = fingers[i]) }
        return HandSim.measure(ns, hand, { it.finger }, { it * 0.6 })!!
    }

    @Test fun `una posicion de cinco dedos no mueve la mano y repetir dedo si`() {
        val five = report(listOf(60, 62, 64, 65, 67), listOf(1, 2, 3, 4, 5))
        assertTrue(five.shift.max() < 1e-6); assertTrue(five.strain.max() < 25)
        val same = report(listOf(60, 62, 64, 65, 67), listOf(2, 2, 2, 2, 2))
        assertTrue(same.shift.sum() > 60)
        assertEquals(1, report(listOf(60, 62, 64, 65, 67, 69), listOf(1, 2, 3, 1, 2, 3)).crossings)
    }

    @Test fun `las dos manos son simetricas`() {
        // Do-Re-Mi-Fa-Sol en la derecha es Mi-Re-Do-Si-La en la izquierda (124 - tecla)
        val r = listOf(60, 63, 64, 66, 72); val f = listOf(1, 2, 3, 2, 5)
        val a = report(r, f); val b = report(r.map { 124 - it }, f, Hand.LEFT)
        a.shift.zip(b.shift).forEach { (x, y) -> assertEquals(x, y, 1e-6) }
        a.strain.zip(b.strain).forEach { (x, y) -> assertEquals(x, y, 1e-6) }
    }

    /** Acompañamientos y melodías abiertas en varias tonalidades. */
    private fun pieces(): List<Score> = listOf(0, 2, 3, 5, 7, 10).map { t ->
        val ns = mutableListOf<ScoreNote>()
        val rh = listOf(60, 67, 76, 72, 64, 74, 65, 77, 69, 81, 72, 64, 60, 72, 67, 79)
        val lh = listOf(36, 43, 52, 48, 41, 48, 57, 53, 43, 50, 59, 55, 36, 48, 52, 43)
        for (bar in 0 until 4) for (i in 0 until 16) {
            ns += ScoreNote(rh[(i + bar * 5) % 16] + t, bar * 8 + i * 0.5, 0.5, hand = Hand.RIGHT)
            ns += ScoreNote(lh[(i + bar * 4) % 16] + t, bar * 8 + i * 0.5, 0.5, hand = Hand.LEFT)
        }
        for ((k, c) in listOf(listOf(60, 64, 72), listOf(59, 67, 74), listOf(60, 69, 76)).withIndex()) for (p in c) ns += ScoreNote(p + t, 32.0 + k, 1.0, hand = Hand.RIGHT)
        Score("x", ns)
    }

    @Test fun `la digitacion se adapta al tamano de la mano`() {
        fun opened(size: HandSize): Double {
            // Lo que se abren los dedos entre notas seguidas por encima de una tecla por dedo (mm)
            var sum = 0.0
            for (s in pieces()) {
                val f = AutoFingering.compute(s, size, size)
                assertEquals(s.notes.size, f.size); assertTrue(f.values.all { it in 1..5 })
                for (h in Hand.entries) s.notes.filter { it.hand == h && it.startBeat < 32 }.sortedBy { it.startBeat }.zipWithNext { a, b ->
                    val d = (HandSim.keyX(b.pitch) - HandSim.keyX(a.pitch)) * if (h == Hand.RIGHT) 1 else -1
                    val df = f[b]!! - f[a]!!
                    if (df != 0 && (d > 0) == (df > 0)) sum += maxOf(0.0, abs(d) - abs(df) * HandSim.WHITE)
                }
            }
            return sum
        }
        val s = opened(small); val m = opened(HandSize()); val l = opened(large)
        println("apertura entre notas seguidas: pequeña $s, media $m, grande $l")
        assertTrue(s < m && m < l, "$s $m $l")
    }

    @Test fun `tamanos extremos no fallan`() {
        for (z in listOf(HandSize(7, 9), HandSize(11, 12, 5), HandSize(24, 24, 14))) for (s in pieces()) assertEquals(s.notes.size, AutoFingering.compute(s, z, z).size)
    }

    @Test fun `en los acordes que la mano no abarca los dedos valen para arpegiar y para dejar la nota que dice el tutor`() {
        val sizes = listOf(small, HandSize(12, 14), HandSize(), large)
        val shapes = listOf(listOf(0, 7, 16), listOf(0, 9, 16), listOf(0, 4, 7, 16), listOf(0, 7, 10, 16), listOf(0, 12, 16), listOf(0, 7, 12, 16),
            listOf(0, 10, 19), listOf(0, 16), listOf(0, 7, 12, 14), listOf(0, 3, 13), listOf(0, 4, 9, 13), listOf(0, 7, 12, 16, 19))
        var chords = 0; var dropped = 0
        for (size in sizes) for (t in 0 until 12) {
            val ns = shapes.flatMapIndexed { i, c -> c.map { ScoreNote(36 + t + it, i * 2.0, 2.0, hand = Hand.LEFT) } + c.map { ScoreNote(60 + t + it, i * 2.0, 2.0, hand = Hand.RIGHT) } }
            val score = Score("x", ns); val hands = HandProfile(size, size)
            val f = AutoFingering.compute(score, size, size); val ease = HandEase.of(score, hands)
            for (c in ease.unreachable) {
                chords++
                val fs = c.notes.map { f[it]!! }.let { if (c.hand == Hand.RIGHT) it else it.reversed() }
                assertTrue(fs.zipWithNext().all { (a, b) -> a < b }, "$size ${c.hand} ${c.notes.map { it.pitch }} $fs")
                assertTrue(fs.first() == 1 && fs.last() == 5, "$size ${c.hand} ${c.notes.map { it.pitch }} $fs")
                // Arpegiado: cada dedo llega a la tecla siguiente sin pasar de lo que se abre esa mano
                c.notes.zipWithNext { a, b -> assertTrue(b.pitch - a.pitch <= size.max15) }
            }
            for (d in ease.droppable) for (miss in d.inner) {
                dropped++
                // Sin esa nota, las demás conservan sus dedos, en orden y sin repetir
                val left = (d.chord - miss).sortedBy { it.pitch }.map { f[it]!! }
                assertEquals(left.size, left.toSet().size)
            }
        }
        println("acordes fuera de alcance: $chords; notas que se pueden dejar: $dropped")
        assertTrue(chords > 100 && dropped > 100)
    }
}
