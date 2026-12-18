package com.pianopro.core.perform

import com.pianopro.core.model.Hand
import com.pianopro.core.model.Score
import com.pianopro.core.model.ScoreNote
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** Estilo con el que toca el pianista PRO. AUTO = lo deduce de la obra (título, compás, textura, armonía). */
enum class ProStyle(val id: String, val label: String, val description: String) {
    AUTO("auto", "Automático", "Lo elige según la obra"),
    BARROCO("barroco", "Barroco", "Pulso firme, voces iguales, articulación clara y casi sin pedal"),
    CLASICO("clasico", "Clásico", "Frases nítidas, acompañamiento ligero y pedal justo"),
    ROMANTICO("romantico", "Romántico", "Rubato amplio, mucho contraste, melodía muy cantada y pedal generoso"),
    IMPRESIONISTA("impresionista", "Impresionista", "Sonido envolvente, medio pedal, pianísimos con una corda"),
    VALS("vals", "Vals", "Bajo apoyado en el primer tiempo y el segundo algo anticipado"),
    POP("pop", "Pop / videojuegos", "Pulso estable, ritmo marcado y melodía algo relajada"),
    JAZZ("jazz", "Jazz", "Corcheas swing, acentos a contratiempo y melodía relajada");

    companion object { fun byId(id: String?) = entries.firstOrNull { it.id == id } ?: AUTO }
}

/**
 * Un pianista con su manera de tocar. [passion] es su punto de partida (0 contenido, 1 apasionado);
 * el resto son multiplicadores de su forma de hacer: rubato, contraste dinámico, cuánto adelanta la melodía (ms),
 * cuánto pedal usa, libertad (arpegiados, voces interiores, variaciones) y su tempo (>0 más lento).
 */
data class Pianist(
    val id: String, val name: String, val description: String,
    val passion: Double, val rubato: Double, val dynamics: Double, val leadMs: Double,
    val pedal: Double, val freedom: Double, val tempoBias: Double,
)

object Pianists {
    val all = listOf(
        Pianist("elena", "Elena", "Elegante y equilibrada: fraseo limpio y matices medidos", 0.45, 0.9, 0.95, 14.0, 1.0, 0.45, 0.0),
        Pianist("lucas", "Lucas", "Romántico y apasionado: mucho rubato, grandes contrastes y melodía que canta", 0.8, 1.35, 1.25, 26.0, 1.15, 0.8, 0.015),
        Pianist("marta", "Marta", "Brillante y rítmica: pulso firme, ataque claro y poco pedal", 0.55, 0.6, 1.05, 8.0, 0.75, 0.4, -0.02),
        Pianist("teo", "Teo", "Libre e imaginativo: saca voces interiores, arpegia y cambia cada vez más", 0.65, 1.15, 1.1, 18.0, 1.05, 1.0, 0.0),
    )
    fun byId(id: String?) = all.firstOrNull { it.id == id } ?: all.first()

    /** Pianista que mejor encaja con cada estilo (para «Automático»). */
    fun forStyle(st: ProStyle): Pianist = byId(when (st) {
        ProStyle.ROMANTICO -> "lucas"
        ProStyle.BARROCO, ProStyle.POP -> "marta"
        ProStyle.IMPRESIONISTA, ProStyle.JAZZ -> "teo"
        else -> "elena"
    })
}

/**
 * Ánimo de la sesión (playlist): cambia poco a poco de canción en canción, como un pianista en un recital.
 * [energy] y [tempo] van de -1 a 1.
 */
data class Mood(val energy: Double = 0.0, val tempo: Double = 0.0) {
    fun next(rnd: Random = Random.Default): Mood = Mood(
        (energy * 0.7 + (rnd.nextDouble() * 2 - 1) * 0.5).coerceIn(-1.0, 1.0),
        (tempo * 0.7 + (rnd.nextDouble() * 2 - 1) * 0.5).coerceIn(-1.0, 1.0),
    )
}

data class ProConfig(
    val style: ProStyle = ProStyle.AUTO,
    /** 0 = contenido, 1 = apasionado. */
    val passion: Double = 0.5,
    val pianist: Pianist = Pianists.all.first(),
    val mood: Mood = Mood(),
    /** Pianista automático: se escoge según el estilo de la obra ([pianist] no cuenta). */
    val autoPianist: Boolean = false,
    /** Expresión automática: se calcula según la obra, el estilo y el pianista ([passion] no cuenta). */
    val autoPassion: Boolean = false,
)

/** Lo que el pianista PRO entiende de la obra antes de tocarla (también sirve para los tests). */
class ProAnalysis(
    val tonic: Int, val minor: Boolean,
    /** Fronteras de frase en pulsos (la primera es el comienzo y la última el final). */
    val phraseBounds: List<Double>,
    /** Etiqueta de cada frase: frases con la misma etiqueta son repeticiones (A, A', B...). */
    val phraseLabels: List<Int>,
    /** Cuántas veces ha sonado ya esa frase antes (0 = primera vez). */
    val phraseRepeat: List<Int>,
    /** Frase que empieza una sección nueva. */
    val sectionStart: List<Boolean>,
    val climaxPhrase: Int,
    val chords: List<ChordSeg>,
    val cadences: List<Cadence>,
    val style: ProStyle,
)

/** Acorde reconocido en un tramo: [root] 0-11, [quality], [tension] 0-1 respecto a la tonalidad, [surprise] = acorde inesperado. */
data class ChordSeg(val start: Double, val end: Double, val root: Int, val quality: String, val degree: Int, val tension: Double, val inKey: Boolean, var surprise: Boolean = false)

/** Cadencia: [beat] = llegada; [strength] 1 perfecta, 0.7 plagal, 0.6 semicadencia, 0.4 rota. */
data class Cadence(val beat: Double, val strength: Double, val kind: String)

/**
 * «Pianista virtuoso PRO». Además de lo del modo normal, entiende la obra:
 *
 * 1. **Forma**: frases de verdad (cadencias, notas largas, silencios), secciones, repeticiones (la segunda vez en eco,
 *    más intensa o con otra voz) y un clímax de toda la obra hacia el que crece la música.
 * 2. **Armonía**: reconoce los acordes y la tonalidad; apoya las disonancias (apoyaturas) y relaja las resoluciones,
 *    respira antes de un acorde sorpresa y concentra los ritardandos en las cadencias.
 * 3. **Estilo**: barroco, clásico, romántico, impresionista, vals, pop o jazz (lo elige solo o se escoge),
 *    con su propio pulso, articulación, pedal y microrritmo (swing, segundo tiempo del vals...).
 * 4. **Personalidad**: varios pianistas y un control de expresión de contenido a apasionado.
 * 5. **Detalles**: medio pedal, una corda en los pianísimos, voces interiores, notas repetidas con intención,
 *    trinos ligeros y uniformes, apoyaturas breves y, en la playlist, un ánimo que evoluciona de canción en canción.
 *
 * Como el modo normal, cada interpretación se sortea de nuevo.
 */
object VirtuosoPro {
    private const val EPS = 1e-6

    private class StyleParams(
        val rubato: Double, val dynamics: Double, val arch: Double, val melodyVoice: Double, val accompVoice: Double,
        val leadScale: Double, val pedal: String, val shortArtic: Double, val rollProb: Double, val unaCorda: Boolean,
        val tempo: Double, val terraced: Boolean,
    )

