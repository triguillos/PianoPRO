package com.pianopro.core.perform

import com.pianopro.core.model.Hand
import com.pianopro.core.model.Score
import com.pianopro.core.model.ScoreNote
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Qué hace un suceso de la interpretación: tocar o soltar una tecla, mover el pedal de resonancia
 * o el pedal izquierdo (una corda, SOFT; solo lo usa el modo PRO).
 */
enum class PerfKind { ON, OFF, PEDAL, SOFT }

/** Un suceso en el tiempo: [value] es la fuerza (ON) o la posición del pedal 0-127 (PEDAL, SOFT; 1-126 = medio pedal). */
data class PerfEvent(val ms: Double, val kind: PerfKind, val pitch: Int, val value: Int)

/**
 * Interpretación ya calculada: sucesos ordenados en el tiempo y, para la línea de reproducción,
 * en qué milisegundo cae cada pulso donde empieza alguna nota.
 */
class VirtuosoPlan(val events: List<PerfEvent>, val beatTimes: List<Pair<Double, Double>>, val firstBeat: Double, val label: String? = null)

/**
 * «Pianista virtuoso»: en lugar de tocar el MIDI con exactitud de máquina, lo interpreta como un pianista.
 *
 * - **Fraseo**: divide la obra en frases; dentro de cada una se avanza un poco hacia el centro y se respira
 *   al final (ritardando), más al cerrar una sección y mucho más al acabar la obra (con calderón en el último acorde).
 * - **Dinámica**: cada frase crece hacia su nota más aguda y se apaga al final; las frases cambian de matiz
 *   y, si una repite a la anterior, suena como un eco. Primer tiempo del compás algo apoyado y partes débiles más ligeras.
 * - **Planos sonoros**: la melodía canta por encima, las voces interiores y el acompañamiento más suaves,
 *   el bajo con algo de peso. La melodía se adelanta unos milisegundos al resto del acorde (como hacen los pianistas).
 * - **Inexactitud humana**: pequeñas desviaciones de tiempo y de fuerza, acordes muy abiertos arpegiados,
 *   legato que solapa ligeramente las notas de la melodía y un pulso que respira.
 * - **Pedal**: pedal armónico sincopado que se cambia con cada bajo, cada compás y antes de mezclar notas que chocan
 *   (semitonos, notas de paso de la melodía, graves); si el MIDI trae pedal, solo se pone donde el MIDI lo pide.
 *
 * Todo se sortea de nuevo en cada interpretación: nunca suena dos veces igual.
 * Si el MIDI ya trae matices propios (fuerzas variadas), se respetan y solo se añade la mitad de la expresión.
 */
object Virtuoso {
    private const val EPS = 1e-6

