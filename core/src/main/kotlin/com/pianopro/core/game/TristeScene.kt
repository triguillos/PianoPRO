package com.pianopro.core.game

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.sin

/** Dibuja «Triste»: el patio donde caen los trozos de escala y, al lado, Zinno con su nubarrón, que mengua con cada fila. */
class TristeScene(private val run: TristeRun) : GameScene {
    private val canvas = PixelCanvas(GameScene.WIDTH, GameScene.HEIGHT)
    private val scale = run.level.scale
    private val n = scale.steps.size
    private val cell = if (n == 8) 26 else 40
    private val names = scale.noteNames.map { it.uppercase().replace('♯', '#').replace("♭", "b") }
    private val black = scale.steps.map { (scale.tonic + it) % 12 in setOf(1, 3, 6, 8, 10) }

    override fun draw(): PixelCanvas {
        val c = canvas; val b = run.beat
        sky(c, b); well(c, b); board(c, b); street(c, b)
        return c
    }

    private fun sky(c: PixelCanvas, b: Double) {
        val m = run.mood
        for (y in 0 until GameScene.HEIGHT) { val k = floor(y / 239.0 * 12) / 12; c.rect(0, y, GameScene.WIDTH, 1, mixColor(mixColor(0xFF27304A.toInt(), 0xFF3F79C4.toInt(), m), mixColor(0xFF4F5A78.toInt(), 0xFFBFE6F5.toInt(), m), k)) }
        // El mismo barrio de siempre, al fondo
        for ((k, h) in listOf(84, 60, 98, 72, 90, 66).withIndex()) { val x = 236 + k * 28; c.rect(x, 226 - h, 29, h, mixColor(if (k % 2 == 0) 0xFF333B58.toInt() else 0xFF3B4465.toInt(), if (k % 2 == 0) 0xFFD9B98A.toInt() else 0xFFE3C79B.toInt(), m)); for (j in 0 until h / 14) for (i in 0..2) c.rect(x + 4 + i * 8, 232 - h + j * 14, 4, 6, if ((i * 7 + j * 5 + k * 3) % 4 == 0) 0xFFFFD98A.toInt() else mixColor(0xFF242B44.toInt(), 0xFF7F9DB8.toInt(), m)) }
    }

    private fun well(c: PixelCanvas, b: Double) {
        val w = n * cell
        c.rect(X0 - 6, 4, w + 12, 232, 0xFF8C4A38.toInt()); for (y in 4 until 236 step 6) { c.rect(X0 - 6, y, 6, 1, 0xFF6C3528.toInt()); c.rect(X0 + w, y, 6, 1, 0xFF6C3528.toInt()) }
        c.rect(X0, 4, w, FLOOR - 4, 0xFF141229.toInt()); for (i in 1 until n) c.rect(X0 + i * cell, 4, 1, FLOOR - 4, 0xFF201D3E.toInt())
        // Hasta donde puede llegar la pila
        val top = FLOOR - TristeRun.LIMIT * ROW; for (x in X0 until X0 + w step 8) c.rect(x, top, 4, 1, 0xFFB8475A.toInt())
        for ((r, cols) in run.broken.withIndex()) for (i in 0 until n) if (i in cols) block(c, i, FLOOR - (r + 1) * ROW, 0xFF6B6F86.toInt(), null) else c.shade(X0 + i * cell + 1, FLOOR - (r + 1) * ROW + 1, cell - 2, ROW - 2, 0xFF3A2438.toInt())
        // La fila que se fue
        val age = b - run.clearAt
        if (age in 0.0..1.0) { val y = FLOOR - (run.broken.size + 1) * ROW; val k = ((1 - age) * w / 2).toInt(); c.rect(X0 + w / 2 - k, y + 2, 2 * k, ROW - 4, if (age < 0.25) -1 else 0xFFFFD34D.toInt()) }
        val base = FLOOR - (run.broken.size + 1) * ROW
        val active = if (run.won) null else run.playing
        for (p in run.pieces) {
            if (b < p.from - 0.001 && p.solved == null && p !== active) break
            val row = run.pieces.filter { it.row == p.row }
            if (b >= row.last().land && row.last().solved != null || row.last().hit) continue
            if (p.hit) {
                val t = b - p.until; if (t < 1.2) for (i in p.cols) block(c, i, base + (t * t * 90).toInt(), 0xFF6B6F86.toInt(), null, clip = true)
                continue
            }
            val falls = ((b - p.from) / (p.until - p.from)).coerceIn(0.0, 1.0)
            val solved = p.solved
            val y = if (solved == null) TOP + ((base - TOP) * falls).toInt() else {
                val u = ((maxOf(solved, p.from) - p.from) / (p.until - p.from)).coerceIn(0.0, 1.0); val k = ((b - maxOf(solved, p.from)) / (p.land - maxOf(solved, p.from)).coerceAtLeast(0.1)).coerceIn(0.0, 1.0)
                (TOP + (base - TOP) * u + (base - TOP) * (1 - u) * k * k).toInt()
            }
            val col = COLORS[(p.row * 2 + p.index) % COLORS.size]
            for ((k, i) in p.cols.withIndex()) block(c, i, y, if (solved != null || k < p.done) 0xFF4CC878.toInt() else col, i, next = solved == null && k == p.done && p === active)
            if (solved == null) arrow(c, p, y, b)
        }
        // Las teclas de abajo: a qué nota corresponde cada columna
        val want = active?.let { it.cols.getOrNull(it.done) }
        for (i in 0 until n) {
            val x = X0 + i * cell; val dark = black[i]
            c.rect(x, FLOOR, cell, 30, 0xFF3A2A3E.toInt()); c.rect(x + 1, FLOOR + 1, cell - 2, 28, if (i == want) 0xFFFFD34D.toInt() else if (dark) 0xFF25232F.toInt() else 0xFFF6F1E4.toInt())
            c.textCentered(names[i], x + cell / 2, FLOOR + 14, if (dark && i != want) -1 else 0xFF241B33.toInt())
        }
    }

