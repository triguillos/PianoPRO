package com.pianopro.app.ui.screens

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.pianopro.app.audio.Output
import com.pianopro.app.practice.PracticeMode
import com.pianopro.app.ui.MainViewModel
import com.pianopro.app.ui.TramoStore
import com.pianopro.core.curriculum.Piece
import com.pianopro.core.model.HandSelection
import com.pianopro.core.model.Score
import com.pianopro.core.practice.GuidedCoach
import com.pianopro.core.practice.GuidedStage
import com.pianopro.core.practice.GuidedTask
import com.pianopro.core.practice.PracticePlan
import com.pianopro.core.practice.RehearsalTempo
import com.pianopro.core.practice.TempoPlan
import kotlin.math.roundToInt

/** Lo que se elige para ensayar una obra. Se guarda por obra, y así se recupera la próxima vez ([saved]). */
internal class RehearsalChoices(saved: List<String>?, twoHands: Boolean, total: Int, shifts: List<Int>) {
    private val sv: (Int) -> String? = { saved?.getOrNull(it) }
    /** Pestaña: guiado o libre. */
    var guided by mutableStateOf(sv(0)?.toBoolean() ?: true)
    var hand by mutableStateOf(sv(1)?.let { runCatching { HandSelection.valueOf(it) }.getOrNull() }
        ?.takeIf { twoHands || it == HandSelection.BOTH } ?: if (twoHands) HandSelection.RIGHT else HandSelection.BOTH)
    var accompany by mutableStateOf(sv(2)?.toBoolean() ?: true)
    var mode by mutableStateOf(sv(3)?.let { runCatching { PracticeMode.valueOf(it) }.getOrNull() } ?: PracticeMode.WAIT)
    var fromBar by mutableIntStateOf((sv(4)?.toIntOrNull() ?: MIN_BAR).coerceIn(MIN_BAR, total))
    var toBar by mutableIntStateOf((sv(5)?.toIntOrNull() ?: minOf(total, 4)).coerceIn(fromBar, total))
    var loop by mutableStateOf(sv(6)?.toBoolean() ?: true)
    var ramp by mutableStateOf(sv(7)?.toBoolean() ?: true)
    var clicks by mutableStateOf(sv(8)?.toBoolean() ?: true)
    var keepGoing by mutableStateOf(sv(9)?.toBoolean() ?: true)
    /** La velocidad al ritmo con la que se dejó. */
    val savedSpeed: Double? = sv(10)?.toDoubleOrNull()
    /** Lo que se ha cambiado a mano, en puntos, sobre la velocidad propuesta: para empezar, para pasar y esperando tus notas. */
    var startShift by mutableIntStateOf(shifts.getOrElse(0) { 0 })
    var goalShift by mutableIntStateOf(shifts.getOrElse(1) { 0 })
    var waitShift by mutableIntStateOf(shifts.getOrElse(2) { 0 })

    /** En el orden en que se guardan; el último es la velocidad. */
    fun save(speed: Double) = listOf(guided, hand.name, accompany, mode.name, fromBar, toBar, loop, ramp, clicks, keepGoing, speed).joinToString("|")

    companion object {
        /** Compases desde 1 (la anacrusa va con el 1), intervalos con los dos extremos incluidos. */
        const val MIN_BAR = 1
    }
}

/** Cómo va la sesión de ahora (no se guarda) y los ajustes que valen para todas las obras. */
internal class RehearsalSession(prefs: SharedPreferences) {
    /** Velocidad a medida de cada pasaje. */
    var tailored by mutableStateOf(prefs.getBoolean("aMedida", true))
    var guideWithAccomp by mutableStateOf(prefs.getBoolean("acompañar", false))
    /** «Bajar la velocidad al fallar» (vale para todas las obras, en el ensayo guiado y en el libre). */
    var slowDown by mutableStateOf(prefs.getBoolean("bajarAlFallar", true))
    /** Hay una sesión guiada en marcha. */
    var guideOn by mutableStateOf(false)
    /** Vueltas de esta sesión guiada (el controlador empieza de cero en cada una). */
    var guidedLoops by mutableIntStateOf(0)
    /** La vuelta actual la lanzó el ensayo guiado. */
    var guideRound by mutableStateOf(false)
    /** Sube cada vez que cambia algo en el profesor, para que se vuelva a pintar. */
    var coachTick by mutableIntStateOf(0)
    var stageChanged by mutableStateOf(false)
    var confirmForget by mutableStateOf(false)
}

