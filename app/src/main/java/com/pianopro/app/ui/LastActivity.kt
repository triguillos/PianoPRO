package com.pianopro.app.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.pianopro.core.curriculum.CurriculumData
import com.pianopro.core.curriculum.MethodsData
import com.pianopro.core.curriculum.UnitCourses

/**
 * Última actividad de cada usuario en los métodos de enseñanza (curso, unidad, ejercicio u obra),
 * para retomarla desde la pantalla principal. Se guarda en las preferencias, por usuario.
 */
object LastActivity {
    /** Orden de los cursos de la Escuela: Iniciación y los 10 de conservatorio. */
    val conservatory = listOf("esc1", "esc2", "esc3", "esc4", "ep1", "ep2", "ep3", "ep4", "ep5", "ep6")
    val schoolPath = listOf("esc") + conservatory

    private var prefs: android.content.SharedPreferences? = null
    /** Cambia cada vez que se guarda algo, para que la interfaz se redibuje. */
    var version by mutableIntStateOf(0)
        private set

    fun init(ctx: Context) {
        if (prefs == null) prefs = ctx.applicationContext.getSharedPreferences("ajustes", Context.MODE_PRIVATE)
    }

    /** Han llegado datos de otro dispositivo (ver CloudSync): lo que se ve se vuelve a leer. */
    fun reload() { version++ }

    private fun key(uid: String) = "ultima_actividad_$uid"

    /** Una actividad guardada: la pantalla y cuándo. */
    data class Entry(val screen: Screen, val time: Long)

    private fun encode(s: Screen): String? = when (s) {
        is Screen.UnitCourseS -> "curso|${s.courseId}"
        is Screen.UnitS -> "unidad|${s.stepId}"
        is Screen.SessionS -> "sesion|${s.courseId}"
        is Screen.MethodDetail -> "metodo|${s.methodId}"
        is Screen.StepS -> "leccion|${s.stepId}"
        is Screen.ItemS -> "elemento|${s.itemId}"
        is Screen.PieceS -> "pieza|${s.pieceId}|${s.itemId}"
        is Screen.PracticeS -> "pieza|${s.pieceId}|${s.itemId}"
        is Screen.EvaluateS -> "pieza|${s.pieceId}|${s.itemId}"
        is Screen.TutorS -> "pieza|${s.pieceId}|${s.itemId}"
        is Screen.SightTutorS -> runCatching { com.pianopro.core.curriculum.CurriculumData.item(s.itemId) }.getOrNull()?.options?.firstOrNull()?.let { "pieza|${it.id}|${s.itemId}" }
        else -> null
    }

    private fun decode(v: String): Screen? {
        val p = v.split('|')
        return when (p.getOrNull(0)) {
            "curso" -> Screen.UnitCourseS(p[1])
            "unidad" -> Screen.UnitS(p[1])
            "sesion" -> Screen.SessionS(p[1])
            "metodo" -> Screen.MethodDetail(p[1])
            "leccion" -> Screen.StepS(p[1])
            "elemento" -> Screen.ItemS(p[1])
            "pieza" -> if (p.size >= 3) Screen.PieceS(p[1], p[2]) else null
            else -> null
        }
    }

    /** Curso o método al que pertenece una pantalla (null si no es de un método de enseñanza). */
    fun owner(s: Screen): String? = when (s) {
        is Screen.UnitCourseS -> s.courseId
        is Screen.SessionS -> s.courseId
        is Screen.UnitS -> UnitCourses.courseOfStep(s.stepId)?.id
        is Screen.MethodDetail -> s.methodId
        is Screen.StepS -> ownerOfStep(s.stepId)
        is Screen.ItemS -> ownerOfItem(s.itemId)
        is Screen.PieceS -> ownerOfItem(s.itemId)
        is Screen.PracticeS -> ownerOfItem(s.itemId)
        is Screen.EvaluateS -> ownerOfItem(s.itemId)
        is Screen.TutorS -> ownerOfItem(s.itemId)
        is Screen.SightTutorS -> ownerOfItem(s.itemId)
        else -> null
    }

    private fun ownerOfStep(stepId: String): String? =
        UnitCourses.courseOfStep(stepId)?.id ?: runCatching { CurriculumData.step(stepId).courseId }.getOrNull()?.takeIf { MethodsData.methodOrNull(it) != null }

    private fun ownerOfItem(itemId: String): String? {
        if (itemId == MainViewModel.FUN_ITEM || itemId == MainViewModel.REC_KEY) return null
        UnitCourses.courseOfItem(itemId)?.let { return it.id }
        return MethodsData.methodOfItem(itemId)?.id
    }

    /** Las pantallas «de entrada» (curso, sesión, método) solo se guardan si cambian de curso: no tapan el ejercicio en el que estabas. */
    private fun isEntry(s: Screen) = s is Screen.UnitCourseS || s is Screen.SessionS || s is Screen.MethodDetail

    /** Unidades cuya clase ha abierto el alumno (para dar por hecha la tarea «Clase» de la sesión de hoy). */
    fun classSeen(uid: String?): Set<String> = uid?.let { prefs?.getStringSet("clase_vista_$it", null) }.orEmpty()

