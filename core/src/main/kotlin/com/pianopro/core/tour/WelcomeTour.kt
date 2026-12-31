package com.pianopro.core.tour

/** Sitios de Inicio que el recorrido puede señalar. En la app se marcan con Modifier.tourSpot(vm, TourSpot.X) o Tile(spot = …). */
enum class TourSpot { PIANO, METODOS, SIN_PIANO, DIVERSION, PROGRESO, AYUDA }

/**
 * Una pieza del recorrido: habla de un solo módulo, así que al cambiar un módulo solo se toca la suya.
 * Los nombres de pantallas y botones van entre «» y tal cual salen en la app: WelcomeTourTest comprueba que siguen existiendo.
 */
data class TourPiece(val spot: TourSpot, val icon: String, val title: String, val text: String)

/** Respuesta a «¿Has tocado antes?» (al final del recorrido y en Métodos de enseñanza, si aún no se ha empezado nada). [courseId] = curso por unidades que abre; null = la lista de cursos del Conservatorio. */
data class TourStart(val label: String, val detail: String, val courseId: String?)

/**
 * Recorrido de bienvenida: unas pocas piezas que señalan cada módulo en Inicio y, al final, por dónde empezar.
 * Sale solo al crear un usuario; se puede saltar y volver a ver desde Ayuda.
 * Al añadir, quitar o renombrar algo en Inicio, WelcomeTourTest obliga a decidir si entra en una pieza o en [leftOut].
 */
object WelcomeTour {
    private val piano = TourPiece(TourSpot.PIANO, "🎹", "Conecta tu piano",
        "Con el piano conectado por USB, la app oye lo que tocas, te ayuda a ensayar y te pone nota. Aquí ves si está conectado.")

    private val metodos = TourPiece(TourSpot.METODOS, "🎓", "Aquí se aprende",
        "En «Métodos de enseñanza» eliges un curso. Después, la tarjeta «Sesión de hoy», aquí en Inicio, te dice cada día qué toca y por dónde sigues.")

    private val sinPiano = TourPiece(TourSpot.SIN_PIANO, "📱", "Cuando no tengas el piano",
        "Con «Sin piano» practicas lectura, ritmo, teoría y oído solo con la pantalla. Pregunta lo que ya has visto en tu curso.")

    private val diversion = TourPiece(TourSpot.DIVERSION, "🎉", "Toca lo que te guste",
        "En «Modo diversión» están tus canciones. Puedes traer las tuyas o encontrarlas en «Buscar partituras».")

    private val progreso = TourPiece(TourSpot.PROGRESO, "🗓️", "Mira cómo vas",
        "«Tu semana» te enseña cuánto has tocado, qué ha mejorado y en qué centrarte.")

    private val ayuda = TourPiece(TourSpot.AYUDA, "ℹ️", "Si te pierdes",
        "En «Ayuda» se explica todo lo que puede hacer la app, y desde ahí puedes volver a ver este recorrido.")

    /** Las piezas, en el orden en que salen. Para quitar una o cambiarla de sitio basta con esta lista. */
    val pieces = listOf(piano, metodos, sinPiano, diversion, progreso, ayuda)

    const val START_TITLE = "¿Has tocado antes?"
    val starts = listOf(
        TourStart("Nunca he tocado", "Iniciación: desde cero, con lectura y técnica", "esc"),
        TourStart("Quiero tocar canciones con acordes", "Piano moderno: para adultos con poco tiempo", "pop"),
        TourStart("Ya sé tocar", "Elige tu curso del Conservatorio: con su prueba de nivel te saltas lo que ya dominas", null),
    )

    /** Lo que hay en Inicio y el recorrido no cuenta a propósito, para que sea corto: se descubre solo y está en Ayuda. */
    val leftOut = setOf("Modo Juego", "Playlists", "Recitales", "Modo orquesta", "Acompañador", "Compositor", "Amigos",
        "Repasar lo superado", "Historial", "Ejercicios a medida", "Profesor y alumnos")

    /** Nombres de la app citados en un texto (lo que va entre «»). */
    fun names(text: String): List<String> = Regex("«([^»]+)»").findAll(text).map { it.groupValues[1] }.toList()
}
