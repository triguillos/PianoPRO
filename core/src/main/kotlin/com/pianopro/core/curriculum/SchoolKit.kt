package com.pianopro.core.curriculum

import com.pianopro.core.ear.EarKind
import com.pianopro.core.ear.EarSpec
import com.pianopro.core.notation.ReadingGenerator
import com.pianopro.core.notation.ReadingHands
import com.pianopro.core.technique.StudyMode
import com.pianopro.core.technique.TechniqueHands
import com.pianopro.core.technique.TechniqueSpec
import com.pianopro.core.technique.TechniqueType

/**
 * Herramientas comunes de los cursos de la Escuela PianoPRO a partir de 1.º de Enseñanzas Básicas.
 * Todos los ids llevan el prefijo del curso ([p]), para que cada curso tenga sus propias piezas (y sus propios tempos).
 */
internal class SchoolKit(private val p: String, private val courseName: String) {
    private val school = "Escuela PianoPRO"

    // ------------------------------------------------------------------ notas de una tonalidad
    private val LETTERS = listOf('C', 'D', 'E', 'F', 'G', 'A', 'B')
    private val SHARPS = "FCGDAEB"
    private val FLATS = "BEADGCF"
    private val FIFTHS = mapOf("C" to 0, "G" to 1, "D" to 2, "A" to 3, "E" to 4, "B" to 5, "F#" to 6, "F" to -1, "Bb" to -2, "Eb" to -3, "Ab" to -4, "Db" to -5,
        "Am" to 0, "Em" to 1, "Bm" to 2, "F#m" to 3, "C#m" to 4, "Dm" to -1, "Gm" to -2, "Cm" to -3, "Fm" to -4)

    fun fifths(key: String) = FIFTHS[key] ?: 0

    /**
     * [count] notas de la escala de [key] ("C", "G", "Am"…) desde la tónica de la octava [octave], con sus alteraciones
     * (en menor, la armónica: la sensible subida).
     */
    fun scale(key: String, octave: Int, count: Int): List<String> {
        val minor = key.endsWith("m")
        val tonic = key.removeSuffix("m")
        val f = fifths(key)
        val acc = HashMap<Char, String>()
        if (f > 0) SHARPS.take(f).forEach { acc[it] = "#" }
        if (f < 0) FLATS.take(-f).forEach { acc[it] = "b" }
        val start = LETTERS.indexOf(tonic[0])
        return (0 until count).map { i ->
            val letter = LETTERS[(start + i) % 7]
            var a = acc[letter] ?: ""
            if (minor && i % 7 == 6) a = when (a) { "b" -> ""; "" -> "#"; else -> "##" }   // sensible
            val oct = octave + (start + i) / 7
            "$letter$a$oct"
        }
    }

    // ------------------------------------------------------------------ lecturas y primera vista
    data class Reading(
        val pos: String, val hands: List<ReadingHands>, val rh: List<String>, val lh: List<String>, val rhythms: List<String>,
        val tempo: Double = 72.0, val beats: Int = 4, val key: String = "C", val bars: Int = 8, val leap: Int = 2, val focus: List<String> = emptyList(),
    )

    /** Lectura en la tonalidad [key]: [span] notas de la escala en cada mano (derecha desde la octava 4, izquierda desde la 3 o la 2). */
    fun rd(key: String, hands: List<ReadingHands>, rhythms: List<String>, tempo: Double, beats: Int = 4, span: Int = 8, leap: Int = 3,
           focus: List<String> = emptyList(), bars: Int = 8): Reading {
        val t = key.removeSuffix("m")[0]
        return Reading(com.pianopro.core.technique.keyName(key), hands, scale(key, 4, span), scale(key, if (t in "GAB") 2 else 3, span),
            rhythms, tempo, beats, key, bars, leap, focus)
    }

    fun lectura(unit: Int, k: Int, r: Reading, hands: ReadingHands, vista: Boolean = false, otra: Int = 0): Piece {
        val seed = 7000 + unit * 100 + k + (if (vista) 50 else 0) + p.hashCode() % 1000 + otra * 10_000
        val minor = r.key.endsWith("m")
        val base = ReadingGenerator.generate(seed, hands, r.rh, r.lh, r.rhythms, r.beats, r.bars, r.tempo, fifths(r.key), minor, r.leap, r.focus)
        // Matices, ligaduras y staccato escritos, como en cualquier partitura (a primera vista bastan las notas y el ritmo).
        // Cada lectura de la unidad empieza por un punto distinto de la lista
        fun <T> List<T>.desde(i: Int): List<T> = drop(i % size) + take(i % size)
        val spec = if (vista) base else base.copy(
            dinamica = (if (unit == matices) listOf("<", ">") else if (unit < matices) listOf("mf", "p") else listOf("p", "<", "f", ">", "mf")).desde(k - 1),
            articulacion = listOf("l", "s", "l").desde(k - 1),
            // Solo la unidad que trata de los matices los exige
            evaluarMatices = unit == matices,
        )
        val id = if (vista) "$p-vista-$unit-$k" else "$p-lec-$unit-$k"
        val title = (if (vista) "Primera vista" else "Lectura") + " ${unit / 10}.${unit % 10}.$k · ${r.pos} · ${hands.label}" + if (r.beats == 3) " · 3/4" else ""
        return Piece(id, title, school, PieceSource.Escrita(spec), r.tempo,
            if (vista) "Para practicar cómo se lee algo nuevo: mírala lo que necesites (clave, armadura, compás, dónde cambia la mano) y tócala despacio, sin pararte." else null)
    }

