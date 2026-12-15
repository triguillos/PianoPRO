package com.pianopro.core.curriculum

import com.pianopro.core.notation.PopSongs
import com.pianopro.core.notation.PopSpec
import com.pianopro.core.notation.PopStyle
import com.pianopro.core.notation.PopStyle.ARPEGIO
import com.pianopro.core.notation.PopStyle.BALADA
import com.pianopro.core.notation.PopStyle.BLOQUES
import com.pianopro.core.notation.PopStyle.BLUES
import com.pianopro.core.notation.PopStyle.CORCHEAS
import com.pianopro.core.notation.PopStyle.NEGRAS
import com.pianopro.core.notation.PopStyle.ROCK
import com.pianopro.core.notation.PopStyle.VALS
import com.pianopro.core.notation.PopTexture
import com.pianopro.core.notation.PopTexture.ACORDES
import com.pianopro.core.notation.PopTexture.MELODIA
import com.pianopro.core.notation.PopTexture.SOLO_MELODIA

/**
 * «Piano moderno»: el camino de las escuelas de música moderna, pensado para adultos con poco tiempo.
 * Se toca con acordes y cifrado americano desde el primer día, con la «banda» de la app, y la teoría llega cuando hace falta.
 * Cinco niveles de unas 4-6 semanas con 15-20 minutos al día.
 */
object ModernCourse {
    const val ID = "pop"

    private const val EJ = "Ejercicio de acordes"

    /** Ejercicio de acordes sin melodía (la progresión [repeat] veces y un acorde final). */
    private fun drill(id: String, title: String, chords: String, style: PopStyle, tempo: Double, inversions: Boolean = true, repeat: Int = 2,
                      transpose: Int = 0, fifths: Int = 0, note: String? = null) =
        Piece("pop-$id", title, EJ, PieceSource.Pop(PopSpec(style, ACORDES, chords, tempo = tempo, inversions = inversions, repeat = repeat, transpose = transpose, keyFifths = fifths)), tempo, note)

    /** Canción del cancionero (tradicional o propia) con la textura y el estilo de la unidad. */
    private fun cancion(songId: String, texture: PopTexture, style: PopStyle, tempo: Double, inversions: Boolean = true, chords: String = "",
                     transpose: Int = 0, fifths: Int = 0, suffix: String = "", note: String? = null): Piece {
        val s = PopSongs.song(songId)
        val what = when (texture) {
            ACORDES -> "tú los acordes, la banda la melodía"
            SOLO_MELODIA -> "tú la melodía, la banda los acordes"
            MELODIA -> "melodía y acompañamiento"
        }
        val id = "pop-$songId-${texture.name.lowercase()}-${style.name.lowercase()}$suffix"
        return Piece(id, s.title + if (suffix.isNotEmpty() && transpose != 0) " (otra tonalidad)" else "", s.origin,
            PieceSource.Pop(PopSpec(style, texture, chords, songId, tempo = tempo, inversions = inversions, transpose = transpose, keyFifths = fifths)),
            tempo, note ?: "${style.label} · $what")
    }

    private fun L(goals: List<String>, practice: String, creative: String? = null, action: LessonAction? = null, vararg sections: Pair<String, String>) =
        Lesson(goals, sections.map { LessonSection(it.first, it.second) }, practice, creative, action)

    val course: UnitCourse by lazy {
        val b = UnitBuilder(ID)
        b.build()
        UnitCourse(
            ID, "Piano moderno",
            "Acordes y canciones para adultos con poco tiempo",
            "El método de las escuelas de música moderna: desde el primer día tocas canciones con acordes y cifrado americano, " +
                "como en un cancionero, mientras la app hace de banda. La teoría llega solo cuando hace falta. " +
                "En unos seis meses, con 15-20 minutos al día, podrás acompañar canciones, tocar melodía y acordes a la vez, " +
                "manejarte en varios estilos (balada, rock, blues, vals) e improvisar un poco.",
            "Para adultos que quieren tocar canciones a nivel amateur sin pasar años con las bases.",
            "Melodías tradicionales de dominio público y canciones originales de PianoPRO; los acompañamientos los genera la app.",
            dailyMinutes = 20,
            levels = b.levels.toList(),
        )
    }

