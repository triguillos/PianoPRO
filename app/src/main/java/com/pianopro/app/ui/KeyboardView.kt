package com.pianopro.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val WHITE = setOf(0, 2, 4, 5, 7, 9, 11)
private val NAMES = mapOf(0 to "Do", 2 to "Re", 4 to "Mi", 5 to "Fa", 7 to "Sol", 9 to "La", 11 to "Si")
fun isWhiteKey(p: Int) = p.mod(12) in WHITE

/**
 * Teclado en pantalla de [from] a [to] (los extremos se ajustan a teclas blancas). [marks] colorea teclas.
 * El Do central lleva un punto, para situarse; con [labels] se escriben los nombres de las blancas.
 */
@Composable
fun KeyboardView(from: Int, to: Int, modifier: Modifier = Modifier, heightDp: Int = 190, marks: Map<Int, Color> = emptyMap(), labels: Boolean = false, onKey: ((Int) -> Unit)? = null) {
    val lo = if (isWhiteKey(from)) from else from - 1
    val hi = if (isWhiteKey(to)) to else to + 1
    val whites = (lo..hi).filter { isWhiteKey(it) }
    val press by rememberUpdatedState(onKey)
    val touch = if (onKey == null) Modifier else Modifier.pointerInput(lo, hi) {
        awaitEachGesture {
            val d = awaitFirstDown(requireUnconsumed = false)
            d.consume()
            val w = size.width.toFloat() / whites.size
            val i = (d.position.x / w).toInt().coerceIn(0, whites.lastIndex)
            var p = whites[i]
            if (d.position.y < size.height * 0.62f) {
                // Zona de las negras: la más cercana si el dedo cae sobre ella
                val near = (lo..hi).filter { !isWhiteKey(it) }.minByOrNull { Math.abs((whites.indexOf(it - 1) + 1) * w - d.position.x) }
                if (near != null && Math.abs((whites.indexOf(near - 1) + 1) * w - d.position.x) <= w * 0.32f) p = near
            }
            press?.invoke(p)
        }
    }
    Canvas(modifier.fillMaxWidth().height(heightDp.dp).then(touch)) {
        val w = size.width / whites.size
        val r = CornerRadius(5.dp.toPx())
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { textAlign = android.graphics.Paint.Align.CENTER; textSize = minOf(13.sp.toPx(), w * 0.42f); isFakeBoldText = true }
        whites.forEachIndexed { i, p ->
            val m = marks[p]
            drawRoundRect(m ?: Color.White, Offset(i * w, 0f), Size(w, size.height), r)
            drawRoundRect(Color(0xFF8A93A0), Offset(i * w, 0f), Size(w, size.height), r, style = Stroke(1.2.dp.toPx()))
            if (labels) drawIntoCanvas { paint.color = (if (m != null) Color.White else Color(0xFF5A6270)).toArgb(); it.nativeCanvas.drawText(NAMES.getValue(p % 12), (i + 0.5f) * w, size.height - 10.dp.toPx(), paint) }
            else if (p == 60) drawCircle(if (m != null) Color.White else Gold, minOf(5.dp.toPx(), w * 0.16f), Offset((i + 0.5f) * w, size.height - 14.dp.toPx()))
        }
        for (p in lo..hi) if (!isWhiteKey(p)) {
            val x = (whites.indexOf(p - 1) + 1) * w
            drawRoundRect(marks[p] ?: Color(0xFF14181F), Offset(x - w * 0.3f, 0f), Size(w * 0.6f, size.height * 0.62f), r)
        }
    }
}
