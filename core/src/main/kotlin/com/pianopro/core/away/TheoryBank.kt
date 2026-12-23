package com.pianopro.core.away

import com.pianopro.core.notation.SimpleNotation

/**
 * Pregunta de teoría. La primera de [options] es la correcta (la app las baraja).
 * [level] = dificultad (1 = primeras unidades de Iniciación … 6 = Profesionales); [needs] = figuras que hay que conocer ya.
 * [picture] = dibujo de la teoría (assets/teoria/<picture>.png) que acompaña a la explicación.
 */
data class TheoryQuestion(
    val id: String, val level: Int, val topic: String, val text: String, val options: List<String>, val explain: String,
    val fig: Fig? = null, val picture: String? = null, val needs: Set<String> = emptySet(),
)

object TheoryBank {
    private val FIGURE = linkedMapOf("w" to "redonda", "h" to "blanca", "q" to "negra", "e" to "corchea", "s" to "semicorchea")
    private val VALUE = mapOf("w" to "4 pulsos", "h." to "3 pulsos", "h" to "2 pulsos", "q." to "1 pulso y medio", "q" to "1 pulso", "e" to "Medio pulso", "s" to "Un cuarto de pulso")

    val all: List<TheoryQuestion> by lazy { figures() + bars() + clefs() + signs() + stems() + intervals() + accidentals() + keys() + scalesAndChords() + chordNames() }
    private val byId by lazy { all.associateBy { it.id } }
    fun find(id: String): TheoryQuestion? = byId[id]

    private fun q(id: String, level: Int, topic: String, text: String, right: String, wrong: List<String>, explain: String, fig: Fig? = null, picture: String? = null, vararg needs: String) =
        TheoryQuestion(id, level, topic, text, listOf(right) + wrong, explain, fig, picture, needs.toSet())

    // ------------------------------------------------------------------ figuras y silencios
    private fun figures(): List<TheoryQuestion> {
        val out = mutableListOf<TheoryQuestion>()
        val lv = mapOf("w" to 1, "h" to 1, "q" to 1, "e" to 2, "s" to 4)
        for ((c, name) in FIGURE) {
            val others = FIGURE.filter { it.key != c && (lv.getValue(it.key) <= maxOf(2, lv.getValue(c))) }
            out += q("fig-dura-$c", lv.getValue(c), "Figuras", "¿Cuánto dura esta figura? (El pulso es la negra)", VALUE.getValue(c), others.keys.map { VALUE.getValue(it) }.take(3),
                "Es una $name y dura ${VALUE.getValue(c).lowercase()}. Cada figura dura la mitad que la anterior: redonda 4, blanca 2, negra 1, corchea ½, semicorchea ¼.", Fig.Staff('t', "B4$c"), "figuras", c)
            out += q("fig-nombre-$c", lv.getValue(c), "Figuras", "¿Cómo se llama esta figura?", name.replaceFirstChar { it.uppercase() }, others.values.map { n -> n.replaceFirstChar { it.uppercase() } }.take(3),
                "Es una $name. Fíjate en la cabeza (hueca o rellena), en si lleva plica y en cuántos corchetes tiene.", Fig.Staff('t', "A4$c"), "figuras", c)
            out += q("sil-$c", if (c == "e") 3 else maxOf(2, lv.getValue(c)), "Silencios", "¿Qué silencio es este?", "De $name", others.values.map { "De $it" }.take(3),
                "Es el silencio de $name: dura ${VALUE.getValue(c).lowercase()}, lo mismo que la figura." + when (c) {
                    "w" -> " Cuelga de la cuarta línea, como un cuadro."
                    "h" -> " Se apoya sobre la tercera línea, como un sombrero en una mesa."
                    else -> ""
                }, Fig.Staff('t', "r$c"), "silencios", c, "r")
        }
        out += q("fig-dura-h.", 2, "Puntillo", "¿Cuánto dura esta blanca con puntillo?", "3 pulsos", listOf("2 pulsos", "2 pulsos y medio", "4 pulsos"),
            "El puntillo añade la mitad del valor: la blanca vale 2, su mitad es 1, y 2 + 1 = 3.", Fig.Staff('t', "B4h."), "puntillo", "h.")
        out += q("fig-dura-q.", 3, "Puntillo", "¿Cuánto dura esta negra con puntillo?", "1 pulso y medio", listOf("1 pulso", "2 pulsos", "Medio pulso"),
            "El puntillo añade la mitad del valor: la negra vale 1, su mitad es ½, y 1 + ½ = 1½. Suele ir seguida de una corchea, que completa el segundo pulso.", Fig.Staff('t', "A4q."), "puntillo", "q.")
        out += q("cuantas-e", 2, "Figuras", "¿Cuántas corcheas caben en una negra?", "2", listOf("1", "3", "4"), "Dos corcheas = una negra. Por eso se cuentan «1 y».", Fig.Staff('t', "A4e A4e"), "corcheas", "e")
        out += q("cuantas-eh", 2, "Figuras", "¿Cuántas corcheas caben en una blanca?", "4", listOf("2", "3", "8"), "La blanca dura 2 pulsos y en cada pulso caben 2 corcheas: 2 × 2 = 4.", null, "corcheas", "e")
        out += q("cuantas-hw", 1, "Figuras", "¿Cuántas blancas caben en una redonda?", "2", listOf("1", "3", "4"), "La redonda dura 4 pulsos y la blanca 2: caben dos.", null, "figuras")
        out += q("cuantas-qh", 1, "Figuras", "¿Cuántas negras caben en una blanca?", "2", listOf("1", "3", "4"), "La blanca dura 2 pulsos y la negra 1: caben dos.", null, "figuras")
        out += q("cuantas-s", 4, "Figuras", "¿Cuántas semicorcheas caben en una negra?", "4", listOf("2", "3", "8"), "Cuatro semicorcheas = una negra. Se unen con dos barras.", Fig.Staff('t', "A4s A4s A4s A4s"), "semicorcheas", "s")
        out += q("silencio-que", 1, "Silencios", "¿Qué se hace en un silencio?", "No se toca, pero se sigue contando", listOf("Se para el pulso", "Se repite la nota anterior", "Se mantiene la nota anterior"),
            "El silencio dura exactamente lo mismo que su figura: la mano se levanta y el pulso sigue.", Fig.Staff('t', "A4q rq A4h"), "silencios")
        out += q("lig-prol", 3, "Ligaduras", "Dos notas iguales unidas por una ligadura. ¿Cómo se tocan?", "Se toca una vez y dura la suma de las dos", listOf("Se tocan las dos, muy cortas", "Se tocan las dos, unidas", "Solo se toca la segunda"),
            "Es una ligadura de prolongación: une dos notas de la misma altura. Se toca la primera y se mantiene durante las dos.", Fig.Staff('t', "A4h~ A4h"), "ligaduras")
        return out
    }

