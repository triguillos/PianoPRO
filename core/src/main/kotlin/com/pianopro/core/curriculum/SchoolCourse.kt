package com.pianopro.core.curriculum

import com.pianopro.core.ear.EarKind
import com.pianopro.core.ear.EarSpec
import com.pianopro.core.notation.Arrangement
import com.pianopro.core.notation.ReadingGenerator
import com.pianopro.core.notation.ReadingHands
import com.pianopro.core.notation.SongBook
import com.pianopro.core.technique.StudyMode
import com.pianopro.core.technique.TechniqueHands
import com.pianopro.core.technique.TechniqueSpec
import com.pianopro.core.technique.TechniqueType

/**
 * «Escuela PianoPRO»: el camino del conservatorio para un adulto que aprende solo.
 * Fase 1: Iniciación (el curso preparatorio antes de 1.º de Enseñanzas Básicas).
 *
 * Cada unidad sigue el orden de una clase de conservatorio: concepto (la clase), técnica, lectura (tres lecturas graduadas
 * y una prueba a primera vista), oído y ritmo, y repertorio (dos obras por escalones de tempo: 60, 80 y 100 %),
 * con lecturas y obras opcionales para quien quiera más. Un examen al final de cada bloque, como en las pruebas reales:
 * técnica, repertorio, primera vista y oído.
 * Material: lecturas originales de PianoPRO, canciones populares con arreglo propio y obras reales de dominio público
 * (Beyer, Czerny, Gurlitt, Diabelli, los Mozart, Bartók…: transcripciones del conjunto PDMX incluidas en la app).
 */
object SchoolCourse {
    const val ID = "esc"
    private const val SCHOOL = "Escuela PianoPRO"

    // Posiciones de cinco dedos (la primera nota es la tónica)
    private val DO_MD = listOf("C4", "D4", "E4", "F4", "G4")
    private val DO_MI = listOf("C3", "D3", "E3", "F3", "G3")
    private val SOL_MD = listOf("G4", "A4", "B4", "C5", "D5")
    private val SOL_MI = listOf("G2", "A2", "B2", "C3", "D3")
    private val RE_MD = listOf("D4", "E4", "F#4", "G4", "A4")
    private val RE_MI = listOf("D3", "E3", "F#3", "G3", "A3")
    private val FA_MD = listOf("F4", "G4", "A4", "Bb4", "C5")
    private val FA_MI = listOf("F2", "G2", "A2", "Bb2", "C3")
    private val LA_MD = listOf("A4", "B4", "C5", "D5", "E5")
    private val LA_MI = listOf("A2", "B2", "C3", "D3", "E3")
    private val DO_OCT = listOf("C4", "D4", "E4", "F4", "G4", "A4", "B4", "C5")

    private val R = ReadingGenerator
    private val R1 = R.R_BLANCAS + R.R_NEGRAS
    private val R2 = R1 + R.R_SILENCIOS
    private val R3 = R2 + R.R_CORCHEAS
    private val R4 = R3 + R.R_PUNTILLO
    private val T1 = R.T_BASE
    private val T2 = R.T_BASE + R.T_CORCHEAS

    /** Una lectura graduada (generada con semilla fija: siempre la misma). */
    private fun lectura(unit: Int, k: Int, pos: String, hands: ReadingHands, rh: List<String>, lh: List<String>, rhythms: List<String>,
                        tempo: Double = 66.0, beats: Int = 4, fifths: Int = 0, minor: Boolean = false, bars: Int = 8, leap: Int = 2, vista: Boolean = false,
                        focus: List<String> = emptyList(), expr: Expresion? = null): Piece {
        val seed = unit * 100 + k + if (vista) 50 else 0
        val base = R.generate(seed, hands, rh, lh, rhythms, beats, bars, tempo, fifths, minor, leap, focus)
        // A primera vista basta con las notas y el ritmo: sin matices escritos
        val ex = expr ?: when {
            unit < 16 -> null
            unit < 23 -> Expresion(listOf("mf", "p"))
            unit < 31 -> Expresion(listOf("mf", "p"), listOf("l", "s"))
            else -> Expresion(listOf("mf", "f", "p"), listOf("l", "l", "s"))
        }
        val spec = if (ex == null || vista) base else base.copy(dinamica = ex.dinamica.desde(k - 1), articulacion = ex.articulacion.desde(k - 1), evaluarMatices = ex.evaluar)
        val id = if (vista) "esc-vista-$unit-$k" else "esc-lec-$unit-$k"
        val title = (if (vista) "Primera vista" else "Lectura") + " ${unit / 10}.${unit % 10}.$k · $pos · ${hands.label}" + if (beats == 3) " · 3/4" else ""
        return Piece(id, title, SCHOOL, PieceSource.Escrita(spec), tempo,
            if (vista) "Sin ensayar: lee un minuto en silencio y tócala una vez, sin pararte aunque falles." else null)
    }

    private fun <T> List<T>.desde(i: Int): List<T> = if (isEmpty()) this else drop(i % size) + take(i % size)

    /** Tres lecturas de la unidad (obligatorias) y [extra] más opcionales. */
    private fun UnitBuilder.lecturas(unit: Int, pos: String, hands: List<ReadingHands>, rh: List<String>, lh: List<String>, rhythms: List<String>,
                                     tempo: Double = 66.0, beats: Int = 4, fifths: Int = 0, minor: Boolean = false, bars: Int = 8, leap: Int = 2,
                                     focus: List<String> = emptyList(), expr: Expresion? = null): List<(String) -> Item> {
        val main = (1..3).map { k -> lectura(unit, k, pos, hands[(k - 1) % hands.size], rh, lh, rhythms, tempo, beats, fifths, minor, bars, leap, focus = focus, expr = expr) }
        val extra = (4..7).map { k -> lectura(unit, k, pos, hands[(k - 1) % hands.size], rh, lh, rhythms, tempo, beats, fifths, minor, bars, leap, focus = focus, expr = expr) }
        return main.map { piece(ItemKind.LECTURA, it) } + optional(ItemKind.LECTURA, "Más lecturas, si quieres leer más", extra,
            "Opcionales. Leer mucho y fácil es lo que más hace avanzar la lectura.")
    }

    private fun UnitBuilder.vista(unit: Int, pos: String, hands: ReadingHands, rh: List<String>, lh: List<String>, rhythms: List<String>,
                                  tempo: Double = 60.0, beats: Int = 4, fifths: Int = 0, minor: Boolean = false, leap: Int = 2) =
        piece(ItemKind.PRIMERA_VISTA, lectura(unit, 1, pos, hands, rh, lh, rhythms, tempo, beats, fifths, minor, 8, leap, vista = true))

    private fun tec(unit: Int, k: Int, type: TechniqueType, key: String, hands: TechniqueHands, tempo: Double, pattern: Int = 0,
                    mode: StudyMode = StudyMode.PARALELO, staccato: Boolean = false, octaves: Int = 1, note: String? = null): Piece {
        val spec = TechniqueSpec(type, key, hands, octaves, 1.0, tempo, staccato, pattern, mode)
        return Piece("esc-tec-$unit-$k", spec.title, "Técnica", PieceSource.Tecnica(spec), tempo, note)
    }

    /**
     * Canción del cancionero. Si tiene versión sencilla (sin las figuras que aún no se han enseñado) se usa esa, con el id de siempre;
     * [original] = la melodía tal como es, para cuando ya se sabe leer.
     */
    private fun cancion(songId: String, arr: Arrangement, tempo: Double, transpose: Int = 0, note: String? = null, original: Boolean = false): Piece {
        val easy = SongBook.songs.any { it.id == songId + SongBook.FACIL }
        val src = if (easy && !original) songId + SongBook.FACIL else songId
        val s = SongBook.song(src)
        val id = "esc-can-$songId-${arr.sufijo}" + (if (easy && original) "-original" else "") + (if (transpose != 0) "-tr$transpose" else "") + "-" + tempo.toInt()
        return Piece(id, s.title + (if (transpose != 0) " (en otra tonalidad)" else "") + (if (easy && original) " · ritmo original" else ""), s.origin,
            PieceSource.Cancion(src, arr, transpose), tempo, note ?: arr.descripcion)
    }

    /** Obra real con cada mano movida [r] y [l] semitonos, para empezar en la posición de la unidad (el original está más agudo). */
    private fun mover(p: Piece, r: Int = 0, l: Int = 0) = p.copy(source = (p.source as PieceSource.Repertorio).copy(transposeR = r, transposeL = l))

    private fun sinPedal(p: Piece) = CurriculumData.sinPedal(p)

    /** Obra del repertorio incluido, con tempo de Iniciación (id propio de la Escuela). */
    private fun obra(p: Piece, tempo: Double, note: String? = null) = p.copy(id = "esc-" + p.id + "-" + tempo.toInt(), maxTempo = tempo, note = note ?: p.note)
    private fun rep(file: String, title: String, composer: String, imslp: String, tempo: Double, note: String? = null) =
        obra(CurriculumData.rep(file, title, composer, imslp, tempo), tempo, note)

