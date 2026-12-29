package com.pianopro.core

import com.pianopro.core.model.Hand
import com.pianopro.core.model.HandSelection
import com.pianopro.core.model.Score
import com.pianopro.core.model.ScoreNote
import com.pianopro.core.model.TempoChange
import com.pianopro.core.practice.GuidedCoach
import com.pianopro.core.practice.GuidedStage
import com.pianopro.core.practice.Improvement
import com.pianopro.core.practice.Known
import com.pianopro.core.practice.Phrase
import com.pianopro.core.practice.RehearsalTempo
import com.pianopro.core.practice.TimedResult
import com.pianopro.core.practice.Tramo
import com.pianopro.core.practice.Tramos
import com.pianopro.core.tutor.LessonKnown
import com.pianopro.core.tutor.SongTutor
import com.pianopro.core.tutor.StepRules
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** La obra por tramos: aprender, dejar reposar, comprobar en frío, y el Tutor y el ensayo guiado con el mismo progreso. */
class TramosTest {
    private val phrases = (0 until 8).map { Phrase(it * 4 + 1, it * 4 + 4) }
    private var day = 100L
    private val clean = emptyMap<Int, Int>()
    private fun tramos() = Tramos(listOf(Tramo(1, 8), Tramo(9, 16), Tramo(17, 24), Tramo(25, 32)))
    private fun coach(t: Tramos = tramos(), known: (Int) -> Known = { Known.NADA }) =
        GuidedCoach(phrases, 32, hasLeft = true, hasRight = true, explore = true, alternate = true, tramos = t, knownOf = known, today = { day })

    /** Toca sin fallos hasta que se cumpla [until]. */
    private fun GuidedCoach.play(until: GuidedCoach.() -> Boolean) {
        var n = 0
        while (!until()) { assertTrue(n++ < 400, "no avanza: ${save()} $stage"); if (ready) advanceNow() else onRound(100, clean) }
    }

    @Test fun `un tramo se aprende con dos series y otra cosa entre medias, y se recomienda descansar`() {
        val c = coach(); c.play { stage == GuidedStage.SETTLE }
        assertEquals(1, c.phraseIndex); assertEquals(1..8, c.task.fromBar..c.task.toBar); assertNull(c.rest)
        repeat(3) { assertEquals(GuidedStage.SETTLE, c.stage); c.onRound(95, clean) }
        assertEquals(GuidedStage.OTHER, c.stage); assertEquals(HandSelection.LEFT, c.task.hand)
        c.onRound(40, clean)                                     // da igual cómo salga
        assertEquals(GuidedStage.SETTLE, c.stage); assertNull(c.tramos!!.list[0].learned)
        repeat(3) { c.onRound(95, clean) }
        assertEquals(GuidedCoach.Rest.APRENDIDO, c.rest)
        assertEquals(Tramo.State.APRENDIDO, c.tramos!!.list[0].state)
        assertEquals(2, c.phraseIndex); assertEquals(GuidedStage.RIGHT, c.stage)
        assertTrue(c.enoughToday()); c.keepGoing(); assertNull(c.rest)   // se puede seguir
        c.onRound(100, clean); assertFalse(c.enoughToday())
    }

    @Test fun `una vuelta con las notas bien y el pulso a trompicones no cuenta`() {
        val c = coach(); c.play { stage == GuidedStage.SETTLE }
        c.onRound(95, clean); c.onRound(95, clean); c.onRound(96, clean, steady = false)
        assertEquals(0, c.streak); assertEquals(GuidedStage.SETTLE, c.stage)
    }

    @Test fun `fallar siempre en el mismo compas no vale aunque se llegue al 90`() {
        val c = coach(); c.play { stage == GuidedStage.SETTLE }
        c.onRound(95, mapOf(3 to 1)); c.onRound(95, mapOf(6 to 1)); assertEquals(2, c.streak)      // sueltos: cuentan
        c.onRound(95, mapOf(3 to 1))                                                               // otra vez el 3
        assertEquals(GuidedStage.FIX_BAR, c.stage); assertEquals(3, c.task.fromBar)
        while (c.stage == GuidedStage.FIX_BAR) c.onRound(100, clean); assertEquals(GuidedStage.SETTLE, c.stage); assertEquals(0, c.streak)
        repeat(2) { assertNull(c.rest); while (c.stage == GuidedStage.SETTLE) c.onRound(95, mapOf(3 to 1)); if (c.rest == null) while (c.stage == GuidedStage.FIX_BAR) c.onRound(100, clean) }
        assertEquals(GuidedCoach.Rest.SIN_MEJORAR, c.rest)
        val hand = coach(); hand.restore("0;RIGHT;0.4"); repeat(6) { hand.onRound(92, mapOf(2 to 1)) }; assertFalse(hand.ready)
    }

