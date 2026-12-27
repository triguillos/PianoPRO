package com.pianopro.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pianopro.core.model.Hand
import com.pianopro.core.model.Score
import com.pianopro.core.model.ScoreNote
import kotlin.math.abs

/** Mismos colores que el rollo de piano: derecha amarillo, izquierda azul. */
private val RightColor = Color(0xFFE9B560)
private val LeftColor = Color(0xFF7FB0E6)
private fun handColor(h: Hand) = if (h == Hand.RIGHT) RightColor else LeftColor
private fun handDark(h: Hand) = if (h == Hand.RIGHT) Color(0xFF9A6A14) else Color(0xFF2C5F96)

private val BLACK = setOf(1, 3, 6, 8, 10)
private fun isBlack(p: Int) = p.mod(12) in BLACK

/** Teclas que se dibujan. Las posiciones van en anchos de tecla blanca, para no depender del tamaño de la pantalla. */
class KeyRange(val lo: Int, val hi: Int) {
    val whites = (lo..hi).filter { !isBlack(it) }
    private val index = whites.withIndex().associate { it.value to it.index }
    /** Centro de una tecla. */
    fun x(p: Int): Float = if (isBlack(p)) (index[p - 1] ?: -1) + 1f else (index[p] ?: 0) + 0.5f

    companion object {
        /** Las teclas de todos los ejercicios de un paso, de Do o Fa a Mi o Si, con tres octavas como mínimo. */
        fun of(scores: List<Score>): KeyRange {
            val ps = scores.flatMap { s -> s.notes.map { it.pitch } }
            var lo = (ps.minOrNull() ?: 60) - 1; var hi = (ps.maxOrNull() ?: 72) + 1
            while (hi - lo < 34) { if (hi < 108) hi++; if (lo > 21) lo-- }
            while (lo > 21 && lo.mod(12) != 0 && lo.mod(12) != 5) lo--
            while (hi < 108 && hi.mod(12) != 11 && hi.mod(12) != 4) hi++
            return KeyRange(maxOf(21, lo), minOf(108, hi))
        }
    }
}

/** Dónde está cada dedo (1 a 5) en un momento: su tecla y la altura a la que pulsa. */
private class Pose(val beat: Double, val until: Double, val x: FloatArray, val black: BooleanArray)

/** Movimiento de una mano por un ejercicio: una posición por cada nota o acorde; entre ellas la mano se desplaza. */
private class HandMotion(score: Score, private val hand: Hand, private val keys: KeyRange) {
    private val poses: List<Pose>
    val notes: List<ScoreNote> = score.notes.filter { it.hand == hand }.sortedBy { it.startBeat }
    private val beatsPerHalfSecond = score.baseTempo / 120.0

    init {
        val groups = ArrayList<MutableList<ScoreNote>>()
        for (n in notes) if (groups.isNotEmpty() && n.startBeat - groups.last()[0].startBeat < 0.06) groups.last() += n else groups += mutableListOf(n)
        poses = groups.map { g ->
            val at = g[0].startBeat
            // Dedos que siguen apretando una tecla de antes también cuentan para saber dónde está la mano
            val held = notes.filter { it.startBeat < at - 0.06 && it.startBeat + it.durationBeats > at + 0.05 && it.finger != null && g.none { n -> n.finger == it.finger } &&
                g.all { n -> abs(n.pitch - it.pitch) <= 14 } }
            pose(at, g.maxOf { it.startBeat + it.durationBeats }, held + g)
        }
    }

