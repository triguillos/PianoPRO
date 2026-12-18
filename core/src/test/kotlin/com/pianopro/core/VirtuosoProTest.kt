package com.pianopro.core

import com.pianopro.core.model.Hand
import com.pianopro.core.model.Score
import com.pianopro.core.model.ScoreNote
import com.pianopro.core.model.TempoChange
import com.pianopro.core.perform.Mood
import com.pianopro.core.perform.PerfEvent
import com.pianopro.core.perform.PerfKind
import com.pianopro.core.perform.Pianists
import com.pianopro.core.perform.ProConfig
import com.pianopro.core.perform.ProStyle
import com.pianopro.core.perform.VirtuosoPro
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class VirtuosoProTest {
    /** Vals en Do: bajo en el 1 y acorde en el 2 y el 3; frase A (4 compases) que se repite, B y vuelta a A. */
    private fun waltz(title: String = "Pieza"): Score {
        val notes = ArrayList<ScoreNote>()
        val a = listOf(72, 76, 79, 77, 76, 74, 71, 72)          // A: termina en V-I
        val b = listOf(81, 79, 77, 76, 74, 72, 74, 79)          // B: termina en V
        val chordsA = listOf(0, 0, 7, 0)
        val chordsB = listOf(5, 0, 2, 7)
        val form = listOf(a to chordsA, a to chordsA, b to chordsB, a to chordsA)
        var bar = 0
        for ((mel, chs) in form) for (k in 0 until 4) {
            val s = bar * 3.0
            notes += ScoreNote(mel[k * 2], s, 2.0, 80, Hand.RIGHT)
            notes += ScoreNote(mel[k * 2 + 1], s + 2, 1.0, 80, Hand.RIGHT)
            val root = chs[k]
            val triad = if (root == 7) listOf(55, 59, 62) else if (root == 5) listOf(53, 57, 60) else if (root == 2) listOf(50, 53, 57) else listOf(52, 55, 60)
            notes += ScoreNote(36 + root, s, 1.0, 80, Hand.LEFT)
            for (p in triad) { notes += ScoreNote(p, s + 1, 1.0, 80, Hand.LEFT); notes += ScoreNote(p, s + 2, 1.0, 80, Hand.LEFT) }
            bar++
        }
        return Score(title, notes, listOf(TempoChange(0.0, 132.0)), beatsPerMeasureNum = 3, beatUnit = 4, keyFifths = 0)
    }

    /** Corcheas en 4/4 para el swing. */
    private fun eighths(): Score {
        val notes = ArrayList<ScoreNote>()
        for (k in 0 until 64) notes += ScoreNote(60 + (k % 5), k * 0.5, 0.5, 80, Hand.RIGHT)
        for (bar in 0 until 8) notes += ScoreNote(48, bar * 4.0, 4.0, 80, Hand.LEFT)
        return Score("Blues", notes, listOf(TempoChange(0.0, 120.0)))
    }

    private fun check(s: Score, events: List<PerfEvent>) {
        assertEquals(s.notes.size, events.count { it.kind == PerfKind.ON })
        assertEquals(s.notes.size, events.count { it.kind == PerfKind.OFF })
        assertTrue(events.filter { it.kind == PerfKind.ON }.all { it.value in 1..127 })
        assertTrue(events.first().ms >= 0.0)
        val down = HashSet<Int>()
        for (e in events) when (e.kind) {
            PerfKind.ON -> assertTrue(down.add(e.pitch), "nota ${e.pitch} repetida sin soltar en ${e.ms}")
            PerfKind.OFF -> down.remove(e.pitch)
            else -> {}
        }
        val ped = events.filter { it.kind == PerfKind.PEDAL }
        assertEquals(ped.count { it.value > 0 }, ped.count { it.value == 0 })
        val soft = events.filter { it.kind == PerfKind.SOFT }
        assertEquals(soft.count { it.value > 0 }, soft.count { it.value == 0 })
    }

    @Test fun todosLosEstilosYPianistasTocanTodo() {
        val s = waltz()
        for (st in ProStyle.entries) for (p in Pianists.all) for (out in listOf(true, false)) {
            val plan = VirtuosoPro.perform(s, pedalOnInstrument = out, seed = 3, config = ProConfig(st, 0.5, p))
            check(s, plan.events)
            val exact = s.beatToMs(s.endBeat)
            val total = plan.events.maxOf { it.ms }
            assertTrue(total > exact * 0.85 && total < exact * 1.45, "$st ${p.id}: $total frente a $exact")
        }
    }

    @Test fun cadaVezDistintoYConLaMismaSemillaIgual() {
        val s = waltz()
        assertEquals(VirtuosoPro.perform(s, seed = 1).events, VirtuosoPro.perform(s, seed = 1).events)
        assertNotEquals(VirtuosoPro.perform(s, seed = 1).events, VirtuosoPro.perform(s, seed = 2).events)
    }

    @Test fun entiendeLaForma() {
        val a = VirtuosoPro.analyze(waltz())
        assertEquals(0, a.tonic)
        // 4 frases de 4 compases: A A B A
        assertEquals(listOf(0.0, 12.0, 24.0, 36.0), a.phraseBounds.dropLast(1))
        assertEquals(a.phraseLabels[0], a.phraseLabels[1])
        assertEquals(a.phraseLabels[0], a.phraseLabels[3])
        assertNotEquals(a.phraseLabels[0], a.phraseLabels[2])
        assertEquals(listOf(0, 1, 0, 2), a.phraseRepeat)
        assertTrue(a.cadences.any { it.kind == "perfecta" && it.beat in 9.0..12.0 }, "falta la cadencia V-I: ${a.cadences}")
        assertEquals(ProStyle.VALS, a.style)
    }

    @Test fun estiloPorElTitulo() {
        assertEquals(ProStyle.BARROCO, VirtuosoPro.analyze(waltz("Pequeña fuga en Do")).style)
        assertEquals(ProStyle.ROMANTICO, VirtuosoPro.analyze(waltz("Nocturno")).style)
        assertEquals(ProStyle.JAZZ, VirtuosoPro.analyze(eighths()).style)
    }

    @Test fun swingYVals() {
        val s = eighths()
        val plan = VirtuosoPro.perform(s, seed = 4)
        val bt = plan.beatTimes.toMap()
        val ons = plan.events.filter { it.kind == PerfKind.ON && it.pitch >= 60 }.sortedBy { it.ms }
        // la corchea a contratiempo cae claramente después de la mitad del pulso
        var late = 0
        for (k in 1 until 60 step 2) {
            val mid = (bt[(k - 1) * 0.5]!! + bt[(k + 1) * 0.5]!!) / 2
            if (ons[k].ms > mid + 25) late++
        }
        assertTrue(late > 25, "swing: solo $late corcheas retrasadas")

        val w = waltz()
        val vp = VirtuosoPro.perform(w, seed = 4, config = ProConfig(ProStyle.VALS))
        val wbt = vp.beatTimes.toMap()
        val lh2 = vp.events.filter { it.kind == PerfKind.ON && it.pitch in 50..62 }.groupBy { Math.round(it.ms / 40) }
        var early = 0; var total = 0
        for (bar in 1 until 15) {
            val b1 = wbt[bar * 3.0]!!; val b3 = wbt[bar * 3.0 + 2]!!
            val second = vp.events.filter { it.kind == PerfKind.ON && it.pitch in 50..62 && it.ms > b1 + 50 && it.ms < b3 - 50 }.minOfOrNull { it.ms } ?: continue
            total++
            if (second < (b1 + b3) / 2 - 10) early++
        }
        assertTrue(lh2.isNotEmpty() && early > total * 0.7, "vals: segundo tiempo anticipado en $early de $total compases")
    }

    @Test fun barrocoCasiSinPedalYRomanticoConMas() {
        val s = waltz()
        fun pedals(st: ProStyle) = VirtuosoPro.perform(s, pedalOnInstrument = true, seed = 6, config = ProConfig(st)).events.count { it.kind == PerfKind.PEDAL && it.value > 0 }
        assertTrue(pedals(ProStyle.BARROCO) < pedals(ProStyle.ROMANTICO), "barroco ${pedals(ProStyle.BARROCO)}, romántico ${pedals(ProStyle.ROMANTICO)}")
    }

    @Test fun apasionadoTieneMasContrasteQueContenido() {
        val s = waltz()
        fun spread(p: Double): Double {
            val v = (1L..6L).flatMap { seed -> VirtuosoPro.perform(s, seed = seed, config = ProConfig(ProStyle.ROMANTICO, p)).events.filter { it.kind == PerfKind.ON && it.pitch >= 70 }.map { it.value.toDouble() } }
            val m = v.average(); return kotlin.math.sqrt(v.sumOf { (it - m) * (it - m) } / v.size)
        }
        assertTrue(spread(1.0) > spread(0.0) * 1.3, "contraste: apasionado ${spread(1.0)}, contenido ${spread(0.0)}")
    }

    @Test fun pianistaAutomatico() {
        val plan = VirtuosoPro.perform(waltz("Nocturno"), seed = 1, config = ProConfig(autoPianist = true))
        assertEquals("Romántico · Lucas", plan.label)
        assertEquals("Vals · Elena", VirtuosoPro.perform(waltz(), seed = 1, config = ProConfig(autoPianist = true)).label)
    }

    @Test fun expresionAutomatica() {
        val p = Pianists.byId("lucas")
        val rom = VirtuosoPro.autoPassion(waltz(), ProStyle.ROMANTICO, p, kotlin.random.Random(1))
        val bar = VirtuosoPro.autoPassion(waltz(), ProStyle.BARROCO, Pianists.byId("marta"), kotlin.random.Random(1))
        assertTrue(rom > bar + 0.15, "romántico $rom, barroco $bar")
        assertTrue(rom in 0.15..0.95 && bar in 0.15..0.95)
        check(waltz(), VirtuosoPro.perform(waltz(), seed = 2, config = ProConfig(autoPianist = true, autoPassion = true)).events)
    }

    @Test fun animoDeLaPlaylist() {
        var m = Mood()
        val r = kotlin.random.Random(1)
        repeat(20) { m = m.next(r); assertTrue(m.energy in -1.0..1.0 && m.tempo in -1.0..1.0) }
        check(waltz(), VirtuosoPro.perform(waltz(), seed = 1, config = ProConfig(mood = Mood(1.0, -1.0))).events)
    }

    @Test fun midisReales() {
        val dir = java.io.File("/mnt/project-files/pianopro/legibilidad/midis/")
        val files = dir.listFiles { f -> f.name.endsWith(".mid") } ?: return
        for (f in files) {
            val s = com.pianopro.core.midi.MidiFileReader.read(f.readBytes(), f.nameWithoutExtension)
            if (s.notes.isEmpty()) continue
            for (out in listOf(true, false)) {
                val plan = VirtuosoPro.perform(s, pedalOnInstrument = out, seed = 7)
                check(s, plan.events)
                val exact = s.beatToMs(s.endBeat) - s.beatToMs(s.notes.minOf { it.startBeat })
                val total = plan.events.maxOf { it.ms }
                assertTrue(total > exact * 0.85 && total < exact * 1.4, "${f.name}: $total frente a $exact")
            }
        }
    }
}
