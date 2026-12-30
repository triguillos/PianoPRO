package com.pianopro.core.progress

import com.pianopro.core.curriculum.CurriculumData
import com.pianopro.core.curriculum.Item
import com.pianopro.core.curriculum.Piece
import com.pianopro.core.curriculum.PieceSource
import com.pianopro.core.curriculum.UnitCourses
import com.pianopro.core.notation.PopSongs
import com.pianopro.core.notation.PopStyle
import com.pianopro.core.notation.PopTexture

/**
 * Canciones de la app para el ejercicio «Tu canción», para quien no tiene ninguna importada: las que ya han salido en el curso, tocadas en el
 * estilo que pide la unidad. Su id es «cancionapp~<pieza original>~<textura>~<estilo>».
 */
object AppSongs {
    const val PREFIX = "cancionapp~"
    private const val HOW_MANY = 5

    /** Las propuestas para el ejercicio [item]: las últimas canciones estudiadas que tienen el compás del estilo, la más reciente primero. Con [guide], solo las que llevan acordes que el alumno ya conoce. */
    fun suggestions(item: Item, guide: ChordGuide? = null): List<Piece> {
        val want = (item.options.firstOrNull()?.source as? PieceSource.Pop)?.spec ?: return emptyList()
        val course = UnitCourses.courseOfItem(item.id) ?: return emptyList()
        val at = course.units.indexOfFirst { u -> u.step.items.any { it.id == item.id } }
        val seen = course.units.take(at + 1).flatMap { it.step.items }.filter { it.id != item.id }.flatMap { it.options }
            .filter { p -> (p.source as? PieceSource.Pop)?.spec.let { s -> s?.songId != null && !s.lead && fits(s.songId, want.style) } }
            .let { l -> if (guide == null) l else l.filter { p -> val s = (p.source as PieceSource.Pop).spec
                (guide.fit(s.chords.ifBlank { PopSongs.song(s.songId!!).chords }) as? SongFit.Now)?.transpose == 0 } }
        fun spec(p: Piece) = (p.source as PieceSource.Pop).spec
        // Mejor una que no se haya tocado ya igual en el curso
        val other = seen.filter { p -> seen.none { spec(it).songId == spec(p).songId && spec(it).style == want.style && spec(it).texture == want.texture } }
        return other.ifEmpty { seen }.asReversed().distinctBy { spec(it).songId }.take(HOW_MANY).mapNotNull { piece(id(it.id, want.texture, want.style)) }
    }

    private fun fits(songId: String, style: PopStyle): Boolean = (PopSongs.song(songId).beatsPerMeasure == 3) == (style == PopStyle.VALS)

    private fun id(pieceId: String, texture: PopTexture, style: PopStyle) = "$PREFIX$pieceId~${texture.name}~${style.name}"

    /** La pieza de un id de los de arriba (null si no lo es). */
    fun piece(id: String): Piece? {
        val p = id.split('~')
        if (p.size != 4 || !id.startsWith(PREFIX)) return null
        val from = CurriculumData.allPieces[p[1]] ?: return null
        val spec = (from.source as? PieceSource.Pop)?.spec ?: return null
        val song = PopSongs.song(spec.songId ?: return null)
        val texture = PopTexture.entries.firstOrNull { it.name == p[2] } ?: return null
        val style = PopStyle.entries.firstOrNull { it.name == p[3] } ?: return null
        val what = when (texture) {
            PopTexture.ACORDES -> "Tú tocas los acordes y la banda la melodía."
            PopTexture.SOLO_MELODIA -> "Tú tocas la melodía y la banda los acordes."
            PopTexture.MELODIA -> "Tú tocas melodía y acompañamiento."
        }
        return Piece(id, "${song.title} · ${style.label}", song.origin, PieceSource.Pop(spec.copy(style = style, texture = texture)), from.maxTempo, what)
    }
}
