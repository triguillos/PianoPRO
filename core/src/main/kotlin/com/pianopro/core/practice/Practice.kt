package com.pianopro.core.practice

import com.pianopro.core.fingering.Droppable
import com.pianopro.core.fingering.HandEase
import com.pianopro.core.model.HandSelection
import com.pianopro.core.model.Score
import com.pianopro.core.model.ScoreNote
import kotlin.math.abs

/** Un "paso" del ensayo: las notas que el alumno debe tocar a la vez en una posición. */
data class PracticeStep(val beat: Double, val pitches: Set<Int>, val bar: Int,
                        /** Acordes que la mano no abarca y de los que se puede dejar una nota interior. */
                        val droppable: List<Droppable<Int>> = emptyList(),
                        /** Tiene un acorde que la mano no abarca: se puede tocar arpegiado. */
                        val rolled: Boolean = false) {
    /** Lo que falta por tocar, sin contar la nota que se puede dejar. */
    fun missing(got: Set<Int>): Set<Int> {
        val m = pitches - got
        return if (m.isEmpty() || droppable.isEmpty()) m else m - droppable.mapNotNull { it.forgiven(m) }.toSet()
    }
}

/**
 * Qué se ensaya: un fragmento (compases [fromBar]..[toBar], ambos incluidos) de una partitura, con la mano elegida.
 * Los compases se numeran desde 1, como en la partitura impresa: la anacrusa, si la hay, va con el compás 1.
 * Si se ensaya una sola mano, la otra queda como acompañamiento para que la toque la app.
 * [ease] = lo que se admite en los acordes que la mano del alumno no abarca.
 */
class PracticePlan(val score: Score, val practiced: HandSelection, fromBar: Int, toBar: Int, ease: HandEase = HandEase.NONE) {
    val totalBars = maxOf(1, score.totalMeasures())
    val fromBar = fromBar.coerceIn(1, totalBars)
    val toBar = toBar.coerceIn(this.fromBar, totalBars)

    /** Principio y final del fragmento, en pulsos. */
    val startBeat: Double = barStart(this.fromBar)
    val endBeat: Double = barStart(this.toBar + 1)

    private fun barStart(bar: Int): Double =
        if (bar <= 1) 0.0 else score.measureStart(bar)

    private fun inRange(n: ScoreNote) = n.startBeat >= startBeat - 1e-6 && n.startBeat < endBeat - 1e-6

    private val droppable = ease.droppable.groupBy { Math.round(it.chord.first().startBeat * 96) }

    val steps: List<PracticeStep> = score.notes.filter { practiced.includes(it.hand) && inRange(it) }
        .groupBy { Math.round(it.startBeat * 96) }
        .toSortedMap()
        .map { (k, g) -> PracticeStep(g.first().startBeat, g.map { it.pitch }.toSet(), maxOf(1, score.measureOf(g.first().startBeat)),
            droppable[k].orEmpty().filter { d -> practiced.includes(d.chord.first().hand) }
                .map { d -> Droppable(d.chord.map { it.pitch }.toSet(), d.inner.map { it.pitch }.toSet()) }, g.any { it in ease.arpeggiated }) }

    /** Notas de la otra mano y de la «banda» de la partitura (las toca la app). Sin banda, vacío si se ensayan las dos manos. */
    val accompaniment: List<ScoreNote> = ((if (practiced == HandSelection.BOTH) emptyList()
        else score.notes.filter { !practiced.includes(it.hand) && inRange(it) }) + score.backing.filter { inRange(it) }).sortedBy { it.startBeat }

    val expectedNotes: Int get() = steps.sumOf { it.pitches.size }

    companion object {
        /** Si [hand] toca algo entre esos compases. */
        fun plays(score: Score, fromBar: Int, toBar: Int, hand: HandSelection): Boolean =
            score.notes.any { hand.includes(it.hand) && maxOf(1, score.measureOf(it.startBeat)) in fromBar..toBar }
    }
}

/** Resultado de una nota tocada en el modo "esperar mis notas". */
enum class WaitResult { PARTIAL, STEP_DONE, FINISHED, WRONG, IGNORED, MISSED,
    /** Nota de un acorde que llega tarde: hay que tocarlo a la vez (solo si se pide, ver [WaitFollower]). */ SPREAD }

