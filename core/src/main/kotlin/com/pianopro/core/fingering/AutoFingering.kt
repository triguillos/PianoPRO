package com.pianopro.core.fingering

import com.pianopro.core.model.Hand
import com.pianopro.core.model.Score
import com.pianopro.core.model.ScoreNote
import kotlin.math.abs

/**
 * Digitación automática (dedos 1 = pulgar … 5 = meñique) para cada mano.
 *
 * Método: modelo de coste de Parncutt et al. (1997), con las correcciones de Jacobs (2001), y búsqueda del
 * camino de menor coste total con programación dinámica (Viterbi). Cada "evento" es una nota o un acorde de
 * una mano; sus estados posibles son las formas de repartir dedos crecientes de grave a agudo (en la mano
 * izquierda se usa la imagen en espejo, así que las mismas reglas valen para las dos manos).
 *
 * Costes que se suman:
 * - Apertura entre dos dedos fuera de su zona relajada/cómoda/practicable (tabla [SPANS]).
 * - Dedos débiles (4 y 5), 3 seguido de 4, 4 en negra junto a 3 en blanca.
 * - Pulgar en tecla negra (sobre todo entre blancas) y meñique en negra entre blancas.
 * - Paso del pulgar / cruce por encima del pulgar.
 * - Mismo dedo en notas distintas seguidas, o un dedo que sigue sujetando una nota.
 * Tras un silencio o una nota larga la mano puede recolocarse, así que las aperturas cuentan menos.
 *
 * A las reglas se suma lo aprendido de digitaciones escritas por pianistas: cuentas ([LearnedFingering]) y una red pequeña
 * que lee la frase entera ([FingerNet]). También cuenta lo que se desplaza la mano sobre un teclado de medidas reales ([HandSim]) y, a
 * quien no tiene una mano media, lo que cada postura le cuesta de más o de menos a la suya ([JointedHand]). En las tiradas largas de
 * escala o arpegio y en las posiciones de cinco dedos mandan los dedos de los libros.
 *
 * Las notas que ya traen dedo ([ScoreNote.finger], de un MusicXML) se respetan y el resto se ajusta a ellas.
 */
object AutoFingering {

    /** Zona por pareja de dedos (i<j), en semitonos de i a j: MinPrac, MinComf, MinRel, MaxRel, MaxComf, MaxPrac. */
    private val SPANS: Map<Int, IntArray> = mapOf(
        12 to intArrayOf(-5, -3, 1, 5, 8, 10),
        13 to intArrayOf(-4, -2, 3, 7, 10, 12),
        14 to intArrayOf(-3, -1, 5, 9, 12, 14),
        15 to intArrayOf(-1, 1, 7, 10, 13, 15),
        23 to intArrayOf(1, 1, 1, 2, 3, 5),
        24 to intArrayOf(1, 1, 3, 4, 5, 7),
        25 to intArrayOf(2, 2, 5, 6, 8, 10),
        34 to intArrayOf(1, 1, 1, 2, 2, 4),
        35 to intArrayOf(1, 1, 3, 4, 5, 7),
        45 to intArrayOf(1, 1, 1, 2, 3, 5),
    )

    private const val FIXED_MISMATCH = 1000.0

    /**
     * Compás de la partitura: anacrusa (en negras, 0 si no hay) y longitud del compás. Si la obra cambia de compás,
     * [score] es la partitura, que sabe dónde empieza cada uno.
     */
    class Meter(val pickup: Double, val length: Double, private val score: Score? = null) {
        fun bar(beat: Double): Int = if (score != null) score.measureOf(beat) else if (pickup > 0 && beat < pickup - 1e-6) 0 else Math.floor((beat - pickup) / length + 1e-6).toInt() + 1
        fun start(bar: Int): Double = if (score != null) score.measureStart(bar) else if (bar == 0) 0.0 else pickup + (bar - 1) * length
    }
    private const val BUSY_FINGER = 60.0
    private val NO_TRIPLES = DoubleArray(0)

    private fun isBlack(pitch: Int) = ((pitch % 12) + 12) % 12 in intArrayOf(1, 3, 6, 8, 10)

    /** Una nota dentro de un evento, ya en coordenadas de "mano derecha" (y crece hacia el meñique). */
    private fun prm(n: String, d: Double) = System.getenv("P_$n")?.toDouble() ?: d
    private val CROSS = prm("CROSS", 8.0)
    private val TB = prm("TB", 4.35)
    private val FB = prm("FB", 1.72)
    private val SAME = prm("SAME", 1.45)
    private val SHIFT = prm("SHIFT", 3.8)
    private val SAMEREL = prm("SAMEREL", 0.5)
    private val KEEP = prm("KEEP", 4.0)
    private val RELIOI = prm("RELIOI", 1.45)
    private val W4 = prm("W4", 1.14)
    private val W5 = prm("W5", 0.25)
    private val MIS = prm("MIS", 0.911)
    private val REV = prm("REV", 5.08)
    private val BACK = prm("BACK", 0.0)
    private val FAST = prm("FAST", 3.0)
    private val T1B = prm("T1B", 1.8)
    private val R2 = prm("R2", 3.81)
    private val R3 = prm("R3", 15.2)
    private val R4 = prm("R4", 1.57)
    private val R34 = prm("R34", 0.31)
    private val PERIODIC_BONUS = prm("PER", 3.0)
    private val LEAPQ = prm("LEAPQ", 0.3)
    private val INV = prm("INV", 3.0)
    private val MIS_C = prm("MISC", 1.18)
    private val W4C = prm("W4C", 1.0)
    private val T1BC = prm("T1BC", 0.3)
    /** Peso de lo aprendido de digitaciones humanas ([LearnedFingering]) en el paso entre dos notas sueltas. */
    private val LW = prm("LW", 0.543)
    /** Peso de lo aprendido sobre el sitio de cada nota suelta en su entorno. */
    private val LP = prm("LP", 0.787)
    /** Peso de lo aprendido de tres notas seguidas y de los acordes. */
    private val LT = prm("LT", 0.345)
    private val TK = prm("TK", 2.1)
    private val LC = prm("LC", 0.164)
    /** Peso de la opinión de la red ([FingerNet]) en las notas sueltas, en las de un acorde de dos y en las de uno mayor. */
    private val LN = prm("LN", 2.07)
    private val LNC = prm("LNC", 2.07)
    private val LND = prm("LND", 2.0)
    /**
     * Pesos de la mano simulada ([HandSim]): desplazarse a lo ancho entre dos notas (HM) y entre la primera y la tercera de tres (HT),
     * entrar y salir de las negras (HY), ir y volver (HZ) y el 4 o el 5 solos en una nota larga (HW). HC: tope, en teclas.
     */
    private val HM = prm("HM", 0.635)
    private val HT = prm("HT", 0.7)
    private val HY = prm("HY", 0.3)
    private val HZ = prm("HZ", 0.0)
    private val HW = prm("HW", 0.0)
    private val HC = prm("HC", 4.0)
    /**
     * Peso de la mano articulada ([JointedHand]) para adaptar los dedos a quien no tiene una mano media: lo que cada postura y cada
     * paso le cuestan a su mano de más (o de menos) que a la media. Con la mano media no cambia nada. En una mano grande pesa menos (JAG): puede
     * abrirse más, pero no hace falta que lo busque. JC: tope.
     */
    private val JA = prm("JA", 3.0)
    private val JAG = prm("JAG", 1.0)
    private val JC = prm("JC", 12.0)
    private val FOURTH_45 = prm("F45", 8.0)
    /** Peso de la opinión de la red sobre cada paso: entre notas o acordes seguidos y entre las notas de un acorde. */
    private val LS = prm("LS", 2.0)
    private val LSC = prm("LSC", 2.0)
    private class N(val note: ScoreNote, val y: Int, val black: Boolean, val x: Double)

    /** Posición de la tecla contando teclas blancas (las negras quedan a medio camino). */
    private fun keyX(pitch: Int): Double {
        val pc = ((pitch % 12) + 12) % 12
        val oct = Math.floorDiv(pitch, 12)
        val white = doubleArrayOf(0.0, 0.5, 1.0, 1.5, 2.0, 3.0, 3.5, 4.0, 4.5, 5.0, 5.5, 6.0)
        return oct * 7 + white[pc]
    }