/** Lo que va con la partitura cargada: el profesor del ensayo guiado y lo que se sabe de cada frase. */
internal class RehearsalLesson(val phrases: List<com.pianopro.core.practice.Phrase>, val tramos: com.pianopro.core.practice.Tramos?, known: List<com.pianopro.core.practice.Known>?) {
    lateinit var coach: GuidedCoach
    var known by mutableStateOf(known)
    var coachMsg by mutableStateOf("")
    /** Recomendación de dejarlo por hoy: se puede seguir igual, y ya no se vuelve a preguntar hasta aprender otro tramo. */
    var askRest by mutableStateOf<GuidedCoach.Rest?>(null)
    var restOk by mutableStateOf(false)
    /** Tempo elegido a mano en plena vuelta: vale desde la siguiente. */
    var chosenSpeed by mutableStateOf<Double?>(null)
}

/**
 * Un ensayo: las decisiones de la pantalla «Ensayar», sin nada de dibujo. Los trozos de la pantalla (RehearsalCards y
 * RehearsalSettings) son extensiones suyas. Se crea en cada redibujado con [rememberRehearsal]; lo que dura está en
 * [choices], [now] y [lesson].
 */
internal class Rehearsal(
    val vm: MainViewModel, val piece: Piece, val pieceId: String, val itemId: String, val score: Score, val ctx: Context,
    val guidePrefs: SharedPreferences, val target: Double, val minSpeed: Double, val measured: RehearsalTempo,
    connectedState: State<String?>, canSendState: State<Boolean>,
    val choices: RehearsalChoices, val now: RehearsalSession, val lesson: RehearsalLesson,
) {
    val pr = vm.practice
    val connected by connectedState
    val canSend by canSendState
    val total = maxOf(1, score.totalMeasures())
    val twoHands = score.hasLeftHand && score.hasRightHand
    val minBar = RehearsalChoices.MIN_BAR
    /** El aprendizaje se guarda aparte para la obra original y para cada arreglo. */
    val progKey = com.pianopro.app.ui.Arrangements.progressKey(piece)
    val uid = vm.store.currentUser?.id
    val allPhrases get() = lesson.phrases
    val tramos = lesson.tramos
    val coach get() = lesson.coach

    var guided by choices::guided
    var hand by choices::hand
    var accompany by choices::accompany
    var mode by choices::mode
    var fromBar by choices::fromBar
    var toBar by choices::toBar
    var loop by choices::loop
    var ramp by choices::ramp
    var clicks by choices::clicks
    var keepGoing by choices::keepGoing
    var startShift by choices::startShift
    var goalShift by choices::goalShift
    var waitShift by choices::waitShift

    var tailored by now::tailored
    var guideWithAccomp by now::guideWithAccomp
    var slowDown by now::slowDown
    var guideOn by now::guideOn
    var guidedLoops by now::guidedLoops
    var guideRound by now::guideRound
    var coachTick by now::coachTick
    var stageChanged by now::stageChanged
    var confirmForget by now::confirmForget

    var known by lesson::known
    var coachMsg by lesson::coachMsg
    var askRest by lesson::askRest
    var restOk by lesson::restOk
    var chosenSpeed by lesson::chosenSpeed

    /** El paso que se ve en pantalla: se fija en cada redibujado. */
    lateinit var task: GuidedTask
    val session get() = pr.running || guideOn
    val paused get() = com.pianopro.app.practice.PauseClock.paused
    val shownHand get() = if (guided) task.hand else hand

    // ------------------------------------------------------------------ velocidad
    fun saveShifts() = guidePrefs.edit().putString("$pieceId.velocidad", "$startShift;$goalShift;$waitShift").apply()
    fun tempoFor(from: Int, to: Int, h: HandSelection): TempoPlan {
        val p = measured.plan(from, to, h)
        val start = (p.start + startShift / 100.0).coerceIn(GuidedCoach.MIN_SPEED, 1.0).coerceAtLeast(minSpeed)
        return TempoPlan(start, (p.goal + goalShift / 100.0).coerceIn(start, 1.0))
    }
    fun setWaitSpeed(v: Double) {
        pr.changeWaitSpeed(v); guidePrefs.edit().putInt("velocidadEspera", (pr.waitSpeed * 100).roundToInt()).apply()
        // Esperando tus notas, la partitura va al paso del metrónomo si suena: los dos cambian juntos
        if (vm.metronomeOn) vm.metroBpm = (target * pr.waitSpeed).roundToInt()
    }
    fun changeSlowDown(v: Boolean) { slowDown = v; guidePrefs.edit().putBoolean("bajarAlFallar", v).apply() }

    /** Esperando tus notas, en el ensayo guiado: la velocidad de este pasaje y esta mano, más lo que hayas ajustado. */
    fun tailoredWait(t: GuidedTask) =
        (measured.plan(t.fromBar, t.toBar, t.hand).start + waitShift / 100.0).coerceIn(0.3, 1.0).coerceAtLeast(minSpeed)
    fun applyWaitSpeed(v: Double) {
        if (kotlin.math.abs(v - pr.waitSpeed) < 0.001) return
        pr.changeWaitSpeed(v)   // el metrónomo la sigue solo (initMetronome), salvo que lo hayas puesto a mano
    }
    /** Botones de velocidad mientras se espera: a medida, el cambio se guarda solo para esta obra. */
    fun adjustWait(v: Double) {
        if (!guided || !tailored) return setWaitSpeed(v)
        val t = coach.task
        applyWaitSpeed(v)
        if (vm.metronomeOn) vm.metroBpm = (target * pr.waitSpeed).roundToInt()
        waitShift = ((pr.waitSpeed - measured.plan(t.fromBar, t.toBar, t.hand).start) * 100).roundToInt(); saveShifts()
    }

    // ------------------------------------------------------------------ lo que se guarda
    fun saveCoach() { GuidedStore.save(guidePrefs, progKey, target, coach); tramos?.let { TramoStore.save(ctx, uid, progKey, it) } }
    // Los compases donde se tropieza se guardan para que los comenten el profesor y el tutor
    private val appCtx = ctx.applicationContext
    private val keepPasses: (PracticePlan, List<com.pianopro.core.practice.BarPass>) -> Unit = { p, l ->
        com.pianopro.app.ui.TeacherErrors.add(appCtx, progKey, l, cleanCounts = !twoHands || p.practiced == HandSelection.BOTH)
    }
    // Las vueltas que recorren justo lo que mandó el profesor, con todas las manos, cuentan para los deberes
    private val keepTake: (PracticePlan, com.pianopro.core.eval.Performance) -> Unit = { p, perf ->
        if (!twoHands || p.practiced == HandSelection.BOTH) vm.checkHomework(piece, score, p.fromBar..p.toBar, perf)
    }
    private val lostTake: (PracticePlan, Boolean) -> Unit = { p, paused ->
        if (!twoHands || p.practiced == HandSelection.BOTH) vm.homeworkLost(piece, score, p.fromBar..p.toBar, paused)
    }

    // ------------------------------------------------------------------ empezar
    /** Ensayo libre de los compases elegidos, con la mano y el modo elegidos. */
    fun startFree() {
        val plan = PracticePlan(score, hand, fromBar, toBar, com.pianopro.core.fingering.HandEase.of(score, vm.store.currentUser?.hands))
        val out = if (vm.output == Output.PIANO && canSend) Output.PIANO else Output.ALTAVOZ
        pr.start(plan, mode, accompany && (score.backing.isNotEmpty() || (twoHands && hand != HandSelection.BOTH)), loop, ramp, clicks, out, target, keepGoing, onPasses = keepPasses, onTake = keepTake, onLost = lostTake)
    }

    fun startGuidedRound() {
        if (!guideOn) guidedLoops = 0
        // Primera vuelta del día: se comprueba si recuerdas lo que aprendiste otro día
        if (!guideOn && GuidedStore.newDay(guidePrefs, progKey, coach)) { coachMsg = coach.instruction(); coachTick++ }
        chosenSpeed?.let { coach.choose(it); chosenSpeed = null; saveCoach(); coachTick++ }
        val t = coach.task
        if (t.stage == GuidedStage.DONE) { guideOn = false; return }
        if (t.atTempo) pr.speed = t.speed else if (tailored) applyWaitSpeed(tailoredWait(t))
        val plan = PracticePlan(score, t.hand, t.fromBar, t.toBar, com.pianopro.core.fingering.HandEase.of(score, vm.store.currentUser?.hands))
        val out = if (vm.output == Output.PIANO && canSend) Output.PIANO else Output.ALTAVOZ
        guideRound = true; guideOn = true; stageChanged = false
        pr.start(plan, if (t.atTempo) PracticeMode.TEMPO else PracticeMode.WAIT,
            (score.backing.isNotEmpty() || (guideWithAccomp && twoHands && t.hand != HandSelection.BOTH)), false, false, true, out, target, true, onPasses = keepPasses, onTake = keepTake, onLost = lostTake)
        if (!pr.running) { guideRound = false; guideOn = false }
    }

    /** Los compases de los deberes, en ensayo libre con las dos manos. */
    fun startHomework(bars: IntRange) {
        guideOn = false; guideRound = false; guided = false
        hand = HandSelection.BOTH; fromBar = bars.first; toBar = bars.last; loop = true
        mode = PracticeMode.WAIT; keepGoing = true
        startFree()
    }

    /** El profesor manda ensayar un pasaje: ensayo libre en esos compases (y con esa mano si es cosa de una sola). */
    fun practicePassage(f: Int, t: Int, h: com.pianopro.core.model.Hand?) {
        if (pr.running) pr.stop()
        guideOn = false; guideRound = false
        guided = false
        fromBar = f.coerceIn(minBar, total); toBar = t.coerceIn(fromBar, total); loop = true
        if (twoHands && h != null) hand = if (h == com.pianopro.core.model.Hand.RIGHT) HandSelection.RIGHT else HandSelection.LEFT
        vm.toast = "Ensayo libre: " + (if (fromBar == toBar) "compás $fromBar" else "compases $fromBar–$toBar") + ". Pulsa «Ensayar compases» cuando quieras."
    }
}