    // ------------------------------------------------------------------ compás
    private fun bars(): List<TheoryQuestion> {
        val out = mutableListOf<TheoryQuestion>()
        fun missing(id: String, level: Int, meter: Int, text: String, right: String, wrong: List<String>, vararg needs: String) {
            val sum = Fig.parse(text).sumOf { it.beats }
            fun nm(c: String) = "Una " + FIGURE.getValue(c.take(1)) + if (c.endsWith(".")) " con puntillo" else ""
            require(Math.abs(sum + SimpleNotation.durationOf(right[0], right.endsWith(".")) - meter) < 1e-6) { id }
            val has = when { sum % 1.0 == 0.0 -> "${sum.toInt()}"; else -> "${sum.toInt()}½" }
            out += q("falta-$id", level, "Compás", "A este compás de $meter/4 le falta una figura. ¿Cuál?", nm(right), wrong.map { nm(it) },
                "El compás de $meter/4 suma $meter pulsos y aquí hay $has. Falta ${VALUE.getValue(right).lowercase()}: ${nm(right).lowercase()}.", Fig.Staff('t', text, meter = "$meter/4"), "compas", *needs)
        }
        missing("1", 1, 4, "G4q A4q", "h", listOf("q", "w"))
        missing("2", 1, 4, "C5h A4q", "q", listOf("h", "w"))
        missing("3", 1, 4, "G4q G4q A4q", "q", listOf("h", "w"))
        missing("4", 2, 4, "G4q rq", "h", listOf("q", "w"), "r")
        missing("5", 2, 3, "B4h", "q", listOf("h", "h."), "h.")
        missing("6", 2, 3, "A4q", "h", listOf("q", "h."), "h.")
        missing("7", 2, 4, "A4q A4q A4q A4e", "e", listOf("q", "h"), "e")
        missing("8", 2, 4, "G4e A4e B4q", "h", listOf("q", "e"), "e")
        missing("9", 3, 4, "A4q. B4e C5q", "q", listOf("e", "h"), "q.")
        missing("10", 3, 3, "A4q. B4e", "q", listOf("e", "h"), "q.")
        missing("11", 3, 4, "C5h A4q.", "e", listOf("q", "h"), "q.")
        missing("12", 4, 4, "A4s B4s C5s B4s A4q", "h", listOf("q", "e"), "s")
        fun which(id: String, level: Int, text: String, right: Int, vararg needs: String) {
            require(Math.abs(Fig.parse(text).sumOf { it.beats } - right) < 1e-6) { id }
            out += q("que-compas-$id", level, "Compás", "¿En qué compás está escrito?", "$right/4", listOf(2, 3, 4).filter { it != right }.map { "$it/4" },
                "Suma las figuras: dan $right pulsos de negra, así que es $right/4.", Fig.Staff('t', text), "compases", *needs)
        }
        which("1", 1, "G4q A4q B4h", 4); which("2", 2, "B4h A4q", 3, "h."); which("3", 2, "G4q A4q B4q", 3, "h."); which("4", 3, "G4q A4q", 2)
        which("5", 2, "G4e A4e B4q A4h", 4, "e"); which("6", 3, "A4q. B4e C5q", 3, "q."); which("7", 3, "A4e B4e C5q", 2, "e"); which("8", 2, "rq A4q B4q C5q", 4, "r")
        out += q("compas-arriba", 1, "Compás", "En un compás de 4/4, ¿qué dice el número de arriba?", "Cuántos pulsos tiene cada compás", listOf("Lo rápido que se toca", "Cuántos compases hay", "Con qué dedo se empieza"),
            "El de arriba cuenta los pulsos; el de abajo dice qué figura vale un pulso (4 = negra).", Fig.Staff('t', "G4q G4q G4q G4q", meter = "4/4"), "compases")
        out += q("compas-abajo", 2, "Compás", "En un compás de 3/4, ¿qué dice el 4 de abajo?", "Que el pulso es la negra", listOf("Que hay cuatro pulsos", "Que se toca con el dedo 4", "Que dura cuatro compases"),
            "El número de abajo es la figura que vale un pulso: 4 = negra, 2 = blanca, 8 = corchea.", Fig.Staff('t', "G4q G4q G4q", meter = "3/4"), "compases")
        out += q("compas-fuerte", 2, "Compás", "¿Cuál es el pulso más fuerte de un compás?", "El primero", listOf("El segundo", "El último", "Todos igual"), "El primer pulso, justo después de la barra, es el que más pesa.", null, "compases")
        out += q("vals", 2, "Compás", "¿Qué compás tiene un vals?", "3/4", listOf("2/4", "4/4"), "El vals se siente «UN-dos-tres»: 3/4.", null, "compases", "h.")
        out += q("barra", 1, "Compás", "¿Para qué sirven las líneas verticales del pentagrama?", "Separan los compases", listOf("Indican que hay que parar", "Marcan dónde respirar", "Unen las dos manos"),
            "Son las barras o líneas divisorias: entre dos barras hay un compás. No se para en ellas.", Fig.Staff('t', "G4h A4h | B4w", meter = "4/4"), "compas")
        out += q("pulso-3", 1, "Compás", "¿En qué pulso empieza la blanca?", "En el 3", listOf("En el 1", "En el 2", "En el 4"), "Cada negra ocupa un pulso: la primera el 1, la segunda el 2. La blanca empieza en el 3 y dura «3, 4».", Fig.Staff('t', "G4q G4q B4h", meter = "4/4"), "pulso")
        out += q("pulso-4", 1, "Compás", "¿En qué pulso empieza la última nota?", "En el 4", listOf("En el 2", "En el 3", "En el 1"), "La blanca ocupa «1, 2», la negra el 3 y la última negra entra en el 4.", Fig.Staff('t', "G4h A4q B4q", meter = "4/4"), "pulso")
        out += q("anacrusa", 3, "Compás", "Una pieza empieza con un compás incompleto. ¿Cómo se llama?", "Anacrusa", listOf("Síncopa", "Calderón", "Cadencia"),
            "La anacrusa es la nota (o notas) antes del primer pulso fuerte, como en «Cumpleaños feliz».", Fig.Staff('t', "D4q | G4q G4q B4q", meter = "3/4"), "anacrusa")
        out += q("sincopa", 4, "Compás", "Aquí la nota larga empieza en «y», entre dos pulsos. ¿Cómo se llama?", "Síncopa", listOf("Anacrusa", "Tresillo", "Puntillo"), "La síncopa empieza en parte débil y se alarga sobre la fuerte: el acento cae donde no se espera.",
            Fig.Staff('t', "G4e A4q G4e E4h", meter = "4/4"), "sincopa", "e")
        out += q("seis-ocho", 4, "Compás", "¿Cuántas corcheas tiene un compás de 6/8?", "6", listOf("3", "4", "8"), "6/8 = seis corcheas, que se sienten en dos grupos de tres.", null, "compas-compuesto", "e")
        out += q("seis-ocho-pulso", 5, "Compás", "En 6/8, ¿cuántos pulsos se sienten normalmente?", "2", listOf("3", "6", "4"), "Las seis corcheas se agrupan de tres en tres: dos pulsos, cada uno de negra con puntillo.", null, "compas-compuesto", "e")
        return out
    }