    /** Mano que toca: cuál es y las aperturas de sus dedos (por pareja: dedo menor * 10 + dedo mayor). */
    private class HandCtx(val hand: Hand, val spans: Array<IntArray>, val shape: HandSim.Shape, val own: JointedHand? = null, val average: JointedHand? = null) {
        private val adapt = if (shape.scale > 1) JAG else JA
        // La música se repite mucho: cada acorde y cada paso se calculan una vez
        private val grips = HashMap<List<Int>, Pair<List<JointedHand.Grip>, List<JointedHand.Grip>>>()
        private val steps = HashMap<List<Any>, Array<DoubleArray>>()

        /** Los mismos intervalos sobre la misma tecla de la octava son la misma postura. */
        fun shapeOf(notes: List<N>): List<Int> = notes.map { it.note.pitch - notes[0].note.pitch } + Math.floorMod(notes[0].note.pitch, 12)
        private fun middle(notes: List<N>) = (if (hand == Hand.RIGHT) 1 else -1) * (HandSim.keyX(notes.first().note.pitch) + HandSim.keyX(notes.last().note.pitch)) / 2
        private fun gripsOf(notes: List<N>, states: List<IntArray>) = grips.getOrPut(shapeOf(notes)) {
            val sign = if (hand == Hand.RIGHT) 1 else -1; val m = middle(notes)
            val xs = DoubleArray(notes.size) { sign * HandSim.keyX(notes[it].note.pitch) - m }; val black = BooleanArray(notes.size) { notes[it].black }
            states.map { own!!.grip(xs, black, it) } to states.map { average!!.grip(xs, black, it) }
        }
        /** Lo que a esta mano le cuesta de más cada postura. */
        fun posture(e: Event): DoubleArray {
            val (mine, average) = gripsOf(e.notes, e.states); val low = mine.minOf { it.cost }; val lowAverage = average.minOf { it.cost }
            return DoubleArray(mine.size) { adapt * (minOf(JC, (mine[it].cost - low).toDouble()) - minOf(JC, (average[it].cost - lowAverage).toDouble())) }
        }
        /** Y cada paso de [a] a [b]. */
        fun step(a: Event, b: Event): Array<DoubleArray> {
            val ms = Math.round((b.seconds - a.seconds) * 100).toInt().coerceIn(5, 150); val dx = middle(b.notes) - middle(a.notes)
            return steps.getOrPut(listOf(shapeOf(a.notes), shapeOf(b.notes), Math.round(dx * 10), ms)) {
                val (ma, aa) = gripsOf(a.notes, a.states); val (mb, ab) = gripsOf(b.notes, b.states)
                val mine = own!!.moves(ma, mb, dx, ms / 100.0); val other = average!!.moves(aa, ab, dx, ms / 100.0)
                Array(ma.size) { i -> DoubleArray(mb.size) { j -> adapt * (minOf(JC, mine[i][j].toDouble()) - minOf(JC, other[i][j].toDouble())) } }
            }
        }
    }

    /**
     * Aperturas para el tamaño de una mano: cada pareja de dedos se abre (o se cierra) en proporción a lo separados que
     * están. Con la mano media ([HandSize] por defecto) sale la tabla [SPANS] tal cual.
     */
    private fun spansFor(size: HandSize): Array<IntArray> {
        val out = Array(46) { IntArray(0) }
        for ((pair, t) in SPANS) {
            val part = (pair % 10 - pair / 10) / 4.0
            val comf = Math.round((size.comfort15 - 12) * part).toInt()
            val r = t.copyOf()
            r[3] += comf; r[4] += comf
            r[5] += Math.round((size.max15 - 15) * part).toInt()
            if (pair == 12) size.comfort12?.let { r[4] = it; r[3] = it - 2 }
            // En una mano muy pequeña los límites no se cruzan: relajado <= cómodo <= practicable
            for (k in 3..5) r[k] = maxOf(r[k], r[k - 1])
            out[pair] = r
        }
        return out
    }

    private class Event(val onset: Double, val notes: List<N>, val ctx: HandCtx, val seconds: Double = 0.0) {
        val end: Double = notes.maxOf { it.note.startBeat + it.note.durationBeats }
        lateinit var states: List<IntArray>
        lateinit var stateCost: DoubleArray
        /** Coste añadido para forzar la misma digitación en pasajes que se repiten (null = sin forzar). */
        var forced: Int = -1
        /** Nota de un pasaje de libro (escala, arpegio, cinco dedos): ahí no cuenta lo aprendido sobre su sitio. */
        var book = false
        /** Centro de la mano simulada con cada estado, en teclas blancas: a lo ancho y hacia la tapa. */
        val handX: DoubleArray by lazy { DoubleArray(states.size) { center(it).first / HandSim.WHITE } }
        val handY: DoubleArray by lazy { DoubleArray(states.size) { center(it).second / HandSim.WHITE } }
        private fun center(si: Int): Pair<Double, Double> {
            val sign = if (ctx.hand == Hand.RIGHT) 1 else -1
            return HandSim.place(ctx.shape, DoubleArray(notes.size) { sign * HandSim.keyX(notes[it].note.pitch) }, DoubleArray(notes.size) { HandSim.keyY(notes[it].note.pitch) }, states[si])
        }
        /** Lo que opina la red del dedo de la primera nota según el de lo anterior ([FingerNet.Opinion.after]). */
        var step: FloatArray? = null
        /** Costes ya calculados, para no repetirlos en cada prueba (los usa [solve]). */
        var trans: Array<DoubleArray>? = null
        var triples: DoubleArray? = null
        /** Último cálculo de la mano entera (solo en el primer evento). */
        var memo: Memo? = null
    }

    /** Dedo para cada nota de la partitura (las que no se pueden digitar se quedan fuera). */
    fun compute(score: Score, right: HandSize = HandSize(), left: HandSize = HandSize()): Map<ScoreNote, Int> {
        val out = HashMap<ScoreNote, Int>()
        val meter = Meter(score.pickupBeats, score.measureLengthBeats, score.takeIf { it.meters.isNotEmpty() })
        fun one(hand: Hand): Map<ScoreNote, Int> {
            val notes = score.notes.filter { it.hand == hand }
            return if (notes.isEmpty()) emptyMap() else computeHand(notes, hand, meter, score.keyFifths, score.minor, if (hand == Hand.RIGHT) right else left, secondsOf(score))
        }
        val (r, l) = FingerNet.both({ one(Hand.RIGHT) }, { one(Hand.LEFT) }, score.notes.size > 400)
        out.putAll(r); out.putAll(l)
        return out
    }

    /** Segundo en el que cae cada pulso (en negras) con los tempos de la partitura. */
    internal fun secondsOf(score: Score): (Double) -> Double {
        val ts = score.tempos.filter { it.bpm > 0 }.sortedBy { it.beat }.ifEmpty { return { it * 0.6 } }
        val at = DoubleArray(ts.size)
        for (i in 1 until ts.size) at[i] = at[i - 1] + (ts[i].beat - ts[i - 1].beat) * 60 / ts[i - 1].bpm
        return { beat -> val i = maxOf(0, ts.indexOfLast { it.beat <= beat + 1e-9 }); at[i] + (beat - ts[i].beat) * 60 / ts[i].bpm }
    }

    /** La partitura con [ScoreNote.finger] relleno en todas las notas. */
    fun apply(score: Score, hands: HandProfile = HandProfile()): Score {
        val f = compute(score, hands.right, hands.left)
        return score.copy(notes = score.notes.map { n -> if (n.finger != null) n else f[n]?.let { n.copy(finger = it) } ?: n })
    }

