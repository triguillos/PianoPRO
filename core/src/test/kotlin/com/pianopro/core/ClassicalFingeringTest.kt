package com.pianopro.core

import com.pianopro.core.model.Hand
import com.pianopro.core.model.pitchName
import com.pianopro.core.technique.TechniqueGenerator
import com.pianopro.core.technique.TechniqueHands
import com.pianopro.core.technique.TechniqueSpec
import com.pianopro.core.technique.TechniqueType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ClassicalFingeringTest {
    private fun fingers(type: TechniqueType, key: String, hand: Hand, octaves: Int = 1): String {
        val s = TechniqueGenerator.build(TechniqueSpec(type, key, TechniqueHands.MJ, octaves))
        val ns = s.notes.filter { it.hand == hand }.sortedWith(compareBy({ it.startBeat }, { it.pitch }))
        return ns.joinToString("") { "${it.finger}" }
    }
    /** Solo la subida (la bajada usa los mismos dedos). */
    private fun up(type: TechniqueType, key: String, hand: Hand, octaves: Int = 1, perOctave: Int = 7): String =
        fingers(type, key, hand, octaves).take(perOctave * octaves + 1)

    @Test fun escalas() {
        val R = Hand.RIGHT; val L = Hand.LEFT; val E = TechniqueType.ESCALA
        assertEquals("12312345", up(E, "C", R)); assertEquals("54321321", up(E, "C", L))
        assertEquals("123123412312345", up(E, "C", R, 2)); assertEquals("543213214321321", up(E, "C", L, 2))
        assertEquals("12341234", up(E, "F", R)); assertEquals("54321321", up(E, "F", L))
        assertEquals("12312345", up(E, "B", R)); assertEquals("43214321", up(E, "B", L))
        assertEquals("21231234", up(E, "Bb", R)); assertEquals("32143213", up(E, "Bb", L))
        assertEquals("31234123", up(E, "Eb", R)); assertEquals("32143213", up(E, "Eb", L))
        assertEquals("34123123", up(E, "Ab", R)); assertEquals("32143213", up(E, "Ab", L))
        assertEquals("23123412", up(E, "Db", R)); assertEquals("32143213", up(E, "Db", L))
        assertEquals("23412312", up(E, "F#", R)); assertEquals("43213214", up(E, "F#", L))
        assertEquals("12312345", up(E, "Am", R)); assertEquals("54321321", up(E, "Am", L))
        assertEquals("34123123", up(E, "F#m", R)); assertEquals("43213214", up(E, "F#m", L))
        assertEquals("21231234", up(E, "Bbm", R)); assertEquals("21321432", up(E, "Bbm", L))
        // Todas las tonalidades: cada nota con dedo, y nunca el pulgar en negra en las escalas
        for (k in listOf("C", "G", "D", "A", "E", "B", "F#", "Db", "Ab", "Eb", "Bb", "F", "Am", "Em", "Bm", "F#m", "C#m", "G#m", "Ebm", "Bbm", "Fm", "Cm", "Gm", "Dm")) {
            val s = TechniqueGenerator.build(TechniqueSpec(E, k, TechniqueHands.MJ, 2))
            assertTrue(s.notes.all { it.finger != null }, k)
            if (k != "F#") assertTrue(s.notes.none { it.finger == 1 && (it.pitch % 12) in intArrayOf(1, 3, 6, 8, 10) }, "pulgar en negra en $k")
        }
    }

    @Test fun arpegios() {
        val R = Hand.RIGHT; val L = Hand.LEFT; val A = TechniqueType.ARPEGIO
        assertEquals("1235", up(A, "C", R, 1, 3)); assertEquals("5421", up(A, "C", L, 1, 3))
        assertEquals("1231235", up(A, "C", R, 2, 3)); assertEquals("5421421", up(A, "C", L, 2, 3))
        assertEquals("5321", up(A, "D", L, 1, 3))
        assertEquals("2124", up(A, "Ab", R, 1, 3)); assertEquals("2142", up(A, "Ab", L, 1, 3))
        assertEquals("2124", up(A, "Bb", R, 1, 3)); assertEquals("3213", up(A, "Bb", L, 1, 3))
        assertEquals("2124", up(A, "F#m", R, 1, 3)); assertEquals("5421", up(A, "Am", L, 1, 3))
        // Séptima de dominante de Do (Sol-Si-Re-Fa) y de Mi♭ (Si♭-Re-Fa-La♭)
        assertEquals("12345", up(TechniqueType.ARPEGIO_7, "C", R, 1, 4)); assertEquals("54321", up(TechniqueType.ARPEGIO_7, "C", L, 1, 4))
        assertEquals("21234", up(TechniqueType.ARPEGIO_7, "Eb", R, 1, 4))
        assertEquals("12345", up(TechniqueType.ARPEGIO_DIS7, "Cm", R, 1, 4))
    }

    @Test fun otras() {
        val R = Hand.RIGHT; val L = Hand.LEFT
        assertEquals("1313123131312", up(TechniqueType.CROMATICA, "C", R, 1, 12))
        assertEquals("1313213131321", up(TechniqueType.CROMATICA, "C", L, 1, 12))
        // Terceras de Do: 13 24 35 13 24 13 24 35 (abajo 1231212 3, arriba 3453434 5)
        val th = TechniqueGenerator.build(TechniqueSpec(TechniqueType.ESCALA_TERCERAS, "C", TechniqueHands.MD, 1))
        val g = th.notes.groupBy { it.startBeat }.toSortedMap().values.take(8)
        assertEquals("12312123" + "34534345", g.joinToString("") { "${it.minBy { n -> n.pitch }.finger}" } + g.joinToString("") { "${it.maxBy { n -> n.pitch }.finger}" })
        val oc = TechniqueGenerator.build(TechniqueSpec(TechniqueType.ESCALA_OCTAVAS, "Bb", TechniqueHands.MD, 1))
        assertTrue(oc.notes.groupBy { it.startBeat }.values.all { g2 -> g2.minBy { it.pitch }.finger == 1 && g2.maxBy { it.pitch }.finger == if (g2.maxBy { it.pitch }.pitch % 12 in intArrayOf(1, 3, 6, 8, 10)) 4 else 5 })
        assertEquals("123454321", up(TechniqueType.CINCO_DEDOS, "C", R, 1, 8)); assertEquals("543212345", up(TechniqueType.CINCO_DEDOS, "C", L, 1, 8))
    }

    /** Imprime la digitación de todos los ejercicios (PRINT_FINGERING=1) para revisarla. */
    @Test fun imprimir() {
        if (System.getenv("PRINT_FINGERING") == null) return
        for (type in TechniqueType.entries) if (type != TechniqueType.ESTUDIO) for (k in listOf("C", "G", "D", "A", "E", "B", "F#", "Db", "Ab", "Eb", "Bb", "F", "Am", "Em", "Bm", "F#m", "C#m", "G#m", "Ebm", "Bbm", "Fm", "Cm", "Gm", "Dm")) {
            val s = TechniqueGenerator.build(TechniqueSpec(type, k, TechniqueHands.MJ, 2))
            for (h in Hand.entries) {
                val groups = s.notes.filter { it.hand == h }.groupBy { it.startBeat }.toSortedMap().values
                println("DIG $type $k ${if (h == Hand.RIGHT) "MD" else "MI"}: " + groups.take(16).joinToString(" ") { g -> g.sortedBy { it.pitch }.joinToString("+") { pitchName(it.pitch) + it.finger } })
            }
        }
    }
}
