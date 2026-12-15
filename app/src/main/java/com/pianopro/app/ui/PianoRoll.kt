package com.pianopro.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
    val notes = score.notes.sortedWith(compareBy({ it.startBeat }, { it.pitch }))
    if (notes.isEmpty()) return
    val pxPerBeat = 34f
    val density = LocalDensity.current
    val lo = notes.minOf { it.pitch } - 2
    val hi = notes.maxOf { it.pitch } + 2
    val widthPx = ((score.endBeat + 1) * pxPerBeat).toFloat()
    val scroll = rememberScrollState()
    val colorMode = NoteColors.letters
    LaunchedEffect(playheadBeat?.let { (it * 2).toInt() }) {
        if (playheadBeat != null) {
            val target = (playheadBeat * pxPerBeat - 120).toInt().coerceAtLeast(0)
            scroll.scrollTo(target.coerceAtMost(scroll.maxValue))
        }
    }
    Box(Modifier.fillMaxWidth().height(heightDp.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFF101826)).horizontalScroll(scroll)) {
        Canvas(Modifier.width(with(density) { widthPx.toDp() }).height(heightDp.dp)) {
            val rows = (hi - lo + 1).coerceAtLeast(12)
            val rowH = size.height / rows
            // compases
            var bar = 1
            var m = score.pickupBeats
            while (m < score.endBeat + 0.01 && bar < 100000) {
                drawLine(Color(0x33FFFFFF), Offset((m * pxPerBeat).toFloat(), 0f), Offset((m * pxPerBeat).toFloat(), size.height), 1f)
                bar++
                m = score.measureStart(bar)
            }
            // Do centrales
            for (p in lo..hi) if (p % 12 == 0) {
                val y = size.height - (p - lo + 1) * rowH
                drawRect(Color(0x14FFFFFF), Offset(0f, y), Size(size.width, rowH))
            }
            notes.forEachIndexed { i, n ->
                val base = NoteColors.keyColor(n.pitch, colorMode) ?: if (n.hand == Hand.RIGHT) Color(0xFFE9B560) else Color(0xFF7FB0E6)
                val c = when (statuses?.getOrNull(i)) {
                    NoteStatus.CORRECTA -> Color(0xFF66BB6A)
                    NoteStatus.EQUIVOCADA -> Color(0xFFEF5350)
                    NoteStatus.OMITIDA -> Color(0xFF8D8D8D)
                    null -> base
                }
                val x = (n.startBeat * pxPerBeat).toFloat()
                val w = (n.durationBeats * pxPerBeat).toFloat().coerceAtLeast(4f) - 2f
                val y = size.height - (n.pitch - lo + 1) * rowH
                drawRoundRect(c, Offset(x, y), Size(w, rowH * 0.9f), CornerRadius(3f, 3f))
            }
            playheadBeat?.let {
                val x = (it * pxPerBeat).toFloat()
                drawLine(Color.White, Offset(x, 0f), Offset(x, size.height), 3f)
            }
        }
    }
}
