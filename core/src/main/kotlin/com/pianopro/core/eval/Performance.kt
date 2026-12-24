package com.pianopro.core.eval

import kotlinx.serialization.Serializable

/** Nota tocada por el alumno (tiempos en milisegundos desde el inicio de la grabación). */
@Serializable
data class PlayedNote(val pitch: Int, val onsetMs: Double, val offsetMs: Double, val velocity: Int)

/** Pedal de resonancia: pulsado (down=true) o soltado en [timeMs]. */
@Serializable
data class PedalEvent(val timeMs: Double, val down: Boolean)

@Serializable
data class Performance(val notes: List<PlayedNote>, val pedal: List<PedalEvent> = emptyList(), val fromMemory: Boolean = false)

/**
 * Convierte eventos MIDI en bruto (note on/off con marca de tiempo) en notas tocadas.
 * Útil tanto para la entrada USB como para pruebas.
 */
class PerformanceRecorder {
    private val open = HashMap<Int, Pair<Double, Int>>()
    private val done = mutableListOf<PlayedNote>()
    private val pedal = mutableListOf<PedalEvent>()
    private var pedalDown = false

    @Synchronized fun noteOn(pitch: Int, velocity: Int, timeMs: Double) {
        if (velocity == 0) { noteOff(pitch, timeMs); return }
        open.remove(pitch)?.let { (on, v) -> done += PlayedNote(pitch, on, timeMs, v) }
        open[pitch] = timeMs to velocity
    }
    @Synchronized fun noteOff(pitch: Int, timeMs: Double) {
        open.remove(pitch)?.let { (on, v) -> done += PlayedNote(pitch, on, maxOf(timeMs, on + 1), v) }
    }
    /** Da por soltadas todas las teclas (se ha perdido la conexión con el piano: ya no llegará su «soltar»). */
    @Synchronized fun releaseAll(timeMs: Double) { open.keys.toList().forEach { noteOff(it, timeMs) } }
    @Synchronized fun sustain(value: Int, timeMs: Double) {
        val down = value >= 64
        if (down != pedalDown) { pedal += PedalEvent(timeMs, down); pedalDown = down }
    }
    @Synchronized fun noteCount(): Int = done.size + open.size
    /** Teclas pulsadas ahora mismo. */
    @Synchronized fun openCount(): Int = open.size
    @Synchronized fun finish(endMs: Double, fromMemory: Boolean = false): Performance {
        open.forEach { (p, ov) -> done += PlayedNote(p, ov.first, maxOf(endMs, ov.first + 1), ov.second) }
        open.clear()
        return Performance(done.sortedBy { it.onsetMs }, pedal.toList(), fromMemory)
    }
}
