package com.pianopro.core

import com.pianopro.core.away.AwayCard
import com.pianopro.core.away.AwayDay
import com.pianopro.core.away.AwayState
import com.pianopro.core.concert.ConcertRecord
import com.pianopro.core.concert.PieceGrade
import com.pianopro.core.concert.Recital
import com.pianopro.core.fingering.HandProfile
import com.pianopro.core.progress.AppData
import com.pianopro.core.progress.EvalRecord
import com.pianopro.core.progress.FunPiece
import com.pianopro.core.progress.LevelRef
import com.pianopro.core.progress.Postponed
import com.pianopro.core.progress.PracticeTime
import com.pianopro.core.progress.RecitalTake
import com.pianopro.core.progress.UserProfile
import com.pianopro.core.sync.Sync
import com.pianopro.core.sync.SyncDoc
import com.pianopro.core.sync.SyncKind
import com.pianopro.core.sync.SyncState
import com.pianopro.core.teaching.HomeworkAttempt
import com.pianopro.core.teaching.HomeworkLog
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Un solo progreso en varios dispositivos (0.40.0). */
class SyncTest {
    private val day = 86_400_000L

    /** Un dispositivo de mentira: lo que guarda la app, lo que sabe de los demás y su reloj. */
    private inner class Device(val id: String, var state: SyncState, val skew: Long = 0) {
        var doc = SyncDoc()
        var pending = emptySet<String>()
        fun stamp(at: Long) { doc = Sync.stamp(doc, state.snapshot(), state.app.users.map { it.id }.toSet(), at + skew, id, pending) { state.lastUse(it) } }
        fun read(o: SyncDoc) {
            // Ida y vuelta por el texto que se sube
            val m = Sync.merge(doc, SyncDoc.decode(o.encode()), state.app.users.map { it.id }.toSet())
            state = state.apply(Sync.changes(m, state.snapshot())); doc = m
        }
        val user get() = state.app.users.first()
        fun edit(f: (UserProfile) -> UserProfile) { state = state.copy(app = state.app.copy(users = state.app.users.map { if (it.id == user.id) f(it) else it })) }
        fun pref(file: String, k: String, v: Any?) { state = state.copy(prefs = state.prefs + (file to state.prefs[file].orEmpty().let { if (v == null) it - k else it + (k to v) })) }
        fun get(file: String, k: String) = state.prefs[file]?.get(k)
        fun pass(piece: String, at: Long, nota: Double = 9.0) = edit { it.copy(history = it.history + rec(piece, at, nota)) }
        fun practice(piece: String, at: Long, sec: Int) = edit { it.copy(practice = PracticeTime.add(it.practice, piece, at, sec, at / day * day, id)) }
    }
    private fun rec(piece: String, at: Long, nota: Double = 9.0) = EvalRecord("i-$piece", piece, "Obra «$piece»", at, nota, nota >= 7, 80.0, 80.0, "Ambas manos", grabacion = "$at.json.gz", fallos = listOf(1.5, 2.0))
    private fun state(vararg u: UserProfile) = SyncState(AppData(users = u.toList(), currentUserId = u.firstOrNull()?.id))
    private fun user(id: String = "u", name: String = "Ana") = UserProfile(id, name, 5)
    private fun sync(at: Long, vararg d: Device) { repeat(2) { for (x in d) { x.stamp(at + it); for (y in d) if (y !== x) x.read(y.doc) } } }

