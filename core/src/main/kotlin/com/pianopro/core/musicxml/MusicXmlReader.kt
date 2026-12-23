package com.pianopro.core.musicxml

import com.pianopro.core.model.Hand
import com.pianopro.core.model.KeyChange
import com.pianopro.core.model.MeterChange
import com.pianopro.core.model.PedalSpan
import com.pianopro.core.model.Score
import com.pianopro.core.model.ScoreNote
import com.pianopro.core.model.TempoChange
import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Lector básico de MusicXML (score-partwise), comprimido (.mxl) o sin comprimir.
 * Soporta: notas, acordes, silencios, ligaduras de prolongación, backup/forward, pentagramas (1 = MD, 2 = MI),
 * cambios de compás iniciales, tempo (<sound tempo>) y pedal (<pedal type="start|stop">).
 * No despliega repeticiones.
 */
object MusicXmlReader {

    class MusicXmlException(msg: String) : Exception(msg)

    fun read(bytes: ByteArray, title: String = "Pieza"): Score {
        val xml = if (bytes.size > 2 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()) unzipMxl(bytes) else bytes
        val dbf = DocumentBuilderFactory.newInstance()
        dbf.isNamespaceAware = false
        dbf.isValidating = false
        runCatching { dbf.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false) }
        runCatching { dbf.setFeature("http://xml.org/sax/features/external-general-entities", false) }
        val doc = dbf.newDocumentBuilder().parse(ByteArrayInputStream(xml))
        val root = doc.documentElement
        if (root.tagName != "score-partwise") throw MusicXmlException("Solo se admite MusicXML 'score-partwise'")

        val parts = root.children("part")
        if (parts.isEmpty()) throw MusicXmlException("La partitura no tiene partes")

        val notes = mutableListOf<ScoreNote>()
        val tempos = mutableListOf<TempoChange>()
        val pedal = mutableListOf<PedalSpan>()
        var tsNum = 4; var tsDen = 4; var tsSet = false
        val meters = mutableListOf<MeterChange>()
        val keys = mutableListOf<KeyChange>()
        var pickup = 0.0
        var keyFifths: Int? = null; var keyMinor = false
        val workTitle = root.children("work").firstOrNull()?.children("work-title")?.firstOrNull()?.textContent
            ?: root.children("movement-title").firstOrNull()?.textContent

