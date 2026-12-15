package com.pianopro.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.pianopro.core.eval.NoteStatus
import com.pianopro.core.model.Hand
import com.pianopro.core.model.Score

/**
 * Vista de "rollo de piano": cada nota es una barra (horizontal = tiempo, vertical = altura).
 * Con [statuses] colorea las notas según la evaluación (verde bien, rojo equivocada, gris omitida).
 */
@Composable
fun PianoRoll(score: Score, playheadBeat: Double? = null, statuses: List<NoteStatus>? = null, heightDp: Int = 170) {
    // Lo que no cambia mientras tocas se calcula una vez (antes se recalculaba y se dibujaba la obra entera con cada nota)
    val notes = remember(score) { score.notes.sortedWith(compareBy({ it.startBeat }, { it.pitch })) }
    if (notes.isEmpty()) return
    val pxPerBeat = 34f
    val density = LocalDensity.current
    val lo = remember(notes) { notes.minOf { it.pitch } - 2 }
    val hi = remember(notes) { notes.maxOf { it.pitch } + 2 }
    val starts = remember(notes) { DoubleArray(notes.size) { notes[it].startBeat } }
    val maxDur = remember(notes) { notes.maxOf { it.durationBeats } }
    val barXs = remember(score) {
        val xs = ArrayList<Float>()
        var bar = 1
        var m = score.pickupBeats
        while (m < score.endBeat + 0.01 && bar < 100000) { xs += (m * pxPerBeat).toFloat(); bar++; m = score.measureStart(bar) }
        xs.toFloatArray()
    }
    val widthPx = ((score.endBeat + 1) * pxPerBeat).toFloat()
    val scroll = rememberScrollState()
    val colorMode = NoteColors.letters
    LaunchedEffect(playheadBeat?.let { (it * 2).toInt() }) {
        if (playheadBeat != null) {
            val target = (playheadBeat * pxPerBeat - 120).toInt().coerceAtLeast(0)
            scroll.scrollTo(target.coerceAtMost(scroll.maxValue))
        }
    }
    val playhead by rememberUpdatedState(playheadBeat)
    BoxWithConstraints(Modifier.fillMaxWidth().height(heightDp.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFF101826))) {
        val viewW = constraints.maxWidth.toFloat()
        Box(Modifier.fillMaxSize().horizontalScroll(scroll)) {
            Canvas(Modifier.width(with(density) { widthPx.toDp() }).height(heightDp.dp)) {
                // Solo lo que se ve (con un margen): con obras largas dibujar todas las notas cada vez frenaba la app
                val x0 = scroll.value - 200f
                val x1 = scroll.value + viewW + 200f
                val rows = (hi - lo + 1).coerceAtLeast(12)
                val rowH = size.height / rows
                for (x in barXs) if (x in x0..x1) drawLine(Color(0x33FFFFFF), Offset(x, 0f), Offset(x, size.height), 1f)
                // Do centrales
                for (p in lo..hi) if (p % 12 == 0) {
                    val y = size.height - (p - lo + 1) * rowH
                    drawRect(Color(0x14FFFFFF), Offset(maxOf(0f, x0), y), Size(x1 - maxOf(0f, x0), rowH))
                }
                // Primera nota que puede verse: empieza como mucho la nota más larga antes del borde izquierdo
                val fromBeat = x0 / pxPerBeat - maxDur
                var i = java.util.Arrays.binarySearch(starts, fromBeat).let { if (it < 0) -it - 1 else it }
                while (i > 0 && starts[i - 1] >= fromBeat) i--
                while (i < notes.size) {
                    val n = notes[i]
                    val x = (n.startBeat * pxPerBeat).toFloat()
                    if (x > x1) break
                    val w = (n.durationBeats * pxPerBeat).toFloat().coerceAtLeast(4f) - 2f
                    if (x + w >= x0) {
                        val base = NoteColors.keyColor(n.pitch, colorMode) ?: if (n.hand == Hand.RIGHT) Color(0xFFE9B560) else Color(0xFF7FB0E6)
                        val c = when (statuses?.getOrNull(i)) {
                            NoteStatus.CORRECTA -> Color(0xFF66BB6A)
                            NoteStatus.EQUIVOCADA -> Color(0xFFEF5350)
                            NoteStatus.OMITIDA -> Color(0xFF8D8D8D)
                            null -> base
                        }
                        val y = size.height - (n.pitch - lo + 1) * rowH
                        drawRoundRect(c, Offset(x, y), Size(w, rowH * 0.9f), CornerRadius(3f, 3f))
                    }
                    i++
                }
                playhead?.let {
                    val x = (it * pxPerBeat).toFloat()
                    drawLine(Color.White, Offset(x, 0f), Offset(x, size.height), 3f)
                }
            }
        }
    }
}
