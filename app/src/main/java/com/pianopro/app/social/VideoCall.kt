package com.pianopro.app.social

import android.content.Context
import android.media.AudioManager
import com.google.firebase.database.ChildEventListener
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.ValueEventListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.webrtc.AudioTrack
import org.webrtc.Camera2Enumerator
import org.webrtc.CameraVideoCapturer
import org.webrtc.DataChannel
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.EglBase
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.RtpTransceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.SurfaceTextureHelper
import org.webrtc.VideoSink
import org.webrtc.VideoSource
import org.webrtc.VideoTrack
import org.webrtc.audio.JavaAudioDeviceModule

/**
 * Videollamada (o solo voz) durante una sesión de Amigos, con WebRTC.
 * Las notas del piano siguen yendo por su propio camino (más rápido); esto es solo para veros y hablar.
 *
 * Señalización por la misma sesión de Firebase:
 *   sessions/{id}/call/offer, call/answer   descripción de la llamada (la oferta la hace quien invitó)
 *   sessions/{id}/call/ice/{uid}/{n}        caminos de red de cada uno
 */
class VideoCall(private val ctx: Context, private val ref: DatabaseReference, private val myUid: String, private val peerUid: String, private val caller: Boolean) {
    data class State(val connected: Boolean = false, val micOn: Boolean = true, val camOn: Boolean = true, val remoteVideo: Boolean = false, val error: String? = null,
                     /** Encuadre automático de la cara en tu vídeo. */
                     val autoFrame: Boolean = true,
                     /** Cortar el micro mientras suena el piano (para que por la llamada solo vaya la voz). */
                     val pianoGate: Boolean = true,
                     /** El micro está cortado ahora mismo porque suena el piano. */
                     val gated: Boolean = false,
                     /** Filtro de voz (red neuronal) en tu micro. */
                     val voiceFilter: Boolean = true,
                     /** Centrar la cara del otro en tu pantalla (además de lo que encuadre su móvil). */
                     val centerRemote: Boolean = true,
                     /** El sonido de la llamada está bajado porque suena el piano del otro. */
                     val remoteDucked: Boolean = false)

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state

    val egl: EglBase = EglBase.create()
    private var factory: PeerConnectionFactory? = null
    private var pc: PeerConnection? = null
    private var capturer: CameraVideoCapturer? = null
    private var helper: SurfaceTextureHelper? = null
    private var videoSource: VideoSource? = null
    var localVideo: VideoTrack? = null; private set
    private var localAudio: AudioTrack? = null
    @Volatile var remoteVideo: VideoTrack? = null; private set
    @Volatile private var remoteAudio: AudioTrack? = null
    /** El otro ha colgado la llamada (el piano sigue). */
    var onPeerHangUp: () -> Unit = {}
    private val listeners = ArrayList<Pair<DatabaseReference, Any>>()
    @Volatile var closed = false; private set
    private val framer = FaceFramer()
    private var remoteSet = false
    private val pendingIce = ArrayList<IceCandidate>()
    private val audio = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var oldMode = AudioManager.MODE_NORMAL
    private var oldSpeaker = false
    /** Se llama cuando cambia el vídeo del otro (para enganchar o soltar el visor). */
    var onRemoteVideo: (VideoTrack?) -> Unit = {}

    fun start(withCamera: Boolean) {
        if (closed) return
        runCatching { setup(withCamera) }.onFailure { _state.value = _state.value.copy(error = "No se pudo iniciar la llamada: ${it.message}") }
    }

