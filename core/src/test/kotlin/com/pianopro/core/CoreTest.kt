package com.pianopro.core

import com.pianopro.core.curriculum.CurriculumData
import com.pianopro.core.curriculum.PieceSource
import com.pianopro.core.eval.EvalKind
import com.pianopro.core.eval.Evaluator
import com.pianopro.core.eval.Performance
import com.pianopro.core.eval.PlayedNote
import com.pianopro.core.midi.MidiFileReader
import com.pianopro.core.model.Hand
import com.pianopro.core.model.Score
import com.pianopro.core.musicxml.MusicXmlReader
import com.pianopro.core.notation.Arrangement
import com.pianopro.core.notation.SongBook
import com.pianopro.core.progress.EvalRecord
import com.pianopro.core.progress.ExportFile
import com.pianopro.core.progress.LevelRef
import com.pianopro.core.progress.ProgressCalculator
import com.pianopro.core.progress.ProgressJson
import com.pianopro.core.progress.UserProfile
import com.pianopro.core.technique.TechniqueGenerator
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CoreTest {
    private fun res(name: String) = javaClass.classLoader.getResourceAsStream(name)!!.readBytes()

    /** Interpretación sintética a partir de la partitura. */
    private fun perform(
        s: Score, tempoFactor: Double = 1.0, jitterMs: Double = 0.0, wrongEvery: Int = 0, skipEvery: Int = 0,
        lhLagMs: Double = 0.0, vel: (Int) -> Int = { 70 }, durFactor: Double = 0.9, seed: Int = 1, accel: Double = 0.0,
    ): Performance {
        val r = Random(seed)
        val out = mutableListOf<PlayedNote>()
        s.notes.forEachIndexed { i, n ->
            if (skipEvery > 0 && i % skipEvery == skipEvery - 1) return@forEachIndexed
            val f = tempoFactor * (1 + accel * n.startBeat / maxOf(1.0, s.endBeat))
            val on = 500 + s.beatToMs(n.startBeat, f) + (r.nextDouble() * 2 - 1) * jitterMs + (if (n.hand == Hand.LEFT) lhLagMs else 0.0)
            val dur = n.durationBeats * 60000 / (s.baseTempo * f) * durFactor
            val p = if (wrongEvery > 0 && i % wrongEvery == wrongEvery - 1) n.pitch + 1 else n.pitch
            out += PlayedNote(p, on, on + dur, vel(i))
        }
        return Performance(out)
    }

    @Test fun midiFiles() {
        val a = MidiFileReader.read(res("bach_anh114.mid"), "Anh114")
        println("Anh114: notas=${a.notes.size} compás=${a.beatsPerMeasureNum}/${a.beatUnit} tempo=${a.baseTempo} MD=${a.notes.count { it.hand == Hand.RIGHT }} compases=${a.totalMeasures()}")
        assertEquals(3, a.beatsPerMeasureNum)
        assertTrue(a.notes.size > 100)
        val c = MidiFileReader.read(res("czerny821_1.mid"), "Czerny")
        println("Czerny: notas=${c.notes.size} compás=${c.beatsPerMeasureNum}/${c.beatUnit} tempo=${c.baseTempo} compases=${c.totalMeasures()}")
    }

    @Test fun songsAndTechniqueBuild() {
        for (s in SongBook.songs) for (a in Arrangement.values()) {
            val sc = SongBook.build(s.id, a)
            assertTrue(sc.notes.isNotEmpty(), s.id)
        }
        var n = 0
        for (st in CurriculumData.allSteps) for (it in st.items) for (p in it.options) {
            val src = p.source
            if (src is PieceSource.Tecnica) { val sc = TechniqueGenerator.build(src.spec); assertTrue(sc.notes.size >= 5, p.title); n++ }
            if (src is PieceSource.Cancion) SongBook.build(src.songId, src.arrangement, src.transpose)
        }
        println("Ejercicios técnicos: $n")
        val esc = TechniqueGenerator.build(com.pianopro.core.technique.TechniqueSpec(com.pianopro.core.technique.TechniqueType.ESCALA, "C", com.pianopro.core.technique.TechniqueHands.MD, 1))
        assertEquals(listOf(60, 62, 64, 65, 67, 69, 71, 72, 71, 69, 67, 65, 64, 62, 60), esc.notes.map { it.pitch })
        val am = TechniqueGenerator.build(com.pianopro.core.technique.TechniqueSpec(com.pianopro.core.technique.TechniqueType.ESCALA, "Am", com.pianopro.core.technique.TechniqueHands.MI, 1))
        assertEquals(listOf(45, 47, 48, 50, 52, 53, 56, 57), am.notes.map { it.pitch }.take(8))
    }

    private fun show(label: String, s: Score, p: Performance, kind: EvalKind = EvalKind.PIEZA): Double {
        val r = Evaluator.evaluate(s, p, kind)
        println("\n== $label: ${r.nota} (${r.calificacion}) superado=${r.superado} tempo=${r.tempoTocado}/${r.tempoObjetivo}")
        r.criterios.forEach { println("   ${it.nombre}: ${it.nota} — ${it.detalle}") }
        r.problemas.forEach { println("   ! $it") }
        r.consejos.forEach { println("   > $it") }
        r.fortalezas.forEach { println("   + $it") }
        return r.nota
    }

    @Test fun evaluatorBehaves() {
        val bach = MidiFileReader.read(res("bach_anh114.mid"))
        val perfect = show("Bach perfecto", bach, perform(bach, jitterMs = 8.0, vel = { 70 + (it % 3) }))
        assertTrue(perfect >= 9.0, "perfecto=$perfect")
        val slow = show("Bach lento (60 %)", bach, perform(bach, tempoFactor = 0.6, jitterMs = 10.0))
        assertTrue(slow < perfect)
        val wrong = show("Bach con errores (1 de cada 12 equivocada, 1 de cada 15 omitida)", bach, perform(bach, jitterMs = 15.0, wrongEvery = 12, skipEvery = 15))
        assertTrue(wrong < 8.0, "errores=$wrong")
        val messy = show("Bach ritmo irregular", bach, perform(bach, jitterMs = 120.0))
        assertTrue(messy < perfect)
        val lag = show("Bach con la MI retrasada 90 ms", bach, perform(bach, jitterMs = 8.0, lhLagMs = 90.0))
        assertTrue(lag < perfect)
        val accel = show("Bach acelerando", bach, perform(bach, jitterMs = 8.0, accel = 0.5))
        assertTrue(accel < perfect)
        val half = Performance(perform(bach).notes.take(bach.notes.size / 2))
        val h = show("Bach a medias", bach, half)
        assertTrue(h < 5.0)

        val esc = TechniqueGenerator.build(com.pianopro.core.technique.TechniqueSpec(com.pianopro.core.technique.TechniqueType.ESCALA, "C", com.pianopro.core.technique.TechniqueHands.MJ, 2, tempo = 80.0))
        show("Escala MJ perfecta", esc, perform(esc, jitterMs = 6.0, vel = { 70 + (it % 2) }), EvalKind.TECNICA)
        show("Escala MJ desigual", esc, perform(esc, jitterMs = 40.0, vel = { if ((it / 2) % 2 == 0) 50 else 95 }), EvalKind.TECNICA)

        val song = SongBook.build("himno-alegria", Arrangement.MJ_ACORDES)
        show("Himno MJ: acompañamiento más fuerte que la melodía", song, perform(song, jitterMs = 10.0, vel = { 70 }).let { p ->
            Performance(p.notes.map { n -> if (n.pitch < 60) n.copy(velocity = 90) else n.copy(velocity = 60) })
        })
    }

    @Test fun progressAndExport() {
        val u0 = UserProfile("u1", "Javier", 0)
        val calc0 = ProgressCalculator(u0)
        assertEquals("eb1", calc0.level().course.id)
        assertEquals(1, calc0.level().stepNumber)
        val step1 = CurriculumData.course("eb1").steps[0]
        val recs = step1.items.flatMap { item -> item.options.take(item.required).map { EvalRecord(item.id, it.id, it.title, 1L, 8.0, true, 80.0, 80.0, "Ambas") } }
        val u1 = u0.copy(history = recs)
        assertEquals(2, ProgressCalculator(u1).level().stepNumber)
        val u2 = u0.copy(manualLevel = LevelRef("eb2", 3))
        val l2 = ProgressCalculator(u2).level()
        println("Nivel manual: ${l2.label} progreso curso=${l2.courseProgress}")
        assertEquals("eb2", l2.course.id); assertEquals(3, l2.stepNumber)
        val ex = ProgressJson.encodeExport(ExportFile(exportedAt = 5L, users = listOf(u1)))
        val back = ProgressJson.decodeExport(ex)
        assertEquals(u1, back.users[0])
        val merged = ProgressJson.merge(u1, u1.copy(history = u1.history + EvalRecord("x", "y", "t", 9L, 5.0, false, 1.0, 1.0, "Ambas")))
        assertEquals(u1.history.size + 1, merged.history.size)
    }

    @Test fun musicXml() {
        val xml = """<?xml version="1.0"?><score-partwise><work><work-title>Prueba</work-title></work><part-list><score-part id="P1"/></part-list>
          <part id="P1"><measure number="1"><attributes><divisions>2</divisions><time><beats>3</beats><beat-type>4</beat-type></time><staves>2</staves></attributes>
          <direction><sound tempo="90"/></direction>
          <note><pitch><step>C</step><octave>5</octave></pitch><duration>2</duration><staff>1</staff></note>
          <note><pitch><step>E</step><octave>5</octave></pitch><duration>2</duration><staff>1</staff><tie type="start"/></note>
          <note><pitch><step>E</step><octave>5</octave></pitch><duration>2</duration><staff>1</staff><tie type="stop"/></note>
          <backup><duration>6</duration></backup>
          <note><pitch><step>C</step><octave>3</octave></pitch><duration>6</duration><staff>2</staff></note>
          <note><chord/><pitch><step>G</step><alter>0</alter><octave>3</octave></pitch><duration>6</duration><staff>2</staff></note>
          </measure></part></score-partwise>"""
        val s = MusicXmlReader.read(xml.toByteArray())
        assertEquals("Prueba", s.title); assertEquals(3, s.beatsPerMeasureNum); assertEquals(90.0, s.baseTempo)
        assertEquals(4, s.notes.size)
        assertEquals(2.0, s.notes.first { it.pitch == 76 }.durationBeats)
        assertEquals(2, s.notes.count { it.hand == Hand.LEFT })
    }
}

