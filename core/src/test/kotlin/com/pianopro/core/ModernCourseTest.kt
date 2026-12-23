package com.pianopro.core

import com.pianopro.core.curriculum.CurriculumData
import com.pianopro.core.curriculum.ModernCourse
import com.pianopro.core.curriculum.PieceSource
import com.pianopro.core.model.Hand
import com.pianopro.core.musicxml.MusicXmlWriter
import com.pianopro.core.notation.PopArranger
import com.pianopro.core.notation.PopSongs
import com.pianopro.core.progress.EvalRecord
import com.pianopro.core.progress.SessionKind
import com.pianopro.core.progress.SessionPlanner
import com.pianopro.core.progress.UserProfile
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ModernCourseTest {
    private val c = ModernCourse.course

    @Test fun piezasCorrectas() {
        val items = c.units.flatMap { it.step.items }
        assertEquals(items.size, items.map { it.id }.toSet().size, "ids de elementos repetidos")
        val pieces = items.flatMap { it.options }
        // Misma id = misma pieza
        for ((id, ps) in pieces.groupBy { it.id }) assertTrue(ps.map { it.source }.distinct().size == 1, "id $id con piezas distintas")
        val others = CurriculumData.courses.flatMap { it.steps } .flatMap { it.items }.flatMap { it.options }.map { it.id }.toSet()
        assertTrue(pieces.none { it.id in others })
        println("${c.units.size} unidades, ${items.size} elementos, ${pieces.distinctBy { it.id }.size} piezas")
        for (p in pieces.distinctBy { it.id }) {
            if (p.source is PieceSource.Oido || p.id.startsWith("pop-tuya-")) continue
            val spec = (p.source as PieceSource.Pop).spec
            val s = PopArranger.build(spec, p.title)
            assertTrue(s.notes.isNotEmpty(), p.id)
            assertTrue(s.chords.isNotEmpty(), p.id)
            assertTrue(s.notes.all { it.pitch in 36..90 }, "${p.id}: notas fuera de rango ${s.notes.minOf { it.pitch }}-${s.notes.maxOf { it.pitch }}")
            val xml = MusicXmlWriter.write(s)
            val harm = Regex("<harmony>").findAll(xml).count()
            println("${p.id}: ${s.notes.size} notas, banda ${s.backing.size}, cifrado ${s.chords.size} (escritos $harm), ${s.totalMeasures()} compases")
            assertEquals(s.chords.size, harm, "${p.id}: cifrado sin escribir")
            java.io.File("build/pop-xml").mkdirs(); java.io.File("build/pop-xml/${p.id}.xml").writeText(xml)
        }
        for (s in PopSongs.songs + com.pianopro.core.notation.ModernSongs.songs + com.pianopro.core.notation.SightSongs.songs) assertEquals(
            PopArranger.parseProgression(s.chords).size,
            com.pianopro.core.notation.SimpleNotation.parse(s.melody, Hand.RIGHT, s.beatsPerMeasure.toDouble()).let { ns ->
                Math.ceil(ns.maxOf { it.startBeat + it.durationBeats } / s.beatsPerMeasure - 1e-6).toInt() }, "compases de ${s.id}")
    }

    @Test fun inversionesCercanas() {
        val s = PopArranger.build(com.pianopro.core.notation.PopSpec(com.pianopro.core.notation.PopStyle.BLOQUES, chords = "C | F | G | C"))
        val rh = s.notes.filter { it.hand == Hand.RIGHT }.groupBy { it.startBeat }.toSortedMap().values.map { g -> g.map { it.pitch }.sorted() }
        println(rh)
        assertEquals(listOf(60, 64, 67), rh[0])
        assertEquals(listOf(60, 65, 69), rh[1])   // F en segunda inversión (Do-Fa-La)
        assertEquals(listOf(59, 62, 67), rh[2])   // G en primera inversión (Si-Re-Sol)
    }

    @Test fun sesion() {
        val now = 1_800_000_000_000L
        val day = 24L * 3600 * 1000
        val u0 = UserProfile("u", "Ana", 0)
        val t0 = SessionPlanner.plan(u0, c, now, now - 1000)
        println(t0.map { "${it.kind}: ${it.title} (${it.minutes} min)" })
        assertEquals(SessionKind.CLASE, t0.first().kind)
        // Supera la unidad 11 hace 3 días: hoy toca repasar algo de ella
        val u11 = c.units.first()
        val hist = u11.step.items.flatMap { it -> it.options.map { o -> EvalRecord(it.id, o.id, o.title, now - 3 * day, 8.0, true, 80.0, 80.0, "Ambas manos") } }
        val t1 = SessionPlanner.plan(u0.copy(history = hist), c, now, now - 1000)
        println(t1.map { "${it.kind}: ${it.title} (${it.minutes} min)" })
        assertTrue(t1.any { it.kind == SessionKind.REPASO })
        assertTrue(t1.any { it.kind == SessionKind.NUEVO && it.stepId == c.units[1].id })
        // En la unidad 12, la canción por escalones empieza por el paso al 60 %
        val u12 = c.units[1]
        val hist2 = hist + u12.step.items.filter { it.kind != com.pianopro.core.curriculum.ItemKind.CANCION }.flatMap { it -> it.options.map { o -> EvalRecord(it.id, o.id, o.title, now - day, 8.0, true, 80.0, 80.0, "Ambas manos") } }
        val t2 = SessionPlanner.plan(u0.copy(history = hist2), c, now, now - 1000)
        println(t2.map { "${it.kind}: ${it.title} -> ${it.pieceId}" })
        assertTrue(t2.any { it.kind == SessionKind.NUEVO && it.pieceId?.endsWith("-t60") == true })
    }
}
