package com.pianopro.core.analysis

import com.pianopro.core.accomp.KeyDetector
import com.pianopro.core.model.Hand
import com.pianopro.core.model.Score
import com.pianopro.core.model.ScoreNote
import com.pianopro.core.practice.Phrase
import com.pianopro.core.practice.PhraseFinder
import com.pianopro.core.technique.TechniqueHands
import com.pianopro.core.technique.TechniqueSpec
import com.pianopro.core.technique.TechniqueType
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Tipo de observación del profesor (la pantalla le da un color/icono distinto). */
enum class Tone { INFO, KEY, CRITICAL, TIP }

/** Una observación: texto, explicación o consejo opcional y, si se refiere a un pasaje, sus compases. */
data class Point(
    val text: String,
    val advice: String? = null,
    val fromBar: Int? = null,
    val toBar: Int? = null,
    val hand: Hand? = null,
    val tone: Tone = Tone.INFO,
    /** true: la pantalla ofrece «Practicar» esos compases. */
    val practice: Boolean = false,
    /** Ejercicio técnico relacionado (escala, arpegio, acordes) que se puede abrir. */
    val exercise: TechniqueSpec? = null,
)

data class Section(val title: String, val points: List<Point>, val intro: String? = null)

/** Acorde en un compás: nombre («Sol7»), grado («V7») y pulso donde empieza dentro de la obra. */
data class ChordLabel(val name: String, val roman: String, val beat: Double)
data class BarChords(val bar: Int, val chords: List<ChordLabel>)

data class PieceAnalysis(
    val keyName: String,
    val level: Int,
    val levelName: String,
    val summary: String,
    val sections: List<Section>,
    val chordChart: List<BarChords>,
    /** Tonalidad (para escribir bien los nombres de las notas) y frases con lo que se repite: los usa el tutor. */
    val key: PieceAnalyzer.Key? = null,
    val phrases: List<PhraseInfo> = emptyList(),
)

/** Una frase de la obra: su letra («A», «A'»), qué es («nueva», «igual», «variada», «transportada») y la frase que repite. */
data class PhraseInfo(val fromBar: Int, val toBar: Int, val label: String, val kind: String, val model: Int?)

/**
 * «Profesor»: analiza una obra a partir de sus notas, como lo haría un profesor de piano antes de dársela a un alumno.
 * Saca la tonalidad (y las modulaciones), los acordes compás a compás y sus cadencias, la forma (frases que se repiten),
 * el ritmo y la textura, los puntos clave y los pasajes difíciles (y por qué lo son), y da un plan para abordarla.
 * Todo son heurísticas sobre las notas: los MIDI no traen matices, ligaduras ni indicaciones de carácter.
 */
object PieceAnalyzer {

    // ------------------------------------------------------------------ nombres de notas
    private val LETTER = arrayOf("Do", "Re", "Mi", "Fa", "Sol", "La", "Si")
    private val LETTER_PC = intArrayOf(0, 2, 4, 5, 7, 9, 11)
    private val MAJOR_SCALE = intArrayOf(0, 2, 4, 5, 7, 9, 11)
    private val MINOR_SCALE = intArrayOf(0, 2, 3, 5, 7, 8, 10)

    /** Tonalidad con su armadura (para escribir bien los nombres de las notas). */
    data class Key(val tonic: Int, val minor: Boolean, val fifths: Int) {
        val scale: IntArray get() = (if (minor) MINOR_SCALE else MAJOR_SCALE).map { (tonic + it) % 12 }.toIntArray()
        val tonicLetter: Int get() {
            val majLetter = ((fifths * 4) % 7 + 7) % 7
            return if (minor) (majLetter + 5) % 7 else majLetter
        }
    }

    private fun accName(acc: Int) = when (acc) { -2 -> "♭♭"; -1 -> "♭"; 1 -> "#"; 2 -> "##"; else -> "" }
    private fun spellLetter(letter: Int, pc: Int): String {
        var acc = (pc - LETTER_PC[letter]).mod(12); if (acc > 6) acc -= 12
        return LETTER[letter] + accName(acc)
    }

    /** Nombre de la clase de nota [pc] escrito como corresponde en la tonalidad. */
    fun spell(pc0: Int, k: Key): String {
        val pc = pc0.mod(12)
        val sc = k.scale
        val i = sc.indexOf(pc)
        if (i >= 0) return spellLetter((k.tonicLetter + i) % 7, pc)
        if (k.minor && pc == (k.tonic + 11) % 12) return spellLetter((k.tonicLetter + 6) % 7, pc)   // sensible
        if (k.minor && pc == (k.tonic + 9) % 12) return spellLetter((k.tonicLetter + 5) % 7, pc)    // 6.º de la menor melódica
        // Una tecla blanca ajena a la escala se llama por su nombre: Mi natural en Do menor no es Fa♭
        if (abs(k.fifths) <= 5 && pc in LETTER_PC) return LETTER[LETTER_PC.indexOf(pc)]
        val below = sc.indexOf((pc + 11) % 12)
        val above = sc.indexOf((pc + 1) % 12)
        return if (k.fifths >= 0 && below >= 0) spellLetter((k.tonicLetter + below) % 7, pc)
        else if (above >= 0) spellLetter((k.tonicLetter + above) % 7, pc)
        else spellLetter((k.tonicLetter + below.coerceAtLeast(0)) % 7, pc)
    }

    fun noteName(pitch: Int, k: Key): String = spell(pitch, k) + (floor(pitch / 12.0).toInt() - 1)

    private fun keyName(k: Key) = spell(k.tonic, k) + if (k.minor) " menor" else " mayor"

    private fun keyFromTonic(tonic: Int, minor: Boolean): Key {
        val majorPc = if (minor) (tonic + 3) % 12 else tonic
        var f = (majorPc * 7).mod(12)   // quintas de 0..11
        if (f > 5) f -= 12              // entre -6 (Sol♭) y 5 (Si)
        return Key(tonic, minor, f)
    }

    private fun keyFromFifths(f: Int, minor: Boolean): Key {
        val majorPc = (f * 7).mod(12)
        return Key(if (minor) (majorPc + 9) % 12 else majorPc, minor, f)
    }

    private fun corr(a: DoubleArray, b: DoubleArray): Double {
        val ma = a.average(); val mb = b.average()
        var n = 0.0; var da = 0.0; var db = 0.0
        for (i in 0..11) { val x = a[i] - ma; val y = b[i] - mb; n += x * y; da += x * x; db += y * y }
        return if (da == 0.0 || db == 0.0) 0.0 else n / sqrt(da * db)
    }

    private fun keyCorr(w: DoubleArray, tonic: Int, minor: Boolean): Double {
        val prof = if (minor) KeyDetector.MINOR else KeyDetector.MAJOR
        return corr(DoubleArray(12) { prof[(it - tonic).mod(12)] }, w)
    }

    private fun pcWeights(notes: List<ScoreNote>): DoubleArray {
        val w = DoubleArray(12)
        for (n in notes) w[n.pitch.mod(12)] += minOf(n.durationBeats, 4.0) + 0.25
        return w
    }

    // ------------------------------------------------------------------ acordes
    private enum class Q(val sym: String, val iv: IntArray, val cost: Double, val minorish: Boolean, val romanSuffix: String) {
        MAJ("", intArrayOf(0, 4, 7), 0.0, false, ""),
        MIN("m", intArrayOf(0, 3, 7), 0.0, true, ""),
        DOM7("7", intArrayOf(0, 4, 7, 10), 0.04, false, "7"),
        MIN7("m7", intArrayOf(0, 3, 7, 10), 0.10, true, "7"),
        MAJ7("maj7", intArrayOf(0, 4, 7, 11), 0.15, false, "maj7"),
        DIM("°", intArrayOf(0, 3, 6), 0.06, true, "°"),
        HDIM("ø", intArrayOf(0, 3, 6, 10), 0.08, true, "ø7"),
        DIM7("°7", intArrayOf(0, 3, 6, 9), 0.08, true, "°7"),
        AUG("+", intArrayOf(0, 4, 8), 0.14, false, "+"),
        SUS4("sus4", intArrayOf(0, 5, 7), 0.22, false, "sus4"),
    }

    private data class Ch(val root: Int, val q: Q, val bass: Int, val fit: Double) {
        fun sameAs(o: Ch?) = o != null && o.root == root && o.q == q
    }

    private class Win(val start: Double, val end: Double)

    /** Peso de cada nota en una ventana (lo que suena dentro) y nota más grave. */
    private fun weights(notes: List<ScoreNote>, from: Int, w: Win): Triple<DoubleArray, Int?, Boolean> {
        val out = DoubleArray(12)
        var bass: Int? = null
        var poly = false
        var lastEnd = Double.NEGATIVE_INFINITY
        val len = w.end - w.start
        var i = from
        while (i < notes.size && notes[i].startBeat < w.end - 1e-6) {
            val n = notes[i]; i++
            val ov = minOf(n.startBeat + n.durationBeats, w.end) - maxOf(n.startBeat, w.start)
            if (ov <= 1e-6) continue
            val onset = n.startBeat >= w.start - 1e-6
            if (n.startBeat < lastEnd - 0.05) poly = true
            lastEnd = maxOf(lastEnd, n.startBeat + n.durationBeats)
            val onBeat = abs(n.startBeat - Math.round(n.startBeat)) < 0.02
            val f = (if (n.durationBeats < 0.5) 0.5 else 1.0) * (if (onBeat) 1.4 else 1.0)
            out[n.pitch.mod(12)] += f * (ov + if (onset) 0.15 * len else 0.0)
            if (ov >= 0.2 * len || (onset && n.startBeat < w.start + 0.26 * len)) if (bass == null || n.pitch < bass) bass = n.pitch
        }
        return Triple(out, bass, poly)
    }

    private fun bestChord(w: DoubleArray, bass: Int?, k: Key, poly: Boolean = true): Ch? {
        val tot = w.sum()
        if (tot <= 1e-6) return null
        val distinct = w.count { it > 0.06 * tot }
        if (distinct < 2) return null
        val scale = k.scale.toSet() + if (k.minor) setOf((k.tonic + 11) % 12) else emptySet()
        var best: Ch? = null
        for (root in 0..11) for (q in Q.entries) {
            val tones = q.iv.map { (root + it) % 12 }
            var inside = 0.0; var out = 0.0
            for (pc in 0..11) if (pc in tones) inside += w[pc] else out += w[pc]
            var s = (inside - 0.75 * out) / tot - q.cost - (if (!poly && q != Q.MAJ && q != Q.MIN) 0.25 else 0.0)
            val miss = if (poly) 1.0 else 0.5   // una melodía sola no puede tener todas las notas del acorde
            for ((j, t) in tones.withIndex()) if (w[t] < 0.03 * tot) s -= miss * if (j == 0) 0.25 else if (j == 2 && q.iv.size == 3) 0.06 else 0.14
            val b = bass?.mod(12)
            if (poly && b == root) s += 0.18 else if (poly && b != null && b in tones) s += 0.03
            if (tones.all { it in scale }) s += 0.05
            if (best == null || s > best.fit) best = Ch(root, q, if (poly) b ?: root else root, s)
        }
        return best
    }

    private val ROMAN = arrayOf("I", "II", "III", "IV", "V", "VI", "VII")