    private fun params(st: ProStyle): StyleParams = when (st) {
        ProStyle.BARROCO -> StyleParams(0.35, 0.8, 0.04, 0.03, -0.04, 0.0, "barroco", 0.72, 0.0, false, 0.995, true)
        ProStyle.CLASICO -> StyleParams(0.65, 0.95, 0.10, 0.08, -0.17, 0.6, "armonico", 0.85, 0.05, true, 1.0, false)
        ProStyle.ROMANTICO -> StyleParams(1.3, 1.25, 0.15, 0.13, -0.16, 1.2, "generoso", 0.95, 0.3, true, 1.01, false)
        ProStyle.IMPRESIONISTA -> StyleParams(1.0, 0.9, 0.11, 0.09, -0.18, 0.8, "envolvente", 1.0, 0.25, true, 1.015, false)
        ProStyle.VALS -> StyleParams(0.9, 1.0, 0.11, 0.10, -0.20, 0.9, "armonico", 0.9, 0.1, true, 1.0, false)
        ProStyle.POP -> StyleParams(0.4, 0.8, 0.07, 0.10, -0.12, 0.5, "acordes", 0.92, 0.08, false, 1.0, false)
        ProStyle.JAZZ -> StyleParams(0.4, 0.9, 0.07, 0.08, -0.12, 0.4, "ligero", 0.9, 0.12, false, 1.0, false)
        ProStyle.AUTO -> params(ProStyle.CLASICO)
    }

