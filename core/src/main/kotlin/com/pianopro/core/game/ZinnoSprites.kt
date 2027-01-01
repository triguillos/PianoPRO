package com.pianopro.core.game

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** Dibujos propios de los personajes del juego. */
object ZinnoSprites {
    private val people = mapOf(
        'h' to 0xFF33211C.toInt(), 'H' to 0xFF5C3B2E.toInt(), 's' to 0xFFF0B78E.toInt(), 'S' to 0xFFD08D66.toInt(), 'k' to 0xFF1B1423.toInt(), 'w' to 0xFFFFFFFF.toInt(),
        'r' to 0xFFE0202F.toInt(), 'd' to 0xFF647089.toInt(), 'D' to 0xFF485268.toInt(), 'l' to 0xFFF6F1E6.toInt(), 'L' to 0xFFD5CEBF.toInt(),
    )

    /** Zinna: melena larga y lisa, sonrisa grande con los labios rojos, las uñas rojas y bata gris azulada con el borde y los puños de borreguito. */
    private val zinnaHead = listOf(
        "......hhhhhhh.......", "....hhhHHHHhhhh.....", "...hhHHHHhhhhhhh....", "...hhHhsssssshhhh...", "..hhHhsssssssshhh...", "..hhHsskkssskkshhh..", "..hhHsswksssswkhhh..",
        "..hhHssssssssssHhh..", "..hhHsSsssSsssSHhh..", "..hhHssrrrrrrrsHhh..", "..hhHssrwwwwwrsHhh..", "..hhHhssrrrrrshHhh..", "..hhHhhssssssshHhh..")
private val zinnaCalm = zinnaHead + listOf(
        "..hhHhlLsssLlhHhh...", "..hhHddlLsLlddhhh...", "..hhhdddlLlDdddhh...", "..hhddddllDdddddh...", "..hdddddllDdddDddh..", "...dddDdllDddDddd...", "...ddDddllDddDDdd...", "...lLlddllDdddlLl...", "...lllddllDdddlll...", "....rsdddllDddsr....",
        "....dddddllDdddd....", "....DDDDDDDDDDDD....", "....dddddllDdddd....", "....dddddLlDddDd....", "....dDdddllDddDd....", "...ddDdddlLDddDdd...", "...ddDdddllDdddDd...", "...dddddDllDddddd...", "...lLlLllLllLlLll...", "......ss....ss......", ".....lll....lll.....")
    private val zinnaWave = listOf(".rr..............rr.", ".ss..............ss.", ".ss..............ss.", "lll..............lll", "lLl..............lLl") + zinnaHead.mapIndexed { i, r -> if (i in 1..11) "dd" + r.substring(2, 18) + "dd" else r } + listOf(
        ".ddhHhlLsssLlhHhdd..", "..ddHddlLsLlddhdd...", "..hdddddlLlDddddh...", "..hhddddllDddddhh...", "..hhddddllDddddhh...", "...hddddllDddddh....", "....ddddllDdddd.....",
        "....dddddllDdddd....", "....DDDDDDDDDDDD....", "....dddddllDdddd....", "....dddddLlDddDd....", "....dDdddllDddDd....", "...ddDdddlLDddDdd...", "...ddDdddllDdddDd...", "...dddddDllDddddd...", "...lLlLllLllLlLll...", "......ss....ss......", ".....lll....lll.....")

    fun zinna(c: PixelCanvas, x: Int, feet: Int, waving: Boolean, flip: Boolean = false) {
        val rows = if (waving) zinnaWave else zinnaCalm
        c.sprite(rows, people, x - 10, feet - rows.size, flip)
    }

    private const val FUR = 0xFF4A3B38.toInt(); private const val FUR_D = 0xFF2E2424.toInt(); private const val FUR_L = 0xFF6E5A54.toInt()
    private const val ROBE = 0xFF27335C.toInt(); private const val ROBE_D = 0xFF182142.toInt(); private const val ROBE_L = 0xFF42528A.toInt()
    private const val SKIN = 0xFFDDA27C.toInt(); private const val SKIN_D = 0xFFB97C59.toInt(); private const val SKIN_L = 0xFFFFD2AE.toInt()
    private const val BEARD = 0xFF7A4A2C.toInt(); private const val BEARD_D = 0xFF553019.toInt()

