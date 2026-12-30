package com.pianopro.core.notation

import com.pianopro.core.model.ChordSymbol
import com.pianopro.core.model.Hand
import com.pianopro.core.model.PedalSpan
import com.pianopro.core.model.Score
import com.pianopro.core.model.ScoreNote
import com.pianopro.core.model.TempoChange
import kotlinx.serialization.Serializable
import kotlin.math.abs

/** Estilos de acompañamiento del curso «Piano moderno». */
@Serializable
enum class PopStyle(val label: String, val meter: Int? = null) {
    BLOQUES("Acordes en bloque"),
    NEGRAS("Acorde en cada pulso"),
    CORCHEAS("Ritmo pop en corcheas"),
    BALADA("Balada"),
    ROCK("Rock"),
    BLUES("Blues"),
    VALS("Vals", meter = 3),
    ARPEGIO("Arpegio"),
    BAJO_ALTERNO("Bajo alterno"),
    REGGAE("Reggae"),
    HABANERA("Habanera (latino)"),
}

/** Qué toca el alumno. */
@Serializable
enum class PopTexture {
    /** Bajo con la izquierda y acorde con la derecha; la banda (la app) toca la melodía si la hay. */
    ACORDES,
    /** Solo la melodía con la derecha; la banda toca los acordes. */
    SOLO_MELODIA,
    /** Melodía con la derecha y acompañamiento con la izquierda: la canción completa. */
    MELODIA,
}

/**
 * Pieza generada del curso «Piano moderno».
 * [chords]: cifrado americano por compases ("C | F G | Am | ..."); si está vacío se toma el de la canción [songId].
 * [melody]: melodía en [SimpleNotation]; si está vacía se toma la de la canción.
 * [transpose]: semitonos (para cambiar de tonalidad); [keyFifths] la armadura resultante.
 */
@Serializable
data class PopSpec(
    val style: PopStyle,
    val texture: PopTexture = PopTexture.ACORDES,
    val chords: String = "",
    val songId: String? = null,
    val melody: String? = null,
    val tempo: Double = 80.0,
    val inversions: Boolean = true,
    val repeat: Int = 1,
    val transpose: Int = 0,
    val keyFifths: Int = 0,
    val minor: Boolean = false,
    /** La banda acompaña (melodía o acordes, según [texture]). */
    val band: Boolean = true,
    /** Canción importada del modo diversión (fichero en filesDir/fun): melodía y cifrado se sacan de ella (ver SongExtractor). */
    val funFile: String? = null,
    /** Con canción importada: acordes simplificados (sin séptimas). */
    val simple: Boolean = false,
    /** Dos compases de introducción (los dos últimos acordes de la canción) antes de la melodía. */
    val intro: Boolean = false,
    /** Final de tres compases: IV–V–I (iv–V–i en menor) sobre el último acorde. */
    val ending: Boolean = false,
    /**
     * «Lead sheet»: la partitura trae solo la melodía y el cifrado; el alumno acompaña con la izquierda a su manera
     * y se evalúa solo la melodía (la app no tiene en cuenta lo que toques por debajo de ella).
     */
    val lead: Boolean = false,
)