    /** Lo suelto sale y en el tramo se cae siempre el compás 3. */
    private fun GuidedCoach.failing3(until: GuidedCoach.() -> Boolean) {
        var n = 0
        while (!until()) { assertTrue(n++ < 200, "no avanza: ${save()} $stage"); if (stage == GuidedStage.FIX_BAR || stage == GuidedStage.OTHER) onRound(100, clean) else onRound(88, mapOf(3 to 3)) }
    }

    @Test fun `un compas que se resiste dos dias no impide avanzar`() {
        val c = coach(); c.play { stage == GuidedStage.SETTLE }
        c.failing3 { rest != null }
        assertEquals(GuidedCoach.Rest.SIN_MEJORAR, c.rest); assertEquals(3, c.stuckBar); assertTrue(c.tramos!!.pending.isEmpty())
        c.keepGoing(); day++; c.play { stage == GuidedStage.SETTLE }
        c.failing3 { tramos!!.pending.isNotEmpty() }
        assertNull(c.rest); assertEquals(GuidedStage.SETTLE, c.stage)
        assertEquals(c.tramos!!.hard, Tramos.load(c.tramos!!.save(), phrases)!!.hard)
        c.failing3 { rest != null }                                // con el 3 pendiente, el tramo se termina
        assertEquals(GuidedCoach.Rest.APRENDIDO, c.rest); c.keepGoing()
        // Al día siguiente: la prueba en frío no se pierde por él, y se toca suelto
        day++; assertTrue(c.startDay(0)); c.onRound(88, mapOf(3 to 3))
        assertEquals(Tramo.State.SE_MANTIENE, c.tramos!!.list[0].state)
        assertEquals(GuidedStage.FIX_BAR, c.stage); assertEquals(3, c.task.fromBar)
        repeat(GuidedCoach.DAILY_ROUNDS) { assertEquals(GuidedStage.FIX_BAR, c.stage); c.onRound(50, mapOf(3 to 3)) }
        assertEquals(GuidedStage.RIGHT, c.stage); assertEquals(2, c.phraseIndex); assertFalse(c.startPending())
        // No queda asentado hasta que el compás salga
        day += 3; c.startDay(0); c.onRound(88, mapOf(3 to 3)); assertEquals(Tramo.State.SE_MANTIENE, c.tramos!!.list[0].state)
        repeat(3) { c.onRound(95, clean) }; assertTrue(c.tramos!!.pending.isEmpty()); assertEquals(GuidedStage.RIGHT, c.stage)
        day += 3; c.startDay(0); c.onRound(95, clean); assertEquals(Tramo.State.ASENTADO, c.tramos!!.list[0].state)
    }

    @Test fun `un pasaje que no mejora dos dias deja pasar a lo siguiente`() {
        val c = coach(); c.play { stage == GuidedStage.SETTLE }
        // Fallos repartidos, cada vez en un compás
        fun stuck() { var n = 0; while (c.rest == null) { assertTrue(n++ < 60); c.onRound(80, mapOf(n % 8 + 1 to 1)) } }
        stuck(); assertFalse(c.canMove); c.keepGoing(); stuck(); assertFalse(c.canMove); c.keepGoing()
        day++; stuck(); assertTrue(c.canMove); c.moveOn()
        assertEquals(2, c.phraseIndex); assertEquals(GuidedStage.RIGHT, c.stage); assertNull(c.rest); assertEquals(Tramo.State.APRENDIDO, c.tramos!!.list[0].state)
    }

    @Test fun `en frio no vale volver a fallar donde ya se tropezaba`() {
        val t = tramos(); val c = GuidedCoach(phrases, 32, true, true, tramos = t, today = { day }, trouble = { setOf(6) })
        c.restore("2;RIGHT;0.4"); t.learn(0, day); day++
        c.startDay(0); c.onRound(96, mapOf(6 to 1)); assertEquals(0, t.list[0].holds); assertEquals(5, c.task.fromBar)
        t.learn(0, day); day++; val d = GuidedCoach(phrases, 32, true, true, tramos = t, today = { day }, trouble = { setOf(6) }); d.restore("2;RIGHT;0.4")
        d.startDay(0); d.onRound(96, mapOf(2 to 1)); assertEquals(1, t.list[0].holds)
    }

