package com.pianopro.core.game

/**
 * Un acorde de los juegos: su cifrado, cómo se llama y sus notas, con los dedos de cada mano. Con barra (C/E) es una inversión: el
 * mismo acorde ([plain]) con otra de sus notas, la de detrás de la barra, en el bajo.
 */
class GameChord private constructor(val symbol: String, val root: Int, val quality: Quality, /** El mismo sin inversión (null = ya lo es). */ private val base: GameChord?, /** Nota del bajo. */ val bass: Int) {
    enum class Quality(val suffix: String, val spoken: String, val steps: List<Int>, val how: String) {
        MAYOR("", "mayor", listOf(0, 4, 7), "Desde la primera nota sube 4 teclas (contando blancas y negras) y luego 3 más. Suena abierto y alegre."),
        MENOR("m", "menor", listOf(0, 3, 7), "Desde la primera nota sube 3 teclas (contando blancas y negras) y luego 4 más. Suena más recogido que el mayor."),
        SEPTIMA("7", "séptima", listOf(0, 4, 7, 10), "Es el acorde mayor con una nota más, 3 teclas por encima de la última. Suena a que falta algo: pide volver a casa."),
        MAYOR7("maj7", "mayor séptima", listOf(0, 4, 7, 11), "Es el acorde mayor con una nota más, 4 teclas por encima de la última. Suena dulce y soñador."),
        MENOR7("m7", "menor séptima", listOf(0, 3, 7, 10), "Es el acorde menor con una nota más, 3 teclas por encima de la última. Suena suave."),
    }

    val notes: Set<Int> = quality.steps.map { (root + it) % 12 }.toSet()
    val plain get() = base ?: this
    /** Cuántas notas del acorde han pasado arriba: 0 = posición fundamental, 1 = primera inversión, 2 = segunda. */
    val inversion = quality.steps.indexOfFirst { (root + it) % 12 == bass }
    /** «Fa mayor». */
    val name: String = base?.name ?: "${NAMES.getValue(symbol.removeSuffix(quality.suffix))} ${quality.spoken}"
    /** Las teclas, de abajo arriba y cerca del Do central, y sus nombres. */
    val keys: List<Int> = quality.steps.map { root + (if (root >= 9) 48 else 60) + it }.let { k -> k.drop(inversion) + k.take(inversion).map { it + 12 } }
        .let { k -> if (k.last() > 77) k.map { it - 12 } else k }
    val noteNames: List<String> = keys.map { noteName(it % 12, flats = 'b' in symbol) }
    val bassName get() = noteNames[0]
    /** Con cuatro notas, una por dedo. En las inversiones, el hueco grande decide: 1-2-5 en la primera con la derecha y 5-2-1 en la segunda con la izquierda. */
    val fingersRight = if (keys.size == 4) listOf(1, 2, 3, 5) else if (inversion == 1) listOf(1, 2, 5) else listOf(1, 3, 5)
    val fingersLeft = if (keys.size == 4) listOf(5, 3, 2, 1) else if (inversion == 2) listOf(5, 2, 1) else listOf(5, 3, 1)
    /** Cómo se hace, para contarlo antes de tocarlo. */
    val how: String = if (base == null) quality.how else "Es el ${base.symbol} de siempre, con las mismas notas, pero con ${bassName} abajo. " +
        "La barra se lee «con bajo en»: lo que va detrás es la nota más grave. Se llama ${if (inversion == 1) "primera" else "segunda"} inversión y sirve para cambiar de acorde sin saltar."

    /**
     * Las teclas con su dedo: donde se pide ([octave], o cerca del Do central) y, a dos manos, con el bajo en la izquierda. Entonces la
     * inversión la hace el bajo, y la derecha toca el acorde como siempre.
     */
    fun fingering(octave: Int? = null, hands: GameHands = GameHands.UNA): Map<Int, Int> {
        if (hands == GameHands.DOS && base != null) return base.fingering(octave) + mapOf(bassKey to 5)
        val shift = if (octave == null) 0 else 12 * (octave + 1) + bass - keys[0]
        return keys.map { it + shift }.zip(fingersRight).toMap() + if (hands == GameHands.DOS) mapOf(bassKey to 5) else emptyMap()
    }
    /** El bajo de la izquierda, en grave: la nota que da nombre al acorde o, si es una inversión, la de detrás de la barra. */
    val bassKey = 36 + bass

