package app.kestrel.core.home

import app.kestrel.core.url.UrlParts

/**
 * FAV1 (owner 2026-12-17): up to [MAX] sites pinned under the Home search field, one tap opens each (Brave's new-tab favorites).
 * Pure list logic, kept here so it is unit-tested; the app stores [encode] in one preference string and draws [Pin]s as round tiles.
 */
data class Pin(val title: String, val url: String) {
    /** The tile's caption: the owner's own name for it, else the host without "www.". */
    val label: String get() = title.trim().ifEmpty { Pins.hostOf(url) }
    /** The letter drawn while there is no icon yet. */
    val letter: String get() = (Pins.hostOf(url).removePrefix("m.").firstOrNull { it.isLetterOrDigit() } ?: '?').uppercaseChar().toString()
    /** A stable colour slot for the letter tile, from the host, so a site keeps its colour after a reorder. */
    val colorSlot: Int get() = Math.floorMod(Pins.hostOf(url).hashCode(), Pins.SLOTS)
}

object Pins {
    const val MAX = 5
    /** Number of letter-tile colours the app defines. */
    const val SLOTS = 8
    private const val MAX_TITLE = 40
    private const val MAX_URL = 2048

    /** "www.example.com" -> "example.com"; anything unparsable comes back as it was given, trimmed. */
    fun hostOf(url: String): String {
        val h = UrlParts.parse(url)?.host ?: return url.trim()
        return h.removePrefix("www.")
    }

    /** One pin per line, title and address split by a tab; tabs and line breaks inside a title are turned into spaces, so nothing can split a record. */
    fun encode(list: List<Pin>): String = list.take(MAX).joinToString("\n") { clean(it.title) + "\t" + it.url.trim() }

    /** Reads [encode]'s text back; damaged lines, non-web addresses and repeats are dropped, at most [MAX] kept. */
    fun decode(text: String?): List<Pin> {
        if (text.isNullOrBlank()) return emptyList()
        val out = ArrayList<Pin>(MAX)
        for (line in text.split('\n')) {
            if (out.size == MAX) break
            val tab = line.indexOf('\t')
            if (tab < 0) continue
            val url = line.substring(tab + 1).trim()
            if (!isWeb(url) || out.any { same(it.url, url) }) continue
            out.add(Pin(clean(line.substring(0, tab)), url))
        }
        return out
    }

    /** Only http and https may be pinned (the same rule as everything the address bar opens). */
    fun isWeb(url: String): Boolean {
        if (url.length > MAX_URL) return false
        val l = url.lowercase(java.util.Locale.ROOT)
        return (l.startsWith("https://") || l.startsWith("http://")) && UrlParts.parse(url) != null
    }

    /** Two addresses that only differ by a trailing slash or letter case of the scheme/host count as the same pin. */
    fun same(a: String, b: String): Boolean = norm(a) == norm(b)

    private fun norm(u: String): String {
        val t = u.trim().trimEnd('/')
        val schemeEnd = t.indexOf("://")
        if (schemeEnd < 0) return t
        val pathStart = t.indexOf('/', schemeEnd + 3).let { if (it < 0) t.length else it }
        return t.substring(0, pathStart).lowercase(java.util.Locale.ROOT) + t.substring(pathStart)
    }

    private fun clean(t: String): String = t.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ').trim().take(MAX_TITLE)

    /** Why [add] or [update] refused, or null when it worked. */
    enum class Refusal { FULL, NOT_WEB, DUPLICATE }

    class Result(val list: List<Pin>, val refused: Refusal?)

    fun add(list: List<Pin>, pin: Pin): Result {
        if (list.size >= MAX) return Result(list, Refusal.FULL)
        if (!isWeb(pin.url)) return Result(list, Refusal.NOT_WEB)
        if (list.any { same(it.url, pin.url) }) return Result(list, Refusal.DUPLICATE)
        return Result(list + Pin(clean(pin.title), pin.url.trim()), null)
    }

    fun update(list: List<Pin>, index: Int, pin: Pin): Result {
        if (index !in list.indices) return Result(list, null)
        if (!isWeb(pin.url)) return Result(list, Refusal.NOT_WEB)
        if (list.withIndex().any { (i, p) -> i != index && same(p.url, pin.url) }) return Result(list, Refusal.DUPLICATE)
        return Result(list.toMutableList().also { it[index] = Pin(clean(pin.title), pin.url.trim()) }, null)
    }

    fun remove(list: List<Pin>, index: Int): List<Pin> = if (index in list.indices) list.toMutableList().also { it.removeAt(index) } else list

    /** Moves the pin at [index] by [by] places (-1 = left, +1 = right); out of range = unchanged. */
    fun move(list: List<Pin>, index: Int, by: Int): List<Pin> {
        val to = index + by
        if (index !in list.indices || to !in list.indices) return list
        return list.toMutableList().also { val p = it.removeAt(index); it.add(to, p) }
    }

    /** The two places an icon may come from, best first: the site's touch icon (sharp at tile size), then the classic favicon. */
    fun iconCandidates(url: String): List<String> {
        val p = UrlParts.parse(url) ?: return emptyList()
        if (!p.isHttp || p.host.isEmpty()) return emptyList()
        val origin = p.scheme + "://" + p.hostForAuthority + (if (p.port > 0) ":" + p.port else "")
        return listOf("$origin/apple-touch-icon.png", "$origin/favicon.ico")
    }

    /** File name of a pin's cached icon: one per host, so two pins of one site share it. */
    fun iconKey(url: String): String {
        val h = hostOf(url).lowercase(java.util.Locale.ROOT)
        val safe = h.filter { it.isLetterOrDigit() || it == '.' || it == '-' }.take(80)
        return "pin-" + safe.ifEmpty { "x" } + "-" + Integer.toHexString(h.hashCode()) + ".png"
    }
}