    // ------------------------------------------------------------------ claves, pentagrama y teclado
    private fun clefs() = listOf(
        q("clave-sol", 1, "Claves", "¿Qué clave es esta?", "Clave de sol", listOf("Clave de fa", "Clave de do"), "Es la clave de sol. Normalmente la lee la mano derecha. Su espiral abraza la 2.ª línea, que es Sol.", Fig.Staff('t', ""), "clave-sol"),
        q("clave-fa", 1, "Claves", "¿Qué clave es esta?", "Clave de fa", listOf("Clave de sol", "Clave de do"), "Es la clave de fa. Normalmente la lee la mano izquierda. Sus dos puntos abrazan la 4.ª línea, que es Fa.", Fig.Staff('b', ""), "clave-fa"),
        q("clave-sol-linea", 1, "Claves", "En clave de sol, ¿qué nota está en la 2.ª línea?", "Sol", listOf("Fa", "La", "Mi"), "La espiral de la clave nace en la 2.ª línea: esa línea es Sol. Por eso se llama así.", null, "clave-sol"),
        q("clave-fa-linea", 1, "Claves", "En clave de fa, ¿qué nota está en la 4.ª línea?", "Fa", listOf("Sol", "Do", "Mi"), "Los dos puntos de la clave están a los lados de la 4.ª línea: esa línea es Fa.", null, "clave-fa"),
        q("pentagrama", 1, "Claves", "¿Desde dónde se cuentan las líneas del pentagrama?", "Desde abajo", listOf("Desde arriba", "Desde el centro"), "La 1.ª línea es la de abajo. Hay 5 líneas y 4 espacios.", null, "pentagrama"),
        q("mas-aguda", 1, "Claves", "¿Cuál de las dos notas es más aguda?", "La segunda", listOf("La primera", "Son iguales"), "Cuanto más arriba está escrita, más aguda es, y más a la derecha está en el piano.", Fig.Staff('t', "F4w C5w"), "pentagrama"),
        q("mas-grave", 1, "Claves", "¿Cuál de las dos notas es más grave?", "La segunda", listOf("La primera", "Son iguales"), "Cuanto más abajo está escrita, más grave es, y más a la izquierda está en el piano.", Fig.Staff('b', "A3w C3w"), "pentagrama"),
        q("do-teclado", 1, "Teclado", "¿Qué tecla es la marcada?", "Do", listOf("Fa", "Re", "Si"), "Es Do: la blanca que queda a la izquierda de cada grupo de dos negras.", Fig.Keys(53, 71, listOf(60)), "teclado-do"),
        q("fa-teclado", 1, "Teclado", "¿Qué tecla es la marcada?", "Fa", listOf("Do", "Sol", "Mi"), "Es Fa: la blanca que queda a la izquierda de cada grupo de tres negras.", Fig.Keys(60, 76, listOf(65)), "teclado-do"),
        q("re-teclado", 1, "Teclado", "¿Qué tecla es la marcada?", "Re", listOf("Mi", "Do", "La"), "Es Re: la blanca que está entre las dos negras del grupo de dos.", Fig.Keys(57, 74, listOf(62)), "teclado-do"),
        q("la-teclado", 1, "Teclado", "¿Qué tecla es la marcada?", "La", listOf("Sol", "Si", "Re"), "Es La: en el grupo de tres negras, la blanca que queda entre la segunda y la tercera.", Fig.Keys(60, 76, listOf(69)), "teclado-do"),
        q("si-teclado", 1, "Teclado", "¿Qué tecla es la marcada?", "Si", listOf("Do", "La", "Mi"), "Es Si: la blanca que queda a la derecha del grupo de tres negras, justo antes del Do.", Fig.Keys(60, 76, listOf(71)), "teclado-do"),
        q("do-central", 1, "Claves", "El Do central, en clave de sol, se escribe…", "En una línea adicional, por debajo", listOf("En la 1.ª línea", "En el 3.er espacio", "En la 5.ª línea"), "Va en una línea adicional debajo del pentagrama de sol, y en una encima del pentagrama de fa: es la misma tecla.", null, "sistema"),
        q("dedo-1", 1, "Teclado", "¿Qué número lleva el pulgar?", "El 1", listOf("El 5", "El 3", "El 2"), "El pulgar es el 1 en las dos manos, y el meñique el 5.", null, "dedos"),
    )