/**
 * Modo "esperar mis notas": la partitura espera a que el alumno toque las notas del paso actual.
 * Con [continueOnError] (lo normal al tocar una obra), un fallo no bloquea. No se juzga tecla a tecla:
 * una nota que no es la que toca se apunta como fallo EN SU SITIO (el cursor no salta) y se espera a la
 * siguiente nota para saber qué ha pasado:
 *  - si la siguiente es la que tocaba, la falsa era una nota de más;
 *  - si es la del paso siguiente, la falsa sustituía a la que tocaba (nota cambiada) y se sigue desde ahí;
 *  - solo si dos notas seguidas coinciden con pasos seguidos más adelante se acepta que te has saltado notas.
 * Sin [continueOnError], espera hasta que aciertes (para aprender las notas de un pasaje difícil).
 * Cuenta los fallos por compás para saber dónde se atasca.
 */
class WaitFollower(private val steps: List<PracticeStep>, private val continueOnError: Boolean = false,
                   /** Si se da, las notas de un paso tienen que caer dentro de este margen; si no, el acorde se empieza otra vez. */
                   private val togetherMs: Double? = null) {
    private var chordAt = 0.0
    private var spreadAt = -1
    var index = 0; private set
    private val pressed = HashSet<Int>()
    var correct = 0; private set
    var wrong = 0; private set
    val errorsByBar = HashMap<Int, Int>()
    /** Notas que no eran la que tocaba y aún no se sabe si eran de más, cambiadas o un salto. */
    private val pending = ArrayList<Int>()
    /** Pulso de la última nota tocada (para el cursor); null hasta la primera nota. */
    var lastBeat: Double? = null; private set

    val current: PracticeStep? get() = steps.getOrNull(index)
    val finished: Boolean get() = index >= steps.size

    /** Del paso actual solo falta una nota que se puede dejar: vale tocarla o seguir sin ella. */
    val skippable: Boolean get() = current?.let { pressed.isNotEmpty() && it.missing(pressed).isEmpty() } ?: false

    /** Sigue sin la nota que se puede dejar. */
    fun skip() { if (skippable) { pressed.clear(); pending.clear(); index++ } }

    /** Cómo va la vuelta por compases; el que está a medias solo cuenta si ya hay un fallo en él. */
    fun barPass(): BarPass {
        val failed = errorsByBar.keys.toSet()
        val open = steps.drop(index).map { it.bar }.toSet()
        return BarPass(failed, steps.take(index).map { it.bar }.toSet() - open - failed)
    }

    private fun miss(step: PracticeStep, n: Int = 1) {
        if (n <= 0) return
        wrong += n
        errorsByBar[step.bar] = (errorsByBar[step.bar] ?: 0) + n
    }

    private fun unmiss(step: PracticeStep) {
        wrong = maxOf(0, wrong - 1)
        val e = (errorsByBar[step.bar] ?: 0) - 1
        if (e > 0) errorsByBar[step.bar] = e else errorsByBar.remove(step.bar)
    }

    private fun inStep(i: Int, pitch: Int) = steps.getOrNull(i)?.pitches?.contains(pitch) == true

    /** [ms] = cuándo se ha tocado; solo hace falta con [togetherMs]. */
    fun onNote(pitch: Int, ms: Double): WaitResult {
        val step = current ?: return WaitResult.IGNORED
        if (togetherMs != null && !step.rolled && pressed.isNotEmpty() && pitch in step.pitches && ms - chordAt > togetherMs) {
            val again = pitch in pressed && pressed.size == 1
            correct -= pressed.size; pressed.clear(); pressed += pitch; correct++
            chordAt = ms; lastBeat = step.beat
            // Un acorde suelto es un fallo, no uno por nota; y repetir la misma tecla para volver a empezar no es otro
            if (again || spreadAt == index) return if (again) WaitResult.PARTIAL else WaitResult.SPREAD
            spreadAt = index; miss(step)
            return WaitResult.SPREAD
        }
        if (pressed.isEmpty()) chordAt = ms
        return onNote(pitch)
    }

    fun onNote(pitch: Int): WaitResult {
        val step = current ?: return WaitResult.IGNORED
        // Ha dejado la nota que no alcanza y ya va por el paso siguiente
        if (skippable && (pitch !in step.pitches || pitch in pressed) && inStep(index + 1, pitch)) { skip(); return onNote(pitch) }
        if (pitch in step.pitches) {
            pending.clear()   // las notas de antes eran notas de más (ya apuntadas)
            lastBeat = step.beat
            if (pressed.add(pitch)) correct++
            if (pressed.containsAll(step.pitches)) {
                pressed.clear(); index++
                return if (finished) WaitResult.FINISHED else WaitResult.STEP_DONE
            }
            return WaitResult.PARTIAL
        }
        // Repetir una nota del paso anterior (p. ej. al soltar y volver a tocar un acorde) no es un fallo.
        val prev = steps.getOrNull(index - 1)
        if (prev != null && pitch in prev.pitches && pressed.isEmpty() && pending.isEmpty()) return WaitResult.IGNORED
        if (!continueOnError) {
            miss(step); lastBeat = step.beat
            return WaitResult.WRONG
        }
        // Acorde a medias: ya tocaste alguna nota del acorde y pasas al paso siguiente. Cada nota del acorde
        // que no has tocado cuenta como fallo y se sigue desde la nota nueva.
        if (pressed.isNotEmpty() && pending.isEmpty() && inStep(index + 1, pitch)) {
            miss(step, step.missing(pressed).size)
            pressed.clear(); index++
            val r = onNote(pitch)
            return if (r == WaitResult.FINISHED) WaitResult.FINISHED else WaitResult.MISSED
        }
        if (pending.isNotEmpty()) {
            // Nota del paso siguiente: lo de antes era una nota cambiada (ya apuntada) y se sigue desde aquí.
            // Si el paso era un acorde, las demás notas que faltaban también cuentan.
            if (inStep(index + 1, pitch)) {
                val rest = step.missing(pressed).size - 1
                if (rest > 0) miss(step, rest)
                pending.clear(); pressed.clear(); index++
                val r = onNote(pitch)
                return if (r == WaitResult.FINISHED) WaitResult.FINISHED else WaitResult.MISSED
            }
            // Salto confirmado: la nota anterior era de un paso j más adelante y esta es del paso que le sigue.
            val last = pending.last()
            val j = (1..4).firstOrNull { inStep(index + it, last) && inStep(index + it + 1, pitch) }
            if (j != null) {
                unmiss(step)                                  // la nota anterior no era falsa...
                // ...sino que te saltaste estos pasos (cada nota de un acorde saltado cuenta)
                for (k in 0 until j) miss(steps[index + k], steps[index + k].pitches.count { k > 0 || it !in pressed })
                pending.clear(); pressed.clear(); index += j
                onNote(last)
                val r = if (finished) WaitResult.FINISHED else onNote(pitch)
                return if (r == WaitResult.FINISHED) WaitResult.FINISHED else WaitResult.MISSED
            }
        }
        // Nota que no toca: fallo en su sitio; no se avanza hasta saber qué ha pasado.
        miss(step); pending += pitch; lastBeat = step.beat
        if (index == steps.lastIndex) { pending.clear(); pressed.clear(); index++; return WaitResult.FINISHED }   // no queda nada que esperar
        if (pending.size >= 3) { miss(step, maxOf(0, step.pitches.count { it !in pressed } - 3)); pending.clear(); pressed.clear(); index++; return WaitResult.MISSED }             // perdido: sigue adelante
        return WaitResult.WRONG
    }

    fun restart() { index = 0; pressed.clear(); pending.clear(); lastBeat = null }
}

