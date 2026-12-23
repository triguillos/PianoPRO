package com.pianopro.core

import com.pianopro.core.compose.MidiWriter
import com.pianopro.core.midi.MidiFileReader
import com.pianopro.core.model.Hand
import com.pianopro.core.model.KeyChange
import com.pianopro.core.model.Score
import com.pianopro.core.model.ScoreNote
import com.pianopro.core.musicxml.KeyPlan
import com.pianopro.core.musicxml.MusicXmlReader
import com.pianopro.core.musicxml.MusicXmlWriter
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Armaduras de la partitura: las escritas, con sus cambios, y las deducidas por tramos. */
class KeyPlanTest {
    /** [bars] compases de escala y acordes I-IV-V-I en la mayor de tónica [tonic]. */
    private fun music(tonic: Int, bars: Int, from: Double): List<ScoreNote> = (0 until bars).flatMap { b ->
        val t = from + b * 4; val root = listOf(0, 5, 7, 0)[b % 4]
        listOf(0, 2, 4, 5, 7, 9, 11, 12).let { s -> if (b % 2 == 0) s else s.reversed() }.mapIndexed { i, d -> ScoreNote(60 + tonic + d, t + i * 0.5, 0.5, 80, Hand.RIGHT) } +
            listOf(0, 4, 7).map { ScoreNote(36 + tonic + root + it, t, 4.0, 60, Hand.LEFT) }
    }
    private fun fifths(xml: String) = Regex("<fifths>(-?\\d+)</fifths>").findAll(xml).map { it.groupValues[1].toInt() }.toList()
    private fun alters(xml: String) = Regex("<alter>").findAll(xml).count()

    @Test fun escribeLosCambiosQueTraeElMidi() {
        val s = Score("x", music(0, 4, 0.0) + music(4, 4, 16.0) + music(8, 4, 32.0), keyFifths = 0, keys = listOf(KeyChange(16.0, 4), KeyChange(32.0, -4)))
        val back = MidiFileReader.read(MidiWriter.write(s), "x")
        assertEquals(s.keys.map { it.beat to it.fifths }, back.keys.map { it.beat to it.fifths })
        val xml = MusicXmlWriter.write(back)
        assertEquals(listOf(0, 4, -4), fifths(xml))
        assertTrue("<measure number=\"5\"><attributes><key><fifths>4</fifths>" in xml)
        // En La bemol mayor las negras se escriben como bemoles, no como sostenidos
        assertTrue("<alter>1</alter>" !in xml.substringAfter("<measure number=\"9\">"))
        assertEquals(back.keys.map { it.fifths }, MusicXmlReader.read(xml.toByteArray(), "x").keys.map { it.fifths })
    }

    @Test fun elFragmentoYLaUnionConservanLaArmadura() {
        val s = Score("x", music(0, 4, 0.0) + music(4, 4, 16.0) + music(8, 4, 32.0), keyFifths = 0, keys = listOf(KeyChange(16.0, 4), KeyChange(32.0, -4)))
        val c = s.crop(20.0, 40.0)
        assertEquals(4, c.keyFifths); assertEquals(listOf(KeyChange(12.0, -4)), c.keys)
        val a = s.crop(0.0, 16.0).append(s.crop(16.0, 48.0))
        assertEquals(listOf(16.0 to 4, 32.0 to -4), a.keys.map { it.beat to it.fifths })
    }

    @Test fun deduceLosTramosSiNoHayArmadura() {
        val s = Score("x", music(0, 12, 0.0) + music(4, 12, 48.0) + music(0, 12, 96.0))
        assertEquals(listOf(0.0 to 0, 48.0 to 4, 96.0 to 0), KeyPlan.of(s).map { it.beat to it.fifths })
        assertEquals(0, KeyPlan.of(s.copy(notes = music(0, 36, 0.0))).single().fifths)
        // Cuatro compases en otro tono no llegan para cambiar la armadura
        assertEquals(1, KeyPlan.of(s.copy(notes = music(0, 12, 0.0) + music(4, 4, 48.0) + music(0, 12, 64.0))).size)
        // Si el autor eligió una armadura, se respeta aunque la pieza module
        assertEquals(listOf(4), KeyPlan.of(s.copy(keyFifths = 4)).map { it.fifths })
    }

    @Test fun corrigeLaArmaduraDeLasPiezasDeLaApp() {
        val s = Score("x", music(5, 16, 0.0) + music(2, 16, 64.0), keyFifths = 2)
        val f = MidiFileReader.read(MidiWriter.write(s), "x")
        assertEquals(-1, f.keyFifths); assertEquals(listOf(64.0 to 2), f.keys.map { it.beat to it.fifths })
        assertEquals(s.copy(notes = music(2, 32, 0.0)), KeyPlan.fixOwn(s.copy(notes = music(2, 32, 0.0))))
    }

    /** KEYS_DIR=carpeta con MIDI: escribe la armadura de cada uno y deja su MusicXML en KEYS_OUT. */
    @Test fun listado() {
        val dir = File(System.getenv("KEYS_DIR") ?: return)
        val out = System.getenv("KEYS_OUT")?.let { File(it).apply { mkdirs() } }
        for (f in dir.listFiles()!!.sorted()) {
            val s = runCatching { if (f.extension == "mscz") com.pianopro.core.musicxml.MscxReader.read(f.readBytes(), f.name) else if (f.extension == "mid") MidiFileReader.read(f.readBytes(), f.name) else return@runCatching null }.getOrNull() ?: continue
            val plan = KeyPlan.of(s); val t = System.nanoTime(); val xml = MusicXmlWriter.write(s)
            val one = MusicXmlWriter.write(s.copy(keyFifths = MusicXmlWriter.singleKey(s), keys = emptyList()))
            println("KEY ${f.name} decl=${s.keyFifths} plan=${plan.map { s.measureOf(it.beat) to it.fifths }} alt=${count(one, MusicXmlWriter.singleKey(s))}->${count(xml, null)} ms=${(System.nanoTime() - t) / 1000000}")
            out?.let { File(it, f.nameWithoutExtension + ".xml").writeText(xml) }
        }
    }
    /** Notas que llevan alteración distinta de la de la armadura. */
    private fun count(xml: String, force: Int?): Int {
        var k = 0; var n = 0
        for (m in Regex("<fifths>(-?\\d+)</fifths>|<step>(\\w)</step>(?:<alter>(-?\\d)</alter>)?").findAll(xml)) {
            if (m.groupValues[1].isNotEmpty()) { k = force ?: m.groupValues[1].toInt(); continue }
            val i = "FCGDAEB".indexOf(m.groupValues[2]); val want = if (k > i) 1 else if (-k > 6 - i) -1 else 0
            if ((m.groupValues[3].toIntOrNull() ?: 0) != want) n++
        }
        return n
    }
}
