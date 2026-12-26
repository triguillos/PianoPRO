package com.pianopro.core.musicxml

import com.pianopro.core.model.Hand
import com.pianopro.core.model.MarkKind
import com.pianopro.core.model.Score
import com.pianopro.core.model.ScoreMark
import com.pianopro.core.model.ScoreNote
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Convierte una [Score] en MusicXML (score-partwise) para dibujarla en pentagrama.
 *
 * Aplica las reglas habituales de grabado musical para que una partitura que viene de un MIDI se lea bien:
 * - Compases y cambios de compás de la pieza; anacrusa.
 * - Cuantización por pulso: elige para cada pulso la rejilla más sencilla que explica las notas
 *   (semicorcheas, tresillos de corchea, fusas o tresillos de semicorchea) y escribe los tresillos como tales.
 * - Notas que empiezan juntas y acaban casi juntas forman un acorde; solo se abre una segunda voz
 *   cuando de verdad hay una nota tenida mientras se mueven otras (máximo dos voces por pentagrama).
 * - Duraciones que muestran el pulso: una nota que empieza a contratiempo se liga al llegar al pulso
 *   y ninguna figura tapa la mitad de un compás de 4/4 (salvo la redonda y la blanca con puntillo desde el principio).
 * - Silencios por pulso y silencio de compás entero.
 * - Barras agrupadas por pulso (en compases simples, las corcheas sueltas de dos en dos pulsos).
 * - Alteraciones escritas según la tonalidad (Fa#, Sol#, Si♭… en Do mayor; no La#, Re♭).
 * - Cambios de clave cuando una mano se va lejos de su pentagrama.
 */
object MusicXmlWriter {
    private const val DIV = 48            // divisiones por negra

    // ---------------------------------------------------------------- modelo interno

    /** Compás: inicio y longitud en ticks, compás escrito y pulsos (posiciones absolutas, incluido el final). */
    private class Bar(val number: Int, val start: Int, val len: Int, val num: Int, val den: Int, val implicit: Boolean) {
        val end get() = start + len
        var beats: IntArray = intArrayOf()
        /** Límites que una figura no debe tapar (mitad del 4/4, del 12/8…). */
        var strong: IntArray = intArrayOf()
        var showTime = false
    }

    /** Celda de cuantización (un pulso) con su rejilla. */
    private class Cell(val start: Int, val len: Int) {
        var grid = 12
        val triplet get() = grid == 16 || grid == 8
        val end get() = start + len
    }

    /** Nota cuantizada; [cont] = continuación ligada de una nota anterior; [tiedOut] = sigue ligada después. */
    private class QNote(val n: ScoreNote, val start: Int, var end: Int, val cont: Boolean = false) { var tiedOut = false }

    private class Chord(val start: Int, var end: Int, val notes: MutableList<QNote>) {
        fun tieIn(p: Int) = notes.any { it.n.pitch == p && it.cont }
        fun tieOut(p: Int) = notes.any { it.n.pitch == p && it.tiedOut }
        var staccato = false
        val pitches get() = notes.map { it.n.pitch }.distinct().sorted()
        val mean get() = notes.map { it.n.pitch }.average()
    }

    private class Unit(
        val pos: Int, val dur: Int, val chord: Chord?, val tieStop: Boolean, val tieStart: Boolean,
        val triplet: Boolean = false, val measureRest: Boolean = false, val forward: Boolean = false,
        val firstPiece: Boolean = false, val lastPiece: Boolean = false,
    ) {
        val beams = arrayOfNulls<String>(3)
        var tuplet: String? = null
    }

    // ---------------------------------------------------------------- entrada

    /**
     * [colors]: color opcional (#RRGGBB) de algunas notas, para marcar aciertos y fallos.
     * [fingers]: dedo (1-5) que se escribe encima/debajo de cada nota; si es null se usa [ScoreNote.finger].
     */
    /**
     * [newSystemAt]: compases (1 = primer compás completo) con los que empieza una línea nueva (ver SystemBreaks);
     * vacío = el dibujo decide según el ancho.
     * [letterColors]: color de la cabeza de nota según su nombre (7 entradas: Do, Re, Mi, Fa, Sol, La, Si; null = negro),
     * para los colores de notas tipo Figurenotes. Las alteradas llevan el color de su nombre (Fa# como Fa).
     * Los colores de [colors] (aciertos y fallos) mandan sobre estos.
     * [arpeggiated]: notas de los acordes que se escriben con el signo de arpegio (los que la mano no abarca).
     */
    fun write(score: Score, colors: Map<ScoreNote, String> = emptyMap(), fingers: Map<ScoreNote, Int>? = null, newSystemAt: Set<Int> = emptySet(),
              letterColors: List<String?>? = null, arpeggiated: Set<ScoreNote> = emptySet()): String {
        val fingerOf: (ScoreNote) -> Int? = if (fingers == null) { n -> n.finger } else { n -> fingers[n] }
        val keyPlan = KeyPlan.of(score)
        fun keyAt(tick: Int) = keyPlan.last { it === keyPlan[0] || tk(it.beat) <= tick }
        val endBeat = score.notes.maxOfOrNull { it.startBeat + it.durationBeats } ?: score.measureLengthBeats
        val bars = buildBars(score, endBeat)
        val cells = buildCells(bars)
        val mainStart = HashMap<ScoreNote, Double>()
        val graces = findGraces(score, mainStart)
        // Ataques que se consideran simultáneos: 3 ticks o 45 ms, lo que sea más
        val msPerTick = score.beatToMs(1.0) / DIV
        val sameOnset = maxOf(3.0, 45.0 / maxOf(1e-3, msPerTick))
        chooseGrids(cells, score.notes.filter { it !in graces }, mainStart, sameOnset)

        val twoStaves = score.hasLeftHand && score.hasRightHand
        val staffNotes: List<List<ScoreNote>> = if (twoStaves)
            listOf(score.notes.filter { it.hand == Hand.RIGHT }, score.notes.filter { it.hand == Hand.LEFT })
        else listOf(score.notes)
        val baseClefs = staffNotes.mapIndexed { i, l ->
            if (twoStaves) (if (i == 0) "G" else "F") else if (l.isEmpty() || l.map { it.pitch }.average() >= 57) "G" else "F"
        }
        // MIDI hecho en un secuenciador (finales de nota en la rejilla): sus silencios son intencionados y se respetan.
        // MIDI tocado a mano: se rellenan los huecos pequeños entre notas para no llenar la partitura de silencios.
        // Se decide por pentagrama: una mano arreglada por la app (en la rejilla) no debe cambiar cómo se lee la otra
        val voicesPerStaff = staffNotes.map { l ->
            val ns = l.filter { it !in graces }
            val sequenced = isSequenced(ns)
            buildVoices(quantize(ns, cells, mainStart, release = !sequenced), bars, legato = !sequenced)
        }
        // Staccato escrito: la nota se dibuja con todo su valor y un punto, no como una nota corta y un silencio
        val staffOf: (ScoreMark) -> Int = { m -> if (twoStaves && m.hand == Hand.LEFT) 1 else 0 }
        for (m in score.marks) if (m.kind == MarkKind.STACCATO) voicesPerStaff[staffOf(m)].forEach { v ->
            val i = v.indexOfFirst { it.start == tk(m.beat) }
            if (i < 0 || v[i].notes.any { it.cont || it.tiedOut }) return@forEach
            v[i].end = minOf(tk(m.endBeat), v.getOrNull(i + 1)?.start ?: Int.MAX_VALUE, bars.first { it.end > v[i].start }.end)
            v[i].staccato = true
        }
        val marksPerStaff = staffNotes.indices.map { si -> StaffMarks(score.marks.filter { staffOf(it) == si }) }
        // Cada nota de adorno se dibuja pequeña delante de la nota a la que lleva
        val graceOf = HashMap<Chord, MutableList<ScoreNote>>()
        staffNotes.forEachIndexed { si, l ->
            val chords = voicesPerStaff[si].flatten().sortedBy { it.start }
            for (g in l.filter { it in graces }.sortedBy { it.startBeat }) {
                val t = g.startBeat * DIV
                val target = chords.firstOrNull { it.start >= t - 6 && it.notes.none { q -> q.cont } } ?: chords.lastOrNull() ?: continue
                graceOf.getOrPut(target) { mutableListOf() } += g
            }
        }
        // Un acorde repartido en dos voces lleva un solo signo, en la voz con más notas; la partitura lo dibuja de la nota más
        // grave a la más aguda del pentagrama (ArpeggiosGoAcrossVoices, en osmd/index.html y print.html)
        val arpeggioOn = java.util.Collections.newSetFromMap(java.util.IdentityHashMap<Chord, Boolean>())
        if (arpeggiated.isNotEmpty()) for (voices in voicesPerStaff)
            voices.flatten().filter { c -> c.notes.any { !it.cont && it.n in arpeggiated } }.groupBy { it.start }.values
                .filter { cs -> cs.sumOf { it.pitches.size } > 1 }.forEach { cs -> arpeggioOn += cs.maxBy { it.pitches.size } }
        val clefsPerStaff = staffNotes.indices.map { si -> clefPlan(voicesPerStaff[si], bars, baseClefs[si]) }

        val sb = StringBuilder()
        sb.append("""<?xml version="1.0" encoding="UTF-8"?>
<score-partwise version="3.1"><work><work-title>${esc(score.title)}</work-title></work>
<part-list><score-part id="P1"><part-name>Piano</part-name></score-part></part-list><part id="P1">""")
        val harmonyAt = score.chords.groupBy({ tk(it.beat) }, { it.text })
        bars.forEachIndexed { mi, bar ->
            val key = keyAt(bar.start)
            val newKey = mi == 0 || keyAt(bars[mi - 1].start).fifths != key.fifths
            // Cifrado de este compás (posición dentro del compás -> acordes); se escribe delante de la nota que empieza ahí
            val harm = harmonyAt.filterKeys { it >= bar.start && it < bar.end }.mapKeys { it.key - bar.start }.toMutableMap()
            sb.append("<measure number=\"${bar.number + score.firstBar - 1}\"${if (bar.implicit) " implicit=\"yes\"" else ""}>")
            if (mi > 0 && bar.number in newSystemAt) sb.append("<print new-system=\"yes\"/>")
            val clefChanges = staffNotes.indices.filter { si -> mi == 0 || clefsPerStaff[si][mi] != clefsPerStaff[si][mi - 1] }
            if (newKey || bar.showTime || clefChanges.isNotEmpty()) {
                sb.append("<attributes>")
                if (mi == 0) sb.append("<divisions>$DIV</divisions>")
                if (newKey) sb.append("<key><fifths>${key.fifths}</fifths>${if (key.minor) "<mode>minor</mode>" else ""}</key>")
                if (mi == 0 || bar.showTime) sb.append("<time><beats>${bar.num}</beats><beat-type>${bar.den}</beat-type></time>")
                if (mi == 0 && staffNotes.size == 2) sb.append("<staves>2</staves>")
                for (si in clefChanges) {
                    val c = clefsPerStaff[si][mi]
                    sb.append("<clef number=\"${si + 1}\"><sign>$c</sign><line>${if (c == "G") 2 else 4}</line></clef>")
                }
                sb.append("</attributes>")
            }
            if (mi == 0) sb.append("<direction placement=\"above\"><direction-type><metronome><beat-unit>quarter</beat-unit><per-minute>${score.baseTempo.roundToInt()}</per-minute></metronome></direction-type><sound tempo=\"${score.baseTempo.roundToInt()}\"/></direction>")
            var first = true
            voicesPerStaff.forEachIndexed { si, voices ->
                // ¿Hay segunda voz en este compás? Entonces plicas arriba (voz 1) y abajo (voz 2).
                val active = voices.map { v -> v.any { it.start < bar.end && it.end > bar.start } }
                val multi = active.count { it } > 1
                // La voz que va por encima en este compás lleva las plicas hacia arriba
                val meanIn = voices.map { v -> v.filter { it.start < bar.end && it.end > bar.start }.flatMap { it.pitches }.average() }
                val upper = if (multi && meanIn.size > 1 && meanIn[1] > meanIn[0]) 1 else 0
                voices.forEachIndexed { vi, voice ->
                    if (vi > 0 && !active[vi]) return@forEachIndexed
                    if (!first) sb.append("<backup><duration>${bar.len}</duration></backup>")
                    first = false
                    val units = layoutVoice(voice, bar, cells, fill = vi == 0)
                    computeBeams(units, bar)
                    writeUnits(sb, units, staff = si + 1, staves = staffNotes.size, voiceNo = vi + 1 + si * 4, fifths = key.fifths,
                        stem = if (!multi) null else if (vi == upper) "up" else "down",
                        fingerAbove = if (staffNotes.size == 2) si == 0 else staffNotes[si].firstOrNull()?.hand != Hand.LEFT,
                        colors = colors, fingerOf = fingerOf, graceOf = graceOf, letterColors = letterColors,
                        harmonies = if (vi == 0) harm else null, marks = if (vi == 0) marksPerStaff[si] else null, barStart = bar.start, arpeggioOn = arpeggioOn)
                }
            }
            if (mi == bars.lastIndex) sb.append("<barline location=\"right\"><bar-style>light-heavy</bar-style></barline>")
            sb.append("</measure>")
        }
        sb.append("</part></score-partwise>")
        return sb.toString()
    }

    /**
     * Notas de adorno: muy cortas (menos de una fusa y de 90 ms) y pegadas a otra nota más larga de la misma mano
     * que empieza justo después. Se tocan igual, pero se dibujan como acciacaturas para no llenar el compás de fusas.
     */
    private fun findGraces(score: Score, mainStart: MutableMap<ScoreNote, Double>): Set<ScoreNote> {
        val out = HashSet<ScoreNote>()
        val byHand = score.notes.groupBy { it.hand }
        for ((_, l) in byHand) {
            val sorted = l.sortedBy { it.startBeat }
            for ((i, n) in sorted.withIndex()) {
                val ms = score.beatToMs(n.startBeat + n.durationBeats) - score.beatToMs(n.startBeat)
                if (n.durationBeats > 0.11 || ms > 90) continue
                // Algo que empieza justo después (o casi a la vez) y dura bastante más
                var k = i + 1
                var main: ScoreNote? = null
                while (k < sorted.size && sorted[k].startBeat <= n.startBeat + n.durationBeats + 0.04) {
                    val m = sorted[k]
                    // La principal empieza después del adorno (lo que suena a la vez que el adorno es otra cosa)
                    if (m.startBeat > n.startBeat + n.durationBeats * 0.4 && m.pitch != n.pitch && m.durationBeats >= 3 * n.durationBeats) { main = m; break }
                    k++
                }
                if (main != null) {
                    out += n
                    // La nota principal "empieza" donde el adorno (el adorno le roba el tiempo)
                    mainStart[main] = minOf(mainStart[main] ?: main.startBeat, n.startBeat)
                }
            }
        }
        return out
    }

    // ---------------------------------------------------------------- compases y pulsos

    private fun tk(beat: Double): Int = (beat * DIV).roundToInt()

    private fun buildBars(score: Score, endBeat: Double): List<Bar> {
        val out = mutableListOf<Bar>()
        val meters = score.meters.sortedBy { it.beat }
        fun meterAt(beat: Double): Pair<Int, Int> =
            meters.lastOrNull { it.beat <= beat + 1e-6 }?.let { it.num to it.den } ?: (score.beatsPerMeasureNum to score.beatUnit)
        val endTick = maxOf(tk(endBeat), 1)
        var bar = if (score.pickupBeats > 1e-6) 0 else 1
        var last: Pair<Int, Int>? = null
        while (out.size < 20000) {
            val s = tk(score.measureStart(bar))
            if (s >= endTick && out.isNotEmpty()) break
            val e = tk(score.measureStart(bar + 1))
            val meter = meterAt(score.measureStart(maxOf(1, bar)))
            val (n, d) = meter
            val nominal = n * 4 * DIV / d
            val len = if (e > s) e - s else nominal
            val b = Bar(bar, s, len, n, d, implicit = bar == 0)
            b.showTime = last != null && last != meter
            last = meter
            setBeats(b, nominal, alignEnd = bar == 0)
            out += b
            bar++
        }
        return out
    }

    /** Pulsos del compás según su tipo (simple, compuesto o irregular). */
    private fun setBeats(b: Bar, nominal: Int, alignEnd: Boolean) {
        val unit = 4 * DIV / b.den
        val pattern = mutableListOf<Int>() // longitudes de los pulsos del compás completo
        val compound = b.num % 3 == 0 && b.num > 3 && b.den >= 8
        when {
            compound -> repeat(b.num / 3) { pattern += 3 * unit }
            b.den >= 8 && b.num == 3 -> pattern += 3 * unit
            b.den >= 8 -> {
                // Irregulares: corcheas de dos en dos (5/8 = 2+3), semicorcheas de cuatro en cuatro (19/16 = 4+4+4+4+3)
                val g = if (b.den == 8) 2 else if (b.den == 16) 4 else 8
                var left = b.num
                while (left > 0) {
                    val take = if (left == g + 1 && g == 2) 3 else minOf(g, left)
                    pattern += take * unit; left -= take
                }
            }
            else -> {
                // Simple: pulsos de negra (en 2/2 y x/2 también, para agrupar como en 4/4)
                var left = nominal
                while (left > 0) { val t = minOf(DIV, left); pattern += t; left -= t }
            }
        }
        val starts = mutableListOf<Int>(); var acc = 0
        for (p in pattern) { starts += acc; acc += p }
        val offset = if (alignEnd) nominal - b.len else 0
        val beats = starts.map { it - offset }.filter { it in 0 until b.len }.toMutableList()
        if (beats.isEmpty() || beats[0] != 0) beats.add(0, 0)
        b.beats = (beats.map { b.start + it } + b.end).toIntArray()
        // Mitad de compás que no se debe tapar: 4/4, 4/2, 12/8, 12/16
        val strong = mutableListOf<Int>()
        if ((b.num == 4 && b.den <= 4) || (b.num == 12 && b.den >= 8)) {
            val half = nominal / 2 - offset
            if (half in 1 until b.len) strong += b.start + half
        }
        b.strong = strong.toIntArray()
    }

    private fun buildCells(bars: List<Bar>): List<Cell> {
        val out = mutableListOf<Cell>()
        for (b in bars) for (i in 0 until b.beats.size - 1) {
            val s = b.beats[i]; val e = b.beats[i + 1]
            out += Cell(s, e - s)
        }
        return out
    }

    private fun cellAt(cells: List<Cell>, t: Double): Cell {
        var lo = 0; var hi = cells.lastIndex; var k = 0
        while (lo <= hi) { val m = (lo + hi) ushr 1; if (cells[m].start <= t) { k = m; lo = m + 1 } else hi = m - 1 }
        return cells[k]
    }

    // ---------------------------------------------------------------- cuantización

    /** Elige para cada pulso la rejilla más sencilla que explica los ataques que caen en él. */
    private fun chooseGrids(cells: List<Cell>, notes: List<ScoreNote>, mainStart: Map<ScoreNote, Double>, sameOnset: Double) {
        val onsets = notes.map { (mainStart[it] ?: it.startBeat) * DIV }.sorted()
        val byCell = HashMap<Cell, MutableList<Double>>()
        for (t in onsets) byCell.getOrPut(cellAt(cells, t + 3.0)) { mutableListOf() } += t
        for (c in cells) {
            val list = byCell[c]
            val cands = candidateGrids(c.len)
            if (list.isNullOrEmpty()) { c.grid = cands.first().first; continue }
            // Ataques distintos (los de un acorde tocado a mano se juntan)
            val distinct = mutableListOf<Double>()
            for (t in list.sorted()) if (distinct.isEmpty() || t - distinct.last() > sameOnset) distinct += t
            var best = cands.first().first; var bestCost = Double.MAX_VALUE
            for ((g, penalty) in cands) {
                var err = 0.0
                val used = HashSet<Int>()
                var collisions = 0
                for (t in distinct) {
                    val rel = t - c.start
                    val q = (rel / g).roundToInt() * g
                    err += abs(rel - q)
                    if (!used.add(q)) collisions++
                }
                val cost = err + collisions * 40.0 + penalty * distinct.size
                if (cost < bestCost - 1e-9) { bestCost = cost; best = g }
            }
            c.grid = best
        }
    }

    /** Rejillas posibles (ticks) y su "complejidad" para un pulso de [len] ticks. */
    private fun candidateGrids(len: Int): List<Pair<Int, Double>> = when {
        len == DIV -> listOf(12 to 0.0, 16 to 1.6, 6 to 2.2, 8 to 3.0)
        len % 12 == 0 -> listOf(12 to 0.0, 6 to 2.2)
        len % 6 == 0 -> listOf(6 to 0.0)
        else -> listOf(maxOf(1, len) to 0.0)
    }

    private fun quantize(notes: List<ScoreNote>, cells: List<Cell>, mainStart: Map<ScoreNote, Double>, release: Boolean = false): List<QNote> {
        val onsets = notes.map { (mainStart[it] ?: it.startBeat) * DIV }.sorted().toDoubleArray()
        return notes.map { n -> quantizeOne(n, cells, mainStart, onsets, release) }
    }

    /**
     * En un MIDI tocado a mano las notas se sueltan un poco antes de tiempo (una blanca con puntillo dura 2,85 pulsos).
     * Con [release], una nota de un pulso o más que acaba poco antes del final de un pulso se alarga hasta él,
     * salvo que otra nota del pentagrama empiece antes: así no aparecen ligaduras con semicorcheas y silencios raros.
     * En los exactos ([release] = false) pasa lo mismo con la última nota de una ligadura, que MuseScore acorta una semicorchea
     * (3,75 pulsos en vez de 4): también se escribe entera si después no suena nada.
     */
    private fun quantizeOne(n: ScoreNote, cells: List<Cell>, mainStart: Map<ScoreNote, Double>, onsets: DoubleArray, release: Boolean): QNote {
        val s0 = (mainStart[n] ?: n.startBeat) * DIV
        val cs = cellAt(cells, s0 + 3.0)
        val s = cs.start + ((s0 - cs.start) / cs.grid).roundToInt() * cs.grid
        var e0 = (n.startBeat + n.durationBeats) * DIV
        if (n.durationBeats >= if (release) 0.75 else 1.0) {
            val c = cellAt(cells, e0 - 1.0)
            val boundary = (c.start + c.len).toDouble()
            val tol = if (release) (0.06 * n.durationBeats + 0.03) * DIV else 0.26 * DIV
            val nextOnset = onsets.firstOrNull { it > e0 - 1.0 } ?: Double.MAX_VALUE
            if (boundary > e0 && boundary - e0 <= tol && nextOnset >= boundary - 1.0) e0 = boundary
        }
        val ce = cellAt(cells, e0 + 3.0)
        var e = ce.start + ((e0 - ce.start) / ce.grid).roundToInt() * ce.grid
        if (e <= s) e = s + cellAt(cells, s.toDouble()).grid
        return QNote(n, s, e)
    }

    // ---------------------------------------------------------------- acordes y voces

    /** ¿Las notas empiezan y acaban en una rejilla de semicorchea / tresillo (con un margen mínimo)? */
    private fun isSequenced(notes: List<ScoreNote>): Boolean {
        if (notes.size < 8) return false
        fun near(t: Double) = listOf(12.0, 16.0).any { g -> val r = (t / g) - Math.floor(t / g); r < 0.05 || r > 0.95 }
        val ok = notes.count { near(it.startBeat * DIV) && near((it.startBeat + it.durationBeats) * DIV) }
        return ok >= notes.size * 0.8
    }

    private fun buildVoices(qs: List<QNote>, bars: List<Bar>, legato: Boolean = true): List<List<Chord>> {
        if (qs.isEmpty()) return listOf(emptyList())
        // 1) Acordes: mismo ataque y final parecido.
        //    Si unas notas del acorde duran un poco más que otras, se escribe el acorde con la duración corta
        //    y lo que sobra como continuación ligada (se une a lo que suene después en vez de abrir otra voz).
        val chords = mutableListOf<Chord>()
        val pending = java.util.TreeMap<Int, MutableList<QNote>>()
        for (q in qs) pending.getOrPut(q.start) { mutableListOf() } += q
        while (pending.isNotEmpty()) {
            val (start, group) = pending.pollFirstEntry()
            var cur: Chord? = null
            for (q in group.sortedBy { it.end }) {
                val c = cur
                if (c != null && q.end - c.end <= maxOf(12, (c.end - start) / 3)) { c.notes += q; c.end = maxOf(c.end, q.end); continue }
                if (c != null && q.end - c.end <= minOf(DIV, (c.end - start) / 2)) {
                    // Parte común en el acorde y el resto ligado
                    val head = QNote(q.n, start, c.end, q.cont).also { it.tiedOut = true }
                    c.notes += head
                    pending.getOrPut(c.end) { mutableListOf() } += QNote(q.n, c.end, q.end, cont = true).also { it.tiedOut = q.tiedOut }
                    continue
                }
                cur = Chord(start, q.end, mutableListOf(q)).also { chords += it }
            }
        }
        // Con el mismo ataque, el más largo primero: la nota tenida queda en su propia voz
        chords.sortWith(compareBy<Chord>({ it.start }, { -it.end }))

        // 2) Voces (máx. 2)
        val voices = mutableListOf<MutableList<Chord>>()
        for (c in chords) {
            val free = voices.filter { it.last().end <= c.start }
            val v: MutableList<Chord>? = when {
                free.isNotEmpty() -> free.minByOrNull { abs(it.last().mean - c.mean) + voices.indexOf(it) * 0.01 }
                else -> {
                    // Solapes pequeños (legato al tocar): se recorta la nota anterior
                    val trunc = voices.filter { val l = it.last(); l.start < c.start && l.end - c.start <= maxOf(12, (l.end - l.start) / 3) }
                    trunc.minByOrNull { abs(it.last().mean - c.mean) }?.also { it.last().end = c.start }
                }
            }
            when {
                v != null -> v += c
                voices.size < 2 -> voices += mutableListOf(c)
                else -> {
                    // Tercera capa: se mete en la voz más cercana (uniéndola al acorde o recortando la anterior)
                    val w = voices.minBy { abs(it.last().mean - c.mean) }
                    val l = w.last()
                    if (l.start == c.start) { l.notes += c.notes; l.end = minOf(l.end, c.end) }
                    else { l.end = c.start; w += c }
                }
            }
        }
        // 3) La voz 1 es la de arriba
        voices.sortByDescending { v -> v.sumOf { it.mean * (it.end - it.start) } / maxOf(1, v.sumOf { it.end - it.start }) }
        // 4) Lo que en la voz 2 no coincide con nada de la voz 1 pasa a la voz 1
        if (voices.size == 2) {
            val v1 = voices[0]; val v2 = voices[1]
            val moved = v2.filter { c -> v1.none { it.start < c.end && it.end > c.start } }
            if (moved.isNotEmpty()) {
                v2.removeAll(moved.toSet())
                val keep = mutableListOf<Chord>()
                for (c in moved.sortedBy { it.start }) {
                    if (keep.isNotEmpty() && keep.last().end > c.start) v2 += c else keep += c
                }
                v1 += keep; v1.sortBy { it.start }; v2.sortBy { it.start }
                if (v2.isEmpty()) voices.removeAt(1)
            }
        }
        // 5) Legato de presentación: rellena huecos pequeños (notas soltadas un poco antes).
        //    Los silencios de verdad (de una corchea, o de al menos la mitad de la nota) se respetan.
        for (v in voices) for (i in 0 until v.size - 1) {
            val c = v[i]
            val gap = v[i + 1].start - c.end
            val len = c.end - c.start
            if (legato && gap in 1 until minOf(24, len / 2 + 1)) c.end += gap
            else if (gap in 1..12 && len * 2 <= v[i + 1].start - c.start && c.notes.none { it.tiedOut || it.cont }) {
                // Corchea picada: se escribe corchea con punto de staccato, no semicorchea + silencio
                c.end += gap; c.staccato = true
            }
        }
        // La última nota de cada voz llega hasta el final del compás si le falta poco
        if (legato) for (v in voices) v.lastOrNull()?.let { c ->
            val bar = bars.lastOrNull { it.start < c.end } ?: return@let
            if (bar.end - c.end in 1 until DIV && c.end > bar.start) c.end = bar.end
        }
        return voices
    }

    // ---------------------------------------------------------------- claves

    /**
     * Clave de cada compás: la que necesita menos líneas adicionales, con un coste por cada cambio de clave
     * (para que un pasaje corto se lea con unas líneas adicionales en vez de cambiar de clave cada poco).
     */
    private fun clefPlan(voices: List<List<Chord>>, bars: List<Bar>, base: String): List<String> {
        val chords = voices.flatten()
        val clefs = listOf("G", "F")
        fun ledger(p: Int, clef: String): Double {
            val (lo, hi) = if (clef == "G") 64 to 77 else 43 to 57
            return when { p > hi -> (p - hi) / 3.5; p < lo -> (lo - p) / 3.5; else -> 0.0 }
        }
        val cost = bars.map { b ->
            val ps = chords.filter { it.start >= b.start && it.start < b.end }.flatMap { it.pitches }
            DoubleArray(2) { ci -> ps.sumOf { ledger(it, clefs[ci]) } + if (clefs[ci] != base) 0.5 else 0.0 }
        }
        val switch = 8.0
        val n = bars.size
        if (n == 0) return emptyList()
        val dp = Array(n) { DoubleArray(2) }
        val from = Array(n) { IntArray(2) }
        for (ci in 0..1) dp[0][ci] = cost[0][ci] + if (clefs[ci] != base) switch else 0.0
        for (i in 1 until n) for (ci in 0..1) {
            val stay = dp[i - 1][ci]; val change = dp[i - 1][1 - ci] + switch
            if (stay <= change) { dp[i][ci] = stay + cost[i][ci]; from[i][ci] = ci } else { dp[i][ci] = change + cost[i][ci]; from[i][ci] = 1 - ci }
        }
        val out = MutableList(n) { base }
        var c = if (dp[n - 1][0] <= dp[n - 1][1]) 0 else 1
        for (i in n - 1 downTo 0) { out[i] = clefs[c]; c = from[i][c] }
        return out
    }

    // ---------------------------------------------------------------- figuras

    private val DUPLE = intArrayOf(192, 144, 96, 72, 48, 36, 24, 18, 12, 9, 6, 3)
    private val TRIPLE = intArrayOf(32, 16, 8, 4)

    /** Reparte una voz en figuras dentro del compás. */
    private fun layoutVoice(voice: List<Chord>, bar: Bar, cells: List<Cell>, fill: Boolean): List<Unit> {
        val units = mutableListOf<Unit>()
        var cursor = bar.start
        val inBar = voice.filter { it.end > bar.start && it.start < bar.end }
        if (inBar.isEmpty()) {
            if (fill) units += Unit(0, bar.len, null, false, false, measureRest = true)
            return units
        }
        fun gap(to: Int) {
            if (to <= cursor) return
            if (fill) for ((p, d, tr) in pieces(cursor, to, bar, cells, rest = true)) units += Unit(p - bar.start, d, null, false, false, triplet = tr)
            else units += Unit(cursor - bar.start, to - cursor, null, false, false, forward = true)
            cursor = to
        }
        for (c in inBar) {
            val s = maxOf(c.start, bar.start); val e = minOf(c.end, bar.end)
            if (e <= s || s < cursor) continue
            gap(s)
            val ps = pieces(s, e, bar, cells, rest = false)
            ps.forEachIndexed { pi, (p, d, tr) ->
                units += Unit(p - bar.start, d, c, tieStop = c.start < bar.start || pi > 0, tieStart = c.end > bar.end || pi < ps.lastIndex, triplet = tr,
                    firstPiece = c.start >= bar.start && pi == 0, lastPiece = c.end <= bar.end && pi == ps.lastIndex)
            }
            cursor = e
        }
        gap(bar.end)
        // Tresillos: marca de principio y final en cada pulso de tresillo
        var i = 0
        while (i < units.size) {
            if (!units[i].triplet) { i++; continue }
            val cell = cellAt(cells, (units[i].pos + bar.start).toDouble())
            var j = i
            while (j + 1 < units.size && units[j + 1].triplet && units[j + 1].pos + bar.start < cell.end) j++
            units[i].tuplet = if (j == i) "single" else "start"
            if (j > i) units[j].tuplet = "stop"
            i = j + 1
        }
        return units
    }

    /**
     * Divide [s, e) en figuras escribibles:
     * dentro de un pulso, la figura más larga que quepa; una figura solo pasa de un pulso a otro si empieza en pulso
     * (en silencios, solo silencios sin puntillo que acaban en pulso) y no tapa la mitad del compás.
     */
    private fun pieces(s: Int, e: Int, bar: Bar, cells: List<Cell>, rest: Boolean): List<Triple<Int, Int, Boolean>> {
        val out = mutableListOf<Triple<Int, Int, Boolean>>()
        var cur = s
        var guard = 0
        while (cur < e && guard++ < 400) {
            val cell = cellAt(cells, cur.toDouble())
            if (cell.triplet) {
                val lim = minOf(e, cell.end) - cur
                val v = TRIPLE.firstOrNull { it <= lim && (cur - cell.start) % it == 0 } ?: TRIPLE.firstOrNull { it <= lim } ?: lim
                out += Triple(cur, v, true); cur += v; continue
            }
            val onBeat = bar.beats.contains(cur)
            var chosen = 0
            for (v in DUPLE) {
                if (cur + v > e) continue
                val end = cur + v
                if (end <= cell.end) { chosen = v; break }
                // Cruza pulsos
                if (!onBeat) continue
                if (cur != bar.start && bar.strong.any { it in (cur + 1) until end }) continue
                if (cellsBetween(cells, cur, end).any { it.triplet }) continue
                val endsOnBeat = bar.beats.contains(end)
                if (rest && (v == 144 || v == 72 || v == 36 || !endsOnBeat)) continue
                // Figura con puntillo que acaba a mitad de pulso: solo desde el principio o la mitad del compás
                if (!endsOnBeat && cur != bar.start && !bar.strong.contains(cur) && v > DIV) continue
                chosen = v; break
            }
            if (chosen == 0) chosen = minOf(e, cell.end) - cur
            out += Triple(cur, chosen, false); cur += chosen
        }
        return out
    }

    private fun cellsBetween(cells: List<Cell>, s: Int, e: Int) = cells.filter { it.start < e && it.end > s }

    // ---------------------------------------------------------------- barras

    private fun typeOf(u: Unit): Pair<String, Int>? {
        if (u.triplet) return when (u.dur) { 32 -> "quarter" to 0; 16 -> "eighth" to 0; 8 -> "16th" to 0; 4 -> "32nd" to 0; else -> null }
        return when (u.dur) {
            384 -> "breve" to 0; 288 -> "whole" to 1; 192 -> "whole" to 0; 144 -> "half" to 1; 96 -> "half" to 0
            72 -> "quarter" to 1; 48 -> "quarter" to 0; 36 -> "eighth" to 1; 24 -> "eighth" to 0
            18 -> "16th" to 1; 12 -> "16th" to 0; 9 -> "32nd" to 1; 6 -> "32nd" to 0; 3 -> "64th" to 0
            else -> null
        }
    }

    private fun beamLevel(u: Unit): Int = when (typeOf(u)?.first) { "eighth" -> 1; "16th" -> 2; "32nd" -> 3; "64th" -> 3; else -> 0 }

    /** Barras por pulso; en compases simples las corcheas solas se agrupan de dos en dos pulsos (sin tapar la mitad del 4/4). */
    private fun computeBeams(units: List<Unit>, bar: Bar) {
        val notes = units.filter { !it.forward }
        fun beatIdx(u: Unit): Int { val p = u.pos + bar.start; var k = 0; for (i in 0 until bar.beats.size - 1) if (bar.beats[i] <= p) k = i; return k }
        val groupOf = IntArray(notes.size) { beatIdx(notes[it]) }
        if (bar.den <= 4) {
            val beatCount = bar.beats.size - 1
            var b = 0
            while (b + 1 < beatCount) {
                val inPair = notes.indices.filter { groupOf[it] == b || groupOf[it] == b + 1 }
                val crossesStrong = bar.strong.contains(bar.beats[b + 1])
                val ok = !crossesStrong && inPair.size == 4 &&
                    inPair.all { notes[it].chord != null && notes[it].dur == 24 && !notes[it].triplet } &&
                    notes[inPair[0]].pos + bar.start == bar.beats[b] && bar.beats[b + 2] - bar.beats[b] == 2 * DIV
                if (ok) { for (k in inPair) groupOf[k] = b; b += 2 } else b += 1
            }
        }
        var i = 0
        while (i < notes.size) {
            if (notes[i].chord == null || beamLevel(notes[i]) == 0) { i++; continue }
            var j = i
            while (j + 1 < notes.size && notes[j + 1].chord != null && beamLevel(notes[j + 1]) > 0 && groupOf[j + 1] == groupOf[i]) j++
            if (j > i) {
                for (lvl in 1..3) {
                    var a = i
                    while (a <= j) {
                        if (beamLevel(notes[a]) < lvl) { a++; continue }
                        var b = a
                        while (b + 1 <= j && beamLevel(notes[b + 1]) >= lvl) b++
                        if (b > a) for (k in a..b) notes[k].beams[lvl - 1] = when (k) { a -> "begin"; b -> "end"; else -> "continue" }
                        else if (lvl > 1) notes[a].beams[lvl - 1] = if (a == i) "forward hook" else "backward hook"
                        a = b + 1
                    }
                }
            }
            i = j + 1
        }
    }

    // ---------------------------------------------------------------- escritura

    /** Cifrado americano («C», «Am7», «F#sus4», «Bbmaj7»…) como elemento <harmony> de MusicXML. */
    private fun harmonyXml(text: String): String? {
        val m = Regex("^([A-G])([#b]?)(.*)$").find(text.trim()) ?: return null
        val alter = when (m.groupValues[2]) { "#" -> "<root-alter>1</root-alter>"; "b" -> "<root-alter>-1</root-alter>"; else -> "" }
        val suf = m.groupValues[3]
        val kind = when (suf) {
            "" -> "major"; "m" -> "minor"; "7" -> "dominant"; "maj7" -> "major-seventh"; "m7" -> "minor-seventh"
            "sus2" -> "suspended-second"; "sus4" -> "suspended-fourth"; "dim" -> "diminished"; "dim7" -> "diminished-seventh"
            "6" -> "major-sixth"; "m6" -> "minor-sixth"; "aug" -> "augmented"; "9" -> "dominant-ninth"
            else -> "major"
        }
        return "<harmony><root><root-step>${m.groupValues[1]}</root-step>$alter</root><kind text=\"${esc(suf)}\">$kind</kind></harmony>"
    }

    private fun writeUnits(
        sb: StringBuilder, units: List<Unit>, staff: Int, staves: Int, voiceNo: Int, fifths: Int, stem: String?,
        fingerAbove: Boolean, colors: Map<ScoreNote, String>, fingerOf: (ScoreNote) -> Int?,
        graceOf: Map<Chord, List<ScoreNote>> = emptyMap(), letterColors: List<String?>? = null,
        harmonies: MutableMap<Int, List<String>>? = null, marks: StaffMarks? = null, barStart: Int = 0, arpeggioOn: Set<Chord> = emptySet(),
    ) {
        // Color por nombre de nota (solo la cabeza; la plica sigue negra)
        fun letterColor(p: Int): String? = letterColors?.getOrNull(LETTERS.indexOf(spell(p, fifths).first))
        val staffTag = if (staves > 1) "<staff>$staff</staff>" else ""
        val tm = "<time-modification><actual-notes>3</actual-notes><normal-notes>2</normal-notes></time-modification>"
        fun closeWedge(u: Unit) {
            val t = barStart + u.pos
            if (marks != null && marks.closesWedge(t, t + u.dur)) sb.append("<direction placement=\"below\"><direction-type><wedge type=\"stop\"/></direction-type>$staffTag</direction>")
        }
        for ((ui, u) in units.withIndex()) {
            harmonies?.remove(u.pos)?.forEach { h -> harmonyXml(h)?.let { sb.append(it) } }
            if (u.forward) { sb.append("<forward><duration>${u.dur}</duration><voice>$voiceNo</voice>$staffTag</forward>"); closeWedge(u); continue }
            val type = typeOf(u)
            val typeXml = when {
                u.measureRest -> ""
                type == null -> "<type>16th</type>"
                else -> "<type>${type.first}</type>" + "<dot/>".repeat(type.second)
            } + if (u.triplet) tm else ""
            val tupletXml = when (u.tuplet) {
                "start" -> {
                    // Sin corchete si todo el tresillo va unido por una barra
                    val group = units.drop(ui).takeWhile { it.triplet }.let { g -> g.take(g.indexOfFirst { it.tuplet == "stop" } + 1) }
                    val beamed = group.isNotEmpty() && group.all { it.chord != null && it.beams[0] != null }
                    "<tuplet type=\"start\" bracket=\"${if (beamed) "no" else "yes"}\"/>"
                }
                "stop" -> "<tuplet type=\"stop\"/>"
                "single" -> "<tuplet type=\"start\" bracket=\"yes\"/><tuplet type=\"stop\"/>"
                else -> ""
            }
            val c = u.chord
            if (c == null) {
                sb.append("<note><rest${if (u.measureRest) " measure=\"yes\"" else ""}/><duration>${u.dur}</duration><voice>$voiceNo</voice>$typeXml$staffTag")
                if (tupletXml.isNotEmpty()) sb.append("<notations>$tupletXml</notations>")
                sb.append("</note>")
                closeWedge(u)
                continue
            }
            val at = barStart + u.pos
            val opens = if (u.firstPiece) marks?.opening(at).orEmpty() else emptyList()
            for (m in opens) marks?.direction(m)?.let { sb.append("<direction placement=\"below\"><direction-type>$it</direction-type>$staffTag</direction>") }
            val slurs = buildString {
                if (u.firstPiece && marks != null) {
                    if (marks.endsSlur(at)) append("<slur type=\"stop\" number=\"1\"/>")
                    if (opens.any { it.kind == MarkKind.LIGADURA }) append("<slur type=\"start\" number=\"1\"/>")
                }
            }
            if (u.firstPiece) graceOf[c]?.let { gs ->
                // Notas de adorno (acciacaturas): sin duración, antes de la nota principal
                val starts = gs.groupBy { Math.round(it.startBeat * 192) }.toSortedMap().values
                for (g in starts) {
                    g.map { it.pitch }.distinct().sorted().forEachIndexed { gi, p ->
                        val gn = g.first { it.pitch == p }
                        val col = colors[gn]
                        sb.append(if (col != null) "<note color=\"$col\">" else "<note>")
                        sb.append("<grace slash=\"${if (starts.size == 1) "yes" else "no"}\"/>")
                        if (gi > 0) sb.append("<chord/>")
                        sb.append(pitchXml(p, fifths)).append("<voice>$voiceNo</voice>")
                        sb.append(if (starts.size == 1) "<type>eighth</type>" else "<type>16th</type>")
                        sb.append("<stem>up</stem>")
                        (col ?: letterColor(p))?.let { sb.append("<notehead color=\"$it\">normal</notehead>") }
                        sb.append(staffTag)
                        fingerOf(gn)?.let { f -> sb.append("<notations><technical><fingering placement=\"${if (fingerAbove) "above" else "below"}\">$f</fingering></technical></notations>") }
                        sb.append("</note>")
                    }
                }
            }
            val byPitch = c.notes.groupBy { it.n.pitch }
            c.pitches.forEachIndexed { ci, p ->
                val ns = byPitch[p]!!.map { it.n }
                val col = ns.firstNotNullOfOrNull { colors[it] }
                sb.append(if (col != null) "<note color=\"$col\">" else "<note>")
                if (ci > 0) sb.append("<chord/>")
                sb.append(pitchXml(p, fifths)).append("<duration>${u.dur}</duration>")
                val tStop = u.tieStop || (u.firstPiece && c.tieIn(p))
                val tStart = u.tieStart || (u.lastPiece && c.tieOut(p))
                if (tStop) sb.append("<tie type=\"stop\"/>")
                if (tStart) sb.append("<tie type=\"start\"/>")
                sb.append("<voice>$voiceNo</voice>").append(typeXml)
                if (stem != null) sb.append("<stem>$stem</stem>")
                (col ?: letterColor(p))?.let { sb.append("<notehead color=\"$it\">normal</notehead>") }
                sb.append(staffTag)
                if (ci == 0) u.beams.forEachIndexed { bi, b -> if (b != null) sb.append("<beam number=\"${bi + 1}\">$b</beam>") }
                // La digitación solo se escribe al atacar la nota, no en la continuación ligada
                val finger = if (tStop) null else ns.firstNotNullOfOrNull(fingerOf)
                val tup = if (ci == 0) tupletXml else ""
                val stacc = ci == 0 && c.staccato && u.firstPiece
                val slur = if (ci == 0) slurs else ""
                val arp = u.firstPiece && !tStop && c in arpeggioOn
                if (arp || tStop || tStart || finger != null || tup.isNotEmpty() || stacc || slur.isNotEmpty()) {
                    sb.append("<notations>")
                    if (tStop) sb.append("<tied type=\"stop\"/>")
                    if (tStart) sb.append("<tied type=\"start\"/>")
                    sb.append(slur).append(tup)
                    if (arp) sb.append("<arpeggiate/>")
                    if (stacc) sb.append("<articulations><staccato/></articulations>")
                    if (finger != null) sb.append("<technical><fingering placement=\"${if (fingerAbove) "above" else "below"}\">$finger</fingering></technical>")
                    sb.append("</notations>")
                }
                sb.append("</note>")
            }
            closeWedge(u)
        }
    }

    /** Las indicaciones de un pentagrama, por posición. */
    private class StaffMarks(all: List<ScoreMark>) {
        private val slurs = all.filter { it.kind == MarkKind.LIGADURA }
        private val wedges = all.filter { it.kind == MarkKind.CRESC || it.kind == MarkKind.DIM }
        private val byStart = all.filter { it.kind != MarkKind.STACCATO }.groupBy { tk(it.beat) }
        /** El final de una ligadura se guarda como el principio de su última nota. */
        private val slurEnds = slurs.map { tk(it.endBeat) }.toSet()
        private val wedgeEnds = wedges.map { tk(it.endBeat) }
        fun opening(t: Int): List<ScoreMark> = byStart[t].orEmpty()
        fun endsSlur(t: Int) = t in slurEnds
        fun closesWedge(from: Int, to: Int) = wedgeEnds.any { it in (from + 1)..to }
        fun direction(m: ScoreMark): String? = when (m.kind) {
            MarkKind.P -> "<dynamics><p/></dynamics>"
            MarkKind.MP -> "<dynamics><mp/></dynamics>"
            MarkKind.MF -> "<dynamics><mf/></dynamics>"
            MarkKind.F -> "<dynamics><f/></dynamics>"
            MarkKind.CRESC -> "<wedge type=\"crescendo\"/>"
            MarkKind.DIM -> "<wedge type=\"diminuendo\"/>"
            else -> null
        }
    }

    // ---------------------------------------------------------------- tonalidad y alteraciones

    private val NATURAL = intArrayOf(0, 2, 4, 5, 7, 9, 11)
    private val LETTERS = arrayOf("C", "D", "E", "F", "G", "A", "B")

    /**
     * Nombre de la nota según la armadura: las notas de la escala con su nombre, y las cromáticas como se escriben
     * normalmente (#1, ♭3, #4, #5, ♭7 de la tonalidad mayor). En Do: Do#, Mi♭, Fa#, Sol#, Si♭.
     * Devuelve (letra, alteración, octava).
     */
    internal fun spell(p: Int, fifths: Int): Triple<String, Int, Int> {
        val tonicPc = ((fifths * 7) % 12 + 12) % 12
        val tonicLetter = ((fifths * 4) % 7 + 7) % 7
        val rel = ((p - tonicPc) % 12 + 12) % 12
        fun build(degree: Int): Triple<String, Int, Int> {
            val letter = (tonicLetter + degree) % 7
            var alter = ((p % 12) - NATURAL[letter] + 12) % 12
            if (alter > 6) alter -= 12
            val octave = (p - alter) / 12 - 1
            return Triple(LETTERS[letter], alter, octave)
        }
        val d = NATURAL.indexOf(rel)
        if (d >= 0) return build(d)
        val (first, second) = when (rel) {
            1 -> 0 to 1      // #1 / ♭2
            3 -> 2 to 1      // ♭3 / #2
            6 -> 3 to 4      // #4 / ♭5
            8 -> 4 to 5      // #5 / ♭6
            else -> 6 to 5   // ♭7 / #6
        }
        val a = build(first)
        return if (abs(a.second) <= 1) a else build(second)
    }

    private fun pitchXml(p: Int, fifths: Int): String {
        val (step, alter, octave) = spell(p, fifths)
        return "<pitch><step>$step</step>${if (alter != 0) "<alter>$alter</alter>" else ""}<octave>$octave</octave></pitch>"
    }

    /** Armadura: la de la partitura; si dice Do mayor pero las notas dicen claramente otra cosa, la estimada. */
    internal fun singleKey(score: Score): Int {
        val declared = score.keyFifths ?: return estimateKey(score.notes)
        if (declared != 0 || score.notes.size < 16) return declared
        val est = estimateKey(score.notes)
        if (est == 0) return 0
        fun outside(f: Int): Double {
            val tonic = ((f * 7) % 12 + 12) % 12
            val scale = NATURAL.map { (it + tonic) % 12 }.toSet()
            return score.notes.filter { (it.pitch % 12) !in scale }.sumOf { it.durationBeats }
        }
        return if (outside(est) < outside(0) * 0.5) est else 0
    }

    /**
     * Estima la armadura con los perfiles de Krumhansl (mayores y menores; un menor da la armadura de su relativo). Los perfiles solos
     * confunden Do con Sol cuando pesan mucho el Sol y el Re: por eso restan las notas que quedarían con alteración.
     */
    fun estimateKey(notes: List<ScoreNote>): Int {
        val hist = DoubleArray(12)
        notes.forEach { hist[it.pitch % 12] += it.durationBeats }
        val major = doubleArrayOf(6.35, 2.23, 3.48, 2.33, 4.38, 4.09, 2.52, 5.19, 2.39, 3.66, 2.29, 2.88)
        val minor = doubleArrayOf(6.33, 2.68, 3.52, 5.38, 2.60, 3.53, 2.54, 4.75, 3.98, 2.69, 3.34, 3.17)
        fun corr(profile: DoubleArray, tonic: Int): Double {
            val x = DoubleArray(12) { hist[(tonic + it) % 12] }
            val mx = x.average(); val my = profile.average()
            var num = 0.0; var dx = 0.0; var dy = 0.0
            for (i in 0 until 12) { num += (x[i] - mx) * (profile[i] - my); dx += (x[i] - mx) * (x[i] - mx); dy += (profile[i] - my) * (profile[i] - my) }
            return if (dx == 0.0 || dy == 0.0) 0.0 else num / Math.sqrt(dx * dy)
        }
        val total = hist.sum().coerceAtLeast(1e-9)
        fun outside(tonic: Int, scale: Set<Int>) = OUTSIDE * (0 until 12).filter { it !in scale }.sumOf { hist[(tonic + it) % 12] } / total
        var bestPc = 0; var bestScore = -1e9
        for (tonic in 0 until 12) {
            val a = corr(major, tonic) - outside(tonic, MAJOR_SCALE); if (a > bestScore) { bestScore = a; bestPc = tonic }
            val b = corr(minor, tonic) - outside(tonic, MINOR_SCALE); if (b > bestScore + 1e-9) { bestScore = b; bestPc = (tonic + 3) % 12 }
        }
        return mapOf(0 to 0, 7 to 1, 2 to 2, 9 to 3, 4 to 4, 11 to 5, 6 to 6, 5 to -1, 10 to -2, 3 to -3, 8 to -4, 1 to -5)[bestPc] ?: 0
    }

    /** Cuánto pesa la proporción de notas fuera de la escala al estimar la armadura. */
    private const val OUTSIDE = 4.0
    private val MAJOR_SCALE = setOf(0, 2, 4, 5, 7, 9, 11)
    /** Menor natural más la sensible, que en menor siempre lleva alteración. */
    private val MINOR_SCALE = setOf(0, 2, 3, 5, 7, 8, 10, 11)

    private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
}