    private fun setup(withCamera: Boolean) {
        initOnce(ctx)
        // Filtro de voz: la red se carga aparte para no frenar la pantalla; hasta que esté, la voz pasa tal cual
        VoiceFilter.newCall(); VoiceFilter.enabled = _state.value.voiceFilter
        Thread({ VoiceFilter.load(ctx) }, "PianoPRO-filtro-voz").start()
        val f = PeerConnectionFactory.builder()
            .apply { VoiceFilter.audioProcessingFactory()?.let { setAudioProcessingFactory(it) } }
            .setVideoEncoderFactory(DefaultVideoEncoderFactory(egl.eglBaseContext, true, true))
            .setVideoDecoderFactory(DefaultVideoDecoderFactory(egl.eglBaseContext))
            .setAudioDeviceModule(JavaAudioDeviceModule.builder(ctx)
                .setUseHardwareAcousticEchoCanceler(true).setUseHardwareNoiseSuppressor(true).createAudioDeviceModule())
            .createPeerConnectionFactory()
        factory = f
        // Voz por el altavoz, como una llamada en manos libres
        oldMode = audio.mode; @Suppress("DEPRECATION") run { oldSpeaker = audio.isSpeakerphoneOn }
        audio.mode = AudioManager.MODE_IN_COMMUNICATION
        @Suppress("DEPRECATION") run { audio.isSpeakerphoneOn = true }

        val ice = listOf(
            PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun.cloudflare.com:3478").createIceServer(),
        )
        val cfg = PeerConnection.RTCConfiguration(ice).apply { sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN }
        val p = f.createPeerConnection(cfg, observer) ?: error("WebRTC no disponible")
        pc = p

        // Voz limpia: cancelación de eco, supresión de ruido, control de volumen y filtro de graves (todo en el hilo de audio
        // de la llamada; no toca el camino de las notas MIDI ni el del metrónomo)
        val voice = MediaConstraints().apply {
            for (k in listOf("googEchoCancellation", "googEchoCancellation2", "googNoiseSuppression", "googNoiseSuppression2",
                    "googAutoGainControl", "googHighpassFilter", "googTypingNoiseDetection"))
                mandatory.add(MediaConstraints.KeyValuePair(k, "true"))
        }
        localAudio = f.createAudioTrack("voz", f.createAudioSource(voice)).also { p.addTrack(it, listOf("pianopro")) }
        if (withCamera) startCamera(f)?.let { p.addTrack(it, listOf("pianopro")) }
        else p.addTransceiver(org.webrtc.MediaStreamTrack.MediaType.MEDIA_TYPE_VIDEO, RtpTransceiver.RtpTransceiverInit(RtpTransceiver.RtpTransceiverDirection.RECV_ONLY))
        _state.value = _state.value.copy(camOn = localVideo != null)

        val call = ref.child("call")
        // El otro cuelga: se quita la llamada aquí también
        val byeL = Social.value { s ->
            val who = s.getValue(String::class.java) ?: return@value
            if (who != myUid && !closed) onPeerHangUp()
        }
        call.child("bye").addValueEventListener(byeL); listeners += call.child("bye") to byeL
        // Caminos de red del otro
        val iceL = object : ChildEventListener {
            override fun onChildAdded(s: DataSnapshot, prev: String?) {
                val c = IceCandidate(s.child("mid").getValue(String::class.java), (s.child("idx").getValue(Long::class.java) ?: 0L).toInt(),
                    s.child("sdp").getValue(String::class.java) ?: return)
                synchronized(pendingIce) { if (remoteSet) pc?.addIceCandidate(c) else pendingIce += c }
            }
            override fun onChildChanged(s: DataSnapshot, prev: String?) {}
            override fun onChildRemoved(s: DataSnapshot) {}
            override fun onChildMoved(s: DataSnapshot, prev: String?) {}
            override fun onCancelled(e: DatabaseError) {}
        }
        call.child("ice").child(peerUid).addChildEventListener(iceL); listeners += call.child("ice").child(peerUid) to iceL

        if (caller) {
            p.createOffer(sdp { offer ->
                p.setLocalDescription(onSet {}, offer)
                call.child("offer").setValue(offer.description)
            }, MediaConstraints())
            val ansL = Social.value { s ->
                val d = s.getValue(String::class.java) ?: return@value
                if (!remoteSet) setRemote(SessionDescription(SessionDescription.Type.ANSWER, d))
            }
            call.child("answer").addValueEventListener(ansL); listeners += call.child("answer") to ansL
        } else {
            val offL = Social.value { s ->
                val d = s.getValue(String::class.java) ?: return@value
                if (remoteSet) return@value
                setRemote(SessionDescription(SessionDescription.Type.OFFER, d)) {
                    p.createAnswer(sdp { ans ->
                        p.setLocalDescription(onSet {}, ans)
                        call.child("answer").setValue(ans.description)
                    }, MediaConstraints())
                }
            }
            call.child("offer").addValueEventListener(offL); listeners += call.child("offer") to offL
        }
    }

