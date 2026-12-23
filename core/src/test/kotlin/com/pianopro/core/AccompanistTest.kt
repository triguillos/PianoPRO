package com.pianopro.core

import com.pianopro.core.accomp.AccOut
import com.pianopro.core.accomp.AccState
import com.pianopro.core.accomp.AccompSettings
import com.pianopro.core.accomp.AccompStyle
import com.pianopro.core.accomp.Accompanist
import com.pianopro.core.accomp.Chord
import com.pianopro.core.accomp.ChordQuality
import com.pianopro.core.accomp.HarmonySource
import com.pianopro.core.accomp.Harmonizer
import com.pianopro.core.accomp.KeyDetector
import com.pianopro.core.accomp.MusicalKey
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AccompanistTest {
    /** Nota de melodía: tono, inicio y duración en pulsos. */
    private data class N(val p: Int, val b: Double, val d: Double)

    private fun melody(vararg spec: Pair<Int, Double>): List<N> {
        var b = 0.0
        return spec.map { (p, d) -> N(p, b, d).also { b += d } }
    }

    private class Run(val outs: List<Pair<Double, AccOut>>, val chords: List<Pair<Double, Chord?>>, val acc: Accompanist)

    /** Toca la melodía (con un retraso opcional por nota) y anota lo que hace el acompañador, milisegundo a milisegundo. */
    private fun simulate(notes: List<N>, settings: AccompSettings, bpm: Double = settings.bpm, jitter: (Int) -> Double = { 0.0 }, tail: Double = 0.0): Run {
        val acc = Accompanist(settings)
        val beat = 60000.0 / bpm
        val t0 = 1000.0
        data class E(val t: Double, val on: Boolean, val p: Int)
        val evs = notes.flatMapIndexed { i, n ->
            val on = t0 + n.b * beat + jitter(i)
            listOf(E(on, true, n.p), E(on + n.d * beat - 20, false, n.p))
        }.sortedWith(compareBy({ it.t }, { if (it.on) 1 else 0 }))
        val outs = ArrayList<Pair<Double, AccOut>>()
        val chords = ArrayList<Pair<Double, Chord?>>()
        var i = 0
        val end = (evs.maxOf { it.t }) + tail
        var t = 0.0
        var last: Chord? = null
        while (t <= end) {
            while (i < evs.size && evs[i].t <= t) {
                val e = evs[i]
                (if (e.on) acc.noteOn(e.p, 80, t) else acc.noteOff(e.p, t)).forEach { outs += t to it }
                i++
            }
            acc.tick(t).forEach { outs += t to it }
            val c = acc.status.chord
            if (c != last) { chords += t to c; last = c }
            t += 2.0
        }
        return Run(outs, chords, acc)
    }

    private val C4 = 60; private val D4 = 62; private val E4 = 64; private val F4 = 65; private val G4 = 67; private val A4 = 69; private val B4 = 71

    private val twinkle = melody(C4 to 1.0, C4 to 1.0, G4 to 1.0, G4 to 1.0, A4 to 1.0, A4 to 1.0, G4 to 2.0,
        F4 to 1.0, F4 to 1.0, E4 to 1.0, E4 to 1.0, D4 to 1.0, D4 to 1.0, C4 to 2.0)

    @Test fun waitsUntilFirstNoteAndStartsWithIt() {
        val r = simulate(twinkle, AccompSettings(style = AccompStyle.PULSO, bpm = 100.0))
        val first = r.outs.first { it.second.on }
        assertEquals(1000.0, first.first, "empieza justo con la primera nota")
        assertTrue(r.outs.none { it.first < 1000.0 }, "no suena nada antes de tocar")
    }

    @Test fun harmonizesTwinkleInC() {
        val r = simulate(twinkle, AccompSettings(style = AccompStyle.PULSO, bpm = 100.0))
        val names = r.chords.mapNotNull { it.second?.name }
        println("Estrellita: " + r.chords.joinToString { "%.0f %s".format(it.first, it.second) })
        assertEquals("Do", names.first())
        assertEquals("Do", names.last())
        assertTrue(names.any { it == "Sol" || it == "Sol7" }, "usa la dominante: $names")
        assertTrue(names.any { it == "Fa" }, "usa la subdominante: $names")
        assertEquals(MusicalKey(0, false), r.acc.key)
    }

    @Test fun listensBeforeEntering() {
        // Melodía en Do que empieza por Sol: escuchando dos compases no se toma la primera nota por la tónica
        val m = melody(67 to 1.0, 64 to 1.0, 64 to 2.0, 65 to 1.0, 62 to 1.0, 62 to 2.0, 60 to 1.0, 62 to 1.0, 64 to 1.0, 65 to 1.0, 67 to 1.0, 67 to 1.0, 67 to 2.0)
        for (style in listOf(AccompStyle.PULSO, AccompStyle.ARPEGIO)) {
            val r = simulate(m, AccompSettings(style = style, bpm = 100.0, listenBars = 2))
            val first = r.outs.first { it.second.on }.first
            val bar = 4 * 600.0
            assertTrue(first >= 1000 + 2 * bar - 140 && first <= 1000 + 4 * bar + 100, "$style entra en $first")
            assertEquals(0.0, ((first - 1000) / bar).let { Math.abs(it - Math.round(it)) }, 0.08, "entra al empezar un compás")
            assertEquals(MusicalKey(0, false), r.acc.key)
        }
        // Tras un silencio ya sabe la tonalidad y entra con la primera nota
        val acc = simulate(m, AccompSettings(bpm = 100.0, listenBars = 2), tail = 8000.0).acc
        assertEquals(AccState.WAITING, acc.status.state)
        assertTrue(acc.noteOn(67, 70, 60_000.0).any { it.on })
        val free = simulate(m, AccompSettings(style = AccompStyle.LIBRE, bpm = 100.0, listenBars = 2))
        assertTrue(free.outs.first { it.second.on }.first > 1000 + 4 * 600.0)
    }

    @Test fun stopsAfterSilenceAndWaitsAgain() {
        val r = simulate(twinkle, AccompSettings(style = AccompStyle.SOSTENIDO, bpm = 120.0), tail = 8000.0)
        assertEquals(AccState.WAITING, r.acc.status.state)
        // Todo lo que se encendió se apagó
        val on = HashSet<Int>()
        for ((_, o) in r.outs) if (o.on) on += o.pitch else on -= o.pitch
        assertTrue(on.isEmpty(), "quedan notas colgadas: $on")
    }

    @Test fun waitsForPlayerWhenLateOnDownbeat() {
        // La primera nota del segundo compás llega 60 ms tarde: el acompañamiento del compás entra con ella, no antes
        val bpm = 100.0
        val r = simulate(twinkle, AccompSettings(style = AccompStyle.SOSTENIDO, bpm = bpm, followTempo = false), jitter = { if (it == 4) 60.0 else 0.0 })
        val bar2 = 1000.0 + 4 * 60000.0 / bpm
        val firstOnBar2 = r.outs.first { it.second.on && it.first > bar2 - 200 }.first
        assertTrue(firstOnBar2 >= bar2 + 58 && firstOnBar2 <= bar2 + 62, "entra con el alumno: $firstOnBar2 vs $bar2")
    }

    @Test fun followsSlowerTempo() {
        // Toca a 84 aunque el acompañador esté puesto a 96: el pulso se va ajustando
        val long = twinkle + twinkle.map { it.copy(b = it.b + 16) } + twinkle.map { it.copy(b = it.b + 32) }
        val r = simulate(long, AccompSettings(style = AccompStyle.PULSO, bpm = 96.0), bpm = 84.0)
        val bpmNow = r.acc.status.bpm
        assertTrue(bpmNow in 80.0..90.0, "tempo seguido: $bpmNow")
    }

    @Test fun entersInTimeAtAnyTempo() {
        // Se toca a un tempo distinto del elegido: entra al empezar un compás de los tuyos y con cada pulso en su sitio
        val a = arrayOf(64 to 1.0, 64 to 1.0, 65 to 1.0, 67 to 1.0, 67 to 1.0, 65 to 1.0, 64 to 1.0, 62 to 1.0, 60 to 1.0, 60 to 1.0, 62 to 1.0, 64 to 1.0)
        val ode = melody(*a, 64 to 1.5, 62 to 0.5, 62 to 2.0, *a, 62 to 1.5, 60 to 0.5, 60 to 2.0)
        val rnd = kotlin.random.Random(3); val late = List(ode.size) { rnd.nextDouble(-25.0, 25.0) }
        for (bpm in listOf(66.0, 80.0, 90.0, 104.0, 126.0)) {
            val beat = 60000.0 / bpm
            fun errors(r: Run, from: Double) = r.outs.filter { it.second.on && it.first >= 1000 + from * beat }.map { ((it.first - 1000) / beat).let { b -> Math.abs(b - Math.round(b)) } }
            val r = simulate(ode, AccompSettings(style = AccompStyle.PULSO, bpm = 90.0, listenBars = 2), bpm = bpm, jitter = { late[it] })
            val first = r.outs.first { it.second.on }.first
            val bar = (first - 1000) / beat / 4
            assertTrue(Math.abs(bar - Math.round(bar)) < 0.04 && bar in 1.9..4.1, "a $bpm entra en el compás $bar")
            assertTrue(errors(r, 0.0).max() < 0.13, "a $bpm se desvía ${errors(r, 0.0).max()} de pulso")
            assertEquals(bpm, r.acc.status.bpm, bpm * 0.03)
            // Con la tonalidad elegida entra desde la primera nota y se coloca en el segundo compás
            val f = simulate(ode, AccompSettings(style = AccompStyle.PULSO, bpm = 90.0, source = HarmonySource.FIXED), bpm = bpm, jitter = { late[it] })
            assertTrue(errors(f, 6.5).max() < 0.13, "fija, a $bpm: ${errors(f, 6.5).max()}")
        }
    }

    @Test fun detectsMinorKey() {
        val kd = KeyDetector()
        var t = 0.0
        // La menor: la-do-mi-la, sol#-si-mi, la-si-do-re-mi-fa-mi-re-do-si-la
        for (p in listOf(57, 60, 64, 69, 68, 71, 64, 69, 71, 72, 74, 76, 77, 76, 74, 72, 71, 69, 68, 69)) {
            kd.noteOn(p, t); t += 400; kd.noteOff(p, 380.0, t)
        }
        assertEquals(MusicalKey(9, true), kd.current)
    }

    @Test fun detectsGMajor() {
        val kd = KeyDetector()
        var t = 0.0
        for (p in listOf(67, 71, 74, 79, 78, 76, 74, 72, 71, 69, 67, 66, 67, 74, 71, 67)) { kd.noteOn(p, t); t += 400; kd.noteOff(p, 380.0, t) }
        assertEquals(MusicalKey(7, false), kd.current)
    }

    @Test fun recognizesLeftHandChords() {
        assertEquals(Chord(0, ChordQuality.MAJ), Harmonizer.recognize(listOf(48, 52, 55)))
        assertEquals(Chord(9, ChordQuality.MIN), Harmonizer.recognize(listOf(45, 48, 52)))
        assertEquals(Chord(7, ChordQuality.DOM7), Harmonizer.recognize(listOf(43, 47, 50, 53)))
        assertEquals(Chord(0, ChordQuality.MAJ), Harmonizer.recognize(listOf(52, 55, 60)))   // primera inversión
        assertEquals(Chord(5, ChordQuality.MAJ), Harmonizer.recognize(listOf(41)))           // un dedo
    }

    @Test fun leftHandDrivesChord() {
        val s = AccompSettings(style = AccompStyle.PULSO, source = HarmonySource.LEFT_HAND, bpm = 100.0)
        val acc = Accompanist(s)
        acc.noteOn(41, 70, 0.0); acc.noteOn(45, 70, 0.0); acc.noteOn(48, 70, 0.0)  // Fa con la izquierda
        acc.noteOn(69, 80, 5.0)
        acc.tick(10.0)
        assertEquals("Fa", acc.status.chord?.name)
    }

    @Test fun everyStyleRunsWithoutHangingNotes() {
        for (style in AccompStyle.entries) for (meter in listOf(3, 4)) {
            val r = simulate(twinkle, AccompSettings(style = style, beatsPerBar = meter, bpm = 110.0), tail = 9000.0)
            val on = HashMap<Int, Int>()
            for ((_, o) in r.outs) on.merge(o.pitch, if (o.on) 1 else -1, Int::plus)
            assertTrue(on.values.all { it == 0 }, "$style $meter: notas colgadas $on")
            assertTrue(r.outs.count { it.second.on } > 4, "$style $meter suena")
            assertTrue(r.outs.all { it.second.pitch in 28..80 }, "$style $meter: registro")
        }
    }

    @Test fun printTimelines() {
        for (style in listOf(AccompStyle.BAJO_ACORDE, AccompStyle.ARPEGIO, AccompStyle.LIBRE)) {
            val r = simulate(twinkle.take(7), AccompSettings(style = style, bpm = 100.0))
            println("$style: " + r.outs.filter { it.second.on }.take(20).joinToString { "%.0f:%d".format(it.first - 1000, it.second.pitch) })
        }
    }
}
