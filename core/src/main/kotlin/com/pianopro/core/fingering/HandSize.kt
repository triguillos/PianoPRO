package com.pianopro.core.fingering

import kotlinx.serialization.Serializable

/**
 * Lo que abarca una mano, en semitonos (una octava = 12, una novena = 14, una décima = 16).
 * Los valores por defecto son los de una mano media: con ellos nada cambia respecto a no haber medido.
 */
@Serializable
data class HandSize(
    /** Máxima apertura cómoda entre pulgar y meñique. */
    val comfort15: Int = 12,
    /** Máxima apertura posible entre pulgar y meñique. */
    val max15: Int = 15,
    /** Máxima apertura cómoda entre pulgar e índice (null = sin medir). */
    val comfort12: Int? = null,
)

/** Las dos manos de un alumno (pantalla «Mi mano»). Se guarda en su perfil. */
@Serializable
data class HandProfile(
    val right: HandSize = HandSize(),
    val left: HandSize = HandSize(),
    /** Palmo con la mano abierta del todo, de la punta del pulgar a la del meñique, si se midió con regla (mm). */
    val rightSpanMm: Int? = null,
    val leftSpanMm: Int? = null,
    val updatedAt: Long = 0,
)

/**
 * Pasa de teclas blancas a semitonos y de centímetros a teclas. En el teclado lo que cuenta es la distancia física:
 * Do–Mi (16 semitonos) y Mi–Sol (15) son la misma décima para la mano.
 */
object HandSpan {
    /** Semitonos del intervalo más grande que separa n teclas blancas (0 = la misma tecla, 7 = octava). */
    private val SEMITONES = intArrayOf(0, 2, 4, 6, 7, 9, 11, 12, 14, 16, 18, 19, 21, 23, 24)
    private val NAMES = listOf("unísono", "segunda", "tercera", "cuarta", "quinta", "sexta", "séptima", "octava",
        "novena", "décima", "undécima", "duodécima", "decimotercera", "decimocuarta", "doble octava")
    private val WHITE = listOf("Do", "Re", "Mi", "Fa", "Sol", "La", "Si")
    val MAX_STEPS = SEMITONES.lastIndex

    /** Cuántas teclas blancas hay de una tecla blanca a otra (Do4–Do5 = 7), o null si alguna es negra. */
    fun whiteSteps(a: Int, b: Int): Int? {
        fun index(p: Int): Int? = when (Math.floorMod(p, 12)) { 0 -> 0; 2 -> 1; 4 -> 2; 5 -> 3; 7 -> 4; 9 -> 5; 11 -> 6; else -> null }
            ?.let { it + 7 * Math.floorDiv(p, 12) }
        val x = index(a) ?: return null
        val y = index(b) ?: return null
        return kotlin.math.abs(y - x)
    }

    fun semitones(steps: Int): Int = SEMITONES[steps.coerceIn(0, MAX_STEPS)]
    /** Teclas blancas de separación que caben en esos semitonos. */
    fun steps(semitones: Int): Int = SEMITONES.indexOfLast { it <= semitones }.coerceAtLeast(0)
    /** «novena». */
    fun name(steps: Int): String = NAMES[steps.coerceIn(0, MAX_STEPS)]
    /** «Do–Re»: ejemplo del intervalo contando desde Do. */
    fun example(steps: Int): String = "Do–" + WHITE[steps % 7]

    /**
     * Teclas blancas que se alcanzan justo con un palmo de [mm]. Umbrales medidos con pianistas por Boyle, Boyle y
     * Booker (paskpiano.org): octava 17,0 cm, novena 19,3, décima 21,6, undécima 23,9; con una tecla menos se toca con
     * una comodidad mínima.
     */
    fun reachFromSpan(mm: Int): Int = (7 + Math.floorDiv(((mm - 170) * 10), 229)).coerceIn(4, MAX_STEPS)

    /** Mano estimada a partir del palmo medido con regla. */
    fun fromSpan(mm: Int): HandSize { val r = reachFromSpan(mm); return HandSize(semitones(r - 1), semitones(r)) }
}

/**
 * Mide una apertura en el piano conectado: el alumno toca a la vez las dos teclas blancas más separadas que alcanza y
 * las mantiene un momento. Se da por buena al soltar todas las teclas.
 */
class SpanCapture(private val minSteps: Int, private val holdMs: Long = 600) {
    enum class Hint { PLAY, HOLD, RELEASE, BLACK_KEY, TOO_CLOSE }

    private val held = java.util.TreeSet<Int>()
    private var since = 0L
    /** Apertura mantenida el tiempo suficiente, en teclas blancas. */
    var captured: Int? = null; private set
    /** true cuando ya se han soltado las teclas después de una medida válida. */
    var done = false; private set

    fun noteOn(pitch: Int, ms: Long) { if (!done && held.add(pitch)) { captured = null; since = ms } }

    fun noteOff(pitch: Int, ms: Long) {
        tick(ms)
        if (held.remove(pitch) && captured == null) since = ms
        if (held.isEmpty() && captured != null) done = true
    }

    /** Se llama cada poco para que la medida entre sin tener que mover nada. */
    fun tick(ms: Long) { if (!done && captured == null && ms - since >= holdMs) captured = valid() }

    fun reset() { held.clear(); captured = null; done = false; since = 0 }

    private fun valid(): Int? = if (held.size < 2) null else HandSpan.whiteSteps(held.first(), held.last())?.takeIf { it >= minSteps }

    val hint: Hint get() = when {
        captured != null -> Hint.RELEASE
        held.size < 2 -> Hint.PLAY
        HandSpan.whiteSteps(held.first(), held.last()) == null -> Hint.BLACK_KEY
        valid() == null -> Hint.TOO_CLOSE
        else -> Hint.HOLD
    }
}
