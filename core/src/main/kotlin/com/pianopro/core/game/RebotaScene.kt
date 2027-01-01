package com.pianopro.core.game

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

/** Dibuja «Rebota, Zinna»: el patio con sus cinco teclas, Zinna con el cojín, la pelota y el muro; al lado, Zinno detrás de los ladrillos que quedan. */
class RebotaScene(private val run: RebotaRun) : GameScene {
    private val canvas = PixelCanvas(GameScene.WIDTH, GameScene.HEIGHT)
    private val scale = run.place.scale; private val step = run.level.step
    private val names = scale.noteNames.map { it.uppercase().replace('♯', '#').replace("♭", "b") }
    private val beats = run.beats

    /** Un ladrillo de una tanda: en qué columna está (dos por tecla), a qué altura, y qué rebote lo rompe. */
    private class Brick(val beat: RebotaRun.Bounce, val col: Int, val y: Int)
    private val walls: List<List<Brick>> = (0 until run.level.phrases).map { f ->
        val here = beats.filter { it.phrase == f }
        val cols = here.mapIndexed { i, b -> b to (b.x + (here.getOrNull(i + 1) ?: b).x).roundToInt() }.groupBy({ it.second }, { it.first })
        cols.flatMap { (c, bs) -> bs.mapIndexed { k, b -> Brick(b, c, WALL + (bs.size - 1 - k) * BH) } }
    }
    private val brickOf = walls.flatten().associateBy { it.beat.index }
    private fun lx(lane: Double) = (X0 + LANE * (lane + 0.5)).toInt()

    override fun draw(): PixelCanvas {
        val c = canvas; val b = run.beat
        yard(c, b); wall(c, b); zinna(c, b); ball(c, b); keys(c, b); board(c, b); window(c, b)
        return c
    }

    private fun yard(c: PixelCanvas, b: Double) {
        for (y in 0 until GameScene.HEIGHT) c.rect(0, y, GameScene.WIDTH, 1, mixColor(0xFF2D2A5E.toInt(), 0xFFE58B73.toInt(), (y / 16) / 15.0))
        for (k in 0 until 30) c.px((k * 83 + 17) % 400, (k * 37 + 5) % 90, 0xFFD9CCF0.toInt())
        for ((k, h) in listOf(52, 76, 60, 88, 66, 80, 56, 70).withIndex()) { val x = k * 34; c.rect(x, 209 - h, 35, h, if (k % 2 == 0) 0xFF5A3F70.toInt() else 0xFF68487C.toInt()); for (j in 0 until h / 14) for (i in 0..2) c.rect(x + 5 + i * 10, 214 - h + j * 14, 4, 6, if ((i * 7 + j * 5 + k * 3) % 4 == 0) 0xFFFFD98A.toInt() else 0xFF4A335E.toInt()) }
        // El sitio al que va la pelota
        val t = run.target; if (t != null && t.at - b < 2.5) for (l in t.lanes) c.shade(X0 + l * LANE + 4, 70, LANE - 8, 139, 0xFFFFE9A8.toInt())
        for (x in listOf(X0 - 6, X0 + 5 * LANE)) { c.rect(x, 0, 6, 209, 0xFF8C4A38.toInt()); for (y in 0 until 209 step 7) c.rect(x, y, 6, 1, 0xFF6C3528.toInt()) }
    }

    private fun wall(c: PixelCanvas, b: Double) {
        val f = run.target?.phrase ?: (run.level.phrases - 1); val start = BeatRun.INTRO + f * BeatRun.PHRASE
        // Lo que quedaba del trozo anterior se cae; el nuevo baja
        if (f > 0) { val age = b - (start - 2); if (age < 1.5) for (k in walls[f - 1]) if (k.beat.solved == null || b < k.beat.at + 0.5 * step) brick(c, k, if (age < 0) 0 else (age * age * 100).toInt(), k.beat.hit) else burst(c, k, b) }
        val slide = ((start - 1 - b) * 60).coerceAtLeast(0.0).toInt()
        val next = run.target
        for (k in walls[f]) {
            val s = k.beat.solved
            if (s != null && b >= maxOf(s, k.beat.at) + 0.5 * step) { burst(c, k, b); continue }
            if (k.y - slide > -BH) brick(c, k, -slide, k.beat.hit, k.beat.index == (next?.index ?: -9) - 1 && !k.beat.hit)
        }
    }
    private fun brick(c: PixelCanvas, k: Brick, dy: Int, gray: Boolean, aim: Boolean = false) {
        val x = lx(k.col / 2.0) - 12; val y = k.y + dy; if (y > 200) return
        val col = if (gray) 0xFF8F8A9E.toInt() else COLORS[(k.col + k.beat.phrase) % COLORS.size]
        c.rect(x, y, 24, BH, 0xFF231B38.toInt()); c.rect(x + 1, y + 1, 22, BH - 2, col); c.rect(x + 1, y + 1, 22, 2, mixColor(col, -1, 0.5)); if (aim) c.frame(x, y, 24, BH, -1)
    }
    private fun burst(c: PixelCanvas, k: Brick, b: Double) {
        val age = b - k.beat.at - 0.5 * step; if (age !in 0.0..0.8) return
        val col = COLORS[(k.col + k.beat.phrase) % COLORS.size]
        for (i in 0..5) c.rect(lx(k.col / 2.0) + ((i - 2.5) * 14 * age).toInt(), k.y + 5 + ((i % 3) * 4 + age * age * 70 - age * 18).toInt(), 4, 3, col)
    }

