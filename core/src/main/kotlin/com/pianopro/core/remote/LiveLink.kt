package com.pianopro.core.remote

import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.SocketException
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit

/** Camino de reserva por el servidor, para cuando no se puede abrir el camino directo (algunas redes móviles lo impiden). */
interface LiveRelay {
    fun send(packet: ByteArray)
    /** La conexión llama a esto cuando llega un paquete por el servidor. */
    fun setListener(onPacket: (ByteArray) -> Unit)
    fun close() {}
}

enum class LiveRoute { CONNECTING, DIRECT, RELAY }

/**
 * Una sesión de tocar a distancia con otra persona.
 *
 * 1. [prepare] abre un puerto y averigua con STUN la dirección pública. Devuelve las direcciones
 *    («candidatos») que hay que pasar al otro por el servidor.
 * 2. [connect] con los candidatos del otro: los dos se mandan «Hello» a la vez, lo que abre los routers,
 *    y en cuanto llega uno se usa ese camino directo. Mientras tanto (o si no se consigue) se usa [relay].
 * 3. [send] manda cada nota tocada; [onEvent] recibe las del otro.
 */
class LiveLink(
    private val session: Int,
    private val myId: Int,
    private val relay: LiveRelay?,
    private val clock: () -> Long = { System.currentTimeMillis() },
) {
    var onEvent: (LiveEvent) -> Unit = {}
    /** Notas del otro que hay que soltar porque se ha perdido la conexión o la sesión terminó. */
    var onRelease: (List<Triple<Int, Int, Int>>) -> Unit = {}
    var onState: (route: LiveRoute, rttMs: Int?) -> Unit = { _, _ -> }
    var onPeerLeft: () -> Unit = {}
    /** Metrónomo común: encendido, tempo, pulsos por compás y momento del primer pulso en el reloj de este móvil. */
    var onMetro: (on: Boolean, bpm: Int, beats: Int, startLocalMs: Long) -> Unit = { _, _, _, _ -> }

    val clockSync = ClockSync()
    @Volatile private var metroRev = 0

    @Volatile var route = LiveRoute.CONNECTING; private set
    @Volatile var rttMs: Int? = null; private set

    private var socket: DatagramSocket? = null
    @Volatile private var direct: InetSocketAddress? = null
    @Volatile private var candidates: List<InetSocketAddress> = emptyList()
    @Volatile private var lastHeardMs = 0L
    @Volatile private var closed = false
    private val sender = LiveSender(session)
    private val receiver = LiveReceiver()
    private val held = HeldNotes()
    private var timer: ScheduledExecutorService? = null
    private var reader: Thread? = null

    /** Abre el puerto y devuelve las direcciones por las que el otro puede llegar a este móvil ("ip:puerto"). */
    fun prepare(useStun: Boolean = true): List<String> {
        val s = DatagramSocket(0)
        socket = s
        val out = ArrayList<String>()
        if (useStun) runCatching { Stun.publicAddress(s) }.getOrNull()?.let { out += "${it.address.hostAddress}:${it.port}" }
        // Misma wifi: la dirección local también vale (y es más rápida)
        runCatching {
            NetworkInterface.getNetworkInterfaces().toList().filter { it.isUp && !it.isLoopback }
                .flatMap { it.inetAddresses.toList() }.filterIsInstance<Inet4Address>()
                .forEach { out += "${it.hostAddress}:${s.localPort}" }
        }
        return out.distinct()
    }

    fun connect(peerCandidates: List<String>) {
        val s = socket ?: DatagramSocket(0).also { socket = it }
        candidates = peerCandidates.mapNotNull { parseAddr(it) }
        relay?.setListener { handle(it, null) }
        lastHeardMs = clock()
        reader = Thread({ readLoop(s) }, "PianoPRO-live").apply { isDaemon = true; priority = Thread.MAX_PRIORITY; start() }
        val t = Executors.newSingleThreadScheduledExecutor { r -> Thread(r, "PianoPRO-live-timer").apply { isDaemon = true } }
        timer = t
        var tick = 0
        t.scheduleAtFixedRate({
            runCatching {
                tick++
                if (direct == null && tick <= 150) {                     // 15 s intentando el camino directo
                    val hello = LiveCodec.encode(LivePacket.Hello(session, myId))
                    candidates.forEach { sendUdp(hello, it) }
                    if (tick == 30 && relay != null) setRoute(LiveRoute.RELAY)
                }
                if (tick % 10 == 0 || (tick < 30 && tick % 3 == 0)) sendAny(LiveCodec.encode(LivePacket.Ping(session, clock())))
                if (clock() - lastHeardMs > 4000 && !held.isEmpty()) onRelease(held.releaseAll())
            }
        }, 0, 100, TimeUnit.MILLISECONDS)
    }

    /** Manda un mensaje MIDI tocado en este piano (nota, pedal…). */
    fun send(status: Int, d1: Int, d2: Int) {
        if (closed) return
        val p = LiveCodec.encode(sender.add(status, d1, d2, clock()))
        sendAny(p)
        // Si este paquete se pierde y no se toca nada más, la repetición lo cubre (las notas ya llegadas no se repiten)
        timer?.schedule({ sender.repeat()?.let { sendAny(LiveCodec.encode(it)) } }, 40, TimeUnit.MILLISECONDS)
    }

    /**
     * Enciende, cambia o apaga el metrónomo común. Empieza [leadMs] después (para que le dé tiempo a llegar al otro)
     * y suena a la vez en los dos móviles gracias al reloj común. También avisa a [onMetro] en este móvil.
     */
    fun setMetro(on: Boolean, bpm: Int, beats: Int, leadMs: Long = 700) {
        if (closed) return
        val start = clock() + leadMs
        val rev = synchronized(this) { metroRev += 1; metroRev }
        val bytes = LiveCodec.encode(LivePacket.Metro(session, rev, on, bpm, beats, start))
        sendAny(bytes)
        // Repetido por si se pierde (el número de cambio evita aplicarlo dos veces)
        timer?.schedule({ sendAny(bytes) }, 60, TimeUnit.MILLISECONDS)
        timer?.schedule({ sendAny(bytes) }, 250, TimeUnit.MILLISECONDS)
        onMetro(on, bpm, beats, start)
    }

    fun close() {
        if (closed) return
        runCatching { sendAny(LiveCodec.encode(LivePacket.Bye(session))) }
        closed = true
        timer?.shutdownNow()
        runCatching { socket?.close() }
        runCatching { relay?.close() }
        onRelease(held.releaseAll())
    }

    // ---------------------------------------------------------------- interno
    private fun readLoop(s: DatagramSocket) {
        val buf = ByteArray(1500)
        while (!closed) {
            val p = DatagramPacket(buf, buf.size)
            try { s.receive(p) } catch (_: SocketException) { break } catch (_: Exception) { continue }
            handle(buf.copyOf(p.length), p.socketAddress as? InetSocketAddress)
        }
    }

    private fun handle(bytes: ByteArray, from: InetSocketAddress?) {
        val p = LiveCodec.decode(bytes) ?: return
        if (p.session != session) return
        lastHeardMs = clock()
        when (p) {
            is LivePacket.Hello -> if (from != null && p.from != myId) {
                if (direct == null) {
                    direct = from
                    sendUdp(LiveCodec.encode(LivePacket.Hello(session, myId)), from)
                    setRoute(LiveRoute.DIRECT)
                }
            }
            is LivePacket.Midi -> receiver.accept(p).forEach { e -> held.track(e); onEvent(e) }
            is LivePacket.Ping -> reply(LiveCodec.encode(LivePacket.Clock(session, p.sentMs, clock())), from)
            is LivePacket.Pong -> { rttMs = (clock() - p.sentMs).toInt().coerceAtLeast(0); onState(route, rttMs) }
            is LivePacket.Clock -> {
                val now = clock()
                clockSync.sample(p.sentMs, p.peerMs, now)
                rttMs = (now - p.sentMs).toInt().coerceAtLeast(0); onState(route, rttMs)
            }
            is LivePacket.Metro -> if (p.rev > metroRev) {
                metroRev = p.rev
                onMetro(p.on, p.bpm, p.beats, clockSync.toLocal(p.startMs))
            }
            is LivePacket.Bye -> { onRelease(held.releaseAll()); onPeerLeft() }
        }
    }

    private fun reply(bytes: ByteArray, from: InetSocketAddress?) {
        if (from != null) sendUdp(bytes, from) else relay?.send(bytes)
    }

    private fun sendAny(bytes: ByteArray) {
        val d = direct
        if (d != null) sendUdp(bytes, d) else relay?.send(bytes)
    }

    private fun sendUdp(bytes: ByteArray, to: InetSocketAddress) {
        runCatching { socket?.send(DatagramPacket(bytes, bytes.size, to)) }
    }

    private fun setRoute(r: LiveRoute) {
        if (route == LiveRoute.DIRECT && r == LiveRoute.RELAY) return
        route = r; onState(r, rttMs)
    }

    companion object {
        fun parseAddr(s: String): InetSocketAddress? {
            val i = s.lastIndexOf(':'); if (i <= 0) return null
            val port = s.substring(i + 1).toIntOrNull() ?: return null
            return runCatching { InetSocketAddress(s.substring(0, i), port) }.getOrNull()
        }
    }
}
