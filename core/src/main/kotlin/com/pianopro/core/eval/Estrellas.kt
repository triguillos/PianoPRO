package com.pianopro.core.eval

import com.pianopro.core.curriculum.ModernCourse
import com.pianopro.core.curriculum.Piece
import com.pianopro.core.curriculum.PieceSource
import com.pianopro.core.curriculum.UnitCourses
import com.pianopro.core.curriculum.stageBase
import com.pianopro.core.model.Hand
import com.pianopro.core.model.Score
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.ln1p
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Dificultad de una obra en estrellas, de 1 a 10: cada una equivale, más o menos, a un curso de conservatorio (1 a 4, Enseñanzas
 * Básicas; 5 a 10, Profesionales). Las obras que salen en los programas de los conservatorios llevan las de su curso ([delPrograma]) y
 * las demás se calculan con sus notas.
 *
 * No es [Exigencia], que decide cuántos fallos se admiten: aquella mide lo fácil que es fallar una nota y esta, el nivel de la obra.
 */
object Estrellas {
    const val MAX = 10

    /**
     * Lo que se mira de una partitura. Casi todo se mide en pasajes de 8 segundos y vale el de los más exigentes (el que supera a ocho
     * de cada diez): así una pieza corta no sale fácil por ser corta, ni una larga difícil por ser larga.
     */
    class Rasgos(
        /** Notas por segundo, las dos manos juntas. */ val notasPorSegundo: Double,
        /** Ataques por segundo de la mano que más toca. */ val manoRapida: Double,
        /** Ataques por segundo de la mano que menos toca. */ val manoLenta: Double,
        /** Velocidad de los saltos más rápidos, en semitonos por segundo. */ val salto: Double,
        /** Semitonos que abarca la mano en sus posiciones más abiertas. */ val apertura: Double,
        /** Notas de cada ataque, de media. */ val grosor: Double,
        /** Parte de las notas en teclas negras. */ val negras: Double,
        /** Parte de los ataques en los que la misma mano sostiene otra nota: varias voces en una mano. */ val voces: Double,
        /** Cambios de posición de la mano por segundo. */ val posiciones: Double,
        /** Semitonos que recorre una mano dentro del pasaje. */ val recorrido: Double,
        /** Parte de las notas que no son de la escala. */ val alteradas: Double,
        /** Segundos entre ataques en los momentos más rápidos. */ val hueco: Double,
        /** Teclas distintas en toda la obra. */ val teclas: Int,
        val notas: Int,
    )

    private class Ataque(val s: Double, val alturas: List<Int>, val fin: Double)

    private fun percentil(v: List<Double>, p: Double) = if (v.isEmpty()) 0.0 else v.sorted()[((v.size - 1) * p).roundToInt()]

    fun rasgos(score: Score): Rasgos {
        val notes = score.notes
        fun key(b: Double) = Math.round(b * 48)
        fun sec(b: Double) = score.beatToMs(b) / 1000.0
        val hands = Hand.entries.map { h ->
            notes.filter { it.hand == h }.groupBy { key(it.startBeat) }.toSortedMap().map { (k, g) ->
                Ataque(sec(k / 48.0), g.map { it.pitch }.distinct().sorted(), sec(g.maxOf { it.startBeat + it.durationBeats }))
            }
        }
        val start = sec(notes.minOf { it.startBeat })
        val end = max(start + 1.0, sec(notes.maxOf { it.startBeat }))
        val window = (end - start).coerceIn(1.5, 8.0)
        val passages = ArrayList<DoubleArray>()
        var from = start
        while (from == start || from + window <= end + 2.0) {
            passage(hands.map { h -> h.filter { it.s >= from - 1e-6 && it.s < from + window } }, window)?.let { passages += it }
            from += 4.0
        }
        fun hard(i: Int) = percentil(passages.map { it[i] }, 0.8)
        val histogram = IntArray(12).also { h -> notes.forEach { h[it.pitch % 12]++ } }
        val inScale = (0..11).maxOf { r -> MAJOR.sumOf { histogram[(it + r) % 12] } }
        val onsets = notes.map { key(it.startBeat) }.distinct().sorted()
        return Rasgos(
            notasPorSegundo = hard(0), manoRapida = hard(1), manoLenta = hard(2), salto = hard(3), apertura = hard(4), grosor = hard(5),
            negras = hard(6), voces = hard(7), posiciones = hard(8), recorrido = hard(9),
            alteradas = 1.0 - inScale.toDouble() / notes.size,
            hueco = percentil(onsets.zipWithNext { a, b -> sec(b / 48.0) - sec(a / 48.0) }.filter { it > 0.02 }, 0.1),
            teclas = notes.map { it.pitch }.distinct().size, notas = notes.size,
        )
    }

