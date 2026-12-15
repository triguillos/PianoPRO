package com.pianopro.core.audio

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.pow

/**
 * Instrumento de muestras extraído de un SoundFont (formato compacto «PSF2», ver tools/extract.py).
 * Cada región dice qué muestra suena en un rango de teclas y fuerzas, con sus envolventes, filtro y LFO
 * (los parámetros de SoundFont 2 ya sumados entre preset e instrumento).
 */
class SampleBank private constructor(val regions: List<Region>, val pcm: ShortArray) {

    class Region(
        val keyLo: Int, val keyHi: Int, val velLo: Int, val velHi: Int,
        val root: Int, val loopMode: Int,
        val start: Int, val end: Int, val loopStart: Int, val loopEnd: Int, val rate: Int,
        val attenuationCb: Float, val tuneCents: Float, val scaleTuning: Float, val pan: Float,
        val filterFcCents: Float, val filterQCb: Float,
        val volDelay: Float, val volAttack: Float, val volHold: Float, val volDecay: Float, val volSustainCb: Float, val volRelease: Float,
        val keyToHold: Float, val keyToDecay: Float,
        val modDelay: Float, val modAttack: Float, val modHold: Float, val modDecay: Float, val modSustain: Float, val modRelease: Float,
        val keyToModHold: Float, val keyToModDecay: Float,
        val modEnvToPitch: Float, val modEnvToFc: Float,
        val modLfoDelay: Float, val modLfoHz: Float, val modLfoToPitch: Float, val modLfoToFc: Float, val modLfoToVolCb: Float,
        val vibLfoDelay: Float, val vibLfoHz: Float, val vibLfoToPitch: Float,
        val reverbSend: Float,
    )

    fun regionsFor(key: Int, vel: Int): List<Region> = regions.filter { key in it.keyLo..it.keyHi && vel in it.velLo..it.velHi }

    companion object {
        private fun tcSec(tc: Float): Float = if (tc <= -12000f) 0f else 2.0.pow(tc / 1200.0).toFloat()
        private fun centsHz(c: Float): Float = (8.176 * 2.0.pow(c / 1200.0)).toFloat()

        /**
         * Lee un instrumento «PSF2». Las muestras están en un banco común (muestras.pcm, PCM de 16 bits) que comparten
         * todos los instrumentos; [loadPcm] devuelve [len] muestras a partir de la posición [offset] de ese banco.
         */
        fun read(bytes: ByteArray, loadPcm: (offset: Int, len: Int) -> ShortArray): SampleBank {
            val b = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            val magic = ByteArray(4).also { b.get(it) }
            require(String(magic) == "PSF2") { "No es un instrumento PSF2" }
            val nf = b.short.toInt() and 0xFFFF
            val nr = b.short.toInt() and 0xFFFF
            val ns = b.int
            val table = IntArray(ns * 2) { b.int }
            // Copia local de las muestras que usa este instrumento, una detrás de otra
            val localBase = IntArray(ns)
            var total = 0
            for (i in 0 until ns) { localBase[i] = total; total += table[2 * i + 1] + 8 }
            val pcm = ShortArray(total)
            for (i in 0 until ns) { val chunk = loadPcm(table[2 * i], table[2 * i + 1]); System.arraycopy(chunk, 0, pcm, localBase[i], chunk.size) }
            val regions = ArrayList<Region>(nr)
            repeat(nr) {
                val u = IntArray(8) { b.get().toInt() and 0xFF }
                val base = localBase[b.int]
                val start = base + b.int; val end = base + b.int; val ls = base + b.int; val le = base + b.int; val rate = b.int
                val f = FloatArray(nf) { b.float }
                // Orden de FLOATS en extract.py:
                // 0 atten,1 coarse,2 fine,3 scaleTuning,4 pan,5 fc,6 q, 7..14 volenv(delay,att,hold,dec,sus,rel,key2hold,key2dec),
                // 15..22 modenv(delay,att,hold,dec,sus,rel,key2hold,key2dec), 23 modEnvToPitch, 24 modEnvToFc,
                // 25 modLfoDelay, 26 modLfoFreq, 27 modLfoToPitch, 28 modLfoToFc, 29 modLfoToVol, 30 vibDelay, 31 vibFreq, 32 vibToPitch, 33 reverb
                regions += Region(
                    u[0], u[1], u[2], u[3], u[4], u[5], start, end, ls, le, rate,
                    f[0], f[1] * 100 + f[2], f[3], (f[4] / 500f).coerceIn(-1f, 1f), f[5], f[6],
                    tcSec(f[7]), tcSec(f[8]), tcSec(f[9]), tcSec(f[10]), f[11].coerceIn(0f, 1440f), tcSec(f[12]),
                    f[13], f[14],
                    tcSec(f[15]), tcSec(f[16]), tcSec(f[17]), tcSec(f[18]), (1f - f[19] / 1000f).coerceIn(0f, 1f), tcSec(f[20]),
                    f[21], f[22],
                    f[23], f[24],
                    tcSec(f[25]), centsHz(f[26]), f[27], f[28], f[29], tcSec(f[30]), centsHz(f[31]), f[32],
                    (f[33] / 1000f).coerceIn(0f, 1f),
                )
            }
            return SampleBank(regions, pcm)
        }
    }
}
