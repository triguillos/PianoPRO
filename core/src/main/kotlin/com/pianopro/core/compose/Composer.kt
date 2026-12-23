package com.pianopro.core.compose

import com.pianopro.core.musicxml.KeyPlan
import com.pianopro.core.model.ChordSymbol
import com.pianopro.core.model.Hand
import com.pianopro.core.model.PedalSpan
import com.pianopro.core.model.Score
import com.pianopro.core.model.TempoChange
import kotlin.math.abs
import kotlin.random.Random

/** Duración de la obra. */
enum class PieceLength(val label: String) { CORTA("Corta"), MEDIA("Media"), LARGA("Larga") }

/** Resultado de componer: la partitura y una explicación de cómo está hecha. */
data class Composition(val score: Score, val title: String, val summary: String, val details: List<String>, val seed: Long, val styleId: String)

/** Lo que pide el alumno. null = que lo decida la app. */
data class ComposeRequest(
    val style: ComposeStyle? = null,
    val tonic: Int? = null,
    val minor: Boolean? = null,
    val bpm: Int? = null,
    val length: PieceLength = PieceLength.MEDIA,
    val seed: Long = System.nanoTime(),
)

/**
 * Compositor por estilos: escribe una obra para piano completa (introducción, tema, contraste, vuelta y coda)
 * con la armonía, la figura de la izquierda y el carácter del estilo elegido. Todo sale de un par de motivos
 * que se repiten, se transportan y se varían, como hace un compositor de verdad.
 */
object Composer {

    private val NOUNS = listOf("Luna", "Brisa", "Canción", "Danza", "Sombra", "Calle", "Tarde", "Noche", "Lluvia", "Estrella", "Orilla", "Ventana", "Memoria", "Carta", "Isla", "Plaza")
    private val OF = listOf("del puerto", "de agosto", "del faro", "de cristal", "del sur", "de los almendros", "de medianoche", "del río",
        "de terciopelo", "de las colinas", "del tranvía", "de invierno", "de papel", "del desván", "de los molinos", "de octubre")

    fun title(rnd: Random) = rnd.pick(NOUNS) + " " + rnd.pick(OF)

    /** Tonalidades cómodas en el piano. */
    val MAJOR_KEYS = listOf(0, 7, 5, 2, 10, 3, 9)
    val MINOR_KEYS = listOf(9, 4, 2, 7, 0, 11)

    fun chooseKey(style: ComposeStyle, req: ComposeRequest, rnd: Random): Key {
        val wantMinor = req.minor
        val scales = style.scales.filter { wantMinor == null || it.minorish == wantMinor || (it.steps.size < 7 && it != Scale.BLUES) }.ifEmpty { style.scales }
        val scale = rnd.pick(scales)
        val tonic = req.tonic ?: rnd.pick(if (scale.minorish) MINOR_KEYS else MAJOR_KEYS)
        return Key(tonic, scale)
    }

    fun compose(req: ComposeRequest): Composition {
        val rnd = Random(req.seed)
        val style = req.style ?: rnd.pick(Styles.all)
        val key = chooseKey(style, req, rnd)
        val bpm = req.bpm ?: (style.bpm.first + rnd.nextInt(style.bpm.last - style.bpm.first + 1))
        val w = PieceWriter(style, key, rnd)
        val form = formFor(style, req.length)
        form.forEachIndexed { i, s -> w.section(s, form.getOrNull(i + 1)) }
        val name = title(rnd)
        val score = w.score("$name (${style.label})", bpm.toDouble())
        val formName = form.joinToString(" – ") { SECTION_NAMES[it] ?: it.toString() }
        val summary = "${style.label} en ${key.name} · $bpm ppm · ${style.num}/${style.den} · ${w.bars} compases"
        val details = listOf(
            "Forma: $formName.",
            "Armonía de la parte A: " + w.progressionText('A') + ".",
            "Mano izquierda: " + accompName(w.accomp) + ".",
            "La melodía sale de dos motivos de un compás que se repiten, se transportan y se varían.",
        ) + w.notes
        return Composition(score, "$name", summary, details, req.seed, style.id)
    }

    val SECTION_NAMES = mapOf('I' to "Introducción", 'A' to "A", 'B' to "B", 'C' to "Puente", 'R' to "A'", 'K' to "Coda")

