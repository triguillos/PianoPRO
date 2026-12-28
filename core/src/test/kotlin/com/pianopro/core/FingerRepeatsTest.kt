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

    /** Corcheas seguidas desde el principio. */
    private fun quavers(vararg p: Int, hand: Hand = Hand.RIGHT) = Score("p", p.mapIndexed { i, x -> ScoreNote(x, i * 0.5, 0.5, hand = hand) })

    @Test fun mismoPatronAMitadDeCompas() {
        // Do-Mi-Sol-Mi-Re, y otra vez empezando en la segunda mitad del compás 2
        val s = quavers(60, 64, 67, 64, 62, 71, 72, 74, 76, 77, 79, 77, 60, 64, 67, 64, 62, 59)
        assertEquals(mapOf(14 to 4), FingerRepeats.extend(s, mapOf(2 to 4)))
        // Y hacia atrás: corregir la segunda vez cambia la primera
        assertEquals(mapOf(2 to 4), FingerRepeats.extend(s, mapOf(14 to 4)))
        // Una nota que no es del patrón no se copia
        assertEquals(emptyMap(), FingerRepeats.extend(s, mapOf(6 to 2)))
        // Lo que viene detrás se digita respetando el dedo copiado
        val fixed = s.copy(notes = s.notes.mapIndexed { i, n -> if (i == 2 || i == 14) n.copy(finger = 4) else n })
        val f = AutoFingering.compute(fixed)
        assertEquals(4, f[fixed.notes[14]]); assertTrue(fixed.notes.all { it in f })
    }

    @Test fun secuenciaTransportada() {
        // Do-Mi-Re-Fa, Re-Fa-Mi-Sol, Mi-Sol-Fa-La: el mismo dibujo un grado más arriba cada vez
        val s = quavers(60, 64, 62, 65, 62, 65, 64, 67, 64, 67, 65, 69)
        assertEquals(mapOf(5 to 3, 9 to 3), FingerRepeats.extend(s, mapOf(1 to 3)))
        // En la izquierda también
        val left = quavers(48, 52, 50, 53, 50, 53, 52, 55, 52, 55, 53, 57, hand = Hand.LEFT)
        assertEquals(mapOf(5 to 3, 9 to 3), FingerRepeats.extend(left, mapOf(1 to 3)))
    }

    @Test fun elPulgarNoSeCopiaAUnaNegra() {
        // La-Do#-Si-Re, Si-Re-Do#-Mi, Do#-Mi-Re-Fa#: la tercera vez empieza en negra
        val s = quavers(69, 73, 71, 74, 71, 74, 73, 76, 73, 76, 74, 78)
        assertEquals(mapOf(4 to 1), FingerRepeats.extend(s, mapOf(0 to 1)))
        assertEquals(mapOf(4 to 2, 8 to 2), FingerRepeats.extend(s, mapOf(0 to 2)))
    }

    @Test fun unaEscalaNoEsUnPatronDeSiMisma() {
        assertEquals(emptyMap(), FingerRepeats.extend(quavers(60, 62, 64, 65, 67, 69, 71, 72, 74, 76, 77, 79, 81, 83, 84), mapOf(2 to 3)))
        // Ni una nota repetida: ahí se puede cambiar de dedo aposta
        assertEquals(emptyMap(), FingerRepeats.extend(quavers(60, 60, 60, 60, 60, 60), mapOf(0 to 3)))
    }

    @Test fun enUnAcordeLosDedosSiguenEnOrden() {
        // Do-Mi-Sol dos veces a mitad de compás; la segunda ya tiene un 3 puesto a mano en el Sol
        val chords = listOf(listOf(60, 64, 67), listOf(72), listOf(71), listOf(69), listOf(67), listOf(60, 64, 67), listOf(72), listOf(71), listOf(69), listOf(74))
        val notes = chords.flatMapIndexed { i, c -> c.map { ScoreNote(it, i * 0.5, 0.5) } }
        val s = Score("a", notes)
        assertEquals(mapOf(8 to 3), FingerRepeats.extend(s, mapOf(1 to 3)))
        assertEquals(emptyMap(), FingerRepeats.extend(s, mapOf(1 to 3, 9 to 3)))
    }

    @Test fun sinCorreccionNoQuedanCopias() {
        // Las copias se calculan cada vez a partir de lo puesto a mano: al quitarlo (deshacer, «Redigitar») desaparecen
        val s = quavers(60, 64, 62, 65, 62, 65, 64, 67, 64, 67, 65, 69)
        assertEquals(emptyMap(), FingerRepeats.extend(s, emptyMap()))
        assertEquals(mapOf(5 to 4, 9 to 4), FingerRepeats.extend(s, mapOf(1 to 4)))
        assertEquals(mapOf(5 to 3, 9 to 3), FingerRepeats.extend(s, mapOf(1 to 3)))
    }

    @Test fun obraLargaYRepetitivaSinEsperas() {
        // 8000 notas del mismo dibujo a distintas alturas y 60 correcciones: la app lo recalcula al pintar la partitura
        val m = listOf(0, 4, 2, 5, 4, 7, 5, 9)
        val s = quavers(*IntArray(8000) { 60 + m[it % 8] + 2 * (it / 8 % 5) })
        val mine = (0 until 60).associate { (it * 131) % 8000 to 2 + it % 3 }
        val t = System.nanoTime()
        assertTrue(FingerRepeats.extend(s, mine).size > 5000)
        assertTrue((System.nanoTime() - t) / 1e9 < 5.0)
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
