package com.pianopro.core

import com.pianopro.core.remote.*
import java.nio.ByteBuffer
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.*
import com.pianopro.core.remote.ClockSync

/** Tocar a distancia: paquetes, pérdidas, notas colgadas, STUN y dos conexiones reales por UDP en el mismo equipo. */
class LiveTest {
    @Test fun codecRoundTrip() {
        val s = LiveSender(77)
        s.add(0x90, 60, 100, 1000); s.add(0xB0, 64, 127, 1010)
        val p = s.add(0x80, 60, 0, 1020)
        val d = LiveCodec.decode(LiveCodec.encode(p)) as LivePacket.Midi
        assertEquals(p, d)
        assertEquals(LivePacket.Ping(5, 123456789L), LiveCodec.decode(LiveCodec.encode(LivePacket.Ping(5, 123456789L))))
        assertEquals(LivePacket.Hello(5, 9), LiveCodec.decode(LiveCodec.encode(LivePacket.Hello(5, 9))))
        assertNull(LiveCodec.decode(byteArrayOf(1, 2, 3)))
    }

    @Test fun receiverRecoversLostPacketsAndIgnoresDuplicates() {
        val s = LiveSender(1, redundancy = 8)
        val r = LiveReceiver()
        val p1 = s.add(0x90, 60, 90, 0)
        val p2 = s.add(0x80, 60, 0, 10)   // se pierde
        val p3 = s.add(0x90, 62, 90, 20)
        assertEquals(listOf(60), r.accept(p1).map { it.d1 })
        assertEquals(listOf(60, 62), r.accept(p3).map { it.d1 })   // trae el note off perdido
        assertTrue(r.accept(p2).isEmpty())                          // llega tarde: ya estaba
        assertTrue(r.accept(p3).isEmpty())
        assertEquals(0, r.lost)
    }

    @Test fun heldNotesReleased() {
        val h = HeldNotes()
        h.track(LiveEvent(1, 0, 0x90, 60, 80)); h.track(LiveEvent(2, 0, 0x90, 64, 80))
        h.track(LiveEvent(3, 0, 0x90, 60, 0)); h.track(LiveEvent(4, 0, 0xB0, 64, 127))
        assertEquals(listOf(Triple(0x80, 64, 0), Triple(0xB0, 64, 0)), h.releaseAll())
        assertTrue(h.isEmpty())
    }

    @Test fun stunParsesXorMappedAddress() {
        val tx = ByteArray(12) { it.toByte() }
        val magic = 0x2112A442
        val ip = byteArrayOf(83.toByte(), 45, 10, 200.toByte())
        val m = ByteBuffer.allocate(4).putInt(magic).array()
        val xip = ByteArray(4) { (ip[it].toInt() xor m[it].toInt()).toByte() }
        val resp = ByteBuffer.allocate(32).putShort(0x0101).putShort(12).putInt(magic).put(tx)
            .putShort(0x0020).putShort(8).put(0).put(1).putShort((54321 xor (magic ushr 16)).toShort()).put(xip).array()
        val a = Stun.parse(resp, resp.size, tx)!!
        assertEquals("83.45.10.200", a.address.hostAddress); assertEquals(54321, a.port)
        assertNull(Stun.parse(resp, resp.size, ByteArray(12)))
    }

    private fun local(c: List<String>) = c.map { "127.0.0.1:" + it.substringAfterLast(':') }.distinct()

    @Test fun twoLinksPlayToEachOtherDirectly() {
        val a = LiveLink(42, 1, null); val b = LiveLink(42, 2, null)
        val ca = local(a.prepare(useStun = false)); val cb = local(b.prepare(useStun = false))
        val gotB = CopyOnWriteArrayList<LiveEvent>()
        b.onEvent = { gotB += it }
        a.connect(cb); b.connect(ca)
        val t0 = System.currentTimeMillis()
        while ((a.route != LiveRoute.DIRECT || b.route != LiveRoute.DIRECT) && System.currentTimeMillis() - t0 < 3000) Thread.sleep(10)
        assertEquals(LiveRoute.DIRECT, a.route); assertEquals(LiveRoute.DIRECT, b.route)
        a.send(0x90, 60, 100); a.send(0x80, 60, 0); a.send(0x90, 67, 70)
        Thread.sleep(200)
        assertEquals(listOf(60, 60, 67), gotB.map { it.d1 })
        val released = CopyOnWriteArrayList<Triple<Int, Int, Int>>()
        b.onRelease = { released += it }
        a.close(); Thread.sleep(200)
        assertEquals(listOf(Triple(0x80, 67, 0)), released.toList())   // la nota que quedó pulsada se suelta
        b.close()
    }

    @Test fun relayFallbackWhenNoDirectPath() {
        class Pipe : LiveRelay {
            var other: Pipe? = null; var l: (ByteArray) -> Unit = {}
            override fun send(packet: ByteArray) { other?.l?.invoke(packet) }
            override fun setListener(onPacket: (ByteArray) -> Unit) { l = onPacket }
        }
        val pa = Pipe(); val pb = Pipe(); pa.other = pb; pb.other = pa
        val a = LiveLink(7, 1, pa); val b = LiveLink(7, 2, pb)
        a.prepare(false); b.prepare(false)
        val got = CopyOnWriteArrayList<Int>(); b.onEvent = { got += it.d1 }
        a.connect(listOf("127.0.0.1:1")); b.connect(listOf("127.0.0.1:1"))   // direcciones que no llevan a nada
        a.send(0x90, 72, 90); Thread.sleep(100)
        assertEquals(listOf(72), got.toList())
        a.close(); b.close()
    }
}

class LiveClockTest {
    @Test fun clockSyncKeepsBestSample() {
        val c = ClockSync()
        // El otro va 5000 ms adelantado. Medida mala (ida y vuelta 200 ms, asimétrica) y luego una buena (20 ms).
        c.sample(sentMs = 1000, peerMs = 6180, recvMs = 1200)
        c.sample(sentMs = 2000, peerMs = 7010, recvMs = 2020)
        kotlin.test.assertEquals(5000L, c.offsetMs)
        kotlin.test.assertEquals(10_000L, c.toLocal(15_000))
    }

    @Test fun metroArrivesInLocalClock() {
        val skew = 3_000L
        val a = com.pianopro.core.remote.LiveLink(9, 1, null)
        val b = com.pianopro.core.remote.LiveLink(9, 2, null, clock = { System.currentTimeMillis() + skew })
        val ca = a.prepare(false).map { "127.0.0.1:" + it.substringAfterLast(':') }.distinct()
        val cb = b.prepare(false).map { "127.0.0.1:" + it.substringAfterLast(':') }.distinct()
        var got: Long? = null; var gotBpm = 0
        b.onMetro = { on, bpm, _, start -> if (on) { got = start; gotBpm = bpm } }
        a.connect(cb); b.connect(ca)
        Thread.sleep(1500)   // pings para el reloj común
        var aStart = 0L
        a.onMetro = { _, _, _, s -> aStart = s }
        a.setMetro(true, 90, 4)
        Thread.sleep(300)
        kotlin.test.assertEquals(90, gotBpm)
        // El primer pulso es el mismo instante real en los dos: en el reloj de b, la hora de a + 3000
        kotlin.test.assertTrue(kotlin.math.abs(got!! - (aStart + skew)) < 15, "diferencia ${got!! - (aStart + skew)} ms")
        a.close(); b.close()
    }
}
