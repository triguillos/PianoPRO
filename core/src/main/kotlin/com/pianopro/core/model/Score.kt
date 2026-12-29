package com.pianopro.core.model

import kotlin.math.floor

/** Mano con la que se toca una nota. */
enum class Hand { RIGHT, LEFT;
    val etiqueta: String get() = if (this == RIGHT) "mano derecha" else "mano izquierda"
}

/** Qué manos se evalúan / reproducen. */
enum class HandSelection { BOTH, RIGHT, LEFT;
    fun includes(h: Hand) = this == BOTH || (this == RIGHT && h == Hand.RIGHT) || (this == LEFT && h == Hand.LEFT)
    val etiqueta: String get() = when (this) { BOTH -> "Ambas manos"; RIGHT -> "Mano derecha"; LEFT -> "Mano izquierda" }
}

/**
 * Una nota de la partitura. Las posiciones se miden en "pulsos" de negra (quarter = 1.0).
 */
data class ScoreNote(
    val pitch: Int,
    val startBeat: Double,
    val durationBeats: Double,
    val velocity: Int = 80,
    val hand: Hand = Hand.RIGHT,
    /** Dedo (1 = pulgar … 5 = meñique) si la partitura trae digitación escrita; null si no. */
    val finger: Int? = null,
)

/** Pedal de resonancia pulsado entre dos posiciones (en pulsos). */
data class PedalSpan(val startBeat: Double, val endBeat: Double)

/** Cambio de compás: a partir de [beat] (que cae en barra de compás) el compás es [num]/[den]. */
data class MeterChange(val beat: Double, val num: Int, val den: Int) {
    val lengthBeats: Double get() = num * 4.0 / den
}

/** Cambio de armadura: a partir de [beat], [fifths] quintas (negativo = bemoles). */
data class KeyChange(val beat: Double, val fifths: Int, val minor: Boolean = false) {
    /** La misma, transportada [semitones] semitonos. */
    fun transposed(semitones: Int): KeyChange = copy(fifths = Math.floorMod(fifths + semitones * 7 + 5, 12) - 5)
}

/** Cifrado (nombre de acorde, p. ej. «Am7») que se escribe encima de la partitura a partir de [beat]. */
data class ChordSymbol(val beat: Double, val text: String)

/** Cambio de tempo: a partir de [beat], [bpm] negras por minuto. */
data class TempoChange(val beat: Double, val bpm: Double)

/** Lo que se escribe en la partitura además de las notas: matices, reguladores, ligaduras de expresión y staccato. */
enum class MarkKind { P, MP, MF, F, CRESC, DIM, LIGADURA, STACCATO }

/**
 * Una indicación de la partitura para la mano [hand]. Los matices van en [beat]; los reguladores y las ligaduras abarcan de [beat]
 * a [endBeat] (el final del regulador, o el principio de la última nota ligada); en el staccato, [endBeat] es lo que duraría la nota escrita (suena más corta).
 */
data class ScoreMark(val kind: MarkKind, val beat: Double, val endBeat: Double = beat, val hand: Hand = Hand.RIGHT)