    @Test fun `solo queda asentado si sale en frio dos dias distintos`() {
        val c = coach(); c.play { rest != null }; c.keepGoing()
        assertFalse(c.startDay(0))                               // hoy no hay nada que comprobar
        day++; assertTrue(c.startDay(0)); assertEquals(1..8, c.task.fromBar..c.task.toBar); assertEquals(GuidedStage.REVIEW, c.stage)
        c.onRound(95, clean)
        assertEquals(Tramo.State.SE_MANTIENE, c.tramos!!.list[0].state); assertEquals(GuidedStage.RIGHT, c.stage)
        day++; assertFalse(c.startDay(0))
        day += 2; assertTrue(c.startDay(0)); c.onRound(95, clean)
        assertEquals(Tramo.State.ASENTADO, c.tramos!!.list[0].state)
        day += 30; assertFalse(c.startDay(0))
    }

    @Test fun `si no sale en frio se repara y la cuenta vuelve a empezar`() {
        val c = coach(); c.play { rest != null }; c.keepGoing()
        day++; c.startDay(0); c.onRound(95, clean); day += 3; c.startDay(0)
        c.onRound(80, mapOf(6 to 4))
        assertEquals(5..8, c.task.fromBar..c.task.toBar); assertNull(c.rest)
        c.onRound(95, clean)
        assertEquals(GuidedCoach.Rest.APRENDIDO, c.rest); assertEquals(Tramo.State.REPARADO, c.tramos!!.list[0].state)
        assertEquals(GuidedStage.RIGHT, c.stage); assertEquals(2, c.phraseIndex)
        c.keepGoing(); day++; assertTrue(c.startDay(0))
        c.onRound(97, clean, steady = false)                     // en frío también cuenta el pulso
        assertEquals(0, c.tramos!!.list[0].holds); assertEquals(1..4, c.task.fromBar..c.task.toBar)
    }

    @Test fun `el ensayo sigue donde lo dejo el Tutor`() {
        val hands = coach(known = { if (it == 0) Known.MANOS else Known.NADA }); hands.follow()
        assertEquals(GuidedStage.BOTH_WAIT, hands.stage); assertEquals(0, hands.phraseIndex)
        val one = coach(known = { if (it == 0) Known.JUNTAS else Known.NADA }); one.follow()
        assertEquals(GuidedStage.BOTH_TEMPO, one.stage); assertEquals(HandSelection.BOTH, one.task.hand)
        val all = coach(known = { if (it < 4) Known.JUNTAS else Known.NADA }); all.follow()
        assertEquals(GuidedStage.SETTLE, all.stage); assertEquals(1..8, all.task.fromBar..all.task.toBar)
        all.play { rest != null }; all.keepGoing()
        assertEquals(GuidedStage.SETTLE, all.stage); assertEquals(9..16, all.task.fromBar..all.task.toBar)
        val none = coach(); none.follow(); assertEquals(GuidedStage.READ, none.stage)
        val saved = coach(known = { if (it < 2) Known.JUNTAS else Known.NADA }); saved.restore("0;LEFT;0.4"); saved.follow()
        assertEquals(GuidedStage.SETTLE, saved.stage)
        val ahead = coach(known = { Known.MANOS }); ahead.restore("1;CHAIN;0.5"); ahead.follow(); assertEquals(GuidedStage.CHAIN, ahead.stage)
    }

    @Test fun `lo aprendido en el Tutor se afianza directamente, sin repaso antes`() {
        val c = coach(known = { if (it < 2) Known.JUNTAS else Known.NADA }); c.follow()
        assertEquals(GuidedStage.SETTLE, c.stage)
        assertFalse(c.startDay(0)); assertEquals(GuidedStage.SETTLE, c.stage); assertEquals(1..8, c.task.fromBar..c.task.toBar)
        // Sin el Tutor, al día siguiente sí se repasa lo que se llevaba del tramo
        val d = coach(); d.play { stage == GuidedStage.SETTLE }; day++
        assertTrue(d.startDay(0)); assertEquals(GuidedStage.REVIEW, d.stage)
    }

