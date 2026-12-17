package app.focusguard.phone.core

/** One DNS question read from a query. questionEnd is where the question ends in the bytes. */
class DnsQuery(val id: Int, val name: String, val type: Int, val questionEnd: Int)

/** Reads DNS queries and builds the small answers the filter needs. */
object Dns {
    const val TYPE_A = 1
    const val TYPE_AAAA = 28
    private const val TTL = 60

    private fun u8(b: ByteArray, i: Int) = b[i].toInt() and 0xFF
    private fun u16(b: ByteArray, i: Int) = (u8(b, i) shl 8) or u8(b, i + 1)

    /** Returns the question, or null for anything that is not one plain standard query. */
    fun parseQuery(b: ByteArray): DnsQuery? {
        if (b.size < 17) return null
        if (u8(b, 2) and 0xF8 != 0) return null          // a reply, or not a standard query
        if (u16(b, 4) != 1) return null                    // exactly one question
        var i = 12
        val sb = StringBuilder()
        while (true) {
            if (i >= b.size) return null
            val len = u8(b, i)
            if (len == 0) { i++; break }
            if (len > 63) return null                       // pointers are not used in queries
            if (i + 1 + len > b.size) return null
            if (sb.isNotEmpty()) sb.append('.')
            for (k in 1..len) sb.append((b[i + k].toInt() and 0xFF).toChar().lowercaseChar())
            if (sb.length > 253) return null
            i += 1 + len
        }
        if (i + 4 > b.size) return null
        return DnsQuery(u16(b, 0), sb.toString(), u16(b, i), i + 4)
    }

    private fun header(req: ByteArray, q: DnsQuery, rcode: Int, answers: Int): ByteArray {
        val out = req.copyOf(q.questionEnd)
        out[2] = (0x80 or (u8(req, 2) and 0x01)).toByte()   // reply, keep "recursion desired"
        out[3] = (0x80 or rcode).toByte()                   // recursion available
        out[6] = 0; out[7] = answers.toByte()
        for (k in 8..11) out[k] = 0
        return out
    }

    /** A=0.0.0.0, AAAA=::, every other type gets an empty answer. */
    fun blockedReply(req: ByteArray, q: DnsQuery): ByteArray {
        val size = when (q.type) { TYPE_A -> 4; TYPE_AAAA -> 16; else -> 0 }
        if (size == 0) return header(req, q, 0, 0)
        val head = header(req, q, 0, 1)
        val rr = ByteArray(12 + size)
        rr[0] = 0xC0.toByte(); rr[1] = 0x0C                  // name = the question's name
        rr[3] = q.type.toByte(); rr[5] = 1                   // type, class IN
        rr[9] = TTL.toByte(); rr[11] = size.toByte()
        return head + rr
    }

    /** "Server failure", used when no upstream answered. */
    fun servfail(req: ByteArray, q: DnsQuery): ByteArray = header(req, q, 2, 0)
}
