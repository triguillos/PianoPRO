package com.pianopro.core.musicxml

import com.pianopro.core.model.Hand
import com.pianopro.core.model.KeyChange
import com.pianopro.core.model.MeterChange
import com.pianopro.core.model.Score
import com.pianopro.core.model.ScoreNote
import com.pianopro.core.model.TempoChange
import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Lector del formato propio de MuseScore: .mscz (comprimido) o .mscx (sin comprimir), versiones 2, 3 y 4.
 * Lee notas, acordes, silencios, puntillos, tresillos, ligaduras de prolongación, varias voces, compases
 * irregulares (anacrusa), cambios de compás, armadura y tempo. Las notas de adorno y la percusión se ignoran.
 * Mano: en un instrumento de dos pentagramas (piano) el de arriba es la derecha y el de abajo la izquierda;
 * si cada pentagrama es un instrumento, va a la izquierda el que empieza en clave de fa.
 * No despliega repeticiones (igual que el lector de MusicXML).
 */
object MscxReader {

    class MscxException(msg: String) : Exception(msg)

    /** true si [bytes] es un .mscz (zip con un .mscx dentro) o un .mscx. */
    fun looksLikeMuseScore(bytes: ByteArray): Boolean {
        if (bytes.size > 2 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()) {
            return runCatching {
                ZipInputStream(ByteArrayInputStream(bytes)).use { z ->
                    generateSequence { z.nextEntry }.any { it.name.lowercase().endsWith(".mscx") }
                }
            }.getOrDefault(false)
        }
        val head = String(bytes, 0, minOf(bytes.size, 600), Charsets.UTF_8)
        return head.contains("<museScore")
    }

    fun read(bytes: ByteArray, title: String = "Pieza"): Score {
        val xml = if (bytes.size > 2 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()) unzip(bytes) else bytes
        val dbf = DocumentBuilderFactory.newInstance()
        dbf.isNamespaceAware = false
        dbf.isValidating = false
        runCatching { dbf.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false) }
        runCatching { dbf.setFeature("http://xml.org/sax/features/external-general-entities", false) }
        val doc = dbf.newDocumentBuilder().parse(ByteArrayInputStream(xml))
        val root = doc.documentElement
        if (root.tagName != "museScore") throw MscxException("No es una partitura de MuseScore")
        val score = root.kids("Score").firstOrNull() ?: throw MscxException("La partitura de MuseScore está vacía")
        val division = score.kids("Division").firstOrNull()?.textContent?.trim()?.toDoubleOrNull() ?: 480.0

        // Qué pentagramas hay, a qué instrumento pertenecen y cuáles son de percusión
        data class StaffInfo(val hand: Hand?, val drums: Boolean)
        val staffInfo = HashMap<String, StaffInfo>()
        for (part in score.kids("Part")) {
            val staves = part.kids("Staff")
            val instr = part.kids("Instrument").firstOrNull()
            val drums = instr?.kids("useDrumset")?.firstOrNull()?.textContent?.trim() == "1" ||
                staves.any { st -> st.kids("StaffType").any { it.getAttribute("group") == "percussion" } }
            staves.forEachIndexed { i, st ->
                val hand = if (staves.size >= 2) (if (i == 0) Hand.RIGHT else Hand.LEFT) else null
                staffInfo[st.getAttribute("id")] = StaffInfo(hand, drums)
            }
        }

        val workTitle = score.kids("metaTag").firstOrNull { it.getAttribute("name") == "workTitle" }?.textContent?.trim()?.ifBlank { null }
            ?: titleFromFrames(score)

        val notes = mutableListOf<ScoreNote>()
        val tempos = mutableListOf<TempoChange>()
        val meters = mutableListOf<MeterChange>()
        val keys = mutableListOf<KeyChange>()
        var tsNum = 4; var tsDen = 4; var tsSet = false
        var pickup = 0.0
        var keyFifths: Int? = null; var keyMinor = false