    private fun full(): SyncState {
        val r = rec("a", 10 * day)
        val u = user().copy(manualLevel = LevelRef("esc", 2), hands = HandProfile(), history = listOf(r), choices = mapOf("it" to listOf("x", "y")),
            funPieces = listOf(FunPiece("s1", "Canción \"rara\"", "s1.mid", "mid", null, 7, "C|G7", null, "abc")), placedUnits = mapOf("esc" to 3), resting = mapOf("it" to 20800L),
            practice = PracticeTime.add(emptyList(), "a", 10 * day, 600, 10 * day, "A"), starredTakes = setOf(r.grabacion!!),
            recitalTakes = listOf(RecitalTake("a", "A", 11, "11.json.gz", 8.0, "Navidad")), postponed = listOf(Postponed("p1", "it", null, "T", "no-sale", "", 12)),
            studies = listOf(com.pianopro.core.progress.StudyNote("medida~SALTOS~1~20800", 13, dropped = true)),
            reviews = listOf(com.pianopro.core.progress.ReviewDay("esc-p19", 1, 14, listOf(com.pianopro.core.progress.ReviewPick("it", "x")))))
        return state(u).copy(takeFiles = setOf(r.grabacion!!, "11.json.gz"),
            homework = mapOf("cuenta" to listOf(HomeworkLog("h1").plus(HomeworkAttempt(5, 80, 80, 0, 10, 7.0, true)))),
            prefs = mapOf(
                "tutor" to mapOf("u|a#X,Y,0|hechos" to setOf("p1", "p2#e"), "u|a#X,Y,0|fallos" to "3:2", "u|a#X,Y,0|paso" to "p2", "u|a#X,Y,0|sabe" to "MANOS,NADA", "u|a#X,Y,0|pasados" to setOf("1-8"),
                    "u|a#X,Y,0|tramos" to "1-8:20800:1:20801:0,9-16::0:0:0|3:1:20800", "u|a#X,Y,0|quedan" to "1;0;20801", "voz" to true),
                "ajustes" to mapOf("ultima_actividad_u" to "${10 * day}#unidad|esc-p11", "clase_vista_u" to setOf("esc-p11"), "playlists_u" to """[{"rest":5,"songs":["s1"],"name":"Mía","id":"l1"}]""",
                    "diversion_ultima_u" to "s1|9", "diversion_fijadas_u" to "s1", "volumen" to 0.5f,
                    "recitales_u" to Recital.encode(listOf(Recital("r1", "Navidad", listOf("a"), listOf(ConcertRecord(3, 8.0, listOf(PieceGrade("A", 8.0)))))))),
                "sin_piano" to mapOf("estado_u" to AwayState(mapOf("nota:t:C4" to AwayCard(1, 2, 3, 4)), mapOf(20800L to AwayDay(5, 1, 1)), 8730.5).encode(), "nombres_teclas" to true),
                "a_medida" to mapOf("u" to "{}"),
                "ensayo_guiado" to mapOf("a" to "2;WHOLE;0.8", "a.tempo" to 80f, "a.dia" to "20800;1", "a.calculo2" to true, "a.velocidad" to "5;0;0", "a.ajuste2" to true, "a.ensayada.u" to true, "inicio" to 40, "a.ajustes" to "true|RIGHT"),
                "juegos" to mapOf("zinno_u" to "1=3;2=1", "retro" to true),
                "arreglos" to mapOf("a" to "X,Y,0"), "dedos_corregidos" to mapOf("RIGHT:ff" to "60@0=1;62@48=2"), "profesor_tropiezos" to mapOf("a" to "3:2.5,4:1.0"),
                "clase" to mapOf("usuario_cuenta" to "u", "tomas_cuenta" to true, "leido_z" to 4L)))
    }

    @Test fun `todo lo que se comparte llega igual a un dispositivo nuevo y lo de cada aparato no se toca`() {
        val a = Device("A", full())
        val b = Device("B", state(UserProfile("u", "?", 0)).copy(prefs = mapOf("ajustes" to mapOf("volumen" to 0.9f), "ensayo_guiado" to mapOf("inicio" to 55))))
        sync(100 * day, a, b)
        assertEquals(a.state.snapshot(), b.state.snapshot())
        assertEquals(full().app.users, b.state.app.users)
        assertEquals(full().app.users, a.state.app.users)
        assertEquals(0.9f, b.get("ajustes", "volumen")); assertEquals(55, b.get("ensayo_guiado", "inicio"))
        assertNull(b.get("ensayo_guiado", "a.ajustes")); assertNull(b.get("clase", "leido_z")); assertNull(b.get("tutor", "voz"))
        for (f in listOf("dedos_corregidos", "profesor_tropiezos", "arreglos", "a_medida")) assertEquals(full().prefs[f], b.state.prefs[f])
        assertEquals("u", b.get("clase", "usuario_cuenta"))
        // Cada tipo de dato está en el ejemplo, salvo la prueba de nivel
        assertEquals(SyncKind.entries.toSet() - SyncKind.PLACEMENT, a.doc.entries.keys.mapNotNull { SyncKind.of(it) }.toSet())
    }

