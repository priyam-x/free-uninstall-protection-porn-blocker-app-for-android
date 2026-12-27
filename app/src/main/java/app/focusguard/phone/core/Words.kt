package app.focusguard.phone.core

/** Blocked words, the same rules and lists as the PC app. Matches whole words only. */
object Words {
    /** Words he can't add: they're on almost every page. */
    val STOP = setOf("the", "and", "for", "you", "with", "www", "http", "https", "com", "org", "net", "html",
        "google", "search", "bing", "yahoo", "duckduckgo", "chrome", "google chrome", "edge", "microsoft",
        "microsoft edge", "firefox", "mozilla", "mozilla firefox", "brave", "opera", "vivaldi", "new tab",
        "tab", "page", "home", "personal")

    val STANDARD = listOf("porn", "porno", "pornos", "porns", "pornography", "pornographic", "pornstar",
        "pornstars", "pornhub", "xxx", "nsfw", "hentai", "xvideos", "xhamster", "xnxx", "redtube", "youporn",
        "youjizz", "spankbang", "brazzers", "onlyfans", "fansly", "nudes", "milf", "milfs", "chaturbate",
        "stripchat", "livejasmin", "bongacams", "camsoda", "rule34", "eporner", "tnaflix", "camgirl", "camgirls",
        "fapello", "hqporner", "porntrex", "txxx", "thumbzilla", "beeg", "tube8", "pornpics", "erome")

    /** Left out on purpose (everyday meanings): naked, stripper, hookup, nipple. */
    val STRICT_EXTRA = listOf("sex", "sexy", "nude", "nudity", "boobs", "tits", "pussy", "horny", "erotic",
        "erotica", "fetish", "bdsm", "striptease", "lingerie", "playboy", "motherless", "sexting", "anal",
        "blowjob", "handjob", "orgasm", "topless", "threesome", "cumshot", "camsex", "fap", "hot girls",
        "sexy girls", "webcam girls")

    private val WORD = Regex("^[a-z0-9]+( [a-z0-9]+)*$")

    fun toWord(text: String): String? {
        val w = text.trim().lowercase().replace(Regex("\\s+"), " ")
        if (w.length < 3 || w.length > 60 || !WORD.matches(w) || w in STOP) return null
        return w
    }

    class Parsed(val valid: List<String>, val invalid: List<String>)

    fun fromText(text: String): Parsed {
        val valid = LinkedHashSet<String>(); val invalid = ArrayList<String>()
        for (t in text.split(Regex("[\\r\\n,]+")).map { it.trim() }.filter { it.isNotEmpty() }) {
            val w = toWord(t); if (w == null) invalid.add(t) else valid.add(w)
        }
        return Parsed(valid.toList(), invalid)
    }

    fun forLevel(level: Level, own: List<String>): List<String> =
        LinkedHashSet(STANDARD + (if (level == Level.STRICT) STRICT_EXTRA else emptyList()) + own).toList()

    /** "Hot-Girls | Site" -> " hot girls site ", so "Sussex" never matches "sex". */
    fun key(text: String): String = " " + text.lowercase().replace(Regex("[^a-z0-9]+"), " ").trim() + " "

    /**
     * A blocked word in a website's name (2.6, Normal level): "best-casino.in" for "casino". Whole words
     * only, so "bestcasino.com" isn't found. The ending (.com, .in) doesn't count.
     */
    fun inSiteName(name: String, words: List<String>): String? =
        if (!name.contains('.')) null else find(name.substringBeforeLast('.'), words)

    fun find(text: String?, words: List<String>): String? {
        if (text.isNullOrEmpty()) return null
        val k = key(text)
        return words.firstOrNull { k.contains(" $it ") }
    }
}