    // ------------------------------------------------------------------ matices, articulación y otros signos
    private fun signs(): List<TheoryQuestion> {
        val names = linkedMapOf("pp" to "Muy suave", "p" to "Suave", "mf" to "Medio fuerte", "f" to "Fuerte", "ff" to "Muy fuerte", "mp" to "Medio suave")
        val it2 = mapOf("pp" to "pianissimo", "p" to "piano", "mp" to "mezzopiano", "mf" to "mezzoforte", "f" to "forte", "ff" to "fortissimo")
        val out = names.map { (d, es) -> q("din-$d", if (d == "p" || d == "f") 1 else 2, "Matices", "¿Cómo se toca?", es, names.values.filter { it != es }.take(3), "«$d» es ${it2[d]}: ${es.lowercase()}.", Fig.Dynamic(d), "dinamicas") }.toMutableList()
        out += q("cresc", 2, "Matices", "¿Qué indica este signo?", "Cada vez más fuerte", listOf("Cada vez más suave", "Cada vez más rápido", "Cada vez más lento"), "Se abre: crescendo, cada vez más fuerte.", Fig.Hairpin(true), "dinamicas")
        out += q("dim", 2, "Matices", "¿Qué indica este signo?", "Cada vez más suave", listOf("Cada vez más fuerte", "Cada vez más rápido", "Cada vez más lento"), "Se cierra: diminuendo, cada vez más suave.", Fig.Hairpin(false), "dinamicas")
        out += q("stacc", 2, "Articulación", "Un punto encima o debajo de la cabeza de la nota significa…", "Nota corta y separada", listOf("Nota más larga", "Nota más fuerte", "Tocarla con el pedal"), "Es el staccato: la nota suena corta. No lo confundas con el puntillo, que va al lado y la alarga.", Fig.Staff('t', "G4q^ A4q^ B4q^ A4q^"), "articulacion")
        out += q("punto-lado", 3, "Articulación", "El punto va al lado de la nota, no encima. ¿Qué hace?", "Alarga la nota la mitad de su valor", listOf("La hace corta (staccato)", "La hace más fuerte", "La repite"), "Al lado es puntillo (alarga); encima o debajo es staccato (acorta).", Fig.Staff('t', "A4h."), "puntillo", "h.")
        out += q("acento", 2, "Articulación", "¿Qué pide el signo que está sobre la primera nota?", "Tocarla más fuerte que las demás", listOf("Tocarla corta", "Alargarla a gusto", "Tocarla más suave"), "Es un acento: esa nota destaca.", Fig.Staff('t', "G4q> A4q B4q A4q"), "articulacion")
        out += q("calderon", 3, "Articulación", "¿Qué indica el signo que está sobre la nota?", "Alargarla a gusto", listOf("Repetirla", "Tocarla muy corta", "Saltársela"), "Es un calderón: el pulso se detiene y la nota se alarga lo que pida la música.", Fig.Staff('t', "B4wf"), "articulacion")
        out += q("tenuto", 4, "Articulación", "Una rayita encima de la nota (tenuto) pide…", "Mantenerla todo su valor", listOf("Tocarla corta", "Repetirla", "Tocarla una octava más arriba"), "Tenuto: sostenida, con todo su valor y un poco de peso.", Fig.Staff('t', "G4q_ A4q_ B4h_"), "articulacion")
        out += q("legato", 2, "Articulación", "¿Qué significa «legato»?", "Notas unidas, sin cortes entre ellas", listOf("Notas cortas y separadas", "Tocar rápido", "Tocar muy fuerte"), "Legato = ligado: una tecla no se suelta hasta que baja la siguiente.", null, "ligaduras")
        out += q("allegro", 3, "Tempo", "¿Cuál de estas palabras pide tocar rápido?", "Allegro", listOf("Adagio", "Andante", "Largo"), "De lento a rápido: Largo, Adagio, Andante, Moderato, Allegro, Presto.")
        out += q("adagio", 3, "Tempo", "¿Qué es más lento?", "Adagio", listOf("Andante", "Moderato", "Allegro"), "De lento a rápido: Largo, Adagio, Andante, Moderato, Allegro, Presto.")
        out += q("ritardando", 3, "Tempo", "«rit.» (ritardando) significa…", "Ir más despacio poco a poco", listOf("Ir más rápido poco a poco", "Tocar más suave", "Volver al principio"), "Ritardando: se frena poco a poco. «A tempo» devuelve la velocidad de antes.")
        out += q("da-capo", 3, "Signos", "«D.C.» (da capo) significa…", "Volver al principio", listOf("Terminar ahí", "Cambiar de clave", "Tocar una octava más alto"), "Da capo = «desde la cabeza»: se vuelve al principio.")
        out += q("ottava", 4, "Signos", "«8va» encima de las notas significa…", "Tocarlas una octava más agudas", listOf("Repetirlas ocho veces", "Tocarlas en corcheas", "Tocarlas una octava más graves"), "Se escribe así para no llenar la partitura de líneas adicionales.", null, "octavas")
        out += q("pedal", 4, "Signos", "«Ped.» debajo del pentagrama indica…", "Pisar el pedal derecho", listOf("Tocar con la mano izquierda", "Tocar más grave", "Parar"), "Se pisa en «Ped.» y se suelta en el asterisco o al final del corchete.", null, "pedal")
        return out
    }