    private fun ball(c: PixelCanvas, b: Double) {
        if (run.state == BeatRun.State.PERDIDA) return
        val i = beats.indexOfLast { it.at <= b }; val cur = beats.getOrNull(i); val next = beats.getOrNull(i + 1)
        var x: Double; var y: Double
        val bounced = cur != null && (cur.solved != null)
        if (cur != null && !cur.judged) { x = cur.x; y = PAD + 16 * ((b - cur.at) / run.window).coerceIn(0.0, 1.0) }                      // Todavía llega a tiempo
        else if (bounced && next != null && !next.first) {
            val u = (b - cur!!.at) / (next.at - cur.at); val top = brickOf.getValue(cur.index).y + BH + 3
            x = cur.x + (next.x - cur.x) * u; y = PAD - (PAD - top) * 4 * u * (1 - u)
        } else if (bounced && b - cur!!.at < 0.8) { val u = (b - cur.at) / 0.8; x = cur.x; y = PAD - (PAD + 10) * u }                      // La última de la tanda sale por arriba
        else {
            if (next == null) return
            // Una pelota nueva
            val from = if (cur != null && !next.first) cur.at + run.window else next.at - 1.2
            if (b < from) return
            val u = (b - from) / (next.at - from); x = next.x; y = -8 + (PAD + 8) * u * u
        }
        val px = lx(x); val py = y.toInt() - 4
        c.disc(px, py, 5, 0xFF231B38.toInt()); c.disc(px, py, 4, 0xFFD7F04A.toInt()); val turn = (b * 3).toInt() % 2; for (k in -3..3) c.px(px + k, py + (if (turn == 0) k else -k) / 2, -1)
    }

    private fun zinna(c: PixelCanvas, b: Double) {
        val last = beats.lastOrNull { it.solved != null }; val before = last?.let { l -> beats.lastOrNull { it.solved != null && it.index < l.index } }
        val t = run.target
        // En los respiros se va colocando
        val here = if (last == null) 2.0 else last.x; val from = before?.x ?: 2.0
        val u = if (last == null) 1.0 else ((b - last.solved!!) / 0.12).coerceIn(0.0, 1.0)
        val x = lx(from + (here - from) * u); val hit = last != null && b - last.solved!! < 0.18
        val hop = if (run.won) (abs(sin(b * PI)) * 5).toInt() else 0
        ZinnoSprites.zinna(c, x, KEYS - hop, true)
        val w = if (last != null && last.lanes.size > 1) ((last.lanes.last() - last.lanes.first()) * LANE + 30) else 34; val y = PAD + (if (hit) 2 else 0) - hop
        val col = if (b - run.looseAt < 0.8 || b - run.slipAt < 0.5) 0xFFFF6B6B.toInt() else 0xFFE84A7F.toInt()
        c.rect(x - w / 2, y, w, 6, 0xFF231B38.toInt()); c.rect(x - w / 2 + 1, y + 1, w - 2, 4, col); c.rect(x - w / 2 + 2, y + 1, w - 4, 1, 0xFFFFB3CB.toInt())
        if (t != null && b - run.looseAt < 1.2 && run.hold != null) c.textCentered("¡NO SUELTES EL ${names[run.hold]}!", lx(2.0), 120, -1, shadow = 0xFFB3202F.toInt())
        else if (b - run.slipAt < 0.7) c.textCentered("¡ESA NO!", lx(2.0), 120, -1, shadow = 0xFFB3202F.toInt())
    }

    private fun keys(c: PixelCanvas, b: Double) {
        val t = run.target?.takeIf { it.at - b < 2.5 }
        for (i in 0..4) {
            val x = X0 + i * LANE; val dark = (scale.tonic + scale.steps[i]) % 12 in setOf(1, 3, 6, 8, 10); val want = t != null && i in t.lanes; val hold = i == run.hold
            c.rect(x, KEYS, LANE, 31, 0xFF231B38.toInt()); c.rect(x + 1, KEYS + 1, LANE - 2, 29, if (hold) 0xFF6FD3E8.toInt() else if (want) 0xFFFFD34D.toInt() else if (dark) 0xFF2C2838.toInt() else 0xFFF6F1E4.toInt())
            val ink = if (dark && !want && !hold) -1 else 0xFF241B33.toInt()
            val f = scale.keys(listOf(i), run.hand).values.joinToString(" ")
            if (hold) { c.textCentered("${names[i]} $f", x + LANE / 2, KEYS + 7, ink); c.textCentered("MANTÉN", x + LANE / 2, KEYS + 19, 0xFF8A1F3A.toInt()) }
            else { c.textCentered(names[i], x + LANE / 2, KEYS + 7, ink); c.textCentered(f, x + LANE / 2, KEYS + 19, if (dark && !want) 0xFFB9B4DA.toInt() else 0xFF8A4A2A.toInt()) }
        }
    }

