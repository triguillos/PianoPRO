package com.pianopro.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pianopro.app.social.VideoCall

/** Dibujos de los botones de la llamada (sencillos, al estilo de los iconos clásicos). */
enum class CallGlyph { MIC, MIC_OFF, AUTO, FILTER, CAM, CAM_OFF, METRO, HANG_UP }

@Composable
fun CallIconButton(glyph: CallGlyph, label: String, active: Boolean, size: Dp, onClick: () -> Unit) {
    val bg = when {
        glyph == CallGlyph.HANG_UP -> Color(0xFFD32F2F)
        active -> Color(0xFF1E88E5)
        else -> Color(0x66FFFFFF)
    }
    Box(
        Modifier.size(size).clip(CircleShape).background(bg).clickable(onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(size * 0.62f)) { drawGlyph(glyph) }
    }
}

private fun DrawScope.drawGlyph(g: CallGlyph) {
    val w = size.width; val h = size.height
    val c = Color.White
    val sw = w * 0.11f
    fun slash() = drawLine(c, Offset(w * 0.12f, h * 0.10f), Offset(w * 0.88f, h * 0.92f), strokeWidth = sw * 1.1f, cap = StrokeCap.Round)
    when (g) {
        CallGlyph.MIC, CallGlyph.MIC_OFF -> {
            drawRoundRect(c, Offset(w * 0.34f, 0f), Size(w * 0.32f, h * 0.58f), CornerRadius(w * 0.16f))
            drawArc(c, 0f, 180f, false, Offset(w * 0.18f, h * 0.22f), Size(w * 0.64f, h * 0.52f), style = Stroke(sw, cap = StrokeCap.Round))
            drawLine(c, Offset(w * 0.5f, h * 0.74f), Offset(w * 0.5f, h * 0.95f), strokeWidth = sw)
            drawLine(c, Offset(w * 0.32f, h * 0.96f), Offset(w * 0.68f, h * 0.96f), strokeWidth = sw, cap = StrokeCap.Round)
            if (g == CallGlyph.MIC_OFF) slash()
        }
        CallGlyph.AUTO -> {
            // Teclado de piano: el micro se corta solo mientras suena
            drawRoundRect(c, Offset(0f, h * 0.15f), Size(w, h * 0.7f), CornerRadius(w * 0.06f), style = Stroke(sw * 0.8f))
            for (i in 1..3) drawLine(c, Offset(w * i / 4f, h * 0.15f), Offset(w * i / 4f, h * 0.85f), strokeWidth = sw * 0.5f)
            for (x in listOf(0.25f, 0.5f, 0.75f)) drawRect(c, Offset(w * x - w * 0.07f, h * 0.15f), Size(w * 0.14f, h * 0.38f))
        }
        CallGlyph.FILTER -> {
            // Onda de voz
            val bars = listOf(0.3f, 0.65f, 1f, 0.65f, 0.3f)
            bars.forEachIndexed { i, f ->
                val x = w * (0.1f + i * 0.2f)
                drawLine(c, Offset(x, h * (0.5f - f * 0.42f)), Offset(x, h * (0.5f + f * 0.42f)), strokeWidth = sw, cap = StrokeCap.Round)
            }
        }
        CallGlyph.CAM, CallGlyph.CAM_OFF -> {
            drawRoundRect(c, Offset(0f, h * 0.25f), Size(w * 0.66f, h * 0.5f), CornerRadius(w * 0.08f))
            val p = androidx.compose.ui.graphics.Path().apply {
                moveTo(w * 0.7f, h * 0.5f); lineTo(w, h * 0.28f); lineTo(w, h * 0.72f); close()
            }
            drawPath(p, c)
            if (g == CallGlyph.CAM_OFF) slash()
        }
        CallGlyph.METRO -> {
            // Metrónomo de pirámide con su varilla
            val p = androidx.compose.ui.graphics.Path().apply {
                moveTo(w * 0.36f, h * 0.04f); lineTo(w * 0.64f, h * 0.04f); lineTo(w * 0.9f, h * 0.96f); lineTo(w * 0.1f, h * 0.96f); close()
            }
            drawPath(p, c, style = Stroke(sw * 0.9f))
            drawLine(c, Offset(w * 0.5f, h * 0.82f), Offset(w * 0.8f, h * 0.18f), strokeWidth = sw, cap = StrokeCap.Round)
            drawCircle(c, w * 0.08f, Offset(w * 0.66f, h * 0.48f))
        }
        CallGlyph.HANG_UP -> {
            // Auricular de teléfono tumbado
            rotate(135f) {
                drawArc(c, 200f, 140f, false, Offset(w * 0.08f, h * 0.18f), Size(w * 0.84f, h * 0.84f), style = Stroke(sw * 1.7f, cap = StrokeCap.Round))
            }
        }
    }
}

/**
 * Botones de la llamada en pequeño (los de debajo de la ventanita): micro, micro automático mientras suena el piano,
 * filtro de voz, cámara, metrónomo y terminar.
 */
@Composable
fun CallControlsRow(call: VideoCall, size: Dp, onHangUp: () -> Unit, metroOn: Boolean = false, onMetro: (() -> Unit)? = null, modifier: Modifier = Modifier) {
    val st by call.state.collectAsStateWithLifecycle()
    Row(modifier.padding(vertical = 3.dp), horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
        CallIconButton(if (st.micOn) CallGlyph.MIC else CallGlyph.MIC_OFF, if (st.micOn) "Silenciar micro" else "Activar micro", st.micOn, size) { call.setMic(!st.micOn) }
        CallIconButton(CallGlyph.AUTO, if (st.pianoGate) "Micro automático: se corta mientras suena el piano" else "Micro automático apagado", st.pianoGate, size) { call.setPianoGate(!st.pianoGate) }
        CallIconButton(CallGlyph.FILTER, if (st.voiceFilter) "Filtro de voz puesto" else "Filtro de voz quitado", st.voiceFilter, size) { call.setVoiceFilter(!st.voiceFilter) }
        if (call.localVideo != null)
            CallIconButton(if (st.camOn) CallGlyph.CAM else CallGlyph.CAM_OFF, if (st.camOn) "Apagar cámara" else "Encender cámara", st.camOn, size) { call.setCamera(!st.camOn) }
        onMetro?.let { CallIconButton(CallGlyph.METRO, "Metrónomo y sus ajustes", metroOn, size, it) }
        CallIconButton(CallGlyph.HANG_UP, "Terminar: cuelga y cierra la conexión con tu amigo", false, size, onHangUp)
    }
}
