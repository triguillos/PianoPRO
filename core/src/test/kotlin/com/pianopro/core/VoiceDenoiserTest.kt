package com.pianopro.core

import com.pianopro.core.voice.DtlnModel
import com.pianopro.core.voice.Fft
import com.pianopro.core.voice.VoiceDenoiser
import kotlin.math.*
import kotlin.test.Test
import kotlin.test.assertTrue

class VoiceDenoiserTest {
    /** Red que no cambia nada: el filtro debe devolver lo mismo, solo retrasado. */
    private class Identity(val keep: Float = 1f) : DtlnModel {
        override fun mask(mag: FloatArray, mask: FloatArray) { mask.fill(keep) }
        override fun block(input: FloatArray, out: FloatArray) { for (i in out.indices) out[i] = input[i] / 4f }
        override fun reset() {}
    }

    @Test fun fftRoundTripAndPeak() {
        val n = 512; val f = Fft(n)
        val re = FloatArray(n) { cos(2 * PI * 20 * it / n).toFloat() }; val im = FloatArray(n)
        val orig = re.copyOf()
        f.transform(re, im, false)
        assertTrue(abs(re[20] - n / 2f) < 1e-2f && abs(re[5]) < 1e-2f)
        f.transform(re, im, true)
        for (i in 0 until n) assertTrue(abs(re[i] - orig[i]) < 1e-4f)
    }

    private fun run(rate: Int, keep: Float): Pair<FloatArray, FloatArray> {
        val d = VoiceDenoiser(Identity(keep)); d.configure(rate)
        val n = rate / 100; val total = rate * 2
        val x = FloatArray(total) { (8000 * sin(2 * PI * 440 * it / rate) + 3000 * sin(2 * PI * 1900 * it / rate)).toFloat() }
        val y = x.copyOf()
        var i = 0
        val chunk = FloatArray(n)
        while (i + n <= total) { System.arraycopy(y, i, chunk, 0, n); d.process(chunk, n, 1f / 32768f); System.arraycopy(chunk, 0, y, i, n); i += n }
        return x to y
    }

    @Test fun identityPassesVoiceBandAtAllRates() {
        for (rate in listOf(16000, 32000, 48000)) {
            val (x, y) = run(rate, 1f)
            // Buscar el retraso que mejor alinea y comparar la segunda mitad
            var best = 0.0; var bestLag = 0
            for (lag in 0 until rate / 10) {
                var s = 0.0; for (k in rate until rate + 4000) s += x[k - lag] * y[k]; if (s > best) { best = s; bestLag = lag }
            }
            var err = 0.0; var en = 0.0
            for (k in rate until 2 * rate - 1) { val e = y[k] - x[k - bestLag]; err += e * e; en += x[k - bestLag].toDouble().pow(2) }
            val snr = 10 * log10(en / err)
            println("rate=$rate lag=$bestLag (${bestLag * 1000.0 / rate} ms) snr=${"%.1f".format(snr)} dB")
            assertTrue(snr > 25, "rate $rate snr $snr")
            assertTrue(bestLag * 1000.0 / rate < 45)
        }
    }

    @Test fun zeroMaskSilences() {
        val (_, y) = run(48000, 0f)
        val peak = y.drop(48000).maxOf { abs(it) }
        assertTrue(peak < 1f, "peak $peak")
    }

    @Test fun unsupportedRateLeavesAudioAlone() {
        val d = VoiceDenoiser(Identity()); d.configure(44100)
        val x = FloatArray(441) { it.toFloat() }; val y = x.copyOf()
        d.process(y, 441, 1f / 32768f)
        assertTrue(x.contentEquals(y))
    }
}
