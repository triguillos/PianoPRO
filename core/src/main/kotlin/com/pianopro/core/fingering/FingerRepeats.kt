package com.pianopro.core.fingering

import com.pianopro.core.model.Hand
import com.pianopro.core.model.Score
import com.pianopro.core.model.ScoreNote
import kotlin.math.abs
import kotlin.math.sign

/**
 * Lleva los dedos corregidos a mano a las repeticiones del mismo patrón en la misma mano. Son dedos fijos para
 * [AutoFingering], que adapta a ellos el resto. Por orden de preferencia, una repetición es:
 * - un compás igual (mismas notas, mismo ritmo y mismas duraciones);
 * - el mismo pasaje empezando en cualquier parte del compás ([RUN] notas o acordes seguidos iguales, o más);
 * - el mismo dibujo en otra altura (secuencias): mismos intervalos por grados y mismo ritmo. Ahí el dedo solo se copia
 *   si en la tecla nueva se toca igual: ni el pulgar ni el meñique pasan de una blanca a una negra.
 */
object FingerRepeats {
    /**
     * Dedos añadidos por repetición, por posición de la nota en [Score.notes]. [mine] son los corregidos a mano, con la
     * misma clave. No se tocan las notas con dedo propio ni las que lo traen escrito. Si la misma nota se corrigió de
     * forma distinta en dos compases iguales, vale la del último de antes (y si no hay, la del primero de después).
     */
    fun extend(score: Score, mine: Map<Int, Int>): Map<Int, Int> {
        if (mine.isEmpty()) return emptyMap()
        val out = HashMap<Int, Int>()
        for (hand in Hand.entries) {
            if (mine.keys.none { score.notes[it].hand == hand }) continue
            val bars = score.notes.indices.filter { score.notes[it].hand == hand }
                .groupBy { score.measureOf(score.notes[it].startBeat) }.toSortedMap()
                .map { (bar, idx) -> val t0 = score.measureStart(bar); idx.sortedWith(compareBy({ key(score.notes[it], t0).first }, { score.notes[it].pitch })) to t0 }
            for (same in bars.groupBy { (idx, t0) -> idx.map { key(score.notes[it], t0) } }.values) {
                if (same.size < 2) continue
                for (k in same[0].first.indices) {
                    val fingers = same.map { (idx, _) -> mine[idx[k]] }
                    if (fingers.all { it == null }) continue
                    for (b in same.indices) {
                        val i = same[b].first[k]
                        if (fingers[b] != null || score.notes[i].finger != null) continue
                        out[i] = fingers.take(b).lastOrNull { it != null } ?: fingers.drop(b).first { it != null }!!
                    }
                }
            }
            patterns(score, hand, mine, out)
        }
        return out
    }

    /** Notas o acordes seguidos que tienen que coincidir para que sea el mismo pasaje, y para una secuencia lejana. */
    private const val RUN = 4
    private const val FAR_RUN = 6
    /** No hace falta mirar más allá a cada lado de la nota, ni probar más modelos por cada nota. */
    private const val REACH = 16
    private const val TRIES = 40

    /** Un ataque de la mano: una nota o un acorde, de grave a agudo. */
    private class Hit(val at: Double, val notes: List<Int>)

