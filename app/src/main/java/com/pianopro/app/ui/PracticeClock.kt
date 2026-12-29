package com.pianopro.app.ui

import com.pianopro.app.midi.MidiIn
import com.pianopro.app.social.Notifier
import com.pianopro.core.progress.PracticeTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Las 00:00 de hoy en la hora de la tablet. */
fun startOfToday(): Long = java.util.Calendar.getInstance().apply {
    set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0); set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
}.timeInMillis

/**
 * Mide lo que el alumno estudia de verdad en cada pieza. Corre mientras su pantalla está abierta y pasa algo: se toca el
 * piano o la pantalla, o suena la partitura. Tras un par de minutos sin nada se para, y lo que se dejó abierto no cuenta.
 */
class PracticeClock(private val vm: MainViewModel) {
    private var uid: String? = null
    private var pieceId: String? = null
    private var start = 0L
    private var seconds = 0
    private val onNote: (MidiIn) -> Unit = { touch() }

    fun run(scope: CoroutineScope) {
        vm.midi.addListener(onNote)
        scope.launch {
            while (true) {
                delay(1000)
                tick()
            }
        }
    }

    /** Guarda lo que falte y deja de escuchar el piano. */
    fun stop() { vm.midi.removeListener(onNote); flush() }

    private fun tick() {
        val user = vm.store.currentUser?.id
        val id = target(vm.current).takeIf { Notifier.appVisible }
        if (id != pieceId || user != uid) { flush(); pieceId = id; uid = user; start = System.currentTimeMillis(); touch() }
        if (id == null) return
        if (vm.player.state.value.playing) touch()
        if (System.currentTimeMillis() - lastTouch < PracticeTime.IDLE_SECONDS * 1000L) seconds++
        // De vez en cuando se guarda, por si la app se cierra de golpe
        if (seconds >= 60) flush()
    }

    private fun flush() {
        val id = pieceId; val user = uid
        // Lo de menos de unos segundos es pasar por la pantalla, no estudiar
        val today = startOfToday()
        if (id != null && user != null && seconds >= 5) vm.store.addPractice(user, id, maxOf(start, today), seconds, today)
        seconds = 0
    }

    /** La pieza que se está estudiando (o la unidad, si se lee su clase), de un curso o de Diversión; null en lo demás. */
    private fun target(s: Screen): String? = when (s) {
        is Screen.PieceS -> s.pieceId.takeIf { studied(s, s.itemId) }
        is Screen.PracticeS -> s.pieceId.takeIf { studied(s, s.itemId) }
        is Screen.EvaluateS -> s.pieceId.takeIf { studied(s, s.itemId) }
        is Screen.TutorS -> s.pieceId.takeIf { studied(s, s.itemId) }
        is Screen.SightTutorS -> vm.item(s.itemId)?.options?.firstOrNull()?.id?.takeIf { studied(s, s.itemId) }
        is Screen.ResultS -> s.pieceId.takeIf { s.itemId != MainViewModel.REC_KEY }
        is Screen.UnitS -> s.stepId.takeIf { LastActivity.owner(s) != null }
        else -> null
    }
    private fun studied(s: Screen, itemId: String) = itemId == MainViewModel.FUN_ITEM || LastActivity.owner(s) != null

    companion object {
        @Volatile private var lastTouch = 0L
        fun touch() { lastTouch = System.currentTimeMillis() }
    }
}
