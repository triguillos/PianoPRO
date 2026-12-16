package com.pianopro.core.analysis

import com.pianopro.core.model.Hand
import com.pianopro.core.model.Score
import com.pianopro.core.technique.StudyMode
import com.pianopro.core.technique.TechniqueHands
import com.pianopro.core.technique.TechniqueSpec
import com.pianopro.core.technique.TechniqueType
import kotlin.math.abs

/** Un ejercicio técnico recomendado para preparar una obra, con el porqué. */
data class Recommendation(val why: String, val spec: TechniqueSpec)

/**
 * Ejercicios relacionados con una obra, como los mandaría un profesor antes de empezarla: la escala y el arpegio de su tonalidad
 * (los que el análisis encuentra en la obra), la posición de cinco dedos si la obra no mueve la mano, y estudios para su dificultad
 * rítmica o técnica (corcheas, puntillo, terceras, saltos, acordes en la izquierda). Las manos y el tempo se ajustan a la obra.
 */
object ExerciseAdvisor {

    fun recommend(score: Score, analysis: PieceAnalysis?, targetBpm: Double = score.baseTempo, max: Int = 4): List<Recommendation> {
        val notes = score.notes
        if (notes.isEmpty()) return emptyList()
        val rh = notes.filter { it.hand == Hand.RIGHT }
        val lh = notes.filter { it.hand == Hand.LEFT }
        val hands = when {
            rh.isNotEmpty() && lh.size >= rh.size / 6 + 1 -> TechniqueHands.MJ
            lh.isEmpty() -> TechniqueHands.MD
            rh.isEmpty() -> TechniqueHands.MI
            else -> TechniqueHands.MD
        }
        fun adapt(h: TechniqueHands) = if (hands == TechniqueHands.MJ) h else hands
        // Tempo del ejercicio: cómodo, en relación con el de la obra
        val tempo = (targetBpm * 0.8).coerceIn(56.0, 80.0).let { Math.round(it / 2.0) * 2.0 }

        val fromAnalysis = analysis?.sections.orEmpty().flatMap { it.points }.mapNotNull { p -> p.exercise?.let { p to it } }
        val key = fromAnalysis.firstOrNull { it.second.type == TechniqueType.ESCALA }?.second?.key
            ?: fromAnalysis.firstOrNull()?.second?.key ?: "C"
        val out = ArrayList<Recommendation>()
        fun add(why: String, s: TechniqueSpec) {
            if (out.none { it.spec.type == s.type && it.spec.key == s.key && it.spec.pattern == s.pattern }) out += Recommendation(why, s)
        }

        // Posición fija: si ninguna mano abarca más de una quinta (más o menos), el ejercicio es el de cinco dedos
        fun span(ns: List<com.pianopro.core.model.ScoreNote>) = if (ns.isEmpty()) 0 else ns.maxOf { it.pitch } - ns.minOf { it.pitch }
        val fixed = span(rh) <= 8 && span(lh) <= 8
        if (fixed) add("La obra no mueve la mano: practica la posición de cinco dedos de ${keyName(key)}.",
            TechniqueSpec(TechniqueType.CINCO_DEDOS, key, hands, tempo = tempo))

        // Lo que encuentra el análisis (escalas y arpegios que aparecen en la obra, acordes de la izquierda…)
        for ((p, s) in fromAnalysis) {
            if (fixed && s.type == TechniqueType.ESCALA && s.hands == TechniqueHands.MJ) continue
            // El arpegio genérico del plan de estudio solo si la obra no es de posición fija
            if (p.text.firstOrNull()?.isDigit() == true && (fixed || out.size >= 2)) continue
            add(p.text, s.copy(hands = if (s.hands == TechniqueHands.MJ) adapt(TechniqueHands.MJ) else s.hands, tempo = minOf(s.tempo, tempo)))
        }
        if (out.none { it.spec.type == TechniqueType.ESCALA } && !fixed)
            add("La escala de la tonalidad: es la base de cualquier obra en ${keyName(key)}.", TechniqueSpec(TechniqueType.ESCALA, key, hands, tempo = tempo))

        // Ritmo y textura: estudios de cinco dedos con el mismo reto de la obra
        val durs = notes.map { it.durationBeats }
        val eighths = durs.count { abs(it - 0.5) < 0.05 }.toDouble() / durs.size
        val dotted = notes.groupBy { it.hand }.values.any { hs -> hs.count { abs(it.durationBeats - 1.5) < 0.05 } >= 2 }
        val rhChords = rh.groupBy { it.startBeat }.values.count { it.size >= 2 }
        val leaps = rh.sortedBy { it.startBeat }.zipWithNext().count { (a, b) -> abs(b.pitch - a.pitch) in 5..9 }
        val study = { pattern: Int, why: String, h: TechniqueHands ->
            add(why, TechniqueSpec(TechniqueType.ESTUDIO, key, h, tempo = tempo, pattern = pattern, mode = StudyMode.PARALELO))
        }
        if (eighths > 0.25) study(6, "Muchas corcheas: un estudio para que salgan iguales.", if (lh.count { abs(it.durationBeats - 0.5) < 0.05 } > rh.size / 3) adapt(TechniqueHands.MJ) else adapt(TechniqueHands.MD))
        if (dotted) study(5, "Ritmo con puntillo: el estudio de largo-corto.", adapt(TechniqueHands.MD))
        if (rhChords >= 4) study(3, "Notas dobles en la derecha: el estudio de terceras.", TechniqueHands.MD.takeIf { hands != TechniqueHands.MI } ?: hands)
        if (leaps >= 4) study(4, "Saltos en la melodía: el estudio de saltos.", adapt(TechniqueHands.MD))
        if (out.size < 2 && hands == TechniqueHands.MJ) study(0, "Coordinar las dos manos en la tonalidad de la obra.", TechniqueHands.MJ)
        return out.take(max)
    }

    private fun keyName(key: String) = com.pianopro.core.technique.keyName(key)
}
