package com.pianopro.app.ui

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.res.ResourcesCompat
import com.pianopro.app.R
import com.pianopro.core.away.Fig
import com.pianopro.core.away.NoteNames
import com.pianopro.core.notation.SimpleNotation

private val INK = Color(0xFF14181F)
private val LINE = Color(0xFF6B7280)

/** Signos de la fuente musical (códigos SMuFL). */
private object G {
    const val CLEF_G = "\uE050"; const val CLEF_F = "\uE062"
    const val WHOLE = "\uE0A2"; const val HALF = "\uE0A3"; const val BLACK = "\uE0A4"
    const val FLAG8_UP = "\uE240"; const val FLAG8_DN = "\uE241"; const val FLAG16_UP = "\uE242"; const val FLAG16_DN = "\uE243"
    const val FLAT = "\uE260"; const val SHARP = "\uE262"; const val DOT = "\uE1E7"
    val REST = mapOf('w' to "\uE4E3", 'h' to "\uE4E4", 'q' to "\uE4E5", 'e' to "\uE4E6", 's' to "\uE4E7")
    const val ACC_AB = "\uE4A0"; const val ACC_BE = "\uE4A1"; const val STA_AB = "\uE4A2"; const val STA_BE = "\uE4A3"; const val TEN_AB = "\uE4A4"; const val TEN_BE = "\uE4A5"; const val FERMATA = "\uE4C0"
    fun digit(c: Char) = (0xE080 + (c - '0')).toChar().toString()
    fun dynamic(s: String) = s.map { when (it) { 'p' -> '\uE520'; 'm' -> '\uE521'; else -> '\uE522' } }.joinToString("")
}

/** Un signo colocado: posición horizontal en «espacios» de pentagrama desde el principio del dibujo. */
private class Placed(val sym: Fig.Symbol, val x: Float, val beat: Double, val noteIndex: Int, val accW: Float)

/** Todo lo que no cambia con el tamaño: anchos (en espacios) y hasta dónde sube y baja lo escrito. */
private class StaffLayout(val fig: Fig.Staff) {
    /** Escalón de la línea de arriba. */
    val top = if (fig.clef == 'b') NoteNames.step("A3") else NoteNames.step("F5")
    val keyN = Math.abs(fig.fifths)
    val clefW = if (fig.clef == 'n') 0.6f else 3.4f
    val keyW = if (keyN > 0) keyN * 1.0f + 0.6f else 0f
    val meterW = if (fig.meter != null) 2.6f else 0f
    val placed: List<Placed>
    val width: Float
    init {
        var x = clefW + keyW + meterW + 0.6f
        var beat = 0.0; var n = 0
        val out = mutableListOf<Placed>()
        for (s in fig.symbols) {
            val acc = if (s is Fig.Symbol.Note && s.names.any { it.length > 2 }) 1.2f else 0f
            x += acc
            out += Placed(s, x, beat, if (s is Fig.Symbol.Note) n++ else -1, acc)
            x += when (s) { Fig.Symbol.Bar -> 1.3f; else -> 1.9f + 1.7f * Math.sqrt(s.beats).toFloat() }
            beat += s.beats
        }
        placed = out
        width = maxOf(x + 0.4f, 8f)
    }
    fun steps(n: Fig.Symbol.Note) = n.names.map { NoteNames.step(it) }
    fun stemUp(n: Fig.Symbol.Note): Boolean = when {
        'U' in n.marks -> true; 'D' in n.marks -> false; fig.clef == 'n' -> true
        else -> steps(n).average() < top - 4
    }
    private val notes = fig.symbols.filterIsInstance<Fig.Symbol.Note>()
    /** Espacios que hay que dejar por encima y por debajo de las cinco líneas. */
    val above: Float = maxOf(if (fig.clef == 'n') 1.6f else 2.2f, notes.maxOfOrNull { n -> (steps(n).max() - top) / 2f + (if (n.code != 'w' && stemUp(n)) 3.7f else 0.8f) + (if (n.marks.any { it in "^>_f" }) 1.6f else 0f) } ?: 0f)
    val below: Float = maxOf(if (fig.clef == 'n') 0f else 2.0f, notes.maxOfOrNull { n -> (top - 8 - steps(n).min()) / 2f + (if (n.code != 'w' && !stemUp(n)) 3.7f else 0.8f) + (if (n.marks.any { it in "^>_" }) 1.4f else 0f) } ?: 0f)
}

