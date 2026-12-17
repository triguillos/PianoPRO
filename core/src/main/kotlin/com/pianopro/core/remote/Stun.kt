package com.pianopro.core.remote

import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.SocketTimeoutException
import java.nio.ByteBuffer
import kotlin.random.Random

/**
 * Pregunta mínima a un servidor STUN (RFC 5389): «¿con qué dirección y puerto me ves desde Internet?».
 * Con esa dirección los dos móviles pueden mandarse paquetes directamente, sin pasar por un servidor.
 */
object Stun {
    private const val MAGIC = 0x2112A442
    val SERVERS = listOf("stun.l.google.com" to 19302, "stun1.l.google.com" to 19302, "stun.cloudflare.com" to 3478)

    fun request(txId: ByteArray): ByteArray {
        require(txId.size == 12)
        return ByteBuffer.allocate(20).putShort(0x0001).putShort(0).putInt(MAGIC).put(txId).array()
    }

    /** Dirección pública que ve el servidor, o null si la respuesta no es para [txId] o no la trae. */
    fun parse(data: ByteArray, len: Int, txId: ByteArray): InetSocketAddress? = runCatching {
        val b = ByteBuffer.wrap(data, 0, len)
        if (b.short.toInt() != 0x0101) return null           // Binding Success Response
        val msgLen = b.short.toInt() and 0xFFFF
        if (b.int != MAGIC) return null
        val id = ByteArray(12).also { b.get(it) }
        if (!id.contentEquals(txId)) return null
        val end = 20 + msgLen
        var fallback: InetSocketAddress? = null
        while (b.position() + 4 <= end) {
            val type = b.short.toInt() and 0xFFFF
            val alen = b.short.toInt() and 0xFFFF
            val start = b.position()
            if (type == 0x0020 || type == 0x0001) {          // XOR-MAPPED-ADDRESS o MAPPED-ADDRESS
                b.get()
                val family = b.get().toInt()
                if (family == 0x01) {
                    var port = b.short.toInt() and 0xFFFF
                    val ip = ByteArray(4).also { b.get(it) }
                    if (type == 0x0020) {
                        port = port xor (MAGIC ushr 16)
                        val m = ByteBuffer.allocate(4).putInt(MAGIC).array()
                        for (i in 0..3) ip[i] = (ip[i].toInt() xor m[i].toInt()).toByte()
                    }
                    val addr = InetSocketAddress(InetAddress.getByAddress(ip), port)
                    if (type == 0x0020) return addr else fallback = addr
                }
            }
            b.position(start + ((alen + 3) and 3.inv()))
        }
        fallback
    }.getOrNull()

    /** Pregunta por [socket] (el mismo que se usará para tocar) a los servidores STUN hasta que uno responda. */
    fun publicAddress(socket: DatagramSocket, timeoutMs: Int = 800): InetSocketAddress? {
        val old = socket.soTimeout
        try {
            for ((host, port) in SERVERS) {
                val server = runCatching { InetSocketAddress(InetAddress.getByName(host), port) }.getOrNull() ?: continue
                repeat(2) {
                    val tx = Random.nextBytes(12)
                    val req = request(tx)
                    socket.send(DatagramPacket(req, req.size, server))
                    socket.soTimeout = timeoutMs
                    val buf = ByteArray(512)
                    val deadline = System.currentTimeMillis() + timeoutMs
                    while (System.currentTimeMillis() < deadline) {
                        val p = DatagramPacket(buf, buf.size)
                        try { socket.receive(p) } catch (_: SocketTimeoutException) { break }
                        parse(buf, p.length, tx)?.let { return it }
                    }
                }
            }
            return null
        } finally { socket.soTimeout = old }
    }
}
