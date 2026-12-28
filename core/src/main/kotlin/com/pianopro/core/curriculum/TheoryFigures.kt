package com.pianopro.core.curriculum

/**
 * Dibujo que acompaña a una explicación de teoría (PNG en assets/teoria/<id>.png, generado con el script de
 * teoria-figuras/generador). [caption] describe el dibujo para la accesibilidad.
 */
data class TheoryFigure(val id: String, val caption: String) {
    val asset get() = "teoria/$id.png"
}

/**
 * Qué dibujos van con cada apartado de la teoría de las unidades.
 * Se eligen por el título del apartado y, si el título no tiene, por palabras clave muy concretas del texto
 * (plica, puntillo, sostenido…). En una misma clase un dibujo sale una sola vez.
 */
object TheoryFigures {
    val all: Map<String, TheoryFigure> = listOf(
        "partes-nota" to "Partes de una nota: cabeza, plica, corchete y barra",
        "figuras" to "Las figuras: redonda, blanca, negra, corchea y semicorchea, con lo que dura cada una",
        "silencios" to "Los silencios de redonda, blanca, negra, corchea y semicorchea",
        "pentagrama" to "El pentagrama: líneas y espacios contados de abajo arriba, y líneas adicionales",
        "clave-sol" to "La clave de sol y los nombres de las notas en el pentagrama",
        "clave-fa" to "La clave de fa y los nombres de las notas en el pentagrama",
        "sistema" to "El sistema de piano: clave de sol arriba, clave de fa abajo y el Do central entre las dos",
        "compas" to "El compás: cifra de compás, líneas divisorias y doble barra final",
        "compases" to "Compases de 2/4, 3/4 y 4/4 con el pulso fuerte marcado",
        "compas-compuesto" to "El compás de 6/8: dos grupos de tres corcheas",
        "pulso" to "Cómo se cuentan los pulsos de negras, blancas y redondas",
        "corcheas" to "Las corcheas: dos por pulso, contadas «1 y 2 y»",
        "semicorcheas" to "Las semicorcheas: cuatro por pulso, con dos barras",
        "puntillo" to "El puntillo: blanca con puntillo y negra con puntillo",
        "sincopa" to "La síncopa: una nota larga que empieza a contratiempo",
        "anacrusa" to "La anacrusa: un compás incompleto antes del primer pulso fuerte",
        "teclado-do" to "El teclado: los Do junto a cada grupo de dos teclas negras y el Do central",
        "dedos" to "La numeración de los dedos de las dos manos",
        "acorde-do" to "El acorde de Do mayor en el teclado y en el pentagrama",
        "acordes-basicos" to "Los acordes de Do, Sol, Fa y La menor en el teclado",
        "mayor-menor" to "Diferencia entre el acorde mayor y el menor",
        "semitono-tono" to "Semitono y tono en el teclado",
        "alteraciones" to "Sostenido, bemol y becuadro",
        "escala-mayor" to "La escala de Do mayor con sus tonos y semitonos",
        "armadura" to "Armaduras de Do, Sol, Re, Fa y Si bemol mayor",
        "cifrado" to "El cifrado americano: letras y nombres de las notas",
        "dinamicas" to "Los matices: de pianissimo a fortissimo, crescendo y diminuendo",
        "ligaduras" to "Ligadura de expresión, ligadura de prolongación y staccato",
        "articulacion" to "Acento, staccato, tenuto y calderón",
        "ornamentos" to "Trino, mordente y grupeto",
        "pedal" to "Cómo se escribe el pedal de resonancia",
        "octavas" to "La octava y el signo 8va",
        "inversiones" to "El acorde de Do en estado fundamental, primera y segunda inversión",
        "septima" to "El acorde de séptima de dominante, Sol 7",
        "grados" to "Los acordes de cada grado de la escala de Do mayor",
        "intervalos" to "Los intervalos: segunda, tercera, cuarta, quinta, sexta y octava",
        "arpegio" to "El arpegio de Do mayor",
        "alberti" to "El bajo Alberti",
        "cromatica" to "La escala cromática en el teclado",
    ).associate { (id, c) -> id to TheoryFigure(id, c) }

