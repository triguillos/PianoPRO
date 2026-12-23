package com.pianopro.core.notation

import com.pianopro.core.model.Hand
import com.pianopro.core.model.Score
import com.pianopro.core.model.ScoreNote
import com.pianopro.core.model.TempoChange

/** Una melodía de dominio público con su armonía (un acorde o varios por compás). */
data class Song(
    val id: String,
    val title: String,
    val origin: String,
    val melody: String,
    val chords: String,
    val tempo: Double,
    val beatsPerMeasure: Int = 4,
    val beatUnit: Int = 4,
    /** Armadura (quintas: 1 = un sostenido, -1 = un bemol) y modo, para escribir la partitura en su tonalidad. */
    val keyFifths: Int = 0,
    val minor: Boolean = false,
)

/** Formas de arreglar una melodía según el nivel. */
enum class Arrangement(val sufijo: String, val descripcion: String) {
    MD("md", "Melodía con la mano derecha"),
    MI("mi", "Melodía con la mano izquierda"),
    ALTERNAS("alternas", "Manos alternas: la melodía pasa de una mano a la otra cada dos compases"),
    MJ_BAJO("mj-bajo", "Manos juntas: melodía y bajo en notas largas"),
    MJ_QUINTAS("mj-quintas", "Manos juntas: melodía y quintas en la izquierda"),
    MJ_ACORDES("mj-acordes", "Manos juntas: melodía y acompañamiento de acordes"),
    MJ_ALBERTI("mj-alberti", "Manos juntas: melodía y bajo Alberti"),
}

/**
 * Cancionero de melodías tradicionales y temas clásicos de dominio público.
 * Los arreglos (acompañamientos) son propios de PianoPRO y se generan automáticamente.
 */
object SongBook {