    /** Grado del acorde en la tonalidad, p. ej. «V7», «ii», «V7/V», «♭VII». */
    private fun roman(c: Ch, k: Key): String {
        val deg = (c.root - k.tonic).mod(12)
        val diatonicQualityMinor = { d: Int -> if (!k.minor) d in setOf(2, 4, 9, 11) else d in setOf(0, 2, 5) }
        fun degName(d: Int, minorish: Boolean): String {
            val sc = (if (k.minor) MINOR_SCALE else MAJOR_SCALE)
            var idx = sc.indexOf(d); var pre = ""
            if (idx < 0) {
                if (k.minor && d == 11) { idx = 6; pre = "♯" }
                else if (k.minor && d == 9) { idx = 5; pre = "♯" }
                else if (sc.indexOf((d + 1) % 12) >= 0) { idx = sc.indexOf((d + 1) % 12); pre = "♭" }
                else { idx = sc.indexOf((d + 11) % 12).coerceAtLeast(0); pre = "♯" }
            }
            val r = ROMAN[idx]
            return pre + if (minorish) r.lowercase() else r
        }
        // Dominantes secundarias: un acorde mayor o de séptima que «empuja» hacia otro grado de la tonalidad
        if ((c.q == Q.DOM7 || c.q == Q.MAJ) && deg != 7) {
            val target = (deg + 5) % 12
            val diatonicRoot = (if (k.minor) MINOR_SCALE else MAJOR_SCALE).contains(deg)
            val targetOk = (if (k.minor) MINOR_SCALE else MAJOR_SCALE).contains(target) && target != 0
            val foreignMajor = c.q == Q.MAJ && (!diatonicRoot || diatonicQualityMinor(deg))
            val isSecondary = targetOk && (c.q == Q.DOM7 || foreignMajor) && !(k.minor && (deg == 10 || deg == 5) && c.q == Q.MAJ) && !(deg == 0 && c.q == Q.MAJ)
            if (isSecondary) return "V" + (if (c.q == Q.DOM7) "7" else "") + "/" + degName(target, diatonicQualityMinor(target))
        }
        if (c.q == Q.DOM7 && deg == 0) return "V7/" + degName(5, diatonicQualityMinor(5))
        return degName(deg, c.q.minorish) + c.q.romanSuffix
    }

    private fun chordName(c: Ch, k: Key): String {
        val base = spell(c.root, k) + c.q.sym
        return if (c.bass != c.root) base + "/" + spell(c.bass, k) else base
    }

    // ------------------------------------------------------------------ utilidades de ritmo
    private fun near(x: Double, grid: Double) = abs(x / grid - Math.round(x / grid)) < 0.02
    private fun durName(d: Double): String = when {
        d >= 3.9 -> "redondas"; d >= 1.9 -> "blancas"; d >= 0.9 -> "negras"; d >= 0.45 -> "corcheas"
        d >= 0.22 -> "semicorcheas"; d >= 0.11 -> "fusas"; else -> "semifusas"
    }

    private fun intervalName(semi: Int): String = when (semi) {
        0 -> "unísono"; 1, 2 -> "segunda"; 3, 4 -> "tercera"; 5 -> "cuarta"; 6 -> "tritono"; 7 -> "quinta"; 8, 9 -> "sexta"
        10, 11 -> "séptima"; 12 -> "octava"; 13, 14 -> "novena"; 15, 16 -> "décima"
        in 17..23 -> "más de una octava"; 24 -> "dos octavas"; else -> "más de dos octavas"
    }

    private fun rangeText(semi: Int): String = when {
        semi < 12 -> "una " + intervalName(semi)
        semi == 12 -> "una octava"
        semi < 24 -> "una octava y " + (if (semi - 12 <= 2) "un tono" else "una " + intervalName(semi - 12))
        semi == 24 -> "dos octavas"
        else -> "más de dos octavas"
    }

    /** Notas (ordenadas por inicio) que empiezan en [s, e). */
    private fun slice(sorted: List<ScoreNote>, s: Double, e: Double): List<ScoreNote> {
        fun lower(x: Double): Int { var lo = 0; var hi = sorted.size; while (lo < hi) { val m = (lo + hi) ushr 1; if (sorted[m].startBeat < x - 1e-6) lo = m + 1 else hi = m }; return lo }
        return sorted.subList(lower(s), lower(e))
    }
    private fun barsList(bars: List<Int>) = (if (bars.size == 1) "compás " else "compases ") + bars.take(6).joinToString(", ") + if (bars.size > 6) "…" else ""
    private fun barsText(a: Int, b: Int) = if (a == b) "compás $a" else "compases $a–$b"
    private fun handText(h: Hand) = if (h == Hand.RIGHT) "mano derecha" else "mano izquierda"

    // ------------------------------------------------------------------ dificultad por compás
    private enum class R { FAST, LEAP, WIDE, OCTAVES, BIGCHORD, THUMB, ACC, POLY, INDEP, SYNC, REPEAT }

    private class Reason(val r: R, val hand: Hand?, val weight: Double, val text: String)

    private fun advice(r: R): String = when (r) {
        R.FAST -> "Ensáyalo muy despacio y sube el tempo de 5 en 5 %. Ayuda practicarlo con ritmos (largo-corto, corto-largo) y en grupos: para en la primera nota de cada grupo y luego encadena."
        R.LEAP -> "Practica solo el salto: la nota de antes y la de después, en bucle. Mira el destino antes de saltar y mueve todo el brazo, sin estirar los dedos."
        R.WIDE -> "Si no llegas, arpégialo muy rápido desde abajo o suelta la nota interior. Prepara la apertura de la mano en el aire, antes de bajar."
        R.OCTAVES -> "Octavas con el 1 y el 5 (o el 4 en teclas negras), muñeca suelta y el movimiento desde el brazo. Descansa la mano en cuanto notes tensión."
        R.BIGCHORD -> "Coloca la forma del acorde antes de bajar y deja caer todos los dedos a la vez, con el peso del brazo. Ensaya solo los cambios de acorde."
        R.THUMB -> "Pasa el pulgar por debajo con el codo quieto y adelántalo antes de necesitarlo. Ensaya solo esas dos o tres notas, lento y en bucle, con la digitación de la partitura."
        R.ACC -> "Hay notas fuera de la tonalidad: localízalas antes de tocar y recuerda que la alteración vale todo el compás."
        R.POLY -> "Ritmos distintos a la vez (tresillos contra corcheas): cuenta en voz alta, practica primero sobre la mesa con las dos manos y luego muy lento en el piano."
        R.INDEP -> "Las manos llevan ritmos distintos: primero cada mano sola hasta que salga sin pensar; después juntas muy despacio, contando en voz alta."
        R.SYNC -> "Síncopas y notas a contratiempo: cuenta las subdivisiones («1 y 2 y») y marca el pulso con el pie mientras tocas."
        R.REPEAT -> "Notas repetidas rápidas: cambia de dedo (3-2-1) y deja que la tecla suba solo hasta la mitad."
    }

    private class BarInfo(val bar: Int) {
        val reasons = ArrayList<Reason>()
        var score = 0.0
    }

    // ------------------------------------------------------------------ contexto
    private class Composer(val keys: List<String>, val name: String, val dates: String, val era: Int, val text: String)
    private val ERA_NAME = arrayOf("Barroco", "Clasicismo", "Romanticismo", "Siglo XX", "Música popular")
    private val ERA_STYLE = mapOf(
        0 to "Estilo barroco: sin pedal (o casi), articulación clara y cada voz como una melodía independiente; las notas rápidas, algo separadas, y las largas, cantadas. Los matices van por planos (más fuerte o más suave por secciones), sin grandes crescendos.",
        1 to "Estilo clásico: elegancia y equilibrio. Melodía cantada y acompañamiento (bajo Alberti, acordes) muy suave; frases claras de 4 y 8 compases; pedal poco y limpio; contrastes de f y p bien marcados.",
        2 to "Estilo romántico: legato, sonido cantado y pedal en cada armonía. Se permite algo de rubato (estirar y recuperar el tempo) en los finales de frase y en el punto culminante.",
        3 to "Siglo XX: ritmo preciso y vivo, acentos marcados y sonido muy definido. Muchas piezas vienen del folclore: piensa en una danza o una canción popular.",
        4 to "Música popular o tradicional: la melodía manda; tócala como si la cantaras, con pulso firme y sin complicarla.",
    )
    /** Autores que no son un compositor: lo escrito por la propia app y lo tradicional o popular. */
    private val OWN = listOf("PianoPRO", "Técnica", "técnico", "Ejercicio", "Oído", "Modo diversión", "tradicional", "popular", "infantil", "Tu canción")