    /**
     * Digitación de una mano. Si se da el [meter] (anacrusa y longitud del compás), los compases que se repiten
     * igual (mismas notas y mismo ritmo) llevan la misma digitación: la que mejor encaja en todos ellos.
     */
    fun computeHand(notes: List<ScoreNote>, hand: Hand, meter: Meter? = null, keyFifths: Int? = null, keyMinor: Boolean = false,
                    size: HandSize = HandSize(), seconds: (Double) -> Double = { it * 0.6 }): Map<ScoreNote, Int> {
        val events = prepare(events(notes, hand, size, seconds), hand, keyFifths, keyMinor)
        if (events.isEmpty()) return emptyMap()
        if (LN > 0.0 && FingerNet.available) {
            val line = line(events)
            // Lo que se repite igual se lee y cuenta una sola vez: así no cambia de dedo a mitad
            val groups = repeats(events); val firsts = groups.map { it.first }
            val opinions = FingerNet.read(line, firsts)!!
            for ((q, g) in groups.withIndex()) {
                val first = events[g.first]
                if (g.any { events[it].book }) continue
                val weight = when (first.notes.size) { 1 -> LN; 2 -> LNC; else -> LND }
                for (k in first.notes.indices) for (si in first.states.indices) first.stateCost[si] += weight * opinions[q][k].alone[first.states[si][k] - 1]
                // Y lo que opina de cada paso: dentro del acorde ya se sabe; desde lo anterior se suma en [transitionCost]
                for (k in 1 until first.notes.size) for (si in first.states.indices) { val s = first.states[si]; first.stateCost[si] += LSC * opinions[q][k].after[(s[k - 1] - 1) * 5 + s[k] - 1] }
                if (g.first > 0) first.step = opinions[q][0].after
            }
        }

        val solved = solve(events)
        lastCost = solved.second
        var path = solved.first
        path = samePatternEachOctave(events, path, solved.second)
        if (meter != null && meter.length > 0) path = sameMusicSameFingers(events, path, meter)
        val result = HashMap<ScoreNote, Int>()
        for (i in events.indices) {
            val e = events[i]
            e.notes.forEachIndexed { k, n -> result[n.note] = e.states[path[i]][k] }
        }
        // Notas repetidas dentro de un mismo acorde (misma altura) reciben el mismo dedo
        for (n in notes) if (n !in result) {
            val twin = notes.firstOrNull { it !== n && it.pitch == n.pitch && abs(it.startBeat - n.startBeat) <= 0.06 && it in result }
            if (twin != null) result[n] = result[twin]!!
        }
        // Acordes de más de cinco notas en una mano: las de en medio toman el dedo de la nota digitada más cercana
        for (n in notes) if (n !in result) {
            val near = notes.filter { it in result && abs(it.startBeat - n.startBeat) <= 0.06 }.minByOrNull { abs(it.pitch - n.pitch) }
            if (near != null) result[n] = result[near]!!
        }
        return result
    }

    /** Pone a cada evento sus estados y lo que cuesta cada uno sin contar los de al lado (todo menos la red). */
    private fun prepare(events: List<Event>, hand: Hand, keyFifths: Int?, keyMinor: Boolean): List<Event> {
        for (e in events) {
            e.states = combos(e.notes.size)
            e.stateCost = DoubleArray(e.states.size) { si -> chordCost(e, e.states[si]) }
            if (LC > 0.0 && e.notes.size > 1) LearnedFingering.chordCosts(hand, e.notes.map { it.y }, e.notes.map { it.black })?.let { t ->
                for (si in e.states.indices) e.stateCost[si] += LC * t[si]
            }
        }
        if (events.isNotEmpty() && events[0].ctx.own != null) for (e in events) {
            val more = e.ctx.posture(e)
            for (si in e.states.indices) e.stateCost[si] += more[si]
        }
        if (HW > 0.0) for (e in events) if (e.notes.size == 1 && e.notes[0].note.durationBeats >= 2.0) for (si in e.states.indices) if (e.states[si][0] >= 4) e.stateCost[si] += HW
        classicalRuns(events, hand, keyFifths, keyMinor)
        // (en los pasajes de escala, arpegio o cinco dedos mandan los dedos de libro)
        if (LP > 0.0) {
            val reaches = LearnedFingering.reaches(events.size, { events[it].onset }, { events[it].notes.first().y }, { events[it].notes.last().y })
            for ((i, e) in events.withIndex()) {
                val (below, above) = reaches[i]?.takeIf { !e.book } ?: continue
                for (si in e.states.indices) e.stateCost[si] += LP * LearnedFingering.placeCost(hand, below, above, e.notes[0].black, e.states[si][0])
            }
        }
        return events
    }

    /** Agrupa las notas de una mano en eventos: notas sueltas y acordes. */
    private fun events(notes: List<ScoreNote>, hand: Hand, size: HandSize, seconds: (Double) -> Double): List<Event> {
        val sign = if (hand == Hand.RIGHT) 1 else -1
        val shape = HandSim.Shape(size); val other = abs(shape.scale - 1) > 0.02
        val ctx = HandCtx(hand, spansFor(size), shape, if (other) JointedHand.of(size) else null, if (other) JointedHand.of(HandSize()) else null)
        val sorted = notes.sortedWith(compareBy({ it.startBeat }, { it.pitch }))
        val events = mutableListOf<Event>()
        var cur = mutableListOf<ScoreNote>()
        fun flush() {
            if (cur.isEmpty()) return
            val ns = cur.distinctBy { it.pitch }.map { N(it, sign * it.pitch, isBlack(it.pitch), sign * keyX(it.pitch)) }.sortedBy { it.y }
            // Más de 5 notas en una mano: se digitan las 5 de los extremos
            val kept = if (ns.size <= 5) ns else ns.take(2) + ns.takeLast(3)
            events += Event(cur.first().startBeat, kept, ctx, seconds(cur.first().startBeat))
            cur = mutableListOf()
        }
        for (n in sorted) {
            // Un acorde: notas que empiezan casi a la vez y suenan juntas. En una escala o un glissando muy rápido
            // las notas también empiezan muy juntas, pero cada una acaba antes de la siguiente: no son acorde.
            if (cur.isNotEmpty()) {
                val dt = n.startBeat - cur.first().startBeat
                val overlaps = cur.all { it.startBeat + it.durationBeats > n.startBeat + 0.02 }
                if (dt > 0.06 || (dt > 0.02 && !overlaps)) flush()
            }
            cur += n
        }
        flush()
        return events
    }

    /** La mano tal como la ve la red. */
    private fun line(events: List<Event>) = FingerNet.Line(events[0].ctx.hand == Hand.RIGHT,
        events.map { e -> IntArray(e.notes.size) { if (e.ctx.hand == Hand.RIGHT) e.notes[it].y else 124 + e.notes[it].y } },
        DoubleArray(events.size) { events[it].onset }, DoubleArray(events.size) { events[it].end }, DoubleArray(events.size) { events[it].seconds },
        events.map { e -> DoubleArray(e.notes.size) { e.notes[it].note.durationBeats } })

    /** Tramos en los que la misma nota o el mismo acorde se repite seguido. */
    private fun repeats(events: List<Event>): List<IntRange> {
        val out = mutableListOf<IntRange>()
        for (i in events.indices) {
            val g = out.lastOrNull(); val e = events[i]
            val same = g != null && events[g.first].notes.size == e.notes.size && e.notes.indices.all { events[g.first].notes[it].y == e.notes[it].y } && e.onset - events[i - 1].onset < 2.0
            if (same) out[out.lastIndex] = g!!.first..i else out += i..i
        }
        return out
    }

    /**
     * Lo que ve la red de cada nota de una mano (para entrenarla). De lo que se repite igual, solo la primera vez: en las
     * partituras se suele escribir el dedo de una nota repetida justo cuando cambia, y eso enseñaría a cambiarlo siempre.
     */
    internal fun netFeatures(notes: List<ScoreNote>, hand: Hand, seconds: (Double) -> Double): List<Pair<ScoreNote, FloatArray>> {
        val events = events(notes, hand, HandSize(), seconds)
        if (events.isEmpty()) return emptyList()
        val line = line(events)
        val firsts = repeats(events).map { it.first }.toSet()
        return events.flatMapIndexed { i, e -> if (i !in firsts) emptyList() else e.notes.mapIndexed { k, n -> n.note to FingerNet.features(line, i, k) } }
    }