class WriterTest {
    @Test fun roundTrip() {
        val res = javaClass.classLoader.getResourceAsStream("bach_anh114.mid")!!.readBytes()
        val bach = com.pianopro.core.midi.MidiFileReader.read(res, "Minueto")
        for ((name, s) in listOf("bach" to bach,
            "himno" to com.pianopro.core.notation.SongBook.build("himno-alegria", com.pianopro.core.notation.Arrangement.MJ_ALBERTI),
            "escala" to com.pianopro.core.technique.TechniqueGenerator.build(com.pianopro.core.technique.TechniqueSpec(com.pianopro.core.technique.TechniqueType.ESCALA, "Am", com.pianopro.core.technique.TechniqueHands.MJ, 2, staccato = true)))) {
            val xml = com.pianopro.core.musicxml.MusicXmlWriter.write(s)
            java.io.File("/tmp/$name.musicxml").writeText(xml)
            val back = com.pianopro.core.musicxml.MusicXmlReader.read(xml.toByteArray())
            println("$name: notas ${s.notes.size} -> ${back.notes.size}, armadura ${back.keyFifths}")
            assertEquals(s.notes.map { it.pitch }.sorted(), back.notes.map { it.pitch }.sorted(), name)
        }
    }
}

class MarksTest {
    @Test fun marksOnScore() {
        val res = javaClass.classLoader.getResourceAsStream("bach_anh114.mid")!!.readBytes()
        val s = com.pianopro.core.midi.MidiFileReader.read(res, "Minueto")
        val r = kotlin.random.Random(3)
        val out = mutableListOf<PlayedNote>()
        s.notes.sortedBy { it.startBeat }.forEachIndexed { i, n ->
            if (i == 20 || i == 21) return@forEachIndexed                       // omitidas
            var on = 500 + s.beatToMs(n.startBeat)
            if (i == 40) on += 60000 / s.baseTempo * 0.5                         // a destiempo (media parte tarde)
            val p = if (i == 10 || i == 60) n.pitch + 2 else n.pitch                 // equivocadas
            out += PlayedNote(p, on + r.nextDouble() * 10, on + n.durationBeats * 60000 / s.baseTempo * 0.9, 70)
            if (i == 80) out += PlayedNote(n.pitch + 7, on + 60000 / s.baseTempo * 0.5, on + 60000 / s.baseTempo, 60) // de más
        }
        val ev = Evaluator.evaluate(s, Performance(out.sortedBy { it.onsetMs }))
        println("nota=${ev.nota} correctas=${ev.notasCorrectas} equivocadas=${ev.notasEquivocadas} omitidas=${ev.notasOmitidas} demás=${ev.notasDeMas}")
        val colors = com.pianopro.core.eval.EvalMarks.expectedColors(s, ev)
        println("marcas partitura: ${colors.values.groupingBy { it }.eachCount()}")
        val (ps, pc) = com.pianopro.core.eval.EvalMarks.playedScore(s, ev)
        println("marcas tocado: ${pc.values.groupingBy { it }.eachCount()} notas=${ps.notes.size}")
        assertEquals(2, ev.notasEquivocadas)
        assertTrue(colors.values.count { it == com.pianopro.core.eval.EvalMarks.GRIS } >= 2)
        assertTrue(pc.values.any { it == com.pianopro.core.eval.EvalMarks.MORADO })
        java.io.File("/tmp/marks_expected.musicxml").writeText(com.pianopro.core.musicxml.MusicXmlWriter.write(s, colors))
        java.io.File("/tmp/marks_played.musicxml").writeText(com.pianopro.core.musicxml.MusicXmlWriter.write(ps, pc))
    }
}

