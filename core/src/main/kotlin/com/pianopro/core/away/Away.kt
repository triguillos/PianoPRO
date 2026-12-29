package com.pianopro.core.away

import com.pianopro.core.curriculum.ModernCourse
import com.pianopro.core.curriculum.PieceSource
import com.pianopro.core.curriculum.UnitCourse
import com.pianopro.core.curriculum.UnitCourses
import com.pianopro.core.ear.EarKind
import com.pianopro.core.ear.EarSpec
import com.pianopro.core.model.Hand
import com.pianopro.core.model.Score
import com.pianopro.core.notation.ReadingGenerator
import com.pianopro.core.notation.SimpleNotation
import com.pianopro.core.progress.ProgressCalculator
import com.pianopro.core.progress.UserProfile
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.random.Random

/**
 * Modo «Sin piano»: sesiones cortas de lectura, ritmo, teoría y oído para cuando no hay piano delante.
 * Lo que sale depende de la lección del curso ([AwayProfile]) y de lo que se falló los días anteriores ([AwayState]).
 */
enum class AwayBlock(val label: String) { NOTAS("Leer notas"), RITMO("Ritmo"), TEORIA("Teoría"), OIDO("Oído") }

/** Una pregunta. [key] la identifica en el repaso; [again] = vuelve a salir en la misma sesión porque se falló. */
sealed class AwayTask {
    abstract val key: String
    abstract val again: Boolean
    abstract val block: AwayBlock

    data class Note(val name: String, val clef: Char, override val again: Boolean = false) : AwayTask() {
        override val key get() = "nota:$clef:$name"
        override val block get() = AwayBlock.NOTAS
        val pitch get() = SimpleNotation.pitchOf(name)
    }
    /** [pattern] = figuras separadas por espacios, con «|» entre compases. */
    data class Rhythm(val pattern: String, val beats: Int, val tempo: Double, override val again: Boolean = false) : AwayTask() {
        override val key get() = "ritmo:$beats:$pattern"
        override val block get() = AwayBlock.RITMO
    }
    data class Theory(val question: TheoryQuestion, override val again: Boolean = false) : AwayTask() {
        override val key get() = "teoria:${question.id}"
        override val block get() = AwayBlock.TEORIA
    }
    data class Ear(val kind: AwayEar, val answer: String, val options: List<String>, override val again: Boolean = false) : AwayTask() {
        override val key get() = "oido:${kind.name}:$answer"
        override val block get() = AwayBlock.OIDO
    }

    fun repeated(): AwayTask = when (this) {
        is Note -> copy(again = true); is Rhythm -> copy(again = true); is Theory -> copy(again = true); is Ear -> copy(again = true)
    }
}

enum class AwayEar(val question: String) {
    /** Dos notas: ¿la segunda es más aguda o más grave? */
    DIRECCION("Suenan dos notas. ¿Hacia dónde va la segunda?"),
    CALIDAD("Suena un acorde. ¿De qué tipo es?"),
    INTERVALO("Suenan dos notas, primero seguidas y luego juntas. ¿Qué intervalo es?"),
    GRADOS("Después de la cadencia de Do mayor suena un acorde. ¿Qué grado es?"),
    /** Suena un ritmo: ¿cuál de los escritos es? [AwayTask.Ear.options] son los ritmos. */
    COMPAS("¿Qué ritmo ha sonado?"),
}

