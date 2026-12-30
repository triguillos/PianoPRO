package com.pianopro.core

import com.pianopro.core.curriculum.ItemKind
import com.pianopro.core.curriculum.ModernCourse
import com.pianopro.core.curriculum.Piece
import com.pianopro.core.curriculum.PieceSource
import com.pianopro.core.curriculum.SchoolCourse
import com.pianopro.core.curriculum.StudyTime
import com.pianopro.core.curriculum.UnitCourse
import com.pianopro.core.midi.MidiFileReader
import com.pianopro.core.model.Score
import com.pianopro.core.musicxml.MusicXmlWriter
import com.pianopro.core.notation.PopArranger
import com.pianopro.core.notation.SongBook
import com.pianopro.core.notation.WrittenPiece
import com.pianopro.core.technique.TechniqueGenerator
import com.pianopro.core.progress.EvalRecord
import com.pianopro.core.progress.SessionKind
import com.pianopro.core.progress.SessionPlanner
import com.pianopro.core.progress.UserProfile
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SchoolCourseTest {
    private val c = SchoolCourse.course

    private fun scoreOf(p: Piece): Score? = when (val s = p.source) {
        is PieceSource.Escrita -> WrittenPiece.build(s.spec, p.title)
        is PieceSource.Tecnica -> TechniqueGenerator.build(s.spec)
        is PieceSource.Cancion -> SongBook.build(s.songId, s.arrangement, s.transpose)
        is PieceSource.Pop -> if (s.spec.songId == null && s.spec.melody == null && s.spec.chords.isBlank()) null else PopArranger.build(s.spec, p.title)
        is PieceSource.Repertorio -> s.apply(MidiFileReader.read(java.io.File("../app/src/main/assets/${s.assetPath}").readBytes(), p.title))
        else -> null
    }

    @Test fun piezasCorrectas() {
        val items = c.units.flatMap { it.step.items }
        assertEquals(items.size, items.map { it.id }.toSet().size, "ids de elementos repetidos")
        val pieces = items.flatMap { it.options }
        for ((id, ps) in pieces.groupBy { it.id }) assertTrue(ps.map { it.source to it.maxTempo }.distinct().size == 1, "id $id con piezas distintas")
        println("${c.units.size} unidades (${c.countLabel()}), ${items.size} elementos, ${pieces.distinctBy { it.id }.size} piezas")
        java.io.File("build/esc-xml").mkdirs()
        for (p in pieces.distinctBy { it.id }) {
            if (p.source is PieceSource.Oido) continue
            val s = scoreOf(p) ?: error("sin partitura: ${p.id}")
            assertTrue(s.notes.isNotEmpty(), p.id)
            assertTrue(s.notes.all { it.pitch in 28..100 }, p.id)
            if (p.source is PieceSource.Escrita) {
                val xml = MusicXmlWriter.write(s)
                java.io.File("build/esc-xml/${p.id}.xml").writeText(xml)
            }
        }
    }

    private fun report(course: UnitCourse, perWeek: Double) {
        val est = StudyTime.estimate(course) { p -> runCatching { scoreOf(p) }.getOrNull() }
        var total = 0.0
        for (e in est) {
            total += e.minutes
            println("TIEMPO ${course.id} ${e.unitId} ${e.title.take(40).padEnd(40)} ${e.minutes.toInt()} min (${"%.1f".format(e.minutes / perWeek)} sem) " +
                e.parts.entries.joinToString { "${it.key.name.lowercase()} ${it.value.toInt()}" })
        }
        println("TIEMPO ${course.id} TOTAL ${total.toInt()} min = ${"%.1f".format(total / perWeek)} semanas de ${perWeek.toInt()} min")
    }

    @Test fun tiempoDeEstudio() {
        // 5 sesiones a la semana, menos un 15 % para el repaso espaciado
        report(c, 5 * c.dailyMinutes * 0.85)
        report(ModernCourse.course, 5 * ModernCourse.course.dailyMinutes * 0.85)
        val est = StudyTime.estimate(c) { p -> runCatching { scoreOf(p) }.getOrNull() }
        for (e in est.filter { !com.pianopro.core.curriculum.UnitCourses.unit(it.unitId)!!.isReview }) assertTrue(e.minutes >= 5 * c.dailyMinutes * 0.85 * 0.9, "${e.unitId} se queda corta: ${e.minutes.toInt()} min")
    }

    @Test fun sesionConRutina() {
        val now = 1_800_000_000_000L; val day = 24L * 3600 * 1000
        val u11 = c.units[0]
        val hist = u11.step.items.filter { !it.optional }.flatMap { it -> it.options.map { o -> EvalRecord(it.id, o.id, o.title, now - 3 * day, 8.0, true, 80.0, 80.0, "Ambas manos") } }
        val u0 = UserProfile("u", "Ana", 0, history = hist)
        val t = SessionPlanner.plan(u0, c, now, now - 1000)
        println(t.map { "${it.kind}: ${it.title} (${it.minutes} min)" })
        // El camino empieza por la clase de la unidad 2 y su primer ejercicio; la rutina va aparte (extra)
        assertEquals(SessionKind.CLASE, t.first().kind); assertEquals(c.units[1].id, t.first().stepId)
        assertEquals(c.units[1].step.items.first { !it.optional }.id, t[1].itemId)
        assertTrue(t.any { it.kind == SessionKind.RUTINA && it.stepId == u11.id && it.extra })
        assertTrue(t.any { it.label == ItemKind.LECTURA.etiqueta })
        // Al día siguiente, otra técnica de la rutina (rota)
        val hist2 = hist + c.units[1].step.items.filter { it.kind == ItemKind.TECNICA }.flatMap { it -> it.options.map { o -> EvalRecord(it.id, o.id, o.title, now - day, 8.0, true, 80.0, 80.0, "Ambas manos") } }
        val a = SessionPlanner.plan(u0.copy(history = hist2), c, now, now - 1000).filter { it.kind == SessionKind.RUTINA }.map { it.pieceId }
        val b = SessionPlanner.plan(u0.copy(history = hist2), c, now + day, now + day - 1000).filter { it.kind == SessionKind.RUTINA }.map { it.pieceId }
        println("rutina hoy $a, mañana $b")
        assertEquals(1, a.size); assertEquals(1, b.size)
        val week = (0..6).map { d -> SessionPlanner.plan(u0.copy(history = hist2), c, now + d * day, now + d * day - 1000).first { it.kind == SessionKind.RUTINA }.pieceId }
        assertTrue(week.toSet().size > 1, "la rutina rota: $week")
    }

    @Test fun rutinaRelacionada() {
        val now = 1_800_000_000_000L; val day = 24L * 3600 * 1000
        val u33 = c.units.indexOfFirst { it.id == "esc-p33" }
        val hist = c.units.take(u33).flatMap { u -> u.step.items.filter { !it.optional }.flatMap { it -> it.options.map { o -> EvalRecord(it.id, o.id, o.title, now - 3 * day, 8.0, true, 80.0, 80.0, "Ambas manos") } } } +
            c.units[u33].step.items.filter { it.kind == ItemKind.TECNICA }.flatMap { it -> it.options.map { o -> EvalRecord(it.id, o.id, o.title, now - day, 8.0, true, 80.0, 80.0, "Ambas manos") } }
        val u = UserProfile("u", "Ana", 0, history = hist, reviews = doneReviews(c.units.take(u33)))
        for (d in 0..3) {
            val r = SessionPlanner.plan(u, c, now + d * day, now + d * day - 1000).filter { it.kind == SessionKind.RUTINA }.map { it.title }
            println("unidad 33, día $d: $r")
            assertTrue(r.any { it.contains("Escala") })
        }
    }
}