    private val COMPOSERS = listOf(
        Composer(listOf("leopold", "l. mozart"), "Leopold Mozart", "1719–1787", 1, "Padre de Wolfgang; escribió piezas breves para enseñar a sus hijos (el «Cuaderno de Nannerl»)."),
        Composer(listOf("mozart"), "Wolfgang Amadeus Mozart", "1756–1791", 1, "Compuso sus primeras piezas siendo niño; su música pide claridad, ligereza y canto."),
        Composer(listOf("bach"), "Johann Sebastian Bach", "1685–1750", 0, "Gran maestro del contrapunto. Las piezas del cuaderno de Anna Magdalena son música doméstica para aprender a tocar."),
        Composer(listOf("handel", "händel", "haendel"), "Georg Friedrich Händel", "1685–1759", 0, "Compositor alemán afincado en Londres; sus danzas tienen un pulso noble y claro."),
        Composer(listOf("telemann"), "Georg Philipp Telemann", "1681–1767", 0, "Uno de los compositores más prolíficos del Barroco; música elegante y bailable."),
        Composer(listOf("haydn"), "Joseph Haydn", "1732–1809", 1, "Padre de la sinfonía y del cuarteto; música llena de humor, sorpresas y danzas populares."),
        Composer(listOf("beethoven"), "Ludwig van Beethoven", "1770–1827", 1, "Puente entre el Clasicismo y el Romanticismo; contrastes fuertes y mucha energía rítmica."),
        Composer(listOf("clementi"), "Muzio Clementi", "1752–1832", 1, "Pianista y pedagogo; sus sonatinas son la base del repertorio de estudio del piano clásico."),
        Composer(listOf("kuhlau"), "Friedrich Kuhlau", "1786–1832", 1, "Sus sonatinas, en estilo clásico, son de las más tocadas por los estudiantes."),
        Composer(listOf("diabelli"), "Anton Diabelli", "1781–1858", 1, "Editor y compositor vienés; piezas sencillas y amables para estudiantes."),
        Composer(listOf("hummel"), "Johann Nepomuk Hummel", "1778–1837", 1, "Alumno de Mozart, pianista virtuoso; escritura brillante y elegante."),
        Composer(listOf("czerny"), "Carl Czerny", "1791–1857", 1, "Alumno de Beethoven y profesor de Liszt; sus estudios trabajan un problema técnico concreto cada uno."),
        Composer(listOf("beyer"), "Ferdinand Beyer", "1803–1863", 2, "Su método de piano para principiantes se sigue usando en todo el mundo."),
        Composer(listOf("duvernoy"), "Jean-Baptiste Duvernoy", "1802–1880", 2, "Sus estudios op. 176 trabajan la regularidad y la independencia de los dedos con melodías agradables."),
        Composer(listOf("burgm"), "Friedrich Burgmüller", "1806–1874", 2, "Sus estudios op. 100 son pequeñas piezas con carácter, cada una con un título que la describe."),
        Composer(listOf("gurlitt"), "Cornelius Gurlitt", "1820–1901", 2, "Escribió muchas piezas breves y expresivas para jóvenes pianistas."),
        Composer(listOf("lemoine"), "Henry Lemoine", "1786–1854", 2, "Pedagogo francés; sus estudios infantiles op. 37 combinan técnica y musicalidad."),
        Composer(listOf("spindler"), "Fritz Spindler", "1817–1905", 2, "Autor de piezas de salón y de estudio muy melódicas."),
        Composer(listOf("streabbog"), "Louis Streabbog", "1835–1886", 2, "Su nombre es Gobbaerts al revés; piezas fáciles y alegres para principiantes."),
        Composer(listOf("schytte"), "Ludvig Schytte", "1848–1909", 2, "Compositor danés; estudios melódicos y expresivos."),
        Composer(listOf("schumann"), "Robert Schumann", "1810–1856", 2, "Su Álbum para la juventud son piezas con carácter pensadas para niños; cada una cuenta una pequeña historia."),
        Composer(listOf("schubert"), "Franz Schubert", "1797–1828", 2, "Maestro de la canción: su música para piano canta siempre."),
        Composer(listOf("chopin"), "Frédéric Chopin", "1810–1849", 2, "El poeta del piano: legato, canto, pedal y rubato."),
        Composer(listOf("grieg"), "Edvard Grieg", "1843–1907", 2, "Compositor noruego; sus piezas líricas evocan paisajes y danzas populares."),
        Composer(listOf("tchaik", "chaikovski", "tchaïkovski"), "Piotr Ilich Chaikovski", "1840–1893", 2, "Su Álbum para la juventud retrata escenas de la infancia."),
        Composer(listOf("foster"), "Stephen Foster", "1826–1864", 4, "Autor de canciones populares estadounidenses que todo el mundo conoce."),
        Composer(listOf("satie"), "Erik Satie", "1866–1925", 3, "Compositor francés original y con humor; música sencilla, clara y sin pedal excesivo."),
        Composer(listOf("debussy"), "Claude Debussy", "1862–1918", 3, "Impresionismo: color, pedal y sonidos que se mezclan suavemente."),
        Composer(listOf("bartok", "bartók"), "Béla Bartók", "1881–1945", 3, "Recogió canciones populares de Hungría y otros países; sus piezas para niños parten de ellas."),
        Composer(listOf("kabalevsk"), "Dmitri Kabalevski", "1904–1987", 3, "Escribió mucho para niños: piezas rítmicas y con carácter."),
        Composer(listOf("joplin"), "Scott Joplin", "1868–1917", 3, "El rey del ragtime: mano izquierda como un reloj y síncopas en la derecha."),
        Composer(listOf("tradicional", "popular", "villancico", "frère", "frere", "alouette", "avignon", "sakura", "joshua"), "Música tradicional", "anónima", 4, "Canción popular transmitida de generación en generación."),
    )
    private class Genre(val keys: List<String>, val text: String)
    private val GENRES = listOf(
        Genre(listOf("minueto", "minuet", "menuet"), "Minueto: danza cortesana en 3/4, elegante y moderada; el primer tiempo con peso, sin pesadez."),
        Genre(listOf("vals", "walzer", "waltz", "valse"), "Vals: danza en 3/4 con el bajo en el primer tiempo y los acordes ligeros en el 2 y el 3."),
        Genre(listOf("ländler", "landler"), "Ländler: danza campesina austriaca en 3/4, antecesora del vals; carácter sencillo y algo pesado."),
        Genre(listOf("gavota", "gavotte"), "Gavota: danza barroca a dos tiempos que empieza a mitad de compás; carácter alegre y ordenado."),
        Genre(listOf("escocesa", "ecossaise", "écossaise"), "Escocesa: danza rápida en 2/4, viva y saltarina."),
        Genre(listOf("marcha", "march", "marsch"), "Marcha: pulso firme y regular, como al caminar; acentos claros."),
        Genre(listOf("musette"), "Musette: imita a la gaita, con un bajo que se repite como un pedal."),
        Genre(listOf("burlesca", "burlesque"), "Burlesca: pieza humorística; exagera un poco los contrastes y las sorpresas."),
        Genre(listOf("sonatina"), "Sonatina: sonata pequeña; tema principal, un segundo tema que contrasta y vuelta al principio."),
        Genre(listOf("estudio", "étude", "etude"), "Estudio: trabaja un problema técnico; la meta es que suene fácil y musical, no solo correcto."),
        Genre(listOf("canción de cuna", "nana", "berceuse", "lullaby", "wiegenlied"), "Canción de cuna: balanceo suave y sonido muy delicado."),
        Genre(listOf("canción", "cancion", "lied", "song"), "Canción: la melodía manda; piensa en una voz que canta y respira."),
        Genre(listOf("danza", "dance", "tanz"), "Danza: el ritmo es lo primero; que se pueda bailar."),
        Genre(listOf("preludio", "prelude"), "Preludio: pieza libre, a menudo sobre un mismo dibujo; cuida el color y el pedal."),
        Genre(listOf("canon"), "Canon: la misma melodía entra en otra voz un poco después; que se oigan las dos."),
        Genre(listOf("himno", "hymn", "oda", "alegría"), "Himno: solemne y lleno, con todas las notas bien apoyadas."),
    )

