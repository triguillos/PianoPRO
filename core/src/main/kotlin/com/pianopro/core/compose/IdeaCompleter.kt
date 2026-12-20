package com.pianopro.core.compose

import com.pianopro.core.accomp.KeyDetector
import com.pianopro.core.model.Hand
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.random.Random

/** Nota tocada por el alumno (tiempos en milisegundos desde que empezó a grabar). */
data class PlayedNote(val pitch: Int, val onMs: Double, val offMs: Double, val velocity: Int)

/** La idea ya entendida: tempo, compás, tonalidad y las notas colocadas en pulsos. */
data class Idea(val bpm: Int, val num: Int, val den: Int, val key: Key, val notes: List<N>, val bars: Int) {
    val description: String get() = "${notes.size} notas · $bars ${if (bars == 1) "compás" else "compases"} de $num/$den · $bpm ppm · ${key.name}"
}

/**
 * «Termina mi idea»: el alumno toca una melodía corta con la derecha y la app la entiende (tempo, compás, tonalidad),
 * la armoniza y la convierte en el tema de una obra completa: la idea abre la parte A tal cual, sus compases se
 * vuelven los motivos con los que se escribe el resto (respuesta, contraste B, vuelta de A y coda).
 */
object IdeaCompleter {

    /** Entiende lo tocado. [meter] = 3 o 4 para forzar el compás (null = lo deduce). */
    fun understand(played: List<PlayedNote>, meter: Int? = null): Idea? {
        val ns = played.filter { it.pitch in 36..100 }.sortedBy { it.onMs }
        if (ns.size < 3) return null
        val t0 = ns.first().onMs
        val onsets = ns.map { it.onMs - t0 }
        // Tempo: el pulso que mejor encaja las entradas en una rejilla de corcheas (con preferencia por tempos normales)
        var bestBpm = 90; var bestCost = Double.MAX_VALUE
        for (bpm in 50..170) {
            val sub = 60000.0 / bpm / 2
            var c = 0.0
            for (o in onsets) { val q = o / sub; c += abs(q - q.roundToInt()) }
            c /= onsets.size
            c += 0.12 * abs(bpm - 96) / 60.0
            // Ritmos demasiado rápidos para ser corcheas: penaliza subdividir de más
            val shortest = onsets.zipWithNext { a, b -> b - a }.filter { it > 40 }.minOrNull() ?: sub
            if (shortest < sub * 0.45) c += 0.15
            if (c < bestCost) { bestCost = c; bestBpm = bpm }
        }
        val beatMs = 60000.0 / bestBpm
        // Rejilla: semicorcheas si hace falta
        val sixteenth = onsets.zipWithNext { a, b -> b - a }.any { it in 40.0..beatMs * 0.375 }
        val grid = if (sixteenth) 0.25 else 0.5
        val q = ns.map { n ->
            val s = (((n.onMs - t0) / beatMs) / grid).roundToInt() * grid
            Triple(n, s, maxOf(grid, (((n.offMs - n.onMs) / beatMs) / grid).roundToInt() * grid))
        }.distinctBy { it.second to it.first.pitch }
        // Duraciones: hasta la nota siguiente (legato), sin pasar de lo que se mantuvo la tecla más un poco
        val notes = q.mapIndexed { i, (n, s, held) ->
            val next = q.getOrNull(i + 1)?.second
            val d = if (next != null) minOf(next - s, maxOf(held, grid) + 1.0).coerceAtLeast(grid) else maxOf(held, 1.0)
            N(n.pitch, s, d, n.velocity.coerceIn(40, 110), Hand.RIGHT)
        }
        val total = notes.maxOf { it.start + it.dur }
        // Compás: 3/4 si los acentos y notas largas caen cada tres pulsos
        val num = meter ?: run {
            fun score(m: Int) = notes.sumOf { n -> val pos = n.start % m; (if (pos < 1e-6) 1.0 + n.dur + n.vel / 100.0 else 0.0) }
            fun pad(m: Int) = Math.ceil(total / m - 1e-6) * m - total
            if (score(3) > score(4) * 1.3 && pad(3) <= pad(4) && total >= 5) 3 else 4
        }
        val barLen = num.toDouble()
        val bars = Math.ceil(total / barLen - 1e-6).toInt().coerceIn(1, 8)
        val clipped = notes.filter { it.start < bars * barLen - 1e-6 }.map { if (it.start + it.dur > bars * barLen) it.copy(dur = bars * barLen - it.start) else it }
        // Tonalidad (Krumhansl): por duración de cada nota, la primera y la última pesan más
        val kd = KeyDetector(halfLifeMs = 1e9)
        clipped.forEach { kd.noteOn(it.pitch, 0.0); kd.noteOff(it.pitch, it.dur * beatMs, 0.0) }
        kd.noteOn(clipped.last().pitch, 0.0); kd.noteOn(clipped.first().pitch, 0.0)
        val mk = kd.scores().maxBy { it.value }.key
        val key = Key(mk.tonic, if (mk.minor) Scale.MENOR else Scale.MAYOR)
        return Idea(bestBpm.coerceIn(50, 170), num, 4, key, clipped, bars)
    }

