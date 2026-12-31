package app.kestrel.core.media

import app.kestrel.core.download.Clock
import app.kestrel.core.download.Config
import app.kestrel.core.download.DlState
import app.kestrel.core.download.FakeNet
import app.kestrel.core.download.FakeSinks
import app.kestrel.core.download.Sink
import app.kestrel.core.download.SinkFactory
import app.kestrel.core.download.testBytes
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

/** AH3 F5, F6, F11, F21, F34 (research/AIHUB_AUDIT_2026-12-31.md). */
class Ah3StreamTest {
    private val stops = ArrayList<() -> Unit>()
    @After fun cleanup() { stops.forEach { it() } }

    /** Notices two writes at once, and a record that is older than the one written before it. */
    private class Watching(val inner: MemStreamStore = MemStreamStore()) : StreamStore {
        val inside = AtomicInteger(); val most = AtomicInteger(); val older = AtomicInteger(); val saves = AtomicInteger()
        private val last = java.util.concurrent.ConcurrentHashMap<Long, Long>()
        override fun loadAll() = inner.loadAll()
        override fun save(r: StreamRec) {
            val n = inside.incrementAndGet(); most.updateAndGet { maxOf(it, n) }; saves.incrementAndGet()
            Thread.sleep(1)
            if (r.state.active) { if (r.appended < (last[r.id] ?: 0L)) older.incrementAndGet(); last[r.id] = r.appended }
            inner.save(r); inside.decrementAndGet()
        }
        override fun delete(id: Long) = inner.delete(id)
        override fun dir(id: Long): File = inner.dir(id)
    }

    private inner class H(val cdn: FakeCdn = FakeCdn(), val sinks: SinkFactory = FakeSinks(), val store: StreamStore = MemStreamStore(), maxActive: Int = 2) {
        val exec = Executors.newSingleThreadExecutor { r -> Thread(r, "test-control").also { it.isDaemon = true } }
        val engine = StreamEngine({ cdn }, sinks, store, FakeNet(), exec, Clock.System, Config(maxActive = maxActive, maxConnsPerDownload = 4, maxConnsTotal = 8, windowBytes = 0, checkpointMs = 5, stallMs = 60_000, backoffBaseMs = 1, backoffCapMs = 4))
        @Volatile var ticking = true
        init {
            Thread { while (ticking) { engine.tick(); try { Thread.sleep(5) } catch (e: InterruptedException) { return@Thread } } }.also { it.isDaemon = true; it.start() }
            stops.add { ticking = false; exec.shutdownNow() }
        }
        fun film(name: String, n: Int, size: Int): Long {
            val sb = StringBuilder("#EXTM3U\n#EXT-X-VERSION:3\n#EXT-X-TARGETDURATION:4\n#EXT-X-MEDIA-SEQUENCE:0\n")
            for (i in 0 until n) { cdn.files["https://cdn.test/$name/s$i.ts"] = testBytes(size, 100L + i); sb.append("#EXTINF:4.0,\ns$i.ts\n") }
            return engine.enqueue(StreamSource("https://cdn.test/$name/index.m3u8", sb.append("#EXT-X-ENDLIST\n").toString(), "https://site.test/watch", name))
        }
        fun state(id: Long) = engine.view(id)?.state
    }
    private fun until(what: String, ms: Long = 60_000, p: () -> Boolean) { val end = System.currentTimeMillis() + ms; while (System.currentTimeMillis() < end) { if (p()) return; Thread.sleep(3) }; throw AssertionError("timeout: $what") }

    @Test(timeout = 90_000) fun oneRecordIsWrittenAtATimeAndNeverAnOlderOne() {   // F5: the control thread and the segment writers save the same record
        val st = Watching(); val h = H(store = st)
        val persist = StreamEngine::class.java.getDeclaredMethod("persist", StreamRec::class.java).also { it.isAccessible = true }
        val r = StreamRec(1_000_000_777L).also { it.url = "https://cdn.test/a.m3u8"; it.state = DlState.RUNNING }
        val mine = Any()
        val ts = (1..4).map { Thread { repeat(500) { synchronized(mine) { r.appended++ }; persist.invoke(h.engine, r) } }.also { it.start() } }
        ts.forEach { it.join() }
        assertEquals(2_000, st.saves.get())
        assertEquals("never two writers at once", 1, st.most.get()); assertEquals("never an older record after a newer one", 0, st.older.get())
        assertEquals("the last state is what is stored", 2_000L, st.inner.rows[r.id]!!.appended)
        st.inner.cleanup()
    }

