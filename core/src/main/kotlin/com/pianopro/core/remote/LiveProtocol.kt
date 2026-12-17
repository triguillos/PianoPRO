package com.pianopro.core.remote

import java.nio.ByteBuffer

/**
 * Tocar a distancia: lo que se toca en un piano viaja al otro en paquetes pequeños.
 *
 * Cada nota (o pedal) es un [LiveEvent] numerado. Cada paquete lleva además los últimos eventos ya enviados,
 * así que si se pierde un paquete por el camino, el siguiente trae lo que faltaba (sin esperar a reenviarlo).
 * Los paquetes son los mismos vayan directos entre los dos móviles (UDP) o por el servidor.
 */
data class LiveEvent(val seq: Long, val timeMs: Long, val status: Int, val d1: Int, val d2: Int) {
    val isNoteOn get() = (status and 0xF0) == 0x90 && d2 > 0
    val isNoteOff get() = (status and 0xF0) == 0x80 || ((status and 0xF0) == 0x90 && d2 == 0)
    val isPedal get() = (status and 0xF0) == 0xB0 && d1 == 64
}

sealed class LivePacket {
    abstract val session: Int
    /** Notas. [events] van en orden de seq, los más antiguos son repetición de paquetes anteriores. */
    data class Midi(override val session: Int, val events: List<LiveEvent>) : LivePacket()
    /** Medir el retraso: el otro contesta con [Pong] y el mismo [sentMs]. */
    data class Ping(override val session: Int, val sentMs: Long) : LivePacket()
    data class Pong(override val session: Int, val sentMs: Long) : LivePacket()
    /** Abrir el camino directo entre los dos móviles (cada uno manda Hello al otro hasta que le llega uno). */
    data class Hello(override val session: Int, val from: Int) : LivePacket()
    data class Bye(override val session: Int) : LivePacket()
    /** Respuesta a [Ping] con la hora del que responde: sirve para medir el retraso y para tener un reloj común. */
    data class Clock(override val session: Int, val sentMs: Long, val peerMs: Long) : LivePacket()
    /**
     * Metrónomo común: [on], tempo, pulsos por compás y el momento del primer pulso en el reloj de quien lo manda.
     * [rev] crece con cada cambio, para que los paquetes repetidos o atrasados no deshagan uno más nuevo.
     */
    data class Metro(override val session: Int, val rev: Int, val on: Boolean, val bpm: Int, val beats: Int, val startMs: Long) : LivePacket()
}

object LiveCodec {
    private const val M1 = 'P'.code.toByte()
    private const val M2 = 'L'.code.toByte()
    private const val VERSION: Byte = 1
    const val MAX_EVENTS = 24

    fun encode(p: LivePacket): ByteArray {
        val b = ByteBuffer.allocate(16 + MAX_EVENTS * 9)
        b.put(M1).put(M2).put(VERSION)
        when (p) {
            is LivePacket.Midi -> {
                val evs = p.events.takeLast(MAX_EVENTS)
                b.put(1).putInt(p.session)
                b.put(evs.size.toByte())
                if (evs.isNotEmpty()) b.putInt(evs[0].seq.toInt())
                for (e in evs) {
                    b.putInt(e.timeMs.toInt())
                    b.put(e.status.toByte()).put(e.d1.toByte()).put(e.d2.toByte())
                }
            }
            is LivePacket.Ping -> b.put(2).putInt(p.session).putLong(p.sentMs)
            is LivePacket.Pong -> b.put(3).putInt(p.session).putLong(p.sentMs)
            is LivePacket.Hello -> b.put(4).putInt(p.session).putInt(p.from)
            is LivePacket.Bye -> b.put(5).putInt(p.session)
            is LivePacket.Clock -> b.put(6).putInt(p.session).putLong(p.sentMs).putLong(p.peerMs)
            is LivePacket.Metro -> b.put(7).putInt(p.session).putInt(p.rev).put(if (p.on) 1 else 0).putShort(p.bpm.toShort()).put(p.beats.toByte()).putLong(p.startMs)
        }
        return b.array().copyOf(b.position())
    }