    @Test fun `sin cambios no se vuelve a subir nada`() {
        val a = Device("A", full()); val b = Device("B", state(user()))
        sync(100 * day, a, b)
        val before = a.doc.encode()
        assertEquals(before, b.doc.encode())
        repeat(3) { sync((101 + it) * day, a, b) }
        assertEquals(before, a.doc.encode()); assertEquals(before, b.doc.encode())
    }

    /** El caso de Javier: el móvil empezó con la copia de la tablet y se quedó atrás. */
    @Test fun `el movil que partio de una copia vieja no pisa a la tablet`() {
        val old = full()
        val tablet = Device("A", old); val phone = Device("B", old)
        tablet.pass("b", 20 * day); tablet.practice("b", 20 * day, 900)
        tablet.pref("tutor", "u|a#X,Y,0|tramos", "1-8:20800:2:20804:0,9-16:20804:0:20804:0")
        tablet.pref("ensayo_guiado", "a", "9;DONE;1.0"); tablet.pref("dedos_corregidos", "RIGHT:ff", "60@0=3;62@48=2")
        // El móvil es el primero que se activa
        phone.stamp(30 * day); tablet.stamp(31 * day)
        tablet.read(phone.doc); phone.read(tablet.doc)
        for (d in listOf(tablet, phone)) {
            assertEquals(2, d.user.history.size)
            assertEquals("9;DONE;1.0", d.get("ensayo_guiado", "a"))
            assertEquals("60@0=3;62@48=2", d.get("dedos_corregidos", "RIGHT:ff"))
            assertTrue((d.get("tutor", "u|a#X,Y,0|tramos") as String).startsWith("1-8:20800:2:20804:0,9-16:20804:0:20804:0"))
        }
    }

    @Test fun `los dos sin internet el mismo dia no pierden evaluaciones ni tiempo`() {
        val a = Device("A", state(user())); val b = Device("B", state(user()))
        a.practice("x", 10 * day, 100); sync(10 * day + 1, a, b)
        b.practice("x", 10 * day + 500, 60); a.practice("x", 10 * day + 900, 200)
        a.pass("x", 10 * day + 1000, 5.0); b.pass("x", 10 * day + 1001, 8.0)
        a.stamp(10 * day + 2000); b.stamp(10 * day + 2000)
        sync(11 * day, a, b)
        for (d in listOf(a, b)) {
            assertEquals(360, d.user.practice.sumOf { it.seconds })
            assertEquals(listOf(5.0, 8.0), d.user.history.map { it.nota })
            assertEquals(setOf("x"), d.user.passedPieceIds())
        }
    }

    @Test fun `de cada tramo vale lo ultimo aunque se toquen tramos distintos a la vez`() {
        val a = Device("A", state(user())); val b = Device("B", state(user()))
        val k = "u|x|tramos"
        a.pref("tutor", k, "1-8:100:0:100:0,9-16::0:0:0,17-24::0:0:0"); sync(100 * day, a, b)
        a.pref("tutor", k, "1-8:100:1:101:0,9-16::0:0:0,17-24::0:0:0"); b.pref("tutor", k, "1-8:100:0:100:0,9-16:102:0:102:0,17-24::0:0:0")
        a.stamp(101 * day); b.stamp(102 * day); sync(103 * day, a, b)
        for (d in listOf(a, b)) assertEquals("1-8:100:1:101:0,9-16:102:0:102:0,17-24::0:0:0", d.get("tutor", k))
        // Olvidar la obra en uno la olvida en el otro
        b.pref("tutor", k, "1-8::0:0:0,9-16::0:0:0,17-24::0:0:0"); sync(104 * day, a, b)
        assertEquals("1-8::0:0:0,9-16::0:0:0,17-24::0:0:0", a.get("tutor", k))
        b.pref("tutor", k, null); sync(105 * day, a, b); assertNull(a.get("tutor", k))
    }

