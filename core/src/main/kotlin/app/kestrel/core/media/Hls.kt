package app.kestrel.core.media

/**
 * HLS playlist parser (RFC 8216): master playlists (quality variants) and media playlists (the segment list). Pure Kotlin, tolerant of what real servers send, and strict only about what
 * cannot be saved: live streams, DRM and SAMPLE-AES. Design and limits: research/VIDEO_DOWNLOADER.md section 4.
 */
object Hls {
    class Variant(
        val url: String,
        val bandwidth: Long,
        val avgBandwidth: Long,
        val width: Int,
        val height: Int,
        val codecs: String,
        val frameRate: Double,
        val audioGroup: String?,
    ) {
        private fun codecList(): List<String> = codecs.split(',').map { it.trim().lowercase() }.filter { it.isNotEmpty() }
        /** No picture: every codec listed is an audio one (and the playlist says no resolution). */
        val audioOnly: Boolean get() = height == 0 && width == 0 && codecList().let { it.isNotEmpty() && it.all(::isAudioCodec) }
        /** The playlist names codecs and none of them is a sound. */
        val pictureOnly: Boolean get() = codecList().let { c -> c.isNotEmpty() && c.none(::isAudioCodec) }
        /** Its sound is Dolby's or DTS only: cheap players (and tablets) stay silent on it. */
        val rareSound: Boolean get() = codecList().filter(::isAudioCodec).let { s -> s.isNotEmpty() && s.all { it.startsWith("ac-") || it.startsWith("ec-") || it.startsWith("dts") } }
        /** "H.264", "H.265", "VP9", "AV1" or "" when unknown. */
        val videoCodec: String get() = codecList().firstNotNullOfOrNull { c ->
            when {
                c.startsWith("avc1") || c.startsWith("avc3") -> "H.264"
                c.startsWith("hvc1") || c.startsWith("hev1") -> "H.265"
                c.startsWith("vp09") || c.startsWith("vp9") -> "VP9"
                c.startsWith("av01") -> "AV1"
                else -> null
            }
        } ?: ""
        /** Bytes per second the playlist promises (average if it says so, else the peak). */
        val bytesPerSecond: Long get() = (if (avgBandwidth > 0) avgBandwidth else bandwidth) / 8
        /** "1080p", "720p60" (frame rate >= 50), "Audio only". */
        val label: String get() = when {
            audioOnly -> "Audio only"
            height > 0 -> "${height}p" + (if (frameRate >= 50.0) frameRate.toInt().toString() else "") + (if (height >= 2000) "  \u00B7  4K" else "")
            width > 0 -> "${width}px wide"
            else -> "Stream"
        }
        private fun isAudioCodec(c: String) = c.startsWith("mp4a") || c.startsWith("ac-3") || c.startsWith("ec-3") || c.startsWith("ac-4") || c.startsWith("dts") || c.startsWith("mp3") || c.startsWith("opus") || c.startsWith("flac") || c.startsWith("vorbis") || c.startsWith("alac")
    }

    class Rendition(val type: String, val groupId: String, val name: String, val url: String?, val isDefault: Boolean, val language: String?)
    class Master(val variants: List<Variant>, val renditions: List<Rendition>) {
        /**
         * The separate audio playlist a variant needs (its AUDIO group's default rendition with its own URI), or null when the audio is inside the variant.
         * VDL1: a rendition WITHOUT an address is the sound inside the variant itself (RFC 8216 4.3.4.2.1); when that is the default one, or no other is, the variant needs nothing. (The first foreign language with an address was
         * taken instead.) And a variant that names no group although its codecs say that it has no sound takes the list's default sound: such a video was saved silent.
         */
        fun audioFor(v: Variant): Rendition? {
            val g = v.audioGroup
            val all = renditions.filter { it.type == "AUDIO" && (if (g != null) it.groupId == g else v.pictureOnly) }
            val own = all.firstOrNull { it.isDefault }
            if (own != null) return if (own.url != null) own else null
            return if (all.any { it.url == null }) null else all.firstOrNull()
        }
    }

