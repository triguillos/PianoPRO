package com.pianopro.core.voice

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Los dos pasos de una red DTLN (Westhausen y Meyer, 2020) para limpiar voz a 16 kHz:
 * primero una máscara sobre el espectro de un bloque de 512 muestras y luego un retoque del bloque ya en el tiempo.
 * Cada paso guarda su propia memoria entre bloques.
 */
interface DtlnModel {
    /** [mag] 257 magnitudes del bloque → [mask] 257 factores (0 = quitar, 1 = dejar). */
    fun mask(mag: FloatArray, mask: FloatArray)
    /** [input] bloque de 512 muestras ya enmascarado → [out] bloque limpio. */
    fun block(input: FloatArray, out: FloatArray)
    /** Olvida lo oído (memoria de la red a cero). */
    fun reset()
}

/**
 * Filtro de voz para la llamada: deja pasar la voz y apaga lo demás (el piano que entra por el micro, ruidos).
 *
 * Trabaja a trozos de 10 ms tal como los da la llamada (a 16, 32 o 48 kHz): los pasa a 16 kHz, los limpia con la red
 * en bloques de 32 ms que avanzan de 8 en 8 ms, y los devuelve a la frecuencia original. Retrasa solo la voz,
 * unos 35 ms; las notas MIDI y el metrónomo no pasan por aquí.
 */
class VoiceDenoiser(private val model: DtlnModel) {
    private var factor = 0
    private var down: Decimator? = null
    private var up: Interpolator? = null
    private val inFifo = FloatFifo(4096)
    private val outFifo = FloatFifo(4096)
    private val inBuf = FloatArray(BLOCK)
    private val outBuf = FloatArray(BLOCK)
    private val re = FloatArray(BLOCK); private val im = FloatArray(BLOCK)
    private val mag = FloatArray(BINS); private val mask = FloatArray(BINS)
    private val est = FloatArray(BLOCK); private val cleaned = FloatArray(BLOCK)
    private var low = FloatArray(0); private var back = FloatArray(0)
    private val fft = Fft(BLOCK)
    var rate = 0; private set

    /** Frecuencia de los trozos que llegan. Si no es 16, 32 o 48 kHz el filtro no toca nada. */
    fun configure(sampleRate: Int) {
        rate = sampleRate
        factor = if (sampleRate % 16000 == 0 && sampleRate / 16000 in 1..3) sampleRate / 16000 else 0
        down = if (factor > 1) Decimator(factor) else null
        up = if (factor > 1) Interpolator(factor) else null
        reset()
    }

    fun reset() {
        model.reset()
        inFifo.clear(); outFifo.clear()
        inBuf.fill(0f); outBuf.fill(0f)
        down?.reset(); up?.reset()
        // Colchón para que nunca falte salida aunque un trozo solo complete un bloque
        outFifo.pushZeros(HOP)
    }

    /** Muestras de retraso que añade (a la frecuencia de entrada). */
    val delaySamples: Int get() = if (factor == 0) 0 else (BLOCK - HOP + HOP) * factor + (down?.delay ?: 0) + (up?.delay ?: 0)

    /**
     * Limpia [n] muestras de [buf] en el sitio. [scale] pasa las muestras a la escala de -1 a 1 que espera la red
     * (la llamada las da en escala de 16 bits: 1/32768).
     */
    fun process(buf: FloatArray, n: Int, scale: Float) {
        if (factor == 0 || n % factor != 0) return
        val m = n / factor
        if (low.size < m) { low = FloatArray(m); back = FloatArray(m) }
        if (factor == 1) for (i in 0 until n) low[i] = buf[i] * scale
        else down!!.process(buf, n, low, scale)
        inFifo.push(low, m)
        while (inFifo.size >= HOP) step()
        outFifo.pop(back, m)
        val inv = 1f / scale
        if (factor == 1) for (i in 0 until n) buf[i] = back[i] * inv
        else up!!.process(back, m, buf, inv)
    }

    private fun step() {
        System.arraycopy(inBuf, HOP, inBuf, 0, BLOCK - HOP)
        inFifo.pop(inBuf, BLOCK - HOP, HOP)
        for (i in 0 until BLOCK) { re[i] = inBuf[i]; im[i] = 0f }
        fft.transform(re, im, inverse = false)
        for (k in 0 until BINS) mag[k] = sqrt(re[k] * re[k] + im[k] * im[k])
        model.mask(mag, mask)
        // Espectro enmascarado (misma fase): basta con multiplicar el complejo por la máscara
        for (k in 0 until BINS) { re[k] *= mask[k]; im[k] *= mask[k] }
        for (k in 1 until BLOCK / 2) { re[BLOCK - k] = re[k]; im[BLOCK - k] = -im[k] }
        fft.transform(re, im, inverse = true)
        for (i in 0 until BLOCK) est[i] = re[i]
        model.block(est, cleaned)
        System.arraycopy(outBuf, HOP, outBuf, 0, BLOCK - HOP)
        java.util.Arrays.fill(outBuf, BLOCK - HOP, BLOCK, 0f)
        for (i in 0 until BLOCK) outBuf[i] += cleaned[i]
        outFifo.push(outBuf, HOP)
    }

    companion object {
        const val BLOCK = 512
        const val HOP = 128
        const val BINS = BLOCK / 2 + 1
    }
}

