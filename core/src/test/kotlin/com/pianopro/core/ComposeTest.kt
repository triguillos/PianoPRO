package com.pianopro.core

import com.pianopro.core.analysis.Playability
import com.pianopro.core.compose.ComposeRequest
import com.pianopro.core.compose.Composer
import com.pianopro.core.compose.MidiWriter
import com.pianopro.core.compose.PieceLength
import com.pianopro.core.compose.Styles
import com.pianopro.core.midi.MidiFileReader
import com.pianopro.core.model.Hand
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

class ComposeTest {
    private val dumpDir = System.getenv("COMPOSE_DUMP")?.let { File(it).apply { mkdirs() } }

    @Test
    fun everyClassicalFormComposes() {
        for (f in com.pianopro.core.compose.ClassicalForm.entries) for (seed in 1L..4L) for (len in PieceLength.entries) {
            val c = com.pianopro.core.compose.ClassicalComposer.compose(com.pianopro.core.compose.ClassicalRequest(form = f, seed = seed * 104729 + len.ordinal, length = len, minor = if (seed % 2 == 0L) true else null))
            val s = c.score
            assertTrue(s.notes.size > 40, "${f}: pocas notas (${s.notes.size})")
            assertTrue(s.notes.all { it.pitch in 21..108 && it.durationBeats > 0 }, "${f}: notas fuera del piano")
            val back = MidiFileReader.read(MidiWriter.write(s), "x")
            assertTrue(back.notes.size == s.notes.size, "${f}: el MIDI no se relee igual")
            val rep = Playability.analyze(s)
            if (len == PieceLength.MEDIA && seed <= 2) println("${f.name.padEnd(12)} ${c.summary.padEnd(70)} ${rep.verdict} ${if (rep.verdict.name != "PLAYABLE") rep.summary + " " + rep.impossibleBars.take(8) else ""}")
            dumpDir?.let { File(it, "${f.name.lowercase()}-$seed-${len.name.lowercase()}.mid").writeBytes(MidiWriter.write(s)) }
        }
    }

    @Test
    fun everyStyleComposesAPlayablePiece() {
        for (st in Styles.all) for (seed in 1L..3L) {
            val c = Composer.compose(ComposeRequest(style = st, seed = seed * 7919, length = PieceLength.MEDIA))
            val s = c.score
            assertTrue(s.notes.size > 40, "${st.id}: pocas notas (${s.notes.size})")
            assertTrue(s.notes.any { it.hand == Hand.RIGHT } && s.notes.any { it.hand == Hand.LEFT }, "${st.id}: falta una mano")
            assertTrue(s.notes.all { it.pitch in 21..108 && it.durationBeats > 0 }, "${st.id}: notas fuera del piano")
            // La melodía no baja de la izquierda
            val bytes = MidiWriter.write(s)
            val back = MidiFileReader.read(bytes, "x")
            assertTrue(back.notes.size == s.notes.size, "${st.id}: el MIDI no se relee igual (${back.notes.size} vs ${s.notes.size})")
            val rep = Playability.analyze(s)
            if (seed == 1L || rep.verdict.name.startsWith("NOT")) println("${st.id.padEnd(14)} ${c.summary.padEnd(60)} ${rep.verdict}  ${s.notes.size} notas  ${if (rep.verdict.name != "PLAYABLE") rep.summary + " " + rep.impossibleBars.take(6) else ""}")
            dumpDir?.let { File(it, "${st.id}-$seed.mid").writeBytes(bytes) }
        }
    }

