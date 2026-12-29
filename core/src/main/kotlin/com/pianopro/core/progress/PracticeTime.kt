package com.pianopro.core.progress

import com.pianopro.core.curriculum.Item
import com.pianopro.core.curriculum.ItemKind
import com.pianopro.core.curriculum.Piece
import com.pianopro.core.curriculum.PieceSource
import com.pianopro.core.curriculum.StudyTime
import com.pianopro.core.model.Score
import kotlinx.serialization.Serializable

/**
 * Tiempo de estudio de verdad en una pieza (o en la clase de una unidad, con su id) un día; [start] = cuándo empezó y [device] = en qué
 * dispositivo (null en lo anterior a la 0.40.0): cada uno suma solo a lo suyo, y así al juntarlos no se pierde tiempo.
 */
@Serializable
data class PracticeEntry(val pieceId: String, val start: Long, val seconds: Int, val device: String? = null)

/** Minutos de estudio previstos de una pieza: aprenderla ([learn]) y tocarla entera una vez ([play]). */
data class PieceMinutes(val learn: Double, val play: Double, /** Tramos nuevos que tiene (0 = se aprende de una vez). */ val tramos: Int = 0) {
    /** Lo previsto hasta superarla, que son unas tres veces entera además de aprenderla. */
    val total get() = learn + 3 * play
}

/**
 * Lo que la sesión sabe del tiempo del alumno: [pieces] = lo previsto por la partitura de cada pieza, [pace] = su ritmo (0,7 = tarda el
 * 70 % de lo previsto), [spent] = minutos que ya ha dedicado otros días a cada pieza y [tramoDays] = días que piden los tramos que le
 * quedan por aprender de cada una, si los deja reposar. Todo es de antes de hoy: durante el día no cambia.
 */
data class SessionTimes(val pieces: Map<String, PieceMinutes> = emptyMap(), val pace: Double = 1.0, val spent: Map<String, Double> = emptyMap(),
                        val tramoDays: Map<String, Int> = emptyMap())

object PracticeTime {
    /** Más que esto sin tocar nada ya no es estudiar. */
    const val IDLE_SECONDS = 120
    /** Entre dos evaluaciones seguidas con menos de este hueco, se estaba estudiando (para los días sin tiempo guardado). */
    private const val GAP = 15 * 60_000L
    /** Minutos previstos que hacen falta para fiarse del ritmo medido tanto como de la previsión. */
    private const val TRUST = 30.0
    /** El ritmo es el de ahora: cuentan las últimas piezas. */
    private const val RECENT = 20

    /** Lo previsto para una pieza en su ejercicio. Los pasos del 80 y el 100 % ya vienen aprendidos del primero. */
    fun of(item: Item, piece: Piece, score: Score): PieceMinutes {
        val tempo = piece.maxTempo?.let { minOf(it, score.baseTempo) } ?: score.baseTempo
        val play = StudyTime.playMinutes(score, tempo)
        val learn = when {
            item.kind == ItemKind.PRIMERA_VISTA -> 2.0 - 2 * play
            item.kind == ItemKind.EXAMEN -> 2.0
            Lessons.sequential(item) && item.options.first().id != piece.id -> 0.0
            else -> StudyTime.learnMinutes(score)
        }
        val works = item.kind in Retention.WORKS && item.kind != ItemKind.EXAMEN && piece.source !is PieceSource.Tecnica
        val tramos = if (!works) 0 else com.pianopro.core.practice.Tramos.split(com.pianopro.core.practice.PhraseFinder.find(score), score,
            com.pianopro.core.practice.RehearsalTempo(score, tempo)).let { if (it.list.size > 1) it.fresh() else 0 }
        return PieceMinutes(learn, play, tramos)
    }

    /** Los ejercicios de oído no tienen partitura: lo previsto sale de sus preguntas. */
    fun ofEar(piece: Piece): PieceMinutes? = (piece.source as? PieceSource.Oido)?.let { PieceMinutes(0.0, it.spec.rounds * 0.4) }

