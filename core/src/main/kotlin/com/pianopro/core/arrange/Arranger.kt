package com.pianopro.core.arrange

import com.pianopro.core.model.Hand
import com.pianopro.core.model.Score
import com.pianopro.core.model.ScoreNote
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt

/** Cuánto se simplifica la mano que lleva la melodía (normalmente la derecha). */
enum class RightLevel(val etiqueta: String, val explicacion: String) {
    ORIGINAL("original", "tal cual"),
    LIGHT("sin adornos", "sin trinos ni apoyaturas, sin octavas dobladas y acordes de 2 notas"),
    MEDIUM("melodía + 1", "la melodía con una nota de acompañamiento, ritmo redondeado a semicorcheas"),
    MELODY("solo melodía", "solo la melodía, con su ritmo y en su octava");
}

/** Cuánto se simplifica la mano que acompaña (normalmente la izquierda). */
enum class LeftLevel(val etiqueta: String, val explicacion: String) {
    ORIGINAL("original", "tal cual"),
    LIGHT("acordes de 2", "sin adornos ni octavas dobladas, acordes de 2 notas"),
    CHORDS("acordes por pulso", "los arpegios y el bajo Alberti pasan a acordes de 3 notas en cada pulso"),
    BASS_FIFTH("bajo y una nota", "el bajo con la nota del acorde que más falta hace (la tercera, o la quinta si la derecha ya toca la tercera), tenidos mientras no cambia la armonía"),
    BASS("solo bajo", "una nota de bajo cada medio compás");
}

/** Arreglo de una pieza: grado de cada mano, si se pasa a una tonalidad fácil y si solo se simplifican los compases difíciles. */
data class Arrangement(val right: RightLevel = RightLevel.ORIGINAL, val left: LeftLevel = LeftLevel.ORIGINAL, val easyKey: Boolean = false,
                       val onlyHard: Boolean = false) {
    val isOriginal: Boolean get() = right == RightLevel.ORIGINAL && left == LeftLevel.ORIGINAL && !easyKey
    /** Cómo se guarda: «DERECHA,IZQUIERDA,tonalidad[,difíciles]». Sin «solo lo difícil» se escribe como siempre, para no perder el ensayo guardado. */
    val code: String get() = "${right.name},${left.name},${if (easyKey) 1 else 0}" + if (onlyHard) ",1" else ""
    /** El grado general que corresponde, o null si las manos se han elegido por separado. */
    val preset: ArrangePreset? get() = ArrangePreset.entries.firstOrNull { it.right == right && it.left == left }
    /** «el arreglo medio», «el arreglo derecha solo melodía, izquierda original solo en los compases difíciles»… sin «el arreglo». */
    val describe: String get() = (preset?.takeIf { it != ArrangePreset.NONE }?.let { it.etiqueta + if (easyKey) " en tonalidad fácil" else "" }
        ?: if (right == RightLevel.ORIGINAL && left == LeftLevel.ORIGINAL) "con tonalidad fácil" else "derecha ${right.etiqueta}, izquierda ${left.etiqueta}" + if (easyKey) ", en tonalidad fácil" else "") +
        if (onlyHard) " solo en los compases difíciles" else ""

    companion object {
        /** El arreglo guardado con [code]; null si no se entiende (lo escribió una versión más nueva). */
        fun parse(code: String?): Arrangement? {
            val p = code?.split(',') ?: return null
            if (p.size < 3) return null
            return Arrangement(RightLevel.entries.firstOrNull { it.name == p[0] } ?: return null, LeftLevel.entries.firstOrNull { it.name == p[1] } ?: return null,
                p[2] == "1", p.getOrNull(3) == "1")
        }
    }
}

/** Grados generales del Arreglador (de más difícil a más fácil). Cada uno fija el grado de las dos manos. */
enum class ArrangePreset(val etiqueta: String, val right: RightLevel, val left: LeftLevel) {
    NONE("sin arreglo", RightLevel.ORIGINAL, LeftLevel.ORIGINAL),
    LIGHT("ligero", RightLevel.LIGHT, LeftLevel.LIGHT),
    INTERMEDIATE("intermedio", RightLevel.LIGHT, LeftLevel.CHORDS),
    MEDIUM("medio", RightLevel.MEDIUM, LeftLevel.BASS_FIFTH),
    DEEP("profundo", RightLevel.MELODY, LeftLevel.BASS);