class FollowerTest {
    @Test fun followsWithErrors() {
        val res = javaClass.classLoader.getResourceAsStream("bach_anh114.mid")!!.readBytes()
        val s = com.pianopro.core.midi.MidiFileReader.read(res, "Minueto")
        val f = com.pianopro.core.eval.ScoreFollower(s)
        val notes = s.notes.sortedWith(compareBy({ it.startBeat }, { it.pitch }))
        notes.forEachIndexed { i, n ->
            val t = 500 + s.beatToMs(n.startBeat)
            if (i % 17 == 5) return@forEachIndexed           // omitida
            f.onNote(if (i % 23 == 7) n.pitch + 1 else n.pitch, t) // equivocada
            if (i % 29 == 3) f.onNote(40, t + 5)                     // de más
            if (i % 31 == 9) for (k in 0 until 5) f.onNote(n.pitch - 7 + k * 3, t + 150 + k * 4) // manotazo de 5 notas
            if (i == 100 || i == 150) assertTrue(kotlin.math.abs(f.beat!! - n.startBeat) <= 1.0, "beat ${f.beat} vs ${n.startBeat}")
        }
        println("follower: beat=${f.beat} end=${f.reachedEnd} progress=${f.progress}")
        assertTrue(f.reachedEnd)
    }

    @Test fun wrongNoteDoesNotJump() {
        val n = listOf(60, 62, 64, 65, 67, 64).mapIndexed { i, p -> com.pianopro.core.model.ScoreNote(p, i.toDouble(), 1.0) }
        val s = com.pianopro.core.model.Score("t", n)
        val f = com.pianopro.core.eval.ScoreFollower(s)
        assertEquals(null, f.beat)                 // sin tocar, no hay cursor
        f.onNote(60, 0.0); assertEquals(0.0, f.beat)
        f.onNote(64, 500.0); assertEquals(1.0, f.beat)   // Mi en vez de Re: fallo en el sitio del Re, sin saltar
        f.onNote(64, 1000.0); assertEquals(2.0, f.beat)  // sigue: Mi
        f.onNote(65, 1500.0); assertEquals(3.0, f.beat)
        // Salto de verdad: Do, Mi, Fa, Sol -> se confirma y sigue
        val g = com.pianopro.core.eval.ScoreFollower(s)
        g.onNote(60, 0.0); g.onNote(65, 500.0); g.onNote(67, 1000.0)
        assertEquals(4.0, g.beat)
    }
}

class RoceTest {
    @Test fun roceTolerated() {
        val s = com.pianopro.core.technique.TechniqueGenerator.build(com.pianopro.core.technique.TechniqueSpec(com.pianopro.core.technique.TechniqueType.ESCALA, "C", com.pianopro.core.technique.TechniqueHands.MD, 1))
        val base = s.notes.map { n -> val on = 500 + s.beatToMs(n.startBeat); PlayedNote(n.pitch, on, on + n.durationBeats * 60000 / s.baseTempo * 0.9, 70) }
        val roce = PlayedNote(base[3].pitch + 1, base[3].onsetMs + 20, base[3].onsetMs + 80, 30)
        val r1 = Evaluator.evaluate(s, Performance((base + roce).sortedBy { it.onsetMs }), EvalKind.TECNICA)
        println("roce: ${r1.nota} superado=${r1.superado} ${r1.motivosNoSuperado}")
        assertTrue(r1.superado)
        val clara = PlayedNote(base[3].pitch + 5, base[3].onsetMs + 200, base[3].onsetMs + 500, 75)
        val r2 = Evaluator.evaluate(s, Performance((base + clara).sortedBy { it.onsetMs }), EvalKind.TECNICA)
        println("clara: ${r2.nota} superado=${r2.superado} ${r2.motivosNoSuperado}")
        assertTrue(!r2.superado)
    }
}

