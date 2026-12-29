package com.pianopro.core.tutor

import com.pianopro.core.practice.Known
import com.pianopro.core.practice.Phrase

/** Une lo que se aprende en el Tutor con el ensayo guiado: qué sabe ya el alumno de cada frase y qué pasos cubre lo aprendido ensayando. */
object LessonKnown {
    /** Parte de una frase que hay que haber tocado para darla por sabida (una lección escrita a mano no sigue las mismas frases). */
    private const val ENOUGH = 0.6

    /** [done] = pasos y ejercicios hechos (ver [StepRules.key]). */
    fun of(lesson: Lesson, done: Set<String>, phrases: List<Phrase>): List<Known> {
        val both = HashSet<Int>(); val right = HashSet<Int>(); val left = HashSet<Int>()
        for (s in lesson.steps) for (d in s.drills) {
            val from = d.originalBar ?: continue
            if (!d.goal || s.id !in done && StepRules.key(s, d) !in done) continue
            val bars = from until from + d.score.totalMeasures()
            when {
                !d.partial && d.timing -> both += bars
                d.partial && !d.score.hasLeftHand -> right += bars
                d.partial && !d.score.hasRightHand -> left += bars
            }
        }
        // Una frase que se repite se aprende donde salió la primera vez
        for (r in lesson.repeats) for (b in r.bars) { val m = r.model + b - r.bars.first
            for (set in listOf(both, right, left)) if (m in set) set += b }
        fun covered(p: Phrase, set: Set<Int>) = (p.fromBar..p.toBar).count { it in set } >= ENOUGH * p.bars
        return phrases.map { p -> if (covered(p, both)) Known.JUNTAS else if (covered(p, right) && covered(p, left)) Known.MANOS else Known.NADA }
    }

    /** Los pasos que quedan superados al aprender ensayando los compases [bars]. */
    fun marks(lesson: Lesson, bars: IntRange): Set<String> = lesson.steps.filter { s ->
        val f = s.fromBar
        f != null && !s.listenOnly && !s.id.startsWith("fallo-") && f >= bars.first && (s.toBar ?: f) <= bars.last
    }.map { it.id }.toSet()
}
