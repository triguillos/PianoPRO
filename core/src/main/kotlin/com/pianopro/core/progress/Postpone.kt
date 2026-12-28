package com.pianopro.core.progress

import com.pianopro.core.curriculum.CurriculumData
import com.pianopro.core.curriculum.Item
import com.pianopro.core.curriculum.LessonNav
import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.ZoneId

/** Por qué se aplaza un ejercicio. [key] es el texto fijo con el que se guarda y le llega al profesor. */
enum class PostponeReason(val key: String, val label: String) {
    EXPLICACION("explicacion", "No me lo han explicado"),
    NO_SALE("no-sale", "No me sale"),
    FALLA("falla", "Algo falla");

    companion object { fun of(key: String): PostponeReason? = entries.firstOrNull { it.key == key } }
}

/**
 * Un ejercicio aplazado: no está superado, pero deja abrir los siguientes. Queda pendiente hasta que se supera; entonces deja de contar
 * solo, sin borrarse (ver [Postponing]). Si se vuelve a aplazar por otro motivo se guarda otro, y manda el último.
 */
@Serializable
data class Postponed(
    val id: String,
    val itemId: String,
    /** Pieza que se estaba tocando; null si el ejercicio es de elegir y se aplazó sin haber elegido. */
    val pieceId: String? = null,
    val title: String,
    val reason: String,
    /** Qué falla, escrito por el alumno (solo en «Algo falla»). */
    val comment: String = "",
    val at: Long,
) {
    /** Lo que no sale no deja pasar de lección; lo que no se ha explicado o falla no es cosa del alumno y no cierra nada. */
    val blocksLesson: Boolean get() = reason == PostponeReason.NO_SALE.key
    val label: String get() = PostponeReason.of(reason)?.label ?: "Aplazado"
}

/** Qué se puede aplazar y cuándo. */
class Postponing(private val user: UserProfile, private val zone: ZoneId = ZoneId.systemDefault()) {
    private val locks = Locks(user)

    /** El último aplazamiento de cada ejercicio que sigue sin superar, del más antiguo al más reciente. */
    val pending: List<Postponed> by lazy {
        user.postponed.groupBy { it.itemId }.values.map { l -> l.maxBy { it.at } }.filter { p ->
            val step = LessonNav.stepOfItem(p.itemId) ?: return@filter false
            locks.state(step).items.first { it.item.id == p.itemId }.let { !it.done }
        }.sortedBy { it.at }
    }

    /** true si en este ejercicio tiene sentido el botón: es obligatorio, está abierto y no está superado. */
    fun applies(itemId: String): Boolean {
        val step = LessonNav.stepOfItem(itemId) ?: return false
        val st = locks.state(step).items.first { it.item.id == itemId }
        return Lessons.counts(st.item) && !st.done && locks.itemLock(st.item, step) == null
    }

    /** Intentos que no han salido desde la última vez que se superó algo del ejercicio (en una obra por escalones, el paso anterior). */
    private fun misses(itemId: String): List<EvalRecord> =
        user.history.filter { it.itemId == itemId }.sortedBy { it.timestamp }.takeLastWhile { !it.superado }

    /** Por qué «No me sale» no se puede aplazar todavía; null si se puede. */
    fun cannotPostponeHard(itemId: String): String? {
        val step = LessonNav.stepOfItem(itemId) ?: return "Este ejercicio no es de ninguna lección."
        val others = locks.state(step).items.filter { it.item.id != itemId && Lessons.counts(it.item) && !it.done && locks.waiting(it) == null }
        if (others.isEmpty()) return "Es lo último que te queda ${if (Lessons.article(step) == "el") "del" else "de la"} ${Lessons.label(step)}, y no se pasa a lo siguiente con un «No me sale» pendiente. Toca sacarlo: con calma y a trozos."
        val hard = pending.filter { it.blocksLesson && it.itemId != itemId }
        if (hard.size >= MAX_HARD) return "Ya tienes $MAX_HARD ejercicios aplazados porque no te salen: ${hard.joinToString(" y ") { "«${it.title}»" }}. Supera uno para poder aplazar otro."
        val tries = misses(itemId)
        val days = tries.map { Instant.ofEpochMilli(it.timestamp).atZone(zone).toLocalDate() }.distinct().size
        if (tries.size >= TRIES && days >= DAYS) return null
        val now = when (tries.size) { 0 -> "Aún no lo has evaluado"; 1 -> "Llevas 1 intento"; else -> "Llevas ${tries.size} intentos" + if (days == 1) ", todos el mismo día" else " en $days días" }
        return "$now. Podrás aplazarlo cuando lo hayas evaluado al menos $TRIES veces, en $DAYS días distintos: muchas cosas salen al día siguiente."
    }

    companion object {
        /** Ejercicios que no salen aplazados a la vez, como mucho. */
        const val MAX_HARD = 2
        const val TRIES = 3
        const val DAYS = 2
        /** Días hasta que un ejercicio aplazado vuelve a la sesión, desde que se aplazó o se intentó por última vez. */
        const val BACK_DAYS = 3

        fun item(itemId: String): Item? = runCatching { CurriculumData.item(itemId) }.getOrNull()

        /** «Unidad 1.3, ejercicio 2». */
        fun where(itemId: String): String {
            val step = LessonNav.stepOfItem(itemId) ?: return ""
            return "${Lessons.label(step).replaceFirstChar { it.uppercase() }}, ejercicio ${step.items.indexOfFirst { it.id == itemId } + 1}"
        }

        /** Cuándo se superó un ejercicio aplazado; null si sigue pendiente (o si ya no existe en el temario). */
        fun resolvedAt(user: UserProfile, p: Postponed): Long? {
            val step = LessonNav.stepOfItem(p.itemId) ?: return p.at
            val item = step.items.first { it.id == p.itemId }
            if (!ProgressCalculator(user).itemState(item, step).done) return null
            val ids = item.options.map { it.id }.toSet()
            return user.history.filter { it.superado && it.timestamp >= p.at && (it.itemId == item.id || it.pieceId in ids) }.maxOfOrNull { it.timestamp } ?: p.at
        }
    }
}
