package com.pianopro.core.compose

import com.pianopro.core.model.Hand
import com.pianopro.core.model.ScoreNote
import kotlin.math.abs
import kotlin.random.Random

/**
 * Teoría musical que comparten los compositores de la app: escalas, acordes en cifrado romano, conducción de voces
 * y una línea melódica que se construye a partir de un motivo.
 *
 * Todas las posiciones son en negras (como en [com.pianopro.core.model.Score]); los tonos, en números MIDI (60 = Do central).
 */

/** Escalas y modos. [steps] son los semitonos sobre la tónica. */
enum class Scale(val label: String, val steps: IntArray) {
    MAYOR("mayor", intArrayOf(0, 2, 4, 5, 7, 9, 11)),
    MENOR("menor", intArrayOf(0, 2, 3, 5, 7, 8, 10)),
    MENOR_ARMONICA("menor armónica", intArrayOf(0, 2, 3, 5, 7, 8, 11)),
    DORICA("dórica", intArrayOf(0, 2, 3, 5, 7, 9, 10)),
    MIXOLIDIA("mixolidia", intArrayOf(0, 2, 4, 5, 7, 9, 10)),
    LIDIA("lidia", intArrayOf(0, 2, 4, 6, 7, 9, 11)),
    FRIGIA("frigia", intArrayOf(0, 1, 3, 5, 7, 8, 10)),
    FRIGIA_MAYOR("frigia mayor (andaluza)", intArrayOf(0, 1, 4, 5, 7, 8, 10)),
    PENTA_MAYOR("pentatónica mayor", intArrayOf(0, 2, 4, 7, 9)),
    PENTA_MENOR("pentatónica menor", intArrayOf(0, 3, 5, 7, 10)),
    BLUES("de blues", intArrayOf(0, 3, 5, 6, 7, 10)),
    HEXATONAL("de tonos enteros", intArrayOf(0, 2, 4, 6, 8, 10)),
    JAPONESA("japonesa (in)", intArrayOf(0, 1, 5, 7, 8)),
    ARABE("árabe (hijaz)", intArrayOf(0, 1, 4, 5, 7, 8, 11));

    val minorish: Boolean get() = steps.size > 2 && steps.contains(3) && !steps.contains(4)
}

/** Tipos de acorde: intervalos sobre la fundamental. */
enum class CType(val suffix: String, val iv: IntArray) {
    MAJ("", intArrayOf(0, 4, 7)),
    MIN("m", intArrayOf(0, 3, 7)),
    DIM("°", intArrayOf(0, 3, 6)),
    AUG("+", intArrayOf(0, 4, 8)),
    SUS4("sus4", intArrayOf(0, 5, 7)),
    SUS2("sus2", intArrayOf(0, 2, 7)),
    DOM7("7", intArrayOf(0, 4, 7, 10)),
    MAJ7("maj7", intArrayOf(0, 4, 7, 11)),
    MIN7("m7", intArrayOf(0, 3, 7, 10)),
    HDIM7("m7♭5", intArrayOf(0, 3, 6, 10)),
    DIM7("°7", intArrayOf(0, 3, 6, 9)),
    SIX("6", intArrayOf(0, 4, 7, 9)),
    MIN6("m6", intArrayOf(0, 3, 7, 9)),
    ADD9("add9", intArrayOf(0, 4, 7, 14)),
    MADD9("m(add9)", intArrayOf(0, 3, 7, 14)),
    DOM9("9", intArrayOf(0, 4, 7, 10, 14)),
    MIN9("m9", intArrayOf(0, 3, 7, 10, 14)),
    MAJ9("maj9", intArrayOf(0, 4, 7, 11, 14)),
    POWER("5", intArrayOf(0, 7));
}

private val PC = arrayOf("Do", "Do#", "Re", "Mib", "Mi", "Fa", "Fa#", "Sol", "Lab", "La", "Sib", "Si")
private val PC_EN = arrayOf("C", "C#", "D", "Eb", "E", "F", "F#", "G", "Ab", "A", "Bb", "B")
fun pcName(pc: Int) = PC[pc.mod(12)]