    fun formFor(style: ComposeStyle, length: PieceLength): List<Char> {
        val base = style.form.split(" ").filter { it.isNotEmpty() }.map { it[0] }
        return when (length) {
            PieceLength.CORTA -> base.filterIndexed { i, c -> !(c == 'A' && base.take(i).contains('A')) }
            PieceLength.MEDIA -> base
            PieceLength.LARGA -> base.flatMapIndexed { i, c -> if (c == 'R' && i == base.lastIndexOf('R')) listOf('C', 'B', 'R') else listOf(c) }
        }
    }

    fun accompName(a: Accomp): String = when (a) {
        Accomp.BLOCK -> "acordes largos"; Accomp.PULSE -> "acorde en cada pulso"; Accomp.OOMPAH -> "bajo alterno y acorde (um-pa)"
        Accomp.WALTZ -> "bajo y dos acordes de vals"; Accomp.MARCH -> "bajo y acorde de marcha"; Accomp.ARP_UP -> "arpegio ascendente"
        Accomp.ARP_UPDOWN -> "arpegio que sube y baja"; Accomp.ALBERTI -> "bajo Alberti"; Accomp.BALLAD -> "bajo largo y acorde desgranado"
        Accomp.NOCTURNE -> "arpegios amplios de nocturno"; Accomp.BOSSA -> "bajo y acordes sincopados de bossa"; Accomp.STRIDE -> "stride (bajo grave y acorde)"
        Accomp.WALKING -> "walking bass en negras"; Accomp.JAZZ_COMP -> "bajo y acordes de jazz a contratiempo"; Accomp.BOOGIE -> "bajo de boogie-woogie"
        Accomp.SHUFFLE -> "shuffle de quinta y sexta"; Accomp.TANGO -> "marcato de tango"; Accomp.HABANERA -> "ritmo de habanera"
        Accomp.ROCK8 -> "quintas en corcheas"; Accomp.REGGAE -> "acordes a contratiempo"; Accomp.MONTUNO -> "tumbao del bajo"
        Accomp.CUMBIA -> "bajo de cumbia y acordes a contratiempo"; Accomp.OSTINATO -> "ostinato repetitivo"; Accomp.DRONE -> "bordón de quinta"
        Accomp.CHIP -> "bajo en octavas de 8 bits"; Accomp.FLAMENCO -> "rasgueos"; Accomp.JIG -> "bajo y acorde de jiga"
        Accomp.LULLABY -> "balanceo de nana"; Accomp.GOSPEL -> "octavas y acordes de gospel"; Accomp.FUNK -> "bajo de funk"
        Accomp.EPIC -> "octavas graves y arpegio"; Accomp.GYMNO -> "bajo y acorde de séptima"; Accomp.LOFI -> "acordes relajados"
        Accomp.MAQSUM -> "ritmo maqsum"; Accomp.KOTO -> "notas sueltas como un koto"; Accomp.RAGTIME -> "bajo saltarín de ragtime"
        Accomp.PASODOBLE -> "bajo y acorde de pasodoble"
    }
}

/**
 * Escribe la obra sección a sección. Lo usan el compositor por estilos, «Terminar mi idea» (que le da la melodía del alumno
 * como primer motivo) y la improvisación (que le pide secciones sin fin).
 */
class PieceWriter(val style: ComposeStyle, var key: Key, private val rnd: Random) {
    val notes = ArrayList<String>()
    private val out = ArrayList<N>()
    private val spans = ArrayList<HSpan>()
    private val pedals = ArrayList<PedalSpan>()
    private val tempoMarks = ArrayList<Pair<Double, Double>>()   // (pulso, factor)
    private val acc = Accompaniment(style, rnd)
    val accomp: Accomp = rnd.pick(style.accomp)
    var cursor = 0.0; private set
    var bars = 0; private set
    private val progs = HashMap<Char, List<String>>()
    private var motifs: MutableList<Motif>? = null
    private var motifsB: MutableList<Motif>? = null
    private var lastPitch = (style.melodyLow + style.melodyHigh) / 2
    private var seen = HashSet<Char>()
    /** Motivos que vienen de fuera (la idea del alumno). */
    var givenMotifs: List<Motif>? = null
    /** Melodía exacta del alumno para el principio de la primera A (pulsos relativos al inicio de la sección). */
    var givenOpening: List<N>? = null
    /** Intensidad extra (la improvisación la va subiendo). */
    var energy = 0
    val barLen get() = style.barLen

