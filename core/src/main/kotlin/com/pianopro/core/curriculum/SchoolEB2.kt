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
import com.pianopro.core.technique.StudyMode
import com.pianopro.core.technique.TechniqueHands.MD as TMD
import com.pianopro.core.technique.TechniqueHands.MI as TMI
import com.pianopro.core.technique.TechniqueHands.MJ as TMJ
import com.pianopro.core.technique.TechniqueType.ACORDES
import com.pianopro.core.technique.TechniqueType.ARPEGIO
import com.pianopro.core.technique.TechniqueType.CROMATICA
import com.pianopro.core.technique.TechniqueType.ESCALA
import com.pianopro.core.technique.TechniqueType.ESCALA_CONTRARIA
import com.pianopro.core.technique.TechniqueType.ESTUDIO

/**
 * Escuela PianoPRO · 2.º de Enseñanzas Básicas.
 * Escalas con las dos manos hasta tres alteraciones, arpegios, la escala cromática, el pedal, el 6/8, la síncopa y las dos voces;
 * estudios de Duvernoy y Czerny; Bach y Händel, Clementi, Mozart y Beethoven, Burgmüller, Schumann, Tchaikovsky y Bartók.
 */
object SchoolEB2 {
    const val ID = "esc2"
    private val k = SchoolKit(ID, "2.º de Enseñanzas Básicas")
    private val cd = CurriculumData
    private const val MIN = 40

    val course: UnitCourse by lazy {
        val b = UnitBuilder(ID)
        b.build()
        UnitCourse(
            ID, "Escuela PianoPRO · 2.º de Enseñanzas Básicas",
            "Segundo curso: las dos manos juntas, el pedal y las primeras sonatinas",
            "El segundo curso de las Enseñanzas Básicas. Tres trimestres de cuatro unidades (unas dos semanas cada una, en sesiones de unos 40 minutos) " +
                "y un examen al final de cada trimestre. Las escalas pasan a tocarse con las dos manos y llegan hasta tres alteraciones (La mayor, Si♭ y Mi♭ mayor, " +
                "Si y Sol menor); aparecen los arpegios de dos octavas, la escala cromática, el pedal de resonancia, el compás de 6/8, la síncopa y la música a dos voces. " +
                "Repertorio de los programas de los conservatorios para 2.º: Czerny, el Cuaderno de Ana Magdalena Bach, la Sonatina Op. 36 n.º 1 de Clementi, los primeros minuetos de Mozart, " +
                "Burgmüller, Schumann, Tchaikovsky y Bartók. Los estudios de Duvernoy y las piezas de Händel y Gurlitt los ha elegido la app por su dificultad.",
            "Para quien ha terminado 1.º de Enseñanzas Básicas.",
            "Lecturas originales de PianoPRO; partituras de Mutopia (dominio público, con PDF) y transcripciones del conjunto PDMX (CC0 / dominio público).",
            dailyMinutes = MIN,
            levels = b.levels.toList(),
        )
    }

