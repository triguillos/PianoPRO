package com.pianopro.core.game

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** El juego «Corre, Hathor»: notas seguidas y saltos. */
class CorreTest {
    private fun play(run: CorreRun, miss: Set<Int> = emptySet(), late: (Int) -> Double = { 0.0 }, move: Int = 0, look: (CorreRun) -> Unit = {}): List<Pair<GameCue, Double>> {
        val cues = ArrayList<Pair<GameCue, Double>>()
        val todo = run.pads.filter { it.index !in miss }.flatMap { p -> run.place.keys(p.note, run.hand).keys.map { p.at + late(p.index) to it + move } }.sortedBy { it.first }
        var i = 0; var b = 0.0
        while (!run.over && b < 500) { b += 0.05; while (i < todo.size && todo[i].first <= b) { run.keyDown(todo[i].second, todo[i].first); i++ }; run.update(b); cues += run.takeCues(); look(run) }
        return cues
    }
    private fun level(n: Int) = CorreLevels.level(n)!!

    @Test fun lasPantallas() {
        assertEquals((1..36).toList(), CorreLevels.all.map { it.number })
        for (w in CorreLevels.all.chunked(3)) { assertEquals(GameSpeed.entries, w.map { it.speed }); val pace = w.map { it.step * 60 / it.bpm }; assertTrue(pace[0] > pace[1] && pace[1] > pace[2]) }
        for (l in CorreLevels.all) {
            val p = l.place; assertTrue(p.fingersRight.size == p.rel.size && p.fingersLeft.size == p.rel.size, p.title)
            assertEquals(p.rel, p.rel.sorted()); assertTrue(p.left >= 45 && p.right + p.rel.last() <= 84, "${p.title} ${p.right}")
            assertEquals(p.fingersRight, p.fingersRight.sorted()); assertEquals(p.fingersLeft, p.fingersLeft.sortedDescending())
            // El pulgar y el meñique, en blanca, salvo el Si♭ de la sexta
            for ((k, r) in p.rel.withIndex()) if (p.fingersRight[k] == 1 || p.fingersLeft[k] == 5) assertFalse((p.right + r) % 12 in setOf(1, 3, 6, 8, 10), p.title)
            assertTrue(p.cells.all { c -> c.size == 4 && c.all { it in p.rel.indices } && c.zipWithNext().all { it.first != it.second } })
        }
        // El salto que se anuncia es el que sale
        val want = mapOf(1 to 2, 4 to 3, 7 to 4, 10 to 5, 16 to 6, 19 to 7, 22 to 8, 28 to 6, 31 to 8, 34 to 8)
        for ((n, i) in want) { val p = level(n).place; assertEquals(i, p.cells.flatMap { it.zipWithNext() }.maxOf { p.interval(it.first, it.second) }, p.title); assertTrue(p.cells[0].zipWithNext().any { p.interval(it.first, it.second) >= minOf(i, 5) } || i == 7 || i == 8, p.title) }
        assertEquals(listOf("Sol", "Si", "Re", "Fa"), level(19).place.names); assertEquals(listOf(0, 4, 7, 10), level(19).place.rel); assertEquals("Si♭", level(28).place.names.last())
    }

    @Test fun tocarlasBienLlegaAlFinal() {
        for (l in CorreLevels.all) for (h in ScaleHand.entries) for (seed in 1..3) {
            val r = CorreRun(l, hand = h, rnd = Random(seed)); assertTrue(r.pads.zipWithNext().all { (a, b) -> b.first || a.note != b.note }, "Repite nota en la ${l.number}")
            assertTrue(r.pads.all { it.first || l.place.interval(it.from, it.note) <= l.place.widest }, "Un salto sin enseñar en la ${l.number}")
            val cues = play(r, move = if (seed == 2) 12 else 0)
            assertTrue(r.won, "Pantalla ${l.number}, $h: ${r.missed}"); assertEquals(3, r.stars); assertEquals(r.pads.size, r.hits); assertEquals(l.phrases, cues.count { it.first == GameCue.SALTO }); assertEquals(100, r.evenness)
        }
    }