    fun perform(score: Score, speed: Double = 1.0, pedalOnInstrument: Boolean = false, seed: Long = System.nanoTime(), config: ProConfig = ProConfig()): VirtuosoPlan {
        val rnd = Random(seed)
        val notes = score.notes.sortedWith(compareBy({ it.startBeat }, { it.pitch }))
        if (notes.isEmpty()) return VirtuosoPlan(emptyList(), emptyList(), 0.0)
        val an = analyze(score, config.style)
        val style = an.style
        val sp = params(style)
        val pianist = if (config.autoPianist) Pianists.forStyle(style) else config.pianist
        val basePassion = if (config.autoPassion) autoPassion(score, style, pianist, rnd) else config.passion
        val passion = (basePassion + config.mood.energy * 0.15).coerceIn(0.0, 1.0)
        val freedom = pianist.freedom

        val first = notes.first().startBeat
        val lastOnset = notes.last().startBeat
        val end = notes.maxOf { it.startBeat + it.durationBeats }
        val tempos = score.tempos.sortedBy { it.beat }
        val baseMs = { b: Double -> score.beatToMs(b, speed) }
        val durationSec = max(0.5, (baseMs(end) - baseMs(first)) / 1000.0)
        val onsets = notes.map { it.startBeat }.distinct()
        val density = onsets.size / durationSec
        val densityFactor = (1.25 - density / 8.0).coerceIn(0.35, 1.0)
        val rub = sp.rubato * pianist.rubato * (0.5 + passion) * densityFactor
        val dynScale = sp.dynamics * pianist.dynamics * (0.6 + 0.8 * passion)

        val bounds = an.phraseBounds
        val phraseCount = bounds.size - 1
        fun phraseOf(beat: Double): Int {
            var lo = 0; var hi = phraseCount - 1
            while (lo < hi) { val m = (lo + hi + 1) / 2; if (beat >= bounds[m] - EPS) lo = m else hi = m - 1 }
            return lo
        }
        fun chordAt(beat: Double): ChordSeg? {
            val c = an.chords
            var lo = 0; var hi = c.size - 1
            if (c.isEmpty()) return null
            while (lo < hi) { val m = (lo + hi + 1) / 2; if (beat >= c[m].start - EPS) lo = m else hi = m - 1 }
            return c[lo]
        }

        // ---------- melodía, bajo y voces
        val useHands = notes.any { it.hand == Hand.LEFT } && notes.any { it.hand == Hand.RIGHT }
        val groups = notes.groupBy { Math.round(it.startBeat * 96) }.toSortedMap()
        val melody = melodyOf(notes, useHands)
        val bassOf = HashSet<ScoreNote>()
        for ((_, g) in groups) {
            val lower = if (useHands) g.filter { it.hand == Hand.LEFT } else g
            if (lower.size > 1 || useHands) lower.minByOrNull { it.pitch }?.let { if (it !in melody) bassOf += it }
        }
        val melodyLine = melody.sortedBy { it.startBeat }
        val melIndex = HashMap<ScoreNote, Int>().also { m -> melodyLine.forEachIndexed { i, n -> m[n] = i } }

        // ---------- adornos: trinos y apoyaturas breves en la melodía
        val trill = HashSet<ScoreNote>()
        run {
            var k = 0
            while (k < melodyLine.size) {
                var j = k
                while (j + 1 < melodyLine.size) {
                    val a = melodyLine[j]; val b = melodyLine[j + 1]
                    val ioi = b.startBeat - a.startBeat
                    val alt = j == k || melodyLine[j - 1].pitch == b.pitch
                    if (ioi > EPS && ioi <= 0.25 + EPS && abs(a.pitch - b.pitch) in 1..2 && alt) j++ else break
                }
                if (j - k + 1 >= 4) for (q in k..j) trill += melodyLine[q]
                k = max(j, k) + 1
            }
        }
        val grace = HashMap<ScoreNote, ScoreNote>()   // apoyatura breve -> nota principal
        for (i in 0 until melodyLine.size - 1) {
            val g = melodyLine[i]; val m = melodyLine[i + 1]
            if (g in trill) continue
            if (g.durationBeats <= 0.126 && baseMs(g.startBeat + g.durationBeats) - baseMs(g.startBeat) < 160 &&
                m.startBeat - g.startBeat <= g.durationBeats + 0.02 && abs(m.pitch - g.pitch) in 1..2 && m.durationBeats >= 0.5) grace[g] = m
        }

        // ---------- carácter de cada frase
        val repeatPlan = HashMap<Int, Int>()   // etiqueta -> 0 eco, 1 más intensa, 2 otra voz
        val phraseLevel = DoubleArray(phraseCount)
        val phrasePeak = DoubleArray(phraseCount)
        val innerVoice = BooleanArray(phraseCount)
        val mel = Array(phraseCount) { i -> melodyLine.filter { it.startBeat >= bounds[i] - EPS && it.startBeat < bounds[i + 1] - EPS } }
        var sectionLevel = 0.0
        for (i in 0 until phraseCount) {
            if (an.sectionStart[i] && i > 0) sectionLevel = gauss(rnd) * 0.08 * (0.6 + passion)
            val rep = an.phraseRepeat[i]
            var lvl = sectionLevel + gauss(rnd) * (if (sp.terraced) 0.03 else 0.05)
            if (rep > 0) {
                val plan = repeatPlan.getOrPut(an.phraseLabels[i]) { rnd.nextInt(3) }
                when (plan) {
                    0 -> lvl += if (sp.terraced) -0.2 else -0.14 * (0.6 + passion)    // eco
                    1 -> lvl += 0.08 * (0.5 + passion)                                  // más intensa
                    else -> innerVoice[i] = true                                        // otra voz
                }
            }
            if (!innerVoice[i] && rnd.nextDouble() < 0.18 * freedom) innerVoice[i] = true
            phraseLevel[i] = lvl
            val len = bounds[i + 1] - bounds[i]
            val top = mel[i].maxByOrNull { it.pitch }
            val p = if (top != null && len > EPS) (top.startBeat - bounds[i]) / len else 0.6
            phrasePeak[i] = if (p in 0.25..0.85) p else 0.55 + rnd.nextDouble() * 0.15
        }
        // curva de toda la obra: crece hacia el clímax y se recoge al final
        val climaxPos = ((bounds[an.climaxPhrase] + bounds[an.climaxPhrase + 1]) / 2 - first) / max(EPS, end - first)
        fun globalLevel(beat: Double): Double {
            val pos = ((beat - first) / max(EPS, end - first)).coerceIn(0.0, 1.0)
            val c = climaxPos.coerceIn(0.2, 0.95)
            return if (pos <= c) -0.12 + 0.24 * (pos / c).pow(1.3) else 0.12 - 0.22 * ((pos - c) / max(EPS, 1 - c)).pow(1.2)
        }
        val climaxBeat = mel[an.climaxPhrase].maxByOrNull { it.pitch }?.startBeat ?: (bounds[an.climaxPhrase] + bounds[an.climaxPhrase + 1]) / 2

        // ---------- cadencias, sorpresas y disonancias que tocan el tiempo
        val phraseCad = DoubleArray(phraseCount) { 0.5 }
        for (c in an.cadences) {
            val i = phraseOf(c.beat - EPS)
            // cadencia dentro del último tercio de la frase (o justo al empezar la siguiente) = cierre de frase
            val pi = if (i + 1 < phraseCount && bounds[i + 1] - c.beat < 0.75) i else i
            phraseCad[pi] = max(phraseCad[pi], 0.5 + c.strength)
        }
        val surprises = an.chords.filter { it.surprise }.map { it.start }
        val appoggiaturas = ArrayList<Pair<Double, Double>>()   // (pulso, duración) de notas de la melodía fuera del acorde en parte fuerte
        val nonChord = HashSet<ScoreNote>()
        val resolution = HashSet<ScoreNote>()
        for ((k, n) in melodyLine.withIndex()) {
            val ch = chordAt(n.startBeat) ?: continue
            if (n in trill || n in grace) continue
            val pcs = chordPcs(ch)
            if (n.pitch % 12 !in pcs) {
                nonChord += n
                val bar = score.measureOf(n.startBeat + EPS)
                val inBar = n.startBeat - score.measureStart(bar)
                val strong = abs(inBar - inBar.roundToInt()) < 0.02
                if (strong && n.durationBeats >= 0.45) appoggiaturas += n.startBeat to min(n.durationBeats, 0.75)
                val nx = melodyLine.getOrNull(k + 1)
                if (nx != null && abs(nx.pitch - n.pitch) in 1..2 && (chordAt(nx.startBeat)?.let { nx.pitch % 12 in chordPcs(it) } == true)) resolution += nx
            }
        }

        // ---------- tempo
        val globalTempo = sp.tempo * (1.0 + pianist.tempoBias + config.mood.tempo * 0.02 + gauss(rnd) * 0.02)
        val drift = DoubleArray(2) { rnd.nextDouble() * 2 * PI }
        val driftAmp = 0.016 * rub
        val finalRit = max(rub, 0.6) * (0.3 + 0.2 * rnd.nextDouble())
        fun stretch(beat: Double): Double {
            if (beat >= lastOnset - EPS) return globalTempo * (1.0 + finalRit) * (1.25 + 0.25 * passion)
            val i = phraseOf(beat)
            val len = (bounds[i + 1] - bounds[i]).coerceAtLeast(EPS)
            val p = ((beat - bounds[i]) / len).coerceIn(0.0, 1.0)
            var f = 1.0
            f -= 0.035 * rub * sin(PI * p)
            val last = i == phraseCount - 1
            val from = if (last) 0.5 else 0.72
            if (p > from) {
                val q = ((p - from) / (1 - from)).let { it * it }
                f += if (last) q * finalRit else q * 0.11 * rub * phraseCad[i] * (if (i + 1 < phraseCount && an.sectionStart[i + 1]) 1.5 else 1.0)
            }
            if (i > 0 && p < 0.06) f += 0.025 * rub * (1 - p / 0.06)
            // el clímax se ensancha un poco
            val dc = (beat - climaxBeat) / max(1.0, score.measureLengthBeats)
            f += 0.05 * rub * passion * exp(-dc * dc * 2)
            // tensión armónica
            chordAt(beat)?.let { f += 0.025 * rub * it.tension }
            // respirar antes de un acorde sorpresa
            for (s in surprises) if (beat < s && beat >= s - 0.5) { f += 0.12 * rub * (0.5 + passion); break }
            // apoyar las apoyaturas
            for ((a, d) in appoggiaturas) if (beat >= a && beat < a + d) { f += 0.06 * rub; break }
            val t = baseMs(beat) / 1000.0
            f += driftAmp * (sin(t * 0.21 + drift[0]) * 0.6 + sin(t * 0.53 + drift[1]) * 0.4)
            return globalTempo * f
        }
        val step = 1.0 / 48
        val n = ((end + 1.0 - first) / step).toInt() + 2
        val grid = DoubleArray(n)
        for (k in 1 until n) {
            val b0 = first + (k - 1) * step
            grid[k] = grid[k - 1] + (baseMs(b0 + step) - baseMs(b0)) * stretch(b0 + step / 2)
        }
        fun ms(beat: Double): Double {
            val x = ((beat - first) / step).coerceIn(0.0, (n - 1).toDouble())
            val k = min(n - 2, x.toInt())
            return grid[k] + (x - k) * (grid[k + 1] - grid[k])
        }

        // ---------- microrritmo del estilo (en pulsos): swing y vals
        val bpm = tempos.firstOrNull()?.bpm ?: 100.0
        val swingRatio = if (style == ProStyle.JAZZ) (0.64 - (bpm * speed - 120) / 1000).coerceIn(0.55, 0.66) else 0.5
        fun micro(beat: Double): Double {
            val bar = score.measureOf(beat + EPS)
            val inBar = beat - score.measureStart(bar)
            val frac = inBar - kotlin.math.floor(inBar + EPS)
            var d = 0.0
            if (swingRatio > 0.5 && abs(frac - 0.5) < 0.02) d += swingRatio - 0.5
            if (style == ProStyle.VALS && abs(score.measureLength(bar) - 3.0) < 0.01) {
                if (abs(inBar - 1.0) < 0.02) d -= 0.06 + 0.04 * passion
                else if (abs(inBar - 2.0) < 0.02) d -= 0.02
            }
            return d
        }

        // ---------- dinámica y notas
        val vels = notes.map { it.velocity.toDouble() }
        val mean = vels.average()
        val sd = sqrt(vels.sumOf { (it - mean) * (it - mean) } / vels.size)
        val weight = dynScale * (if (sd < 6) 1.0 else 0.5)
        val melMean = DoubleArray(phraseCount) { i -> mel[i].map { it.pitch.toDouble() }.average().let { if (it.isNaN()) 64.0 else it } }
        val lead = pianist.leadMs * sp.leadScale

        class Played(val note: ScoreNote, var on: Double, var off: Double, val vel: Int)
        val played = ArrayList<Played>(notes.size)
        val melOn = HashMap<ScoreNote, Double>()
        val levelOfPhrase = DoubleArray(phraseCount)
        for (i in 0 until phraseCount) levelOfPhrase[i] = globalLevel((bounds[i] + bounds[i + 1]) / 2) + phraseLevel[i]

        for ((_, g0) in groups) {
            val g = g0.sortedBy { it.pitch }
            val beat = g.first().startBeat
            val i = phraseOf(beat)
            val len = (bounds[i + 1] - bounds[i]).coerceAtLeast(EPS)
            val p = ((beat - bounds[i]) / len).coerceIn(0.0, 1.0)
            val w = if (p < phrasePeak[i]) phrasePeak[i] else 1 - phrasePeak[i]
            val arch = sp.arch * (1 - ((p - phrasePeak[i]) / w).let { it * it }).coerceAtLeast(-0.6) - sp.arch * 0.3
            val bar = score.measureOf(beat + EPS)
            val inBar = beat - score.measureStart(bar)
            val barLen = score.measureLength(bar)
            val onBeat = abs(inBar - inBar.roundToInt()) < 0.02
            var meter = when {
                abs(inBar) < 0.02 -> 0.06
                abs(inBar - barLen / 2) < 0.02 && barLen >= 4 - EPS -> 0.025
                !onBeat -> -0.035
                else -> 0.0
            }
            if (style == ProStyle.VALS && abs(barLen - 3.0) < 0.01) meter = if (abs(inBar) < 0.02) 0.08 else -0.05
            if (style == ProStyle.JAZZ && !onBeat) meter = 0.03
            if (style == ProStyle.BARROCO) meter *= 1.3
            val tension = chordAt(beat)?.tension ?: 0.0
            val finalDim = if (beat >= lastOnset - EPS) -0.08 else 0.0
            val chordJitter = (gauss(rnd) * 6.0 * (0.5 + 0.5 * rub)).coerceIn(-18.0, 18.0)
            val baseOn = ms(beat + micro(beat)) + chordJitter
            // arpegiados: muy abiertos, en el clímax o a veces en cierres lentos (según estilo y pianista)
            val byHand = if (useHands) g.groupBy { it.hand } else mapOf(Hand.RIGHT to g)
            val roll = HashMap<ScoreNote, Double>()
            val slow = density < 3.5
            for ((_, hn) in byHand) {
                if (hn.size < 3) continue
                val span = hn.last().pitch - hn.first().pitch
                val chance = sp.rollProb * freedom * (if (slow) 1.0 else 0.3) * (if (p > 0.85 || abs(beat - climaxBeat) < 0.1) 1.5 else 0.4)
                if (span > 15 || rnd.nextDouble() < chance) {
                    val gap = 16.0 + rnd.nextDouble() * 20 * (0.6 + passion)
                    hn.forEachIndexed { k, x -> roll[x] = k * gap }
                }
            }
            // ¿la melodía está sostenida mientras se mueven otras voces? (momento para una voz interior)
            val melHere = g.any { it in melody }
            for (x in g) {
                val isMel = x in melody
                var voice = when {
                    isMel -> sp.melodyVoice
                    x in bassOf -> -0.03
                    useHands && x.hand == Hand.LEFT -> sp.accompVoice
                    else -> sp.accompVoice + 0.04
                }
                if (!isMel && x !in bassOf && innerVoice[i] && !melHere) voice += 0.16
                if (style == ProStyle.POP && useHands && x.hand == Hand.LEFT && barLen >= 4 - EPS && (abs(inBar - 1) < 0.02 || abs(inBar - 3) < 0.02)) voice += 0.05
                val contour = if (isMel) (x.pitch - melMean[i]) * 0.007 else 0.0
                var detail = 0.0
                if (x in nonChord) detail += 0.07
                if (x in resolution) detail -= 0.06
                if (x in trill) detail -= 0.12
                if (x in grace) detail -= 0.15
                if (grace.containsValue(x)) detail += 0.04
                // notas repetidas: crecen hacia donde va la melodía, nunca dos iguales
                if (isMel) melIndex[x]?.let { k ->
                    val prev = melodyLine.getOrNull(k - 1)
                    if (prev != null && prev.pitch == x.pitch) {
                        var r = 1; while (k - r - 1 >= 0 && melodyLine[k - r - 1].pitch == x.pitch) r++
                        val nextDiff = melodyLine.drop(k + 1).firstOrNull { it.pitch != x.pitch }
                        val dir = if (nextDiff == null) -1.0 else if (nextDiff.pitch > x.pitch) 1.0 else -0.6
                        detail += dir * 0.035 * min(r, 4)
                    }
                }
                val expr = globalLevel(beat) + phraseLevel[i] + arch + meter + voice + contour + 0.08 * tension + detail + finalDim +
                    gauss(rnd) * 0.03 * (1 + 0.5 * freedom)
                val vel = (x.velocity * exp(weight * expr)).roundToInt().coerceIn(6, 127)
                var on = baseOn + (if (x in trill) gauss(rnd) * 1.0 else gauss(rnd) * 3.0) + (roll[x] ?: 0.0)
                if (isMel && g.size > 1 && roll[x] == null) on -= lead * (0.6 + 0.8 * rnd.nextDouble())
                if (isMel && (style == ProStyle.POP || style == ProStyle.JAZZ)) on += 6 + rnd.nextDouble() * 8   // melodía algo relajada
                if (x in bassOf && slow && p < 0.08 && i > 0 && rnd.nextDouble() < 0.2 * freedom && style == ProStyle.ROMANTICO) on -= 20 + rnd.nextDouble() * 20
                // duración: legato, picado y articulación del estilo
                val nextMel = if (isMel) melIndex[x]?.let { melodyLine.getOrNull(it + 1) } else null
                val ioi = nextMel?.let { it.startBeat - x.startBeat }
                val endBeat = x.startBeat + x.durationBeats
                var off = ms(endBeat + micro(endBeat))
                val legato = ioi != null && x.durationBeats >= ioi * 0.9 - EPS
                val staccato = ioi != null && x.durationBeats < ioi * 0.6
                off = when {
                    style == ProStyle.BARROCO && x.durationBeats <= 0.5 + EPS && x !in trill -> on + (off - on) * (sp.shortArtic + rnd.nextDouble() * 0.08)
                    legato -> off + (12 + rnd.nextDouble() * 28) * (if (style == ProStyle.BARROCO) 0.3 else 1.0)
                    staccato -> on + (off - on) * (0.8 + rnd.nextDouble() * 0.2)
                    else -> on + (off - on) * (sp.shortArtic + 0.08 + gauss(rnd) * 0.03) - 4
                }
                played += Played(x, on, max(on + 30, off), vel)
                if (isMel) melOn[x] = on
            }
        }
        // apoyaturas breves: justo antes de su nota principal, rápidas y apoyándose en ella
        for (pl in played) {
            val main = grace[pl.note] ?: continue
            val mOn = melOn[main] ?: continue
            pl.on = mOn - (40 + rnd.nextDouble() * 30)
            pl.off = mOn + 8
        }

        // ---------- pedal (con medio pedal) y una corda
        val onsetMs = HashMap<Long, Double>()
        for (x in played) { val k = Math.round(x.note.startBeat * 96); onsetMs[k] = min(onsetMs[k] ?: Double.MAX_VALUE, x.on) }
        fun attack(beat: Double) = onsetMs[Math.round(beat * 96)] ?: ms(beat)
        val spans = proPedal(score, notes, melody, useHands, density, baseMs, sp.pedal, an, pianist.pedal)
        data class PedalMs(val down: Double, val up: Double, val depth: Int)
        val pedalSpans = ArrayList<PedalMs>()
        for ((k, s) in spans.withIndex()) {
            val down = attack(s.start) + 50 + rnd.nextDouble() * 35
            val joined = k + 1 < spans.size && abs(spans[k + 1].start - s.end) < EPS
            val up = if (joined) attack(s.end) + 12 + rnd.nextDouble() * 15 else ms(s.end) - 10 + rnd.nextDouble() * 20
            if (up > down + 80) pedalSpans += PedalMs(down, up, s.depth)
        }
        val softSpans = ArrayList<Pair<Double, Double>>()
        if (sp.unaCorda) for (i in 0 until phraseCount) {
            if (levelOfPhrase[i] * weight < -0.12 || (style == ProStyle.IMPRESIONISTA && levelOfPhrase[i] < -0.05)) {
                val a = played.filter { phraseOf(it.note.startBeat) == i }
                if (a.isEmpty()) continue
                softSpans += (a.minOf { it.on } - 40) to (a.maxOf { it.off } - 20)
            }
        }

        // ---------- sucesos
        val byPitch = played.groupBy { it.note.pitch }
        for ((_, l) in byPitch) {
            val s = l.sortedBy { it.on }
            for (k in 0 until s.size - 1) {
                if (s[k + 1].on < s[k].on + 20) { s[k + 1].on = s[k].on + 20; s[k + 1].off = max(s[k + 1].off, s[k + 1].on + 15) }
                if (s[k].off > s[k + 1].on - 4) s[k].off = max(s[k].on + 15, s[k + 1].on - 4)
            }
        }
        val events = ArrayList<PerfEvent>(played.size * 2 + pedalSpans.size * 2 + softSpans.size * 2)
        val t0 = listOfNotNull(played.minOf { it.on }, pedalSpans.minOfOrNull { it.down }, softSpans.minOfOrNull { it.first }).min()
        if (pedalOnInstrument) {
            for (p in pedalSpans) { events += PerfEvent(p.down - t0, PerfKind.PEDAL, 0, p.depth); events += PerfEvent(p.up - t0, PerfKind.PEDAL, 0, 0) }
            for ((a, z) in softSpans) { events += PerfEvent(a - t0, PerfKind.SOFT, 0, 127); events += PerfEvent(z - t0, PerfKind.SOFT, 0, 0) }
            for (x in played) { events += PerfEvent(x.on - t0, PerfKind.ON, x.note.pitch, x.vel); events += PerfEvent(x.off - t0, PerfKind.OFF, x.note.pitch, 0) }
        } else {
            // Altavoz: el pedal se imita alargando las notas (con medio pedal, solo un poco)
            val nextOn = byPitch.mapValues { (_, l) -> l.map { it.on }.sorted() }
            for (x in played) {
                var off = x.off
                val span = pedalSpans.firstOrNull { off >= it.down && off < it.up }
                if (span != null) {
                    val target = if (span.depth >= 120) span.up else min(span.up, off + 180.0 * span.depth / 127)
                    val again = nextOn[x.note.pitch]!!.firstOrNull { it > x.on + 1 }
                    off = max(x.off, if (again != null) min(target, again - 4) else target)
                }
                val soft = if (softSpans.any { x.on >= it.first && x.on < it.second }) 0.88 else 1.0
                events += PerfEvent(x.on - t0, PerfKind.ON, x.note.pitch, (x.vel * soft).roundToInt().coerceIn(1, 127))
                events += PerfEvent(off - t0, PerfKind.OFF, x.note.pitch, 0)
            }
        }
        events.sortWith(compareBy<PerfEvent>({ it.ms }, {
            when {
                it.kind == PerfKind.OFF -> 0
                (it.kind == PerfKind.PEDAL || it.kind == PerfKind.SOFT) && it.value == 0 -> 1
                it.kind == PerfKind.ON -> 3
                else -> 2
            }
        }))
        val beatTimes = onsets.sorted().map { it to ms(it) - t0 }
        return VirtuosoPlan(events, beatTimes, first, label = "${style.label} · ${pianist.name}")
    }