    val arrangement: Arrangement get() = Arrangement(right, left)
}

/**
 * Arreglador: simplifica una partitura como hacen las ediciones «piano fácil». Cada mano tiene su grado:
 *
 * Mano de la melodía (derecha): original · sin adornos (quita trinos y apoyaturas y las octavas dobladas, acordes de
 * 2 notas) · melodía + 1 (además ritmo redondeado a semicorcheas) · solo melodía (la línea más aguda, con su ritmo,
 * en su octava, para que suene a la canción original).
 *
 * Mano del acompañamiento (izquierda): original · acordes de 2 · acordes por pulso (arpegios y bajo Alberti pasan a
 * acordes de 3 notas en cada pulso, así no se pierde sonido) · bajo y tercera (o quinta) tenidos · solo bajo cada medio compás.
 *
 * Opcionalmente se transporta a una tonalidad con pocas alteraciones.
 *
 * El resultado es una [Score] normal: la partitura, la digitación automática, la reproducción y la evaluación
 * funcionan igual sobre ella.
 */
object Arranger {

    private const val EPS = 1e-6
    /** Notas que empiezan a menos de esto se consideran simultáneas (acorde). */
    private const val CHORD_WINDOW = 0.06

    fun arrange(score: Score, preset: ArrangePreset): Score = arrange(score, preset.arrangement)

    fun arrange(score: Score, arr: Arrangement): Score {
        if (arr.isOriginal || score.notes.isEmpty()) return score
        val twoHands = score.hasLeftHand && score.hasRightHand
        val out = ArrayList<ScoreNote>()
        var changed = false
        val hard = if (arr.onlyHard) hardBars(score) else emptySet()
        var melody: List<ScoreNote> = emptyList()
        for (hand in listOf(Hand.RIGHT, Hand.LEFT)) {
            val orig = score.notes.filter { it.hand == hand }
            if (orig.isEmpty()) continue
            // Si la pieza es de una sola mano, esa mano lleva la melodía y usa el grado de la derecha
            val melodic = hand == Hand.RIGHT || !twoHands
            var hn = if (melodic) when (arr.right) {
                RightLevel.ORIGINAL -> orig
                RightLevel.LIGHT -> capChords(removeOrnaments(orig), true, max = 2, span = 12, dropOctaves = true)
                RightLevel.MEDIUM -> capChords(quantize(score, removeOrnaments(orig), 0.25), true, max = 2, span = 12, dropOctaves = true)
                RightLevel.MELODY -> legato(capChords(quantize(score, removeOrnaments(orig), 0.25), true, max = 1, span = 0))
            } else when (arr.left) {
                LeftLevel.ORIGINAL -> orig
                LeftLevel.LIGHT -> capChords(removeOrnaments(orig), false, max = 2, span = 12, dropOctaves = true)
                LeftLevel.CHORDS -> bassLine(score, removeOrnaments(orig), unit = pulse(score), tones = 3, merge = false, harmonic = halfBar(score))
                LeftLevel.BASS_FIFTH -> bassLine(score, removeOrnaments(orig), unit = pulse(score), tones = 2, merge = true, harmonic = halfBar(score),
                    harmony = score.notes, melody = melody)
                LeftLevel.BASS -> bassLine(score, removeOrnaments(orig), unit = halfBar(score), tones = 1, merge = true)
            }
            if (!melodic && arr.left == LeftLevel.BASS) hn = foldBass(hn)
            if (arr.onlyHard && hn !== orig) hn = mix(score, orig, hn, hard)
            if (hand == Hand.RIGHT) melody = hn
            if (hn !== orig) changed = true
            // Las digitaciones escritas ya no valen si cambian las notas: que las calcule la digitación automática
            out += if (hn === orig) hn else hn.map { it.copy(finger = null) }
        }
        var result = score.copy(notes = out.sortedWith(compareBy({ it.startBeat }, { it.pitch })))
        if (arr.easyKey) result = transposeToEasyKey(result).let { t -> t.copy(notes = t.notes.map { it.copy(finger = null) }) }
        // Las notas fuera de las 88 teclas (bajos de sintetizador, flautines…) se suben o bajan de octava hasta caber
        if (result.notes.any { it.pitch < 21 || it.pitch > 108 }) result = result.copy(notes = result.notes.map { n ->
            var p = n.pitch; while (p < 21) p += 12; while (p > 108) p -= 12; if (p == n.pitch) n else n.copy(pitch = p) })
        // El pedal de la partitura original emborrona un bajo muy simplificado
        if (changed && !arr.onlyHard && arr.left >= LeftLevel.BASS_FIFTH) result = result.copy(pedal = emptyList())
        return result
    }

