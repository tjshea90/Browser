package app.kestrel.core.media

import app.kestrel.core.download.Clock
import app.kestrel.core.download.Config
import app.kestrel.core.download.DlState
import app.kestrel.core.download.DownloadView
import app.kestrel.core.download.FakeNet
import app.kestrel.core.download.FakeSinks
import app.kestrel.core.download.Reason
import app.kestrel.core.download.testBytes
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/** FLK1: every real-time wait here is three times what a quiet machine needs: the GitHub runner has two weak cores and runs this class beside the Robolectric tests and the release lint (a 30 s wait ran out there once). A broken engine still fails, only later.
 * The segment downloader against an in-memory CDN: order, parallelism, AES-128, byte ranges, pause / resume / kill, retries and the things that must be refused. */
class StreamEngineTest {
    private val harnesses = ArrayList<H>()
    @After fun cleanup() { harnesses.forEach { it.stop() } }

    private fun cfg(conns: Int = 3, window: Long = 0) = Config(maxActive = 2, maxConnsPerDownload = conns, maxConnsTotal = 6, windowBytes = window, checkpointMs = 40, stallMs = 60_000, backoffBaseMs = 1, backoffCapMs = 4, denyDelaysMs = listOf(1L, 2L, 3L))

    private inner class H(val cdn: FakeCdn = FakeCdn(), val sinks: FakeSinks = FakeSinks(), val store: MemStreamStore = MemStreamStore(), config: Config = cfg(), finisher: StreamFinisher? = null) {
        val net = FakeNet()
        val exec = Executors.newSingleThreadExecutor { r -> Thread(r, "test-control").also { it.isDaemon = true } }
        val engine = StreamEngine({ cdn }, sinks, store, net, exec, Clock.System, config, finisher = finisher)
        @Volatile var ticking = true
        init {
            harnesses.add(this)
            Thread { while (ticking) { engine.tick(); try { Thread.sleep(20) } catch (e: InterruptedException) { return@Thread } } }.also { it.isDaemon = true; it.start() }   // RX3-D1: the engine resumes waiting jobs from its tick
        }
        fun stop() { ticking = false; exec.shutdownNow(); store.cleanup() }
        fun view(id: Long) = engine.view(id)
        fun await(id: Long, what: String, ms: Long = 90_000, p: (DownloadView?) -> Boolean): DownloadView? {
            val end = System.currentTimeMillis() + ms
            while (System.currentTimeMillis() < end) { val v = view(id); if (p(v)) return v; Thread.sleep(5) }
            throw AssertionError("timeout waiting for $what; last=${view(id)?.state} ${view(id)?.reason} done=${view(id)?.done}/${view(id)?.total}")
        }
        fun completed(id: Long) = await(id, "completion") { it?.state == DlState.COMPLETED }!!
        /** The view reports COMPLETED a moment before the engine's last store writes land: assertions about the store wait for them. */
        fun eventually(what: String, cond: () -> Boolean) { val end = System.currentTimeMillis() + 30_000; while (System.currentTimeMillis() < end) { if (cond()) return; Thread.sleep(5) }; throw AssertionError("timeout waiting for $what") }
        fun awaitStoredState(id: Long): DlState { val end = System.currentTimeMillis() + 30_000; while (System.currentTimeMillis() < end) { store.rows[id]?.state?.let { if (it == DlState.COMPLETED) return it }; Thread.sleep(5) }; return store.rows[id]?.state ?: DlState.FAILED }
        fun out(v: DownloadView): ByteArray = sinks.sinks[v.destUri]!!.bytes
        fun enqueue(playlist: String, url: String = "https://cdn.test/v/index.m3u8", stem: String = "My clip", est: Long = -1) =
            engine.enqueue(StreamSource(url, playlist, "https://site.test/watch", stem, estimateBytes = est))
    }

    /** n segments of [size] bytes under https://cdn.test/v/sN.ts and the playlist that lists them. */
    private fun plainStream(h: H, n: Int, size: Int, extra: String = ""): Pair<String, ByteArray> {
        val all = java.io.ByteArrayOutputStream()
        val sb = StringBuilder("#EXTM3U\n#EXT-X-VERSION:3\n#EXT-X-TARGETDURATION:4\n#EXT-X-MEDIA-SEQUENCE:0\n$extra")
        for (i in 0 until n) { val b = testBytes(size, 100L + i); h.cdn.files["https://cdn.test/v/s$i.ts"] = b; all.write(b); sb.append("#EXTINF:4.0,\ns$i.ts\n") }
        sb.append("#EXT-X-ENDLIST\n")
        return sb.toString() to all.toByteArray()
    }

    @Test(timeout = 180_000) fun segmentsAreJoinedInOrderAndFetchedInParallel() {
        val h = H(); h.cdn.chunkDelayMs = 2
        val (pl, expected) = plainStream(h, 12, 40_000)
        val id = h.enqueue(pl)
        val v = h.completed(id)
        assertArrayEquals(expected, h.out(v))
        assertEquals("My clip.ts", h.sinks.sinks[v.destUri]!!.name)
        assertEquals("video/mp2t", v.mime)
        assertTrue("several segments were in flight at once", h.cdn.maxConcurrent.get() >= 2)
        assertEquals(expected.size.toLong(), v.total); assertFalse(v.estimated)
        assertTrue(h.sinks.sinks[v.destUri]!!.published)
        h.eventually("staging is cleaned up") { h.store.stagedFiles(id).isEmpty() }
        h.eventually("the row is stored as completed") { h.store.rows[id]?.state == DlState.COMPLETED }
    }

    // ---- RX3-V5: advertising found in the playlist is never fetched

    /** The same CDN layout as [plainStream], with a marked advertising break around segments [from] until [to] (exclusive): the bytes of the film only, in order. */
    private fun markedStream(h: H, n: Int, size: Int, from: Int, to: Int): Pair<String, ByteArray> {
        val film = java.io.ByteArrayOutputStream()
        val sb = StringBuilder("#EXTM3U\n#EXT-X-VERSION:3\n#EXT-X-TARGETDURATION:4\n#EXT-X-MEDIA-SEQUENCE:0\n#EXT-X-PLAYLIST-TYPE:VOD\n")
        for (i in 0 until n) {
            val b = testBytes(size, 100L + i); h.cdn.files["https://cdn.test/v/s$i.ts"] = b
            if (i == from) sb.append("#EXT-X-CUE-OUT:DURATION=${(to - from) * 4}\n")
            if (i == to) sb.append("#EXT-X-CUE-IN\n")
            if (i !in from until to) film.write(b)
            sb.append("#EXTINF:4.0,\ns$i.ts\n")
        }
        sb.append("#EXT-X-ENDLIST\n")
        return sb.toString() to film.toByteArray()
    }

    @Test(timeout = 180_000) fun segmentsInsideAMarkedAdvertisingBreakAreNeverRequestedAndTheRowSaysSo() {
        val h = H()
        val (pl, film) = markedStream(h, 14, 30_000, 5, 8)
        val id = h.enqueue(pl)
        val v = h.completed(id)
        assertArrayEquals(film, h.out(v))                                           // the film only, in order
        for (i in 5 until 8) assertEquals("segment $i is advertising: not requested", 0, h.cdn.count("https://cdn.test/v/s$i.ts"))
        for (i in (0 until 5) + (8 until 14)) assertEquals("segment $i is film: fetched once", 1, h.cdn.count("https://cdn.test/v/s$i.ts"))
        assertTrue("the advertising note comes first (the test bytes are not real MPEG-TS, so the writer adds its own sentence): ${v.note}", v.note!!.startsWith("Left out 0:12 of advertising (1 break)"))
    }