    val songs: List<Song> = listOf(
        Song("estrellita", "Estrellita, ¿dónde estás?", "Canción tradicional francesa (Ah! vous dirai-je, maman)",
            "C4q C4q G4q G4q | A4q A4q G4h | F4q F4q E4q E4q | D4q D4q C4h | G4q G4q F4q F4q | E4q E4q D4h | G4q G4q F4q F4q | E4q E4q D4h | C4q C4q G4q G4q | A4q A4q G4h | F4q F4q E4q E4q | D4q D4q C4h",
            "C | F C | F C | G C | C F | C G | C F | C G | C | F C | F C | G C", 96.0),
        Song("himno-alegria", "Himno de la alegría", "L. van Beethoven, Sinfonía n.º 9 (tema)",
            "E4q E4q F4q G4q | G4q F4q E4q D4q | C4q C4q D4q E4q | E4q. D4e D4h | E4q E4q F4q G4q | G4q F4q E4q D4q | C4q C4q D4q E4q | D4q. C4e C4h",
            "C | C G | C | C G | C | C G | C | G C", 100.0),
        Song("himno-alegria-completo", "Himno de la alegría (completo)", "L. van Beethoven, Sinfonía n.º 9 (tema)",
            "E4q E4q F4q G4q | G4q F4q E4q D4q | C4q C4q D4q E4q | E4q. D4e D4h | E4q E4q F4q G4q | G4q F4q E4q D4q | C4q C4q D4q E4q | D4q. C4e C4h | D4q D4q E4q C4q | D4q E4e F4e E4q C4q | D4q E4e F4e E4q D4q | C4q D4q G3h | E4q E4q F4q G4q | G4q F4q E4q D4q | C4q C4q D4q E4q | D4q. C4e C4h",
            "C | C G | C | C G | C | C G | C | G C | G | G C | G | C G | C | C G | C | G C", 104.0),
        Song("martinillo", "Martinillo", "Canción tradicional francesa (Frère Jacques)",
            "C4q D4q E4q C4q | C4q D4q E4q C4q | E4q F4q G4h | E4q F4q G4h | G4e A4e G4e F4e E4q C4q | G4e A4e G4e F4e E4q C4q | C4q G3q C4h | C4q G3q C4h",
            "C | C | C | C | C | C | C G | C", 100.0),
        Song("luz-luna", "A la luz de la luna", "Canción tradicional francesa (Au clair de la lune)",
            "C4q C4q C4q D4q | E4h D4h | C4q E4q D4q D4q | C4w | C4q C4q C4q D4q | E4h D4h | C4q E4q D4q D4q | C4w | D4q D4q D4q D4q | A3h A3h | D4q C4q B3q A3q | G3w | C4q C4q C4q D4q | E4h D4h | C4q E4q D4q D4q | C4w",
            "C | C G | C G | C | C | C G | C G | C | G | D | D | G | C | C G | C G | C", 92.0),
        Song("corderito", "María tenía un corderito", "Canción tradicional estadounidense (Mary had a little lamb)",
            "E4q D4q C4q D4q | E4q E4q E4h | D4q D4q D4h | E4q G4q G4h | E4q D4q C4q D4q | E4q E4q E4q E4q | D4q D4q E4q D4q | C4w",
            "C | C | G | C | C | C | G | C", 100.0),
        Song("puente-londres", "El puente de Londres", "Canción tradicional inglesa (London Bridge)",
            "G4q. A4e G4q F4q | E4q F4q G4h | D4q E4q F4h | E4q F4q G4h | G4q. A4e G4q F4q | E4q F4q G4h | D4h G4h | E4q C4h.",
            "C | C | G | C | C | C | G | C", 100.0),
        Song("cascabel", "Cascabel", "J. Pierpont, Jingle Bells (estribillo)",
            "E4q E4q E4h | E4q E4q E4h | E4q G4q C4q. D4e | E4w | F4q F4q F4q. F4e | F4q E4q E4q E4e E4e | E4q D4q D4q E4q | D4h G4h | E4q E4q E4h | E4q E4q E4h | E4q G4q C4q. D4e | E4w | F4q F4q F4q F4q | F4q E4q E4q E4e E4e | G4q G4q F4q D4q | C4w",
            "C | C | C | C | F | C | G | G | C | C | C | C | F | C | G | C", 112.0),
        Song("juanito", "Juanito pequeño", "Canción infantil alemana (Hänschen klein)",
            "G4q E4q E4h | F4q D4q D4h | C4q D4q E4q F4q | G4q G4q G4h | G4q E4q E4h | F4q D4q D4h | C4q E4q G4q G4q | C4w | D4q D4q D4q D4q | D4q E4q F4h | E4q E4q E4q E4q | E4q F4q G4h | G4q E4q E4h | F4q D4q D4h | C4q E4q G4q G4q | C4w",
            "C | G | C | C | C | G | C | C | G | G | C | C | C | G | C G | C", 104.0),
        Song("granja", "En la granja del viejo MacDonald", "Canción tradicional (Old MacDonald)",
            "C4q C4q C4q G3q | A3q A3q G3h | E4q E4q D4q D4q | C4h. G3q | C4q C4q C4q G3q | A3q A3q G3h | E4q E4q D4q D4q | C4w",
            "C | F C | C G | C | C | F C | C G | C", 108.0),
        Song("aura-lee", "Aura Lee", "G. R. Poulton (1861)",
            "G3q C4q B3q C4q | D4q A3q D4h | C4q B3q A3q B3q | C4w | G3q C4q B3q C4q | D4q A3q D4h | C4q B3q A3q B3q | C4w",
            "C | D G | G | C | C | D G | G | C", 84.0),
        Song("bollos", "Bollos calientes", "Canción tradicional inglesa (Hot Cross Buns)",
            "E4h D4h | C4w | E4h D4h | C4w | C4e C4e C4e C4e D4e D4e D4e D4e | E4h D4h | C4w",
            "C G | C | C G | C | C G | C G | C", 92.0),
        Song("tia-rhody", "Ve a decirle a la tía Rhody", "Canción tradicional estadounidense (Go Tell Aunt Rhody)",
            "E4h E4q D4q | C4h C4h | D4h D4q F4q | E4q D4q C4h | G4h G4q F4q | E4h E4h | D4q C4q D4q E4q | C4w",
            "C | C | G | C | C | C | G | C", 96.0),
        Song("santos", "Cuando los santos", "Canción tradicional afroamericana (When the Saints Go Marching In)",
            "rq C4q E4q F4q | G4w | rq C4q E4q F4q | G4w | rq C4q E4q F4q | G4h E4h | C4h E4h | D4w | rq E4q E4q D4q | C4h. C4q | E4h G4h | F4w | rq E4q F4q G4q | E4h C4h | D4w | C4w",
            "C | C | C | C | C | C | C | G | C | C | C | F | C | C | G | C", 108.0),
        Song("largo", "Largo de la Sinfonía del Nuevo Mundo", "A. Dvořák, Sinfonía n.º 9 (tema)",
            "E4h. G4q | G4w | E4h. D4q | C4w | D4q E4q G4q E4q | D4w | E4h. G4q | G4w | E4h. D4q | C4w | D4q E4q D4q C4q | C4w",
            "C | C | C | C | G | G | C | C | C | C | G | C", 66.0),
        Song("luz-luna-corta", "A la luz de la luna (primera parte)", "Canción tradicional francesa (Au clair de la lune)",
            "C4q C4q C4q D4q | E4h D4h | C4q E4q D4q D4q | C4w | C4q C4q C4q D4q | E4h D4h | C4q E4q D4q D4q | C4w",
            "C | C G | C G | C | C | C G | C G | C", 92.0),
        Song("patitos", "Mis patitos", "Canción infantil alemana (Alle meine Entchen)",
            "C4q D4q E4q F4q | G4h G4h | A4q A4q A4q A4q | G4w | A4q A4q A4q A4q | G4w | F4q F4q F4q F4q | E4h E4h | D4q D4q D4q D4q | C4w",
            "C | C | F | C | F | C | F | C | G | C", 100.0),
        Song("cucu", "Cucú, canta en el bosque", "Canción tradicional alemana (Kuckuck, Kuckuck, ruft's aus dem Wald)",
            "G4q E4q rq | G4q E4q rq | D4q C4q D4q | C4h rq | D4q D4q E4q | F4h D4q | E4q E4q F4q | G4h E4q | G4q E4q rq | G4q E4q rq | F4q E4q D4q | C4h rq",
            "C | C | G | C | G | G | C | C | C | C | G | C", 100.0, beatsPerMeasure = 3),
        Song("paso-gato", "Paso de gato", "PianoPRO",
            "C4q D4q Eb4q D4q | C4h G4h | G4q F#4q G4q E4q | C4w | C4q D4q Eb4q D4q | C4h G4h | G4q F#4q F4q D4q | C4w",
            "C | C | G | C | C | C | G | C", 84.0),
    ) + faciles()