    /** Progresión (un símbolo por compás) de una sección, ya con su cadencia. */
    fun progressionText(c: Char) = progFor(c, barsFor(c)).joinToString(" | ") { tok -> tok.split(",").filter { !it.startsWith("@") }.joinToString(" ") { Roman.parse(it, key.tonic).nombre } }

    private fun tonicTok() = if (key.minor && style.scales.first() != Scale.BLUES) "i" else "I"

    private fun progFor(kind: Char, nb: Int, halfEnd: Boolean = false): List<String> {
        val group = when (kind) { 'B' -> 'B'; 'C' -> 'C'; else -> 'A' }
        custom[kind]?.let { return it }
        if (kind != 'B' && kind != 'C') custom['A']?.let { a -> return (0 until nb).map { a[it % a.size] } }
        val raw = progs.getOrPut(group) {
            val pool = if (group == 'A') style.progA else style.progB
            val r = rnd.pick(if (group == 'C' && pool.size > 1) pool.drop(1) else pool).split(" ").filter { it.isNotEmpty() }
            (0 until nb).map { r[it % r.size] }
        }
        val toks = (0 until nb).map { raw[it % raw.size] }.toMutableList()
        // Cadencias: la A termina en la tónica (o en la dominante si después viene otra A); la B prepara la vuelta con la dominante.
        val fixed = style.progA.firstOrNull().orEmpty().split(" ").count { it.isNotEmpty() } == 12 || style.dominant == tonicTok() || style.dominant == tonicTok() + "5"
        if (!fixed && nb >= 4 && kind != 'I' && kind != 'K') {
            if (kind == 'B' || kind == 'C' || halfEnd) toks[nb - 1] = style.dominant
            else { toks[nb - 2] = style.dominant; toks[nb - 1] = tonicTok() }
        }
        return toks
    }

    /** Progresiones fijas por sección (las usa el compositor clásico): un elemento por compás. */
    val custom = HashMap<Char, List<String>>()

    private fun barsFor(kind: Char): Int {
        custom[kind]?.let { return it.size }
        if (kind == 'A' || kind == 'R') custom['A']?.let { return it.size }
        val twelve = style.progA.firstOrNull()?.split(" ")?.count { it.isNotEmpty() } == 12
        return when (kind) {
            'I' -> if (style.barLen <= 2.0) 4 else 2
            'K' -> if (style.barLen <= 2.0) 4 else 3
            else -> if (twelve) 12 else if (style.barLen <= 2.0) 16 else 8
        }
    }

    private fun harmAt(t: Double): Harm = spans.lastOrNull { t >= it.start - 1e-6 }?.harm ?: Harm(key.tonic, CType.MAJ)
    private fun keyAt(t: Double): Key = spans.lastOrNull { t >= it.start - 1e-6 }?.key ?: key

    /** «@V» dentro de una progresión: desde ahí los acordes se leen en la tonalidad de la dominante (y así con las demás). */
    fun keyFrom(marker: String, home: Key): Key {
        val m = marker.removePrefix("@")
        val minorM = m.firstOrNull()?.isLowerCase() == true
        var acc = 0; var r = m
        while (r.startsWith("b") || r.startsWith("#")) { acc += if (r[0] == 'b') -1 else 1; r = r.substring(1) }
        val off = mapOf("I" to 0, "II" to 2, "III" to 4, "IV" to 5, "V" to 7, "VI" to 9, "VII" to 11)
        val base = listOf("VII", "III", "IV", "VI", "II", "V", "I").firstOrNull { r.uppercase().startsWith(it) } ?: "I"
        // En menor, III, VI y VII son los naturales (un semitono más bajos que en mayor)
        val minorAdj = if (home.minor && base in listOf("III", "VI", "VII") && acc == 0) -1 else 0
        return Key((home.tonic + off.getValue(base) + acc + minorAdj).mod(12), if (minorM) Scale.MENOR else Scale.MAYOR)
    }

    private fun dyn(kind: Char): Int = when (kind) {
        'I' -> 58; 'A' -> if (seen.contains('A')) 70 else 66; 'B' -> 76; 'C' -> 72; 'R' -> 74; 'K' -> 62; else -> 68
    } + energy * 3

