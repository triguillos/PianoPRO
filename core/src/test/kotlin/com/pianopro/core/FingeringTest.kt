package com.pianopro.core

import com.pianopro.core.fingering.AutoFingering
import com.pianopro.core.midi.MidiFileReader
import com.pianopro.core.model.Hand
import com.pianopro.core.model.Score
import com.pianopro.core.model.ScoreNote
import com.pianopro.core.model.pitchName
import com.pianopro.core.musicxml.MusicXmlReader
import com.pianopro.core.musicxml.MusicXmlWriter
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FingeringTest {
    private fun line(pitches: List<Int>, hand: Hand = Hand.RIGHT, dur: Double = 0.5) =
        Score("t", pitches.mapIndexed { i, p -> ScoreNote(p, i * dur, dur, hand = hand) })

    private fun fingers(s: Score): List<Int> {
        val f = AutoFingering.compute(s)
        return s.notes.map { f[it] ?: 0 }
    }

    @Test fun escalaDoMayorManoDerecha() {
        val up = listOf(60, 62, 64, 65, 67, 69, 71, 72)
        assertEquals(listOf(1, 2, 3, 1, 2, 3, 4, 5), fingers(line(up)))
        assertEquals(listOf(5, 4, 3, 2, 1, 3, 2, 1), fingers(line(up.reversed())))
    }

    @Test fun escalaDoMayorManoIzquierda() {
        val up = listOf(48, 50, 52, 53, 55, 57, 59, 60)
        assertEquals(listOf(5, 4, 3, 2, 1, 3, 2, 1), fingers(line(up, Hand.LEFT)))
        assertEquals(listOf(1, 2, 3, 1, 2, 3, 4, 5), fingers(line(up.reversed(), Hand.LEFT)))
    }

    @Test fun cincoDedos() {
        // Himno de la alegría en posición de Do
        val m = listOf(64, 64, 65, 67, 67, 65, 64, 62, 60, 60, 62, 64, 64, 62, 62)
        assertEquals(listOf(3, 3, 4, 5, 5, 4, 3, 2, 1, 1, 2, 3, 3, 2, 2), fingers(line(m)))
    }

    @Test fun compasRepetidoMantieneDedosAunqueCambieLoQueSigue() {
        // Game of Thrones c.5-9: Sol Do Mi Fa repetido y, al final, la octava Sol3+Sol4
        val notes = (0 until 4).flatMap { b ->
            val t = b * 3.0
            listOf(ScoreNote(67, t, 0.95), ScoreNote(60, t + 1, 0.95), ScoreNote(64, t + 2, 0.47), ScoreNote(65, t + 2.5, 0.47))
        } + listOf(ScoreNote(55, 12.0, 2.85), ScoreNote(67, 12.0, 2.85))
        val f = fingers(Score("got", notes, beatsPerMeasureNum = 3, beatUnit = 4))
        for (b in 0 until 4) assertEquals(listOf(5, 1, 3, 4), f.subList(b * 4, b * 4 + 4), "compás ${b + 1}")
    }

    @Test fun acordesYRespetarDigitacionEscrita() {
        val chord = Score("c", listOf(60, 64, 67).map { ScoreNote(it, 0.0, 1.0) } + listOf(48, 52, 55).map { ScoreNote(it, 0.0, 1.0, hand = Hand.LEFT) })
        val f = AutoFingering.compute(chord)
        assertEquals(listOf(1, 3, 5), listOf(60, 64, 67).map { p -> f[chord.notes.first { it.pitch == p && it.hand == Hand.RIGHT }] })
        assertEquals(listOf(5, 3, 1), listOf(48, 52, 55).map { p -> f[chord.notes.first { it.pitch == p && it.hand == Hand.LEFT }] })
        // Dedo escrito en la partitura: se respeta y el resto se adapta
        val s = line(listOf(60, 62, 64, 65, 67)).let { sc -> sc.copy(notes = sc.notes.mapIndexed { i, n -> if (i == 0) n.copy(finger = 2) else n }) }
        val r = fingers(s)
        assertEquals(2, r[0])
        assertTrue(r.zipWithNext().all { (a, b) -> a != b })
    }

    @Test fun acordeYBajoManoIzquierda() {
        // Acompañamiento típico: acorde de Do (blanca), acorde (negra) y bajo Sol2, varias veces.
        // Todo cabe en una posición (Sol2 con el 5): acorde con 3-2-1 y bajo con 5, sin saltos.
        val ns = mutableListOf<ScoreNote>()
        for (bar in 0 until 4) {
            val t = bar * 4.0
            listOf(48, 52, 55).forEach { ns += ScoreNote(it, t, 2.0, hand = Hand.LEFT) }
            listOf(48, 52, 55).forEach { ns += ScoreNote(it, t + 2, 1.0, hand = Hand.LEFT) }
            ns += ScoreNote(43, t + 3, 1.0, hand = Hand.LEFT)
        }
        val s = Score("a", ns)
        val f = AutoFingering.compute(s)
        for (n in ns) assertEquals(mapOf(48 to 3, 52 to 2, 55 to 1, 43 to 5)[n.pitch], f[n], "${n.pitch} en ${n.startBeat}")
    }

    @Test fun musicXmlIdaYVuelta() {
        val s = AutoFingering.apply(line(listOf(60, 62, 64, 65, 67)))
        val xml = MusicXmlWriter.write(s)
        assertTrue("<fingering" in xml)
        val back = MusicXmlReader.read(xml.toByteArray())
        assertEquals(listOf(1, 2, 3, 4, 5), back.notes.map { it.finger })
        // Con un mapa vacío no se escribe ninguna digitación
        assertTrue("<fingering" !in MusicXmlWriter.write(s, fingers = emptyMap()))
    }

    /** Imprime la digitación de las piezas del repertorio (para revisarla a ojo) y comprueba que es rápida. */
    @Test fun repertorio() {
        val dir = File("../app/src/main/assets/repertorio").takeIf { it.isDirectory } ?: return
        val t0 = System.currentTimeMillis()
        // En varios hilos (una obra por hilo): en serie tardaba casi 5 minutos
        val pool = java.util.concurrent.Executors.newFixedThreadPool((Runtime.getRuntime().availableProcessors() / 3).coerceAtLeast(1))
        val jobs = dir.listFiles()!!.filter { it.name.endsWith(".mid") }.sortedBy { it.name }.map { f -> pool.submit {
            val s = runCatching { MidiFileReader.read(f.readBytes(), f.name) }.getOrNull() ?: return@submit
            val t1 = System.currentTimeMillis()
            val fm = AutoFingering.compute(s)
            val ms = System.currentTimeMillis() - t1
            if (ms > 3000) println("LENTA ${f.name}: $ms ms")
            assertTrue(s.notes.all { it in fm }, f.name)
            if (System.getenv("PRINT_FINGERING") != null) for (h in Hand.entries) {
                val ns = s.notes.filter { it.hand == h }.sortedWith(compareBy({ it.startBeat }, { it.pitch })).take(40)
                println("${f.name} $h: " + ns.joinToString(" ") { pitchName(it.pitch) + "·" + fm[it] })
            }
        } }
        try { jobs.forEach { it.get() } } finally { pool.shutdownNow() }
        println("Repertorio digitado en ${System.currentTimeMillis() - t0} ms")
    }
}