/** Lo ajustado a mano en esta obra: para empezar, para pasar y esperando tus notas. */
private fun storedShifts(guidePrefs: SharedPreferences, pieceId: String, measured: RehearsalTempo, total: Int): List<Int> {
    val stored = guidePrefs.getString("$pieceId.velocidad", null)?.split(";")?.map { it.toIntOrNull() ?: 0 }.orEmpty()
    // Lo ajustado a mano hasta la 0.25.0 era sobre una propuesta más rápida: se conserva la velocidad elegida, no la diferencia
    if (guidePrefs.getBoolean("$pieceId.ajuste2", false)) return stored
    val old = measured.previous(1, total, HandSelection.BOTH); val new = measured.plan(1, total, HandSelection.BOTH)
    val start = ((old.start - new.start) * 100).roundToInt(); val goal = ((old.goal - new.goal) * 100).roundToInt()
    val kept = stored.mapIndexed { i, v -> if (v == 0) 0 else v + (if (i == 1) goal else start) }
    guidePrefs.edit().putBoolean("$pieceId.ajuste2", true)
        .apply { if (kept.isNotEmpty()) putString("$pieceId.velocidad", kept.joinToString(";")) }.apply()
    return kept
}

/** El profesor del ensayo guiado de esta partitura, donde se quedó la última vez. */
private fun Rehearsal.newCoach(): GuidedCoach {
    val stored = GuidedStore.load(guidePrefs, progKey, target, piece.id)
    return GuidedCoach(allPhrases, total, score.hasLeftHand, score.hasRightHand,
        startSpeed = maxOf(guidePrefs.getInt("inicio", 40) / 100.0, minSpeed), phraseSpeed = maxOf(guidePrefs.getInt("objetivo", 60) / 100.0, minSpeed),
        tempoOf = if (tailored) ::tempoFor else null,
        slowDownOnMistakes = guidePrefs.getBoolean("bajarAlFallar", true),
        explore = true, hardBars = if (stored == null || ";READ;" in stored.first || ";HARD;" in stored.first) com.pianopro.core.practice.HardSpot.find(score, target) else null, alternate = true,
        plays = { f, t, h -> PracticePlan.plays(score, f, t, h) },
        tramos = tramos, knownOf = { i -> known?.getOrNull(i) ?: com.pianopro.core.practice.Known.NADA }, today = TramoStore::today,
        trouble = { com.pianopro.app.ui.TeacherErrors.get(ctx, progKey).keys })
        .also { c ->
            stored?.let { (s, ratio) -> c.restore(s, ratio) }
            if (stored != null && !TramoStore.saved(ctx, uid, progKey)) c.adopt()
            c.follow()
            // Un paso que seguía en la velocidad que se proponía antes pasa a la de ahora; si ya había subido, se queda
            if (!guidePrefs.getBoolean("$progKey.calculo2", false)) {
                val t = c.task
                if (tailored && startShift == 0 && kotlin.math.abs(c.speed - maxOf(measured.previous(t.fromBar, t.toBar, t.hand).start, minSpeed)) < 0.011) c.retune()
                guidePrefs.edit().putBoolean("$progKey.calculo2", true).apply()
            }
        }
}

