package com.pianopro.core.eval

import com.pianopro.core.fingering.HandEase
import com.pianopro.core.model.Hand
import com.pianopro.core.model.Score
import com.pianopro.core.model.ScoreNote
import com.pianopro.core.model.pitchName
import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.sqrt

@Serializable
enum class EvalKind {
    PIEZA, TECNICA,
    /** Leída sin ensayar: cuentan el pulso y no pararse; en las notas se admite hasta un 10 % de fallos. */
    PRIMERA_VISTA,
}

@Serializable
data class Criterion(
    val id: String,
    val nombre: String,
    /** Nota 0-10, o null si no se puede valorar en esta pieza. */
    val nota: Double?,
    val peso: Double,
    val detalle: String,
)

@Serializable
enum class NoteStatus { CORRECTA, EQUIVOCADA, OMITIDA }

/** Qué fue cada nota tocada respecto a la partitura. */
@Serializable
enum class PlayedStatus { CORRECTA, EQUIVOCADA, DE_MAS }

/**
 * Nota tocada colocada sobre la partitura (en pulsos de negra).
 * [esperada] = índice de la nota de la partitura con la que se emparejó (-1 si es de más).
 * [desfase] = adelanto (<0) o retraso (>0) en pulsos respecto al pulso del alumno.
 */
@Serializable
data class PlayedMark(
    val pitch: Int,
    val beat: Double,
    val durBeats: Double,
    val hand: Hand,
    val estado: PlayedStatus,
    val esperada: Int = -1,
    val desfase: Double = 0.0,
    /** Cuándo se pulsó la tecla en la grabación (ms). */
    val ms: Double = 0.0,
)

@Serializable
data class EvaluationResult(
    val nota: Double,
    val calificacion: String,
    val aprobado: Boolean,
    /** Superado = cuenta para avanzar en el programa (ver [Evaluator.evaluate], apartado «Superar»). */
    val superado: Boolean,
    val criterios: List<Criterion>,
    val problemas: List<String>,
    val consejos: List<String>,
    val fortalezas: List<String>,
    val notasEsperadas: Int,
    val notasCorrectas: Int,
    val notasEquivocadas: Int,
    val notasOmitidas: Int,
    val notasDeMas: Int,
    val tempoTocado: Double,
    val tempoObjetivo: Double,
    val cobertura: Double,
    /** Estado de cada nota esperada (en el orden de la partitura evaluada). */
    val estadoNotas: List<NoteStatus> = emptyList(),
    /** Desfase rítmico (en pulsos) de cada nota esperada bien tocada; null si no se tocó bien. */
    val desfases: List<Double?> = emptyList(),
    /** Lo que ha tocado el alumno, colocado sobre la partitura. */
    val tocadas: List<PlayedMark> = emptyList(),
    /** Por qué no cuenta como superada (vacío si está superada). */
    val motivosNoSuperado: List<String> = emptyList(),
    /** Superada sin un solo fallo. */
    val dominada: Boolean = false,
    /** Lo exigente que es la pieza y cuántos fallos se admiten en ella. */
    val exigencia: Exigencia = Exigencia.MUY_SENCILLA,
    val fallosAdmitidos: Int = 0,
    /** Notas falladas que cuentan (equivocadas, sin tocar y claramente de más). */
    val fallos: Int = 0,
    /** Dónde están los fallos (pulsos de la partitura): sirve para ver si en el siguiente intento se repiten. */
    val sitiosFallo: List<Double> = emptyList(),
    /** Notas interiores que se han dejado en acordes que la mano no abarca (índices en [estadoNotas]): no son un fallo. */
    val perdonadas: List<Int> = emptyList(),
    /** Compases en los que se ha parado. */
    val parones: List<Int> = emptyList(),
    /** La última nota se ha soltado mucho antes de tiempo. */
    val finalCortado: Boolean = false,
) {
    /**
     * «3 fallos: 1 nota equivocada, 1 sin tocar y 1 de más». No se dice «de N notas»: las de más no están en la partitura
     * y podrían salir más fallos que notas.
     */
    fun textoFallos(): String {
        val deMas = (fallos - notasEquivocadas - notasOmitidas).coerceAtLeast(0)
        val partes = listOfNotNull(
            if (notasEquivocadas > 0) "$notasEquivocadas equivocada${if (notasEquivocadas == 1) "" else "s"}" else null,
            if (notasOmitidas > 0) "$notasOmitidas sin tocar" else null,
            if (deMas > 0) "$deMas de más" else null,
        )
        val lista = if (partes.size < 2) partes.joinToString() else partes.dropLast(1).joinToString(", ") + " y " + partes.last()
        return "$fallos fallo${if (fallos == 1) "" else "s"}" + if (lista.isEmpty()) "" else " ($lista)"
    }
}

/**
 * Motor de evaluación. Compara una interpretación (MIDI) con la partitura y puntúa con criterios
 * inspirados en los de los conservatorios (notas/lectura, pulso y ritmo, velocidad, articulación,
 * coordinación de manos, dinámica, regularidad del sonido y pedal).
 */
object Evaluator {

    const val NOTA_SUPERADO = 7.0
    const val TEMPO_MINIMO_SUPERADO = 0.8
    /** A partir de este desfase (en pulsos) la nota se marca como «fuera de tiempo» en la partitura. */
    const val DESFASE_MARCADO = 0.2

    /** Un parón: la mano se detiene más de esto (ms) y de [PARON_PULSOS] por encima de lo que pide la partitura. */
    const val PARON_MS = 1200.0
    const val TEMPO_MINIMO_PRIMERA_VISTA = 0.7
    fun fallosPrimeraVista(notas: Int) = maxOf(1, (notas * 0.10 + 0.5).toInt())
    const val PARON_PULSOS = 1.5

    private class Match(val e: Int, val p: Int)

    /** Un arpegio más lento que esto (ms) ya no es un acorde arpegiado. */
    private const val ARPEGIO_MS = 600.0

    /**
     * En los acordes arpegiados que [ease] admite, solo cuenta para el pulso y la coordinación la nota que cae con la otra
     * mano (o en el pulso). Devuelve las demás, cada una con la que manda en su acorde.
     */
    private fun rolledNotes(ease: HandEase, exp: List<ScoreNote>, pl: List<PlayedNote>, correct: List<Match>, map: TimeMap): Map<Int, Int> {
        if (ease.rollable.isEmpty()) return emptyMap()
        val byNote = correct.associateBy { exp[it.e] }
        val byBeat = correct.groupBy { (exp[it.e].startBeat * 1000).roundToInt() }
        val out = HashMap<Int, Int>()
        for (chord in ease.rollable) {
            val ms = chord.mapNotNull { byNote[it] }.sortedBy { pl[it.p].onsetMs }
            if (ms.size < 2 || pl[ms.last().p].onsetMs - pl[ms.first().p].onsetMs > ARPEGIO_MS) continue
            val e = exp[ms[0].e]
            val other = byBeat[(e.startBeat * 1000).roundToInt()].orEmpty().filter { exp[it.e].hand != e.hand && exp[it.e] !in chord }
            val main = if (other.isNotEmpty()) { val t = other.map { pl[it.p].onsetMs }.average(); ms.minBy { abs(pl[it.p].onsetMs - t) } }
            else {
                // Sin la otra mano: el bajo en la izquierda y la melodía en la derecha, salvo que la otra punta caiga mucho mejor
                val usual = if (e.hand == Hand.RIGHT) ms.last() else ms.first()
                val opposite = if (e.hand == Hand.RIGHT) ms.first() else ms.last()
                fun off(m: Match) = abs(map.timeToBeat(pl[m.p].onsetMs) - e.startBeat)
                if (off(opposite) < off(usual) * 0.5) opposite else usual
            }
            for (m in ms) if (m !== main) out[m.e] = main.e
        }
        return out
    }

