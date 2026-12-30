package com.pianopro.core

import com.pianopro.core.curriculum.ItemKind
import com.pianopro.core.curriculum.LessonNav
import com.pianopro.core.curriculum.StudyUnit
import com.pianopro.core.curriculum.UnitCourse
import com.pianopro.core.curriculum.UnitCourses
import com.pianopro.core.progress.AppData
import com.pianopro.core.progress.DayEnd
import com.pianopro.core.progress.EvalRecord
import com.pianopro.core.progress.HomeToday
import com.pianopro.core.progress.Lessons
import com.pianopro.core.progress.Locks
import com.pianopro.core.progress.Optionals
import com.pianopro.core.progress.ProgressCalculator
import com.pianopro.core.progress.ProgressJson
import com.pianopro.core.progress.Retention
import com.pianopro.core.progress.ReviewDay
import com.pianopro.core.progress.ReviewPick
import com.pianopro.core.progress.Reviews
import com.pianopro.core.progress.SessionPlanner
import com.pianopro.core.progress.SessionTask
import com.pianopro.core.progress.UserProfile
import com.pianopro.core.sync.SyncKind
import com.pianopro.core.sync.SyncState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Los días de los repasos de [units], hechos: para probar lo que viene después. Hace falta haber superado lo obligatorio de cada nivel. */
internal fun doneReviews(units: List<StudyUnit>): List<ReviewDay> = units.filter { it.isReview }.flatMap { x ->
    val p = UnitCourses.courseOfStep(x.id)!!.levelOf(x.id)!!.units.last { it.isStudy }.step.items.first { Lessons.counts(it) }
    (1..x.step.items.single().required).map { n -> ReviewDay(x.id, n, 0, listOf(ReviewPick(p.id, p.options.first().id))) }
}

/** La unidad de repaso con la que acaba cada nivel: qué entra cada día, cuántos días dura y cuándo se sigue. */
class ReviewsTest {
    private val day = 24L * 3600 * 1000
    private val start = 1_800_000_000_000L
    private val pop = UnitCourses.course("pop")!!
    private val reviews = UnitCourses.all.flatMap { c -> c.units.filter { it.isReview }.map { c to it } }

    private fun rec(item: String, piece: String, t: Long, ok: Boolean = true) = EvalRecord(item, piece, piece, t, if (ok) 9.0 else 5.0, ok, 80.0, 80.0, "Ambas manos")
    private fun at(d: Int, h: Int = 18) = start + d * day + h * 3600_000L

    /** Todo lo obligatorio del curso anterior a [u] superado, lo último hace [ago] días; los repasos de antes, hechos. */
    private fun upTo(c: UnitCourse, u: StudyUnit, ago: Int = 1): UserProfile {
        val before = c.units.takeWhile { it.id != u.id }
        val hist = before.flatMapIndexed { i, x -> x.step.items.filter { Lessons.counts(it) }.flatMap { it.options.map { p -> rec(it.id, p.id, at(-ago - (before.size - i) + 1)) } } }
        return UserProfile("u", "Ana", 0, history = hist, reviews = doneReviews(before))
    }
    /** Lo que hace la app al evaluar. */
    private fun UserProfile.play(item: String, piece: String, t: Long, startOfDay: Long, ok: Boolean = true): UserProfile {
        val r = rec(item, piece, t, ok)
        return Reviews.settle(this, r, startOfDay).let { it.copy(history = it.history + r) }
    }
    private fun plan(u: UserProfile, c: UnitCourse, d: Int) = SessionPlanner.plan(u, c, at(d), at(d, 0))
    private fun UserProfile.playDay(c: UnitCourse, d: Int, bad: Set<String> = emptySet()): UserProfile {
        var u = this; var n = 0
        while (true) {
            val t = SessionPlanner.current(plan(u, c, d)) ?: return u
            assertTrue(t.once, "${t.where} ${t.title}")
            u = u.play(t.itemId!!, t.pieceId!!, at(d) + n * 60_000L, at(d, 0), t.pieceId!! !in bad)
            assertTrue(++n < 30, "la sesión no acaba")
        }
    }

