package com.pianopro.core.curriculum

import com.pianopro.core.model.Hand
import com.pianopro.core.model.Score

/**
 * Estimación del tiempo de estudio real de un curso por unidades, para comprobar que el material da para lo que promete.
 *
 * Modelo (alumno adulto que empieza, con ensayo guiado):
 *  - aprender una pieza: 3 min + 1 min por cada 6 ataques (acordes = un ataque) de cada mano, ×1,5 si es a manos juntas;
 *  - cada evaluación es tocarla entera; se cuentan 3 intentos por paso;
 *  - una pieza por escalones (60/80/100 %) se aprende una vez y se evalúa en cada paso;
 *  - técnica: aprenderla + 3 min en cada sesión de la semana como calentamiento (solo la primera de la unidad);
 *  - oído: 0,4 min por pregunta, 3 intentos; clase: 12 min; primera vista: 2 min de lectura + 1 intento;
 *  - una pieza ya aprendida en una unidad anterior (p. ej. en un examen) no se vuelve a aprender: solo se toca.
 * Las opcionales no se cuentan. Es una estimación, no una medida: sirve para comparar unidades y detectar las que se quedan cortas.
 */
object StudyTime {
    data class UnitEstimate(val unitId: String, val title: String, val minutes: Double, val parts: Map<ItemKind, Double>)

    fun learnMinutes(score: Score): Double {
        val onsets = score.notes.groupBy { it.hand to Math.round(it.startBeat * 48) }.keys
        val r = onsets.count { it.first == Hand.RIGHT }
        val l = onsets.count { it.first == Hand.LEFT }
        val both = r > 0 && l > 0
        return 3.0 + (r + l) / 6.0 * (if (both) 1.5 else 1.0)
    }

    fun playMinutes(score: Score, tempo: Double): Double = score.endBeat / tempo

    /** [scoreOf] devuelve la partitura de una pieza (null si no se puede, p. ej. de oído). */
    fun estimate(course: UnitCourse, sessionsPerWeek: Int = 5, scoreOf: (Piece) -> Score?): List<UnitEstimate> {
      val known = HashSet<String>()
      fun base(id: String) = id.removeSuffix("-t60").removeSuffix("-t80")
      return course.units.map { u ->
        val parts = linkedMapOf<ItemKind, Double>()
        fun add(k: ItemKind, m: Double) { parts[k] = (parts[k] ?: 0.0) + m }
        add(ItemKind.REPASO, 12.0)   // la clase (se anota aparte para no inventar otro tipo)
        var firstWarm = true
        for (it in u.step.items.filter { !it.optional }) {
            when (it.kind) {
                ItemKind.OIDO -> {
                    val spec = (it.options.first().source as? PieceSource.Oido)?.spec
                    add(it.kind, (spec?.rounds ?: 10) * 0.4 * 3)
                }
                ItemKind.TU_CANCION -> add(it.kind, 20.0)
                ItemKind.REPASO_UNIDAD -> add(it.kind, it.required * course.dailyMinutes.toDouble())
                else -> {
                    val staged = it.required > 1 && it.required == it.options.size
                    val chosen = if (staged) it.options else it.options.take(it.required)
                    var learned = false
                    for (p in chosen) {
                        val s = scoreOf(p) ?: continue
                        val tempo = p.maxTempo?.let { t -> minOf(t, s.baseTempo) } ?: s.baseTempo
                        val learn = if ((learned && staged) || base(p.id) in known) 0.0 else learnMinutes(s)
                        known += base(p.id)
                        learned = true
                        val m = when (it.kind) {
                            ItemKind.PRIMERA_VISTA -> 2.0 + playMinutes(s, tempo)
                            ItemKind.TECNICA, ItemKind.ACORDES -> learn + 3 * playMinutes(s, tempo) + if (firstWarm) 3.0 * sessionsPerWeek else 0.0
                            else -> learn + 3 * playMinutes(s, tempo)
                        }
                        if (it.kind == ItemKind.TECNICA || it.kind == ItemKind.ACORDES) firstWarm = false
                        add(it.kind, m)
                    }
                }
            }
        }
        UnitEstimate(u.id, u.step.title, parts.values.sum(), parts)
      }
    }
}
