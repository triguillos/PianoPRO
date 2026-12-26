package com.pianopro.core

import com.pianopro.core.audio.VolumeNotice
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class VolumeNoticeTest {
    private fun of(volume: Int, max: Int = 16, muted: Boolean = false, toPiano: Boolean = false) = VolumeNotice.of(volume, max, muted, toPiano)

    @Test fun `a cero o silenciado, el sonido esta apagado`() {
        assertEquals(VolumeNotice.APAGADO, of(0))
        assertEquals(VolumeNotice.APAGADO, of(0, max = 15))
        assertEquals(VolumeNotice.APAGADO, of(10, muted = true))
    }
    @Test fun `con maximo 16 avisa hasta 2`() {
        assertEquals(VolumeNotice.BAJO, of(1))
        assertEquals(VolumeNotice.BAJO, of(2))
        assertNull(of(3))
        assertNull(of(6))
        assertNull(of(16))
    }
    @Test fun `con maximo 15 avisa hasta 2`() {
        assertEquals(VolumeNotice.BAJO, of(2, max = 15))
        assertNull(of(3, max = 15))
    }
    @Test fun `el 15 por ciento justo todavia avisa`() {
        assertEquals(VolumeNotice.BAJO, of(15, max = 100))
        assertNull(of(16, max = 100))
    }
    @Test fun `si suena por el piano no avisa nunca`() {
        assertNull(of(0, toPiano = true))
        assertNull(of(2, toPiano = true))
        assertNull(of(10, muted = true, toPiano = true))
    }
    @Test fun `sin volumen maximo conocido no avisa`() = assertNull(of(0, max = 0))
}
