package com.pianopro.core

import com.pianopro.core.curriculum.CurriculumData
import com.pianopro.core.curriculum.Piece
import com.pianopro.core.curriculum.PieceSource
import com.pianopro.core.eval.EvalKind
import com.pianopro.core.eval.Evaluator
import com.pianopro.core.eval.Performance
import com.pianopro.core.eval.PlayedNote
import com.pianopro.core.eval.ScoreFollower
import com.pianopro.core.midi.MidiFileReader
import com.pianopro.core.model.HandSelection
import com.pianopro.core.model.Score
import com.pianopro.core.notation.SongBook
import com.pianopro.core.notation.WrittenPiece
import com.pianopro.core.practice.GuidedCoach
import com.pianopro.core.practice.GuidedStage
import com.pianopro.core.practice.PhraseFinder
import com.pianopro.core.practice.PracticePlan
import com.pianopro.core.technique.TechniqueGenerator
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Quien toca bien lo que está escrito, en un teclado de verdad, supera la pieza: casos que fallaban al recorrer todo el programa. */
class FairEvaluationTest {
    private val pieces = CurriculumData.allSteps.flatMap { it.items }.flatMap { it.options }.associateBy { it.id }
    private fun score(p: Piece): Score = when (val s = p.source) {
        is PieceSource.Escrita -> WrittenPiece.build(s.spec, p.title)
        is PieceSource.Tecnica -> TechniqueGenerator.build(s.spec)
        is PieceSource.Cancion -> SongBook.build(s.songId, s.arrangement, s.transpose)
        is PieceSource.Repertorio -> s.apply(MidiFileReader.read(File("../app/src/main/assets/${s.assetPath}").readBytes(), p.title))
        else -> error("sin partitura")
    }
    private class Case(val score: Score, val target: Double, val kind: EvalKind)
    private fun case(id: String): Case { val p = pieces.getValue(id); val s = score(p)
        return Case(s, p.maxTempo?.let { minOf(it, s.baseTempo) } ?: s.baseTempo, if (p.source is PieceSource.Tecnica) EvalKind.TECNICA else EvalKind.PIEZA) }

    /** Lo escrito, tocado en un teclado: cada tecla una vez, y se suelta antes de repetirla. [pause] = parón de 3 s a mitad; [until] = hasta dónde. */
    private fun play(c: Case, speed: Double = 1.0, pause: Boolean = false, until: Double = 1.0): Performance {
        val f = speed * c.target / c.score.baseTempo; val last = c.score.notes.maxOf { it.startBeat }
        val groups = c.score.notes.filter { it.startBeat <= last * until }.groupBy { Math.round(it.startBeat * 96) }.toSortedMap().values.toList()
        val out = ArrayList<PlayedNote>()
        groups.forEachIndexed { i, g -> for ((p, same) in g.groupBy { it.pitch }) { val n = same.maxBy { it.durationBeats }
            val on = c.score.beatToMs(n.startBeat, f); val shift = if (pause && i >= groups.size * 2 / 5) 3000.0 else 0.0
            out += PlayedNote(p, on + shift, on + shift + (c.score.beatToMs(n.startBeat + n.durationBeats, f) - on) * 0.95, n.velocity) } }
        out.sortBy { it.onsetMs }
        for (i in out.indices) (i + 1 until out.size).firstOrNull { out[it].pitch == out[i].pitch }?.let { k ->
            if (out[k].onsetMs < out[i].offsetMs + 25) out[i] = out[i].copy(offsetMs = maxOf(out[i].onsetMs + 15, out[k].onsetMs - 25)) }
        return Performance(out)
    }
    private fun eval(c: Case, p: Performance) = Evaluator.evaluate(c.score, p, c.kind, c.target)

    @Test fun loBienTocadoSeSupera() {
        for (id in listOf(
            "tec-eb1-p3-t2",                 // movimiento contrario: los dos pulgares en la misma tecla
            "esc-can-aura-lee-mj-quintas-76", "esc-can-korobeiniki-mj-bajo-88-t80",
            "ep4-tec-12-1",                  // escala rápida: lo que dura cada nota
            "ep1-rep-debussy-pastorcillo-40", "esc3-rep-haydn-sonata-sol-xvi8-100", "rep-bartok-pn-08",   // cambios de tempo y calderones
            "esc1-rep-schytte-op160-96",     // el 120 de fábrica del MIDI en la anacrusa
            "esc4-rep-grieg-melodia-popular-88",   // el pedal no se ve en la partitura
        )) { val c = case(id); val r = eval(c, play(c)); assertTrue(r.superado, "$id: ${r.motivosNoSuperado}"); assertEquals(c.score.notes.size, r.estadoNotas.size, id) }
    }

