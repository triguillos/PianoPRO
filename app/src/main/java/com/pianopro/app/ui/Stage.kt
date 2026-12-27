package com.pianopro.app.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.pianopro.app.midi.MidiIn
import com.pianopro.core.concert.ConcertPiece
import com.pianopro.core.concert.ConcertRecord
import com.pianopro.core.concert.ConcertReview
import com.pianopro.core.concert.PieceGrade
import com.pianopro.core.concert.StageEnd
import com.pianopro.core.curriculum.Piece
import com.pianopro.core.eval.EvalKind
import com.pianopro.core.eval.EvaluationResult
import com.pianopro.core.eval.Evaluator
import com.pianopro.core.eval.Performance
import com.pianopro.core.eval.PerformanceRecorder
import com.pianopro.core.eval.ScoreFollower
import com.pianopro.core.model.Score
import com.pianopro.core.progress.RecitalTake
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class StagePiece(val piece: Piece, val score: Score) { val title get() = piece.title }

/** Lo que se está viendo: [ended] = se ha acabado el programa; [reviewing] = corrigiendo el concierto. */
data class StageState(
    val pieces: List<StagePiece>,
    val index: Int = 0,
    /** Ya ha sonado alguna nota de esta obra. */
    val started: Boolean = false,
    val ended: Boolean = false,
    val reviewing: Boolean = false,
) {
    val now get() = pieces[index]
    val next get() = pieces.getOrNull(index + 1)
}

/** Una obra del último concierto; [result] null = no se tocó. */
class ConcertItem(val pieceId: String, val title: String, val score: Score, val performance: Performance?, val result: EvaluationResult?)
class ConcertOutcome(val recitalId: String, val name: String, val items: List<ConcertItem>, val review: ConcertReview)

/**
 * Toca un recital: las partituras salen una detrás de otra y pasan solas al terminar cada obra. En modo concierto ([graded])
 * graba y corrige cada una por detrás, sin enseñar nada hasta el final. No toca el progreso de los cursos ni el historial.
 */
class Stage(private val vm: MainViewModel, private val scope: CoroutineScope) {
    var state by mutableStateOf<StageState?>(null); private set
    var error by mutableStateOf<String?>(null); private set
    /** Por dónde va el alumno en la partitura (en negras), para pasarla sola; null hasta la primera nota. */
    var beat by mutableStateOf<Double?>(null); private set
    /** El último concierto, para la pantalla de valoración. */
    var outcome by mutableStateOf<ConcertOutcome?>(null); private set

    /** Lo que se toca de una obra. Al pasar de obra se cambia entero: así una nota nunca cae a medias entre dos. */
    private class Take(score: Score) {
        val recorder = PerformanceRecorder()
        val follower = ScoreFollower(score)
        @Volatile var t0 = 0L
        @Volatile var last = 0L
    }
    private class Done(val performance: Performance, val result: Deferred<EvaluationResult?>)

    private var recitalId: String? = null
    private var graded = false
    private var done = emptyArray<Done?>()
    @Volatile private var take: Take? = null
    private var job: Job? = null

    private val listener: (MidiIn) -> Unit = l@{ ev ->
        val t = take ?: return@l
        if (t.t0 == 0L) {
            // El pedal pisado antes de la primera nota ya cuenta
            if (ev is MidiIn.Control && ev.controller == 64) t.recorder.sustain(ev.value, 0.0)
            if (ev is MidiIn.NoteOn && ev.velocity > 0) t.t0 = ev.timeNanos else return@l
        }
        val ms = (ev.timeNanos - t.t0) / 1e6
        when (ev) {
            is MidiIn.NoteOn -> { t.recorder.noteOn(ev.pitch, ev.velocity, ms); if (ev.velocity > 0) t.follower.onNote(ev.pitch, ms) }
            is MidiIn.NoteOff -> t.recorder.noteOff(ev.pitch, ms)
            is MidiIn.Control -> if (ev.controller == 64) t.recorder.sustain(ev.value, ms)
        }
        t.last = System.nanoTime()
    }

    /** Empieza el recital (si ya está en marcha, p. ej. al girar la tablet, sigue por donde iba). */
    fun start(id: String, graded: Boolean) {
        if (recitalId == id && this.graded == graded && (state != null || job?.isActive == true)) return
        stop()
        val recital = Recitals.get(vm.store.currentUser?.id, id) ?: return
        recitalId = id; this.graded = graded
        vm.stop(); UiPrefs.editFingers = false
        job = scope.launch {
            val failed = ArrayList<String>()
            val pieces = recital.pieces.mapNotNull { pid -> vm.piece(pid) }.mapNotNull { p ->
                runCatching { StagePiece(p, vm.loadScore(p)).also { require(it.score.notes.isNotEmpty()) } }
                    .onFailure { if (it is kotlinx.coroutines.CancellationException) throw it; failed += p.title }.getOrNull()
            }
            if (failed.isNotEmpty()) vm.toast = "No se han podido abrir: ${failed.joinToString(", ")}."
            if (pieces.isEmpty()) { error = "No se ha podido abrir ninguna obra de este ${Recitals.ONE.lowercase()}."; return@launch }
            done = arrayOfNulls(pieces.size)
            state = StageState(pieces)
            show(0)
            vm.midi.addListener(listener)
            launch { vm.midi.connected.collect { if (it == null) releaseKeys() } }
            follow()
        }
    }