/** Canciones originales de PianoPRO para el curso de piano moderno (melodía y cifrado propios). */
object PopSongs {
    val songs: List<Song> = listOf(
        Song("pop-cuatro", "Cuatro acordes", "PianoPRO (original)",
            "E4q E4q G4q E4q | D4h B3q D4q | C4q C4q E4q C4q | A3h. rq | E4q E4q G4q A4q | G4h D4q E4q | E4q D4q C4q E4q | F4h. rq | " +
                "G4q G4q A4q G4q | G4h D4h | E4q E4q A4q G4q | F4h C4h | E4q G4q C5h | B4q A4q G4h | A4q G4q E4q C4q | A3h B3h | C4w",
            "C | G | Am | F | C | G | Am | F | C | G | Am | F | C | G | Am | F G | C", 84.0),
        Song("pop-atardecer", "Atardecer", "PianoPRO (original)",
            "A4h C5q B4q | A4h. F4q | G4h E4q G4q | B4h. rq | A4h C5q B4q | A4q F4q A4q C5q | E5h D5q C5q | B4w | " +
                "C5q B4q A4h | C5q A4q F4h | E4q G4q C5h | B4q A4q G4h | A4q C5q A4h | B4q D5q B4h | C5q B4q A4h | A4w",
            "Am | F | C | G | Am | F | C | G | Am | F | C | G | F | G | Am | Am", 72.0),
        Song("pop-carretera", "Carretera", "PianoPRO (original)",
            "G4q G4q E4q G4q | C5h G4h | A4q A4q F4q A4q | C5h A4h | G4q E4q C4q E4q | G4w | D5q B4q G4q B4q | D5h. rq | " +
                "G4q G4q E4q G4q | C5h G4h | A4q C5q A4q F4q | A4h. rq | G4q E4q G4q C5q | B4q D5q B4q G4q | C5w | C5h. rq",
            "C | C | F | F | C | C | G | G | C | C | F | F | C | G | C | C", 100.0),
        Song("pop-blues", "Blues del lunes", "PianoPRO (original)",
            "C4q Eb4q E4q G4q | A4q G4q Eb4q C4q | E4h G4h | C4h. rq | F4q Ab4q A4q C5q | Bb4q A4q F4h | E4q G4q E4q C4q | C4h. rq | " +
                "D4q F4q G4q B4q | A4q G4q F4q Eb4q | E4q C4q G3q C4q | D4h B3h | C4w",
            "C7 | F7 | C7 | C7 | F7 | F7 | C7 | C7 | G7 | F7 | C7 | G7 | C7", 84.0),
        Song("pop-vals", "Vals del faro", "PianoPRO (original)",
            "E4q G4q C5q | E5h C5q | C5q B4q A4q | E4h. | F4q A4q C5q | B4h G4q | G4h E4q | C4h. | " +
                "E4q G4q C5q | E5h D5q | C5q B4q A4q | A4h E4q | F4q A4q C5q | D5h B4q | C5h. | C5h.",
            "C | C | Am | Am | F | G | C | C | C | C | Am | Am | F | G | C | C", 120.0, beatsPerMeasure = 3),
        Song("pop-balada", "Balada del puerto", "PianoPRO (original)",
            "G4h E4q G4q | B4h G4h | A4q C5q B4q A4q | A4h. rq | G4q E4q C4q E4q | D4h G4h | A4q G4q F4q E4q | D4h. rq | " +
                "G4h E4q G4q | B4h G4h | C5q B4q A4q C5q | C5h A4h | D5q C5q A4q F4q | G4h B4h | C5w",
            "C | Em | Am | F | C | G | F | G | C | Em | Am | F | Dm | G | C", 72.0),
        Song("pop-cafe", "Café de medianoche", "PianoPRO (original)",
            "E4q G4q B4q G4q | C5h A4h | F4q A4q C5q A4q | B4h. rq | E5q D5q B4q G4q | A4q G4q E4q C4q | D4h F4h | E4w",
            "Cmaj7 | Am7 | Dm7 | G7 | Cmaj7 | Am7 | Dm7 G7 | Cmaj7", 76.0),
        Song("amazing-grace", "Amazing Grace", "Melodía tradicional estadounidense (letra de J. Newton, 1779)",
            "rq rq G3q | C4h E4e C4e | E4h D4q | C4h A3q | G3h G3q | C4h E4e C4e | E4h D4q | G4h. | G4h E4q | " +
                "G4h E4e C4e | E4h D4q | C4h A3q | G3h G3q | C4h E4e C4e | E4h D4q | C4h. | C4h.",
            "C | C | C | F | C | C | C | G | G | C | C7 | F | C | C | G | C | C", 84.0, beatsPerMeasure = 3),
    )

    fun find(id: String): Song? = songs.firstOrNull { it.id == id } ?: ModernSongs.songs.firstOrNull { it.id == id } ?: SightSongs.songs.firstOrNull { it.id == id }
    fun song(id: String): Song = find(id) ?: SongBook.song(id)
}

/**
 * Genera las piezas del curso «Piano moderno»: el acompañamiento de un cifrado en el estilo elegido, con o sin melodía,
 * con su cifrado escrito encima y la «banda» (lo que toca la app mientras tanto).
 */
object PopArranger {