    /** Peso de la digitación de libro en los pasajes de escala, arpegio o cromática (por nota que se aparte). */
    private val PREF = prm("PREF", 2.07)
    /** Lo mismo en las tiradas largas (de [LONG_SCALE] o [LONG_ARPEGGIO] notas o más hacia el mismo lado). */
    private val PREF_LONG = prm("PREFL", 6.0)
    private val LONG_SCALE = prm("LONG", 10.0).toInt()
    private val LONG_ARPEGGIO = prm("LONGA", 7.0).toInt()
    /** Lo mismo en una posición fija de cinco dedos. */
    private val FIVE = prm("FIVE", 8.0)
    /** Lo mínimo que cuenta lo aprendido en un cruce por grados o en notas lentas. */
    private val CROSS_FLOOR = prm("XF", 2.76)
    /** Mano encogida: tres dedos o más de diferencia en un tono o semitono. */
    private val CRAMP = prm("CRAMP", 5.08)
    /** Volver enseguida a la misma tecla con otro dedo (La-Sol-La con 2-1-3). */
    private val RETURN = prm("RET", 4.0)
    /** Cambiar de dedo en una nota suelta repetida. */
    private val REPEATED = prm("REP", 23.2)
    private val SAME_STEP = prm("SAMESTEP", 6.0)
    /** Lo más que se acepta empeorar el coste total por tocar igual los compases que se repiten. */
    private val SAME_MUSIC_MAX = prm("SAMEMUSIC", 6.0)

    /**
     * Pasajes de escala, de arpegio o cromáticos dentro de una obra: se les da preferencia a los dedos de los libros
     * de escalas (los de [com.pianopro.core.technique.ClassicalFingering]) en la tonalidad del pasaje. Es una
     * preferencia, no una obligación: al principio y al final del pasaje el contexto puede pedir otra cosa.
     */
    private fun classicalRuns(events: List<Event>, hand: Hand, keyFifths: Int?, keyMinor: Boolean) {
        val right = hand == Hand.RIGHT
        val cf = com.pianopro.core.technique.ClassicalFingering
        fun single(i: Int) = events[i].notes.size == 1
        fun pitch(i: Int) = events[i].notes[0].note.pitch
        fun linked(a: Int, b: Int, steps: IntRange): Boolean {
            val ea = events[a]; val eb = events[b]
            return single(b) && abs(pitch(b) - pitch(a)) in steps && eb.onset - ea.onset <= 1.01 && eb.onset - ea.end <= 0.1
        }
        /**
         * Preferencia por los dedos de libro en los tramos que van en un mismo sentido y tienen más de cinco notas
         * (los que obligan a pasar el pulgar). Un dibujo que sube y baja dentro de una posición de cinco dedos no
         * se toca como escala: ahí decide el cálculo. Las notas de los extremos cuentan a medias, y el final de un
         * tramo que sigue hacia el mismo lado (con un salto o una nota larga) queda libre.
         */
        fun prefer(r: IntRange, minLen: Int = 6, longRun: Int = LONG_SCALE, fingersOf: (List<ScoreNote>) -> Map<ScoreNote, Int>) {
            var a = r.first
            while (a < r.last) {
                val dir = Integer.signum(pitch(a + 1) - pitch(a))
                var b = a + 1
                while (b + 1 <= r.last && Integer.signum(pitch(b + 1) - pitch(b)) == dir) b++
                // (en negras hace falta un tramo más largo para que sea una escala y no una melodía por grados)
                val slow = (a + 1..b).any { events[it].onset - events[it - 1].onset > 0.51 }
                if (b - a + 1 >= if (slow) maxOf(minLen, 7) else minLen) {
                    val fs = fingersOf((a..b).map { events[it].notes[0].note })
                    // ¿el tramo sigue más allá de b hacia el mismo lado?
                    val nb = b + 1
                    val goesOn = nb < events.size && events[nb].onset - events[b].onset <= 2.01 &&
                        Integer.signum(events[nb].notes.last().note.pitch - pitch(b)) == dir && (b == r.last)
                    // Una tirada larga es una escala o un arpegio de verdad: manda el libro. En una corta, que muchas veces
                    // es melodía, el libro solo aconseja y pesa más lo que hacen los pianistas
                    val long = b - a + 1 >= longRun
                    val pref = if (long) PREF_LONG else PREF
                    for (k in a..b) {
                        if (long) events[k].book = true
                        val f = fs[events[k].notes[0].note]?.takeIf { it in 1..5 } ?: continue
                        val w = when {
                            k == b && goesOn -> 0.0
                            k == a || k == b -> pref * 0.5
                            else -> pref
                        }
                        if (w == 0.0) continue
                        val e = events[k]
                        for (si in e.states.indices) if (e.states[si][0] != f) e.stateCost[si] += w
                    }
                }
                a = b
            }
        }
        /** De [j] a la siguiente hay tono y medio entre dos semitonos: la menor armónica (Fa-Sol♯ en La menor). */
        fun harmonicStep(j: Int): Boolean {
            if (j < 1 || j + 2 >= events.size || !linked(j, j + 1, 3..3) || !linked(j - 1, j, 1..1) || !linked(j + 1, j + 2, 1..1)) return false
            val dir = Integer.signum(pitch(j + 1) - pitch(j))
            return pitch(j) - pitch(j - 1) == dir && pitch(j + 2) - pitch(j + 1) == dir
        }
        // Escalas (pasos de tono o semitono) y cromáticas: la tonalidad se busca con todo el pasaje
        var i = 0
        while (i < events.size) {
            if (!single(i)) { i++; continue }
            var j = i
            while (j + 1 < events.size && (linked(j, j + 1, 1..2) || harmonicStep(j))) j++
            val r = i..j
            val ps = r.map { pitch(it) }
            if (r.count() >= 6) {
                if (r.drop(1).all { abs(pitch(it) - pitch(it - 1)) == 1 }) prefer(r) { cf.chromaticRun(it, right) }
                else cf.scaleKey(ps, keyFifths, keyMinor)?.let { (t, minor, mel) -> prefer(r) { cf.scaleRun(it, t, minor, mel, right) } }
            }
            i = j + 1
        }
        // Posición fija de cinco dedos: un pasaje de al menos ocho notas por grados (o repetidas) que usa justo cinco teclas, a un dedo
        // cada una (aunque el pulgar o el meñique caigan en negra)
        i = 0
        while (i < events.size) {
            if (!single(i)) { i++; continue }
            var j = i
            while (j + 1 < events.size && linked(j, j + 1, 0..3)) j++
            val keys = (i..j).map { events[it].notes[0].y }.toSortedSet().toList()
            if (j - i + 1 >= 8 && keys.size == 5 && keys.last() - keys.first() in 6..8) for (k in i..j) {
                val e = events[k]; val f = keys.indexOf(e.notes[0].y) + 1
                e.book = true
                for (si in e.states.indices) if (e.states[si][0] != f) e.stateCost[si] += FIVE
            }
            i = j + 1
        }
        // Arpegios en estado fundamental (terceras y cuartas, más de una octava, las tres notas de un acorde)
        i = 0
        while (i < events.size) {
            if (!single(i)) { i++; continue }
            var j = i
            while (j + 1 < events.size && linked(j, j + 1, 3..5)) j++
            val r = i..j
            val ps = r.map { pitch(it) }
            if (r.count() >= 5 && ps.max() - ps.min() >= 12) {
                cf.triad(ps.map { Math.floorMod(it, 12) }.toSet())?.let { (root, minor) ->
                    prefer(r, 5, LONG_ARPEGGIO) { seg -> if (Math.floorMod(seg.minOf { it.pitch }, 12) == root) cf.arpeggioRun(seg, root, minor, right) else emptyMap() }
                }
            }
            i = j + 1
        }
    }

    /** Coste total de la última mano calculada (para pruebas). */
    internal var lastCost = 0.0

    /** Último cálculo de [solve] para una mano: al probar otra digitación solo se rehace el trozo que cambia. */
    private class Memo(val forced: IntArray, val costs: Array<DoubleArray>, val offsets: DoubleArray, val backs: Array<IntArray>)