/** Lo que el alumno ya conoce, según la unidad por la que va. */
data class AwayProfile(
    val treble: List<String>, val bass: List<String>,
    /** Ritmos de un compás: pulsos del compás y figuras. Los últimos son los más recientes. */
    val rhythms: List<Pair<Int, String>>,
    val ear: List<EarSpec>,
    val level: Int,
    val figures: Set<String>,
    val modern: Boolean = false,
    /** Dónde va en el curso («Unidad 2.5 · Las corcheas»), o null si no ha empezado ninguno. */
    val unitLabel: String? = null,
    /** Notas de la unidad actual: salen más. */
    val fresh: Set<String> = emptySet(),
    /** Hasta dónde ha visto, como posición en [TheoryLessons.school] o [TheoryLessons.modern]. */
    val reached: Int = 0,
) {
    /** true si ya se ha visto la clase que enseña esta pregunta. */
    fun knows(q: TheoryQuestion) = TheoryLessons.at(q.id, modern)?.let { it <= reached } ?: false
    /** true si la enseña la unidad en curso o una de las dos anteriores: sale más. */
    fun isRecent(q: TheoryQuestion) = TheoryLessons.at(q.id, modern)?.let { it in reached - 2..reached } ?: false
}

object AwayProfiles {
    private val R = ReadingGenerator
    private val T_START = listOf("C4", "D4", "E4", "F4", "G4")
    private val B_START = listOf("C3", "D3", "E3", "F3", "G3")
    private fun whites(from: String, to: String): List<String> {
        val a = NoteNames.step(from); val b = NoteNames.step(to)
        return (a..b).map { "CDEFGAB"[it % 7].toString() + it / 7 }
    }
    fun byPitch(l: Collection<String>) = l.distinct().sortedBy { SimpleNotation.pitchOf(it) }

    /** Sin curso empezado: lo primero de Iniciación. */
    val beginner = AwayProfile(T_START, emptyList(), (R.R_BLANCAS + R.R_NEGRAS).map { 4 to it }, emptyList(), 1, setOf("w", "h", "q"))

    /**
     * Curso que marca el nivel. Abrir otro curso por curiosidad, o probar en él una pieza suelta, no lo cambia: hacen falta
     * tres evaluaciones recientes; si no, manda el curso con más evaluaciones entre las últimas. Sin ninguna evaluación solo
     * cuenta el abierto si es de los que empiezan de cero.
     */
    fun levelCourse(user: UserProfile, opened: String?): UnitCourse? {
        val recent = user.history.sortedByDescending { it.timestamp }.mapNotNull { UnitCourses.courseOfItem(it.itemId) }.take(20)
        val open = opened?.let { UnitCourses.course(it) }
        val placed = open != null && (user.placedUnits[open.id] ?: 0) > 0
        return when {
            open != null && (placed || recent.count { it.id == open.id } >= 3) -> open
            recent.isNotEmpty() -> recent.groupingBy { it }.eachCount().maxBy { it.value }.key
            else -> open?.takeIf { it.id == "esc" || it.id == ModernCourse.ID }
        }
    }

    /** Curso que está siguiendo: el pedido, o el de su última evaluación. */
    fun courseOf(user: UserProfile, preferred: String?): UnitCourse? =
        preferred?.let { UnitCourses.course(it) }
            ?: user.history.sortedByDescending { it.timestamp }.firstNotNullOfOrNull { UnitCourses.courseOfItem(it.itemId) }

    fun of(user: UserProfile, preferredCourse: String? = null): AwayProfile {
        val course = levelCourse(user, preferredCourse) ?: return beginner
        val current = ProgressCalculator(user).currentUnit(course) ?: return of(course, null)
        // La unidad que aún no se ha empezado no se da por vista: se pregunta hasta la anterior
        val started = user.history.any { it.itemId.startsWith(current.id + "-") }
        val i = course.units.indexOf(current)
        return of(course, if (started || i == 0) current.id else course.units[i - 1].id)
    }

