package com.pianopro.core.curriculum

import com.pianopro.core.notation.PopArranger
import com.pianopro.core.notation.PopSongs
import com.pianopro.core.notation.PopSpec
import com.pianopro.core.notation.PopTexture
import com.pianopro.core.notation.SimpleNotation
import com.pianopro.core.notation.WrittenSpec
import com.pianopro.core.progress.EvalRecord
import kotlin.math.abs
import kotlin.random.Random

/**
 * Lectura a primera vista: cada unidad trae una pieza que no se ha visto nunca. Es práctica, no examen: no se aprueba ni se suspende
 * y no cierra el paso. Como lo leído deja de ser nuevo, cada vez sale otra pieza del mismo nivel, y el Tutor enseña con una distinta.
 *
 * Las piezas nuevas se escriben sobre la marcha y salen siempre iguales a partir de su id: «<pieza>~otra~<n>» es la n-ésima lectura de ese
 * ejercicio y «<pieza>~guia~<n>», la n-ésima corta del Tutor.
 */
object SightReading {
    const val NOTE = "Para practicar cómo se lee algo que no has visto nunca. No se ensaya, no lleva nota y no cierra el paso."
    private const val OTHER = "~otra~"
    private const val GUIDE = "~guia~"
    /** Para que las del Tutor no coincidan nunca con las que se leen. */
    private const val GUIDE_SEED = 5_000
    private const val GUIDE_BARS = 4

    private val bases = HashMap<String, Piece>()
    private val makers = HashMap<String, (Int) -> Piece>()

    @Synchronized internal fun register(piece: Piece) { bases[piece.id] = piece }

    /** La lectura escrita de una unidad; [make] la escribe otra vez, distinta, para cada número (0 = la de siempre). */
    @Synchronized internal fun written(make: (Int) -> Piece): Piece = make(0).also { makers[it.id] = make }

    /** El id de la pieza de la unidad a la que pertenece una lectura. */
    fun baseOf(pieceId: String) = pieceId.substringBefore(OTHER).substringBefore(GUIDE)
    fun isGuide(pieceId: String) = GUIDE in pieceId

    /** true si es una lectura a primera vista de algún curso (también las que se examinaban antes). */
    fun isSight(pieceId: String): Boolean = base(baseOf(pieceId)) != null

    /**
     * true si lo tocado en ese ejercicio fue una lectura a primera vista. Una ya leída que luego se ensaya desde fuera del curso es una
     * pieza como las demás.
     */
    fun isReading(itemId: String, pieceId: String): Boolean =
        UnitCourses.isUnitItem(itemId) && isSight(pieceId) && (kinds[itemId] ?: ItemKind.PRIMERA_VISTA) == ItemKind.PRIMERA_VISTA

    private val kinds: Map<String, ItemKind> by lazy { UnitCourses.allSteps.flatMap { it.items }.associate { it.id to it.kind } }

    private fun base(id: String): Piece? { UnitCourses.all; return synchronized(this) { bases[id] } }

    /** La pieza de un id de aquí; null si no lo es. */
    fun piece(id: String): Piece? {
        val b = base(baseOf(id)) ?: return null
        return when {
            id == b.id -> b
            GUIDE in id -> id.substringAfter(GUIDE).toIntOrNull()?.takeIf { it >= 0 }?.let { guide(b, it) }
            else -> id.substringAfter(OTHER).toIntOrNull()?.takeIf { it > 0 }?.let { other(b, it) }
        }
    }

    /** Las lecturas que ya ha tocado en este ejercicio, de la más reciente a la primera. */
    fun read(item: Item, history: List<EvalRecord>): List<Piece> =
        history.filter { it.itemId == item.id }.sortedByDescending { it.timestamp }.map { it.pieceId }.distinct().mapNotNull(::piece)

    /** Lo que toca leer ahora: la de la unidad y, cuando ya se ha leído, otra que no haya tocado. */
    fun next(item: Item, history: List<EvalRecord>): Piece {
        val b = item.options.first()
        val seen = history.filter { baseOf(it.pieceId) == b.id }.mapTo(HashSet()) { it.pieceId }
        if (b.id !in seen) return b
        return generateSequence(1) { it + 1 }.first { "${b.id}$OTHER$it" !in seen }.let { piece("${b.id}$OTHER$it")!! }
    }

    /** La pieza corta con la que el Tutor enseña a leer; [n] = cuántas veces la ha hecho ya. */
    fun guideId(item: Item, n: Int) = item.options.first().id + GUIDE + n

    private fun other(b: Piece, n: Int): Piece = when (val s = b.source) {
        is PieceSource.Pop -> b.copy(id = "${b.id}$OTHER$n", title = "Melodía nueva n.º $n", composer = "PianoPRO (original)", source = PieceSource.Pop(fresh(b.id, s.spec, n)))
        else -> makers.getValue(b.id)(n).copy(id = "${b.id}$OTHER$n", title = "${b.title} · n.º ${n + 1}")
    }

    private fun guide(b: Piece, n: Int): Piece {
        val src = when (val s = b.source) {
            is PieceSource.Pop -> PieceSource.Pop(fresh(b.id, s.spec, GUIDE_SEED + n, GUIDE_BARS))
            is PieceSource.Escrita -> PieceSource.Escrita((makers.getValue(b.id)(GUIDE_SEED + n).source as PieceSource.Escrita).spec.last(GUIDE_BARS))
            else -> s
        }
        return b.copy(id = "${b.id}$GUIDE$n", title = "Aprender a leer algo nuevo", source = src)
    }