/**
 * Cursor "al ritmo": a qué paso corresponde una nota que acabas de tocar (la del mismo tono más cercana en el tiempo,
 * o, si no hay ninguna, el paso más cercano). Devuelve el índice del paso o -1.
 */
fun stepForPlayedNote(steps: List<PracticeStep>, stepMs: List<Double>, pitch: Int, ms: Double, toleranceMs: Double): Int {
    var best = -1; var bestD = Double.MAX_VALUE
    for (i in steps.indices) {
        val d = abs(stepMs[i] - ms)
        if (pitch in steps[i].pitches && d <= toleranceMs && d < bestD) { best = i; bestD = d }
    }
    if (best >= 0) return best
    for (i in steps.indices) { val d = abs(stepMs[i] - ms); if (d < bestD) { best = i; bestD = d } }
    return best
}

/** Nota tocada por el alumno en el modo "al ritmo": tono y momento (ms desde el inicio de la vuelta). */
data class TimedNote(val pitch: Int, val ms: Double)

/** Resultado de una vuelta tocada "al ritmo". */
data class TimedResult(val expected: Int, val hits: Int, val extra: Int, val errorsByBar: Map<Int, Int>,
                       /** Compás y desvío (ms; + tarde) de cada paso acertado, en orden. */
                       val offsets: List<Pair<Int, Double>> = emptyList(),
                       /** Compases con y sin fallos, sin contar los de antes de empezar a tocar ni los de después de dejarlo. */
                       val pass: BarPass = BarPass.NONE) {
    /**
     * Aviso si el ritmo no es preciso aunque las notas estén bien ([beatMs] = lo que dura una negra). El límite es el 8 % de pulso
     * de desvío típico, que es donde la evaluación deja de dar un 7 en pulso y ritmo.
     */
    fun rhythmAdvice(beatMs: Double): String? = rhythm(beatMs)?.first

    /** Sin trompicones ni acelerones. Ir siempre igual de adelantado o retrasado no rompe el pulso. */
    fun steady(beatMs: Double): Boolean = rhythm(beatMs)?.second ?: true

    /** Aviso, y si aun así el pulso es firme. */
    private fun rhythm(beatMs: Double): Pair<String, Boolean>? {
        if (offsets.size < 6 || beatMs <= 0) return null
        fun median(l: List<Double>) = l.sorted().let { it[it.size / 2] }
        val mid = median(offsets.map { it.second })
        val dev = offsets.map { it.first to (it.second - mid) }
        if (median(dev.map { abs(it.second) }) > 0.08 * beatMs) {
            val bar = dev.groupBy({ it.first }, { abs(it.second) }).filterValues { it.size >= 2 }.maxByOrNull { it.value.average() }?.key
            return "Las notas están, pero el ritmo no es preciso" + (if (bar != null) ", sobre todo en el compás $bar" else "") + ". Escucha el metrónomo y cuenta en voz alta." to false
        }
        // Correr o frenar poco a poco: la primera mitad frente a la segunda
        val drift = median(dev.drop(dev.size / 2).map { it.second }) - median(dev.take(dev.size / 2).map { it.second })
        if (abs(drift) > 0.12 * beatMs) return (if (drift < 0) "Vas corriendo poco a poco" else "Vas frenando poco a poco") + ": apóyate en el metrónomo." to false
        if (abs(mid) > 0.12 * beatMs && abs(mid) > 60) return (if (mid < 0) "Vas siempre un poco adelantado: espera al pulso." else "Vas siempre un poco retrasado: prepara la mano antes.") to true
        return null
    }


    /** Porcentaje de acierto (0-100); las notas de más restan. */
    val percent: Int get() = if (expected == 0) 100 else (100.0 * maxOf(0, hits - extra / 2) / expected).toInt().coerceIn(0, 100)
}