    /**
     * Expresión automática: parte del carácter del estilo y del pianista y la ajusta a la obra.
     * Las obras lentas y cantables, en tonalidad menor o con mucho contraste de registro piden más;
     * las rápidas y motoras, menos. Cada interpretación varía un poco (±0,06).
     */
    fun autoPassion(score: Score, style: ProStyle, pianist: Pianist, rnd: Random = Random.Default): Double {
        val styleBase = when (style) {
            ProStyle.ROMANTICO -> 0.75; ProStyle.IMPRESIONISTA -> 0.6; ProStyle.VALS -> 0.55; ProStyle.JAZZ -> 0.55
            ProStyle.POP -> 0.5; ProStyle.CLASICO -> 0.45; ProStyle.BARROCO -> 0.35; ProStyle.AUTO -> 0.5
        }
        val notes = score.notes
        if (notes.isEmpty()) return styleBase
        val first = notes.minOf { it.startBeat }
        val end = notes.maxOf { it.startBeat + it.durationBeats }
        val secs = max(1.0, (score.beatToMs(end) - score.beatToMs(first)) / 1000)
        val density = notes.map { it.startBeat }.distinct().size / secs
        var p = styleBase * 0.55 + pianist.passion * 0.45
        p += when { density < 2.5 -> 0.08; density > 6 -> -0.1; density > 4.5 -> -0.05; else -> 0.0 }
        if (score.minor) p += 0.04
        val range = notes.maxOf { it.pitch } - notes.minOf { it.pitch }
        if (range >= 48) p += 0.05
        p += (rnd.nextDouble() * 2 - 1) * 0.06
        return p.coerceIn(0.15, 0.95)
    }

