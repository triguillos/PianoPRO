package com.pianopro.core.teaching

import com.pianopro.core.eval.EvaluationResult
import com.pianopro.core.eval.Evaluator
import com.pianopro.core.eval.NoteStatus
import com.pianopro.core.eval.Performance
import com.pianopro.core.fingering.HandEase
import com.pianopro.core.model.Score
import com.pianopro.core.progress.TakeCodec
import kotlinx.serialization.Serializable
import kotlin.math.roundToInt

/** Un intento de unos deberes: el pasaje tocado entero, con las dos manos si la obra las tiene. */
@Serializable
data class HomeworkAttempt(
    val at: Long,
    /** Negras por minuto a las que lo tocó y las de la obra. */
    val tempo: Int,
    val target: Int,
    val errors: Int,
    val notes: Int,
    val nota: Double,
    val passed: Boolean,
    /** Qué faltó para darlo por hecho. */
    val why: List<String> = emptyList(),
    /** Compases con fallos (numerados como en la obra). */
    val bars: List<Int> = emptyList(),
    /** Notas que su mano no alcanza y ha dejado: no son fallos, y la tablet del profesor no conoce su mano. */
    val forgiven: List<Int> = emptyList(),
    /** Lo tocado, con sus tiempos reales (ver [TakeCodec]); null si no ha dado permiso para oírlo. */
    val data: String? = null,
) {
    fun performance(): Performance? = data?.let { TakeCodec.decode(it) }
}

/** Los intentos de un encargo: cuántos van, la mejor toma, la última y cuándo lo dio por hecho la app. Si [best] es null y hay [last], son la misma. */
@Serializable
data class HomeworkLog(val id: String, val tries: Int = 0, val passedAt: Long? = null, val best: HomeworkAttempt? = null, val last: HomeworkAttempt? = null) {
    /** Las tomas que se enseñan: la mejor y la última, o una sola si coinciden. */
    val shown: List<HomeworkAttempt> get() = listOfNotNull(best, last).distinctBy { it.at }

    fun plus(a: HomeworkAttempt): HomeworkLog {
        val b = best ?: last
        // Primero cuenta que valga; entre las que valen (o entre las que no), la nota; a igual nota, la más reciente
        val better = b == null || compareValuesBy(a, b, { it.passed }, { it.nota }, { it.at }) >= 0
        return copy(tries = tries + 1, passedAt = passedAt ?: a.at.takeIf { a.passed }, best = if (better) a else b, last = a)
    }

    /** Los mismos deberes tocados en dos dispositivos: la mejor toma y la última de entre las de los dos. */
    fun join(o: HomeworkLog): HomeworkLog {
        val all = listOfNotNull(best, last, o.best, o.last).distinctBy { it.at }
        val top = all.maxWithOrNull(compareBy<HomeworkAttempt>({ it.passed }, { it.nota }, { it.at }))
        return copy(tries = maxOf(tries, o.tries), passedAt = listOfNotNull(passedAt, o.passedAt).minOrNull(), best = top, last = all.maxByOrNull { it.at })
    }

    /** Marcados a mano ([doneAt]) y comprobados por la app más tarde. La holgura cubre la diferencia entre la hora de la tablet y la del servidor. */
    fun checkedLater(doneAt: Long): Boolean = passedAt != null && passedAt > doneAt + 5 * 60_000L

    fun silent() = copy(best = best?.copy(data = null), last = last?.copy(data = null))
    internal val chars get() = (best?.data?.length ?: 0) + (last?.data?.length ?: 0)
}

/**
 * Comprueba si unos deberes están hechos: el pasaje entero, seguido, con pocos fallos, con el pulso razonable y a la velocidad que pidió
 * el profesor. Es menos exigente que superar una obra: dice si el alumno lo toca bien, no si está terminado.
 */
object HomeworkCheck {
    /** Nota mínima en «Pulso y ritmo». */
    const val MIN_PULSE = 5.0
    /** Holgura en la velocidad: a ojo no se distingue. */
    private const val SLACK = 0.97
    /** Con menos notas bien que esto no se estaba tocando el pasaje. */
    private const val MIN_CORRECT = 0.6
    /** Lo tocado antes de la primera nota buena (probar una tecla) no es parte del intento. */
    private const val LEAD_MS = 1000.0

    /** Tiempo que se siguen recogiendo tomas de unos deberes ya hechos. */
    const val KEEP_MS = 14L * 24 * 60 * 60_000

    /** Aún por hacer: ni marcados ni comprobados por la app (que puede no haber llegado al servidor). */
    fun pending(h: Homework, log: HomeworkLog?): Boolean = !h.done && log?.passedAt == null

