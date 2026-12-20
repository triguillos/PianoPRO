package com.pianopro.app.social

import android.content.Context
import com.pianopro.core.voice.DtlnModel
import com.pianopro.core.voice.VoiceDenoiser
import org.tensorflow.lite.Interpreter
import org.webrtc.ExternalAudioProcessingFactory
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Red DTLN (dos modelos pequeños, licencia MIT, en assets/dtln) que separa la voz de lo demás.
 * Se ejecuta en el hilo de audio de la llamada, nunca en el de las notas MIDI ni en el del metrónomo.
 */
private class TfliteDtln(ctx: Context) : DtlnModel {
    private val opts = Interpreter.Options().setNumThreads(1)
    private val m1 = Interpreter(asset(ctx, "dtln/model_1.tflite"), opts)
    private val m2 = Interpreter(asset(ctx, "dtln/model_2.tflite"), opts)
    private val magIn = Array(1) { Array(1) { FloatArray(257) } }
    private val maskOut = Array(1) { Array(1) { FloatArray(257) } }
    private val blockIn = Array(1) { Array(1) { FloatArray(512) } }
    private val blockOut = Array(1) { Array(1) { FloatArray(512) } }
    private var s1 = newState(); private var s1o = newState()
    private var s2 = newState(); private var s2o = newState()

    override fun mask(mag: FloatArray, mask: FloatArray) {
        System.arraycopy(mag, 0, magIn[0][0], 0, 257)
        m1.runForMultipleInputsOutputs(arrayOf<Any>(magIn, s1), mapOf<Int, Any>(0 to maskOut, 1 to s1o))
        System.arraycopy(maskOut[0][0], 0, mask, 0, 257)
        val t = s1; s1 = s1o; s1o = t
    }

    override fun block(input: FloatArray, out: FloatArray) {
        System.arraycopy(input, 0, blockIn[0][0], 0, 512)
        m2.runForMultipleInputsOutputs(arrayOf<Any>(blockIn, s2), mapOf<Int, Any>(0 to blockOut, 1 to s2o))
        System.arraycopy(blockOut[0][0], 0, out, 0, 512)
        val t = s2; s2 = s2o; s2o = t
    }

    override fun reset() { s1 = newState(); s2 = newState() }

    fun close() { runCatching { m1.close() }; runCatching { m2.close() } }

    companion object {
        fun newState() = Array(1) { Array(2) { Array(128) { FloatArray(2) } } }
        fun asset(ctx: Context, name: String): ByteBuffer {
            val bytes = ctx.assets.open(name).use { it.readBytes() }
            return ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder()).apply { put(bytes); rewind() }
        }
    }
}

/**
 * Filtro de voz de la llamada, enganchado al final del procesado del micro de WebRTC (después de su cancelación de eco
 * y de ruido). Solo hay uno para toda la app: la llamada en curso lo enciende o lo apaga.
 *
 * Si el aparato no da abasto (cada trozo de 10 ms tarda demasiado en limpiarse), se aparta solo y la voz sigue sin filtro,
 * para no entrecortar la llamada.
 */
object VoiceFilter : ExternalAudioProcessingFactory.AudioProcessing {
    /** El filtro está puesto (lo decide el botón). */
    @Volatile var enabled = true
        set(v) { if (v && !field) needsReset = true; field = v }
    /** Se ha apartado porque iba demasiado lento en este aparato. */
    @Volatile var tooSlow = false; private set
    /** La red está cargada y lista. */
    @Volatile var ready = false; private set
    /** No se ha podido cargar la red o enganchar el filtro en este aparato. */
    @Volatile var failed = false; private set
    /** Lo que ha tardado de media cada trozo de 10 ms, en ms. */
    @Volatile var avgMs = 0.0; private set

    private var factory: ExternalAudioProcessingFactory? = null
    private var model: TfliteDtln? = null
    @Volatile private var denoiser: VoiceDenoiser? = null
    @Volatile private var needsReset = false
    private var buf = FloatArray(480)
    private var peak = 0f
    private var peakAge = 0
    private var unitScale = false
    private var slowCount = 0

    /**
     * El procesado de audio para la llamada (hay que pasarlo al crear la conexión). Se crea una sola vez:
     * la librería lo comparte y no se puede rehacer sin riesgo.
     */
    @Synchronized
    fun audioProcessingFactory(): ExternalAudioProcessingFactory? {
        factory?.let { return it }
        return runCatching { ExternalAudioProcessingFactory().also { it.setCapturePostProcessing(this) } }
            .onFailure { failed = true }
            .getOrNull().also { factory = it }
    }

    /** Carga la red (unos milisegundos; mejor fuera del hilo de la pantalla). */
    @Synchronized
    fun load(ctx: Context) {
        if (model != null) return
        runCatching {
            val m = TfliteDtln(ctx.applicationContext)
            model = m
            denoiser = VoiceDenoiser(m).also { it.configure(48000) }
            ready = true
        }.onFailure { failed = true }
    }

    /** Al empezar cada llamada: sin memoria de la anterior y con una nueva oportunidad si antes fue lento. */
    fun newCall() { tooSlow = false; slowCount = 0; avgMs = 0.0; needsReset = true }

    override fun initialize(sampleRateHz: Int, numChannels: Int) { needsReset = true }
    override fun reset(newRate: Int) { needsReset = true }

    override fun process(numBands: Int, numFrames: Int, buffer: ByteBuffer) {
        val d = denoiser ?: return
        if (!enabled || tooSlow) return
        val t0 = System.nanoTime()
        val fb = buffer.order(ByteOrder.nativeOrder()).asFloatBuffer()
        val n = minOf(numFrames, fb.capacity())
        if (n <= 0) return
        val rate = numFrames * 100
        if (d.rate != rate) d.configure(rate)
        else if (needsReset) d.reset()
        needsReset = false
        if (buf.size < n) buf = FloatArray(n)
        fb.position(0); fb.get(buf, 0, n)
        // Escala de las muestras: normalmente de 16 bits (hasta 32768); si en 2 s nada pasa de 2, es que ya vienen de -1 a 1
        var p = 0f
        for (i in 0 until n) { val a = kotlin.math.abs(buf[i]); if (a > p) p = a }
        if (p > peak) peak = p
        if (++peakAge >= 200) { unitScale = peak in 0.0001f..2f; peak = 0f; peakAge = 0 }
        d.process(buf, n, if (unitScale) 1f else 1f / 32768f)
        fb.position(0); fb.put(buf, 0, n)
        val ms = (System.nanoTime() - t0) / 1e6
        avgMs = avgMs * 0.98 + ms * 0.02
        // Más de 7 ms de media por cada 10 ms de audio: el aparato no llega; se aparta para no entrecortar la voz
        if (avgMs > 7.0) { if (++slowCount > 100) tooSlow = true } else slowCount = 0
    }
}
