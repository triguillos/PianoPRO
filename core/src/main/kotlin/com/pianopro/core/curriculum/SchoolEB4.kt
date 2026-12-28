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
import com.pianopro.core.technique.TechniqueType.ACORDES
import com.pianopro.core.technique.TechniqueType.ARPEGIO
import com.pianopro.core.technique.TechniqueType.ARPEGIO_7
import com.pianopro.core.technique.TechniqueType.CROMATICA
import com.pianopro.core.technique.TechniqueType.ESCALA

/**
 * Escuela PianoPRO · 4.º de Enseñanzas Básicas: el curso de la prueba de acceso a las Enseñanzas Profesionales.
 * Escalas de cuatro octavas, todas las tonalidades hasta cinco alteraciones, arpegios de séptima, la Escuela de la velocidad de Czerny (Op. 299),
 * estudios de Lemoine y Bertini; Invenciones y pequeños preludios de Bach, Rameau, Diabelli y Beethoven, Schumann, Grieg, Mendelssohn, Chopin, Tchaikovsky, Brahms y Satie.
 */
object SchoolEB4 {
    const val ID = "esc4"
    private val k = SchoolKit(ID, "4.º de Enseñanzas Básicas")
    private val cd = CurriculumData
    private const val MIN = 60
    private const val BACH = "J. S. Bach"
    private const val CZ = "C. Czerny (Escuela de la velocidad, Op. 299)"

    val course: UnitCourse by lazy {
        val b = UnitBuilder(ID)
        b.build()
        UnitCourse(
            ID, "Escuela PianoPRO · 4.º de Enseñanzas Básicas",
            "Cuarto curso: el programa de la prueba de acceso a las Enseñanzas Profesionales",
            "El último curso de las Enseñanzas Básicas, el que prepara la prueba de acceso al grado profesional. Tres trimestres de cuatro unidades " +
                "(unas dos o tres semanas cada una, con una hora de estudio al día) y un examen al final de cada trimestre; el último es un simulacro de la prueba de acceso. " +
                "Escalas de cuatro octavas en todas las tonalidades hasta cinco alteraciones, arpegios de tres y cuatro notas, la cromática de cuatro octavas " +
                "y la Escuela de la velocidad de Czerny. Repertorio: Invenciones a dos voces y pequeños preludios de Bach, y Rameau; la Sonata Op. 49 n.º 2 de Beethoven " +
                "y una sonatina de Diabelli; el Álbum para la juventud y Escenas de niños de Schumann, Grieg, Mendelssohn, Tchaikovsky, preludios de Chopin, Brahms y Satie.",
            "Para quien ha terminado 3.º de Enseñanzas Básicas y quiere preparar la prueba de acceso a las Enseñanzas Profesionales.",
            "Lecturas originales de PianoPRO; partituras de Mutopia (dominio público, con PDF) y transcripciones del conjunto PDMX (CC0 / dominio público).",
            dailyMinutes = MIN,
            levels = b.levels.toList(),
        )
    }

