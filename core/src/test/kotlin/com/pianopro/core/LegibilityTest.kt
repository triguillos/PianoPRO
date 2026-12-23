package com.pianopro.core

import com.pianopro.core.midi.MidiFileReader
import com.pianopro.core.model.Hand
import com.pianopro.core.model.MeterChange
import com.pianopro.core.model.Score
import com.pianopro.core.model.ScoreNote
import com.pianopro.core.musicxml.MusicXmlReader
import com.pianopro.core.musicxml.MusicXmlWriter
import java.io.ByteArrayOutputStream
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Reglas de grabado de las partituras que se generan a partir de un MIDI. */
class LegibilityTest {

    // ---- MIDI mínimo: (tick, evento) en una pista, ppq 480
    private fun vlq(v: Int, out: ByteArrayOutputStream) {
        var buf = v and 0x7F; var x = v shr 7
        while (x > 0) { buf = (buf shl 8) or ((x and 0x7F) or 0x80); x = x shr 7 }
        while (true) { out.write(buf and 0xFF); if (buf and 0x80 != 0) buf = buf shr 8 else break }
    }
    private fun midi(tracks: List<List<Pair<Int, ByteArray>>>): ByteArray {
        val out = ByteArrayOutputStream()
        fun u32(v: Int) { out.write(v ushr 24); out.write(v ushr 16 and 0xFF); out.write(v ushr 8 and 0xFF); out.write(v and 0xFF) }
        out.write("MThd".toByteArray()); u32(6); out.write(0); out.write(1); out.write(0); out.write(tracks.size); out.write(480 shr 8); out.write(480 and 0xFF)
        for (t in tracks) {
            val body = ByteArrayOutputStream(); var last = 0
            for ((tick, ev) in t.sortedBy { it.first }) { vlq(tick - last, body); body.write(ev); last = tick }
            vlq(0, body); body.write(byteArrayOf(0xFF.toByte(), 0x2F, 0))
            out.write("MTrk".toByteArray()); u32(body.size()); out.write(body.toByteArray())
        }
        return out.toByteArray()
    }
    private fun ts(n: Int, d: Int) = byteArrayOf(0xFF.toByte(), 0x58, 4, n.toByte(), (Integer.numberOfTrailingZeros(d)).toByte(), 24, 8)
    private fun on(p: Int) = byteArrayOf(0x90.toByte(), p.toByte(), 80)
    private fun off(p: Int) = byteArrayOf(0x80.toByte(), p.toByte(), 0)
    private fun note(p: Int, beat: Double, len: Double) = listOf((beat * 480).toInt() to on(p), ((beat + len) * 480).toInt() to off(p))

    @Test fun compasIrregularNoEsAnacrusa() {
        // 4/4, un compás de 19/16 y vuelta a 4/4 (como Pegasus Fantasy): no es una anacrusa de 4 negras en 19/16
        val ev = mutableListOf(0 to ts(4, 4), 1920 to ts(19, 16), (8.75 * 480).toInt() to ts(4, 4))
        for (b in 0 until 16) ev += note(60 + b % 5, b * 1.0, 0.9)
        val s = MidiFileReader.read(midi(listOf(ev)))
        assertEquals(0.0, s.pickupBeats)
        assertEquals(4 to 4, s.beatsPerMeasureNum to s.beatUnit)
        assertEquals(listOf(MeterChange(4.0, 19, 16), MeterChange(8.75, 4, 4)), s.meters)
        assertEquals(4.0, s.measureStart(2)); assertEquals(8.75, s.measureStart(3)); assertEquals(12.75, s.measureStart(4))
        assertEquals(2, s.measureOf(8.5)); assertEquals(3, s.measureOf(8.75)); assertEquals(4.75, s.measureLength(2))
        val xml = MusicXmlWriter.write(s)
        assertTrue("<beats>19</beats><beat-type>16</beat-type>" in xml)
        // Y al volver a leerlo, el MusicXML conserva los cambios de compás
        val back = MusicXmlReader.read(xml.toByteArray())
        assertEquals(s.meters, back.meters)
    }

