package com.pianopro.core.notation

import com.pianopro.core.model.Hand
import com.pianopro.core.model.ScoreNote

/**
 * Notación de texto compacta para escribir melodías y ejercicios.
 *
 * Cada nota: NOMBRE[alteración]OCTAVA + DURACIÓN[.]
 *  - nombre: C D E F G A B (Do..Si), alteración '#' o 'b'
 *  - duración: w (redonda=4), h (blanca=2), q (negra=1), e (corchea=1/2), s (semicorchea=1/4); '.' = con puntillo
 *  - silencio: r + duración (p. ej. "rq")
 *  - acorde: notas unidas con '+' y una sola duración al final: "C3+E3+G3h"
 *  - '|' separa compases y se valida que cada compás sume lo que debe.
 */
object SimpleNotation {

    class NotationException(msg: String) : Exception(msg)

    private val TOKEN = Regex("^((?:[A-G][#b]?-?\\d\\+?)+|r)([whqes])(\\.?)$")

    fun durationOf(code: Char, dotted: Boolean): Double {
        val base = when (code) { 'w' -> 4.0; 'h' -> 2.0; 'q' -> 1.0; 'e' -> 0.5; 's' -> 0.25; else -> throw NotationException("Duración '$code' desconocida") }
        return if (dotted) base * 1.5 else base
    }

    fun pitchOf(name: String): Int {
        val m = Regex("^([A-G])([#b]?)(-?\\d)$").find(name) ?: throw NotationException("Nota '$name' no válida")
        val base = when (m.groupValues[1]) { "C" -> 0; "D" -> 2; "E" -> 4; "F" -> 5; "G" -> 7; "A" -> 9; else -> 11 }
        val alt = when (m.groupValues[2]) { "#" -> 1; "b" -> -1; else -> 0 }
        return (m.groupValues[3].toInt() + 1) * 12 + base + alt
    }

    /**
     * Convierte un texto en notas. [measureBeats] = longitud de compás en negras (para validar).
     * [pickupBeats] = longitud del primer compás si es anacrusa.
     */
    fun parse(text: String, hand: Hand, measureBeats: Double, pickupBeats: Double = 0.0, velocity: Int = 80, startBeat: Double = 0.0): List<ScoreNote> {
        val out = mutableListOf<ScoreNote>()
        var t = startBeat
        val bars = text.split('|').map { it.trim() }.filter { it.isNotEmpty() }
        bars.forEachIndexed { i, bar ->
            var barLen = 0.0
            for (tok in bar.split(Regex("\\s+")).filter { it.isNotEmpty() }) {
                val m = TOKEN.find(tok) ?: throw NotationException("Símbolo '$tok' no válido")
                val d = durationOf(m.groupValues[2][0], m.groupValues[3] == ".")
                if (m.groupValues[1] != "r") {
                    for (p in m.groupValues[1].split('+').filter { it.isNotEmpty() }) out += ScoreNote(pitchOf(p), t, d, velocity, hand)
                }
                t += d; barLen += d
            }
            val expected = if (i == 0 && pickupBeats > 0) pickupBeats else measureBeats
            if (kotlin.math.abs(barLen - expected) > 1e-6 && !(i == bars.lastIndex && barLen < expected))
                throw NotationException("El compás ${i + 1} dura $barLen en vez de $expected: '$bar'")
        }
        return out
    }
}
