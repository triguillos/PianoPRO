package com.pianopro.core.practice

import com.pianopro.core.model.HandSelection

/** Pasos del ensayo guiado para cada frase. */
enum class GuidedStage(val etiqueta: String) {
    RIGHT("Mano derecha"),
    LEFT("Mano izquierda"),
    BOTH_WAIT("Manos juntas, sin prisa"),
    BOTH_TEMPO("Manos juntas, al ritmo"),
    CHAIN("Encadenar con la frase anterior"),
    FIX_BAR("Compás difícil, despacio"),
    WHOLE("Obra completa, al ritmo"),
    POLISH("Obra completa, subiendo al tempo real"),
    DONE("Obra aprendida");
}

/** Lo que hay que ensayar ahora: compases, mano, modo y tempo. */
data class GuidedTask(
    val stage: GuidedStage,
    val phraseIndex: Int,
    val fromBar: Int,
    val toBar: Int,
    val hand: HandSelection,
    val atTempo: Boolean,
    val speed: Double,
)

/**
 * El "profesor" del ensayo guiado. Sigue el orden de conservatorio para aprender una obra:
 * en cada frase, mano derecha, mano izquierda, manos juntas sin prisa, manos juntas al ritmo subiendo el tempo,
 * y encadenar con la frase anterior; al final, la obra completa.
 *
 * Criterios (la calidad de cada vuelta importa más que el número de repeticiones):
 *  - Pasos sin prisa: hace falta [GOOD_STREAK] vueltas seguidas con [GOOD] % o más. Si la primera vuelta de una mano
 *    sale perfecta, se da por superada.
 *  - Pasos al ritmo: empieza al [startSpeed] del tempo, sube 5 % con cada vuelta buena y baja si sale mal
 *    (salvo con [slowDownOnMistakes] desactivado: entonces se queda al mismo tempo);
 *    se supera con una vuelta buena a [phraseSpeed] (los dos se pueden configurar; por defecto 40 % y 60 %).
 *  - Con la obra completa al [phraseSpeed], se sigue subiendo poco a poco hasta el tempo real.
 *  - Si te atascas (dos vueltas flojas seguidas con fallos en el mismo compás), te manda ese compás solo,
 *    sin prisa, y luego vuelve a donde estabas.
 */