    // ------------------------------------------------------------------ plicas
    private fun stems() = listOf(
        q("plica-que", 1, "Plicas", "¿Cómo se llama el palito de la nota?", "Plica", listOf("Corchete", "Barra", "Puntillo"), "La plica es el palito vertical. El corchete es el «rabito» de la corchea.", Fig.Staff('t', "A4q"), "partes-nota"),
        q("plica-baja", 2, "Plicas", "Una nota en la 4.ª línea o más arriba lleva la plica…", "Hacia abajo", listOf("Hacia arriba", "No lleva plica"), "Por encima de la 3.ª línea la plica baja, para que no se salga del pentagrama. Hacia abajo va a la izquierda de la cabeza.", Fig.Staff('t', "D5q E5q"), "partes-nota"),
        q("plica-sube", 2, "Plicas", "Una nota en la 2.ª línea o más abajo lleva la plica…", "Hacia arriba", listOf("Hacia abajo", "No lleva plica"), "Por debajo de la 3.ª línea la plica sube. Hacia arriba va a la derecha de la cabeza.", Fig.Staff('t', "E4q G4q"), "partes-nota"),
        q("plica-mal-1", 2, "Plicas", "¿Qué nota tiene la plica al revés?", "La segunda", listOf("La primera", "La tercera", "Ninguna"), "La segunda está por encima de la 3.ª línea, así que su plica debería bajar.", Fig.Staff('t', "F4q E5qU D5q"), "partes-nota"),
        q("plica-mal-2", 2, "Plicas", "¿Qué nota tiene la plica al revés?", "La primera", listOf("La segunda", "La tercera", "Ninguna"), "La primera está por debajo de la 3.ª línea, así que su plica debería subir.", Fig.Staff('t', "F4qD D5q G4q"), "partes-nota"),
        q("plica-significado", 2, "Plicas", "Que la plica vaya hacia arriba o hacia abajo, ¿cambia cómo suena la nota?", "No, suena igual", listOf("Sí, suena más aguda", "Sí, dura más", "Sí, suena más fuerte"),
            "Suena igual. La dirección solo ayuda a leer mejor o, si hay dos voces, a distinguirlas: arriba la aguda, abajo la grave.", Fig.Staff('t', "B4qU B4qD"), "partes-nota"),
        q("corchete-barra", 2, "Plicas", "Dos corcheas unidas por una barra suenan…", "Igual que dos corcheas sueltas", listOf("Más cortas", "Más largas", "Ligadas entre sí"), "La barra solo agrupa las corcheas de un mismo pulso para que se lea mejor.", Fig.Staff('t', "A4e A4e"), "corcheas", "e"),
    )