    /** Copia los dedos de [mine] a los pasajes iguales y a las secuencias, sin tocar lo que ya hay en [out]. */
    private fun patterns(score: Score, hand: Hand, mine: Map<Int, Int>, out: HashMap<Int, Int>) {
        val hits = mutableListOf<Hit>()
        for (i in score.notes.indices.filter { score.notes[it].hand == hand }.sortedWith(compareBy({ score.notes[it].startBeat }, { score.notes[it].pitch }))) {
            val last = hits.lastOrNull(); val t = score.notes[i].startBeat
            if (last != null && t - last.at <= 0.02) hits[hits.lastIndex] = Hit(last.at, (last.notes + i).sortedBy { score.notes[it].pitch }) else hits += Hit(t, listOf(i))
        }
        if (hits.size < RUN) return
        fun pitch(i: Int) = score.notes[i].pitch
        fun ticks(x: Double) = Math.round(x * 48)
        // Mismo acorde (o nota) por dentro: tantas notas, a los mismos grados y con las mismas duraciones
        fun alike(a: Hit, b: Hit, exact: Boolean) = a.notes.size == b.notes.size && a.notes.indices.all { k ->
            ticks(score.notes[a.notes[k]].durationBeats) == ticks(score.notes[b.notes[k]].durationBeats) &&
                if (exact) pitch(a.notes[k]) == pitch(b.notes[k]) else degree(pitch(a.notes[k]) - pitch(a.notes[0])) == degree(pitch(b.notes[k]) - pitch(b.notes[0]))
        }
        // El paso de un ataque al siguiente es el mismo: mismo tiempo y mismo intervalo
        fun sameStep(i: Int, j: Int, exact: Boolean) = ticks(hits[i + 1].at - hits[i].at) == ticks(hits[j + 1].at - hits[j].at) &&
            (exact || degree(pitch(hits[i + 1].notes[0]) - pitch(hits[i].notes[0])) == degree(pitch(hits[j + 1].notes[0]) - pitch(hits[j].notes[0])))
        /** Tramo alrededor de [i] que coincide con el de alrededor de [j] (en ataques, contados en el primero). */
        fun run(i: Int, j: Int, exact: Boolean): IntRange? {
            if (!alike(hits[i], hits[j], exact)) return null
            var a = 0; while (a < REACH && minOf(i, j) - a > 0 && alike(hits[i - a - 1], hits[j - a - 1], exact) && sameStep(i - a - 1, j - a - 1, exact)) a++
            var b = 0; while (b < REACH && maxOf(i, j) + b < hits.lastIndex && alike(hits[i + b + 1], hits[j + b + 1], exact) && sameStep(i + b, j + b, exact)) b++
            return i - a..i + b
        }
        fun repeats(i: Int, j: Int, exact: Boolean): Boolean {
            val r = run(i, j, exact) ?: return false
            val size = r.last - r.first + 1
            if (size < RUN) return false
            val low = r.map { pitch(hits[it].notes[0]) }
            if (exact) return low.distinct().size > 1 || hits[i].notes.size > 1
            // Una escala se parece a sí misma en cualquier parte: el dibujo tiene que cambiar de sentido (o llevar acordes)
            // cerca de la nota, repetirse entero y caer en el mismo sitio del pulso
            val shift = abs(j - i)
            if (shift < 3 || size < (if (shift <= 16) minOf(shift, 16) else FAR_RUN) || ticks(hits[j].at - hits[i].at) % 48 != 0L) return false
            val near = (maxOf(r.first, i - 4)..minOf(r.last, i + 4)).toList()
            val moves = near.zipWithNext { p, q -> (pitch(hits[q].notes[0]) - pitch(hits[p].notes[0])).sign }.filter { it != 0 }
            return moves.distinct().size > 1 || near.count { hits[it].notes.size > 1 } >= 2 && moves.isNotEmpty()
        }
        // Índice de tramos de [RUN] ataques: dos notas del mismo pasaje comparten al menos uno, con la nota en el mismo sitio
        val ids = HashMap<List<Any>, Int>()
        fun windows(exact: Boolean): List<List<Pair<Int, Int>>> {
            val token = hits.indices.map { i ->
                val h = hits[i]; val low = pitch(h.notes[0])
                ids.getOrPut(listOf(exact) + h.notes.flatMap { listOf(if (exact) pitch(it) else degree(pitch(it) - low), ticks(score.notes[it].durationBeats)) }) { ids.size }
            }
            val step = (0 until hits.lastIndex).map { i -> listOf(ticks(hits[i + 1].at - hits[i].at), if (exact) 0 else degree(pitch(hits[i + 1].notes[0]) - pitch(hits[i].notes[0]))) }
            val start = (0..hits.size - RUN).map { i -> ids.getOrPut((0 until RUN).map { token[i + it] } + (0 until RUN - 1).flatMap { step[i + it] }) { ids.size } }
            return hits.indices.map { i -> (0 until RUN).mapNotNull { o -> start.getOrNull(i - o)?.let { o to it } } }
        }
        // Lo ya copiado también sirve de modelo: en una secuencia larga cada vuelta copia de la de al lado (hacia delante y
        // luego hacia atrás)
        for (exact in listOf(true, false)) {
            val win = windows(exact); val models = HashMap<Pair<Int, Int>, java.util.TreeSet<Int>>()
            fun model(h: Int) { for (w in win[h]) models.getOrPut(w) { java.util.TreeSet() }.add(h) }
            for (h in hits.indices) if (hits[h].notes.any { it in mine || it in out }) model(h)
            for (j in hits.indices + hits.indices.reversed()) {
                if (hits[j].notes.all { it in mine || it in out || score.notes[it].finger != null }) continue
                // La corrección de antes más cercana y, si no hay, la primera de después
                val near = win[j].mapNotNull { models[it] }
                val before = near.flatMap { it.headSet(j, false).descendingSet().take(TRIES) }.distinct().sortedDescending().take(TRIES)
                val after = near.flatMap { it.tailSet(j + 1).take(TRIES) }.distinct().sorted().take(TRIES)
                for (i in before + after) {
                    if (!repeats(i, j, exact)) continue
                    for (k in hits[j].notes.indices) {
                        val to = hits[j].notes[k]; val from = hits[i].notes[k]; val f = mine[from] ?: out[from] ?: continue
                        if (to in mine || to in out || score.notes[to].finger != null) continue
                        if (!exact && (f == 1 || f == 5) && black(pitch(to)) && !black(pitch(from))) continue
                        // Dentro de un acorde los dedos van en orden: si ya hay otros fijos que no lo permiten, no se copia
                        val sign = if (hand == Hand.RIGHT) 1 else -1
                        if (hits[j].notes.indices.any { q -> q != k && (mine[hits[j].notes[q]] ?: out[hits[j].notes[q]] ?: score.notes[hits[j].notes[q]].finger)?.let { g -> (g - f).sign != (q - k).sign * sign } == true }) continue
                        out[to] = f; model(j)
                    }
                }
            }
        }
    }

    private fun black(pitch: Int) = Math.floorMod(pitch, 12) in setOf(1, 3, 6, 8, 10)

    /** Intervalo por grados (segunda, tercera…), con su sentido: Do-Mi y Re-Fa son la misma tercera. */
    private fun degree(semitones: Int): Int {
        val d = abs(semitones)
        return semitones.sign * (d / 12 * 7 + intArrayOf(0, 1, 1, 2, 2, 3, 3, 4, 5, 5, 6, 6)[d % 12])
    }

    /** La nota dentro de su compás: dónde empieza, cuánto dura y qué tecla es. */
    private fun key(n: ScoreNote, barStart: Double) =
        Triple(Math.round((n.startBeat - barStart) * 48), Math.round(n.durationBeats * 48), n.pitch)
}
