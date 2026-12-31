package com.pianopro.app.ui.games

import com.pianopro.app.audio.Synth
import com.pianopro.app.midi.MidiController
import com.pianopro.core.game.GameNote
import com.pianopro.core.game.ZinnoCue
import com.pianopro.core.game.ZinnoMusic
import com.pianopro.core.game.ZinnoRun

/**
 * Hace sonar una partida: la música, que se pide con un poco de adelanto para que entre clavada, y los efectos en cuanto ocurren.
 * [startNanos] = hora del pulso 0. Por el piano conectado no hay batería.
 */
class GameSound(private val synth: Synth, private val midi: MidiController, private val run: ZinnoRun, private val toPiano: Boolean) {
    private val music = ZinnoMusic(run)
    private val nanosPerBeat = 60e9 / run.bpm
    private var next = 0
    private var startNanos = 0L
    /** Lo que tarda la tablet en sonar: la música se pide antes para que lo que se oye y lo que se ve vayan a la vez. */
    private val early: Long = if (toPiano) 0L else if (synth.outputDelayMs > 0) (synth.outputDelayMs * 1_000_000L - synth.chip.lead).coerceIn(0L, 300_000_000L) else 80_000_000L

    private class Key(val pitch: Int, val vel: Int, val on: Long, val off: Long) { var sounding = false }
    private val keys = ArrayList<Key>()

    fun start(nanos: Long) { startNanos = nanos }

    /** Se llama en cada imagen, con la hora de ahora y el pulso de la partida. */
    fun update(now: Long, cues: List<Pair<ZinnoCue, Double>>) {
        val horizon = (now - startNanos + if (toPiano) 0L else AHEAD) / nanosPerBeat
        // Perdida la partida, la música se calla y queda solo el final
        if (cues.any { it.first == ZinnoCue.DERROTA }) { next = Int.MAX_VALUE; silence() }
        while (next < music.notes.size && music.notes[next].beat <= horizon) ask(music.notes[next++])
        for ((cue, beat) in cues) music.cue(cue, beat).forEach { ask(it) }
        if (toPiano) pump(now)
    }

    private fun ask(n: GameNote) {
        val at = startNanos + (n.beat * nanosPerBeat).toLong(); val len = (n.beats * nanosPerBeat).toLong()
        if (!toPiano) { synth.game(n.part, n.pitch, n.vol, at - early, len); return }
        val vel = when (n.part) { GameNote.Part.BATERIA -> return; GameNote.Part.BAJO -> 62; GameNote.Part.ARPEGIO -> 44; GameNote.Part.MELODIA -> 62; GameNote.Part.EFECTO -> 70 }
        keys += Key(n.pitch, (vel * (0.6f + n.vol * 0.5f)).toInt().coerceIn(1, 100), at, at + len)
    }
    private fun pump(now: Long) {
        for (k in keys) if (k.sounding && now >= k.off) { midi.noteOff(k.pitch); k.sounding = false }
        for (k in keys) if (!k.sounding && now >= k.on && now < k.off) { midi.noteOn(k.pitch, k.vel); k.sounding = true }
        keys.removeAll { now >= it.off && !it.sounding }
    }

    /** Pausa: se calla todo. Al seguir ([resume]) la música continúa por el pulso en que iba. */
    fun silence() { if (toPiano) { keys.filter { it.sounding }.forEach { midi.noteOff(it.pitch) } }; keys.clear(); if (!toPiano) synth.chip.clear() }
    fun resume(nanos: Long, beat: Double) {
        startNanos = nanos
        if (next != Int.MAX_VALUE) next = music.notes.indexOfFirst { it.beat >= beat }.let { if (it < 0) music.notes.size else it }
    }

    companion object { private const val AHEAD = 450_000_000L }
}
