package com.pianopro.core.compose

import com.pianopro.core.model.ChordSymbol
import com.pianopro.core.model.Hand
import com.pianopro.core.model.PedalSpan
import com.pianopro.core.model.Score
import com.pianopro.core.model.TempoChange
import kotlin.math.abs
import kotlin.random.Random

/** Formas del compositor clásico, cada una al estilo de un gran maestro. */
enum class ClassicalForm(val label: String, val master: String, val emoji: String, val description: String) {
    PRELUDIO("Preludio", "Bach", "🕯️", "Acordes arpegiados que avanzan por progresiones, modulan a la dominante y terminan sobre un pedal."),
    INVENCION("Invención a dos voces", "Bach", "🔀", "Contrapunto: un tema que pasa de una mano a otra, imitaciones, episodios en progresión y modulaciones."),
    CORAL("Coral a cuatro voces", "Bach", "⛪", "Una melodía de himno armonizada a cuatro voces con conducción de voces de escuela y calderones."),
    MINUETO("Minueto", "Mozart", "🎀", "Danza en 3/4 en forma binaria: el tema modula a la dominante, contraste y vuelta al tono."),
    SONATINA("Sonatina", "Clementi y Mozart", "🎹", "Forma sonata: exposición con dos temas, desarrollo y reexposición, con bajo Alberti."),
    SONATA("Sonata dramática", "Beethoven", "⚡", "Forma sonata en menor, con contrastes bruscos y un desarrollo tormentoso."),
    VARIACIONES("Tema y variaciones", "Mozart", "🔄", "Un tema sencillo y sus variaciones: semicorcheas, tresillos, en menor, melodía en la izquierda, adagio y final."),
    NOCTURNO("Nocturno", "Chopin", "🌙", "Melodía cantabile sobre arpegios amplios, armonía cromática y adornos."),
    VALS("Vals romántico", "Chopin", "🥀", "Vals brillante y nostálgico, con un trío en otra tonalidad."),
    CARACTER("Pieza de carácter", "Schumann", "📖", "Pieza íntima a cuatro voces que cantan, con armonía rica, como las Escenas de niños."),
}

data class ClassicalRequest(
    val form: ClassicalForm? = null,
    val tonic: Int? = null,
    val minor: Boolean? = null,
    val length: PieceLength = PieceLength.MEDIA,
    val seed: Long = System.nanoTime(),
)

/**
 * Compositor clásico: escribe obras con las formas y las técnicas de los grandes maestros (armonía funcional,
 * conducción de voces sin quintas ni octavas paralelas, contrapunto a dos voces, forma sonata, variación…).
 */
object ClassicalComposer {

    // ---------- Frases de cuatro compases en cifrado romano («|» separa compases; «,» acordes dentro del compás)
    private val MAJ_ANTE = listOf("I | V65,I | IV,ii6 | V", "I | ii6 | V65/V | V", "I,V6 | vi,IV | ii6,V65/V | V", "I | IV,I6 | ii65,V65/V | V", "I | V43,I6 | IV,V65/V | V")
    private val MAJ_CONS = listOf("I | IV,ii6 | I64,V7 | I", "I,V6 | vi,ii6 | I64,V7 | I", "I | V65,I | ii65,V7 | I", "I6 | IV,ii6 | I64,V7 | I")
    private val MAJ_TO_V = listOf("I | vi,@V,ii6 | I64,V7 | I", "I | IV,@V,IV | ii65,V7 | I", "I,vi | @V,ii6,V65/V | I64,V7 | I")
    private val MIN_ANTE = listOf("i | V65,i | iv,iiø65 | V", "i | iv6,V | bVI,iv6 | V", "i,V6 | i,iv6 | iiø65,V65/V | V")
    private val MIN_CONS = listOf("i | iv,iiø65 | i64,V7 | i", "i | bVI,iv6 | i64,V7 | i", "i,V6 | bVI,iv | i64,V7 | i")
    private val MIN_TO_III = listOf("i | iv,@III,ii6 | I64,V7 | I", "i | bVI,@III,IV | ii65,V7 | I")

    private fun bars(s: String) = s.split("|").map { it.trim() }.filter { it.isNotEmpty() }

    fun compose(req: ClassicalRequest): Composition {
        val rnd = Random(req.seed)
        val form = req.form ?: rnd.pick(ClassicalForm.entries)
        val minor = req.minor ?: when (form) {
            ClassicalForm.SONATA -> true
            ClassicalForm.NOCTURNO, ClassicalForm.VALS, ClassicalForm.CARACTER, ClassicalForm.INVENCION, ClassicalForm.PRELUDIO, ClassicalForm.CORAL -> rnd.nextDouble() < 0.4
            else -> rnd.nextDouble() < 0.2
        }
        val tonic = req.tonic ?: rnd.pick(if (minor) listOf(9, 4, 2, 7, 0) else listOf(0, 7, 5, 2, 10, 3))
        val key = Key(tonic, if (minor) Scale.MENOR else Scale.MAYOR)
        val r = when (form) {
            ClassicalForm.PRELUDIO -> preludio(key, req.length, rnd)
            ClassicalForm.INVENCION -> invencion(key, req.length, rnd)
            ClassicalForm.CORAL -> coral(key, req.length, rnd)
            ClassicalForm.CARACTER -> caracter(key, req.length, rnd)
            ClassicalForm.VARIACIONES -> variaciones(key, req.length, rnd)
            else -> homophonic(form, key, req.length, rnd)
        }
        val name = when (form) {
            ClassicalForm.PRELUDIO -> "Preludio en ${key.name}"
            ClassicalForm.INVENCION -> "Invención en ${key.name}"
            ClassicalForm.CORAL -> "Coral «${Composer.title(rnd)}»"
            ClassicalForm.MINUETO -> "Minueto en ${key.name}"
            ClassicalForm.SONATINA -> "Sonatina en ${key.name}"
            ClassicalForm.SONATA -> "Sonata «${rnd.pick(listOf("Tempestad", "Destino", "Patética", "Del fuego", "Heroica", "Del invierno"))}» en ${key.name}"
            ClassicalForm.VARIACIONES -> "Tema y variaciones en ${key.name}"
            ClassicalForm.NOCTURNO -> "Nocturno en ${key.name}"
            ClassicalForm.VALS -> "Vals en ${key.name}"
            ClassicalForm.CARACTER -> "«${Composer.title(rnd)}», pieza de carácter"
        }
        val score = r.first.copy(title = name)
        val summary = "${form.label} al estilo de ${form.master} · ${key.name} · ${Math.round(score.baseTempo)} ppm · ${score.totalMeasures()} compases"
        return Composition(score, name, summary, r.second, req.seed, "clasico-" + form.name.lowercase())
    }

    // =====================================================================================================
    // Herramientas comunes

    /** Obra en construcción para las formas que no usan [PieceWriter]. */
    private class Work(val home: Key, val num: Int, val den: Int) {
        val notes = ArrayList<N>()
        val spans = ArrayList<HSpan>()
        val pedals = ArrayList<PedalSpan>()
        val tempos = ArrayList<Pair<Double, Double>>()
        val barLen = num * 4.0 / den
        fun harmAt(t: Double) = spans.lastOrNull { t >= it.start - 1e-6 }?.harm ?: home.let { Harm(it.tonic, CType.MAJ) }
        fun keyAt(t: Double) = spans.lastOrNull { t >= it.start - 1e-6 }?.key ?: home

        /** Pone los acordes de una lista de compases (con «@V» para cambiar de tonalidad). Devuelve la tonalidad final. */
        fun chords(barTokens: List<String>, startBar: Int, startKey: Key): Key {
            var local = startKey
            for ((i, tok) in barTokens.withIndex()) {
                val parts = tok.split(",").map { it.trim() }.filter { it.isNotEmpty() }.filter { p -> if (p.startsWith("@")) { local = modKey(p, home); false } else true }
                val d = barLen / parts.size
                parts.forEachIndexed { k, sym -> spans += HSpan((startBar + i) * barLen + k * d, d, Roman.parse(sym, local.tonic), local) }
            }
            return local
        }

