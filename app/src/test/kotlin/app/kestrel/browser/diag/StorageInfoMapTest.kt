package app.kestrel.browser.diag

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

/** ST1c (owner 2026-12-02: "Kestrel is getting huge, over 1gb"): the app walks its own folders, shows the groups on the Diagnostics screen and hands the live diagnostics megabytes with no names. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class StorageInfoMapTest {
    private val ctx get() = RuntimeEnvironment.getApplication()
    private val made = ArrayList<File>()

    private fun put(root: File, path: String, mb: Int) { val f = File(root, path); f.parentFile.mkdirs(); f.writeBytes(ByteArray(mb shl 20)); made.add(f) }

    @Before fun setUp() {
        put(ctx.cacheDir, "prof.default/cache2/entries/AAAA", 3)
        put(ctx.filesDir, "mozilla/prof.default/storage/default/https+++claude.ai/idb/a.sqlite", 2)
        put(ctx.filesDir, "updates/kestrel-g.apk", 1)
        ctx.getSharedPreferences("kestrel_tidy", android.content.Context.MODE_PRIVATE).edit().remove("stmap").commit()
    }

    @After fun tearDown() { made.forEach { it.delete() }; File(ctx.cacheDir, "prof.default").deleteRecursively(); File(ctx.filesDir, "mozilla").deleteRecursively(); File(ctx.filesDir, "updates").deleteRecursively() }

    @Test fun theWalkSplitsTheAppAndKeepsNumbersForTheLiveDiagnostics() {
        val r = StorageInfo.readMap(ctx)!!
        assertEquals(3L shl 20, r.groups["httpCache"]); assertEquals(2L shl 20, r.groups["site"]); assertEquals(1L shl 20, r.groups["updates"])
        val f = StorageInfo.mapFacts(ctx)
        assertEquals(3L, f["stHttpCacheMb"]); assertEquals(2L, f["stSiteMb"]); assertEquals(1L, f["stUpdatesMb"]); assertEquals(2L, f["stTopSiteMb"])
        assertTrue("numbers only: no key or value can carry a site name", f.keys.all { it.startsWith("st") })
    }

    @Test fun theScreenNamesSitesOnlyWhenNoPrivateTabExists() {
        StorageInfo.readMap(ctx)
        assertTrue(StorageInfo.mapText(showSites = true).contains("claude.ai"))
        assertFalse(StorageInfo.mapText(showSites = false).contains("claude.ai"))
        assertTrue(StorageInfo.mapText(showSites = false).startsWith("Where the storage goes: "))
    }

    @Test fun noWalkYetMeansNoNumbersAreSent() {
        assertTrue(StorageInfo.mapFacts(ctx).isEmpty())
    }
}
