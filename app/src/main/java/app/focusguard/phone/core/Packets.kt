package app.focusguard.phone.core

/** A UDP packet read from the tunnel. */
class UdpPacket(val version: Int, val src: ByteArray, val dst: ByteArray,
                val srcPort: Int, val dstPort: Int, val payload: ByteArray)

/** Reads and builds IPv4 / IPv6 UDP packets. Anything odd is refused, never thrown. */
object Packets {
    private fun u8(b: ByteArray, i: Int) = b[i].toInt() and 0xFF
    private fun u16(b: ByteArray, i: Int) = (u8(b, i) shl 8) or u8(b, i + 1)

    fun parseUdp(b: ByteArray, len: Int): UdpPacket? {
        if (len < 1 || len > b.size) return null
        val version = u8(b, 0) shr 4
        val src: ByteArray; val dst: ByteArray; val start: Int; val end: Int
        when (version) {
            4 -> {
                if (len < 20) return null
                val ihl = (u8(b, 0) and 0x0F) * 4
                val total = u16(b, 2)
                if (ihl < 20 || total < ihl + 8 || total > len) return null
                if (u8(b, 9) != 17) return null
                if (u16(b, 6) and 0x3FFF != 0) return null      // a fragment
                src = b.copyOfRange(12, 16); dst = b.copyOfRange(16, 20)
                start = ihl; end = total
            }
            6 -> {
                if (len < 48) return null
                if (u8(b, 6) != 17) return null                  // no extension headers
                val plen = u16(b, 4)
                if (plen < 8 || 40 + plen > len) return null
                src = b.copyOfRange(8, 24); dst = b.copyOfRange(24, 40)
                start = 40; end = 40 + plen
            }
            else -> return null
        }
        val udpLen = u16(b, start + 4)
        if (udpLen < 8 || start + udpLen > end) return null
        return UdpPacket(version, src, dst, u16(b, start), u16(b, start + 2),
            b.copyOfRange(start + 8, start + udpLen))
    }

    /** The destination address of any IPv4 / IPv6 packet, or null. */
    fun destination(b: ByteArray, len: Int): ByteArray? {
        if (len < 1 || len > b.size) return null
        return when (u8(b, 0) shr 4) {
            4 -> if (len >= 20) b.copyOfRange(16, 20) else null
            6 -> if (len >= 40) b.copyOfRange(24, 40) else null
            else -> null
        }
    }

    private fun sum(s0: Long, b: ByteArray, from: Int, to: Int): Long {
        var s = s0; var i = from
        while (i + 1 < to) { s += ((u8(b, i) shl 8) or u8(b, i + 1)).toLong(); i += 2 }
        if (i < to) s += (u8(b, i) shl 8).toLong()
        return s
    }

    private fun fold(s0: Long): Int {
        var s = s0
        while (s shr 16 != 0L) s = (s and 0xFFFF) + (s shr 16)
        return s.toInt().inv() and 0xFFFF
    }

    private fun put16(b: ByteArray, i: Int, v: Int) { b[i] = (v shr 8).toByte(); b[i + 1] = v.toByte() }

    fun buildUdp(src: ByteArray, dst: ByteArray, srcPort: Int, dstPort: Int, payload: ByteArray): ByteArray {
        val v4 = src.size == 4
        val ipLen = if (v4) 20 else 40
        val udpLen = 8 + payload.size
        val out = ByteArray(ipLen + udpLen)
        if (v4) {
            out[0] = 0x45; put16(out, 2, out.size); out[6] = 0x40; out[8] = 64; out[9] = 17
            System.arraycopy(src, 0, out, 12, 4); System.arraycopy(dst, 0, out, 16, 4)
            put16(out, 10, fold(sum(0, out, 0, 20)))
        } else {
            out[0] = 0x60; put16(out, 4, udpLen); out[6] = 17; out[7] = 64
            System.arraycopy(src, 0, out, 8, 16); System.arraycopy(dst, 0, out, 24, 16)
        }
        put16(out, ipLen, srcPort); put16(out, ipLen + 2, dstPort); put16(out, ipLen + 4, udpLen)
        System.arraycopy(payload, 0, out, ipLen + 8, payload.size)
        var s = sum(0, src, 0, src.size)
        s = sum(s, dst, 0, dst.size)
        s += 17L + udpLen
        s = sum(s, out, ipLen, out.size)
        var c = fold(s)
        if (c == 0) c = 0xFFFF
        put16(out, ipLen + 6, c)
        return out
    }

    /** The answer packet for a request: addresses and ports swapped. */
    fun reply(req: UdpPacket, payload: ByteArray): ByteArray =
        buildUdp(req.dst, req.src, req.dstPort, req.srcPort, payload)
}