    private fun ritmo(vararg f: String, bars: Int = 1) = EarSpec(EarKind.RITMO, f.toList(), 8, bars, 72.0, 6)
    private fun ear(unit: Int, title: String, spec: EarSpec, note: String) = Piece("esc-oido-$unit", title, "Oído y ritmo", PieceSource.Oido(spec), null, note)

    private fun L(goals: List<String>, practice: String, creative: String?, vararg sections: Pair<String, String>) =
        Lesson(goals, sections.map { LessonSection(it.first, it.second) }, practice, creative)

    private val cd = CurriculumData
    private val beyer38 = mover(cd.beyer38, l = -12)
    private val czRec1 = mover(cd.czRec1, r = -12, l = -12)
    private val czRec2 = mover(cd.czRec2, r = -12, l = -12)
    private val czRec3 = mover(cd.czRec3, r = -12, l = -12)
    private val gurlittSonatina = mover(cd.gurlittSonatina, r = -12)
    private const val OCTAVA = "En el original la derecha va una octava más aguda."
    private const val OCTAVAS = "En el original todo va una octava más agudo."

    /** Matices y articulación de las lecturas: cada lectura empieza por un punto distinto de la lista. */
    private class Expresion(val dinamica: List<String> = emptyList(), val articulacion: List<String> = emptyList(), val evaluar: Boolean = false)

    val course: UnitCourse by lazy {
        val b = UnitBuilder(ID)
        b.build()
        UnitCourse(
            ID, "Escuela PianoPRO · Iniciación",
            "El camino del conservatorio, desde cero",
            "El curso preparatorio de un conservatorio, pensado para un adulto que aprende solo. Cada unidad es una semana " +
                "(cinco sesiones de unos 25 minutos) y sigue el orden de una clase: el concepto, técnica, lectura, oído y ritmo, " +
                "y dos obras que se trabajan por escalones de tempo (60, 80 y 100 %). Cada bloque termina con un examen como los de verdad: " +
                "técnica, repertorio, lectura a primera vista y oído. Son 17 unidades y 3 exámenes: entre cinco y siete meses, según tu ritmo. " +
                "Al terminar leerás en las dos claves, tocarás con las dos manos en varias posiciones, conocerás las escalas y acordes básicos " +
                "y habrás tocado tus primeras obras reales de Beyer, Czerny, Gurlitt, Diabelli o los Mozart: el nivel para empezar 1.º de Enseñanzas Básicas.",
            "Para adultos que quieren aprender piano «de verdad», leyendo partitura, como en un conservatorio.",
            "Lecturas originales de PianoPRO, canciones populares con arreglos propios y obras reales de dominio público (transcripciones del conjunto PDMX, CC0 / dominio público).",
            dailyMinutes = 25,
            levels = b.levels.toList(),
        )
    }

