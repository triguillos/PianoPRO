package com.pianopro.core.game

import kotlin.math.abs
import kotlin.math.max

/**
 * Lienzo de píxeles gordos de los juegos: se dibuja aquí, en Kotlin puro, y la app solo lo agranda en la pantalla.
 * Así lo que se ve se puede comprobar en las pruebas, sin tablet. Colores 0xAARRGGBB; el 0 no pinta.
 */
class PixelCanvas(val width: Int, val height: Int) {
    val pixels = IntArray(width * height)

    fun px(x: Int, y: Int, c: Int) { if (c != 0 && x in 0 until width && y in 0 until height) pixels[y * width + x] = c }
    /** Pinta uno sí y uno no, como las sombras de los juegos antiguos. */
    fun shade(x: Int, y: Int, w: Int, h: Int, c: Int) { for (j in y until y + h) for (i in x until x + w) if ((i + j) and 1 == 0) px(i, j, c) }
    fun rect(x: Int, y: Int, w: Int, h: Int, c: Int) { for (j in max(0, y) until minOf(height, y + h)) for (i in max(0, x) until minOf(width, x + w)) px(i, j, c) }
    fun frame(x: Int, y: Int, w: Int, h: Int, c: Int) { rect(x, y, w, 1, c); rect(x, y + h - 1, w, 1, c); rect(x, y, 1, h, c); rect(x + w - 1, y, 1, h, c) }
    fun disc(cx: Int, cy: Int, r: Int, c: Int) { for (j in -r..r) for (i in -r..r) if (i * i + j * j <= r * r + r / 2) px(cx + i, cy + j, c) }
    fun line(x0: Int, y0: Int, x1: Int, y1: Int, c: Int, thick: Int = 1) {
        val n = max(1, max(abs(x1 - x0), abs(y1 - y0)))
        for (k in 0..n) rect(x0 + Math.round((x1 - x0) * k / n.toFloat()), y0 + Math.round((y1 - y0) * k / n.toFloat()), thick, thick, c)
    }

    /** Dibujo escrito con letras: cada una es un color de [palette] (el punto y el espacio, nada). */
    fun sprite(rows: List<String>, palette: Map<Char, Int>, x: Int, y: Int, flip: Boolean = false, scale: Int = 1) {
        val w = rows.maxOf { it.length }
        for ((j, r) in rows.withIndex()) for ((i, ch) in r.withIndex()) {
            val c = palette[ch] ?: continue
            val k = if (flip) w - 1 - i else i
            if (scale == 1) px(x + k, y + j, c) else rect(x + k * scale, y + j * scale, scale, scale, c)
        }
    }

    fun text(s: String, x: Int, y: Int, c: Int, scale: Int = 1, shadow: Int = 0) {
        if (shadow != 0) text(s, x + scale, y + scale, shadow, scale)
        var at = x
        for (ch in s) {
            val g = PixelFont.glyph(ch)
            for ((j, r) in g.withIndex()) for ((i, on) in r.withIndex()) if (on == '#') rect(at + i * scale, y + (j - 2) * scale, scale, scale, c)
            at += (g[0].length + 1) * scale
        }
    }
    fun textCentered(s: String, cx: Int, y: Int, c: Int, scale: Int = 1, shadow: Int = 0) = text(s, cx - textWidth(s, scale) / 2, y, c, scale, shadow)

    companion object {
        fun textWidth(s: String, scale: Int = 1) = max(0, s.sumOf { PixelFont.glyph(it)[0].length + 1 } - 1) * scale
    }
}

/** Color entre [a] (0) y [b] (1). */
internal fun mixColor(a: Int, b: Int, k: Double): Int {
    fun part(shift: Int): Int { val p = (a shr shift) and 255; val q = (b shr shift) and 255; return (p + (q - p) * k).toInt() shl shift }
    return (255 shl 24) or part(16) or part(8) or part(0)
}

