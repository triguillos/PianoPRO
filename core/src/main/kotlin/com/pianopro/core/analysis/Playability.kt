package com.pianopro.core.analysis

import com.pianopro.core.arrange.ArrangePreset
import com.pianopro.core.arrange.Arranger
import com.pianopro.core.fingering.HandProfile
import com.pianopro.core.model.Score
import kotlin.math.abs
import kotlin.math.max

/**
 * ¿Se puede tocar esta partitura con un solo pianista y un piano?
 *
 * Pensado sobre todo para MIDIs sacados de internet, que muchas veces son la canción entera con todos sus instrumentos
 * (bajo, guitarras, cuerdas, melodía…) metidos en un solo fichero. No mira cómo ha repartido la app las manos: busca
 * él mismo el mejor reparto posible entre dos manos, ataque a ataque, y comprueba:
 *
 * - que todas las notas estén dentro de las 88 teclas (La0–Do8);
 * - que en cada momento las notas que suenan juntas quepan en dos manos (5 dedos y como mucho una décima por mano);
 * - que los saltos de cada mano den tiempo a hacerse;
 * - que ninguna mano tenga que tocar más notas por segundo de las que se pueden tocar;
 * - que una misma tecla no se repita más deprisa de lo que deja el piano;
 * - y, como aviso menor, las notas largas que habría que mantener pulsadas mientras las manos tocan otras cosas.
 */
object Playability {

    enum class Verdict(val titulo: String) {
        PLAYABLE("Se puede tocar con un piano"),
        HARD("Se puede tocar, pero es exigente"),
        ALMOST("Casi: hay pasajes que un pianista no puede tocar tal cual"),
        NOT_PLAYABLE("No se puede tocar con un solo pianista");

        val ok: Boolean get() = this == PLAYABLE || this == HARD
    }

    enum class Severity { IMPOSSIBLE, HARD, NOTE }

    enum class Kind(val texto: String) {
        OUT_OF_RANGE("notas fuera de las 88 teclas del piano"),
        TOO_MANY("más de 10 notas a la vez o más de 5 en una mano"),
        TOO_WIDE("notas a la vez demasiado separadas para dos manos"),
        JUMP("saltos que no da tiempo a hacer"),
        SPEED("pasajes más rápidos de lo que puede tocar una mano"),
        REPEAT("la misma tecla repetida muy deprisa"),
        STRETCH("acordes muy abiertos para una mano"),
        ROLL("acordes tan abiertos que hay que arpegiarlos"),
        MANY_ROLLS("muchísimos acordes que no caben en las manos (parece música para dos pianos o para varios instrumentos)"),
        HARD_JUMP("saltos muy rápidos"),
        HARD_SPEED("pasajes muy rápidos"),
        HELD("notas largas que no se pueden mantener mientras se toca lo demás (hace falta pedal o soltarlas antes)"),
    }

    data class Issue(val kind: Kind, val severity: Severity, val bars: List<Int>, val count: Int) {
        /** «compases 12, 13 y 40» (como mucho 6). */
        val barsText: String get() {
            if (bars.isEmpty()) return ""
            val shown = bars.take(6).map { it.toString() }
            val list = if (shown.size == 1) shown[0] else shown.dropLast(1).joinToString(", ") + " y " + shown.last()
            return (if (bars.size == 1) "compás " else "compases ") + list + if (bars.size > 6) "…" else ""
        }
    }

    data class Report(
        val verdict: Verdict,
        val issues: List<Issue>,
        /** Momentos (ataques) analizados y cuántos tienen algo imposible. */
        val moments: Int,
        val impossibleMoments: Int,
        /** Compases con algo imposible. */
        val impossibleBars: List<Int>,
        /** Máximo de notas que hay que tocar a la vez. */
        val maxTogether: Int,
        val lowest: Int,
        val highest: Int,
    ) {
        val summary: String get() = when (verdict) {
            Verdict.PLAYABLE -> "Cabe en dos manos y en el teclado."
            Verdict.HARD -> "Cabe en dos manos, pero tiene " + issues.filter { it.severity == Severity.HARD }.joinToString(", ") { it.kind.texto } + "."
            Verdict.ALMOST, Verdict.NOT_PLAYABLE -> {
                val n = impossibleBars.size
                "En $n ${if (n == 1) "compás" else "compases"} hay cosas que no se pueden tocar: " +
                    issues.filter { it.severity == Severity.IMPOSSIBLE }.joinToString("; ") { it.kind.texto } + "."
            }
        }
    }

