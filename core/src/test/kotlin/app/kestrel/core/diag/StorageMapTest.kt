package app.kestrel.core.diag

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** ST1c (owner 2026-12-02: "Kestrel is getting huge, over 1gb"): the walk puts every byte of a tablet-shaped app into one group, names the biggest sites, and sends numbers only. */
class StorageMapTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun put(root: File, path: String, bytes: Int) { val f = File(root, path); f.parentFile.mkdirs(); f.writeBytes(ByteArray(bytes)) }

    /** A tree shaped like the tablet's: install folder, engine profile with site data, HTTP cache, tab previews, an update waiting. */
    private fun tablet(): Triple<File, File, File> {
        val code = tmp.newFolder("code"); val files = tmp.newFolder("files"); val cache = tmp.newFolder("cache")
        put(code, "base.apk", 100); put(code, "lib/arm/libxul.so", 300); put(code, "oat/arm/base.odex", 50); put(code, "stray.txt", 7)
        put(files, "mozilla/abc.default/storage/default/https+++claude.ai/idb/a.sqlite", 1000)
        put(files, "mozilla/abc.default/storage/default/https+++claude.ai^partitionKey=%28https%2Cexample.com%29/ls/data.sqlite", 10)
        put(files, "mozilla/abc.default/storage/default/https+++www.example.com+8443/cache/c", 70)
        put(files, "mozilla/abc.default/storage/default/moz-extension+++1234-uuid/idb/x", 5)
        put(files, "mozilla/abc.default/cookies.sqlite", 20)
        put(files, "updates/kestrel-g.apk", 500); put(files, "streams/1.d/seg0", 30)
        put(files, "lastlook/1.png", 5); put(files, "tabstate/1.json", 2); put(files, "session.txt", 3)
        put(cache, "abc.default/cache2/entries/AAAA", 2000); put(cache, "abc.default/cache2/doomed/BBBB", 40)
        put(cache, "thumbs/t1.png", 4); put(cache, "streams-private/9/seg", 6); put(cache, "profile-last.json.gz", 9)
        return Triple(code, files, cache)
    }

    @Test fun everyByteLandsInOneGroup() {
        val (code, files, cache) = tablet()
        val r = StorageMap.measure(code, files, cache)
        assertTrue(r.complete)
        assertEquals(100L, r.groups[StorageMap.APK]); assertEquals(300L, r.groups[StorageMap.LIB]); assertEquals(50L, r.groups[StorageMap.OAT])
        assertEquals("site data is everything under storage/", 1000L + 10 + 70 + 5, r.groups[StorageMap.SITE])
        assertEquals("the profile minus its site data", 20L, r.groups[StorageMap.PROFILE])
        assertEquals("entries and doomed both count: the folder, not only what is live", 2040L, r.groups[StorageMap.HTTP_CACHE])
        assertEquals("lastlook + tabstate + cache/thumbs", 5L + 2 + 4, r.groups[StorageMap.TABS])
        assertEquals(500L, r.groups[StorageMap.UPDATES]); assertEquals("files/streams only: a private download's staging (cache/streams-private) is never measured", 30L, r.groups[StorageMap.STREAMS])
        assertEquals("stray install-folder file + session.txt + profile-last.json.gz", 7L + 3 + 9, r.groups[StorageMap.OTHER])
        assertEquals("nothing is counted twice or left out", 100L + 300 + 50 + 7 + 1085 + 20 + 500 + 30 + 5 + 2 + 3 + 2000 + 40 + 4 + 9, r.total)
    }

    @Test fun sitesAreNamedByHostBiggestFirstAndAThirdPartyCountsUnderItsOwnHost() {
        val (code, files, cache) = tablet()
        val r = StorageMap.measure(code, files, cache)
        assertEquals(listOf("claude.ai" to 1010L, "www.example.com" to 70L, "an extension" to 5L), r.sites)
        assertEquals("only the first few", 2, StorageMap.measure(code, files, cache, topSites = 2).sites.size)
    }

    @Test fun theBiggestFoldersNameNoSite() {
        val (code, files, cache) = tablet()
        val r = StorageMap.measure(code, files, cache)
        assertEquals("the cache's profile folder is the biggest", 2040L, r.folders.first().second)
        assertTrue(r.folders.any { it.first == "cache/abc.default" } && r.folders.any { it.first == "cache/abc.default/cache2" })
        assertTrue(r.folders.any { it.first == "files/mozilla/abc.default/storage" && it.second == 1085L })
        assertTrue("no site name in a folder list: those go through the sites list", r.folders.none { it.first.contains("claude") || it.first.contains("example") })
    }

    @Test fun aHugeCacheStopsTheWalkAndSaysSo() {
        val (code, files, cache) = tablet()
        val r = StorageMap.measure(code, files, cache, maxEntries = 10)
        assertFalse(r.complete)
        assertTrue(r.entries <= 10)
    }

    @Test fun aMissingFolderIsJustZero() {
        val r = StorageMap.measure(null, File(tmp.root, "nope"), File(tmp.root, "nada"))
        assertEquals(0L, r.total); assertTrue(r.complete)
    }

    @Test fun folderLinksAreNotFollowed() {
        val (code, files, cache) = tablet()
        val loop = File(files, "updates/loop")
        try { java.nio.file.Files.createSymbolicLink(loop.toPath(), files.toPath()) } catch (e: Exception) { return } // a platform without links: nothing to prove
        val r = StorageMap.measure(code, files, cache)
        assertEquals("the loop adds nothing and does not hang", 500L, r.groups[StorageMap.UPDATES])
    }

    @Test fun siteLabelsReadLikeHosts() {
        assertEquals("claude.ai", StorageMap.siteLabel("https+++claude.ai"))
        assertEquals("www.example.com", StorageMap.siteLabel("https+++WWW.Example.com+8443"))
        assertEquals("claude.ai", StorageMap.siteLabel("https+++claude.ai^partitionKey=%28https%2Cexample.com%29"))
        assertEquals("an extension", StorageMap.siteLabel("moz-extension+++abc-def"))
        assertEquals("local files", StorageMap.siteLabel("file+++"))
        assertEquals("about+home", StorageMap.siteLabel("about+home"))
    }

    @Test fun theLiveNumbersAreMegabytesWithNoNamesAndGoStale() {
        val big = StorageMap.Result(mapOf(StorageMap.HTTP_CACHE to (500L shl 20), StorageMap.SITE to (30L shl 20), StorageMap.LIB to (131L shl 20)), listOf("claude.ai" to (20L shl 20)), emptyList(), 10, true)
        val enc = StorageMap.encode(big, at = 1_000L)
        val f = StorageMap.facts(enc, now = 1_000L + 2 * 3_600_000L, maxAgeMs = 72 * 3_600_000L)
        assertEquals(500L, f["stHttpCacheMb"]); assertEquals(30L, f["stSiteMb"]); assertEquals(131L, f["stLibMb"]); assertEquals(20L, f["stTopSiteMb"])
        assertEquals(2L, f["stAgeH"]); assertEquals(1L, f["stComplete"]); assertEquals(0L, f["stApkMb"])
        assertTrue("numbers only, and no key that could carry a site", f.keys.all { it.startsWith("st") && it.endsWith("Mb") || it == "stComplete" || it == "stAgeH" })
        assertFalse("the encoded line holds no host name", enc.contains("claude"))
        assertTrue("older than the limit: nothing is sent", StorageMap.facts(enc, now = 1_000L + 100 * 3_600_000L, maxAgeMs = 72 * 3_600_000L).isEmpty())
        assertTrue(StorageMap.facts(null, 5L, 10L).isEmpty()); assertTrue(StorageMap.facts("garbage", 5L, 10L).isEmpty())
    }

    @Test fun theScreenLineNamesSitesOnlyWhenAllowed() {
        val (code, files, cache) = tablet()
        val r = StorageMap.measure(code, files, cache)
        val with = StorageMap.describe(r, { "$it B" }, showSites = true)
        val without = StorageMap.describe(r, { "$it B" }, showSites = false)
        assertTrue(with.contains("biggest sites: claude.ai 1010 B"))
        assertFalse("while a private tab exists no site name is shown", without.contains("claude.ai") || without.contains("example.com"))
        assertTrue(without.contains("page cache 2040 B") && without.contains("compiled code 50 B") && without.contains("together"))
    }
}
