package com.pianopro.app.midi

import com.pianopro.core.midi.PianoVolume
import android.content.Context
import android.content.pm.PackageManager
import android.media.midi.MidiDevice
import android.media.midi.MidiDeviceInfo
import android.media.midi.MidiInputPort
import android.media.midi.MidiManager
import android.media.midi.MidiOutputPort
import android.media.midi.MidiReceiver
import android.os.Build
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.concurrent.CopyOnWriteArrayList

/** Evento MIDI recibido del piano. [timeNanos] usa la base de System.nanoTime(). */
sealed class MidiIn {
    abstract val timeNanos: Long
    data class NoteOn(val pitch: Int, val velocity: Int, override val timeNanos: Long) : MidiIn()
    data class NoteOff(val pitch: Int, override val timeNanos: Long) : MidiIn()
    data class Control(val controller: Int, val value: Int, override val timeNanos: Long) : MidiIn()
}

data class MidiDeviceItem(val info: MidiDeviceInfo, val name: String)

/**
 * Conexión con un piano digital por USB (MIDI de clase estándar, como el Yamaha Arius YDP-145).
 * Recibe lo que se toca (para evaluar) y puede enviar notas al piano (para escuchar la pieza en él).
 */
class MidiController(private val ctx: Context) {
    private val manager: MidiManager? =
        if (ctx.packageManager.hasSystemFeature(PackageManager.FEATURE_MIDI)) ctx.getSystemService(Context.MIDI_SERVICE) as? MidiManager else null
    private val handler = Handler(Looper.getMainLooper())

    val supported: Boolean get() = manager != null

    private val _devices = MutableStateFlow<List<MidiDeviceItem>>(emptyList())
    val devices: StateFlow<List<MidiDeviceItem>> = _devices

    private val _connected = MutableStateFlow<String?>(null)
    /** Nombre del dispositivo conectado, o null. */
    val connected: StateFlow<String?> = _connected

    private val _canSend = MutableStateFlow(false)
    val canSend: StateFlow<Boolean> = _canSend

    private var device: MidiDevice? = null
    private var inputPort: MidiInputPort? = null
    private var outputPort: MidiOutputPort? = null
    private val listeners = CopyOnWriteArrayList<(MidiIn) -> Unit>()

    // Debe declararse ANTES del init: al arrancar con el piano ya enchufado, init → connect → disconnect usa «echo»
    // (en la 0.13.79/0.14.0 estaba debajo y la app se cerraba al abrirla con el piano conectado).
    /** Reconoce el eco de las notas que la app manda al piano sin perder las del alumno que coinciden con ellas. */
    private val echo = com.pianopro.core.midi.EchoFilter()
    private var echoMode = echo.mode

    /** Intentos de reconexión pendientes (se cancelan al conectar o al conectar a mano). */
    private var retryAttempt = 0
    private val retryRunnable = Runnable { ensureConnected("reintento $retryAttempt") }
    /** Se está abriendo un dispositivo ahora mismo (openDevice responde más tarde en [handler]). */
    private var opening = false
    /** El alumno eligió un dispositivo a mano: no se cambia solo por otro. */
    private var manualId: Int? = null

    private val callback = object : MidiManager.DeviceCallback() {
        override fun onDeviceAdded(info: MidiDeviceInfo) {
            com.pianopro.app.debug.DebugLog.log("midi", "aparece: ${describe(info)}")
            refresh()
            // Si estaba enganchado a algo que no es un piano USB (p. ej. un sinte virtual) y llega uno, se cambia a él
            val cur = device?.info
            if (cur == null || (manualId == null && score(info) > score(cur))) {
                retryAttempt = 0
                ensureConnected("dispositivo nuevo", prefer = info)
            }
        }
        override fun onDeviceRemoved(info: MidiDeviceInfo) {
            com.pianopro.app.debug.DebugLog.log("midi", "desaparece: ${describe(info)}")
            if (device?.info?.id == info.id) { disconnect(); manualId = null }
            refresh()
        }
    }

    init {
        // Un fallo al conectar el piano no debe impedir que la app arranque
        runCatching {
            manager?.let {
                @Suppress("DEPRECATION")
                it.registerDeviceCallback(callback, handler)
                ensureConnected("arranque")
            }
        }.onFailure { com.pianopro.app.debug.DebugLog.log("midi", "no se pudo conectar al arrancar: $it") }
    }

    fun addListener(l: (MidiIn) -> Unit) { listeners += l }
    fun removeListener(l: (MidiIn) -> Unit) { listeners -= l }