        fun score(bpm: Double): Score {
            val ts = listOf(TempoChange(0.0, bpm)) + tempos.sortedBy { it.first }.map { TempoChange(it.first, bpm * it.second) }
            val chords = ArrayList<ChordSymbol>(); var last = ""
            for (s in spans) if (s.harm.name != last) { chords += ChordSymbol(s.start, s.harm.name); last = s.harm.name }
            val ns = notes.filter { it.dur > 0.01 }.distinctBy { Triple(it.hand, it.pitch, Math.round(it.start * 1000)) }.sortedWith(compareBy({ it.start }, { it.pitch }))
            return Score("", ns.map { it.toScore() }, ts, num, den, 0.0, pedals.toList(), home.fifths, home.minor, chords = chords)
        }
    }

    fun modKey(marker: String, home: Key): Key {
        val m = marker.removePrefix("@")
        val minorM = m.firstOrNull()?.isLowerCase() == true
        var acc = 0; var r = m
        while (r.startsWith("b") || r.startsWith("#")) { acc += if (r[0] == 'b') -1 else 1; r = r.substring(1) }
        val off = mapOf("I" to 0, "II" to 2, "III" to 4, "IV" to 5, "V" to 7, "VI" to 9, "VII" to 11)
        val base = listOf("VII", "III", "IV", "VI", "II", "V", "I").firstOrNull { r.uppercase().startsWith(it) } ?: "I"
        val minorAdj = if (home.minor && base in listOf("III", "VI", "VII") && acc == 0) -1 else 0
        return Key((home.tonic + off.getValue(base) + acc + minorAdj).mod(12), if (minorM) Scale.MENOR else Scale.MAYOR)
    }

    /**
     * Línea de contrapunto contra otra voz: en cada posición elige la nota que mejor suena con la otra voz (terceras y sextas
     * mejor que quintas y octavas, nada de quintas u octavas paralelas, disonancias solo de paso), por grados conjuntos
     * cuando se puede y en movimiento contrario.
     */
    private fun counter(w: Work, positions: List<Pair<Double, Double>>, other: List<N>, low: Int, high: Int, start: Int, hand: Hand, vel: Int, rnd: Random, below: Boolean): List<N> {
        val out = ArrayList<N>()
        var prev = start
        var prev2 = Int.MIN_VALUE
        var prevOther: Int? = null
        var prevInt: Int? = null
        for ((t, d) in positions) {
            val o = other.lastOrNull { it.start <= t + 1e-6 && it.start + it.dur > t + 1e-6 }?.pitch
            val h = w.harmAt(t); val key = w.keyAt(t)
            val strong = Melody.isStrong(t - Math.floor(t / w.barLen) * w.barLen, 1.0)
            var best = prev; var bc = Double.MAX_VALUE
            for (q in maxOf(low, prev - 7)..minOf(high, prev + 7)) {
                if (!key.has(q) && !h.has(q)) continue
                var c = abs(q - prev).let { if (it <= 2) 0.0 else if (it <= 5) 1.0 + 0.2 * it else 3.0 + 0.4 * it }
                if (q == prev) c += 2.5
                if (q == prev2) c += 1.8   // nada de trinos de dos notas
                if (strong && !h.has(q)) c += 5.0
                if (!strong && !h.has(q) && abs(q - prev) > 2) c += 3.0     // nota de paso: por grado
                if (o != null) {
                    val iv = abs(o - q) % 12
                    c += when (iv) { 3, 4, 8, 9 -> 0.0; 0 -> 1.5; 7 -> 1.0; 5 -> if (below) 2.0 else 1.0; else -> if (strong) 7.0 else 1.5 }
                    if (below && q >= o) c += 12.0
                    if (!below && q <= o) c += 12.0
                    if (abs(o - q) > 24) c += 3.0
                    if (prevInt != null && prevOther != null && (iv == 0 || iv == 7) && prevInt == iv && q != prev && o != prevOther) c += 25.0
                    if (prevOther != null && Integer.signum(q - prev) == -Integer.signum(o - prevOther) && q != prev) c -= 0.6
                }
                c += rnd.nextDouble() * 0.8
                if (c < bc) { bc = c; best = q }
            }
            out += N(best, t, d, vel + if (strong) 4 else 0, hand)
            prevInt = o?.let { abs(it - best) % 12 }
            prevOther = o
            prev2 = prev
            prev = best
        }
        return out
    }

    // =====================================================================================================
    // PRELUDIO (Bach)

    private fun preludio(key: Key, len: PieceLength, rnd: Random): Pair<Score, List<String>> {
        val plan: String = if (!key.minor) {
            val open = "I | ii42 | V65 | I"
            val toV = rnd.pick(listOf("vi | V42/V | V6 | V7/V", "I6 | IV | V43/V | V7/V"))
            val inV = "@V I | ii42 | V65 | I"
            val seq = "@V vi | ii | V7 | I | IV | vii° | iii | vi"
            val back = "@I I7 | IV | #iv°7 | I/5 | V7 | #iv°7/5 | V7"
            val coda = "I7/1 | IV/1 | V7/1 | I"
            when (len) {
                PieceLength.CORTA -> "$open | $toV | @V I | @I V7 | I/5 | V7 | I7/1 | IV/1 | V7/1 | I"
                PieceLength.MEDIA -> "$open | $toV | $inV | $back | $coda"
                PieceLength.LARGA -> "$open | $toV | $inV | $seq | $back | $coda"
            }
        } else {
            val open = "i | iiø42 | V65 | i"
            val toIII = "iv6 | bVII7 | @III I | ii42 | V65 | I"
            val seq = "@III vi | ii | V7 | I | IV | vii° | iii | vi"
            val back = "@i V7/iv | iv | vii°7 | i/5 | V7 | #iv°7/5 | V7"
            val coda = "I7/1 | iv/1 | V7/1 | I"
            when (len) {
                PieceLength.CORTA -> "$open | iv6 | bVII7 | @III I | @i V7 | i/5 | V7 | I7/1 | iv/1 | V7/1 | I"
                PieceLength.MEDIA -> "$open | $toIII | $back | $coda"
                PieceLength.LARGA -> "$open | $toIII | $seq | $back | $coda"
            }
        }
        val toks = bars(plan)
        val w = Work(key, 4, 4)
        w.chords(toks, 0, key)
        // Un acorde por compás, a cinco voces, con la conducción de voces de un coral
        val harms = toks.indices.map { w.harmAt(it * 4.0 + 0.01) }
        val voicing = VoiceLeader.voice(harms, VoiceLeader.PRELUDE5)
        val fig = rnd.nextInt(3)
        val nb = toks.size
        for (b in 0 until nb) {
            val v = voicing[b]; val t0 = b * 4.0
            // Arco dinámico: crece hasta el pedal de dominante y se apaga al final
            val arc = (b.toDouble() / (nb - 1))
            val vel = (54 + 22 * Math.sin(Math.PI * minOf(1.0, arc * 1.15))).toInt()
            fun hnd(i: Int) = if (i <= 1) Hand.LEFT else Hand.RIGHT
            if (b == nb - 1) {
                // Acorde final arpegiado y largo
                v.forEachIndexed { i, p -> w.notes += N(p, t0 + i * 0.12, 4.0 - i * 0.12, 60, hnd(i)) }
                continue
            }
            when (fig) {
                0 -> for (half in 0..1) {
                    val t = t0 + half * 2
                    w.notes += N(v[0], t, 2.0, vel, Hand.LEFT); w.notes += N(v[1], t + 0.25, 1.75, vel - 6, Hand.LEFT)
                    listOf(2, 3, 4, 2, 3, 4).forEachIndexed { k, i -> w.notes += N(v[i], t + 0.5 + k * 0.25, 0.25, vel - 4 + (if (k == 0) 4 else 0), Hand.RIGHT) }
                }
                1 -> listOf(0, 1, 2, 3, 4, 3, 2, 1, 0, 1, 2, 3, 4, 3, 2, 1).forEachIndexed { k, i -> w.notes += N(v[i], t0 + k * 0.25, 0.25, vel + (if (k % 4 == 0) 4 else -2), hnd(i)) }
                else -> listOf(listOf(0, 2, 3), listOf(4, 3, 2), listOf(1, 2, 3), listOf(4, 3, 2)).forEachIndexed { beat, g ->
                    g.forEachIndexed { k, i -> w.notes += N(v[i], t0 + beat + k / 3.0, 1.0 / 3.0, vel + (if (k == 0) 3 else -3), hnd(i)) } }
            }
            if (fig == 2) w.pedals += PedalSpan(t0, t0 + 3.95)
        }
        w.tempos += (nb - 2) * 4.0 to 0.9; w.tempos += (nb - 1) * 4.0 to 0.7
        val bpm = if (fig == 2) 60.0 + rnd.nextInt(12) else 66.0 + rnd.nextInt(14)
        val details = listOf(
            "Forma: preludio de un solo movimiento continuo, como los del Clave bien temperado: cada compás es un acorde que se desgrana con la misma figura.",
            "Recorrido armónico: empieza en ${key.name}, modula a ${if (key.minor) "su relativo mayor" else "la dominante"}, vuelve por un acorde de séptima disminuida, se detiene sobre un pedal de dominante y acaba sobre un pedal de tónica${if (key.minor) " con tercera de picardía (acorde mayor final)" else ""}.",
            "Las cinco voces se mueven lo menos posible de un acorde a otro, sin quintas ni octavas paralelas.",
            "Figura: " + listOf("bajo y tenor largos con tres notas arriba repetidas (como el Preludio en Do)", "arpegio que sube y baja por las dos manos", "tresillos que se reparten entre las dos manos").get(fig) + ".",
        )
        return w.score(bpm) to details
    }