    @Test fun losRepasosSustituyenALosExamenes() {
        assertEquals(36, reviews.size)
        assertEquals(setOf("esc4-p39", "ep6-p39"), UnitCourses.all.flatMap { it.units }.filter { it.isExam }.map { it.id }.toSet())
        for ((c, u) in reviews) {
            assertEquals(if (c.id == "esc" || c.id == "pop") 2 else 3, Reviews.of(UserProfile("u", "Ana", 0), u.id)!!.base, u.id)
            assertNull(UnitCourses.displayNumber(u.step)); assertEquals("repaso", Lessons.label(u.step)); assertEquals("el", Lessons.article(u.step))
        }
        assertEquals("26 unidades y 5 repasos", pop.countLabel())
        assertEquals("12 unidades, 2 repasos y 1 simulacro", UnitCourses.course("esc4")!!.countLabel())
    }

    @Test fun cadaDiaTraeObrasTecnicaLecturaOidoYAlgoNuevo() {
        for ((c, u) in reviews) {
            val user = upTo(c, u); val rev = Reviews.of(user, u.id)!!
            assertEquals(u, ProgressCalculator(user).currentUnit(c), u.id)
            val lines = rev.today(at(0, 0))!!.lines
            val kinds = lines.filter { !it.pick.fresh }.map { it.item.kind }
            assertTrue(kinds.count { it in Retention.WORKS } >= 2, "${u.id}: $kinds")
            assertTrue(ItemKind.OIDO in kinds, u.id); assertTrue(ItemKind.TECNICA in kinds || ItemKind.ACORDES in kinds, u.id)
            if (c.id != "pop") assertTrue(ItemKind.LECTURA in kinds, u.id)
            val fresh = lines.single { it.pick.fresh }
            assertTrue(fresh.item.optional && user.history.none { it.pieceId == fresh.piece.id }, u.id)
            assertEquals(lines.size, lines.map { it.piece.id }.distinct().size, u.id)
            // Dos versiones de una canción no salen el mismo día: parecería repetida
            val works = lines.filter { it.item.kind in Retention.WORKS }; assertEquals(works.size, works.map { it.title }.distinct().size, u.id)
            assertTrue(lines.size in 5..12, "${u.id}: ${lines.size}")
            // Todo se puede abrir
            val locks = Locks(user); lines.forEach { assertNull(locks.pieceLock(it.item.id, it.piece.id), "${u.id}: ${it.piece.id}") }
        }
    }

    /** De principio a fin en los 36: se hacen los días previstos, cada uno con cosas distintas, y se abre lo siguiente. */
    @Test fun haciendoLosDiasSeAvanza() {
        for ((c, u) in reviews) {
            var user = upTo(c, u); val base = Reviews.of(user, u.id)!!.base
            for (d in 0 until base) {
                assertFalse(Locks(user).passable(u.step), "${u.id} día $d")
                assertEquals(d + 1, SessionPlanner.unitDays(user, c, at(d), at(d, 0))!!.day, u.id)
                user = user.playDay(c, d)
            }
            assertTrue(Locks(user).complete(u.step), u.id)
            val picks = user.reviews.filter { it.stepId == u.id }.flatMap { it.picks }.map { it.pieceId }
            assertTrue(picks.distinct().size >= picks.size - 2, "${u.id}: $picks")
            LessonNav.nextLesson(u.step)?.let { assertNull(Locks(user).lessonLock(it), u.id) }
            // Al día siguiente la sesión ya es de lo siguiente
            assertTrue(plan(user, c, base).none { it.once }, u.id)
        }
    }

    @Test fun loQueNoSaleAlargaElRepasoHastaCincoDiasYDespuesDejaPasar() {
        val u = pop.units.first { it.isReview }
        var user = upTo(pop, u)
        val bad = Reviews.of(user, u.id)!!.today(at(0, 0))!!.lines.first { it.item.kind in Retention.WORKS }.piece.id
        // Sale el tercer día: un día más, solo con eso
        var ok = user.playDay(pop, 0, setOf(bad))
        assertTrue(plan(ok, pop, 0).single { it.pieceId == bad && it.once }.failed)
        ok = ok.playDay(pop, 1, setOf(bad))
        assertEquals(3, Reviews.of(ok, u.id)!!.needed); assertFalse(Locks(ok).passable(u.step))
        assertEquals(listOf(bad), plan(ok, pop, 2).filter { it.once }.map { it.pieceId })
        ok = ok.playDay(pop, 2)
        assertTrue(Locks(ok).passable(u.step))
        // No sale nunca: a los cinco días se sigue
        for (d in 0 until 5) { assertFalse(Locks(user).passable(u.step), "día $d"); user = user.playDay(pop, d, setOf(bad)) }
        assertTrue(Locks(user).passable(u.step)); assertEquals(5, user.reviews.size)
        // Terminado no se vuelve a abrir, aunque después falle
        val later = user.play(pop.units[0].step.items[0].id, bad, at(9), at(9, 0), false)
        assertTrue(Locks(later).passable(u.step)); assertEquals(5, later.reviews.size)
    }

