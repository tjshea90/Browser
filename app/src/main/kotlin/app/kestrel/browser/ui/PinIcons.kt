package app.kestrel.browser.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import app.kestrel.browser.Io
import app.kestrel.core.home.Pins
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * FAV1b: the small pictures on the pinned-site tiles. The site's own touch icon (or its favicon) is fetched ONCE when a site is pinned, on the
 * network lane (never the UI thread), at most [MAX_BYTES], decoded small and kept as a [PX] px PNG in the app's files; Home draws a coloured
 * letter until it is there. Nothing is fetched for a private tab, and a site that has no usable icon is marked so it is never asked again.
 * Bitmaps in memory: one per pinned host, [PX] x [PX] (about 37 KB each, 5 at most).
 */
object PinIcons {
    const val PX = 96
    private const val MAX_BYTES = 300 * 1024
    private const val TIMEOUT_MS = 6000

    private val mem = HashMap<String, Bitmap>()     // UI thread only
    private val tried = HashSet<String>()           // UI thread only: hosts asked for in this process (one fetch per host per app start)
    /** AUD9 (K14): UI thread only: a host whose fetch found no connection may be asked again after this uptime (a pin added while the hotspot was down got its icon only after a restart, and keep-ready holds the process for an hour). */
    private val retryAt = HashMap<String, Long>()
    private const val RETRY_MS = 120_000L

    private fun dir(ctx: Context) = File(ctx.filesDir, "pin-icons")

    /** The icons already in memory for these pins, by icon key (UI thread). */
    fun cached(pins: List<app.kestrel.core.home.Pin>): Map<String, Bitmap> {
        val out = HashMap<String, Bitmap>()
        for (p in pins) mem[Pins.iconKey(p.url)]?.let { out[Pins.iconKey(p.url)] = it }
        return out
    }

    /**
     * Reads from disk the icons not yet in memory (IO lane) and, when [mayFetch], fetches the ones that have neither a file nor a "none" mark
     * (network lane), once per host per app start. [changed] runs on the UI thread each time a new icon is ready.
     */
    fun ensure(ctx: Context, pins: List<app.kestrel.core.home.Pin>, mayFetch: Boolean, changed: () -> Unit) {
        val app = ctx.applicationContext
        val want = pins.map { Pins.iconKey(it.url) to it.url }.filter { !mem.containsKey(it.first) }.distinctBy { it.first }
        if (want.isEmpty()) return
        Io.exec {
            val d = dir(app)
            val loaded = HashMap<String, Bitmap>()
            val missing = ArrayList<Pair<String, String>>()
            for ((key, url) in want) {
                val f = File(d, key)
                if (f.isFile) {
                    val b = BitmapFactory.decodeFile(f.path)
                    if (b != null) loaded[key] = b else f.delete()
                } else if (!File(d, "$key.none").exists()) missing.add(key to url)
            }
            Io.ui {
                if (loaded.isNotEmpty()) { mem.putAll(loaded); changed() }
                if (!mayFetch) return@ui
                for ((key, url) in missing) {
                    if ((retryAt[key] ?: 0L) > android.os.SystemClock.uptimeMillis()) continue
                    if (!tried.add(key)) continue
                    Io.net {
                        when (val r = fetch(url)) {
                            // AUD9 (K14): forget() drops the key from [tried]: an answer that comes back for a pin removed meanwhile is dropped, so its icon cannot come back
                            is Got.Ok -> Io.ui {
                                if (!tried.contains(key)) return@ui
                                mem[key] = r.bmp; changed()
                                Io.exec { save(app, key, r.bmp) }   // files belong on the IO lane, not the network lane
                            }
                            Got.None -> Io.ui { if (tried.contains(key)) Io.exec { mark(app, key) } }
                            Got.Offline -> Io.ui { if (tried.remove(key)) retryAt[key] = android.os.SystemClock.uptimeMillis() + RETRY_MS }  // asked again the next time Home shows its pins, 2 minutes on at the earliest
                        }
                    }
                }
            }
        }
    }

