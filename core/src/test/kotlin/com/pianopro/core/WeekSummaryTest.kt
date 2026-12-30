package com.pianopro.core

import com.pianopro.core.compose.Skill
import com.pianopro.core.curriculum.UnitCourses
import com.pianopro.core.progress.EvalRecord
import com.pianopro.core.progress.FocusKind
import com.pianopro.core.progress.Lessons
import com.pianopro.core.progress.PracticeEntry
import com.pianopro.core.progress.UserProfile
import com.pianopro.core.progress.Week
import com.pianopro.core.progress.WeekSummary
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Resumen semanal: tiempo, mejoras y en qué centrarse. */
class WeekSummaryTest {
    private val zone = ZoneId.of("Europe/Madrid")
    private val week = Week(LocalDate.of(2026, 12, 14))
    private val later = Week(LocalDate.of(2026, 12, 28)).start(zone)
    private val course = UnitCourses.course("esc")!!
    private val item = course.units[0].step.items.first { Lessons.sequential(it) }
    private val full = item.options.last()

    /** Día [d] de la semana (0 = lunes; negativo = la anterior), a las [h]. */
    private fun at(d: Int, h: Int = 18) = week.monday.plusDays(d.toLong()).atTime(h, 0).atZone(zone).toInstant().toEpochMilli()
    private fun rec(d: Int, nota: Double, ok: Boolean = nota >= 7, h: Int = 18, id: String = "fun-x", itemId: String = "fun", tempo: Double = 80.0,
                    manos: String = "Ambas manos", fallos: List<Double> = emptyList()) =
        EvalRecord(itemId, id, id, at(d, h), nota, ok, tempo, 80.0, manos, fallos = fallos)
    private fun of(h: List<EvalRecord>, p: List<PracticeEntry> = emptyList(), now: Long = later, skill: Skill? = null) =
        WeekSummary.of(UserProfile("u", "Ana", 0, history = h, practice = p), week, now, zone, skill)

    @Test fun laSemanaVaDeLunesADomingoTambienConCambioDeHora() {
        assertEquals(week, Week.at(at(0, 0), zone)); assertEquals(week, Week.at(at(6, 23), zone))
        assertEquals(week.plus(1), Week.at(at(7, 0), zone))
        val march = Week.of(LocalDate.of(2026, 3, 29))   // domingo de 23 horas
        assertEquals(LocalDate.of(2026, 3, 23), march.monday)
        assertEquals((7 * 24 - 1) * 3600_000L, march.end(zone) - march.start(zone))
    }

    @Test fun sumaElTiempoPorDiasYSeparaLasCanciones() {
        val s = of(emptyList(), listOf(PracticeEntry("a", at(-7), 1200), PracticeEntry("a", at(0), 600), PracticeEntry("a", at(6, 23), 300),
            PracticeEntry("fun-x", at(2), 900), PracticeEntry("a", at(7, 0), 6000)))
        assertEquals(listOf(10.0, 0.0, 0.0, 0.0, 0.0, 0.0, 5.0), s.study)
        assertEquals(15.0, s.songs[2]); assertEquals(30.0, s.minutes); assertEquals(3, s.days)
        assertEquals(listOf("a", "fun-x"), s.byPiece.map { it.first }.sorted())
        assertEquals(null, s.previous)   // la anterior no se midió entera
        assertFalse(s.estimated)
    }

    @Test fun soloComparaSemanasTerminadasYMedidasIgual() {
        val p = listOf(PracticeEntry("a", at(-14, 0), 60), PracticeEntry("a", at(-3), 1200), PracticeEntry("a", at(1), 600))
        assertEquals(20.0, of(emptyList(), p).previous)
        assertNull(of(emptyList(), p, now = at(3)).previous)
        // Antes de medirlo, el tiempo sale de los huecos entre evaluaciones y se avisa
        val old = of(listOf(rec(1, 5.0), rec(1, 5.0).copy(timestamp = at(1) + 600_000)))
        assertTrue(old.estimated); assertEquals(10.0, old.minutes)
    }

