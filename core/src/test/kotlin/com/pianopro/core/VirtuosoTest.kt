package com.pianopro.core

import com.pianopro.core.model.Hand
import com.pianopro.core.model.Score
import com.pianopro.core.model.ScoreNote
import com.pianopro.core.model.TempoChange
import com.pianopro.core.perform.PerfKind
import com.pianopro.core.perform.Virtuoso
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class VirtuosoTest {
    /** Vals sencillo: melodía en la derecha y bajo + acorde en la izquierda, 16 compases de 3/4, todo con la misma fuerza. */
    private fun waltz(): Score {
        val notes = ArrayList<ScoreNote>()
        val mel = listOf(72, 74, 76, 77, 79, 77, 76, 74)
        for (bar in 0 until 16) {
            val b = bar * 3.0
            notes += ScoreNote(mel[bar % 8], b, 2.0, 80, Hand.RIGHT)
            notes += ScoreNote(mel[(bar + 1) % 8] - 12 + 12, b + 2, 1.0, 80, Hand.RIGHT)
            notes += ScoreNote(48, b, 1.0, 80, Hand.LEFT)
            for (p in listOf(55, 60, 64)) { notes += ScoreNote(p, b + 1, 1.0, 80, Hand.LEFT); notes += ScoreNote(p, b + 2, 1.0, 80, Hand.LEFT) }
        }
        return Score("Vals", notes, listOf(TempoChange(0.0, 120.0)), beatsPerMeasureNum = 3, beatUnit = 4)
    }

    @Test fun todasLasNotasSuenanYSeSueltan() {
        val s = waltz()
        val plan = Virtuoso.perform(s, seed = 1)
        val ons = plan.events.filter { it.kind == PerfKind.ON }
        val offs = plan.events.filter { it.kind == PerfKind.OFF }
        assertEquals(s.notes.size, ons.size)
        assertEquals(s.notes.size, offs.size)
        assertTrue(ons.all { it.value in 1..127 })
        assertTrue(plan.events.first().ms >= 0.0)
        // Nunca hay dos notas iguales sonando a la vez (cada ON de una tecla llega después del OFF anterior)
        val down = HashSet<Int>()
        for (e in plan.events) when (e.kind) {
            PerfKind.ON -> assertTrue(down.add(e.pitch), "nota ${e.pitch} repetida sin soltar en ${e.ms}")
            PerfKind.OFF -> down.remove(e.pitch)
            else -> {}
        }
    }

    @Test fun cadaVezSuenaDistinto() {
        val s = waltz()
        val a = Virtuoso.perform(s, seed = 1).events
        val b = Virtuoso.perform(s, seed = 2).events
        val a2 = Virtuoso.perform(s, seed = 1).events
        assertEquals(a, a2)
        assertNotEquals(a, b)
    }

    @Test fun duraParecidoYAcabaConRitardando() {
        val s = waltz()
        val exact = s.beatToMs(s.endBeat)
        for (seed in 1L..20L) {
            val plan = Virtuoso.perform(s, seed = seed)
            val total = plan.events.maxOf { it.ms }
            assertTrue(total > exact * 0.92 && total < exact * 1.3, "seed $seed: $total frente a $exact")
            // El último compás va más lento que el primero
            val bt = plan.beatTimes.toMap()
            assertTrue(bt[47.0]!! - bt[45.0]!! > (bt[2.0]!! - bt[0.0]!!) * 1.1, "seed $seed sin ritardando final")
        }
    }

    @Test fun laMelodiaCantaPorEncimaDelAcompanamiento() {
        val s = waltz()
        val plan = Virtuoso.perform(s, seed = 3)
        val ons = plan.events.filter { it.kind == PerfKind.ON }
        val mel = ons.filter { it.pitch >= 70 }.map { it.value }.average()
        val acc = ons.filter { it.pitch in 55..64 }.map { it.value }.average()
        assertTrue(mel > acc + 10, "melodía $mel, acompañamiento $acc")
        // Hay matices: no todas las fuerzas son iguales
        assertTrue(ons.map { it.value }.distinct().size > 15)
    }

    @Test fun pedalEnElPianoOImitadoEnElAltavoz() {
        val s = waltz()
        val piano = Virtuoso.perform(s, pedalOnInstrument = true, seed = 4)
        val pedal = piano.events.filter { it.kind == PerfKind.PEDAL }
        assertTrue(pedal.isNotEmpty(), "el vals debería llevar pedal")
        assertEquals(pedal.count { it.value == 127 }, pedal.count { it.value == 0 })
        val speaker = Virtuoso.perform(s, pedalOnInstrument = false, seed = 4)
        assertTrue(speaker.events.none { it.kind == PerfKind.PEDAL })
        // En el altavoz las notas del bajo se alargan con el pedal
        fun bassLen(evs: List<com.pianopro.core.perform.PerfEvent>): Double {
            val on = evs.first { it.kind == PerfKind.ON && it.pitch == 48 }
            val off = evs.first { it.kind == PerfKind.OFF && it.pitch == 48 && it.ms > on.ms }
            return off.ms - on.ms
        }
        assertTrue(bassLen(speaker.events) > bassLen(piano.events) + 100)
    }

    @Test fun midisReales() {
        val dir = java.io.File("/mnt/project-files/pianopro/legibilidad/midis/")
        val files = dir.listFiles { f -> f.name.endsWith(".mid") } ?: return
        for (f in files) {
            val s = com.pianopro.core.midi.MidiFileReader.read(f.readBytes(), f.name)
            if (s.notes.isEmpty()) continue
            for (out in listOf(true, false)) {
                val plan = Virtuoso.perform(s, pedalOnInstrument = out, seed = 7)
                val ons = plan.events.count { it.kind == PerfKind.ON }
                assertEquals(s.notes.size, ons, f.name)
                val exact = s.beatToMs(s.endBeat) - s.beatToMs(s.notes.minOf { it.startBeat })
                val total = plan.events.maxOf { it.ms }
                val ped = plan.events.count { it.kind == PerfKind.PEDAL } / 2
                if (out) println("${f.name}: ${s.notes.size} notas, exacta ${(exact / 1000).toInt()} s, virtuoso ${(total / 1000).toInt()} s, pedal $ped, fuerza ${plan.events.filter { it.kind == PerfKind.ON }.minOf { it.value }}-${plan.events.filter { it.kind == PerfKind.ON }.maxOf { it.value }} (MIDI ${s.notes.minOf { it.velocity }}-${s.notes.maxOf { it.velocity }})")
                assertTrue(total > exact * 0.85 && total < exact * 1.4, "${f.name}: $total frente a $exact")
            }
        }
    }

    @Test fun elPedalNoEmborrona() {
        // MIDI con el pedal pisado toda la obra (pasa a menudo): el virtuoso lo cambia al menos en cada compás
        val s = waltz().let { it.copy(pedal = listOf(com.pianopro.core.model.PedalSpan(0.0, it.endBeat))) }
        val plan = Virtuoso.perform(s, pedalOnInstrument = true, seed = 5)
        val ped = plan.events.filter { it.kind == PerfKind.PEDAL }
        assertTrue(ped.size >= 2 * 16, "pocos cambios de pedal: ${ped.size / 2}")
        val bar = plan.beatTimes.toMap().let { it[3.0]!! - it[0.0]!! }
        for (k in ped.indices step 2) assertTrue(ped[k + 1].ms - ped[k].ms < bar * 1.3, "pedal demasiado largo")
        // Con pedal, en el altavoz no suenan a la vez dos notas de la melodía vecinas por grados
        val sp = Virtuoso.perform(s, pedalOnInstrument = false, seed = 5).events
        val open = HashMap<Int, Double>()
        for (e in sp) when (e.kind) {
            PerfKind.ON -> open[e.pitch] = e.ms
            PerfKind.OFF -> {
                val from = open.remove(e.pitch)!!
                // ninguna vecina por grados de la melodía empezó más de 100 ms antes de soltar esta
                if (e.pitch >= 70) for ((q, t) in open) if (q >= 70 && kotlin.math.abs(q - e.pitch) in 1..2 && t > from)
                    assertTrue(e.ms - t < 100, "melodía emborronada: ${e.pitch} sigue sonando ${(e.ms - t).toInt()} ms con $q")
            }
            else -> {}
        }
    }
}