    private fun UnitBuilder.build() {
        // ================================================================== BLOQUE 1
        level(1, "La posición de Do", "Leer en clave de sol y de fa, el pulso y las primeras figuras, y tocar con las dos manos sin mover la mano.", "Semanas 1-7") {
            unit(11, "El piano, la postura y el pulso",
                "Sentarse bien, orientarse en el teclado, el pulso y las tres primeras figuras.",
                L(listOf("Sentarte y colocar la mano con el peso del brazo, sin tensión", "Encontrar el Do central y cualquier Do del teclado",
                    "Tocar con la derecha en posición de Do, contando negras, blancas y redondas"),
                    "Empieza cada sesión con el calentamiento de cinco dedos, muy despacio, escuchando que todas las notas suenen igual. " +
                        "Antes de cada lectura, di en voz alta el nombre de las notas y cuenta «1, 2, 3, 4» dando palmas. Las obras se trabajan " +
                        "por escalones: primero al 60 % del tempo, luego al 80 % y por fin a tempo. Que no te importe ir lento: es lo que hacen los profesionales.",
                    "Toca la posición de Do en todos los Do del piano, de grave a agudo, y escucha cómo cambia el color del sonido.",
                    "La postura" to "Siéntate en la mitad delantera de la banqueta, con los pies apoyados en el suelo y la espalda recta pero sin rigidez. " +
                        "La altura correcta es la que deja los antebrazos paralelos al suelo, con el codo un poco por delante del cuerpo. " +
                        "Los hombros caen sueltos; la muñeca, a la altura de las teclas, ni hundida ni levantada.",
                    "La mano" to "Deja caer el brazo a lo largo del cuerpo: la mano queda redondeada sola. Esa es la forma que tiene que tener sobre el teclado, " +
                        "como si sujetaras una naranja pequeña. Los dedos tocan con la yema (el pulgar, con su lateral) y la tecla se baja con el peso del brazo, " +
                        "no apretando: el dedo es una columna que transmite ese peso. Después de tocar, suelta: un dedo que sigue empujando la tecla no suena mejor y cansa.",
                    "El teclado y el Do central" to "Las teclas negras van en grupos de dos y de tres. Justo a la izquierda de cada grupo de dos está un Do; siguiendo hacia la derecha: " +
                        "Do, Re, Mi, Fa, Sol, La, Si. El Do más cercano al centro del piano (frente a la marca) es el Do central, la nota que comparten las dos manos.",
                    "Los dedos" to "Se numeran del 1 (pulgar) al 5 (meñique) en las dos manos. En la posición de Do, la derecha pone el 1 en el Do central y un dedo en cada tecla blanca hasta Sol.",
                    "El pulso y las figuras" to "La música tiene un latido regular, el pulso. Las figuras dicen cuántos pulsos dura cada nota: la negra (nota rellena con plica) dura 1, " +
                        "la blanca (hueca con plica) 2 y la redonda (hueca sin plica) 4. Cuenta siempre en voz alta: es la forma más rápida de que el ritmo se te meta en el cuerpo.",
                ), 25,
                warmup(tec(11, 1, TechniqueType.CINCO_DEDOS, "C", TechniqueHands.MD, 56.0, note = "Pulgar en el Do central. Despacio, cada nota con el peso del brazo, y que suenen todas igual.")),
                warmup(tec(11, 2, TechniqueType.ESTUDIO, "C", TechniqueHands.MD, 60.0, pattern = 0)),
                *lecturas(11, "posición de Do", listOf(ReadingHands.MD), DO_MD, DO_MI, R.R_BLANCAS + listOf("q q h", "h q q"), tempo = 60.0, leap = 1).toTypedArray(),
                ear(ear(11, "El pulso: negras, blancas y redondas", ritmo("w", "h", "q"),
                    "La app cuenta cuatro y toca un ritmo de un compás; repítelo en cualquier tecla (o con el botón).")),
                stagedAs(ItemKind.CANCION, cancion("bollos", Arrangement.MD, 72.0)),
                stagedAs(ItemKind.CANCION, cancion("corderito", Arrangement.MD, 76.0)),
                vista(11, "posición de Do", ReadingHands.MD, DO_MD, DO_MI, R.R_BLANCAS, leap = 1),
                optional(ItemKind.CANCION, "Más canciones, si quieres", listOf(cancion("tia-rhody", Arrangement.MD, 76.0), cancion("estrellita", Arrangement.MD, 76.0, note = "Hay un La, una tecla más allá del Sol: estira el 5 y vuelve."))),
            )
            unit(12, "La clave de sol",
                "El pentagrama, la clave de sol, el compás de 4/4 y las notas de la derecha.",
                L(listOf("Leer en clave de sol las notas de Do a Sol", "Entender el compás de 4/4 y las barras de compás", "Leer por grados: si la nota sube o baja"),
                    "Primero nombra las notas de cada lectura sin tocar, señalándolas. Después tócalas contando. Si dudas de una nota, no adivines: " +
                        "cuenta líneas y espacios desde una nota que conozcas (el Do central o el Sol de la clave).",
                    "Escribe en un papel pautado (o en una hoja con cinco líneas) las notas de Do a Sol y nómbralas en voz alta.",
                    "El pentagrama" to "Cinco líneas y cuatro espacios. Cuanto más arriba, más aguda la nota. Las notas van sobre las líneas (la línea las atraviesa) " +
                        "o en los espacios (entre dos líneas). Se cuentan de abajo arriba.",
                    "La clave de sol" to "El símbolo del principio dice qué nota hay en cada línea. La clave de sol se enrosca en la segunda línea: esa línea es Sol (el Sol que está encima del Do central). " +
                        "El Do central va en una rayita añadida debajo del pentagrama; Re, colgando debajo de la primera línea; Mi en la primera línea; Fa en el primer espacio; Sol en la segunda línea.",
                    "Leer por grados" to "No hace falta nombrar todas las notas. Si la siguiente está en el espacio o línea de al lado, es la tecla de al lado (sube o baja un grado); " +
                        "si se salta una línea o un espacio, te saltas una tecla. Los buenos lectores leen así: mirando la dirección y la distancia.",
                    "El compás" to "Las barras verticales dividen la música en compases. «4/4» quiere decir cuatro pulsos de negra en cada compás. El primer pulso es el más fuerte. " +
                        "La doble barra final indica el final de la pieza.",
                ), 25,
                warmup(tec(12, 1, TechniqueType.ESTUDIO, "C", TechniqueHands.MD, 66.0, pattern = 2)),
                warmup(tec(12, 2, TechniqueType.ESTUDIO, "C", TechniqueHands.MD, 66.0, pattern = 1)),
                *lecturas(12, "posición de Do", listOf(ReadingHands.MD), DO_MD, DO_MI, R1, tempo = 63.0).toTypedArray(),
                ear(ear(12, "¿Sube o baja? Repetir melodías de tres notas", EarSpec(EarKind.MELODIA, DO_MD, 8, 3, 72.0, 6),
                    "La app toca tres notas empezando en Do; repítelas en el piano o con los botones.")),
                stagedAs(ItemKind.METODO, obra(cd.beyer8, 72.0, "Beyer, Escuela preparatoria Op. 101: solo la mano derecha, en posición de Do. $OCTAVA")),
                stagedAs(ItemKind.CANCION, cancion("himno-alegria", Arrangement.MD, 84.0)),
                vista(12, "posición de Do", ReadingHands.MD, DO_MD, DO_MI, R1),
                optional(ItemKind.CANCION, "Más obras, si quieres", listOf(cancion("luz-luna-corta", Arrangement.MD, 84.0), cancion("juanito", Arrangement.MD, 84.0))),
            )
            unit(13, "La clave de fa",
                "La clave de fa y la mano izquierda en posición de Do.",
                L(listOf("Leer en clave de fa las notas de Do a Sol graves", "Tocar con la izquierda con la misma calidad que con la derecha"),
                    "La izquierda suele ir por detrás: dale los primeros minutos de la sesión, cuando estás fresco. Nombra las notas antes de tocar " +
                        "y fíjate en que la digitación va al revés que en la derecha: el meñique en Do y el pulgar en Sol.",
                    "Toca las lecturas de la unidad anterior con la izquierda, una octava más grave: ¿cómo cambia el carácter?",
                    "La clave de fa" to "Se escribe en la cuarta línea (sus dos puntos la rodean): esa línea es Fa, el Fa de debajo del Do central. " +
                        "Desde ahí: Sol en el cuarto espacio, La en la quinta línea… y hacia abajo Mi en el tercer espacio, Re en la tercera línea, Do en el segundo espacio.",
                    "La izquierda en posición de Do" to "Meñique (5) en el Do de una octava por debajo del central, y un dedo por tecla hasta el Sol con el pulgar (1). " +
                        "Cuando la melodía sube, en la izquierda los números de dedo bajan: 5-4-3-2-1.",
                    "Una mano no es más torpe" to "La izquierda no es peor: solo ha practicado menos. En el piano hace tanto trabajo como la derecha, así que trátala igual: mismas lecturas, mismo cuidado del sonido.",
                ), 25,
                warmup(tec(13, 1, TechniqueType.CINCO_DEDOS, "C", TechniqueHands.MI, 56.0)),
                warmup(tec(13, 2, TechniqueType.ESTUDIO, "C", TechniqueHands.MI, 60.0, pattern = 0)),
                *lecturas(13, "posición de Do", listOf(ReadingHands.MI), DO_MD, DO_MI, R1, tempo = 60.0).toTypedArray(),
                ear(ear(13, "Repetir ritmos con negras y blancas", ritmo("h", "q", "w"), "Un compás de ritmo: escucha la entrada y repítelo.")),
                stagedAs(ItemKind.CANCION, cancion("corderito", Arrangement.MI, 72.0)),
                stagedAs(ItemKind.METODO, obra(CurriculumData.mano(mover(cd.beyer38, l = -7), "L", 66.0), 66.0, "La parte de la izquierda del n.º 38 de Beyer, en posición de Do. En la unidad 2.3 la tocarás en su posición, la de Sol, con las dos manos.")),
                vista(13, "posición de Do", ReadingHands.MI, DO_MD, DO_MI, R1),
                optional(ItemKind.CANCION, "Más obras, si quieres", listOf(cancion("himno-alegria", Arrangement.MI, 76.0), cancion("martinillo", Arrangement.MI, 76.0),
                    cancion("tia-rhody", Arrangement.MI, 76.0))),
            )
            unit(14, "El gran pentagrama: manos alternas",
                "Leer las dos claves a la vez y pasar la melodía de una mano a la otra.",
                L(listOf("Leer el sistema de dos pentagramas", "Pasar de una mano a otra sin perder el pulso"),
                    "En cada lectura, antes de tocar, marca con el dedo dónde cambia de mano la melodía. La mano que descansa se queda preparada sobre su posición, " +
                        "sin levantarse: así el cambio es instantáneo.",
                    "Inventa una «conversación»: dos compases con la derecha y la izquierda le contesta con los mismos dos compases, una octava más grave.",
                    "El sistema" to "La música de piano se escribe en dos pentagramas unidos por una llave: arriba la clave de sol (normalmente la derecha) y abajo la de fa (la izquierda). " +
                        "Todo lo que está alineado en vertical suena a la vez.",
                    "El Do central, en medio" to "El Do central se escribe en una rayita añadida: debajo del pentagrama de sol o encima del de fa. Es la misma tecla. " +
                        "Ese punto de encuentro es el que permite ver el teclado entero en el papel.",
                    "Silencio de redonda" to "Cuando una mano no toca en todo un compás, se escribe un silencio de redonda: un rectángulo colgado de la cuarta línea. " +
                        "Mientras tanto se sigue contando.",
                ), 25,
                warmup(tec(14, 1, TechniqueType.ESTUDIO, "C", TechniqueHands.MJ, 63.0, pattern = 0, mode = StudyMode.ALTERNO)),
                warmup(tec(14, 2, TechniqueType.ESTUDIO, "C", TechniqueHands.MJ, 63.0, pattern = 2, mode = StudyMode.ALTERNO)),
                *lecturas(14, "posición de Do", listOf(ReadingHands.ALTERNAS), DO_MD, DO_MI, R1, tempo = 63.0).toTypedArray(),
                ear(ear(14, "Repetir melodías (de Do a Sol)", EarSpec(EarKind.MELODIA, DO_MD, 8, 3, 72.0, 6), "Tres notas, empezando en Do.")),
                stagedAs(ItemKind.CANCION, cancion("bollos", Arrangement.ALTERNAS, 72.0)),
                stagedAs(ItemKind.CANCION, cancion("luz-luna-corta", Arrangement.ALTERNAS, 76.0)),
                vista(14, "posición de Do", ReadingHands.ALTERNAS, DO_MD, DO_MI, R1),
                optional(ItemKind.METODO, "Más obras, si quieres", listOf(cancion("corderito", Arrangement.ALTERNAS, 80.0), cancion("juanito", Arrangement.ALTERNAS, 84.0))),
            )
            unit(15, "El compás de 3/4 y los matices",
                "El compás de tres tiempos, la blanca con puntillo, piano y forte.",
                L(listOf("Contar y sentir el compás de 3/4", "Leer la blanca con puntillo", "Tocar piano (suave) y forte (fuerte) a voluntad"),
                    "Cuenta «1, 2, 3» marcando el 1. Las lecturas de esta unidad llevan escritos los matices (p y f) y la app los comprueba: exagera la diferencia, " +
                        "que desde fuera se oye menos de lo que parece. El fuerte sale del peso del brazo, no de dar un golpe, y sin correr: fuerte no es rápido.",
                    "Toca la misma lectura dos veces: una toda piano y otra toda forte. Después alterna: frase en forte, respuesta en piano (efecto eco).",
                    "3/4" to "Tres pulsos de negra por compás: el primero fuerte y los otros dos débiles. Es el compás del vals y del minueto. " +
                        "También hay compases de dos pulsos, 2/4 (uno fuerte y uno débil, como una marcha): el número de arriba dice siempre cuántos pulsos hay.",
                    "El puntillo" to "Un puntillo a la derecha de una nota le añade la mitad de su valor. Blanca con puntillo = 2 + 1 = 3 pulsos: ocupa un compás entero de 3/4.",
                    "Matices" to "p (piano) = suave; f (forte) = fuerte; mp y mf, intermedios. Valen hasta que aparece otro. En el piano, el volumen depende de una sola cosa: " +
                        "la rapidez con la que baja la tecla. Si dejas caer más peso, baja más deprisa y suena más; para tocar suave, bájala despacio pero hasta el fondo, " +
                        "sin quedarte a medias, o la nota no sonará.",
                ), 25,
                warmup(tec(15, 1, TechniqueType.CINCO_DEDOS, "C", TechniqueHands.MJ, 60.0)),
                warmup(tec(15, 2, TechniqueType.ESTUDIO, "C", TechniqueHands.MD, 66.0, pattern = 4)),
                *lecturas(15, "posición de Do", listOf(ReadingHands.MD, ReadingHands.ALTERNAS, ReadingHands.MI), DO_MD, DO_MI, T1, tempo = 76.0, beats = 3, focus = listOf("h.", "h q"),
                    expr = Expresion(dinamica = listOf("p", "f"), evaluar = true)).toTypedArray(),
                ear(ear(15, "Repetir ritmos con blanca con puntillo", ritmo("h.", "h", "q"), "La blanca con puntillo dura tres pulsos: cuéntalos enteros.")),
                stagedAs(ItemKind.METODO, obra(cd.beyer10, 72.0, "Beyer: mano derecha en 3/4. Cuenta «1, 2, 3». $OCTAVA")),
                stagedAs(ItemKind.METODO, obra(CurriculumData.mano(czRec2, "R", 72.0), 72.0, "Czerny, en 3/4: la parte de la derecha. En la unidad 2.2 le pondrás la izquierda. $OCTAVAS")),
                vista(15, "posición de Do", ReadingHands.MD, DO_MD, DO_MI, T1, tempo = 72.0, beats = 3),
                optional(ItemKind.METODO, "Más obras, si quieres", listOf(obra(cd.beyer9, 72.0))),
            )
            unit(16, "Manos juntas",
                "La melodía en la derecha y un bajo en la izquierda: la coordinación de las dos manos.",
                L(listOf("Tocar con las dos manos a la vez notas distintas", "Mantener la melodía más fuerte que el bajo", "Distinguir de oído el reposo (I) de la tensión (V)"),
                    "Siempre: 1) cada mano sola hasta que salga sin pensar; 2) juntas, muy despacio, parando solo donde cambia la izquierda; 3) subir el tempo. " +
                        "El ensayo guiado hace esto frase a frase. Si se te mezclan las manos, vuelve a manos separadas unos minutos: no es retroceder.",
                    "Toca una lectura de la unidad 12 y añade tú en la izquierda un Do largo en cada compás.",
                    "Coordinación" to "Tocar con las dos manos a la vez es lo más nuevo de esta unidad: el cerebro tiene que aprender a mandar órdenes distintas a cada mano. " +
                        "Se consigue con repeticiones lentas y correctas, no con muchas rápidas y torpes. Cuando falles, no vuelvas al principio: para en ese sitio, " +
                        "toca solo ese compás más despacio hasta que salga bien tres veces seguidas y entonces únelo con lo de antes.",
                    "Equilibrio" to "La melodía es la protagonista: la derecha un poco más fuerte y la izquierda más suave. Es lo primero que se nota en cómo suena un pianista.",
                    "Reposo y tensión: los grados I y V" to "Do, Re, Mi, Fa, Sol, La, Si es la escala de Do. Cada nota tiene un número según su orden, el grado, y sobre cada una se puede construir " +
                        "un acorde, un grupo de notas que suenan juntas. El acorde que empieza en Do es el I (primero) y suena a reposo, a final. El que empieza " +
                        "en Sol es el V (quinto) y suena a tensión: pide volver a Do. En el ejercicio de oído suena antes una cadencia, unos pocos acordes que terminan " +
                        "en Do, para que sepas dónde está el reposo. De momento es solo para el oído: los acordes los tocarás en la unidad 3.4.",
                    "Leer en vertical" to "Mira las dos notas que coinciden como un bloque: «Mi arriba con Do abajo». Leer en vertical, y no mano por mano, es la clave para leer a dos manos.",
                ), 25,
                warmup(tec(16, 1, TechniqueType.ESTUDIO, "C", TechniqueHands.MJ, 60.0, pattern = 0)),
                warmup(tec(16, 2, TechniqueType.ESTUDIO, "C", TechniqueHands.MJ, 60.0, pattern = 1, mode = StudyMode.CONTRARIO)),
                *lecturas(16, "posición de Do", listOf(ReadingHands.BORDON), DO_MD, DO_MI, R1, tempo = 60.0).toTypedArray(),
                ear(ear(16, "¿Reposo o tensión? I o V", EarSpec(EarKind.GRADOS, listOf("I", "V"), 10, pass = 8),
                    "Suena la cadencia de Do mayor y luego un acorde: ¿es el de reposo (I) o el de tensión (V)?")),
                stagedAs(ItemKind.METODO, obra(czRec1, 72.0, "Czerny, 100 recreaciones progresivas: melodía y acompañamiento, las dos manos en posición de Do. Está en 2/4: cuenta «1, 2». $OCTAVAS")),
                stagedAs(ItemKind.CANCION, cancion("estrellita", Arrangement.MJ_BAJO, 80.0, note = "Melodía y bajo en notas largas. Hay un La, una nota por encima del Sol: estira el 5 (o abre un poco la mano) y vuelve.")),
                vista(16, "posición de Do", ReadingHands.BORDON, DO_MD, DO_MI, R.R_BLANCAS + listOf("q q h")),
                optional(ItemKind.CANCION, "Más obras, si quieres", listOf(cancion("corderito", Arrangement.MJ_BAJO, 80.0), cancion("tia-rhody", Arrangement.MJ_BAJO, 80.0),
                    cancion("himno-alegria", Arrangement.MJ_BAJO, 80.0), cancion("juanito", Arrangement.MJ_BAJO, 84.0),
                    cancion("bollos", Arrangement.MJ_BAJO, 72.0))),
            )
            unit(19, "Examen del bloque 1",
                "Técnica, dos obras, primera vista y oído.",
                L(listOf("Demostrar que lees en las dos claves y tocas a dos manos en posición de Do"),
                    "Como en un conservatorio: prepara las obras de principio a fin, a tempo y sin pararte. La primera vista se hace sin ensayar. " +
                        "Si una parte no sale, vuelve a la unidad que la trabaja y repítela otro día.",
                    null,
                    "Cómo es el examen" to "Una escala o estudio de técnica, dos obras de repertorio a tu elección, una lectura a primera vista y una prueba de oído. Hay que superar cada parte.",
                ), 25,
                piece(ItemKind.TECNICA, tec(19, 1, TechniqueType.ESTUDIO, "C", TechniqueHands.MJ, 72.0, pattern = 2)),
                exam("Repertorio", listOf(obra(czRec1, 88.0), cancion("estrellita", Arrangement.MJ_BAJO, 92.0), cancion("himno-alegria", Arrangement.MJ_BAJO, 92.0),
                    obra(cd.beyer10, 84.0), cancion("corderito", Arrangement.MJ_BAJO, 92.0)), 2,
                    "A tempo y sin pararte."),
                vista(19, "posición de Do", ReadingHands.BORDON, DO_MD, DO_MI, R1),
                ear(ear(19, "Oído: reposo (I) o tensión (V)", EarSpec(EarKind.GRADOS, listOf("I", "V"), 10, pass = 8), "Diez preguntas como las de la unidad 1.6.")),
            )
        }

        // ================================================================== BLOQUE 2
        level(2, "Más allá de la posición de Do", "Silencios, articulación, la posición de Sol, los intervalos y las corcheas.", "Semanas 8-13") {
            unit(21, "Los silencios",
                "Silencios de negra, blanca y redonda: la música también está en lo que no suena.",
                L(listOf("Leer y respetar los silencios", "Levantar la mano en el silencio sin perder el pulso"),
                    "En un silencio la mano se levanta de verdad (si no, la nota sigue sonando), pero se queda cerca y preparada. Cuenta en voz alta: " +
                        "el error típico es acortar los silencios.",
                    "Toca una lectura convirtiendo en silencio la última nota de cada compás: ¿cómo cambia el carácter?",
                    "Los silencios" to "Cada figura tiene su silencio, que dura lo mismo: el de negra parece un rayo; el de blanca, un rectángulo apoyado sobre la tercera línea (como un sombrero); " +
                        "el de redonda, un rectángulo colgado de la cuarta.",
                    "Respirar" to "Los silencios separan las frases como las comas y los puntos en un texto. Un pianista que respeta los silencios «respira» con la música.",
                ), 25,
                warmup(tec(21, 1, TechniqueType.ESTUDIO, "C", TechniqueHands.MJ, 66.0, pattern = 7)),
                warmup(tec(21, 2, TechniqueType.ESTUDIO, "C", TechniqueHands.MJ, 63.0, pattern = 2, mode = StudyMode.CONTRARIO)),
                *lecturas(21, "posición de Do", listOf(ReadingHands.BORDON, ReadingHands.ALTERNAS, ReadingHands.MD), DO_MD, DO_MI, R2, tempo = 66.0, focus = R.R_SILENCIOS).toTypedArray(),
                ear(ear(21, "Ritmos con silencios", ritmo("h", "q", "rq", "rh", bars = 1), "Escucha dónde no suena nada.")),
                stagedAs(ItemKind.CANCION, cancion("cucu", Arrangement.MJ_BAJO, 84.0, note = "En 3/4. El cuco canta y se calla: en cada silencio levanta la derecha, mientras la izquierda sigue sonando.")),
                stagedAs(ItemKind.CANCION, cancion("santos", Arrangement.MJ_BAJO, 88.0, note = "Empieza con un silencio: cuenta «1» y entra en el 2.")),
                vista(21, "posición de Do", ReadingHands.MD, DO_MD, DO_MI, R2),
                optional(ItemKind.CANCION, "Más obras, si quieres", listOf(cancion("juanito", Arrangement.MJ_BAJO, 88.0), cancion("santos", Arrangement.MD, 92.0))),
            )
            unit(22, "Legato, staccato y la frase",
                "Las articulaciones y la ligadura de expresión: dar forma a la melodía.",
                L(listOf("Tocar legato (ligado) y staccato (picado)", "Reconocer las frases y respirar al final de cada una"),
                    "Legato: la tecla anterior se levanta justo cuando baja la siguiente, como pasar el peso de un pie al otro al andar. " +
                        "Staccato: la mano rebota desde la muñeca, sin golpe. Practica el calentamiento de las dos maneras.",
                    "Toca una de las lecturas primero toda ligada y luego toda picada. Después elige tú qué compases ligar y cuáles picar.",
                    "Legato" to "La ligadura de expresión (una curva sobre varias notas distintas) indica que se tocan unidas, sin cortes. Al final de la ligadura se suelta la mano: es el final de la frase.",
                    "Staccato" to "Un punto encima o debajo de la nota: se toca corta, separada. El staccato da ligereza; no quiere decir fuerte.",
                    "La frase" to "Las melodías se dividen en frases, normalmente de cuatro compases: una «pregunta» que queda abierta y una «respuesta» que cierra. " +
                        "Las lecturas de PianoPRO están escritas así: la primera frase acaba en Sol (abierta) y la segunda en Do (cerrada).",
                ), 25,
                warmup(tec(22, 1, TechniqueType.ESTUDIO, "C", TechniqueHands.MD, 72.0, pattern = 0, staccato = true)),
                warmup(tec(22, 2, TechniqueType.ESTUDIO, "C", TechniqueHands.MJ, 66.0, pattern = 3)),
                *lecturas(22, "posición de Do", listOf(ReadingHands.BLANCAS, ReadingHands.MELODIA_MI, ReadingHands.BORDON), DO_MD, DO_MI, R2, tempo = 66.0,
                    expr = Expresion(articulacion = listOf("l", "s"))).toTypedArray(),
                ear(ear(22, "Repetir melodías de cuatro notas", EarSpec(EarKind.MELODIA, DO_MD, 8, 4, 72.0, 6), "Cuatro notas entre Do y Sol.")),
                stagedAs(ItemKind.METODO, obra(czRec2, 76.0, "Czerny, en 3/4: ya conoces la derecha (unidad 1.5); ahora, con la izquierda. $OCTAVAS")),
                stagedAs(ItemKind.CANCION, cancion("largo", Arrangement.MJ_BAJO, 66.0, note = "Una melodía para cantar con los dedos: muy ligada, en frases de cuatro compases, respirando entre una y otra.")),
                vista(22, "posición de Do", ReadingHands.BLANCAS, DO_MD, DO_MI, R2),
                optional(ItemKind.CANCION, "Más obras, si quieres", listOf(cancion("luz-luna-corta", Arrangement.MJ_BAJO, 84.0), cancion("tia-rhody", Arrangement.MJ_BAJO, 88.0))),
            )
            unit(23, "La posición de Sol",
                "Trasladar las manos a una nueva posición y leer las notas nuevas.",
                L(listOf("Tocar en posición de Sol con las dos manos", "Leer las notas de Sol a Re en clave de sol y de Sol a Re en clave de fa"),
                    "Antes de tocar, coloca las manos y nombra la nota de cada dedo. Lee por grados desde la primera nota: así la posición nueva no te despista.",
                    "Toca una lectura de la unidad 16 empezando en Sol: acabas de transportar.",
                    "Cambiar de posición" to "Una posición de cinco dedos es un «sitio» de la mano: el 1 de la derecha en Sol (encima del Do central), y el 5 de la izquierda en el Sol grave. " +
                        "La forma de la mano no cambia; solo el sitio.",
                    "Notas nuevas" to "En clave de sol: La (segundo espacio), Si (tercera línea), Do (tercer espacio), Re (cuarta línea). " +
                        "En clave de fa: Sol (primera línea), La (primer espacio), Si (segunda línea), Do (segundo espacio), Re (tercera línea).",
                    "Mayor y menor, de oído" to "Un acorde son varias notas que suenan juntas. Los dos tipos más comunes son el mayor, que suena luminoso y abierto, y el menor, que suena " +
                        "más oscuro o triste. Solo se diferencian en una nota, la del medio, un poco más baja en el menor. Aquí basta con distinguirlos de oído: " +
                        "en la unidad 3.4 aprenderás a construirlos.",
                    "El ♯ junto a la clave" to "En algunas piezas verás un sostenido al principio, en el sitio del Fa. Avisa de que los Fa se tocan de otra manera, pero en esta posición no hay ninguno: " +
                        "de momento no cambia nada. Lo usarás en la unidad 3.1 y sabrás de dónde sale en la 3.3.",
                ), 25,
                warmup(tec(23, 1, TechniqueType.CINCO_DEDOS, "G", TechniqueHands.MJ, 60.0)),
                warmup(tec(23, 2, TechniqueType.ESTUDIO, "G", TechniqueHands.MJ, 63.0, pattern = 3)),
                *lecturas(23, "posición de Sol", listOf(ReadingHands.MD, ReadingHands.ALTERNAS, ReadingHands.BORDON), SOL_MD, SOL_MI, R2, tempo = 63.0).toTypedArray(),
                ear(ear(23, "¿Mayor o menor?", EarSpec(EarKind.CALIDAD, listOf("", "m"), 10, pass = 8),
                    "Un acorde, primero nota a nota y luego junto: ¿suena luminoso (mayor) o en sombra (menor)?")),
                stagedAs(ItemKind.METODO, obra(beyer38, 80.0, "Beyer: las dos manos en posición de Sol. En el original la izquierda va una octava más aguda.")),
                stagedAs(ItemKind.METODO, cancion("himno-alegria", Arrangement.MD, 84.0, transpose = 7, note = "La misma melodía que ya conoces, ahora en posición de Sol.")),
                vista(23, "posición de Sol", ReadingHands.MD, SOL_MD, SOL_MI, R2),
                optional(ItemKind.CANCION, "Más obras, si quieres", listOf(cancion("estrellita", Arrangement.MJ_BAJO, 84.0, transpose = 7), cancion("corderito", Arrangement.MJ_BAJO, 84.0, transpose = 7))),
            )
            unit(24, "Los intervalos",
                "Segundas, terceras, cuartas y quintas: leer por distancias y tocar dos notas a la vez.",
                L(listOf("Reconocer en la partitura segundas, terceras, cuartas y quintas", "Tocar quintas con la izquierda"),
                    "Antes de cada lectura, busca los saltos y di qué intervalo es. En las obras con quintas en la izquierda, prepara la forma de la mano (dedos 5 y 1) antes de llegar.",
                    "Toca quintas (Do-Sol) con la izquierda en redondas y, encima, improvisa con la derecha en posición de Do.",
                    "Qué es un intervalo" to "La distancia entre dos notas. Se cuenta incluyendo las dos: de Do a Mi hay una tercera (Do, Re, Mi). " +
                        "En el papel: segunda = de línea a espacio vecino; tercera = de línea a línea (o espacio a espacio) saltando una; cuarta y quinta, más lejos.",
                    "Intervalos melódicos y armónicos" to "Si las notas suenan una tras otra el intervalo es melódico; si suenan juntas, armónico. " +
                        "La quinta armónica (Do+Sol) es el acompañamiento más sencillo y sonoro de la izquierda.",
                ), 25,
                warmup(tec(24, 1, TechniqueType.ESTUDIO, "G", TechniqueHands.MJ, 66.0, pattern = 4)),
                warmup(tec(24, 2, TechniqueType.ESTUDIO, "C", TechniqueHands.MI, 66.0, pattern = 3)),
                *lecturas(24, "posición de Do", listOf(ReadingHands.QUINTAS, ReadingHands.MD, ReadingHands.BLANCAS), DO_MD, DO_MI, R2, tempo = 66.0, leap = 4).toTypedArray(),
                ear(ear(24, "Repetir melodías con saltos", EarSpec(EarKind.MELODIA, DO_MD, 8, 4, 72.0, 6), "Cuatro notas entre Do y Sol, ahora con algún salto.")),
                stagedAs(ItemKind.CANCION, cancion("martinillo", Arrangement.MJ_QUINTAS, 84.0)),
                stagedAs(ItemKind.CANCION, cancion("juanito", Arrangement.MJ_QUINTAS, 84.0, note = "En los compases de Sol la izquierda se traslada entera, con la misma forma: el 5 al Sol grave.")),
                vista(24, "posición de Do", ReadingHands.QUINTAS, DO_MD, DO_MI, R1, leap = 4),
                optional(ItemKind.CANCION, "Más obras, si quieres", listOf(cancion("luz-luna-corta", Arrangement.MJ_QUINTAS, 84.0), cancion("tia-rhody", Arrangement.MJ_QUINTAS, 84.0),
                    cancion("granja", Arrangement.MJ_QUINTAS, 88.0))),
            )
            unit(25, "Las corcheas",
                "La corchea: dos notas por pulso. Contar «1 y 2 y».",
                L(listOf("Leer y contar corcheas", "Tocar corcheas regulares con las dos manos"),
                    "Cuenta «1 y 2 y 3 y 4 y» en voz alta: la nota del número cae en el pulso, la del «y» justo en medio. Empieza al 60 %: lo importante es que las corcheas sean iguales.",
                    "Toca la escala de cinco notas en corcheas con el metrónomo a 60, luego a 72 y a 84.",
                    "La corchea" to "Media negra: dos corcheas ocupan un pulso. Sola lleva una banderita; en grupos, se unen con una barra. Su silencio parece un 7.",
                    "Contar subdividiendo" to "Para tocar corcheas iguales hay que sentir el pulso dividido en dos. Contar «1 y 2 y» es la herramienta más útil que tendrás nunca para el ritmo.",
                    "La ligadura de prolongación" to "Una curva entre dos notas iguales y seguidas: se toca solo la primera y se mantiene lo que duran las dos juntas. " +
                        "La verás en la sonatina de Gurlitt, donde un Sol pasa por encima de la barra de compás. No la confundas con la de expresión, que une notas distintas.",
                ), 25,
                warmup(tec(25, 1, TechniqueType.ESTUDIO, "C", TechniqueHands.MD, 60.0, pattern = 6)),
                warmup(tec(25, 2, TechniqueType.ESTUDIO, "C", TechniqueHands.MI, 60.0, pattern = 6)),
                *lecturas(25, "posición de Do", listOf(ReadingHands.MD, ReadingHands.BORDON, ReadingHands.MI), DO_MD, DO_MI, R3, tempo = 63.0, focus = R.R_CORCHEAS).toTypedArray(),
                ear(ear(25, "Ritmos con corcheas", ritmo("h", "q", "e"), "Dos corcheas iguales en un pulso.")),
                stagedAs(ItemKind.METODO, obra(gurlittSonatina, 80.0, "C. Gurlitt: tu primera «sonatina», en posición de Do y con corcheas. $OCTAVA")),
                stagedAs(ItemKind.CANCION, cancion("cascabel", Arrangement.MJ_BAJO, 88.0)),
                vista(25, "posición de Do", ReadingHands.MD, DO_MD, DO_MI, R3),
                optional(ItemKind.METODO, "Más obras, si quieres", listOf(
                    cancion("martinillo", Arrangement.MJ_QUINTAS, 84.0, original = true, note = "Ahora con sus corcheas («suenan las campanas»)."),
                    cancion("bollos", Arrangement.MJ_BAJO, 84.0, original = true), cancion("himno-alegria-completo", Arrangement.MJ_BAJO, 88.0))),
            )
            unit(29, "Examen del bloque 2",
                "Técnica, dos obras, primera vista y oído.",
                L(listOf("Demostrar silencios, articulación, posición de Sol y corcheas"),
                    "Prepara las obras como para tocarlas en público: de principio a fin, a tempo, con los matices y la articulación. " +
                        "Prueba a aprender una de memoria: cuatro compases cada día, primero cada mano sola, y empezando un día por el final.",
                    null,
                    "Cómo es el examen" to "Técnica, dos obras a tu elección, una lectura a primera vista y oído.",
                ), 25,
                piece(ItemKind.TECNICA, tec(29, 1, TechniqueType.ESTUDIO, "G", TechniqueHands.MJ, 76.0, pattern = 6)),
                exam("Repertorio", listOf(obra(gurlittSonatina, 100.0), obra(czRec2, 92.0), obra(beyer38, 96.0),
                    cancion("cascabel", Arrangement.MJ_BAJO, 100.0), cancion("santos", Arrangement.MJ_BAJO, 100.0), cancion("largo", Arrangement.MJ_BAJO, 72.0)), 2,
                    "A tempo y sin pararte. Si puedes, una de memoria."),
                vista(29, "posición de Sol", ReadingHands.BORDON, SOL_MD, SOL_MI, R3),
                ear(ear(29, "Oído: mayor o menor", EarSpec(EarKind.CALIDAD, listOf("", "m"), 12, pass = 10), "Doce acordes; hay que acertar diez.")),
            )
        }

        // ================================================================== BLOQUE 3
        level(3, "Escalas, acordes y primeras obras", "Alteraciones, la escala y el paso del pulgar, la armadura, los acordes, el puntillo y el modo menor.", "Semanas 14-20") {
            unit(31, "Sostenidos, bemoles y becuadros",
                "Las teclas negras en la partitura y la posición de Re.",
                L(listOf("Leer sostenidos, bemoles y becuadros", "Tocar en posición de Re con el Fa sostenido"),
                    "Antes de tocar, busca todas las alteraciones y marca la tecla negra con la mirada. Recuerda: una alteración vale para todo el compás.",
                    "Toca la posición de Do y luego la de Re: escucha que la forma «suena» igual (mayor) gracias al Fa sostenido.",
                    "Alteraciones" to "El sostenido (♯) sube la nota un semitono: la tecla de al lado hacia la derecha, normalmente negra. El bemol (♭) la baja un semitono. " +
                        "El becuadro (♮) anula la alteración. Una alteración escrita delante de una nota vale hasta el final del compás; si está al principio, junto a la clave, vale para toda la pieza.",
                    "Semitono y tono" to "El semitono es la distancia más pequeña del piano: dos teclas pegadas (Mi-Fa, Si-Do, o una blanca y la negra de al lado). Un tono son dos semitonos.",
                    "El grado IV, de oído" to "Al reposo (I, Do) y la tensión (V, Sol) que ya distingues se suma el cuarto grado (IV): el acorde que empieza en Fa, la 4.ª nota de la escala " +
                        "de Do. No pide volver con tanta fuerza como el V: suena a alejarse de casa con calma. Los tres los tocarás en la unidad 3.4.",
                    "La posición de Re" to "Re, Mi, Fa♯, Sol, La: la misma forma de mano, con el dedo 3 en la tecla negra. Adelanta un poco la mano para que el 3 llegue cómodo. " +
                        "En las lecturas los sostenidos van escritos al principio, junto a la clave: valen para toda la pieza. El que está en el sitio del Fa es el tuyo (el otro, Do♯, no aparece).",
                ), 25,
                warmup(tec(31, 1, TechniqueType.CINCO_DEDOS, "D", TechniqueHands.MJ, 63.0)),
                warmup(tec(31, 2, TechniqueType.ESTUDIO, "D", TechniqueHands.MD, 66.0, pattern = 7)),
                *lecturas(31, "posición de Re", listOf(ReadingHands.MD, ReadingHands.BORDON, ReadingHands.ALTERNAS), RE_MD, RE_MI, R3, tempo = 66.0, fifths = 2).toTypedArray(),
                ear(ear(31, "Grados: I, IV o V", EarSpec(EarKind.GRADOS, listOf("I", "IV", "V"), 10, pass = 8), "Después de la cadencia: ¿reposo (I), alejamiento (IV) o tensión (V)?")),
                stagedAs(ItemKind.CANCION, cancion("paso-gato", Arrangement.MJ_BAJO, 72.0, note = "En posición de Do, con un bemol (el 3 en Mi♭), un sostenido (el 4 en Fa♯) y un becuadro: búscalos antes de tocar.")),
                stagedAs(ItemKind.CANCION, cancion("corderito", Arrangement.MJ_BAJO, 84.0, transpose = 2, note = "En posición de Re: el 3 de la derecha cae en Fa♯, escrito junto a la clave.")),
                vista(31, "posición de Re", ReadingHands.MD, RE_MD, RE_MI, R2, fifths = 2),
                optional(ItemKind.METODO, "Más obras, si quieres", listOf(
                    rep("pop-frere-jacques", "Frère Jacques (Martinillo)", "Canción popular francesa", "Frère Jacques", 96.0),
                    cancion("juanito", Arrangement.MJ_BAJO, 88.0, transpose = 2))),
            )
            unit(32, "El paso del pulgar: la escala de Do",
                "Salir de la posición fija: la escala de una octava con el paso del pulgar.",
                L(listOf("Tocar la escala de Do de una octava con cada mano", "Leer melodías de más de cinco notas"),
                    "El paso del pulgar se prepara: mientras tocas el 3, el pulgar ya viaja por debajo de la mano hacia su tecla. El codo acompaña, sin girar la muñeca. " +
                        "Despacio y escuchando que no haya «golpe» en el pulgar.",
                    "Toca la escala de Do con los ojos cerrados, primero la derecha y luego la izquierda.",
                    "La escala" to "Ocho notas seguidas de Do a Do. Para tocarlas con cinco dedos, la mano se «traslada» en mitad de la escala sin cortar el sonido: el paso del pulgar.",
                    "Digitación de Do mayor" to "Derecha, subiendo: 1-2-3, pasa el 1 a Fa, 1-2-3-4-5. Bajando: 5-4-3-2-1, el 3 cruza por encima a Mi, 3-2-1. " +
                        "Izquierda, subiendo: 5-4-3-2-1, el 3 cruza a La, 3-2-1. Bajando al revés.",
                ), 25,
                warmup(tec(32, 1, TechniqueType.ESCALA, "C", TechniqueHands.MD, 60.0)),
                warmup(tec(32, 2, TechniqueType.ESCALA, "C", TechniqueHands.MI, 60.0)),
                *lecturas(32, "escala de Do", listOf(ReadingHands.MD, ReadingHands.BORDON, ReadingHands.BLANCAS), DO_OCT, DO_MI, R3, tempo = 66.0).toTypedArray(),
                ear(ear(32, "Ritmos de dos compases", ritmo("h", "q", "e", "rq", bars = 2), "Dos compases seguidos: escucha entero antes de repetir.")),
                stagedAs(ItemKind.METODO, obra(czRec3, 84.0, "Czerny: notas largas y dos notas a la vez en la derecha. $OCTAVAS")),
                stagedAs(ItemKind.METODO, rep("pop-carnaval-venecia", "El carnaval de Venecia", "Melodía popular italiana", "Carnival of Venice", 84.0,
                    "Solo la derecha, en 3/4: abarca la octava entera de Do a Do. Empieza con notas sueltas antes del primer compás completo (es una anacrusa, la verás en la unidad 3.5): cuenta el compás entero y entra en su sitio.")),
                vista(32, "escala de Do", ReadingHands.MD, DO_OCT, DO_MI, R2),
                optional(ItemKind.METODO, "Más obras, si quieres", listOf(
                    rep("pop-sakura", "Sakura", "Canción popular japonesa", "Sakura sakura", 76.0),
                    rep("pop-avignon", "Sobre el puente de Aviñón", "Canción popular francesa", "Sur le pont d'Avignon", 88.0), cancion("patitos", Arrangement.MJ_BAJO, 84.0))),
            )
            unit(33, "La escala mayor y la armadura",
                "Tonos y semitonos de la escala mayor; Sol mayor y Fa mayor; transportar.",
                L(listOf("Construir una escala mayor (T-T-S-T-T-T-S)", "Leer la armadura de Sol y de Fa mayor", "Tocar una pieza en otra tonalidad"),
                    "Antes de tocar mira la armadura y di en voz alta qué notas cambian. Toca las escalas despacio, comprobando que suenan «igual» que la de Do.",
                    "Toca «Estrellita» en Do y luego en Fa, buscando tú las notas.",
                    "La receta de la escala mayor" to "Tono, tono, semitono, tono, tono, tono, semitono. En Do sale con teclas blancas. Si empiezas en Sol, para cumplir la receta " +
                        "el Fa tiene que ser sostenido; si empiezas en Fa, el Si tiene que ser bemol.",
                    "La armadura" to "En lugar de escribir el ♯ o el ♭ cada vez, se escriben una sola vez al principio de cada pentagrama: es la armadura. Vale para toda la pieza y en todas las octavas. " +
                        "Un sostenido (Fa♯): Sol mayor. Un bemol (Si♭): Fa mayor.",
                    "Transportar" to "Tocar la misma música empezando en otra nota. Con la receta de la escala mayor, cualquier melodía suena igual en cualquier tonalidad.",
                ), 25,
                warmup(tec(33, 1, TechniqueType.ESCALA, "G", TechniqueHands.MD, 60.0)),
                warmup(tec(33, 2, TechniqueType.ESCALA, "F", TechniqueHands.MD, 60.0)),
                *lecturas(33, "posición de Fa", listOf(ReadingHands.MD, ReadingHands.BORDON, ReadingHands.QUINTAS), FA_MD, FA_MI, R3, tempo = 66.0, fifths = -1).toTypedArray(),
                ear(ear(33, "Repetir melodías (escala de Do)", EarSpec(EarKind.MELODIA, DO_OCT, 8, 4, 72.0, 6), "Cuatro notas de la escala de Do.")),
                stagedAs(ItemKind.CANCION, cancion("estrellita", Arrangement.MJ_BAJO, 88.0, transpose = 5, note = "En Fa mayor: atención al Si♭.")),
                stagedAs(ItemKind.CLASICA, obra(cd.lmBurlesca, 84.0, "En Sol mayor. L. Mozart, padre de Wolfgang: del cuaderno con el que enseñó a sus hijos.")),
                vista(33, "posición de Sol", ReadingHands.BORDON, SOL_MD, SOL_MI, R3, fifths = 1),
                optional(ItemKind.CANCION, "Más obras, si quieres", listOf(cancion("himno-alegria", Arrangement.MJ_BAJO, 88.0, transpose = 7), cancion("aura-lee", Arrangement.MJ_QUINTAS, 76.0),
                    sinPedal(rep("gurlitt-82-b", "Pequeña pieza en 3/4 (Primeros pasos Op. 82)", "C. Gurlitt", "Gurlitt Die ersten Schritte Op.82", 120.0)),
                    rep("pop-himno-alegria", "Himno de la alegría", "L. van Beethoven (melodía)", "Ode an die Freude", 84.0, "En Sol mayor, solo la derecha."))),
            )
            unit(34, "Los acordes: I, IV y V",
                "Las tríadas y los tres acordes principales: acompañar una melodía.",
                L(listOf("Construir tríadas mayores y menores", "Tocar I-IV-I-V-I en Do", "Acompañar con bajo y acorde"),
                    "Toca primero los acordes de la izquierda solos, enlazándolos con la nota común (la que no se mueve). Después, juntas despacio.",
                    "Pon acordes de Do, Fa y Sol a una canción que sepas, eligiendo de oído cuál suena mejor en cada compás.",
                    "La tríada" to "Tres notas por terceras: fundamental, tercera y quinta. Do-Mi-Sol es el acorde de Do mayor. Si la tercera está un semitono más baja (Do-Mi♭-Sol), es menor.",
                    "I, IV y V" to "En Do mayor, los acordes construidos sobre la 1.ª, 4.ª y 5.ª nota (Do, Fa, Sol) son los principales. El I es el reposo, el IV se aleja y el V crea tensión que pide volver al I. " +
                        "Con ellos se armoniza casi cualquier melodía sencilla.",
                    "El grado vi" to "Sobre la 6.ª nota de la escala, La, sale un acorde menor: La-Do-Mi. Es el sexto grado (vi), y se escribe en minúscula porque es menor. Comparte " +
                        "dos notas con el primero, por eso se confunden: el sexto suena más triste. En esta unidad solo tienes que reconocerlo de oído.",
                    "Enlazar acordes" to "En lugar de saltar, los pianistas usan la posición más cercana (inversión): Do-Mi-Sol → Do-Fa-La → Si-Re-Sol. La mano apenas se mueve.",
                    "Un primer contacto con el pedal" to "El pedal de la derecha levanta los apagadores: lo que toques sigue sonando aunque sueltes las teclas. Con el talón en el suelo, " +
                        "toca un acorde, pisa, suelta las manos y escucha; antes del acorde siguiente, levanta el pie. Pruébalo con I-IV-V-I: si los acordes se mezclan, has levantado tarde. " +
                        "De momento es para escuchar: las obras de este curso se tocan sin pedal.",
                ), 25,
                warmup(tec(34, 1, TechniqueType.ACORDES, "C", TechniqueHands.MJ, 60.0)),
                warmup(tec(34, 2, TechniqueType.ARPEGIO, "C", TechniqueHands.MD, 60.0)),
                *lecturas(34, "escala de Do", listOf(ReadingHands.BLANCAS, ReadingHands.QUINTAS, ReadingHands.MELODIA_MI), DO_OCT, DO_MI, R3, tempo = 69.0, leap = 3).toTypedArray(),
                ear(ear(34, "Grados: I, IV, V o vi", EarSpec(EarKind.GRADOS, listOf("I", "IV", "V", "vi"), 10, pass = 8), "Aparece el vi (La menor).")),
                stagedAs(ItemKind.CANCION, cancion("himno-alegria-completo", Arrangement.MJ_ACORDES, 88.0)),
                stagedAs(ItemKind.CLASICA, obra(cd.diabLandler, 96.0, "A. Diabelli: un ländler, la danza campesina que dio origen al vals.")),
                vista(34, "escala de Do", ReadingHands.BLANCAS, DO_OCT, DO_MI, R3),
                optional(ItemKind.CANCION, "Más obras, si quieres", listOf(cancion("juanito", Arrangement.MJ_ACORDES, 88.0), cancion("patitos", Arrangement.MJ_ACORDES, 88.0),
                    cancion("santos", Arrangement.MJ_ACORDES, 92.0), obra(cd.streabbogVals, 96.0, "L. Streabbog: un vals de verdad, con la izquierda en acordes."),
                    obra(cd.cz139n2, 76.0, "Czerny, Op. 139: melodía sobre acordes tenidos."),
                    rep("pop-can-can", "Can-can", "J. Offenbach (Orfeo en los infiernos)", "Offenbach Orphée aux enfers galop", 84.0),
                    rep("telemann-gavota", "Gavota", "G. Ph. Telemann", "Telemann Gavotte", 80.0, "Una danza barroca de ocho compases."))),
            )
            unit(35, "La negra con puntillo y la anacrusa",
                "El ritmo con puntillo y las piezas que empiezan antes del primer tiempo.",
                L(listOf("Contar y tocar negra con puntillo + corchea", "Empezar una pieza en anacrusa"),
                    "Cuenta «1 y 2 y»: la negra con puntillo dura «1 y 2», la corchea cae en el «y» del 2. Da palmas al ritmo antes de tocar.",
                    "El Himno de la alegría que tocaste estaba simplificado: donde había dos negras, el original lleva negra con puntillo y corchea. Tócalo ahora con su ritmo verdadero (está en las opcionales).",
                    "Negra con puntillo" to "Negra (1) + puntillo (½) = 1 pulso y medio. Casi siempre va seguida de una corchea que completa los dos pulsos: es el ritmo «largo-corto» del Himno de la alegría.",
                    "La anacrusa" to "Muchas melodías empiezan con una o varias notas antes del primer tiempo fuerte, como quien toma impulso. " +
                        "Hay que contar el compás completo y entrar en su sitio; el último compás de la pieza suele completar lo que le faltaba al primero.",
                ), 25,
                warmup(tec(35, 1, TechniqueType.ESTUDIO, "C", TechniqueHands.MJ, 66.0, pattern = 5)),
                warmup(tec(35, 2, TechniqueType.ESCALA, "C", TechniqueHands.MJ, 60.0)),
                *lecturas(35, "escala de Do", listOf(ReadingHands.MD, ReadingHands.BLANCAS, ReadingHands.BORDON), DO_OCT, DO_MI, R4, tempo = 69.0, leap = 3, focus = R.R_PUNTILLO).toTypedArray(),
                ear(ear(35, "Ritmos con puntillo", ritmo("h", "q", "q.", "e", bars = 2), "Largo-corto: negra con puntillo y corchea.")),
                stagedAs(ItemKind.CANCION, cancion("puente-londres", Arrangement.MJ_QUINTAS, 92.0)),
                stagedAs(ItemKind.METODO, rep("pop-oh-susana", "Oh, Susana", "S. Foster", "Oh! Susanna Foster", 84.0, "En Re mayor, a dos manos: empieza en anacrusa y está llena de puntillos.")),
                vista(35, "escala de Do", ReadingHands.MD, DO_OCT, DO_MI, R4),
                optional(ItemKind.METODO, "Más obras, si quieres", listOf(cancion("himno-alegria-completo", Arrangement.MJ_ACORDES, 92.0, original = true),
                    obra(cd.duv3, 84.0, "J.-B. Duvernoy: un estudio con la izquierda en corcheas."), cancion("santos", Arrangement.MJ_ACORDES, 96.0),
                    rep("pop-joshua", "Joshua fought the battle of Jericho", "Espiritual afroamericano", "Joshua fit the battle of Jericho", 88.0), obra(cd.bfc1, 80.0, "B. Bartók, Para niños: las dos manos en movimiento paralelo."))),
            )
            unit(36, "El modo menor",
                "La menor: la escala menor, su sonido y su relación con Do mayor.",
                L(listOf("Tocar en posición de La menor", "Reconocer de oído mayor y menor", "Tocar la escala de La menor armónica"),
                    "Toca la posición de Do y la de La menor seguidas y escucha el cambio de color. En la escala armónica, prepara el Sol♯: es la nota que da el carácter.",
                    "Toca una lectura en Do mayor y luego la misma empezando en La (sin alteraciones): escucha cómo se vuelve melancólica.",
                    "Mayor y menor" to "La diferencia está en la tercera: en el acorde menor la nota del medio está un semitono más baja. La menor = La-Do-Mi.",
                    "El relativo menor" to "La menor usa las mismas teclas blancas que Do mayor y no tiene armadura: son tonalidades relativas. " +
                        "Para saber si una pieza sin armadura está en Do o en La menor, mira la nota final y si aparece el Sol♯.",
                    "La menor armónica" to "La escala de La menor con el Sol subido a Sol♯. Ese Sol♯ hace que el acorde de Mi (V) pida resolver en La: es el sonido típico de la música en menor.",
                ), 25,
                warmup(tec(36, 1, TechniqueType.CINCO_DEDOS, "Am", TechniqueHands.MJ, 60.0)),
                warmup(tec(36, 2, TechniqueType.ESCALA, "Am", TechniqueHands.MD, 60.0)),
                *lecturas(36, "posición de La menor", listOf(ReadingHands.MD, ReadingHands.BORDON, ReadingHands.ALTERNAS), LA_MD, LA_MI, R4, tempo = 66.0, minor = true).toTypedArray(),
                ear(ear(36, "¿Mayor o menor? (2)", EarSpec(EarKind.CALIDAD, listOf("", "m"), 12, pass = 10), "Doce acordes; hay que acertar diez.")),
                stagedAs(ItemKind.CANCION, cancion("korobeiniki", Arrangement.MJ_BAJO, 88.0, note = "Canción popular rusa en La menor.")),
                stagedAs(ItemKind.CANCION, cancion("greensleeves", Arrangement.MJ_ACORDES, 88.0, note = "Melodía inglesa del siglo XVI, en 3/4 y en La menor: bajo y dos acordes en la izquierda.")),
                vista(36, "posición de La menor", ReadingHands.BORDON, LA_MD, LA_MI, R3, minor = true),
                optional(ItemKind.CANCION, "Más obras, si quieres", listOf(cancion("marinero", Arrangement.MJ_BAJO, 96.0),
                    obra(sinPedal(cd.bfc2), 66.0, "B. Bartók, Para niños: una canción popular húngara armonizada por Bartók."),
                    obra(cd.lmMinueto, 84.0, "L. Mozart: un minueto en Fa mayor. Un paso más: lo trabajarás también en 1.º."))),
            )
            unit(39, "Examen final de Iniciación",
                "Técnica, dos obras, primera vista y oído: el nivel para empezar 1.º de Enseñanzas Básicas.",
                L(listOf("Demostrar todo lo del curso"),
                    "Elige dos obras de estilos distintos y prepáralas como para una audición: una de memoria si puedes, con matices, articulación y a tempo.",
                    "Después del examen: sigue con 1.º de Enseñanzas Básicas en el Programa (y pronto en la Escuela).",
                    "Cómo es el examen" to "Una escala, dos obras de repertorio, una lectura a primera vista y una prueba de oído. Al aprobarlo terminas la Iniciación.",
                ), 25,
                piece(ItemKind.TECNICA, tec(39, 1, TechniqueType.ESCALA, "C", TechniqueHands.MJ, 72.0)),
                exam("Repertorio final", listOf(obra(czRec3, 100.0), obra(cd.lmBurlesca, 100.0), obra(cd.diabLandler, 112.0), obra(cd.streabbogVals, 120.0),
                    sinPedal(rep("gurlitt-82-b", "Pequeña pieza en 3/4 (Primeros pasos Op. 82)", "C. Gurlitt", "Gurlitt Die ersten Schritte Op.82", 144.0)),
                    cancion("korobeiniki", Arrangement.MJ_BAJO, 104.0), obra(cd.wolfMinueto, 88.0, "Un reto: el minueto del cuaderno de Wolfgang Mozart.")), 2,
                    "Dos obras de estilos distintos, a tempo."),
                vista(39, "escala de Do", ReadingHands.BLANCAS, DO_OCT, DO_MI, R4),
                ear(ear(39, "Oído: grados de Do mayor", EarSpec(EarKind.GRADOS, listOf("I", "IV", "V", "vi"), 10, pass = 8), "Diez preguntas.")),
            )
        }
    }
}
