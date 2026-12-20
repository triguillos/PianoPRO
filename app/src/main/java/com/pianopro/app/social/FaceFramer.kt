package com.pianopro.app.social

import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import org.webrtc.VideoFrame
import org.webrtc.VideoProcessor
import org.webrtc.VideoSink
import java.nio.ByteBuffer

/**
 * Encuadre automático de la cámara en la videollamada: busca la cara unas 6 veces por segundo y recorta
 * la imagen para que salga centrada y a buen tamaño, aunque estés sentado al piano un poco de lado.
 * El movimiento del encuadre es suave, para que no dé saltos. Si deja de verse la cara, vuelve poco a poco a la imagen completa.
 * Lo que se recorta es lo que se envía: el otro te ve encuadrado, y tú te ves igual en tu ventanita.
 */
class FaceFramer : VideoProcessor {
    @Volatile var enabled = true

    private var sink: VideoSink? = null
    private val detector = FaceDetection.getClient(
        FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
            .setMinFaceSize(0.08f)
            .build())
    @Volatile private var busy = false
    @Volatile private var closed = false
    private var frameNo = 0

    // Encuadre deseado y actual, en fracciones de la imagen de la cámara (centro x, centro y, tamaño del recorte)
    @Volatile private var tx = 0.5f; @Volatile private var ty = 0.5f; @Volatile private var tz = 1f
    private var cx = 0.5f; private var cy = 0.5f; private var cz = 1f
    @Volatile private var lastFaceMs = 0L

    override fun setSink(s: VideoSink?) { sink = s }
    override fun onCapturerStarted(success: Boolean) {}
    override fun onCapturerStopped() {}

    override fun onFrameCaptured(frame: VideoFrame) {
        frame(frame, sink ?: return)
    }

    /** Encuadra [frame] y lo pasa a [out] (el fotograma original no se libera aquí). */
    fun frame(frame: VideoFrame, out: VideoSink) {
        if (closed) return
        val buf = frame.buffer
        val w = buf.width; val h = buf.height
        if (enabled && !busy && frameNo++ % 4 == 0) detect(frame)
        if (!enabled || System.currentTimeMillis() - lastFaceMs > 2500) { tx = 0.5f; ty = 0.5f; tz = 1f }
        // Acercarse al encuadre deseado poco a poco
        cx += (tx - cx) * 0.10f; cy += (ty - cy) * 0.10f; cz += (tz - cz) * 0.08f
        if (cz > 0.985f && kotlin.math.abs(cx - 0.5f) < 0.01f && kotlin.math.abs(cy - 0.5f) < 0.01f) { out.onFrame(frame); return }
        val cw = ((w * cz).toInt() and 1.inv()).coerceIn(2, w)
        val ch = ((h * cz).toInt() and 1.inv()).coerceIn(2, h)
        val x = ((cx * w - cw / 2f).toInt().coerceIn(0, w - cw)) and 1.inv()
        val y = ((cy * h - ch / 2f).toInt().coerceIn(0, h - ch)) and 1.inv()
        val cropped = buf.cropAndScale(x, y, cw, ch, w, h)
        val f = VideoFrame(cropped, frame.rotation, frame.timestampNs)
        out.onFrame(f)
        f.release()
    }

    /** Busca la cara en una copia reducida del fotograma (el resultado llega un poco después, en otro hilo). */
    private fun detect(frame: VideoFrame) {
        if (closed) return
        busy = true
        val small = runCatching { frame.buffer.cropAndScale(0, 0, frame.buffer.width, frame.buffer.height, frame.buffer.width / 2, frame.buffer.height / 2) }.getOrNull()
        val i420 = small?.toI420()
        small?.release()
        if (i420 == null) { busy = false; return }
        val dw = i420.width; val dh = i420.height
        val nv21 = toNv21(i420)
        i420.release()
        val rot = frame.rotation
        runCatching {
            detector.process(InputImage.fromByteArray(nv21, dw, dh, rot, InputImage.IMAGE_FORMAT_NV21))
                .addOnSuccessListener { faces ->
                    val face = faces.maxByOrNull { it.boundingBox.width() * it.boundingBox.height() } ?: return@addOnSuccessListener
                    // Coordenadas de la imagen «derecha» (girada) → fracciones de la imagen tal cual sale de la cámara
                    val uw = if (rot % 180 == 0) dw else dh
                    val uh = if (rot % 180 == 0) dh else dw
                    val b = face.boundingBox
                    val ux = b.exactCenterX() / uw; val uy = b.exactCenterY() / uh
                    val (bx, by) = when (rot) {
                        90 -> uy to 1 - ux
                        180 -> 1 - ux to 1 - uy
                        270 -> 1 - uy to ux
                        else -> ux to uy
                    }
                    // La cara ocupa ~40 % del alto de lo que se ve
                    val faceFrac = b.height().toFloat() / uh
                    tz = (faceFrac / 0.40f).coerceIn(0.40f, 1f)
                    tx = bx.coerceIn(0f, 1f); ty = by.coerceIn(0f, 1f)
                    lastFaceMs = System.currentTimeMillis()
                }
                .addOnCompleteListener { busy = false }
        }.onFailure { busy = false }
    }

    fun close() { closed = true; runCatching { detector.close() } }

    /**
     * Visor que centra la cara del vídeo que llega del otro antes de pintarlo en [target] (la vista grande o la ventanita).
     * Si su móvil ya le encuadra, aquí apenas se nota; si no (versión antigua, encuadre apagado), lo hace este.
     */
    class Sink(private val target: VideoSink) : VideoSink {
        private val framer = FaceFramer()
        @Volatile var on = true
        override fun onFrame(frame: VideoFrame) {
            if (on) runCatching { framer.frame(frame, target) }.onFailure { target.onFrame(frame) }
            else target.onFrame(frame)
        }
        fun close() = framer.close()
    }

    private fun toNv21(b: VideoFrame.I420Buffer): ByteArray {
        val w = b.width; val h = b.height
        val out = ByteArray(w * h + 2 * ((w + 1) / 2) * ((h + 1) / 2))
        copyPlane(b.dataY, b.strideY, w, h, out, 0, w, 1)
        // NV21: después del brillo, V y U intercalados
        val cw = (w + 1) / 2; val ch = (h + 1) / 2
        copyPlane(b.dataV, b.strideV, cw, ch, out, w * h, w, 2)
        copyPlane(b.dataU, b.strideU, cw, ch, out, w * h + 1, w, 2)
        return out
    }

    private fun copyPlane(src: ByteBuffer, stride: Int, w: Int, h: Int, dst: ByteArray, off: Int, dstStride: Int, step: Int) {
        val row = ByteArray(w)
        for (y in 0 until h) {
            src.position(y * stride); src.get(row, 0, w)
            var d = off + y * dstStride
            if (step == 1) { System.arraycopy(row, 0, dst, d, w) }
            else for (x in 0 until w) { dst[d] = row[x]; d += 2 }
        }
    }
}