    // ------------------------------------------------------------------ intervalos
    private val ORD = listOf("", "", "2.ª", "3.ª", "4.ª", "5.ª", "6.ª", "7.ª", "8.ª")
    private fun intervals(): List<TheoryQuestion> {
        val out = mutableListOf<TheoryQuestion>()
        val tops = mapOf(2 to ("G4" to "A4"), 3 to ("G4" to "B4"), 4 to ("F4" to "B4"), 5 to ("F4" to "C5"), 6 to ("E4" to "C5"), 7 to ("E4" to "D5"), 8 to ("F4" to "F5"))
        for ((n, p) in tops) {
            val near = listOf(n - 1, n + 1, n + 2, n - 2).filter { it in 2..8 }.take(3)
            val letters = (0 until n).map { "CDEFGAB"[("CDEFGAB".indexOf(p.first[0]) + it) % 7].toString() + "4" }.joinToString(", ") { NoteNames.es(it) }
            out += q("int-$n", if (n in listOf(2, 3, 5, 8)) 2 else 3, "Intervalos", "¿Qué intervalo hay entre las dos notas?", ORD[n], near.map { ORD[it] },
                "Se cuentan las dos notas y las de en medio: $letters. Son $n: una ${ORD[n]}.", Fig.Staff('t', "${p.first}h ${p.second}h"), "intervalos")
        }
        out += q("int-linea", 2, "Intervalos", "Dos notas en dos líneas seguidas (o en dos espacios seguidos) forman una…", "3.ª", listOf("2.ª", "4.ª", "5.ª"), "De línea a línea vecina se salta un espacio: es una 3.ª. De línea a espacio vecino es una 2.ª.", Fig.Staff('t', "G4w B4w"), "intervalos")
        out += q("int-semitono", 3, "Intervalos", "¿Entre qué notas blancas NO hay tecla negra?", "Mi–Fa y Si–Do", listOf("Do–Re y Fa–Sol", "Sol–La y La–Si", "Re–Mi y Do–Re"), "Entre Mi–Fa y Si–Do solo hay un semitono; entre las demás blancas vecinas hay un tono.", Fig.Keys(60, 72, emptyList()), "semitono-tono")
        out += q("tono", 3, "Intervalos", "¿Cuántos semitonos tiene un tono?", "2", listOf("1", "3", "4"), "Un tono son dos semitonos: de Do a Re, pasando por la negra.", Fig.Keys(60, 71, listOf(60, 62)), "semitono-tono")
        out += q("int-3M", 4, "Intervalos", "Do–Mi es una 3.ª…", "Mayor (4 semitonos)", listOf("Menor (3 semitonos)", "Justa (5 semitonos)"), "De Do a Mi hay 4 semitonos: 3.ª mayor. Con Mi♭ habría 3: 3.ª menor.", Fig.Keys(60, 71, listOf(60, 64)), "mayor-menor")
        out += q("int-3m", 4, "Intervalos", "La–Do es una 3.ª…", "Menor (3 semitonos)", listOf("Mayor (4 semitonos)", "Justa (5 semitonos)"), "De La a Do hay 3 semitonos: 3.ª menor.", Fig.Keys(65, 77, listOf(69, 72)), "mayor-menor")
        out += q("int-5J", 4, "Intervalos", "¿Cuántos semitonos tiene una 5.ª justa (Do–Sol)?", "7", listOf("5", "6", "8"), "De Do a Sol hay 7 semitonos. Es el intervalo que enmarca los acordes mayores y menores.", Fig.Keys(60, 71, listOf(60, 67)), "intervalos")
        out += q("int-tritono", 5, "Intervalos", "Fa–Si es una 4.ª…", "Aumentada", listOf("Justa", "Disminuida"), "De Fa a Si hay 6 semitonos (tres tonos): 4.ª aumentada o tritono. Las demás 4.as entre teclas blancas son justas, con 5.", Fig.Staff('t', "F4w B4w"), "intervalos")
        return out
    }

    // ------------------------------------------------------------------ alteraciones
    private fun accidentals() = listOf(
        q("sostenido", 3, "Alteraciones", "¿Qué hace un sostenido (♯)?", "Sube la nota un semitono", listOf("Baja la nota un semitono", "Sube la nota un tono", "Alarga la nota"), "Sostenido: un semitono más arriba, la tecla siguiente a la derecha.", Fig.Staff('t', "F#4w"), "alteraciones"),
        q("bemol", 3, "Alteraciones", "¿Qué hace un bemol (♭)?", "Baja la nota un semitono", listOf("Sube la nota un semitono", "Baja la nota un tono", "Acorta la nota"), "Bemol: un semitono más abajo, la tecla anterior a la izquierda.", Fig.Staff('t', "Bb4w"), "alteraciones"),
        q("becuadro", 3, "Alteraciones", "¿Qué hace un becuadro (♮)?", "Anula el sostenido o el bemol", listOf("Sube la nota un semitono", "Baja la nota un semitono", "Repite la nota"), "Becuadro: la nota vuelve a ser natural.", null, "alteraciones"),
        q("alt-duracion", 3, "Alteraciones", "Una alteración escrita delante de una nota vale…", "Hasta el final del compás", listOf("Solo para esa nota", "Hasta el final de la pieza", "Hasta el final de la línea"), "Vale para esa misma nota hasta la barra siguiente. Las de la armadura, en cambio, valen siempre.", Fig.Staff('t', "F#4q G4q F4q G4q | F4w", meter = "4/4"), "alteraciones"),
        q("enarm-1", 4, "Alteraciones", "¿Qué otra nota es la misma tecla que Fa♯?", "Sol♭", listOf("Mi♯", "Sol♯", "La♭"), "Fa♯ y Sol♭ son la misma tecla negra con dos nombres.", Fig.Keys(60, 71, listOf(66)), "alteraciones"),
        q("enarm-2", 4, "Alteraciones", "¿Qué otra nota es la misma tecla que Si♭?", "La♯", listOf("Do♭", "Sol♯", "La♭"), "Si♭ y La♯ son la misma tecla negra con dos nombres.", Fig.Keys(60, 71, listOf(70)), "alteraciones"),
        q("negra-fa", 3, "Alteraciones", "¿Cuál es la tecla marcada?", "Fa♯", listOf("Sol♯", "Do♯", "Si♭"), "Es la primera negra del grupo de tres: Fa♯ (o Sol♭).", Fig.Keys(60, 71, listOf(66)), "alteraciones"),
        q("negra-si", 3, "Alteraciones", "¿Cuál es la tecla marcada?", "Si♭", listOf("Fa♯", "Mi♭", "Do♯"), "Es la última negra del grupo de tres: Si♭ (o La♯).", Fig.Keys(60, 71, listOf(70)), "alteraciones"),
    )

