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
 * Escuela PianoPRO · 5.º de Enseñanzas Profesionales.
 * Dos horas de estudio diario. Estudios de Chopin (Op. 10 n.º 2, 6, 9 y 10, Op. 25 n.º 5); El clave bien temperado I y II;
 * la Op. 10 n.º 2 completa, la Op. 10 n.º 1, la Op. 90 y la Op. 78 de Beethoven; la Fantasía-Impromptu, impromptus de Schubert,
 * nocturnos de Chopin y Liszt; Triana de Albéniz y Scarlatti; Preludios de Debussy y Rachmaninov.
 */
object SchoolEP5 {
    const val ID = "ep5"
    private val k = SchoolKit(ID, "5.º de Enseñanzas Profesionales")
    private const val MIN = 120
    private const val BACH = "J. S. Bach"
    private const val WTC = "El clave bien temperado I"
    private const val WTC2 = "El clave bien temperado II"
    private const val LVB = "L. van Beethoven"

    val course: UnitCourse by lazy {
        val b = UnitBuilder(ID)
        b.build()
        UnitCourse(
            ID, "Escuela PianoPRO · 5.º de Enseñanzas Profesionales",
            "Quinto curso de grado medio: Beethoven, los estudios de Chopin y los Preludios de Debussy",
            "El quinto curso de las Enseñanzas Profesionales, con dos horas de estudio al día. Tres trimestres de tres unidades " +
                "(unas tres semanas cada una) y un examen al final de cada trimestre. Técnica: escalas y arpegios en todas las tonalidades a 132, octavas, " +
                "terceras dobles con las dos manos y décimas. Repertorio: Estudios de Chopin (Op. 10 n.º 2, 6, 9 y 10, Op. 25 n.º 5); " +
                "preludios y fugas de los dos libros de El clave bien temperado; la Op. 10 n.º 2 completa, la Op. 10 n.º 1, la Op. 90 y la Op. 78 de Beethoven; " +
                "la Fantasía-Impromptu y dos nocturnos de Chopin, impromptus de Schubert y el Sueño de amor de Liszt; Triana de Albéniz y Scarlatti; " +
                "Preludios de Debussy y de Rachmaninov.",
            "Para quien ha superado 4.º de Enseñanzas Profesionales.",
            "Lecturas originales de PianoPRO; partituras de Mutopia (dominio público, con PDF) y transcripciones del conjunto PDMX (CC0 / dominio público).",
            dailyMinutes = MIN,
            levels = b.levels.toList(),
        )
    }