    private fun show(i: Int) {
        val s = state ?: return
        beat = null
        take = Take(s.pieces[i].score)
        state = s.copy(index = i, started = false, ended = false)
        // Los dedos de la siguiente se calculan ya: así su partitura sale al momento
        // (primero los de esta: el cálculo va de uno en uno y, si empezara por la siguiente, la que toca ahora tendría que esperarla)
        if (!graded) s.pieces.getOrNull(i + 1)?.let { n ->
            val level = UiPrefs.fingeringLevel
            if (level != com.pianopro.core.fingering.FingeringLevel.NONE) scope.launch(Dispatchers.Default) {
                runCatching { FingeringCache.get(s.pieces[i].score, level) }
                runCatching { FingeringCache.get(n.score, level) }
            }
        }
    }

    /** Piano desconectado: las teclas que estaban pulsadas se dan por soltadas; si no, la obra no pasaría sola a la siguiente. */
    private fun releaseKeys() {
        val t = take ?: return
        if (t.t0 == 0L || t.recorder.openCount() == 0) return
        val now = System.nanoTime()
        t.recorder.releaseAll((now - t.t0) / 1e6)
        t.last = now
    }

    private suspend fun follow() {
        while (true) {
            delay(100)
            val t = take ?: continue
            val s = state ?: return
            if (t.t0 == 0L || s.ended) continue
            if (!s.started) state = s.copy(started = true)
            t.follower.beat?.let { if (it != beat) beat = it }
            if (StageEnd.finished(t.follower.reachedEnd, t.follower.progress, t.recorder.openCount(), (System.nanoTime() - t.last) / 1e6)) next()
        }
    }

    /** Da por tocada la obra (en concierto se corrige con lo que haya sonado; sin tocar, cuenta como saltada) y saca la siguiente. */
    fun next() {
        val s = state ?: return
        if (s.ended || s.reviewing) return
        keep(s)
        if (s.next != null) show(s.index + 1) else end()
    }

    /** Vuelve a la obra anterior (solo al tocar para alguien: en concierto no se repite). */
    fun previous() {
        val s = state ?: return
        if (graded) return
        if (s.ended) show(s.index) else if (s.index > 0) show(s.index - 1)
    }

    fun again() { if (!graded && state != null) show(0) }

    /** Acaba el concierto antes de tiempo y valora lo tocado. */
    fun finishNow() { val s = state ?: return; if (!s.ended && !s.reviewing) { keep(s); end() } }

    /** Hay algo tocado que valorar. */
    val hasSomething: Boolean get() = done.any { it != null } || (take?.recorder?.noteCount() ?: 0) >= MIN_NOTES

    private fun keep(s: StageState) {
        val t = take ?: return
        take = null
        if (t.t0 == 0L || t.recorder.noteCount() < MIN_NOTES) return
        val perf = t.recorder.finish((System.nanoTime() - t.t0) / 1e6)
        val p = s.now
        // Para escuchar tu evolución se guarda si se ha tocado casi entera: un trozo no se puede comparar con nada
        val whole = t.follower.progress >= WHOLE
        if (!graded) { if (whole) scope.launch { record(p.piece, perf, null) }; return }
        val hands = vm.store.currentUser?.hands
        done[s.index] = Done(perf, scope.async(Dispatchers.Default) {
            runCatching {
                Evaluator.evaluate(p.score, perf, EvalKind.PIEZA, vm.scores.targetTempo(p.piece, p.score),
                    ease = com.pianopro.core.fingering.HandEase.of(p.score, hands))
            }.getOrNull()
        }.also { r -> if (whole) scope.launch { record(p.piece, perf, r) } })
    }

    /** Guarda lo tocado entre las grabaciones del alumno, con su nota si es un concierto. */
    private suspend fun record(p: Piece, perf: Performance, result: Deferred<EvaluationResult?>?) {
        val uid = vm.store.currentUser?.id ?: return
        val name = Recitals.get(uid, recitalId ?: return)?.name.orEmpty()
        val at = System.currentTimeMillis()
        val arr = Arrangements.recordName(p)
        val nota = result?.await()?.nota
        withContext(Dispatchers.IO) {
            val file = vm.takes.save(at, perf) ?: return@withContext
            vm.store.addRecitalTake(uid, RecitalTake(p.id, p.title, at, file, nota, name, arr))
        }
    }

    private fun end() {
        val s = state ?: return
        val id = recitalId ?: return
        take = null; beat = null
        if (!graded) { state = s.copy(ended = true); return }
        state = s.copy(reviewing = true)
        vm.midi.removeListener(listener)
        job?.cancel()
        val uid = vm.store.currentUser?.id
        val list = done
        job = scope.launch {
            val items = s.pieces.mapIndexed { i, p -> ConcertItem(p.piece.id, p.title, p.score, list[i]?.performance, list[i]?.result?.await()) }
            val review = withContext(Dispatchers.Default) { ConcertReview.of(items.map { ConcertPiece(it.title, it.result, it.score) }) }
            outcome = ConcertOutcome(id, Recitals.get(uid, id)?.name.orEmpty(), items, review)
            if (uid != null && review.tocadas > 0) Recitals.edit(uid, id) {
                it.played(ConcertRecord(System.currentTimeMillis(), review.nota, items.map { x -> PieceGrade(x.title, x.result?.nota) }))
            }
            // La valoración ocupa el sitio del escenario: «Atrás» vuelve al recital
            if (vm.current is Screen.StageS) { vm.back(); vm.go(Screen.ConcertResultS(id)) }
        }
    }

    /** Sale del recital sin valorar nada. */
    fun stop() {
        if (recitalId == null) return
        vm.midi.removeListener(listener)
        take = null; recitalId = null; error = null
        state = null; beat = null; done = emptyArray()
        job?.cancel(); job = null
    }

    private companion object {
        /** Con menos notas no se ha tocado la obra: ha sido un roce o una prueba del piano. */
        const val MIN_NOTES = 3
        /** Parte de la obra que hay que recorrer para guardar la toma. */
        const val WHOLE = 0.8
    }
}