    /** Título del apartado (en minúsculas) → dibujos, en orden. */
    private val byTitle: Map<String, List<String>> = mapOf(
        "el mapa del teclado" to listOf("teclado-do"),
        "el teclado y el do central" to listOf("teclado-do"),
        "el do central, en medio" to listOf("sistema"),
        "los dedos se numeran" to listOf("dedos"),
        "los dedos" to listOf("dedos"),
        "el acorde: tres notas a saltos" to listOf("acorde-do"),
        "la tríada" to listOf("acorde-do"),
        "el acorde de sol" to listOf("acordes-basicos"),
        "el acorde de fa" to listOf("acordes-basicos"),
        "el acorde de la menor" to listOf("acordes-basicos"),
        "los tres acordes de la tonalidad" to listOf("acordes-basicos"),
        "mayor y menor" to listOf("mayor-menor"),
        "el pulso" to listOf("pulso"),
        "contar" to listOf("pulso"),
        "el pulso y las figuras" to listOf("figuras", "partes-nota", "pulso"),
        "figuras y silencios" to listOf("partes-nota", "figuras", "silencios"),
        "figuras" to listOf("partes-nota", "figuras"),
        "los silencios" to listOf("silencios"),
        "silencios" to listOf("silencios"),
        "silencio de redonda" to listOf("silencios"),
        "el compás" to listOf("compas"),
        "el 3/4" to listOf("compases"),
        "3/4" to listOf("compases"),
        "re mayor y el 3/4" to listOf("compases"),
        "compases binarios" to listOf("compases"),
        "compases compuestos" to listOf("compas-compuesto"),
        "la corchea" to listOf("corcheas"),
        "contar subdividiendo" to listOf("corcheas"),
        "corcheas en el acompañamiento" to listOf("corcheas"),
        "la semicorchea" to listOf("semicorcheas"),
        "el puntillo" to listOf("puntillo"),
        "negra con puntillo" to listOf("puntillo"),
        "síncopa" to listOf("sincopa"),
        "la síncopa" to listOf("sincopa"),
        "la anacrusa" to listOf("anacrusa"),
        "el pentagrama" to listOf("pentagrama"),
        "la clave de sol" to listOf("clave-sol"),
        "la clave de fa" to listOf("clave-fa"),
        "el sistema" to listOf("sistema"),
        "leer en vertical" to listOf("sistema"),
        "leer por grados" to listOf("intervalos"),
        "leer por intervalos" to listOf("intervalos"),
        "qué es un intervalo" to listOf("intervalos"),
        "intervalos melódicos y armónicos" to listOf("intervalos"),
        "alteraciones" to listOf("alteraciones"),
        "sostenidos y bemoles" to listOf("alteraciones"),
        "semitono y tono" to listOf("semitono-tono"),
        "la escala" to listOf("escala-mayor"),
        "la escala de do" to listOf("escala-mayor"),
        "la receta de la escala mayor" to listOf("escala-mayor"),
        "la armadura" to listOf("armadura"),
        "cifrado americano" to listOf("cifrado"),
        "el lead sheet" to listOf("cifrado"),
        "matices" to listOf("dinamicas"),
        "las dinámicas" to listOf("dinamicas"),
        "legato" to listOf("ligaduras"),
        "ligaduras cortas" to listOf("ligaduras"),
        "staccato" to listOf("ligaduras", "articulacion"),
        "acento" to listOf("articulacion"),
        "el acento" to listOf("articulacion"),
        "ornamentos" to listOf("ornamentos"),
        "los trinos" to listOf("ornamentos"),
        "el trino" to listOf("ornamentos"),
        "el pedal de resonancia" to listOf("pedal"),
        "el pedal derecho" to listOf("pedal"),
        "pedal sincopado" to listOf("pedal"),
        "el pedal sincopado" to listOf("pedal"),
        "octavas" to listOf("octavas"),
        "las octavas" to listOf("octavas"),
        "qué es una inversión" to listOf("inversiones"),
        "inversiones de los acordes" to listOf("inversiones"),
        "posiciones cercanas" to listOf("inversiones"),
        "acordes de séptima" to listOf("septima"),
        "el acorde de séptima" to listOf("septima"),
        "la séptima de dominante" to listOf("septima"),
        "tres sabores de séptima" to listOf("septima"),
        "i, iv y v" to listOf("grados"),
        "los grados" to listOf("grados"),
        "los números" to listOf("grados"),
        "los menores de do mayor" to listOf("grados"),
        "el arpegio" to listOf("arpegio"),
        "el bajo alberti" to listOf("alberti"),
        "la escala cromática" to listOf("cromatica"),
        "escala cromática con las dos manos" to listOf("cromatica"),
    )

    /** Palabras del texto que piden un dibujo cuando el título no lo trae (como mucho uno por apartado). */
    private val byWord: List<Pair<Regex, String>> = listOf(
        Regex("\\bplicas?\\b") to "partes-nota",
        Regex("silencios? de (redonda|blanca|negra|corchea)") to "silencios",
        Regex("\\bpuntillo\\b") to "puntillo",
        Regex("\\b(sostenidos?|bemoles|bemol)\\b") to "alteraciones",
        Regex("\\bligaduras?\\b") to "ligaduras",
        Regex("\\bstaccato\\b") to "articulacion",
        Regex("\\bcalderón\\b") to "articulacion",
        Regex("\\banacrusa\\b") to "anacrusa",
        Regex("\\bsíncopas?\\b") to "sincopa",
        Regex("\\bclave de sol\\b") to "clave-sol",
        Regex("\\bclave de fa\\b") to "clave-fa",
        Regex("\\b(trinos?|mordentes?)\\b") to "ornamentos",
    )

    /** Dibujos de un apartado, sin tener en cuenta los demás apartados de la clase. */
    fun forSection(title: String, text: String): List<TheoryFigure> {
        val t = title.trim().lowercase()
        val ids = byTitle[t] ?: byWord.firstOrNull { it.first.containsMatchIn(text.lowercase()) }?.let { listOf(it.second) }.orEmpty()
        return ids.mapNotNull { all[it] }
    }

    /** Dibujos de cada apartado de una clase, en el mismo orden; un dibujo no se repite dentro de la clase. */
    fun forLesson(lesson: Lesson): List<List<TheoryFigure>> {
        val shown = mutableSetOf<String>()
        return lesson.sections.map { s -> forSection(s.title, s.text).filter { shown.add(it.id) } }
    }
}