    @Test(timeout = 90_000) fun goingAwayAlsoStopsTheOnesThatOnlyWait() {   // F6
        val h = H(cdn = FakeCdn().also { it.chunkDelayMs = 5; it.chunk = 1024 }, maxActive = 1)
        val ids = listOf(h.film("a", 20, 30_000), h.film("b", 4, 30_000))
        until("the first runs") { h.state(ids[0]) == DlState.RUNNING }
        h.engine.pauseAllSystem()
        until("both stopped") { ids.all { h.state(it) == DlState.PAUSED_SYSTEM } }
        until("quiet") { h.engine.threadsAlive() == 0 }
        val asked = h.cdn.requests.size; Thread.sleep(200)
        assertEquals("nothing took the free place", asked, h.cdn.requests.size)
        h.cdn.chunkDelayMs = 0; h.engine.resumeInterrupted(); for (i in ids) h.engine.resume(i)
        until("both done") { ids.all { h.state(it) == DlState.COMPLETED } }
    }

    @Test(timeout = 90_000) fun aResumedStreamKeepsTheNameTheStorageGaveIt() {   // F11
        val inner = FakeSinks()
        val renaming = object : SinkFactory {
            override fun create(name: String, mime: String?, total: Long, priv: Boolean): Sink { val s = inner.create(name, mime, total, priv); return object : Sink by s { override val displayName = name.replace(".", " (1).") } }
            override fun reopen(uri: String, total: Long): Sink? = inner.reopen(uri, total)
            override fun delete(uri: String) = inner.delete(uri)
        }
        val h = H(cdn = FakeCdn().also { it.chunkDelayMs = 4; it.chunk = 2048 }, sinks = renaming)
        val id = h.film("film", 12, 20_000)
        until("bytes") { h.state(id) == DlState.RUNNING && (h.engine.view(id)?.done ?: 0) > 60_000 }
        h.engine.pause(id); until("paused") { h.state(id) == DlState.PAUSED_USER }
        val name = h.engine.view(id)!!.name
        assertTrue(name, name.startsWith("film (1)."))
        h.cdn.chunkDelayMs = 0; h.engine.resume(id); until("done") { h.state(id) == DlState.COMPLETED }
        assertEquals(name, h.engine.view(id)!!.name); assertEquals(1, inner.sinks.size)
    }

    @Test fun theQualitiesOfAFilmStayQualitiesInOneTabWhenAnotherTabLeavesThePage() {   // F21
        val master = "https://cdn.test/m.m3u8"; val rung = "https://cdn.test/720.m3u8"
        fun tab() = MediaList().also { l -> for (u in listOf(master, rung)) l.add(MediaCandidate(u, MediaKind.HLS, "", -1L, "https://site.test/", "", 1L)) }
        val one = tab(); val two = tab()
        one.noteChildren(listOf(rung)); two.noteChildren(listOf(rung))
        one.clear()
        assertTrue(two.find(rung)!!.child); assertFalse(two.find(master)!!.child)
        val flow = listOf("geckoapp", "../geckoapp").map { File("$it/src/main/kotlin/app/kestrel/browser/web/VideoFlow.kt") }.first { it.exists() }.readText()
        assertFalse("no set shared by all tabs any more", flow.contains("val children = HashSet"))
        for (f in listOf("private fun model(tab: Tab)", "private fun knownIn(tab: Tab")) assertTrue(f, flow.substringAfter(f).take(260).contains("markChildren(tab)"))
    }

    @Test fun aHugeIndexIsNotAskedForAndNoPieceIsAskedForTwice() {   // F34
        fun need(o: Long, l: Int) = Mp4Probe.Result.NeedMore(o, l)
        assertNull("9 MB of index", Mp4Probe.next(0, 65_536, need(32, 9 * 1024 * 1024), 200_000_000, 0))
        assertNull("the piece just read", Mp4Probe.next(500, 65_536, need(500, 4_000), 200_000_000, 1))
        assertNull("behind the end", Mp4Probe.next(0, 65_536, need(1_000, 64), 1_000, 0))
        assertNull("three times is enough", Mp4Probe.next(0, 10, need(32, 64), -1, 3))
        val end = Mp4Probe.next(0, 65_536, need(84_876, 256 * 1024), 90_000_000, 0)!!
        assertEquals(84_876L, end.offset); assertEquals(256 * 1024, end.length)
        assertEquals("a longer piece from the same place", 300_000, Mp4Probe.next(84_876, 65_536, need(84_876, 300_000), -1, 1)!!.length)
        assertEquals("never a crumb", 16 * 1024, Mp4Probe.next(0, 65_536, need(84_876, 8), -1, 0)!!.length)
    }
}
