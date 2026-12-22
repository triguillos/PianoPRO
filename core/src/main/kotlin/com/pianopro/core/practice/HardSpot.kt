package com.pianopro.core.practice

import com.pianopro.core.analysis.PieceAnalyzer
import com.pianopro.core.analysis.Tone
import com.pianopro.core.model.Score

/** El pasaje más difícil de la obra (el primero que señala el Profesor), recortado a cuatro compases como mucho. */
object HardSpot {
    fun find(score: Score, targetBpm: Double = score.baseTempo): IntRange? =
        PieceAnalyzer.analyze(score, targetBpm).sections.flatMap { it.points }
            .firstOrNull { it.practice && it.tone == Tone.CRITICAL && it.fromBar != null }
            ?.let { p -> maxOf(1, p.fromBar!!).let { f -> f..minOf(maxOf(f, p.toBar ?: f), f + 3, maxOf(1, score.totalMeasures())) } }
}
