package com.pianopro.app.ui.screens

import android.content.SharedPreferences
import com.pianopro.core.practice.GuidedCoach
import com.pianopro.core.practice.GuidedStage

/**
 * Lo aprendido en el ensayo guiado de cada obra. Se guarda una vez por obra (los escalones del 60, 80 y 100 % lo comparten),
 * con el tempo al que se guardó, y el día y la frase en que empezó la última sesión, para repasar al día siguiente.
 */
internal object GuidedStore {
    /** Estado guardado y (tempo al que se guardó / [target]). [pieceId] dice en qué escalón de tempo se está. */
    fun load(p: SharedPreferences, key: String, target: Double, pieceId: String): Pair<String, Double>? {
        val s = p.getString(key, null)
        val tempo = p.getFloat("$key.tempo", 0f).toDouble()
        if (s != null && tempo > 0) return s to (tempo / target).let { if (kotlin.math.abs(it - 1) < 0.01) 1.0 else it }
        // Hasta la 0.14.30 cada escalón guardaba el suyo, sin el tempo: vale el más avanzado
        val id = key.substringBefore("#"); val arr = key.removePrefix(id)
        val (tempoOf, state) = listOf(1.0 to s, 0.8 to p.getString("$id-t80$arr", null), 0.6 to p.getString("$id-t60$arr", null))
            .mapNotNull { (t, v) -> v?.let { t to it } }.maxByOrNull { rank(it.second) + it.first } ?: return null
        return state to tempoOf / com.pianopro.core.curriculum.stageTempo(pieceId)
    }

    /** true si el ensayo guiado ya ha llegado al final de la obra a este tempo: toca evaluarla. */
    fun ready(p: SharedPreferences, key: String, target: Double, pieceId: String): Boolean {
        val (s, ratio) = load(p, key, target, pieceId) ?: return false
        return ratio >= 0.95 && s.split(";").getOrNull(1).let { it == GuidedStage.DONE.name || it == GuidedStage.POLISH.name }
    }

    /** true si este usuario ha ensayado la pieza alguna vez, con el ensayo guiado o con el libre. */
    fun rehearsed(p: SharedPreferences, user: String?, key: String): Boolean = p.getBoolean("$key.ensayada.$user", false)
    fun markRehearsed(p: SharedPreferences, user: String?, key: String) = p.edit().putBoolean("$key.ensayada.$user", true).apply()

    private fun rank(s: String): Double {
        val f = s.split(";")
        val st = f.getOrNull(1)?.let { n -> GuidedStage.entries.firstOrNull { it.name == n } }
        return when (st) { GuidedStage.DONE -> 1e4; GuidedStage.POLISH -> 1e3; GuidedStage.WHOLE -> 900.0; else -> f[0].toDoubleOrNull() ?: 0.0 }
    }

    fun save(p: SharedPreferences, key: String, target: Double, c: GuidedCoach) =
        p.edit().putString(key, c.save()).putFloat("$key.tempo", target.toFloat()).apply()

    fun forget(p: SharedPreferences, key: String) {
        val id = key.substringBefore("#"); val arr = key.removePrefix(id)
        p.edit().remove(key).remove("$key.tempo").remove("$key.dia").remove("$id-t60$arr").remove("$id-t80$arr").apply()
    }

    /** Al empezar a ensayar: si es otro día, prepara el repaso de lo aprendido desde la sesión anterior. */
    fun newDay(p: SharedPreferences, key: String, c: GuidedCoach): Boolean {
        val today = java.time.LocalDate.now().toEpochDay()
        val last = p.getString("$key.dia", null)?.split(";")
        // Un tramo que toca comprobar en frío se comprueba aunque hoy ya se haya abierto el ensayo
        if (c.startChecks() || c.startPending()) { if (last?.getOrNull(0)?.toLongOrNull() != today) p.edit().putString("$key.dia", "$today;${c.phraseIndex}").apply(); return true }
        if (last?.getOrNull(0)?.toLongOrNull() == today) return false
        p.edit().putString("$key.dia", "$today;${c.phraseIndex}").apply()
        return c.startDay(last?.getOrNull(1)?.toIntOrNull() ?: (c.learned - 2))
    }
}