    private fun startCamera(f: PeerConnectionFactory): VideoTrack? {
        val en = Camera2Enumerator(ctx)
        val name = en.deviceNames.firstOrNull { en.isFrontFacing(it) } ?: en.deviceNames.firstOrNull() ?: return null
        val cap = en.createCapturer(name, null) ?: return null
        val h = SurfaceTextureHelper.create("PianoPRO-camara", egl.eglBaseContext)
        val src = f.createVideoSource(false)
        src.setVideoProcessor(framer)
        cap.initialize(h, ctx, src.capturerObserver)
        cap.startCapture(640, 480, 24)
        capturer = cap; helper = h; videoSource = src
        return f.createVideoTrack("camara", src).also { localVideo = it }
    }

    private fun setRemote(d: SessionDescription, then: () -> Unit = {}) {
        val p = pc ?: return
        p.setRemoteDescription(onSet {
            synchronized(pendingIce) { remoteSet = true; pendingIce.forEach { p.addIceCandidate(it) }; pendingIce.clear() }
            then()
        }, d)
    }

    fun setMic(on: Boolean) { _state.value = _state.value.copy(micOn = on); applyMic() }

    /** Lo llama la puerta del piano: false mientras suena el piano. */
    fun setPianoSilent(silent: Boolean) { _state.value = _state.value.copy(gated = !silent); applyMic() }

    fun setPianoGate(on: Boolean) { _state.value = _state.value.copy(pianoGate = on); applyMic(); applyRemoteVolume() }

    /** Lo llama la puerta del piano del otro: true mientras suena su piano (su voz se baja para no oír su piano repetido). */
    fun setRemotePiano(active: Boolean) { _state.value = _state.value.copy(remoteDucked = active); applyRemoteVolume() }

    private fun applyRemoteVolume() {
        val s = _state.value
        if (!closed) runCatching { remoteAudio?.setVolume(if (s.pianoGate && s.remoteDucked) 0.0 else 1.0) }
    }

    fun setVoiceFilter(on: Boolean) { VoiceFilter.enabled = on; _state.value = _state.value.copy(voiceFilter = on) }

    fun setCenterRemote(on: Boolean) { _state.value = _state.value.copy(centerRemote = on) }

    /** Colgar solo la llamada (el piano a distancia sigue): avisa al otro para que también se le quite. */
    fun hangUp() {
        runCatching { ref.child("call").child("bye").setValue(myUid) }
    }

    private fun applyMic() {
        val s = _state.value
        if (!closed) runCatching { localAudio?.setEnabled(s.micOn && !(s.pianoGate && s.gated)) }
    }

    fun setCamera(on: Boolean) {
        localVideo?.setEnabled(on)
        runCatching { if (on) capturer?.startCapture(640, 480, 24) else capturer?.stopCapture() }
        _state.value = _state.value.copy(camOn = on && localVideo != null)
    }

    fun switchCamera() { capturer?.switchCamera(null) }

    fun setAutoFrame(on: Boolean) { framer.enabled = on; _state.value = _state.value.copy(autoFrame = on) }

    /**
     * Terminar sin bloquear la pantalla: primero se desenganchan los visores (la pantalla deja de mostrar la llamada),
     * y medio segundo después se liberan cámara, conexión y vídeo en otro hilo. Liberarlo todo de golpe en el hilo
     * de la pantalla la dejaba congelada, y soltar el contexto de vídeo mientras un visor aún lo usaba cerraba la app.
     */
    fun closeLater() {
        onRemoteVideo = {}
        Thread({ runCatching { Thread.sleep(600) }; close() }, "PianoPRO-fin-llamada").start()
    }

