package app.focusguard.phone.core

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Random

class DnsTest {
    companion object {
        /** A plain query: id 0x1234, recursion desired, one question. */
        fun query(name: String, type: Int, id: Int = 0x1234): ByteArray {
            val out = java.io.ByteArrayOutputStream()
            out.write(byteArrayOf((id shr 8).toByte(), id.toByte(), 0x01, 0x00, 0, 1, 0, 0, 0, 0, 0, 0))
            for (label in name.split('.')) { out.write(label.length); out.write(label.toByteArray()) }
            out.write(0)
            out.write(byteArrayOf((type shr 8).toByte(), type.toByte(), 0, 1))
            return out.toByteArray()
        }
    }

    @Test fun parsesQuestion() {
        val q = Dns.parseQuery(query("WWW.Pornhub.com", Dns.TYPE_A))!!
        assertEquals(0x1234, q.id)
        assertEquals("www.pornhub.com", q.name)
        assertEquals(Dns.TYPE_A, q.type)
    }

    @Test fun refusesGarbage() {
        assertNull(Dns.parseQuery(ByteArray(0)))
        assertNull(Dns.parseQuery(ByteArray(11)))
        val answer = query("a.com", 1).also { it[2] = 0x81.toByte() } // QR bit = a reply
        assertNull(Dns.parseQuery(answer))
        val noQuestion = query("a.com", 1).also { it[5] = 0 }
        assertNull(Dns.parseQuery(noQuestion))
        val pointer = query("a.com", 1).also { it[12] = 0xC0.toByte() } // compressed name in a query
        assertNull(Dns.parseQuery(pointer))
        val cut = query("abc.com", 1).copyOf(15)
        assertNull(Dns.parseQuery(cut))
        val r = Random(7)
        repeat(5000) {
            val b = ByteArray(r.nextInt(80)); r.nextBytes(b)
            Dns.parseQuery(b) // must not throw
        }
    }

    @Test fun blockedAnswerForA() {
        val req = query("bad.com", Dns.TYPE_A)
        val q = Dns.parseQuery(req)!!
        val rep = Dns.blockedReply(req, q)
        assertEquals(0x12, rep[0].toInt() and 0xFF); assertEquals(0x34, rep[1].toInt() and 0xFF)
        assertEquals(0x81, rep[2].toInt() and 0xFF)     // reply + recursion desired
        assertEquals(0x80, rep[3].toInt() and 0xFF)     // recursion available, no error
        assertEquals(1, rep[7].toInt())                 // one answer
        val tail = rep.copyOfRange(q.questionEnd, rep.size)
        assertArrayEquals(byteArrayOf(0xC0.toByte(), 0x0C, 0, 1, 0, 1, 0, 0, 0, 60, 0, 4, 0, 0, 0, 0), tail)
    }

    @Test fun blockedAnswerForAaaa() {
        val req = query("bad.com", Dns.TYPE_AAAA)
        val q = Dns.parseQuery(req)!!
        val rep = Dns.blockedReply(req, q)
        assertEquals(q.questionEnd + 12 + 16, rep.size)
        assertEquals(1, rep[7].toInt())
        assertEquals(16, rep[q.questionEnd + 11].toInt())
    }

    @Test fun blockedAnswerForOtherTypesIsEmpty() {
        val req = query("bad.com", 65) // HTTPS record
        val q = Dns.parseQuery(req)!!
        val rep = Dns.blockedReply(req, q)
        assertEquals(q.questionEnd, rep.size)
        assertEquals(0, rep[7].toInt())
        assertEquals(0x80, rep[3].toInt() and 0xFF)
    }

    @Test fun servfailKeepsIdAndQuestion() {
        val req = query("a.com", 1)
        val q = Dns.parseQuery(req)!!
        val rep = Dns.servfail(req, q)
        assertNotNull(rep)
        assertEquals(q.questionEnd, rep.size)
        assertEquals(2, rep[3].toInt() and 0x0F)
        assertEquals(0x34, rep[1].toInt() and 0xFF)
    }
}
