package com.pianopro.core.game

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/** Dibuja «Corre, Hathor»: los tejados que pasan al compás, cada uno con su nota y su dedo, a la altura de la nota. */
class CorreScene(private val run: CorreRun) : GameScene {
    private val canvas = PixelCanvas(GameScene.WIDTH, GameScene.HEIGHT)
    private val place = run.place
    private val names = place.names.map { it.uppercase().replace('♯', '#').replace("♭", "b") }
    /** Puntos por pulso: cada nota ocupa siempre lo mismo. */
    private val speed = PAD / run.level.step
    private val high = 108 / place.rel.last().coerceAtLeast(9)

    private fun y(note: Int) = LOW - place.rel[note] * high
    private fun x(at: Double) = (HX + (at - run.beat.coerceAtMost(run.end)) * speed).toInt()
    private fun gap(p: CorreRun.Pad) = if (p.first) 14 else when (val i = place.interval(p.from, p.note)) { 1, 2 -> 1; else -> (4 + (i - 2) * 4).coerceAtMost(24) }

    override fun draw(): PixelCanvas {
        val c = canvas; val b = run.beat
        sky(c, b); roofs(c, b); hathor(c, b); board(c, b)
        return c
    }

    private fun sky(c: PixelCanvas, b: Double) {
        for (y in 0 until GameScene.HEIGHT) c.rect(0, y, GameScene.WIDTH, 1, mixColor(0xFF5FB3E8.toInt(), 0xFFFDE7C0.toInt(), (y / 20) / 11.0))
        c.disc(350, 70, 11, 0xFFFFF3B8.toInt())
        for (k in 0..3) { val x = Math.floorMod((k * 137 - b * 2.5).toInt(), 480) - 40; val y = 62 + (k * 23) % 40; c.disc(x, y, 7, -1); c.disc(x + 10, y + 2, 9, -1); c.disc(x + 22, y + 3, 6, -1) }
        // Dos filas de casas, que pasan más despacio cuanto más lejos
        for ((layer, pace) in listOf(5.0, 11.0).withIndex()) for (k in 0..15) {
            val w = 34; val x = Math.floorMod((k * w - b * pace).toInt(), 16 * w) - w; val h = 66 + (k * 29 + layer * 17) % 46 - layer * 22; val top = 240 - h
            val wall = if (layer == 0) 0xFFBFD3DF.toInt() else if (k % 2 == 0) 0xFFE8CBA6.toInt() else 0xFFDDB594.toInt()
            c.rect(x, top, w, h, wall); c.rect(x - 1, top - 3, w + 2, 3, if (layer == 0) 0xFFA9BECB.toInt() else 0xFFC07A5C.toInt())
            for (j in 0 until h / 16) for (i in 0..2) c.rect(x + 5 + i * 10, top + 6 + j * 16, 5, 8, if (layer == 0) 0xFFA9BECB.toInt() else 0xFF9AAFBC.toInt())
        }
    }

    private fun roofs(c: PixelCanvas, b: Double) {
        val pads = run.pads
        // La salida, y la azotea de la llegada
        roof(c, -10, x(pads[0].at), y(pads[0].note), 0xFFB9836A.toInt(), null, null, false)
        for (p in pads) {
            val next = pads.getOrNull(p.index + 1); val x0 = x(p.at) + gap(p); val x1 = if (next == null) x(run.end) - 44 else x(next.at)
            if (x1 < -4) continue; if (x0 > GameScene.WIDTH) break
            val leap = !p.first && place.interval(p.from, p.note) > 2
            val col = if (p.solved != null) 0xFF4CC878.toInt() else if (p.hit) 0xFF9A93A6.toInt() else if (leap) 0xFFF08A4B.toInt() else 0xFFF2C14E.toInt()
            val f = place.keys(p.note, run.hand).values.joinToString(" ")
            roof(c, x0, x1, y(p.note), col, names[p.note], f, p === run.target, minOf(x1, x(p.at + run.level.step)))
            if (p.solved == null) bone(c, x0 + (minOf(x1, x(p.at + run.level.step)) - x0) / 2, y(p.note) - 9 - (abs(sin(b * PI)) * 2).toInt())
            else { val age = b - p.solved!!; if (age < 1) bone(c, x0 + 16, (y(p.note) - 12 - age * 26).toInt()) }
        }
        val e = x(run.end) - 18; if (e < GameScene.WIDTH) finish(c, e, b)
    }