    /** Coste de pasar de cada estado de [a] a cada estado de [b] (evento siguiente). No depende de lo que se fuerce. */
    private fun transitions(a: Event, b: Event): Array<DoubleArray> {
        b.trans?.let { return it }
        val adapted = if (a.ctx.own != null) a.ctx.step(a, b) else null
        return Array(a.states.size) { sa ->
            DoubleArray(b.states.size) { sb -> transitionCost(a, a.states[sa], b, b.states[sb]) + moveCost(a, sa, b, sb) + (if (adapted != null) adapted[sa][sb] else 0.0) }
        }.also { b.trans = it }
    }

    /**
     * Viterbi de segundo orden: el estado es la pareja (dedos del evento anterior, dedos del actual), así que además
     * de cada paso entre dos notas se puede valorar cada grupo de tres (cambios de posición de ida y vuelta, pulgar
     * que pasa y vuelve a pasar enseguida…). Devuelve el estado de cada evento con menor coste total, y ese coste.
     *
     * Se llama muchas veces con la misma mano cambiando solo los dedos forzados de unos compases. Por eso guarda el
     * cálculo anterior ([Memo]): lo de antes del cambio vale tal cual y, poco después del cambio, todos los costes
     * vuelven a ser los de antes más una cantidad fija ([Memo.offsets]), así que el resto tampoco se repite.
     */
    private fun solve(events: List<Event>): Pair<IntArray, Double> {
        fun own(e: Event, si: Int) = e.stateCost[si] + if (e.forced >= 0 && e.forced != si) FIXED_MISMATCH else 0.0
        val n = events.size
        if (n == 1) {
            val e = events[0]
            val s = e.states.indices.minBy { own(e, it) }
            return intArrayOf(s) to own(e, s)
        }
        val old = events[0].memo
        val forced = IntArray(n) { events[it].forced }
        fun changed(i: Int) = old == null || old.forced[i] != forced[i]
        // costs[i][pa * S_i + sb] + offsets[i]: mejor coste terminando con el evento i-1 en pa y el i en sb
        val costs = arrayOfNulls<DoubleArray>(n)
        val backs = arrayOfNulls<IntArray>(n)
        val offsets = DoubleArray(n)
        costs[0] = DoubleArray(0); backs[0] = IntArray(0)
        // Mientras es true, los costes son los del cálculo anterior más [delta]
        var same = !changed(0) && !changed(1)
        var delta = 0.0
        if (same) { costs[1] = old!!.costs[1]; backs[1] = old.backs[1]; offsets[1] = old.offsets[1] }
        else {
            val a = events[0]; val b = events[1]; val sbN = b.states.size
            val trans = transitions(a, b)
            costs[1] = DoubleArray(a.states.size * sbN) { k ->
                val sa = k / sbN; val sb = k % sbN
                own(a, sa) + trans[sa][sb] + own(b, sb)
            }
            backs[1] = IntArray(a.states.size * sbN) { -1 }
        }
        for (i in 2 until n) {
            if (same && !changed(i)) {
                costs[i] = old!!.costs[i]; backs[i] = old.backs[i]; offsets[i] = old.offsets[i] + delta
                continue
            }
            val a = events[i - 2]; val b = events[i - 1]; val c = events[i]
            val saN = a.states.size; val sbN = b.states.size; val scN = c.states.size
            val prev = costs[i - 1]!!; val off = offsets[i - 1]
            val cur = DoubleArray(sbN * scN)
            val bk = IntArray(sbN * scN)
            val trans = transitions(b, c)
            // Los costes de tres en tres solo se guardan en los trozos que se vuelven a calcular (ocupan bastante)
            val triples = c.triples ?: if (!tripleContext(a, b, c)) NO_TRIPLES else DoubleArray(saN * sbN * scN) { k ->
                val sab = k / scN
                tripleCost(a, a.states[sab / sbN], b, b.states[sab % sbN], c, c.states[k % scN]) + moveCost3(a, sab / sbN, b, sab % sbN, c, k % scN)
            }
            if (old != null) c.triples = triples
            val context = triples !== NO_TRIPLES
            for (sb in 0 until sbN) for (sc in 0 until scN) {
                var best = Double.MAX_VALUE; var arg = 0
                for (sa in 0 until saN) {
                    val v = prev[sa * sbN + sb] + if (context) triples[(sa * sbN + sb) * scN + sc] else 0.0
                    if (v < best) { best = v; arg = sa }
                }
                cur[sb * scN + sc] = best + off + (trans[sb][sc] + own(c, sc)); bk[sb * scN + sc] = arg
            }
            costs[i] = cur; backs[i] = bk
            same = false
            if (old != null) {
                val before = old.costs[i]; val o = old.offsets[i]
                val d = cur[0] - (before[0] + o)
                if (cur.indices.all { abs(cur[it] - (before[it] + o) - d) < 1e-9 }) { same = true; delta = d }
            }
        }
        @Suppress("UNCHECKED_CAST")
        events[0].memo = Memo(forced, costs as Array<DoubleArray>, offsets, backs as Array<IntArray>)
        val path = IntArray(n)
        val last = costs[n - 1]
        val lastN = events[n - 1].states.size
        var k = last.indices.minBy { last[it] }
        val total = last[k] + offsets[n - 1]
        path[n - 1] = k % lastN; path[n - 2] = k / lastN
        for (i in n - 1 downTo 2) {
            val sa = backs[i][k]
            path[i - 2] = sa
            k = sa * events[i - 1].states.size + path[i - 1]
        }
        return path to total
    }

    /**
     * Esfuerzo de llevar la mano de [a] a [b]: la mano se queda a medio camino entre desplazarse y estirar los dedos, y cuesta más
     * cuanto menos tiempo hay. Un salto largo cuesta como uno de [HC] teclas: la mano se levanta y cae en su sitio.
     */
    private fun effort(d: Double, dt: Double): Double { val m = HandSim.inertia(dt); return m / (1 + 2 * m) * minOf(d * d, HC * HC) }
    private fun moveCost(a: Event, sa: Int, b: Event, sb: Int): Double {
        if (HM == 0.0 && HY == 0.0) return 0.0
        val dt = b.seconds - a.seconds
        return HM * effort(b.handX[sb] - a.handX[sa], dt) + HY * effort(b.handY[sb] - a.handY[sa], dt)
    }
    private fun moveCost3(a: Event, sa: Int, b: Event, sb: Int, c: Event, sc: Int): Double {
        if (HT == 0.0 && HZ == 0.0) return 0.0
        val d1 = b.handX[sb] - a.handX[sa]; val d2 = c.handX[sc] - b.handX[sb]
        val back = if (d1 * d2 < 0) minOf(abs(d1), abs(d2), HC) else 0.0
        return HT * effort(d1 + d2, c.seconds - a.seconds) + HZ * back
    }

    /** Solo se valoran tres eventos juntos si van seguidos (sin un silencio ni una nota larga por medio). */
    private fun tripleContext(a: Event, b: Event, c: Event): Boolean =
        b.onset - a.end < 0.49 && c.onset - b.end < 0.49 && b.onset - a.onset < 1.99 && c.onset - b.onset < 1.99

    /** Dónde caería el pulgar (en teclas blancas) con la mano colocada para tocar [n] con el dedo [f]. */
    private fun handPos(n: N, f: Int): Double = n.x - (f - 1)

    private fun crossDir(na: N, f1: Int, nb: N, f2: Int): Int {
        if (f1 == f2 || na.y == nb.y || (f1 != 1 && f2 != 1)) return 0
        val crossing = (f1 < f2) != (na.y < nb.y)
        return if (!crossing) 0 else if (nb.y > na.y) 1 else -1
    }