class CurriculumTest {
    private val repDir = java.io.File("../app/src/main/assets/repertorio")

    private fun load(p: com.pianopro.core.curriculum.Piece): Score? = when (val src = p.source) {
        is PieceSource.Tecnica -> TechniqueGenerator.build(src.spec)
        is PieceSource.Repertorio -> src.apply(MidiFileReader.read(java.io.File(repDir, src.file).readBytes(), p.title))
        else -> null
    }

    /** Teclas blancas que abarca una mano (5 = posición fija de cinco dedos). */
    private fun whiteSpan(ps: List<Int>): Int {
        val w = intArrayOf(0, 0, 1, 1, 2, 3, 3, 4, 4, 5, 5, 6)
        fun wk(p: Int) = (p / 12) * 7 + w[p % 12]
        return wk(ps.max()) - wk(ps.min()) + 1
    }

    @Test fun realScoresAndCounts() {
        val c1 = CurriculumData.course("eb1")
        assertEquals(3, c1.steps.size)
        // Nada de canciones de memoria ni estudios generados: solo partituras reales y técnica estándar
        // (en el programa de conservatorio; los métodos de enseñanza sí usan el cancionero)
        for (st in CurriculumData.courses.flatMap { it.steps }) for (it in st.items) for (p in it.options) {
            val src = p.source
            assertTrue(src is PieceSource.Mutopia || src is PieceSource.Repertorio || src is PieceSource.Tecnica, p.title)
            if (src is PieceSource.Tecnica) assertTrue(src.spec.type != com.pianopro.core.technique.TechniqueType.ESTUDIO, p.title)
            if (src is PieceSource.Repertorio) {
                val s = load(p)!!
                assertTrue(s.notes.size >= 10, "${p.title}: ${s.notes.size} notas")
                com.pianopro.core.musicxml.MusicXmlWriter.write(s)
            }
        }
        // 1.er trimestre de 1.º: todas las obras en posición fija de cinco dedos
        for (it in c1.steps[0].items) for (p in it.options) {
            val s = load(p) ?: continue
            for (h in listOf(Hand.LEFT, Hand.RIGHT)) {
                val ps = s.notes.filter { n -> n.hand == h }.map { n -> n.pitch }
                if (ps.isNotEmpty()) assertTrue(whiteSpan(ps) <= 5, "${p.title} (${h.etiqueta}) abarca ${whiteSpan(ps)} teclas blancas")
            }
        }
        for (c in listOf(c1, CurriculumData.course("eb2"))) {
            val req = c.steps.sumOf { s -> s.items.filter { !it.optional }.sumOf { it.required } }
            val opts = c.steps.flatMap { s -> s.items.flatMap { it.options } }.distinctBy { it.id }.size
            println("${c.id}: elementos a superar=$req, piezas distintas=$opts")
        }
        val ids = CurriculumData.allSteps.flatMap { it.items }.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        // Cada pieza aparece con un único título/fuente
        val pieces = CurriculumData.allSteps.flatMap { s -> s.items.flatMap { it.options } }
        val dup = pieces.distinct().groupBy { it.id }.filter { it.value.size > 1 }
        assertTrue(dup.isEmpty(), "Piezas con el mismo id y distinto tempo o título: " + dup.map { (k, v) -> "$k " + v.map { it.maxTempo } })
    }

    @Test fun pickupFromMuseScore() {
        val p = CurriculumData.allPieces.getValue("rep-bach-anh122")
        val s = load(p)!!
        println("Anh. 122: ${s.beatsPerMeasureNum}/${s.beatUnit} anacrusa=${s.pickupBeats} compases=${s.totalMeasures()}")
        assertTrue(s.pickupBeats > 0 && s.beatsPerMeasureNum >= 2)
    }

    @Test fun oldManualLevelStillWorks() {
        val u = UserProfile("u", "J", 0, manualLevel = LevelRef("eb1", 5))
        val l = ProgressCalculator(u).level()
        assertEquals("eb1", l.course.id); assertEquals(3, l.stepNumber)
    }
}

class RenderSamples {
    @Test fun samples() {
        val dir = java.io.File("../app/src/main/assets/repertorio")
        for (f in listOf("bach-anh122", "bartok-pn-01", "czerny-recreacion-1", "duvernoy-176-02"))
            java.io.File("/tmp/s_$f.musicxml").writeText(com.pianopro.core.musicxml.MusicXmlWriter.write(MidiFileReader.read(java.io.File(dir, "$f.mid").readBytes(), f)))
    }
}

class RepeatedNotesTest {
    @Test fun repeatedNotesNotPenalized() {
        // Notas repetidas (Do Do Do Do...) tocadas soltando la tecla a mitad de valor para poder repetirla
        val notes = (0 until 32).map { i -> com.pianopro.core.model.ScoreNote(60 + (i / 4) % 5, i.toDouble(), 1.0) }
        val s = Score("rep", notes, listOf(com.pianopro.core.model.TempoChange(0.0, 100.0)))
        val perf = Performance(notes.map { n -> val on = 500 + n.startBeat * 600; PlayedNote(n.pitch, on, on + (if (notes.any { it.pitch == n.pitch && it.startBeat == n.startBeat + 1 }) 330.0 else 570.0), 70) })
        val r = Evaluator.evaluate(s, perf)
        val art = r.criterios.first { it.id == "articulacion" }
        println("articulación con notas repetidas: ${art.nota} ${art.detalle}")
        assertTrue((art.nota ?: 10.0) >= 8.5)
    }
}