    /** Nota tocada en las teclas de la pantalla (tutor): llega a quien escucha el piano como si viniera de él. */
    fun inject(ev: MidiIn) { listeners.forEach { runCatching { it(ev) } } }

    fun refresh() {
        val m = manager ?: return
        val infos = runCatching { currentInfos(m) }.getOrElse {
            com.pianopro.app.debug.DebugLog.log("midi", "no se pudo leer la lista de dispositivos: $it"); emptyList()
        }
        _devices.value = infos.filter { it.inputPortCount > 0 || it.outputPortCount > 0 }
            .sortedByDescending { score(it) }
            .map { MidiDeviceItem(it, nameOf(it)) }
    }

    private fun currentInfos(m: MidiManager): Collection<MidiDeviceInfo> =
        if (Build.VERSION.SDK_INT >= 33) m.getDevicesForTransport(MidiManager.TRANSPORT_MIDI_BYTE_STREAM)
        else @Suppress("DEPRECATION") m.devices.toList()

    /**
     * Preferencia al elegir solo: primero un piano por USB que mande notas (puerto de salida), después Bluetooth,
     * y lo último los dispositivos virtuales de otras apps (sintes, puentes MIDI), que en algunas tablets salen
     * los primeros de la lista y antes se cogían en lugar del piano.
     */
    private fun score(info: MidiDeviceInfo): Int {
        var s = when (info.type) {
            MidiDeviceInfo.TYPE_USB -> 300
            MidiDeviceInfo.TYPE_BLUETOOTH -> 200
            else -> 0
        }
        if (info.outputPortCount > 0) s += 50
        if (info.inputPortCount > 0) s += 10
        return s
    }

    private fun describe(info: MidiDeviceInfo): String {
        val t = when (info.type) { MidiDeviceInfo.TYPE_USB -> "USB"; MidiDeviceInfo.TYPE_BLUETOOTH -> "Bluetooth"; else -> "virtual" }
        return "${nameOf(info)} ($t, id ${info.id}, entradas ${info.inputPortCount}, salidas ${info.outputPortCount})"
    }

    private fun nameOf(info: MidiDeviceInfo): String {
        val p = info.properties
        return p.getString(MidiDeviceInfo.PROPERTY_NAME)
            ?: listOfNotNull(p.getString(MidiDeviceInfo.PROPERTY_MANUFACTURER), p.getString(MidiDeviceInfo.PROPERTY_PRODUCT)).joinToString(" ").ifBlank { "Dispositivo MIDI" }
    }

    /**
     * Comprueba que la conexión sigue viva y, si no hay piano conectado, lo busca y lo abre. Se llama al arrancar,
     * cada vez que la app vuelve a primer plano y con «Buscar de nuevo». Si abrir falla (en algunas tablets el
     * sistema aún no ha soltado el USB de la vez anterior al abrir la app), prueba el siguiente y reintenta solo
     * unas cuantas veces, en vez de quedarse «no conectado» hasta desenchufar y enchufar el piano.
     */
    fun ensureConnected(reason: String = "comprobación", prefer: MidiDeviceInfo? = null) {
        val m = manager ?: return
        refresh()
        val ids = _devices.value.map { it.info.id }.toSet()
        val cur = device
        if (cur != null) {
            if (cur.info.id in ids) return            // sigue ahí: nada que hacer
            com.pianopro.app.debug.DebugLog.log("midi", "la conexión con ${nameOf(cur.info)} ya no es válida ($reason): se reabre")
            disconnect()
        }
        if (opening) return
        val candidates = buildList {
            prefer?.let { p -> _devices.value.firstOrNull { it.info.id == p.id }?.let { add(it.info) } ?: add(p) }
            _devices.value.forEach { if (none { x -> x.id == it.info.id }) add(it.info) }
        }
        if (candidates.isEmpty()) {
            if (retryAttempt > 0) scheduleRetry()
            return
        }
        com.pianopro.app.debug.DebugLog.log("midi", "buscando piano ($reason): " + candidates.joinToString { describe(it) })
        tryOpen(m, candidates, 0)
    }

    private fun tryOpen(m: MidiManager, list: List<MidiDeviceInfo>, i: Int) {
        if (i >= list.size) { opening = false; scheduleRetry(); return }
        opening = true
        open(m, list[i]) { ok -> if (ok) opening = false else tryOpen(m, list, i + 1) }
    }