    /**
     * [ease] = lo que se admite en los acordes que la mano del alumno no abarca (ver [HandEase]).
     * [fallosAnteriores] = sitios (pulsos) donde se falló en el intento anterior de esta misma pieza.
     * [finalLibre] = compases del final en los que pararse no cuenta (retener el final es normal); en un trozo de una obra, 0. */
    fun evaluate(score: Score, perf: Performance, kind: EvalKind = EvalKind.PIEZA, targetTempo: Double = score.baseTempo,
                 fallosAnteriores: List<Double> = emptyList(), ease: HandEase = HandEase.NONE, finalLibre: Int = 2): EvaluationResult {
        // Un unísono (las dos manos en la misma tecla a la vez) es una sola tecla: se evalúa una vez y vale para las dos notas
        val exp = score.notes.sortedWith(compareBy({ it.startBeat }, { it.pitch }))
        val key = exp.map { it.pitch to Math.round(it.startBeat * 96) }
        val keep = exp.indices.groupBy { key[it] }.values.map { g -> g.maxBy { exp[it].durationBeats } }.sorted()
        if (keep.size == exp.size) return evaluateKeys(score, perf, kind, targetTempo, fallosAnteriores, ease, finalLibre)
        val r = evaluateKeys(score.copy(notes = keep.map { exp[it] }), perf, kind, targetTempo, fallosAnteriores, ease, finalLibre)
        if (r.estadoNotas.size != keep.size) return r
        val at = HashMap<Pair<Int, Long>, Int>(); keep.forEachIndexed { k, i -> at[key[i]] = k }
        val forgiven = r.perdonadas.toSet()
        return r.copy(estadoNotas = exp.indices.map { r.estadoNotas[at.getValue(key[it])] }, desfases = exp.indices.map { r.desfases[at.getValue(key[it])] },
            perdonadas = exp.indices.filter { at.getValue(key[it]) in forgiven },
            tocadas = r.tocadas.map { if (it.esperada < 0) it else it.copy(esperada = keep[it.esperada]) })
    }