    /** Un bloque de una columna; con [col], los dedos que la tocan. */
    private fun block(c: PixelCanvas, i: Int, y: Int, color: Int, col: Int?, next: Boolean = false, clip: Boolean = false) {
        val x = X0 + i * cell; val h = if (clip) minOf(ROW, FLOOR - y) else ROW
        if (h <= 0) return
        c.rect(x, y, cell, h, mixColor(color, 0xFF000000.toInt(), 0.45)); c.rect(x + 1, y + 1, cell - 2, h - 2, color)
        c.rect(x + 1, y + 1, cell - 2, 2, mixColor(color, -1, 0.5)); if (h == ROW) c.rect(x + 2, y + ROW - 4, cell - 4, 2, mixColor(color, 0xFF000000.toInt(), 0.2))
        if (next) c.frame(x, y, cell, ROW, -1)
        if (col == null) return
        val f = when (run.hand) { ScaleHand.DERECHA -> "${scale.fingersRight[col]}"; ScaleHand.IZQUIERDA -> "${scale.fingersLeft[col]}"; ScaleHand.DOS -> "${scale.fingersLeft[col]} ${scale.fingersRight[col]}" }
        c.textCentered(f, x + cell / 2, y + 7, 0xFF1A1530.toInt())
    }

    /** Hacia dónde se toca el trozo. */
    private fun arrow(c: PixelCanvas, p: TristeRun.Piece, y: Int, b: Double) {
        val w = p.cols.size * cell - 12; val x = X0 + p.cols.min() * cell + 6; val col = 0xFFFFF3C9.toInt(); val run = ((b * 0.5) % 1.0)
        c.rect(x, y - 5, w, 1, 0xFF6E6AA0.toInt())
        val tip = if (p.up) x + (w * run).toInt() else x + w - (w * run).toInt(); val d = if (p.up) -1 else 1
        for (k in 0..3) c.rect(tip + d * k, y - 5 - k, 1, 1 + 2 * k, col)
    }

    private fun board(c: PixelCanvas, b: Double) {
        val gold = 0xFFFFD34D.toInt(); val green = 0xFF5BE08A.toInt(); val red = 0xFFFF6B6B.toInt(); val soft = 0xFFB9B4DA.toInt()
        val now = if (run.won) null else run.playing ?: run.now
        val bad = b - run.hitAt < 1.5; val slip = b - run.slipAt < 1; val good = now?.solved != null
        c.rect(BX, 6, BW, 92, 0xFF0C0A18.toInt()); c.rect(BX + 1, 7, BW - 2, 90, if (good) green else if (bad) red else gold); c.rect(BX + 3, 9, BW - 6, 86, 0xFF17142B.toInt())
        val cx = BX + BW / 2; val name = scale.name.uppercase()
        c.textCentered("PANTALLA ${run.level.number}", cx, 14, soft)
        c.textCentered(name, cx, 29, -1, if (PixelCanvas.textWidth(name, 2) <= BW - 10) 2 else 1)
        if (now == null || run.state == TristeRun.State.PERDIDA) { c.textCentered(when (run.state) { TristeRun.State.GANADA -> "¡YA NO ESTÁ TRISTE!"; TristeRun.State.PERDIDA -> "¡UY! CASI"; else -> "¡ANÍMALO!" }, cx, 58, gold); return }
        val what = if (now.up) "SUBE" else "BAJA"
        c.textCentered(if (good) "¡ENCAJA!" else if (slip) "ESA NO ES" else "$what: DE ${names[now.cols.first()]} A ${names[now.cols.last()]}", cx, 51, if (good) green else if (slip) red else gold)
        val left = if (good || b < now.from) 1.0 else 1 - (b - now.from) / (now.until - now.from)
        c.rect(BX + 8, 65, BW - 16, 6, 0xFF2E2950.toInt()); c.rect(BX + 8, 65, ((BW - 16) * left.coerceIn(0.0, 1.0)).toInt(), 6, if (left < 0.3) red else gold)
        c.textCentered("FILAS: ${run.cleared} DE ${run.level.rows}", cx, 80, -1)
    }

