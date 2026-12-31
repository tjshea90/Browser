package app.kestrel.browser.shield

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Log
import app.kestrel.browser.Io
import app.kestrel.browser.data.Prefs
import app.kestrel.core.filter.Category
import app.kestrel.core.filter.FilterSet
import app.kestrel.core.filter.FilterSetBuilder
import app.kestrel.core.filter.FilterSetCodec
import app.kestrel.core.filter.Verdict
import app.kestrel.core.filter.RequestType
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

/** RX3-Y1: the one-line account of what the last list compile did with the scriptlet lines (stored, trusted-only, skipped and why). Diagnostics only: a missing file is fine. */
object ScriptletSummary {
    private fun file(ctx: android.content.Context) = File(File(ctx.filesDir, "filters"), "scriptlets.txt")
    fun write(ctx: android.content.Context, text: String) { try { file(ctx).writeText(text) } catch (e: Exception) { /* Diagnostics only */ } }
    fun read(ctx: android.content.Context): String = try { file(ctx).takeIf { it.isFile }?.readText()?.trim().orEmpty() } catch (e: Exception) { "" }
}

/** [trusted] (RX3-B1): the list's maintainers also write the scriptlet semantics, so its `trusted-*` scriptlets (they rewrite a site's own answers, set cookies) may be used. False unless said otherwise. */
class ListSource(val id: String, val url: String, val category: Int, val trusted: Boolean = false)

/** Where the lists come from. HTTPS only. One host family where possible so a single TLS connection can serve several lists. */
object FilterSources {
    private const val UBO = "https://ublockorigin.github.io/uAssets/filters/"
    val DEFAULT = listOf(
        ListSource("easylist", "https://easylist.to/easylist/easylist.txt", Category.ADS),
        ListSource("easyprivacy", "https://easylist.to/easylist/easyprivacy.txt", Category.PRIVACY),
        ListSource("ubo-filters", UBO + "filters.min.txt", Category.ADS, trusted = true),
        ListSource("ubo-privacy", UBO + "privacy.min.txt", Category.PRIVACY, trusted = true),
        // AdGuard/uBO "URL Tracking Protection": $removeparam rules for top-level navigations (AA3-3b), ~177 KB, no minified edition exists
        ListSource("ubo-removeparam", UBO + "privacy-removeparam.txt", Category.PRIVACY, trusted = true),
        ListSource("ubo-badware", UBO + "badware.min.txt", Category.MALWARE, trusted = true),
        ListSource("ubo-unbreak", UBO + "unbreak.min.txt", Category.ADS, trusted = true),
        // AW1e: "Quick fixes" - the sites' newest ad / anti-adblock changes (YouTube-style player data, news-site walls), refreshed by uBO every few hours; ~86 KB, a 304 when nothing changed
        ListSource("ubo-quick-fixes", UBO + "quick-fixes.min.txt", Category.ADS, trusted = true),
        ListSource("easylist-cookies", "https://secure.fanboy.co.nz/fanboy-cookiemonster.txt", Category.ANNOYANCE),
    )

    /**
     * RX3-B2 (research/ADBLOCK_ENGINE.md section 6, research/REVIEW-EXTERNAL-3.md B2): two more lists, on unless the owner switches "Extra tracker lists" off. Never trusted (no `trusted-*` scriptlets).
     * HaGeZi Light (GPL-3.0): ~2.2 MB, 90k `||host^` rules, mostly cookie-sync and tracker hosts. AdGuard Tracking Protection (GPL-3.0) is taken from its four SOURCE sections in the AdguardFilters repository
     * (~560 KB together): the composite file at filters.adtidy.org is 15 MB (it carries the cosmetic and scriptlet parts too), more than [FilterUpdater]'s 14 MB cap and far too much for the hotspot and the tablet.
     * All six come from raw.githubusercontent.com, so one TLS connection serves them. Measured with the real files (2026-11-14): 111,988 -> 210,598 network rules, canaries unchanged.
     */
    private const val RAW_ADGUARD = "https://raw.githubusercontent.com/AdguardTeam/AdguardFilters/master/SpywareFilter/sections/"
    val EXTRA = listOf(
        ListSource("hagezi-light", "https://raw.githubusercontent.com/hagezi/dns-blocklists/main/adblock/light.txt", Category.PRIVACY),
        ListSource("adguard-tracking-servers", RAW_ADGUARD + "tracking_servers.txt", Category.PRIVACY),
        ListSource("adguard-tracking-firstparty", RAW_ADGUARD + "tracking_servers_firstparty.txt", Category.PRIVACY),
        ListSource("adguard-tracking-general", RAW_ADGUARD + "general_url.txt", Category.PRIVACY),
        ListSource("adguard-tracking-specific", RAW_ADGUARD + "specific.txt", Category.PRIVACY),
    )