    /** Los diez primeros [Rasgos] en un pasaje de [seconds] segundos, o null si casi no se toca nada en él. */
    private fun passage(hands: List<List<Ataque>>, seconds: Double): DoubleArray? {
        if (hands.flatMap { h -> h.map { Math.round(it.s * 1000) } }.distinct().size < 2) return null
        val attacks = hands.sumOf { it.size }
        val pitches = hands.flatMap { h -> h.flatMap { it.alturas } }
        val jumps = ArrayList<Double>(); val spans = ArrayList<Double>()
        var held = 0; var positions = 0
        for (h in hands) {
            var low = 0; var high = 0
            for ((i, x) in h.withIndex()) {
                val lo = x.alturas.first(); val hi = x.alturas.last()
                spans += (hi - lo).toDouble()
                if (i == 0) { low = lo; high = hi; continue }
                // La mano cambia de posición cuando lo tocado sin moverla pasaría de una sexta
                if (max(high, hi) - min(low, lo) > 9) { positions++; low = lo; high = hi } else { low = min(low, lo); high = max(high, hi) }
                val before = h[i - 1]
                jumps += max(0.0, abs(x.alturas.average() - before.alturas.average()) - 4.0) / max(0.08, x.s - before.s)
                if (before.fin - x.s > max(0.08, 0.12 * max(0.1, before.fin - before.s))) held++
            }
        }
        return doubleArrayOf(
            pitches.size / seconds, hands.maxOf { it.size } / seconds, hands.minOf { it.size } / seconds, percentil(jumps, 0.9), percentil(spans, 0.85),
            pitches.size.toDouble() / attacks, pitches.count { it % 12 in BLACK }.toDouble() / pitches.size, held.toDouble() / attacks, positions / seconds,
            hands.maxOf { h -> if (h.isEmpty()) 0 else h.maxOf { it.alturas.last() } - h.minOf { it.alturas.first() } }.toDouble(),
        )
    }

    private val BLACK = setOf(1, 3, 6, 8, 10)
    private val MAJOR = listOf(0, 2, 4, 5, 7, 9, 11)

    /** Lo que suma un rasgo: nada hasta el primer corte de [x] y, en cada tramo, su parte de [w]. */
    private class Peso(private val x: DoubleArray, private val w: DoubleArray) {
        fun de(v: Double): Double = w.indices.sumOf { i -> w[i] * ((v - x[i]) / (x[i + 1] - x[i])).coerceIn(0.0, 1.0) }
    }
    private fun peso(vararg x: Double) = Peso(x.copyOfRange(0, 4), x.copyOfRange(4, 7))

