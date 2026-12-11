package app.kestrel.browser.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.os.Build
import app.kestrel.browser.web.Tab
import java.io.File

/**
 * Page previews for the tab grid. A preview is a ~240 px wide RGB_565 bitmap (about 150 KB) kept on the tab; regular tabs also keep a lossy WebP in the
 * cache directory (about 10 KB) so the grid is not empty after a restart. A private tab's preview lives in memory only and dies with the tab.
 */
object ThumbStore {
    const val WIDTH = 240
    private const val MAX_IN_MEMORY = 20

    /** Width of the picture BackPictures keeps (the tab-grid preview is [WIDTH]). */
    const val BACK_WIDTH = 480

    private fun scaleTo(src: Bitmap, width: Int): Bitmap? = try {
        if (src.width <= 0 || src.height <= 0) null else {
            val h = (src.height.toLong() * width / src.width).toInt().coerceAtLeast(1)
            // AUD9 R3-11: drawn straight into the RGB_565 bitmap with the same smoothing (it was a full-colour scaled copy first, then a second copy)
            val out = Bitmap.createBitmap(width, h, Bitmap.Config.RGB_565)
            Canvas(out).drawBitmap(src, null, Rect(0, 0, width, h), Paint(Paint.FILTER_BITMAP_FLAG))
            out
        }
    } catch (e: Throwable) { null }

    /** Scale a full-size capture down to a preview (call off the UI thread). The capture is recycled. */
    fun shrink(full: Bitmap): Bitmap? = try { scaleTo(full, WIDTH) } finally { if (!full.isRecycled) full.recycle() }

    /** One capture, two sizes (call off the UI thread; the capture is recycled): the grid preview and the [BACK_WIDTH] picture for Back. The small one is made from the big one. */
    fun shrinkWithPicture(full: Bitmap): Pair<Bitmap?, Bitmap?> {
        val big = try { scaleTo(full, BACK_WIDTH) } finally { if (!full.isRecycled) full.recycle() }
        return Pair(if (big != null) scaleTo(big, WIDTH) else null, big)
    }

    private fun dir(ctx: Context) = File(ctx.cacheDir, "thumbs")

    /** TP1: the preview is stored WITH the page it was taken for (a small text file beside it): a preview whose page is not the tab's page is never shown. */
    @Suppress("DEPRECATION")
    fun save(ctx: Context, id: Long, bmp: Bitmap, page: String) {
        if (page.isEmpty()) return
        try {
            val d = dir(ctx); d.mkdirs()
            // AUD9 R3-11: both files are written beside the real ones and moved in place; the old page record goes first, so a crash half way leaves a preview without its record,
            // which load() never shows (it was: a new picture beside the old page's record)
            val webTmp = File(d, "$id.webp.tmp"); val pageTmp = File(d, "$id.page.tmp")
            webTmp.outputStream().use {
                bmp.compress(if (Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP, 60, it)
            }
            pageTmp.writeText(page)
            File(d, "$id.page").delete()
            if (!webTmp.renameTo(File(d, "$id.webp")) || !pageTmp.renameTo(File(d, "$id.page"))) { webTmp.delete(); pageTmp.delete() }
        } catch (e: Exception) { /* a missing preview is harmless */ }
    }

    /** The stored preview of tab [id] when it was taken for the page the tab is on now ([nowUrl]); otherwise null and the stale files are deleted. */
    fun load(ctx: Context, id: Long, nowUrl: String): Bitmap? = try {
        val f = File(dir(ctx), "$id.webp")
        val rec = File(dir(ctx), "$id.page")
        if (!f.isFile) null
        else if (!app.kestrel.core.ui.ThumbRule.stillShows(try { if (rec.isFile) rec.readText() else null } catch (e: Exception) { null }, nowUrl)) { delete(ctx, id); null }
        else BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.RGB_565 })
    } catch (e: Throwable) { null }

    fun delete(ctx: Context, id: Long) { try { File(dir(ctx), "$id.webp").delete(); File(dir(ctx), "$id.page").delete() } catch (e: Exception) { /* ignore */ } }

    fun clearAll(ctx: Context) { try { dir(ctx).listFiles()?.forEach { it.delete() } } catch (e: Exception) { /* ignore */ } }

    /** Only the previews of [keep] stay: the preview of a tab that no longer exists goes (AO4). */
    fun retain(ctx: Context, keep: Set<Long>) {
        try {
            for (f in dir(ctx).listFiles() ?: return) {
                val id = f.name.substringBefore('.').toLongOrNull()
                if (id == null || id !in keep) f.delete()
            }
        } catch (e: Exception) { /* ignore */ }
    }

    /** Keep at most [MAX_IN_MEMORY] previews in RAM: the oldest ones (except [keep]) are dropped; they reload from disk when the grid needs them. */
    fun trim(tabs: List<Tab>, keep: Tab?) {
        val have = tabs.filter { it.thumb != null && it !== keep }
        val kept = if (keep?.thumb != null) 1 else 0
        if (have.size + kept <= MAX_IN_MEMORY) return
        // AUD9 R3-11: exactly down to the limit (it dropped one more than needed when the kept tab had no preview)
        for (t in have.sortedBy { it.thumbAt }.take(have.size + kept - MAX_IN_MEMORY)) t.thumb = null
    }
}