    // ===================================================================== análisis

    private val TEMPLATES = listOf(
        "" to setOf(0, 4, 7), "m" to setOf(0, 3, 7), "dim" to setOf(0, 3, 6), "aug" to setOf(0, 4, 8),
        "7" to setOf(0, 4, 7, 10), "maj7" to setOf(0, 4, 7, 11), "m7" to setOf(0, 3, 7, 10), "m7b5" to setOf(0, 3, 6, 10),
        "sus4" to setOf(0, 5, 7),
    )

    fun chordPcs(c: ChordSeg): Set<Int> = (TEMPLATES.firstOrNull { it.first == c.quality }?.second ?: setOf(0, 4, 7)).map { (it + c.root) % 12 }.toSet()

    private fun melodyOf(notes: List<ScoreNote>, useHands: Boolean): Set<ScoreNote> {
        val out = HashSet<ScoreNote>()
        for ((_, g) in notes.groupBy { Math.round(it.startBeat * 96) }) {
            val upper = if (useHands) g.filter { it.hand == Hand.RIGHT } else g
            upper.maxByOrNull { it.pitch }?.let { out += it }
        }
        return out
    }

    /** Entiende la obra: tonalidad, acordes, cadencias, frases, repeticiones, secciones, clímax y estilo. */
    fun analyze(score: Score, wanted: ProStyle = ProStyle.AUTO): ProAnalysis {
        val notes = score.notes.sortedWith(compareBy({ it.startBeat }, { it.pitch }))
        val first = notes.first().startBeat
        val end = notes.maxOf { it.startBeat + it.durationBeats }
        val lastOnset = notes.last().startBeat
        val useHands = notes.any { it.hand == Hand.LEFT } && notes.any { it.hand == Hand.RIGHT }
        val melody = melodyOf(notes, useHands)
        val melodyLine = melody.sortedBy { it.startBeat }

        // ---- tonalidad
        val (tonic, minor) = if (score.keyFifths != null) {
            val maj = ((score.keyFifths * 7) % 12 + 12) % 12
            if (score.minor) (maj + 9) % 12 to true else maj to false
        } else findKey(notes)
        val scale = if (minor) setOf(0, 2, 3, 5, 7, 8, 10, 11).map { (it + tonic) % 12 }.toSet()
        else setOf(0, 2, 4, 5, 7, 9, 11).map { (it + tonic) % 12 }.toSet()

        // ---- acordes (ventanas de un pulso, se unen las iguales)
        val raw = ArrayList<ChordSeg>()
        var b = kotlin.math.floor(first)
        var prev: Pair<Int, String>? = null
        val active = notes.toMutableList()
        while (b < end - EPS) {
            val e = b + 1.0
            val w = DoubleArray(12)
            var low: ScoreNote? = null
            for (x in active) {
                if (x.startBeat >= e) break
                val ov = min(e, x.startBeat + x.durationBeats) - max(b, x.startBeat)
                if (ov <= 0) continue
                w[x.pitch % 12] += ov * (if (x.startBeat >= b - EPS) 1.0 else 0.6)
                if (low == null || x.pitch < low.pitch) low = x
            }
            active.removeAll { it.startBeat + it.durationBeats <= b }
            if (low != null) w[low.pitch % 12] += w.sum() * 0.35
            val total = w.sum()
            val best = if (total <= EPS) prev else {
                var bs = -1e9; var bc: Pair<Int, String>? = null
                for (r in 0 until 12) for ((q, t) in TEMPLATES) {
                    var sc = 0.0
                    for (pc in 0 until 12) if ((pc - r + 12) % 12 in t) sc += w[pc] else sc -= 0.6 * w[pc]
                    sc -= 0.06 * total * (t.size - 3)
                    if (q == "aug" || q == "sus4") sc -= 0.08 * total
                    if (prev != null && prev.first == r && prev.second == q) sc += 0.05 * total
                    if (low != null && low.pitch % 12 == r) sc += 0.05 * total
                    if (sc > bs) { bs = sc; bc = r to q }
                }
                bc
            }
            if (best != null) {
                if (raw.isNotEmpty() && raw.last().root == best.first && raw.last().quality == best.second && abs(raw.last().end - b) < EPS)
                    raw[raw.lastIndex] = raw.last().copy(end = e)
                else raw += chordSeg(b, e, best.first, best.second, tonic, minor, scale)
            }
            prev = best
            b = e
        }
        // ---- cadencias y sorpresas
        val cadences = ArrayList<Cadence>()
        for (k in 1 until raw.size) {
            val a = raw[k - 1]; val c = raw[k]
            val bar = score.measureOf(c.start + EPS)
            val strong = abs(c.start - score.measureStart(bar)) < 0.02 || abs(c.start - score.measureStart(bar) - score.measureLength(bar) / 2) < 0.02
            val tonicC = c.degree == 0 && c.quality in setOf("", "m", "maj7")
            when {
                a.degree == 7 && tonicC -> cadences += Cadence(c.start, if (strong) 1.0 else 0.75, "perfecta")
                a.degree == 5 && tonicC && strong -> cadences += Cadence(c.start, 0.7, "plagal")
                a.degree == 7 && (c.degree == 9 || c.degree == 8) -> { cadences += Cadence(c.start, 0.4, "rota"); c.surprise = true }
                c.degree == 7 && strong && (c.end - c.start) >= 1.0 - EPS && melodyLine.any { abs(it.startBeat - c.start) < 0.05 && it.durationBeats >= 1.0 - EPS } ->
                    cadences += Cadence(c.start, 0.6, "semicadencia")
            }
            // acorde sorpresa: raíz fuera de la tonalidad, que dura y que llega desde la tonalidad (como mucho uno cada dos compases)
            val lastSurprise = raw.subList(0, k).lastOrNull { it.surprise }?.start ?: -1e9
            if (!c.inKey && c.root !in scale && a.inKey && (c.end - c.start) >= 2.0 - EPS && c.start - lastSurprise >= 2 * score.measureLengthBeats) c.surprise = true
        }

        // ---- frases
        val firstBar = max(1, score.measureOf(first + EPS))
        val lastBar = max(firstBar, score.measureOf(max(first, end - 0.01)))
        val barMs = (score.beatToMs(score.measureStart(firstBar + 1)) - score.beatToMs(score.measureStart(firstBar))).coerceAtLeast(1.0)
        val target = (10000 / barMs).roundToInt().coerceIn(2, 8).let { if (it >= 6) 8 else if (it >= 3) 4 else 2 }
        fun barEndScore(bar: Int): Double {
            val e = score.measureStart(bar + 1)
            val s = score.measureStart(bar)
            var sc = cadences.filter { it.beat >= s - EPS && it.beat < e - EPS }.maxOfOrNull { it.strength } ?: 0.0
            // cadencia que llega justo en la barra siguiente (frase que se encadena con la próxima)
            cadences.firstOrNull { abs(it.beat - e) < EPS }?.let { sc = max(sc, 0.7 * it.strength) }
            val lastMel = melodyLine.lastOrNull { it.startBeat < e - EPS }
            if (lastMel != null) {
                if (lastMel.startBeat + lastMel.durationBeats < e - 0.25) sc += 0.5                // silencio antes de la barra
                else if (lastMel.durationBeats >= 1.5 && lastMel.startBeat >= s - EPS) sc += 0.3  // nota larga
            }
            val nextMel = melodyLine.firstOrNull { it.startBeat >= e - EPS }
            if (nextMel != null && lastMel != null && nextMel.startBeat - (lastMel.startBeat + lastMel.durationBeats) > 0.4) sc += 0.2
            return sc
        }
        val bounds = arrayListOf(first)
        var at = firstBar
        while (at + 1 <= lastBar) {
            var bestBar = -1; var bestSc = -1.0
            for (len in 2..8) {
                val bar = at + len - 1
                if (bar >= lastBar) break
                var sc = barEndScore(bar)
                // una cadencia clara (o cadencia y respiración) cierra la frase en cuanto tiene un tamaño razonable
                if (sc >= 1.0 && len >= max(2, target / 2) && len % 2 == 0) { bestBar = bar; bestSc = 9.0; break }
                if (len == target) sc += 0.35
                if (len == target * 2 || len * 2 == target) sc += 0.1
                if (len % 2 == 1) sc -= 0.25
                if (sc > bestSc + 1e-9) { bestSc = sc; bestBar = bar }
            }
            if (bestBar < 0 || bestSc < 0.3) bestBar = min(lastBar - 1, at + target - 1)
            if (bestBar < at) break
            val nb = score.measureStart(bestBar + 1)
            if (lastBar - bestBar < 2 || nb >= lastOnset - EPS) break   // lo que queda es demasiado corto: se une a la última frase
            bounds += nb
            at = bestBar + 1
        }
        bounds += max(end, lastOnset + EPS)
        val phraseCount = bounds.size - 1

        // ---- repeticiones y secciones
        fun fingerprint(i: Int): List<Pair<Int, Int>> {
            val m = melodyLine.filter { it.startBeat >= bounds[i] - EPS && it.startBeat < bounds[i + 1] - EPS }.take(17)
            return (0 until m.size - 1).map { (m[it + 1].pitch - m[it].pitch) to ((m[it + 1].startBeat - m[it].startBeat) * 4).roundToInt() }
        }
        val fps = (0 until phraseCount).map { fingerprint(it) }
        val labels = IntArray(phraseCount)
        val repeats = IntArray(phraseCount)
        var nextLabel = 0
        for (i in 0 until phraseCount) {
            var lab = -1
            for (j in 0 until i) if (fps[i].size >= 3 && sim(fps[i], fps[j]) >= 0.75) { lab = labels[j]; break }
            if (lab < 0) { labels[i] = nextLabel++ } else { labels[i] = lab; repeats[i] = (0 until i).count { labels[it] == lab } }
        }
        val sectionStart = BooleanArray(phraseCount) { i ->
            i == 0 || (labels[i] != labels[i - 1] && (repeats[i] == 0 && repeats[i - 1] > 0 || labels[i] == labels[0] && i > 1))
        }

        // ---- clímax
        val pot = DoubleArray(phraseCount) { i ->
            val m = melodyLine.filter { it.startBeat >= bounds[i] - EPS && it.startBeat < bounds[i + 1] - EPS }
            val ns = notes.filter { it.startBeat >= bounds[i] - EPS && it.startBeat < bounds[i + 1] - EPS }
            val secs = max(0.3, (score.beatToMs(bounds[i + 1]) - score.beatToMs(bounds[i])) / 1000)
            val ten = raw.filter { it.start >= bounds[i] - EPS && it.start < bounds[i + 1] - EPS }.map { it.tension }.average().let { if (it.isNaN()) 0.0 else it }
            (m.maxOfOrNull { it.pitch } ?: 60) / 12.0 * 0.4 + ns.size / secs * 0.08 + ns.map { it.velocity }.average().let { if (it.isNaN()) 64.0 else it } / 32.0 * 0.3 + ten * 0.4
        }
        val climax = (0 until phraseCount).maxByOrNull { i ->
            val pos = ((bounds[i] + bounds[i + 1]) / 2 - first) / max(EPS, end - first)
            pot[i] * (0.75 + 0.25 * exp(-((pos - 0.7) / 0.25).let { it * it }))
        } ?: 0

        val style = if (wanted != ProStyle.AUTO) wanted else detectStyle(score, notes, useHands, melodyLine, raw)
        return ProAnalysis(tonic, minor, bounds, labels.toList(), repeats.toList(), sectionStart.toList(), climax, raw, cadences, style)
    }

