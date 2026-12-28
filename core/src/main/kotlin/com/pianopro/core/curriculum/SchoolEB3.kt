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
import com.pianopro.core.technique.TechniqueHands.MI as TMI
import com.pianopro.core.technique.TechniqueHands.MJ as TMJ
import com.pianopro.core.technique.TechniqueType.ACORDES
import com.pianopro.core.technique.TechniqueType.ARPEGIO
import com.pianopro.core.technique.TechniqueType.ARPEGIO_7
import com.pianopro.core.technique.TechniqueType.CROMATICA
import com.pianopro.core.technique.TechniqueType.ESCALA
import com.pianopro.core.technique.TechniqueType.ESCALA_CONTRARIA
import com.pianopro.core.technique.TechniqueType.ESTUDIO

/**
 * Escuela PianoPRO · 3.º de Enseñanzas Básicas.
 * Tonalidades hasta cuatro alteraciones, la menor melódica, el arpegio de séptima de dominante, la cromática con las dos manos y los ornamentos;
 * estudios de Burgmüller (Op. 100), Czerny, Lemoine y Bertini; pequeños preludios de Bach, Händel, Kuhlau, Haydn y Beethoven,
 * Álbum para la juventud de Schumann, Grieg, Chopin, Tchaikovsky, Satie y Bartók.
 */
object SchoolEB3 {
    const val ID = "esc3"
    private val k = SchoolKit(ID, "3.º de Enseñanzas Básicas")
    private val cd = CurriculumData
    private const val MIN = 45
    private const val BURG = "F. Burgmüller (25 estudios fáciles Op. 100)"
    private const val SCH = "R. Schumann"

    val course: UnitCourse by lazy {
        val b = UnitBuilder(ID)
        b.build()
        UnitCourse(
            ID, "Escuela PianoPRO · 3.º de Enseñanzas Básicas",
            "Tercer curso: pequeños preludios de Bach, sonatinas completas y el estudio de carácter",
            "El tercer curso de las Enseñanzas Básicas. Tres trimestres de cuatro unidades (unas dos semanas cada una, en sesiones de unos 45 minutos) " +
                "y un examen al final de cada trimestre. Escalas y arpegios con las dos manos hasta cuatro alteraciones, la escala menor melódica, " +
                "el arpegio de séptima de dominante, la cromática con las dos manos y los ornamentos. Los estudios de Burgmüller Op. 100 son el eje técnico del curso; " +
                "el repertorio, los pequeños preludios de Bach y las suites de Händel, sonatinas completas de Kuhlau, Haydn y Beethoven, " +
                "el Álbum para la juventud de Schumann, Grieg, el Vals en La menor de Chopin, Satie y Bartók.",
            "Para quien ha terminado 2.º de Enseñanzas Básicas.",
            "Lecturas originales de PianoPRO; partituras de Mutopia (dominio público, con PDF) y transcripciones del conjunto PDMX (CC0 / dominio público).",
            dailyMinutes = MIN,
            levels = b.levels.toList(),
        )
    }