    @Test fun `cada tres tramos se unen y al final la obra entera`() {
        val many = (0 until 6).map { Phrase(it * 8 + 1, it * 8 + 8) }
        val c = GuidedCoach(many, 48, true, true, tramos = Tramos(many.map { Tramo(it.fromBar, it.toBar) }), today = { day })
        c.play { rest?.also { keepGoing() }; stage == GuidedStage.SECTION }
        assertEquals(1..24, c.task.fromBar..c.task.toBar); assertEquals(3, c.phraseIndex)
        var last = 0f
        c.play { rest?.also { keepGoing() }; assertTrue(progress >= last - 1e-6, "$last -> $progress ${save()}"); last = progress; stage == GuidedStage.DONE }
        assertTrue(c.tramos!!.list.all { it.learned != null })
    }

    @Test fun `al dejar de mejorar cambia algo y despues recomienda parar`() {
        val c = coach(); c.restore("0;BOTH_TEMPO;0.6")
        c.onRound(75, clean); repeat(4) { c.onRound(72, clean) }
        assertNull(c.rest); assertEquals(0.5, c.speed, 1e-9)
        repeat(4) { c.onRound(72, clean) }
        assertEquals(GuidedCoach.Rest.SIN_MEJORAR, c.rest)
        c.keepGoing(); c.onRound(72, clean); assertNull(c.rest)
        val i = Improvement()                                    // subir poco a poco sin llegar al 90 % es mejorar
        for (p in 40..85 step 5) assertEquals(Improvement.Advice.SEGUIR, i.lap(p, 0.5, false))
        val f = Improvement(); f.lap(95, 0.6, true)
        assertEquals(listOf(Improvement.Advice.SEGUIR, Improvement.Advice.SEGUIR, Improvement.Advice.SEGUIR, Improvement.Advice.DESCANSAR), listOf(88, 80, 70, 55).map { f.lap(it, 0.6, false) })
    }

    @Test fun `un compas que no sale con las dos manos se ensaya con cada una`() {
        val c = coach(); c.restore("0;BOTH_TEMPO;0.5")
        repeat(2) { c.onRound(75, mapOf(3 to 3)) }
        assertEquals(GuidedStage.FIX_BAR, c.stage); assertEquals(HandSelection.BOTH, c.task.hand)
        repeat(3) { c.onRound(60, mapOf(3 to 3)) }; assertEquals(HandSelection.RIGHT, c.task.hand)
        repeat(2) { c.onRound(95, clean) }; assertEquals(HandSelection.LEFT, c.task.hand)
        repeat(2) { c.onRound(95, clean) }; assertEquals(HandSelection.BOTH, c.task.hand); assertEquals(GuidedStage.FIX_BAR, c.stage)
        repeat(3) { c.onRound(95, clean) }; assertEquals(GuidedStage.BOTH_TEMPO, c.stage)
    }

    @Test fun `se guarda y se recupera, tambien lo de antes de los tramos`() {
        val c = coach(); c.play { stage == GuidedStage.OTHER }; c.onRound(90, clean)
        val d = coach(); d.restore(c.save()); assertEquals(c.save(), d.save()); repeat(3) { d.onRound(95, clean) }
        assertEquals(GuidedCoach.Rest.APRENDIDO, d.rest)
        val t = d.tramos!!; assertEquals(t.list, Tramos.load(t.save(), phrases)!!.list)
        assertNull(Tramos.load(t.save(), phrases.dropLast(1))); assertNull(Tramos.load("x", phrases)); assertNull(Tramos.load(null, phrases))
        val old = coach(); old.restore("6;RIGHT;0.4"); old.adopt()
        assertEquals(listOf(Tramo.State.ASENTADO, Tramo.State.SE_MANTIENE, Tramo.State.SE_MANTIENE, Tramo.State.NUEVO), old.tramos!!.list.map { it.state })
        assertEquals(listOf(1, 2), old.due()); assertFalse(old.enoughToday())
        val whole = coach(); whole.restore("7;WHOLE;0.6"); whole.adopt(); assertTrue(whole.due().isEmpty())
        val short = GuidedCoach(phrases, 32, true, true); short.restore("1;SETTLE;0.5"); assertEquals(GuidedStage.BOTH_TEMPO, short.stage)
    }