    private fun UnitBuilder.build() = with(k) {
        fun cz(n: Int, tempo: Double, note: String) = rep("czerny-299-%02d".format(n), "Estudio Op. 299 n.º $n", CZ, "Czerny Op.299", tempo, note)
        fun inv(id: Int, n: Int, key: String, tempo: Double, note: String) = mut(id, "Invención a dos voces n.º $n en $key, BWV ${771 + n}", BACH, tempo, note)
        val cz1 = cz(1, 112.0, "Escalas rápidas en la derecha sobre acordes en la izquierda. La velocidad sale de la igualdad, no de la fuerza.")
        val cz2 = cz(2, 112.0, "Escalas en la izquierda: el estudio que equilibra las dos manos.")
        val cz3 = cz(3, 112.0, "Arpegios y escalas en la derecha; el pulgar pasa sin acentos.")
        val cz4 = cz(4, 88.0, "En 6/8: grupos de tres notas muy ligeros.")
        val cz6 = cz(6, 100.0, "Notas repetidas y cambios de dedo.")
        val bert3 = rep("bertini-29-03", "Estudio Op. 29 n.º 3", "H. Bertini", "Bertini Op.29", 132.0, "H. Bertini: un estudio en Sol menor, apasionado, con arpegios en la derecha.")
        val bert4 = rep("bertini-29-04", "Estudio Op. 29 n.º 4", "H. Bertini", "Bertini Op.29", 55.0, "H. Bertini: un estudio en Si♭ mayor de melodía acompañada.")
        val cz26 = rep("czerny-849-26", "Estudio en Sol menor (n.º 26)", "C. Czerny", "Czerny", 80.0, "C. Czerny: arpegios y escalas en Sol menor, con carácter.")
        val terceras = rep("czerny-terceras", "Estudio de terceras", "C. Czerny", "Czerny", 100.0, "C. Czerny: notas dobles en la derecha. Los dos dedos de cada tercera, exactamente a la vez.")
        val inv1 = inv(40, 1, "Do mayor", 72.0, "J. S. Bach: el motivo de la primera invención (ocho notas) aparece en todas partes, invertido y en las dos manos. Que se oiga cada vez.")
        val inv8 = inv(61, 8, "Fa mayor", 92.0, "J. S. Bach: un canon a la octava entre las manos. Ligero, con las corcheas separadas.")
        val inv4 = inv(67, 4, "Re menor", 90.0, "J. S. Bach: en 3/8, con semicorcheas continuas y notas largas que hay que sostener.")
        val inv14 = inv(72, 14, "Si♭ mayor", 65.0, "J. S. Bach: fusas y ornamentos: elegante y sin prisa.")
        val ecos = mut(787, "Ecos del teatro, Álbum para la juventud Op. 68 n.º 25", "R. Schumann", 76.0, "R. Schumann: contrastes dramáticos, como escenas de una ópera.")
        val op49i = mut(776, "Sonata Op. 49 n.º 2 (I. Allegro ma non troppo)", "L. van Beethoven", 120.0, "L. van Beethoven: tresillos, escalas y un segundo tema cantabile. Equilibrio clásico.")
        val op49ii = obra(cd.beethoven492, 120.0, "L. van Beethoven: el Tempo di Menuetto de la Sonata Op. 49 n.º 2. Gracia y articulación precisa.")
        val albumblatt = mut(2194, "Hoja de álbum en Mi menor", "E. Grieg", 100.0, "E. Grieg: una melodía melancólica con un acompañamiento que respira.")
        val gondola = rep("mendelssohn-gondola-19-6", "Canción de góndola veneciana, Op. 19 n.º 6", "F. Mendelssohn", "Mendelssohn Lieder ohne Worte Op.19 No.6", 55.0,
            "F. Mendelssohn, Romanzas sin palabras: el balanceo de la góndola en el acompañamiento y una melodía de barcarola.")
        val gnossienne = mut(2035, "Gnossienne n.º 1", "E. Satie", 80.0, "E. Satie: sin barras de compás. La melodía, con libertad; el acompañamiento, inmóvil.")
        val pre4 = mut(468, "Preludio Op. 28 n.º 4 en Mi menor", "F. Chopin", 56.0, "F. Chopin: acordes que descienden por semitonos bajo una melodía casi inmóvil. Pedal muy cuidado.")
        val pre7 = mut(470, "Preludio Op. 28 n.º 7 en La mayor", "F. Chopin", 100.0)
        val pre20 = mut(472, "Preludio Op. 28 n.º 20 en Do menor", "F. Chopin", 42.0, "F. Chopin: trece compases de acordes, del fortissimo al pianissimo. La voz de arriba canta siempre.")
        val tambourin = mut(487, "Tambourin", "J.-Ph. Rameau", 80.0, "J.-Ph. Rameau: imita un tamboril provenzal: bajo obstinado y melodía rápida, muy articulada.")
        val lem12 = obra(cd.lem12, 100.0, "H. Lemoine: semicorcheas en grupos de escala que recorren el teclado; la izquierda, acordes cortos.")
            .enLugar("del Estudio Op. 636 n.º 4 de Czerny")
        val lem39 = obra(cd.lem39, 108.0, "H. Lemoine: semicorcheas continuas en Mi mayor, sobre un bajo ligero.")
            .enLugar("del Estudio Op. 636 n.º 12 de Czerny")
        val lem50 = obra(cd.lem50, 88.0, "H. Lemoine: el último estudio del Op. 37, en Mi♭ mayor: fusas brillantes en la derecha. Un resumen de la agilidad del curso.")
            .enLugar("del Estudio Op. 636 n.º 16 de Czerny")
        val diabelli = obra(cd.diabelli168, 112.0, "A. Diabelli: Moderato cantabile, con dos temas y un bajo Alberti que debe sonar como un murmullo.")
            .enLugar("de la Sonatina Op. 36 n.º 4 de Clementi", "que es la recomendada")
        val ensueno = obra(cd.tch21, 76.0, "P. I. Tchaikovsky: Dulce ensueño. La melodía canta y el acompañamiento, en acordes repetidos, casi no se oye; en el centro, la melodía baja a la izquierda.")
        val napolitana = obra(cd.tch18, 76.0, "P. I. Tchaikovsky: Canción napolitana. La izquierda rasguea como una guitarra; al final, el tempo se dispara.")
        val mazurca = obra(cd.tch10, 126.0, "P. I. Tchaikovsky: una mazurca, danza polaca en 3/4 con el acento fuera del primer tiempo.")
        val preBwv935 = obra(cd.bwv935, 76.0, "J. S. Bach: dos voces en 3/8 que se persiguen, casi una invención.")
        val preBwv936 = obra(cd.bwv936, 88.0, "J. S. Bach: dos voces arriba que dialogan sobre un bajo que camina sin parar en corcheas.")
        val paisesLejanos = mut(354, "De países y gentes lejanos, Escenas de niños Op. 15 n.º 1", "R. Schumann", 72.0, "R. Schumann: tres planos sonoros a la vez: melodía, tresillos de acompañamiento y bajo.")
        val mayo = mut(662, "Mayo, querido mayo, Álbum para la juventud Op. 68 n.º 13", "R. Schumann", 52.0, "R. Schumann: una canción tranquila con un acompañamiento ondulante.")
        val folk = rep("grieg-melodia-popular", "Melodía popular, Piezas líricas Op. 12 n.º 5", "E. Grieg", "Grieg Lyric Pieces Op.12 No.5", 88.0,
            "E. Grieg: una melodía noruega armonizada en acordes. Cada voz del acorde tiene que oírse.")
        val tchVals = rep("tchaikovsky-vals-39", "Vals, Álbum para la juventud Op. 39 n.º 8", "P. I. Tchaikovsky", "Tchaikovsky Op.39 No.8", 132.0,
            "P. I. Tchaikovsky: un vals en Mi♭ mayor. La izquierda, «um-pa-pa» ligero; la derecha, elegante.")
        val alondra = rep("tchaikovsky-alondra", "Las estaciones: Marzo (Canto de la alondra), Op. 37a n.º 3", "P. I. Tchaikovsky", "Tchaikovsky The Seasons Op.37a No.3", 50.0,
            "P. I. Tchaikovsky: los trinos y adornos imitan el canto del pájaro: muy ligeros, nunca forzados.")
        val brahms15 = mut(794, "Vals Op. 39 n.º 15 en La♭ mayor", "J. Brahms", 100.0, "J. Brahms: el vals más famoso de Brahms. Terceras y sextas en la melodía y un bajo amplio.")
        // ================================================================== PRIMER TRIMESTRE
        level(1, "Primer trimestre · Bach, Beethoven y la velocidad", "Escalas de cuatro octavas, la primera invención, la Sonata Op. 49 n.º 2 y una sonatina de Diabelli.", "Semanas 1-9") {
            unidad(11, "Escalas de cuatro octavas y la Invención n.º 1",
                "El recorrido completo del teclado y la polifonía de Bach.",
                L(listOf("La escala de Do mayor en cuatro octavas con las dos manos", "Tocar la Invención n.º 1 con cada entrada del motivo clara", "Estudiar la velocidad con el método de los impulsos"),
                    "En las escalas de cuatro octavas, el cuerpo acompaña: inclínate ligeramente hacia el lado al que va la escala, sin mover la banqueta. " +
                        "Para la invención, estudia cada mano por separado con la articulación definitiva antes de juntarlas.",
                    "Escribe una pequeña invención: toma un motivo de cuatro notas, tócalo en la derecha y repítelo en la izquierda una octava más abajo mientras la derecha sigue.",
                    "Las Invenciones" to "Quince piezas a dos voces que Bach escribió para enseñar a sus alumnos «a tocar limpiamente a dos voces» y a «tener buenas ideas». " +
                        "Son la base de toda la polifonía que vendrá: sinfonías a tres voces, preludios y fugas.",
                    "La prueba de acceso" to "Para pasar a las Enseñanzas Profesionales se interpreta un programa de tres o cuatro obras de distintos estilos (normalmente un estudio, una obra barroca, " +
                        "un movimiento de sonata clásica y una obra romántica o moderna), a menudo de memoria. Este curso está pensado para prepararlo.",
                    "Escuela de la velocidad" to "Carl Czerny, alumno de Beethoven y maestro de Liszt, escribió miles de estudios. El Op. 299 trabaja la velocidad de forma progresiva y se estudia en todos los conservatorios.",
                ), MIN,
                listOf(tec(11, 1, ESCALA, "C", TMJ, 72.0, octaves = 4, value = 0.5), tec(11, 2, ARPEGIO, "C", TMJ, 66.0, octaves = 2, value = 0.5)),
                rd("D", listOf(MD, BLANCAS, ALTERNAS), Rh.P4 + Rh.S4 + Rh.PS4, 76.0),
                ear(11, "Intervalos: todos", interval("2m", "2M", "3m", "3M", "4J", "4A", "5J", "6m", "6M", "7m", "7M", "8J", rounds = 16, pass = 12)),
                cz1,
                listOf(ItemKind.BARROCA to inv1, ItemKind.ROMANTICA to ensueno),
                listOf(tchVals, obra(cd.bwv933, 76.0, "J. S. Bach: un pequeño preludio en Do mayor, luminoso y a dos voces.")),
            )
            unidad(12, "Si mayor y la sonata de Beethoven",
                "La tonalidad de cinco sostenidos y el primer movimiento de la Op. 49 n.º 2.",
                L(listOf("La escala y el arpegio de Si mayor", "Tocar tresillos regulares en un Allegro clásico", "Reconocer los acordes de séptima mayor y menor"),
                    "En los tresillos de la sonata, la primera nota de cada grupo marca el pulso, pero sin acento: piensa en grupos de tres que fluyen. " +
                        "Estudia el desarrollo aparte: es donde cambian las tonalidades y se pierde la orientación.",
                    "Toca el tema principal de la sonata en otra tonalidad (por ejemplo, en Do mayor): conocerás mejor sus intervalos.",
                    "Si mayor" to "Cinco sostenidos. Es una escala muy cómoda para la mano: el pulgar cae en Si y Mi (derecha) y la mano descansa sobre las negras. " +
                        "Derecha 1-2-3-1-2-3-4; izquierda 4-3-2-1-4-3-2-1.",
                    "Beethoven y las sonatas «fáciles»" to "Las dos sonatas Op. 49 son obras de juventud que se publicaron sin su permiso. Por su tamaño, son la puerta de entrada a las 32 sonatas de Beethoven.",
                    "Acordes de séptima" to "Séptima de dominante (mayor con séptima menor), séptima mayor (mayor con séptima mayor, suena suave, «jazzística») y séptima menor (menor con séptima menor).",
                ), MIN,
                listOf(tec(12, 1, ESCALA, "B", TMJ, 72.0, octaves = 2), tec(12, 2, ARPEGIO, "B", TMD, 63.0, octaves = 2)),
                rd("B", listOf(MD, QUINTAS, MI), Rh.P4 + Rh.S4, 69.0),
                ear(12, "Acordes de tres y cuatro notas", quality("", "m", "7", "maj7", "m7", "dim")),
                bert3,
                listOf(ItemKind.CLASICA to op49i, ItemKind.ROMANTICA to albumblatt),
                listOf(mut(2021, "Sa taille (Croquis et agaceries)", "E. Satie", 144.0), mut(2024, "Tyrolienne turque (Croquis et agaceries)", "E. Satie", 120.0)),
            )
            unidad(13, "Sol menor y la barcarola",
                "La escala menor de cuatro octavas y el canto sobre el agua.",
                L(listOf("La escala de Sol menor en cuatro octavas", "La escala cromática de dos octavas en corcheas", "Hacer cantar una melodía de barcarola sobre un acompañamiento en 6/8"),
                    "En la barcarola, el acompañamiento de la izquierda es el agua: siempre igual, muy piano, con el pedal cambiando con la armonía. " +
                        "La melodía flota por encima con un sonido redondo, sin golpes.",
                    "Toca la Invención n.º 8 como un canon: una mano empieza y la otra la persigue. Prueba a tocar solo la izquierda y cantar la derecha.",
                    "La barcarola" to "Canción de los gondoleros venecianos: 6/8 tranquilo y un balanceo constante. Mendelssohn, Chopin, Offenbach y Tchaikovsky escribieron barcarolas célebres.",
                    "Romanzas sin palabras" to "Felix Mendelssohn (1809-1847) escribió 48 Lieder ohne Worte en ocho cuadernos: canciones para piano sin texto. Tres de ellas llevan el título de «Canción de góndola veneciana».",
                    "El canon" to "Una imitación estricta y continua: una voz repite exactamente lo que hace otra, un poco después. La Invención n.º 8 empieza como un canon a la octava.",
                ), MIN,
                listOf(tec(13, 1, ESCALA, "Gm", TMJ, 66.0, octaves = 4, value = 0.5), tec(13, 2, CROMATICA, "C", TMJ, 60.0, octaves = 2, value = 0.5)),
                rd("Gm", listOf(MD, BORDON, ALTERNAS), Rh.P3 + Rh.S3, 69.0, beats = 3),
                ear(13, "Melodías en Sol menor", melody(k.scale("Gm", 4, 8), 7)),
                cz2,
                listOf(ItemKind.BARROCA to inv8, ItemKind.ROMANTICA to gondola),
                listOf(mut(2026, "Le porteur de grosses pierres", "E. Satie", 40.0)),
            )
            unidad(14, "La sonatina y el estilo clásico",
                "La transparencia del estilo clásico.",
                L(listOf("Tocar un primer movimiento de sonatina con claridad clásica", "El arpegio de séptima de dominante en cuatro octavas", "Reconocer grados con séptimas"),
                    "En el estilo clásico todo se oye: cada nota desigual de una escala, cada bajo Alberti que suena fuerte. Estudia la melodía de la sonatina sola, cantándola, " +
                        "y el bajo Alberti casi sin peso, con los dedos pegados a las teclas.",
                    "Toca el tema de la sonatina con articulaciones distintas (todo legato, todo staccato, como está escrito) y compara.",
                    "El estilo clásico" to "Claridad, equilibrio y elegancia. Las frases son simétricas, la textura es transparente (melodía y acompañamiento) y la expresión nace del contraste entre temas. " +
                        "El pedal se usa muy poco: la articulación la hacen los dedos.",
                    "Anton Diabelli" to "(1781-1858). Compositor y editor de Viena. Sus sonatinas enseñan en pequeño lo que después pedirán las sonatas de Mozart, que llegan en 1.º de Enseñanzas Profesionales.",
                ), MIN,
                listOf(tec(14, 1, ESCALA, "F", TMJ, 66.0, octaves = 4, value = 0.5), tec(14, 2, ARPEGIO_7, "C", TMJ, 63.0, octaves = 4)),
                rd("C", listOf(MD, BLANCAS, MELODIA_MI), Rh.P4 + Rh.S4 + Rh.SINC4, 76.0),
                ear(14, "Grados con séptima", degrees("I", "ii", "IV", "V", "V7", "vi")),
                cz3,
                listOf(ItemKind.CLASICA to diabelli, ItemKind.MODERNA to gnossienne),
                listOf(mut(239, "Giga en Sol mayor, KV 574", "W. A. Mozart", 120.0), mut(2130, "Gnossienne n.º 2", "E. Satie", 60.0)),
            )
            examen(19, "Examen del primer trimestre",
                "Escalas y arpegios, un estudio, dos obras, primera vista y oído.",
                L(listOf("Demostrar lo trabajado en el trimestre"),
                    "Empieza a tocar de memoria. La memoria más segura combina varias: la del oído, la de los dedos, la visual (la página) y la analítica (saber qué armonía hay en cada compás).",
                    null,
                    "Cómo es el examen" to "Escalas y arpegios de cuatro octavas, un estudio, dos obras de estilos distintos, una lectura a primera vista y una prueba de oído.",
                ), MIN,
                listOf(tec(19, 1, ESCALA, "B", TMJ, 80.0, octaves = 2), tec(19, 2, ARPEGIO, "C", TMJ, 69.0, octaves = 4)),
                listOf(cz1, bert3, cz2, cz3),
                listOf(inv1, ensueno, op49i, albumblatt, inv8, gondola, diabelli, gnossienne),
                rd("B", listOf(BLANCAS), Rh.P4, 66.0),
                ear(19, "Oído: acordes de cuatro notas", quality("", "m", "7", "maj7", "m7", "dim")),
            )
        }
        // ================================================================== SEGUNDO TRIMESTRE
        level(2, "Segundo trimestre · Bemoles, Chopin y Schumann", "Re♭ mayor, los preludios de Chopin, Escenas de niños de Schumann, Grieg y Rameau.", "Semanas 10-18") {
            unidad(21, "Re♭ mayor y los preludios de Chopin",
                "La tonalidad de cinco bemoles y la miniatura romántica.",
                L(listOf("La escala y el arpegio de Re♭ mayor", "Mantener una melodía casi inmóvil sobre acordes cambiantes", "Tocar una invención en 3/8 con semicorcheas continuas"),
                    "En el Preludio en Mi menor, la izquierda cambia una sola nota de cada acorde: escucha cada cambio y deja que el pedal lo una sin mezclar. " +
                        "La melodía, aunque casi no se mueve, debe sentirse como una frase larga hasta el clímax.",
                    "Toca solo los acordes de la izquierda del preludio, muy despacio, y escucha cómo cambia el color en cada compás.",
                    "Re♭ mayor" to "Cinco bemoles. Como Si mayor, es una escala cómoda para la mano: el pulgar en Fa y Do. Derecha: 2-3-1-2-3-4-1-2; izquierda: 3-2-1-4-3-2-1-3.",
                    "Los 24 Preludios" to "Chopin escribió un preludio en cada tonalidad mayor y menor, siguiendo el círculo de quintas, como homenaje al Clave bien temperado de Bach. " +
                        "Algunos duran menos de un minuto: cada uno es un estado de ánimo.",
                ), MIN,
                listOf(tec(21, 1, ESCALA, "Db", TMJ, 69.0, octaves = 2), tec(21, 2, ARPEGIO, "Db", TMD, 63.0, octaves = 2)),
                rd("Db", listOf(MD, BORDON, BLANCAS), Rh.P3 + Rh.S3, 69.0, beats = 3),
                ear(21, "Intervalos (2)", interval("2m", "2M", "3m", "3M", "4J", "4A", "5J", "6m", "6M", "7m", "7M", "8J", rounds = 16, pass = 13)),
                cz4,
                listOf(ItemKind.ROMANTICA to pre4, ItemKind.BARROCA to inv4),
                listOf(pre7),
            )
            unidad(22, "Escenas de niños: los planos sonoros",
                "Melodía, acompañamiento y bajo a la vez, y el último movimiento de la Op. 49 n.º 2.",
                L(listOf("Separar tres planos: melodía, acompañamiento y bajo", "La escala de Mi mayor en cuatro octavas", "Reconocer los acordes de séptima, también la disminuida"),
                    "Para que la voz de arriba cante, el dedo que la toca baja con más peso y un instante antes que los demás (casi imperceptible). Estudia la melodía sola, luego con un solo acompañamiento, luego completa.",
                    "Toca un coral de Bach (en el cancionero o en cualquier libro) destacando una voz distinta cada vez: soprano, contralto, tenor, bajo.",
                    "Las Escenas de niños" to "Schumann compuso en 1838 trece piezas breves que recuerdan la infancia desde los ojos de un adulto. La primera, «De países y gentes lejanos», abre el cuaderno con una melodía muy sencilla.",
                    "La séptima disminuida" to "Tres terceras menores superpuestas (Si-Re-Fa-La♭): divide la octava en cuatro partes iguales. Suena muy tensa y se usa en momentos dramáticos.",
                    "La textura coral" to "Cuatro voces que se mueven a la vez en acordes. Para el pianista el reto es el equilibrio: que cada voz suene como un cantante distinto y la melodía por encima.",
                ), MIN,
                listOf(tec(22, 1, ESCALA, "E", TMJ, 72.0, octaves = 4, value = 0.5), tec(22, 2, ARPEGIO_7, "A", TMJ, 69.0, octaves = 2)),
                rd("E", listOf(MD, QUINTAS, MELODIA_MI), Rh.P4 + Rh.S4, 72.0),
                ear(22, "Acordes de séptima", quality("7", "maj7", "m7", "dim7", rounds = 12, pass = 9)),
                cz26,
                listOf(ItemKind.ROMANTICA to paisesLejanos, ItemKind.CLASICA to op49ii),
                listOf(tchVals),
            )
            unidad(23, "Grieg y Rameau: la música popular",
                "La canción noruega y la danza francesa del siglo XVIII.",
                L(listOf("La escala de La mayor en cuatro octavas", "Acordes con inversiones", "Tocar una melodía popular en acordes y una danza barroca con bajo obstinado"),
                    "En el Tambourin, el bajo es un tamboril: siempre igual, ligero y sin pedal. La melodía, muy articulada, con los mordentes rápidos y precisos.",
                    "Inventa una danza sobre un bajo obstinado de dos notas (La-Mi) repetido, como en el Tambourin.",
                    "La melodía popular" to "Grieg llevó al piano canciones y danzas de Noruega. En la «Melodía popular» del Op. 12 cada nota de la melodía lleva su acorde: la voz de arriba canta y las demás dan el color.",
                    "Jean-Philippe Rameau" to "Compositor francés (1683-1764), contemporáneo de Bach. Sus piezas para clave tienen títulos descriptivos y mucho color; el Tambourin es una de las más conocidas.",
                    "Inversiones de los acordes" to "Un acorde puede tener en el bajo su fundamental (estado fundamental), su tercera (primera inversión) o su quinta (segunda inversión). Las inversiones permiten pasar de un acorde a otro moviendo poco la mano.",
                ), MIN,
                listOf(tec(23, 1, ESCALA, "A", TMJ, 72.0, octaves = 4, value = 0.5), tec(23, 2, ACORDES, "A", TMJ, 76.0)),
                rd("A", listOf(MD, BLANCAS, BORDON), Rh.P3 + Rh.S3, 72.0, beats = 3),
                ear(23, "Ritmos con síncopas y semicorcheas", rhythm("e", "q", "s", "e.", "q.", "h", bars = 2, tempo = 69.0)),
                cz6,
                listOf(ItemKind.ROMANTICA to folk, ItemKind.BARROCA to tambourin),
                listOf(mut(414, "Les tendres plaintes", "J.-Ph. Rameau", 80.0), mut(898, "Rumores de la Caleta (Recuerdos de viaje)", "I. Albéniz", 60.0,
                    "I. Albéniz: una malagueña. Un reto para quien quiera ir más allá.")),
            )
            unidad(24, "Los pequeños preludios y Schumann dramático",
                "Armonía en la polifonía y los contrastes del teatro.",
                L(listOf("La escala de La menor armónica en cuatro octavas", "La escala cromática en corcheas", "Repetir melodías de ocho notas"),
                    "Analiza la armonía del preludio de Bach escribiendo encima de cada compás el acorde que dibujan las dos voces. " +
                        "Saberlo te ayudará a memorizarla.",
                    "Toca solo las notas del bajo del preludio y canta la armonía.",
                    "Polifonía armónica" to "En muchas obras de Bach, las voces quebradas dibujan acordes: hay una armonía «escondida» que guía el fraseo. Las progresiones por quintas (La-Re-Sol-Do…) son su columna vertebral.",
                    "Schumann y el teatro" to "«Ecos del teatro» es una pequeña escena de ópera: un tutti orquestal, una voz que canta, un final dramático. Piensa en instrumentos al tocar.",
                ), MIN,
                listOf(tec(24, 1, ESCALA, "Am", TMJ, 72.0, octaves = 4, value = 0.5), tec(24, 2, CROMATICA, "C", TMJ, 66.0, octaves = 2, value = 0.5)),
                rd("Am", listOf(MD, MI, ALTERNAS), Rh.P2 + Rh.S2 + Rh.SINC2, 69.0, beats = 2),
                ear(24, "Repetir melodías de ocho notas", melody(k.scale("C", 4, 8), 8)),
                bert4,
                listOf(ItemKind.BARROCA to preBwv935, ItemKind.ROMANTICA to ecos),
                listOf(mut(692, "Scheherazade, Álbum para la juventud Op. 68 n.º 32", "R. Schumann", 64.0), mut(784, "Knecht Ruprecht, Álbum para la juventud Op. 68 n.º 12", "R. Schumann", 126.0)),
            )
            examen(29, "Examen del segundo trimestre",
                "Escalas, un estudio, dos obras, primera vista y oído.",
                L(listOf("Demostrar lo trabajado en el trimestre"),
                    "Toca el programa de memoria, al menos una obra. Ensaya también el principio de cada obra «en frío», sin calentar.",
                    null,
                    "Cómo es el examen" to "Escalas de cuatro octavas, un estudio, dos obras de estilos distintos, una lectura a primera vista y una prueba de oído.",
                ), MIN,
                listOf(tec(29, 1, ESCALA, "Db", TMJ, 76.0, octaves = 2), tec(29, 2, ESCALA, "E", TMJ, 76.0, octaves = 4, value = 0.5)),
                listOf(cz4, cz26, cz6, bert4),
                listOf(pre4, inv4, paisesLejanos, op49ii, folk, tambourin, preBwv935, ecos),
                rd("Db", listOf(BORDON), Rh.P4, 66.0),
                ear(29, "Oído: acordes de séptima", quality("7", "maj7", "m7", "dim7")),
            )
        }
        // ================================================================== TERCER TRIMESTRE
        level(3, "Tercer trimestre · El programa de la prueba de acceso", "Schumann, Tchaikovsky, Brahms, Bach, Chopin y el simulacro de la prueba.", "Semanas 19-28") {
            unidad(31, "El cantabile: Schumann y Tchaikovsky",
                "La canción de mayo y los trinos de la alondra.",
                L(listOf("Mantener una melodía lenta y cantabile sin pedal excesivo", "La escala de Si♭ mayor en cuatro octavas", "Reconocer los grados ii7 e Imaj7"),
                    "Las piezas lentas son las más difíciles de mantener: piensa en el pulso de corchea aunque la melodía vaya en negras. Que el acompañamiento nunca tape la melodía.",
                    "Escribe un texto para la melodía de «Mayo, querido mayo» y cántalo mientras tocas.",
                    "El tempo lento" to "Cuanto más lenta es una pieza, más se oye cada nota: en ella se mide la calidad del sonido. Escucha cómo se apaga cada nota larga y entra en la siguiente al mismo nivel.",
                    "Los grados ii7 e Imaj7" to "El ii7 es el acorde del segundo grado con su séptima (Re-Fa-La-Do en Do mayor): prepara el V7. El Imaj7 es el de la tónica con séptima mayor " +
                        "(Do-Mi-Sol-Si): es reposo, pero con un color más suave que el I solo.",
                    "Los trinos" to "En el siglo XIX el trino empieza en la nota real. Debe ser rápido pero no apresurado: más vale un trino de menos notas y regular que uno rápido y desigual.",
                ), MIN,
                listOf(tec(31, 1, ESCALA, "Bb", TMJ, 72.0, octaves = 4, value = 0.5), tec(31, 2, ARPEGIO, "Gm", TMJ, 66.0, octaves = 2, value = 0.5)),
                rd("Bb", listOf(MD, BLANCAS, ALTERNAS), Rh.P4 + Rh.S4 + Rh.PS4, 72.0),
                ear(31, "Grados con séptimas (2)", degrees("I", "Imaj7", "ii7", "IV", "V7", "vi")),
                lem12,
                listOf(ItemKind.ROMANTICA to mayo, ItemKind.ROMANTICA to alondra),
                listOf(mut(1398, "Las estaciones: Febrero (Carnaval), Op. 37a", "P. I. Tchaikovsky", 72.0), mut(1171, "Las estaciones: Enero (Junto al fuego), Op. 37a", "P. I. Tchaikovsky", 72.0)),
            )
            unidad(32, "Bach y Chopin: tres voces y acordes",
                "El bajo que camina y los acordes del preludio en Do menor.",
                L(listOf("La escala de Si menor en cuatro octavas", "Notas dobles (terceras) en la derecha", "Destacar la voz superior de una serie de acordes"),
                    "En el Preludio en Do menor, baja las dos manos a la vez con el peso del brazo y deja que el quinto dedo de la derecha lleve un poco más. En el de Bach, estudia el bajo solo hasta que camine sin acentos.",
                    "Toca solo la voz de arriba del Preludio en Do menor y canta la frase entera de un aliento.",
                    "Un preludio de trece compases" to "El Preludio Op. 28 n.º 20 de Chopin es una pequeña marcha fúnebre: cada frase baja un escalón de volumen. " +
                        "Rachmaninov escribió sobre él un gran ciclo de variaciones.",
                    "Notas dobles" to "Terceras y sextas en una mano. Los dos dedos bajan a la vez y la mano entera hace el gesto; en las escalas en terceras, el legato solo es posible en la voz superior.",
                ), MIN,
                listOf(tec(32, 1, ESCALA, "Bm", TMJ, 72.0, octaves = 4, value = 0.5), tec(32, 2, ARPEGIO_7, "E", TMJ, 69.0, octaves = 2)),
                rd("Bm", listOf(MD, BORDON, MI), Rh.P4 + Rh.S4 + Rh.SINC4, 69.0),
                ear(32, "Intervalos (3)", interval("2m", "2M", "3m", "3M", "4J", "4A", "5J", "6m", "6M", "7m", "7M", "8J", rounds = 16, pass = 14)),
                terceras,
                listOf(ItemKind.BARROCA to preBwv936, ItemKind.ROMANTICA to pre20),
                listOf(mut(2088, "Sonata en Re mayor", "D. Scarlatti", 108.0), pre7),
            )
            unidad(33, "Brahms y el vals",
                "El sonido amplio de Brahms y la «Canción napolitana» de Tchaikovsky.",
                L(listOf("La escala de La♭ mayor en cuatro octavas", "Tocar una melodía en terceras y sextas legato", "Reconocer de oído los ocho tipos de acorde"),
                    "En el vals de Brahms, la melodía en terceras y sextas se toca con la voz de arriba ligada y la de abajo lo más ligada posible; el pedal ayuda, pero cambiándolo con cada armonía.",
                    "Toca la melodía del vals solo con la voz superior y después añade la inferior.",
                    "Johannes Brahms" to "Compositor alemán (1833-1897). Sus 16 valses Op. 39 se escribieron para piano a cuatro manos; él mismo los arregló para piano solo. El n.º 15 es uno de los más populares.",
                    "Todos los acordes" to "De tres notas: mayor, menor, disminuido (dos terceras menores) y aumentado (dos terceras mayores). De cuatro: séptima de dominante, séptima mayor, séptima menor " +
                        "y séptima disminuida. Para reconocerlos, decide primero si el acorde está en reposo o en tensión, y después si es claro u oscuro.",
                ), MIN,
                listOf(tec(33, 1, ESCALA, "Ab", TMJ, 69.0, octaves = 4, value = 0.5), tec(33, 2, ARPEGIO, "Ab", TMJ, 63.0, octaves = 2)),
                rd("Ab", listOf(MD, BLANCAS, BORDON), Rh.P3 + Rh.S3, 72.0, beats = 3),
                ear(33, "Acordes: todos", quality("", "m", "7", "maj7", "m7", "dim", "dim7", "aug", rounds = 14, pass = 10)),
                lem39,
                listOf(ItemKind.ROMANTICA to brahms15, ItemKind.ROMANTICA to napolitana),
                listOf(mut(2164, "Vals Op. 39 n.º 10", "J. Brahms", 160.0)),
            )
            unidad(34, "El programa de la prueba",
                "Una mazurca, la Invención n.º 14 y todo el programa a punto.",
                L(listOf("Preparar un programa completo de memoria", "La escala cromática de cuatro octavas", "El arpegio de séptima de dominante de Re♭ mayor"),
                    "Ensaya el programa completo al menos dos veces por semana, sin parar, como en una audición. Entre medias, estudia solo los pasajes que fallan en esas pasadas.",
                    "Organiza una pequeña audición en casa: toca el programa entero delante de alguien.",
                    "El programa" to "Un estudio, una obra barroca, un movimiento de sonata clásica y una obra romántica o moderna. Elige obras que te permitan mostrar sonidos y caracteres distintos.",
                    "El grado iii" to "El acorde del tercer grado: en Do mayor, Mi-Sol-Si, un acorde menor. Comparte dos notas con el I y otras dos con el V, por eso es el más " +
                        "difícil de reconocer. Con él ya están los seis grados mayores y menores.",
                    "La memoria" to "Para asegurar la memoria, empieza la obra desde varios puntos (cada sección), toca cada mano sola de memoria y escribe la armonía. Si en el examen te pierdes, sigue desde la sección siguiente.",
                ), MIN,
                listOf(tec(34, 1, CROMATICA, "C", TMJ, 66.0, octaves = 4, value = 0.5), tec(34, 2, ARPEGIO_7, "Db", TMJ, 63.0, octaves = 2)),
                rd("Db", listOf(MD, QUINTAS, ALTERNAS), Rh.P4 + Rh.S4 + Rh.PS4, 69.0),
                ear(34, "Grados: todos", degrees("I", "ii", "iii", "IV", "V", "V7", "vi", rounds = 14, pass = 10)),
                lem50,
                listOf(ItemKind.ROMANTICA to mazurca, ItemKind.BARROCA to inv14),
                listOf(mut(1622, "Aria «Warum betrübst du dich»", "J. S. Bach (Cuaderno de Ana Magdalena)", 60.0)),
            )
            examen(39, "Prueba de acceso (simulacro)",
                "Escalas y arpegios, un estudio, dos obras, primera vista y oído: el nivel de acceso a las Enseñanzas Profesionales.",
                L(listOf("Demostrar todo lo de las Enseñanzas Básicas"),
                    "Prepáralo como la prueba real: programa de memoria, una pasada completa diaria la última semana y descanso el día anterior.",
                    "Al aprobar, sigue con 1.º de Enseñanzas Profesionales.",
                    "Cómo es la prueba" to "Escalas, arpegios y cromática de cuatro octavas, un estudio, dos obras de estilos distintos, una lectura a primera vista y una prueba de oído. " +
                        "En una prueba real se piden tres o cuatro obras: elige las demás del repertorio del curso.",
                ), MIN,
                listOf(tec(39, 1, ESCALA, "Ab", TMJ, 76.0, octaves = 4, value = 0.5), tec(39, 2, ARPEGIO, "E", TMJ, 69.0, octaves = 4), tec(39, 3, CROMATICA, "C", TMJ, 72.0, octaves = 4, value = 0.5)),
                listOf(lem12, terceras, lem39, lem50),
                listOf(mayo, alondra, preBwv936, pre20, brahms15, napolitana, mazurca, inv14, inv1, diabelli, op49i, op49ii),
                rd("Ab", listOf(BLANCAS), Rh.P4, 66.0),
                ear(39, "Oído: acordes", quality("", "m", "7", "maj7", "m7", "dim", "dim7", "aug", rounds = 14, pass = 10)),
            )
        }
    }
}
