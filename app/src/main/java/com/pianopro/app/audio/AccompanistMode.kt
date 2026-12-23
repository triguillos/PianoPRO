package com.pianopro.app.audio

import android.content.Context
import com.pianopro.app.debug.DebugLog
import com.pianopro.app.midi.MidiController
import com.pianopro.app.midi.MidiIn
import com.pianopro.core.accomp.AccOut
import com.pianopro.core.accomp.AccStatus
import com.pianopro.core.accomp.AccompSettings
import com.pianopro.core.accomp.AccompStyle
import com.pianopro.core.accomp.Accompanist
import com.pianopro.core.accomp.ChangeRate
import com.pianopro.core.accomp.HarmonySource
import com.pianopro.core.accomp.MusicalKey
import com.pianopro.core.audio.InstrumentCatalog
import com.pianopro.core.audio.InstrumentDef
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * Acompañador: mientras improvisas con la derecha, la app toca debajo un acompañamiento (ver core/accomp/Accompanist).
 * Tu melodía suena en el piano como siempre (Local On); el acompañamiento sale por el piano (MIDI) o por la app.
 */
class AccompanistMode(private val ctx: Context, private val synth: Synth, private val midi: MidiController, private val orchestra: OrchestraMode) {
    enum class Out { PIANO, APP }

    private val prefs = ctx.getSharedPreferences("ajustes", Context.MODE_PRIVATE)
    private val lock = Any()
    private val engine = Accompanist(loadSettings())

    private val _settings = MutableStateFlow(engine.settings)
    val settings: StateFlow<AccompSettings> = _settings
    private val _status = MutableStateFlow(AccStatus())
    val status: StateFlow<AccStatus> = _status
    private val _active = MutableStateFlow(false)
    val active: StateFlow<Boolean> = _active
    private val _held = MutableStateFlow<Set<Int>>(emptySet())
    /** Teclas que tocas tú y teclas que toca el acompañador (para iluminarlas). */
    val held: StateFlow<Set<Int>> = _held
    private val _accHeld = MutableStateFlow<Set<Int>>(emptySet())
    val accHeld: StateFlow<Set<Int>> = _accHeld

    private val _output = MutableStateFlow(runCatching { Out.valueOf(prefs.getString("acomp.salida", "PIANO")!!) }.getOrDefault(Out.PIANO))
    val output: StateFlow<Out> = _output
    private val _instrument = MutableStateFlow(InstrumentCatalog.byId(prefs.getString("acomp.instrumento", null)))
    /** Instrumento cuando suena por la app (null = el piano sencillo de la app). */
    val instrument: StateFlow<InstrumentDef?> = _instrument

    var volume: Float = prefs.getFloat("acomp.volumen", 0.75f)
        set(v) { field = v.coerceIn(0.1f, 1f); prefs.edit().putFloat("acomp.volumen", field).apply(); synth.accompVolume = field }

    @Volatile private var ticker: Thread? = null
    /** Salida con la que se encendió cada nota que suena ahora (para apagarla por el mismo sitio). */
    private val soundingOn = HashMap<Int, Out>()

    private fun now() = System.nanoTime() / 1e6

    private val listener: (MidiIn) -> Unit = { ev ->
        when (ev) {
            is MidiIn.NoteOn -> { _held.value = _held.value + ev.pitch; emit(synchronized(lock) { engine.noteOn(ev.pitch, ev.velocity, now()) }) }
            is MidiIn.NoteOff -> { _held.value = _held.value - ev.pitch; emit(synchronized(lock) { engine.noteOff(ev.pitch, now()) }) }
            is MidiIn.Control -> {}
        }
    }

    fun update(f: (AccompSettings) -> AccompSettings) {
        val s = f(_settings.value)
        synchronized(lock) { engine.settings = s }
        _settings.value = s
        saveSettings(s)
    }

    fun setOutput(scope: CoroutineScope, o: Out) {
        emit(synchronized(lock) { engine.stop(now()) })
        _output.value = o
        prefs.edit().putString("acomp.salida", o.name).apply()
        if (_active.value) prepareOutput(scope)
    }

    fun setInstrument(scope: CoroutineScope, d: InstrumentDef?) {
        _instrument.value = d
        prefs.edit().putString("acomp.instrumento", d?.id).apply()
        if (_active.value) prepareOutput(scope)
    }

    private fun prepareOutput(scope: CoroutineScope) {
        val d = _instrument.value
        if (_output.value == Out.APP) {
            synth.accompVolume = volume
            synth.liveMode = true
            if (d == null) synth.setAccompInstrument(null)
            else scope.launch(Dispatchers.IO) {
                runCatching { orchestra.load(d) }
                    .onSuccess { if (_instrument.value?.id == d.id) synth.setAccompInstrument(it) }
                    .onFailure { DebugLog.log("acompañador", "No se pudo cargar ${d.id}: $it") }
            }
        } else {
            synth.setAccompInstrument(null)
            synth.liveMode = false
        }
    }

