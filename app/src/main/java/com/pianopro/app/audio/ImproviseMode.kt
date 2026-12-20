package com.pianopro.app.audio

import com.pianopro.core.compose.ComposeStyle
import com.pianopro.core.compose.Improviser
import com.pianopro.core.compose.Key
import com.pianopro.core.compose.N
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Improvisación: la app toca sola, sin fin, en el estilo elegido (ver core/compose/Improviser). Va escribiendo la
 * música sección a sección un par de compases antes de tocarla, así que los cambios de estilo, tonalidad o energía
 * entran en la sección siguiente y el tempo cambia al momento. No se guarda nada: es para escuchar o tocar encima.
 */
class ImproviseMode(private val player: Player) {

    data class Status(
        val playing: Boolean = false,
        val ending: Boolean = false,
        val section: String = "",
        val chord: String = "",
        val key: String = "",
        val style: String = "",
        val bar: Int = 0,
    )

    private val _status = MutableStateFlow(Status())
    val status: StateFlow<Status> = _status

    private var job: Job? = null
    @Volatile private var improviser: Improviser? = null
    @Volatile var bpm: Double = 100.0
        set(v) { field = v.coerceIn(40.0, 220.0); tempoChanged = true }
    @Volatile private var tempoChanged = false
    @Volatile private var wantEnd = false

    private data class Ev(val beat: Double, val on: Boolean, val pitch: Int, val vel: Int)

    fun start(scope: CoroutineScope, style: ComposeStyle, key: Key?, bpm: Double, out: Output, energy: Int) {
        stop()
        player.stop()
        val imp = Improviser(style, key).also { it.energyLevel = energy }
        improviser = imp
        this.bpm = bpm
        wantEnd = false
        job = scope.launch(Dispatchers.Default) {
            val evs = ArrayList<Ev>()
            val chords = ArrayList<Pair<Double, String>>()
            val sections = ArrayList<Triple<Double, String, String>>()   // inicio, sección, tonalidad
            var written = 0.0           // hasta dónde hay música escrita (pulsos)
            var finalBeat = Double.MAX_VALUE
            fun add(c: Improviser.Chunk) {
                for (n in c.notes) addNote(evs, n)
                for (h in c.chords) chords += h.start to h.harm.name
                sections += Triple(c.from, c.section, c.key.name)
                written = c.to
            }
            add(imp.next())
            evs.sortWith(compareBy({ it.beat }, { if (it.on) 1 else 0 }))
            val sounding = HashSet<Int>()
            var anchorMs = System.nanoTime() / 1e6
            var anchorBeat = 0.0
            var tempo = this@ImproviseMode.bpm
            var i = 0
            try {
                while (isActive) {
                    val now = System.nanoTime() / 1e6
                    if (tempoChanged) {   // el tempo cambia sin saltos: se fija el pulso actual como nuevo punto de partida
                        anchorBeat += (now - anchorMs) * tempo / 60000.0; anchorMs = now
                        tempo = this@ImproviseMode.bpm; tempoChanged = false
                    }
                    val beat = anchorBeat + (now - anchorMs) * tempo / 60000.0
                    // Escribir con ~2 compases de adelanto
                    if (finalBeat == Double.MAX_VALUE && written - beat < 8.0) {
                        val c = if (wantEnd) imp.ending() else imp.next()
                        add(c)
                        if (wantEnd) finalBeat = c.to
                        // Lo ya tocado se descarta para no acumular memoria
                        if (i > 0) { evs.subList(0, i).clear(); i = 0 }
                        evs.sortWith(compareBy({ it.beat }, { if (it.on) 1 else 0 }))
                        chords.removeAll { it.first < beat - 16 }
                        sections.removeAll { it.first < beat - 64 }
                    }
                    while (i < evs.size && evs[i].beat <= beat) {
                        val e = evs[i]
                        if (e.on) {
                            if (e.pitch in sounding) player.noteOffTo(out, e.pitch)
                            player.noteOnTo(out, e.pitch, e.vel); sounding += e.pitch
                        } else if (e.pitch in sounding) { player.noteOffTo(out, e.pitch); sounding -= e.pitch }
                        i++
                    }
                    val sec = sections.lastOrNull { it.first <= beat + 1e-6 }
                    _status.value = Status(
                        playing = true, ending = wantEnd,
                        section = sec?.second ?: "",
                        chord = chords.lastOrNull { it.first <= beat + 1e-6 }?.second ?: "",
                        key = sec?.third ?: "",
                        style = imp.style.emoji + " " + imp.style.label,
                        bar = (beat / imp.style.barLen).toInt() + 1,
                    )
                    if (beat > finalBeat + 0.5 && i >= evs.size) break
                    delay(3)
                }
                delay(400)
            } finally {
                for (p in sounding) player.noteOffTo(out, p)
                player.allOffTo(out)
                improviser = null
                _status.value = Status()
            }
        }
    }

    private fun addNote(evs: MutableList<Ev>, n: N) {
        evs += Ev(n.start, true, n.pitch, n.vel)
        evs += Ev(n.start + maxOf(0.05, n.dur - 0.02), false, n.pitch, 0)
    }

    fun changeStyle(s: ComposeStyle) { improviser?.changeStyle(s) }
    fun changeKey(k: Key?) { improviser?.changeKey(k) }
    fun setEnergy(e: Int) { improviser?.energyLevel = e.coerceIn(0, 2) }

    /** Termina bien: acaba la sección que suena y toca una coda. */
    fun finish() { wantEnd = true }

    /** Para en seco. */
    fun stop() { job?.cancel(); job = null }

    val isPlaying: Boolean get() = job?.isActive == true
}
