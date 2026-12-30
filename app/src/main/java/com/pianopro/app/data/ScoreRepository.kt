package com.pianopro.app.data

import android.content.Context
import com.pianopro.core.curriculum.Piece
import com.pianopro.core.curriculum.PieceSource
import com.pianopro.core.midi.MidiFileReader
import com.pianopro.core.model.Score
import com.pianopro.core.musicxml.MusicXmlReader
import com.pianopro.core.notation.SongBook
import com.pianopro.core.technique.TechniqueGenerator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** Obtiene la partitura (en notas) de cualquier pieza: descarga de Mutopia, genera ejercicios o lee ficheros importados. */
class ScoreRepository(private val ctx: Context) {
    private val cacheDir = File(ctx.filesDir, "mutopia").apply { mkdirs() }
    private val memo = java.util.concurrent.ConcurrentHashMap<String, Score>()

    /** [keep] = false: no la guarda en memoria (para mirar muchas seguidas). */
    suspend fun load(piece: Piece, keep: Boolean = true): Score = withContext(Dispatchers.IO) {
        memo[piece.id]?.let { return@withContext it }
        val s = when (val src = piece.source) {
            is PieceSource.Cancion -> SongBook.build(src.songId, src.arrangement, src.transpose)
            is PieceSource.AMedida -> src.build().score
            is PieceSource.Tecnica -> TechniqueGenerator.build(src.spec)
            is PieceSource.Escrita -> com.pianopro.core.notation.WrittenPiece.build(src.spec, piece.title)
            is PieceSource.Oido -> throw IllegalStateException("Los ejercicios de oído no tienen partitura")
            is PieceSource.Pop -> src.spec.funFile?.let { file ->
                // Canción importada: melodía y cifrado sacados del fichero (el cifrado revisado viene en la especificación)
                val orig = parseFile(File(File(ctx.filesDir, "fun"), file).readBytes(), file, piece.title)
                val ex = com.pianopro.core.notation.SongExtractor.extract(orig)
                val chords = src.spec.chords.ifBlank { ex.chords }.let { if (src.spec.simple) com.pianopro.core.notation.SongExtractor.simplify(it) else it }
                com.pianopro.core.notation.PopArranger.buildWith(src.spec, piece.title, ex.melody, ex.beatsPerBar, chords, ex.tempo,
                    src.spec.transpose.let { t -> if (t == 0) ex.keyFifths else com.pianopro.core.progress.KnownChords.fifths(ex.keyFifths, t, com.pianopro.core.progress.KnownChords.of(chords).map { it.up(t) }) })
            } ?: com.pianopro.core.notation.PopArranger.build(src.spec, piece.title)
            is PieceSource.Mutopia -> {
                val f = File(cacheDir, "${src.id}.mid")
                if (!f.exists() || f.length() < 20) download(src.midUrl, f)
                MidiFileReader.read(f.readBytes(), piece.title)
            }
            is PieceSource.Repertorio -> {
                src.apply(MidiFileReader.read(ctx.assets.open(src.assetPath).use { it.readBytes() }, piece.title))
            }
            is PieceSource.Importada -> {
                val f = File(File(ctx.filesDir, "fun"), src.fileName)
                parseFile(f.readBytes(), src.fileName, piece.title)
            }
        }.copy(title = piece.title)
        if (keep) memo[piece.id] = s
        s
    }

    /** Olvida las partituras ya generadas cuyo id empieza por [prefix] (p. ej. al cambiar el cifrado de una canción). */
    fun forget(prefix: String) { memo.keys.removeAll { it.startsWith(prefix) } }

    /** Una obra entera de las incluidas en la app, por su fichero, sin guardarla en memoria. */
    fun repertoire(file: String): Score = MidiFileReader.read(ctx.assets.open("repertorio/$file").use { it.readBytes() }, file)

    fun isCached(piece: Piece): Boolean = when (val s = piece.source) {
        is PieceSource.Mutopia -> File(cacheDir, "${s.id}.mid").exists()
        else -> true
    }

    /** Tempo objetivo: el del MIDI, limitado por el máximo del programa para este nivel. */
    fun targetTempo(piece: Piece, score: Score): Double = piece.maxTempo?.let { minOf(it, score.baseTempo) } ?: score.baseTempo

    private fun download(url: String, dest: File) {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 15000; c.readTimeout = 20000
        c.setRequestProperty("User-Agent", "PianoPRO/0.1 (Android)")
        try {
            if (c.responseCode != 200) throw java.io.IOException("Error ${c.responseCode} al descargar la partitura")
            val bytes = c.inputStream.use { it.readBytes() }
            dest.writeBytes(bytes)
        } finally { c.disconnect() }
    }

    companion object {
        /** Lee MIDI o MusicXML (.xml, .musicxml, .mxl) según el contenido. */
        fun parseFile(bytes: ByteArray, fileName: String, title: String): Score {
            val head = String(bytes, 0, minOf(4, bytes.size), Charsets.ISO_8859_1)
            return when {
                head == "MThd" || head == "RIFF" -> MidiFileReader.read(bytes, title)
                com.pianopro.core.musicxml.MscxReader.looksLikeMuseScore(bytes) -> com.pianopro.core.musicxml.MscxReader.read(bytes, title)
                head.startsWith("PK") || head.startsWith("<") || head.startsWith("﻿") || fileName.endsWith("xml") -> MusicXmlReader.read(bytes, title)
                else -> throw IllegalArgumentException("Formato no reconocido. Usa un fichero MIDI (.mid), MusicXML (.musicxml, .mxl) o de MuseScore (.mscz).")
            }
        }
    }
}
