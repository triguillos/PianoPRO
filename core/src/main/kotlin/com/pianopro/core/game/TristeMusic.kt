package com.pianopro.core.game

/**
 * La música de «Triste», compuesta para el juego: un aire de habanera, suave, que se va animando con las filas. Va siempre en la tonalidad de
 * la escala y con acordes que llevan las notas del trozo que cae. Deja libre el centro del teclado, que es donde toca el alumno.
 */
class TristeMusic(private val run: TristeRun) : GameScore {
    private val scale = run.level.scale
    private val home = Harmony.home(scale.tonic, scale.minor); private val away = Harmony.away(scale.tonic, scale.minor); private val pull = Harmony.pull(scale.tonic)

    /** Un acorde por compás. */
    private val bars: List<Harmony> = buildList {
        for (p in run.pieces) {
            val ns = p.cols.map { (scale.tonic + scale.steps[it]) % 12 }
            fun fits(h: Harmony) = (if (ns.first() in h.notes) 3 else 0) + (if (ns.last() in h.notes) 2 else 0) + ns.count { it in h.notes }
            // El de casa gana los empates; en el segundo compás, si lo hay, la música se aleja y vuelve
            add(listOf(home, pull, away).maxBy { fits(it) })
            if (run.level.beatsPerPiece == 8) add(if (p.last) pull else away)
        }
    }
    fun chordAt(beat: Double): Harmony = when {
        beat < TristeRun.INTRO -> home
        beat < run.end -> bars[((beat - TristeRun.INTRO + 1e-6) / 4).toInt().coerceAtMost(bars.lastIndex)]
        beat < run.end + 2 -> pull
        else -> home
    }

    override val notes: List<GameNote> = buildList {
        for (k in 0..3) { add(drum(k.toDouble(), GameNote.PLATILLO)); add(GameNote(k.toDouble(), 0.5, home.up(k, HIGH), 0.6f, GameNote.Part.ARPEGIO)) }
        add(GameNote(0.0, 3.5, home.low, 0.7f, GameNote.Part.BAJO))
        for ((i, h) in bars.withIndex()) bar(TristeRun.INTRO + i * 4.0, h, i.toDouble() / bars.size)
        val e = run.end
        add(GameNote(e, 1.8, pull.low, 0.8f, GameNote.Part.BAJO)); for (k in 0..3) add(GameNote(e + k * 0.5, 0.45, pull.up(k, HIGH), 0.6f, GameNote.Part.ARPEGIO))
        for (b in 0..1) bar(e + 2 + b * 4, home, 1.0)
    }.sortedBy { it.beat }

    private fun MutableList<GameNote>.bar(t: Double, h: Harmony, joy: Double) {
        // Bajo de habanera
        for ((at, up) in listOf(0.0 to 0, 1.5 to 7, 2.0 to 12, 3.0 to 7)) add(GameNote(t + at, if (at == 0.0) 1.3 else 0.8, h.low + up, 0.75f, GameNote.Part.BAJO))
        for (k in 0..7) if (joy > 0.34 || k % 2 == 1) add(GameNote(t + k * 0.5, 0.4, h.up(WAVE[k], HIGH), if (k % 2 == 1) 0.55f else 0.35f, GameNote.Part.ARPEGIO))
        add(drum(t, GameNote.BOMBO)); add(drum(t + 1.5, GameNote.BOMBO, 0.5f)); add(drum(t + 2, GameNote.CAJA, 0.4f)); add(drum(t + 3, GameNote.CAJA, 0.25f))
        for (k in 0..3) add(drum(t + k + 0.5, GameNote.PLATILLO, 0.25f)); if (joy > 0.67) for (k in 0..3) add(drum(t + k, GameNote.PLATILLO, 0.35f))
    }
    private fun drum(t: Double, what: Int, vol: Float = if (what == GameNote.PLATILLO) 0.35f else 0.7f) = GameNote(t, 0.1, what, vol, GameNote.Part.BATERIA)

    override fun cue(cue: GameCue, beat: Double): List<GameNote> {
        val h = chordAt(beat)
        fun fx(at: Double, len: Double, pitch: Int, vol: Float = 0.7f) = GameNote(beat + at, len, pitch, vol, GameNote.Part.EFECTO)
        return when (cue) {
            GameCue.ACIERTO -> listOf(fx(0.0, 0.12, h.up(2, HIGH), 0.5f), fx(0.12, 0.3, h.up(3, HIGH), 0.5f))
            GameCue.SALTO -> List(6) { k -> fx(k * 0.125, 0.14, h.up(k, HIGH - 12)) } + drum(beat, GameNote.CAJA, 0.4f)
            GameCue.GOLPE -> listOf(fx(0.0, 0.25, h.low + 19), fx(0.25, 0.4, h.low + 12), drum(beat, GameNote.BOMBO, 1f))
            GameCue.HUESO -> List(4) { k -> fx(k * 0.125, 0.12, h.up(3 - k, HIGH), 0.6f) }
            GameCue.VICTORIA -> List(6) { k -> fx(k * 0.25, 0.24, home.up(k, 72)) } + fx(1.5, 2.0, home.up(6, 72))
            GameCue.DERROTA -> List(4) { k -> fx(k * 0.5, if (k == 3) 1.5 else 0.45, h.up(3 - k, 60), 0.6f) }
        }
    }

    private companion object { val WAVE = intArrayOf(0, 1, 2, 1, 3, 2, 1, 2); const val HIGH = 84 }
}
