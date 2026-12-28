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
import com.pianopro.core.technique.TechniqueType.ESCALA
import com.pianopro.core.technique.TechniqueType.ESCALA_CONTRARIA
import com.pianopro.core.technique.TechniqueType.ESTUDIO

/**
 * Escuela PianoPRO · 1.º de Enseñanzas Básicas.
 * Tres trimestres de cuatro unidades (unas dos semanas cada una) y un examen al final de cada trimestre.
 * Contenidos del curso: legato y staccato, fraseo y dinámicas, compases de 2/4, 3/4 y 4/4, corcheas, puntillo y primeras semicorcheas;
 * tonalidades de Do, Sol, Re y Fa mayor y La, Mi y Re menor; escalas de dos octavas con manos separadas y arpegios;
 * estudios de Duvernoy, Lemoine y Czerny; obras de Telemann, Händel, el Cuaderno de Ana Magdalena, Haydn, Mozart, Schumann, Gurlitt y Bartók, las que los conservatorios ponen en 1.º.
 */
object SchoolEB1 {
    const val ID = "esc1"
    private val k = SchoolKit(ID, "1.º de Enseñanzas Básicas")
    private val cd = CurriculumData
    private const val MIN = 30

    val course: UnitCourse by lazy {
        val b = UnitBuilder(ID)
        b.build()
        UnitCourse(
            ID, "Escuela PianoPRO · 1.º de Enseñanzas Básicas",
            "Primer curso de conservatorio: articulación, fraseo y las primeras tonalidades",
            "El primer curso de las Enseñanzas Básicas, para quien ha terminado la Iniciación. Tres trimestres de cuatro unidades " +
                "(unas dos semanas cada una, en sesiones de unos 30 minutos) y un examen al final de cada trimestre. " +
                "Cada unidad sigue el orden de una clase: el concepto, técnica (escalas, arpegios y estudios que pasan a tu rutina diaria), " +
                "tres lecturas, oído, un estudio y dos obras por escalones de tempo, y una prueba a primera vista. " +
                "Trabajarás el legato y el staccato, el fraseo y las dinámicas, los compases de 2/4, 3/4 y 4/4, el puntillo y las primeras semicorcheas, " +
                "y las tonalidades de Do, Sol, Re y Fa mayor y La, Mi y Re menor. El repertorio sigue los programas de los conservatorios para 1.º: estudios de Duvernoy, Lemoine y Czerny, " +
                "Telemann, Händel y el Cuaderno de Ana Magdalena Bach, Haydn y el primer Mozart, las piezas más sencillas del Álbum para la juventud de Schumann, Gurlitt y Bartók.",
            "Para quien ha terminado la Iniciación (o lee en las dos claves y toca con las dos manos en posiciones fijas).",
            "Lecturas originales de PianoPRO; partituras de Mutopia (dominio público, con PDF) y transcripciones del conjunto PDMX (CC0 / dominio público).",
            dailyMinutes = MIN,
            levels = b.levels.toList(),
        )
    }