    // ------------------------------------------------------------------ solo los compases difíciles

    /**
     * Compases que cuestan claramente más que el resto de la pieza (velocidad, acordes y saltos de cada mano). Vacío si la
     * pieza es pareja: entonces no hay unos pocos compases que simplificar.
     */
    fun hardBars(score: Score): Set<Int> {
        val byBar = score.notes.groupBy { score.measureOf(it.startBeat + EPS) }
        val load = byBar.mapValues { (bar, ns) ->
            val s = score.measureStart(bar)
            val seconds = maxOf(0.4, (score.beatToMs(s + score.measureLength(bar)) - score.beatToMs(s)) / 1000.0)
            val hands = Hand.entries.map { h ->
                val g = groups(ns.filter { it.hand == h })
                if (g.isEmpty()) 0.0 else {
                    val travel = g.zipWithNext { a, b -> maxOf(0.0, abs(a.map { it.pitch }.average() - b.map { it.pitch }.average()) - 4.0) }.sum()
                    g.size / seconds + 0.7 * g.map { it.size - 1 }.average() + 0.12 * travel / seconds +
                        (if (g.any { c -> c.maxOf { it.pitch } - c.minOf { it.pitch } > 12 }) 1.5 else 0.0)
                }
            }
            hands.max() + 0.5 * hands.min()
        }
        if (load.size < 4) return emptySet()
        val median = load.values.sorted()[load.size / 2]
        return load.filterValues { it > median * 1.25 && it > median + 0.8 }.keys
    }

    /** [simple] en los compases [hard] y [orig] en los demás, sin que lo de un compás pise lo del siguiente. */
    private fun mix(score: Score, orig: List<ScoreNote>, simple: List<ScoreNote>, hard: Set<Int>): List<ScoreNote> {
        if (hard.isEmpty()) return orig
        fun bar(n: ScoreNote) = score.measureOf(n.startBeat + CHORD_WINDOW)
        fun end(n: ScoreNote) = n.startBeat + n.durationBeats
        val out = ArrayList<ScoreNote>()
        for ((notes, mine) in listOf(orig to false, simple to true)) for (n in notes) {
            val b = bar(n)
            if ((b in hard) != mine) continue
            // Una nota tenida llega como mucho hasta el primer compás tocado de la otra forma
            var last = b
            while (last < score.totalMeasures() && ((last + 1) in hard) == mine) last++
            val limit = score.measureStart(last) + score.measureLength(last)
            out += if (end(n) > limit + EPS && limit - n.startBeat > EPS) n.copy(durationBeats = limit - n.startBeat) else n
        }
        return out.sortedWith(compareBy({ it.startBeat }, { it.pitch }))
    }

    // ------------------------------------------------------------------ qué arreglo conviene

    /** Margen por encima de lo ya dominado: un poco más difícil es lo que hace progresar. */
    private const val STRETCH = 0.8

    /** Grado que conviene a quien domina piezas de dificultad [pupil] (índice de Exigencia): el más completo que esté a su alcance. */
    fun recommend(score: Score, pupil: Double): ArrangePreset =
        ArrangePreset.entries.firstOrNull { com.pianopro.core.eval.Exigencia.indice(arrange(score, it)) <= pupil + STRETCH } ?: ArrangePreset.DEEP