    // Cuatro cortes y lo que suma cada uno de los tres tramos. Las velocidades y las cuentas, en logaritmo
    private const val BASE = 0.8996
    private val NOTAS_POR_SEGUNDO = peso(1.1787, 2.0314, 2.5840, 3.2533, 0.0000, 0.1170, 0.0000)
    private val MANO_RAPIDA = peso(0.7538, 1.4759, 2.0314, 2.5455, 0.0000, 0.0000, 0.5316)
    private val MANO_LENTA = peso(0.4055, 1.0986, 1.5315, 2.2109, 0.0000, 0.1078, 0.4530)
    private val SALTO = peso(0.0000, 2.3979, 3.4965, 4.4858, 0.0000, 0.0000, 0.0512)
    private val APERTURA = peso(0.0000, 0.0010, 8.0000, 12.0000, 0.0000, 0.0000, 0.2986)
    private val GROSOR = peso(1.0000, 1.1711, 1.5152, 2.6000, 0.0000, 0.0041, 0.0715)
    private val NEGRAS = peso(0.0000, 0.2646, 0.4938, 0.8000, 0.0000, 0.1730, 0.4907)
    private val VOCES = peso(0.0000, 0.0129, 0.1333, 0.3543, 0.4734, 0.3120, 0.5196)
    private val POSICIONES = peso(0.0000, 0.8109, 1.3218, 2.3514, 0.1204, 0.3541, 0.3993)
    private val RECORRIDO = peso(7.0000, 22.0000, 32.0000, 51.0000, 0.0000, 0.0000, 0.2924)
    private val ALTERADAS = peso(0.0000, 0.0828, 0.1625, 0.3443, 0.2531, 0.5835, 0.0000)
    private val HUECO = peso(0.5108, 1.6518, 2.3026, 3.1773, 0.0393, 0.2455, 0.0000)
    private val TECLAS = peso(10.0000, 37.0000, 54.0000, 77.5000, 1.0795, 1.0758, 0.5900)
    private val NOTAS = peso(4.0943, 6.2823, 7.3969, 8.8481, 0.8306, 1.0328, 0.5583)

    /**
     * Dificultad con decimales, sin limitar. Los pesos están ajustados con unas 780 partituras y el curso en que las ponen los programas
     * de tres conservatorios (Montoro, La Rioja y Cullera), listas de exámenes oficiales y la Escuela de la app. En las
     * obras de esos programas, sin haberlas visto al ajustar, se queda a un curso como mucho en el 82 % y a dos en el 98 %, y no
     * puntúa a la baja ni las cortas. Ningún peso es negativo: más deprisa, más saltos o más notas no restan.
     */
    fun valor(score: Score): Double {
        if (score.notes.size < 2) return 1.0
        val f = rasgos(score)
        val v = BASE + NOTAS_POR_SEGUNDO.de(ln1p(f.notasPorSegundo)) + MANO_RAPIDA.de(ln1p(f.manoRapida)) + MANO_LENTA.de(ln1p(f.manoLenta)) +
            SALTO.de(ln1p(f.salto)) + APERTURA.de(f.apertura) + GROSOR.de(f.grosor) + NEGRAS.de(f.negras) + VOCES.de(f.voces) +
            POSICIONES.de(ln1p(f.posiciones)) + RECORRIDO.de(f.recorrido) + ALTERADAS.de(f.alteradas) +
            (if (f.hueco <= 0.0) 0.0 else HUECO.de(-ln(max(0.04, f.hueco)))) + TECLAS.de(f.teclas.toDouble()) + NOTAS.de(ln1p(f.notas.toDouble()))
        // Un trozo de unos segundos no llega a ser una obra difícil, por muy denso que sea: con 60 notas, 2,5 como mucho
        return min(v, 1.5 + f.notas / 60.0)
    }

    fun redondear(valor: Double): Int = valor.roundToInt().coerceIn(1, MAX)
    fun de(score: Score): Int = redondear(valor(score))

    /** Las estrellas de una obra con arreglo: las suyas, menos lo que el arreglo le quita según el cálculo. */
    fun conArreglo(curso: Int, original: Double, arreglada: Double): Int = redondear(curso - max(0.0, original - arreglada))

    /** «1.º de Enseñanzas Básicas» … «6.º de Enseñanzas Profesionales». */
    fun curso(estrellas: Int): String = if (estrellas <= 4) "$estrellas.º de Enseñanzas Básicas" else "${estrellas - 4}.º de Enseñanzas Profesionales"

