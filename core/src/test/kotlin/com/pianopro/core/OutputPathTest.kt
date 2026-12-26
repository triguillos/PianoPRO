package com.pianopro.core

import com.pianopro.core.audio.OutputPath
import com.pianopro.core.audio.OutputPath.NORMAL
import com.pianopro.core.audio.OutputPath.PROFUNDA
import com.pianopro.core.audio.OutputPath.RAPIDA
import com.pianopro.core.away.RhythmTap
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class OutputPathTest {
    private fun slow(played: Long, ms: Long = 1000, pending: Long = 7688) = OutputPath.slow(played, ms, 48000, pending, 7688)

    @Test fun `la via rapida solo se usa al tocar en directo`() {
        assertEquals(RAPIDA, OutputPath.choose(true, emptySet()))
        assertEquals(NORMAL, OutputPath.choose(false, emptySet()))
    }
    @Test fun `una via atascada no se vuelve a elegir`() {
        assertEquals(NORMAL, OutputPath.choose(true, setOf(RAPIDA)))
        assertEquals(PROFUNDA, OutputPath.choose(true, setOf(RAPIDA, NORMAL)))
        assertEquals(PROFUNDA, OutputPath.choose(false, setOf(NORMAL)))
    }
    @Test fun `si van mal todas se queda en la ultima`() = assertEquals(PROFUNDA, OutputPath.choose(true, OutputPath.entries.toSet()))
    @Test fun `lo medido en la tablet que no sonaba es un atasco`() {
        assertTrue(slow(4348)); assertTrue(slow(5800)); assertTrue(slow(13248, 2175))
    }
    @Test fun `a su velocidad o con un tropiezo no lo es`() {
        assertFalse(slow(48000)); assertFalse(slow(47000)); assertFalse(slow(30000))
        assertTrue(slow(28000))
    }
    @Test fun `si la app no llega a darle sonido no es culpa de la salida`() = assertFalse(slow(5000, pending = 300))
    @Test fun `tras una parada larga o en una medida corta no se decide`() {
        assertFalse(slow(5000, ms = 20000)); assertFalse(slow(100, ms = 200))
    }

    @Test fun `el retraso de la salida no estropea un ritmo bien tocado`() {
        val e = listOf(0.0, 750.0, 1500.0, 2250.0)
        assertTrue(RhythmTap.grade(e, e.map { it + 160 }, 750.0).ok)
        assertFalse(RhythmTap.grade(e, e.map { it + 320 }, 750.0).ok)
        assertTrue(RhythmTap.grade(e, e.map { it + 320 }, 750.0, outputMs = 300.0).ok)
        // Quien sigue la cuenta de la pantalla y no el clic, igual de bien
        assertTrue(RhythmTap.grade(e, e, 750.0, outputMs = 300.0).ok)
        // Y un golpe suelto fuera de sitio sigue contando
        assertFalse(RhythmTap.grade(e, listOf(300.0, 1050.0, 2050.0, 2550.0), 750.0, outputMs = 300.0).ok)
    }

    @Test fun recuerdaLaRapidaHastaQueCambiaElSistema() {
        val n = OutputPath.note(setOf(OutputPath.RAPIDA, OutputPath.NORMAL), "honor/eln2:16/a")
        assertEquals(setOf(OutputPath.RAPIDA), OutputPath.recall(n, "honor/eln2:16/a"))
        assertEquals(emptySet(), OutputPath.recall(n, "honor/eln2:17/b"))
        assertEquals(emptySet(), OutputPath.recall(null, "honor/eln2:16/a"))
        assertEquals(emptySet(), OutputPath.recall(OutputPath.note(setOf(OutputPath.NORMAL), "x"), "x"))
    }
}
