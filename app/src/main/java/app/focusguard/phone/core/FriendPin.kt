package app.focusguard.phone.core

import java.security.MessageDigest
import java.security.SecureRandom

/** The friend's PIN, stored only as a salted, slow hash ("salt:hash"). */
object FriendPin {
    private const val ROUNDS = 20_000

    fun valid(pin: String) = pin.length in 6..12 && pin.all { it in '0'..'9' }

    fun hash(pin: String): String? {
        if (!valid(pin)) return null
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        return hex(salt) + ":" + hex(digest(salt, pin))
    }

    fun check(pin: String, stored: String): Boolean {
        val parts = stored.split(':')
        if (parts.size != 2 || !valid(pin)) return false
        val salt = unhex(parts[0]) ?: return false
        return MessageDigest.isEqual(digest(salt, pin), unhex(parts[1]) ?: return false)
    }

    private fun digest(salt: ByteArray, pin: String): ByteArray {
        val md = MessageDigest.getInstance("SHA-256")
        var h = md.digest(salt + pin.toByteArray())
        repeat(ROUNDS) { h = md.digest(h + salt) }
        return h
    }

    private fun hex(b: ByteArray) = b.joinToString("") { "%02x".format(it) }
    private fun unhex(s: String): ByteArray? = try {
        if (s.length % 2 != 0) null else ByteArray(s.length / 2) { s.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
    } catch (e: Exception) { null }
}
