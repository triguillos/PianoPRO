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
 * Escuela PianoPRO · 4.º de Enseñanzas Profesionales.
 * Hora y media de estudio diario. Octavas rápidas, terceras en todas las tonalidades; estudios de Czerny (Op. 740 n.º 50), Chopin (Op. 25 n.º 3 y Nuevo estudio n.º 1) y Scriabin;
 * preludios y fugas de El clave bien temperado; la Sonata Op. 2 n.º 1 de Beethoven completa, el Claro de luna y Mozart;
 * Schubert, Chopin, Brahms, Grieg y Tchaikovsky; Asturias de Albéniz y Scarlatti; Debussy, Ravel y Scriabin.
 */
object SchoolEP4 {
    const val ID = "ep4"
    private val k = SchoolKit(ID, "4.º de Enseñanzas Profesionales")
    private const val MIN = 90
    private const val BACH = "J. S. Bach"
    private const val WTC = "El clave bien temperado I"
    private const val LVB = "L. van Beethoven"

    val course: UnitCourse by lazy {
        val b = UnitBuilder(ID)
        b.build()
        UnitCourse(
            ID, "Escuela PianoPRO · 4.º de Enseñanzas Profesionales",
            "Cuarto curso de grado medio: la primera sonata de Beethoven, los estudios de Chopin y Albéniz",
            "El cuarto curso de las Enseñanzas Profesionales, con hora y media de estudio al día. Tres trimestres de tres unidades " +
                "(unas tres semanas cada una) y un examen al final de cada trimestre. Técnica: escalas y arpegios en todas las tonalidades a 120, octavas rápidas, " +
                "terceras y décimas. Repertorio: el último estudio del Op. 740 de Czerny, estudios de Chopin (Op. 25 n.º 3 y Nuevo estudio n.º 1) y Scriabin (Op. 8 n.º 12); tres preludios y fugas de El clave bien temperado; " +
                "la Sonata Op. 2 n.º 1 de Beethoven completa, el Claro de luna y dos sonatas de Mozart; impromptus de Schubert, " +
                "una polonesa y un vals de Chopin, Brahms, Grieg y Tchaikovsky; Asturias de Albéniz y Scarlatti; Debussy, Ravel y Scriabin.",
            "Para quien ha superado 3.º de Enseñanzas Profesionales.",
            "Lecturas originales de PianoPRO; partituras de Mutopia (dominio público, con PDF) y transcripciones del conjunto PDMX (CC0 / dominio público).",
            dailyMinutes = MIN,
            levels = b.levels.toList(),
        )
    }

