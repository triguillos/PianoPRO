package com.pianopro.core.curriculum

import com.pianopro.core.notation.Arrangement
import com.pianopro.core.technique.TechniqueSpec
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** De dónde sale la música de una pieza. */
@Serializable
sealed class PieceSource {
    /** Partitura del Mutopia Project (dominio público): MIDI y PDF. Rutas relativas a /ftp/. */
    @Serializable @SerialName("mutopia")
    data class Mutopia(val id: Int, val mid: String, val pdf: String) : PieceSource() {
        val midUrl get() = "https://www.mutopiaproject.org/ftp/$mid"
        val pdfUrl get() = "https://www.mutopiaproject.org/ftp/$pdf"
        val infoUrl get() = "https://www.mutopiaproject.org/cgibin/piece-info.cgi?id=$id"
    }
    /**
     * Partitura real incluida en la app (carpeta assets/repertorio), tomada del conjunto PDMX
     * (transcripciones de MuseScore de dominio público o CC0). [from]/[to] recortan un fragmento en negras.
     * [hand] = "R" o "L" para trabajar solo la parte de una mano (primer paso antes de juntar las manos).
     */
    @Serializable @SerialName("repertorio")
    data class Repertorio(val file: String, val imslp: String, val from: Double? = null, val to: Double? = null, val hand: String? = null,
                           /** Semitonos que se mueve cada mano: las primeras obras se escriben en la posición que ya se conoce. */
                           val transposeR: Int = 0, val transposeL: Int = 0,
                           /** Quita el pedal escrito: en las primeras obras, antes de que se enseñe, no se pide ni se evalúa. */
                           val noPedal: Boolean = false) : PieceSource() {
        /** Aplica recorte y mano a la partitura completa del fichero. */
        fun apply(full: com.pianopro.core.model.Score): com.pianopro.core.model.Score {
            val cropped = (if (from != null && to != null) full.crop(from, to) else full).let { if (transposeR == 0 && transposeL == 0) it else moved(it) }
                .let { if (noPedal) it.copy(pedal = emptyList()) else it }
            return when (hand) {
                "R" -> cropped.filterHands(com.pianopro.core.model.HandSelection.RIGHT)
                "L" -> cropped.filterHands(com.pianopro.core.model.HandSelection.LEFT)
                else -> cropped
            }
        }
        private fun moved(s: com.pianopro.core.model.Score): com.pianopro.core.model.Score {
            fun by(h: com.pianopro.core.model.Hand) = if (h == com.pianopro.core.model.Hand.LEFT) transposeL else transposeR
            // Mover octavas no cambia la armadura; otra distancia, sí: se deduce de las notas
            val sameKey = (if (hand == "L") transposeL else transposeR) % 12 == 0
            return s.copy(notes = s.notes.map { it.copy(pitch = it.pitch + by(it.hand)) }, keyFifths = if (sameKey) s.keyFifths else null, keys = if (sameKey) s.keys else emptyList())
        }
        val assetPath get() = "repertorio/$file"
        /** Búsqueda de la obra en IMSLP (PDF de ediciones originales). */
        val pdfUrl get() = "https://imslp.org/index.php?search=" + java.net.URLEncoder.encode(imslp, "UTF-8")
    }
    /** Estudio de ocho compases escrito para el alumno (ver TailoredExercises): los tres datos lo determinan, no hay que guardarlo. */
    @Serializable @SerialName("medida")
    data class AMedida(val skill: String, val difficulty: Int, val seed: Long) : PieceSource() {
        fun build() = com.pianopro.core.compose.TailoredExercises.make(com.pianopro.core.compose.WeaknessProfile(), difficulty, seed, 1,
            com.pianopro.core.compose.Skill.valueOf(skill)).first()
    }
    /** Canción del cancionero con un arreglo generado por la app. */
    @Serializable @SerialName("cancion")
    data class Cancion(val songId: String, val arrangement: Arrangement, val transpose: Int = 0) : PieceSource()
    /** Ejercicio técnico generado. */
    @Serializable @SerialName("tecnica")
    data class Tecnica(val spec: TechniqueSpec) : PieceSource()
    /** Pieza del curso «Piano moderno»: acompañamiento de un cifrado generado en un estilo (ver PopArranger). */
    @Serializable @SerialName("pop")
    data class Pop(val spec: com.pianopro.core.notation.PopSpec) : PieceSource()
    /** Pieza escrita en texto (lecturas de la Escuela, escritas a mano o generadas). */
    @Serializable @SerialName("escrita")
    data class Escrita(val spec: com.pianopro.core.notation.WrittenSpec) : PieceSource()
    /** Ejercicio de oído o de ritmo (no tiene partitura: lo corrige su propia pantalla). */
    @Serializable @SerialName("oido")
    data class Oido(val spec: com.pianopro.core.ear.EarSpec) : PieceSource()
    /** Pieza importada por el alumno (modo diversión). */
    @Serializable @SerialName("importada")
    data class Importada(val fileName: String, val pdfUri: String? = null) : PieceSource()
}