    /** Minutos de cada pieza entre [from] y [to]. Los días en que la app aún no guardaba el tiempo se sacan de los huecos entre evaluaciones. */
    fun spent(user: UserProfile, from: Long, to: Long): Map<String, Double> {
        val out = HashMap<String, Double>()
        // Las canciones de Diversión se miden desde más tarde que los cursos: no dicen desde cuándo se guarda el tiempo
        val since = user.practice.filter { !isFun(it.pieceId) }.minOfOrNull { it.start } ?: Long.MAX_VALUE
        for (e in user.practice) if (e.start in from until to) out.merge(e.pieceId, e.seconds / 60.0, Double::plus)
        val old = user.history.filter { it.timestamp in from until minOf(to, since) }.sortedBy { it.timestamp }
        for ((a, b) in old.zipWithNext()) if (b.timestamp - a.timestamp < GAP) out.merge(b.pieceId, (b.timestamp - a.timestamp) / 60_000.0, Double::plus)
        return out
    }

    /** Canción del modo diversión (o su versión de «Piano moderno»), que no es de ningún curso. */
    fun isFun(pieceId: String) = pieceId.startsWith("fun-") || pieceId.startsWith("mysong~") || pieceId.startsWith(AppSongs.PREFIX)

    /** Minutos de cada pieza en cada día de [from] a [to], los dos incluidos (días desde 1970, en la hora de [zone]). */
    fun byDay(user: UserProfile, from: Long, to: Long, zone: java.time.ZoneId): Map<Long, Map<String, Double>> {
        fun start(day: Long) = java.time.LocalDate.ofEpochDay(day).atStartOfDay(zone).toInstant().toEpochMilli()
        return (from..to).associateWith { spent(user, start(it), start(it + 1)) }
    }

    /** Las últimas piezas superadas antes de [before]: de ellas sale el ritmo. Las obras largas a medias aún no dicen nada. */
    fun paceSample(user: UserProfile, before: Long): List<String> =
        user.history.asReversed().filter { it.superado && it.timestamp < before }.map { it.pieceId }.distinct().take(RECENT)

    /**
     * Ritmo del alumno: lo que ha tardado en sus últimas piezas entre lo previsto. Con pocos datos se queda cerca de lo previsto.
     */
    fun pace(user: UserProfile, pieces: Map<String, PieceMinutes>, before: Long): Double {
        var real = 0.0; var expected = 0.0
        for (id in paceSample(user, before)) {
            val p = pieces[id] ?: continue
            // Hasta superarla: repasarla después no cuenta como aprenderla
            val passed = user.history.first { it.pieceId == id && it.superado }.timestamp
            val m = spent(user, 0, passed + 1)[id] ?: continue
            real += m; expected += p.total
        }
        return ((real + TRUST) / (expected + TRUST)).coerceIn(0.4, 2.5)
    }

    fun times(user: UserProfile, pieces: Map<String, PieceMinutes>, startOfDay: Long) =
        SessionTimes(pieces, pace(user, pieces, startOfDay), spent(user, 0, startOfDay))

    /** Suma [seconds] a lo de hoy en esa pieza. */
    fun add(list: List<PracticeEntry>, pieceId: String, start: Long, seconds: Int, startOfDay: Long, device: String? = null): List<PracticeEntry> {
        val i = list.indexOfLast { it.pieceId == pieceId && it.start >= startOfDay && it.device == device }
        return if (i < 0) list + PracticeEntry(pieceId, start, seconds, device) else list.toMutableList().also { it[i] = it[i].copy(seconds = it[i].seconds + seconds) }
    }

    /** Une dos copias del mismo alumno: la misma anotación se queda con el tiempo mayor. */
    fun merge(a: List<PracticeEntry>, b: List<PracticeEntry>): List<PracticeEntry> =
        (a + b).groupBy { it.pieceId to it.start }.map { (_, l) -> l.maxBy { it.seconds } }.sortedBy { it.start }
}