    /** [unitId] = última unidad vista (null = curso terminado). */
    fun of(course: UnitCourse, unitId: String?): AwayProfile {
        val units = course.units
        val idx = units.indexOfFirst { it.id == unitId }.let { if (it < 0) units.lastIndex else it }
        val unit = units[idx]
        val levelNo = course.levelOf(unit.id)?.number ?: 1
        val modern = course.id == ModernCourse.ID
        val treble = LinkedHashSet<String>(); val bass = LinkedHashSet<String>(); val fresh = LinkedHashSet<String>()
        val rhythms = LinkedHashSet<Pair<Int, String>>()
        val ear = mutableListOf<EarSpec>()
        val tok = Regex("((?:[A-G][#b]?\\d\\+?)+)[whqes]\\.?")
        for ((i, u) in units.take(idx + 1).withIndex()) for (p in u.step.items.flatMap { it.options }) when (val s = p.source) {
            is PieceSource.Escrita -> for ((text, set, clef) in listOf(Triple(s.spec.rh, treble, 't'), Triple(s.spec.lh, bass, 'b'))) {
                val notes = tok.findAll(text).flatMap { it.groupValues[1].split('+') }.filter { it.isNotEmpty() }.toList()
                set += notes
                if (i == idx) fresh += notes.map { "$clef:$it" }
                for (bar in text.split('|')) {
                    val r = bar.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.joinToString(" ") { t -> if (t.startsWith("r")) t else Regex("[whqes]\\.?$").find(t)!!.value }
                    // Un compás con un solo golpe no enseña ritmo
                    if (RhythmTap.onsets(r).size >= 2) { rhythms.remove(s.spec.beats to r); rhythms += s.spec.beats to r }
                }
            }
            is PieceSource.Oido -> ear += s.spec
            else -> {}
        }
        val number = unit.step.number
        // «Piano moderno» no lee el pentagrama hasta la 3.1, ni la clave de fa hasta la 3.2: antes no se preguntan notas
        if (modern) {
            if (number >= 31) treble += when { number < 39 -> whites("C4", "C5"); levelNo <= 4 -> whites("B3", "E5"); else -> whites("A3", "F5") }
            if (number >= 32) bass += if (number < 39) whites("C3", "C4") else whites("G2", "C4")
        } else {
            if (treble.isEmpty()) treble += T_START
            if (bass.isEmpty() && idx >= 2) bass += B_START
        }
        if (rhythms.isEmpty()) {
            val l = (R.R_BLANCAS + R.R_NEGRAS).toMutableList()
            if (modern && number >= 12) l += R.R_SILENCIOS
            if (modern && number >= 23) l += R.R_CORCHEAS
            if (modern && number >= 31) l += R.R_PUNTILLO
            if (modern && number >= 42) l += listOf("e q e q q", "q e q e q")
            rhythms += l.filter { RhythmTap.onsets(it).size >= 2 }.map { 4 to it }
        }
        // Las primeras unidades traen muy pocos ritmos distintos: se completan con otros de las mismas figuras
        if (rhythms.size < 6) rhythms += (R.R_BLANCAS + R.R_NEGRAS).filter { RhythmTap.onsets(it).size >= 2 }.map { 4 to it }
        val figures = rhythms.flatMap { it.second.split(' ') }.flatMap { t -> if (t.startsWith("r")) listOf("r", t.drop(1)) else listOf(t) }.toSet() + setOf("w", "h", "q")
        val level = when (course.id) {
            "esc" -> levelNo
            "esc1" -> 3; "esc2" -> 4; "esc3", "esc4" -> 5
            ModernCourse.ID -> minOf(4, levelNo)
            else -> 6
        }
        val heading = UnitCourses.heading(unit.step)
        return AwayProfile(byPitch(treble), byPitch(bass), rhythms.toList(), ear.filter { it.kind != EarKind.RITMO && it.kind != EarKind.MELODIA }, level, figures, modern,
            if (UnitCourses.displayNumber(unit.step) != null) "Unidad $heading" else heading, fresh,
            (if (modern) TheoryLessons.modern else TheoryLessons.school).indexOf(unit.id))
    }