    private fun board(c: PixelCanvas, b: Double) {
        val gold = 0xFFFFD34D.toInt(); val soft = 0xFFB9B4DA.toInt(); val cx = BX + BW / 2; val t = run.target
        c.rect(BX - 6, 0, 200, 240, 0xFF17142B.toInt()); c.rect(BX, 4, BW, 84, gold); c.rect(BX + 2, 6, BW - 4, 80, 0xFF1F1A3A.toInt())
        c.textCentered("PANTALLA ${run.level.number}", cx, 13, soft)
        for (k in 0 until BeatRun.LIMIT) c.sprite(listOf(".r.r.", "rrrrr", "rrrrr", ".rrr.", "..r.."), mapOf('r' to if (k < BeatRun.LIMIT - run.falls.size) 0xFFFF5D7A.toInt() else 0xFF3A3556.toInt()), cx - 21 + k * 15, 24, scale = 2)
        when {
            run.won -> { c.textCentered("¡ZINNO", cx, 48, gold, 2); c.textCentered("LIBRE!", cx, 68, gold, 2) }
            run.state == BeatRun.State.PERDIDA -> c.textCentered("¡UY! CASI", cx, 56, gold, 2)
            t == null -> c.textCentered("¡YA ESTÁ!", cx, 56, gold)
            else -> {
                val f = t.lanes.map { l -> val m = scale.keys(listOf(l), run.hand).values; if (run.hand == ScaleHand.IZQUIERDA) m.first() else m.last() }
                val near = t.at - b
                c.textCentered(if (t.first && near > 0.6) (if (run.hold != null) "APRIETA YA EL ${names[run.hold]}" else if (b - run.fallAt < 2.5) "¡TÚ PUEDES!" else "PREPARADA") else if (run.hand == ScaleHand.DOS) "TOCA" else if (t.lanes.size > 1) "DEDOS" else "DEDO", cx, 43, soft)
                // A dos manos cada una lleva su dedo: se dice la nota, y los dedos están en las teclas
                val what = (if (run.hand == ScaleHand.DOS) t.lanes.map { names[it] } else f).joinToString(" Y "); c.textCentered(what, cx, 55, gold, if (PixelCanvas.textWidth(what, 2) <= BW - 10) 2 else 1); c.textCentered("MURO ${t.phrase + 1} DE ${run.level.phrases}", cx, 76, -1)
            }
        }
    }

    /** La ventana tapiada: cada tanda superada quita una hilera. */
    private fun window(c: PixelCanvas, b: Double) {
        val cx = BX + BW / 2
        c.rect(BX, 94, BW, 142, 0xFFD9B98A.toInt()); c.textCentered("SAN JERÓNIMO II", cx, 108, 0xFF4A2F2A.toInt()); c.textCentered("(BLOQUE I)", cx, 121, 0xFF4A2F2A.toInt())
        c.rect(cx - 34, 148, 68, 64, 0xFF6C3528.toInt()); c.rect(cx - 31, 151, 62, 61, 0xFF38406A.toInt())
        val hop = if (run.won) (abs(sin(b * PI)) * 5).toInt() else 0
        ZinnoSprites.zinno(c, cx, 211 - hop, run.won)
        val n = run.level.phrases; val gone = if (run.won) n else (run.target?.phrase ?: (n - 1)) - run.falls.count { it < (run.target?.phrase ?: n) }
        val h = 60 / n
        for (k in gone.coerceAtLeast(0) until n) { val y = 212 - (n - k) * h; c.rect(cx - 31, y, 62, h, 0xFF9C5A48.toInt()); c.rect(cx - 31, y, 62, 1, 0xFF7A4234.toInt()); for (x in cx - 31 + (if ((n - k) % 2 == 0) 8 else 16) until cx + 31 step 16) c.rect(x, y, 1, h, 0xFF7A4234.toInt()) }
        c.rect(cx - 38, 212, 76, 4, 0xFFB05A45.toInt())
        ZinnoSprites.hathor(c, cx - 26, 236 - (if (run.won) hop else 0), ZinnoSprites.DogPose.SIT, b / 2)
        if (run.won) for (k in 0..2) c.sprite(listOf(".r.r.", "rrrrr", "rrrrr", ".rrr.", "..r.."), mapOf('r' to 0xFFFF5D7A.toInt()), cx + 14 + k * 10, 228 - ((b * 7 + k * 9) % 14).toInt())
    }

    private companion object {
        const val X0 = 12; const val LANE = 50; const val WALL = 6; const val BH = 11; const val PAD = 168; const val KEYS = 209; const val BX = 276; const val BW = 118
        val COLORS = listOf(0xFFF2B441.toInt(), 0xFF5FB4E8.toInt(), 0xFFE97F9B.toInt(), 0xFFB59AEC.toInt(), 0xFF6CCB8A.toInt())
    }
}
