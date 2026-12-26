package com.pianopro.core.compose

import com.pianopro.core.eval.Performance
import com.pianopro.core.model.Hand
import com.pianopro.core.model.Score
import java.io.ByteArrayOutputStream

/**
 * Escribe una [Score] como fichero MIDI estándar (formato 1): una pista con el tempo, el compás y la armadura,
 * una pista para la mano derecha y otra para la izquierda (así, al volver a abrirlo, cada mano queda en su pentagrama),
 * el pedal de resonancia y el cifrado como texto.
 */
object MidiWriter {
    private const val PPQ = 480

    private class Ev(val tick: Long, val order: Int, val bytes: ByteArray)

    fun write(score: Score): ByteArray {
        val tracks = ArrayList<ByteArray>()

        // Pista 0: título, compás, armadura, tempos y cifrado
        val meta = ArrayList<Ev>()
        meta += Ev(0, 0, metaEv(0x03, score.title.toByteArray(Charsets.UTF_8)))
        meta += Ev(0, 1, metaEv(0x58, byteArrayOf(score.beatsPerMeasureNum.toByte(), log2(score.beatUnit).toByte(), 24, 8)))
        score.keyFifths?.let { meta += Ev(0, 2, metaEv(0x59, byteArrayOf(it.toByte(), (if (score.minor) 1 else 0).toByte()))) }
        for (k in score.keys) meta += Ev(tick(k.beat), 2, metaEv(0x59, byteArrayOf(k.fifths.toByte(), (if (k.minor) 1 else 0).toByte())))
        for (m in score.meters) meta += Ev(tick(m.beat), 1, metaEv(0x58, byteArrayOf(m.num.toByte(), log2(m.den).toByte(), 24, 8)))
        for (t in score.tempos) {
            val us = (60_000_000.0 / t.bpm).toLong().coerceIn(1, 0xFFFFFF)
            meta += Ev(tick(t.beat), 3, metaEv(0x51, byteArrayOf((us shr 16).toByte(), (us shr 8).toByte(), us.toByte())))
        }
        for (c in score.chords) meta += Ev(tick(c.beat), 4, metaEv(0x01, c.text.toByteArray(Charsets.UTF_8)))
        tracks += track(meta)

        for (hand in listOf(Hand.RIGHT, Hand.LEFT)) {
            val ns = score.notes.filter { it.hand == hand }
            if (ns.isEmpty()) continue
            val evs = ArrayList<Ev>()
            val name = if (hand == Hand.RIGHT) "Mano derecha" else "Mano izquierda"
            evs += Ev(0, 0, metaEv(0x03, name.toByteArray(Charsets.UTF_8)))
            evs += Ev(0, 1, byteArrayOf(0xC0.toByte(), 0))
            for (n in ns) {
                val on = tick(n.startBeat)
                val off = maxOf(on + 1, tick(n.startBeat + n.durationBeats) - 1)
                evs += Ev(on, 3, byteArrayOf(0x90.toByte(), n.pitch.coerceIn(0, 127).toByte(), n.velocity.coerceIn(1, 127).toByte()))
                evs += Ev(off, 2, byteArrayOf(0x80.toByte(), n.pitch.coerceIn(0, 127).toByte(), 0))
            }
            if (hand == Hand.RIGHT) for (p in score.pedal) {
                evs += Ev(tick(p.startBeat) + 10, 4, byteArrayOf(0xB0.toByte(), 64, 127))
                evs += Ev(maxOf(tick(p.startBeat) + 11, tick(p.endBeat) - 5), 1, byteArrayOf(0xB0.toByte(), 64, 0))
            }
            tracks += track(evs)
        }

        return file(tracks)
    }

    private fun file(tracks: List<ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        out.write("MThd".toByteArray(Charsets.ISO_8859_1))
        out.write(int32(6)); out.write(int16(1)); out.write(int16(tracks.size)); out.write(int16(PPQ))
        for (t in tracks) { out.write("MTrk".toByteArray(Charsets.ISO_8859_1)); out.write(int32(t.size)); out.write(t) }
        return out.toByteArray()
    }

