package com.pianopro.app.ui.games

import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pianopro.app.ui.KeyRange
import com.pianopro.app.ui.isWhiteKey
import kotlin.math.abs

private val HINT = Color(0xFFFFC94D); private val DOWN = Color(0xFF6CC174)

/** Teclado de los juegos: admite varios dedos a la vez. [hint] = teclas que se enseñan, con su dedo; [pressed] = las que se aprietan. */
@Composable
fun GameKeyboard(hint: Map<Int, Int>, pressed: Set<Int>, height: Dp, modifier: Modifier = Modifier, /** De qué tecla a qué tecla. */ keys: KeyRange = NARROW, onKey: ((Int, Boolean) -> Unit)? = null) {
    val key by rememberUpdatedState(onKey)
    val measurer = rememberTextMeasurer(cacheSize = 32)
    val touch = if (onKey == null) Modifier else Modifier.pointerInput(keys) {
        val held = HashMap<PointerId, Int>()
        fun pitchAt(p: Offset): Int? {
            val w = size.width.toFloat() / keys.whites.size
            if (p.y < size.height * BLACK) (keys.lo..keys.hi).firstOrNull { !isWhiteKey(it) && abs(p.x - keys.x(it) * w) < w * 0.33f }?.let { return it }
            return keys.whites.getOrNull((p.x / w).toInt())
        }
        try {
            awaitPointerEventScope {
                while (true) for (c in awaitPointerEvent().changes) {
                    val was = held[c.id]
                    if (c.pressed && !c.previousPressed) pitchAt(c.position)?.let { p -> held[c.id] = p; key?.invoke(p, true) }
                    else if (!c.pressed && was != null) { held.remove(c.id); if (was !in held.values) key?.invoke(was, false) }
                    c.consume()
                }
            }
        } finally { held.values.toSet().forEach { key?.invoke(it, false) } }
    }
    Canvas(modifier.fillMaxWidth().height(height).then(touch).semantics { contentDescription = "Teclado de piano" }) {
        val w = size.width / keys.whites.size; val r = CornerRadius(5.dp.toPx())
        fun fill(p: Int, base: Color) = if (p in pressed) DOWN else if (p in hint) HINT else base
        fun finger(p: Int, cx: Float, bottom: Float) = hint[p]?.let { f ->
            val l = measurer.measure("$f", TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color.White)); val rad = 12.dp.toPx()
            drawCircle(Color(0xFF1B2A4A), rad, Offset(cx, bottom - rad - 4.dp.toPx())); drawText(l, topLeft = Offset(cx - l.size.width / 2f, bottom - rad - 4.dp.toPx() - l.size.height / 2f))
        }
        keys.whites.forEachIndexed { i, p ->
            drawRoundRect(fill(p, Color.White), Offset(i * w + 0.5f, 0f), Size(w - 1f, size.height), r)
            drawRoundRect(Color(0xFF8A93A0), Offset(i * w + 0.5f, 0f), Size(w - 1f, size.height), r, style = Stroke(1.2.dp.toPx()))
            // Cada Do, con el número de su octava
            if (p % 12 == 0 && p !in hint) { val l = measurer.measure("Do${p / 12 - 1}", TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF6B7380))); if (l.size.width < w) drawText(l, topLeft = Offset((i + 0.5f) * w - l.size.width / 2f, size.height - l.size.height - 3.dp.toPx())) }
            finger(p, (i + 0.5f) * w, size.height)
        }
        for (p in keys.lo..keys.hi) if (!isWhiteKey(p)) { val x = keys.x(p) * w; drawRoundRect(fill(p, Color(0xFF14181F)), Offset(x - w * 0.31f, 0f), Size(w * 0.62f, size.height * BLACK), r); finger(p, x, size.height * BLACK) }
    }
}

private const val BLACK = 0.6f
/** De Fa a Sol: caben todos los acordes de los juegos en posición fundamental, con teclas anchas. */
private val NARROW = KeyRange(53, 79)
private val RANGES = HashMap<Pair<Boolean, Boolean>, KeyRange>()
/** Más ancho si se piden octavas concretas (en la 5, Am7 y G/B llegan al Sol de la 6), y con los graves si se toca a dos manos. */
fun gameKeys(octaves: Boolean, bass: Boolean): KeyRange = if (!octaves && !bass) NARROW else RANGES.getOrPut(octaves to bass) { KeyRange(if (bass) 36 else 48, if (octaves) 91 else 79) }