    /** Escribe una sección: 'I' introducción, 'A', 'B', 'C' puente, 'R' vuelta de A, 'K' coda. */
    fun section(kind: Char, next: Char? = null, inKey: Key? = null) {
        if (inKey != null) key = inKey
        val nb = barsFor(kind)
        val start = cursor
        val aProg = if (kind == 'I' || kind == 'K') progFor('A', barsFor('A')) else emptyList()
        val dom = if (style.dominant != tonicTok()) style.dominant else null
        val toks = custom[kind] ?: when (kind) {
            'I' -> aProg.take(nb).toMutableList().also { if (dom != null && nb >= 2) it[nb - 1] = dom }
            'K' -> {
                val pre = aProg.getOrNull(aProg.size - 3) ?: "IV"
                (listOf(pre, dom ?: aProg.getOrElse(aProg.size - 2) { "IV" }) + List(nb - 2) { tonicTok() }).take(nb)
            }
            else -> custom[kind] ?: progFor(kind, nb, halfEnd = kind == 'A' && next == 'A')
        }
        // Acordes
        var local = key
        for ((i, tok) in toks.withIndex()) {
            val parts = tok.split(",").filter { it.isNotEmpty() }.filter { p -> if (p.startsWith("@")) { local = keyFrom(p, key); false } else true }
            val d = barLen / parts.size
            parts.forEachIndexed { k, sym -> spans += HSpan(start + i * barLen + k * d, d, Roman.parse(sym, local.tonic), local) }
            if (style.pedal) pedals += PedalSpan(start + i * barLen, start + (i + 1) * barLen - 0.05)
        }
        val vel = dyn(kind)
        // Izquierda
        acc.ceiling = style.melodyLow - 1 + if (kind == 'B') 2 else 0
        for (i in 0 until nb) {
            val bs = start + i * barLen
            if (kind == 'K' && i == nb - 1) {
                // Acorde final largo
                val h = harmAt(bs)
                val b = (36..47).first { it.mod(12) == h.bassPc }
                out += N(b, bs, barLen, vel, Hand.LEFT); out += N(b + 12, bs, barLen, vel - 4, Hand.LEFT)
                if (h.type != CType.POWER) out += N(b + ((h.root + h.type.iv[2]) - b).mod(12), bs, barLen, vel - 10, Hand.LEFT)
            } else out += acc.bar(accomp, bs, barLen, i, vel - 12, ::harmAt)
        }
        // Derecha
        if (kind != 'I') melody(kind, start, nb, vel + 10)
        else if (rnd.nextBoolean() && nb >= 2) {
            // La introducción anticipa el motivo en el último compás
            val m = ensureMotifs()[0]
            out += Melody.realize(m.fragment(maxOf(2, m.rhythm.size / 2)), start + (nb - 1) * barLen, startPitch(harmAt(start + (nb - 1) * barLen), lastPitch), key, ::harmAt, style.melodyLow, style.melodyHigh, vel, beat = style.pulse)
        }
        if (kind == 'K') { tempoMarks += (start + (nb - 2) * barLen) to 0.9; tempoMarks += (start + (nb - 1) * barLen) to 0.75 }
        cursor = start + nb * barLen
        bars += nb
        seen += kind
    }

    private fun startPitch(h: Harm, near: Int): Int = Melody.nearestChordTone(near.coerceIn(style.melodyLow + 2, style.melodyHigh - 4), h, near)