    private fun UnitBuilder.build() = with(k) {
        fun burg(id: Int, n: Int, title: String, tempo: Double, note: String) = mut(id, "$title, Op. 100 n.º $n", BURG, tempo, note)
        val bergeronnette = burg(222, 11, "La bergeronnette (La lavandera)", 120.0, "Un estudio de agilidad ligera: las semicorcheas, con los dedos cerca de la tecla.")
        val styrienne = burg(225, 14, "La styrienne (La estiria)", 132.0, "Un vals campesino austríaco: el acompañamiento, ligero; la melodía, con las apoyaturas que la adornan.")
        val ballade = burg(227, 15, "Ballade (Balada)", 104.0, "Agitato: staccato en la izquierda y acentos dramáticos. Contraste con la sección central en mayor.")
        val inquietude = burg(230, 18, "Inquiétude (Inquietud)", 132.0, "Grupos de semicorcheas que pasan de una mano a otra, con matices muy rápidos.")
        val consolation = burg(224, 13, "Consolation (Consuelo)", 112.0, "Un estudio de cantabile: melodía y acompañamiento en la misma mano.")
        val chasse = burg(220, 9, "La chasse (La caza)", 160.0, "En 6/8 rápido: las trompas de caza en terceras y sextas, staccato.")
        val douce = burg(228, 16, "Douce plainte (Dulce lamento)", 104.0, "La melodía en la mano izquierda, muy legato, bajo los acordes de la derecha.")
        val babillarde = burg(229, 17, "La babillarde (La parlanchina)", 108.0, "Notas repetidas y staccato muy ligero.")
        val adieu = burg(223, 12, "L'adieu (La despedida)", 120.0, "Melodía expresiva sobre semicorcheas continuas en la izquierda.")
        val pre924 = mut(1028, "Pequeño preludio en Do mayor, BWV 924", "J. S. Bach", 72.0, "J. S. Bach: del Cuaderno para Wilhelm Friedemann. Acordes quebrados en la derecha sobre un bajo que avanza.")
        val pre999 = mut(493, "Pequeño preludio en Do menor, BWV 999", "J. S. Bach", 69.0, "J. S. Bach: escrito para laúd. Arpegios continuos; el bajo, en notas largas, sostiene la armonía.")
        val applicatio = mut(66, "Applicatio, BWV 994", "J. S. Bach", 80.0, "J. S. Bach: la primera pieza del Cuaderno para Wilhelm Friedemann, con la digitación escrita por el propio Bach.")
        val airHandel = mut(165, "Aria en Fa mayor (Colección Aylesford)", "G. F. Händel", 92.0, "G. F. Händel: una aria con ornamentos.")
        val allemande = mut(166, "Allemande en La menor (Colección Aylesford)", "G. F. Händel", 72.0, "G. F. Händel: una allemande, la danza lenta y seria que abre las suites barrocas.")
        val minuetoHandel = mut(168, "Minueto en La menor (Colección Aylesford)", "G. F. Händel", 80.0, "G. F. Händel: un minueto a dos voces. Cada voz, con su propia articulación.")
        val jinete = mut(655, "El jinete salvaje, Álbum para la juventud Op. 68 n.º 8", SCH, 132.0, "R. Schumann: la melodía salta de la derecha a la izquierda. Staccato y sforzandi.")
        val segadores = mut(663, "Canción de los segadores, Álbum para la juventud Op. 68 n.º 18", SCH, 110.0, "R. Schumann: Canción de los segadores. En 6/8, con la melodía en acordes.")
        val pesar = mut(676, "Primer pesar, Álbum para la juventud Op. 68 n.º 16", SCH, 84.0, "R. Schumann: Primer pesar. La melodía pasa de una voz a otra; las ligaduras cortas dibujan los sollozos.")
        val siciliana = mut(783, "Siciliana, Álbum para la juventud Op. 68 n.º 11", SCH, 100.0, "R. Schumann: la danza siciliana en 6/8, con su ritmo con puntillo.")
        val gym2 = mut(38, "Gymnopédie n.º 2", "E. Satie", 66.0, "E. Satie: el mismo mundo de la primera, con armonías más inesperadas.")
        val arietta = rep("grieg-arietta", "Arietta, Piezas líricas Op. 12 n.º 1", "E. Grieg", "Grieg Lyric Pieces Op.12 No.1", 100.0,
            "E. Grieg: la primera de las Piezas líricas. La melodía, con el quinto dedo, por encima de un acompañamiento de semicorcheas muy suave.")
        val bertini = rep("bertini-29-01", "Estudio Op. 29 n.º 1", "H. Bertini", "Bertini Op.29", 120.0, "H. Bertini: un estudio de escalas repartidas entre las dos manos.")
        val beetFa = rep("beethoven-sonatina-fa", "Sonatina en Fa mayor, Anh. 5 n.º 2 (Allegro assai)", "L. van Beethoven (atrib.)", "Beethoven Sonatina F major Anh.5 No.2", 88.0,
            "Atribuida a Beethoven: el primer movimiento, vivo y con escalas brillantes.")
        val chopinVals = rep("chopin-vals-la-menor", "Vals en La menor, B. 150 (póstumo)", "F. Chopin", "Chopin Waltz A minor B.150", 100.0,
            "F. Chopin: el vals más sencillo de Chopin. Rubato discreto, pedal en cada compás y la melodía muy cantada.")
        val haydnXvi8 = rep("haydn-sonata-sol-xvi8", "Sonata en Sol mayor, Hob. XVI:8 (completa)", "J. Haydn", "Haydn Sonata Hob.XVI:8", 100.0,
            "J. Haydn: una sonata pequeña de cuatro movimientos. Tócala entera, cuidando el carácter de cada uno.")
        // ================================================================== PRIMER TRIMESTRE
        level(1, "Primer trimestre · Cuatro sostenidos y la séptima de dominante", "Mi mayor, el arpegio de séptima, Do menor y los ornamentos.", "Semanas 1-9") {
            unidad(11, "Mi mayor y el estudio de agilidad",
                "La tonalidad de cuatro sostenidos y los dedos ligeros.",
                L(listOf("La escala y el arpegio de Mi mayor", "Tocar semicorcheas rápidas y ligeras", "Un pequeño preludio de Bach"),
                    "Para la agilidad, trabaja por impulsos: toca cada grupo de cuatro semicorcheas como un solo gesto rápido y para en la primera nota del grupo siguiente. " +
                        "Luego une los grupos de dos en dos. Con el metrónomo, sube solo cuando todo esté limpio.",
                    "Inventa un preludio como el de Bach: elige cuatro acordes y tócalos arpegiados, siempre con el mismo dibujo.",
                    "Mi mayor" to "Cuatro sostenidos: Fa♯, Do♯, Sol♯ y Re♯. Digitación como en Do. Los dedos 2, 3 y 4 caen en las negras: la mano se adelanta sobre el teclado.",
                    "El pequeño preludio" to "Bach escribió pequeños preludios para la formación de sus hijos y alumnos: cada uno trabaja un problema concreto (acordes quebrados, dos voces, arpegios). " +
                        "Son el paso previo a las Invenciones.",
                    "Peso y ligereza" to "En los pasajes rápidos el brazo no empuja: acompaña. Los dedos hacen un movimiento pequeño desde la articulación de la mano, cerca de las teclas.",
                ), MIN,
                listOf(tec(11, 1, ESCALA, "E", TMJ, 72.0, octaves = 2), tec(11, 2, ARPEGIO, "E", TMD, 66.0, octaves = 2)),
                rd("E", listOf(MD, BLANCAS, ALTERNAS), Rh.P4 + Rh.S4, 72.0),
                ear(11, "Intervalos: todos hasta la octava", interval("2m", "2M", "3m", "3M", "4J", "4A", "5J", "6m", "6M", "7m", "7M", "8J", rounds = 14, pass = 10)),
                bergeronnette,
                listOf(ItemKind.BARROCA to pre924, ItemKind.ROMANTICA to jinete),
                listOf(obra(cd.courant, 120.0), obra(cd.lem5, 112.0), mut(2132, "Enfantillages pittoresques", "E. Satie", 100.0)),
            )
            unidad(12, "La séptima de dominante",
                "El acorde que pide resolver: arpegio y reconocimiento.",
                L(listOf("El arpegio de séptima de dominante de Do mayor", "Reconocer el acorde de séptima", "Tocar el primer movimiento de una sonatina de Kuhlau"),
                    "En el arpegio de séptima, la mano tiene cuatro notas por octava (Sol-Si-Re-Fa): los dedos 1-2-3-4, y el pulgar pasa después del 4. " +
                        "Escucha cómo el acorde pide ir a Do y termina siempre resolviéndolo.",
                    "Toca la cadencia I-V7-I en las tonalidades que conoces, con el acorde de séptima en la derecha.",
                    "La séptima de dominante" to "El acorde del quinto grado con una séptima menor añadida: en Do mayor, Sol-Si-Re-Fa. Se escribe G7 en cifrado y V7 como grado. Contiene un tritono (Si-Fa) que " +
                        "se resuelve en la tercera del acorde de tónica (Do-Mi): es el motor de la armonía tonal.",
                    "Friedrich Kuhlau" to "Compositor alemán afincado en Dinamarca (1786-1832). Sus sonatinas, más largas y brillantes que las de Clementi, son el siguiente paso hacia Mozart y Beethoven.",
                ), MIN,
                listOf(tec(12, 1, ARPEGIO_7, "C", TMD, 63.0, octaves = 2), tec(12, 2, ESCALA, "A", TMJ, 63.0, octaves = 2, value = 0.5)),
                rd("A", listOf(MD, QUINTAS, MI), Rh.P2 + Rh.S2, 72.0, beats = 2),
                ear(12, "Acordes: mayor, menor, séptima o disminuido", quality("", "m", "7", "dim")),
                styrienne,
                listOf(ItemKind.CLASICA to obra(cd.kuhlauAllegro, 112.0, "F. Kuhlau, Sonatina Op. 20 n.º 1: el primer movimiento. Brillo en las escalas y equilibrio entre las manos."),
                    ItemKind.ROMANTICA to segadores),
                listOf(obra(cd.tchFrench, 70.0), obra(cd.lem4, 112.0), mut(788, "Pieza n.º 26, Álbum para la juventud Op. 68", SCH, 76.0)),
            )
            unidad(13, "Do menor y la escala melódica",
                "Las tres formas de la escala menor y el carácter dramático.",
                L(listOf("La escala de Do menor armónica con las dos manos", "Distinguir la menor natural, armónica y melódica", "Tocar un arpegio continuo con el bajo sostenido"),
                    "En el preludio BWV 999, la izquierda toca una sola nota por compás que tiene que durar: no la sueltes. La derecha, ligera y uniforme, dibuja la armonía.",
                    "Toca la escala de Do menor en sus tres formas, seguidas, y canta la diferencia.",
                    "Do menor" to "Tres bemoles (relativo de Mi♭ mayor). La tonalidad «heroica» y dramática de Beethoven (Patética, Quinta sinfonía).",
                    "La menor melódica" to "Al subir, sexto y séptimo grados elevados (La♮ y Si♮ en Do menor); al bajar, la menor natural. Evita la segunda aumentada de la armónica y suena más fluida: " +
                        "es la que usan las melodías.",
                ), MIN,
                listOf(tec(13, 1, ESCALA, "Cm", TMJ, 69.0, octaves = 2), tec(13, 2, ESTUDIO, "C", TMJ, 72.0, pattern = 3)),
                rd("Cm", listOf(MD, BORDON, ALTERNAS), Rh.P3 + Rh.S3, 72.0, beats = 3),
                ear(13, "Melodías en Do menor", melody(k.scale("Cm", 4, 8), 6)),
                obra(cd.lem17, 112.0, "H. Lemoine: estudio de agilidad en las dos manos."),
                listOf(ItemKind.BARROCA to pre999, ItemKind.ROMANTICA to ballade),
                listOf(obra(cd.anh121, 100.0), obra(cd.sch6, 76.0), obra(cd.bfc8, 104.0)),
            )
            unidad(14, "Los ornamentos y la sonatina de Beethoven",
                "Trinos, mordentes y grupetos; la escala cromática con las dos manos.",
                L(listOf("Tocar mordentes y trinos a tiempo", "La escala cromática con las dos manos", "El primer movimiento de una sonatina atribuida a Beethoven"),
                    "Los ornamentos se estudian primero despacio y medidos (por ejemplo, un trino como cuatro semicorcheas exactas) y luego se aceleran. " +
                        "Siempre en su sitio: el adorno no puede retrasar el pulso.",
                    "Adorna tú una melodía sencilla de las lecturas con mordentes en las notas largas.",
                    "Ornamentos" to "Mordente: la nota, la de al lado y la nota otra vez, muy rápido. Trino: alternancia rápida con la nota superior (en el Barroco empieza por arriba; en el siglo XIX, por la nota real). " +
                        "Grupeto: cuatro notas que rodean a la principal. Apoyatura: una nota de adorno que «se apoya» antes de la real y le roba parte de su valor.",
                    "Escala cromática con las dos manos" to "En movimiento paralelo, las dos manos usan la misma digitación invertida: el 3 de ambas en las negras. Empieza por movimiento contrario desde Re: las manos son simétricas.",
                ), MIN,
                listOf(tec(14, 1, CROMATICA, "C", TMJ, 66.0), tec(14, 2, ESTUDIO, "F", TMJ, 80.0, pattern = 7)),
                rd("F", listOf(MD, BLANCAS, MELODIA_MI), Rh.P4 + Rh.PS4, 72.0, focus = Rh.PS4),
                ear(14, "Ritmos con semicorcheas y puntillo", rhythm("q", "e", "s", "e.", "h", bars = 2, tempo = 66.0)),
                obra(cd.czerny840b[5], 84.0, "C. Czerny, Op. 840: estudio melódico."),
                listOf(ItemKind.CLASICA to beetFa, ItemKind.BARROCA to airHandel),
                listOf(mut(167, "Passepied (Colección Aylesford)", "G. F. Händel", 80.0), obra(cd.tchSoldiers, 112.0), obra(cd.bfc10, 120.0),
                    rep("haydn-minueto-sol", "Minueto en Sol mayor", "J. Haydn", "Haydn Minuet G major", 100.0, "J. Haydn: un minueto clásico. Articulación clara y ornamentos ligeros.")),
            )
            examen(19, "Examen del primer trimestre",
                "Escalas y arpegios, un estudio, dos obras, primera vista y oído.",
                L(listOf("Demostrar lo trabajado en el trimestre"),
                    "Elige un estudio de Burgmüller y dos obras de épocas distintas. Practica la primera página de cada una «en frío», sin calentar, para acostumbrarte a la situación de examen.",
                    null,
                    "Cómo es el examen" to "Escala, arpegio de séptima, un estudio, dos obras de estilos distintos, una lectura a primera vista y una prueba de oído.",
                ), MIN,
                listOf(tec(19, 1, ESCALA, "E", TMJ, 76.0, octaves = 2), tec(19, 2, ARPEGIO_7, "C", TMD, 69.0, octaves = 2)),
                listOf(bergeronnette, styrienne, obra(cd.lem17, 112.0), obra(cd.czerny840b[5], 84.0)),
                listOf(pre924, jinete, obra(cd.kuhlauAllegro, 112.0), segadores, pre999, ballade, beetFa, airHandel),
                rd("Cm", listOf(BORDON), Rh.P4, 66.0),
                ear(19, "Oído: acordes", quality("", "m", "7", "dim")),
            )
        }
        // ================================================================== SEGUNDO TRIMESTRE
        level(2, "Segundo trimestre · Danzas, cantos y cacerías", "Fa♯ menor, La♭ mayor, la suite barroca, Grieg y la imitación.", "Semanas 10-18") {
            unidad(21, "Fa♯ menor y la suite barroca",
                "La suite de danzas y una tonalidad de tres sostenidos en menor.",
                L(listOf("La escala y el arpegio de Fa♯ menor", "Conocer las danzas de la suite barroca", "Tocar semicorcheas repartidas entre las manos"),
                    "En «Inquiétude», el paso de las semicorcheas de una mano a otra tiene que ser invisible: estudia solo el relevo (las dos últimas notas de una mano y las dos primeras de la otra).",
                    "Escucha una suite de Bach o Händel completa y fíjate en el carácter de cada danza.",
                    "La suite" to "Una colección de danzas en la misma tonalidad: allemande (moderada, en 4/4), courante (viva, en 3/4), sarabande (lenta y solemne, en 3/4) y giga (rápida, en 6/8), " +
                        "con danzas añadidas como el minueto, la gavota o la bourrée.",
                    "Fa♯ menor" to "Relativo de La mayor (tres sostenidos). En la armónica aparece Mi♯, que en el teclado es la tecla de Fa.",
                ), MIN,
                listOf(tec(21, 1, ESCALA, "F#m", TMJ, 66.0, octaves = 2), tec(21, 2, ARPEGIO, "F#m", TMD, 63.0, octaves = 2)),
                rd("F#m", listOf(MD, BLANCAS, MI), Rh.P4 + Rh.S4, 69.0),
                ear(21, "Intervalos (2)", interval("2m", "2M", "3m", "3M", "4J", "4A", "5J", "6m", "6M", "7m", "7M", "8J", rounds = 14, pass = 11)),
                inquietude,
                listOf(ItemKind.ROMANTICA to siciliana, ItemKind.BARROCA to allemande),
                listOf(mut(164, "Minueto en Fa menor (Colección Aylesford)", "G. F. Händel", 60.0), mut(2020, "Son binocle (Sus anteojos)", "E. Satie", 120.0), obra(cd.lem7, 132.0)),
            )
            unidad(22, "La♭ mayor y el cantabile",
                "Hacer cantar el piano: la melodía por encima del acompañamiento.",
                L(listOf("La escala de La♭ mayor", "Destacar la melodía con el quinto dedo dentro de la misma mano", "Reconocer el grado V7"),
                    "Para que la melodía cante dentro de la misma mano, inclina ligeramente la mano hacia el lado de la melodía y deja que ese dedo lleve más peso. " +
                        "Estudia primero la melodía sola, luego el acompañamiento solo y muy piano, y por último juntos.",
                    "Toca la melodía de la Arietta de Grieg cantándola a la vez: tu voz te dice dónde respira la frase.",
                    "La♭ mayor" to "Cuatro bemoles: Si♭, Mi♭, La♭ y Re♭. Derecha: 3-4-1-2-3-1-2-3; izquierda: 3-2-1-4-3-2-1-3.",
                    "Edvard Grieg" to "Compositor noruego (1843-1907). Sus 66 Piezas líricas, en diez cuadernos, son pequeños poemas pianísticos con el color de la música popular de Noruega.",
                    "El cantabile" to "El ideal del piano romántico: imitar la voz humana. Una nota larga en el piano solo puede disminuir; la siguiente debe entrar al nivel en que se ha quedado la anterior para que la línea no se rompa.",
                ), MIN,
                listOf(tec(22, 1, ESCALA, "Ab", TMD, 66.0, octaves = 2, note = "Derecha: el 4 en Si♭."), tec(22, 2, ESCALA, "Ab", TMI, 66.0, octaves = 2)),
                rd("Ab", listOf(MD, BORDON, BLANCAS), Rh.P3, 72.0, beats = 3),
                ear(22, "Grados: I, IV, V, V7 o vi", degrees("I", "IV", "V", "V7", "vi")),
                consolation,
                listOf(ItemKind.ROMANTICA to arietta, ItemKind.CLASICA to obra(cd.kuhlauAndante, 66.0, "F. Kuhlau, Sonatina Op. 20 n.º 1: el Andante. Una melodía de ópera: que cante por encima del acompañamiento.")),
                listOf(mut(2032, "Oración de la mañana, Op. 39 n.º 1", "P. I. Tchaikovsky", 62.0), mut(1622, "Aria «Warum betrübst du dich»", "J. S. Bach (Cuaderno de Ana Magdalena)", 60.0)),
            )
            unidad(23, "El 6/8 rápido: la caza",
                "Las terceras y sextas paralelas y el ritmo de giga.",
                L(listOf("Tocar terceras y sextas en staccato", "La escala de Si♭ mayor con las dos manos", "Sentir el 6/8 en dos pulsos a tempo rápido"),
                    "Las notas dobles (terceras, sextas) se tocan con la mano como una unidad: los dos dedos bajan exactamente a la vez. Estúdialas primero lentas, buscando la simultaneidad, y después con impulso desde la muñeca.",
                    "Toca la escala de Do mayor en terceras con la derecha (1-3, 2-4, 3-5…), muy despacio.",
                    "Las trompas de caza" to "Un recurso clásico: dos voces en terceras y sextas paralelas que imitan las trompas que se usaban en las cacerías. Aparece en Haydn, Mozart, Schumann o Burgmüller.",
                    "La giga" to "Danza rápida en 6/8 o 12/8 que cierra las suites barrocas. En el 6/8 rápido el pulso es la negra con puntillo: piensa en dos, no en seis.",
                    "La melodía en el bajo" to "En «El alegre campesino» de Schumann la melodía está en la izquierda: canta con todo el peso del brazo, y la derecha acompaña, muy suave. Después se le une la derecha.",
                ), MIN,
                listOf(tec(23, 1, ESCALA, "Bb", TMJ, 72.0, octaves = 2), tec(23, 2, ACORDES, "Eb", TMJ, 72.0, staccato = true)),
                rd("Bb", listOf(MD, QUINTAS, ALTERNAS), Rh.P2 + Rh.S2 + Rh.SINC2, 69.0, beats = 2, focus = Rh.SINC2),
                ear(23, "Ritmos con síncopas y puntillos", rhythm("e", "q", "q.", "s", "h", bars = 2, tempo = 69.0)),
                chasse,
                listOf(ItemKind.ROMANTICA to obra(cd.sch10, 104.0, "R. Schumann: El alegre campesino. Primero la melodía en la izquierda; después, también en la derecha."),
                    ItemKind.ROMANTICA to obra(cd.sch7, 120.0, "R. Schumann: Canción del cazador. Llamadas de trompa en 6/8, con staccato firme en las dos manos.")),
                listOf(obra(cd.sch14, 120.0), obra(cd.bfc23, 120.0), obra(cd.bfc26, 75.0)),
            )
            unidad(24, "La imitación: hacia las invenciones",
                "El contrapunto imitativo y la escala de Mi mayor en movimiento contrario.",
                L(listOf("Tocar dos voces independientes y reconocer la imitación", "La escala en movimiento contrario en Mi mayor", "El arpegio de séptima de dominante con las dos manos"),
                    "En la música imitativa, marca con colores en la partitura cada vez que entra el motivo, en cualquier voz. Al tocar, que cada entrada se note.",
                    "Toca un motivo de cuatro notas con la derecha y repítelo con la izquierda un compás después: acabas de escribir una imitación.",
                    "La imitación" to "Una voz repite lo que acaba de tocar otra, a otra altura. Es la técnica básica del contrapunto: el canon, la invención y la fuga se construyen con ella.",
                    "Henri Bertini" to "Pianista y pedagogo francés (1798-1876). Sus estudios Op. 29 y Op. 100 son un clásico de los últimos cursos de las Enseñanzas Básicas.",
                ), MIN,
                listOf(tec(24, 1, ESCALA_CONTRARIA, "E", TMJ, 72.0, octaves = 2), tec(24, 2, ARPEGIO_7, "G", TMJ, 63.0, octaves = 2)),
                rd("E", listOf(MD, MI, ALTERNAS), Rh.P4 + Rh.SINC4, 69.0),
                ear(24, "Repetir melodías de siete notas", melody(k.scale("C", 4, 8), 7)),
                bertini,
                listOf(ItemKind.BARROCA to obra(cd.anh122, 100.0, "C. P. E. Bach: Marcha en Re mayor. Dos voces firmes: busca los motivos que la izquierda recoge de la derecha."), ItemKind.ROMANTICA to pesar),
                listOf(mut(153, "Fuga en Sol mayor (Colección Aylesford)", "G. F. Händel", 88.0), mut(1613, "Minueto en Do menor, BWV Anh. 121", "J. S. Bach (Cuaderno de Ana Magdalena)", 100.0)),
            )
            examen(29, "Examen del segundo trimestre",
                "Escalas, un estudio, dos obras, primera vista y oído.",
                L(listOf("Demostrar lo trabajado en el trimestre"),
                    "Prepara una obra polifónica (Bach o Händel) y una romántica. Toca el programa entero delante de alguien antes del examen.",
                    null,
                    "Cómo es el examen" to "Dos escalas, un estudio, dos obras de estilos distintos, una lectura a primera vista y una prueba de oído.",
                ), MIN,
                listOf(tec(29, 1, ESCALA, "F#m", TMJ, 72.0, octaves = 2), tec(29, 2, ESCALA, "Bb", TMJ, 76.0, octaves = 2)),
                listOf(inquietude, consolation, chasse, bertini),
                listOf(siciliana, allemande, arietta, obra(cd.kuhlauAndante, 66.0), obra(cd.sch10, 104.0), obra(cd.sch7, 120.0), obra(cd.anh122, 100.0), pesar),
                rd("Ab", listOf(BORDON), Rh.P4, 66.0),
                ear(29, "Oído: grados", degrees("I", "IV", "V", "V7", "vi")),
            )
        }
        // ================================================================== TERCER TRIMESTRE
        level(3, "Tercer trimestre · Romanticismo y sonata", "El vals de Chopin, el rondó de sonatina, Fa menor y una sonata completa de Haydn.", "Semanas 19-28") {
            unidad(31, "Chopin y el rubato",
                "El pedal en el vals romántico y la libertad expresiva.",
                L(listOf("Usar el pedal en cada compás del vals sin emborronar", "Entender el rubato: flexibilidad dentro del pulso", "Reconocer el acorde aumentado y el de séptima"),
                    "El rubato no es tocar a tu aire: la izquierda mantiene el pulso del vals y la derecha se permite pequeñas libertades que luego recupera. Primero aprende la obra estrictamente a tempo.",
                    "Toca el tema del vals de Chopin de tres maneras: rígido, exagerado y con un rubato natural. ¿Cuál canta mejor?",
                    "Fryderyk Chopin" to "Pianista y compositor polaco (1810-1849), el poeta del piano. Casi toda su obra es para piano solo: valses, mazurcas, nocturnos, preludios, estudios, baladas.",
                    "El rubato" to "«Tiempo robado»: alargar una nota expresiva y compensarlo después, como al hablar. En Chopin, la izquierda es el director de orquesta y la derecha, la cantante.",
                ), MIN,
                listOf(tec(31, 1, ACORDES, "Am", TMJ, 69.0, note = "Con pedal sincopado."), tec(31, 2, ESCALA, "A", TMJ, 72.0, octaves = 2, value = 0.5)),
                rd("Am", listOf(MD, BLANCAS, BORDON), Rh.P3 + Rh.S3, 69.0, beats = 3),
                ear(31, "Acordes: mayor, menor, séptima, disminuido o aumentado", quality("", "m", "7", "dim", "aug")),
                douce,
                listOf(ItemKind.ROMANTICA to chopinVals, ItemKind.MODERNA to gym2),
                listOf(obra(cd.gym1, 66.0), obra(cd.gym3, 66.0), mut(2194, "Hoja de álbum en Mi menor", "E. Grieg", 100.0)),
            )
            unidad(32, "El rondó de sonatina",
                "La sonatina completa de Kuhlau: el último movimiento.",
                L(listOf("Tocar un rondó con su estribillo y sus episodios", "Arpegios en corcheas con las dos manos", "Reconocer los grados ii y V7"),
                    "Un rondó largo se aprende por secciones: el estribillo primero (aparece varias veces), después cada episodio. Ensaya las transiciones entre secciones, que es donde suele perderse el pulso.",
                    "Después de aprender el rondó, toca la sonatina de Kuhlau completa: Allegro, Andante y Rondó.",
                    "El rondó" to "Un estribillo (A) que vuelve después de cada episodio (B, C…): A-B-A-C-A. Es la forma habitual del último movimiento de las sonatinas y sonatas clásicas: alegre y brillante.",
                    "La sonatina completa" to "Tocar una sonatina entera exige mantener la concentración y cambiar de carácter entre movimientos. Es la prueba de madurez del final de las Enseñanzas Básicas.",
                ), MIN,
                listOf(tec(32, 1, ARPEGIO, "C", TMJ, 60.0, octaves = 2, value = 0.5), tec(32, 2, ESCALA, "E", TMJ, 66.0, octaves = 2, value = 0.5)),
                rd("C", listOf(MD, QUINTAS, MELODIA_MI), Rh.P4 + Rh.S4 + Rh.PS4, 76.0),
                ear(32, "Grados: I, ii, IV, V, V7 o vi", degrees("I", "ii", "IV", "V", "V7", "vi")),
                babillarde,
                listOf(ItemKind.CLASICA to obra(cd.kuhlauRondo, 108.0, "F. Kuhlau, Sonatina Op. 20 n.º 1: el Rondó final."),
                    ItemKind.BARROCA to minuetoHandel),
                listOf(mut(151, "Gavota en Sol mayor (Colección Aylesford)", "G. F. Händel", 92.0), obra(cd.bfc27, 120.0)),
            )
            unidad(33, "Fa menor y la canción romántica",
                "La tonalidad de cuatro bemoles y la canción sin palabras.",
                L(listOf("La escala de Fa menor", "La escala cromática de dos octavas con las dos manos", "Sostener una melodía larga sobre un acompañamiento ondulante"),
                    "En las canciones románticas, el acompañamiento continuo (arpegios, semicorcheas) va siempre muy piano y con pedal; la melodía, en la mano que tiene libre, cantando por encima.",
                    "Escribe tu propio texto para la melodía de la «Canción popular» de Schumann y cántalo mientras tocas.",
                    "Fa menor" to "Cuatro bemoles (relativo de La♭ mayor); en la armónica, Mi♮. Tonalidad oscura y apasionada (la Appassionata de Beethoven).",
                    "La canción sin palabras" to "Una pieza que imita una canción: melodía, acompañamiento y a veces una introducción y un final. Mendelssohn dio el nombre a todo un género; Schumann y Grieg lo cultivaron.",
                ), MIN,
                listOf(tec(33, 1, ESCALA, "Fm", TMD, 66.0, octaves = 2), tec(33, 2, CROMATICA, "C", TMJ, 66.0, octaves = 2)),
                rd("Fm", listOf(MD, BORDON, MI), Rh.P4 + Rh.S4, 69.0),
                ear(33, "Intervalos (3)", interval("2m", "2M", "3m", "3M", "4J", "4A", "5J", "6m", "6M", "7m", "7M", "8J", rounds = 16, pass = 12)),
                adieu,
                listOf(ItemKind.ROMANTICA to obra(cd.sch9, 96.0, "R. Schumann: Canción popular. Contraste entre la parte lenta, de lamento, y la central, alegre."),
                    ItemKind.MODERNA to obra(cd.bfc19, 112.0, "B. Bartók, Para niños: una canción popular con mucho ritmo. Acentos claros y articulación corta.")
                        .enLugarDeProtegidas("de las piezas Op. 27 n.º 6 a 8 y Op. 39 n.º 22 a 24 de Kabalevski")),
                listOf(obra(cd.lem14, 132.0), mut(2080, "Canción francesa antigua, Op. 39 n.º 16", "P. I. Tchaikovsky", 70.0)),
            )
            unidad(34, "Una sonata completa de Haydn",
                "La sonata clásica en cuatro movimientos y la digitación de Bach.",
                L(listOf("Tocar una sonata clásica completa", "La escala de La♭ mayor con las dos manos", "El arpegio de séptima de dominante de Fa"),
                    "Antes de estudiar la sonata, escúchala entera siguiendo la partitura y escribe una palabra para el carácter de cada movimiento. Estudia los cuatro a la vez, no uno detrás de otro.",
                    "Toca la Applicatio con la digitación de Bach y después con la tuya: ¿cuál suena más articulada?",
                    "Joseph Haydn" to "Compositor austríaco (1732-1809), padre de la sinfonía y del cuarteto. Escribió más de 60 sonatas para teclado, de las pequeñas «divertimentos» juveniles a las grandes sonatas de Londres.",
                    "El acorde de séptima mayor" to "Un acorde mayor con una 7.ª mayor añadida: Do-Mi-Sol-Si (Cmaj7). La de dominante lleva la séptima un semitono más baja (Do-Mi-Sol-Si♭) y " +
                        "pide resolver; la de séptima mayor suena suave y no tiene prisa.",
                    "La digitación antigua" to "En la época de Bach el pulgar se usaba poco y se cruzaban el 3 sobre el 4. La Applicatio conserva su digitación original: tocarla así ayuda a entender la articulación barroca.",
                ), MIN,
                listOf(tec(34, 1, ESCALA, "Ab", TMJ, 66.0, octaves = 2), tec(34, 2, ARPEGIO_7, "F", TMJ, 66.0, octaves = 2)),
                rd("Ab", listOf(MD, BLANCAS, ALTERNAS), Rh.P4 + Rh.PS4 + Rh.SINC4, 69.0),
                ear(34, "Acordes: mayor, menor, séptima, séptima mayor o disminuido", quality("", "m", "7", "maj7", "dim")),
                obra(cd.gracieuse, 100.0, "F. Burgmüller: La gracieuse. Grupetos y adornos elegantes."),
                listOf(ItemKind.CLASICA to haydnXvi8, ItemKind.BARROCA to applicatio),
                listOf(mut(150, "Entrée (Colección Aylesford)", "G. F. Händel", 92.0)),
            )
            examen(39, "Examen final de 3.º",
                "Escalas, arpegios y cromática, un estudio, dos obras, primera vista y oído: el nivel para pasar a 4.º.",
                L(listOf("Demostrar todo lo del curso"),
                    "Prepara un programa de tres estilos: un estudio, una obra barroca y una clásica o romántica. Memoriza al menos una de las obras.",
                    "Al aprobar, sigue con 4.º de Enseñanzas Básicas, el curso de la prueba de acceso a las Enseñanzas Profesionales.",
                    "Cómo es el examen" to "Escala, arpegio y cromática, un estudio, dos obras de estilos distintos, una lectura a primera vista y una prueba de oído.",
                ), MIN,
                listOf(tec(39, 1, ESCALA, "Ab", TMJ, 72.0, octaves = 2), tec(39, 2, ARPEGIO, "E", TMJ, 66.0, octaves = 2), tec(39, 3, CROMATICA, "C", TMJ, 72.0, octaves = 2)),
                listOf(douce, babillarde, adieu, obra(cd.gracieuse, 100.0)),
                listOf(chopinVals, gym2, obra(cd.kuhlauRondo, 108.0), minuetoHandel, obra(cd.sch9, 96.0), haydnXvi8, applicatio),
                rd("Fm", listOf(BLANCAS), Rh.P4, 66.0),
                ear(39, "Oído: acordes", quality("", "m", "7", "dim", "aug")),
            )
        }
    }
}
