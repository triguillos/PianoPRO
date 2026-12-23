package com.pianopro.app.social

import android.util.Base64
import com.google.firebase.database.ChildEventListener
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.ValueEventListener
import com.pianopro.app.audio.Synth
import com.pianopro.app.midi.MidiController
import com.pianopro.app.midi.MidiIn
import com.pianopro.core.practice.MetroTurn
import com.pianopro.core.remote.LiveEvent
import com.pianopro.core.remote.LiveLink
import com.pianopro.core.remote.LiveRelay
import com.pianopro.core.remote.LiveRoute
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlin.math.absoluteValue

/** Estado de la sesión en directo, para la pantalla. */
data class LiveState(
    val friendName: String,
    val mode: LiveMode,
    val inviter: Boolean,
    /** waiting (esperando a que acepte), connecting, live, ended */
    val phase: String,
    val route: LiveRoute = LiveRoute.CONNECTING,
    /** Retraso aproximado de ida (la mitad del ida y vuelta), en ms. */
    val delayMs: Int? = null,
    val message: String? = null,
    val call: CallKind = CallKind.NONE,
    /** Metrónomo común (solo a 4 manos). */
    val metroOn: Boolean = false,
    val metroBpm: Int = 80,
    val metroBeats: Int = 4,
) {
    val sends get() = mode.sends(inviter)
    val receives get() = mode.receives(inviter)
}

/**
 * Une el piano de este móvil con el del amigo durante una sesión:
 * lo que se toca aquí se envía (si el modo lo pide) y lo que llega del otro suena en este piano
 * (o por el altavoz si no hay piano conectado). El piano propio sigue sonando como siempre.
 */