    /** Si lo que se toque cuenta para estos deberes: los pendientes y, durante [KEEP_MS], también los hechos. */
    fun follows(h: Homework, log: HomeworkLog?, now: Long): Boolean =
        h.task.check && (pending(h, log) || now - (h.doneAt ?: log?.passedAt ?: now) <= KEEP_MS)

    /** Notas que se pueden fallar: una de cada diez, como en una vuelta buena del ensayo. */
    fun allowed(notes: Int): Int = Evaluator.fallosPrimeraVista(notes)

    /** Compases que hay que tocar, dentro de los que tiene la obra. */
    fun bars(score: Score, t: HomeworkTask): IntRange {
        val total = maxOf(1, score.totalMeasures())
        val from = (t.fromBar ?: return 1..total).coerceIn(1, total)
        return from..(t.toBar ?: from).coerceIn(from, total)
    }

    /** Negras por minuto mínimas, o null si vale cualquier velocidad. */
    fun minTempo(t: HomeworkTask, target: Double): Int? = t.minTempo?.let { (target * it / 100).roundToInt() }

    /** Solo esos compases de la partitura, numerados como en la obra. */
    fun passage(score: Score, bars: IntRange): Score {
        val to = if (bars.last >= score.totalMeasures()) Double.MAX_VALUE else score.measureStart(bars.last + 1)
        // Desde el principio no hace falta mover nada, y así se conserva la anacrusa
        return if (bars.first <= 1) score.copy(notes = score.notes.filter { it.startBeat < to - 1e-6 })
        else score.crop(score.measureStart(bars.first), minOf(to, score.endBeat + 1)).copy(firstBar = bars.first)
    }

    fun evaluate(passage: Score, p: Performance, target: Double, ease: HandEase = HandEase.NONE): EvaluationResult =
        Evaluator.evaluate(passage, p, targetTempo = target, ease = ease, finalLibre = 0)

    /**
     * Corrige un intento. null si no ha recorrido el pasaje entero: no cuenta como intento.
     * [target] = tempo de la obra; [ease] = lo que se admite a la mano del alumno, calculado sobre [passage].
     */
    fun judge(t: HomeworkTask, passage: Score, p: Performance, target: Double, at: Long, ease: HandEase = HandEase.NONE): HomeworkAttempt? {
        if (passage.notes.isEmpty() || p.notes.size < 2) return null
        val r = evaluate(passage, p, target, ease)
        if (r.estadoNotas.isEmpty() || r.notasCorrectas < r.notasEsperadas * MIN_CORRECT) return null
        // Ha tocado algo del primer compás y del último
        val exp = passage.notes.sortedWith(compareBy({ it.startBeat }, { it.pitch }))
        fun bar(i: Int) = maxOf(1, passage.measureOf(exp[i].startBeat))
        for (b in setOf(bar(0), bar(exp.lastIndex))) if (exp.indices.none { bar(it) == b && r.estadoNotas[it] != NoteStatus.OMITIDA }) return null

        fun real(b: Int) = b + passage.firstBar - 1
        val tempo = r.tempoTocado.roundToInt()
        val min = minTempo(t, target)
        val can = allowed(r.notasEsperadas)
        val pulse = r.criterios.firstOrNull { it.id == "pulso" }?.nota
        val why = listOfNotNull(
            if (r.fallos > can) "${r.fallos} fallos: se admite${if (can == 1) "" else "n"} $can" else null,
            r.parones.takeIf { it.isNotEmpty() }?.let { "te has parado en ${article(it.map(::real))}" },
            if (min != null && r.tempoTocado < min * SLACK) "vas a $tempo negras/min y se piden $min" else null,
            if (pulse != null && pulse < MIN_PULSE && r.parones.isEmpty()) "el pulso no es regular" else null)
        val start = r.tocadas.filter { it.esperada >= 0 }.minOf { it.ms } - LEAD_MS
        val take = p.copy(notes = p.notes.filter { it.onsetMs >= start })
        return HomeworkAttempt(at, tempo, target.roundToInt(), r.fallos, r.notasEsperadas, r.nota, why.isEmpty(), why,
            r.sitiosFallo.map { real(maxOf(1, passage.measureOf(it))) }.distinct().sorted(), r.perdonadas, TakeCodec.encode(take))
    }

    private fun article(bars: List<Int>) = Bars.text(bars).let { if (it.startsWith("compás")) "el $it" else "los $it" }

    /** Teclas falladas (equivocadas y de más), para ponerlas aparte en el MIDI. */
    fun wrongKeys(r: EvaluationResult): Set<Pair<Int, Double>> =
        r.tocadas.filter { it.estado != com.pianopro.core.eval.PlayedStatus.CORRECTA }.mapTo(HashSet()) { it.pitch to it.ms }
}
