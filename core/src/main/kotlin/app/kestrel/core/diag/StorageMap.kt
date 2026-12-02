package app.kestrel.core.diag

import java.io.File
import java.nio.file.Files

/**
 * ST1c (owner 2026-12-02: "Kestrel is getting huge, over 1gb of storage space. Figure out why"): where the bytes of this app are, grouped. The Diagnostics "Storage" line only had four numbers (package, libraries,
 * data, cache), which could not say what the 500 MB of "cache" or the rest of "data" was, and nothing about compiled code or site data was ever measured (research/STORAGE_1GB_2026-12-02.md).
 *
 * One walk of three folders: [code] (the install folder: package, `lib/`, `oat/`), the app's `files/` and `cache/`. Pure java.io so it is tested with temporary folders. It only lists and reads sizes (never opens
 * a file), skips links, and stops after [maxEntries] entries so a huge cache can never make it run long (the answer then says it is incomplete).
 * Site NAMES stay inside [Result.sites] for the on-device screen; [facts] carries numbers only and is what the live diagnostics send.
 */
object StorageMap {
    const val APK = "apk"
    const val LIB = "lib"
    const val OAT = "oat"
    const val SITE = "site"
    const val PROFILE = "profile"
    const val HTTP_CACHE = "httpCache"
    const val TABS = "tabs"
    const val UPDATES = "updates"
    const val STREAMS = "streams"
    const val OTHER = "other"

    /** The order they are shown in. */
    val GROUPS = listOf(APK, LIB, OAT, SITE, PROFILE, HTTP_CACHE, TABS, UPDATES, STREAMS, OTHER)

    /** [groups] bytes per group, [sites] bytes per site (host, biggest first), [folders] the biggest folders (path under the app, bytes), [entries] how many files and folders were looked at, [complete] false when the walk stopped early. */
    class Result(val groups: Map<String, Long>, val sites: List<Pair<String, Long>>, val folders: List<Pair<String, Long>>, val entries: Int, val complete: Boolean) {
        val total: Long get() = groups.values.sum()
    }

    fun measure(code: File?, files: File, cache: File, maxEntries: Int = 400_000, topSites: Int = 6, topFolders: Int = 10): Result {
        val w = Walk(maxEntries)
        if (code != null) w.root("code", code, OTHER)
        w.root("files", files, OTHER)
        w.root("cache", cache, OTHER)
        val sites = w.sites.entries.sortedByDescending { it.value }.take(topSites).map { it.key to it.value }
        val folders = w.folders.entries.sortedByDescending { it.value }.take(topFolders).map { it.key to it.value }
        val groups = LinkedHashMap<String, Long>()
        for (g in GROUPS) groups[g] = w.groups[g] ?: 0L
        return Result(groups, sites, folders, w.seen, w.complete)
    }

    private class Walk(val max: Int) {
        var seen = 0
        var complete = true
        val groups = HashMap<String, Long>()
        val sites = HashMap<String, Long>()
        val folders = HashMap<String, Long>()

        fun root(name: String, dir: File, group: String) { walk(dir, listOf(name), group) }

        private fun walk(d: File, rel: List<String>, group: String): Long {
            val kids = try { d.listFiles() } catch (e: SecurityException) { null } ?: return 0L
            var sum = 0L
            for (k in kids) {
                if (seen >= max) { complete = false; break }
                seen++
                val isDir = k.isDirectory
                if (isDir && (try { Files.isSymbolicLink(k.toPath()) } catch (e: Exception) { true })) continue // a folder link could loop; a file link only costs its own length (the engine's `lock` link points nowhere: 0)
                val r = rel + k.name
                if (r.size == 2 && r[0] == "cache" && r[1] == "streams-private") continue // PV1: what a private download staged is neither measured nor remembered (the app wipes it at every start)
                if (isDir) {
                    val g = groupOf(group, r, true)
                    val size = walk(k, r, g)
                    sum += size
                    if (g == SITE) siteAdd(r, size)
                    if (wanted(r)) folders[r.joinToString("/")] = size
                } else {
                    val n = k.length()
                    val g = groupOf(group, r, false)
                    groups[g] = (groups[g] ?: 0L) + n
                    sum += n
                }
            }
            return sum
        }

        /** A folder directly under `storage/default` is one site (`https+++claude.ai`, or with a partition key when it is a third party inside another site). */
        private fun siteAdd(r: List<String>, size: Long) {
            val n = r.size
            if (n >= 3 && r[n - 2] == "default" && r[n - 3] == "storage") { val h = siteLabel(r[n - 1]); sites[h] = (sites[h] ?: 0L) + size }
        }

        /** The folders worth listing: the first level under each root, the engine profile's own folders, the cache's profile folders (no site names: those are in [sites]). */
        private fun wanted(r: List<String>): Boolean = r.size == 2 || (r[0] == "files" && r.size == 4 && r[1] == "mozilla") || (r[0] == "cache" && r.size == 3)
    }

