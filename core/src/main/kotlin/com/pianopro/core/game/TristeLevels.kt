package com.pianopro.core.game

import com.pianopro.core.model.Hand
import com.pianopro.core.model.ScoreNote
import com.pianopro.core.technique.ClassicalFingering

/** Con qué mano se tocan las escalas. A dos manos, las dos tocan lo mismo a una octava de distancia. */
enum class ScaleHand(val label: String) { DERECHA("Derecha"), IZQUIERDA("Izquierda"), DOS("Las dos") }

/** Una escala de una octava, o sus cinco primeras notas, con los dedos de siempre en cada mano. */
class GameScale(val tonic: Int, val minor: Boolean = false, val five: Boolean = false) {
    /** Semitonos desde la tónica. La menor es la armónica, la primera que se estudia. */
    val steps: List<Int> = (if (minor) listOf(0, 2, 3, 5, 7, 8, 11, 12) else listOf(0, 2, 4, 5, 7, 9, 11, 12)).let { if (five) it.take(5) else it }
    /** Cada grado con su letra: en Re menor, Si♭ y Do♯. */
    val noteNames: List<String> = steps.mapIndexed { i, st ->
        val letter = (TONIC_LETTER.getValue(tonic) + i) % 7
        LETTERS[letter] + when (Math.floorMod(tonic + st - NATURAL[letter] + 6, 12) - 6) { 1 -> "♯"; -1 -> "♭"; else -> "" }
    }
    val name = "${noteNames[0].replace("♭", " bemol")} ${if (minor) "menor" else "mayor"}"
    /** Donde empieza cada mano: la derecha, cerca del Do central; la izquierda, una octava por debajo. */
    val right = (if (tonic >= 9) 48 else 60) + tonic; val left = right - 12
    val notes: Set<Int> = (if (minor) listOf(0, 2, 3, 5, 7, 8, 11) else listOf(0, 2, 4, 5, 7, 9, 11)).map { (tonic + it) % 12 }.toSet()
    val fingersRight = fingers(true); val fingersLeft = fingers(false)

    private fun fingers(right: Boolean): List<Int> {
        if (five) return if (right) listOf(1, 2, 3, 4, 5) else listOf(5, 4, 3, 2, 1)
        val ns = steps.mapIndexed { i, s -> ScoreNote((if (right) this.right else left) + s, i.toDouble(), 1.0, hand = if (right) Hand.RIGHT else Hand.LEFT) }
        val f = ClassicalFingering.scaleRun(ns, tonic, minor, melodic = false, right = right)
        return ns.map { f.getValue(it) }
    }

    /** Trozos de la escala que se tocan sin mover la mano: se corta donde pasa el pulgar (o el dedo que cruza por encima). */
    fun positions(hand: ScaleHand): List<IntRange> {
        if (five) return listOf(0..2, 3..4)
        if (hand == ScaleHand.DOS) return listOf(0..3, 4..7)
        val f = if (hand == ScaleHand.DERECHA) fingersRight else fingersLeft
        val cuts = (1..6).filter { i -> if (hand == ScaleHand.DERECHA) f[i] == 1 else f[i - 1] == 1 }.filter { it >= 2 }
        return (listOf(0) + cuts).mapIndexed { i, a -> a..(cuts.getOrNull(i)?.minus(1) ?: 7) }
    }

    /** Las teclas de unas columnas, con su dedo. */
    fun keys(cols: Collection<Int>, hand: ScaleHand): Map<Int, Int> = buildMap {
        for (c in cols) {
            if (hand != ScaleHand.DERECHA) put(left + steps[c], fingersLeft[c])
            if (hand != ScaleHand.IZQUIERDA) put(right + steps[c], fingersRight[c])
        }
    }

    private companion object {
        val LETTERS = listOf("Do", "Re", "Mi", "Fa", "Sol", "La", "Si"); val NATURAL = listOf(0, 2, 4, 5, 7, 9, 11)
        val TONIC_LETTER = mapOf(0 to 0, 2 to 1, 3 to 2, 4 to 2, 5 to 3, 7 to 4, 9 to 5, 10 to 6)
    }
}

