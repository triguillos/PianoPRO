package com.pianopro.core.compose

import com.pianopro.core.model.Hand
import kotlin.math.abs
import kotlin.random.Random

/**
 * La mano izquierda de cada estilo. Cada figura es una lista de «golpes» dentro del compás (posición, duración y papel:
 * bajo, quinta, acorde, nota de arpegio…); al tocarla, cada golpe toma el acorde que suena en ese momento, así que la misma
 * figura sirve con un acorde por compás o con dos.
 */
class Accompaniment(private val style: ComposeStyle, private val rnd: Random) {

    private enum class R { B, B5, B5LOW, B8, BALT, BLOW, BNEXT, O, T, C, CR, SH, A, L, M, H, W, G, P5, P6, R5 }
    private data class Hit(val pos: Double, val dur: Double, val r: R, val i: Int = 0, val acc: Int = 0, val parity: Int = 0)

    private var prevBass = if (style.lowBass) 43 else 48
    private var prevClose: IntArray? = null
    /** Nota más aguda que puede tocar la izquierda (para no pisar la melodía). */
    var ceiling: Int = style.melodyLow - 2

    private fun hits(a: Accomp, barLen: Double): List<Hit> {
        val p = style.pulse
        val n = style.num.let { if (style.compound) it / 3 else it }   // pulsos por compás
        val eighth = if (style.compound) 0.5 else 0.5
        val e = (0 until Math.round(barLen / eighth).toInt()).map { it * eighth }
        fun seq(roles: List<Pair<R, Int>>, step: Double, dur: Double = step) =
            roles.mapIndexedNotNull { k, (r, i) -> val pos = k * step; if (pos < barLen - 1e-6) Hit(pos, dur, r, i) else null }
        return when (a) {
            Accomp.BLOCK -> listOf(Hit(0.0, barLen, R.B), Hit(0.0, barLen, R.C))
            Accomp.PULSE -> listOf(Hit(0.0, barLen, R.B)) + (0 until n).map { Hit(it * p, p * 0.9, R.C, acc = if (it == 0) 6 else 0) }
            Accomp.OOMPAH, Accomp.PASODOBLE -> (0 until n).map { k -> if (k % 2 == 0) Hit(k * p, p * 0.8, if (k == 0) R.BALT else R.B5LOW, acc = 8) else Hit(k * p, p * 0.6, R.C, acc = -6) }
            Accomp.MARCH -> (0 until n).map { k -> if (k % 2 == 0) Hit(k * p, p * 0.5, if (k == 0) R.BALT else R.B5LOW, acc = 10) else Hit(k * p, p * 0.45, R.C, acc = -4) }
            Accomp.WALTZ -> listOf(Hit(0.0, p, R.BALT, acc = 8), Hit(p, p * 0.8, R.C, acc = -8), Hit(2 * p, p * 0.8, R.C, acc = -10))
            Accomp.GYMNO -> listOf(Hit(0.0, p, R.B, acc = 4), Hit(p, 2 * p, R.C, acc = -6))
            Accomp.ARP_UP -> seq(e.indices.map { R.A to listOf(0, 1, 2, 3)[it % 4] }, eighth)
            Accomp.ARP_UPDOWN, Accomp.LULLABY -> seq(e.indices.map { R.A to (if (style.compound) listOf(0, 1, 2, 3, 2, 1) else listOf(0, 1, 2, 3, 4, 3, 2, 1))[it % (if (style.compound) 6 else 8)] }, eighth)
            Accomp.ALBERTI -> seq(e.indices.map { listOf(R.L, R.H, R.M, R.H)[it % 4] to 0 }, eighth)
            Accomp.BALLAD -> listOf(Hit(0.0, barLen / 2, R.A, 0, 4)) + listOf(0.5, 1.0, 1.5).map { Hit(it, 0.5, R.A, listOf(1, 2, 3)[((it - 0.5) * 2).toInt()]) } +
                if (barLen >= 4) listOf(Hit(2.0, 2.0, R.A, 1, 2)) + listOf(2.5, 3.0, 3.5).map { Hit(it, 0.5, R.A, listOf(2, 3, 2)[((it - 2.5) * 2).toInt()]) } else emptyList()
            Accomp.NOCTURNE -> if (style.compound) seq(e.indices.map { R.A to listOf(0, 1, 2, 3, 4, 3)[it % 6] }, eighth, 0.5)
                else seq((0 until Math.round(barLen * 1.5).toInt()).map { R.A to listOf(0, 1, 2, 3, 4, 3)[it % 6] }, 2.0 / 3.0)
            Accomp.BOSSA -> listOf(Hit(0.0, 1.5, R.B, acc = 4), Hit(1.5, 0.5, R.B5LOW), Hit(2.0, 1.5, R.B5LOW), Hit(3.5, 0.5, R.B)) .filter { it.pos < barLen } +
                listOf(Hit(0.0, 0.5, R.C, parity = 1), Hit(1.5, 1.0, R.C, parity = 1), Hit(3.0, 0.5, R.C, parity = 1),
                    Hit(0.5, 1.0, R.C, parity = 2), Hit(2.0, 0.5, R.C, parity = 2), Hit(3.5, 0.5, R.C, parity = 2)).filter { it.pos < barLen }
            Accomp.STRIDE, Accomp.RAGTIME -> (0 until (barLen / (if (a == Accomp.RAGTIME) 0.5 else 1.0)).toInt()).map { k ->
                val st = if (a == Accomp.RAGTIME) 0.5 else 1.0
                if (k % 2 == 0) Hit(k * st, st * 0.85, if (k % 4 == 0) R.O else R.B5LOW, acc = 6) else Hit(k * st, st * 0.6, R.C, acc = -4) }
            Accomp.WALKING -> (0 until n).map { Hit(it * p, p * 0.95, R.W, it, if (it == 0) 4 else 0) }
            Accomp.JAZZ_COMP -> listOf(Hit(0.0, 2.0, R.B, acc = 2), Hit(2.0, 2.0, R.B5LOW), Hit(0.0, 1.0, R.SH), Hit(1.5, 2.0, R.SH, acc = 4)).filter { it.pos < barLen }
            Accomp.BOOGIE -> (0 until n).flatMap { k -> listOf(Hit(k * 1.5, 1.0, R.G, 2 * k, 6), Hit(k * 1.5 + 1.0, 0.5, R.G, 2 * k + 1)) }
            Accomp.SHUFFLE -> (0 until n).flatMap { k -> val r = if (k % 2 == 0) R.P5 else R.P6; listOf(Hit(k * 1.5, 1.0, r, acc = 6), Hit(k * 1.5 + 1.0, 0.5, r)) }
            Accomp.TANGO -> (0 until (barLen / 0.5).toInt()).flatMap { k ->
                val pos = k * 0.5
                if (k % 2 == 0) listOf(Hit(pos, 0.45, if (k % 4 == 0) R.B else R.B5LOW, acc = 10), Hit(pos, 0.4, R.C, acc = 6)) else listOf(Hit(pos, 0.25, R.C, acc = -8)) }
            Accomp.HABANERA -> (0 until (barLen / 2).toInt()).flatMap { k -> val o = k * 2.0
                listOf(Hit(o, 0.75, R.B, acc = 6), Hit(o + 0.75, 0.25, R.A, 1), Hit(o + 1.0, 0.5, R.A, 2), Hit(o + 1.0, 0.5, R.C, acc = -6), Hit(o + 1.5, 0.5, R.A, 1)) }
            Accomp.ROCK8 -> e.map { Hit(it, 0.45, R.R5, acc = if (it % 2.0 == 0.0) 8 else -4) }
            Accomp.REGGAE -> listOf(Hit(0.0, 1.0, R.B, acc = 6), Hit(1.5, 0.5, R.B), Hit(2.0, 1.5, R.B5LOW), Hit(1.0, 0.3, R.C, acc = 4), Hit(3.0, 0.3, R.C, acc = 4)).filter { it.pos < barLen }
            Accomp.MONTUNO -> listOf(Hit(1.5, 1.5, R.B5LOW, acc = 4), Hit(3.0, 1.0, R.BNEXT, acc = 6), Hit(0.5, 0.5, R.C), Hit(1.5, 0.5, R.C), Hit(2.0, 0.5, R.C), Hit(3.5, 0.5, R.C)).filter { it.pos < barLen }
            Accomp.CUMBIA -> listOf(Hit(0.0, 1.0, R.B, acc = 8), Hit(1.5, 0.5, R.B5LOW), Hit(2.0, 1.0, R.B5LOW, acc = 6)) + e.filter { it % 1.0 != 0.0 }.map { Hit(it, 0.4, R.C) }
            Accomp.OSTINATO -> listOf(Hit(0.0, barLen, R.B, acc = 4)) + e.drop(0).mapIndexed { k, pos -> Hit(pos, 0.5, listOf(R.L, R.M, R.H, R.M)[k % 4], acc = -8) }
            Accomp.DRONE -> listOf(Hit(0.0, barLen, R.B), Hit(0.0, barLen, R.B5))
            Accomp.CHIP -> e.mapIndexed { k, pos -> Hit(pos, 0.45, if (k % 2 == 0) R.B else R.B8, acc = if (k % 2 == 0) 6 else -2) }
            Accomp.FLAMENCO -> listOf(Hit(0.0, 1.0, R.B, acc = 10), Hit(0.0, 0.9, R.CR, acc = 8), Hit(1.0, 0.45, R.CR, acc = -6), Hit(1.5, 0.45, R.CR, acc = -6), Hit(2.0, 0.9, R.CR, acc = 4)).filter { it.pos < barLen }
            Accomp.JIG -> (0 until n).flatMap { k -> listOf(Hit(k * 1.5, 1.0, if (k == 0) R.B else R.B5LOW, acc = 6), Hit(k * 1.5 + 1.0, 0.5, R.C, acc = -6)) }
            Accomp.GOSPEL -> listOf(Hit(0.0, 1.0, R.O, acc = 6), Hit(1.0, 1.0, R.C), Hit(2.0, 1.0, R.B5LOW, acc = 4), Hit(3.0, 0.5, R.C), Hit(3.5, 0.5, R.C, acc = -6)).filter { it.pos < barLen }
            Accomp.FUNK -> listOf(Hit(0.0, 0.25, R.B, acc = 10), Hit(0.75, 0.25, R.B8), Hit(1.5, 0.5, R.B, acc = 4), Hit(2.5, 0.25, R.B5LOW), Hit(2.75, 0.25, R.B8), Hit(3.5, 0.5, R.B),
                Hit(1.0, 0.2, R.C, acc = 6), Hit(3.0, 0.2, R.C, acc = 6)).filter { it.pos < barLen }
            Accomp.EPIC -> listOf(Hit(0.0, 2.0, R.O, acc = 8), Hit(2.0, 1.0, R.A, 2), Hit(3.0, 1.0, R.A, 3)).filter { it.pos < barLen }
            Accomp.LOFI -> listOf(Hit(0.0, 2.0, R.B, acc = 2), Hit(0.5, 1.5, R.C, acc = -4), Hit(2.0, 1.5, R.B5LOW), Hit(3.0, 1.0, R.C, acc = -6)).filter { it.pos < barLen }
            Accomp.MAQSUM -> listOf(Hit(0.0, 0.5, R.B, acc = 10), Hit(0.5, 0.5, R.T, acc = -6), Hit(1.5, 0.5, R.T), Hit(2.0, 0.5, R.B, acc = 6), Hit(3.0, 0.5, R.T)).filter { it.pos < barLen }
            Accomp.KOTO -> (0 until n).map { Hit(it * p, p, R.A, listOf(0, 2, 3, 1)[it % 4], if (it == 0) 4 else -4) }
        }
    }