    /** Zinno: un gorila grandón con la cabeza rapada, barba castaña, bata azul marino y cara de pocos amigos. */
    fun zinno(c: PixelCanvas, x: Int, feet: Int, throwing: Boolean, flip: Boolean = false) {
        fun r(dx: Int, dy: Int, w: Int, h: Int, col: Int) = c.rect(if (flip) x - dx - w + 1 else x + dx, feet + dy, w, h, col)
        fun o(dx: Int, dy: Int, rad: Int, col: Int) = c.disc(if (flip) x - dx else x + dx, feet + dy, rad, col)
        // Pies y piernas de pelo
        for (k in listOf(-7, 7)) { o(k, -5, 4, FUR_D); r(k - 5, -3, 10, 3, FUR); r(k - 5, -1, 10, 1, FUR_D) }
        // Brazos largos: apoyados en los nudillos o en alto con la carga
        for (k in listOf(-1, 1)) {
            if (throwing) { o(k * 13, -22, 5, ROBE); o(k * 15, -28, 4, ROBE); o(k * 15, -33, 4, ROBE_L); o(k * 13, -38, 3, FUR); o(k * 11, -41, 3, SKIN_D) }
            else { o(k * 14, -20, 5, ROBE); o(k * 16, -14, 5, ROBE); r(if (k < 0) -20 else 13, -11, 8, 3, ROBE_L); o(k * 17, -6, 4, FUR); o(k * 17, -2, 3, FUR_D); r(if (k < 0) -19 else 15, -2, 5, 2, SKIN_D) }
        }
        // Bata: cuerpo, solapas cruzadas y cinturón
        o(0, -17, 11, ROBE); r(-11, -18, 23, 12, ROBE); r(-10, -6, 21, 2, ROBE_D)
        r(-11, -13, 23, 3, ROBE_D); r(1, -12, 3, 7, ROBE_D); r(5, -12, 2, 5, ROBE_D); r(-11, -13, 23, 1, ROBE_L)
        // Pecho de pelo asomando por la bata y hombros
        for (k in 0..6) r(-6 + k, -24 + k, 13 - 2 * k, 1, if (k % 2 == 0) FUR_L else FUR)
        for (k in 0..7) { r(-8 + k, -25 + k, 2, 1, ROBE_L); r(7 - k, -25 + k, 2, 1, ROBE_L) }
        o(-10, -25, 4, FUR); o(10, -25, 4, FUR); r(-8, -28, 17, 4, FUR); r(-11, -27, 2, 1, FUR_L); r(9, -28, 2, 1, FUR_L)
        val hy = -34
        // Cabeza de gorila: pelo a los lados y calva brillante arriba; orejas pequeñas
        o(-6, hy + 1, 6, FUR); o(6, hy + 1, 6, FUR); o(-6, hy + 5, 5, FUR_D); o(6, hy + 5, 5, FUR_D)
        r(-13, hy, 2, 4, SKIN_D); r(12, hy, 2, 4, SKIN_D)
        o(0, hy - 3, 8, SKIN); r(-7, hy - 1, 15, 6, SKIN); r(-4, hy - 10, 5, 1, SKIN_L); r(-6, hy - 8, 3, 2, SKIN_L)
        // Arco de las cejas muy marcado, ojos serios
        r(-8, hy - 3, 17, 2, SKIN_D); r(-7, hy - 2, 6, 1, BEARD_D); r(2, hy - 2, 6, 1, BEARD_D); r(-3, hy - 1, 2, 1, BEARD_D); r(2, hy - 1, 2, 1, BEARD_D)
        r(-5, hy - 1, 3, 2, -1); r(3, hy - 1, 3, 2, -1); r(-4, hy - 1, 2, 2, 0xFF2B4A5E.toInt()); r(3, hy - 1, 2, 2, 0xFF2B4A5E.toInt())
        // Barba corta y cerrada, y encima el morro saliente con la nariz ancha y la boca recta
        r(-9, hy + 2, 3, 6, BEARD); r(7, hy + 2, 3, 6, BEARD); r(-8, hy + 5, 17, 6, BEARD); r(-6, hy + 11, 13, 1, BEARD); r(-4, hy + 12, 9, 1, BEARD_D)
        r(-4, hy + 1, 9, 3, SKIN_D); r(-3, hy + 1, 7, 1, SKIN); r(-3, hy + 2, 2, 2, 0xFF3A2018.toInt()); r(2, hy + 2, 2, 2, 0xFF3A2018.toInt())
        r(-6, hy + 4, 13, 1, BEARD); r(-5, hy + 5, 11, 3, SKIN); r(-4, hy + 6, 9, 1, 0xFF6A2E2A.toInt()); r(-5, hy + 7, 11, 1, SKIN_D)
        for ((i, j) in listOf(-7 to 7, -5 to 10, 6 to 9, 1 to 11, -2 to 9, 7 to 6, 3 to 9)) r(i, hy + j, 1, 1, BEARD_D)
    }

