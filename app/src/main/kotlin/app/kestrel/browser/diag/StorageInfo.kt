package app.kestrel.browser.diag

import android.content.Context
import android.app.usage.StorageStatsManager
import android.os.storage.StorageManager
import android.provider.Settings
import app.kestrel.core.update.UpdateLogic
import java.io.File

/**
 * The numbers behind "the update will not install" (owner: updates never install over the old version): how much room the tablet has, how much Android's installer may use
 * (free space + caches it can clear - its reserve), and how big this app's own install, data and cache are. Read off the UI thread; shown in Diagnostics so a copied report has them.
 */
object StorageInfo {
    @Volatile var text: String = "Storage: (not read yet)"

    private const val KEY_PCT = "sys_storage_threshold_percentage"
    private const val KEY_MAX = "sys_storage_threshold_max_bytes"

    /**
     * Android's low-storage reserve by the framework's own rule (StorageManager.getStorageLowBytes): the smaller of [KEY_PCT] % of the storage and [KEY_MAX] bytes, else the system defaults
     * (5 % and 500 MiB). Reading these two global settings needs no permission. Measured on the emulator: research/ADB_FOR_THE_OWNER.md.
     */
    fun ruleReserve(ctx: Context, totalBytes: Long): Long {
        val cr = ctx.applicationContext.contentResolver
        val pct = try { Settings.Global.getInt(cr, KEY_PCT, UpdateLogic.DEFAULT_LOW_PERCENT) } catch (e: Exception) { UpdateLogic.DEFAULT_LOW_PERCENT }
        val max = try { Settings.Global.getLong(cr, KEY_MAX, UpdateLogic.DEFAULT_LOW_MAX_BYTES) } catch (e: Exception) { UpdateLogic.DEFAULT_LOW_MAX_BYTES }
        return UpdateLogic.lowReserve(totalBytes, pct, max)
    }

    /** What the two settings hold, for the Diagnostics line ("default" = not set, the system default applies). */
    private fun settingsNote(ctx: Context): String {
        val cr = ctx.applicationContext.contentResolver
        fun v(k: String) = try { Settings.Global.getString(cr, k) ?: "default" } catch (e: Exception) { "?" }
        return "$KEY_PCT=${v(KEY_PCT)}, $KEY_MAX=${v(KEY_MAX)}"
    }

    /**
     * Android's own "this much may still be allocated" (StorageManager.getAllocatableBytes, API 26, no permission): free space + the caches it may clear - its reserve, never below 0. -1 when it will not say.
     */
    fun allocatableBytes(ctx: Context): Long = try {
        val app = ctx.applicationContext
        val sm = app.getSystemService(StorageManager::class.java)
        sm.getAllocatableBytes(sm.getUuidForPath(app.filesDir))
    } catch (e: Exception) { -1L }

    /**
     * What Android keeps free after any install. Its own answer when that is informative ([free] - allocatable, with 0 < allocatable < [free]: the framework's own arithmetic, so a ROM that changed the
     * defaults is followed too), else the rule ([ruleReserve]). [free] = free + caches Android may clear (StorageStatsManager.getFreeBytes).
     */
    fun reserveBytes(ctx: Context, free: Long): Long {
        val rule = ruleReserve(ctx, ctx.applicationContext.filesDir.totalSpace)
        val alloc = allocatableBytes(ctx)
        return if (alloc in 1 until free) free - alloc else rule
    }