/**
 * Corrige una vuelta tocada al ritmo: cada nota esperada se da por buena si el alumno toca ese tono
 * cerca de su momento (la tolerancia crece a tempo lento).
 */
object TimedScorer {
    fun score(steps: List<PracticeStep>, stepMs: List<Double>, played: List<TimedNote>, toleranceMs: Double): TimedResult {
        val used = BooleanArray(played.size)
        var hits = 0; var expected = 0
        val errors = HashMap<Int, Int>()
        val offsets = ArrayList<Pair<Int, Double>>()
        for ((i, st) in steps.withIndex()) {
            val t = stepMs[i]
            val offs = ArrayList<Double>()
            val got = HashSet<Int>()
            for (p in st.pitches) {
                var best = -1; var bestD = Double.MAX_VALUE
                for ((j, pn) in played.withIndex()) {
                    if (used[j] || pn.pitch != p) continue
                    val d = abs(pn.ms - t)
                    if (d <= toleranceMs && d < bestD) { best = j; bestD = d }
                }
                if (best >= 0) { used[best] = true; hits++; got += p; offs += played[best].ms - t }
            }
            val missing = st.missing(got).size
            expected += got.size + missing
            if (missing > 0) errors[st.bar] = (errors[st.bar] ?: 0) + missing
            // Un acorde que no se abarca se puede arpegiar: cuenta la nota que mejor cae
            if (offs.isNotEmpty()) offsets += st.bar to if (st.droppable.isEmpty()) offs.average() else offs.minBy { abs(it) }
        }
        val extra = used.count { !it }
        // Lo que no se ha llegado a tocar (no empezar a tiempo, dejarlo a medias) no es tropezar en esos compases
        val from = (played.minOfOrNull { it.ms } ?: Double.MAX_VALUE) - toleranceMs
        val to = (played.maxOfOrNull { it.ms } ?: -Double.MAX_VALUE) + toleranceMs
        val reached = steps.indices.filter { stepMs[it] in from..to }.map { steps[it].bar }.toSet()
        val whole = reached - steps.indices.filter { stepMs[it] !in from..to }.map { steps[it].bar }.toSet()
        return TimedResult(expected, hits, extra, errors, offsets, BarPass(errors.keys intersect whole, whole - errors.keys))
    }
}

/** Una frase musical: compases [fromBar]..[toBar] (ambos incluidos). */
data class Phrase(val fromBar: Int, val toBar: Int) {
    val bars: Int get() = toBar - fromBar + 1
}

