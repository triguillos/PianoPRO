package com.pianopro.app.practice

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.pianopro.core.model.Score
import com.pianopro.core.model.TempoChange

/**
 * Reloj del seguimiento («Partitura en movimiento» o «Cursor que avanza»): en qué pulso (en negras) va la
 * partitura en cada instante del reloj con pausa ([PauseClock]). En [anchorNanos] está en [anchorBeat]; después
 * avanza con el mapa de tempos de la obra (a la velocidad del ensayo, [factor]) y antes, en la cuenta de entrada,
 * a [preMsPerBeat] ms por negra. Nunca pasa de [hold]: así espera en la línea a que toques la nota (modo espera).
 */
class FollowClock(
    private val score: Score,
    private val factor: Double,
    val anchorBeat: Double,
    val anchorNanos: Long,
    private val preMsPerBeat: Double,
    val hold: Double = Double.MAX_VALUE,
    /** No baja de aquí: antes de [anchorNanos] se queda quieto en [minBeat] (espera al pulso del metrónomo para arrancar). */
    val minBeat: Double = Double.NEGATIVE_INFINITY,
    /** Si no es null, va a este paso fijo (ms por negra, el del metrónomo) en vez de seguir el mapa de tempos. */
    private val fixedMsPerBeat: Double? = null,
) {
    private val tempos = score.tempos.sortedBy { it.beat }.ifEmpty { listOf(TempoChange(0.0, 100.0)) }
    private val anchorMs = score.beatToMs(anchorBeat, factor)

    fun beatAt(nanos: Long): Double {
        val e = (nanos - anchorNanos) / 1e6
        val b = if (e < 0) anchorBeat + e / preMsPerBeat else if (fixedMsPerBeat != null) anchorBeat + e / fixedMsPerBeat else msToBeat(anchorMs + e)
        return maxOf(minBeat, minOf(b, hold))
    }

    /** Negras por milisegundo en el pulso [beat]. */
    fun rateAt(beat: Double): Double =
        if (fixedMsPerBeat != null) 1.0 / fixedMsPerBeat
        else if (beat < anchorBeat) 1.0 / preMsPerBeat else (tempos.lastOrNull { it.beat <= beat + 1e-9 } ?: tempos.first()).bpm * factor / 60000.0

    private fun msToBeat(ms: Double): Double {
        var acc = 0.0
        for (i in tempos.indices) {
            val from = tempos[i].beat
            val to = if (i + 1 < tempos.size) tempos[i + 1].beat else Double.MAX_VALUE
            val perBeat = 60000.0 / (tempos[i].bpm * factor)
            val seg = if (to == Double.MAX_VALUE) Double.MAX_VALUE else (to - from) * perBeat
            if (ms <= acc + seg) return from + (ms - acc) / perBeat
            acc += seg
        }
        return tempos.last().beat
    }
}

/** Una nota que ya has tocado (verde) o fallado (rojo). [pitch] = -1: todas las notas de ese pulso que no estén bien. */
data class FollowMark(val beat: Double, val pitch: Int, val ok: Boolean)

/** Lo que el ensayo le cuenta a la partitura para el seguimiento: el reloj y las notas acertadas o falladas. */
class FollowFeed {
    /** null = no hay vuelta en marcha (la partitura se queda al principio del fragmento). */
    var clock by mutableStateOf<FollowClock?>(null)
    /** Cambia al empezar cada vuelta (se borran los colores de la anterior). */
    var round by mutableIntStateOf(0); private set
    /** Cambia con cada marca nueva. */
    var version by mutableIntStateOf(0); private set
    private val marks = ArrayList<FollowMark>()

    fun mark(beat: Double, pitch: Int, ok: Boolean) { synchronized(marks) { marks += FollowMark(beat, pitch, ok) }; version++ }
    fun clear() { synchronized(marks) { marks.clear() }; round++; version++ }
    fun marksFrom(i: Int): List<FollowMark> = synchronized(marks) { if (i >= marks.size) emptyList() else ArrayList(marks.subList(i, marks.size)) }
}