    /**
     * [pedalOnInstrument] = el pedal se manda al instrumento (piano por USB). Si es false (altavoz),
     * el pedal se imita alargando las notas hasta que se levanta.
     */
    fun perform(score: Score, speed: Double = 1.0, pedalOnInstrument: Boolean = false, seed: Long = System.nanoTime()): VirtuosoPlan {
        val rnd = Random(seed)
        val notes = score.notes.sortedWith(compareBy({ it.startBeat }, { it.pitch }))
        if (notes.isEmpty()) return VirtuosoPlan(emptyList(), emptyList(), 0.0)
        val first = notes.first().startBeat
        val lastOnset = notes.last().startBeat
        val end = notes.maxOf { it.startBeat + it.durationBeats }

        // ---------- carácter de la obra
        val baseMs = { b: Double -> score.beatToMs(b, speed) }
        val durationSec = max(0.5, (baseMs(end) - baseMs(first)) / 1000.0)
        val onsets = notes.map { it.startBeat }.distinct()
        val density = onsets.size / durationSec                     // ataques por segundo
        // En obras rápidas y motoras un pianista mantiene el pulso: menos rubato.
        val rubato = (1.25 - density / 8.0).coerceIn(0.35, 1.0)
        val slow = density < 3.5

        // ---------- compases y frases
        val firstBar = max(1, score.measureOf(first + EPS))
        val lastBar = max(firstBar, score.measureOf(max(first, end - EPS)))
        val barMs = (baseMs(score.measureStart(firstBar + 1)) - baseMs(score.measureStart(firstBar))).coerceAtLeast(1.0)
        val phraseBars = when { barMs < 1300 -> 8; barMs > 4500 -> 2; else -> 4 }
        // Fronteras de frase (en pulsos): la anacrusa se une a la primera frase
        val bounds = ArrayList<Double>()
        bounds += first
        var b = firstBar + phraseBars
        while (b <= lastBar) { bounds += score.measureStart(b); b += phraseBars }
        if (bounds.size > 1 && score.measureStart(lastBar + 1) - bounds.last() < phraseBars * 0.5 * score.measureLength(lastBar) - EPS)
            bounds.removeAt(bounds.lastIndex)   // la última frase, si es muy corta, se une a la anterior
        bounds += max(end, lastOnset + EPS)
        val phraseCount = bounds.size - 1
        fun phraseOf(beat: Double): Int {
            var i = 0
            while (i + 1 < phraseCount && beat >= bounds[i + 1] - EPS) i++
            return i
        }

        // ---------- melodía: la nota más aguda de la mano derecha en cada ataque (o de todas si no hay manos)
        val useHands = notes.any { it.hand == Hand.LEFT } && notes.any { it.hand == Hand.RIGHT }
        val groups = notes.groupBy { Math.round(it.startBeat * 96) }   // notas que empiezan juntas
        val melody = HashSet<ScoreNote>()
        val bassOf = HashSet<ScoreNote>()
        for ((_, g) in groups) {
            val upper = if (useHands) g.filter { it.hand == Hand.RIGHT } else g
            upper.maxByOrNull { it.pitch }?.let { melody += it }
            val lower = if (useHands) g.filter { it.hand == Hand.LEFT } else g
            if (lower.size > 1 || useHands) lower.minByOrNull { it.pitch }?.let { if (it !in melody) bassOf += it }
        }
        val melodyLine = melody.sortedBy { it.startBeat }

        // ---------- carácter de cada frase (se sortea en cada interpretación)
        val phraseLevel = DoubleArray(phraseCount)
        val phrasePeak = DoubleArray(phraseCount)
        val phraseRit = DoubleArray(phraseCount)
        val phrasePush = DoubleArray(phraseCount)
        var prevPitches: List<Int>? = null
        for (i in 0 until phraseCount) {
            val mel = melodyLine.filter { it.startBeat >= bounds[i] - EPS && it.startBeat < bounds[i + 1] - EPS }
            val pitches = mel.map { it.pitch }
            val echo = prevPitches != null && pitches.size >= 4 && similarity(prevPitches!!, pitches) > 0.8 && rnd.nextDouble() < 0.7
            phraseLevel[i] = gauss(rnd) * 0.07 + (if (echo) -0.16 else 0.0) + (if (i == 0) -0.03 else 0.0)
            prevPitches = pitches
            // La cima de la frase: su nota más aguda, si no está en los extremos
            val len = bounds[i + 1] - bounds[i]
            val top = mel.maxByOrNull { it.pitch }
            val p = if (top != null && len > EPS) (top.startBeat - bounds[i]) / len else 0.6
            phrasePeak[i] = if (p in 0.25..0.85) p else 0.55 + rnd.nextDouble() * 0.15
            val sectionEnd = (i + 1) % 2 == 0 || pitches.lastOrNull()?.let { it <= (pitches.minOrNull() ?: it) + 2 } == true
            phraseRit[i] = rubato * (if (sectionEnd) 0.14 else 0.07) * (0.55 + rnd.nextDouble() * 0.9)
            phrasePush[i] = rubato * 0.035 * (0.4 + rnd.nextDouble() * 1.2)
        }
        phraseRit[phraseCount - 1] = 0.30 + 0.25 * rnd.nextDouble()   // ritardando final, también en obras rápidas
        val globalTempo = 1.0 + gauss(rnd) * 0.025                  // cada día el pianista elige un tempo algo distinto
        val drift = DoubleArray(4) { rnd.nextDouble() * 2 * PI }
        val driftAmp = 0.018 * rubato

        // ---------- mapa de tiempo: factor de estiramiento en cada punto (>1 = más lento)
        fun stretch(beat: Double): Double {
            if (beat >= lastOnset - EPS) {
                // último acorde: calderón
                return globalTempo * (1.0 + phraseRit[phraseCount - 1]) * 1.35
            }
            val i = phraseOf(beat)
            val len = (bounds[i + 1] - bounds[i]).coerceAtLeast(EPS)
            val p = ((beat - bounds[i]) / len).coerceIn(0.0, 1.0)
            val push = -phrasePush[i] * sin(PI * p)
            // ritardando al final de la frase; en la última, más largo (empieza a mitad de frase)
            val from = if (i == phraseCount - 1) 0.5 else 0.75
            val tail = if (p > from) ((p - from) / (1 - from)).let { it * it } * phraseRit[i] else 0.0
            val head = if (i > 0 && p < 0.06) 0.025 * rubato * (1 - p / 0.06) else 0.0   // tomar aire al empezar frase
            val sec = (baseMs(beat + 1) - baseMs(beat)) / 1000.0
            val t = baseMs(beat) / 1000.0
            val wob = driftAmp * (sin(t * 0.21 + drift[0]) * 0.6 + sin(t * 0.53 + drift[1]) * 0.4)
            if (sec <= 0) return globalTempo
            return globalTempo * (1.0 + push + tail + head + wob)
        }
        val step = 1.0 / 48
        val gridStart = first
        val gridEnd = end + 1.0
        val n = ((gridEnd - gridStart) / step).toInt() + 2
        val grid = DoubleArray(n)
        for (k in 1 until n) {
            val b0 = gridStart + (k - 1) * step
            grid[k] = grid[k - 1] + (baseMs(b0 + step) - baseMs(b0)) * stretch(b0 + step / 2)
        }
        fun ms(beat: Double): Double {
            val x = ((beat - gridStart) / step).coerceIn(0.0, (n - 1).toDouble())
            val k = min(n - 2, x.toInt())
            val f = x - k
            return grid[k] + f * (grid[k + 1] - grid[k])
        }

        // ---------- dinámica
        val vels = notes.map { it.velocity.toDouble() }
        val mean = vels.average()
        val sd = sqrt(vels.sumOf { (it - mean) * (it - mean) } / vels.size)
        val weight = if (sd < 6) 1.0 else 0.5   // el MIDI ya trae matices: se respetan
        val melMeanByPhrase = DoubleArray(phraseCount) { i ->
            melodyLine.filter { phraseOf(it.startBeat) == i }.map { it.pitch.toDouble() }.average().let { if (it.isNaN()) 64.0 else it }
        }

        data class Played(val note: ScoreNote, var on: Double, var off: Double, val vel: Int)
        val played = ArrayList<Played>(notes.size)
        for ((_, g0) in groups.toSortedMap()) {
            val g = g0.sortedBy { it.pitch }
            val beat = g.first().startBeat
            val i = phraseOf(beat)
            val len = (bounds[i + 1] - bounds[i]).coerceAtLeast(EPS)
            val p = ((beat - bounds[i]) / len).coerceIn(0.0, 1.0)
            val w = if (p < phrasePeak[i]) phrasePeak[i] else 1 - phrasePeak[i]
            val arch = 0.13 * (1 - ((p - phrasePeak[i]) / w).let { it * it }).coerceAtLeast(-0.6) - 0.04
            // posición en el compás
            val bar = score.measureOf(beat + EPS)
            val inBar = beat - score.measureStart(bar)
            val barLen = score.measureLength(bar)
            val meter = when {
                abs(inBar) < 0.02 -> 0.06
                abs(inBar - barLen / 2) < 0.02 && barLen >= 4 - EPS -> 0.025
                abs(inBar - Math.round(inBar)) > 0.02 -> -0.035
                else -> 0.0
            }
            val finalDim = if (beat >= lastOnset - EPS) -0.08 else 0.0
            val chordJitter = gauss(rnd) * 7.0 * (0.5 + 0.5 * rubato)        // el acorde entero, algo antes o después
            val baseOn = ms(beat) + chordJitter.coerceIn(-20.0, 20.0)
            // ¿acorde arpegiado? muy abierto (más de una décima en una mano) o, a veces, el cierre de frase lento
            val byHand = if (useHands) g.groupBy { it.hand } else mapOf(Hand.RIGHT to g)
            val roll = HashMap<ScoreNote, Double>()
            for ((_, hn) in byHand) {
                if (hn.size < 3) continue
                val span = hn.last().pitch - hn.first().pitch
                val closing = slow && p > 0.9 && rnd.nextDouble() < 0.35
                if (span > 15 || closing) {
                    val gap = 18.0 + rnd.nextDouble() * 18
                    hn.forEachIndexed { k, x -> roll[x] = k * gap }
                }
            }
            for (x in g) {
                val isMel = x in melody
                val voice = when {
                    isMel -> 0.10
                    x in bassOf -> -0.03
                    useHands && x.hand == Hand.LEFT -> -0.16
                    else -> -0.12
                }
                val contour = if (isMel) (x.pitch - melMeanByPhrase[i]) * 0.007 else 0.0
                val expr = phraseLevel[i] + arch + meter + voice + contour + finalDim + gauss(rnd) * 0.035
                val vel = (x.velocity * exp(weight * expr)).let { Math.round(it).toInt() }.coerceIn(6, 127)
                var on = baseOn + gauss(rnd) * 3.0 + (roll[x] ?: 0.0)
                if (isMel && g.size > 1 && roll[x] == null) on -= 8 + rnd.nextDouble() * 12        // la melodía se adelanta
                if (x in bassOf && slow && p < 0.08 && i > 0 && rnd.nextDouble() < 0.25) on -= 20 + rnd.nextDouble() * 20
                // duración: legato en la melodía, picado algo más corto
                val nextMel = if (isMel) melodyLine.firstOrNull { it.startBeat > x.startBeat + EPS } else null
                val ioi = nextMel?.let { it.startBeat - x.startBeat }
                var off = ms(x.startBeat + x.durationBeats)
                val legato = ioi != null && x.durationBeats >= ioi * 0.9 - EPS
                val staccato = ioi != null && x.durationBeats < ioi * 0.6
                off = when {
                    legato -> off + 12 + rnd.nextDouble() * 28
                    staccato -> on + (off - on) * (0.8 + rnd.nextDouble() * 0.2)
                    else -> on + (off - on) * (0.95 + gauss(rnd) * 0.04) - 4
                }
                played += Played(x, on, max(on + 30, off), vel)
            }
        }

        // ---------- pedal
        // Cambios de pedal como un pianista: se levanta justo DESPUÉS de tocar las notas nuevas (borra la armonía
        // anterior sin cortar la nueva) y se vuelve a pisar unas decenas de milisegundos más tarde (pedal sincopado).
        val onsetMs = HashMap<Long, Double>()
        for (x in played) { val k = Math.round(x.note.startBeat * 96); onsetMs[k] = min(onsetMs[k] ?: Double.MAX_VALUE, x.on) }
        fun attack(beat: Double) = onsetMs[Math.round(beat * 96)] ?: ms(beat)
        val pedalSpans = ArrayList<Pair<Double, Double>>()   // en ms: bajar, subir
        val beatSpans = harmonicPedal(score, notes, melody, useHands, density, baseMs)
        for ((k, sp) in beatSpans.withIndex()) {
            val (a, z) = sp
            val down = attack(a) + 50 + rnd.nextDouble() * 35
            // Si el siguiente pedal empieza donde acaba este, se levanta tras el ataque de las notas nuevas
            val joined = k + 1 < beatSpans.size && abs(beatSpans[k + 1].first - z) < EPS
            val up = if (joined) attack(z) + 12 + rnd.nextDouble() * 15 else ms(z) - 10 + rnd.nextDouble() * 20
            if (up > down + 80) pedalSpans += down to up
        }

        // ---------- sucesos
        // Notas repetidas: una nota no puede soltarse después de volver a tocarse
        val byPitch = played.groupBy { it.note.pitch }
        for ((_, l) in byPitch) {
            val s = l.sortedBy { it.on }
            for (k in 0 until s.size - 1) if (s[k].off > s[k + 1].on - 4) s[k].off = max(s[k].on + 15, s[k + 1].on - 4)
        }
        val events = ArrayList<PerfEvent>(played.size * 2 + pedalSpans.size * 2)
        val t0 = played.minOf { it.on }.coerceAtMost(pedalSpans.minOfOrNull { it.first } ?: Double.MAX_VALUE)
        if (pedalOnInstrument) {
            for ((d, u) in pedalSpans) { events += PerfEvent(d - t0, PerfKind.PEDAL, 0, 127); events += PerfEvent(u - t0, PerfKind.PEDAL, 0, 0) }
            for (x in played) { events += PerfEvent(x.on - t0, PerfKind.ON, x.note.pitch, x.vel); events += PerfEvent(x.off - t0, PerfKind.OFF, x.note.pitch, 0) }
        } else {
            // Altavoz: la nota que se suelta con el pedal bajado sigue sonando hasta que el pedal sube
            val nextOn = byPitch.mapValues { (_, l) -> l.map { it.on }.sorted() }
            for (x in played) {
                var off = x.off
                val span = pedalSpans.firstOrNull { off >= it.first && off < it.second }
                if (span != null) {
                    val again = nextOn[x.note.pitch]!!.firstOrNull { it > x.on + 1 }
                    off = if (again != null) min(span.second, again - 4) else span.second
                    off = max(off, x.off)
                }
                events += PerfEvent(x.on - t0, PerfKind.ON, x.note.pitch, x.vel)
                events += PerfEvent(off - t0, PerfKind.OFF, x.note.pitch, 0)
            }
        }
        events.sortWith(compareBy<PerfEvent>({ it.ms }, { if (it.kind == PerfKind.OFF) 0 else if (it.kind == PerfKind.PEDAL && it.value == 0) 1 else 2 }))
        val beatTimes = onsets.sorted().map { it to ms(it) - t0 }
        return VirtuosoPlan(events, beatTimes, first)
    }

