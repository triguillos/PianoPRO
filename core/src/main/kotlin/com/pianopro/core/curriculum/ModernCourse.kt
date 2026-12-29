package com.pianopro.core.curriculum

import com.pianopro.core.ear.EarKind
import com.pianopro.core.ear.EarSpec
import com.pianopro.core.notation.PopSongs
import com.pianopro.core.notation.PopSpec
import com.pianopro.core.notation.PopStyle
import com.pianopro.core.notation.PopStyle.ARPEGIO
import com.pianopro.core.notation.PopStyle.BAJO_ALTERNO
import com.pianopro.core.notation.PopStyle.BALADA
import com.pianopro.core.notation.PopStyle.BLOQUES
import com.pianopro.core.notation.PopStyle.BLUES
import com.pianopro.core.notation.PopStyle.CORCHEAS
import com.pianopro.core.notation.PopStyle.HABANERA
import com.pianopro.core.notation.PopStyle.NEGRAS
import com.pianopro.core.notation.PopStyle.REGGAE
import com.pianopro.core.notation.PopStyle.ROCK
import com.pianopro.core.notation.PopStyle.VALS
import com.pianopro.core.notation.PopTexture
import com.pianopro.core.notation.PopTexture.ACORDES
import com.pianopro.core.notation.PopTexture.MELODIA
import com.pianopro.core.notation.PopTexture.SOLO_MELODIA

/**
 * «Piano moderno»: el camino de las escuelas de música moderna, pensado para adultos con poco tiempo.
 * Se toca con acordes y cifrado americano desde el primer día, con la «banda» de la app, y la teoría llega cuando hace falta.
 *
 * Cinco niveles, 26 unidades (una por semana, 5 sesiones de unos 20 minutos) y un examen al final de cada nivel.
 * Cada unidad: calentamiento técnico, ejercicio de la unidad, oído y ritmo, dos canciones por escalones de tempo (60, 80 y 100 %),
 * una lectura a primera vista (opcional), aplicar lo aprendido a una canción tuya y, si te quedas con ganas, canciones opcionales.
 */
object ModernCourse {
    const val ID = "pop"

    private const val EJ = "Ejercicio de acordes"
    private const val TEC = "Calentamiento técnico"

    /** Ejercicio de acordes sin melodía (la progresión [repeat] veces y un acorde final). */
    private fun drill(id: String, title: String, chords: String, style: PopStyle, tempo: Double, inversions: Boolean = true, repeat: Int = 2,
                      transpose: Int = 0, fifths: Int = 0, note: String? = null) =
        Piece("pop-$id", title, EJ, PieceSource.Pop(PopSpec(style, ACORDES, chords, tempo = tempo, inversions = inversions, repeat = repeat, transpose = transpose, keyFifths = fifths)), tempo, note)

    /** true si la pieza es un ejercicio de este curso (de técnica o de acordes) y no una canción. */
    fun esEjercicio(p: Piece) = p.source is PieceSource.Pop && (p.composer == TEC || p.composer == EJ)

    /** Calentamiento: tú tocas el dibujo (escala, cinco dedos, arpegio) con la derecha y la banda pone los acordes. */
    private fun tec(id: String, title: String, melody: String, chords: String, tempo: Double, fifths: Int = 0, minor: Boolean = false, note: String? = null) =
        Piece("pop-tec-$id", title, TEC,
            PieceSource.Pop(PopSpec(BLOQUES, SOLO_MELODIA, chords, melody = melody, tempo = tempo, keyFifths = fifths, minor = minor)), tempo,
            note ?: "Tú el dibujo con la derecha, la banda los acordes. Sin tensión, igualando las notas.")

    /** Canción del cancionero (tradicional o propia) con la textura y el estilo de la unidad. */
    private fun cancion(songId: String, texture: PopTexture, style: PopStyle, tempo: Double, inversions: Boolean = true, chords: String = "",
                        transpose: Int = 0, fifths: Int? = null, suffix: String = "", note: String? = null,
                        intro: Boolean = false, ending: Boolean = false, lead: Boolean = false): Piece {
        val s = PopSongs.song(songId)
        val what = when {
            lead -> "lee la melodía y el cifrado, y acompaña a tu manera"
            texture == ACORDES -> "tú los acordes, la banda la melodía"
            texture == SOLO_MELODIA -> "tú la melodía, la banda los acordes"
            else -> "melodía y acompañamiento"
        }
        val id = "pop-$songId-${texture.name.lowercase()}-${style.name.lowercase()}$suffix"
        val extra = listOfNotNull(if (intro) "con intro" else null, if (ending) "con final" else null).joinToString(" y ")
        return Piece(id, s.title + (if (transpose != 0) " (otra tonalidad)" else "") + (if (extra.isNotEmpty()) " ($extra)" else ""), s.origin,
            PieceSource.Pop(PopSpec(style, texture, chords, songId, tempo = tempo, inversions = inversions, transpose = transpose,
                keyFifths = fifths ?: s.keyFifths, minor = s.minor, intro = intro, ending = ending, lead = lead, band = !lead)),
            tempo, note ?: "${style.label} · $what")
    }

    private fun oido(id: String, title: String, spec: EarSpec, note: String) =
        Piece("pop-oido-$id", title, "Oído y ritmo", PieceSource.Oido(spec), null, note)

    /** Tu canción del modo diversión en el estilo de la unidad. */
    private fun tuya(style: PopStyle, texture: PopTexture? = null) =
        Piece("pop-tuya-${style.name.lowercase()}" + (texture?.let { "-" + it.name.lowercase() } ?: ""), "Tu canción en ${style.label.lowercase()}", "Modo diversión",
            PieceSource.Pop(PopSpec(style, texture ?: ACORDES)), null,
            "Toca una canción que te guste, o una de la app, en ${style.label.lowercase()}" +
                (texture?.let { " (" + when (it) { ACORDES -> "tú los acordes"; SOLO_MELODIA -> "tú la melodía"; MELODIA -> "tú todo" } + ")" } ?: "") +
                ". Puedes dejarla para otro día: no cierra la unidad siguiente.")

    private fun L(goals: List<String>, practice: String, after: String? = null, action: LessonAction? = null, vararg sections: Pair<String, String>) =
        Lesson(goals, sections.map { LessonSection(it.first, it.second) }, practice, after, action)

    // Ejercicios de oído
    private fun ritmo(vararg figs: String, bars: Int = 1, rounds: Int = 8, pass: Int = 6) = EarSpec(EarKind.RITMO, figs.toList(), rounds, bars, 80.0, pass)
    private fun calidad(vararg q: String, rounds: Int = 10, pass: Int = 8) = EarSpec(EarKind.CALIDAD, q.toList(), rounds, pass = pass)
    private fun grados(vararg d: String, rounds: Int = 10, pass: Int = 8) = EarSpec(EarKind.GRADOS, d.toList(), rounds, pass = pass)
    private fun melodia(notes: String, len: Int, rounds: Int = 8, pass: Int = 6) = EarSpec(EarKind.MELODIA, notes.split(" "), rounds, len, 80.0, pass)

    val course: UnitCourse by lazy {
        val b = UnitBuilder(ID)
        b.build()
        UnitCourse(
            ID, "Piano moderno",
            "Acordes y canciones para adultos con poco tiempo",
            "El método de las escuelas de música moderna: desde el primer día tocas canciones con acordes y cifrado americano, " +
                "como en un cancionero, mientras la app hace de banda. La teoría llega solo cuando hace falta. " +
                "Son 26 unidades, una por semana con cinco sesiones de unos 20 minutos, y un examen al final de cada nivel: unos seis meses. " +
                "Al terminar podrás acompañar canciones, tocar melodía y acordes a la vez, leer un cancionero con melodía y cifrado, " +
                "manejarte en varios estilos (balada, rock, blues, vals, reggae, habanera) e improvisar un poco.",
            "Para adultos que quieren tocar canciones a nivel amateur sin pasar años con las bases.",
            "Melodías tradicionales y clásicas de dominio público y canciones originales de PianoPRO; los acompañamientos los genera la app.",
            dailyMinutes = 20,
            levels = b.levels.toList(),
        )
    }