    /** The initialization section of fragmented MP4 (EXT-X-MAP): written once, before the first segment. */
    /** [key]: the index into [Media.keys] of the EXT-X-KEY that applies to this EXT-X-MAP (RVW2 V11: RFC 8216 4.3.2.5 encrypts the initialization section with it), -1 = clear. */
    class Init(val url: String, val from: Long, val len: Long, val key: Int = -1)
    /** [ad]: the playlist's own markers (CUE-OUT .. CUE-IN, SCTE-35, DATERANGE) put this segment inside an advertising break (RX3-V5, [AdMarkers]); false when it says nothing. */
    /** [map]: the index into [Media.inits] of the EXT-X-MAP that applies to this segment (VDL1: a playlist that changes it, for an advertisement or another encoder run, used to be refused). */
    class Seg(val url: String, val durationMs: Long, val from: Long, val len: Long, val key: Int, val seq: Long, val discontinuity: Boolean, val ad: Boolean = false, val map: Int = 0)
    /** An AES-128 key: its address and the IV the playlist names (null = derive it from the segment's sequence number). */
    class Key(val url: String, val iv: ByteArray?)

    enum class Problem { LIVE, SAMPLE_AES, DRM, UNSUPPORTED, EMPTY }

    class Media(
        val segments: List<Seg>,
        val keys: List<Key>,
        val init: Init?,
        val endList: Boolean,
        val targetMs: Long,
        val mediaSequence: Long,
        val problem: Problem?,
        /** What the parts add up to when the plan did not come from an HLS playlist ("mp4" / "webm" for DASH); null = work it out from the parts. */
        val format: String? = null,
        /** Every initialization section the playlist names, in order; [init] is the first. */
        val inits: List<Init> = listOfNotNull(init),
    ) {
        val durationMs: Long = segments.sumOf { it.durationMs }
        val discontinuities: Int = segments.count { it.discontinuity }
        /** The size of everything when every segment names its byte range (exact), else -1. */
        val exactBytes: Long = if (segments.isNotEmpty() && segments.all { it.len >= 0 }) segments.sumOf { it.len } + (init?.len?.takeIf { it >= 0 } ?: 0) else -1L
        /** What to save it as: "mp4" for fragmented MP4, "aac" / "mp3" for packed audio, else "ts". */
        val container: String get() {
            format?.let { return it }
            if (init != null) return "mp4"
            val first = segments.firstOrNull()?.url ?: return "ts"
            return when (MediaSniff.extension(first)) { "aac" -> "aac"; "mp3" -> "mp3"; "mp4", "m4s", "m4v", "cmfv" -> "mp4"; "m4a", "cmfa" -> "m4a"; else -> "ts" }
        }
    }

    /** RVW1 S4: the most lines a playlist may have and the most distinct key tags it may name; beyond that it is refused, not parsed. */
    const val MAX_LINES = 150_000
    const val MAX_KEYS = 4096
    private const val MAX_MAPS = 1024

    sealed class Playlist
    class MasterPlaylist(val master: Master) : Playlist()
    class MediaPlaylist(val media: Media) : Playlist()

    /** @return null when [text] is not an HLS playlist at all (an HTML error page, an empty reply). */
    fun parse(text: String, baseUrl: String): Playlist? {
        // RVW1 S4: a hostile page can make the finder read a 4 MB body of "#EXTINF:1,\na\n" lines, which was 300k-2M strings and segment objects, parsed twice (once to validate) with the second on the UI thread: an out-of-memory
        // or a freeze on the 128 MB heap class. No real VOD list comes near [MAX_LINES] (24 hours of 2 s segments is under 90,000 lines); more is "not a usable playlist".
        val lines = text.removePrefix("﻿").lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.take(MAX_LINES + 1).toList()
        if (lines.size > MAX_LINES) return null
        if (lines.isEmpty() || !lines[0].startsWith("#EXTM3U")) return null
        return if (lines.any { it.startsWith("#EXT-X-STREAM-INF") }) MasterPlaylist(parseMaster(lines, baseUrl)) else MediaPlaylist(parseMedia(lines, baseUrl))
    }

