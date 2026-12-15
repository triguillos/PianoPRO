package com.pianopro.app.ui

import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/**
 * Metrónomo visual: cada golpe del metrónomo (el normal o el del modo ensayo) arranca una bolita que recorre la
 * barra a velocidad constante y llega al final justo cuando suena el golpe siguiente. La barra lleva las mismas
 * subdivisiones que las líneas de «Duración» (o las que elijas si no hay líneas) y se queda fija en pantalla,
 * arriba o abajo, para que se vea siempre con la partitura. El atril la repite.
 */
object VisualMetro {
    private val main = Handler(Looper.getMainLooper())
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
    fun beat(periodMs: Double, accent: Boolean, beatWhole: Double) {
        val now = com.pianopro.app.practice.PauseClock.nanos()
        main.post {
            lastBeatNanos = now; this.periodMs = periodMs; this.accent = accent; this.beatWhole = beatWhole
            active = true
            // Si dejan de llegar golpes (se acaba la vuelta del ensayo, etc.), la barra se quita sola
            main.removeCallbacks(hide); main.postDelayed(hide, maxOf(1500.0, periodMs * 2.5).toLong())
            if (UiPrefs.metroVisual) com.pianopro.app.atril.Atril.metroBeat(periodMs, accent, UiPrefs.metroSegments(beatWhole))
        }
    }

    /** Pausa del ensayo: la barra se congela sola (usa el reloj con pausa); el atril deja de mover la bola. */
    fun pause() { main.post { if (active) com.pianopro.app.atril.Atril.metroBeat(0.0, false, 1) } }

    /** El metrónomo se para: la barra se quita ya. */
    fun stop() {
        main.post {
            main.removeCallbacks(hide)
            if (active) com.pianopro.app.atril.Atril.metroBeat(0.0, false, 1)
            active = false
        }
    }
}

/** La barra del metrónomo visual, si está activada y hay metrónomo sonando. */
@Composable
fun VisualMetroBar() {
    if (!UiPrefs.metroVisual || !VisualMetro.active) return
    var now by remember { mutableLongStateOf(com.pianopro.app.practice.PauseClock.nanos()) }
    LaunchedEffect(Unit) { while (true) withFrameNanos { now = com.pianopro.app.practice.PauseClock.nanos() } }
    val segs = UiPrefs.metroSegments(VisualMetro.beatWhole)
    val h = UiPrefs.metroSize.dp
    Canvas(Modifier.fillMaxWidth().height(h + 6.dp).background(Color(0xFFF3F5F8)).padding(horizontal = 10.dp, vertical = 3.dp)
        .semantics { contentDescription = "Metrónomo visual" }) {
        val r = size.height / 2
        // Longitud elegida, centrada: la barra se acorta por los dos extremos
        val len = maxOf(size.height * 2, size.width * UiPrefs.metroLength / 100f)
        val left = (size.width - len) / 2
        val x0 = left + r; val x1 = left + len - r
        drawRoundRect(Color(0xFFDCE2EA), topLeft = Offset(left, 0f), size = androidx.compose.ui.geometry.Size(len, size.height), cornerRadius = CornerRadius(r, r))
        val p = ((now - VisualMetro.lastBeatNanos) / 1e6 / VisualMetro.periodMs).coerceIn(0.0, 1.0).toFloat()
        val ballColor = if (UiPrefs.metroTwoColors && VisualMetro.accent) Color(UiPrefs.metroAccentColor) else Color(UiPrefs.metroColor)
        val bx = x0 + (x1 - x0) * p
        // Relleno opcional: desde el extremo izquierdo hasta la bola, se vacía en cada pulso
        if (UiPrefs.metroFill)
            drawRoundRect(ballColor.copy(alpha = 0.35f), topLeft = Offset(left, 0f), size = androidx.compose.ui.geometry.Size(bx - left, size.height), cornerRadius = CornerRadius(r, r))
        // Inicio y final del pulso
        drawLine(Color(0xFF9AA5B4), Offset(x0, size.height * 0.15f), Offset(x0, size.height * 0.85f), strokeWidth = 2.dp.toPx())
        drawLine(Color(0xFF9AA5B4), Offset(x1, size.height * 0.15f), Offset(x1, size.height * 0.85f), strokeWidth = 2.dp.toPx())
        // Subdivisiones: mismas líneas discontinuas verde azulado que en la partitura
        val dash = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))
        for (k in 1 until segs) {
            val x = x0 + (x1 - x0) * k / segs
            drawLine(Color(0xD9009688), Offset(x, 0f), Offset(x, size.height), strokeWidth = 2.dp.toPx(), pathEffect = dash)
        }
        drawCircle(ballColor, radius = r * 0.85f, center = Offset(bx, r))
    }
}