    /** Resultado de probar el Arreglador: el grado más suave con el que la pieza se puede tocar. */
    data class Suggestion(val preset: ArrangePreset, val report: Report)

    const val LOWEST_KEY = 21    // La0
    const val HIGHEST_KEY = 108  // Do8

    private const val FINGERS = 5
    /** Abertura máxima de una mano (una décima mayor, mano grande) y abertura cómoda (una octava). */
    private const val MAX_SPAN = 16
    private const val EASY_SPAN = 12
    /** Más que una décima solo se puede arpegiando, y como mucho dos octavas por mano. */
    private const val ROLL_SPAN = 24
    /** Notas que empiezan a menos de esto (ms) se tocan a la vez. */
    private const val TOGETHER_MS = 35.0

    private class Moment(val ms: Double, val beat: Double, val pitches: IntArray, val held: IntArray)

    private class Hand(val lo: Int, val hi: Int) { val center get() = (lo + hi) / 2.0 }

    /** Con [hands], lo que cuenta como cómodo o alcanzable es lo que abarca cada mano del alumno. */
    fun analyze(score: Score, hands: HandProfile? = null, debug: ((String) -> Unit)? = null): Report {
        val leftMax = hands?.left?.max15 ?: MAX_SPAN; val leftEasy = hands?.left?.comfort15 ?: EASY_SPAN
        val rightMax = hands?.right?.max15 ?: MAX_SPAN; val rightEasy = hands?.right?.comfort15 ?: EASY_SPAN
        val notes = score.notes
        if (notes.isEmpty()) return Report(Verdict.PLAYABLE, emptyList(), 0, 0, emptyList(), 0, 0, 0)
        val issues = HashMap<Pair<Kind, Severity>, MutableList<Int>>()
        val impossibleAt = HashSet<Int>()       // índices de momento con algo imposible
        val rollAt = ArrayList<Int>()            // momentos con acordes que hay que arpegiar
        val impBars = sortedSetOf<Int>()
        fun bar(beat: Double) = score.measureOf(beat + 1e-6)
        fun add(kind: Kind, sev: Severity, beat: Double, moment: Int = -1) {
            issues.getOrPut(kind to sev) { ArrayList() } += bar(beat)
            if (sev == Severity.IMPOSSIBLE) { impBars += bar(beat); if (moment >= 0) impossibleAt += moment }
        }

        // Fuera del teclado
        for (n in notes) if (n.pitch < LOWEST_KEY || n.pitch > HIGHEST_KEY) add(Kind.OUT_OF_RANGE, Severity.IMPOSSIBLE, n.startBeat)

        // Momentos: notas que empiezan juntas (en tiempo real, con los cambios de tempo)
        val timed = notes.map { Triple(it, score.beatToMs(it.startBeat), score.beatToMs(it.startBeat + it.durationBeats)) }
            .sortedBy { it.second }
        val pedalOn = { beat: Double -> score.pedal.any { beat >= it.startBeat - 1e-6 && beat < it.endBeat } }
        val moments = ArrayList<Moment>()
        var i = 0
        while (i < timed.size) {
            var j = i
            while (j + 1 < timed.size && timed[j + 1].second - timed[i].second <= TOGETHER_MS) j++
            val group = timed.subList(i, j + 1)
            val ms = group.first().second
            val pitches = group.map { it.first.pitch }.filter { it in LOWEST_KEY..HIGHEST_KEY }.distinct().sorted().toIntArray()
            if (pitches.isNotEmpty()) moments += Moment(ms, group.first().first.startBeat, pitches, IntArray(0))
            i = j + 1
        }
        // Notas que siguen pulsadas en cada momento (sin pedal): solo para el aviso de notas largas
        val heldAt = HashMap<Int, IntArray>()
        run {
            var k = 0
            val active = ArrayList<Triple<Int, Double, Double>>() // (tono, inicio, fin) en ms
            for ((mi, m) in moments.withIndex()) {
                while (k < timed.size && timed[k].second < m.ms - TOGETHER_MS) {
                    val (n, s, e) = timed[k]; if (n.pitch in LOWEST_KEY..HIGHEST_KEY) active += Triple(n.pitch, s, e); k++
                }
                active.removeAll { it.third <= m.ms + 120 }
                if (active.isEmpty() || pedalOn(m.beat)) continue
                val held = active.map { it.first }.filter { it !in m.pitches }.distinct().sorted()
                if (held.isNotEmpty()) heldAt[mi] = held.toIntArray()
            }
        }

        // Reparto óptimo entre dos manos, momento a momento (programación dinámica que arrastra dónde está cada mano)
        class State(val k: Int, val cost: Double, val prev: State?, val left: Hand?, val leftMs: Double, val right: Hand?, val rightMs: Double)
        var layer: List<State> = listOf(State(-1, 0.0, null, null, 0.0, null, 0.0))
        fun handCost(lo: Int, hi: Int, n: Int, reach: Int, easy: Int): Double =
            (if (n > FINGERS) 1000.0 else 0.0) + (if (hi - lo > ROLL_SPAN) 1000.0 else if (hi - lo > reach) 40.0 else if (hi - lo > easy) 5.0 else 0.0)
        // Segundos mínimos para saltar d semitonos (imposible por debajo) y para que no sea un salto de virtuoso
        fun jumpLimit(d: Double): Double = 0.025 + 0.0022 * d
        fun jumpHard(d: Double): Double = 0.04 + 0.0035 * d
        fun moveCost(from: Hand?, fromMs: Double, to: Hand, ms: Double): Double {
            if (from == null) return 0.0
            val d = abs(to.center - from.center)
            val dt = (ms - fromMs) / 1000.0
            var c = d * 0.3
            if (d > 12) { if (dt < jumpLimit(d)) c += 500.0 else if (dt < jumpHard(d)) c += 20.0 }
            return c
        }
        for (m in moments) {
            val p = m.pitches; val n = p.size
            val next = ArrayList<State>(n + 1)
            for (k in 0..n) {
                val l = if (k > 0) Hand(p[0], p[k - 1]) else null
                val r = if (k < n) Hand(p[k], p[n - 1]) else null
                var local = 0.0
                if (l != null) local += handCost(l.lo, l.hi, k, leftMax, leftEasy) + abs(l.center - 50) * 0.05
                if (r != null) local += handCost(r.lo, r.hi, n - k, rightMax, rightEasy) + abs(r.center - 70) * 0.05
                var best: State? = null; var bestCost = Double.MAX_VALUE
                for (s in layer) {
                    var c = s.cost + local
                    if (l != null) c += moveCost(s.left, s.leftMs, l, m.ms)
                    if (r != null) c += moveCost(s.right, s.rightMs, r, m.ms)
                    if (c < bestCost) { bestCost = c; best = s }
                }
                val b = best!!
                next += State(k, bestCost, b, l ?: b.left, if (l != null) m.ms else b.leftMs, r ?: b.right, if (r != null) m.ms else b.rightMs)
            }
            // Poda: los estados equivalentes no hacen falta todos, pero con ≤ 11 por momento no merece la pena
            layer = next
        }
        // Camino elegido
        val path = ArrayList<Int>(moments.size)
        run { var s: State? = layer.minBy { it.cost }; while (s != null && s.k >= 0) { path += s.k; s = s.prev }; path.reverse() }

        var maxTogether = 0
        var lastL: Hand? = null; var lastLms = 0.0; var lastR: Hand? = null; var lastRms = 0.0
        val leftTimes = ArrayList<Pair<Double, Double>>(); val rightTimes = ArrayList<Pair<Double, Double>>() // (ms, beat)
        val lastAttack = HashMap<Int, Double>()
        for ((mi, m) in moments.withIndex()) {
            val p = m.pitches; val n = p.size; val k = path[mi]
            maxTogether = max(maxTogether, n)
            // ¿Cabe en dos manos de alguna forma?
            val fits = (0..n).any { kk -> kk <= FINGERS && n - kk <= FINGERS &&
                (kk == 0 || p[kk - 1] - p[0] <= ROLL_SPAN) && (kk == n || p[n - 1] - p[kk] <= ROLL_SPAN) }
            if (!fits) {
                val countOk = n <= 2 * FINGERS
                add(if (countOk) Kind.TOO_WIDE else Kind.TOO_MANY, Severity.IMPOSSIBLE, m.beat, mi)
                debug?.invoke("compás ${bar(m.beat)} (${m.beat}): ${p.joinToString()}")
            } else {
                val spanL = if (k > 0) p[k - 1] - p[0] else 0; val spanR = if (k < n) p[n - 1] - p[k] else 0
                if (spanL > leftMax || spanR > rightMax) add(Kind.ROLL, Severity.HARD, m.beat)
                else if (spanL > leftEasy || spanR > rightEasy) add(Kind.STRETCH, Severity.HARD, m.beat)
                // Para decidir si es música para un solo piano cuenta una mano grande, no la del alumno
                if (max(spanL, spanR) > MAX_SPAN) rollAt += mi
                // Notas largas: ¿cabe lo que suena pulsado más lo nuevo?
                heldAt[mi]?.let { h ->
                    val all = (p.toList() + h.toList()).distinct().sorted()
                    val a = all.size
                    val ok = (0..a).any { kk -> kk <= FINGERS && a - kk <= FINGERS &&
                        (kk == 0 || all[kk - 1] - all[0] <= leftMax) && (kk == a || all[a - 1] - all[kk] <= rightMax) }
                    if (!ok) add(Kind.HELD, Severity.NOTE, m.beat)
                }
            }
            val l = if (k > 0) Hand(p[0], p[k - 1]) else null
            val r = if (k < n) Hand(p[k], p[n - 1]) else null
            for ((hand, prev, prevMs) in listOf(Triple(l, lastL, lastLms), Triple(r, lastR, lastRms))) {
                if (hand == null || prev == null) continue
                val d = abs(hand.center - prev.center)
                if (d <= 12) continue
                val dt = (m.ms - prevMs) / 1000.0
                if (dt < jumpLimit(d)) add(Kind.JUMP, Severity.IMPOSSIBLE, m.beat, mi) else if (dt < jumpHard(d)) add(Kind.HARD_JUMP, Severity.HARD, m.beat)
            }
            if (l != null) { lastL = l; lastLms = m.ms; leftTimes += m.ms to m.beat }
            if (r != null) { lastR = r; lastRms = m.ms; rightTimes += m.ms to m.beat }
            // La misma tecla otra vez en menos de 50 ms: el piano apenas deja (suele ser un adorno o dos instrumentos con la misma nota)
            for (pitch in p) {
                val prev = lastAttack[pitch]
                if (prev != null && m.ms - prev < 50) add(Kind.REPEAT, Severity.HARD, m.beat)
                lastAttack[pitch] = m.ms
            }
        }
        // Velocidad: ataques por segundo de cada mano en ventanas de un segundo
        for (times in listOf(leftTimes, rightTimes)) {
            var a = 0
            var flaggedUntil = -1.0
            for (b in times.indices) {
                while (times[b].first - times[a].first > 1000) a++
                val count = b - a + 1
                if (times[b].first <= flaggedUntil) continue
                val sev = when { count > 20 -> Severity.IMPOSSIBLE; count > 14 -> Severity.HARD; else -> null } ?: continue
                if (sev == Severity.IMPOSSIBLE) add(Kind.SPEED, sev, times[a].second, moments.indexOfFirst { it.ms == times[a].first })
                else add(Kind.HARD_SPEED, sev, times[a].second)
                flaggedUntil = times[b].first + 1000
            }
        }

        // Arpegiar un acorde de vez en cuando es normal; si hay que hacerlo todo el rato, la música no es para un piano
        if (rollAt.size > moments.size * 0.07) {
            issues.remove(Kind.ROLL to Severity.HARD)
            for (mi in rollAt) add(Kind.MANY_ROLLS, Severity.IMPOSSIBLE, moments[mi].beat, mi)
        }
        val list = issues.map { (key, bars) -> Issue(key.first, key.second, bars.distinct().sorted(), bars.size) }
            .sortedWith(compareBy<Issue>({ it.severity.ordinal }, { -it.count }))
        val imp = impossibleAt.size + (issues[Kind.OUT_OF_RANGE to Severity.IMPOSSIBLE]?.size ?: 0)
        val hard = list.filter { it.severity == Severity.HARD }.sumOf { it.count }
        val m = moments.size.coerceAtLeast(1)
        val verdict = when {
            imp == 0 && impBars.isEmpty() -> if (hard > max(4.0, m * 0.08)) Verdict.HARD else Verdict.PLAYABLE
            impBars.size <= 3 || imp <= max(3, (m * 0.02).toInt()) -> Verdict.ALMOST
            else -> Verdict.NOT_PLAYABLE
        }
        val inRange = notes.map { it.pitch }
        return Report(verdict, list, moments.size, imp, impBars.toList(), maxTogether, inRange.min(), inRange.max())
    }

    /**
     * Prueba los grados del Arreglador de más suave a más fuerte y devuelve el primero con el que la pieza se puede
     * tocar (o el más fuerte si ninguno lo consigue). null si la pieza ya se puede tocar tal cual.
     */
    fun suggest(original: Score, report: Report = analyze(original), hands: HandProfile? = null): Suggestion? {
        if (report.verdict.ok) return null
        var last: Suggestion? = null
        for (p in ArrangePreset.entries) {
            if (p == ArrangePreset.NONE) continue
            val r = analyze(Arranger.arrange(original, p), hands)
            last = Suggestion(p, r)
            if (r.verdict.ok) return last
        }
        return last
    }
}
