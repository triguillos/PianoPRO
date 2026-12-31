package com.pianopro.core.tutor

import com.pianopro.core.model.Hand
import com.pianopro.core.model.Score

/**
 * Técnicas de estudio que usa el tutor. No se aplican todas a todo: [SongTutor] mira las notas, encuentra la
 * dificultad y elige las que sirven para ella.
 */
enum class Technique(val title: String, val how: String, val whenToUse: String) {
    ESCUCHAR("Escuchar antes de tocar", "Escucha el pasaje dos veces y tararéalo.", "Siempre, antes de leer nada."),
    MANOS_SEPARADAS("Manos separadas", "Cada mano sola hasta que salga sin pensar.", "Cuando cada mano hace algo distinto."),
    MUY_LENTO("Muy lento", "Tan despacio que no falles nunca, con los dedos definitivos.", "Primera lectura de cualquier pasaje."),
    BLOQUES("Bloques", "Toca juntas las notas que caben en cada posición de la mano.", "Escalas, arpegios y acordes desplegados."),
    PULGAR("Preparar el pulgar", "Ensaya solo las notas de alrededor del paso.", "Cuando la mano cambia de posición pasando el pulgar."),
    LARGO_CORTO("Largo y corto", "Alarga una nota y acorta la siguiente; después, al revés.", "Pasajes rápidos y regulares."),
    GRUPOS("Grupos con parada", "Unas notas a tempo y descanso en la primera del grupo siguiente.", "Pasajes rápidos largos."),
    ACENTOS("Mover el acento", "Acentúa una nota de cada grupo y cámbiala en cada vuelta.", "Notas rápidas que salen desiguales."),
    DESDE_EL_FINAL("Añadir desde el final", "Aprende las últimas notas y ve añadiendo por delante.", "Pasajes que se caen al llegar al final."),
    LENTO_RAPIDO("Alternar lento y rápido", "Una vez a la mitad y la siguiente a tempo.", "Cuando lento sale bien y rápido no."),
    ESCALERA("Escalera de tempo", "Sube poco a poco y baja un escalón si fallas.", "Cuando ya no hay notas falsas."),
    SALTO("Salto aislado", "Solo la nota de antes y la de después, mirando el destino.", "Saltos grandes."),
    CAMBIOS("Cambio de acorde", "Toca un acorde, piensa qué dedos se mueven y ve al siguiente.", "Acordes seguidos."),
    REPARTIR("Repartir entre manos", "La mano que está libre coge las notas que la otra no alcanza.", "Acordes más anchos que tu mano."),
    CAPAS("Por capas", "Primero la melodía con el bajo; después, el relleno.", "Melodía, bajo y acordes a la vez."),
    VOZ_ARRIBA("Sacar la melodía", "Toca sola la nota de arriba y luego añade las demás, más suaves.", "Melodía dentro de acordes."),
    VOCES("Voces separadas", "Toca cada voz sola y luego las dos, sin soltar la que se mantiene.", "Una nota se mantiene mientras otros dedos tocan."),
    RITMO_SOLO("Solo el ritmo", "Toca el ritmo de cada mano en una sola tecla, contando en voz alta.", "Síncopas, polirritmias y manos con ritmos distintos."),
    PEDAL("Pedal con la armonía", "Cambia el pedal justo después de tocar cada bajo nuevo.", "Bajos que la mano no puede sostener."),
    SIN_ADORNOS("Primero sin adornos", "Toca las notas principales y añade los adornos cuando el pulso esté firme.", "Mordentes, apoyaturas y trinos."),
    UNIONES("Uniones", "Ensaya el último compás de una frase con el primero de la siguiente.", "Al encadenar frases."),
    ALTERNAR_PASAJES("Alternar pasajes", "Cambia de pasaje en cada vuelta en vez de repetir siempre el mismo.", "Al repasar varios trozos ya aprendidos."),
    MENTAL("Estudio mental", "Imagina notas y dedos lejos del piano; empieza desde cualquier frase.", "Para tocar de memoria con seguridad."),
}

/**
 * Un ejercicio de una lección. [score] es una partitura propia (empieza en 0 y trae ya sus dedos y su tempo), así que
 * vale igual para escucharlo, verlo en el teclado, dibujarlo y ensayarlo con el piano.
 */
data class Drill(
    val label: String,
    val score: Score,
    /** La app lo toca con el pedal de [Score.pedal]. */
    val pedal: Boolean = false,
    /** Solo para escuchar (comparaciones, la obra entera…): no se ofrece «Ahora tú». */
    val listenOnly: Boolean = false,
    /** Si son compases tal cual de la obra, el primero de ellos (para guardar en qué compás fallas). */
    val originalBar: Int? = null,
    /** De esos compases faltan notas (una sola mano, sin adornos…): tocarlo bien no quiere decir que salga el compás entero. */
    val partial: Boolean = false,
    /** El compás de la obra que es el primero de [score], también en los que son solo para escuchar; null en los ejercicios inventados. */
    val sourceBar: Int? = originalBar,
    /** Ejercicio final del paso: completarlo (o completarlos, si hay varios) supera el paso. Los demás lo preparan. */
    val goal: Boolean = false,
    /** Trata del ritmo o de la velocidad: solo cuenta tocado «Al ritmo». */
    val timing: Boolean = false,
)

/** Un paso: lo que el profesor dice ([say]), cuándo pasar al siguiente ([check]) y sus ejercicios. */
data class TutorStep(
    val id: String,
    val title: String,
    val say: String,
    val check: String,
    val drills: List<Drill>,
    val techniques: List<Technique> = emptyList(),
    val fromBar: Int? = null,
    val toBar: Int? = null,
    val hand: Hand? = null,
    /** Alternar: se cambia de ejercicio en cada vuelta, sin repetir ninguno. */
    val rotate: Boolean = false,
    /** De memoria: la partitura y las notas del teclado van ocultas. */
    val memory: Boolean = false,
) {
    val playable: List<Drill> get() = drills.filter { !it.listenOnly }
    /** Solo se escucha: no hay nada que superar. */
    val listenOnly: Boolean get() = drills.all { it.listenOnly }

    /** Si no dice cuáles son sus ejercicios finales, lo es el último que se toca. */
    internal fun withGoals(): TutorStep {
        if (rotate && playable.size < 2) return copy(rotate = false).withGoals()
        if (rotate) return copy(drills = drills.map { it.copy(goal = !it.listenOnly) })
        if (listenOnly || drills.any { it.goal }) return this
        val last = drills.indexOfLast { !it.listenOnly }
        return copy(drills = drills.mapIndexed { i, d -> if (i == last) d.copy(goal = true) else d })
    }
}

/** Un capítulo: una frase de la obra, o la presentación y el final. */
data class Chapter(val id: String, val title: String, val subtitle: String, val steps: List<TutorStep>)

/** Unos compases que son iguales que otros de antes, los que empiezan en [model]. */
data class Repeated(val bars: IntRange, val model: Int)

data class Lesson(val chapters: List<Chapter>, /** Lección escrita a mano para esta obra. */ val written: Boolean = false,
    /** Frases que se repiten: no se enseñan otra vez. */ val repeats: List<Repeated> = emptyList(),
    /** Opcional, para quien ya conoce la obra (de memoria): no son pasos de la lección ni cuentan como pendientes o aprendidos. */ val extras: List<TutorStep> = emptyList()) {
    val steps: List<TutorStep> get() = chapters.flatMap { it.steps }
    internal fun withGoals() = copy(chapters = chapters.map { c -> c.copy(steps = c.steps.map { it.withGoals() }) }, extras = extras.map { it.withGoals() })
}