data class Score(
    val title: String,
    val notes: List<ScoreNote>,
    val tempos: List<TempoChange> = listOf(TempoChange(0.0, 100.0)),
    /** Numerador del compás (p. ej. 3 en 3/4). */
    val beatsPerMeasureNum: Int = 4,
    /** Denominador del compás (p. ej. 4 en 3/4). */
    val beatUnit: Int = 4,
    /** Duración en negras de una anacrusa inicial (0 si no hay). */
    val pickupBeats: Double = 0.0,
    val pedal: List<PedalSpan> = emptyList(),
    /** Armadura en quintas (-7..7, negativo = bemoles), o null si se desconoce. */
    val keyFifths: Int? = null,
    /** true si la tonalidad es menor. */
    val minor: Boolean = false,
    /** Cambios de compás posteriores al inicial (vacío si el compás no cambia). */
    val meters: List<MeterChange> = emptyList(),
    /** Cifrado americano que se escribe encima (canciones con acordes). */
    val chords: List<ChordSymbol> = emptyList(),
    /**
     * «Banda»: notas que toca la app mientras el alumno toca (p. ej. la melodía cuando él acompaña con acordes).
     * No se dibujan ni se evalúan.
     */
    val backing: List<ScoreNote> = emptyList(),
    /** Matices, ligaduras y staccato escritos (solo en lo que escribe la app: los MIDI no los traen). */
    val marks: List<ScoreMark> = emptyList(),
    /** Cambios de armadura posteriores a la inicial, los que trae escritos la partitura (ver KeyPlan para los deducidos). */
    val keys: List<KeyChange> = emptyList(),
    /** Número que se escribe en el primer compás: en un trozo de una obra, el que tiene en ella. */
    val firstBar: Int = 1,
) {
    /** Longitud de un compás en negras. */
    val measureLengthBeats: Double get() = beatsPerMeasureNum * 4.0 / beatUnit

    val baseTempo: Double get() = tempos.firstOrNull()?.bpm ?: 100.0

    val endBeat: Double get() = notes.maxOfOrNull { it.startBeat + it.durationBeats } ?: 0.0

    /** La misma partitura a [bpm] negras por minuto (los cambios de tempo, en proporción). */
    fun atTempo(bpm: Double): Score = if (bpm == baseTempo) this else copy(tempos = tempos.map { it.copy(bpm = it.bpm * bpm / baseTempo) })

    val hasLeftHand: Boolean get() = notes.any { it.hand == Hand.LEFT }
    val hasRightHand: Boolean get() = notes.any { it.hand == Hand.RIGHT }

    /** Tramos de compás: (pulso inicial, número del primer compás del tramo, longitud del compás). */
    private val segments: List<Triple<Double, Int, Double>> by lazy {
        val out = mutableListOf(Triple(pickupBeats, 1, measureLengthBeats))
        for (mc in meters.sortedBy { it.beat }) {
            if (mc.beat < pickupBeats + 1e-6) continue
            val (b0, n0, len0) = out.last()
            val bars = kotlin.math.ceil((mc.beat - b0) / len0 - 1e-6).toInt()
            if (mc.lengthBeats <= 1e-6) continue
            if (bars <= 0) { out[out.lastIndex] = Triple(b0, n0, mc.lengthBeats); continue }
            out += Triple(mc.beat, n0 + bars, mc.lengthBeats)
        }
        out
    }

    /** Número de compás (empezando en 1) para una posición. La anacrusa es el compás 0. */
    fun measureOf(beat: Double): Int {
        if (pickupBeats > 0 && beat < pickupBeats - 1e-6) return 0
        val seg = segments.lastOrNull { beat >= it.first - 1e-6 } ?: segments.first()
        return floor((beat - seg.first) / seg.third + 1e-6).toInt() + seg.second
    }

    /** Pulso en que empieza el compás [bar] (1 = primer compás completo; 0 = anacrusa). */
    fun measureStart(bar: Int): Double {
        if (bar <= 0) return 0.0
        val seg = segments.lastOrNull { bar >= it.second } ?: segments.first()
        val next = segments.firstOrNull { it.second > seg.second }
        val start = seg.first + (bar - seg.second) * seg.third
        return if (next != null && start > next.first) next.first else start
    }

    /** Longitud en negras del compás [bar]. */
    fun measureLength(bar: Int): Double = if (bar <= 0 && pickupBeats > 0) pickupBeats else measureStart(bar + 1) - measureStart(maxOf(1, bar))

    /** Convierte una posición en pulsos a milisegundos, usando el mapa de tempos y un factor de velocidad. */
    fun beatToMs(beat: Double, speed: Double = 1.0): Double {
        var ms = 0.0
        val ts = tempos.sortedBy { it.beat }.ifEmpty { listOf(TempoChange(0.0, 100.0)) }
        for (i in ts.indices) {
            val from = ts[i].beat
            val to = if (i + 1 < ts.size) ts[i + 1].beat else Double.MAX_VALUE
            if (beat <= from) break
            val seg = minOf(beat, to) - from
            ms += seg * 60000.0 / (ts[i].bpm * speed)
        }
        return ms
    }

    fun filterHands(sel: HandSelection): Score =
        if (sel == HandSelection.BOTH) this else copy(notes = notes.filter { sel.includes(it.hand) }, marks = marks.filter { sel.includes(it.hand) })

    /**
     * Une otra partitura a continuación de esta (p. ej. la página siguiente de un escaneo).
     * La segunda empieza en el primer compás completo después del final de esta.
     */
    fun append(next: Score): Score {
        if (notes.isEmpty()) return next.copy(title = title)
        val lastBar = maxOf(1, measureOf(maxOf(0.0, endBeat - 1e-3)))
        val offset = measureStart(lastBar + 1) - next.pickupBeats
        val moved = next.notes.map { it.copy(startBeat = it.startBeat + offset) }
        val ts = next.tempos.drop(1).map { it.copy(beat = it.beat + offset) }
        val ped = next.pedal.map { PedalSpan(it.startBeat + offset, it.endBeat + offset) }
        val mts = next.meters.map { it.copy(beat = it.beat + offset) }.let { l ->
            val (cn, cd) = meters.sortedBy { it.beat }.lastOrNull()?.let { it.num to it.den } ?: (beatsPerMeasureNum to beatUnit)
            if (next.beatsPerMeasureNum != cn || next.beatUnit != cd)
                listOf(MeterChange(offset + next.pickupBeats, next.beatsPerMeasureNum, next.beatUnit)) + l else l }
        val ks = next.keys.map { it.copy(beat = it.beat + offset) }.let { l ->
            val now = keys.maxByOrNull { it.beat }?.fifths ?: keyFifths
            val first = next.keyFifths
            if (first != null && now != null && first != now) listOf(KeyChange(offset, first, next.minor)) + l else l }
        val mks = next.marks.map { it.copy(beat = it.beat + offset, endBeat = it.endBeat + offset) }
        return copy(marks = marks + mks, notes = (notes + moved).sortedWith(compareBy({ it.startBeat }, { it.pitch })), tempos = tempos + ts, pedal = pedal + ped, meters = meters + mts, keys = keys + ks)
    }

    /** Fragmento [from, to) de la partitura, desplazado para empezar en 0 (para ficheros con varias piezas seguidas). */
    fun crop(from: Double, to: Double): Score {
        val ns = notes.filter { it.startBeat >= from - 1e-6 && it.startBeat < to - 1e-6 }
            .map { it.copy(startBeat = it.startBeat - from, durationBeats = minOf(it.durationBeats, to - it.startBeat)) }
        val ts = tempos.sortedBy { it.beat }
        val startBpm = ts.lastOrNull { it.beat <= from + 1e-6 }?.bpm ?: baseTempo
        val inner = ts.filter { it.beat > from + 1e-6 && it.beat < to - 1e-6 }.map { it.copy(beat = it.beat - from) }
        val ped = pedal.filter { it.endBeat > from && it.startBeat < to }.map { PedalSpan(maxOf(0.0, it.startBeat - from), minOf(to, it.endBeat) - from) }
        val ms = meters.sortedBy { it.beat }
        val startMeter = ms.lastOrNull { it.beat <= from + 1e-6 }
        val innerMeters = ms.filter { it.beat > from + 1e-6 && it.beat < to - 1e-6 }.map { it.copy(beat = it.beat - from) }
        val startKey = keys.filter { it.beat <= from + 1e-6 }.maxByOrNull { it.beat }
        val innerKeys = keys.filter { it.beat > from + 1e-6 && it.beat < to - 1e-6 }.map { it.copy(beat = it.beat - from) }
        val bk = backing.filter { it.startBeat >= from - 1e-6 && it.startBeat < to - 1e-6 }
            .map { it.copy(startBeat = it.startBeat - from, durationBeats = minOf(it.durationBeats, to - it.startBeat)) }
        val chs = chords.filter { it.beat >= from - 1e-6 && it.beat < to - 1e-6 }.map { it.copy(beat = it.beat - from) }
        // Una ligadura o un regulador que se corta empieza o acaba en el borde del fragmento
        val mks = marks.filter { if (it.endBeat > it.beat) it.endBeat > from + 1e-6 && it.beat < to - 1e-6 else it.beat >= from - 1e-6 && it.beat < to - 1e-6 }
            .mapNotNull { m ->
                if (m.kind != MarkKind.LIGADURA) return@mapNotNull m.copy(beat = maxOf(from, m.beat) - from, endBeat = minOf(to, m.endBeat) - from)
                val inside = ns.filter { it.hand == m.hand && it.startBeat + from in (m.beat - 1e-6)..(m.endBeat + 1e-6) }.map { it.startBeat }
                if (inside.distinct().size < 2) null else m.copy(beat = inside.min(), endBeat = inside.max())
            }
        return copy(notes = ns, marks = mks, backing = bk, chords = chs, tempos = listOf(TempoChange(0.0, startBpm)) + inner, pedal = ped, pickupBeats = 0.0,
            beatsPerMeasureNum = startMeter?.num ?: beatsPerMeasureNum, beatUnit = startMeter?.den ?: beatUnit, meters = innerMeters,
            keyFifths = startKey?.fifths ?: keyFifths, minor = startKey?.minor ?: minor, keys = innerKeys)
    }

    /** Elimina silencio inicial: desplaza todo para que la primera nota empiece en un compás completo cercano. */
    fun totalMeasures(): Int = measureOf(maxOf(0.0, endBeat - 1e-3))
}

private val NOMBRES = arrayOf("Do", "Do#", "Re", "Mi♭", "Mi", "Fa", "Fa#", "Sol", "La♭", "La", "Si♭", "Si")

/** Nombre de nota en notación española, p. ej. 60 -> "Do4". */
fun pitchName(pitch: Int): String = NOMBRES[((pitch % 12) + 12) % 12] + ((pitch / 12) - 1)
