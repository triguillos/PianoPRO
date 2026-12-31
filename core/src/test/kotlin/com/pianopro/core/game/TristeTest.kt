package com.pianopro.core.game

import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** El juego «Triste»: escalas, reglas, música que encaja y dibujos. */
class TristeTest {
    /** Toca solo: cada trozo desde [late] pulsos de empezar, una nota cada [gap]; se salta los de [miss]. */
    private fun play(run: TristeRun, miss: Set<Int> = emptySet(), late: Double = 0.5, gap: Double = 0.4, look: (TristeRun) -> Unit = {}): List<Pair<GameCue, Double>> {
        val cues = ArrayList<Pair<GameCue, Double>>(); val s = run.level.scale
        val todo = run.pieces.filter { it.index !in miss }.flatMap { p -> p.cols.withIndex().flatMap { (k, c) -> s.keys(listOf(c), run.hand).keys.map { p.from + late + k * gap to it } } }.sortedBy { it.first }
        var i = 0; var b = 0.0
        while (!run.over && b < 500) {
            b += 0.05; while (i < todo.size && todo[i].first <= b) { run.keyDown(todo[i].second, todo[i].first); i++ }
            run.update(b); cues += run.takeCues(); look(run)
        }
        return cues
    }
    private fun level(n: Int) = TristeLevels.level(n)!!

    @Test fun lasEscalasYSusDedos() {
        val c = GameScale(0); assertEquals("Do mayor", c.name); assertEquals(listOf(1, 2, 3, 1, 2, 3, 4, 5), c.fingersRight); assertEquals(listOf(5, 4, 3, 2, 1, 3, 2, 1), c.fingersLeft)
        assertEquals(listOf(1, 2, 3, 4, 1, 2, 3, 4), GameScale(5).fingersRight); assertEquals(listOf("Fa", "Sol", "La", "Si♭", "Do", "Re", "Mi", "Fa"), GameScale(5).noteNames)
        assertEquals("Si bemol mayor", GameScale(10).name); assertEquals(listOf("La", "Si", "Do", "Re", "Mi", "Fa", "Sol♯", "La"), GameScale(9, minor = true).noteNames)
        assertEquals(listOf("Re", "Mi", "Fa", "Sol", "La", "Si♭", "Do♯", "Re"), GameScale(2, minor = true).noteNames)
        assertEquals(listOf(0..2, 3..7), c.positions(ScaleHand.DERECHA)); assertEquals(listOf(0..4, 5..7), c.positions(ScaleHand.IZQUIERDA))
        for (l in TristeLevels.all) {
            val s = l.scale; println("${s.name}: ${s.noteNames} d=${s.fingersRight} i=${s.fingersLeft} ${s.positions(ScaleHand.DERECHA)} ${s.positions(ScaleHand.IZQUIERDA)}")
            // El pulgar no va en negra, salvo que la mano entera esté quieta
            for ((base, f) in listOf(s.right to s.fingersRight, s.left to s.fingersLeft)) for ((i, x) in f.withIndex()) assertFalse(x == 1 && (base + s.steps[i]) % 12 in setOf(1, 3, 6, 8, 10), "${s.name}: pulgar en negra")
            for (h in ScaleHand.entries) { val parts = l.pieces(h); assertEquals(s.steps.indices.toList(), parts.flatten(), "Cada fila es la escala entera"); assertTrue(parts.all { it.count() >= 2 }) }
            assertTrue(s.left >= 43 && s.right + s.steps.last() <= 83)
        }
    }

    @Test fun lasPantallasSuben() {
        assertEquals((1..36).toList(), TristeLevels.all.map { it.number })
        for (w in TristeLevels.all.chunked(3)) { assertEquals(GameSpeed.entries, w.map { it.speed }); assertTrue(w[0].fresh && !w[1].fresh); val each = w.map { l -> l.beatsPerPiece * 60 / l.bpm / l.pieces(ScaleHand.DERECHA).maxOf { it.count() } }; assertTrue(each[0] > each[1] && each[1] > each[2], "$each") }
        assertEquals(3, TristeLevels.next(mapOf(1 to 3, 2 to 1))); assertEquals(36, TristeLevels.next((1..36).associateWith { 1 }))
    }

    @Test fun tocarlasTodasAlegraAZinno() {
        for (l in TristeLevels.all) for (h in ScaleHand.entries) {
            val r = TristeRun(l, hand = h, rnd = Random(l.number)); val cues = play(r)
            assertTrue(r.won, "Pantalla ${l.number}, $h: ${r.cleared} filas"); assertEquals(3, r.stars); assertEquals(l.rows, r.cleared); assertEquals(l.rows, cues.count { it.first == GameCue.SALTO })
            assertTrue((r.evenness ?: 100) >= 99, "Iguales: ${r.evenness}")
        }
    }

