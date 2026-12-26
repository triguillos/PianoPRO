package com.pianopro.core

import com.pianopro.core.midi.ScreenKeys
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ScreenKeysTest {
    private val k = ScreenKeys("app", "piano")

    @Test fun `con el piano elegido la tecla suena en el piano`() {
        assertEquals("piano", k.down(60, true)); assertEquals("piano", k.up(60))
    }
    @Test fun `sin piano suena en la app`() { assertEquals("app", k.down(60, false)); assertEquals("app", k.up(60)) }
    @Test fun `se apaga donde se encendio aunque cambie la salida`() {
        k.down(60, true); k.down(64, false)
        assertEquals("app", k.up(64)); assertEquals("piano", k.up(60))
    }
    @Test fun `pulsada dos veces mientras se conecta el piano no deja ninguna colgada`() {
        assertEquals("app", k.down(60, false)); assertEquals("app", k.down(60, true))
        assertEquals("app", k.up(60)); assertNull(k.up(60))
        assertEquals("piano", k.down(60, true)); k.up(60)
    }
    @Test fun `al quitar el piano la siguiente tecla suena en la app`() {
        k.down(60, true)
        assertEquals("app", k.down(62, false)); assertEquals("piano", k.up(60)); assertEquals("app", k.up(62))
    }
    @Test fun `el eco de una tecla de la pantalla no cuenta como tocada y la nota del alumno si`() {
        val f = com.pianopro.core.midi.EchoFilter()
        f.onSent(0, 60, 90, 0)                                   // la pantalla manda la nota al piano
        assertEquals(true, f.isEcho(0, 60, 90, 3_000_000))       // el piano la devuelve a los 3 ms
        assertEquals(false, f.isEcho(0, 60, 90, 6_000_000))      // la misma tecla tocada de verdad
        assertEquals(false, f.isEcho(0, 64, 90, 6_000_000))
    }
    @Test fun `soltar dos veces no manda nada`() { k.down(60, true); k.up(60); assertNull(k.up(60)) }
    @Test fun `al cerrar no queda ninguna sonando`() {
        k.down(60, true); k.down(64, false)
        assertEquals(mapOf(60 to "piano", 64 to "app"), k.clear()); assertEquals(emptyMap(), k.clear())
    }
}
