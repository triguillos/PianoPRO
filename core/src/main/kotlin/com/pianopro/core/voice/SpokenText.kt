package com.pianopro.core.voice

/** Prepara un texto de la app para leerlo en voz alta: los signos y abreviaturas pasan a palabras. */
object SpokenText {
    private const val NOTE = "(?:Do|Re|Mi|Fa|Sol|La|Si)[#♯♭]?"
    private val ACCIDENTAL_ALONE = Regex("\\s*\\([♯#♭♮<>]\\)")
    private val NOTE_JOIN = Regex("(?<=\\b$NOTE)[-–+](?=$NOTE(?![a-záéíóúñ]))")
    /** La forma de una obra: A-B-A. */
    private val FORM_JOIN = Regex("(?<=\\b[A-G])-(?=[A-G]\\b)")
    private val DIGIT_RANGE = Regex("(?<=\\d)–(?=\\d)")
    private val DIGIT_JOIN = Regex("(?<=\\d)-(?=\\d)")
    private val METER = Regex("\\b(\\d+)/(\\d+)\\b")
    private val SUM = Regex("(?<=\\d) \\+ (?=\\d)")
    private val TOTAL = Regex("(?<=\\d) = (?=\\d)")
    private val CHORD = Regex("\\b([A-G][#♯♭]?)(maj7|m7|m|7|sus4|sus2|dim)(?![\\wáéíóúñ])")
    private val DEGREE = Regex("\\b(III|II|IV|VI|V|I)(7?)(?![\\wáéíóúñ])")
    private val MINOR_DEGREE = Regex("\\b(iii|ii)\\b|(?<=[,(–-] ?|\\by )vi\\b")
    private val DYNAMIC = Regex("\\b(mp|mf)\\b(?! \\()")
    private val SPACES = Regex("[ \\t]+")
    private val QUALITY = mapOf("maj7" to "mayor séptima", "m7" to "menor siete", "m" to "menor", "7" to "siete",
        "sus4" to "sus cuatro", "sus2" to "sus dos", "dim" to "disminuido")
    private val DEGREES = mapOf("I" to "primero", "II" to "segundo", "III" to "tercero", "IV" to "cuarto", "V" to "quinto", "VI" to "sexto")

    /** «Fa#–La» se lee «Fa sostenido, La»; «4/4», «4 por 4»; «Am7», «A menor siete». */
    fun clean(text: String): String = text
        .replace("«", "").replace("»", "")
        .replace(ACCIDENTAL_ALONE, "")
        .replace("p. ej.", "por ejemplo").replace("n.º", "número").replace("Op. ", "opus ")
        .replace("el signo >", "el signo en ángulo")
        .replace("negras/min", "negras por minuto")
        .replace(NOTE_JOIN, ", ").replace(FORM_JOIN, ", ")
        .replace(DIGIT_RANGE, " a ").replace(DIGIT_JOIN, ", ")
        .replace(METER, "$1 por $2")
        .replace(SUM, " más ").replace(TOTAL, " son ")
        .replace(CHORD) { it.groupValues[1] + " " + QUALITY.getValue(it.groupValues[2]) }
        .replace(DEGREE) { DEGREES.getValue(it.groupValues[1]) + if (it.groupValues[2].isEmpty()) "" else " con séptima" }
        .replace(MINOR_DEGREE) { DEGREES.getValue(it.value.uppercase()) }
        .replace(DYNAMIC) { if (it.value == "mp") "mezzopiano" else "mezzoforte" }
        .replace(" | ", ", ").replace("(¢, ", "(").replace(" + ", ", ").replace(" = ", ", ").replace(" → ", ", luego ").replace(" · ", ", ")
        .replace("#", " sostenido").replace("♯", " sostenido").replace("♭", " bemol").replace("♮", " becuadro")
        .replace("–", ", ").replace("%", " por ciento")
        .replace(SPACES, " ").trim()

    /** Frase a frase, para empezar a hablar enseguida. */
    fun sentences(text: String): List<String> = clean(text).split(Regex("(?<=[.:?!…])\\s+")).filter { s -> s.any { it.isLetterOrDigit() } }
}
