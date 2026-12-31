package app.kestrel.core.media

import app.kestrel.core.url.UrlParts
import java.net.URLDecoder
import java.net.URLEncoder

/**
 * DLK1 (owner 2026-12-31: links from the copy symbol in Save video answer 403 or 404 elsewhere, "the goal is to copy links to download the video on my vps"): the exact address of a video, followed by a note that says
 * where it belongs. Many video servers hand a video only to its own page: they look at the Referer / Origin of the request, and a bare address has none. The note stands behind a '#', so it is never sent to any server and
 * the address in front of it stays exactly what the site gave: a browser, VLC or curl opens it as before. The owner's own downloader on the server reads the note and asks the way the page does; when the address still
 * is refused there (tied to this tablet's connection), it opens the page itself.
 *
 * What is in it: Referer and Origin reduced to the site (never a path), the page's address without a sign-in or a ticket, the film's name, its length, the stream that carries the sound when that is apart.
 * Never a cookie, a password or an Authorization header.
 *
 *     https://cdn.example/v/720.m3u8?sig=abc#kestrel=1&ref=https%3A%2F%2Fplayer.example%2F&org=...&page=...&t=...&d=5400&k=hls
 */
object CopiedLink {
    const val MARK = "#kestrel=1&"
    private const val MAX_PAGE = 2000
    private const val MAX_TITLE = 160

    /** [kind] is what the address leads to: null when a text does not say. [seconds] 0 = unknown. Empty texts = not known. */
    class Note(val referer: String = "", val origin: String = "", val page: String = "", val title: String = "", val sound: String = "", val seconds: Long = 0, val kind: MediaKind? = null) {
        /** The request headers the note stands for, as [MediaHeaders] writes them. */
        val headers: Map<String, String> get() = LinkedHashMap<String, String>().apply { if (referer.isNotEmpty()) put("Referer", referer); if (origin.isNotEmpty()) put("Origin", origin) }
    }

    /** [url] as it is, and the note behind it. [headers]: what the site answered to ([MediaHeaders.sets]); only their site is kept, whatever was handed in. */
    fun build(url: String, headers: Map<String, String>, page: String, title: String, sound: String?, seconds: Long, kind: MediaKind?): String {
        val b = StringBuilder()
        fun add(name: String, value: String) { if (value.isNotEmpty()) b.append(if (b.isEmpty()) "" else "&").append(name).append('=').append(URLEncoder.encode(value, "UTF-8")) }
        add("ref", MediaHeaders.refererOf(headers["Referer"] ?: ""))
        add("org", MediaHeaders.originOf(headers["Origin"] ?: ""))
        add("page", pageAddress(page))
        add("t", title.trim().take(MAX_TITLE))
        add("snd", sound?.takeIf { isWeb(it) } ?: "")
        if (seconds > 0) add("d", seconds.toString())
        add("k", when (kind) { MediaKind.HLS -> "hls"; MediaKind.DASH -> "dash"; MediaKind.FILE -> "file"; null -> "" })
        return if (b.isEmpty()) url else url + MARK + b
    }

    /** The plain address and the note of a text that [build] made; null for anything else. Every piece is checked again: the text may have come from anywhere. */
    fun parse(text: String): Pair<String, Note>? {
        val s = text.trim()
        val at = s.indexOf(MARK)
        if (at <= 0 || s.length > 16000) return null
        val url = s.substring(0, at)
        if (!isWeb(url) || url.any { it <= ' ' }) return null
        val said = HashMap<String, String>()
        for (kv in s.substring(at + MARK.length).split('&')) {
            val name = kv.substringBefore('='); if (name.isEmpty() || name in said) continue
            said[name] = try { URLDecoder.decode(kv.substringAfter('=', ""), "UTF-8") } catch (e: IllegalArgumentException) { "" }
        }
        val page = said["page"].orEmpty().takeIf { isWeb(it) && it.none { c -> c <= ' ' } }.orEmpty()
        val sound = said["snd"].orEmpty().takeIf { isWeb(it) && it.none { c -> c <= ' ' } }.orEmpty()
        val kind = when (said["k"]) { "hls" -> MediaKind.HLS; "dash" -> MediaKind.DASH; "file" -> MediaKind.FILE; else -> null }
        return url to Note(MediaHeaders.refererOf(said["ref"].orEmpty()), MediaHeaders.originOf(said["org"].orEmpty()), page, said["t"].orEmpty().take(MAX_TITLE), sound, said["d"]?.toLongOrNull()?.coerceIn(0, 360_000) ?: 0, kind)
    }

    // names under which sites carry a sign-in or a ticket in a page's address: left out, whatever they hold
    private val PRIVATE_NAME = Regex("(?:^|[_\\-.])(?:token|auth|authorization|session|sessionid|sess|sid|phpsessid|jsessionid|jwt|key|apikey|secret|password|passwd|pass|pwd|code|state|sig|signature|hash|hmac|otp|ticket|user|username|email|login)$|token$|session$", RegexOption.IGNORE_CASE)

    /** The page's address as it may leave this browser: no user name in front of the host, no '#' part, no query piece that is named like a sign-in or looks like a long random ticket. "" when it is not a web page. */
    fun pageAddress(raw: String): String {
        val s = raw.trim()
        val p = UrlParts.parse(s) ?: return ""
        if (!isWeb(s)) return ""
        val whole = s.substringBefore('#')
        val afterScheme = whole.substringAfter("://")
        val path = afterScheme.indexOfFirst { it == '/' || it == '?' }.let { if (it < 0) "/" else afterScheme.substring(it) }
        val query = path.substringAfter('?', "").split('&').filter { kv ->
            val name = kv.substringBefore('='); val value = kv.substringAfter('=', "")
            kv.isNotEmpty() && !PRIVATE_NAME.containsMatchIn(name) && !(value.length >= 40 && value.none { it == '/' || it == ' ' || it == '+' } && value.any { it.isDigit() } && value.any { it.isLetter() })
        }.joinToString("&")
        val out = "${p.scheme}://${p.hostForAuthority}" + (if (p.port >= 0) ":${p.port}" else "") + path.substringBefore('?').substringBefore(";jsessionid").let { if (it.startsWith("/")) it else "/$it" } + (if (query.isNotEmpty()) "?$query" else "")
        return if (out.length <= MAX_PAGE) out else ""
    }

    private fun isWeb(s: String) = s.startsWith("https://", true) || s.startsWith("http://", true)
}
