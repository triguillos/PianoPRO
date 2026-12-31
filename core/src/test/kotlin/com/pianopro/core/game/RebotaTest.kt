package com.pianopro.core.game

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** El juego «Rebota, Zinna»: cinco dedos con la mano quieta. */
class RebotaTest {
    /** Toca solo. Con [hold], mantiene apretada la tecla que toca mantener; suelta las demás en seguida. */
    private fun play(run: RebotaRun, miss: Set<Int> = emptySet(), hold: Boolean = true, look: (RebotaRun) -> Unit = {}): List<Pair<GameCue, Double>> {
        val cues = ArrayList<Pair<GameCue, Double>>()
        val held = run.hold?.let { run.place.keys(listOf(it), run.hand).keys }.orEmpty()
        val todo = run.beats.filter { it.index !in miss }.flatMap { b -> run.place.keys(b.lanes, run.hand).keys.map { b.at to it } }
        if (hold) held.forEach { run.keyDown(it, 0.5) }
        var i = 0; var b = 0.0
        while (!run.over && b < 500) { b += 0.05; while (i < todo.size && todo[i].first <= b) { run.keyDown(todo[i].second, todo[i].first); run.keyUp(todo[i].second, todo[i].first + 0.1); i++ }; run.update(b); cues += run.takeCues(); look(run) }
        return cues
    }
    private fun level(n: Int) = RebotaLevels.level(n)!!

    @Test fun lasPantallas() {
        assertEquals((1..36).toList(), RebotaLevels.all.map { it.number })
        for (l in RebotaLevels.all) { val p = l.place; assertTrue(p.scale.five)
            for (c in p.cells) { assertEquals(4, c.size, p.title); assertTrue(c.flatten().all { it in 1..5 && it != p.hold }, p.title); assertTrue(c.zipWithNext().all { it.first != it.second }, p.title) }
            assertTrue(p.scale.tonic !in setOf(1, 3, 6, 8, 10) && p.scale.tonic + 7 !in setOf(13, 15, 18), "Pulgar y meñique, en blanca") }
        assertTrue(level(1).place.cells.flatten().flatten().all { it <= 3 }); assertTrue(level(7).place.cells.flatten().flatten().all { it >= 3 })
        assertEquals(4, level(13).place.lane(1, ScaleHand.IZQUIERDA), "El pulgar izquierdo toca la de arriba")
        val left = RebotaRun(level(13), hand = ScaleHand.IZQUIERDA); assertEquals(1, left.keys(left.beats[0])[55])
    }

    @Test fun tocarlasBienTiraElMuro() {
        for (l in RebotaLevels.all) for (h in ScaleHand.entries) {
            val r = RebotaRun(l, hand = h, rnd = Random(l.number)); assertTrue(r.beats.zipWithNext().all { (a, b) -> b.first || a.lanes != b.lanes })
            val cues = play(r); assertTrue(r.won, "Pantalla ${l.number}, $h: ${r.missed}"); assertEquals(3, r.stars); assertEquals(r.beats.size, r.hits); assertEquals(l.phrases, cues.count { it.first == GameCue.SALTO })
        }
    }

    @Test fun hayQueMantenerElDedo() {
        for (h in ScaleHand.entries) { val r = RebotaRun(level(14), hand = h); play(r, hold = false); assertFalse(r.won, "Sin mantener el pulgar, no ($h)"); assertTrue(r.looseAt > 0) }
        // Soltarlo un momento se arregla volviendo a apretar
        val r = RebotaRun(level(13)); val p = r.beats[0]; val key = r.place.keys(p.lanes, r.hand).keys.first(); r.update(p.at - 0.2)
        r.keyDown(key, p.at); assertFalse(p.judged); r.keyDown(60, p.at + 0.2); assertTrue(p.solved != null); assertTrue(r.slipAt < 0)
    }