    /**
     * La izquierda de un compás que empieza en [barStart]. [harmAt] da el acorde que suena en cada momento;
     * [barIndex] alterna algunas figuras (bajo alterno, bossa de dos compases).
     */
    fun bar(a: Accomp, barStart: Double, barLen: Double, barIndex: Int, vel: Int, harmAt: (Double) -> Harm): List<N> {
        val out = ArrayList<N>()
        val hs = hits(a, barLen).filter { it.parity == 0 || (it.parity == 1) == (barIndex % 2 == 0) }
        var lastWalk = prevBass
        for (h in hs) {
            val t = barStart + h.pos
            val harm = harmAt(t + 1e-6)
            val bass = bassFor(harm, t == barStart || h.pos == 0.0)
            val v = (vel + h.acc).coerceIn(20, 120)
            fun add(p: Int, d: Double = h.dur, vv: Int = v) { out += N(p, t, minOf(d, barLen - h.pos), vv, Hand.LEFT) }
            val fifthUp = bass + ((harm.root + (harm.type.iv.getOrNull(2) ?: 7)) - bass).mod(12).let { if (it == 0) 12 else it }
            when (h.r) {
                R.B -> add(bass)
                R.BLOW -> add(if (bass - 12 >= 28) bass - 12 else bass)
                R.B5 -> add(fifthUp)
                R.B5LOW -> add(if (fifthUp - 12 >= 31) fifthUp - 12 else fifthUp)
                R.B8 -> add(bass + 12)
                R.BALT -> add(if (barIndex % 2 == 1 && harm.bass == null) (if (fifthUp - 12 >= 31) fifthUp - 12 else fifthUp) else bass)
                R.BNEXT -> { val nx = harmAt(barStart + barLen + 1e-6); add(nearest(nx.bassPc, bass, 33, 50)) }
                R.O -> { val b = if (bass + 12 <= ceiling) bass else bass - 12; add(b); add(b + 12) }
                R.T -> { add(fifthUp); add(bass + 12) }
                R.C, R.CR -> {
                    val c = closeChord(harm, if (h.r == R.CR) 4 else 3, bass)
                    c.forEachIndexed { k, p -> out += N(p, t + if (h.r == R.CR) k * 0.04 else 0.0, minOf(h.dur, barLen - h.pos), v - 6, Hand.LEFT) }
                }
                R.SH -> {
                    val third = harm.third(); val top = harm.seventh() ?: (harm.root + (harm.type.iv.getOrNull(2) ?: 7)).mod(12)
                    val a3 = nearest(third, 53, 48, 60); val a7 = nearest(top, a3 + 4, a3 + 1, a3 + 11)
                    add(a3, vv = v - 6); add(a7, vv = v - 6)
                }
                R.A -> add(arp(harm, bass)[h.i.coerceIn(0, 5)])
                R.L, R.M, R.H -> { val c = closeChord(harm, 3, bass - 2, center = if (h.r == R.L) 52 else 53); add(c[when (h.r) { R.L -> 0; R.M -> 1; else -> 2 }]) }
                R.W -> {
                    val nx = harmAt(barStart + (h.i + 1) * style.pulse + 1e-6)
                    val nextIsNew = nx != harm || h.i == style.num - 1
                    val p = when {
                        h.i == 0 -> bass
                        nextIsNew && h.i == style.num - 1 -> {
                            val target = nearest(harmAt(barStart + barLen + 1e-6).bassPc, lastWalk, 33, 52)
                            if (target > lastWalk) target - 1 else target + 1
                        }
                        else -> {
                            val opts = (lastWalk - 5..lastWalk + 5).filter { it != lastWalk && it in 33..52 && (harm.has(it) || (h.i == 2 && style.scales.first().steps.contains((it - harm.root).mod(12)))) }
                            opts.minByOrNull { abs(it - lastWalk) + rnd.nextInt(3) } ?: fifthUp
                        }
                    }
                    lastWalk = p; add(p)
                }
                R.G -> { val offs = intArrayOf(0, 4, 7, 9, 10, 9, 7, 4); val r = nearest(harm.root, 40, 36, 47); add(r + offs[h.i % 8]) }
                R.P5, R.P6 -> { val r = nearest(harm.root, 43, 38, 47); add(r); add(r + if (h.r == R.P5) 7 else 9) }
                R.R5 -> { val r = nearest(harm.root, 43, 38, 50); add(r); add(r + 7) }
            }
        }
        return reachable(out)
    }

