package com.pianopro.core.midi

import com.pianopro.core.model.Hand
import com.pianopro.core.model.KeyChange
import com.pianopro.core.model.MeterChange
import com.pianopro.core.musicxml.KeyPlan
import com.pianopro.core.model.PedalSpan
import com.pianopro.core.model.Score
import com.pianopro.core.model.ScoreNote
import com.pianopro.core.model.TempoChange
import kotlin.math.abs

/**
 * Lector de ficheros MIDI estándar (SMF formato 0 y 1).
 * Convierte el fichero en una [Score] con posiciones en negras.
 * Asigna manos: si hay dos o más pistas con notas, la de tono medio más agudo es la mano derecha;
 * si solo hay una pista, divide por el Do central.
 */
object MidiFileReader {
    /** Nombres de pista que usa PianoPRO al guardar un MIDI (ver compose.MidiWriter). */
    const val HAND_RIGHT = "Mano derecha"
    const val HAND_LEFT = "Mano izquierda"

    class MidiFormatException(msg: String) : Exception(msg)

    private class Reader(val b: ByteArray) {
        var pos = 0
        fun u8(): Int { if (pos >= b.size) throw MidiFormatException("Fin de fichero inesperado"); return b[pos++].toInt() and 0xFF }
        fun u16() = (u8() shl 8) or u8()
        fun u32() = (u8() shl 24) or (u8() shl 16) or (u8() shl 8) or u8()
        fun str4() = String(CharArray(4) { u8().toChar() })
        fun vlq(): Int { var v = 0; for (i in 0 until 4) { val c = u8(); v = (v shl 7) or (c and 0x7F); if (c and 0x80 == 0) return v }; return v }
    }

    internal data class RawNote(val track: Int, val channel: Int, val pitch: Int, val startTick: Long, val endTick: Long, val vel: Int)