    /** What the daily update fetches and compiles: the standard lists, and the extra tracker lists when the owner has them on. */
    fun active(extraTrackerLists: Boolean): List<ListSource> = if (extraTrackerLists) DEFAULT + EXTRA else DEFAULT
}

sealed class FetchResult {
    class Ok(val etag: String?, val lastModified: String?, val bytes: Long) : FetchResult()
    object NotModified : FetchResult()
    class Fail(val message: String) : FetchResult()
}

/** Network seam: the real one is [HttpFetcher]; tests inject canned responses. Implementations write the body to [out]. */
interface Fetcher {
    fun fetch(url: String, etag: String?, lastModified: String?, maxBytes: Long, out: File): FetchResult
}

/** [isCancelled] (AUD9 A11): looked at between blocks of a download, so a cancel does not wait for a big list to finish. */
class HttpFetcher(private val isCancelled: () -> Boolean = { false }) : Fetcher {
    override fun fetch(url: String, etag: String?, lastModified: String?, maxBytes: Long, out: File): FetchResult {
        var conn: HttpURLConnection? = null
        try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 30_000
                instanceFollowRedirects = true // never follows https -> http
                setRequestProperty("User-Agent", "Kestrel-filter-updater")
                if (etag != null) setRequestProperty("If-None-Match", etag)
                if (lastModified != null) setRequestProperty("If-Modified-Since", lastModified)
            }
            val code = conn.responseCode
            if (code == HttpURLConnection.HTTP_NOT_MODIFIED) return FetchResult.NotModified
            if (code != HttpURLConnection.HTTP_OK) return FetchResult.Fail("HTTP $code")
            if (conn.url.protocol != "https") return FetchResult.Fail("redirected away from HTTPS")
            if (conn.contentLengthLong > maxBytes) return FetchResult.Fail("larger than ${maxBytes / 1_000_000} MB")
            var total = 0L
            val deadline = System.nanoTime() + 180_000_000_000L   // AIHUB F8: one list gets 3 minutes in all, a trickling server cannot hold the update lock
            conn.inputStream.use { input ->
                FileOutputStream(out).use { o ->
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        if (isCancelled()) return FetchResult.Fail("cancelled")
                        if (System.nanoTime() > deadline) return FetchResult.Fail("too slow")
                        val n = input.read(buf)
                        if (n < 0) break
                        total += n
                        if (total > maxBytes) return FetchResult.Fail("larger than ${maxBytes / 1_000_000} MB")
                        o.write(buf, 0, n)
                    }
                }
            }
            return FetchResult.Ok(conn.getHeaderField("ETag"), conn.getHeaderField("Last-Modified"), total)
        } catch (e: Exception) {
            return FetchResult.Fail(e.javaClass.simpleName + (e.message?.let { ": ${it.take(80)}" } ?: ""))
        } finally {
            conn?.disconnect()
        }
    }
}

/**
 * Weekly (configurable) refresh of the filter set, built for a metered, flaky hotspot:
 *  - conditional GET (ETag / Last-Modified): an unchanged list costs a few hundred bytes;
 *  - HTTPS only, size-capped, HTML error pages rejected, nothing is ever executed;
 *  - SAFETY INVARIANT: the new compiled set only replaces the current one if every list is available, it passes a sanity
 *    check against the old rule count, and it round-trips through the codec. Any failure keeps what already works.
 */
