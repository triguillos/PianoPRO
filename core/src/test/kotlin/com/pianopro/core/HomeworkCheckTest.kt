package com.pianopro.core

import com.pianopro.core.compose.MidiWriter
import com.pianopro.core.eval.EvalMarks
import com.pianopro.core.eval.NoteStatus
import com.pianopro.core.eval.PedalEvent
import com.pianopro.core.eval.Performance
import com.pianopro.core.eval.PlayedNote
import com.pianopro.core.midi.MidiFileReader
import com.pianopro.core.model.Hand
import com.pianopro.core.model.Score
import com.pianopro.core.model.ScoreNote
import com.pianopro.core.model.TempoChange
import com.pianopro.core.musicxml.MusicXmlWriter
import com.pianopro.core.teaching.Homework
import com.pianopro.core.teaching.HomeworkAttempt
import com.pianopro.core.teaching.HomeworkCheck
import com.pianopro.core.teaching.HomeworkLog
import com.pianopro.core.teaching.HomeworkTask
import com.pianopro.core.teaching.StudentReport
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Deberes que se comprueban solos: qué vale, qué no y qué le llega al profesor. */
class HomeworkCheckTest {
    /** 16 compases de 4/4 a 110: corcheas en la derecha y blancas en la izquierda. */
    private val score = Score("Obra", (0 until 128).map { ScoreNote(60 + listOf(0, 2, 4, 5, 7, 5, 4, 2)[it % 8] + (it / 8) % 3, it * 0.5, 0.5) } +
        (0 until 32).map { ScoreNote(43 + (it % 4) * 2, it * 2.0, 2.0, hand = Hand.LEFT) }, listOf(TempoChange(0.0, 110.0)))
    private val task = HomeworkTask("Obra", fromBar = 5, toBar = 8, check = true, minTempo = 60)
    private val passage = HomeworkCheck.passage(score, HomeworkCheck.bars(score, task))

    /** Toca a [bpm]; [wrong] = notas cambiadas, [pauseAt] = parón de 3 s en ese pulso, [until] = dónde lo deja. */
    private fun play(s: Score = passage, bpm: Double = 70.0, wrong: Set<Int> = emptySet(), pauseAt: Double? = null, from: Double = 0.0, until: Double = 1e9, t0: Double = 0.0) =
        Performance(s.notes.sortedBy { it.startBeat }.filter { it.startBeat >= from && it.startBeat < until }.mapIndexed { i, n ->
            val on = t0 + (n.startBeat - from) * 60000 / bpm + (if (pauseAt != null && n.startBeat >= pauseAt) 3000 else 0) + i % 3 * 4
            PlayedNote(if (i in wrong) n.pitch + 1 else n.pitch, on, on + n.durationBeats * 60000 / bpm * 0.9, 70)
        })
    private fun judge(p: Performance, t: HomeworkTask = task) = HomeworkCheck.judge(t, passage, p, 110.0, 1000)

    @Test fun elPasajeConservaSusCompases() {
        assertEquals(5, passage.firstBar)
        assertEquals(4, passage.totalMeasures())
        assertEquals(40, passage.notes.size)
        assertTrue("<measure number=\"5\"" in MusicXmlWriter.write(passage))
        assertEquals(1..16, HomeworkCheck.bars(score, HomeworkTask("x")))
        assertEquals(15..16, HomeworkCheck.bars(score, HomeworkTask("x", fromBar = 15, toBar = 40)))
        // Con anacrusa, desde el compás 1 no se mueve nada
        val pick = score.copy(pickupBeats = 1.0)
        assertEquals(0.0, HomeworkCheck.passage(pick, 1..4).notes.minOf { it.startBeat })
        assertEquals(score.notes.size, HomeworkCheck.passage(score, 1..16).notes.size)
        assertEquals(20, HomeworkCheck.passage(score, 15..16).notes.size)
    }

    @Test fun bienTocadoASuVelocidadVale() {
        for (bpm in listOf(66.0, 70.0, 110.0, 130.0)) {
            val a = assertNotNull(judge(play(bpm = bpm)))
            assertTrue(a.passed, "$bpm: ${a.why}")
            assertTrue(abs(a.tempo - bpm) <= 1, "$bpm -> ${a.tempo}")
            assertEquals(0, a.errors); assertEquals(110, a.target)
        }
        assertTrue(assertNotNull(judge(play(wrong = setOf(7, 20)))).passed)
    }

