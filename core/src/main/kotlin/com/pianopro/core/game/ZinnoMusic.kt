package com.pianopro.core.game

/** Una nota de la música o los efectos de un juego. En la batería, [pitch] dice qué suena (ver [BOMBO], [CAJA] y [PLATILLO]). */
data class GameNote(val beat: Double, val beats: Double, val pitch: Int, val vol: Float, val part: Part) {
    enum class Part { BAJO, ARPEGIO, MELODIA, EFECTO, BATERIA }
    companion object { const val BOMBO = 0; const val CAJA = 1; const val PLATILLO = 2 }
}

/**
 * La música de una partida, compuesta para el juego. La armonía es la rueda de acordes de la pantalla: el bajo y el arpegio van siempre
 * con el acorde que se pide y la melodía usa sus notas, con alguna de paso de la tonalidad. Los efectos salen del acorde que suena en
 * ese momento, y el final es una cadencia. Así, el acorde del alumno, los efectos y la música encajan siempre.
 */
class ZinnoMusic(private val run: ZinnoRun) {
    private val level = run.level
    private val scale = listOf(0, 2, 4, 5, 7, 9, 11).map { (it + level.key) % 12 }.toSet()
    private val names = listOf("C", "?", "D", "?", "E", "F", "?", "G", "?", "A", "?", "B")
    private val home = GameChord.of(names[level.key])
    /** El acorde que pide volver a casa. */
    private val pull = GameChord.of(names[(level.key + 7) % 12] + "7")

    fun chordAt(beat: Double): GameChord = when {
        beat < ZinnoRun.INTRO -> run.throws.first().chord
        beat < run.end -> run.throws[((beat - ZinnoRun.INTRO + 1e-6) / run.beatsPerChord).toInt().coerceAtMost(run.throws.lastIndex)].chord
        beat < run.end + 2 -> pull
        else -> home
    }

    val notes: List<GameNote> = buildList {
        // Entrada: cuatro golpes y el arpegio del primer acorde, para saber dónde se está
        val first = run.throws.first().chord
        for (k in 0..3) { add(drum(k.toDouble(), GameNote.PLATILLO)); add(GameNote(k.toDouble(), 0.4, up(first, k, 72), 0.6f, GameNote.Part.ARPEGIO)) }
        add(GameNote(0.0, 3.5, low(first.bass), 0.7f, GameNote.Part.BAJO))
        val bars = ((run.end - ZinnoRun.INTRO) / 4).toInt()
        for (bar in 0 until bars) bar(ZinnoRun.INTRO + bar * 4.0, bar, bars)
        // Final: tensión y vuelta a casa
        val e = run.end
        for (k in 0..3) { add(GameNote(e + k * 0.5, 0.45, up(pull, k, 72), 0.7f, GameNote.Part.ARPEGIO)); add(drum(e + k * 0.5, GameNote.CAJA, 0.35f + k * 0.12f)) }
        add(GameNote(e, 1.8, low(pull.root), 0.8f, GameNote.Part.BAJO))
        for (b in 0..1) { val t = e + 2 + b * 4; bass(t, home); arpeggio(t, home); beatBox(t) }
    }.sortedBy { it.beat }

    private fun MutableList<GameNote>.bar(t: Double, bar: Int, bars: Int) {
        val c = chordAt(t)
        bass(t, c); arpeggio(t, c); beatBox(t)
        if (bar % 4 == 3) for (k in 0..3) add(drum(t + 3 + k * 0.25, GameNote.CAJA, 0.3f))
        // La melodía pregunta en un compás y descansa en el siguiente: deja sitio al acorde del alumno
        val shape = SHAPES[(bar / 2 + level.id) % SHAPES.size]
        if (bar % 2 == 0 || run.beatsPerChord == 4 && bar % 4 != 3) for ((at, len, step) in shape) add(GameNote(t + at, len * 0.92, tune(c, step), 0.75f, GameNote.Part.MELODIA))
        else add(GameNote(t, if (bar == bars - 1) 3.5 else 1.8, tune(c, 2), 0.6f, GameNote.Part.MELODIA))
    }
    private fun MutableList<GameNote>.bass(t: Double, c: GameChord) {
        // En una inversión manda la nota de detrás de la barra, y el salto va a la que da nombre al acorde
        val r = low(c.bass); val hop = if (c.inversion == 0) 7 else (c.root - c.bass + 12) % 12
        for ((at, up) in listOf(0.0 to 0, 1.5 to 0, 2.0 to hop, 3.0 to 12)) add(GameNote(t + at, if (at == 0.0) 1.3 else 0.8, r + up, 0.8f, GameNote.Part.BAJO))
    }
    private fun MutableList<GameNote>.arpeggio(t: Double, c: GameChord) { for (k in 0..7) add(GameNote(t + k * 0.5, 0.4, up(c, WAVE[k], 72), if (k % 2 == 0) 0.5f else 0.38f, GameNote.Part.ARPEGIO)) }
    private fun MutableList<GameNote>.beatBox(t: Double) {
        for (k in 0..3) { add(drum(t + k, if (k % 2 == 0) GameNote.BOMBO else GameNote.CAJA)); add(drum(t + k + 0.5, GameNote.PLATILLO)) }
    }
    private fun drum(t: Double, what: Int, vol: Float = if (what == GameNote.PLATILLO) 0.35f else 0.7f) = GameNote(t, 0.1, what, vol, GameNote.Part.BATERIA)