/** Acorde concreto. [bass] = nota del bajo si es una inversión o un pedal (clase de altura), o null = la fundamental. */
data class Harm(val root: Int, val type: CType, val bass: Int? = null) {
    val pcs: List<Int> get() = type.iv.map { (root + it).mod(12) }
    val bassPc: Int get() = (bass ?: root).mod(12)
    val name: String get() = PC_EN[root.mod(12)] + type.suffix + (bass?.let { if (it.mod(12) != root.mod(12)) "/" + PC_EN[it.mod(12)] else "" } ?: "")
    val nombre: String get() = PC[root.mod(12)] + type.suffix
    fun has(pc: Int) = pcs.contains(pc.mod(12))
    /** Grado (0 fundamental, 1 tercera, 2 quinta, 3 séptima…) de la clase de altura en el acorde, o -1. */
    fun degreeOf(pc: Int): Int = type.iv.indexOfFirst { (root + it).mod(12) == pc.mod(12) }
    fun third(): Int = (root + type.iv[1]).mod(12)
    fun seventh(): Int? = type.iv.getOrNull(3)?.let { (root + it).mod(12) }
}

/** Tonalidad: tónica (0 = Do) y escala. */
data class Key(val tonic: Int, val scale: Scale) {
    val minor: Boolean get() = scale.minorish
    val pcs: List<Int> get() = scale.steps.map { (tonic + it).mod(12) }
    val name: String get() = PC[tonic.mod(12)] + " " + scale.label
    /** Armadura (quintas) para la partitura. */
    val fifths: Int get() {
        val ref = if (minor) (tonic + 3).mod(12) else tonic.mod(12)
        return MAJOR_FIFTHS[ref]
    }
    fun has(pc: Int) = pcs.contains(pc.mod(12))
    /** Relativo / dominante / subdominante… desplazando la tónica. */
    fun shift(semis: Int, scale: Scale = this.scale) = Key((tonic + semis).mod(12), scale)
    fun relative(): Key = if (minor) Key((tonic + 3).mod(12), Scale.MAYOR) else Key((tonic + 9).mod(12), Scale.MENOR)
    fun dominant(): Key = Key((tonic + 7).mod(12), if (minor) Scale.MENOR else Scale.MAYOR)
    fun parallel(): Key = Key(tonic, if (minor) Scale.MAYOR else Scale.MENOR)

    /** Grado de escala (0-based, puede ser negativo o mayor que 7) → tono MIDI, en la octava de [octaveBase] (Do de esa octava). */
    fun degreeToPitch(deg: Int, octaveBase: Int = 60): Int {
        val n = scale.steps.size
        val o = Math.floorDiv(deg, n)
        val d = deg.mod(n)
        return octaveBase + tonic + o * 12 + scale.steps[d]
    }

    /** Grado de escala más cercano a un tono (en la misma numeración que [degreeToPitch]). */
    fun pitchToDegree(pitch: Int, octaveBase: Int = 60): Int {
        var best = 0; var bd = Int.MAX_VALUE
        val n = scale.steps.size
        val approx = ((pitch - octaveBase - tonic) * n) / 12
        for (d in approx - n - 1..approx + n + 1) {
            val dd = abs(degreeToPitch(d, octaveBase) - pitch)
            if (dd < bd) { bd = dd; best = d }
        }
        return best
    }

    /** Siguiente nota de la escala hacia arriba (+) o hacia abajo (−) [steps] pasos. */
    fun step(pitch: Int, steps: Int): Int = degreeToPitch(pitchToDegree(pitch) + steps)

    companion object {
        private val MAJOR_FIFTHS = intArrayOf(0, -5, 2, -3, 4, -1, 6, 1, -4, 3, -2, 5)
    }
}

