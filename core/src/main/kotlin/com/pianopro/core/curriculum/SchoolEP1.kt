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
import com.pianopro.core.technique.TechniqueHands.MJ as TMJ
import com.pianopro.core.technique.TechniqueType.ARPEGIO
import com.pianopro.core.technique.TechniqueType.ARPEGIO_7
import com.pianopro.core.technique.TechniqueType.CROMATICA
import com.pianopro.core.technique.TechniqueType.ESCALA
import com.pianopro.core.technique.TechniqueType.ESCALA_CONTRARIA
import com.pianopro.core.technique.TechniqueType.ESCALA_OCTAVAS

/**
 * Escuela PianoPRO · 1.º de Enseñanzas Profesionales (grado medio).
 * Una hora de estudio diario. Todas las escalas mayores y menores en cuatro octavas, movimiento contrario, primeras octavas;
 * estudios de Czerny (Op. 299), Cramer y Farrenc; Sinfonías de Bach; la Sonata facile de Mozart y Beethoven; Field, Chopin, Schubert,
 * Schumann y Grieg; Scarlatti y Granados; Debussy y Satie.
 */
object SchoolEP1 {
    const val ID = "ep1"
    private val k = SchoolKit(ID, "1.º de Enseñanzas Profesionales")
    private const val MIN = 60
    private const val BACH = "J. S. Bach"

    val course: UnitCourse by lazy {
        val b = UnitBuilder(ID)
        b.build()
        UnitCourse(
            ID, "Escuela PianoPRO · 1.º de Enseñanzas Profesionales",
            "Primer curso de grado medio: las Sinfonías de Bach, la sonata clásica y el nocturno",
            "El primer curso de las Enseñanzas Profesionales, con una hora de estudio al día, como en el conservatorio. Tres trimestres de tres unidades " +
                "(unas tres semanas cada una) y un examen al final de cada trimestre. Cada unidad: la clase, técnica (todas las escalas mayores y menores " +
                "en cuatro octavas, movimiento contrario, arpegios, séptima de dominante, cromática y las primeras octavas), lecturas y primera vista, " +
                "oído, un estudio y dos o tres obras de estilos distintos. Repertorio: Czerny (Op. 299), Cramer y Farrenc; Sinfonías y Suite francesa de Bach; " +
                "la Sonata facile de Mozart y la Op. 49 n.º 1 de Beethoven; un nocturno de Field, mazurcas y preludios de Chopin, Schubert, Schumann y Grieg; " +
                "sonatas de Scarlatti y un vals de Granados; Debussy y Satie.",
            "Para quien ha superado 4.º de Enseñanzas Básicas (o la prueba de acceso) y puede estudiar una hora al día.",
            "Lecturas originales de PianoPRO; partituras de Mutopia (dominio público, con PDF) y transcripciones del conjunto PDMX (CC0 / dominio público).",
            dailyMinutes = MIN,
            levels = b.levels.toList(),
        )
    }

