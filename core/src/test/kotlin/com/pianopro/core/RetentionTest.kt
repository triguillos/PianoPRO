package com.pianopro.core

import com.pianopro.core.curriculum.ItemKind
import com.pianopro.core.curriculum.Piece
import com.pianopro.core.curriculum.PieceSource
import com.pianopro.core.curriculum.UnitCourse
import com.pianopro.core.curriculum.UnitCourses
import com.pianopro.core.midi.MidiFileReader
import com.pianopro.core.model.Score
import com.pianopro.core.notation.PopArranger
import com.pianopro.core.notation.SongBook
import com.pianopro.core.notation.WrittenPiece
import com.pianopro.core.progress.EvalRecord
import com.pianopro.core.progress.Lessons
import com.pianopro.core.progress.PieceMinutes
import com.pianopro.core.progress.PracticeEntry
import com.pianopro.core.progress.PracticeTime
import com.pianopro.core.progress.Retention
import com.pianopro.core.progress.SessionKind
import com.pianopro.core.progress.SessionPlanner
import com.pianopro.core.progress.SessionTimes
import com.pianopro.core.progress.UserProfile
import com.pianopro.core.technique.TechniqueGenerator
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Maduración: lo superado vuelve otro día, en frío, y un mal día no quita nada. */
class RetentionTest {
    private val day = 24L * 3600 * 1000
    private val start = 1_800_000_000_000L
    private val c = UnitCourses.course("esc")!!
    private val item = c.units[0].step.items.first { Lessons.sequential(it) }
    private val full = item.options.last()

    private fun rec(d: Int, ok: Boolean, h: Int = 18, nota: Double = if (ok) 9.0 else 5.0, tempo: Double = 80.0) =
        EvalRecord(item.id, full.id, full.title, start + d * day + h * 3600_000L, nota, ok, tempo, 80.0, "Ambas manos")
    private fun user(vararg r: EvalRecord) = UserProfile("u", "Ana", 0, history = r.toList())
    private fun state(vararg r: EvalRecord) = Retention.of(user(*r), c, start).single()

    @Test fun vuelveAlDiaSiguienteYSeAsientaATresDias() {
        assertEquals(1, state(rec(0, true)).due)
        assertEquals(4, state(rec(0, true), rec(1, true)).due)
        assertEquals(11, state(rec(0, true), rec(1, true), rec(4, true)).due)
        val s = state(rec(0, true), rec(1, true), rec(4, true), rec(11, true))
        assertTrue(s.settled); assertEquals(32, s.due)
        // Aunque la unidad no esté terminada: al día siguiente ya toca
        val t = SessionPlanner.plan(user(rec(-1, true)), c, start + 1000, start)
        assertEquals(full.id, SessionPlanner.current(t)!!.pieceId)
    }

    @Test fun unMalDiaNoQuitaNada() {
        val s = state(rec(0, true), rec(1, true), rec(4, false))
        assertEquals(1, s.level); assertEquals(1, s.rough); assertEquals(6, s.due); assertFalse(s.struggling)
        // Vale el mejor intento del día
        assertEquals(state(rec(0, true), rec(1, true), rec(4, true)), state(rec(0, true), rec(1, true), rec(4, false), rec(4, true, 19)))
        // Los días buenos no tienen que ser seguidos
        assertTrue(state(rec(0, true), rec(1, true), rec(4, false), rec(6, true), rec(13, true)).settled)
        // Tocarla mal antes de tiempo no la retrasa
        assertEquals(11, state(rec(0, true), rec(1, true), rec(4, true), rec(10, false)).due)
        assertEquals(1, state(rec(0, true), rec(1, false, nota = 7.5)).level)
        assertEquals(0, state(rec(0, true), rec(1, false, nota = 7.5, tempo = 50.0)).level)
        // Hoy cuenta como hecha, salga como salga
        val done = SessionPlanner.plan(user(rec(-1, true), rec(0, false)), c, start + 20 * 3600_000L, start).single { it.kind == SessionKind.REPASO }
        assertTrue(done.done && done.rough)
    }

