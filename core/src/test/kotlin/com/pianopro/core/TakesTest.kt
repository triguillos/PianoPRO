package com.pianopro.core

import com.pianopro.core.eval.PedalEvent
import com.pianopro.core.eval.Performance
import com.pianopro.core.eval.PlayedNote
import com.pianopro.core.progress.EvalRecord
import com.pianopro.core.progress.ProgressJson
import com.pianopro.core.progress.RecitalTake
import com.pianopro.core.progress.SharedTake
import com.pianopro.core.progress.TakeCodec
import com.pianopro.core.progress.Takes
import com.pianopro.core.progress.UserProfile
import com.pianopro.core.progress.asPlayable
import com.pianopro.core.teaching.EvalLine
import com.pianopro.core.teaching.StudentReport
import java.time.LocalDate
import java.time.ZoneId
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Escuchar tu evolución: qué grabaciones se conservan, cuáles se comparan y qué se manda al profesor. */
class TakesTest {
    private val zone = ZoneId.of("Europe/Madrid")
    private val now = at("2027-06-15")
    private fun at(day: String, h: Int = 18) = LocalDate.parse(day).atTime(h, 0).atZone(zone).toInstant().toEpochMilli()
    private fun rec(day: String, nota: Double, piece: String = "a", manos: String = "Ambas manos", h: Int = 18, arreglo: String? = null, file: String? = "$piece$day-$h-$manos") =
        EvalRecord("i", piece, "Obra $piece", at(day, h), nota, nota >= 7, 80.0, 80.0, manos, grabacion = file, arreglo = arreglo)
    private fun user(vararg r: EvalRecord, recitals: List<RecitalTake> = emptyList(), stars: Set<String> = emptySet()) =
        UserProfile("u", "Ana", 0, history = r.toList(), recitalTakes = recitals, starredTakes = stars)
    private fun gone(u: UserProfile) = Takes.expired(Takes.of(u), now, zone).map { it.file }.toSet()

    @Test fun `se quedan la primera, la mejor, la ultima y una al mes`() {
        val u = user(rec("2027-01-02", 4.0), rec("2027-01-10", 6.0), rec("2027-01-20", 5.0),   // enero: primera, la del mes y una que sobra
            rec("2027-02-03", 9.0), rec("2027-02-04", 7.0),                                       // febrero: la mejor de todas y una que sobra
            rec("2027-03-01", 8.0), rec("2027-03-02", 8.0))                                       // marzo: a igual nota, la más reciente; esa es también la última
        assertEquals(setOf(u.history[2], u.history[4], u.history[5]).map { it.grabacion }.toSet(), gone(u))
    }

    @Test fun `lo de los ultimos tres meses y lo que tiene estrella no se borra`() {
        val star = rec("2027-01-20", 5.0)
        val u = user(rec("2027-01-02", 4.0), rec("2027-01-10", 6.0), star, rec("2027-04-01", 3.0), rec("2027-04-02", 3.5), rec("2027-04-03", 3.2), stars = setOf(star.grabacion!!))
        assertEquals(emptySet(), gone(u))
    }

    @Test fun `borrar dos veces seguidas no quita nada mas`() {
        val r = Random(3)
        val all = (0 until 200).map { i -> rec(LocalDate.of(2026, 6, 1).plusDays(i.toLong()).toString(), r.nextInt(0, 41) / 4.0, piece = "p${i % 3}") }
        val takes = Takes.of(user(*all.toTypedArray()))
        val left = takes - Takes.expired(takes, now, zone).toSet()
        assertTrue(left.size in 9..30, "${left.size}")
        assertEquals(emptyList(), Takes.expired(left, now, zone))
        for (g in takes.groupBy { it.work }.values) { assertTrue(g.first() in left); assertTrue(g.last() in left); assertTrue(Takes.best(g)!! in left) }
    }

    @Test fun `cada obra y cada forma de tocarla van por separado, pero los escalones de tempo son la misma`() {
        val u = user(rec("2027-01-01", 5.0, "a-t60"), rec("2027-01-02", 4.0, "a-t80"), rec("2027-01-03", 6.0, "a"), rec("2027-01-02", 4.0, manos = "Mano derecha"), rec("2027-01-02", 4.0, "b"))
        assertEquals(setOf("a-t802027-01-02-18-Ambas manos"), gone(u))
        assertEquals(listOf("a", "b"), Takes.works(Takes.of(u)).map { it.first().work })
    }

    @Test fun `antes y ahora compara lo mismo`() {
        fun pair(vararg r: EvalRecord) = Takes.beforeAndNow(Takes.of(user(*r)))?.let { it.first.at to it.second.at }
        assertNull(pair())
        assertNull(pair(rec("2027-01-01", 5.0), rec("2027-01-02", 5.0, manos = "Mano derecha")))
        assertEquals(at("2027-01-02") to at("2027-02-02"), pair(rec("2027-01-01", 5.0, manos = "Mano derecha"), rec("2027-01-02", 5.0), rec("2027-02-02", 7.0), rec("2027-03-01", 8.0, manos = "Mano derecha")))
        assertEquals(at("2027-01-01") to at("2027-03-01"), pair(rec("2027-01-01", 5.0, manos = "Mano derecha"), rec("2027-01-02", 5.0), rec("2027-03-01", 8.0, manos = "Mano derecha")))
    }

