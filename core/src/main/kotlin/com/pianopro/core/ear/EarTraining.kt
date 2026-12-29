package com.pianopro.core.ear

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.random.Random

/** Tipo de ejercicio de oído y ritmo. */
@Serializable
enum class EarKind(val label: String) {
    /** Suena un acorde: ¿mayor, menor, séptima…? */
    CALIDAD("Reconocer acordes"),
    /** Tras la cadencia de Do mayor suena un acorde: ¿qué grado es (I, IV, V, vi…)? */
    GRADOS("Reconocer grados"),
    /** La app toca un ritmo y tú lo repites. */
    RITMO("Repetir ritmos"),
    /** La app toca unas notas y tú las repites. */
    MELODIA("Repetir melodías"),
    /** Suenan dos notas (seguidas y luego juntas): ¿qué intervalo es? */
    INTERVALO("Reconocer intervalos"),
}

/**
 * Ejercicio de oído del curso. [options]: los tipos de acorde (CALIDAD: "", "m", "7"…), los grados (GRADOS: "I", "IV"…),
 * las figuras (RITMO: "w", "h", "q", "e", "rq"…) o las notas (MELODIA: "C4", "D4"…) que pueden salir.
 * [length]: compases del ritmo o notas de la melodía. Se supera con [pass] aciertos de [rounds].
 */
@Serializable
data class EarSpec(
    val kind: EarKind,
    val options: List<String>,
    val rounds: Int = 10,
    val length: Int = 1,
    val tempo: Double = 80.0,
    val pass: Int = 8,
)

/** Lo que suena en una pregunta: notas (en pulsos, a [EarSpec.tempo]) y la respuesta correcta. */
@Serializable
data class EarNote(val pitch: Int, val beat: Double, val beats: Double)

@Serializable
data class EarQuestion(
    /** Lo que suena antes (cadencia de referencia o claqueta de entrada). */
    val intro: List<EarNote>,
    val notes: List<EarNote>,
    /** Respuesta correcta (CALIDAD / GRADOS / MELODIA: texto; RITMO: los ataques, en pulsos desde el primero). */
    val answer: String,
    val onsets: List<Double> = emptyList(),
    /** Notas de la respuesta en MELODIA. */
    val pitches: List<Int> = emptyList(),
    /** RITMO: lo que vale cada nota, en pulsos (mismo orden que [onsets]). */
    val lengths: List<Double> = emptyList(),
)

/** Corrección de un ritmo repetido. */
enum class RhythmVerdict { BIEN, ATAQUES, CORTA, LARGA }

/** [note]: la primera nota mal sostenida (solo en CORTA y LARGA). */
data class RhythmCheck(val verdict: RhythmVerdict, val note: Int = -1) { val ok get() = verdict == RhythmVerdict.BIEN }

object EarTraining {
    /** En qué se ha fallado, de más a menos veces: «confunde V con I (3 veces) y IV con V». [misses] = la respuesta buena y la dada. */
    fun confusions(kind: EarKind, misses: List<Pair<String, String>>): String {
        val list = misses.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(3)
            .map { (m, n) -> "${label(kind, m.first)} con ${label(kind, m.second)}" + if (n > 1) " ($n veces)" else "" }
        return if (list.isEmpty()) "" else "confunde " + if (list.size == 1) list[0] else list.dropLast(1).joinToString(", ") + " y " + list.last()
    }

