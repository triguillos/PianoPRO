package com.pianopro.core.progress

import com.pianopro.core.curriculum.Item
import com.pianopro.core.curriculum.ItemKind
import com.pianopro.core.curriculum.Piece
import com.pianopro.core.curriculum.PieceSource
import com.pianopro.core.curriculum.Step
import com.pianopro.core.curriculum.UnitCourse
import com.pianopro.core.curriculum.UnitCourses
import com.pianopro.core.notation.PopArranger
import com.pianopro.core.notation.PopSongs
import com.pianopro.core.notation.PopSpec
import com.pianopro.core.notation.PopTexture
import com.pianopro.core.notation.SongExtractor

/** Un acorde de tres notas, sin su nombre: así Do sostenido y Re bemol son el mismo. */
data class Triad(val pc: Int, val quality: String) {
    fun up(semitones: Int) = Triad((pc + semitones).mod(12), quality)
    val name get() = NAMES[pc] + quality
    private companion object { val NAMES = arrayOf("C", "Db", "D", "Eb", "E", "F", "F#", "G", "Ab", "A", "Bb", "B") }
}

/** Cómo le va una canción a un alumno en «Tu canción». [chords] = los que tocaría, ya en su tono. */
sealed interface SongFit {
    val chords: List<Triad>
    /** Ya la puede tocar, subiéndola o bajándola [transpose] semitonos (0 = en su tono). */
    data class Now(val transpose: Int, override val chords: List<Triad>) : SongFit
    /** Tendrá todos los acordes al acabar esa unidad. */
    data class Later(val step: Step, val transpose: Int, override val chords: List<Triad>) : SongFit
    /** Lleva algún acorde que el curso no llega a enseñar, en ningún tono. */
    data class Never(override val chords: List<Triad>) : SongFit
}

/**
 * Los acordes que el alumno ya conoce en Piano moderno, para que «Tu canción» solo le proponga lo que puede tocar. No se cambia un acorde por
 * otro (sonaría mal): se busca un tono en el que todos los de la canción sean conocidos.
 */
object KnownChords {
    internal fun spec(p: Piece) = (p.source as? PieceSource.Pop)?.spec

    /** Los acordes de un cifrado, sin séptimas ni suspensiones. */
    fun of(chords: String): Set<Triad> = PopArranger.parseProgression(SongExtractor.simplify(chords)).flatten()
        .map { PopArranger.parseChord(it).let { c -> Triad(c.pc, c.quality) } }.toCollection(LinkedHashSet())

    /** Los que toca el alumno en esa pieza: en las que solo lleva la melodía, ninguno. */
    internal fun played(s: PopSpec): Set<Triad> = if (s.texture == PopTexture.SOLO_MELODIA || s.lead) emptySet()
        else of(s.chords.ifBlank { s.songId?.let { PopSongs.song(it).chords } ?: return emptySet() }).map { it.up(s.transpose) }.toSet()

    internal fun core(i: Item) = !i.optional && i.kind != ItemKind.TU_CANCION

    /** Lo que se aprende en una unidad: lo obligatorio, que es lo que seguro que ha tocado. */
    internal fun taught(items: List<Item>) = items.filter(::core).flatMap { it.options }.mapNotNull(::spec).flatMap(::played).toSet()

    /** El tono más cercano al suyo en el que todos los acordes son conocidos; null si no hay ninguno. */
    internal fun key(song: Set<Triad>, known: Set<Triad>): Int? = (listOf(0) + (1..6).flatMap { listOf(-it, it) }).firstOrNull { t -> song.all { it.up(t) in known } }

    /**
     * Armadura de la canción cambiada de tono: la del tono mayor que tiene todos sus acordes (el más cercano al que calculó la app); si no hay
     * ninguno, la que sale de sumar los semitonos.
     */
    fun fifths(original: Int, transpose: Int, chords: Collection<Triad>): Int {
        if (transpose == 0) return original
        val moved = (original + 7 * transpose).mod(12).let { if (it > 6) it - 12 else it }
        fun scale(f: Int) = (7 * f).mod(12).let { t -> setOf(Triad(t, ""), Triad((t + 2) % 12, "m"), Triad((t + 4) % 12, "m"), Triad((t + 5) % 12, ""), Triad((t + 7) % 12, ""), Triad((t + 9) % 12, "m"), Triad((t + 11) % 12, "dim")) }
        return (-5..6).filter { f -> scale(f).containsAll(chords) }.minByOrNull { Math.abs(it - moved) } ?: moved
    }
}

/** Lo que conoce [user] al hacer el ejercicio [item]: hasta su unidad, las que ya ha pasado y las piezas sueltas que ha superado. */
class ChordGuide(user: UserProfile, private val item: Item) {
    private val course: UnitCourse? = UnitCourses.courseOfItem(item.id)
    private val upTo: Int = course?.let { c ->
        val locks = Locks(user)
        maxOf(c.units.indexOfFirst { u -> u.step.items.any { it.id == item.id } }, c.units.indexOfLast { locks.lessonLock(it.step) == null && locks.passable(it.step) })
    } ?: -1
    private val pieces: List<PopSpec> = course?.let { c ->
        val passed = user.passedPieceIds()
        c.units.flatMapIndexed { k, u -> u.step.items.filter { it.kind != ItemKind.TU_CANCION }.flatMap { i ->
            i.options.filter { p -> k <= upTo && KnownChords.core(i) || p.id in passed }.mapNotNull(KnownChords::spec) } }
    }.orEmpty()

    val known: Set<Triad> = pieces.flatMap(KnownChords::played).toSet()

    /** true si ya se le han enseñado las inversiones; antes, los acordes van siempre en su posición básica. */
    val inversions: Boolean = course == null || pieces.any { it.inversions && it.texture == PopTexture.ACORDES }

    /** Lo que se sabrá al acabar cada una de las unidades que faltan. */
    private val later: List<Pair<Step, Set<Triad>>> = buildList {
        val all = known.toMutableSet()
        for (u in course?.units.orEmpty().drop(upTo + 1)) { all += KnownChords.taught(u.step.items); add(u.step to all.toSet()) }
    }

    /** Cómo le va una canción con ese cifrado. Donde el alumno solo toca la melodía, los acordes dan igual. */
    fun fit(chords: String): SongFit {
        val song = KnownChords.of(chords)
        if (course == null || item.options.firstOrNull()?.let(KnownChords::spec)?.texture == PopTexture.SOLO_MELODIA) return SongFit.Now(0, song.toList())
        KnownChords.key(song, known)?.let { t -> return SongFit.Now(t, song.map { it.up(t) }) }
        for ((step, all) in later) KnownChords.key(song, all)?.let { t -> return SongFit.Later(step, t, song.map { it.up(t) }) }
        return SongFit.Never(song.toList())
    }
}