    /** Los ejercicios técnicos (también los de «Piano moderno»), los de oído y los estudios a medida no son obras: no llevan estrellas. */
    fun aplica(p: Piece): Boolean = when (p.source) {
        is PieceSource.Tecnica, is PieceSource.Oido, is PieceSource.AMedida -> false
        else -> !ModernCourse.esEjercicio(p)
    }

    /** La misma obra puede estar en varios cursos con ids distintos: se reconoce por su partitura, si está entera y a dos manos. */
    private fun obra(p: Piece): String? = when (val s = p.source) {
        is PieceSource.Mutopia -> "mutopia-${s.id}"
        is PieceSource.Repertorio -> if (s.from == null && s.hand == null) "repertorio-${s.file}" else null
        else -> null
    }

    private val cursos: Map<String, Int> by lazy {
        val m = HashMap<String, Int>()
        for ((i, c) in UnitCourses.all.filter { it.id != ModernCourse.ID }.withIndex()) for (u in c.units) for (item in u.step.items) for (p in item.options)
            if (aplica(p)) for (k in listOfNotNull(stageBase(p.id), obra(p))) m.merge(k, max(1, i), ::min)
        m
    }

    /** Curso de la Escuela en que se estudia la obra, en estrellas (el primero, si está en varios), o null si no es de la Escuela. */
    fun deLaEscuela(p: Piece): Int? = obra(p)?.let { cursos[it] } ?: cursos[stageBase(p.id)]

    /**
     * Curso en que se estudia cada obra según los programas de los conservatorios de Montoro (2025-26), La Rioja, Cullera (2024-25),
     * Altea, Elda, Santander, Guadalajara, Torre del Mar, Ciudad Real y la Lapurísima de Valencia. De cada uno cuenta el primer curso en
     * que la pone; si no coinciden, vale el del medio, y el menor de los dos del medio si son pares: así nunca sale un curso en que no
     * la pone nadie. El Vals en La menor de Chopin va en 3.º: lo pide la prueba de acceso a 4.º
     * de Cazalla de la Sierra y se estudia en ese curso. No están las que solo salen dentro de una suite o un álbum enteros.
     * «Para niños» de Bartók (Montoro, La Rioja, Cazalla, Elda, Santander, Altea, Cáceres, Cullera, Salamanca y Burgos) sigue la misma regla, menos el
     * n.º 2, que se queda en 1.º como en Cazalla, y los minuetos KV 1 y KV 2 van en 2.º (Cullera, Salamanca y Almería).
     */
    private val programa: Map<String, Int> = mapOf(
        1 to "bartok-pn-02 berens-70-01 czerny-139-1 czerny-139-2 lemoine-37-01 lemoine-37-02",
        2 to "bach-anh132 bartok-pn-01 bartok-pn-04 bartok-pn-09 bartok-pn-11 bartok-pn-15 bartok-pn-17 bartok-pn-18 bartok-pn-22 clementi-36-1 clementi-36-1-vivace czerny-599-63 czerny-599-69 mozart-kv1 mozart-kv3 tchaikovsky-39-06 " +
            "tchaikovsky-39-09",
        3 to "bach-anh122 bartok-pn-08 bartok-pn-10 bartok-pn-19 bartok-pn-23 bartok-pn-26 bartok-pn-27 bertini-29-03 chopin-vals-la-menor czerny-849-26 grieg-arietta haydn-sonata-sol-xvi8 lemoine-37-04 " +
            "lemoine-37-05 lemoine-37-07 lemoine-37-12 lemoine-37-14 lemoine-37-17 lemoine-37-39 lemoine-37-50 " +
            "tchaikovsky-39-10",
        4 to "bach-bwv933 bach-bwv935 bach-bwv936 bertini-29-01 bertini-29-04 czerny-299-01 czerny-299-02 czerny-299-04 " +
            "grieg-melodia-popular tchaikovsky-39-18 tchaikovsky-39-21 tchaikovsky-vals-39",
        5 to "czerny-299-03 czerny-299-05 czerny-299-06 czerny-299-07 czerny-299-08 czerny-299-09 czerny-299-10 " +
            "debussy-petit-negre mendelssohn-gondola-19-6 tchaikovsky-octubre",
        6 to "chopin-vals-64-2 czerny-740-07 debussy-gradus debussy-jimbo debussy-pastorcillo grieg-hoja-album-iv2 " +
            "haydn-sonata-mi-menor-xvi34 mendelssohn-19-1 mendelssohn-19-3 mendelssohn-30-1 scarlatti-k27",
        7 to "bach-bwv854-fuga bach-bwv854-preludio cramer-16 czerny-740-01 czerny-740-02 czerny-740-03 czerny-740-04 " +
            "czerny-740-05 czerny-740-08 grieg-mariposa scarlatti-k247",
        8 to "albeniz-asturias beethoven-claro-luna-1 brahms-116-4 chopin-polonesa-26-1 czerny-740-06 czerny-740-50 " +
            "debussy-catedral debussy-passepied mozart-sonata-k570-1 ravel-pavane",
        9 to "chopin-10-06 chopin-nocturno-15-2 debussy-minstrels",
        10 to "albeniz-lavapies albeniz-rondena albeniz-triana beethoven-claro-luna-3 beethoven-tempestad-3 chopin-10-04 " +
            "chopin-10-08 chopin-10-10 chopin-10-11 chopin-25-03 chopin-25-05 chopin-25-12 chopin-nocturno-48-1 " +
            "chopin-vals-18 mozart-k310-1 ravel-sonatina",
    ).flatMap { (n, files) -> files.split(' ').map { "$it.mid" to n } }.toMap()

