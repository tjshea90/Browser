package app.kestrel.core.account

import app.kestrel.core.download.Clock
import app.kestrel.core.download.Config
import app.kestrel.core.download.DlState
import app.kestrel.core.download.DownloadView
import app.kestrel.core.download.Engine
import app.kestrel.core.download.FakeNet
import app.kestrel.core.download.FakeServer
import app.kestrel.core.download.FakeSinks
import app.kestrel.core.download.FakeStore
import app.kestrel.core.download.FetchRequest
import app.kestrel.core.download.FetchResponse
import app.kestrel.core.download.Fetcher
import app.kestrel.core.download.HandedFetcher
import app.kestrel.core.download.HandedStreams
import app.kestrel.core.download.Source
import app.kestrel.core.download.testBytes
import app.kestrel.core.media.FakeCdn
import app.kestrel.core.media.MemStreamStore
import app.kestrel.core.media.StreamEngine
import app.kestrel.core.media.StreamSource
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors

/** ACC1: a download started from an account's tab asks with that account's login on EVERY request (the playlist, the key, every part, after a restart of the app), and an ordinary one with none. */
class AccountDownloadTest {
    private val green = "ab12cd34ef56"
    private val blue = "bb12cd34ef56"
    private val stops = ArrayList<() -> Unit>()
    @After fun cleanup() = stops.forEach { it() }

    /** Which account each request named. */
    private class Asked(private val real: Fetcher) : Fetcher {
        val accounts = CopyOnWriteArrayList<String?>()
        override val probeWindow get() = real.probeWindow
        override val windowBytes get() = real.windowBytes
        override fun open(req: FetchRequest): FetchResponse { accounts.add(req.account); return real.open(req) }
    }

    private fun cfg() = Config(maxActive = 2, maxConnsPerDownload = 3, maxConnsTotal = 6, windowBytes = 1L shl 20, minGrowRemaining = 1L shl 18, minGrowEtaSec = 0, rampMs = 0, evalMs = 25, growGain = 0.0,
        checkpointMs = 20, checkpointBytes = 1L shl 18, stallMs = 60_000, backoffBaseMs = 1, backoffCapMs = 4)

    private fun control() = Executors.newSingleThreadExecutor { r -> Thread(r, "test-control").also { it.isDaemon = true } }.also { e -> stops.add { e.shutdownNow() } }
    private fun ticker(tick: () -> Unit) {
        val t = Thread { while (true) { tick(); try { Thread.sleep(20) } catch (e: InterruptedException) { return@Thread } } }.also { it.isDaemon = true; it.start() }
        stops.add { t.interrupt() }
    }

    private fun await(what: String, view: () -> DownloadView?, p: (DownloadView?) -> Boolean): DownloadView {
        val end = System.currentTimeMillis() + 90_000
        while (System.currentTimeMillis() < end) { val v = view(); if (p(v)) return v!!; Thread.sleep(5) }
        throw AssertionError("timeout waiting for $what; last=${view()?.state} ${view()?.reason} ${view()?.done}")
    }

    @Test(timeout = 200_000) fun aFileIsAskedForWithTheAccountAlsoAfterTheAppWasEnded() {
        val data = testBytes(3 shl 20)
        val server = FakeServer(data).also { it.chunkDelayMs = 4 }
        val sinks = FakeSinks(); val store = FakeStore()
        val first = Asked(server)
        val e1 = Engine({ first }, sinks, store, FakeNet(), control(), Clock.System, cfg()); ticker(e1::tick)
        val id = e1.enqueue(Source("https://files.test/a.bin", account = green))
        await("some of it saved", { e1.view(id) }) { it != null && it.done > 300_000 }
        val until = System.currentTimeMillis() + 30_000
        while ((store.rows[id]?.done ?: 0L) == 0L && System.currentTimeMillis() < until) Thread.sleep(5)
        assertEquals("the stored row knows the account", green, store.rows[id]!!.account)
        e1.pause(id)
        await("a stop", { e1.view(id) }) { it?.state == DlState.PAUSED_USER }
        val second = Asked(server.also { it.chunkDelayMs = 0 })
        val e2 = Engine({ second }, sinks, store, FakeNet(), control(), Clock.System, cfg()); ticker(e2::tick)
        e2.restore(); e2.resume(id)
        val v = await("the rest", { e2.view(id) }) { it?.state == DlState.COMPLETED }
        assertArrayEquals(data, sinks.sinks[v.destUri]!!.bytes)
        assertTrue(first.accounts.isNotEmpty() && second.accounts.isNotEmpty())
        assertEquals("every request", setOf<String?>(green), (first.accounts + second.accounts).toSet())
    }