    @Test fun `lo borrado en uno se borra en el otro y no vuelve`() {
        val a = Device("A", full()); val b = Device("B", state(user())); val c = Device("C", state(user()))
        sync(100 * day, a, b, c)
        b.edit { it.copy(funPieces = emptyList(), starredTakes = emptySet()) }
        b.pref("ajustes", "playlists_u", "[]"); b.state = b.state.copy(takeFiles = b.state.takeFiles - "11.json.gz")
        b.pref("dedos_corregidos", "RIGHT:ff", "60@0=1")
        b.stamp(101 * day); a.read(b.doc)
        assertTrue(a.user.funPieces.isEmpty()); assertTrue(a.user.starredTakes.isEmpty()); assertEquals("[]", a.get("ajustes", "playlists_u"))
        assertFalse("11.json.gz" in a.state.takeFiles); assertEquals("60@0=1", a.get("dedos_corregidos", "RIGHT:ff"))
        // C seguía sin enterarse y aún lo tiene
        sync(102 * day, c, a, b)
        assertTrue(c.user.funPieces.isEmpty() && a.user.funPieces.isEmpty() && b.user.funPieces.isEmpty())
    }

    @Test fun `una cancion sin bajar no se da por borrada`() {
        val a = Device("A", full()); val b = Device("B", state(user()))
        a.stamp(100 * day); b.stamp(100 * day)
        val m = Sync.merge(b.doc, a.doc, setOf("u"))
        val song = SyncState.key(SyncKind.SONG, "u", "s1")
        b.state = b.state.apply(Sync.changes(m, b.state.snapshot()) - song); b.doc = m; b.pending = setOf(song)
        repeat(3) { b.stamp((101 + it) * day) }
        assertTrue(b.user.funPieces.isEmpty()); assertEquals(m.entries[song], b.doc.entries[song])
        a.read(b.doc); assertEquals(1, a.user.funPieces.size)
        // El fichero está pero no cabe en la nube: tampoco
        a.state = a.state.copy(noFile = setOf("s1")); a.pending = setOf(song); a.stamp(110 * day)
        assertEquals("s1", a.user.funPieces.single().id); assertTrue(a.doc.entries.getValue(song).v != null)
    }

    @Test fun `quitar un usuario de un dispositivo no borra su progreso en el otro`() {
        val a = Device("A", full()); val b = Device("B", state(user(), user("z", "Zoe")))
        sync(100 * day, a, b)
        b.state = b.state.copy(app = AppData(users = listOf(user("z", "Zoe"))))
        b.stamp(101 * day); a.read(b.doc)
        assertEquals(full().app.users, a.state.app.users)
        // Y si se le vuelve a traer, vuelve con todo
        b.state = b.state.copy(app = AppData(users = listOf(user("z", "Zoe"), UserProfile("u", "Ana", 0))))
        sync(102 * day, b, a)
        assertEquals(full().app.users.single(), b.state.app.users.last())
        assertEquals(1, a.state.app.users.size, "Zoe no aparece sola en el otro")
    }

    @Test fun `si a un dispositivo se le vacian los datos los recupera en vez de borrarlos en todos`() {
        val marks = (1..30).map { "p$it" }.toSet()
        val a = Device("A", state(user())); val b = Device("B", state(user()))
        a.pref("tutor", "u|x|hechos", marks); (1..12).forEach { a.pass("p$it", it * day) }; sync(100 * day, a, b)
        b.state = b.state.copy(prefs = emptyMap()); b.edit { it.copy(history = emptyList()) }
        sync(101 * day, b, a)
        for (d in listOf(a, b)) { assertEquals(marks, d.get("tutor", "u|x|hechos")); assertEquals(12, d.user.history.size) }
    }