    /** El siguiente paso después de dominar [current]: el grado menos simplificado que de verdad cambia algo (NONE = la obra original). */
    fun next(score: Score, current: ArrangePreset): ArrangePreset? {
        if (current == ArrangePreset.NONE) return null
        val now = arrange(score, current).notes.map { Triple(it.startBeat, it.pitch, it.hand) }.toSet()
        return ArrangePreset.entries.take(current.ordinal).lastOrNull { p -> arrange(score, p).notes.map { Triple(it.startBeat, it.pitch, it.hand) }.toSet() != now }
            ?: ArrangePreset.NONE
    }

    // ------------------------------------------------------------------ adornos

    /**
     * Quita apoyaturas (nota muy corta pegada a otra nota de la misma mano a un tono o menos) y convierte los trinos y
     * grupetos (rachas de notas muy cortas entre 2 o 3 teclas vecinas) en una sola nota.
     */
    internal fun removeOrnaments(notes: List<ScoreNote>): List<ScoreNote> {
        val out = ArrayList<ScoreNote>()
        for (hand in Hand.entries) {
            val hn = notes.filter { it.hand == hand }.sortedWith(compareBy({ it.startBeat }, { -it.pitch }))
            val removed = HashSet<Int>()
            val replaced = HashMap<Int, ScoreNote>()
            // Línea superior de la mano (melodía), una nota por ataque
            val tops = hn.indices.groupBy { (hn[it].startBeat / CHORD_WINDOW).roundToInt() }.values
                .map { g -> g.maxBy { hn[it].pitch } }.sortedBy { hn[it].startBeat }
            fun short(i: Int) = hn[i].durationBeats <= 0.13
            // Trinos y grupetos
            var a = 0
            while (a < tops.size) {
                var b = a
                if (!short(tops[a])) { a++; continue }
                while (b + 1 < tops.size && short(tops[b + 1]) && hn[tops[b + 1]].startBeat - (hn[tops[b]].startBeat + hn[tops[b]].durationBeats) < 0.05) b++
                val run = tops.subList(a, b + 1)
                val pitches = run.map { hn[it].pitch }
                if (run.size >= 4 && pitches.toSet().size <= 3 && pitches.max() - pitches.min() <= 3) {
                    val first = hn[run.first()]; val last = hn[run.last()]
                    // La nota principal del trino es la primera; dura hasta el final de la racha
                    replaced[run.first()] = first.copy(durationBeats = last.startBeat + last.durationBeats - first.startBeat)
                    for (k in run.drop(1)) removed += k
                }
                a = b + 1
            }
            // Apoyaturas: nota corta seguida enseguida por otra (más larga) muy cercana
            for (k in 0 until tops.size - 1) {
                val i = tops[k]; val j = tops[k + 1]
                if (i in removed || j in removed || i in replaced) continue
                val n = hn[i]; val m = hn[j]
                if (n.durationBeats <= 0.13 && m.startBeat - n.startBeat <= 0.15 && abs(m.pitch - n.pitch) in 1..2 && m.durationBeats >= 2 * n.durationBeats)
                    removed += i
            }
            hn.forEachIndexed { i, n -> if (i !in removed) out += replaced[i] ?: n }
        }
        return out
    }

    // ------------------------------------------------------------------ acordes

    private fun groups(notes: List<ScoreNote>): List<List<ScoreNote>> {
        val sorted = notes.sortedWith(compareBy({ it.startBeat }, { it.pitch }))
        val out = ArrayList<MutableList<ScoreNote>>()
        for (n in sorted) {
            if (out.isNotEmpty() && n.startBeat - out.last().first().startBeat <= CHORD_WINDOW) out.last() += n
            else out += mutableListOf(n)
        }
        return out
    }

