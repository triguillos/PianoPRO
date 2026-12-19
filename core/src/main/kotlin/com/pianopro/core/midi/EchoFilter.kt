package com.pianopro.core.midi

import kotlin.math.abs

/**
 * Reconoce el «eco» de las notas que la app manda al piano (algunos pianos devuelven por su salida MIDI lo que reciben),
 * para no tomarlo por una nota del alumno, **sin perder nunca las notas del alumno** que coinciden con las de la app.
 *
 * Una nota que llega es candidata a eco si es la misma tecla (y canal) que la app acaba de mandar, con la misma fuerza (±1)
 * y enseguida. Pero el alumno, tocando a tempo con la banda o con la otra mano, también pulsa a veces la misma tecla
 * en el mismo instante y con una fuerza parecida: antes eso se descartaba y el alumno veía notas «no tocadas».
 *
 * Por eso el filtro aprende cómo es el piano conectado:
 *  - Si el piano devuelve las notas, casi cada nota enviada tiene su candidata: se confirma el eco y se mide su retraso
 *    (unos pocos ms por USB). A partir de ahí solo se descartan las candidatas dentro de esa ventana corta.
 *    Y como cada nota enviada solo puede tener un eco, si el alumno y el eco coinciden, uno de los dos pasa: la nota cuenta.
 *  - Si el piano no devuelve nada, las candidatas son pocas (solo coincidencias del alumno): se deja de filtrar del todo.
 * Mientras aprende (las primeras notas enviadas, normalmente la cuenta de entrada), usa una ventana prudente.
 */
class EchoFilter {
    /** Estado aprendido del piano conectado. */
    enum class Mode { APRENDIENDO, CON_ECO, SIN_ECO }

    private val sent = HashMap<Int, Long>()          // canal*128+tecla -> momento (ns)
    private val sentVel = HashMap<Int, Int>()
    private var sentCount = 0
    private var candidates = 0
    private val latencies = ArrayList<Long>()
    var mode = Mode.APRENDIENDO; private set
    /** Ventana (ns) dentro de la cual una candidata se toma por eco. */
    var windowNs = LEARN_WINDOW; private set

    /** Olvida lo aprendido (otro piano). */
    @Synchronized fun reset() {
        sent.clear(); sentVel.clear(); sentCount = 0; candidates = 0; latencies.clear()
        mode = Mode.APRENDIENDO; windowNs = LEARN_WINDOW
    }

    /** La app acaba de mandar esta nota al piano. */
    @Synchronized fun onSent(channel: Int, pitch: Int, velocity: Int, nowNs: Long) {
        val k = key(channel, pitch)
        sent[k] = nowNs; sentVel[k] = velocity
        sentCount++
        decide()
    }

    /** ¿Esta nota recibida es el eco de una enviada? (si lo es, la nota enviada queda «gastada»). */
    @Synchronized fun isEcho(channel: Int, pitch: Int, velocity: Int, nowNs: Long): Boolean {
        val k = key(channel, pitch)
        val t = sent[k] ?: return false
        val v = sentVel[k] ?: return false
        val dt = nowNs - t
        if (dt < 0 || dt > MAX_WINDOW || abs(velocity - v) > 1) return false
        // Candidata: se gasta la nota enviada (un solo eco por nota), sea o no eco al final.
        sent.remove(k); sentVel.remove(k)
        candidates++
        if (latencies.size >= 64) latencies.removeAt(0)
        latencies += dt
        decide()
        return when (mode) {
            Mode.SIN_ECO -> false
            else -> dt <= windowNs
        }
    }

    private fun decide() {
        if (sentCount < MIN_SENT) return
        val ratio = candidates.toDouble() / sentCount
        mode = when {
            ratio >= 0.6 -> Mode.CON_ECO
            ratio < 0.35 -> Mode.SIN_ECO
            else -> mode
        }
        if (mode == Mode.CON_ECO && latencies.size >= 4) {
            val s = latencies.sorted()
            val p90 = s[(s.size * 9 / 10).coerceAtMost(s.size - 1)]
            windowNs = (p90 * 2 + 3_000_000L).coerceIn(5_000_000L, MAX_WINDOW)
        }
    }

    private fun key(channel: Int, pitch: Int) = (channel and 15) * 128 + (pitch and 127)

    companion object {
        /** Máximo retraso de un eco (ns): lo más lento, por Bluetooth. */
        const val MAX_WINDOW = 60_000_000L
        /** Ventana mientras se aprende. */
        const val LEARN_WINDOW = 40_000_000L
        /** Notas enviadas antes de decidir si el piano devuelve el eco. */
        const val MIN_SENT = 10
    }
}
