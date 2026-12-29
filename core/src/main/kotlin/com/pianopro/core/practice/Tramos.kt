package com.pianopro.core.practice

import com.pianopro.core.model.Score
import kotlin.math.roundToInt

/** Lo que ya se sabe de una frase por el Tutor. */
enum class Known { NADA, MANOS, JUNTAS }

/**
 * Un tramo de la obra (compases [from] a [to]) y cómo va. Los días son días naturales (epochDay).
 * [learned] = día en que se aprendió, o se reparó, por última vez; [holds] = días distintos en que ha salido en frío desde entonces.
 */
data class Tramo(val from: Int, val to: Int, val learned: Long? = null, val holds: Int = 0, val last: Long = 0, val slipped: Boolean = false) {
    val bars get() = from..to
    val state get() = when {
        learned == null -> State.NUEVO
        slipped && holds == 0 -> State.REPARADO
        holds == 0 -> State.APRENDIDO
        holds < Tramos.SETTLED -> State.SE_MANTIENE
        else -> State.ASENTADO
    }
    /** Día desde el que toca comprobarlo en frío, o null si no toca. */
    val due: Long? get() = if (learned == null || holds >= Tramos.SETTLED) null else if (holds == 0) learned + 1 else last + Tramos.SECOND_CHECK

    enum class State(val etiqueta: String) { NUEVO("Nuevo"), APRENDIDO("Aprendido"), REPARADO("Reparado"), SE_MANTIENE("Se mantiene"), ASENTADO("Asentado") }
}

/**
 * La obra, por tramos: se aprende uno, se deja reposar y al día siguiente se comprueba en frío antes de empezar otro.
 *
 * Que un tramo salga limpio el día que se aprende solo dice que hoy sale. Queda asentado cuando ha salido en frío (a la primera)
 * en [SETTLED] días distintos: el siguiente y otro, [SECOND_CHECK] días después. Si no sale, se repara y la cuenta vuelve a empezar.
 * Cuántos compases y cuántos días son una elección razonable, no el resultado de un estudio.
 */
class Tramos(list: List<Tramo>, hard: Map<Int, Stuck> = emptyMap()) {
    /** Días distintos en que algo se ha resistido, y el último. */
    data class Stuck(val days: Int, val last: Long)
    /** Compases que se resisten (y, con el número negativo, tramos enteros: -1 es el primero). */
    var hard: Map<Int, Stuck> = hard; private set
    /** Compases pendientes: se han resistido [PENDING_DAYS] días. Se avanza igual y se tocan sueltos un poco cada día. */
    val pending: Set<Int> get() = hard.filter { (b, s) -> b > 0 && s.days >= PENDING_DAYS }.keys

    /** Hoy no ha habido manera. Devuelve true si ya van [PENDING_DAYS] días: no se aplaza más. */
    fun resists(what: Int, day: Long): Boolean {
        val s = hard[what]
        val now = if (s?.last == day) s else Stuck((s?.days ?: 0) + 1, day)
        hard = hard + (what to now)
        return now.days >= PENDING_DAYS
    }
    fun solved(what: Int) { hard = hard - what }

    var list: List<Tramo> = list; private set

    fun at(bar: Int): Int = list.indexOfFirst { bar in it.bars }

    private fun change(i: Int, f: (Tramo) -> Tramo) { list = list.mapIndexed { k, t -> if (k == i) f(t) else t } }

    /** Aprendido hoy (o reparado hoy): la comprobación, mañana. */
    fun learn(i: Int, day: Long) = change(i) { it.copy(learned = day, holds = 0, last = day) }

    /** La primera pasada del día, sin calentar. */
    fun check(i: Int, ok: Boolean, day: Long) = change(i) {
        val due = it.due
        when {
            it.learned == null -> it
            !ok -> it.copy(learned = day, holds = 0, last = day, slipped = true)
            due == null || day < due -> it
            // Con un compás pendiente se mantiene, pero no queda asentado
            else -> it.copy(holds = if (pending.any { b -> b in it.bars }) minOf(it.holds + 1, SETTLED - 1) else it.holds + 1, last = day, slipped = false)
        }
    }

    /** Los [n] primeros ya se habían aprendido. */
    internal fun adopt(n: Int, settled: Boolean, day: Long) {
        list = list.mapIndexed { i, t -> if (i >= n) t else if (settled || i < n - 2) t.copy(learned = day - 10, holds = SETTLED, last = day - SECOND_CHECK)
            else t.copy(learned = day - 10, holds = SETTLED - 1, last = day - SECOND_CHECK) }
    }

