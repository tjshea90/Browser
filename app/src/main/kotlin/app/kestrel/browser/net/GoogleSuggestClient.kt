package app.kestrel.browser.net

import android.os.SystemClock
import app.kestrel.browser.Io
import app.kestrel.core.url.GoogleSuggest
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadFactory
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/**
 * FAV1c (owner 2026-12-17): the searches Google suggests for what is typed so far ("comp" -> computers, composition notebook...), from Google's own suggestion service.
 *
 * Built so it can never slow anything else down:
 * - its own thread (normal priority, gone after 20 s idle), so it never waits behind the database lane, files or downloads, and they never wait behind it;
 * - at most one request in flight; a query that is no longer what the field shows when its turn comes is dropped without asking ("latest wins");
 * - short timeouts and a 64 KB cap on the answer; any failure (offline, slow, blocked, odd answer) just means no Google rows, never a message;
 * - a small memory cache (32 queries, 10 minutes): typing back and forth asks nothing again, and a longer query shows the rows of a shorter one that still fit at once.
 * Callers keep private tabs, the Settings switch and address-like text out ([GoogleSuggest.worthAsking]).
 * [lookup] and [ask] are called on the main thread; their answers come back on it.
 */
object GoogleSuggestClient {
    private const val TIMEOUT_MS = 2_500
    private const val MAX_BYTES = 64 * 1024
    private const val TTL_MS = 10 * 60_000L
    private const val CACHE = 32

    private class Hit(val at: Long, val list: List<String>)

    // main thread only
    private val cache = object : LinkedHashMap<String, Hit>(CACHE, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Hit>?) = size > CACHE
    }

    @Volatile private var wanted: String? = null

    private val worker = ThreadPoolExecutor(
        1, 1, 20, TimeUnit.SECONDS, LinkedBlockingQueue(),
        ThreadFactory { r -> Thread(r, "kestrel-suggest").apply { isDaemon = true } },
    ).also { it.allowCoreThreadTimeOut(true) }

    private fun key(q: String) = q.trim().lowercase()

    /** What is already known for [q]: its own answer, or a shorter query's rows that still begin with [q]; null when nothing fits (ask then). */
    fun lookup(q: String): List<String>? {
        val k = key(q)
        val now = SystemClock.uptimeMillis()
        cache[k]?.let { if (now - it.at < TTL_MS) return it.list }
        var best: String? = null
        for ((ck, hit) in cache) if (now - hit.at < TTL_MS && k.startsWith(ck) && (best == null || ck.length > best.length)) best = ck
        val b = best ?: return null
        val fit = cache[b]!!.list.filter { it.lowercase().startsWith(k) && it.lowercase() != k }
        return fit.ifEmpty { null }
    }

    /** True when [q] has its own fresh answer (no need to ask the network). */
    fun answered(q: String): Boolean = cache[key(q)]?.let { SystemClock.uptimeMillis() - it.at < TTL_MS } == true

    /** Forgets what is pending: the field emptied, the keyboard closed, a page opened. */
    fun cancel() { wanted = null }

    /** Asks Google for [q]; [done] runs on the main thread with the answer, only when it came back and [q] is still the latest ask. */
    fun ask(q: String, done: (List<String>) -> Unit) {
        val k = key(q)
        wanted = k
        worker.execute {
            if (wanted != k) return@execute
            val got = try { fetch(q) } catch (_: RuntimeException) { null }
            if (got == null) return@execute
            Io.ui {
                cache[k] = Hit(SystemClock.uptimeMillis(), got)
                if (wanted == k) done(got)
            }
        }
    }

    private fun fetch(q: String): List<String>? {
        var c: HttpURLConnection? = null
        val u = GoogleSuggest.url(q) ?: return null
        return try {
            c = (URL(u).openConnection() as HttpURLConnection).apply {
                connectTimeout = TIMEOUT_MS; readTimeout = TIMEOUT_MS
                useCaches = false
                instanceFollowRedirects = false
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "Kestrel") // AUD9 (K15): Android's default names the tablet's model and build to Google
            }
            if (c.responseCode != 200) return null
            val out = ByteArrayOutputStream(4096)
            c.inputStream.use { ins ->
                val buf = ByteArray(4096)
                while (true) {
                    val n = ins.read(buf); if (n < 0) break
                    out.write(buf, 0, n)
                    if (out.size() > MAX_BYTES) break
                }
            }
            GoogleSuggest.parse(String(out.toByteArray(), Charsets.UTF_8), q, GoogleSuggest.MAX)
        } catch (_: IOException) { null } finally { try { c?.disconnect() } catch (_: Throwable) {} }
    }
}