/** Letra de los juegos, dibujada para la app: 7 puntos de alto y 2 más encima para las tildes. */
object PixelFont {
    private val raw = mapOf(
        'A' to ".###.|#...#|#...#|#####|#...#|#...#|#...#", 'B' to "####.|#...#|#...#|####.|#...#|#...#|####.",
        'C' to ".###.|#...#|#....|#....|#....|#...#|.###.", 'D' to "####.|#...#|#...#|#...#|#...#|#...#|####.",
        'E' to "#####|#....|#....|####.|#....|#....|#####", 'F' to "#####|#....|#....|####.|#....|#....|#....",
        'G' to ".###.|#...#|#....|#.###|#...#|#...#|.###.", 'H' to "#...#|#...#|#...#|#####|#...#|#...#|#...#",
        'I' to "###|.#.|.#.|.#.|.#.|.#.|###", 'J' to "..###|...#.|...#.|...#.|...#.|#..#.|.##..",
        'K' to "#...#|#..#.|#.#..|##...|#.#..|#..#.|#...#", 'L' to "#....|#....|#....|#....|#....|#....|#####",
        'M' to "#...#|##.##|#.#.#|#.#.#|#...#|#...#|#...#", 'N' to "#...#|##..#|#.#.#|#.#.#|#..##|#...#|#...#",
        'O' to ".###.|#...#|#...#|#...#|#...#|#...#|.###.", 'P' to "####.|#...#|#...#|####.|#....|#....|#....",
        'Q' to ".###.|#...#|#...#|#...#|#.#.#|#..#.|.##.#", 'R' to "####.|#...#|#...#|####.|#.#..|#..#.|#...#",
        'S' to ".####|#....|#....|.###.|....#|....#|####.", 'T' to "#####|..#..|..#..|..#..|..#..|..#..|..#..",
        'U' to "#...#|#...#|#...#|#...#|#...#|#...#|.###.", 'V' to "#...#|#...#|#...#|#...#|.#.#.|.#.#.|..#..",
        'W' to "#...#|#...#|#...#|#.#.#|#.#.#|##.##|#...#", 'X' to "#...#|#...#|.#.#.|..#..|.#.#.|#...#|#...#",
        'Y' to "#...#|#...#|.#.#.|..#..|..#..|..#..|..#..", 'Z' to "#####|....#|...#.|..#..|.#...|#....|#####",
        '0' to ".###.|#...#|#..##|#.#.#|##..#|#...#|.###.", '1' to ".#.|##.|.#.|.#.|.#.|.#.|###",
        '2' to ".###.|#...#|....#|..##.|.#...|#....|#####", '3' to ".###.|#...#|....#|..##.|....#|#...#|.###.",
        '4' to "...#.|..##.|.#.#.|#..#.|#####|...#.|...#.", '5' to "#####|#....|####.|....#|....#|#...#|.###.",
        '6' to ".###.|#....|#....|####.|#...#|#...#|.###.", '7' to "#####|....#|...#.|..#..|..#..|.#...|.#...",
        '8' to ".###.|#...#|#...#|.###.|#...#|#...#|.###.", '9' to ".###.|#...#|#...#|.####|....#|....#|.###.",
        'm' to ".....|.....|##.#.|#.#.#|#.#.#|#.#.#|#.#.#", 'a' to "....|....|.##.|...#|.###|#..#|.###", 'j' to "..#|...|..#|..#|..#|#.#|.#.",
        'b' to "#...|#...|###.|#..#|#..#|#..#|###.", '#' to ".#.#.|.#.#.|#####|.#.#.|#####|.#.#.|.#.#.",
        '(' to ".#|#.|#.|#.|#.|#.|.#", ')' to "#.|.#|.#|.#|.#|.#|#.", '.' to ".|.|.|.|.|.|#", '!' to "#|#|#|#|#|.|#", '¡' to "#|.|#|#|#|#|#",
        '?' to ".###.|#...#|....#|..##.|..#..|.....|..#..", '-' to "...|...|...|###|...|...|...", '/' to "...#|...#|..#.|..#.|.#..|#...|#...", ':' to ".|.|#|.|.|#|.", ' ' to "...|...|...|...|...|...|...",
    )
    private const val ACCENTED = "ÁÉÍÓÚ"
    private val glyphs: Map<Char, List<String>> = buildMap {
        for ((c, r) in raw) { val rows = r.split('|'); val e = ".".repeat(rows[0].length); put(c, listOf(e, e) + rows) }
        for ((i, c) in ACCENTED.withIndex()) {
            val rows = raw.getValue("AEIOU"[i]).split('|'); val w = rows[0].length
            put(c, listOf(".".repeat(w / 2 + 1) + "#" + ".".repeat(w - w / 2 - 2), ".".repeat(w / 2) + "#" + ".".repeat(w - w / 2 - 1)) + rows)
        }
        val n = raw.getValue('N').split('|'); put('Ñ', listOf(".###.", ".....") + n)
    }
    fun has(c: Char) = c in glyphs
    fun glyph(c: Char): List<String> = glyphs[c] ?: glyphs[c.uppercaseChar()] ?: glyphs.getValue('?')
}
