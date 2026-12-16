package com.pianopro.core.notation

import com.pianopro.core.model.Hand
import com.pianopro.core.model.Score
import com.pianopro.core.model.TempoChange
import kotlinx.serialization.Serializable
import kotlin.random.Random

/**
 * Una pieza escrita a mano (o generada) en [SimpleNotation], con una línea por mano.
 * Es el material de lectura de la Escuela: lecturas graduadas y pruebas a primera vista.
 */
@Serializable
data class WrittenSpec(
    val rh: String = "",
    val lh: String = "",
    val beats: Int = 4,
    val tempo: Double = 72.0,
    val keyFifths: Int = 0,
    val minor: Boolean = false,
)

object WrittenPiece {
    fun build(spec: WrittenSpec, title: String): Score {
        val mb = spec.beats.toDouble()
        val rh = if (spec.rh.isBlank()) emptyList() else SimpleNotation.parse(spec.rh, Hand.RIGHT, mb, velocity = 82)
        val lh = if (spec.lh.isBlank()) emptyList() else SimpleNotation.parse(spec.lh, Hand.LEFT, mb, velocity = 70)
        return Score(title, (rh + lh).sortedWith(compareBy({ it.startBeat }, { it.pitch })), listOf(TempoChange(0.0, spec.tempo)),
            beatsPerMeasureNum = spec.beats, beatUnit = 4, keyFifths = spec.keyFifths, minor = spec.minor)
    }
}

/** Quién toca en una lectura generada. */
enum class ReadingHands(val label: String) {
    MD("mano derecha"),
    MI("mano izquierda"),
    ALTERNAS("manos alternas"),
    /** Melodía en la derecha y una nota larga por compás (tónica o dominante) en la izquierda. */
    BORDON("melodía y bajo"),
    /** Melodía en la derecha y bajo en blancas (fundamental y quinta) en la izquierda. */
    BLANCAS("melodía y bajo en blancas"),
    /** Melodía en la derecha y quintas (fundamental + quinta juntas) en la izquierda. */
    QUINTAS("melodía y quintas"),
    /** Melodía en la izquierda y notas largas en la derecha. */
    MELODIA_MI("melodía en la izquierda"),
}

/**
 * Lecturas graduadas generadas, como las de los libros de lectura a primera vista: frases de 4 compases
 * (pregunta y respuesta), la segunda empieza igual que la primera, la primera acaba en la dominante y la segunda en la tónica.
 * La melodía va casi siempre por grados conjuntos, con algún salto, y solo usa las notas y ritmos permitidos para el nivel.
 * Con la misma semilla sale siempre la misma pieza (así el progreso no se pierde).
 */
object ReadingGenerator {
    /** Ritmos de un compás de 4/4 por dificultad (se acumulan). */
    val R_BLANCAS = listOf("h h", "w")
    val R_NEGRAS = listOf("q q h", "h q q", "q q q q", "q h q")
    val R_SILENCIOS = listOf("q q q rq", "q rq q q", "h q rq", "q q rh")
    val R_CORCHEAS = listOf("e e q q q", "q e e q q", "q q e e q", "e e e e h", "q q e e e e")
    val R_PUNTILLO = listOf("q. e q q", "q. e h", "h q. e")
    /** Y de 3/4. */
    val T_BASE = listOf("h q", "q q q", "h.", "q h")
    val T_CORCHEAS = listOf("e e q q", "q e e q", "q q e e")
    val T_PUNTILLO = listOf("q. e q")

    private val NAMES = arrayOf("C", "C#", "D", "Eb", "E", "F", "F#", "G", "Ab", "A", "Bb", "B")
    private fun nameOf(p: Int): String = NAMES[p % 12] + (p / 12 - 1)

