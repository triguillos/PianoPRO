package com.pianopro.core

import com.pianopro.core.curriculum.Piece
import com.pianopro.core.curriculum.PieceSource
import com.pianopro.core.curriculum.SchoolEB1
import com.pianopro.core.curriculum.SchoolEB2
import com.pianopro.core.curriculum.SchoolEB3
import com.pianopro.core.curriculum.SchoolEB4
import com.pianopro.core.curriculum.SchoolEP1
import com.pianopro.core.curriculum.SchoolEP2
import com.pianopro.core.curriculum.SchoolEP3
import com.pianopro.core.curriculum.SchoolEP4
import com.pianopro.core.curriculum.SchoolEP5
import com.pianopro.core.curriculum.SchoolEP6
import com.pianopro.core.curriculum.StudyTime
import com.pianopro.core.curriculum.UnitCourse
import com.pianopro.core.midi.MidiFileReader
import com.pianopro.core.model.Score
import com.pianopro.core.musicxml.MusicXmlWriter
import com.pianopro.core.notation.WrittenPiece
import com.pianopro.core.technique.TechniqueGenerator
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Cursos de Enseñanzas Básicas de la Escuela: piezas correctas y tiempo de estudio suficiente. */
class SchoolEBTest {
    private val courses: List<UnitCourse> = listOf(SchoolEB1.course, SchoolEB2.course, SchoolEB3.course, SchoolEB4.course, SchoolEP1.course, SchoolEP2.course, SchoolEP3.course, SchoolEP4.course, SchoolEP5.course, SchoolEP6.course)
    /** Carpeta con los MIDI de Mutopia descargados (<id>.mid), para medir también esas obras; sin ella se miden solo las demás. */
    private val mutDir = System.getenv("MUT_DIR")?.let { java.io.File(it) }

    private fun scoreOf(p: Piece): Score? = when (val s = p.source) {
        is PieceSource.Escrita -> WrittenPiece.build(s.spec, p.title)
        is PieceSource.Tecnica -> TechniqueGenerator.build(s.spec)
        is PieceSource.Repertorio -> s.apply(MidiFileReader.read(java.io.File("../app/src/main/assets/${s.assetPath}").readBytes(), p.title))
        is PieceSource.Mutopia -> mutDir?.let { java.io.File(it, "${s.id}.mid") }?.takeIf { it.exists() }?.let { MidiFileReader.read(it.readBytes(), p.title) }
        else -> null
    }

    @Test fun piezasCorrectas() {
        for (c in courses) {
            val items = c.units.flatMap { it.step.items }
            assertEquals(items.size, items.map { it.id }.toSet().size, "ids de elementos repetidos en ${c.id}")
            val pieces = items.flatMap { it.options }
            for ((id, ps) in pieces.groupBy { it.id }) assertTrue(ps.map { it.source to it.maxTempo }.distinct().size == 1, "id $id con piezas distintas")
            println("${c.id}: ${c.countLabel()}, ${items.size} elementos, ${pieces.distinctBy { it.id }.size} piezas")
            java.io.File("build/esc-xml").mkdirs()
            for (p in pieces.distinctBy { it.id }) {
                if (p.source is PieceSource.Oido) continue
                if (p.source is PieceSource.Mutopia && mutDir == null) continue
                val s = scoreOf(p) ?: error("sin partitura: ${p.id}")
                assertTrue(s.notes.isNotEmpty(), p.id)
                assertTrue(s.notes.all { it.pitch in 21..108 }, p.id)
                if (p.source is PieceSource.Escrita) java.io.File("build/esc-xml/${p.id}.xml").writeText(MusicXmlWriter.write(s))
            }
        }
    }

    @Test fun tiempoDeEstudio() {
        for (c in courses) {
            val perWeek = 5 * c.dailyMinutes * 0.85
            val est = StudyTime.estimate(c) { p -> runCatching { scoreOf(p) }.getOrNull() }
            var total = 0.0
            for (e in est) {
                total += e.minutes
                println("TIEMPO ${c.id} ${e.unitId} ${e.title.take(40).padEnd(40)} ${e.minutes.toInt()} min (${"%.1f".format(e.minutes / perWeek)} sem) " +
                    e.parts.entries.joinToString { "${it.key.name.lowercase()} ${it.value.toInt()}" })
            }
            println("TIEMPO ${c.id} TOTAL ${total.toInt()} min = ${"%.1f".format(total / perWeek)} semanas de ${perWeek.toInt()} min")
            if (mutDir != null) for (e in est.filter { !it.unitId.endsWith("9") }) assertTrue(e.minutes >= perWeek * 1.5, "${e.unitId} se queda corta: ${e.minutes.toInt()} min")
        }
    }
}