    private fun UnitBuilder.build() = with(k) {
        fun pd(file: String, title: String, composer: String, tempo: Double, note: String? = null) = rep(file, title, composer, "$composer $title", tempo, note)
        // Estudios
        val c50 = rep("czerny-740-50", "Estudio Op. 740 n.º 50", "C. Czerny (El arte de la agilidad, Op. 740)", "Czerny Op.740", 160.0,
            "C. Czerny: el último estudio del Op. 740, brillante, con escalas y arpegios por todo el teclado.")
        val nouvelle = mut(1895, "Nuevo estudio n.º 1 en Fa menor (Tres nuevos estudios)", "F. Chopin", 100.0,
            "F. Chopin: tres notas en la derecha contra cuatro en la izquierda, con una melodía melancólica. El primer estudio de Chopin que se aborda.")
        val pre3 = mut(2159, "Preludio Op. 28 n.º 3 en Sol mayor", "F. Chopin", 144.0,
            "F. Chopin: la izquierda corre en semicorcheas como un arroyo y la derecha canta tranquila. Se estudia como un estudio para la izquierda.")
        val op253 = pd("chopin-25-03", "Estudio Op. 25 n.º 3 en Fa mayor", "F. Chopin", 100.0,
            "F. Chopin: un estudio de articulación y de juego de muñeca: cada grupo de cuatro notas tiene su propio toque. Elegante y ligero.")
        val scriabin812 = pd("scriabin-8-12", "Estudio Op. 8 n.º 12 en Re♯ menor", "A. Scriabin", 107.0,
            "A. Scriabin: patético y apasionado, con saltos de la izquierda y octavas en la derecha. El estudio más famoso de Scriabin.")
        // Barroco
        val p5 = mut(1496, "$WTC: Preludio n.º 5 en Re mayor, BWV 850", BACH, 60.0,
            "J. S. Bach: semicorcheas brillantes en la derecha sobre un bajo en corcheas picadas, que termina con una cadencia libre.")
        val f5 = mut(2233, "$WTC: Fuga n.º 5 en Re mayor, BWV 850", BACH, 72.0, "J. S. Bach: una fuga a cuatro voces en estilo de obertura francesa, con ritmos con puntillo.")
        val p11 = mut(963, "$WTC: Preludio n.º 11 en Fa mayor, BWV 856", BACH, 104.0)
        val f11 = mut(964, "$WTC: Fuga n.º 11 en Fa mayor, BWV 856", BACH, 92.0)
        val p10 = mut(545, "$WTC: Preludio n.º 10 en Mi menor, BWV 855", BACH, 66.0,
            "J. S. Bach: una melodía ornamentada sobre un bajo continuo, que se convierte en un Presto de semicorcheas.")
        val f10 = mut(546, "$WTC: Fuga n.º 10 en Mi menor, BWV 855", BACH, 120.0, "J. S. Bach: la única fuga a dos voces del libro, rápida y con octavas paralelas.")
        val p15 = mut(604, "$WTC: Preludio n.º 15 en Sol mayor, BWV 860", BACH, 66.0)
        val p17 = mut(1045, "$WTC: Preludio n.º 17 en La♭ mayor, BWV 862", BACH, 108.0)
        // Clásico
        val b21i = mut(1211, "Sonata Op. 2 n.º 1 en Fa menor (I. Allegro)", LVB, 190.0,
            "L. van Beethoven: su primera sonata publicada. El tema, un arpegio ascendente (el «cohete de Mannheim») que termina en un giro brusco.")
        val b21ii = mut(2070, "Sonata Op. 2 n.º 1 (II. Adagio)", LVB, 46.0, "L. van Beethoven: un Adagio que viene de un cuarteto de juventud; ornamentos amplios y cantables.")
        val b21iii = mut(1276, "Sonata Op. 2 n.º 1 (III. Menuetto)", LVB, 168.0)
        val b21iv = mut(1277, "Sonata Op. 2 n.º 1 (IV. Prestissimo)", LVB, 180.0,
            "L. van Beethoven: tresillos en la izquierda y acordes violentos en la derecha. Resistencia y control.")
        val k570 = rep("mozart-sonata-k570-1", "Sonata en Si♭ mayor, KV 570 (I. Allegro)", "W. A. Mozart", "Mozart KV 570", 143.0,
            "W. A. Mozart: una de sus últimas sonatas. Escritura casi desnuda, a dos voces: cada nota está a la vista.")
        val tema331 = mut(614, "Sonata KV 331 en La mayor (I. Tema: Andante grazioso)", "W. A. Mozart", 56.0)
        val menuetto331 = mut(613, "Sonata KV 331 (II. Menuetto)", "W. A. Mozart", 134.0)
        val turca = mut(108, "Sonata KV 331 (III. Rondó alla turca)", "W. A. Mozart", 60.0)
        val luna1 = pd("beethoven-claro-luna-1", "Sonata Op. 27 n.º 2 «Claro de luna» (I. Adagio sostenuto)", LVB, 45.0,
            "L. van Beethoven: Beethoven pidió tocarlo «delicatissimamente y sin apagadores» (todo con pedal). Tresillos uniformes y una melodía lejana y triste.")
        val k309 = mut(1379, "Sonata en Do mayor, KV 309 (I. Allegro con spirito)", "W. A. Mozart", 146.0)
        // Romántico
        val imp899_2 = mut(1551, "Impromptu Op. 90 n.º 2 en Mi♭ mayor, D. 899", "F. Schubert", 160.0,
            "F. Schubert: tresillos rapidísimos de la derecha sobre una izquierda ligera, y una sección central furiosa en Si menor.")
        val brahms118 = mut(535, "Intermezzo del Op. 118", "J. Brahms", 80.0,
            "J. Brahms: la música íntima de su última época. Varias voces dentro de los acordes: escúchalas todas.")
        val consol1 = mut(1654, "Consolación n.º 1, S. 172", "F. Liszt", 60.0)
        val consol4 = mut(1650, "Consolación n.º 4, S. 172", "F. Liszt", 60.0)
        val imp899_3 = mut(1193, "Impromptu Op. 90 n.º 3 en Sol♭ mayor, D. 899", "F. Schubert", 120.0,
            "F. Schubert: una canción sin palabras sobre un acompañamiento continuo en la misma mano. La melodía, siempre por encima, y el bajo muy profundo.")
        val imp899_4 = mut(1552, "Impromptu Op. 90 n.º 4 en La♭ mayor, D. 899", "F. Schubert", 60.0,
            "F. Schubert: cascadas de arpegios en la derecha y una melodía en la mano izquierda (en el tenor). Un trío central apasionado en Do♯ menor.")
        val vals641 = mut(483, "Vals Op. 64 n.º 1 en Re♭ mayor («Vals del minuto»)", "F. Chopin", 280.0,
            "F. Chopin: el llamado «Vals del minuto» (en realidad, «pequeño»): un perrito que da vueltas persiguiéndose la cola. Ligereza total.")
        val polonesa = pd("chopin-polonesa-26-1", "Polonesa Op. 26 n.º 1 en Do♯ menor", "F. Chopin", 103.0,
            "F. Chopin: la polonesa es una danza noble y orgullosa en 3/4. Ritmo firme, acordes amplios y una sección central lírica.")
        val brahms1164 = pd("brahms-116-4", "Intermezzo Op. 116 n.º 4 en Mi mayor", "J. Brahms", 52.0,
            "J. Brahms: un intermezzo tardío, íntimo, con voces que se cruzan entre las manos. Un sonido muy cálido y legato.")
        val trolls = mut(2014, "Marcha de los trolls, Piezas líricas Op. 54 n.º 3", "E. Grieg", 120.0,
            "E. Grieg: los trolls de los cuentos noruegos marchan en la noche. Staccato preciso, contrastes extremos y un trío central dulce.")
        val diciembre = pd("tchaikovsky-diciembre", "Las estaciones: Diciembre (Navidad), Op. 37a n.º 12", "P. I. Tchaikovsky", 169.0)
        // Española y moderna
        val asturias = pd("albeniz-asturias", "Asturias (Leyenda), Suite española Op. 47 n.º 5", "I. Albéniz", 143.0,
            "I. Albéniz: aunque se llama Asturias, es música andaluza: imita la guitarra flamenca, con notas repetidas alternando entre las manos y una copla central.")
        val k532 = pd("scarlatti-k532", "Sonata en La menor, K. 532", "D. Scarlatti", 126.0)
        val k247 = pd("scarlatti-k247", "Sonata en Do♯ menor, K. 247", "D. Scarlatti", 45.0)
        val pavane = pd("ravel-pavane", "Pavana para una infanta difunta", "M. Ravel", 56.0,
            "M. Ravel: una danza lenta y noble de la corte española. Ravel pedía que no se tocara demasiado lenta ni sentimental.")
        val menuetHaydn = pd("ravel-menuet-haydn", "Minueto sobre el nombre de Haydn", "M. Ravel", 85.0)
        val passepied = pd("debussy-passepied", "Passepied (Suite bergamasque)", "C. Debussy", 183.0,
            "C. Debussy: una danza antigua, con la izquierda en staccato continuo y una melodía modal elegante.")
        val scriabin111 = mut(1779, "Preludio Op. 11 n.º 1 en Do mayor", "A. Scriabin", 140.0)
        val scriabin161 = mut(759, "Preludio Op. 16 n.º 1 en Si mayor", "A. Scriabin", 40.0)
        // ================================================================== PRIMER TRIMESTRE
        level(1, "Primer trimestre · Beethoven, Chopin y Albéniz", "La Sonata Op. 2 n.º 1, Brahms y Asturias.", "Semanas 1-12") {
            unidad(11, "La primera sonata de Beethoven",
                "La Sonata Op. 2 n.º 1 y el preludio y fuga en Re mayor.",
                L(listOf("Un primer movimiento de Beethoven con carácter dramático", "Una fuga a cuatro voces", "Un estudio brillante que recorre todo el teclado"),
                    "En una fuga a cuatro voces, decide qué mano toca cada nota antes de estudiar: escribe la digitación en la partitura y respétala siempre. Así la memoria será segura.",
                    "Toca el tema inicial de la sonata en Fa mayor y compara el carácter.",
                    "La obertura francesa" to "Un estilo de los tiempos de Luis XIV: majestuoso, con ritmos con puntillo muy marcados. Bach lo usa en la Fuga en Re mayor.",
                    "Beethoven joven" to "La Sonata Op. 2 n.º 1 (1795), dedicada a Haydn, ya tiene cuatro movimientos, como una sinfonía, y un dramatismo que no tenían las sonatas de su maestro.",
                ), MIN,
                listOf(tec(11, 1, ESCALA, "D", TMJ, 120.0, octaves = 4, value = 0.25), tec(11, 2, ARPEGIO, "Gb", TMJ, 104.0, octaves = 4, value = 0.5),
                    tec(11, 3, ESCALA_OCTAVAS, "D", TMJ, 92.0, octaves = 2, staccato = true)),
                rd("D", listOf(MD, QUINTAS, ALTERNAS), Rh.PS4 + Rh.S4 + Rh.SINC4, 92.0),
                ear(11, "Intervalos: todos (1)", interval("2m", "2M", "3m", "3M", "4J", "4A", "5J", "6m", "6M", "7m", "7M", "8J", rounds = 20, pass = 18)),
                c50,
                listOf(ItemKind.CLASICA to b21i, ItemKind.BARROCA to p5, ItemKind.BARROCA to f5),
                listOf(p15, menuetHaydn),
            )
            unidad(12, "Las voces de Brahms",
                "Un intermezzo tardío y el Adagio de Beethoven.",
                L(listOf("Oír varias voces dentro de los acordes", "Un Adagio clásico con un sonido cantabile", "Un estudio de articulación de Chopin"),
                    "En el Intermezzo, los acordes son varias voces que caminan juntas: la de arriba, un poco más presente. Estudia la voz superior sola, luego con el bajo, y añade al final las voces interiores.",
                    "Toca solo la voz superior del Intermezzo de Brahms, luego solo el bajo. Después, toca la obra intentando que se oigan las dos a la vez.",
                    "Johannes Brahms" to "(1833-1897). Sus piezas tardías (Op. 116 a 119) son como confesiones: Clara Schumann las llamó «perlas».",
                    "El Adagio clásico" to "En un Adagio, los adornos son parte de la melodía: cántalos despacio antes de tocarlos y encájalos en el pulso sin que se note el esfuerzo.",
                ), MIN,
                listOf(tec(12, 1, ESCALA, "Db", TMJ, 120.0, octaves = 4, value = 0.25), tec(12, 2, ARPEGIO_7, "Ab", TMJ, 104.0, octaves = 4, value = 0.5),
                    tec(12, 3, ESCALA_TERCERAS, "F", TMD, 72.0, octaves = 2)),
                rd("Db", listOf(BLANCAS, BORDON, MELODIA_MI), Rh.P4 + Rh.S4 + Rh.PS4, 88.0),
                ear(12, "Acordes: todos", quality("", "m", "7", "maj7", "m7", "dim", "dim7", "aug", rounds = 20, pass = 17)),
                op253,
                listOf(ItemKind.ROMANTICA to brahms118, ItemKind.CLASICA to b21ii, ItemKind.CLASICA to b21iii),
                listOf(diciembre, p17),
            )
            unidad(13, "Albéniz: Asturias",
                "La guitarra flamenca en el piano y un preludio y fuga en Fa mayor.",
                L(listOf("Tocar notas repetidas alternando las manos, rápidas y uniformes", "Una copla lenta y libre en octavas", "El primer estudio de Chopin: tres contra cuatro"),
                    "Las notas repetidas de Asturias se reparten entre las manos: estudia despacio, con el mismo sonido en las dos, y ve acelerando sin tensar. El pulgar de la derecha, siempre ligero.",
                    "Escucha Asturias en guitarra (Segovia la popularizó) y compara qué imita el piano.",
                    "La Suite española" to "Albéniz compuso sus piezas con títulos de regiones españolas; el editor añadió después otras, como Asturias, que en realidad es una evocación del flamenco andaluz.",
                    "Los Estudios de Chopin" to "Veinticuatro estudios (Op. 10 y 25) y tres nuevos. Cada uno trabaja un problema técnico, pero son obras de concierto. En el Nuevo estudio n.º 1 la derecha toca en tresillos de negra y la izquierda en corcheas: estudia cada mano sola hasta que vaya sin pensar, y júntalas en el primer pulso de cada grupo.",
                ), MIN,
                listOf(tec(13, 1, ESCALA, "Gm", TMJ, 120.0, octaves = 4, value = 0.25), tec(13, 2, ARPEGIO_DIS7, "Dm", TMJ, 100.0, octaves = 4, value = 0.5),
                    tec(13, 3, ESCALA_DECIMAS, "D", TMJ, 100.0, octaves = 2, value = 0.5)),
                rd("Gm", listOf(QUINTAS, MI, ALTERNAS), Rh.P3 + Rh.S3, 88.0, beats = 3),
                ear(13, "Ritmos con semicorcheas y puntillos", rhythm("e", "q", "s", "e.", "q.", "h", bars = 2, tempo = 88.0)),
                nouvelle,
                listOf(ItemKind.ESPANOLA to asturias, ItemKind.BARROCA to p11, ItemKind.BARROCA to f11),
                listOf(k247, scriabin161),
            )
            examen(19, "Examen del primer trimestre",
                "Técnica, un estudio, dos obras, primera vista y oído.",
                L(listOf("Demostrar lo trabajado en el trimestre"),
                    "Ensaya el programa en otro piano si puedes: en los exámenes nunca se toca en el piano de casa.",
                    null,
                    "Cómo es el examen" to "Escalas en semicorcheas, octavas, terceras y décimas, un estudio, dos obras (de memoria), primera vista y oído.",
                ), MIN,
                listOf(tec(19, 1, ESCALA, "Db", TMJ, 126.0, octaves = 4, value = 0.25), tec(19, 2, ESCALA_OCTAVAS, "D", TMJ, 100.0, octaves = 2, staccato = true)),
                listOf(c50, op253, nouvelle),
                listOf(b21i, p5, f5, brahms118, b21ii, b21iii, asturias, p11, f11),
                rd("Gm", listOf(BLANCAS), Rh.P4, 84.0),
                ear(19, "Oído: intervalos", interval("2m", "2M", "3m", "3M", "4J", "4A", "5J", "6m", "6M", "7m", "7M", "8J", rounds = 20, pass = 18)),
            )
        }
        // ================================================================== SEGUNDO TRIMESTRE
        level(2, "Segundo trimestre · Beethoven, Mozart, Schubert y la música francesa", "El final de la Op. 2 n.º 1, la KV 570, los Impromptus y Ravel.", "Semanas 13-24") {
            unidad(21, "El Prestissimo de Beethoven y Mozart",
                "El final de la Sonata Op. 2 n.º 1 y la transparencia de la KV 570.",
                L(listOf("Terminar la Sonata Op. 2 n.º 1 completa", "Un Allegro de Mozart transparente, casi a dos voces", "Semicorcheas continuas y ligeras en la izquierda"),
                    "En el Prestissimo, la resistencia se entrena: toca el movimiento entero lento, después por secciones a tempo con pausas, y solo al final de una vez. Si notas dolor, para.",
                    "Compara el Allegro de Mozart con el Prestissimo de Beethoven: ¿cuántas notas suenan a la vez en cada uno? ¿Cómo cambia eso tu toque?",
                    "La KV 570" to "Mozart la escribió en 1789. Parece sencilla porque tiene pocas notas, y por eso mismo es difícil: no hay dónde esconderse.",
                    "El arroyo de Chopin" to "En el Preludio Op. 28 n.º 3 la izquierda no para ni un compás. La mano avanza de lado con el brazo, sin estirarse, y las notas casi no pesan.",
                ), MIN,
                listOf(tec(21, 1, ESCALA, "Cm", TMJ, 120.0, octaves = 4, value = 0.25), tec(21, 2, ARPEGIO, "Cm", TMJ, 108.0, octaves = 4, value = 0.5),
                    tec(21, 3, ARPEGIO_DIS7, "Cm", TMJ, 104.0, octaves = 4, value = 0.5)),
                rd("Cm", listOf(BLANCAS, ALTERNAS, MD), Rh.PS4 + Rh.S4 + Rh.SINC4, 92.0),
                ear(21, "Melodías de doce notas en menor", melody(k.scale("Cm", 4, 8), 12)),
                pre3,
                listOf(ItemKind.CLASICA to b21iv, ItemKind.CLASICA to k570),
                listOf(p17, tema331, turca),
            )
            unidad(22, "Los Impromptus de Schubert",
                "La melodía dentro del acompañamiento.",
                L(listOf("Hacer cantar una melodía en la misma mano que su acompañamiento", "Una melodía en el tenor, con la izquierda", "Cascadas de arpegios ligeros", "Repasar el Op. 740 n.º 50 a tempo"),
                    "En el Impromptu en Sol♭, el quinto dedo de la derecha canta y los demás tocan el acompañamiento casi en silencio. Practica tocando solo la melodía con peso y el resto «en el aire», rozando las teclas.",
                    "Toca el Impromptu en Sol♭ como si fuera una canción: canta la melodía mientras tocas solo el bajo y el acompañamiento.",
                    "Schubert y la canción" to "Schubert compuso más de 600 Lieder. En sus obras para piano, la melodía es siempre una canción, y el acompañamiento, el piano del cantante.",
                    "Sol♭ mayor" to "Seis bemoles. El editor publicó el Impromptu en Sol mayor durante años porque le parecía demasiado difícil de leer.",
                ), MIN,
                listOf(tec(22, 1, ESCALA, "Gb", TMJ, 120.0, octaves = 4, value = 0.25), tec(22, 2, ARPEGIO, "Ab", TMJ, 108.0, octaves = 4, value = 0.5),
                    tec(22, 3, CROMATICA, "C", TMJ, 120.0, octaves = 4, value = 0.25)),
                rd("Ab", listOf(MELODIA_MI, BORDON, BLANCAS), Rh.P4 + Rh.S4 + Rh.PS4, 88.0),
                ear(22, "Grados con séptimas", degrees("I", "Imaj7", "ii7", "IV", "V7", "vi", "iii", rounds = 18, pass = 15)),
                c50,
                listOf(ItemKind.ROMANTICA to imp899_3, ItemKind.ROMANTICA to imp899_4),
                listOf(imp899_2, scriabin111),
            )
            unidad(23, "Ravel y Debussy",
                "La danza antigua en la música francesa.",
                L(listOf("Un sonido noble y contenido en una danza lenta", "Staccato ligero continuo en la izquierda", "Un estudio apasionado de Scriabin"),
                    "La Pavana de Ravel necesita un legato perfecto en los acordes: los dedos se sustituyen en la misma tecla para no depender del pedal. El pedal, corto y limpio.",
                    "Toca el Passepied con distintos pedales: sin pedal, con pedal corto en cada tiempo y con medio pedal. Elige el que deje oír mejor el staccato.",
                    "Maurice Ravel" to "(1875-1937). Hijo de madre vasca, nacido en Ciboure, junto a la frontera: España aparece en muchas de sus obras (la Pavana, la Alborada del gracioso, el Bolero).",
                    "La pavana" to "Una danza lenta y solemne de la corte del siglo XVI. Ravel no la escribió para ninguna infanta concreta: le gustaba cómo sonaban las palabras.",
                ), MIN,
                listOf(tec(23, 1, ESCALA, "G", TMJ, 126.0, octaves = 4, value = 0.25), tec(23, 2, ARPEGIO_7, "E", TMJ, 108.0, octaves = 4, value = 0.5),
                    tec(23, 3, ESCALA_OCTAVAS, "G", TMJ, 96.0, octaves = 2, value = 0.5)),
                rd("G", listOf(QUINTAS, ALTERNAS, MI), Rh.P4 + Rh.S4 + Rh.SINC4, 92.0),
                ear(23, "Intervalos: todos (2)", interval("2m", "2M", "3m", "3M", "4J", "4A", "5J", "6m", "6M", "7m", "7M", "8J", rounds = 20, pass = 18)),
                scriabin812,
                listOf(ItemKind.MODERNA to pavane, ItemKind.MODERNA to passepied),
                listOf(menuetHaydn, consol1),
            )
            examen(29, "Examen del segundo trimestre",
                "Técnica, un estudio, dos obras, primera vista y oído.",
                L(listOf("Demostrar lo trabajado en el trimestre"),
                    "Antes de cada pasada de examen, haz un calentamiento corto (cinco minutos de técnica) y luego toca sin parar.",
                    null,
                    "Cómo es el examen" to "Escalas, arpegios de séptima disminuida, cromática, un estudio, dos obras (de memoria), primera vista y oído.",
                ), MIN,
                listOf(tec(29, 1, ESCALA, "Gb", TMJ, 126.0, octaves = 4, value = 0.25), tec(29, 2, ARPEGIO_DIS7, "Cm", TMJ, 108.0, octaves = 4, value = 0.5)),
                listOf(pre3, scriabin812),
                listOf(b21iv, k570, imp899_3, imp899_4, pavane, passepied),
                rd("Ab", listOf(BORDON), Rh.P4, 84.0),
                ear(29, "Oído: acordes", quality("", "m", "7", "maj7", "m7", "dim", "dim7", "aug", rounds = 20, pass = 17)),
            )
        }
        // ================================================================== TERCER TRIMESTRE
        level(3, "Tercer trimestre · La danza polaca, los trolls y el Claro de luna", "Polonesa y vals de Chopin, Grieg, Brahms y Beethoven.", "Semanas 25-36") {
            unidad(31, "La polonesa y el vals",
                "Chopin en dos danzas y un preludio y fuga en Mi menor.",
                L(listOf("Tocar el ritmo de polonesa con orgullo y precisión", "Un vals rapidísimo y ligero", "Una fuga de Bach rápida a dos voces"),
                    "El ritmo de la polonesa (corchea, dos semicorcheas y cuatro corcheas) se marca con la izquierda, firme pero sin golpes. Los acordes amplios de la derecha, preparados antes de tocarlos.",
                    "Escucha una polonesa orquestal (la de Eugenio Oneguin de Tchaikovsky) y fíjate en el ritmo del acompañamiento.",
                    "La polonesa" to "La danza ceremonial de la nobleza polaca. Para Chopin, exiliado en París, fue un símbolo de Polonia y de su resistencia.",
                    "Una fuga a dos voces" to "La Fuga en Mi menor es la única del libro con solo dos voces. Es rápida y casi un movimiento perpetuo: estudia cada mano hasta que sea igual de clara que la otra.",
                ), MIN,
                listOf(tec(31, 1, ESCALA, "C#m", TMJ, 126.0, octaves = 4, value = 0.25), tec(31, 2, ARPEGIO, "C#m", TMJ, 108.0, octaves = 4, value = 0.5),
                    tec(31, 3, ESCALA_TERCERAS, "D", TMD, 76.0, octaves = 2)),
                rd("C#m", listOf(BORDON, BLANCAS, MD), Rh.P3 + Rh.S3, 92.0, beats = 3),
                ear(31, "Melodías de doce notas", melody(k.scale("E", 4, 8), 12)),
                op253,
                listOf(ItemKind.ROMANTICA to polonesa, ItemKind.ROMANTICA to vals641, ItemKind.BARROCA to p10, ItemKind.BARROCA to f10),
                listOf(p15, k247),
            )
            unidad(32, "Grieg y Brahms",
                "Los trolls noruegos y el último Brahms.",
                L(listOf("Staccato preciso y contrastes extremos de dinámica", "Voces que se cruzan entre las manos", "Repasar el Preludio Op. 28 n.º 3 a tempo"),
                    "Para un pianissimo seguro, los dedos tocan desde la superficie de la tecla con poco peso; para un fortissimo, el peso es del brazo y la espalda, nunca de la fuerza de los dedos.",
                    "Inventa una pequeña historia para la Marcha de los trolls y marca en la partitura dónde pasa cada cosa.",
                    "Los trolls" to "Criaturas del folclore escandinavo que viven en las montañas. Grieg los retrató también en «En la gruta del rey de la montaña» (Peer Gynt).",
                    "El Op. 116" to "Siete Fantasías (1892): caprichos e intermezzos. Brahms las escribió en Bad Ischl, en sus últimos veranos.",
                ), MIN,
                listOf(tec(32, 1, ESCALA, "Em", TMJ, 126.0, octaves = 4, value = 0.25), tec(32, 2, ARPEGIO_7, "B", TMJ, 112.0, octaves = 4, value = 0.5),
                    tec(32, 3, ESCALA_DECIMAS, "E", TMJ, 104.0, octaves = 2, value = 0.5)),
                rd("Em", listOf(MD, MELODIA_MI, ALTERNAS), Rh.PS4 + Rh.S4 + Rh.SINC4, 92.0),
                ear(32, "Acordes de séptima", quality("7", "maj7", "m7", "dim7", rounds = 18, pass = 16)),
                pre3,
                listOf(ItemKind.ROMANTICA to trolls, ItemKind.ROMANTICA to brahms1164),
                listOf(diciembre, consol4),
            )
            unidad(33, "Beethoven: el Claro de luna",
                "El Adagio sostenuto, Mozart y el programa del curso.",
                L(listOf("Tresillos uniformes y una melodía lejana sobre ellos", "Un Allegro clásico brillante", "Preparar el programa del examen final de memoria"),
                    "En el Claro de luna, los tresillos tienen que ser idénticos en sonido y tiempo durante seis minutos: es un ejercicio de control. La melodía, con el quinto dedo y el peso del brazo.",
                    "Organiza una audición con el programa del curso: un preludio y fuga, un movimiento de sonata, un estudio de Chopin y una obra romántica o moderna.",
                    "El Claro de luna" to "Beethoven la tituló «Sonata quasi una fantasia». El nombre «Claro de luna» lo puso el poeta Rellstab, que la comparó con la luna sobre el lago de Lucerna.",
                    "El examen de 4.º" to "Al final del 4.º curso se suele hacer un recital más largo. Toca tu programa entero, sin partituras y sin parar, como en un concierto.",
                ), MIN,
                listOf(tec(33, 1, ESCALA, "C#m", TMJ, 126.0, octaves = 4, value = 0.25), tec(33, 2, ARPEGIO_DIS7, "C#m", TMJ, 108.0, octaves = 4, value = 0.5),
                    tec(33, 3, ESCALA_OCTAVAS, "C", TMJ, 100.0, octaves = 2, value = 0.5)),
                rd("C#m", listOf(BLANCAS, QUINTAS, ALTERNAS), Rh.P3 + Rh.S3, 92.0, beats = 3),
                ear(33, "Grados: todos", degrees("I", "ii", "iii", "IV", "V", "V7", "vi", "ii7", rounds = 20, pass = 16)),
                nouvelle,
                listOf(ItemKind.CLASICA to luna1, ItemKind.CLASICA to k309, ItemKind.ESPANOLA to k532),
                listOf(menuetto331, scriabin161),
            )
            examen(39, "Examen final de 4.º de Enseñanzas Profesionales",
                "Técnica, un estudio, dos obras, primera vista y oído.",
                L(listOf("Demostrar lo trabajado en el curso"),
                    "El programa entero de memoria. La semana anterior, una pasada completa al día; el día antes, descanso.",
                    "Al aprobar, sigue con 5.º de Enseñanzas Profesionales.",
                    "Cómo es el examen" to "Escalas, octavas, terceras y décimas, un estudio, dos obras (en el examen real, cuatro de estilos distintos), primera vista y oído.",
                ), MIN,
                listOf(tec(39, 1, ESCALA, "Em", TMJ, 132.0, octaves = 4, value = 0.25), tec(39, 2, ESCALA_OCTAVAS, "C", TMJ, 108.0, octaves = 2, value = 0.5),
                    tec(39, 3, ESCALA_TERCERAS, "C", TMD, 80.0, octaves = 2)),
                listOf(c50, op253, nouvelle, scriabin812),
                listOf(polonesa, vals641, p10, f10, trolls, brahms1164, luna1, k309, k532, asturias, b21i, k570),
                rd("Em", listOf(ALTERNAS), Rh.P4, 84.0),
                ear(39, "Oído: grados", degrees("I", "ii", "iii", "IV", "V", "V7", "vi", "ii7", rounds = 20, pass = 16)),
            )
        }
    }
}