    private fun parseMaster(lines: List<String>, base: String): Master {
        val variants = ArrayList<Variant>(); val renditions = ArrayList<Rendition>()
        var i = 0
        while (i < lines.size) {
            val l = lines[i]
            when {
                l.startsWith("#EXT-X-STREAM-INF:") -> {
                    val a = attrs(l.substringAfter(':'))
                    var j = i + 1
                    while (j < lines.size && lines[j].startsWith("#")) j++ // other tags between the attributes and the address
                    if (j < lines.size) {
                        val (w, h) = a["RESOLUTION"]?.split('x', 'X')?.let { (it.getOrNull(0)?.toIntOrNull() ?: 0) to (it.getOrNull(1)?.toIntOrNull() ?: 0) } ?: (0 to 0)
                        variants.add(Variant(resolve(base, lines[j]), a["BANDWIDTH"]?.toLongOrNull() ?: 0, a["AVERAGE-BANDWIDTH"]?.toLongOrNull() ?: 0, w, h, a["CODECS"] ?: "", a["FRAME-RATE"]?.toDoubleOrNull() ?: 0.0, a["AUDIO"]))
                        i = j
                    }
                }
                l.startsWith("#EXT-X-MEDIA:") -> {
                    val a = attrs(l.substringAfter(':'))
                    renditions.add(Rendition(a["TYPE"] ?: "", a["GROUP-ID"] ?: "", a["NAME"] ?: "", a["URI"]?.let { resolve(base, it) }, a["DEFAULT"] == "YES", a["LANGUAGE"]))
                }
            }
            i++
        }
        return Master(variants, renditions)
    }