    /**
     * [rhPool]/[lhPool]: las notas de cada mano en orden ascendente; la primera es la tónica de la posición.
     * [rhythms]: ritmos de compás permitidos. [bars] múltiplo de 4.
     */
    fun generate(seed: Int, hands: ReadingHands, rhPool: List<String>, lhPool: List<String>, rhythms: List<String>,
                 beats: Int = 4, bars: Int = 8, tempo: Double = 72.0, keyFifths: Int = 0, minor: Boolean = false, maxLeap: Int = 2,
                 focus: List<String> = emptyList()): WrittenSpec {
        val rnd = Random(seed * 7919 + 17)
        val rp = rhPool.map { SimpleNotation.pitchOf(it) }
        val lp = lhPool.map { SimpleNotation.pitchOf(it) }
        val melodyPool = if (hands == ReadingHands.MI || hands == ReadingHands.MELODIA_MI) lp else rp
        val endsLong = rhythms.filter { r -> r.split(" ").last().let { it.startsWith("h") || it.startsWith("w") } }.ifEmpty { listOf(whole(beats)) }
        val finalBar = if (beats != 4) whole(beats) else listOf("w", "h h").first { it in rhythms || it == "w" }

        // Ritmos: compases 1-2 = motivo, que se repite en 5-6; 4 y 8 acaban con nota larga
        // Los ritmos nuevos de la unidad ([focus]) salen a menudo, y siempre en los compases 2 y 3 de cada frase
        val rhythmOf = MutableList(bars) { b -> if (focus.isNotEmpty() && (b % 4 == 2 || rnd.nextDouble() < 0.4)) focus.random(rnd) else rhythms.random(rnd) }
        for (b in 0 until bars) {
            if (b % 4 == 3) rhythmOf[b] = if (b == bars - 1) finalBar else endsLong.random(rnd)
            if (b % 8 >= 4 && b % 8 <= 5) rhythmOf[b] = rhythmOf[b - 4]
        }
        // Grados de la posición (índices en el pool): 0 = tónica, 4 = dominante (o 2 si el pool es corto)
        val dom = if (melodyPool.size > 4) 4 else melodyPool.size - 1
        val degrees = mutableListOf<List<Int>>()   // por compás, un índice por nota sonora
        var cur = listOf(0, 2, 4).filter { it < melodyPool.size }.random(rnd)
        for (b in 0 until bars) {
            val count = rhythmOf[b].split(" ").count { !it.startsWith("r") }
            if (b % 8 in 4..5 && b >= 4) { degrees += degrees[b - 4]; cur = degrees[b - 4].lastOrNull() ?: cur; continue }
            val bar = mutableListOf<Int>()
            val phraseEnd = b % 4 == 3
            val target = if (b == bars - 1) 0 else if (phraseEnd) (if (b % 8 == 3) dom else 0) else null
            for (i in 0 until count) {
                val last = i == count - 1
                if (phraseEnd && last && target != null) { bar += target; cur = target; continue }
                if (phraseEnd && i == count - 2 && target != null) {
                    // Acercarse a la nota final por grado conjunto
                    val near = listOf(target + 1, target - 1).filter { it in melodyPool.indices }
                    cur = near.minByOrNull { kotlin.math.abs(it - cur) } ?: cur
                    bar += cur; continue
                }
                val r = rnd.nextDouble()
                val step = when {
                    r < 0.15 -> 0
                    r < 0.75 -> 1
                    r < 0.95 -> minOf(2, maxLeap)
                    else -> maxLeap
                }
                var dir = if (rnd.nextBoolean()) 1 else -1
                if (cur + dir * step !in melodyPool.indices) dir = -dir
                cur = (cur + dir * step).coerceIn(0, melodyPool.lastIndex)
                bar += cur
            }
            degrees += bar
        }

        fun line(pool: List<Int>, barFilter: (Int) -> Boolean): String = (0 until bars).joinToString(" | ") { b ->
            if (!barFilter(b)) restBar(beats) else {
                var k = 0
                rhythmOf[b].split(" ").joinToString(" ") { tok -> if (tok.startsWith("r")) tok else nameOf(pool[degrees[b][k++].coerceAtMost(pool.lastIndex)]) + tok }
            }
        }
        // Armonía por compás: I o V según las notas de la melodía (V en las semicadencias)
        val five = melodyPool.size > 4
        fun chordOf(b: Int): Int {
            if (b == bars - 1) return 0
            if (b % 8 == 3) return 4
            val ds = degrees[b]
            val inV = ds.count { it == 4 || it == 1 || it == 3 }
            val inI = ds.count { it == 0 || it == 2 || it == 4 }
            return if (inV > inI) 4 else 0
        }
        fun bass(pool: List<Int>, b: Int, kind: ReadingHands): String {
            val root = pool[0]
            val fifth = pool[minOf(4, pool.lastIndex)]
            val c = chordOf(b)
            if (b == bars - 1 && kind != ReadingHands.QUINTAS) return nameOf(root) + (whole(beats))
            return when (kind) {
                ReadingHands.BORDON -> nameOf(if (c == 0) root else fifth) + (whole(beats))
                ReadingHands.BLANCAS -> if (beats != 4) nameOf(if (c == 0) root else fifth) + whole(beats) + " "
                    else if (c == 0) "${nameOf(root)}h ${nameOf(if (five) fifth else root)}h" else "${nameOf(fifth)}h ${nameOf(pool[1])}h"
                ReadingHands.QUINTAS -> (if (c == 0) "${nameOf(root)}+${nameOf(fifth)}" else "${nameOf(pool[1])}+${nameOf(fifth)}") + (whole(beats))
                else -> restBar(beats)
            }.trim()
        }
        val (rh, lh) = when (hands) {
            ReadingHands.MD -> line(rp) { true } to ""
            ReadingHands.MI -> "" to line(lp) { true }
            ReadingHands.ALTERNAS -> line(rp) { (it / 2) % 2 == 0 } to line(lp) { (it / 2) % 2 == 1 }
            ReadingHands.BORDON, ReadingHands.BLANCAS, ReadingHands.QUINTAS -> line(rp) { true } to (0 until bars).joinToString(" | ") { bass(lp, it, hands) }
            ReadingHands.MELODIA_MI -> (0 until bars).joinToString(" | ") { b ->
                val c = chordOf(b); nameOf(if (c == 0) rp[minOf(2, rp.lastIndex)] else rp[minOf(1, rp.lastIndex)]) + (whole(beats))
            } to line(lp) { true }
        }
        return WrittenSpec(rh, lh, beats, tempo, keyFifths, minor)
    }

    private fun restBar(beats: Int) = "r" + whole(beats)
    /** Una nota que llena el compás: redonda (4/4), blanca con puntillo (3/4) o blanca (2/4). */
    private fun whole(beats: Int) = when (beats) { 2 -> "h"; 3 -> "h."; else -> "w" }
}
