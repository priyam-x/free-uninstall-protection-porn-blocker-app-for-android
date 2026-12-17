package app.focusguard.phone

/** The last pages seen on screen (app / page name). Shown under "Test info" to check realme's page names. */
object Pages {
    private val list = ArrayDeque<String>()

    @Synchronized fun add(pkg: String?, cls: String?) {
        list.addFirst("${pkg ?: "?"} / ${cls ?: "?"}")
        while (list.size > 15) list.removeLast()
    }

    @Synchronized fun recent(): List<String> = list.toList()
}
