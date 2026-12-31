package com.pianopro.core.game

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.sin

/** Dibuja la partida: la fachada, los personajes y el cartel con el acorde. */
class ZinnoScene(private val run: ZinnoRun) {
    val canvas = PixelCanvas(WIDTH, HEIGHT)
    private val back = PixelCanvas(WIDTH, HEIGHT).also { backdrop(it) }

    fun draw(): PixelCanvas {
        back.pixels.copyInto(canvas.pixels)
        val c = canvas; val b = run.beat
        val won = run.state == ZinnoRun.State.GANADA; val rescued = won && run.level.speed == ZinnoLevel.Speed.RAPIDA
        val t = b - (run.end + 5)
        roof(c, b, won, rescued, t)
        // Lo que rueda; el bombo o la bombona saltados siguen cuesta abajo un par de pulsos
        for (th in run.throws) {
            if (b < th.from || b > th.meet + 2) continue
            val u = th.trip(b)
            if (th.hit && b >= th.until) { sparks(c, th, b - th.until, false); continue }
            if (b >= th.meet) { if (th.solved != null) { roll(c, th, th.target - (b - th.meet) * 55, b); sparks(c, th, b - th.meet, true) } else roll(c, th, th.target + 6, b); continue }
            val land = minOf(ZinnoPath.LENGTH, th.target + ROLL)
            if (u < FALL) {
                val k = u / FALL; val p = ZinnoPath.at(land)
                val x = ZINNO_X + (p.x - ZINNO_X) * k; val y = (ROOF - 40) + (p.feet - (ROOF - 40)) * k * k
                ZinnoSprites.rolling(c, x.toInt(), y.toInt(), th.kind, k * 1.5)
            } else roll(c, th, land - (land - th.target - 4) * (u - FALL) / (1 - FALL), b)
        }
        hator(c, b, rescued)
        board(c, b)
        return canvas
    }

    private fun roll(c: PixelCanvas, th: ZinnoRun.Throw, s: Double, b: Double) {
        val p = ZinnoPath.at(s)
        ZinnoSprites.rolling(c, p.x, p.feet - (abs(sin(b * PI)) * 2).toInt(), th.kind, (if (p.left) 1 else -1) * s / 50)
    }

    private fun hator(c: PixelCanvas, b: Double, rescued: Boolean) {
        val p = ZinnoPath.at(run.hatorAt()); val jump = run.throws.lastOrNull { it.solved != null && abs(b - it.meet) < JUMP }
        val dizzy = b - run.hitAt < 2.2 || run.state == ZinnoRun.State.PERDIDA
        val up = if (jump == null) 0 else { val k = (b - jump.meet) / JUMP; (24 * (1 - k * k)).toInt() }
        val pose = when {
            p.climbing -> ZinnoSprites.DogPose.CLIMB
            up > 2 -> ZinnoSprites.DogPose.JUMP
            dizzy && !run.walking() -> ZinnoSprites.DogPose.DIZZY
            run.walking() -> ZinnoSprites.DogPose.RUN
            else -> ZinnoSprites.DogPose.SIT
        }
        // En el sitio mueve el rabo al compás; salvada Zinna, da saltitos
        val hop = if (rescued) (abs(sin(b * PI)) * 6).toInt() else 0
        ZinnoSprites.hator(c, p.x, p.feet - up - hop, pose, if (pose == ZinnoSprites.DogPose.SIT) b / 2 else if (pose == ZinnoSprites.DogPose.DIZZY) b else b * 1.5, p.left)
        if (up > 4) bubble(c, p.x, p.feet - up - 34, "¡GUAU!")
        else if (rescued) bubble(c, p.x + 8, p.feet - 40, "¡GUAU!")
    }