    /**
     * Deja como mucho [max] notas por acorde dentro de [span] semitonos. La derecha (o la mano melódica) conserva la nota
     * más aguda (la melodía); la izquierda, la más grave (el bajo). Se prefieren notas que no repitan la misma nota
     * en otra octava.
     */
    internal fun capChords(notes: List<ScoreNote>, melodic: Boolean, max: Int, span: Int, dropOctaves: Boolean = false): List<ScoreNote> {
        val out = ArrayList<ScoreNote>()
        for (g in groups(notes)) {
            var uniq = g.groupBy { it.pitch }.values.map { same -> same.maxBy { it.durationBeats } }
            if (dropOctaves) {
                // La misma nota en otra octava sobra: se queda la de la melodía (arriba) o la del bajo (abajo)
                val byPc = uniq.groupBy { ((it.pitch % 12) + 12) % 12 }.values
                uniq = byPc.map { same -> if (melodic) same.maxBy { it.pitch } else same.minBy { it.pitch } }
                // ...salvo que la nota extrema sea la doblada: la melodía y el bajo nunca se pierden
                val top = g.maxBy { it.pitch }; val bottom = g.minBy { it.pitch }
                if (melodic && uniq.none { it.pitch == top.pitch }) uniq = uniq + top
                if (!melodic && uniq.none { it.pitch == bottom.pitch }) uniq = uniq + bottom
            }
            if (uniq.size <= max && uniq.maxOf { it.pitch } - uniq.minOf { it.pitch } <= span) { out += uniq; continue }
            val ordered = if (melodic) uniq.sortedByDescending { it.pitch } else uniq.sortedBy { it.pitch }
            val anchor = ordered.first()
            val keep = mutableListOf(anchor)
            val inSpan = ordered.drop(1).filter { abs(it.pitch - anchor.pitch) <= span }
            for (n in inSpan) if (keep.size < max && keep.none { (it.pitch - n.pitch) % 12 == 0 }) keep += n
            for (n in inSpan) if (keep.size < max && n !in keep) keep += n
            out += keep
        }
        return out
    }

    // ------------------------------------------------------------------ ritmo

    /**
     * Redondea ataques y finales a la rejilla [grid] (en negras) o, en cada pulso donde encaja mejor, a tresillos.
     * Si dos notas iguales caen en el mismo sitio se queda la más larga.
     */
    internal fun quantize(score: Score, notes: List<ScoreNote>, grid: Double): List<ScoreNote> {
        val tripletGrid = 1.0 / 3
        // La rejilla se cuenta desde el principio de cada compás (los compases raros, como 19/16, no la descuadran)
        fun origin(t: Double): Double = score.measureStart(score.measureOf(t + 0.1))
        fun snap(t: Double, g: Double): Double { val o = origin(t); return o + ((t - o) / g).roundToInt() * g }
        fun beatKey(t: Double): Pair<Double, Int> { val o = origin(t); return o to floor(t - o + EPS).toInt() }
        // Por pulso: ¿los ataques son de tresillo (encajan mejor en tercios que en cuartos de negra)?
        val byBeat = notes.groupBy { beatKey(it.startBeat) }
        val gridOf = HashMap<Pair<Double, Int>, Double>()
        for ((beat, ns) in byBeat) {
            val errQ = ns.sumOf { abs(it.startBeat - snap(it.startBeat, 0.25)) }
            val errT = ns.sumOf { abs(it.startBeat - snap(it.startBeat, tripletGrid)) }
            gridOf[beat] = if (errT + 0.02 < errQ) tripletGrid else grid
        }
        val placed = HashMap<Pair<Long, Int>, ScoreNote>()
        val onsets = notes.map { it.startBeat }.sorted()
        for (n in notes) {
            val g = gridOf[beatKey(n.startBeat)] ?: grid
            val s = snap(n.startBeat, g)
            // Una nota tocada a mano se suelta un poco antes (blanca con puntillo = 2,85 pulsos): si acaba poco antes
            // del final de un pulso y no empieza otra nota antes, dura hasta ese final (si no, saldría una ligadura
            // con una semicorchea y un silencio)
            var end = n.startBeat + n.durationBeats
            if (n.durationBeats >= 0.75) {
                val o = origin(end - 0.01)
                val boundary = o + Math.ceil((end - o) - EPS)
                val next = onsets.firstOrNull { it > end - 0.02 } ?: Double.MAX_VALUE
                if (boundary - end <= 0.06 * n.durationBeats + 0.03 && next >= boundary - 0.02) end = boundary
            }
            val e = maxOf(s + g, snap(end, g))
            val q = n.copy(startBeat = s, durationBeats = e - s)
            val key = (s * 1000).roundToInt().toLong() to n.pitch
            val prev = placed[key]
            if (prev == null || q.durationBeats > prev.durationBeats) placed[key] = q
        }
        return placed.values.sortedWith(compareBy({ it.startBeat }, { it.pitch }))
    }