    @Test(timeout = 180_000) fun aRunFromAnotherSiteIsLeftOutBeforeItsFirstSegmentIsFetched() {
        val h = H()
        val film = java.io.ByteArrayOutputStream()
        val sb = StringBuilder("#EXTM3U\n#EXT-X-VERSION:3\n#EXT-X-TARGETDURATION:4\n#EXT-X-MEDIA-SEQUENCE:0\n#EXT-X-PLAYLIST-TYPE:VOD\n")
        for (i in 0 until 24) {
            if (i == 10) { for (k in 0 until 3) { h.cdn.files["https://ads.adnet.test/a/a$k.ts"] = testBytes(30_000, 900L + k); sb.append("${if (k == 0) "#EXT-X-DISCONTINUITY\n" else ""}#EXTINF:4.0,\nhttps://ads.adnet.test/a/a$k.ts\n") } }
            val b = testBytes(30_000, 100L + i); h.cdn.files["https://cdn.test/v/s$i.ts"] = b; film.write(b)
            sb.append("${if (i == 10) "#EXT-X-DISCONTINUITY\n" else ""}#EXTINF:4.0,\ns$i.ts\n")
        }
        sb.append("#EXT-X-ENDLIST\n")
        val v = h.completed(h.enqueue(sb.toString()))
        assertArrayEquals(film.toByteArray(), h.out(v))
        for (k in 0 until 3) assertEquals(0, h.cdn.count("https://ads.adnet.test/a/a$k.ts"))
        assertTrue("the advertising note comes first (the test bytes are not real MPEG-TS, so the writer adds its own sentence): ${v.note}", v.note!!.startsWith("Left out 0:12 of advertising (1 break)"))
    }

    @Test(timeout = 180_000) fun aPlaylistWithoutMarkersOrForeignRunsIsDownloadedWholeWithNoNote() {
        val h = H()
        val (pl, all) = plainStream(h, 10, 20_000)
        val v = h.completed(h.enqueue(pl))
        assertArrayEquals(all, h.out(v)); assertTrue(v.note?.contains("advertising") != true)
    }

    // ---- RX3-D1: the hotspot loses its upstream for a while; the tablet still sees it (net.online stays true). The download WAITS instead of failing, then carries on.

    private fun cfgOutage(giveUpMs: Long = 60_000) = Config(maxActive = 2, maxConnsPerDownload = 3, maxConnsTotal = 6, windowBytes = 0, checkpointMs = 40, stallMs = 60_000, backoffBaseMs = 1, backoffCapMs = 4,
        denyDelaysMs = listOf(1L, 2L, 3L), outageBaseMs = 40, outageCapMs = 80, outageGiveUpMs = giveUpMs, outageQuietMs = 30)

    private fun killAll(h: H, n: Int) { for (i in 0 until n) h.cdn.failFirst["https://cdn.test/v/s$i.ts"] = 1_000_000 }

    @Test(timeout = 180_000) fun anOutageInTheMiddleWaitsAndCarriesOnInsteadOfFailing() {
        val h = H(config = cfgOutage()); h.cdn.chunkDelayMs = 2
        val (pl, expected) = plainStream(h, 16, 30_000)
        val id = h.enqueue(pl)
        h.await(id, "some progress") { it != null && it.done >= 3 * 30_000L }
        killAll(h, 16)                                                              // every part now ends in a connection reset, like a dead upstream
        h.await(id, "waiting, not failed") { it?.state == DlState.WAITING_NETWORK }
        // the ladder is tiny here (40-80 ms), so the job looks again several times in the next 400 ms: it is sometimes RUNNING, never FAILED
        val seen = HashSet<DlState>(); val end = System.currentTimeMillis() + 400
        while (System.currentTimeMillis() < end) { h.view(id)?.let { seen.add(it.state) }; Thread.sleep(3) }
        assertFalse("never failed: $seen", seen.contains(DlState.FAILED)); assertFalse(seen.contains(DlState.COMPLETED))
        assertTrue("waited again after looking: $seen", seen.contains(DlState.WAITING_NETWORK))
        h.cdn.failFirst.clear()
        val v = h.completed(id)
        assertArrayEquals(expected, h.out(v))
    }

    @Test(timeout = 180_000) fun aLongOutageEndsAsStalledAndRetryContinuesFromWhatWasKept() {
        val h = H(config = cfgOutage(giveUpMs = 300)); h.cdn.chunkDelayMs = 2
        val (pl, expected) = plainStream(h, 16, 30_000)
        val id = h.enqueue(pl)
        h.await(id, "some progress") { it != null && it.done >= 3 * 30_000L }
        killAll(h, 16)
        val failed = h.await(id, "gave up", 30_000) { it?.state == DlState.FAILED }!!
        assertEquals(Reason.STALLED, failed.reason)
        h.cdn.failFirst.clear()
        h.engine.resume(id)
        val v = h.completed(id)
        assertArrayEquals(expected, h.out(v))
    }

    @Test(timeout = 180_000) fun aFreshDownloadFromADeadHostStillFailsFast() {
        val h = H(config = cfgOutage())
        val (pl, _) = plainStream(h, 6, 20_000)
        killAll(h, 6)                                                               // nothing ever arrives: a typo in the address, a dead host
        val id = h.enqueue(pl)
        val v = h.await(id, "failed", 30_000) { it?.state == DlState.FAILED }!!
        assertEquals(Reason.NETWORK, v.reason)
    }

    @Test(timeout = 180_000) fun anHttpErrorStatusKeepsItsOwnHandlingAndIsNotAnOutage() {
        val h = H(config = cfgOutage())
        val (pl, _) = plainStream(h, 6, 20_000)
        h.cdn.statusFor["https://cdn.test/v/s3.ts"] = 404
        val id = h.enqueue(pl)
        val v = h.await(id, "failed", 30_000) { it?.state == DlState.FAILED }!!
        assertEquals(Reason.HTTP, v.reason)
    }

    @Test(timeout = 180_000) fun aes128SegmentsAreDecrypted() {
        val h = H()
        val key = testBytes(16, 7)
        h.cdn.files["https://cdn.test/v/key.bin"] = key
        val plain = java.io.ByteArrayOutputStream()
        val sb = StringBuilder("#EXTM3U\n#EXT-X-TARGETDURATION:4\n#EXT-X-MEDIA-SEQUENCE:5\n#EXT-X-KEY:METHOD=AES-128,URI=\"key.bin\"\n")   // no IV: derived from the sequence number
        for (i in 0 until 6) {
            val p = testBytes(30_000 + i * 17, 300L + i); plain.write(p)
            val c = Cipher.getInstance("AES/CBC/PKCS5Padding"); c.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(Hls.sequenceIv(5L + i)))
            h.cdn.files["https://cdn.test/v/e$i.ts"] = c.doFinal(p); sb.append("#EXTINF:4,\ne$i.ts\n")
        }
        sb.append("#EXT-X-ENDLIST\n")
        val v = h.completed(h.enqueue(sb.toString()))
        assertArrayEquals(plain.toByteArray(), h.out(v))
        assertEquals(1, h.cdn.count("https://cdn.test/v/key.bin"))                    // the key is fetched once
    }

    // ---- parts that are named like pictures and start with a picture (owner 2026-11-13: more videos found and saved; some servers hide their parts as ".jpg" / ".png")
    private fun tsLike(packets: Int, seed: Int): ByteArray {
        val b = ByteArray(packets * 188)
        for (p in 0 until packets) { b[p * 188] = 0x47; b[p * 188 + 1] = 0x01; b[p * 188 + 3] = (0x10 or (p and 15)).toByte(); for (i in 4 until 188) b[p * 188 + i] = ((p * 31 + i * 7 + seed) and 0xFF).toByte().let { if (it == 0x47.toByte()) 0x48 else it } }
        return b
    }
    private fun beInt(v: Int) = byteArrayOf((v ushr 24).toByte(), (v ushr 16).toByte(), (v ushr 8).toByte(), v.toByte())
    private fun pngChunk(type: String, data: ByteArray) = beInt(data.size) + type.toByteArray(Charsets.ISO_8859_1) + data + byteArrayOf(0, 0, 0, 0)
    private val fakePng: ByteArray get() = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A) + pngChunk("IHDR", ByteArray(13) { if (it == 3) 1 else 0 }) + pngChunk("IDAT", ByteArray(12) { 7 }) + pngChunk("IEND", ByteArray(0))

    @Test(timeout = 180_000) fun partsWithAPictureHeaderInFrontAreJoinedWithoutIt() {
        val h = H()
        val all = java.io.ByteArrayOutputStream()
        val sb = StringBuilder("#EXTM3U\n#EXT-X-TARGETDURATION:4\n#EXT-X-MEDIA-SEQUENCE:0\n")
        for (i in 0 until 5) { val ts = tsLike(40 + i, i * 13); all.write(ts); h.cdn.files["https://cdn.test/v/p$i.jpg"] = fakePng + ts; sb.append("#EXTINF:4,\np$i.jpg\n") } // named like pictures, wearing a real PNG header
        sb.append("#EXT-X-ENDLIST\n")
        val v = h.completed(h.enqueue(sb.toString()))
        assertArrayEquals("no picture header is left in the saved stream", all.toByteArray(), h.out(v))
    }

    @Test(timeout = 180_000) fun encryptedPartsWithAPictureHeaderAreDecryptedFromAfterIt() {
        val h = H()
        val key = testBytes(16, 9)
        h.cdn.files["https://cdn.test/v/key.bin"] = key
        val all = java.io.ByteArrayOutputStream()
        val sb = StringBuilder("#EXTM3U\n#EXT-X-TARGETDURATION:4\n#EXT-X-MEDIA-SEQUENCE:0\n#EXT-X-KEY:METHOD=AES-128,URI=\"key.bin\"\n")
        for (i in 0 until 4) {
            val ts = tsLike(30 + i, i * 5); all.write(ts)
            val c = Cipher.getInstance("AES/CBC/PKCS5Padding"); c.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(Hls.sequenceIv(i.toLong())))
            h.cdn.files["https://cdn.test/v/q$i.png"] = fakePng + c.doFinal(ts); sb.append("#EXTINF:4,\nq$i.png\n")
        }
        sb.append("#EXT-X-ENDLIST\n")
        val v = h.completed(h.enqueue(sb.toString()))
        assertArrayEquals(all.toByteArray(), h.out(v))
    }

    @Test(timeout = 180_000) fun aWrongKeyFailsInsteadOfWritingGarbage() {
        val h = H()
        h.cdn.files["https://cdn.test/v/key.bin"] = testBytes(16, 1)
        val c = Cipher.getInstance("AES/CBC/PKCS5Padding"); c.init(Cipher.ENCRYPT_MODE, SecretKeySpec(testBytes(16, 2), "AES"), IvParameterSpec(Hls.sequenceIv(0)))
        h.cdn.files["https://cdn.test/v/e0.ts"] = c.doFinal(testBytes(1000, 3))
        val v = h.await(h.enqueue("#EXTM3U\n#EXT-X-KEY:METHOD=AES-128,URI=\"key.bin\"\n#EXTINF:4,\ne0.ts\n#EXT-X-ENDLIST\n"), "failure") { it?.state == DlState.FAILED }!!
        assertEquals(Reason.UNSUPPORTED, v.reason)
    }

    @Test(timeout = 180_000) fun fragmentedMp4FromOneFileUsesByteRanges() {
        val h = H()
        val file = testBytes(5_000, 9)
        h.cdn.files["https://cdn.test/v/main.mp4"] = file
        val pl = "#EXTM3U\n#EXT-X-TARGETDURATION:6\n#EXT-X-MAP:URI=\"main.mp4\",BYTERANGE=\"700@0\"\n#EXTINF:6,\n#EXT-X-BYTERANGE:1500@700\nmain.mp4\n#EXTINF:6,\n#EXT-X-BYTERANGE:1800\nmain.mp4\n#EXTINF:2,\n#EXT-X-BYTERANGE:1000\nmain.mp4\n#EXT-X-ENDLIST\n"
        val v = h.completed(h.enqueue(pl))
        assertArrayEquals(file, h.out(v))                                             // init + three ranges = the whole file
        assertEquals("My clip.mp4", h.sinks.sinks[v.destUri]!!.name); assertEquals("video/mp4", v.mime)
    }

    @Test(timeout = 180_000) fun aServerThatIgnoresRangeStillGivesTheRightBytes() {
        val h = H(); h.cdn.ignoreRange = true
        val file = testBytes(4_000, 11)
        h.cdn.files["https://cdn.test/v/main.mp4"] = file
        val pl = "#EXTM3U\n#EXT-X-TARGETDURATION:6\n#EXTINF:6,\n#EXT-X-BYTERANGE:1000@0\nmain.mp4\n#EXTINF:6,\n#EXT-X-BYTERANGE:1500@1000\nmain.mp4\n#EXTINF:2,\n#EXT-X-BYTERANGE:1500@2500\nmain.mp4\n#EXT-X-ENDLIST\n"
        val v = h.completed(h.enqueue(pl))
        assertArrayEquals(file, h.out(v))
    }

    @Test(timeout = 180_000) fun gecko_likeBoundedWindowsAreStitched() {
        val h = H(config = cfg(window = 4096)); h.cdn.windowBytes = 4096
        val (pl, expected) = plainStream(h, 5, 10_000)                                // each segment needs 3 windows
        val v = h.completed(h.enqueue(pl))
        assertArrayEquals(expected, h.out(v))
        assertTrue(h.cdn.requests.any { it.endsWith(" 4096-8191") })
    }

    @Test(timeout = 180_000) fun pauseKeepsFinishedSegmentsAndResumeFinishesTheJob() {
        val h = H(); h.cdn.chunkDelayMs = 6; h.cdn.chunk = 2048
        val (pl, expected) = plainStream(h, 10, 60_000)
        val id = h.enqueue(pl)
        h.await(id, "progress") { it != null && it.state == DlState.RUNNING && it.done > 260_000 }
        h.engine.pause(id)
        val paused = h.await(id, "paused") { it?.state == DlState.PAUSED_USER }!!
        assertTrue("paused with ${paused.done} of ${expected.size} on the tablet", paused.done in 1 until expected.size.toLong())
        val before = (0 until 10).associate { i -> i to h.cdn.count("https://cdn.test/v/s$i.ts") }
        h.engine.resume(id)
        val v = h.completed(id)
        assertArrayEquals(expected, h.out(v))
        // a segment that was finished before the pause is not fetched again: at most the ones that were cut off
        val refetched = (0 until 10).count { i -> h.cdn.count("https://cdn.test/v/s$i.ts") > maxOf(1, before[i]!!) }
        assertTrue("only cut-off segments may be fetched twice, got $refetched", refetched <= 3)
    }

    @Test(timeout = 90_000) fun aKilledAppResumesFromTheStoreAndTheStagingFolder() {
        val cdn = FakeCdn().also { it.chunkDelayMs = 4; it.chunk = 2048 }
        val sinks = FakeSinks(); val store = MemStreamStore()
        val h1 = H(cdn, sinks, store)
        val (pl, expected) = plainStream(h1, 10, 30_000)
        val id = h1.enqueue(pl)
        h1.await(id, "progress") { it != null && it.state == DlState.RUNNING && it.done > 100_000 }
        h1.engine.pauseAllSystem()
        h1.await(id, "stopped") { it?.state == DlState.PAUSED_SYSTEM }
        h1.exec.shutdownNow()                                                         // the process dies; only the store, the staging folder and the output survive
        val row = store.rows[id]!!
        assertTrue(row.next > 0 || store.stagedFiles(id).isNotEmpty())
        cdn.chunkDelayMs = 0
        val h2 = H(cdn, sinks, store)
        h2.engine.restore()
        assertEquals(DlState.PAUSED_SYSTEM, h2.view(id)!!.state)                      // never starts by itself
        h2.engine.resume(id)
        val v = h2.completed(id)
        assertArrayEquals(expected, h2.out(v))
    }

    @Test(timeout = 90_000) fun aStreamTheLastRunWasWorkingOnCarriesOnByItselfAfterResumeInterruptedAndAPausedOneDoesNot() {
        val cdn = FakeCdn().also { it.chunkDelayMs = 4; it.chunk = 2048 }
        val sinks = FakeSinks(); val store = MemStreamStore()
        val h1 = H(cdn, sinks, store)
        val (pl, expected) = plainStream(h1, 10, 30_000)
        val id = h1.enqueue(pl)
        h1.await(id, "progress") { it != null && it.state == DlState.RUNNING && it.done > 100_000 }
        h1.engine.pauseAllSystem()
        h1.await(id, "stopped") { it?.state == DlState.PAUSED_SYSTEM }
        h1.exec.shutdownNow()
        cdn.chunkDelayMs = 0
        val h2 = H(cdn, sinks, store)
        h2.engine.restore(); h2.engine.resumeInterrupted()
        assertArrayEquals(expected, h2.out(h2.completed(id)))                          // nobody tapped Resume

        // a stream the owner paused himself stays paused
        val cdn2 = FakeCdn().also { it.chunkDelayMs = 4; it.chunk = 2048 }
        val store2 = MemStreamStore(); val sinks2 = FakeSinks()
        val h3 = H(cdn2, sinks2, store2)
        val (pl2, _) = plainStream(h3, 10, 30_000)
        val id2 = h3.enqueue(pl2)
        h3.await(id2, "progress") { it != null && it.state == DlState.RUNNING && it.done > 100_000 }
        h3.engine.pause(id2)
        h3.await(id2, "paused") { it?.state == DlState.PAUSED_USER }
        h3.exec.shutdownNow()
        val h4 = H(cdn2, sinks2, store2)
        h4.engine.restore(); h4.engine.resumeInterrupted()
        Thread.sleep(300)
        assertEquals(DlState.PAUSED_USER, h4.view(id2)!!.state)
    }

    @Test(timeout = 180_000) fun transientFailuresAreRetried() {
        val h = H()
        val (pl, expected) = plainStream(h, 4, 20_000)
        h.cdn.failFirst["https://cdn.test/v/s2.ts"] = 2
        h.cdn.statusFor["https://cdn.test/v/s1.ts"] = 0 // placeholder removed below
        h.cdn.statusFor.remove("https://cdn.test/v/s1.ts")
        val v = h.completed(h.enqueue(pl))
        assertArrayEquals(expected, h.out(v))
        assertEquals(3, h.cdn.count("https://cdn.test/v/s2.ts"))
    }

    @Test(timeout = 180_000) fun aWebPageWhereASegmentShouldBeFailsTheJobAndNeverEntersTheVideo() {
        val h = H()
        val (pl, _) = plainStream(h, 4, 5_000)
        h.cdn.files["https://cdn.test/v/s2.ts"] = "<!doctype html><html><body>This link has expired. Please sign in.</body></html>".toByteArray()
        val f = h.await(h.enqueue(pl), "failure") { it?.state == DlState.FAILED }!!
        assertEquals(Reason.BAD_CONTENT, f.reason)
        assertTrue("no output was published", h.sinks.sinks.values.none { it.published })
    }

    @Test(timeout = 180_000) fun serverErrorsAndRefusalsAreRetriedAndAMissingFirstPartFailsAtOnce() {
        val h = H()
        val (pl, _) = plainStream(h, 3, 5_000)
        h.cdn.statusFor["https://cdn.test/v/s1.ts"] = 403
        val expired = h.await(h.enqueue(pl), "failure") { it?.state == DlState.FAILED }!!
        assertEquals(Reason.LINK_EXPIRED, expired.reason)
        // EY-7: a refusal is tried again three times (the first answer may be an edge hiccup or a spent token) before the link counts as expired; nobody else asks for that part meanwhile
        assertEquals("one try and three more", 4, h.cdn.count("https://cdn.test/v/s1.ts"))
        val h2 = H()
        val (pl2, _) = plainStream(h2, 3, 5_000)
        h2.cdn.statusFor["https://cdn.test/v/s0.ts"] = 404
        val missing = h2.await(h2.enqueue(pl2), "failure") { it?.state == DlState.FAILED }!!
        assertEquals(Reason.HTTP, missing.reason); assertEquals(404, missing.detail)
        val h3 = H()
        val (pl3, _) = plainStream(h3, 2, 5_000)
        h3.cdn.statusFor["https://cdn.test/v/s0.ts"] = 503
        val busy = h3.await(h3.enqueue(pl3), "failure", 60_000) { it?.state == DlState.FAILED }!!
        assertEquals(Reason.HTTP, busy.reason); assertEquals(503, busy.detail)
        assertEquals(6, h3.cdn.count("https://cdn.test/v/s0.ts"))                      // retried, then given up
    }

    // ---- EY-7 (research/REVIEW-EXTERNAL-2.md section 4.4): a refused part is transient first
    @Test(timeout = 180_000) fun aPartRefusedOnceIsTriedAgainAndTheJobCompletesWithoutAnExpiredMessage() {
        val h = H()
        val (pl, expected) = plainStream(h, 6, 20_000)
        h.cdn.denyFirst["https://cdn.test/v/s2.ts"] = 1
        val v = h.completed(h.enqueue(pl))
        assertArrayEquals(expected, h.out(v)); assertEquals(Reason.NONE, v.reason)
        assertEquals("one refusal, one success", 2, h.cdn.count("https://cdn.test/v/s2.ts"))
        for (i in listOf(0, 1, 3, 4, 5)) assertEquals("a part that was never refused is fetched once", 1, h.cdn.count("https://cdn.test/v/s$i.ts"))
    }

    @Test(timeout = 180_000) fun everyKindOfRefusalGetsThreeMoreTriesThenTheLinkCountsAsExpired() {
        for (status in listOf(401, 403, 410)) {
            val h = H()
            val (pl, _) = plainStream(h, 4, 5_000)
            h.cdn.statusFor["https://cdn.test/v/s2.ts"] = status
            val f = h.await(h.enqueue(pl), "failure") { it?.state == DlState.FAILED }!!
            assertEquals("$status", Reason.LINK_EXPIRED, f.reason); assertEquals(status, f.detail)
            assertEquals("$status: the first try and three more", 4, h.cdn.count("https://cdn.test/v/s2.ts"))
        }
    }

    @Test(timeout = 180_000) fun anySuccessGivesTheTriesBackSoRefusalsAtSeveralPartsAllPassOneByOne() {
        val h = H()
        val (pl, expected) = plainStream(h, 8, 10_000)
        for (i in listOf(1, 3, 5, 7)) h.cdn.denyFirst["https://cdn.test/v/s$i.ts"] = 3    // each of four parts is refused three times and then served
        val v = h.completed(h.enqueue(pl))
        assertArrayEquals(expected, h.out(v))
        for (i in listOf(1, 3, 5, 7)) assertEquals(4, h.cdn.count("https://cdn.test/v/s$i.ts"))
    }

    @Test(timeout = 180_000) fun whileOnePartIsBeingTriedAgainTheOtherWorkersStartNothingNew() {
        val h = H(config = Config(maxActive = 2, maxConnsPerDownload = 3, maxConnsTotal = 6, windowBytes = 0, checkpointMs = 40, stallMs = 60_000, backoffBaseMs = 1, backoffCapMs = 4, denyDelaysMs = listOf(150L, 150L, 150L)))
        h.cdn.chunkDelayMs = 25                                                          // a part takes about 100 ms, so the other workers are busy when the refusal lands
        val (pl, expected) = plainStream(h, 9, 30_000)
        val served = CopyOnWriteArrayList<String>(); val refused = java.util.concurrent.atomic.AtomicInteger()
        h.cdn.gate = { r -> if (r.url == "https://cdn.test/v/s1.ts" && refused.get() < 2) { refused.incrementAndGet(); 403 } else { served.add(r.url); null } }
        val v = h.completed(h.enqueue(pl))
        assertArrayEquals(expected, h.out(v))
        val firstS1Ok = served.indexOf("https://cdn.test/v/s1.ts")
        val firstLater = listOf(4, 5, 6, 7, 8).map { served.indexOf("https://cdn.test/v/s$it.ts") }.filter { it >= 0 }.min()
        assertTrue("no part beyond the first three workers' own was started before the refused one was served (served: $served)", firstS1Ok in 0 until firstLater)
    }

    @Test(timeout = 180_000) fun aMissingPartIsTriedAgainOnceOtherPartsWereFetchedButAMissingFirstPartFailsAtOnce() {
        val h = H()
        val (pl, expected) = plainStream(h, 6, 20_000)
        h.cdn.chunkDelayMs = 3
        val misses = java.util.concurrent.atomic.AtomicInteger()
        h.cdn.gate = { r -> if (r.url == "https://cdn.test/v/s4.ts" && misses.getAndIncrement() < 2) 404 else null }  // a CDN edge that does not have the part yet
        val v = h.completed(h.enqueue(pl))
        assertArrayEquals(expected, h.out(v)); assertEquals(3, h.cdn.count("https://cdn.test/v/s4.ts"))
        val h2 = H()
        val (pl2, _) = plainStream(h2, 3, 5_000)
        h2.cdn.statusFor["https://cdn.test/v/s0.ts"] = 404
        val f = h2.await(h2.enqueue(pl2), "failure") { it?.state == DlState.FAILED }!!
        assertEquals(Reason.HTTP, f.reason); assertEquals(404, f.detail)
    }

    // ---- EY-8 (research/REVIEW-EXTERNAL-2.md section 4.5): what the download carries, and the header ladder
    private val player = mapOf("Referer" to "https://player.test/", "Origin" to "https://player.test")
    private val site = mapOf("Referer" to "https://site.test/", "Origin" to "https://site.test")

    private fun enqueueWithLadder(h: H, pl: String, first: Map<String, String>, ladder: List<Map<String, String>>): Long =
        h.engine.enqueue(StreamSource("https://cdn.test/v/index.m3u8", pl, "https://site.test/watch", "My clip", first, masterUrl = "https://cdn.test/v/master.m3u8",
            frame = "https://player.test/embed/7", headerSets = ladder, madeAt = 1_700_000_000_000L, expiresAt = 1_700_000_600_000L))

    @Test(timeout = 180_000) fun theRecoveryDataIsKeptWhileTheDownloadLivesAndDroppedWhenItIsFinished() {
        val h = H(); h.cdn.chunkDelayMs = 6; h.cdn.chunk = 2048
        val (pl, expected) = plainStream(h, 8, 60_000)
        val id = enqueueWithLadder(h, pl, site, listOf(site, player, emptyMap()))
        h.await(id, "progress") { it != null && it.state == DlState.RUNNING && it.done > 100_000 }
        h.engine.pause(id)
        h.await(id, "paused") { it?.state == DlState.PAUSED_USER }
        h.eventually("the paused record is stored") { h.store.rows[id]?.state == DlState.PAUSED_USER }
        val r = h.store.rows[id]!!
        assertEquals("https://cdn.test/v/master.m3u8", r.masterUrl); assertEquals("https://player.test/embed/7", r.frame)
        assertEquals(listOf(site, player, emptyMap<String, String>()), r.headerSets)
        assertEquals(1_700_000_000_000L, r.madeAt); assertEquals(1_700_000_600_000L, r.expiresAt)
        h.engine.resume(id)
        val v = h.completed(id)
        assertArrayEquals(expected, h.out(v))
        h.eventually("the finished record keeps none of it") { h.store.rows[id]?.let { it.state == DlState.COMPLETED && it.masterUrl == null && it.frame == null && it.headerSets.isEmpty() && it.headers.isEmpty() } == true }
    }

    @Test(timeout = 180_000) fun aServerThatWantsThePlayersAddressGetsTheNextSetOfTheLadderAtOnceAndItStays() {
        val h = H(); h.cdn.chunkDelayMs = 6; h.cdn.chunk = 2048
        val (pl, expected) = plainStream(h, 8, 60_000)
        h.cdn.gate = { r -> if (r.headers["Referer"] == "https://player.test/") null else 403 }
        val id = enqueueWithLadder(h, pl, site, listOf(site, player, emptyMap()))
        h.await(id, "progress") { it != null && it.state == DlState.RUNNING && it.done > 100_000 }
        h.engine.pause(id)
        h.await(id, "paused") { it?.state == DlState.PAUSED_USER }
        h.eventually("the working set is stored") { h.store.rows[id]?.let { it.state == DlState.PAUSED_USER && it.headers == player } == true }
        h.engine.resume(id)
        val v = h.completed(id)
        assertArrayEquals(expected, h.out(v))
        // nothing of the download was in yet, so the headers were suspected first: no short waits were spent on the wrong ones, and the workers that were refused meanwhile took the new set without using a try
        val refused = h.cdn.seen.count { it.second != player }
        assertTrue("only the first requests were refused, not four per part ($refused)", refused <= 4)
    }

    @Test(timeout = 180_000) fun refusalsThatStartHalfWayAreAskedAgainBeforeTheLadderIsTried() {
        val h = H()
        val (pl, expected) = plainStream(h, 8, 10_000)
        h.cdn.chunkDelayMs = 2
        val passed = java.util.concurrent.atomic.AtomicInteger()
        h.cdn.gate = { r -> if (passed.get() >= 3 && r.headers["Referer"] != "https://player.test/") 403 else { passed.incrementAndGet(); null } }
        val id = enqueueWithLadder(h, pl, site, listOf(site, player, emptyMap()))
        val v = h.completed(id)
        assertArrayEquals(expected, h.out(v))
        val perPart = h.cdn.seen.filter { it.second == site }.groupingBy { it.first }.eachCount()
        assertTrue("the first refused part was asked for again with the same headers first: $perPart", (perPart.values.maxOrNull() ?: 0) >= 4)
        assertTrue("and the set that worked was used from then on", h.cdn.seen.any { it.second == player })
    }

    @Test(timeout = 180_000) fun whenNoSetOfTheLadderWorksTheLinkCountsAsExpiredAndTheFirstHeadersStay() {
        val h = H()
        val (pl, _) = plainStream(h, 4, 5_000)
        h.cdn.statusFor["https://cdn.test/v/s1.ts"] = 403                           // refused whatever is sent
        val id = enqueueWithLadder(h, pl, site, listOf(site, player, emptyMap()))
        val f = h.await(id, "failure") { it?.state == DlState.FAILED }!!
        assertEquals(Reason.LINK_EXPIRED, f.reason)
        assertEquals("the first try, three short waits, and the two other sets", 6, h.cdn.count("https://cdn.test/v/s1.ts"))
        h.eventually("the stored headers are the first set again") { h.store.rows[id]?.headers == site }
    }

    @Test(timeout = 180_000) fun liveDrmAndUnreadablePlaylistsAreRefused() {
        val h = H()
        val live = h.await(h.enqueue("#EXTM3U\n#EXT-X-TARGETDURATION:4\n#EXTINF:4,\na.ts\n"), "live") { it?.state == DlState.FAILED }!!
        assertEquals(Reason.LIVE, live.reason)
        val drm = h.await(h.enqueue("#EXTM3U\n#EXT-X-KEY:METHOD=SAMPLE-AES,URI=\"skd://x\",KEYFORMAT=\"com.apple.streamingkeydelivery\"\n#EXTINF:4,\na.ts\n#EXT-X-ENDLIST\n"), "drm") { it?.state == DlState.FAILED }!!
        assertEquals(Reason.DRM, drm.reason)
        val junk = h.await(h.enqueue("<html>forbidden</html>"), "junk") { it?.state == DlState.FAILED }!!
        assertEquals(Reason.BAD_PLAYLIST, junk.reason)
        assertTrue(h.sinks.sinks.isEmpty())                                           // nothing was created for any of them
    }

    @Test(timeout = 180_000) fun losingTheNetworkWaitsAndTheReturnContinues() {
        val h = H(); h.cdn.chunkDelayMs = 4; h.cdn.chunk = 2048
        val (pl, expected) = plainStream(h, 8, 30_000)
        val id = h.enqueue(pl)
        h.await(id, "progress") { it != null && it.state == DlState.RUNNING && it.done > 40_000 }
        h.net.online = false; h.engine.onNetwork()
        h.await(id, "waiting") { it?.state == DlState.WAITING_NETWORK }
        h.cdn.chunkDelayMs = 0
        h.net.online = true; h.engine.onNetwork()
        val v = h.completed(id)
        assertArrayEquals(expected, h.out(v))
    }

    @Test(timeout = 180_000) fun cancelRemovesTheOutputAndTheStaging() {
        val h = H(); h.cdn.chunkDelayMs = 4; h.cdn.chunk = 2048
        val (pl, _) = plainStream(h, 8, 30_000)
        val id = h.enqueue(pl)
        val uri = h.await(id, "progress") { it != null && it.state == DlState.RUNNING && it.done > 40_000 && it.destUri != null }!!.destUri!!
        h.engine.cancel(id)
        h.await(id, "gone") { it == null }
        assertTrue(h.sinks.sinks[uri]!!.discarded || h.sinks.deleted.contains(uri))
        assertNull(h.store.rows[id])
        assertTrue(h.store.stagedFiles(id).isEmpty())
    }

    @Test(timeout = 180_000) fun cancelWhilePausedRemovesTheOutputAndTheStaging() {
        val h = H(); h.cdn.chunkDelayMs = 4; h.cdn.chunk = 2048
        val (pl, _) = plainStream(h, 8, 30_000)
        val id = h.enqueue(pl)
        val uri = h.await(id, "progress") { it != null && it.state == DlState.RUNNING && it.done > 40_000 && it.destUri != null }!!.destUri!!
        h.engine.pause(id)
        h.await(id, "paused") { it?.state == DlState.PAUSED_USER }
        assertTrue("the paused job keeps its staged parts for the resume", h.store.stagedFiles(id).isNotEmpty())
        h.engine.cancel(id)
        h.await(id, "gone") { it == null }
        assertTrue(h.sinks.sinks[uri]!!.discarded || h.sinks.deleted.contains(uri))
        assertNull(h.store.rows[id])
        assertTrue(h.store.stagedFiles(id).isEmpty())
    }

    @Test(timeout = 180_000) fun clearingAFailedSaveDeletesItsHalfFileAndItsStaging() {
        val h = H()
        val failed = StreamRec(1L).also { it.state = DlState.FAILED; it.destUri = "mem://9/half.mp4" }
        val done = StreamRec(2L).also { it.state = DlState.COMPLETED; it.destUri = "mem://9/whole.mp4" }
        h.store.rows[1L] = failed; h.store.rows[2L] = done
        java.io.File(h.store.dir(1L), "p0.part").writeText("staged")
        h.engine.restore()
        h.engine.clearFinished()
        h.await(1L, "failed row gone") { it == null }; h.await(2L, "finished row gone") { it == null }
        h.eventually("failed row deleted from the store") { h.store.rows[1L] == null && h.store.rows[2L] == null }
        assertTrue("mem://9/half.mp4" in h.sinks.deleted)
        assertFalse("mem://9/whole.mp4" in h.sinks.deleted)
        assertTrue(h.store.stagedFiles(1L).isEmpty())
    }

    @Test(timeout = 180_000) fun aCancelThatWasCutOffIsFinishedAtTheNextStart() {
        val h = H()
        h.store.rows[1L] = StreamRec(1L).also { it.state = DlState.CANCELED; it.destUri = "mem://9/half.mp4" }
        java.io.File(h.store.dir(1L), "p0.part").writeText("staged")
        h.engine.restore()
        assertNull(h.view(1L)); assertNull(h.store.rows[1L])
        assertTrue("mem://9/half.mp4" in h.sinks.deleted)
        assertTrue(h.store.stagedFiles(1L).isEmpty())
    }

    /** A finisher that "converts" by making a new output of its own and counting how often it was asked. */
    private class FakeFinisher(val sinks: FakeSinks, val result: ((StreamFinisher.Joined) -> StreamFinisher.Converted?)? = null) : StreamFinisher {
        val asked = java.util.concurrent.CopyOnWriteArrayList<StreamFinisher.Joined>()
        val merges = java.util.concurrent.CopyOnWriteArrayList<StreamFinisher.Merge>()
        @Volatile var mergeResult: ((StreamFinisher.Merge) -> StreamFinisher.Converted?)? = null
        override fun merge(m: StreamFinisher.Merge): StreamFinisher.Converted? {
            merges.add(m)
            mergeResult?.let { return it(m) }
            val sink = sinks.create(m.stem + ".mp4", "video/mp4", -1, m.priv)
            sink.pwrite(0, ByteArray(20), 0, 20)
            return StreamFinisher.Converted(sink.publish()!!, m.stem + ".mp4", "video/mp4", 20)
        }
        override fun convert(j: StreamFinisher.Joined): StreamFinisher.Converted? {
            asked.add(j)
            result?.let { return it(j) }
            val sink = sinks.create(j.stem + ".mp4", "video/mp4", -1, j.priv)
            sink.pwrite(0, ByteArray(10), 0, 10)
            return StreamFinisher.Converted(sink.publish()!!, j.stem + ".mp4", "video/mp4", 10)
        }
    }

    @Test(timeout = 180_000) fun aTsStreamIsHandedToTheFinisherAndReplacedByItsResult() {
        val sinks = FakeSinks(); val fin = FakeFinisher(sinks)
        val h = H(sinks = sinks, finisher = fin)
        val (pl, expected) = plainStream(h, 4, 20_000)
        val v = h.completed(h.enqueue(pl))
        assertEquals(1, fin.asked.size); assertEquals("ts", fin.asked[0].container); assertEquals(expected.size.toLong(), fin.asked[0].size)
        assertEquals("My clip.mp4", v.name); assertEquals("video/mp4", v.mime); assertEquals(10L, v.total)
        assertTrue("the .ts was deleted", sinks.deleted.contains(fin.asked[0].uri))
        assertEquals(DlState.COMPLETED, h.awaitStoredState(v.id))
    }

    @Test(timeout = 180_000) fun aRefusingOrFailingFinisherKeepsTheTs() {
        for (mode in listOf("null", "throws")) {
            val sinks = FakeSinks()
            val fin = FakeFinisher(sinks) { if (mode == "throws") throw IllegalStateException("muxer said no") else null }
            val h = H(sinks = sinks, finisher = fin)
            val (pl, expected) = plainStream(h, 3, 10_000)
            val v = h.completed(h.enqueue(pl))
            assertEquals(1, fin.asked.size)
            assertEquals("My clip.ts", v.name); assertEquals("video/mp2t", v.mime)
            assertArrayEquals(expected, h.out(v))
            assertTrue(sinks.deleted.isEmpty())
        }
    }

    @Test(timeout = 180_000) fun fragmentedMp4IsNotHandedToTheFinisher() {
        val sinks = FakeSinks(); val fin = FakeFinisher(sinks)
        val h = H(sinks = sinks, finisher = fin)
        h.cdn.files["https://cdn.test/v/main.mp4"] = testBytes(3_000, 5)
        h.completed(h.enqueue("#EXTM3U\n#EXT-X-TARGETDURATION:6\n#EXT-X-MAP:URI=\"main.mp4\",BYTERANGE=\"500@0\"\n#EXTINF:6,\n#EXT-X-BYTERANGE:1000@500\nmain.mp4\n#EXT-X-ENDLIST\n"))
        assertTrue("an fMP4 stream already plays as it is", fin.asked.isEmpty())
    }

    @Test(timeout = 180_000) fun aTsStreamWithDiscontinuitiesIsHandedOverAsPartsWithTheirByteRanges() {
        val sinks = FakeSinks(); val fin = FakeFinisher(sinks)
        val h = H(sinks = sinks, finisher = fin)
        val (pl, expected) = plainStream(h, 5, 5_000)
        // runs: [s0] [s1 s2] [s3 s4]
        val marked = pl.replace("#EXTINF:4.0,\ns1.ts", "#EXT-X-DISCONTINUITY\n#EXTINF:4.0,\ns1.ts").replace("#EXTINF:4.0,\ns3.ts", "#EXT-X-DISCONTINUITY\n#EXTINF:4.0,\ns3.ts")
        val v = h.completed(h.enqueue(marked))
        assertEquals(1, fin.asked.size)
        val parts = fin.asked[0].parts
        assertEquals(listOf(0L, 5_000L, 15_000L), parts.map { it.offset })
        assertEquals(listOf(5_000L, 10_000L, 10_000L), parts.map { it.length })
        assertEquals(listOf(4_000L, 8_000L, 8_000L), parts.map { it.durationMs })
        assertEquals(expected.size.toLong(), parts.sumOf { it.length })
        assertEquals("My clip.mp4", v.name)
    }

    @Test(timeout = 180_000) fun aTsStreamWithoutDiscontinuitiesHasNoParts() {
        val sinks = FakeSinks(); val fin = FakeFinisher(sinks)
        val h = H(sinks = sinks, finisher = fin)
        val (pl, _) = plainStream(h, 3, 5_000)
        h.completed(h.enqueue(pl))
        assertTrue(fin.asked[0].parts.isEmpty())
    }

    @Test fun partsOfIgnoresPairsThatDoNotFitAndNeedsAtLeastTwoRuns() {
        val seg = { d: Long -> Hls.Seg("u", d, -1, -1, -1, 0, false) }
        val segs = listOf(seg(4000), seg(4000), seg(4000), seg(2000))
        assertTrue(StreamEngine.partsOf("", segs, 400).isEmpty())
        assertTrue("a pair past the end of the file", StreamEngine.partsOf("2:900;", segs, 400).isEmpty())
        assertTrue("an index past the last segment", StreamEngine.partsOf("9:100;", segs, 400).isEmpty())
        assertTrue("garbage", StreamEngine.partsOf("x:y;;:;3", segs, 400).isEmpty())
        val p = StreamEngine.partsOf("2:100;1:50;3:300;", segs, 400) // 1:50 is out of order (index below the last kept one) and dropped
        assertEquals(listOf(0L, 100L, 300L), p.map { it.offset })
        assertEquals(listOf(100L, 200L, 100L), p.map { it.length })
        assertEquals(listOf(8_000L, 4_000L, 2_000L), p.map { it.durationMs })
    }

    @Test(timeout = 180_000) fun aDashRepresentationIsDownloadedFromItsManifest() {
        val h = H()
        val init = testBytes(700, 1); val segs = (1..4).map { testBytes(20_000 + it * 100, 40L + it) }
        h.cdn.files["https://cdn.test/d/vid/init.mp4"] = init
        segs.forEachIndexed { i, b -> h.cdn.files["https://cdn.test/d/vid/seg-${i + 1}.m4s"] = b }
        val aInit = testBytes(500, 2); val aSegs = (1..4).map { testBytes(5_000 + it, 80L + it) }
        h.cdn.files["https://cdn.test/d/aud/init.mp4"] = aInit
        aSegs.forEachIndexed { i, b -> h.cdn.files["https://cdn.test/d/aud/seg-${i + 1}.m4s"] = b }
        val mpd = """<MPD type="static" mediaPresentationDuration="PT8S"><Period>
            <AdaptationSet mimeType="video/mp4"><SegmentTemplate timescale="1000" duration="2000" initialization="vid/init.mp4" media="vid/seg-${'$'}Number${'$'}.m4s"/><Representation id="v1" bandwidth="800000" width="640" height="360" codecs="avc1.42c01e"/></AdaptationSet>
            <AdaptationSet mimeType="audio/mp4"><SegmentTemplate timescale="1000" duration="2000" initialization="aud/init.mp4" media="aud/seg-${'$'}Number${'$'}.m4s"/><Representation id="a1" bandwidth="96000" codecs="mp4a.40.2"/></AdaptationSet>
            </Period></MPD>"""
        h.cdn.files["https://cdn.test/d/manifest.mpd"] = mpd.toByteArray()
        val v = h.completed(h.engine.enqueue(StreamSource("https://cdn.test/d/manifest.mpd", null, null, "Clip - 360p", repId = "v1")))
        assertArrayEquals(init + segs.reduce { a, b -> a + b }, h.out(v))
        assertEquals("Clip - 360p.mp4", h.sinks.sinks[v.destUri]!!.name)
        val a = h.completed(h.engine.enqueue(StreamSource("https://cdn.test/d/manifest.mpd", null, null, "Clip - sound", repId = "a1", ext = "m4a")))
        assertArrayEquals(aInit + aSegs.reduce { x, y -> x + y }, h.out(a))
        assertEquals("Clip - sound.m4a", h.sinks.sinks[a.destUri]!!.name); assertEquals("audio/mp4", a.mime)
    }

    /** A DASH-like pair: a picture representation and a sound representation of one video, in one manifest. */
    private fun dashPair(h: H): Triple<String, ByteArray, ByteArray> {
        val vSegs = (1..4).map { testBytes(30_000, 500L + it) }; val aSegs = (1..4).map { testBytes(6_000, 600L + it) }
        val vi = testBytes(600, 7); val ai = testBytes(400, 8)
        h.cdn.files["https://cdn.test/p/v/init.mp4"] = vi; h.cdn.files["https://cdn.test/p/a/init.mp4"] = ai
        vSegs.forEachIndexed { i, b -> h.cdn.files["https://cdn.test/p/v/s${i + 1}.m4s"] = b }
        aSegs.forEachIndexed { i, b -> h.cdn.files["https://cdn.test/p/a/s${i + 1}.m4s"] = b }
        val mpd = "<MPD type=\"static\" mediaPresentationDuration=\"PT8S\"><Period>" +
            "<AdaptationSet mimeType=\"video/mp4\"><SegmentTemplate timescale=\"1000\" duration=\"2000\" initialization=\"v/init.mp4\" media=\"v/s${'$'}Number${'$'}.m4s\"/><Representation id=\"v\" bandwidth=\"800000\" width=\"640\" height=\"360\" codecs=\"avc1.42c01e\"/></AdaptationSet>" +
            "<AdaptationSet mimeType=\"audio/mp4\"><SegmentTemplate timescale=\"1000\" duration=\"2000\" initialization=\"a/init.mp4\" media=\"a/s${'$'}Number${'$'}.m4s\"/><Representation id=\"a\" bandwidth=\"96000\" codecs=\"mp4a.40.2\"/></AdaptationSet></Period></MPD>"
        h.cdn.files["https://cdn.test/p/m.mpd"] = mpd.toByteArray()
        return Triple("https://cdn.test/p/m.mpd", vi + vSegs.reduce { a, b -> a + b }, ai + aSegs.reduce { a, b -> a + b })
    }

    private fun pairSource(url: String) = StreamSource(url, null, null, "Clip - 360p", repId = "v", companion = StreamSource(url, null, null, "Clip - sound", repId = "a", ext = "m4a"))

    @Test(timeout = 180_000) fun pictureAndSoundAreDownloadedTogetherAndMergedIntoOneFile() {
        val sinks = FakeSinks(); val fin = FakeFinisher(sinks)
        val h = H(sinks = sinks, finisher = fin); h.cdn.chunkDelayMs = 2
        val (url, video, sound) = dashPair(h)
        val id = h.engine.enqueue(pairSource(url))
        h.await(id, "listed") { it != null }
        assertEquals("one row for the pair", 1, h.engine.views().size)
        val v = h.completed(id)
        assertEquals(1, fin.merges.size)
        val m = fin.merges[0]
        assertArrayEquals(video, sinks.sinks[m.videoUri]!!.bytes); assertArrayEquals(sound, sinks.sinks[m.audioUri]!!.bytes)   // the merger got both finished files
        assertEquals("Clip - 360p.mp4", v.name); assertEquals(20L, v.total)
        assertTrue(sinks.deleted.containsAll(listOf(m.videoUri, m.audioUri)))                                                  // the two parts were removed
        assertEquals("only the merged file is a download", 1, h.engine.views().size)
        h.eventually("the hidden sound record is gone too") { h.store.rows.size == 1 && h.store.rows.values.count { it.parentId == 0L && it.id == id } == 1 }
    }

    /** AUD9 (K2): with "Downloads at the same time" = 1 the picture took the only slot, then waited for a sound job that could never start. */
    @Test(timeout = 180_000) fun aPairFinishesWithOneSlot() {
        val sinks = FakeSinks(); val fin = FakeFinisher(sinks)
        val h = H(sinks = sinks, finisher = fin, config = Config(maxActive = 1, maxConnsPerDownload = 3, maxConnsTotal = 6, windowBytes = 0, checkpointMs = 40, stallMs = 60_000, backoffBaseMs = 1, backoffCapMs = 4, denyDelaysMs = listOf(1L, 2L, 3L)))
        val (url, video, sound) = dashPair(h)
        val v = h.completed(h.engine.enqueue(pairSource(url)))
        assertEquals(1, fin.merges.size)
        assertArrayEquals(video, sinks.sinks[fin.merges[0].videoUri]!!.bytes); assertArrayEquals(sound, sinks.sinks[fin.merges[0].audioUri]!!.bytes)
        assertEquals("Clip - 360p.mp4", v.name)
    }

    /** AUD9 (K2): two slots, one held by another long download: the pair's sound gets the slot its waiting picture frees, and the limit is never exceeded by two byte-moving jobs. */
    @Test(timeout = 180_000) fun aPairFinishesWhileAnotherDownloadHoldsTheSecondSlot() {
        val sinks = FakeSinks(); val fin = FakeFinisher(sinks)
        val h = H(sinks = sinks, finisher = fin)
        val (other, _) = plainStream(h, 40, 20_000)
        h.cdn.chunkDelayMs = 3; h.cdn.chunk = 2048
        val busy = h.enqueue(other)
        h.await(busy, "the other download runs") { it?.state == DlState.RUNNING }
        val (url, _, _) = dashPair(h)
        val v = h.completed(h.engine.enqueue(pairSource(url)))
        assertEquals(DlState.COMPLETED, v.state); assertEquals(1, fin.merges.size)
        h.completed(busy)
    }

    @Test(timeout = 180_000) fun aMergeThatIsRefusedKeepsBothFiles() {
        val sinks = FakeSinks(); val fin = FakeFinisher(sinks).also { it.mergeResult = { null } }
        val h = H(sinks = sinks, finisher = fin)
        val (url, video, sound) = dashPair(h)
        val v = h.completed(h.engine.enqueue(pairSource(url)))
        assertArrayEquals(video, h.out(v)); assertEquals("Clip - 360p (picture).mp4", v.name)
        val all = h.engine.views()
        assertEquals("the sound is now a download of its own", 2, all.size)
        val a = all.first { it.id != v.id }
        assertEquals("Clip - sound.m4a", a.name); assertArrayEquals(sound, h.out(a)); assertEquals(DlState.COMPLETED, a.state)
    }

    @Test(timeout = 180_000) fun aFailingSoundFailsThePictureToo() {
        val h = H(); val (url, _, _) = dashPair(h)
        h.cdn.statusFor["https://cdn.test/p/a/s2.m4s"] = 404
        val v = h.await(h.engine.enqueue(pairSource(url)), "failure") { it?.state == DlState.FAILED }!!
        assertEquals(Reason.HTTP, v.reason); assertEquals(404, v.detail)
        assertEquals(1, h.engine.views().size)
    }

    @Test(timeout = 90_000) fun pauseAndResumeCoverTheWholePair() {
        val sinks = FakeSinks(); val fin = FakeFinisher(sinks)
        val h = H(sinks = sinks, finisher = fin); h.cdn.chunkDelayMs = 6; h.cdn.chunk = 2048
        val (url, _, _) = dashPair(h)
        val id = h.engine.enqueue(pairSource(url))
        h.await(id, "progress") { it != null && it.state == DlState.RUNNING && it.done > 20_000 }
        h.engine.pause(id)
        h.await(id, "paused") { it?.state == DlState.PAUSED_USER }
        Thread.sleep(300)
        val n = h.cdn.requests.size; Thread.sleep(300)
        assertEquals("both halves stopped", n, h.cdn.requests.size)
        h.cdn.chunkDelayMs = 0
        h.engine.resume(id)
        h.completed(id)
        assertEquals(1, fin.merges.size)
    }

    @Test(timeout = 180_000) fun cancelRemovesBothHalves() {
        val h = H(); h.cdn.chunkDelayMs = 6; h.cdn.chunk = 2048
        val (url, _, _) = dashPair(h)
        val id = h.engine.enqueue(pairSource(url))
        h.await(id, "progress") { it != null && it.state == DlState.RUNNING && it.done > 20_000 }
        h.engine.cancel(id)
        h.await(id, "gone") { it == null }
        val end = System.currentTimeMillis() + 5_000
        while (h.store.rows.isNotEmpty() && System.currentTimeMillis() < end) Thread.sleep(10)
        assertTrue("no hidden record left", h.store.rows.isEmpty()); assertTrue(h.engine.views().isEmpty())
    }

    @Test(timeout = 180_000) fun theEstimateTracksTheRealSizeWhileItRuns() {
        val h = H(); h.cdn.chunkDelayMs = 5; h.cdn.chunk = 4096
        val (pl, expected) = plainStream(h, 16, 40_000)
        val id = h.enqueue(pl)                                                          // no size guess: it comes from the segments fetched so far
        val mid = h.await(id, "past half way") { it != null && it.state == DlState.RUNNING && it.done > expected.size * 6 / 10 }!!
        assertTrue(mid.estimated)
        val ratio = mid.total.toDouble() / expected.size
        assertTrue("the estimate was $ratio of the real size", ratio in 0.85..1.2)     // a counter that kept counting appended segments twice made it half
        h.completed(id)
    }

    @Test(timeout = 180_000) fun theSizeIsAnEstimateUntilItIsKnown() {
        val h = H(); h.cdn.chunkDelayMs = 3; h.cdn.chunk = 4096
        val (pl, expected) = plainStream(h, 10, 40_000)
        val id = h.enqueue(pl, est = 500_000)
        val early = h.await(id, "an estimate") { it != null && it.total > 0 }!!
        assertTrue(early.estimated)
        val v = h.completed(id)
        assertFalse(v.estimated); assertEquals(expected.size.toLong(), v.total)
    }

    // ---- AO2: the size shown while a stream downloads

    /** Parts whose length in seconds is listed in [secs], every second of video weighing [bytesPerSec] bytes. */
    private fun ratedStream(h: H, secs: List<Int>, bytesPerSec: Int): Pair<String, ByteArray> {
        val all = java.io.ByteArrayOutputStream()
        val sb = StringBuilder("#EXTM3U\n#EXT-X-VERSION:3\n#EXT-X-TARGETDURATION:6\n#EXT-X-MEDIA-SEQUENCE:0\n")
        secs.forEachIndexed { i, s -> val b = testBytes(s * bytesPerSec, 500L + i); h.cdn.files["https://cdn.test/v/r$i.ts"] = b; all.write(b); sb.append("#EXTINF:$s.0,\nr$i.ts\n") }
        sb.append("#EXT-X-ENDLIST\n")
        return sb.toString() to all.toByteArray()
    }

    @Test(timeout = 180_000) fun aPoorFirstGuessGivesWayToWhatTheSegmentsWeigh() {
        val h = H(); h.cdn.chunkDelayMs = 5; h.cdn.chunk = 4096
        val (pl, expected) = plainStream(h, 16, 40_000)                                  // 640 000 bytes
        val id = h.enqueue(pl, est = 1_000_000)                                          // a playlist's peak rate: 56 % too high
        val mid = h.await(id, "a good part in") { it != null && it.state == DlState.RUNNING && it.done > expected.size * 4 / 10 }!!
        val err = (mid.total - expected.size).toDouble() / expected.size
        assertTrue("the figure was ${mid.total} for a file of ${expected.size} ($err)", Math.abs(err) < 0.1)
        h.completed(id)
    }

    @Test(timeout = 180_000) fun theFigureFollowsSecondsOfVideoNotTheNumberOfParts() {
        // 5 short parts then 5 long ones at the same rate: counting parts from the short ones would halve the size
        val h = H(); h.cdn.chunkDelayMs = 25; h.cdn.chunk = 4096
        val (pl, expected) = ratedStream(h, listOf(2, 2, 2, 2, 2, 6, 6, 6, 6, 6), 10_000)     // 40 s, 400 000 bytes
        val id = h.enqueue(pl)
        val early = h.await(id, "the first parts in") { it != null && it.state == DlState.RUNNING && it.total > 0 }!!      // the first moment there is any figure: two short parts are in
        val ratio = early.total.toDouble() / expected.size
        assertTrue("after ${early.done} bytes the figure was ${early.total} of ${expected.size}", ratio in 0.9..1.1)
        h.completed(id)
    }

    @Test(timeout = 180_000) fun theFinishedFileIsComparedWithWhatWasShown() {
        val h = H(); h.cdn.chunkDelayMs = 1
        val (pl, expected) = plainStream(h, 10, 40_000)
        assertTrue(h.engine.sizeReport().contains("no stream download has finished"))
        val id = h.enqueue(pl, est = 500_000)
        h.completed(id)
        val r = h.engine.sizeReport()
        assertTrue(r, r.startsWith("#1 shown ") && r.contains("(+25%)") && expected.size == 400_000)
        assertFalse("no name of any video in what is pasted around", r.contains("My clip"))
    }

    // ---- RVW1 (research/REVIEW_2026-11-20_DOWNLOAD.md): V1 patience for playlist and key reads, V2 servers that ignore Range, S5 the key answer is bounded

    @Test(timeout = 180_000) fun aResetOnTheFirstReadOfThePlaylistIsTriedAgainInsteadOfFailingTheDownload() {
        val h = H()
        val (pl, expected) = plainStream(h, 4, 20_000)
        h.cdn.files["https://cdn.test/v/index.m3u8"] = pl.toByteArray()
        h.cdn.failFirst["https://cdn.test/v/index.m3u8"] = 2                       // a reset, a reset, then the list (every variant but the first arrives without its text)
        val v = h.completed(h.engine.enqueue(StreamSource("https://cdn.test/v/index.m3u8", null, null, "Clip - 720p")))
        assertArrayEquals(expected, h.out(v))
        assertEquals(3, h.cdn.count("https://cdn.test/v/index.m3u8"))
    }

    @Test(timeout = 180_000) fun aPlaylistThatStaysUnreachableFailsAsANetworkProblemNotAsAStorageProblem() {
        val h = H()
        h.cdn.files["https://cdn.test/v/index.m3u8"] = "#EXTM3U\n#EXTINF:4,\na.ts\n#EXT-X-ENDLIST\n".toByteArray()
        h.cdn.failFirst["https://cdn.test/v/index.m3u8"] = 100
        val v = h.await(h.engine.enqueue(StreamSource("https://cdn.test/v/index.m3u8", null, null, "Clip")), "failure") { it?.state == DlState.FAILED }!!
        assertEquals("was 'could not write the file' (STORAGE) before", Reason.NETWORK, v.reason)
    }

    @Test(timeout = 180_000) fun aServerAnsweringTheListWith503ThenTheListIsAskedAgain() {
        val h = H()
        val (pl, expected) = plainStream(h, 3, 10_000)
        h.cdn.files["https://cdn.test/v/index.m3u8"] = pl.toByteArray()
        val n = java.util.concurrent.atomic.AtomicInteger()
        h.cdn.gate = { req -> if (req.url.endsWith("index.m3u8") && n.getAndIncrement() < 2) 503 else null }
        val v = h.completed(h.engine.enqueue(StreamSource("https://cdn.test/v/index.m3u8", null, null, "Clip")))
        assertArrayEquals(expected, h.out(v))
    }

    @Test(timeout = 180_000) fun aResetOnTheKeyRequestIsTriedAgain() {
        val h = H()
        val key = testBytes(16, 7)
        h.cdn.files["https://cdn.test/v/key.bin"] = key
        h.cdn.failFirst["https://cdn.test/v/key.bin"] = 2
        val plain = java.io.ByteArrayOutputStream()
        val sb = StringBuilder("#EXTM3U\n#EXT-X-TARGETDURATION:4\n#EXT-X-MEDIA-SEQUENCE:0\n#EXT-X-KEY:METHOD=AES-128,URI=\"key.bin\"\n")
        for (i in 0 until 3) {
            val p = testBytes(9_000 + i, 500L + i); plain.write(p)
            val c = Cipher.getInstance("AES/CBC/PKCS5Padding"); c.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(Hls.sequenceIv(i.toLong())))
            h.cdn.files["https://cdn.test/v/e$i.ts"] = c.doFinal(p); sb.append("#EXTINF:4,\ne$i.ts\n")
        }
        sb.append("#EXT-X-ENDLIST\n")
        val v = h.completed(h.enqueue(sb.toString()))
        assertArrayEquals(plain.toByteArray(), h.out(v))
    }