    fun UnitBuilder.lecturas(unit: Int, r: Reading): List<(String) -> Item> {
        val main = (1..3).map { k -> lectura(unit, k, r, r.hands[(k - 1) % r.hands.size]) }
        val extra = (4..7).map { k -> lectura(unit, k, r, r.hands[(k - 1) % r.hands.size]) }
        return main.map { piece(ItemKind.LECTURA, it) } + optional(ItemKind.LECTURA, "Más lecturas, si quieres leer más", extra,
            "Opcionales. Leer mucho y fácil es lo que más hace avanzar la lectura.")
    }

    fun UnitBuilder.vista(unit: Int, r: Reading, hands: ReadingHands = r.hands.first()) =
        sight(SightReading.written { n -> lectura(unit, 1, r.copy(bars = maxOf(8, r.bars)), hands, vista = true, otra = n) })

    // ------------------------------------------------------------------ técnica, obras y oído
    fun tec(unit: Int, k: Int, type: TechniqueType, key: String, hands: TechniqueHands, tempo: Double, octaves: Int = 1, value: Double = 1.0,
            pattern: Int = 0, mode: StudyMode = StudyMode.PARALELO, staccato: Boolean = false, note: String? = null): Piece {
        val spec = TechniqueSpec(type, key, hands, octaves, value, tempo, staccato, pattern, mode)
        return Piece("$p-tec-$unit-$k", spec.title, "Técnica", PieceSource.Tecnica(spec), tempo, note)
    }

    /** Obra de Mutopia (partitura en PDF y MIDI). */
    /** Cada pieza (mismo id) se crea una sola vez: la primera vez que aparece fija su título y su nota, y los exámenes la reutilizan tal cual. */
    private val made = HashMap<String, Piece>()
    private val staged = HashSet<String>()
    private fun keep(piece: Piece): Piece = made.getOrPut(piece.id) { piece }

    fun mut(id: Int, title: String, composer: String, tempo: Double, note: String? = null) =
        keep(MutopiaCatalog.piece(id, title, composer, tempo, note, "$p-mut-$id-${tempo.toInt()}"))

    /** Obra del conjunto PDMX: se busca en IMSLP por compositor y título. */
    fun pd(file: String, title: String, composer: String, tempo: Double, note: String? = null) = rep(file, title, composer, "$composer $title", tempo, note)

    /** Una de las sinfonías (invenciones a tres voces) de Bach. */
    fun sinf(id: Int, n: Int, key: String, tempo: Double, note: String? = null) =
        mut(id, "Sinfonía (invención a tres voces) n.º $n en $key, BWV ${786 + n}", "J. S. Bach", tempo, note)

    /** Obra incluida en la app (assets/repertorio). */
    fun rep(file: String, title: String, composer: String, imslp: String, tempo: Double, note: String? = null) =
        keep(CurriculumData.rep(file, title, composer, imslp, tempo, note).let { it.copy(id = "$p-${it.id}-${tempo.toInt()}") })

    /** Una pieza que ya existe en otro sitio de la app, con el tempo de este curso. */
    fun obra(piece: Piece, tempo: Double, note: String? = null) = keep(piece.copy(id = "$p-${piece.id}-${tempo.toInt()}", maxTempo = tempo, note = note ?: piece.note))

    /**
     * La pieza sustituye a la recomendada en los programas de los conservatorios, de la que la app no tiene partitura libre: se dice en su ficha.
     * [del] nombra la obra recomendada con su preposición («del Estudio Op. 299 n.º 21 de Czerny»).
     */
    fun Piece.enLugar(del: String, esLa: String = "que es el recomendado"): Piece =
        avisada("Esta obra se emplea en sustitución $del, $esLa, pero no hay partitura libre en la app. Si quieres tocar la obra recomendada, puedes comprar la partitura.")

    /** Como [enLugar], cuando lo recomendado tiene derechos de autor (varias piezas). */
    fun Piece.enLugarDeProtegidas(de: String): Piece =
        avisada("Esta obra se emplea en sustitución $de, que son las recomendadas pero no son libres: tienen derechos de autor. Si quieres tocarlas, puedes comprar la partitura.")

    // Se guarda con su aviso, para que los exámenes la reutilicen igual
    private fun Piece.avisada(texto: String) = copy(aviso = texto).also { made[it.id] = it }

    fun ear(unit: Int, title: String, spec: EarSpec, note: String? = null) = Piece("$p-oido-$unit", title, "Oído y ritmo", PieceSource.Oido(spec), null, note)

    fun UnitBuilder.oido(unit: Int, title: String, spec: EarSpec, note: String) = ear(ear(unit, title, spec, note))

