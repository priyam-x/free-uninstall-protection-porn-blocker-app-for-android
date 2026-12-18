package app.focusguard.phone.core

import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * 2.3: an unlock code from support (his choice: it ends the lock right away).
 * The app shows a random request code "123-456". Support types it into the private code maker
 * page, which gives HMAC-SHA256(secret, "unlock:123456") as 6 digits. One request, one code.
 * Honest limit: the secret is inside the app, so a skilled programmer could dig it out.
 */
object UnlockCode {
    fun newRequest(rnd: java.util.Random = java.security.SecureRandom()): String =
        "%06d".format(rnd.nextInt(1_000_000)).let { it.substring(0, 3) + "-" + it.substring(3) }

    private fun digits(s: String): String = s.filter { it.isDigit() }

    fun answer(secret: String, request: String): String? {
        val r = digits(request)
        if (secret.isEmpty() || r.length != 6) return null
        val mac = Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(secret.toByteArray(), "HmacSHA256")) }
        val h = mac.doFinal("unlock:$r".toByteArray())
        val n = ((h[0].toLong() and 0xff) shl 24 or ((h[1].toLong() and 0xff) shl 16) or
            ((h[2].toLong() and 0xff) shl 8) or (h[3].toLong() and 0xff)) % 1_000_000
        return "%06d".format(n).let { it.substring(0, 3) + "-" + it.substring(3) }
    }

    fun check(secret: String, request: String, typed: String): Boolean {
        val a = answer(secret, request) ?: return false
        return digits(typed) == digits(a)
    }
}