    /** Una sola voz: cada nota se corta donde empieza la siguiente (sin solapes). */
    private fun legato(notes: List<ScoreNote>): List<ScoreNote> {
        val s = notes.sortedBy { it.startBeat }
        return s.mapIndexed { i, n ->
            val next = s.getOrNull(i + 1)
            if (next != null && n.startBeat + n.durationBeats > next.startBeat + EPS) n.copy(durationBeats = next.startBeat - n.startBeat) else n
        }.filter { it.durationBeats > EPS }
    }

    // ------------------------------------------------------------------ mano izquierda

    /** Duración del pulso: negra en 2/4, 3/4, 4/4; negra con puntillo en 6/8, 9/8, 12/8; blanca en 2/2. */
    private fun pulse(score: Score): Double = when {
        score.beatUnit == 8 && score.beatsPerMeasureNum % 3 == 0 && score.beatsPerMeasureNum >= 6 -> 1.5
        score.beatUnit == 2 -> 2.0
        else -> 4.0 / score.beatUnit
    }

    /** Medio compás si el compás tiene 4 pulsos o más; el compás entero si tiene 2 o 3. */
    private fun halfBar(score: Score): Double {
        val p = pulse(score)
        val pulses = (score.measureLengthBeats / p).roundToInt()
        return if (pulses >= 4 && pulses % 2 == 0) score.measureLengthBeats / 2 else score.measureLengthBeats
    }

    /**
     * Reduce la mano izquierda a una nota de bajo (y su quinta si [withFifth]) por cada tramo de [unit] negras,
     * contando los tramos desde el principio de cada compás. El bajo es la nota más grave que suena al principio del
     * tramo o empieza dentro de él. Si se repite el mismo bajo en el tramo siguiente, se alarga en vez de repetirse.
     */
    internal fun bassLine(score: Score, notes: List<ScoreNote>, unit: Double, tones: Int, merge: Boolean, harmonic: Double = unit,
                          harmony: List<ScoreNote> = emptyList(), melody: List<ScoreNote> = emptyList()): List<ScoreNote> {
        if (notes.isEmpty()) return notes
        val end = notes.maxOf { it.startBeat + it.durationBeats }
        // Tramos alineados con los compases
        val windows = ArrayList<Pair<Double, Double>>()
        val lastBar = score.measureOf(maxOf(0.0, end - EPS))
        for (bar in (if (score.pickupBeats > 0) 0 else 1)..lastBar) {
            val s = score.measureStart(bar)
            val len = score.measureLength(bar)
            if (len <= EPS) continue
            val k = maxOf(1, (len / unit + 0.25).toInt())
            val step = len / k
            for (i in 0 until k) windows += (s + i * step) to (s + (i + 1) * step)
        }
        data class Cell(val start: Double, var end: Double, val pitches: List<Int>, val velocity: Int)
        val cells = ArrayList<Cell>()
        var figureBass = -1   // bajo del último tramo armónico con arpegio
        for ((ws, we) in windows) {
            val starting = notes.filter { it.startBeat >= ws - CHORD_WINDOW && it.startBeat < we - CHORD_WINDOW }
            if (starting.isEmpty()) {
                // Nada nuevo: si la nota anterior sigue sonando, se alarga
                val last = cells.lastOrNull()
                if (last != null && abs(last.end - ws) < EPS && notes.any { it.startBeat < ws && it.startBeat + it.durationBeats > ws + 0.1 }) last.end = we
                continue
            }
            val sounding = notes.filter { it.startBeat < ws - CHORD_WINDOW && it.startBeat + it.durationBeats > ws + 0.1 }
            val pool = starting + sounding
            var bass = pool.minOf { it.pitch }
            var harmPool: List<ScoreNote> = pool
            // Figuras de acompañamiento (bajo Alberti, arpegios): el bajo es el más grave de todo el tramo armónico
            // (medio compás), no la nota que toque en cada pulso. Una línea de bajo en negras se respeta.
            if (harmonic > unit + EPS && starting.size >= 2) {
                val bar = score.measureOf(ws + EPS)
                val hs = score.measureStart(bar) + floor((ws - score.measureStart(bar)) / harmonic + EPS) * harmonic
                val inHarm = notes.filter { it.startBeat >= hs - CHORD_WINDOW && it.startBeat < hs + harmonic - CHORD_WINDOW }
                val dense = inHarm.size >= 2 * (harmonic / unit).roundToInt()
                if (dense) {
                    bass = minOf(bass, inHarm.minOf { it.pitch }); harmPool = pool + inHarm
                    // Un arpegio que ocupa todo el compás (Mi-Si-Mi-Fa# | Sol-Si-Sol-Fa#) sube en la segunda mitad:
                    // si dentro del compás la mitad nueva no baja cerca del bajo anterior, sigue siendo el mismo bajo
                    val midBar = hs > score.measureStart(bar) + EPS
                    if (midBar && figureBass >= 0 && bass > figureBass + 4) bass = figureBass
                    figureBass = bass
                } else figureBass = -1
            }
            // Acordes por pulso: una línea de bajo de notas sueltas sigue siendo de notas sueltas (no se añaden notas
            // donde el original no las tenía); los arpegios y el bajo Alberti sí pasan a acorde
            val wasFigure = harmPool.size > pool.size
            val t = if (merge || wasFigure) tones else minOf(tones, starting.map { it.pitch }.distinct().size)
            var chord = chordOver(bass, harmPool.map { it.pitch }, t)
            if (tones == 2 && harmony.isNotEmpty()) thirdOver(score, bass, ws, harmonic, harmony, melody)?.let { chord = it }
            val firstStart = starting.minOf { it.startBeat }
            // Si el tramo empieza en silencio (p. ej. a contratiempo), el bajo entra cuando entra la mano
            val s = if (firstStart > ws + CHORD_WINDOW && sounding.isEmpty()) quantStart(firstStart, ws, we) else ws
            val last = cells.lastOrNull()
            if (merge && last != null && last.pitches == chord && abs(last.end - s) < EPS) last.end = we
            else cells += Cell(s, we, chord, starting.maxOf { it.velocity })
        }
        // No alargar más allá de lo que tocaba la mano en el original (silencios finales)
        return cells.flatMap { c ->
            val e = minOf(c.end, maxOf(c.start + 0.5, end))
            c.pitches.map { p -> ScoreNote(p, c.start, e - c.start, c.velocity, Hand.LEFT) }
        }
    }