    fun read(bytes: ByteArray, title: String = "Pieza"): Score {
        val r = Reader(bytes)
        // Algunos ficheros llevan cabecera RIFF (RMID)
        if (bytes.size > 20 && String(bytes, 0, 4, Charsets.ISO_8859_1) == "RIFF") {
            val idx = indexOf(bytes, "MThd".toByteArray())
            if (idx < 0) throw MidiFormatException("RMID sin cabecera MThd")
            r.pos = idx
        }
        if (r.str4() != "MThd") throw MidiFormatException("No es un fichero MIDI")
        val hlen = r.u32()
        r.u16() // formato
        val ntracks = r.u16()
        val division = r.u16()
        r.pos += hlen - 6
        if (division and 0x8000 != 0) throw MidiFormatException("Formato de tiempo SMPTE no soportado")
        val ppq = division.toDouble()

        val notes = mutableListOf<RawNote>()
        val tempos = mutableListOf<Pair<Long, Double>>()
        val tsEvents = mutableListOf<Triple<Long, Int, Int>>()
        /** Armaduras: pulso (en ticks), quintas y si es menor. */
        val keyEvents = mutableListOf<Triple<Long, Int, Boolean>>()
        val pedalEvents = mutableListOf<Pair<Long, Boolean>>()
        var lastTick = 0L
        /** Nombre de cada pista («Mano derecha» / «Mano izquierda» en los MIDI que escribe PianoPRO). */
        val trackNames = HashMap<Int, String>()

        for (t in 0 until ntracks) {
            if (r.pos + 8 > bytes.size) break
            val id = r.str4()
            val len = r.u32()
            val end = r.pos + len
            if (id != "MTrk") { r.pos = end; continue }
            var tick = 0L
            var running = 0
            val open = HashMap<Int, ArrayDeque<Pair<Long, Int>>>() // key channel*128+pitch
            while (r.pos < end) {
                tick += r.vlq()
                var status = r.u8()
                if (status < 0x80) { r.pos--; status = running } else if (status < 0xF0) running = status
                when {
                    status == 0xFF -> {
                        val type = r.u8(); val l = r.vlq(); val start = r.pos
                        when (type) {
                            0x51 -> if (l >= 3) { val us = (r.u8() shl 16) or (r.u8() shl 8) or r.u8(); tempos += tick to 60_000_000.0 / us }
                            0x58 -> if (l >= 2) { val nn = r.u8(); val dd = 1 shl r.u8(); tsEvents += Triple(tick, nn, dd) }
                            0x59 -> if (l >= 2) { val f = r.u8().toByte().toInt(); val m = r.u8() == 1; if (f in -7..7) keyEvents += Triple(tick, f, m) }
                            0x03 -> if (tick == 0L && l in 1..64) trackNames[t] = String(bytes, r.pos, l, Charsets.UTF_8)
                        }
                        r.pos = start + l
                    }
                    status == 0xF0 || status == 0xF7 -> { val l = r.vlq(); r.pos += l }
                    else -> {
                        val cmd = status and 0xF0; val ch = status and 0x0F
                        when (cmd) {
                            0x80, 0x90 -> {
                                val p = r.u8(); val v = r.u8()
                                val key = ch * 128 + p
                                if (cmd == 0x90 && v > 0) {
                                    open.getOrPut(key) { ArrayDeque() }.addLast(tick to v)
                                } else {
                                    val q = open[key]
                                    if (q != null && q.isNotEmpty()) {
                                        val (st, vel) = q.removeFirst()
                                        notes += RawNote(t, ch, p, st, tick, vel)
                                    }
                                }
                            }
                            0xA0, 0xB0, 0xE0 -> { val c1 = r.u8(); val c2 = r.u8(); if (cmd == 0xB0 && c1 == 64) pedalEvents += tick to (c2 >= 64) }
                            0xC0, 0xD0 -> r.u8()
                        }
                    }
                }
            }
            // Notas sin note-off: cerrar al final de pista
            open.forEach { (key, q) -> q.forEach { (st, vel) -> notes += RawNote(t, key / 128, key % 128, st, maxOf(tick, st + 1), vel) } }
            lastTick = maxOf(lastTick, tick)
            r.pos = end
        }
        // Ignorar canal 10 (percusión)
        val melodic = notes.filter { it.channel != 9 }
        if (melodic.isEmpty()) throw MidiFormatException("El fichero no contiene notas")

        // Compás y anacrusa: MuseScore exporta la anacrusa como un primer compás corto (p. ej. 1/8 y luego 3/4).
        // Varios eventos en el mismo tick: vale el último.
        val tsSorted = tsEvents.sortedBy { it.first }.reversed().distinctBy { it.first }.reversed()
            .filter { it.second > 0 && it.third > 0 }
        var tsNum = tsSorted.firstOrNull()?.second ?: 4
        var tsDen = tsSorted.firstOrNull()?.third ?: 4
        var pickup = 0.0
        var changes = if (tsSorted.isNotEmpty() && tsSorted[0].first == 0L) tsSorted.drop(1) else tsSorted
        if (tsSorted.size >= 2 && tsSorted[0].first == 0L) {
            val (t1, n1, d1) = tsSorted[1]
            val firstLen = tsNum * 4.0 / tsDen
            val secondLen = n1 * 4.0 / d1
            // Solo es anacrusa si el compás corto va seguido del compás "de verdad" de la pieza (el que más dura),
            // no de un compás irregular suelto (p. ej. 4/4, 19/16, 4/4…).
            val endTick = melodicEnd(notes)
            val main = dominantMeter(tsSorted, endTick)
            if (kotlin.math.abs(t1 / ppq - firstLen) < 1e-6 && firstLen < secondLen - 1e-6 && main == (n1 to d1)) {
                pickup = firstLen; tsNum = n1; tsDen = d1; changes = tsSorted.drop(2)
            }
        }
        val meters = mutableListOf<MeterChange>()
        var curMeter = tsNum to tsDen
        for ((tk, n, d) in changes) {
            if ((n to d) == curMeter) continue
            meters += MeterChange(tk / ppq, n, d); curMeter = n to d
        }

        // En el mismo tick puede haber una armadura por pista, y la de un instrumento transpositor es otra: vale la que más se repite
        val keys = keyEvents.groupBy { it.first }.toSortedMap().map { (tk, l) ->
            val f = l.groupingBy { it.second }.eachCount().maxBy { it.value }.key
            KeyChange(tk / ppq, f, l.first { it.second == f }.third)
        }
        val firstKey = keys.firstOrNull()

        // Si todas las pistas con notas dicen de qué mano son (MIDI de PianoPRO), se respeta; si no, se deduce
        val named = melodic.map { it.track }.distinct().associateWith { trackNames[it] }
        val own = named.values.all { it == HAND_RIGHT || it == HAND_LEFT }
        val hands = if (own)
            melodic.map { if (named[it.track] == HAND_LEFT) Hand.LEFT else Hand.RIGHT }
            else assignHands(melodic, ppq)
        val scoreNotes = melodic.mapIndexed { i, n ->
            ScoreNote(n.pitch, n.startTick / ppq, (n.endTick - n.startTick) / ppq, n.vel, hands[i])
        }.sortedWith(compareBy({ it.startBeat }, { it.pitch }))

        val tempoList = tempos.sortedBy { it.first }.map { TempoChange(it.first / ppq, it.second) }
            // Varios cambios en el mismo instante: vale el último (como en cualquier secuenciador)
            .reversed().distinctBy { it.beat }.reversed()
            .let { if (it.isEmpty() || it.first().beat > 0) listOf(TempoChange(0.0, it.firstOrNull()?.bpm ?: 120.0)) + it else it }
            // Un 120 solo en la anacrusa es el valor de fábrica del MIDI, no el tempo de la obra: vale el que viene después
            .let { l -> if (l.size > 1 && Math.abs(l[0].bpm - 120.0) < 0.01 && l[1].beat < 4.0 && l[1].bpm < l[0].bpm) listOf(TempoChange(0.0, l[1].bpm)) + l.drop(2) else l }

        val pedal = mutableListOf<PedalSpan>()
        var downAt: Long? = null
        for ((tk, down) in pedalEvents.sortedBy { it.first }) {
            if (down && downAt == null) downAt = tk
            else if (!down && downAt != null) { pedal += PedalSpan(downAt / ppq, tk / ppq); downAt = null }
        }
        downAt?.let { pedal += PedalSpan(it / ppq, lastTick / ppq) }

        // Anacrusa: si la primera nota no empieza en 0 y el silencio previo no es múltiplo del compás,
        // no hacemos nada (LilyPond ya escribe la anacrusa con el desplazamiento correcto con \partial).
        val score = Score(
            title = title,
            notes = scoreNotes,
            tempos = tempoList,
            beatsPerMeasureNum = tsNum,
            beatUnit = tsDen,
            pickupBeats = pickup,
            pedal = pedal,
            keyFifths = firstKey?.fifths,
            minor = firstKey?.minor ?: false,
            meters = meters,
            keys = KeyPlan.changes(firstKey?.fifths, firstKey?.minor ?: false, keys.drop(1)),
        )
        return if (own) KeyPlan.fixOwn(score) else score
    }

