package com.pianopro.core

import com.pianopro.core.model.Hand
import com.pianopro.core.musicxml.MscxReader
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MscxTest {
    private val sample = """<?xml version="1.0" encoding="UTF-8"?>
<museScore version="3.01">
  <Score>
    <Division>480</Division>
    <metaTag name="workTitle">Prueba</metaTag>
    <Part>
      <Staff id="1"><StaffType group="pitched"/></Staff>
      <Staff id="2"><StaffType group="pitched"/></Staff>
      <Instrument><trackName>Piano</trackName></Instrument>
    </Part>
    <Staff id="1">
      <Measure len="1/4">
        <voice>
          <KeySig><accidental>-1</accidental></KeySig>
          <TimeSig><sigN>3</sigN><sigD>4</sigD></TimeSig>
          <Tempo><tempo>2</tempo></Tempo>
          <Chord><durationType>quarter</durationType><Note><pitch>72</pitch></Note></Chord>
        </voice>
      </Measure>
      <Measure>
        <voice>
          <Tuplet><normalNotes>2</normalNotes><actualNotes>3</actualNotes></Tuplet>
          <Chord><durationType>eighth</durationType><Note><pitch>72</pitch></Note></Chord>
          <Chord><durationType>eighth</durationType><Note><pitch>74</pitch></Note></Chord>
          <Chord><durationType>eighth</durationType><Note><pitch>76</pitch></Note></Chord>
          <endTuplet/>
          <Chord><dots>1</dots><durationType>quarter</durationType>
            <Note><Spanner type="Tie"><Tie/><next><location><fractions>3/8</fractions></location></next></Spanner><pitch>77</pitch></Note></Chord>
          <Chord><durationType>eighth</durationType><acciaccatura/><Note><pitch>79</pitch></Note></Chord>
          <Chord><durationType>eighth</durationType>
            <Note><Spanner type="Tie"><prev><location><fractions>-3/8</fractions></location></prev></Spanner><pitch>77</pitch></Note></Chord>
        </voice>
      </Measure>
    </Staff>
    <Staff id="2">
      <Measure len="1/4">
        <voice><Rest><durationType>quarter</durationType></Rest></voice>
      </Measure>
      <Measure>
        <voice><Chord><dots>1</dots><durationType>half</durationType><Note><pitch>48</pitch></Note><Note><pitch>55</pitch></Note></Chord></voice>
      </Measure>
    </Staff>
  </Score>
</museScore>"""

    @Test fun readsSample() {
        val s = MscxReader.read(sample.toByteArray(), "x")
        assertEquals("Prueba", s.title)
        assertEquals(3, s.beatsPerMeasureNum)
        assertEquals(-1, s.keyFifths)
        assertEquals(1.0, s.pickupBeats, 1e-9)
        assertEquals(120.0, s.baseTempo, 1e-9)
        val rh = s.notes.filter { it.hand == Hand.RIGHT }
        assertEquals(listOf(72, 72, 74, 76, 77), rh.map { it.pitch })
        assertEquals(1.0 + 2.0 / 3, rh[3].startBeat, 1e-9)
        assertEquals(2.0, rh[4].startBeat, 1e-9)
        assertEquals(2.0, rh[4].durationBeats, 1e-9) // negra con puntillo + corchea ligadas
        val lh = s.notes.filter { it.hand == Hand.LEFT }
        assertEquals(listOf(48, 55), lh.map { it.pitch })
        assertEquals(3.0, lh[0].durationBeats, 1e-9)
        assertTrue(MscxReader.looksLikeMuseScore(sample.toByteArray()))
    }

    /** Partituras de ejemplo de MuseScore en ../pdmx/mscz-pruebas (si están). */
    @Test fun readsDemos() {
        val dir = File("../pdmx/mscz-pruebas")
        if (!dir.isDirectory) return
        for (f in dir.listFiles { x -> x.isFile && (x.name.endsWith(".mscz") || x.name.endsWith(".mscx")) }!!.sorted()) {
            val bytes = f.readBytes()
            assertTrue(MscxReader.looksLikeMuseScore(bytes), f.name)
            val s = MscxReader.read(bytes, f.name)
            println("MSCX ${f.name}: «${s.title}» ${s.notes.size} notas, ${s.beatsPerMeasureNum}/${s.beatUnit}, armadura ${s.keyFifths}, " +
                "anacrusa ${s.pickupBeats}, tempo ${s.baseTempo}, fin ${s.endBeat}, compases ${s.measureOf(s.endBeat - 0.01)}, " +
                "MD ${s.notes.count { it.hand == Hand.RIGHT }} MI ${s.notes.count { it.hand == Hand.LEFT }}")
            assertTrue(s.notes.isNotEmpty())
        }
    }
}