    /** Los [n] primeros se han dejado atrás; el que siga como nuevo (se partió un tramo largo a medio aprender) se comprueba hoy. */
    internal fun passed(n: Int, day: Long) { for (i in 0 until n) if (list[i].learned == null) change(i) { it.copy(learned = day - 1, last = day - 1) } }

    /** Todo vuelve a ser nuevo. */
    internal fun forget() { hard = emptyMap(); list = list.map { Tramo(it.from, it.to) } }

    /** Los que toca comprobar en frío. */
    fun due(day: Long): List<Int> = list.indices.filter { i -> list[i].due?.let { it <= day } == true }

    /** El último tramo que se ha aprendido o reparado hoy: lo nuevo ya puede esperar a mañana. */
    fun today(day: Long): Tramo? = list.lastOrNull { it.learned == day }

    /** Al acabar el tramo [i] toca unir los últimos: del primer al último tramo del grupo. Con pocos tramos basta con la obra entera. */
    fun group(i: Int): IntRange? = if ((i + 1) % GROUP == 0 && list.size - (i + 1) >= 2) (i + 1 - GROUP)..i else null

    fun save(): String = list.joinToString(",") { "${it.from}-${it.to}:${it.learned ?: ""}:${it.holds}:${it.last}:${if (it.slipped) 1 else 0}" } +
        if (hard.isEmpty()) "" else "|" + hard.entries.joinToString(",") { (b, s) -> "$b:${s.days}:${s.last}" }

    companion object {
        /** Compases nuevos de dificultad media que tiene un tramo, más o menos. */
        const val BARS = 8.0
        /** Compases que tiene como mucho, por fáciles que sean y aunque se repitan. Solo lo pasa una frase que sea más larga ella sola. */
        const val MAX_BARS = 16
        const val SETTLED = 2
        const val PENDING_DAYS = 2
        const val SECOND_CHECK = 3L
        const val GROUP = 3
        /** Por debajo de esta velocidad de inicio el pasaje es difícil (cuenta doble); por encima de [EASY], fácil (cuenta la mitad). */
        const val HARD = 0.35
        const val EASY = 0.75

        /** Reparte las frases en tramos. Una frase nunca se corta. Las que se repiten no suman trabajo, pero sí compases. */
        fun split(phrases: List<Phrase>, score: Score, tempo: RehearsalTempo): Tramos {
            val seen = ArrayList<Set<Triple<Int, Int, Any>>>()
            val out = ArrayList<Tramo>(); var from = -1; var to = -1; var w = 0.0
            for (p in phrases) {
                val print = print(score, p)
                val again = seen.any { alike(it, print) }
                if (!again) seen += print
                val start = tempo.plan(p.fromBar, p.toBar, com.pianopro.core.model.HandSelection.BOTH).start
                val own = if (again) 0.0 else p.bars * (if (start <= HARD + 1e-6) 2.0 else if (start >= EASY - 1e-6) 0.5 else 1.0)
                if (from > 0 && (w > 0 && w + own > BARS * 1.25 || p.toBar - from + 1 > MAX_BARS)) { out += Tramo(from, to); from = -1; w = 0.0 }
                if (from < 0) from = p.fromBar
                to = p.toBar; w += own
            }
            if (from > 0) out += Tramo(from, to)
            return Tramos(out)
        }
        private fun print(s: Score, p: Phrase): Set<Triple<Int, Int, Any>> {
            val b0 = if (p.fromBar <= 1) 0.0 else s.measureStart(p.fromBar); val b1 = s.measureStart(p.toBar + 1)
            return s.notes.filter { it.startBeat >= b0 - 1e-6 && it.startBeat < b1 - 1e-6 }.map { Triple(((it.startBeat - b0) * 12).roundToInt(), it.pitch, it.hand as Any) }.toSet()
        }
        private fun alike(a: Set<Triple<Int, Int, Any>>, b: Set<Triple<Int, Int, Any>>) = maxOf(a.size, b.size).let { it > 0 && a.count { x -> x in b } >= 0.9 * it }

        /** Lo guardado, si sigue encajando con las frases de la obra (al cambiar de arreglo o de partitura puede no hacerlo). */
        fun load(s: String?, phrases: List<Phrase>): Tramos? {
            val l = s?.substringBefore("|")?.split(",")?.map { e ->
                val f = e.split(":"); val b = f[0].split("-").map { it.toIntOrNull() ?: return null }
                if (f.size < 5 || b.size != 2) return null
                Tramo(b[0], b[1], f[1].toLongOrNull(), f[2].toIntOrNull() ?: 0, f[3].toLongOrNull() ?: 0, f[4] == "1")
            } ?: return null
            val fits = l.first().from == phrases.first().fromBar && l.last().to == phrases.last().toBar &&
                l.zipWithNext().all { (a, b) -> b.from == a.to + 1 } && l.all { t -> phrases.any { it.fromBar == t.from } && phrases.any { it.toBar == t.to } }
            val hard = s.substringAfter("|", "").split(",").mapNotNull { e -> val f = e.split(":").mapNotNull { it.toLongOrNull() }
                if (f.size == 3) f[0].toInt() to Stuck(f[1].toInt(), f[2]) else null }.toMap()
            return if (fits) shorten(l, hard, phrases) else null
        }

        /** En la 0.38.0 un tramo con repeticiones podía pasar de [MAX_BARS]: se parte por sus frases, y cada parte sigue como estaba. */
        private fun shorten(l: List<Tramo>, hard: Map<Int, Stuck>, phrases: List<Phrase>): Tramos {
            val out = ArrayList<Tramo>(); val stuck = HashMap(hard.filterKeys { it > 0 })
            l.forEachIndexed { i, t ->
                val first = out.size; var from = t.from; var to = t.from - 1
                if (t.bars.count() > MAX_BARS) for (p in phrases) if (p.fromBar in t.bars) {
                    if (to >= from && p.toBar - from + 1 > MAX_BARS) { out += t.copy(from = from, to = to); from = p.fromBar }
                    to = p.toBar
                }
                out += t.copy(from = from)
                hard[-1 - i]?.let { s -> for (k in first until out.size) stuck[-1 - k] = s }
            }
            return Tramos(out, stuck)
        }
    }
}