    @Test fun distingueLoSuperadoDeLoQueYaLoEstaba() {
        val s = of(listOf(rec(-3, 8.0, id = "fun-a"), rec(1, 9.0, id = "fun-a"), rec(1, 7.5, id = "fun-b"), rec(2, 8.5, id = "fun-b"),
            rec(2, 9.0, id = item.options[0].id, itemId = item.id)))
        assertEquals(listOf("fun-b"), s.passed.map { it.pieceId }); assertEquals(8.5, s.passed[0].grade)
        assertEquals(1, s.exercises)   // el paso al 60 %
        assertEquals(listOf("fun-a"), s.improved.map { it.pieceId })
    }

    @Test fun mejorarEsMasNotaSinFrenarOMasTempoSinEmpeorar() {
        fun up(vararg r: EvalRecord) = of(r.toList()).improved
        assertEquals(1, up(rec(-2, 4.0), rec(1, 5.5)).size)
        assertEquals(0, up(rec(-2, 4.0), rec(1, 4.5)).size)
        assertEquals(0, up(rec(-2, 4.0), rec(1, 6.0, tempo = 50.0)).size)
        assertTrue(up(rec(-2, 6.0, tempo = 50.0), rec(1, 6.0, tempo = 64.0)).single().faster)
        assertEquals(0, up(rec(-2, 6.0, tempo = 50.0), rec(1, 4.0, tempo = 80.0)).size)
        assertEquals(0, up(rec(-2, 4.0, manos = "Mano derecha"), rec(1, 6.0)).size)   // otras manos no se comparan
        assertEquals(1, up(rec(1, 4.0), rec(2, 6.0)).size)   // nueva: frente al primer intento
    }

    @Test fun loAsentadoCuentaLaSemanaEnQueSeAsienta() {
        fun f(d: Int) = rec(d, 9.0, id = full.id, itemId = item.id)
        val h = listOf(f(-8), f(-7), f(-4), f(3))
        assertEquals(listOf(full.id), of(h).settled.map { it.pieceId })
        assertEquals(0, WeekSummary.of(UserProfile("u", "Ana", 0, history = h), week.plus(1), later, zone).settled.size)
    }

    @Test fun enQueCentrarse() {
        val stuck = (0..2).map { rec(it, 5.0, id = "fun-x") }
        val slip = listOf(rec(-5, 9.0, id = full.id, itemId = item.id), rec(1, 4.0, id = full.id, itemId = item.id), rec(3, 4.0, id = full.id, itemId = item.id))
        // Un solo día malo no es para preocuparse
        assertFalse(of(slip.take(2)).focus.any { it.kind == FocusKind.REPASAR })
        val s = of(slip + stuck, skill = Skill.SALTOS)
        assertEquals(listOf(FocusKind.ATASCADA, FocusKind.REPASAR, FocusKind.SEGUIR), s.focus.map { it.kind })
        assertEquals(3, s.focus[0].attempts.size)
        // Con sitio, entra lo que más cuesta; y nunca más de tres
        assertEquals(listOf(FocusKind.REPASAR, FocusKind.DESTREZA, FocusKind.SEGUIR), of(slip, skill = Skill.SALTOS).focus.map { it.kind })
        // Ensayar bien una mano sola no es estar atascado
        assertTrue(of((0..3).map { rec(it, 8.0, ok = false, manos = "Mano derecha") }).focus.isEmpty())
        // Todo en un día
        assertEquals(FocusKind.REPARTIR, of(listOf(rec(1, 5.0)), listOf(PracticeEntry("a", at(1), 3600))).focus.single().kind)
    }

    @Test fun elResumenPasadoNoCambiaConLoPosterior() {
        val h = (0..2).map { rec(it, 5.0) }
        assertEquals(of(h), of(h + rec(8, 9.0)))
        assertTrue(of(emptyList()).empty); assertTrue(of(emptyList()).focus.isEmpty())
    }

    @Test fun compasesQueSeResisten() {
        val score = com.pianopro.core.technique.TechniqueGenerator.build(com.pianopro.core.technique.TechniqueSpec(com.pianopro.core.technique.TechniqueType.ESCALA, "C", com.pianopro.core.technique.TechniqueHands.MD))
        val b = score.notes.first { score.measureOf(it.startBeat) == 2 }.startBeat
        assertEquals(listOf(2), WeekSummary.hardBars(listOf(rec(0, 5.0, fallos = listOf(0.0, b, b)), rec(1, 5.0, fallos = listOf(b))), score))
        assertEquals(emptyList(), WeekSummary.hardBars(listOf(rec(0, 5.0, fallos = listOf(b, b))), score))
    }
}