/**
 * Cifrado romano → acorde. Ejemplos: «I», «vi», «V7», «ii7», «IVmaj7», «bVII», «V7/V», «vii°7»; «V6» = primera inversión,
 * «I64» = segunda inversión, «I/5» = bajo en el 5º grado de la tonalidad; «N» = sexta napolitana; «Ger» = sexta aumentada.
 * Las alteraciones se miden contra la escala mayor de la tónica: en menor, «bVI» y «bIII» son los acordes naturales.
 */
object Roman {
    private val NUM = listOf("VII", "III", "IV", "VI", "II", "V", "I")
    private val OFF = mapOf("I" to 0, "II" to 2, "III" to 4, "IV" to 5, "V" to 7, "VI" to 9, "VII" to 11)

    fun parse(sym: String, tonic: Int): Harm {
        val parts = sym.split("/")
        if (parts.size == 2 && parts[1].length == 1 && parts[1][0] in '1'..'7') {
            // «I/5» = el acorde con el bajo en el 5º grado de la tonalidad (inversión o nota pedal)
            val h = parse(parts[0], tonic)
            return h.copy(bass = (tonic + intArrayOf(0, 2, 4, 5, 7, 9, 11)[parts[1][0] - '1']).mod(12))
        }
        if (parts.size == 2 && parts[1].isNotEmpty() && parts[1][0].let { it == 'b' || it == '#' || it.uppercaseChar() in "IV" }) {
            // Dominante secundaria: «V7/V» = el V7 de la tonalidad del V
            val target = parse(parts[1], tonic)
            return parse(parts[0], target.root)
        }
        var s = sym
        if (s == "N" || s == "N6") return Harm((tonic + 1).mod(12), CType.MAJ, (tonic + 5).mod(12))
        if (s == "Ger" || s == "It") return Harm((tonic + 8).mod(12), if (s == "Ger") CType.DOM7 else CType.DOM7)
        var acc = 0
        while (s.startsWith("b") || s.startsWith("#")) { acc += if (s[0] == 'b') -1 else 1; s = s.substring(1) }
        val num = NUM.firstOrNull { s.uppercase().startsWith(it) } ?: return Harm(tonic, CType.MAJ)
        val lower = s.substring(0, num.length).all { it.isLowerCase() }
        val suf = s.substring(num.length)
        val root = (tonic + OFF.getValue(num) + acc).mod(12)
        // Cifras de inversión: 6 = 1ª, 64 = 2ª, 65/43/42 = séptima en 1ª/2ª/3ª. «6th» = acorde con sexta añadida.
        var q = suf
        var inv = 0
        var seventh = false
        when {
            q.endsWith("64") -> { inv = 2; q = q.dropLast(2) }
            q.endsWith("65") -> { inv = 1; seventh = true; q = q.dropLast(2) }
            q.endsWith("43") -> { inv = 2; seventh = true; q = q.dropLast(2) }
            q.endsWith("42") -> { inv = 3; seventh = true; q = q.dropLast(2) }
            q.endsWith("6") && !q.endsWith("6th") -> { inv = 1; q = q.dropLast(1) }
        }
        if (seventh && !q.endsWith("7")) q += "7"
        val type = when (q) {
            "°7", "o7" -> CType.DIM7
            "ø7", "ø" -> CType.HDIM7
            "°", "o" -> CType.DIM
            "+" -> CType.AUG
            "maj7" -> CType.MAJ7
            "maj9" -> CType.MAJ9
            "sus4" -> CType.SUS4
            "sus2" -> CType.SUS2
            "add9" -> if (lower) CType.MADD9 else CType.ADD9
            "9" -> if (lower) CType.MIN9 else CType.DOM9
            "7" -> if (lower) CType.MIN7 else CType.DOM7
            "6th" -> if (lower) CType.MIN6 else CType.SIX
            "5" -> CType.POWER
            else -> if (lower) CType.MIN else CType.MAJ
        }
        val bass = if (inv == 0) null else (root + type.iv[minOf(inv, type.iv.size - 1)]).mod(12)
        return Harm(root, type, bass)
    }

    fun seq(symbols: String, tonic: Int): List<Harm> = symbols.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.map { parse(it, tonic) }
}