    private fun UnitBuilder.build() = with(k) {
        extrasRequired = 1
        val nordische = rep("gurlitt-nordische", "Sonidos nórdicos (Nordische Klänge)", "C. Gurlitt", "Gurlitt", 100.0)
        val impertinence = mut(154, "Impertinence, HWV 494", "G. F. Händel", 96.0, "G. F. Händel: una pieza a dos voces llena de humor. Cada voz, con su propia articulación.")
        val menuet161 = mut(161, "Minueto en Re mayor (Colección Aylesford)", "G. F. Händel", 84.0, "G. F. Händel: un minueto con la izquierda en corcheas. El primer tiempo, apoyado.")
        val beetSol = rep("beethoven-sonatina-sol", "Sonatina en Sol mayor, Anh. 5 n.º 1 (Moderato)", "L. van Beethoven (atrib.)", "Beethoven Sonatina G major Anh.5 No.1", 100.0,
            "Atribuida a Beethoven: el primer movimiento de una de las sonatinas más tocadas en los conservatorios.")
        val clementi = obra(cd.clementi36, 112.0, "M. Clementi, Sonatina Op. 36 n.º 1: el primer movimiento. Escalas y arpegios claros, bajo Alberti suave.")
        // ================================================================== PRIMER TRIMESTRE
        level(1, "Primer trimestre · Las dos manos juntas", "Escalas y arpegios con las dos manos, la síncopa y la primera sonatina de Clementi.", "Semanas 1-9") {
            unidad(11, "Escalas con las dos manos",
                "La coordinación de las dos manos en las escalas de dos octavas.",
                L(listOf("Tocar la escala de Sol mayor con las dos manos en dos octavas", "Mantener la igualdad cuando los pulgares no coinciden", "Leer en Sol mayor con semicorcheas"),
                    "Estudia la escala con las dos manos en cuatro fases: manos separadas, juntas solo la primera octava, juntas las dos octavas muy despacio y, al final, " +
                        "con el metrónomo subiendo de cuatro en cuatro. Escucha que las dos manos suenen exactamente a la vez.",
                    "Toca la escala de Sol mayor en terceras (la izquierda empieza en Sol y la derecha en Si): un ejercicio de coordinación muy bonito.",
                    "Coordinación" to "En la escala con las dos manos, los pasos del pulgar no coinciden: en Sol mayor, la derecha pasa después de Si y de Fa♯; la izquierda cruza después de Re y de Sol. " +
                        "Localiza esos puntos, porque ahí suele romperse la igualdad.",
                    "Las sextas" to "La 6.ª mayor tiene cuatro tonos y medio (Do-La) y la menor, cuatro (Mi-Do). La menor está solo un semitono por encima de la 5.ª justa y " +
                        "suena más oscura; la mayor, más abierta.",
                    "Sonido y velocidad" to "Una escala rápida que suena desigual no sirve. La velocidad llega sola cuando el movimiento es correcto y relajado; nunca al revés.",
                ), MIN,
                listOf(tec(11, 1, ESCALA, "G", TMJ, 66.0, octaves = 2), tec(11, 2, ARPEGIO, "G", TMD, 66.0, octaves = 2)),
                rd("G", listOf(MD, BLANCAS, ALTERNAS), Rh.P4 + Rh.S4, 72.0),
                ear(11, "Intervalos hasta la sexta", interval("2m", "2M", "3m", "3M", "4J", "5J", "6m", "6M")),
                obra(cd.duv9, 100.0, "J.-B. Duvernoy: un estudio de escalas en las dos manos."),
                listOf(ItemKind.ROMANTICA to obra(cd.progres, 100.0, "F. Burgmüller: Progrès. Escalas y arpegios repartidos entre las dos manos: que no se note el relevo."),
                    ItemKind.BARROCA to obra(cd.anh115, 100.0, "Cuaderno de Ana Magdalena Bach: minueto en Sol menor. Dos voces independientes.")),
                listOf(obra(cd.bfc1, 92.0, "B. Bartók, Para niños: la primera pieza. Las dos manos se mueven a la vez: que suenen exactamente juntas."), obra(cd.duv7, 100.0), nordische),
            )
            unidad(12, "El arpegio y la mano abierta",
                "Arpegios de dos octavas, el paso del pulgar en los saltos y los acordes disminuidos.",
                L(listOf("El arpegio de Re mayor en dos octavas", "Abrir la mano sin tensión", "Reconocer el acorde disminuido"),
                    "En el arpegio, el pulgar se prepara antes de tiempo: mientras tocan 2 y 3, el pulgar ya viaja por debajo. El codo dibuja un movimiento horizontal continuo, sin saltos.",
                    "Toca los arpegios de Do, Sol y Re mayor seguidos, sin parar entre ellos.",
                    "El arpegio de dos octavas" to "Digitación de la derecha en Do, Sol y Re mayor: 1-2-3-1-2-3-5 (el 5 solo arriba). La izquierda: 5-4-2-1-4-2-1 (en Re mayor, 5-3-2-1-3-2-1, por la tecla negra). " +
                        "La mano se abre en el intervalo de cuarta o quinta, nunca se estira hasta doler: si duele, la muñeca está baja o rígida.",
                    "El acorde disminuido" to "Dos terceras menores superpuestas (Si-Re-Fa): suena tenso e inestable. Es el acorde del séptimo grado en mayor y pide resolver en la tónica.",
                ), MIN,
                listOf(tec(12, 1, ESCALA, "D", TMJ, 66.0, octaves = 2), tec(12, 2, ARPEGIO, "D", TMD, 66.0, octaves = 2)),
                rd("D", listOf(MD, QUINTAS, MI), Rh.P4 + Rh.S4, 72.0),
                ear(12, "Acordes: mayor, menor o disminuido", quality("", "m", "dim")),
                obra(cd.cz599n63, 84.0, "C. Czerny, El primer maestro de piano Op. 599: escalas y arpegios en Re mayor. La mano se abre y se vuelve a cerrar, sin quedarse estirada."),
                listOf(ItemKind.ROMANTICA to obra(cd.innocence, 108.0, "F. Burgmüller: Innocence. Un vals delicado: la melodía, con adornos ligeros."),
                    ItemKind.BARROCA to menuet161),
                listOf(obra(cd.bfc22, 94.0), obra(cd.bfc17, 70.0), obra(cd.czerny821b[8], 84.0)),
            )
            unidad(13, "La síncopa y La mayor",
                "El acento desplazado y la tonalidad de tres sostenidos.",
                L(listOf("Contar y tocar síncopas sin adelantarse", "La escala de La mayor con las dos manos", "El staccato de una marcha"),
                    "Las síncopas se estudian contando las subdivisiones en voz alta («1 y 2 y»): la nota sincopada empieza en el «y» y se mantiene sobre el pulso siguiente. " +
                        "No la acortes ni la acentúes de más.",
                    "Da palmas a un ritmo con síncopas mientras marcas el pulso con el pie.",
                    "La síncopa" to "Una nota que empieza en una parte débil y se prolonga sobre la fuerte: el acento se desplaza. Es la base del ragtime, el jazz y de muchas danzas populares; " +
                        "Bartók la usa en sus danzas campesinas.",
                    "La mayor" to "Tres sostenidos: Fa♯, Do♯ y Sol♯. Digitación de la escala, como en Do. Relativo menor: Fa♯ menor.",
                    "La marcha" to "En la «Marcha militar» de Schumann todo es pulso: acordes cortos y secos en las dos manos, exactamente a la vez. El staccato sale de la muñeca, no del brazo.",
                ), MIN,
                listOf(tec(13, 1, ESCALA, "A", TMJ, 66.0, octaves = 2), tec(13, 2, ESTUDIO, "A", TMJ, 72.0, pattern = 4)),
                rd("A", listOf(MD, BLANCAS, ALTERNAS), Rh.P4 + Rh.SINC4, 72.0, focus = Rh.SINC4),
                ear(13, "Ritmos con puntillo y silencios", rhythm("q", "e", "q.", "rq", "h", bars = 2)),
                obra(cd.duv10, 88.0, "J.-B. Duvernoy: melodía en la derecha sobre un bajo quebrado en la izquierda."),
                listOf(ItemKind.ROMANTICA to obra(cd.sch2, 108.0, "R. Schumann: Marcha militar. Staccato enérgico y acordes en las dos manos."),
                    ItemKind.MODERNA to obra(cd.bartokEslovaca, 104.0, "B. Bartók, 10 piezas fáciles: Danza de los mozos eslovacos. Acentos y carácter rústico.")
                        .enLugarDeProtegidas("de las piezas Op. 39 n.º 13 y 17 a 20 de Kabalevski")),
                listOf(obra(cd.wolfMinueto, 100.0, "Atribuido a Leopold Mozart: un minueto del cuaderno que preparó para su hijo Wolfgang."), obra(cd.bfc15, 110.0), rep("beethoven-escocesa", "Escocesa en Sol mayor, WoO 23", "L. van Beethoven", "Beethoven Ecossaise WoO 23", 104.0, "L. van Beethoven: una danza viva en 2/4, con semicorcheas en la derecha y acordes en la izquierda. Sol mayor: ¡ojo al fa sostenido!")),
            )
            unidad(14, "La sonatina clásica",
                "El primer movimiento de sonatina: exposición, desarrollo y reexposición.",
                L(listOf("Entender la forma sonata en miniatura", "Escalas en movimiento contrario", "Reconocer el grado vi"),
                    "En la sonatina de Clementi, las escalas rápidas son la parte que más se nota: estúdialas aparte, como técnica, con la digitación escrita. " +
                        "El bajo Alberti, siempre por debajo de la melodía.",
                    "Escribe en un papel la forma de la sonatina: dónde empieza el segundo tema, dónde vuelve el primero.",
                    "La forma sonata" to "Exposición (un primer tema en la tonalidad principal y un segundo tema en la dominante), desarrollo (los temas se transforman y pasan por otras tonalidades) " +
                        "y reexposición (vuelven los dos temas, ya en la tonalidad principal). En una sonatina todo esto ocupa apenas una o dos páginas.",
                    "El grado vi" to "El acorde del sexto grado: en Do mayor, La-Do-Mi, un acorde menor. Comparte dos notas con el I y a veces ocupa su lugar: el oído espera " +
                        "el reposo y encuentra algo más triste.",
                    "Muzio Clementi" to "Pianista y compositor italiano afincado en Londres (1752-1832), llamado «el padre del piano». Sus seis sonatinas Op. 36 se estudian en todos los conservatorios del mundo.",
                ), MIN,
                listOf(tec(14, 1, ESCALA_CONTRARIA, "G", TMJ, 72.0, octaves = 2), tec(14, 2, ACORDES, "A", TMJ, 69.0, staccato = true)),
                rd("C", listOf(BLANCAS, QUINTAS, MELODIA_MI), Rh.P4 + Rh.S4, 72.0),
                ear(14, "Grados: I, IV, V o vi", degrees("I", "IV", "V", "vi")),
                obra(cd.duv11, 112.0, "J.-B. Duvernoy: estudio de acordes. Todas las notas a la vez y la mano suelta entre uno y otro."),
                listOf(ItemKind.CLASICA to clementi,
                    ItemKind.BARROCA to obra(cd.anh121, 100.0, "Cuaderno de Ana Magdalena Bach: minueto en Do menor.")),
                listOf(obra(cd.latourRondo, 80.0, "T. Latour: un rondó sencillo con bajo Alberti. Cuenta cuántas veces vuelve el estribillo."), rep("handel-gavota-sol", "Gavota en Sol mayor", "G. F. Händel", "Handel Gavotte G major HWV 491", 96.0), obra(cd.czerny821[0], 76.0)),
            )
            examen(19, "Examen del primer trimestre",
                "Escalas y arpegios, un estudio, dos obras, primera vista y oído.",
                L(listOf("Demostrar lo trabajado en el trimestre"),
                    "Las escalas del examen, a manos juntas y con igualdad. En las obras, piensa en el carácter antes de empezar: los primeros compases deciden la impresión.",
                    null,
                    "Cómo es el examen" to "Escala y arpegio, un estudio, dos obras de estilos distintos, una lectura a primera vista y una prueba de oído.",
                ), MIN,
                listOf(tec(19, 1, ESCALA, "D", TMJ, 72.0, octaves = 2), tec(19, 2, ARPEGIO, "G", TMD, 72.0, octaves = 2)),
                listOf(obra(cd.duv9, 100.0), obra(cd.cz599n63, 84.0), obra(cd.duv10, 88.0), obra(cd.duv11, 112.0)),
                listOf(obra(cd.progres, 100.0), obra(cd.anh115, 100.0), obra(cd.innocence, 108.0), menuet161, obra(cd.sch2, 108.0), clementi, obra(cd.anh121, 100.0)),
                rd("A", listOf(BLANCAS), Rh.P4, 66.0),
                ear(19, "Oído: acordes", quality("", "m", "dim")),
            )
        }
        // ================================================================== SEGUNDO TRIMESTRE
        level(2, "Segundo trimestre · Bemoles, 6/8 y dos voces", "Mi y Si menor, Si♭ mayor, el compás de 6/8 y la polifonía.", "Semanas 10-18") {
            unidad(21, "Mi menor y Si menor",
                "Las tonalidades menores con sostenidos y el carácter del estudio romántico.",
                L(listOf("Las escalas de Mi y Si menor armónicas", "Tocar semicorcheas ligeras en la derecha y acordes en la izquierda", "Reconocer la séptima menor"),
                    "En «L'arabesque», el problema es la ligereza: dedos cerca de las teclas, muñeca suelta y el peso justo. Estudia primero cada grupo de semicorcheas como un acorde.",
                    "Toca la escala de Si menor armónica y busca una melodía oriental con la segunda aumentada (Sol-La♯).",
                    "Si menor" to "Relativo de Re mayor: dos sostenidos. En la armónica aparece La♯. Entre el sexto y el séptimo grado (Sol-La♯) hay una segunda aumentada, el intervalo que da el color «oriental» a la escala armónica.",
                    "La séptima menor" to "Cinco tonos: de Sol a Fa. Es un tono más pequeña que la octava, y suena a tensión que quiere resolver: es la que hay en el acorde de séptima " +
                        "de dominante, que verás en 3.º.",
                    "El estudio de carácter" to "Burgmüller escribió estudios que son a la vez ejercicio técnico y pieza con título y carácter. Es el modelo de los estudios románticos para niños y jóvenes.",
                ), MIN,
                listOf(tec(21, 1, ESCALA, "Em", TMJ, 66.0, octaves = 2), tec(21, 2, ESCALA, "Bm", TMD, 63.0, octaves = 2)),
                rd("Bm", listOf(MD, BORDON, MI), Rh.P4 + Rh.S4, 69.0),
                ear(21, "Intervalos: añadimos la séptima menor", interval("2m", "2M", "3m", "3M", "4J", "5J", "6M", "7m", "8J")),
                obra(cd.czerny821b[6], 80.0, "C. Czerny: estudio de ocho compases en Sol mayor, la relativa de Mi menor."),
                listOf(ItemKind.ROMANTICA to obra(cd.arabesque, 112.0, "F. Burgmüller: L'arabesque. Semicorcheas ligeras y acordes cortos."),
                    ItemKind.BARROCA to obra(cd.pol119, 88.0, "Cuaderno de Ana Magdalena Bach: polonesa en Sol menor. El ritmo característico de la polonesa, con el segundo tiempo marcado.")),
                listOf(obra(cd.bfc4, 120.0), obra(cd.streabbog, 120.0, "L. Streabbog: un vals de salón. El bajo pesa en el primer tiempo y los acordes del segundo y el tercero son ligeros.")),
            )
            unidad(22, "Si♭ mayor",
                "La tonalidad de dos bemoles y su digitación.",
                L(listOf("La escala de Si♭ mayor con su digitación", "Tocar una sonatina barroca", "Reconocer acordes mayores, menores y disminuidos"),
                    "La digitación de Si♭ mayor se aprende de memoria antes de tocar deprisa: el 4 de la derecha siempre en Si♭ y el 3 en Mi♭. En la izquierda, el 4 en Mi♭ y el 3 en Si♭.",
                    "Toca la escala de Si♭ mayor diciendo en voz alta el dedo que cae en cada tecla negra.",
                    "Si♭ mayor" to "Dos bemoles: Si♭ y Mi♭ (los bemoles aparecen en el orden Si, Mi, La, Re, Sol, Do, Fa, el inverso de los sostenidos). " +
                        "Derecha: 2-1-2-3-1-2-3-4 (el 4 siempre en Si♭ y el 3 en Mi♭); izquierda: 3-2-1-4-3-2-1-3.",
                    "Händel" to "Georg Friedrich Händel (1685-1759), contemporáneo de Bach, escribió para el clave piezas cortas y brillantes. Su sonatina en Si♭ es una de las primeras obras «de verdad» del repertorio barroco.",
                ), MIN,
                listOf(tec(22, 1, ESCALA, "Bb", TMD, 63.0, octaves = 2, note = "Derecha: el 4 en Si♭ y el 3 en Mi♭."), tec(22, 2, ESCALA, "Bb", TMI, 63.0, octaves = 2)),
                rd("Bb", listOf(MD, BLANCAS, ALTERNAS), Rh.P4, 72.0),
                ear(22, "Acordes: mayor, menor o disminuido (2)", quality("", "m", "dim", rounds = 12, pass = 10)),
                obra(cd.duv13, 112.0, "J.-B. Duvernoy: corcheas en la izquierda y notas dobles en la derecha."),
                listOf(ItemKind.BARROCA to obra(cd.haendelSonatina, 104.0, "G. F. Händel: Sonatina en Si♭ mayor. Las corcheas, articuladas; las semicorcheas, iguales."),
                    ItemKind.ROMANTICA to obra(cd.gurlittSueno, 88.0, "C. Gurlitt: Ensueño. Melodía muy cantabile.")),
                listOf(obra(cd.anh118, 100.0), obra(cd.czerny821b[1], 80.0), obra(cd.czerny821b[2], 84.0)),
            )
            unidad(23, "El compás de 6/8",
                "Los compases compuestos: el pulso con puntillo.",
                L(listOf("Contar y sentir el 6/8 en dos pulsos", "La escala de Fa mayor con las dos manos", "Tocar una pastoral"),
                    "Cuenta el 6/8 primero en seis («1-2-3-4-5-6») despacio, y después en dos grandes pulsos. A tempo, el 6/8 se siente en dos, como un balanceo.",
                    "Improvisa una melodía en 6/8 sobre un bajo de Fa y Do («la-ra-ra la-ra-ra»), como una canción de cuna.",
                    "Compases compuestos" to "En el 6/8, el pulso es una negra con puntillo, dividida en tres corcheas. Hay dos pulsos por compás. " +
                        "Es el compás de las pastorales, las gigas, las barcarolas y las tarantelas.",
                    "La pastoral" to "Una pieza que evoca el campo y a los pastores: 6/8 tranquilo, bordones en el bajo (imitan la gaita) y melodías sencillas.",
                ), MIN,
                listOf(tec(23, 1, ESCALA, "F", TMJ, 60.0, octaves = 2), tec(23, 2, ARPEGIO, "F", TMD, 63.0, octaves = 2)),
                rd("F", listOf(MD, BORDON, MELODIA_MI), Rh.P3, 76.0, beats = 3),
                ear(23, "Ritmos con puntillo (2)", rhythm("q", "q.", "e", "h", "rq", bars = 2)),
                obra(cd.czerny821b[3], 84.0, "C. Czerny: estudio de ocho compases en 3/8, la mitad de un 6/8: un solo grupo de tres por compás."),
                listOf(ItemKind.ROMANTICA to obra(cd.pastorale, 90.0, "F. Burgmüller: La pastorale. Tranquila, con los adornos muy ligeros."),
                    ItemKind.CLASICA to obra(cd.mozartKV1, 104.0, "W. A. Mozart: el minueto que abre el catálogo de sus obras, escrito de niño. Tiene tresillos: tres notas por pulso, como en el 6/8, pero en 3/4.")),
                listOf(obra(cd.tch9, 110.0, "P. I. Tchaikovsky: La muñeca nueva. Todo el entusiasmo de estrenarla: frases cortas, ligeras y sin respirar."), obra(cd.mozartKV2, 100.0, "W. A. Mozart (a los seis años): Minueto KV 2."), obra(cd.mozartKV5, 92.0)),
            )
            unidad(24, "Las dos voces y Sol menor",
                "La música polifónica: dos melodías a la vez.",
                L(listOf("Tocar dos voces independientes, cada una con su articulación", "La escala de Sol menor", "Repetir melodías de seis notas"),
                    "Estudia cada voz por separado hasta poder cantarla. Después, toca una voz y canta la otra. Solo entonces, las dos juntas, escuchando la que en cada momento tiene el motivo.",
                    "Toca la primera lectura de la unidad con la derecha y canta encima una nota larga: ya son dos voces.",
                    "Polifonía" to "Varias voces independientes que suenan a la vez, cada una con su propio dibujo. En el Barroco es la forma normal de escribir: " +
                        "la izquierda no «acompaña», es otra voz tan importante como la derecha.",
                    "El motivo" to "Una pequeña idea musical (tres o cuatro notas) que pasa de una voz a otra. Reconocerlo en la partitura ayuda a darle relieve cada vez que aparece.",
                ), MIN,
                listOf(tec(24, 1, ESCALA, "Gm", TMD, 66.0, octaves = 2), tec(24, 2, ESTUDIO, "G", TMJ, 72.0, pattern = 0, mode = StudyMode.CONTRARIO)),
                rd("Gm", listOf(MD, MI, ALTERNAS), Rh.P3, 72.0, beats = 3),
                ear(24, "Repetir melodías de seis notas", melody(k.scale("C", 4, 8), 6)),
                obra(cd.duv15, 94.0, "J.-B. Duvernoy: melodía en la derecha y dos planos en la izquierda: bajo y acompañamiento."),
                listOf(ItemKind.BARROCA to impertinence,
                    ItemKind.ROMANTICA to obra(cd.sch4, 72.0, "R. Schumann: un coral. Aquí las voces son cuatro y se mueven juntas: que las notas suenen a la vez y la de arriba cante.")),
                listOf(obra(cd.anh120, 100.0), obra(cd.pol128, 92.0), obra(cd.bfc11, 66.0, "B. Bartók, Para niños: una canción lenta. Cada ligadura es un gesto.")),
            )
            examen(29, "Examen del segundo trimestre",
                "Escalas, un estudio, dos obras, primera vista y oído.",
                L(listOf("Demostrar lo trabajado en el trimestre"),
                    "Prepara una obra polifónica y una romántica: dos maneras muy distintas de tocar.",
                    null,
                    "Cómo es el examen" to "Dos escalas, un estudio, dos obras de estilos distintos, una lectura a primera vista y una prueba de oído.",
                ), MIN,
                listOf(tec(29, 1, ESCALA, "Bb", TMD, 69.0, octaves = 2), tec(29, 2, ESCALA, "Em", TMJ, 72.0, octaves = 2)),
                listOf(obra(cd.czerny821b[6], 80.0), obra(cd.duv13, 112.0), obra(cd.czerny821b[3], 84.0), obra(cd.duv15, 94.0)),
                listOf(obra(cd.arabesque, 112.0), obra(cd.pol119, 88.0), obra(cd.haendelSonatina, 104.0), obra(cd.gurlittSueno, 88.0), obra(cd.pastorale, 90.0),
                    obra(cd.mozartKV1, 104.0), impertinence, obra(cd.sch4, 72.0)),
                rd("Gm", listOf(BORDON), Rh.P4, 66.0),
                ear(29, "Oído: intervalos", interval("2m", "2M", "3m", "3M", "4J", "5J", "6M", "7m", "8J")),
            )
        }
        // ================================================================== TERCER TRIMESTRE
        level(3, "Tercer trimestre · El sonido romántico", "El pedal, la escala cromática, Mi♭ mayor y un programa variado.", "Semanas 19-28") {
            unidad(31, "El pedal de resonancia",
                "Cuándo y cómo pisar el pedal: el pedal sincopado.",
                L(listOf("Pisar el pedal después de tocar (pedal sincopado)", "Cambiar el pedal con cada armonía", "Reconocer el grado ii"),
                    "Ensaya el pedal fuera de la obra: toca un acorde, pisa el pedal justo después, suelta las manos; toca el siguiente acorde, levanta el pie a la vez que bajan los dedos " +
                        "y vuelve a pisar enseguida. Escucha que no quede ningún hueco ni ninguna mezcla.",
                    "Toca Do-Fa-Sol-Do en acordes de blancas con pedal sincopado, sin que se mezclen ni se corten.",
                    "El pedal derecho" to "Levanta todos los apagadores: las cuerdas siguen sonando y resuenan las demás. Se usa para unir lo que los dedos no pueden y para dar color. " +
                        "En la partitura: «Ped.» y un asterisco, o una línea con muescas.",
                    "El grado ii" to "El acorde del segundo grado: en Do mayor, Re-Fa-La, un acorde menor. Comparte dos notas con el IV (Fa-La-Do) y suele ir en su mismo sitio, " +
                        "justo antes del V.",
                    "Pedal sincopado" to "El pedal se cambia justo después de tocar el acorde nuevo: el pie sube cuando bajan los dedos y vuelve a bajar enseguida. Así el sonido nunca se corta y las armonías no se mezclan.",
                    "Bajo, acorde y melodía" to "En «La muñeca enferma» de Tchaikovsky cada compás tiene tres planos: el bajo, el acorde y una melodía hecha de notas sueltas. El pedal une lo que los dedos no pueden sostener: es la pieza ideal para escucharlo.",
                ), MIN,
                listOf(tec(31, 1, ACORDES, "F", TMJ, 66.0, note = "Con pedal sincopado: el pie sube cuando bajan los dedos."), tec(31, 2, ESCALA, "D", TMJ, 66.0, octaves = 2, value = 0.5)),
                rd("D", listOf(BLANCAS, BORDON, MD), Rh.P4, 72.0),
                ear(31, "Grados: I, ii, IV, V o vi", degrees("I", "ii", "IV", "V", "vi")),
                obra(cd.duv16, 108.0, "J.-B. Duvernoy: estudio de acordes quebrados."),
                listOf(ItemKind.ROMANTICA to obra(cd.tendre, 100.0, "F. Burgmüller: Tendre fleur. Fraseo delicado y pedal muy limpio."),
                    ItemKind.ROMANTICA to obra(cd.tch6, 50.0, "P. I. Tchaikovsky: La muñeca enferma. Lenta y triste: un pedal por armonía y la melodía por encima de todo.")),
                listOf(obra(cd.anh113, 100.0), obra(cd.bfc9, 84.0), obra(cd.czerny821[6], 76.0)),
            )
            unidad(32, "La escala cromática",
                "Todos los semitonos y su digitación.",
                L(listOf("La escala cromática de una octava con su digitación", "La escala de La mayor en corcheas", "Reconocer todos los intervalos hasta la octava", "Leer la corchea con puntillo y semicorchea"),
                    "La cromática se toca con el 3 en las teclas negras y el 1 en las blancas (con el 2 en Fa y en Do en la derecha). La mano se mantiene adelantada, cerca de las negras.",
                    "Toca la cromática desde cualquier tecla, subiendo y bajando, sin mirar.",
                    "La escala cromática" to "Doce semitonos seguidos. Digitación clásica de la derecha: 1 en las blancas, 3 en las negras, y 1-2 en Mi-Fa y Si-Do. " +
                        "La izquierda es simétrica. Sirve para los pasajes rápidos de Burgmüller, Chopin o Liszt.",
                    "Los doce intervalos" to "Contados en semitonos: 2.ª menor 1, 2.ª mayor 2, 3.ª menor 3, 3.ª mayor 4, 4.ª justa 5, tritono 6, 5.ª justa 7, 6.ª menor 8, 6.ª mayor 9, " +
                        "7.ª menor 10, 7.ª mayor 11 y octava 12. Los dos nuevos son el tritono (Fa-Si, tres tonos), inestable, ni cuarta ni quinta justa, y la 7.ª " +
                        "mayor (Do-Si), que se queda a un semitono de la octava y roza.",
                    "Corchea con puntillo y semicorchea" to "Las dos llenan un solo pulso: la corchea con puntillo dura tres cuartos y la semicorchea, el último cuarto. Cuenta «1-e-y-a»: la primera " +
                        "nota entra en el «1» y la segunda en la «a». El error habitual es alargar la corta hasta que suena a tresillo.",
                    "Escala de La mayor" to "Con las dos manos y en corcheas: ¡atención a los tres sostenidos!",
                ), MIN,
                listOf(tec(32, 1, CROMATICA, "C", TMD, 60.0, note = "El 3 en las negras, el 1 en las blancas, el 2 en Fa y en Do."), tec(32, 2, ESCALA, "A", TMJ, 63.0, octaves = 2, value = 0.5)),
                rd("A", listOf(MD, QUINTAS, ALTERNAS), Rh.P4 + Rh.S4 + Rh.PS4, 69.0, focus = Rh.PS4),
                ear(32, "Intervalos: todos hasta la octava", interval("2m", "2M", "3m", "3M", "4J", "4A", "5J", "6m", "6M", "7m", "7M", "8J", rounds = 14, pass = 10)),
                obra(cd.cz599n69, 76.0, "C. Czerny, El primer maestro de piano Op. 599: un estudio de velocidad en Re mayor."),
                listOf(ItemKind.ROMANTICA to obra(cd.reunion, 120.0, "F. Burgmüller: La petite réunion. Diálogo entre las manos, staccato y legato."),
                    ItemKind.CLASICA to beetSol),
                listOf(obra(cd.courant, 120.0), obra(cd.czerny821[9], 76.0)),
            )
            unidad(33, "Mi♭ mayor y el final de sonatina",
                "La tonalidad de tres bemoles y el último movimiento de la sonatina de Clementi.",
                L(listOf("La escala de Mi♭ mayor", "Tocar un movimiento rápido en 3/8, a un pulso por compás", "Ritmos con corchea con puntillo y semicorchea"),
                    "En el Vivace de Clementi, estudia primero las escalas de la derecha por grupos de tres corcheas, parando en la primera de cada compás. Cuando estén seguras, une compases de dos en dos: el pulso es uno por compás.",
                    "Toca la cadencia I-IV-V-I en Mi♭ mayor en compás de tres.",
                    "Mi♭ mayor" to "Tres bemoles: Si♭, Mi♭ y La♭. Derecha: 3-1-2-3-4-1-2-3; izquierda: 3-2-1-4-3-2-1-3. Una tonalidad cálida y muy pianística.",
                    "El final de una sonatina" to "Las sonatinas suelen tener tres movimientos: rápido, lento y rápido. El último es el más ligero y brillante. Con el Spiritoso del primer trimestre y este Vivace " +
                        "ya tocas los dos movimientos rápidos de la Sonatina Op. 36 n.º 1.",
                ), MIN,
                listOf(tec(33, 1, ESCALA, "Eb", TMD, 63.0, octaves = 2), tec(33, 2, ARPEGIO, "Eb", TMD, 60.0, octaves = 2)),
                rd("Eb", listOf(MD, BORDON, BLANCAS), Rh.P3 + Rh.S3, 72.0, beats = 3),
                ear(33, "Ritmos con semicorcheas y puntillo", rhythm("q", "e", "s", "e.", "h", bars = 2, tempo = 66.0)),
                obra(cd.duv18, 112.0, "J.-B. Duvernoy: corcheas continuas con saltos: la mano se adelanta al salto."),
                listOf(ItemKind.CLASICA to obra(cd.clementi36iii, 80.0, "M. Clementi, Sonatina Op. 36 n.º 1: el Vivace final. Un pulso por compás y las escalas, ligeras."),
                    ItemKind.BARROCA to obra(cd.march127, 92.0, "Cuaderno de Ana Magdalena Bach: marcha en Mi♭ mayor.")),
                listOf(rep("hummel-dialogo", "Diálogo juguetón", "J. N. Hummel", "Hummel", 100.0)),
            )
            unidad(34, "Un programa variado",
                "Preparar varias obras de estilos distintos y el acorde aumentado.",
                L(listOf("Tocar seguidas obras de estilos distintos", "La escala de Re menor con las dos manos y el arpegio de Do en dos octavas", "Reconocer el acorde aumentado"),
                    "Ensaya el paso de una obra a otra: termina una, respira, piensa el carácter de la siguiente y empieza. Es lo que harás en el examen y en cualquier audición.",
                    "Grábate tocando las dos obras de la unidad seguidas, como en un concierto.",
                    "Los estilos" to "Barroco (Bach, Händel): articulación clara, voces independientes, poco pedal. Clasicismo (Haydn, Mozart, Clementi): equilibrio, frases simétricas, bajo Alberti. " +
                        "Romanticismo (Schumann, Tchaikovsky, Burgmüller): cantabile, pedal y expresión.",
                    "El acorde aumentado" to "Dos terceras mayores superpuestas (Do-Mi-Sol♯): suena suspendido, como una pregunta.",
                ), MIN,
                listOf(tec(34, 1, ESCALA, "Dm", TMJ, 66.0, octaves = 2), tec(34, 2, ARPEGIO, "C", TMJ, 63.0, octaves = 2)),
                rd("Dm", listOf(MD, BLANCAS, MELODIA_MI), Rh.P4 + Rh.S4, 72.0),
                ear(34, "Acordes: mayor, menor, disminuido o aumentado", quality("", "m", "dim", "aug")),
                obra(cd.duv19, 94.0, "J.-B. Duvernoy: estudio de síntesis."),
                listOf(ItemKind.BARROCA to obra(cd.anh114, 112.0, "El minueto más famoso del Cuaderno de Ana Magdalena Bach (en realidad, de Christian Petzold). Las dos voces son igual de importantes."),
                    ItemKind.CLASICA to obra(cd.mozartKV3, 108.0, "W. A. Mozart: Allegro KV 3. Claridad y ligereza.")),
                listOf(obra(cd.pol117a, 92.0), obra(cd.anh116, 100.0), obra(cd.anh132, 100.0), obra(cd.bfc18, 80.0)),
            )
            examen(39, "Examen final de 2.º",
                "Escalas y arpegios, un estudio, dos obras, primera vista y oído: el nivel para pasar a 3.º.",
                L(listOf("Demostrar todo lo del curso"),
                    "Prepara un programa de examen: un estudio, una obra barroca y otra clásica o romántica. Cuida la puesta en escena: sentarte, respirar, empezar.",
                    "Al aprobar, sigue con 3.º de Enseñanzas Básicas.",
                    "Cómo es el examen" to "Escala, arpegio y cromática, un estudio, dos obras de estilos distintos, una lectura a primera vista y una prueba de oído.",
                ), MIN,
                listOf(tec(39, 1, ESCALA, "Eb", TMD, 69.0, octaves = 2), tec(39, 2, ARPEGIO, "D", TMD, 72.0, octaves = 2), tec(39, 3, CROMATICA, "C", TMD, 66.0)),
                listOf(obra(cd.duv16, 108.0), obra(cd.cz599n69, 76.0), obra(cd.duv18, 112.0), obra(cd.duv19, 94.0)),
                listOf(obra(cd.tendre, 100.0), obra(cd.tch6, 50.0), obra(cd.reunion, 120.0), beetSol, obra(cd.clementi36iii, 80.0), obra(cd.march127, 92.0), obra(cd.anh114, 112.0), obra(cd.mozartKV3, 108.0)),
                rd("Eb", listOf(BLANCAS), Rh.P4, 66.0),
                ear(39, "Oído: grados", degrees("I", "ii", "IV", "V", "vi")),
            )
        }
    }
}