    /** Armonía para cada compás de la idea: el acorde de la tonalidad que mejor encaja con sus notas. */
    fun harmonize(idea: Idea): List<String> {
        val key = idea.key
        val syms = if (!key.minor) listOf("I", "IV", "V", "vi", "ii", "iii", "V7") else listOf("i", "iv", "V", "bVI", "bIII", "bVII", "V7", "iiø65")
        val prior = if (!key.minor) doubleArrayOf(0.5, 0.35, 0.35, 0.2, 0.1, 0.0, 0.25) else doubleArrayOf(0.5, 0.35, 0.35, 0.2, 0.15, 0.1, 0.25, 0.0)
        val out = ArrayList<String>()
        var prevRoot = -1
        val barLen = idea.num.toDouble()
        for (b in 0 until idea.bars) {
            // Dos acordes por compás si la mitad de las notas no encaja con uno solo
            fun best(from: Double, to: Double): Pair<String, Double> {
                val ns = idea.notes.filter { it.start >= from - 1e-6 && it.start < to - 1e-6 }
                if (ns.isEmpty()) return (if (out.isNotEmpty()) out.last().split(",").last() else syms[0]) to 0.0
                return syms.mapIndexed { i, s ->
                    val h = Roman.parse(s, key.tonic)
                    var sc = prior[i]
                    for (n in ns) {
                        val w = n.dur * (if (Melody.isStrong(n.start - from, 1.0)) 1.5 else 1.0) * (if (abs(n.start - from) < 1e-6) 1.5 else 1.0)
                        sc += w * (if (h.has(n.pitch)) 1.0 else if (key.has(n.pitch)) -0.3 else -0.8)
                    }
                    if (h.root == prevRoot) sc -= 0.2
                    s to sc
                }.maxBy { it.second }
            }
            val whole = best(b * barLen, (b + 1) * barLen)
            val half = barLen / 2
            val split = if (idea.num == 4) listOf(best(b * barLen, b * barLen + half), best(b * barLen + half, (b + 1) * barLen)) else emptyList()
            val tok = if (split.isNotEmpty() && split.sumOf { it.second } > whole.second + 1.2 && split[0].first != split[1].first) split.joinToString(",") { it.first } else whole.first
            out += tok
            prevRoot = Roman.parse(tok.split(",").last(), key.tonic).root
        }
        return out
    }

    /** Estilo que pega con la idea cuando el alumno elige «Automático». */
    fun autoStyle(idea: Idea, rnd: Random): ComposeStyle {
        val ids = when {
            idea.num == 3 -> listOf("vals", "musette", "romantico", "gymnopedie", "mazurka")
            idea.bpm < 72 -> if (idea.key.minor) listOf("romantico", "cine", "minimalista", "misterio") else listOf("balada", "romantico", "newage", "nana")
            idea.bpm > 125 -> if (idea.key.minor) listOf("videojuego", "rpg", "tango", "flamenco") else listOf("pop", "rock", "videojuego", "salsa", "country")
            else -> if (idea.key.minor) listOf("balada", "bossa", "rpg", "barroco", "cine") else listOf("pop", "balada", "clasico", "bossa", "jazz", "folk")
        }
        return Styles.byId(rnd.pick(ids))!!
    }

