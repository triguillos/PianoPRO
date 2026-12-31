package com.pianopro.core

import com.pianopro.core.model.Hand
import com.pianopro.core.model.HandSelection
import com.pianopro.core.model.Score
import com.pianopro.core.model.ScoreNote
import com.pianopro.core.model.TempoChange
import com.pianopro.core.practice.PracticePlan
import com.pianopro.core.tutor.HandShare
import com.pianopro.core.practice.Known
import com.pianopro.core.practice.PhraseFinder
import com.pianopro.core.tutor.Lesson
import com.pianopro.core.tutor.LessonKnown
import com.pianopro.core.tutor.LessonPlace
import com.pianopro.core.tutor.StepRules
import com.pianopro.core.tutor.SongTutor
import com.pianopro.core.tutor.Technique
import com.pianopro.core.tutor.WrittenLessons
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SongTutorTest {
    private val R = Hand.RIGHT
    private val L = Hand.LEFT
    private fun score(notes: List<ScoreNote>, bpm: Double = 100.0, num: Int = 4) = Score("Prueba", notes.sortedBy { it.startBeat }, listOf(TempoChange(0.0, bpm)), num, 4)

    private fun check(l: Lesson) {
        assertTrue(l.steps.size >= 3)
        assertEquals(l.steps.size, l.steps.map { it.id }.distinct().size, "ids repetidos")
        for (s in l.steps + l.extras) {
            assertTrue(s.drills.isNotEmpty(), s.id)
            for (d in s.drills) {
                assertTrue(d.score.notes.isNotEmpty(), "${s.id} ${d.label}")
                assertTrue(d.score.notes.all { it.startBeat >= -1e-6 && it.durationBeats > 0 }, "${s.id} ${d.label}")
                if (!d.listenOnly) assertTrue(PracticePlan(d.score, HandSelection.BOTH, 1, d.score.totalMeasures()).steps.isNotEmpty(), "${s.id} ${d.label}")
            }
        }
    }

    @Test fun `un pasaje rapido trae los ritmos, los grupos y lento con rapido`() {
        val scale = listOf(60, 62, 64, 65, 67, 69, 71, 72, 74, 76, 77, 79, 81, 83, 84, 86)
        val l = SongTutor.lesson(score((0 until 4).flatMap { b -> scale.mapIndexed { i, p -> ScoreNote(p, b * 4 + i * 0.25, 0.25, 80, R) } + ScoreNote(48, b * 4.0, 4.0, 70, L) }, 120.0))
        check(l)
        val t = l.steps.flatMap { it.techniques }.toSet()
        for (x in listOf(Technique.BLOQUES, Technique.MUY_LENTO, Technique.LARGO_CORTO, Technique.GRUPOS, Technique.ACENTOS, Technique.DESDE_EL_FINAL, Technique.LENTO_RAPIDO, Technique.ESCALERA)) assertTrue(x in t, x.name)
    }

    @Test fun `un acorde que una mano no alcanza se reparte si la otra esta libre`() {
        // Bajo en la izquierda y, después, un acorde de dos octavas escrito entero para la derecha
        val s = score((0 until 8).flatMap { b -> listOf(ScoreNote(38, b * 3.0, 1.0, 70, L)) + listOf(50, 57, 62, 74).map { ScoreNote(it, b * 3 + 1.0, 2.0, 70, R) } }, 70.0, 3)
        val r = HandShare.improve(s) { 60 / 70.0 }
        assertEquals(8, r.moved.size)
        assertTrue(r.score.notes.groupBy { it.startBeat to it.hand }.values.all { g -> g.maxOf { it.pitch } - g.minOf { it.pitch } <= 12 })
        val l = SongTutor.lesson(s)
        check(l)
        assertTrue(l.steps.any { Technique.REPARTIR in it.techniques })
    }

    @Test fun `con la mano medida, el reparto y los acordes anchos dependen de lo que abarca`() {
        val s = score((0 until 8).flatMap { b -> listOf(ScoreNote(40, b * 3.0, 1.0, 70, L)) + listOf(60, 64, 67, 72).map { ScoreNote(it, b * 3 + 1.0, 2.0, 70, R) } }, 70.0, 3)
        assertTrue(HandShare.improve(s) { 60 / 70.0 }.moved.isEmpty())
        val small = com.pianopro.core.tutor.Reach(9, 9)
        val r = HandShare.improve(s, small) { 60 / 70.0 }
        assertEquals(8, r.moved.size)
        assertTrue(r.score.notes.groupBy { it.startBeat to it.hand }.values.all { g -> g.maxOf { it.pitch } - g.minOf { it.pitch } <= 9 })
        check(SongTutor.lesson(s, reach = small))
    }

    @Test fun `una tecla blanca ajena a la tonalidad se llama por su nombre`() {
        val k = com.pianopro.core.analysis.PieceAnalyzer.Key(0, true, -3)
        assertEquals("Mi", com.pianopro.core.analysis.PieceAnalyzer.spell(64, k))
        assertEquals("Mi♭", com.pianopro.core.analysis.PieceAnalyzer.spell(63, k))
        assertEquals("Si", com.pianopro.core.analysis.PieceAnalyzer.spell(71, k))
    }

    @Test fun `las frases repetidas no se vuelven a ensenar`() {
        val a = listOf(60, 64, 67, 64, 65, 69, 67, 62); val b = listOf(72, 71, 69, 67, 65, 64, 62, 60)
        fun four(p: List<Int>, at: Double) = (0 until 16).map { ScoreNote(p[it % 8] + (if (it > 11) 1 else 0), at + it, 1.0, 80, R) } + (0 until 4).map { ScoreNote(48, at + it * 4, 4.0, 60, L) }
        val l = SongTutor.lesson(score(four(a, 0.0) + four(a, 16.0) + four(b, 32.0) + four(a, 48.0)))
        check(l)
        assertTrue(l.chapters.any { "Ya la sabes" in it.subtitle })
    }

    @Test fun `una sola mano, una sola nota y vacia no fallan`() {
        check(SongTutor.lesson(score((0 until 16).map { ScoreNote(60 + it % 5, it.toDouble(), 1.0, 80, R) })))
        SongTutor.lesson(score(listOf(ScoreNote(60, 0.0, 1.0, 80, R))))
        assertTrue(SongTutor.lesson(score(emptyList())).chapters.isEmpty())
    }

    @Test fun `los compases con fallos tienen su propio capitulo`() {
        val l = SongTutor.lesson(score((0 until 32).map { ScoreNote(60 + it % 7, it.toDouble(), 1.0, 80, R) }), errors = mapOf(3 to 5, 6 to 1))
        check(l)
        assertEquals(listOf("fallo-3"), l.chapters.first { it.id == "fallos" }.steps.map { it.id })
    }

    /** La Gymnopédie con los acordes en la mano derecha, como vienen en los ficheros MIDI. */
    private fun gym(short: Boolean): Score {
        val notes = WrittenLessons.GYM_ORDER.toList().withIndex().filter { (i, _) -> !short || i < 39 || i >= 70 }.map { it.value }.flatMapIndexed { bar, k ->
            WrittenLessons.GYM_BARS[k].split(' ').map { t -> val (b, r) = t.split(':'); val i = r.indexOfFirst { it.isLetter() }
                ScoreNote(r.take(i).toInt(), bar * 3 + b.toDouble(), if (b == "0") 3.0 else 1.0, 70, if (r[i] == 'L' && b == "0") L else R) } }
        return score(notes, 76.0, 3)
    }

    @Test fun `la Gymnopedie se reconoce por sus notas y usa su leccion escrita`() {
        for (short in listOf(false, true)) {
            val l = SongTutor.lesson(gym(short)); check(l)
            assertTrue(l.written)
            // Ningún acorde pide a una mano más de una octava ni dos teclas al mismo dedo
            val all = l.steps.first { it.id == "fin-tempo" }.drills.first().score
            for ((k, g) in all.notes.groupBy { it.startBeat to it.hand }) {
                assertTrue(g.maxOf { it.pitch } - g.minOf { it.pitch } <= 14, "$k")
                assertEquals(g.size, g.map { it.finger }.distinct().size, "$k $g")
            }
        }
        assertFalse(SongTutor.lesson(gym(false).let { s -> s.copy(notes = s.notes.map { it.copy(pitch = it.pitch + 2) }) }).written)
    }

    // ---- «De memoria»: un extra, no un paso
    private fun fourPhrases(): Score {
        val a = listOf(60, 64, 67, 64, 65, 69, 67, 62); val b = listOf(72, 71, 69, 67, 65, 64, 62, 60)
        fun four(p: List<Int>, at: Double) = (0 until 16).map { ScoreNote(p[it % 8] + (if (it > 11) 1 else 0), at + it, 1.0, 80, R) } + (0 until 4).map { ScoreNote(48, at + it * 4, 4.0, 60, L) }
        return score(four(a, 0.0) + four(a, 16.0) + four(b, 32.0) + four(a, 48.0))
    }
    private val memory = listOf("fin-memoria", "memoria-obra")

    @Test fun `de memoria es un extra y la leccion se completa sin el`() {
        for (l in listOf(SongTutor.lesson(fourPhrases()), SongTutor.lesson(gym(false)))) {
            check(l)
            assertEquals(memory, l.extras.map { it.id })
            assertTrue(l.extras.all { it.memory })
            assertTrue(l.steps.none { it.memory || it.id in memory })
            assertTrue(l.chapters.none { "memoria" in it.subtitle })
            val all = StepRules.counted(l).map { it.id }.toSet()
            assertTrue(StepRules.pending(l, all).isEmpty())
            assertEquals("todo superado", StepRules.remaining(l, all))
            // Hacerlo tampoco descuenta nada de lo pendiente
            assertEquals(StepRules.pending(l, emptySet()), StepRules.pending(l, memory.toSet()))
        }
    }

    @Test fun `la obra entera de memoria se pide a tempo y con el pulso`() {
        val s = fourPhrases(); val whole = SongTutor.lesson(s).extras.last()
        val goal = whole.drills.single { it.goal }
        assertTrue(goal.timing && !goal.partial)
        assertEquals(s.notes.size, goal.score.notes.size)
        assertFalse(whole.rotate)
        assertEquals("Para que cuente, tócalo sin mirar la partitura.", StepRules.notCounted(whole, goal, com.pianopro.core.tutor.RoundPlayed(100, 1.0, true, true, peeked = true)))
    }

    @Test fun `tocarla de memoria no da la obra por aprendida en Ensayar`() {
        val s = fourPhrases(); val l = SongTutor.lesson(s); val phrases = PhraseFinder.find(s)
        val done = l.extras.flatMap { x -> x.drills.map { StepRules.key(x, it) } + x.id }.toSet()
        assertTrue(LessonKnown.of(l, done, phrases).all { it == Known.NADA })
        assertTrue(LessonKnown.marks(l, 1..s.totalMeasures()).none { it in memory })
        assertTrue((1..s.totalMeasures()).all { b -> LessonPlace.of(l, b..b)?.step?.id !in memory })
    }

    @Test fun `lo superado de memoria antes de la 0_47 sigue superado`() {
        val x = SongTutor.lesson(fourPhrases()).extras.first()
        // Así se guardaba: el paso y una marca por pasaje
        assertTrue(x.rotate)
        val old = x.drills.map { "fin-memoria#Inicio en el compás ${it.sourceBar}" }.toSet()
        assertTrue(StepRules.complete(x, old))
        assertEquals(old + "fin-memoria", StepRules.marks(x, x.drills.first(), emptySet()))
    }

    @Test fun `quien se quedo en De memoria abre bien la leccion`() {
        val l = SongTutor.lesson(fourPhrases()); val all = StepRules.counted(l).map { it.id }
        assertEquals(all.first(), StepRules.resume(l, "fin-memoria", emptySet()))
        assertEquals("fin-tempo", StepRules.resume(l, "fin-memoria", all.toSet() - "fin-tempo"))
        assertEquals(l.steps.last().id, StepRules.resume(l, "fin-memoria", all.toSet() + "fin-memoria"))
        assertEquals(l.steps.first().id, StepRules.resume(l, null, emptySet()))
    }

    @Test fun `una obra de una sola frase tambien se puede tocar de memoria`() {
        val l = SongTutor.lesson(score((0 until 8).map { ScoreNote(60 + it % 5, it.toDouble(), 1.0, 80, R) }))
        assertEquals("memoria-obra", l.extras.last().id)
        assertTrue(l.extras.last().drills.isNotEmpty())
    }
}