    /** Notas cuyos índices elige [which], soltadas a [k] de lo que se sostenían. */
    private fun shorten(p: Performance, k: Double, which: (Int) -> Boolean) =
        Performance(p.notes.mapIndexed { i, n -> if (which(i)) n.copy(offsetMs = n.onsetMs + (n.offsetMs - n.onsetMs) * k) else n })

    @Test fun laUltimaNotaHayQueMantenerla() {
        for (id in listOf("esc-can-bollos-md-72", "esc-lec-11-3")) {
            val c = case(id); val p = play(c); val last = p.notes.maxOf { it.onsetMs }
            assertTrue(c.score.notes.maxBy { it.startBeat }.durationBeats >= 1.0, id)
            val cut = eval(c, shorten(p, 0.25) { p.notes[it].onsetMs >= last - 1 })
            assertFalse(cut.superado, id); assertTrue(cut.finalCortado, id); assertEquals(0, cut.fallos, id)
            assertTrue(cut.motivosNoSuperado.any { "última nota" in it }, "$id: ${cut.motivosNoSuperado}")
            assertTrue(eval(c, shorten(p, 0.75) { p.notes[it].onsetMs >= last - 1 }).superado, "$id algo corta")
            assertTrue(eval(c, shorten(p, 2.0) { p.notes[it].onsetMs >= last - 1 }).superado, "$id alargada")
        }
    }

    @Test fun variasLargasCortadasNoValen() {
        val c = case("esc-lec-11-3"); val p = play(c)
        val r = eval(c, shorten(p, 0.3) { it % 2 == 0 })
        assertFalse(r.superado); assertTrue(r.motivosNoSuperado.any { "Articulación" in it }, "${r.motivosNoSuperado}")
    }

    /** La primera vista es práctica: solo queda sin hacer lo que no llega al final. */
    @Test fun aPrimeraVistaNoSeSuspende() {
        val c = case("esc-vista-36-1").let { Case(it.score, it.target, EvalKind.PRIMERA_VISTA) }; val p = play(c)
        for (r in listOf(p, shorten(p, 0.35) { true }, play(c, 0.5), play(c, pause = true)).map { eval(c, it) }) assertTrue(r.motivosNoSuperado.isEmpty(), "${r.motivosNoSuperado}")
        assertEquals(listOf("No has llegado al final."), eval(c, play(c, until = 0.5)).motivosNoSuperado)
    }

    /** Las notas de más no son notas de la partitura: nunca «156 de 93 notas». */
    @Test fun losFallosSeCuentanPorTipo() {
        val c = case("esc-can-bollos-md-72"); val p = play(c); val end = p.notes.maxOf { it.offsetMs }
        val extra = List(p.notes.size * 2) { val on = 200.0 + it * (end - 400) / (p.notes.size * 2); PlayedNote(90 + it % 5, on, on + 300, 90) }
        val r = eval(c, Performance((p.notes.drop(1) + extra).sortedBy { it.onsetMs }))
        assertTrue(r.fallos > r.notasEsperadas, "${r.fallos}")
        val t = r.textoFallos(); assertTrue(t.startsWith("${r.fallos} fallos (") && "de más" in t && " de ${r.notasEsperadas} notas" !in t, t)
        assertEquals("0 fallos", eval(c, p).textoFallos())
    }

    /** La partitura pone un tempo y el ejercicio pide menos: vale cualquiera de los dos y lo que haya en medio. */
    @Test fun aTempoDeLaPartituraNoEsIrDeprisa() {
        for (id in listOf("esc-can-bollos-md-72", "esc-can-corderito-md-76")) { val c = case(id)
            assertTrue(c.score.baseTempo > c.target * 1.2, id)
            for (k in listOf(1.0, 1.15, c.score.baseTempo / c.target)) eval(c, play(c, k)).let { assertTrue(it.superado, "$id $k: ${it.motivosNoSuperado}") }
            assertFalse(eval(c, play(c, c.score.baseTempo / c.target * 1.6)).superado, id) }
    }