class FingeringScalesPrint {
    @Test fun escalas() {
        if (System.getenv("PRINT_FINGERING") == null) return
        val major = listOf(0, 2, 4, 5, 7, 9, 11, 12)
        for ((name, root) in listOf("Sol" to 67, "Re" to 62, "La" to 69, "Fa" to 65, "Si♭" to 70, "Mi♭" to 63, "Si" to 71)) {
            for (h in listOf(com.pianopro.core.model.Hand.RIGHT, com.pianopro.core.model.Hand.LEFT)) {
                val r = if (h == com.pianopro.core.model.Hand.RIGHT) root else root - 12
                val ps = major.map { r + it } + major.reversed().drop(1).map { r + it }
                val s = Score("e", ps.mapIndexed { i, p -> ScoreNote(p, i * 0.5, 0.5, hand = h) })
                val f = AutoFingering.compute(s)
                println("ESCALA $name $h: " + s.notes.joinToString(" ") { "${f[it]}" })
            }
        }
    }
}

class FingeringLevelTest {
    @Test fun niveles() {
        val up = listOf(60, 62, 64, 65, 67, 69, 71, 72)
        val s = Score("e", up.mapIndexed { i, p -> ScoreNote(p, i * 0.5, 0.5) })
        val f = AutoFingering.compute(s)
        val basic = com.pianopro.core.fingering.FingeringSelector.select(s, f, com.pianopro.core.fingering.FingeringLevel.BASIC)
        // Escala de Do: el 1 del principio y el paso del pulgar en el Fa
        assertEquals(listOf(60, 65), basic.keys.map { it.pitch }.sorted())
        val medium = com.pianopro.core.fingering.FingeringSelector.select(s, f, com.pianopro.core.fingering.FingeringLevel.MEDIUM)
        assertTrue(medium.size >= basic.size && medium.size < f.size)
        assertEquals(f, com.pianopro.core.fingering.FingeringSelector.select(s, f, com.pianopro.core.fingering.FingeringLevel.FULL))
        assertTrue(com.pianopro.core.fingering.FingeringSelector.select(s, f, com.pianopro.core.fingering.FingeringLevel.NONE).isEmpty())
    }
}