        // Los pentagramas con música son los <Staff> hijos directos de <Score> (los de <Part> son solo la definición)
        val musicStaves = score.kids("Staff")
        musicStaves.forEachIndexed { staffIndex, staff ->
            val info = staffInfo[staff.getAttribute("id")] ?: StaffInfo(null, false)
            if (info.drums) return@forEachIndexed
            var hand = info.hand
            var curNum = 4; var curDen = 4
            var measureStart = 0.0
            val tieOpen = HashMap<Int, Int>() // tono -> índice en notes de la nota que sigue ligada
            var firstMeasure = true
            for (m in staff.kids("Measure")) {
                // En la versión 2 las voces no van separadas: los elementos cuelgan del compás directamente
                val voices = m.kids("voice").ifEmpty { listOf(m) }
                // Compás y armadura (vienen al principio de la primera voz)
                for (el in voices.first().elems()) when (el.tagName) {
                    "TimeSig" -> {
                        val n = el.kids("sigN").firstOrNull()?.textContent?.trim()?.toIntOrNull()
                        val d = el.kids("sigD").firstOrNull()?.textContent?.trim()?.toIntOrNull()
                        if (n != null && d != null && n > 0 && d > 0) {
                            curNum = n; curDen = d
                            if (staffIndex == 0) {
                                if (!tsSet) { tsNum = n; tsDen = d; tsSet = true }
                                else {
                                    val prev = meters.lastOrNull()?.let { it.num to it.den } ?: (tsNum to tsDen)
                                    if (prev != (n to d)) meters += MeterChange(measureStart, n, d)
                                }
                            }
                        }
                    }
                    "KeySig" -> {
                        val f = (el.kids("concertKey").firstOrNull() ?: el.kids("accidental").firstOrNull() ?: el.kids("key").firstOrNull())
                            ?.textContent?.trim()?.toIntOrNull()
                        val m = el.kids("mode").firstOrNull()?.textContent?.trim() == "minor"
                        if (keyFifths == null) { keyFifths = f; keyMinor = m }
                        else if (staffIndex == 0 && !firstMeasure && f != null) keys += KeyChange(measureStart, f, m)
                    }
                    "Clef" -> if (hand == null && firstMeasure) {
                        val t = (el.kids("concertClefType").firstOrNull() ?: el.kids("subtype").firstOrNull())?.textContent?.trim().orEmpty()
                        hand = if (t.startsWith("F")) Hand.LEFT else Hand.RIGHT
                    }
                }
                val nominal = curNum * 4.0 / curDen
                val len = m.getAttribute("len").takeIf { it.isNotBlank() }?.let { frac(it) } ?: nominal
                for (v in voices) {
                    var cursor = measureStart
                    val tupletStack = ArrayList<Double>()
                    val tupletById = HashMap<String, Double>()
                    for (el in v.elems()) when (el.tagName) {
                        "tick" -> el.textContent.trim().toDoubleOrNull()?.let { cursor = it / division }
                        "location" -> el.kids("fractions").firstOrNull()?.textContent?.trim()?.let { cursor += frac(it) }
                        "Tempo" -> el.kids("tempo").firstOrNull()?.textContent?.trim()?.toDoubleOrNull()?.let {
                            if (staffIndex == 0 || tempos.none { t -> kotlin.math.abs(t.beat - cursor) < 1e-6 }) tempos += TempoChange(cursor, it * 60.0)
                        }
                        "Tuplet" -> {
                            val normal = el.kids("normalNotes").firstOrNull()?.textContent?.trim()?.toDoubleOrNull()
                            val actual = el.kids("actualNotes").firstOrNull()?.textContent?.trim()?.toDoubleOrNull()
                            if (normal != null && actual != null && actual > 0) {
                                val r = normal / actual
                                val outer = tupletStack.lastOrNull() ?: 1.0
                                tupletStack += r * outer
                                el.getAttribute("id").takeIf { it.isNotBlank() }?.let { tupletById[it] = r }
                            }
                        }
                        "endTuplet" -> if (tupletStack.isNotEmpty()) tupletStack.removeAt(tupletStack.lastIndex)
                        "Rest", "Chord" -> {
                            if (el.kids("acciaccatura").isNotEmpty() || el.kids("appoggiatura").isNotEmpty() ||
                                el.elems().any { it.tagName.startsWith("grace") }) continue
                            val type = el.kids("durationType").firstOrNull()?.textContent?.trim() ?: "quarter"
                            val dots = el.kids("dots").firstOrNull()?.textContent?.trim()?.toIntOrNull() ?: 0
                            val ratio = el.kids("Tuplet").firstOrNull()?.textContent?.trim()?.let { tupletById[it] }
                                ?: tupletStack.lastOrNull() ?: 1.0
                            val d = if (type == "measure")
                                el.kids("duration").firstOrNull()?.textContent?.trim()?.let { frac(it) } ?: len
                            else baseLen(type) * (2.0 - 1.0 / (1 shl dots)) * ratio
                            if (el.tagName == "Chord") for (n in el.kids("Note")) {
                                val pitch = n.kids("pitch").firstOrNull()?.textContent?.trim()?.toIntOrNull() ?: continue
                                val h = hand ?: if (pitch >= 60) Hand.RIGHT else Hand.LEFT
                                val tiesOn = n.kids("Tie").isNotEmpty() ||
                                    n.kids("Spanner").any { it.getAttribute("type") == "Tie" && it.kids("next").isNotEmpty() }
                                val open = tieOpen[pitch]
                                if (open != null && kotlin.math.abs(notes[open].startBeat + notes[open].durationBeats - cursor) < 1e-3) {
                                    val prev = notes[open]
                                    notes[open] = prev.copy(durationBeats = cursor + d - prev.startBeat)
                                    if (!tiesOn) tieOpen.remove(pitch)
                                } else {
                                    tieOpen.remove(pitch)
                                    val finger = n.kids("Fingering").firstNotNullOfOrNull { f ->
                                        f.kids("text").firstOrNull()?.textContent?.trim()?.take(1)?.toIntOrNull()?.takeIf { it in 1..5 }
                                    }
                                    notes += ScoreNote(pitch, cursor, d, 80, h, finger)
                                    if (tiesOn) tieOpen[pitch] = notes.lastIndex
                                }
                            }
                            cursor += d
                        }
                    }
                }
                if (firstMeasure && staffIndex == 0 && len < nominal - 1e-6 && len > 0) pickup = len
                firstMeasure = false
                measureStart += len
            }
        }
        if (notes.isEmpty()) throw MscxException("La partitura de MuseScore no contiene notas")
        val tempoList = tempos.sortedBy { it.beat }.distinctBy { it.beat }
            .let { if (it.isEmpty() || it.first().beat > 0) listOf(TempoChange(0.0, it.firstOrNull()?.bpm ?: 100.0)) + it else it }
        return Score(
            title = workTitle ?: title,
            notes = notes.sortedWith(compareBy({ it.startBeat }, { it.pitch })),
            tempos = tempoList,
            beatsPerMeasureNum = tsNum, beatUnit = tsDen,
            pickupBeats = pickup,
            keyFifths = keyFifths, minor = keyMinor, keys = KeyPlan.changes(keyFifths, keyMinor, keys),
            meters = meters,
        )
    }

    /** Título escrito en el marco de arriba de la partitura (si no viene en los metadatos). */
    private fun titleFromFrames(score: Element): String? {
        val staff = score.kids("Staff").firstOrNull() ?: return null
        for (box in staff.kids("VBox")) for (t in box.kids("Text")) {
            val style = t.kids("style").firstOrNull()?.textContent?.trim()
            if (style == "Title" || style == "title") {
                return t.kids("text").firstOrNull()?.textContent?.replace(Regex("\\s+"), " ")?.trim()?.ifBlank { null }
            }
        }
        return null
    }

    private fun baseLen(type: String): Double = when (type) {
        "long" -> 16.0; "breve" -> 8.0; "whole" -> 4.0; "half" -> 2.0; "quarter" -> 1.0; "eighth" -> 0.5
        "16th" -> 0.25; "32nd" -> 0.125; "64th" -> 0.0625; "128th" -> 0.03125; "256th" -> 0.015625
        else -> 1.0
    }

    /** «3/4» en negras (3/4 de redonda = 3 negras). */
    private fun frac(s: String): Double {
        val p = s.split('/')
        val n = p[0].trim().toDoubleOrNull() ?: return 0.0
        val d = p.getOrNull(1)?.trim()?.toDoubleOrNull() ?: 1.0
        return if (d == 0.0) 0.0 else n * 4.0 / d
    }

    private fun unzip(bytes: ByteArray): ByteArray {
        var found: ByteArray? = null
        ZipInputStream(ByteArrayInputStream(bytes)).use { z ->
            while (true) {
                val e = z.nextEntry ?: break
                if (!e.isDirectory && e.name.lowercase().endsWith(".mscx") && !e.name.contains('/')) { found = z.readBytes(); break }
                if (!e.isDirectory && e.name.lowercase().endsWith(".mscx") && found == null) found = z.readBytes()
            }
        }
        return found ?: throw MscxException("El fichero .mscz no contiene ninguna partitura")
    }

    private fun Element.elems(): List<Element> {
        val out = ArrayList<Element>()
        val nl = childNodes
        for (i in 0 until nl.length) { val n = nl.item(i); if (n.nodeType == Node.ELEMENT_NODE) out += n as Element }
        return out
    }
    private fun Element.kids(tag: String) = elems().filter { it.tagName == tag }
}