/** Prepara el ensayo de [score] con lo que se guardó la última vez. */
@Composable
internal fun rememberRehearsal(vm: MainViewModel, piece: Piece, pieceId: String, itemId: String, score: Score, connected: State<String?>, canSend: State<Boolean>): Rehearsal {
    val target = vm.scores.targetTempo(piece, score)
    // Ejercicios de Piano moderno: lo que se enseña es a menudo el ritmo, así que no se ensayan a paso de tortuga.
    // Como mínimo, el 75 % del tempo (o 60 negras por minuto si la pieza ya es lenta).
    val minSpeed = if (piece.source is com.pianopro.core.curriculum.PieceSource.Pop) (60.0 / target).coerceIn(0.75, 1.0) else 0.0
    val ctx = LocalContext.current
    val guidePrefs = remember { ctx.getSharedPreferences("ensayo_guiado", Context.MODE_PRIVATE) }
    // Velocidad a medida: la app propone la de cada pasaje según lo que cuesta, y el ajuste a mano de esta obra se le suma
    val measured = remember(score, target) { RehearsalTempo(score, target) }
    val choices = remember(pieceId) {
        val total = maxOf(1, score.totalMeasures())
        RehearsalChoices(guidePrefs.getString("$pieceId.ajustes", null)?.split("|")?.takeIf { it.size >= 11 }, score.hasLeftHand && score.hasRightHand, total,
            storedShifts(guidePrefs, pieceId, measured, total))
    }
    val now = remember { RehearsalSession(guidePrefs) }
    // Por tramos: se aprende uno, reposa y otro día se comprueba. El Tutor comparte ese progreso
    val uid = vm.store.currentUser?.id
    val progKey = com.pianopro.app.ui.Arrangements.progressKey(piece)
    val lesson = remember(score) {
        val phrases = com.pianopro.core.practice.PhraseFinder.find(score)
        RehearsalLesson(phrases, TramoStore.load(ctx, uid, progKey, piece, itemId, score, target, phrases), TramoStore.known(ctx, uid, progKey))
    }
    val r = Rehearsal(vm, piece, pieceId, itemId, score, ctx, guidePrefs, target, minSpeed, measured, connected, canSend, choices, now, lesson)
    remember(score) { r.newCoach().also { lesson.coach = it; lesson.coachMsg = it.instruction() } }
    r.task = remember(r.coachTick, score) { r.coach.task }
    return r
}