    // ------------------------------------------------------------------ armaduras
    private fun keys(): List<TheoryQuestion> {
        val maj = mapOf(-4 to "La♭ mayor", -3 to "Mi♭ mayor", -2 to "Si♭ mayor", -1 to "Fa mayor", 0 to "Do mayor", 1 to "Sol mayor", 2 to "Re mayor", 3 to "La mayor", 4 to "Mi mayor")
        val min = mapOf(-4 to "Fa menor", -3 to "Do menor", -2 to "Sol menor", -1 to "Re menor", 0 to "La menor", 1 to "Mi menor", 2 to "Si menor", 3 to "Fa♯ menor", 4 to "Do♯ menor")
        val sharps = listOf("Fa♯", "Do♯", "Sol♯", "Re♯"); val flats = listOf("Si♭", "Mi♭", "La♭", "Re♭")
        val out = mutableListOf<TheoryQuestion>()
        for ((f, name) in maj) {
            val lv = when (Math.abs(f)) { 0, 1 -> 3; 2 -> 4; else -> 5 }
            val near = listOf(1, -1, 2, -2, 0, 3, -3).filter { it != f }.sortedBy { Math.abs(it - f) }.take(3)
            val why = when {
                f == 0 -> "Sin alteraciones en la armadura: Do mayor (o La menor)."
                f == 1 -> "Un sostenido, Fa♯: Sol mayor. Truco: con sostenidos, la tonalidad mayor está un semitono por encima del último."
                f > 1 -> "Lleva ${sharps.take(f).joinToString(", ")}. La tonalidad mayor está un semitono por encima del último sostenido: $name."
                f == -1 -> "Un solo bemol, Si♭: Fa mayor. Es la que hay que saberse de memoria."
                else -> "Lleva ${flats.take(-f).joinToString(", ")}. La tonalidad mayor es la del penúltimo bemol: $name."
            }
            out += q("arm-$f", lv, "Armaduras", "¿Qué tonalidad mayor tiene esta armadura?", name, near.map { maj.getValue(it) }, why, Fig.Staff('t', "", fifths = f), "armadura")
            out += q("arm-m$f", lv + 1, "Armaduras", "¿Qué tonalidad menor tiene esta armadura?", min.getValue(f), near.map { min.getValue(it) },
                "Es la relativa menor de $name: se encuentra una 3.ª menor (3 semitonos) por debajo. ${min.getValue(f)}.", Fig.Staff('t', "", fifths = f), "armadura")
        }
        out += q("arm-para-que", 3, "Armaduras", "Hay un Fa♯ en la armadura. ¿Qué notas Fa se tocan sostenidas?", "Todas, en cualquier octava", listOf("Solo las de la 5.ª línea", "Solo la primera de cada compás", "Ninguna, es un adorno"),
            "La armadura vale para toda la pieza y para todas las octavas, salvo que haya un becuadro.", Fig.Staff('t', "F4q A4q F5q D5q", fifths = 1), "armadura")
        out += q("arm-orden-s", 4, "Armaduras", "¿Cuál es siempre el primer sostenido de la armadura?", "Fa♯", listOf("Do♯", "Sol♯", "Si♯"), "El orden es Fa, Do, Sol, Re, La, Mi, Si.", null, "armadura")
        out += q("arm-orden-b", 4, "Armaduras", "¿Cuál es siempre el primer bemol de la armadura?", "Si♭", listOf("Mi♭", "Fa♭", "La♭"), "El orden es Si, Mi, La, Re, Sol, Do, Fa: el de los sostenidos al revés.", null, "armadura")
        return out
    }

