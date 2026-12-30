package com.pianopro.core

import com.pianopro.core.arrange.ArrangePreset
import com.pianopro.core.arrange.Arrangement
import com.pianopro.core.arrange.LeftLevel
import com.pianopro.core.arrange.RightLevel
import com.pianopro.core.compose.Skill
import com.pianopro.core.curriculum.PieceSource
import com.pianopro.core.practice.BarMenu
import com.pianopro.core.practice.BarPick
import com.pianopro.core.progress.EvalRecord
import com.pianopro.core.progress.PracticeEntry
import com.pianopro.core.progress.ProgressJson
import com.pianopro.core.progress.Studies
import com.pianopro.core.progress.StudyNote
import com.pianopro.core.progress.UserProfile
import com.pianopro.core.sync.SyncState
import com.pianopro.core.progress.AppData
import com.pianopro.core.teaching.HomeworkTask
import com.pianopro.core.teaching.StudentReport
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Estudios a medida que duran, obras enteras y arreglos como deberes, y compases elegidos arrastrando (0.44.0). */
class StudiesTest {
    private val day = 86_400_000L
    private val id = "medida~SALTOS~1~20800"
    private fun user(vararg n: StudyNote) = UserProfile("u", "Ana", 0, studies = n.toList())
    private fun rec(piece: String, at: Long, ok: Boolean) = EvalRecord("fun", piece, "Estudio", at, if (ok) 8.0 else 5.0, ok, 80.0, 80.0, "Ambas manos")
    private val no = { _: String -> false }

    @Test fun `abierto sin empezar dura ese día y al siguiente toca otro`() {
        val u = Studies.note(user(), id, 10 * day + 5)
        assertEquals(id, Studies.current(u, 10 * day, no))
        assertNull(Studies.current(u, 11 * day, no))
        assertEquals(listOf(id), Studies.list(u).map { it.id })
    }

    @Test fun `empezado sigue hasta superarlo y superado se queda ese día`() {
        val u = user(StudyNote(id, 10 * day + 5))
        assertEquals(id, Studies.current(u, 15 * day, { it == id }))
        val tried = u.copy(history = listOf(rec(id, 10 * day + 9, false)))
        assertEquals(id, Studies.current(tried, 15 * day, no))
        val passed = tried.copy(history = tried.history + rec(id, 15 * day + 3, true))
        assertEquals(id, Studies.current(passed, 15 * day, no))
        assertNull(Studies.current(passed, 16 * day, no))
        // Repetirlo otro día no lo devuelve a la sesión
        assertNull(Studies.current(passed.copy(history = passed.history + rec(id, 17 * day, false)), 17 * day, no))
        assertTrue(Studies.list(passed).single().passed)
    }

    @Test fun `cambiado sale de la sesión y sigue en la lista y quitado sale de las dos`() {
        val u = Studies.note(user(StudyNote(id, 5)), id, 9) { it.copy(dropped = true) }
        assertNull(Studies.current(u, 0) { true }); assertFalse(Studies.usable(u, id)); assertEquals(1, Studies.list(u).size)
        val gone = Studies.note(u, id, 9) { it.copy(deleted = true) }
        assertEquals(5, gone.studies.single().at); assertTrue(Studies.list(gone).isEmpty())
    }

    @Test fun `los de antes de apuntarlos salen en la lista pero no en la sesión`() {
        val u = user().copy(practice = listOf(PracticeEntry(id, 7, 60), PracticeEntry("otra", 8, 60)))
        assertEquals(listOf(id), Studies.list(u).map { it.id })
        assertNull(Studies.current(u, 0) { true })
        assertTrue(Studies.list(Studies.note(u, id, 9) { it.copy(deleted = true) }).isEmpty())
    }

