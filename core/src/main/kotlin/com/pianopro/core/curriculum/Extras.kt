package com.pianopro.core.curriculum

import com.pianopro.core.technique.StudyMode
import com.pianopro.core.technique.TechniqueHands
import com.pianopro.core.technique.TechniqueSpec
import com.pianopro.core.technique.TechniqueType

/**
 * El último ejercicio opcional de cada unidad de la Escuela: la técnica de esa misma unidad, un paso más allá (con la otra mano, en staccato o en
 * movimiento contrario). Sustituye a las propuestas de solo texto, que no se podían practicar en la app, y no pide nada que no se haya enseñado.
 */
internal object Extras {
    /** En las primeras unidades de Iniciación todavía no se ha visto ni el staccato ni, al principio, la clave de fa: cada una lleva el suyo. */
    private val first = mapOf(
        11 to study(7, TechniqueHands.MD), 12 to study(3, TechniqueHands.MD), 13 to study(2, TechniqueHands.MI),
        14 to study(1, TechniqueHands.MJ, StudyMode.ALTERNO), 15 to study(4, TechniqueHands.MI),
        16 to study(0, TechniqueHands.MJ, StudyMode.CONTRARIO), 21 to study(3, TechniqueHands.MJ, StudyMode.ALTERNO),
    )

    private fun study(pattern: Int, hands: TechniqueHands, mode: StudyMode = StudyMode.PARALELO) =
        TechniqueSpec(TechniqueType.ESTUDIO, "C", hands, tempo = 66.0, pattern = pattern, mode = mode)

    private val oneHand = setOf(TechniqueType.CINCO_DEDOS, TechniqueType.ESCALA, TechniqueType.ARPEGIO, TechniqueType.ARPEGIO_7, TechniqueType.CROMATICA,
        TechniqueType.ESTUDIO, TechniqueType.ESCALA_TERCERAS)
    private val detached = setOf(TechniqueType.CINCO_DEDOS, TechniqueType.ESCALA, TechniqueType.ACORDES, TechniqueType.ESTUDIO, TechniqueType.ESCALA_CONTRARIA, TechniqueType.CROMATICA)

    fun technique(course: String, n: Int, items: List<Item>): Piece? {
        val specs = items.filter { it.kind == ItemKind.TECNICA && !it.optional }.flatMap { it.options }.mapNotNull { (it.source as? PieceSource.Tecnica)?.spec }
        if (specs.isEmpty()) return null
        fun slower(t: Double, by: Double) = Math.round(t * by).toDouble()
        fun new(s: TechniqueSpec) = specs.none { it.copy(tempo = s.tempo) == s }
        val (spec, why) = first[n]?.takeIf { course == SchoolCourse.ID }?.let { it to "Otro dibujo con las mismas notas de la unidad." }
            ?: specs.filter { it.hands == TechniqueHands.MD && it.type in oneHand }.map { it.copy(hands = TechniqueHands.MI, tempo = slower(it.tempo, 0.9)) }
                .firstOrNull(::new)?.let { it to "Lo que has tocado con la derecha en esta unidad, ahora con la izquierda." }
            // Desde 3.º, una de cada dos escalas mayores con las manos en sentido contrario, que ya se ha visto en 2.º
            ?: specs.filter { n % 2 == 0 && course !in setOf(SchoolCourse.ID, "esc1", "esc2") && it.type == TechniqueType.ESCALA && it.hands == TechniqueHands.MJ && !it.key.endsWith("m") }
                .map { it.copy(type = TechniqueType.ESCALA_CONTRARIA, octaves = minOf(2, it.octaves), tempo = slower(it.tempo, 0.9)) }
                .firstOrNull(::new)?.let { it to "La escala de la unidad con las manos en sentido contrario: salen del centro y vuelven a él." }
            ?: specs.filter { !it.staccato && it.type in detached }.sortedBy { it.type == TechniqueType.CROMATICA }.map { it.copy(staccato = true, octaves = minOf(2, it.octaves), tempo = slower(it.tempo, 0.8)) }
                .firstOrNull(::new)?.let { it to "La técnica de la unidad en staccato: notas cortas y sueltas, con la muñeca ligera." }
            ?: return null
        return Piece("$course-mas-$n", spec.title, "Técnica", PieceSource.Tecnica(spec), spec.tempo, "$why Es opcional: no hace falta para pasar de unidad.")
    }
}