    @Test fun losRepasosEspaciadosVanDentro() {
        val u = pop.units.first { it.isReview }; val user = upTo(pop, u)
        val due = Retention.dueToday(user, pop, at(0, 0)).map { it.piece.id }
        assertTrue(due.isNotEmpty())
        val tasks = plan(user, pop, 0)
        assertTrue(tasks.none { it.must }); assertTrue(tasks.filter { it.pieceId != null }.groupBy { it.pieceId }.all { it.value.size == 1 })
        assertTrue(tasks.filter { it.once }.map { it.pieceId }.containsAll(due.take(2)))
        // En Inicio, cada cosa es una línea y el botón sigue por la primera
        val home = HomeToday.of(tasks); assertEquals(tasks.count { it.once }, home.fresh.size); assertTrue(home.review.isEmpty())
    }

    @Test fun elDiaDeAcabarLaUnidadNoEmpiezaSoloYSePuedeAdelantar() {
        val u = pop.units.first { it.isReview }; val last = pop.units[pop.units.indexOf(u) - 1]
        val end = last.step.items.last { Lessons.counts(it) }
        val before = upTo(pop, last, ago = 1).let { x -> x.copy(history = x.history + last.step.items.filter { Lessons.counts(it) && it.id != end.id }.flatMap { i -> i.options.map { rec(i.id, it.id, at(-1)) } }) }
        val user = end.options.fold(before) { x, p -> x.play(end.id, p.id, at(0), at(0, 0)) }
        assertEquals(u, ProgressCalculator(user).currentUnit(pop))
        assertTrue(plan(user, pop, 0).none { it.once }); assertNull(SessionPlanner.current(plan(user, pop, 0).filter { !it.must }))
        assertEquals(listOf<ReviewDay>(), user.reviews)
        // Repetir hoy una pieza que entraría en el repaso no lo empieza
        val p = Reviews.of(user, u.id)!!.today(at(0, 0))!!.lines.first()
        assertTrue(user.play(p.item.id, p.piece.id, at(0, 20), at(0, 0)).reviews.isEmpty())
        // A mano, sí; y no se repite lo que se acaba de tocar
        var now = Reviews.start(user, u.id, at(0, 19), at(0, 0))
        assertEquals(1, now.reviews.size); assertTrue(now.reviews[0].picks.none { it.pieceId == end.options.last().id })
        assertTrue(plan(now, pop, 0).any { it.once })
        for (x in now.reviews[0].picks) now = now.play(x.itemId, x.pieceId, at(0, 21), at(0, 0))
        assertEquals(1, Reviews.of(now, u.id)!!.completed); assertNull(SessionPlanner.current(plan(now, pop, 0).filter { it.once }))
        // El segundo día espera a mañana, o se adelanta
        assertEquals(1, now.reviews.size)
        assertEquals(2, Reviews.start(now, u.id, at(0, 22), at(0, 0)).reviews.size)
        assertFalse(plan(now, pop, 1).filter { it.once }.any { it.done })
        // Empezar dos veces no hace nada
        val two = Reviews.start(now, u.id, at(0, 22), at(0, 0)); assertEquals(two, Reviews.start(two, u.id, at(0, 23), at(0, 0)))
    }

    @Test fun unDiaAMediasSigueAlDiaSiguiente() {
        val u = pop.units.first { it.isReview }; var user = upTo(pop, u)
        val list = plan(user, pop, 0).filter { it.once }
        user = user.play(list[2].itemId!!, list[2].pieceId!!, at(0), at(0, 0))
        // Tocar en otro orden no cambia la lista
        assertEquals(list.map { it.pieceId }, plan(user, pop, 0).filter { it.once }.map { it.pieceId })
        assertEquals(list.map { it.pieceId } - list[2].pieceId, plan(user, pop, 1).filter { it.once }.map { it.pieceId })
        assertEquals("Repaso · día 1 de 2", SessionPlanner.unitDays(user, pop, at(1), at(1, 0))!!.label)
    }