    @Synchronized
    fun close() {
        if (closed) return
        closed = true
        listeners.forEach { (r, l) -> when (l) { is ValueEventListener -> r.removeEventListener(l); is ChildEventListener -> r.removeEventListener(l) } }
        listeners.clear()
        runCatching { capturer?.stopCapture() }
        runCatching { capturer?.dispose() }
        framer.close()
        runCatching { pc?.close() }
        runCatching { pc?.dispose() }
        runCatching { videoSource?.dispose() }
        runCatching { helper?.dispose() }
        runCatching { factory?.dispose() }
        runCatching { egl.release() }
        capturer = null; pc = null; factory = null; localVideo = null; remoteVideo = null; remoteAudio = null
        audio.mode = oldMode
        @Suppress("DEPRECATION") run { audio.isSpeakerphoneOn = oldSpeaker }
    }

    private val observer = object : PeerConnection.Observer {
        override fun onIceCandidate(c: IceCandidate) {
            ref.child("call").child("ice").child(myUid).push().setValue(mapOf("mid" to c.sdpMid, "idx" to c.sdpMLineIndex, "sdp" to c.sdp))
        }
        override fun onConnectionChange(s: PeerConnection.PeerConnectionState) {
            _state.value = _state.value.copy(connected = s == PeerConnection.PeerConnectionState.CONNECTED,
                error = if (s == PeerConnection.PeerConnectionState.FAILED) "La videollamada no ha podido conectar en esta red. El piano sigue funcionando." else null)
        }
        override fun onTrack(t: RtpTransceiver) {
            val track = t.receiver.track()
            if (track is VideoTrack) { remoteVideo = track; _state.value = _state.value.copy(remoteVideo = true); onRemoteVideo(track) }
            if (track is AudioTrack) { remoteAudio = track; applyRemoteVolume() }
        }
        override fun onSignalingChange(s: PeerConnection.SignalingState) {}
        override fun onIceConnectionChange(s: PeerConnection.IceConnectionState) {}
        override fun onIceConnectionReceivingChange(b: Boolean) {}
        override fun onIceGatheringChange(s: PeerConnection.IceGatheringState) {}
        override fun onIceCandidatesRemoved(c: Array<out IceCandidate>) {}
        override fun onAddStream(s: MediaStream) {}
        override fun onRemoveStream(s: MediaStream) {}
        override fun onDataChannel(d: DataChannel) {}
        override fun onRenegotiationNeeded() {}
        override fun onAddTrack(r: RtpReceiver, s: Array<out MediaStream>) {}
    }

    companion object {
        @Volatile private var initialized = false
        @Synchronized fun initOnce(ctx: Context) {
            if (initialized) return
            PeerConnectionFactory.initialize(PeerConnectionFactory.InitializationOptions.builder(ctx.applicationContext).createInitializationOptions())
            initialized = true
        }

        /** Para crear oferta o respuesta: recibe la descripción creada. */
        private fun sdp(onCreate: (SessionDescription) -> Unit) = object : SdpObserver {
            override fun onCreateSuccess(d: SessionDescription) = onCreate(d)
            override fun onSetSuccess() {}
            override fun onCreateFailure(e: String?) {}
            override fun onSetFailure(e: String?) {}
        }
        /** Para fijar una descripción: avisa cuando ya está puesta. */
        private fun onSet(done: () -> Unit) = object : SdpObserver {
            override fun onCreateSuccess(d: SessionDescription) {}
            override fun onSetSuccess() = done()
            override fun onCreateFailure(e: String?) {}
            override fun onSetFailure(e: String?) {}
        }
    }

    /** Para enganchar un visor sin preocuparse de si el vídeo ya ha llegado. */
    fun attachRemote(sink: VideoSink) { if (!closed) runCatching { remoteVideo?.addSink(sink) } }
    fun detachRemote(sink: VideoSink) { if (!closed) runCatching { remoteVideo?.removeSink(sink) } }
}
