package com.pianopro.core

import com.pianopro.core.fingering.AutoFingering
import com.pianopro.core.fingering.LearnedFingering
import com.pianopro.core.model.Hand
import com.pianopro.core.model.Score
import com.pianopro.core.model.ScoreNote
import com.pianopro.core.musicxml.MusicXmlReader
import java.io.File
import java.util.Locale
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.ln
import kotlin.test.Test

/**
 * Obras con digitación humana (MusicXML, o .dig: el formato propio de lo extraído de Mutopia) y su reparto: test = las que
 * empiezan por «test-»; dev, el resto, en 4 bloques por el nombre (lo que va detrás de «~» no cuenta: partes de la misma obra).
 */
internal object HumanData {
    private fun hash(f: File) = f.name.substringBefore('~').hashCode()
    fun isTest(f: File) = f.name.startsWith("test-")
    fun block(f: File) = Math.floorMod(Math.floorDiv(hash(f), 5), 4)

    /** [split]: dev, test o all. [block]: solo ese bloque de dev, o con «!2» todos menos el 2. */
    fun files(dir: String, split: String, block: String?): List<File> =
        File(dir).listFiles()!!.filter { it.extension in setOf("mxl", "musicxml", "xml", "dig") }.sortedBy { it.name }
            .filter { when (split) { "test" -> isTest(it); "dev" -> !isTest(it); else -> true } }
            .filter { f -> when { block == null -> true; block.startsWith("!") -> block(f) != block.drop(1).toInt(); else -> block(f) == block.toInt() } }

    /**
     * Obras para entrenar: las de dev sin el bloque que se vaya a medir, más las de HUMAN_EXTRA. HUMAN_SKIP es un fichero con
     * nombres que se dejan fuera (obras que repiten música del bloque que se mide).
     */
    fun training(dir: String): List<File> {
        val skip = System.getenv("HUMAN_SKIP")?.let { File(it).readLines().toSet() } ?: emptySet()
        return files(dir, "dev", System.getenv("HUMAN_BLOCK")).filter { it.name !in skip } + (System.getenv("HUMAN_EXTRA")?.let { files(it, "all", null) } ?: emptyList())
    }

    /** La partitura, o null si no se lee o trae menos de 30 dedos. */
    fun read(f: File): Score? = runCatching { if (f.extension == "dig") readDig(f) else MusicXmlReader.read(f.readBytes(), f.nameWithoutExtension) }.getOrNull()
        ?.takeIf { s -> s.notes.count { it.finger != null } >= 30 }?.let { if (System.getenv("HUMAN_RAW") != null) it else clean(it) }

    /** Nombre, anacrusa, compás, armadura (99 = no se sabe), modo, cambios de compás, tempos y notas (tecla, inicio, duración, derecha, dedo o 0). */
    private fun readDig(f: File): Score = java.io.DataInputStream(f.inputStream().buffered()).use { d ->
        d.readUTF()
        val pickup = d.readDouble(); val num = d.readInt(); val den = d.readInt(); val key = d.readInt(); val minor = d.readBoolean()
        repeat(d.readInt()) { d.readDouble(); d.readInt(); d.readInt() }
        val tempos = List(d.readInt()) { com.pianopro.core.model.TempoChange(d.readDouble(), d.readDouble()) }
        val notes = List(d.readInt()) {
            val p = d.readInt(); val s = d.readDouble(); val l = d.readDouble(); val r = d.readBoolean(); val k = d.readByte().toInt()
            ScoreNote(p, s, l, hand = if (r) Hand.RIGHT else Hand.LEFT, finger = k.takeIf { it in 1..5 })
        }
        Score(f.nameWithoutExtension, notes, tempos, num, den, pickup, keyFifths = key.takeIf { it != 99 }, minor = minor)
    }