    private fun roof(c: PixelCanvas, x0: Int, x1: Int, y: Int, col: Int, name: String?, fingers: String?, next: Boolean, label: Int = x1) {
        val w = x1 - x0; if (w <= 0) return
        c.rect(x0, y, w, 240 - y, 0xFFB8705A.toInt()); for (j in y + 34 until 240 step 8) { c.rect(x0, j, w, 1, 0xFF9C5A48.toInt()); for (i in x0 + (if ((j - y) / 8 % 2 == 0) 4 else 10) until x1 step 12) c.rect(i, j, 1, 8, 0xFF9C5A48.toInt()) }
        c.rect(x0, y, w, 30, 0xFF2A2240.toInt()); c.rect(x0 + 1, y, w - 2, 29, col); c.rect(x0 + 1, y, w - 2, 3, mixColor(col, -1, 0.55)); c.rect(x0 + 1, y + 27, w - 2, 2, mixColor(col, 0xFF000000.toInt(), 0.25))
        if (next) c.frame(x0, y, w, 30, -1)
        val cx = x0 + (label - x0) / 2
        if (name != null) c.textCentered(name, cx, y + 7, 0xFF1A1530.toInt())
        if (fingers != null) c.textCentered(fingers, cx, y + 18, 0xFF6B2A1A.toInt())
    }

    private fun bone(c: PixelCanvas, x: Int, y: Int) = c.sprite(listOf(".ww....ww.", "wwwwwwwwww", ".wwwwwwww.", "wwwwwwwwww", ".ww....ww."), mapOf('w' to 0xFFFFFBEF.toInt()), x - 5, y)

    private fun finish(c: PixelCanvas, x: Int, b: Double) {
        val top = LOW - 12
        c.rect(x, top, 400, 240 - top, 0xFFE9D2A9.toInt()); c.rect(x - 3, top, 400, 4, 0xFFB05A45.toInt()); c.rect(x - 3, top, 3, 240 - top, 0xFF8C6A50.toInt())
        c.text("SAN JERÓNIMO II", x + 12, top + 14, 0xFF4A2F2A.toInt()); c.text("(BLOQUE I)", x + 26, top + 26, 0xFF4A2F2A.toInt())
        val hop = if (run.won) (abs(sin(b * PI)) * 5).toInt() else 0
        ZinnoSprites.zinno(c, x + 74, top - hop, run.won); ZinnoSprites.zinna(c, x + 108, top, run.won, flip = true)
        // El premio: un hueso enorme
        c.sprite(listOf(".ww....ww.", "wwwwwwwwww", ".wwwwwwww.", "wwwwwwwwww", ".ww....ww."), mapOf('w' to 0xFFFFFBEF.toInt()), x + 34, top - 11, scale = 2)
    }