    private val QUALITY = mapOf(
        "" to intArrayOf(0, 4, 7), "m" to intArrayOf(0, 3, 7), "7" to intArrayOf(0, 4, 7, 10), "maj7" to intArrayOf(0, 4, 7, 11),
        "m7" to intArrayOf(0, 3, 7, 10), "sus4" to intArrayOf(0, 5, 7), "sus2" to intArrayOf(0, 2, 7), "dim" to intArrayOf(0, 3, 6), "aug" to intArrayOf(0, 4, 8), "dim7" to intArrayOf(0, 3, 6, 9),
    )
    /** Intervalos: semitonos. */
    private val INTERVAL = mapOf("2m" to 1, "2M" to 2, "3m" to 3, "3M" to 4, "4J" to 5, "4A" to 6, "5J" to 7, "6m" to 8, "6M" to 9, "7m" to 10, "7M" to 11, "8J" to 12)
    private val DEGREE = mapOf(
        "I" to (0 to ""), "ii" to (2 to "m"), "iii" to (4 to "m"), "IV" to (5 to ""), "V" to (7 to ""), "vi" to (9 to "m"),
        "V7" to (7 to "7"), "ii7" to (2 to "m7"), "Imaj7" to (0 to "maj7"),
    )
    private val DEGREE_CHORD = mapOf("I" to "C", "ii" to "Dm", "iii" to "Em", "IV" to "F", "V" to "G", "vi" to "Am", "V7" to "G7", "ii7" to "Dm7", "Imaj7" to "Cmaj7")

    fun label(kind: EarKind, option: String): String = when (kind) {
        EarKind.CALIDAD -> when (option) {
            "" -> "Mayor"; "m" -> "Menor"; "7" -> "Séptima (7)"; "maj7" -> "Mayor 7 (maj7)"; "m7" -> "Menor 7 (m7)"
            "sus4" -> "Sus4"; "sus2" -> "Sus2"; "dim" -> "Disminuido"; "aug" -> "Aumentado"; "dim7" -> "Séptima disminuida"; else -> option
        }
        EarKind.INTERVALO -> when (option) {
            "2m" -> "2.ª menor"; "2M" -> "2.ª mayor"; "3m" -> "3.ª menor"; "3M" -> "3.ª mayor"; "4J" -> "4.ª justa"; "4A" -> "Tritono"
            "5J" -> "5.ª justa"; "6m" -> "6.ª menor"; "6M" -> "6.ª mayor"; "7m" -> "7.ª menor"; "7M" -> "7.ª mayor"; "8J" -> "Octava"; else -> option
        }
        EarKind.GRADOS -> "$option (${DEGREE_CHORD[option] ?: "?"})"
        else -> option
    }

    /** Duración en pulsos de una figura de ritmo ("q", "h.", "e", "rq"…) y si es silencio. */
    private fun figure(f: String): Pair<Double, Boolean> {
        val rest = f.startsWith("r")
        val code = f.removePrefix("r")
        val base = when (code.first()) { 'w' -> 4.0; 'h' -> 2.0; 'q' -> 1.0; 'e' -> 0.5; 's' -> 0.25; else -> 1.0 }
        return (if (code.endsWith(".")) base * 1.5 else base) to rest
    }

    private fun closeChord(root: Int, iv: IntArray) = iv.map { root + it }

    /** Cadencia I–IV–V–I de Do mayor (referencia para los grados). */
    private fun cadence(): List<EarNote> {
        val chords = listOf(listOf(48, 60, 64, 67), listOf(53, 60, 65, 69), listOf(55, 59, 62, 67), listOf(48, 60, 64, 67))
        return chords.flatMapIndexed { i, c -> c.map { EarNote(it, i * 1.0, 0.9) } }
    }

    fun question(spec: EarSpec, rnd: Random, previous: EarQuestion? = null): EarQuestion {
        repeat(6) {
            val q = make(spec, rnd)
            if (previous == null || q.answer != previous.answer || spec.options.size <= 1) return q
        }
        return make(spec, rnd)
    }

