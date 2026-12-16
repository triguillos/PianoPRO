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
 * Hora y media de estudio diario. Escalas en terceras, décimas y octavas legato; el primer estudio de Chopin (Op. 10 n.º 9), Scriabin y Debussy;
 * las últimas Sinfonías y los primeros preludios y fugas de El clave bien temperado; la Sonata Op. 2 n.º 1 de Beethoven completa y la Op. 10 n.º 1;
 * nocturnos de Chopin, impromptus de Schubert, Grieg y Brahms; Albéniz y Scarlatti; Debussy y Rachmaninov.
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
            "Tercer curso de grado medio: El clave bien temperado, Beethoven y el estudio de Chopin",
            "El tercer curso de las Enseñanzas Profesionales, con hora y media de estudio al día. Tres trimestres de tres unidades " +
                "(unas tres semanas cada una) y un examen al final de cada trimestre. Técnica: escalas en terceras dobles, en décimas y en octavas, " +
                "arpegios de séptima disminuida en cuatro octavas. Repertorio: Czerny (Op. 740), el Estudio Op. 10 n.º 9 de Chopin, Scriabin y Debussy; " +
                "las últimas Sinfonías de Bach y tres preludios y fugas de El clave bien temperado; la Sonata Op. 2 n.º 1 de Beethoven completa, la Op. 10 n.º 1 " +
                "y la Marcha turca de Mozart; el Nocturno Op. 9 n.º 2 de Chopin, impromptus de Schubert, Grieg y Brahms; Albéniz y Scarlatti; Debussy y Rachmaninov.",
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
        val c50 = rep("czerny-740-50", "Estudio Op. 740 n.º 50", "C. Czerny (El arte de la agilidad, Op. 740)", "Czerny Op.740", 160.0,
            "C. Czerny: el último estudio del Op. 740, brillante, con escalas y arpegios por todo el teclado.")
        val terceras = rep("czerny-terceras", "Estudio de terceras dobles", "C. Czerny", "Czerny double notes", 120.0,
            "C. Czerny: terceras dobles en la derecha. La voz de arriba, ligada; la mano, ligera, sin apretar.")
        val op109 = mut(484, "Estudio Op. 10 n.º 9 en Fa menor", "F. Chopin", 144.0,
            "F. Chopin: el primer estudio del Op. 10 que se aborda. La izquierda abre y cierra la mano en arpegios amplios; la derecha, agitada, en octavas y acordes.")
        val scriabin21 = mut(1029, "Estudio Op. 2 n.º 1 en Do♯ menor", "A. Scriabin", 60.0,
            "A. Scriabin, con 15 años: un estudio de sonido y de acordes amplios, melancólico y muy cantado, todavía cercano a Chopin.")
        val gradus = rep("debussy-gradus", "Doctor Gradus ad Parnassum (Children's Corner)", "C. Debussy", "Debussy Children's Corner", 112.0,
            "C. Debussy: una burla cariñosa de los estudios de Clementi. Semicorcheas iguales, muy claras, que se van perdiendo en ensoñaciones.")
        val op106 = rep("chopin-10-06", "Estudio Op. 10 n.º 6 en Mi♭ menor", "F. Chopin", "Chopin Op.10 n.6", 34.0,
            "F. Chopin: un estudio lento. La melodía de la derecha, muy cantada, sobre una voz interior de semicorcheas cromáticas que tiene que sonar legato y casi imperceptible.")
        val op251 = mut(489, "Estudio Op. 25 n.º 1 en La♭ mayor («Arpa eólica»)", "F. Chopin", 104.0,
            "F. Chopin: arpegios amplios y suaves en las dos manos, como un arpa movida por el viento. La melodía, en el quinto dedo, por encima de todo.")
        val pre3 = mut(2159, "Preludio Op. 28 n.º 3 en Sol mayor", "F. Chopin", 120.0)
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
        val p10 = mut(545, "$WTC: Preludio n.º 10 en Mi menor, BWV 855", BACH, 66.0,
            "J. S. Bach: una melodía ornamentada sobre un bajo continuo, que se convierte en un Presto de semicorcheas.")
        val f10 = mut(546, "$WTC: Fuga n.º 10 en Mi menor, BWV 855", BACH, 120.0, "J. S. Bach: la única fuga a dos voces del libro, rápida y con octavas paralelas.")
        // Clásico
        val b21i = mut(1211, "Sonata Op. 2 n.º 1 en Fa menor (I. Allegro)", LVB, 190.0,
            "L. van Beethoven: su primera sonata publicada. El tema, un arpegio ascendente (el «cohete de Mannheim») que termina en un giro brusco.")
        val b21ii = mut(2070, "Sonata Op. 2 n.º 1 (II. Adagio)", LVB, 46.0, "L. van Beethoven: un Adagio que viene de un cuarteto de juventud; ornamentos amplios y cantables.")
        val b21iii = mut(1276, "Sonata Op. 2 n.º 1 (III. Menuetto)", LVB, 168.0)
        val b21iv = mut(1277, "Sonata Op. 2 n.º 1 (IV. Prestissimo)", LVB, 180.0,
            "L. van Beethoven: tresillos en la izquierda y acordes violentos en la derecha. Resistencia y control.")
        val b101i = mut(778, "Sonata Op. 10 n.º 1 en Do menor (I. Allegro molto e con brio)", LVB, 164.0,
            "L. van Beethoven: Do menor, la tonalidad dramática de Beethoven. Contrastes súbitos entre acordes fuertes y respuestas piano.")
        val b101iii = mut(779, "Sonata Op. 10 n.º 1 (III. Finale: Prestissimo)", LVB, 166.0)
        val menuetto331 = mut(613, "Sonata KV 331 (II. Menuetto)", "W. A. Mozart", 134.0)
        val turca = mut(108, "Sonata KV 331 (III. Rondó alla turca)", "W. A. Mozart", 60.0,
            "W. A. Mozart: la Marcha turca imita a las bandas de jenízaros otomanos. Las octavas quebradas y los acordes arpegiados de la izquierda son los platillos y tambores.")
        val k570 = rep("mozart-sonata-k570-1", "Sonata en Si♭ mayor, KV 570 (I. Allegro)", "W. A. Mozart", "Mozart KV 570", 143.0)
        // Romántico
        val noct92 = mut(1590, "Nocturno Op. 9 n.º 2 en Mi♭ mayor", "F. Chopin", 66.0,
            "F. Chopin: el nocturno más famoso. La melodía vuelve cada vez más adornada: los ornamentos se cantan, no se tocan como un ejercicio.")
        val noct91 = mut(582, "Nocturno Op. 9 n.º 1 en Si♭ menor", "F. Chopin", 116.0)
        val vals642 = rep("chopin-vals-64-2", "Vals Op. 64 n.º 2 en Do♯ menor", "F. Chopin", "Chopin Vals Op.64 n.2", 109.0,
            "F. Chopin: tres secciones (un vals melancólico, un più mosso en corcheas giratorias y un trío lento en Re♭) que se alternan.")
        val imp899_2 = mut(1551, "Impromptu Op. 90 n.º 2 en Mi♭ mayor, D. 899", "F. Schubert", 160.0,
            "F. Schubert: tresillos rapidísimos de la derecha sobre una izquierda ligera, y una sección central furiosa en Si menor. Igualdad absoluta y sin tensión.")
        val imp935_2 = mut(1195, "Impromptu Op. 142 n.º 2 en La♭ mayor, D. 935", "F. Schubert", 100.0)
        val troldhaugen = mut(781, "Día de boda en Troldhaugen, Piezas líricas Op. 65 n.º 6", "E. Grieg", 120.0,
            "E. Grieg: compuesta para sus bodas de plata. Una marcha festiva con acordes amplios y una sección central íntima.")
        val brahms118 = mut(535, "Intermezzo", "J. Brahms", 80.0,
            "J. Brahms: la música íntima de su última época. Varias voces dentro de los acordes: escúchalas todas.")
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
        val reverie = rep("debussy-reverie", "Rêverie", "C. Debussy", "Debussy Rêverie", 76.0)
        // ================================================================== PRIMER TRIMESTRE
        level(1, "Primer trimestre · El clave bien temperado y la sonata de Beethoven", "Preludio y fuga, la Op. 2 n.º 1 y el nocturno de Chopin.", "Semanas 1-12") {
            unidad(11, "El preludio y la fuga",
                "El clave bien temperado y la primera sonata de Beethoven.",
                L(listOf("Entender y tocar una fuga a tres voces", "Un primer movimiento de Beethoven con carácter dramático", "Escalas en terceras dobles con la derecha"),
                    "Estudia la fuga como un análisis: marca con colores el sujeto, la respuesta y el contrasujeto. Toca cada voz sola, luego por parejas. " +
                        "Cuando la toques entera, el sujeto tiene que oírse en cada entrada sin golpearlo.",
                    "Canta el sujeto de la fuga y tócalo en otra tonalidad. Después intenta escribir un contrasujeto propio de dos compases.",
                    "El clave bien temperado" to "Bach escribió dos libros de 24 preludios y fugas, uno en cada tonalidad mayor y menor (1722 y 1742). " +
                        "Demostraban que con un temperamento adecuado se podía tocar en todas las tonalidades. Schumann lo llamó «el pan de cada día» del músico.",
                    "La fuga" to "Una forma contrapuntística en la que un tema (sujeto) entra en cada voz sucesivamente. Exposición, episodios (pasajes libres que modulan) y nuevas entradas en otras tonalidades.",
                    "Beethoven joven" to "La Sonata Op. 2 n.º 1 (1795), dedicada a Haydn, ya tiene cuatro movimientos, como una sinfonía, y un dramatismo que no tenían las sonatas de su maestro.",
                ), MIN,
                listOf(tec(11, 1, ESCALA, "Cm", TMJ, 108.0, octaves = 4, value = 0.5), tec(11, 2, ARPEGIO_DIS7, "Cm", TMJ, 88.0, octaves = 4, value = 0.5),
                    tec(11, 3, ESCALA_TERCERAS, "C", TMD, 60.0, octaves = 2)),
                rd("Cm", listOf(MELODIA_MI, BLANCAS, ALTERNAS), Rh.PS4 + Rh.S4 + Rh.SINC4, 88.0),
                ear(11, "Intervalos: todos (1)", interval("2m", "2M", "3m", "3M", "4J", "4A", "5J", "6m", "6M", "7m", "7M", "8J", rounds = 20, pass = 17)),
                c50,
                listOf(ItemKind.BARROCA to p2, ItemKind.BARROCA to f2, ItemKind.CLASICA to b21i),
                listOf(s5, menuetto331),
            )
            unidad(12, "El Nocturno Op. 9 n.º 2",
                "El belcanto de Chopin y el Adagio de Beethoven.",
                L(listOf("Tocar ornamentos románticos con naturalidad", "Un Adagio clásico con un sonido cantabile", "Escalas en décimas"),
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
                listOf(ItemKind.ROMANTICA to noct92, ItemKind.CLASICA to b21ii, ItemKind.CLASICA to b21iii),
                listOf(gondola, s8),
            )
            unidad(13, "El final de la sonata y la malagueña",
                "El Prestissimo de Beethoven y Albéniz.",
                L(listOf("Terminar la Sonata Op. 2 n.º 1 completa", "Tocar ritmos flamencos con firmeza", "Octavas legato en las dos manos"),
                    "En el Prestissimo, la resistencia se entrena: toca el movimiento entero lento, después por secciones a tempo con pausas, y solo al final de una vez. Si notas dolor, para.",
                    "Toca el ritmo de la malagueña en el atril (como una guitarra) antes de tocar las notas.",
                    "Isaac Albéniz" to "(1860-1909). Niño prodigio que dio conciertos por medio mundo, llevó la música andaluza al piano. Recuerdos de viaje son siete piezas de juventud; luego vendría Iberia.",
                    "La malagueña" to "Un cante flamenco de Málaga, en compás ternario, con una copla libre sobre un acompañamiento de guitarra.",
                ), MIN,
                listOf(tec(13, 1, ESCALA, "Fm", TMJ, 108.0, octaves = 4, value = 0.5), tec(13, 2, ARPEGIO, "Fm", TMJ, 96.0, octaves = 4, value = 0.5),
                    tec(13, 3, ESCALA_OCTAVAS, "F", TMJ, 80.0, octaves = 2, value = 0.5)),
                rd("Fm", listOf(QUINTAS, ALTERNAS, MI), Rh.P3 + Rh.S3, 84.0, beats = 3),
                ear(13, "Ritmos con tresillos y síncopas", rhythm("e", "q", "s", "e.", "q.", "h", bars = 2, tempo = 84.0)),
                scriabin21,
                listOf(ItemKind.CLASICA to b21iv, ItemKind.ESPANOLA to rumores, ItemKind.BARROCA to s10),
                listOf(s8, mut(1650, "Consolación n.º 4, S. 172", "F. Liszt", 60.0)),
            )
            examen(19, "Examen del primer trimestre",
                "Técnica, un estudio, dos obras, primera vista y oído.",
                L(listOf("Demostrar lo trabajado en el trimestre"),
                    "En el grado medio, el tribunal suele pedir un preludio y fuga completo y un movimiento de sonata. Ensáyalos seguidos, de memoria.",
                    null,
                    "Cómo es el examen" to "Escalas en terceras y décimas, arpegios, un estudio, dos obras (de memoria), primera vista y oído.",
                ), MIN,
                listOf(tec(19, 1, ESCALA, "Fm", TMJ, 112.0, octaves = 4, value = 0.5), tec(19, 2, ESCALA_TERCERAS, "C", TMD, 66.0, octaves = 2)),
                listOf(c50, terceras, scriabin21),
                listOf(p2, f2, b21i, noct92, b21ii, b21iv, rumores),
                rd("Eb", listOf(BLANCAS), Rh.P4, 80.0),
                ear(19, "Oído: acordes", quality("", "m", "7", "maj7", "m7", "dim", "dim7", "aug", rounds = 18, pass = 15)),
            )
        }
        // ================================================================== SEGUNDO TRIMESTRE
        level(2, "Segundo trimestre · El Op. 10 de Chopin y el impromptu", "El primer estudio de Chopin, Schubert, Mozart y Debussy.", "Semanas 13-24") {
            unidad(21, "El primer estudio de Chopin",
                "El Op. 10 n.º 9 y la Marcha turca.",
                L(listOf("Tocar el Estudio Op. 10 n.º 9 con la izquierda flexible", "Una fuga de Bach rápida a dos voces", "La Marcha turca con carácter y ligereza"),
                    "En el Op. 10 n.º 9, la izquierda abarca una décima: la mano no se estira, rota sobre el pulgar y el brazo la acompaña. Practica la izquierda sola en bloques (acordes) y luego como está escrita.",
                    "Toca la Marcha turca exagerando los «tambores» de la izquierda; después, con el equilibrio de sonido correcto.",
                    "Los Estudios de Chopin" to "Veinticuatro estudios (Op. 10 y 25) y tres nuevos. Cada uno trabaja un problema técnico, pero son obras de concierto: Chopin unió por primera vez la técnica y la poesía.",
                    "El estilo alla turca" to "En el siglo XVIII se pusieron de moda en Viena las bandas militares turcas. Mozart y Beethoven imitaron sus tambores, platillos y triángulos.",
                ), MIN,
                listOf(tec(21, 1, ESCALA, "Am", TMJ, 112.0, octaves = 4, value = 0.5), tec(21, 2, ARPEGIO, "A", TMJ, 96.0, octaves = 4, value = 0.5),
                    tec(21, 3, ESCALA_OCTAVAS, "A", TMJ, 84.0, octaves = 2, staccato = true)),
                rd("A", listOf(MD, QUINTAS, ALTERNAS), Rh.PS4 + Rh.S4 + Rh.SINC4, 88.0),
                ear(21, "Melodías de doce notas en menor", melody(k.scale("Am", 4, 8), 12)),
                op109,
                listOf(ItemKind.CLASICA to turca, ItemKind.BARROCA to p10, ItemKind.BARROCA to f10),
                listOf(menuetto331, s13),
            )
            unidad(22, "Schubert: el impromptu",
                "La velocidad sin peso y el vals de Chopin.",
                L(listOf("Tocar tresillos rapidísimos, iguales y sin tensión", "Un vals de Chopin con tres caracteres distintos", "Arpegios de séptima disminuida en movimiento"),
                    "En el Impromptu en Mi♭, los tresillos tienen que salir de dedos muy cerca de las teclas y el brazo flotando. Estúdialos con ritmos (largo-corto, corto-largo) " +
                        "y por impulsos; nunca más deprisa de lo que permite la relajación.",
                    "Toca el trío del vals (en Re♭) y después improvisa otra melodía sobre su misma armonía.",
                    "Los Impromptus de Schubert" to "Ocho piezas en dos colecciones (D. 899 y D. 935, de 1827). El nombre lo puso el editor: sugiere algo improvisado, pero son obras de una gran arquitectura.",
                    "La séptima disminuida" to "El acorde formado por terceras menores (por ejemplo Si-Re-Fa-La♭). Divide la octava en cuatro partes iguales y aparece en todos los momentos dramáticos del romanticismo.",
                ), MIN,
                listOf(tec(22, 1, ESCALA, "Ab", TMJ, 112.0, octaves = 4, value = 0.5), tec(22, 2, ARPEGIO_DIS7, "C#m", TMJ, 92.0, octaves = 4, value = 0.5),
                    tec(22, 3, CROMATICA, "C", TMJ, 112.0, octaves = 4, value = 0.25)),
                rd("C#m", listOf(BORDON, BLANCAS, MD), Rh.P3 + Rh.S3, 84.0, beats = 3),
                ear(22, "Grados con séptimas", degrees("I", "Imaj7", "ii7", "IV", "V7", "vi", "iii", rounds = 18, pass = 14)),
                gradus,
                listOf(ItemKind.ROMANTICA to imp899_2, ItemKind.ROMANTICA to vals642),
                listOf(imp935_2, dumka),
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
                pre3,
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
                listOf(op109, gradus, pre3),
                listOf(turca, p10, f10, imp899_2, vals642, clair, s15),
                rd("C#m", listOf(BORDON), Rh.P4, 80.0),
                ear(29, "Oído: grados", degrees("I", "ii", "iii", "IV", "V", "V7", "vi", "ii7", rounds = 18, pass = 14)),
            )
        }
        // ================================================================== TERCER TRIMESTRE
        level(3, "Tercer trimestre · Do menor, Grieg, Brahms y Rachmaninov", "La Op. 10 n.º 1 de Beethoven, la pieza lírica y la elegía rusa.", "Semanas 25-36") {
            unidad(31, "Beethoven en Do menor",
                "La Sonata Op. 10 n.º 1 y el Preludio en Re menor.",
                L(listOf("Tocar los contrastes súbitos de Beethoven con control", "Un preludio y fuga en Re menor", "Escalas en terceras con las dos manos"),
                    "Los sforzandi y los contrastes súbitos de Beethoven necesitan preparación: el peso del brazo se prepara antes del acorde y se suelta inmediatamente después. Nunca empujes desde el hombro.",
                    "Toca el tema inicial de la sonata en Do mayor y compara el carácter.",
                    "Do menor en Beethoven" to "La Patética, el Concierto n.º 3, la Quinta Sinfonía... Do menor es la tonalidad del Beethoven heroico y trágico.",
                    "Allegro molto e con brio" to "Las indicaciones de tempo de Beethoven incluyen el carácter: brio es energía, fuego.",
                ), MIN,
                listOf(tec(31, 1, ESCALA, "C#m", TMJ, 112.0, octaves = 4, value = 0.5), tec(31, 2, ARPEGIO_7, "G", TMJ, 100.0, octaves = 4, value = 0.5),
                    tec(31, 3, ESCALA_TERCERAS, "G", TMD, 66.0, octaves = 2)),
                rd("Cm", listOf(MD, MI, ALTERNAS), Rh.PS4 + Rh.S4 + Rh.SINC4, 92.0),
                ear(31, "Melodías de doce notas", melody(k.scale("C", 4, 8), 12)),
                op106,
                listOf(ItemKind.CLASICA to b101i, ItemKind.BARROCA to p6, ItemKind.BARROCA to f6),
                listOf(s14, gondola),
            )
            unidad(32, "Grieg y Brahms",
                "La pieza lírica de concierto y el intermezzo.",
                L(listOf("Tocar acordes amplios con un sonido lleno sin dureza", "Varias voces dentro de los acordes", "Un nocturno de Chopin de juventud"),
                    "Para un sonido lleno sin dureza, el peso viene del brazo y la muñeca amortigua; los dedos son firmes pero no rígidos. Escucha el final de cada acorde, no solo su ataque.",
                    "Toca solo la voz superior del Intermezzo de Brahms, luego solo el bajo. Después, toca la obra intentando que se oigan las dos a la vez.",
                    "Johannes Brahms" to "(1833-1897). Sus piezas tardías (Op. 116 a 119) son como confesiones: Clara Schumann las llamó «perlas».",
                    "Troldhaugen" to "La casa de Grieg junto a Bergen, en Noruega, donde hoy está su tumba y un museo.",
                ), MIN,
                listOf(tec(32, 1, ESCALA, "B", TMJ, 116.0, octaves = 4, value = 0.5), tec(32, 2, ARPEGIO, "G#m", TMJ, 100.0, octaves = 4, value = 0.5),
                    tec(32, 3, ESCALA_OCTAVAS, "Eb", TMJ, 88.0, octaves = 2, value = 0.5)),
                rd("B", listOf(BLANCAS, QUINTAS, MD), Rh.P4 + Rh.S4 + Rh.PS4, 88.0),
                ear(32, "Acordes de séptima", quality("7", "maj7", "m7", "dim7", rounds = 18, pass = 15)),
                op251,
                listOf(ItemKind.ROMANTICA to troldhaugen, ItemKind.ROMANTICA to brahms118),
                listOf(noct91, imp935_2, k570),
            )
            unidad(33, "Rachmaninov y el programa del curso",
                "La elegía rusa y el repaso del programa.",
                L(listOf("Tocar una melodía apasionada sobre arpegios amplios", "Preparar el programa final de memoria", "Repasar el estudio de Chopin"),
                    "Rachmaninov tenía manos enormes: los arpegios de la izquierda se reparten con la derecha cuando hace falta. Busca la digitación que te permita mantener el legato y el pedal.",
                    "Organiza una audición con el programa del curso: un preludio y fuga, un movimiento de sonata, el estudio de Chopin y una obra romántica o moderna.",
                    "Serguéi Rachmaninov" to "(1873-1943). El último gran pianista-compositor romántico. Los Morceaux de fantaisie Op. 3 son de 1892, cuando tenía 19 años.",
                    "El programa de grado medio" to "En los exámenes de grado medio se presentan cuatro obras: una barroca, una clásica, una romántica y una moderna o española, además de estudios.",
                ), MIN,
                listOf(tec(33, 1, ESCALA, "Ebm", TMJ, 112.0, octaves = 4, value = 0.5), tec(33, 2, ARPEGIO_DIS7, "Ebm", TMJ, 96.0, octaves = 4, value = 0.5),
                    tec(33, 3, ESCALA_DECIMAS, "G", TMJ, 96.0, octaves = 2, value = 0.5)),
                rd("Ebm", listOf(BLANCAS, MELODIA_MI, ALTERNAS), Rh.PS4 + Rh.S4 + Rh.SINC4, 88.0),
                ear(33, "Grados: todos", degrees("I", "ii", "iii", "IV", "V", "V7", "vi", "ii7", rounds = 18, pass = 15)),
                op109,
                listOf(ItemKind.MODERNA to elegia, ItemKind.CLASICA to b101iii, ItemKind.ESPANOLA to k466),
                listOf(arabesca2, s14),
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
                listOf(op109, op106, op251),
                listOf(b101i, p6, f6, troldhaugen, brahms118, elegia, b101iii, p2, f2, clair),
                rd("Ebm", listOf(ALTERNAS), Rh.P4, 80.0),
                ear(39, "Oído: intervalos", interval("2m", "2M", "3m", "3M", "4J", "4A", "5J", "6m", "6M", "7m", "7M", "8J", rounds = 20, pass = 17)),
            )
        }
    }
}