    @Test fun `uno nuevo nunca repite y se puede escribir`() {
        val skills = listOf("SALTOS", "ACORDES")
        assertNull(Studies.fresh(user(), emptyList(), 1, 20800))
        val a = Studies.fresh(user(), skills, 1, 20800)!!
        assertEquals(id, a)
        val b = Studies.fresh(user(StudyNote(a, 1, dropped = true)), skills, 1, 20800)!!
        assertNotEquals(a, b); assertTrue(b.startsWith("medida~ACORDES~"))
        val (_, s, d, n) = b.split('~')
        assertEquals(8, PieceSource.AMedida(Skill.valueOf(s).name, d.toInt(), n.toLong()).build().score.totalMeasures())
        assertNotEquals(a, Studies.fresh(user(StudyNote(a, 1)), listOf("SALTOS"), 1, 20800))
    }

    @Test fun `lo cambiado en un dispositivo vale en los dos y no se pierde al juntar`() {
        val a = user(StudyNote(id, 5, dropped = true)); val b = user(StudyNote(id, 3, deleted = true), StudyNote("medida~RITMO~1~1", 9))
        assertEquals(listOf(StudyNote(id, 3, true, true), StudyNote("medida~RITMO~1~1", 9)), ProgressJson.merge(a, b).studies)
        val s = SyncState(AppData(users = listOf(b)))
        val back = SyncState(AppData(users = listOf(UserProfile("u", "Ana", 0)))).apply(s.snapshot())
        assertEquals(b.studies.sortedBy { it.at }, back.app.users.single().studies)
    }

    @Test fun `un arreglo se escribe y se lee igual`() {
        for (r in RightLevel.entries) for (l in LeftLevel.entries) for (e in listOf(false, true)) for (h in listOf(false, true))
            Arrangement(r, l, e, h).let { assertEquals(it, Arrangement.parse(it.code)) }
        assertEquals("MEDIUM,BASS_FIFTH,0", ArrangePreset.MEDIUM.arrangement.code)
        assertNull(Arrangement.parse("MEDIUM")); assertNull(Arrangement.parse("NUEVO,BASS,0"))
        assertEquals("medio", ArrangePreset.MEDIUM.arrangement.describe)
        assertEquals("con tonalidad fácil", Arrangement(easyKey = true).describe)
    }

    @Test fun `los deberes valen solo con la versión que se mandó`() {
        val medium = ArrangePreset.MEDIUM.arrangement
        val t = HomeworkTask.decode(HomeworkTask("Obra", pieceId = "p", arrangement = medium.code).encode())!!
        assertTrue(t.isFor(medium)); assertFalse(t.isFor(Arrangement())); assertFalse(t.isFor(medium.copy(easyKey = true)))
        // Los de antes son la obra original
        val old = HomeworkTask.decode("""{"title":"Obra","pieceId":"p","check":true}""")!!
        assertTrue(old.isFor(Arrangement())); assertTrue(old.isFor(Arrangement(onlyHard = true))); assertFalse(old.isFor(medium))
        val unknown = HomeworkTask("Obra", arrangement = "NUEVO,BASS,0")
        assertNull(unknown.version); assertFalse(unknown.isFor(Arrangement()))
        assertFalse(StudentReport("Ana", 0).knowsArrangements); assertFalse(StudentReport("Ana", 0, app = 200).knowsArrangements); assertTrue(StudentReport("Ana", 0, app = 201).knowsArrangements)
    }

    @Test fun `arrastrar elige lo de en medio en los dos sentidos`() {
        assertEquals(3..7, BarPick.dragged(3, 7, 20).bars); assertEquals(3..7, BarPick.dragged(7, 3, 20).bars)
        assertEquals(5..5, BarPick.dragged(5, 5, 20).bars); assertEquals(18..20, BarPick.dragged(18, 25, 20).bars)
        assertEquals(1..20, BarPick.dragged(5, 6, 20).all().bars)
    }

    @Test fun `la pantalla solo avanza con el dedo cerca del borde`() {
        fun f(y: Float) = BarMenu.edgeStep(y, 100f, 900f, 100f, 20f)
        assertEquals(0f, f(500f)); assertEquals(0f, f(201f)); assertEquals(0f, f(799f))
        assertEquals(10f, f(850f)); assertEquals(20f, f(1200f)); assertEquals(-10f, f(150f)); assertEquals(-20f, f(0f))
        assertEquals(0f, BarMenu.edgeStep(50f, 100f, 100f, 100f, 20f))
    }
}
