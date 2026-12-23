package com.pianopro.core

import com.pianopro.core.midi.MidiFileReader
import com.pianopro.core.model.Hand
import com.pianopro.core.model.ScoreNote
import com.pianopro.core.musicxml.MusicXmlWriter
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Armadura de los MIDI que no la traen escrita. */
class KeyEstimateTest {
    /** «Himno a la alegría» en Do con acordes de Do y Sol: por los perfiles solos salía en Sol, con un becuadro en cada Fa. */
    @Test fun himnoEnDoNoSaleEnSol() {
        val a = listOf(64, 64, 65, 67, 67, 65, 64, 62, 60, 60, 62, 64)
        val notes = ArrayList<ScoreNote>(); var b = 0.0
        fun n(p: Int, d: Double) { notes += ScoreNote(p, b, d, 76, Hand.RIGHT); b += d }
        fun line(x: Int, y: Int) { a.forEach { n(it, 1.0) }; n(x, 1.5); n(y, 0.5); n(y, 2.0) }
        line(64, 62); line(62, 60)
        listOf(62 to 1.0, 62 to 1.0, 64 to 1.0, 60 to 1.0, 62 to 1.0, 64 to .5, 65 to .5, 64 to 1.0, 60 to 1.0, 62 to 1.0, 64 to .5, 65 to .5, 64 to 1.0, 62 to 1.0, 60 to 1.0, 62 to 1.0, 55 to 2.0).forEach { (p, d) -> n(p, d) }
        line(62, 60)
        listOf(0, 1, 0, 1, 0, 1, 0, 0, 1, 0, 1, 1, 0, 1, 0, 0).forEachIndexed { i, g -> (if (g == 0) listOf(48, 52, 55) else listOf(47, 50, 55)).forEach { notes += ScoreNote(it, i * 4.0, 4.0, 60, Hand.LEFT) } }
        for (t in -5..6) {
            val want = mapOf(0 to 0, 7 to 1, 2 to 2, 9 to 3, 4 to 4, 11 to 5, 6 to 6, 5 to -1, 10 to -2, 3 to -3, 8 to -4, 1 to -5)[(t + 12) % 12]
            assertEquals(want, MusicXmlWriter.estimateKey(notes.map { it.copy(pitch = it.pitch + t) }), "transportado $t")
        }
    }

    /** Repertorio con la armadura escrita: la estimada debe coincidir casi siempre (las obras que modulan mucho pueden variar). */
    @Test fun aciertaElRepertorio() {
        val dir = File("../app/src/main/assets/repertorio")
        val scores = dir.walk().filter { it.extension == "mid" }.mapNotNull { f -> runCatching { MidiFileReader.read(f.readBytes(), f.nameWithoutExtension) }.getOrNull() }
            .filter { it.keyFifths != null && it.keyFifths != 0 }.toList()

        assertTrue(scores.count { MusicXmlWriter.estimateKey(it.notes) == it.keyFifths } >= scores.size * 0.8)
    }
}