    /** Intervalos (en semitonos desde la fundamental) de cada tipo de acorde. */
    private val QUALITIES = mapOf(
        "" to intArrayOf(0, 4, 7), "m" to intArrayOf(0, 3, 7), "7" to intArrayOf(0, 4, 7, 10), "maj7" to intArrayOf(0, 4, 7, 11),
        "m7" to intArrayOf(0, 3, 7, 10), "sus2" to intArrayOf(0, 2, 7), "sus4" to intArrayOf(0, 5, 7), "dim" to intArrayOf(0, 3, 6),
        "dim7" to intArrayOf(0, 3, 6, 9), "6" to intArrayOf(0, 4, 7, 9), "m6" to intArrayOf(0, 3, 7, 9), "aug" to intArrayOf(0, 4, 8),
    )
    private val NAMES = arrayOf("C", "C#", "D", "Eb", "E", "F", "F#", "G", "Ab", "A", "Bb", "B")
    private val NAMES_FLAT = arrayOf("C", "Db", "D", "Eb", "E", "F", "Gb", "G", "Ab", "A", "Bb", "B")

    class ChordName(val pc: Int, val quality: String) {
        val intervals: IntArray get() = QUALITIES.getValue(quality)
        fun text(flats: Boolean) = (if (flats) NAMES_FLAT else NAMES)[pc] + quality
    }

    fun parseChord(sym: String): ChordName {
        val m = Regex("^([A-G])([#b]?)(.*)$").find(sym.trim()) ?: throw IllegalArgumentException("Acorde '$sym' no válido")
        val q = m.groupValues[3]
        require(q in QUALITIES) { "Tipo de acorde '$q' no válido en '$sym'" }
        val pc = SimpleNotation.pitchOf(m.groupValues[1] + m.groupValues[2] + "4") % 12
        return ChordName(pc, q)
    }

    /** Compases de acordes: cada compás es una lista de acordes que se reparten el compás a partes iguales. */
    fun parseProgression(text: String): List<List<String>> =
        text.split('|').map { it.trim() }.filter { it.isNotEmpty() }.map { it.split(Regex("\\s+")) }

    // ------------------------------------------------------------------ disposición de los acordes

    /** Todas las inversiones (cerradas) de un acorde con todas sus notas dentro de [lo, hi]. */
    private fun voicings(c: ChordName, lo: Int, hi: Int): List<IntArray> = ChordNameRaw(c.pc, c.intervals).voicings(lo, hi)

    private fun distance(a: IntArray, b: IntArray): Int {
        if (a.size == b.size) return a.indices.sumOf { abs(a[it] - b[it]) }
        return abs(a.first() - b.first()) + abs(a.last() - b.last()) + abs(a.average() - b.average()).toInt()
    }

    /** Acorde de la derecha: en posición fundamental (Do4–Si4) o la inversión más cercana a la anterior. */
    private fun rightVoicing(c: ChordName, prev: IntArray?, inversions: Boolean): IntArray {
        val rootPos = c.intervals.map { 60 + c.pc + it }.toIntArray()
        if (!inversions || prev == null) return rootPos
        return voicings(c, 53, 79).minByOrNull { distance(it, prev) * 10 + abs(it.average() - 64.0).toInt() } ?: rootPos
    }

    /** Acorde de la izquierda (cuando la derecha lleva la melodía): tres notas cerradas cerca del Do3, con la inversión más cercana. */
    private fun leftVoicing(c: ChordName, prev: IntArray?): IntArray {
        val iv = c.intervals.let { if (it.size > 3) intArrayOf(it[0], it[1], it[3]) else it }   // séptimas: sin quinta
        val simple = ChordNameRaw(c.pc, iv)
        val all = simple.voicings(43, 62)
        val target = prev ?: intArrayOf(48, 52, 55)
        return all.minByOrNull { distance(it, target) * 10 + abs(it.average() - 52.0).toInt() } ?: iv.map { 48 + c.pc + it }.toIntArray()
    }

    private class ChordNameRaw(val pc: Int, val iv: IntArray) {
        fun voicings(lo: Int, hi: Int): List<IntArray> {
            val out = mutableListOf<IntArray>()
            for (inv in iv.indices) for (oct in 1..8) {
                val notes = IntArray(iv.size) { k -> val j = (inv + k) % iv.size; oct * 12 + pc + iv[j] + if (inv + k >= iv.size) 12 else 0 }
                if (notes.first() >= lo && notes.last() <= hi) out += notes
            }
            return out
        }
    }

    /** Bajo: la fundamental entre Mi2 y Re#3. */
    private fun bass(c: ChordName): Int = (36 + c.pc).let { if (it < 40) it + 12 else it }