    private fun UnitBuilder.build() {
        // ================================================================== NIVEL 1
        level(1, "Tus primeros acordes", "Acompañar canciones sencillas con Do, Fa y Sol mientras la banda toca la melodía.", "Semanas 1-5") {
            unit(11, "El teclado, el pulso y tu primer acorde",
                "Orientarte en el teclado, sentir el pulso y tocar el acorde de Do con las dos manos.",
                L(listOf("Encontrar cualquier Do del teclado sin pensar", "Sentarte y colocar las manos sin tensión", "Tocar el acorde de Do a tiempo, contando 1-2-3-4"),
                    "Primero escucha cada pieza con «Escuchar». Después toca el ejercicio despacio, contando en voz alta «1, 2, 3, 4». " +
                        "Cuando te salga sin pararte, pásalo a la canción: tú tocas el acorde y la app toca la melodía; no te pares aunque falles una nota, " +
                        "lo importante es no perder el pulso.",
                    "Toca el acorde de Do en todas las octavas del piano, de grave a agudo. Escucha cómo cambia el color sin dejar de ser «Do».",
                    null,
                    "El mapa del teclado" to "Las teclas negras van en grupos de dos y de tres. La tecla blanca que queda justo a la izquierda de cada grupo de dos negras es un Do. " +
                        "Desde ahí, las blancas siguen: Do, Re, Mi, Fa, Sol, La, Si, y vuelta a empezar. El Do que queda más o menos frente a ti (frente a la marca del piano) es el «Do central».",
                    "Cómo sentarte" to "Banqueta a una altura en la que los antebrazos queden paralelos al suelo, a una distancia en la que llegues a las teclas con los codos un poco por delante del cuerpo. " +
                        "Hombros sueltos, muñecas a la altura de las teclas y los dedos redondeados, como si sujetaras una pelota pequeña. " +
                        "Las teclas se tocan con el peso del brazo, no apretando: deja caer la mano y suelta.",
                    "El acorde: tres notas a saltos" to "Un acorde son varias notas que suenan juntas. El más básico tiene tres: una, la siguiente saltándote una tecla blanca y otra más saltándote otra. " +
                        "Do mayor = Do + Mi + Sol. Con la derecha se toca con los dedos 1, 3 y 5 (pulgar, corazón y meñique). La izquierda toca solo el Do grave, el «bajo», con el dedo 5. " +
                        "En los cancioneros, encima de la letra, ese acorde se escribe «C».",
                    "El pulso" to "Toda canción tiene un latido regular: el pulso. Aquí los compases son de 4 pulsos. Una redonda dura los cuatro (cuentas «1, 2, 3, 4» con el acorde sonando) " +
                        "y una negra dura uno. Contar en voz alta al principio no es de principiantes: es lo que hacen los músicos profesionales cuando estudian.",
                ), 15,
                exercise(drill("do-redondas", "Do mayor en redondas", "C | C | C | C", BLOQUES, 60.0, inversions = false, repeat = 1)),
                exercise(drill("do-negras", "Do mayor en negras", "C | C | C | C", NEGRAS, 66.0, inversions = false, repeat = 1)),
                song(cancion("martinillo", ACORDES, BLOQUES, 80.0, inversions = false, chords = "C | C | C | C | C | C | C | C",
                    note = "Toda la canción con el acorde de Do: tú llevas el pulso y la banda canta.")),
            )
            unit(12, "Sol: el segundo acorde",
                "El acorde de Sol y el primer cambio de acorde a tiempo.",
                L(listOf("Tocar el acorde de Sol (G) con las dos manos", "Cambiar de Do a Sol sin perder el pulso", "Leer un cifrado sencillo: C, G"),
                    "Practica primero el cambio en silencio: coloca Do, cambia a Sol, vuelve a Do, mirando las teclas. Luego con el ejercicio, muy despacio. " +
                        "El truco de los pianistas: prepara el acorde siguiente durante el último pulso del anterior, para que la mano llegue a tiempo.",
                    "Inventa un ritmo propio con Do y Sol (por ejemplo, dos negras y una blanca) y repítelo cuatro veces seguidas.",
                    null,
                    "El acorde de Sol" to "Igual que Do, pero empezando en Sol: Sol + Si + Re. Misma forma de mano, dedos 1-3-5, todo un poco más a la derecha. La izquierda toca el Sol grave con el dedo 5. Se escribe «G».",
                    "Cifrado americano" to "Los acordes se nombran con letras: A = La, B = Si, C = Do, D = Re, E = Mi, F = Fa, G = Sol. Una letra sola es un acorde mayor. " +
                        "Este es el idioma de cualquier cancionero de pop, rock o jazz, y el que verás encima de la partitura en este curso.",
                    "Cambiar a tiempo" to "El cambio de acorde es lo que más cuesta al principio. No se trata de ir rápido, sino de anticipar: mientras suena el último pulso de Do, " +
                        "tus ojos y tu mano ya van hacia Sol. Si llegas tarde, baja el tempo; nunca te pares a esperar a la mano.",
                ), 15,
                exercise(drill("do-sol", "Cambios Do–Sol", "C | C | G | G", BLOQUES, 60.0, inversions = false)),
                exercise(drill("do-sol-negras", "Do–Sol en negras", "C | G | C | G", NEGRAS, 66.0, inversions = false)),
                song(cancion("corderito", ACORDES, BLOQUES, 84.0, inversions = false)),
            )
            unit(13, "Fa: tres acordes, mil canciones",
                "El acorde de Fa y los tres acordes principales de una tonalidad: I, IV y V.",
                L(listOf("Tocar Fa (F)", "Entender por qué Do, Fa y Sol van juntos", "Acompañar canciones de tres acordes"),
                    "Repasa los tres acordes por separado, luego el ejercicio. En las canciones, mira el cifrado un compás por delante de lo que tocas.",
                    "Busca de oído qué acorde (C, F o G) va mejor debajo de las primeras notas de una canción que conozcas.",
                    null,
                    "El acorde de Fa" to "Fa + La + Do, dedos 1-3-5. La izquierda toca el Fa grave. Se escribe «F».",
                    "Los tres acordes de la tonalidad" to "En Do mayor, los acordes construidos sobre la 1.ª, la 4.ª y la 5.ª nota de la escala (Do, Fa y Sol) son los principales. " +
                        "Se llaman I, IV y V. Con solo esos tres se acompañan cientos de canciones populares, de villancicos a rock and roll. " +
                        "El I es «casa» (reposo), el IV se aleja un poco y el V crea tensión que pide volver al I.",
                    "Escuchar la tensión" to "Toca G y quédate ahí: notarás que la música «pide» volver a C. Ese viaje de tensión y reposo es la base de la armonía. Aprender a oírlo te permitirá luego tocar de oído.",
                ), 15,
                exercise(drill("i-iv-v", "Do–Fa–Sol–Do", "C | F | G | C", BLOQUES, 60.0, inversions = false)),
                song(cancion("estrellita", ACORDES, BLOQUES, 76.0, inversions = false)),
                song(cancion("santos", ACORDES, BLOQUES, 96.0, inversions = false)),
            )
            unit(14, "Cambiar sin mover la mano: las inversiones",
                "Tocar los acordes en la posición más cercana para enlazarlos sin saltos.",
                L(listOf("Tocar Do, Fa y Sol sin desplazar la mano derecha", "Saber qué es una inversión", "Acompañar en negras con cambios fluidos"),
                    "Mira las posiciones nuevas en la partitura y los dedos indicados. Toca el ejercicio en bloque y luego en negras. " +
                        "Observa que de Do a Fa solo se mueven dos dedos y una nota se queda quieta: esa nota común es tu ancla.",
                    "Toca la progresión C–F–G–C con las tres posiciones distintas de Do como punto de partida. ¿Cuál te suena mejor?",
                    null,
                    "Qué es una inversión" to "Un acorde sigue siendo el mismo aunque cambies el orden de sus notas. Do–Mi–Sol, Mi–Sol–Do y Sol–Do–Mi son todos «C». " +
                        "Si la nota más grave no es la que da nombre al acorde, se llama inversión.",
                    "Por qué los pianistas las usan" to "Saltar de posición en posición suena entrecortado y cansa. Los pianistas eligen la inversión más cercana al acorde anterior " +
                        "(lo llaman «conducción de voces»): C (Do-Mi-Sol) → F (Do-Fa-La) → G (Si-Re-Sol). La mano casi no se mueve y el sonido queda unido.",
                    "Dedos" to "En posición fundamental y en segunda inversión, 1-3-5. En primera inversión (cuando hay una cuarta arriba), 1-2-5. Los dedos están escritos en la partitura en cada cambio.",
                ), 20,
                exercise(drill("inversiones", "C–F–C–G con inversiones", "C | F | C | G", BLOQUES, 66.0)),
                exercise(drill("inversiones-negras", "Inversiones en negras", "C | F | G | C", NEGRAS, 72.0)),
                song(cancion("cascabel", ACORDES, NEGRAS, 100.0)),
                song(cancion("himno-alegria-completo", ACORDES, NEGRAS, 96.0)),
            )
        }

        // ================================================================== NIVEL 2
        level(2, "La progresión de las mil canciones", "Acordes menores, la progresión I–V–vi–IV y el ritmo pop.", "Semanas 6-10") {
            unit(21, "Acordes menores",
                "La menor, Mi menor y Re menor: el color triste.",
                L(listOf("Tocar Am, Em y Dm", "Distinguir de oído mayor y menor", "Enlazar mayores y menores"),
                    "Compara cada acorde mayor con su menor (C y Cm no los usamos aún, pero prueba: es solo bajar el dedo 3 medio tono). " +
                        "Luego el ejercicio y la canción, siempre en bloque y despacio.",
                    "Toca A y después Am: describe con una palabra la diferencia. Haz lo mismo con D/Dm y E/Em.",
                    null,
                    "Mayor y menor" to "La diferencia está en la nota del medio. En un acorde mayor la del medio está a 4 semitonos (teclas, contando negras) de la fundamental; en uno menor, a 3. " +
                        "Do–Mi–Sol es mayor; La–Do–Mi es menor. En cifrado, el menor lleva una «m»: Am, Dm, Em.",
                    "Los menores de Do mayor" to "Sin tocar ninguna tecla negra, en Do mayor hay tres acordes menores: Dm (Re-Fa-La), Em (Mi-Sol-Si) y Am (La-Do-Mi). " +
                        "Son los grados ii, iii y vi. Am es el «relativo menor» de C: comparten notas, pero Am suena melancólico.",
                ), 15,
                exercise(drill("menores", "C–Am–Dm–G", "C | Am | Dm | G", BLOQUES, 66.0)),
                exercise(drill("menores-2", "Am–Em–F–G", "Am | Em | F | G", BLOQUES, 66.0)),
                song(cancion("pop-atardecer", ACORDES, BLOQUES, 72.0)),
            )
            unit(22, "I–V–vi–IV",
                "La progresión que suena en cientos de éxitos del pop.",
                L(listOf("Tocar C–G–Am–F de memoria", "Reconocer la progresión al escucharla", "Acompañar en negras"),
                    "Aprende la progresión de memoria: cuatro acordes, cuatro compases. Después, en negras con la banda. Cuando la tengas, cierra los ojos y tócala sin mirar.",
                    "Pon la radio: en muchas canciones pop oirás esta misma vuelta de cuatro acordes, a veces empezando por otro de ellos (vi–IV–I–V).",
                    null,
                    "La vuelta de cuatro acordes" to "I–V–vi–IV en Do es C–G–Am–F. Combina el reposo (C), la tensión (G), el toque melancólico (Am) y la apertura (F). " +
                        "Funciona igual en cualquier tonalidad, por eso los músicos hablan de números y no de nombres: «uno, cinco, seis menor, cuatro».",
                    "Posiciones cercanas" to "Con inversiones, la derecha casi no se mueve: C (Do-Mi-Sol), G (Si-Re-Sol), Am (Do-Mi-La), F (Do-Fa-La). Fíjate en el Do y el Sol que se repiten.",
                ), 15,
                exercise(drill("pop-negras", "C–G–Am–F en negras", "C | G | Am | F", NEGRAS, 72.0)),
                song(cancion("pop-cuatro", ACORDES, NEGRAS, 84.0)),
            )
            unit(23, "El ritmo pop: corcheas",
                "Tocar el acorde en corcheas, con acento en el pulso.",
                L(listOf("Tocar corcheas regulares", "Acentuar el pulso y aligerar el contratiempo", "Mantener el ritmo en los cambios"),
                    "Cuenta «1 y 2 y 3 y 4 y». Muñeca suelta: el acorde rebota, no se aprieta. Empieza muy lento; la regularidad importa más que la velocidad.",
                    "Cambia el patrón: acentúa los «y» en vez de los números. Escucha cómo pasa de sonar pop a sonar reggae.",
                    null,
                    "La corchea" to "Una corchea dura medio pulso: dos corcheas por cada negra. Se cuentan «1 y». El ritmo de corcheas constantes en la derecha es el motor de muchas baladas y canciones pop.",
                    "Acento" to "No todas las corcheas suenan igual: las que caen en el pulso (los números) un poco más fuertes, las del «y» más suaves. Así el ritmo respira y no suena a máquina.",
                ), 20,
                exercise(drill("corcheas", "C–G–Am–F en corcheas", "C | G | Am | F", CORCHEAS, 66.0)),
                song(cancion("pop-cuatro", ACORDES, CORCHEAS, 80.0)),
                song(cancion("pop-carretera", ACORDES, CORCHEAS, 92.0)),
            )
            unit(24, "Canciones del nivel 2",
                "Repertorio para consolidar todo lo del nivel.",
                L(listOf("Acompañar canciones completas sin pararte", "Elegir tú el patrón de acompañamiento"),
                    "Elige dos canciones. Antes de tocarlas, lee el cifrado entero y señala los cambios más difíciles: practícalos aparte (con «Ensayar» puedes repetir solo esos compases).",
                    "Toca una de las canciones con otro patrón (bloques, negras o corcheas) en cada vuelta.",
                    null,
                    "Tocar sin pararse" to "En una banda nadie espera al que se equivoca. Si fallas un acorde, salta al siguiente a tiempo. Esta es la habilidad más importante del músico moderno.",
                    "Re mayor y el 3/4" to "«Aura Lee» usa D (Re-Fa#-La): la primera tecla negra en un acorde. «Amazing Grace» va en compás de 3 pulsos: cada acorde en bloque dura tres.",
                ), 20,
                choose(ItemKind.CANCION, "Canciones", listOf(
                    cancion("aura-lee", ACORDES, NEGRAS, 76.0),
                    cancion("santos", ACORDES, NEGRAS, 100.0),
                    cancion("juanito", ACORDES, NEGRAS, 96.0),
                    cancion("amazing-grace", ACORDES, BLOQUES, 80.0)), 2),
            )
        }

        // ================================================================== NIVEL 3
        level(3, "Melodía y acordes", "Leer la melodía en clave de sol y tocar melodía y acompañamiento a la vez.", "Semanas 11-16") {
            unit(31, "Leer la melodía",
                "Las notas en clave de sol y las figuras: lo justo para leer un cancionero.",
                L(listOf("Leer las notas de Do4 a Do5 en clave de sol", "Leer negras, blancas, redondas, corcheas y silencios", "Tocar la melodía mientras la banda pone los acordes"),
                    "Antes de tocar, di en voz alta los nombres de las notas del primer renglón. Luego toca la melodía sola, despacio, con la banda. Los dedos están escritos en los cambios de posición.",
                    "Toca la melodía de «Himno de la alegría» empezando en Sol en vez de Mi: acabas de transportar.",
                    null,
                    "El pentagrama" to "Cinco líneas: cuanto más arriba, más aguda la nota. La clave de sol marca que la segunda línea (empezando por abajo) es Sol. " +
                        "El Do central va en una pequeña línea adicional debajo del pentagrama. A partir de ahí: Do (línea adicional), Re (debajo de la 1.ª línea), Mi (1.ª línea), Fa (1.er espacio), Sol (2.ª línea)…",
                    "Leer por intervalos" to "No hace falta nombrar cada nota: mira si la siguiente sube o baja y cuánto. De línea a espacio vecino es la tecla de al lado (un paso); de línea a línea, saltas una tecla (una tercera).",
                    "Figuras" to "Redonda (4 pulsos, nota blanca sin plica), blanca (2, blanca con plica), negra (1), corchea (½, con banderita o unida por una barra). " +
                        "Cada figura tiene su silencio. El puntillo alarga la nota la mitad de su valor: blanca con puntillo = 3 pulsos.",
                ), 20,
                song(cancion("himno-alegria", SOLO_MELODIA, BLOQUES, 84.0)),
                song(cancion("pop-cuatro", SOLO_MELODIA, NEGRAS, 80.0)),
            )
            unit(32, "Melodía con acorde en bloque",
                "La derecha toca la melodía y la izquierda el acorde entero.",
                L(listOf("Tocar acordes con la izquierda", "Coordinar dos manos que hacen cosas distintas"),
                    "Siempre en este orden: 1) izquierda sola con los cambios de acorde; 2) derecha sola; 3) juntas muy despacio, mirando solo los compases donde cambia el acorde. " +
                        "El ensayo guiado hace exactamente esto por frases.",
                    "Toca la melodía una octava más aguda y la izquierda una más grave: escucha cómo se abre el sonido.",
                    null,
                    "Los acordes en la izquierda" to "Las mismas formas que ya conoces, ahora con la izquierda cerca del Do3 (debajo del Do central). Dedos 5-3-1 (o 5-2-1 en primera inversión). " +
                        "La izquierda busca también la inversión más cercana para no saltar.",
                    "Equilibrio" to "La melodía es la protagonista: la derecha un poco más fuerte, la izquierda más suave. Es lo primero que nota un oyente.",
                ), 20,
                song(cancion("himno-alegria", MELODIA, BLOQUES, 80.0)),
                song(cancion("estrellita", MELODIA, BLOQUES, 76.0)),
            )
            unit(33, "Melodía, bajo y acorde",
                "El acompañamiento «bajo-acorde» en la izquierda bajo la melodía.",
                L(listOf("Tocar bajo en el pulso 1 y acorde en el resto", "Mantener la melodía cantando por encima"),
                    "Primero la izquierda sola hasta que salga sin pensar (es un patrón que se repite). Después juntas, por frases.",
                    "Toca «Cuatro acordes» cambiando el patrón de la izquierda en la segunda mitad (de bloques a bajo-acorde).",
                    null,
                    "Bajo y acorde" to "El patrón «um-pa»: la izquierda toca la fundamental grave en el primer pulso y el acorde (más suave) en los demás. " +
                        "Da movimiento y llena el sonido sin que la mano tenga que saltar mucho.",
                ), 20,
                song(cancion("pop-cuatro", MELODIA, NEGRAS, 76.0)),
                song(cancion("santos", MELODIA, NEGRAS, 92.0)),
            )
            unit(34, "Tu primera canción completa",
                "Una canción entera con melodía y acompañamiento, de principio a fin.",
                L(listOf("Preparar una canción completa tú solo", "Tocarla de principio a fin sin pararte"),
                    "Divide la canción en frases de 4 compases, apréndelas una a una con el ensayo guiado y encadénalas. Cuando la tengas, evalúala a tempo.",
                    "Grábate tocándola (el historial guarda la grabación) y escúchate: ¿se entiende la melodía por encima del acompañamiento?",
                    null,
                    "Cómo prepara una canción un músico" to "1) Escucharla. 2) Leer el cifrado y la forma (qué partes se repiten). 3) Manos separadas. 4) Juntas despacio por frases. " +
                        "5) Encadenar. 6) Subir el tempo poco a poco. Saltarse pasos parece más rápido, pero no lo es.",
                ), 20,
                choose(ItemKind.CANCION, "Canción final del nivel", listOf(
                    cancion("pop-atardecer", MELODIA, BLOQUES, 72.0),
                    cancion("amazing-grace", MELODIA, VALS, 80.0),
                    cancion("aura-lee", MELODIA, BLOQUES, 76.0)), 1),
            )
        }

        // ================================================================== NIVEL 4
        level(4, "Estilos", "Balada, rock, blues y vals: el mismo cifrado, cuatro maneras de tocarlo.", "Semanas 17-22") {
            unit(41, "Balada: arpegios y pedal",
                "La izquierda desgrana el acorde y el pedal une el sonido.",
                L(listOf("Tocar el arpegio de balada (fundamental, quinta, octava)", "Usar el pedal de resonancia y cambiarlo con el acorde"),
                    "Primero la izquierda sola sin pedal. Luego añade el pedal: pisa justo después de tocar el primer bajo de cada acorde y levántalo y vuelve a pisar en el siguiente cambio.",
                    "Toca «Balada del puerto» con la izquierda en bloques y luego en arpegio: compara el carácter.",
                    null,
                    "El arpegio de balada" to "La izquierda toca fundamental, quinta, octava y quinta en corcheas: Do-Sol-Do-Sol. La mano se abre, pero no salta.",
                    "El pedal de resonancia" to "El pedal derecho deja sonar las cuerdas al soltar las teclas. Se cambia con cada acorde: al tocar el bajo nuevo, levantas el pie y lo vuelves a bajar enseguida " +
                        "(«pedal sincopado»). Si no lo cambias, los acordes se mezclan en una mancha. La app evalúa también el pedal.",
                ), 20,
                exercise(drill("balada", "C–Am–F–G en balada", "C | Am | F | G", BALADA, 66.0)),
                song(cancion("pop-balada", MELODIA, BALADA, 66.0)),
            )
            unit(42, "Rock: octavas y síncopa",
                "Octavas en la izquierda y acordes a contratiempo en la derecha.",
                L(listOf("Tocar octavas en la izquierda (dedos 5 y 1)", "Tocar la síncopa del rock: 1, 2-y, 4"),
                    "Cuenta en voz alta «1 y 2 y 3 y 4 y». La derecha toca en «1», en el «y» del 2 y en el 4. Primero solo la derecha con las palmas, luego al piano.",
                    "Toca «Carretera» con el patrón pop de corcheas y luego con el de rock: el mismo cifrado, otra canción.",
                    null,
                    "Octavas" to "La izquierda toca la misma nota en dos alturas: dedo 5 abajo y 1 arriba. Da la fuerza del bajo eléctrico.",
                    "Síncopa" to "Tocar a contratiempo (en el «y») y dejar el pulso sin tocar crea el empuje del rock. El acorde del «2 y» se adelanta al pulso 3: mantenlo hasta el 4.",
                ), 20,
                exercise(drill("rock", "C–F–G–C en rock", "C | F | G | C", ROCK, 84.0)),
                song(cancion("pop-carretera", ACORDES, ROCK, 96.0)),
                song(cancion("pop-carretera", MELODIA, ROCK, 92.0)),
            )
            unit(43, "Blues de 12 compases",
                "La forma del blues, los acordes de séptima y el «boogie» de la izquierda.",
                L(listOf("Tocar la forma de 12 compases de memoria", "Tocar el patrón 5-6 de la izquierda", "Usar acordes de séptima (C7, F7, G7)"),
                    "Aprende la forma: 4 compases de C7, 2 de F7, 2 de C7, G7, F7, C7, G7. Luego el patrón de la izquierda solo, y después juntas.",
                    "Improvisa sobre la forma con la escala de blues de la unidad 54 cuando llegues allí.",
                    null,
                    "La forma" to "C7 C7 C7 C7 | F7 F7 C7 C7 | G7 F7 C7 G7. Doce compases que se repiten: la base de cientos de blues, rock and roll y jazz.",
                    "El patrón 5-6" to "La izquierda toca la fundamental con la quinta y luego con la sexta, alternando: Do-Sol, Do-La, Do-Sol, Do-La. Es el «boogie» que mueve el blues.",
                    "Acordes de séptima" to "Al acorde se le añade una cuarta nota, dos semitonos por debajo de la octava: C7 = Do-Mi-Sol-Si♭. Suena «sucio» y con tensión: el sonido del blues.",
                ), 20,
                exercise(drill("blues", "Blues de 12 compases en Do", "C7 | F7 | C7 | C7 | F7 | F7 | C7 | C7 | G7 | F7 | C7 | G7", BLUES, 80.0, repeat = 1)),
                song(cancion("pop-blues", MELODIA, BLUES, 80.0)),
            )
            unit(44, "Vals y compás de 3/4",
                "Bajo en el primer pulso y acorde en los otros dos.",
                L(listOf("Sentir el compás de 3 pulsos", "Tocar el patrón de vals"),
                    "Cuenta «1, 2, 3» marcando el 1. La izquierda (o el bajo) en el 1; el acorde más suave en el 2 y el 3.",
                    "Toca «Cuatro acordes» en 3/4: cambia cada compás de cuatro pulsos por uno de tres. Suena a otra canción.",
                    null,
                    "El 3/4" to "Compás de tres pulsos: el primero fuerte y los otros dos débiles. Es el compás del vals, de muchas canciones populares y de baladas antiguas.",
                ), 20,
                exercise(drill("vals", "C–G–G–C en vals", "C | G | G | C", VALS, 96.0)),
                song(cancion("pop-vals", MELODIA, VALS, 112.0)),
                song(cancion("amazing-grace", MELODIA, VALS, 84.0, suffix = "-n4")),
            )
        }

        // ================================================================== NIVEL 5
        level(5, "Sonar como un pianista", "Acordes de color, otras tonalidades, improvisación y tocar de oído.", "Semanas 23-28") {
            unit(51, "Acordes de séptima",
                "Cmaj7, Am7, Dm7 y G7: el color del jazz y la canción moderna.",
                L(listOf("Tocar acordes de cuatro notas", "Reconocer el sonido de maj7, m7 y 7", "Tocar la progresión ii–V–I"),
                    "Toca cada acorde despacio, primero en posición fundamental, y escucha su color. Luego la progresión con inversiones (los dedos 1-2-3-5 están escritos).",
                    "Cambia los acordes de «Cuatro acordes» por sus versiones de séptima (Cmaj7, G7, Am7, Fmaj7): la misma canción, más sofisticada.",
                    null,
                    "Tres sabores de séptima" to "maj7 (Do-Mi-Sol-Si): suave, de canción romántica. m7 (Re-Fa-La-Do): cálido. 7 (Sol-Si-Re-Fa): tensión que pide resolver.",
                    "ii–V–I" to "Dm7–G7–Cmaj7: la progresión más importante del jazz. Con la izquierda, para no cargar la mano, se omite la quinta del acorde.",
                ), 20,
                exercise(drill("septimas", "Cmaj7–Am7–Dm7–G7", "Cmaj7 | Am7 | Dm7 | G7", BLOQUES, 66.0)),
                song(cancion("pop-cafe", MELODIA, BLOQUES, 72.0)),
            )
            unit(52, "Sus2 y sus4: tensión y color",
                "Acordes suspendidos para adornar los cambios.",
                L(listOf("Tocar sus2 y sus4", "Usar el sus4 antes de un acorde mayor"),
                    "Toca el ejercicio en negras: cada acorde suspendido resuelve en el mayor del mismo nombre.",
                    "Adorna el final de cualquier canción con Gsus4 → G → C.",
                    null,
                    "Suspendidos" to "En sus4 la nota del medio sube a la cuarta (Do-Fa-Sol); en sus2 baja a la segunda (Do-Re-Sol). No son ni mayores ni menores: suenan abiertos, " +
                        "y el sus4 pide volver al acorde normal. Muy usados en pop y rock.",
                ), 15,
                exercise(drill("sus", "Suspendidos que resuelven", "Csus4 C | Fsus2 F | Gsus4 G | C", NEGRAS, 72.0)),
                song(cancion("pop-atardecer", ACORDES, ARPEGIO, 72.0)),
            )
            unit(53, "Cambiar de tonalidad",
                "Tocar lo mismo en Sol mayor: transportar.",
                L(listOf("Tocar I–V–vi–IV en Sol (G–D–Em–C)", "Entender la armadura", "Transportar una canción"),
                    "Toca primero la progresión en Sol, fijándote en el Fa# del acorde de D. Después la canción completa en la nueva tonalidad.",
                    "Toca «Cuatro acordes» en Fa mayor (F–C–Dm–B♭) buscando tú las posiciones.",
                    null,
                    "Transportar" to "Tocar una canción más aguda o más grave (por ejemplo, para que encaje con tu voz). Si piensas en números (I–V–vi–IV) en vez de nombres, " +
                        "solo tienes que encontrar los mismos grados en la nueva tonalidad.",
                    "La armadura" to "Los sostenidos o bemoles escritos al principio de cada pentagrama se aplican a toda la pieza. Sol mayor lleva un sostenido: todos los Fa son Fa#.",
                ), 20,
                exercise(drill("pop-sol", "I–V–vi–IV en Sol", "C | G | Am | F", NEGRAS, 72.0, transpose = 7, fifths = 1)),
                song(cancion("pop-cuatro", MELODIA, NEGRAS, 76.0, transpose = 7, fifths = 1, suffix = "-sol")),
            )
            unit(54, "Improvisar y tocar de oído",
                "La escala pentatónica y la de blues, y cómo sacar una melodía de oído.",
                L(listOf("Tocar la pentatónica de Do y la escala de blues", "Improvisar frases cortas sobre un acompañamiento", "Sacar una melodía sencilla de oído"),
                    "Toca las dos escalas con la banda hasta que las dedos las encuentren solos. Luego abre el acompañador: tú improvisas con la derecha y la app te sigue.",
                    "Escoge una canción que sepas cantar y búscala en el teclado empezando en Do: canta una nota, búscala, y sigue. Después ponle acordes C, F, G o Am.",
                    LessonAction.ACOMPANADOR,
                    "La pentatónica" to "Cinco notas: Do-Re-Mi-Sol-La. No tiene notas que «choquen», así que casi cualquier combinación suena bien sobre C, F, G y Am. Es la escala de la improvisación.",
                    "La escala de blues" to "Do-Mi♭-Fa-Fa#-Sol-Si♭-Do. Las «notas de blues» (Mi♭, Fa#, Si♭) dan ese sonido quejumbroso. Úsala sobre el blues de 12 compases.",
                    "Cómo improvisar" to "Empieza con muy pocas notas y ritmos sencillos. Haz una pregunta (una frase corta) y contéstala (otra frase parecida que acabe en Do). Deja silencios: respirar también es música.",
                    "Tocar de oído" to "Canta, busca, comprueba. Las melodías se mueven casi siempre por pasos pequeños, y las frases suelen acabar en la nota que da nombre a la tonalidad.",
                ), 20,
                exercise(Piece("pop-pentatonica", "Escala pentatónica de Do", EJ,
                    PieceSource.Pop(PopSpec(BLOQUES, SOLO_MELODIA, "C | Am | F | G | C", melody = "C4q D4q E4q G4q | A4q C5q A4q G4q | E4q D4q C4q D4q | E4q G4q A4q G4q | C5w", tempo = 80.0)),
                    80.0, "Tú la escala, la banda los acordes")),
                exercise(Piece("pop-escala-blues", "Escala de blues en Do", EJ,
                    PieceSource.Pop(PopSpec(BLUES, SOLO_MELODIA, "C7 | C7 | F7 | C7", melody = "C4q Eb4q F4q F#4q | G4q Bb4q C5h | Bb4q G4q F#4q F4q | Eb4q C4q C4h", tempo = 80.0)),
                    80.0, "Tú la escala, la banda el blues")),
                choose(ItemKind.CANCION, "Repertorio final", listOf(
                    cancion("pop-balada", MELODIA, BALADA, 72.0, suffix = "-final"),
                    cancion("pop-blues", MELODIA, BLUES, 92.0, suffix = "-final"),
                    cancion("pop-vals", MELODIA, VALS, 126.0, suffix = "-final"),
                    cancion("pop-cafe", MELODIA, BLOQUES, 80.0, suffix = "-final")), 2,
                    note = "A tempo: es el examen del curso."),
            )
        }
    }
}