    @Test fun `un reloj adelantado no gana a un cambio posterior`() {
        val a = Device("A", state(user()), skew = 3 * day); val b = Device("B", state(user()))
        a.pref("ensayo_guiado", "x.tempo", 80f); a.pref("ensayo_guiado", "x", "uno"); sync(100 * day, a, b)
        a.pref("ensayo_guiado", "x", "dos"); sync(101 * day, a, b)
        b.pref("ensayo_guiado", "x", "tres"); sync(101 * day + 60_000, a, b)
        assertEquals("tres", a.get("ensayo_guiado", "x")); assertEquals("tres", b.get("ensayo_guiado", "x"))
    }

    @Test fun `el mismo alumno creado por separado se une al decir que es la misma persona`() {
        val a = Device("A", full()); val other = full()
        val b = Device("B", other.renameUser("u", "v").let { s -> s.copy(app = s.app.copy(users = s.app.users.map { it.copy(history = listOf(rec("b", 40 * day))) })) })
        assertNull(b.get("tutor", "u|a#X,Y,0|paso")); assertEquals("p2", b.get("tutor", "v|a#X,Y,0|paso")); assertEquals("v", b.get("clase", "usuario_cuenta")); assertEquals(true, b.get("ensayo_guiado", "a.ensayada.v"))
        sync(100 * day, a, b); assertEquals(1, a.user.history.size)
        b.state = b.state.renameUser("v", "u"); b.doc = SyncDoc(entries = b.doc.entries.filterKeys { SyncKind.scope(it) != "v" })
        sync(101 * day, a, b)
        assertEquals(2, a.user.history.size); assertEquals(a.state.snapshot(), b.state.snapshot())
        assertEquals("u", b.state.app.currentUserId)
    }

    @Test fun `playlists y recitales cambiados en los dos se juntan`() {
        val a = Device("A", full()); val b = Device("B", state(user())); sync(100 * day, a, b)
        a.pref("ajustes", "playlists_u", """[{"id":"l1","name":"Mía","rest":5,"songs":["s1","s2"]}]"""); b.pref("ajustes", "playlists_u", """[{"id":"l1","name":"Otra","rest":5,"songs":["s1","s3"]},{"id":"l2","name":"B","songs":[]}]""")
        a.stamp(101 * day); b.stamp(102 * day); sync(103 * day, a, b)
        for (d in listOf(a, b)) assertEquals("""[{"id":"l1","name":"Otra","rest":5,"songs":["s1","s3","s2"]},{"id":"l2","name":"B","rest":5,"songs":[]}]""", d.get("ajustes", "playlists_u"))
    }