    /**
     * Que todo quepa en una mano: si un acorde suena mientras se mantiene el bajo y queda a más de una décima,
     * se baja de octava; si aun así no cabe, se quitan las notas de arriba o se suelta el bajo antes.
     */
    private fun reachable(ns: MutableList<N>): MutableList<N> {
        val list = ns.sortedWith(compareBy({ it.start }, { it.pitch })).toMutableList()
        val starts = list.map { it.start }.distinct()
        for (t in starts) {
            val group = list.filter { abs(it.start - t) < 1e-6 }
            val held = list.filter { it.start < t - 1e-6 && it.start + it.dur > t + 1e-6 }
            val all = group + held
            val lo = all.minOf { it.pitch }; val hi = all.maxOf { it.pitch }
            if (hi - lo <= 14) continue
            val upper = group.filter { it.pitch > lo }
            val shifted = upper.map { it.copy(pitch = it.pitch - 12) }
            if (upper.isNotEmpty() && shifted.all { it.pitch > lo + 2 } && shifted.maxOf { it.pitch } - lo <= 14 &&
                shifted.map { it.pitch }.distinct().size == shifted.size && shifted.none { s -> all.any { it.pitch == s.pitch && it !in upper } }) {
                list.removeAll(upper); list.addAll(shifted); continue
            }
            // Soltar el bajo que se mantenía (con pedal sigue sonando)
            for (h in held) if (hi - h.pitch > 14) { list.remove(h); list += h.copy(dur = t - h.start) }
            val stillLo = (group + list.filter { it.start < t - 1e-6 && it.start + it.dur > t + 1e-6 }).minOf { it.pitch }
            val tooHigh = group.filter { it.pitch - stillLo > 15 }
            if (tooHigh.size < group.size) list.removeAll(tooHigh)
            else list.removeAll(group.filter { it.pitch != group.minOf { g -> g.pitch } && it.pitch - stillLo > 15 })
        }
        return list
    }

