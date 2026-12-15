package com.pianopro.core

import com.pianopro.core.audio.InstrumentCatalog
import com.pianopro.core.audio.LoadedInstrument
import com.pianopro.core.audio.Orchestra
import com.pianopro.core.audio.SampleBank
import java.io.File
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertTrue

/** Hace sonar cada instrumento del modo orquesta con una melodía y unos acordes y comprueba que suena bien (ni mudo ni saturado). */
class OrchestraTest {
    private val assets = File("../app/src/main/assets/orquesta")

    private fun load(id: String): LoadedInstrument {
        val d = InstrumentCatalog.byId(id)!!
        val bank = d.file?.let { SampleBank.read(File(assets, "$it.psf").readBytes(), Pcm.loader(File(assets, "muestras.pcm"))) }
        return LoadedInstrument(d, bank, d.patch)
    }

    /** (inicio en s, tecla, duración en s) */
    private val demo = buildList {
        val mel = listOf(60, 62, 64, 65, 67, 69, 71, 72)
        mel.forEachIndexed { i, k -> add(Triple(i * 0.3, k, 0.28)) }
        add(Triple(2.6, 72, 1.2))
        // acorde (para el arpegiador) y notas graves y agudas (estéreo)
        listOf(60, 64, 67).forEach { add(Triple(4.0, it, 1.4)) }
        add(Triple(5.6, 36, 0.8)); add(Triple(6.4, 96, 0.8))
    }

    private fun render(o: Orchestra, seconds: Double): Pair<FloatArray, FloatArray> {
        val rate = o.rate
        val total = (seconds * rate).toInt()
        val l = FloatArray(total); val r = FloatArray(total)
        val events = demo.flatMap { (t, k, d) -> listOf(Triple((t * rate).toInt(), k, true), Triple(((t + d) * rate).toInt(), k, false)) }.sortedBy { it.first }
        var e = 0; var pos = 0; val block = 128
        val bl = FloatArray(block); val br = FloatArray(block)
        while (pos < total) {
            while (e < events.size && events[e].first <= pos) { val ev = events[e]; if (ev.third) o.noteOn(ev.second, 90) else o.noteOff(ev.second); e++ }
            val n = minOf(block, total - pos)
            java.util.Arrays.fill(bl, 0f); java.util.Arrays.fill(br, 0f)
            o.render(bl, br, n)
            System.arraycopy(bl, 0, l, pos, n); System.arraycopy(br, 0, r, pos, n)
            pos += n
        }
        return l to r
    }

    private fun writeWav(f: File, l: FloatArray, r: FloatArray, rate: Int) {
        val n = l.size
        val b = java.nio.ByteBuffer.allocate(44 + n * 4).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        b.put("RIFF".toByteArray()).putInt(36 + n * 4).put("WAVE".toByteArray()).put("fmt ".toByteArray()).putInt(16)
            .putShort(1).putShort(2).putInt(rate).putInt(rate * 4).putShort(4).putShort(16).put("data".toByteArray()).putInt(n * 4)
        for (i in 0 until n) {
            b.putShort((kotlin.math.tanh(l[i] * 0.55) * 30000).toInt().toShort()); b.putShort((kotlin.math.tanh(r[i] * 0.55) * 30000).toInt().toShort())
        }
        f.parentFile.mkdirs(); f.writeBytes(b.array())
    }

    @Test fun cadaInstrumentoSuenaSinSaturar() {
        val out = File(System.getProperty("orquesta.demos") ?: "build/orquesta-demos")
        val report = StringBuilder()
        val problems = ArrayList<String>()
        for (d in InstrumentCatalog.all) {
            val o = Orchestra(44100)
            o.setInstrument(load(d.id))
            val (l, r) = render(o, 8.0)
            var peak = 0f; var sum = 0.0
            for (i in l.indices) { peak = maxOf(peak, abs(l[i]), abs(r[i])); sum += (l[i] * l[i] + r[i] * r[i]).toDouble() }
            val rms = sqrt(sum / (2 * l.size))
            // nota grave (5,6 s) más a la izquierda que la aguda (6,4 s)
            fun bal(a: Int, b: Int): Double { var sl = 0.0; var sr = 0.0; for (i in a until b) { sl += abs(l[i]); sr += abs(r[i]) }; return (sr - sl) / (sr + sl + 1e-9) }
            // Estéreo por tecla: una nota grave y una aguda, cada una sola (sin la cola de la anterior)
            fun alone(key: Int): Double {
                val o2 = Orchestra(44100); o2.setInstrument(load(d.id)); o2.transpose = 0
                val bl = FloatArray(128); val br = FloatArray(128); var sl = 0.0; var sr = 0.0
                o2.noteOn(key, 90)
                repeat(44100 / 128 / 2) { java.util.Arrays.fill(bl, 0f); java.util.Arrays.fill(br, 0f); o2.render(bl, br, 128); for (i in 0 until 128) { sl += abs(bl[i]); sr += abs(br[i]) } }
                return (sr - sl) / (sr + sl + 1e-9)
            }
            val lowBal = alone(40); val highBal = alone(88)
            report.append("%-14s pico %.2f  rms %.3f  estéreo grave %+.2f agudo %+.2f\n".format(d.id, peak, rms, lowBal, highBal))
            if (l.any { it.isNaN() }) problems += "${d.id}: NaN"
            if (rms < 0.003) problems += "${d.id}: casi mudo (rms $rms)"
            if (peak > 3.5f) problems += "${d.id}: demasiado fuerte (pico $peak)"
            if (lowBal >= highBal) problems += "${d.id}: el estéreo por tecla no funciona"
            writeWav(File(out, "${d.id}.wav"), l, r, 44100)
        }
        println(report)
        File(out, "informe.txt").writeText(report.toString())
        assertTrue(problems.isEmpty(), problems.joinToString("\n"))
    }
}
