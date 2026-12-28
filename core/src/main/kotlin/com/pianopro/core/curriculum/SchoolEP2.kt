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
import com.pianopro.core.technique.TechniqueType.ESCALA_CONTRARIA
import com.pianopro.core.technique.TechniqueType.ESCALA_OCTAVAS
import com.pianopro.core.technique.TechniqueType.ESCALA_TERCERAS

/**
 * Escuela PianoPRO · 2.º de Enseñanzas Profesionales.
 * Una hora y cuarto de estudio diario. Octavas en dos octavas, primeras terceras dobles, séptima disminuida; El arte de la agilidad de Czerny (Op. 740);
 * Sinfonías de Bach; sonatas de Haydn y la Fantasía en Re menor de Mozart; un nocturno, un vals y preludios de Chopin,
 * Schumann, Grieg, Tchaikovsky y Mendelssohn; Scarlatti y Granados; Debussy y Joplin.
 */
object SchoolEP2 {
    const val ID = "ep2"
    private val k = SchoolKit(ID, "2.º de Enseñanzas Profesionales")
    private const val MIN = 75
    private const val BACH = "J. S. Bach"
    private const val CZ = "C. Czerny (El arte de la agilidad, Op. 740)"

    val course: UnitCourse by lazy {
        val b = UnitBuilder(ID)
        b.build()
        UnitCourse(
            ID, "Escuela PianoPRO · 2.º de Enseñanzas Profesionales",
            "Segundo curso de grado medio: Czerny Op. 740, el nocturno de Chopin y la sonata de Haydn",
            "El segundo curso de las Enseñanzas Profesionales, con una hora y cuarto de estudio al día. Tres trimestres de tres unidades " +
                "(unas tres semanas cada una) y un examen al final de cada trimestre. Técnica: escalas y arpegios en todas las tonalidades a más velocidad, " +
                "octavas en dos octavas, las primeras terceras dobles y la séptima disminuida. Repertorio: El arte de la agilidad de Czerny (Op. 740) y preludios de Chopin; " +
                "Sinfonías de Bach; las sonatas en Mi♭ mayor y en Mi menor de Haydn y la Fantasía en Re menor de Mozart; " +
                "un nocturno y un vals de Chopin, Grieg, Tchaikovsky, Mendelssohn y Schumann; Scarlatti y Granados; Debussy y el ragtime.",
            "Para quien ha superado 1.º de Enseñanzas Profesionales.",
            "Lecturas originales de PianoPRO; partituras de Mutopia (dominio público, con PDF) y transcripciones del conjunto PDMX (CC0 / dominio público).",
            dailyMinutes = MIN,
            levels = b.levels.toList(),
        )
    }

