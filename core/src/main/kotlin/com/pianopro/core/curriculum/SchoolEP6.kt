package com.pianopro.core.curriculum

import com.pianopro.core.curriculum.SchoolKit.Companion.degrees
import com.pianopro.core.curriculum.SchoolKit.Companion.interval
import com.pianopro.core.curriculum.SchoolKit.Companion.melody
import com.pianopro.core.curriculum.SchoolKit.Companion.quality
import com.pianopro.core.curriculum.SchoolKit.Companion.rhythm
import com.pianopro.core.notation.ReadingHands.ALTERNAS
import com.pianopro.core.notation.ReadingHands.BLANCAS
import com.pianopro.core.notation.ReadingHands.BORDON
import com.pianopro.core.notation.ReadingHands.MD
import com.pianopro.core.notation.ReadingHands.MELODIA_MI
import com.pianopro.core.notation.ReadingHands.MI
import com.pianopro.core.notation.ReadingHands.QUINTAS
import com.pianopro.core.technique.TechniqueHands.MD as TMD
import com.pianopro.core.technique.TechniqueHands.MJ as TMJ
import com.pianopro.core.technique.TechniqueType.ARPEGIO
import com.pianopro.core.technique.TechniqueType.ARPEGIO_7
import com.pianopro.core.technique.TechniqueType.ARPEGIO_DIS7
import com.pianopro.core.technique.TechniqueType.CROMATICA
import com.pianopro.core.technique.TechniqueType.ESCALA
import com.pianopro.core.technique.TechniqueType.ESCALA_DECIMAS
import com.pianopro.core.technique.TechniqueType.ESCALA_OCTAVAS
import com.pianopro.core.technique.TechniqueType.ESCALA_TERCERAS

/**
 * Escuela PianoPRO · 6.º de Enseñanzas Profesionales.
 * Dos horas de estudio diario y el programa de la prueba de acceso a las Enseñanzas Superiores. Estudios de Chopin (Op. 10 n.º 1, 4, 5, 8, 11 y 12, Op. 25 n.º 1 y 12)
 * y Liszt; la Toccata en Fa♯ menor y preludios y fugas de Bach; la Tempestad y la Appassionata de Beethoven, Mozart; la Balada n.º 1 de Chopin;
 * Rondeña y Lavapiés de Iberia; la Sonatina de Ravel, Debussy y los Preludios Op. 23 de Rachmaninov.
 */
object SchoolEP6 {
    const val ID = "ep6"
    private val k = SchoolKit(ID, "6.º de Enseñanzas Profesionales")
    private const val MIN = 120
    private const val BACH = "J. S. Bach"
    private const val WTC = "El clave bien temperado I"
    private const val WTC2 = "El clave bien temperado II"
    private const val LVB = "L. van Beethoven"
    private const val RACH = "S. Rachmaninov"

    val course: UnitCourse by lazy {
        val b = UnitBuilder(ID)
        b.build()
        UnitCourse(
            ID, "Escuela PianoPRO · 6.º de Enseñanzas Profesionales",
            "Sexto curso de grado medio: la Tempestad, la Balada en Sol menor, Iberia y la prueba de acceso al Superior",
            "El último curso de las Enseñanzas Profesionales, con dos horas de estudio al día, dedicado a preparar la prueba de acceso al Grado Superior. " +
                "Tres trimestres de tres unidades (unas tres semanas cada una) y un examen al final de cada trimestre; el último es un simulacro de la prueba. " +
                "Técnica: todas las escalas y arpegios a 144, octavas, terceras dobles y décimas. Repertorio: Estudios de Chopin (Op. 10 n.º 1, 4, 5, 8, 11 y 12, Op. 25 n.º 1 y 12) " +
                "y Murmullos del bosque de Liszt; la Toccata en Fa♯ menor y preludios y fugas de los dos libros de Bach; la Tempestad completa, la Appassionata (II y III) " +
                "de Beethoven y la KV 310 de Mozart; la Balada n.º 1 de Chopin, un nocturno y el final de la Sonata n.º 2; " +
                "Rondeña y Lavapiés de Iberia; la Sonatina de Ravel, Debussy y los Preludios Op. 23 de Rachmaninov.",
            "Para quien ha superado 5.º de Enseñanzas Profesionales.",
            "Lecturas originales de PianoPRO; partituras de Mutopia (dominio público, con PDF) y transcripciones del conjunto PDMX (CC0 / dominio público).",
            dailyMinutes = MIN,
            levels = b.levels.toList(),
        )
    }

