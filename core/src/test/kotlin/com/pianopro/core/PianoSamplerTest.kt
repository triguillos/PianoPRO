package com.pianopro.core

import com.pianopro.core.audio.PianoBank
import com.pianopro.core.audio.PianoSampler
import java.io.File
import java.nio.ShortBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PianoSamplerTest {
    private val rate = 48000

    /** Banco pequeño de prueba: tres teclas y dos capas, cada una un seno de su nota (la capa floja, a la mitad de nivel). */
    private fun bank(shift: Int = 0): PianoBank {
        val len = 24000; val sync = 480
        val zones = listOf(57 to 64, 57 to 127, 60 to 64, 60 to 127, 63 to 64, 63 to 127)
        val total = 2 * sync + zones.size * (len + 480) + 4800
        val pcm = ShortArray((total + shift) * 2)
        pcm[(sync + shift) * 2] = 29000; pcm[(sync + shift) * 2 + 1] = 29000
        val sb = StringBuilder("PIANO1 $rate $sync $total\n")
        zones.forEachIndexed { i, (k, v) ->
            val start = 2 * sync + i * (len + 480)
            val f = 440.0 * Math.pow(2.0, (k - 69) / 12.0)
            for (j in 0 until len) { val s = (sin(2 * PI * f * j / rate) * if (v == 64) 8000 else 16000).toInt().toShort(); pcm[(start + shift + j) * 2] = s; pcm[(start + shift + j) * 2 + 1] = s }
            sb.append("$k $v $start $len 0.4\n")
        }
        return PianoBank.read(sb.toString(), ShortBuffer.wrap(pcm))
    }

    private fun PianoSampler.run(ms: Int): FloatArray {
        val out = FloatArray(ms * rate / 1000 / 48 * 48); val l = FloatArray(48); val r = FloatArray(48)
        for (p in out.indices step 48) { l.fill(0f); r.fill(0f); render(l, r, 48); l.copyInto(out, p) }
        return out
    }
    private fun FloatArray.peak() = maxOf { abs(it) }
    /** Frecuencia por cruces por cero ascendentes. */
    private fun FloatArray.hz(): Double { val z = (1 until size).filter { this[it - 1] < 0 && this[it] >= 0 }; return (z.size - 1) * rate.toDouble() / (z.last() - z.first()) }

    @Test fun afinaLasTeclasIntermedias() {
        for (k in listOf(56, 57, 58, 59, 60, 61, 62, 64)) {
            val s = PianoSampler(rate).apply { bank = bank(); noteOn(k, 100) }
            val f = 440.0 * Math.pow(2.0, (k - 69) / 12.0)
            assertEquals(f, s.run(300).hz(), f * 0.004, "tecla $k")
        }
    }

    @Test fun masFuerzaSuenaMasFuerte() {
        val p = (10..127 step 13).map { v -> PianoSampler(rate).apply { bank = bank(); noteOn(60, v) }.run(100).peak() }
        assertTrue(p.zipWithNext().all { (a, b) -> b > a }, "$p")
    }

    @Test fun soltarLaTeclaApagaYElPedalMantiene() {
        val s = PianoSampler(rate).apply { bank = bank() }
        s.noteOn(60, 100); s.run(50); s.noteOff(60); s.run(500)
        assertTrue(s.run(20).peak() < 0.02f)
        s.setPedal(true); s.noteOn(60, 100); s.run(50); s.noteOff(60); s.run(100)
        assertTrue(s.run(20).peak() > 0.05f)
        s.setPedal(false); s.run(500)
        assertTrue(s.run(20).peak() < 0.02f)
        s.noteOn(60, 100); s.setPedal(true); s.run(20); s.allOff(); s.run(500)
        assertTrue(s.run(20).peak() < 0.02f)
    }

    @Test fun muchasNotasNoPasanDelLimiteYAlFinalSeCalla() {
        val s = PianoSampler(rate).apply { bank = bank() }
        s.setPedal(true)
        repeat(400) { s.noteOn(21 + it * 7 % 88, 90); s.noteOff(21 + it * 7 % 88); s.run(2) }
        assertTrue(s.voiceCount <= PianoSampler.MAX_VOICES * 2, "${s.voiceCount}")
        s.allOff(); s.run(5000)
        assertFalse(s.active)
    }

    @Test fun corrigeElDesplazamientoDelDescodificador() {
        val a = PianoSampler(rate).apply { bank = bank(); noteOn(60, 100) }.run(20)
        val b = PianoSampler(rate).apply { bank = bank(shift = 200); noteOn(60, 100) }.run(20)
        assertTrue(a.contentEquals(b))
    }

    @Test fun rechazaUnFicheroIncompleto() {
        assertFailsWith<IllegalArgumentException> { PianoBank.read("PIANO1 48000 480 90000\n60 127 960 1000 1.0\n", ShortBuffer.allocate(1000)) }
    }

    /** El índice real cubre las 88 teclas, con sus capas ordenadas y sin solaparse. */
    @Test fun elIndiceRealEstaCompleto() {
        val lines = File("../app/src/main/assets/piano/piano.txt").readLines().filter { it.isNotBlank() }
        val frames = lines[0].split(' ')[3].toInt()
        val z = lines.drop(1).map { l -> l.split(' ').let { listOf(it[0].toInt(), it[1].toInt(), it[2].toInt(), it[3].toInt()) } }
        assertEquals((21..108 step 3).toList(), z.map { it[0] }.distinct())
        assertTrue(z.groupBy { it[0] }.values.all { g -> g.map { it[1] } == g.map { it[1] }.sorted() && g.last()[1] == 127 })
        assertTrue(z.zipWithNext().all { (a, b) -> a[2] + a[3] < b[2] } && z.last().let { it[2] + it[3] } < frames)
    }
}