/** Nota en construcción (más cómoda que [ScoreNote] mientras se compone). */
data class N(val pitch: Int, val start: Double, val dur: Double, val vel: Int, val hand: Hand) {
    fun toScore() = ScoreNote(pitch.coerceIn(21, 108), start, dur, vel.coerceIn(1, 127), hand)
}

/** Acorde que suena en un tramo de la obra. */
data class HSpan(val start: Double, val dur: Double, val harm: Harm, val key: Key)

/**
 * Conducción de voces: dada una sucesión de acordes, elige para cada uno una disposición a [voices] voces
 * (de grave a agudo) que se mueva lo menos posible, sin quintas ni octavas paralelas entre voces extremas o interiores,
 * con la sensible y la séptima bien resueltas cuando se puede, y con el bajo en la nota que pide el acorde.
 */
object VoiceLeader {
    /** Registro de cada voz y separación máxima con la voz de debajo ([maxGap], null = una octava entre las de arriba). */
    data class Ranges(val low: IntArray, val high: IntArray, val maxGap: IntArray? = null)
    /** Coral a cuatro voces: bajo, tenor, contralto, soprano (tenor y bajo en la izquierda: como mucho una décima). */
    val SATB = Ranges(intArrayOf(40, 48, 55, 60), intArrayOf(60, 67, 74, 79), intArrayOf(0, 15, 12, 12))
    /** Preludio arpegiado a cinco voces: dos en la izquierda y tres en la derecha. */
    val PRELUDE5 = Ranges(intArrayOf(36, 43, 55, 60, 64), intArrayOf(52, 60, 67, 74, 79), intArrayOf(0, 14, 12, 9, 9))
    /** Acordes cerrados de la mano izquierda (bajo + 2-3 notas). */
    val LH3 = Ranges(intArrayOf(36, 47, 50), intArrayOf(52, 60, 64))
    val LH4 = Ranges(intArrayOf(36, 45, 48, 52), intArrayOf(52, 59, 62, 66))

    private fun candidates(h: Harm, r: Ranges, topFixed: Int?): List<IntArray> {
        val n = r.low.size
        val out = ArrayList<IntArray>()
        val bassOpts = (r.low[0]..r.high[0]).filter { it.mod(12) == h.bassPc }
        val pcs = h.pcs
        val cur = IntArray(n)
        fun rec(v: Int) {
            if (v == n) {
                val used = cur.map { it.mod(12) }.toSet()
                // Que estén la fundamental y la tercera (la quinta se puede omitir); la 7ª si el acorde la tiene y hay sitio
                if (!used.contains(h.root.mod(12)) && h.type != CType.DIM7) return
                if (h.type.iv.size >= 2 && h.type != CType.POWER && !used.contains(h.third())) return
                if (n >= 4 && h.seventh() != null && !used.contains(h.seventh()!!)) return
                // No doblar la sensible ni la tercera de un acorde mayor de dominante
                if (h.type == CType.DOM7 || (h.type == CType.MAJ && h.bass == null)) {
                    val t = h.third(); if (cur.count { it.mod(12) == t } > 1 && h.type == CType.DOM7) return
                }
                out += cur.clone(); return
            }
            val lo = r.low[v]; val hi = r.high[v]
            val prev = if (v == 0) Int.MIN_VALUE else cur[v - 1]
            for (p in lo..hi) {
                if (v > 0 && p <= prev) continue
                if (v == 0 && p.mod(12) != h.bassPc) continue
                if (v > 0 && !pcs.contains(p.mod(12))) continue
                // Separación: no más de una octava entre voces superiores contiguas
                if (v >= 1 && r.maxGap != null) { if (p - prev > r.maxGap[v]) continue } else if (v >= 2 && p - prev > 12) continue
                if (v == n - 1 && topFixed != null && p != topFixed) continue
                cur[v] = p
                rec(v + 1)
            }
        }
        if (bassOpts.isNotEmpty()) rec(0)
        return out
    }

