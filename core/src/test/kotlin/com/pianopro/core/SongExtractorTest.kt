package com.pianopro.core

import com.pianopro.core.midi.MidiFileReader
import com.pianopro.core.musicxml.MusicXmlWriter
import com.pianopro.core.notation.PopArranger
import com.pianopro.core.notation.PopSongs
import com.pianopro.core.notation.PopSpec
import com.pianopro.core.notation.PopStyle
import com.pianopro.core.notation.PopTexture
import com.pianopro.core.notation.SongBook
import com.pianopro.core.notation.SongExtractor
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

class SongExtractorTest {
    /** Canción completa (melodía + acompañamiento) → el extractor debe recuperar casi todo el cifrado original. */
    @Test fun recoversChordsOfKnownSongs() {
        val ids = PopSongs.songs.map { it.id } + SongBook.songs.map { it.id }
        var hits = 0; var total = 0
        for (id in ids) {
            val song = PopSongs.song(id) ?: continue
            val style = if (song.beatsPerMeasure == 3) PopStyle.VALS else PopStyle.NEGRAS
            val score = runCatching { PopArranger.build(PopSpec(style, PopTexture.MELODIA, songId = id, band = false)) }.getOrNull() ?: continue
            val ex = SongExtractor.extract(score)
            val want = PopArranger.parseProgression(song.chords).map { it.joinToString(" ") }
            val got = PopArranger.parseProgression(SongExtractor.simplify(ex.chords)).map { it.joinToString(" ") }
            val wantS = PopArranger.parseProgression(SongExtractor.simplify(song.chords)).map { it.joinToString(" ") }
            var h = 0
            for (i in wantS.indices) if (got.getOrNull(i) == wantS[i]) h++
            hits += h; total += wantS.size
            println("$id ${ex.keyName} $h/${wantS.size}\n  quiere: ${want.joinToString(" | ")}\n  saca:   ${got.joinToString(" | ")}")
        }
        val rate = hits.toDouble() / total
        println("Acierto: $hits/$total = ${"%.2f".format(rate)}")
        assertTrue(rate > 0.8, "acierto bajo: $rate")
    }

    /** MIDIs reales del repertorio: no falla y se puede arreglar en todos los estilos. */
    @Test fun realMidisBuild() {
        val dir = File("../app/src/main/assets/repertorio")
        val files = dir.listFiles { f -> f.name.endsWith(".mid") }!!.sortedBy { it.name }.take(25)
        val out = File("build/mysong-xml").apply { mkdirs() }
        for (f in files) {
            val score = MidiFileReader.read(f.readBytes(), f.nameWithoutExtension)
            val ex = SongExtractor.extract(score)
            for (t in PopTexture.entries) for (st in listOf(PopStyle.BLOQUES, PopStyle.CORCHEAS, PopStyle.BALADA)) {
                val s = PopArranger.buildWith(PopSpec(st, t), f.nameWithoutExtension, ex.melody, ex.beatsPerBar, ex.chords, ex.tempo, ex.keyFifths)
                assertTrue(s.notes.isNotEmpty(), f.name)
                val xml = MusicXmlWriter.write(s)
                if (t == PopTexture.MELODIA && st == PopStyle.BLOQUES) File(out, f.nameWithoutExtension + ".musicxml").writeText(xml)
            }
            println("${f.name}: ${ex.keyName}, ${ex.beatsPerBar}/4, ${ex.melody.size} notas · ${ex.chords.take(90)}")
        }
    }
}