    private fun evaluateKeys(score: Score, perf: Performance, kind: EvalKind, targetTempo: Double, fallosAnteriores: List<Double>, ease: HandEase, finalLibre: Int): EvaluationResult {
        val exp = score.notes.sortedWith(compareBy({ it.startBeat }, { it.pitch }))
        val played = clusterSort(perf.notes)
        if (exp.isEmpty()) error("Partitura vacía")
        if (played.size < 2) return empty(exp.size, targetTempo, if (played.isEmpty()) "No se ha detectado ninguna nota. Comprueba la conexión del piano." else "Solo se ha detectado una nota.")

        // ---------- 1. Alineamiento ----------
        val dpMatches = dpAlign(exp, played)
        var map = TimeMap.fit(dpMatches.map { exp[it.e].startBeat to played[it.p].onsetMs }, targetTempo)
        var res = windowMatch(exp, played, map)
        repeat(2) {
            val rolled = rolledNotes(ease, exp, played, res.correct, map)
            if (res.correct.size >= 3) map = TimeMap.fit(res.correct.filter { it.e !in rolled }.map { exp[it.e].startBeat to played[it.p].onsetMs }, targetTempo)
            res = windowMatch(exp, played, map)
        }
        // Notas que el orden empareja y el tempo no (un cambio brusco, al volver de un parón): están tocadas, solo que a destiempo
        val taken = (res.correct + res.wrong).let { l -> l.mapTo(HashSet()) { it.e } to l.mapTo(HashSet()) { it.p } }
        val late = dpMatches.filter { it.e !in taken.first && it.p !in taken.second && abs(map.timeToBeat(played[it.p].onsetMs) - exp[it.e].startBeat) < 2.0 }
        val correct = if (late.isEmpty()) res.correct else (res.correct + late).sortedBy { it.e }
        val wrong = res.wrong
        val rolled = rolledNotes(ease, exp, played, correct, map)
        val matchedExp = BooleanArray(exp.size)
        correct.forEach { matchedExp[it.e] = true }; wrong.forEach { matchedExp[it.e] = true }
        val usedPlayed = BooleanArray(played.size)
        correct.forEach { usedPlayed[it.p] = true }; wrong.forEach { usedPlayed[it.p] = true }

        // Notas de más: solo las que caen dentro del tramo interpretado (se ignora lo tocado antes de empezar o después de acabar)
        val anchorsT = (correct + wrong).map { played[it.p].onsetMs }
        val tFirst = (anchorsT.minOrNull() ?: 0.0) - 300
        val tLast = (anchorsT.maxOrNull() ?: 0.0) + 300
        val extraIdx = played.indices.filter { !usedPlayed[it] && played[it].onsetMs in tFirst..tLast }
        val untouched = exp.indices.filter { !matchedExp[it] }
        val forgiven = if (ease.droppable.isEmpty() || untouched.isEmpty()) emptyList() else {
            val missing = untouched.mapTo(HashSet()) { exp[it] }
            val ok = ease.droppable.mapNotNullTo(HashSet()) { it.forgiven(missing) }
            untouched.filter { exp[it] in ok }
        }
        val missedIdx = untouched - forgiven.toSet()

        val n = exp.size
        val c = correct.size
        val w = wrong.size
        val x = extraIdx.size
        val lastBeatPlayed = (correct + wrong).maxOfOrNull { exp[it.e].startBeat } ?: 0.0
        val firstBeat = exp.first().startBeat
        val lastBeat = exp.last().startBeat
        val coverage = if (lastBeat > firstBeat) ((lastBeatPlayed - firstBeat) / (lastBeat - firstBeat)).coerceIn(0.0, 1.0) else 1.0

        // ---------- 2. Tempo y ritmo ----------
        val pairs = correct.map { exp[it.e] to played[it.p] }
        /** Sin las notas de los acordes arpegiados que no caen en el pulso. */
        val timed = correct.filter { it.e !in rolled }.map { exp[it.e] to played[it.p] }
        // Si la partitura cambia de tempo y el alumno la sigue, el pulso se mide sobre esos cambios: hacerlos no es frenar ni pararse
        val follows = score.tempos.size > 1 && followsTempoChanges(score, timed)
        val f = targetTempo / score.baseTempo
        val axis = HashMap<Double, Double>()
        fun ax(beat: Double) = if (follows) axis.getOrPut(beat) { score.beatToMs(beat, f) * targetTempo / 60000.0 } else beat
        val msPerBeatGlobal = (if (follows) TimeMap.slope(onsets(timed) { ax(it) }) else null) ?: map.globalMsPerBeat
        val playedTempo = 60000.0 / msPerBeatGlobal
        val speedRatio = playedTempo / targetTempo
        val window = maxOf(2.0, score.measureLengthBeats * 1.5)
        val devs = mutableListOf<Double>()
        val devByMeasure = HashMap<Int, MutableList<Double>>()
        val desfases = MutableList<Double?>(exp.size) { null }
        for (m in correct) {
            if (m.e in rolled) continue
            val e = exp[m.e]; val p = played[m.p]
            val local = timed.filter { abs(it.first.startBeat - e.startBeat) <= window }
            val fit = linFit(local.map { ax(it.first.startBeat) }, local.map { it.second.onsetMs }) ?: continue
            val pred = fit.first + fit.second * ax(e.startBeat)
            val dev = (p.onsetMs - pred) / maxOf(fit.second, 1.0)
            desfases[m.e] = dev
            devs += dev
            devByMeasure.getOrPut(score.measureOf(e.startBeat)) { mutableListOf() } += dev
        }
        for ((e, main) in rolled) desfases[e] = desfases[main]
        val absDev = devs.map { abs(it) }.sorted()
        val medDev = percentile(absDev, 0.5)
        val p90Dev = percentile(absDev, 0.9)
        val rhythmScore = if (absDev.isEmpty()) null else interp(0.65 * medDev + 0.35 * p90Dev * 0.5,
            listOf(0.03 to 10.0, 0.05 to 8.5, 0.08 to 6.5, 0.12 to 5.0, 0.18 to 3.5, 0.25 to 2.0, 0.4 to 0.0))

        // tempo local por compás
        val byMeasure = timed.groupBy { score.measureOf(it.first.startBeat) }
        val localTempo = sortedMapOf<Int, Double>()
        for ((m, l) in byMeasure) {
            val beats = l.map { it.first.startBeat }.distinct()
            if (beats.size < 3 || beats.max() - beats.min() < 1.0) continue
            val fit = linFit(l.map { ax(it.first.startBeat) }, l.map { it.second.onsetMs }) ?: continue
            if (fit.second > 50) localTempo[m] = 60000.0 / fit.second
        }
        val lt = localTempo.values.toList()
        val medLocal = if (lt.isEmpty()) playedTempo else percentile(lt.sorted(), 0.5)
        val cv = if (lt.size >= 3) std(lt) / mean(lt) else null
        val stabilityScore = cv?.let { interp(it, listOf(0.03 to 10.0, 0.06 to 8.5, 0.1 to 7.0, 0.15 to 5.0, 0.25 to 3.0, 0.4 to 1.0)) }
        val pulso = when {
            rhythmScore != null && stabilityScore != null -> 0.6 * rhythmScore + 0.4 * stabilityScore
            else -> rhythmScore ?: stabilityScore
        }
        val speedScore = when {
            speedRatio >= 0.95 && speedRatio <= 1.1 -> 10.0
            // Muchas piezas piden menos tempo del que lleva escrito la partitura: tocarla como está escrita nunca es ir deprisa
            speedRatio > 1.1 && playedTempo <= score.baseTempo * 1.1 -> 10.0
            speedRatio > 1.1 -> interp(speedRatio, listOf(1.1 to 10.0, 1.25 to 7.0, 1.5 to 5.0))
            else -> interp(speedRatio, listOf(0.3 to 1.0, 0.5 to 3.0, 0.6 to 4.5, 0.7 to 6.0, 0.8 to 7.5, 0.9 to 9.0, 0.95 to 10.0))
        }

        // ---------- 3. Notas ----------
        // Solo se puntúan las notas del tramo tocado; si no se termina la pieza se aplica un tope aparte
        val nCovered = (exp.count { it.startBeat <= lastBeatPlayed + 1e-6 } - forgiven.count { exp[it].startBeat <= lastBeatPlayed + 1e-6 }).coerceAtLeast(1)
        val noteAcc = c / (nCovered + 0.5 * x)
        val notasScore = interp(noteAcc, listOf(0.5 to 0.0, 0.7 to 2.5, 0.8 to 4.0, 0.85 to 5.0, 0.9 to 6.5, 0.95 to 8.0, 0.98 to 9.25, 1.0 to 10.0))

        // ---------- 4. Articulación ----------
        val pedalTimes = perf.pedal.sortedBy { it.timeMs }
        fun pedalAt(t: Double): Boolean { var d = false; for (ev in pedalTimes) { if (ev.timeMs > t) break; d = ev.down }; return d }
        // Un acorde que no se abarca no se puede mantener: lo sostiene el pedal
        val wideNotes = ease.rollable.flatMapTo(HashSet()) { it }
        // Notas largas (un pulso o más) soltadas hacia la mitad o antes: ya es otra figura. El error mediano no las ve si son pocas
        fun cut(e: ScoreNote, p: PlayedNote): Boolean {
            if (e.durationBeats < 1.0 - 1e-6 || e in wideNotes || pedalAt(p.offsetMs)) return false
            val beats = minOf(e.durationBeats, 4.0)
            // Si la pieza frena al final, vale tanto quien frena como quien sigue a tempo
            val written = minOf(ax(e.startBeat + beats) - ax(e.startBeat), beats) * msPerBeatGlobal
            return written >= 400 && p.offsetMs - p.onsetMs + 80.0 < 0.55 * written
        }
        val artErr = mutableListOf<Double>(); val artSigned = mutableListOf<Double>()
        val lastStart = exp.maxOf { it.startBeat }
        // Notas que se repiten (misma tecla justo después): hay que soltarla antes para volver a tocarla,
        // así que acortarla no es un error.
        val nextSame = HashSet<ScoreNote>()
        exp.groupBy { it.pitch }.values.forEach { l ->
            val sorted = l.sortedBy { it.startBeat }
            for (i in 0 until sorted.size - 1) if (sorted[i + 1].startBeat - (sorted[i].startBeat + sorted[i].durationBeats) < 0.26) nextSame += sorted[i]
        }
        for ((e, p) in pairs) {
            if (e in wideNotes) continue
            if (e.startBeat >= lastStart - 1e-6 || e.durationBeats < 0.2) continue
            // 80 ms de margen: es lo que tarda en subir una tecla y nadie lo oye como nota cortada. Solo perdona cortar:
            // sumado siempre, en las notas rápidas hacía pasar por larga la que dura justo lo escrito
            val written = (ax(e.startBeat + e.durationBeats) - ax(e.startBeat)) * msPerBeatGlobal
            val held = p.offsetMs - p.onsetMs
            if (held <= 0 || written <= 0) continue
            val r = if (held > written) held / written else minOf(1.0, (held + 80.0) / written)
            val l2 = if (e in nextSame) maxOf(0.0, ln(r) / ln(2.0)) else ln(r) / ln(2.0)
            artSigned += l2
            artErr += maxOf(0.0, abs(l2) - 0.25)
        }
        val longNotes = pairs.filter { it.first.durationBeats >= 1.0 - 1e-6 && it.first !in wideNotes }
        val cutShare = if (longNotes.size < 2) 0.0 else longNotes.count { cut(it.first, it.second) }.toDouble() / longNotes.size
        val artScore = if (artErr.size < 4 && cutShare == 0.0) null else minOf(
            if (artErr.size < 4) 10.0 else interp(percentile(artErr.sorted(), 0.5), listOf(0.05 to 10.0, 0.15 to 8.5, 0.3 to 7.0, 0.5 to 5.0, 0.8 to 3.0, 1.2 to 1.0)),
            interp(cutShare, listOf(0.1 to 10.0, 0.25 to 7.0, 0.5 to 4.0, 1.0 to 1.0)))
        // El final no se da por bueno con solo pulsarlo: hay que mantenerlo. Alargarlo sí vale, es lo natural en un final
        val finals = pairs.filter { it.first.startBeat >= lastStart - 1e-6 }
        val finalCortado = finals.isNotEmpty() && finals.all { cut(it.first, it.second) }
        val artBias = if (artSigned.isEmpty()) 0.0 else percentile(artSigned.sorted(), 0.5)

        // ---------- 5. Coordinación ----------
        val groups = timed.groupBy { (it.first.startBeat * 1000).roundToInt() }.values.filter { it.size >= 2 }
        val spreads = groups.map { g -> g.maxOf { it.second.onsetMs } - g.minOf { it.second.onsetMs } }.sorted()
        val handLag = groups.mapNotNull { g ->
            val r = g.filter { it.first.hand == Hand.RIGHT }; val l = g.filter { it.first.hand == Hand.LEFT }
            if (r.isEmpty() || l.isEmpty()) null else l.map { it.second.onsetMs }.average() - r.map { it.second.onsetMs }.average()
        }
        val coordScore = if (spreads.size < 2) null else interp(0.7 * percentile(spreads, 0.5) + 0.3 * percentile(spreads, 0.9) * 0.5,
            listOf(20.0 to 10.0, 35.0 to 8.5, 50.0 to 7.0, 80.0 to 5.0, 120.0 to 3.0, 200.0 to 1.0))
        val meanLag = if (handLag.size >= 2) percentile(handLag.sorted(), 0.5) else 0.0

        // ---------- 6. Dinámica ----------
        val expVel = pairs.map { it.first.velocity.toDouble() }
        val plVel = pairs.map { it.second.velocity.toDouble() }
        var dynDetail = ""
        // Si la partitura no marca matices, lo que se diga de ellos es un consejo: no impide superar la pieza.
        // Un teclado sin sensibilidad manda siempre la misma fuerza: tampoco se le puede exigir
        val marksDynamics = plVel.distinct().size > 1 && Hand.values().any { h -> std(pairs.filter { it.first.hand == h }.map { it.first.velocity.toDouble() }) >= 6.0 }
        val dynScore: Double? = when {
            pairs.size >= 8 && marksDynamics -> {
                val r = pearson(expVel, plVel)
                dynDetail = "Correlación con los matices de la partitura: ${"%.2f".format(r)}"
                interp(r, listOf(-0.2 to 2.0, 0.0 to 4.0, 0.2 to 6.0, 0.4 to 8.0, 0.6 to 10.0))
            }
            kind != EvalKind.TECNICA && pairs.any { it.first.hand == Hand.LEFT } && pairs.any { it.first.hand == Hand.RIGHT } -> {
                val rh = pairs.filter { it.first.hand == Hand.RIGHT }.map { it.second.velocity }.average()
                val lh = pairs.filter { it.first.hand == Hand.LEFT }.map { it.second.velocity }.average()
                dynDetail = "Melodía (MD) ${rh.roundToInt()} frente a acompañamiento (MI) ${lh.roundToInt()}"
                interp(rh - lh, listOf(-12.0 to 2.0, -6.0 to 4.0, -2.0 to 6.0, 2.0 to 8.0, 6.0 to 10.0))
            }
            else -> null
        }
        val dynamicRange = if (plVel.size >= 8) percentile(plVel.sorted(), 0.9) - percentile(plVel.sorted(), 0.1) else 0.0

        // ---------- 7. Sonido (regularidad del ataque) ----------
        val diffs = mutableListOf<Double>()
        for (h in Hand.values()) {
            val seq = pairs.filter { it.first.hand == h }.sortedBy { it.second.onsetMs }
            for (i in 1 until seq.size) diffs += abs(seq[i].second.velocity - seq[i - 1].second.velocity).toDouble()
        }
        val sonidoScore = if (diffs.size < 6) null else interp(percentile(diffs.sorted(), 0.5), listOf(4.0 to 10.0, 7.0 to 8.5, 10.0 to 7.0, 14.0 to 5.0, 20.0 to 3.0, 30.0 to 1.0))

        // ---------- 8. Pedal ----------
        var pedalDetail = ""
        val pedalScore: Double? = if (score.pedal.isNotEmpty() && pairs.size >= 4) {
            val agree = pairs.count { (e, p) ->
                val expDown = score.pedal.any { e.startBeat + 0.1 >= it.startBeat && e.startBeat + 0.1 < it.endBeat }
                pedalAt(p.onsetMs + 60) == expDown
            }.toDouble() / pairs.size
            pedalDetail = "Coincidencia con el pedal indicado: ${(agree * 100).roundToInt()} %"
            interp(agree, listOf(0.5 to 2.0, 0.7 to 5.0, 0.85 to 8.0, 0.95 to 10.0))
        } else if (pedalTimes.isNotEmpty() && pairs.size >= 4) {
            // En los compases con acordes que no se abarcan el pedal hace falta para juntarlos
            val wideBars = ease.rollable.mapTo(HashSet()) { score.measureOf(it.first().startBeat + 1e-6) }
            val free = pairs.filter { score.measureOf(it.first.startBeat + 1e-6) !in wideBars }
            val frac = if (free.size < 4) 0.0 else free.count { pedalAt(it.second.onsetMs + 60) }.toDouble() / free.size
            if (frac > 0.3) { pedalDetail = "Has usado pedal en el ${(frac * 100).roundToInt()} % de las notas y la partitura no lo pide"; interp(frac, listOf(0.3 to 8.0, 0.6 to 5.0, 0.9 to 3.0)) } else null
        } else null

        // ---------- 9. Nota final ----------
        val bothHands = pairs.any { it.first.hand == Hand.LEFT } && pairs.any { it.first.hand == Hand.RIGHT }
        val crit = mutableListOf<Criterion>()
        fun add(id: String, nombre: String, nota: Double?, pesoPieza: Double, pesoTec: Double, det: String) {
            crit += Criterion(id, nombre, nota?.let { round2(it) }, if (kind != EvalKind.TECNICA) pesoPieza else pesoTec, det)
        }
        add("notas", "Notas (lectura)", notasScore, 0.32, 0.30, "$c de ${n - forgiven.size} notas correctas · $w equivocadas · ${missedIdx.size} omitidas · $x de más")
        add("pulso", "Pulso y ritmo", pulso, 0.28, 0.30, buildString {
            append("Desviación rítmica media: ${(medDev * 100).roundToInt()} % de pulso")
            cv?.let { append(" · variación del tempo: ${(it * 100).roundToInt()} %") }
        })
        add("velocidad", "Velocidad (tempo)", speedScore, 0.14, 0.12, "${playedTempo.roundToInt()} negras/min de ${targetTempo.roundToInt()} (${(speedRatio * 100).roundToInt()} %)")
        add("articulacion", "Articulación y duración", artScore, 0.08, 0.05, when {
            artScore == null -> "No valorable"
            artBias < -0.4 || cutShare > 0.25 -> "Tiendes a cortar las notas"
            artBias > 0.4 -> "Tiendes a alargar las notas"
            else -> "Duraciones ajustadas"
        })
        add("coordinacion", "Coordinación de manos", coordScore, 0.08, 0.10, if (coordScore == null) "No hay notas simultáneas" else
            "Separación típica entre notas que deben sonar juntas: ${percentile(spreads, 0.5).roundToInt()} ms")
        add("dinamica", "Dinámica y matices", dynScore, 0.08, 0.0, dynDetail.ifEmpty { "No valorable en esta pieza" })
        add("sonido", "Regularidad del sonido", sonidoScore, 0.06, 0.15, if (sonidoScore == null) "No valorable" else "Diferencia típica de intensidad entre notas seguidas: ${percentile(diffs.sorted(), 0.5).roundToInt()}")
        add("pedal", "Pedal", pedalScore, 0.03, 0.0, pedalDetail.ifEmpty { "No valorable en esta pieza" })

        val valid = crit.filter { it.nota != null && it.peso > 0 }
        val weighted = valid.sumOf { it.nota!! * it.peso } / valid.sumOf { it.peso }
        // Como un profesor: un fallo grave en lo esencial (notas, pulso, coordinación) pesa más que la media
        val weakest = listOfNotNull(notasScore, pulso, coordScore).minOrNull() ?: weighted
        var finalGrade = 0.7 * weighted + 0.3 * minOf(weighted, weakest)
        val problemas = mutableListOf<String>()
        finalGrade = minOf(finalGrade, notasScore + 1.0, speedScore + 3.0, (pulso ?: 10.0) + 1.5)
        if (coverage < 0.8) {
            finalGrade = minOf(finalGrade, 4.75)
            problemas += "No has llegado al final de la pieza (has tocado aproximadamente el ${(coverage * 100).roundToInt()} %)."
        }
        val nota = (Math.round(finalGrade.coerceIn(0.0, 10.0) * 4) / 4.0)
        // Superar = nota >= 7, no más fallos de los que admite la pieza según su dificultad ni repetidos en el mismo sitio,
        // sin parones, cada criterio >= 7, tempo suficiente y pieza completa
        val motivos = mutableListOf<String>()
        if (nota < NOTA_SUPERADO) motivos += "La nota es ${fmtNota(nota)} y necesitas al menos un ${fmtNota(NOTA_SUPERADO)}."
        // Un roce (tecla vecina rozada a la vez que la buena, flojo o muy corto) se tolera; una nota de más clara, no
        val medVel = percentile(played.map { it.velocity.toDouble() }.sorted(), 0.5)
        val goodPlayed = correct.map { played[it.p] }
        val clarasIdx = extraIdx.filter { i ->
            val e = played[i]
            val vecina = goodPlayed.any { abs(it.onsetMs - e.onsetMs) <= 90 && abs(it.pitch - e.pitch) in 1..2 }
            val flojo = e.velocity <= medVel * 0.75 || (e.offsetMs - e.onsetMs) < 150
            !(vecina && flojo)
        }
        val claras = clarasIdx.size
        val exigencia = Exigencia.de(score)
        val sight = kind == EvalKind.PRIMERA_VISTA
        val admitidos = if (sight) fallosPrimeraVista(n) else exigencia.fallosAdmitidos(n)
        val fallos = w + missedIdx.size + claras
        val sitiosFallo = (wrong.map { exp[it.e].startBeat } + missedIdx.map { exp[it].startBeat } +
            clarasIdx.map { Math.round(map.timeToBeat(played[it].onsetMs) * 4) / 4.0 }).map { round2(it) }.distinct().sorted()
        if (fallos > admitidos) motivos += (if (sight) "A primera vista se admiten hasta $admitidos fallos: " else if (admitidos == 0) "Es una pieza ${exigencia.etiqueta} y se pide sin fallos: "
            else "Es una pieza ${exigencia.etiqueta} y admite ${exigencia.textoFallos(n)}: ") +
            listOfNotNull(
                if (w > 0) "$w equivocada${if (w == 1) "" else "s"}" else null,
                if (missedIdx.isNotEmpty()) "${missedIdx.size} sin tocar" else null,
                if (claras > 0) "$claras de más" else null,
            ).joinToString(", ") + " (los roces pequeños no cuentan)."
        else if (fallos > 0 && !sight) {
            // Un desliz suelto se perdona; fallar en el mismo sitio quiere decir que ese pasaje no está aprendido.
            // En piezas con muchos fallos admitidos alguno puede coincidir por casualidad: se deja una octava parte.
            val margen = admitidos / 8
            val repetidos = sitiosFallo.filter { b -> fallosAnteriores.any { abs(it - b) < 0.13 } }
            val enVueltas = failedInRepeats(score, exp, wrong.map { it.e } + missedIdx)
            val sitio = when { repetidos.size > margen -> repetidos; enVueltas.size > margen -> enVueltas; else -> emptyList() }
            if (sitio.isNotEmpty()) {
                val bars = sitio.map { maxOf(1, score.measureOf(it)) }.distinct().take(4)
                motivos += (if (bars.size == 1) "Compás ${bars[0]}: " else "Compases ${bars.joinToString(", ")}: ") +
                    (if (repetidos.size > margen) "has vuelto a fallar en el mismo sitio que la vez anterior" else "has fallado en el mismo sitio cada vez que se repite") +
                    ". Ensaya ese pasaje y vuelve a evaluarla."
            }
        }
        // Un final cortado cuenta como un fallo más de los que admite la pieza
        if (finalCortado && fallos + 1 > admitidos) motivos += "Has soltado la última nota antes de tiempo: mantenla todo su valor."
        val parones = pauses(score, exp, played, correct, msPerBeatGlobal, finalLibre, ::ax)
        parones.takeIf { it.isNotEmpty() }?.let { bars ->
            motivos += "Te has parado en ${if (bars.size == 1) "el compás ${bars[0]}" else "los compases ${bars.take(4).joinToString(", ")}"}: si fallas una nota, sigue adelante sin detenerte."
        }
        for (cr in crit) {
            val v = cr.nota ?: continue
            // A primera vista solo cuenta el pulso, salvo que casi todo lo largo se haya tocado corto: eso ya es otro ritmo
            if (sight && cr.id != "pulso" && !(cr.id == "articulacion" && cutShare > 0.5)) continue
            // En una obra, la regularidad del sonido y los matices que la partitura no marca son expresión: se aconseja, no se suspende
            if (kind != EvalKind.TECNICA && (cr.id == "sonido" || cr.id == "dinamica" && !marksDynamics)) continue
            // El pedal no está escrito en la partitura que ve el alumno: también es un consejo
            if (cr.id == "pedal") continue
            val r = Math.round(v * 4) / 4.0
            if (r < NOTA_SUPERADO) motivos += "«${cr.nombre}» tiene un ${fmtNota(r)}: cada criterio necesita al menos un ${fmtNota(NOTA_SUPERADO)}."
        }
        val minTempo = if (sight) TEMPO_MINIMO_PRIMERA_VISTA else TEMPO_MINIMO_SUPERADO
        if (playedTempo.roundToInt() < (targetTempo * minTempo).roundToInt()) motivos += "Tempo: has tocado a ${playedTempo.roundToInt()} negras/min y necesitas al menos ${(targetTempo * minTempo).roundToInt()}."
        if (coverage < 0.9) motivos += "Tienes que tocar la pieza completa."
        val superado = motivos.isEmpty()

        // ---------- 10. Comentarios ----------
        problemas += measureProblems(score, exp, played, wrong, missedIdx, extraIdx, map)
        val rushing = tempoProblems(localTempo, medLocal)
        problemas += rushing
        devByMeasure.entries.filter { (_, l) -> l.size >= 2 && l.map { abs(it) }.average() > 0.2 }
            .sortedByDescending { it.value.map { abs(it) }.average() }.take(2)
            .forEach { (m, _) -> problemas += "Compás $m: el ritmo no es preciso (notas adelantadas o retrasadas)." }

        val consejos = mutableListOf<String>()
        val fortalezas = mutableListOf<String>()
        val badMeasures = problemMeasures(score, exp, wrong, missedIdx)
        fun nota(id: String) = crit.first { it.id == id }.nota
        nota("notas")?.let {
            if (it < 7) consejos += "Lectura: estudia despacio y con manos separadas${if (badMeasures.isNotEmpty()) " los compases ${badMeasures.joinToString(", ")}" else " los pasajes donde fallas"}. Antes de tocar, lee las notas en voz alta."
            else if (it >= 9) fortalezas += "Lectura de notas muy precisa."
        }
        pulso?.let {
            if (it < 7) consejos += "Pulso: practica con metrónomo a ${(targetTempo * 0.7).roundToInt()} negras/min y súbelo de 4 en 4 cuando lo toques sin fallos. Cuenta en voz alta los pulsos."
            else if (it >= 8.5) fortalezas += "Pulso estable y ritmo preciso."
            if (cv != null && cv > 0.12) consejos += "Mantén el tempo constante: no aceleres en los pasajes fáciles ni frenes en los difíciles."
        }
        when {
            speedRatio < 0.8 -> consejos += "Velocidad: has tocado a ${playedTempo.roundToInt()} negras/min y el tempo objetivo es ${targetTempo.roundToInt()}. Ve subiendo el metrónomo poco a poco; para superar el ejercicio necesitas al menos el ${(TEMPO_MINIMO_SUPERADO * 100).roundToInt()} %."
            speedRatio > 1.2 && playedTempo > score.baseTempo * 1.1 -> consejos += "Velocidad: vas más rápido de lo indicado (${playedTempo.roundToInt()} frente a ${targetTempo.roundToInt()}). La prisa provoca errores: respeta el tempo."
            speedRatio >= 0.95 -> fortalezas += "Tempo adecuado."
        }
        artScore?.let {
            if (it < 7) consejos += if (artBias < 0 || cutShare > 0.25) "Articulación: estás cortando las notas. Mantén cada tecla pulsada todo su valor y une los sonidos (legato) salvo donde haya staccato."
            else "Articulación: sueltas las teclas tarde y los sonidos se solapan. Cuida los finales de frase, los silencios y los staccatos."
        }
        if (finalCortado) consejos += "El final: mantén la última nota todo su valor antes de levantar la mano."
        coordScore?.let {
            if (it < 7) {
                val lagTxt = when { meanLag > 25 -> " La mano izquierda suele entrar tarde (unos ${meanLag.roundToInt()} ms)."; meanLag < -25 -> " La mano izquierda suele adelantarse (unos ${(-meanLag).roundToInt()} ms)."; else -> "" }
                consejos += "Coordinación: las notas que deben sonar juntas no caen a la vez.$lagTxt Practica esos acordes en bloque, lentamente, y escucha que suenen como uno solo."
            } else if (it >= 9 && bothHands) fortalezas += "Buena coordinación entre las manos."
        }
        dynScore?.let {
            if (it < 7) consejos += if (dynDetail.startsWith("Correlación")) "Dinámica: respeta los matices (piano, forte, reguladores). Ahora apenas hay contraste: rango de intensidad ${dynamicRange.roundToInt()} sobre 127."
            else "Dinámica: destaca la melodía de la mano derecha y toca el acompañamiento más suave."
            else if (it >= 9) fortalezas += "Buen control de los matices y del equilibrio entre manos."
        }
        sonidoScore?.let {
            if (it < 7) consejos += "Sonido: el ataque es irregular (unas notas suenan mucho más fuertes que otras). Practica escalas lentas buscando el mismo peso en todos los dedos."
            else if (it >= 9) fortalezas += "Sonido homogéneo."
        }
        pedalScore?.let { if (it < 7) consejos += if (score.pedal.isNotEmpty()) "Pedal: cámbialo justo después de tocar cada armonía nueva para no mezclar sonidos." else "Pedal: esta pieza no lo necesita, o muy poco. Tócala sin pedal para que se oiga limpia." }
        if (forgiven.isNotEmpty()) fortalezas += if (forgiven.size == 1) "En un acorde que tu mano no abarca has dejado una nota de dentro. Bien resuelto: sigue sonando bien."
            else "En ${forgiven.size} acordes que tu mano no abarca has dejado una nota de dentro. Bien resuelto: siguen sonando bien."
        if (perf.fromMemory) fortalezas += "Tocada de memoria."
        if (consejos.isEmpty() && nota >= 9) consejos += "¡Excelente! Puedes trabajar la expresión: fraseo, respiraciones y carácter de la obra."

        val status = MutableList(exp.size) { NoteStatus.OMITIDA }
        correct.forEach { status[it.e] = NoteStatus.CORRECTA }
        wrong.forEach { status[it.e] = NoteStatus.EQUIVOCADA }

        // Lo tocado, colocado sobre la partitura
        val tocadas = mutableListOf<PlayedMark>()
        for (m in correct) {
            val d = desfases[m.e] ?: 0.0
            tocadas += PlayedMark(played[m.p].pitch, exp[m.e].startBeat + d, exp[m.e].durationBeats, exp[m.e].hand, PlayedStatus.CORRECTA, m.e, d, played[m.p].onsetMs)
        }
        for (m in wrong) tocadas += PlayedMark(played[m.p].pitch, exp[m.e].startBeat, exp[m.e].durationBeats, exp[m.e].hand, PlayedStatus.EQUIVOCADA, m.e, ms = played[m.p].onsetMs)
        val splitPitch = splitPitchOf(exp)
        for (i in extraIdx) {
            val pl = played[i]
            val b = map.timeToBeat(pl.onsetMs)
            val d = (map.timeToBeat(pl.offsetMs) - b).coerceAtLeast(0.25)
            tocadas += PlayedMark(pl.pitch, b, d, if (pl.pitch >= splitPitch) Hand.RIGHT else Hand.LEFT, PlayedStatus.DE_MAS, ms = pl.onsetMs)
        }
        tocadas.sortWith(compareBy({ it.beat }, { it.pitch }))

        return EvaluationResult(
            nota = nota, calificacion = calificacion(nota), aprobado = nota >= 5.0, superado = superado,
            criterios = crit, problemas = problemas.distinct().take(8), consejos = consejos, fortalezas = fortalezas,
            notasEsperadas = n - forgiven.size, notasCorrectas = c, notasEquivocadas = w, notasOmitidas = missedIdx.size, notasDeMas = x,
            tempoTocado = round2(playedTempo), tempoObjetivo = targetTempo, cobertura = round2(coverage), estadoNotas = status,
            desfases = desfases, tocadas = tocadas, motivosNoSuperado = motivos, dominada = superado && fallos == 0 && !finalCortado,
            exigencia = exigencia, fallosAdmitidos = admitidos, fallos = fallos, sitiosFallo = sitiosFallo, perdonadas = forgiven, parones = parones, finalCortado = finalCortado,
        )
    }

