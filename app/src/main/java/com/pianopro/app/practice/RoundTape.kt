package com.pianopro.app.practice

import com.pianopro.app.midi.MidiIn
import com.pianopro.core.eval.Performance
import com.pianopro.core.eval.PerformanceRecorder

/**
 * Graba una vuelta del ensayo tal como se toca: teclas, fuerza, pedal y tiempos reales, sin ajustar nada al metrónomo ni a la partitura.
 * Entrega ([onRound]) solo las vueltas acabadas y sin usar el botón «Pausa», una vez cada una.
 */
class RoundTape(private val onRound: (Performance) -> Unit) {
    private var rec = PerformanceRecorder()
    private var t0 = 0L
    private var endNanos = 0L
    private var spoiled = false
    private var pedal = 0

    /** Empieza una vuelta: lo tocado antes no cuenta. */
    @Synchronized fun restart() { rec = PerformanceRecorder(); t0 = 0L; endNanos = 0L; spoiled = false }

    @Synchronized fun add(ev: MidiIn) {
        if (ev is MidiIn.Control && ev.controller == SUSTAIN) pedal = ev.value
        val t = if (ev.timeNanos > 0) ev.timeNanos else System.nanoTime()
        if (t0 == 0L) {
            if (ev !is MidiIn.NoteOn || ev.velocity == 0) return
            t0 = t
            rec.sustain(pedal, 0.0)   // el pedal pisado antes de la primera nota ya cuenta
        }
        val ms = (t - t0) / 1e6
        when (ev) {
            is MidiIn.NoteOn -> if (endNanos == 0L || t <= endNanos + TAIL) rec.noteOn(ev.pitch, ev.velocity, ms) else rec.noteOff(ev.pitch, ms)
            is MidiIn.NoteOff -> rec.noteOff(ev.pitch, ms)
            is MidiIn.Control -> if (ev.controller == SUSTAIN) rec.sustain(ev.value, ms)
        }
    }

    /** Se ha parado el ensayo a mitad de la vuelta: ya no es una toma seguida. */
    @Synchronized fun spoil() { if (endNanos == 0L) spoiled = true }

    /** La vuelta ha llegado al final; se sigue escuchando un momento para saber cuándo sueltas las últimas teclas. */
    @Synchronized fun complete() { endNanos = System.nanoTime() }

    fun deliver() {
        val p = synchronized(this) {
            val ok = endNanos != 0L && t0 != 0L && !spoiled
            val done = if (ok) rec.finish((System.nanoTime() - t0) / 1e6) else null
            restart(); done
        }
        if (p != null) onRound(p)
    }

    private companion object { const val SUSTAIN = 64; const val TAIL = 600_000_000L }
}