    private fun roof(c: PixelCanvas, b: Double, won: Boolean, rescued: Boolean, t: Double) {
        val throwing = run.throws.any { b in it.from - 0.7..it.from + 0.25 }
        when {
            // Al terminar la rápida, Zinno se queda sin premio; en las otras, se le escapan en globo
            rescued -> {
                val x = ZINNO_X - (t * 9).toInt()
                ZinnoSprites.zinno(c, x, ROOF, false, flip = true); if (t < 4) bubble(c, x + 14, ROOF - 58, "¡GRRR!")
                ZinnoSprites.zinna(c, ZINNA_X, ROOF - (abs(sin(b * PI)) * 4).toInt(), true)
                for (k in 0..2) heart(c, ZINNA_X + 14 + k * 7, ROOF - 34 - ((t * 7 + k * 9) % 26).toInt())
            }
            won -> {
                val y = ROOF - (t * t * 1.4).toInt()
                // Los globos van por delante de Zinna, atados a la muñeca de Zinno
                for ((k, col) in listOf(0xFFE5343D.toInt(), 0xFFFFC23D.toInt(), 0xFF2EA8E0.toInt()).withIndex()) {
                    val x = ZINNO_X + 24 + k * 13; val top = y - 44 - (k % 2) * 5
                    c.line(ZINNO_X + 13, y - 34, x, top + 6, 0xFFE8E8F0.toInt()); c.disc(x, top, 6, col); c.rect(x - 3, top - 3, 2, 2, -1)
                }
                ZinnoSprites.zinno(c, ZINNO_X, y, true); ZinnoSprites.zinna(c, ZINNA_X, y, true)
            }
            else -> {
                ZinnoSprites.zinno(c, ZINNO_X, ROOF - (abs(sin(b * PI)) * 1.6).toInt(), throwing)
                ZinnoSprites.zinna(c, ZINNA_X, ROOF, floor(b / 2).toInt() % 2 == 0)
                if (throwing) run.throws.firstOrNull { b in it.from - 0.7..it.from }?.let { ZinnoSprites.rolling(c, ZINNO_X, ROOF - 42, it.kind, 0.0) }
            }
        }
    }

    /** El cartel luminoso: el acorde que hay que tocar, lo que queda de tiempo y el siguiente. */
    private fun board(c: PixelCanvas, b: Double) {
        val now = run.now; val good = now?.solved != null; val dark = 0xFF17142B.toInt(); val gold = 0xFFFFD34D.toInt(); val green = 0xFF5BE08A.toInt(); val red = 0xFFFF6B6B.toInt()
        val bad = b - run.hitAt < 1.5; val wrong = b - run.wrongAt < 1
        val edge = if (good) green else if (bad) red else gold
        c.rect(BX, 44, BW, 108, 0xFF0C0A18.toInt()); c.rect(BX + 1, 45, BW - 2, 106, edge); c.rect(BX + 3, 47, BW - 6, 102, dark)
        for (k in 0..11) { val on = (k + floor(b * 2).toInt()) % 2 == 0; c.rect(BX + 5 + k * 8, 45, 2, 1, if (on) -1 else edge); c.rect(BX + 5 + k * 8, 150, 2, 1, if (on) edge else -1) }
        val cx = BX + BW / 2
        c.textCentered("PANTALLA ${run.level.number}", cx, 9, -1, shadow = 0xFF241B45.toInt())
        for (k in 0 until ZinnoRun.MAX_BONES) ZinnoSprites.bone(c, cx - 23 + k * 16, 24, k < run.bones)
        if (now == null) {
            val msg = when (run.state) { ZinnoRun.State.JUGANDO -> listOf("¡A POR", "ZINNO!"); ZinnoRun.State.PERDIDA -> listOf("¡UY!", "CASI"); else -> listOf("¡LO HAS", "LOGRADO!") }
            c.textCentered(msg[0], cx, 72, gold); c.textCentered(msg[1], cx, 88, gold)
            if (run.state == ZinnoRun.State.JUGANDO) run.next?.let { c.textCentered("EMPIEZA: ${it.chord.symbol}", cx, 120, -1) }
            return
        }
        val label = if (good) "¡BIEN!" else if (wrong) when (run.wrongWhy) { ChordEar.Verdict.OTRA_OCTAVA -> "OTRA OCTAVA"; ChordEar.Verdict.FALTA_BAJO -> "FALTA EL BAJO"; ChordEar.Verdict.OTRO_BAJO -> "OTRO BAJO"; else -> "ESE NO ES" } else "TOCA"
        c.textCentered(label, cx, 54, if (good) green else if (wrong) red else 0xFFB9B4DA.toInt())
        val sym = now.chord.symbol; val scale = (5 downTo 2).first { PixelCanvas.textWidth(sym, it) <= BW - 14 }
        c.textCentered(sym, cx, 82 - scale * 7 / 2, if (good) green else -1, scale)
        c.textCentered(now.chord.name.uppercase(), cx, 103, 0xFFB9B4DA.toInt())
        where(now.chord, now.octave)?.let { c.textCentered(it, cx, 113, 0xFF7FD6FF.toInt()) }
        // Tiempo que queda
        val left = if (good) 0.0 else 1 - (b - now.from) / (now.until - now.from)
        c.rect(BX + 8, 125, BW - 16, 6, 0xFF2E2950.toInt()); c.rect(BX + 8, 125, ((BW - 16) * left.coerceIn(0.0, 1.0)).toInt(), 6, if (left < 0.3) red else gold)
        run.next?.let { c.textCentered("LUEGO: ${it.chord.symbol}" + (it.octave?.let { o -> " ($o)" } ?: ""), cx, 138, -1) } ?: c.textCentered("¡EL ÚLTIMO!", cx, 138, -1)
    }