    // =====================================================================================================
    // INVENCIÓN A DOS VOCES (Bach)

    private fun invencion(key: Key, len: PieceLength, rnd: Random): Pair<Score, List<String>> {
        val w = Work(key, 4, 4)
        // Sujeto: cabeza en semicorcheas (tras un silencio) y cola en corcheas, en grados desde la tónica
        val heads = listOf(intArrayOf(0, 1, 2, 3, 1, 2, 0), intArrayOf(0, 1, 2, 0, -1, 0, 1), intArrayOf(0, -1, 0, 2, 1, 2, 4), intArrayOf(0, 2, 1, 0, -1, 0, 2), intArrayOf(0, 1, 0, -1, -2, -1, 0))
        val tails = listOf(intArrayOf(4, 7, 6, 7), intArrayOf(4, 2, 3, 1), intArrayOf(-1, 4, 3, 4), intArrayOf(5, 4, 3, 2), intArrayOf(2, 4, 3, 1))
        val head = rnd.pick(heads); val tail = rnd.pick(tails)
        val subjRhythm = (1..7).map { it * 0.25 to 0.25 } + (0..3).map { 2.0 + it * 0.5 to 0.5 }
        val subjSteps = head.toList() + tail.toList()

        fun subject(at: Double, k: Key, startPitch: Int, hand: Hand, fragment: Boolean, inverted: Boolean, vel: Int): List<N> {
            val d0 = k.pitchToDegree(startPitch)
            val n = if (fragment) 7 else subjSteps.size
            return (0 until n).map { i ->
                val st = if (inverted) -subjSteps[i] else subjSteps[i]
                N(k.degreeToPitch(d0 + st), at + subjRhythm[i].first, subjRhythm[i].second, vel + if (i == 0 || i == 7) 6 else 0, hand)
            }
        }
        fun tonicNear(k: Key, near: Int) = (near - 6..near + 6).first { it.mod(12) == k.tonic }

        // Cada compás: armonía, qué hace la derecha y qué la izquierda
        // S = sujeto, C = contrasujeto, F/Fi = cabeza del sujeto (o invertida) en progresión, E = contrapunto en corcheas,
        // R = escala a la cadencia, K = bajo de cadencia, H = llegada, Z = acorde final
        data class B(val harm: String, val rh: String, val lh: String)
        val mj = !key.minor
        val exposition = if (mj) listOf(B("I", "S", "-"), B("I", "C", "S"), B("@V,I", "S", "C"), B("@V,I,V7", "C", "S"))
            else listOf(B("i", "S", "-"), B("i", "C", "S"), B("@v,i", "S", "C"), B("@v,i,V7", "C", "S"))
        val episode1 = if (mj) listOf(B("@V,I,IV", "F", "E"), B("@V,vii°,iii", "F", "E"), B("@V,ii6,V7", "R", "K"), B("@V,I", "H", "H"))
            else listOf(B("@v,i,iv", "F", "E"), B("@v,bVII,bIII", "F", "E"), B("@v,iiø65,V7", "R", "K"), B("@v,i", "H", "H"))
        val rel = if (mj) "@vi" else "@III"
        val middle = if (mj) listOf(B("$rel,i", "S", "C"), B("$rel,i", "C", "S"), B("$rel,iv,bVII", "Fi", "E"), B("$rel,bIII,bVI", "Fi", "E"), B("$rel,iiø65,V7", "R", "K"), B("$rel,i", "H", "H"))
            else listOf(B("$rel,I", "S", "C"), B("$rel,I", "C", "S"), B("$rel,IV,vii°", "Fi", "E"), B("$rel,iii,vi", "Fi", "E"), B("$rel,ii6,V7", "R", "K"), B("$rel,I", "H", "H"))
        val recap = if (mj) listOf(B("@I,V7/IV,IV", "F", "E"), B("@I,ii,V", "F", "E"), B("@I,I", "C", "S"), B("@I,I,IV", "S", "C"), B("@I,ii6,V7", "R", "K"), B("@I,I", "Z", "Z"))
            else listOf(B("@i,V7/iv,iv", "F", "E"), B("@i,iiø65,V", "F", "E"), B("@i,i", "C", "S"), B("@i,i,iv", "S", "C"), B("@i,iiø65,V7", "R", "K"), B("@i,I", "Z", "Z"))
        val planB = when (len) { PieceLength.CORTA -> exposition + episode1.take(2) + recap.drop(2); PieceLength.MEDIA -> exposition + episode1 + middle.take(2) + middle.drop(4) + recap; PieceLength.LARGA -> exposition + episode1 + middle + recap }
        for ((i, b) in planB.withIndex()) w.chords(listOf(b.harm), i, key)
        var rhLast = tonicNear(key, 72); var lhLast = tonicNear(key, 50)
        for ((i, b) in planB.withIndex()) {
            val t = i * 4.0
            val k = w.keyAt(t + 0.01)
            val vel = 66 + (if (i in planB.size / 3..2 * planB.size / 3) 6 else 0)
            fun posEighths(from: Double, to: Double, step: Double) = generateSequence(from) { it + step }.takeWhile { it < to - 1e-6 }.map { it to step }.toList()
            fun place(spec: String, hand: Hand, otherNotes: List<N>): List<N> {
                val hi = hand == Hand.RIGHT
                val near = if (hi) rhLast else lhLast
                val lo = if (hi) 62 else 38; val up = if (hi) 84 else 62
                return when (spec) {
                    "S" -> subject(t, k, tonicNear(k, near.coerceIn(lo + 5, up - 10)), hand, false, false, vel)
                    "F", "Fi" -> {
                        // Episodio: la cabeza del sujeto en progresión, una vez por cada medio compás
                        (0..1).flatMap { half ->
                            val h = w.harmAt(t + half * 2 + 0.01)
                            val sp = Melody.nearestChordTone(near.coerceIn(lo + 5, up - 8) - half * 2, h, near)
                            subject(t + half * 2 - 0.0, k, sp, hand, true, spec == "Fi", vel).map { it.copy(start = it.start) }.filter { it.start < t + half * 2 + 2 }
                        }
                    }
                    "C", "E" -> {
                        // Contrasujeto: corcheas contra las semicorcheas del otro y semicorcheas contra sus corcheas
                        val pos = if (spec == "C") posEighths(t, t + 2, 0.5) + posEighths(t + 2, t + 4, 0.25) else posEighths(t, t + 4, 0.5)
                        counter(w, pos, otherNotes, lo, up, near, hand, vel - 6, rnd, below = !hi)
                    }
                    "R" -> {
                        // Escala hacia la cadencia
                        val tonicTarget = (lo + 4..up - 2).filter { it.mod(12) == k.tonic }.minByOrNull { abs(it - near) } ?: near
                        val offs = listOf(8, 7, 6, 5, 4, 3, 2, 1, 0, -1, -3, -2, -1, 0, 2, 1)
                        var last = Int.MIN_VALUE
                        offs.mapIndexed { j, o ->
                            var p = k.step(tonicTarget, o)
                            val h = w.harmAt(t + j * 0.25)
                            // La sensible de la dominante, alterada
                            val sharp = h.third(); if ((p + 1).mod(12) == sharp && !k.has(sharp)) p += 1
                            if (j % 4 == 0 && !h.has(p)) { val q = Melody.nearestChordTone(p, h, p); if (q != last) p = q }
                            last = p
                            N(p, t + j * 0.25, 0.25, vel - 4, hand)
                        }
                    }
                    "K" -> {
                        // Bajo de la cadencia: el bajo de cada acorde en negras, con salto de octava
                        (0 until 4).map { j -> val h = w.harmAt(t + j + 0.01); val p = (36..55).filter { it.mod(12) == h.bassPc }.minByOrNull { abs(it - lhLast) }!!; N(if (j % 2 == 1) p - 12 else p, t + j, 1.0, vel, hand) }
                            .map { if (it.pitch < 33) it.copy(pitch = it.pitch + 12) else it }
                    }
                    "H" -> {
                        val h = w.harmAt(t + 0.01)
                        val p = if (hi) (rhLast - 4..rhLast + 4).filter { it.mod(12) == k.tonic || h.has(it) }.minByOrNull { abs(it - rhLast) }!! else (36..52).first { it.mod(12) == h.root }
                        listOf(N(p, t, 2.0, vel, hand)) + (if (!hi) counter(w, posEighths(t + 2, t + 4, 0.5), emptyList(), lo, up, p, hand, vel - 8, rnd, true) else subject(t + 2.0 - 0.25, k, p, hand, true, false, vel).filter { it.start >= t + 2 })
                    }
                    "Z" -> {
                        val h = w.harmAt(t + 0.01)
                        if (hi) VoiceLeader.close(h, rhLast.coerceIn(66, 78), 3).map { N(it, t, 4.0, 64, hand) }
                        else { val b = (36..47).first { it.mod(12) == h.root }; listOf(N(b, t, 4.0, 64, hand), N(b + 12, t, 4.0, 60, hand)) }
                    }
                    else -> emptyList()
                }
            }
            // Primero la voz que lleva el tema; la otra se escribe contra ella
            val rhFirst = b.rh in listOf("S", "F", "Fi", "R", "H", "Z")
            val first = if (rhFirst) place(b.rh, Hand.RIGHT, emptyList()) else place(b.lh, Hand.LEFT, emptyList())
            val second = if (rhFirst) place(b.lh, Hand.LEFT, first) else place(b.rh, Hand.RIGHT, first)
            val rh = if (rhFirst) first else second; val lh = if (rhFirst) second else first
            w.notes += rh; w.notes += lh
            rh.lastOrNull()?.let { rhLast = it.pitch }; lh.lastOrNull()?.let { lhLast = it.pitch }
        }
        w.tempos += (planB.size - 2) * 4.0 + 2 to 0.9; w.tempos += (planB.size - 1) * 4.0 to 0.8
        val details = listOf(
            "Forma: invención a dos voces. El tema (sujeto) se presenta en una mano y la otra lo imita; luego pasa a la dominante, hay episodios con la cabeza del tema en progresión, una sección en ${if (key.minor) "el relativo mayor" else "el relativo menor"} y la vuelta al tono.",
            "El sujeto empieza con semicorcheas por grados y termina con corcheas por saltos; el contrasujeto hace justo lo contrario (corcheas contra semicorcheas) para que las dos voces se oigan.",
            "La segunda voz se escribe nota a nota contra la primera: terceras y sextas, disonancias solo de paso y sin quintas ni octavas paralelas.",
        )
        return w.score(72.0 + rnd.nextInt(16)) to details
    }

