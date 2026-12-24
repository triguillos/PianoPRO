package com.pianopro.app.audio

import android.content.Context
import com.pianopro.app.debug.DebugLog
import com.pianopro.app.midi.MidiController
import com.pianopro.app.midi.MidiIn
import com.pianopro.core.audio.InstrumentCatalog
import com.pianopro.core.audio.InstrumentDef
import com.pianopro.core.audio.LoadedInstrument
import com.pianopro.core.audio.SampleBank
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * Modo orquesta: lo que se toca en el piano suena con el instrumento elegido por la app
 * (y sale por los altavoces del piano si este hace de tarjeta de sonido USB, como el YDP-145).
 * Mientras está activo, la app manda «Local Off» al piano para que no suene a la vez su sonido de piano.
 */
class OrchestraMode(private val ctx: Context, private val synth: Synth, private val midi: MidiController) {
    private val prefs = ctx.getSharedPreferences("ajustes", Context.MODE_PRIVATE)
    /** Últimos instrumentos cargados (máximo 6, para no llenar la memoria al ir probando muchos). */
    private val cache = object : java.util.LinkedHashMap<String, LoadedInstrument>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, LoadedInstrument>?) = size > 6
    }

    private val _selected = MutableStateFlow(InstrumentCatalog.byId(prefs.getString("orquesta.instrumento", null)) ?: InstrumentCatalog.byId("cuerdas") ?: InstrumentCatalog.all.first())
    val selected: StateFlow<InstrumentDef> = _selected
    private val _loading = MutableStateFlow(false)
    val loading: StateFlow<Boolean> = _loading
    private val _active = MutableStateFlow(false)
    val active: StateFlow<Boolean> = _active
    /** Teclas que suenan ahora (para iluminarlas en pantalla). */
    private val _held = MutableStateFlow<Set<Int>>(emptySet())
    val held: StateFlow<Set<Int>> = _held

    var localOff: Boolean = prefs.getBoolean("orquesta.localOff", true)
        set(v) { field = v; prefs.edit().putBoolean("orquesta.localOff", v).apply(); if (_active.value) sendLocal(!v) }
    /** Sensibilidad a la fuerza de pulsación: si está apagada, todas las notas suenan con la misma fuerza. */
    var velocitySensitive: Boolean = prefs.getBoolean("orquesta.sensible", true)
        set(v) { field = v; prefs.edit().putBoolean("orquesta.sensible", v).apply() }
    var octave: Int = prefs.getInt("orquesta.octava", 0)
        set(v) { field = v.coerceIn(-2, 2); prefs.edit().putInt("orquesta.octava", field).apply(); applyTranspose() }
    var width: Float = prefs.getFloat("orquesta.estereo", 0.75f)
        set(v) { field = v.coerceIn(0f, 1f); prefs.edit().putFloat("orquesta.estereo", field).apply(); synth.setStereoWidth(field) }
    var volume: Float = prefs.getFloat("orquesta.volumen", 0.8f)
        set(v) { field = v.coerceIn(0.1f, 1f); prefs.edit().putFloat("orquesta.volumen", field).apply(); synth.orchestraVolume = field }

    private val listener: (MidiIn) -> Unit = { ev ->
        when (ev) {
            is MidiIn.NoteOn -> { synth.orchestraNoteOn(ev.pitch, if (velocitySensitive) ev.velocity else FIXED_VELOCITY); _held.value = _held.value + ev.pitch }
            is MidiIn.NoteOff -> { synth.orchestraNoteOff(ev.pitch); _held.value = _held.value - ev.pitch }
            is MidiIn.Control -> if (ev.controller == 64) synth.orchestraPedal(ev.value >= 64)
        }
    }

    private fun applyTranspose() { synth.setTranspose(_selected.value.transpose + octave * 12) }

    /** Carga un instrumento (con caché); también lo usa el acompañador. */
    fun load(d: InstrumentDef): LoadedInstrument = synchronized(cache) { cache[d.id] } ?: loadUncached(d).also { synchronized(cache) { cache[d.id] = it } }

    private fun loadUncached(d: InstrumentDef): LoadedInstrument = run {
        val bank = d.file?.let { f ->
            val bytes = ctx.assets.open("orquesta/$f.psf").use { it.readBytes() }
            // Las muestras están en un banco común sin comprimir dentro del APK: se leen solo los trozos que usa el instrumento
            ctx.assets.openFd("orquesta/muestras.pcm").use { afd ->
                java.io.FileInputStream(afd.fileDescriptor).channel.use { ch ->
                    SampleBank.read(bytes) { off, len ->
                        val bb = java.nio.ByteBuffer.allocate(len * 2).order(java.nio.ByteOrder.LITTLE_ENDIAN)
                        val base = afd.startOffset + off.toLong() * 2
                        while (bb.hasRemaining()) { if (ch.read(bb, base + bb.position()) < 0) break }
                        bb.flip()
                        ShortArray(len).also { bb.asShortBuffer().get(it) }
                    }
                }
            }
        }
        LoadedInstrument(d, bank, d.patch)
    }

    fun select(scope: CoroutineScope, d: InstrumentDef) {
        _selected.value = d
        prefs.edit().putString("orquesta.instrumento", d.id).apply()
        DebugLog.log("orquesta", "Instrumento: ${d.id}")
        if (_active.value) loadAndSet(scope, d)
    }

    private fun loadAndSet(scope: CoroutineScope, d: InstrumentDef) {
        scope.launch(Dispatchers.IO) {
            _loading.value = true
            runCatching { load(d) }
                .onSuccess { if (_selected.value.id == d.id) { synth.setInstrument(it); applyTranspose() } }
                .onFailure { DebugLog.log("orquesta", "No se pudo cargar ${d.id}: $it") }
            _loading.value = false
        }
    }

    /** Entra en el modo (al abrir la pantalla o volver a la app). */
    fun start(scope: CoroutineScope) {
        if (_active.value) return
        _active.value = true
        synth.orchestraVolume = volume
        synth.setStereoWidth(width)
        synth.liveMode = true
        loadAndSet(scope, _selected.value)
        midi.addListener(listener)
        if (localOff) sendLocal(false)
        DebugLog.log("orquesta", "Activado con ${_selected.value.id}, Local ${if (localOff) "Off" else "On"}")
    }

    /** Sale del modo: el piano vuelve a sonar solo. */
    fun stop() {
        if (!_active.value) return
        _active.value = false
        midi.removeListener(listener)
        synth.setInstrument(null)
        synth.liveMode = false
        _held.value = emptySet()
        if (localOff) sendLocal(true)
        DebugLog.log("orquesta", "Desactivado")
    }

    /** Vuelve a mandar el estado de Local Control (p. ej. si el piano se ha conectado después). */
    fun resendLocal() { if (_active.value && localOff) sendLocal(false) }

    /** Local Control (CC 122): con Local Off las teclas no hacen sonar el piano, pero siguen mandando las notas. */
    private fun sendLocal(on: Boolean) {
        midi.send(byteArrayOf(0xB0.toByte(), 122, if (on) 127 else 0))
    }

    /** Para probar el instrumento sin piano: una pequeña frase. */
    fun demo(scope: CoroutineScope) {
        scope.launch(Dispatchers.Default) {
            val notes = listOf(60, 64, 67, 72, 67, 64)
            for (n in notes) { synth.orchestraNoteOn(n, 90); delay(220); synth.orchestraNoteOff(n) }
            listOf(60, 64, 67).forEach { synth.orchestraNoteOn(it, 85) }
            delay(1100)
            listOf(60, 64, 67).forEach { synth.orchestraNoteOff(it) }
        }
    }

    val latencyMs: Int get() = synth.latencyMs

    /** Cierra y vuelve a abrir la salida de audio y apaga las notas colgadas. */
    fun restartAudio(scope: CoroutineScope) {
        DebugLog.log("orquesta", "Reiniciar sonido (botón)")
        synth.forceNewOutput("botón Reiniciar sonido", standby = true)
        if (_active.value) loadAndSet(scope, _selected.value)
        if (localOff) sendLocal(false)
    }

    companion object { const val FIXED_VELOCITY = 100 }
}
