package com.pianopro.app.practice

import com.pianopro.app.midi.MidiIn
import com.pianopro.core.eval.Performance
import com.pianopro.core.eval.PerformanceRecorder

/**
 * Graba una vuelta del ensayo tal como se toca: teclas, fuerza, pedal y tiempos reales, sin ajustar nada al metrónomo ni a la partitura.
 * Entrega ([onRound]) solo las vueltas acabadas y sin usar el botón «Pausa», una vez cada una.
 * De las demás avisa con [onLost]: true si se ha llegado al final pero usando «Pausa»; false si el alumno la ha parado a medias.
 */
class RoundTape(private val onRound: (Performance) -> Unit, private val onLost: (paused: Boolean) -> Unit = {}) {
    private var rec = PerformanceRecorder()
    private var t0 = 0L
    private var endNanos = 0L
    private var spoiled = false
    /** Hay una vuelta en marcha; entre una y otra, lo que se toque no es de ninguna. */
    private var live = false
    private var pedal = 0

    /** Empieza una vuelta: lo tocado antes no cuenta. */
    @Synchronized fun restart() { clear(); live = true }
    private fun clear() { rec = PerformanceRecorder(); t0 = 0L; endNanos = 0L; spoiled = false; live = false }

    @Synchronized fun add(ev: MidiIn) {
        if (ev is MidiIn.Control && ev.controller == SUSTAIN) pedal = ev.value
        val t = if (ev.timeNanos > 0) ev.timeNanos else System.nanoTime()
        if (t0 == 0L) {
            if (!live || PauseClock.isPausedNow || ev !is MidiIn.NoteOn || ev.velocity == 0) return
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

    /** «Pausa» a mitad de la vuelta: ya no es una toma seguida. Antes de la primera nota no importa. */
    @Synchronized fun spoil() { if (t0 != 0L && endNanos == 0L) spoiled = true }

    /** La vuelta ha llegado al final; se sigue escuchando un momento para saber cuándo sueltas las últimas teclas. */
    @Synchronized fun complete() { endNanos = System.nanoTime() }

    /** Fin de la vuelta. [stopped] = la ha parado el alumno con su botón (no por salir de la pantalla ni por empezar otra cosa). */
    fun deliver(stopped: Boolean = false) {
        var lost: Boolean? = null
        val p = synchronized(this) {
            val full = endNanos != 0L
            val done = if (t0 != 0L && full && !spoiled) rec.finish((System.nanoTime() - t0) / 1e6) else null
            if (t0 != 0L && done == null && (full || stopped)) lost = full
            clear(); done
        }
        if (p != null) onRound(p)
        lost?.let(onLost)
    }

    private companion object { const val SUSTAIN = 64; const val TAIL = 600_000_000L }
}