    // =====================================================================================================
    // CORAL (Bach) y PIEZA DE CARÁCTER (Schumann): armonizar una melodía a cuatro voces

    private enum class Cad { PAC, HC, IAC, DC }

    /** Acordes posibles para una nota de la melodía en una tonalidad. */
    private fun chordOptions(pc: Int, key: Key, last: Boolean): List<Harm> {
        val syms = if (!key.minor) listOf("I", "ii", "iii", "IV", "V", "vi", "V7", "ii6", "I6", "IV6", "V6", "vii°6", "ii65", "V65", "V7/V", "V65/V", "V7/vi", "V7/IV")
            else listOf("i", "iv", "V", "bVI", "bIII", "V7", "i6", "iv6", "V6", "ii°6", "iiø65", "vii°7", "V65", "bVII", "V7/iv", "V7/bIII")
        return syms.map { Roman.parse(it, key.tonic) }.filter { it.has(pc) }
    }

    private fun motionCost(a: Harm, b: Harm, key: Key): Double {
        val rm = (b.root - a.root).mod(12)
        var c = when (rm) { 5 -> 0.0; 2 -> 0.5; 9, 8 -> 0.7; 7 -> 1.2; 3, 4 -> 1.3; 10 -> 1.6; 0 -> if (a.bass != b.bass) 0.8 else 2.0; else -> 1.5 }
        val degA = (a.root - key.tonic).mod(12); val degB = (b.root - key.tonic).mod(12)
        // La dominante no vuelve a la subdominante
        if (degA == 7 && (degB == 5 || degB == 2)) c += 3.0
        // Dominantes secundarias: resuelven a su tónica
        if (a.type == CType.DOM7 && degA != 7 && rm != 5) c += 4.0
        if (a.type == CType.DIM7 || a.type == CType.DIM) if (rm != 1 && rm != 5) c += 2.0
        if (a.bass != null) c += 0.15
        if (b.type == CType.DOM7 && degB != 7) c += 0.6
        return c
    }

    /** Elige los acordes de una frase (programación dinámica) respetando la cadencia final. */
    private fun harmonize(melody: List<Int>, key: Key, cad: Cad, rnd: Random): List<Harm> {
        val n = melody.size
        val opts = melody.mapIndexed { i, p ->
            var o = chordOptions(p.mod(12), key, i == n - 1)
            val tonicTriad = if (key.minor) CType.MIN else CType.MAJ
            when {
                i == n - 1 && cad == Cad.PAC -> o = o.filter { it.root == key.tonic && it.bass == null && it.type == tonicTriad }
                i == n - 1 && cad == Cad.IAC -> o = o.filter { it.root == key.tonic }
                i == n - 1 && cad == Cad.HC -> o = o.filter { (it.root - key.tonic).mod(12) == 7 && it.bass == null }
                i == n - 1 && cad == Cad.DC -> o = o.filter { (it.root - key.tonic).mod(12) == (if (key.minor) 8 else 9) }
                i == n - 2 && cad != Cad.HC -> o = o.filter { (it.root - key.tonic).mod(12) == 7 && it.bass == null || (cad == Cad.IAC && it.type == CType.DIM) }
                i == 0 -> o = o.filter { it.root == key.tonic || (it.root - key.tonic).mod(12) == 7 }.ifEmpty { o }
            }
            o.ifEmpty { listOf(Melody.nearestChordTone(p, Roman.parse(if (key.minor) "i" else "I", key.tonic)).let { Roman.parse(if (key.minor) "i" else "I", key.tonic) }) }
        }
        val cost = ArrayList<DoubleArray>(); val back = ArrayList<IntArray>()
        cost += DoubleArray(opts[0].size) { k -> if (opts[0][k].bass != null) 0.5 else 0.0 }
        back += IntArray(opts[0].size)
        for (i in 1 until n) {
            val cs = DoubleArray(opts[i].size) { Double.MAX_VALUE }; val bk = IntArray(opts[i].size)
            for (j in opts[i].indices) for (k in opts[i - 1].indices) {
                val v = cost[i - 1][k] + motionCost(opts[i - 1][k], opts[i][j], key) + rnd.nextDouble() * 0.6
                if (v < cs[j]) { cs[j] = v; bk[j] = k }
            }
            cost += cs; back += bk
        }
        var j = cost.last().indices.minBy { cost.last()[it] }
        val out = ArrayList<Harm>()
        for (i in n - 1 downTo 0) { out += opts[i][j]; j = back[i][j] }
        return out.reversed()
    }