    @Test fun seSiguePorLaFilaSinEsperar() {
        // La escala entera de un tirón, aunque el segundo trozo no haya empezado a caer
        val r = TristeRun(level(4)); val s = r.level.scale; r.update(4.5)
        for ((k, st) in s.steps.withIndex()) r.keyDown(s.right + st, 4.6 + k * 0.3)
        assertTrue(r.pieces[0].solved != null && r.pieces[1].solved != null); assertNull(r.pieces[2].solved)
        r.keyDown(s.right, 7.2); assertEquals(0, r.pieces[2].done, "La fila siguiente sí espera")
    }

    @Test fun unResbalonSePerdonaDosNo() {
        val r = TristeRun(level(4)); r.update(4.5)
        r.keyDown(60, 4.6); r.keyDown(62, 4.8); r.keyDown(63, 4.9); assertEquals(2, r.pieces[0].done); r.keyDown(65, 5.0); assertEquals(0, r.pieces[0].done)
        for ((k, p) in listOf(72, 74, 76).withIndex()) r.keyDown(p, 5.5 + k * 0.3)
        assertTrue(r.pieces[0].solved != null, "Vale en otra octava")
        val two = TristeRun(level(4), hand = ScaleHand.DOS); two.update(4.5)
        for ((k, p) in listOf(48, 60, 50, 62, 52, 64, 53).withIndex()) two.keyDown(p, 4.6 + k * 0.1)
        assertNull(two.pieces[0].solved, "Falta la derecha"); two.keyDown(65, 5.4); assertTrue(two.pieces[0].solved != null)
    }

    @Test fun fallarDejaHuecosPeroSeArregla() {
        val one = TristeRun(level(5), rnd = Random(1)); var most = 0; val cues = play(one, miss = setOf(2)) { most = maxOf(most, it.broken.size) }
        assertTrue(one.won); assertEquals(2, one.stars); assertEquals(1, most); assertTrue(one.broken.isEmpty(), "Tres filas limpias se la llevan"); assertEquals(1, cues.count { it.first == GameCue.HUESO }); assertEquals(1, one.missed.size)
        val all = TristeRun(level(5)); val lost = play(all, miss = (0..99).toSet())
        assertFalse(all.won); assertTrue(all.over); assertEquals(0, all.stars); assertEquals(GameCue.DERROTA, lost.last().first)
    }

    @Test fun lasNotasDesigualesSeNotan() {
        val r = TristeRun(level(6)); val s = r.level.scale; var b = 0.0; val gaps = listOf(0.0, 0.15, 0.8, 0.95, 1.6, 1.75, 2.4, 2.55)
        for (p in r.pieces) { r.update(p.from + 0.1); for ((k, c) in p.cols.withIndex()) r.keyDown(s.right + s.steps[c], p.from + 0.2 + gaps[k]); b = p.until }
        assertTrue(r.evenness!! < 60, "${r.evenness}")
    }

    @Test fun laMusicaEncajaConLaEscala() {
        for (l in TristeLevels.all) for (h in listOf(ScaleHand.DERECHA, ScaleHand.IZQUIERDA)) {
            val r = TristeRun(l, hand = h, rnd = Random(5)); val m = TristeMusic(r); val s = l.scale
            for (n in m.notes) if (n.part != GameNote.Part.BATERIA) {
                assertTrue(n.pitch % 12 in s.notes, "Pantalla ${l.number}: ${n.pitch} fuera de ${s.name} en ${n.beat}")
                assertTrue(n.pitch in 24..108); assertTrue(n.part != GameNote.Part.ARPEGIO || n.pitch > s.right + 12 || n.pitch >= 78, "Pisa al alumno")
            }
            for (p in r.pieces) { val c = m.chordAt(p.from); val first = (s.tonic + s.steps[p.cols.first()]) % 12; val last = (s.tonic + s.steps[p.cols.last()]) % 12; assertTrue(first in c.notes || last in c.notes, "Pantalla ${l.number}: $c con ${p.cols}") }
            for ((q, at) in play(r, miss = setOf(1), late = 0.7)) for (n in m.cue(q, at)) if (n.part != GameNote.Part.BATERIA) assertTrue(n.pitch % 12 in s.notes, "$q en $at")
        }
    }

    @Test fun todoSeDibujaDentroYSeEntiende() {
        for (l in TristeLevels.all) for (ch in l.scale.name.uppercase() + l.scale.noteNames.joinToString("").uppercase().replace('♯', '#').replace("♭", "b") + "¡YA NO ESTÁ TRISTE!") assertTrue(PixelFont.has(ch), "Falta dibujar la letra $ch")
        for ((n, h) in listOf(1 to ScaleHand.DERECHA, 32 to ScaleHand.DOS)) { val r = TristeRun(level(n), hand = h); val scene = TristeScene(r); var frames = 0; var k = 0
            play(r, miss = setOf(3)) { if (k++ % 7 == 0) { val c = scene.draw(); frames++; assertTrue(c.pixels.all { it ushr 24 == 255 }, "Queda un hueco sin pintar") } }
            assertTrue(frames > 50) }
    }
}