    /**
     * Quita los dedos que no pueden ser de una mano: los que están a menos de ocho notas o acordes de un acorde con dedos
     * imposibles (casi siempre son las dos manos escritas en un pentagrama) y los de una mano entera numerada al revés.
     */
    fun clean(s: Score): Score {
        val drop = HashSet<ScoreNote>()
        for (hand in Hand.entries) {
            val sign = if (hand == Hand.RIGHT) 1 else -1
            val ev = events(s.notes.filter { it.hand == hand }, sign)
            var pairs = 0; var backwards = 0
            for (i in ev.indices) {
                val fs = ev[i].mapNotNull { it.finger }
                if (fs.zipWithNext().any { (a, b) -> a >= b }) for (k in maxOf(0, i - 8)..minOf(ev.lastIndex, i + 8)) drop += ev[k]
                if (i == 0 || ev[i].size > 1 || ev[i - 1].size > 1) continue
                val a = ev[i - 1][0]; val b = ev[i][0]; val fa = a.finger ?: continue; val fb = b.finger ?: continue
                val d = (b.pitch - a.pitch) * sign
                if (d == 0 || abs(d) > 7 || b.startBeat - a.startBeat > 1.01) continue
                pairs++
                if (fa != 1 && fb != 1 && fa != fb && (d > 0) != (fb > fa)) backwards++
            }
            if (pairs >= 10 && backwards > pairs / 4) ev.forEach { drop += it }
        }
        return if (drop.isEmpty()) s else s.copy(notes = s.notes.map { if (it in drop) it.copy(finger = null) else it })
    }

    /** Notas sueltas y acordes de una mano, en orden; dentro de un acorde, del lado del pulgar al del meñique. */
    fun events(notes: List<ScoreNote>, sign: Int): List<List<ScoreNote>> {
        val out = mutableListOf<MutableList<ScoreNote>>()
        for (n in notes.sortedWith(compareBy({ it.startBeat }, { it.pitch }))) {
            val c = out.lastOrNull(); val dt = if (c != null) n.startBeat - c[0].startBeat else 9.0
            if (c != null && (dt <= 0.02 || dt <= 0.06 && c.all { it.startBeat + it.durationBeats > n.startBeat + 0.02 })) c += n else out += mutableListOf(n)
        }
        return out.map { e -> e.sortedBy { it.pitch * sign } }
    }
}

/**
 * Compara el digitador con digitaciones humanas escritas en MusicXML (HUMAN_DIR). HUMAN_SPLIT=dev|test|all,
 * HUMAN_BLOCK=0..3 (un bloque de dev) y HUMAN_OUT=fichero para el detalle por obra.
 */
class FingeringHuman {
    private class R(val name: String, val c: Array<IntArray>, val hits: IntArray, val tot: IntArray, val sec: Double)

    @Test fun human() {
        val dir = System.getenv("HUMAN_DIR") ?: return
        val split = System.getenv("HUMAN_SPLIT") ?: "dev"
        val pool = Executors.newFixedThreadPool(System.getenv("HUMAN_THREADS")?.toInt() ?: 3)
        val rs = try {
            HumanData.files(dir, split, System.getenv("HUMAN_BLOCK")).map { f -> pool.submit(Callable { measure(f) }) }.mapNotNull { it.get() }
        } finally { pool.shutdownNow() }
        val c = Array(6) { h -> IntArray(6) { p -> rs.sumOf { it.c[h][p] } } }
        val hit = IntArray(2) { h -> rs.sumOf { it.hits[h] } }; val tot = IntArray(2) { h -> rs.sumOf { it.tot[h] } }
        fun pct(a: Int, b: Int) = "%.4f".format(Locale.US, a.toDouble() / b)
        println("HUMAN split=$split obras=${rs.size} notas=${tot.sum()} aciertos=${hit.sum()} acierto=${pct(hit.sum(), tot.sum())} MD=${pct(hit[0], tot[0])} MI=${pct(hit[1], tot[1])} " +
            "dedos=${(1..5).joinToString(",") { pct(c[it][it], c[it].sum()) }} lenta=${"%.1f".format(Locale.US, rs.maxOf { it.sec })}s")
        println("HUMAN confusión (fila humano, columna app): " + (1..5).joinToString(" | ") { h -> "$h: " + (1..5).joinToString(" ") { c[h][it].toString() } })
        System.getenv("HUMAN_OUT")?.let { o -> File(o).writeText(rs.joinToString("") { r -> "${r.name}\t${r.tot.sum()}\t${r.hits.sum()}\t${pct(r.hits.sum(), r.tot.sum())}\t${"%.1f".format(Locale.US, r.sec)}\n" }) }
    }

