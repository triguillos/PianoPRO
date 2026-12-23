package com.pianopro.app.audio

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import com.pianopro.app.debug.DebugLog
import com.pianopro.core.audio.PianoBank
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteOrder
import java.nio.channels.FileChannel

/**
 * Prepara las grabaciones del piano. En el APK van comprimidas (assets/piano/piano.ogg, unos 7 MB); la primera vez se
 * descomprimen a un fichero de la caché (unos 115 MB), que luego se usa mapeado en memoria sin ocupar la de la app.
 * Si Android vacía la caché, se vuelve a preparar sola en el siguiente arranque.
 */
object PianoSamples {
    private const val DIR = "piano"
    private const val MARGIN = 150L * 1024 * 1024

    fun prepare(ctx: Context, synth: Synth) {
        Thread({
            runCatching {
                val t0 = System.nanoTime()
                val index = ctx.assets.open("piano/piano.txt").use { it.readBytes().decodeToString() }
                val dir = File(ctx.cacheDir, DIR).apply { mkdirs() }
                val size = ctx.assets.openFd("piano/piano.ogg").use { it.length }
                val file = File(dir, "piano-$size.pcm")       // otra versión de las grabaciones = otro fichero
                dir.listFiles()?.forEach { if (it != file) it.delete() }
                val bank = file.takeIf { it.exists() }?.let { f ->
                    runCatching { open(index, f) }.onFailure { DebugLog.log("audio", "Piano guardado no válido, se rehace: $it"); f.delete() }.getOrNull()
                } ?: run {
                    val bytes = PianoBank.header(index).frames * 4L
                    check(dir.usableSpace > bytes + MARGIN) { "poco espacio libre (${dir.usableSpace / 1_000_000} MB)" }
                    val tmp = File(dir, "nuevo.tmp")
                    try {
                        decode(ctx, tmp)
                        check(tmp.renameTo(file)) { "no se pudo guardar" }
                    } finally { tmp.delete() }
                    open(index, file)
                }
                synth.setPiano(bank)
                DebugLog.log("audio", "Piano listo en ${(System.nanoTime() - t0) / 1_000_000} ms")
            }.onFailure { DebugLog.log("audio", "Sin grabaciones de piano, se usa el sonido sencillo: $it") }
        }, "PianoPRO-piano").apply { isDaemon = true; start() }
    }

    private fun open(index: String, f: File): PianoBank = RandomAccessFile(f, "r").use { raf ->
        val map = raf.channel.map(FileChannel.MapMode.READ_ONLY, 0, raf.length())
        map.load()
        PianoBank.read(index, map.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer())
    }

    /** Descomprime piano.ogg a PCM de 16 bits estéreo. */
    private fun decode(ctx: Context, out: File) {
        val ex = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            ctx.assets.openFd("piano/piano.ogg").use { ex.setDataSource(it.fileDescriptor, it.startOffset, it.length) }
            val track = (0 until ex.trackCount).first { ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME)!!.startsWith("audio/") }
            ex.selectTrack(track)
            val format = ex.getTrackFormat(track)
            val c = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!).also { codec = it }
            c.configure(format, null, null, 0)
            c.start()
            RandomAccessFile(out, "rw").use { raf ->
                raf.setLength(0)
                val ch = raf.channel
                val info = MediaCodec.BufferInfo()
                var inputDone = false
                var last = System.nanoTime()
                while (true) {
                    if (!inputDone) {
                        val i = c.dequeueInputBuffer(2_000)
                        if (i >= 0) {
                            val n = ex.readSampleData(c.getInputBuffer(i)!!, 0)
                            if (n < 0) { c.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); inputDone = true }
                            else { c.queueInputBuffer(i, 0, n, ex.sampleTime, 0); ex.advance() }
                        }
                    }
                    val o = c.dequeueOutputBuffer(info, 2_000)
                    if (o >= 0) {
                        last = System.nanoTime()
                        if (info.size > 0) {
                            val b = c.getOutputBuffer(o)!!
                            b.position(info.offset); b.limit(info.offset + info.size)
                            while (b.hasRemaining()) ch.write(b)
                        }
                        c.releaseOutputBuffer(o, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                    } else if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        val f = c.outputFormat
                        check(f.getInteger(MediaFormat.KEY_CHANNEL_COUNT) == 2) { "el piano no sale en estéreo" }
                    }
                    check(System.nanoTime() - last < 10_000_000_000L) { "el descodificador no responde" }
                }
            }
        } finally {
            runCatching { codec?.stop() }; runCatching { codec?.release() }
            ex.release()
        }
    }
}