    /** Lo que suena por algo que pasa, siempre con notas del acorde de ese momento. */
    fun cue(cue: ZinnoCue, beat: Double): List<GameNote> {
        val c = chordAt(beat)
        fun fx(at: Double, len: Double, pitch: Int, vol: Float = 0.8f) = GameNote(beat + at, len, pitch, vol, GameNote.Part.EFECTO)
        return when (cue) {
            ZinnoCue.ACIERTO -> listOf(fx(0.0, 0.12, up(c, c.keys.size - 1, 84), 0.6f), fx(0.12, 0.3, up(c, c.keys.size, 84), 0.6f))
            ZinnoCue.SALTO -> List(c.keys.size + 1) { k -> fx(k * 0.125, 0.12, up(c, k, 72)) } + drum(beat, GameNote.CAJA, 0.4f)
            // Nada de sonidos feos: la quinta y la tónica, graves y cortas
            ZinnoCue.GOLPE -> listOf(fx(0.0, 0.22, low(c.root) + 19), fx(0.25, 0.4, low(c.root) + 12), drum(beat, GameNote.BOMBO, 1f))
            ZinnoCue.HUESO -> List(4) { k -> fx(k * 0.125, 0.12, up(c, k + 1, 84), 0.6f) }
            ZinnoCue.VICTORIA -> List(6) { k -> fx(k * 0.25, 0.24, up(home, k, 72)) } + fx(1.5, 2.0, up(home, 6, 72))
            ZinnoCue.DERROTA -> List(4) { k -> fx(k * 0.5, if (k == 3) 1.5 else 0.45, up(c, 3 - k, 60), 0.6f) }
        }
    }

    /** Nota número [k] del acorde subiendo desde [from]. */
    private fun up(c: GameChord, k: Int, from: Int): Int { val n = c.quality.steps.size; val r = from + (c.root - from % 12 + 12) % 12 - if ((c.root - from % 12 + 12) % 12 > 6) 12 else 0; return r + 12 * (k / n) + c.quality.steps[k % n] }
    private fun low(pc: Int) = if (pc >= 7) 24 + pc else 36 + pc
    /** Notas de la melodía: 0, 2, 4… son del acorde; las impares, la de paso de la tonalidad que queda entre dos. */
    private fun tune(c: GameChord, step: Int): Int {
        val a = up(c, step / 2, 72); if (step % 2 == 0) return a
        val b = up(c, step / 2 + 1, 72)
        return (a + 1 until b).firstOrNull { it % 12 in scale } ?: a
    }

    private companion object {
        val WAVE = intArrayOf(0, 1, 2, 3, 2, 1, 2, 1)
        /** Dibujos de la melodía: pulso, duración y nota. Las de paso van siempre en parte débil. */
        val SHAPES = listOf(
            listOf(Triple(0.0, 1.0, 4), Triple(1.0, 0.5, 2), Triple(1.5, 0.5, 3), Triple(2.0, 1.5, 4)),
            listOf(Triple(0.0, 0.5, 2), Triple(0.5, 0.5, 3), Triple(1.0, 1.0, 4), Triple(2.0, 0.5, 6), Triple(2.5, 1.0, 4)),
            listOf(Triple(0.0, 1.5, 6), Triple(1.5, 0.5, 5), Triple(2.0, 1.0, 4), Triple(3.0, 0.75, 2)),
            listOf(Triple(0.0, 0.5, 0), Triple(0.5, 0.5, 2), Triple(1.0, 0.5, 4), Triple(1.5, 1.0, 6), Triple(3.0, 0.75, 4)),
        )
    }
}