    /**
     * Reglas de tres notas seguidas (Parncutt et al., 1997, y criterio pianístico):
     * - cambio de posición entre la 1.ª y la 3.ª nota (medio cambio si se sale de la zona cómoda, entero si se
     *   sale de la practicable);
     * - la mano se mueve y vuelve enseguida a donde estaba (ir y volver sin motivo);
     * - el pulgar pasa en un sentido y enseguida en el contrario.
     */
    private fun tripleCost(a: Event, fa: IntArray, b: Event, fb: IntArray, c: Event, fc: IntArray): Double {
        var cost = 0.0
        // Mano en acordes: se mide con la nota más grave de cada evento (el bajo o el pulgar en la MD)
        val na = a.notes[0]; val nb = b.notes[0]; val nc = c.notes[0]
        val f1 = fa[0]; val f2 = fb[0]; val f3 = fc[0]
        if (a.notes.size == 1 && b.notes.size == 1 && c.notes.size == 1) {
            val d1 = crossDir(na, f1, nb, f2); val d2 = crossDir(nb, f2, nc, f3)
            // (con un paso de pulgar por medio el cambio de posición es el propio paso, que ya cuesta)
            if (d1 == 0 && d2 == 0 && f1 != f3 && na.y != nc.y) {
                val lo = minOf(f1, f3); val hi = maxOf(f1, f3)
                val d = if (f1 < f3) nc.y - na.y else na.y - nc.y
                val t = a.ctx.spans[lo * 10 + hi]
                if (d < t[0] || d > t[5]) cost += 2.0 else if (d < t[1] || d > t[4]) cost += 1.0
            }
            if (d1 != 0 && d2 != 0 && d1 != d2) cost += REV
            if (LT > 0.0 && na.y != nb.y && nb.y != nc.y) {
                val two = DoubleArray(5) { LearnedFingering.cost(a.ctx.hand, nc.y - nb.y, nb.black, nc.black, f2, it + 1) }
                cost += LT * LearnedFingering.threeCost(f1, f2, nb.y - na.y, nc.y - nb.y, f3, two, TK)
            }
        }
        // Ir y volver: la mano cambia de sitio y regresa a la posición de antes en la nota siguiente
        val p1 = handPos(na, f1); val p2 = handPos(nb, f2); val p3 = handPos(nc, f3)
        if (abs(p1 - p3) < 0.75 && abs(p2 - p1) >= 1.5) cost += BACK
        if (a.notes[0].y == c.notes[0].y && fa[0] != fc[0] && abs(b.notes[0].y - a.notes[0].y) <= 4) cost += RETURN
        return cost
    }

    /**
     * Escalas y arpegios: un dibujo que se repite una octava más arriba (o más abajo) se toca en cada octava con los
     * mismos dedos, como en los libros (Do mayor 123 1234 123 1234 5, arpegio 123 123 5). Para cada pasaje rápido
     * así se prueban las digitaciones periódicas posibles y se elige la más cómoda, si no cuesta mucho más que la
     * libre.
     */
    private fun samePatternEachOctave(events: List<Event>, first: IntArray, firstCost: Double): IntArray {
        var path = first
        var baseCost = firstCost
        fun single(i: Int) = events[i].notes.size == 1
        val n = events.size
        var i = 0
        while (i < n) {
            var found = false
            for (p in 3..7) {
                // Tramo desde i en el que cada nota está una octava por encima (o por debajo) de la de p notas antes
                fun ok(k: Int, dir: Int): Boolean {
                    if (k + p >= n || !single(k) || !single(k + p)) return false
                    for (m in k until k + p) if (!single(m + 1) || events[m + 1].onset - events[m].onset > 0.3 || events[m + 1].onset - events[m].end > 0.1) return false
                    return events[k + p].notes[0].y - events[k].notes[0].y == 12 * dir
                }
                val dir = when { ok(i, 1) -> 1; ok(i, -1) -> -1; else -> 0 }
                if (dir == 0) continue
                var end = i
                while (ok(end + 1, dir)) end++
                // notas del tramo: i .. end + p (la última, la de la vuelta o el final, queda libre)
                val last = end + p - 1
                if (last - i + 1 < p + 2) continue
                val cycles = mutableSetOf<List<Int>>()
                for (w in i..last - p + 1) cycles += (0 until p).map { path[w + it] + 1 }.let { c -> rotateTo(c, (i - w).mod(p)) }
                val std = when (p) {
                    3 -> listOf(listOf(1, 2, 3), listOf(1, 2, 4), listOf(1, 3, 4))
                    4 -> listOf(listOf(1, 2, 3, 4), listOf(1, 2, 3, 5), listOf(1, 2, 4, 5))
                    7 -> listOf(listOf(1, 2, 3, 1, 2, 3, 4), listOf(1, 2, 3, 4, 1, 2, 3))
                    else -> emptyList()
                }
                for (c in std) for (c2 in listOf(c, c.reversed())) for (r in 0 until p) cycles += rotateTo(c2, r)
                var best: Pair<IntArray, Double>? = null
                for (c in cycles) {
                    if (c.toSet().size < 2) continue
                    for (k in i..last) events[k].forced = c[(k - i) % p] - 1
                    val r = solve(events)
                    if (best == null || r.second < best.second) best = r
                }
                for (k in i..last) events[k].forced = -1
                if (best != null && best.second <= baseCost + PERIODIC_BONUS) {
                    path = best.first
                    for (k in i..last) events[k].forced = path[k]
                    baseCost = best.second
                }
                i = last
                found = true
                break
            }
            if (!found) i++
        }
        return path
    }

    private fun rotateTo(c: List<Int>, r: Int): List<Int> = c.indices.map { c[(it + r) % c.size] }

    /**
     * Compases que se repiten con las mismas notas y el mismo ritmo: se prueba cada digitación que el cálculo
     * libre les ha dado y se aplica a todos la que deja el coste total más bajo, para que la misma música se
     * toque siempre con los mismos dedos.
     */
    private fun sameMusicSameFingers(events: List<Event>, first: IntArray, meter: Meter): IntArray {
        val byBar = events.indices.groupBy { meter.bar(events[it].onset) }
        // Clave de un compás: posición dentro del compás, alturas y duraciones de cada evento, más la nota de antes
        // y la de después (si el contexto cambia, la digitación puede tener que cambiar y no se fuerza)
        // (tras un silencio o una nota larga el contexto ya no condiciona: no cuenta)
        fun pitches(i: Int) = events.getOrNull(i)?.notes?.joinToString(",") { "${it.y}" } ?: "-"
        fun prev(i: Int) = if (i > 0 && events[i].onset - events[i - 1].end < 0.99) pitches(i - 1) else "-"
        fun next(i: Int) = if (i + 1 < events.size && events[i + 1].onset - events[i].end < 0.99) pitches(i + 1) else "-"
        val groups = byBar.entries.groupBy({ (bar, idx) ->
            val t0 = meter.start(bar)
            prev(idx.first()) + "|" + idx.joinToString(";") { i ->
                val e = events[i]
                "${Math.round((e.onset - t0) * 48)}:" + e.notes.joinToString(",") { "${it.y}/${Math.round(it.note.durationBeats * 12)}" }
            } + "|" + next(idx.last())
        }, { it.value }).values.filter { it.size >= 2 }
        var path = first
        for (bars in groups) {
            val variants = bars.map { idx -> idx.map { path[it] } }.distinct()
            if (variants.size < 2) continue
            // Coste sin forzar este grupo: si igualar los compases obliga a algo feo (el mismo dedo en dos notas
            // vecinas, un paso de pulgar de más…) se deja cada compás con su digitación
            val free = solve(events).second
            var best: Pair<IntArray, Double>? = null
            var bestVariant: List<Int>? = null
            for (v in variants) {
                for (idx in bars) idx.forEachIndexed { k, i -> events[i].forced = v[k] }
                val r = solve(events)
                if (best == null || r.second < best.second - 1e-9) { best = r; bestVariant = v }
            }
            if (best!!.second > free + SAME_MUSIC_MAX) {
                for (idx in bars) for (i in idx) events[i].forced = -1
                continue
            }
            for (idx in bars) idx.forEachIndexed { k, i -> events[i].forced = bestVariant!![k] }
            path = best.first
        }
        // Un compás igual que el anterior (mismas notas) pero con otro contexto al final (por ejemplo, un acorde en el
        // compás siguiente) no queda agrupado arriba. Cambiarle los dedos solo por ahorrar un poco en el enlace confunde:
        // se mantienen los del compás anterior salvo que cambiarlos ahorre de verdad
        fun content(idx: List<Int>, bar: Int): String {
            val t0 = meter.start(bar)
            return idx.joinToString(";") { i ->
                val e = events[i]
                "${Math.round((e.onset - t0) * 48)}:" + e.notes.joinToString(",") { "${it.y}/${Math.round(it.note.durationBeats * 12)}" }
            }
        }
        val bars = byBar.keys.sorted()
        var cost = Double.NaN
        for (k in 1 until bars.size) {
            val a = byBar.getValue(bars[k - 1]); val b = byBar.getValue(bars[k])
            if (bars[k] != bars[k - 1] + 1 || a.size != b.size || content(a, bars[k - 1]) != content(b, bars[k])) continue
            val va = a.map { path[it] }
            if (b.indices.all { path[b[it]] == va[it] }) continue
            if (b.any { events[it].forced != -1 }) continue
            if (cost.isNaN()) cost = solve(events).second
            b.forEachIndexed { j, i -> events[i].forced = va[j] }
            val r = solve(events)
            if (r.second <= cost + KEEP) { path = r.first; cost = r.second }
            else b.forEach { events[it].forced = -1 }
        }
        return path
    }