    enum class DogPose { RUN, SIT, JUMP, CLIMB, DIZZY }

    private const val K = 0xFF1C1C22.toInt(); private const val CURL = 0xFF4C4C56.toInt(); private const val SHINE = 0xFF8E8E9A.toInt()
    private const val MUZZLE = 0xFF6A4A3A.toInt(); private const val TONGUE = 0xFFFF7D92.toInt()

    /**
     * Hathor, perro de agua negro: bolas de rizos con brillos, canas, el hocico tirando a marrón, orejas caídas, collar claro y la lengua fuera. [phase] mueve las patas y el rabo
     * (una vuelta = 1); ([x], [feet]) es donde pisa, en el centro.
     */
    fun hathor(c: PixelCanvas, x: Int, feet: Int, pose: DogPose, phase: Double, left: Boolean = false) {
        val d = if (left) -1 else 1
        val wave = sin(phase * 2 * PI)
        fun disc(dx: Int, dy: Int, r: Int, col: Int = K) = c.disc(x + d * dx, feet + dy, r, col)
        fun dot(dx: Int, dy: Int, col: Int, w: Int = 1, h: Int = 1) = c.rect(if (d > 0) x + dx else x - dx - w + 1, feet + dy, w, h, col)
        fun curl(dx: Int, dy: Int) { dot(dx, dy, CURL, 2); dot(dx - 1, dy + 1, CURL); dot(dx + 1, dy + 2, CURL); dot(dx, dy, SHINE) }
        fun leg(dx: Int, top: Int, sx: Int, len: Int) { c.line(x + d * dx, feet + top, x + d * (dx + sx), feet + top + len - 1, K, 2); dot(dx + sx, top + len - 1, K, 3) }
        val up = if (pose == DogPose.SIT || pose == DogPose.DIZZY) 0 else if (pose == DogPose.RUN) (cos(phase * 4 * PI) * 0.8).roundToInt() else 0
        // Patas, detrás de los rizos
        when (pose) {
            DogPose.RUN -> { val s = (wave * 4).roundToInt(); leg(-7, -6, s, 6); leg(-4, -6, -s, 6); leg(5, -6, -s, 6); leg(8, -6, s, 6) }
            DogPose.JUMP -> { leg(-7, -7, -5, 4); leg(-5, -6, -5, 4); leg(7, -7, 5, 4); leg(5, -6, 5, 4) }
            DogPose.CLIMB -> { val s = (wave * 2).roundToInt(); leg(-6, -5, 1, 5 + s); leg(-3, -5, 1, 5 - s); leg(6, -12, 4, 4 + s); leg(4, -8, 4, 4 - s) }
            else -> { leg(-6, -4, 2, 4); leg(4, -7, 1, 7); leg(6, -7, 1, 7) }
        }
        val sit = pose == DogPose.SIT || pose == DogPose.DIZZY
        // Rabo, cuerpo y cabeza
        val wag = (sin(phase * 4 * PI) * 2).roundToInt()
        if (sit) { disc(-11, -6 + wag / 2, 2); disc(-13, -8 + wag, 2); disc(-5, -6, 5); disc(-1, -8, 5); disc(4, -11, 5) }
        else { disc(-12, -14 + up + wag, 2); disc(-10, -12 + up, 2); disc(-6, -9 + up, 5); disc(0, -9 + up, 5); disc(5, -10 + up, 5) }
        val hx = if (sit) 6 else 11; val hy = (if (sit) -20 else -17) + (if (pose == DogPose.CLIMB) -2 else up)
        // Collar claro con su chapa
        dot(hx - 6, hy + 5, 0xFFC9D2DC.toInt(), 8, 2); dot(hx - 2, hy + 7, 0xFF3C5A8C.toInt(), 2, 2)
        disc(hx, hy, 5); disc(hx - 1, hy - 4, 3); disc(hx + 3, hy - 3, 2)
        disc(hx + 5, hy + 2, 3); disc(hx + 6, hy + 3, 2, MUZZLE); dot(hx + 4, hy + 2, 0xFF8A6650.toInt()); dot(hx + 6, hy + 4, 0xFF8A6650.toInt())   // hocico
        disc(hx - 5, hy + 1, 2); disc(hx - 5, hy + 4, 2)         // oreja
        if (sit) { curl(-6, -9); curl(-2, -11); curl(-5, -5); curl(2, -13); curl(-1, -7) } else { curl(-8, -12 + up); curl(-4, -9 + up); curl(-1, -13 + up); curl(2, -9 + up); curl(5, -13 + up); curl(-9, -8 + up) }
        curl(hx - 2, hy - 6); curl(hx + 2, hy - 5); curl(hx - 6, hy + 1); curl(hx - 5, hy + 5); curl(hx - 1, hy - 2)
        dot(hx + 7, hy, 0xFF0C0C10.toInt(), 3, 2); dot(hx + 7, hy, 0xFF9A9AA8.toInt())   // trufa
        if (pose == DogPose.DIZZY) { dot(hx + 1, hy - 2, -1); dot(hx + 3, hy - 2, -1); dot(hx + 2, hy - 1, -1); dot(hx + 1, hy, -1); dot(hx + 3, hy, -1) }
        else { dot(hx + 1, hy - 2, -1, 3, 3); dot(hx + 2, hy - 1, 0xFF5B3413.toInt(), 2, 2) }
        if (pose != DogPose.JUMP) dot(hx + 4, hy + 5, TONGUE, 2, if (wave > 0) 3 else 2)
        if (pose == DogPose.DIZZY) for (k in 0..2) { val a = phase * 2 * PI + k * 2.1; c.px(x + d * hx + (cos(a) * 9).roundToInt(), feet + hy - 9 + (sin(a) * 2).roundToInt(), 0xFFFFE066.toInt()); c.px(x + d * hx + (cos(a) * 9).roundToInt() + 1, feet + hy - 9 + (sin(a) * 2).roundToInt(), 0xFFFFE066.toInt()) }
    }

