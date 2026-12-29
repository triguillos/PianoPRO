package com.pianopro.app.practice

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.pianopro.app.audio.Output
import com.pianopro.app.audio.Player
import com.pianopro.app.midi.MidiController
import com.pianopro.app.midi.MidiIn
import com.pianopro.core.model.ScoreNote
import com.pianopro.core.model.pitchName
import com.pianopro.core.practice.BarPass
import com.pianopro.core.practice.MetroTurn
import com.pianopro.core.practice.PracticePlan
import com.pianopro.core.practice.TimedNote
import com.pianopro.core.practice.TimedScorer
import com.pianopro.core.practice.WaitFollower
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

enum class PracticeMode(val etiqueta: String) { WAIT("Esperar mis notas"), TEMPO("Al ritmo") }

/**
 * Modo ensayo: la app acompaña (toca la otra mano), espera a que aciertes las notas o te sigue al ritmo,
 * repite un fragmento en bucle, sube el tempo cuando aciertas y te dice en qué compases fallas más.
 */
class PracticeController(
    private val player: Player,
    private val clicker: com.pianopro.app.audio.Clicker,
    private val midi: MidiController,
    private val scope: CoroutineScope,
) {
    var running by mutableStateOf(false); private set
    var cursorBeat by mutableStateOf<Double?>(null); private set
    /** El cursor está sobre una nota que acabas de fallar (se pinta en rojo). */
    var cursorWrong by mutableStateOf(false); private set
    /** Al empezar una vuelta, antes de tu primera nota: el cursor marca, atenuado, por dónde empiezas. */
    var cursorHint by mutableStateOf(false); private set
    var prompt by mutableStateOf(""); private set
    var correct by mutableIntStateOf(0); private set
    var wrong by mutableIntStateOf(0); private set
    var loops by mutableIntStateOf(0); private set
    var lastPercent by mutableStateOf<Int?>(null); private set
    var message by mutableStateOf<String?>(null); private set
    /** Aviso sobre el ritmo de la última vuelta «Al ritmo» (null si va bien o si no hay bastantes notas). */
    var rhythmNote by mutableStateOf<String?>(null); private set
    /** La última vuelta al ritmo ha ido con el pulso firme (esperando tus notas no hay pulso que mirar). */
    var steady = true; private set
    /** Fallos acumulados por compás en esta sesión de ensayo. */
    var errorsByBar by mutableStateOf<Map<Int, Int>>(emptyMap()); private set
    /** Velocidad del ensayo, en proporción del tempo objetivo (0.3-1.2). */
    var speed by mutableStateOf(0.6)
    /** Si una vuelta al ritmo sale mal, bajar el tempo (si no, el tempo solo sube). */
    var slowDownOnMistakes by mutableStateOf(true)
    /** Ensayo en pausa: metrónomo, acompañamiento y evaluación congelados (ver [PauseClock]). */
    val paused: Boolean get() = PauseClock.paused
    /** Seguimiento en la partitura («Partitura en movimiento» / «Cursor que avanza»): reloj y notas en verde o rojo. */
    val follow = FollowFeed()
    /** Último fallo (para colorear un instante el aviso). */
    var lastWrongAt by mutableStateOf(0L); private set

    private var job: Job? = null
    private val accompJobs = mutableListOf<Job>()
    private var listener: ((MidiIn) -> Unit)? = null
    private var out = Output.ALTAVOZ
    private val sounding = ConcurrentHashMap.newKeySet<Int>()
    /** Autonivel: sigue tu fuerza y ajusta a ella la del acompañamiento (ver [com.pianopro.core.practice.AutoLevel]). */
    private var level = com.pianopro.core.practice.AutoLevel()
    /** Fuerza típica del acompañamiento del ensayo en marcha (para conservar sus matices al nivelarlo). */
    private var accompRef = 0.0

    fun start(plan: PracticePlan, mode: PracticeMode, accompany: Boolean, loop: Boolean, ramp: Boolean, clicks: Boolean, output: Output, targetTempo: Double, continueOnError: Boolean = true,
              following: Boolean = com.pianopro.app.ui.UiPrefs.followMode > 0,
              /** «Esperar mis notas»: margen para que las notas de un acorde cuenten como tocadas a la vez (null = no se mira). */
              togetherMs: Double? = null,
              onPasses: ((PracticePlan, List<BarPass>) -> Unit)? = null,
              onTake: ((PracticePlan, com.pianopro.core.eval.Performance) -> Unit)? = null,
              onLost: ((PracticePlan, Boolean) -> Unit)? = null) {
        stop()
        PauseClock.reset()
        this.continueOnError = continueOnError
        this.following = following
        if (plan.steps.isEmpty()) { message = "En esos compases no hay notas de la mano que quieres ensayar."; return }
        out = output
        // Se parte de tu fuerza del ensayo anterior (o de un mezzoforte) y se ajusta con tus primeras notas.
        level = com.pianopro.core.practice.AutoLevel(level.player)
        accompRef = com.pianopro.core.practice.AutoLevel.reference(plan.accompaniment.map { it.velocity })
        correct = 0; wrong = 0; loops = 0; lastPercent = null; message = null; rhythmNote = null; steady = true; errorsByBar = emptyMap()
        D("start", "modo=$mode mano=${plan.practiced} compases=${plan.fromBar}-${plan.toBar} pasos=${plan.steps.size} acomp=$accompany bucle=$loop seguir=$continueOnError tempo=${Math.round(speed * 100)}% salida=$output")
        val ch = Channel<TimedNote>(Channel.UNLIMITED)
        val l: (MidiIn) -> Unit = { ev ->
            tape?.add(ev)
            // En pausa no se analiza nada de lo que tocas.
            if (ev is MidiIn.NoteOn && ev.velocity > 0 && !PauseClock.isPausedNow) {
                // El eco de las notas que la app manda al piano ya lo descarta MidiController (misma fuerza exacta):
                // aquí no se filtra por tecla, para no perder tus notas cuando coinciden con las del acompañamiento.
                level.onPlayed(ev.velocity)
                val t = if (ev.timeNanos > 0) ev.timeNanos else System.nanoTime()
                // Tiempo en el reloj con pausa: lo que duraron las pausas no cuenta como retraso.
                ch.trySend(TimedNote(ev.pitch, PauseClock.toPausedBase(t) / 1e6))
            }
        }
        listener = l
        midi.addListener(l)
        passes.clear(); openPass = BarPass.NONE
        tape = onTake?.let { f -> RoundTape({ f(plan, it) }, { paused -> onLost?.invoke(plan, paused) }) }
        report = onPasses?.let { f -> { ps: List<BarPass> -> f(plan, ps) } }
        running = true
        // «Al ritmo» el ensayo lleva su metrónomo: mientras dure, no suena ningún otro
        if (mode == PracticeMode.TEMPO) clicker.take(MetroTurn.Owner.EXERCISE)
        val gen = synchronized(lock) { ++generation }
        job = scope.launch(Dispatchers.Default) {
            try {
                when (mode) {
                    PracticeMode.WAIT -> runWait(plan, ch, accompany, loop, targetTempo, togetherMs)
                    PracticeMode.TEMPO -> runTempo(plan, ch, accompany, loop, ramp, clicks, targetTempo)
                }
            } finally {
                // Solo cierra el ensayo si sigue siendo el suyo. Al cortar una vuelta para empezar otra (p. ej. «Progresar»),
                // este bloque llega tarde, en otro hilo, cuando la vuelta nueva ya ha empezado: si cerrara, le quitaría
                // el cursor y la escucha del piano y daría el ensayo por terminado.
                withContext(kotlinx.coroutines.NonCancellable) {
                    synchronized(lock) { if (gen == generation) finish() else D("fin", "vuelta anterior cerrada (la nueva sigue)") }
                }
            }
        }
    }

    /** Cómo ha ido cada vuelta, por compases, y la que está a medias. */
    private val passes = java.util.Collections.synchronizedList(ArrayList<BarPass>())
    @Volatile private var openPass = BarPass.NONE
    /**
     * Quien lanza el ensayo recibe sus vueltas una sola vez, al terminar o al cortarlo (también si se sale de la pantalla).
     * Así no se apuntan dos veces ni en otra obra que se abra después.
     */
    private var report: ((List<BarPass>) -> Unit)? = null

    /** Lo tocado en la vuelta en marcha, con sus tiempos reales, para quien lo haya pedido (los deberes). */
    @Volatile private var tape: RoundTape? = null

    /** Cada vuelta lanzada lleva su número; parar o empezar otra lo cambia (ver el final de [start]). */
    private val lock = Any()
    private var generation = 0

    /** En el modo de esperar: si fallas, se apunta el fallo y se sigue (true) o se espera a que aciertes (false). */
    private var continueOnError = true
    /** «Al ritmo» con cuenta de entrada y un reloj que marca cuándo toca cada nota (seguimiento). */
    private var following = false

    /** [byButton] = lo para el alumno con «Parar ensayo»; si no, es por salir de la pantalla o por empezar otra cosa. */
    fun stop(byButton: Boolean = false) {
        synchronized(lock) {
            if (running) D("stop", "parado (botón o salida de pantalla)")
            generation++
            job?.cancel(); job = null
            if (running) finish(byButton)
        }
        PauseClock.reset()
    }

    /** Botón «Pausa»: congela el metrónomo, el acompañamiento y la evaluación; «Continuar» sigue desde el mismo punto. */
    fun togglePause() {
        if (PauseClock.isPausedNow) {
            PauseClock.resume(); D("pausa", "continuar")
        } else {
            tape?.spoil()
            PauseClock.pause(); D("pausa", "en pausa")
            for (p in sounding) player.noteOffTo(out, p)
            sounding.clear()
            com.pianopro.app.ui.VisualMetro.pause()
        }
    }

    private fun D(area: String, msg: String) = com.pianopro.app.debug.DebugLog.log(area, msg)
    private fun fmtB(b: Double?) = b?.let { String.format(java.util.Locale.ROOT, "%.2f", it) } ?: "-"

    private fun finish(byButton: Boolean = false) {
        D("fin", "fin del ensayo: cursor oculto")
        accompJobs.forEach { it.cancel() }; accompJobs.clear()
        for (p in sounding) player.noteOffTo(out, p)
        sounding.clear()
        listener?.let { midi.removeListener(it) }; listener = null
        running = false
        clicker.release(MetroTurn.Owner.EXERCISE)
        cursorBeat = null; cursorWrong = false; cursorHint = false
        follow.clock = null
        waitPlan = null
        prompt = ""
        tape?.let { t -> tape = null; t.deliver(byButton) }
        val all = (passes.toList() + openPass).filterNot { it.isEmpty }
        passes.clear(); openPass = BarPass.NONE
        report?.let { r -> report = null; if (all.isNotEmpty()) r(all) }
    }

    private fun factor(plan: PracticePlan, target: Double) = speed * target / plan.score.baseTempo
    private fun waitFactor(plan: PracticePlan, target: Double) = waitSpeed * target / plan.score.baseTempo

    /** Velocidad del modo «Esperar mis notas» (la de la partitura que avanza hasta cada nota), 0.3-1.2. */
    var waitSpeed by mutableStateOf(0.6)
    private var waitPlan: PracticePlan? = null
    private var waitTarget = 100.0

    /** Cambia la velocidad del modo espera; si hay una vuelta en marcha, la partitura sigue desde donde va a la nueva velocidad. */
    fun changeWaitSpeed(v: Double) {
        waitSpeed = (Math.round(v * 20) / 20.0).coerceIn(0.3, 1.2)
        val plan = waitPlan ?: return
        val c = follow.clock ?: return
        val f = waitFactor(plan, waitTarget)
        val now = PauseClock.nanos()
        val b = c.beatAt(now)
        follow.clock = if (b < c.anchorBeat) {
            // Aún en el compás antes de la primera nota: se llega a ella al nuevo paso
            val mpb = msOf(plan, c.anchorBeat + 1, f) - msOf(plan, c.anchorBeat, f)
            FollowClock(plan.score, f, c.anchorBeat, now + ((c.anchorBeat - b) * mpb * 1e6).toLong(), mpb, c.hold)
        } else FollowClock(plan.score, f, b, now, msOf(plan, b + 1, f) - msOf(plan, b, f), c.hold)
        D("esperar", "velocidad ${Math.round(waitSpeed * 100)} %")
    }
    private fun msOf(plan: PracticePlan, beat: Double, f: Double) = plan.score.beatToMs(beat, f)

    /** Toca las notas de acompañamiento que empiezan entre [from] y [to] (en pulsos), a su tempo. */
    private fun playAccomp(plan: PracticePlan, from: Double, to: Double, f: Double, inclusiveEnd: Boolean = false) {
        val notes = plan.accompaniment.filter { it.startBeat >= from - 1e-6 && (if (inclusiveEnd) it.startBeat <= to + 1e-6 else it.startBeat < to - 1e-6) }
        if (notes.isEmpty()) return
        val base = msOf(plan, from, f)
        accompJobs.removeAll { !it.isActive }
        accompJobs += scope.launch(Dispatchers.Default) {
            val t0 = PauseClock.ms()
            for (n in notes.sortedBy { it.startBeat }) {
                val at = msOf(plan, n.startBeat, f) - base
                val wait = at - (PauseClock.ms() - t0)
                if (wait > 0) PauseClock.delayMs(wait)
                PauseClock.awaitRunning()
                sound(n, plan, f)
            }
        }
    }

    private fun sound(n: ScoreNote, plan: PracticePlan, f: Double) {
        if (n.pitch in sounding) player.noteOffTo(out, n.pitch)
        val prefs = com.pianopro.app.ui.UiPrefs
        if (prefs.accompAutoLevel) player.noteOnRawTo(out, n.pitch, level.velocityFor(n.velocity, accompRef, prefs.accompBalance / 100.0))
        else player.noteOnTo(out, n.pitch, n.velocity)
        sounding += n.pitch
        val dur = (msOf(plan, n.startBeat + n.durationBeats, f) - msOf(plan, n.startBeat, f)).coerceIn(80.0, 4000.0)
        accompJobs += scope.launch(Dispatchers.Default) {
            PauseClock.delayMs(dur - 10)
            player.noteOffTo(out, n.pitch); sounding -= n.pitch
        }
    }

    private fun names(s: com.pianopro.core.practice.PracticeStep) = s.pitches.sorted().joinToString(" + ") { pitchName(it) } +
        s.droppable.flatMap { it.inner }.distinct().sorted().let { l -> if (l.isEmpty()) "" else " (puedes dejar ${l.joinToString(" o ") { pitchName(it) }})" }

    private fun addErrors(m: Map<Int, Int>) {
        if (m.isEmpty()) return
        val e = errorsByBar.toMutableMap()
        for ((b, c) in m) e[b] = (e[b] ?: 0) + c
        errorsByBar = e
    }

    // ---------------- esperar mis notas
    private suspend fun runWait(plan: PracticePlan, ch: Channel<TimedNote>, accompany: Boolean, loop: Boolean, target: Double, togetherMs: Double?) {
        // Velocidad del modo espera: se puede cambiar en plena vuelta (ver [changeWaitSpeed])
        waitPlan = plan; waitTarget = target
        fun wf() = waitFactor(plan, target)
        fun mpbAt(b: Double) = msOf(plan, b + 1, wf()) - msOf(plan, b, wf())
        while (true) {
            val fol = WaitFollower(plan.steps, continueOnError, togetherMs)
            while (ch.tryReceive().isSuccess) { /* descarta lo tocado antes */ }
            tape?.restart()
            // Lo que toca la otra mano antes de tu primera nota
            if (accompany) playAccomp(plan, plan.startBeat, plan.steps.first().beat, wf())
            // Hasta tu primera nota, el cursor marca atenuado dónde empiezas; luego, lo último que has tocado.
            cursorBeat = plan.steps.first().beat; cursorHint = true; cursorWrong = false
            // Seguimiento: un compás antes de tu primera nota la partitura echa a andar y se para en ella hasta que la tocas
            val firstBeat = plan.steps.first().beat
            val mpb = mpbAt(firstBeat)
            follow.clear()
            val ms = metroSync()
            follow.clock = if (ms != null) {
                // Con el metrónomo en marcha, la partitura va a su paso y llega a la nota justo en un golpe
                val start = PauseClock.nanos() + (plan.score.measureLengthBeats * ms.mpb * 1e6).toLong()
                FollowClock(plan.score, wf(), firstBeat, onTick(plan, ms, firstBeat, start), ms.mpb, hold = firstBeat)
            } else FollowClock(plan.score, wf(), firstBeat, PauseClock.nanos() + (plan.score.measureLengthBeats * mpb * 1e6).toLong(), mpb, hold = firstBeat)
            prompt = "Toca: " + names(plan.steps.first())
            while (!fol.finished) {
                // En el último paso no hay nota siguiente que diga que se ha dejado la que no se alcanza: se espera un momento
                val n = if (fol.skippable && fol.index == plan.steps.lastIndex) kotlinx.coroutines.withTimeoutOrNull(1200) { ch.receive() } else ch.receive()
                if (n == null) {
                    fol.skip(); D("esperar", "último paso sin la nota que no alcanza")
                    val b = plan.steps.last().beat
                    follow.clock = FollowClock(plan.score, wf(), b, PauseClock.nanos(), mpbAt(b), hold = plan.endBeat)
                    if (accompany) playAccomp(plan, b, plan.endBeat, wf())
                    prompt = "¡Fragmento completado!"
                    break
                }
                val before = fol.index
                val okBefore = fol.correct; val wrongBefore = fol.wrong
                val errsBefore = HashMap(fol.errorsByBar)
                val res = fol.onNote(n.pitch, n.ms)
                openPass = fol.barPass()
                markWait(plan, before, n.pitch, res, fol.lastBeat, fol.current)
                cursorBeat = fol.lastBeat ?: plan.steps.first().beat
                cursorHint = fol.lastBeat == null
                // Rojo si la nota es falsa o si te has dejado algo atrás (p. ej. notas de un acorde)
                cursorWrong = res == com.pianopro.core.practice.WaitResult.WRONG || res == com.pianopro.core.practice.WaitResult.MISSED ||
                    res == com.pianopro.core.practice.WaitResult.SPREAD
                if (res == com.pianopro.core.practice.WaitResult.SPREAD) prompt = "A la vez: " + names(plan.steps[before])
                D("esperar", "nota ${pitchName(n.pitch)}(${n.pitch}) -> $res paso ${before}->${fol.index}/${plan.steps.size} " +
                    "esperaba=${plan.steps.getOrNull(before)?.pitches?.joinToString("+") { pitchName(it) } ?: "-"} cursor=${fmtB(cursorBeat)}${if (cursorWrong) " (rojo)" else ""} aciertos=${fol.correct} fallos=${fol.wrong}")
                correct += fol.correct - okBefore
                if (fol.wrong > wrongBefore) {
                    wrong += fol.wrong - wrongBefore
                    lastWrongAt = System.currentTimeMillis()
                    addErrors(fol.errorsByBar.mapValues { (b, c) -> c - (errsBefore[b] ?: 0) }.filterValues { it > 0 })
                }
                if (fol.index != before) {
                    val from = plan.steps[before].beat
                    val next = fol.current
                    // La partitura sigue al tempo desde donde iba (o desde la nota que acabas de tocar, si te adelantas)
                    // hasta la siguiente nota, y allí vuelve a esperar.
                    val nowN = PauseClock.nanos()
                    val shown = follow.clock?.beatAt(nowN) ?: from
                    val b0 = maxOf(shown, plan.steps[fol.index - 1].beat)
                    val nb = next?.beat ?: plan.endBeat
                    val ms = metroSync()
                    follow.clock = if (ms != null && nb > b0) {
                        // Al paso del metrónomo y arrancando cuando haga falta para llegar a la nota en un golpe
                        val travel = ((nb - b0) * ms.mpb * 1e6).toLong()
                        val arrive = onTick(plan, ms, nb, nowN + travel)
                        FollowClock(plan.score, wf(), b0, arrive - travel, ms.mpb, hold = nb, minBeat = b0, fixedMsPerBeat = ms.mpb)
                    } else FollowClock(plan.score, wf(), b0, nowN, mpbAt(b0), hold = nb)
                    if (accompany) playAccomp(plan, from, next?.beat ?: plan.endBeat, wf())
                    prompt = if (next != null) "Toca: " + names(next) else "¡Fragmento completado!"
                }
            }
            tape?.complete()
            passes += fol.barPass(); openPass = BarPass.NONE
            loops++
            lastPercent = if (correct + wrong == 0) null else 100 * correct / (correct + wrong)
            D("vuelta", "esperar: vuelta $loops terminada, $lastPercent % (aciertos=$correct fallos=$wrong) fallosPorCompás=$errorsByBar")
            message = advice()
            // Deja sonar el final del acompañamiento
            PauseClock.delayMs((msOf(plan, plan.endBeat, wf()) - msOf(plan, plan.steps.last().beat, wf())).coerceIn(300.0, 4000.0))
            tape?.deliver()
            if (!loop) break
            PauseClock.delayMs(700.0)
        }
    }

    /** El metrónomo que suena (el de la tarjeta Metrónomo): último golpe, duración del golpe y ms por negra. */
    private class MetroSync(val lastNanos: Long, val periodMs: Double, val beatQ: Double) { val mpb get() = periodMs / beatQ }
    private fun metroSync(): MetroSync? {
        val v = com.pianopro.app.ui.VisualMetro
        if (!v.active || v.periodMs <= 0) return null
        return MetroSync(v.lastBeatNanos, v.periodMs, v.beatWhole * 4)
    }
    /** Primer instante, a partir de [earliest], en que el pulso [beat] cae en su sitio del metrónomo (golpe o parte de golpe). */
    private fun onTick(plan: PracticePlan, ms: MetroSync, beat: Double, earliest: Long): Long {
        val ref = plan.score.measureStart(1)
        var frac = ((beat - ref) / ms.beatQ) % 1.0; if (frac < 0) frac += 1.0
        val p = ms.periodMs * 1e6
        val j = Math.ceil((earliest - ms.lastNanos) / p - frac - 1e-9)
        return ms.lastNanos + ((j + frac) * p).toLong()
    }

    /** Seguimiento en el modo de esperar: la nota acertada en verde; la falsa pone en rojo lo que tocaba. */
    private fun markWait(plan: PracticePlan, before: Int, pitch: Int, res: com.pianopro.core.practice.WaitResult, lastBeat: Double?, current: com.pianopro.core.practice.PracticeStep?) {
        val step = plan.steps.getOrNull(before) ?: return
        when (res) {
            com.pianopro.core.practice.WaitResult.PARTIAL, com.pianopro.core.practice.WaitResult.STEP_DONE, com.pianopro.core.practice.WaitResult.FINISHED ->
                if (pitch in step.pitches) follow.mark(step.beat, pitch, true)
                else if (lastBeat != null) follow.mark(lastBeat, pitch, true)
            com.pianopro.core.practice.WaitResult.WRONG, com.pianopro.core.practice.WaitResult.SPREAD -> follow.mark((current ?: step).beat, -1, false)
            com.pianopro.core.practice.WaitResult.MISSED -> {
                follow.mark(step.beat, -1, false)
                if (lastBeat != null && plan.steps.any { Math.abs(it.beat - lastBeat) < 1e-6 && pitch in it.pitches }) follow.mark(lastBeat, pitch, true)
            }
            com.pianopro.core.practice.WaitResult.IGNORED -> {}
        }
    }

    // ---------------- al ritmo
    private suspend fun runTempo(plan: PracticePlan, ch: Channel<TimedNote>, accompany: Boolean, loop: Boolean, ramp: Boolean, clicks: Boolean, target: Double) {
        val s = plan.score
        while (true) {
            val f = factor(plan, target)
            val beatLen = 4.0 / s.beatUnit
            val clickMs = msOf(plan, plan.startBeat + beatLen, f) - msOf(plan, plan.startBeat, f)
            // El metrónomo marca el pulso y espera a que entres: la vuelta empieza con tu primera nota, no te arrastra.
            // Con el seguimiento (partitura en movimiento o cursor que avanza) hay un compás de cuenta y la partitura
            // marca cuándo tocar cada nota: la vuelta empieza al acabar la cuenta, toques o no.
            prompt = if (following) "Un compás de cuenta… toca cada nota cuando llegue a la línea (${Math.round(speed * 100)} % del tempo)"
                else "Entra cuando quieras… (${Math.round(speed * 100)} % del tempo)"
            cursorBeat = plan.steps.first().beat; cursorHint = true; cursorWrong = false
            while (ch.tryReceive().isSuccess) { }
            tape?.restart()
            follow.clear()
            var clickN = 0
            var first: TimedNote? = null
            val waitStart = PauseClock.nanos()
            val countMs = s.beatsPerMeasureNum * clickMs
            val countT0 = waitStart / 1e6 + 200.0
            if (following) follow.clock = FollowClock(s, f, plan.startBeat, ((countT0 + countMs) * 1e6).toLong(), clickMs / beatLen)
            while (!following && first == null) {
                PauseClock.awaitRunning()
                // Con acompañamiento el metrónomo sigue marcando el pulso hasta que entras (aunque lo tengas apagado)
                if (clicks || accompany || clickN < s.beatsPerMeasureNum) {
                    clicker.beat(MetroTurn.Owner.EXERCISE, clickN % s.beatsPerMeasureNum == 0, clickMs, beatLen / 4.0)
                }
                clickN++
                val until = waitStart / 1e6 + clickN * clickMs
                while (first == null) {
                    val r = ch.tryReceive()
                    if (r.isSuccess) { first = r.getOrThrow(); break }
                    if (PauseClock.ms() >= until) break
                    delay(5)
                }
            }
            val base = msOf(plan, plan.startBeat, f)
            val stepMs = plan.steps.map { msOf(plan, it.beat, f) - base }
            val endMs = msOf(plan, plan.endBeat, f) - base
            // Reloj de la vuelta: tu primera nota cae en la primera nota del fragmento (con seguimiento: al acabar la cuenta).
            val t0Ms = if (following) countT0 + countMs else first!!.ms - stepMs.first()
            if (following) D("ritmo", "seguimiento: cuenta de ${s.beatsPerMeasureNum} pulsos; vuelta de ${Math.round(endMs)}ms")
            else D("ritmo", "entrada con ${pitchName(first!!.pitch)} tras ${clickN} clics; vuelta de ${Math.round(endMs)}ms")
            if (accompany && !following) playAccomp(plan, plan.steps.first().beat, plan.endBeat, f, inclusiveEnd = false)
            if (!following) prompt = "¡Sigue!"
            var accompStarted = !following
            val played = if (following) arrayListOf() else arrayListOf(TimedNote(first!!.pitch, first!!.ms - t0Ms))
            // El cursor se mueve con tus notas (marca lo último que has tocado), no con el metrónomo.
            val curTol = maxOf(150.0, clickMs * 0.35)
            cursorBeat = plan.steps.first().beat; cursorHint = false
            // Para el cursor rojo: qué notas de cada paso has tocado a tiempo, y hasta qué paso ya se ha comprobado.
            val got = Array(plan.steps.size) { HashSet<Int>() }
            fun mark(tn: TimedNote): Boolean {
                val k = com.pianopro.core.practice.stepForPlayedNote(plan.steps, stepMs, tn.pitch, tn.ms, curTol)
                val ok = k >= 0 && tn.pitch in plan.steps[k].pitches && Math.abs(tn.ms - stepMs[k]) <= curTol
                if (ok) got[k].add(tn.pitch)
                if (k >= 0) follow.mark(plan.steps[k].beat, if (ok) tn.pitch else -1, ok)
                return ok
            }
            played.firstOrNull()?.let { mark(it) }
            var checked = 0
            var redUntil = Double.NEGATIVE_INFINITY   // el cursor se queda rojo al menos 0,9 s tras un fallo
            cursorWrong = false
            // Siguiente clic: en el siguiente pulso de la vuelta después de tu entrada
            var nextClick = if (following) -countMs else Math.ceil((stepMs.first() + 1) / clickMs) * clickMs
            clickN = if (following) 0 else Math.round(nextClick / clickMs).toInt()
            while (true) {
                // Reloj con pausa: en la pausa «now» no avanza (ni clics, ni pasos comprobados, ni fin de vuelta).
                val now = PauseClock.ms() - t0Ms
                if (now > endMs + 400) break
                if (!accompStarted && now >= 0) {
                    accompStarted = true; prompt = "¡Sigue!"
                    if (accompany) playAccomp(plan, plan.startBeat, plan.endBeat, f, inclusiveEnd = false)
                }
                while (true) {
                    val r = ch.tryReceive(); if (!r.isSuccess) break; val n = r.getOrThrow()
                    val tn = TimedNote(n.pitch, n.ms - t0Ms); played += tn
                    val k = com.pianopro.core.practice.stepForPlayedNote(plan.steps, stepMs, tn.pitch, tn.ms, curTol)
                    if (k >= 0) cursorBeat = plan.steps[k].beat
                    // Rojo si la nota es falsa.
                    if (!mark(tn)) redUntil = tn.ms + 900
                    D("ritmo", "nota ${pitchName(tn.pitch)}(${tn.pitch}) t=${Math.round(tn.ms)}ms -> paso $k (previsto ${if (k >= 0) Math.round(stepMs[k]) else -1}ms) cursor=${fmtB(cursorBeat)}")
                }
                // Pasos cuyo momento ya ha pasado: si falta alguna nota (p. ej. de un acorde), el cursor se pone rojo.
                while (checked < plan.steps.size && now > stepMs[checked] + curTol) {
                    val missing = plan.steps[checked].missing(got[checked])
                    if (missing.isNotEmpty()) {
                        redUntil = now + 900
                        for (p in missing) follow.mark(plan.steps[checked].beat, p, false)
                        D("ritmo", "paso $checked incompleto: faltan ${missing.joinToString("+") { pitchName(it) }}")
                    }
                    checked++
                }
                cursorWrong = now < redUntil
                if ((clicks || now < 0) && now >= nextClick && now < endMs) {
                    clicker.beat(MetroTurn.Owner.EXERCISE, clickN % s.beatsPerMeasureNum == 0, clickMs, beatLen / 4.0)
                    clickN++; nextClick += clickMs
                }
                delay(10)
            }
            tape?.complete(); tape?.deliver()
            val tol = maxOf(150.0, clickMs * 0.35)
            val r = TimedScorer.score(plan.steps, stepMs, played, tol)
            correct += r.hits; wrong += r.expected - r.hits + r.extra
            addErrors(r.errorsByBar); passes += r.pass
            loops++
            rhythmNote = if (r.percent >= 70) r.rhythmAdvice(clickMs / beatLen) else null
            steady = r.steady(clickMs / beatLen)
            lastPercent = r.percent
            D("vuelta", "ritmo: vuelta $loops terminada, ${r.percent} % (aciertos=${r.hits}/${r.expected}, de más=${r.extra}) tempo=${Math.round(speed * 100)}% fallosPorCompás=${r.errorsByBar}")
            var note = "Vuelta $loops: ${r.percent} % de acierto (${r.hits} de ${r.expected} notas" + (if (r.extra > 0) ", ${r.extra} de más" else "") + ")."
            if (ramp) {
                if (r.percent >= 90 && speed < 1.0 - 1e-6) { speed = minOf(1.0, speed + 0.05); note += " ¡Muy bien! Subo el tempo al ${Math.round(speed * 100)} %." }
                else if (r.percent < 60 && speed > 0.35 && slowDownOnMistakes) { speed = maxOf(0.3, speed - 0.05); note += " Bajo un poco el tempo (${Math.round(speed * 100)} %) para que vaya más limpio." }
                else if (r.percent >= 90) note += " ¡Ya lo tocas al tempo de la obra!"
            }
            message = note + (rhythmNote?.let { " $it" } ?: "") + (advice()?.let { "\n$it" } ?: "")
            cursorBeat = null; cursorWrong = false
            if (!loop) break
            prompt = "Siguiente vuelta…"
            PauseClock.delayMs(1500.0)
        }
    }

    /** Consejo según dónde se acumulan los fallos. */
    fun advice(): String? {
        val worst = errorsByBar.entries.sortedByDescending { it.value }.take(3).filter { it.value >= 2 }
        if (worst.isEmpty()) return null
        return "Te cuesta más: " + worst.joinToString(", ") { "compás ${it.key} (${it.value} fallos)" } +
            ". Ensaya ese compás solo, despacio, y luego únelo al anterior y al siguiente."
    }
}