    private fun cost(a: IntArray?, b: IntArray, ha: Harm?, hb: Harm): Double {
        var c = 0.0
        // Disposición: voces centradas en su registro
        for (i in b.indices) c += 0.02 * abs(b[i] - (if (b.size == 4) intArrayOf(50, 57, 64, 71)[i] else b[i]))
        if (a == null || ha == null) return c
        for (i in b.indices) {
            val d = abs(b[i] - a[i])
            c += if (i == 0) d * 0.15 else d * 0.6 + if (d > 5) (d - 5) * 1.5 else 0.0
        }
        // Quintas y octavas paralelas (y directas en las extremas)
        for (i in b.indices) for (j in i + 1 until b.size) {
            val i1 = (a[j] - a[i]).mod(12); val i2 = (b[j] - b[i]).mod(12)
            val moved = a[i] != b[i] && a[j] != b[j]
            val same = (b[i] - a[i]).let { Integer.signum(it) } == (b[j] - a[j]).let { Integer.signum(it) }
            if (moved && (i1 == 7 && i2 == 7 || i1 == 0 && i2 == 0)) c += 40.0
            if (i == 0 && j == b.size - 1 && moved && same && (i2 == 7 || i2 == 0) && abs(b[j] - a[j]) > 2) c += 6.0
        }
        // Sensible que sube a la tónica y séptima que baja
        if (ha.type == CType.DOM7 || ha.type == CType.DIM7 || ha.type == CType.MAJ && (hb.root - ha.root).mod(12) == 5) {
            val lead = ha.third()
            for (i in 1 until b.size) if (a[i].mod(12) == lead && i == b.size - 1 && (hb.root - ha.root).mod(12) == 5 && b[i] - a[i] != 1) c += 8.0
            val sev = ha.seventh()
            if (sev != null) for (i in 1 until b.size) if (a[i].mod(12) == sev && !(b[i] - a[i] in -2..-1) && b[i] != a[i]) c += 5.0
        }
        // Cruce y superposición de voces
        for (i in 0 until b.size - 1) if (b[i] > a[i + 1] || b[i + 1] < a[i]) c += 3.0
        return c
    }

    /**
     * Disposición para toda la sucesión (programación dinámica: la de menos movimiento total).
     * [melody] (opcional) fija la voz de arriba en cada acorde.
     */
    fun voice(harms: List<Harm>, r: Ranges, melody: List<Int?>? = null, start: IntArray? = null): List<IntArray> {
        if (harms.isEmpty()) return emptyList()
        val cands = harms.mapIndexed { i, h ->
            candidates(h, r, melody?.getOrNull(i)).ifEmpty { candidates(h, r, null) }.ifEmpty { listOf(fallback(h, r)) }
        }
        val costs = ArrayList<DoubleArray>()
        val back = ArrayList<IntArray>()
        costs += DoubleArray(cands[0].size) { cost(start, cands[0][it], if (start != null) harms[0] else null, harms[0]) }
        back += IntArray(cands[0].size) { -1 }
        for (k in 1 until harms.size) {
            val cs = DoubleArray(cands[k].size) { Double.MAX_VALUE }
            val bk = IntArray(cands[k].size)
            for (j in cands[k].indices) for (i in cands[k - 1].indices) {
                val v = costs[k - 1][i] + cost(cands[k - 1][i], cands[k][j], harms[k - 1], harms[k])
                if (v < cs[j]) { cs[j] = v; bk[j] = i }
            }
            costs += cs; back += bk
        }
        var j = costs.last().indices.minBy { costs.last()[it] }
        val out = ArrayList<IntArray>()
        for (k in harms.indices.reversed()) { out += cands[k][j]; j = back[k][j].coerceAtLeast(0) }
        return out.reversed()
    }

    private fun fallback(h: Harm, r: Ranges): IntArray {
        val n = r.low.size
        val out = IntArray(n)
        var p = (r.low[0]..r.high[0]).firstOrNull { it.mod(12) == h.bassPc } ?: r.low[0]
        out[0] = p
        var idx = 0
        for (v in 1 until n) {
            do { p++ } while (!h.has(p))
            out[v] = p; idx++
        }
        return out
    }