    private fun scheduleRetry() {
        handler.removeCallbacks(retryRunnable)
        if (device != null || retryAttempt >= RETRY_DELAYS_MS.size) return
        val delay = RETRY_DELAYS_MS[retryAttempt++]
        handler.postDelayed(retryRunnable, delay)
    }

    /** Conectar a mano (botón «Conectar» de Ajustes). */
    fun connect(info: MidiDeviceInfo) {
        val m = manager ?: return
        manualId = info.id
        handler.removeCallbacks(retryRunnable); retryAttempt = 0
        disconnect()
        opening = true
        open(m, info) { opening = false }
    }

    private fun open(m: MidiManager, info: MidiDeviceInfo, done: (Boolean) -> Unit) {
        val ok = runCatching {
            m.openDevice(info, { dev ->
                if (dev == null) {
                    com.pianopro.app.debug.DebugLog.log("midi", "no se pudo abrir ${describe(info)}")
                    done(false); return@openDevice
                }
                val connectedOk = runCatching {
                    if (device != null) disconnect()
                    device = dev
                    // Puerto de SALIDA del dispositivo = lo que toca el alumno
                    info.ports.firstOrNull { it.type == MidiDeviceInfo.PortInfo.TYPE_OUTPUT }?.let { pi ->
                        outputPort = dev.openOutputPort(pi.portNumber)?.also { it.connect(receiver) }
                    }
                    // Puerto de ENTRADA del dispositivo = para hacer sonar el piano
                    info.ports.firstOrNull { it.type == MidiDeviceInfo.PortInfo.TYPE_INPUT }?.let { pi ->
                        inputPort = dev.openInputPort(pi.portNumber)
                    }
                    // Si el piano tiene salida pero no se pudo abrir, la conexión no sirve para evaluar: se reintenta
                    info.outputPortCount == 0 || outputPort != null
                }.getOrElse { com.pianopro.app.debug.DebugLog.log("midi", "error al abrir puertos: $it"); false }
                if (!connectedOk) {
                    com.pianopro.app.debug.DebugLog.log("midi", "puertos ocupados en ${describe(info)}")
                    disconnect(); done(false); return@openDevice
                }
                // Antes que el volumen: se le pregunta quién es, como hace la app de Yamaha (la respuesta queda en el registro)
                send(PianoVolume.IDENTITY_REQUEST); send(PianoVolume.YAMAHA_READ)
                _canSend.value = inputPort != null
                _connected.value = nameOf(info)
                handler.removeCallbacks(retryRunnable); retryAttempt = 0
                com.pianopro.app.debug.DebugLog.log("midi", "conectado: ${describe(info)}")
                done(true)
            }, handler)
        }.onFailure { com.pianopro.app.debug.DebugLog.log("midi", "openDevice falló: $it") }.isSuccess
        if (!ok) done(false)
    }

    fun disconnect() {
        runCatching { outputPort?.disconnect(receiver) }
        runCatching { outputPort?.close() }
        runCatching { inputPort?.close() }
        runCatching { device?.close() }
        outputPort = null; inputPort = null; device = null
        echo.reset(); echoMode = echo.mode
        _connected.value = null; _canSend.value = false
    }

    // ------------------------------------------------------------ envío
    fun send(bytes: ByteArray) { runCatching { inputPort?.send(bytes, 0, bytes.size) } }
    fun noteOn(pitch: Int, velocity: Int) = noteOnCh(0, pitch, velocity)
    fun noteOff(pitch: Int) = send(byteArrayOf(0x80.toByte(), pitch.toByte(), 0))
    /** Nota en un canal concreto (0-15). El canal 10 de MIDI (índice 9) es el de percusión. */
    fun noteOnCh(ch: Int, pitch: Int, velocity: Int) {
        val v = velocity.coerceIn(1, 127); com.pianopro.app.debug.DebugLog.log("manda", "$pitch $v")
        // Solo se aprende con el canal 1 (el de las teclas): el clic de percusión puede no volver aunque las notas sí.
        if ((ch and 15) == 0) echo.onSent(0, pitch, v, System.nanoTime())
        send(byteArrayOf((0x90 or (ch and 15)).toByte(), pitch.toByte(), v.toByte()))
    }
    fun noteOffCh(ch: Int, pitch: Int) = send(byteArrayOf((0x80 or (ch and 15)).toByte(), pitch.toByte(), 0))
    /**
     * Volumen del piano desde la app ([fraction]: 1 = el de fábrica, hasta 1.25). Se mandan dos órdenes:
     *  - la que usa Smart Pianist en los Yamaha (ARIUS, Clavinova): cambia lo que suena al tocar las teclas
     *    y también las notas que manda la app por el canal 1 (acompañamiento, clic «Notas agudas»);
     *  - el «Master Volume» universal, para otras marcas.
     * El botón físico del piano sigue mandando por encima.
     */
    fun masterVolume(fraction: Float) {
        val r = ArrayList<String>()
        // send() calla los errores: aquí se apuntan, para saber si la orden ha salido hacia el piano
        fun put(name: String, b: ByteArray) { r += name + "=" + runCatching { inputPort?.let { it.send(b, 0, b.size); "enviado" } ?: "sin puerto" }.getOrElse { it.toString() } }
        put("universal", PianoVolume.universal(fraction))
        put("Yamaha ${PianoVolume.yamahaValue(fraction)}", PianoVolume.yamahaKeyboard(fraction))
        com.pianopro.app.debug.DebugLog.log("midi", "volumen del piano ${Math.round(fraction * 100)} %: ${r.joinToString()}")
    }
    fun allNotesOff() {
        send(byteArrayOf(0xB0.toByte(), 64, 0))      // suelta el pedal
        send(byteArrayOf(0xB0.toByte(), 123, 0))     // all notes off
    }

