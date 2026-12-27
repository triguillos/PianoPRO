package com.pianopro.core

import com.pianopro.core.notation.ScoreWindow
import com.pianopro.core.notation.SystemBox
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ScoreWindowTest {
    // Medido en el tutor con el Vals poético n.º 7 de Granados entero, tableta en horizontal (ventana de antes: 193 dp)
    private val granados = ScoreWindow.parse("1,86,189,218;209,294,398,436;443,517,622,659;649,707,857,895;882,926,1053,1097;1085,1132,1244,1289;" +
        "1263,1348,1475,1518;1482,1567,1671,1709;1716,1790,1895,1932;1922,1980,2130,2168;2152,2199,2326,2371")

    private fun scaled(b: List<SystemBox>, k: Double) = b.map { SystemBox((it.top * k).toInt(), (it.staffTop * k).toInt(), (it.staffBottom * k).toInt(), (it.bottom * k).toInt()) }

    @Test fun `cada sistema se ve entero al llegar el cursor`() {
        for (room in listOf(120, 193, 230, 270, 400)) {
            var zoom = 0.75; var boxes = granados; var tries = 0
            while (true) { val z = ScoreWindow.smallerZoom(boxes, zoom, room) ?: break; assertTrue(z < zoom); zoom = z; boxes = scaled(granados, z / 0.75); assertTrue(++tries < 6) }
            assertTrue(zoom >= ScoreWindow.MIN_ZOOM)
            val h = ScoreWindow.height(boxes, room, 193)
            for (b in boxes) {
                val y = ScoreWindow.scroll(boxes, b.staffTop, b.staffBottom - b.staffTop)
                assertTrue(y <= b.top && b.bottom <= y + h, "hueco $room: $b no cabe en $y..${y + h}")
            }
            if (zoom > ScoreWindow.MIN_ZOOM) assertTrue(h <= room, "la ventana ($h) echa el teclado de la pantalla (hueco $room)")
        }
    }

    @Test fun `un fragmento que ya cabía se queda como estaba`() {
        val short = listOf(SystemBox(1, 40, 140, 170))
        assertNull(ScoreWindow.smallerZoom(short, 0.75, 230))
        assertEquals(193, ScoreWindow.height(short, 230, 193))
        assertEquals(0, ScoreWindow.scroll(short, 40, 100))
    }

    @Test fun `sin medidas todavía se comporta como antes`() {
        assertEquals(emptyList(), ScoreWindow.parse(""))
        assertEquals(193, ScoreWindow.height(emptyList(), 230, 193))
        assertNull(ScoreWindow.smallerZoom(emptyList(), 0.75, 100))
        assertEquals(286, ScoreWindow.scroll(emptyList(), 294, 104))
    }
}
