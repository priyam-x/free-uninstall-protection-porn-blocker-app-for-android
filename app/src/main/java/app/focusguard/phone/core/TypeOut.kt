package app.focusguard.phone.core

/**
 * The typing challenge (2.6): 150 random characters, typed by hand, end the lock right away.
 * It works without internet, so there is always a way out. New text every time.
 */
object TypeOut {
    const val LINES = 10
    const val LINE_LENGTH = 15

    /** Only characters every phone keyboard has. No quotes: keyboards change them by themselves. */
    private const val UPPER = "ABCDEFGHIJKLMNOPQRSTUVWXYZ"
    private const val LOWER = "abcdefghijklmnopqrstuvwxyz"
    private const val DIGITS = "0123456789"
    private const val SIGNS = "@#$%&*+-=/()!?:;_"

    /** Ten lines of 15. Every line mixes capitals, small letters, digits and signs. */
    fun newText(rnd: java.util.Random = java.security.SecureRandom()): List<String> = List(LINES) {
        val kinds = listOf(UPPER, LOWER, DIGITS, SIGNS)
        val chars = kinds.map { it[rnd.nextInt(it.length)] }.toMutableList()
        while (chars.size < LINE_LENGTH) kinds[rnd.nextInt(kinds.size)].let { chars.add(it[rnd.nextInt(it.length)]) }
        chars.shuffle(rnd)
        chars.joinToString("")
    }

    /** 0 when [typed] is exactly [line]; else the place (from 1) of the first wrong or missing character. */
    fun firstWrong(line: String, typed: String): Int {
        if (typed == line) return 0
        for (i in line.indices) if (i >= typed.length || typed[i] != line[i]) return i + 1
        return line.length + 1      // something extra at the end
    }

    /** Typing adds one character at a time. More at once is a paste (or a suggested word). */
    fun isPaste(before: String, after: String): Boolean = after.length - before.length > 1
}