    /** Cuándo suena cada ataque: (posición según [ax], ms). */
    private fun onsets(timed: List<Pair<ScoreNote, PlayedNote>>, ax: (Double) -> Double): List<Pair<Double, Double>> =
        timed.groupBy { it.first.startBeat }.toSortedMap().map { (b, l) -> ax(b) to percentile(l.map { it.second.onsetMs }.sorted(), 0.5) }

    /** El alumno hace los cambios de tempo de la partitura: lo tocado encaja mejor con ellos que con un pulso fijo. */
    private fun followsTempoChanges(score: Score, timed: List<Pair<ScoreNote, PlayedNote>>): Boolean {
        fun miss(p: List<Pair<Double, Double>>): Double { val (a, b) = linFit(p.map { it.first }, p.map { it.second }) ?: return Double.MAX_VALUE
            return p.sumOf { (x, t) -> (t - a - b * x).let { it * it } } }
        return miss(onsets(timed) { score.beatToMs(it) }) < miss(onsets(timed) { it })
    }

    /** Sitios (pulsos) fallados en el mismo punto de dos o más compases idénticos. */
    private fun failedInRepeats(score: Score, exp: List<ScoreNote>, failed: List<Int>): List<Double> {
        if (failed.size < 2) return emptyList()
        val byBar = exp.groupBy { score.measureOf(it.startBeat) }
        fun content(bar: Int): String { val s = score.measureStart(bar)
            return byBar[bar].orEmpty().joinToString(";") { "${((it.startBeat - s) * 48).roundToInt()}:${it.pitch}" } }
        return failed.map { exp[it] }.groupBy { e -> val b = score.measureOf(e.startBeat)
            Triple(content(b), ((e.startBeat - score.measureStart(b)) * 48).roundToInt(), e.pitch) }
            .values.filter { it.size >= 2 }.flatMap { l -> l.map { it.startBeat } }.distinct().sorted()
    }