    private fun rhythmPool(feel: Feel): List<DoubleArray> {
        val bl = barLen
        val pools: List<DoubleArray> = when (feel) {
            Feel.SIMPLE -> listOf(d(1, 1, 1, 1), d(1, 1, 2), d(2, 1, 1), d(1, .5, .5, 1, 1), d(.5, .5, 1, 2), d(1.5, .5, 1, 1), d(1, 1, 1.5, .5), d(.5, .5, .5, .5, 1, 1))
            Feel.POP -> listOf(d(1, .5, 1, .5, 1), d(-.5, .5, .5, 1, .5, 1), d(.5, 1, .5, 2), d(1.5, 1.5, 1), d(-1, .5, .5, 1, 1), d(.5, .5, .5, 1, .5, 1), d(1, 1, .5, 1.5))
            Feel.LONG -> listOf(d(2, 2), d(3, 1), d(1, 1, 2), d(1.5, .5, 2), d(2, 1, 1), d(4), d(1, 3))
            Feel.DOTTED -> listOf(d(1.5, .5, 1, 1), d(1.5, .5, 1.5, .5), d(1, .75, .25, 2), d(.75, .25, .75, .25, 2), d(1.5, .5, 2))
            Feel.RUN -> listOf(d(.5, .5, .5, .5, .5, .5, .5, .5), d(.25, .25, .5, .5, .5, 1, 1), d(.5, .5, 1, .25, .25, .25, .25, 1), d(1, .5, .5, .5, .5, 1), d(.25, .25, .25, .25, .5, .5, 2))
            Feel.BOSSA -> listOf(d(1.5, 1, 1.5), d(.5, 1, 1, .5, 1), d(-.5, 1.5, .5, 1.5), d(1, .5, 1, 1.5), d(1.5, .5, 2))
            Feel.WALTZ -> listOf(d(2, 1), d(1, 1, 1), d(3), d(1.5, .5, 1), d(1, .5, .5, 1), d(2, .5, .5))
            Feel.MAZURKA -> listOf(d(.75, .25, 1, 1), d(1, 1.5, .5), d(.5, .5, 2), d(1, 2))
            Feel.COMPOUND -> listOf(d(1, .5, 1, .5), d(1.5, 1.5), d(.5, .5, .5, 1.5), d(1.5, 1, .5), d(3), d(1, .5, 1.5))
            Feel.SHUFFLE -> listOf(d(1, .5, 1, .5, 1.5, 1.5), d(1.5, 1.5, 3), d(-.5, .5, .5, 1, .5, 3), d(1, .5, 1, .5, 1, .5, 1.5), d(3, 1, .5, 1.5))
            Feel.TANGO -> listOf(d(.75, .25, .5, .5), d(.5, .5, 1), d(.25, .25, .25, .25, 1), d(1.5, .5), d(.5, .25, .25, 1))
            Feel.JAZZ -> listOf(d(-.5, .5, .5, .5, 1, 1), d(1.5, .5, .5, 1.5), d(.5, 1, .5, 1, 1), d(1, .5, 1, 1.5), d(-1, .5, 1, 1.5))
            Feel.RAG -> listOf(d(.25, .5, .25, .5, .5), d(.5, .25, .5, .25, .5), d(.25, .25, .25, .25, 1), d(.5, .5, 1))
        }
        return pools.filter { abs(it.sumOf { x -> abs(x) } - bl) < 1e-6 }.ifEmpty {
            // Ajusta al compás: repite o recorta
            pools.map { fit(it, bl) }
        }
    }

    private fun d(vararg x: Number) = x.map { it.toDouble() }.toDoubleArray()
    private fun fit(r: DoubleArray, bl: Double): DoubleArray {
        val o = ArrayList<Double>(); var t = 0.0; var i = 0
        while (t < bl - 1e-6) { val v = r[i % r.size]; val len = minOf(abs(v), bl - t); o += if (v < 0) -len else len; t += len; i++ }
        return o.toDoubleArray()
    }
    private fun rhythm(a: DoubleArray): List<Pair<Double, Double>> {
        val o = ArrayList<Pair<Double, Double>>(); var t = 0.0
        for (x in a) { if (x > 0) o += t to x; t += abs(x) }
        return o
    }

    /** Un ritmo típico del estilo (de un compás) con un número de notas lo más cercano posible a [count]. */
    fun styleRhythm(count: Int): List<Pair<Double, Double>> {
        val all = style.feel.flatMap { rhythmPool(it) }.map { rhythm(it) }.filter { it.isNotEmpty() }
        val best = all.minOf { abs(it.size - count) }
        return rnd.pick(all.filter { abs(it.size - count) == best })
    }

    private fun newMotif(feel: Feel): Motif {
        val r = rhythm(rnd.pick(rhythmPool(feel)))
        return Motif(r, Melody.contour(rnd, r.size, style.leapy, durs = r.map { it.second }))
    }

    private fun ensureMotifs(): MutableList<Motif> {
        motifs?.let { return it }
        val f = rnd.pick(style.feel)
        val m = givenMotifs?.toMutableList() ?: mutableListOf(newMotif(f), newMotif(rnd.pick(style.feel)))
        while (m.size < 2) m += newMotif(f)
        motifs = m
        return m
    }

