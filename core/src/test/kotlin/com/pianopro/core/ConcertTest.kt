package com.pianopro.core

import com.pianopro.core.concert.ConcertPiece
import com.pianopro.core.concert.ConcertRecord
import com.pianopro.core.concert.ConcertReview
import com.pianopro.core.concert.PieceGrade
import com.pianopro.core.concert.Recital
import com.pianopro.core.concert.StageEnd
import com.pianopro.core.eval.Evaluator
import com.pianopro.core.eval.Performance
import com.pianopro.core.eval.PerformanceRecorder
import com.pianopro.core.eval.PlayedNote
import com.pianopro.core.eval.ScoreFollower
import com.pianopro.core.model.Score
import com.pianopro.core.model.ScoreNote
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ConcertTest {
    /** Melodía sin trozos repetidos: si los tuviera, una parte tocada podría encajar en otro sitio. */
    private val score = Score("Melodía", listOf(60, 62, 64, 65, 67, 65, 64, 62, 67, 69, 71, 72, 71, 67, 65, 69, 72, 74, 76, 74, 71, 69, 65, 62, 64, 60, 67, 72, 69, 64, 62, 60)
        .mapIndexed { i, p -> ScoreNote(p, i.toDouble(), 1.0) })

    /** Toca la partitura; [stopAt] = nota ante la que se para 4 s; [wrongEvery] = falla una de cada tantas; [notes] = cuántas toca. */
    private fun play(speed: Double = 1.0, stopAt: Int = -1, wrongEvery: Int = 0, notes: Int = 32): Performance {
        val beat = 600.0 / speed
        return Performance(score.notes.take(notes).mapIndexed { i, n ->
            val t = i * beat + if (stopAt in 1..i) 4000.0 else 0.0
            PlayedNote(if (wrongEvery > 0 && i % wrongEvery == 1) n.pitch + 6 else n.pitch, t, t + beat * 0.95, 80)
        })
    }
    private fun piece(title: String, p: Performance?) = ConcertPiece(title, p?.let { Evaluator.evaluate(score, it) }, score)

    @Test fun programaLimpioListo() {
        val r = ConcertReview.of(listOf(piece("A", play()), piece("B", play()), piece("C", play())))
        assertEquals(3, r.tocadas)
        assertTrue(r.nota >= 9, "nota ${r.nota}")
        assertTrue(r.veredicto.startsWith("¡Programa listo!"), r.veredicto)
        assertTrue(r.bien.any { "ni una vez" in it }, r.bien.toString())
        assertTrue(r.mejorar.isEmpty(), r.mejorar.toString())
    }

    @Test fun unParonSeCuentaConSuCompas() {
        val r = ConcertReview.of(listOf(piece("A", play()), piece("B", play(stopAt = 16))))
        assertTrue(r.mejorar.any { "«B»" in it && "te has parado" in it && "compás" in it }, r.mejorar.toString())
        assertFalse(r.bien.any { "parado" in it })
        assertFalse(r.veredicto.startsWith("¡Programa listo!"))
    }

    @Test fun obrasSaltadasNoBajanLaNotaPeroSeDicen() {
        val r = ConcertReview.of(listOf(piece("A", play()), piece("B", null)))
        assertEquals(1, r.tocadas); assertEquals(2, r.total)
        assertTrue(r.nota >= 9)
        assertEquals("Aún no has tocado el programa entero.", r.veredicto)
        assertTrue(r.mejorar.any { "«B»" in it && "No cuenta en la nota" in it })
        assertEquals("No has tocado ninguna obra.", ConcertReview.of(listOf(piece("A", null))).veredicto)
    }

    @Test fun nerviosAlEmpezarYCansancioAlFinal() {
        val bad = play(wrongEvery = 4)
        assertTrue(ConcertReview.of(listOf(piece("A", bad), piece("B", play()), piece("C", play()))).mejorar.any { "primera obra" in it })
        assertTrue(ConcertReview.of(listOf(piece("A", play()), piece("B", play()), piece("C", bad), piece("D", bad))).mejorar.any { "de más a menos" in it })
    }

    @Test fun obraAMediasYDemasiadoRapida() {
        val half = ConcertReview.of(listOf(piece("A", play()), piece("B", play(notes = 14))))
        assertTrue(half.mejorar.any { "«B»: no has llegado al final" in it }, half.mejorar.toString())
        assertTrue(ConcertReview.of(listOf(piece("A", play(speed = 1.4)))).mejorar.any { "corrido" in it })
        // Si el curso pide menos que la partitura, tocarla al tempo escrito no es correr
        val written = Evaluator.evaluate(score, play()).copy(tempoObjetivo = score.baseTempo * 0.7)
        assertTrue(ConcertReview.of(listOf(ConcertPiece("A", written, score))).mejorar.none { "corrido" in it })
    }

    @Test fun soloSePasaDeObraAlTerminarla() {
        val f = ScoreFollower(score)
        score.notes.take(20).forEach { f.onNote(it.pitch, it.startBeat * 600) }
        assertFalse(StageEnd.finished(f.reachedEnd, f.progress, 0, 60_000.0), "un parón no saca la siguiente")
        score.notes.drop(20).forEach { f.onNote(it.pitch, it.startBeat * 600) }
        assertTrue(f.reachedEnd)
        assertFalse(StageEnd.finished(true, 1.0, 1, 10_000.0), "con el último acorde pisado se espera")
        assertFalse(StageEnd.finished(true, 1.0, 0, 1000.0))
        assertTrue(StageEnd.finished(true, 1.0, 0, 2600.0))
    }

    @Test fun pianoDesconectadoConTeclasPulsadas() {
        val r = PerformanceRecorder()
        r.noteOn(60, 80, 0.0); r.noteOn(64, 80, 10.0); r.noteOff(60, 500.0)
        assertFalse(StageEnd.finished(true, 1.0, r.openCount(), 10_000.0))
        r.releaseAll(900.0)
        assertTrue(StageEnd.finished(true, 1.0, r.openCount(), 2600.0), "sin teclas abiertas pasa sola")
        assertEquals(listOf(500.0, 900.0), r.finish(5000.0).notes.map { it.offsetMs }, "la nota acaba al desconectarse")
    }

    @Test fun recitalOrdenYGuardado() {
        val r = Recital("1", "Videojuegos").add(listOf("fun-a", "fun-b", "fun-x", "fun-c")).add(listOf("fun-a", "fun-d"))
        assertEquals(listOf("fun-a", "fun-b", "fun-x", "fun-c", "fun-d"), r.pieces)
        // «c» sube por encima de «b» aunque entre medias haya una canción borrada, que no se ve
        val up = r.move("fun-c", -1, setOf("fun-x"))
        assertEquals(listOf("fun-a", "fun-c", "fun-b", "fun-d"), up.pieces.filter { it != "fun-x" })
        assertTrue("fun-x" in up.pieces)
        assertEquals(r, r.move("fun-a", -1)); assertEquals(r, r.move("fun-d", 1)); assertEquals(r, r.move("nada", 1))
        val played = up.played(ConcertRecord(5L, 8.25, listOf(PieceGrade("A", 8.25), PieceGrade("B", null))))
        assertEquals(listOf(played), Recital.decode(Recital.encode(listOf(played))))
        assertEquals(Recital.MAX_CONCERTS, (1..50).fold(r) { a, i -> a.played(ConcertRecord(i.toLong(), 5.0, emptyList())) }.concerts.size)
    }
}