    @Test fun valeApretarloAntesDeEmpezar() {
        for (h in ScaleHand.entries) {
            val r = RebotaRun(level(13), hand = h); val held = r.place.keys(listOf(r.hold!!), h).keys
            r.alreadyDown(held); play(r, hold = false); assertTrue(r.won, "Apretado antes de empezar ($h)"); assertEquals(3, r.stars); assertTrue(r.looseAt < 0)
        }
        // Soltado en la pausa: no sigue contando como apretado; vuelto a apretar, sí
        val r = RebotaRun(level(13)); val p = r.beats[0]; val key = r.place.keys(p.lanes, r.hand).keys.first(); r.alreadyDown(setOf(60)); r.alreadyDown(emptySet()); r.update(p.at - 0.2)
        r.keyDown(key, p.at); assertFalse(p.judged); assertTrue(r.looseAt > 0)
        val q = RebotaRun(level(13)); q.alreadyDown(emptySet()); q.alreadyDown(setOf(60)); q.update(q.beats[0].at - 0.2); q.keyDown(key, q.beats[0].at); assertTrue(q.beats[0].solved != null); assertEquals(1, q.hits)
    }

    @Test fun dosALaVez() {
        val r = RebotaRun(level(19)); val p = r.beats[0]; assertEquals(2, p.lanes.size); val ks = r.place.keys(p.lanes, r.hand).keys.toList(); r.update(p.at - 0.1)
        r.keyDown(ks[0], p.at); assertFalse(p.judged); r.keyDown(ks[1], p.at + 0.05); assertTrue(p.solved != null)
        val two = RebotaRun(level(19), hand = ScaleHand.DOS); assertEquals(4, two.keys(two.beats[0]).size)
    }

    @Test fun fallarTieneArreglo() {
        val one = RebotaRun(level(2)); play(one, miss = setOf(3)); assertEquals(3, one.stars); val two = RebotaRun(level(2)); play(two, miss = setOf(2, 4)); assertEquals(2, two.stars)
        val all = RebotaRun(level(2)); val c = play(all, miss = (0..99).toSet()); assertFalse(all.won); assertTrue(all.over); assertEquals(GameCue.DERROTA, c.last().first)
    }

    @Test fun laMusicaEncaja() {
        for (l in RebotaLevels.all) { val r = RebotaRun(l, rnd = Random(l.number)); val m = RebotaMusic(r); val notes = GameScale(l.place.scale.tonic, l.place.scale.minor).notes
            for (n in m.notes) if (n.part != GameNote.Part.BATERIA) { assertTrue(n.pitch % 12 in notes, "Pantalla ${l.number}: ${n.pitch}"); assertTrue(n.pitch in 24..108) }
            val ns = r.beats.flatMap { b -> b.rels.map { b.at to (l.place.scale.right + it) % 12 } }; val fit = ns.count { it.second in m.chordAt(it.first).notes }.toDouble() / ns.size
            assertTrue(fit > 0.5, "Pantalla ${l.number}: encajan ${(fit * 100).toInt()} %")
            for ((q, at) in play(r, miss = setOf(1, 2, 3, 4, 5))) for (n in m.cue(q, at)) if (n.part != GameNote.Part.BATERIA) assertTrue(n.pitch % 12 in notes) }
    }

    @Test fun todoSeDibuja() {
        for (l in RebotaLevels.all) for (ch in l.place.scale.noteNames.joinToString("").uppercase().replace('♯', '#').replace("♭", "b") + "¡NO SUELTES EL! MANTÉN APRIETA YA ¡ZINNO LIBRE! ¡TÚ PUEDES!") assertTrue(PixelFont.has(ch), "Falta la letra $ch")
        for ((n, h) in listOf(2 to ScaleHand.DERECHA, 15 to ScaleHand.IZQUIERDA, 33 to ScaleHand.DOS)) { val r = RebotaRun(level(n), hand = h); val s = RebotaScene(r); var k = 0; play(r, miss = setOf(3, 4, 5, 6, 7)) { if (k++ % 9 == 0) assertTrue(s.draw().pixels.all { it ushr 24 == 255 }) } }
    }
}