    private fun bubble(c: PixelCanvas, x: Int, y: Int, s: String) {
        val w = PixelCanvas.textWidth(s) + 7; val x0 = (x - w / 2).coerceIn(2, WIDTH - w - 2)
        c.rect(x0, y, w, 13, -1); c.rect(x0 + 1, y - 1, w - 2, 15, -1); c.rect(x - 1, y + 14, 3, 1, -1); c.px(x, y + 15, -1); c.text(s, x0 + 4, y + 3, 0xFF1B1423.toInt())
    }
    private fun heart(c: PixelCanvas, x: Int, y: Int) = c.sprite(listOf(".r.r.", "rrrrr", "rrrrr", ".rrr.", "..r.."), mapOf('r' to 0xFFFF5D7A.toInt()), x, y)

    /** Notas que salen del salto, o pedazos del golpe. */
    private fun sparks(c: PixelCanvas, th: ZinnoRun.Throw, age: Double, good: Boolean) {
        if (age > 1.4) return
        val p = ZinnoPath.at(th.target)
        val cols = if (good) listOf(0xFFFFD34D.toInt(), 0xFF5BE08A.toInt(), 0xFF7FD6FF.toInt()) else listOf(0xFFFF8A1F.toInt(), 0xFFFFF3DC.toInt(), 0xFFE0A03A.toInt())
        for (k in 0..5) {
            val dx = ((k - 2.5) * 13 * age).toInt(); val dy = if (good) (-20 - age * 16 - (k % 3) * 5).toInt() else (-8 - age * 26 + age * age * 26 - (k % 3) * 4).toInt()
            val x = p.x + dx; val y = p.feet + dy; val col = cols[k % 3]
            if (good) { c.rect(x, y, 2, 2, col); c.rect(x + 1, y - 4, 1, 5, col); c.px(x + 2, y - 4, col); c.px(x + 3, y - 3, col) } else c.rect(x, y, 3, 2, col)
        }
    }