    private fun pose(beat: Double, until: Double, ns: List<ScoreNote>): Pose {
        val x = FloatArray(5) { Float.NaN }; val black = BooleanArray(5)
        for (n in ns) { val f = (n.finger ?: continue) - 1; if (f in 0..4) { x[f] = keys.x(n.pitch); black[f] = isBlack(n.pitch) } }
        if (x.all { it.isNaN() }) { val c = ns.map { keys.x(it.pitch) }.average().toFloat(); x[2] = c }
        val dir = if (hand == Hand.RIGHT) 1f else -1f
        val known = (0..4).filter { !x[it].isNaN() }
        for (f in 0..4) if (x[f].isNaN()) {
            val a = known.lastOrNull { it < f }; val b = known.firstOrNull { it > f }
            x[f] = when {
                a != null && b != null -> x[a] + (x[b] - x[a]) * (f - a) / (b - a)
                a != null -> x[a] + dir * 0.95f * (f - a)
                else -> x[b!!] - dir * 0.95f * (b - f)
            }
        }
        return Pose(beat, until, x, black)
    }

    val empty get() = poses.isEmpty()

    /** Posición de los dedos en el pulso [t]: quieta mientras toca y en camino justo antes de la siguiente. */
    fun at(t: Double, outX: FloatArray, outBlack: BooleanArray) {
        val i = poses.indexOfLast { it.beat <= t + 1e-6 }
        if (i < 0) { copy(poses[0], outX, outBlack); return }
        val a = poses[i]; val b = poses.getOrNull(i + 1)
        if (b == null) { copy(a, outX, outBlack); return }
        val travel = minOf((b.beat - a.beat) * 0.6, beatsPerHalfSecond)
        val k = ((t - (b.beat - travel)) / travel).coerceIn(0.0, 1.0)
        val e = (k * k * (3 - 2 * k)).toFloat()
        for (f in 0..4) { outX[f] = a.x[f] + (b.x[f] - a.x[f]) * e; outBlack[f] = if (e < 0.5f) a.black[f] else b.black[f] }
    }
    private fun copy(p: Pose, x: FloatArray, b: BooleanArray) { p.x.copyInto(x); p.black.copyInto(b) }
}

/**
 * El teclado del tutor: las notas caen hacia su tecla y las manos, con los dedos numerados, se colocan antes de tocar.
 * [beat] se lee al dibujar (la animación no recompone la pantalla). [pressed]: teclas que aprieta el alumno.
 * [onKey], si se da, deja tocar en la pantalla con varios dedos.
 */
@Composable
fun TutorKeyboard(shown: Score, keys: KeyRange, beat: () -> Double, showPedal: Boolean, pressed: Set<Int>, modifier: Modifier = Modifier,
                  fall: Dp = 130.dp, keyHeight: Dp = 118.dp,
                  /** Sitio bajo las teclas para la palma. */ handRoom: Dp = 62.dp,
                  /** De memoria: ni notas ni manos; las teclas que se aprietan no dicen si están bien. */ hidden: Boolean = false, onKey: ((Int, Boolean) -> Unit)? = null) {
    val score = remember(shown, hidden) { if (hidden) shown.copy(notes = emptyList(), pedal = emptyList()) else shown }
    val hands = remember(score, keys) { Hand.entries.map { it to HandMotion(score, it, keys) }.filter { !it.second.empty } }
    val measurer = rememberTextMeasurer(cacheSize = 64)
    val key by rememberUpdatedState(onKey)
    val x = remember { FloatArray(5) }; val black = remember { BooleanArray(5) }
    val total = fall + keyHeight + handRoom
    Canvas(modifier.fillMaxWidth().height(total).semantics { contentDescription = "Teclado con las manos: las notas caen hacia la tecla que hay que tocar" }
        .pointerInput(keys, onKey != null) {
            if (key == null) return@pointerInput
            val held = HashMap<PointerId, Int>()
            fun pitchAt(p: Offset): Int? {
                val top = fall.toPx(); val h = keyHeight.toPx()
                if (p.y < top || p.y > top + h) return null
                val w = size.width.toFloat() / keys.whites.size
                if (p.y < top + h * 0.6f) (keys.lo..keys.hi).firstOrNull { isBlack(it) && abs(p.x - keys.x(it) * w) < w * 0.32f }?.let { return it }
                return keys.whites.getOrNull((p.x / w).toInt())
            }
            try {
                awaitPointerEventScope {
                    while (true) {
                        val ev = awaitPointerEvent()
                        for (c in ev.changes) {
                            val was = held[c.id]
                            if (c.pressed && !c.previousPressed) pitchAt(c.position)?.let { p -> held[c.id] = p; key?.invoke(p, true); c.consume() }
                            else if (!c.pressed && was != null) { held.remove(c.id); key?.invoke(was, false); c.consume() }
                            else if (was != null) c.consume()   // con el dedo en una tecla, la pantalla no se desplaza
                        }
                    }
                }
            } finally { for (p in held.values) key?.invoke(p, false) }
        }) {
        val t = beat()
        val w = size.width / keys.whites.size
        val top = fall.toPx(); val kh = keyHeight.toPx()
        drawFalling(score, keys, t, w, top, measurer)
        drawKeys(score, keys, t, w, top, kh, pressed, measurer, hidden)
        for ((h, m) in hands) { m.at(t, x, black); drawHand(h, m.notes, keys, t, x, black, w, top, kh, measurer) }
        if (showPedal && !hidden) {
            val on = score.pedal.any { t >= it.startBeat && t < it.endBeat }
            val l = measurer.measure(if (on) "PEDAL PISADO" else "PEDAL ARRIBA", TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (on) Color.White else Color(0xFF8A8F98)))
            val pad = 6.dp.toPx(); val sz = Size(l.size.width + pad * 2, l.size.height + pad)
            drawRoundRect(if (on) OkGreen else Color(0xFF26364F), Offset(size.width - sz.width - pad, pad), sz, CornerRadius(pad))
            drawText(l, topLeft = Offset(size.width - sz.width, pad * 1.5f))
        }
    }
}