    private fun measure(f: File): R? {
        val s = HumanData.read(f) ?: return null
        val stripped = s.copy(notes = s.notes.map { it.copy(finger = null) })
        val t0 = System.nanoTime()
        val pred = AutoFingering.compute(stripped)
        val sec = (System.nanoTime() - t0) / 1e9
        val c = Array(6) { IntArray(6) }; val hits = IntArray(2); val tot = IntArray(2)
        s.notes.forEachIndexed { i, n ->
            val h = n.finger ?: return@forEachIndexed
            val p = pred[stripped.notes[i]] ?: return@forEachIndexed
            c[h][p]++; tot[n.hand.ordinal]++; if (h == p) hits[n.hand.ordinal]++
        }
        return if (tot.sum() == 0) null else R(f.name, c, hits, tot, sec)
    }
}

/**
 * Genera la tabla de [LearnedFingering] con las digitaciones humanas de HUMAN_DIR (solo las de dev, sin el bloque
 * que diga HUMAN_BLOCK, p. ej. «!2») y la escribe en FINGER_TABLE_OUT. No hay azar: los mismos datos dan la misma tabla.
 */
class FingeringTrain {
    @Test fun train() {
        val dir = System.getenv("HUMAN_DIR") ?: return
        val out = System.getenv("FINGER_TABLE_OUT") ?: return
        val counts = HashMap<List<Int>, IntArray>()
        fun add(f2: Int, vararg key: Int) { counts.getOrPut(key.toList()) { IntArray(5) }[f2 - 1]++ }
        var pairs = 0; var pieces = 0
        for (f in HumanData.training(dir)) {
            val s = HumanData.read(f) ?: continue
            pieces++
            for (hand in Hand.entries) {
                val ev = events(s.notes.filter { it.hand == hand }); val sign = if (hand == Hand.RIGHT) 1 else -1
                val reaches = LearnedFingering.reaches(ev.size, { ev[it][0].startBeat }, { k -> ev[k].minOf { it.pitch * sign } }, { k -> ev[k].maxOf { it.pitch * sign } })
                for (i in ev.indices) {
                    val (below, above) = reaches[i] ?: continue
                    val n = ev[i][0]; val f = n.finger?.takeIf { it in 1..5 } ?: continue
                    add(f, 10, minOf(below, 5), minOf(above, 5))
                    add(f, 11, below, above)
                    add(f, 12, below, above, black(n))
                    add(f, 13, below, above, black(n), hand.ordinal)
                }
            }
            for (hand in Hand.entries) for ((a, b) in singlePairs(s.notes.filter { it.hand == hand })) {
                val f1 = a.finger ?: continue; val f2 = b.finger ?: continue
                if (f1 !in 1..5 || f2 !in 1..5) continue
                val d = step(hand, a, b)
                pairs++
                add(f2, 0, f1, Integer.signum(d))
                add(f2, 1, f1, d)
                add(f2, 2, f1, d, black(a), black(b))
                add(f2, 3, f1, d, black(a), black(b), hand.ordinal)
            }
        }
        // Tres notas y acordes
        val threes = java.util.TreeMap<String, IntArray>(); val chords = java.util.TreeMap<String, IntArray>()
        for (f in HumanData.training(dir)) {
            val s = HumanData.read(f) ?: continue
            for (hand in Hand.entries) {
                val sign = if (hand == Hand.RIGHT) 1 else -1
                val ev = HumanData.events(s.notes.filter { it.hand == hand }, sign)
                for (e in ev) if (e.size in 2..5 && e.all { it.finger in 1..5 }) {
                    val i = LearnedFingering.combos(e.size).indexOf(e.map { it.finger }); if (i < 0) continue
                    val key = LearnedFingering.chordKey(e.map { it.pitch * sign }, e.map { black(it) == 1 }); val span = (e.last().pitch - e.first().pitch) * sign
                    for (k in listOf("${e.size}", "${e.size}s$span", "*" + key.substringBefore(':'), "*$key", (if (hand == Hand.RIGHT) "R" else "L") + key))
                        chords.getOrPut(k) { IntArray(LearnedFingering.combos(e.size).size) }[i]++
                }
                for (i in 1 until ev.size) {
                    if (ev[i].size > 1 || ev[i - 1].size > 1) continue
                    val b = ev[i - 1][0]; val c = ev[i][0]; val f2 = b.finger ?: continue; val f3 = c.finger ?: continue
                    if (f2 !in 1..5 || f3 !in 1..5 || c.startBeat - b.startBeat >= 2.0) continue
                    val d2 = step(hand, b, c)
                    val a = ev.getOrNull(i - 2)?.singleOrNull() ?: continue; val f1 = a.finger?.takeIf { it in 1..5 } ?: continue
                    val d1 = step(hand, a, b)
                    if (b.startBeat - a.startBeat >= 2.0 || d1 == 0 || d2 == 0) continue
                    threes.getOrPut("$f1\t$f2\t${LearnedFingering.threeStep(d1)}\t${LearnedFingering.threeStep(d2)}") { IntArray(5) }[f3 - 1]++
                }
            }
        }
        // De lo general a lo concreto (Witten-Bell): cada nivel pesa más cuantos más casos tiene y menos variados son
        fun mix(lower: DoubleArray, vararg key: Int): DoubleArray {
            val n = counts[key.toList()] ?: return lower
            val total = n.sum().toDouble(); val kinds = n.count { it > 0 }
            return DoubleArray(5) { (n[it] + kinds * lower[it]) / (total + kinds) }
        }
        File(out).printWriter().use { w ->
            w.print("# Costes (-ln P) aprendidos de $pieces obras y $pairs pasos entre notas sueltas. Generado por FingeringTrain\n")
            w.print("# mano\tintervalo\tnegra1\tnegra2\tdedo1\tcoste de los dedos 1..5\n")
            for (hand in Hand.entries) for (d in -LearnedFingering.MAX_STEP..LearnedFingering.MAX_STEP) for (b1 in 0..1) for (b2 in 0..1) for (f1 in 1..5) {
                var p = DoubleArray(5) { 0.2 }
                p = mix(p, 0, f1, Integer.signum(d)); p = mix(p, 1, f1, d); p = mix(p, 2, f1, d, b1, b2); p = mix(p, 3, f1, d, b1, b2, hand.ordinal)
                w.print("${if (hand == Hand.RIGHT) "R" else "L"}\t$d\t$b1\t$b2\t$f1\t" +
                    p.joinToString("\t") { "%.2f".format(Locale.US, -ln(maxOf(it, 0.001))) } + "\n")
            }
            w.print("# sitio de la nota: mano\tsemitonos hacia el pulgar\tsemitonos hacia el meñique\tnegra\tcoste de los dedos 1..5\n")
            for (hand in Hand.entries) for (lo in 0..LearnedFingering.MAX_REACH) for (hi in 0..LearnedFingering.MAX_REACH) for (b in 0..1) {
                var p = DoubleArray(5) { 0.2 }
                p = mix(p, 10, minOf(lo, 5), minOf(hi, 5)); p = mix(p, 11, lo, hi); p = mix(p, 12, lo, hi, b); p = mix(p, 13, lo, hi, b, hand.ordinal)
                w.print("${if (hand == Hand.RIGHT) "PR" else "PL"}\t$lo\t$hi\t$b\t" + p.joinToString("\t") { "%.2f".format(Locale.US, -ln(maxOf(it, 0.001))) } + "\n")
            }
            for ((k, n) in threes) if (n.sum() > 1) w.print("T\t$k\t${n.joinToString("\t")}\n")
            fun wb(lower: DoubleArray, n: IntArray?): DoubleArray { n ?: return lower; val kinds = n.count { it > 0 }; val t = n.sum().toDouble(); return DoubleArray(n.size) { (n[it] + kinds * lower[it]) / (t + kinds) } }
            for ((k, n) in chords) {
                var p = DoubleArray(n.size) { 1.0 / n.size }
                val chain = if (k[0].isDigit()) listOf(k[0].toString(), k).distinct() else {
                    val iv = k.drop(1).substringBefore(':').split(',').map { it.toInt() }; val size = iv.size + 1
                    listOf("$size", "${size}s${iv.sum()}", "*" + iv.joinToString(","), "*" + k.drop(1), k).distinct().let { l -> l.take(l.indexOf(k) + 1) }
                }
                for (c in chain) p = wb(p, chords[c])
                w.print("C\t$k\t" + p.joinToString("\t") { "%.2f".format(Locale.US, -ln(maxOf(it, 0.001))) } + "\n")
            }
        }
        println("HUMAN tabla: $pieces obras, $pairs pasos -> $out")
    }