    private fun assignHands(notes: List<RawNote>, ppq: Double): List<Hand> {
        // Agrupamos por (pista, canal)
        val groups = notes.groupBy { it.track * 16 + it.channel }
        if (groups.size >= 2) {
            val avg = groups.mapValues { (_, l) -> l.map { it.pitch }.average() }
            val sorted = avg.entries.sortedByDescending { it.value }
            val right = sorted.first().key
            // Si hay más de dos grupos, los que tienen media >= 60 van a la derecha
            return notes.map { n ->
                val k = n.track * 16 + n.channel
                when {
                    k == right -> Hand.RIGHT
                    sorted.size == 2 -> Hand.LEFT
                    (avg[k] ?: 0.0) >= 60.0 -> Hand.RIGHT
                    else -> Hand.LEFT
                }
            }
        }
        return splitSingleTrack(notes, maxOf(1L, (ppq / 16).toLong()))
    }

    /**
     * Reparto de manos para un MIDI de una sola pista: en cada ataque (notas que empiezan juntas) se busca el punto de corte
     * que deja cada mano dentro de una abertura tocable (una novena) y más cerca de donde estaba esa mano,
     * en vez de cortar siempre por el Do central.
     */
    internal fun splitSingleTrack(notes: List<RawNote>, tol: Long): List<Hand> {
        val out = Array(notes.size) { Hand.RIGHT }
        if (notes.isEmpty()) return out.toList()
        val order = notes.indices.sortedWith(compareBy({ notes[it].startTick }, { notes[it].pitch }))
        var rC = 67.0; var lC = 50.0
        val held = mutableListOf<Triple<Long, Int, Hand>>()   // (fin, tono, mano)
        var i = 0
        while (i < order.size) {
            var j = i
            while (j + 1 < order.size && notes[order[j + 1]].startTick - notes[order[i]].startTick <= tol) j++
            val idx = order.subList(i, j + 1).sortedBy { notes[it].pitch }
            val ps = idx.map { notes[it].pitch }
            val t0 = notes[order[i]].startTick
            // Notas que cada mano aún tiene pulsadas: la mano tiene que llegar a ellas y a las nuevas a la vez
            held.removeAll { it.first <= t0 + tol }
            val heldL = held.filter { it.third == Hand.LEFT }.map { it.second }
            val heldR = held.filter { it.third == Hand.RIGHT }.map { it.second }
            var bestK = 0; var bestCost = Double.MAX_VALUE
            for (k in 0..ps.size) {           // ps[0 until k] -> MI, ps[k until n] -> MD
                val left = ps.subList(0, k); val right = ps.subList(k, ps.size)
                var cost = 0.0
                if (left.isNotEmpty()) {
                    val span = left.max() - left.min()
                    if (span > 14) cost += 50.0 * (span - 14)
                    // Con lo que la mano aún mantiene: penaliza menos (puede soltarlo o sujetarlo el pedal)
                    val all = left + heldL; val spanHeld = all.max() - all.min()
                    if (spanHeld > 14) cost += 4.0 * (spanHeld - maxOf(14, span))
                    cost += left.sumOf { abs(it - lC) } * 0.6
                    if (heldR.isNotEmpty() && left.max() > heldR.min()) cost += 30.0   // cruzar por debajo de la otra mano
                }
                if (right.isNotEmpty()) {
                    val span = right.max() - right.min()
                    if (span > 14) cost += 50.0 * (span - 14)
                    // Con lo que la mano aún mantiene: penaliza menos (puede soltarlo o sujetarlo el pedal)
                    val all = right + heldR; val spanHeld = all.max() - all.min()
                    if (spanHeld > 14) cost += 4.0 * (spanHeld - maxOf(14, span))
                    cost += right.sumOf { abs(it - rC) } * 0.6
                    if (heldL.isNotEmpty() && right.min() < heldL.max()) cost += 30.0
                }
                // Tendencia natural: agudos a la derecha, graves a la izquierda
                cost += left.count { it >= 64 } * 4.0 + right.count { it < 55 } * 4.0
                if (cost < bestCost) { bestCost = cost; bestK = k }
            }
            idx.forEachIndexed { n, id -> held += Triple(notes[id].endTick, notes[id].pitch, if (n < bestK) Hand.LEFT else Hand.RIGHT) }
            idx.forEachIndexed { n, id -> out[id] = if (n < bestK) Hand.LEFT else Hand.RIGHT }
            if (bestK > 0) lC = lC * 0.5 + ps.subList(0, bestK).average() * 0.5
            if (bestK < ps.size) rC = rC * 0.5 + ps.subList(bestK, ps.size).average() * 0.5
            // Las manos no se cruzan ni se juntan demasiado
            if (rC - lC < 7) { val mid = (rC + lC) / 2; rC = mid + 3.5; lC = mid - 3.5 }
            i = j + 1
        }
        return out.toList()
    }

    private fun melodicEnd(notes: List<RawNote>): Long = notes.filter { it.channel != 9 }.maxOfOrNull { it.endTick } ?: 0L

    /** Compás que ocupa más tiempo de la pieza. */
    private fun dominantMeter(ts: List<Triple<Long, Int, Int>>, endTick: Long): Pair<Int, Int> {
        val dur = HashMap<Pair<Int, Int>, Long>()
        ts.forEachIndexed { i, (tk, n, d) ->
            val until = if (i + 1 < ts.size) ts[i + 1].first else maxOf(endTick, tk)
            dur.merge(n to d, maxOf(0L, until - tk), Long::plus)
        }
        return dur.maxByOrNull { it.value }?.key ?: (4 to 4)
    }

    private fun indexOf(hay: ByteArray, needle: ByteArray): Int {
        outer@ for (i in 0..hay.size - needle.size) { for (j in needle.indices) if (hay[i + j] != needle[j]) continue@outer; return i }
        return -1
    }
}