    /** Todas las formas de elegir k dedos de 1..5 en orden creciente. */
    private fun combos(k: Int): List<IntArray> {
        val out = mutableListOf<IntArray>()
        fun rec(start: Int, acc: IntArray, depth: Int) {
            if (depth == k) { out += acc.copyOf(); return }
            for (f in start..5 - (k - depth - 1)) { acc[depth] = f; rec(f + 1, acc, depth + 1) }
        }
        rec(1, IntArray(k), 0)
        return out
    }

    /** Coste de una apertura entre el dedo [f1] en [y1] y el dedo [f2] en [y2] (distintos). */
    private fun spanCost(ctx: HandCtx, f1: Int, y1: Int, f2: Int, y2: Int, chord: Boolean): Double {
        val lo = minOf(f1, f2); val hi = maxOf(f1, f2)
        val d = if (f1 < f2) y2 - y1 else y1 - y2
        val t = ctx.spans[lo * 10 + hi]
        val minPrac = t[0]; val minComf = t[1]; val minRel = t[2]; val maxRel = t[3]; val maxComf = t[4]; val maxPrac = t[5]
        val thumb = lo == 1
        var c = 0.0
        if (d < minComf) c += 2.0 * (minComf - d)
        if (d > maxComf) c += 2.0 * (d - maxComf)
        val w = if (thumb) 1.0 else 2.0
        // En un acorde los dedos ya están abiertos a propósito: solo cuenta salirse de la zona cómoda
        // (Do-Mi con 2-3 es normal en un acorde, aunque como paso melódico sea una apertura)
        if (!chord && d < minRel) c += w * (minRel - d)
        // (pasarse un semitono, como la tercera menor Mi-Sol con 2-3 de los arpegios, es poca cosa)
        if (!chord && d > maxRel) c += w * (d - maxRel) - if (thumb) 0.0 else 1.0
        if (d < minPrac) c += 10.0 * (minPrac - d)
        if (d > maxPrac) c += 10.0 * (d - maxPrac)
        return c
    }

    /** Dedos débiles; en un acorde el 5 es un apoyo natural y el 4 es el menos independiente. */
    /**
     * Cuánto se aleja la pareja de dedos [f1] < [f2] de lo habitual para un intervalo de [d] semitonos tocado a la
     * vez (por semitonos, no por teclas: Si♭-Re es una tercera aunque una de las dos sea negra):
     * segunda 1-2/2-3…, tercera 1-3/2-4/3-5 (la menor también con dedos vecinos), cuarta 1-3/1-4/2-4/2-5 (1-2 con el
     * pulgar), quinta y sexta 1-4/1-5/2-5, séptima en adelante 1-5.
     */
    private fun intervalMismatch(d: Int, f1: Int, f2: Int): Double {
        val df = f2 - f1
        val thumb = f1 == 1
        val ok: IntArray = when {
            d <= 2 -> intArrayOf(1)
            d == 3 -> intArrayOf(1, 2)
            d == 4 -> if (thumb) intArrayOf(1, 2) else intArrayOf(2)
            d == 5 -> if (thumb) intArrayOf(1, 2, 3) else intArrayOf(2, 3)
            d <= 9 -> if (thumb) intArrayOf(3, 4) else intArrayOf(3)
            else -> intArrayOf(4)
        }
        val miss = ok.minOf { abs(it - df) }.toDouble()
        // La tercera mayor con dedos vecinos (Do-Mi con 1-2, o 2-1 en la izquierda) es posible: media falta
        return if (d == 4 && df == 1) 0.5 else miss
    }

    private fun weak(f: Int, size: Int): Double = when {
        f < 4 -> 0.0
        f == 4 -> if (size == 1) W4 else W4C
        size == 1 -> W5
        else -> 0.5
    }

    /** Coste propio de un evento con unos dedos: dedos fijados, dedos débiles, negras y aperturas del acorde. */
    private fun chordCost(e: Event, fs: IntArray): Double {
        var c = 0.0
        e.notes.forEachIndexed { k, n ->
            val f = fs[k]
            n.note.finger?.let { if (it != f) c += FIXED_MISMATCH }
            // Dedos débiles; en un acorde el 5 es un apoyo natural y el 4 es el menos independiente
            c += weak(f, e.notes.size)
            if (f == 1 && n.black) c += if (e.notes.size == 1) T1B else T1BC
            if (f == 5 && n.black && e.notes.size == 1) c += FB
        }
        for (i in 0 until e.notes.size) for (j in i + 1 until e.notes.size) {
            // Solo las parejas vecinas cuentan entero; las demás, a la mitad (ya se cuentan por los vecinos)
            val wgt = if (j == i + 1) 1.0 else 0.5
            c += wgt * spanCost(e.ctx, fs[i], e.notes[i].y, fs[j], e.notes[j].y, chord = true)
            // Acorde en posición natural: un dedo por tecla blanca (Do-Mi-Sol con 1-3-5 / 5-3-1)
            if (j == i + 1) c += MIS_C * intervalMismatch(e.notes[j].y - e.notes[i].y, fs[i], fs[j])
        }
        // Acorde de tres o más notas que abarca una quinta o más: la mano abierta entera (Do-Mi-Sol con 1-3-5)
        if (e.notes.size >= 3 && e.notes.last().y - e.notes.first().y >= 7 && fs.last() - fs.first() != 4) c += 0.75
        // Octavas: siempre 1-5 (1-4 solo si la nota de arriba en la MD / abajo en la MI es negra)
        val lo = e.notes.first(); val hi = e.notes.last()
        if (e.notes.size >= 2 && hi.y - lo.y in 11..13) {
            val outer = fs.first() == 1 && fs.last() == 5
            val four = fs.first() == 1 && fs.last() == 4 && hi.black
            if (!outer) c += if (four) 0.5 else 3.0
        }
        return c
    }