    /** Dedos para un acorde de la derecha: 1-3-5 en posición fundamental y segunda inversión, 1-2-5 en primera; 1-2-3-5 con cuatro notas. */
    private fun rhFingers(v: IntArray): IntArray = when (v.size) {
        3 -> if (v[1] - v[0] >= 5 || v[2] - v[1] >= 5) { if (v[2] - v[1] >= 5) intArrayOf(1, 2, 5) else intArrayOf(1, 3, 5) } else intArrayOf(1, 3, 5)
        4 -> intArrayOf(1, 2, 3, 5)
        else -> IntArray(v.size) { minOf(5, it + 1) }
    }
    private fun lhFingers(v: IntArray): IntArray = when (v.size) {
        3 -> if (v[1] - v[0] >= 5) intArrayOf(5, 2, 1) else intArrayOf(5, 3, 1)
        else -> IntArray(v.size) { maxOf(1, 5 - it) }
    }

    // ------------------------------------------------------------------ generación

    fun build(spec: PopSpec, title: String = ""): Score {
        val song = spec.songId?.let { PopSongs.song(it) }
        val meter = spec.style.meter ?: song?.beatsPerMeasure ?: 4
        val bar = meter.toDouble()
        val progText = spec.chords.ifBlank { song?.chords ?: error("Falta el cifrado") }
        val once = parseProgression(progText)
        val melodyText = spec.melody ?: song?.melody
        val bars = if (melodyText != null || spec.repeat <= 1) once else (1..spec.repeat).flatMap { once }
        // Final: el primer acorde de la progresión, en un compás entero (solo en los ejercicios sin melodía)
        var allBars = if (melodyText == null && spec.repeat > 1) bars + listOf(listOf(once.first().first())) else bars
        var melody = melodyText?.let { SimpleNotation.parse(it, Hand.RIGHT, bar, velocity = 84).map { n -> n.copy(pitch = n.pitch + spec.transpose) } } ?: emptyList()
        if (spec.intro) {
            // Intro: los dos últimos acordes distintos de la canción, que llevan de vuelta al principio
            val introBars = once.takeLast(2).map { listOf(it.last()) }
            allBars = introBars + allBars
            melody = melody.map { it.copy(startBeat = it.startBeat + introBars.size * bar) }
        }
        if (spec.ending) {
            val lastSym = allBars.last().last()
            val c = parseChord(lastSym)
            val minor = c.quality.startsWith("m") && !c.quality.startsWith("maj")
            fun name(pc: Int, q: String) = NAMES_SHARP[pc.mod(12)] + q
            // El último compás se queda como estaba; se añaden IV–V–I (o iv–V–i) y el acorde final
            allBars = allBars + listOf(listOf(name(c.pc + 5, if (minor) "m" else "")), listOf(name(c.pc + 7, "7")), listOf(name(c.pc, if (minor) "m" else "")))
        }
        return arrange(spec, title.ifBlank { song?.title ?: "Acordes" }, meter, allBars, melody, progText, spec.keyFifths)
    }

    /**
     * Canción importada: [melody] y [chords] (cifrado por compases) sacados del fichero, en compás de [meter] negras.
     * Si el estilo es de otro compás (vals), se respeta el de la canción.
     */
    fun buildWith(spec: PopSpec, title: String, melody: List<ScoreNote>, meter: Int, chords: String, tempo: Double, keyFifths: Int): Score {
        val bars = parseProgression(chords)
        val end = bars.size * meter.toDouble()
        val mel = melody.filter { it.startBeat < end - 1e-6 }.map { it.copy(pitch = it.pitch + spec.transpose) }
        return arrange(spec.copy(tempo = tempo), title, meter, bars, mel, chords, keyFifths)
    }

