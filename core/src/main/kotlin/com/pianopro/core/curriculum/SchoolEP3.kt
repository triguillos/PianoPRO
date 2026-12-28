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
import com.pianopro.core.technique.TechniqueType.ARPEGIO
import com.pianopro.core.technique.TechniqueType.ARPEGIO_7
import com.pianopro.core.technique.TechniqueType.ARPEGIO_DIS7
import com.pianopro.core.technique.TechniqueType.CROMATICA
import com.pianopro.core.technique.TechniqueType.ESCALA
import com.pianopro.core.technique.TechniqueType.ESCALA_DECIMAS
import com.pianopro.core.technique.TechniqueType.ESCALA_OCTAVAS
import com.pianopro.core.technique.TechniqueType.ESCALA_TERCERAS

/**
 * Escuela PianoPRO · 3.º de Enseñanzas Profesionales.
 * Hora y media de estudio diario. Escalas en terceras, décimas y octavas legato; estudios de Czerny (Op. 740), Scriabin y Debussy;
 * las últimas Sinfonías y los primeros preludios y fugas de El clave bien temperado; la Sonata Op. 79 de Beethoven y la Hob. XVI:27 de Haydn, completas;
 * nocturnos, un vals y preludios de Chopin, Liszt y Grieg; Albéniz y Scarlatti; Debussy, Joplin y Rachmaninov.
 */
object SchoolEP3 {
    const val ID = "ep3"
    private val k = SchoolKit(ID, "3.º de Enseñanzas Profesionales")
    private const val MIN = 90
    private const val BACH = "J. S. Bach"
    private const val WTC = "El clave bien temperado I"
    private const val LVB = "L. van Beethoven"

    val course: UnitCourse by lazy {
        val b = UnitBuilder(ID)
        b.build()
        UnitCourse(
            ID, "Escuela PianoPRO · 3.º de Enseñanzas Profesionales",
            "Tercer curso de grado medio: El clave bien temperado, Beethoven, Haydn y Chopin",
            "El tercer curso de las Enseñanzas Profesionales, con hora y media de estudio al día. Tres trimestres de tres unidades " +
                "(unas tres semanas cada una) y un examen al final de cada trimestre. Técnica: escalas en terceras dobles, en décimas y en octavas, " +
                "arpegios de séptima disminuida en cuatro octavas. Repertorio: Czerny (Op. 740), Scriabin y Debussy; " +
                "las últimas Sinfonías de Bach y tres preludios y fugas de El clave bien temperado; la Sonata Op. 79 de Beethoven " +
                "y la Hob. XVI:27 de Haydn, completas; el Nocturno Op. 9 n.º 2, un vals y preludios de Chopin, Liszt y Grieg; Albéniz y Scarlatti; Debussy, Joplin y Rachmaninov.",
            "Para quien ha superado 2.º de Enseñanzas Profesionales.",
            "Lecturas originales de PianoPRO; partituras de Mutopia (dominio público, con PDF) y transcripciones del conjunto PDMX (CC0 / dominio público).",
            dailyMinutes = MIN,
            levels = b.levels.toList(),
        )
    }