    /**
     * Las de Mutopia, por su número de ficha: el curso de la Escuela en que se estudian, si algún conservatorio las pone en ese curso. Las que
     * aquí van antes que en todos los programas no están, y se calculan.
     */
    private val programaMutopia: Map<Int, Int> = mapOf(
        1 to "79 202 647 651 653",
        2 to "74 75 76 77 203 214 215 216 218 219 221 650 782 1014 1016 1612 1613 1615 1770 2060 2068 2073 2077 2078 " +
            "2079 2083 2085",
        3 to "37 38 39 217 220 222 223 224 225 227 228 229 230 232 233 234 493 655 659 663 675 676 687 691 " +
            "783 786 1028 1806 2032 2080 2194",
        4 to "40 61 67 72 354 468 470 472 662 692 776 777 784 787 794 2035 2130",
        5 to "58 59 62 63 68 140 142 173 355 365 366 372 374 469 912 913 998 1007 1023 1027",
        6 to "141 143 144 172 175 200 210 211 212 504 509 511 2034 2162 2171 2172",
        7 to "23 145 176 185 186 187 204 205 206 213 463 471 482 538 550 582 955 956 957 988 1171 1398 1590 1647 " +
            "1777 1778 1896 1941 1994 2214",
        8 to "108 535 545 546 604 613 614 963 964 1045 1193 1211 1276 1277 1379 1496 1551 1552 1650 1654 1895 2014 2070 2159 " +
            "2233",
        9 to "9 316 484 561 569 778 779 805 806 992 993 994 1192 1194 1689 1693 1958 2001 2221",
        10 to "295 296 299 356 357 358 486 489 670 743 914 926 974 1509 1510 1990 2049",
    ).flatMap { (n, ids) -> ids.split(' ').map { it.toInt() to n } }.toMap()

    /** Un curso en que ponen la obra los conservatorios, en estrellas, o null si no está en sus programas o se toca con una sola mano. */
    fun delPrograma(p: Piece): Int? = when (val s = p.source) {
        is PieceSource.Repertorio -> if (s.hand == null) programa[s.file] else null
        is PieceSource.Mutopia -> programaMutopia[s.id]
        else -> null
    }

    /** Obras de los programas, por su fichero: con su [Firma] se reconocen también cuando son una canción importada. */
    val conocidas: Map<String, Int> get() = programa