    private fun UnitBuilder.build() = with(k) {
        val gavota = rep("telemann-gavota", "Gavota", "G. Ph. Telemann", "Telemann Gavotte", 100.0,
            "G. Ph. Telemann: una gavota, danza cortesana a dos tiempos. Empieza en la parte débil: el apoyo llega en el compás siguiente.")
        // ================================================================== PRIMER TRIMESTRE
        matices = 14
        level(1, "Primer trimestre · Articulación y fraseo", "Legato y staccato, el compás de 2/4, Sol mayor y Mi menor, las dinámicas.", "Semanas 1-9") {
            unidad(11, "Legato y staccato",
                "Las dos maneras básicas de unir o separar las notas, y la escala de dos octavas.",
                L(listOf("Tocar legato: cada nota se une a la siguiente sin huecos ni solapes", "Tocar staccato desde la muñeca, sin rigidez",
                    "La escala de Do en dos octavas con el paso del pulgar"),
                    "Empieza siempre por la técnica, despacio y escuchando. En las obras, marca con lápiz (o en tu cabeza) qué notas van ligadas y cuáles picadas " +
                        "antes de tocar: la articulación es parte del texto, igual que las notas. Trabaja cada obra al 60 % hasta que salga sin errores; solo entonces sube.",
                    "Toca la misma lectura dos veces: primero todo legato y después todo staccato. ¿Cómo cambia el carácter?",
                    "Legato" to "Ligado: la tecla que sueltas sube exactamente cuando baja la siguiente, como si el peso del brazo pasara de un dedo a otro. " +
                        "En la partitura lo indica la ligadura de expresión, la curva que abarca varias notas distintas (no confundir con la ligadura de prolongación, que une dos notas iguales).",
                    "El nombre completo de los intervalos" to "En los ejercicios de oído, cada intervalo lleva un apellido, porque una misma distancia puede ser algo más grande o más pequeña. La 2.ª " +
                        "mayor es un tono (Do-Re); la 3.ª mayor, dos tonos (Do-Mi); la 5.ª justa, tres tonos y medio (Do-Sol); y la octava, seis tonos: la misma " +
                        "nota, más aguda (de Do a Do).",
                    "Staccato" to "Picado: un punto encima o debajo de la nota. La nota dura aproximadamente la mitad de su valor; el resto es silencio. " +
                        "Se toca con un pequeño impulso de la muñeca o del antebrazo, soltando enseguida: no es un golpe, es un rebote.",
                    "La escala de dos octavas" to "Para pasar de una octava a la siguiente sin cortar el legato, el pulgar pasa por debajo de la mano (en la derecha al subir, después del 3 y del 4) " +
                        "y la mano cruza por encima del pulgar al bajar. La digitación de Do mayor es 1-2-3-1-2-3-4-1… El codo acompaña el movimiento lateral: la mano nunca se retuerce.",
                ), MIN,
                listOf(tec(11, 1, ESCALA, "C", TMD, 66.0, octaves = 2, note = "Dos octavas. El pulgar pasa por debajo sin que el codo se levante ni la mano se tuerza."),
                    tec(11, 2, ESTUDIO, "C", TMJ, 72.0, pattern = 1, staccato = true, note = "Notas repetidas en staccato: rebote suave desde la muñeca.")),
                rd("C", listOf(MD, BLANCAS, MI), Rh.C4, 72.0),
                ear(11, "Intervalos: 2.ª, 3.ª, 5.ª y octava", interval("2M", "3M", "5J", "8J"),
                    "Suenan dos notas, primero seguidas y luego juntas. Cántalas: la segunda es la nota de al lado, la quinta es el principio de «Estrellita», la octava, la misma nota más aguda."),
                obra(cd.duv1, 92.0, "J.-B. Duvernoy, Estudios elementales Op. 176: igualdad de los cinco dedos."),
                listOf(ItemKind.ROMANTICA to obra(cd.sch1, 92.0, "R. Schumann: la primera pieza del Álbum para la juventud. Melodía legato y acompañamiento más suave."),
                    ItemKind.BARROCA to obra(cd.lmMinueto, 84.0, "L. Mozart: un minueto en Fa mayor, del cuaderno con el que enseñó a sus hijos. Las corcheas, ligadas; las negras, un poco separadas.")),
                listOf(obra(cd.czerny821[0], 76.0), obra(cd.duv3, 88.0)),
            )
            unidad(12, "El compás de 2/4 y los acentos",
                "Compás binario, acento de la parte fuerte y las danzas a dos tiempos.",
                L(listOf("Contar y sentir el 2/4", "Acentuar la parte fuerte sin golpear", "Tocar corcheas iguales con las dos manos"),
                    "Cuenta «1 y 2 y» en voz alta. En la gavota de Telemann, el carácter sale del contraste entre notas sueltas y ligadas: exagéralo al principio.",
                    "Inventa una marcha de ocho compases en 2/4 en posición de Do: la izquierda toca Do-Sol en negras y la derecha improvisa.",
                    "Compases binarios" to "El 2/4 tiene dos pulsos de negra: fuerte-débil. Es el compás de las marchas, las polcas y muchas danzas. " +
                        "Una corchea dura medio pulso: dos corcheas llenan un pulso (se cuentan «1 y»).",
                    "El acento" to "La parte fuerte del compás pesa un poco más, de forma natural, por el peso del brazo; el signo > pide un acento expresamente. " +
                        "Acentuar no es golpear: es dejar caer algo más de peso y soltar.",
                    "La escocesa y la danza alemana" to "Danzas rápidas en 2/4 y 3/4 del siglo XVIII que Haydn, Mozart y Beethoven escribieron para el piano. " +
                        "Son cortas, con dos partes que se repiten (forma binaria: A A B B).",
                    "El 2/2" to "También es binario, pero el pulso es de blanca: dos blancas por compás. Se escribe 2/2 o con una C atravesada por una raya (¢, «compás partido»). " +
                        "Se lee igual que el 4/4, pero se siente a dos: por eso suena más ligero.",
                ), MIN,
                listOf(tec(12, 1, ACORDES, "C", TMJ, 66.0, note = "Los acordes, con el peso del brazo y las tres notas a la vez."),
                    tec(12, 2, ESTUDIO, "C", TMD, 80.0, pattern = 6)),
                rd("C", listOf(MD, QUINTAS, ALTERNAS), Rh.P2, 76.0, beats = 2),
                ear(12, "Ritmos en 2/4 y 4/4 con corcheas", rhythm("q", "e", "h", "q.", bars = 2), "Dos compases de ritmo: escucha la entrada y repítelo."),
                obra(cd.lem1, 108.0, "H. Lemoine, Estudios infantiles Op. 37: corcheas regulares en la derecha."),
                listOf(ItemKind.BARROCA to gavota,
                    ItemKind.CLASICA to obra(cd.gurlittSonatina, 100.0, "C. Gurlitt: la pequeña sonatina que conociste en Iniciación, ahora en su octava original y a tempo: corcheas iguales y acento en la parte fuerte.")),
                listOf(obra(cd.czerny821[9], 76.0), obra(cd.bfc8, 104.0)),
            )
            unidad(13, "Sol mayor",
                "La primera tonalidad con alteración: la armadura y la escala de Sol mayor.",
                L(listOf("Leer y tocar con la armadura de un sostenido", "La escala de Sol mayor en dos octavas", "El arpegio de Sol mayor", "Contar tresillos"),
                    "Antes de cada lectura, di en voz alta la armadura («un sostenido: Fa sostenido») y busca los fa en la partitura. " +
                        "En el arpegio, la mano se abre sin estirarse: el pulgar pasa ligero y el codo guía.",
                    "Toca una canción que conozcas en Do mayor empezando en Sol: tendrás que usar el fa sostenido para que suene bien.",
                    "La armadura" to "Las alteraciones escritas al principio de cada pentagrama valen para toda la pieza y en todas las octavas. " +
                        "Sol mayor tiene un sostenido, Fa♯: es la sensible, el séptimo grado de la escala, que «tira» hacia la tónica, Sol, la nota que da nombre a la tonalidad.",
                    "La escala de Sol mayor" to "Sol-La-Si-Do-Re-Mi-Fa♯-Sol: los mismos tonos y semitonos que la de Do (T-T-S-T-T-T-S). " +
                        "Digitación igual que en Do en la derecha (1-2-3-1-2-3-4-1); en la izquierda 5-4-3-2-1-3-2-1.",
                    "El tresillo" to "Tres notas iguales en el tiempo de dos. Tres corcheas con un 3 encima ocupan un solo pulso, no uno y medio: dilo «tre-si-llo», una sílaba " +
                        "por nota, sin mover el pulso. Lo encontrarás en el minueto de Mozart: antes de tocarlo, da palmas alternando dos corcheas y un tresillo.",
                    "El arpegio" to "Las notas del acorde tocadas una tras otra: Sol-Si-Re-Sol. Digitación 1-2-3-1-2-3-5 en la derecha. " +
                        "Es la base de muchos acompañamientos.",
                ), MIN,
                listOf(tec(13, 1, ESCALA, "G", TMD, 66.0, octaves = 2), tec(13, 2, ARPEGIO, "G", TMD, 60.0, octaves = 2)),
                rd("G", listOf(MD, BLANCAS, MELODIA_MI), Rh.P4, 72.0),
                ear(13, "Repetir melodías en Sol mayor", melody(k.scale("G", 4, 6), 5), "Cinco notas, empezando en Sol: cántalas por dentro antes de tocarlas."),
                obra(cd.czerny821b[6], 80.0, "C. Czerny: estudio de ocho compases en Sol mayor."),
                listOf(ItemKind.CLASICA to obra(cd.mozartKV1, 104.0, "W. A. Mozart: el minueto que abre el catálogo de sus obras, escrito de niño. Dos voces en Sol mayor, igual de importantes."),
                    ItemKind.ROMANTICA to obra(cd.cz139n1, 100.0, "C. Czerny, Estudios progresivos Op. 139: la primera pieza. La melodía de la derecha canta sobre las negras de la izquierda, que van más suaves.")),
                listOf(obra(cd.lmBurlesca, 92.0), obra(cd.diabLandler, 112.0)),
            )
            unidad(14, "Las dinámicas y Mi menor",
                "Piano, forte, crescendo y diminuendo; el relativo menor de Sol.",
                L(listOf("Tocar con tres niveles de sonido: piano, mezzoforte y forte", "Hacer un crescendo y un diminuendo graduales", "La escala de Mi menor armónica"),
                    "Las dinámicas se estudian desde el primer día, no se añaden al final. Toca cada frase de las obras primero piano y luego forte, para notar cuánto peso necesitas.",
                    "Toca la primera lectura de la unidad con un crescendo hasta la mitad y un diminuendo hasta el final.",
                    "Las dinámicas" to "p (piano, suave), mp (mezzopiano), mf (mezzoforte), f (forte, fuerte). El crescendo (<) y el diminuendo (>) son cambios graduales. " +
                        "El volumen depende de la velocidad con la que baja la tecla, no de la fuerza: más peso y más rapidez, más sonido.",
                    "Tercera mayor, tercera menor y cuarta" to "La 3.ª mayor tiene dos tonos (Do-Mi) y la menor, uno y medio (La-Do): es la que hace que un acorde sea mayor o menor. La 4.ª justa tiene " +
                        "dos tonos y medio (Do-Fa). Tócalas seguidas y luego juntas antes de hacer el ejercicio de oído.",
                    "La frase" to "La música se organiza en frases, como el lenguaje: suelen durar cuatro compases y terminan con una cadencia, como una coma o un punto. " +
                        "Una frase crece hacia su punto culminante y se relaja al final; respirar entre frases es tan importante como tocar las notas.",
                    "Mi menor" to "El relativo menor de Sol mayor: misma armadura (Fa♯). En la escala armónica se sube el séptimo grado: Re♯.",
                ), MIN,
                listOf(tec(14, 1, ESCALA, "Em", TMD, 63.0, octaves = 2), tec(14, 2, ESTUDIO, "G", TMJ, 66.0, pattern = 3)),
                rd("Em", listOf(MD, BORDON, ALTERNAS), Rh.P3, 72.0, beats = 3),
                ear(14, "Intervalos: 2.ª, 3.ª mayor y menor, 4.ª, 5.ª y octava", interval("2M", "3m", "3M", "4J", "5J", "8J"),
                    "La tercera menor es más oscura que la mayor; la cuarta suena «abierta», como el principio de muchos himnos."),
                obra(cd.duv2, 100.0, "J.-B. Duvernoy: un estudio de igualdad y de matices."),
                listOf(ItemKind.ROMANTICA to obra(cd.sch3, 88.0, "R. Schumann: Canción tarareada. Una melodía legato que pasa de una mano a otra."),
                    ItemKind.MODERNA to obra(cd.bfc9, 84.0, "B. Bartók, Para niños: canción popular húngara. Cuida las dinámicas que pide Bartók.")),
                listOf(obra(cd.bfc1, 92.0)),
            )
            examen(19, "Examen del primer trimestre",
                "Escala, un estudio, dos obras, primera vista y oído.",
                L(listOf("Demostrar lo trabajado en el trimestre"),
                    "Prepara las obras como para una audición: de principio a fin sin parar, con las dinámicas y la articulación. Si algo falla, sigue: en un examen no se vuelve atrás.",
                    null,
                    "Cómo es el examen" to "Como en un conservatorio: una escala, un estudio, dos obras de estilos distintos, una lectura a primera vista y una prueba de oído.",
                ), MIN,
                listOf(tec(19, 1, ESCALA, "G", TMD, 72.0, octaves = 2)),
                listOf(obra(cd.duv1, 92.0), obra(cd.lem1, 108.0), obra(cd.czerny821b[6], 80.0), obra(cd.duv2, 100.0)),
                listOf(obra(cd.sch1, 92.0), gavota, obra(cd.mozartKV1, 104.0), obra(cd.cz139n1, 100.0), obra(cd.sch3, 88.0),
                    obra(cd.lmMinueto, 84.0)),
                rd("G", listOf(BLANCAS), Rh.P4, 66.0),
                ear(19, "Oído: intervalos", interval("2M", "3m", "3M", "4J", "5J", "8J"), "Doce preguntas; hay que acertar nueve."),
            )
        }
        // ================================================================== SEGUNDO TRIMESTRE
        level(2, "Segundo trimestre · Nuevas tonalidades", "Fa mayor, La menor y Re mayor; la anacrusa y el vals.", "Semanas 10-18") {
            unidad(21, "Fa mayor y el si bemol",
                "La primera tonalidad con bemol y su digitación especial.",
                L(listOf("Leer con la armadura de un bemol", "La escala de Fa mayor con su digitación", "Mantener el pulso en una pieza a dos voces"),
                    "La escala de Fa es la primera con una digitación distinta en la derecha: apréndela muy despacio, diciendo los números de dedo en voz alta, " +
                        "y no la aceleres hasta que el 4 caiga siempre en el Si♭ sin pensarlo.",
                    "Busca de oído la canción «Cumpleaños feliz» empezando en Do con la derecha: verás que necesitas el si bemol.",
                    "Fa mayor" to "Un bemol en la armadura, Si♭. Escala: Fa-Sol-La-Si♭-Do-Re-Mi-Fa.",
                    "La digitación" to "Derecha: 1-2-3-4-1-2-3-4 (el 4 en el Si♭, y el pulgar en Do). Izquierda: 5-4-3-2-1-3-2-1 como en Do. " +
                        "La regla general: el pulgar nunca toca una tecla negra en las escalas.",
                    "El minueto" to "Danza cortesana en 3/4, elegante y moderada, con el primer tiempo apoyado. Casi todos tienen dos partes que se repiten. " +
                        "Bach, Mozart y Haydn escribieron decenas: es la puerta de entrada al repertorio clásico.",
                    "El 6/8" to "La «Canción del mar» está en 6/8: seis corcheas por compás, que se sienten en dos grupos de tres (UN-dos-tres, CUA-cinco-seis), como un balanceo. " +
                        "Cuenta seis al estudiarla y solo dos cuando ya fluya. El 3/8 es la mitad: un solo grupo de tres. Volverás al 6/8 en 2.º.",
                ), MIN,
                listOf(tec(21, 1, ESCALA, "F", TMD, 63.0, octaves = 2, note = "El 4 en el Si♭: 1-2-3-4-1-2-3-4."), tec(21, 2, ESCALA, "F", TMI, 63.0, octaves = 2)),
                rd("F", listOf(MD, BLANCAS, MI), Rh.P4, 72.0),
                ear(21, "Ritmos con corcheas y silencios", rhythm("q", "e", "rq", "h", bars = 2), "Dos compases con silencios de negra: en ellos no se toca, pero se sigue contando."),
                obra(cd.czerny821[6], 76.0, "C. Czerny: estudio de ocho compases en Fa mayor."),
                listOf(ItemKind.BARROCA to obra(cd.air131, 80.0, "Cuaderno de Ana Magdalena Bach: una pequeña aria en Fa mayor. Las dos manos dialogan."),
                    ItemKind.ROMANTICA to rep("gurlitt-lied-meer", "Canción del mar (Lied vom Meer)", "C. Gurlitt", "Gurlitt", 92.0,
                        "C. Gurlitt: una melodía amplia sobre un acompañamiento ondulante.")),
                listOf(obra(cd.lmMinueto, 100.0), obra(cd.sinPedal(cd.bfc26), 75.0)),
            )
            unidad(22, "La menor: el carácter",
                "El modo menor como expresión; la escala de La menor con las dos manos.",
                L(listOf("Tocar la escala de La menor armónica con las dos manos", "El arpegio de La menor", "Transmitir un carácter triste o melancólico"),
                    "En las obras de esta unidad el sonido es más importante que la velocidad: busca un piano lleno, que no se rompa, y deja que las frases respiren.",
                    "Toca la misma frase en La mayor y en La menor (cambiando solo el Do por Do♯) y escucha la diferencia de carácter.",
                    "Menor natural, armónica y melódica" to "La menor natural es la de las teclas blancas desde La. La armónica sube el séptimo grado (Sol♯), y la melódica sube el sexto y el séptimo al subir " +
                        "(Fa♯, Sol♯) y los devuelve al bajar. En el conservatorio se estudia sobre todo la armónica.",
                    "Escala con las dos manos" to "Con las dos manos juntas, los pulgares solo coinciden en la tónica (La en La menor, Do en Do mayor); " +
                        "donde sí coinciden siempre es en el dedo 3: en Do y en Fa en La menor, en Mi y en La en Do mayor. Usa esas notas como puntos de apoyo. Empieza muy despacio: la coordinación se construye.",
                    "El carácter" to "Las indicaciones como «Andante», «Dolce» o «Lamentoso» dicen cómo debe sonar la obra. Leerlas forma parte de la lectura.",
                ), MIN,
                listOf(tec(22, 1, ESCALA, "Am", TMJ, 60.0, octaves = 2), tec(22, 2, ARPEGIO, "Am", TMD, 60.0, octaves = 2)),
                rd("Am", listOf(MD, BORDON, MELODIA_MI), Rh.P2, 72.0, beats = 2),
                ear(22, "¿Mayor o menor?", quality("", "m", rounds = 12, pass = 10), "Doce acordes; hay que acertar diez."),
                obra(cd.duv6, 88.0, "J.-B. Duvernoy: un estudio legato en el que la mano pasa por varias posiciones."),
                listOf(ItemKind.CLASICA to obra(cd.wolfMinueto, 100.0, "Atribuido a Leopold Mozart: un minueto del cuaderno que preparó para su hijo. En Do mayor, la relativa de La menor: compara cómo suenan."),
                    ItemKind.MODERNA to obra(cd.sinPedal(cd.bfc2), 74.0, "B. Bartók, Para niños: una canción infantil húngara con final en La. Sonido lleno y sin prisa.")
                        .enLugarDeProtegidas("de las piezas Op. 39 n.º 1 a 9 de Kabalevski")),
                listOf(obra(cd.bfc17, 70.0)),
            )
            unidad(23, "Re mayor: dos sostenidos",
                "La armadura de dos sostenidos y las danzas barrocas en Re.",
                L(listOf("Leer con dos sostenidos", "La escala de Re mayor en dos octavas", "Tocar una musette con el bajo pedal"),
                    "En Re mayor, en la derecha, el 3 cae en Fa♯ y el 4 en Do♯: la mano se adelanta un poco hacia las teclas negras. Deja que lo haga, sin forzar la muñeca.",
                    "Improvisa sobre un bajo de Re y La (quinta) en la izquierda, como una gaita: es la idea de la musette.",
                    "Re mayor" to "Dos sostenidos: Fa♯ y Do♯ (los sostenidos de la armadura siempre aparecen en el mismo orden: Fa, Do, Sol, Re, La, Mi, Si). " +
                        "La digitación de la escala es la misma que en Do y en Sol.",
                    "La sexta mayor" to "Cuatro tonos y medio: de Do a La. Es un tono más grande que la 5.ª justa. En el ejercicio de oído se añade a las que ya conoces.",
                    "El bajo pedal" to "Una nota que se mantiene o se repite en el bajo mientras la armonía cambia por encima. La musette imita a la gaita francesa del mismo nombre.",
                ), MIN,
                listOf(tec(23, 1, ESCALA, "D", TMD, 66.0, octaves = 2), tec(23, 2, ESCALA, "D", TMI, 66.0, octaves = 2)),
                rd("D", listOf(MD, QUINTAS, ALTERNAS), Rh.P4, 72.0),
                ear(23, "Intervalos: añadimos la sexta", interval("3m", "3M", "4J", "5J", "6M", "8J"), "La sexta mayor es el principio de «My Bonnie»; si dudas, cántala."),
                obra(cd.lem2, 112.0, "H. Lemoine: un estudio de agilidad para la izquierda."),
                listOf(ItemKind.BARROCA to obra(cd.musette, 92.0, "Musette en Re mayor (Cuaderno de Ana Magdalena): la izquierda salta de octava; mantén el pulso firme."),
                    ItemKind.CLASICA to rep("haydn-danza-alemana", "Danza alemana en Re mayor", "J. Haydn", "Haydn Deutsche Tänze", 126.0,
                        "J. Haydn: una danza alemana, antecesora del vals. Un acento en cada primer tiempo.")),
                listOf(obra(cd.czerny821b[8], 84.0)),
            )
            unidad(24, "La anacrusa y el vals",
                "Empezar antes del primer tiempo y el ritmo del vals.",
                L(listOf("Empezar una pieza en anacrusa con el pulso claro", "El acompañamiento de vals: bajo y acorde-acorde", "Ritmo con puntillo en 3/4"),
                    "Antes de empezar cada obra, cuenta un compás entero en voz baja. En el vals, el bajo del primer tiempo pesa; los dos acordes siguientes son ligeros.",
                    "Toca la progresión I-IV-V-I en Re mayor con el ritmo del vals en la izquierda y busca una melodía por encima.",
                    "La anacrusa" to "Las notas antes del primer compás completo. Se cuentan desde la parte del compás en la que caen; el último compás de la pieza " +
                        "suele estar incompleto para compensarla.",
                    "El vals" to "Danza en 3/4 del siglo XIX. La izquierda toca el bajo en el primer tiempo y el acorde en el segundo y el tercero («um-pa-pa»). " +
                        "Ese acompañamiento obliga a la izquierda a saltar: mira el bajo, siente la distancia y no mires el acorde.",
                ), MIN,
                listOf(tec(24, 1, ESTUDIO, "D", TMJ, 66.0, pattern = 5), tec(24, 2, ACORDES, "D", TMJ, 66.0)),
                rd("D", listOf(BLANCAS, MD, BORDON), Rh.P3, 76.0, beats = 3),
                ear(24, "Ritmos con puntillo", rhythm("q", "q.", "e", "h", bars = 2), "Largo-corto: la negra con puntillo y la corchea."),
                obra(cd.czerny840[0], 100.0, "C. Czerny, Op. 840: estudio melódico. La melodía, por encima de las figuraciones."),
                listOf(ItemKind.ROMANTICA to obra(cd.streabbog, 120.0, "L. Streabbog: un vals de salón. El bajo pesa en el primer tiempo y los acordes del segundo y el tercero son ligeros."),
                    ItemKind.CLASICA to obra(cd.mozartKV2, 100.0, "W. A. Mozart (a los seis años): Minueto KV 2.")),
                listOf(obra(cd.streabbogVals, 120.0), obra(cd.sinPedal(cd.bfc10), 120.0)),
            )
            examen(29, "Examen del segundo trimestre",
                "Escalas, un estudio, dos obras, primera vista y oído.",
                L(listOf("Demostrar lo trabajado en el trimestre"),
                    "Elige obras de dos épocas distintas. Grábate tocándolas una vez antes del examen y escúchate: oirás lo que mientras tocas se escapa.",
                    null,
                    "Cómo es el examen" to "Dos escalas, un estudio, dos obras, una lectura a primera vista y una prueba de oído.",
                ), MIN,
                listOf(tec(29, 1, ESCALA, "F", TMD, 69.0, octaves = 2), tec(29, 2, ESCALA, "Am", TMJ, 66.0, octaves = 2)),
                listOf(obra(cd.czerny821[6], 76.0), obra(cd.duv6, 88.0), obra(cd.lem2, 112.0), obra(cd.czerny840[0], 100.0)),
                listOf(obra(cd.air131, 80.0), obra(cd.wolfMinueto, 100.0), obra(cd.sinPedal(cd.bfc2), 74.0), obra(cd.musette, 92.0), obra(cd.streabbog, 120.0), obra(cd.mozartKV2, 100.0),
                    rep("haydn-danza-alemana", "Danza alemana en Re mayor", "J. Haydn", "Haydn Deutsche Tänze", 126.0)),
                rd("F", listOf(BORDON), Rh.P4, 66.0),
                ear(29, "Oído: mayor o menor", quality("", "m", rounds = 12, pass = 10), "Doce acordes; hay que acertar diez."),
            )
        }
        // ================================================================== TERCER TRIMESTRE
        level(3, "Tercer trimestre · Hacia 2.º", "Re menor, las semicorcheas, el bajo Alberti y la forma de las obras.", "Semanas 19-28") {
            unidad(31, "Re menor y las ligaduras de expresión",
                "Fraseo con ligaduras de dos y tres notas; Re menor.",
                L(listOf("Tocar ligaduras de dos notas: apoyo y suelto", "La escala y el arpegio de Re menor", "Reconocer la segunda menor"),
                    "Las ligaduras de dos notas son un gesto: la primera nota cae con peso y la segunda se toca más suave levantando la muñeca, como un suspiro. " +
                        "Practícalo primero en la técnica y después búscalo en las obras.",
                    "Inventa una pregunta y respuesta de dos compases cada una en Re menor, usando ligaduras de dos notas.",
                    "Ligaduras cortas" to "En la música del siglo XVIII las ligaduras de dos o tres notas son muy frecuentes: indican apoyo en la primera y relajación en las siguientes. " +
                        "La última nota de la ligadura se suelta antes de tiempo, dejando un pequeño respiro.",
                    "La segunda menor" to "Un semitono: dos teclas pegadas, como Mi-Fa. La 2.ª mayor es el doble, un tono. La menor suena más apretada: es la que hay entre el Do♯ " +
                        "y el Re en la escala de Re menor armónica.",
                    "Re menor" to "Relativo de Fa mayor: un bemol (Si♭). En la armónica, el Do se convierte en Do♯.",
                ), MIN,
                listOf(tec(31, 1, ESCALA, "Dm", TMD, 63.0, octaves = 2), tec(31, 2, ARPEGIO, "Dm", TMI, 60.0, octaves = 2)),
                rd("Dm", listOf(MD, BLANCAS, MI), Rh.P3, 72.0, beats = 3),
                ear(31, "Intervalos: segundas mayores y menores", interval("2m", "2M", "3m", "3M", "4J", "5J"), "La segunda menor es la distancia más pequeña: el tiburón de la película."),
                obra(cd.duv7, 100.0, "J.-B. Duvernoy: corcheas ligadas por grados: que no se note ningún corte."),
                listOf(ItemKind.BARROCA to rep("handel-gavota-sol", "Gavota en Sol mayor", "G. F. Händel", "Handel Gavotte G major HWV 491", 96.0,
                        "G. F. Händel: una danza barroca. Las ligaduras cortas, con apoyo en la primera nota; las corcheas sueltas, ligeramente separadas."),
                    ItemKind.MODERNA to obra(cd.sinPedal(cd.bfc11), 66.0, "B. Bartók, Para niños: una canción lenta. Cada ligadura es un gesto: apoya la primera nota y suelta la última.")),
                listOf(obra(cd.pol128, 92.0)),
            )
            unidad(32, "Las semicorcheas",
                "Cuatro notas por pulso: igualdad y control.",
                L(listOf("Contar y tocar semicorcheas iguales", "La escala en corcheas con las dos manos", "Mantener el tempo en los pasajes rápidos"),
                    "Las semicorcheas se estudian lentas y con el metrónomo. Una buena forma: tócalas agrupadas por pulsos, deteniéndote un instante en la primera de cada grupo, " +
                        "y luego sin detenerte. Nunca subas el tempo si el grupo no sale igual.",
                    "Toca la escala de Sol en corcheas y después en semicorcheas al mismo pulso: el doble de notas, la misma tranquilidad.",
                    "La semicorchea" to "Un cuarto de pulso en 2/4, 3/4 y 4/4. Cuatro semicorcheas = una negra; se cuentan «1-e-y-a». " +
                        "Se escriben con dos barras (o dos corchetes).",
                    "Igualdad" to "Que todas las notas suenen con el mismo volumen y la misma duración. Los dedos 4 y 5 tienden a quedarse cortos: dales más atención.",
                ), MIN,
                listOf(tec(32, 1, ESCALA, "C", TMJ, 60.0, octaves = 2, value = 0.5, note = "Dos octavas, en corcheas, con las dos manos."),
                    tec(32, 2, ESTUDIO, "G", TMJ, 72.0, pattern = 7)),
                rd("G", listOf(MD, BLANCAS, ALTERNAS), Rh.P4 + Rh.S4, 66.0, focus = Rh.S4),
                ear(32, "Ritmos con semicorcheas", rhythm("q", "e", "s", "h", bars = 2, tempo = 66.0), "Dos compases; escucha bien dónde caen las semicorcheas."),
                obra(cd.gurlitt82a, 80.0, "C. Gurlitt: escalas en semicorcheas en la derecha, con la izquierda en corcheas. En La menor: ¡ojo al Sol sostenido!"),
                listOf(ItemKind.ROMANTICA to obra(cd.sch5, 92.0, "R. Schumann: Pequeña pieza. La melodía, en la derecha; la izquierda acompaña con corcheas muy suaves."),
                    ItemKind.BARROCA to obra(cd.telemannTanz, 88.0, "G. Ph. Telemann: una danza en Re mayor. La derecha adorna la danza con semicorcheas; la izquierda, firme y separada.")),
                listOf(rep("schytte-op160", "Pequeña pieza, Op. 160", "L. Schytte", "Schytte Op.160", 96.0), obra(cd.czerny821b[1], 80.0), obra(cd.bfc15, 110.0), obra(cd.bfc18, 80.0),
                    rep("pop-alouette", "Alouette", "Canción popular canadiense", "Alouette", 96.0)),
            )
            unidad(33, "El bajo Alberti",
                "El acompañamiento clásico por excelencia y los grados I, IV y V.",
                L(listOf("Tocar el bajo Alberti uniforme y suave", "Reconocer de oído los grados I, IV y V", "Equilibrar melodía y acompañamiento"),
                    "Estudia primero el acompañamiento solo, como acordes placados (todas las notas juntas), para que la mano conozca las posiciones; luego, quebrado. " +
                        "El pulgar de la izquierda tiende a sonar fuerte: aligéralo.",
                    "Toca I-IV-I-V-I en Do mayor con bajo Alberti en la izquierda e improvisa una melodía sencilla en la derecha.",
                    "El bajo Alberti" to "Un acorde quebrado en el orden grave-agudo-medio-agudo (Do-Sol-Mi-Sol). Lo popularizó Domenico Alberti en el siglo XVIII y " +
                        "aparece en casi todas las sonatinas de Clementi, Mozart o Haydn.",
                    "Los grados" to "Los acordes de cada tonalidad se nombran con números romanos según su nota fundamental: I (tónica), IV (subdominante) y V (dominante) " +
                        "son los tres pilares de la armonía clásica.",
                ), MIN,
                listOf(tec(33, 1, ACORDES, "G", TMJ, 69.0), tec(33, 2, ESCALA, "G", TMJ, 60.0, octaves = 2, value = 0.5)),
                rd("C", listOf(BLANCAS, QUINTAS, MELODIA_MI), Rh.P4, 76.0),
                ear(33, "Grados: I, IV o V", degrees("I", "IV", "V", rounds = 10, pass = 8), "Primero suena la cadencia de Do mayor; después, un acorde."),
                obra(cd.duv8, 88.0, "J.-B. Duvernoy: un estudio de acompañamiento en la izquierda."),
                listOf(ItemKind.CLASICA to rep("beethoven-escocesa", "Escocesa en Sol mayor, WoO 23", "L. van Beethoven", "Beethoven Ecossaise WoO 23", 104.0,
                        "L. van Beethoven: una danza viva en 2/4, con semicorcheas en la derecha y acordes en la izquierda. Sol mayor: ¡ojo al fa sostenido!"),
                    ItemKind.ROMANTICA to obra(cd.spindlerCanc, 84.0, "F. Spindler: canción sin palabras. Que la melodía cante por encima del acompañamiento.")),
                listOf(rep("hummel-dialogo", "Diálogo juguetón", "J. N. Hummel", "Hummel", 100.0), obra(cd.sinPedal(cd.bfc19), 112.0)),
            )
            unidad(34, "La forma: de la danza a la sonatina",
                "Cómo están construidas las obras: partes, repeticiones y la primera sonatina.",
                L(listOf("Reconocer la forma binaria (A-B) y ternaria (A-B-A)", "La escala en movimiento contrario", "Tocar tu primer movimiento de sonatina"),
                    "Antes de estudiar una obra, divídela en secciones con lápiz: ¿dónde se repite el principio? ¿Dónde cambia la tonalidad? " +
                        "Estudiar por secciones, empezando a veces por la última, ahorra mucho tiempo.",
                    "Escribe una pequeña pieza en forma A-B-A: ocho compases en Do, ocho en La menor y vuelta a los ocho primeros.",
                    "Formas" to "Binaria: dos partes que se repiten (A A B B), típica de las danzas barrocas. Ternaria: A-B-A, con una parte central contrastante (como el minueto con trío). " +
                        "Rondó: A-B-A-C-A, un estribillo que vuelve.",
                    "La sonatina" to "Una sonata pequeña, en varios movimientos de carácter distinto (rápido-lento-rápido). Es el repertorio central de los primeros cursos: " +
                        "Clementi, Kuhlau, Diabelli, Beethoven.",
                    "Movimiento contrario" to "Las dos manos empiezan en la misma nota y se separan. Es más fácil que el paralelo porque los dedos coinciden en las dos manos.",
                    "El pedal de resonancia" to "El de la derecha. Se pisa con la punta del pie, el talón siempre en el suelo. Hay dos maneras: rítmico (se pisa con el acorde y se suelta al final) y " +
                        "sincopado: el pie sube justo cuando bajan las teclas del acorde nuevo y vuelve a bajar enseguida, así un acorde se une al siguiente sin mezclarse. " +
                        "Practícalo con I-IV-V-I en blancas, escuchando que no quede nada del acorde anterior. Es la preparación para las obras con pedal de 2.º.",
                ), MIN,
                listOf(tec(34, 1, ESCALA_CONTRARIA, "C", TMJ, 66.0, octaves = 2), tec(34, 2, ARPEGIO, "G", TMJ, 60.0)),
                rd("F", listOf(BORDON, MD, MELODIA_MI), Rh.P3, 76.0, beats = 3),
                ear(34, "Repetir melodías en Do mayor (una octava)", melody(k.scale("C", 4, 8), 5), "Cinco notas que empiezan en Do; pueden saltar."),
                obra(cd.czerny840[1], 100.0, "C. Czerny, Op. 840: estudio melódico en 6/8."),
                listOf(ItemKind.CLASICA to obra(cd.attwood, 100.0, "Th. Attwood, alumno de Mozart: tu primer movimiento de sonatina, en Sol mayor. Busca dónde vuelve el principio."),
                    ItemKind.MODERNA to obra(cd.bartokEslovaca, 104.0, "B. Bartók: Danza de los mozos eslovacos. Acentos y carácter rústico.")),
                listOf(obra(cd.latourRondo, 80.0, "T. Latour: un rondó sencillo con bajo Alberti. Cuenta cuántas veces vuelve el estribillo."), obra(cd.bfc23, 120.0)),
            )
            examen(39, "Examen final de 1.º",
                "Escalas, un estudio, dos obras, primera vista y oído: el nivel para pasar a 2.º.",
                L(listOf("Demostrar todo lo del curso"),
                    "Prepara un pequeño programa como el de un examen de conservatorio: un estudio, una obra barroca y una romántica o clásica, de memoria si puedes.",
                    "Al aprobar, sigue con 2.º de Enseñanzas Básicas.",
                    "Cómo es el examen" to "Dos escalas, un estudio, dos obras de estilos distintos, una lectura a primera vista y una prueba de oído.",
                ), MIN,
                listOf(tec(39, 1, ESCALA, "G", TMJ, 72.0, octaves = 2), tec(39, 2, ESCALA_CONTRARIA, "C", TMJ, 72.0, octaves = 2)),
                listOf(obra(cd.duv7, 100.0), obra(cd.gurlitt82a, 80.0), obra(cd.duv8, 88.0), obra(cd.czerny840[1], 100.0)),
                listOf(obra(cd.telemannTanz, 88.0), obra(cd.sinPedal(cd.bfc11), 66.0), obra(cd.sch5, 92.0),
                    rep("handel-gavota-sol", "Gavota en Sol mayor", "G. F. Händel", "Handel Gavotte G major HWV 491", 96.0),
                    rep("beethoven-escocesa", "Escocesa en Sol mayor, WoO 23", "L. van Beethoven", "Beethoven Ecossaise WoO 23", 104.0), obra(cd.gurlittSonatina, 100.0), obra(cd.spindlerCanc, 84.0),
                    obra(cd.attwood, 100.0), obra(cd.bartokEslovaca, 104.0)),
                rd("D", listOf(BLANCAS), Rh.P4, 66.0),
                ear(39, "Oído: grados I, IV y V", degrees("I", "IV", "V", rounds = 10, pass = 8), "Diez preguntas."),
            )
        }
    }
}
