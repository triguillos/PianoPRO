package com.pianopro.app.ui

import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.pianopro.core.practice.MetroTurn.Owner

/**
 * Pulso del metrónomo que está sonando (el normal o el del modo ensayo): cuándo sonó el último golpe y cuánto dura.
 * Ya no se dibuja (el metrónomo visual se quitó en la 0.14.6); lo usa el ensayo para cuadrar el seguimiento con el clic.
 */
object VisualMetro {
    private val main = Handler(Looper.getMainLooper())
    /** De quién es el pulso que se está siguiendo. */
    private var owner: Owner? = null
    /** Hay metrónomo sonando (la barra se ve). */
    var active by mutableStateOf(false); private set
    /** Momento (reloj con pausa, PauseClock) del último golpe, duración del pulso y si era el primero del compás. */
    var lastBeatNanos by mutableLongStateOf(0L); private set
    var periodMs by mutableStateOf(500.0); private set
    var accent by mutableStateOf(false); private set
    /** Lo que dura el pulso del metrónomo en redondas (0,25 = negra). */
    var beatWhole by mutableStateOf(0.25); private set
    private val hide: Runnable = object : Runnable {
        // En la pausa del ensayo la barra se queda (congelada) aunque no lleguen golpes
        override fun run() { if (com.pianopro.app.practice.PauseClock.isPausedNow) main.postDelayed(this, 500) else active = false }
    }

    /** Suena un golpe del metrónomo (se llama desde el hilo del metrónomo, justo al sonar). */
    fun beat(owner: Owner, periodMs: Double, accent: Boolean, beatWhole: Double) {
        val now = com.pianopro.app.practice.PauseClock.nanos()
        main.post {
            this.owner = owner
            lastBeatNanos = now; this.periodMs = periodMs; this.accent = accent; this.beatWhole = beatWhole
            active = true
            // Si dejan de llegar golpes (se acaba la vuelta del ensayo, etc.), la barra se quita sola
            main.removeCallbacks(hide); main.postDelayed(hide, maxOf(1500.0, periodMs * 2.5).toLong())
        }
    }

    /** Pausa del ensayo: la barra se congela sola (usa el reloj con pausa). */
    fun pause() {}

    /** El metrónomo [owner] se para: la barra se quita ya (si era el suyo el pulso que se seguía). */
    fun stop(owner: Owner) {
        main.post {
            if (this.owner != owner) return@post
            main.removeCallbacks(hide)
            active = false
        }
    }
}