    /** Cómo empieza una obra (las notas más agudas de sus primeros ataques) y cuántas tiene. Sirve para saber si dos partituras son la misma obra. */
    class Firma(private val inicio: List<Int>, private val notas: Int) {
        /** El mismo comienzo, en cualquier tono y con alguna nota distinta, y casi las mismas notas: una versión más fácil no cuenta. */
        fun esLaMisma(o: Firma): Boolean = inicio.size == LARGO && o.inicio.size == LARGO &&
            min(notas, o.notas) >= 0.85 * max(notas, o.notas) && distancia(inicio, o.inicio) <= LARGO / 6

        private fun distancia(a: List<Int>, b: List<Int>): Int {
            var row = IntArray(b.size + 1) { it }
            for (i in a.indices) {
                val next = IntArray(b.size + 1); next[0] = i + 1
                for (j in b.indices) next[j + 1] = minOf(row[j + 1] + 1, next[j] + 1, row[j] + if (a[i] == b[j]) 0 else 1)
                row = next
            }
            return row[b.size]
        }
        companion object { const val LARGO = 30 }
    }

    fun firma(score: Score): Firma {
        val top = score.notes.groupBy { Math.round(it.startBeat * 48) }.toSortedMap().values.map { g -> g.maxOf { it.pitch } }
        return Firma(top.take(Firma.LARGO + 1).zipWithNext { a, b -> b - a }, score.notes.size)
    }

    /** Lo que el cálculo tiene que pasar del curso para sumar una estrella. Se equivoca en un curso a menudo: pasarse por uno justo no dice nada. */
    private const val MARGEN = 1.3

    /** Las estrellas de una obra de la Escuela que no está en los programas: su [curso], y una más si el cálculo lo pasa claramente ([MARGEN]). */
    fun conCurso(curso: Int, valor: Double): Int = redondear(max(curso.toDouble(), curso + (valor - curso - MARGEN + 1) / 2))

    /** Qué la hace difícil, de lo que más pesa a lo que menos (tres cosas como mucho). */
    fun motivos(score: Score): List<String> {
        if (score.notes.size < 2) return listOf("Tiene muy pocas notas.")
        val f = rasgos(score)
        val found = listOfNotNull(
            // Cada motivo sale cuando pasa de lo que tienen ocho de cada diez obras, o de lo que exige técnica propia
            (0.13 / max(0.04, f.hueco)).let { if (f.hueco > 0 && it >= 1) it to "Pasajes rápidos: unas ${(1 / max(0.04, f.hueco)).roundToInt()} notas por segundo." else null },
            (ln1p(f.salto) / 3.8).let { if (it >= 1) it to "Saltos rápidos de la mano por el teclado." else null },
            (f.posiciones / 3.0).let { if (it >= 1) min(it, 1.6) to "La mano cambia mucho de posición." else null },
            (f.apertura / 10).let { if (it >= 1) it to "Mano abierta: intervalos y acordes de ${if (f.apertura >= 12) "octava o más" else "séptima o más"}." else null },
            (f.grosor / 2.0).let { if (it >= 1) min(it, 1.8) to "Muchos acordes." else null },
            (f.voces / 0.2).let { if (it >= 1) min(it, 1.7) to "Una mano lleva dos voces a la vez." else null },
            (f.manoLenta / 3.5).let { if (it >= 1) min(it, 1.7) to "Las dos manos tocan mucho a la vez." else null },
            (f.negras / 0.5).let { if (it >= 1) it to "Muchas teclas negras." else null },
            (f.alteradas / 0.15).let { if (it >= 1) min(it, 1.4) to "Muchas notas fuera de la escala." else null },
            (f.teclas / 58.0).let { if (it >= 1) it to "Recorre casi todo el teclado." else null },
            (f.notas / 2000.0).let { if (it >= 1) min(it, 1.3) to "Es larga: hay mucho que aprender." else null },
        ).sortedByDescending { it.first }.take(3).map { it.second }
        return found.ifEmpty { listOf(if (de(score) <= 3) "Notas sin prisa, manos sin grandes saltos y pocos acordes." else "No destaca nada en concreto: es la suma de velocidad, extensión y longitud.") }
    }
}
