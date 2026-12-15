package com.pianopro.core

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Lee trozos del banco común de muestras (muestras.pcm) en los tests. */
object Pcm {
    fun loader(f: File): (Int, Int) -> ShortArray = { off, len ->
        RandomAccessFile(f, "r").use { raf ->
            val bytes = ByteArray(len * 2)
            raf.seek(off.toLong() * 2); raf.readFully(bytes)
            ShortArray(len).also { ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(it) }
        }
    }
}