    /** Melodía de himno de una frase: casi todo por grados, terminando en la nota que pide la cadencia. */
    private fun hymnTune(key: Key, n: Int, startNear: Int, cad: Cad, rnd: Random, low: Int = 64, high: Int = 77): List<Int> {
        val targetPc = when (cad) {
            Cad.PAC, Cad.DC -> key.tonic
            Cad.IAC -> (key.tonic + if (key.minor) 3 else 4).mod(12)
            Cad.HC -> rnd.pick(listOf((key.tonic + 2).mod(12), (key.tonic + 7).mod(12), (key.tonic + 11).mod(12)))
        }
        val target = (low..high).filter { it.mod(12) == targetPc }.minByOrNull { abs(it - startNear) }!!
        val out = ArrayList<Int>()
        var p = Melody.nearestChordTone(startNear.coerceIn(low + 2, high - 2), Roman.parse(if (key.minor) "i" else "I", key.tonic), startNear)
        out += p
        for (i in 1 until n) {
            val remaining = n - 1 - i
            val dist = key.pitchToDegree(target) - key.pitchToDegree(p)
            val step = when {
                remaining == 0 -> dist
                abs(dist) > remaining + 1 -> Integer.signum(dist) * minOf(2, abs(dist))
                rnd.nextDouble() < 0.15 -> rnd.pick(listOf(-2, 2))
                else -> rnd.pick(listOf(-1, 1, 1, -1, 0))
            }
            var q = key.step(p, step)
            if (q > high) q = key.step(p, -1); if (q < low) q = key.step(p, 1)
            out += q; p = q
        }
        out[out.size - 1] = target
        // Sensible en la penúltima nota de una cadencia perfecta en menor
        if (key.minor && n >= 2 && (out[n - 2] - key.tonic).mod(12) == 10) out[n - 2] = out[n - 2] + 1
        return out
    }

    private fun coral(key: Key, len: PieceLength, rnd: Random): Pair<Score, List<String>> {
        val w = Work(key, 4, 4)
        val phrases = when (len) { PieceLength.CORTA -> 4; PieceLength.MEDIA -> 6; PieceLength.LARGA -> 8 }
        val cads = (listOf(Cad.HC, Cad.PAC, Cad.HC, Cad.IAC, Cad.DC, Cad.HC, Cad.HC, Cad.PAC).take(phrases - 1) + Cad.PAC)
        var soprano = key.degreeToPitch(rnd.pick(listOf(2, 4, 0)), 60).let { if (it < 64) it + 12 else it }
        val allHarms = ArrayList<Harm>(); val allMel = ArrayList<Int>(); val times = ArrayList<Pair<Double, Double>>()
        val fermatas = ArrayList<Double>()
        // Una frase = 2 compases: 6 negras y una blanca con calderón
        for (ph in 0 until phrases) {
            // La quinta frase de un coral largo pasa por el relativo
            val k = if (ph == phrases / 2 && phrases >= 6) key.relative() else key
            val tune = hymnTune(k, 7, soprano, cads[ph], rnd)
            val harms = harmonize(tune, k, cads[ph], rnd)
            val t0 = ph * 8.0
            tune.forEachIndexed { i, p ->
                val start = t0 + i
                val d = if (i == 6) 2.0 else 1.0
                times += start to d
                w.spans += HSpan(start, d, harms[i], k)
            }
            allHarms += harms; allMel += tune
            fermatas += t0 + 6
            soprano = tune.last()
        }
        val voices = VoiceLeader.voice(allHarms, VoiceLeader.SATB, allMel)
        // Notas de paso en las voces interiores y el bajo (corcheas) cuando dos notas seguidas están a una tercera
        for ((i, v) in voices.withIndex()) {
            val (t, d) = times[i]
            val next = voices.getOrNull(i + 1)
            val phraseEnd = fermatas.any { abs(it - t) < 1e-6 }
            for (vi in 0..3) {
                val hand = if (vi <= 1) Hand.LEFT else Hand.RIGHT
                val p = v[vi]
                val vel = if (vi == 3) 74 else 60
                val k = w.keyAt(t)
                if (vi < 3 && next != null && !phraseEnd && abs(next[vi] - p) in 3..4 && rnd.nextDouble() < 0.55) {
                    val mid = k.step(p, Integer.signum(next[vi] - p))
                    if (mid != p && mid != next[vi] && voices[i].none { it == mid }) {
                        w.notes += N(p, t, d / 2, vel, hand); w.notes += N(mid, t + d / 2, d / 2, vel - 6, hand); continue
                    }
                }
                w.notes += N(p, t, d, vel, hand)
            }
        }
        // Calderones: se alarga la última nota de cada frase
        for (f in fermatas) { w.tempos += f to 0.55; w.tempos += (f + 2) to 1.0 }
        val details = listOf(
            "Forma: coral de $phrases frases de dos compases; cada una acaba en un calderón con su cadencia: " +
                cads.joinToString(", ") { when (it) { Cad.PAC -> "perfecta"; Cad.HC -> "semicadencia"; Cad.IAC -> "imperfecta"; Cad.DC -> "rota" } } + ".",
            "La melodía (soprano) va casi siempre por grados; la armonía se elige nota a nota buscando el mejor encadenamiento (bajadas de quinta, dominante a tónica) y respetando la cadencia de cada frase.",
            "Las cuatro voces (soprano y contralto en la derecha, tenor y bajo en la izquierda) se mueven lo menos posible, sin quintas ni octavas paralelas, resolviendo la sensible y las séptimas; las notas de paso en corcheas rellenan los saltos de tercera.",
        )
        return w.score(66.0 + rnd.nextInt(10)) to details
    }