    @Test fun `con cualquier alumno se llega al final y se puede dejar en cualquier momento`() {
        for (seed in 0 until 300) {
            val rnd = kotlin.random.Random(seed); day = 100
            val hardBar = 1 + rnd.nextInt(32); val skill = 80 + rnd.nextInt(16); val tutor = List(8) { Known.entries[rnd.nextInt(3)] }
            var t = tramos(); var c = coach(t) { tutor[it] }; c.follow()
            var n = 0; var days = 0
            while (c.stage != GuidedStage.DONE) {
                assertTrue(n++ < 6000, "alumno $seed no avanza: dia $days ${c.save()} ${c.stage} ${t.save()}")
                val k = c.task; assertTrue(k.fromBar in 1..k.toBar && k.toBar <= 32, "$k"); assertTrue(c.speed in 0.19..1.0 && c.progress in 0f..1f); c.instruction()
                if (c.rest != null || rnd.nextInt(60) == 0) {
                    // Lo deja y vuelve al día siguiente, con lo que se guardó
                    if (c.canMove) c.moveOn() else c.keepGoing()
                    val saved = c.save(); t = Tramos.load(t.save(), phrases)!!; c = coach(t) { tutor[it] }; c.restore(saved); c.follow(); day++; days++; c.startDay(0)
                } else if (c.ready) c.advanceNow()
                else {
                    // Mejora con los días, y el compás difícil casi siempre falla cuando va con otros
                    val ok = minOf(100, skill + days / 2 + rnd.nextInt(-8, 9))
                    val errors = HashMap<Int, Int>()
                    if (ok < 100) errors[k.fromBar + rnd.nextInt(k.toBar - k.fromBar + 1)] = 1
                    if (hardBar in k.fromBar..k.toBar && rnd.nextInt(4) > 0) errors[hardBar] = 2
                    c.onRound(ok, errors, steady = rnd.nextInt(10) > 0)
                }
            }
        }
    }

    private fun piece(bars: Int, perBeat: Int, bpm: Double): Score {
        val scale = listOf(60, 62, 64, 65, 67, 69, 71, 72)
        return Score("Prueba", (0 until bars).flatMap { b -> (0 until 4 * perBeat).map { ScoreNote(scale[(it * (b % 5 + 1) + b * 3) % 8] + b % 7, b * 4 + it / perBeat.toDouble(), 1.0 / perBeat, 80, Hand.RIGHT) } +
            ScoreNote(43 + b % 9, b * 4.0, 4.0, 70, Hand.LEFT) }.sortedBy { it.startBeat }, listOf(TempoChange(0.0, bpm)), 4, 4)
    }

    @Test fun `los tramos son mas cortos si la obra es dificil y no cortan frases`() {
        fun sizes(perBeat: Int, bpm: Double) = piece(32, perBeat, bpm).let { s -> Tramos.split(phrases, s, RehearsalTempo(s)).list }
        val hard = sizes(4, 140.0); val easy = sizes(1, 60.0)
        assertEquals(4, hard.first().bars.count()); assertEquals(16, easy.first().bars.count())
        for (l in listOf(hard, easy)) { assertEquals(1, l.first().from); assertEquals(32, l.last().to); assertTrue(l.zipWithNext().all { (a, b) -> b.from == a.to + 1 }) }
    }

    @Test fun `las repeticiones no alargan un tramo mas de 16 compases`() {
        val one = piece(4, 2, 90.0)      // la misma frase ocho veces
        val s = Score("Rondo", (0 until 8).flatMap { k -> one.notes.map { it.copy(startBeat = it.startBeat + k * 16) } }, listOf(TempoChange(0.0, 90.0)), 4, 4)
        val l = Tramos.split(phrases, s, RehearsalTempo(s)).list
        assertTrue(l.all { it.bars.count() <= Tramos.MAX_BARS }, "$l"); assertEquals(1, l.first().from); assertEquals(32, l.last().to)
        assertTrue(l.zipWithNext().all { (a, b) -> b.from == a.to + 1 })
    }

