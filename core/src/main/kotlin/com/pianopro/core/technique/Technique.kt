package com.pianopro.core.technique

import com.pianopro.core.model.Hand
import com.pianopro.core.model.MarkKind
import com.pianopro.core.model.Score
import com.pianopro.core.model.ScoreMark
import com.pianopro.core.model.ScoreNote
import com.pianopro.core.model.TempoChange
import kotlinx.serialization.Serializable

@Serializable
enum class TechniqueType { CINCO_DEDOS, ESCALA, ESCALA_CONTRARIA, ARPEGIO, ACORDES, ESTUDIO, CROMATICA, ARPEGIO_7,
    /** Escala en octavas (cada mano toca la escala doblada a la octava). */
    ESCALA_OCTAVAS,
    /** Escala en terceras dobles (cada mano, dos notas a la vez). */
    ESCALA_TERCERAS,
    /** Escala con las manos a distancia de décima (la derecha una décima por encima). */
    ESCALA_DECIMAS,
    /** Arpegio de séptima disminuida sobre la sensible (en Do: Si-Re-Fa-La♭). */
    ARPEGIO_DIS7,
}

/** Cómo tocan las dos manos en un estudio de cinco dedos. */
@Serializable
enum class StudyMode { PARALELO, CONTRARIO, ALTERNO }

@Serializable
enum class TechniqueHands { MD, MI, MJ }

/**
 * Descripción de un ejercicio técnico generado por la app.
 * [key]: tónica en notación inglesa ("C", "G", "F", "D", "Bb"...) y sufijo "m" para menor armónica ("Am").
 */
@Serializable
data class TechniqueSpec(
    val type: TechniqueType,
    val key: String,
    val hands: TechniqueHands,
    val octaves: Int = 1,
    /** 1.0 = negras, 0.5 = corcheas. */
    val noteValue: Double = 1.0,
    val tempo: Double = 80.0,
    val staccato: Boolean = false,
    /** Solo para ESTUDIO: número de patrón (ver [StudyPatterns]) y modo a manos juntas. */
    val pattern: Int = 0,
    val mode: StudyMode = StudyMode.PARALELO,
) {
    val title: String get() {
        if (type == TechniqueType.ESTUDIO) {
            val manos = when (hands) {
                TechniqueHands.MD -> "mano derecha"; TechniqueHands.MI -> "mano izquierda"
                TechniqueHands.MJ -> when (mode) { StudyMode.PARALELO -> "manos juntas"; StudyMode.CONTRARIO -> "manos juntas en movimiento contrario"; StudyMode.ALTERNO -> "pregunta y respuesta entre manos" }
            }
            val pos = "posición de " + keyName(key).removeSuffix(" mayor")
            return "Estudio «${StudyPatterns.name(pattern)}» · $pos · $manos" + if (staccato) " · staccato" else ""
        }
        val tipo = when (type) {
            TechniqueType.CINCO_DEDOS -> "Cinco dedos"
            TechniqueType.ESCALA -> "Escala"
            TechniqueType.ESCALA_CONTRARIA -> "Escala en movimiento contrario"
            TechniqueType.ARPEGIO -> "Arpegio"
            TechniqueType.ACORDES -> "Acordes I-IV-I-V-I"
            TechniqueType.ESTUDIO -> "Estudio"
            TechniqueType.CROMATICA -> "Escala cromática"
            TechniqueType.ARPEGIO_7 -> "Arpegio de séptima de dominante"
            TechniqueType.ESCALA_OCTAVAS -> "Escala en octavas"
            TechniqueType.ESCALA_TERCERAS -> "Escala en terceras"
            TechniqueType.ESCALA_DECIMAS -> "Escala en décimas"
            TechniqueType.ARPEGIO_DIS7 -> "Arpegio de séptima disminuida"
        }
        val manos = when (hands) { TechniqueHands.MD -> "mano derecha"; TechniqueHands.MI -> "mano izquierda"; TechniqueHands.MJ -> "manos juntas" }
        val oct = if (type == TechniqueType.ESCALA || type == TechniqueType.ARPEGIO || type == TechniqueType.ESCALA_CONTRARIA || type == TechniqueType.CROMATICA || type == TechniqueType.ARPEGIO_7 || type == TechniqueType.ESCALA_OCTAVAS || type == TechniqueType.ESCALA_TERCERAS || type == TechniqueType.ESCALA_DECIMAS || type == TechniqueType.ARPEGIO_DIS7) " · $octaves ${if (octaves == 1) "octava" else "octavas"}" else ""
        val fig = if (noteValue < 1.0) " · corcheas" else ""
        val st = if (staccato) " · staccato" else ""
        val en = if (type == TechniqueType.CROMATICA) "desde ${keyName(key).removeSuffix(" mayor").removeSuffix(" menor")}" else if (type == TechniqueType.ARPEGIO_7 || type == TechniqueType.ARPEGIO_DIS7) "de ${keyName(key)}" else "en ${keyName(key)}"
        return "$tipo $en$oct · $manos$fig$st"
    }
}

