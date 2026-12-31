package app.kestrel.core.download

import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/** AH3 F3, F4, F6 (research/AIHUB_AUDIT_2026-12-31.md): what a removed, paused, restarted or changed download leaves behind. */
class Ah3EngineTest {
    private val MiB = 1 shl 20
    private val stops = ArrayList<() -> Unit>()
    @After fun cleanup() { stops.forEach { it() } }

    private inner class H(val server: Fetcher, maxActive: Int = 2, val sinks: FakeSinks = FakeSinks(), val store: FakeStore = FakeStore()) {
        val exec = Executors.newSingleThreadExecutor { r -> Thread(r, "test-control").also { it.isDaemon = true } }
        val engine = Engine({ server }, sinks, store, FakeNet(), exec, Clock.System, Config(maxActive = maxActive, parallel = false, windowBytes = 1L shl 20, checkpointMs = 20, checkpointBytes = 1L shl 16, stallMs = 60_000, backoffBaseMs = 1, backoffCapMs = 4))
        @Volatile var ticking = true
        init {
            Thread { while (ticking) { engine.tick(); try { Thread.sleep(10) } catch (e: InterruptedException) { return@Thread } } }.also { it.isDaemon = true; it.start() }
            stops.add { ticking = false; exec.shutdownNow() }
        }
        fun url(n: Int = 0) = Source("https://files.test/pub/f$n.bin")
        fun settled() { val l = CountDownLatch(1); engine.pauseAllNothing(); exec.execute { l.countDown() }; assertTrue(l.await(20, TimeUnit.SECONDS)) }
        private fun Engine.pauseAllNothing() = tick()
        fun state(id: Long) = engine.view(id)?.state
    }
    private fun until(what: String, ms: Long = 40_000, p: () -> Boolean) { val end = System.currentTimeMillis() + ms; while (System.currentTimeMillis() < end) { if (p()) return; Thread.sleep(3) }; throw AssertionError("timeout: $what") }
    private fun slow(size: Int) = FakeServer(testBytes(size)).also { it.chunkDelayMs = 3 }

    @Test(timeout = 90_000) fun aRemovedDownloadIsNeverWrittenBack() {
        repeat(8) {
            val h = H(slow(4 * MiB)); val id = h.engine.enqueue(h.url())
            until("bytes") { (h.engine.view(id)?.done ?: 0) > 100_000 }
            h.engine.pause(id); h.engine.remove(id, true)
            until("the workers are gone") { h.engine.threadsAlive() == 0 && h.engine.view(id) == null }
            h.settled(); Thread.sleep(60); h.settled()
            assertNull("the row stays removed", h.store.rows[id])
        }
    }

    @Test(timeout = 60_000) fun aPausedDownloadLetsGoOfItsFileAndStillCarriesOn() {
        val data = testBytes(3 * MiB); val s = FakeServer(data).also { it.chunkDelayMs = 3 }
        val h = H(s); val id = h.engine.enqueue(h.url())
        until("bytes") { (h.engine.view(id)?.done ?: 0) > 200_000 }
        h.engine.pause(id); until("paused") { h.state(id) == DlState.PAUSED_USER }
        until("the file is closed") { h.sinks.sinks.values.single().closes.get() > 0 }
        s.chunkDelayMs = 0
        h.engine.resume(id); until("done") { h.state(id) == DlState.COMPLETED }
        assertArrayEquals(data, h.sinks.sinks[h.engine.view(id)!!.destUri]!!.bytes)
        assertEquals("it went on in the same file", 1, h.sinks.sinks.size)
    }

    @Test(timeout = 60_000) fun aPauseDuringTheLastStepsLeavesAFinishedDownload() {
        val h = H(FakeServer(testBytes(MiB)))
        val at = CountDownLatch(1); val go = CountDownLatch(1)
        h.sinks.onPublish = { at.countDown(); go.await(20, TimeUnit.SECONDS) }
        val id = h.engine.enqueue(h.url())
        assertTrue(at.await(30, TimeUnit.SECONDS))
        h.engine.pause(id); Thread.sleep(60); go.countDown()
        until("finished") { h.state(id) == DlState.COMPLETED }
        h.settled(); Thread.sleep(80); h.settled()
        assertEquals(DlState.COMPLETED, h.state(id)); assertEquals(DlState.COMPLETED, h.store.rows[id]!!.state)
    }

    @Test(timeout = 60_000) fun theNumberOfCrashesIsStoredBeforeTheFirstByte() {
        val store = FakeStore()
        store.rows[1] = Rec(1).also { it.state = DlState.RUNNING; it.url = "https://files.test/pub/f1.bin"; it.crashes = 0 }
        val h = H(FakeServer(testBytes(MiB)).also { it.chunkDelayMs = 30_000 }, store = store)      // not one byte arrives
        h.engine.restore(); h.engine.resumeInterrupted()
        until("the count is in the store") { store.rows[1L]!!.crashes == 1 }
    }