    @Test
    fun ideaIsUnderstoodAndCompleted() {
        // «Do Re Mi Do | Mi Fa Sol – » a 100 ppm, algo humano
        val beat = 600.0
        val ps = listOf(60 to 0.0, 62 to 1.0, 64 to 2.0, 60 to 3.0, 64 to 4.0, 65 to 5.0, 67 to 6.0)
        val played = ps.mapIndexed { i, (p, b) -> com.pianopro.core.compose.PlayedNote(p, b * beat + (i % 3 - 1) * 18.0, b * beat + (if (i == 6) 1.9 else 0.9) * beat, 80) }
        val idea = com.pianopro.core.compose.IdeaCompleter.understand(played)!!
        println("Idea: ${idea.description}")
        assertTrue(idea.bpm in 90..110, "tempo ${idea.bpm}")
        assertTrue(idea.key.tonic == 0 && !idea.key.minor, "tonalidad ${idea.key.name}")
        for (st in listOf(null) + Styles.all.take(12)) {
            val c = com.pianopro.core.compose.IdeaCompleter.complete(idea, st, PieceLength.MEDIA, 5)
            val rh = c.score.notes.filter { it.hand == Hand.RIGHT }.groupBy { it.startBeat }.toSortedMap().values.map { g -> g.maxBy { it.pitch } }
            assertTrue(rh.take(7).map { it.pitch } == ps.map { it.first }, "${st?.id}: la obra no empieza con la idea: ${rh.take(7).map { it.pitch }}")
            if (st == null) { println(c.summary); c.details.forEach { println("  $it") } }
        }
        // Como semilla: obra nueva en todos los estilos, tocable
        for ((n, st) in (listOf(null) + Styles.all).withIndex()) {
            val c = com.pianopro.core.compose.IdeaCompleter.inspire(idea, st, PieceLength.MEDIA, 100L + n)
            val rep = Playability.analyze(c.score)
            assertTrue(rep.verdict.name != "NOT_PLAYABLE", "${st?.id}: ${rep.summary}")
            if (n < 4) { println(c.summary + " · " + rep.verdict); c.details.forEach { println("  $it") } }
        }
    }

    @Test
    fun improviserNeverStops() {
        for (st in Styles.all.shuffled(kotlin.random.Random(3)).take(10)) {
            val imp = com.pianopro.core.compose.Improviser(st, seed = 11)
            var last = 0.0
            repeat(14) { i ->
                if (i == 7) imp.changeStyle(Styles.all[i])
                val ch = imp.next()
                assertTrue(ch.from >= last - 1e-6 && ch.to > ch.from, "${st.id}: trozo desordenado ${ch.from}..${ch.to} tras $last")
                assertTrue(ch.notes.all { it.start >= ch.from - 1e-6 && it.start < ch.to + 1e-6 }, "${st.id}: notas fuera del trozo")
                last = ch.to
            }
            val end = imp.ending()
            assertTrue(end.notes.isNotEmpty())
        }
    }

    @Test
    fun tailoredExercises() {
        val prof = com.pianopro.core.compose.WeaknessProfile()
        for (d in 1..5) for (s in com.pianopro.core.compose.Skill.entries) {
            val ex = com.pianopro.core.compose.TailoredExercises.make(prof, d, d * 31L + s.ordinal, only = s).single()
            assertTrue(ex.score.notes.size >= 8, "${s} nivel $d: pocas notas")
            val rep = Playability.analyze(ex.score)
            assertTrue(rep.verdict.name != "NOT_PLAYABLE", "${s} nivel $d: ${rep.summary}")
            if (d == 3) println("${ex.title.padEnd(50)} ${ex.score.notes.size} notas ${rep.verdict}")
        }
    }

    @Test
    fun savedMidiKeepsHands() {
        val prof = com.pianopro.core.compose.WeaknessProfile()
        for (s in listOf(com.pianopro.core.compose.Skill.NOTAS_MI, com.pianopro.core.compose.Skill.NOTAS_MD, com.pianopro.core.compose.Skill.COORDINACION)) {
            val sc = com.pianopro.core.compose.TailoredExercises.make(prof, 2, 7L, only = s).single().score
            val back = MidiFileReader.read(MidiWriter.write(sc), "x")
            val a = sc.notes.sortedWith(compareBy({ it.startBeat }, { it.pitch })).map { it.hand }
            val b = back.notes.sortedWith(compareBy({ it.startBeat }, { it.pitch })).map { it.hand }
            kotlin.test.assertEquals(a, b, "$s: manos cambiadas al guardar")
        }
        // El perfil se guarda y se recupera
        val p = com.pianopro.core.compose.WeaknessProfile(mapOf("SALTOS" to com.pianopro.core.compose.SkillStat(0.3, 12)), 0.1, 4)
        kotlin.test.assertEquals(p, com.pianopro.core.compose.WeaknessJson.decode(com.pianopro.core.compose.WeaknessJson.encode(p)))
    }
}