/**
 * Pentagrama dibujado a mano (sin la partitura completa, que tarda en cargar): para preguntas de una o pocas notas.
 * [noteColors] colorea cada nota por su orden (los silencios no cuentan); [space] es la distancia entre líneas, que se encoge si no cabe.
 */
@Composable
fun StaffView(fig: Fig.Staff, modifier: Modifier = Modifier, space: Dp = 14.dp, noteColors: Map<Int, Color> = emptyMap(), center: Boolean = true) {
    val ctx = LocalContext.current
    val font = remember { ResourcesCompat.getFont(ctx, R.font.pianopro_musica) ?: Typeface.DEFAULT }
    val lay = remember(fig) { StaffLayout(fig) }
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val maxPx = constraints.maxWidth.toFloat()
        val spPx = with(LocalDensity.current) { minOf(space.toPx(), maxPx / lay.width) }
        val h = with(LocalDensity.current) { ((lay.above + 4f + lay.below) * spPx).toDp() }
        Canvas(Modifier.fillMaxWidth().height(h)) {
            drawStaff(lay, spPx, if (center) (size.width - lay.width * spPx) / 2 else 0f, lay.above * spPx, font, noteColors)
        }
    }
}

private fun DrawScope.drawStaff(l: StaffLayout, sp: Float, x0: Float, y0: Float, font: Typeface, colors: Map<Int, Color>) {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = font; textSize = 4 * sp }
    fun glyph(g: String, x: Float, y: Float, c: Color = INK, scale: Float = 1f) = drawIntoCanvas {
        paint.color = c.toArgb(); paint.textSize = 4 * sp * scale; it.nativeCanvas.drawText(g, x0 + x * sp, y, paint)
    }
    fun y(step: Int) = y0 + (l.top - step) * sp / 2
    val f = l.fig
    val thin = maxOf(1.2f, sp * 0.12f)
    val right = x0 + l.width * sp
    val mid = y0 + 2 * sp
    if (f.clef == 'n') drawLine(LINE, Offset(x0, mid), Offset(right, mid), thin)
    else for (i in 0..4) drawLine(LINE, Offset(x0, y0 + i * sp), Offset(right, y0 + i * sp), thin)
    fun bar(x: Float, w: Float = thin * 1.2f) = if (f.clef == 'n') drawLine(INK, Offset(x, mid - 1.2f * sp), Offset(x, mid + 1.2f * sp), w) else drawLine(INK, Offset(x, y0), Offset(x, y0 + 4 * sp), w)
    bar(right - thin)
    when (f.clef) { 't' -> glyph(G.CLEF_G, 0.5f, y(NoteNames.step("G4"))); 'b' -> glyph(G.CLEF_F, 0.5f, y(NoteNames.step("F3"))) }
    if (l.keyN > 0) {
        val names = if (f.fifths > 0) listOf("F5", "C5", "G5", "D5", "A4", "E5", "B4") else listOf("B4", "E5", "A4", "D5", "G4", "C5", "F4")
        names.take(l.keyN).forEachIndexed { i, n -> glyph(if (f.fifths > 0) G.SHARP else G.FLAT, l.clefW + i * 1.0f, y(NoteNames.step(n) - if (f.clef == 'b') 14 else 0)) }
    }
    f.meter?.let { m ->
        val (a, b) = m.split('/')
        glyph(G.digit(a[0]), l.clefW + l.keyW, mid - sp); glyph(G.digit(b[0]), l.clefW + l.keyW, mid + sp)
    }

    // Corcheas y semicorcheas del mismo pulso: unidas por una barra
    val groups = mutableListOf<MutableList<Placed>>()
    for (p in l.placed) {
        val n = p.sym as? Fig.Symbol.Note
        val prev = groups.lastOrNull()?.lastOrNull()
        val joins = n != null && n.code in "es" && prev != null && (prev.sym as Fig.Symbol.Note).code in "es" && l.placed.indexOf(prev) == l.placed.indexOf(p) - 1 && Math.floor(prev.beat + 1e-6) == Math.floor(p.beat + 1e-6)
        if (joins) groups.last() += p else if (n != null) groups += mutableListOf(p)
    }
    val headW = 1.18f
    for (g in groups) {
        val beamed = g.size > 1
        val up = if (beamed) (if (f.clef == 'n') true else g.flatMap { l.steps(it.sym as Fig.Symbol.Note) }.average() < l.top - 4) else l.stemUp(g[0].sym as Fig.Symbol.Note)
        val beamY = if (!beamed) 0f else g.map { p -> l.steps(p.sym as Fig.Symbol.Note).let { s -> if (up) y(s.max()) - 3.4f * sp else y(s.min()) + 3.4f * sp } }.let { if (up) it.min() else it.max() }
        for (p in g) {
            val n = p.sym as Fig.Symbol.Note
            val c = colors[p.noteIndex] ?: INK
            val steps = l.steps(n)
            // Líneas adicionales
            if (f.clef != 'n') {
                val lw = if (n.code == 'w') 1.69f else headW
                for (s in (l.top + 2)..steps.max() step 2) drawLine(LINE, Offset(x0 + (p.x - 0.4f) * sp, y(s)), Offset(x0 + (p.x + lw + 0.4f) * sp, y(s)), thin * 1.2f)
                for (s in (l.top - 10) downTo steps.min() step 2) drawLine(LINE, Offset(x0 + (p.x - 0.4f) * sp, y(s)), Offset(x0 + (p.x + lw + 0.4f) * sp, y(s)), thin * 1.2f)
            }
            n.names.forEachIndexed { i, name ->
                glyph(when (n.code) { 'w' -> G.WHOLE; 'h' -> G.HALF; else -> G.BLACK }, p.x, y(steps[i]), c)
                if (name.length > 2) glyph(if (name[1] == '#') G.SHARP else G.FLAT, p.x - 1.25f, y(steps[i]), c)
                if (n.dotted) glyph(G.DOT, p.x + (if (n.code == 'w') 1.69f else headW) + 0.35f, y(if ((l.top - steps[i]) % 2 == 0) steps[i] + 1 else steps[i]), c)
            }
            val stemX = x0 + (if (up) p.x + headW else p.x) * sp + (if (up) -thin / 2 else thin / 2)
            if (n.code != 'w') {
                val from = if (up) y(steps.min()) - 0.16f * sp else y(steps.max()) + 0.16f * sp
                val tip = if (beamed) beamY else if (up) y(steps.max()) - 3.5f * sp else y(steps.min()) + 3.5f * sp
                drawLine(c, Offset(stemX, from), Offset(stemX, tip), thin)
                if (!beamed && n.code == 'e') glyph(if (up) G.FLAG8_UP else G.FLAG8_DN, (stemX - x0) / sp - 0.06f, tip, c)
                if (!beamed && n.code == 's') glyph(if (up) G.FLAG16_UP else G.FLAG16_DN, (stemX - x0) / sp - 0.06f, tip, c)
            }
            // Articulaciones: al otro lado de la plica
            val above = !up || n.code == 'w'
            val artY = if (above) y(steps.max()) - 1.0f * sp else y(steps.min()) + 1.0f * sp
            val cx = p.x + headW / 2
            when {
                '^' in n.marks -> glyph(if (above) G.STA_AB else G.STA_BE, cx - 0.17f, artY, c)
                '>' in n.marks -> glyph(if (above) G.ACC_AB else G.ACC_BE, cx - 0.68f, artY, c)
                '_' in n.marks -> glyph(if (above) G.TEN_AB else G.TEN_BE, cx - 0.68f, artY, c)
            }
            if ('f' in n.marks) glyph(G.FERMATA, p.x + 0.84f - 1.21f, minOf(y0, y(steps.max())) - 0.8f * sp, c)
            if ('~' in n.marks) l.placed.getOrNull(l.placed.indexOf(p) + 1)?.let { nx ->
                val ya = if (up) y(steps.min()) + 0.8f * sp else y(steps.max()) - 0.8f * sp
                val b = if (up) 1.1f * sp else -1.1f * sp
                val xa = x0 + (p.x + headW * 0.7f) * sp; val xb = x0 + (nx.x + headW * 0.3f) * sp
                drawPath(Path().apply { moveTo(xa, ya); quadraticTo((xa + xb) / 2, ya + b, xb, ya) }, INK, style = Stroke(thin * 1.6f))
            }
        }
        if (beamed) {
            val dir = if (up) 1f else -1f
            fun sx(p: Placed) = x0 + (if (up) p.x + headW else p.x) * sp
            fun beam(a: Float, b: Float, level: Int) {
                val yy = beamY + dir * level * 0.78f * sp
                drawRect(INK, Offset(minOf(a, b) - thin / 2, if (up) yy else yy - 0.5f * sp), Size(Math.abs(b - a) + thin, 0.5f * sp))
            }
            beam(sx(g.first()), sx(g.last()), 0)
            fun isS(p: Placed) = (p.sym as Fig.Symbol.Note).code == 's'
            for (i in g.indices) if (isS(g[i])) {
                if (i + 1 < g.size && isS(g[i + 1])) beam(sx(g[i]), sx(g[i + 1]), 1)
                else if (i == 0 || !isS(g[i - 1])) beam(sx(g[i]), sx(g[i]) + (if (i > 0) -1 else 1) * 0.9f * sp, 1)
            }
        }
    }
    for (p in l.placed) when (val s = p.sym) {
        Fig.Symbol.Bar -> bar(x0 + (p.x + 0.1f) * sp)
        is Fig.Symbol.Rest -> {
            glyph(G.REST.getValue(s.code), p.x, if (s.code == 'w' && f.clef != 'n') mid - sp else mid)
            if (s.dotted) glyph(G.DOT, p.x + 1.5f, mid - sp / 2)
        }
        else -> {}
    }
}