    private fun cadence(at: Double, half: Boolean, vel: Int) {
        val h = harmAt(at)
        val key = keyAt(at)
        val pool = rhythmPool(Feel.LONG).filter { it.size <= 3 }.ifEmpty { listOf(doubleArrayOf(barLen)) }
        val r = rhythm(if (barLen <= 1.5) doubleArrayOf(barLen) else rnd.pick(pool))
        val targetPc = if (half) h.pcs.let { pcs -> rnd.pick(pcs.filter { it != h.root }.ifEmpty { pcs }) } else key.tonic
        val target = (style.melodyLow..style.melodyHigh).filter { it.mod(12) == targetPc }.minByOrNull { abs(it - lastPitch) } ?: lastPitch
        val dir = if (lastPitch >= target) 1 else -1
        r.forEachIndexed { i, (pos, dur) ->
            val stepsAway = (r.size - 1 - i) * dir
            var p = if (stepsAway == 0) target else key.step(target, stepsAway)
            val hh = harmAt(at + pos)
            if (Melody.isStrong(pos, style.pulse) && !hh.has(p)) p = Melody.nearestChordTone(p, hh, lastPitch)
            out += N(p, at + pos, dur, vel - 4 - i * 2, Hand.RIGHT)
            lastPitch = p
        }
    }

    /** Plan de motivos por compás: índice de motivo (0, 1), transposición en grados, variación; -1 = cadencia, -2 = silencio. */
    private data class Slot(val m: Int, val shift: Int = 0, val vary: Boolean = false, val frag: Boolean = false)

    private fun plan(kind: Char, nb: Int): List<Slot> {
        if (nb == 12) return listOf(Slot(0), Slot(-2), Slot(0, 0, true), Slot(-2), Slot(0), Slot(-2), Slot(0, 0, true), Slot(-2), Slot(1), Slot(1, -1, true), Slot(-1), Slot(-2))
        val eight = listOf(Slot(0), Slot(1), Slot(0, rnd.pick(listOf(1, 2, -1))), Slot(-1), Slot(0, 0, true), Slot(1, 0, true), Slot(0, rnd.pick(listOf(1, 2)), false, true), Slot(-1))
        val base = if (nb >= 8) eight + (if (nb > 8) eight.map { if (it.m >= 0) it.copy(vary = true) else it } else emptyList()) else eight.take(nb - 1) + Slot(-1)
        return when (kind) {
            'K' -> listOf(Slot(0, 0, false, true), Slot(-1), Slot(-2)).take(nb)
            'D' -> (listOf(Slot(0, 0, false, true), Slot(0, -1, false, true), Slot(0, -2, false, true), Slot(1, 0, true), Slot(1, 1, true), Slot(0, 1, false, true)) +
                List(maxOf(0, nb - 8)) { Slot(0, -1, true, true) } + listOf(Slot(-1), Slot(-2))).takeLast(nb)
            'T', 'U' -> List(nb - 1) { Slot(-3) } + Slot(-1)
            'L' -> List(nb) { if (it % 2 == 0) Slot(-4) else Slot(-1) }
            else -> base.take(nb)
        }
    }