    private fun UnitBuilder.build() = with(k) {
        fun pd(file: String, title: String, composer: String, tempo: Double, note: String? = null) = rep(file, title, composer, "$composer $title", tempo, note)
        fun c740(n: Int, tempo: Double, note: String) = rep("czerny-740-%02d".format(n), "Estudio Op. 740 n.º $n", CZ, "Czerny Op.740", tempo, note)
        fun sinf(id: Int, n: Int, key: String, tempo: Double, note: String? = null) = mut(id, "Sinfonía (invención a tres voces) n.º $n en $key, BWV ${786 + n}", BACH, tempo, note)
        // Estudios
        val e1 = c740(1, 100.0, "C. Czerny, El arte de la agilidad: el estudio con el que empieza el Op. 740, el libro de estudios del grado medio. Escalas rápidas en las dos manos.")
        val e2 = c740(2, 126.0, "C. Czerny: figuras quebradas en 3/4. La muñeca acompaña cada cambio de posición.")
        val e3 = c740(3, 138.0, "C. Czerny: pasajes de semicorcheas en Re mayor. Practícalo por grupos con el método de los impulsos.")
        val e7 = c740(7, 109.0, "C. Czerny: brillante, con pasajes en las dos manos. Estudia los saltos de posición por separado.")
        val e8 = c740(8, 83.0, "C. Czerny: en La menor, la izquierda en semicorcheas bajo una melodía de acordes.")
        val cz365 = rep("czerny-365-3", "Estudio Op. 365 n.º 3 (Escuela del virtuoso)", "C. Czerny", "Czerny Op.365", 192.0,
            "C. Czerny, Escuela del virtuoso: pasajes rápidos en las dos manos. Muy despacio al principio y siempre con la mano relajada.")
        val cz399 = rep("czerny-399-1", "Estudio Op. 399 n.º 1 (Escuela de la mano izquierda)", "C. Czerny", "Czerny Op.399", 88.0,
            "C. Czerny: la mano izquierda toma el protagonismo. La derecha acompaña muy suave.")
        val pre11 = mut(2172, "Preludio Op. 28 n.º 11 en Si mayor", "F. Chopin", 144.0,
            "F. Chopin: corcheas que fluyen en 6/8 sin parar, vivas y ligeras. Que no se noten los cambios de posición.")
            .enLugar("del Estudio Op. 299 n.º 21 de Czerny")
        val pre10 = mut(2171, "Preludio Op. 28 n.º 10 en Do♯ menor", "F. Chopin", 126.0,
            "F. Chopin: menos de un minuto. La derecha cae en figuras rápidas y muy ligeras, como un soplo, y la izquierda responde con acordes de mazurca.")
            .enLugar("del Estudio Op. 299 n.º 13 de Czerny")
        // Barroco
        val s3 = sinf(143, 3, "Re mayor", 70.0, "J. S. Bach: luminosa, con una voz central que hay que repartir entre las manos.")
        val s4 = sinf(172, 4, "Re menor", 60.0, "J. S. Bach: lenta y expresiva, con líneas que descienden cromáticamente.")
        val s7 = sinf(175, 7, "Mi menor", 80.0, "J. S. Bach: en 3/4, de carácter doloroso y con muchas disonancias que se resuelven.")
        val s9 = sinf(199, 9, "Fa menor", 70.0, "J. S. Bach: una de las obras más intensas de Bach para teclado: un lamento con cromatismos en las tres voces.")
        val s11 = sinf(200, 11, "Sol menor", 60.0, "J. S. Bach: en 3/8, fluida, casi una danza.")
        val s12 = sinf(144, 12, "La mayor", 80.0, "J. S. Bach: alegre, con semicorcheas en todas las voces.")
        val bourree = mut(82, "Suite inglesa n.º 2, BWV 807: Bourrée I", BACH, 184.0)
        // Clásico
        val h28i = mut(210, "Sonata en Mi♭ mayor, Hob. XVI:28 (I. Allegro moderato)", "J. Haydn", 108.0,
            "J. Haydn: el primer movimiento completo de una sonata clásica: exposición, desarrollo y reexposición.")
        val h28ii = mut(211, "Sonata en Mi♭ mayor, Hob. XVI:28 (II. Menuetto)", "J. Haydn", 60.0, "J. Haydn: un minueto con trío. Elegante, con los adornos dentro del pulso.")
        val h28iii = mut(212, "Sonata en Mi♭ mayor, Hob. XVI:28 (III. Presto)", "J. Haydn", 140.0, "J. Haydn: un final ligero y rápido, lleno de humor.")
        val h34 = rep("haydn-sonata-mi-menor-xvi34", "Sonata en Mi menor, Hob. XVI:34 (I. Presto)", "J. Haydn", "Haydn Hob.XVI:34", 187.0,
            "J. Haydn: un Presto en 6/8. Los arpegios de la izquierda preguntan y la derecha contesta: que se oiga la conversación.")
        val fantasia = mut(2034, "Fantasía en Re menor, KV 397", "W. A. Mozart", 80.0,
            "W. A. Mozart: un arpegio misterioso, un Adagio dramático con silencios y cadencias libres, y un Allegretto final en Re mayor.")
        // Romántico
        val noct721 = mut(509, "Nocturno en Mi menor, Op. 72 n.º 1 (póstumo)", "F. Chopin", 70.0,
            "F. Chopin: escrito a los 17 años. La izquierda abarca casi dos octavas en cada arpegio: mano abierta y flexible, nunca tensa.")
        val noctDo = pd("chopin-nocturno-do-menor", "Nocturno en Do menor (póstumo)", "F. Chopin", 120.0)
        val vals692 = mut(511, "Vals en Si menor, Op. 69 n.º 2", "F. Chopin", 152.0, "F. Chopin: melancólico y elegante. El bajo en el primer tiempo, los acordes ligeros.")
        val mend191 = pd("mendelssohn-19-1", "Romanza sin palabras Op. 19 n.º 1 («Dulces recuerdos»)", "F. Mendelssohn", 72.0,
            "F. Mendelssohn: la primera de sus Romanzas sin palabras. Tres planos: melodía, arpegios en el medio y bajo. La melodía, siempre por encima.")
        val traumerei = mut(504, "Ensueño (Träumerei), Escenas de niños Op. 15 n.º 7", "R. Schumann", 60.0, "R. Schumann: una de las piezas más famosas del piano. Voces que se cruzan y un rubato muy delicado.")
        val mariposa = pd("grieg-mariposa", "Mariposa, Piezas líricas Op. 43 n.º 1", "E. Grieg", 156.0,
            "E. Grieg: el vuelo de una mariposa en figuras cromáticas muy ligeras. Que nunca suene pesado.")
        val albumblatt = pd("grieg-hoja-album-iv2", "Hoja de álbum, Piezas líricas Op. 47 n.º 2", "E. Grieg", 152.0)
        val octubre = pd("tchaikovsky-octubre", "Las estaciones: Octubre (Canción de otoño), Op. 37a n.º 10", "P. I. Tchaikovsky", 79.0,
            "P. I. Tchaikovsky: un dúo melancólico entre dos voces, como un violonchelo y una voz. Rubato muy flexible.")
        val mend301 = pd("mendelssohn-30-1", "Romanza sin palabras Op. 30 n.º 1", "F. Mendelssohn", 91.0,
            "F. Mendelssohn: una melodía de Lied con un acompañamiento de semicorcheas continuas en la mano derecha y la izquierda.")
        val caza = pd("mendelssohn-19-3", "Romanza sin palabras Op. 19 n.º 3 («Canción de caza»)", "F. Mendelssohn", 176.0)
        val romanza = mut(314, "Romanza Op. 28 n.º 2 en Fa♯ mayor", "R. Schumann", 50.0,
            "R. Schumann: la melodía, en el centro del teclado, repartida entre los pulgares de las dos manos, rodeada de arpegios.")
        val brahms10 = mut(2164, "Vals Op. 39 n.º 10", "J. Brahms", 160.0)
        // Española y moderna
        val k27 = pd("scarlatti-k27", "Sonata en Si menor, K. 27", "D. Scarlatti", 120.0,
            "D. Scarlatti: semicorcheas que se cruzan entre las manos. Un auténtico estudio de agilidad del siglo XVIII.")
        val k87 = pd("scarlatti-k87", "Sonata en Si menor, K. 87", "D. Scarlatti", 120.0)
        val k213 = pd("scarlatti-k213", "Sonata en Re menor, K. 213", "D. Scarlatti", 60.0,
            "D. Scarlatti: lenta, con largas frases expresivas y armonías atrevidas para su época.")
        val gr7 = rep("granados-vals-poetico-7", "Valses poéticos: n.º 7", "E. Granados", "Granados Valses poéticos", 120.0,
            "E. Granados: el séptimo de los Valses poéticos, elegante y con un rubato muy español.")
        val gr8 = pd("granados-vals-poetico-8", "Valses poéticos: n.º 8 y coda", "E. Granados", 120.0)
        val k11 = mut(141, "Sonata en Do menor, K. 11", "D. Scarlatti", 120.0, "D. Scarlatti: escrita para clave. Brillo, articulación y mordentes rápidos.")
        val soler = rep("soler-sonata-90", "Sonata n.º 90 en Fa♯ mayor", "A. Soler", "Soler Sonata 90", 83.0)
        val jimbo = pd("debussy-jimbo", "La canción de cuna de Jimbo (Children's Corner)", "C. Debussy", 89.0,
            "C. Debussy: la nana del elefante de juguete de su hija. Suave y un poco torpe, en el registro grave: la melodía, sin prisa y sin acentos.")
        val entertainer = mut(263, "The Entertainer", "S. Joplin", 72.0,
            "Scott Joplin (1868-1917), el rey del ragtime: la izquierda alterna bajo y acorde sin parar; la derecha, sincopada. No se toca deprisa.")
        val braul = obra(CurriculumData.bartok, 138.0, "B. Bartók, Danzas populares rumanas: «Brâul», la danza del cinturón. Ritmo muy preciso y staccato.")
        val prokofiev = pd("prokofiev-ridicolosamente", "Visiones fugitivas Op. 22: Ridicolosamente", "S. Prokófiev", 96.0)
        // ================================================================== PRIMER TRIMESTRE
        level(1, "Primer trimestre · Agilidad y sonata clásica", "El Op. 740 de Czerny, dos sonatas de Haydn, Mendelssohn y Scarlatti.", "Semanas 1-12") {
            unidad(11, "El arte de la agilidad",
                "El Op. 740 de Czerny y una sonata de Haydn.",
                L(listOf("Tocar un estudio del Op. 740 a buen tempo sin tensión", "Escalas en octavas a lo largo de dos octavas", "Un primer movimiento de sonata completo, con sus dos temas"),
                    "Para ganar velocidad sin tensión: estudia a tempo lento con el metrónomo, después por impulsos (grupos de 4, 8 y 16 notas a tempo rápido, parando en la nota de llegada) " +
                        "y solo al final sube el metrónomo de 4 en 4.",
                    "Inventa tu propio ejercicio de agilidad sobre el pasaje que más te cueste del estudio y practícalo en tres tonalidades.",
                    "El Op. 740" to "Cincuenta estudios de Czerny, «El arte de la agilidad», que se reparten a lo largo del grado medio. Tras el Op. 299, es el gran libro de estudios técnicos del pianista.",
                    "La sonata de Haydn" to "Haydn escribió más de cincuenta sonatas para teclado. Le gustan las sorpresas: silencios inesperados, frases de longitud desigual y finales falsos. Búscalos en la partitura antes de tocar.",
                ), MIN,
                listOf(tec(11, 1, ESCALA, "Ab", TMJ, 92.0, octaves = 4, value = 0.5), tec(11, 2, ARPEGIO, "Fm", TMJ, 80.0, octaves = 4, value = 0.5),
                    tec(11, 3, ESCALA_OCTAVAS, "Bb", TMJ, 69.0, octaves = 2, staccato = true)),
                rd("Ab", listOf(BLANCAS, ALTERNAS, MELODIA_MI), Rh.PS4 + Rh.S4 + Rh.SINC4, 84.0),
                ear(11, "Intervalos: todos (1)", interval("2m", "2M", "3m", "3M", "4J", "4A", "5J", "6m", "6M", "7m", "7M", "8J", rounds = 18, pass = 15)),
                e1,
                listOf(ItemKind.BARROCA to s3, ItemKind.CLASICA to h28i),
                listOf(bourree, k11),
            )
            unidad(12, "Haydn en menor y la romanza",
                "Un Presto en Mi menor, Mendelssohn y el Ensueño de Schumann.",
                L(listOf("Tocar un Presto clásico en menor con claridad y tensión", "Las primeras terceras dobles", "Separar tres planos: melodía, acompañamiento y bajo"),
                    "En la Romanza Op. 19 n.º 1, los pulgares tocan el acompañamiento interior mientras los dedos de fuera llevan la melodía y el bajo. " +
                        "Estudia solo la melodía con el bajo; después añade los arpegios interiores muy suaves.",
                    "Escribe un texto (en verso o en prosa) que encaje con la melodía de la romanza y cántalo mientras tocas el acompañamiento.",
                    "Las Romanzas sin palabras" to "Mendelssohn escribió 48 canciones para piano sin texto, en ocho cuadernos. " +
                        "Fueron las piezas de salón más tocadas del siglo XIX.",
                    "Las terceras dobles" to "La digitación de las terceras en Do mayor (derecha): 1-3, 2-4, 3-5, 1-3... Solo la voz superior puede ser realmente legato: el oído sigue esa voz.",
                ), MIN,
                listOf(tec(12, 1, ESCALA, "A", TMJ, 96.0, octaves = 4, value = 0.5), tec(12, 2, ARPEGIO_7, "D", TMJ, 80.0, octaves = 4, value = 0.5),
                    tec(12, 3, ESCALA_TERCERAS, "C", TMD, 50.0, octaves = 1)),
                rd("A", listOf(MD, BORDON, BLANCAS), Rh.P3 + Rh.S3, 76.0, beats = 3),
                ear(12, "Acordes: todos", quality("", "m", "7", "maj7", "m7", "dim", "dim7", "aug", rounds = 16, pass = 13)),
                e2,
                listOf(ItemKind.CLASICA to h34, ItemKind.ROMANTICA to mend191, ItemKind.ROMANTICA to traumerei),
                listOf(caza),
            )
            unidad(13, "Scarlatti y las tres voces",
                "La sonata para clave como estudio y una Sinfonía lenta.",
                L(listOf("Tocar una sonata rápida de Scarlatti con claridad y brillo", "Una Sinfonía lenta y expresiva", "Un preludio de Chopin como estudio de agilidad"),
                    "Scarlatti escribió para el clave, que no tiene pedal ni matices de pulsación: la claridad sale de la articulación. Toca sin pedal y con los dedos muy activos.",
                    "Toca una frase de Scarlatti como sonaría en un clave (todo igual, sin matices) y después como en un piano moderno. ¿Qué cambia?",
                    "El clave" to "Instrumento de teclado en el que las cuerdas se pulsan con plectros. No permite matices por la fuerza del dedo; los contrastes se hacen con registros y articulación.",
                    "El bajo cromático" to "Un bajo que desciende por semitonos es un símbolo de dolor en la música barroca (el «lamento»). La Sinfonía n.º 9, en Fa menor, está construida sobre uno; en la n.º 4 asoman líneas cromáticas parecidas.",
                ), MIN,
                listOf(tec(13, 1, ESCALA, "Bm", TMJ, 96.0, octaves = 4, value = 0.5), tec(13, 2, ARPEGIO, "Bm", TMJ, 84.0, octaves = 4, value = 0.5),
                    tec(13, 3, ESCALA_CONTRARIA, "E", TMJ, 92.0, octaves = 2, value = 0.5)),
                rd("Bm", listOf(MD, MI, ALTERNAS), Rh.PS4 + Rh.S4, 80.0),
                ear(13, "Melodías de diez notas en menor", melody(k.scale("Bm", 4, 8), 10)),
                pre11,
                listOf(ItemKind.ESPANOLA to k27, ItemKind.BARROCA to s4),
                listOf(k87, soler),
            )
            examen(19, "Examen del primer trimestre",
                "Técnica, un estudio, dos obras, primera vista y oído.",
                L(listOf("Demostrar lo trabajado en el trimestre"),
                    "Ensaya también la técnica como en el examen: el profesor (o el tribunal) elige la tonalidad en el momento.",
                    null,
                    "Cómo es el examen" to "Escalas, arpegios y octavas, un estudio, dos obras de estilos distintos (de memoria), primera vista y oído.",
                ), MIN,
                listOf(tec(19, 1, ESCALA, "A", TMJ, 100.0, octaves = 4, value = 0.5), tec(19, 2, ESCALA_OCTAVAS, "Bb", TMJ, 76.0, octaves = 2, staccato = true)),
                listOf(e1, e2, pre11),
                listOf(s3, h28i, h34, mend191, traumerei, k27, s4),
                rd("Bm", listOf(BLANCAS), Rh.P4, 76.0),
                ear(19, "Oído: intervalos", interval("2m", "2M", "3m", "3M", "4J", "4A", "5J", "6m", "6M", "7m", "7M", "8J", rounds = 16, pass = 14)),
            )
        }
        // ================================================================== SEGUNDO TRIMESTRE
        level(2, "Segundo trimestre · El nocturno, la nana y la pieza lírica", "Chopin, Haydn, Debussy, Grieg, Tchaikovsky y Granados.", "Semanas 13-24") {
            unidad(21, "El nocturno de Chopin",
                "El Nocturno en Mi menor y la sonata completa de Haydn.",
                L(listOf("Tocar un nocturno de Chopin con la izquierda amplia y flexible", "Terminar la Sonata Hob. XVI:28 completa", "Un estudio de semicorcheas rápidas"),
                    "Para los arpegios amplios de la izquierda, la mano no se estira: el brazo la lleva de una posición a otra y el pulgar pasa sin esfuerzo. " +
                        "Estudia los arpegios del nocturno en bloque (como acordes) para aprender las posiciones.",
                    "Toca la melodía del nocturno con otra digitación (por ejemplo, solo con 3 y 4) para oír cómo cambia el sonido.",
                    "Los nocturnos de Chopin" to "Veintiún nocturnos escritos entre 1827 y 1846. El de Mi menor, publicado tras su muerte, es de su juventud, pero ya tiene toda su manera de cantar.",
                    "La sonata completa" to "En el grado medio se tocan sonatas completas: el reto es mantener la unidad y el contraste entre movimientos, y la resistencia física.",
                ), MIN,
                listOf(tec(21, 1, ESCALA, "Em", TMJ, 96.0, octaves = 4, value = 0.5), tec(21, 2, ARPEGIO, "E", TMJ, 84.0, octaves = 4, value = 0.5),
                    tec(21, 3, ARPEGIO_DIS7, "Em", TMJ, 72.0, octaves = 2, value = 0.5)),
                rd("Em", listOf(BLANCAS, BORDON, MD), Rh.P3 + Rh.S3, 76.0, beats = 3),
                ear(21, "Ritmos con puntillo y semicorcheas", rhythm("e", "q", "s", "e.", "q.", "h", bars = 2, tempo = 80.0)),
                e3,
                listOf(ItemKind.ROMANTICA to noct721, ItemKind.CLASICA to h28ii, ItemKind.CLASICA to h28iii),
                listOf(noctDo, brahms10),
            )
            unidad(22, "Debussy: la nana de Jimbo",
                "Color, registro grave y una Sinfonía dolorosa.",
                L(listOf("Tocar muy suave en el registro grave sin perder claridad", "Un pedal muy fino, que no emborrone los graves", "Una Sinfonía de Bach llena de disonancias"),
                    "En el registro grave los sonidos se mezclan enseguida: baja el pedal solo hasta la mitad y cámbialo a menudo. " +
                        "Estudia la nana primero sin pedal, uniendo con los dedos todo lo que puedas.",
                    "Improvisa una nana en el registro grave usando solo las teclas negras: es una escala pentatónica, como la de muchas melodías de Debussy.",
                    "Children's Corner" to "Seis piezas que Debussy publicó en 1908, dedicadas a su hija, a la que llamaban Chouchou. Jimbo es su elefante de juguete. No son para que las toquen los niños: cuentan su mundo.",
                    "La disonancia" to "Dos notas que chocan y piden resolverse. En la Sinfonía n.º 7 casi cada compás tiene una: apóyate en ella y relaja en la resolución.",
                ), MIN,
                listOf(tec(22, 1, ESCALA, "E", TMJ, 100.0, octaves = 4, value = 0.5), tec(22, 2, ARPEGIO, "C#m", TMJ, 84.0, octaves = 4, value = 0.5),
                    tec(22, 3, ESCALA_OCTAVAS, "E", TMJ, 72.0, octaves = 2, staccato = true)),
                rd("E", listOf(QUINTAS, ALTERNAS, MELODIA_MI), Rh.PS4 + Rh.SINC4 + Rh.S4, 84.0),
                ear(22, "Grados con séptimas", degrees("I", "Imaj7", "ii7", "IV", "V7", "vi", "iii", rounds = 16, pass = 12)),
                e7,
                listOf(ItemKind.MODERNA to jimbo, ItemKind.BARROCA to s7),
                listOf(prokofiev, braul, mut(2021, "Sa taille (Croquis et agaceries)", "E. Satie", 144.0), obra(CurriculumData.danseMaigre, 100.0)),
            )
            unidad(23, "La pieza lírica: Grieg y Tchaikovsky",
                "Miniaturas románticas y el vals poético de Granados.",
                L(listOf("Tocar figuras cromáticas muy ligeras", "Un dúo entre dos voces en la misma mano", "Un preludio de Chopin rapidísimo y ligero"),
                    "En Octubre, la melodía pasa de la soprano al tenor y vuelven a dialogar. Marca en la partitura qué voz canta en cada momento y equilibra el sonido en consecuencia.",
                    "Escribe una pequeña pieza lírica de 16 compases con el título de un mes del año, como Tchaikovsky.",
                    "Las estaciones" to "Doce piezas que Tchaikovsky publicó mes a mes en una revista de San Petersburgo en 1876, cada una con un poema. Octubre, «Canción de otoño», es la más conocida.",
                    "Las Piezas líricas" to "Grieg publicó 66 piezas líricas en diez cuadernos a lo largo de 34 años. Son miniaturas de carácter, a menudo con aire popular noruego.",
                ), MIN,
                listOf(tec(23, 1, ESCALA, "Db", TMJ, 100.0, octaves = 4, value = 0.5), tec(23, 2, ARPEGIO_7, "Gb", TMJ, 80.0, octaves = 4, value = 0.5),
                    tec(23, 3, CROMATICA, "C", TMJ, 100.0, octaves = 4, value = 0.5)),
                rd("Db", listOf(MELODIA_MI, BLANCAS, MD), Rh.P4 + Rh.S4 + Rh.PS4, 80.0),
                ear(23, "Intervalos: todos (2)", interval("2m", "2M", "3m", "3M", "4J", "4A", "5J", "6m", "6M", "7m", "7M", "8J", rounds = 18, pass = 16)),
                pre10,
                listOf(ItemKind.ROMANTICA to mariposa, ItemKind.ROMANTICA to octubre, ItemKind.ESPANOLA to gr7),
                listOf(albumblatt, gr8),
            )
            examen(29, "Examen del segundo trimestre",
                "Técnica, un estudio, dos obras, primera vista y oído.",
                L(listOf("Demostrar lo trabajado en el trimestre"),
                    "Si te pones nervioso al tocar en público, ensaya la situación: grábate en vídeo tocando el programa de una vez, sin repetir nada.",
                    null,
                    "Cómo es el examen" to "Escalas, arpegios y séptima disminuida, un estudio, dos obras de estilos distintos (de memoria), primera vista y oído.",
                ), MIN,
                listOf(tec(29, 1, ESCALA, "E", TMJ, 104.0, octaves = 4, value = 0.5), tec(29, 2, ARPEGIO_DIS7, "Em", TMJ, 80.0, octaves = 2, value = 0.5)),
                listOf(e3, e7, pre10),
                listOf(noct721, h28ii, h28iii, jimbo, s7, mariposa, octubre, gr7),
                rd("Db", listOf(BORDON), Rh.P4, 72.0),
                ear(29, "Oído: acordes", quality("", "m", "7", "maj7", "m7", "dim", "dim7", "aug", rounds = 16, pass = 13)),
            )
        }
        // ================================================================== TERCER TRIMESTRE
        level(3, "Tercer trimestre · La fantasía, el vals y la romanza", "Mozart, Chopin, Joplin, Mendelssohn y Bach.", "Semanas 25-36") {
            unidad(31, "Mozart: la Fantasía en Re menor",
                "La libertad dentro del estilo clásico.",
                L(listOf("Tocar una fantasía con cadencias libres y silencios expresivos", "Una Sinfonía en 3/8 con fluidez", "Un estudio con la izquierda en semicorcheas"),
                    "Las cadencias de la Fantasía (pasajes sin compás) no son libres del todo: piensa en un pulso lento de fondo, acelera en el centro de la escala y llega con calma a la nota final.",
                    "Improvisa una pequeña cadencia sobre el acorde de La mayor (dominante de Re menor) antes de volver al tema.",
                    "La fantasía" to "Una obra de forma libre que parece improvisada. Mozart era un gran improvisador; esta Fantasía quedó inacabada y los diez compases finales los completó otro.",
                    "Silencios" to "En la Fantasía, los silencios forman parte de la música: cuéntalos con exactitud y mantén la tensión durante ellos.",
                ), MIN,
                listOf(tec(31, 1, ESCALA, "Dm", TMJ, 100.0, octaves = 4, value = 0.5), tec(31, 2, ARPEGIO, "Dm", TMJ, 88.0, octaves = 4, value = 0.5),
                    tec(31, 3, ESCALA_TERCERAS, "G", TMD, 54.0, octaves = 1)),
                rd("Dm", listOf(BLANCAS, ALTERNAS, MI), Rh.PS4 + Rh.S4 + Rh.SINC4, 84.0),
                ear(31, "Melodías de doce notas", melody(k.scale("D", 4, 8), 12)),
                e8,
                listOf(ItemKind.CLASICA to fantasia, ItemKind.BARROCA to s11),
                listOf(k11),
            )
            unidad(32, "El vals: de Chopin al ragtime",
                "La danza de salón romántica y la americana.",
                L(listOf("Tocar un vals de Chopin con elegancia y rubato", "Un ragtime con saltos seguros y síncopas precisas", "Un estudio de virtuosismo de Czerny"),
                    "En el vals de Chopin, la izquierda marca el primer tiempo con el bajo y los acordes del segundo y tercero son más ligeros. La derecha puede respirar con rubato, pero la izquierda sigue.",
                    "Compara el vals de Chopin con el de Brahms y el de Granados: anota tres diferencias de carácter.",
                    "El vals" to "Danza en 3/4 que conquistó Europa en el siglo XIX. Chopin escribió valses de salón para el piano, nunca para bailar.",
                    "El ragtime" to "Música afroamericana para piano (1895-1918): una marcha con la melodía sincopada. En The Entertainer (1902), como en todas sus obras, Joplin pedía no tocar nunca deprisa.",
                ), MIN,
                listOf(tec(32, 1, ESCALA, "F#", TMJ, 100.0, octaves = 4, value = 0.5), tec(32, 2, ARPEGIO, "F#m", TMJ, 88.0, octaves = 4, value = 0.5),
                    tec(32, 3, ESCALA_OCTAVAS, "A", TMJ, 76.0, octaves = 2, staccato = true)),
                rd("F#m", listOf(BORDON, BLANCAS, MD), Rh.P3 + Rh.S3, 80.0, beats = 3),
                ear(32, "Acordes de séptima", quality("7", "maj7", "m7", "dim7", rounds = 16, pass = 13)),
                cz365,
                listOf(ItemKind.ROMANTICA to vals692, ItemKind.MODERNA to entertainer),
                listOf(brahms10),
            )
            unidad(33, "Mendelssohn y el programa del curso",
                "La romanza sin palabras, la última Sinfonía y Scarlatti.",
                L(listOf("Tocar una melodía con acompañamiento en la misma mano", "Preparar el programa final de memoria", "Un estudio para la mano izquierda"),
                    "Repasa todo el programa del curso: elige un estudio, una obra barroca, una clásica y una romántica o moderna, y tócalas de memoria dos veces por semana.",
                    "Organiza una audición en casa con todo el programa.",
                    "La mano izquierda" to "Czerny escribió estudios solo para fortalecer la izquierda (Op. 399), que suele ser la mano más débil. Más tarde, Scriabin, Brahms y Ravel escribirían obras solo para la izquierda.",
                    "Felix Mendelssohn" to "En la Romanza Op. 30 n.º 1, la derecha lleva a la vez la melodía y parte del acompañamiento: el quinto dedo canta y los demás susurran.",
                ), MIN,
                listOf(tec(33, 1, ESCALA, "C#m", TMJ, 100.0, octaves = 4, value = 0.5), tec(33, 2, ARPEGIO_7, "Eb", TMJ, 84.0, octaves = 4, value = 0.5),
                    tec(33, 3, ARPEGIO_DIS7, "Am", TMJ, 80.0, octaves = 4, value = 0.5)),
                rd("Eb", listOf(MELODIA_MI, QUINTAS, ALTERNAS), Rh.PS4 + Rh.S4 + Rh.SINC4, 84.0),
                ear(33, "Grados: todos", degrees("I", "ii", "iii", "IV", "V", "V7", "vi", "ii7", rounds = 16, pass = 13)),
                cz399,
                listOf(ItemKind.ROMANTICA to mend301, ItemKind.BARROCA to s12, ItemKind.ESPANOLA to k213),
                listOf(caza, romanza, soler, bourree),
            )
            examen(39, "Examen final de 2.º de Enseñanzas Profesionales",
                "Técnica, un estudio, dos obras, primera vista y oído.",
                L(listOf("Demostrar lo trabajado en el curso"),
                    "El programa entero de memoria. La semana anterior, una pasada completa al día; el día antes, descanso.",
                    "Al aprobar, sigue con 3.º de Enseñanzas Profesionales.",
                    "Cómo es el examen" to "Escalas, arpegios, octavas y terceras, un estudio, dos obras de estilos distintos (en el examen real, cuatro), primera vista y oído.",
                ), MIN,
                listOf(tec(39, 1, ESCALA, "F#", TMJ, 104.0, octaves = 4, value = 0.5), tec(39, 2, ARPEGIO_DIS7, "Am", TMJ, 84.0, octaves = 4, value = 0.5),
                    tec(39, 3, ESCALA_TERCERAS, "C", TMD, 60.0, octaves = 1)),
                listOf(e8, cz365, cz399, e1),
                listOf(fantasia, s11, vals692, entertainer, mend301, s12, k213, h28i, noct721, jimbo),
                rd("F#m", listOf(ALTERNAS), Rh.P4, 76.0),
                ear(39, "Oído: grados", degrees("I", "ii", "iii", "IV", "V", "V7", "vi", "ii7", rounds = 16, pass = 13)),
            )
        }
    }
}