    @Test fun laQueSeResisteVaMasDespacioYDescansaMas() {
        val hard = arrayOf(rec(-10, true), rec(-9, false), rec(-3, false))
        val s = state(*hard)
        assertTrue(s.struggling); assertEquals(0, s.due); assertEquals("${full.id}-t80", s.play.id)
        fun task(vararg r: EvalRecord) = SessionPlanner.plan(user(*r), c, start + 20 * 3600_000L, start).single { it.kind == SessionKind.REPASO }
        assertEquals("${full.id}-t80", task(*hard).pieceId); assertFalse(task(*hard).done)
        val slow = rec(0, true).copy(pieceId = "${full.id}-t80")
        assertTrue(task(*hard, slow).let { it.done && !it.rough })
        assertTrue(task(*hard, rec(0, true)).done)
        // Si sale despacio, la próxima vez vuelve a su tempo, y no suma como día bueno
        state(*hard, slow).let { assertEquals(0, it.rough); assertEquals(0, it.level); assertEquals(2, it.due); assertEquals(full.id, it.play.id) }
        // Tocar un escalón sin que toque no cambia nada
        assertEquals(state(rec(0, true)), state(rec(0, true), slow.copy(timestamp = start + 2 * day)))
    }

    @Test fun soloUnaQueSeResistePorSesion() {
        val works = c.units.flatMap { it.step.items }.filter { Lessons.sequential(it) }.distinctBy { Retention.work(it.options.last()) }.take(3)
        val h = works.flatMap { i -> val p = i.options.last()
            listOf(-10 to true, -9 to false, -3 to false).map { (d, ok) -> rec(d, ok).copy(itemId = i.id, pieceId = p.id) } }
        assertEquals(3, Retention.of(user(*h.toTypedArray()), c, start).count { it.struggling && it.due <= 0 })
        assertEquals(1, Retention.dueToday(user(*h.toTypedArray()), c, start).size)
    }

    @Test fun repetirlaAntesDeTiempoNoAdelanta() {
        val s = state(rec(0, true), rec(1, true), rec(2, true), rec(3, true))
        assertEquals(1, s.level); assertEquals(4, s.due)
    }

    @Test fun loDelCursoAnteriorSigueRepasandose() {
        assertEquals(full.id, SessionPlanner.plan(user(rec(-1, true)), UnitCourses.course("esc1")!!, start + 1000, start).first { it.must }.pieceId)
        assertFalse(SessionPlanner.plan(user(rec(-1, true)), UnitCourses.course("pop")!!, start + 1000, start).any { it.must })
    }

    @Test fun ritmoYTiempoGuardado() {
        val p = mapOf(full.id to PieceMinutes(24.0, 2.0))   // 30 min previstos
        // Días antiguos: el tiempo sale de los huecos entre evaluaciones (aquí, 10 min y una pausa larga que no cuenta)
        val a = rec(-1, false, 10); val b = a.copy(timestamp = a.timestamp + 10 * 60_000L); val c2 = b.copy(timestamp = b.timestamp + 5 * 3600_000L, superado = true)
        assertEquals(10.0, PracticeTime.spent(user(a, b, c2), 0, start)[full.id]!!, 1e-6)
        assertEquals(40.0 / 60, PracticeTime.pace(user(a, b, c2), p, start), 1e-6)
        // Con el tiempo guardado manda el tiempo guardado
        var log = PracticeTime.add(emptyList(), full.id, a.timestamp - 60_000, 1200, start - day)
        log = PracticeTime.add(log, full.id, b.timestamp, 1200, start - day)
        assertEquals(2400, log.single().seconds)
        assertEquals(70.0 / 60, PracticeTime.pace(user(a, b, c2).copy(practice = log), p, start), 1e-6)
        assertEquals(log, PracticeTime.merge(log, listOf(log[0].copy(seconds = 5))))
        // Lo de hoy no cambia el ritmo de hoy
        assertEquals(1.0, PracticeTime.pace(user(rec(0, true)), p, start), 1e-6)
    }

    /** Una obra larga se reparte en días, y se descuenta lo ya trabajado. */
    @Test fun obraLargaEnVariosDias() {
        val u = user(); val first = SessionPlanner.plan(u, c, start, start).first { it.itemId != null }
        val id = first.pieceId!!
        fun min(t: SessionTimes) = SessionPlanner.plan(u, c, start, start, times = t).first { it.itemId == first.itemId }
        val big = mapOf(id to PieceMinutes(200.0, 1.0))
        assertTrue(min(SessionTimes(big)).minutes <= c.dailyMinutes); assertTrue("varios días" in min(SessionTimes(big)).detail)
        // Una lectura corta que cae al final del día no es una obra larga
        for (course in UnitCourses.all) { val all = course.units.flatMap { it.step.items }.flatMap { it.options }.associate { it.id to PieceMinutes(5.0, 1.0) }
            assertFalse(SessionPlanner.plan(u, course, start, start, times = SessionTimes(all)).any { "varios días" in it.detail }, course.id) }
        val small = mapOf(id to PieceMinutes(9.0, 1.0))
        assertEquals(12, min(SessionTimes(small)).minutes)
        assertEquals(6, min(SessionTimes(small, 0.5)).minutes)
        assertEquals(8, min(SessionTimes(small, 1.0, mapOf(id to 4.0))).minutes)
    }