    /**
     * Versiones sencillas para las primeras unidades: la misma canción sin las figuras que aún no se han enseñado
     * (sin corcheas en «Bollos calientes» y «Martinillo»; sin puntillo en el Himno y en «Cascabel»).
     */
    private fun faciles(): List<Song> {
        fun facil(id: String, title: String, origin: String, melody: String, chords: String, tempo: Double) = Song(id + FACIL, title, origin, melody, chords, tempo)
        val himno = "E4q E4q F4q G4q | G4q F4q E4q D4q | C4q C4q D4q E4q | E4q D4q D4h | E4q E4q F4q G4q | G4q F4q E4q D4q | C4q C4q D4q E4q | D4q C4q C4h"
        return listOf(
            facil("bollos", "Bollos calientes", "Canción tradicional inglesa (Hot Cross Buns)",
                "E4h D4h | C4w | E4h D4h | C4w | C4q C4q D4q D4q | E4h D4h | C4w", "C G | C | C G | C | C G | C G | C", 92.0),
            facil("himno-alegria", "Himno de la alegría", "L. van Beethoven, Sinfonía n.º 9 (tema)", himno, "C | C G | C | C G | C | C G | C | G C", 100.0),
            facil("himno-alegria-completo", "Himno de la alegría (completo)", "L. van Beethoven, Sinfonía n.º 9 (tema)",
                "$himno | D4q D4q E4q C4q | D4q E4e F4e E4q C4q | D4q E4e F4e E4q D4q | C4q D4q G3h | $himno",
                "C | C G | C | C G | C | C G | C | G C | G | G C | G | C G | C | C G | C | C G | C | C G | C | G C", 104.0),
            facil("martinillo", "Martinillo", "Canción tradicional francesa (Frère Jacques)",
                "C4q D4q E4q C4q | C4q D4q E4q C4q | E4q F4q G4h | E4q F4q G4h | G4q F4q E4q C4q | G4q F4q E4q C4q | C4q G4q C4h | C4q G4q C4h",
                "C | C | C | C | C | C | C | C", 100.0),
            facil("cascabel", "Cascabel", "J. Pierpont, Jingle Bells (estribillo)",
                "E4q E4q E4h | E4q E4q E4h | E4q G4q C4q D4q | E4w | F4q F4q F4q F4q | F4q E4q E4q E4e E4e | E4q D4q D4q E4q | D4h G4h | " +
                    "E4q E4q E4h | E4q E4q E4h | E4q G4q C4q D4q | E4w | F4q F4q F4q F4q | F4q E4q E4q E4e E4e | G4q G4q F4q D4q | C4w",
                "C | C | C | C | F | C | G | G | C | C | C | C | F | C | G | C", 112.0),
        )
    }
    const val FACIL = "-facil"