    private fun UnitBuilder.build() {
        // ================================================================== NIVEL 1
        level(1, "Tus primeros acordes", "Pulso, ritmo y los acordes de Do, Sol, Fa y La menor, mientras la banda toca la melodía.", "Semanas 1-7") {
            unit(11, "El teclado, el pulso y tu primer acorde",
                "Orientarte en el teclado, sentir el pulso y tocar el acorde de Do con las dos manos.",
                L(listOf("Encontrar cualquier Do del teclado sin pensar", "Sentarte y colocar las manos sin tensión", "Tocar el acorde de Do a tiempo, contando 1-2-3-4"),
                    "Primero escucha cada pieza con «Escuchar». Después toca el ejercicio despacio, contando en voz alta «1, 2, 3, 4». " +
                        "Cuando te salga sin pararte, pásalo a la canción: tú tocas el acorde y la app toca la melodía; no te pares aunque falles una nota, " +
                        "lo importante es no perder el pulso. Las canciones se superan en tres escalones: al 60 %, al 80 % y a tempo.",
                    null,
                    null,
                    "El mapa del teclado" to "Las teclas negras van en grupos de dos y de tres. La tecla blanca que queda justo a la izquierda de cada grupo de dos negras es un Do. " +
                        "Desde ahí, las blancas siguen: Do, Re, Mi, Fa, Sol, La, Si, y vuelta a empezar. El Do que queda más o menos frente a ti (frente a la marca del piano) es el «Do central».",
                    "Cómo sentarte" to "Banqueta a una altura en la que los antebrazos queden paralelos al suelo, a una distancia en la que llegues a las teclas con los codos un poco por delante del cuerpo. " +
                        "Hombros sueltos, muñecas a la altura de las teclas y los dedos redondeados, como si sujetaras una pelota pequeña. " +
                        "Las teclas se tocan con el peso del brazo, no apretando: deja caer la mano y suelta.",
                    "Los dedos se numeran" to "Pulgar 1, índice 2, corazón 3, anular 4 y meñique 5, en las dos manos. En la partitura verás estos números encima o debajo de las notas.",
                    "El acorde: tres notas a saltos" to "Un acorde son varias notas que suenan juntas. El más básico tiene tres: una, la siguiente saltándote una tecla blanca y otra más saltándote otra. " +
                        "Do mayor = Do + Mi + Sol. Con la derecha se toca con los dedos 1, 3 y 5. La izquierda toca solo el Do grave, el «bajo», con el dedo 5. " +
                        "En los cancioneros, encima de la letra, ese acorde se escribe «C».",
                    "La partitura, de momento" to "Todavía no tienes que leer las notas una a una: eso llega en el nivel 3. Para empezar bastan tres cosas: la letra que hay encima, que dice " +
                        "el acorde; los números, que dicen el dedo; y la forma de cada nota, que dice cuánto dura. Fíjate también en la altura: cuanto más arriba " +
                        "está escrita una nota, más a la derecha está su tecla.",
                    "El pulso" to "Toda canción tiene un latido regular: el pulso. Aquí los compases son de 4 pulsos. Una redonda dura los cuatro (cuentas «1, 2, 3, 4» con el acorde sonando) " +
                        "y una negra dura uno. Contar en voz alta al principio no es de principiantes: es lo que hacen los músicos profesionales cuando estudian.",
                ), 20,
                warmup(tec("cinco-do", "Cinco dedos en Do", "C4q D4q E4q F4q | G4q F4q E4q D4q | C4q D4q E4q F4q | G4q F4q E4q D4q | C4w", "C | C | C | C | C", 72.0,
                    note = "Pulgar en el Do central y un dedo por tecla: 1-2-3-4-5 y vuelta. Que todas las notas suenen igual de fuertes.")),
                exercise(drill("do-redondas", "Do mayor en redondas", "C | C | C | C", BLOQUES, 60.0, inversions = false, repeat = 1)),
                exercise(drill("do-negras", "Do mayor en negras", "C | C | C | C", NEGRAS, 66.0, inversions = false, repeat = 1)),
                ear(oido("pulso", "Repetir ritmos: redondas, blancas y negras", ritmo("w", "h", "q"),
                    "La app cuenta cuatro, toca un ritmo de un compás y tú lo repites en cualquier tecla (o con el botón).")),
                staged(cancion("martinillo", ACORDES, BLOQUES, 80.0, inversions = false, chords = "C | C | C | C | C | C | C | C",
                    note = "Toda la canción con el acorde de Do: tú llevas el pulso y la banda canta.")),
                staged(cancion("pm-campanas", ACORDES, BLOQUES, 72.0, inversions = false)),
                extra(tec("mas-11", "Subir y bajar en blancas", "C4h D4h | E4h F4h | G4h F4h | E4h D4h | C4w", "C | C | C | C | C", 72.0)),
            )
            unit(12, "Leer el ritmo",
                "Negras, blancas, redondas y silencios: leer el ritmo antes que las notas.",
                L(listOf("Leer y contar negras, blancas, redondas y sus silencios", "Mantener el pulso durante los silencios", "Tocar el acorde siguiendo un ritmo escrito"),
                    "Antes de tocar, da palmas al ritmo del ejercicio contando en voz alta. Después tócalo con el acorde de Do. " +
                        "En los silencios, levanta las manos de verdad, pero sigue contando: el silencio también dura.",
                    null,
                    null,
                    "Figuras y silencios" to "Redonda: 4 pulsos (nota hueca sin plica). Blanca: 2 (hueca con plica). Negra: 1 (rellena con plica). " +
                        "Cada figura tiene su silencio, que dura lo mismo: el de negra parece un rayo, el de blanca un sombrero apoyado en la línea del medio y el de redonda uno colgado.",
                    "El compás" to "Las barras verticales dividen la música en compases. El «4/4» del principio quiere decir 4 pulsos de negra por compás. " +
                        "Cada compás suma exactamente 4: dos blancas, cuatro negras, una blanca y dos negras…",
                    "Contar" to "Cuenta siempre «1, 2, 3, 4» y fíjate en qué número empieza cada nota. Una blanca que empieza en el 3 dura «3, 4». " +
                        "Si dudas, cuenta en voz alta y da palmas: el ritmo se aprende con el cuerpo antes que con los dedos.",
                ), 20,
                warmup(tec("ritmo-do", "Lectura de ritmo en Do", "C4q C4q C4h | E4h E4h | G4q rq G4q rq | C5w | G4h rh | E4q E4q E4h | C4q rq E4q rq | C4w", "C | C | C | C | C | C | C | C", 72.0,
                    note = "Solo notas del acorde de Do: concéntrate en el ritmo y en los silencios.")),
                exercise(drill("do-blancas", "Do mayor en blancas y negras", "C | C | C | C", NEGRAS, 72.0, inversions = false, repeat = 2)),
                ear(oido("ritmo-1", "Repetir ritmos con silencios", ritmo("w", "h", "q", "rq", "rh"), "Ritmos de un compás con silencios: no toques en el silencio, pero no lo acortes.")),
                staged(cancion("pm-pasos", ACORDES, NEGRAS, 80.0, inversions = false, note = "Una canción hecha para leer ritmo: fíjate en los silencios de la melodía.")),
                staged(cancion("martinillo", ACORDES, NEGRAS, 96.0, inversions = false, chords = "C | C | C | C | C | C | C | C")),
                sight(cancion("pv-12", ACORDES, NEGRAS, 80.0, inversions = false)),
                extra(tec("mas-12", "Otro ritmo en Do", "C4h E4q G4q | G4q rq G4q rq | E4q E4q C4h | rh G4h | C4q E4q G4h | G4q rq E4q rq | C4h rh | C4w", "C | C | C | C | C | C | C | C", 72.0, note = "Negras, blancas y silencios en otro orden. Cuenta en voz alta y no te pares en los silencios.")),
            )
            unit(13, "Sol: el segundo acorde",
                "El acorde de Sol y el primer cambio de acorde a tiempo.",
                L(listOf("Tocar el acorde de Sol (G) con las dos manos", "Cambiar de Do a Sol sin perder el pulso", "Leer un cifrado sencillo: C, G", "Distinguir de oído el acorde de reposo (I) del de tensión (V)"),
                    "Practica primero el cambio en silencio: coloca Do, cambia a Sol, vuelve a Do, mirando las teclas. Luego con el ejercicio, muy despacio. " +
                        "El truco de los pianistas: prepara el acorde siguiente durante el último pulso del anterior, para que la mano llegue a tiempo.",
                    null,
                    null,
                    "El acorde de Sol" to "Igual que Do, pero empezando en Sol: Sol + Si + Re. Misma forma de mano, dedos 1-3-5, todo un poco más a la derecha. La izquierda toca el Sol grave con el dedo 5. Se escribe «G».",
                    "Cifrado americano" to "Los acordes se nombran con letras: A = La, B = Si, C = Do, D = Re, E = Mi, F = Fa, G = Sol. Una letra sola es un acorde mayor. " +
                        "Este es el idioma de cualquier cancionero de pop, rock o jazz, y el que verás encima de la partitura en este curso.",
                    "Cambiar a tiempo" to "El cambio de acorde es lo que más cuesta al principio. No se trata de ir rápido, sino de anticipar: mientras suena el último pulso de Do, " +
                        "tus ojos y tu mano ya van hacia Sol. Si llegas tarde, baja el tempo; nunca te pares a esperar a la mano.",
                    "Casa y tensión: los grados I y V" to "Do, Re, Mi, Fa, Sol, La, Si: esas siete notas seguidas forman la escala de Do. Si las numeras, Do es la 1.ª y Sol la 5.ª. Ese número es " +
                        "el grado, y para los acordes se escribe en números romanos: el acorde de Do es el I (primero) y el de Sol, el V (quinto). El I suena a casa, " +
                        "a reposo: la canción puede acabar ahí. El V suena a tensión, como una frase a medias que pide volver al I. Tócalos seguidos, Do, Sol, Do, " +
                        "y quédate un momento en Sol: lo notarás.",
                    "La cadencia del ejercicio de oído" to "Una cadencia es un grupo de acordes que lleva la música de vuelta a casa. En «¿Do o Sol?» suenan primero cuatro acordes, Do, Fa, Sol y Do, " +
                        "solo para que tu oído sepa dónde está la casa. El de Fa lo tocarás en la unidad siguiente: ahora basta con escucharlo. Después suena un " +
                        "acorde suelto. Si te parece que la música ha llegado, es el I (Do); si te parece que tiene que seguir, es el V (Sol).",
                    "Tus canciones" to "Desde esta unidad, cada semana aplicarás lo aprendido a una canción que te guste: impórtala en Diversión (MIDI o MusicXML) " +
                        "y pulsa «Tocarla con acordes». La app saca la melodía y los acordes y te la monta en el estilo de la unidad.",
                ), 20,
                warmup(tec("cinco-sol", "Cinco dedos en Sol", "G4q A4q B4q C5q | D5q C5q B4q A4q | G4q A4q B4q C5q | D5q C5q B4q A4q | G4w", "G | G | G | G | G", 72.0,
                    note = "La mano se traslada: pulgar en Sol. Misma forma que en Do.")),
                exercise(drill("do-sol", "Cambios Do–Sol", "C | C | G | G", BLOQUES, 60.0, inversions = false)),
                exercise(drill("do-sol-negras", "Do–Sol en negras", "C | G | C | G", NEGRAS, 66.0, inversions = false)),
                ear(oido("i-v", "¿Do o Sol?", grados("I", "V"), "Suenan cuatro acordes que te llevan a casa (la cadencia) y luego uno suelto: ¿es el de casa (I, Do) o el de tensión (V, Sol)?")),
                staged(cancion("corderito", ACORDES, BLOQUES, 84.0, inversions = false)),
                staged(cancion("tia-rhody", ACORDES, BLOQUES, 92.0, inversions = false)),
                sight(cancion("bollos", ACORDES, BLOQUES, 88.0, inversions = false)),
                yourSong(tuya(BLOQUES)),
                extras(listOf(cancion("luz-luna-corta", ACORDES, BLOQUES, 88.0, inversions = false))),
                extra(tec("mas-13", "Un ritmo con Do y Sol", "E4q E4q G4h | D4q D4q G4h | E4q G4q E4q G4q | D4h G4h | C4w", "C | G | C | G | C", 72.0, note = "Dos negras y una blanca sobre los acordes de Do y Sol, que pone la banda. La mano no se mueve de la posición de Do.")),
            )
            unit(14, "Fa: tres acordes, mil canciones",
                "El acorde de Fa y los tres acordes principales de una tonalidad: I, IV y V.",
                L(listOf("Tocar Fa (F)", "Entender por qué Do, Fa y Sol van juntos", "Acompañar canciones de tres acordes", "Tocar la escala de Do pasando el pulgar"),
                    "Repasa los tres acordes por separado, luego el ejercicio. En las canciones, mira el cifrado un compás por delante de lo que tocas.",
                    null,
                    null,
                    "El acorde de Fa" to "Fa + La + Do, dedos 1-3-5. La izquierda toca el Fa grave. Se escribe «F».",
                    "La escala de Do" to "Las ocho notas de Do a Do. Con la derecha: 1-2-3 (Do-Re-Mi), el pulgar pasa por debajo hasta Fa y sigue 1-2-3-4-5 hasta el Do de arriba. " +
                        "Al bajar, el dedo 3 cruza por encima del pulgar en Mi. El paso del pulgar debe sonar igual que el resto: sin golpe ni hueco.",
                    "Los tres acordes de la tonalidad" to "Una canción está en la tonalidad de Do mayor cuando usa las notas de la escala de Do y Do es su casa. Ya conoces dos de sus grados, el I (Do) y el V (Sol). Fa es la 4.ª nota de la escala, así que su acorde es el IV. " +
                        "Son los tres principales: con solo I, IV y V se acompañan cientos de canciones populares, de villancicos a rock and roll. " +
                        "El I es «casa» (reposo), el IV se aleja un poco y el V crea tensión que pide volver al I.",
                    "Escuchar la tensión" to "Toca G y quédate ahí: notarás que la música «pide» volver a C. Ese viaje de tensión y reposo es la base de la armonía. Aprender a oírlo te permitirá luego tocar de oído.",
                ), 20,
                warmup(tec("escala-do", "Escala de Do", "C4q D4q E4q F4q | G4q A4q B4q C5q | C5q B4q A4q G4q | F4q E4q D4q C4q | C4w", "C | C | C | C | C", 72.0,
                    note = "Dedos 1-2-3-1-2-3-4-5 al subir y 5-4-3-2-1-3-2-1 al bajar.")),
                exercise(drill("i-iv-v", "Do–Fa–Sol–Do", "C | F | G | C", BLOQUES, 60.0, inversions = false)),
                ear(oido("i-iv-v", "¿Do, Fa o Sol?", grados("I", "IV", "V"), "Después de la cadencia, ¿qué acorde suena: I (Do), IV (Fa) o V (Sol)?")),
                staged(cancion("estrellita", ACORDES, BLOQUES, 76.0, inversions = false)),
                staged(cancion("santos", ACORDES, BLOQUES, 96.0, inversions = false)),
                sight(cancion("patitos", ACORDES, BLOQUES, 92.0, inversions = false)),
                yourSong(tuya(BLOQUES)),
                extras(listOf(cancion("granja", ACORDES, BLOQUES, 100.0, inversions = false), cancion("puente-londres", ACORDES, BLOQUES, 96.0, inversions = false),
                    cancion("pm-cometa", ACORDES, BLOQUES, 88.0, inversions = false))),
                extra(drill("mas-14", "Do–Fa–Do–Sol en negras", "C | F | C | G", NEGRAS, 66.0, inversions = false)),
            )
            unit(15, "La menor: el primer acorde triste",
                "El acorde de La menor y la diferencia entre mayor y menor.",
                L(listOf("Tocar La menor (Am)", "Distinguir de oído un acorde mayor de uno menor", "Acompañar canciones que mezclan mayores y menores", "Reconocer el grado vi (La menor)"),
                    "Toca C y luego Am: solo cambia una nota (el Sol sube a La) y el color cambia por completo. Practica el ejercicio despacio y luego las canciones. " +
                        "En el ejercicio de oído, canta mentalmente: el mayor suena «abierto», el menor «a sombra».",
                    null,
                    null,
                    "El acorde de La menor" to "La + Do + Mi, dedos 1-3-5. Se escribe «Am»: la «m» minúscula quiere decir menor. Es el acorde menor más fácil: todo teclas blancas.",
                    "Mayor y menor" to "La diferencia está en la nota del medio. Un semitono es el paso de una tecla a la de al lado, contando también las negras. La nota que da nombre al acorde se llama fundamental. En un acorde mayor, la nota del medio está 4 semitonos por encima de la fundamental; en uno menor, 3. " +
                        "Do–Mi–Sol es mayor; La–Do–Mi es menor.",
                    "El grado vi" to "La es la 6.ª nota de la escala de Do, así que el acorde de La menor es el sexto grado (vi). Se escribe en minúscula porque es menor: los " +
                        "mayores, como el I, el IV y el V, van en mayúscula. En el examen del nivel tendrás que reconocer los cuatro de oído. El sexto comparte dos " +
                        "notas con el primero, pero suena más triste.",
                    "El relativo menor" to "Am y C comparten dos notas (Do y Mi) y la tonalidad de La menor usa las mismas teclas que la de Do mayor: por eso se llaman relativos. " +
                        "Muchas canciones pasan del uno al otro para dar un toque melancólico.",
                ), 20,
                warmup(tec("cinco-la", "Cinco dedos en La menor", "A3q B3q C4q D4q | E4q D4q C4q B3q | A3q B3q C4q D4q | E4q D4q C4q B3q | A3w", "Am | Am | Am | Am | Am", 72.0, minor = true)),
                exercise(drill("am", "Am–F–C–G", "Am | F | C | G", BLOQUES, 64.0, inversions = false)),
                ear(oido("mayor-menor", "¿Mayor o menor?", calidad("", "m"), "Suena un acorde (primero nota a nota y luego junto): ¿mayor o menor?")),
                staged(cancion("pm-lluvia", ACORDES, BLOQUES, 76.0, inversions = false)),
                staged(cancion("pm-domingo", ACORDES, BLOQUES, 88.0, inversions = false)),
                sight(cancion("pop-atardecer", ACORDES, BLOQUES, 72.0, inversions = false, suffix = "-v")),
                yourSong(tuya(BLOQUES)),
                extra(drill("mas-15", "Am–F–C–G en negras", "Am | F | C | G", NEGRAS, 69.0, inversions = false)),
            )
            unit(16, "Cambiar sin mover la mano: las inversiones",
                "Tocar los acordes en la posición más cercana para enlazarlos sin saltos.",
                L(listOf("Tocar Do, Fa y Sol sin desplazar la mano derecha", "Saber qué es una inversión", "Acompañar en negras con cambios fluidos"),
                    "Mira las posiciones nuevas en la partitura y los dedos indicados. Toca el ejercicio en bloque y luego en negras. " +
                        "Observa que de Do a Fa solo se mueven dos dedos y una nota se queda quieta: esa nota común es tu ancla.",
                    null,
                    null,
                    "Qué es una inversión" to "Un acorde sigue siendo el mismo aunque cambies el orden de sus notas. Do–Mi–Sol, Mi–Sol–Do y Sol–Do–Mi son todos «C». " +
                        "Si la nota más grave no es la que da nombre al acorde, se llama inversión.",
                    "Por qué los pianistas las usan" to "Saltar de posición en posición suena entrecortado y cansa. Los pianistas eligen la inversión más cercana al acorde anterior " +
                        "(lo llaman «conducción de voces»): C (Do-Mi-Sol) → F (Do-Fa-La) → G (Si-Re-Sol). La mano casi no se mueve y el sonido queda unido.",
                    "Dedos" to "En posición fundamental (Do-Mi-Sol, empezando por la nota que da nombre) y en segunda inversión (Sol-Do-Mi, empezando por la última), 1-3-5. En primera inversión (Mi-Sol-Do, empezando por la del medio), 1-2-5, porque el hueco grande queda arriba. Los dedos están escritos en la partitura en cada cambio.",
                ), 20,
                warmup(tec("arpegios-i-iv-v", "Arpegios de Do, Fa y Sol", "C4q E4q G4q E4q | F4q A4q C5q A4q | G4q B4q D5q B4q | C5w", "C | F | G | C", 76.0,
                    note = "Las notas del acorde una a una: así la mano aprende su forma.")),
                exercise(drill("inversiones", "C–F–C–G con inversiones", "C | F | C | G", BLOQUES, 66.0)),
                exercise(drill("inversiones-negras", "Inversiones en negras", "C | F | G | C", NEGRAS, 72.0)),
                ear(oido("melodia-3", "Repetir melodías de tres notas", melodia("C4 D4 E4 F4 G4", 3), "La app toca tres notas empezando en Do; repítelas en el piano (o en las teclas de la pantalla).")),
                staged(cancion("cascabel", ACORDES, NEGRAS, 100.0)),
                staged(cancion("himno-alegria-completo", ACORDES, NEGRAS, 96.0)),
                sight(cancion("juanito", ACORDES, NEGRAS, 96.0)),
                yourSong(tuya(NEGRAS)),
                extras(listOf(cancion("oh-susanna", ACORDES, NEGRAS, 100.0), cancion("yankee-doodle", ACORDES, NEGRAS, 112.0))),
                extra(drill("mas-16", "C–G–F–C con inversiones", "C | G | F | C", NEGRAS, 72.0)),
            )
            unit(19, "Examen del nivel 1",
                "Dos canciones a tempo y una prueba de oído.",
                L(listOf("Demostrar que acompañas canciones con C, F, G y Am sin pararte"),
                    "Elige dos canciones y prepáralas como si fueran para un concierto: de principio a fin, sin pararte, a tempo.",
                    null, null,
                    "Cómo es el examen" to "Como en una escuela de música: repertorio preparado y oído. Para aprobar hay que superar cada parte. " +
                        "Si una no sale, vuelve a la unidad que la trabaja y repítela otro día: no hay prisa.",
                ), 20,
                exam("Repertorio", listOf(
                    cancion("santos", ACORDES, NEGRAS, 100.0, suffix = "-ex"),
                    cancion("oh-susanna", ACORDES, NEGRAS, 100.0, suffix = "-ex"),
                    cancion("cascabel", ACORDES, NEGRAS, 108.0, suffix = "-ex"),
                    cancion("pm-domingo", ACORDES, NEGRAS, 92.0, suffix = "-ex")), 2, "A tempo y sin pararte."),
                // Con los cuatro acordes del nivel: el original lleva un Re mayor, que no se ve hasta la 2.5
                antes(sight(cancion("luz-luna", ACORDES, NEGRAS, 92.0, chords = "C | C G | C G | C | C | C G | C G | C | G | Am | G | G | C | C G | C G | C"))),
                ear(oido("ex1", "Oído: I, IV, V y mayor o menor", grados("I", "IV", "V", "vi"), "Suena la cadencia y un acorde: Do, Fa, Sol o La menor.")),
            )
        }

        // ================================================================== NIVEL 2
        level(2, "La progresión de las mil canciones", "Mi menor y Re menor, las progresiones del pop y el ritmo de corcheas.", "Semanas 8-13") {
            unit(21, "Mi menor y Re menor",
                "Los otros dos acordes menores de Do mayor y cómo se combinan con los mayores.",
                L(listOf("Tocar Em y Dm", "Distinguir de oído mayor y menor con seguridad", "Enlazar mayores y menores con inversiones"),
                    "Compara cada acorde con su vecino: Dm y F comparten dos notas, Em y G también. Luego el ejercicio y las canciones, siempre en bloque y despacio.",
                    null,
                    null,
                    "Los menores de Do mayor" to "Sin tocar ninguna tecla negra, en Do mayor hay tres acordes menores: Dm (Re-Fa-La), Em (Mi-Sol-Si) y Am (La-Do-Mi). " +
                        "El vi ya lo conoces; los otros son el ii (Re menor, la 2.ª nota de la escala) y el iii (Mi menor, la 3.ª). Con los tres mayores (I, IV, V) completan los seis acordes que más se usan en el pop.",
                    "Un signo junto a la clave" to "En «El marinero borracho» verás un signo ♭ al principio de la partitura, junto a la clave. Es la armadura: avisa de que los Si se tocan " +
                        "en la tecla negra de su izquierda. En tus acordes de esta canción no hay ningún Si, así que de momento no cambia nada. Lo verás con calma " +
                        "en la unidad siguiente.",
                    "Los números" to "Los músicos escriben los grados con números romanos: mayúscula para los mayores (I, IV, V) y minúscula para los menores (ii, iii, vi). " +
                        "Así, una canción que va «I–vi–ii–V» suena igual en cualquier tonalidad.",
                ), 20,
                warmup(tec("cinco-re-menor", "Cinco dedos en Re menor", "D4q E4q F4q G4q | A4q G4q F4q E4q | D4q E4q F4q G4q | A4q G4q F4q E4q | D4w", "Dm | Dm | Dm | Dm | Dm", 76.0, minor = true)),
                exercise(drill("menores", "C–Am–Dm–G", "C | Am | Dm | G", BLOQUES, 66.0)),
                exercise(drill("menores-2", "Am–Em–F–G", "Am | Em | F | G", BLOQUES, 66.0)),
                ear(oido("mayor-menor-2", "¿Mayor o menor? (nivel 2)", calidad("", "m", rounds = 12, pass = 10), "Doce acordes, y hay que acertar diez.")),
                staged(cancion("pm-paseo", ACORDES, BLOQUES, 84.0)),
                staged(cancion("marinero", ACORDES, NEGRAS, 104.0)),
                sight(cancion("pm-nubes", ACORDES, BLOQUES, 76.0)),
                yourSong(tuya(BLOQUES)),
                extra(drill("mas-21", "C–Em–F–G en negras", "C | Em | F | G", NEGRAS, 72.0)),
            )
            unit(22, "I–V–vi–IV",
                "La progresión que suena en cientos de éxitos del pop.",
                L(listOf("Tocar C–G–Am–F de memoria", "Reconocer la progresión al escucharla", "Acompañar en negras", "Tocar la escala de Sol", "Entender los sostenidos, los bemoles y la armadura"),
                    "Aprende la progresión de memoria: cuatro acordes, cuatro compases. Después, en negras con la banda. Cuando la tengas, cierra los ojos y tócala sin mirar.",
                    null,
                    null,
                    "La vuelta de cuatro acordes" to "I–V–vi–IV en Do es C–G–Am–F. Combina el reposo (C), la tensión (G), el toque melancólico (Am) y la apertura (F). " +
                        "Funciona igual en cualquier tonalidad, por eso los músicos hablan de números y no de nombres: «uno, cinco, seis menor, cuatro».",
                    "Sostenidos y bemoles" to "Las teclas negras toman el nombre de una blanca vecina. El sostenido (♯, o # en el cifrado) sube la nota un semitono: Fa♯ es la negra a " +
                        "la derecha de Fa. El bemol (♭) la baja un semitono: Si♭ es la negra a la izquierda de Si. La escala de Sol lleva Fa♯ para sonar igual que " +
                        "la de Do pero empezando en Sol.",
                    "La armadura" to "Cuando una pieza usa siempre el mismo sostenido o bemol, se escribe una sola vez, al principio, junto a la clave: es la armadura. Vale para " +
                        "toda la pieza. Un ♯ en el sitio de Fa quiere decir que todos los Fa son Fa♯: es la armadura de Sol mayor. Sin ningún signo, es la de Do " +
                        "mayor.",
                    "Empezar por otro sitio" to "Si empiezas la misma vuelta en Am (vi–IV–I–V: Am–F–C–G) suena más dramática. «La ventana» va así.",
                    "Posiciones cercanas" to "Con inversiones, la derecha casi no se mueve: C (Do-Mi-Sol), G (Si-Re-Sol), Am (Do-Mi-La), F (Do-Fa-La). Fíjate en el Do y el Sol que se repiten.",
                ), 20,
                warmup(tec("escala-sol", "Escala de Sol", "G4q A4q B4q C5q | D5q E5q F#5q G5q | G5q F#5q E5q D5q | C5q B4q A4q G4q | G4w", "G | G | G | G | G", 72.0, fifths = 1,
                    note = "Igual que la de Do, pero con Fa sostenido (la tecla negra entre Fa y Sol).")),
                exercise(drill("pop-negras", "C–G–Am–F en negras", "C | G | Am | F", NEGRAS, 72.0)),
                ear(oido("i-iv-v-vi", "¿Qué grado suena? I, IV, V o vi", grados("I", "IV", "V", "vi"), "Cuatro posibles: Do, Fa, Sol o La menor.")),
                staged(cancion("pop-cuatro", ACORDES, NEGRAS, 84.0)),
                staged(cancion("pm-ventana", ACORDES, NEGRAS, 84.0)),
                sight(cancion("pv-22", ACORDES, NEGRAS, 76.0)),
                yourSong(tuya(NEGRAS)),
                extras(listOf(cancion("korobeiniki", ACORDES, BLOQUES, 100.0, note = "Acordes en bloque · tú los acordes, la banda la melodía. Lleva un acorde nuevo, E (Mi mayor): Mi-Sol♯-Si, con el Sol♯ en la tecla negra."))),
                extra(drill("mas-22", "Am–F–C–G: la misma vuelta, desde La menor", "Am | F | C | G", NEGRAS, 76.0, note = "Los cuatro acordes de la unidad empezando por otro (vi–IV–I–V), como en muchas canciones pop.")),
            )
            unit(23, "La progresión de los 50 y el canon",
                "I–vi–IV–V (C–Am–F–G) y la progresión del Canon de Pachelbel.",
                L(listOf("Tocar I–vi–IV–V de memoria", "Tocar la progresión del Canon", "Leer corcheas en el ritmo de la melodía"),
                    "Primero los arpegios del calentamiento, que te dan la forma de cada acorde. Luego la progresión en negras y las canciones.",
                    null,
                    null,
                    "I–vi–IV–V" to "C–Am–F–G: la progresión de las baladas de los años 50 (y de muchas canciones de después). Sus acordes son los mismos que I–V–vi–IV, en otro orden: el orden cambia el carácter.",
                    "El Canon de Pachelbel" to "Una obra de hacia 1700 cuya progresión (aquí en Do: C–G–Am–Em–F–C–F–G) ha inspirado infinidad de canciones. " +
                        "El bajo salta (Do, Sol, La, Mi, Fa, Do, Fa, Sol) y lo que baja paso a paso es la melodía: Mi, Re, Do, Si, La, Sol, La, Si.",
                    "La corchea" to "Media negra: dos por pulso. Se cuentan «1 y 2 y…». En «Gramola» la banda toca algunas corcheas: escúchalas mientras llevas el pulso.",
                ), 20,
                warmup(tec("arpegios-50", "Arpegios de C, Am, F y G", "C4q E4q G4q E4q | A3q C4q E4q C4q | F4q A4q C5q A4q | G4q B4q D5q B4q | C5w", "C | Am | F | G | C", 76.0)),
                exercise(drill("cincuenta", "C–Am–F–G en negras", "C | Am | F | G", NEGRAS, 76.0)),
                ear(oido("ritmo-corcheas", "Repetir ritmos con corcheas", ritmo("h", "q", "e"), "Aparecen las corcheas: dos por pulso, iguales.")),
                staged(cancion("pm-gramola", ACORDES, NEGRAS, 88.0)),
                staged(cancion("canon", ACORDES, BLOQUES, 72.0)),
                sight(cancion("pm-luces", ACORDES, BLOQUES, 72.0)),
                yourSong(tuya(NEGRAS)),
                extra(drill("mas-23", "La progresión del Canon entera", "C | G | Am | Em | F | C | F | G", NEGRAS, 72.0, repeat = 1)),
            )
            unit(24, "El ritmo pop: corcheas",
                "Tocar el acorde en corcheas, con acento en el pulso.",
                L(listOf("Tocar corcheas regulares", "Acentuar el pulso y aligerar el contratiempo", "Mantener el ritmo en los cambios"),
                    "Cuenta «1 y 2 y 3 y 4 y». Muñeca suelta: el acorde rebota, no se aprieta. Empieza al 60 %; la regularidad importa más que la velocidad.",
                    null,
                    null,
                    "Corcheas en el acompañamiento" to "El ritmo de corcheas constantes en la derecha es el motor de muchas baladas y canciones pop. La izquierda, mientras, toca el bajo en el 1 y en el 3.",
                    "Acento" to "No todas las corcheas suenan igual: las que caen en el pulso (los números) un poco más fuertes, las del «y», que van a contratiempo, más suaves. Así el ritmo respira y no suena a máquina.",
                ), 20,
                warmup(tec("corcheas-do", "Corcheas en cinco dedos", "C4e D4e E4e F4e G4e F4e E4e D4e | C4e D4e E4e F4e G4h | G4e F4e E4e D4e C4e D4e E4e F4e | G4e F4e E4e D4e C4h", "C | C | C | C", 72.0)),
                exercise(drill("corcheas", "C–G–Am–F en corcheas", "C | G | Am | F", CORCHEAS, 66.0)),
                ear(oido("ritmo-2", "Repetir ritmos de dos compases", ritmo("h", "q", "e", "rq", bars = 2), "Dos compases seguidos: cuenta los cuatro de la entrada y escucha el ritmo entero antes de repetirlo.")),
                staged(cancion("pop-cuatro", ACORDES, CORCHEAS, 80.0)),
                staged(cancion("pop-carretera", ACORDES, CORCHEAS, 92.0)),
                sight(cancion("pv-24", ACORDES, CORCHEAS, 80.0)),
                yourSong(tuya(CORCHEAS)),
                extras(listOf(cancion("pm-gramola", ACORDES, CORCHEAS, 88.0), cancion("pm-paseo", ACORDES, CORCHEAS, 84.0))),
                extra(drill("mas-24", "C–Am–F–G en corcheas", "C | Am | F | G", CORCHEAS, 69.0)),
            )
            unit(25, "Repertorio del nivel 2",
                "Canciones para consolidar todo lo del nivel, eligiendo tú el patrón.",
                L(listOf("Acompañar canciones completas sin pararte", "Elegir tú el patrón de acompañamiento", "Tocar la escala de Fa"),
                    "Elige dos canciones. Antes de tocarlas, lee el cifrado entero y señala los cambios más difíciles: practícalos aparte (con «Ensayar» puedes repetir solo esos compases).",
                    null,
                    null,
                    "La escala de Fa" to "Fa-Sol-La-Si♭-Do-Re-Mi-Fa. Lleva un bemol, Si♭, para sonar igual que la de Do. Su armadura es ese ♭ junto a la clave, el mismo que viste " +
                        "en «El marinero borracho».",
                    "El acorde C7" to "«Amazing Grace» lleva un C7: es el acorde de Do con una nota más, Si♭ (Do-Mi-Sol-Si♭). El 7 añade tensión y empuja hacia el acorde siguiente, " +
                        "F. Lo oirás en la unidad 3.5 y lo tocarás a fondo en el blues, en la 4.3.",
                    "Tocar sin pararse" to "En una banda nadie espera al que se equivoca. Si fallas un acorde, salta al siguiente a tiempo. Esta es la habilidad más importante del músico moderno.",
                    "Re mayor y el 3/4" to "«Aura Lee» usa D (Re-Fa#-La): su nota del medio es una tecla negra. «Amazing Grace» va en compás de 3 pulsos: cada acorde en bloque dura tres.",
                ), 20,
                warmup(tec("escala-fa", "Escala de Fa", "F4q G4q A4q Bb4q | C5q D5q E5q F5q | F5q E5q D5q C5q | Bb4q A4q G4q F4q | F4w", "F | F | F | F | F", 72.0, fifths = -1,
                    note = "Con Si bemol. Ojo a la digitación: 1-2-3-4 hasta Si♭ y el pulgar pasa a Do.")),
                choose(ItemKind.CANCION, "Canciones", listOf(
                    cancion("aura-lee", ACORDES, NEGRAS, 76.0),
                    cancion("santos", ACORDES, NEGRAS, 100.0),
                    cancion("juanito", ACORDES, NEGRAS, 96.0),
                    cancion("amazing-grace", ACORDES, BLOQUES, 80.0),
                    cancion("oh-susanna", ACORDES, CORCHEAS, 100.0),
                    cancion("yankee-doodle", ACORDES, CORCHEAS, 112.0)), 2),
                ear(oido("melodia-4", "Repetir melodías de cuatro notas", melodia("C4 D4 E4 F4 G4", 4), "Cuatro notas entre Do y Sol.")),
                sight(cancion("pv-25", ACORDES, NEGRAS, 96.0)),
                yourSong(tuya(CORCHEAS)),
                extra(drill("mas-25", "Am–F–C–G en corcheas", "Am | F | C | G", CORCHEAS, 72.0)),
            )
            unit(29, "Examen del nivel 2",
                "Dos canciones a tempo y una prueba de oído.",
                L(listOf("Acompañar canciones con los seis acordes de Do mayor", "Tocar en corcheas con soltura"),
                    "Prepara las dos canciones de principio a fin, a tempo.",
                    null, null,
                    "Cómo es el examen" to "Repertorio y oído. Si una parte no sale hoy, repásala y vuelve otro día.",
                ), 20,
                exam("Repertorio", listOf(
                    cancion("pop-cuatro", ACORDES, CORCHEAS, 88.0, suffix = "-ex"),
                    cancion("pm-ventana", ACORDES, NEGRAS, 92.0, suffix = "-ex"),
                    cancion("pm-gramola", ACORDES, CORCHEAS, 92.0, suffix = "-ex"),
                    cancion("marinero", ACORDES, CORCHEAS, 108.0, suffix = "-ex")), 2, "A tempo y sin pararte."),
                antes(sight(cancion("pv-29", ACORDES, NEGRAS, 84.0))),
                ear(oido("ex2", "Oído: grados de Do mayor", grados("I", "ii", "IV", "V", "vi"), "Cinco posibles: Do, Re menor, Fa, Sol o La menor.")),
            )
        }

        // ================================================================== NIVEL 3
        level(3, "Melodía y acordes", "Leer la melodía en clave de sol y tocar melodía y acompañamiento a la vez.", "Semanas 14-19") {
            unit(31, "Leer la melodía",
                "Las notas en clave de sol y las figuras: lo justo para leer un cancionero.",
                L(listOf("Leer las notas de Do4 a Do5 en clave de sol", "Leer negras, blancas, redondas, corcheas y silencios", "Tocar la melodía mientras la banda pone los acordes"),
                    "Antes de tocar, di en voz alta los nombres de las notas del primer renglón. Luego toca la melodía sola, despacio, con la banda. Los dedos están escritos en los cambios de posición.",
                    null,
                    null,
                    "El pentagrama" to "Cinco líneas: cuanto más arriba, más aguda la nota. La clave de sol marca que la segunda línea (empezando por abajo) es Sol. " +
                        "El Do central va en una pequeña línea adicional debajo del pentagrama. A partir de ahí: Do (línea adicional), Re (debajo de la 1.ª línea), Mi (1.ª línea), Fa (1.er espacio), Sol (2.ª línea), " +
                        "La (2.º espacio), Si (3.ª línea), Do (3.er espacio), Re (4.ª línea), Mi (4.º espacio) y Fa (5.ª línea). Por debajo del Do central, Si (colgando de su rayita) y La (con dos rayitas).",
                    "Leer por intervalos" to "No hace falta nombrar cada nota: mira si la siguiente sube o baja y cuánto. De línea a espacio vecino es la tecla de al lado (un paso); de línea a línea, saltas una tecla (una tercera).",
                    "Figuras" to "Redonda (4 pulsos), blanca (2), negra (1), corchea (½, con banderita o unida por una barra). " +
                        "El puntillo alarga la nota la mitad de su valor: blanca con puntillo = 3 pulsos; negra con puntillo = 1 y medio.",
                ), 20,
                warmup(tec("lectura-notas", "Lectura: notas de Do a Do", "C4q E4q G4q E4q | D4q F4q A4q F4q | E4q G4q B4q G4q | F4q A4q C5q A4q | G4q B4q D5q B4q | C5w", "C | Dm | Em | F | G | C", 72.0,
                    note = "Terceras: de línea a línea o de espacio a espacio. Lee sin parar, aunque sea despacio.")),
                ear(oido("melodia-4b", "Repetir melodías (Do a Sol)", melodia("C4 D4 E4 F4 G4", 4, rounds = 10, pass = 7), "Diez melodías de cuatro notas.")),
                staged(cancion("himno-alegria", SOLO_MELODIA, BLOQUES, 84.0)),
                staged(cancion("pop-cuatro", SOLO_MELODIA, NEGRAS, 80.0)),
                sight(cancion("pv-31", SOLO_MELODIA, BLOQUES, 88.0)),
                yourSong(tuya(BLOQUES, SOLO_MELODIA)),
                extras(listOf(cancion("martinillo", SOLO_MELODIA, NEGRAS, 96.0), cancion("yankee-doodle", SOLO_MELODIA, NEGRAS, 104.0),
                    cancion("oh-susanna", SOLO_MELODIA, NEGRAS, 96.0))),
                extra(cancion("himno-alegria", SOLO_MELODIA, BLOQUES, 84.0, transpose = 5, fifths = -1, suffix = "-mas-fa", note = "La misma melodía empezando en La en vez de en Mi: eso es transportar. Tú la melodía, la banda los acordes.")),
            )
            unit(32, "Melodía con acorde en bloque",
                "La derecha toca la melodía y la izquierda el acorde entero.",
                L(listOf("Tocar acordes con la izquierda", "Coordinar dos manos que hacen cosas distintas"),
                    "Siempre en este orden: 1) izquierda sola con los cambios de acorde; 2) derecha sola; 3) juntas muy despacio, mirando solo los compases donde cambia el acorde. " +
                        "El ensayo guiado hace exactamente esto por frases.",
                    null,
                    null,
                    "Los acordes en la izquierda" to "Las mismas formas que ya conoces, ahora con la izquierda cerca del Do3 (debajo del Do central). Dedos 5-3-1 en posición fundamental y en primera inversión, y 5-2-1 en segunda (cuando la cuarta queda abajo). " +
                        "La izquierda busca también la inversión más cercana para no saltar.",
                    "La clave de fa" to "La izquierda se escribe en el pentagrama de abajo, con otra clave: sus dos puntos rodean la 4.ª línea, que es Fa. " +
                        "Desde ahí se cuenta igual: Sol (4.º espacio), La (5.ª línea), Si (encima) y Do central (una rayita por arriba); hacia abajo, Mi (3.er espacio), Re (3.ª línea), Do (2.º espacio). " +
                        "Los acordes se leen por su dibujo: tres notas en líneas seguidas, o en espacios seguidos, son un acorde en posición fundamental.",
                    "Equilibrio" to "La melodía es la protagonista: la derecha un poco más fuerte, la izquierda más suave. Es lo primero que nota un oyente.",
                ), 20,
                warmup(tec("escala-do-corcheas", "Escala de Do en corcheas", "C4e D4e E4e F4e G4e A4e B4e C5e | C5e B4e A4e G4e F4e E4e D4e C4e | C4e D4e E4e F4e G4e A4e B4e C5e | C5e B4e A4e G4e F4e E4e D4e C4e | C4w", "C | G | C | G | C", 76.0)),
                ear(oido("grados-5", "Grados: I, ii, IV, V y vi", grados("I", "ii", "IV", "V", "vi"), "Cinco posibles.")),
                staged(cancion("himno-alegria", MELODIA, BLOQUES, 80.0)),
                staged(cancion("estrellita", MELODIA, BLOQUES, 76.0)),
                sight(cancion("pv-32", MELODIA, BLOQUES, 84.0)),
                yourSong(tuya(BLOQUES, MELODIA)),
                extras(listOf(cancion("oh-susanna", MELODIA, BLOQUES, 92.0), cancion("pm-domingo", MELODIA, BLOQUES, 84.0))),
                extra(cancion("martinillo", MELODIA, BLOQUES, 84.0, suffix = "-mas")),
            )
            unit(33, "Los bajos de la izquierda",
                "El bajo alterno (fundamental y quinta) de la música popular, el country y el folk.",
                L(listOf("Tocar fundamental y quinta alternadas con la izquierda", "Mantener el acorde de la derecha en los pulsos débiles", "Saber qué es la quinta de un acorde"),
                    "Primero la izquierda sola: fundamental en el 1, quinta (más grave) en el 3. Luego añade la derecha en el 2 y el 4. Es el «um-pa» de toda la vida.",
                    null,
                    null,
                    "La quinta" to "La quinta de un acorde es su nota de arriba en posición fundamental: Sol en C, Do en F, Re en G. " +
                        "Tocada en el bajo, por debajo de la fundamental, da movimiento sin cambiar de acorde.",
                    "Bajo alterno" to "Fundamental en el pulso 1, quinta en el 3, y el acorde en el 2 y el 4. La izquierda salta un poco: mira la tecla de destino antes de llegar.",
                ), 20,
                exercise(drill("bajo-alterno", "Bajo alterno: C–F–G–C", "C | F | G | C", BAJO_ALTERNO, 80.0)),
                ear(oido("ritmo-puntillo", "Ritmos con puntillo", ritmo("h", "q", "q.", "e", bars = 2), "La negra con puntillo dura un pulso y medio: casi siempre va seguida de una corchea.")),
                staged(cancion("oh-susanna", ACORDES, BAJO_ALTERNO, 100.0)),
                staged(cancion("santos", ACORDES, BAJO_ALTERNO, 100.0)),
                sight(cancion("pv-33", ACORDES, BAJO_ALTERNO, 100.0)),
                yourSong(tuya(BAJO_ALTERNO)),
                extras(listOf(cancion("pm-cometa", MELODIA, BAJO_ALTERNO, 88.0), cancion("yankee-doodle", ACORDES, BAJO_ALTERNO, 112.0))),
                extra(drill("mas-33", "Bajo alterno: C–Am–F–G", "C | Am | F | G", BAJO_ALTERNO, 80.0)),
            )
            unit(34, "Melodía, bajo y acorde",
                "El acompañamiento «bajo-acorde» en la izquierda bajo la melodía.",
                L(listOf("Tocar bajo en el pulso 1 y acorde en el resto", "Mantener la melodía cantando por encima", "Tocar la escala de La menor armónica"),
                    "Primero la izquierda sola hasta que salga sin pensar (es un patrón que se repite). Después juntas, por frases.",
                    null,
                    null,
                    "Bajo y acorde" to "El patrón «um-pa»: la izquierda toca la fundamental grave en el primer pulso y el acorde (más suave) en los demás. " +
                        "Da movimiento y llena el sonido sin que la mano tenga que saltar mucho.",
                    "La menor armónica" to "La escala de La menor con el Sol subido a Sol#. Con esa nota se forma el acorde de Mi mayor (E): Mi-Sol#-Si. Mi es la 5.ª nota de la escala de La menor, así que ese acorde es su V, el de tensión, que también se llama dominante: pide volver a La menor.",
                ), 20,
                warmup(tec("escala-la-armonica", "Escala de La menor armónica", "A3q B3q C4q D4q | E4q F4q G#4q A4q | A4q G#4q F4q E4q | D4q C4q B3q A3q | A3w", "Am | E | E | Am | Am", 72.0, minor = true)),
                ear(oido("melodia-octava", "Repetir melodías (de Do a Do)", melodia("C4 D4 E4 F4 G4 A4 B4 C5", 4), "Ahora con toda la escala de Do.")),
                staged(cancion("pop-cuatro", MELODIA, NEGRAS, 76.0)),
                staged(cancion("santos", MELODIA, NEGRAS, 92.0)),
                sight(cancion("auld-lang-syne", MELODIA, NEGRAS, 80.0)),
                yourSong(tuya(NEGRAS, MELODIA)),
                extras(listOf(cancion("yankee-doodle", MELODIA, NEGRAS, 104.0), cancion("pm-nubes", MELODIA, NEGRAS, 76.0))),
                extra(cancion("corderito", MELODIA, NEGRAS, 88.0, suffix = "-mas")),
            )
            unit(35, "Tu primera canción completa",
                "Una canción entera con melodía y acompañamiento, de principio a fin.",
                L(listOf("Preparar una canción completa tú solo", "Tocarla de principio a fin sin pararte", "Reconocer los acordes de séptima de oído"),
                    "Divide la canción en frases de 4 compases, apréndelas una a una con el ensayo guiado y encadénalas. Cuando la tengas, evalúala a tempo.",
                    null,
                    null,
                    "El acorde de séptima" to "Es un acorde de cuatro notas: al mayor se le añade otra por encima, que está dos semitonos por debajo de la fundamental repetida arriba. " +
                        "G7 es Sol-Si-Re-Fa y C7, Do-Mi-Sol-Si♭. En el cifrado se escribe con un 7. Para reconocerlo de oído, compara: el mayor suena abierto y acabado, " +
                        "el menor más triste, y el de séptima suena lleno y con prisa por ir a otro acorde.",
                    "La escala de Mi menor" to "Mi menor es el relativo de Sol mayor, como La menor lo es de Do: usa sus mismas notas y su misma armadura, con el Fa♯.",
                    "Cómo prepara una canción un músico" to "1) Escucharla. 2) Leer el cifrado y la forma (qué partes se repiten). 3) Manos separadas. 4) Juntas despacio por frases. " +
                        "5) Encadenar. 6) Subir el tempo poco a poco. Saltarse pasos parece más rápido, pero no lo es.",
                ), 20,
                warmup(tec("escala-mi-menor", "Escala de Mi menor", "E4q F#4q G4q A4q | B4q C5q D5q E5q | E5q D5q C5q B4q | A4q G4q F#4q E4q | E4w", "Em | Em | Em | Em | Em", 72.0, fifths = 1, minor = true)),
                ear(oido("mayor-menor-7", "Mayor, menor o séptima", calidad("", "m", "7"), "El de séptima suena con tensión, como si pidiera moverse.")),
                staged(cancion("pm-ventana", MELODIA, NEGRAS, 80.0)),
                choose(ItemKind.CANCION, "Canción final del nivel", listOf(
                    cancion("pop-atardecer", MELODIA, BLOQUES, 72.0),
                    cancion("amazing-grace", MELODIA, VALS, 80.0),
                    cancion("aura-lee", MELODIA, BLOQUES, 76.0),
                    cancion("pm-paseo", MELODIA, NEGRAS, 84.0),
                    cancion("pm-gramola", MELODIA, NEGRAS, 84.0)), 1),
                sight(cancion("pv-35", MELODIA, BLOQUES, 76.0)),
                yourSong(tuya(BLOQUES, MELODIA)),
                extra(cancion("pm-domingo", MELODIA, NEGRAS, 84.0, suffix = "-mas")),
            )
            unit(39, "Examen del nivel 3",
                "Dos canciones completas (melodía y acompañamiento) y una prueba de oído.",
                L(listOf("Tocar canciones completas tú solo", "Leer una melodía nueva con su acompañamiento"),
                    "Prepara las dos canciones de principio a fin, a tempo.",
                    null, null,
                    "Cómo es el examen" to "Repertorio y oído. Ya tocas canciones enteras tú solo: el nivel más importante del curso.",
                ), 20,
                exam("Repertorio", listOf(
                    cancion("pop-cuatro", MELODIA, NEGRAS, 84.0, suffix = "-ex"),
                    cancion("santos", MELODIA, NEGRAS, 100.0, suffix = "-ex"),
                    cancion("oh-susanna", MELODIA, BAJO_ALTERNO, 100.0, suffix = "-ex"),
                    cancion("pm-ventana", MELODIA, NEGRAS, 84.0, suffix = "-ex"),
                    cancion("auld-lang-syne", MELODIA, BLOQUES, 84.0, suffix = "-ex")), 2, "A tempo y sin pararte."),
                antes(sight(cancion("pv-39", MELODIA, NEGRAS, 84.0))),
                ear(oido("ex3", "Oído: mayor, menor o séptima", calidad("", "m", "7"), "Tres posibles.")),
            )
        }

        // ================================================================== NIVEL 4
        level(4, "Estilos", "Balada, rock, blues, vals, reggae y habanera: el mismo cifrado, muchas maneras de tocarlo.", "Semanas 20-25") {
            unit(41, "Balada: arpegios y pedal",
                "La izquierda desgrana el acorde y el pedal une el sonido.",
                L(listOf("Tocar el arpegio de balada (fundamental, quinta, octava)", "Usar el pedal de resonancia y cambiarlo con el acorde"),
                    "Primero la izquierda sola sin pedal. Luego añade el pedal: pisa justo después de tocar el primer bajo de cada acorde y levántalo y vuelve a pisar en el siguiente cambio.",
                    null,
                    null,
                    "El arpegio de balada" to "La octava de una nota es la misma nota, más aguda: de un Do al Do siguiente. La izquierda toca fundamental, quinta, octava y quinta en corcheas: Do-Sol-Do-Sol. La mano se abre, pero no salta.",
                    "El pedal de resonancia" to "El pedal derecho deja sonar las cuerdas al soltar las teclas. Se cambia con cada acorde: al tocar el bajo nuevo, levantas el pie y lo vuelves a bajar enseguida " +
                        "(«pedal sincopado»). Si no lo cambias, los acordes se mezclan en una mancha. La app evalúa también el pedal.",
                ), 20,
                exercise(drill("balada", "C–Am–F–G en balada", "C | Am | F | G", BALADA, 66.0)),
                ear(oido("grados-iii", "Grados: I, iii, IV, V y vi", grados("I", "iii", "IV", "V", "vi"), "Aparece el iii (Mi menor), que se confunde con el I: escucha el bajo.")),
                staged(cancion("pop-balada", MELODIA, BALADA, 66.0)),
                staged(cancion("pm-luces", MELODIA, BALADA, 68.0)),
                sight(cancion("pv-41", MELODIA, BALADA, 72.0)),
                yourSong(tuya(BALADA)),
                extras(listOf(cancion("canon", MELODIA, BALADA, 66.0), cancion("pop-atardecer", MELODIA, BALADA, 70.0))),
                extra(drill("mas-41", "Am–F–C–G en balada", "Am | F | C | G", BALADA, 66.0)),
            )
            unit(42, "Rock: octavas y síncopa",
                "Octavas en la izquierda y acordes a contratiempo en la derecha.",
                L(listOf("Tocar octavas en la izquierda (dedos 5 y 1)", "Tocar la síncopa del rock: 1, 2-y, 4"),
                    "Cuenta en voz alta «1 y 2 y 3 y 4 y». La derecha toca en «1», en el «y» del 2 y en el 4. Primero solo la derecha con las palmas, luego al piano.",
                    null,
                    null,
                    "Octavas" to "La izquierda toca la misma nota en dos alturas: dedo 5 abajo y 1 arriba. Da la fuerza del bajo eléctrico.",
                    "El silencio de corchea" to "Dura medio pulso, como la corchea, y se parece a un 7. En el ejercicio de ritmo aparece en los contratiempos: si cae en el número, no tocas " +
                        "en el pulso y entras en el «y».",
                    "Síncopa" to "Tocar a contratiempo (en el «y») y dejar el pulso sin tocar crea el empuje del rock. El acorde del «2 y» se adelanta al pulso 3: mantenlo hasta el 4.",
                ), 20,
                exercise(drill("rock", "C–F–G–C en rock", "C | F | G | C", ROCK, 84.0)),
                ear(oido("ritmo-sincopa", "Ritmos con síncopa", ritmo("q", "e", "q.", "re", bars = 2), "Notas a contratiempo y silencios de corchea: cuenta «1 y 2 y».")),
                staged(cancion("pop-carretera", ACORDES, ROCK, 96.0)),
                staged(cancion("pm-motor", MELODIA, ROCK, 100.0)),
                sight(cancion("pv-42", MELODIA, ROCK, 92.0)),
                yourSong(tuya(ROCK)),
                extras(listOf(cancion("yankee-doodle", MELODIA, ROCK, 108.0))),
                extra(drill("mas-42", "C–Am–F–G en rock", "C | Am | F | G", ROCK, 84.0)),
            )
            unit(43, "Blues de 12 compases",
                "La forma del blues, los acordes de séptima y el «boogie» de la izquierda.",
                L(listOf("Tocar la forma de 12 compases de memoria", "Tocar el patrón 5-6 de la izquierda", "Usar acordes de séptima (C7, F7, G7)", "Tocar la escala de blues"),
                    "Aprende la forma: C7, F7 y dos compases de C7; dos de F7 y dos de C7; y G7, F7, C7, G7. Luego el patrón de la izquierda solo, y después juntas.",
                    null,
                    null,
                    "La forma" to "C7 F7 C7 C7 | F7 F7 C7 C7 | G7 F7 C7 G7. Doce compases que se repiten: la base de cientos de blues, rock and roll y jazz. " +
                        "El F7 del segundo compás se llama «cambio rápido»; en muchos blues no está y los cuatro primeros son de C7.",
                    "El patrón 5-6" to "La sexta de un acorde es la nota siguiente a la quinta: en C, el La. La izquierda toca la fundamental con la quinta y luego con la sexta, alternando: Do-Sol, Do-La, Do-Sol, Do-La. Es el «boogie» que mueve el blues.",
                    "Acordes de séptima" to "Al acorde se le añade una cuarta nota, dos semitonos por debajo de la octava: C7 = Do-Mi-Sol-Si♭. Suena «sucio» y con tensión: el sonido del blues.",
                    "La escala de blues" to "Do-Mi♭-Fa-Fa#-Sol-Si♭-Do. Las «notas de blues» (Mi♭, Fa#, Si♭) dan ese sonido quejumbroso.",
                ), 20,
                exercise(drill("blues", "Blues de 12 compases en Do", "C7 | F7 | C7 | C7 | F7 | F7 | C7 | C7 | G7 | F7 | C7 | G7", BLUES, 80.0, repeat = 1)),
                warmup(Piece("pop-escala-blues", "Escala de blues en Do", TEC,
                    PieceSource.Pop(PopSpec(BLUES, SOLO_MELODIA, "C7 | C7 | F7 | C7", melody = "C4q Eb4q F4q F#4q | G4q Bb4q C5h | Bb4q G4q F#4q F4q | Eb4q C4q C4h", tempo = 80.0)),
                    80.0, "Tú la escala, la banda el blues")),
                ear(oido("triada-7", "¿Mayor o séptima?", calidad("", "7"), "El de séptima tiene una nota más que «tira» hacia otro acorde.")),
                staged(cancion("pop-blues", MELODIA, BLUES, 80.0)),
                staged(cancion("pm-blues-noche", MELODIA, BLUES, 80.0)),
                sight(cancion("pv-43", MELODIA, BLUES, 96.0)),
                yourSong(tuya(BLUES)),
                extra(drill("mas-43", "Blues de 12 compases, la forma sencilla", "C7 | C7 | C7 | C7 | F7 | F7 | C7 | C7 | G7 | F7 | C7 | C7", BLUES, 84.0, repeat = 1, note = "Sin el cambio a F7 en el segundo compás: cuatro compases seguidos de C7 al empezar.")),
            )
            unit(44, "Vals y compás de 3/4",
                "Bajo en el primer pulso y acorde en los otros dos.",
                L(listOf("Sentir el compás de 3 pulsos", "Tocar el patrón de vals", "Tocar melodías en 3/4 con anacrusa"),
                    "Cuenta «1, 2, 3» marcando el 1. La izquierda (o el bajo) en el 1; el acorde más suave en el 2 y el 3.",
                    null,
                    null,
                    "Los acordes D7 y E7" to "En las canciones opcionales de esta unidad salen dos acordes de séptima nuevos: D7 (Re-Fa♯-La-Do) y E7 (Mi-Sol♯-Si-Re). " +
                        "Los dos crean tensión: D7 lleva a G, y E7, a Am. El E7 lo tocarás también en la habanera de la unidad siguiente.",
                    "El 3/4" to "Compás de tres pulsos: el primero fuerte y los otros dos débiles. Es el compás del vals, de muchas canciones populares y de villancicos como «Noche de paz».",
                    "La anacrusa" to "Muchas canciones empiezan con una o dos notas antes del primer pulso fuerte («Cumpleaños feliz», «Greensleeves»). " +
                        "Aquí el primer compás lleva silencios delante para que veas dónde cae: cuenta el compás entero y entra en su sitio.",
                    "Corchea con puntillo y semicorchea" to "Es el ritmo de las dos primeras notas de «Cumpleaños feliz»: larga y muy corta dentro de un solo pulso. " +
                        "Divide el pulso en cuatro: la primera nota dura tres partes y la segunda, una. Dilo: «cum…ple».",
                ), 20,
                exercise(drill("vals", "C–G–G–C en vals", "C | G | G | C", VALS, 96.0)),
                ear(oido("melodia-5", "Repetir melodías de cinco notas", melodia("C4 D4 E4 F4 G4 A4 B4 C5", 5), "Cinco notas de la escala de Do.")),
                staged(cancion("pop-vals", MELODIA, VALS, 112.0)),
                staged(cancion("noche-paz", MELODIA, VALS, 96.0)),
                sight(cancion("cumpleanos", MELODIA, VALS, 100.0)),
                yourSong(tuya(VALS)),
                extras(listOf(cancion("amazing-grace", MELODIA, VALS, 84.0, suffix = "-n4"), cancion("navidad", MELODIA, VALS, 112.0),
                    cancion("greensleeves", MELODIA, VALS, 96.0), cancion("pm-vals-otono", MELODIA, VALS, 120.0))),
                extra(drill("mas-44", "C–Am–F–G en vals", "C | Am | F | G", VALS, 100.0, note = "La vuelta de cuatro acordes en 3/4: suena a otra canción.")),
            )
            unit(45, "Reggae, habanera, intros y finales",
                "Dos ritmos del mundo y cómo empezar y acabar una canción como un músico.",
                L(listOf("Tocar el «skank» del reggae (acorde en el 2 y el 4)", "Tocar el bajo de habanera", "Añadir una introducción y un final a cualquier canción"),
                    "Cada ritmo, primero con palmas y contando. Luego el ejercicio, y al final la canción. Para la intro y el final, aprende primero los compases nuevos solos.",
                    null,
                    null,
                    "Reggae" to "El acorde no va en el pulso, sino en el 2 y el 4, corto («skank»), mientras el bajo marca el 1 y el 3. Suena relajado justo porque deja huecos.",
                    "Habanera" to "El ritmo que llegó de Cuba a España y a Argentina: negra con puntillo, corchea y dos negras en el bajo. Está en el tango, en la ópera «Carmen» y en mucha música latina.",
                    "Intros y finales" to "Una intro sencilla: los dos últimos acordes de la canción, que llevan de vuelta al principio. Un final con oficio: después del último acorde, IV–V–I " +
                        "(en Do: F–G7–C) y el acorde final largo. Funciona en casi cualquier canción.",
                ), 20,
                exercise(drill("reggae", "C–F–G–C en reggae", "C | F | G | C", REGGAE, 80.0)),
                exercise(drill("habanera", "Am–E7 en habanera", "Am | Am | E7 | Am", HABANERA, 80.0)),
                ear(oido("ritmo-latino", "Ritmos a contratiempo", ritmo("q", "e", "q.", "re", "rq", bars = 2), "Ritmos sincopados de dos compases.")),
                staged(cancion("pm-isla", ACORDES, REGGAE, 80.0)),
                staged(cancion("pm-habanera", MELODIA, HABANERA, 84.0)),
                song(cancion("pop-cuatro", MELODIA, NEGRAS, 80.0, suffix = "-intro", intro = true, ending = true,
                    note = "Dos compases de introducción y un final IV–V–I: la canción de siempre, con presentación y despedida.")),
                sight(cancion("pv-45", MELODIA, REGGAE, 96.0)),
                yourSong(tuya(REGGAE)),
                extras(listOf(cancion("pm-isla", MELODIA, REGGAE, 80.0), cancion("korobeiniki", MELODIA, HABANERA, 100.0))),
                extra(drill("mas-45", "C–Am–F–G en reggae", "C | Am | F | G", REGGAE, 80.0)),
            )
            unit(49, "Examen del nivel 4",
                "Dos canciones en estilos distintos y una prueba de oído.",
                L(listOf("Tocar en varios estilos con soltura"),
                    "Elige dos canciones de estilos diferentes. Prepáralas a tempo y con el pedal bien cambiado en la balada.",
                    null, null,
                    "Cómo es el examen" to "Repertorio en dos estilos y oído.",
                ), 20,
                exam("Repertorio en dos estilos", listOf(
                    cancion("pop-balada", MELODIA, BALADA, 70.0, suffix = "-ex"),
                    cancion("pm-motor", MELODIA, ROCK, 104.0, suffix = "-ex"),
                    cancion("pop-blues", MELODIA, BLUES, 88.0, suffix = "-ex"),
                    cancion("noche-paz", MELODIA, VALS, 100.0, suffix = "-ex"),
                    cancion("pm-habanera", MELODIA, HABANERA, 88.0, suffix = "-ex")), 2, "A tempo y sin pararte."),
                antes(sight(cancion("pv-49", MELODIA, BALADA, 76.0))),
                ear(oido("ex4", "Oído: grados de Do mayor", grados("I", "ii", "iii", "IV", "V", "vi"), "Los seis acordes de Do mayor.")),
            )
        }

        // ================================================================== NIVEL 5
        level(5, "Sonar como un pianista", "Acordes de color, el ii–V–I, otras tonalidades, leer un cancionero e improvisar.", "Semanas 26-31") {
            unit(51, "Acordes de séptima y suspendidos",
                "Cmaj7, Am7, Dm7, G7, sus2 y sus4: el color del jazz y la canción moderna.",
                L(listOf("Tocar acordes de cuatro notas", "Reconocer el sonido de maj7, m7 y 7", "Usar el sus4 antes de un acorde mayor"),
                    "Toca cada acorde despacio, primero en posición fundamental, y escucha su color. Luego los ejercicios con inversiones (los dedos 1-2-3-5 están escritos).",
                    null,
                    null,
                    "Tres sabores de séptima" to "maj7 (Do-Mi-Sol-Si): suave, de canción romántica. m7 (Re-Fa-La-Do): cálido. 7 (Sol-Si-Re-Fa): tensión que pide resolver.",
                    "Suspendidos" to "En sus4 la nota del medio sube a la cuarta (Do-Fa-Sol); en sus2 baja a la segunda (Do-Re-Sol). No son ni mayores ni menores: suenan abiertos, " +
                        "y el sus4 pide volver al acorde normal. Muy usados en pop y rock.",
                ), 20,
                warmup(tec("arpegios-7", "Arpegios de séptima", "C4q E4q G4q B4q | D4q F4q A4q C5q | E4q G4q B4q D5q | G4q B4q D5q F5q | C5w", "Cmaj7 | Dm7 | Em7 | G7 | Cmaj7", 72.0)),
                exercise(drill("septimas", "Cmaj7–Am7–Dm7–G7", "Cmaj7 | Am7 | Dm7 | G7", BLOQUES, 66.0)),
                exercise(drill("sus", "Suspendidos que resuelven", "Csus4 C | Fsus2 F | Gsus4 G | C", NEGRAS, 72.0)),
                ear(oido("septimas", "¿maj7, m7 o 7?", calidad("maj7", "m7", "7"), "Tres colores de séptima.")),
                staged(cancion("pop-cafe", MELODIA, BLOQUES, 72.0)),
                staged(cancion("pm-bossa", MELODIA, BLOQUES, 84.0)),
                sight(cancion("pv-51", ACORDES, ARPEGIO, 72.0)),
                yourSong(tuya(ARPEGIO)),
                extra(drill("mas-51", "Cmaj7–G7–Am7–Fmaj7", "Cmaj7 | G7 | Am7 | Fmaj7", NEGRAS, 69.0, note = "Los acordes de «Cuatro acordes» en su versión de séptima.")),
            )
            unit(52, "ii–V–I",
                "La progresión más importante del jazz, en tres tonalidades.",
                L(listOf("Tocar ii–V–I en Do, Fa y Sol", "Reconocer la progresión de oído", "Tocar una canción de jazz sencilla"),
                    "El ejercicio pasa por tres tonalidades: fíjate en que la forma de la mano es la misma, solo cambia el sitio. Después la canción.",
                    null,
                    null,
                    "ii–V–I" to "Dm7–G7–Cmaj7: el acorde de Re menor prepara al de Sol, que resuelve en Do. Es la «frase hecha» del jazz, del bolero y de muchas canciones.",
                    "Los grados con séptima" to "Cuando el acorde lleva séptima, se añade a su número: ii7 es Dm7, V7 es G7 e Imaj7 es Cmaj7. En el ejercicio de oído, el ii7 suena a salida, " +
                        "el V7 a tensión y el Imaj7 a llegada suave.",
                    "Los acordes de Fa y de Sol" to "El ejercicio repite la frase en otras dos tonalidades. En Fa: Gm7 (Sol-Si♭-Re-Fa), C7 (Do-Mi-Sol-Si♭) y Fmaj7 (Fa-La-Do-Mi). En Sol: Am7 " +
                        "(La-Do-Mi-Sol), D7 (Re-Fa♯-La-Do) y Gmaj7 (Sol-Si-Re-Fa♯).",
                    "Conducción de voces" to "Con inversiones, de Dm7 a G7 solo bajan dos notas (La a Sol y Do a Si) y de G7 a Cmaj7 otras dos (Fa a Mi y Re a Do); las demás se quedan. La mano apenas se mueve: así suenan los pianistas de jazz.",
                    "Dominantes secundarias" to "El A7 (La-Do#-Mi-Sol) de «Noche de jazz» es el V7 de Re menor: prepara el siguiente Dm7. Un acorde de séptima puede «apuntar» a cualquier otro.",
                ), 20,
                exercise(drill("ii-v-i", "ii–V–I en Do, Fa y Sol", "Dm7 | G7 | Cmaj7 | Cmaj7 | Gm7 | C7 | Fmaj7 | Fmaj7 | Am7 | D7 | Gmaj7 | Gmaj7", BLOQUES, 72.0, repeat = 1)),
                ear(oido("ii-v-i", "¿ii, V o I?", grados("ii7", "V7", "Imaj7"), "Re menor 7, Sol 7 o Do maj7.")),
                staged(cancion("pm-jazz-noche", MELODIA, BLOQUES, 88.0)),
                staged(cancion("pm-bossa", ACORDES, ARPEGIO, 84.0)),
                sight(cancion("pv-52", MELODIA, NEGRAS, 76.0)),
                yourSong(tuya(ARPEGIO, MELODIA)),
                extra(drill("mas-52", "ii–V–I en Do, en negras", "Dm7 | G7 | Cmaj7 | Cmaj7", NEGRAS, 76.0)),
            )
            unit(53, "Otras tonalidades",
                "Tocar en Sol, Fa y Re mayor: la armadura y el transporte.",
                L(listOf("Tocar I–V–vi–IV en Sol (G–D–Em–C)", "Entender la armadura", "Tocar canciones en Sol, Fa y Re"),
                    "Toca primero la progresión en Sol, fijándote en el Fa# del acorde de D. Después las canciones, una en cada tonalidad.",
                    null,
                    null,
                    "Transportar" to "Tocar una canción más aguda o más grave (por ejemplo, para que encaje con tu voz). Si piensas en números (I–V–vi–IV) en vez de nombres, " +
                        "solo tienes que encontrar los mismos grados en la nueva tonalidad.",
                    "Acordes nuevos" to "En estas canciones salen tres acordes con teclas negras: B♭ (Si♭-Re-Fa), el IV de Fa mayor; A (La-Do♯-Mi), el V de Re mayor; y Bm (Si-Re-Fa♯), " +
                        "el vi de Re mayor.",
                    "La armadura" to "Ya la conoces de la unidad 2.2: los sostenidos o bemoles escritos al principio de cada pentagrama valen para toda la pieza. Sol mayor lleva un sostenido (Fa#), " +
                        "Re mayor dos (Fa# y Do#) y Fa mayor un bemol (Si♭).",
                ), 20,
                warmup(tec("escala-re", "Escala de Re", "D4q E4q F#4q G4q | A4q B4q C#5q D5q | D5q C#5q B4q A4q | G4q F#4q E4q D4q | D4w", "D | D | D | D | D", 72.0, fifths = 2)),
                exercise(drill("pop-sol", "I–V–vi–IV en Sol", "C | G | Am | F", NEGRAS, 72.0, transpose = 7, fifths = 1)),
                ear(oido("sus", "¿Mayor, menor o sus4?", calidad("", "m", "sus4"), "El sus4 no es ni alegre ni triste: suena «en el aire».")),
                staged(cancion("pm-sol-tarde", MELODIA, NEGRAS, 84.0)),
                staged(cancion("pm-brisa", MELODIA, NEGRAS, 84.0)),
                song(cancion("pop-cuatro", MELODIA, NEGRAS, 76.0, transpose = 7, fifths = 1, suffix = "-sol")),
                sight(cancion("pm-camino", MELODIA, BLOQUES, 84.0)),
                yourSong(tuya(NEGRAS, MELODIA)),
                extras(listOf(cancion("minueto-sol", SOLO_MELODIA, BLOQUES, 96.0), cancion("minueto-sol", MELODIA, VALS, 92.0))),
                extra(drill("mas-53", "I–V–vi–IV en Fa", "C | G | Am | F", NEGRAS, 72.0, transpose = 5, fifths = -1, note = "La progresión de «Cuatro acordes» en Fa mayor: F–C–Dm–B♭.")),
            )
            unit(54, "Leer un cancionero: melodía y cifrado",
                "Tocar desde un «lead sheet»: la melodía escrita y los acordes en cifrado, y el acompañamiento lo pones tú.",
                L(listOf("Tocar la melodía escrita y acompañar con la izquierda leyendo solo el cifrado", "Elegir el patrón de acompañamiento que pide cada canción"),
                    "Lee primero la melodía sola. Después decide el patrón de la izquierda (bloques, bajo-acorde, bajo alterno, arpegio…) y practica solo la izquierda leyendo el cifrado. " +
                        "Por último, juntas. La app evalúa la melodía y no tiene en cuenta lo que toques por debajo de ella: el acompañamiento es tuyo.",
                    null,
                    null,
                    "El lead sheet" to "Así vienen las canciones en los cancioneros profesionales («Real Book») y en muchas webs: una sola línea de melodía con los acordes encima. " +
                        "El pianista decide el acompañamiento. Es la habilidad que te permitirá tocar casi cualquier canción.",
                    "Cómo elegir el patrón" to "Canción tranquila: bloques o arpegio con pedal. Canción alegre: bajo-acorde o bajo alterno. En 3/4: vals. Si dudas, empieza en bloques y añade movimiento poco a poco.",
                ), 20,
                ear(oido("melodia-5b", "Repetir melodías de cinco notas (2)", melodia("C4 D4 E4 F4 G4 A4 B4 C5", 5, rounds = 10, pass = 7), "Diez melodías.")),
                staged(cancion("pm-domingo", MELODIA, BLOQUES, 84.0, suffix = "-lead", lead = true)),
                choose(ItemKind.CANCION, "Canciones desde el cifrado", listOf(
                    cancion("oh-susanna", MELODIA, BLOQUES, 96.0, suffix = "-lead", lead = true),
                    cancion("auld-lang-syne", MELODIA, BLOQUES, 80.0, suffix = "-lead", lead = true),
                    cancion("greensleeves", MELODIA, VALS, 92.0, suffix = "-lead", lead = true),
                    cancion("aura-lee", MELODIA, BLOQUES, 76.0, suffix = "-lead", lead = true)), 2),
                sight(cancion("pv-54", MELODIA, BLOQUES, 88.0, lead = true)),
                yourSong(tuya(BLOQUES, SOLO_MELODIA)),
                extra(cancion("santos", MELODIA, BLOQUES, 88.0, suffix = "-mas-lead", lead = true)),
            )
            unit(55, "Improvisar y tocar de oído",
                "La escala pentatónica y la de blues, y cómo sacar una melodía de oído.",
                L(listOf("Tocar la pentatónica de Do y la de La menor", "Improvisar frases cortas sobre un acompañamiento", "Sacar una melodía sencilla de oído"),
                    "Toca las escalas con la banda hasta que los dedos las encuentren solos. Luego abre el acompañador: tú improvisas con la derecha y la app te sigue.",
                    null,
                    LessonAction.ACOMPANADOR,
                    "La pentatónica" to "Cinco notas: Do-Re-Mi-Sol-La. No tiene notas que «choquen», así que casi cualquier combinación suena bien sobre C, F, G y Am. Es la escala de la improvisación.",
                    "La pentatónica menor" to "Las mismas cinco notas empezando en La: La-Do-Re-Mi-Sol. Sobre Am suena a rock y a blues.",
                    "Cómo improvisar" to "Empieza con muy pocas notas y ritmos sencillos. Haz una pregunta (una frase corta) y contéstala (otra frase parecida que acabe en Do). Deja silencios: respirar también es música.",
                    "Tocar de oído" to "Canta, busca, comprueba. Las melodías se mueven casi siempre por pasos pequeños, y las frases suelen acabar en la nota que da nombre a la tonalidad.",
                ), 20,
                warmup(Piece("pop-pentatonica", "Escala pentatónica de Do", TEC,
                    PieceSource.Pop(PopSpec(BLOQUES, SOLO_MELODIA, "C | Am | F | G | C", melody = "C4q D4q E4q G4q | A4q C5q A4q G4q | E4q D4q C4q D4q | E4q G4q A4q G4q | C5w", tempo = 80.0)),
                    80.0, "Tú la escala, la banda los acordes")),
                warmup(tec("pentatonica-la", "Pentatónica de La menor", "A3q C4q D4q E4q | G4q A4q G4q E4q | D4q C4q A3q C4q | D4q E4q G4q E4q | A4w", "Am | Am | Dm | Em | Am", 84.0, minor = true)),
                ear(oido("grados-todos", "Los seis grados de Do mayor", grados("I", "ii", "iii", "IV", "V", "vi", rounds = 12, pass = 9), "Doce preguntas.")),
                staged(cancion("korobeiniki", MELODIA, NEGRAS, 108.0)),
                sight(cancion("pv-55", SOLO_MELODIA, VALS, 96.0)),
                yourSong(tuya(BALADA, MELODIA)),
                extra(tec("mas-55", "Pentatónica de Do en corcheas", "C4e D4e E4e G4e A4e G4e E4e D4e | C4e D4e E4e G4e A4q G4q | C5e A4e G4e E4e D4e E4e G4e A4e | G4e E4e D4e C4e D4q E4q | C4w", "C | Am | F | G | C", 72.0)),
            )
            unit(59, "Examen final",
                "Dos canciones a tempo y una prueba de oído.",
                L(listOf("Demostrar todo lo del curso: estilos, melodía y acordes, lectura y oído"),
                    "Elige dos canciones del repertorio final y prepáralas como para tocarlas en público.",
                    "Después del examen: sigue con tus canciones en Diversión y con el botón «Tocarla con acordes». Ya tienes las herramientas.",
                    null,
                    "Cómo es el examen" to "Repertorio a tempo y oído. Al aprobarlo terminas el curso.",
                ), 20,
                exam("Repertorio final", listOf(
                    cancion("pop-balada", MELODIA, BALADA, 72.0, suffix = "-final"),
                    cancion("pop-blues", MELODIA, BLUES, 92.0, suffix = "-final"),
                    cancion("pop-vals", MELODIA, VALS, 126.0, suffix = "-final"),
                    cancion("pop-cafe", MELODIA, BLOQUES, 80.0, suffix = "-final"),
                    cancion("pm-jazz-noche", MELODIA, BLOQUES, 92.0, suffix = "-final"),
                    cancion("greensleeves", MELODIA, VALS, 100.0, suffix = "-final")), 2,
                    note = "A tempo: es el examen del curso."),
                antes(sight(cancion("pv-59", MELODIA, BLOQUES, 84.0, lead = true))),
                ear(oido("final", "Oído: los acordes de séptima", calidad("", "m", "7", "maj7", "m7"), "Cinco tipos de acorde.")),
            )
        }
    }
}
