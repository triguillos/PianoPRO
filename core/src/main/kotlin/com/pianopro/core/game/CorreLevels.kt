package com.pianopro.core.game

/** Unas teclas donde se queda la mano, con sus dedos, y los pasos y saltos que se practican en ellas. */
class RunPlace(val key: GameScale, /** Grados de la escala, desde 0 = tónica; el 7 es la tónica de arriba. */ private val degrees: List<Int>, val fingersRight: List<Int>, val fingersLeft: List<Int>,
               /** Lo nuevo. */ val title: String, val tip: String, /** Trocitos de cuatro notas. */ val cells: List<List<Int>>) {
    private fun semis(d: Int) = key.steps[d % 7] + 12 * (d / 7)
    /** Semitonos desde la nota más grave. */
    val rel: List<Int> = degrees.map { semis(it) - semis(degrees[0]) }
    val names: List<String> = degrees.map { key.noteNames[it % 7] }
    private val low = (key.tonic + semis(degrees[0])) % 12
    val right = (if (low >= 9) 48 else 60) + low; val left = right - 12

    /** De qué tamaño es el paso entre dos notas: 2 = segunda, 3 = tercera… */
    fun interval(a: Int, b: Int) = kotlin.math.abs(degrees[a] - degrees[b]) + 1
    /** El salto más ancho que se practica. */
    val widest get() = cells.maxOf { c -> c.zipWithNext().maxOf { interval(it.first, it.second) } }
    fun keys(k: Int, hand: ScaleHand): Map<Int, Int> = buildMap {
        if (hand != ScaleHand.DERECHA) put(left + rel[k], fingersLeft[k])
        if (hand != ScaleHand.IZQUIERDA) put(right + rel[k], fingersRight[k])
    }
    companion object {
        val INTERVALS = listOf("", "la misma", "segunda", "tercera", "cuarta", "quinta", "sexta", "séptima", "octava")
    }
}

/** Una pantalla de «Corre, Hator». */
class CorreLevel(val number: Int, val speed: GameSpeed, val place: RunPlace, val phrases: Int, /** Lo que dura cada nota. */ val step: Double, val bpm: Double) {
    val id get() = number
    val fresh get() = speed == GameSpeed.LENTA
    /** Notas de cada carrera: siempre queda al menos un pulso para respirar. */
    val notesPerPhrase = (7 / step).toInt().let { if (step < 1) it - 1 else it }
    /** Notas de cada carrera que se perdonan. */
    val slack = if (step < 1) 3 else 1
}