    enum class Rolling { BOMBO, BOMBONA }

    /** Lo que tira Zinno, rodando: un bombo de banda o una bombona de butano. [turn] en vueltas. */
    fun rolling(c: PixelCanvas, x: Int, feet: Int, kind: Rolling, turn: Double) {
        val cy = feet - 8; val a = turn * 2 * PI
        fun spoke(ang: Double, r0: Int, r1: Int, col: Int) = c.line(x + (cos(ang) * r0).roundToInt(), cy + (sin(ang) * r0).roundToInt(), x + (cos(ang) * r1).roundToInt(), cy + (sin(ang) * r1).roundToInt(), col)
        when (kind) {
            Rolling.BOMBO -> {
                c.disc(x, cy, 8, 0xFF5A1620.toInt()); c.disc(x, cy, 7, 0xFFE0A03A.toInt()); c.disc(x, cy, 5, 0xFFFFF3DC.toInt())
                for (k in 0..5) c.disc(x + (cos(a + k * PI / 3) * 7).roundToInt(), cy + (sin(a + k * PI / 3) * 7).roundToInt(), 0, 0xFF5A1620.toInt())
                // Una corchea en el parche, siempre derecha para que se lea
                val ink = 0xFF5A1620.toInt()
                c.disc(x - 1, cy + 2, 1, ink); c.rect(x, cy - 4, 1, 7, ink); c.rect(x + 1, cy - 4, 2, 1, ink); c.rect(x + 2, cy - 3, 1, 2, ink)
            }
            // Da volteretas: el cilindro naranja con su franja, el aro de abajo y el asa de arriba
            Rolling.BOMBONA -> for (j in -11..11) for (i in -11..11) {
                val u = i * cos(a) + j * sin(a); val v = -i * sin(a) + j * cos(a)      // u a lo ancho, v de arriba abajo
                val w = if (v < -4) 5.5 - (-4 - v) * 1.1 else 5.5
                val body = v in -6.5..8.5 && kotlin.math.abs(u) <= w
                val col = when {
                    v in -9.5..-6.5 && kotlin.math.abs(u) <= 3.0 -> if (kotlin.math.abs(u) > 1.6 || v < -8.4) 0xFF4A4A55.toInt() else 0
                    !body -> 0
                    v > 6.8 || kotlin.math.abs(u) > w - 1.1 -> 0xFF8A3A0C.toInt()
                    v in 0.0..2.2 -> 0xFFFFF3DC.toInt()
                    u < -1.8 -> 0xFFFFB765.toInt()
                    else -> 0xFFFF8A1F.toInt()
                }
                c.px(x + i, cy + j, col)
            }
        }
    }