    /**
     * Acorde cerrado sobre [bass] con como mucho [tones] notas tomadas de [pool]: primero la quinta, luego la tercera
     * y luego la nota que más se repita; todas dentro de la octava sobre el bajo.
     */
    private fun chordOver(bass: Int, pool: List<Int>, tones: Int): List<Int> {
        if (tones <= 1) return listOf(bass)
        val counts = pool.groupingBy { ((it - bass) % 12 + 12) % 12 }.eachCount().filterKeys { it != 0 }
        val prefer = listOf(7, 4, 3) + counts.entries.sortedByDescending { it.value }.map { it.key }
        val ivs = prefer.distinct().filter { it in counts }.take(if (tones == 2) 1 else tones - 1)
        // Con 2 notas solo vale la quinta (bajo y quinta); si no la hay, el bajo solo
        val chosen = if (tones == 2) ivs.filter { it == 7 } else ivs
        return listOf(bass) + chosen.sorted().map { bass + it }
    }

    /**
     * Bajo con la tercera del acorde, que es la nota que dice si es mayor o menor, cuando la mano de la melodía no la toca en
     * ese tramo. null = la toca, o el acorde no tiene tercera sobre este bajo (entonces vale la quinta).
     */
    private fun thirdOver(score: Score, bass: Int, at: Double, harmonic: Double, harmony: List<ScoreNote>, melody: List<ScoreNote>): List<Int>? {
        val bar = score.measureStart(score.measureOf(at + EPS))
        val s = bar + floor((at - bar) / harmonic + EPS) * harmonic; val e = s + harmonic
        fun sung(notes: List<ScoreNote>, iv: Int) = notes.filter { ((it.pitch - bass) % 12 + 12) % 12 == iv }
            .sumOf { maxOf(0.0, minOf(e, it.startBeat + it.durationBeats) - maxOf(s, it.startBeat)) }
        val iv = listOf(4, 3).maxBy { sung(harmony, it) }
        // Una nota de paso no es la tercera del acorde
        if (sung(harmony, iv) < 0.2 * harmonic || sung(melody, iv) >= 0.2 * harmonic) return null
        // Una tercera muy grave suena turbia: se sube una octava
        val b = if (bass < 43) bass + 12 else bass
        return listOf(b, b + iv)
    }