    /** The group of a file or folder at [rel] (root name first) when its parent was in [parent]; most things inherit. */
    internal fun groupOf(parent: String, rel: List<String>, isDir: Boolean): String {
        val n = rel.size
        return when (rel[0]) {
            "code" -> when {
                n == 2 && isDir && rel[1] == "lib" -> LIB
                n == 2 && isDir && rel[1] == "oat" -> OAT
                n == 2 && !isDir && rel[1].endsWith(".apk") -> APK
                n == 2 -> OTHER
                else -> parent
            }
            "files" -> when {
                n == 2 && isDir && rel[1] == "mozilla" -> PROFILE
                n == 2 && isDir && rel[1] == "updates" -> UPDATES
                n == 2 && isDir && rel[1] == "streams" -> STREAMS
                n == 2 && isDir && (rel[1] == "lastlook" || rel[1] == "tabstate") -> TABS
                n == 2 -> OTHER
                n >= 4 && isDir && rel[1] == "mozilla" && rel[n - 1] == "storage" -> SITE
                else -> parent
            }
            "cache" -> when {
                isDir && rel[n - 1] == "cache2" -> HTTP_CACHE
                n == 2 && isDir && rel[1] == "thumbs" -> TABS
                n == 2 -> OTHER
                else -> parent
            }
            else -> parent
        }
    }

    /** The host of an engine storage folder name: `https+++claude.ai` -> claude.ai, `https+++host+8443` -> host, a partition key (`^partitionKey=...`) is dropped; an extension or a non-web folder gets a plain label. */
    fun siteLabel(folder: String): String {
        val noKey = folder.substringBefore('^')
        val scheme = noKey.substringBefore("+++", "")
        val rest = noKey.substringAfter("+++", "")
        return when {
            scheme == "moz-extension" -> "an extension"
            (scheme == "http" || scheme == "https") && rest.isNotEmpty() -> rest.substringBefore('+').lowercase()
            scheme == "file" -> "local files"
            else -> noKey.take(40)
        }
    }

    // ---- what is kept between runs and what the live diagnostics may carry (numbers only)

    private const val MB = 1L shl 20

    /** `apk=123;lib=456;...;sites=12;topsite=789;at=1700000000000` (bytes): small enough for one preference. */
    fun encode(r: Result, at: Long): String {
        val b = StringBuilder()
        for ((g, v) in r.groups) b.append(g).append('=').append(v).append(';')
        b.append("sites=").append(r.sites.size).append(";topsite=").append(r.sites.firstOrNull()?.second ?: 0L).append(";complete=").append(if (r.complete) 1 else 0).append(";at=").append(at)
        return b.toString()
    }

    /** The numbers for the live diagnostics: `stApkMb`, `stLibMb`, `stOatMb`, `stSiteMb`, `stProfileMb`, `stHttpCacheMb`, `stTabsMb`, `stUpdatesMb`, `stStreamsMb`, `stOtherMb`, `stTopSiteMb`, `stComplete`, `stAgeH`. Empty when [encoded] is missing or older than [maxAgeMs]. */
    fun facts(encoded: String?, now: Long, maxAgeMs: Long): Map<String, Long> {
        if (encoded.isNullOrEmpty()) return emptyMap()
        val m = HashMap<String, Long>()
        for (part in encoded.split(';')) { val i = part.indexOf('='); if (i > 0) part.substring(i + 1).toLongOrNull()?.let { m[part.substring(0, i)] = it } }
        val at = m["at"] ?: return emptyMap()
        if (now < at || now - at > maxAgeMs) return emptyMap()
        val out = LinkedHashMap<String, Long>()
        for (g in GROUPS) out["st" + g.replaceFirstChar { it.uppercase() } + "Mb"] = (m[g] ?: 0L) / MB
        out["stTopSiteMb"] = (m["topsite"] ?: 0L) / MB
        out["stComplete"] = m["complete"] ?: 1L
        out["stAgeH"] = (now - at) / 3_600_000L
        return out
    }

    /** The on-device lines (they may name sites: the caller drops [sites] while a private tab exists). */
    fun describe(r: Result, f: (Long) -> String, showSites: Boolean): String {
        val label = mapOf(APK to "package", LIB to "unpacked libraries", OAT to "compiled code", SITE to "site data", PROFILE to "engine profile", HTTP_CACHE to "page cache",
            TABS to "tab previews", UPDATES to "update files", STREAMS to "video parts", OTHER to "other")
        val b = StringBuilder("Where the storage goes: ")
        b.append(GROUPS.joinToString(", ") { (label[it] ?: it) + " " + f(r.groups[it] ?: 0L) }).append("; together ").append(f(r.total))
        if (!r.complete) b.append(" (stopped after ${r.entries} entries: the real total is higher)")
        if (showSites && r.sites.isNotEmpty()) b.append("; biggest sites: ").append(r.sites.joinToString(", ") { it.first + " " + f(it.second) })
        if (r.folders.isNotEmpty()) b.append("; biggest folders: ").append(r.folders.joinToString(", ") { it.first + " " + f(it.second) })
        return b.toString()
    }
}
