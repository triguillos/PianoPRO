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
    SECTION("Unir los últimos tramos"),
    SETTLE("Afianzar el tramo"),
    OTHER("Otra cosa, para descansar del tramo"),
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
 *  - Un fallo suelto no estropea una vuelta buena, pero fallar siempre en el mismo compás sí ([SameBar]): la vuelta no cuenta y ese compás
 *    se ensaya aparte. Si hay que apartarlo [MAX_FIXES] veces en el mismo paso, se recomienda dejarlo por hoy (con [tramos]).
 *  - Si te atascas (dos vueltas flojas seguidas con fallos en el mismo compás), te manda ese compás solo,
 *    sin prisa, y luego vuelve a donde estabas.
 *  - Si al tocar frases seguidas el tropiezo está en el paso de una a otra ([JOIN_ROUNDS] vueltas seguidas con la mayoría
 *    de los fallos en el último compás de una o el primero de la siguiente), ensaya solo esos dos compases, al mismo
 *    tempo, hasta que salgan bien [GOOD_STREAK] veces seguidas, y vuelve solo a donde estabas.
 *  - Con [explore], una obra corta empieza con una pasada entera sin prisa (para conocerla; da igual cómo salga) y sigue con
 *    los compases más difíciles ([hardBars], o donde más se haya fallado en esa pasada) antes de ir frase a frase.
 *  - Con [alternate], antes de encadenar cada frase se toca una vez otra anterior, para no agotar una y olvidar las demás.
 *  - Con [tramos], la obra se aprende por tramos (ver [Tramos]): al acabar las frases de uno se afianza entero ([SETTLE_ROUNDS] vueltas
 *    limpias y con el pulso firme, otra cosa, y otras tantas) y se recomienda dejar lo nuevo para mañana ([rest]); otro día se comprueba
 *    en frío ([startChecks]) antes de seguir. Cada [Tramos.GROUP] tramos se unen. Lo que ya se sabe por el Tutor ([knownOf]) no se repite.
 *    Un pasaje igual a otro ya aprendido tampoco se aprende de cero, y un tramo en el que todo se repite se toca una vez y no gasta el día.
 *    Si en un paso con las dos manos se deja de mejorar ([Improvement]), se baja el tempo y, si no basta, se recomienda parar.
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
    /** La obra por tramos; null = frase a frase hasta el final, sin reposo (piezas cortas). */
    val tramos: Tramos? = null,
    /** Lo que se sabe de cada frase por el Tutor. */
    private val knownOf: (Int) -> Known = { Known.NADA },
    private val today: () -> Long = { 0L },
    /** Compases en los que ya se venía tropezando. */
    private val trouble: () -> Set<Int> = { emptySet() },
) {
    /** Por qué conviene dejarlo por hoy: el tramo ya está aprendido o hoy ya no se mejora. */
    enum class Rest { APRENDIDO, SIN_MEJORAR }

    companion object {
        const val GOOD = 90
        const val GOOD_STREAK = 3
        /** Con un compás pendiente en el pasaje, la vuelta vale desde aquí si los fallos son sobre todo suyos. */
        const val SPARED = 75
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
        /** Vueltas limpias seguidas del tramo entero, antes y después de tocar otra cosa. */
        const val SETTLE_ROUNDS = 3
        /** Vueltas flojas de un compás suelto con las dos manos para pasar a ensayarlo por separado, y limpias de cada mano para juntarlas. */
        const val SPLIT_AFTER = 3
        const val HAND_ROUNDS = 2
        const val MAX_FIXES = 3
        /** Vueltas que se dan como mucho cada día a un compás pendiente. */
        const val DAILY_ROUNDS = 6
        private const val SERIES_MARK = "SERIE"
        /** Pasos en los que se mira si se sigue mejorando. */
        private val STEADY_WORK = setOf(GuidedStage.BOTH_WAIT, GuidedStage.BOTH_TEMPO, GuidedStage.CHAIN, GuidedStage.SETTLE, GuidedStage.SECTION)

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
    /** Tramos que quedan por comprobar en frío hoy, y si la vuelta de ahora es una de esas comprobaciones. */
    private val checks = ArrayDeque<Int>()
    private var cold = false
    /** El tramo que no ha salido en frío y se está reparando. */
    private var repairing: Int? = null
    /** Afianzar: false = las primeras vueltas; true = ya se ha tocado otra cosa entre medias. */
    private var secondSeries = false
    private val improvement = Improvement()
    /** Mano que se ensaya sola en el compás difícil (null = las dos). */
    private var fixHand: HandSelection? = null
    private var fixBad = 0
    private val sameBar = SameBar()
    /** Veces que se ha apartado cada compás en el paso actual. */
    private val fixes = HashMap<Int, Int>()
    /** Recomendación de dejarlo por hoy; se quita con [keepGoing]. */
    var rest: Rest? = null; private set
    /** El compás que hoy se resiste (null = el pasaje entero), y si ya se puede pasar a lo siguiente con [moveOn]. */
    var stuckBar: Int? = null; private set
    var canMove = false; private set
    /** Compases pendientes que faltan por tocar sueltos hoy, y si el de ahora es uno de ellos. */
    private val daily = ArrayDeque<Int>()
    private var dailyNow = false
    private val pending: Set<Int> get() = tramos?.pending ?: emptySet()
    private var reviewReturn: GuidedStage? = null
    private var reviewSpeed = 0.0

    init { stage = openingStage(); speed = plan.start }

    /** El tramo de una frase, y si es la primera o la última de él. */
    private fun tramoOf(phrase: Int): Int? = tramos?.at(phrases[phrase].fromBar)?.takeIf { it >= 0 }
    private fun phrasesOf(t: Int): IntRange = tramos!!.list[t].let { x -> phrases.indexOfFirst { it.fromBar == x.from }..phrases.indexOfFirst { it.toBar == x.to } }
    /** Todo el tramo se ha aprendido ya en el Tutor con las dos manos y a tempo: solo queda afianzarlo. */
    private fun known(t: Int) = phrasesOf(t).all { knows(it) == Known.JUNTAS }
    /** Lo que se sabe de una frase: por el Tutor o porque es igual que otra ya ensayada. */
    private fun knows(phrase: Int): Known = if (tramos?.repeatOf(phrase)?.let { it < phraseIndex } == true) Known.JUNTAS else knownOf(phrase)
    /** Todo el tramo repite lo de otros. */
    private fun copy(t: Int?) = t != null && tramos?.isCopy(t) == true
    /** Los tramos que se unen antes de empezar esta frase. */
    private fun sectionBefore(phrase: Int): IntRange? = tramoOf(phrase)?.takeIf { it > 0 && phrase == phrasesOf(it).first }?.let { tramos!!.group(it - 1) }

    /**
     * Pone el ensayo donde lo ha dejado el Tutor: se saltan los pasos que ya se saben. Se llama al abrir el ensayo, después de [restore].
     */
    fun follow() {
        if (tramos == null || stage == GuidedStage.WHOLE || stage == GuidedStage.POLISH || stage == GuidedStage.DONE) return
        val opening = stage == GuidedStage.READ || stage == GuidedStage.HARD
        if (opening && knownOf(0) == Known.NADA) return
        if (opening || skipKnown() || baseStage !in order()) {
            skipKnown(); clearDetours(); stage = order().first(); speed = plan.start; streak = 0; rounds = 0
            if (stage == GuidedStage.SETTLE || stage == GuidedStage.SECTION) speed = plan.goal
        }
    }
    /** En un tramo aprendido en el Tutor se va directo a la última frase, que es donde se afianza. */
    private fun skipKnown(): Boolean {
        val t = tramoOf(phraseIndex) ?: return false
        val last = phrasesOf(t).last
        if (!known(t) || phraseIndex == last || sectionBefore(phraseIndex) != null && stage == GuidedStage.SECTION) return false
        phraseIndex = last; return true
    }

    /** Lo que hay que comprobar hoy en frío antes de seguir (con la obra completa en marcha ya se toca todo seguido). */
    fun due(): List<Int> = if (learned == 0 || tramos == null) emptyList() else tramos.due(today()).filter { phrasesOf(it).last < learned }
    /** Hoy ya se ha aprendido un tramo y lo que toca ahora es nuevo. */
    fun enoughToday(): Boolean = tramos != null && stage != GuidedStage.DONE && stage != GuidedStage.POLISH && !copy(tramoOf(phraseIndex)) && tramos.full(today()) && streak == 0 && rounds == 0 &&
        stage == (if (baseStage == GuidedStage.WHOLE) GuidedStage.WHOLE else order().first())
    /** El alumno sigue aunque se le haya recomendado parar. */
    fun keepGoing() { rest = null; canMove = false; stuckBar = null; improvement.reset(); fixes.clear() }

    /** Segundo día sin mejorar: se deja como está y se pasa a lo siguiente. */
    fun moveOn(): String {
        keepGoing(); clearDetoursKeeping()
        if (stage != GuidedStage.SETTLE) return advance()
        tramos!!.learn(tramoOf(phraseIndex)!!, today())
        return advance()
    }
    private fun clearDetoursKeeping() { if (stage != baseStage) { stage = baseStage; clearDetours() } }

    /** Al empezar el día, cada compás pendiente se toca suelto un rato. Con la obra ya en marcha también. */
    fun startPending(): Boolean {
        if (stage in listOf(GuidedStage.DONE, GuidedStage.REVIEW, GuidedStage.READ, GuidedStage.HARD, GuidedStage.OTHER) || daily.isNotEmpty() || dailyNow) return false
        val l = pending.filter { b -> tramos!!.hard.getValue(b).last < today() }.sorted()
        if (l.isEmpty()) return false
        val back = baseStage; clearDetours(); stage = back
        daily.addAll(l); nextPending(back)
        return true
    }
    private fun nextPending(back: GuidedStage): String {
        fixReturn = back; fixBar = daily.removeFirst(); fixHand = null; fixBad = 0; dailyNow = true
        stage = GuidedStage.FIX_BAR; streak = 0; rounds = 0; perfect = 0; sameBar.reset()
        tramos!!.resists(fixBar!!, today())      // ya se ha trabajado hoy
        return instruction()
    }
    private fun onPendingRound(good: Boolean): String {
        val bar = fixBar!!; val back = fixReturn!!
        streak = if (good) streak + 1 else 0
        if (streak < GOOD_STREAK && rounds < DAILY_ROUNDS) return if (good) "Bien: llevas $streak de $GOOD_STREAK seguidas." else "Sin prisa. Vuelta $rounds de $DAILY_ROUNDS."
        val msg = if (streak >= GOOD_STREAK) { tramos!!.solved(bar); "¡El compás $bar ya sale! Deja de estar pendiente." } else "Suficiente por hoy con el compás $bar: mañana, otro poco."
        if (daily.isNotEmpty()) return "$msg " + nextPending(back)
        clearDetours(); stage = back; streak = 0; rounds = 0; perfect = 0
        return "$msg " + instruction()
    }

    /** Al empezar otro día: lo que toque comprobar en frío o, si no hay nada, el repaso de lo que se lleva del tramo sin terminar. */
    fun startDay(fromPhrase: Int): Boolean {
        val t = if (tramos == null || learned == 0) return startPending() || startReview(fromPhrase) else tramoOf(phraseIndex) ?: return false
        if (startChecks() || startPending()) return true
        // Todo el tramo se sabe ya por el Tutor: se va a afianzar, como se ha dicho allí, y afianzarlo es tocarlo entero
        if (stage == GuidedStage.SETTLE && known(t)) return false
        val first = phrasesOf(t).first
        return phraseIndex > first && startReview(maxOf(fromPhrase, first))
    }

    /** Lo que se había aprendido antes de que la obra fuera por tramos: lo último se comprueba hoy y lo demás se da por asentado. */
    fun adopt() {
        val t = tramos ?: return
        val whole = baseStage in listOf(GuidedStage.WHOLE, GuidedStage.POLISH, GuidedStage.DONE)
        t.adopt(if (whole) t.list.size else t.list.indices.count { phrasesOf(it).last < phraseIndex }, whole, today())
    }

    /** Empieza las comprobaciones en frío del día. */
    fun startChecks(): Boolean {
        val d = due(); if (d.isEmpty() || stage == GuidedStage.REVIEW) return false
        enterReview(phrasesOf(d.first()))
        checks.clear(); checks.addAll(d); cold = true
        return true
    }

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
        stage == GuidedStage.REVIEW && cold -> "A la primera, sin calentar"
        twoHands -> stage.etiqueta
        stage == GuidedStage.BOTH_WAIT -> "Sin prisa"
        stage == GuidedStage.BOTH_TEMPO -> "Al ritmo"
        else -> stage.etiqueta
    }

    private fun firstStage() = if (twoHands) GuidedStage.RIGHT else GuidedStage.BOTH_WAIT

    /** El paso en el que se está, sin contar los desvíos (compás difícil, unión). */
    private val baseStage: GuidedStage get() = when (stage) {
        GuidedStage.OTHER -> GuidedStage.SETTLE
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
        checks.clear(); cold = false; repairing = null
        return "$intro " + instruction()
    }

    /** Lo que sigue cuando se acaba de comprobar o de reparar un tramo: el siguiente que toque o volver a donde se estaba. */
    private fun nextCheck(intro: String): String {
        repairing?.let { tramos!!.learn(it, today()) }
        val fixed = repairing != null
        repairing = null; checks.removeFirst()
        if (checks.isEmpty()) return leaveReview(intro).also { if (fixed && tramos!!.full(today())) rest = Rest.APRENDIDO else if (startPending()) return "$intro " + instruction() }
        review.clear(); review.add(phrasesOf(checks.first())); cold = true; speed = plan.goal; streak = 0; rounds = 0
        return "$intro " + instruction()
    }

    private fun onColdRound(good: Boolean, steady: Boolean, errorsByBar: Map<Int, Int>): String {
        val t = checks.first(); val range = phrasesOf(t)
        fun errors(i: Int) = (phrases[i].fromBar..phrases[i].toBar).sumOf { if (it in pending) 0 else errorsByBar[it] ?: 0 }
        // Volver a fallar donde ya se tropezaba no es un fallo suelto
        val old = (trouble() - pending).filter { (errorsByBar[it] ?: 0) > 0 }.toSet()
        val bad = range.filter { i -> errors(i) >= (if (good) REVIEW_ERRORS else 1) || old.any { it in phrases[i].fromBar..phrases[i].toBar } }
            .ifEmpty { if (good && steady) emptyList() else range.toList() }
        cold = false
        tramos!!.check(t, bad.isEmpty(), today())
        if (bad.isEmpty()) return nextCheck(if (tramos.list[t].state == Tramo.State.ASENTADO) "¡Ha salido otra vez a la primera! Este tramo queda asentado." else "¡Ha salido a la primera! Se mantiene.")
        repairing = t; review.clear(); bad.forEach { review.add(it..it) }
        return (if (good && !steady) "Las notas están, pero el pulso no va firme. " else "No ha salido a la primera, y es normal. ") +
            "Lo reparamos ahora y mañana lo comprobamos otra vez: ${if (bad.size == 1) "la frase ${bad[0] + 1}" else "las frases " + bad.joinToString(", ") { "${it + 1}" }}."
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
            if (review.isEmpty() && repairing != null) return nextCheck("¡Recuperada!")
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
        GuidedStage.SETTLE, GuidedStage.SECTION -> task.let { t -> phrases.indexOfFirst { it.fromBar == t.fromBar } until phrases.indexOfFirst { it.toBar == t.toBar } }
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
        val t = tramoOf(phraseIndex)
        val settle = t != null && phraseIndex == phrasesOf(t).last
        if (sectionBefore(phraseIndex) != null) l += GuidedStage.SECTION
        // Lo que ya se sabe por el Tutor no se repite
        if (t != null && known(t) && settle) return l + GuidedStage.SETTLE
        val k = if (t == null) Known.NADA else knows(phraseIndex)
        if (twoHands && k == Known.NADA) { l += GuidedStage.RIGHT; l += GuidedStage.LEFT }
        if (k != Known.JUNTAS) l += GuidedStage.BOTH_WAIT
        l += GuidedStage.BOTH_TEMPO
        if (phraseIndex > 0) l += GuidedStage.CHAIN
        if (settle) l += GuidedStage.SETTLE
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
            GuidedStage.FIX_BAR -> GuidedTask(stage, phraseIndex, fixBar!!, fixBar!!, fixHand ?: HandSelection.BOTH, false, speed)
            GuidedStage.SETTLE -> tramos!!.list[tramoOf(phraseIndex)!!].let { GuidedTask(stage, phraseIndex, it.from, it.to, HandSelection.BOTH, true, speed) }
            GuidedStage.OTHER -> tramos!!.list[tramoOf(phraseIndex)!!].let { GuidedTask(stage, phraseIndex, it.from, it.to, if (twoHands) HandSelection.LEFT else HandSelection.BOTH, false, speed) }
            GuidedStage.SECTION -> (sectionBefore(phraseIndex) ?: 0..0).let { g -> GuidedTask(stage, phraseIndex, tramos!!.list[g.first].from, tramos.list[g.last].to, HandSelection.BOTH, true, speed) }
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
            GuidedStage.FIX_BAR -> when (fixHand) {
                null -> if (dailyNow) "El compás ${fixBar} está pendiente: unas vueltas solo a él, muy despacio, $DAILY_ROUNDS como mucho." else "Te atascas en el compás ${fixBar}. Tócalo solo, muy despacio, hasta que salga limpio $GOOD_STREAK veces; luego volvemos a lo de antes."
                HandSelection.LEFT -> "Ahora el compás ${fixBar} con la izquierda sola, $HAND_ROUNDS veces limpias."
                else -> "El compás ${fixBar} con las dos manos se resiste: primero la derecha sola, $HAND_ROUNDS veces limpias."
            }
            GuidedStage.SETTLE -> if (copy(tramoOf(phraseIndex))) "Los $c repiten lo que ya has aprendido: tócalos una vez de un tirón, al ritmo, al ${pct(speed)} %, y seguimos."
                else if (secondSeries) "Vuelve a los $c, al ritmo, al ${pct(speed)} %. Si siguen saliendo después de tocar otra cosa, van bien: $SETTLE_ROUNDS vueltas limpias seguidas."
                else "Ahora los $c de un tirón, al ritmo, al ${pct(speed)} %: $SETTLE_ROUNDS vueltas limpias seguidas, con el pulso firme. Después tocas otra cosa y vuelves."
            GuidedStage.OTHER -> if (twoHands) "Descansa del tramo: una vuelta con la izquierda sola, sin prisa ($c)." else "Descansa del tramo: una vuelta sin prisa ($c)."
            GuidedStage.SECTION -> "Antes de empezar otro tramo, une los últimos: $c seguidos, al ritmo, al ${pct(speed)} % del tempo."
            GuidedStage.JOIN -> "El tropiezo está en la unión: $c. Ensayamos solo esos dos hasta que salgan bien $GOOD_STREAK veces seguidas y volvemos a ${joinBack()}."
            GuidedStage.READ -> "Antes de estudiarla, una pasada entera sin prisa ($c) para conocerla: la partitura te espera y da igual si fallas. Si prefieres ir directo a la primera frase, salta este paso."
            GuidedStage.HARD -> "Empezamos por lo que más cuesta: $c, sin prisa y con calma. En cuanto salga limpio $GOOD_STREAK veces seguidas (o dos perfectas), vamos frase a frase."
            GuidedStage.REVIEW -> if (cold) "A la primera, sin calentar: los $c, al ritmo, al ${pct(speed)} % del tempo. Así vemos cuánto se ha quedado de otro día."
                else if (review.first().first == review.first().last) "Repaso de la frase ${review.first().first + 1} ($c), al ritmo, al ${pct(speed)} % del tempo."
                else "Antes de seguir, repaso de lo que ya sabías: $c de un tirón, al ritmo, al ${pct(speed)} % del tempo. Si algo falla, repetimos solo esa frase."
            GuidedStage.WHOLE -> "¡Ya tienes todas las frases! Ahora la obra completa al ritmo, al ${pct(speed)} % del tempo, hasta llegar al ${pct(goal)} %."
            GuidedStage.POLISH -> "¡La obra completa ya sale al ${pct(plan.goal)} %! Ahora la subimos poco a poco hasta el tempo real (100 %). Vamos al ${pct(speed)} %."
            GuidedStage.DONE -> "¡Obra aprendida al tempo real! Enhorabuena."
        }
    }

    private fun joinBack() = when (baseStage) { GuidedStage.CHAIN -> "las frases juntas"; GuidedStage.SETTLE -> "el tramo entero"; GuidedStage.SECTION -> "los tramos juntos"; else -> "la obra completa" }

    private fun pct(x: Double) = Math.round(x * 100).toInt()

    /**
     * Apunta el resultado de una vuelta ([percent] de acierto y fallos por compás) y decide el siguiente paso.
     * Devuelve el comentario del profesor sobre esa vuelta.
     */
    fun onRound(percent: Int, errorsByBar: Map<Int, Int>, steady: Boolean = true): String {
        val was = stage; val at = speed; val base = baseStage; val checking = cold
        // Tocarla entera otro día y que salga también cuenta como comprobación de los tramos que tocaban
        if (tramos != null && (base == GuidedStage.WHOLE || base == GuidedStage.POLISH) && stage != GuidedStage.JOIN && stage != GuidedStage.FIX_BAR && percent >= GOOD && steady) for (i in tramos.due(today())) tramos.check(i, true, today())
        val msg = judge(percent, errorsByBar, steady)
        if (tramos == null || checking || rest != null || stage == GuidedStage.DONE) return msg
        if (was != stage) { if (stage != GuidedStage.FIX_BAR && stage != GuidedStage.JOIN && was != GuidedStage.FIX_BAR && was != GuidedStage.JOIN) improvement.reset(); return msg }
        if (ready || was !in STEADY_WORK && !(was == GuidedStage.REVIEW && repairing != null)) return msg
        return when (improvement.lap(percent, at, percent >= GOOD && (steady || was != GuidedStage.SETTLE))) {
            Improvement.Advice.SEGUIR -> msg
            Improvement.Advice.CAMBIAR -> if (!task.atTempo || !slowDownOnMistakes || speed <= MIN_SPEED + 1e-6) "$msg Llevas unas vueltas sin mejorar: para un momento, mira la partitura y vuelve a intentarlo."
                else { speed = maxOf(MIN_SPEED, minOf(speed, at) - 0.1); "Vuelta $rounds: $percent %. Llevas unas vueltas sin mejorar: vamos más despacio, al ${pct(speed)} %." }
            Improvement.Advice.DESCANSAR -> { rest = Rest.SIN_MEJORAR; stuckBar = null; canMove = tramoOf(phraseIndex)?.let { stage != GuidedStage.REVIEW && tramos.resists(-1 - it, today()) } == true; "$msg Hoy esto ya no mejora. Déjalo descansar y mañana lo retomas." }
        }
    }

    private fun judge(percent: Int, errorsByBar: Map<Int, Int>, steady: Boolean): String {
        if (stage == GuidedStage.DONE) return instruction()
        rounds++
        // Una vuelta con el 90 % no vale si se falla siempre en el mismo compás
        val again = if (cold || stage == GuidedStage.READ || stage == GuidedStage.OTHER) null else sameBar.lap(if (dailyNow) errorsByBar else errorsByBar - pending)
        // Lo que falla en un compás pendiente no estropea la vuelta, si lo demás sale
        val spared = !dailyNow && percent in SPARED until GOOD && errorsByBar.filterKeys { it in pending }.values.sum().let { it > 0 && it >= errorsByBar.filterKeys { b -> b !in pending }.values.sum() }
        val good = (percent >= GOOD || spared) && again == null
        val atTempo = task.atTempo
        var msg = "Vuelta $rounds: $percent %." + if (percent >= GOOD && again != null) " Pero siempre tropiezas en el compás $again, así que no cuenta." else ""

        if (dailyNow && stage == GuidedStage.FIX_BAR) return "$msg " + onPendingRound(good)
        if (stage == GuidedStage.JOIN) return "$msg " + onJoinRound(percent, good)
        if (stage == GuidedStage.REVIEW) return "$msg " + if (cold) onColdRound(good, steady, errorsByBar) else onReviewRound(percent, good, errorsByBar)
        if (stage == GuidedStage.OTHER) { secondSeries = true; stage = GuidedStage.SETTLE; streak = 0; rounds = 0; speed = settleSpeed; return "$msg " + instruction() }
        if (stage == GuidedStage.READ) {
            // Donde más se ha fallado al leerla es lo que hay que ensayar primero
            errorsByBar.entries.filter { it.key > phrases[0].toBar && it.value >= 3 }.maxByOrNull { it.value }
                ?.let { hard = it.key..minOf(totalBars, it.key + 1) }
            return "$msg Ya conoces la obra. " + advance()
        }

        // ¿Tropiezo en el paso de una frase a otra? (va antes que el compás difícil: aquí se ensayan los dos compases)
        val stumbled = stumbledJoin(errorsByBar - pending)
        joinMisses = if (stumbled == null) 0 else if (stumbled == lastJoin) joinMisses + 1 else 1
        lastJoin = stumbled
        if (stumbled != null && joinMisses >= JOIN_ROUNDS) {
            joinReturn = stage; join = stumbled; stage = GuidedStage.JOIN
            streak = 0; rounds = 0; lastWeakBar = null; lastJoin = null; joinMisses = 0
            return "$msg " + instruction()
        }

        // ¿Atasco en un compás? (pasos con las dos manos, dos vueltas flojas seguidas en el mismo compás)
        val weak = errorsByBar.entries.filter { it.value >= 2 && it.key !in pending }.maxByOrNull { it.value }?.key
        val fix = again?.takeIf { percent >= GOOD } ?: weak?.takeIf { it == lastWeakBar }
        if (!good && stage != GuidedStage.FIX_BAR && stage != GuidedStage.HARD && stage != GuidedStage.RIGHT && stage != GuidedStage.LEFT &&
            fix != null && task.fromBar != task.toBar) {
            fixReturn = stage; fixBar = fix; stage = GuidedStage.FIX_BAR; streak = 0; rounds = 0; lastWeakBar = null; sameBar.reset()
            val n = (fixes[fix] ?: 0) + 1; fixes[fix] = n
            if (tramos != null && n >= MAX_FIXES) {
                fixes.remove(fix)
                if (tramos.resists(fix, today())) {
                    // Ya van dos días: no se aplaza más, se avanza y se toca suelto un poco cada día
                    stage = fixReturn!!; fixBar = null; fixReturn = null
                    return "$msg El compás $fix se resiste también hoy. Queda pendiente: sigues adelante y lo tocamos suelto un poco cada día."
                }
                rest = Rest.SIN_MEJORAR; stuckBar = fix
                return "$msg El compás $fix se resiste. Déjalo descansar y mañana lo retomas."
            }
            return "$msg Vamos a arreglar el compás $fix por separado."
        }
        lastWeakBar = if (good) null else weak

        if (stage == GuidedStage.FIX_BAR && twoHands) onFixRound(good)?.let { return "$msg $it" }
        if (stage == GuidedStage.SETTLE) return "$msg " + onSettleRound(percent, good, steady)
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

    /** El compás difícil: si con las dos manos no sale, cada mano sola y otra vez juntas. null = sigue como siempre. */
    private fun onFixRound(good: Boolean): String? {
        val bar = fixBar ?: return null
        if (tramos == null || !plays(bar, bar, HandSelection.RIGHT) || !plays(bar, bar, HandSelection.LEFT)) return null
        val h = fixHand
        if (h == null) {
            fixBad = if (good) 0 else fixBad + 1
            if (fixBad < SPLIT_AFTER) return null
            fixBad = 0; fixHand = HandSelection.RIGHT; streak = 0; sameBar.reset()
            return instruction()
        }
        if (!good) { streak = 0; return "Otra vez, con calma." }
        if (++streak < HAND_ROUNDS) return "Bien: una más."
        streak = 0; sameBar.reset(); fixHand = if (h == HandSelection.RIGHT) HandSelection.LEFT else null
        return if (fixHand != null) instruction() else "Ahora el compás $bar con las dos manos."
    }

    /** Lo siguiente es solo tocar una vez un tramo repetido: aún no hay que parar. */
    private fun nextIsCopy() = stage == GuidedStage.SETTLE && copy(tramoOf(phraseIndex))

    private var settleSpeed = 0.0
    private fun onSettleRound(percent: Int, good: Boolean, steady: Boolean): String {
        if (good && steady) {
            streak++
            if (copy(tramoOf(phraseIndex))) {
                val t = tramoOf(phraseIndex)!!; tramos!!.learn(t, today()); tramos.solved(-1 - t); advance()
                if (tramos.full(today()) && !nextIsCopy()) rest = Rest.APRENDIDO
                return "¡Sale! Era un pasaje repetido, así que no hay que aprenderlo otra vez. " + instruction()
            }
            if (streak < SETTLE_ROUNDS) return "Limpia: llevas $streak de $SETTLE_ROUNDS seguidas."
            settleSpeed = speed
            if (!secondSeries) {
                // Entre medias, un tramo anterior; en el primero, una mano sola
                val t = tramoOf(phraseIndex)!!
                if (t > 0) { enterReview(phrasesOf((phraseIndex * 7) % t)); secondSeries = true; return "¡Bien! Ahora toca otra cosa y luego vuelves. " + instruction() }
                stage = GuidedStage.OTHER; streak = 0; rounds = 0; speed = plan.start
                return "¡Bien! " + instruction()
            }
            tramoOf(phraseIndex)!!.let { tramos!!.learn(it, today()); tramos.solved(-1 - it) }
            val done = "¡Tramo aprendido! Mañana lo compruebas a la primera; solo entonces sabremos si se ha quedado."
            advance()
            if (nextIsCopy()) return "¡Tramo aprendido! Mañana lo compruebas a la primera. " + instruction()
            if (!tramos!!.full(today()) && stage != GuidedStage.WHOLE) return "¡Tramo aprendido! Mañana lo compruebas a la primera. Hoy te da tiempo a otro. " + instruction()
            rest = Rest.APRENDIDO
            return done
        }
        streak = 0
        if (good) return "Las notas están, pero el pulso no va firme: esta vuelta no cuenta. Escucha el metrónomo."
        if (percent < 70 && speed > MIN_SPEED + 1e-6 && slowDownOnMistakes) { speed = maxOf(MIN_SPEED, speed - 0.05); return "Bajo el tempo al ${pct(speed)} % para que salga limpio." }
        return "Otra vez, al mismo tempo."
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
        fixBar = null; fixReturn = null; lastWeakBar = null; fixHand = null; fixBad = 0
        join = null; joinReturn = null; lastJoin = null; joinMisses = 0
        review.clear(); reviewReturn = null; checks.clear(); cold = false; repairing = null; sameBar.reset(); daily.clear(); dailyNow = false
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
        if (baseStage == GuidedStage.SETTLE) return if (phraseIndex + 1 < phrases.size) "tramo siguiente" else "obra completa"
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
        sameBar.reset(); if (stage != GuidedStage.FIX_BAR) fixes.clear()
        if (dailyNow) { val back = fixReturn!!; if (daily.isNotEmpty()) return nextPending(back); clearDetours(); stage = back; return instruction() }
        if (stage == GuidedStage.READ) { stage = hardStage(); return instruction() }
        if (stage == GuidedStage.HARD) { stage = firstStage(); return instruction() }
        if (stage == GuidedStage.FIX_BAR) {
            stage = fixReturn ?: GuidedStage.BOTH_WAIT; fixBar = null; fixReturn = null; fixHand = null; fixBad = 0
            return instruction()
        }
        if (stage == GuidedStage.WHOLE) {
            stage = if (wholeAtFullTempo) GuidedStage.DONE else GuidedStage.POLISH
            speed = minOf(1.0, maxOf(speed, plan.goal) + 0.05)
            return instruction()
        }
        if (stage == GuidedStage.POLISH) { stage = GuidedStage.DONE; return instruction() }
        if (stage == GuidedStage.OTHER) stage = GuidedStage.SETTLE
        val o = order()
        val i = o.indexOf(stage)
        val wasTempo = task.atTempo
        if (i >= 0 && i + 1 < o.size) {
            if (stage == GuidedStage.SECTION && skipKnown()) { secondSeries = false; stage = GuidedStage.SETTLE; speed = plan.goal; return instruction() }
            stage = o[i + 1]
            if (stage == GuidedStage.SETTLE) { secondSeries = false; speed = plan.goal }
            else if (o[i] == GuidedStage.SECTION) speed = plan.start
            else if (task.atTempo && !wasTempo) speed = plan.start
            else if (stage == GuidedStage.CHAIN) speed = plan.let { (speed - 0.1).coerceIn(it.start, it.goal) }
            if (alternate && stage == GuidedStage.CHAIN && phraseIndex >= 2) {
                val old = (phraseIndex * 7) % (phraseIndex - 1)   // una de antes, y no siempre la misma (la inmediata ya se encadena)
                enterReview(old..old)
                return "Para no olvidar lo de antes: " + instruction()
            }
            return instruction()
        }
        // Frase terminada
        rightFirst = null; leftFirst = null; secondSeries = false; improvement.reset()
        if (phraseIndex + 1 < phrases.size) {
            phraseIndex++
            if (tramos == null) stage = firstStage() else { if (sectionBefore(phraseIndex) == null) skipKnown(); stage = order().first() }
        } else {
            stage = GuidedStage.WHOLE
        }
        speed = if (stage == GuidedStage.SETTLE || stage == GuidedStage.SECTION) plan.goal else plan.start
        return instruction()
    }

    /** Salta el paso actual (si el alumno ya lo domina). En la unión, salta solo la unión y vuelve a donde estaba. */
    fun skip(): String = when (stage) {
        GuidedStage.OTHER -> { secondSeries = true; stage = GuidedStage.SETTLE; streak = 0; rounds = 0; speed = settleSpeed; instruction() }
        GuidedStage.SETTLE -> { tramos!!.learn(tramoOf(phraseIndex)!!, today()); advance() }
        GuidedStage.JOIN -> leaveJoin("Dejamos la unión.")
        GuidedStage.REVIEW -> leaveReview("Dejamos el repaso.")
        GuidedStage.READ -> { hard = null; advance() }
        else -> advance()
    }

    /** Vuelve a empezar la frase actual desde el primer paso. */
    fun restartPhrase(): String {
        ready = false; clearDetours(); secondSeries = false; rest = null; improvement.reset(); stage = firstStage(); streak = 0; rounds = 0; speed = plan.start; rightFirst = null; leftFirst = null
        return instruction()
    }

    /**
     * Estado para guardar el progreso: "frase;paso;velocidad" y, si se está ensayando una unión, ";UNION;compás" detrás
     * (el paso guardado es aquel al que se vuelve, así que las versiones anteriores también lo entienden).
     */
    fun save(): String = "$phraseIndex;${baseStage.name};${if (stage == GuidedStage.REVIEW) reviewSpeed else speed}" +
        (if (stage == GuidedStage.JOIN) ";$JOIN_MARK;${phrases[join!!].toBar}" else if (baseStage == GuidedStage.SETTLE && secondSeries) ";$SERIES_MARK;2" else "")

    /** Vuelve al principio de todo («Olvidar el aprendizaje»). */
    fun reset() {
        phraseIndex = 0; tramos?.forget(); clearDetours(); secondSeries = false; rest = null; improvement.reset(); hard = hardBars; rightFirst = null; leftFirst = null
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
            st == GuidedStage.JOIN || st == GuidedStage.FIX_BAR || st == GuidedStage.REVIEW || st == GuidedStage.OTHER -> GuidedStage.BOTH_WAIT   // no se guardan así
            (st == GuidedStage.SETTLE || st == GuidedStage.SECTION) && st !in order() -> GuidedStage.BOTH_TEMPO   // los tramos han cambiado
            st == GuidedStage.READ && !reads || st == GuidedStage.HARD -> hardStage()
            st == GuidedStage.DONE && ratio < 0.99 -> GuidedStage.POLISH   // aprendida en un escalón más lento
            (st == GuidedStage.RIGHT || st == GuidedStage.LEFT) && !twoHands -> GuidedStage.BOTH_WAIT
            st == GuidedStage.CHAIN && phraseIndex == 0 -> GuidedStage.BOTH_TEMPO
            else -> st
        }
        speed = p[2].toDoubleOrNull()?.let { if (ratio == 1.0) it else Math.round(it * ratio * 100) / 100.0 }?.coerceIn(if (ratio == 1.0) MIN_SPEED else plan.start, 1.0) ?: plan.start
        streak = 0; rounds = 0; ready = false; perfect = 0; jumped = false
        secondSeries = stage == GuidedStage.SETTLE && p.getOrNull(3) == SERIES_MARK
        tramos?.let { t -> t.passed(t.list.indices.count { phrasesOf(it).last < phraseIndex }, today()) }
        if (p.size >= 5 && p[3] == JOIN_MARK) {
            val bar = p[4].toIntOrNull()
            joinsIn(stage).firstOrNull { phrases[it].toBar == bar }?.let { joinReturn = stage; join = it; stage = GuidedStage.JOIN }
        }
    }

    /** Pasos completados sobre el total (para la barra de progreso). */
    val progress: Float get() {
        val hands = (if (hasLeft && hasRight) 2 else 0) + 2
        /** Los pasos de una frase, sepa o no el alumno alguno por el Tutor. */
        fun steps(k: Int) = hands + (if (k > 0) 1 else 0) + (if (tramoOf(k)?.let { k == phrasesOf(it).last } == true) 1 else 0) + (if (sectionBefore(k) != null) 1 else 0)
        val total = phrases.indices.sumOf { steps(it) } + 1
        if (stage == GuidedStage.DONE) return 1f
        if (baseStage == GuidedStage.WHOLE) return (total - 1).toFloat() / total
        if (baseStage == GuidedStage.POLISH) return (total - 0.5f) / total
        val o = order()
        // Lo que se ha saltado por saberlo ya cuenta como hecho
        val done = (0 until phraseIndex).sumOf { steps(it) } + (if (tramos != null) steps(phraseIndex) - o.size else 0).coerceAtLeast(0) + o.indexOf(baseStage).coerceAtLeast(0)
        return done.toFloat() / total
    }
}