    companion object {
        /** Lo que hay que saber además del acorde: qué nota va en el bajo y en qué octava. */
        fun where(c: GameChord, octave: Int?): String? = if (c.inversion == 0) octave?.let { "OCTAVA $it" }
            else "BAJO ${c.bassName.uppercase().replace('♯', '#')}" + (octave?.let { " OCT. $it" } ?: "")

        const val WIDTH = 400; const val HEIGHT = 240
        /** El nombre del edificio, tal como lo pidió Javier. */
        const val BUILDING = "SAN JERÓNIMO II"; const val BLOCK = "(BLOQUE I)"
        private const val ROOF = ZinnoPath.GROUND - ZinnoPath.FLOORS * ZinnoPath.FLOOR
        private const val ZINNO_X = 38; private const val ZINNA_X = 74
        private const val BX = 294; private const val BW = 102
        /** Parte del viaje que cae por la fachada, y lo que rueda después. */
        private const val FALL = 0.35; private const val ROLL = 120.0
        private const val JUMP = 0.55

        private fun mix(a: Int, b: Int, k: Double): Int {
            fun part(shift: Int): Int { val p = (a shr shift) and 255; val q = (b shr shift) and 255; return (p + (q - p) * k).toInt() shl shift }
            return (255 shl 24) or part(16) or part(8) or part(0)
        }

        private fun backdrop(c: PixelCanvas) {
            // Atardecer
            for (y in 0 until HEIGHT) { val k = y / 239.0; c.rect(0, y, WIDTH, 1, if (k < 0.55) mix(0xFF2B2358.toInt(), 0xFFB0497A.toInt(), floor(k / 0.55 * 9) / 9) else mix(0xFFB0497A.toInt(), 0xFFFFB067.toInt(), floor((k - 0.55) / 0.45 * 7) / 7)) }
            for (k in 0 until 46) c.px((k * 83 + 17) % WIDTH, (k * 37 + 5) % 88, if (k % 3 == 0) -1 else 0xFFC9B8E8.toInt())
            c.disc(386, 26, 9, 0xFFFFF0C9.toInt()); c.disc(382, 23, 8, 0xFF3B2A62.toInt())
            // Tejados al fondo
            for ((k, h) in listOf(70, 92, 58, 80, 100, 64, 86).withIndex()) { val x = 270 + k * 20; c.rect(x, 232 - h, 21, h, if (k % 2 == 0) 0xFF4A2F63.toInt() else 0xFF5A3870.toInt()); for (j in 0 until h / 12) for (i in 0..2) if ((i * 7 + j * 5 + k * 3) % 4 == 0) c.rect(x + 3 + i * 6, 238 - h + j * 12, 3, 4, 0xFFFFD98A.toInt()) }
            facade(c)
            // Calle
            c.rect(0, ZinnoPath.GROUND, WIDTH, 14, 0xFF6A5A78.toInt()); c.rect(0, ZinnoPath.GROUND, WIDTH, 2, 0xFF9A88A6.toInt()); for (x in 0 until WIDTH step 24) c.rect(x, 234, 12, 1, 0xFFE8D9A0.toInt())
            // Naranjo y farola
            c.rect(312, 200, 4, 26, 0xFF6B4128.toInt()); c.disc(314, 190, 13, 0xFF2F7A45.toInt()); c.disc(306, 196, 8, 0xFF2F7A45.toInt()); c.disc(323, 195, 8, 0xFF276839.toInt())
            for ((x, y) in listOf(307 to 188, 316 to 182, 321 to 194, 311 to 198, 303 to 197)) c.disc(x, y, 1, 0xFFFF9A2E.toInt())
            c.rect(372, 172, 2, 54, 0xFF1F1B33.toInt()); c.rect(368, 168, 10, 6, 0xFFFFE9A8.toInt()); c.rect(367, 166, 12, 2, 0xFF1F1B33.toInt())
        }

        private fun facade(c: PixelCanvas) {
            val x0 = 14; val w = 270; val wall = 0xFFEBD3A4.toInt(); val dim = 0xFFD9BC88.toInt(); val brick = 0xFFA8503C.toInt(); val brickD = 0xFF86392C.toInt()
            c.rect(x0, ROOF, w, ZinnoPath.GROUND - ROOF, wall)
            for (k in 0 until ZinnoPath.FLOORS) {
                val feet = ZinnoPath.GROUND - k * ZinnoPath.FLOOR
                c.shade(x0, feet - ZinnoPath.FLOOR + 4, w, 4, dim)
                for (i in 0 until 6) window(c, 48 + i * 36, feet - 26, k, i)
            }
            // Portal
            c.rect(136, 200, 26, 26, brickD); c.rect(138, 202, 22, 24, 0xFF2B2140.toInt()); c.rect(139, 203, 9, 23, 0xFF6FA7B8.toInt()); c.rect(150, 203, 9, 23, 0xFF6FA7B8.toInt()); c.rect(146, 214, 1, 4, 0xFFFFD34D.toInt()); c.rect(151, 214, 1, 4, 0xFFFFD34D.toInt())
            // Forjados de ladrillo: por aquí corre Hator
            for (k in 1..ZinnoPath.FLOORS) { val y = ZinnoPath.GROUND - k * ZinnoPath.FLOOR; c.rect(x0 - 3, y, w + 6, 5, brick); c.rect(x0 - 3, y, w + 6, 1, 0xFFD0765A.toInt()); c.rect(x0 - 3, y + 4, w + 6, 1, brickD); for (x in x0 until x0 + w step 8) c.px(x + (k % 2) * 4, y + 2, brickD) }
            // Escaleras de incendios
            for (k in 0 until ZinnoPath.FLOORS) {
                val x = (if (k % 2 == 1) ZinnoPath.LEFT else ZinnoPath.RIGHT) - 6; val feet = ZinnoPath.GROUND - k * ZinnoPath.FLOOR; val m = 0xFF4C6E8C.toInt()
                c.rect(x, feet - ZinnoPath.FLOOR, 2, ZinnoPath.FLOOR, m); c.rect(x + 11, feet - ZinnoPath.FLOOR, 2, ZinnoPath.FLOOR, m)
                for (y in feet - ZinnoPath.FLOOR + 2 until feet step 5) c.rect(x + 2, y, 9, 1, 0xFF7FA3BF.toInt())
            }
            // Azotea: el cartel con el nombre, una antena y la ropa tendida
            val name = PixelCanvas.textWidth(BUILDING); val sx = 178 - name / 2
            c.rect(sx + 6, ROOF - 14, 2, 14, 0xFF1F1B33.toInt()); c.rect(sx + name - 8, ROOF - 14, 2, 14, 0xFF1F1B33.toInt())
            c.rect(sx - 6, ROOF - 45, name + 12, 32, 0xFF1F1B33.toInt()); c.frame(sx - 5, ROOF - 44, name + 10, 30, 0xFFFFB067.toInt())
            c.text(BUILDING, sx, ROOF - 38, 0xFFFFF0C9.toInt()); c.textCentered(BLOCK, 178, ROOF - 26, 0xFFFFD34D.toInt())
            c.rect(274, ROOF - 34, 1, 34, 0xFF1F1B33.toInt()); for (k in 0..3) c.rect(269 + k, ROOF - 32 + k * 4, 11 - 2 * k, 1, 0xFF1F1B33.toInt())
        }

        private fun window(c: PixelCanvas, x: Int, y: Int, floor: Int, i: Int) {
            if (floor == 0 && i in 2..3) return
            val lit = (floor * 5 + i * 3) % 4 == 1; val seed = (floor * 7 + i * 5) % 6
            c.rect(x - 1, y - 1, 20, 17, 0xFFB58F5C.toInt()); c.rect(x, y, 18, 15, if (lit) 0xFFFFE08A.toInt() else 0xFF4A6A8A.toInt())
            c.rect(x + 8, y, 1, 15, 0xFFF7EBD0.toInt()); if (!lit) { c.line(x + 2, y + 9, x + 6, y + 5, 0xFF8FB3CC.toInt()); c.line(x + 11, y + 9, x + 15, y + 5, 0xFF8FB3CC.toInt()) }
            when (seed) {
                // Toldo verde a rayas, persiana, macetas, ropa tendida o aire acondicionado
                0, 3 -> for (j in 0..6) for (k in -2..19) if (k in -2 + (6 - j) / 3..19 - (6 - j) / 3) c.px(x + k, y - 2 + j, if ((k + 2) / 3 % 2 == 0) 0xFF2F8A57.toInt() else 0xFFF1E8CF.toInt())
                1 -> { c.rect(x, y, 18, 8, 0xFFF1E3C2.toInt()); for (j in 1..7 step 2) c.rect(x, y + j, 18, 1, 0xFFCDB78C.toInt()) }
                2 -> for (k in 0..2) { c.rect(x + 1 + k * 6, y + 12, 4, 3, 0xFFC4593A.toInt()); c.disc(x + 3 + k * 6, y + 10, 1, 0xFF3C9A52.toInt()); c.px(x + 3 + k * 6, y + 8, 0xFFFF5D7A.toInt()) }
                4 -> { c.rect(x - 2, y + 9, 22, 1, 0xFF6B5A48.toInt()); for ((k, col) in listOf(0xFFE5343D.toInt(), -1, 0xFF2EA8E0.toInt()).withIndex()) c.rect(x + k * 6 + 1, y + 10, 5, 5 - k % 2, col) }
                else -> { c.rect(x + 9, y + 9, 10, 6, 0xFFE6E6EA.toInt()); c.disc(x + 13, y + 12, 1, 0xFF8A8F98.toInt()) }
            }
        }
    }
}