    @Test(timeout = 60_000) fun aRestartWhileItIsStillStoppingBeginsWithAnEmptyFile() {
        val data = testBytes(3 * MiB, 5); val s = FakeServer(testBytes(3 * MiB, 4)).also { it.chunkDelayMs = 3 }
        val h = H(s); val id = h.engine.enqueue(h.url())
        until("bytes") { (h.engine.view(id)?.done ?: 0) > 300_000 }
        s.etag = null; s.lastModified = null; s.data = data; s.chunkDelayMs = 0                       // nothing would tell the old bytes from the new ones
        h.engine.pause(id); h.engine.restart(id)
        until("done") { h.state(id) == DlState.COMPLETED }
        assertArrayEquals(data, h.sinks.sinks[h.engine.view(id)!!.destUri]!!.bytes)
    }

    @Test(timeout = 60_000) fun goingAwayAlsoStopsTheOnesThatOnlyWaitAndAllCarryOnAfterwards() {
        val s = slow(2 * MiB); val h = H(s, maxActive = 1)
        val ids = (0..2).map { h.engine.enqueue(h.url(it)) }
        until("one runs") { ids.any { h.state(it) == DlState.RUNNING } }
        h.engine.pauseAllSystem()
        until("all stopped") { ids.all { h.state(it) == DlState.PAUSED_SYSTEM } }
        val asked = s.seen.size; Thread.sleep(200)
        assertEquals("nothing took the free place", asked, s.seen.size)
        s.chunkDelayMs = 0
        for (i in ids) h.engine.resume(i)
        until("all done") { ids.all { h.state(it) == DlState.COMPLETED } }
    }

    /** A site whose first answer (100 bytes, Range allowed) breaks off before its first byte and whose next ones send the whole of another version. */
    private class Changing(val now: ByteArray) : Fetcher {
        val n = AtomicInteger()
        override val probeWindow = 0L
        override val windowBytes = 0L
        override fun open(req: FetchRequest): FetchResponse {
            val first = n.incrementAndGet() == 1
            return object : FetchResponse {
                override val status = if (first && req.from >= 0) 206 else 200
                override val finalUrl = req.url
                override fun header(name: String): String? = when (name.lowercase()) {
                    "content-length" -> if (first) "100" else now.size.toString()
                    "content-range" -> if (first && req.from >= 0) "bytes 0-99/100" else null
                    "content-type" -> "application/octet-stream"
                    else -> null
                }
                override val body: InputStream = if (first) object : InputStream() { override fun read(): Int = throw IOException("cut off") } else ByteArrayInputStream(now)
                override fun abort() {}
                override fun close() {}
            }
        }
    }

    @Test(timeout = 60_000) fun aFileThatGrewOrShrankBeforeItsFirstByteIsSavedWhole() {
        for (size in intArrayOf(150, 50, 100)) {
            val now = testBytes(size, 9)
            val s = Changing(now); val h = H(s); val id = h.engine.enqueue(h.url())
            until("$size bytes, asked ${s.n.get()} times, ${h.engine.view(id)?.reason}") { h.state(id) == DlState.COMPLETED }
            assertTrue(s.n.get() >= 2)
            assertArrayEquals("$size bytes", now, h.sinks.sinks[h.engine.view(id)!!.destUri]!!.bytes)
            assertEquals(size.toLong(), h.engine.view(id)!!.total)
        }
    }

    @Test(timeout = 60_000) fun aDownloadStoredWithoutAByteTakesTheSizeTheFileHasNow() {
        for (size in intArrayOf(150, 50)) for (range in listOf(true, false)) {
            val store = FakeStore(); val sinks = FakeSinks(); val now = testBytes(size, 9)
            sinks.sinks["mem://old"] = FakeSink("f1.bin", 100, "mem://old")
            store.rows[1] = Rec(1).also { it.state = DlState.PAUSED_USER; it.url = "https://files.test/pub/f1.bin"; it.total = 100; it.destUri = "mem://old"; it.ranges = 1; it.segs.add(Seg(0, 0, 100, 0)) }
            val h = H(FakeServer(now).also { it.supportRange = range; it.etag = null }, sinks = sinks, store = store)
            h.engine.restore(); h.engine.resume(1)
            until("$size $range") { h.state(1) == DlState.COMPLETED }
            assertArrayEquals(now, sinks.sinks[h.engine.view(1)!!.destUri]!!.bytes)
        }
    }
}
