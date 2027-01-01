package com.pianopro.core.game

/** La música de los juegos al compás. Cada medio compás lleva el acorde de la tonalidad que mejor le va a las notas que se tocan. [low] es la nota más grave de la mano. */
abstract class BeatMusic(private val run: BeatRun<*>, key: GameScale, low: Int) : GameScore {
    private val home = Harmony.home(key.tonic, key.minor); private val away = Harmony.away(key.tonic, key.minor); private val pull = Harmony.pull(key.tonic)

    /** Un acorde por medio compás, que las notas van deprisa. */
    private val halves: List<Harmony> = List(run.level.phrases * 4) { i ->
        val t = BeatRun.INTRO + i * 2.0
        val ns = run.beats.filter { it.at >= t - 1e-6 && it.at < t + 2 - 1e-6 }.flatMap { b -> b.rels.map { (low + it) % 12 } }
        // En el respiro, el acorde que pide seguir
        if (ns.isEmpty()) pull else listOf(home, pull, away).maxBy { h -> (if (ns.first() in h.notes) 3 else 0) + ns.count { it in h.notes } }
    }
    fun chordAt(beat: Double): Harmony = if (beat < BeatRun.INTRO || beat >= run.end) home else halves[((beat - BeatRun.INTRO + 1e-6) / 2).toInt().coerceAtMost(halves.lastIndex)]

    override val notes: List<GameNote> = buildList {
        for (i in 0..2) half(i * 2.0, if (i == 2) pull else home, i)
        // La cuenta de entrada: cuatro golpes antes de la primera nota
        for (k in 0..3) add(GameNote(BeatRun.INTRO - 4 + k, 0.2, GameNote.CAJA, 0.6f, GameNote.Part.BATERIA))
        for ((i, h) in halves.withIndex()) half(BeatRun.INTRO + i * 2.0, h, i)
        for (i in 0..4) half(run.end + i * 2, home, i)
    }.sortedBy { it.beat }

    /** Dos pulsos de acompañamiento. */
    protected abstract fun MutableList<GameNote>.half(t: Double, h: Harmony, i: Int)
    protected fun drum(t: Double, what: Int, vol: Float) = GameNote(t, 0.1, what, vol, GameNote.Part.BATERIA)

    override fun cue(cue: GameCue, beat: Double): List<GameNote> {
        val h = chordAt(beat)
        fun fx(at: Double, len: Double, pitch: Int, vol: Float = 0.6f) = GameNote(beat + at, len, pitch, vol, GameNote.Part.EFECTO)
        return when (cue) {
            GameCue.ACIERTO, GameCue.HUESO -> listOf(fx(0.0, 0.12, h.up(2, HIGH), 0.5f), fx(0.12, 0.3, h.up(3, HIGH), 0.5f))
            GameCue.SALTO -> List(4) { k -> fx(k * 0.125, 0.14, h.up(k, HIGH)) }
            GameCue.GOLPE -> listOf(fx(0.0, 0.2, h.low + 19), fx(0.2, 0.4, h.low + 12), drum(beat, GameNote.BOMBO, 1f))
            GameCue.VICTORIA -> List(6) { k -> fx(k * 0.25, 0.24, home.up(k, 72)) } + fx(1.5, 2.0, home.up(6, 72))
            GameCue.DERROTA -> List(4) { k -> fx(k * 0.5, if (k == 3) 1.5 else 0.45, h.up(3 - k, 60)) }
        }
    }
    companion object { const val HIGH = 84 }
}

/** La de «Corre, Hathor», compuesta para el juego: una polca ligera. */
class CorreMusic(run: CorreRun) : BeatMusic(run, run.place.key, run.place.right) {
    override fun MutableList<GameNote>.half(t: Double, h: Harmony, i: Int) {
        add(GameNote(t, 0.6, h.low, 0.8f, GameNote.Part.BAJO)); add(GameNote(t + 1, 0.6, h.low + (if (i % 2 == 0) 7 else 12), 0.7f, GameNote.Part.BAJO))
        for (k in 0..1) { add(GameNote(t + k + 0.5, 0.3, h.up(1, HIGH), 0.42f, GameNote.Part.ARPEGIO)); add(GameNote(t + k + 0.5, 0.3, h.up(2, HIGH), 0.42f, GameNote.Part.ARPEGIO)) }
        add(drum(t, GameNote.BOMBO, 0.7f)); add(drum(t + 1, GameNote.CAJA, 0.35f)); for (k in 0..1) add(drum(t + k + 0.5, GameNote.PLATILLO, 0.3f))
    }
}

/** La de «Rebota, Zinna», compuesta para el juego: una rumba tranquila, con el bajo que se adelanta. */
class RebotaMusic(run: RebotaRun) : BeatMusic(run, run.place.scale, run.place.scale.right) {
    override fun MutableList<GameNote>.half(t: Double, h: Harmony, i: Int) {
        add(GameNote(t, 1.3, h.low, 0.8f, GameNote.Part.BAJO)); add(GameNote(t + 1.5, 0.45, h.low + 7, 0.65f, GameNote.Part.BAJO))
        // Clave repartida entre dos medios compases
        for (k in if (i % 2 == 0) listOf(0.0, 0.75, 1.5) else listOf(0.5, 1.0)) { add(GameNote(t + k, 0.25, h.up(1, HIGH), 0.4f, GameNote.Part.ARPEGIO)); add(GameNote(t + k, 0.25, h.up(3, HIGH), 0.4f, GameNote.Part.ARPEGIO)) }
        add(drum(t, GameNote.BOMBO, 0.7f)); add(drum(t + 1, GameNote.CAJA, 0.3f)); for (k in 0..3) add(drum(t + k * 0.5, GameNote.PLATILLO, if (k % 2 == 1) 0.3f else 0.18f))
    }
}