class AppendPagesTest {
    @Test fun twoPagesBecomeOneScore() {
        val dir = java.io.File("../app/src/main/assets/repertorio")
        val a = MidiFileReader.read(java.io.File(dir, "bach-anh132.mid").readBytes(), "p1")
        val b = MidiFileReader.read(java.io.File(dir, "bach-anh132.mid").readBytes(), "p2")
        val ab = a.append(b)
        assertEquals(a.notes.size + b.notes.size, ab.notes.size)
        assertEquals(a.totalMeasures() + b.totalMeasures(), ab.totalMeasures())
        // Se puede guardar y volver a leer como MusicXML
        val xml = com.pianopro.core.musicxml.MusicXmlWriter.write(ab)
        val back = MusicXmlReader.read(xml.toByteArray(), "x")
        println("2 páginas: ${ab.totalMeasures()} compases, ${back.notes.size} notas releídas de ${ab.notes.size}")
        assertTrue(back.notes.size >= ab.notes.size * 0.95)
    }
}

class PracticeTest {
    private fun sample(): com.pianopro.core.model.Score {
        val n = mutableListOf<com.pianopro.core.model.ScoreNote>()
        // 2 compases de 4/4: derecha negras Do-Re-Mi-Fa / Sol-Fa-Mi-Re; izquierda redondas Do3 y Sol2
        listOf(60, 62, 64, 65, 67, 65, 64, 62).forEachIndexed { i, p -> n += com.pianopro.core.model.ScoreNote(p, i.toDouble(), 1.0) }
        n += com.pianopro.core.model.ScoreNote(48, 0.0, 4.0, hand = com.pianopro.core.model.Hand.LEFT)
        n += com.pianopro.core.model.ScoreNote(43, 4.0, 4.0, hand = com.pianopro.core.model.Hand.LEFT)
        return com.pianopro.core.model.Score("t", n)
    }

    @kotlin.test.Test fun planAndWait() {
        val plan = com.pianopro.core.practice.PracticePlan(sample(), com.pianopro.core.model.HandSelection.RIGHT, 2, 2)
        kotlin.test.assertEquals(4, plan.steps.size)
        kotlin.test.assertEquals(listOf(43), plan.accompaniment.map { it.pitch })
        val f = com.pianopro.core.practice.WaitFollower(plan.steps)
        kotlin.test.assertEquals(com.pianopro.core.practice.WaitResult.STEP_DONE, f.onNote(67))
        kotlin.test.assertEquals(com.pianopro.core.practice.WaitResult.WRONG, f.onNote(60))
        kotlin.test.assertEquals(com.pianopro.core.practice.WaitResult.IGNORED, f.onNote(67))
        f.onNote(65); f.onNote(64)
        kotlin.test.assertEquals(com.pianopro.core.practice.WaitResult.FINISHED, f.onNote(62))
        kotlin.test.assertEquals(1, f.wrong)
        kotlin.test.assertEquals(1, f.errorsByBar[2])
    }

    @kotlin.test.Test fun timedScoring() {
        val plan = com.pianopro.core.practice.PracticePlan(sample(), com.pianopro.core.model.HandSelection.BOTH, 1, 2)
        val ms = plan.steps.map { it.beat * 500 }
        val played = plan.steps.flatMap { st -> st.pitches.map { com.pianopro.core.practice.TimedNote(it, st.beat * 500 + 40) } }.filter { it.pitch != 64 }
        val r = com.pianopro.core.practice.TimedScorer.score(plan.steps, ms, played, 150.0)
        kotlin.test.assertEquals(10, r.expected)
        kotlin.test.assertEquals(8, r.hits)
        kotlin.test.assertEquals(80, r.percent)
        kotlin.test.assertEquals(1, r.errorsByBar[1]); kotlin.test.assertEquals(1, r.errorsByBar[2])
    }

    @kotlin.test.Test fun waitKeepsGoingAfterMistake() {
        val st = listOf(60, 62, 64, 65).mapIndexed { i, p -> com.pianopro.core.practice.PracticeStep(i.toDouble(), setOf(p), 1) }
        val f = com.pianopro.core.practice.WaitFollower(st, continueOnError = true)
        kotlin.test.assertEquals(com.pianopro.core.practice.WaitResult.STEP_DONE, f.onNote(60))
        kotlin.test.assertEquals(com.pianopro.core.practice.WaitResult.WRONG, f.onNote(70))    // nota falsa: espera a la siguiente
        kotlin.test.assertEquals(1, f.index)
        kotlin.test.assertEquals(com.pianopro.core.practice.WaitResult.MISSED, f.onNote(64))     // la falsa sustituía al Re: sigue en el Mi
        kotlin.test.assertEquals(com.pianopro.core.practice.WaitResult.FINISHED, f.onNote(65))
        kotlin.test.assertTrue(f.finished)
        kotlin.test.assertEquals(3, f.correct); kotlin.test.assertEquals(1, f.wrong)
        // Lo que notaba Javier: toca Mi en vez de Re; el cursor no salta al siguiente Mi
        val cde = listOf(60, 62, 64, 65, 67, 64).mapIndexed { i, p -> com.pianopro.core.practice.PracticeStep(i.toDouble(), setOf(p), 1) }
        val j = com.pianopro.core.practice.WaitFollower(cde, continueOnError = true)
        j.onNote(60)
        kotlin.test.assertEquals(com.pianopro.core.practice.WaitResult.WRONG, j.onNote(64))
        kotlin.test.assertEquals(1, j.index); kotlin.test.assertEquals(1.0, j.lastBeat)
        // Salto de verdad (Do, Mi, Fa): lo confirman dos notas seguidas
        val k = com.pianopro.core.practice.WaitFollower(cde, continueOnError = true)
        k.onNote(60); k.onNote(64); k.onNote(65)
        kotlin.test.assertEquals(4, k.index); kotlin.test.assertEquals(1, k.wrong); kotlin.test.assertEquals(3, k.correct)
        // Nota de más: Do, (falsa), Re -> sigue normal, un fallo
        val g = com.pianopro.core.practice.WaitFollower(st, continueOnError = true)
        g.onNote(60); g.onNote(71)
        kotlin.test.assertEquals(com.pianopro.core.practice.WaitResult.STEP_DONE, g.onNote(62))
        kotlin.test.assertEquals(2, g.index); kotlin.test.assertEquals(1, g.wrong)
        // Nota cambiada: Do, (falsa en vez de Re), Mi -> sigue en el Fa, un solo fallo (no "saltos")
        val h = com.pianopro.core.practice.WaitFollower(st, continueOnError = true)
        h.onNote(60); h.onNote(63)
        kotlin.test.assertEquals(com.pianopro.core.practice.WaitResult.MISSED, h.onNote(64))
        kotlin.test.assertEquals(3, h.index); kotlin.test.assertEquals(1, h.wrong); kotlin.test.assertEquals(2, h.correct)
        val strict = com.pianopro.core.practice.WaitFollower(st)
        kotlin.test.assertEquals(com.pianopro.core.practice.WaitResult.WRONG, strict.onNote(70))
        kotlin.test.assertEquals(0, strict.index)
    }