private fun DrawScope.drawFalling(score: Score, keys: KeyRange, t: Double, w: Float, top: Float, tm: TextMeasurer) {
    drawRoundRect(Color(0xFF14202F), Offset.Zero, Size(size.width, top), CornerRadius(8.dp.toPx()))
    // Se ven unos tres segundos de música (menos si la zona es más baja: las notas miden lo mismo)
    val window = (score.baseTempo / 20.0).coerceIn(2.0, 10.0) * (top / 130.dp.toPx())
    val px = (top / window).toFloat()
    for (p in keys.whites) if (p.mod(12) == 0) drawLine(Color(0x22FFFFFF), Offset((keys.x(p) - 0.5f) * w, 0f), Offset((keys.x(p) - 0.5f) * w, top))
    clipRect(0f, 0f, size.width, top) {
        for (n in score.notes) {
            if (n.startBeat > t + window || n.startBeat + n.durationBeats < t) continue
            val bottom = top - ((n.startBeat - t) * px).toFloat()
            val len = maxOf(6.dp.toPx(), (n.durationBeats * px).toFloat() - 2.dp.toPx())
            val bw = if (isBlack(n.pitch)) w * 0.62f else w * 0.86f
            val cx = keys.x(n.pitch) * w
            drawRoundRect(handColor(n.hand), Offset(cx - bw / 2, bottom - len), Size(bw, len), CornerRadius(4.dp.toPx()))
            n.finger?.let { f ->
                val l = tm.measure("$f", TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Navy))
                // En las notas muy cortas el número no cabe (ya lo llevan las manos); en las justas, va centrado
                val seen = minOf(bottom, top) - (bottom - len); val lh = l.size.height
                if (l.size.width < bw + 4 && seen >= 11.dp.toPx()) drawText(l, topLeft = Offset(cx - l.size.width / 2f, if (seen < lh) minOf(bottom, top) - (seen + lh) / 2 else minOf(bottom, top) - lh))
            }
        }
    }
}