    @Test fun anacrusaDeMuseScoreSigueFuncionando() {
        val ev = mutableListOf(0 to ts(1, 8), 240 to ts(3, 4))
        ev += note(67, 0.0, 0.5); for (b in 0 until 6) ev += note(60 + b, 0.5 + b, 0.9)
        val s = MidiFileReader.read(midi(listOf(ev)))
        assertEquals(0.5, s.pickupBeats); assertEquals(3 to 4, s.beatsPerMeasureNum to s.beatUnit); assertTrue(s.meters.isEmpty())
    }

    @Test fun alteracionesSegunLaTonalidad() {
        val xml = MusicXmlWriter.write(Score("x", listOf(61, 63, 66, 68, 70).mapIndexed { i, p -> ScoreNote(p, i.toDouble(), 1.0) }, keyFifths = 0))
        val steps = Regex("<step>(\\w)</step>(?:<alter>(-?\\d)</alter>)?").findAll(xml).map { it.groupValues[1] + it.groupValues[2] }.toList()
        assertEquals(listOf("C1", "E-1", "F1", "G1", "B-1"), steps)
        // En Fa# mayor, un Sol natural se escribe Sol (no Fa doble sostenido)
        val xml2 = MusicXmlWriter.write(Score("x", listOf(ScoreNote(67, 0.0, 1.0)), keyFifths = 6))
        assertTrue("<step>G</step><octave>4</octave>" in xml2)
    }

    @Test fun tresillosDeCorchea() {
        val ns = (0 until 6).map { ScoreNote(60 + it, it / 3.0, 1 / 3.0) }
        val xml = MusicXmlWriter.write(Score("x", ns, keyFifths = 0))
        assertEquals(6, Regex("<actual-notes>3</actual-notes>").findAll(xml).count())
        val back = MusicXmlReader.read(xml.toByteArray())
        back.notes.zip(ns).forEach { (a, b) -> assertTrue(abs(a.startBeat - b.startBeat) < 1e-6 && abs(a.durationBeats - b.durationBeats) < 1e-6) }
    }

    @Test fun ningunaFiguraTapaLaMitadDel4x4() {
        // Negra, blanca desde el 2º pulso, negra: la blanca se escribe como dos negras ligadas
        val ns = listOf(ScoreNote(60, 0.0, 1.0), ScoreNote(62, 1.0, 2.0), ScoreNote(64, 3.0, 1.0))
        val xml = MusicXmlWriter.write(Score("x", ns, keyFifths = 0))
        assertTrue("<type>half</type>" !in xml)
        assertEquals(2, Regex("<tied type=\"(start|stop)\"/>").findAll(xml).count())
        // Desde el principio del compás la blanca sí va entera
        val xml2 = MusicXmlWriter.write(Score("x", listOf(ScoreNote(62, 0.0, 2.0), ScoreNote(64, 2.0, 2.0)), keyFifths = 0))
        assertEquals(2, Regex("<type>half</type>").findAll(xml2).count())
    }

    @Test fun acordeConUnaNotaAlgoMasLargaNoAbreOtraVoz() {
        // Fa-Do-Fa: el Fa agudo dura una negra y los otros una negra y media, con el Fa repetido después
        val ns = listOf(ScoreNote(41, 0.0, 1.5, hand = Hand.LEFT), ScoreNote(48, 0.0, 1.5, hand = Hand.LEFT), ScoreNote(53, 0.0, 1.0, hand = Hand.LEFT),
            ScoreNote(53, 1.0, 0.5, hand = Hand.LEFT), ScoreNote(41, 2.0, 2.0, hand = Hand.LEFT), ScoreNote(72, 0.0, 4.0))
        val xml = MusicXmlWriter.write(Score("x", ns, keyFifths = 0))
        assertTrue("<voice>6</voice>" !in xml, "la mano izquierda no debería necesitar una segunda voz")
    }