    private fun UnitBuilder.build() = with(k) {
        fun pd(file: String, title: String, composer: String, tempo: Double, note: String? = null) = rep(file, title, composer, "$composer $title", tempo, note)
        fun sinf(id: Int, n: Int, key: String, tempo: Double, note: String? = null) = mut(id, "Sinfonía (invención a tres voces) n.º $n en $key, BWV ${786 + n}", BACH, tempo, note)
        // Estudios
        fun c740(n: Int, tempo: Double, note: String) = rep("czerny-740-%02d".format(n), "Estudio Op. 740 n.º $n", "C. Czerny (El arte de la agilidad, Op. 740)", "Czerny Op.740", tempo, note)
        val e4 = c740(4, 108.0, "C. Czerny: en 6/8, escalas que suben y bajan en la derecha. Rotación de la mano y pulgar ligero.")
        val e5 = c740(5, 138.0, "C. Czerny: arpegios repartidos entre las manos. El relevo no debe oírse.")
        val e6 = c740(6, 66.0, "C. Czerny: en La♭ mayor, notas dobles y legato en la derecha.")
        val pre22 = mut(2214, "Preludio Op. 28 n.º 22 en Sol menor", "F. Chopin", 126.0,
            "F. Chopin: agitado, con la melodía en octavas en la mano izquierda. Se estudia como un estudio para esa mano: muñeca suelta y peso del brazo.")
            .enLugar("del Estudio Op. 740 n.º 41 de Czerny")
        val arabesca1 = mut(1777, "Primera arabesca", "C. Debussy", 144.0,
            "C. Debussy: tresillos fluidos que dibujan arabescos; tres contra dos entre las manos. Sonido luminoso y pedal muy fino.")
            .enLugar("del Estudio Op. 740 n.º 17 de Czerny")
        val terceras = rep("czerny-terceras", "Estudio de terceras dobles", "C. Czerny", "Czerny double notes", 120.0,
            "C. Czerny: terceras dobles en la derecha. La voz de arriba, ligada; la mano, ligera, sin apretar.")
        val scriabin21 = mut(1029, "Estudio Op. 2 n.º 1 en Do♯ menor", "A. Scriabin", 60.0,
            "A. Scriabin, con 15 años: un estudio de sonido y de acordes amplios, melancólico y muy cantado, todavía cercano a Chopin.")
        val gradus = rep("debussy-gradus", "Doctor Gradus ad Parnassum (Children's Corner)", "C. Debussy", "Debussy Children's Corner", 112.0,
            "C. Debussy: una burla cariñosa de los estudios de Clementi. Semicorcheas iguales, muy claras, que se van perdiendo en ensoñaciones.")
        // Barroco
        val s5 = sinf(204, 5, "Mi♭ mayor", 55.0, "J. S. Bach: un dúo ornamentado sobre un bajo en corcheas, como un aria de cantata.")
        val s8 = sinf(176, 8, "Fa mayor", 80.0)
        val s10 = sinf(205, 10, "Sol mayor", 70.0)
        val s13 = sinf(206, 13, "La menor", 55.0)
        val s14 = sinf(213, 14, "Si♭ mayor", 80.0)
        val s15 = sinf(145, 15, "Si menor", 60.0)
        val p2 = mut(550, "$WTC: Preludio n.º 2 en Do menor, BWV 847", BACH, 120.0,
            "J. S. Bach: semicorcheas incesantes en las dos manos que desembocan en un Presto y un Adagio libre. El preludio más conocido del libro después del primero.")
        val f2 = mut(1941, "$WTC: Fuga n.º 2 en Do menor, BWV 847", BACH, 76.0,
            "J. S. Bach: una fuga a tres voces de carácter danzable. Marca cada entrada del sujeto y busca un sonido distinto para cada voz.")
        val p6 = mut(538, "$WTC: Preludio n.º 6 en Re menor, BWV 851", BACH, 66.0)
        val f6 = mut(988, "$WTC: Fuga n.º 6 en Re menor, BWV 851", BACH, 82.0)
        val p9 = pd("bach-bwv854-preludio", "$WTC: Preludio n.º 9 en Mi mayor, BWV 854", BACH, 100.0,
            "J. S. Bach: una pastoral en 12/8, tranquila y luminosa. Las voces se pasan la melodía sin prisa.")
        val f9 = pd("bach-bwv854-fuga", "$WTC: Fuga n.º 9 en Mi mayor, BWV 854", BACH, 96.0,
            "J. S. Bach: una fuga a tres voces, corta y viva. El sujeto empieza con dos notas que preguntan y sale corriendo en semicorcheas.")
        // Clásico
        val b79i = mut(955, "Sonata Op. 79 en Sol mayor (I. Presto alla tedesca)", LVB, 248.0,
            "L. van Beethoven: «a la alemana», como un vals rápido. Los cruces de manos tienen que ser exactos y sin ruido.")
        val b79ii = mut(956, "Sonata Op. 79 (II. Andante)", LVB, 72.0, "L. van Beethoven: una barcarola en Sol menor, melancólica, con la melodía en terceras.")
        val b79iii = mut(957, "Sonata Op. 79 (III. Vivace)", LVB, 138.0, "L. van Beethoven: un rondó breve y ligero que termina con humor.")
        val h27i = mut(185, "Sonata en Sol mayor, Hob. XVI:27 (I. Allegro con brio)", "J. Haydn", 116.0, "J. Haydn: energía, humor y una articulación muy clara.")
        val h27ii = mut(186, "Sonata en Sol mayor, Hob. XVI:27 (II. Menuetto)", "J. Haydn", 92.0, "J. Haydn: un menuetto con trío en menor.")
        val h27iii = mut(187, "Sonata en Sol mayor, Hob. XVI:27 (III. Presto)", "J. Haydn", 120.0, "J. Haydn: un tema con variaciones a toda velocidad: el pulso no cambia, cambia el carácter.")
        // Romántico
        val noct92 = mut(1590, "Nocturno Op. 9 n.º 2 en Mi♭ mayor", "F. Chopin", 66.0,
            "F. Chopin: el nocturno más famoso. La melodía vuelve cada vez más adornada: los ornamentos se cantan, no se tocan como un ejercicio.")
        val noct91 = mut(582, "Nocturno Op. 9 n.º 1 en Si♭ menor", "F. Chopin", 116.0)
        val vals642 = rep("chopin-vals-64-2", "Vals Op. 64 n.º 2 en Do♯ menor", "F. Chopin", "Chopin Vals Op.64 n.2", 109.0,
            "F. Chopin: tres secciones (un vals melancólico, un più mosso en corcheas giratorias y un trío lento en Re♭) que se alternan.")
        val noctPost = pd("chopin-nocturno-do-sost", "Nocturno en Do♯ menor (póstumo)", "F. Chopin", 60.0,
            "F. Chopin: escrito para su hermana Ludwika. Una melodía desnuda sobre arpegios muy suaves y, al final, escalas que se deshacen: sin prisa.")
        val pre15 = mut(471, "Preludio Op. 28 n.º 15 en Re♭ mayor («La gota de agua»)", "F. Chopin", 80.0,
            "F. Chopin: una nota repetida (La♭, luego Sol♯) atraviesa todo el preludio como una gota de lluvia. El centro, oscuro y creciente.")
        val consol3 = mut(1647, "Consolación n.º 3 en Re♭ mayor, S. 172", "F. Liszt", 60.0,
            "F. Liszt: la más famosa de las seis Consolaciones. Una melodía larga sobre arpegios lentos, inspirada en los nocturnos de Chopin.")
        val imp935_2 = mut(1195, "Impromptu Op. 142 n.º 2 en La♭ mayor, D. 935", "F. Schubert", 100.0)
        val troldhaugen = mut(781, "Día de boda en Troldhaugen, Piezas líricas Op. 65 n.º 6", "E. Grieg", 120.0,
            "E. Grieg: compuesta para sus bodas de plata. Una marcha festiva con acordes amplios y una sección central íntima.")
        val gondola = rep("mendelssohn-gondola-19-6", "Canción del gondolero veneciano, Op. 19 n.º 6", "F. Mendelssohn", "Mendelssohn Op.19 n.6", 55.0)
        val dumka = mut(341, "Dumka, Op. 59", "P. I. Tchaikovsky", 60.0)
        // Española y moderna
        val rumores = mut(898, "Rumores de la Caleta (Malagueña), Recuerdos de viaje Op. 71 n.º 6", "I. Albéniz", 60.0,
            "I. Albéniz: una malagueña con rasgueos de guitarra en las dos manos y una copla cantada en el centro. Ritmo flamenco firme y la copla, libre.")
        val k466 = pd("scarlatti-k466", "Sonata en Fa menor, K. 466", "D. Scarlatti", 75.0,
            "D. Scarlatti: una de sus sonatas más líricas, lenta y en Fa menor. Legato expresivo en un instrumento que no sabía cantar.")
        val arabesca2 = mut(1994, "Segunda arabesca", "C. Debussy", 120.0,
            "C. Debussy: juguetona, con tresillos de semicorchea muy ligeros. El humor de Debussy está en la precisión rítmica.")
        val clair = mut(1778, "Claro de luna (Suite bergamasque)", "C. Debussy", 60.0,
            "C. Debussy: la pieza más famosa de Debussy. Un sonido aterciopelado, el pedal cambiando con cada armonía y un pulso flexible en 9/8.")
        val fille = rep("debussy-fille", "La niña de los cabellos de lino (Preludios I, n.º 8)", "C. Debussy", "Debussy Préludes", 55.0,
            "C. Debussy: una melodía pentatónica, sencilla y tierna. Todo piano, con muchos colores dentro del piano.")
        val elegia = pd("rachmaninov-elegia", "Elegía en Mi♭ menor, Op. 3 n.º 1 (Morceaux de fantaisie)", "S. Rachmaninov", 67.0,
            "S. Rachmaninov: una melodía larga y apasionada sobre arpegios amplios de la izquierda. La primera obra de Rachmaninov del grado medio.")
        val maple = mut(23, "Maple Leaf Rag", "S. Joplin", 120.0, "S. Joplin: el ragtime más famoso. Saltos de la izquierda seguros y síncopas precisas.")
        val solace = mut(482, "Solace (serenata mexicana)", "S. Joplin", 72.0)
        val bethena = mut(463, "Bethena (vals)", "S. Joplin", 150.0)
        val regreso = mut(1896, "Regreso a casa, Piezas líricas Op. 62 n.º 6", "E. Grieg", 60.0)
        val reverie = rep("debussy-reverie", "Rêverie", "C. Debussy", "Debussy Rêverie", 76.0)
        // ================================================================== PRIMER TRIMESTRE
        level(1, "Primer trimestre · El clave bien temperado y la sonata de Beethoven", "Preludio y fuga, la Op. 79 de Beethoven y el nocturno de Chopin.", "Semanas 1-12") {
            unidad(11, "El preludio y la fuga",
                "El clave bien temperado y una sonata de Beethoven a la alemana.",
                L(listOf("Entender y tocar una fuga a tres voces", "Un primer movimiento de Beethoven con cruces de manos", "Escalas en terceras dobles con la derecha"),
                    "Estudia la fuga como un análisis: marca con colores el sujeto, la respuesta y el contrasujeto. Toca cada voz sola, luego por parejas. " +
                        "Cuando la toques entera, el sujeto tiene que oírse en cada entrada sin golpearlo.",
                    "Canta el sujeto de la fuga y tócalo en otra tonalidad. Después intenta escribir un contrasujeto propio de dos compases.",
                    "El clave bien temperado" to "Bach escribió dos libros de 24 preludios y fugas, uno en cada tonalidad mayor y menor (1722 y 1742). " +
                        "Demostraban que con un temperamento adecuado se podía tocar en todas las tonalidades. Schumann lo llamó «el pan de cada día» del músico.",
                    "La fuga" to "Una forma contrapuntística en la que un tema (sujeto) entra en cada voz sucesivamente. Exposición, episodios (pasajes libres que modulan) y nuevas entradas en otras tonalidades.",
                    "La Sonata Op. 79" to "Beethoven la llamó «Sonatina». El primer movimiento, Presto alla tedesca, es un vals alemán rápido con cruces de la mano izquierda sobre la derecha.",
                ), MIN,
                listOf(tec(11, 1, ESCALA, "Cm", TMJ, 108.0, octaves = 4, value = 0.5), tec(11, 2, ARPEGIO_DIS7, "Cm", TMJ, 88.0, octaves = 4, value = 0.5),
                    tec(11, 3, ESCALA_TERCERAS, "C", TMD, 60.0, octaves = 2)),
                rd("Cm", listOf(MELODIA_MI, BLANCAS, ALTERNAS), Rh.PS4 + Rh.S4 + Rh.SINC4, 88.0),
                ear(11, "Intervalos: todos (1)", interval("2m", "2M", "3m", "3M", "4J", "4A", "5J", "6m", "6M", "7m", "7M", "8J", rounds = 20, pass = 17)),
                e5,
                listOf(ItemKind.BARROCA to p2, ItemKind.BARROCA to f2, ItemKind.CLASICA to b79i),
                listOf(s5),
            )
            unidad(12, "El Nocturno Op. 9 n.º 2",
                "El belcanto de Chopin y el Andante de Beethoven.",
                L(listOf("Tocar ornamentos románticos con naturalidad", "Un Andante clásico con la melodía en terceras", "Escalas en décimas"),
                    "Los grupetos y las fiorituras de Chopin vienen de la ópera italiana (Bellini). Cántalos primero, decide dónde respiran y luego tócalos con esa misma libertad: " +
                        "la izquierda nunca se detiene a esperarlos.",
                    "Escucha un aria de Bellini (Casta diva, de Norma) y compara su melodía con la del nocturno.",
                    "Chopin y la ópera" to "Chopin adoraba la ópera italiana y decía a sus alumnos que aprendieran a cantar al piano escuchando a los grandes cantantes.",
                    "Escalas en décimas" to "Una mano toca la escala y la otra la misma escala una décima por encima (una octava más una tercera). Es el sonido de muchos pasajes de Chopin y Brahms.",
                ), MIN,
                listOf(tec(12, 1, ESCALA, "Eb", TMJ, 108.0, octaves = 4, value = 0.5), tec(12, 2, ARPEGIO_7, "Bb", TMJ, 92.0, octaves = 4, value = 0.5),
                    tec(12, 3, ESCALA_DECIMAS, "C", TMJ, 88.0, octaves = 2, value = 0.5)),
                rd("Eb", listOf(BLANCAS, BORDON, MD), Rh.P3 + Rh.S3, 80.0, beats = 3),
                ear(12, "Acordes: todos", quality("", "m", "7", "maj7", "m7", "dim", "dim7", "aug", rounds = 18, pass = 15)),
                terceras,
                listOf(ItemKind.ROMANTICA to noct92, ItemKind.CLASICA to b79ii, ItemKind.CLASICA to b79iii),
                listOf(gondola, s8),
            )
            unidad(13, "Haydn y la malagueña",
                "Un Allegro con brio de Haydn y Albéniz.",
                L(listOf("Un Allegro clásico con energía y articulación clara", "Tocar ritmos flamencos con firmeza", "Octavas legato en las dos manos"),
                    "En el Allegro con brio, decide la articulación antes de tocar: qué notas van ligadas de dos en dos y cuáles sueltas. Estúdialo lento con la articulación ya exagerada, y sube el tempo por secciones. Si notas dolor, para.",
                    "Toca el ritmo de la malagueña en el atril (como una guitarra) antes de tocar las notas.",
                    "Isaac Albéniz" to "(1860-1909). Niño prodigio que dio conciertos por medio mundo, llevó la música andaluza al piano. Recuerdos de viaje son siete piezas de juventud; luego vendría Iberia.",
                    "La malagueña" to "Un cante flamenco de Málaga, en compás ternario, con una copla libre sobre un acompañamiento de guitarra.",
                ), MIN,
                listOf(tec(13, 1, ESCALA, "Fm", TMJ, 108.0, octaves = 4, value = 0.5), tec(13, 2, ARPEGIO, "Fm", TMJ, 96.0, octaves = 4, value = 0.5),
                    tec(13, 3, ESCALA_OCTAVAS, "F", TMJ, 80.0, octaves = 2, value = 0.5)),
                rd("Fm", listOf(QUINTAS, ALTERNAS, MI), Rh.P3 + Rh.S3, 84.0, beats = 3),
                ear(13, "Ritmos con semicorcheas y puntillos", rhythm("e", "q", "s", "e.", "q.", "h", bars = 2, tempo = 84.0)),
                scriabin21,
                listOf(ItemKind.CLASICA to h27i, ItemKind.ESPANOLA to rumores, ItemKind.BARROCA to s10),
                listOf(s8, regreso),
            )
            examen(19, "Examen del primer trimestre",
                "Técnica, un estudio, dos obras, primera vista y oído.",
                L(listOf("Demostrar lo trabajado en el trimestre"),
                    "En el grado medio, el tribunal suele pedir un preludio y fuga completo y un movimiento de sonata. Ensáyalos seguidos, de memoria.",
                    null,
                    "Cómo es el examen" to "Escalas en terceras y décimas, arpegios, un estudio, dos obras (de memoria), primera vista y oído.",
                ), MIN,
                listOf(tec(19, 1, ESCALA, "Fm", TMJ, 112.0, octaves = 4, value = 0.5), tec(19, 2, ESCALA_TERCERAS, "C", TMD, 66.0, octaves = 2)),
                listOf(e5, terceras, scriabin21),
                listOf(p2, f2, b79i, noct92, b79ii, b79iii, h27i, rumores),
                rd("Eb", listOf(BLANCAS), Rh.P4, 80.0),
                ear(19, "Oído: acordes", quality("", "m", "7", "maj7", "m7", "dim", "dim7", "aug", rounds = 18, pass = 15)),
            )
        }
        // ================================================================== SEGUNDO TRIMESTRE
        level(2, "Segundo trimestre · Bach, Liszt y el Claro de luna", "Haydn, un preludio y fuga en Mi mayor, Liszt, Chopin y Debussy.", "Semanas 13-24") {
            unidad(21, "Haydn completo y la fuga en Mi mayor",
                "El final de la Sonata Hob. XVI:27 y un preludio y fuga luminoso.",
                L(listOf("Tocar un estudio de escalas en 6/8 con la muñeca flexible", "Una fuga de Bach viva a tres voces", "Terminar la Sonata Hob. XVI:27 completa"),
                    "El final de la sonata es un tema con variaciones: el pulso es el mismo en todas, pero cada una tiene su carácter. Antes de tocar, describe con una palabra cada variación y busca cómo conseguirlo con el toque y el matiz.",
                    "Escribe una variación propia del tema de Haydn: cambia el ritmo de la melodía o pásala a menor.",
                    "Tema con variaciones" to "Una forma en la que un tema se repite transformado: adornado, en menor, con otro ritmo, en otra mano. Haydn la usa a menudo como final de sonata.",
                    "La pastoral en Bach" to "El 12/8 tranquilo del Preludio en Mi mayor es el compás de las pastorales barrocas, como la del Oratorio de Navidad: un balanceo de tresillos y armonías que se mueven despacio.",
                ), MIN,
                listOf(tec(21, 1, ESCALA, "Am", TMJ, 112.0, octaves = 4, value = 0.5), tec(21, 2, ARPEGIO, "A", TMJ, 96.0, octaves = 4, value = 0.5),
                    tec(21, 3, ESCALA_OCTAVAS, "A", TMJ, 84.0, octaves = 2, staccato = true)),
                rd("A", listOf(MD, QUINTAS, ALTERNAS), Rh.PS4 + Rh.S4 + Rh.SINC4, 88.0),
                ear(21, "Melodías de doce notas en menor", melody(k.scale("Am", 4, 8), 12)),
                e4,
                listOf(ItemKind.CLASICA to h27ii, ItemKind.CLASICA to h27iii, ItemKind.BARROCA to p9, ItemKind.BARROCA to f9),
                listOf(s13),
            )
            unidad(22, "Liszt: la Consolación",
                "El canto sobre arpegios y el vals de Chopin.",
                L(listOf("Una melodía romántica larga sobre arpegios que casi no se oyen", "Un vals de Chopin con tres caracteres distintos", "Arpegios de séptima disminuida en movimiento"),
                    "En la Consolación, las notas de la melodía son muy largas: cada una tiene que durar hasta la siguiente. Tócala con el peso del brazo y escucha cómo se apaga; " +
                        "los tresillos de la izquierda, con los dedos muy cerca de las teclas.",
                    "Toca el trío del vals (en Re♭) y después improvisa otra melodía sobre su misma armonía.",
                    "Franz Liszt" to "El mayor virtuoso del siglo XIX (1811-1886). Sus seis Consolaciones son, en cambio, piezas íntimas y serenas. La tercera recuerda al Nocturno Op. 27 n.º 2 de Chopin, que se estudia en 6.º.",
                    "La séptima disminuida" to "El acorde formado por terceras menores (por ejemplo Si-Re-Fa-La♭). Divide la octava en cuatro partes iguales y aparece en todos los momentos dramáticos del romanticismo.",
                ), MIN,
                listOf(tec(22, 1, ESCALA, "Ab", TMJ, 112.0, octaves = 4, value = 0.5), tec(22, 2, ARPEGIO_DIS7, "C#m", TMJ, 92.0, octaves = 4, value = 0.5),
                    tec(22, 3, CROMATICA, "C", TMJ, 112.0, octaves = 4, value = 0.25)),
                rd("C#m", listOf(BORDON, BLANCAS, MD), Rh.P3 + Rh.S3, 84.0, beats = 3),
                ear(22, "Grados con séptimas", degrees("I", "Imaj7", "ii7", "IV", "V7", "vi", "iii", rounds = 18, pass = 14)),
                gradus,
                listOf(ItemKind.ROMANTICA to consol3, ItemKind.ROMANTICA to vals642),
                listOf(imp935_2, dumka, mut(1171, "Las estaciones: Enero (Junto al fuego), Op. 37a", "P. I. Tchaikovsky", 72.0), mut(1398, "Las estaciones: Febrero (Carnaval), Op. 37a", "P. I. Tchaikovsky", 72.0)),
            )
            unidad(23, "Debussy: Claro de luna",
                "El color impresionista y la última Sinfonía de Bach.",
                L(listOf("Un sonido aterciopelado con el pedal cambiando en cada armonía", "Pulso flexible en 9/8", "Una Sinfonía de Bach a tres voces en Si menor"),
                    "En Claro de luna, el pedal se cambia con el oído, no con la vista. Escucha cada cambio de armonía y deja que el sonido anterior desaparezca antes de bajar el pedal de nuevo.",
                    "Toca los primeros acordes de Claro de luna sin pedal y con pedal, y anota qué cambia en el color.",
                    "La Suite bergamasque" to "Cuatro piezas (Preludio, Minueto, Claro de luna y Passepied) inspiradas en las danzas francesas antiguas y en un poema de Verlaine.",
                    "El impresionismo" to "Como los pintores Monet o Renoir, Debussy buscó la atmósfera y el color más que la forma clara: acordes que no resuelven, pedal largo, armonías nuevas.",
                ), MIN,
                listOf(tec(23, 1, ESCALA, "Db", TMJ, 112.0, octaves = 4, value = 0.5), tec(23, 2, ARPEGIO, "Db", TMJ, 96.0, octaves = 4, value = 0.5),
                    tec(23, 3, ESCALA_DECIMAS, "Db", TMJ, 92.0, octaves = 2, value = 0.5)),
                rd("Db", listOf(BLANCAS, MELODIA_MI, ALTERNAS), Rh.P3 + Rh.S3, 80.0, beats = 3),
                ear(23, "Intervalos: todos (2)", interval("2m", "2M", "3m", "3M", "4J", "4A", "5J", "6m", "6M", "7m", "7M", "8J", rounds = 20, pass = 18)),
                e6,
                listOf(ItemKind.MODERNA to clair, ItemKind.BARROCA to s15, ItemKind.MODERNA to fille),
                listOf(reverie, arabesca2),
            )
            examen(29, "Examen del segundo trimestre",
                "Técnica, un estudio, dos obras, primera vista y oído.",
                L(listOf("Demostrar lo trabajado en el trimestre"),
                    "Planifica las tres últimas semanas: la primera, todo despacio y de memoria; la segunda, a tempo por secciones; la tercera, pasadas completas.",
                    null,
                    "Cómo es el examen" to "Escalas en octavas y décimas, arpegios de séptima disminuida, un estudio, dos obras (de memoria), primera vista y oído.",
                ), MIN,
                listOf(tec(29, 1, ESCALA, "Db", TMJ, 116.0, octaves = 4, value = 0.5), tec(29, 2, ESCALA_OCTAVAS, "A", TMJ, 88.0, octaves = 2, staccato = true)),
                listOf(e4, gradus, e6),
                listOf(h27ii, h27iii, p9, f9, consol3, vals642, clair, s15),
                rd("C#m", listOf(BORDON), Rh.P4, 80.0),
                ear(29, "Oído: grados", degrees("I", "ii", "iii", "IV", "V", "V7", "vi", "ii7", rounds = 18, pass = 14)),
            )
        }
        // ================================================================== TERCER TRIMESTRE
        level(3, "Tercer trimestre · Chopin, Grieg, Debussy y Rachmaninov", "La gota de agua, la pieza lírica, la arabesca y la elegía rusa.", "Semanas 25-36") {
            unidad(31, "Los preludios de Chopin",
                "La gota de agua, un preludio de octavas y Bach en Re menor.",
                L(listOf("Mantener una nota repetida suave bajo una melodía", "Un preludio y fuga en Re menor", "Escalas en terceras con las dos manos"),
                    "En el Preludio n.º 22, las octavas de la izquierda salen de la muñeca suelta con el peso del brazo; nunca empujes desde el hombro. Practica solo el pulgar, muy ligado, y luego añade el quinto dedo.",
                    "Toca la sección central de La gota de agua contando la historia de una tormenta que se acerca y se va.",
                    "La gota de agua" to "El Preludio n.º 15 es el más largo de los 24. George Sand contó que Chopin lo compuso en Mallorca un día de lluvia, aunque él negaba imitar sonidos.",
                    "Chopin y Bach" to "Chopin tocaba cada día El clave bien temperado, y como él escribió 24 preludios, uno en cada tonalidad. Compara los dos preludios de esta unidad con el de Bach en Re menor.",
                ), MIN,
                listOf(tec(31, 1, ESCALA, "C#m", TMJ, 112.0, octaves = 4, value = 0.5), tec(31, 2, ARPEGIO_7, "G", TMJ, 100.0, octaves = 4, value = 0.5),
                    tec(31, 3, ESCALA_TERCERAS, "G", TMD, 66.0, octaves = 2)),
                rd("Cm", listOf(MD, MI, ALTERNAS), Rh.PS4 + Rh.S4 + Rh.SINC4, 92.0),
                ear(31, "Melodías de doce notas", melody(k.scale("C", 4, 8), 12)),
                pre22,
                listOf(ItemKind.ROMANTICA to pre15, ItemKind.BARROCA to p6, ItemKind.BARROCA to f6),
                listOf(s14, gondola),
            )
            unidad(32, "Grieg y la arabesca de Debussy",
                "La pieza lírica de concierto, un nocturno póstumo y el tres contra dos.",
                L(listOf("Tocar acordes amplios con un sonido lleno sin dureza", "Tocar tres contra dos entre las manos con naturalidad", "Un nocturno de Chopin de juventud"),
                    "Para un sonido lleno sin dureza, el peso viene del brazo y la muñeca amortigua; los dedos son firmes pero no rígidos. Escucha el final de cada acorde, no solo su ataque.",
                    "Improvisa arabescos (tresillos que suben y bajan) sobre un acorde de Mi mayor mantenido con el pedal.",
                    "Tres contra dos" to "Piensa en el resultado combinado: 1 - (2) - y - 3 (tres notas de la derecha, dos de la izquierda; la segunda de la izquierda cae entre la segunda y la tercera de la derecha). Tócalo primero en un solo acorde y después en la obra.",
                    "Las Arabescas" to "Dos piezas de juventud de Debussy (1888-1891), todavía cercanas al romanticismo, pero con un sentido del color y de la línea decorativa que anuncia su estilo.",
                    "Troldhaugen" to "La casa de Grieg junto a Bergen, en Noruega, donde hoy está su tumba y un museo.",
                ), MIN,
                listOf(tec(32, 1, ESCALA, "B", TMJ, 116.0, octaves = 4, value = 0.5), tec(32, 2, ARPEGIO, "G#m", TMJ, 100.0, octaves = 4, value = 0.5),
                    tec(32, 3, ESCALA_OCTAVAS, "Eb", TMJ, 88.0, octaves = 2, value = 0.5)),
                rd("B", listOf(BLANCAS, QUINTAS, MD), Rh.P4 + Rh.S4 + Rh.PS4, 88.0),
                ear(32, "Acordes de séptima", quality("7", "maj7", "m7", "dim7", rounds = 18, pass = 15)),
                arabesca1,
                listOf(ItemKind.ROMANTICA to troldhaugen, ItemKind.ROMANTICA to noctPost),
                listOf(noct91, imp935_2, solace),
            )
            unidad(33, "Rachmaninov y el programa del curso",
                "La elegía rusa, el ragtime y el repaso del programa.",
                L(listOf("Tocar una melodía apasionada sobre arpegios amplios", "Preparar el programa final de memoria", "Un ragtime con saltos seguros y síncopas precisas"),
                    "Rachmaninov tenía manos enormes: los arpegios de la izquierda se reparten con la derecha cuando hace falta. Busca la digitación que te permita mantener el legato y el pedal.",
                    "Organiza una audición con el programa del curso: un preludio y fuga, un movimiento de sonata, un estudio y una obra romántica o moderna.",
                    "Serguéi Rachmaninov" to "(1873-1943). El último gran pianista-compositor romántico. Los Morceaux de fantaisie Op. 3 son de 1892, cuando tenía 19 años.",
                    "El programa de grado medio" to "En los exámenes de grado medio se presentan cuatro obras: una barroca, una clásica, una romántica y una moderna o española, además de estudios.",
                ), MIN,
                listOf(tec(33, 1, ESCALA, "Ebm", TMJ, 112.0, octaves = 4, value = 0.5), tec(33, 2, ARPEGIO_DIS7, "Ebm", TMJ, 96.0, octaves = 4, value = 0.5),
                    tec(33, 3, ESCALA_DECIMAS, "G", TMJ, 96.0, octaves = 2, value = 0.5)),
                rd("Ebm", listOf(BLANCAS, MELODIA_MI, ALTERNAS), Rh.PS4 + Rh.S4 + Rh.SINC4, 88.0),
                ear(33, "Grados: todos", degrees("I", "ii", "iii", "IV", "V", "V7", "vi", "ii7", rounds = 18, pass = 15)),
                e4,
                listOf(ItemKind.MODERNA to elegia, ItemKind.MODERNA to maple, ItemKind.ESPANOLA to k466),
                listOf(arabesca2, s14, bethena),
            )
            examen(39, "Examen final de 3.º de Enseñanzas Profesionales",
                "Técnica, un estudio, dos obras, primera vista y oído.",
                L(listOf("Demostrar lo trabajado en el curso"),
                    "El programa entero de memoria. La semana anterior, una pasada completa al día; el día antes, descanso.",
                    "Al aprobar, sigue con 4.º de Enseñanzas Profesionales.",
                    "Cómo es el examen" to "Escalas en terceras, décimas y octavas, arpegios, un estudio, dos obras (en el examen real, cuatro de estilos distintos), primera vista y oído.",
                ), MIN,
                listOf(tec(39, 1, ESCALA, "B", TMJ, 120.0, octaves = 4, value = 0.5), tec(39, 2, ARPEGIO_DIS7, "Cm", TMJ, 100.0, octaves = 4, value = 0.5),
                    tec(39, 3, ESCALA_TERCERAS, "C", TMD, 72.0, octaves = 2)),
                listOf(e4, pre22, arabesca1),
                listOf(pre15, p6, f6, troldhaugen, noctPost, elegia, maple, h27i, p2, f2, clair),
                rd("Ebm", listOf(ALTERNAS), Rh.P4, 80.0),
                ear(39, "Oído: intervalos", interval("2m", "2M", "3m", "3M", "4J", "4A", "5J", "6m", "6M", "7m", "7M", "8J", rounds = 20, pass = 17)),
            )
        }
    }
}