    /** Coste de tocar [nb] con el dedo [f2] justo después de [na] con el dedo [f1] (teclas distintas). */
    private fun pairCost(ctx: HandCtx, na: N, f1: Int, nb: N, f2: Int, relax: Double, chordy: Boolean, ioi: Double = 1.0): Double {
        val fast = ioi < 0.2
        var c = 0.0
        // Lo que hacen los pianistas en ese mismo paso (aprendido de digitaciones humanas), sumado a las reglas
        val step = abs(nb.y - na.y) <= 2
        val crossing = (f1 < f2) != (na.y < nb.y)
        if (!chordy && LW > 0.0 && ioi < 2.0) {
            val learned = LearnedFingering.cost(ctx.hand, nb.y - na.y, na.black, nb.black, f1, f2)
            // (en un cruce por grados o lento, la costumbre no puede abaratar lo que las reglas castigan)
            c += LW * if (f1 != f2 && crossing && (step || ioi >= 0.99)) maxOf(learned, CROSS_FLOOR) else learned
        }
        // Mano encogida: un tono o semitono con tres dedos o más de diferencia (La-Sol-La con 2-1-4)
        if (!chordy && step && !crossing && abs(f1 - f2) >= 3) c += relax * CRAMP
        // Salto de más de una octava: la mano se recoloca entera, así que la apertura deja de contar mucho
        // (en un pasaje muy rápido, un salto de más de una quinta ya obliga a mover la mano)
        val leap = abs(nb.y - na.y) > (if (ioi < LEAPQ) 7 else 12)
        if (f1 == f2) {
            // Mismo dedo en otra tecla: rompe el legato (menos grave tras un silencio o en un salto)
            // (también entre un acorde y un bajo: si el mismo dedo tiene que saltar, la mano se mueve)
            // (tras un silencio cuesta menos, pero repetir el mismo dedo en notas cercanas sigue leyéndose raro)
            c += (if (leap) relax * 4.0 else maxOf(relax, SAMEREL) * (CROSS + SAME + 0.5 * abs(nb.y - na.y)))
            // Dos notas vecinas (tono o semitono) seguidas con el mismo dedo: en legato no se hace nunca
            if (abs(nb.y - na.y) <= 2 && relax >= 0.5) c += SAME_STEP
            return c
        }
        if (crossing && (f1 == 1 || f2 == 1)) {
            // Paso del pulgar por debajo o cruce de un dedo por encima del pulgar. No se mide como apertura
            // (Parncutt lo hace y castiga de más el 4-1 de Fa mayor): coste fijo más lo que se pase del alcance
            // natural de cada dedo sobre el pulgar.
            val other = if (f1 == 1) f2 else f1
            val thumbBlack = if (f1 == 1) na.black else nb.black
            val otherBlack = if (f1 == 1) nb.black else na.black
            val reach = doubleArrayOf(0.0, 0.0, R2, R3, R4, 1.0)[other]
            val dist = abs(nb.y - na.y)
            c += CROSS
            // En pasajes muy rápidos (fusas, semicorcheas rápidas) cada paso de pulgar es un riesgo: mejor pocos
            if (fast) c += FAST
            if (dist > reach) c += relax * minOf(if (leap) 4.0 else 1e9, 2.0 * (dist - reach))
            if (other == 5) c += 4.0
            if (thumbBlack && !otherBlack) c += 3.0
            if (!thumbBlack && otherBlack) c -= TB
        } else {
            // Entre un acorde y un bajo se mide como si sonaran juntos: lo natural es que quepan en una posición
            val span = spanCost(ctx, f1, na.y, f2, nb.y, chord = chordy)
            // Entre un acorde y un bajo a una cuarta o más, el 4 y el 5 no llegan: Do-Mi-Sol con bajo en Sol, 3-2-1 y 5
            if (chordy && abs(nb.y - na.y) >= 5 && minOf(f1, f2) == 4 && maxOf(f1, f2) == 5) c += relax * FOURTH_45
            // (entre notas sueltas no rápidas, abrirse más de lo practicable es mover la mano: cuesta, pero no sin límite)
            c += relax * (if (leap) minOf(span, 3.0) else if (!chordy && !crossing && ioi >= 0.45) minOf(span, SHIFT) else span)
            // Salto con los dedos al revés (3 y luego 2 más arriba): se toca, pero se lee raro; mejor en orden
            if (leap && crossing) c += INV
            // Posición fija de cinco dedos: un dedo por tecla blanca (Do-Mi con 1-3, Do-Sol con 1-5…)
            // (tras un salto de más de una octava la mano se recoloca: no hay posición que mantener)
            if (!crossing && !leap) c += relax * MIS * minOf(4.0, maxOf(0.0, abs(abs(nb.x - na.x) - abs(f2 - f1)) - 0.5))
        }
        if (f1 == 3 && f2 == 4) c += R34
        if ((f1 == 3 && !na.black && f2 == 4 && nb.black) || (f1 == 4 && na.black && f2 == 3 && !nb.black)) c += 0.5
        // Pulgar o meñique en negra justo antes o después de una blanca
        if (f2 == 1 && nb.black && !na.black) c += 2.0
        if (f1 == 1 && na.black && !nb.black) c += 2.0
        if (f2 == 5 && nb.black && !na.black) c += 2.0
        if (f1 == 5 && na.black && !nb.black) c += 2.0
        return c
    }

    /** Coste de pasar del evento [a] (dedos [fa]) al evento [b] (dedos [fb]). */
    private fun transitionCost(a: Event, fa: IntArray, b: Event, fb: IntArray): Double {
        // Tras un silencio de al menos una negra, o una nota larga, la mano puede recolocarse
        val rest = b.onset - a.end
        val ioi = b.onset - a.onset
        val relax = when {
            rest >= 0.99 -> 0.25
            rest >= 0.49 || ioi >= RELIOI -> 0.5
            else -> 1.0
        }
        val chordy = a.notes.size > 1 || b.notes.size > 1

        var c = 0.0
        var repeatedWeak = 0.0
        var switches = 0.0
        var anchor = Double.MAX_VALUE
        val sameChord = b.notes.size > 1 && a.notes.size == b.notes.size && a.notes.indices.all { a.notes[it].y == b.notes[it].y }
        // Las notas repetidas se miden contra sí mismas; el resto, según sea acorde o nota suelta (abajo)
        for ((j, nb) in b.notes.withIndex()) {
            val same = a.notes.indexOfFirst { it.y == nb.y }
            if (same >= 0) {
                // Nota repetida: mismo dedo, perfecto; cambiar de dedo es posible pero cuesta
                // (y la nota repetida con el mismo dedo no vuelve a pagar «dedo débil»)
                // (repetir un acorde igual con otros dedos queda raro aunque haya tiempo: ahí no se relaja)
                // Al llegar a un acorde distinto (cambio de armonía) la mano se recoloca entera: cambiar el dedo
                // de la nota común es lo natural y apenas cuesta
                if (fa[same] != fb[j]) switches += when {
                    sameChord -> 8.0
                    b.notes.size > 1 -> relax * 1.0
                    // (una nota suelta repetida se toca con el mismo dedo aunque sea larga; solo tras un silencio se cambia)
                    else -> if (relax >= 0.5) REPEATED else relax * REPEATED
                } else if (b.notes.size == 1) repeatedWeak += weak(fb[j], 1)
                continue
            }
            if (b.notes.size > 1) {
                // La mano cae sobre el acorde como un bloque: cuenta la nota más cómoda (la forma del acorde ya la
                // valora chordCost)
                anchor = minOf(anchor, a.notes.indices.minOf { i -> pairCost(a.ctx, a.notes[i], fa[i], nb, fb[j], relax, chordy, ioi) })
            } else {
                // Una nota después de un acorde: se mide desde la nota del acorde más cercana (un bajo, desde la nota
                // grave del acorde; una melodía, desde la aguda)
                val i = a.notes.indices.minBy { abs(a.notes[it].y - nb.y) }
                c += pairCost(a.ctx, a.notes[i], fa[i], nb, fb[j], relax, chordy, ioi)
            }
        }
        // Acordes u octavas paralelos (La-La, Si-Si, Do-Do con 1-5): la mano entera se desplaza con la misma forma,
        // que es lo habitual; repetir los dedos no rompe nada
        if (anchor < Double.MAX_VALUE && a.notes.size >= 2 && a.notes.size == b.notes.size && fa.contentEquals(fb)) {
            val d0 = b.notes[0].y - a.notes[0].y
            if (d0 != 0 && abs(d0) <= 7 && b.notes.indices.all { abs(b.notes[it].y - a.notes[it].y - d0) <= 1 })
                anchor = minOf(anchor, relax * (0.5 + 0.2 * abs(d0)))
        }
        if (anchor < Double.MAX_VALUE) c += anchor
        c += switches - repeatedWeak
        b.step?.let { s -> val i = a.notes.indices.minBy { abs(a.notes[it].y - b.notes[0].y) }; c += LS * s[(fa[i] - 1) * 5 + fb[0] - 1] }
        // Notas de [a] que siguen sonando cuando empieza [b]: ese dedo está ocupado y la mano mantiene su forma
        for ((i, na) in a.notes.withIndex()) {
            val endA = na.note.startBeat + na.note.durationBeats
            if (endA <= b.onset + 0.05) continue
            if (b.notes.any { it.y == na.y }) continue
            for ((j, nb) in b.notes.withIndex()) {
                c += if (fa[i] == fb[j]) BUSY_FINGER else 0.5 * spanCost(a.ctx, fa[i], na.y, fb[j], nb.y, chord = true)
            }
        }
        return c
    }
}