    /** A A' B B' | lo mismo otra vez | dos frases nuevas, una repetida y otra nueva. */
    private fun rondo(): Score {
        val a = piece(16, 2, 90.0).notes; val c = piece(48, 2, 90.0).notes.filter { it.startBeat >= 128 && it.startBeat < 192 }.map { it.copy(startBeat = it.startBeat - 128, pitch = it.pitch + 5) }
        fun at(n: List<ScoreNote>, bar: Int) = n.map { it.copy(startBeat = it.startBeat + (bar - 1) * 4) }
        val third = c.filter { it.startBeat < 32 } + a.filter { it.startBeat < 16 }.map { it.copy(startBeat = it.startBeat + 32) } + c.filter { it.startBeat >= 48 }
        return Score("Rondo", (a + at(a, 17) + at(third, 33)).sortedBy { it.startBeat }, listOf(TempoChange(0.0, 90.0)), 4, 4)
    }
    private val long = (0 until 12).map { Phrase(it * 4 + 1, it * 4 + 4) }
    private fun rondoCoach(save: String = "1-16::0:0:0,17-32::0:0:0,33-48::0:0:0") = Tramos.load(save, long)!!.link(long, rondo()).let { t ->
        GuidedCoach(long, 48, hasLeft = true, hasRight = true, explore = true, alternate = true, tramos = t, today = { day }) }

    @Test fun `un tramo repetido se toca una vez y no gasta el dia`() {
        val c = rondoCoach(); val t = c.tramos!!
        assertEquals(listOf(false, true, false), t.list.indices.map { t.isCopy(it) })
        c.play { t.list[0].learned != null }
        // Lo repetido viene antes de recomendar el descanso, y sin pasar por cada mano
        assertNull(c.rest); assertEquals(GuidedStage.SETTLE, c.stage); assertEquals(17..32, c.task.fromBar..c.task.toBar); assertFalse(c.enoughToday())
        c.onRound(60, mapOf(18 to 5)); assertNull(t.list[1].learned)     // si no sale, se repite
        c.onRound(96, clean)
        assertEquals(Tramo.State.APRENDIDO, t.list[1].state); assertEquals(GuidedCoach.Rest.APRENDIDO, c.rest)
        assertEquals(1..16, t.today(day)!!.bars); assertEquals(8, c.phraseIndex); assertEquals(GuidedStage.RIGHT, c.stage)
        // Al día siguiente solo se comprueba el original, y el repetido va igual
        day++; c.keepGoing(); assertEquals(listOf(0), c.due()); assertTrue(c.startChecks())
        c.onRound(96, clean); assertEquals(Tramo.State.SE_MANTIENE, t.list[1].state); assertTrue(c.due().isEmpty())
        day += 3; assertTrue(c.startChecks()); c.onRound(50, mapOf(2 to 6))
        assertEquals(t.list[0].state, t.list[1].state); assertEquals(Tramo.State.REPARADO, t.list[1].state)
    }

    @Test fun `una frase repetida dentro de un tramo nuevo no empieza de cero`() {
        val c = rondoCoach("1-16:90:2:95:0,17-32:90:2:95:0,33-48::0:0:0"); c.restore("9;BOTH_TEMPO;0.6")
        val seen = LinkedHashMap<Int, MutableSet<GuidedStage>>()
        var n = 0
        while (c.tramos!!.list[2].learned == null) { assertTrue(n++ < 400); if (c.stage != GuidedStage.REVIEW) seen.getOrPut(c.phraseIndex) { HashSet() } += c.stage; if (c.ready) c.advanceNow() else c.onRound(100, clean) }
        assertTrue(seen.getValue(10).none { it == GuidedStage.RIGHT || it == GuidedStage.LEFT || it == GuidedStage.BOTH_WAIT }, "$seen")
        assertTrue(GuidedStage.RIGHT in seen.getValue(11)); assertFalse(c.tramos!!.isCopy(2))
    }

    @Test fun `en sesiones largas caben mas tramos al dia`() {
        assertEquals(listOf(1, 1, 1, 2, 3, 4), listOf(null, 20, 45, 60, 90, 120).map { Tramos.perDay(it) })
        val c = coach(tramos().also { it.perDay = 2 }); val t = c.tramos!!
        c.play { t.list[0].learned != null }
        assertNull(c.rest); assertFalse(c.enoughToday()); assertEquals(4 to 3, t.left(day)); assertEquals(3 to 3, t.left(day + 1))
        c.play { t.list[1].learned != null }
        assertEquals(GuidedCoach.Rest.APRENDIDO, c.rest); assertTrue(c.enoughToday())
    }

    @Test fun `superar la obra entera comprueba los tramos que tocaban y solo esos`() {
        val t = Tramos.parse("1-8:90:1:97:0,9-16:99:0:99:0,17-24:100:0:100:0,25-32::0:0:0")!!
        t.passedWhole(100)
        assertEquals(listOf(Tramo.State.ASENTADO, Tramo.State.SE_MANTIENE, Tramo.State.APRENDIDO, Tramo.State.NUEVO), t.list.map { it.state })
        assertNull(Tramos.parse(null)); assertNull(Tramos.parse("x"))
    }

