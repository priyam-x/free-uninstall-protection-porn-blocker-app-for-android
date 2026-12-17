package app.focusguard.phone.core

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Random

class PacketsTest {
    private val v4src = byteArrayOf(10, 111, 0, 2)
    private val v4dst = byteArrayOf(10, 111, 0, 1)
    private val v6src = ByteArray(16).also { it[0] = 0xfd.toByte(); it[15] = 2 }
    private val v6dst = ByteArray(16).also { it[0] = 0xfd.toByte(); it[15] = 1 }

    /** Sums 16-bit words with end-around carry. A correct block sums to 0xFFFF. */
    private fun sum(vararg parts: ByteArray): Int {
        var s = 0L
        for (p in parts) {
            var i = 0
            while (i + 1 < p.size) { s += ((p[i].toInt() and 0xFF) shl 8) or (p[i + 1].toInt() and 0xFF); i += 2 }
            if (i < p.size) s += (p[i].toInt() and 0xFF) shl 8
        }
        while (s shr 16 != 0L) s = (s and 0xFFFF) + (s shr 16)
        return s.toInt()
    }

    private fun udpPseudo(src: ByteArray, dst: ByteArray, udpLen: Int): ByteArray {
        val b = java.io.ByteArrayOutputStream()
        b.write(src); b.write(dst)
        if (src.size == 4) b.write(byteArrayOf(0, 17, (udpLen shr 8).toByte(), udpLen.toByte()))
        else b.write(byteArrayOf(0, 0, (udpLen shr 8).toByte(), udpLen.toByte(), 0, 0, 0, 17))
        return b.toByteArray()
    }

    @Test fun roundTripIpv4() {
        val payload = DnsTest.query("x.com", 1)
        val pkt = Packets.buildUdp(v4src, v4dst, 40000, 53, payload)
        assertEquals(20 + 8 + payload.size, pkt.size)
        assertEquals(0xFFFF, sum(pkt.copyOfRange(0, 20)))
        val udp = pkt.copyOfRange(20, pkt.size)
        assertEquals(0xFFFF, sum(udpPseudo(v4src, v4dst, udp.size), udp))
        val p = Packets.parseUdp(pkt, pkt.size)!!
        assertEquals(4, p.version); assertEquals(40000, p.srcPort); assertEquals(53, p.dstPort)
        assertArrayEquals(v4dst, p.dst); assertArrayEquals(payload, p.payload)
    }

    @Test fun roundTripIpv6() {
        val payload = byteArrayOf(1, 2, 3) // odd length
        val pkt = Packets.buildUdp(v6src, v6dst, 1234, 53, payload)
        assertEquals(40 + 8 + 3, pkt.size)
        val udp = pkt.copyOfRange(40, pkt.size)
        assertEquals(0xFFFF, sum(udpPseudo(v6src, v6dst, udp.size), udp))
        val p = Packets.parseUdp(pkt, pkt.size)!!
        assertEquals(6, p.version); assertArrayEquals(v6src, p.src); assertArrayEquals(payload, p.payload)
    }

    @Test fun replySwapsAddressesAndPorts() {
        val req = Packets.parseUdp(Packets.buildUdp(v4src, v4dst, 5000, 53, byteArrayOf(9)), 29)!!
        val rep = Packets.parseUdp(Packets.reply(req, byteArrayOf(7, 7)).let { it }, 30)!!
        assertArrayEquals(v4dst, rep.src); assertArrayEquals(v4src, rep.dst)
        assertEquals(53, rep.srcPort); assertEquals(5000, rep.dstPort)
        assertArrayEquals(byteArrayOf(7, 7), rep.payload)
    }

    @Test fun refusesNonUdpAndBrokenPackets() {
        val good = Packets.buildUdp(v4src, v4dst, 1, 53, byteArrayOf(1, 2))
        assertNull(Packets.parseUdp(good.copyOf().also { it[9] = 6 }, good.size))          // TCP
        assertNull(Packets.parseUdp(good, 25))                                              // cut short
        assertNull(Packets.parseUdp(good.copyOf().also { it[0] = 0x4F }, good.size))       // header too long
        assertNull(Packets.parseUdp(good.copyOf().also { it[6] = 0x20 }, good.size))       // fragment
        assertNull(Packets.parseUdp(good.copyOf().also { it[25] = 99 }, good.size))        // bad UDP length
        val v6 = Packets.buildUdp(v6src, v6dst, 1, 53, byteArrayOf(1))
        assertNull(Packets.parseUdp(v6.copyOf().also { it[6] = 0 }, v6.size))             // hop-by-hop header
        assertNull(Packets.parseUdp(ByteArray(0), 0))
        val r = Random(3)
        repeat(20000) {
            val b = ByteArray(r.nextInt(100)); r.nextBytes(b)
            if (b.isNotEmpty()) b[0] = (if (r.nextBoolean()) 0x45 else 0x60).toByte()
            Packets.parseUdp(b, b.size) // must not throw
        }
    }

    @Test fun readsDestinationOfAnyIpPacket() {
        val tcp = Packets.buildUdp(v4src, byteArrayOf(8, 8, 8, 8), 1, 443, byteArrayOf()).also { it[9] = 6 }
        assertArrayEquals(byteArrayOf(8, 8, 8, 8), Packets.destination(tcp, tcp.size))
        assertNull(Packets.destination(byteArrayOf(0x45), 1))
    }
}