    /** Notas y ritmos de una obra concreta, para prepararla sin piano. */
    fun ofPiece(score: Score): PieceStudy {
        fun names(h: Hand) = score.notes.filter { it.hand == h }.groupingBy { spell(it.pitch, score.keyFifths ?: 0) }.eachCount()
            .filterKeys { SimpleNotation.pitchOf(it) in 36..88 }
        val r = names(Hand.RIGHT); val l = names(Hand.LEFT)
        val bars = LinkedHashMap<String, Int>()
        if (score.beatUnit == 4 && score.meters.isEmpty() && score.beatsPerMeasureNum in 2..4) for (h in Hand.entries) {
            val ns = score.notes.filter { it.hand == h }
            for (b in 1..score.totalMeasures()) barRhythm(ns, score.measureStart(b), score.beatsPerMeasureNum)?.let { if (RhythmTap.onsets(it).size >= 2) bars.merge(it, 1, Int::plus) }
        }
        return PieceStudy(r, l, bars.entries.sortedByDescending { it.value }.map { it.key }, score.beatsPerMeasureNum)
    }

    /** Escribe con figuras el ritmo de un compás, o null si no se puede (tresillos, notas a contratiempo raras, ligaduras de compás…). */
    internal fun barRhythm(notes: List<com.pianopro.core.model.ScoreNote>, start: Double, beats: Int): String? {
        val end = start + beats
        if (notes.any { it.startBeat < start - 0.05 && it.startBeat + it.durationBeats > start + 0.2 }) return null
        val on = notes.filter { it.startBeat >= start - 0.02 && it.startBeat < end - 0.02 }.map { it.startBeat - start }.sorted()
            .fold(mutableListOf<Double>()) { acc, x -> if (acc.isEmpty() || x - acc.last() > 0.06) acc += x; acc }
        if (on.isEmpty() || on.any { Math.abs(it * 4 - Math.round(it * 4)) > 0.12 }) return null
        val q = on.map { Math.round(it * 4) / 4.0 }
        if (q.first() != 0.0) return null
        return q.indices.map { i ->
            val d = (if (i + 1 < q.size) q[i + 1] else beats.toDouble()) - q[i]
            LEN[d] ?: return null
        }.joinToString(" ")
    }
    private val LEN = mapOf(4.0 to "w", 3.0 to "h.", 2.0 to "h", 1.5 to "q.", 1.0 to "q", 0.75 to "e.", 0.5 to "e", 0.25 to "s")

    private val SHARP = arrayOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
    private val FLAT = arrayOf("C", "Db", "D", "Eb", "E", "F", "Gb", "G", "Ab", "A", "Bb", "B")
    private val MIXED = arrayOf("C", "C#", "D", "Eb", "E", "F", "F#", "G", "G#", "A", "Bb", "B")
    /** Nombre escrito de una tecla según la armadura (los bemoles con bemoles y los sostenidos con sostenidos). */
    fun spell(pitch: Int, fifths: Int): String = (when { fifths < 0 -> FLAT; fifths > 0 -> SHARP; else -> MIXED })[pitch % 12] + (pitch / 12 - 1)
}

/** Lo que hay que saber de una obra antes de tocarla. Notas de cada mano (con cuántas veces salen) y ritmos de compás, del más frecuente al menos. */
data class PieceStudy(val right: Map<String, Int>, val left: Map<String, Int>, val rhythms: List<String>, val beats: Int)

// ---------------------------------------------------------------------- repaso espaciado

/** Lo que se sabe de una pregunta: [box] sube al acertar en su día y vuelve a 0 al fallar; [due] = día (desde 1970) en que toca. */
@Serializable
data class AwayCard(val box: Int = 0, val due: Long = 0, val ok: Int = 0, val ko: Int = 0)

@Serializable
data class AwayDay(val ok: Int = 0, val ko: Int = 0, val sessions: Int = 0)

