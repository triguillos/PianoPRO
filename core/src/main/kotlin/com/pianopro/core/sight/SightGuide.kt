package com.pianopro.core.sight

import com.pianopro.core.away.NoteNames
import com.pianopro.core.away.AwayProfiles
import com.pianopro.core.model.Hand
import com.pianopro.core.model.Score
import com.pianopro.core.notation.PopArranger
import kotlin.math.abs
import kotlin.random.Random

/** Algo que hay que buscar en la partitura antes de tocar. [bars] = los compases donde está la respuesta, para señalarlos. */
data class LookQuestion(val text: String, val options: List<String>, val answer: Int, val explain: String, val bars: IntRange? = null)

/** Una posición que preparar antes de empezar: [pitches] = las teclas que se aprietan a la vez. */
data class HandTarget(val title: String, val detail: String, val pitches: Set<Int>)

/** Un ritmo de la pieza para marcarlo en una tecla: figuras (con «|» entre compases) y en qué compás empieza. */
data class SightRhythm(val pattern: String, val beats: Int, val bar: Int)

/**
 * El Tutor de lectura a primera vista: qué se mira antes de tocar una pieza que no se ha visto nunca. Todo sale de la partitura, así
 * que vale para cualquiera. En las piezas de acordes se leen acordes y ritmo; las notas, cuando la pieza trae melodía que tocar.
 */
object SightGuide {
    private const val TARGETS = 4

    /** true si lo que toca el alumno son acordes (los acompañamientos de Piano moderno). */
    fun chordal(score: Score) = score.chords.isNotEmpty() && score.notes.filter { it.hand == Hand.RIGHT }.groupBy { it.startBeat }.values.all { it.size > 1 }
        || score.chords.isNotEmpty() && score.backing.isNotEmpty() && score.hasLeftHand && score.hasRightHand

    private fun main(score: Score) = if (score.notes.any { it.hand == Hand.RIGHT }) Hand.RIGHT else Hand.LEFT
    private fun bar(score: Score, beat: Double) = maxOf(1, score.measureOf(beat))
    private fun name(score: Score, pitch: Int) = AwayProfiles.spell(pitch, score.keyFifths ?: 0)

    fun look(score: Score): List<LookQuestion> {
        val rnd = Random(score.notes.sumOf { it.pitch } + score.title.length)
        val out = mutableListOf<LookQuestion>()
        fun ask(text: String, right: String, others: List<String>, explain: String, bars: IntRange? = null) {
            val o = (listOf(right) + others.filter { it != right }.distinct().take(2)).shuffled(rnd)
            if (o.size > 1) out += LookQuestion(text, o, o.indexOf(right), explain, bars)
        }
        val beats = score.beatsPerMeasureNum
        ask("Lo primero, el compás. ¿Cuántos pulsos tiene cada uno?", "$beats", listOf("4", "3", "2"),
            "Lo dice el número de arriba del compás, al principio de la partitura: $beats/${score.beatUnit}. Cuenta un compás entero antes de empezar.", 1..1)
        val fifths = score.keyFifths ?: 0
        if (fifths != 0 && !chordal(score)) {
            val sharps = listOf("Fa", "Do", "Sol", "Re", "La", "Mi", "Si"); val n = abs(fifths)
            val list = if (fifths > 0) sharps else sharps.reversed()
            fun some(k: Int) = "$k ${if (fifths > 0) "sostenido" else "bemol"}${if (k == 1) "" else "s"}"
            ask("Ahora la armadura. ¿Cuántas alteraciones trae?", some(n), listOf(some(n + 1), if (n > 1) some(n - 1) else "Ninguna"),
                "Vale para toda la pieza: ${list.take(n).joinToString(", ")} ${if (fifths > 0) "sostenido" else "bemol"}${if (n == 1) "" else "s"}.", 1..1)
        }
        val total = maxOf(1, score.totalMeasures())
        if (chordal(score)) {
            val names = score.chords.map { it.text }
            ask("¿Con qué acorde empieza?", names.first(), names.drop(1).distinct() + listOf("G", "F", "Am"), "Está escrito encima del primer compás. Pon la mano ahí antes de contar.", 1..1)
            score.chords.getOrNull(1)?.let { c ->
                val b = bar(score, c.beat)
                ask("¿En qué compás cambia el acorde por primera vez?", "En el $b", listOf(b + 1, b - 1, b + 2).filter { it in 1..total }.map { "En el $it" },
                    "En el compás $b pasa a ${c.text}. Buscar los cambios es lo más útil: entre uno y otro la mano no se mueve.", b..b)
            }
            if (names.size > 1) ask("¿Cuántos acordes distintos vas a tocar?", "${names.distinct().size}", listOf(names.distinct().size + 1, names.distinct().size - 1, names.distinct().size + 2).filter { it > 0 }.map { "$it" },
                "Son ${names.distinct().joinToString(", ")}. Con esas posiciones preparadas tienes la pieza entera.")
        } else {
            val h = main(score)
            val line = score.notes.filter { it.hand == h }.groupBy { it.startBeat }.toSortedMap().values.map { l -> l.maxBy { it.pitch } }
            val first = line.first(); val b = bar(score, first.startBeat)
            ask("¿Con qué nota empieza la ${h.etiqueta}?", NoteNames.es(name(score, first.pitch)), listOf(2, -2, 4, 5).map { NoteNames.es(name(score, first.pitch + it)) },
                "Empieza en ${NoteNames.es(name(score, first.pitch))}. Coloca la mano ahí antes de contar.", b..b)
            line.zipWithNext().filter { (a, c) -> abs(a.pitch - c.pitch) >= 5 }.maxByOrNull { (a, c) -> abs(a.pitch - c.pitch) }?.let { (a, c) ->
                val at = bar(score, c.startBeat); val from = bar(score, a.startBeat)
                ask("¿Dónde está el salto más grande?", "En el compás $at", (1..total).filter { it != at && it != from }.shuffled(rnd).take(2).map { "En el compás $it" },
                    "De ${NoteNames.es(name(score, a.pitch))} a ${NoteNames.es(name(score, c.pitch))}. Los saltos se buscan antes; lo demás va por notas vecinas.", from..at)
            }
            repeated(score)?.let { (x, y) ->
                ask("¿Qué compás es igual que el $x?", "El $y", (1..total).filter { it != x && it != y && !same(score, x, it) }.shuffled(rnd).take(2).map { "El $it" },
                    "El $y repite el $x: lo que se repite ya no hay que leerlo de nuevo.", y..y)
            }
        }
        return out.take(4)
    }