    private fun UnitBuilder.build() = with(k) {
        fun pd(file: String, title: String, composer: String, tempo: Double, note: String? = null) = rep(file, title, composer, "$composer $title", tempo, note)
        fun sinf(id: Int, n: Int, key: String, tempo: Double, note: String? = null) = mut(id, "Sinfonía (invención a tres voces) n.º $n en $key, BWV ${786 + n}", BACH, tempo, note)
        // Estudios
        val cz8 = rep("czerny-299-08", "Estudio Op. 299 n.º 8", "C. Czerny (Escuela de la velocidad, Op. 299)", "Czerny Op.299", 100.0,
            "C. Czerny: escalas largas en la derecha sobre un bajo de acordes. Igualdad absoluta, sin acentos en los pasos del pulgar.")
        val cz10 = rep("czerny-299-10", "Estudio Op. 299 n.º 10", "C. Czerny (Escuela de la velocidad, Op. 299)", "Czerny Op.299", 50.0,
            "C. Czerny: en 6/8, la izquierda en movimiento continuo. Que la derecha cante por encima.")
        val cz5 = rep("czerny-299-05", "Estudio Op. 299 n.º 5", "C. Czerny (Escuela de la velocidad, Op. 299)", "Czerny Op.299", 88.0,
            "C. Czerny: figuraciones repartidas entre las manos.")
        val cz7 = rep("czerny-299-07", "Estudio Op. 299 n.º 7", "C. Czerny (Escuela de la velocidad, Op. 299)", "Czerny Op.299", 88.0,
            "C. Czerny: la izquierda en semicorcheas continuas bajo una melodía de la derecha.")
        val cz9 = rep("czerny-299-09", "Estudio Op. 299 n.º 9", "C. Czerny (Escuela de la velocidad, Op. 299)", "Czerny Op.299", 112.0,
            "C. Czerny: escalas y arpegios en las dos manos: un resumen de todo el Op. 299 trabajado.")
        val cramer16 = pd("cramer-16", "Estudio n.º 16 (de los 84 estudios)", "J. B. Cramer", 104.0,
            "J. B. Cramer: sus estudios eran los favoritos de Beethoven para sus alumnos. Legato, independencia de dedos y una línea musical clara.")
        val cramer21 = pd("cramer-21", "Estudio n.º 21 (de los 84 estudios)", "J. B. Cramer", 82.0,
            "J. B. Cramer: figuración continua en 6/8 en la derecha; la melodía está escondida en las notas fuertes.")
        val czerny335 = pd("czerny-335", "Estudio del Op. 335 (Escuela del legato y del staccato)", "C. Czerny", 183.0,
            "C. Czerny: articulación. Cada nota ligada o picada tal como está escrita, sin mezclar.")
        val farrenc = pd("farrenc-50-02", "Estudio Op. 50 n.º 2 en La menor", "L. Farrenc", 120.0,
            "Louise Farrenc (1804-1875), pianista y catedrática del Conservatorio de París. Sus 25 estudios Op. 50 son música de verdad, no solo ejercicio.")
        // Barroco
        val s1 = sinf(142, 1, "Do mayor", 70.0, "J. S. Bach: tres voces. La del medio es la más difícil de oír: estúdiala sola y cántala.")
        val s2 = sinf(140, 2, "Do menor", 120.0, "J. S. Bach: en 12/8, una melodía que se pasa entre las voces. Cada entrada del tema tiene que oírse.")
        val s6 = sinf(173, 6, "Mi mayor", 130.0, "J. S. Bach: en 9/8, dulce y fluida, casi una pastoral.")
        val inv15 = mut(68, "Invención a dos voces n.º 15 en Si menor, BWV 786", BACH, 105.0)
        val inv2 = mut(58, "Invención a dos voces n.º 2 en Do menor, BWV 773", BACH, 64.0)
        val inv10 = mut(62, "Invención a dos voces n.º 10 en Sol mayor, BWV 781", BACH, 172.0)
        val alemanda = pd("bach-francesa-1-allemande", "Suite francesa n.º 1, BWV 812: Allemande", BACH, 58.0,
            "J. S. Bach: la alemanda es una danza tranquila en 4/4 que abre las suites. Semicorcheas fluidas y voces que dialogan.")
        val courante = pd("bach-francesa-1-courante", "Suite francesa n.º 1, BWV 812: Courante", BACH, 120.0)
        val sarabanda = pd("bach-francesa-3-sarabanda", "Suite francesa n.º 3, BWV 814: Sarabande", BACH, 62.0,
            "J. S. Bach: la zarabanda es lenta, en 3/4, con el apoyo en el segundo tiempo. Ornamentos expresivos, nunca mecánicos.")
        // Clásico
        val k545i = mut(998, "Sonata en Do mayor, KV 545 «facile» (I. Allegro)", "W. A. Mozart", 126.0, "W. A. Mozart: la sonata más famosa para estudiantes, y una de las más difíciles de tocar bien: transparencia absoluta.")
        val k545ii = mut(1007, "Sonata en Do mayor, KV 545 (II. Andante)", "W. A. Mozart", 60.0, "W. A. Mozart: una melodía cantabile sobre un bajo Alberti que debe sonar como un murmullo.")
        val k545iii = mut(1027, "Sonata en Do mayor, KV 545 (III. Rondó)", "W. A. Mozart", 108.0, "W. A. Mozart: un rondó breve y alegre.")
        val op49i = mut(912, "Sonata Op. 49 n.º 1 en Sol menor (I. Andante)", "L. van Beethoven", 98.0,
            "L. van Beethoven: un Andante melancólico en Sol menor; la melodía, siempre legato y cantabile.")
        val op49ii = mut(913, "Sonata Op. 49 n.º 1 (II. Rondó: Allegro)", "L. van Beethoven", 124.0, "L. van Beethoven: un rondó en 6/8, ágil y con mucho contraste.")
        // Romántico
        val field = mut(2137, "Nocturno en Si♭ mayor", "J. Field", 60.0,
            "John Field (1782-1837) inventó el nocturno para piano, que luego llevaría Chopin a su cima. Melodía de belcanto sobre arpegios con pedal.")
        val maz61 = mut(1687, "Mazurca Op. 6 n.º 1 en Fa♯ menor", "F. Chopin", 60.0,
            "F. Chopin: la mazurca es una danza polaca en 3/4 con el acento desplazado al segundo o tercer tiempo. Rubato y carácter.")
        val pre6 = mut(469, "Preludio Op. 28 n.º 6 en Si menor", "F. Chopin", 45.0, "F. Chopin: la melodía en la izquierda, como un violonchelo; la derecha, notas repetidas muy suaves.")
        val mm3 = mut(1023, "Momento musical Op. 94 n.º 3 en Fa menor", "F. Schubert", 80.0,
            "F. Schubert: una danza de aire húngaro, con la izquierda en staccato muy ligero.")
        val ungarische = mut(758, "Melodía húngara, D. 817", "F. Schubert", 76.0)
        val lualat = mut(1628, "Canción del montañés, Piezas líricas Op. 73 n.º 7", "E. Grieg", 120.0,
            "E. Grieg: música popular noruega en dos voces; sonido limpio, sin pedal excesivo.")
        val glucke = mut(372, "Felicidad completa, Escenas de niños Op. 15 n.º 5", "R. Schumann", 76.0, "R. Schumann: una melodía que pasa de voz en voz. Busca quién canta en cada momento.")
        val gallinaCiega = mut(365, "La gallina ciega, Escenas de niños Op. 15 n.º 3", "R. Schumann", 120.0)
        val suplicante = mut(366, "Niño suplicante, Escenas de niños Op. 15 n.º 4", "R. Schumann", 60.0)
        val curiosa = mut(355, "Historia curiosa, Escenas de niños Op. 15 n.º 2", "R. Schumann", 112.0)
        val importante = mut(374, "Acontecimiento importante, Escenas de niños Op. 15 n.º 6", "R. Schumann", 120.0)
        // Española y moderna
        val k208 = pd("scarlatti-k208", "Sonata en La mayor, K. 208", "D. Scarlatti", 60.0,
            "D. Scarlatti: una de sus sonatas lentas más bellas, con ecos de la guitarra española en el acompañamiento.")
        val k32 = pd("scarlatti-k32", "Sonata en Re menor, K. 32 (Aria)", "D. Scarlatti", 34.0)
        val gr5 = pd("granados-vals-poetico-5", "Valses poéticos: n.º 5", "E. Granados", 120.0,
            "E. Granados: un vals elegante y nostálgico. El rubato, siempre con el bajo como ancla.")
        val pastor = pd("debussy-pastorcillo", "El pequeño pastor (Children's Corner)", "C. Debussy", 40.0,
            "C. Debussy: un pastor toca la flauta. Melodías sin acompañamiento y silencios que forman parte de la música.")
        val negrito = pd("debussy-petit-negre", "Le petit nègre", "C. Debussy", 120.0, "C. Debussy: un cakewalk lleno de síncopas, influido por el ragtime americano.")
        val gnos3 = mut(2131, "Gnossienne n.º 3", "E. Satie", 40.0)
        // ================================================================== PRIMER TRIMESTRE
        level(1, "Primer trimestre · Tres voces y la sonata clásica", "Las Sinfonías de Bach, la Sonata facile de Mozart, el nocturno de Field y Scarlatti.", "Semanas 1-11") {
            unidad(11, "Las Sinfonías de Bach",
                "Tres voces en dos manos y la Escuela de la velocidad.",
                L(listOf("Tocar a tres voces con dos manos, oyendo cada voz", "Escalas de cuatro octavas a 80 en corcheas", "Un primer movimiento de sonata clásica completo"),
                    "En el grado medio se estudia de otra manera: primero entender la obra (forma, armonía, frases), luego resolver los pasajes difíciles por separado " +
                        "y solo al final tocarla entera. En la Sinfonía, estudia cada voz sola, luego de dos en dos (soprano y bajo, contralto y bajo) y por último las tres.",
                    "Toca la Sinfonía cantando una de las voces en lugar de tocarla.",
                    "Las Enseñanzas Profesionales" to "Seis cursos de grado medio con un programa por curso de estudios, obras barrocas, clásicas, románticas y modernas, " +
                        "y una hora diaria de estudio en 1.º que llega a dos o más en los últimos cursos. Este curso sigue ese ritmo.",
                    "Las Sinfonías" to "Bach escribió quince «Sinfonías», hoy llamadas invenciones a tres voces, como continuación de las invenciones a dos voces. Cada voz es una línea melódica " +
                        "completa: el reto es que la mano toque dos voces a la vez con distinto toque.",
                    "La forma sonata" to "Exposición (dos temas, en la tónica y en la dominante), desarrollo (el material se transforma y modula) y reexposición (los dos temas en la tónica).",
                    "Mozart" to "(1756-1791). La Sonata KV 545, escrita «para principiantes», es en realidad una prueba de pureza de sonido: en ella todo se oye, cada nota desigual de una escala y cada bajo que suena fuerte.",
                ), MIN,
                listOf(tec(11, 1, ESCALA, "Eb", TMJ, 80.0, octaves = 4, value = 0.5), tec(11, 2, ARPEGIO, "Eb", TMJ, 72.0, octaves = 4, value = 0.5),
                    tec(11, 3, ESCALA_CONTRARIA, "C", TMJ, 80.0, octaves = 2, value = 0.5)),
                rd("Eb", listOf(BLANCAS, ALTERNAS, MELODIA_MI), Rh.P4 + Rh.S4 + Rh.PS4, 80.0),
                ear(11, "Intervalos: todos (1)", interval("2m", "2M", "3m", "3M", "4J", "4A", "5J", "6m", "6M", "7m", "7M", "8J", rounds = 16, pass = 13)),
                cz8,
                listOf(ItemKind.BARROCA to s1, ItemKind.CLASICA to k545i),
                listOf(inv15, curiosa),
            )
            unidad(12, "El nocturno",
                "La melodía de belcanto sobre un acompañamiento con pedal.",
                L(listOf("Hacer cantar una melodía sobre arpegios amplios de la izquierda", "Usar el pedal de resonancia cambiándolo con la armonía", "La escala de Do menor y el arpegio de séptima de Mi♭"),
                    "En un nocturno, la izquierda es amplia (abarca más de una octava) pero tiene que sonar suave: el peso va a la melodía. Estudia la izquierda sola con pedal " +
                        "hasta que suene como un colchón uniforme; después añade la melodía.",
                    "Improvisa un nocturno: la izquierda con arpegios de I-IV-V-I en Mi♭ y una melodía lenta en la derecha.",
                    "John Field y el nocturno" to "Field, irlandés afincado en Rusia, publicó en 1812 los primeros nocturnos. Chopin los conoció y los llevó mucho más lejos.",
                    "El pedal sincopado" to "El pedal se levanta justo cuando suena el acorde nuevo y se vuelve a bajar inmediatamente después. Así se une el sonido sin mezclar armonías.",
                ), MIN,
                listOf(tec(12, 1, ESCALA, "Cm", TMJ, 80.0, octaves = 4, value = 0.5), tec(12, 2, ARPEGIO_7, "Ab", TMJ, 69.0, octaves = 4, value = 0.5),
                    tec(12, 3, CROMATICA, "C", TMJ, 80.0, octaves = 4, value = 0.5)),
                rd("Cm", listOf(BLANCAS, BORDON, MD), Rh.P3 + Rh.S3, 76.0, beats = 3),
                ear(12, "Acordes: todos", quality("", "m", "7", "maj7", "m7", "dim", "dim7", "aug", rounds = 16, pass = 12)),
                cramer16,
                listOf(ItemKind.ROMANTICA to field, ItemKind.CLASICA to k545ii),
                listOf(mut(59, "Invención a dos voces n.º 13 en La menor, BWV 784", BACH, 92.0), suplicante),
            )
            unidad(13, "Scarlatti y el final de la sonata",
                "La sonata española para clave y el rondó de Mozart.",
                L(listOf("Tocar un rondó clásico ligero y claro", "Ornamentar con gusto una sonata de Scarlatti", "Las primeras escalas en octavas"),
                    "En el Rondó de Mozart, la ligereza sale de la mano quieta y los dedos cerca de las teclas; el antebrazo no se mueve. Estudia a mitad de tempo con el mismo toque que tendrá rápido.",
                    "Toca la melodía de la sonata de Scarlatti con distintos ornamentos (mordentes, trinos cortos) y elige los que mejor suenen.",
                    "Scarlatti en España" to "Domenico Scarlatti vivió casi treinta años en Madrid y Aranjuez, al servicio de la reina Bárbara de Braganza. En sus 555 sonatas " +
                        "se oyen guitarras, castañuelas y cantes populares españoles.",
                    "Las octavas" to "La mano forma un arco con el pulgar y el quinto (o cuarto en las teclas negras). El movimiento sale de la muñeca, flexible, no del brazo rígido.",
                ), MIN,
                listOf(tec(13, 1, ESCALA, "E", TMJ, 84.0, octaves = 4, value = 0.5), tec(13, 2, ARPEGIO, "Em", TMJ, 72.0, octaves = 4, value = 0.5),
                    tec(13, 3, ESCALA_OCTAVAS, "C", TMJ, 60.0, octaves = 1, staccato = true)),
                rd("E", listOf(MD, QUINTAS, ALTERNAS), Rh.P4 + Rh.S4 + Rh.SINC4, 80.0),
                ear(13, "Grados con séptimas", degrees("I", "Imaj7", "ii7", "IV", "V7", "vi", rounds = 14, pass = 10)),
                cz5,
                listOf(ItemKind.ESPANOLA to k208, ItemKind.CLASICA to k545iii),
                listOf(k32, gallinaCiega, mut(2088, "Sonata en Re mayor", "D. Scarlatti", 108.0), mut(169, "Sonatina en Sol mayor (Colección Aylesford)", "G. F. Händel", 92.0)),
            )
            examen(19, "Examen del primer trimestre",
                "Técnica, un estudio, dos obras, primera vista y oído.",
                L(listOf("Demostrar lo trabajado en el trimestre"),
                    "Ensaya el programa entero de memoria, sin parar, dos veces por semana durante el último mes. En el grado medio, las obras se tocan de memoria en los exámenes.",
                    null,
                    "Cómo es el examen" to "Escalas y arpegios en cuatro octavas, un estudio, dos obras de estilos distintos, una lectura a primera vista y una prueba de oído.",
                ), MIN,
                listOf(tec(19, 1, ESCALA, "Cm", TMJ, 88.0, octaves = 4, value = 0.5), tec(19, 2, ARPEGIO, "Eb", TMJ, 76.0, octaves = 4, value = 0.5)),
                listOf(cz8, cramer16, cz5),
                listOf(s1, k545i, field, k545ii, k208, k545iii),
                rd("E", listOf(BLANCAS), Rh.P4, 72.0),
                ear(19, "Oído: acordes", quality("", "m", "7", "maj7", "m7", "dim", "dim7", "aug", rounds = 14, pass = 11)),
            )
        }
        // ================================================================== SEGUNDO TRIMESTRE
        level(2, "Segundo trimestre · Chopin, Beethoven y el impresionismo", "Mazurcas y preludios de Chopin, la Op. 49 n.º 1 y Debussy.", "Semanas 12-22") {
            unidad(21, "Chopin: la mazurca y el preludio",
                "La danza polaca y la miniatura romántica.",
                L(listOf("Tocar una mazurca con su acento y su rubato", "Cantar una melodía con la mano izquierda", "Una segunda Sinfonía de Bach, en 12/8"),
                    "El rubato de Chopin: la mano derecha puede adelantarse o retrasarse ligeramente, pero la izquierda mantiene el pulso. Grábate y escucha si el pulso se pierde.",
                    "Escucha una mazurca popular polaca (o una de Chopin) y marca con palmas dónde cae el acento de cada compás.",
                    "La mazurca" to "Danza de la región de Mazovia, en 3/4, con acentos en el segundo o tercer tiempo. Chopin escribió casi sesenta: es su música más íntima y polaca.",
                    "El violonchelo de Chopin" to "En el Preludio n.º 6 la izquierda es la cantante: brazo relajado y peso en cada nota de la melodía. La derecha repite acordes casi sin peso. Lo tocaron en el funeral de Chopin.",
                ), MIN,
                listOf(tec(21, 1, ESCALA, "F#m", TMJ, 80.0, octaves = 4, value = 0.5), tec(21, 2, ARPEGIO, "Db", TMJ, 72.0, octaves = 4, value = 0.5),
                    tec(21, 3, ARPEGIO_7, "F#", TMJ, 69.0, octaves = 4, value = 0.5)),
                rd("F#m", listOf(BORDON, BLANCAS, MD), Rh.P3 + Rh.S3, 72.0, beats = 3),
                ear(21, "Ritmos con semicorcheas y síncopas", rhythm("e", "q", "s", "e.", "q.", "h", bars = 2, tempo = 76.0)),
                cz10,
                listOf(ItemKind.ROMANTICA to maz61, ItemKind.ROMANTICA to pre6, ItemKind.BARROCA to s2),
                listOf(inv2, mut(2032, "Oración de la mañana, Álbum para la juventud Op. 39 n.º 1", "P. I. Tchaikovsky", 62.0)),
            )
            unidad(22, "Beethoven: la Sonata Op. 49 n.º 1",
                "Una sonata completa de Beethoven y Schubert.",
                L(listOf("Tocar una sonata completa de Beethoven (dos movimientos)", "Diferenciar los caracteres de cada movimiento", "Un estudio de velocidad para la mano izquierda"),
                    "Antes de estudiar las notas, marca en la partitura las secciones de cada movimiento: en el Andante, los dos temas y su vuelta; en el Rondó, el estribillo y los episodios.",
                    "Toca el estribillo del Rondó en Sol menor en lugar de en Sol mayor: así entenderás cómo Beethoven juega con los dos modos.",
                    "El rondó" to "Forma A-B-A-C-A: un estribillo que vuelve, separado por episodios en otras tonalidades. Es la forma más habitual del último movimiento de una sonata clásica.",
                    "Franz Schubert" to "(1797-1828). Sus Momentos musicales e Impromptus son pequeñas piezas de carácter: el piano romántico nace en parte de ellos.",
                ), MIN,
                listOf(tec(22, 1, ESCALA, "Gm", TMJ, 84.0, octaves = 4, value = 0.5), tec(22, 2, ARPEGIO, "Gm", TMJ, 76.0, octaves = 4, value = 0.5),
                    tec(22, 3, ESCALA_OCTAVAS, "G", TMJ, 60.0, octaves = 1, staccato = true)),
                rd("Gm", listOf(MD, MELODIA_MI, ALTERNAS), Rh.P4 + Rh.PS4 + Rh.SINC4, 80.0),
                ear(22, "Melodías en menor", melody(k.scale("Gm", 4, 8), 9)),
                cz7,
                listOf(ItemKind.CLASICA to op49i, ItemKind.CLASICA to op49ii),
                listOf(mm3, importante),
            )
            unidad(23, "Debussy y el impresionismo",
                "Color, silencio y ritmo: la música francesa del siglo XX.",
                L(listOf("Tocar con un sonido muy suave y variado", "Tocar síncopas con precisión rítmica", "Una zarabanda de Bach con ornamentos expresivos"),
                    "En Debussy el pedal y los matices crean el color. Toca muy piano, con los dedos pegados a las teclas, y escucha cómo se mezclan los sonidos con el pedal.",
                    "Inventa una melodía de flauta como la del pequeño pastor, con silencios largos entre las frases.",
                    "Claude Debussy" to "(1862-1918). Rompió con la armonía tradicional: escalas de tonos enteros, acordes paralelos, modos antiguos. Children's Corner (1908) lo escribió para su hija Chouchou.",
                    "El cakewalk" to "Una danza afroamericana que llegó a París hacia 1900 junto con el ragtime. Debussy la imitó en Le petit nègre y en el Golliwogg's Cakewalk.",
                ), MIN,
                listOf(tec(23, 1, ESCALA, "B", TMJ, 84.0, octaves = 4, value = 0.5), tec(23, 2, ARPEGIO, "Bm", TMJ, 76.0, octaves = 4, value = 0.5),
                    tec(23, 3, CROMATICA, "E", TMJ, 88.0, octaves = 4, value = 0.5)),
                rd("A", listOf(BLANCAS, QUINTAS, MD), Rh.P2 + Rh.S2 + Rh.SINC2, 76.0, beats = 2),
                ear(23, "Intervalos: todos (2)", interval("2m", "2M", "3m", "3M", "4J", "4A", "5J", "6m", "6M", "7m", "7M", "8J", rounds = 16, pass = 14)),
                cramer21,
                listOf(ItemKind.MODERNA to pastor, ItemKind.MODERNA to negrito, ItemKind.BARROCA to sarabanda),
                listOf(gnos3, inv10, mut(2024, "Tyrolienne turque (Croquis et agaceries)", "E. Satie", 120.0)),
            )
            examen(29, "Examen del segundo trimestre",
                "Técnica, un estudio, dos obras, primera vista y oído.",
                L(listOf("Demostrar lo trabajado en el trimestre"),
                    "Toca el programa para alguien antes del examen. Tocar ante público es una habilidad que también se entrena.",
                    null,
                    "Cómo es el examen" to "Escalas, arpegios y octavas, un estudio, dos obras de estilos distintos, una lectura a primera vista y una prueba de oído.",
                ), MIN,
                listOf(tec(29, 1, ESCALA, "F#m", TMJ, 88.0, octaves = 4, value = 0.5), tec(29, 2, ESCALA_OCTAVAS, "G", TMJ, 69.0, octaves = 1, staccato = true)),
                listOf(cz10, cz7, cramer21),
                listOf(maz61, pre6, s2, op49i, op49ii, pastor, negrito, sarabanda),
                rd("Gm", listOf(BORDON), Rh.P4, 72.0),
                ear(29, "Oído: grados", degrees("I", "ii", "iii", "IV", "V", "V7", "vi", rounds = 14, pass = 11)),
            )
        }
        // ================================================================== TERCER TRIMESTRE
        level(3, "Tercer trimestre · Escenas, música nacional y el programa del curso", "Schumann, Grieg, Granados y la Suite francesa.", "Semanas 23-33") {
            unidad(31, "Schumann: la melodía que cambia de voz",
                "Una melodía que pasa de una voz a otra, en las dos manos.",
                L(listOf("Seguir la melodía cuando pasa de una voz a otra", "Una Sinfonía de Bach en 9/8", "Un estudio de articulación (legato y staccato)"),
                    "En «Felicidad completa» la melodía empieza arriba y la recogen otras voces. Márcala con un color en la partitura y tócala sola, cambiando de mano cuando toque; " +
                        "después añade el acompañamiento, muy suave.",
                    "Escribe un texto (en verso o en prosa) que encaje con la melodía y cántalo mientras tocas el acompañamiento.",
                    "Robert Schumann" to "(1810-1856). Compositor y crítico musical alemán. Quiso ser pianista, pero se lesionó una mano y se dedicó a componer; Clara Wieck, su mujer y una de las grandes pianistas del siglo, dio a conocer su música.",
                    "Los planos sonoros" to "Un pianista tiene que controlar a la vez distintas intensidades en la misma mano. Es la base del sonido romántico.",
                ), MIN,
                listOf(tec(31, 1, ESCALA, "Ab", TMJ, 88.0, octaves = 4, value = 0.5), tec(31, 2, ARPEGIO, "Fm", TMJ, 76.0, octaves = 4, value = 0.5),
                    tec(31, 3, ARPEGIO_7, "Db", TMJ, 72.0, octaves = 4, value = 0.5)),
                rd("Ab", listOf(MELODIA_MI, BLANCAS, ALTERNAS), Rh.P4 + Rh.S4 + Rh.PS4, 80.0),
                ear(31, "Melodías de diez notas", melody(k.scale("Ab", 4, 8), 10)),
                czerny335,
                listOf(ItemKind.ROMANTICA to glucke, ItemKind.BARROCA to s6),
                listOf(mut(2080, "Vieja canción francesa, Op. 39 n.º 16", "P. I. Tchaikovsky", 70.0), courante),
            )
            unidad(32, "La música nacional: Grieg y Granados",
                "La canción noruega y el vals español.",
                L(listOf("Llevar el bajo de un vals con seguridad y elegancia", "Tocar una pieza de inspiración popular noruega", "Un vals poético de Granados"),
                    "En el vals, la izquierda salta del bajo al acorde: practica el salto mirando solo el bajo, con los ojos cerrados al final. " +
                        "El rubato de la derecha no debe arrastrar a la izquierda.",
                    "Toca la izquierda del vals de Granados y canta la melodía.",
                    "Enrique Granados" to "Compositor y pianista catalán (1867-1916), autor de las Goyescas y las Danzas españolas. Sus Valses poéticos son un homenaje al vals romántico con un acento muy personal.",
                    "Música nacional" to "En el siglo XIX muchos compositores (Grieg en Noruega, Chopin en Polonia, Albéniz y Granados en España) llevaron la música popular de su país a la música culta.",
                ), MIN,
                listOf(tec(32, 1, ESCALA, "Bb", TMJ, 88.0, octaves = 4, value = 0.5), tec(32, 2, ARPEGIO, "Bb", TMJ, 80.0, octaves = 4, value = 0.5),
                    tec(32, 3, ESCALA_OCTAVAS, "D", TMJ, 72.0, octaves = 1, staccato = true)),
                rd("D", listOf(QUINTAS, BORDON, MD), Rh.P4 + Rh.SINC4 + Rh.S4, 84.0),
                ear(32, "Acordes de séptima", quality("7", "maj7", "m7", "dim7", rounds = 14, pass = 11)),
                cz9,
                listOf(ItemKind.ROMANTICA to lualat, ItemKind.ESPANOLA to gr5),
                listOf(mut(239, "Giga en Sol mayor, KV 574", "W. A. Mozart", 120.0), obra(CurriculumData.czerny840b[6], 96.0)),
            )
            unidad(33, "El programa de fin de curso",
                "La Suite francesa y un estudio de Farrenc.",
                L(listOf("Preparar el programa del examen final de memoria", "Tocar una alemanda de Bach con voces independientes", "Un estudio romántico de Louise Farrenc"),
                    "Organiza el estudio de las últimas semanas: cada día, técnica, un repaso rápido de todas las obras del programa y trabajo lento en los pasajes que fallan.",
                    "Elige tu programa: un estudio, una obra barroca, un movimiento de sonata y una obra romántica o moderna. Tócalo entero en voz alta, como en un concierto.",
                    "La suite" to "Una serie de danzas en la misma tonalidad: alemanda, corrente, zarabanda, (danzas opcionales) y giga. Bach escribió las Suites francesas, inglesas y las Partitas.",
                    "Louise Farrenc" to "Compositora y pianista francesa, fue la única mujer catedrática de piano del Conservatorio de París en el siglo XIX y luchó por cobrar lo mismo que sus colegas.",
                ), MIN,
                listOf(tec(33, 1, ESCALA, "Fm", TMJ, 88.0, octaves = 4, value = 0.5), tec(33, 2, ARPEGIO, "F#", TMJ, 76.0, octaves = 4, value = 0.5),
                    tec(33, 3, ESCALA_CONTRARIA, "Am", TMJ, 84.0, octaves = 2, value = 0.5)),
                rd("Fm", listOf(BLANCAS, MI, ALTERNAS), Rh.P3 + Rh.S3, 76.0, beats = 3),
                ear(33, "Grados: todos", degrees("I", "ii", "iii", "IV", "V", "V7", "vi", "ii7", rounds = 16, pass = 12)),
                farrenc,
                listOf(ItemKind.BARROCA to alemanda, ItemKind.ROMANTICA to ungarische),
                listOf(courante, mut(63, "Pequeño preludio en Fa mayor, BWV 928", BACH, 76.0)),
            )
            examen(39, "Examen final de 1.º de Enseñanzas Profesionales",
                "Técnica, un estudio, dos obras, primera vista y oído.",
                L(listOf("Demostrar lo trabajado en el curso"),
                    "El programa entero de memoria. La semana anterior, una pasada completa al día; el día antes, descanso.",
                    "Al aprobar, sigue con 2.º de Enseñanzas Profesionales.",
                    "Cómo es el examen" to "Escalas y arpegios, octavas, un estudio, dos obras de estilos distintos (en el examen real, cuatro: barroca, clásica, romántica y moderna), primera vista y oído.",
                ), MIN,
                listOf(tec(39, 1, ESCALA, "Ab", TMJ, 92.0, octaves = 4, value = 0.5), tec(39, 2, ARPEGIO_7, "Db", TMJ, 76.0, octaves = 4, value = 0.5),
                    tec(39, 3, ESCALA_OCTAVAS, "D", TMJ, 76.0, octaves = 1, staccato = true)),
                listOf(czerny335, cz9, farrenc),
                listOf(glucke, s6, lualat, gr5, alemanda, ungarische, k545i, op49i),
                rd("Ab", listOf(ALTERNAS), Rh.P4, 76.0),
                ear(39, "Oído: intervalos", interval("2m", "2M", "3m", "3M", "4J", "4A", "5J", "6m", "6M", "7m", "7M", "8J", rounds = 16, pass = 14)),
            )
        }
    }
}