    private fun make(spec: EarSpec, rnd: Random): EarQuestion = when (spec.kind) {
        EarKind.CALIDAD -> {
            val q = spec.options.random(rnd)
            val root = 53 + rnd.nextInt(12)
            val pitches = closeChord(root, QUALITY[q] ?: QUALITY.getValue(""))
            // Arpegiado y luego junto
            val arp = pitches.mapIndexed { i, p -> EarNote(p, i * 0.5, 0.5) }
            val t = pitches.size * 0.5 + 0.25
            EarQuestion(emptyList(), arp + pitches.map { EarNote(it, t, 2.0) } + EarNote(root - 12, t, 2.0), q)
        }
        EarKind.GRADOS -> {
            val d = spec.options.random(rnd)
            val (off, qual) = DEGREE[d] ?: (0 to "")
            val root = 48 + off
            val upper = closeChord(60 + off, QUALITY.getValue(qual)).map { if (it > 72) it - 12 else it }.sorted()
            EarQuestion(cadence(), (upper + root).map { EarNote(it, 0.0, 2.0) }, d)
        }
        EarKind.INTERVALO -> {
            val q = spec.options.random(rnd)
            val low = 53 + rnd.nextInt(12)
            val high = low + (INTERVAL[q] ?: 7)
            // Primero melódico (subiendo) y luego armónico
            EarQuestion(emptyList(), listOf(EarNote(low, 0.0, 0.9), EarNote(high, 1.0, 0.9), EarNote(low, 2.25, 2.0), EarNote(high, 2.25, 2.0)), q)
        }
        EarKind.RITMO -> {
            val bars = maxOf(1, spec.length)
            val onsets = mutableListOf<Double>()
            val notes = mutableListOf<EarNote>()
            val lengths = mutableListOf<Double>()
            var t = 0.0
            val figs = spec.options.map { it to figure(it) }
            for (b in 0 until bars) {
                var left = 4.0
                var first = true
                while (left > 1e-6) {
                    // El primer pulso de cada compás siempre suena (si no, no hay forma de saber dónde empieza)
                    val fit = figs.filter { it.second.first <= left + 1e-6 && !(first && it.second.second) }
                        .ifEmpty { listOf("q" to (minOf(1.0, left) to false)) }
                    // Figuras cortas en grupos que no crucen el pulso
                    val ok = fit.filter { val d = it.second.first; d >= 1.0 || ((4.0 - left) % 1.0 + d) <= 1.0 + 1e-6 }.ifEmpty { fit }
                    val (_, fd) = ok.random(rnd)
                    val (d, rest) = fd
                    if (!rest) { onsets += t; lengths += d; notes += EarNote(72, t, d * 0.9) }
                    t += d; left -= d; first = false
                }
            }
            EarQuestion(clicks(4), notes, onsets.joinToString(","), onsets, lengths = lengths)
        }
        EarKind.MELODIA -> {
            val pool = spec.options.map { com.pianopro.core.notation.SimpleNotation.pitchOf(it) }.sorted()
            val n = maxOf(2, spec.length)
            val seq = mutableListOf(pool.first())   // empieza siempre en la nota de casa
            while (seq.size < n) {
                val last = seq.last()
                // Pasos cortos (como en una canción): a una o dos notas de distancia, casi nunca más
                val near = pool.filter { it != last && abs(pool.indexOf(it) - pool.indexOf(last)) <= 2 }
                seq += (if (near.isNotEmpty() && rnd.nextInt(5) > 0) near else pool.filter { it != last }).random(rnd)
            }
            EarQuestion(emptyList(), seq.mapIndexed { i, p -> EarNote(p, i * 1.0, 0.9) }, seq.joinToString(","), pitches = seq)
        }
    }

    /** Claqueta de entrada de [beats] golpes (el primero más agudo). */
    fun clicks(beats: Int): List<EarNote> = (0 until beats).map { EarNote(if (it == 0) 96 else 91, it.toDouble(), 0.1) }

    /**
     * Corrige un ritmo repetido: [played] son los ataques del alumno en pulsos (el primero se alinea con el del modelo).
     * Vale si toca el mismo número de notas y ninguna se desvía más de [tol] pulsos.
     */
    fun rhythmOk(expected: List<Double>, played: List<Double>, tol: Double = 0.22): Boolean {
        if (expected.size != played.size || expected.isEmpty()) return false
        val shift = played.first() - expected.first()
        val scale = rhythmScale(expected, played)
        return expected.indices.all { i -> abs((played[i] - shift - expected.first()) / scale + expected.first() - expected[i]) <= tol }
    }