    private fun arrange(spec: PopSpec, title: String, meter: Int, allBars: List<List<String>>, melody: List<ScoreNote>, progText: String, keyFifths: Int): Score {
        val bar = meter.toDouble()
        val flats = keyFifths < 0 || spec.transpose == 0 && Regex("[A-G]b").containsMatchIn(progText)

        val notes = mutableListOf<ScoreNote>()
        val accomp = mutableListOf<ScoreNote>()      // acompañamiento generado (lo toca el alumno o la banda)
        val symbols = mutableListOf<ChordSymbol>()
        val pedal = mutableListOf<PedalSpan>()
        var prevR: IntArray? = null
        var prevL: IntArray? = null
        var lastText: String? = null
        val leftHandOnly = spec.texture == PopTexture.MELODIA
        allBars.forEachIndexed { bi, chords ->
            val seg = bar / chords.size
            chords.forEachIndexed { ci, sym ->
                val raw = parseChord(sym)
                val c = ChordName((raw.pc + spec.transpose).mod(12), raw.quality)
                val st = bi * bar + ci * seg
                val last = bi == allBars.lastIndex
                val txt = c.text(flats)
                if (txt != lastText) symbols += ChordSymbol(st, txt)
                val changed = txt != lastText
                lastText = txt
                if (spec.style == PopStyle.BALADA) pedal += PedalSpan(st + 0.1, st + seg - 0.05)
                if (leftHandOnly) {
                    val lv = leftVoicing(c, prevL); prevL = lv
                    accomp += leftPattern(spec.style, c, lv, st, seg, last, changed)
                } else {
                    val rv = rightVoicing(c, prevR, spec.inversions); prevR = rv
                    accomp += chordPattern(spec.style, c, rv, st, seg, last, changed)
                }
            }
        }
        var backing = emptyList<ScoreNote>()
        when (spec.texture) {
            PopTexture.ACORDES -> {
                notes += accomp
                if (spec.band) backing = melody.map { it.copy(velocity = 76) }
            }
            PopTexture.SOLO_MELODIA -> {
                notes += melody
                if (spec.band) backing = accomp.map { it.copy(velocity = (it.velocity * 0.75).toInt(), finger = null) }
            }
            PopTexture.MELODIA -> notes += if (spec.lead) melody else melody + accomp
        }
        val end = allBars.size * bar
        return Score(
            title = title,
            notes = notes.filter { it.startBeat < end - 1e-6 }.sortedWith(compareBy({ it.startBeat }, { it.pitch })),
            tempos = listOf(TempoChange(0.0, spec.tempo)),
            beatsPerMeasureNum = meter, beatUnit = 4,
            keyFifths = keyFifths, minor = spec.minor,
            chords = symbols,
            backing = backing.sortedBy { it.startBeat },
            pedal = if (spec.texture == PopTexture.SOLO_MELODIA) emptyList() else pedal,
        )
    }

    private fun n(p: Int, t: Double, d: Double, v: Int, h: Hand, f: Int? = null) = ScoreNote(p, t, d, v, h, f)
    private val NAMES_SHARP = arrayOf("C", "C#", "D", "Eb", "E", "F", "F#", "G", "Ab", "A", "Bb", "B")