    private fun black(n: ScoreNote) = if (Math.floorMod(n.pitch, 12) in intArrayOf(1, 3, 6, 8, 10)) 1 else 0
    private fun step(hand: Hand, a: ScoreNote, b: ScoreNote) =
        ((b.pitch - a.pitch) * if (hand == Hand.RIGHT) 1 else -1).coerceIn(-LearnedFingering.MAX_STEP, LearnedFingering.MAX_STEP)

    /** Notas sueltas seguidas de una mano, separadas menos de dos pulsos. */
    private fun singlePairs(notes: List<ScoreNote>): List<Pair<ScoreNote, ScoreNote>> =
        events(notes).zipWithNext().filter { (a, b) -> a.size == 1 && b.size == 1 && b[0].startBeat - a[0].startBeat < 2.0 }.map { (a, b) -> a[0] to b[0] }

    /** Notas sueltas y acordes de una mano, en orden. */
    private fun events(notes: List<ScoreNote>): List<List<ScoreNote>> {
        val events = mutableListOf<MutableList<ScoreNote>>()
        for (n in notes.sortedWith(compareBy({ it.startBeat }, { it.pitch })))
            if (events.isNotEmpty() && abs(events.last()[0].startBeat - n.startBeat) <= 0.02) events.last() += n else events += mutableListOf(n)
        return events
    }
}