    private fun melody(kind: Char, start: Double, nb: Int, vel: Int) {
        val isB = kind == 'B' || kind == 'C'
        val ms: MutableList<Motif> = if (isB) motifsB ?: run {
            val f = rnd.pick(style.feel)
            mutableListOf(newMotif(f), newMotif(f)).also { motifsB = it }
        } else ensureMotifs()
        val pl = plan(kind, nb)
        val reg = if (isB) 3 else if (kind == 'R') 1 else 0
        var phraseStart = startPitch(harmAt(start), (style.melodyLow + style.melodyHigh) / 2 - 2 + reg)
        var openingUsed = false
        for ((i, s) in pl.withIndex()) {
            val bs = start + i * barLen
            val key = keyAt(bs)
            when {
                s.m == -1 -> cadence(bs, half = harmAt(bs + barLen - 0.01).root != key.tonic, vel = vel)
                s.m == -2 -> {}
                s.m == -3 -> scaleRun(bs, i % 2 == 0, vel)
                s.m == -4 -> arpeggioRun(bs, vel)
                else -> {
                    // La idea del alumno, tal cual, al principio de cada A
                    val opening = givenOpening
                    if ((kind == 'A' || kind == 'R') && opening != null && !openingUsed) {
                        val len = Math.ceil((opening.maxOfOrNull { it.start + it.dur } ?: 0.0) / barLen - 1e-6).toInt().coerceAtLeast(1)
                        if (i == 0) {
                            for (n in opening) out += n.copy(start = bs + n.start, vel = vel)
                            lastPitch = opening.last().pitch
                        }
                        if (i < len) { if (i == len - 1) openingUsed = true; continue }
                    }
                    var m = ms[s.m % ms.size]
                    if (s.vary || (kind == 'R' && rnd.nextDouble() < 0.6) || (kind == 'A' && seen.contains('A') && rnd.nextDouble() < 0.4)) m = m.varied(rnd)
                    if (s.frag) m = m.fragment(maxOf(2, (m.rhythm.size + 1) / 2)).let { f -> Motif(f.rhythm + (if (f.length < barLen - 0.4) listOf(f.length to (barLen - f.length)) else emptyList()), f.steps + (if (f.length < barLen - 0.4) listOf(f.steps.last() - 1) else emptyList())) }
                    val sp = if (s.shift == 0 && (i == 0 || i == 4)) phraseStart else key.step(startPitch(harmAt(bs), lastPitch), s.shift)
                    if (i == 0) phraseStart = sp
                    var ns = Melody.realize(m, bs, sp, key, ::harmAt, style.melodyLow, style.melodyHigh + if (isB) 2 else 0, vel, beat = style.pulse)
                    ns = ns.filter { it.start < bs + barLen - 1e-6 }.map { if (it.start + it.dur > bs + barLen) it.copy(dur = bs + barLen - it.start) else it }
                    ns = fixChromatic(ns)
                    ns = ornament(ns)
                    out += ns
                    ns.lastOrNull()?.let { lastPitch = it.pitch }
                }
            }
        }
        if (style.thirds || kind == 'R') addThirds(start, start + nb * barLen, kind == 'R' || kind == 'B')
    }

    /** Escala en semicorcheas (transiciones de la sonatina). */
    private fun scaleRun(at: Double, up: Boolean, vel: Int) {
        val key = keyAt(at)
        val sub = if (style.compound) 0.5 else 0.25
        val n = Math.round(barLen / sub).toInt()
        var p = Melody.nearestChordTone(if (up) minOf(lastPitch, style.melodyHigh - 12) else maxOf(lastPitch, style.melodyLow + 12), harmAt(at), lastPitch)
        var dir = if (up) 1 else -1
        for (k in 0 until n) {
            val t = at + k * sub
            val h = harmAt(t)
            var q = p
            if (Melody.isStrong(k * sub, style.pulse) && !h.has(q)) q = Melody.nearestChordTone(q, h, p)
            out += N(q, t, sub, vel - 8 + k, Hand.RIGHT)
            p = key.step(q, dir)
            if (p > style.melodyHigh + 2 || p < style.melodyLow - 2) { dir = -dir; p = key.step(q, dir) }
            lastPitch = q
        }
    }

    /** Arpegio del acorde subiendo en corcheas y nota larga (temas de cierre). */
    private fun arpeggioRun(at: Double, vel: Int) {
        val h = harmAt(at)
        val sub = 0.5
        val n = Math.round(barLen / sub).toInt()
        var p = (style.melodyLow - 3..style.melodyLow + 8).firstOrNull { h.has(it) } ?: style.melodyLow
        for (k in 0 until n) {
            val last = k == n - 1
            out += N(p, at + k * sub, if (last) sub else sub, vel - 6 + k * 2, Hand.RIGHT)
            lastPitch = p
            var q = p + 1; while (!h.has(q)) q++
            p = if (q > style.melodyHigh) p else q
        }
    }

    /** Notas de paso que chocan con el acorde (la sensible de una dominante, el Fa# de un Re7 en Do): se alteran. */
    private fun fixChromatic(ns: List<N>): List<N> {
        if (style.scales.first() in listOf(Scale.BLUES, Scale.PENTA_MENOR, Scale.PENTA_MAYOR, Scale.JAPONESA)) return ns
        return ns.map { n ->
            val h = harmAt(n.start)
            val key = keyAt(n.start)
            if (h.has(n.pitch)) n else {
                val up = h.has(n.pitch + 1) && !key.has(n.pitch + 1); val dn = h.has(n.pitch - 1) && !key.has(n.pitch - 1)
                when { up -> n.copy(pitch = n.pitch + 1); dn -> n.copy(pitch = n.pitch - 1); else -> n }
            }
        }
    }