    @Test(timeout = 180_000) fun aPlaylistThatRepeatsTheSameKeyTagBeforeEverySegmentAsksForTheKeyOnce() {
        val h = H()
        val key = testBytes(16, 8)
        h.cdn.files["https://cdn.test/v/key.bin"] = key
        val plain = java.io.ByteArrayOutputStream()
        val sb = StringBuilder("#EXTM3U\n#EXT-X-TARGETDURATION:4\n#EXT-X-MEDIA-SEQUENCE:0\n")
        for (i in 0 until 8) {
            val p = testBytes(6_000 + i, 700L + i); plain.write(p)
            val c = Cipher.getInstance("AES/CBC/PKCS5Padding"); c.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(Hls.sequenceIv(i.toLong())))
            h.cdn.files["https://cdn.test/v/r$i.ts"] = c.doFinal(p)
            sb.append("#EXT-X-KEY:METHOD=AES-128,URI=\"key.bin\"\n#EXTINF:4,\nr$i.ts\n")   // the same tag again before each segment
        }
        sb.append("#EXT-X-ENDLIST\n")
        val v = h.completed(h.enqueue(sb.toString()))
        assertArrayEquals(plain.toByteArray(), h.out(v))
        assertEquals("eight tags, one address, one request (was eight serial requests inside the drain lock)", 1, h.cdn.count("https://cdn.test/v/key.bin"))
    }

    @Test(timeout = 180_000) fun aKeyAnswerLargerThanAKeyIsRefusedWithoutBeingKept() {
        val h = H()
        h.cdn.files["https://cdn.test/v/key.bin"] = testBytes(5_000_000, 3)       // a licence server's page, or an endless body a hostile playlist points at
        h.cdn.files["https://cdn.test/v/e0.ts"] = testBytes(1000, 4)
        val v = h.await(h.enqueue("#EXTM3U\n#EXT-X-KEY:METHOD=AES-128,URI=\"key.bin\"\n#EXTINF:4,\ne0.ts\n#EXT-X-ENDLIST\n"), "failure") { it?.state == DlState.FAILED }!!
        assertEquals(Reason.UNSUPPORTED, v.reason)
    }

    @Test(timeout = 180_000) fun aServerThatIgnoresRangeNoLongerCutsEachSegmentAtTheWindow() {
        // Gecko fetches in 4 MiB windows; a proxy that answers every Range request with a plain 200 sent the whole segment, and the engine stopped reading at the window and called the part complete
        val h = H(config = cfg(window = 4096)); h.cdn.windowBytes = 4096; h.cdn.ignoreRange = true
        val (pl, expected) = plainStream(h, 4, 10_000)                                  // each segment is 2.4 windows
        val v = h.completed(h.enqueue(pl))
        assertEquals(expected.size.toLong(), h.out(v).size.toLong())
        assertArrayEquals(expected, h.out(v))
    }

    @Test(timeout = 180_000) fun aServerThatIgnoresRangeStillGivesTheRightBytesOfByteRangeSegmentsBiggerThanTheWindow() {
        val h = H(config = cfg(window = 1024)); h.cdn.windowBytes = 1024; h.cdn.ignoreRange = true
        val file = testBytes(9_000, 21)
        h.cdn.files["https://cdn.test/v/main.mp4"] = file
        val pl = "#EXTM3U\n#EXT-X-TARGETDURATION:6\n#EXTINF:6,\n#EXT-X-BYTERANGE:3000@0\nmain.mp4\n#EXTINF:6,\n#EXT-X-BYTERANGE:4000@3000\nmain.mp4\n#EXTINF:2,\n#EXT-X-BYTERANGE:2000@7000\nmain.mp4\n#EXT-X-ENDLIST\n"
        val v = h.completed(h.enqueue(pl))
        assertArrayEquals(file, h.out(v))
    }

    @Test(timeout = 180_000) fun aStuckSegmentDoesNotLetTheOtherWorkersStageTheWholeStream() {
        // RVW1 V13: segment 1 hangs (segment 0 is read first, alone, to learn the container); the others used to run to the end of the stream, leaving a second copy of the video on disk
        val h = H()
        val (pl, expected) = plainStream(h, 80, 5_000)
        val release = java.util.concurrent.CountDownLatch(1)
        h.cdn.gate = { req -> if (req.url.endsWith("/s1.ts")) release.await(25, java.util.concurrent.TimeUnit.SECONDS); null }
        val id = h.enqueue(pl)
        Thread.sleep(1_500)
        val staged = h.store.stagedFiles(id).count { it.endsWith(".seg") }
        assertTrue("read-ahead is bounded: $staged staged of 80 while the first is stuck", staged in 8..20)
        release.countDown()
        val v = h.completed(id)
        assertArrayEquals("and the stream is whole once the stuck segment comes", expected, h.out(v))
    }

    @Test(timeout = 180_000) fun relativeAddressesInAPlaylistResolveAgainstWhereItCameFromAfterARedirect() {
        // RVW1 V10: https://api.site/stream/9/master.m3u8 answers with a 302 to the CDN edge; "s0.ts" inside it means the EDGE's s0.ts (every player resolves against the final address)
        val h = H()
        val (pl, expected) = plainStream(h, 3, 8_000)
        h.cdn.files["https://cdn.test/v/index.m3u8"] = pl.toByteArray()
        h.cdn.redirects["https://api.site/stream/9/master.m3u8"] = "https://cdn.test/v/index.m3u8"
        val v = h.completed(h.engine.enqueue(StreamSource("https://api.site/stream/9/master.m3u8", null, null, "Clip")))
        assertArrayEquals(expected, h.out(v))
        assertEquals("nothing was asked for under the address before the redirect", 0, h.cdn.requests.count { it.startsWith("https://api.site/stream/9/s") })
    }

    @Test(timeout = 180_000) fun anInitSectionThatTheKeyTagEncryptsIsDecryptedBeforeItIsWritten() {
        // RVW2 V11: fMP4 with EXT-X-KEY before EXT-X-MAP (RFC 8216 4.3.2.5): the init section is cipher text too
        val h = H()
        val key = testBytes(16, 31); val iv = byteArrayOf(0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15)
        h.cdn.files["https://cdn.test/v/key.bin"] = key
        fun enc(p: ByteArray): ByteArray { val c = Cipher.getInstance("AES/CBC/PKCS5Padding"); c.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(iv)); return c.doFinal(p) }
        val plain = java.io.ByteArrayOutputStream()
        val init = testBytes(700, 41); plain.write(init); h.cdn.files["https://cdn.test/v/init.mp4"] = enc(init)
        val sb = StringBuilder("#EXTM3U\n#EXT-X-TARGETDURATION:4\n#EXT-X-KEY:METHOD=AES-128,URI=\"key.bin\",IV=0x000102030405060708090A0B0C0D0E0F\n#EXT-X-MAP:URI=\"init.mp4\"\n")
        for (i in 0 until 3) { val p = testBytes(9_000 + i, 50L + i); plain.write(p); h.cdn.files["https://cdn.test/v/f$i.m4s"] = enc(p); sb.append("#EXTINF:4,\nf$i.m4s\n") }
        sb.append("#EXT-X-ENDLIST\n")
        val v = h.completed(h.enqueue(sb.toString()))
        assertArrayEquals("the init section and the fragments are plain in the saved file", plain.toByteArray(), h.out(v))
    }

    @Test(timeout = 180_000) fun aBigPartThatDiesInTheMiddleIsContinuedNotStartedOver() {
        // RVW2 V4: a single big part of unknown length (a single-file stream): the connection resets after 2 MiB of 3; the retry asks for the rest
        val h = H()
        val big = testBytes(3 shl 20, 61)
        h.cdn.files["https://cdn.test/v/big.ts"] = big
        h.cdn.resetAfter["https://cdn.test/v/big.ts"] = 2 shl 20
        val v = h.completed(h.enqueue("#EXTM3U\n#EXT-X-TARGETDURATION:60\n#EXTINF:60,\nbig.ts\n#EXT-X-ENDLIST\n"))
        assertArrayEquals(big, h.out(v))
        assertTrue("the retry asked for the rest only: ${h.cdn.requests}", h.cdn.requests.any { it.startsWith("https://cdn.test/v/big.ts ") && it.substringAfter(' ').startsWith((2 shl 20).toString() + "-") })
    }
}
