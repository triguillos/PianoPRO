package com.pianopro.core

import com.pianopro.core.analysis.PieceAnalyzer
import com.pianopro.core.fingering.AutoFingering
import com.pianopro.core.midi.MidiFileReader
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

class AnalysisDump {
    @Test fun analyzesRepertoire() {
        val dir = File("../app/src/main/assets/repertorio")
        val only = System.getenv("ANALYSIS_DUMP")
        val files = dir.listFiles { f -> f.name.endsWith(".mid") }!!.sorted()
        for (f in files) {
            if (only != null && only != "all" && !f.name.contains(only)) continue
            val s = MidiFileReader.read(f.readBytes(), f.nameWithoutExtension)
            val t0 = System.nanoTime()
            val a = PieceAnalyzer.analyze(s, s.baseTempo, AutoFingering.compute(s), errorHistory = mapOf(3 to 4), title = f.nameWithoutExtension, composer = f.nameWithoutExtension.substringBefore("-"))
            val ms = (System.nanoTime() - t0) / 1_000_000
            assertTrue(a.sections.isNotEmpty())
            if (only == null) { println("ANA ${f.name}: ${a.summary} [$ms ms]"); continue }
            println("==== ${f.name} [$ms ms] (armadura ${s.keyFifths} menor=${s.minor})\n${a.summary}")
            for (sec in a.sections) {
                println("## ${sec.title}")
                for (p in sec.points) println(" - [${p.tone}] ${p.text}" + (p.advice?.let { "\n     → $it" } ?: ""))
            }
            println("## Acordes: " + a.chordChart.take(40).joinToString(" | ") { b -> "${b.bar}:" + b.chords.joinToString(" ") { "${it.name}(${it.roman})" } })
        }
    }
}

class AnalysisStress {
    @Test fun neverCrashes() {
        val dir = File("../pdmx/sel")
        if (!dir.isDirectory || System.getenv("ANALYSIS_STRESS") == null) return
        var ok = 0; var skipped = 0; var worst = 0L; var worstName = ""
        for (f in dir.listFiles { x -> x.name.endsWith(".mid") }!!.sorted()) {
            val s = runCatching { MidiFileReader.read(f.readBytes(), f.nameWithoutExtension) }.getOrNull()
            if (s == null || s.notes.isEmpty()) { skipped++; continue }
            val t0 = System.nanoTime()
            try { PieceAnalyzer.analyze(s, s.baseTempo, emptyMap(), mapOf(2 to 3), mapOf(5 to 2), "x", "Bach"); PieceAnalyzer.analyze(s.copy(notes = s.notes.take(3))); PieceAnalyzer.analyze(s.filterHands(com.pianopro.core.model.HandSelection.LEFT)) }
            catch (e: Throwable) { throw AssertionError("Falla con ${f.name}", e) }
            val ms = (System.nanoTime() - t0) / 1_000_000
            if (ms > worst) { worst = ms; worstName = f.name }
            ok++
        }
        println("STRESS ok=$ok skipped=$skipped peor=$worst ms ($worstName)")
    }
}

class AnalysisExercises {
    @Test fun allExercisesBuild() {
        val dir = File("../app/src/main/assets/repertorio")
        var n = 0
        for (f in dir.listFiles { x -> x.name.endsWith(".mid") }!!) {
            val s = MidiFileReader.read(f.readBytes(), "x")
            for (sec in PieceAnalyzer.analyze(s).sections) for (p in sec.points) p.exercise?.let {
                val sc = com.pianopro.core.technique.TechniqueGenerator.build(it); assertTrue(sc.notes.isNotEmpty(), it.title); n++ }
        }
        for (k in listOf("C","C#","D","Eb","E","F","F#","G","Ab","A","Bb","B")) for (m in listOf("", "m")) for (t in com.pianopro.core.technique.TechniqueType.entries.filter { it != com.pianopro.core.technique.TechniqueType.ESTUDIO })
            assertTrue(com.pianopro.core.technique.TechniqueGenerator.build(com.pianopro.core.technique.TechniqueSpec(t, k + m, com.pianopro.core.technique.TechniqueHands.MJ)).notes.isNotEmpty())
        println("EXER $n ejercicios")
    }
}