    fun song(id: String): Song = songs.firstOrNull { it.id == id } ?: ModernSongs.songs.firstOrNull { it.id == id } ?: throw IllegalArgumentException("Canción '$id' no existe")

    /** Notas (MIDI) que usa la melodía, ya transportada. */
    fun melodyPitches(songId: String, transpose: Int = 0): List<Int> {
        val s = song(songId)
        return SimpleNotation.parse(s.melody, Hand.RIGHT, s.beatsPerMeasure * 4.0 / s.beatUnit).map { it.pitch + transpose }
    }

    /**
     * true si la melodía cabe en una posición fija de cinco dedos (cinco teclas blancas seguidas,
     * sin desplazar la mano).
     */
    fun fitsFiveFinger(songId: String, transpose: Int = 0): Boolean {
        val ps = melodyPitches(songId, transpose).distinct()
        return ps.max() - ps.min() <= 7 && ps.size <= 5
    }

    /** Armadura según el transporte (solo tonos mayores habituales). */
    private fun fifthsFor(transpose: Int) = when (transpose.mod(12)) { 0 -> 0; 7 -> 1; 5 -> -1; 2 -> 2; 10 -> -2; else -> 0 }

    fun build(songId: String, arr: Arrangement, transpose: Int = 0): Score {
        val s = song(songId)
        val mBeats = s.beatsPerMeasure * 4.0 / s.beatUnit
        val melody = SimpleNotation.parse(s.melody, Hand.RIGHT, mBeats, velocity = 84).map { it.copy(pitch = it.pitch + transpose) }
        val notes: List<ScoreNote> = when (arr) {
            Arrangement.MD -> melody
            Arrangement.MI -> melody.map { it.copy(pitch = it.pitch - 12, hand = Hand.LEFT) }
            Arrangement.ALTERNAS -> melody.map { if ((it.startBeat / (2 * mBeats) + 1e-6).toInt() % 2 == 0) it else it.copy(pitch = it.pitch - 12, hand = Hand.LEFT) }
            else -> melody + accompaniment(s, arr, mBeats, melody.maxOf { it.startBeat + it.durationBeats }, transpose)
        }
        return Score(
            title = s.title, notes = notes.sortedWith(compareBy({ it.startBeat }, { it.pitch })),
            tempos = listOf(TempoChange(0.0, s.tempo)), beatsPerMeasureNum = s.beatsPerMeasure, beatUnit = s.beatUnit,
            keyFifths = fifthsFor(transpose),
            // El Largo se canta ligado de dos en dos compases
            marks = if (songId == "largo" && arr != Arrangement.ALTERNAS) notes.filter { it.hand == if (arr == Arrangement.MI) Hand.LEFT else Hand.RIGHT }
                .groupBy { (it.startBeat / (2 * mBeats) + 1e-6).toInt() }.values.flatMap { WrittenPiece.slurs(it) } else emptyList(),
        )
    }