        parts.forEachIndexed { partIndex, part ->
            var divisions = 1.0
            var measureStart = 0.0
            var pedalDown: Double? = null
            val tieOpen = HashMap<Int, Int>() // pitch*10+staff -> index en notes
            var firstMeasure = true
            for (m in part.children("measure")) {
                var cursor = measureStart
                var lastStart = measureStart
                var maxPos = measureStart
                for (el in m.childElements()) {
                    when (el.tagName) {
                        "attributes" -> {
                            el.children("divisions").firstOrNull()?.let { divisions = it.textContent.trim().toDouble() }
                            el.children("key").firstOrNull()?.let { k -> if (keyFifths == null) {
                                keyFifths = k.children("fifths").firstOrNull()?.textContent?.trim()?.toIntOrNull()
                                keyMinor = k.children("mode").firstOrNull()?.textContent?.trim() == "minor"
                            } else if (partIndex == 0 && !firstMeasure) k.children("fifths").firstOrNull()?.textContent?.trim()?.toIntOrNull()?.let { f ->
                                keys += KeyChange(cursor, f, k.children("mode").firstOrNull()?.textContent?.trim() == "minor")
                            } }
                            el.children("time").firstOrNull()?.let { t ->
                                val n = t.children("beats").firstOrNull()?.textContent?.trim()?.split('+')?.mapNotNull { it.trim().toIntOrNull() }?.sum()?.takeIf { it > 0 } ?: 4
                                val d = t.children("beat-type").firstOrNull()?.textContent?.trim()?.toIntOrNull() ?: 4
                                if (!tsSet) {
                                    tsNum = n; tsDen = d
                                    tsSet = true
                                } else if (partIndex == 0 && !firstMeasure) {
                                    val cur = meters.lastOrNull()?.let { it.num to it.den } ?: (tsNum to tsDen)
                                    if (cur != (n to d)) meters += MeterChange(measureStart, n, d)
                                }
                            }
                        }
                        "direction" -> {
                            el.descendants("sound").forEach { s -> s.getAttribute("tempo").toDoubleOrNull()?.let { tempos += TempoChange(cursor, it) } }
                            el.descendants("pedal").forEach { p ->
                                when (p.getAttribute("type")) {
                                    "start" -> pedalDown = cursor
                                    "stop" -> { pedalDown?.let { pedal += PedalSpan(it, cursor) }; pedalDown = null }
                                    "change" -> { pedalDown?.let { pedal += PedalSpan(it, cursor) }; pedalDown = cursor }
                                }
                            }
                        }
                        "sound" -> el.getAttribute("tempo").toDoubleOrNull()?.let { tempos += TempoChange(cursor, it) }
                        "backup" -> cursor -= dur(el, divisions)
                        "forward" -> { cursor += dur(el, divisions); maxPos = maxOf(maxPos, cursor) }
                        "note" -> {
                            val d = if (el.children("grace").isNotEmpty()) 0.0 else dur(el, divisions)
                            val isChord = el.children("chord").isNotEmpty()
                            val start = if (isChord) lastStart else cursor
                            if (el.children("grace").isEmpty()) {
                                val pitchEl = el.children("pitch").firstOrNull()
                                if (pitchEl != null && el.children("rest").isEmpty()) {
                                    val midi = toMidi(pitchEl)
                                    val staff = el.children("staff").firstOrNull()?.textContent?.trim()?.toIntOrNull()
                                    val hand = when {
                                        staff == 2 -> Hand.LEFT
                                        staff == 1 -> Hand.RIGHT
                                        parts.size >= 2 && partIndex >= 1 -> Hand.LEFT
                                        else -> if (midi >= 60) Hand.RIGHT else Hand.LEFT
                                    }
                                    val ties = el.children("tie").map { it.getAttribute("type") }
                                    val key = midi * 10 + (staff ?: 0)
                                    val open = tieOpen[key]
                                    if ("stop" in ties && open != null) {
                                        val prev = notes[open]
                                        notes[open] = prev.copy(durationBeats = (start + d) - prev.startBeat)
                                        if ("start" !in ties) tieOpen.remove(key)
                                    } else {
                                        val finger = el.children("notations").flatMap { it.descendants("fingering") }
                                            .firstNotNullOfOrNull { f -> f.textContent?.trim()?.take(1)?.toIntOrNull()?.takeIf { it in 1..5 } }
                                        notes += ScoreNote(midi, start, d, 80, hand, finger)
                                        if ("start" in ties) tieOpen[key] = notes.lastIndex
                                    }
                                }
                                if (!isChord) { lastStart = cursor; cursor += d }
                            }
                            maxPos = maxOf(maxPos, cursor)
                        }
                    }
                }
                val length = maxPos - measureStart
                if (firstMeasure && partIndex == 0) {
                    val full = tsNum * 4.0 / tsDen
                    if (length > 0 && length < full - 1e-6 && m.getAttribute("implicit") == "yes") pickup = length
                    firstMeasure = false
                }
                measureStart = maxPos
            }
        }
        if (notes.isEmpty()) throw MusicXmlException("La partitura no contiene notas")
        val tempoList = tempos.sortedBy { it.beat }.distinctBy { it.beat }
            .let { if (it.isEmpty() || it.first().beat > 0) listOf(TempoChange(0.0, it.firstOrNull()?.bpm ?: 100.0)) + it else it }
        return Score(
            title = workTitle?.trim()?.ifBlank { null } ?: title,
            notes = notes.sortedWith(compareBy({ it.startBeat }, { it.pitch })),
            tempos = tempoList,
            beatsPerMeasureNum = tsNum, beatUnit = tsDen,
            pickupBeats = pickup,
            pedal = pedal,
            keyFifths = keyFifths, minor = keyMinor, keys = KeyPlan.changes(keyFifths, keyMinor, keys),
            meters = meters,
        )
    }

    private fun dur(el: Element, divisions: Double): Double =
        (el.children("duration").firstOrNull()?.textContent?.trim()?.toDoubleOrNull() ?: 0.0) / divisions

    private fun toMidi(p: Element): Int {
        val step = p.children("step").first().textContent.trim()
        val alter = p.children("alter").firstOrNull()?.textContent?.trim()?.toDoubleOrNull()?.toInt() ?: 0
        val octave = p.children("octave").first().textContent.trim().toInt()
        val base = when (step) { "C" -> 0; "D" -> 2; "E" -> 4; "F" -> 5; "G" -> 7; "A" -> 9; "B" -> 11; else -> 0 }
        return (octave + 1) * 12 + base + alter
    }

    private fun unzipMxl(bytes: ByteArray): ByteArray {
        val files = HashMap<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { z ->
            while (true) { val e = z.nextEntry ?: break; if (!e.isDirectory) files[e.name] = z.readBytes() }
        }
        val container = files["META-INF/container.xml"]?.toString(Charsets.UTF_8)
        val root = container?.let { Regex("full-path=\"([^\"]+)\"").find(it)?.groupValues?.get(1) }
        return root?.let { files[it] }
            ?: files.entries.firstOrNull { (k, _) -> (k.endsWith(".xml") || k.endsWith(".musicxml")) && !k.startsWith("META-INF") }?.value
            ?: throw MusicXmlException("El fichero .mxl no contiene MusicXML")
    }

    private fun Element.childElements(): List<Element> {
        val out = ArrayList<Element>()
        val nl = childNodes
        for (i in 0 until nl.length) { val n = nl.item(i); if (n.nodeType == Node.ELEMENT_NODE) out += n as Element }
        return out
    }
    private fun Element.children(tag: String) = childElements().filter { it.tagName == tag }
    private fun Element.descendants(tag: String): List<Element> {
        val nl = getElementsByTagName(tag); return (0 until nl.length).map { nl.item(it) as Element }
    }
}