    private fun hathor(c: PixelCanvas, b: Double) {
        val pads = run.pads; val step = run.level.step
        val done = pads.lastOrNull { it.judged && (it.solved ?: it.at) <= b }
        if (b >= run.end - LEAP && run.target == null && run.state != BeatRun.State.PERDIDA) {
            // El último salto, a la azotea de casa
            val t = b - run.end + LEAP; val from = y(pads.last().note); val u = (t / (LEAP + 0.1)).coerceIn(0.0, 1.0)
            val feet = (from + (LOW - 12 - from) * u - 60 * u * (1 - u)).toInt(); val hop = if (t > 2.4) (abs(sin(b * PI)) * 7).toInt() else 0
            ZinnoSprites.hathor(c, HX, feet - hop, if (u < 1 && u > 0 || hop > 2) ZinnoSprites.DogPose.JUMP else if (t > 2.4) ZinnoSprites.DogPose.SIT else ZinnoSprites.DogPose.RUN, b); return
        }
        val base = y(pads[0].note)
        if (run.state == BeatRun.State.PERDIDA) { ZinnoSprites.hathor(c, HX, y(done?.note ?: 0), ZinnoSprites.DogPose.DIZZY, b / 2); return }
        val prev = done?.let { pads.getOrNull(it.index - 1) }?.let { y(it.note) } ?: base
        var pose = ZinnoSprites.DogPose.RUN; var feet: Double
        if (done == null) feet = base.toDouble()
        else if (done.solved != null) {
            val t0 = done.solved!!; val g = gap(done); val t1 = maxOf(t0 + 0.2 * step, done.at + (g / PAD + 0.1) * step); val u = ((b - t0) / (t1 - t0)).coerceIn(0.0, 1.0)
            feet = prev + (y(done.note) - prev) * u - (if (g > 1) 34 + g * 1.4 else 14.0) * u * (1 - u); if (u < 1) pose = ZinnoSprites.DogPose.JUMP
        } else {
            // Ha tropezado: trepa hasta la plataforma
            val t0 = done.at + run.window; val u = ((b - t0) / (0.4 * step)).coerceIn(0.0, 1.0); val sunk = maxOf(prev, y(done.note)) + 12
            feet = sunk + (y(done.note) - sunk) * u; pose = if (u < 1) ZinnoSprites.DogPose.CLIMB else if (b - run.fallAt < 1.5) ZinnoSprites.DogPose.DIZZY else pose
        }
        // Se acaba el tejado y todavía no ha saltado: empieza a caer
        val t = run.target; if (t != null && b > t.at) { feet = maxOf(feet, feet + 14 * ((b - t.at) / run.window).coerceIn(0.0, 1.0)); pose = ZinnoSprites.DogPose.JUMP }
        // En los respiros descansa un momento
        ZinnoSprites.hathor(c, HX, feet.toInt(), pose, b * (if (step < 1) 1.0 else 0.75))
        if (b - run.slipAt < 0.7) c.textCentered("¡ESA NO!", HX + 6, feet.toInt() - 42, 0xFFB3202F.toInt())
    }

    private fun board(c: PixelCanvas, b: Double) {
        val gold = 0xFFFFD34D.toInt(); val soft = 0xFFB9B4DA.toInt()
        c.rect(0, 0, GameScene.WIDTH, 40, 0xFF17142B.toInt()); c.rect(0, 40, GameScene.WIDTH, 2, gold)
        c.text("PANTALLA ${run.level.number}", 8, 9, soft)
        val p = run.target; val phrase = p?.phrase ?: run.level.phrases - 1
        c.text("CARRERA ${phrase + 1} DE ${run.level.phrases}", 8, 24, -1)
        // Los corazones que quedan
        for (k in 0 until BeatRun.LIMIT) c.sprite(listOf(".r.r.", "rrrrr", "rrrrr", ".rrr.", "..r.."), mapOf('r' to if (k < BeatRun.LIMIT - run.falls.size) 0xFFFF5D7A.toInt() else 0xFF3A3556.toInt()), 350 + k * 15, 7, scale = 2)
        bone(c, 356, 25); c.text("${run.hits}", 366, 24, gold)
        val cx = 210
        when {
            run.won -> c.textCentered("¡PREMIO PARA HATHOR!", cx, 16, gold)
            p == null -> if (run.state == BeatRun.State.PERDIDA) c.textCentered("¡UY! CASI", cx, 12, gold, 2) else c.textCentered("¡EL ÚLTIMO SALTO!", cx, 16, gold)
            p.first -> { c.textCentered(if (b - run.fallAt < 2.5) "¡VENGA! TÚ PUEDES" else if (p.at - b > 3.2) "PREPARA LA MANO" else "EN ${kotlin.math.ceil(p.at - b).toInt().coerceAtLeast(1)}", cx, 9, soft); c.textCentered("EMPIEZA: ${names[p.note]}", cx, 24, gold) }
            else -> { val i = place.interval(p.from, p.note); c.textCentered(if (i > 2) "SALTO DE ${RunPlace.INTERVALS[i].uppercase()}" else "CORRE", cx, 9, if (i > 2) 0xFFFFA46B.toInt() else soft); c.textCentered("${names[p.from]} - ${names[p.note]}", cx, 24, -1) }
        }
    }

    private companion object { const val HX = 92; const val PAD = 44.0; const val LOW = 196
        /** Pulsos que dura el salto a la azotea. */ const val LEAP = 0.7 }
}