/** Todo lo que pasa solo mientras la pantalla está abierta: recuperar y guardar, encadenar vueltas y avisar a la barra de abajo. */
@Composable
internal fun Rehearsal.Effects(progressBtn: MutableState<Pair<String, () -> Unit>?>, sessionOn: MutableState<Boolean>) {
    LaunchedEffect(pieceId) {
        choices.savedSpeed?.let { pr.speed = it.coerceIn(0.3, 1.2) }
        if (pr.speed < minSpeed) pr.speed = minSpeed
    }
    // Velocidad del modo espera (vale para todas las obras); se puede cambiar también en plena vuelta
    LaunchedEffect(pieceId) { pr.changeWaitSpeed(maxOf(guidePrefs.getInt("velocidadEspera", 60) / 100.0, minSpeed)) }
    LaunchedEffect(slowDown) { pr.slowDownOnMistakes = slowDown; coach.slowDownOnMistakes = slowDown }
    // Lo aprendido en el Tutor antes de que compartieran el progreso
    LaunchedEffect(score) {
        if (tramos == null || known != null) return@LaunchedEffect
        val done = com.pianopro.app.ui.TutorProgress.done(ctx, uid, progKey)
        if (done.isEmpty()) return@LaunchedEffect
        val lesson = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            runCatching { com.pianopro.app.ui.TutorLessons.get(score, target, com.pianopro.app.ui.TeacherErrors.get(ctx, progKey), piece.title, piece.composer, com.pianopro.core.tutor.Reach.of(vm.store.currentUser?.hands)) }.getOrNull()
        } ?: return@LaunchedEffect
        known = com.pianopro.core.tutor.LessonKnown.of(lesson, done, allPhrases).also { TramoStore.saveKnown(ctx, uid, progKey, it) }
        if (!guideOn && !pr.running) { coach.follow(); coachMsg = coach.instruction(); coachTick++ }
    }
    LaunchedEffect(guided, tailored, coachTick) {
        if (guided && tailored) { if (!coach.task.atTempo) applyWaitSpeed(tailoredWait(coach.task)) }
        else applyWaitSpeed(maxOf(guidePrefs.getInt("velocidadEspera", 60) / 100.0, minSpeed))
    }
    // Al acabar cada vuelta: el profesor la evalúa, decide el siguiente paso y, si sigue en el mismo, lanza otra vuelta.
    // Solo depende de pr.running: si dependiera también de guideRound, al ponerlo a false aquí dentro
    // Compose cancelaría esta misma corrutina y la siguiente vuelta no llegaría a empezar.
    LaunchedEffect(pr.running) {
        if (pr.running || !guideRound) return@LaunchedEffect
        guideRound = false
        val pct = pr.lastPercent
        if (pct == null || !guideOn) { guideOn = false; return@LaunchedEffect }
        guidedLoops++
        val before = coach.stage to coach.phraseIndex
        coachMsg = coach.onRound(pct, pr.errorsByBar, pr.steady) + (pr.rhythmNote?.let { " $it" } ?: "")
        com.pianopro.app.debug.DebugLog.log("guiado", "vuelta $pct % -> frase ${coach.phraseIndex + 1} paso ${coach.stage} tempo ${Math.round(coach.speed * 100)}% listo=${coach.ready}: $coachMsg")
        saveCoach()
        // Con un tramo aprendido hoy, el ejercicio siguiente queda abierto mientras este reposa
        if (itemId != MainViewModel.FUN_ITEM && tramos?.today(TramoStore.today()) != null) vm.store.rest(itemId, TramoStore.today())
        coachTick++
        stageChanged = (coach.stage to coach.phraseIndex) != before
        if (stageChanged) chosenSpeed = null
        if (coach.stage == GuidedStage.DONE) { guideOn = false; return@LaunchedEffect }
        coach.rest?.let { askRest = it; restOk = false; guideOn = false; return@LaunchedEffect }
        // Sigue solo: un momento para leer el comentario (algo más si cambia de paso) y otra vuelta.
        // (En pausa, esta espera también se congela y la vuelta no empieza hasta pulsar «Continuar».)
        com.pianopro.app.practice.PauseClock.delayMs(if (stageChanged) 4500.0 else 2500.0)
        com.pianopro.app.practice.PauseClock.awaitRunning()
        if (guideOn && !pr.running) startGuidedRound()
    }
    // «Progresar»: pasa al siguiente paso; si había una vuelta en marcha, se corta y empieza la del paso nuevo.
    val readyNow = remember(coachTick) { coach.ready }
    LaunchedEffect(guided, readyNow, coachTick, guideOn) {
        progressBtn.value = if (guided && readyNow) (coach.nextLabel() to {
            val wasOn = guideOn || pr.running
            guideRound = false
            if (pr.running) pr.stop()
            chosenSpeed = null
            coachMsg = coach.advanceNow()
            com.pianopro.app.debug.DebugLog.log("guiado", "Progresar pulsado -> frase ${coach.phraseIndex + 1} paso ${coach.stage}")
            saveCoach()
            coachTick++
            if (wasOn) startGuidedRound()
        }) else null
    }
    DisposableEffect(Unit) { onDispose { progressBtn.value = null } }
    LaunchedEffect(pieceId) { if (com.pianopro.app.ui.TeacherLink.takeGuided(pieceId)) guided = true }
    LaunchedEffect(pieceId) { com.pianopro.app.ui.TeacherLink.take(pieceId)?.let { practicePassage(it.fromBar, it.toBar, it.hand) } }
    LaunchedEffect(guided, hand, accompany, mode, fromBar, toBar, loop, ramp, clicks, keepGoing, pr.speed) {
        guidePrefs.edit().putString("$pieceId.ajustes",
            choices.save(pr.speed)).apply()
    }
    LaunchedEffect(session) { sessionOn.value = session; if (session) GuidedStore.markRehearsed(guidePrefs, vm.store.currentUser?.id, progKey); if (!session) com.pianopro.app.practice.PauseClock.reset() }
    DisposableEffect(Unit) { onDispose { sessionOn.value = false; com.pianopro.app.practice.PauseClock.reset() } }
}
