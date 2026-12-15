package com.pianopro.core

import com.pianopro.core.fingering.AutoFingering
import com.pianopro.core.midi.MidiFileReader
import com.pianopro.core.model.Hand
import com.pianopro.core.model.pitchName
import java.io.File
import kotlin.test.Test

class FingeringDump {
    @Test fun dump() {
        val path = System.getenv("DUMP_MIDI") ?: return
        val s = MidiFileReader.read(File(path).readBytes(), "x")
        val f = AutoFingering.compute(s)
        println("DUMP compás ${s.beatsPerMeasureNum}/${s.beatUnit} pickup=${s.pickupBeats} tempo=${s.baseTempo}")
        for (m in 0..s.totalMeasures()) for (h in Hand.entries) {
            val ns = s.notes.filter { it.hand == h && s.measureOf(it.startBeat) == m }.sortedWith(compareBy({ it.startBeat }, { it.pitch }))
            if (ns.isEmpty()) continue
            val ev = ns.groupBy { Math.round(it.startBeat * 100) }.values.joinToString("  ") { g ->
                val b = g.first().startBeat
                "%.2f:".format(b) + g.joinToString("+") { pitchName(it.pitch) + "(" + "%.2f".format(it.durationBeats) + ")·" + f[it] }
            }
            println("DUMP m$m ${if (h == Hand.RIGHT) "MD" else "MI"}: $ev")
        }
    }
}

class FingeringLevelDump {
    @Test fun dump() {
        val path = System.getenv("DUMP_MIDI") ?: return
        val s = MidiFileReader.read(File(path).readBytes(), "x")
        val f = AutoFingering.compute(s)
        for (lv in listOf(com.pianopro.core.fingering.FingeringLevel.BASIC, com.pianopro.core.fingering.FingeringLevel.MEDIUM)) {
            val sel = com.pianopro.core.fingering.FingeringSelector.select(s, f, lv)
            println("LEVEL $lv: ${sel.size} de ${f.size}")
            for (m in 1..12) for (h in Hand.entries) {
                val ns = s.notes.filter { it.hand == h && s.measureOf(it.startBeat) == m }.sortedWith(compareBy({ it.startBeat }, { it.pitch }))
                if (ns.isNotEmpty()) println("LEVEL $lv m$m $h: " + ns.joinToString(" ") { pitchName(it.pitch) + (sel[it]?.let { "·$it" } ?: "") })
            }
        }
    }
}