    @Test fun `las de los recitales cuentan aunque no tengan nota`() {
        val r = listOf(RecitalTake("a", "Obra a", at("2027-05-01"), "r1", recital = "Navidad"), RecitalTake("a", "Obra a", at("2027-06-01"), "r2", 9.0, "Verano"))
        val u = user(rec("2027-01-01", 5.0), recitals = r)
        val t = Takes.of(u)
        assertEquals("Navidad", t[1].recital)
        assertEquals("r2", Takes.best(t)!!.file)
        assertEquals("r2", Takes.beforeAndNow(t)!!.second.file)
    }

    @Test fun `al unir dos copias no se pierden ni se repiten`() {
        val r1 = RecitalTake("a", "A", 1, "r1"); val r2 = RecitalTake("a", "A", 2, "r2")
        val m = ProgressJson.merge(user(recitals = listOf(r2), stars = setOf("x")), user(recitals = listOf(r1, r2), stars = setOf("y")))
        assertEquals(listOf(r1, r2), m.recitalTakes)
        assertEquals(setOf("x", "y"), m.starredTakes)
    }

    /** Una evaluación de un paso (60, 80 o 100 %) de una obra a 100 negras/min, tocada a [bpm]. */
    private fun step(day: String, pct: Int, nota: Double, bpm: Double = pct.toDouble()) =
        rec(day, nota, if (pct == 100) "a" else "a-t$pct").let { it.copy(tempoObjetivo = pct.toDouble(), tempoTocado = bpm, superado = nota >= 7 && bpm >= pct * 0.85,
            pieceTitle = if (pct == 100) "Obra · a tempo (100 %)" else "Obra · al $pct %") }
    private fun sent(vararg r: EvalRecord) = Takes.share(Takes.of(user(*r)), 250_000) { perf(50) }

    @Test fun `un 10 al 60 no gana a un 9 a tempo`() {
        val s = sent(step("2027-01-01", 60, 10.0), step("2027-01-02", 80, 9.5), step("2027-01-03", 100, 9.0), step("2027-01-04", 100, 8.0, 97.0), step("2027-01-05", 60, 10.0))
        assertEquals(listOf("la mejor" to 9.0, "la última" to 8.0, "la primera" to 10.0), s.map { it.role to it.nota })
        assertEquals(listOf("al 100 % · 100 negras/min", "al 100 % · 97 negras/min", "al 60 % · 60 negras/min"), s.map { it.speed })
        assertEquals(setOf("Obra"), s.map { it.title }.toSet())
    }

    @Test fun `si aun no la toca a tempo, la velocidad mas alta superada`() {
        assertEquals(listOf(80, 60), sent(step("2027-01-01", 60, 10.0), step("2027-01-02", 80, 8.0), step("2027-01-03", 60, 10.0)).map { it.percent })
        // El 80 % sin superar no quita el sitio al 60 % superado
        assertEquals(listOf<Pair<Int?, String>>(60 to ""), sent(step("2027-01-01", 60, 8.0), step("2027-01-02", 80, 4.0)).map { it.percent to it.role })
        // Tocar despacio la obra entera no es tocarla a tempo, y se dice la velocidad de verdad
        val s = sent(step("2027-01-01", 80, 9.0), step("2027-01-02", 100, 5.0, 55.0))
        assertEquals(listOf(80), s.map { it.percent })
        assertEquals(listOf(55), sent(step("2027-01-02", 100, 5.0, 55.0)).map { it.percent })
    }

    @Test fun `la mejor y la ultima a tempo no se borran nunca`() {
        val best = step("2026-10-02", 100, 9.0); val last = step("2026-10-20", 100, 8.0)
        val u = user(step("2026-10-01", 60, 10.0), best, step("2026-10-10", 100, 7.5), last, step("2026-10-25", 60, 10.0), step("2026-11-01", 60, 10.0))
        assertEquals(setOf(u.history[2].grabacion, u.history[4].grabacion), gone(u))
    }

    @Test fun `ahora es la ultima a tempo y no un repaso lento`() {
        val a = step("2027-01-01", 60, 10.0); val b = step("2027-01-02", 100, 8.0); val c = step("2027-01-03", 60, 10.0)
        assertEquals(a.timestamp to b.timestamp, Takes.beforeAndNow(Takes.of(user(a, b, c)))!!.let { it.first.at to it.second.at })
        assertEquals(b.timestamp to c.timestamp, Takes.beforeAndNow(Takes.of(user(b, c)))!!.let { it.first.at to it.second.at })
        assertEquals(b.timestamp, Takes.top(Takes.of(user(a, b, c)))!!.at)
    }

    @Test fun `si falta sitio, antes la mejor de cada obra que la primera de una`() {
        val u = user(step("2027-01-01", 60, 9.0), step("2027-01-02", 100, 8.0), rec("2027-02-01", 5.0, "b"), rec("2027-02-02", 7.0, "b"))
        assertEquals(listOf("b", "a", "b", "a"), Takes.share(Takes.of(u), 250_000) { perf(50) }.map { it.work })
    }

