package com.pianopro.core

import com.pianopro.core.curriculum.UnitCourses
import com.pianopro.core.eval.Evaluator
import com.pianopro.core.eval.Performance
import com.pianopro.core.eval.PlayedNote
import com.pianopro.core.eval.SpokenResult
import com.pianopro.core.model.Hand
import com.pianopro.core.model.Score
import com.pianopro.core.model.ScoreNote
import com.pianopro.core.model.TempoChange
import com.pianopro.core.voice.SpokenText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Lo que la app dice en voz alta: el resultado de la evaluación y la teoría. */
class SpokenTest {
    /** 16 compases de 4/4 a dos manos. */
    private val score = Score("obra", (0 until 64).map { i -> ScoreNote(60 + (i * 2 + i / 8 * 3) % 11, i.toDouble(), 1.0) } +
        (0 until 32).map { i -> ScoreNote(43 + (i * 3 + i / 4) % 8, i * 2.0, 2.0, hand = Hand.LEFT) }, listOf(TempoChange(0.0, 80.0)))

    private fun say(bad: Set<Double> = emptySet(), speed: Double = 1.0, pauseAt: Double? = null, until: Double = 999.0, jitter: (Double) -> Double = { 0.0 }): String {
        val perf = Performance(score.notes.filter { it.startBeat < until }.map { n ->
            val right = n.hand == Hand.RIGHT
            val on = 500 + (score.beatToMs(n.startBeat) + jitter(n.startBeat)) / speed + if (pauseAt != null && n.startBeat >= pauseAt) 3000.0 else 0.0
            PlayedNote(n.pitch + if (right && n.startBeat in bad) 1 else 0, on, on + n.durationBeats * 750 / speed * 0.95, if (right) 78 else 68)
        }.sortedBy { it.onsetMs })
        val r = Evaluator.evaluate(score, perf, targetTempo = 80.0)
        return SpokenResult.of(r, score).also { println("${r.nota} ${r.superado} $it"); check(it) }
    }

    private fun check(t: String) {
        assertTrue(t.length in 20..230, t)
        assertTrue(SpokenText.sentences(t).size in 1..4, t)
        assertFalse(Regex("[%•/]|\\d,\\d").containsMatchIn(t), t)
    }

    @Test fun cleanIsCelebrated() = assertTrue("sin un solo fallo" in say())

    @Test fun mistakesNameTheirBars() {
        // Compases 3 (dos fallos), 6 y 9
        val t = say(setOf(8.0, 9.0, 21.0, 34.0))
        assertTrue("los compases 3, 6 y 9" in t, t)
    }

    @Test fun manyMistakesNameOnlyTheWorstBars() {
        val t = say(setOf(4.0, 8.0, 9.0, 10.0, 20.0, 21.0, 33.0, 40.0, 41.0, 50.0))
        assertTrue("los compases 3, 6 y 11" in t, t)
    }

    @Test fun oneMistakeIsOneBar() = say(setOf(21.0)).let { assertTrue("el compás 6" in it, it) }
    @Test fun stoppingIsTold() = say(pauseAt = 24.0).let { assertTrue("Te has parado en el compás 7" in it, it) }
    @Test fun slowAsksForTempo() = say(speed = 0.7).let { assertTrue("sube el tempo" in it, it) }
    @Test fun unfinishedAsksForTheEnd() = say(until = 32.0).let { assertTrue("llegar al final" in it, it) }
    @Test fun unevenRhythm() { val t = say(jitter = { b -> if (b in 16.0..23.5 && b % 2 == 1.0) 430.0 else 0.0 }); assertTrue("el ritmo en los compases 5 y 6" in t, t) }

    @Test fun nothingPlayed() {
        val r = Evaluator.evaluate(score, Performance(emptyList()))
        assertTrue(SpokenResult.of(r, score).startsWith("No se ha detectado"))
    }

    /** Un resultado sin fallos que no contó como superado (una sola mano, un arreglo o una evaluación antigua). */
    private fun notCounted(vararg advice: String): String {
        val perf = Performance(score.notes.map { n -> val on = 500 + score.beatToMs(n.startBeat)
            PlayedNote(n.pitch, on, on + n.durationBeats * 750 * 0.95, if (n.hand == Hand.RIGHT) 78 else 68) }.sortedBy { it.onsetMs })
        val r = Evaluator.evaluate(score, perf, targetTempo = 80.0)
        assertTrue(r.superado && r.motivosNoSuperado.isEmpty())
        return SpokenResult.of(r.copy(superado = false, dominada = false, consejos = advice.toList()), score)
    }

    @Test fun notCountedWithoutReasonAsksToTryAgain() {
        val t = notCounted("Sonido: el ataque es irregular (unas notas suenan mucho más fuertes que otras).")
        assertTrue("Vuelve a evaluarla" in t, t)
        assertFalse("Sonido:" in t, t)
    }

    @Test fun oneHandSaysWhatIsMissing() {
        val a = "Has evaluado solo la mano derecha. Para superar la pieza tócala con las dos manos."
        val t = notCounted(a)
        assertTrue(t.endsWith(a), t)
    }

    @Test fun symbolsBecomeWords() {
        assertEquals("Fa sostenido, La", SpokenText.clean("«Fa#–La»"))
        assertEquals("Si bemol, Re, Fa", SpokenText.clean("Si♭-Re-Fa"))
        assertEquals("El sostenido sube", SpokenText.clean("El sostenido (♯) sube"))
        assertEquals("2 más 1 son 3 pulsos", SpokenText.clean("2 + 1 = 3 pulsos"))
        assertEquals("4 por 4 al 60 por ciento, dedos 1, 3, 5", SpokenText.clean("4/4 al 60 %, dedos 1-3-5"))
        assertEquals("Do mayor, Do, Mi, Sol", SpokenText.clean("Do mayor = Do + Mi + Sol"))
        assertEquals("A menor siete y G siete", SpokenText.clean("Am7 y G7"))
        assertEquals("primero, cuarto y quinto", SpokenText.clean("I, IV y V"))
        assertEquals("La mano, por ejemplo, va a compases 3 a 5", SpokenText.clean("La mano, p. ej., va a compases 3–5"))
        assertEquals(listOf("Uno.", "¿Dos?", "opus 10 número 3."), SpokenText.sentences("Uno. ¿Dos? Op. 10 n.º 3."))
    }

    /** Ninguna clase deja signos que la voz se saltaría o leería mal, ni frases más largas de lo que admite el sintetizador. */
    @Test fun everyLessonCanBeRead() {
        val odd = sortedMapOf<String, String>()
        for (c in UnitCourses.all) for (u in c.units) for (t in u.lesson.sections.flatMap { listOf(it.title, it.text) } + u.lesson.practice)
            for (s in SpokenText.sentences(t)) {
                assertTrue(s.length < 1500, s)
                Regex("[^\\p{L}\\p{N}\\s.,;:()¿?¡!'\"ªº…-]|\\d-\\d|\\b(?:Do|Re|Mi|Fa|Sol|La|Si|[A-G])-\\p{Lu}").findAll(s).forEach { odd.putIfAbsent(it.value, s) }
            }
        System.getenv("LEER")?.let { f -> java.io.File(f).writeText(UnitCourses.all.flatMap { it.units }.flatMap { it.lesson.sections }.flatMap { SpokenText.sentences(it.title + ". " + it.text) }.joinToString("\n")) }
        assertTrue(odd.isEmpty(), odd.entries.joinToString("\n"))
    }
}
