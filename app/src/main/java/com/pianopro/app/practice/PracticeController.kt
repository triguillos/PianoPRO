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
    /** Fallos acumulados por compás en esta sesión de ensayo. */
    var errorsByBar by mutableStateOf<Map<Int, Int>>(emptyMap()); private set
    /** Velocidad del ensayo, en proporción del tempo objetivo (0.3-1.2). */
    var speed by mutableStateOf(0.6)
    /** Si una vuelta al ritmo sale mal, bajar el tempo (si no, el tempo solo sube). */
    var slowDownOnMistakes by mutableStateOf(true)
    /** Ensayo en pausa: metrónomo, acompañamiento y evaluación congelados (ver [PauseClock]). */
    val paused: Boolean get() = PauseClock.paused
    /** Último fallo (para colorear un instante el aviso). */
    var lastWrongAt by mutableStateOf(0L); private set

    private var job: Job? = null
    private val accompJobs = mutableListOf<Job>()
    private var listener: ((MidiIn) -> Unit)? = null
    private var out = Output.ALTAVOZ
    private val sentAt = ConcurrentHashMap<Int, Long>()
    private val sounding = ConcurrentHashMap.newKeySet<Int>()

    fun start(plan: PracticePlan, mode: PracticeMode, accompany: Boolean, loop: Boolean, ramp: Boolean, clicks: Boolean, output: Output, targetTempo: Double, continueOnError: Boolean = true) {
        stop()
        PauseClock.reset()
        this.continueOnError = continueOnError
        if (plan.steps.isEmpty()) { message = "En esos compases no hay notas de la mano que quieres ensayar."; return }
        out = output
        correct = 0; wrong = 0; loops = 0; lastPercent = null; message = null; errorsByBar = emptyMap()
        D("start", "modo=$mode mano=${plan.practiced} compases=${plan.fromBar}-${plan.toBar} pasos=${plan.steps.size} acomp=$accompany bucle=$loop seguir=$continueOnError tempo=${Math.round(speed * 100)}% salida=$output")
        val ch = Channel<TimedNote>(Channel.UNLIMITED)
        val l: (MidiIn) -> Unit = { ev ->
            // En pausa no se analiza nada de lo que tocas.
            if (ev is MidiIn.NoteOn && ev.velocity > 0 && !PauseClock.isPausedNow) {
                // Si el piano devolviera las notas que le manda la app, no se cuentan como tuyas.
                val sent = sentAt[ev.pitch]
                val t = if (ev.timeNanos > 0) ev.timeNanos else System.nanoTime()
                // Tiempo en el reloj con pausa: lo que duraron las pausas no cuenta como retraso.
                if (sent == null || t - sent > 80_000_000L) ch.trySend(TimedNote(ev.pitch, PauseClock.toPausedBase(t) / 1e6))
            }
        }
        listener = l
        midi.addListener(l)
        running = true
        job = scope.launch(Dispatchers.Default) {
            try {
                when (mode) {
                    PracticeMode.WAIT -> runWait(plan, ch, accompany, loop, targetTempo)
                    PracticeMode.TEMPO -> runTempo(plan, ch, accompany, loop, ramp, clicks, targetTempo)
                }
            } finally {
                withContext(kotlinx.coroutines.NonCancellable) { finish() }
            }
        }
    }

    /** En el modo de esperar: si fallas, se apunta el fallo y se sigue (true) o se espera a que aciertes (false). */
    private var continueOnError = true

    fun stop() { if (running) D("stop", "parado (botón o salida de pantalla)"); job?.cancel(); job = null; if (running) finish(); PauseClock.reset() }

    /** Botón «Pausa»: congela el metrónomo, el acompañamiento y la evaluación; «Continuar» sigue desde el mismo punto. */
    fun togglePause() {
        if (PauseClock.isPausedNow) {
            PauseClock.resume(); D("pausa", "continuar")
        } else {
            PauseClock.pause(); D("pausa", "en pausa")
            for (p in sounding) player.noteOffTo(out, p)
            sounding.clear()
            com.pianopro.app.ui.VisualMetro.pause()
        }
    }

    private fun D(area: String, msg: String) = com.pianopro.app.debug.DebugLog.log(area, msg)
    private fun fmtB(b: Double?) = b?.let { String.format(java.util.Locale.ROOT, "%.2f", it) } ?: "-"

    private fun finish() {
        D("fin", "fin del ensayo: cursor oculto")
        accompJobs.forEach { it.cancel() }; accompJobs.clear()
        for (p in sounding) player.noteOffTo(out, p)
        sounding.clear()
        listener?.let { midi.removeListener(it) }; listener = null
        running = false
        cursorBeat = null; cursorWrong = false; cursorHint = false
        prompt = ""
    }

    private fun factor(plan: PracticePlan, target: Double) = speed * target / plan.score.baseTempo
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
        sentAt[n.pitch] = System.nanoTime()
        if (n.pitch in sounding) player.noteOffTo(out, n.pitch)
        player.noteOnTo(out, n.pitch, n.velocity)
        sounding += n.pitch
        val dur = (msOf(plan, n.startBeat + n.durationBeats, f) - msOf(plan, n.startBeat, f)).coerceIn(80.0, 4000.0)
        accompJobs += scope.launch(Dispatchers.Default) {
            PauseClock.delayMs(dur - 10)
            player.noteOffTo(out, n.pitch); sounding -= n.pitch
        }
    }

    private fun names(pitches: Set<Int>) = pitches.sorted().joinToString(" + ") { pitchName(it) }

    private fun addErrors(m: Map<Int, Int>) {
        if (m.isEmpty()) return
        val e = errorsByBar.toMutableMap()
        for ((b, c) in m) e[b] = (e[b] ?: 0) + c
        errorsByBar = e
    }

    // ---------------- esperar mis notas
    private suspend fun runWait(plan: PracticePlan, ch: Channel<TimedNote>, accompany: Boolean, loop: Boolean, target: Double) {
        val f = factor(plan, target)
        while (true) {
            val fol = WaitFollower(plan.steps, continueOnError)
            while (ch.tryReceive().isSuccess) { /* descarta lo tocado antes */ }
            // Lo que toca la otra mano antes de tu primera nota
            if (accompany) playAccomp(plan, plan.startBeat, plan.steps.first().beat, f)
            // Hasta tu primera nota, el cursor marca atenuado dónde empiezas; luego, lo último que has tocado.
            cursorBeat = plan.steps.first().beat; cursorHint = true; cursorWrong = false
            prompt = "Toca: " + names(plan.steps.first().pitches)
            while (!fol.finished) {
                val n = ch.receive()
                val before = fol.index
                val okBefore = fol.correct; val wrongBefore = fol.wrong
                val errsBefore = HashMap(fol.errorsByBar)
                val res = fol.onNote(n.pitch)
                cursorBeat = fol.lastBeat ?: plan.steps.first().beat
                cursorHint = fol.lastBeat == null
                // Rojo si la nota es falsa o si te has dejado algo atrás (p. ej. notas de un acorde)
                cursorWrong = res == com.pianopro.core.practice.WaitResult.WRONG || res == com.pianopro.core.practice.WaitResult.MISSED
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
                    if (accompany) playAccomp(plan, from, next?.beat ?: plan.endBeat, f)
                    prompt = if (next != null) "Toca: " + names(next.pitches) else "¡Fragmento completado!"
                }
            }
            loops++
            lastPercent = if (correct + wrong == 0) null else 100 * correct / (correct + wrong)
            D("vuelta", "esperar: vuelta $loops terminada, $lastPercent % (aciertos=$correct fallos=$wrong) fallosPorCompás=$errorsByBar")
            message = advice()
            // Deja sonar el final del acompañamiento
            PauseClock.delayMs((msOf(plan, plan.endBeat, f) - msOf(plan, plan.steps.last().beat, f)).coerceIn(300.0, 4000.0))
            if (!loop) break
            PauseClock.delayMs(700.0)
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
            prompt = "Entra cuando quieras… (${Math.round(speed * 100)} % del tempo)"
            cursorBeat = plan.steps.first().beat; cursorHint = true; cursorWrong = false
            while (ch.tryReceive().isSuccess) { }
            var clickN = 0
            var first: TimedNote? = null
            val waitStart = PauseClock.nanos()
            while (first == null) {
                PauseClock.awaitRunning()
                if (clicks || clickN < s.beatsPerMeasureNum) {
                    clicker.click(clickN % s.beatsPerMeasureNum == 0)
                    com.pianopro.app.ui.VisualMetro.beat(clickMs, clickN % s.beatsPerMeasureNum == 0, beatLen / 4.0)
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
            // Reloj de la vuelta: tu primera nota cae en la primera nota del fragmento.
            val t0Ms = first!!.ms - stepMs.first()
            D("ritmo", "entrada con ${pitchName(first!!.pitch)} tras ${clickN} clics; vuelta de ${Math.round(endMs)}ms")
            if (accompany) playAccomp(plan, plan.steps.first().beat, plan.endBeat, f, inclusiveEnd = false)
            prompt = "¡Sigue!"
            val played = arrayListOf(TimedNote(first!!.pitch, first!!.ms - t0Ms))
            // El cursor se mueve con tus notas (marca lo último que has tocado), no con el metrónomo.
            val curTol = maxOf(150.0, clickMs * 0.35)
            cursorBeat = plan.steps.first().beat; cursorHint = false
            // Para el cursor rojo: qué notas de cada paso has tocado a tiempo, y hasta qué paso ya se ha comprobado.
            val got = Array(plan.steps.size) { HashSet<Int>() }
            fun mark(tn: TimedNote): Boolean {
                val k = com.pianopro.core.practice.stepForPlayedNote(plan.steps, stepMs, tn.pitch, tn.ms, curTol)
                val ok = k >= 0 && tn.pitch in plan.steps[k].pitches && Math.abs(tn.ms - stepMs[k]) <= curTol
                if (ok) got[k].add(tn.pitch)
                return ok
            }
            mark(played.first())
            var checked = 0
            var redUntil = 0.0   // el cursor se queda rojo al menos 0,9 s tras un fallo
            cursorWrong = false
            // Siguiente clic: en el siguiente pulso de la vuelta después de tu entrada
            var nextClick = Math.ceil((stepMs.first() + 1) / clickMs) * clickMs
            clickN = Math.round(nextClick / clickMs).toInt()
            while (true) {
                // Reloj con pausa: en la pausa «now» no avanza (ni clics, ni pasos comprobados, ni fin de vuelta).
                val now = PauseClock.ms() - t0Ms
                if (now > endMs + 400) break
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
                    val missing = plan.steps[checked].pitches - got[checked]
                    if (missing.isNotEmpty()) {
                        redUntil = now + 900
                        D("ritmo", "paso $checked incompleto: faltan ${missing.joinToString("+") { pitchName(it) }}")
                    }
                    checked++
                }
                cursorWrong = now < redUntil
                if (clicks && now >= nextClick && now < endMs) {
                    clicker.click(clickN % s.beatsPerMeasureNum == 0)
                    com.pianopro.app.ui.VisualMetro.beat(clickMs, clickN % s.beatsPerMeasureNum == 0, beatLen / 4.0)
                    clickN++; nextClick += clickMs
                }
                delay(10)
            }
            val tol = maxOf(150.0, clickMs * 0.35)
            val r = TimedScorer.score(plan.steps, stepMs, played, tol)
            correct += r.hits; wrong += r.expected - r.hits + r.extra
            addErrors(r.errorsByBar)
            loops++
            lastPercent = r.percent
            D("vuelta", "ritmo: vuelta $loops terminada, ${r.percent} % (aciertos=${r.hits}/${r.expected}, de más=${r.extra}) tempo=${Math.round(speed * 100)}% fallosPorCompás=${r.errorsByBar}")
            var note = "Vuelta $loops: ${r.percent} % de acierto (${r.hits} de ${r.expected} notas" + (if (r.extra > 0) ", ${r.extra} de más" else "") + ")."
            if (ramp) {
                if (r.percent >= 90 && speed < 1.0 - 1e-6) { speed = minOf(1.0, speed + 0.05); note += " ¡Muy bien! Subo el tempo al ${Math.round(speed * 100)} %." }
                else if (r.percent < 60 && speed > 0.35 && slowDownOnMistakes) { speed = maxOf(0.3, speed - 0.05); note += " Bajo un poco el tempo (${Math.round(speed * 100)} %) para que vaya más limpio." }
                else if (r.percent >= 90) note += " ¡Ya lo tocas al tempo de la obra!"
            }
            message = note + (advice()?.let { "\n$it" } ?: "")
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