    private fun parseMedia(lines: List<String>, base: String): Media {
        val segs = ArrayList<Seg>(); val keys = ArrayList<Key>()
        val inits = ArrayList<Init>()
        var curMap = 0
        var target = 0L; var mediaSeq = 0L
        var endList = false; var vod = false
        var problem: Problem? = null
        var curKey = -1
        var dur = 0L; var pendingFrom = -1L; var pendingLen = -1L; var disc = false; var gap = false
        var lastUrl: String? = null; var lastEnd = 0L
        var seq = 0L
        var seqSet = false
        // RX3-V5: the playlist's own advertising markers. inBreak: the segments that follow are advertising; breakLeft: milliseconds of the break still to come (-1 = not told); breakSoFar: how long it has run
        var inBreak = false; var breakLeft = -1L; var breakSoFar = 0L
        fun startBreak(durationMs: Long) { inBreak = true; breakLeft = durationMs; breakSoFar = 0 }
        for (l in lines) {
            when {
                l.startsWith("#EXT-X-CUE-OUT-CONT:") -> { val left = AdMarkers.cueOutContLeftMs(l.substringAfter(':')); if (left == 0L) inBreak = false else { if (!inBreak) { inBreak = true; breakSoFar = 0 }; breakLeft = left } }
                l.startsWith("#EXT-X-CUE-OUT:") || l.trimEnd() == "#EXT-X-CUE-OUT" -> startBreak(AdMarkers.cueOutMs(l.substringAfter(':', "")))
                l.startsWith("#EXT-X-CUE-IN") -> inBreak = false
                l.startsWith("#EXT-OATCLS-SCTE35:") -> AdMarkers.scte35(l.substringAfter(':'))?.let { if (it.out) startBreak(it.durationMs) else inBreak = false }
                l.startsWith("#EXT-X-DATERANGE:") -> {
                    val a = attrs(l.substringAfter(':'))
                    if (a.containsKey("SCTE35-OUT")) startBreak((a["DURATION"] ?: a["PLANNED-DURATION"])?.toDoubleOrNull()?.let { (it * 1000).toLong() }?.takeIf { it in 0..AdMarkers.MAX_BREAK_MS } ?: -1L)
                    else if (a.containsKey("SCTE35-IN")) inBreak = false
                }
                l.startsWith("#EXT-X-TARGETDURATION:") -> target = ((l.substringAfter(':').trim().toDoubleOrNull() ?: 0.0) * 1000).toLong()
                l.startsWith("#EXT-X-MEDIA-SEQUENCE:") -> { mediaSeq = l.substringAfter(':').trim().toLongOrNull() ?: 0; seq = mediaSeq; seqSet = true }
                l.startsWith("#EXT-X-PLAYLIST-TYPE:") -> if (l.substringAfter(':').trim().equals("VOD", true)) vod = true
                l.startsWith("#EXT-X-ENDLIST") -> endList = true
                l.startsWith("#EXT-X-DISCONTINUITY-SEQUENCE") -> {}
                l.startsWith("#EXT-X-DISCONTINUITY") -> disc = true
                l.startsWith("#EXT-X-GAP") -> gap = true
                l.startsWith("#EXT-X-KEY:") -> {
                    val a = attrs(l.substringAfter(':'))
                    val method = (a["METHOD"] ?: "NONE").uppercase()
                    val format = (a["KEYFORMAT"] ?: "identity").lowercase()
                    when {
                        method == "NONE" -> curKey = -1
                        format != "identity" -> { problem = problem ?: Problem.DRM; curKey = -1 }
                        method == "AES-128" -> {
                            val uri = a["URI"]
                            if (uri == null) { problem = problem ?: Problem.UNSUPPORTED; curKey = -1 }
                            else if (keys.size >= MAX_KEYS) { problem = problem ?: Problem.UNSUPPORTED; curKey = -1 }   // RVW1 S4: a key tag before every one of 100,000 segments
                            else { keys.add(Key(resolve(base, uri), a["IV"]?.let { parseIv(it) })); curKey = keys.size - 1 }
                        }
                        else -> { problem = problem ?: Problem.SAMPLE_AES; curKey = -1 } // SAMPLE-AES, SAMPLE-AES-CTR
                    }
                }
                l.startsWith("#EXT-X-MAP:") -> {
                    val a = attrs(l.substringAfter(':'))
                    val uri = a["URI"]
                    if (uri != null) {
                        val (len, off) = parseRange(a["BYTERANGE"], null, 0)
                        val m = Init(resolve(base, uri), if (len >= 0) off else -1, len, curKey)
                        val known = inits.indexOfFirst { it.url == m.url && it.from == m.from }
                        if (known >= 0) curMap = known
                        else if (inits.size >= MAX_MAPS) problem = problem ?: Problem.UNSUPPORTED
                        else { inits.add(m); curMap = inits.size - 1 }
                    }
                }
                l.startsWith("#EXTINF:") -> dur = ((l.substringAfter(':').substringBefore(',').trim().toDoubleOrNull() ?: 0.0) * 1000).toLong()
                l.startsWith("#EXT-X-BYTERANGE:") -> { val (len, off) = parseRange(l.substringAfter(':'), lastUrl, lastEnd); pendingLen = len; pendingFrom = if (len >= 0) off else -1 }
                l.startsWith("#") -> {}
                else -> {
                    val url = resolve(base, l)
                    if (gap) { gap = false; dur = 0; pendingFrom = -1; pendingLen = -1; seq++; continue } // a hole the server marked: nothing to fetch
                    segs.add(Seg(url, dur, pendingFrom, pendingLen, curKey, seq, disc, inBreak, curMap))
                    if (inBreak) {   // the break ends with its duration (a segment may overshoot it by a second), or after three minutes when it never said
                        breakSoFar += dur
                        if (breakLeft >= 0) { breakLeft -= dur; if (breakLeft < 1000) inBreak = false } else if (breakSoFar >= 180_000) inBreak = false
                    }
                    if (pendingLen >= 0) { lastUrl = url; lastEnd = pendingFrom + pendingLen } else { lastUrl = null; lastEnd = 0 }
                    seq++; dur = 0; pendingFrom = -1; pendingLen = -1; disc = false
                }
            }
        }
        if (!seqSet) mediaSeq = 0
        if (problem == null && !endList && !vod) problem = Problem.LIVE
        if (problem == null && segs.isEmpty()) problem = Problem.EMPTY
        return Media(segs, keys, inits.firstOrNull(), endList || vod, target, mediaSeq, problem, inits = inits)
    }