    /** Alumno: bajo con la izquierda y acorde con la derecha [rv], según el estilo. */
    private fun chordPattern(style: PopStyle, c: ChordName, rv: IntArray, st: Double, len: Double, last: Boolean, changed: Boolean): List<ScoreNote> {
        val out = mutableListOf<ScoreNote>()
        val b = bass(c)
        val rf = if (changed) rhFingers(rv) else null
        fun rh(t: Double, d: Double, v: Int, fingers: Boolean = false) =
            rv.forEachIndexed { i, p -> out += n(p, st + t, d, v, Hand.RIGHT, if (fingers) rf?.get(i) else null) }
        fun bassNote(t: Double, d: Double, v: Int = 70, f: Int? = 5) { out += n(b, st + t, d, v, Hand.LEFT, if (t == 0.0 && changed) f else null) }
        if (last) { bassNote(0.0, len); rh(0.0, len, 72, true); return out }
        when (style) {
            PopStyle.BLOQUES -> { bassNote(0.0, len); rh(0.0, len, 72, true) }
            PopStyle.NEGRAS -> { bassNote(0.0, len); var t = 0.0; while (t < len - 1e-6) { rh(t, 1.0, if (t == 0.0) 76 else 66, t == 0.0); t += 1.0 } }
            PopStyle.CORCHEAS -> {
                var t = 0.0
                while (t < len - 1e-6) { if (t % 2.0 == 0.0) bassNote(t, minOf(2.0, len - t)); t += 2.0 }
                t = 0.0
                while (t < len - 1e-6) { rh(t, 0.5, if (t % 1.0 == 0.0) 74 else 60, t == 0.0); t += 0.5 }
            }
            PopStyle.BALADA -> {
                val pat = intArrayOf(b, b + 7, b + 12, b + 7)
                var t = 0.0; var i = 0
                while (t < len - 1e-6) { out += n(pat[i % 4], st + t, 0.5, if (i == 0) 70 else 58, Hand.LEFT, if (i == 0 && changed) 5 else null); t += 0.5; i++ }
                rh(0.0, len, 66, true)
            }
            PopStyle.ROCK -> {
                var t = 0.0
                while (t < len - 1e-6) { out += n(b, st + t, 1.0, 72, Hand.LEFT, if (t == 0.0 && changed) 5 else null); out += n(b + 12, st + t, 1.0, 72, Hand.LEFT, if (t == 0.0 && changed) 1 else null); t += 1.0 }
                if (len >= 4.0 - 1e-6) { rh(0.0, 1.5, 80, true); rh(1.5, 1.5, 72); rh(3.0, 1.0, 76) }
                else { t = 0.0; while (t < len - 1e-6) { rh(t, 1.0, 76, t == 0.0); t += 1.0 } }
            }
            PopStyle.BLUES -> {
                var t = 0.0; var i = 0
                while (t < len - 1e-6) {
                    val top = if (i % 2 == 0) b + 7 else b + 9
                    out += n(b, st + t, 1.0, 72, Hand.LEFT, if (t == 0.0 && changed) 5 else null); out += n(top, st + t, 1.0, 64, Hand.LEFT, if (t == 0.0 && changed) 1 else null)
                    if (i % 2 == 1) rh(t, 1.0, 70, i == 1)
                    t += 1.0; i++
                }
            }
            PopStyle.VALS -> { bassNote(0.0, 1.0); var t = 1.0; while (t < len - 1e-6) { rh(t, 1.0, 66, t == 1.0); t += 1.0 } }
            PopStyle.ARPEGIO -> {
                bassNote(0.0, len)
                val order = if (rv.size == 3) intArrayOf(0, 1, 2, 1) else intArrayOf(0, 1, 2, 3, 2, 1)
                var t = 0.0; var i = 0
                while (t < len - 1e-6) { val k = order[i % order.size]; out += n(rv[k], st + t, 0.5, if (i == 0) 72 else 62, Hand.RIGHT, if (changed && i < rv.size) rhFingers(rv)[k] else null); t += 0.5; i++ }
            }
            PopStyle.BAJO_ALTERNO -> {
                // Bajo en el 1 (fundamental) y en el 3 (quinta, más grave); acorde en los pulsos débiles
                var t = 0.0; var i = 0
                while (t < len - 1e-6) {
                    if (i % 2 == 0) out += n(if (i % 4 == 0) b else fifthBelow(b), st + t, 1.0, 70, Hand.LEFT, if (t == 0.0 && changed) 5 else if (i == 2 && changed) 4 else null)
                    else rh(t, 1.0, 64, i == 1)
                    t += 1.0; i++
                }
            }
            PopStyle.REGGAE -> {
                // Bajo en el 1 y el 3; el acorde corto en el 2 y el 4 (el «skank»)
                var t = 0.0; var i = 0
                while (t < len - 1e-6) {
                    if (i % 2 == 0) bassNote(t, 1.0)
                    else rh(t, 0.5, 74, i == 1)
                    t += 1.0; i++
                }
            }
            PopStyle.HABANERA -> {
                // Bajo de habanera: negra con puntillo, corchea, negra, negra (fundamental, quinta, fundamental, quinta)
                if (len >= 4.0 - 1e-6) {
                    out += n(b, st, 1.5, 72, Hand.LEFT, if (changed) 5 else null); out += n(b + 7, st + 1.5, 0.5, 62, Hand.LEFT, if (changed) 2 else null)
                    out += n(b + 12, st + 2.0, 1.0, 66, Hand.LEFT, if (changed) 1 else null); out += n(b + 7, st + 3.0, 1.0, 62, Hand.LEFT)
                    rh(0.0, 1.5, 72, true); rh(1.5, 1.0, 66); rh(3.0, 1.0, 66)
                } else { bassNote(0.0, len); var t = 0.0; while (t < len - 1e-6) { rh(t, 1.0, 66, t == 0.0); t += 1.0 } }
            }
        }
        return out
    }

    /** La quinta del bajo, por debajo de él (como el bajo de las canciones populares), sin bajar de Do2. */
    private fun fifthBelow(b: Int) = if (b - 5 >= 36) b - 5 else b + 7