    private fun ornament(ns: List<N>): List<N> {
        if (style.ornaments <= 0) return ns
        val o = ArrayList<N>()
        for (n in ns) {
            val key = keyAt(n.start)
            if (n.dur >= 1.0 && rnd.nextDouble() < style.ornaments) {
                if (rnd.nextBoolean()) {
                    // Apoyatura superior breve
                    val up = key.step(n.pitch, 1)
                    o += N(up, n.start, 0.25, n.vel + 4, n.hand); o += n.copy(start = n.start + 0.25, dur = n.dur - 0.25)
                } else {
                    // Mordente
                    val lo = key.step(n.pitch, -1)
                    o += N(n.pitch, n.start, 0.125, n.vel + 2, n.hand); o += N(lo, n.start + 0.125, 0.125, n.vel - 4, n.hand)
                    o += n.copy(start = n.start + 0.25, dur = n.dur - 0.25)
                }
            } else o += n
        }
        return o
    }

    private fun addThirds(from: Double, to: Double, dense: Boolean) {
        val mel = out.filter { it.hand == Hand.RIGHT && it.start >= from - 1e-6 && it.start < to - 1e-6 }
        for (n in mel) {
            val strong = Melody.isStrong(n.start - from, style.pulse)
            if (n.dur < (if (dense) 1.0 else 1.5) || !strong) continue
            if (out.any { it.hand == Hand.RIGHT && abs(it.start - n.start) < 1e-6 && it.pitch < n.pitch }) continue
            val h = harmAt(n.start)
            val below = (n.pitch - 9..n.pitch - 3).filter { h.has(it) && it > acc.ceiling }.maxByOrNull { if ((n.pitch - it) in 3..4 || (n.pitch - it) in 8..9) 10 + it else it }
            if (below != null) out += N(below, n.start, n.dur, n.vel - 14, Hand.RIGHT)
        }
    }

    /** Final: acorde de tónica en la derecha también. */
    private fun finalChord() {
        val endSpan = spans.lastOrNull() ?: return
        val t = endSpan.start
        val h = endSpan.harm
        if (out.none { it.hand == Hand.RIGHT && it.start >= t - 1e-6 }) {
            val top = (style.melodyLow..style.melodyHigh).filter { it.mod(12) == key.tonic }.minByOrNull { abs(it - lastPitch) } ?: 72
            val c = (top - 9 until top).filter { h.has(it) && it >= style.melodyLow - 5 }.takeLast(2)
            (c + top).forEach { out += N(it, t, endSpan.dur, 64, Hand.RIGHT) }
        }
    }

    /** Notas escritas hasta ahora a partir de [from] (para la improvisación, que las va tocando por trozos). */
    fun notesFrom(from: Double): List<N> = out.filter { it.start >= from - 1e-6 }
    fun chordsFrom(from: Double): List<HSpan> = spans.filter { it.start >= from - 1e-6 }
    /** Olvida lo ya tocado (la improvisación no acumula memoria). */
    fun forget(before: Double) { out.removeAll { it.start < before - 1e-6 }; spans.removeAll { it.start + it.dur < before - barLen }; pedals.removeAll { it.endBeat < before } }
    /** Cambia de tonalidad (modulación de la improvisación); los motivos se conservan. */
    fun modulate(to: Key) { key = to; progs.clear(); motifsB = null; seen.clear() }
    /** Motivos nuevos para la parte A (la improvisación renueva el tema de vez en cuando). */
    fun newTheme() { motifs = null; motifsB = null; progs.clear(); seen.clear() }

    fun score(title: String, bpm: Double): Score {
        finalChord()
        val sorted = out.filter { it.dur > 0.01 }.sortedWith(compareBy({ it.start }, { it.pitch }))
        // Sin notas repetidas a la vez en la misma mano
        val dedup = sorted.distinctBy { Triple(it.hand, it.pitch, Math.round(it.start * 1000)) }
        val tempos = listOf(TempoChange(0.0, bpm)) + tempoMarks.map { TempoChange(it.first, bpm * it.second) }
        val chords = ArrayList<ChordSymbol>()
        var lastName = ""
        for (s in spans) if (s.harm.name != lastName) { chords += ChordSymbol(s.start, s.harm.name); lastName = s.harm.name }
        return KeyPlan.fixOwn(Score(title, dedup.map { it.toScore() }, tempos, style.num, style.den, 0.0, pedals.toList(), key.fifths, key.minor, chords = chords))
    }
}