    @kotlin.test.Test fun incompleteChordCountsAsMistake() {
        val W = com.pianopro.core.practice.WaitResult.MISSED
        // Acorde Do-Mi-Sol y luego Fa: tocar solo el Do y pasar al Fa son 2 fallos (Mi y Sol)
        val st = listOf(setOf(60, 64, 67), setOf(65), setOf(69)).mapIndexed { i, p -> com.pianopro.core.practice.PracticeStep(i.toDouble(), p, 1) }
        val f = com.pianopro.core.practice.WaitFollower(st, continueOnError = true)
        kotlin.test.assertEquals(com.pianopro.core.practice.WaitResult.PARTIAL, f.onNote(60))
        kotlin.test.assertEquals(W, f.onNote(65))
        kotlin.test.assertEquals(2, f.index); kotlin.test.assertEquals(2, f.wrong); kotlin.test.assertEquals(2, f.correct)
        // Acorde entero: sin fallos
        val g = com.pianopro.core.practice.WaitFollower(st, continueOnError = true)
        g.onNote(64); g.onNote(60); g.onNote(67); g.onNote(65)
        kotlin.test.assertEquals(0, g.wrong); kotlin.test.assertEquals(2, g.index)
        // Una nota falsa dentro del acorde y luego el Fa: falsa (1) + las dos que faltaban del acorde menos la sustituida (1) = 2
        val h = com.pianopro.core.practice.WaitFollower(st, continueOnError = true)
        h.onNote(60); h.onNote(62)
        kotlin.test.assertEquals(W, h.onNote(65))
        kotlin.test.assertEquals(2, h.wrong); kotlin.test.assertEquals(2, h.index)
        // Saltarse el acorde entero (Fa, Sol): cuenta sus 3 notas
        val k = com.pianopro.core.practice.WaitFollower(st, continueOnError = true)
        k.onNote(65); k.onNote(69)
        kotlin.test.assertTrue(k.finished); kotlin.test.assertEquals(3, k.wrong)
    }

    @kotlin.test.Test fun barsFromOneInclusiveWithPickup() {
        // Anacrusa de 1 negra y compases de 4/4: anacrusa (0-1), c.1 (1-5), c.2 (5-9), c.3 (9-13)
        val n = listOf(0.0, 1.0, 3.0, 5.0, 8.0, 9.0, 12.0).mapIndexed { i, b -> com.pianopro.core.model.ScoreNote(60 + i, b, 1.0) }
        val s = com.pianopro.core.model.Score("t", n, pickupBeats = 1.0)
        val p1 = com.pianopro.core.practice.PracticePlan(s, com.pianopro.core.model.HandSelection.BOTH, 0, 2)
        kotlin.test.assertEquals(1, p1.fromBar)
        kotlin.test.assertEquals(listOf(0.0, 1.0, 3.0, 5.0, 8.0), p1.steps.map { it.beat })   // del 1 al 2: anacrusa + 1 + 2
        kotlin.test.assertEquals(1, p1.steps.first().bar)
        val p2 = com.pianopro.core.practice.PracticePlan(s, com.pianopro.core.model.HandSelection.BOTH, 2, 3)
        kotlin.test.assertEquals(listOf(5.0, 8.0, 9.0, 12.0), p2.steps.map { it.beat })      // del 2 al 3, los dos incluidos
        kotlin.test.assertEquals(1, com.pianopro.core.practice.PhraseFinder.find(s).first().fromBar)
    }
}

class PhraseTest {
    @kotlin.test.Test fun findsFourBarPhrases() {
        val n = mutableListOf<com.pianopro.core.model.ScoreNote>()
        // 8 compases de 4/4: negras seguidas, y una blanca + silencio al final de los compases 4 y 8.
        var beat = 0.0
        for (bar in 1..8) {
            if (bar % 4 == 0) { n += com.pianopro.core.model.ScoreNote(60, beat, 2.0); beat += 4.0 }
            else for (i in 0 until 4) { n += com.pianopro.core.model.ScoreNote(62 + (bar + i) % 5, beat, 1.0); beat += 1.0 }
        }
        val s = com.pianopro.core.model.Score("t", n, keyFifths = 0)
        val ph = com.pianopro.core.practice.PhraseFinder.find(s)
        kotlin.test.assertEquals(listOf(com.pianopro.core.practice.Phrase(1, 4), com.pianopro.core.practice.Phrase(5, 8)), ph)
    }

    @kotlin.test.Test fun realPieceHasPhrases() {
        val p = com.pianopro.core.curriculum.CurriculumData.allPieces.values.first { it.source is com.pianopro.core.curriculum.PieceSource.Repertorio }
        val src = p.source as com.pianopro.core.curriculum.PieceSource.Repertorio
        val f = java.io.File("../app/src/main/assets/" + src.assetPath)
        if (!f.exists()) return
        val s = src.apply(com.pianopro.core.midi.MidiFileReader.read(f.readBytes(), p.title))
        val ph = com.pianopro.core.practice.PhraseFinder.find(s)
        println("Frases de ${p.title} (${s.totalMeasures()} compases): " + ph.joinToString { "${it.fromBar}-${it.toBar}" })
        kotlin.test.assertTrue(ph.isNotEmpty())
        kotlin.test.assertEquals(s.totalMeasures(), ph.last().toBar)
    }
}