    @Test(timeout = 200_000) fun anOrdinaryDownloadNamesNoAccount() {
        val a = Asked(FakeServer(testBytes(500_000)))
        val e = Engine({ a }, FakeSinks(), FakeStore(), FakeNet(), control(), Clock.System, cfg()); ticker(e::tick)
        val id = e.enqueue(Source("https://files.test/b.bin"))
        await("it", { e.view(id) }) { it?.state == DlState.COMPLETED }
        assertEquals(setOf<String?>(null), a.accounts.toSet())
    }

    @Test(timeout = 200_000) fun aVideoAsksForItsListAndItsPartsWithTheAccountAlsoAfterARestart() {
        val cdn = FakeCdn().also { it.chunkDelayMs = 3 }
        val sb = StringBuilder("#EXTM3U\n#EXT-X-VERSION:3\n#EXT-X-TARGETDURATION:4\n#EXT-X-MEDIA-SEQUENCE:0\n"); val all = java.io.ByteArrayOutputStream()
        for (i in 0 until 24) { val b = testBytes(60_000, 100L + i); cdn.files["https://cdn.test/v/s$i.ts"] = b; all.write(b); sb.append("#EXTINF:4.0,\ns$i.ts\n") }
        sb.append("#EXT-X-ENDLIST\n"); cdn.files["https://cdn.test/v/index.m3u8"] = sb.toString().toByteArray()
        val sinks = FakeSinks(); val store = MemStreamStore(); stops.add { store.cleanup() }
        val first = Asked(cdn)
        val e1 = StreamEngine({ first }, sinks, store, FakeNet(), control(), Clock.System, cfg()); ticker(e1::tick)
        val id = e1.enqueue(StreamSource("https://cdn.test/v/index.m3u8", null, "https://site.test/watch", "Clip", account = green))
        await("some of it", { e1.view(id) }) { it != null && it.done > 200_000 }
        e1.pause(id)
        await("a stop", { e1.view(id) }) { it?.state == DlState.PAUSED_USER }
        assertEquals(green, store.rows[id]!!.account)
        val second = Asked(cdn.also { it.chunkDelayMs = 0 })
        val e2 = StreamEngine({ second }, sinks, store, FakeNet(), control(), Clock.System, cfg()); ticker(e2::tick)
        e2.restore(); e2.resume(id)
        val v = await("the rest", { e2.view(id) }) { it?.state == DlState.COMPLETED }
        assertArrayEquals(all.toByteArray(), sinks.sinks[v.destUri]!!.bytes)
        assertTrue(first.accounts.size > 2 && second.accounts.isNotEmpty())
        assertEquals("every request", setOf<String?>(green), (first.accounts + second.accounts).toSet())
    }

    @Test fun twoAccountsHandedTheSameAddressKeepTheirOwnFiles() {
        val url = "https://site.test/export/mine.zip"; val reg = HandedStreams()
        fun body(s: String) = ByteArrayInputStream(s.toByteArray())
        reg.offer(url, 200, mapOf("Content-Type" to "application/zip"), body("green's"), green)
        reg.offer(url, 200, mapOf("Content-Type" to "application/zip"), body("blue's"), blue)
        reg.offer(url, 200, mapOf("Content-Type" to "application/zip"), body("the first's"))
        assertEquals(3, reg.size())
        assertTrue(reg.has(url, green)); assertNull(reg.peek(url, "ac12cd34ef56"))
        reg.drop(url, blue)
        assertNull(reg.take(url, blue))
        assertEquals("the first's", reg.take(url)!!.body!!.readBytes().decodeToString())
        // the site refuses the second request: the file comes from the stream of THIS account
        val server = FakeServer(testBytes(10)).also { it.statusNext.add(403) }
        val r = HandedFetcher(server, reg).open(FetchRequest(url, -1, -1, null, emptyMap(), account = green))
        assertEquals("green's", r.body!!.readBytes().decodeToString())
        assertEquals(0, reg.size())
    }
}