    private fun closeChord(h: Harm, count: Int, bass: Int, center: Int = if (style.lowBass) 55 else 58): IntArray {
        val c = (if (h.type == CType.POWER) intArrayOf(nearest(h.root, center, 48, 62), nearest(h.root, center, 48, 62) + 7)
            else VoiceLeader.close(h, center.coerceAtMost(ceiling - 4), count, avoidBelow = bass + 3))
        // Que no suba por encima de la melodía
        val shifted = if (c.isNotEmpty() && c.last() > ceiling) c.map { it - 12 }.toIntArray() else c
        prevClose = shifted
        return shifted
    }

    private fun arp(h: Harm, bass: Int): IntArray {
        val third = (h.third() - bass).mod(12)
        val fifth = (h.root + (h.type.iv.getOrNull(2) ?: 7) - bass).mod(12).let { if (it == 0) 7 else it }
        val top = h.seventh()?.let { (it - bass).mod(12) } ?: 12
        val raw = intArrayOf(bass, bass + fifth, bass + 12, bass + 12 + third, bass + 12 + fifth, bass + 12 + top)
        return raw.map { var p = it; while (p > ceiling && p - 12 > bass) p -= 12; p }.toIntArray()
    }

    private fun bassFor(h: Harm, update: Boolean): Int {
        val lo = if (style.lowBass) 36 else 43
        val b = nearest(h.bassPc, prevBass, lo, lo + 11)
        if (update) prevBass = b
        return b
    }

    private fun nearest(pc: Int, near: Int, lo: Int, hi: Int): Int {
        var best = lo; var bd = Int.MAX_VALUE
        for (p in lo..hi) if (p.mod(12) == pc.mod(12) && abs(p - near) < bd) { bd = abs(p - near); best = p }
        return best
    }
}