    private fun sim(a: List<Pair<Int, Int>>, b: List<Pair<Int, Int>>): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        val m = min(a.size, b.size)
        var same = 0
        for (k in 0 until m) if (a[k] == b[k]) same++
        return same.toDouble() / max(a.size, b.size)
    }

    private fun chordSeg(b: Double, e: Double, root: Int, q: String, tonic: Int, minor: Boolean, scale: Set<Int>): ChordSeg {
        val deg = (root - tonic + 12) % 12
        val pcs = (TEMPLATES.first { it.first == q }.second).map { (it + root) % 12 }
        val inKey = pcs.all { it in scale }
        var t = when (deg) {
            0 -> 0.0
            9, 8 -> 0.25
            4, 3 -> 0.3
            5 -> 0.35
            2 -> 0.45
            7 -> 0.65
            11, 10 -> 0.7
            else -> 0.7
        }
        if (q == "7" && deg == 7) t += 0.1
        if (q == "dim" || q == "m7b5") t += 0.1
        if (q == "aug") t = 0.8
        if (!inKey) t = max(t, 0.7)
        return ChordSeg(b, e, root, q, deg, t.coerceIn(0.0, 1.0), inKey)
    }

    /** Krumhansl-Schmuckler: tonalidad más probable según cuánto suena cada nota. */
    private fun findKey(notes: List<ScoreNote>): Pair<Int, Boolean> {
        val maj = doubleArrayOf(6.35, 2.23, 3.48, 2.33, 4.38, 4.09, 2.52, 5.19, 2.39, 3.66, 2.29, 2.88)
        val min = doubleArrayOf(6.33, 2.68, 3.52, 5.38, 2.60, 3.53, 2.54, 4.75, 3.98, 2.69, 3.34, 3.17)
        val h = DoubleArray(12)
        for (x in notes) h[x.pitch % 12] += x.durationBeats
        var best = -1e9; var res = 0 to false
        for (r in 0 until 12) for ((prof, isMin) in listOf(maj to false, min to true)) {
            val c = corr(DoubleArray(12) { h[(it + r) % 12] }, prof)
            if (c > best) { best = c; res = r to isMin }
        }
        return res
    }

    private fun corr(a: DoubleArray, b: DoubleArray): Double {
        val ma = a.average(); val mb = b.average()
        var num = 0.0; var da = 0.0; var db = 0.0
        for (i in a.indices) { num += (a[i] - ma) * (b[i] - mb); da += (a[i] - ma).let { it * it }; db += (b[i] - mb).let { it * it } }
        return if (da <= 0 || db <= 0) 0.0 else num / sqrt(da * db)
    }

    /** Deduce el estilo por el título y, si no lo dice, por el compás, la textura, el ritmo y la armonía. */
    private fun detectStyle(score: Score, notes: List<ScoreNote>, useHands: Boolean, melody: List<ScoreNote>, chords: List<ChordSeg>): ProStyle {
        val t = score.title.lowercase()
        fun has(vararg w: String) = w.any { it in t }
        when {
            has("vals", "waltz", "valse", "walzer") -> return ProStyle.VALS
            has("jazz", "blues", "swing", "boogie", "ragtime") -> return ProStyle.JAZZ
            has("fuga", "fugue", "invenci", "invention", "sinfonía", "sinfonia ", "menuet", "minuet", "minueto", "gavot", "bourr", "sarab", "zarab", "giga", "gigue", "bach", "händel", "handel", "rameau", "scarlatti", "couperin", "pachelbel") -> return ProStyle.BARROCO
            has("clair de lune", "arabesque", "rêverie", "reverie", "gymnop", "gnossi", "debussy", "satie", "ravel", "pavane") -> return ProStyle.IMPRESIONISTA
            has("nocturn", "romanz", "romance", "träumerei", "traumerei", "liebes", "chopin", "schumann", "liszt", "brahms", "tchaik", "grieg", "mendelssohn", "rachmaninov", "balada", "ballade") -> return ProStyle.ROMANTICO
            has("sonatina", "sonata", "mozart", "haydn", "clementi", "kuhlau", "diabelli", "rondó", "rondo", "beethoven") -> return ProStyle.CLASICO
        }
        val firstBar = max(1, score.measureOf(notes.first().startBeat + EPS))
        val lastBar = max(firstBar, score.measureOf(notes.maxOf { it.startBeat + it.durationBeats } - EPS))
        val bars = (firstBar..lastBar).toList()
        // vals: compás de 3, bajo en el 1 y acorde en el 2 y el 3
        if (abs(score.measureLengthBeats - 3.0) < 0.01 && useHands) {
            var ok = 0
            for (bar in bars) {
                val s = score.measureStart(bar)
                val lh = notes.filter { it.hand == Hand.LEFT && it.startBeat >= s - EPS && it.startBeat < s + 3 - EPS }
                val b1 = lh.filter { abs(it.startBeat - s) < 0.05 }
                val b2 = lh.filter { abs(it.startBeat - s - 1) < 0.05 }
                val b3 = lh.filter { abs(it.startBeat - s - 2) < 0.05 }
                if (b1.isNotEmpty() && b2.size >= 2 && (b3.size >= 2 || b3.isEmpty()) && b1.minOf { it.pitch } < b2.minOf { it.pitch }) ok++
            }
            if (ok > bars.size * 0.5) return ProStyle.VALS
        }
        val secs = max(1.0, (score.beatToMs(notes.maxOf { it.startBeat + it.durationBeats }) - score.beatToMs(notes.first().startBeat)) / 1000)
        val density = notes.map { it.startBeat }.distinct().size / secs
        val groups = notes.groupBy { Math.round(it.startBeat * 96) }
        val avgSim = groups.values.map { it.size }.average()
        // contrapunto: dos líneas sueltas que se mueven a la vez, casi sin acordes
        if (useHands && avgSim < 1.9) {
            val lhSingles = groups.values.count { g -> g.count { it.hand == Hand.LEFT } == 1 }
            if (lhSingles > groups.size * 0.45 && chords.count { !it.inKey } < chords.size * 0.15) return ProStyle.BARROCO
        }
        // bajo Alberti: la izquierda en corcheas o semicorcheas rotas (grave, agudo, medio, agudo)
        if (useHands) {
            val lh = notes.filter { it.hand == Hand.LEFT }.sortedBy { it.startBeat }
            var alb = 0
            for (k in 0 until lh.size - 3) {
                val a = lh[k]; val b2 = lh[k + 1]; val c = lh[k + 2]; val d = lh[k + 3]
                if (a.durationBeats <= 0.5 + EPS && a.pitch < c.pitch && c.pitch < b2.pitch && b2.pitch == d.pitch) alb++
            }
            if (alb > lh.size * 0.12) return ProStyle.CLASICO
        }
        // síncopas frecuentes y patrones repetidos = pop
        val synco = melody.count { m ->
            val bar = score.measureOf(m.startBeat + EPS)
            val inBar = m.startBeat - score.measureStart(bar)
            val frac = inBar - kotlin.math.floor(inBar + EPS)
            frac > 0.1 && m.startBeat + m.durationBeats > kotlin.math.ceil(m.startBeat + EPS) + 0.2
        }
        if (density >= 4.5) return ProStyle.POP          // vivo y de pulso constante (canciones, videojuegos)
        if (density >= 3.5) return if (synco > melody.size * 0.12) ProStyle.POP else ProStyle.CLASICO
        val wideLh = useHands && bars.count { bar ->
            val s = score.measureStart(bar); val e = score.measureStart(bar + 1)
            val lh = notes.filter { it.hand == Hand.LEFT && it.startBeat >= s - EPS && it.startBeat < e - EPS }
            lh.size >= 3 && lh.maxOf { it.pitch } - lh.minOf { it.pitch } >= 12
        } > bars.size * 0.4
        if (density < 3.5 && (wideLh || chords.count { !it.inKey } > chords.size * 0.12)) return ProStyle.ROMANTICO
        return ProStyle.ROMANTICO
    }

    // ===================================================================== pedal

    /** Tramo de pedal en pulsos con su profundidad (127 entero, menos = medio pedal). */
    class PedalSpanPro(val start: Double, val end: Double, val depth: Int)

    /**
     * Pedal según el estilo:
     * - barroco: solo en las llegadas de cadencia y el acorde final;
     * - clásico/vals: armónico (cambia con el acorde, el bajo, el compás y antes de choques);
     * - romántico: armónico y generoso; las notas de paso se resuelven con medio pedal en vez de quitarlo;
     * - impresionista: envolvente, solo cambia con el bajo/acorde y usa medio pedal en los roces;
     * - pop: cambia con cada acorde; jazz: ligero (medio pedal).
     * Si el MIDI trae pedal, solo se pone donde el MIDI lo pone (y se limpia igual).
     */
    private fun proPedal(score: Score, notes: List<ScoreNote>, melody: Set<ScoreNote>, useHands: Boolean, density: Double,
                         baseMs: (Double) -> Double, kind: String, an: ProAnalysis, generosity: Double): List<PedalSpanPro> {
        val endAll = notes.maxOf { it.startBeat + it.durationBeats }
        if (kind == "barroco") {
            val out = ArrayList<PedalSpanPro>()
            for (c in an.cadences.filter { it.strength >= 0.7 } + Cadence(notes.last().startBeat, 1.0, "final")) {
                val chord = an.chords.firstOrNull { c.beat >= it.start - EPS && c.beat < it.end - EPS } ?: continue
                val e = if (c.kind == "final") endAll else chord.end
                if (baseMs(e) - baseMs(c.beat) >= 300) out += PedalSpanPro(c.beat, e, 100)
            }
            return out.sortedBy { it.start }.distinctBy { Math.round(it.start * 96) }
        }
        val zones: List<Pair<Double, Double>> = if (score.pedal.isNotEmpty()) {
            score.pedal.map { it.startBeat to it.endBeat }.filter { it.second > it.first + EPS }.sortedBy { it.first }
        } else {
            if (density > 7.5 * generosity && kind != "envolvente") return emptyList()
            val mel = melody.sortedBy { it.startBeat }
            var shortCount = 0; var total = 0
            for (k in 0 until mel.size - 1) {
                val ioi = mel[k + 1].startBeat - mel[k].startBeat
                if (ioi <= EPS) continue
                total++
                if (mel[k].durationBeats < ioi * 0.6) shortCount++
            }
            if (total > 0 && shortCount > total * 0.35 * generosity) return emptyList()
            listOf(notes.first().startBeat to endAll)
        }
        val soft = kind == "generoso" || kind == "envolvente"
        val full = if (kind == "ligero") 80 else 127
        val groups = notes.groupBy { Math.round(it.startBeat * 96) }.toSortedMap().values.toList()
        fun chordAt(beat: Double) = an.chords.lastOrNull { beat >= it.start - EPS }
        val out = ArrayList<PedalSpanPro>()
        for ((za, zz) in zones) {
            var start = -1.0
            var depth = full
            val pcs = HashSet<Int>()
            var bassPc = -1
            var bassLow = 999
            val lows = HashSet<Int>()
            var lastMel: Int? = null
            var lastEnd = 0.0
            var bar = -1
            var chord: ChordSeg? = null
            fun close(at: Double) {
                if (start >= 0) {
                    val e = min(at, max(lastEnd, start + 0.25))
                    if (baseMs(e) - baseMs(start) >= 300) out += PedalSpanPro(start, e, depth)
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
                val ch = chordAt(t)
                var change = start < 0 || (b != bar && kind != "envolvente") || (b != bar && kind == "envolvente" && ch !== chord)
                var half = false
                if (!change && t > lastEnd + 0.5) change = true
                if (!change && bassNote != null && bassNote.pitch <= bassLow + 4 && bassNote.pitch % 12 != bassPc) change = true
                if (!change && ch != null && chord != null && ch !== chord && (ch.root != chord.root || ch.quality != chord.quality)) change = true
                if (!change && gPcs.any { p -> pcs.any { q -> (p - q + 12) % 12 == 1 || (q - p + 12) % 12 == 1 } }) {
                    if (kind == "envolvente" && g.all { it.pitch >= 60 }) half = true else change = true
                }
                // nota de paso en la melodía: se cambia el pedal (en impresionista, medio pedal; en romántico, medio pedal
                // solo si la nota es larga y aguda, donde el roce queda bonito y no enturbia)
                if (!change && melNote != null && lastMel != null && abs(melNote.pitch - lastMel!!) in 1..2) {
                    if (kind == "envolvente" || (soft && melNote.pitch >= 72 && melNote.durationBeats >= 1.0 - EPS)) half = true else change = true
                }
                if (!change && g.any { it.pitch < 52 && it.pitch !in lows }) change = true
                if (change) {
                    close(t)
                    start = t; pcs.clear(); lows.clear(); bassPc = -1; bassLow = 999; lastMel = null; lastEnd = t; bar = b; chord = ch; depth = full
                } else if (half && depth > 75) {
                    // a partir de aquí, medio pedal: se cierra el pedal entero y sigue uno a medias
                    close(t)
                    start = t; depth = if (kind == "envolvente") 85 else 72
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

    private fun gauss(r: Random): Double {
        val u = r.nextDouble().coerceAtLeast(1e-12)
        val v = r.nextDouble()
        return (sqrt(-2 * kotlin.math.ln(u)) * kotlin.math.cos(2 * PI * v)).coerceIn(-3.0, 3.0)
    }
}