    private fun caracter(key: Key, len: PieceLength, rnd: Random): Pair<Score, List<String>> {
        val w = Work(key, 4, 4)
        // Melodía cantabile por frases de 4 compases (2 acordes por compás), armonizada a cuatro voces
        val sections = when (len) { PieceLength.CORTA -> listOf('A', 'B', 'A'); PieceLength.MEDIA -> listOf('A', 'A', 'B', 'A'); PieceLength.LARGA -> listOf('A', 'A', 'B', 'B', 'A') }
        val rhythms = listOf(doubleArrayOf(1.0, 0.5, 0.5, 2.0), doubleArrayOf(1.5, 0.5, 1.0, 1.0), doubleArrayOf(0.5, 0.5, 1.0, 2.0), doubleArrayOf(2.0, 1.0, 1.0), doubleArrayOf(1.0, 1.0, 2.0))
        val themeA = (0 until 4).map { rnd.pick(rhythms) }
        val themeB = (0 until 4).map { rnd.pick(rhythms) }
        var bar = 0
        var top = key.degreeToPitch(4, 60).let { if (it < 66) it + 12 else it }
        val details = ArrayList<String>()
        for ((si, s) in sections.withIndex()) {
            val k = if (s == 'B') (if (key.minor) key.relative() else Key((key.tonic + 5).mod(12), Scale.MAYOR)) else key
            val rh = if (s == 'A') themeA else themeB
            for (phrase in 0..1) {
                val cad = if (phrase == 0) Cad.HC else if (si == sections.lastIndex) Cad.PAC else if (s == 'B') Cad.HC else Cad.PAC
                val ck = if (s == 'B' && phrase == 1) key else k
                // Notas estructurales (una por medio compás) y la armonía
                val skeleton = hymnTune(ck, 8, top, cad, rnd, 64, 81)
                val harms = harmonize(skeleton, ck, cad, rnd)
                val voices = VoiceLeader.voice(harms, VoiceLeader.SATB, skeleton)
                for (b in 0 until 4) {
                    val t0 = (bar + b) * 4.0
                    for (half in 0..1) {
                        val idx = b * 2 + half
                        w.spans += HSpan(t0 + half * 2, 2.0, harms[idx], ck)
                        val v = voices[idx]
                        val vel = 58 + (if (b == 2) 8 else 0)
                        // Bajo en el tiempo y tenor que contesta a destiempo, contralto tenida: voces que cantan
                        w.notes += N(v[0], t0 + half * 2, 2.0, vel, Hand.LEFT)
                        w.notes += N(v[1], t0 + half * 2 + 0.5, 1.5, vel - 8, Hand.LEFT)
                        w.notes += N(v[2], t0 + half * 2, 2.0, vel - 10, Hand.RIGHT)
                    }
                    // La melodía: el ritmo del tema, con las notas del esqueleto en las partes fuertes y notas de paso entre medias
                    val r = rh[b]
                    var t = t0
                    for ((ri, d) in r.withIndex()) {
                        val half = if (t - t0 >= 2.0 - 1e-6) 1 else 0
                        val struct = voices[b * 2 + half][3]
                        val nextStruct = voices.getOrNull(b * 2 + half + 1)?.get(3) ?: struct
                        val p = if (abs((t - t0) % 2.0) < 1e-6) struct else ck.step(struct, Integer.signum(nextStruct - struct).let { if (it == 0) 1 else it })
                        w.notes += N(p, t, d, 72 + (if (ri == 0) 4 else 0) + (if (b == 2) 6 else 0), Hand.RIGHT)
                        t += d
                    }
                    w.pedals += PedalSpan(t0, t0 + 1.95); w.pedals += PedalSpan(t0 + 2, t0 + 3.95)
                }
                // Ritardando al final de cada frase
                w.tempos += ((bar + 3) * 4.0 + 2) to 0.85; w.tempos += ((bar + 4) * 4.0) to 1.0
                top = voices.last()[3]
                bar += 4
            }
        }
        w.tempos += ((bar - 1) * 4.0) to 0.7
        details += "Forma: ${sections.joinToString(" – ")}, frases de cuatro compases (pregunta que acaba en semicadencia y respuesta que cierra)."
        details += "Textura a cuatro voces como en Schumann: el bajo en el tiempo, el tenor que contesta a destiempo, la contralto tenida y la melodía arriba."
        details += "La parte B va a ${if (key.minor) "su relativo mayor" else "la subdominante"} y vuelve preparando la dominante."
        return w.score(60.0 + rnd.nextInt(12)) to details
    }

    // =====================================================================================================
    // Formas con melodía y acompañamiento: minueto, sonatina, sonata, nocturno, vals

    private fun style(id: String, num: Int, den: Int, bpm: IntRange, accomp: List<Accomp>, feel: List<Feel>, ornaments: Double, pedal: Boolean, low: Int = 65, high: Int = 86, thirds: Boolean = false) =
        ComposeStyle(id, id, "", "", "Clásica", num, den, bpm, listOf(Scale.MAYOR), emptyList(), emptyList(), accomp, feel, 0.3, low, high, "", thirds, "V7", pedal, ornaments)

    private fun homophonic(form: ClassicalForm, key: Key, len: PieceLength, rnd: Random): Pair<Score, List<String>> {
        val m = key.minor
        fun ante() = bars(rnd.pick(if (m) MIN_ANTE else MAJ_ANTE))
        fun cons() = bars(rnd.pick(if (m) MIN_CONS else MAJ_CONS))
        fun toV() = bars(rnd.pick(if (m) MIN_TO_III else MAJ_TO_V))
        val details = ArrayList<String>()
        val st: ComposeStyle
        val w: PieceWriter
        val order = ArrayList<Pair<Char, Key>>()
        when (form) {
            ClassicalForm.MINUETO -> {
                st = style("minueto", 3, 4, 104..126, listOf(Accomp.WALTZ, Accomp.ALBERTI), listOf(Feel.WALTZ, Feel.MAZURKA), 0.25, false)
                w = PieceWriter(st, key, rnd)
                w.custom['A'] = ante() + toV()
                w.custom['B'] = bars(if (!m) "V | V7 | V7/vi | vi | V7/ii | ii | V65/V | V" else "bIII | V7/bIII | bIII | V7/iv | iv | iiø65 | V7 | V")
                w.custom['R'] = ante() + cons()
                w.custom['K'] = bars(if (!m) "IV,V7 | I | IV,V7 | I" else "iv,V7 | i | iv,V7 | i")
                val f = when (len) { PieceLength.CORTA -> "A B R"; PieceLength.MEDIA -> "A A B R"; PieceLength.LARGA -> "A A B R B R K" }
                f.split(" ").forEach { order += it[0] to key }
                details += "Forma binaria redondeada (como los minuetos de Mozart): la primera parte modula a ${if (m) "su relativo mayor" else "la dominante"}; la segunda empieza con una progresión por dominantes secundarias y vuelve al tema en el tono."
            }
            ClassicalForm.SONATINA, ClassicalForm.SONATA -> {
                val dramatic = form == ClassicalForm.SONATA
                st = if (dramatic) style("sonata", 4, 4, 132..152, listOf(Accomp.ALBERTI, Accomp.ARP_UPDOWN), listOf(Feel.DOTTED, Feel.SIMPLE), 0.1, false, 62, 86)
                    else style("sonatina", 4, 4, 116..136, listOf(Accomp.ALBERTI), listOf(Feel.SIMPLE, Feel.DOTTED), 0.12, false)
                w = PieceWriter(st, key, rnd)
                val second = if (m) key.relative() else key.dominant()
                w.custom['A'] = ante() + cons()
                w.custom['T'] = bars(if (!m) "I | vi | ii6,V65/V | V/V" else "i | bVI | iv6,V65/bIII | bVII")
                w.custom['B'] = bars(rnd.pick(MAJ_ANTE)) + bars(rnd.pick(MAJ_CONS))
                w.custom['L'] = bars("I64,V7 | I | I64,V7 | I")
                w.custom['D'] = bars(if (!m) "vi | V7/vi,vi | ii | V7/ii,ii | V65/V | V | V7 | V7" else "iv | V7/iv,iv | bVII | V7/bIII,bIII | N | V | V7 | V7")
                if (len == PieceLength.LARGA) w.custom['D'] = w.custom['D']!!.take(4) + bars(if (!m) "IV | vii°7/V | V | V7" else "bVI | vii°7/V | V | V7") + w.custom['D']!!.drop(4)
                order += 'A' to key; order += 'T' to key; order += 'B' to second
                if (len != PieceLength.CORTA) order += 'L' to second
                order += 'D' to key; order += 'A' to key; order += 'U' to key; order += 'B' to (if (m) Key(key.tonic, Scale.MAYOR) else key)
                if (len != PieceLength.CORTA) order += 'L' to (if (m) Key(key.tonic, Scale.MAYOR) else key)
                order += 'K' to key
                w.custom['U'] = bars(if (!m) "I | vi | IV,ii6 | V" else "i | bVI | iv,iiø65 | V")
                w.custom['K'] = bars(if (!m) "I,IV | I64,V7 | I | I" else "i,iv | i64,V7 | i | i")
                details += "Forma sonata: EXPOSICIÓN con el primer tema en ${key.name}, una transición con escalas, el segundo tema en ${second.name}${if (len != PieceLength.CORTA) " y un tema de cierre" else ""}; DESARROLLO con el primer tema fragmentado en progresión por tonalidades vecinas y un pedal de dominante; REEXPOSICIÓN con los dos temas en ${key.name} y coda."
                if (dramatic) details += "Al estilo de Beethoven: tonalidad menor, contrastes repentinos de piano a forte y un desarrollo más tenso (con sexta napolitana)."
            }
            ClassicalForm.NOCTURNO -> {
                st = style("nocturno", 12, 8, 66..80, listOf(Accomp.NOCTURNE), listOf(Feel.COMPOUND, Feel.LONG), 0.3, true, 65, 88, false)
                w = PieceWriter(st, key, rnd)
                w.custom['A'] = if (!m) bars(rnd.pick(listOf("I | V7/IV,IV | iv6,I/5 | V7", "I | iii,V7/ii | ii,V7/V | V7"))) + bars("I | V7/vi,vi | ii65,V7 | I")
                    else bars("i | iv6,V7 | i | V7/iv,iv") + bars("bVI | N | i64,V7 | i")
                w.custom['B'] = bars(if (!m) "@vi i | iv,V7 | i | iv6,V | @I IV | iv | I/5 | V7" else "@III I | IV,V7 | I | ii6,V7 | @i bVI | N | V | V7")
                w.custom['K'] = bars(if (!m) "I | I7/1 | IV/1,iv/1 | I" else "i | iv/1 | V7/1 | I")
                val f = when (len) { PieceLength.CORTA -> "A B R K"; PieceLength.MEDIA -> "A R B R K"; PieceLength.LARGA -> "A R B B R K" }
                f.split(" ").forEach { order += it[0] to key }
                details += "Forma A–B–A' como los nocturnos de Chopin: melodía cantabile en la derecha sobre arpegios amplios en 12/8 con pedal; la parte B se va a ${if (m) "su relativo mayor" else "el relativo menor"} y la vuelta de A llega más adornada."
                details += "Armonía cromática: dominantes secundarias, acordes prestados del modo menor${if (m) " y sexta napolitana" else ""}, y una coda sobre pedal de tónica."
            }
            else -> { // VALS
                st = style("vals", 3, 4, 156..180, listOf(Accomp.WALTZ), listOf(Feel.WALTZ, Feel.RUN), 0.2, true, 65, 88)
                w = PieceWriter(st, key, rnd)
                w.custom['A'] = bars(if (!m) "I | I | V7 | V7 | V7 | V7 | I | I | I | V7/IV | IV | iv | I/5 | V7 | I | I" else "i | i | V7 | V7 | V7 | V7 | i | i | i | V7/iv | iv | N | i64 | V7 | i | i")
                w.custom['B'] = bars(if (!m) "@IV I | I | V7 | V7 | V7 | V7 | I | I | I | IV | ii | V7 | I | ii6 | @I V7 | V7" else "@III I | I | V7 | V7 | V7 | V7 | I | I | IV | ii6 | V7 | I | @i iv | iiø65 | V7 | V7")
                w.custom['K'] = bars(if (!m) "IV | V7 | I | I" else "iv | V7 | i | i")
                val f = when (len) { PieceLength.CORTA -> "A B A K"; PieceLength.MEDIA -> "A A B A K"; PieceLength.LARGA -> "A A B B A K" }
                f.split(" ").forEach { order += it[0] to key }
                details += "Vals romántico: frases de 16 compases sobre el bajo y dos acordes; el trío (B) pasa a ${if (m) "su relativo mayor" else "la subdominante"} y vuelve al tema."
            }
        }
        order.forEachIndexed { i, (k, kk) -> w.section(k, order.getOrNull(i + 1)?.first, kk) }
        if (form == ClassicalForm.SONATA) w.energy = 2
        val bpm = st.bpm.first + rnd.nextInt(st.bpm.last - st.bpm.first + 1)
        var score = w.score("", bpm.toDouble())
        if (form == ClassicalForm.SONATA) {
            // Contrastes súbitos: compases en forte y en piano
            val loud = (1..score.totalMeasures()).filter { rnd.nextDouble() < 0.3 }.toSet()
            score = score.copy(notes = score.notes.map { n -> val b = score.measureOf(n.startBeat); n.copy(velocity = (n.velocity + if (b in loud) 18 else -8).coerceIn(25, 120)) })
        }
        if (form == ClassicalForm.NOCTURNO || form == ClassicalForm.VALS) {
            // Rubato: cada frase de cuatro compases se estira un poco al final
            val bl = st.barLen
            val ts = ArrayList(score.tempos)
            for (b in 4..score.totalMeasures() step 4) { ts += TempoChange((b - 1) * bl + bl * 0.5, bpm * 0.88); ts += TempoChange(b * bl, bpm.toDouble()) }
            score = score.copy(tempos = ts.sortedBy { it.beat }.distinctBy { it.beat })
        }
        details += "Mano izquierda: ${Composer.accompName(w.accomp)}."
        return score to details
    }

