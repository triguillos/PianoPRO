package com.pianopro.core

import com.pianopro.core.curriculum.CurriculumData
import com.pianopro.core.curriculum.MethodsData
import com.pianopro.core.curriculum.PieceSource
import com.pianopro.core.midi.MidiFileReader
import com.pianopro.core.model.Hand
import com.pianopro.core.notation.SongBook
import com.pianopro.core.progress.EvalRecord
import com.pianopro.core.progress.ProgressCalculator
import com.pianopro.core.progress.UserProfile
import com.pianopro.core.technique.TechniqueGenerator
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MethodsTest {
    private val assets = listOf("../app/src/main/assets", "app/src/main/assets").map { File(it) }.first { it.exists() }

    @Test fun idsUnicosYPiezasCargables() {
        val items = MethodsData.allLessons.flatMap { it.items }
        assertEquals(items.size, items.map { it.id }.toSet().size, "ids de elementos repetidos")
        // ningún id de método choca con el programa
        val progIds = CurriculumData.courses.flatMap { c -> c.steps.flatMap { s -> s.items.map { it.id } } }.toSet()
        assertTrue(items.none { it.id in progIds })
        for (m in MethodsData.methods) {
            println("== ${m.title}: ${m.lessons.size} lecciones")
            for (l in m.lessons) for (it in l.items) {
                assertTrue(it.options.isNotEmpty(), it.id)
                assertTrue(it.required <= it.options.size, it.id)
                assertEquals(it, CurriculumData.item(it.id))
                for (p in it.options) {
                    val sc = when (val s = p.source) {
                        is PieceSource.Repertorio -> s.apply(MidiFileReader.read(File(assets, s.assetPath).readBytes(), p.title))
                        is PieceSource.Cancion -> SongBook.build(s.songId, s.arrangement, s.transpose)
                        is PieceSource.Tecnica -> TechniqueGenerator.build(s.spec)
                        else -> null
                    }
                    if (sc != null) {
                        assertTrue(sc.notes.isNotEmpty(), p.id)
                        val r = sc.notes.count { it.hand == Hand.RIGHT }; val lft = sc.notes.size - r
                        println("   ${l.number}.${it.id.substringAfterLast('-')} ${p.id.padEnd(34)} notas=${sc.notes.size} MD=$r MI=$lft tempo=${sc.baseTempo.toInt()}→${p.maxTempo?.toInt()} ${"%.0f".format(sc.notes.maxOf { n -> n.startBeat + n.durationBeats })} negras")
                    }
                    assertEquals(p.id, CurriculumData.allPieces[p.id]?.id)
                }
            }
        }
    }

    @Test fun progresoDeMetodo() {
        val m = MethodsData.method("met-canciones")
        val l1 = m.lessons[0]
        var u = UserProfile("u", "x", 0)
        val calc0 = ProgressCalculator(u)
        assertEquals(0.0, calc0.methodProgress(m))
        assertEquals(l1.items[0].id, calc0.methodNext(m)!!.second.id)
        // una pieza superada en otro sitio cuenta en el método
        val p = l1.items[1].options[0]
        u = u.copy(history = listOf(EvalRecord("otro", p.id, p.title, 1, 8.0, true, 80.0, 80.0, "Ambas manos")))
        val calc = ProgressCalculator(u)
        assertTrue(calc.methodProgress(m) > 0.0)
        // el nivel manual del programa no convalida lecciones de métodos
        val u2 = UserProfile("u", "x", 0, manualLevel = com.pianopro.core.progress.LevelRef("eb2", 3))
        assertEquals(0.0, ProgressCalculator(u2).methodProgress(m))
    }
}