    fun start(scope: CoroutineScope) {
        if (_active.value) return
        _active.value = true
        prepareOutput(scope)
        midi.addListener(listener)
        // Por si el modo orquesta dejó el piano en Local Off: tu melodía tiene que sonar en el piano
        midi.send(byteArrayOf(0xB0.toByte(), 122, 127))
        ticker = Thread({
            while (_active.value) {
                emit(synchronized(lock) { engine.tick(now()) })
                _status.value = engine.status
                runCatching { Thread.sleep(2) }
            }
        }, "PianoPRO-acompañador").apply { priority = Thread.MAX_PRIORITY; isDaemon = true; start() }
        DebugLog.log("acompañador", "Activado: ${_settings.value}")
    }

    fun stop() {
        if (!_active.value) return
        _active.value = false
        midi.removeListener(listener)
        emit(synchronized(lock) { engine.stop(now()) })
        allOff()
        if (_output.value == Out.APP) synth.liveMode = false
        _held.value = emptySet()
        DebugLog.log("acompañador", "Desactivado")
    }

    /** Olvida la tonalidad detectada y vuelve a esperar. */
    fun reset() { emit(synchronized(lock) { engine.reset(now()) }); _status.value = engine.status }

    private fun emit(outs: List<AccOut>) {
        if (outs.isEmpty()) return
        val o = _output.value
        val inst = _instrument.value
        synchronized(soundingOn) {
            for (e in outs) {
                if (e.on) {
                    val v = if (o == Out.PIANO) Math.round(e.velocity * volume).coerceIn(1, 127) else e.velocity
                    when {
                        o == Out.PIANO -> midi.noteOn(e.pitch, v)
                        inst == null -> synth.noteOn(e.pitch, v)
                        else -> synth.accompNoteOn(e.pitch, v)
                    }
                    soundingOn[e.pitch] = o
                } else {
                    when (soundingOn.remove(e.pitch) ?: o) {
                        Out.PIANO -> midi.noteOff(e.pitch)
                        Out.APP -> { synth.noteOff(e.pitch); synth.accompNoteOff(e.pitch) }
                    }
                }
            }
            _accHeld.value = soundingOn.keys.toSet()
        }
    }

    private fun allOff() {
        synchronized(soundingOn) {
            for ((p, o) in soundingOn) if (o == Out.PIANO) midi.noteOff(p) else { synth.noteOff(p); synth.accompNoteOff(p) }
            soundingOn.clear()
            _accHeld.value = emptySet()
        }
        synth.accompAllOff()
    }

    private fun loadSettings(): AccompSettings {
        val d = AccompSettings()
        return AccompSettings(
            style = runCatching { AccompStyle.valueOf(prefs.getString("acomp.estilo", d.style.name)!!) }.getOrDefault(d.style),
            beatsPerBar = prefs.getInt("acomp.compas", d.beatsPerBar),
            bpm = prefs.getFloat("acomp.bpm", d.bpm.toFloat()).toDouble(),
            followTempo = prefs.getBoolean("acomp.seguir", d.followTempo),
            source = runCatching { HarmonySource.valueOf(prefs.getString("acomp.armonia", d.source.name)!!) }.getOrDefault(d.source),
            fixedKey = MusicalKey(prefs.getInt("acomp.tonica", 0), prefs.getBoolean("acomp.menor", false)),
            changeRate = runCatching { ChangeRate.valueOf(prefs.getString("acomp.cambios", d.changeRate.name)!!) }.getOrDefault(d.changeRate),
            listenBars = prefs.getInt("acomp.escucha", 2),
        )
    }

    private fun saveSettings(s: AccompSettings) {
        prefs.edit()
            .putString("acomp.estilo", s.style.name).putInt("acomp.compas", s.beatsPerBar).putFloat("acomp.bpm", s.bpm.toFloat())
            .putBoolean("acomp.seguir", s.followTempo).putString("acomp.armonia", s.source.name)
            .putInt("acomp.tonica", s.fixedKey.tonic).putBoolean("acomp.menor", s.fixedKey.minor)
            .putString("acomp.cambios", s.changeRate.name).putInt("acomp.escucha", s.listenBars).apply()
    }

    companion object {
        /** Instrumentos que van bien para acompañar cuando suena por la app. */
        val ACCOMP_INSTRUMENTS = listOf("rhodes", "cuerdas", "guitarra-acero", "guitarra", "arpa", "organo", "hammond", "acordeon",
            "vibrafono", "marimba", "warmpad", "coro", "clave", "pizzicato", "dx7", "celesta")
    }
}