private fun DrawScope.drawKeys(score: Score, keys: KeyRange, t: Double, w: Float, top: Float, kh: Float, pressed: Set<Int>, tm: TextMeasurer, hidden: Boolean) {
    val now = HashMap<Int, Hand>()
    for (n in score.notes) if (n.startBeat <= t + 1e-3 && n.startBeat + n.durationBeats > t + 1e-3) now[n.pitch] = n.hand
    fun fill(p: Int, base: Color): Color = when {
        p in pressed && hidden -> Color(0xFF9DB7D5)
        p in pressed -> if (p in now) Color(0xFF6CC174) else Color(0xFFE57373)
        p in now -> handColor(now.getValue(p))
        else -> base
    }
    keys.whites.forEachIndexed { i, p ->
        drawRoundRect(fill(p, Color.White), Offset(i * w + 0.5f, top), Size(w - 1f, kh), CornerRadius(3.dp.toPx()))
        drawRoundRect(Color(0xFFB8B8B8), Offset(i * w + 0.5f, top), Size(w - 1f, kh), CornerRadius(3.dp.toPx()), style = Stroke(1f))
        if (p.mod(12) == 0 && w > 12.dp.toPx()) {
            val l = tm.measure("Do${p / 12 - 1}", TextStyle(fontSize = 9.sp, color = Color(0xFF8A8F98)))
            drawText(l, topLeft = Offset(i * w + (w - l.size.width) / 2, top + kh - l.size.height - 2))
        }
    }
    for (p in keys.lo..keys.hi) if (isBlack(p))
        drawRoundRect(fill(p, Color(0xFF16181C)), Offset(keys.x(p) * w - w * 0.31f, top), Size(w * 0.62f, kh * 0.6f), CornerRadius(3.dp.toPx()))
}

/** Una mano vista desde arriba: palma bajo el teclado y cinco dedos hasta sus teclas; los que tocan llevan su número. */
private fun DrawScope.drawHand(h: Hand, notes: List<ScoreNote>, keys: KeyRange, t: Double, x: FloatArray, black: BooleanArray, w: Float, top: Float, kh: Float, tm: TextMeasurer) {
    val c = handColor(h); val dark = handDark(h)
    val now = HashMap<Int, Int>()   // dedo -> tecla que aprieta
    for (n in notes) if (n.startBeat <= t + 1e-3 && n.startBeat + n.durationBeats > t + 1e-3) n.finger?.let { now[it - 1] = n.pitch }
    val palmX = (x[1] + x[2] + x[3]) / 3f * w
    val palmY = top + kh + (size.height - top - kh) * 0.55f
    val fw = (w * 0.62f).coerceIn(9.dp.toPx(), 20.dp.toPx())
    val skin = c.copy(alpha = 0.5f)
    drawRoundRect(skin, Offset(palmX - fw * 2.6f, palmY - fw * 0.9f), Size(fw * 5.2f, minOf(fw * 3.4f, size.height - palmY + fw * 0.9f)), CornerRadius(fw * 1.2f))
    for (f in (0..4).sortedBy { it in now }) {   // los que tocan, encima
        // Mientras la nota suena, el dedo no suelta su tecla aunque la mano ya vaya hacia la siguiente
        val key = now[f]; val down = key != null
        val tipX = (if (key != null) keys.x(key) else x[f]) * w
        val tipY = top + kh * (if (key != null && isBlack(key)) 0.42f else if (f == 0) 0.86f else 0.72f) + if (down) 0f else 5.dp.toPx()
        val side = if (h == Hand.RIGHT) f - 2f else 2f - f
        val base = Offset(palmX + side * fw * 1.05f, palmY + if (f == 0) fw * 0.6f else -fw * 0.2f)
        drawLine(skin, base, Offset(tipX, tipY), strokeWidth = fw, cap = StrokeCap.Round)
        val r = maxOf(fw * 0.62f, 9.dp.toPx())
        drawCircle(if (down) dark else Color.White.copy(alpha = 0.75f), r, Offset(tipX, tipY))
        drawCircle(dark, r, Offset(tipX, tipY), style = Stroke(1.5.dp.toPx()))
        val l = tm.measure("${f + 1}", TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (down) Color.White else dark))
        drawText(l, topLeft = Offset(tipX - l.size.width / 2f, tipY - l.size.height / 2f))
    }
}