    private fun quantStart(t: Double, ws: Double, we: Double): Double {
        val half = (ws + we) / 2
        return if (t < half - EPS) ws else half
    }

    // ------------------------------------------------------------------ tonalidad y tesitura

    private val MAJOR = doubleArrayOf(6.35, 2.23, 3.48, 2.33, 4.38, 4.09, 2.52, 5.19, 2.39, 3.66, 2.29, 2.88)
    private val MINOR = doubleArrayOf(6.33, 2.68, 3.52, 5.38, 2.60, 3.53, 2.54, 4.75, 3.98, 2.69, 3.34, 3.17)

    /** Tónica (0 = Do) y modo de la pieza: la armadura escrita si la hay, si no, la que mejor encaja con las notas. */
    internal fun keyOf(score: Score): Pair<Int, Boolean> {
        score.keyFifths?.let { f ->
            val major = ((7 * f) % 12 + 12) % 12
            return (if (score.minor) (major + 9) % 12 else major) to score.minor
        }
        val hist = DoubleArray(12)
        for (n in score.notes) hist[((n.pitch % 12) + 12) % 12] += n.durationBeats
        var best = 0 to false; var bestR = Double.NEGATIVE_INFINITY
        for (tonic in 0 until 12) for (minor in listOf(false, true)) {
            val prof = if (minor) MINOR else MAJOR
            val r = corr(DoubleArray(12) { prof[((it - tonic) % 12 + 12) % 12] }, hist)
            if (r > bestR) { bestR = r; best = tonic to minor }
        }
        return best
    }

    private fun corr(a: DoubleArray, b: DoubleArray): Double {
        val ma = a.average(); val mb = b.average()
        var num = 0.0; var da = 0.0; var db = 0.0
        for (i in a.indices) { num += (a[i] - ma) * (b[i] - mb); da += (a[i] - ma) * (a[i] - ma); db += (b[i] - mb) * (b[i] - mb) }
        return if (da == 0.0 || db == 0.0) 0.0 else num / Math.sqrt(da * db)
    }

    /** Quintas de la armadura para una tónica (Do = 0) y modo: Re mayor -> 2, Do menor -> -3. */
    private fun fifthsOf(tonic: Int, minor: Boolean): Int {
        val rel = if (minor) (tonic + 3) % 12 else tonic
        val f = (rel * 7) % 12   // quintas módulo 12
        return if (f > 6) f - 12 else f
    }

    /** Transporta a la tonalidad más cercana de Do, Sol o Fa mayor (La, Mi o Re menor), si la pieza tiene más de 1 alteración. */
    internal fun transposeToEasyKey(score: Score): Score {
        val (tonic, minor) = keyOf(score)
        val fifths = fifthsOf(tonic, minor)
        if (abs(fifths) <= 1) return score.copy(keyFifths = fifths, minor = minor)
        val targets = if (minor) listOf(9, 4, 2) else listOf(0, 7, 5)   // Lam, Mim, Rem / Do, Sol, Fa
        val shift = targets.map { t -> ((t - tonic) % 12 + 18) % 12 - 6 }.minBy { abs(it) }
        val newTonic = ((tonic + shift) % 12 + 12) % 12
        return score.copy(notes = score.notes.map { it.copy(pitch = it.pitch + shift) },
            keyFifths = fifthsOf(newTonic, minor), minor = minor, keys = score.keys.map { it.transposed(shift) })
    }

    /** Lleva el bajo a una zona cómoda (Mi1–Si3) doblando por octavas las notas que se salen. */
    private fun foldBass(notes: List<ScoreNote>): List<ScoreNote> =
        notes.map { n ->
            if (n.hand != Hand.LEFT) n else {
                var p = n.pitch
                while (p < 28) p += 12
                while (p > 59) p -= 12
                n.copy(pitch = p)
            }
        }
}