    fun read(ctx: Context) {
        val app = ctx.applicationContext
        val f = UpdateLogic::formatSize
        text = try {
            val dir = app.filesDir
            val sm = app.getSystemService(StorageManager::class.java)
            val installerFree = try { app.getSystemService(StorageStatsManager::class.java).getFreeBytes(sm.getUuidForPath(dir)) } catch (e: Exception) { -1L }
            val apk = File(app.applicationInfo.sourceDir).length()
            val libs = try { File(app.applicationInfo.nativeLibraryDir).listFiles()?.sumOf { it.length() } ?: 0L } catch (e: Exception) { 0L }
            val files = size(app.filesDir)
            val cache = size(app.cacheDir)
            val free = if (installerFree >= 0) installerFree else dir.usableSpace
            val rule = ruleReserve(app, dir.totalSpace)
            val alloc = allocatableBytes(app)
            val reserve = reserveBytes(app, free)
            "Storage: ${f(dir.usableSpace)} free of ${f(dir.totalSpace)}; free + caches Android can clear: ${if (installerFree >= 0) f(installerFree) else "?"}; Android says an app may still use ${if (alloc >= 0) f(alloc) else "?"} " +
                "(it keeps ${f(reserve)} free after an install: by its rule min(5 % of the storage, 500 MB) = ${f(rule)}; settings: ${settingsNote(app)}); " +
                "this app: package ${f(apk)} + unpacked libraries ${f(libs)} + data ${f(files)} + cache ${f(cache)}; an install or update needs free >= reserve + 2 x (package + libraries) + about 32 MB. " + updateVerdict(app, apk, libs, free, reserve)
        } catch (e: Exception) { "Storage: unavailable (${e.javaClass.simpleName})" }
    }

    /**
     * What an uninstall of this app hands back: [0] = package + unpacked libraries + optimised code + data + cache, [1] = the cache part of it. Android's own figures for this package
     * (an app may always ask about itself); zeros when it will not say.
     */
    fun ownFootprint(ctx: Context): LongArray = try {
        val app = ctx.applicationContext
        val sm = app.getSystemService(StorageManager::class.java)
        val st = app.getSystemService(StorageStatsManager::class.java).queryStatsForPackage(sm.getUuidForPath(app.filesDir), app.packageName, android.os.Process.myUserHandle())
        longArrayOf(st.appBytes + st.dataBytes, maxOf(st.cacheBytes, size(app.cacheDir))) // getDataBytes() already includes the cache; Android's cache figure lags (0 for a while after the engine filled it), the folder does not
    } catch (e: Exception) { longArrayOf(0L, 0L) }

    /** The same arithmetic as the Updates sheet, for an update the size of the installed package that is not downloaded yet: how far short the tablet is in place and after an uninstall. */
    private fun updateVerdict(app: Context, apk: Long, libs: Long, free: Long, reserve: Long): String {
        val f = UpdateLogic::formatSize
        val plan = UpdateLogic.storagePlan(apk, libs, (free - apk).coerceAtLeast(0L), reserve) // the download takes its room first
        val own = ownFootprint(app)
        val other = UpdateLogic.otherWayPlan(plan, own[0], apk, fileKept = false)
        return "An update of this size would need about ${f(plan.needDrop)} free: " + (if (plan.shortBy > 0) "this tablet is about ${f(plan.shortBy)} short" else "it fits") +
            "; uninstalling first would leave about ${f(other.freeAfter)} against ${f(other.need)} (" + (if (other.fits) "that works" else "still ${f(other.shortBy)} short") + ")."
    }

    /**
     * After the engine cleared its caches the entries it dropped sit in `cache2/doomed` (and `cache2/trash*`) until the engine's next start: nothing holds them open (checked with /proc/<pid>/fd on the
     * emulator: 48 MB doomed, no process with an open descriptor), they only wait. Unlinking them gives the room back now. Off the UI thread. Returns the bytes removed.
     */
    fun purgeDoomedCache(ctx: Context): Long {
        var freed = 0L
        val t0 = android.os.SystemClock.uptimeMillis()
        val stack = ArrayDeque<File>(); stack.add(ctx.applicationContext.cacheDir)
        var n = 0
        while (stack.isNotEmpty() && n < 100_000) {
            val d = stack.removeLast()
            // LAB5 (research/LAB5_STARTUP.md row 2): `cache2/entries` is the LIVE network cache (up to 512 MB = 10-40k files) and nothing in it is ever doomed. Listing it cost a readdir plus a stat per file on every
            // cold start, on the low-priority lane that competes with libxul paging in from the tablet's eMMC. Only `cache2/doomed` and `cache2/trash*` hold what this function removes.
            if (d.name == "entries" && d.parentFile?.name == "cache2") continue
            n++
            val kids = d.listFiles() ?: continue
            val doomedHere = d.parentFile?.name == "cache2" && (d.name == "doomed" || d.name.startsWith("trash"))
            for (k in kids) {
                if (k.isDirectory) { stack.add(k); continue }
                if (doomedHere) { val len = k.length(); if (k.delete()) freed += len }
            }
        }
        val took = android.os.SystemClock.uptimeMillis() - t0
        if (took >= 20 || freed > 0) Health.log("storage", "purge-doomed", "dirs=$n freed=${freed}B took=${took}ms") // the lab and the owner's Diagnostics can see what the walk costs
        return freed
    }

