package com.pianopro.core.tutor

import com.pianopro.core.analysis.PhraseInfo
import com.pianopro.core.analysis.PieceAnalysis
import com.pianopro.core.analysis.PieceAnalyzer
import com.pianopro.core.fingering.AutoFingering
import com.pianopro.core.fingering.HandProfile
import com.pianopro.core.model.Hand
import com.pianopro.core.model.HandSelection
import com.pianopro.core.model.PedalSpan
import com.pianopro.core.model.Score
import com.pianopro.core.model.ScoreNote
import com.pianopro.core.model.TempoChange
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * Tutor de canciones: convierte cualquier partitura en una lección, como la daría un profesor en vídeo.
 *
 * Reparte la obra en frases (las del ensayo guiado y el botón «Profesor»), se salta las que se repiten y, en cada una,
 * busca lo que cuesta (notas rápidas, saltos, acordes, reparto entre manos, ritmo, pedal…). Para cada dificultad prepara
 * los ejercicios que la resuelven, hechos con las notas de la propia obra. Todo sale de las notas: lo que un MIDI no
 * trae (carácter, matices de la edición) no se inventa.
 */
object SongTutor {
    fun lesson(
        original: Score,
        targetBpm: Double = original.baseTempo,
        reach: Reach = Reach(),
        errors: Map<Int, Int> = emptyMap(),
        title: String? = null,
        composer: String? = null,
        analysis: PieceAnalysis? = null,
        /** Dedos de la partitura original (con las correcciones del alumno); si no se dan, se calculan. */
        fingers: Map<ScoreNote, Int>? = null,
        /** Las manos del alumno, para los dedos que haya que calcular aquí. */
        hands: HandProfile = HandProfile(),
        /** De esos dedos, los que ha puesto el alumno: mandan sobre los de la partitura y los de la lección escrita a mano. */
        own: Map<ScoreNote, Int> = emptyMap(),
    ): Lesson {
        if (original.notes.isEmpty()) return Lesson(emptyList())
        val a = analysis ?: PieceAnalyzer.analyze(original, targetBpm, title = title, composer = composer)
        val edition = WrittenLessons.find(original)
        val b = LessonBuilder(original, targetBpm, reach, errors, a, fingers, title, composer, edition, hands, own)
        if (edition == null) return b.build().withGoals()
        val l = edition.build(b)
        return l.copy(chapters = l.chapters.take(1) + listOfNotNull(b.errorsChapter()) + l.chapters.drop(1)).withGoals()
    }
}

/** Dificultades que sabe tratar, de una frase. */
private enum class Ob { SHARE, FAST, THUMB, LEAP, BASS_CHORD, WIDE, BROKEN, CHORDS, OCTAVES, REPEAT, TRILL, ORNAMENT, VOICES, TOP, RHYTHM, SHARED_KEY, INTERLOCK, PEDAL }

private class Found(val ob: Ob, val hand: Hand?, val weight: Double, val make: (id: String, first: Boolean) -> TutorStep?)