fun keyName(key: String): String {
    val minor = key.endsWith("m")
    val k = key.removeSuffix("m")
    val n = when (k) { "C" -> "Do"; "D" -> "Re"; "E" -> "Mi"; "F" -> "Fa"; "G" -> "Sol"; "A" -> "La"; "B" -> "Si"
        "Bb" -> "Si♭"; "Eb" -> "Mi♭"; "Ab" -> "La♭"; "Db" -> "Re♭"; "Gb" -> "Sol♭"; "F#" -> "Fa#"; "C#" -> "Do#"; "G#" -> "Sol#"; "D#" -> "Re#"; else -> k }
    return if (minor) "$n menor" else "$n mayor"
}

object TechniqueGenerator {
    private val MAJOR = intArrayOf(0, 2, 4, 5, 7, 9, 11)
    private val HARM_MINOR = intArrayOf(0, 2, 3, 5, 7, 8, 11)

    private fun pc(key: String): Int = when (key.removeSuffix("m")) {
        "C" -> 0; "C#", "Db" -> 1; "D" -> 2; "Eb", "D#" -> 3; "E" -> 4; "F" -> 5; "F#", "Gb" -> 6
        "G" -> 7; "Ab", "G#" -> 8; "A" -> 9; "Bb", "A#" -> 10; "B" -> 11; else -> 0
    }

    /** Tónica para la mano derecha (octava 4) y para la izquierda (octava 3, o 2 si es Sol o más agudo). */
    private fun rhRoot(key: String) = 60 + pc(key)
    private fun lhRoot(key: String) = pc(key).let { if (it >= 7) 36 + it else 48 + it }