@Serializable
data class AwayState(
    val cards: Map<String, AwayCard> = emptyMap(),
    val days: Map<Long, AwayDay> = emptyMap(),
    /** Tiempo que se da para cada nota, en ms: baja al acertar y sube al fallar. */
    val paceMs: Double = START_PACE,
) {
    /** Días seguidos con alguna sesión, contando hasta hoy (o hasta ayer si hoy aún no ha practicado). */
    fun streak(today: Long): Int {
        var d = if ((days[today]?.sessions ?: 0) > 0) today else today - 1
        var n = 0
        while ((days[d]?.sessions ?: 0) > 0) { n++; d-- }
        return n
    }
    fun answered(task: AwayTask, right: Boolean, today: Long, slow: Boolean = false): AwayState {
        val c = cards[task.key] ?: AwayCard()
        val day = days[today] ?: AwayDay()
        val nd = if (right) day.copy(ok = day.ok + 1) else day.copy(ko = day.ko + 1)
        val nc = when {
            !right -> AwayCard(0, today + 1, c.ok, c.ko + 1)
            // Acertarla al repetirla en la misma sesión no cuenta: mañana vuelve a salir
            task.again -> c.copy(ok = c.ok + 1)
            slow -> c.copy(box = minOf(c.box, 1), due = today + 1, ok = c.ok + 1)
            c.ok + c.ko == 0 || c.due <= today -> { val b = minOf(c.box + 1, INTERVALS.lastIndex); c.copy(box = b, due = today + INTERVALS[b], ok = c.ok + 1) }
            else -> c.copy(ok = c.ok + 1)
        }
        val pace = if (task is AwayTask.Note && !task.again) (if (!right) paceMs * 1.12 else if (slow) paceMs else paceMs * 0.97).coerceIn(MIN_PACE, START_PACE) else paceMs
        return copy(cards = cards + (task.key to nc), days = days + (today to nd), paceMs = pace)
    }

    fun sessionDone(today: Long): AwayState = copy(days = days + (today to (days[today] ?: AwayDay()).let { it.copy(sessions = it.sessions + 1) }))

    fun encode(): String = JSON.encodeToString(serializer(), this)

    companion object {
        const val START_PACE = 9000.0
        const val MIN_PACE = 1800.0
        /** Días hasta la siguiente vez, según cuántas veces seguidas se ha acertado. */
        val INTERVALS = longArrayOf(1, 1, 3, 7, 15, 30, 60)
        private val JSON = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        fun decode(s: String?): AwayState = s?.let { runCatching { JSON.decodeFromString(serializer(), it) }.getOrNull() } ?: AwayState()
    }
}

// ---------------------------------------------------------------------- preparar las sesiones

class AwayPlanner(private val profile: AwayProfile, private val state: AwayState, private val today: Long, private val rnd: Random = Random.Default) {

    companion object {
        /** Cuántas preguntas falladas de un bloque se repiten como mucho en el mismo repaso; las demás vuelven otro día. */
        fun maxRepeats(asked: Int): Int = maxOf(2, asked / 4)
    }

    /** Sesión completa de 5 a 10 minutos: notas, ritmo, teoría y oído. */
    fun session(): List<AwayTask> = notes(12).let { n -> if (n.isEmpty()) rhythms(5) + theory(10) + ears(8) else n + rhythms(4) + theory(6) + ears(5) }

    fun block(b: AwayBlock): List<AwayTask> = when (b) {
        AwayBlock.NOTAS -> notes(25); AwayBlock.RITMO -> rhythms(8); AwayBlock.TEORIA -> theory(12); AwayBlock.OIDO -> ears(10)
    }

    private fun weight(key: String): Double {
        val c = state.cards[key] ?: return 2.0
        return when { c.ko > 0 && c.due <= today -> 8.0 / (1 + c.box); c.due <= today -> 2.0; else -> 0.6 / (1 + c.box) } + minOf(2.0, c.ko * 0.25)
    }