    /** Muchos días al azar en tres dispositivos, con cortes y relojes distintos: acaban iguales y no se pierde ni una evaluación ni un segundo. */
    @Test fun `tres dispositivos al azar acaban iguales`() = repeat(60) { seed ->
        val r = Random(seed)
        val ds = listOf(Device("A", full(), 0), Device("B", state(user()), 7 * 60_000L), Device("C", full(), -20 * 60_000L))
        var t = 200 * day; var evals = 1; var secs = 600
        repeat(150) {
            t += r.nextLong(1, day / 6)
            val d = ds[r.nextInt(3)]; val p = "p${r.nextInt(4)}"
            when (r.nextInt(12)) {
                0, 1 -> { d.pass(p, t, r.nextInt(3, 10).toDouble()); evals++ }
                2 -> { val s = r.nextInt(5, 900); d.practice(p, t, s); secs += s }
                3 -> d.pref("tutor", "u|$p|hechos", (1..3).filter { r.nextBoolean() }.map { "m$it" }.toSet().ifEmpty { null })
                4 -> d.pref("tutor", "u|$p|tramos", (0..2).joinToString(",") { i -> "${i * 8 + 1}-${i * 8 + 8}:${if (r.nextBoolean()) t / day else ""}:${r.nextInt(3)}:${t / day - r.nextInt(3)}:0" })
                5 -> d.pref("profesor_tropiezos", p, if (r.nextInt(3) == 0) null else "${r.nextInt(1, 4)}:${r.nextInt(1, 4)}.0")
                6 -> d.edit { u -> if (u.funPieces.isNotEmpty() && r.nextBoolean()) u.copy(funPieces = u.funPieces.drop(1)) else u.copy(funPieces = u.funPieces + FunPiece("s$t", "S", "s$t.mid", "mid", null, t)) }
                7 -> d.edit { it.copy(manualLevel = LevelRef("esc", r.nextInt(5)), resting = mapOf(p to t / day)) }
                8 -> d.pref("ajustes", "playlists_u", """[{"id":"l${r.nextInt(3)}","name":"N","rest":5,"songs":["${r.nextInt(5)}"]}]""")
                9 -> d.stamp(t)
                else -> { val o = ds[r.nextInt(3)]; d.stamp(t); if (o !== d) d.read(o.doc) }
            }
        }
        repeat(3) { sync(t + day + it, *ds.toTypedArray()) }
        assertEquals(ds[0].state.snapshot(), ds[1].state.snapshot(), "semilla $seed"); assertEquals(ds[0].state.snapshot(), ds[2].state.snapshot(), "semilla $seed")
        assertEquals(ds[0].doc.encode(), ds[1].doc.encode()); assertEquals(ds[0].doc.encode(), ds[2].doc.encode())
        for (d in ds) { assertEquals(evals, d.user.history.size, "semilla $seed"); assertEquals(secs, d.user.practice.sumOf { it.seconds }, "semilla $seed") }
    }

    @Test fun `un dato estropeado no impide aplicar los demas`() {
        val s = state(user()).apply(mapOf(SyncState.key(SyncKind.HISTORY, "u", "i\tp\t1") to "roto", SyncState.key(SyncKind.CHOICE, "u", "it") to """["x"]""", "nuevo\tu\tx" to "1"))
        assertEquals(mapOf("it" to listOf("x")), s.app.users.single().choices); assertTrue(s.app.users.single().history.isEmpty())
    }

    @Test fun `recuperar una copia vieja no hace retroceder nada`() {
        val old = full()
        val a = Device("A", old); a.pass("b", 50 * day); a.pref("ajustes", "ultima_actividad_u", "${50 * day}#x"); a.pref("dedos_corregidos", "RIGHT:ff", "60@0=3")
        a.pref("tutor", "u|a#X,Y,0|paso", "p9"); a.pref("profesor_tropiezos", "a", null)
        val r = a.state.restore(old)
        assertEquals(setOf("a", "b"), r.app.users.single().history.map { it.pieceId }.toSet())
        assertEquals("p9", r.prefs["tutor"]!!["u|a#X,Y,0|paso"])
        assertTrue("60@0=3" in r.prefs["dedos_corregidos"]!!["RIGHT:ff"].toString())
        assertNull(r.prefs["profesor_tropiezos"]?.get("a"))
        assertEquals("${50 * day}#x", r.prefs["ajustes"]!!["ultima_actividad_u"])
    }

    @Test fun `recuperar devuelve lo que falta y los usuarios que no estan`() {
        val lost = full().let { s -> s.copy(app = s.app.copy(users = s.app.users.map { it.copy(funPieces = emptyList(), history = emptyList()) })) }
        val r = lost.restore(full())
        assertEquals(1, r.app.users.single().history.size); assertEquals(1, r.app.users.single().funPieces.size)
        val other = state(user("z", "Zoe")).copy(prefs = mapOf("ajustes" to mapOf("volumen" to 0.9f))).restore(full())
        assertEquals(setOf("u", "z"), other.app.users.map { it.id }.toSet()); assertEquals("z", other.app.currentUserId)
        assertEquals(full().app.users.single(), other.app.users.first { it.id == "u" })
        assertEquals(0.9f, other.prefs["ajustes"]!!["volumen"])
    }
}