/**
 * Mira si en este rato se sigue mejorando. Cuenta las vueltas con fallos que no superan la mejor: a las [LAPS] conviene cambiar algo y,
 * si otras tantas después sigue igual (o cada vuelta sale peor que la anterior), dejarlo para mañana.
 */
class Improvement {
    enum class Advice { SEGUIR, CAMBIAR, DESCANSAR }
    private var best = -1.0
    private var stuck = 0
    private var changed = false
    private val recent = ArrayDeque<Double>()

    fun lap(percent: Int, speed: Double, good: Boolean): Advice {
        // Más aciertos o más velocidad: las dos cosas son mejorar
        val v = percent * (0.5 + 0.5 * speed)
        recent += v; if (recent.size > FALLING + 1) recent.removeFirst()
        if (good || v > best + 0.5) { best = maxOf(best, v); stuck = 0; if (good) { recent.clear(); changed = false }; return Advice.SEGUIR }
        stuck++
        val falling = recent.size == FALLING + 1 && recent.zipWithNext().all { (a, b) -> b < a } && recent.last() < best * 0.8
        if (falling || stuck >= LAPS && changed) return Advice.DESCANSAR
        if (stuck >= LAPS) { stuck = 0; changed = true; return Advice.CAMBIAR }
        return Advice.SEGUIR
    }
    fun reset() { best = -1.0; stuck = 0; changed = false; recent.clear() }

    companion object { const val LAPS = 4; const val FALLING = 3 }
}

/** Distingue un fallo suelto de tropezar siempre en el mismo compás: fallado en [TIMES] de las últimas [WINDOW] vueltas. */
class SameBar {
    private val last = ArrayDeque<Set<Int>>()

    /** Apunta los fallos de una vuelta. Devuelve el compás en el que se ha vuelto a tropezar en ella, o null si no hay ninguno que se repita. */
    fun lap(errorsByBar: Map<Int, Int>): Int? {
        val now = errorsByBar.filterValues { it > 0 }
        last += now.keys.toSet(); if (last.size > WINDOW) last.removeFirst()
        return now.entries.filter { (b, _) -> last.count { b in it } >= TIMES }.maxWithOrNull(compareBy({ e -> last.count { e.key in it } }, { it.value }))?.key
    }
    fun reset() = last.clear()

    companion object { const val WINDOW = 3; const val TIMES = 2 }
}