    @Test fun `un tramo demasiado largo de la 0_38_0 se parte sin perder lo aprendido`() {
        val t = Tramos.load("1-8:90:2:95:0,9-32:99:0:99:0|11:2:99,-2:1:99", phrases)!!
        assertEquals(listOf(1..8, 9..24, 25..32), t.list.map { it.bars })
        assertEquals(listOf(Tramo.State.ASENTADO, Tramo.State.APRENDIDO, Tramo.State.APRENDIDO), t.list.map { it.state })
        assertEquals(setOf(11), t.pending); assertEquals(setOf(11, -2, -3), t.hard.keys)
        assertEquals(t.save(), Tramos.load(t.save(), phrases)!!.save())
        // A medio aprender: lo que ya se ha dejado atrás no se queda como nuevo, se comprueba en frío
        val c = coach(Tramos.load("1-8:90:2:95:0,9-32::0:0:0", phrases)!!); c.restore("6;RIGHT;0.6")
        assertEquals(Tramo.State.APRENDIDO, c.tramos!!.list[1].state); assertEquals(Tramo.State.NUEVO, c.tramos!!.list[2].state)
        assertEquals(listOf(1), c.due()); assertFalse(c.enoughToday())
    }

    @Test fun `en todo el repertorio los tramos caben en 16 compases`() {
        val dir = listOf("../app/src/main/assets", "app/src/main/assets").map { java.io.File(it) }.first { it.exists() }
        val files = dir.walk().filter { it.extension.lowercase() in setOf("mid", "midi") }.toList()
        var n = 0
        for (f in files) {
            val s = com.pianopro.core.midi.MidiFileReader.read(f.readBytes(), f.name)
            val ph = com.pianopro.core.practice.PhraseFinder.find(s); if (ph.isEmpty()) continue
            val l = Tramos.split(ph, s, RehearsalTempo(s)).list
            for (t in l) assertTrue(t.bars.count() <= Tramos.MAX_BARS || ph.any { it.fromBar == t.from && it.toBar == t.to }, "${f.name}: ${t.bars}")
            assertEquals(ph.first().fromBar, l.first().from); assertEquals(ph.last().toBar, l.last().to)
            assertTrue(l.zipWithNext().all { (a, b) -> b.from == a.to + 1 }, f.name)
            println("TRAMOS ${f.name} ${l.map { it.bars }}"); n++
        }
        assertTrue(n > 100, "$n")
    }

    @Test fun `lo superado en el Tutor se conoce en el ensayo, y al reves`() {
        val s = piece(16, 2, 90.0); val l = SongTutor.lesson(s); val ph = com.pianopro.core.practice.PhraseFinder.find(s)
        assertTrue(LessonKnown.of(l, emptySet(), ph).all { it == Known.NADA })
        val first = l.chapters.first { it.id == "f0" }
        assertEquals(Known.MANOS, LessonKnown.of(l, setOf("f0-manos"), ph)[0])
        assertEquals(Known.JUNTAS, LessonKnown.of(l, setOf("f0-juntar"), ph)[0])
        val at = first.steps.first { it.id == "f0-juntar" }
        assertEquals(Known.NADA, LessonKnown.of(l, setOf(StepRules.key(at, at.drills.first { !it.goal })), ph)[0])
        val m = LessonKnown.marks(l, ph[0].fromBar..ph[0].toBar)
        assertTrue("f0-juntar" in m && "f0-manos" in m); assertTrue(m.none { it.startsWith("f1") || it.startsWith("fin") || it.startsWith("ini") })
        assertEquals(Known.JUNTAS, LessonKnown.of(l, m, ph)[0])
    }

    @Test fun `ir siempre un poco tarde no es ir a trompicones`() {
        fun r(ms: (Int) -> Double) = TimedResult(12, 12, 0, emptyMap(), (0 until 12).map { it / 4 + 1 to ms(it) })
        val late = r { 90.0 }; assertTrue(late.steady(600.0)); assertNotNull(late.rhythmAdvice(600.0))
        assertFalse(r { if (it % 2 == 0) 90.0 else -90.0 }.steady(600.0)); assertTrue(r { 10.0 }.steady(600.0))
    }
}