/** Un matiz («pp», «mf»…) o un regulador, en grande. */
@Composable
fun DynamicView(fig: Fig, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val font = remember { ResourcesCompat.getFont(ctx, R.font.pianopro_musica) ?: Typeface.DEFAULT }
    Canvas(modifier.fillMaxWidth().height(90.dp)) {
        when (fig) {
            is Fig.Dynamic -> drawIntoCanvas {
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = font; textSize = 72.dp.toPx(); textAlign = Paint.Align.CENTER; color = INK.toArgb() }
                it.nativeCanvas.drawText(G.dynamic(fig.text), size.width / 2, size.height * 0.68f, p)
            }
            is Fig.Hairpin -> {
                val w = minOf(size.width * 0.6f, 260.dp.toPx()); val a = (size.width - w) / 2; val b = a + w; val m = size.height / 2; val o = 16.dp.toPx()
                val (tip, open) = if (fig.opens) a to b else b to a
                drawLine(INK, Offset(tip, m), Offset(open, m - o), 2.5.dp.toPx()); drawLine(INK, Offset(tip, m), Offset(open, m + o), 2.5.dp.toPx())
            }
            else -> {}
        }
    }
}

/** El dibujo que toque para una pregunta. */
@Composable
fun FigView(fig: Fig, modifier: Modifier = Modifier) = when (fig) {
    is Fig.Staff -> StaffView(fig, modifier, space = 15.dp)
    is Fig.Keys -> KeyboardView(fig.from, fig.to, modifier, heightDp = 120, marks = fig.marked.associateWith { Color(0xFF1E88E5) })
    else -> DynamicView(fig, modifier)
}

/** Altura MIDI de un nombre escrito, para no repetir la conversión en las pantallas. */
fun pitchOfName(name: String): Int = SimpleNotation.pitchOf(name)