    /** Escribe la obra completa a partir de la idea. */
    fun complete(idea: Idea, style0: ComposeStyle?, length: PieceLength, seed: Long): Composition {
        val rnd = Random(seed)
        val base = style0 ?: autoStyle(idea, rnd)
        // El estilo se adapta a la idea: su compás (salvo estilos de compás propio) y el registro de su melodía
        val ideaLow = idea.notes.minOf { it.pitch }; val ideaHigh = idea.notes.maxOf { it.pitch }
        val keepMeter = base.compound || base.num == 12 || base.num == 2
        val style = base.copy(
            num = if (keepMeter) base.num else idea.num, den = if (keepMeter) base.den else 4,
            melodyLow = minOf(base.melodyLow, ideaLow - 2).coerceAtLeast(57), melodyHigh = maxOf(base.melodyHigh, ideaHigh + 2),
            scales = listOf(idea.key.scale),
            form = "A A B R K",
        )
        val w = PieceWriter(style, idea.key, rnd)
        val barLen = style.barLen
        // Los compases de la idea como motivos (pasos de escala desde su primera nota)
        val motifs = (0 until minOf(idea.bars, 4)).mapNotNull { b ->
            val ns = idea.notes.filter { it.start >= b * barLen - 1e-6 && it.start < (b + 1) * barLen - 1e-6 }
            if (ns.size < 2) null else {
                val d0 = idea.key.pitchToDegree(ns.first().pitch)
                Motif(ns.map { it.start - b * barLen to it.dur }, ns.map { idea.key.pitchToDegree(it.pitch) - d0 })
            }
        }
        if (motifs.isNotEmpty()) w.givenMotifs = motifs.take(2)
        w.givenOpening = idea.notes
        // Armonía: la de la idea y, después, la progresión del estilo hasta completar ocho compases con su cadencia
        val ideaHarm = harmonize(idea)
        val total = 8
        val tonic = if (idea.key.minor) "i" else "I"
        val dom = "V7"
        val pool = style.progA.map { it.split(" ").filter { t -> t.isNotEmpty() } }
        val tail = rnd.pick(pool)
        val prog = (0 until total).map { i -> if (i < ideaHarm.size) ideaHarm[i] else adapt(tail[i % tail.size], idea.key.minor) }.toMutableList()
        prog[total - 2] = if (ideaHarm.size >= total - 1) prog[total - 2] else dom
        prog[total - 1] = tonic
        w.custom['A'] = prog
        val form = Composer.formFor(style, length)
        form.forEachIndexed { i, c -> w.section(c, form.getOrNull(i + 1)) }
        val score = w.score("Tu idea (${base.label})", idea.bpm.toDouble())
        val details = listOf(
            "Tu idea: ${idea.description}.",
            "Armonía que le he puesto: " + ideaHarm.joinToString(" | ") { t -> t.split(",").joinToString(" ") { Roman.parse(it, idea.key.tonic).nombre } } + ".",
            "Forma: " + form.joinToString(" – ") { Composer.SECTION_NAMES[it] ?: it.toString() } + ". La parte A empieza con tu idea tal cual; el resto de la melodía está hecho con tus propios motivos, transportados y variados.",
            "Estilo: ${base.label}; mano izquierda: ${Composer.accompName(w.accomp)}.",
        )
        val summary = "${base.label} en ${idea.key.name} · ${idea.bpm} ppm · ${style.num}/${style.den} · ${w.bars} compases"
        return Composition(score, "Tu idea (${base.label})", summary, details, seed, base.id)
    }

    /** En menor, los acordes de las progresiones mayores pasan a su versión natural. */
    private fun adapt(sym: String, minor: Boolean): String = if (!minor) sym else sym.split(",").joinToString(",") { s ->
        when (s.substringBefore("7").substringBefore("maj")) { "I" -> "i"; "IV" -> "iv"; "vi" -> "bVI"; "iii" -> "bIII"; "ii" -> "iiø65"; else -> s }
    }
}