    /** Raíz del acorde en la octava de la mano izquierda (entre Sol2 y Fa#3). */
    private fun chordTones(sym: String, transpose: Int, fixedPosition: Boolean): List<Int> {
        val m = Regex("^([A-G])([#b]?)(m?)(7?)$").find(sym.trim()) ?: throw IllegalArgumentException("Acorde '$sym'")
        val pc = (SimpleNotation.pitchOf(m.groupValues[1] + m.groupValues[2] + "3") - 48 + 12 + transpose).mod(12)
        // Bajo en posición fija (Do3-Si3): la izquierda no se mueve en las primeras piezas a dos manos
        val root = if (fixedPosition) 48 + pc else if (pc >= 7) 48 + pc - 12 else 48 + pc
        val third = if (m.groupValues[3] == "m") 3 else 4
        val tones = mutableListOf(root, root + third, root + 7)
        if (m.groupValues[4] == "7") tones += root + 10
        return tones
    }

    private fun accompaniment(s: Song, arr: Arrangement, mBeats: Double, end: Double, transpose: Int): List<ScoreNote> {
        val out = mutableListOf<ScoreNote>()
        val bars = s.chords.split('|').map { it.trim().split(Regex("\\s+")) }
        val v = 62
        bars.forEachIndexed { bi, chords ->
            val barStart = bi * mBeats
            val seg = mBeats / chords.size
            chords.forEachIndexed { ci, sym ->
                val st = barStart + ci * seg
                if (st >= end - 1e-6) return@forEachIndexed
                val len = minOf(seg, end - st)
                val t = chordTones(sym, transpose, arr == Arrangement.MJ_BAJO)
                when (arr) {
                    Arrangement.MJ_BAJO -> out += ScoreNote(t[0], st, len, v, Hand.LEFT)
                    Arrangement.MJ_QUINTAS -> { out += ScoreNote(t[0], st, len, v, Hand.LEFT); out += ScoreNote(t[2], st, len, v, Hand.LEFT) }
                    Arrangement.MJ_ACORDES -> {
                        // bajo en la parte fuerte y acorde en el resto de pulsos ("vals" en 3/4, "bajo-acorde" en 4/4)
                        var b = 0.0
                        while (b < len - 1e-6) {
                            if (b == 0.0) out += ScoreNote(t[0], st, 1.0, v, Hand.LEFT)
                            else t.drop(1).take(2).forEach { out += ScoreNote(it, st + b, 1.0, v - 6, Hand.LEFT) }
                            b += 1.0
                        }
                    }
                    Arrangement.MJ_ALBERTI -> {
                        val pat = listOf(t[0], t[2], t[1], t[2])
                        var b = 0.0; var i = 0
                        while (b < len - 1e-6) { out += ScoreNote(pat[i % 4], st + b, 0.5, v - 4, Hand.LEFT); b += 0.5; i++ }
                    }
                    else -> {}
                }
            }
        }
        return out
    }
}