    private fun UnitBuilder.build() = with(k) {
        fun pd(file: String, title: String, composer: String, tempo: Double, note: String? = null) = rep(file, title, composer, "$composer $title", tempo, note)
        // Estudios
        val op101 = mut(914, "Estudio Op. 10 n.º 1 en Do mayor", "F. Chopin", 176.0,
            "F. Chopin: arpegios gigantescos de la derecha (una décima o más) sobre octavas en la izquierda. La mano se abre y se cierra con la muñeca, nunca estirándose de forma rígida.")
        val op104 = pd("chopin-10-04", "Estudio Op. 10 n.º 4 en Do♯ menor", "F. Chopin", 176.0,
            "F. Chopin: un torbellino de semicorcheas que pasa de una mano a otra. Velocidad, claridad y mucha energía sin perder el control.")
        val op1011 = pd("chopin-10-11", "Estudio Op. 10 n.º 11 en Mi♭ mayor", "F. Chopin", 52.0,
            "F. Chopin: acordes arpegiados muy amplios en las dos manos, como un arpa. La melodía, en la nota más aguda de cada arpegio.")
        val op2512 = pd("chopin-25-12", "Estudio Op. 25 n.º 12 en Do menor («Océano»)", "F. Chopin", 160.0,
            "F. Chopin: olas de arpegios en las dos manos y una melodía heroica en las notas más fuertes. El último estudio de Chopin: resistencia y sonido.")
        val op105 = mut(926, "Estudio Op. 10 n.º 5 en Sol♭ mayor («Teclas negras»)", "F. Chopin", 116.0,
            "F. Chopin: la derecha toca solo teclas negras, en tresillos rapidísimos y brillantes. La mano, ligera y cerca de las teclas; la izquierda, con humor.")
        val op108 = pd("chopin-10-08", "Estudio Op. 10 n.º 8 en Fa mayor", "F. Chopin", 144.0,
            "F. Chopin: arpegios amplios de la derecha que suben y bajan por todo el teclado mientras la izquierda canta. Brillante, nunca duro.")
        val op1012 = mut(743, "Estudio Op. 10 n.º 12 en Do menor («Revolucionario»)", "F. Chopin", 160.0,
            "F. Chopin: escrito en 1831, al conocer la caída de Varsovia ante los rusos. La izquierda en escalas y arpegios furiosos; la derecha, en octavas y acordes heroicos.")
        val op251 = mut(489, "Estudio Op. 25 n.º 1 en La♭ mayor («Arpa eólica»)", "F. Chopin", 104.0,
            "F. Chopin: arpegios amplios y suaves en las dos manos, como un arpa movida por el viento. La melodía, en el quinto dedo, por encima de todo.")
        val waldes = pd("liszt-waldesrauschen", "Murmullos del bosque (Waldesrauschen), S. 145 n.º 1", "F. Liszt", 120.0,
            "F. Liszt: un estudio de concierto. El murmullo de las hojas en semicorcheas ligerísimas mientras la melodía pasa de una mano a otra.")
        // Barroco
        val p4 = mut(562, "$WTC: Preludio n.º 4 en Do♯ menor, BWV 849", BACH, 108.0,
            "J. S. Bach: un preludio lento y expresivo en 6/4, como un dúo de arias.")
        val f4 = mut(596, "$WTC: Fuga n.º 4 en Do♯ menor, BWV 849", BACH, 112.0,
            "J. S. Bach: una de las dos fugas a cinco voces del libro, con tres sujetos. Grandiosa y severa: el sujeto, de cuatro notas, forma una cruz en la partitura.")
        val p1ii = mut(2223, "$WTC2: Preludio n.º 1 en Do mayor, BWV 870", BACH, 70.0)
        val f1ii = mut(209, "$WTC2: Fuga n.º 1 en Do mayor, BWV 870", BACH, 60.0)
        val toccata = mut(1814, "Toccata en Fa♯ menor, BWV 910", BACH, 60.0,
            "J. S. Bach: una obra de juventud en varias secciones: improvisación, adagio, fuga, recitativo y fuga final. Es la obra barroca más extensa del programa.")
        val p24 = mut(2049, "$WTC: Preludio n.º 24 en Si menor, BWV 869", BACH, 90.0)
        val p20 = mut(670, "$WTC: Preludio n.º 20 en La menor, BWV 865", BACH, 106.0)
        val p6ii = mut(974, "$WTC2: Preludio n.º 6 en Re menor, BWV 875", BACH, 120.0)
        // Clásico
        val temp1 = mut(1509, "Sonata Op. 31 n.º 2 en Re menor «La Tempestad» (I. Largo – Allegro)", LVB, 40.0,
            "L. van Beethoven: un arpegio lento (Largo) y una respuesta agitada (Allegro). En la reexposición, el arpegio se convierte en dos recitativos con pedal, como una voz desde lejos.")
        val temp2 = mut(1510, "Sonata Op. 31 n.º 2 «La Tempestad» (II. Adagio)", LVB, 40.0)
        val temp3 = pd("beethoven-tempestad-3", "Sonata Op. 31 n.º 2 «La Tempestad» (III. Allegretto)", LVB, 103.0,
            "L. van Beethoven: un movimiento perpetuo en semicorcheas, inspirado (según Czerny) por un caballo que pasaba al galope bajo la ventana de Beethoven.")
        val app2 = mut(288, "Sonata Op. 57 «Appassionata» (II. Andante con moto)", LVB, 60.0,
            "L. van Beethoven: un tema coral en Re♭ con tres variaciones que aceleran el movimiento, y que se interrumpe en un acorde disminuido que lleva al final.")
        val app3 = mut(937, "Sonata Op. 57 «Appassionata» (III. Allegro ma non troppo – Presto)", LVB, 134.0,
            "L. van Beethoven: uno de los finales más tempestuosos de Beethoven. Resistencia, semicorcheas continuas y una coda Presto vertiginosa.")
        val rondo = mut(498, "Rondó a capriccio Op. 129 «La rabia por el centavo perdido»", LVB, 144.0,
            "L. van Beethoven: una obra llena de humor, publicada tras su muerte. El título (no suyo) cuenta una rabieta por una moneda perdida.")
        val luna3 = pd("beethoven-claro-luna-3", "Sonata Op. 27 n.º 2 «Claro de luna» (III. Presto agitato)", LVB, 187.0,
            "L. van Beethoven: el final tempestuoso del Claro de luna. Arpegios que suben hasta dos acordes sforzando, a toda velocidad.")
        val pat1 = mut(299, "Sonata Op. 13 «Patética» (I. Grave – Allegro di molto e con brio)", LVB, 33.0)
        val pat2 = mut(295, "Sonata Op. 13 «Patética» (II. Adagio cantabile)", LVB, 36.0)
        val pat3 = mut(296, "Sonata Op. 13 «Patética» (III. Rondó: Allegro)", LVB, 216.0)
        val k457i = mut(356, "Sonata en Do menor, KV 457 (I. Molto allegro)", "W. A. Mozart", 168.0)
        val k457ii = mut(357, "Sonata en Do menor, KV 457 (II. Adagio)", "W. A. Mozart", 34.0)
        val k457iii = mut(358, "Sonata en Do menor, KV 457 (III. Molto allegro – Agitato)", "W. A. Mozart", 132.0)
        val k310 = pd("mozart-k310-1", "Sonata en La menor, KV 310 (I. Allegro maestoso)", "W. A. Mozart", 116.0,
            "W. A. Mozart: escrita en París en 1778, el año en que murió su madre. Una de sus dos sonatas en menor, con acordes repetidos dramáticos.")
        // Romántico
        val balada1 = mut(1959, "Balada n.º 1 en Sol menor, Op. 23", "F. Chopin", 65.0,
            "F. Chopin: una gran narración sin palabras, inspirada quizá en los poemas de Mickiewicz. Dos temas que se transforman y una coda vertiginosa en Presto con fuoco.")
        val balada4 = mut(422, "Balada n.º 4 en Fa menor, Op. 52", "F. Chopin", 60.0)
        val vals18 = pd("chopin-vals-18", "Gran vals brillante Op. 18 en Mi♭ mayor", "F. Chopin", 220.0)
        val noct272 = mut(486, "Nocturno Op. 27 n.º 2 en Re♭ mayor", "F. Chopin", 52.0,
            "F. Chopin: un dúo de amor en terceras y sextas sobre arpegios amplios. Uno de los nocturnos más difíciles por el control del sonido.")
        val sonata2 = mut(1727, "Sonata n.º 2 en Si♭ menor, Op. 35 (IV. Finale: Presto)", "F. Chopin", 224.0,
            "F. Chopin: el final más enigmático del romanticismo: un minuto y medio de tresillos al unísono, sotto voce, sin melodía ni armonía clara. «El viento sobre las tumbas».")
        // Española y moderna
        val rondena = rep("albeniz-rondena", "Rondeña (Iberia, cuaderno II)", "I. Albéniz", "Albéniz Iberia Rondeña", 173.0,
            "I. Albéniz: la rondeña es un cante de Ronda. Alterna compases de 6/8 y 3/4 (la hemiola de la guitarra flamenca) con una copla lenta en el centro.")
        val lavapies = pd("albeniz-lavapies", "Lavapiés (Iberia, cuaderno III)", "I. Albéniz", 96.0,
            "I. Albéniz: el barrio madrileño de Lavapiés en día de fiesta, con organillos y chulapos. Una de las piezas más difíciles de Iberia: acordes llenos de notas, saltos y ritmo de habanera.")
        val sonatina = pd("ravel-sonatina", "Sonatina", "M. Ravel", 67.0,
            "M. Ravel: tres movimientos (Modéré, Mouvement de menuet, Animé) unidos por el mismo motivo de cuarta descendente. Claridad clásica con armonía moderna.")
        val plusQueLente = pd("debussy-plus-que-lente", "La plus que lente (vals)", "C. Debussy", 85.0,
            "C. Debussy: «más que lento»: una parodia cariñosa de los valses de café de París. Rubato exagerado, con elegancia.")
        val mazurkaDeb = pd("debussy-mazurka", "Mazurka", "C. Debussy", 120.0)
        val r232 = mut(1960, "Preludio en Si♭ mayor, Op. 23 n.º 2", RACH, 80.0,
            "S. Rachmaninov: la izquierda en arpegios amplísimos que recorren el teclado y la derecha en acordes y octavas de campanas. Muy brillante.")
        val r234 = mut(1993, "Preludio en Re mayor, Op. 23 n.º 4", RACH, 50.0,
            "S. Rachmaninov: un nocturno ruso. La melodía se pasa entre voces con arpegios suaves alrededor.")
        val r239 = mut(2052, "Preludio en Mi♭ menor, Op. 23 n.º 9", RACH, 90.0)
        val r236 = mut(1996, "Preludio en Mi♭ mayor, Op. 23 n.º 6", RACH, 72.0)
        val r2310 = mut(2058, "Preludio en Sol♭ mayor, Op. 23 n.º 10", RACH, 50.0)
        val r238 = mut(2057, "Preludio en La♭ mayor, Op. 23 n.º 8", RACH, 216.0)
        val r233 = mut(1990, "Preludio en Re menor, Op. 23 n.º 3", RACH, 66.0)
        val scriabin162 = mut(760, "Preludio Op. 16 n.º 2 en Sol♯ menor", "A. Scriabin", 80.0)
        val scriabin165 = mut(763, "Preludio Op. 16 n.º 5 en Fa♯ mayor", "A. Scriabin", 63.0)
        // ================================================================== PRIMER TRIMESTRE
        level(1, "Primer trimestre · La Tempestad, la Balada y Iberia", "La Op. 31 n.º 2 completa, la Balada n.º 1 y Rondeña.", "Semanas 1-12") {
            unidad(11, "La Tempestad",
                "El primer movimiento de la Op. 31 n.º 2 y una fuga a cinco voces.",
                L(listOf("Tocar los recitativos con pedal tal como los escribió Beethoven", "Una fuga a cinco voces con tres sujetos", "Arpegios de una décima con la mano abierta y flexible"),
                    "En el Op. 10 n.º 1, cada grupo de cuatro notas es una posición: la mano se abre con el impulso del brazo y se cierra en cuanto ha tocado. Estudia en bloques y muy lento, y para si notas tensión.",
                    "Lee La tempestad de Shakespeare (o un resumen): según Schindler, Beethoven le dijo que la leyera para entender esta sonata.",
                    "El último curso" to "6.º prepara la prueba de acceso al Grado Superior: un programa de concierto de unos 40 minutos, de memoria, con obras de estilos distintos y estudios.",
                    "Los recitativos" to "En la reexposición del primer movimiento, el arpegio inicial termina en un recitativo, como el de una ópera, con todo el pedal. Beethoven anuncia aquí el romanticismo.",
                ), MIN,
                listOf(tec(11, 1, ESCALA, "Dm", TMJ, 144.0, octaves = 4, value = 0.25), tec(11, 2, ARPEGIO, "C", TMJ, 126.0, octaves = 4, value = 0.25),
                    tec(11, 3, ESCALA_TERCERAS, "C", TMD, 88.0, octaves = 2)),
                rd("Dm", listOf(MD, QUINTAS, ALTERNAS), Rh.PS4 + Rh.S4 + Rh.SINC4, 100.0),
                ear(11, "Intervalos: todos (1)", interval("2m", "2M", "3m", "3M", "4J", "4A", "5J", "6m", "6M", "7m", "7M", "8J", rounds = 22, pass = 20)),
                op101,
                listOf(ItemKind.CLASICA to temp1, ItemKind.BARROCA to p4, ItemKind.BARROCA to f4),
                listOf(mazurkaDeb, p24),
            )
            unidad(12, "La Balada en Sol menor",
                "Chopin narrador y el Adagio de la Tempestad.",
                L(listOf("Construir una obra grande (casi diez minutos) con una dirección clara", "Una coda en Presto con fuoco controlada", "Un estudio de velocidad entre las dos manos"),
                    "La Balada es una historia: marca en la partitura dónde aparece cada tema y cómo se transforma. Estudia la coda aparte desde el primer día, despacio y por fragmentos, porque es lo más difícil.",
                    "Escribe en una frase lo que cuenta cada sección de la Balada, como si fuera el guion de una película.",
                    "Las Baladas de Chopin" to "Cuatro baladas (1831-1842), un género que inventó Chopin para el piano: grandes formas narrativas, libres, que combinan sonata y variación.",
                    "El Adagio de la Tempestad" to "Un movimiento sereno con redobles de timbal en la izquierda, como una pausa en medio de la tormenta.",
                ), MIN,
                listOf(tec(12, 1, ESCALA, "Gm", TMJ, 144.0, octaves = 4, value = 0.25), tec(12, 2, ARPEGIO_DIS7, "Gm", TMJ, 126.0, octaves = 4, value = 0.5),
                    tec(12, 3, ESCALA_OCTAVAS, "Gm", TMJ, 116.0, octaves = 2, value = 0.5)),
                rd("Gm", listOf(BLANCAS, BORDON, MELODIA_MI), Rh.P4 + Rh.S4 + Rh.PS4, 96.0),
                ear(12, "Acordes: todos", quality("", "m", "7", "maj7", "m7", "dim", "dim7", "aug", rounds = 22, pass = 20)),
                op104,
                listOf(ItemKind.ROMANTICA to balada1, ItemKind.CLASICA to temp2),
                listOf(r236, balada4),
            )
            unidad(13, "Iberia: Rondeña",
                "La hemiola flamenca y el final de la Tempestad.",
                L(listOf("Alternar 6/8 y 3/4 con naturalidad (la hemiola)", "Un movimiento perpetuo en semicorcheas, igual y musical", "Un estudio de concierto de Liszt"),
                    "Para la hemiola de la Rondeña, cuenta en corcheas: 1-2-3 4-5-6 (6/8) y 1-2 3-4 5-6 (3/4). Marca las palmas como un guitarrista flamenco antes de tocar.",
                    "Toca solo el ritmo de la Rondeña con palmas y un amigo con la otra mano: uno en 6/8 y otro en 3/4.",
                    "La rondeña" to "Un fandango de la serranía de Ronda (Málaga). Albéniz la convierte en una pieza de concierto con una copla central lenta y muy flamenca.",
                    "Murmullos del bosque" to "Liszt compuso dos Estudios de concierto en 1862: Murmullos del bosque y Danza de los gnomos. Son poemas de la naturaleza, no ejercicios.",
                ), MIN,
                listOf(tec(13, 1, ESCALA, "Db", TMJ, 144.0, octaves = 4, value = 0.25), tec(13, 2, ARPEGIO_7, "Ab", TMJ, 126.0, octaves = 4, value = 0.25),
                    tec(13, 3, ESCALA_DECIMAS, "D", TMJ, 116.0, octaves = 2, value = 0.5)),
                rd("D", listOf(QUINTAS, MI, ALTERNAS), Rh.P3 + Rh.S3, 96.0, beats = 3),
                ear(13, "Ritmos con semicorcheas y puntillos", rhythm("e", "q", "s", "e.", "q.", "h", bars = 2, tempo = 96.0)),
                waldes,
                listOf(ItemKind.ESPANOLA to rondena, ItemKind.CLASICA to temp3),
                listOf(scriabin162, r233),
            )
            examen(19, "Examen del primer trimestre",
                "Técnica, un estudio, dos obras, primera vista y oído.",
                L(listOf("Demostrar lo trabajado en el trimestre"),
                    "Ensaya el programa a primera hora de la mañana, sin calentar mucho: en las pruebas a veces se toca sin tiempo de preparación.",
                    null,
                    "Cómo es el examen" to "Escalas, arpegios, octavas, terceras y décimas, un estudio, dos obras (de memoria), primera vista y oído.",
                ), MIN,
                listOf(tec(19, 1, ESCALA, "Db", TMJ, 152.0, octaves = 4, value = 0.25), tec(19, 2, ESCALA_TERCERAS, "C", TMD, 92.0, octaves = 2)),
                listOf(op101, op104, waldes),
                listOf(temp1, p4, f4, balada1, temp2, rondena, temp3),
                rd("Gm", listOf(BLANCAS), Rh.P4, 92.0),
                ear(19, "Oído: intervalos", interval("2m", "2M", "3m", "3M", "4J", "4A", "5J", "6m", "6M", "7m", "7M", "8J", rounds = 22, pass = 20)),
            )
        }
        // ================================================================== SEGUNDO TRIMESTRE
        level(2, "Segundo trimestre · La Appassionata, Ravel y Rachmaninov", "Beethoven heroico, la Sonatina, un preludio y fuga y los Preludios Op. 23.", "Semanas 13-24") {
            unidad(21, "La Appassionata",
                "Variaciones y un final tempestuoso.",
                L(listOf("Unas variaciones que aceleran sin perder el pulso", "Resistencia física en un final de diez minutos", "El último estudio de Chopin, «Océano»"),
                    "Para la resistencia, estudia el final de la Appassionata por secciones a tempo con descansos, y una vez por semana entero. La relajación entre los acentos es lo que permite llegar al final.",
                    "Toca el tema del Andante como un coral para cuatro voces (cuatro cantantes): cada voz con su línea.",
                    "La Appassionata" to "Beethoven la escribió en 1804-1805, durante su época heroica (Eroica, Quinta Sinfonía). Él mismo la consideraba su sonata más importante hasta la Op. 106.",
                    "«Océano»" to "El Op. 25 n.º 12 en Do menor es el último estudio del Op. 25: arpegios como olas en las dos manos durante toda la obra.",
                ), MIN,
                listOf(tec(21, 1, ESCALA, "Fm", TMJ, 144.0, octaves = 4, value = 0.25), tec(21, 2, ARPEGIO, "Fm", TMJ, 132.0, octaves = 4, value = 0.25),
                    tec(21, 3, CROMATICA, "C", TMJ, 144.0, octaves = 4, value = 0.25)),
                rd("Fm", listOf(MD, MELODIA_MI, BLANCAS), Rh.PS4 + Rh.S4 + Rh.SINC4, 100.0),
                ear(21, "Melodías de doce notas en menor", melody(k.scale("Fm", 4, 8), 12)),
                op2512,
                listOf(ItemKind.CLASICA to app2, ItemKind.CLASICA to app3),
                listOf(pat1, pat2, pat3, p20),
            )
            unidad(22, "Ravel: la Sonatina",
                "La claridad clásica con armonía moderna y un preludio y fuga del segundo libro.",
                L(listOf("Tocar con precisión y transparencia una obra del siglo XX", "Un preludio y fuga del segundo libro", "Acordes arpegiados amplios como un arpa"),
                    "Ravel escribe con mucha precisión: cada matiz, cada pedal, cada articulación. Respeta todo lo escrito antes de añadir nada propio; su música suena sola si se toca exacta.",
                    "Busca el motivo de cuarta descendente en los tres movimientos de la Sonatina y márcalo cada vez que aparezca.",
                    "La Sonatina" to "Ravel la escribió para un concurso de una revista (1905). Fue descalificado porque superaba la extensión permitida.",
                    "El Op. 10 n.º 11" to "Un estudio de acordes arpegiados que la mano abarca en una sola apertura: más que fuerza, flexibilidad.",
                ), MIN,
                listOf(tec(22, 1, ESCALA, "F#", TMJ, 144.0, octaves = 4, value = 0.25), tec(22, 2, ARPEGIO_7, "B", TMJ, 126.0, octaves = 4, value = 0.25),
                    tec(22, 3, ESCALA_TERCERAS, "F#", TMD, 88.0, octaves = 2)),
                rd("F#m", listOf(BORDON, ALTERNAS, MD), Rh.P3 + Rh.S3, 96.0, beats = 3),
                ear(22, "Grados con séptimas", degrees("I", "Imaj7", "ii7", "IV", "V7", "vi", "iii", rounds = 22, pass = 18)),
                op1011,
                listOf(ItemKind.MODERNA to sonatina, ItemKind.BARROCA to p1ii, ItemKind.BARROCA to f1ii),
                listOf(mazurkaDeb, p6ii),
            )
            unidad(23, "Los Preludios de Rachmaninov",
                "Tres preludios del Op. 23: el brillo, el nocturno y la sombra.",
                L(listOf("Arpegios amplísimos de la izquierda que recorren el teclado", "Un nocturno ruso con la melodía entre las voces", "El Estudio Op. 10 n.º 5, rapidísimo en las teclas negras"),
                    "En el Preludio en Si♭, la izquierda abarca casi tres octavas en cada grupo: el brazo se desplaza de lado y la muñeca guía. Estudia solo la izquierda hasta que sea automática.",
                    "Compara un preludio de Rachmaninov con uno de Chopin de la misma tonalidad. ¿Qué ha cambiado en sesenta años?",
                    "Rachmaninov pianista" to "Era uno de los mayores pianistas de su tiempo y grabó muchas de sus obras: escucharle es aprender cómo quería que sonaran.",
                    "Las teclas negras" to "En el Estudio Op. 10 n.º 5 la mano derecha solo toca teclas negras: los dedos, más estirados que en las blancas, y el pulgar tocando de lado.",
                    "La campana rusa" to "Muchos preludios de Rachmaninov imitan las campanas de las iglesias ortodoxas que oía de niño en Nóvgorod.",
                ), MIN,
                listOf(tec(23, 1, ESCALA, "Bb", TMJ, 152.0, octaves = 4, value = 0.25), tec(23, 2, ARPEGIO, "Bb", TMJ, 132.0, octaves = 4, value = 0.25),
                    tec(23, 3, ESCALA_OCTAVAS, "Bb", TMJ, 120.0, octaves = 2, value = 0.5)),
                rd("Bb", listOf(QUINTAS, BLANCAS, ALTERNAS), Rh.P4 + Rh.S4 + Rh.SINC4, 100.0),
                ear(23, "Intervalos: todos (2)", interval("2m", "2M", "3m", "3M", "4J", "4A", "5J", "6m", "6M", "7m", "7M", "8J", rounds = 24, pass = 22)),
                op105,
                listOf(ItemKind.MODERNA to r232, ItemKind.MODERNA to r234, ItemKind.MODERNA to r239),
                listOf(r2310, r238),
            )
            examen(29, "Examen del segundo trimestre",
                "Técnica, un estudio, dos obras, primera vista y oído.",
                L(listOf("Demostrar lo trabajado en el trimestre"),
                    "Empieza a tocar el programa de la prueba de acceso entero, en el orden en que lo vayas a presentar, una vez por semana.",
                    null,
                    "Cómo es el examen" to "Escalas, arpegios, terceras y octavas, un estudio, dos obras (de memoria), primera vista y oído.",
                ), MIN,
                listOf(tec(29, 1, ESCALA, "F#", TMJ, 152.0, octaves = 4, value = 0.25), tec(29, 2, ESCALA_OCTAVAS, "Bb", TMJ, 126.0, octaves = 2, value = 0.5)),
                listOf(op2512, op1011, op105),
                listOf(app2, app3, sonatina, p1ii, f1ii, r232, r234, r239),
                rd("Fm", listOf(BORDON), Rh.P4, 92.0),
                ear(29, "Oído: acordes", quality("", "m", "7", "maj7", "m7", "dim", "dim7", "aug", rounds = 22, pass = 20)),
            )
        }
        // ================================================================== TERCER TRIMESTRE
        level(3, "Tercer trimestre · La prueba de acceso al Grado Superior", "La Toccata de Bach, Lavapiés, Chopin, Mozart y el programa de la prueba.", "Semanas 25-36") {
            unidad(31, "La Toccata en Fa♯ menor",
                "Bach joven y, si quieres, el final del Claro de luna.",
                L(listOf("Mantener la unidad de una obra en muchas secciones", "Dos fugas de carácter distinto en la misma obra", "El Estudio Revolucionario, con la izquierda suelta"),
                    "La Toccata cambia de carácter en cada sección: toca cada una con un sonido distinto (órgano, clave, voz) pero con un pulso que las enlace. Los tránsitos entre secciones son lo más importante. " +
                        "En el Estudio Revolucionario, estudia la izquierda sola por impulsos y con ritmos; nunca más de 20 minutos seguidos.",
                    "Toca la primera sección de la Toccata como si improvisaras: con libertad, pero sin perder el pulso de fondo.",
                    "La toccata" to "Del italiano toccare, «tocar»: una obra para mostrar el dominio del teclado, con pasajes libres y fugas. Bach escribió siete toccatas para clave en su juventud.",
                    "El Presto agitato" to "El final del Claro de luna invierte el primer movimiento: los mismos arpegios, ahora rapidísimos y furiosos.",
                ), MIN,
                listOf(tec(31, 1, ESCALA, "F#m", TMJ, 152.0, octaves = 4, value = 0.25), tec(31, 2, ARPEGIO_DIS7, "F#m", TMJ, 132.0, octaves = 4, value = 0.25),
                    tec(31, 3, ESCALA_DECIMAS, "F#", TMJ, 120.0, octaves = 2, value = 0.5)),
                rd("F#m", listOf(MD, MI, ALTERNAS), Rh.PS4 + Rh.S4 + Rh.SINC4, 100.0),
                ear(31, "Melodías de doce notas", melody(k.scale("A", 4, 8), 12)),
                op1012,
                listOf(ItemKind.BARROCA to toccata),
                listOf(luna3, k457i, p24),
            )
            unidad(32, "Iberia: Lavapiés",
                "El Madrid castizo, el nocturno y el final más extraño de Chopin.",
                L(listOf("Ordenar una textura muy densa: qué notas mandan y cuáles son color", "Tresillos al unísono, sotto voce y muy rápidos", "Un nocturno con dos voces que cantan en la misma mano"),
                    "En Lavapiés, simplifica primero: toca solo el bajo y la melodía, después añade el ritmo de habanera, y al final el resto de notas, muy ligeras. El pedal, en medio pedal.",
                    "Escucha un organillo madrileño o un chotis y busca en Lavapiés dónde los imita Albéniz.",
                    "Lavapiés" to "Albéniz pinta el barrio de Lavapiés de Madrid en día de fiesta. Es tan densa que al propio Albéniz le parecía casi intocable.",
                    "El Nocturno en Re♭" to "Es el segundo de los dos nocturnos Op. 27 (1835): un dúo de ópera que crece hasta un clímax apasionado. Las terceras y sextas tienen que sonar como dos cantantes, la voz de arriba un poco más presente.",
                    "El final de la Sonata n.º 2" to "Tras la famosa Marcha fúnebre, un Presto de minuto y medio sin melodía: Schumann dijo que era «una esfinge que sonríe burlona».",
                ), MIN,
                listOf(tec(32, 1, ESCALA, "Bbm", TMJ, 152.0, octaves = 4, value = 0.25), tec(32, 2, ARPEGIO, "Bbm", TMJ, 132.0, octaves = 4, value = 0.25),
                    tec(32, 3, ESCALA_OCTAVAS, "Ab", TMJ, 120.0, octaves = 2, value = 0.5)),
                rd("Bbm", listOf(BLANCAS, QUINTAS, MELODIA_MI), Rh.P3 + Rh.S3, 96.0, beats = 3),
                ear(32, "Acordes de séptima", quality("7", "maj7", "m7", "dim7", rounds = 22, pass = 19)),
                op108,
                listOf(ItemKind.ESPANOLA to lavapies, ItemKind.ROMANTICA to sonata2, ItemKind.ROMANTICA to noct272),
                listOf(balada4, scriabin165),
            )
            unidad(33, "El programa de la prueba",
                "Mozart en La menor, Debussy y el recital final.",
                L(listOf("Preparar un recital de 40 minutos de memoria", "Un Allegro de Mozart con energía y precisión", "Un vals con rubato y humor", "El Estudio Op. 25 n.º 1, como un arpa"),
                    "Elige tu programa de la prueba: un estudio de Chopin, un preludio y fuga (o la Toccata), una sonata o movimiento clásico, una obra romántica y una española o moderna. " +
                        "Ensáyalo entero, en el mismo orden, dos veces por semana; el resto de días, trabajo de detalle.",
                    "Organiza un recital con tu programa de la prueba, en público y sin partituras, y grábalo.",
                    "La prueba de acceso" to "Para entrar en el Grado Superior se presenta un programa de concierto de memoria y, según el conservatorio, una prueba de lectura a primera vista y de análisis.",
                    "La KV 310" to "Mozart la escribió en París a los 22 años. Un Allegro maestoso con acordes repetidos insistentes, casi orquestal.",
                ), MIN,
                listOf(tec(33, 1, ESCALA, "Am", TMJ, 152.0, octaves = 4, value = 0.25), tec(33, 2, ARPEGIO_7, "E", TMJ, 132.0, octaves = 4, value = 0.25),
                    tec(33, 3, ESCALA_TERCERAS, "Am", TMD, 92.0, octaves = 2)),
                rd("Am", listOf(BLANCAS, BORDON, ALTERNAS), Rh.PS4 + Rh.S4 + Rh.SINC4, 100.0),
                ear(33, "Grados: todos", degrees("I", "ii", "iii", "IV", "V", "V7", "vi", "ii7", rounds = 22, pass = 19)),
                op251,
                listOf(ItemKind.CLASICA to k310, ItemKind.MODERNA to plusQueLente),
                listOf(rondo, k457ii, k457iii, vals18),
            )
            examen(39, "Prueba de acceso al Grado Superior (simulacro)",
                "El programa de concierto completo, de memoria.",
                L(listOf("Tocar un programa de concierto completo de memoria"),
                    "El programa entero de memoria, en el orden del recital. La semana anterior, una pasada completa al día; el día antes, descanso.",
                    "Enhorabuena: has terminado las Enseñanzas Profesionales.",
                    "Cómo es la prueba" to "Un programa de unos 40 minutos con estudios y obras de distintos estilos (barroco, clásico, romántico y moderno o español), de memoria, " +
                        "y según el conservatorio, lectura a primera vista y una prueba de oído y análisis.",
                ), MIN,
                listOf(tec(39, 1, ESCALA, "Bbm", TMJ, 160.0, octaves = 4, value = 0.25), tec(39, 2, ESCALA_OCTAVAS, "Gm", TMJ, 132.0, octaves = 2, value = 0.5),
                    tec(39, 3, ESCALA_TERCERAS, "C", TMD, 100.0, octaves = 2)),
                listOf(op101, op104, op1011, op1012, op2512, op251, waldes),
                listOf(toccata, p4, f4, temp1, temp2, temp3, app2, app3, balada1, lavapies, rondena, sonatina, r232, k310, sonata2),
                rd("Bbm", listOf(ALTERNAS), Rh.P4, 92.0),
                ear(39, "Oído: grados", degrees("I", "ii", "iii", "IV", "V", "V7", "vi", "ii7", rounds = 22, pass = 19)),
            )
        }
    }
}