class GuidedCoach(
    val phrases: List<Phrase>,
    val totalBars: Int,
    private val hasLeft: Boolean,
    private val hasRight: Boolean,
    /** Tempo (proporción del real) al que empieza cada paso al ritmo. */
    var startSpeed: Double = 0.4,
    /** Tempo al que hay que llegar en cada frase (y en la obra completa) para pasar al siguiente paso. */
    var phraseSpeed: Double = 0.6,
    /** Si una vuelta al ritmo sale mal, bajar el tempo. Con false el tempo solo sube (nunca baja por fallar). */
    var slowDownOnMistakes: Boolean = true,
) {
    companion object {
        const val GOOD = 90
        const val GOOD_STREAK = 3
        const val MIN_SPEED = 0.25
    }

    var phraseIndex = 0; private set
    var stage: GuidedStage = GuidedStage.RIGHT; private set
    var streak = 0; private set
    var rounds = 0; private set
    var speed = startSpeed; private set
    /** El paso actual ya está superado: se puede progresar (botón «Progresar»); mientras, se sigue practicando. */
    var ready = false; private set
    private var fixBar: Int? = null
    private var fixReturn: GuidedStage? = null
    private var lastWeakBar: Int? = null
    /** Porcentaje de la primera vuelta de cada mano en la frase actual (para dar más trabajo a la más débil). */
    private var rightFirst: Int? = null
    private var leftFirst: Int? = null

    init { stage = firstStage() }

    private val twoHands get() = hasLeft && hasRight

    /** Tempo que hay que alcanzar en el paso actual. */
    private val goal: Double get() = if (stage == GuidedStage.POLISH) 1.0 else maxOf(phraseSpeed, startSpeed)

    private fun firstStage() = if (twoHands) GuidedStage.RIGHT else GuidedStage.BOTH_WAIT

    /** Orden de pasos de una frase. */
    private fun order(): List<GuidedStage> {
        val l = ArrayList<GuidedStage>()
        if (twoHands) { l += GuidedStage.RIGHT; l += GuidedStage.LEFT }
        l += GuidedStage.BOTH_WAIT; l += GuidedStage.BOTH_TEMPO
        if (phraseIndex > 0) l += GuidedStage.CHAIN
        return l
    }

    val task: GuidedTask get() {
        val ph = phrases[phraseIndex.coerceAtMost(phrases.size - 1)]
        return when (stage) {
            GuidedStage.RIGHT -> GuidedTask(stage, phraseIndex, ph.fromBar, ph.toBar, HandSelection.RIGHT, false, speed)
            GuidedStage.LEFT -> GuidedTask(stage, phraseIndex, ph.fromBar, ph.toBar, HandSelection.LEFT, false, speed)
            GuidedStage.BOTH_WAIT -> GuidedTask(stage, phraseIndex, ph.fromBar, ph.toBar, HandSelection.BOTH, false, speed)
            GuidedStage.BOTH_TEMPO -> GuidedTask(stage, phraseIndex, ph.fromBar, ph.toBar, HandSelection.BOTH, true, speed)
            GuidedStage.CHAIN -> GuidedTask(stage, phraseIndex, phrases[phraseIndex - 1].fromBar, ph.toBar, HandSelection.BOTH, true, speed)
            GuidedStage.FIX_BAR -> GuidedTask(stage, phraseIndex, fixBar!!, fixBar!!, HandSelection.BOTH, false, speed)
            GuidedStage.WHOLE, GuidedStage.POLISH, GuidedStage.DONE -> GuidedTask(stage, phraseIndex, phrases.first().fromBar, totalBars, HandSelection.BOTH, true, speed)
        }
    }

    /** Lo que el profesor dice antes de empezar el paso actual. */
    fun instruction(): String {
        val t = task
        val c = "compases ${t.fromBar}–${t.toBar}"
        val n = "frase ${phraseIndex + 1} de ${phrases.size}"
        return when (stage) {
            GuidedStage.RIGHT -> "Empezamos la $n ($c) con la mano derecha sola. Sin prisa: la partitura te espera. Necesito $GOOD_STREAK vueltas seguidas al $GOOD % o más."
            GuidedStage.LEFT -> "Ahora la mano izquierda sola, mismos compases ($c). Fíjate en los saltos y en la digitación."
            GuidedStage.BOTH_WAIT -> if (twoHands) "Juntamos las dos manos ($c), sin prisa. Mira que cada acorde suene a la vez." else "Toca la $n ($c) sin prisa: la partitura te espera."
            GuidedStage.BOTH_TEMPO -> "Ahora al ritmo, con cuenta de entrada, al ${pct(speed)} % del tempo ($c). Subo el tempo cada vez que la toques bien; la doy por buena al ${pct(goal)} %."
            GuidedStage.CHAIN -> "Encadena la frase anterior con esta ($c), al ritmo, al ${pct(speed)} % del tempo, sin pararte entre las dos."
            GuidedStage.FIX_BAR -> "Te atascas en el compás ${fixBar}. Tócalo solo, muy despacio, hasta que salga limpio $GOOD_STREAK veces; luego volvemos a lo de antes."
            GuidedStage.WHOLE -> "¡Ya tienes todas las frases! Ahora la obra completa al ritmo, al ${pct(speed)} % del tempo, hasta llegar al ${pct(goal)} %."
            GuidedStage.POLISH -> "¡La obra completa ya sale al ${pct(phraseSpeed)} %! Ahora la subimos poco a poco hasta el tempo real (100 %). Vamos al ${pct(speed)} %."
            GuidedStage.DONE -> "¡Obra aprendida al tempo real! Enhorabuena."
        }
    }

    private fun pct(x: Double) = Math.round(x * 100).toInt()

    /**
     * Apunta el resultado de una vuelta ([percent] de acierto y fallos por compás) y decide el siguiente paso.
     * Devuelve el comentario del profesor sobre esa vuelta.
     */
    fun onRound(percent: Int, errorsByBar: Map<Int, Int>): String {
        if (stage == GuidedStage.DONE) return instruction()
        rounds++
        val good = percent >= GOOD
        val atTempo = task.atTempo
        var msg = "Vuelta $rounds: $percent %."

        // ¿Atasco en un compás? (pasos con las dos manos, dos vueltas flojas seguidas en el mismo compás)
        val weak = errorsByBar.entries.filter { it.value >= 2 }.maxByOrNull { it.value }?.key
        if (!good && stage != GuidedStage.FIX_BAR && stage != GuidedStage.RIGHT && stage != GuidedStage.LEFT &&
            weak != null && weak == lastWeakBar && task.fromBar != task.toBar) {
            fixReturn = stage; fixBar = weak; stage = GuidedStage.FIX_BAR; streak = 0; rounds = 0; lastWeakBar = null
            return "$msg Vamos a arreglar el compás $weak por separado."
        }
        lastWeakBar = if (good) null else weak

        if (!atTempo) {
            if (stage == GuidedStage.RIGHT && rounds == 1) rightFirst = percent
            if (stage == GuidedStage.LEFT && rounds == 1) leftFirst = percent
            if (good) streak++ else streak = 0
            // Una mano que sale perfecta a la primera ya está; si la izquierda va peor que la derecha, una vuelta más.
            val lf = leftFirst; val rf = rightFirst
            val need = if (stage == GuidedStage.LEFT && lf != null && rf != null && lf < rf) GOOD_STREAK + 1 else GOOD_STREAK
            val passed = (percent == 100 && rounds == 1 && (stage == GuidedStage.RIGHT || stage == GuidedStage.LEFT)) || streak >= need
            if (passed) return "$msg " + passedMsg()
            msg += if (good) " Bien: llevas $streak de $need seguidas." else " Repite con calma; mira dónde fallas antes de empezar."
            return msg
        }
        // Al ritmo
        if (good) {
            if (speed >= goal - 1e-6) return "$msg " + passedMsg()
            speed = minOf(goal, speed + 0.05)
            msg += " ¡Bien! Subo el tempo al ${pct(speed)} %."
        } else if (percent < 70 && speed > MIN_SPEED + 1e-6 && slowDownOnMistakes) {
            speed = maxOf(MIN_SPEED, speed - 0.05)
            msg += " Bajo el tempo al ${pct(speed)} % para que salga limpio."
        } else msg += " Otra vez, al mismo tempo."
        return msg
    }

    /** Paso superado: el compás difícil vuelve solo a lo de antes; lo demás espera a que pulses «Progresar». */
    private fun passedMsg(): String {
        if (stage == GuidedStage.FIX_BAR) return "¡Superado! " + advance()
        val first = !ready
        ready = true
        return if (first) "¡Superado! Cuando quieras, pulsa «Progresar» (${nextLabel()}). Mientras, seguimos con esto."
        else "Sigue saliendo bien. Pulsa «Progresar» cuando quieras."
    }

    /** Qué viene después del paso actual (para el botón «Progresar»). */
    fun nextLabel(): String {
        if (stage == GuidedStage.WHOLE) return GuidedStage.POLISH.etiqueta.lowercase()
        if (stage == GuidedStage.POLISH) return "terminar"
        val o = order()
        val i = o.indexOf(if (stage == GuidedStage.FIX_BAR) (fixReturn ?: GuidedStage.BOTH_WAIT) else stage)
        if (i >= 0 && i + 1 < o.size) return o[i + 1].etiqueta.lowercase()
        return if (phraseIndex + 1 < phrases.size) "frase ${phraseIndex + 2}" else "obra completa"
    }

    /** El alumno pulsa «Progresar»: pasa al siguiente paso. */
    fun advanceNow(): String = advance()

    /** Pasa al siguiente paso y devuelve su instrucción. */
    private fun advance(): String {
        streak = 0; rounds = 0; lastWeakBar = null; ready = false
        if (stage == GuidedStage.FIX_BAR) {
            stage = fixReturn ?: GuidedStage.BOTH_WAIT; fixBar = null; fixReturn = null
            return instruction()
        }
        if (stage == GuidedStage.WHOLE) { stage = GuidedStage.POLISH; speed = minOf(1.0, maxOf(speed, phraseSpeed) + 0.05); return instruction() }
        if (stage == GuidedStage.POLISH) { stage = GuidedStage.DONE; return instruction() }
        val o = order()
        val i = o.indexOf(stage)
        val wasTempo = task.atTempo
        if (i >= 0 && i + 1 < o.size) {
            stage = o[i + 1]
            if (task.atTempo && !wasTempo) speed = startSpeed
            else if (stage == GuidedStage.CHAIN) speed = maxOf(startSpeed, speed - 0.1)
            return instruction()
        }
        // Frase terminada
        rightFirst = null; leftFirst = null
        if (phraseIndex + 1 < phrases.size) {
            phraseIndex++; stage = firstStage(); speed = startSpeed
        } else {
            stage = GuidedStage.WHOLE; speed = startSpeed
        }
        return instruction()
    }

    /** Salta el paso actual (si el alumno ya lo domina). */
    fun skip(): String = advance()

    /** Vuelve a empezar la frase actual desde el primer paso. */
    fun restartPhrase(): String {
        ready = false; stage = firstStage(); streak = 0; rounds = 0; speed = startSpeed; fixBar = null; fixReturn = null; lastWeakBar = null; rightFirst = null; leftFirst = null
        return instruction()
    }

    /** Estado para guardar el progreso: "frase;paso;velocidad". */
    fun save(): String = "$phraseIndex;${if (stage == GuidedStage.FIX_BAR) (fixReturn ?: GuidedStage.BOTH_WAIT).name else stage.name};$speed"

    fun restore(s: String?) {
        val p = s?.split(";") ?: return
        if (p.size < 3) return
        val pi = p[0].toIntOrNull() ?: return
        val st = runCatching { GuidedStage.valueOf(p[1]) }.getOrNull() ?: return
        if (pi !in phrases.indices) return
        phraseIndex = pi
        stage = when {
            (st == GuidedStage.RIGHT || st == GuidedStage.LEFT) && !twoHands -> GuidedStage.BOTH_WAIT
            st == GuidedStage.CHAIN && pi == 0 -> GuidedStage.BOTH_TEMPO
            else -> st
        }
        speed = p[2].toDoubleOrNull()?.coerceIn(MIN_SPEED, 1.0) ?: startSpeed
        streak = 0; rounds = 0; ready = false
    }

    /** Pasos completados sobre el total (para la barra de progreso). */
    val progress: Float get() {
        val perPhrase = (if (twoHands) 2 else 0) + 2
        val total = phrases.size * perPhrase + (phrases.size - 1) + 1
        if (stage == GuidedStage.DONE) return 1f
        if (stage == GuidedStage.WHOLE) return (total - 1).toFloat() / total
        if (stage == GuidedStage.POLISH) return (total - 0.5f) / total
        var done = 0
        for (k in 0 until phraseIndex) done += perPhrase + (if (k > 0) 1 else 0)
        val o = order()
        val cur = if (stage == GuidedStage.FIX_BAR) (fixReturn ?: GuidedStage.BOTH_WAIT) else stage
        done += o.indexOf(cur).coerceAtLeast(0)
        return done.toFloat() / total
    }
}