@Serializable
data class Piece(
    val id: String,
    val title: String,
    val composer: String,
    val source: PieceSource,
    /** Tempo objetivo máximo (negras/min) para este nivel. Si el MIDI indica uno menor, se usa el del MIDI. */
    val maxTempo: Double? = null,
    val note: String? = null,
    /** Aviso destacado: la obra ocupa el sitio de otra, la recomendada en los programas, de la que no hay partitura libre en la app. */
    val aviso: String? = null,
)

enum class ItemKind(val etiqueta: String) {
    TECNICA("Técnica"),
    CANCION("Canción"),
    METODO("Obra"),
    ESTUDIO("Estudio"),
    BARROCA("Obra barroca"),
    CLASICA("Sonatina / obra clásica"),
    ROMANTICA("Obra romántica"),
    MODERNA("Obra moderna"),
    ESPANOLA("Obra española"),
    REPASO("Repaso de fin de curso"),
    ACORDES("Ejercicio de acordes"),
    OIDO("Oído y ritmo"),
    LECTURA("Lectura"),
    PRIMERA_VISTA("Lectura a primera vista"),
    /** Aplicar lo de la unidad a una canción propia del modo diversión (no tiene opciones: vale cualquier «mysong~»). */
    TU_CANCION("Tu canción"),
    /** Simulacro de una prueba de acceso: las obras hay que tocarlas ahí, aunque ya estén superadas. */
    EXAMEN("Examen"),
    /** Unos días de repaso al acabar un nivel; no tiene opciones: cada día se elige lo que toca (ver Reviews) y [Item.required] son los días. */
    REPASO_UNIDAD("Repaso"),
}

/**
 * Un elemento de un trimestre. El alumno elige entre [options] y debe superar [required] de ellas.
 * Para [ItemKind.REPASO] las opciones se calculan con las obras ya superadas en el curso.
 */
data class Item(
    val id: String,
    val kind: ItemKind,
    val title: String,
    val options: List<Piece>,
    val required: Int = 1,
    val optional: Boolean = false,
    val note: String? = null,
)

data class Step(val courseId: String, val number: Int, val title: String, val description: String, val items: List<Item>) {
    val id get() = "$courseId-p$number"
}

data class Course(
    val id: String,
    val stage: String,
    val number: Int,
    val available: Boolean,
    val steps: List<Step>,
) {
    val shortName get() = "$number.º ${if (stage == ETAPA_BASICAS) "EB" else "EP"}"
    val longName get() = "$number.º de $stage"

    companion object {
        const val ETAPA_BASICAS = "Enseñanzas Básicas (Grado Elemental)"
        const val ETAPA_PROFESIONALES = "Enseñanzas Profesionales"
    }
}