    /** Un hueso: las vidas de Hathor. */
    fun bone(c: PixelCanvas, x: Int, y: Int, full: Boolean) {
        val col = if (full) 0xFFFFF6E0.toInt() else 0xFF3A3F5C.toInt()
        c.rect(x + 2, y + 2, 8, 3, col); for ((i, j) in listOf(0 to 0, 0 to 4, 9 to 0, 9 to 4)) c.rect(x + i, y + j, 3, 3, col)
    }

    /** Icono del Modo Juego: un mando genérico, con cruceta, dos palancas y cuatro botones de colores sin símbolos. */
    fun gamepad(c: PixelCanvas, x: Int, y: Int) {
        val o = 0xFF1B2A4A.toInt(); val g = 0xFFDDE3EE.toInt(); val m = 0xFFB4BED0.toInt()
        for ((grow, col) in listOf(1 to o, 0 to g)) {
            c.disc(x + 9, y + 10, 7 + grow, col); c.disc(x + 30, y + 10, 7 + grow, col); c.rect(x + 9, y + 3 - grow, 22, 12 + 2 * grow, col)
            c.line(x + 6, y + 13, x + 4, y + 22, col, 5 + grow); c.line(x + 29, y + 13, x + 31, y + 22, col, 5 + grow)
        }
        c.rect(x + 8, y + 6, 3, 9, o); c.rect(x + 5, y + 9, 9, 3, o)
        for ((p, col) in listOf((30 to 6) to 0xFFFFC23D.toInt(), (34 to 10) to 0xFFE5343D.toInt(), (30 to 14) to 0xFF2EA8E0.toInt(), (26 to 10) to 0xFF3DBB6C.toInt())) c.disc(x + p.first, y + p.second, 1, col)
        c.disc(x + 15, y + 16, 2, o); c.disc(x + 15, y + 16, 1, m); c.disc(x + 24, y + 16, 2, o); c.disc(x + 24, y + 16, 1, m); c.rect(x + 17, y + 7, 2, 1, o); c.rect(x + 21, y + 7, 2, 1, o)
    }
}