/**
 * Busca las frases de una obra a partir de las notas (los MIDI no traen ligaduras de fraseo):
 * una frase suele acabar donde la melodía se detiene (nota larga o silencio), a menudo en una nota
 * del acorde de tónica, y las frases suelen durar 4 u 8 compases (a veces 2).
 */
object PhraseFinder {
    fun find(score: Score): List<Phrase> {
        val total = score.totalMeasures()
        val firstBar = 1   // la anacrusa, si la hay, va con el compás 1
        if (total <= 2) return listOf(Phrase(firstBar, maxOf(firstBar, total)))
        // Melodía: la voz más aguda de la mano derecha (o de lo que haya).
        val src = score.notes.filter { it.hand == com.pianopro.core.model.Hand.RIGHT }.ifEmpty { score.notes }
        val melody = src.groupBy { Math.round(it.startBeat * 96) }.toSortedMap().values.map { g -> g.maxBy { it.pitch } }
        if (melody.size < 4) return listOf(Phrase(firstBar, total))
        val iois = melody.zipWithNext { a, b -> b.startBeat - a.startBeat }.filter { it > 1e-6 }.sorted()
        val median = iois[iois.size / 2].coerceAtLeast(0.25)
        val tonic = score.keyFifths?.let { f -> val major = ((f * 7) % 12 + 12) % 12; if (score.minor) (major + 9) % 12 else major }
        val tonicTriad = tonic?.let { t -> setOf(t, (t + (if (score.minor) 3 else 4)) % 12, (t + 7) % 12) }

        // Fuerza de un final de frase al acabar el compás k (0..~2,5).
        val strength = DoubleArray(total + 2)
        for (k in 1..total) {
            val barEnd = score.measureStart(k + 1)
            val last = melody.lastOrNull { it.startBeat < barEnd - 1e-6 } ?: continue
            if (score.measureOf(last.startBeat) != k) { strength[k] = 0.6; continue }   // compás sin melodía: pausa
            val next = melody.firstOrNull { it.startBeat >= barEnd - 1e-6 }
            val gap = (next?.startBeat ?: (last.startBeat + last.durationBeats + 4)) - last.startBeat
            val rest = (next?.startBeat ?: Double.MAX_VALUE) - (last.startBeat + last.durationBeats) > median * 0.5
            var s = ((gap / median - 1.0) / 1.5).coerceIn(0.0, 2.0)
            if (rest) s += 0.5
            if (tonicTriad != null && last.pitch % 12 in tonicTriad) s += 0.3
            strength[k] = s
        }
        fun lengthBonus(len: Int) = when (len) { 4 -> 1.0; 8 -> 0.9; 6 -> 0.3; 2 -> 0.2; 3, 5 -> 0.2; else -> 0.0 }

        // Programación dinámica: la mejor partición en frases de 2 a 8 compases (1 solo si no hay otra).
        val start = 1
        val n = total
        val best = DoubleArray(n + 1) { Double.NEGATIVE_INFINITY }
        val prev = IntArray(n + 1) { -1 }
        best[start - 1] = 0.0
        for (end in start..n) for (len in 1..8) {
            val s0 = end - len + 1
            if (s0 < start || best[s0 - 1] == Double.NEGATIVE_INFINITY) continue
            // Cada frase "cuesta" algo: así no se trocea en frases de 2 compases sin motivo claro.
            // Las frases suelen acabar en compases múltiplos de 4 (cuadratura).
            val square = if (end % 4 == 0) 0.3 else 0.0
            val sc = best[s0 - 1] + (if (end == n) 1.0 else strength[end]) + lengthBonus(len) + square - 0.8 - (if (len == 1) 1.5 else 0.0)
            if (sc > best[end]) { best[end] = sc; prev[end] = s0 - 1 }
        }
        val out = ArrayList<Phrase>()
        var e = n
        while (e >= start && prev[e] >= start - 1) { out += Phrase(prev[e] + 1, e); e = prev[e] }
        out.reverse()
        // Unos compases de silencio no son una frase: van con la de antes (o con la siguiente, si la obra empieza así)
        val sounding = score.notes.mapTo(HashSet()) { maxOf(1, score.measureOf(it.startBeat)) }
        val merged = ArrayList<Phrase>()
        for (p in out) {
            val last = merged.lastOrNull()
            if (last != null && ((p.fromBar..p.toBar).none { it in sounding } || (last.fromBar..last.toBar).none { it in sounding })) merged[merged.lastIndex] = Phrase(last.fromBar, p.toBar)
            else merged += p
        }
        if (merged.isEmpty()) return listOf(Phrase(firstBar, total))
        return merged
    }
}
