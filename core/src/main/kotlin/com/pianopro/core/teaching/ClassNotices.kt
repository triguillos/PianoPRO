package com.pianopro.core.teaching

/**
 * Avisos de clase que ya están en pantalla y dejan de tener sentido: deberes quitados o hechos, peticiones retiradas o contestadas
 * y relaciones terminadas. Solo decide sobre lo que se sabe seguro: ante la duda, el aviso se queda.
 */
object ClassNotices {
    /** Aviso para el alumno: alguien quiere ser su profesor. */
    const val ASK = "clase-pide:"
    /** Aviso para el profesor: un alumno le ha dado permiso. */
    const val ACCEPTED = "clase-permite:"
    /** Aviso para el alumno: deberes nuevos. */
    const val HOMEWORK = "deberes:"
    /** Aviso para el profesor: un alumno ha aplazado un ejercicio («aplazado:<alumno>:<id>»). */
    const val POSTPONED = "aplazado:"

    /** Un aviso en pantalla: su etiqueta, cuándo salió y de qué cuenta es (null = no se sabe). */
    data class Shown(val tag: String, val at: Long, val account: String?)

    /** Algo leído entero del servidor y cuándo se leyó. */
    data class Read<T>(val at: Long, val value: T)

    /** Unos deberes que existen, aunque esta versión no sepa leer lo que piden. */
    data class Task(val teacher: String, val done: Boolean)

    /**
     * Lo que se sabe de una cuenta; null = no se ha podido leer. Los estados son los del servidor: en [friends] "friends",
     * y en [teachers] (quién me enseña) y [students] (a quién enseño) "asked" o "active", o null si con esa persona no hay nada.
     */
    data class State(
        val friends: Read<Map<String, String>>? = null,
        val teachers: Read<Map<String, String>>? = null,
        val homework: Read<Map<String, Task>>? = null,
        val students: Map<String, Read<String?>> = emptyMap(),
    )

    /** Etiquetas de los avisos de [account] que sobran. */
    fun stale(account: String, shown: List<Shown>, s: State): List<String> = shown.filter { n ->
        n.account == account && when {
            n.tag.startsWith(ASK) -> n.tag.removePrefix(ASK).let { who -> ended(n, s, who) || n.says(s.teachers) { it[who] == null || it[who] == "active" } }
            n.tag.startsWith(ACCEPTED) -> n.tag.removePrefix(ACCEPTED).let { who -> ended(n, s, who) || n.says(s.students[who]) { it == null || it == "asked" } }
            n.tag.startsWith(POSTPONED) -> n.tag.removePrefix(POSTPONED).substringBefore(':').let { who -> ended(n, s, who) || n.says(s.students[who]) { it == null || it == "asked" } }
            n.tag.startsWith(HOMEWORK) -> n.tag.removePrefix(HOMEWORK).let { id ->
                n.says(s.homework) { it[id]?.done != false } || s.homework?.value?.get(id)?.let { ended(n, s, it.teacher) } == true
            }
            else -> false
        }
    }.map { it.tag }

    /** Ya no son amigos, y con la amistad se acaba la clase. */
    private fun ended(n: Shown, s: State, who: String) = n.says(s.friends) { f -> f[who].let { it == null || it == "sent" || it == "received" } }

    /** Lo leído antes de salir el aviso no sirve para juzgarlo: puede que entonces aún no existiera. */
    private inline fun <T> Shown.says(r: Read<T>?, gone: (T) -> Boolean) = r != null && r.at >= at && gone(r.value)
}