/** FFT compleja de tamaño potencia de 2 (radix 2, en el sitio). La inversa ya divide por n. */
class Fft(private val n: Int) {
    private val cosT = FloatArray(n / 2) { cos(2 * PI * it / n).toFloat() }
    private val sinT = FloatArray(n / 2) { sin(2 * PI * it / n).toFloat() }
    private val rev = IntArray(n).also { r ->
        val bits = Integer.numberOfTrailingZeros(n)
        for (i in 0 until n) r[i] = Integer.reverse(i) ushr (32 - bits)
    }

    fun transform(re: FloatArray, im: FloatArray, inverse: Boolean) {
        for (i in 0 until n) { val j = rev[i]; if (j > i) { var t = re[i]; re[i] = re[j]; re[j] = t; t = im[i]; im[i] = im[j]; im[j] = t } }
        val sign = if (inverse) 1f else -1f
        var len = 2
        while (len <= n) {
            val half = len / 2; val step = n / len
            var i = 0
            while (i < n) {
                for (k in 0 until half) {
                    val wr = cosT[k * step]; val wi = sign * sinT[k * step]
                    val a = i + k; val b = a + half
                    val xr = re[b] * wr - im[b] * wi
                    val xi = re[b] * wi + im[b] * wr
                    re[b] = re[a] - xr; im[b] = im[a] - xi
                    re[a] += xr; im[a] += xi
                }
                i += len
            }
            len *= 2
        }
        if (inverse) { val s = 1f / n; for (i in 0 until n) { re[i] *= s; im[i] *= s } }
    }
}

/** Paso bajo de fase lineal para cambiar de frecuencia (corte a ~7,2 kHz, por debajo de los 8 kHz de 16 kHz). */
internal fun lowpass(factor: Int): FloatArray {
    val taps = 24 * factor + 1
    val fc = 7200.0 / (16000.0 * factor)       // en ciclos por muestra a la frecuencia alta
    val mid = taps / 2
    val h = FloatArray(taps) { i ->
        val x = (i - mid).toDouble()
        val sinc = if (x == 0.0) 2 * fc else sin(2 * PI * fc * x) / (PI * x)
        val w = 0.42 - 0.5 * cos(2 * PI * i / (taps - 1)) + 0.08 * cos(4 * PI * i / (taps - 1))   // Blackman
        (sinc * w).toFloat()
    }
    val sum = h.sum(); for (i in h.indices) h[i] /= sum
    return h
}

/** De la frecuencia alta a 16 kHz. */
internal class Decimator(private val factor: Int) {
    private val h = lowpass(factor)
    private val hist = FloatArray(h.size + 4096)
    private var filled = 0
    val delay get() = h.size / 2

    fun reset() { hist.fill(0f); filled = 0 }

    fun process(x: FloatArray, n: Int, out: FloatArray, scale: Float) {
        // hist guarda las últimas h.size-1 muestras más las nuevas
        val keep = h.size - 1
        System.arraycopy(hist, filled, hist, 0, keep)
        for (i in 0 until n) hist[keep + i] = x[i] * scale
        filled = n
        var o = 0
        var i = factor - 1
        while (i < n) {
            var acc = 0f
            val end = keep + i
            for (k in h.indices) acc += h[k] * hist[end - k]
            out[o++] = acc
            i += factor
        }
    }
}

/** De 16 kHz a la frecuencia alta. */
internal class Interpolator(private val factor: Int) {
    private val h = lowpass(factor)
    private val taps = (h.size + factor - 1) / factor
    private val hist = FloatArray(taps + 4096)
    private var filled = 0
    val delay get() = h.size / 2

    fun reset() { hist.fill(0f); filled = 0 }

    fun process(x: FloatArray, m: Int, out: FloatArray, scale: Float) {
        val keep = taps - 1
        System.arraycopy(hist, filled, hist, 0, keep)
        System.arraycopy(x, 0, hist, keep, m)
        filled = m
        val g = factor * scale
        for (j in 0 until m) {
            val end = keep + j
            for (p in 0 until factor) {
                var acc = 0f
                var k = 0
                while (true) {
                    val hi = k * factor + p
                    if (hi >= h.size) break
                    acc += h[hi] * hist[end - k]
                    k++
                }
                out[j * factor + p] = acc * g
            }
        }
    }
}

/** Cola circular de muestras. */
internal class FloatFifo(cap: Int) {
    private val a = FloatArray(cap)
    private var head = 0
    var size = 0; private set

    fun clear() { head = 0; size = 0 }

    fun push(x: FloatArray, n: Int) {
        for (i in 0 until n) {
            if (size == a.size) { head = (head + 1) % a.size; size-- }   // lleno: se pierde lo más viejo
            a[(head + size) % a.size] = x[i]; size++
        }
    }

    fun pushZeros(n: Int) { repeat(n) { if (size < a.size) { a[(head + size) % a.size] = 0f; size++ } } }

    /** Saca [n] muestras a [dst] desde [off]; si faltan, rellena con silencio. */
    fun pop(dst: FloatArray, off: Int, n: Int) {
        for (i in 0 until n) {
            if (size > 0) { dst[off + i] = a[head]; head = (head + 1) % a.size; size-- } else dst[off + i] = 0f
        }
    }

    fun pop(dst: FloatArray, n: Int) = pop(dst, 0, n)
}