internal class LessonBuilder(
    original: Score, private val bpm: Double, private val reach: Reach, private val errors: Map<Int, Int>,
    private val a: PieceAnalysis, fingers: Map<ScoreNote, Int>?, title: String?, composer: String?, edition: Edition? = null,
    private val hands: HandProfile = HandProfile(), own: Map<ScoreNote, Int> = emptyMap(),
) {
    private val factor = (bpm / original.baseTempo).takeIf { it.isFinite() && it > 0 } ?: 1.0
    private val key = a.key ?: PieceAnalyzer.Key(0, false, 0)
    private val moved: Map<Double, Hand>
    /** La obra al tempo del alumno, con dedos y con las manos repartidas. */
    val s: Score
    val total: Int
    private val text = ((composer ?: "") + " " + (title ?: "")).lowercase()

    init {
        // La misma tecla escrita dos veces a la vez (dos voces en unísono) es una sola pulsación
        // (el dedo que puso el alumno es para la mano que tenía la nota: si pasa a la otra, no vale)
        val source = if (edition == null) original.notes.map { n -> own[n]?.let { n.copy(finger = it) } ?: n } else original.notes.mapNotNull { n -> val e = edition.hands[n]
            if (e == null) own[n]?.let { n.copy(finger = it) } ?: n else if (e.second == 0) null else n.copy(hand = e.first, finger = own[n]?.takeIf { e.first == n.hand } ?: e.second) }
        val clean = source.filter { it.durationBeats > 1e-3 && it.pitch in 21..108 }.groupBy { (it.startBeat * 24).roundToInt() to it.pitch }.values.map { g -> g.maxBy { it.durationBeats } }
        val timed = original.copy(notes = clean, tempos = original.tempos.sortedBy { it.beat }.map { it.copy(bpm = (it.bpm * factor).coerceIn(20.0, 400.0)) }, backing = emptyList())
        val share = if (edition != null) HandShare.Result(timed, emptyMap()) else HandShare.improve(timed, reach) { spb(timed, it) }
        moved = share.moved
        // Con los dedos ya calculados, solo se rehacen los de los compases en los que una nota ha cambiado de mano
        val auto: Map<ScoreNote, Int> = if (fingers == null) runCatching { AutoFingering.compute(share.score, hands.right, hands.left) }.getOrDefault(emptyMap()) else {
            val near = moved.keys.map { share.score.measureOf(it) }.flatMap { listOf(it - 1, it, it + 1) }.toHashSet()
            val redo = share.score.notes.filter { share.score.measureOf(it.startBeat) in near }
            fingers + if (redo.isEmpty()) emptyMap() else runCatching { AutoFingering.compute(share.score.copy(notes = redo), hands.right, hands.left) }.getOrDefault(emptyMap())
        }
        s = share.score.copy(notes = share.score.notes.sortedWith(compareBy({ it.startBeat }, { it.pitch })).map { n -> if (n.finger != null) n else n.copy(finger = auto[n]) })
        total = maxOf(1, s.totalMeasures())
    }

    // ------------------------------------------------------------------ utilidades
    private fun spb(sc: Score, beat: Double) = 60.0 / (sc.tempos.lastOrNull { it.beat <= beat + 1e-6 } ?: sc.tempos.first()).bpm
    private fun sec(from: Double, to: Double) = (to - from) * spb(s, from)
    fun start(bar: Int) = if (bar <= 1) 0.0 else s.measureStart(bar)
    fun barOf(beat: Double) = maxOf(1, s.measureOf(beat))
    fun notes(from: Int, to: Int, h: Hand? = null): List<ScoreNote> {
        val b0 = start(from); val b1 = start(to + 1)
        return s.notes.filter { it.startBeat >= b0 - 1e-6 && it.startBeat < b1 - 1e-6 && (h == null || it.hand == h) }
    }
    fun nm(p: Int) = PieceAnalyzer.spell(p, key)
    /** «Sol, Si y Re». */
    fun list(l: List<String>) = if (l.size < 2) l.joinToString("") else l.dropLast(1).joinToString(", ") + (if (l.last().startsWith("I")) " e " else " y ") + l.last()
    fun chord(ps: List<Int>) = ps.joinToString("–") { nm(it) }
    fun bars(x: Int, y: Int) = if (x == y) "compás $x" else "compases $x a $y"
    fun hName(h: Hand) = if (h == Hand.RIGHT) "la derecha" else "la izquierda"
    private fun other(h: Hand) = if (h == Hand.RIGHT) Hand.LEFT else Hand.RIGHT
    private fun fing(n: ScoreNote) = n.finger?.let { " con el $it" } ?: ""
    private fun barsOf(evs: List<Ev>) = evs.map { barOf(it.beat) }.distinct().sorted()
    private fun barList(l: List<Int>) = when {
        l.size == 1 -> "el compás ${l[0]}"
        l.size > 2 && l.last() - l.first() == l.size - 1 -> "los compases ${l.first()} a ${l.last()}"
        else -> "los compases " + if (l.size > 5) l.take(4).joinToString(", ") + " y otros" else list(l.map { "$it" })
    }

    /** Compases tal cual de la obra. [speed] = proporción del tempo. */
    fun crop(from: Int, to: Int, h: Hand? = null, speed: Double = 1.0, filter: ((ScoreNote) -> Boolean)? = null): Score {
        val b0 = start(from); val b1 = start(to + 1)
        var c = s.crop(b0, b1)
        if (filter != null) {
            val keep = s.notes.filter { it.startBeat >= b0 - 1e-6 && it.startBeat < b1 - 1e-6 }.filter(filter)
                .map { it.copy(startBeat = it.startBeat - b0, durationBeats = maxOf(0.02, minOf(it.durationBeats, b1 - it.startBeat))) }
            c = c.copy(notes = keep)
        }
        c = c.copy(notes = c.notes.filter { (h == null || it.hand == h) && it.durationBeats > 1e-3 })
        return c.copy(tempos = c.tempos.map { it.copy(bpm = maxOf(12.0, it.bpm * speed)) }, pickupBeats = if (from <= 1) s.pickupBeats else 0.0,
            pedal = pedalFor(from, to), backing = emptyList(), chords = emptyList())
    }

    fun drill(label: String, sc: Score, pedal: Boolean = false, listen: Boolean = false, bar: Int? = null, source: Int? = bar, goal: Boolean = false, timing: Boolean = false): Drill? =
        if (sc.notes.isEmpty()) null else Drill(label, sc, pedal && sc.pedal.isNotEmpty(), listen, bar,
            partial = bar != null && s.notes.count { it.durationBeats > 1e-3 && it.startBeat >= start(bar) - 1e-6 && it.startBeat < start(bar + sc.totalMeasures()) - 1e-6 } > sc.notes.size, sourceBar = source, goal = goal, timing = timing)

    /** Ejercicio nuevo a partir de sucesos: a cada uno se le da la duración que diga [dur]. */
    private fun rebuild(evs: List<Ev>, tempo: Double, gap: Double = 0.97, dur: (Int) -> Double): Score {
        var t = 0.0; val out = ArrayList<ScoreNote>()
        for ((i, e) in evs.withIndex()) { val d = dur(i); for (n in e.notes) out += n.copy(startBeat = t, durationBeats = d * gap); t += d }
        return made(out, tempo)
    }
    private fun made(ns: List<ScoreNote>, tempo: Double) = Score(s.title, ns.sortedWith(compareBy({ it.startBeat }, { it.pitch })),
        listOf(TempoChange(0.0, tempo.coerceIn(30.0, 200.0))), 4, 4, keyFifths = s.keyFifths ?: key.fifths, minor = s.minor)
    private fun refinger(sc: Score): Score { val c = sc.copy(notes = sc.notes.map { it.copy(finger = null) }); return runCatching { AutoFingering.apply(c, hands) }.getOrDefault(c) }

    // ------------------------------------------------------------------ pedal
    private val chordStarts: List<Double> by lazy {
        val out = ArrayList<Double>(); var prev: String? = null
        for (bc in a.chordChart) for (c in bc.chords) { if (c.name != prev) out += c.beat; prev = c.name }
        out
    }
    private val noPedalStyle = listOf("bach", "handel", "händel", "haendel", "telemann", "mozart", "haydn", "clementi", "kuhlau", "diabelli").any { it in text }
    private fun pedalFor(from: Int, to: Int): List<PedalSpan> {
        val b0 = start(from); val b1 = start(to + 1)
        val spans = if (s.pedal.isNotEmpty()) s.pedal else {
            val on = s.notes.map { it.startBeat }
            val pts = (chordStarts + (from..to).map { start(it) } + b1).filter { it >= b0 - 1e-6 && it <= b1 + 1e-6 }.map { Math.round(it * 48) / 48.0 }.distinct().sorted()
            pts.zipWithNext { x, y -> PedalSpan(x + minOf(0.3, (y - x) * 0.25), y) }.filter { sp -> on.any { it >= sp.startBeat - 0.4 && it < sp.endBeat } }
        }
        return spans.filter { it.endBeat > b0 + 1e-6 && it.startBeat < b1 - 1e-6 }.map { PedalSpan(maxOf(0.0, it.startBeat - b0), minOf(b1, it.endBeat) - b0) }
    }
    /** Bajos que la mano no puede mantener escritos (se va a otra parte antes de que acaben). */
    private fun impossibleHolds(from: Int, to: Int): List<Ev> {
        val out = ArrayList<Ev>()
        for (h in Hand.entries) { val evs = events(notes(from, to, h))
            for ((x, y) in evs.zipWithNext()) if (x.end > y.beat + 0.2 && maxOf(x.hi, y.hi) - minOf(x.lo, y.lo) > maxOf(14, reach.of(h))) out += x }
        return out
    }
    fun wantsPedal(from: Int, to: Int): Boolean = s.pedal.any { it.endBeat > start(from) && it.startBeat < start(to + 1) } || impossibleHolds(from, to).size >= 2 ||
        (!noPedalStyle && impossibleHolds(from, to).isNotEmpty())

    // ------------------------------------------------------------------ cómo se describe lo que hace una mano
    private fun leftPattern(evs: List<Ev>): String? {
        if (evs.size < 2) return if (evs.isEmpty()) null else "toca una sola nota larga"
        var alberti = 0; var block = 0; var oom = 0; var broken = 0; var oct = 0; var long = 0; var line = 0
        for ((_, g) in evs.groupBy { barOf(it.beat) }) {
            val single = g.all { it.notes.size == 1 }
            when {
                g.size <= 2 && single -> long++
                g.count { it.notes.size == 2 && it.span == 12 } * 2 > g.size -> oct++
                g.count { it.notes.size >= 2 } * 5 >= g.size * 4 -> block++
                g.size >= 2 && g.first().notes.size == 1 && g.drop(1).count { it.notes.size >= 2 } * 2 >= g.size -> oom++
                single && g.size >= 4 -> { val p = g.map { it.lo }
                    if ((0..p.size - 4 step 4).any { i -> p[i] < p[i + 2] && p[i + 2] < p[i + 1] && p[i + 1] == p[i + 3] }) alberti++
                    else if (p.zipWithNext().count { (x, y) -> abs(y - x) >= 3 } * 2 >= p.size) broken++ else line++ }
                else -> line++
            }
        }
        return listOf(alberti to "despliega acordes en vaivén, siempre grave, agudo, medio y agudo", block to "toca acordes o notas dobles", oom to "alterna un bajo con acordes",
            broken to "despliega los acordes nota a nota", oct to "toca octavas", long to "toca bajos largos que sostienen todo", line to "lleva su propia línea de notas").maxBy { it.first }.takeIf { it.first > 0 }?.second
    }
    private fun describe(h: Hand, evs: List<Ev>, melody: Boolean): String {
        val H = hName(h).replaceFirstChar { it.uppercase() }
        if (evs.isEmpty()) return "$H no toca."
        val f = evs.first()
        val begin = if (f.notes.size == 1) "Empieza en ${nm(f.lo)}${fing(f.notes[0])}" else "Empieza con ${chord(f.pitches)}"
        val lo = evs.minOf { it.lo }; val hi = evs.maxOf { it.hi }
        val body = if (!melody) leftPattern(evs) ?: "acompaña" else {
            val top = evs.map { it.hi }
            val first = top.take(maxOf(2, top.size / 3)).average(); val mid = top.max(); val last = top.takeLast(maxOf(2, top.size / 4)).average()
            when {
                hi - lo <= 7 -> "cabe en una sola posición: la mano casi no se mueve"
                mid - first > 4 && mid - last > 4 -> "sube hasta ${nm(mid)} y vuelve a bajar"
                last - first > 4 -> "va subiendo"
                first - last > 4 -> "va bajando"
                evs.zipWithNext().count { (x, y) -> abs(y.hi - x.hi) <= 2 } * 3 >= evs.size * 2 -> "se mueve casi siempre a la nota de al lado"
                else -> "va dando saltos pequeños"
            }
        }
        return "$H $body. $begin."
    }

    // ------------------------------------------------------------------ detectores
    private val cache = HashMap<Pair<Int, Int>, List<Found>>()
    private fun find(p: PhraseInfo, only: IntRange? = null) = cache.getOrPut((only?.first ?: p.fromBar) to (only?.last ?: p.toBar)) { detect(p, only) }
    private fun detect(p: PhraseInfo, only: IntRange?): List<Found> {
        val from = only?.first ?: p.fromBar; val to = only?.last ?: p.toBar
        val out = ArrayList<Found>()
        val ev = Hand.entries.associateWith { events(notes(from, to, it)) }
        val covered = HashSet<ScoreNote>()   // notas de un pasaje rápido (para no repetir la dificultad con otro nombre)
        // ---- reparto entre manos
        val here = moved.keys.filter { it >= start(from) - 1e-6 && it < start(to + 1) - 1e-6 }
        if (here.isNotEmpty()) out += Found(Ob.SHARE, null, 3.2 + minOf(1.0, here.size * 0.1)) { id, first ->
            val toH = moved.getValue(here.first()); val bs = here.map { barOf(it) }.distinct()
            val b = bs.first(); val e = minOf(to, b + 1)
            val at = here.first(); val got = s.notes.filter { abs(it.startBeat - at) < 0.07 && it.hand == toH }.sortedBy { it.pitch }
            TutorStep(id, "Reparto entre las dos manos",
                "Aquí hay notas que una mano sola no alcanza. En ${barList(bs)}, ${hName(toH)} está libre y las coge. En el compás $b toca ${chord(got.map { it.pitch })}." +
                    if (first) " Si la partitura lo escribe en el otro pentagrama, no importa: se toca con la mano que llega." else "",
                "Hazlo sin sonido primero: coloca las dos manos y comprueba que cada dedo tiene su tecla.",
                listOfNotNull(drill("Solo ${hName(toH)}", crop(b, e, toH, 0.6), bar = b), drill("Las dos, despacio", crop(b, e, speed = 0.5), wantsPedal(from, to), bar = b)),
                listOf(Technique.REPARTIR), b, bs.last())
        }
        for (h in Hand.entries) {
            val evs = ev.getValue(h); if (evs.isEmpty()) continue
            val gaps = evs.zipWithNext { x, y -> sec(x.beat, y.beat) }
            // ---- pasajes rápidos: seguidos, a más de 5 por segundo
            val runs = ArrayList<IntRange>(); var i = 0
            while (i < gaps.size) { if (gaps[i] <= 0.205 && gaps[i] > 0.03) { var j = i; while (j + 1 < gaps.size && gaps[j + 1] <= 0.205 && gaps[j + 1] > 0.03) j++; if (j - i + 2 >= 6) runs += i..(j + 1); i = j + 1 } else i++ }
            val best = runs.maxByOrNull { r -> val n = r.last - r.first + 1; val m = gaps.subList(r.first, r.last).average(); minOf(n, 24) * (0.21 / m) }
            for (r in runs) for (k in r) covered += evs[k].notes
            if (best != null) {
                val run = evs.subList(best.first, minOf(best.last + 1, best.first + 25)).let { l -> if (l.size > 18) l.take(17) else l }
                val ioi = gaps.subList(best.first, best.first + run.size - 1).average()
                val nps = (1 / ioi).roundToInt()
                val tops = run.map { it.hi }
                val w = 2.0 + (1 / ioi - 5) * 0.35
                val trill = tops.distinct().size == 2 && tops.zipWithNext().all { (x, y) -> x != y }
                val same = tops.zipWithNext().count { (x, y) -> x == y } * 2 > tops.size
                when {
                    trill -> out += Found(Ob.TRILL, h, w * 0.8) { id, _ -> trillStep(id, h, run, ioi) }
                    same -> out += Found(Ob.REPEAT, h, w) { id, _ -> repeatStep(id, h, run, ioi) }
                    else -> { out += Found(Ob.FAST, h, w) { id, first -> fastPrepare(id, h, run, ioi, nps, first) }
                        out += Found(Ob.FAST, h, w - 0.01) { id, first -> fastRelease(id, h, run, ioi, first) } }
                }
            }
            // ---- pasos del pulgar fuera de los pasajes rápidos
            val passes = evs.zipWithNext().filter { (x, y) -> x.notes.size == 1 && y.notes.size == 1 && x.notes[0] !in covered && sec(x.beat, y.beat) < 1.2 && crossing(h, x.notes[0], y.notes[0]) }
            if (passes.size >= 2) out += Found(Ob.THUMB, h, 1.0 + passes.size * 0.1) { id, first ->
                val some = passes.distinctBy { (x, y) -> Triple(x.lo, y.lo, x.notes[0].finger) }.take(3)
                val seq = some.flatMap { (x, y) -> val k = evs.indexOf(x); evs.subList(maxOf(0, k - 1), minOf(evs.size, k + 3)) }
                val (x, y) = some.first()
                val under = y.notes[0].finger == 1
                TutorStep(id, "Paso del pulgar, ${hName(h)}",
                    (if (under) "En ${nm(y.lo)}, compás ${barOf(y.beat)}, el pulgar pasa por debajo del ${x.notes[0].finger}." else "En ${nm(y.lo)}, compás ${barOf(y.beat)}, el ${y.notes[0].finger} pasa por encima del pulgar.") +
                        (if (first) " Prepara el pulgar antes de necesitarlo y no gires el codo." else " Mismo gesto que antes.") + " Ensaya solo esas notas.",
                    "Que no se oiga el cambio: todas las notas con el mismo peso.",
                    listOfNotNull(drill("Solo los pasos", rebuild(seq, 66.0) { if (it % 4 == 3) 2.0 else 1.0 }), drill("En su sitio", crop(barOf(x.beat), barOf(y.beat), h, 0.6), bar = barOf(x.beat))),
                    listOf(Technique.PULGAR, Technique.MUY_LENTO), barOf(x.beat), barOf(some.last().second.beat), h)
            }
            // ---- bajo y acorde, y otros saltos
            val leaps = evs.zipWithNext().filter { (x, y) -> val t = sec(x.beat, y.beat)
                abs(y.center - x.center) >= 9.5 && maxOf(x.hi, y.hi) - minOf(x.lo, y.lo) > (if (t < 0.25) 11 else reach.of(h)) && t < 1.6 && t > 0.05 }
            val bc = leaps.filter { (x, y) -> h == Hand.LEFT && x.notes.size <= 2 && y.notes.size >= 2 && y.lo - x.hi >= 4 }
            if (bc.size >= 2) out += Found(Ob.BASS_CHORD, h, 2.4 + minOf(1.0, bc.size * 0.08)) { id, first -> bassChord(id, from, to, evs, bc, first) }
            else if (leaps.isNotEmpty()) {
                val hard = leaps.maxBy { (x, y) -> abs(y.center - x.center) / 12 + 0.5 / sec(x.beat, y.beat) }
                val w = abs(hard.second.center - hard.first.center) / 12 + 0.4 / sec(hard.first.beat, hard.second.beat)
                out += Found(Ob.LEAP, h, 0.6 + minOf(2.2, w)) { id, first -> leapStep(id, h, leaps, hard, first) }
            }
            // ---- acordes
            val r = reach.of(h)
            val wide = evs.filter { it.span > r && it.beat !in moved }
            if (wide.isNotEmpty()) out += Found(Ob.WIDE, h, 2.0 + minOf(1.0, wide.size * 0.15)) { id, first -> wideStep(id, h, wide, first) }
            val octs = evs.filter { it.notes.size in 2..4 && it.span == 12 }
            if (octs.size >= 4) out += Found(Ob.OCTAVES, h, 1.5 + minOf(1.0, octs.size * 0.05) + if (gaps.isNotEmpty() && gaps.average() < 0.35) 0.8 else 0.0) { id, first ->
                val b = barOf(octs.first().beat); val e = minOf(to, b + 1)
                val low = crop(b, e, h, 0.6) { n -> val g = evs.firstOrNull { g -> n in g.notes }; g == null || g.span != 12 || n.pitch == g.lo }
                val high = crop(b, e, h, 0.6) { n -> val g = evs.firstOrNull { g -> n in g.notes }; g == null || g.span != 12 || n.pitch == g.hi }
                TutorStep(id, "Octavas en ${hName(h)}", (if (first) "Guía la octava con el pulgar: si el pulgar llega bien, el meñique cae solo. " else "Vuelven las octavas. ") +
                    "Toca primero la línea de cada dedo y después las dos juntas, con la muñeca suelta.", "Descansa en cuanto notes tensión en el antebrazo.",
                    listOfNotNull(drill("Línea del pulgar", if (h == Hand.RIGHT) low else high, bar = b), drill("Línea del meñique", if (h == Hand.RIGHT) high else low, bar = b), drill("Octavas despacio", crop(b, e, h, 0.6), bar = b)),
                    listOf(Technique.VOCES, Technique.MUY_LENTO), b, barOf(octs.last().beat), h)
            }
            val chords = evs.filter { it.notes.size >= 3 }
            val shapes = squeeze(chords)
            if (shapes.size >= 2 && chords.size >= 3) out += Found(Ob.CHORDS, h, 1.6 + minOf(0.8, shapes.size * 0.1)) { id, first -> chordStep(id, h, shapes, from, to, first) }
            else {
                val bl = collapse(evs.filter { e -> e.notes.none { it in covered } || h == Hand.LEFT })
                if (bl.size >= 2) out += Found(Ob.BROKEN, h, 1.7) { id, first -> brokenStep(id, h, bl, from, to, first) }
            }
            // ---- melodía dentro de acordes y voces mantenidas
            val multi = evs.count { it.notes.size >= 2 }
            if (h == Hand.RIGHT && multi * 3 >= evs.size && evs.size >= 5 && octs.size * 2 < multi) out += Found(Ob.TOP, h, 1.4) { id, first ->
                val b = from; val e = minOf(to, from + 3)
                val topSet = evs.map { it.notes.last() }.toHashSet()
                val soft = crop(b, e, h, 0.7).let { c -> val g = events(c.notes).map { it.notes.last() }.toHashSet(); c.copy(notes = c.notes.map { it.copy(velocity = if (it in g) 100 else 48) }) }
                TutorStep(id, "La melodía va arriba", (if (first) "La nota más aguda de cada acorde es la melodía. " else "Otra vez la melodía está en la nota de arriba. ") +
                    "Tócala sola. Después añade las demás con mucho menos peso, apoyando la mano hacia el meñique.", "Grábate: tienes que poder cantar la melodía sin buscarla.",
                    listOfNotNull(drill("Solo la melodía", crop(b, e, h, 0.8) { it in topSet }, bar = b), drill("Con las demás, suaves", soft, bar = b)), listOf(Technique.VOZ_ARRIBA), b, e, h)
            }
            val holds = evs.withIndex().filter { (k, e) -> e.notes.any { n -> val end = n.startBeat + n.durationBeats
                val inside = evs.drop(k + 1).takeWhile { it.beat < end - 0.1 }
                inside.size >= 2 && inside.all { o -> maxOf(o.hi, n.pitch) - minOf(o.lo, n.pitch) <= 12 && n.pitch !in o.pitches } } }
            if (holds.size >= 2) out += Found(Ob.VOICES, h, 1.3 + minOf(0.8, holds.size * 0.1)) { id, _ -> voicesStep(id, h, evs, holds.map { it.value }, from, to) }
            // ---- adornos: notas brevísimas sueltas antes de una más larga
            val orn = evs.withIndex().filter { (k, e) -> k + 1 < evs.size && gaps[k] < 0.13 && e.notes.none { it in covered } }.map { it.value }
            if (orn.isNotEmpty() && orn.size * 3 < evs.size) out += Found(Ob.ORNAMENT, h, 1.0) { id, first ->
                val b = barOf(orn.first().beat); val e = minOf(to, b + 1); val set = orn.flatMap { it.notes }.toHashSet()
                TutorStep(id, "Adornos en ${hName(h)}", "En ${barList(barsOf(orn))} hay notas muy breves pegadas a otra. Quítalas y toca el esqueleto con el pulso firme." +
                    if (first) " Luego añádelas ligeras, sin que retrasen la nota importante." else " Luego añádelas.", "El pulso debe ser el mismo con adornos y sin ellos.",
                    listOfNotNull(drill("Sin adornos", crop(b, e, h, 0.7) { it !in set }, bar = b), drill("Con adornos", crop(b, e, h, 0.7), bar = b)), listOf(Technique.SIN_ADORNOS), b, barOf(orn.last().beat), h)
            }
        }
        rhythm(from, to, ev)?.let { out += it }
        sharedKeys(from, to, ev)?.let { out += it }
        val holds = impossibleHolds(from, to)
        if (holds.size >= 2) out += Found(Ob.PEDAL, null, 2.2) { id, first ->
            val b = barOf(holds.first().beat); val e = minOf(to, b + 3); val x = holds.first()
            if (!first) null else TutorStep(id, "El pedal sostiene lo que la mano suelta",
                "En el compás $b, ${chord(x.pitches)} dura más de lo que la mano puede quedarse. Lo sostiene el pedal derecho: toca la nota, pisa justo después y no sueltes hasta el siguiente cambio de armonía. Compara las dos versiones.",
                "Si oyes dos armonías mezcladas, has cambiado tarde.",
                listOfNotNull(drill("Con pedal", crop(b, e, speed = 0.8), true, bar = b), drill("Sin pedal", shorten(crop(b, e, speed = 0.8)), listen = true, source = b)), listOf(Technique.PEDAL), b, e)
        }
        return out.sortedByDescending { it.weight }
    }

    /** Lo que se oye sin pedal: cada nota acaba cuando la mano tiene que irse. */
    private fun shorten(c: Score): Score {
        val out = ArrayList<ScoreNote>()
        for (h in Hand.entries) { val evs = events(c.notes.filter { it.hand == h })
            for ((k, e) in evs.withIndex()) { val nx = evs.getOrNull(k + 1)
                for (n in e.notes) { val far = nx != null && n.startBeat + n.durationBeats > nx.beat && maxOf(nx.hi, n.pitch) - minOf(nx.lo, n.pitch) > 14
                    out += if (far) n.copy(durationBeats = maxOf(0.1, (nx!!.beat - n.startBeat) * 0.6)) else n } } }
        return c.copy(notes = out.sortedWith(compareBy({ it.startBeat }, { it.pitch })))
    }

    private fun crossing(h: Hand, x: ScoreNote, y: ScoreNote): Boolean {
        val fx = x.finger ?: return false; val fy = y.finger ?: return false
        if (x.pitch == y.pitch || abs(x.pitch - y.pitch) > 7) return false
        val out = if (h == Hand.RIGHT) y.pitch > x.pitch else y.pitch < x.pitch
        return if (out) fy == 1 && fx > 1 else fx == 1 && fy > 1
    }

    /** Posiciones de la mano en un pasaje de notas sueltas: mientras los dedos siguen el orden de las teclas. */
    private fun positions(h: Hand, run: List<Ev>): List<List<Ev>> {
        val out = ArrayList<ArrayList<Ev>>()
        for (e in run) {
            val g = out.lastOrNull(); val n = e.notes.last()
            val fits = g != null && g.all { o -> val m = o.notes.last()
                if (m.pitch == n.pitch) m.finger == n.finger else {
                    val up = if (h == Hand.RIGHT) n.pitch > m.pitch else n.pitch < m.pitch
                    val fn = n.finger ?: 0; val fm = m.finger ?: 0
                    if (fn == 0 || fm == 0) abs(n.pitch - m.pitch) <= 8 else (if (up) fn > fm else fn < fm) && abs(n.pitch - m.pitch) <= 12 } }
            if (fits) g!!.add(e) else out += arrayListOf(e)
        }
        return out
    }

    private fun fastPrepare(id: String, h: Hand, run: List<Ev>, ioi: Double, nps: Int, first: Boolean): TutorStep {
        val pos = positions(h, run); val single = run.all { it.notes.size == 1 }
        val steps = run.zipWithNext().count { (x, y) -> abs(y.hi - x.hi) <= 2 }
        val kind = when { steps * 4 >= run.size * 3 -> "casi todo por notas seguidas, como una escala"; steps * 4 <= run.size -> "como un arpegio, saltando notas"; else -> "mezclando notas seguidas y saltos" }
        val blocks = pos.map { g -> Ev(g[0].beat, g.flatMap { it.notes }.distinctBy { it.pitch }.sortedBy { it.pitch }) }.filter { it.notes.size <= 5 }
        val turns = pos.drop(1).map { nm(it[0].notes.last().pitch) }.distinct()
        val b = barOf(run.first().beat); val e = barOf(run.last().beat)
        val say = "Son unas $nps notas por segundo en ${hName(h)}, $kind. " + (if (single && pos.size in 2..(run.size / 2)) "La mano pasa por ${pos.size} posiciones y cambia en ${list(turns.take(4))}. " else "") +
            if (first) "No empieces rápido: primero que la mano sepa a dónde va. Toca cada posición junta, como un acorde, y después nota a nota muy lento." else "Prepáralo igual que el anterior: posiciones y muy lento."
        return TutorStep(id, "Pasaje rápido: prepararlo", say, "Sin tensión en la muñeca.",
            listOfNotNull(if (single && blocks.size >= 2 && blocks.any { it.notes.size >= 2 }) drill("En bloques", rebuild(blocks, 60.0) { 2.0 }) else null,
                if (first && pos.size >= 2) drill("Solo los cambios", rebuild(pos.zipWithNext().take(4).flatMap { (x, y) -> x.takeLast(2) + y.take(2) }, 66.0) { if (it % 4 == 3) 2.0 else 1.0 }) else null,
                drill("Muy lento", rebuild(run, maxOf(40.0, 30 / ioi * 0.4)) { if (it == run.lastIndex) 1.0 else 0.5 })),
            listOf(Technique.BLOQUES, Technique.MUY_LENTO, Technique.PULGAR), b, e, h)
    }

    private fun fastRelease(id: String, h: Hand, run: List<Ev>, ioi: Double, first: Boolean): TutorStep {
        val q = 15 / ioi   // tempo en el que una semicorchea dura lo que la nota rápida de la obra
        fun groups(size: Int): Score { val l = ArrayList<Ev>(); val d = ArrayList<Double>(); var i = 0
            while (i < run.size - 1) { val g = run.subList(i, minOf(run.size, i + size + 1)); g.forEachIndexed { k, e -> l += e; d += if (k == g.lastIndex) 1.0 else 0.25 }; i += size }
            return rebuild(l, q) { d[it] } }
        fun fromEnd(): Score { val l = ArrayList<Ev>(); val d = ArrayList<Double>()
            for (n in listOf(5, 9, 13, run.size).filter { it <= run.size }.distinct()) run.takeLast(n).forEachIndexed { k, e -> l += e; d += if (k == n - 1) 1.0 else 0.25 }
            return rebuild(l, q * 0.75) { d[it] } }
        val accented = rebuild(run, q * 0.6) { 0.25 }.let { c -> val g = events(c.notes); c.copy(notes = g.flatMapIndexed { i, e -> e.notes.map { it.copy(velocity = if (i % 4 == 1) 108 else 55) } }) }
        val alt = run.let { r -> val l = r + r; rebuild(l, q) { if (it < r.size) (if (it == r.lastIndex) 1.0 else 0.5) else 0.25 } }
        val say = if (first) "Ahora la velocidad, en dosis pequeñas. Con el ritmo largo y corto descansas en una nota y corres solo hasta la siguiente. En los grupos, relaja la mano en cada parada. Si algo se ensucia, vuelve a lo lento: practicar rápido y mal solo enseña a fallar."
            else "Suéltalo con las mismas técnicas: ritmos, grupos con parada y, al final, alterna una vez lenta y otra a tempo."
        return TutorStep(id, "Pasaje rápido: soltarlo", say, "Cada nota se oye clara a tempo, y la mano sigue suelta.",
            listOfNotNull(drill("Largo, corto", rebuild(run, minOf(q, 132.0)) { if (it % 2 == 0) 0.75 else 0.25 }, timing = true), drill("Corto, largo", rebuild(run, minOf(q, 132.0)) { if (it % 2 == 0) 0.25 else 0.75 }, timing = true),
                drill("Grupos con parada", groups(4), timing = true), if (first) drill("Acento cambiado", accented) else null, if (run.size >= 9) drill("Añadir desde el final", fromEnd()) else null,
                drill("Lento y rápido", alt, timing = true)), listOf(Technique.LARGO_CORTO, Technique.GRUPOS, Technique.ACENTOS, Technique.DESDE_EL_FINAL, Technique.LENTO_RAPIDO), barOf(run.first().beat), barOf(run.last().beat), h)
    }

    private fun trillStep(id: String, h: Hand, run: List<Ev>, ioi: Double) = TutorStep(id, "Notas que alternan, ${hName(h)}",
        "${nm(run[0].hi)} y ${nm(run[1].hi)} se alternan muy deprisa. Sale de girar la muñeca, no de levantar los dedos. Empieza lento e igual, y acelera sin apretar.",
        "Si el brazo se pone duro, para y vuelve a lento.",
        listOfNotNull(drill("Lento", rebuild(run, 60.0) { 0.5 }), drill("Acelerando", rebuild(run, minOf(150.0, 15 / ioi)) { if (it < run.size / 3) 1.0 else if (it < run.size * 2 / 3) 0.5 else 0.25 }, timing = true)),
        listOf(Technique.MUY_LENTO, Technique.ESCALERA), barOf(run.first().beat), barOf(run.last().beat), h)

    private fun repeatStep(id: String, h: Hand, run: List<Ev>, ioi: Double): TutorStep {
        val chord = run.count { it.notes.size > 1 } * 2 > run.size
        return TutorStep(id, "Notas repetidas, ${hName(h)}", if (chord) "El mismo acorde se repite deprisa. Quédate cerca de las teclas y deja que la mano rebote desde la muñeca."
            else "La misma tecla se repite deprisa. Cambia de dedo en cada repetición si puedes (3, 2, 1) y no dejes que la tecla suba del todo.",
            "Todas las repeticiones suenan, ninguna se traga.",
            listOfNotNull(drill("Lento", rebuild(run, maxOf(50.0, 30 / ioi * 0.45), 0.8) { 0.5 }), drill("Grupos con parada", rebuild(run, minOf(140.0, 15 / ioi), 0.8) { if (it % 5 == 4) 1.0 else 0.25 }, timing = true)),
            listOf(Technique.MUY_LENTO, Technique.GRUPOS), barOf(run.first().beat), barOf(run.last().beat), h)
    }

    private fun leapStep(id: String, h: Hand, leaps: List<Pair<Ev, Ev>>, hard: Pair<Ev, Ev>, first: Boolean): TutorStep {
        val some = (listOf(hard) + leaps.filter { it.first.pitches != hard.first.pitches || it.second.pitches != hard.second.pitches }).distinctBy { it.first.pitches to it.second.pitches }.take(3)
        val (x, y) = hard; val d = abs(y.center - x.center).roundToInt(); val b = barOf(x.beat)
        val dist = when { d < 12 -> "casi una octava"; d == 12 -> "una octava"; d < 24 -> "más de una octava"; else -> "dos octavas o más" } + if (y.center > x.center) " hacia arriba" else " hacia abajo"
        return TutorStep(id, "Salto en ${hName(h)}", "En el compás $b, ${hName(h)} salta de ${chord(x.pitches)} a ${chord(y.pitches)}: $dist. " +
            (if (first) "Suelta pronto la primera, mueve todo el brazo y mira la tecla de llegada antes de saltar. " else "Mira la llegada antes de saltar. ") + "Practica solo esas dos posiciones, ida y vuelta.",
            "Llega con la mano ya colocada, un instante antes de tocar.",
            listOfNotNull(drill("Solo el salto", rebuild(some.flatMap { (u, v) -> listOf(u, v, u, v) }, 60.0, 0.6) { 1.0 }), drill("En su sitio", crop(b, barOf(y.beat), h, 0.6), bar = b)),
            listOf(Technique.SALTO), b, barOf(leaps.last().second.beat).coerceAtLeast(b), h)
    }

    private fun bassChord(id: String, from: Int, to: Int, evs: List<Ev>, bc: List<Pair<Ev, Ev>>, first: Boolean): TutorStep {
        val h = Hand.LEFT; val b = barOf(bc.first().first.beat); val e = minOf(to, b + 3)
        val basses = evs.filter { x -> bc.any { it.first === x } }.flatMap { it.notes }.toHashSet()
        val (x, y) = bc.first(); val d = (y.lo - x.hi)
        val shapes = squeeze(bc.map { it.second })
        val common = shapes.take(2).takeIf { it.size == 2 }?.let { (u, v) -> u.pitches.intersect(v.pitches.toSet()).toList() }.orEmpty()
        val say = (if (first) "La izquierda hace dos trabajos: un bajo grave y, después, un acorde. " else "Otra vez bajo y acorde. ") + "Del bajo al acorde hay $d teclas contando las negras. " +
            (if (shapes.size == 1) "El acorde es siempre el mismo: ${chord(shapes[0].pitches)}. " else if (common.isNotEmpty()) "Entre los dos primeros acordes, ${list(common.map { nm(it) })} no se mueve${if (common.size > 1) "n" else ""}. " else "") +
            if (first) "Aprende por separado los bajos y los acordes, y luego une cada bajo con su acorde. Suelta el bajo enseguida y mira el acorde." else "Aprende los acordes nuevos y une."
        return TutorStep(id, "Bajo y acorde en la izquierda", say, "Mira solo la llegada: el bajo tiene que salir sin mirar.",
            listOfNotNull(drill("Solo los acordes", crop(b, e, h, 0.7) { it !in basses }, bar = b), drill("Solo los bajos", crop(b, e, h, 0.7) { it in basses }, bar = b),
                drill("Los dos, despacio", crop(b, e, h, 0.55), wantsPedal(from, to), bar = b)), listOf(Technique.SALTO, Technique.CAMBIOS), b, barOf(bc.last().second.beat), h)
    }

    private fun wideStep(id: String, h: Hand, wide: List<Ev>, first: Boolean): TutorStep {
        val x = wide.maxBy { it.span }; val b = barOf(wide.first().beat); val some = wide.distinctBy { it.pitches }.take(4)
        val low = h == Hand.LEFT
        val rolled = made(some.flatMapIndexed { i, e -> e.notes.mapIndexed { k, n -> n.copy(startBeat = i * 4.0 + k * 0.125, durationBeats = 3.6 - k * 0.125) } }, 66.0)
        return TutorStep(id, "Acordes muy abiertos en ${hName(h)}", "En ${barList(barsOf(wide))} hay notas a la vez más separadas de lo que tu mano abarca con comodidad. La más ancha es ${chord(x.pitches)}. " +
            if (first) "Si no llegas, no fuerces: tócalas una tras otra, muy rápido y desde abajo${if (low) ", y deja que el pedal las junte" else ", y que la de arriba caiga en el pulso"}." else "Resuélvelo igual: de abajo arriba, muy rápido.",
            "Nada de dolor. Si duele, arpegia o suelta la nota de dentro.",
            listOfNotNull(drill("De abajo arriba", rolled), drill("En su sitio, despacio", crop(b, b, h, 0.6), bar = b)), listOf(Technique.REPARTIR), b, barOf(wide.last().beat), h)
    }

    /** Acordes distintos seguidos (los repetidos cuentan una vez). */
    private fun squeeze(l: List<Ev>): List<Ev> { val out = ArrayList<Ev>(); for (e in l) if (out.lastOrNull()?.pitches != e.pitches) out += e; return out }

    /** Un acorde desplegado, junto: las notas distintas de cada medio compás (o compás) que caben en la mano. */
    private fun collapse(evs: List<Ev>): List<Ev> {
        if (evs.size < 4) return emptyList()
        val out = ArrayList<Ev>(); var used = 0
        for ((bar, g) in evs.groupBy { barOf(it.beat) }) {
            fun one(l: List<Ev>): Ev? { val ns = l.flatMap { it.notes }.distinctBy { it.pitch }.sortedBy { it.pitch }
                if (l.size < 3 || ns.size !in 3..5 || ns.last().pitch - ns.first().pitch > 13) return null
                if (ns.zipWithNext().count { (x, y) -> y.pitch - x.pitch <= 2 } > 1) return null   // es una melodía, no un acorde
                return Ev(l[0].beat, ns) }
            val half = start(bar) + (start(bar + 1) - start(bar)) / 2
            val whole = one(g)
            if (whole != null) { out += whole; used += g.size; continue }
            for (l in listOf(g.filter { it.beat < half - 1e-6 }, g.filter { it.beat >= half - 1e-6 })) one(l)?.let { out += it; used += l.size }
        }
        return if (used * 5 >= evs.size * 3) squeeze(out) else emptyList()
    }

    private fun changes(shapes: List<Ev>): String {
        val seen = HashSet<Pair<List<Int>, List<Int>>>(); val out = ArrayList<String>()
        for ((x, y) in shapes.zipWithNext()) {
            if (!seen.add(x.pitches to y.pitches) || out.size >= 3) continue
            val keep = x.pitches.filter { it in y.pitches }
            val from = x.pitches - keep.toSet(); val to = y.pitches - keep.toSet()
            val shift = if (x.pitches.size == y.pitches.size) x.pitches.zip(y.pitches).map { (p, q) -> q - p }.distinct().singleOrNull() else null
            val names = (x.pitches + to).map { nm(it) }
            out += "De ${chord(x.pitches)} a ${chord(y.pitches)}" + when {
                shift != null -> ": la misma forma, ${if (abs(shift) == 12) "una octava" else "un poco"} más ${if (shift > 0) "arriba" else "abajo"}"
                names.distinct().size != names.size -> if (keep.isEmpty()) ": se mueve toda la mano" else ": un dedo se queda y los demás cambian".takeIf { keep.size == 1 } ?: ": cambia poco"
                keep.isEmpty() -> ": se mueve toda la mano"
                from.size == to.size && from.isNotEmpty() -> ": ${list(keep.map { nm(it) })} se queda${if (keep.size > 1) "n" else ""}, y ${from.zip(to).joinToString(" y ") { (p, q) -> "${nm(p)} ${if (q > p) "sube" else "baja"} a ${nm(q)}" }}"
                else -> ": ${list(keep.map { nm(it) })} se queda${if (keep.size > 1) "n" else ""}"
            }
        }
        return out.joinToString(". ") + "."
    }

    private fun chordStep(id: String, h: Hand, shapes: List<Ev>, from: Int, to: Int, first: Boolean): TutorStep {
        val n = shapes.map { it.pitches }.distinct().size
        val b = barOf(shapes.first().beat); val e = minOf(to, b + 3)
        return TutorStep(id, "Los acordes de ${hName(h)}", (if (n <= 4) "En esta frase solo hay $n acordes distintos en ${hName(h)}. " else "Hay $n acordes distintos en ${hName(h)}. ") + changes(shapes) +
            if (first) " No los busques nota a nota: piensa qué dedos se quedan y mueve solo los demás." else "",
            "Cambia de uno a otro sin mirar los dedos que no se mueven.",
            listOfNotNull(drill("Solo los cambios", rebuild(shapes.take(8), 60.0) { 2.0 }), drill("En su sitio, despacio", crop(b, e, h, 0.6), wantsPedal(from, to), bar = b)),
            listOf(Technique.CAMBIOS), b, barOf(shapes.last().beat), h)
    }

    private fun brokenStep(id: String, h: Hand, bl: List<Ev>, from: Int, to: Int, first: Boolean): TutorStep {
        val b = barOf(bl.first().beat); val e = minOf(to, b + 3)
        return TutorStep(id, "Acordes escondidos en ${hName(h)}", (if (first) "Parece un montón de notas, pero son acordes tocados nota a nota. Tócalos juntos primero. " else "Vuelve a haber acordes desplegados. ") + changes(bl) +
            if (first) " Cuando la mano se sepa las formas, despliégalas con la muñeca suelta." else "",
            "Que al desplegarlos la mano no se mueva hasta el siguiente cambio.",
            listOfNotNull(drill("Juntos, en bloques", rebuild(refingered(h, bl.take(8)), 60.0) { 2.0 }), drill("Desplegados, despacio", crop(b, e, h, 0.6), bar = b)),
            listOf(Technique.BLOQUES, Technique.CAMBIOS), b, barOf(bl.last().beat), h)
    }
    /** Los dedos de un acorde junto pueden no ser los de sus notas sueltas (dos notas con el mismo dedo): se recalculan. */
    private fun refingered(h: Hand, l: List<Ev>): List<Ev> {
        if (l.all { e -> val f = e.notes.map { it.finger }; null !in f && f.distinct().size == f.size && f.filterNotNull().let { x -> x == if (h == Hand.RIGHT) x.sorted() else x.sortedDescending() } }) return l
        return events(refinger(rebuild(l, 60.0) { 2.0 }).notes)
    }

    private fun voicesStep(id: String, h: Hand, evs: List<Ev>, holds: List<Ev>, from: Int, to: Int): TutorStep {
        val b = barOf(holds.first().beat); val e = minOf(to, b + 1)
        val local = evs.filter { barOf(it.beat) in b..e }
        val long = holds.flatMap { x -> val k = evs.indexOf(x); x.notes.filter { n -> evs.drop(k + 1).takeWhile { it.beat < n.startBeat + n.durationBeats - 0.1 }.size >= 2 } }.toHashSet()
        val n = holds.first().notes.first { it in long }
        return TutorStep(id, "Dos voces en ${hName(h)}", "En el compás $b hay que mantener ${nm(n.pitch)}${fing(n)} mientras otros dedos de la misma mano siguen tocando. Toca cada voz sola y después las dos, sin soltar la que se mantiene.",
            "Comprueba con la vista que el dedo de la nota larga sigue abajo.",
            listOfNotNull(drill("La voz que se mantiene", crop(b, e, h, 0.6) { it in long }, bar = b), drill("La voz que se mueve", crop(b, e, h, 0.6) { it !in long }, bar = b), drill("Las dos", crop(b, e, h, 0.5), bar = b)).takeIf { local.isNotEmpty() }.orEmpty(),
            listOf(Technique.VOCES), b, barOf(holds.last().beat), h)
    }

    private fun rhythm(from: Int, to: Int, ev: Map<Hand, List<Ev>>): Found? {
        val r = ev.getValue(Hand.RIGHT); val l = ev.getValue(Hand.LEFT)
        fun tap(b: Int, e: Int, speed: Double, hands: Set<Hand>, pulse: Boolean): Score {
            val c = crop(b, e, speed = speed); val out = ArrayList<ScoreNote>()
            for (h in hands) for (x in events(c.notes.filter { it.hand == h })) out += ScoreNote(if (h == Hand.RIGHT) 72 else 48, x.beat, (x.end - x.beat).coerceIn(0.1, 4.0), 85, h, if (h == Hand.RIGHT) 2 else 2)
            val fixed = Hand.entries.flatMap { h -> val m = out.filter { it.hand == h }.sortedBy { it.startBeat }; m.mapIndexed { i, n -> val nx = m.getOrNull(i + 1); if (nx == null) n else n.copy(durationBeats = minOf(n.durationBeats, (nx.startBeat - n.startBeat) * 0.9)) } }.toMutableList()
            if (pulse) { val ph = if (Hand.LEFT in hands) Hand.RIGHT else Hand.LEFT; val len = start(e + 1) - start(b); var t = c.pickupBeats % 1.0; while (t < len - 1e-6) { fixed += ScoreNote(if (ph == Hand.RIGHT) 72 else 48, t, 0.4, 55, ph, 2); t += 1.0 } }
            return c.copy(notes = fixed.sortedWith(compareBy({ it.startBeat }, { it.pitch })), pedal = emptyList())
        }
        // Tres contra dos, cuatro contra tres…: en un mismo pulso (o par de pulsos), ataques repartidos por igual
        if (r.isNotEmpty() && l.isNotEmpty()) for (len in listOf(1.0, 2.0)) {
            val hits = ArrayList<Triple<Double, Int, Int>>(); var t = floor(start(from))
            while (t < start(to + 1) - 1e-6) {
                fun cnt(e: List<Ev>): Int { val x = e.map { it.beat - t }.filter { it > -0.04 && it < len - 0.04 }; if (x.size !in 2..4) return 0
                    return if (x.withIndex().all { (k, v) -> abs(v - k * len / x.size) < 0.05 }) x.size else 0 }
                val a = cnt(r); val c = cnt(l)
                if ((a == 3 && c == 2) || (a == 2 && c == 3) || (a == 3 && c == 4) || (a == 4 && c == 3)) hits += Triple(t, a, c)
                t += len
            }
            if (hits.isEmpty()) continue
            val (b0, a, c) = hits.first(); val b = barOf(b0)
            return Found(Ob.RHYTHM, null, 2.8) { id, _ ->
                val order = ((0 until a).map { it.toDouble() / a to 0 } + (0 until c).map { it.toDouble() / c to 1 }).groupBy { (it.first * 1000).roundToInt() }.toSortedMap().values
                    .map { g -> if (g.size == 2) "las dos" else if (g[0].second == 0) "derecha" else "izquierda" }
                fun cell(n: Int, h: Hand) = (0 until 4).flatMap { m -> (0 until n).map { k -> ScoreNote(if (h == Hand.RIGHT) 72 else 48, m * 2.0 + k * 2.0 / n, 2.0 / n * 0.85, if (k == 0) 95 else 70, h, 2) } }
                TutorStep(id, "$a notas contra $c", "En ${barList(hits.map { barOf(it.first) }.distinct())}, la derecha toca $a notas mientras la izquierda toca $c. No lo calcules: aprende el orden de los golpes. Es ${list(order)}. Dilo en voz alta mientras lo golpeas en la mesa.",
                    "Cuando salga sin pensar en una sola tecla, pásalo a las notas de verdad.",
                    listOfNotNull(drill("El patrón, en dos teclas", made(cell(a, Hand.RIGHT) + cell(c, Hand.LEFT), 60.0), timing = true), drill("El ritmo del compás", tap(b, b, 0.5, setOf(Hand.RIGHT, Hand.LEFT), false), timing = true), drill("Con sus notas, despacio", crop(b, b, speed = 0.45), bar = b, timing = true)),
                    listOf(Technique.RITMO_SOLO), b, b)
            }
        }
        // Síncopas: notas que empiezan a contratiempo y se mantienen sobre el pulso
        for (h in Hand.entries) {
            val evs = ev.getValue(h)
            val sy = evs.filterIndexed { i, x -> val off = x.beat - floor(x.beat + 1e-6); val nx = evs.getOrNull(i + 1)?.beat ?: (x.beat + 1)
                val until = minOf(nx, x.end); off in 0.2..0.8 && until > floor(x.beat + 1e-6) + 1.2 }
            if (sy.size >= 2 && sy.size * 6 >= evs.size) { val b = barOf(sy.first().beat); val e = minOf(to, b + 1)
                return Found(Ob.RHYTHM, h, 1.9) { id, first -> TutorStep(id, "Notas a contratiempo en ${hName(h)}", "En ${barList(barsOf(sy))} hay notas que entran entre dos pulsos y se quedan sonando encima del siguiente. " +
                    (if (first) "Olvida las teclas: toca solo el ritmo en una nota, mientras la otra mano marca el pulso. Cuenta «uno y dos y» en voz alta." else "Aprende antes el ritmo en una sola tecla."), "Quita la mano que marca el pulso: debes seguir sintiéndolo.",
                    listOfNotNull(drill("Ritmo y pulso", tap(b, e, 0.6, setOf(h), true), timing = true), drill("Con sus notas", crop(b, e, h, 0.6), bar = b, timing = true)), listOf(Technique.RITMO_SOLO), b, barOf(sy.last().beat), h) } }
        }
        // Cada mano con su ritmo
        if (r.size >= 6 && l.size >= 6) {
            fun k(e: Ev) = (e.beat * 16).roundToInt()
            val A = r.map { k(it) }.toSet(); val B = l.map { k(it) }.toSet(); val both = A.count { x -> x in B || x - 1 in B || x + 1 in B }
            val nested = both >= minOf(A.size, B.size) * 0.8   // una mano subdivide a la otra: no hay conflicto
            if (!nested && both * 2.2 < minOf(A.size, B.size) * 2) return Found(Ob.RHYTHM, null, 1.7) { id, first -> val e = minOf(to, from + 1)
                TutorStep(id, "Cada mano lleva su ritmo", (if (first) "Las manos casi nunca coinciden. Antes de pensar en las notas, golpea los dos ritmos en la mesa o en dos teclas y fíjate en dónde caen juntas." else "Otra vez ritmos cruzados: primero en dos teclas."),
                    "Debes poder contarlo en voz alta mientras lo tocas.", listOfNotNull(drill("Solo los ritmos", tap(from, e, 0.55, setOf(Hand.RIGHT, Hand.LEFT), false), timing = true), drill("Con sus notas, despacio", crop(from, e, speed = 0.45), bar = from, timing = true)), listOf(Technique.RITMO_SOLO, Technique.MANOS_SEPARADAS), from, e) }
        }
        return null
    }

    private fun sharedKeys(from: Int, to: Int, ev: Map<Hand, List<Ev>>): Found? {
        val R = notes(from, to, Hand.RIGHT); val L = notes(from, to, Hand.LEFT)
        if (R.isEmpty() || L.isEmpty()) return null
        var hit: Pair<ScoreNote, ScoreNote>? = null; var n = 0
        for (x in R) for (y in L) if (x.pitch == y.pitch && x.startBeat < y.startBeat + y.durationBeats - 0.1 && y.startBeat < x.startBeat + x.durationBeats - 0.1) { n++; if (hit == null) hit = x to y }
        hit?.let { (x, y) -> val b = barOf(maxOf(x.startBeat, y.startBeat)); val holder = if (x.startBeat <= y.startBeat) Hand.RIGHT else Hand.LEFT
            return Found(Ob.SHARED_KEY, null, 1.5) { id, _ -> TutorStep(id, "Una tecla para las dos manos", "En el compás $b, las dos manos piden la misma tecla: ${nm(x.pitch)}. " +
                (if (abs(x.startBeat - y.startBeat) < 0.05) "Tócala solo con una, la que esté más cómoda, y la otra toca el resto." else "La tiene ${hName(holder)}. Que la otra no la toque, o que la primera la suelte justo antes para volver a sonar."),
                "Decide una solución y no la cambies.", listOfNotNull(drill("Despacio", crop(maxOf(from, b - 1), b, speed = 0.5), wantsPedal(from, to), bar = maxOf(from, b - 1))), listOf(Technique.REPARTIR), b, b) } }
        val joint = ev.getValue(Hand.RIGHT).mapNotNull { x -> ev.getValue(Hand.LEFT).lastOrNull { it.beat <= x.beat + 0.05 && it.end > x.beat + 0.05 }?.let { x to it } }
        val cross = joint.filter { (x, y) -> y.hi > x.lo }
        if (cross.size >= 3) return Found(Ob.INTERLOCK, null, 1.5) { id, _ -> val b = barOf(cross.first().first.beat); TutorStep(id, "Las manos se cruzan", "En ${barList(barsOf(cross.map { it.first }))} las manos se meten una en la otra. Decide cuál va por encima, más metida hacia la tapa, y cuál por debajo, en el borde de las teclas.",
            "Ninguna mano debe empujar a la otra.", listOfNotNull(drill("Despacio", crop(b, minOf(to, b + 1), speed = 0.5), bar = b)), listOf(Technique.MUY_LENTO), b, barOf(cross.last().first.beat)) }
        return null
    }

    // ------------------------------------------------------------------ la lección
    private val used = HashSet<Ob>()
    private val seen = HashSet<String>()
    private fun obstacles(p: PhraseInfo, idx: String, only: IntRange? = null, max: Int = 4): List<TutorStep> {
        val out = ArrayList<TutorStep>(); val kinds = HashMap<Pair<Ob, Hand?>, Int>(); var n = 0
        for (f in find(p, only)) {
            val k = f.ob to f.hand
            if ((kinds[k] ?: 0) > 0 && f.ob != Ob.FAST) continue
            if (kinds.keys.none { it == k } && n >= max) continue
            val st = f.make("$idx-${f.ob.name.lowercase()}${f.hand?.let { if (it == Hand.RIGHT) "-d" else "-i" } ?: ""}${kinds[k] ?: ""}", f.ob !in used) ?: continue
            if (st.drills.isEmpty()) continue
            if (k !in kinds) n++
            kinds[k] = (kinds[k] ?: 0) + 1
            out += st
        }
        for ((o, _) in kinds.keys) used += o
        // Primero lo de una mano, después lo que pide las dos
        return out.sortedBy { if (it.hand == null) 1 else 0 }
    }

    private fun together(p: PhraseInfo, idx: String, prev: PhraseInfo?): List<TutorStep> {
        val f = p.fromBar; val t = p.toBar; val out = ArrayList<TutorStep>()
        val two = notes(f, t, Hand.RIGHT).isNotEmpty() && notes(f, t, Hand.LEFT).isNotEmpty()
        val ped = wantsPedal(f, t)
        val L = events(notes(f, t, Hand.LEFT))
        val layered = two && L.any { it.notes.size >= 2 } && L.any { it.notes.size == 1 } && L.count { it.notes.size >= 2 } >= 3
        val downBass = L.groupBy { barOf(it.beat) }.values.flatMap { g -> listOf(g.first().notes.first()) }.toHashSet()
        val layer = if (layered) drill("Melodía y bajo", crop(f, t, speed = 0.55) { it.hand == Hand.RIGHT || it in downBass }, ped, bar = f) else null
        val pedTxt = if (ped) " Usa el pedal y cámbialo con cada armonía nueva." else ""
        out += TutorStep("$idx-juntar", if (two) "Juntar las manos" else "Toda la frase",
            if (seen.add("juntar")) (if (layer != null) "No lo juntes todo de golpe. Toca la melodía con solo el primer bajo de cada compás y, cuando salga, añade lo demás." else if (two) "Muy despacio, pensando en qué notas caen a la vez. Son los puntos de apoyo: el resto va entre medias." else "Toca la frase entera sin parar, primero lenta.") +
                " Sube el tempo solo cuando salga limpia." + pedTxt
            else (if (layer != null) "Por capas otra vez: melodía y primer bajo, y después todo." else if (two) "Las dos manos, lento, buscando dónde caen juntas." else "Entera, primero lenta.") + pedTxt, "No subas de velocidad hasta que la anterior salga limpia.",
            listOfNotNull(layer, drill("A la mitad", crop(f, t, speed = 0.5), ped, bar = f), drill("Al 75 %", crop(f, t, speed = 0.75), ped, bar = f), drill("A tempo", crop(f, t), ped, bar = f, timing = true)),
            listOfNotNull(if (layer != null) Technique.CAPAS else null, Technique.ESCALERA, if (ped) Technique.PEDAL else null), f, t)
        if (prev != null && prev.toBar == f - 1) out += TutorStep("$idx-unir", "Unir con la frase anterior",
            (if (seen.add("unir")) "Muchas veces se tropieza justo entre dos frases, porque siempre se para uno ahí. " else "") + "Toca solo el compás ${prev.toBar} y el $f, sin pausa. Después, las dos frases seguidas.", "La mano se prepara para la frase nueva mientras acaba la anterior.",
            listOfNotNull(drill("Solo la unión", crop(prev.toBar, f, speed = 0.6), ped, bar = prev.toBar), drill("Las dos frases", crop(prev.fromBar, t, speed = 0.7), ped, bar = prev.fromBar)), listOf(Technique.UNIONES), prev.toBar, f)
        return out
    }

    /** Los compases que cambian, todos: un ejercicio por cada grupo de compases seguidos (de cuatro como mucho). */
    private fun newBars(diff: List<Int>, speed: Double): List<Drill> {
        val groups = ArrayList<IntRange>()
        for (b in diff) { val g = groups.lastOrNull(); if (g != null && g.last == b - 1 && g.last - g.first < 3) groups[groups.lastIndex] = g.first..b else groups += b..b }
        return groups.mapNotNull { g -> drill(bars(g.first, g.last).replaceFirstChar { it.uppercase() } + ", despacio", crop(g.first, g.last, speed = speed), bar = g.first, goal = true) }
    }

    private fun sig(bar: Int): Set<Triple<Int, Int, Hand>> { val b0 = start(bar); return notes(bar, bar).map { Triple(((it.startBeat - b0) * 12).roundToInt(), it.pitch, it.hand) }.toSet() }

    fun build(): Lesson {
        val ph = a.phrases.ifEmpty { listOf(PhraseInfo(1, total, "A", "nueva", null)) }
        val chapters = ArrayList<Chapter>()
        chapters += intro(ph)
        errorsChapter()?.let { chapters += it }
        for ((i, p) in ph.withIndex()) {
            val prev = ph.getOrNull(i - 1); val idx = "f$i"
            if (notes(p.fromBar, p.toBar).isEmpty()) continue
            val model = p.model?.let { ph.getOrNull(it) }
            val name = "Frase ${i + 1}"; val sub = bars(p.fromBar, p.toBar).replaceFirstChar { it.uppercase() }
            if (p.kind == "igual" && model != null) {
                val diff = (0 until p.toBar - p.fromBar + 1).filter { k -> model.fromBar + k <= model.toBar && sig(p.fromBar + k) != sig(model.fromBar + k) }.map { p.fromBar + it }
                val st = ArrayList<TutorStep>()
                if (diff.isNotEmpty()) st += TutorStep("$idx-cambia", "Casi igual que antes", "Es la misma frase que en los ${bars(model.fromBar, model.toBar)}. Solo cambia algo en ${barList(diff)}. Toca únicamente eso.", "Si dudas de cuál de las dos versiones toca, compáralas seguidas.",
                    newBars(diff, 0.6), listOf(Technique.MUY_LENTO), diff.first(), diff.last())
                st.removeAll { it.drills.isEmpty() }
                st += together(p, idx, prev).filter { it.id.endsWith("unir") }
                if (st.isNotEmpty()) chapters += Chapter(idx, name, "$sub. Ya la sabes: repite los ${bars(model.fromBar, model.toBar)}", st)
                continue
            }
            val st = ArrayList<TutorStep>()
            if (p.kind == "variada" && model != null) {
                val diff = (p.fromBar..p.toBar).filter { b -> val k = model.fromBar + b - p.fromBar; k > model.toBar || sig(b) != sig(k) }
                if (diff.isNotEmpty() && diff.size < p.toBar - p.fromBar + 1) {
                    st += TutorStep("$idx-cambia", "Qué cambia", "Se parece a los ${bars(model.fromBar, model.toBar)}. Lo nuevo está en ${barList(diff)}; el resto ya lo sabes. Escucha las dos versiones y busca la diferencia.", "Sabes decir dónde se separan las dos versiones.",
                        listOfNotNull(drill("Esta vez", crop(p.fromBar, p.toBar), wantsPedal(p.fromBar, p.toBar), listen = true, source = p.fromBar), drill("La anterior", crop(model.fromBar, model.toBar), wantsPedal(p.fromBar, p.toBar), listen = true, source = model.fromBar)) + newBars(diff, 0.55),
                        listOf(Technique.ESCUCHAR, Technique.MUY_LENTO), diff.first(), diff.last())
                    st += obstacles(p, idx, diff.first()..diff.last(), 2)
                } else { st += situate(p, idx); st += obstacles(p, idx) }
            } else {
                if (p.kind == "transportada" && model != null) st += TutorStep("$idx-mueve", "El mismo dibujo en otro sitio", "Es la frase de los ${bars(model.fromBar, model.toBar)}, con el mismo dibujo pero empezando en otra nota. El ritmo y los saltos son los mismos; vigila qué teclas pasan a ser negras.", "Compara los dedos: a veces cambian al cambiar las teclas negras.",
                    listOfNotNull(drill("Ver y escuchar", crop(p.fromBar, p.toBar), wantsPedal(p.fromBar, p.toBar), listen = true, source = p.fromBar), drill("Muy lento", crop(p.fromBar, p.toBar, speed = 0.45), bar = p.fromBar)), listOf(Technique.MUY_LENTO), p.fromBar, p.toBar)
                else st += situate(p, idx)
                st += obstacles(p, idx, max = if (p.kind == "nueva") 4 else 2)
            }
            st += together(p, idx, prev)
            chapters += Chapter(idx, name, sub, st)
        }
        chapters += finish(ph)
        return Lesson(chapters, repeats = ph.mapNotNull { p -> p.model?.takeIf { p.kind == "igual" }?.let { ph.getOrNull(it) }?.let { Repeated(p.fromBar..p.toBar, it.fromBar) } }, extras = memory(ph))
    }

    /** Qué hace cada mano en la frase y de dónde sale. */
    fun situate(p: PhraseInfo, idx: String): List<TutorStep> {
        val f = p.fromBar; val t = p.toBar
        val R = events(notes(f, t, Hand.RIGHT)); val L = events(notes(f, t, Hand.LEFT))
        val melodyLeft = R.isEmpty() || (L.isNotEmpty() && L.all { it.notes.size == 1 } && R.count { it.notes.size >= 3 } * 2 > R.size)
        val scale = key.scale.toSet() + if (key.minor) setOf((key.tonic + 11) % 12, (key.tonic + 9) % 12) else emptySet()
        val odd = notes(f, t).filter { it.pitch.mod(12) !in scale }.map { nm(it.pitch) }.distinct()
        val ped = wantsPedal(f, t)
        val say = listOfNotNull(if (R.isNotEmpty()) describe(Hand.RIGHT, R, !melodyLeft) else null, if (L.isNotEmpty()) describe(Hand.LEFT, L, melodyLeft) else null,
            if (odd.isNotEmpty()) "Cuidado con ${list(odd.take(4))}, que no ${if (odd.size == 1) "es" else "son"} de la tonalidad." else null).joinToString(" ")
        val both = R.isNotEmpty() && L.isNotEmpty()
        return listOf(TutorStep("$idx-manos", if (both) "Qué hace cada mano" else "Cómo es la frase", say, if (both) "Si una mano cuesta más, dale el doble de vueltas." else "Usa siempre los mismos dedos.",
            listOfNotNull(drill("Ver y escuchar", crop(f, t), ped, listen = true, source = f), if (both) drill("Derecha, despacio", crop(f, t, Hand.RIGHT, 0.55), bar = f, goal = true) else null, if (both) drill("Izquierda, despacio", crop(f, t, Hand.LEFT, 0.55), bar = f, goal = true) else null,
                if (!both) drill("Muy lento", crop(f, t, speed = 0.5), bar = f) else null),
            listOfNotNull(Technique.ESCUCHAR, if (both) Technique.MANOS_SEPARADAS else Technique.MUY_LENTO), f, t))
    }

    private fun intro(ph: List<PhraseInfo>): Chapter {
        val known = ph.filter { it.kind == "igual" }.sumOf { it.toBar - it.fromBar + 1 }
        val letters = ph.map { it.label }
        val hard = ph.filter { it.kind != "igual" }.maxByOrNull { p -> find(p).take(3).sumOf { it.weight } }
        val black = key.fifths
        val keyTxt = when { black == 0 -> "Está en ${a.keyName}: casi todo son teclas blancas."
            else -> "Está en ${a.keyName}. Antes de empezar, busca ${if (abs(black) == 1) "su tecla negra" else "sus ${abs(black)} teclas negras"}: ${list((if (black > 0) listOf(6, 1, 8, 3, 10, 5, 0) else listOf(10, 3, 8, 1, 6, 11, 4)).take(abs(black)).map { nm(it) })}." }
        val first = ph.first()
        val st = ArrayList<TutorStep>()
        st += TutorStep("ini-escucha", "Qué vas a tocar", "Escúchala antes de tocar nada y mira las manos. $keyTxt El compás es de ${s.beatsPerMeasureNum}/${s.beatUnit}." +
            (if (s.pickupBeats > 0) " Empieza un poco antes del primer tiempo fuerte: cuenta el compás entero y entra en su sitio." else ""), "Cuando puedas tararear la melodía, sigue.",
            listOfNotNull(drill("La primera frase", crop(first.fromBar, first.toBar), wantsPedal(first.fromBar, first.toBar), listen = true, source = first.fromBar), if (ph.size > 1) drill("La obra entera", crop(1, total), wantsPedal(1, total), listen = true, source = 1) else null), listOf(Technique.ESCUCHAR))
        if (ph.size > 1) st += TutorStep("ini-mapa", "El mapa", "Tiene ${ph.size} frases" + (if (ph.size <= 16) ", con esta forma: ${letters.joinToString(" ")}. Las letras iguales son música que se repite" else "") + ". " +
            (if (known > 0) "De sus $total compases, $known son repetición: te quedan ${total - known} por aprender. " else "") +
            (if (hard != null && find(hard).isNotEmpty()) "Lo más difícil está en los ${bars(hard.fromBar, hard.toBar)}: empieza por ahí si tienes poco tiempo, porque es lo que más días necesita." else "No tiene pasajes especialmente difíciles: el reto es el pulso y el sonido."),
            "Escucha el pasaje difícil para saber a dónde vas.", listOfNotNull(hard?.let { drill("El pasaje difícil", crop(it.fromBar, it.toBar), wantsPedal(it.fromBar, it.toBar), listen = true, source = it.fromBar) }), listOf(Technique.ESCUCHAR), hard?.fromBar, hard?.toBar)
        return Chapter("ini", "Antes de tocar", "Escuchar y conocer la obra", st.filter { it.drills.isNotEmpty() })
    }

    fun errorsChapter(): Chapter? {
        val worst = errors.entries.filter { it.value >= 2 && it.key in 1..total }.sortedByDescending { it.value }.take(3).map { it.key }.sorted()
        if (worst.isEmpty()) return null
        return Chapter("fallos", "Donde tropiezas", "Sale de tus ensayos", worst.mapNotNull { b ->
            val f = maxOf(1, b - 1); val t = minOf(total, b + 1); val o = find(PhraseInfo(b, b, "", "nueva", null)).firstOrNull()?.make?.invoke("x", false)
            TutorStep("fallo-$b", "Compás $b", "Aquí tropiezas a menudo en tus ensayos. " + (o?.say ?: "No hay una dificultad técnica clara: suele ser de lectura o de dedos. Di las notas en voz alta antes de tocarlas y usa siempre los mismos dedos."), "Primero el compás solo; después, con el de antes y el de después.",
                listOfNotNull(drill("Solo ese compás", crop(b, b, speed = 0.5), bar = b)) + o?.drills.orEmpty().take(2) + listOfNotNull(drill("Con sus vecinos", crop(f, t, speed = 0.7), wantsPedal(f, t), bar = f)), listOf(Technique.MUY_LENTO, Technique.UNIONES), f, t) })
    }

    fun finish(ph: List<PhraseInfo>): Chapter {
        val st = ArrayList<TutorStep>(); val ped = wantsPedal(1, total)
        if (ph.size >= 3) {
            val tail = ph.takeLast(2); val tail3 = ph.takeLast(minOf(4, ph.size))
            st += TutorStep("fin-final", "Del final hacia el principio", "Si siempre empiezas por el principio, el final es lo que peor te sabes. Toca la última frase. Luego las dos últimas, y ve añadiendo por delante.", "Que la última frase sea la que mejor te sale.",
                listOfNotNull(drill("La última frase", crop(ph.last().fromBar, ph.last().toBar, speed = 0.8), ped, bar = ph.last().fromBar), drill("Las dos últimas", crop(tail.first().fromBar, total, speed = 0.8), ped, bar = tail.first().fromBar),
                    if (tail3.size > 2) drill("Las ${tail3.size} últimas", crop(tail3.first().fromBar, total, speed = 0.8), ped, bar = tail3.first().fromBar) else null), listOf(Technique.DESDE_EL_FINAL, Technique.UNIONES))
            val hard = ph.filter { it.kind != "igual" }.sortedByDescending { p -> find(p).take(3).sumOf { it.weight } }.take(3).shuffledStable()
            if (hard.size >= 2) st += TutorStep("fin-alterna", "Alternar los pasajes", "No repitas diez veces lo mismo. Toca una vez cada uno de estos pasajes, en otro orden que el de la obra, y vuelve a empezar. Cuesta más, pero así compruebas que te los sabes de verdad.", "Cada pasaje sale bien a la primera, sin calentarlo.",
                hard.mapNotNull { drill("Compases ${it.fromBar} a ${it.toBar}", crop(it.fromBar, it.toBar, speed = 0.85), wantsPedal(it.fromBar, it.toBar), bar = it.fromBar) }, listOf(Technique.ALTERNAR_PASAJES), rotate = true)
        }
        st += TutorStep("fin-tempo", "La obra entera", "Tócala sin parar aunque falles: en un concierto no se vuelve atrás. Empieza al 60 % y sube cuando salga limpia. Si te equivocas, sigue y apunta el compás para ensayarlo después.", "«Al ritmo» no se para: es lo más parecido a un concierto.",
            listOfNotNull(drill("Al 60 %", crop(1, total, speed = 0.6), ped, bar = 1), drill("Al 80 %", crop(1, total, speed = 0.8), ped, bar = 1), drill("A tempo", crop(1, total), ped, bar = 1, timing = true)), listOf(Technique.ESCALERA))
        val ctx = a.sections.firstOrNull { it.title == "Contexto e interpretación" }?.points.orEmpty()
        val who = ctx.take(2).filter { " · " in it.text && "(" in it.text }.map { it.text } ; val character = ctx.firstOrNull { it.text.startsWith("Carácter") }?.text
        st += TutorStep("fin-musica", "Que suene a música", listOfNotNull(who.firstOrNull(), character, "Haz que la melodía mande y que el acompañamiento vaya por debajo. Termina cada frase un poco más suave, como quien acaba de hablar.",
            "El fichero no dice cómo quería los matices el compositor: si tienes la partitura impresa, manda lo que ponga allí.").joinToString(" "), "Grábate y escúchate al día siguiente.",
            listOfNotNull(drill("Escuchar con equilibrio", balanced(crop(1, minOf(total, ph[minOf(1, ph.lastIndex)].toBar))), ped, listen = true, source = 1)), listOf(Technique.VOZ_ARRIBA))
        return Chapter("fin", "La obra completa", "Encadenar, tempo y música", st.filter { it.drills.isNotEmpty() })
    }

    /** «De memoria»: un extra para quien ya conoce la obra (ver [Lesson.extras]). El primero conserva el nombre que tenía como paso, y con él lo ya superado. */
    fun memory(ph: List<PhraseInfo>): List<TutorStep> {
        val ped = wantsPedal(1, total); val st = ArrayList<TutorStep>()
        if (ph.size >= 2) st += TutorStep("fin-memoria", "Empezar en cualquier frase", "Lejos del piano, imagina la primera nota de cada mano en cada frase, con su dedo. Después toca solo el primer compás de cada frase, saltando de una a otra. Si puedes empezar desde cualquiera, un fallo no te hará parar.", "Puedes empezar desde cualquier frase.",
            ph.filter { it.kind != "igual" }.take(6).mapNotNull { drill("Inicio en el compás ${it.fromBar}", crop(it.fromBar, it.fromBar, speed = 0.7), wantsPedal(it.fromBar, it.fromBar), bar = it.fromBar) }, listOf(Technique.MENTAL), rotate = true, memory = true)
        st += TutorStep("memoria-obra", "La obra entera de memoria", "Tócala de principio a fin sin la partitura. Si te quedas en blanco, no vuelvas al principio: sigue desde la frase siguiente. Después mira en la partitura solo el sitio donde te has perdido.", "Sale de principio a fin sin mirar.",
            listOfNotNull(drill("Entera, al 70 %", crop(1, total, speed = 0.7), ped, bar = 1), drill("Entera, a tempo", crop(1, total), ped, bar = 1, timing = true)), listOf(Technique.MENTAL), memory = true)
        return st.filter { it.drills.isNotEmpty() }
    }
    private fun <T> List<T>.shuffledStable(): List<T> = if (size < 3) reversed() else listOf(this[1], this[0], this[2])

    /** Melodía delante y acompañamiento detrás. */
    fun balanced(c: Score): Score {
        val top = events(c.notes.filter { it.hand == Hand.RIGHT }).map { it.notes.last() }.toHashSet()
        if (top.isEmpty() || !c.hasLeftHand) return c
        return c.copy(notes = c.notes.map { it.copy(velocity = if (it in top) 92 else 46) })
    }
}