    @Test fun `las tomas de versiones anteriores dicen su velocidad por el titulo`() {
        assertEquals("al 60 %", SharedTake(1, "a", "Obra · al 60 %", 9.0, data = "").speed)
        assertEquals("", SharedTake(1, "a", "Obra", 9.0, data = "").speed)
    }

    @Test fun `el titulo de los pasos se limpia`() {
        for (p in com.pianopro.core.curriculum.CurriculumData.allSteps.flatMap { it.items }.filter { it.required == 3 && it.options.firstOrNull()?.id.orEmpty().endsWith("-t60") })
            assertEquals(1, p.options.map { com.pianopro.core.curriculum.stageTitle(it.title) }.toSet().size, p.title)
    }

    private fun perf(n: Int, seed: Int = 1): Performance {
        val r = Random(seed); var t = 0.0
        return Performance(List(n) { t += r.nextDouble(0.0, 400.0); PlayedNote(r.nextInt(21, 109), t, t + r.nextDouble(40.0, 900.0), r.nextInt(1, 128)) },
            List(n / 5) { PedalEvent(it * 700.0 + 0.4, it % 2 == 0) })
    }

    @Test fun `lo que se manda al profesor suena igual`() {
        val p = perf(500)
        val d = TakeCodec.decode(TakeCodec.encode(p))!!
        assertEquals(p.notes.size, d.notes.size)
        for ((a, b) in p.notes.zip(d.notes)) {
            assertEquals(a.pitch, b.pitch); assertEquals(a.velocity, b.velocity)
            assertEquals(a.onsetMs, b.onsetMs, 0.51); assertEquals(a.offsetMs, b.offsetMs, 1.01)
        }
        assertEquals(p.pedal.map { it.down }, d.pedal.map { it.down })
        for ((a, b) in p.pedal.zip(d.pedal)) assertEquals(a.timeMs, b.timeMs, 0.51)
        assertEquals(Performance(emptyList()), TakeCodec.decode(TakeCodec.encode(Performance(emptyList()))))
        for (bad in listOf("", "hola", "%%%", TakeCodec.encode(p).take(40))) assertNull(TakeCodec.decode(bad))
    }

    @Test fun `al profesor le llegan primera, mejor y ultima sin pasarse de sitio`() {
        val u = user(rec("2027-01-01", 5.0), rec("2027-01-02", 9.0), rec("2027-01-03", 6.0), rec("2027-01-04", 7.0), rec("2027-02-01", 7.0, "b", "Mano derecha"))
        val s = Takes.share(Takes.of(u), 250_000) { perf(300) }
        assertEquals(listOf("b", "a", "a", "a"), s.map { it.work })
        assertEquals(setOf(5.0, 9.0, 7.0), s.drop(1).map { it.nota }.toSet())
        assertEquals("Mano derecha", s[0].how); assertEquals("", s[1].how)
        assertNotNull(s[0].performance())
        val one = s[0].data.length
        assertEquals(1, Takes.share(Takes.of(u), one + 400) { perf(300) }.size)
        assertEquals(0, Takes.share(Takes.of(u), 0) { perf(300) }.size)
        assertEquals(0, Takes.share(Takes.of(u), 250_000) { null }.size)
    }

    @Test fun `las tomas nunca hacen que el servidor rechace el resumen`() {
        val long = "«Título \"larguísimo\"» ".repeat(200)
        val takes = List(60) { SharedTake(it.toLong(), "w$it", long, 7.0, "", "A".repeat(8000)) }
        fun size(r: StudentReport) = r.encode().length
        val base = StudentReport("Ana", 1, evals = List(40) { EvalLine(it.toLong(), "p", long, 5.0, false, "Ambas manos") })
        val r = base.withTakes(takes)
        assertTrue(size(r) < 500_000); assertTrue(r.takes.isNotEmpty() && r.takes.size < 60)
        assertEquals(base.evals, r.evals)
        assertEquals(takes.take(5), base.withTakes(takes.take(5)).takes)
        // Si el resumen ya va casi lleno, se va sin tomas pero entero
        val full = base.copy(name = "x".repeat(StudentReport.MAX_CHARS - size(base) - 100))
        assertEquals(full, full.withTakes(takes))
    }

    @Test fun `se vuelve a tocar con su pedal desde la primera nota`() {
        val p = Performance(listOf(PlayedNote(60, 500.0, 900.0, 70), PlayedNote(64, 1500.0, 2500.0, 80)),
            listOf(PedalEvent(0.0, true), PedalEvent(1000.0, false), PedalEvent(1600.0, true)))
        val s = p.asPlayable()!!
        assertEquals(0.0, s.notes[0].startBeat); assertEquals(1000.0, s.beatToMs(s.notes[1].startBeat), 1e-6)
        assertEquals(listOf(0.0 to 0.5, 1.1 to 2.0), s.pedal.map { it.startBeat to it.endBeat })
        assertNull(Performance(emptyList()).asPlayable())
    }
}