    @Test fun tarjetasDeTropiezos() {
        val one = CorreRun(level(2), rnd = Random(1)); play(one, miss = setOf(2)); assertEquals(3, one.stars, "Un tropiezo se perdona"); assertEquals(1, one.missed.size)
        val two = CorreRun(level(2), rnd = Random(1)); val c = play(two, miss = setOf(2, 4)); assertTrue(two.won); assertEquals(2, two.stars); assertEquals(1, c.count { it.first == GameCue.GOLPE })
        val all = CorreRun(level(2)); val lost = play(all, miss = (0..99).toSet()); assertFalse(all.won); assertTrue(all.over); assertEquals(0, all.stars); assertEquals(GameCue.DERROTA, lost.last().first)
        assertTrue(all.keysToShow.isEmpty())
    }

    @Test fun haySitioParaCorregirse() {
        val r = CorreRun(level(1), rnd = Random(1)); val p = r.pads[0]; r.update(p.at - 0.2)
        r.keyDown(61, p.at - 0.1); assertTrue(r.slipAt > 0 && !p.judged); r.keyDown(60, p.at + 0.2); assertTrue(p.solved != null)
        // Tarde de verdad, no vale
        val q = r.pads[1]; r.keyDown(62, q.at + 0.8); assertTrue(q.hit)
        // En las octavas, la de arriba no es la de abajo
        val o = CorreRun(level(22), rnd = Random(2)); for (k in o.pads.filter { it.phrase == 0 }) { o.update(k.at - 0.01); o.keyDown(60 + o.place.rel[k.note].let { if (it == 12) 0 else it }, k.at) }
        o.update(o.pads.first { it.phrase == 1 }.at); assertTrue(o.missed.isNotEmpty(), "Un Do grave no vale por el agudo")
    }

    @Test fun loDesigualSeNota() {
        val r = CorreRun(level(2)); play(r, late = { if (it % 2 == 0) -0.2 else 0.2 }); assertTrue(r.won); assertTrue(r.evenness!! < 70, "${r.evenness}")
        val same = CorreRun(level(2)); play(same, late = { 0.25 }); assertEquals(100, same.evenness, "Ir siempre igual de tarde no es desigual")
    }

    @Test fun laMusicaEncaja() {
        for (l in CorreLevels.all) for (seed in 1..3) {
            val r = CorreRun(l, rnd = Random(seed)); val m = CorreMusic(r); val key = l.place.key
            for (n in m.notes) if (n.part != GameNote.Part.BATERIA) { assertTrue(n.pitch % 12 in key.notes, "Pantalla ${l.number}: ${n.pitch}"); assertTrue(n.pitch in 24..108) }
            val fit = r.pads.count { (l.place.right + l.place.rel[it.note]) % 12 in m.chordAt(it.at).notes }.toDouble() / r.pads.size
            assertTrue(fit > 0.5, "Pantalla ${l.number}: solo encajan ${(fit * 100).toInt()} %")
            for (p in r.pads) if (p.first) assertTrue((l.place.right + l.place.rel[p.note]) % 12 in m.chordAt(p.at).notes, "La primera de cada carrera, dentro del acorde (${l.number})")
            for ((q, at) in play(r, miss = setOf(1, 2, 3, 4, 5))) for (n in m.cue(q, at)) if (n.part != GameNote.Part.BATERIA) assertTrue(n.pitch % 12 in key.notes)
        }
    }

    @Test fun todoSeDibuja() {
        for (l in CorreLevels.all) for (ch in l.place.names.joinToString("").uppercase().replace('♯', '#').replace("♭", "b") + "SÉPTIMA ¡PREMIO PARA HATHOR! ¡VENGA! TÚ PUEDES") assertTrue(PixelFont.has(ch), "Falta la letra $ch")
        for ((n, h) in listOf(1 to ScaleHand.DERECHA, 36 to ScaleHand.DOS)) { val r = CorreRun(level(n), hand = h); val s = CorreScene(r); var k = 0; play(r, miss = setOf(3, 4, 5, 6)) { if (k++ % 9 == 0) assertTrue(s.draw().pixels.all { it ushr 24 == 255 }) } }
    }
}