    // ------------------------------------------------------------------ escalas y acordes
    private fun scalesAndChords() = listOf(
        q("escala-mayor", 3, "Escalas", "En la escala mayor, ¿entre qué grados están los semitonos?", "3–4 y 7–8", listOf("1–2 y 5–6", "2–3 y 6–7", "4–5 y 7–8"), "Tono, tono, semitono, tono, tono, tono, semitono. En Do: Mi–Fa y Si–Do.", null, "escala-mayor"),
        q("escala-sol", 3, "Escalas", "¿Qué alteración lleva la escala de Sol mayor?", "Fa♯", listOf("Si♭", "Do♯", "Ninguna"), "Hace falta Fa♯ para que entre la 7.ª y la 8.ª nota haya un semitono.", Fig.Staff('t', "G4q A4q B4q C5q D5q E5q F#5q G5q"), "escala-mayor"),
        q("escala-fa", 3, "Escalas", "¿Qué alteración lleva la escala de Fa mayor?", "Si♭", listOf("Fa♯", "Mi♭", "Ninguna"), "Hace falta Si♭ para que entre la 3.ª y la 4.ª nota haya un semitono.", Fig.Staff('t', "F4q G4q A4q Bb4q C5q D5q E5q F5q"), "escala-mayor"),
        q("sensible", 4, "Escalas", "En la escala de La menor armónica, ¿qué nota se sube?", "Sol (Sol♯)", listOf("Do (Do♯)", "Fa (Fa♯)", "Re (Re♯)"), "Se sube el 7.º grado, la sensible, para que «tire» hacia La.", Fig.Staff('t', "A4q B4q C5q D5q E5q F5q G#5q A5q")),
        q("relativa-do", 4, "Escalas", "¿Cuál es la relativa menor de Do mayor?", "La menor", listOf("Do menor", "Mi menor", "Re menor"), "Comparten armadura. La relativa menor está una 3.ª menor por debajo.", null, "armadura"),
        q("acorde-do", 3, "Acordes", "¿Qué notas forman el acorde de Do mayor?", "Do – Mi – Sol", listOf("Do – Fa – La", "Do – Re – Mi", "Do – Mi – La"), "Una sí, una no: Do, (Re), Mi, (Fa), Sol.", Fig.Staff('t', "C4+E4+G4w"), "acorde-do"),
        q("acorde-sol", 3, "Acordes", "¿Qué notas forman el acorde de Sol mayor?", "Sol – Si – Re", listOf("Sol – La – Si", "Sol – Do – Mi", "Sol – Si – Mi"), "Una sí, una no desde Sol: Sol, Si, Re.", Fig.Staff('t', "G4+B4+D5w"), "acordes-basicos"),
        q("acorde-fa", 3, "Acordes", "¿Qué notas forman el acorde de Fa mayor?", "Fa – La – Do", listOf("Fa – Sol – La", "Fa – Si – Re", "Fa – La – Re"), "Una sí, una no desde Fa: Fa, La, Do.", Fig.Staff('t', "F4+A4+C5w"), "acordes-basicos"),
        q("acorde-lam", 3, "Acordes", "¿Qué notas forman el acorde de La menor?", "La – Do – Mi", listOf("La – Do – Fa", "La – Re – Fa", "La – Si – Do"), "Una sí, una no desde La: La, Do, Mi.", Fig.Staff('t', "A4+C5+E5w"), "acordes-basicos"),
        q("mayor-menor", 4, "Acordes", "Para convertir Do mayor en Do menor hay que…", "Bajar el Mi a Mi♭", listOf("Subir el Sol a Sol♯", "Bajar el Do a Si", "Subir el Mi a Fa"), "Solo cambia la 3.ª: baja un semitono y el acorde pasa de alegre a triste.", null, "mayor-menor"),
        q("grados-ppales", 3, "Acordes", "En Do mayor, ¿cuáles son los acordes I, IV y V?", "Do, Fa y Sol", listOf("Do, Re y Mi", "Do, Mi y Sol", "La, Re y Mi"), "Se construyen sobre la 1.ª, la 4.ª y la 5.ª nota de la escala: Do, Fa y Sol.", null, "grados"),
        q("grado-v", 4, "Acordes", "¿Qué acorde crea tensión y pide volver al I?", "El V", listOf("El IV", "El vi", "El propio I"), "El V contiene la sensible, que tira hacia la tónica. V–I es la cadencia perfecta.", null, "grados"),
        q("v-de-sol", 5, "Acordes", "¿Cuál es el acorde V en Sol mayor?", "Re mayor", listOf("Do mayor", "La menor", "Si menor"), "La 5.ª nota de Sol mayor es Re: Re, Fa♯, La.", null, "grados"),
        q("inversion-1", 4, "Acordes", "Este acorde de Do tiene el Mi abajo. ¿En qué estado está?", "1.ª inversión", listOf("Estado fundamental", "2.ª inversión"), "Fundamental: Do abajo. 1.ª inversión: Mi abajo. 2.ª inversión: Sol abajo.", Fig.Staff('t', "E4+G4+C5w"), "inversiones"),
        q("inversion-2", 4, "Acordes", "Este acorde de Do tiene el Sol abajo. ¿En qué estado está?", "2.ª inversión", listOf("Estado fundamental", "1.ª inversión"), "Fundamental: Do abajo. 1.ª inversión: Mi abajo. 2.ª inversión: Sol abajo.", Fig.Staff('t', "G4+C5+E5w"), "inversiones"),
        q("septima-dom", 5, "Acordes", "¿Qué nota se añade a Sol–Si–Re para tener la séptima de dominante de Do?", "Fa", listOf("Fa♯", "Mi", "La"), "Sol7 = Sol, Si, Re, Fa. La 7.ª es menor: 10 semitonos.", null, "septima"),
        q("cad-plagal", 6, "Acordes", "El paso IV–I al final de una frase es una cadencia…", "Plagal", listOf("Perfecta", "Rota", "Semicadencia"), "V–I es perfecta (o auténtica), IV–I plagal, V–vi rota, y acabar en V es semicadencia.", null, "grados"),
        q("cad-rota", 6, "Acordes", "El V espera al I, pero llega el vi. Es una cadencia…", "Rota", listOf("Plagal", "Perfecta", "Semicadencia"), "La cadencia rota engaña al oído: V–vi en lugar de V–I.", null, "grados"),
        q("trino", 5, "Adornos", "«tr» sobre una nota pide…", "Alternarla rápido con la nota de arriba", listOf("Tocarla tres veces", "Alternarla con la nota de abajo, una vez", "Alargarla"), "Es un trino. En el Barroco suele empezar por la nota de arriba.", null, "ornamentos"),
    )

    // ------------------------------------------------------------------ cifrado (Piano moderno)
    private fun chordNames(): List<TheoryQuestion> {
        val c = listOf("C" to "Do", "D" to "Re", "E" to "Mi", "F" to "Fa", "G" to "Sol", "A" to "La", "B" to "Si")
        return c.map { (l, es) -> q("cif-$l", 1, CIFRADO, "En un cancionero, ¿qué acorde es «$l»?", "$es mayor", c.filter { it.first != l }.let { o -> listOf(o[(l[0] - 'A') % 6], o[(l[0] - 'A' + 2) % 6], o[(l[0] - 'A' + 4) % 6]) }.map { "${it.second} mayor" },
            "«$l» es $es. Se cuentan desde La: A = La, B = Si, C = Do, D = Re, E = Mi, F = Fa, G = Sol.", null, "cifrado") } + listOf(
            q("cif-m", 1, CIFRADO, "¿Qué significa la «m» de «Am»?", "Que el acorde es menor", listOf("Que es mayor", "Que se toca a media voz", "Que se toca con la mano izquierda"), "Am = La menor. Sin nada detrás, el acorde es mayor.", null, "cifrado"),
            q("cif-7", 3, CIFRADO, "¿Qué notas tiene «G7»?", "Sol – Si – Re – Fa", listOf("Sol – Si – Re", "Sol – Si – Re – Fa♯", "Sol – Do – Re"), "El 7 añade la séptima menor: Fa.", null, "septima"),
            q("cif-barra", 3, CIFRADO, "¿Qué significa «C/E»?", "Acorde de Do con Mi en el bajo", listOf("Tocar Do o Mi, a elegir", "Primero Do y luego Mi", "Acorde de Mi con Do en el bajo"), "Lo que va detrás de la barra es la nota del bajo.", null, "cifrado"),
        )
    }
    /** Tema que solo sale a quien sigue «Piano moderno». */
    const val CIFRADO = "Cifrado"
}
