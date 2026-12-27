package app.focusguard.phone.core

/**
 * The levels (2.6). Normal blocks without Accessibility, because Google Pay complains about it.
 * Strict uses Accessibility (the Screen guard) too. The lists below are shown in the app: keep them
 * true to what the code does.
 */
enum class GuardLevel(val label: String, val summary: String, val blocks: List<String>, val gaps: List<String>) {
    NORMAL("Normal", "No Accessibility, so payment apps have less to complain about.",
        listOf("Adult sites, in every app and browser",
            "Sites you add",
            "Sites with one of your words in their name",
            "Whole apps you choose",
            "YouTube or other sites at your scheduled times",
            "WhatsApp Status and Facebook Reels, when they open full screen in the app",
            "Uninstalling, while the uninstall lock is on"),
        listOf("YouTube Shorts and Instagram Reels",
            "Shorts and Reels in a browser",
            "Words you type or search",
            "Some Settings pages that switch this app off")),
    STRICT("Strict", "Everything in Normal, and more. Uses Accessibility: Google Pay and bank apps may complain or not open.",
        listOf("YouTube Shorts, and Instagram and Facebook Reels, in the app and in browsers",
            "WhatsApp Status",
            "Words in address bars and search boxes",
            "Settings pages that could switch this app off"),
        listOf("Pictures and videos inside other apps",
            "Safe Mode, unless owner mode is on"));

    /** Plain text for the screen. */
    fun text(): String = summary + "\n\n" + (if (this == NORMAL) "Blocks:\n" else "Adds:\n") +
        blocks.joinToString("\n") { "\u2713 $it" } + "\n\nDoesn't block:\n" + gaps.joinToString("\n") { "\u2715 $it" }
}

/** Going down from Strict to Normal during a lock. [hours] is his own setting. Internet time. */
data class LevelDrop(val startUtc: Long, val hours: Int)

enum class DropPhase { NONE, WAITING, NORMAL, OVER }

object Levels {
    enum class Rule {
        /** Down at once, for the set hours, then up again. */
        AT_ONCE,
        /** Ask, wait the set hours, then down. */
        AFTER_WAIT,
    }

    /** THE button's rule (his choice, 27 Dec 2026). The only place to change it. */
    val RULE: Rule = Rule.AT_ONCE

    const val DEFAULT_HOURS = 24
    const val MAX_HOURS = 168
    private const val HOUR = 3_600_000L

    /** Hours he typed: 1 to 168 (7 days), or null. */
    fun toHours(text: String): Int? = text.trim().toIntOrNull()?.takeIf { it in 1..MAX_HOURS }

    fun changesAt(d: LevelDrop): Long = d.startUtc + d.hours * HOUR

    fun phase(d: LevelDrop?, now: Long, rule: Rule): DropPhase = when {
        d == null -> DropPhase.NONE
        rule == Rule.AT_ONCE -> if (now < changesAt(d)) DropPhase.NORMAL else DropPhase.OVER
        else -> if (now < changesAt(d)) DropPhase.WAITING else DropPhase.NORMAL
    }
}