    // ------------------------------------------------------------------ análisis
    fun analyze(
        score: Score,
        targetBpm: Double = score.baseTempo,
        fingers: Map<ScoreNote, Int> = emptyMap(),
        errorsByBar: Map<Int, Int> = emptyMap(),
        errorHistory: Map<Int, Int> = emptyMap(),
        title: String? = null,
        composer: String? = null,
    ): PieceAnalysis {
        val notes = score.notes.sortedWith(compareBy({ it.startBeat }, { it.pitch }))
        if (notes.isEmpty()) return PieceAnalysis("—", 1, "—", "La partitura no tiene notas.", emptyList(), emptyList())
        val total = maxOf(1, score.totalMeasures())
        val firstBar = if (score.pickupBeats > 0) 0 else 1
        val speed = (targetBpm / score.baseTempo).takeIf { it.isFinite() && it > 0 } ?: 1.0
        val seconds = score.beatToMs(score.endBeat, speed) / 1000.0
        val sortedTempos = score.tempos.sortedBy { it.beat }
        fun secPerBeat(beat: Double): Double {
            var lo = 0; var hi = sortedTempos.size
            while (lo < hi) { val m = (lo + hi) ushr 1; if (sortedTempos[m].beat <= beat + 1e-6) lo = m + 1 else hi = m }
            val bpm = sortedTempos.getOrNull(lo - 1)?.bpm ?: score.baseTempo
            return 60.0 / (bpm * speed)
        }
        val twoHands = score.hasLeftHand && score.hasRightHand
        val rh = notes.filter { it.hand == Hand.RIGHT }
        val lh = notes.filter { it.hand == Hand.LEFT }

        // ---------------- tonalidad
        val wAll = pcWeights(notes)
        val lastOnset = notes.last().startBeat
        val finalGroup = notes.filter { it.startBeat + it.durationBeats >= lastOnset - 1e-6 && it.startBeat >= lastOnset - score.measureLengthBeats }
        val finalBass = finalGroup.minByOrNull { it.pitch }?.pitch?.mod(12)
        val firstBass = notes.filter { it.startBeat < notes.first().startBeat + 1e-6 + score.measureLengthBeats }.minByOrNull { it.pitch }?.pitch?.mod(12)
        fun keyScore(t: Int, m: Boolean): Double = keyCorr(wAll, t, m) +
            (if (finalBass == t) 0.15 else 0.0) + (if (firstBass == t) 0.05 else 0.0) + (if (m) 0.0 else 0.02)
        val allKeys = (0..11).flatMap { t -> listOf(t to false, t to true) }
        val bestAll = allKeys.maxBy { keyScore(it.first, it.second) }
        var signatureDisagrees = false
        val key: Key = run {
            val f = score.keyFifths
            if (f == null) return@run keyFromTonic(bestAll.first, bestAll.second)
            val maj = keyFromFifths(f, false); val min = keyFromFifths(f, true)
            val sig = if (keyScore(min.tonic, true) > keyScore(maj.tonic, false)) min else maj
            if (keyScore(bestAll.first, bestAll.second) - keyScore(sig.tonic, sig.minor) > 0.15) {
                signatureDisagrees = true; keyFromTonic(bestAll.first, bestAll.second)
            } else sig
        }
        val kName = keyName(key)
        val scaleSet = key.scale.toSet()
        val leading = (key.tonic + 11) % 12
        fun inKey(pc: Int) = pc in scaleSet || (key.minor && (pc == leading || pc == (key.tonic + 9) % 12))

        // ---------------- acordes compás a compás
        val chordChart = ArrayList<BarChords>()
        val chordAt = ArrayList<Pair<Double, Ch>>()   // pulso de inicio → acorde (solo los cambios)
        val barChords = HashMap<Int, List<Ch>>()
        var idx = 0
        for (bar in firstBar..total) {
            val s = score.measureStart(bar)
            val len = score.measureLength(bar)
            if (len <= 1e-6) continue
            val e = s + len
            while (idx < notes.size && notes[idx].startBeat < s - 16.0) idx++
            val from = idx
            val (wb, bb, pb) = weights(notes, from, Win(s, e))
            val whole = bestChord(wb, bb, key, pb)
            var chosen: List<Pair<Double, Ch?>> = listOf(s to whole)
            val half = when {
                len >= 3.9 -> len / 2
                len >= 2.9 && score.beatsPerMeasureNum == 6 && score.beatUnit == 8 -> len / 2
                else -> 0.0
            }
            if (half > 0) {
                val (w1, b1, p1) = weights(notes, from, Win(s, s + half))
                val (w2, b2, p2) = weights(notes, from, Win(s + half, e))
                val c1 = bestChord(w1, b1, key, p1); val c2 = bestChord(w2, b2, key, p2)
                if (c1 != null && c2 != null && !c1.sameAs(c2) && c1.fit > 0.45 && c2.fit > 0.45 &&
                    (whole == null || (c1.fit + c2.fit) / 2 > whole.fit + 0.08)) chosen = listOf(s to c1, s + half to c2)
            }
            val list = ArrayList<ChordLabel>()
            val chs = ArrayList<Ch>()
            for ((b, c) in chosen) {
                if (c == null || c.fit < 0.25) continue
                chs += c
                list += ChordLabel(chordName(c, key), roman(c, key), b)
                if (chordAt.isEmpty() || !chordAt.last().second.sameAs(c)) chordAt += b to c
            }
            barChords[bar] = chs
            chordChart += BarChords(bar, list)
        }
        // Lo que más suena
        val chordTime = HashMap<String, Double>()
        val chordSample = HashMap<String, Ch>()
        for ((i, p) in chordAt.withIndex()) {
            val end = chordAt.getOrNull(i + 1)?.first ?: score.endBeat
            val id = roman(p.second.copy(bass = p.second.root), key)
            chordTime[id] = (chordTime[id] ?: 0.0) + (end - p.first)
            if (id !in chordSample) chordSample[id] = p.second
        }
        val chordTotal = chordTime.values.sum().coerceAtLeast(1e-6)
        val mainChords = chordTime.entries.sortedByDescending { it.value }.take(5)
        val nonDiatonic = chordAt.map { it.second }.filter { c -> !c.q.iv.all { inKey((c.root + it) % 12) } }

        // ---------------- frases, cadencias y forma
        val phrases = PhraseFinder.find(score)
        fun lastChordOf(bar: Int) = barChords[bar]?.lastOrNull()
        fun prevChordBefore(bar: Int): Ch? {
            val last = lastChordOf(bar) ?: return null
            val inBar = barChords[bar].orEmpty()
            if (inBar.size >= 2 && !inBar[inBar.size - 2].sameAs(last)) return inBar[inBar.size - 2]
            var b = bar - 1
            while (b >= firstBar) { val c = barChords[b]?.lastOrNull(); if (c != null && !c.sameAs(last)) return c; b-- }
            return null
        }
        fun isTonic(c: Ch?) = c != null && c.root == key.tonic && (c.q == Q.MAJ || c.q == Q.MIN || c.q == Q.MAJ7 || c.q == Q.MIN7)
        fun isDominant(c: Ch?) = c != null && ((c.root == (key.tonic + 7) % 12 && (c.q == Q.MAJ || c.q == Q.DOM7)) || (c.root == leading && (c.q == Q.DIM || c.q == Q.DIM7 || c.q == Q.HDIM)))
        fun isSub(c: Ch?) = c != null && c.root == (key.tonic + 5) % 12 && (c.q == Q.MAJ || c.q == Q.MIN)
        fun cadence(bar: Int): String? {
            val last = lastChordOf(bar) ?: return null
            val prev = prevChordBefore(bar)
            return when {
                isTonic(last) && isDominant(prev) -> "cadencia perfecta (V → I)"
                isTonic(last) && isSub(prev) -> "cadencia plagal (IV → I)"
                isDominant(last) -> "semicadencia (se queda en la dominante, «pregunta»)"
                isDominant(prev) && last.root == (key.tonic + if (key.minor) 8 else 9) % 12 -> "cadencia rota (V → ${if (key.minor) "VI" else "vi"}, la sorpresa)"
                else -> null
            }
        }

        // Huella de cada frase: notas relativas al inicio (para ver qué se repite)
        fun fingerprint(p: Phrase, src: List<ScoreNote>): List<Pair<Long, Int>> {
            val s = score.measureStart(p.fromBar).let { if (p.fromBar == 1 && score.pickupBeats > 0) 0.0 else it }
            val e = score.measureStart(p.toBar + 1)
            return slice(src, s, e).map { Math.round((it.startBeat - score.measureStart(p.fromBar)) * 12) to it.pitch }
        }
        fun similarity(a: List<Pair<Long, Int>>, b: List<Pair<Long, Int>>, shift: Int = 0): Double {
            if (a.isEmpty() || b.isEmpty()) return 0.0
            val sb = b.map { it.first to it.second - shift }.toHashSet()
            val common = a.count { it in sb }
            return common.toDouble() / maxOf(a.size, b.size)
        }
        val melodySrc = rh.ifEmpty { notes }
        val prints = phrases.map { fingerprint(it, melodySrc) }
        val fullPrints = phrases.map { fingerprint(it, notes) }
        val labels = ArrayList<String>()
        val labelKind = ArrayList<String>()   // "nueva", "igual", "variada", "transportada"
        val reps = ArrayList<Pair<Char, Int>>()   // letra → índice de la frase modelo
        var nextLetter = 'A'
        for (i in phrases.indices) {
            var found: String? = null; var kind = "nueva"
            for ((letter, j) in reps) {
                val sim = similarity(prints[i], prints[j])
                val simFull = similarity(fullPrints[i], fullPrints[j])
                if (sim >= 0.9 && simFull >= 0.85) { found = "$letter"; kind = "igual"; break }
                if (sim >= 0.6) { found = "$letter'"; kind = "variada"; break }
                val shift = (prints[i].firstOrNull()?.second ?: 0) - (prints[j].firstOrNull()?.second ?: 0)
                if (shift != 0 && abs(shift) <= 7 && similarity(prints[i], prints[j], shift) >= 0.8) { found = "$letter"; kind = "transportada"; break }
            }
            if (found == null) { found = "$nextLetter"; reps += nextLetter to i; if (nextLetter < 'Z') nextLetter++ }
            labels += found; labelKind += kind
        }
        val repeatedBars = phrases.indices.filter { labelKind[it] == "igual" || labelKind[it] == "transportada" }.sumOf { phrases[it].bars }
        val newBars = maxOf(1, total - repeatedBars)

        // Modulaciones: tonalidad local de cada frase (o grupo de frases)
        data class Local(val from: Int, val to: Int, val k: Key)
        val locals = ArrayList<Local>()
        for (p in phrases) {
            val s = score.measureStart(p.fromBar); val e = score.measureStart(p.toBar + 1)
            val ns = slice(notes, s, e)
            if (ns.size < 8 || p.bars < 3) continue
            val w = pcWeights(ns)
            val endBass = ns.filter { it.startBeat >= score.measureStart(p.toBar) - 1e-6 }.minByOrNull { it.pitch }?.pitch?.mod(12)
            fun ls(t: Int, m: Boolean) = keyCorr(w, t, m) + (if (endBass == t) 0.1 else 0.0)
            val best = allKeys.maxBy { ls(it.first, it.second) }
            val mainS = ls(key.tonic, key.minor)
            if ((best.first != key.tonic || best.second != key.minor) && ls(best.first, best.second) - mainS > 0.12 && keyCorr(w, best.first, best.second) > 0.6) {
                // La nota sensible de la nueva tonalidad tiene que aparecer (si no, es solo un pasaje sobre otro acorde)
                val newLeading = (best.first + 11) % 12
                if (!inKey(newLeading) && w[newLeading] < 0.02 * w.sum()) continue
                val k = keyFromTonic(best.first, best.second)
                val prev = locals.lastOrNull()
                if (prev != null && prev.k == k && prev.to >= p.fromBar - 1) locals[locals.lastIndex] = prev.copy(to = p.toBar)
                else locals += Local(p.fromBar, p.toBar, k)
            }
        }
        fun relation(k: Key): String {
            val d = (k.tonic - key.tonic).mod(12)
            return when {
                k.tonic == key.tonic -> "homónimo (misma tónica, " + (if (k.minor) "modo menor" else "modo mayor") + ")"
                !key.minor && k.minor && d == 9 -> "el relativo menor"
                key.minor && !k.minor && d == 3 -> "el relativo mayor"
                d == 7 -> "la dominante"
                d == 5 -> "la subdominante"
                abs(k.fifths - key.fifths) <= 1 || abs(keyFromTonic(k.tonic, !k.minor).fifths - key.fifths) <= 1 -> "una tonalidad vecina"
                else -> "una tonalidad lejana"
            }
        }

        // ---------------- datos de cada mano
        fun groups(src: List<ScoreNote>) = src.groupBy { Math.round(it.startBeat * 48) }.toSortedMap().values.map { g -> g.sortedBy { it.pitch } }
        val rhGroups = groups(rh); val lhGroups = groups(lh)
        val minDur = notes.filter { it.durationBeats > 0.05 }.minOfOrNull { it.durationBeats } ?: 1.0
        val shortest = notes.groupingBy { (it.durationBeats * 48).roundToInt() }.eachCount().filter { it.key > 2 }.let { m ->
            // la figura más corta que se repita (no un adorno suelto)
            m.filter { it.value >= maxOf(4, notes.size / 12) }.keys.minOrNull()?.div(48.0) ?: minDur
        }
        val triplets = notes.count { val x = it.startBeat; near(x, 1.0 / 3) && !near(x, 0.25) && !near(x, 0.5) }
        val dotted = notes.zipWithNext().count { (a, b) -> a.hand == b.hand && (abs(a.durationBeats - 0.75) < 0.02 || abs(a.durationBeats - 1.5) < 0.02) && b.startBeat > a.startBeat }
        val syncopations = notes.count { n ->
            val off = n.startBeat - floor(n.startBeat + 1e-6)
            off > 0.1 && off < 0.9 && n.startBeat + n.durationBeats > floor(n.startBeat + 1e-6) + 1.0 + 0.1 && n.durationBeats >= 0.9
        }

        // ---------------- dificultad por compás
        val infos = HashMap<Int, BarInfo>()
        fun info(bar: Int) = infos.getOrPut(bar) { BarInfo(bar) }
        val maxNpsByHand = HashMap<Hand, Double>()
        val barNps = ArrayList<Double>()
        for (h in Hand.entries) {
            val gs = if (h == Hand.RIGHT) rhGroups else lhGroups
            if (gs.isEmpty()) continue
            val byBar = gs.groupBy { score.measureOf(it.first().startBeat) }
            for ((bar, list) in byBar) {
                val len = score.measureLength(bar).coerceAtLeast(0.25)
                val secs = len * secPerBeat(score.measureStart(bar))
                // Rapidez: notas seguidas más rápidas del compás (por pares, para no diluirlas en notas largas)
                val onsets = list.map { it.first().startBeat }
                val gaps = onsets.zipWithNext { a, b -> (b - a) * secPerBeat(a) }.filter { it > 0.01 }
                val fastRun = if (gaps.size >= 3) gaps.sorted()[gaps.size / 4] else 1.0
                val nps = if (gaps.size >= 3) 1.0 / fastRun else list.size / secs
                barNps += nps
                maxNpsByHand[h] = maxOf(maxNpsByHand[h] ?: 0.0, nps)
                val bi = info(bar)
                if (nps >= 5.0 && gaps.size >= 3) bi.reasons += Reason(R.FAST, h, (nps - 4.0) * 0.6,
                    "notas rápidas en la ${handText(h)} (unas ${nps.roundToInt()} por segundo a tempo)")
                // Saltos
                var leapW = 0.0; var leapTxt: String? = null; var bigLeap = 0
                for ((a, b) in list.zipWithNext()) {
                    val pa = if (h == Hand.RIGHT) a.last().pitch else a.first().pitch
                    val pb = if (h == Hand.RIGHT) b.last().pitch else b.first().pitch
                    val d = abs(pb - pa)
                    val t = (b.first().startBeat - a.first().startBeat) * secPerBeat(a.first().startBeat)
                    if (d >= 12 && t < 0.9) {
                        leapW += (d - 10) * 0.12 + (0.9 - t)
                        if (d > bigLeap) { bigLeap = d; leapTxt = "salto de ${intervalName(d)} en la ${handText(h)} (${noteName(pa, key)} → ${noteName(pb, key)})" }
                    }
                }
                if (leapTxt != null) bi.reasons += Reason(R.LEAP, h, leapW.coerceAtMost(3.0), leapTxt)
                // Acordes
                val spans = list.filter { it.size >= 2 }.map { it.last().pitch - it.first().pitch }
                val maxSpan = spans.maxOrNull() ?: 0
                val octs = list.count { it.size >= 2 && it.last().pitch - it.first().pitch == 12 }
                val big = list.count { it.size >= 4 }
                if (maxSpan > 12) bi.reasons += Reason(R.WIDE, h, 1.0 + (maxSpan - 12) * 0.25,
                    "acorde muy abierto en la ${handText(h)} (${intervalName(maxSpan)})")
                else if (octs >= 2) bi.reasons += Reason(R.OCTAVES, h, 0.4 + octs * 0.15 * (if (nps > 3) 2 else 1), "octavas en la ${handText(h)}")
                if (big >= 1) bi.reasons += Reason(R.BIGCHORD, h, 0.5 + big * 0.15, "acordes de cuatro o más notas en la ${handText(h)}")
                // Notas repetidas rápidas
                val reps = list.zipWithNext().count { (a, b) -> a.size == 1 && b.size == 1 && a[0].pitch == b[0].pitch && (b[0].startBeat - a[0].startBeat) * secPerBeat(a[0].startBeat) < 0.2 }
                if (reps >= 3) bi.reasons += Reason(R.REPEAT, h, 0.6 + reps * 0.1, "notas repetidas rápidas en la ${handText(h)}")
                // Pasos del pulgar (con la digitación)
                if (fingers.isNotEmpty()) {
                    var passes = 0
                    for ((a, b) in list.zipWithNext()) {
                        if (a.size != 1 || b.size != 1) continue
                        val fa = fingers[a[0]] ?: continue; val fb = fingers[b[0]] ?: continue
                        val up = b[0].pitch > a[0].pitch
                        val outward = if (h == Hand.RIGHT) up else !up   // hacia el meñique
                        if (outward && fa >= 2 && fb == 1) passes++            // pulgar por debajo
                        if (!outward && fa == 1 && fb >= 3) passes++           // dedo largo por encima del pulgar
                    }
                    if (passes > 0) bi.reasons += Reason(R.THUMB, h, 0.4 + 0.3 * passes * (if (nps > 4) 1.5 else 1.0),
                        if (passes == 1) "paso del pulgar en la ${handText(h)}" else "$passes pasos del pulgar en la ${handText(h)}")
                }
            }
        }
        // Alteraciones, polirritmia, independencia y síncopas (por compás, las dos manos)
        val notesByBar = notes.groupBy { score.measureOf(it.startBeat) }
        for ((bar, ns) in notesByBar) {
            val bi = info(bar)
            val acc = ns.filter { !inKey(it.pitch.mod(12)) }
            if (acc.isNotEmpty()) {
                val names = acc.map { spell(it.pitch, key) }.distinct().take(3)
                bi.reasons += Reason(R.ACC, null, 0.25 + 0.12 * acc.size.coerceAtMost(8), "alteraciones fuera de la tonalidad (${names.joinToString(", ")})")
            }
            if (twoHands) {
                val rOn = ns.filter { it.hand == Hand.RIGHT }.map { Math.round(it.startBeat * 48) }.toSet()
                val lOn = ns.filter { it.hand == Hand.LEFT }.map { Math.round(it.startBeat * 48) }.toSet()
                if (rOn.isNotEmpty() && lOn.isNotEmpty()) {
                    val rTrip = rOn.any { it % 16 == 0L && it % 12 != 0L }; val lTrip = lOn.any { it % 16 == 0L && it % 12 != 0L }
                    val rDup = rOn.any { it % 24 == 0L && it % 48 != 0L || it % 12 == 0L && it % 24 != 0L }
                    val lDup = lOn.any { it % 24 == 0L && it % 48 != 0L || it % 12 == 0L && it % 24 != 0L }
                    if ((rTrip && lDup && !lTrip) || (lTrip && rDup && !rTrip)) bi.reasons += Reason(R.POLY, null, 1.6, "tresillos en una mano contra corcheas en la otra")
                    val union = rOn + lOn
                    val shared = rOn.intersect(lOn).size
                    val indep = 1.0 - shared.toDouble() / union.size
                    if (indep > 0.55 && rOn.size >= 3 && lOn.size >= 3) bi.reasons += Reason(R.INDEP, null, (indep - 0.4) * 1.5, "cada mano lleva su propio ritmo")
                }
            }
            val sy = ns.count { n ->
                val off = n.startBeat - floor(n.startBeat + 1e-6)
                off > 0.1 && off < 0.9 && n.durationBeats >= 0.9
            }
            if (sy >= 2) bi.reasons += Reason(R.SYNC, null, 0.3 + 0.15 * sy, "síncopas (notas largas que empiezan a contratiempo)")
        }
        for (bi in infos.values) bi.score = bi.reasons.sumOf { it.weight }
        // Fallos tuyos en este ensayo
        val scores = infos.values.map { it.score }.sorted()
        val median = scores.getOrElse(scores.size / 2) { 0.0 }
        val critThreshold = maxOf(1.2, median * 1.6 + 0.3)
        val critBars = infos.values.filter { it.score >= critThreshold }.sortedBy { it.bar }
        // Agrupa compases difíciles seguidos en pasajes
        data class Passage(val from: Int, val to: Int, val bars: List<BarInfo>) { val peak get() = bars.maxOf { it.score } }
        val passages = ArrayList<Passage>()
        for (b in critBars) {
            val last = passages.lastOrNull()
            if (last != null && b.bar - last.to <= 1 && last.to - last.from < 3) passages[passages.lastIndex] = Passage(last.from, b.bar, last.bars + b)
            else passages += Passage(b.bar, b.bar, listOf(b))
        }
        val topPassages = passages.sortedByDescending { it.peak }.take(6).sortedBy { it.from }

        // ---------------- nivel
        val p75 = barNps.sorted().let { if (it.isEmpty()) 0.0 else it[(it.size * 3 / 4).coerceAtMost(it.size - 1)] }
        val leapsTotal = infos.values.count { b -> b.reasons.any { it.r == R.LEAP } }
        val accRate = notes.count { !inKey(it.pitch.mod(12)) }.toDouble() / notes.size
        val maxChord = (rhGroups + lhGroups).maxOfOrNull { it.size } ?: 1
        val indepBars = infos.values.count { b -> b.reasons.any { it.r == R.INDEP } }
        val rhRange = (rh.maxOfOrNull { it.pitch } ?: 0) - (rh.minOfOrNull { it.pitch } ?: 0)
        var d = ((p75 - 2.5) / 2.2).coerceIn(0.0, 3.0)
        if (twoHands) d += 0.7
        if (indepBars > total / 4) d += 0.6
        if (maxChord >= 4) d += 0.5
        if (infos.values.any { b -> b.reasons.any { it.r == R.OCTAVES } }) d += 0.4
        d += minOf(1.0, leapsTotal.toDouble() / total * 2)
        d += abs(key.fifths) * 0.12 + minOf(0.8, accRate * 4)
        if (infos.values.any { b -> b.reasons.any { it.r == R.POLY } }) d += 0.7
        if (rhRange > 24) d += 0.4
        if (score.meters.isNotEmpty()) d += 0.3
        val level = (1 + floor(d / 1.3).toInt()).coerceIn(1, 5)
        val levelName = arrayOf("Principiante", "Elemental", "Intermedio", "Avanzado", "Muy avanzado")[level - 1]

        // ================================================================== texto
        val sections = ArrayList<Section>()
        val minutes = seconds.roundToInt()
        val durTxt = if (minutes < 60) "unos $minutes s" else "unos ${minutes / 60} min" + (if (minutes % 60 >= 10) " ${minutes % 60} s" else "")
        val summary = "$kName · ${score.beatsPerMeasureNum}/${score.beatUnit} · $total compases · ♩ = ${targetBpm.roundToInt()} · $durTxt · nivel ${levelName.lowercase()} (orientativo)"

        var lhPatternOut: String? = null
        // ---- Tonalidad
        run {
            val pts = ArrayList<Point>()
            val acc = key.fifths
            val sigTxt = when {
                acc == 0 -> "sin alteraciones en la armadura"
                acc > 0 -> "$acc ${if (acc == 1) "sostenido" else "sostenidos"} en la armadura (" +
                    listOf(5, 0, 7, 2, 9, 4, 11).take(acc).joinToString(", ") { spell(it + 1, keyFromFifths(7, false)) } + ")"
                else -> "${-acc} ${if (acc == -1) "bemol" else "bemoles"} en la armadura (" +
                    listOf(11, 4, 9, 2, 7, 0, 5).take(-acc).joinToString(", ") { spell(it - 1, keyFromFifths(-7, false)) } + ")"
            }
            pts += Point("Tonalidad: $kName, $sigTxt.", tone = Tone.KEY,
                advice = if (acc == 0) "Todo son teclas blancas, salvo las alteraciones sueltas que aparezcan."
                    else "Antes de empezar, localiza en el teclado las teclas negras de la armadura: valen para toda la obra.")
            if (signatureDisagrees) pts += Point("La armadura del fichero no coincide con lo que suena: por las notas, la obra está en $kName.")
            val scaleNames = key.scale.map { spell(it, key) }.toMutableList()
            if (key.minor) scaleNames[6] = spell(leading, key)
            pts += Point("Escala de $kName: ${scaleNames.joinToString(" – ")}." +
                if (key.minor) " En menor, el 7.º grado suele subir medio tono (${spell(leading, key)}, la «sensible»), sobre todo antes de volver a la tónica." else "")
            val rel = if (key.minor) keyFromTonic((key.tonic + 3) % 12, false) else keyFromTonic((key.tonic + 9) % 12, true)
            pts += Point("Tónica: ${spell(key.tonic, key)} (casa, reposo). Dominante: ${spell(key.tonic + 7, key)} (tensión que pide volver). Relativo ${if (key.minor) "mayor" else "menor"}: ${keyName(rel)} (misma armadura).")
            for (l in locals) {
                val newAcc = (l.k.scale.filter { !inKey(it) } + if (l.k.minor) listOf((l.k.tonic + 11) % 12).filter { !inKey(it) } else emptyList()).distinct()
                pts += Point("${barsText(l.from, l.to).replaceFirstChar { it.uppercase() }}: modula a ${keyName(l.k)} (${relation(l.k)}).",
                    advice = if (newAcc.isEmpty()) "Las teclas son las mismas: el cambio se nota en la armonía, que ahora gira alrededor de ${spell(l.k.tonic, l.k)}."
                        else "Aquí aparece${if (newAcc.size > 1) "n" else ""} ${newAcc.joinToString(", ") { spell(it, l.k) }}: vigílalo al leer.",
                    fromBar = l.from, toBar = l.to, tone = Tone.KEY)
            }
            if (locals.isEmpty() && total >= 12) pts += Point("No modula: se queda en $kName de principio a fin.")
            val mood = when {
                key.minor && targetBpm < 80 -> "Modo menor y tempo tranquilo: carácter íntimo o melancólico."
                key.minor -> "Modo menor con movimiento: carácter dramático o enérgico."
                targetBpm < 72 -> "Modo mayor y tempo tranquilo: carácter sereno, cantabile."
                targetBpm > 120 -> "Modo mayor y tempo vivo: carácter alegre y brillante."
                else -> "Modo mayor: carácter luminoso."
            }
            pts += Point(mood)
            sections += Section("Tonalidad", pts)
        }

        // ---- Acordes
        run {
            val pts = ArrayList<Point>()
            if (mainChords.isNotEmpty()) pts += Point("Acordes principales: " + mainChords.joinToString(", ") { (rn, t) ->
                val c = chordSample.getValue(rn)
                "${spell(c.root, key)}${c.q.sym} ($rn, ${(t / chordTotal * 100).roundToInt()} %)"
            } + ".", tone = Tone.KEY,
                advice = "Toca estos acordes como bloques (placados) antes de empezar: si reconoces la armonía, leerás y memorizarás mucho más rápido.")
            val tonicShare = chordTime.filterKeys { it == "I" || it == "i" }.values.sum() / chordTotal
            val domShare = chordTime.filterKeys { it == "V" || it == "V7" }.values.sum() / chordTotal
            if (tonicShare + domShare > 0.6) pts += Point("La armonía es sencilla: se mueve casi siempre entre tónica (${if (key.minor) "i" else "I"}) y dominante (V).")
            val sec = nonDiatonic.map { roman(it.copy(bass = it.root), key) to it }.distinctBy { it.first }.take(4)
            if (sec.isNotEmpty()) pts += Point("Acordes con notas de fuera de la tonalidad: " + sec.joinToString(", ") { (r, c) -> "${spell(c.root, key)}${c.q.sym} ($r)" } + ".",
                advice = "Son los momentos de «color» de la obra: dales intención, no pases por encima.")
            // Cadencias en los finales de frase
            val cads = phrases.mapNotNull { p -> cadence(p.toBar)?.let { p.toBar to it } }
            for ((bar, c) in cads.take(8)) pts += Point("Compás $bar: $c.", fromBar = bar, toBar = bar)
            if (cads.isNotEmpty()) pts += Point("Las cadencias son los finales de frase: respira ahí, termina la frase más suave y no cortes el sonido de golpe.", tone = Tone.TIP)
            val intro = if (!twoHands && rhGroups.count { it.size >= 2 } < rhGroups.size / 5)
                "Solo hay melodía: los acordes son los que mejor la acompañarían (los que tocaría un acompañante)."
                else "Acordes deducidos de las notas, compás a compás (debajo, la tabla completa con su grado en la tonalidad)."
            sections += Section("Acordes y cadencias", pts, intro = intro)
        }

        // ---- Forma
        run {
            val pts = ArrayList<Point>()
            val form = labels.joinToString(" ")
            pts += Point("${phrases.size} ${if (phrases.size == 1) "frase" else "frases"}: $form", tone = Tone.KEY)
            for ((i, p) in phrases.withIndex()) {
                val kind = when (labelKind[i]) {
                    "igual" -> "repite ${labels[i]}"
                    "variada" -> "como ${labels[i].trimEnd('\'')}, con cambios"
                    "transportada" -> "lo mismo que ${labels[i]}, a otra altura"
                    else -> if (i == 0) "tema principal" else "material nuevo"
                }
                val cad = cadence(p.toBar)?.let { " · acaba en ${it.substringBefore(" (")}" } ?: ""
                pts += Point("${barsText(p.fromBar, p.toBar).replaceFirstChar { it.uppercase() }} · ${labels[i]}: $kind$cad", fromBar = p.fromBar, toBar = p.toBar)
            }
            if (repeatedBars > 0) {
                val pct = (repeatedBars * 100.0 / total).roundToInt()
                pts += Point("El $pct % de la obra repite algo ya visto: aprendiendo bien ${newBars} compases tienes casi toda la obra.", tone = Tone.TIP,
                    advice = "Aprende primero las secciones nuevas; las repeticiones saldrán solas. Fíjate bien en lo que cambia en las variadas (marcadas con ').")
            }
            sections += Section("Estructura y frases", pts, intro = "Frases detectadas por la melodía (las mismas que usa el ensayo guiado). Las letras iguales son música que se repite.")
        }

        // ---- Ritmo, textura y lectura
        run {
            val pts = ArrayList<Point>()
            val num = score.beatsPerMeasureNum; val den = score.beatUnit
            val meterTip = when {
                num == 4 && den == 4 -> "Compás de 4/4: cuatro pulsos de negra; el 1 es el más fuerte y el 3 algo menos."
                num == 3 && den == 4 -> "Compás de 3/4: tres pulsos (como un vals), con el peso en el primero."
                num == 2 && den == 4 -> "Compás de 2/4: dos pulsos, carácter de marcha o danza."
                num == 2 && den == 2 -> "Compás de 2/2 (partido): se cuenta en dos, a la blanca, aunque haya muchas negras."
                num == 6 && den == 8 -> "Compás de 6/8: dos pulsos de negra con puntillo; despacio cuenta 1-2-3-4-5-6 y, a tempo, en dos («1-2-3, 2-2-3»)."
                num == 9 && den == 8 -> "Compás de 9/8: tres pulsos de negra con puntillo, cada uno en tres corcheas."
                num == 12 && den == 8 -> "Compás de 12/8: cuatro pulsos de negra con puntillo, cada uno en tres corcheas."
                num == 3 && den == 8 -> "Compás de 3/8: un pulso por compás a tempo rápido; cuenta las tres corcheas al estudiar."
                else -> "Compás de $num/$den."
            }
            pts += Point(meterTip)
            if (score.meters.isNotEmpty()) pts += Point("Cambia de compás: " + score.meters.take(4).joinToString(", ") { "${it.num}/${it.den} en el compás ${score.measureOf(it.beat)}" } +
                (if (score.meters.size > 4) " y ${score.meters.size - 4} cambios más" else "") + ". Cuenta en voz alta en esos cambios.", tone = Tone.CRITICAL)
            if (score.pickupBeats > 0) pts += Point("Empieza con anacrusa: las primeras notas van antes del primer tiempo fuerte. Cuenta el compás entero y entra en su sitio.", tone = Tone.KEY)
            pts += Point("La figura más rápida son las ${durName(shortest)}.")
            if (triplets >= 3) pts += Point("Hay tresillos: tres notas en el espacio de dos; deben sonar iguales, sin agrupar 2+1.")
            if (dotted >= 3) pts += Point("Ritmos con puntillo: la nota larga, larga de verdad, y la corta, corta y unida a la siguiente.")
            if (syncopations >= 3) pts += Point("Síncopas: notas que empiezan a contratiempo y se mantienen sobre el pulso. Siente el pulso aunque no suene.")
            // Extensión y lectura
            fun ext(src: List<ScoreNote>, h: Hand) {
                if (src.isEmpty()) return
                val lo = src.minOf { it.pitch }; val hi = src.maxOf { it.pitch }
                val fixed = hi - lo <= 7
                pts += Point("${handText(h).replaceFirstChar { it.uppercase() }}: de ${noteName(lo, key)} a ${noteName(hi, key)} (${rangeText(hi - lo)})" +
                    if (fixed) ": cabe en una posición de cinco dedos, la mano casi no se mueve." else ".")
            }
            ext(rh, Hand.RIGHT); ext(lh, Hand.LEFT)
            val ledgerHigh = rh.count { it.pitch > 81 }; val ledgerLow = lh.count { it.pitch < 40 }
            if (ledgerHigh > 4 || ledgerLow > 4) pts += Point("Notas con líneas adicionales " + listOfNotNull(if (ledgerHigh > 4) "por arriba en la mano derecha" else null, if (ledgerLow > 4) "por abajo en la mano izquierda" else null).joinToString(" y ") +
                ": cuéntalas desde una nota que conozcas (Do6, Do2) o apúntalas a lápiz las primeras veces.")
            if (twoHands && lh.any { it.pitch >= 62 } && lh.count { it.pitch >= 64 } > lh.size / 3) pts += Point("La mano izquierda toca muy aguda: mira si en algún tramo se escribe en clave de sol.")
            // Textura de la mano izquierda
            lhPatternOut = run {
                if (lh.isEmpty()) return@run null
                var alberti = 0; var block = 0; var oompah = 0; var broken = 0; var longNotes = 0; var octaves = 0
                for ((_, gs) in lhGroups.groupBy { score.measureOf(it.first().startBeat) }) {
                    val single = gs.all { it.size == 1 }
                    if (gs.all { it.size >= 3 }) block++
                    else if (gs.size >= 2 && gs.first().size == 1 && gs.drop(1).all { it.size >= 2 }) oompah++
                    else if (gs.count { it.size == 2 && it[1].pitch - it[0].pitch == 12 } >= gs.size / 2 + 1) octaves++
                    else if (single && gs.size >= 4) {
                        val p = gs.map { it[0].pitch }
                        val alb = (0 until p.size - 3 step 4).count { i -> p[i] < p[i + 2] && p[i + 2] < p[i + 1] && p[i + 1] == p[i + 3] }
                        if (alb >= 1) alberti++ else if (p.max() - p.min() >= 7) broken++
                    } else if (gs.size <= 2) longNotes++
                }
                val m = mapOf("alberti" to alberti, "block" to block, "oompah" to oompah, "broken" to broken, "long" to longNotes, "oct" to octaves)
                m.maxBy { it.value }.takeIf { it.value >= 2 }?.key
            }
            when (lhPatternOut) {
                "alberti" -> pts += Point("Mano izquierda: bajo Alberti (grave – agudo – medio – agudo).", tone = Tone.TIP,
                    advice = "Toca el acorde placado primero para tener la forma; luego desplégalo con la mano quieta, rotando la muñeca y muy suave, sin acentuar el pulgar.")
                "block" -> pts += Point("Mano izquierda: acordes placados.", tone = Tone.TIP,
                    advice = "Prepara cada acorde antes de tocarlo y busca la nota común entre acordes seguidos: muchas veces un dedo no se mueve.")
                "oompah" -> pts += Point("Mano izquierda: bajo y acorde («bajo – acorde – acorde», tipo vals o marcha).", tone = Tone.TIP,
                    advice = "El bajo, con más peso y algo más largo; los acordes, cortos y ligeros. El salto, desde el brazo y mirando al destino.")
                "broken" -> pts += Point("Mano izquierda: acordes desplegados (arpegiados).", tone = Tone.TIP,
                    advice = "Toca primero cada acorde junto para aprender la forma; luego despliégalo con la muñeca flexible y el pedal (si lo lleva) en cada cambio de acorde.")
                "long" -> pts += Point("Mano izquierda: notas largas o bajos sueltos que sostienen la armonía.", tone = Tone.TIP,
                    advice = "Mantén cada bajo su valor completo: es el suelo de la armonía.")
                "oct" -> pts += Point("Mano izquierda: octavas en el bajo.", tone = Tone.TIP, advice = advice(R.OCTAVES))
            }
            if (rh.isNotEmpty()) {
                val doubles = rhGroups.count { it.size >= 2 }
                if (doubles > rhGroups.size / 3) pts += Point("Mano derecha: la melodía va con notas dobles o acordes; haz que la nota de arriba (la melodía) suene más que las demás.", tone = Tone.TIP)
                else pts += Point("Mano derecha: melodía a una voz; cántala (o tararéala) para darle forma y respiración.", tone = Tone.TIP)
            }
            if (score.pedal.isNotEmpty()) {
                val bars = score.pedal.map { score.measureOf(it.startBeat) }.distinct()
                pts += Point("Lleva pedal de resonancia (${bars.size} ${if (bars.size == 1) "vez" else "veces"}, desde el compás ${bars.first()}).",
                    advice = "Pedal sincopado: levanta el pie justo cuando tocas el acorde nuevo y vuelve a pisar enseguida, para que no se mezclen las armonías.")
            }
            sections += Section("Ritmo, textura y lectura", pts)
        }

        // ---- Puntos clave
        run {
            val pts = ArrayList<Point>()
            val top = rh.ifEmpty { notes }
            val maxP = top.maxOf { it.pitch }
            val climax = top.first { it.pitch == maxP }
            val cb = score.measureOf(climax.startBeat)
            val avgTop = top.map { it.pitch }.average()
            if (maxP - avgTop >= 4) pts += Point("Punto culminante: compás $cb (${noteName(maxP, key)}, la nota más aguda de la melodía).", tone = Tone.KEY,
                advice = "Construye el crescendo hacia aquí y sitúa ahí la mayor intensidad de la obra; después, relaja.", fromBar = cb, toBar = cb)
            for ((i, p) in phrases.withIndex()) if (i > 0 && labelKind[i] == "nueva" && labels[i] != "A" && pts.count { it.text.contains("empieza la sección") } < 4)
                pts += Point("Compás ${p.fromBar}: empieza la sección ${labels[i]} (material nuevo).", fromBar = p.fromBar, toBar = p.toBar, tone = Tone.KEY,
                    advice = "Cambia algo el carácter (intensidad, color) para que se note que es otra idea.")
            for ((i, p) in phrases.withIndex()) if (i > 0 && labels[i] == "A" && labelKind[i] == "igual" && labels.subList(1, i).any { it != "A" && !it.startsWith("A") }) {
                pts += Point("Compás ${p.fromBar}: vuelve el tema principal (A).", fromBar = p.fromBar, toBar = p.toBar, tone = Tone.KEY); break
            }
            for (l in locals) pts += Point("Compás ${l.from}: cambio a ${keyName(l.k)}.", fromBar = l.from, toBar = l.to, tone = Tone.KEY)
            val ts = score.tempos.sortedBy { it.beat }
            for ((a, b) in ts.zipWithNext()) {
                if (abs(b.bpm - a.bpm) / a.bpm < 0.06) continue
                val bar = score.measureOf(b.beat)
                val txt = if (b.bpm < a.bpm) "más lento (♩ = ${(b.bpm * speed).roundToInt()})" else "más rápido (♩ = ${(b.bpm * speed).roundToInt()})"
                if (pts.count { it.text.contains("tempo") } < 6) pts += Point("Compás $bar: cambio de tempo, $txt.", fromBar = bar, toBar = bar)
            }
            val finalChord = barChords[total]?.lastOrNull() ?: barChords[total - 1]?.lastOrNull()
            if (finalChord != null) pts += Point("Final: ${chordName(finalChord, key)} (${roman(finalChord, key)})" + (cadence(total)?.let { ", con $it" } ?: "") + ".",
                fromBar = maxOf(firstBar, total - 1), toBar = total,
                advice = "Prepara el final: no aceleres; deja sonar el último acorde todo su valor y levanta las manos a la vez.")
            sections += Section("Puntos clave", pts.sortedBy { it.fromBar ?: 0 })
        }

        // ---- Puntos críticos
        run {
            val pts = ArrayList<Point>()
            val advised = HashSet<R>()
            for (p in topPassages) {
                val rs = p.bars.flatMap { it.reasons }.groupBy { it.r to it.hand }.values.map { g -> g.maxBy { it.weight } }.sortedByDescending { it.weight }.take(3)
                if (rs.isEmpty()) continue
                val hands = rs.mapNotNull { it.hand }.distinct()
                // El consejo de cada tipo de dificultad se da la primera vez; después, solo se recuerda
                val fresh = rs.map { it.r }.distinct().filter { advised.add(it) }
                val adv = if (fresh.isNotEmpty()) fresh.take(2).joinToString(" ") { advice(it) }
                    else "Mismo trabajo que en el pasaje anterior de este tipo."
                pts += Point("${barsText(p.from, p.to).replaceFirstChar { it.uppercase() }}: " + rs.joinToString("; ") { it.text } + ".",
                    advice = adv, fromBar = p.from, toBar = p.to, hand = hands.singleOrNull(), tone = Tone.CRITICAL, practice = true)
            }
            if (pts.isEmpty()) {
                if (p75 >= 6.0) pts += Point("Toda la obra va rápida (unas ${p75.roundToInt()} notas por segundo a tempo), sin un pasaje más difícil que otro.",
                    advice = advice(R.FAST), tone = Tone.CRITICAL)
                else pts += Point("No hay pasajes especialmente difíciles: el reto aquí es tocarla con pulso regular, buen sonido y expresión.", tone = Tone.TIP)
            }
            sections += Section("Puntos críticos", pts, intro = "Los pasajes que más cuestan (rapidez, saltos, acordes, pasos del pulgar, alteraciones, ritmo entre manos) y cómo atacarlos.")
        }

        // ---- Consejos del profesor
        run {
            val pts = ArrayList<Point>()
            pts += Point("Antes de tocar, escúchala entera siguiendo la partitura y canta la melodía. Si sabes cómo tiene que sonar, la aprenderás el doble de rápido.", tone = Tone.TIP)
            val I = spell(key.tonic, key) + if (key.minor) "m" else ""
            val IV = spell(key.tonic + 5, key) + if (key.minor) "m" else ""
            val V = spell(key.tonic + 7, key) + "7"
            pts += Point("Calienta en la tonalidad: escala y arpegio de $kName" + (if (key.minor) " (menor armónica, con ${spell(leading, key)})" else "") +
                " y la cadencia $I – $IV – $V – $I con las dos manos.", tone = Tone.TIP)
            if (topPassages.isNotEmpty()) pts += Point("Empieza por lo difícil: " + topPassages.take(3).joinToString(", ") { barsText(it.from, it.to) } +
                ". Apréndelos aparte, lento, antes que el resto: así no frenarán la obra cuando la encadenes.", tone = Tone.TIP)
            else pts += Point("Trabaja por frases: una frase cada vez, y no pases a la siguiente hasta que salga tres veces seguidas sin fallos.", tone = Tone.TIP)
            if (twoHands) {
                pts += if (indepBars > total / 5) Point("Manos separadas primero: cada mano lleva su ritmo. Junta las manos solo cuando cada una salga sin mirar, al 50 % del tempo.", tone = Tone.TIP)
                else Point("Las manos se mueven casi siempre a la vez: tras un par de repasos por separado, puedes juntarlas pronto y despacio.", tone = Tone.TIP)
            }
            val start = (targetBpm * 0.6).roundToInt()
            pts += Point("Tempo: empieza hacia ♩ = $start con metrónomo y sube 4–5 cada vez que salga tres veces seguidas limpia. Tempo final: ♩ = ${targetBpm.roundToInt()}.", tone = Tone.TIP)
            if (fingers.isNotEmpty()) pts += Point("Decide la digitación desde el primer día y no la cambies: la memoria de los dedos se construye repitiendo siempre los mismos dedos.", tone = Tone.TIP)
            if (twoHands) pts += Point("Equilibrio: la melodía canta por encima y el acompañamiento va más suave, como un fondo.", tone = Tone.TIP)
            pts += Point("Respira con las frases: termina cada frase un poco más suave, como al acabar una pregunta o una respuesta (${labels.size} frases: ${labels.joinToString(" ")}).", tone = Tone.TIP)
            if (repeatedBars > total / 3) pts += Point("Memoriza por secciones (${labels.map { it.trimEnd('\'') }.distinct().joinToString(", ")}): saber qué viene después es la mitad de tocarlo seguro.", tone = Tone.TIP)
            for (i in pts.indices) pts[i] = pts[i].copy(text = "${i + 1}. " + pts[i].text)
            pts += Point("Truco: el ensayo guiado de la app va frase a frase con estas mismas frases y te para en los compases donde fallas.", tone = Tone.TIP)
            sections += Section("Cómo abordarla", pts)
        }

        // ================================================================== secciones añadidas
        val critical = sections.first { it.title == "Puntos críticos" }
        val adviceSec = sections.first { it.title == "Cómo abordarla" }
        sections.remove(adviceSec)

        // ---- Dificultad y técnica
        val diffSection = run {
            val pts = ArrayList<Point>()
            val groupsOfR = listOf(
                "Velocidad" to setOf(R.FAST, R.REPEAT), "Saltos" to setOf(R.LEAP), "Acordes y octavas" to setOf(R.WIDE, R.BIGCHORD, R.OCTAVES),
                "Pasos del pulgar" to setOf(R.THUMB), "Independencia de manos" to setOf(R.INDEP, R.POLY), "Ritmo" to setOf(R.SYNC), "Lectura (alteraciones)" to setOf(R.ACC))
            val found = groupsOfR.map { (name, rs) ->
                val bars = infos.values.filter { b -> b.reasons.any { it.r in rs } }.map { it.bar }.sorted()
                val w = infos.values.sumOf { b -> b.reasons.filter { it.r in rs }.sumOf { it.weight } }
                Triple(name, bars, w)
            }.filter { it.second.isNotEmpty() }.sortedByDescending { it.third }
            val main = found.take(2).map { it.first.lowercase() }
            pts += Point("Nivel orientativo: $levelName ($level de 5)." + if (main.isNotEmpty()) " Lo que más pide: ${main.joinToString(" y ")}." else " No pide ninguna técnica especial.",
                tone = Tone.KEY)
            for ((name, bars, _) in found) pts += Point("$name: ${bars.size} ${if (bars.size == 1) "compás" else "compases"} (" +
                bars.take(6).joinToString(", ") + (if (bars.size > 6) "…" else "") + ").")
            Section("Dificultad y técnica que pide", pts, intro = "Qué recursos técnicos necesita la obra y en cuántos compases aparecen.")
        }

        // ---- Patrones reconocibles (escalas, arpegios, acordes) enlazados con ejercicios técnicos
        val EN = arrayOf("C", "C#", "D", "Eb", "E", "F", "F#", "G", "Ab", "A", "Bb", "B")
        fun specKey(t: Int, m: Boolean) = EN[t.mod(12)] + if (m) "m" else ""
        val patternSection = run {
            data class Run(val hand: Hand, val bar: Int, val scale: Boolean, val tonic: Int, val minor: Boolean, val span: Int)
            val runs = ArrayList<Run>()
            fun keyFor(pcs: Set<Int>): Pair<Int, Boolean>? {
                if (pcs.all { inKey(it) }) return key.tonic to key.minor
                val cands = allKeys.filter { (t, m) ->
                    val sc = (if (m) MINOR_SCALE else MAJOR_SCALE).map { (t + it) % 12 }.toSet() + if (m) setOf((t + 11) % 12) else emptySet()
                    pcs.all { it in sc } }
                return cands.minByOrNull { (t, m) -> abs(keyFromTonic(t, m).fifths - key.fifths) }
            }
            fun triadFor(pcs: Set<Int>): Pair<Int, Boolean>? {
                if (pcs.size < 2 || pcs.size > 3) return null
                val c = (0..11).flatMap { r -> listOf(r to false, r to true) }.filter { (r, m) ->
                    val t = setOf(r, (r + (if (m) 3 else 4)) % 12, (r + 7) % 12); pcs.all { it in t } && r in pcs }
                return c.minByOrNull { (r, m) -> if (inKey(r) && inKey((r + (if (m) 3 else 4)) % 12)) 0 else 1 }
            }
            for (h in Hand.entries) {
                val gs = if (h == Hand.RIGHT) rhGroups else lhGroups
                for (scale in listOf(true, false)) {
                    var a = 0
                    while (a < gs.size - 1) {
                        var b = a; var dir = 0
                        while (b + 1 < gs.size && gs[b].size == 1 && gs[b + 1].size == 1) {
                            val d = gs[b + 1][0].pitch - gs[b][0].pitch
                            val sd = Integer.signum(d)
                            val okStep = if (scale) abs(d) in 1..2 else abs(d) in 3..5
                            if (!okStep || (dir != 0 && sd != dir) || gs[b + 1][0].startBeat - gs[b][0].startBeat > 1.01) break
                            dir = sd; b++
                        }
                        val len = b - a + 1
                        if (len >= (if (scale) 6 else 4)) {
                            val ns = (a..b).map { gs[it][0].pitch }
                            val pcs = ns.map { it.mod(12) }.toSet()
                            val k = if (scale) keyFor(pcs) else triadFor(pcs)
                            if (k != null) runs += Run(h, score.measureOf(gs[a][0].startBeat), scale, k.first, k.second, ns.max() - ns.min())
                            a = b
                        } else a++
                    }
                }
            }
            val pts = ArrayList<Point>()
            val grouped = runs.groupBy { Triple(it.scale, it.tonic, it.minor) }.entries.sortedByDescending { it.value.size }.take(5)
            for ((k, rs) in grouped) {
                val (isScale, t, m) = k
                val hands = rs.map { it.hand }.distinct()
                val th = if (hands.size == 2) TechniqueHands.MJ else if (hands[0] == Hand.RIGHT) TechniqueHands.MD else TechniqueHands.MI
                val kn = keyName(keyFromTonic(t, m))
                val bars = rs.map { it.bar }.distinct().sorted()
                val spec = TechniqueSpec(if (isScale) TechniqueType.ESCALA else TechniqueType.ARPEGIO, specKey(t, m), th,
                    octaves = if (rs.maxOf { it.span } > 12) 2 else 1, noteValue = if (shortest < 0.9) 0.5 else 1.0, tempo = 72.0)
                pts += Point((if (isScale) "Fragmentos de la escala de $kn" else "Arpegios de ${spell(t, key)}${if (m) " menor" else " mayor"}") +
                    " en la " + hands.joinToString(" y ") { handText(it) } + ": " + barsList(bars) + ".",
                    advice = if (isScale) "Si dominas la escala de $kn con su digitación, estos pasajes salen casi solos." else "Practica el arpegio completo: la mano aprende la forma y estos pasajes se leen de un vistazo.",
                    fromBar = bars.first(), toBar = bars.first(), tone = Tone.TIP, exercise = spec)
            }
            if (lhPatternOut == "block" || lhPatternOut == "oompah")
                pts += Point("La mano izquierda toca acordes de la tonalidad: practica la cadencia I – IV – I – V – I de $kName.", tone = Tone.TIP,
                    exercise = TechniqueSpec(TechniqueType.ACORDES, specKey(key.tonic, key.minor), TechniqueHands.MI, tempo = 72.0))
            if (pts.isEmpty()) pts += Point("No hay escalas ni arpegios largos: la técnica de base es la de la tonalidad.", tone = Tone.INFO)
            pts += Point("Calentamiento en la tonalidad: escala de $kName con las dos manos.", tone = Tone.TIP,
                exercise = TechniqueSpec(TechniqueType.ESCALA, specKey(key.tonic, key.minor), TechniqueHands.MJ, octaves = 1, tempo = 72.0))
            Section("Patrones y técnica de base", pts, intro = "Escalas, arpegios y acordes que aparecen en la obra. «Practicar» abre el ejercicio técnico correspondiente.")
        }

        // ---- Tus fallos
        val errorSection = run {
            val pts = ArrayList<Point>()
            val all = HashMap<Int, Int>()
            for ((b, c) in errorHistory) all[b] = (all[b] ?: 0) + c
            for ((b, c) in errorsByBar) all[b] = (all[b] ?: 0) + c
            val worst = all.entries.filter { it.value >= 2 }.sortedByDescending { it.value }.take(4)
            if (worst.isEmpty()) pts += Point(if (all.isEmpty()) "Aún no hay datos: ensáyala y aquí verás en qué compases fallas más y qué hacer."
                else "Por ahora no fallas de forma repetida en ningún compás. ¡Bien!", tone = Tone.INFO)
            for ((bar, c) in worst) {
                val why = infos[bar]?.reasons?.maxByOrNull { it.weight }
                pts += Point("Compás $bar: " + (if (bar in errorHistory && bar !in errorsByBar) "aquí tropiezas a menudo" else "$c fallos") + (why?.let { " (aquí hay ${it.text})" } ?: "") + ".",
                    advice = (why?.let { advice(it.r) + " " } ?: "") + "Ensaya ese compás con el anterior y el siguiente a la mitad de tempo, hasta que salga cinco veces seguidas sin fallo.",
                    fromBar = maxOf(1, bar - 1), toBar = minOf(total, bar + 1), tone = Tone.CRITICAL, practice = true)
            }
            Section("Tus fallos", pts, intro = "Lo que la app ha oído en tus ensayos de esta obra.")
        }

        // ---- Plan de estudio
        val planSection = run {
            val pts = ArrayList<Point>()
            val start = (targetBpm * 0.6).roundToInt(); val mid1 = (targetBpm * 0.75).roundToInt(); val mid2 = (targetBpm * 0.9).roundToInt()
            pts += Point("Tempo de partida ♩ = $start → ♩ = $mid1 → ♩ = $mid2 → objetivo ♩ = ${targetBpm.roundToInt()}. Sube al siguiente cuando salga tres veces seguidas limpio.", tone = Tone.KEY)
            var step = 1
            pts += Point("${step++}. Conócela: escúchala con la partitura, mira su forma (${labels.joinToString(" ")}) y marca los puntos críticos.", tone = Tone.TIP)
            pts += Point("${step++}. Calentamiento diario (5 minutos): escala, arpegio y cadencia de $kName.", tone = Tone.TIP,
                exercise = TechniqueSpec(TechniqueType.ARPEGIO, specKey(key.tonic, key.minor), TechniqueHands.MJ, tempo = 72.0))
            // Secciones distintas, de la más difícil a la más fácil
            fun barScore(a: Int, b: Int) = (a..b).map { infos[it]?.score ?: 0.0 }.average()
            val sectionsToLearn = reps.map { (letter, i) -> Triple(letter, phrases[i], barScore(phrases[i].fromBar, phrases[i].toBar)) }
                .sortedByDescending { it.third }
            val maxS = sectionsToLearn.maxOfOrNull { it.third }?.coerceAtLeast(0.01) ?: 1.0
            for ((letter, ph, sc) in sectionsToLearn.take(8)) {
                val lvl = when { sc >= maxS * 0.75 && sc > 0.8 -> "la más exigente"; sc >= maxS * 0.4 && sc > 0.4 -> "dificultad media"; else -> "más sencilla" }
                val repeats = labels.count { it.trimEnd('\'') == letter.toString() } - 1
                pts += Point("${step++}. Sección $letter, ${barsText(ph.fromBar, ph.toBar)} ($lvl" + (if (repeats > 0) ", vuelve ${repeats} ${if (repeats == 1) "vez" else "veces"} más" else "") +
                    "): manos separadas a ♩ = $start, luego juntas.", fromBar = ph.fromBar, toBar = ph.toBar, tone = Tone.TIP, practice = true)
            }
            if (sectionsToLearn.size > 8) pts += Point("${step++}. Resto de secciones, en el mismo orden de la obra.", tone = Tone.TIP)
            pts += Point("${step++}. Encadena las secciones en el orden de la obra a ♩ = $start, prestando atención a los enlaces entre frases.", tone = Tone.TIP,
                fromBar = 1, toBar = total, practice = true)
            pts += Point("${step++}. Sube el tempo por etapas (♩ = $mid1, $mid2, ${targetBpm.roundToInt()}) y, cuando la tengas, añade los matices y el carácter.", tone = Tone.TIP)
            pts += Point("${step}. Una vez al día, tócala entera sin parar aunque falles, como en un concierto: así aprendes a seguir.", tone = Tone.TIP)
            Section("Plan de estudio", pts, intro = "En qué orden estudiarla: primero lo difícil y lo que no se repite; las repeticiones, después.")
        }

        // ---- Contexto e interpretación
        val contextSection = run {
            val pts = ArrayList<Point>()
            val text = ((composer ?: "") + " " + (title ?: "")).lowercase()
            val who = COMPOSERS.firstOrNull { c -> c.keys.any { text.contains(it) } }
            if (who != null) {
                pts += Point("${who.name} (${who.dates}) · ${ERA_NAME[who.era]}. ${who.text}", tone = Tone.KEY)
                pts += Point(ERA_STYLE.getValue(who.era), tone = Tone.TIP)
            }
            GENRES.firstOrNull { g -> g.keys.any { text.contains(it) } }?.let { pts += Point(it.text, tone = Tone.KEY) }
            if (who == null && !composer.isNullOrBlank() && OWN.none { composer.contains(it, ignoreCase = true) }) pts += Point("No reconozco al compositor: la interpretación sale del análisis de las notas.")
            // Matices y carácter deducidos de la obra
            val startDyn = when { key.minor && targetBpm < 80 -> "p (piano)"; targetBpm > 120 && !key.minor -> "f (forte)"; else -> "mf (mezzoforte)" }
            pts += Point("Carácter: " + when {
                key.minor && targetBpm < 80 -> "íntimo y cantado; toca legato y deja respirar los finales de frase."
                key.minor -> "enérgico y algo dramático; marca bien los tiempos fuertes."
                targetBpm < 72 -> "sereno y cantabile; legato y sonido redondo."
                targetBpm > 120 -> "vivo y brillante; articulación ligera y clara."
                else -> "amable y natural; frasea como si cantaras."
            }, tone = Tone.TIP)
            val top = rh.ifEmpty { notes }
            val topMax = top.maxOf { n -> n.pitch }
            val climaxBar = score.measureOf(top.first { it.pitch == topMax }.startBeat)
            val dyn = ArrayList<String>()
            dyn += "empieza en $startDyn"
            dyn += "crece hacia el punto culminante (compás $climaxBar) y relaja después"
            val bStart = phrases.indices.firstOrNull { it > 0 && labelKind[it] == "nueva" }
            if (bStart != null) dyn += "en la sección ${labels[bStart]} (compás ${phrases[bStart].fromBar}) cambia de color para que contraste con A"
            if (repeatedBars > 0) dyn += "cuando algo se repite, varíalo (más suave o más fuerte la segunda vez) para que no suene igual"
            dyn += "las semicadencias quedan abiertas y las cadencias perfectas cierran: termina estas más suave"
            pts += Point("Plan de matices: " + dyn.joinToString("; ") + ".", tone = Tone.TIP,
                advice = "Los ficheros MIDI no traen los matices de la edición: si tienes la partitura impresa, manda lo que ponga allí.")
            if (score.pedal.isEmpty() && (who == null || who.era >= 2) && (lhPatternOut == "broken" || lhPatternOut == "alberti" && targetBpm < 80))
                pts += Point("Pedal: el fichero no lo marca, pero los acordes desplegados de la mano izquierda lo agradecen; cámbialo con cada acorde, sin emborronar.", tone = Tone.TIP)
            Section("Contexto e interpretación", pts)
        }

        val out = ArrayList<Section>()
        out += diffSection
        out += contextSection
        out += sections.filter { it !== critical }
        out += patternSection
        out += critical
        out += errorSection
        out += planSection
        out += adviceSec.copy(title = "Consejos")
        val infosOfPhrases = phrases.indices.map { i ->
            PhraseInfo(phrases[i].fromBar, phrases[i].toBar, labels[i], labelKind[i],
                if (labelKind[i] == "nueva") null else reps.firstOrNull { it.first == labels[i].first() }?.second)
        }
        return PieceAnalysis(kName, level, levelName, summary, out, chordChart, key, infosOfPhrases)
    }
}