    /**
     * Lo que ha tocado un alumno, tal cual: un tic del fichero es un milisegundo, así que conserva su velocidad, sus pausas, su fuerza y
     * su pedal. Las notas falladas ([wrong] = tecla y momento en que se pulsó) van en una pista aparte, «Fallos». Empieza en la primera nota.
     */
    fun performance(title: String, p: Performance, wrong: Set<Pair<Int, Double>>): ByteArray {
        val t0 = p.notes.minOfOrNull { it.onsetMs } ?: 0.0
        fun ms(t: Double) = Math.round(t - t0).coerceAtLeast(0)
        val us = PPQ * 1000   // una negra son PPQ milisegundos
        val tracks = arrayListOf(track(listOf(Ev(0, 0, metaEv(0x03, title.toByteArray(Charsets.UTF_8))),
            Ev(0, 3, metaEv(0x51, byteArrayOf((us shr 16).toByte(), (us shr 8).toByte(), us.toByte()))))))
        val (bad, good) = p.notes.partition { (it.pitch to it.onsetMs) in wrong }
        for ((name, ns, ch) in listOf(Triple("Interpretación", good, 0), Triple("Fallos", bad, 1))) {
            if (ns.isEmpty()) continue
            val evs = arrayListOf(Ev(0, 0, metaEv(0x03, name.toByteArray(Charsets.UTF_8))), Ev(0, 1, byteArrayOf((0xC0 or ch).toByte(), 0)))
            for (n in ns) {
                val on = ms(n.onsetMs)
                evs += Ev(on, 3, byteArrayOf((0x90 or ch).toByte(), n.pitch.coerceIn(0, 127).toByte(), n.velocity.coerceIn(1, 127).toByte()))
                evs += Ev(maxOf(on + 1, ms(n.offsetMs)), 2, byteArrayOf((0x80 or ch).toByte(), n.pitch.coerceIn(0, 127).toByte(), 0))
            }
            for (e in p.pedal) evs += Ev(ms(e.timeMs), 4, byteArrayOf((0xB0 or ch).toByte(), 64, if (e.down) 127 else 0))
            tracks += track(evs)
        }
        return file(tracks)
    }

    private fun tick(beat: Double): Long = Math.round(beat * PPQ).coerceAtLeast(0)
    private fun log2(d: Int): Int { var x = d; var r = 0; while (x > 1) { x /= 2; r++ }; return r }

    private fun metaEv(type: Int, data: ByteArray): ByteArray = byteArrayOf(0xFF.toByte(), type.toByte()) + vlq(data.size.toLong()) + data

    private fun track(evs: List<Ev>): ByteArray {
        val b = ByteArrayOutputStream()
        var last = 0L
        for (e in evs.sortedWith(compareBy({ it.tick }, { it.order }))) {
            b.write(vlq(e.tick - last)); b.write(e.bytes); last = e.tick
        }
        b.write(vlq(0)); b.write(byteArrayOf(0xFF.toByte(), 0x2F, 0))
        return b.toByteArray()
    }

    private fun vlq(v0: Long): ByteArray {
        var v = v0
        var buf = (v and 0x7F).toInt()
        val out = ArrayList<Byte>()
        while (true) { v = v shr 7; if (v == 0L) break; buf = (buf shl 8) or (((v and 0x7F).toInt()) or 0x80) }
        while (true) { out += (buf and 0xFF).toByte(); if (buf and 0x80 != 0) buf = buf shr 8 else break }
        return out.toByteArray()
    }
    private fun int32(v: Int) = byteArrayOf((v shr 24).toByte(), (v shr 16).toByte(), (v shr 8).toByte(), v.toByte())
    private fun int16(v: Int) = byteArrayOf((v shr 8).toByte(), v.toByte())
}
