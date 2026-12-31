package com.pianopro.core.game

/** Las tres vueltas que se le da a cada cosa nueva. */
enum class GameSpeed(val label: String) { LENTA("lenta"), MEDIA("media"), RAPIDA("rápida") }

/** Algo que suena por lo que ha pasado (la música de fondo va aparte, ver [GameScore]). */
enum class GameCue { ACIERTO, SALTO, GOLPE, HUESO, VICTORIA, DERROTA }

/** Una partida de cualquier juego. No sabe nada de la tablet: se le dice en qué pulso va la música y qué teclas se tocan. */
interface GameRun {
    val bpm: Double
    val beat: Double
    val over: Boolean
    val won: Boolean
    /** De 0 (perdida) a 3. */ val stars: Int
    /** Lo que se ha resistido, para repasarlo. */ val missed: Set<String>
    /** Las teclas que se enseñan ahora, con su dedo. */ val keysToShow: Map<Int, Int>
    fun update(b: Double)
    fun keyDown(pitch: Int, at: Double)
    fun keyUp(pitch: Int, at: Double)
    /** Las teclas que ya están apretadas al empezar o al seguir tras una pausa. No cuentan como tocadas. */
    fun alreadyDown(pitches: Set<Int>) {}
    /** Lo que tiene que sonar desde la última vez, con su pulso. */
    fun takeCues(): List<Pair<GameCue, Double>>
}

/** La música de una partida. */
interface GameScore {
    val notes: List<GameNote>
    /** Lo que suena por algo que pasa en el pulso [beat], con notas del acorde de ese momento. */
    fun cue(cue: GameCue, beat: Double): List<GameNote>
}

/** Lo que se ve de una partida. */
interface GameScene {
    fun draw(): PixelCanvas
    companion object { const val WIDTH = 400; const val HEIGHT = 240 }
}

/** Una nota de la música o los efectos de un juego. En la batería, [pitch] dice qué suena (ver [BOMBO], [CAJA] y [PLATILLO]). */
data class GameNote(val beat: Double, val beats: Double, val pitch: Int, val vol: Float, val part: Part) {
    enum class Part { BAJO, ARPEGIO, MELODIA, EFECTO, BATERIA }
    companion object { const val BOMBO = 0; const val CAJA = 1; const val PLATILLO = 2 }
}

/** Un acorde de la música de los juegos: la nota que le da nombre (0 = Do) y las demás, contadas desde ella. */
data class Harmony(val root: Int, val steps: List<Int>) {
    val notes: Set<Int> = steps.map { (root + it) % 12 }.toSet()
    /** Nota número [k] del acorde subiendo desde la fundamental más cercana a [from]. */
    fun up(k: Int, from: Int): Int { val d = (root - from % 12 + 12) % 12; return from + d - (if (d > 6) 12 else 0) + 12 * (k / steps.size) + steps[k % steps.size] }
    /** La fundamental, en el bajo. */
    val low get() = if (root >= 7) 24 + root else 36 + root

    companion object {
        val MAYOR = listOf(0, 4, 7); val MENOR = listOf(0, 3, 7); val SEPTIMA = listOf(0, 4, 7, 10)
        /** Los acordes de una tonalidad: el de casa, el que se aleja y el que pide volver. */
        fun home(key: Int, minor: Boolean) = Harmony(key, if (minor) MENOR else MAYOR)
        fun away(key: Int, minor: Boolean) = Harmony((key + 5) % 12, if (minor) MENOR else MAYOR)
        fun pull(key: Int) = Harmony((key + 7) % 12, SEPTIMA)
    }
}