    @Test fun avisaAlAcabarElDiaYElRepaso() {
        val u = pop.units.first { it.isReview }; var user = upTo(pop, u)
        fun end(before: UserProfile, after: UserProfile, d: Int) = DayEnd.check(before, after, pop, at(d, 0), SessionPlanner.unitDays(after, pop, at(d), at(d, 0))) { plan(it, pop, d) }
        fun lastStep(d: Int): Pair<UserProfile, UserProfile> {
            while (true) { val t = SessionPlanner.current(plan(user, pop, d))!!; val next = user.play(t.itemId!!, t.pieceId!!, at(d), at(d, 0))
                if (SessionPlanner.current(plan(next, pop, d)) == null) return (user to next).also { user = next }; assertNull(end(user, next, d)); user = next }
        }
        val a = lastStep(0).let { (x, y) -> end(x, y, 0) }!!
        assertTrue(a.today && a.unit == null); assertEquals("¡Sesión de hoy terminada!", a.title); assertEquals("Repaso del nivel 1", a.nextLabel)
        assertTrue(a.lines.any { "Repaso · día 1 de 2" in it }, a.lines.toString())
        val b = lastStep(1).let { (x, y) -> end(x, y, 1) }!!
        assertEquals("¡Repaso completado!", b.title); assertTrue(b.today); assertTrue("días de repaso" in b.lines[0]); assertTrue(b.nextLabel!!.startsWith("Unidad 2.1"))
    }

    @Test fun losOpcionalesSePreguntanAntesDelRepasoYNoDespues() {
        val u = pop.units.first { it.isReview }; val last = pop.units[pop.units.indexOf(u) - 1]; val user = upTo(pop, u)
        assertTrue(Optionals(user).toOffer(last.step).isNotEmpty())
        assertTrue(Optionals(Reviews.start(user, u.id, at(0), at(0, 0))).toOffer(last.step).isEmpty())
    }

    @Test fun sinNadaTocadoEnElNivelTambienHayQueRepasar() {
        // Con la prueba de nivel se puede caer justo delante del repaso
        val u = pop.units.first { it.isReview }
        var user = UserProfile("u", "Ana", 0, placedUnits = mapOf("pop" to pop.units.indexOf(u)))
        assertEquals(u, ProgressCalculator(user).currentUnit(pop))
        for (d in 0..1) { val l = plan(user, pop, d).filter { it.once }; assertTrue(l.size >= 5, "día $d: ${l.map { it.title }} ${user.reviews} ${SessionPlanner.unitDays(user, pop, at(d), at(d, 0))}"); user = user.playDay(pop, d) }
        assertTrue(Locks(user).passable(u.step))
        // Y si la prueba lo da por hecho, no sale
        val over = UserProfile("u", "Ana", 0, placedUnits = mapOf("pop" to pop.units.indexOf(u) + 1))
        assertTrue(plan(over, pop, 0).none { it.once }); assertNull(Reviews.active(over, pop, at(0, 0)))
    }

    @Test fun enElSimulacroNoCuentaLoSuperadoAntes() {
        val c = UnitCourses.course("esc4")!!; val u = c.units.last(); assertTrue(u.isExam)
        val item = u.step.items.first { it.kind == ItemKind.EXAMEN }; val user = upTo(c, u)
        val known = item.options.first { p -> user.history.any { it.pieceId == p.id } }
        assertFalse(ProgressCalculator(user).itemState(item, u.step).done)
        val played = item.options.take(item.required).fold(user) { x, p -> x.play(item.id, p.id, at(0), at(0, 0)) }
        assertNotNull(known); assertTrue(ProgressCalculator(played).itemState(item, u.step).done)
    }

    @Test fun seGuardaSeJuntaYSeSincroniza() {
        val u = pop.units.first { it.isReview }; val user = upTo(pop, u).playDay(pop, 0)
        val data = AppData(users = listOf(user), currentUserId = "u")
        assertEquals(data, ProgressJson.decode(ProgressJson.encode(data)))
        assertTrue(ProgressJson.decode("""{"users":[{"id":"u","name":"Ana","createdAt":0}]}""").users[0].reviews.isEmpty())
        val mine = user.reviews.single(); val other = mine.copy(at = mine.at - 5000, picks = mine.picks.reversed())
        for ((a, b) in listOf(mine to other, other to mine)) assertEquals(listOf(other), ProgressJson.merge(user.copy(reviews = listOf(a)), user.copy(reviews = listOf(b))).reviews)
        val snap = SyncState(data).snapshot().filterKeys { SyncKind.of(it) == SyncKind.REVIEW }
        assertEquals(1, snap.size)
        val back = SyncState(AppData(users = listOf(user.copy(reviews = emptyList())), currentUserId = "u")).apply(snap)
        assertEquals(user.reviews, back.app.users[0].reviews)
    }
}
