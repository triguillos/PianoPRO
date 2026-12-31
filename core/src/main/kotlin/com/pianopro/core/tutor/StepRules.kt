package com.pianopro.core.tutor


/** Cómo se ha tocado una vuelta de un ejercicio. [speed] = proporción de la velocidad del ejercicio. */
data class RoundPlayed(val percent: Int, val speed: Double, val onBeat: Boolean, val allHands: Boolean, val peeked: Boolean = false)

/**
 * Cuándo se da por hecho un ejercicio del tutor y cuándo por superado un paso.
 *
 * Cada ejercicio lleva su marca: [ROUNDS] vueltas limpias seguidas. El paso se supera al completar sus ejercicios finales
 * ([Drill.goal]), se hayan hecho o no los de preparación. En los pasos que alternan ([TutorStep.rotate]) se cambia de
 * pasaje en cada vuelta y se pide lo mismo: [ROUNDS] rondas enteras limpias (A B C, A B C, A B C) sin fallar entre medias.
 */
object StepRules {
    const val ROUNDS = 3
    const val CLEAN = 90
    /** Margen entre la primera y la última nota de un acorde: en el piano y, más ancho, en las teclas de la pantalla. */
    const val TOGETHER_MS = 300.0
    const val TOGETHER_SCREEN_MS = 900.0

    fun roundsFor(step: TutorStep) = if (step.rotate) step.playable.size * ROUNDS else ROUNDS

    /** Clave con la que se guarda un ejercicio, junto a las de los pasos. */
    fun key(step: TutorStep, d: Drill) = step.id + "#" + d.label

    /** Por qué una vuelta limpia no cuenta (y qué hacer), o null si cuenta. */
    fun notCounted(step: TutorStep, d: Drill, r: RoundPlayed): String? = when {
        !r.allHands -> "Para que cuente, toca las dos manos."
        d.timing && !r.onBeat -> "Para que cuente, tócalo con «Al ritmo»."
        d.goal && r.onBeat && r.speed < 0.99 -> "Para que cuente, ponlo al 100 %."
        step.memory && r.peeked -> "Para que cuente, tócalo sin mirar la partitura."
        else -> null
    }

    /** El paso está superado con estos ejercicios hechos. */
    fun complete(step: TutorStep, done: Set<String>): Boolean =
        step.drills.any { it.goal } && step.drills.filter { it.goal }.all { key(step, it) in done }

    /** Lo que se guarda al completar [d]: su marca y, si con eso basta, la del paso. */
    fun marks(step: TutorStep, d: Drill, done: Set<String>): Set<String> {
        val own = if (step.rotate) step.playable.map { key(step, it) }.toSet() else setOf(key(step, d))
        return if (complete(step, done + own)) own + step.id else own
    }

    /** Lo siguiente que toca en el paso: el primer ejercicio sin hacer que venga después de [from] (o cualquiera que falte). */
    fun next(step: TutorStep, from: Int, done: Set<String>): Int? {
        val left = step.drills.indices.filter { !step.drills[it].listenOnly && it != from && key(step, step.drills[it]) !in done }
        return left.firstOrNull { it > from } ?: left.firstOrNull()
    }
    /** El pasaje que sigue al alternar. */
    fun rotation(step: TutorStep, from: Int): Int {
        val p = step.drills.indices.filter { !step.drills[it].listenOnly }
        return p.firstOrNull { it > from } ?: p.first()
    }

    /** La condición que aplica la app, para enseñarla tal cual. */
    fun condition(step: TutorStep): String {
        if (step.listenOnly) return "Este paso es solo para escuchar: se marca solo al oírlo hasta el final."
        val how = if (step.drills.any { it.goal && it.timing }) ", con «Al ritmo»" else ""
        if (step.rotate) return "Para superarlo: $ROUNDS rondas limpias seguidas de los ${step.playable.size} pasajes$how. La app cambia sola de pasaje."
        val goals = step.drills.filter { it.goal }.map { "«${it.label}»" }
        val names = if (goals.size < 2) goals.joinToString("") else goals.dropLast(1).joinToString(", ") + " y " + goals.last()
        return "Para superarlo: $ROUNDS vueltas limpias seguidas (al menos el $CLEAN %) de $names$how."
    }

    /** Qué hacer tras una vuelta con fallos. [twoHands] = se están tocando las dos manos. */
    fun advice(onBeat: Boolean, speed: Double, twoHands: Boolean): String = when {
        !onBeat -> if (twoHands) "Sin prisa: mira dónde cae cada mano antes de tocar." else "Sin prisa: la app te espera. Mira el dedo antes de tocar."
        speed > 0.55 -> "Baja la velocidad y ve más tranquilo."
        twoHands -> "Tócala con cada mano por separado antes de seguir."
        else -> "Tócala antes con «Ahora tú», que te espera."
    }

    /**
     * Dónde seguir la lección: por el último paso abierto o, si ya no está, por el primero sin superar. Hasta la 0.46 «De memoria»
     * era el último paso: quien se quedó en él sigue por lo que le falte o, si no le falta nada, por el final.
     */
    fun resume(lesson: Lesson, last: String?, done: Set<String>): String {
        val s = lesson.steps
        if (lesson.extras.any { it.id == last }) return (pending(lesson, done).firstOrNull() ?: s.last()).id
        return (s.firstOrNull { it.id == last } ?: (if (last == null) null else s.firstOrNull { !it.listenOnly && it.id !in done }) ?: s.first()).id
    }
    fun counted(lesson: Lesson) = lesson.steps.filter { !it.listenOnly }
    /** Lo que falta, para la cabecera. No cuenta los pasos solo de escuchar: por eso no se dice «4 de 8» junto a «paso 11 de 11». */
    fun remaining(lesson: Lesson, done: Set<String>): String = when (val n = pending(lesson, done).size) {
        0 -> "todo superado"; 1 -> "te queda 1 por superar"; else -> "te quedan $n por superar"
    }
    fun pending(lesson: Lesson, done: Set<String>) = counted(lesson).filter { it.id !in done }

    // ---- «Donde tropiezas»: el paso de un compás deja de estar superado si se vuelve a tropezar en él
    private fun barOf(id: String) = id.removePrefix("fallo-").takeIf { it != id }?.substringBefore('#')?.toIntOrNull()
    /**
     * [errors] = tropiezos de ahora por compás; [before] = los que había al superarlo. Devuelve lo que sigue hecho y los
     * tropiezos que hay que recordar. Si el compás ya no da problemas, su marca se olvida: si vuelve, vuelve sin superar.
     */
    fun recheck(done: Set<String>, errors: Map<Int, Int>, before: Map<Int, Int>): Pair<Set<String>, Map<Int, Int>> {
        val bars = done.mapNotNull { barOf(it) }.toSet()
        val keep = bars.filter { b -> val now = errors[b]; now != null && now <= (before[b] ?: now) }.toSet()
        return done.filter { val b = barOf(it); b == null || b in keep }.toSet() to keep.associateWith { minOf(errors.getValue(it), before[it] ?: Int.MAX_VALUE) }
    }
}
