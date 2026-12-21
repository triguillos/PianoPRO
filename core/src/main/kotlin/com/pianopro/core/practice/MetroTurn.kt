package com.pianopro.core.practice

/**
 * Turno del metrónomo: en toda la app solo suena uno a la vez. Cada metrónomo pregunta antes de cada golpe si le toca.
 * Si el ejercicio trae el suyo (la cuenta de la banda al evaluar o el ensayo «Al ritmo»), manda ese; si no, el metrónomo
 * común de una sesión con un amigo; y si no hay ninguno, el de la tarjeta Metrónomo. Al soltar el turno vuelve el siguiente.
 */
class MetroTurn {
    /** De menos a más prioridad. */
    enum class Owner { FREE, SHARED, EXERCISE }

    private val holders = java.util.EnumSet.noneOf(Owner::class.java)

    @Synchronized fun take(o: Owner) { holders.add(o) }
    @Synchronized fun release(o: Owner) { holders.remove(o) }
    /** ¿Le toca sonar a [o]? (no hay otro con más prioridad en marcha) */
    @Synchronized fun mayClick(o: Owner): Boolean = holders.none { it > o }

    companion object {
        /** El turno de la app. */
        val app = MetroTurn()
    }
}