/** Las pantallas: primero correr, luego saltos cada vez más anchos. */
object CorreLevels {
    private val DO = GameScale(0); private val SOL = GameScale(7); private val FA = GameScale(5); private val RE = GameScale(2)
    private val LAM = GameScale(9, minor = true); private val REM = GameScale(2, minor = true)
    private val UP = listOf(1, 2, 3, 4, 5); private val DOWN = UP.reversed()
    private val FIVE = listOf(0, 1, 2, 3, 4)
    private val places = listOf(
        RunPlace(DO, FIVE, UP, DOWN, "Correr: notas seguidas", "Un dedo por tecla y todas las notas igual de largas. Suelta cada tecla justo cuando toques la siguiente.",
            listOf(listOf(0, 1, 2, 3), listOf(4, 3, 2, 1), listOf(2, 3, 4, 3), listOf(2, 1, 0, 1), listOf(1, 2, 3, 2), listOf(3, 2, 1, 2))),
        RunPlace(DO, FIVE, UP, DOWN, "Saltos de tercera", "Una tercera se salta una tecla blanca: Do y Mi. Se hace con un dedo sí y otro no, sin mover la mano.",
            listOf(listOf(0, 2, 1, 3), listOf(4, 2, 3, 1), listOf(2, 4, 3, 1), listOf(2, 0, 1, 3), listOf(0, 2, 4, 2), listOf(1, 3, 2, 4))),
        RunPlace(SOL, FIVE, UP, DOWN, "Saltos de cuarta", "Una cuarta se salta dos teclas: Sol y Do. Con la mano quieta, del 1 al 4 o del 2 al 5.",
            listOf(listOf(0, 3, 2, 1), listOf(1, 4, 3, 2), listOf(3, 0, 1, 2), listOf(4, 1, 2, 3), listOf(0, 3, 1, 4), listOf(4, 1, 3, 0))),
        RunPlace(FA, FIVE, UP, DOWN, "Saltos de quinta", "Una quinta va de un extremo de la mano al otro: del pulgar al meñique. Gira un poco la muñeca, como al abrir una puerta.",
            listOf(listOf(0, 4, 3, 2), listOf(4, 0, 1, 2), listOf(0, 4, 0, 1), listOf(4, 0, 4, 3), listOf(2, 0, 4, 2), listOf(2, 4, 0, 2))),
        RunPlace(RE, FIVE, UP, DOWN, "Correr y saltar, mezclado", "Pasos y saltos, y un Fa♯ en tecla negra. Mira siempre la plataforma siguiente, no la que ya estás pisando.",
            listOf(listOf(0, 1, 2, 4), listOf(4, 3, 2, 0), listOf(0, 3, 4, 2), listOf(4, 1, 0, 2), listOf(2, 3, 4, 0), listOf(2, 1, 0, 4))),
        RunPlace(DO, listOf(0, 1, 2, 4, 5), UP, DOWN, "Saltos de sexta", "Para una sexta, de Do a La, la mano se abre un poco más que los cinco dedos. Ábrela antes de saltar, sin tensarla.",
            listOf(listOf(0, 4, 3, 2), listOf(4, 0, 1, 2), listOf(2, 4, 0, 1), listOf(3, 4, 0, 2), listOf(0, 4, 2, 0), listOf(4, 0, 2, 4))),
        RunPlace(DO, listOf(4, 6, 8, 10), listOf(1, 2, 3, 5), listOf(5, 3, 2, 1), "Saltos de séptima", "Sol, Si, Re y Fa: de Sol a Fa hay una séptima. Suena a que falta algo, y pide volver a casa.",
            listOf(listOf(0, 1, 2, 3), listOf(3, 2, 1, 0), listOf(0, 3, 2, 1), listOf(3, 0, 1, 2), listOf(1, 0, 3, 2), listOf(2, 3, 0, 1))),
        RunPlace(DO, listOf(0, 2, 4, 7), listOf(1, 2, 3, 5), listOf(5, 3, 2, 1), "Saltos de octava", "La misma nota, más arriba. Si no llegas abriendo la mano, no la fuerces: déjala ir de una tecla a la otra.",
            listOf(listOf(0, 1, 2, 3), listOf(3, 2, 1, 0), listOf(0, 3, 0, 1), listOf(3, 0, 3, 2), listOf(2, 3, 0, 1), listOf(1, 0, 3, 2))),
        RunPlace(LAM, FIVE, UP, DOWN, "Todo mezclado, en La menor", "Las cinco notas de La menor, todas blancas. Que los saltos suenen igual de suaves que los pasos.",
            listOf(listOf(0, 2, 4, 3), listOf(4, 1, 2, 0), listOf(0, 4, 3, 1), listOf(2, 3, 0, 1), listOf(4, 2, 0, 3), listOf(1, 4, 0, 2))),
        RunPlace(REM, listOf(0, 1, 2, 4, 5), UP, DOWN, "Sextas, en Re menor", "De Re a Si♭, la sexta es un poco más estrecha y acaba en tecla negra, a la que llega el dedo de fuera.",
            listOf(listOf(0, 4, 3, 2), listOf(4, 0, 2, 3), listOf(1, 2, 4, 3), listOf(3, 4, 0, 1), listOf(0, 3, 4, 2), listOf(4, 3, 0, 2))),
        RunPlace(RE, listOf(0, 2, 4, 7), listOf(1, 2, 3, 5), listOf(5, 3, 2, 1), "Octavas, en Re mayor", "El acorde de Re partido en saltos, con el Fa♯ en negra. La muñeca acompaña a la mano, de lado a lado.",
            listOf(listOf(0, 1, 2, 3), listOf(3, 1, 2, 0), listOf(0, 3, 2, 1), listOf(3, 0, 1, 2), listOf(1, 3, 0, 2), listOf(2, 0, 3, 1))),
        RunPlace(SOL, listOf(0, 1, 2, 4, 7), listOf(1, 2, 3, 4, 5), listOf(5, 4, 3, 2, 1), "La gran carrera", "Pasos, terceras, cuartas y octavas, todo junto. Ya sabes hacer cada cosa: confía en la mano y no corras de más.",
            listOf(listOf(0, 1, 2, 3), listOf(4, 3, 2, 1), listOf(0, 4, 3, 2), listOf(4, 0, 1, 2), listOf(2, 3, 4, 0), listOf(1, 3, 0, 4))),
    )
    val all: List<CorreLevel> = places.flatMapIndexed { w, p ->
        listOf(CorreLevel(w * 3 + 1, GameSpeed.LENTA, p, 5, 1.0, 58.0 + w * 0.5), CorreLevel(w * 3 + 2, GameSpeed.MEDIA, p, 7, 1.0, 88.0 + w), CorreLevel(w * 3 + 3, GameSpeed.RAPIDA, p, 7, 0.5, 62.0 + w * 0.5))
    }
    fun level(n: Int) = all.getOrNull(n - 1)
}