    @Test fun lentoParadoOConMuchosFallosNoVale() {
        val slow = assertNotNull(judge(play(bpm = 40.0)))
        assertFalse(slow.passed); assertEquals(listOf("vas a 40 negras/min y se piden 66"), slow.why)
        assertTrue(assertNotNull(judge(play(bpm = 40.0), task.copy(minTempo = null))).passed)
        // Parado en el compás 7, el penúltimo: también cuenta
        val stop = assertNotNull(judge(play(pauseAt = 10.0)))
        assertFalse(stop.passed); assertEquals(listOf("te has parado en el compás 7"), stop.why)
        val bad = assertNotNull(judge(play(wrong = setOf(2, 5, 8, 12, 15, 18, 22, 25))))
        assertFalse(bad.passed); assertTrue(bad.why.single().startsWith("8 fallos"), "${bad.why}")
        assertTrue(bad.bars.isNotEmpty() && bad.bars.all { it in 5..8 })
    }

    @Test fun lasNotasDeMasTambienCuentan() {
        val p = play().let { it.copy(notes = it.notes + (1..6).map { k -> PlayedNote(90, k * 1500.0 + 200, k * 1500.0 + 500, 80) }) }
        assertFalse(assertNotNull(judge(p)).passed)
    }

    @Test fun aMediasNoEsUnIntento() {
        assertNull(judge(play(until = 9.0)))
        assertNull(judge(play(from = 7.0)))
        assertNull(judge(Performance(emptyList())))
        // Otra cosa tocada en su lugar
        assertNull(judge(Performance((0 until 40).map { PlayedNote(80 + it % 7, it * 300.0, it * 300.0 + 200, 70) })))
    }

    @Test fun llegaFielConSusPausasYSusFallos() {
        // 5 s antes prueba una tecla: eso no va en la toma
        val p = play(wrong = setOf(7), pauseAt = 8.0, t0 = 5000.0).let { it.copy(notes = listOf(PlayedNote(50, 0.0, 100.0, 60)) + it.notes, pedal = listOf(PedalEvent(5100.0, true), PedalEvent(6000.0, false))) }
        val a = assertNotNull(judge(p))
        val back = assertNotNull(a.performance())
        assertEquals(p.notes.size - 1, back.notes.size)
        for ((x, y) in p.notes.drop(1).sortedWith(compareBy({ it.onsetMs }, { it.pitch })).zip(back.notes.sortedWith(compareBy({ it.onsetMs }, { it.pitch })))) {
            assertEquals(x.pitch, y.pitch); assertTrue(abs(x.onsetMs - y.onsetMs) <= 1); assertTrue(abs(x.offsetMs - y.offsetMs) <= 1.5); assertEquals(x.velocity, y.velocity)
        }
        // El profesor lo corrige en su tablet y ve lo mismo
        val r = HomeworkCheck.evaluate(passage, back, 110.0)
        assertEquals(a.errors, r.fallos)
        assertEquals(1, r.estadoNotas.count { it != NoteStatus.CORRECTA })
        assertTrue(EvalMarks.ROJO in EvalMarks.expectedColors(passage, r).values)
        assertEquals(1, HomeworkCheck.wrongKeys(r).size)
        // Y en MIDI dura lo mismo, con el fallo en su pista
        val midi = MidiWriter.performance("Obra", back, HomeworkCheck.wrongKeys(r))
        val read = MidiFileReader.read(midi, "x")
        assertEquals(back.notes.size, read.notes.size)
        val real = back.notes.maxOf { it.onsetMs } - back.notes.minOf { it.onsetMs }
        assertTrue(abs(read.beatToMs(read.notes.maxOf { it.startBeat }) - read.beatToMs(read.notes.minOf { it.startBeat }) - real) < 30, "$real")
        assertTrue("Fallos" in midi.decodeToString())
    }

    private fun att(at: Long, nota: Double, ok: Boolean, data: String? = "x".repeat(1000)) = HomeworkAttempt(at, 70, 110, 1, 40, nota, ok, data = data)