    fun record(uid: String?, s: Screen) {
        val p = prefs ?: return
        if (uid == null) return
        if (s is Screen.UnitS && s.stepId !in classSeen(uid)) p.edit().putStringSet("clase_vista_$uid", classSeen(uid) + s.stepId).apply()
        val enc = encode(s) ?: return
        val owner = owner(s) ?: return
        if (isEntry(s)) {
            val prev = get(uid)
            if (prev != null && owner(prev.screen) == owner) return
        }
        p.edit().putString(key(uid), "${System.currentTimeMillis()}#$enc").apply()
        version++
    }

    fun get(uid: String?): Entry? {
        if (uid == null) return null
        val v = prefs?.getString(key(uid), null) ?: return null
        val time = v.substringBefore('#').toLongOrNull() ?: 0L
        val s = decode(v.substringAfter('#')) ?: return null
        return if (owner(s) != null) Entry(s, time) else null
    }

    /** Ejercicio que el alumno ha tenido abierto hoy la última vez, para seguir la sesión por él (null si lo último es de otro día o no es un ejercicio). */
    fun itemToday(uid: String?): String? = get(uid)?.takeIf { it.time >= startOfToday() }?.screen?.let {
        when (it) { is Screen.PieceS -> it.itemId; is Screen.ItemS -> it.itemId; else -> null }
    }

    /** Nombre corto de un curso o método («1.º de Enseñanzas Básicas», «Piano moderno»…). */
    fun ownerTitle(id: String): String =
        UnitCourses.course(id)?.let { shortTitle(it.title) }
            ?: MethodsData.methodOrNull(id)?.title
            ?: id

    fun shortTitle(title: String) = if (title.startsWith("Escuela PianoPRO · ")) title.substringAfter(" · ") else title

    /** Texto de la tarjeta «Seguir» de un método corto: dónde (curso) y qué (unidad, ejercicio u obra). */
    fun describe(s: Screen, pieceTitle: (String) -> String?): Pair<String, String> {
        val where = owner(s)?.let { ownerTitle(it) } ?: ""
        val what = when (s) {
            is Screen.UnitCourseS -> "Presentación del curso"
            is Screen.SessionS -> "Sesión de hoy"
            is Screen.MethodDetail -> "Lecciones del método"
            is Screen.UnitS -> unitLabel(s.stepId)
            is Screen.StepS -> runCatching { CurriculumData.step(s.stepId).let { "Lección ${it.number}: ${it.title}" } }.getOrDefault("")
            is Screen.ItemS -> itemLabel(s.itemId)
            is Screen.PieceS -> listOfNotNull(stepLabelOfItem(s.itemId), pieceTitle(s.pieceId)).joinToString(" · ")
            else -> ""
        }
        return where to what
    }

    private fun unitLabel(stepId: String): String {
        val u = UnitCourses.unit(stepId) ?: return ""
        val n = u.step.number
        return "Unidad ${n / 10}.${n % 10} · ${u.step.title}"
    }

    private fun stepLabelOfItem(itemId: String): String? {
        val step = runCatching { CurriculumData.allSteps.first { s -> s.items.any { it.id == itemId } } }.getOrNull() ?: return null
        return if (UnitCourses.courseOfStep(step.id) != null) unitLabel(step.id) else "${step.title}"
    }

    private fun itemLabel(itemId: String): String {
        val item = runCatching { CurriculumData.item(itemId) }.getOrNull() ?: return ""
        return listOfNotNull(stepLabelOfItem(itemId), item.title).joinToString(" · ")
    }

    /** Pila de pantallas para volver a esa actividad con un «Atrás» que tenga sentido. */
    fun path(s: Screen): List<Screen> {
        val owner = owner(s) ?: return listOf(Screen.Home, s)
        val out = mutableListOf<Screen>(Screen.Home, Screen.Methods)
        val unit = UnitCourses.course(owner)
        val method = MethodsData.methodOrNull(owner)
        when {
            unit != null -> {
                if (owner in conservatory) out += Screen.Conservatory
                out += Screen.UnitCourseS(owner)
                val stepId = when (s) {
                    is Screen.UnitS -> null
                    is Screen.ItemS -> stepOfItem(s.itemId)
                    is Screen.PieceS -> stepOfItem(s.itemId)
                    else -> null
                }
                if (stepId != null) out += Screen.UnitS(stepId)
            }
            method != null -> {
                out += Screen.MethodDetail(owner)
                val stepId = when (s) { is Screen.ItemS -> stepOfItem(s.itemId); is Screen.PieceS -> stepOfItem(s.itemId); else -> null }
                if (stepId != null) out += Screen.StepS(stepId)
            }
            else -> {}
        }
        if (out.last() != s) out += s
        return out.distinct()
    }

    private fun stepOfItem(itemId: String): String? =
        runCatching { CurriculumData.allSteps.first { st -> st.items.any { it.id == itemId } }.id }.getOrNull()

    /** «hoy, 13:40», «ayer, 20:15» o «12 dic». */
    fun whenLabel(time: Long): String {
        if (time <= 0) return ""
        val cal = java.util.Calendar.getInstance()
        val today = cal.apply { set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0); set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0) }.timeInMillis
        val hm = java.text.SimpleDateFormat("HH:mm", java.util.Locale("es", "ES")).format(java.util.Date(time))
        return when {
            time >= today -> "hoy, $hm"
            time >= today - 86_400_000L -> "ayer, $hm"
            else -> java.text.SimpleDateFormat("d MMM", java.util.Locale("es", "ES")).format(java.util.Date(time))
        }
    }
}