    /** Compases en los que el alumno se para (sin contar los [tail] últimos, donde es normal retener el final). */
    private fun pauses(score: Score, exp: List<ScoreNote>, pl: List<PlayedNote>, correct: List<Match>, msPerBeat: Double, tail: Int, ax: (Double) -> Double): List<Int> {
        val lastBar = score.measureOf(exp.last().startBeat)
        val at = correct.groupBy { exp[it.e].startBeat }.toSortedMap().map { (b, l) -> b to l.minOf { pl[it.p].onsetMs } }
        return at.zipWithNext().mapNotNull { (a, b) ->
            val over = (b.second - a.second) - (ax(b.first) - ax(a.first)) * msPerBeat
            val bar = maxOf(1, score.measureOf(b.first))
            bar.takeIf { over > PARON_MS && over > PARON_PULSOS * msPerBeat && bar <= lastBar - tail }
        }.distinct()
    }

    /** Altura que separa las manos para colocar las notas de más. */
    private fun splitPitchOf(exp: List<ScoreNote>): Int {
        val r = exp.filter { it.hand == Hand.RIGHT }.map { it.pitch }
        val l = exp.filter { it.hand == Hand.LEFT }.map { it.pitch }
        return if (r.isNotEmpty() && l.isNotEmpty()) (r.average() + l.average()).div(2).roundToInt() else 60
    }

