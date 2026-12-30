package com.pianopro.core.progress

import kotlinx.serialization.Serializable

/**
 * Un estudio a medida que el alumno ha abierto desde su sesión. [at] = cuándo lo abrió por primera vez; [dropped] = pidió cambiarlo por
 * otro y ya no sale en la sesión; [deleted] = lo quitó de su lista. El estudio en sí no se guarda: su id lo determina
 * («medida~destreza~dificultad~semilla», ver PieceSource.AMedida).
 */
@Serializable
data class StudyNote(val id: String, val at: Long, val dropped: Boolean = false, val deleted: Boolean = false) {
    /** El mismo estudio apuntado en dos sitios: lo que se cambió o se quitó en uno vale en los dos. */
    fun join(o: StudyNote) = StudyNote(id, minOf(at, o.at), dropped || o.dropped, deleted || o.deleted)
}

/** Un estudio de la lista «Mis estudios a medida». [started] = evaluado alguna vez (lo ensayado lo sabe la app). */
data class StudyLine(val id: String, val at: Long, val passed: Boolean, val started: Boolean, val best: Double?)

/**
 * Los estudios a medida de la sesión. Uno empezado (ensayado o evaluado) sigue en la sesión hasta que se supera o el alumno lo cambia;
 * uno que solo se abrió se sustituye al día siguiente; y todos los abiertos quedan en la lista hasta que el alumno los quite.
 */
object Studies {
    const val PREFIX = "medida~"
    /** Cuánto se separan las semillas de dos estudios del mismo día: así no coinciden con las de otros días. */
    private const val STEP = 1_000_000L

    fun isStudy(pieceId: String) = pieceId.startsWith(PREFIX)

    /** El que toca seguir hoy, o null si toca uno nuevo. [rehearsed] = el alumno lo ha ensayado alguna vez. */
    fun current(user: UserProfile, startOfDay: Long, rehearsed: (String) -> Boolean): String? {
        val n = user.studies.filter { !it.dropped && !it.deleted }.maxByOrNull { it.at } ?: return null
        val tries = user.history.filter { it.pieceId == n.id }
        val passed = tries.filter { it.superado }.minOfOrNull { it.timestamp }
        return when {
            // Superado hoy: se queda, marcado como hecho, hasta que acabe el día
            passed != null -> n.id.takeIf { passed >= startOfDay }
            n.at >= startOfDay || tries.isNotEmpty() || rehearsed(n.id) -> n.id
            else -> null
        }
    }

    /** Un estudio nuevo para el día [today] (epochDay): por turnos, una de las destrezas [skills], y nunca uno que ya se haya visto. */
    fun fresh(user: UserProfile, skills: List<String>, difficulty: Int, today: Long): String? {
        if (skills.isEmpty()) return null
        val seen = user.studies.mapTo(HashSet()) { it.id }
        user.history.mapTo(seen) { it.pieceId }
        return generateSequence(0L) { it + 1 }.map { n -> "$PREFIX${skills[(today + n).mod(skills.size)]}~$difficulty~${today + n * STEP}" }.first { it !in seen }
    }

    /** Si el estudio que se propuso hoy sigue valiendo: el alumno no lo ha cambiado ni quitado. */
    fun usable(user: UserProfile, id: String) = user.studies.none { it.id == id && (it.dropped || it.deleted) }

    /** Los que ha abierto, los últimos primero; también los de antes de que se apuntaran, que constan en lo estudiado. */
    fun list(user: UserProfile): List<StudyLine> {
        val at = HashMap<String, Long>()
        for (p in user.practice) if (isStudy(p.pieceId)) at.merge(p.pieceId, p.start, ::minOf)
        for (r in user.history) if (isStudy(r.pieceId)) at.merge(r.pieceId, r.timestamp, ::minOf)
        for (n in user.studies) at.merge(n.id, n.at, ::minOf)
        val gone = user.studies.filter { it.deleted }.map { it.id }.toSet()
        return at.filterKeys { it !in gone }.map { (id, t) ->
            val tries = user.history.filter { it.pieceId == id }
            StudyLine(id, t, tries.any { it.superado }, tries.isNotEmpty(), tries.maxOfOrNull { it.nota })
        }.sortedByDescending { it.at }
    }

    /** Apunta un cambio en un estudio; si no estaba apuntado, lo apunta. */
    fun note(user: UserProfile, id: String, now: Long, f: (StudyNote) -> StudyNote = { it }): UserProfile {
        val old = user.studies.firstOrNull { it.id == id }
        val new = f(old ?: StudyNote(id, list(user).firstOrNull { it.id == id }?.at ?: now))
        return if (new == old) user else user.copy(studies = user.studies.filter { it.id != id } + new)
    }
}
