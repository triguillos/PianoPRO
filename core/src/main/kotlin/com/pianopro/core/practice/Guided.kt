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
    JOIN("Unión"),
    READ("Primera lectura de la obra"),
    HARD("Lo más difícil, primero"),
    REVIEW("Repaso"),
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
 *  - Pasos al ritmo: empieza al [startSpeed] del tempo, sube entre el 5 y el 15 % con cada vuelta buena (menos si va muy lento, ver [raise]) y baja si sale mal
 *    (salvo con [slowDownOnMistakes] desactivado: entonces se queda al mismo tempo);
 *    se supera con una vuelta buena a [phraseSpeed]. Con [tempoOf], los dos se calculan para cada pasaje según lo que
 *    cuesta ([RehearsalTempo]); sin él, valen los mismos para toda la obra.
 *  - Con la obra completa al [phraseSpeed], se sigue subiendo poco a poco hasta el tempo real.
 *  - Si te atascas (dos vueltas flojas seguidas con fallos en el mismo compás), te manda ese compás solo,
 *    sin prisa, y luego vuelve a donde estabas.
 *  - Si al tocar frases seguidas el tropiezo está en el paso de una a otra ([JOIN_ROUNDS] vueltas seguidas con la mayoría
 *    de los fallos en el último compás de una o el primero de la siguiente), ensaya solo esos dos compases, al mismo
 *    tempo, hasta que salgan bien [GOOD_STREAK] veces seguidas, y vuelve solo a donde estabas.
 *  - Con [explore], una obra corta empieza con una pasada entera sin prisa (para conocerla; da igual cómo salga) y sigue con
 *    los compases más difíciles ([hardBars], o donde más se haya fallado en esa pasada) antes de ir frase a frase.
 *  - Con [alternate], antes de encadenar cada frase se toca una vez otra anterior, para no agotar una y olvidar las demás.
 *  - Repaso ([startReview]): lo aprendido otro día se toca una vez, al ritmo y sin ayuda, y se repiten solo las frases que fallen.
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
    private val explore: Boolean = false,
    private val hardBars: IntRange? = null,
    private val alternate: Boolean = false,
    /** Tempo de cada pasaje (del compás, al compás, mano). null = [startSpeed] y [phraseSpeed] en todos. */
    var tempoOf: ((Int, Int, HandSelection) -> TempoPlan)? = null,
    /** Si una mano toca algo entre dos compases: en las frases de una sola mano no se ensaya la otra. */
    private val plays: (Int, Int, HandSelection) -> Boolean = { _, _, _ -> true },
) {
    companion object {
        const val GOOD = 90
        const val GOOD_STREAK = 3
        const val MIN_SPEED = 0.2
        /** Vueltas seguidas tropezando en la misma unión para ensayarla aparte. */
        const val JOIN_ROUNDS = 2
        /** Fallos mínimos en la unión para que la vuelta cuente como tropiezo (uno suelto no cuenta). */
        const val JOIN_ERRORS = 2
        private const val JOIN_MARK = "UNION"
        /** Las obras más largas no se empiezan con una pasada entera. */
        const val READ_MAX_BARS = 40
        /** Fallos en una frase para repetirla en el repaso aunque la vuelta haya salido bien. */
        const val REVIEW_ERRORS = 3

        /**
         * Cuánto sube el tempo tras una vuelta buena: 15 % si es perfecta, 10 % si casi, 5 % si es buena. A velocidades bajas
         * sube menos (como mucho, la cuarta parte de la que se lleva): pasar del 30 al 45 % es tocar la mitad más rápido.
         */
        fun raise(percent: Int, speed: Double): Double {
            val full = if (percent >= 100) 0.15 else if (percent >= 97) 0.10 else 0.05
            return minOf(full, maxOf(0.05, Math.floor(speed * 5 + 1e-6) / 20))
        }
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
    /** Unión que se está ensayando: índice de la frase que acaba en ella (la siguiente empieza en el otro compás). */
    private var join: Int? = null
    private var joinReturn: GuidedStage? = null
    /** Unión en la que se tropezó en la última vuelta, y cuántas vueltas seguidas van. */
    private var lastJoin: Int? = null
    private var joinMisses = 0
    /** Porcentaje de la primera vuelta de cada mano en la frase actual (para dar más trabajo a la más débil). */
    private var rightFirst: Int? = null
    private var leftFirst: Int? = null
    /** Vueltas perfectas seguidas (dos bastan en los pasos sin prisa). */
    private var perfect = 0
    /** La última subida de tempo fue un salto grande: si la vuelta siguiente no sale, se deshace una parte. */
    private var jumped = false
    /** Compases difíciles que se ensayan antes de empezar. */
    private var hard: IntRange? = hardBars
    /** Repaso: frases que quedan por comprobar (de un tirón o una a una), y a dónde se vuelve. */
    private val review = ArrayDeque<IntRange>()
    private var reviewReturn: GuidedStage? = null
    private var reviewSpeed = 0.0

    init { stage = openingStage(); speed = plan.start }

    private val reads get() = explore && phrases.size > 1 && totalBars <= READ_MAX_BARS
    /** El pasaje difícil solo se adelanta si no está ya en la primera frase. */
    private fun hardStage() = if (explore && phrases.size > 1 && hard?.let { it.first > phrases[0].toBar } == true) GuidedStage.HARD else firstStage()
    private fun openingStage() = if (reads) GuidedStage.READ else hardStage()

    /** Las dos manos tocan en la frase actual. */
    private val twoHands: Boolean get() = hasLeft && hasRight && phrases[phraseIndex.coerceAtMost(phrases.size - 1)].let {
        plays(it.fromBar, it.toBar, HandSelection.RIGHT) && plays(it.fromBar, it.toBar, HandSelection.LEFT) }

    /** Obra sencilla que ya sale entera a su tempo: no queda nada que subir. */
    private val wholeAtFullTempo get() = speed >= 1.0 - 1e-6

    /** Tempo que hay que alcanzar en el paso actual. */
    private val goal: Double get() = if (stage == GuidedStage.POLISH) 1.0 else plan.goal

    /** De qué tempo a qué tempo se ensaya lo que toca ahora. */
    val plan: TempoPlan get() = task.let { planFor(it.fromBar, it.toBar, it.hand) }

    private fun planFor(from: Int, to: Int, hand: HandSelection) =
        tempoOf?.invoke(from, to, hand) ?: TempoPlan(startSpeed, maxOf(phraseSpeed, startSpeed))

    /** El alumno elige a mano el tempo del paso actual; desde ahí sigue subiendo o bajando como siempre. */
    fun choose(v: Double) { if (task.atTempo) speed = v.coerceIn(MIN_SPEED, 1.0) }

    /** Se ha cambiado a mano el tempo de inicio: si el paso actual va al ritmo, se nota en la vuelta siguiente. */
    fun retune() {
        if (task.atTempo && stage != GuidedStage.POLISH && stage != GuidedStage.DONE) speed = plan.start
    }

    /** Nombre del paso para enseñarlo: en una obra de una sola mano no hay manos que juntar. */
    fun label(stage: GuidedStage): String = when {
        twoHands -> stage.etiqueta
        stage == GuidedStage.BOTH_WAIT -> "Sin prisa"
        stage == GuidedStage.BOTH_TEMPO -> "Al ritmo"
        else -> stage.etiqueta
    }

    private fun firstStage() = if (twoHands) GuidedStage.RIGHT else GuidedStage.BOTH_WAIT

    /** El paso en el que se está, sin contar los desvíos (compás difícil, unión). */
    private val baseStage: GuidedStage get() = when (stage) {
        GuidedStage.FIX_BAR -> fixReturn ?: GuidedStage.BOTH_WAIT
        GuidedStage.JOIN -> joinReturn ?: GuidedStage.CHAIN
        GuidedStage.REVIEW -> reviewReturn ?: firstStage()
        else -> stage
    }

    /** Frases ya aprendidas mientras se va frase a frase (con la obra completa en marcha no hace falta repasar aparte). */
    val learned: Int get() = when (baseStage) { GuidedStage.WHOLE, GuidedStage.POLISH, GuidedStage.DONE -> 0; else -> phraseIndex }

    /** Empieza el repaso de lo aprendido desde la frase [fromPhrase] (como mucho, las cuatro últimas). */
    fun startReview(fromPhrase: Int): Boolean {
        if (learned == 0 || stage == GuidedStage.REVIEW) return false
        enterReview(maxOf(fromPhrase.coerceIn(0, learned - 1), learned - 4) until learned)
        return true
    }

    private fun enterReview(which: IntRange) {
        val back = baseStage
        clearDetours()
        reviewReturn = back; reviewSpeed = speed
        review.clear(); review.add(which)
        stage = GuidedStage.REVIEW; speed = plan.goal; streak = 0; rounds = 0; perfect = 0; jumped = false
    }

    private fun leaveReview(intro: String): String {
        stage = baseStage; speed = reviewSpeed
        review.clear(); reviewReturn = null; streak = 0; rounds = 0; perfect = 0; jumped = false
        return "$intro " + instruction()
    }

    private fun onReviewRound(percent: Int, good: Boolean, errorsByBar: Map<Int, Int>): String {
        val now = review.first()
        fun errors(i: Int) = (phrases[i].fromBar..phrases[i].toBar).sumOf { errorsByBar[it] ?: 0 }
        if (now.first != now.last) {
            // De un tirón: se repiten solo las frases que han fallado
            val bad = now.filter { errors(it) >= if (good) REVIEW_ERRORS else 1 }.ifEmpty { if (good) emptyList() else now.toList() }
            review.clear(); bad.forEach { review.add(it..it) }
            if (bad.isEmpty()) return leaveReview("¡Lo recuerdas! Seguimos donde lo dejamos.")
            return "Repetimos solo lo que ha fallado: ${if (bad.size == 1) "la frase ${bad[0] + 1}" else "las frases " + bad.joinToString(", ") { "${it + 1}" }}."
        }
        val g = plan.goal
        if (good && speed >= g - 1e-6) {
            review.removeFirst(); if (review.isNotEmpty()) speed = plan.goal
            return if (review.isEmpty()) leaveReview("¡Recuperada!") else "¡Recuperada! " + instruction()
        }
        if (good) { speed = minOf(g, speed + raise(percent, speed)); return "¡Bien! Subo el tempo al ${pct(speed)} %." }
        if (percent < 70 && speed > MIN_SPEED + 1e-6 && slowDownOnMistakes) {
            speed = maxOf(MIN_SPEED, speed - 0.1)
            return "La recordamos más despacio, al ${pct(speed)} %."
        }
        return "Otra vez esta frase, al mismo tempo."
    }

    /** Uniones entre frases que caen dentro de un paso (índice de la frase que acaba en cada una). */
    private fun joinsIn(st: GuidedStage): IntRange = when (st) {
        GuidedStage.CHAIN -> (phraseIndex - 1)..(phraseIndex - 1)
        GuidedStage.WHOLE, GuidedStage.POLISH -> 0..(phrases.size - 2)
        else -> IntRange.EMPTY
    }

    /** La unión donde caen la mayoría de los fallos de la vuelta, si la hay. */
    private fun stumbledJoin(errorsByBar: Map<Int, Int>): Int? {
        val total = errorsByBar.values.sum()
        val t = task
        fun errors(i: Int) = (errorsByBar[phrases[i].toBar] ?: 0) + (errorsByBar[phrases[i + 1].fromBar] ?: 0)
        return joinsIn(stage)
            .filter { phrases[it].toBar > t.fromBar || phrases[it + 1].fromBar < t.toBar }   // si el paso ya es solo la unión, no hay nada que separar
            .filter { errors(it) >= JOIN_ERRORS && errors(it) * 2 > total }
            .maxByOrNull { errors(it) }
    }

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
            GuidedStage.JOIN -> GuidedTask(stage, phraseIndex, phrases[join!!].toBar, phrases[join!! + 1].fromBar, HandSelection.BOTH, true, speed)
            GuidedStage.READ -> GuidedTask(stage, phraseIndex, phrases.first().fromBar, totalBars, HandSelection.BOTH, false, speed)
            GuidedStage.HARD -> GuidedTask(stage, phraseIndex, hard!!.first, hard!!.last, HandSelection.BOTH, false, speed)
            GuidedStage.REVIEW -> review.first().let { GuidedTask(stage, phraseIndex, phrases[it.first].fromBar, phrases[it.last].toBar, HandSelection.BOTH, true, speed) }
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
            GuidedStage.JOIN -> "El tropiezo está en la unión: $c. Ensayamos solo esos dos hasta que salgan bien $GOOD_STREAK veces seguidas y volvemos a ${joinBack()}."
            GuidedStage.READ -> "Antes de estudiarla, una pasada entera sin prisa ($c) para conocerla: la partitura te espera y da igual si fallas. Si prefieres ir directo a la primera frase, salta este paso."
            GuidedStage.HARD -> "Empezamos por lo que más cuesta: $c, sin prisa y con calma. En cuanto salga limpio $GOOD_STREAK veces seguidas (o dos perfectas), vamos frase a frase."
            GuidedStage.REVIEW -> if (review.first().first == review.first().last) "Repaso de la frase ${review.first().first + 1} ($c), al ritmo, al ${pct(speed)} % del tempo."
                else "Antes de seguir, repaso de lo que ya sabías: $c de un tirón, al ritmo, al ${pct(speed)} % del tempo. Si algo falla, repetimos solo esa frase."
            GuidedStage.WHOLE -> "¡Ya tienes todas las frases! Ahora la obra completa al ritmo, al ${pct(speed)} % del tempo, hasta llegar al ${pct(goal)} %."
            GuidedStage.POLISH -> "¡La obra completa ya sale al ${pct(plan.goal)} %! Ahora la subimos poco a poco hasta el tempo real (100 %). Vamos al ${pct(speed)} %."
            GuidedStage.DONE -> "¡Obra aprendida al tempo real! Enhorabuena."
        }
    }

    private fun joinBack() = if (baseStage == GuidedStage.CHAIN) "las frases juntas" else "la obra completa"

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

        if (stage == GuidedStage.JOIN) return "$msg " + onJoinRound(percent, good)
        if (stage == GuidedStage.REVIEW) return "$msg " + onReviewRound(percent, good, errorsByBar)
        if (stage == GuidedStage.READ) {
            // Donde más se ha fallado al leerla es lo que hay que ensayar primero
            errorsByBar.entries.filter { it.key > phrases[0].toBar && it.value >= 3 }.maxByOrNull { it.value }
                ?.let { hard = it.key..minOf(totalBars, it.key + 1) }
            return "$msg Ya conoces la obra. " + advance()
        }

        // ¿Tropiezo en el paso de una frase a otra? (va antes que el compás difícil: aquí se ensayan los dos compases)
        val stumbled = stumbledJoin(errorsByBar)
        joinMisses = if (stumbled == null) 0 else if (stumbled == lastJoin) joinMisses + 1 else 1
        lastJoin = stumbled
        if (stumbled != null && joinMisses >= JOIN_ROUNDS) {
            joinReturn = stage; join = stumbled; stage = GuidedStage.JOIN
            streak = 0; rounds = 0; lastWeakBar = null; lastJoin = null; joinMisses = 0
            return "$msg " + instruction()
        }

        // ¿Atasco en un compás? (pasos con las dos manos, dos vueltas flojas seguidas en el mismo compás)
        val weak = errorsByBar.entries.filter { it.value >= 2 }.maxByOrNull { it.value }?.key
        if (!good && stage != GuidedStage.FIX_BAR && stage != GuidedStage.HARD && stage != GuidedStage.RIGHT && stage != GuidedStage.LEFT &&
            weak != null && weak == lastWeakBar && task.fromBar != task.toBar) {
            fixReturn = stage; fixBar = weak; stage = GuidedStage.FIX_BAR; streak = 0; rounds = 0; lastWeakBar = null
            return "$msg Vamos a arreglar el compás $weak por separado."
        }
        lastWeakBar = if (good) null else weak

        if (!atTempo) {
            if (stage == GuidedStage.RIGHT && rounds == 1) rightFirst = percent
            if (stage == GuidedStage.LEFT && rounds == 1) leftFirst = percent
            if (good) streak++ else streak = 0
            if (percent == 100) perfect++ else perfect = 0
            // Una mano que sale perfecta a la primera ya está; si la izquierda va peor que la derecha, una vuelta más.
            val lf = leftFirst; val rf = rightFirst
            val need = if (stage == GuidedStage.LEFT && lf != null && rf != null && lf < rf) GOOD_STREAK + 1 else GOOD_STREAK
            val passed = (percent == 100 && rounds == 1 && (stage == GuidedStage.RIGHT || stage == GuidedStage.LEFT)) || streak >= need || perfect >= 2
            if (passed) return "$msg " + passedMsg()
            msg += if (good) (if (perfect == 1) " Perfecta: con otra igual, superado." else " Bien: llevas $streak de $need seguidas.") else " Repite con calma; mira dónde fallas antes de empezar."
            return msg
        }
        // Al ritmo
        if (good) {
            if (speed >= goal - 1e-6) return "$msg " + passedMsg()
            val up = raise(percent, speed)
            jumped = up > 0.06
            speed = minOf(goal, speed + up)
            msg += " ¡Bien! Subo el tempo al ${pct(speed)} %."
        } else if (percent < 70 && speed > MIN_SPEED + 1e-6 && slowDownOnMistakes) {
            speed = maxOf(MIN_SPEED, speed - 0.05)
            msg += " Bajo el tempo al ${pct(speed)} % para que salga limpio."
            jumped = false
        } else if (jumped && slowDownOnMistakes) {
            jumped = false; speed = maxOf(MIN_SPEED, speed - 0.05)
            msg += " He subido demasiado de golpe: vamos al ${pct(speed)} %."
        } else msg += " Otra vez, al mismo tempo."
        return msg
    }

    /** Una vuelta de la unión: mismo tempo hasta que sale bien varias veces seguidas; si sale muy mal, baja como en los demás pasos. */
    private fun onJoinRound(percent: Int, good: Boolean): String {
        if (good) {
            streak++
            return if (streak >= GOOD_STREAK) leaveJoin("¡Unión resuelta!") else "Bien: llevas $streak de $GOOD_STREAK seguidas."
        }
        streak = 0
        if (percent < 70 && speed > MIN_SPEED + 1e-6 && slowDownOnMistakes) {
            speed = maxOf(MIN_SPEED, speed - 0.05)
            return "Bajo el tempo al ${pct(speed)} % para que la unión salga limpia."
        }
        return "Otra vez la unión, al mismo tempo."
    }

    /** Vuelve al paso en el que se estaba antes de la unión (si ya estaba superado, sigue superado). */
    private fun leaveJoin(intro: String): String {
        val back = joinBack()
        stage = baseStage; clearDetours(); streak = 0; rounds = 0
        return "$intro Volvemos a $back."
    }

    private fun clearDetours() {
        fixBar = null; fixReturn = null; lastWeakBar = null
        join = null; joinReturn = null; lastJoin = null; joinMisses = 0
        review.clear(); reviewReturn = null
    }

    /** Paso superado: el compás difícil vuelve solo a lo de antes; lo demás espera a que pulses «Progresar». */
    private fun passedMsg(): String {
        if (stage == GuidedStage.FIX_BAR || stage == GuidedStage.HARD) return "¡Superado! " + advance()
        val first = !ready
        ready = true
        return if (first) "¡Superado! Cuando quieras, pulsa «Progresar» (${nextLabel()}). Mientras, seguimos con esto."
        else "Sigue saliendo bien. Pulsa «Progresar» cuando quieras."
    }

    /** Qué viene después del paso actual (para el botón «Progresar»). */
    fun nextLabel(): String {
        if (baseStage == GuidedStage.WHOLE) return if (wholeAtFullTempo) "terminar" else label(GuidedStage.POLISH).lowercase()
        if (baseStage == GuidedStage.POLISH) return "terminar"
        if (baseStage == GuidedStage.READ || baseStage == GuidedStage.HARD) return "frase 1"
        val o = order()
        val i = o.indexOf(baseStage)
        if (i >= 0 && i + 1 < o.size) return label(o[i + 1]).lowercase()
        return if (phraseIndex + 1 < phrases.size) "frase ${phraseIndex + 2}" else "obra completa"
    }

    /** El alumno pulsa «Progresar»: pasa al siguiente paso (también desde la unión: el paso ya estaba superado). */
    fun advanceNow(): String {
        if (stage == GuidedStage.REVIEW) return leaveReview("Dejamos el repaso.")
        if (stage == GuidedStage.JOIN) { stage = baseStage; clearDetours() }
        return advance()
    }

    /** Pasa al siguiente paso y devuelve su instrucción. */
    private fun advance(): String {
        streak = 0; rounds = 0; lastWeakBar = null; lastJoin = null; joinMisses = 0; ready = false; perfect = 0; jumped = false
        if (stage == GuidedStage.READ) { stage = hardStage(); return instruction() }
        if (stage == GuidedStage.HARD) { stage = firstStage(); return instruction() }
        if (stage == GuidedStage.FIX_BAR) {
            stage = fixReturn ?: GuidedStage.BOTH_WAIT; fixBar = null; fixReturn = null
            return instruction()
        }
        if (stage == GuidedStage.WHOLE) {
            stage = if (wholeAtFullTempo) GuidedStage.DONE else GuidedStage.POLISH
            speed = minOf(1.0, maxOf(speed, plan.goal) + 0.05)
            return instruction()
        }
        if (stage == GuidedStage.POLISH) { stage = GuidedStage.DONE; return instruction() }
        val o = order()
        val i = o.indexOf(stage)
        val wasTempo = task.atTempo
        if (i >= 0 && i + 1 < o.size) {
            stage = o[i + 1]
            if (task.atTempo && !wasTempo) speed = plan.start
            else if (stage == GuidedStage.CHAIN) speed = plan.let { (speed - 0.1).coerceIn(it.start, it.goal) }
            if (alternate && stage == GuidedStage.CHAIN && phraseIndex >= 2) {
                val old = (phraseIndex * 7) % (phraseIndex - 1)   // una de antes, y no siempre la misma (la inmediata ya se encadena)
                enterReview(old..old)
                return "Para no olvidar lo de antes: " + instruction()
            }
            return instruction()
        }
        // Frase terminada
        rightFirst = null; leftFirst = null
        if (phraseIndex + 1 < phrases.size) {
            phraseIndex++; stage = firstStage()
        } else {
            stage = GuidedStage.WHOLE
        }
        speed = plan.start
        return instruction()
    }

    /** Salta el paso actual (si el alumno ya lo domina). En la unión, salta solo la unión y vuelve a donde estaba. */
    fun skip(): String = when (stage) {
        GuidedStage.JOIN -> leaveJoin("Dejamos la unión.")
        GuidedStage.REVIEW -> leaveReview("Dejamos el repaso.")
        GuidedStage.READ -> { hard = null; advance() }
        else -> advance()
    }

    /** Vuelve a empezar la frase actual desde el primer paso. */
    fun restartPhrase(): String {
        ready = false; clearDetours(); stage = firstStage(); streak = 0; rounds = 0; speed = plan.start; rightFirst = null; leftFirst = null
        return instruction()
    }

    /**
     * Estado para guardar el progreso: "frase;paso;velocidad" y, si se está ensayando una unión, ";UNION;compás" detrás
     * (el paso guardado es aquel al que se vuelve, así que las versiones anteriores también lo entienden).
     */
    fun save(): String = "$phraseIndex;${baseStage.name};${if (stage == GuidedStage.REVIEW) reviewSpeed else speed}" +
        (if (stage == GuidedStage.JOIN) ";$JOIN_MARK;${phrases[join!!].toBar}" else "")

    /** Vuelve al principio de todo («Olvidar el aprendizaje»). */
    fun reset() {
        phraseIndex = 0; clearDetours(); hard = hardBars; rightFirst = null; leftFirst = null
        streak = 0; rounds = 0; perfect = 0; jumped = false; ready = false; stage = openingStage(); speed = plan.start
    }

    /**
     * Recupera lo guardado. [ratio] = tempo al que se guardó / tempo de ahora: los escalones del 60, 80 y 100 % de una
     * obra comparten el ensayo, así que lo aprendido vale igual y solo cambia lo que queda por subir de tempo.
     */
    fun restore(s: String?, ratio: Double = 1.0) {
        val p = s?.split(";") ?: return
        if (p.size < 3) return
        val pi = p[0].toIntOrNull() ?: return
        val st = runCatching { GuidedStage.valueOf(p[1]) }.getOrNull() ?: return
        if (pi < 0) return
        phraseIndex = minOf(pi, phrases.size - 1)   // una frase que solo era silencio ahora va con la de antes
        clearDetours()
        stage = when {
            st == GuidedStage.JOIN || st == GuidedStage.FIX_BAR || st == GuidedStage.REVIEW -> GuidedStage.BOTH_WAIT   // no se guardan así
            st == GuidedStage.READ && !reads || st == GuidedStage.HARD -> hardStage()
            st == GuidedStage.DONE && ratio < 0.99 -> GuidedStage.POLISH   // aprendida en un escalón más lento
            (st == GuidedStage.RIGHT || st == GuidedStage.LEFT) && !twoHands -> GuidedStage.BOTH_WAIT
            st == GuidedStage.CHAIN && phraseIndex == 0 -> GuidedStage.BOTH_TEMPO
            else -> st
        }
        speed = p[2].toDoubleOrNull()?.let { if (ratio == 1.0) it else Math.round(it * ratio * 100) / 100.0 }?.coerceIn(if (ratio == 1.0) MIN_SPEED else plan.start, 1.0) ?: plan.start
        streak = 0; rounds = 0; ready = false; perfect = 0; jumped = false
        if (p.size >= 5 && p[3] == JOIN_MARK) {
            val bar = p[4].toIntOrNull()
            joinsIn(stage).firstOrNull { phrases[it].toBar == bar }?.let { joinReturn = stage; join = it; stage = GuidedStage.JOIN }
        }
    }

    /** Pasos completados sobre el total (para la barra de progreso). */
    val progress: Float get() {
        val perPhrase = (if (hasLeft && hasRight) 2 else 0) + 2
        val total = phrases.size * perPhrase + (phrases.size - 1) + 1
        if (stage == GuidedStage.DONE) return 1f
        if (baseStage == GuidedStage.WHOLE) return (total - 1).toFloat() / total
        if (baseStage == GuidedStage.POLISH) return (total - 0.5f) / total
        var done = 0
        for (k in 0 until phraseIndex) done += perPhrase + (if (k > 0) 1 else 0)
        val o = order()
        done += o.indexOf(baseStage).coerceAtLeast(0)
        return done.toFloat() / total
    }
}