    /** Disposición cerrada de un acorde cerca de [center] con [count] notas (para acompañamientos). */
    fun close(h: Harm, center: Int, count: Int = 3, avoidBelow: Int = 0): IntArray {
        val pcs = h.pcs.take(4).let { if (count < it.size && it.size == 4) listOf(it[1], it[2], it[3]) else it }
        val opts = ArrayList<IntArray>()
        for (base in center - 8..center + 4) {
            if (!pcs.contains(base.mod(12))) continue
            val notes = ArrayList<Int>(); notes += base
            var p = base
            while (notes.size < count) { p++; if (pcs.contains(p.mod(12)) && p.mod(12) !in notes.map { it.mod(12) }) notes += p; if (p > base + 14) break }
            if (notes.size == count && notes.first() >= avoidBelow) opts += notes.toIntArray()
        }
        return opts.minByOrNull { abs(it.average() - center) } ?: intArrayOf(center)
    }
}

/** Ritmos de un compás de la melodía: inicios y duraciones (en negras, relativos al compás). */
data class Rhythm(val onsets: List<Pair<Double, Double>>) {
    companion object {
        /** Crea un ritmo a partir de duraciones seguidas; un valor negativo es un silencio. */
        fun of(vararg d: Double): Rhythm {
            var t = 0.0
            val out = ArrayList<Pair<Double, Double>>()
            for (x in d) { if (x > 0) out += t to x; t += abs(x) }
            return Rhythm(out)
        }
    }
    val length: Double get() = onsets.lastOrNull()?.let { it.first + it.second } ?: 0.0
}

/**
 * Motivo melódico: un ritmo y un contorno (pasos de escala desde su primera nota). Se puede repetir sobre otro acorde,
 * transportar por grados (progresión), invertir, aumentar o fragmentar: así la melodía de toda la obra sale de una misma idea.
 */
data class Motif(val rhythm: List<Pair<Double, Double>>, val steps: List<Int>) {
    val length: Double get() = rhythm.lastOrNull()?.let { it.first + it.second } ?: 0.0
    fun inverted() = Motif(rhythm, steps.map { -it })
    fun retro() = Motif(rhythm, steps.reversed().map { it - steps.last() })
    fun fragment(n: Int) = Motif(rhythm.take(n), steps.take(n))
    fun augmented() = Motif(rhythm.map { it.first * 2 to it.second * 2 }, steps)
    fun varied(rnd: Random): Motif {
        // Cambia una nota de dentro o el final del contorno, manteniendo el ritmo
        if (steps.size < 3) return this
        val s = steps.toMutableList()
        val i = rnd.nextInt(1, s.size)
        s[i] = s[i] + if (rnd.nextBoolean()) 1 else -1
        return Motif(rhythm, s)
    }
}