    /** "n@o" or "n" -> (length, offset); a missing offset continues after the previous range of the same resource ([prevEnd]); (-1, -1) when unusable. */
    private fun parseRange(v: String?, prevUrl: String?, prevEnd: Long): Pair<Long, Long> {
        if (v == null) return -1L to -1L
        val s = v.trim().trim('"')
        val n = s.substringBefore('@').toLongOrNull() ?: return -1L to -1L
        val o = if (s.contains('@')) s.substringAfter('@').toLongOrNull() ?: return -1L to -1L else (if (prevUrl != null || prevEnd > 0) prevEnd else 0L)
        return n to o
    }

    /** IV="0x..." -> 16 bytes (left-padded with zeros if shorter); null if it is not hex. */
    private fun parseIv(v: String): ByteArray? {
        val h = v.trim().removePrefix("0x").removePrefix("0X")
        if (h.isEmpty() || h.length > 32 || !h.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) return null
        val p = h.padStart(32, '0')
        return ByteArray(16) { p.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
    }

    /** The IV for a segment of a key whose playlist gave none: the media sequence number as 16 big-endian bytes (RFC 8216 5.2). */
    fun sequenceIv(seq: Long): ByteArray {
        val b = ByteArray(16)
        var v = seq
        for (i in 15 downTo 8) { b[i] = (v and 0xFF).toByte(); v = v ushr 8 }
        return b
    }

    /** KEY=VALUE,KEY="quoted, value",... */
    internal fun attrs(s: String): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        var i = 0
        val n = s.length
        while (i < n) {
            while (i < n && (s[i] == ',' || s[i] == ' ')) i++
            val eq = s.indexOf('=', i)
            if (eq < 0) break
            val key = s.substring(i, eq).trim().uppercase()
            i = eq + 1
            val value: String
            if (i < n && s[i] == '"') {
                val end = s.indexOf('"', i + 1).let { if (it < 0) n else it }
                value = s.substring(i + 1, end); i = minOf(end + 1, n)
            } else {
                val end = s.indexOf(',', i).let { if (it < 0) n else it }
                value = s.substring(i, end).trim(); i = end
            }
            if (key.isNotEmpty()) out.putIfAbsent(key, value)
        }
        return out
    }

    /** [ref] relative to [base] (RFC 3986): absolute, "//host/x", "/x", "x/y", "../y", "?q". */
    fun resolve(base: String, ref: String): String {
        val r = ref.trim()
        if (r.startsWith("http://", true) || r.startsWith("https://", true)) return r
        try { return java.net.URI(base).resolve(java.net.URI(r)).toString() } catch (e: Exception) { /* a space or other character URI rejects: do it by hand */ }
        val scheme = base.substringBefore("://", "https")
        val rest = base.substringAfter("://", base).substringBefore('#')
        val host = rest.substringBefore('/')
        val path = rest.substring(host.length).substringBefore('?')
        return when {
            r.startsWith("//") -> "$scheme:$r"
            r.startsWith("/") -> "$scheme://$host$r"
            r.startsWith("?") -> "$scheme://$host$path$r"
            else -> {
                val dir = path.substringBeforeLast('/', "")
                val parts = ArrayList<String>(dir.split('/').filter { it.isNotEmpty() })
                val tail = ArrayList<String>()
                val rel = r.substringBefore('?'); val q = if (r.contains('?')) "?" + r.substringAfter('?') else ""
                for (seg in rel.split('/')) when (seg) { "." -> {}; ".." -> if (parts.isNotEmpty()) parts.removeAt(parts.size - 1); else -> tail.add(seg) }
                "$scheme://$host/" + (parts + tail).joinToString("/") + q
            }
        }
    }
}