    // =====================================================================================================
    // TEMA Y VARIACIONES (Mozart)

    private fun variaciones(key: Key, len: PieceLength, rnd: Random): Pair<Score, List<String>> {
        val st = style("tema", 2, 4, 96..112, listOf(Accomp.OOMPAH), listOf(Feel.SIMPLE), 0.0, false, 65, 81)
        val tw = PieceWriter(st, key, rnd)
        val m = key.minor
        tw.custom['A'] = bars(rnd.pick(if (m) MIN_ANTE else MAJ_ANTE)) + bars(rnd.pick(if (m) MIN_CONS else MAJ_CONS))
        tw.custom['B'] = bars(if (!m) "V | V7 | I | V7 | I | IV,ii6 | I64,V7 | I" else "bIII | V7 | i | V7 | i | iv,iiø65 | i64,V7 | i")
        tw.section('A', 'B'); tw.section('B')
        val theme = tw.score("", 100.0)
        val themeLen = 16 * 2.0
        val spans = tw.chordsFrom(0.0).filter { it.start < themeLen - 1e-6 }
        // Melodía principal del tema: la nota más aguda de cada ataque
        val mel = theme.notes.filter { it.hand == Hand.RIGHT }.groupBy { it.startBeat }.map { (_, ns) -> ns.maxBy { it.pitch } }.sortedBy { it.startBeat }
            .map { N(it.pitch, it.startBeat, it.durationBeats, it.velocity, Hand.RIGHT) }
        val w = Work(key, 2, 4)
        val bpm = 100.0 + rnd.nextInt(12)
        // El tema tal cual
        w.notes += theme.notes.map { N(it.pitch, it.startBeat, it.durationBeats, it.velocity, it.hand) }
        spans.forEach { w.spans += it }
        val vars = when (len) { PieceLength.CORTA -> listOf(1, 3, 6); PieceLength.MEDIA -> listOf(1, 2, 3, 4, 6); PieceLength.LARGA -> listOf(1, 2, 3, 4, 5, 6) }
        val details = arrayListOf("El tema: 16 compases en 2/4 (una frase pregunta-respuesta y una segunda parte sobre la dominante).")
        var at = themeLen
        val minorKey = Key(key.tonic, if (m) Scale.MAYOR else Scale.MENOR)
        fun harmAt(t: Double) = spans.lastOrNull { t >= it.start - 1e-6 }?.harm ?: Harm(key.tonic, CType.MAJ)
        fun bassOf(h: Harm, lo: Int = 36) = (lo..lo + 11).first { it.mod(12) == h.bassPc }
        fun nextPitch(i: Int) = mel.getOrNull(i + 1)?.pitch ?: mel[i].pitch
        for (v in vars) {
            val base = at
            when (v) {
                1 -> { // Semicorcheas en la derecha (disminución)
                    mel.forEachIndexed { i, n ->
                        val k = Math.round(n.dur / 0.25).toInt().coerceAtLeast(1)
                        var p = n.pitch
                        val target = nextPitch(i)
                        for (j in 0 until k) {
                            val left = k - j
                            val q = if (j == 0) n.pitch else {
                                val dist = key.pitchToDegree(target) - key.pitchToDegree(p)
                                if (abs(dist) >= left) key.step(p, Integer.signum(dist)) else key.step(n.pitch, listOf(1, 0, -1, 0)[j % 4])
                            }
                            w.notes += N(q, base + n.start + j * 0.25, 0.25, 70 + (if (j == 0) 6 else 0), Hand.RIGHT); p = q
                        }
                    }
                    for (b in 0 until 16) { val t = b * 2.0; for (beat in 0..1) { val h = harmAt(t + beat); val bb = bassOf(h); w.notes += N(bb, base + t + beat, 0.5, 64, Hand.LEFT); VoiceLeader.close(h, 55, 3, bb + 3).forEach { w.notes += N(it, base + t + beat + 0.5, 0.5, 54, Hand.LEFT) } } }
                    details += "Variación ${vars.indexOf(v) + 1}: la melodía se adorna en semicorcheas (bordaduras y notas de paso)."
                }
                2 -> { // Tresillos en la izquierda
                    mel.forEach { n -> w.notes += n.copy(start = base + n.start, vel = 74) }
                    for (b in 0 until 32) { val t = b * 1.0; val h = harmAt(t); val bb = bassOf(h); val c = VoiceLeader.close(h, 52, 3, bb + 3)
                        listOf(bb, c[0], c[1]).forEachIndexed { k, p -> w.notes += N(p, base + t + k / 3.0, 1.0 / 3.0, 56 + (if (k == 0) 6 else 0), Hand.LEFT) } }
                    details += "Variación ${vars.indexOf(v) + 1}: la izquierda en tresillos de corcheas bajo la melodía del tema."
                }
                3 -> { // Minore (o maggiore si el tema es menor): acordes llenos
                    mel.forEach { n ->
                        val d = key.pitchToDegree(n.pitch); var p = minorKey.degreeToPitch(d)
                        val h = minorHarm(harmAt(n.start), key, minorKey)
                        if (!h.has(p) && (h.has(p + 1) || h.has(p - 1)) && Melody.isStrong(n.start, 1.0)) p = if (h.has(p + 1)) p + 1 else p - 1
                        w.notes += N(p, base + n.start, n.dur, 76, Hand.RIGHT)
                        if (n.dur >= 0.5) (p - 9 until p).filter { h.has(it) }.takeLast(2).forEach { w.notes += N(it, base + n.start, n.dur, 62, Hand.RIGHT) }
                    }
                    for (sp in spans) { val h = minorHarm(sp.harm, key, minorKey); val bb = bassOf(h); w.notes += N(bb, base + sp.start, sp.dur, 70, Hand.LEFT); w.notes += N(bb + 12, base + sp.start, sp.dur, 64, Hand.LEFT)
                        w.spans += HSpan(base + sp.start, sp.dur, h, minorKey) }
                    details += "Variación ${vars.indexOf(v) + 1}: «${if (m) "Maggiore" else "Minore"}», el tema en ${minorKey.name} con acordes llenos y octavas en el bajo."
                }
                4 -> { // La melodía en la izquierda
                    mel.forEach { n -> var p = n.pitch - 24; while (p < 40) p += 12; w.notes += N(p, base + n.start, n.dur, 76, Hand.LEFT) }
                    for (b in 0 until 16) for (beat in 0..1) { val t = b * 2.0 + beat; val h = harmAt(t); val c = VoiceLeader.close(h, 72, 3)
                        listOf(c[0], c[2], c[1], c[2]).forEachIndexed { k, p -> w.notes += N(p, base + t + k * 0.25, 0.25, 56, Hand.RIGHT) } }
                    details += "Variación ${vars.indexOf(v) + 1}: la melodía pasa a la mano izquierda y la derecha la acompaña con un Alberti en semicorcheas."
                }
                5 -> { // Adagio adornado
                    w.tempos += base to 0.5; w.tempos += (base + themeLen) to 1.0
                    mel.forEachIndexed { i, n ->
                        val t = base + n.start
                        if (n.dur >= 1.0) { // grupeto
                            val up = key.step(n.pitch, 1); val dn = key.step(n.pitch, -1)
                            listOf(n.pitch, up, n.pitch, dn).forEachIndexed { k, p -> w.notes += N(p, t + k * 0.125, 0.125, 68, Hand.RIGHT) }
                            w.notes += N(n.pitch, t + 0.5, n.dur - 0.5, 72, Hand.RIGHT)
                        } else if (abs(nextPitch(i) - n.pitch) >= 5 && n.dur >= 0.5) { // escala que rellena el salto
                            val steps = key.pitchToDegree(nextPitch(i)) - key.pitchToDegree(n.pitch)
                            val cnt = minOf(abs(steps), Math.round(n.dur / 0.125).toInt())
                            w.notes += N(n.pitch, t, n.dur - cnt * 0.125 + 0.125, 72, Hand.RIGHT)
                            for (k in 1 until cnt) w.notes += N(key.step(n.pitch, k * Integer.signum(steps)), t + n.dur - (cnt - k) * 0.125, 0.125, 64, Hand.RIGHT)
                        } else w.notes += n.copy(start = t, vel = 72)
                    }
                    for (b in 0 until 32) { val t = b * 1.0; val h = harmAt(t); val bb = bassOf(h); val c = VoiceLeader.close(h, 54, 3, bb + 3)
                        listOf(bb, c[0], c[1], c[2]).forEachIndexed { k, p -> w.notes += N(p, base + t + k * 0.25, 0.25, 50, Hand.LEFT) }
                        w.pedals += PedalSpan(base + t, base + t + 0.95) }
                    details += "Variación ${vars.indexOf(v) + 1}: Adagio, el tema lento con grupetos y escalas que rellenan los saltos, sobre arpegios con pedal."
                }
                6 -> { // Allegro final en octavas
                    mel.forEach { n -> w.notes += n.copy(start = base + n.start, vel = 84); w.notes += n.copy(pitch = n.pitch - 12, start = base + n.start, vel = 76) }
                    for (b in 0 until 32) { val t = b * 1.0; val h = harmAt(t); val c = VoiceLeader.close(h, 50, 3)
                        listOf(c[0], c[2], c[1], c[2]).forEachIndexed { k, p -> w.notes += N(p, base + t + k * 0.25, 0.25, 62, Hand.LEFT) } }
                    w.tempos += base to 1.15
                    details += "Variación ${vars.indexOf(v) + 1}: Allegro final, la melodía en octavas sobre semicorcheas, y coda."
                }
            }
            if (v != 3) spans.forEach { w.spans += HSpan(base + it.start, it.dur, it.harm, it.key) }
            at += themeLen
        }
        // Coda
        val coda = bars(if (!m) "I,IV | I64,V7 | I | I" else "i,iv | i64,V7 | i | i")
        w.chords(coda, (at / 2).toInt(), key)
        for (b in 0..3) {
            val t = at + b * 2.0; val h = w.harmAt(t + 0.01)
            val bb = bassOf(h)
            if (b < 2) {
                (0 until 8).forEach { k -> val c = VoiceLeader.close(h, 74, 3); w.notes += N(c[k % 3] + (if (k >= 3) 12 else 0).coerceAtMost(12), t + k * 0.25, 0.25, 80, Hand.RIGHT) }
                w.notes += N(bb, t, 1.0, 76, Hand.LEFT); w.notes += N(bb + 12, t + 1, 1.0, 70, Hand.LEFT)
            } else if (b == 2) {
                VoiceLeader.close(h, 74, 3).forEach { w.notes += N(it, t, 4.0, 84, Hand.RIGHT) }
                w.notes += N(bb, t, 4.0, 82, Hand.LEFT); w.notes += N(bb + 12, t, 4.0, 76, Hand.LEFT)
            }
        }
        w.tempos += (at + 2) to 0.95
        return w.score(bpm) to details
    }

    /** El mismo acorde llevado al modo contrario (para la variación «minore»). */
    private fun minorHarm(h: Harm, from: Key, to: Key): Harm {
        val off = (h.root - from.tonic).mod(12)
        if (!to.minor) return Harm(h.root, if (off == 0 || off == 5 || off == 7) (if (h.type == CType.DOM7) CType.DOM7 else CType.MAJ) else h.type, h.bass)
        return when (off) {
            0 -> Harm(h.root, CType.MIN, h.bass?.let { if ((it - h.root).mod(12) == 4) (h.root + 3).mod(12) else it })
            2 -> Harm(h.root, if (h.type == CType.MIN7 || h.type == CType.HDIM7) CType.HDIM7 else CType.DIM, h.bass?.let { if ((it - h.root).mod(12) == 3) it else it })
            4 -> Harm((h.root - 1).mod(12), CType.MAJ, null)
            5 -> Harm(h.root, CType.MIN, h.bass?.let { if ((it - h.root).mod(12) == 4) (h.root + 3).mod(12) else it })
            9 -> Harm((h.root - 1).mod(12), CType.MAJ, null)
            else -> h
        }
    }
}