/** Utilidades de melodía comunes a los compositores. */
object Melody {
    /**
     * Realiza un motivo a partir de [startPitch] sobre los acordes que suenan, en la tonalidad [key].
     * Las notas largas o en parte fuerte se ajustan a la nota del acorde más cercana (las demás quedan como notas de paso).
     */
    fun realize(m: Motif, at: Double, startPitch: Int, key: Key, harmAt: (Double) -> Harm, low: Int, high: Int, vel: Int, hand: Hand = Hand.RIGHT, beat: Double = 1.0): List<N> {
        val out = ArrayList<N>()
        // Que todo el motivo quepa en el registro sin saltos de octava: se coloca el punto de partida
        var d0 = key.pitchToDegree(startPitch)
        val dLow = key.pitchToDegree(low); val dHigh = key.pitchToDegree(high)
        val sMin = m.steps.minOrNull() ?: 0; val sMax = m.steps.maxOrNull() ?: 0
        if (d0 + sMax > dHigh) d0 = dHigh - sMax
        if (d0 + sMin < dLow) d0 = dLow - sMin
        var prev = Int.MIN_VALUE
        for ((i, r) in m.rhythm.withIndex()) {
            val t = at + r.first
            val target = key.degreeToPitch(d0 + m.steps[i])
            val h = harmAt(t)
            val strong = isStrong(r.first, beat) || r.second >= beat
            val wantsRepeat = i > 0 && m.steps[i] == m.steps[i - 1]
            var p = target
            if (strong && !h.has(p)) {
                var best = target; var bc = Double.MAX_VALUE
                for (q in target - 4..target + 4) if (h.has(q) && q in low - 2..high + 2) {
                    val c = abs(q - target) * 2.0 + (if (q == prev && !wantsRepeat) 5.0 else 0.0)
                    if (c < bc) { bc = c; best = q }
                }
                p = best
            } else if (p == prev && !wantsRepeat) {
                p = key.step(p, if (i > 0 && m.steps[i] < m.steps[i - 1]) -1 else 1)
            }
            out += N(p, t, r.second, accent(vel, r.first, beat), hand)
            prev = p
        }
        return out
    }

    fun isStrong(pos: Double, beat: Double): Boolean {
        val q = pos / beat
        return abs(q - Math.round(q)) < 1e-6
    }

    fun accent(vel: Int, pos: Double, beat: Double): Int = if (abs(pos) < 1e-6) vel + 6 else if (isStrong(pos, beat)) vel + 2 else vel - 4

    fun nearestChordTone(p: Int, h: Harm, prev: Int = p): Int {
        var best = p; var bd = Int.MAX_VALUE
        for (q in p - 6..p + 6) if (h.has(q)) {
            val d = abs(q - p) * 4 + abs(q - prev)
            if (d < bd) { bd = d; best = q }
        }
        return best
    }

    /**
     * Contorno de un motivo nuevo (pasos de escala desde la primera nota) con una forma clara: arco, subida, bajada u ola.
     * Las notas largas se mueven por saltos de acorde (terceras, cuartas); las cortas, sobre todo por grados conjuntos.
     */
    fun contour(rnd: Random, n: Int, leapy: Double = 0.25, range: Int = 5, durs: List<Double>? = null): List<Int> {
        if (n <= 1) return List(n) { 0 }
        val shape = rnd.nextInt(4)   // 0 arco, 1 sube, 2 baja, 3 ola
        val out = ArrayList<Int>(); out += 0
        var cur = 0
        var lastLeap = 0
        for (i in 1 until n) {
            val f = i.toDouble() / (n - 1)
            var dir = when (shape) {
                0 -> if (f <= 0.6) 1 else -1
                1 -> if (rnd.nextDouble() < 0.8) 1 else -1
                2 -> if (rnd.nextDouble() < 0.8) -1 else 1
                else -> if ((i / 2) % 2 == 0) 1 else -1
            }
            // Tras un salto se vuelve por grados en dirección contraria
            if (lastLeap != 0) dir = -Integer.signum(lastLeap)
            val long = (durs?.getOrNull(i - 1) ?: 0.5) >= 1.0
            val leap = lastLeap == 0 && rnd.nextDouble() < (if (long) leapy + 0.3 else leapy)
            var size = if (leap) 2 + rnd.nextInt(if (long) 3 else 2) else if (rnd.nextDouble() < 0.06) 0 else 1
            if (abs(cur + dir * size) > range) { dir = -dir }
            cur += dir * size
            lastLeap = if (leap) dir * size else 0
            out += cur
        }
        return out
    }
}

/** Generador aleatorio con semilla visible (para poder repetir una composición). */
fun rng(seed: Long) = Random(seed)
fun <T> Random.pick(list: List<T>): T = list[nextInt(list.size)]
fun <T> Random.pickW(vararg items: Pair<T, Double>): T {
    val total = items.sumOf { it.second }
    var x = nextDouble() * total
    for ((v, w) in items) { x -= w; if (x <= 0) return v }
    return items.last().first
}