    private fun bars(text: String) = text.split('|').map { it.trim() }.filter { it.isNotEmpty() }

    /** Los últimos compases: acaban en la tónica, así que suenan a pieza completa. */
    private fun WrittenSpec.last(n: Int): WrittenSpec =
        copy(rh = bars(rh).takeLast(n).joinToString(" | "), lh = bars(lh).takeLast(n).joinToString(" | "))

    // ------------------------------------------------------------------ canciones de Piano moderno

    /**
     * Otra canción con lo mismo que sabe leer el alumno en esa unidad: los acordes de la original en otro orden (empieza y acaba igual) y una
     * melodía nueva con sus notas y sus ritmos, que cae en las del acorde en los pulsos fuertes.
     */
    private fun fresh(id: String, spec: PopSpec, n: Int, size: Int = 0): PopSpec {
        val song = PopSongs.song(spec.songId!!)
        val rnd = Random(id.hashCode() * 31L + n * 7919L)
        val chords = PopArranger.parseProgression(spec.chords.ifBlank { song.chords })
        val melody = bars(spec.melody ?: song.melody)
        val total = if (size > 0) minOf(size, chords.size) else chords.size
        val middle = chords.subList(1, chords.lastIndex)
        val picked = if (size == 0) middle.shuffled(rnd) else {
            // En una corta, que salgan acordes distintos: si no, no hay nada que preparar
            val mixed = middle.shuffled(rnd); (mixed.distinct().filter { it != chords.first() } + mixed).take(total - 2)
        }
        val progression = listOf(chords.first()) + spread(picked, chords.first()) + listOf(chords.last())
        val beats = spec.style.meter ?: song.beatsPerMeasure
        return spec.copy(chords = progression.joinToString(" | ") { it.joinToString(" ") }, melody = melody(progression, melody, beats, rnd))
    }

    /** Evita, si se puede, el mismo compás de acordes tres veces seguidas. */
    private fun spread(list: List<List<String>>, first: List<String>): List<List<String>> {
        val left = list.toMutableList(); val out = mutableListOf(first)
        while (left.isNotEmpty()) {
            val stuck = out.size >= 2 && out[out.lastIndex] == out[out.lastIndex - 1]
            val i = if (stuck) left.indexOfFirst { it != out.last() }.coerceAtLeast(0) else 0
            out += left.removeAt(i)
        }
        return out.drop(1)
    }

    private val TOKEN = Regex("^((?:[A-G][#b]?\\d\\+?)+|r)([whqes]\\.?)$")

    private fun melody(chords: List<List<String>>, original: List<String>, beats: Int, rnd: Random): String {
        fun parts(bar: String) = bar.split(' ').filter { it.isNotEmpty() }.map { t -> TOKEN.find(t)!!.let { it.groupValues[1].split('+').first { x -> x.isNotEmpty() } to it.groupValues[2] } }
        fun length(p: List<Pair<String, String>>) = p.sumOf { SimpleNotation.durationOf(it.second[0], it.second.endsWith(".")) }
        val parsed = original.map(::parts).filter { abs(length(it) - beats) < 1e-6 }
        val pool = parsed.flatten().map { it.first }.filter { it != "r" }.distinct().sortedBy { SimpleNotation.pitchOf(it) }
        // Los ritmos de la original, sin los compases que empiezan en silencio: para leer se necesita saber dónde se entra
        val rhythms = parsed.filter { it.first().first != "r" && it.size > 1 }.ifEmpty { parsed.filter { it.first().first != "r" } }
        var cur = pool.indexOf(parsed.first { it.first().first != "r" }.first().first).coerceAtLeast(0)
        val out = mutableListOf<String>()
        val used = mutableListOf<List<Pair<String, String>>>()
        for (b in chords.indices) {
            // La segunda frase repite los ritmos de la primera, como en una canción
            val rhythm = if (b == chords.lastIndex) parsed.last()
                else if (b % 8 in 4..5 && used.size > b - 4) used[b - 4] else rhythms.random(rnd)
            used += rhythm
            var t = 0.0
            out += rhythm.joinToString(" ") { (name, dur) ->
                val d = SimpleNotation.durationOf(dur[0], dur.endsWith("."))
                val c = chords[b][minOf(chords[b].lastIndex, (t * chords[b].size / beats).toInt())]
                val strong = abs(t % 2.0) < 1e-6
                t += d
                if (name == "r") "r$dur" else {
                    val last = b == chords.lastIndex
                    val tones = PopArranger.parseChord(c).let { ch -> (if (last) listOf(0) else ch.intervals.toList()).map { (ch.pc + it) % 12 } }
                    val fits = pool.indices.filter { SimpleNotation.pitchOf(pool[it]) % 12 in tones }
                    cur = if ((strong || last) && fits.isNotEmpty()) {
                        val near = fits.sortedBy { abs(it - cur) }
                        // De vez en cuando se queda en la misma nota, pero no siempre
                        if (near.size > 1 && near[0] == cur && rnd.nextDouble() < 0.6) near[1] else near[0]
                    } else (cur + if (rnd.nextBoolean()) 1 else -1).let { if (it !in pool.indices) 2 * cur - it else it }.coerceIn(0, pool.lastIndex)
                    pool[cur] + dur
                }
            }
        }
        return out.joinToString(" | ")
    }
}
