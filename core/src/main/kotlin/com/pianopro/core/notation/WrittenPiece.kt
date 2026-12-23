package com.pianopro.core.notation

import com.pianopro.core.model.Hand
import com.pianopro.core.model.MarkKind
import com.pianopro.core.model.Score
import com.pianopro.core.model.ScoreMark
import com.pianopro.core.model.ScoreNote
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
    /** Matiz de cada frase de cuatro compases: "p", "mp", "mf", "f", "<" (de piano a forte) o ">" (de forte a piano); vacío = sin matices. */
    val dinamica: List<String> = emptyList(),
    /** Articulación de la melodía en cada frase: "l" = ligada (una ligadura cada dos compases), "s" = staccato; otra cosa = sin indicar. */
    val articulacion: List<String> = emptyList(),
    /** true si se evalúan los matices (la unidad trata de ellos); si no, se escriben pero no impiden superar la lectura. */
    val evaluarMatices: Boolean = false,
)

object WrittenPiece {
    private const val STACCATO = 0.45
    fun build(spec: WrittenSpec, title: String): Score {
        val mb = spec.beats.toDouble()
        val rh = if (spec.rh.isBlank()) emptyList() else SimpleNotation.parse(spec.rh, Hand.RIGHT, mb, velocity = 82)
        val lh = if (spec.lh.isBlank()) emptyList() else SimpleNotation.parse(spec.lh, Hand.LEFT, mb, velocity = 70)
        val marks = mutableListOf<ScoreMark>()
        val notes = (articulate(rh, spec, mb, marks) + articulate(lh, spec, mb, marks)).map { shade(it, spec, mb) }
        if (notes.isNotEmpty()) dynamics(notes, spec, mb, marks)
        return Score(title, notes.sortedWith(compareBy({ it.startBeat }, { it.pitch })), listOf(TempoChange(0.0, spec.tempo)),
            beatsPerMeasureNum = spec.beats, beatUnit = 4, keyFifths = spec.keyFifths, minor = spec.minor, marks = marks)
    }

    /** Ligaduras y staccato de una mano: solo donde lleva la melodía (tres notas o más en dos compases), no en el bajo. */
    private fun articulate(hand: List<ScoreNote>, spec: WrittenSpec, mb: Double, marks: MutableList<ScoreMark>): List<ScoreNote> {
        if (hand.isEmpty() || spec.articulacion.isEmpty()) return hand
        return hand.groupBy { (it.startBeat / (2 * mb) + 1e-6).toInt() }.toSortedMap().flatMap { (pair, ns) ->
            val art = spec.articulacion[(pair / 2) % spec.articulacion.size]
            when {
                ns.map { it.startBeat }.distinct().size < 3 -> ns
                ns.all { it.durationBeats >= 2 - 1e-6 } -> ns   // un bajo en blancas acompaña: sin ligaduras que choquen con las de la melodía
                art == "l" -> {
                    marks += slurs(ns); ns
                }
                art == "s" -> ns.map { n ->
                    if (n.durationBeats > 1.0 + 1e-6 || n.durationBeats < 0.5 - 1e-6) n
                    else { marks += ScoreMark(MarkKind.STACCATO, n.startBeat, n.startBeat + n.durationBeats, n.hand); n.copy(durationBeats = n.durationBeats * STACCATO) }
                }
                else -> ns
            }
        }
    }

    /** Ligaduras de una melodía [ns]. Se cortan en los silencios y en las notas repetidas: ahí el sonido se separa. */
    internal fun slurs(ns: List<ScoreNote>): List<ScoreMark> {
        val out = mutableListOf<ScoreMark>()
        val run = mutableListOf<ScoreNote>()
        fun close() { if (run.size > 1) out += ScoreMark(MarkKind.LIGADURA, run.first().startBeat, run.last().startBeat, run.first().hand); run.clear() }
        for (n in ns) {
            val prev = run.lastOrNull()
            if (prev != null && (n.startBeat - (prev.startBeat + prev.durationBeats) > 1e-6 || n.pitch == prev.pitch)) close()
            run += n
        }
        close()
        return out
    }

    private fun phrase(beat: Double, mb: Double) = (beat / (4 * mb) + 1e-6).toInt()

    /** Fuerza de cada nota según el matiz de su frase. Sin evaluar, la diferencia es la justa para que se oiga al escucharla. */
    private fun shade(n: ScoreNote, spec: WrittenSpec, mb: Double): ScoreNote {
        if (spec.dinamica.isEmpty()) return n
        val ph = phrase(n.startBeat, mb)
        val at = (n.startBeat - ph * 4 * mb) / (4 * mb)
        val level = when (spec.dinamica[ph % spec.dinamica.size]) { "p" -> -1.0; "mp" -> -0.4; "f" -> 1.0; "<" -> 2 * at - 1; ">" -> 1 - 2 * at; else -> 0.0 }
        return n.copy(velocity = (n.velocity - 4 + level * if (spec.evaluarMatices) 24 else 5).toInt())
    }

    /** Los matices se escriben una sola vez, junto a la mano que empieza la frase (la derecha, si suenan las dos). */
    private fun dynamics(notes: List<ScoreNote>, spec: WrittenSpec, mb: Double, marks: MutableList<ScoreMark>) {
        if (spec.dinamica.isEmpty()) return
        var before = ""
        for ((ph, ns) in notes.groupBy { phrase(it.startBeat, mb) }.toSortedMap()) {
            fun at(beat: Double) = ns.filter { it.startBeat == beat }.let { l -> l.firstOrNull { it.hand == Hand.RIGHT } ?: l.first() }
            val first = at(ns.minOf { it.startBeat }); val last = at(ns.maxOf { it.startBeat })
            val d = spec.dinamica[ph % spec.dinamica.size]
            fun gradual(from: MarkKind, wedge: MarkKind, to: MarkKind) {
                if (KIND[before] != from) marks += ScoreMark(from, first.startBeat, hand = first.hand)
                if (last.startBeat <= first.startBeat) return
                marks += ScoreMark(wedge, first.startBeat, last.startBeat, first.hand)
                marks += ScoreMark(to, last.startBeat, hand = last.hand)
            }
            when (d) {
                "<" -> gradual(MarkKind.P, MarkKind.CRESC, MarkKind.F)
                ">" -> gradual(MarkKind.F, MarkKind.DIM, MarkKind.P)
                before -> {}
                else -> KIND[d]?.let { marks += ScoreMark(it, first.startBeat, hand = first.hand) }
            }
            before = when (d) { "<" -> "f"; ">" -> "p"; else -> d }
        }
    }
    private val KIND = mapOf("p" to MarkKind.P, "mp" to MarkKind.MP, "mf" to MarkKind.MF, "f" to MarkKind.F)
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