    private val testRx by lazy { newReceiver() }
    fun testRaw(b: ByteArray) { if ((b[0].toInt() and 0xF0) == 0x90) com.pianopro.app.debug.DebugLog.log("toca", "${b[1]} ${b[2]}"); synchronized(testRx) { testRx.onSend(b, 0, b.size, System.nanoTime()) } }
    // ------------------------------------------------------------ recepción
    private val receiver = newReceiver()
    private fun newReceiver() = object : MidiReceiver() {
        private var running = 0
        private var pending = IntArray(2); private var count = 0
        private var sysex: StringBuilder? = null       // respuestas del piano (identidad, volumen…): solo para el registro
        override fun onSend(msg: ByteArray, offset: Int, length: Int, timestamp: Long) {
            for (i in offset until offset + length) {
                val b = msg[i].toInt() and 0xFF
                if (b >= 0xF8) continue                 // mensajes de tiempo real (clock, active sensing)
                if (b == 0xF0) sysex = StringBuilder("F0")
                else sysex?.let { s ->
                    if (b < 0x80 || b == 0xF7) { if (s.length < 200) s.append(" %02X".format(b)) }
                    if (b >= 0x80) { sysex = null; if (b == 0xF7) com.pianopro.app.debug.DebugLog.log("midi", "el piano responde: $s") }
                }
                if (b >= 0x80) { running = if (b < 0xF0) b else 0; count = 0; continue }
                if (running == 0) continue
                pending[count++] = b
                val need = when (running and 0xF0) { 0xC0, 0xD0 -> 1; else -> 2 }
                if (count == need) { dispatch(running, pending[0], pending[1], timestamp); count = 0 }
            }
        }
    }

    private fun dispatch(status: Int, d1: Int, d2: Int, ts: Long) {
        if ((status and 0xF0) == 0x90 && d2 > 0) {
            // Eco de una nota que acaba de mandar la app (misma tecla y canal, misma fuerza, enseguida): ver EchoFilter.
            // Si el piano no devuelve las notas, no se filtra nada; si las devuelve, solo dentro de su retraso medido.
            val now = System.nanoTime()
            val isEcho = (status and 15) == 0 && echo.isEcho(0, d1, d2, now)
            if (echo.mode != echoMode) {
                echoMode = echo.mode
                com.pianopro.app.debug.DebugLog.log("midi", "eco del piano: $echoMode (ventana ${echo.windowNs / 1_000_000} ms)")
            }
            if (isEcho) { com.pianopro.app.debug.DebugLog.log("midi", "eco descartado: tecla $d1 fuerza $d2"); return }
        }
        val ev = when (status and 0xF0) {
            0x90 -> if (d2 > 0) MidiIn.NoteOn(d1, d2, ts) else MidiIn.NoteOff(d1, ts)
            0x80 -> MidiIn.NoteOff(d1, ts)
            0xB0 -> MidiIn.Control(d1, d2, ts)
            else -> null
        } ?: return
        listeners.forEach { runCatching { it(ev) } }
    }

    private companion object {
        /** Esperas entre reintentos cuando el piano está enchufado pero no se deja abrir. */
        val RETRY_DELAYS_MS = longArrayOf(500, 1000, 2000, 3000, 5000, 8000)
    }
}