    /** A pin's address changed or it was removed: its old icon goes (from memory and disk) unless another pin of the same host still uses it. */
    fun forget(ctx: Context, oldUrl: String, stillPinned: List<app.kestrel.core.home.Pin>) {
        val key = Pins.iconKey(oldUrl)
        if (stillPinned.any { Pins.iconKey(it.url) == key }) return
        mem.remove(key); tried.remove(key); retryAt.remove(key)
        val app = ctx.applicationContext
        Io.exec { File(dir(app), key).delete(); File(dir(app), "$key.none").delete() }
    }

    private sealed class Got { class Ok(val bmp: Bitmap) : Got(); object None : Got(); object Offline : Got() }
    private fun fetch(pageUrl: String): Got {
        var offline = false
        for (u in Pins.iconCandidates(pageUrl)) {
            when (val r = fetchOne(u)) {
                is Got.Ok -> return r
                Got.Offline -> offline = true
                Got.None -> {}
            }
        }
        return if (offline) Got.Offline else Got.None
    }

    private fun fetchOne(u: String): Got {
        var c: HttpURLConnection? = null
        try {
            c = (URL(u).openConnection() as HttpURLConnection).apply {
                connectTimeout = TIMEOUT_MS; readTimeout = TIMEOUT_MS
                instanceFollowRedirects = true
                useCaches = false
                setRequestProperty("Accept", "image/png,image/x-icon,image/*;q=0.8")
                setRequestProperty("User-Agent", "Kestrel") // AUD9 (K15): Android's default names the tablet's model and build to every pinned site
            }
            val code = c.responseCode
            if (code >= 500 || code == 408 || code == 429) return Got.Offline   // the site is having a bad moment (or asks us to slow down, AUD9 K14): ask again later, never "no icon" for good
            if (code !in 200..299) return Got.None
            if (c.contentLengthLong > MAX_BYTES) return Got.None
            val bytes = c.inputStream.use { ins ->
                val out = ByteArrayOutputStream(16 * 1024)
                val buf = ByteArray(8192)
                while (true) {
                    val n = ins.read(buf); if (n < 0) break
                    out.write(buf, 0, n)
                    if (out.size() > MAX_BYTES) return Got.None
                }
                out.toByteArray()
            }
            val bmp = decodeSmall(bytes) ?: return Got.None
            return Got.Ok(bmp)
        } catch (e: java.io.IOException) {
            return Got.Offline
        } catch (e: RuntimeException) {
            return Got.None
        } finally {
            try { c?.disconnect() } catch (e: Exception) {}
        }
    }

    private fun decodeSmall(bytes: ByteArray): Bitmap? {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
        val w = o.outWidth; val h = o.outHeight
        if (w < 12 || h < 12 || w > 4096 || h > 4096) return null // nothing, a 1x1 pixel, or a picture far too big to be an icon
        var sample = 1
        while (minOf(w, h) / (sample * 2) >= PX) sample *= 2
        val d = BitmapFactory.Options().apply { inSampleSize = sample; inPreferredConfig = Bitmap.Config.ARGB_8888 }
        val b = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, d) ?: return null
        val big = maxOf(b.width, b.height)
        if (big <= PX) return b
        val s = PX.toFloat() / big
        val out = Bitmap.createScaledBitmap(b, (b.width * s).toInt().coerceAtLeast(1), (b.height * s).toInt().coerceAtLeast(1), true)
        if (out !== b) b.recycle()
        return out
    }

    private fun save(ctx: Context, key: String, bmp: Bitmap) {
        try {
            val d = dir(ctx); d.mkdirs()
            val tmp = File(d, "$key.tmp")
            tmp.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            if (!tmp.renameTo(File(d, key))) tmp.delete()
        } catch (e: Exception) { /* the letter tile stays: nothing else depends on this file */ }
    }

    private fun mark(ctx: Context, key: String) {
        try { val d = dir(ctx); d.mkdirs(); File(d, "$key.none").writeText("") } catch (e: Exception) {}
    }
}
