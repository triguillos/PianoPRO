package com.pianopro.app.audio

import com.pianopro.core.model.HandSelection
import com.pianopro.core.model.Score
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** Una canción de la playlist: su título y cómo cargar la partitura ORIGINAL (sin arreglos). */
class PlaylistSong(val id: String, val title: String, val load: suspend () -> Score)

data class PlaylistState(
    val running: Boolean = false,
    /** Posición en la lista de la canción que suena (o la siguiente, durante el descanso). */
    val index: Int = -1,
    val total: Int = 0,
    val title: String? = null,
    /** Segundos que faltan del descanso; null si está sonando una canción. */
    val restLeft: Int? = null,
    val error: String? = null,
    /** Id de la canción que suena (o la siguiente), para marcarla en la lista aunque el orden sea aleatorio. */
    val songId: String? = null,
    /** Vuelta de la playlist (1, 2, 3...) cuando la reproducción continua la vuelve a empezar. */
    val round: Int = 1,
    /** En pausa: la canción (o la cuenta atrás del descanso) está congelada. */
    val paused: Boolean = false,
)

/**
 * Modo playlist: toca las canciones una detrás de otra tal y como vienen en el MIDI/MusicXML
 * (velocidad normal, las dos manos, sin arreglos), con un descanso entre ellas.
 * Con el «Pianista virtuoso» cada canción se interpreta como lo haría un pianista (se lee al empezar cada una).
 */
class PlaylistMode(private val player: Player) {
    private val _state = MutableStateFlow(PlaylistState())
    val state: StateFlow<PlaylistState> = _state
    private var job: Job? = null
    private var songJob: Job? = null
    @Volatile private var skipRest = false
    @Volatile private var replay = false
    @Volatile private var paused = false
    private var gen = 0

    /**
     * [shuffle] = orden aleatorio (se baraja en cada vuelta); [loop] = continua: al terminar vuelve a empezar.
     * Se leen en cada vuelta, así que se pueden cambiar mientras suena.
     */
    fun start(scope: CoroutineScope, songs: List<PlaylistSong>, restSeconds: Int, shuffle: () -> Boolean = { false }, loop: () -> Boolean = { false }, virtuoso: () -> Boolean = { false }, output: () -> Output) {
        stop()
        paused = false
        if (songs.isEmpty()) return
        val myGen = ++gen
        job = scope.launch {
            try {
                var round = 1
                var lastId: String? = null
                while (true) {
                    var order = if (shuffle()) songs.shuffled() else songs
                    // Al barajar de nuevo, que no se repita seguida la última canción de la vuelta anterior
                    if (order.size > 1 && order.first().id == lastId) order = order.drop(1) + order.first()
                    var played = 0
                    for ((i, song) in order.withIndex()) {
                        if ((i > 0 || round > 1) && restSeconds > 0) {
                            skipRest = false
                            var left = restSeconds * 10
                            while (left > 0 && !skipRest) {
                                _state.value = PlaylistState(true, i, songs.size, song.title, (left + 9) / 10, null, song.id, round, paused)
                                delay(100)
                                if (!paused) left--
                            }
                        }
                        // Si se pausó justo entre dos canciones, se espera aquí a «Reanudar»
                        while (paused) { _state.value = PlaylistState(true, i, songs.size, song.title, null, null, song.id, round, true); delay(100) }
                        _state.value = PlaylistState(true, i, songs.size, song.title, null, null, song.id, round)
                        val score = runCatching { song.load() }.getOrElse {
                            if (it is kotlinx.coroutines.CancellationException) throw it
                            _state.value = _state.value.copy(error = "No se pudo cargar «${song.title}»")
                            null
                        } ?: continue
                        var vary = false
                        while (true) {
                            replay = false
                            val j = player.play(this, KEY, score, output(), 1.0, HandSelection.BOTH, virtuoso(), vary)
                            songJob = j
                            if (paused) player.paused = true
                            j.join()   // al terminar (o al pulsar «Siguiente») el reproductor suelta todas las notas
                            songJob = null
                            // «Reiniciar canción»: vuelve a empezar la misma con un sorteo nuevo de la interpretación
                            if (!replay) break
                            vary = true
                        }
                        played++
                        lastId = song.id
                    }
                    // Sin reproducción continua, o si ninguna canción se pudo cargar (para no dar vueltas en vacío), se termina.
                    if (!loop() || played == 0) break
                    round++
                }
            } finally {
                // La canción en curso es hija de este trabajo: al cancelarlo se para y suelta todas las notas
                if (gen == myGen) { songJob?.cancel(); songJob = null; player.stop(); _state.value = PlaylistState() }
            }
        }
    }

    /** Salta a la siguiente canción (o termina el descanso en curso). */
    fun next() {
        val s = songJob
        if (s != null) s.cancel() else skipRest = true
    }

    /** Vuelve a empezar la canción que suena, con otra interpretación (nuevo sorteo de estilo, pianista y matices). */
    fun restart() {
        val s = songJob ?: return
        replay = true
        if (paused) { paused = false; player.paused = false; _state.value = _state.value.copy(paused = false) }
        s.cancel()
    }

    /** Pausa / reanuda la playlist: congela la canción en el punto en que va (o la cuenta atrás del descanso). */
    fun togglePause() {
        if (job == null) return
        paused = !paused
        if (songJob != null) player.paused = paused
        _state.value = _state.value.copy(paused = paused)
    }

    fun stop() { paused = false; job?.cancel(); job = null; songJob?.cancel(); songJob = null }

    companion object { const val KEY = "playlist" }
}