    /** Alumno con la melodía en la derecha: la izquierda acompaña con el acorde [lv] (y el bajo), según el estilo. */
    private fun leftPattern(style: PopStyle, c: ChordName, lv: IntArray, st: Double, len: Double, last: Boolean, changed: Boolean): List<ScoreNote> {
        val out = mutableListOf<ScoreNote>()
        val b = bass(c)
        val lf = if (changed) lhFingers(lv) else null
        fun lh(t: Double, d: Double, v: Int, fingers: Boolean = false) =
            lv.forEachIndexed { i, p -> out += n(p, st + t, d, v, Hand.LEFT, if (fingers) lf?.get(i) else null) }
        if (last) { lh(0.0, len, 62, true); return out }
        when (style) {
            PopStyle.BLOQUES -> lh(0.0, len, 62, true)
            PopStyle.NEGRAS, PopStyle.CORCHEAS -> {
                out += n(b, st, 1.0, 66, Hand.LEFT, if (changed) 5 else null)
                var t = 1.0; while (t < len - 1e-6) { lh(t, 1.0, 56); t += 1.0 }
            }
            PopStyle.BALADA -> {
                val pat = intArrayOf(b, b + 7, b + 12, b + 7)
                var t = 0.0; var i = 0
                while (t < len - 1e-6) { out += n(pat[i % 4], st + t, 0.5, if (i == 0) 64 else 54, Hand.LEFT, if (changed) intArrayOf(5, 2, 1, 2)[i % 4].takeIf { i < 3 } else null); t += 0.5; i++ }
            }
            PopStyle.ROCK -> { var t = 0.0; while (t < len - 1e-6) { out += n(b, st + t, 1.0, 66, Hand.LEFT, if (t == 0.0 && changed) 5 else null); out += n(b + 12, st + t, 1.0, 66, Hand.LEFT, if (t == 0.0 && changed) 1 else null); t += 1.0 } }
            PopStyle.BLUES -> {
                var t = 0.0; var i = 0
                while (t < len - 1e-6) {
                    out += n(b, st + t, 1.0, 66, Hand.LEFT, if (t == 0.0 && changed) 5 else null)
                    out += n(if (i % 2 == 0) b + 7 else b + 9, st + t, 1.0, 58, Hand.LEFT, if (t == 0.0 && changed) 1 else null)
                    t += 1.0; i++
                }
            }
            PopStyle.VALS -> { out += n(b, st, 1.0, 66, Hand.LEFT, if (changed) 5 else null); var t = 1.0; while (t < len - 1e-6) { lh(t, 1.0, 54); t += 1.0 } }
            PopStyle.ARPEGIO -> {
                val order = intArrayOf(0, 2, 1, 2)
                var t = 0.0; var i = 0
                while (t < len - 1e-6) { out += n(lv[order[i % 4]], st + t, 0.5, if (i == 0) 62 else 54, Hand.LEFT, if (changed && i < 3) lhFingers(lv)[order[i]] else null); t += 0.5; i++ }
            }
            PopStyle.BAJO_ALTERNO -> {
                var t = 0.0; var i = 0
                while (t < len - 1e-6) {
                    if (i % 2 == 0) out += n(if (i % 4 == 0) b else fifthBelow(b), st + t, 1.0, 64, Hand.LEFT, if (t == 0.0 && changed) 5 else null)
                    else lh(t, 1.0, 52)
                    t += 1.0; i++
                }
            }
            PopStyle.REGGAE -> {
                var t = 0.0; var i = 0
                while (t < len - 1e-6) {
                    if (i % 2 == 0) out += n(b, st + t, 1.0, 64, Hand.LEFT, if (t == 0.0 && changed) 5 else null) else lh(t, 0.5, 54)
                    t += 1.0; i++
                }
            }
            PopStyle.HABANERA -> {
                if (len >= 4.0 - 1e-6) {
                    out += n(b, st, 1.5, 64, Hand.LEFT, if (changed) 5 else null); out += n(b + 7, st + 1.5, 0.5, 56, Hand.LEFT, if (changed) 2 else null)
                    out += n(b + 12, st + 2.0, 1.0, 60, Hand.LEFT, if (changed) 1 else null); out += n(b + 7, st + 3.0, 1.0, 56, Hand.LEFT)
                } else { out += n(b, st, 1.0, 64, Hand.LEFT, if (changed) 5 else null); var t = 1.0; while (t < len - 1e-6) { lh(t, 1.0, 54); t += 1.0 } }
            }
        }
        return out
    }
}
