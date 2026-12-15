package com.pianopro.app.practice

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Reloj con pausa del ensayo (como la pausa de un videojuego). Mientras está en pausa el reloj no avanza:
 * el metrónomo (sonido y barra visual), el acompañamiento y la evaluación del ensayo usan este reloj, así que
 * se quedan congelados y, al continuar, siguen desde el mismo punto del pulso, sin saltar hacia delante.
 * Fuera del ensayo nunca está en pausa y va igual que System.nanoTime().
 */
object PauseClock {
    /** Está en pausa (se puede observar desde Compose). */
    var paused by mutableStateOf(false); private set
    @Volatile private var isPaused = false
    @Volatile private var pausedTotal = 0L
    @Volatile private var pauseStart = 0L

    /** Momento actual descontando el tiempo en pausa (misma base que System.nanoTime()). */
    fun nanos(): Long {
        val t = System.nanoTime()
        return if (isPaused) pauseStart - pausedTotal else t - pausedTotal
    }
    fun ms(): Double = nanos() / 1e6

    /** Pasa un instante real (System.nanoTime) al reloj con pausa. Solo vale para instantes fuera de la pausa. */
    fun toPausedBase(realNanos: Long): Long = realNanos - pausedTotal

    val isPausedNow: Boolean get() = isPaused

    @Synchronized fun pause() {
        if (isPaused) return
        pauseStart = System.nanoTime(); isPaused = true; paused = true
    }

    @Synchronized fun resume() {
        if (!isPaused) return
        pausedTotal += System.nanoTime() - pauseStart
        isPaused = false; paused = false
    }

    /** Al salir del ensayo: sin pausa. (El tiempo acumulado se mantiene: solo importan las diferencias.) */
    fun reset() = resume()

    /** Espera hasta que no esté en pausa. */
    suspend fun awaitRunning() { while (isPaused) kotlinx.coroutines.delay(20) }

    /** Espera [ms] milisegundos del reloj con pausa (si se pausa a medias, la espera se alarga lo que dure la pausa). */
    suspend fun delayMs(ms: Double) {
        val end = ms() + ms
        while (true) {
            val left = end - ms()
            if (left <= 0) return
            kotlinx.coroutines.delay(if (isPaused) 20 else minOf(left.toLong().coerceAtLeast(1), 20))
        }
    }
}