    fun fmtNota(n: Double): String = (if (n == Math.floor(n)) n.toInt().toString() else n.toString()).replace('.', ',')

    fun calificacion(nota: Double): String = when {
        nota < 5 -> "Insuficiente"
        nota < 6 -> "Suficiente"
        nota < 7 -> "Bien"
        nota < 9 -> "Notable"
        else -> "Sobresaliente"
    }

    private fun empty(n: Int, tempo: Double, msg: String) = EvaluationResult(
        0.0, "Insuficiente", false, false, emptyList(), listOf(msg), emptyList(), emptyList(), n, 0, 0, n, 0, 0.0, tempo, 0.0,
    )

    // ------------------------------------------------------------------ alineamiento

    /** Ordena las notas tocadas agrupando las casi simultáneas (acordes) y ordenándolas por altura. */
    private fun clusterSort(notes: List<PlayedNote>): List<PlayedNote> {
        val s = notes.sortedBy { it.onsetMs }
        val out = mutableListOf<PlayedNote>()
        var i = 0
        while (i < s.size) {
            var j = i + 1
            while (j < s.size && s[j].onsetMs - s[i].onsetMs < 35) j++
            out += s.subList(i, j).sortedBy { it.pitch }
            i = j
        }
        return out
    }

    /** Alineamiento por programación dinámica solo por alturas (independiente del tempo). */
    private fun dpAlign(exp: List<ScoreNote>, pl: List<PlayedNote>): List<Match> {
        val n = exp.size; val m = pl.size
        val w = m + 1
        val cost = FloatArray((n + 1) * w)
        val back = ByteArray((n + 1) * w)
        for (i in 1..n) { cost[i * w] = i.toFloat(); back[i * w] = 1 }
        for (j in 1..m) { cost[j] = j * 0.8f; back[j] = 2 }
        for (i in 1..n) {
            val ep = exp[i - 1].pitch
            for (j in 1..m) {
                val diag = cost[(i - 1) * w + j - 1] + (if (pl[j - 1].pitch == ep) 0f else 1.4f)
                val del = cost[(i - 1) * w + j] + 1f
                val ins = cost[i * w + j - 1] + 0.8f
                var best = diag; var b: Byte = 0
                // A igual coste, lo tocado es lo primero que encaja: quien lo deja a medias en una pieza que se repite no ha llegado al final
                if (del <= best) { best = del; b = 1 }
                if (ins < best) { best = ins; b = 2 }
                cost[i * w + j] = best; back[i * w + j] = b
            }
        }
        val out = mutableListOf<Match>()
        var i = n; var j = m
        while (i > 0 && j > 0) {
            when (back[i * w + j].toInt()) {
                0 -> { if (pl[j - 1].pitch == exp[i - 1].pitch) out += Match(i - 1, j - 1); i--; j-- }
                1 -> i--
                else -> j--
            }
        }
        return out.reversed()
    }