    /** Partitura de lo que se puede escribir sin la app; lo de Mutopia se descarga y aquí falta. */
    private fun scoreOf(p: Piece): Score? = runCatching { when (val s = p.source) {
        is PieceSource.Escrita -> WrittenPiece.build(s.spec, p.title)
        is PieceSource.Tecnica -> TechniqueGenerator.build(s.spec)
        is PieceSource.Cancion -> SongBook.build(s.songId, s.arrangement, s.transpose)
        is PieceSource.Pop -> PopArranger.build(s.spec, p.title)
        is PieceSource.Repertorio -> s.apply(MidiFileReader.read(java.io.File("../app/src/main/assets/${s.assetPath}").readBytes(), p.title))
        else -> null
    } }.getOrNull()

    private class Sim(val weeks: Double, val works: Int, val settled: Int, val firstBack: Int, val firstBack90: Int, val lateDays: Int, val pace: Double,
        val planned: Double, val finished: Boolean, val unitDays: List<Pair<Int, Int>>)

    /**
     * Un alumno que estudia cinco días por semana los minutos del curso, que tarda [speed] veces lo previsto (con altibajos) y al que una de
     * cada cinco obras no le sale en frío.
     */
    private fun simulate(course: UnitCourse, speed: Double): Sim {
        val rnd = Random(7)
        val pieces = HashMap<String, PieceMinutes>()
        for (u in course.units) for (i in u.step.items) for (p in i.options)
            (PracticeTime.ofEar(p) ?: scoreOf(p)?.let { PracticeTime.of(i, p, it) })?.let { pieces[p.id] = it }
        val hist = mutableListOf<EvalRecord>(); var practice = listOf<PracticeEntry>(); val seen = mutableSetOf<String>()
        val need = HashMap<String, Double>(); val worked = HashMap<String, Double>()
        val passedOn = HashMap<String, Int>(); val back = mutableListOf<Int>(); val late = mutableListOf<Int>(); val planned = mutableListOf<Int>()
        // Los días de repaso se apuntan solos al tocar, como en la app
        var reviews = listOf<com.pianopro.core.progress.ReviewDay>()
        fun add(r: EvalRecord, s0: Long) { reviews = com.pianopro.core.progress.Reviews.settle(UserProfile("u", "Ana", 0, history = hist.toList(), reviews = reviews), r, s0).reviews; hist += r }
        val repasos = mutableListOf<Int>()
        val guess = LinkedHashMap<String, Int>(); val real = HashMap<String, Int>()
        var d = 0; var finished = false; var pace = 1.0
        while (d < 1400) {
            if (d % 7 < 5) {
                val s0 = start + d * day
                val user = UserProfile("u", "Ana", 0, history = hist.toList(), practice = practice, reviews = reviews)
                val times = PracticeTime.times(user, pieces, s0); pace = times.pace
                val tasks = SessionPlanner.plan(user, course, s0 + 19 * 3600_000L, s0, seen, times = times)
                if (tasks.none { !it.extra }) { finished = true; break }
                // Los días de repaso son más cortos a propósito: se miran aparte
                if (tasks.any { it.once }) repasos += tasks.filter { it.once }.sumOf { it.minutes } else planned += tasks.sumOf { it.minutes }
                SessionPlanner.unitDays(user, course, s0, s0, null, times)?.let { u -> u.of?.let { n -> guess.putIfAbsent(u.unit.id, n) }; real[u.unit.id] = u.day }
                var clock = 0.0
                for (t in tasks.sortedByDescending { it.extra }) {
                    if (t.itemId == null) { seen += t.stepId; clock += t.minutes; continue }
                    if (clock >= course.dailyMinutes && !t.once) break
                    val it = com.pianopro.core.curriculum.CurriculumData.item(t.itemId!!)
                    var open = false
                    val style = (it.options.firstOrNull()?.source as? PieceSource.Pop)?.spec?.style?.name
                    for (id in if (it.kind == ItemKind.TU_CANCION) listOf("mysong~a~b~$style~${it.id}") else t.pieceId?.let { p -> listOf(p) } ?: it.options.take(it.required).map { o -> o.id }) {
                        if (t.extra || t.once) {
                            clock += t.minutes
                            val ok = t.kind != SessionKind.REPASO || rnd.nextInt(5) > 0
                            if (t.kind == SessionKind.REPASO) passedOn.remove(id)?.let { p -> back += d - p }
                            add(EvalRecord(it.id, id, id, s0 + (clock * 60_000).toLong(), if (ok) 9.0 else 5.0, ok, 80.0, 80.0, ""), s0)
                            continue
                        }
                        val total = need.getOrPut(id) { (pieces[id]?.total ?: 30.0) * speed * (0.7 + 0.6 * rnd.nextDouble()) }
                        val today = minOf(total - (worked[id] ?: 0.0), maxOf(1.0, course.dailyMinutes - clock))
                        practice = PracticeTime.add(practice, id, s0 + (clock * 60_000).toLong(), (today * 60).toInt(), s0)
                        clock += today; worked.merge(id, today, Double::plus)
                        if (worked.getValue(id) < total - 0.01) { open = true; break }
                        if (it.kind.name in WORKS && !id.endsWith("-t60") && !id.endsWith("-t80")) passedOn.putIfAbsent(id, d)
                        add(EvalRecord(it.id, id, id, s0 + (clock * 60_000).toLong(), 9.0, true, 80.0, 80.0, ""), s0)
                    }
                    if (open) break
                }
                late += Retention.of(UserProfile("u", "Ana", 0, history = hist.toList()), course, s0).filter { it.level < Retention.SETTLED }.maxOfOrNull { -it.due } ?: 0
            }
            d++
        }
        val all = Retention.of(UserProfile("u", "Ana", 0, history = hist.toList()), course, start + d * day)
        back.sort(); late.sort()
        assertTrue(repasos.max() <= course.dailyMinutes, "${course.id}: un día de repaso de ${repasos.max()} min")
        println("SIM ${course.id} x$speed días de repaso: ${repasos.size}, de unos ${repasos.average().toInt()} min (de ${repasos.min()} a ${repasos.max()})")
        return Sim(d / 7.0, all.size, all.count { it.settled }, back.getOrElse(back.size / 2) { 0 }, back.getOrElse(back.size * 9 / 10) { 0 },
            late.getOrElse(late.size * 9 / 10) { 0 }, pace, planned.average(), finished, guess.map { (u, n) -> n to real.getValue(u) })
    }
    private val WORKS = setOf("CANCION", "METODO", "ESTUDIO", "BARROCA", "CLASICA", "ROMANTICA", "MODERNA", "ESPANOLA", "EXAMEN")