    fun build(spec: TechniqueSpec): Score {
        val minor = spec.key.endsWith("m")
        val scale = if (minor) HARM_MINOR else MAJOR
        val notes = mutableListOf<ScoreNote>()
        val d = spec.noteValue
        val play = if (spec.staccato) 0.45 else 0.95

        fun scaleUpDown(oct: Int): List<Int> {
            val up = (0 until oct * 7).map { i -> scale[i % 7] + 12 * (i / 7) } + listOf(12 * oct)
            return up + up.dropLast(1).reversed()
        }
        fun arpUpDown(oct: Int): List<Int> {
            val tri = if (minor) intArrayOf(0, 3, 7) else intArrayOf(0, 4, 7)
            val up = (0 until oct * 3).map { i -> tri[i % 3] + 12 * (i / 3) } + listOf(12 * oct)
            return up + up.dropLast(1).reversed()
        }

        fun emit(rel: List<Int>, root: Int, hand: Hand, startBeat: Double = 0.0) {
            rel.forEachIndexed { i, r ->
                val last = i == rel.lastIndex
                val dur = if (last) 2.0 else d
                notes += ScoreNote(root + r, startBeat + i * d, dur * (if (last) 0.95 else play), 80, hand)
            }
        }

        when (spec.type) {
            TechniqueType.ESTUDIO -> notes += StudyPatterns.build(spec, scale, rhRoot(spec.key), pc(spec.key).let { if (it < 7) 48 + it else 36 + it })
            TechniqueType.CINCO_DEDOS -> {
                val five = (0..4).map { scale[it] }
                val pattern = five + five.dropLast(1).reversed()
                val twice = pattern.dropLast(1) + pattern
                if (spec.hands != TechniqueHands.MI) emit(twice, rhRoot(spec.key), Hand.RIGHT)
                if (spec.hands != TechniqueHands.MD) emit(twice, lhRoot(spec.key) + if (lhRoot(spec.key) < 48) 12 else 0, Hand.LEFT)
            }
            TechniqueType.ESCALA -> {
                val rel = scaleUpDown(spec.octaves)
                if (spec.hands != TechniqueHands.MI) emit(rel, rhRoot(spec.key) - if (spec.octaves >= 3) 12 else 0, Hand.RIGHT)
                if (spec.hands != TechniqueHands.MD) emit(rel, lhRoot(spec.key) - if (spec.octaves >= 3 && lhRoot(spec.key) >= 48) 12 else 0, Hand.LEFT)
            }
            TechniqueType.ARPEGIO -> {
                val rel = arpUpDown(spec.octaves)
                if (spec.hands != TechniqueHands.MI) emit(rel, rhRoot(spec.key) - if (spec.octaves >= 3) 12 else 0, Hand.RIGHT)
                if (spec.hands != TechniqueHands.MD) emit(rel, lhRoot(spec.key) - if (spec.octaves >= 3 && lhRoot(spec.key) >= 48) 12 else 0, Hand.LEFT)
            }
            TechniqueType.CROMATICA -> {
                val up = (0..12 * spec.octaves).toList()
                val rel = up + up.dropLast(1).reversed()
                if (spec.hands != TechniqueHands.MI) emit(rel, rhRoot(spec.key) - if (spec.octaves >= 3) 12 else 0, Hand.RIGHT)
                if (spec.hands != TechniqueHands.MD) emit(rel, lhRoot(spec.key) - if (spec.octaves >= 3 && lhRoot(spec.key) >= 48) 12 else 0, Hand.LEFT)
            }
            TechniqueType.ARPEGIO_7 -> {
                // Séptima de dominante de la tonalidad: empieza en la dominante (en Do: Sol-Si-Re-Fa)
                val sev = intArrayOf(0, 4, 7, 10)
                val up = (0 until spec.octaves * 4).map { i -> sev[i % 4] + 12 * (i / 4) } + listOf(12 * spec.octaves)
                val rel = up + up.dropLast(1).reversed()
                val dom = (pc(spec.key) + 7) % 12
                val r = 60 + dom - (if (dom > 7) 12 else 0) - (if (spec.octaves >= 3) 12 else 0)
                if (spec.hands != TechniqueHands.MI) emit(rel, r, Hand.RIGHT)
                if (spec.hands != TechniqueHands.MD) emit(rel, r - (if (spec.octaves >= 3) 12 else 24), Hand.LEFT)
            }
            TechniqueType.ESCALA_OCTAVAS -> {
                val rel = scaleUpDown(spec.octaves)
                val rr = rhRoot(spec.key) - if (spec.octaves >= 2) 12 else 0
                val lr = lhRoot(spec.key) - if (spec.octaves >= 2 && lhRoot(spec.key) >= 48) 12 else 0
                if (spec.hands != TechniqueHands.MI) { emit(rel, rr, Hand.RIGHT); emit(rel.map { it + 12 }, rr, Hand.RIGHT) }
                if (spec.hands != TechniqueHands.MD) { emit(rel, lr - 12, Hand.LEFT); emit(rel, lr, Hand.LEFT) }
            }
            TechniqueType.ESCALA_TERCERAS -> {
                // Grado n y grado n+2 a la vez
                fun deg(i: Int) = scale[((i % 7) + 7) % 7] + 12 * Math.floorDiv(i, 7)
                val idx = (0..spec.octaves * 7).toList().let { it + it.dropLast(1).reversed() }
                val low = idx.map { deg(it) }; val high = idx.map { deg(it + 2) }
                if (spec.hands != TechniqueHands.MI) { emit(low, rhRoot(spec.key), Hand.RIGHT); emit(high, rhRoot(spec.key), Hand.RIGHT) }
                if (spec.hands != TechniqueHands.MD) { emit(low, lhRoot(spec.key), Hand.LEFT); emit(high, lhRoot(spec.key), Hand.LEFT) }
            }
            TechniqueType.ESCALA_DECIMAS -> {
                fun deg(i: Int) = scale[((i % 7) + 7) % 7] + 12 * Math.floorDiv(i, 7)
                val idx = (0 until spec.octaves * 7).toList().let { it + listOf(spec.octaves * 7) }.let { it + it.dropLast(1).reversed() }
                val lr = lhRoot(spec.key) - if (spec.octaves >= 3 && lhRoot(spec.key) >= 48) 12 else 0
                if (spec.hands != TechniqueHands.MD) emit(idx.map { deg(it) }, lr, Hand.LEFT)
                if (spec.hands != TechniqueHands.MI) emit(idx.map { deg(it + 9) }, lr, Hand.RIGHT)
            }
            TechniqueType.ARPEGIO_DIS7 -> {
                val dim = intArrayOf(0, 3, 6, 9)
                val up = (0 until spec.octaves * 4).map { i -> dim[i % 4] + 12 * (i / 4) } + listOf(12 * spec.octaves)
                val rel = up + up.dropLast(1).reversed()
                val lt = (pc(spec.key) + 11) % 12
                val r = 60 + lt - (if (lt > 7) 12 else 0) - (if (spec.octaves >= 3) 12 else 0)
                if (spec.hands != TechniqueHands.MI) emit(rel, r, Hand.RIGHT)
                if (spec.hands != TechniqueHands.MD) emit(rel, r - (if (spec.octaves >= 3) 12 else 24), Hand.LEFT)
            }
            TechniqueType.ESCALA_CONTRARIA -> {
                val up = scaleUpDown(spec.octaves)
                // La izquierda baja desde la tónica en la misma octava que la derecha menos una
                val minorDown = (0 until spec.octaves * 7).map { i ->
                    val k = i % 7; val o = i / 7
                    // grados descendentes: 0, -1(sensible), -2...
                    if (k == 0) -12 * o else scale[7 - k] - 12 * (o + 1)
                } + listOf(-12 * spec.octaves)
                val lhRel = minorDown + minorDown.dropLast(1).reversed()
                emit(up, rhRoot(spec.key), Hand.RIGHT)
                emit(lhRel, rhRoot(spec.key), Hand.LEFT)
            }
            TechniqueType.ACORDES -> {
                val r = rhRoot(spec.key)
                val third = if (minor) 3 else 4
                // I, IV (2ª inversión), I, V (1ª inversión), I — posiciones cercanas
                val rh = listOf(
                    listOf(0, third, 7),
                    listOf(0, 5, 9 - (if (minor) 1 else 0)),
                    listOf(0, third, 7),
                    listOf(-1, 2, 7),
                    listOf(0, third, 7),
                )
                val lhRoots = listOf(0, 5, 0, 7, 0)
                val lr = lhRoot(spec.key)
                rh.forEachIndexed { i, ch ->
                    val st = i * 2.0
                    ch.forEach { notes += ScoreNote(r + it, st, 2.0 * play, 80, Hand.RIGHT) }
                    val lhPitch = lr + lhRoots[i] - (if (lhRoots[i] == 7 && lr >= 48) 12 else 0)
                    if (spec.hands == TechniqueHands.MJ || spec.hands == TechniqueHands.MI)
                        notes += ScoreNote(lhPitch, st, 2.0 * play, 76, Hand.LEFT)
                }
                if (spec.hands == TechniqueHands.MI) notes.removeAll { it.hand == Hand.RIGHT }
            }
        }
        return Score(
            title = spec.title,
            // Digitación clásica escrita (la de los libros de escalas), no la calculada
            notes = ClassicalFingering.apply(spec, notes, pc(spec.key), scale).sortedWith(compareBy({ it.startBeat }, { it.pitch })),
            tempos = listOf(TempoChange(0.0, spec.tempo)),
            beatsPerMeasureNum = 4, beatUnit = 4,
            keyFifths = fifths(spec.key), minor = spec.key.endsWith("m"),
            // El staccato se escribe con un punto sobre la nota entera
            marks = if (!spec.staccato) emptyList() else notes.groupBy { it.hand to it.startBeat }.values.map { it.first() }.mapNotNull { n ->
                val next = notes.filter { it.hand == n.hand && it.startBeat > n.startBeat }.minOfOrNull { it.startBeat } ?: return@mapNotNull null
                if (n.durationBeats < 0.5 * (next - n.startBeat) + 1e-6) ScoreMark(MarkKind.STACCATO, n.startBeat, n.startBeat + n.durationBeats / play, n.hand) else null
            },
        )
    }

    /** Armadura de la tonalidad (en quintas). */
    fun fifths(key: String): Int {
        val minor = key.endsWith("m")
        val majorPc = (pc(key) + if (minor) 3 else 0) % 12
        return mapOf(0 to 0, 7 to 1, 2 to 2, 9 to 3, 4 to 4, 11 to 5, 6 to 6, 5 to -1, 10 to -2, 3 to -3, 8 to -4, 1 to -5)[majorPc] ?: 0
    }
}