    /**
     * Pedal armónico. Un pedal dura como mucho un compás y se cambia, además, cada vez que llegaría a mezclar
     * notas que chocan: un bajo nuevo, una nota a semitono de alguna de las que ya están sonando con el pedal,
     * un paso de la melodía por grados conjuntos (nota de paso) o cualquier nota grave nueva (por debajo del Mi 3,
     * donde todo enturbia). Los tramos que quedarían muy cortos se tocan sin pedal, solo con los dedos.
     *
     * Si el MIDI trae pedal, se usa como permiso (solo hay pedal donde el MIDI lo pone), pero se limpia
     * igualmente con estas reglas: muchos MIDI dejan el pedal pisado compases enteros o toda la obra.
     * Sin pedal en el MIDI, no se pone en obras muy rápidas ni en las de mucho picado.
     * Devuelve tramos (en pulsos) ordenados.
     */
    private fun harmonicPedal(score: Score, notes: List<ScoreNote>, melody: Set<ScoreNote>, useHands: Boolean, density: Double, baseMs: (Double) -> Double): List<Pair<Double, Double>> {
        val zones: List<Pair<Double, Double>> = if (score.pedal.isNotEmpty()) {
            score.pedal.map { it.startBeat to it.endBeat }.filter { it.second > it.first + EPS }.sortedBy { it.first }
        } else {
            if (density > 7.5) return emptyList()
            val mel = melody.sortedBy { it.startBeat }
            var shortCount = 0; var total = 0
            for (k in 0 until mel.size - 1) {
                val ioi = mel[k + 1].startBeat - mel[k].startBeat
                if (ioi <= EPS) continue
                total++
                if (mel[k].durationBeats < ioi * 0.6) shortCount++
            }
            if (total > 0 && shortCount > total * 0.35) return emptyList()
            listOf(notes.first().startBeat to notes.maxOf { it.startBeat + it.durationBeats })
        }
        val groups = notes.groupBy { Math.round(it.startBeat * 96) }.toSortedMap().values.toList()
        val out = ArrayList<Pair<Double, Double>>()
        for ((za, zz) in zones) {
            var start = -1.0                     // pulso donde se pisó el pedal actual (-1 = sin pedal)
            val pcs = HashSet<Int>()             // clases de altura que suenan con este pedal
            var bassPc = -1
            var bassLow = 999
            val lows = HashSet<Int>()
            var lastMel: Int? = null
            var lastEnd = 0.0                    // hasta dónde suena lo último tocado con este pedal
            var bar = -1
            fun close(at: Double) {
                if (start >= 0) {
                    val end = min(at, max(lastEnd, start + 0.25))
                    // tramos muy cortos: sin pedal (no compensa y es lo que más se nota si se hace mal)
                    if (baseMs(end) - baseMs(start) >= 300) out += start to end
                }
                start = -1.0
            }
            for (g in groups) {
                val t = g.first().startBeat
                if (t < za - EPS) continue
                if (t >= zz - EPS) break
                val b = score.measureOf(t + EPS)
                val gPcs = g.map { it.pitch % 12 }.toSet()
                val bassNote = (if (useHands) g.filter { it.hand == Hand.LEFT } else g).minByOrNull { it.pitch }
                val melNote = g.filter { it in melody }.maxByOrNull { it.pitch }
                var change = start < 0 || b != bar
                if (!change && t > lastEnd + 0.5) change = true                                  // silencio largo
                if (!change && bassNote != null && bassNote.pitch <= bassLow + 4 && bassNote.pitch % 12 != bassPc) change = true  // bajo nuevo
                if (!change && gPcs.any { p -> pcs.any { q -> (p - q + 12) % 12 == 1 || (q - p + 12) % 12 == 1 } }) change = true
                if (!change && melNote != null && lastMel != null && abs(melNote.pitch - lastMel!!) in 1..2) change = true
                if (!change && g.any { it.pitch < 52 && it.pitch !in lows }) change = true
                if (change) {
                    close(t)
                    // Silencio antes de esta nota: no se pisa sobre el vacío; se pisa al tocar
                    start = t; pcs.clear(); lows.clear(); bassPc = -1; bassLow = 999; lastMel = null; lastEnd = t; bar = b
                }
                pcs += gPcs
                g.filter { it.pitch < 52 }.forEach { lows += it.pitch }
                if (bassNote != null && bassNote.pitch < bassLow) { bassLow = bassNote.pitch; bassPc = bassNote.pitch % 12 }
                if (melNote != null) lastMel = melNote.pitch
                lastEnd = max(lastEnd, g.maxOf { it.startBeat + it.durationBeats })
            }
            close(min(zz, lastEnd))
        }
        return out
    }

    private fun similarity(a: List<Int>, b: List<Int>): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        val m = min(a.size, b.size)
        var same = 0
        for (k in 0 until m) if (a[k] == b[k]) same++
        return same.toDouble() / max(a.size, b.size)
    }

    private fun gauss(r: Random): Double {
        // Box-Muller, recortado a ±3 desviaciones para que no haya sorpresas
        val u = r.nextDouble().coerceAtLeast(1e-12)
        val v = r.nextDouble()
        return (sqrt(-2 * kotlin.math.ln(u)) * kotlin.math.cos(2 * PI * v)).coerceIn(-3.0, 3.0)
    }
}