    private fun UnitBuilder.build() = with(k) {
        fun pd(file: String, title: String, composer: String, tempo: Double, note: String? = null) = rep(file, title, composer, "$composer $title", tempo, note)
        // Estudios
        val op102 = mut(508, "Estudio Op. 10 n.º 2 en La menor (cromático)", "F. Chopin", 144.0,
            "F. Chopin: escalas cromáticas con los dedos 3, 4 y 5 de la derecha mientras el pulgar y el índice tocan acordes. El estudio de la independencia de los dedos débiles.")
        val op109 = mut(484, "Estudio Op. 10 n.º 9 en Fa menor", "F. Chopin", 144.0,
            "F. Chopin: la izquierda abre y cierra la mano en arpegios amplios; la derecha, agitada, en octavas y frases entrecortadas.")
        val op106 = rep("chopin-10-06", "Estudio Op. 10 n.º 6 en Mi♭ menor", "F. Chopin", "Chopin Op.10 n.6", 34.0,
            "F. Chopin: un estudio lento. La melodía de la derecha, muy cantada, sobre una voz interior de semicorcheas cromáticas que tiene que sonar legato y casi imperceptible.")
        val pre24 = mut(2221, "Preludio Op. 28 n.º 24 en Re menor", "F. Chopin", 120.0,
            "F. Chopin: el último preludio, tempestuoso, con la izquierda en arpegios amplios de principio a fin. Se estudia como un estudio para la izquierda.")
        val op255 = pd("chopin-25-05", "Estudio Op. 25 n.º 5 en Mi menor", "F. Chopin", 183.0,
            "F. Chopin: notas cortas y apoyaturas juguetonas en la derecha; en el centro, una melodía en la izquierda, muy cantada.")
        val op1010 = pd("chopin-10-10", "Estudio Op. 10 n.º 10 en La♭ mayor", "F. Chopin", 60.0,
            "F. Chopin: sextas y octavas quebradas en la derecha, con acentos que cambian de sitio. Hans von Bülow decía que quien lo tocara bien había llegado a la cima.")
        // Barroco
        val p3 = mut(561, "$WTC: Preludio n.º 3 en Do♯ mayor, BWV 848", BACH, 144.0,
            "J. S. Bach: en 3/8, rapidísimo, con las manos intercambiándose los papeles. Siete sostenidos: la lectura es parte del trabajo.")
        val f3 = mut(569, "$WTC: Fuga n.º 3 en Do♯ mayor, BWV 848", BACH, 96.0)
        val p8 = mut(563, "$WTC: Preludio n.º 8 en Mi♭ menor, BWV 853", BACH, 80.0,
            "J. S. Bach: una zarabanda lenta y solemne, uno de los momentos más profundos del libro.")
        val f8 = mut(597, "$WTC: Fuga n.º 8 en Re♯ menor, BWV 853", BACH, 74.0,
            "J. S. Bach: una fuga a tres voces con el sujeto invertido y aumentado (en valores el doble de largos). Una obra maestra del contrapunto.")
        val p2ii = mut(316, "$WTC2: Preludio n.º 2 en Do menor, BWV 871", BACH, 120.0)
        val f2ii = mut(9, "$WTC2: Fuga n.º 2 en Do menor, BWV 871", BACH, 58.0)
        val p16 = mut(806, "$WTC: Preludio n.º 16 en Sol menor, BWV 861", BACH, 27.0)
        val f16 = mut(805, "$WTC: Fuga n.º 16 en Sol menor, BWV 861", BACH, 68.0)
        // Clásico
        val b102i = mut(992, "Sonata Op. 10 n.º 2 en Fa mayor (I. Allegro)", LVB, 96.0,
            "L. van Beethoven: una de sus sonatas con más humor, llena de sorpresas, silencios y cambios de registro.")
        val b102ii = mut(993, "Sonata Op. 10 n.º 2 (II. Allegretto)", LVB, 178.0, "L. van Beethoven: un Allegretto en Fa menor, misterioso, con un trío que canta en acordes.")
        val b102iii = mut(994, "Sonata Op. 10 n.º 2 (III. Presto)", LVB, 148.0, "L. van Beethoven: un final fugado y rapidísimo. Que se oigan las entradas del tema.")
        val b101i = mut(778, "Sonata Op. 10 n.º 1 en Do menor (I. Allegro molto e con brio)", LVB, 164.0,
            "L. van Beethoven: Do menor, la tonalidad dramática de Beethoven. Contrastes súbitos entre acordes fuertes y respuestas piano.")
        val b101iii = mut(779, "Sonata Op. 10 n.º 1 (III. Finale: Prestissimo)", LVB, 166.0, "L. van Beethoven: un final breve y nervioso, lleno de preguntas y silencios.")
        val op90i = mut(906, "Sonata Op. 90 en Mi menor (I. Con vivacidad y siempre con sentimiento y expresión)", LVB, 156.0,
            "L. van Beethoven: la primera sonata con indicaciones en alemán. Dos movimientos: el primero, apasionado y conciso.")
        val op90ii = mut(909, "Sonata Op. 90 (II. No demasiado rápido y muy cantable)", LVB, 72.0,
            "L. van Beethoven: un rondó lírico que parece un Lied de Schubert. La melodía vuelve muchas veces: cada vez con un color distinto.")
        val op78i = mut(1137, "Sonata Op. 78 en Fa♯ mayor «A Teresa» (I. Adagio cantabile – Allegro ma non troppo)", LVB, 40.0,
            "L. van Beethoven: dedicada a Teresa Brunsvik. Beethoven decía que era una de sus sonatas favoritas. Íntima, lírica, en Fa♯ mayor.")
        val op78ii = mut(1161, "Sonata Op. 78 (II. Allegro vivace)", LVB, 128.0)
        // Romántico
        val fantImp = mut(1693, "Fantasía-Impromptu Op. 66 en Do♯ menor", "F. Chopin", 168.0,
            "F. Chopin: cuatro semicorcheas en la derecha contra tresillos en la izquierda (cuatro contra tres). La sección central es una de las melodías más famosas de Chopin.")
        val noct481 = pd("chopin-nocturno-48-1", "Nocturno Op. 48 n.º 1 en Do menor", "F. Chopin", 48.0,
            "F. Chopin: el más dramático de los nocturnos. Una melodía trágica, un coral central que crece hasta las octavas y la vuelta del tema, agitada.")
        val noct152 = pd("chopin-nocturno-15-2", "Nocturno Op. 15 n.º 2 en Fa♯ mayor", "F. Chopin", 40.0,
            "F. Chopin: una melodía ornamentada, una sección central agitada (Doppio movimento) y la vuelta del tema, aún más adornado.")
        val pre45 = mut(1776, "Preludio Op. 45 en Do♯ menor", "F. Chopin", 120.0,
            "F. Chopin: un preludio aislado, improvisatorio, con modulaciones lejanas y una cadencia. Muy distinto de los del Op. 28.")
        val imp935_1 = mut(1194, "Impromptu Op. 142 n.º 1 en Fa menor, D. 935", "F. Schubert", 110.0,
            "F. Schubert: casi una sonata en miniatura. Una sección con cruces de manos, un diálogo entre graves y agudos, y una melodía de gran tristeza.")
        val imp899_1 = mut(1192, "Impromptu Op. 90 n.º 1 en Do menor, D. 899", "F. Schubert", 88.0)
        val imp935_4 = mut(1689, "Impromptu Op. 142 n.º 4 en Fa menor, D. 935", "F. Schubert", 95.0)
        val liebestraum = rep("liszt-liebestraum-3", "Sueño de amor n.º 3, S. 541", "F. Liszt", "Liszt Liebestraum", 143.0,
            "F. Liszt: la melodía, en el centro del teclado, repartida entre los pulgares; arpegios por encima y por debajo. Dos cadencias brillantes.")
        // Española y moderna
        val triana = rep("albeniz-triana", "Triana (Iberia, cuaderno II)", "I. Albéniz", "Albéniz Iberia Triana", 94.0,
            "I. Albéniz: Iberia es la cima del piano español. Triana, el barrio gitano de Sevilla, en ritmo de pasodoble y sevillanas, con una escritura densa y brillante.")
        val k116 = pd("scarlatti-k116", "Sonata en Do menor, K. 116", "D. Scarlatti", 100.0)
        val k138 = pd("scarlatti-k138", "Sonata en Re menor, K. 138", "D. Scarlatti", 120.0)
        val rach32 = mut(2033, "Preludio en Do♯ menor, Op. 3 n.º 2", "S. Rachmaninov", 60.0,
            "S. Rachmaninov: las tres notas iniciales, como campanas rusas. Acordes en cuatro pentagramas en la sección final: el peso de todo el cuerpo, sin dureza.")
        val rach235 = mut(2001, "Preludio en Sol menor, Op. 23 n.º 5", "S. Rachmaninov", 108.0,
            "S. Rachmaninov: una marcha con acordes rítmicos y una sección central lírica, con una melodía amplia sobre arpegios.")
        val rach231 = mut(1958, "Preludio en Fa♯ menor, Op. 23 n.º 1", "S. Rachmaninov", 58.0)
        val catedral = pd("debussy-catedral", "La catedral sumergida (Preludios I, n.º 10)", "C. Debussy", 65.0,
            "C. Debussy: una leyenda bretona: la catedral de Ys emerge del mar y vuelve a hundirse. Acordes paralelos y campanas en tres planos sonoros.")
        val minstrels = pd("debussy-minstrels", "Minstrels (Preludios I, n.º 12)", "C. Debussy", 79.0,
            "C. Debussy: los cómicos ambulantes del music-hall: banjos, tambores y gags. Ritmo preciso y mucho humor.")
        val preludioBerg = pd("debussy-preludio-bergamasca", "Preludio (Suite bergamasque)", "C. Debussy", 96.0)
        val valseRom = pd("debussy-valse-romantique", "Valse romantique", "C. Debussy", 109.0)
        // ================================================================== PRIMER TRIMESTRE
        level(1, "Primer trimestre · Beethoven con humor y Rachmaninov", "La Sonata Op. 10 n.º 2 completa, tres estudios de Chopin y el Preludio en Do♯ menor.", "Semanas 1-12") {
            unidad(11, "Beethoven con humor",
                "La Sonata Op. 10 n.º 2 y un preludio y fuga en siete sostenidos.",
                L(listOf("Tocar los cambios súbitos de carácter de Beethoven", "Leer y tocar un preludio y fuga en siete sostenidos", "Un estudio de independencia de los dedos débiles"),
                    "Con dos horas diarias, organiza el estudio en bloques: 20 minutos de técnica, 30 de estudio, 30 de Bach y 40 de la sonata y las demás obras, con pausas cortas entre bloques. " +
                        "En el Op. 10 n.º 2, empieza con 3-4-5 solos, sin los acordes, y después añade los acordes muy ligeros.",
                    "Busca en la sonata los momentos de humor (silencios inesperados, cambios de registro) y exagéralos un día; después, tócalos con naturalidad.",
                    "El Op. 10" to "Tres sonatas que Beethoven publicó en 1798. La segunda, en Fa mayor, es la más ligera: en el primer movimiento el tema vuelve en una tonalidad equivocada, como si se hubiera perdido.",
                    "Cinco y seis" to "En los dos últimos cursos de grado medio se preparan las pruebas de acceso al Superior: un programa de concierto con estudios, Bach, sonata, romántica y moderna.",
                ), MIN,
                listOf(tec(11, 1, ESCALA, "C#", TMJ, 132.0, octaves = 4, value = 0.25), tec(11, 2, ARPEGIO, "C#", TMJ, 116.0, octaves = 4, value = 0.5),
                    tec(11, 3, CROMATICA, "A", TMJ, 132.0, octaves = 4, value = 0.25)),
                rd("C#", listOf(MD, QUINTAS, ALTERNAS), Rh.PS4 + Rh.S4 + Rh.SINC4, 96.0),
                ear(11, "Intervalos: todos (1)", interval("2m", "2M", "3m", "3M", "4J", "4A", "5J", "6m", "6M", "7m", "7M", "8J", rounds = 20, pass = 18)),
                op102,
                listOf(ItemKind.CLASICA to b102i, ItemKind.BARROCA to p3, ItemKind.BARROCA to f3),
                listOf(k116, imp899_1),
            )
            unidad(12, "El Nocturno en Do menor",
                "El nocturno dramático y el final fugado de la Op. 10 n.º 2.",
                L(listOf("Un nocturno que crece desde el pianissimo hasta las octavas fortissimo", "Terminar la Sonata Op. 10 n.º 2 completa", "Notas cortas y ligeras en la derecha"),
                    "En el Nocturno Op. 48 n.º 1, el coral central empieza pianissimo y crece durante una página entera. Planifica el crescendo: marca en la partitura los niveles (pp, p, mp, mf, f, ff) y respétalos.",
                    "Toca solo la melodía del nocturno cantándola. Después, el coral central como si lo cantara un coro.",
                    "El Op. 48" to "Dos nocturnos de 1841. El de Do menor es el más grande de Chopin: casi una balada.",
                    "La sonata completa" to "El Presto de la Op. 10 n.º 2 empieza como una fuga: el tema entra en la izquierda y las demás voces le responden. Toca los tres movimientos seguidos al menos una vez por semana.",
                ), MIN,
                listOf(tec(12, 1, ESCALA, "Cm", TMJ, 132.0, octaves = 4, value = 0.25), tec(12, 2, ARPEGIO_DIS7, "Cm", TMJ, 116.0, octaves = 4, value = 0.5),
                    tec(12, 3, ESCALA_TERCERAS, "Eb", TMD, 80.0, octaves = 2)),
                rd("Cm", listOf(BLANCAS, BORDON, MELODIA_MI), Rh.P4 + Rh.S4 + Rh.PS4, 92.0),
                ear(12, "Acordes: todos", quality("", "m", "7", "maj7", "m7", "dim", "dim7", "aug", rounds = 20, pass = 18)),
                op255,
                listOf(ItemKind.ROMANTICA to noct481, ItemKind.CLASICA to b102ii, ItemKind.CLASICA to b102iii),
                listOf(valseRom, k116),
            )
            unidad(13, "Rachmaninov: las campanas",
                "El Preludio en Do♯ menor, el Estudio Op. 10 n.º 9 y Scarlatti.",
                L(listOf("Acordes muy amplios con un sonido lleno y sin golpes", "Tocar el Estudio Op. 10 n.º 9 con la izquierda flexible", "Un preludio y fuga del segundo libro"),
                    "En el Op. 10 n.º 9, la izquierda abarca más de una octava: la mano no se estira, rota sobre el pulgar y el brazo la acompaña. Practica la izquierda sola en bloques (acordes) y luego como está escrita. Nunca más de 20 minutos seguidos.",
                    "Escucha campanas reales de una iglesia ortodoxa rusa y compara su sonido con el inicio del preludio de Rachmaninov.",
                    "El preludio en Do♯ menor" to "Rachmaninov lo compuso a los 19 años. Se hizo tan famoso que el público se lo pedía en cada concierto, y él acabó aborreciéndolo.",
                    "El segundo libro" to "Bach completó el segundo libro de El clave bien temperado veinte años después del primero. Sus preludios son más largos, a menudo en forma binaria, como las sonatas de Scarlatti.",
                ), MIN,
                listOf(tec(13, 1, ESCALA, "C#m", TMJ, 132.0, octaves = 4, value = 0.25), tec(13, 2, ARPEGIO, "C#m", TMJ, 116.0, octaves = 4, value = 0.5),
                    tec(13, 3, ESCALA_OCTAVAS, "C#m", TMJ, 104.0, octaves = 2, value = 0.5)),
                rd("C#m", listOf(QUINTAS, MI, ALTERNAS), Rh.PS4 + Rh.S4 + Rh.SINC4, 92.0),
                ear(13, "Ritmos con semicorcheas y puntillos", rhythm("e", "q", "s", "e.", "q.", "h", bars = 2, tempo = 92.0)),
                op109,
                listOf(ItemKind.MODERNA to rach32, ItemKind.ESPANOLA to k138, ItemKind.BARROCA to p2ii, ItemKind.BARROCA to f2ii),
                listOf(valseRom, imp899_1),
            )
            examen(19, "Examen del primer trimestre",
                "Técnica, un estudio, dos obras, primera vista y oído.",
                L(listOf("Demostrar lo trabajado en el trimestre"),
                    "Graba el programa completo y escúchalo con la partitura delante: anota todo lo que no se corresponde con lo escrito.",
                    null,
                    "Cómo es el examen" to "Escalas, arpegios, octavas y terceras, un estudio de Chopin, dos obras (de memoria), primera vista y oído.",
                ), MIN,
                listOf(tec(19, 1, ESCALA, "C#m", TMJ, 138.0, octaves = 4, value = 0.25), tec(19, 2, ESCALA_TERCERAS, "C", TMD, 84.0, octaves = 2)),
                listOf(op102, op255, op109),
                listOf(b102i, p3, f3, noct481, b102ii, b102iii, rach32, k138, p2ii, f2ii),
                rd("C#", listOf(BLANCAS), Rh.P4, 88.0),
                ear(19, "Oído: intervalos", interval("2m", "2M", "3m", "3M", "4J", "4A", "5J", "6m", "6M", "7m", "7M", "8J", rounds = 20, pass = 18)),
            )
        }
        // ================================================================== SEGUNDO TRIMESTRE
        level(2, "Segundo trimestre · Fantasía-Impromptu, Schubert y Debussy", "Cuatro contra tres, la Op. 90 de Beethoven y los Preludios.", "Semanas 13-24") {
            unidad(21, "La Fantasía-Impromptu",
                "Cuatro contra tres y la Sonata Op. 90.",
                L(listOf("Tocar cuatro contra tres con fluidez", "Sextas y octavas quebradas en la derecha", "El primer movimiento de la Op. 90 de Beethoven"),
                    "Para el cuatro contra tres, aprende primero el ritmo combinado con palmas (doce partes: la derecha en 1, 4, 7, 10; la izquierda en 1, 5, 9). Después, en el piano, muy lento, " +
                        "y poco a poco deja de contar y piensa en las dos líneas como independientes.",
                    "Toca la melodía central de la Fantasía-Impromptu en otra tonalidad (Re mayor).",
                    "La Fantasía-Impromptu" to "Chopin nunca la publicó, quizá porque se parecía demasiado a un impromptu de Moscheles. Su amigo Fontana la editó tras su muerte.",
                    "La Op. 90" to "Escrita en 1814 para el conde Lichnowsky. Beethoven le dijo que el primer movimiento era «una lucha entre la cabeza y el corazón» y el segundo «una conversación con la amada».",
                ), MIN,
                listOf(tec(21, 1, ESCALA, "Ab", TMJ, 132.0, octaves = 4, value = 0.25), tec(21, 2, ARPEGIO_7, "Db", TMJ, 120.0, octaves = 4, value = 0.5),
                    tec(21, 3, ESCALA_DECIMAS, "Ab", TMJ, 108.0, octaves = 2, value = 0.5)),
                rd("Ab", listOf(MD, MELODIA_MI, BLANCAS), Rh.PS4 + Rh.S4 + Rh.SINC4, 96.0),
                ear(21, "Melodías de doce notas en menor", melody(k.scale("C#m", 4, 8), 12)),
                op1010,
                listOf(ItemKind.ROMANTICA to fantImp, ItemKind.CLASICA to op90i),
                listOf(p16, f16),
            )
            unidad(22, "Schubert: el Impromptu en Fa menor",
                "La sonata en miniatura y el final de la Op. 90.",
                L(listOf("Cruces de manos seguros en un tempo rápido", "Un rondó lírico con un sonido siempre cantabile", "Repasar el Op. 25 n.º 5 a tempo"),
                    "En el Impromptu en Fa menor, la izquierda cruza por encima de la derecha para tocar notas agudas: mira hacia donde va la mano antes de moverla y déjala caer con el brazo.",
                    "Escucha un Lied de Schubert (por ejemplo, Ständchen) y compara su melodía con el rondó de la Op. 90.",
                    "Los últimos años de Schubert" to "En 1827-1828, enfermo y con poco más de 30 años, escribió los Impromptus, los Momentos musicales, las tres últimas sonatas y el Winterreise.",
                    "Cantabile" to "Beethoven escribió «muy cantable» en alemán sobre el rondó de la Op. 90: el piano tiene que sonar como una voz.",
                ), MIN,
                listOf(tec(22, 1, ESCALA, "Fm", TMJ, 132.0, octaves = 4, value = 0.25), tec(22, 2, ARPEGIO, "Fm", TMJ, 120.0, octaves = 4, value = 0.5),
                    tec(22, 3, ESCALA_TERCERAS, "G", TMD, 84.0, octaves = 2)),
                rd("Fm", listOf(BORDON, ALTERNAS, MD), Rh.P3 + Rh.S3, 92.0, beats = 3),
                ear(22, "Grados con séptimas", degrees("I", "Imaj7", "ii7", "IV", "V7", "vi", "iii", rounds = 20, pass = 16)),
                op255,
                listOf(ItemKind.ROMANTICA to imp935_1, ItemKind.CLASICA to op90ii),
                listOf(imp899_1, k116),
            )
            unidad(23, "Los Preludios de Debussy",
                "La catedral sumergida, los Minstrels y Rachmaninov.",
                L(listOf("Tres planos sonoros a la vez (campanas, coral y resonancia)", "Ritmo preciso y humor en una pieza de music-hall", "Una marcha de Rachmaninov con acordes rítmicos", "Un estudio lento de Chopin, con una voz interior casi imperceptible"),
                    "En La catedral sumergida, el pedal se mantiene durante compases enteros: el equilibrio entre los planos se consigue con el peso de cada dedo. Los bajos, profundos; los acordes, a media voz.",
                    "Debussy puso el título al final de cada preludio, entre paréntesis y con puntos suspensivos, para que el intérprete imaginara antes de leerlo. Toca uno sin mirar el título y escribe tú uno.",
                    "Los Preludios de Debussy" to "Dos libros de doce preludios (1910 y 1913). Cada uno es una imagen: viento, nieve, una catedral, cómicos, una niña.",
                    "Rachmaninov en el Op. 23" to "Diez preludios de 1903. Con el Op. 32 y el Preludio en Do♯ menor, completan 24 preludios en todas las tonalidades, como Bach y Chopin.",
                ), MIN,
                listOf(tec(23, 1, ESCALA, "Gm", TMJ, 138.0, octaves = 4, value = 0.25), tec(23, 2, ARPEGIO_DIS7, "Gm", TMJ, 120.0, octaves = 4, value = 0.5),
                    tec(23, 3, ESCALA_OCTAVAS, "G", TMJ, 108.0, octaves = 2, value = 0.5)),
                rd("Gm", listOf(QUINTAS, BLANCAS, ALTERNAS), Rh.P4 + Rh.S4 + Rh.SINC4, 96.0),
                ear(23, "Intervalos: todos (2)", interval("2m", "2M", "3m", "3M", "4J", "4A", "5J", "6m", "6M", "7m", "7M", "8J", rounds = 22, pass = 20)),
                op106,
                listOf(ItemKind.MODERNA to catedral, ItemKind.MODERNA to minstrels, ItemKind.MODERNA to rach235, ItemKind.MODERNA to rach231),
                listOf(preludioBerg, k116),
            )
            examen(29, "Examen del segundo trimestre",
                "Técnica, un estudio, dos obras, primera vista y oído.",
                L(listOf("Demostrar lo trabajado en el trimestre"),
                    "Toca el programa ante alguien al menos dos veces antes del examen: la presión del público cambia la manera de tocar.",
                    null,
                    "Cómo es el examen" to "Escalas, arpegios, terceras y décimas, un estudio de Chopin, dos obras (de memoria), primera vista y oído.",
                ), MIN,
                listOf(tec(29, 1, ESCALA, "Ab", TMJ, 138.0, octaves = 4, value = 0.25), tec(29, 2, ESCALA_DECIMAS, "Ab", TMJ, 112.0, octaves = 2, value = 0.5)),
                listOf(op1010, op255, op106),
                listOf(fantImp, op90i, imp935_1, op90ii, catedral, minstrels, rach235),
                rd("Fm", listOf(BORDON), Rh.P4, 88.0),
                ear(29, "Oído: acordes", quality("", "m", "7", "maj7", "m7", "dim", "dim7", "aug", rounds = 20, pass = 18)),
            )
        }
        // ================================================================== TERCER TRIMESTRE
        level(3, "Tercer trimestre · Beethoven, Liszt e Iberia", "La Op. 10 n.º 1 en Do menor, el Sueño de amor, Triana y la Op. 78.", "Semanas 25-36") {
            unidad(31, "Beethoven en Do menor",
                "La Sonata Op. 10 n.º 1 y una fuga maestra de Bach.",
                L(listOf("Tocar los contrastes súbitos de Beethoven con control", "Un final Prestissimo claro y nervioso", "Una fuga con el sujeto invertido y aumentado"),
                    "En la Fuga en Re♯ menor, el sujeto aparece del derecho, invertido (al revés) y aumentado (el doble de lento). Señálalos con colores y haz que cada aparición se oiga.",
                    "Toca el tema inicial de la sonata en Do mayor y compara el carácter.",
                    "Do menor en Beethoven" to "La Patética, el Concierto n.º 3, la Quinta Sinfonía... Do menor es la tonalidad del Beethoven heroico y trágico. Los sforzandi se preparan con el peso del brazo, que se suelta enseguida: nunca empujes desde el hombro.",
                    "El contrapunto en Bach" to "Inversión, aumentación, stretto (entradas superpuestas)... Bach domina todos los recursos. La Fuga n.º 8 los reúne casi todos.",
                ), MIN,
                listOf(tec(31, 1, ESCALA, "Ebm", TMJ, 132.0, octaves = 4, value = 0.25), tec(31, 2, ARPEGIO, "Eb", TMJ, 120.0, octaves = 4, value = 0.5),
                    tec(31, 3, ESCALA_TERCERAS, "Cm", TMD, 84.0, octaves = 2)),
                rd("Ebm", listOf(MD, MI, ALTERNAS), Rh.PS4 + Rh.S4 + Rh.SINC4, 96.0),
                ear(31, "Melodías de doce notas", melody(k.scale("Eb", 4, 8), 12)),
                op102,
                listOf(ItemKind.CLASICA to b101i, ItemKind.CLASICA to b101iii, ItemKind.BARROCA to p8, ItemKind.BARROCA to f8),
                listOf(k116, imp899_1),
            )
            unidad(32, "Liszt y Albéniz",
                "El Sueño de amor, Triana de Iberia y un nocturno de Chopin.",
                L(listOf("Una melodía repartida entre los pulgares de las dos manos", "Cadencias brillantes de Liszt", "La escritura densa de Iberia con claridad rítmica"),
                    "En Triana, hay muchas notas: decide cuáles son esenciales (bajo, melodía, ritmo) y cuáles son color, y toca estas últimas mucho más suaves. El ritmo de pasodoble, firme siempre.",
                    "Toca solo la melodía del Sueño de amor y cántala: es una canción de Liszt sobre un poema de Freiligrath («Ama mientras puedas amar»).",
                    "Franz Liszt" to "(1811-1886). El primer gran virtuoso del piano y el inventor del recital. Sus Sueños de amor son transcripciones de sus propias canciones.",
                    "Iberia" to "Doce piezas en cuatro cuadernos (1905-1908), la obra maestra de Albéniz y del piano español. Messiaen las llamó «la maravilla del piano».",
                ), MIN,
                listOf(tec(32, 1, ESCALA, "A", TMJ, 138.0, octaves = 4, value = 0.25), tec(32, 2, ARPEGIO_7, "E", TMJ, 120.0, octaves = 4, value = 0.5),
                    tec(32, 3, ESCALA_OCTAVAS, "Ab", TMJ, 112.0, octaves = 2, value = 0.5)),
                rd("A", listOf(BLANCAS, QUINTAS, MELODIA_MI), Rh.P3 + Rh.S3, 96.0, beats = 3),
                ear(32, "Acordes de séptima", quality("7", "maj7", "m7", "dim7", rounds = 20, pass = 17)),
                op1010,
                listOf(ItemKind.ROMANTICA to liebestraum, ItemKind.ESPANOLA to triana, ItemKind.ROMANTICA to noct152),
                listOf(imp899_1, valseRom),
            )
            unidad(33, "Beethoven: «A Teresa»",
                "La Sonata Op. 78, un preludio de Chopin y el programa del curso.",
                L(listOf("Un sonido íntimo y lírico en Fa♯ mayor", "Un preludio improvisatorio con modulaciones lejanas", "El último preludio de Chopin como estudio de la izquierda", "Preparar el programa final de memoria"),
                    "Organiza las últimas semanas como un pianista profesional: cada día, un bloque de técnica, el programa entero a medio tempo de memoria, y trabajo lento de los pasajes que fallan.",
                    "Organiza un recital con el programa del curso: Bach, una sonata de Beethoven, un estudio de Chopin, una obra romántica y una moderna o española.",
                    "Teresa Brunsvik" to "Alumna y amiga de Beethoven. Durante años se pensó que podía ser la «amada inmortal» de su famosa carta.",
                    "El acceso al Superior" to "Las pruebas de acceso piden un programa de 30 a 40 minutos de obras de distintos estilos, de memoria. El 6.º curso se dedica a prepararlo.",
                ), MIN,
                listOf(tec(33, 1, ESCALA, "F#", TMJ, 138.0, octaves = 4, value = 0.25), tec(33, 2, ARPEGIO_DIS7, "F#m", TMJ, 120.0, octaves = 4, value = 0.5),
                    tec(33, 3, ESCALA_DECIMAS, "F#", TMJ, 112.0, octaves = 2, value = 0.5)),
                rd("F#", listOf(BLANCAS, BORDON, ALTERNAS), Rh.PS4 + Rh.S4 + Rh.SINC4, 96.0),
                ear(33, "Grados: todos", degrees("I", "ii", "iii", "IV", "V", "V7", "vi", "ii7", rounds = 20, pass = 17)),
                pre24,
                listOf(ItemKind.CLASICA to op78i, ItemKind.CLASICA to op78ii, ItemKind.ROMANTICA to pre45, ItemKind.ROMANTICA to imp935_4),
                listOf(valseRom, k116),
            )
            examen(39, "Examen final de 5.º de Enseñanzas Profesionales",
                "Técnica, un estudio, dos obras, primera vista y oído.",
                L(listOf("Demostrar lo trabajado en el curso"),
                    "El programa entero de memoria. La semana anterior, una pasada completa al día; el día antes, descanso.",
                    "Al aprobar, sigue con 6.º de Enseñanzas Profesionales.",
                    "Cómo es el examen" to "Escalas, arpegios, octavas, terceras y décimas, un estudio de Chopin, dos obras (en el examen real, cuatro de estilos distintos), primera vista y oído.",
                ), MIN,
                listOf(tec(39, 1, ESCALA, "F#", TMJ, 144.0, octaves = 4, value = 0.25), tec(39, 2, ESCALA_OCTAVAS, "C#m", TMJ, 116.0, octaves = 2, value = 0.5),
                    tec(39, 3, ESCALA_TERCERAS, "Eb", TMD, 88.0, octaves = 2)),
                listOf(op109, op102, op1010, op255),
                listOf(b101i, b101iii, p8, f8, liebestraum, triana, op78i, op78ii, pre45, noct152, b102i, fantImp, catedral),
                rd("F#", listOf(ALTERNAS), Rh.P4, 88.0),
                ear(39, "Oído: grados", degrees("I", "ii", "iii", "IV", "V", "V7", "vi", "ii7", rounds = 20, pass = 17)),
            )
        }
    }
}