    fun L(goals: List<String>, practice: String, after: String?, vararg sections: Pair<String, String>) =
        Lesson(goals, sections.map { LessonSection(it.first, it.second) }, practice, after)

    /**
     * Una unidad con el orden de una clase: técnica (calentamiento que vuelve en la rutina), tres lecturas (y opcionales), oído,
     * un estudio y las obras por escalones de tempo (60, 80 y 100 %), una lectura a primera vista (opcional) y más obras.
     */
    /** Unidad del curso dedicada a los matices (sus lecturas los comprueban); desde ella se usan los reguladores. */
    var matices = 0

    /** Cuántas de las obras «opcionales» de cada unidad pasan a ser obligatorias (para cursos con más tiempo de estudio diario). */
    var extrasRequired = 0

    fun UnitBuilder.unidad(n: Int, title: String, summary: String, lesson: Lesson, minutes: Int, tecnica: List<Piece>, r: Reading, oido: Piece,
                           estudio: Piece, obras: List<Pair<ItemKind, Piece>>, extras: List<Piece> = emptyList(), vistaHands: ReadingHands? = null) {
        val items = mutableListOf<(String) -> Item>()
        tecnica.forEach { items += warmup(it) }
        items += lecturas(n, r)
        items += ear(oido)
        items += stagedAs(ItemKind.ESTUDIO, estudio)
        obras.forEach { items += stagedAs(it.first, it.second) }
        staged += estudio.id; staged += obras.map { it.second.id }
        val more = extras.take(extrasRequired)
        more.forEach { items += stagedAs(ItemKind.METODO, it) }
        staged += more.map { it.id }
        items += vista(n, r.copy(tempo = r.tempo - 6), vistaHands ?: r.hands.last())
        val rest = extras.drop(extrasRequired)
        if (rest.isNotEmpty()) items += optional(ItemKind.METODO, "Más obras, si quieres", rest)
        unit(n, title, summary, lesson, minutes, *items.toTypedArray())
    }

    /** Simulacro de una prueba de acceso: técnica, un estudio, dos obras de estilos distintos y oído. */
    fun UnitBuilder.examen(n: Int, title: String, summary: String, lesson: Lesson, minutes: Int, tecnica: List<Piece>, estudios: List<Piece>,
                           obras: List<Piece>, r: Reading, oido: Piece) {
        val items = mutableListOf<(String) -> Item>()
        // Una obra ya trabajada por escalones aparece en el examen tal como quedó en su unidad (la versión «a tempo»)
        fun asInUnit(p: Piece) = if (p.id in staged) stagedPieces(p).last() else p
        tecnica.forEach { items += piece(ItemKind.TECNICA, it) }
        items += exam("Estudio", estudios.map(::asInUnit), 1, "Uno, a tempo y sin pararte.")
        items += exam("Obras", obras.map(::asInUnit), 2, "Dos de estilos distintos (por ejemplo, una barroca y una romántica), como en una audición.")
        items += antes(vista(n, r))
        items += ear(oido)
        unit(n, title, summary, lesson, minutes, *items.toTypedArray())
    }

    companion object {
        fun interval(vararg o: String, rounds: Int = 12, pass: Int = 9) = EarSpec(EarKind.INTERVALO, o.toList(), rounds, pass = pass)
        fun quality(vararg o: String, rounds: Int = 12, pass: Int = 9) = EarSpec(EarKind.CALIDAD, o.toList(), rounds, pass = pass)
        fun degrees(vararg o: String, rounds: Int = 12, pass: Int = 9) = EarSpec(EarKind.GRADOS, o.toList(), rounds, pass = pass)
        fun rhythm(vararg f: String, bars: Int = 2, tempo: Double = 76.0) = EarSpec(EarKind.RITMO, f.toList(), 8, bars, tempo, 6)
        fun melody(notes: List<String>, length: Int, tempo: Double = 80.0) = EarSpec(EarKind.MELODIA, notes, 8, length, tempo, 6)
    }
}

/** Ritmos de lectura de los cursos de Enseñanzas Básicas (compases de 4/4, 3/4 y 2/4). */
internal object Rh {
    private val R = ReadingGenerator
    val C4 = R.R_BLANCAS + R.R_NEGRAS + R.R_SILENCIOS + R.R_CORCHEAS
    val P4 = C4 + R.R_PUNTILLO
    val S4 = listOf("s s s s q q q", "q s s s s q q", "q q s s s s q", "e e s s s s q q", "s s s s s s s s h")
    val SINC4 = listOf("e q e q q", "q e q e q", "e q e h")
    val PS4 = listOf("e. s q q q", "q e. s q q", "e. s e. s h")
    val C3 = R.T_BASE + R.T_CORCHEAS
    val P3 = C3 + R.T_PUNTILLO
    val S3 = listOf("s s s s q q", "q s s s s q", "e. s q q")
    val C2 = listOf("q q", "h", "e e q", "q e e", "e e e e", "q rq")
    val P2 = C2 + listOf("q. e")
    val S2 = listOf("s s s s q", "q s s s s", "s s s s e e", "e s s q", "s s e q")
    val SINC2 = listOf("e q e")
}