    /** null si no es un paquete nuestro o viene roto. */
    fun decode(data: ByteArray, len: Int = data.size): LivePacket? = runCatching {
        val b = ByteBuffer.wrap(data, 0, len)
        if (b.get() != M1 || b.get() != M2 || b.get() != VERSION) return null
        val type = b.get().toInt()
        val session = b.getInt()
        when (type) {
            1 -> {
                val n = b.get().toInt() and 0xFF
                if (n > MAX_EVENTS) return null
                if (n == 0) return LivePacket.Midi(session, emptyList())
                val first = b.getInt().toLong() and 0xFFFFFFFFL
                val evs = (0 until n).map { i ->
                    val t = b.getInt().toLong() and 0xFFFFFFFFL
                    val st = b.get().toInt() and 0xFF
                    val d1 = b.get().toInt() and 0x7F
                    val d2 = b.get().toInt() and 0x7F
                    if (st < 0x80 || st >= 0xF0) return null
                    LiveEvent(first + i, t, st, d1, d2)
                }
                LivePacket.Midi(session, evs)
            }
            2 -> LivePacket.Ping(session, b.getLong())
            3 -> LivePacket.Pong(session, b.getLong())
            4 -> LivePacket.Hello(session, b.getInt())
            5 -> LivePacket.Bye(session)
            6 -> LivePacket.Clock(session, b.getLong(), b.getLong())
            7 -> LivePacket.Metro(session, b.getInt(), b.get().toInt() != 0, b.getShort().toInt(), b.get().toInt(), b.getLong())
            else -> null
        }
    }.getOrNull()
}

/**
 * Reloj común: diferencia entre el reloj del otro y el propio, medida con los Ping/Clock.
 * Se queda con la medida de menor ida y vuelta, que es la más fiable (el error es como mucho la mitad de esa ida y vuelta).
 */
class ClockSync {
    @Volatile var offsetMs: Long? = null; private set
    @Volatile var bestRttMs: Long = Long.MAX_VALUE; private set
    private var samples = 0

    /** [sentMs] y [recvMs] en el reloj propio; [peerMs] la hora del otro al responder. */
    @Synchronized
    fun sample(sentMs: Long, peerMs: Long, recvMs: Long) {
        val rtt = recvMs - sentMs
        if (rtt < 0) return
        samples++
        // Cada 30 medidas se relaja el mínimo, por si la red cambia (otra wifi, datos…)
        if (samples % 30 == 0) bestRttMs = bestRttMs * 3 / 2
        if (rtt <= bestRttMs) { bestRttMs = rtt; offsetMs = peerMs - (sentMs + rtt / 2) }
    }

    /** Pasa una hora del reloj del otro al propio. */
    fun toLocal(peerMs: Long): Long = peerMs - (offsetMs ?: 0L)
}

/** Lado que envía: numera los eventos y guarda los últimos para repetirlos en cada paquete. */
class LiveSender(private val session: Int, private val redundancy: Int = 8) {
    private var nextSeq = 1L
    private val recent = ArrayDeque<LiveEvent>()

    /** Añade un evento y devuelve el paquete a mandar (con los anteriores repetidos). */
    @Synchronized
    fun add(status: Int, d1: Int, d2: Int, nowMs: Long): LivePacket.Midi {
        val e = LiveEvent(nextSeq++, nowMs and 0xFFFFFFFFL, status and 0xFF, d1 and 0x7F, d2 and 0x7F)
        recent.addLast(e)
        while (recent.size > redundancy) recent.removeFirst()
        return LivePacket.Midi(session, recent.toList())
    }

    /** Paquete con lo último enviado, para repetirlo un poco después y cubrir la pérdida del último paquete. */
    @Synchronized
    fun repeat(): LivePacket.Midi? = if (recent.isEmpty()) null else LivePacket.Midi(session, recent.toList())
}

/** Lado que recibe: entrega cada evento una sola vez y en orden, aunque los paquetes lleguen repetidos o desordenados. */
class LiveReceiver {
    private var lastSeq = 0L
    var lost = 0L; private set

    @Synchronized
    fun accept(p: LivePacket.Midi): List<LiveEvent> {
        val fresh = p.events.filter { it.seq > lastSeq }
        if (fresh.isEmpty()) return emptyList()
        if (fresh.first().seq > lastSeq + 1 && lastSeq > 0) lost += fresh.first().seq - lastSeq - 1
        lastSeq = fresh.last().seq
        return fresh
    }

    @Synchronized
    fun reset() { lastSeq = 0; lost = 0 }
}

/**
 * Notas del otro que están sonando en este piano. Si se corta la conexión o se acaba la sesión,
 * [releaseAll] devuelve lo necesario para soltarlas (y el pedal), para que no se queden notas colgadas.
 */
class HeldNotes {
    private val held = HashSet<Int>()
    private var pedal = false

    @Synchronized
    fun track(e: LiveEvent) {
        when {
            e.isNoteOn -> held += e.d1
            e.isNoteOff -> held -= e.d1
            e.isPedal -> pedal = e.d2 >= 64
        }
    }

    /** Mensajes MIDI (status, d1, d2) para soltar todo. */
    @Synchronized
    fun releaseAll(): List<Triple<Int, Int, Int>> {
        val out = held.sorted().map { Triple(0x80, it, 0) }.toMutableList()
        if (pedal) out += Triple(0xB0, 64, 0)
        held.clear(); pedal = false
        return out
    }

    @Synchronized
    fun isEmpty() = held.isEmpty() && !pedal
}
