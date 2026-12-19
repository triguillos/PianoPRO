package com.pianopro.core

import com.pianopro.core.midi.EchoFilter
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class EchoFilterTest {
    private val ms = 1_000_000L

    /** Piano que NO devuelve las notas: el alumno toca a la vez que la banda, con la misma fuerza; nunca se pierde. */
    @Test fun pianoWithoutEchoNeverDropsStudentNotes() {
        val f = EchoFilter()
        var t = 0L
        // Cuenta de entrada + banda: la app manda notas y no vuelve nada.
        repeat(12) { f.onSent(0, 60 + it, 70, t); t += 300 * ms }
        assertEquals(EchoFilter.Mode.SIN_ECO, f.mode)
        // El alumno toca justo la nota de la banda, 5 ms después y con la misma fuerza: cuenta.
        f.onSent(0, 64, 70, t)
        assertFalse(f.isEcho(0, 64, 70, t + 5 * ms))
        f.onSent(0, 67, 72, t + 500 * ms)
        assertFalse(f.isEcho(0, 67, 71, t + 503 * ms))
    }

    /** Piano que devuelve las notas: el eco se descarta y se mide su retraso. */
    @Test fun pianoWithEchoDropsEchoes() {
        val f = EchoFilter()
        var t = 0L
        repeat(12) {
            f.onSent(0, 72, 80, t)
            assertTrue(f.isEcho(0, 72, 80, t + 3 * ms), "eco $it")
            t += 250 * ms
        }
        assertEquals(EchoFilter.Mode.CON_ECO, f.mode)
        assertTrue(f.windowNs <= 15 * ms, "ventana ${f.windowNs / ms} ms")
        // Una nota del alumno en la misma tecla 30 ms después ya no se toma por eco.
        f.onSent(0, 60, 70, t)
        assertFalse(f.isEcho(0, 60, 70, t + 30 * ms))
    }

    /** Con eco, si el alumno y el eco llegan casi a la vez, una de las dos notas pasa: la del alumno cuenta. */
    @Test fun studentAndEchoTogetherStillCountsOnce() {
        val f = EchoFilter()
        var t = 0L
        repeat(12) { f.onSent(0, 72, 80, t); f.isEcho(0, 72, 80, t + 2 * ms); t += 250 * ms }
        f.onSent(0, 65, 70, t)
        val first = f.isEcho(0, 65, 70, t + 1 * ms)    // el alumno, 1 ms después
        val second = f.isEcho(0, 65, 70, t + 3 * ms)   // el eco
        assertTrue(first != second || !first, "pasa al menos una")
        assertFalse(first && second)
    }

    /** Otra tecla, otra fuerza u otro canal nunca son eco. */
    @Test fun onlySameKeyAndForce() {
        val f = EchoFilter()
        f.onSent(0, 60, 70, 0)
        assertFalse(f.isEcho(0, 61, 70, 2 * ms))
        assertFalse(f.isEcho(0, 60, 90, 2 * ms))
        assertFalse(f.isEcho(1, 60, 70, 2 * ms))
        assertFalse(f.isEcho(0, 60, 70, 100 * ms))
    }
}