    @Test fun unisonoFalladoEsUnSoloFallo() {
        val c = case("tec-eb1-p3-t2"); val p = play(c)
        val r = eval(c, Performance(listOf(p.notes[0].copy(pitch = p.notes[0].pitch + 1)) + p.notes.drop(1)))
        assertEquals(1, r.fallos); assertFalse(r.superado)
    }

    @Test fun aLaMitadNoSeHaLlegadoAlFinal() {
        for (id in listOf("tec-eb1-p1-t1", "can-bollos-md", "can-santos-mj-acordes")) { val c = case(id)
            val r = eval(c, play(c, until = 0.5)); assertTrue(r.cobertura < 0.8, "$id: ${r.cobertura}"); assertTrue(r.motivosNoSuperado.any { "completa" in it }, id) }
    }

    @Test fun pararseNoEsFallarNotas() {
        for (id in listOf("esc1-lec-24-7", "esc-can-bollos-mj-bajo-72", "esc2-lec-24-6")) { val c = case(id)
            val r = eval(c, play(c, pause = true)); assertEquals(0, r.fallos, id); assertEquals(1, r.parones.size, id); assertFalse(r.superado) }
    }

    /** La evaluación espera a la última nota aunque la escrita antes sea larga o se toque despacio. */
    @Test fun noSeCortaAntesDeLaUltimaNota() {
        for ((id, speed) in listOf("esc-lec-11-3" to 0.8, "esc-vista-11-1" to 0.8, "esc-can-santos-mj-bajo-88-t60" to 1.0, "ep1-rep-debussy-pastorcillo-40-t60" to 1.0)) {
            val c = case(id); val p = play(c, speed); val f = ScoreFollower(c.score)
            val ev = (p.notes.map { Triple(it.onsetMs, 1, it.pitch) } + p.notes.map { Triple(it.offsetMs, 0, it.pitch) }).sortedWith(compareBy({ it.first }, { it.second }))
            var open = 0; var n = 0
            ev.zipWithNext { a, b ->
                if (a.second == 1) { open++; n++; f.onNote(a.third, a.first) } else open--
                if (n < p.notes.size) assertFalse(f.finished(b.first - a.first, open, n, c.target), "$id: se corta en la nota $n de ${p.notes.size}")
            }
            assertTrue(f.finished(1300.0, 0, p.notes.size, c.target), id)
        }
        // Quien lo deja a medias no se queda esperando para siempre
        val c = case("esc-lec-11-3"); val f = ScoreFollower(c.score); c.score.notes.take(5).forEachIndexed { i, x -> f.onNote(x.pitch, i * 800.0) }
        assertFalse(f.finished(5000.0, 0, 5, c.target)); assertTrue(f.finished(20000.0, 0, 5, c.target))
    }

    /** En una frase que toca una sola mano no se manda ensayar la otra, y un final en silencio no es una frase. */
    @Test fun elEnsayoGuiadoNuncaPideUnPasajeVacio() {
        for (id in listOf("esc-can-bollos-alternas-72", "esc-lec-14-1", "rep-pop-sakura", "rep-pop-can-can", "rep-bartok-pn-18")) {
            val s = score(pieces.getValue(id)); val total = s.totalMeasures()
            val g = GuidedCoach(PhraseFinder.find(s), total, s.hasLeftHand, s.hasRightHand, explore = true, alternate = true, plays = { a, b, h -> PracticePlan.plays(s, a, b, h) })
            var n = 0
            while (g.stage != GuidedStage.DONE && n++ < 500) {
                val t = g.task; assertTrue(PracticePlan(s, t.hand, t.fromBar, t.toBar).steps.isNotEmpty(), "$id: ${t.stage} ${t.fromBar}-${t.toBar}")
                g.onRound(100, emptyMap()); if (g.ready) g.advanceNow()
            }
            assertEquals(GuidedStage.DONE, g.stage, id)
        }
        // Lo guardado en una frase que ya no existe vuelve a la última, no al principio
        val s = score(pieces.getValue("rep-pop-sakura")); val ph = PhraseFinder.find(s)
        val g = GuidedCoach(ph, s.totalMeasures(), s.hasLeftHand, s.hasRightHand); g.restore("${ph.size};BOTH_WAIT;0.5")
        assertEquals(ph.size - 1, g.phraseIndex)
        assertTrue(ph.all { p -> PracticePlan.plays(s, p.fromBar, p.toBar, HandSelection.BOTH) }); assertEquals(s.totalMeasures(), ph.last().toBar)
    }
}