class GuidedTest {
    private fun coach() = com.pianopro.core.practice.GuidedCoach(
        listOf(com.pianopro.core.practice.Phrase(1, 4), com.pianopro.core.practice.Phrase(5, 8)), 8, hasLeft = true, hasRight = true)

    @kotlin.test.Test fun walksThroughStages() {
        val c = coach()
        kotlin.test.assertEquals(com.pianopro.core.practice.GuidedStage.RIGHT, c.stage)
        c.onRound(100, emptyMap())                       // perfecta a la primera: superada, espera a «Progresar»
        kotlin.test.assertEquals(com.pianopro.core.practice.GuidedStage.RIGHT, c.stage); kotlin.test.assertTrue(c.ready)
        c.onRound(100, emptyMap())                       // sin pulsar, sigue con lo mismo
        kotlin.test.assertEquals(com.pianopro.core.practice.GuidedStage.RIGHT, c.stage)
        c.advanceNow()
        kotlin.test.assertEquals(com.pianopro.core.practice.GuidedStage.LEFT, c.stage); kotlin.test.assertFalse(c.ready)
        kotlin.test.assertEquals(com.pianopro.core.model.HandSelection.LEFT, c.task.hand)
        c.onRound(80, emptyMap()); repeat(3) { c.onRound(95, emptyMap()) }   // izquierda peor que la derecha: 4 seguidas
        kotlin.test.assertEquals(com.pianopro.core.practice.GuidedStage.LEFT, c.stage)
        c.onRound(95, emptyMap())
        kotlin.test.assertTrue(c.ready); c.advanceNow()
        kotlin.test.assertEquals(com.pianopro.core.practice.GuidedStage.BOTH_WAIT, c.stage)
        repeat(3) { c.onRound(92, emptyMap()) }
        c.advanceNow()
        kotlin.test.assertEquals(com.pianopro.core.practice.GuidedStage.BOTH_TEMPO, c.stage)
        kotlin.test.assertEquals(0.4, c.speed, 1e-9)
        repeat(4) { c.onRound(95, emptyMap()) }          // 0.4 → 0.6
        kotlin.test.assertEquals(com.pianopro.core.practice.GuidedStage.BOTH_TEMPO, c.stage)
        c.onRound(95, emptyMap())                         // buena a 0.6: superada
        kotlin.test.assertTrue(c.ready); c.advanceNow()   // frase 2
        kotlin.test.assertEquals(1, c.phraseIndex)
        kotlin.test.assertEquals(com.pianopro.core.practice.GuidedStage.RIGHT, c.stage)
        val saved = c.save()
        val c2 = coach(); c2.restore(saved)
        kotlin.test.assertEquals(1, c2.phraseIndex); kotlin.test.assertEquals(com.pianopro.core.practice.GuidedStage.RIGHT, c2.stage)
    }

    @kotlin.test.Test fun stuckBarGetsFixed() {
        val c = coach()
        c.skip(); c.skip()
        kotlin.test.assertEquals(com.pianopro.core.practice.GuidedStage.BOTH_WAIT, c.stage)
        c.onRound(60, mapOf(3 to 3)); c.onRound(55, mapOf(3 to 4))
        kotlin.test.assertEquals(com.pianopro.core.practice.GuidedStage.FIX_BAR, c.stage)
        kotlin.test.assertEquals(3, c.task.fromBar); kotlin.test.assertEquals(3, c.task.toBar)
        repeat(3) { c.onRound(100, emptyMap()) }
        kotlin.test.assertEquals(com.pianopro.core.practice.GuidedStage.BOTH_WAIT, c.stage)
    }

    @kotlin.test.Test fun tempoGoesDownOnMistakesOnlyIfEnabled() {
        for (slow in listOf(true, false)) {
            val c = coach(); c.slowDownOnMistakes = slow
            c.skip(); c.skip(); c.skip()
            kotlin.test.assertEquals(com.pianopro.core.practice.GuidedStage.BOTH_TEMPO, c.stage)
            c.onRound(95, emptyMap()); c.onRound(95, emptyMap())       // 0.4 → 0.5
            kotlin.test.assertEquals(0.5, c.speed, 1e-9)
            c.onRound(40, emptyMap()); c.onRound(30, emptyMap())       // dos vueltas malas
            kotlin.test.assertEquals(if (slow) 0.4 else 0.5, c.speed, 1e-9)
            c.onRound(95, emptyMap())                                 // al progresar, sigue subiendo
            kotlin.test.assertEquals(if (slow) 0.45 else 0.55, c.speed, 1e-9)
        }
    }

    // ---- Unión de dos frases (compases 4 y 5)
    private fun atChain() = coach().also { it.restore("1;CHAIN;0.5") }
    private val stages = com.pianopro.core.practice.GuidedStage.entries.associateBy { it.name }
    private fun assertStage(name: String, c: com.pianopro.core.practice.GuidedCoach) = kotlin.test.assertEquals(stages[name], c.stage)

    @kotlin.test.Test fun joinIsPractisedAloneAndReturnsToChain() {
        val c = atChain()
        c.onRound(80, mapOf(4 to 3, 2 to 1))
        assertStage("CHAIN", c)                                    // una sola vuelta no basta
        val msg = c.onRound(80, mapOf(5 to 2, 7 to 1))             // da igual cuál de los dos compases falle
        assertStage("JOIN", c)
        kotlin.test.assertTrue("compases 4–5" in msg, msg)
        kotlin.test.assertEquals(4, c.task.fromBar); kotlin.test.assertEquals(5, c.task.toBar)
        kotlin.test.assertTrue(c.task.atTempo); kotlin.test.assertEquals(0.5, c.task.speed, 1e-9)
        kotlin.test.assertEquals(com.pianopro.core.model.HandSelection.BOTH, c.task.hand)
        c.onRound(95, emptyMap()); c.onRound(95, emptyMap())
        c.onRound(80, mapOf(4 to 2))                               // rompe la racha, sigue en la unión
        c.onRound(95, emptyMap()); c.onRound(95, emptyMap())
        assertStage("JOIN", c)
        val out = c.onRound(95, emptyMap())
        kotlin.test.assertTrue("¡Unión resuelta! Volvemos a las frases juntas." in out, out)
        assertStage("CHAIN", c)
        kotlin.test.assertEquals(1, c.task.fromBar); kotlin.test.assertEquals(8, c.task.toBar)
        kotlin.test.assertEquals(0.5, c.speed, 1e-9)
    }