object FilterUpdater {
    sealed class Result(val message: String) {
        /** [partial] (AUD9 A11): some lists could not be fetched and their stored copies went into the compile. */
        class Updated(message: String, val partial: Boolean = false) : Result(message)
        class Unchanged(message: String) : Result(message)
        class Failed(message: String) : Result(message)
        class Skipped(message: String) : Result(message)
    }

    private const val MAX_LIST_BYTES = 14_000_000L
    @Volatile private var cancelled = false
    /** AUD8 A11: a run is fetching, compiling or saving right now; the process does not end itself in the middle ([app.kestrel.browser.ProcessLife]). */
    @Volatile var running = false
        private set
    private val lock = Any()

    fun cancel() { cancelled = true }

    /**
     * A network with INTERNET capability exists. Deliberately NOT requiring NET_CAPABILITY_VALIDATED: a working hotspot whose carrier blocks Google's
     * connectivity check never gets that flag, and the download itself fails safely (HTTPS only, HTML/oversized bodies rejected) if the link is dead.
     */
    fun isOnline(ctx: Context): Boolean {
        val cm = ctx.getSystemService(ConnectivityManager::class.java) ?: return false
        val caps = cm.getNetworkCapabilities(cm.activeNetwork ?: return false) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    fun isMetered(ctx: Context): Boolean {
        if (app.kestrel.browser.data.Prefs.get(ctx).dataSaver == app.kestrel.core.shield.DataSaver.OFF) return false          // the owner's hotspot is unmetered: no saver, no metered rules
        val cm = ctx.getSystemService(ConnectivityManager::class.java) ?: return true
        val caps = cm.getNetworkCapabilities(cm.activeNetwork ?: return true) ?: return true
        return !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }

    /** Blocking; call from a background thread. [manual] = the user tapped "Update now" (allowed over a metered link). */
    fun run(
        ctx: Context,
        manual: Boolean,
        sources: List<ListSource>? = null,                         // null = what the owner's switches say ([FilterSources.active])
        fetcher: Fetcher = HttpFetcher { cancelled },
        online: () -> Boolean = { isOnline(ctx) },
        metered: () -> Boolean = { isMetered(ctx) },
    ): Result = synchronized(lock) {
        cancelled = false
        running = true
        val prefs = Prefs.get(ctx)
        val result = try { runLocked(ctx, prefs, manual, sources ?: FilterSources.active(prefs.extraTrackerLists), fetcher, online, metered) } catch (t: Throwable) {
            Log.w(Io.TAG, "filter update crashed", t)
            Result.Failed("Update failed: ${t.javaClass.simpleName}")
        } finally { running = false }
        prefs.lastUpdateNote = result.message
        // AUD9 A11: an install made while some lists could not be fetched does not count as the update of this interval, so the failed lists are tried again at the next chance
        if ((result is Result.Updated && !result.partial) || result is Result.Unchanged) prefs.lastUpdateMs = System.currentTimeMillis()
        result
    }

    /** AUD8 F4: what [compile] made; [fs] is let go (null) as soon as the file is written, so the read-back set is not built next to it. */
    private class Built(var fs: FilterSet?, val scriptlets: String)

    /** AUD7 P2-3: reads and compiles the cached sources; the builder lives only inside this call. Returns the set and the scriptlet line for Diagnostics. */
    private fun compile(srcDir: File, sources: List<ListSource>): Built {
        val builder = FilterSetBuilder()
        for (s in sources) File(srcDir, s.id + ".txt").bufferedReader(Charsets.UTF_8).use { r -> builder.addAbpList(s.id, s.category, r.lineSequence(), s.trusted) }
        val fs = builder.build()
        return Built(fs, builder.report.scriptletSummary())
    }

    private fun runLocked(ctx: Context, prefs: Prefs, manual: Boolean, sources: List<ListSource>, fetcher: Fetcher, online: () -> Boolean, metered: () -> Boolean): Result {
        if (!online()) return Result.Skipped("No internet connection")
        if (!manual && prefs.updateUnmeteredOnly && metered()) return Result.Skipped("Waiting for an unmetered network")
        val dir = File(ctx.filesDir, "filters").apply { mkdirs() }
        val srcDir = File(dir, "src").apply { mkdirs() }
        val meta = Meta.load(File(dir, "meta.txt"))

        var changed = 0
        var bytes = 0L
        val failures = ArrayList<String>()
        for (s in sources) {
            if (cancelled) return Result.Skipped("Cancelled")
            if (!s.url.startsWith("https://")) { failures.add("${s.id}: not HTTPS"); continue }
            val dest = File(srcDir, s.id + ".txt")
            val tmp = File(srcDir, s.id + ".tmp")
            val prev = meta[s.id]
            val r = fetcher.fetch(s.url, if (dest.isFile) prev?.etag else null, if (dest.isFile) prev?.lastModified else null, MAX_LIST_BYTES, tmp)
            when (r) {
                is FetchResult.NotModified -> {}
                is FetchResult.Fail -> { tmp.delete(); failures.add("${s.id}: ${r.message}") }
                is FetchResult.Ok -> {
                    val problem = looksLikeAList(tmp)
                    if (problem != null) { tmp.delete(); failures.add("${s.id}: $problem") }
                    else if (!Io.replaceFile(tmp, dest)) failures.add("${s.id}: could not be saved") // AH3 F2: the good copy and its ETag stay
                    else {
                        meta[s.id] = Meta.Entry(r.etag, r.lastModified)
                        changed++
                        bytes += r.bytes
                    }
                }
            }
        }
        // the marker first, then the saved ETags: a kill between the two would otherwise leave new ETags and no marker (every list then answers 304 and the new set is never compiled)
        if (changed > 0) File(srcDir, "needs-compile").writeText("1")
        meta.save()

        val compiled = File(dir, "current.kfs")
        val everyListPresent = sources.all { File(srcDir, it.id + ".txt").isFile }
        val summary = "${changed} of ${sources.size} lists changed" + if (bytes > 0) " (${"%.1f".format(bytes / 1_000_000.0)} MB downloaded)" else ""
        // Sources are cached and their ETags saved BEFORE compiling, so a failed compile would otherwise look like "up to date" next week
        // (every list answers 304). The marker survives until a compiled set was actually installed.
        val pending = File(srcDir, "needs-compile")
        // RX3-B2: the set of lists that went into the installed compile; a different set (the owner switched the extra tracker lists) needs a compile even when every list answers 304
        val setFile = File(dir, "sources.txt")
        val setNow = sources.map { it.id }.sorted().joinToString(",")
        val setBefore = setFile.takeIf { it.isFile }?.readText()?.trim() ?: FilterSources.DEFAULT.map { it.id }.sorted().joinToString(",")   // an install from before this file existed had the standard lists
        if (compiled.isFile && setBefore != setNow) pending.writeText("1")
        if (changed == 0 && compiled.isFile && !pending.exists()) {
            return if (failures.isEmpty()) Result.Unchanged("Up to date ($summary)") else Result.Failed("Some lists could not be checked: ${failures.joinToString("; ")}")
        }
        if (!everyListPresent) {
            return Result.Failed("Kept the current list; not every source could be downloaded: ${failures.joinToString("; ")}")
        }
        if (cancelled) return Result.Skipped("Cancelled")
        // AUD6 (Muse Z8): a set the checks below refused is not compiled again from the SAME sources for REJECT_BACKOFF_MS (a whole compile is many seconds of a core on this tablet, and the retry gap is only
        // 30 minutes): a changed list, a different set of lists or the person's "Update now" tries at once.
        val rejected = File(srcDir, "rejected")
        if (changed > 0 || setBefore != setNow) rejected.delete()
        val rejectedAt = rejected.takeIf { it.isFile }?.let { runCatching { it.readText().trim().toLong() }.getOrNull() } ?: 0L
        val sinceRejected = System.currentTimeMillis() - rejectedAt
        if (!manual && rejectedAt > 0L && sinceRejected in 0 until REJECT_BACKOFF_MS) return Result.Failed("Kept the current lists: the same lists were refused ${sinceRejected / 60_000L} min ago; they are tried again when one of them changes")

        // ---- compile from the cached sources and install atomically
        // AUD7 P2-3: build() inside the memory catch too, and the builder (all the raw list lines) is let go before the checks and the write below allocate again
        val built = try { compile(srcDir, sources) } catch (oom: OutOfMemoryError) {
            return Result.Failed("Not enough memory to build the lists; kept the current ones")
        }
        val scriptlets = built.scriptlets
        val active = Engine.peek() ?: Engine.awaitLoaded(ctx, 60_000L) // SPD1b: a job-only process loads the active set only now, when a new one was really compiled (the sanity check needs its counts)
        val previous = active?.meta?.totalNetwork ?: 0
        // a deliberately different set of lists (the owner switched the extra tracker lists off) is smaller on purpose: only the absolute minimum is checked then
        val deliberate = setBefore != setNow
        if (!sane(built.fs!!, if (deliberate) 0 else previous)) { markRejected(rejected); return Result.Failed("The new lists looked incomplete (${built.fs!!.meta.totalNetwork} rules); kept the current ones") }
        Canaries.problem(active, built.fs!!)?.let { markRejected(rejected); return Result.Failed("The new lists were rejected ($it); kept the current ones") }
        // AUD8 F4: the set is streamed into the file (the whole file was held three times over in memory, next to the old and the new set), the built set is let go, and the round trip is checked by
        // READING THE FILE: the set read back is the one installed, exactly what every cold start loads from it. A memory failure here keeps the current lists like one in the compile.
        val tmp = File(dir, "current.kfs.tmp")
        val fs: FilterSet = try {
            java.io.FileOutputStream(tmp).use { out -> FilterSetCodec.writeTo(built.fs!!, out) }
            built.fs = null
            FilterSetCodec.read(tmp) // must round-trip, or it never ships (AUD9 C6: read through a mapped view)
        } catch (oom: OutOfMemoryError) {
            built.fs = null; tmp.delete()
            return Result.Failed("Not enough memory to save the lists; kept the current ones")
        }
        if (!Io.replaceFile(tmp, compiled)) return Result.Failed("Not enough room to save the lists; kept the current ones") // AH3 F2: the markers stay, so the next run compiles again
        pending.delete(); rejected.delete()
        try { setFile.writeText(setNow) } catch (e: Exception) { /* the next run compiles again: harmless */ }
        ScriptletSummary.write(ctx, scriptlets) // RX3-Y1: what this compile did with the scriptlet lines, for Diagnostics
        Engine.swap(fs, "updated list")
        return Result.Updated("Updated: $summary, ${"%,d".format(fs.meta.totalNetwork)} network rules", partial = failures.isNotEmpty())
    }

    /**
     * A fixed panel of URLs every candidate set is checked against before it can replace the active one. Rule COUNTS cannot tell a good list
     * from a poisoned one (a single "@@*"-style line, or a broken `||wikimedia.org^`, keeps the count intact); verdicts on known URLs can.
     */
    internal object Canaries {
        class C(val url: String, val page: String?, val type: Int)

        /** Resources no sane filter list blocks: if the candidate would, sites visibly break. */
        val ALLOWED = listOf(
            C("https://fonts.googleapis.com/css2?family=Roboto", "news.example", RequestType.STYLESHEET),
            C("https://cdnjs.cloudflare.com/ajax/libs/lodash.js/4.17.21/lodash.min.js", "news.example", RequestType.SCRIPT),
            C("https://js.stripe.com/v3/", "shop.example", RequestType.SCRIPT),
            C("https://upload.wikimedia.org/wikipedia/commons/a/a9/x.png", "en.wikipedia.org", RequestType.IMAGE),
            C("https://avatars.githubusercontent.com/u/1?v=4", "github.com", RequestType.IMAGE),
            C("https://www.gstatic.com/og/_/js/k=og.qtm.en_US.abc/rt=j/m=q_dnp,qmd/d=1/ed=1/rs=AA2YrT", "www.google.com", RequestType.SCRIPT),
            C("https://www.google.com/xjs/_/js/k=xjs.s.en_US.abc/am=AAAA/d=1/ed=1/dg=0/ujg=1/rs=ACT90o/m=sy1,syn,sy2", "www.google.com", RequestType.SCRIPT),
            C("https://www.paypal.com/sdk/js?client-id=x", "shop.example", RequestType.SCRIPT),
            C("https://i.ytimg.com/vi/abc/hqdefault.jpg", "www.youtube.com", RequestType.IMAGE),
        )

        /** Well-known ad/tracker requests every real list blocks. */
        val BLOCKED = listOf(
            C("https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js", "news.example", RequestType.SCRIPT),
            C("https://securepubads.g.doubleclick.net/tag/js/gpt.js", "news.example", RequestType.SCRIPT),
            C("https://www.google-analytics.com/analytics.js", "news.example", RequestType.SCRIPT),
            C("https://connect.facebook.net/en_US/fbevents.js", "shop.example", RequestType.SCRIPT),
            C("https://static.criteo.net/js/ld/publishertag.js", "news.example", RequestType.SCRIPT),
            C("https://cdn.taboola.com/libtrc/loader.js", "news.example", RequestType.SCRIPT),
        )

        /** Null when [next] looks fine, else a short reason. [active] = the set currently protecting the user (null if none). */
        fun problem(active: FilterSet?, next: FilterSet): String? {
            for (c in ALLOWED) if (Verdict.isBlocked(next.check(c.url, c.page, c.type))) return "it would block ${c.url.substringAfter("://").substringBefore('/')}"
            if (active != null) {
                val was = BLOCKED.filter { Verdict.isBlocked(active.check(it.url, it.page, it.type)) }
                val still = was.count { Verdict.isBlocked(next.check(it.url, it.page, it.type)) }
                if (was.isNotEmpty() && still * 2 < was.size) return "it stopped blocking well-known trackers"
            }
            return null
        }
    }

    /** A new set must be roughly as big as the old one: guards against a truncated or poisoned download weakening protection. */
    /** AUD6 (Muse Z8): how long a refused set is not compiled again from unchanged sources. */
    internal const val REJECT_BACKOFF_MS = 6L * 3600_000L
    private fun markRejected(f: File) { try { f.writeText(System.currentTimeMillis().toString()) } catch (e: Exception) { /* the next run compiles again: harmless */ } }

    internal fun sane(fs: FilterSet, previousRules: Int): Boolean {
        val n = fs.meta.totalNetwork
        if (n < 20_000) return false
        return previousRules == 0 || n >= previousRules * 6 / 10
    }

    /** Null if the file plausibly is a filter list; otherwise why not (HTML error pages are the classic trap). */
    internal fun looksLikeAList(f: File): String? {
        if (!f.isFile || f.length() < 2_000) return "too small to be a list"
        val head = f.inputStream().use { i -> ByteArray(minOf(2048, f.length().toInt())).also { i.read(it) } }.toString(Charsets.ISO_8859_1).lowercase()
        if (head.contains("<html") || head.contains("<!doctype")) return "got a web page instead of a list"
        return null
    }

    /** ETag / Last-Modified per source id, one line each: `id<TAB>etag<TAB>lastModified`. */
    internal class Meta private constructor(private val file: File, private val map: MutableMap<String, Entry>) {
        class Entry(val etag: String?, val lastModified: String?)
        operator fun get(id: String): Entry? = map[id]
        operator fun set(id: String, e: Entry) { map[id] = e }
        fun save() {
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.writeText(map.entries.joinToString("\n") { (k, v) -> "$k\t${v.etag ?: ""}\t${v.lastModified ?: ""}" })
            Io.replaceFile(tmp, file)
        }

        companion object {
            fun load(file: File): Meta {
                val m = LinkedHashMap<String, Entry>()
                if (file.isFile) for (line in file.readLines()) {
                    val p = line.split('\t')
                    if (p.size == 3 && p[0].isNotEmpty()) m[p[0]] = Entry(p[1].ifEmpty { null }, p[2].ifEmpty { null })
                }
                return Meta(file, m)
            }
        }
    }
}