    @Test fun notaDeAdorno() {
        val ns = listOf(ScoreNote(74, 0.0, 0.06), ScoreNote(76, 0.06, 1.94), ScoreNote(77, 2.0, 2.0))
        val xml = MusicXmlWriter.write(Score("x", ns, tempos = listOf(com.pianopro.core.model.TempoChange(0.0, 60.0)), keyFifths = 0))
        assertTrue("<grace slash=\"yes\"/><pitch><step>D</step>" in xml)
        assertEquals(2, Regex("<type>half</type>").findAll(xml).count())
    }

    @Test fun repartoDeManosEnUnaPista() {
        // Una sola pista: bajo Do2-Sol2 y melodía por encima de Do4, con algún Si3 de la melodía
        val ev = mutableListOf(0 to ts(4, 4))
        for (b in 0 until 8) { ev += note(if (b % 2 == 0) 36 else 43, b.toDouble(), 1.0); ev += note(listOf(60, 59, 62, 64, 59, 60, 67, 65)[b], b.toDouble(), 1.0) }
        val s = MidiFileReader.read(midi(listOf(ev)))
        assertTrue(s.notes.filter { it.pitch < 50 }.all { it.hand == Hand.LEFT })
        assertTrue(s.notes.filter { it.pitch >= 59 }.all { it.hand == Hand.RIGHT }, "el Si3 de la melodía va con la derecha")
    }

    @Test fun tempoRepetidoEnElMismoInstanteValeElUltimo() {
        val tempo = { bpm: Int -> val us = 60_000_000 / bpm; byteArrayOf(0xFF.toByte(), 0x51, 3, (us shr 16).toByte(), (us shr 8 and 0xFF).toByte(), (us and 0xFF).toByte()) }
        val ev = mutableListOf(0 to ts(4, 4), 0 to tempo(120), 0 to tempo(60)); ev += note(60, 0.0, 1.0)
        val s = MidiFileReader.read(midi(listOf(ev)))
        assertEquals(60.0, s.baseTempo, 0.5)
    }

    @Test fun compasesPorLinea() {
        // 16 compases de 4/4 con frases de 4: frase = 3 negras y una blanca larga al final
        val ns = mutableListOf<ScoreNote>()
        for (bar in 0 until 16) {
            val b = bar * 4.0
            if (bar % 4 == 3) ns += ScoreNote(60, b, 4.0) else for (k in 0 until 4) ns += ScoreNote(62 + k, b + k, 1.0)
        }
        val s = Score("x", ns, keyFifths = 0)
        assertTrue(com.pianopro.core.notation.SystemBreaks.compute(s, 0, false).isEmpty())
        assertEquals(setOf(4, 7, 10, 13, 16), com.pianopro.core.notation.SystemBreaks.compute(s, 3, false))
        // Inteligente con 6 como máximo: una frase de 4 por línea (no 6 compases cortando una frase)
        assertEquals(setOf(5, 9, 13), com.pianopro.core.notation.SystemBreaks.compute(s, 6, true))
        // Con 8: dos frases por línea
        assertEquals(setOf(9), com.pianopro.core.notation.SystemBreaks.compute(s, 8, true))
        val xml = MusicXmlWriter.write(s, newSystemAt = setOf(9))
        assertEquals(1, Regex("<print new-system=\"yes\"/>").findAll(xml).count())
        assertTrue(Regex("<measure number=\"9\"><print new-system").containsMatchIn(xml))
    }

    @Test fun elFinalDeUnaLigaduraNoSeEscribeComoSemicorcheaYSilencio() {
        // MuseScore acorta una semicorchea la última nota de cada ligadura: una redonda dura 3,75 pulsos
        fun xml(len: Double) = MusicXmlWriter.write(Score("x", (0 until 4).flatMap { b -> listOf(ScoreNote(67, b * 8.0, 4.0, 80, Hand.RIGHT), ScoreNote(69, b * 8.0 + 4, len, 80, Hand.RIGHT)) }))
        assertTrue("<rest" !in xml(3.75) && "<tie" !in xml(3.75))
        assertTrue("<rest" in xml(3.0), "un silencio de verdad se conserva")
    }
}