    /**
     * Elige [n] de [pool]: primero lo fallado que toca hoy (hasta dos tercios) y luego un sorteo que favorece lo nuevo y lo flojo.
     * Si hay pocas distintas se repiten, pero nunca dos veces seguidas.
     */
    private fun <T> pick(pool: List<T>, n: Int, key: (T) -> String, boost: (T) -> Double = { 1.0 }, repeat: Boolean = false): List<T> {
        if (pool.isEmpty()) return emptyList()
        val due = pool.filter { val c = state.cards[key(it)]; c != null && c.ko > 0 && c.box <= 1 && c.due <= today }.shuffled(rnd).take(maxOf(1, n * 2 / 3))
        val out = due.toMutableList()
        while (out.size < n) {
            val rest = pool.filter { it !in out }.ifEmpty { if (repeat && pool.size > 1) pool.filter { it != out.last() } else break }
            var x = rnd.nextDouble() * rest.sumOf { weight(key(it)) * boost(it) }
            out += rest.firstOrNull { x -= weight(key(it)) * boost(it); x <= 0 } ?: rest.last()
        }
        // Las repetidas no pueden quedar juntas al mezclar
        repeat(20) { val s = out.shuffled(rnd); if (s.zipWithNext().none { (a, b) -> a == b }) return s }
        return out
    }

    private fun notePool() = profile.treble.map { AwayTask.Note(it, 't') } + profile.bass.map { AwayTask.Note(it, 'b') }
    private fun theoryPool() = TheoryBank.all.filter { profile.knows(it) }
    /** Un ritmo guardado de otro día solo vuelve si todas sus figuras se han visto ya en el curso. */
    private fun canRead(pattern: String) = pattern.split(' ').filter { it != "|" }.all { t -> if (t.startsWith("r")) "r" in profile.figures && t.drop(1) in profile.figures else t in profile.figures }

    /** Cuántas de las cosas falladas que tocan hoy pueden salir: las que el alumno aún no ha visto en su curso no cuentan. */
    fun dueCount(): Int {
        val notes = notePool().mapTo(mutableSetOf()) { it.key }
        val theory = theoryPool().mapTo(mutableSetOf()) { "teoria:${it.id}" }
        return state.cards.count { (k, c) ->
            c.box <= 1 && c.ko > 0 && c.due <= today && when (k.substringBefore(':')) {
                "nota" -> k in notes
                "teoria" -> k in theory
                "ritmo" -> canRead(k.split(':', limit = 3)[2])
                else -> k.split(':', limit = 3).let { (_, kind, answer) ->
                    when (kind) {
                        AwayEar.DIRECCION.name -> true
                        AwayEar.COMPAS.name -> canRead(answer)
                        else -> profile.ear.any { it.kind.name == kind && answer in it.options }
                    }
                }
            }
        }
    }

    fun notes(n: Int): List<AwayTask> {
        return notesFrom(notePool(), n) { if ("${it.clef}:${it.name}" in profile.fresh) 1.6 else 1.0 }
    }
    /** En cada clave por separado: primero sol y luego fa, para no cambiar de clave a cada nota. */
    private fun notesFrom(pool: List<AwayTask.Note>, n: Int, boost: (AwayTask.Note) -> Double): List<AwayTask> =
        pick(pool, n, { it.key }, boost, repeat = true).sortedBy { if (it.clef == 't') 0 else 1 }.let { l ->
            // Al agrupar por clave pueden quedar dos iguales juntas: se separan
            val m = l.toMutableList()
            for (i in 1 until m.size) if (m[i] == m[i - 1]) (i + 1 until m.size).firstOrNull { m[it] != m[i] && m[it].clef == m[i].clef }?.let { j -> val t = m[i]; m[i] = m[j]; m[j] = t }
            m.filterIndexed { i, t -> i == 0 || t != m[i - 1] }
        }

    private fun tempo() = when { profile.level <= 1 -> 66.0; profile.level <= 3 -> 72.0; else -> 80.0 }