/** Una pantalla de «Triste». */
class TristeLevel(val number: Int, val speed: GameSpeed, val scale: GameScale, /** Lo que cuesta de esta escala, para contarlo antes. */ val tip: String,
                  /** Filas que hay que completar. */ val rows: Int, val beatsPerPiece: Int, val bpm: Double) {
    val id get() = number
    /** Es la primera vez que sale esta escala. */
    val fresh get() = speed == GameSpeed.LENTA

    /**
     * En qué trozos se parte cada fila. En la lenta, cada uno es una posición de la mano; en la media, de cuatro en cuatro, y así el pulgar
     * pasa por medio del trozo; en la rápida, la escala entera de una vez.
     */
    fun pieces(hand: ScaleHand): List<IntRange> = when {
        speed == GameSpeed.LENTA -> scale.positions(hand)
        speed == GameSpeed.MEDIA && !scale.five -> listOf(0..3, 4..7)
        else -> listOf(scale.steps.indices)
    }
}

/** Las pantallas de «Triste»: una escala nueva cada tres, en el orden de los cursos. */
object TristeLevels {
    private const val C_LIKE = "Los dedos son los de Do: "
    private val worlds = listOf(
        GameScale(0, five = true) to "Un dedo para cada nota, sin mover la mano. Todas igual de fuertes y sin dejar huecos.",
        GameScale(0) to "Cinco dedos no llegan a ocho notas. Con la derecha, el pulgar pasa por debajo después del 3; con la izquierda, el 3 pasa por encima del pulgar.",
        GameScale(7) to "${C_LIKE}solo cambia una nota, el Fa♯, que va en tecla negra.",
        GameScale(5) to "En la derecha el pulgar espera una nota más: pasa después del 4, para que ese dedo caiga en el Si♭. La izquierda, como siempre.",
        GameScale(2) to "${C_LIKE}lleva dos teclas negras, Fa♯ y Do♯, y a las dos llega un dedo largo.",
        GameScale(9, minor = true) to "La menor armónica. Al final hay un salto más ancho, de Fa a Sol♯: abre la mano, sin estirarla de golpe.",
        GameScale(9) to "${C_LIKE}tres teclas negras. Lleva la mano un poco más adentro del teclado.",
        GameScale(4, minor = true) to "Mi menor armónica, con Fa♯ y Re♯. Cuida el salto de Do a Re♯.",
        GameScale(4) to "${C_LIKE}cuatro teclas negras. El pulgar solo toca Mi y La.",
        GameScale(2, minor = true) to "Re menor armónica, con Si♭ y Do♯: el salto ancho queda entre los dos.",
        GameScale(10) to "Empieza en tecla negra, y el pulgar nunca va en negra: en la derecha toca Do y Fa.",
        GameScale(3) to "Empieza en tecla negra. En la derecha, el pulgar toca Fa y Do; en la izquierda, Sol y Re.",
    )
    val all: List<TristeLevel> = worlds.flatMapIndexed { w, (scale, tip) ->
        GameSpeed.entries.map { s ->
            val n = w * 3 + s.ordinal + 1
            when (s) {
                GameSpeed.LENTA -> TristeLevel(n, s, scale, tip, 4, 8, 72.0 + w)
                GameSpeed.MEDIA -> TristeLevel(n, s, scale, tip, if (scale.five) 12 else 8, 4, 80.0 + w)
                GameSpeed.RAPIDA -> TristeLevel(n, s, scale, tip, if (scale.five) 12 else 8, if (scale.five) 4 else 8, 96.0 + w)
            }
        }
    }
    val count get() = all.size
    fun level(n: Int) = all.getOrNull(n - 1)
    fun next(stars: Map<Int, Int>): Int = all.firstOrNull { (stars[it.id] ?: 0) == 0 }?.number ?: count
}