    // ---- ST1c (owner 2026-12-02: "Kestrel is getting huge, over 1gb"): where the bytes are, by folder (core StorageMap; research/STORAGE_1GB_2026-12-02.md)

    @Volatile private var map: app.kestrel.core.diag.StorageMap.Result? = null
    @Volatile private var mapAt = 0L
    private const val MAP_KEY = "stmap"
    private const val MAP_MAX_AGE_MS = 72L * 3_600_000L

    /**
     * One walk of the install folder, files/ and cache/ (a few thousand to some tens of thousands of entries: off the UI thread, about once a day from the storage tidy and whenever Diagnostics opens). Keeps the
     * answer for the screen and writes the numbers (no site names) for the live diagnostics. Never throws.
     */
    fun readMap(ctx: Context): app.kestrel.core.diag.StorageMap.Result? = try {
        val app = ctx.applicationContext
        val t0 = android.os.SystemClock.uptimeMillis()
        val code = try { File(app.applicationInfo.sourceDir).parentFile } catch (e: Exception) { null }
        val r = app.kestrel.core.diag.StorageMap.measure(code, app.filesDir, app.cacheDir)
        map = r; mapAt = System.currentTimeMillis()
        try { app.getSharedPreferences("kestrel_tidy", Context.MODE_PRIVATE).edit().putString(MAP_KEY, app.kestrel.core.diag.StorageMap.encode(r, mapAt)).apply() } catch (e: Exception) { /* the screen still has it */ }
        Health.log("storage", "map", "total=${r.total shr 20}MB cache=${(r.groups[app.kestrel.core.diag.StorageMap.HTTP_CACHE] ?: 0L) shr 20}MB site=${(r.groups[app.kestrel.core.diag.StorageMap.SITE] ?: 0L) shr 20}MB entries=${r.entries} took=${android.os.SystemClock.uptimeMillis() - t0}ms")
        r
    } catch (e: Exception) { null }

    /** The Diagnostics line. Site names only while [showSites] (the caller says no while a private tab exists). */
    fun mapText(showSites: Boolean): String {
        val r = map ?: return "Where the storage goes: (not read yet: it is read when this screen opens and about once a day)"
        return app.kestrel.core.diag.StorageMap.describe(r, UpdateLogic::formatSize, showSites) + " (read " + java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.US).format(java.util.Date(mapAt)) + ")"
    }

    /** The numbers the live diagnostics may carry (megabytes per group, no names), from the last walk of the past three days; empty when there is none. */
    fun mapFacts(ctx: Context): Map<String, Long> = try {
        app.kestrel.core.diag.StorageMap.facts(ctx.applicationContext.getSharedPreferences("kestrel_tidy", Context.MODE_PRIVATE).getString(MAP_KEY, null), System.currentTimeMillis(), MAP_MAX_AGE_MS)
    } catch (e: Exception) { emptyMap() }

    /** Bytes in the app's cache directory (the engine's network and image caches, previews): what "Clear cache" can give back. Off the UI thread. */
    fun cacheBytes(ctx: Context): Long = size(ctx.applicationContext.cacheDir)

    private fun size(d: File): Long {
        var sum = 0L
        val stack = ArrayDeque<File>(); stack.add(d)
        var n = 0
        while (stack.isNotEmpty() && n < 200_000) {
            val x = stack.removeLast(); n++
            val kids = x.listFiles() ?: continue
            for (k in kids) if (k.isDirectory) stack.add(k) else sum += k.length()
        }
        return sum
    }
}
