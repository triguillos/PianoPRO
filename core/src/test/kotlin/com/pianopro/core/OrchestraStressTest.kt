package com.pianopro.core

import com.pianopro.core.audio.InstrumentCatalog
import com.pianopro.core.audio.LoadedInstrument
import com.pianopro.core.audio.Orchestra
import com.pianopro.core.audio.SampleBank
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

/** Todas las teclas, fuerzas extremas, pedal y octavas: ningún instrumento puede soltar NaN ni valores enormes (dejarían mudo el audio). */
class OrchestraStressTest {
    private val assets = File("../app/src/main/assets/orquesta")

    @Test fun ningunInstrumentoSeDesboca() {
        val problems = ArrayList<String>()
        for (d in InstrumentCatalog.all) {
            val bank = d.file?.let { SampleBank.read(File(assets, "$it.psf").readBytes(), Pcm.loader(File(assets, "muestras.pcm"))) }
            val o = Orchestra(48000)
            o.setInstrument(LoadedInstrument(d, bank, d.patch))
            val l = FloatArray(192); val r = FloatArray(192)
            var bad: String? = null
            fun run(blocks: Int, what: String) {
                repeat(blocks) {
                    java.util.Arrays.fill(l, 0f); java.util.Arrays.fill(r, 0f)
                    o.render(l, r, 192)
                    for (i in 0 until 192) if (!(l[i] < 50f && l[i] > -50f && r[i] < 50f && r[i] > -50f)) { if (bad == null) bad = "$what: ${l[i]}" }
                }
            }
            for (oct in listOf(-24, 0, 24)) {
                o.transpose = d.transpose + oct
                for (vel in listOf(1, 20, 127)) {
                    for (k in 21..108 step 2) { o.noteOn(k, vel); run(2, "tecla $k fuerza $vel octava $oct"); if (k % 6 == 1) o.noteOff(k - 4) }
                    o.setPedal(true); for (k in 21..108 step 5) o.noteOn(k, vel); run(20, "pedal fuerza $vel")
                    for (k in 21..108) o.noteOff(k); o.setPedal(false); run(60, "liberación fuerza $vel")
                }
            }
            bad?.let { problems += "${d.id}: $it" }
        }
        println(problems.joinToString("\n"))
        assertTrue(problems.isEmpty(), problems.joinToString("\n"))
    }
}
