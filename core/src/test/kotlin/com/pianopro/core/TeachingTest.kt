package com.pianopro.core

import com.pianopro.core.curriculum.UnitCourses
import com.pianopro.core.progress.EvalRecord
import com.pianopro.core.progress.FunPiece
import com.pianopro.core.progress.Lessons
import com.pianopro.core.progress.PracticeEntry
import com.pianopro.core.progress.PracticeTime
import com.pianopro.core.progress.UserProfile
import com.pianopro.core.teaching.Bars
import com.pianopro.core.teaching.Homework
import com.pianopro.core.teaching.HomeworkTask
import com.pianopro.core.teaching.HomeworkTrace
import com.pianopro.core.teaching.StudentReport
import com.pianopro.core.teaching.StudentReports
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Modo profesor: el resumen que ve el profesor y los deberes. */
class TeachingTest {
    private val zone = ZoneId.of("Europe/Madrid")
    private fun ms(day: Int, h: Int, m: Int = 0) = LocalDateTime.of(2026, 12, day, h, m).atZone(zone).toInstant().toEpochMilli()
    private fun d(day: Int) = LocalDate.of(2026, 12, day).toEpochDay()
    private val c = UnitCourses.course("esc")!!
    private val item = c.units[0].step.items.first { Lessons.sequential(it) }
    private val slow = item.options.first()
    private val full = item.options.last()
    private val now = ms(23, 21)

    private fun rec(piece: String, title: String, at: Long, nota: Double, ok: Boolean, itemId: String = item.id, fallos: List<Double> = emptyList()) =
        EvalRecord(itemId, piece, title, at, nota, ok, 80.0, 80.0, "Ambas manos", "20/22 notas", fallos = fallos)

    private val user = UserProfile("u", "Ana", 0,
        history = listOf(rec(slow.id, slow.title, ms(21, 18, 20), 8.0, true), rec(full.id, full.title, ms(22, 18, 30), 5.5, false, fallos = listOf(8.0, 9.0)),
            rec("fun-abc", "Lost Woods", ms(23, 19), 6.0, false, itemId = "fun")),
        funPieces = listOf(FunPiece("abc", "Lost Woods", "abc.mid", "mid", addedAt = 0, hash = "h1")),
        practice = listOf(PracticeEntry(slow.id, ms(21, 18), 600), PracticeEntry(full.id, ms(22, 18), 900), PracticeEntry(full.id, ms(22, 23, 50), 300),
            PracticeEntry("fun-abc", ms(23, 18), 1200), PracticeEntry(c.units[0].id, ms(23, 17), 120)))

    private fun report(u: UserProfile = user) = StudentReports.build(u, now, zone, { if (it == full.id) listOf(6, 5, 12) else emptyList() },
        { r -> r.fallos.map { (it / 4).toInt() + 1 }.distinct() })

    @Test fun tiempoPorDiaConCursosYDiversion() {
        val r = report()
        assertEquals(mapOf(d(21) to 10, d(22) to 20, d(23) to 22), r.days.associate { it.day to it.minutes })
        assertEquals(42, r.minutes(d(22), d(23)))
        assertEquals(3, r.daysStudied(d(17), d(23)))
    }

    @Test fun losEscalonesSonLaMismaObraYLaClaseNoEsUnaObra() {
        val r = report()
        assertEquals(listOf("Lost Woods", full.title), r.pieces.map { it.title })
        val p = r.pieces[1]
        assertEquals(30, p.minutes); assertEquals(2, p.tries); assertEquals(8.0, p.best); assertEquals(5.5, p.last)
        // Superar el paso del 60 % no es superar la obra
        assertFalse(p.passed)
        assertEquals(listOf(5, 6, 12), p.bars)
        assertEquals(listOf(p), r.stumbles)
        assertEquals("fun", r.pieces[0].itemId); assertEquals("h1", r.pieces[0].hash)
    }

    @Test fun evaluacionesCursosYViaje() {
        val r = report()
        assertEquals(listOf("Lost Woods", full.title, slow.title), r.evals.map { it.title })
        assertEquals(listOf(3), r.evals[1].bars)
        val line = r.courses.single()
        assertEquals("esc", line.id); assertTrue(line.next.isNotEmpty())
        // Lo que puede tocar ya: nada bloqueado
        val locks = com.pianopro.core.progress.Locks(user)
        assertTrue(line.next.all { locks.pieceLock(it.itemId, it.pieceId) == null })
        assertEquals(r, StudentReport.decode(r.encode()))
        assertNull(StudentReport.decode("no es un resumen"))
    }

    @Test fun losDiasSinRelojSeSacanDeLasEvaluaciones() {
        val old = user.copy(practice = listOf(PracticeEntry("fun-abc", ms(20, 18), 600)),
            history = listOf(rec(slow.id, slow.title, ms(21, 18), 6.0, false), rec(slow.id, slow.title, ms(21, 18, 8), 8.0, true)))
        // El reloj de Diversión no borra lo que se sabe de los cursos
        assertEquals(8, report(old).days.first { it.day == d(21) }.minutes)
        assertTrue(PracticeTime.isFun("mysong~abc~SOLO~POP~s"))
    }

    @Test fun historialLargoCabeDeSobra() {
        val many = (0 until 2000).map { rec("fun-$it", "Canción número $it", now - it * 600_000L, 6.0, false, "fun", (0 until 60).map { b -> b * 4.0 }) }
        val r = StudentReports.build(user.copy(history = many), now, zone, { (1..200).toList() }, { (1..200).toList() })
        assertTrue(r.pieces.size <= 40 && r.evals.size == 40)
        assertTrue(r.encode().length < 200_000, "ocupa ${r.encode().length}")
    }

    @Test fun deberesYLoQueConstaDeEllos() {
        val r = report()
        val h = Homework("1", "javi", HomeworkTask(full.title, "Despacio", full.id, item.id, fromBar = 5, toBar = 6, due = d(22)), ms(22, 9))
        assertEquals(HomeworkTrace(20, 1, 5.5), HomeworkTrace.of(h, r, zone))
        assertTrue(h.late(d(23))); assertFalse(h.late(d(22))); assertFalse(h.copy(doneAt = ms(23, 9)).late(d(23)))
        val song = Homework("2", "javi", HomeworkTask("Lost Woods", hash = "h1"), ms(23, 9))
        assertEquals(20, assertNotNull(HomeworkTrace.of(song, r, zone)).minutes)
        assertEquals(HomeworkTrace(0, 0, null), HomeworkTrace.of(song.copy(task = HomeworkTask("Otra", hash = "zz")), r, zone))
        assertNull(HomeworkTrace.of(song.copy(task = HomeworkTask("Escucha la sonata")), r, zone))
        assertEquals(h.task, HomeworkTask.decode(h.task.encode()))
    }

    @Test fun compasesEnPalabrasYTrozoQueMandar() {
        assertEquals("compás 5", Bars.text(listOf(5)))
        assertEquals("compases 5 y 6", Bars.text(listOf(6, 5)))
        assertEquals("compases 5 a 8 y 12", Bars.text(listOf(5, 6, 7, 8, 12)))
        assertEquals("compases 1, 5, 6 y 12", Bars.text(listOf(1, 5, 6, 12)))
        assertEquals(4..6, Bars.passage(listOf(5, 6, 12)))
        assertEquals(1..1, Bars.passage(listOf(1)))
        assertNull(Bars.passage(emptyList()))
    }
}