class LiveSessions(private val ctx: android.content.Context, private val social: Social, private val midi: MidiController, private val synth: Synth,
                   player: com.pianopro.app.audio.Player) {
    private val clicker = com.pianopro.app.audio.Clicker(synth, midi, player)
    @Volatile private var metroThread: Thread? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow<LiveState?>(null)
    val state: StateFlow<LiveState?> = _state

    private var link: LiveLink? = null
    private var sid: String? = null
    private var listeners = ArrayList<Pair<DatabaseReference, Any>>()
    private var localListener: ((MidiIn) -> Unit)? = null
    private val _call = MutableStateFlow<VideoCall?>(null)
    /** Videollamada en curso (null si la sesión es sin llamada). */
    val call: StateFlow<VideoCall?> = _call
    private var peer: String? = null
    /** Puerta del micro (solo con llamada): se cierra mientras suena el piano. */
    @Volatile private var gate: PianoGate? = null
    /** Solo el piano del otro: mientras suena, se baja el sonido de la llamada (por si su micro deja pasar su piano). */
    @Volatile private var remoteGate: PianoGate? = null
    private var gateListener: ((MidiIn) -> Unit)? = null

    /** Invitar a un amigo. */
    fun start(friend: Friend, mode: LiveMode, callKind: CallKind = CallKind.NONE) {
        end()
        _state.value = LiveState(friend.name, mode, inviter = true, phase = "waiting", call = callKind)
        scope.launch {
            runCatching {
                val id = social.invite(friend.uid, mode, callKind)
                sid = id
                watchSession(id, friend.uid, inviter = true, mode)
            }.onFailure { fail("No se pudo invitar: ${it.message}") }
        }
    }

    /** Aceptar una invitación recibida. */
    fun accept(inv: LiveInvite, withCall: Boolean = true) {
        end()
        _state.value = LiveState(inv.fromName, inv.mode, inviter = false, phase = "connecting", call = if (withCall) inv.call else CallKind.NONE)
        scope.launch {
            runCatching {
                social.dismissInvite(inv, accepted = true)
                sid = inv.session
                watchSession(inv.session, inv.fromUid, inviter = false, inv.mode)
                social.sessionRef(inv.session).updateChildren(mapOf("state" to "accepted", "call" to (if (withCall) inv.call.id else CallKind.NONE.id))).await()
            }.onFailure { fail("No se pudo conectar: ${it.message}") }
        }
    }

    fun end() {
        val id = sid
        synth.allOff()   // que no se quede ninguna nota ni el pedal del otro
        link?.let { l -> Thread { l.close() }.start() }; link = null   // fuera del hilo de la pantalla: cerrar la red puede tardar
        releaseCall()
        metroThread?.interrupt(); metroThread = null
        clicker.release(MetroTurn.Owner.SHARED)
        localListener?.let { midi.removeListener(it) }; localListener = null
        gateListener?.let { midi.removeListener(it) }; gateListener = null
        gate?.close(); gate = null
        remoteGate?.close(); remoteGate = null
        listeners.forEach { (r, l) -> when (l) { is ValueEventListener -> r.removeEventListener(l); is ChildEventListener -> r.removeEventListener(l) } }
        listeners.clear()
        sid = null
        if (id != null) {
            val ref = social.sessionRef(id)
            ref.child("state").setValue("ended")
            ref.child("relay").removeValue()
        }
        _state.value = null
    }

    /** Enciende, cambia o apaga el metrónomo común (suena a la vez en los dos móviles). */
    fun setMetro(on: Boolean, bpm: Int, beats: Int) {
        val l = link
        if (l == null) { runMetro(false, bpm, beats, 0); return }
        l.setMetro(on, bpm.coerceIn(30, 240), beats.coerceIn(1, 12))
    }

    /** Toca los clics en los instantes acordados: el primero en [startMs] (reloj de este móvil) y luego cada pulso. */
    private fun runMetro(on: Boolean, bpm: Int, beats: Int, startMs: Long) {
        metroThread?.interrupt(); metroThread = null
        _state.value = _state.value?.copy(metroOn = on, metroBpm = bpm, metroBeats = beats)
        if (!on) { clicker.release(MetroTurn.Owner.SHARED); return }
        clicker.take(MetroTurn.Owner.SHARED)
        clicker.toPiano = midi.canSend.value
        val period = 60000.0 / bpm
        metroThread = Thread({
            var n = 0L
            // Si llega tarde (el primer pulso ya pasó), se engancha al siguiente pulso del mismo compás común
            val now0 = System.currentTimeMillis()
            if (now0 > startMs) n = ((now0 - startMs) / period).toLong() + 1
            try {
                while (!Thread.currentThread().isInterrupted) {
                    val at = startMs + (n * period).toLong()
                    var wait = at - System.currentTimeMillis()
                    if (wait > 3) Thread.sleep(wait - 2)
                    while (System.currentTimeMillis() < at) Thread.onSpinWait()
                    // Suena (y guía el seguimiento del ensayo) si no lleva el pulso un ejercicio con su propio metrónomo
                    clicker.beat(MetroTurn.Owner.SHARED, n % beats == 0L, period, 0.25)
                    n++
                }
            } catch (_: InterruptedException) {}
        }, "PianoPRO-metronomo-comun").apply { isDaemon = true; priority = Thread.MAX_PRIORITY; start() }
    }

    /** Quita la llamada de la pantalla ya, y la libera un poco después en segundo plano (cuando los visores ya no la usan). */
    private fun releaseCall() {
        val c = _call.value ?: return
        _call.value = null
        c.closeLater()
    }

    /** Colgar la llamada y seguir tocando juntos. */
    fun hangUp() {
        _call.value?.hangUp()
        dropCall()
    }

    private fun dropCall() {
        releaseCall()
        gateListener?.let { midi.removeListener(it) }; gateListener = null
        gate?.close(); gate = null
        remoteGate?.close(); remoteGate = null
        _state.value = _state.value?.copy(call = CallKind.NONE)
    }

    fun dismiss() { if (_state.value?.phase == "ended") _state.value = null }

    // ------------------------------------------------------------------ interno
    private fun watchSession(id: String, peerUid: String, inviter: Boolean, mode: LiveMode) {
        val me = social.me.value ?: return
        val ref = social.sessionRef(id)
        val session = id.hashCode()
        val relay = FirebaseRelay(ref.child("relay"), me.uid, peerUid)
        val l = LiveLink(session, myId = (me.uid.hashCode().absoluteValue % 1_000_000) + if (inviter) 1 else 2, relay = relay)
        link = l
        // 1. Direcciones de este móvil para el camino directo
        val mine = runCatching { l.prepare() }.getOrDefault(emptyList())
        ref.child("cand").child(me.uid).setValue(mine)
        var connected = false
        // 2. Cuando el otro acepta y publica las suyas, se conecta
        val sessionListener = Social.value { s ->
            val st = s.child("state").getValue(String::class.java)
            when (st) {
                "declined" -> fail("${_state.value?.friendName} no puede ahora.")
                "ended" -> if (connected) fail("${_state.value?.friendName} ha terminado la sesión.")
            }
            val peerCand = s.child("cand").child(peerUid).children.mapNotNull { it.getValue(String::class.java) }
            if (!connected && st == "accepted" && s.child("cand").hasChild(peerUid)) {
                connected = true
                begin(l, peerCand, mode, inviter)
                startCall(ref, me.uid, peerUid, inviter, s.child("call").getValue(String::class.java))
            }
        }
        ref.addValueEventListener(sessionListener); listeners += ref to sessionListener
    }

    private fun begin(l: LiveLink, peerCand: List<String>, mode: LiveMode, inviter: Boolean) {
        _state.value = _state.value?.copy(phase = "live")
        l.onState = { route, rtt -> _state.value = _state.value?.copy(route = route, delayMs = rtt?.let { it / 2 }) }
        l.onPeerLeft = { fail("${_state.value?.friendName} ha terminado la sesión.") }
        l.onMetro = { on, bpm, beats, start -> runMetro(on, bpm, beats, start) }
        if (mode.receives(inviter)) {
            l.onEvent = { e -> play(e) }
            l.onRelease = { msgs -> msgs.forEach { (st, d1, d2) -> play(LiveEvent(0, 0, st, d1, d2)) } }
        }
        if (mode.sends(inviter)) {
            val ll: (MidiIn) -> Unit = { ev ->
                when (ev) {
                    is MidiIn.NoteOn -> l.send(0x90, ev.pitch, ev.velocity)
                    is MidiIn.NoteOff -> l.send(0x80, ev.pitch, 0)
                    is MidiIn.Control -> if (ev.controller == 64 || ev.controller == 66 || ev.controller == 67) l.send(0xB0, ev.controller, ev.value)
                }
            }
            localListener = ll; midi.addListener(ll)
        }
        l.connect(peerCand)
    }

    /** Videollamada: la hace solo si los dos la quieren (quien acepta puede entrar sin cámara ni micro). */
    private fun startCall(ref: DatabaseReference, me: String, peerUid: String, inviter: Boolean, requested: String?) {
        val mine = _state.value?.call ?: CallKind.NONE
        if (CallKind.of(requested) == CallKind.NONE || mine == CallKind.NONE) return
        val vc = VideoCall(ctx, ref, me, peerUid, caller = inviter)
        _call.value = vc
        // Lo que se toca en este piano también cierra el micro (aunque en este modo no se envíe)
        val g = PianoGate { open -> vc.setPianoSilent(open) }
        gate = g
        remoteGate = PianoGate(PianoGate.REMOTE_TAIL_MS, PianoGate.REMOTE_PEDAL_TAIL_MS) { open -> vc.setRemotePiano(!open) }
        vc.onPeerHangUp = { android.os.Handler(android.os.Looper.getMainLooper()).post { if (_call.value === vc) dropCall() } }
        val gl: (MidiIn) -> Unit = { ev ->
            when (ev) {
                is MidiIn.NoteOn -> g.noteOn(0, ev.pitch)
                is MidiIn.NoteOff -> g.noteOff(0, ev.pitch)
                is MidiIn.Control -> if (ev.controller == 64) g.pedal(0, ev.value >= 64)
            }
        }
        gateListener = gl; midi.addListener(gl)
        android.os.Handler(android.os.Looper.getMainLooper()).post { vc.start(withCamera = mine == CallKind.VIDEO && hasPermission(android.Manifest.permission.CAMERA)) }
    }

    private fun hasPermission(p: String) = androidx.core.content.ContextCompat.checkSelfPermission(ctx, p) == android.content.pm.PackageManager.PERMISSION_GRANTED

    /** Hace sonar en este piano una nota del otro (o por el altavoz si no hay piano). */
    private fun play(e: LiveEvent) {
        val piano = midi.connected.value != null && midi.canSend.value
        for (g in listOfNotNull(gate, remoteGate)) {
            when {
                e.isNoteOn -> g.noteOn(1, e.d1)
                e.isNoteOff -> g.noteOff(1, e.d1)
                e.isPedal -> g.pedal(1, e.d2 >= 64)
            }
        }
        when {
            e.isNoteOn -> if (piano) midi.noteOn(e.d1, e.d2) else synth.noteOn(e.d1, e.d2)
            e.isNoteOff -> if (piano) midi.noteOff(e.d1) else synth.noteOff(e.d1)
            (e.status and 0xF0) == 0xB0 -> if (piano) midi.send(byteArrayOf(0xB0.toByte(), e.d1.toByte(), e.d2.toByte())) else if (e.isPedal) synth.pedal(e.d2 >= 64)
        }
    }

    private fun fail(msg: String) {
        val s = _state.value ?: return
        if (s.phase == "ended") return
        val id = sid
        synth.allOff()   // que no se quede ninguna nota ni el pedal del otro
        link?.let { l -> Thread { l.close() }.start() }; link = null   // fuera del hilo de la pantalla: cerrar la red puede tardar
        releaseCall()
        metroThread?.interrupt(); metroThread = null
        clicker.release(MetroTurn.Owner.SHARED)
        localListener?.let { midi.removeListener(it) }; localListener = null
        gateListener?.let { midi.removeListener(it) }; gateListener = null
        gate?.close(); gate = null
        remoteGate?.close(); remoteGate = null
        listeners.forEach { (r, l) -> if (l is ValueEventListener) r.removeEventListener(l) else if (l is ChildEventListener) r.removeEventListener(l) }
        listeners.clear(); sid = null
        if (id != null) social.sessionRef(id).child("relay").removeValue()
        _state.value = s.copy(phase = "ended", message = msg)
    }
}

/** Camino de reserva: los mismos paquetes, en base64, por la base de datos de Firebase. */
private class FirebaseRelay(private val ref: DatabaseReference, private val me: String, private val peer: String) : LiveRelay {
    private var listener: ChildEventListener? = null
    override fun send(packet: ByteArray) { ref.child(me).push().setValue(Base64.encodeToString(packet, Base64.NO_WRAP)) }
    override fun setListener(onPacket: (ByteArray) -> Unit) {
        val l = object : ChildEventListener {
            override fun onChildAdded(s: DataSnapshot, prev: String?) {
                s.getValue(String::class.java)?.let { runCatching { onPacket(Base64.decode(it, Base64.DEFAULT)) } }
            }
            override fun onChildChanged(s: DataSnapshot, prev: String?) {}
            override fun onChildRemoved(s: DataSnapshot) {}
            override fun onChildMoved(s: DataSnapshot, prev: String?) {}
            override fun onCancelled(e: DatabaseError) {}
        }
        listener = l
        ref.child(peer).addChildEventListener(l)
    }
    override fun close() { listener?.let { ref.child(peer).removeEventListener(it) } }
}
