package com.pianopro.core.tutor

import com.pianopro.core.fingering.HandProfile
import com.pianopro.core.model.Hand
import com.pianopro.core.model.Score
import com.pianopro.core.model.ScoreNote
import kotlin.math.abs

/** Lo que alcanza cómodamente cada mano entre pulgar y meñique, en semitonos (12 = una octava). */
data class Reach(val right: Int = 12, val left: Int = 12) {
    fun of(h: Hand) = if (h == Hand.RIGHT) right else left
    companion object {
        /** La medida de «Mi mano»; sin medir, una octava. */
        fun of(p: HandProfile?) = if (p == null) Reach() else Reach(p.right.comfort15.coerceIn(7, 19), p.left.comfort15.coerceIn(7, 19))
    }
}

/** Notas que una mano toca a la vez, de grave a aguda. */
internal class Ev(val beat: Double, val notes: List<ScoreNote>) {
    val lo get() = notes.first().pitch
    val hi get() = notes.last().pitch
    val span get() = hi - lo
    val center get() = (lo + hi) / 2.0
    val pitches get() = notes.map { it.pitch }
    val end get() = notes.maxOf { it.startBeat + it.durationBeats }
}

/** Notas que empiezan casi a la vez (los MIDI tocados en directo no son exactos). */
internal fun events(notes: List<ScoreNote>): List<Ev> {
    val out = ArrayList<Ev>()
    var cur = ArrayList<ScoreNote>()
    for (n in notes.sortedWith(compareBy({ it.startBeat }, { it.pitch }))) {
        if (cur.isNotEmpty() && n.startBeat - cur[0].startBeat > 0.06) { out += Ev(cur[0].startBeat, cur.sortedBy { it.pitch }); cur = ArrayList() }
        cur += n
    }
    if (cur.isNotEmpty()) out += Ev(cur[0].startBeat, cur.sortedBy { it.pitch })
    return out
}

/**
 * Reparte entre las dos manos los acordes que una sola no alcanza cuando la otra está libre en ese momento
 * (el bajo que acaba de tocar lo sostiene el pedal). Muchos MIDI ponen en el pentagrama de arriba el acorde que en
 * realidad toca la izquierda: es lo que nadie deduce de la partitura si no se lo enseñan.
 */
object HandShare {
    class Result(val score: Score, /** Pulsos en los que se ha cambiado de mano alguna nota, y hacia qué mano. */ val moved: Map<Double, Hand>)

    fun improve(score: Score, reach: Reach = Reach(), secPerBeat: (Double) -> Double): Result {
        if (!score.hasLeftHand || !score.hasRightHand) return Result(score, emptyMap())
        val evs = Hand.entries.associateWith { h -> events(score.notes.filter { it.hand == h }) }
        val change = HashSet<ScoreNote>()
        val moved = sortedMapOf<Double, Hand>()
        val shapes = HashSet<Pair<Hand, List<Int>>>()
        for (pass in 0..1) for (h in Hand.entries) {
            val o = if (h == Hand.RIGHT) Hand.LEFT else Hand.RIGHT
            val others = evs.getValue(o)
            for (e in evs.getValue(h)) {
                if (e.beat in moved) continue
                val limit = reach.of(h)
                val wide = e.span > limit || e.notes.size > 5
                if (!wide && (pass == 0 || e.notes.size < 2)) continue
                val same = others.firstOrNull { abs(it.beat - e.beat) < 0.07 }
                if (same != null && (same.span > 12 || same.notes.size > 3)) continue
                val prev = others.lastOrNull { it.beat < e.beat - 0.07 }
                val next = others.firstOrNull { it.beat > e.beat + 0.07 }
                fun time(a: Double, b: Double) = (b - a) * secPerBeat(minOf(a, b))
                // La otra mano da para una cosa más: ni acaba de tocar ni toca enseguida
                if (same == null && prev != null && time(prev.beat, e.beat) < 0.32) continue
                if (next != null && time(e.beat, next.beat) < 0.32) continue
                if (same == null && prev != null && prev.end > e.beat + 0.1 && prev.notes.size > 1) continue
                // La otra mano toca las graves si es la izquierda, las agudas si es la derecha
                fun part(k: Int) = if (o == Hand.LEFT) e.notes.subList(0, k) else e.notes.subList(e.notes.size - k, e.notes.size)
                fun stay(k: Int) = if (o == Hand.LEFT) e.notes.subList(k, e.notes.size) else e.notes.subList(0, e.notes.size - k)
                fun span(l: List<ScoreNote>) = l.last().pitch - l.first().pitch
                var best = 0; var bestCost = Double.MAX_VALUE
                for (k in 1..(if (wide) e.notes.size - 1 else e.notes.size)) {
                    val give = part(k); val keep = stay(k)
                    if (!wide && (o to give.map { it.pitch }) !in shapes) continue
                    val all = (give + (same?.notes ?: emptyList())).sortedBy { it.pitch }
                    if (span(all) > reach.of(o) || all.size > 5) continue
                    if (keep.isNotEmpty() && (span(keep) > limit || keep.size > 5)) continue
                    // Que las manos no se crucen con lo que ya toca la otra
                    if (same != null && keep.isNotEmpty() && (if (o == Hand.LEFT) same.hi > keep.first().pitch else same.lo < keep.last().pitch)) continue
                    if (prev != null && abs(prev.center - (all.first().pitch + all.last().pitch) / 2.0) > 28) continue
                    val gap = if (keep.isEmpty()) 12 else if (o == Hand.LEFT) keep.first().pitch - give.last().pitch else give.first().pitch - keep.last().pitch
                    val cost = -gap * 1.0 + (if (same != null) k * 3.0 else 0.0)
                    if (cost < bestCost) { bestCost = cost; best = k }
                }
                if (best == 0) continue
                change += part(best); moved[e.beat] = o
                if (part(best).size >= 2) shapes += o to part(best).map { it.pitch }
            }
        }
        if (change.isEmpty()) return Result(score, emptyMap())
        return Result(score.copy(notes = score.notes.map { n ->
            if (n in change) n.copy(hand = if (n.hand == Hand.RIGHT) Hand.LEFT else Hand.RIGHT, finger = null) else n }), moved)
    }
}