/** Vuelca en NET_OUT lo que ve [com.pianopro.core.fingering.FingerNet] de cada nota con dedo, para entrenarla con `tools/digitador_red.py`. */
class FingeringNetDump {
    @Test fun dump() {
        val dir = System.getenv("HUMAN_DIR") ?: return
        val out = System.getenv("NET_OUT") ?: return
        val all = System.getenv("NET_ALL") != null // también las notas sin dedo (0), para una red que lea la frase entera
        java.io.DataOutputStream(File(out).outputStream().buffered()).use { w ->
            for (f in HumanData.files(dir, "dev", null)) {
                val s = HumanData.read(f) ?: continue
                val rows = Hand.entries.flatMap { h -> AutoFingering.netFeatures(s.notes.filter { it.hand == h }, h, AutoFingering.secondsOf(s)) }.filter { all || it.first.finger in 1..5 }
                if (rows.isEmpty()) continue
                // Parte de las notas de alrededor que llevan dedo. Donde hay pocos, se han escrito los raros (cruces, cambios) y no
                // los normales, así que esas zonas cuentan menos
                val near = HashMap<ScoreNote, Float>()
                for (h in Hand.entries) { val l = s.notes.filter { it.hand == h }.sortedBy { it.startBeat }
                    l.forEachIndexed { i, n -> val q = l.subList(maxOf(0, i - 8), minOf(l.size, i + 9)); near[n] = q.count { it.finger != null }.toFloat() / q.size } }
                w.writeUTF(f.name); w.writeByte(HumanData.block(f)); w.writeInt(rows.size); w.writeInt(rows[0].second.size)
                for ((n, x) in rows) { w.writeByte(n.finger ?: 0); w.writeFloat(near[n]!!); x.forEach { w.writeFloat(it) } }
            }
        }
    }
}