    override fun toString() = symbol

    companion object {
        private val NAMES = mapOf("C" to "Do", "D" to "Re", "E" to "Mi", "F" to "Fa", "G" to "Sol", "A" to "La", "B" to "Si", "Bb" to "Si bemol")
        private val ROOTS = mapOf("C" to 0, "D" to 2, "E" to 4, "F" to 5, "F#" to 6, "G" to 7, "A" to 9, "B" to 11, "Bb" to 10)
        private val SHARP = listOf("Do", "Do♯", "Re", "Re♯", "Mi", "Fa", "Fa♯", "Sol", "Sol♯", "La", "La♯", "Si")
        private val FLAT = listOf("Do", "Re♭", "Re", "Mi♭", "Mi", "Fa", "Sol♭", "Sol", "La♭", "La", "Si♭", "Si")
        private fun noteName(pc: Int, flats: Boolean) = (if (flats) FLAT else SHARP)[pc]

        fun of(symbol: String): GameChord {
            if ('/' in symbol) { val c = of(symbol.substringBefore('/')); return GameChord(symbol, c.root, c.quality, c, ROOTS.getValue(symbol.substringAfter('/'))) }
            val letter = if (symbol.length > 1 && symbol[1] == 'b') symbol.take(2) else symbol.take(1)
            val q = Quality.entries.first { it.suffix == symbol.removePrefix(letter) }
            return GameChord(symbol, ROOTS.getValue(letter), q, null, ROOTS.getValue(letter))
        }
    }
}

/** Con qué se toca: el acorde con una mano, o como en «Piano moderno», el acorde con la derecha y el bajo con la izquierda. */
enum class GameHands { UNA, DOS }

/**
 * Las teclas que se están apretando, para saber si forman el acorde pedido. Vale con las notas en cualquier orden y, si no se pide
 * una octava, en cualquier sitio; no vale con notas de más ni con un acorde que ya se tenía apretado de antes. Los tiempos van en pulsos.
 */
class ChordEar {
    enum class Verdict { NADA, BIEN, OTRO, OTRA_OCTAVA, FALTA_BAJO, OTRO_BAJO }
    private val held = HashMap<Int, Double>()
    fun down(pitch: Int, at: Double) { held[pitch] = at }
    fun up(pitch: Int) { held.remove(pitch) }
    fun clear() = held.clear()

    /**
     * Qué se está tocando frente a lo que se pide. La octava es la de la nota más baja del acorde (de Do a Si; la 4 empieza en el Do
     * central). A dos manos hace falta además el bajo, por debajo del acorde. En una inversión (C/E), la nota más grave tiene que ser la suya;
     * sin barra vale cualquier posición.
     */
    fun judge(c: GameChord, since: Double, octave: Int? = null, hands: GameHands = GameHands.UNA): Verdict {
        if (held.size < c.notes.size) return Verdict.NADA
        if (held.keys.mapTo(HashSet()) { it % 12 } != c.notes) return Verdict.OTRO
        if (!c.notes.all { n -> held.any { (p, at) -> p % 12 == n && at >= since } }) return Verdict.NADA
        val sorted = held.keys.sorted()
        val withBass = sorted[0] % 12 == c.bass && sorted.drop(1).mapTo(HashSet()) { it % 12 } == c.notes
        if (hands == GameHands.DOS && !withBass) return Verdict.FALTA_BAJO
        if (c.inversion > 0 && sorted[0] % 12 != c.bass) return Verdict.OTRO_BAJO
        // A una mano, un bajo de más en la izquierda no molesta
        val lowest = if (withBass) sorted[1] else sorted[0]
        return if (octave != null && lowest / 12 - 1 != octave) Verdict.OTRA_OCTAVA else Verdict.BIEN
    }
    fun plays(c: GameChord, since: Double, octave: Int? = null, hands: GameHands = GameHands.UNA) = judge(c, since, octave, hands) == Verdict.BIEN
}