    /** Se admite que lo toque un poco más rápido o lento en conjunto (hasta un 15 %). */
    private fun rhythmScale(expected: List<Double>, played: List<Double>): Double {
        if (expected.size != played.size || expected.isEmpty()) return 1.0
        val span = expected.last() - expected.first()
        val pSpan = played.last() - played.first()
        return if (span > 0.5 && pSpan > 0.0) (pSpan / span).coerceIn(0.85, 1.15) else 1.0
    }

    /**
     * Lo menos que hay que sostener una nota que vale [beats] pulsos. Perdona soltar antes para preparar la siguiente, pero no
     * confundirla con la figura de la mitad (una blanca con una negra, una negra con una corchea).
     */
    fun minHold(beats: Double): Double = if (beats <= 1.0) 0.55 * beats else 0.75 * beats - 0.1

    /** Lo más que se puede sostener una nota que vale [beats] pulsos: pasado esto ya se oye como una figura más larga o tapa el silencio. */
    fun maxHold(beats: Double): Double = 1.35 * beats + 0.15

    /** Corrige un ritmo repetido: cuándo empieza cada nota ([played]) y cuánto se sostiene ([holds]), en pulsos. */
    fun checkRhythm(q: EarQuestion, played: List<Double>, holds: List<Double>): RhythmCheck {
        if (!rhythmOk(q.onsets, played) || holds.size != played.size) return RhythmCheck(RhythmVerdict.ATAQUES)
        val scale = rhythmScale(q.onsets, played)
        for ((i, v) in q.lengths.withIndex()) {
            if (holds[i] / scale < minHold(v)) return RhythmCheck(RhythmVerdict.CORTA, i)
            if (holds[i] / scale > maxHold(v)) return RhythmCheck(RhythmVerdict.LARGA, i)
        }
        return RhythmCheck(RhythmVerdict.BIEN)
    }

    /** Pulsos que hay que esperar tras el golpe número [taps] antes de dar por hecho que no viene otro. */
    fun nextTapWait(q: EarQuestion, taps: Int): Double =
        if (taps in 1 until q.onsets.size) (q.onsets[taps] - q.onsets[taps - 1]) * 1.3 + 1.0 else 0.0

    /** Nombre de una figura por lo que vale: «blanca (2 pulsos)». */
    fun figureName(beats: Double): String = when (beats) {
        4.0 -> "redonda (4 pulsos)"; 3.0 -> "blanca con puntillo (3 pulsos)"; 2.0 -> "blanca (2 pulsos)"
        1.5 -> "negra con puntillo (un pulso y medio)"; 1.0 -> "negra (1 pulso)"; 0.75 -> "corchea con puntillo (tres cuartos de pulso)"
        0.5 -> "corchea (medio pulso)"; 0.25 -> "semicorchea (un cuarto de pulso)"; else -> "nota de $beats pulsos"
    }

    /** Lo que se le dice al alumno sobre la nota mal sostenida. */
    fun explain(q: EarQuestion, c: RhythmCheck): String {
        if (c.verdict == RhythmVerdict.BIEN) return "¡Bien! Mismo ritmo."
        if (c.verdict == RhythmVerdict.ATAQUES) return "No era exactamente ese ritmo. Escúchalo otra vez con «Repetir» antes de seguir."
        val which = when { q.lengths.size == 1 -> "La nota"; c.note == q.lengths.lastIndex -> "La última nota"; else -> "La nota ${c.note + 1}" }
        return "$which era una ${figureName(q.lengths[c.note])} y " +
            if (c.verdict == RhythmVerdict.CORTA) "la has soltado antes de tiempo. Mantén la tecla todo su valor." else "la has mantenido de más. Suéltala cuando se acabe su valor."
    }
}
