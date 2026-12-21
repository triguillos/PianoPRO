package com.pianopro.core

import com.pianopro.core.midi.PianoVolume
import kotlin.test.Test
import kotlin.test.assertEquals

class PianoVolumeTest {
    private fun hex(b: ByteArray) = b.joinToString(" ") { "%02X".format(it.toInt() and 0xFF) }

    @Test fun `la orden de Yamaha es la de Smart Pianist`() {
        assertEquals("F0 43 73 01 52 25 26 01 01 0C 00 00 01 00 01 00 00 01 64 F7", hex(PianoVolume.yamahaKeyboard(1f)))
    }
    @Test fun `el valor va de 10 a 125 por ciento sin salirse de 7 bits`() {
        assertEquals(10, PianoVolume.yamahaValue(0.1f))
        assertEquals(25, PianoVolume.yamahaValue(0.25f))
        assertEquals(125, PianoVolume.yamahaValue(1.25f))
        assertEquals(127, PianoVolume.yamahaValue(9f))
    }
    @Test fun `el universal no pasa del maximo`() {
        assertEquals("F0 7F 7F 04 01 7F 7F F7", hex(PianoVolume.universal(1.4f)))
        assertEquals("F0 7F 7F 04 01 00 40 F7", hex(PianoVolume.universal(0.5f)))
    }
}
