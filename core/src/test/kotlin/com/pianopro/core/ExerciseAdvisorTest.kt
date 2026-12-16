package com.pianopro.core

import com.pianopro.core.analysis.ExerciseAdvisor
import com.pianopro.core.analysis.PieceAnalyzer
import com.pianopro.core.curriculum.PieceSource
import com.pianopro.core.curriculum.SchoolCourse
import com.pianopro.core.midi.MidiFileReader
import com.pianopro.core.notation.SongBook
import com.pianopro.core.technique.TechniqueGenerator
import kotlin.test.Test
import kotlin.test.assertTrue

class ExerciseAdvisorTest {
    @Test fun recomiendaEjercicios() {
        val pieces = SchoolCourse.course.units.flatMap { it.step.items }.flatMap { it.options }.distinctBy { it.id }
            .filter { it.source is PieceSource.Repertorio || it.source is PieceSource.Cancion }.filter { !it.id.contains("-t") || it.id.endsWith("-t100") }.take(40)
        for (p in pieces) {
            val s = when (val src = p.source) {
                is PieceSource.Cancion -> SongBook.build(src.songId, src.arrangement, src.transpose)
                is PieceSource.Repertorio -> src.apply(MidiFileReader.read(java.io.File("../app/src/main/assets/${src.assetPath}").readBytes(), p.title))
                else -> continue
            }
            val a = PieceAnalyzer.analyze(s, p.maxTempo ?: s.baseTempo)
            val r = ExerciseAdvisor.recommend(s, a, p.maxTempo ?: s.baseTempo)
            println("${p.title.take(36).padEnd(36)} -> " + r.joinToString(" | ") { it.spec.title })
            assertTrue(r.isNotEmpty(), p.id)
            for (x in r) assertTrue(TechniqueGenerator.build(x.spec).notes.isNotEmpty(), x.spec.title)
        }
    }
}