    @Test fun seGuardanLaMejorYLaUltima() {
        var log = HomeworkLog("h").plus(att(1, 5.0, false))
        assertEquals(listOf(1L), log.shown.map { it.at })
        log = log.plus(att(2, 4.0, false))
        assertEquals(listOf(1L, 2L), log.shown.map { it.at }); assertNull(log.passedAt)
        // Una que vale gana a otra con más nota que no vale
        log = log.plus(att(3, 4.5, true)).plus(att(4, 6.0, false))
        assertEquals(listOf(3L, 4L), log.shown.map { it.at }); assertEquals(3L, log.passedAt); assertEquals(4, log.tries)
        assertEquals(listOf(5L), log.plus(att(5, 9.0, true)).shown.map { it.at })
    }

    @Test fun losHechosSiguenRecogiendoTomasDosSemanas() {
        val day = 24 * 3_600_000L; val done = 100 * day
        val h = Homework("h", "p", task, 0); val hand = h.copy(doneAt = done)
        assertTrue(HomeworkCheck.pending(h, null)); assertTrue(HomeworkCheck.follows(h, null, 999 * day))
        assertFalse(HomeworkCheck.pending(hand, null))
        assertTrue(HomeworkCheck.follows(hand, null, done + 14 * day)); assertFalse(HomeworkCheck.follows(hand, null, done + 14 * day + 1))
        // Comprobado por la app sin haber llegado al servidor: ya no está pendiente
        val passed = HomeworkLog("h").plus(att(done, 9.0, true))
        assertFalse(HomeworkCheck.pending(h, passed)); assertTrue(HomeworkCheck.follows(h, passed, done + day)); assertFalse(HomeworkCheck.follows(h, passed, done + 15 * day))
        // Los que no comprueba la app, nunca
        assertFalse(HomeworkCheck.follows(h.copy(task = task.copy(check = false)), null, 0))
        // Después de hechos, la última y la mejor cambian y la fecha en que se hicieron no
        val later = passed.plus(att(done + day, 9.5, true)).plus(att(done + 2 * day, 4.0, false))
        assertEquals(done, later.passedAt); assertEquals(listOf(done + day, done + 2 * day), later.shown.map { it.at })
        // Al deshacer, solo otra vuelta buena los da por hechos
        val undone = later.copy(passedAt = null)
        assertTrue(HomeworkCheck.pending(h, undone)); assertNull(undone.plus(att(done + 3 * day, 4.0, false)).passedAt)
        assertEquals(done + 4 * day, undone.plus(att(done + 4 * day, 8.0, true)).passedAt)
    }

    @Test fun aManoYDespuesComprobado() {
        val log = HomeworkLog("h").plus(att(3_600_000, 9.0, true))
        assertTrue(log.checkedLater(0)); assertFalse(log.checkedLater(3_600_000 - 60_000)); assertFalse(log.checkedLater(9_000_000))
        assertFalse(HomeworkLog("h").plus(att(3_600_000, 3.0, false)).checkedLater(0))
    }

    @Test fun elResumenLlevaLosIntentosSoloConPermisoYSinPasarse() {
        val log = HomeworkLog("h").plus(att(1, 5.0, false)).plus(att(2, 4.0, false))
        val base = StudentReport("Ana", 0)
        assertNull(StudentReport.decode(base.encode())!!.homework)
        val on = StudentReport.decode(base.withHomework(listOf(log), true).encode())!!.homework!!.single()
        assertEquals(listOf(1L, 2L), on.shown.map { it.at }); assertTrue(on.shown.all { it.data != null })
        val off = base.withHomework(listOf(log), false).homework!!.single()
        assertEquals(2, off.tries); assertTrue(off.shown.size == 2 && off.shown.all { it.data == null })
        // Si es la misma, solo viaja una vez
        assertNull(base.withHomework(listOf(HomeworkLog("h").plus(att(1, 5.0, true))), true).homework!!.single().best)
        val many = (1..60).map { HomeworkLog("h$it").plus(att(it.toLong(), 5.0, true, "x".repeat(20_000))) }
        val full = base.withHomework(many, true)
        assertTrue(full.encode().length < 200_000); assertEquals(40, full.homework!!.size)
        assertEquals("h60", full.homework!!.first().id); assertNotNull(full.homework!!.first().last!!.data)
        // Los deberes de antes no se comprueban solos
        assertFalse(HomeworkTask.decode("{\"title\":\"x\",\"pieceId\":\"p\"}")!!.check)
    }
}
