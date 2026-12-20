package app.kestrel.core.url

import java.net.URLEncoder

/**
 * FAV1c (owner 2026-12-17): Google's own search suggestions under the search field ("comp" -> computer, composition notebook, ...).
 * The endpoint is the one Firefox uses: `suggestqueries.google.com/complete/search?client=firefox`, which answers a small JSON array
 * `["comp",["computer","compass",...],...]`. This file builds the address and reads the answer; the app does the request.
 * The reader is a tiny hand-written one (no org.json in :core, no allocation of a whole tree): it only walks the first two elements.
 */
object GoogleSuggest {
    const val MAX = 5
    /** A query longer than this is not sent (a pasted paragraph is no search prefix, and it would leak more than a prefix needs to). */
    const val MAX_QUERY = 120

    fun url(query: String, lang: String = "en"): String? {
        val q = query.trim()
        if (q.isEmpty() || q.length > MAX_QUERY) return null
        val hl = lang.filter { it.isLetter() || it == '-' }.take(8).ifEmpty { "en" }
        return "https://suggestqueries.google.com/complete/search?client=firefox&ie=utf-8&oe=utf-8&hl=" + hl + "&q=" + URLEncoder.encode(q, "UTF-8")
    }

    /**
     * Whether a typed text should be sent at all: words and short phrases, yes; an address being typed ("https://", "www.", a host with a dot and
     * no space), no, so the sites the owner opens are not handed to Google letter by letter.
     */
    fun worthAsking(typed: String): Boolean {
        val t = typed.trim()
        if (t.isEmpty() || t.length > MAX_QUERY) return false
        val l = t.lowercase(java.util.Locale.ROOT)
        if (l.startsWith("http:") || l.startsWith("https:") || l.startsWith("www.") || l.startsWith("about:") || l.contains("://")) return false
        if (!t.any { it.isWhitespace() } && t.contains('.') && !t.endsWith('.')) {
            val tail = t.substringAfterLast('.')
            if (tail.length in 2..24 && tail.all { it.isLetter() }) return false // "example.com", "news.bbc.co.uk": an address
        }
        if (!t.any { it.isWhitespace() } && t.contains('/')) return false // a path being typed
        // AUD9 (K9): a bare IP address ("192.168.1.1", "10.0.0") and a host with a port ("localhost:3000", "example.com:8443", "10.0.0.1:8080") are addresses too;
        // "3.14", "2024" and a time like "10:30" are not.
        if (!t.any { it.isWhitespace() } && t.count { it == '.' } >= 2 && t.all { it.isDigit() || it == '.' }) return false
        if (HOST_PORT.matches(t)) return false
        return true
    }

    private val HOST_PORT = Regex("(?i)(localhost|[a-z0-9-]+(\\.[a-z0-9-]+)+):\\d{2,5}")

    /** The suggestions in Google's order, without repeats, without the typed text itself, at most [max]. Anything damaged reads as "none". */
    fun parse(json: String, typed: String, max: Int = MAX): List<String> {
        val r = Reader(json)
        try {
            r.skipWs(); if (!r.eat('[')) return emptyList()
            r.skipWs(); r.string() ?: return emptyList() // element 0: the query as Google read it
            r.skipWs(); if (!r.eat(',')) return emptyList()
            r.skipWs(); if (!r.eat('[')) return emptyList()
            val out = ArrayList<String>(max)
            val typedKey = typed.trim().lowercase(java.util.Locale.ROOT)
            r.skipWs()
            if (r.eat(']')) return out
            while (true) {
                r.skipWs()
                val s = r.string() ?: return out
                val clean = s.trim()
                if (clean.isNotEmpty() && clean.length <= 200 && clean.lowercase(java.util.Locale.ROOT) != typedKey && out.none { it.equals(clean, ignoreCase = true) } && out.size < max) out.add(clean)
                r.skipWs()
                if (r.eat(',')) continue
                return out
            }
        } catch (e: RuntimeException) { return emptyList() }
    }

    private class Reader(val s: String) {
        var i = 0
        fun skipWs() { while (i < s.length && s[i].isWhitespace()) i++ }
        fun eat(c: Char): Boolean = if (i < s.length && s[i] == c) { i++; true } else false
        fun string(): String? {
            if (!eat('"')) return null
            val sb = StringBuilder()
            while (i < s.length) {
                val c = s[i++]
                when (c) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (i >= s.length) return null
                        when (val e = s[i++]) {
                            'n' -> sb.append(' '); 't' -> sb.append(' '); 'r' -> sb.append(' ')
                            'b', 'f' -> {}
                            'u' -> { if (i + 4 > s.length) return null; sb.append(s.substring(i, i + 4).toInt(16).toChar()); i += 4 }
                            else -> sb.append(e) // \" \\ \/
                        }
                    }
                    else -> sb.append(c)
                }
            }
            return null
        }
    }
}