    private fun street(c: PixelCanvas, b: Double) {
        val m = run.mood; val t = b - run.end
        c.rect(X0 + n * cell + 6, GROUND, 400, 14, 0xFF6A5A78.toInt()); c.rect(X0 + n * cell + 6, GROUND, 400, 2, 0xFF9A88A6.toInt())
        // El sol va asomando
        if (m > 0.5) { val y = 134 - ((m - 0.5) * 30).toInt(); c.disc(368, y, 9, 0xFFFFE08A.toInt()); for (k in 0..7) { val a = k * PI / 4 + b * 0.1; c.line(368 + (Math.cos(a) * 12).toInt(), y + (sin(a) * 12).toInt(), 368 + (Math.cos(a) * 15).toInt(), y + (sin(a) * 15).toInt(), 0xFFFFE08A.toInt()) } }
        val bob = if (run.won) (abs(sin(b * PI)) * 5).toInt() else (abs(sin(b * PI / 2)) * 1.2).toInt()
        ZinnoSprites.zinno(c, ZX, GROUND - bob, run.won)
        if (run.won) {
            // Viene Zinna, y Hathor no para
            val x = (400 - t * 18).toInt().coerceAtLeast(ZX + 36); ZinnoSprites.zinna(c, x, GROUND, x == ZX + 36, flip = true)
            for (k in 0..2) c.sprite(listOf(".r.r.", "rrrrr", "rrrrr", ".rrr.", "..r.."), mapOf('r' to 0xFFFF5D7A.toInt()), ZX + 14 + k * 8, GROUND - 52 - ((t * 7 + k * 9) % 26).toInt())
        } else if (m < 0.75) for (s in listOf(-4, 4)) { val k = (b * 0.8 + s) % 1.0; val y = GROUND - 32 + (Math.floorMod((k * 100).toInt(), 100) / 7); c.rect(ZX + s, y, 2, 3, 0xFF8FD4FF.toInt()) }
        val hop = if (run.won || b - run.clearAt < 2) (abs(sin(b * PI)) * 7).toInt() else 0
        ZinnoSprites.hathor(c, 262, GROUND - hop, if (hop > 2) ZinnoSprites.DogPose.JUMP else ZinnoSprites.DogPose.SIT, b / 2)
        cloud(c, b, if (run.won) 0.0 else 1 - m)
    }

    /** El nubarrón, encima de Zinno: más pequeño y más claro cuantas más filas. */
    private fun cloud(c: PixelCanvas, b: Double, size: Double) {
        if (size < 0.05) return
        val x = ZX + (sin(b * PI / 8) * 3).toInt(); val y = 136; val col = mixColor(0xFFDDE4F0.toInt(), 0xFF5D6580.toInt(), size); val low = mixColor(col, 0xFF000000.toInt(), 0.2)
        fun s(v: Int) = (v * (0.35 + 0.65 * size)).toInt()
        for ((c2, dy) in listOf(low to 2, col to 0)) { c.disc(x, y + dy, s(13), c2); c.disc(x - s(16), y + s(3) + dy, s(9), c2); c.disc(x + s(16), y + s(4) + dy, s(9), c2) }
        val drops = (size * 14).toInt(); val h = GROUND - 44 - y - s(13)
        for (k in 0 until drops) { val u = ((b * 0.9 + k * 0.37) % 1.0); c.rect(x - s(22) + (k * 17) % (2 * s(22) + 1), y + s(13) + (u * (h + 40)).toInt(), 1, 3, 0xFF9CC9EE.toInt()) }
    }

    private companion object {
        const val X0 = 14; const val TOP = 14; const val FLOOR = 204; const val ROW = 22; const val GROUND = 226
        const val BX = 238; const val BW = 156; const val ZX = 312
        val COLORS = listOf(0xFFF2B441.toInt(), 0xFF5FB4E8.toInt(), 0xFFE97F9B.toInt(), 0xFFB59AEC.toInt(), 0xFFF08A4B.toInt())
    }
}