    private class WindowResult(val correct: List<Match>, val wrong: List<Match>)

    /** Empareja cada nota esperada con la nota tocada más cercana en el tiempo (según el mapa de tempo). */
    private fun windowMatch(exp: List<ScoreNote>, pl: List<PlayedNote>, map: TimeMap): WindowResult {
        val used = BooleanArray(pl.size)
        val beatsOfPlayed = pl.map { map.timeToBeat(it.onsetMs) }
        val order = pl.indices.sortedBy { beatsOfPlayed[it] }
        val sortedBeats = order.map { beatsOfPlayed[it] }.toDoubleArray()
        val correct = mutableListOf<Match>()
        val unmatched = mutableListOf<Int>()
        fun candidates(beat: Double, tol: Double): List<Int> {
            var lo = java.util.Arrays.binarySearch(sortedBeats, beat - tol).let { if (it < 0) -it - 1 else it }
            val out = mutableListOf<Int>()
            while (lo < sortedBeats.size && sortedBeats[lo] <= beat + tol) { out += order[lo]; lo++ }
            return out
        }
        for (i in exp.indices) {
            val e = exp[i]
            val tol = 0.6
            val best = candidates(e.startBeat, tol).filter { !used[it] && pl[it].pitch == e.pitch }
                .minByOrNull { abs(beatsOfPlayed[it] - e.startBeat) }
            if (best != null) { used[best] = true; correct += Match(i, best) } else unmatched += i
        }
        val wrong = mutableListOf<Match>()
        for (i in unmatched) {
            val e = exp[i]
            val best = candidates(e.startBeat, 0.3).filter { !used[it] }
                .minByOrNull { abs(beatsOfPlayed[it] - e.startBeat) + abs(pl[it].pitch - e.pitch) * 0.01 }
            if (best != null && abs(pl[best].pitch - e.pitch) <= 12) { used[best] = true; wrong += Match(i, best) }
        }
        return WindowResult(correct, wrong)
    }

    // ------------------------------------------------------------------ comentarios por compás

    private fun problemMeasures(score: Score, exp: List<ScoreNote>, wrong: List<Match>, missed: List<Int>): List<Int> {
        val cnt = HashMap<Int, Int>()
        wrong.forEach { cnt.merge(score.measureOf(exp[it.e].startBeat), 1, Int::plus) }
        missed.forEach { cnt.merge(score.measureOf(exp[it].startBeat), 1, Int::plus) }
        return cnt.entries.sortedByDescending { it.value }.take(4).map { it.key }.sorted()
    }

    private fun measureProblems(score: Score, exp: List<ScoreNote>, pl: List<PlayedNote>, wrong: List<Match>, missed: List<Int>, extra: List<Int>, map: TimeMap): List<String> {
        data class M(val wrong: MutableList<String> = mutableListOf(), val missed: MutableList<String> = mutableListOf(), var extra: Int = 0)
        val per = sortedMapOf<Int, M>()
        wrong.forEach { per.getOrPut(score.measureOf(exp[it.e].startBeat)) { M() }.wrong += "${pitchName(pl[it.p].pitch)} en lugar de ${pitchName(exp[it.e].pitch)}" }
        missed.forEach { per.getOrPut(score.measureOf(exp[it].startBeat)) { M() }.missed += pitchName(exp[it].pitch) }
        extra.forEach { per.getOrPut(score.measureOf(maxOf(0.0, map.timeToBeat(pl[it].onsetMs)))) { M() }.extra++ }
        val ranked = per.entries.sortedByDescending { it.value.wrong.size * 2 + it.value.missed.size * 2 + it.value.extra }.take(5)
        return ranked.sortedBy { it.key }.map { (m, v) ->
            val parts = mutableListOf<String>()
            if (v.wrong.isNotEmpty()) parts += "has tocado ${v.wrong.take(3).joinToString(", ")}"
            if (v.missed.isNotEmpty()) parts += "te has saltado ${if (v.missed.size == 1) "un ${v.missed[0]}" else "${v.missed.size} notas (${v.missed.take(4).joinToString(", ")})"}"
            if (v.extra > 0) parts += if (v.extra == 1) "hay una nota de más" else "hay ${v.extra} notas de más"
            "Compás ${if (m <= 0) 1 else m}: ${parts.joinToString("; ")}."
        }
    }