    @Test fun simulacion() {
        for (id in listOf("esc", "pop", "esc1", "esc4", "ep3")) for (v in listOf(0.67, 1.5)) {
            val course = UnitCourses.course(id)!!
            val s = simulate(course, v)
            println("SIM $id x$v: ${"%.0f".format(s.weeks)} semanas, ${s.works} obras, ${s.settled} asentadas, vuelven a los ${s.firstBack} días (90 %: ${s.firstBack90}), " +
                "retraso ${s.lateDays}, ritmo ${"%.2f".format(s.pace)}, sesión de ${"%.0f".format(s.planned)} min (curso ${course.dailyMinutes}), terminado ${s.finished}")
            val err = s.unitDays.map { (g, r) -> Math.abs(g - r) }.average(); val mean = s.unitDays.map { it.second }.average()
            println("SIM $id x$v días por unidad: previstos ${"%.1f".format(s.unitDays.map { it.first }.average())}, de verdad ${"%.1f".format(mean)}, error medio ${"%.1f".format(err)} en ${s.unitDays.size}")
            assertTrue(s.finished, id)
            assertTrue(s.planned in course.dailyMinutes * 0.85..course.dailyMinutes * 1.15, "$id: sesión de ${s.planned} min")
            assertTrue(s.pace in v * 0.75..v * 1.3, "$id: ritmo ${s.pace} y era $v")
            assertTrue(s.firstBack <= 1 && s.lateDays <= 10, "$id: retraso ${s.lateDays}")
            assertTrue(s.settled >= s.works * 0.7, "$id: ${s.settled} asentadas de ${s.works}")
        }
    }
}