    fun rhythms(n: Int): List<AwayTask> {
        val recent = profile.rhythms.takeLast(12).toSet()
        val known = state.cards.filter { (k, c) -> k.startsWith("ritmo:") && c.ko > 0 && c.box <= 1 && c.due <= today }.keys
            .filter { canRead(it.split(':', limit = 3)[2]) }
            .mapNotNull { k -> k.split(':', limit = 3).let { p -> p[1].toIntOrNull()?.let { b -> AwayTask.Rhythm(p[2], b, tempo()) } } }
        val one = profile.rhythms.map { (b, r) -> AwayTask.Rhythm(r, b, tempo()) }
        val pool = if (profile.level < 2) one else {
            // Desde el segundo nivel, frases de dos compases
            val byMeter = profile.rhythms.groupBy { it.first }
            List(24) { profile.rhythms.random(rnd).let { (b, r) -> AwayTask.Rhythm(r + " | " + byMeter.getValue(b).random(rnd).second, b, tempo()) } }.distinct()
        }
        return pick((known + pool).distinctBy { it.key }, n, { it.key }, { t -> if ((t.beats to t.pattern.substringBefore(" |")) in recent) 1.6 else 1.0 })
    }

    fun theory(n: Int): List<AwayTask> {
        return pick(theoryPool(), n, { "teoria:${it.id}" }, { if (profile.isRecent(it)) 4.0 else 1.0 }).map { AwayTask.Theory(it) }
    }

    fun ears(n: Int): List<AwayTask> {
        val pool = mutableListOf<AwayTask.Ear>()
        val dir = listOf("Sube", "Baja", "Es la misma")
        dir.forEach { pool += AwayTask.Ear(AwayEar.DIRECCION, it, dir) }
        for (s in profile.ear) {
            val k = when (s.kind) { EarKind.CALIDAD -> AwayEar.CALIDAD; EarKind.INTERVALO -> AwayEar.INTERVALO; EarKind.GRADOS -> AwayEar.GRADOS; else -> continue }
            for (o in s.options) { pool.removeAll { it.kind == k && it.answer == o && it.options.size <= s.options.size }; if (pool.none { it.kind == k && it.answer == o }) pool += AwayTask.Ear(k, o, s.options) }
        }
        // ¿Qué ritmo ha sonado?: tres ritmos distintos del mismo compás
        for ((beats, l) in profile.rhythms.groupBy { it.first }) {
            val rs = l.map { it.second }.distinctBy { RhythmTap.onsets(it) }
            if (rs.size >= 3) for (r in rs.shuffled(rnd).take(4)) pool += AwayTask.Ear(AwayEar.COMPAS, r, (rs.filter { it != r }.shuffled(rnd).take(2) + r).shuffled(rnd).map { it }).takeIf { RhythmTap.beats(r) == beats.toDouble() } ?: continue
        }
        // Lo más fácil (sube o baja) pierde peso en cuanto hay otras cosas que oír
        return pick(pool, n, { it.key }, { if (it.kind == AwayEar.DIRECCION && profile.level >= 3) 0.3 else 1.0 }, repeat = true)
    }

    // ------------------------------------------------------------------ preparar una obra
    /** Las notas de la obra que conviene mirar: las falladas, las nuevas y las menos frecuentes, primero en sol y luego en fa. */
    fun pieceNotes(study: PieceStudy, n: Int = 14): List<AwayTask> {
        // Cada nota se lee en la clave en la que mejor cabe: una mano izquierda aguda suele ir en clave de sol, y al revés
        val pool = (study.right.keys.map { AwayTask.Note(it, if (SimpleNotation.pitchOf(it) >= 55) 't' else 'b') } +
            study.left.keys.map { AwayTask.Note(it, if (SimpleNotation.pitchOf(it) <= 65) 'b' else 't') }).distinct()
        return notesFrom(pool, minOf(n, maxOf(6, pool.size)), { if ((state.cards[it.key]?.box ?: 0) < 2) 2.0 else 1.0 })
    }

    fun pieceRhythms(study: PieceStudy, tempo: Double, n: Int = 4): List<AwayTask> =
        study.rhythms.take(8).sortedByDescending { RhythmTap.onsets(it).size }.take(n).map { AwayTask.Rhythm(it, study.beats, tempo.coerceIn(50.0, 84.0)) }
}