    private fun tempoProblems(local: Map<Int, Double>, median: Double): List<String> {
        if (local.size < 4) return emptyList()
        val out = mutableListOf<String>()
        val entries = local.entries.toList()
        var i = 0
        while (i < entries.size) {
            val dev = entries[i].value / median - 1
            if (abs(dev) < 0.12) { i++; continue }
            val sign = dev > 0
            var j = i
            while (j + 1 < entries.size && entries[j + 1].key == entries[j].key + 1 && (entries[j + 1].value / median - 1).let { abs(it) >= 0.12 && (it > 0) == sign }) j++
            val from = entries[i].key; val to = entries[j].key
            val avg = entries.subList(i, j + 1).map { it.value }.average()
            val rango = if (from == to) "Compás $from" else "Compases $from–$to"
            out += "$rango: ${if (sign) "aceleras" else "te retrasas"} (unas ${avg.roundToInt()} negras/min frente a ${median.roundToInt()} del resto)."
            i = j + 1
        }
        return out.take(3)
    }

    // ------------------------------------------------------------------ utilidades numéricas

    internal fun interp(x: Double, pts: List<Pair<Double, Double>>): Double {
        if (x <= pts.first().first) return pts.first().second
        if (x >= pts.last().first) return pts.last().second
        for (k in 1 until pts.size) {
            val (x0, y0) = pts[k - 1]; val (x1, y1) = pts[k]
            if (x <= x1) return y0 + (y1 - y0) * (x - x0) / (x1 - x0)
        }
        return pts.last().second
    }

    private fun percentile(sorted: List<Double>, q: Double): Double {
        if (sorted.isEmpty()) return 0.0
        val idx = (q * (sorted.size - 1)).coerceIn(0.0, (sorted.size - 1).toDouble())
        val lo = idx.toInt(); val hi = minOf(lo + 1, sorted.size - 1)
        return sorted[lo] + (sorted[hi] - sorted[lo]) * (idx - lo)
    }
    private fun mean(l: List<Double>) = l.average()
    private fun std(l: List<Double>): Double { if (l.size < 2) return 0.0; val m = l.average(); return sqrt(l.sumOf { (it - m) * (it - m) } / (l.size - 1)) }
    private fun pearson(a: List<Double>, b: List<Double>): Double {
        val ma = a.average(); val mb = b.average()
        var num = 0.0; var da = 0.0; var db = 0.0
        for (i in a.indices) { num += (a[i] - ma) * (b[i] - mb); da += (a[i] - ma) * (a[i] - ma); db += (b[i] - mb) * (b[i] - mb) }
        return if (da == 0.0 || db == 0.0) 0.0 else num / sqrt(da * db)
    }
    /** Recta de regresión y = a + b·x. Devuelve (a, b) o null. */
    internal fun linFit(x: List<Double>, y: List<Double>): Pair<Double, Double>? {
        if (x.size < 2) return null
        val mx = x.average(); val my = y.average()
        var sxx = 0.0; var sxy = 0.0
        for (i in x.indices) { sxx += (x[i] - mx) * (x[i] - mx); sxy += (x[i] - mx) * (y[i] - my) }
        if (sxx < 1e-9) return null
        val b = sxy / sxx
        return (my - b * mx) to b
    }
    private fun round2(v: Double) = Math.round(v * 100) / 100.0
}

/**
 * Relación entre la posición en la partitura (pulsos) y el tiempo real (ms) de la interpretación,
 * construida a partir de notas emparejadas. Es lineal a trozos para seguir los cambios de tempo del alumno.
 */
internal class TimeMap private constructor(private val beats: DoubleArray, private val times: DoubleArray, val globalMsPerBeat: Double) {

    fun timeToBeat(t: Double): Double {
        if (beats.isEmpty()) return 0.0
        if (beats.size == 1 || t <= times[0]) return beats[0] + (t - times[0]) / globalMsPerBeat
        if (t >= times.last()) return beats.last() + (t - times.last()) / globalMsPerBeat
        var lo = 0; var hi = times.size - 1
        while (hi - lo > 1) { val mid = (lo + hi) / 2; if (times[mid] <= t) lo = mid else hi = mid }
        val f = (t - times[lo]) / (times[hi] - times[lo])
        return beats[lo] + f * (beats[hi] - beats[lo])
    }

    companion object {
        /** Los mismos ataques (posición, ms) quitando lo que duran los parones, para que uno solo no falsee el tempo de toda la obra. */
        fun withoutPauses(p: List<Pair<Double, Double>>): List<Pair<Double, Double>> {
            if (p.size < 4) return p
            val step = p.zipWithNext { a, b -> (b.second - a.second) / (b.first - a.first) }.sorted().let { it[it.size / 2] }
            if (step <= 0) return p
            var off = 0.0
            return p.mapIndexed { i, (x, t) ->
                if (i > 0) { val over = (t - p[i - 1].second) - (x - p[i - 1].first) * step
                    if (over > Evaluator.PARON_MS && over > Evaluator.PARON_PULSOS * step) off += over }
                x to t - off
            }
        }

        /** Milisegundos por pulso, sin contar los parones. */
        fun slope(p: List<Pair<Double, Double>>): Double? = withoutPauses(p).let { q -> Evaluator.linFit(q.map { it.first }, q.map { it.second }) }
            ?.second?.takeIf { it > 30 && it < 6000 }

        fun fit(anchors: List<Pair<Double, Double>>, targetTempo: Double): TimeMap {
            val defMs = 60000.0 / targetTempo
            if (anchors.isEmpty()) return TimeMap(doubleArrayOf(0.0), doubleArrayOf(0.0), defMs)
            // Mediana del tiempo para cada pulso
            val byBeat = anchors.groupBy { Math.round(it.first * 1000) / 1000.0 }.toSortedMap()
                .map { (b, l) -> b to l.map { it.second }.sorted()[l.size / 2] }
            // Pendiente global robusta
            val global = slope(byBeat) ?: defMs
            // Quitar puntos que rompen la monotonía (o con tempo absurdo)
            val b = mutableListOf<Double>(); val t = mutableListOf<Double>()
            for ((i, bt) in byBeat.withIndex()) {
                val (beat, time) = bt
                if (b.isNotEmpty()) {
                    val dB = beat - b.last(); val dT = time - t.last()
                    if (dT <= 0 || dT / dB < global * 0.3) continue
                    // Un hueco largo es un parón si después se sigue al paso normal; si no, es una nota mal colocada
                    if (dT / dB > global * 3.5 && byBeat.getOrNull(i + 1)?.let { (nb, nt) -> (nt - time) / (nb - beat) in global * 0.3..global * 3.5 } != true) continue
                }
                b += beat; t += time
            }
            // Suavizado ligero (media móvil de 3) para no seguir el error de cada nota
            val ts = DoubleArray(t.size) { i ->
                fun stop(k: Int) = (t[k] - t[k - 1]) / (b[k] - b[k - 1]) > global * 3.5
                if (i == 0 || i == t.lastIndex || stop(i) || stop(i + 1)) t[i] else {
                    val pred = t[i - 1] + (t[i + 1] - t[i - 1]) * (b[i] - b[i - 1]) / (b[i + 1] - b[i - 1])
                    0.5 * t[i] + 0.5 * pred
                }
            }
            return TimeMap(b.toDoubleArray(), ts, global)
        }
    }
}