    @kotlin.test.Test fun joinIsDetectedEvenInRoundsAbove90() {
        val c = atChain()                                          // frases largas: la unión falla y aun así sale un 92 %
        c.onRound(92, mapOf(4 to 1, 5 to 1)); c.onRound(92, mapOf(5 to 3))
        assertStage("JOIN", c)
    }

    @kotlin.test.Test fun joinNotTriggeredByOtherErrors() {
        for (bar in listOf(2, 3, 6, 7)) {                          // en mitad de A o de B: el compás difícil de siempre
            val c = atChain()
            c.onRound(80, mapOf(bar to 3, 4 to 1)); c.onRound(80, mapOf(bar to 3, 5 to 1))
            assertStage("FIX_BAR", c)
            kotlin.test.assertEquals(bar, c.task.fromBar)
        }
        val alt = atChain()                                        // vueltas no seguidas
        alt.onRound(80, mapOf(4 to 3)); alt.onRound(95, emptyMap()); alt.onRound(80, mapOf(4 to 3))
        assertStage("CHAIN", alt)
        val single = atChain()                                     // un fallo suelto por vuelta no es un tropiezo
        repeat(2) { single.onRound(85, mapOf(4 to 1)) }
        assertStage("CHAIN", single)
        val alone = coach().also { it.restore("1;BOTH_TEMPO;0.5") }   // la frase B sola no tiene unión
        repeat(2) { alone.onRound(80, mapOf(5 to 3)) }
        assertStage("FIX_BAR", alone)
    }

    @kotlin.test.Test fun joinInWholePieceReturnsToWholePiece() {
        val c = coach().also { it.restore("1;WHOLE;0.5") }
        repeat(2) { c.onRound(80, mapOf(4 to 2, 5 to 2)) }
        assertStage("JOIN", c)
        repeat(3) { c.onRound(100, emptyMap()) }
        assertStage("WHOLE", c)
    }

    @kotlin.test.Test fun joinSavesAndRestores() {
        val c = atChain(); repeat(2) { c.onRound(80, mapOf(4 to 3)) }
        val c2 = coach(); c2.restore(c.save())
        assertStage("JOIN", c2); kotlin.test.assertEquals(4, c2.task.fromBar)
        repeat(3) { c2.onRound(100, emptyMap()) }
        assertStage("CHAIN", c2)
        kotlin.test.assertEquals("1;CHAIN;0.5", c2.save())         // sin unión, el formato de siempre
        kotlin.test.assertTrue(c.save().startsWith("1;CHAIN;0.5"))  // las versiones anteriores leen los tres primeros campos
        val bad = coach(); bad.restore("1;CHAIN;0.5;UNION;3")      // unión que ya no existe: se ignora
        assertStage("CHAIN", bad)
        c.restore("0;RIGHT;0.4")                                   // «Olvidar» en plena unión
        assertStage("RIGHT", c); kotlin.test.assertEquals("0;RIGHT;0.4", c.save())
    }

    @kotlin.test.Test fun joinButtonsLeaveCoherently() {
        fun inJoin() = atChain().also { c -> repeat(2) { c.onRound(80, mapOf(4 to 3)) }; assertStage("JOIN", c) }
        val s = inJoin(); s.skip(); assertStage("CHAIN", s)         // saltar: solo la unión
        val r = inJoin(); r.restartPhrase(); assertStage("RIGHT", r); kotlin.test.assertEquals(1, r.phraseIndex)
        val p = coach().also { it.restore("1;CHAIN;0.6") }
        p.onRound(95, emptyMap()); kotlin.test.assertTrue(p.ready)  // encadenar ya superado y luego tropieza
        repeat(2) { p.onRound(80, mapOf(5 to 3)) }
        assertStage("JOIN", p); kotlin.test.assertTrue(p.ready); kotlin.test.assertEquals("obra completa", p.nextLabel())
        p.advanceNow(); assertStage("WHOLE", p); kotlin.test.assertFalse(p.ready)
    }

    @kotlin.test.Test fun finishesWithWholePiece() {
        val c = com.pianopro.core.practice.GuidedCoach(listOf(com.pianopro.core.practice.Phrase(1, 4)), 4, hasLeft = false, hasRight = true)
        kotlin.test.assertEquals(com.pianopro.core.practice.GuidedStage.BOTH_WAIT, c.stage)
        c.skip(); c.skip()
        kotlin.test.assertEquals(com.pianopro.core.practice.GuidedStage.WHOLE, c.stage)
        kotlin.test.assertEquals(0.4, c.speed, 1e-9)
        repeat(3) { c.onRound(100, emptyMap()) }          // 0.4 → 0.55 → 0.6 y superada
        c.advanceNow()
        kotlin.test.assertEquals(com.pianopro.core.practice.GuidedStage.POLISH, c.stage)
        kotlin.test.assertEquals(0.65, c.speed, 1e-9)
        repeat(3) { c.onRound(100, emptyMap()) }          // sube hasta el 100 %
        kotlin.test.assertEquals(1.0, c.speed, 1e-9)
        c.onRound(100, emptyMap()); c.advanceNow()
        kotlin.test.assertEquals(com.pianopro.core.practice.GuidedStage.DONE, c.stage)
        kotlin.test.assertEquals(1f, c.progress)
    }
}
