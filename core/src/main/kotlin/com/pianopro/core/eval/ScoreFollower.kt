package com.pianopro.core.eval

import com.pianopro.core.model.Score

/**
 * Sigue en tiempo real por dónde va el alumno en la partitura, nota a nota.
 * Agrupa las notas por instante de ataque y avanza cuando reconoce las notas que se tocan,
 * tolerando notas equivocadas, saltadas o de más.
 */
class ScoreFollower(private val score: Score) {
    private val groups: List<Pair<Double, MutableList<Int>>> = score.notes
        .groupBy { Math.round(it.startBeat * 1000) / 1000.0 }.toSortedMap()
        .map { (b, l) -> b to l.map { it.pitch }.toMutableList() }
    private val remaining = groups.map { it.second.toMutableList() }
    private var idx = 0
    private var started = false

    /** Pulso (en negras) de lo último que has tocado; null hasta tu primera nota (el cursor no se adelanta). */
    val beat: Double? get() = if (!started) null else groups.getOrNull(idx)?.first

    val firstBeat: Double get() = groups.firstOrNull()?.first ?: 0.0

    /** true cuando ya se han reconocido las notas del último ataque de la pieza. */
    var reachedEnd = false
        private set

    /** Fracción de la pieza recorrida (0..1). */
    val progress: Double get() = if (groups.size <= 1) (if (reachedEnd) 1.0 else 0.0) else idx.toDouble() / (groups.size - 1)

    /** Teclas que pide la pieza (un unísono de las dos manos es una). */
    private val keys = groups.sumOf { it.second.distinct().size }

    /**
     * La evaluación ha terminado: se ha llegado al final y se han soltado las teclas, o lleva callado mucho más de lo que pide la
     * partitura. [silenceMs] = desde la última tecla pulsada o soltada; [open] = teclas pulsadas; [count] = notas tocadas. El silencio
     * o la nota larga que haya escritos por donde va el alumno no cuentan (con margen, por si toca más lento que [targetTempo]).
     */
    @Synchronized
    fun finished(silenceMs: Double, open: Int, count: Int, targetTempo: Double): Boolean {
        if (reachedEnd && open == 0 && silenceMs > 1200) return true
        val from = groups.getOrNull(idx)?.first ?: return false
        val to = groups.getOrNull(idx + 1)?.first ?: score.endBeat
        val f = targetTempo / score.baseTempo
        val written = ((score.beatToMs(to, f) - score.beatToMs(from, f)) * 1.5).coerceIn(0.0, 30000.0)
        return progress >= 0.85 && open == 0 && silenceMs > 2500 + written || count >= keys * 0.9 && silenceMs > 4000 + written ||
            count >= 3 && silenceMs > 10000 + written
    }

    private var pendingJump = -1
    private var pendingTime = 0.0
    private var pendingPitch = 0
    private var clusterStart = -1e9
    private var clusterSize = 0
    private val maxChord = groups.maxOfOrNull { it.second.size } ?: 1

    /**
     * Nota pulsada en [timeMs]. Las notas que llegan casi a la vez (< 70 ms) forman un «golpe»:
     * si el golpe tiene más notas que cualquier acorde de la pieza, se considera un manotazo y no mueve el cursor.
     * Una nota que no es la que toca se toma como fallo en su sitio: el cursor pasa al siguiente ataque
     * (donde has tocado), no salta a la siguiente vez que aparece esa nota. Un salto de dos ataques o más
     * solo se acepta si lo confirma la nota siguiente (del ataque que sigue al del salto).
     */
    @Synchronized
    fun onNote(pitch: Int, timeMs: Double = 0.0) {
        if (groups.isEmpty()) return
        val newHit = timeMs - clusterStart > 70
        if (newHit) { clusterStart = timeMs; clusterSize = 0 }
        clusterSize++
        if (clusterSize > maxChord + 1) return
        val last = groups.lastIndex
        if (!started) {
            // Primera nota: el ataque más cercano al principio que la contenga
            val g = (0..minOf(last, 2)).firstOrNull { pitch in remaining[it] } ?: 0
            remaining[g].remove(pitch); started = true; idx = g; pendingJump = -1
            if (idx == last) reachedEnd = true
            return
        }
        val lo = maxOf(0, idx - 2)
        val hi = minOf(last, idx + 6)
        val cands = (lo..hi).filter { pitch in remaining[it] }
        // Lo normal: el mismo ataque (nota rezagada de un acorde) o el siguiente
        val near = cands.filter { it in (idx - 2)..(idx + 1) }.minByOrNull { if (newHit) kotlin.math.abs(it - idx - 1.0) else kotlin.math.abs(it - idx - 0.0) + (if (it > idx) 0.5 else 0.0) }
        val jumpOk = pendingJump >= 0 && timeMs - pendingTime > 60
        val confirmed = if (jumpOk) cands.firstOrNull { it == pendingJump + 1 || it == pendingJump + 2 } else null
        when {
            confirmed != null -> {                                   // salto confirmado por esta nota
                remaining[pendingJump].remove(pendingPitch); remaining[confirmed].remove(pitch)
                idx = confirmed; pendingJump = -1
            }
            near != null -> {
                remaining[near].remove(pitch)
                if (near > idx) idx = near
                pendingJump = -1
            }
            else -> {
                // Nota que no toca aquí: fallo en su sitio (el cursor avanza un ataque como mucho)...
                if (newHit && idx < last) idx++
                // ...y si es de un ataque más adelante, puede ser un salto: lo confirmará la siguiente nota.
                val far = cands.firstOrNull { it > idx }
                if (far != null) { pendingJump = far; pendingTime = timeMs; pendingPitch = pitch } else pendingJump = -1
            }
        }
        if (idx == last) reachedEnd = true
    }
}