    private fun content(score: Score, bar: Int): List<Any> { val s = score.measureStart(bar)
        return score.notes.filter { score.measureOf(it.startBeat) == bar }.map { listOf(Math.round((it.startBeat - s) * 48), it.pitch, it.hand) }.toSet().toList() }
    private fun same(score: Score, a: Int, b: Int) = content(score, a).toSet() == content(score, b).toSet()
    private fun repeated(score: Score): Pair<Int, Int>? {
        val total = score.totalMeasures()
        for (a in 1..total) for (b in a + 1..total) if (content(score, a).size > 1 && same(score, a, b)) return a to b
        return null
    }

    /** Dos compases seguidos de la pieza para marcar su ritmo, los que más figuras distintas tienen; null si no se pueden escribir con figuras sueltas. */
    fun rhythm(score: Score): SightRhythm? {
        if (score.beatUnit != 4 || score.beatsPerMeasureNum !in 2..4) return null
        val beats = score.beatsPerMeasureNum
        fun of(h: Hand) = score.notes.filter { it.hand == h }.let { ns -> (1 until score.totalMeasures()).mapNotNull { b ->
            val x = AwayProfiles.barRhythm(ns, score.measureStart(b), beats) ?: return@mapNotNull null
            val y = AwayProfiles.barRhythm(ns, score.measureStart(b + 1), beats) ?: return@mapNotNull null
            SightRhythm("$x | $y", beats, b) } }
        fun interest(r: SightRhythm) = r.pattern.split(' ').let { t -> t.distinct().size * 10 + t.size }
        return (of(Hand.RIGHT) + of(Hand.LEFT)).maxByOrNull(::interest)
    }

    /** Lo que se deja preparado antes de empezar: los acordes de la pieza o la primera posición de cada mano. */
    fun targets(score: Score): List<HandTarget> {
        val out = LinkedHashMap<Set<Int>, HandTarget>()
        fun add(t: HandTarget) { if (t.pitches.isNotEmpty() && t.pitches !in out) out[t.pitches] = t }
        fun at(h: Hand, beat: Double) = score.notes.filter { it.hand == h && abs(it.startBeat - beat) < 0.05 }.map { it.pitch }.toSet()
        if (chordal(score) || score.chords.isNotEmpty() && score.hasLeftHand) {
            val h = if (chordal(score)) Hand.RIGHT else Hand.LEFT
            if (h == Hand.LEFT) firstNote(score, Hand.RIGHT)?.let(::add)
            val seen = HashSet<String>()
            score.chords.forEachIndexed { i, c ->
                if (!seen.add(c.text)) return@forEachIndexed
                val end = score.chords.getOrNull(i + 1)?.beat ?: score.endBeat
                // Las teclas del acorde, aunque el estilo las toque una detrás de otra
                val tones = PopArranger.parseChord(c.text).let { p -> p.intervals.map { (p.pc + it) % 12 } }
                val block = score.notes.filter { it.hand == h && it.startBeat >= c.beat - 0.05 && it.startBeat < end - 0.05 }.groupBy { it.startBeat }.toSortedMap().values
                    .firstOrNull { it.size > 1 }?.map { it.pitch }?.toSet() ?: at(h, c.beat)
                add(HandTarget("${c.text} con la ${h.etiqueta}", block.sorted().joinToString(", ") { NoteNames.es(name(score, it)) }, block.filter { it % 12 in tones }.toSet().ifEmpty { block }))
            }
        } else for (h in listOf(Hand.RIGHT, Hand.LEFT)) firstNote(score, h)?.let(::add)
        return out.values.take(TARGETS)
    }

    private fun firstNote(score: Score, h: Hand): HandTarget? {
        val ns = score.notes.filter { it.hand == h }; val first = ns.minByOrNull { it.startBeat } ?: return null
        val group = ns.filter { abs(it.startBeat - first.startBeat) < 0.05 }.map { it.pitch }.toSet()
        val low = ns.minOf { it.pitch }; val high = ns.maxOf { it.pitch }
        fun es(p: Int) = NoteNames.es(name(score, p))
        return HandTarget(h.etiqueta.replaceFirstChar { it.uppercase() } + ": " + group.sorted().joinToString(" y ") { es(it) },
            if (low == high) "Toda la pieza va en esa tecla." else "Va desde ${es(low)} hasta ${es(high)}" + if (high - low <= 9) ": casi no hay que mover la mano." else ".", group)
    }
}
