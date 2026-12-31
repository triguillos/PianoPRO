package com.pianopro.core.game

/** Un acorde de los juegos: su cifrado, cómo se llama y sus notas en posición fundamental, con los dedos de cada mano. */
class GameChord private constructor(val symbol: String, val root: Int, val quality: Quality) {
    enum class Quality(val suffix: String, val spoken: String, val steps: List<Int>, val how: String) {
        MAYOR("", "mayor", listOf(0, 4, 7), "Desde la primera nota sube 4 teclas (contando blancas y negras) y luego 3 más. Suena abierto y alegre."),
        MENOR("m", "menor", listOf(0, 3, 7), "Desde la primera nota sube 3 teclas (contando blancas y negras) y luego 4 más. Suena más recogido que el mayor."),
        SEPTIMA("7", "séptima", listOf(0, 4, 7, 10), "Es el acorde mayor con una nota más, 3 teclas por encima de la última. Suena a que falta algo: pide volver a casa."),
        MAYOR7("maj7", "mayor séptima", listOf(0, 4, 7, 11), "Es el acorde mayor con una nota más, 4 teclas por encima de la última. Suena dulce y soñador."),
        MENOR7("m7", "menor séptima", listOf(0, 3, 7, 10), "Es el acorde menor con una nota más, 3 teclas por encima de la última. Suena suave."),
    }

    val notes: Set<Int> = quality.steps.map { (root + it) % 12 }.toSet()
    /** «Fa mayor». */
    val name = "${NAMES.getValue(symbol.removeSuffix(quality.suffix))} ${quality.spoken}"
    /** Las teclas en posición fundamental, cerca del Do central, y sus nombres. */
    val keys: List<Int> = quality.steps.map { root + (if (root >= 9) 48 else 60) + it }
    val noteNames: List<String> = keys.map { noteName(it % 12, flats = 'b' in symbol) }
    val fingersRight = if (keys.size == 4) listOf(1, 2, 3, 5) else listOf(1, 3, 5)
    val fingersLeft = if (keys.size == 4) listOf(5, 3, 2, 1) else listOf(5, 3, 1)

    /** Las teclas que se enseñan, con su dedo: el acorde y, a dos manos, el bajo en la izquierda. */
    fun fingering(hands: GameHands): Map<Int, Int> = keys.zip(fingersRight).toMap() + if (hands == GameHands.DOS) mapOf(bassKey to 5) else emptyMap()
    /** El bajo de la izquierda: la nota que da nombre al acorde, en grave. */
    val bassKey = 36 + root

    override fun toString() = symbol

    companion object {
        private val NAMES = mapOf("C" to "Do", "D" to "Re", "E" to "Mi", "F" to "Fa", "G" to "Sol", "A" to "La", "B" to "Si", "Bb" to "Si bemol")
        private val ROOTS = mapOf("C" to 0, "D" to 2, "E" to 4, "F" to 5, "G" to 7, "A" to 9, "B" to 11, "Bb" to 10)
        private val SHARP = listOf("Do", "Do♯", "Re", "Re♯", "Mi", "Fa", "Fa♯", "Sol", "Sol♯", "La", "La♯", "Si")
        private val FLAT = listOf("Do", "Re♭", "Re", "Mi♭", "Mi", "Fa", "Sol♭", "Sol", "La♭", "La", "Si♭", "Si")
        private fun noteName(pc: Int, flats: Boolean) = (if (flats) FLAT else SHARP)[pc]

        fun of(symbol: String): GameChord {
            val base = if (symbol.length > 1 && symbol[1] == 'b') symbol.take(2) else symbol.take(1)
            val q = Quality.entries.first { it.suffix == symbol.removePrefix(base) }
            return GameChord(symbol, ROOTS.getValue(base), q)
        }
    }
}

/** Con qué se toca: el acorde con una mano, o como en «Piano moderno», el acorde con la derecha y el bajo con la izquierda. */
enum class GameHands { UNA, DOS }

/**
 * Las teclas que se están apretando, para saber si forman el acorde pedido. Vale en cualquier octava y con las notas en
 * cualquier orden; no vale con notas de más ni con un acorde que ya se tenía apretado de antes. Los tiempos van en pulsos.
 */
class ChordEar {
    enum class Verdict { NADA, BIEN, OTRO, FALTA_BAJO }
    private val held = HashMap<Int, Double>()
    fun down(pitch: Int, at: Double) { held[pitch] = at }
    fun up(pitch: Int) { held.remove(pitch) }
    fun clear() = held.clear()

    /** Qué se está tocando frente a lo que se pide. A dos manos hace falta además el bajo, por debajo del acorde. A una, un bajo de más no molesta. */
    fun judge(c: GameChord, since: Double, hands: GameHands = GameHands.UNA): Verdict {
        if (held.size < c.notes.size) return Verdict.NADA
        if (held.keys.mapTo(HashSet()) { it % 12 } != c.notes) return Verdict.OTRO
        if (!c.notes.all { n -> held.any { (p, at) -> p % 12 == n && at >= since } }) return Verdict.NADA
        val sorted = held.keys.sorted()
        val withBass = sorted[0] % 12 == c.root && sorted.drop(1).mapTo(HashSet()) { it % 12 } == c.notes
        return if (hands == GameHands.DOS && !withBass) Verdict.FALTA_BAJO else Verdict.BIEN
    }
    fun plays(c: GameChord, since: Double, hands: GameHands = GameHands.UNA) = judge(c, since, hands) == Verdict.BIEN
}
