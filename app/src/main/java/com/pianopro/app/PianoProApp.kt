package com.pianopro.app

import android.app.Application
import com.pianopro.app.audio.Player
import com.pianopro.app.audio.Synth
import com.pianopro.app.data.AppStore
import com.pianopro.app.data.ScoreRepository
import com.pianopro.app.midi.MidiController
import com.pianopro.core.audio.OutputPath

/** Objetos compartidos por toda la app. */
class PianoProApp : Application() {
    lateinit var store: AppStore; private set
    lateinit var scores: ScoreRepository; private set
    lateinit var takes: com.pianopro.app.data.TakeStore; private set
    lateinit var midi: MidiController; private set
    lateinit var synth: Synth; private set
    lateinit var player: Player; private set
    lateinit var orchestra: com.pianopro.app.audio.OrchestraMode; private set
    lateinit var accompanist: com.pianopro.app.audio.AccompanistMode; private set
    /** Cuenta de Google y amigos (se crea al usarse: sin conexión la app arranca igual). */
    val social by lazy { com.pianopro.app.social.Social(this) }
    /** Modo profesor: alumnos, profesores y deberes. */
    private val classroomLazy = lazy { com.pianopro.app.social.Classroom(this, social) }
    val classroom by classroomLazy
    /** El modo profesor, si ya está en marcha (sin crearlo). */
    val classroomOrNull get() = if (classroomLazy.isInitialized()) classroom else null
    /** Tocar a distancia con un amigo (modo escucha y 4 manos). */
    private val liveLazy = lazy { com.pianopro.app.social.LiveSessions(this, social, midi, synth, player) }
    val live by liveLazy
    /** Tocando con un amigo ahora mismo (sin crear nada si aún no se ha usado). */
    val playingLive get() = liveLazy.isInitialized() && live.state.value != null

    override fun onCreate() {
        super.onCreate()
        // Guarda cualquier cierre inesperado para poder mostrarlo y copiarlo en el siguiente arranque
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            runCatching {
                val sw = java.io.StringWriter(); e.printStackTrace(java.io.PrintWriter(sw))
                java.io.File(filesDir, "crash.txt").writeText("PianoPRO ${packageManager.getPackageInfo(packageName, 0).versionName} · Android ${android.os.Build.VERSION.RELEASE} · ${android.os.Build.MODEL}\n" + sw.toString())
            }
            previous?.uncaughtException(t, e)
        }
        store = AppStore(this)
        com.pianopro.app.ui.Stars.init(this)
        com.pianopro.app.data.FingerLog.init(this) { store.currentUser?.name ?: "" }
        com.pianopro.app.data.PostponeLog.init(this, store)
        takes = com.pianopro.app.data.TakeStore(this, store).also { it.clean() }
        scores = ScoreRepository(this)
        midi = MidiController(this)
        // Frecuencia y ráfaga nativas de la salida de audio: con ellas el modo orquesta puede ir por la vía rápida (menos retraso)
        val am = getSystemService(AUDIO_SERVICE) as android.media.AudioManager
        // Si una salida va atascada en este aparato, se recuerda hasta la próxima actualización de Android (que puede arreglarlo)
        val audio = getSharedPreferences("audio", MODE_PRIVATE)
        synth = Synth(
            am.getProperty(android.media.AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE)?.toIntOrNull() ?: 48000,
            am.getProperty(android.media.AudioManager.PROPERTY_OUTPUT_FRAMES_PER_BUFFER)?.toIntOrNull() ?: 192,
            OutputPath.recall(audio.getString("vias_lentas", null), android.os.Build.FINGERPRINT),
            { audio.edit().putString("vias_lentas", OutputPath.note(it, android.os.Build.FINGERPRINT)).apply() },
        )
        com.pianopro.app.audio.PianoSamples.prepare(this, synth)
        player = Player(synth, midi)
        orchestra = com.pianopro.app.audio.OrchestraMode(this, synth, midi)
        accompanist = com.pianopro.app.audio.AccompanistMode(this, synth, midi, orchestra)
    }
}
