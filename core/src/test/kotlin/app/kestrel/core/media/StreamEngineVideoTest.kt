package app.kestrel.core.media

import app.kestrel.core.download.Action
import app.kestrel.core.download.Clock
import app.kestrel.core.download.Config
import app.kestrel.core.download.DlState
import app.kestrel.core.download.DownloadView
import app.kestrel.core.download.FakeNet
import app.kestrel.core.download.FakeSinks
import app.kestrel.core.download.Reason
import app.kestrel.core.media.Fmp4Builder.T
import app.kestrel.core.media.Fmp4Builder.Traf
import app.kestrel.core.media.Fmp4Builder.V
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.Executors
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/** VDL1: whole downloads of the kinds of video that used to be saved without a length or without their sound. */
class StreamEngineVideoTest {
    private val harnesses = ArrayList<H>()
    @After fun cleanup() { harnesses.forEach { it.stop() } }

    private fun cfg(conns: Int = 3, active: Int = 2) = Config(maxActive = active, maxConnsPerDownload = conns, maxConnsTotal = 6, windowBytes = 0, checkpointMs = 20, stallMs = 60_000, backoffBaseMs = 1, backoffCapMs = 4, denyDelaysMs = listOf(1L, 2L))

    private class Finisher(val sinks: FakeSinks) : StreamFinisher {
        val merges = java.util.concurrent.CopyOnWriteArrayList<StreamFinisher.Merge>()
        val verified = java.util.concurrent.CopyOnWriteArrayList<String>()
        @Volatile var mergeWorks = false
        override fun convert(j: StreamFinisher.Joined): StreamFinisher.Converted? = null
        override fun merge(m: StreamFinisher.Merge): StreamFinisher.Converted? { merges.add(m); if (!mergeWorks) return null; val s = sinks.create(m.stem + ".mp4", "video/mp4", -1, m.priv); s.pwrite(0, ByteArray(9), 0, 9); return StreamFinisher.Converted(s.uri!!, m.stem + ".mp4", "video/mp4", 9) }
        override fun verify(uri: String): String? { verified.add(uri); return null }
    }

    private inner class H(val cdn: FakeCdn = FakeCdn(), val sinks: FakeSinks = FakeSinks(), val store: MemStreamStore = MemStreamStore(), config: Config = cfg(), val fin: Finisher? = null, apart: Boolean = true) {
        val net = FakeNet()
        val exec = Executors.newSingleThreadExecutor { r -> Thread(r, "test-control").also { it.isDaemon = true } }
        val engine = StreamEngine({ cdn }, sinks, store, net, exec, Clock.System, config, finisher = fin, keepApartOnMergeFailure = apart)
        init { harnesses.add(this) }
        fun stop() { exec.shutdownNow(); store.cleanup() }
        fun await(id: Long, what: String, ms: Long = 30_000, p: (DownloadView?) -> Boolean): DownloadView? {
            val end = System.currentTimeMillis() + ms
            while (System.currentTimeMillis() < end) { val v = engine.view(id); if (p(v)) return v; Thread.sleep(5) }
            throw AssertionError("timeout waiting for $what; last=${engine.view(id)?.state} ${engine.view(id)?.reason} done=${engine.view(id)?.done}/${engine.view(id)?.total} rows=${store.rows.values.map { "${it.id}:${it.state}:${it.next}" }}")
        }
        fun completed(id: Long) = await(id, "completion") { if (it?.state == DlState.FAILED) throw AssertionError("failed: ${it.reason} ${it.detail}"); it?.state == DlState.COMPLETED }!!
        fun failed(id: Long) = await(id, "failure") { it?.state == DlState.FAILED }!!
        fun eventually(what: String, cond: () -> Boolean) { val end = System.currentTimeMillis() + 10_000; while (System.currentTimeMillis() < end) { if (cond()) return; Thread.sleep(5) }; throw AssertionError("timeout waiting for $what") }
        fun out(v: DownloadView): ByteArray = sinks.sinks[v.destUri]!!.bytes
        /** What is in the Downloads folder: files that were published and not deleted. */
        fun visible() = sinks.sinks.values.filter { it.published && !it.discarded }.map { it.name }.sorted()
        fun left() = sinks.sinks.values.filter { !it.discarded }.map { it.name }.sorted()
    }

    private val aac = T(1, false, 48000, Fmp4Builder.sound("mp4a", conf = "esds?", confBox = "wave"))
    private val opus = T(1, false, 48000, Fmp4Builder.sound("Opus"))
    private val vs = Fmp4Builder.samples(240, 1001, 900, 1, gop = 24, ctsOf = { if (it % 3 == 0) 2002 else if (it % 3 == 1) 4004 else 0 })
    private val au = Fmp4Builder.samples(470, 1024, 120, 2)
    private fun v(k: Int, t: T = V) = Fmp4Builder.fragment(Traf(t, k * 24L * 1001, vs.subList(k * 24, k * 24 + 24)))
    private fun a(k: Int, t: T) = Fmp4Builder.fragment(Traf(t, k * 47L * 1024, au.subList(k * 47, k * 47 + 47)))
    private val b = "https://cdn.test/s/"

    /** Ten one-second parts under [dir], and their playlist. */
    private fun hls(h: H, dir: String, init: ByteArray, key: ByteArray? = null, ext: String = "m4s", parts: (Int) -> ByteArray): String {
        fun enc(x: ByteArray, seq: Long) = if (key == null) x else Cipher.getInstance("AES/CBC/PKCS5Padding").let { c -> c.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(Hls.sequenceIv(seq))); c.doFinal(x) }
        h.cdn.files["$b$dir/init.mp4"] = init
        if (key != null) h.cdn.files["$b$dir/k"] = key
        val sb = StringBuilder("#EXTM3U\n#EXT-X-VERSION:7\n#EXT-X-TARGETDURATION:1\n#EXT-X-MEDIA-SEQUENCE:0\n#EXT-X-MAP:URI=\"init.mp4\"\n")
        if (key != null) sb.append("#EXT-X-KEY:METHOD=AES-128,URI=\"k\"\n")
        for (k in 0 until 10) { h.cdn.files["$b$dir/$k.$ext"] = enc(parts(k), k.toLong()); sb.append("#EXTINF:1.001,\n$k.$ext\n") }
        return sb.append("#EXT-X-ENDLIST\n").toString()
    }
    private fun pair(h: H, sound: T = opus, key: ByteArray? = null): StreamSource {
        val vp = hls(h, "v", Fmp4Builder.init(V), key) { v(it) }; val ap = hls(h, "a", Fmp4Builder.init(sound), key) { a(it, sound) }
        return StreamSource("${b}v/index.m3u8", vp, "https://site.test/watch", "Film - 1080p", companion = StreamSource("${b}a/index.m3u8", ap, "https://site.test/watch", "Film - sound", ext = "m4a"))
    }
    private fun checkFilm(f: ByteArray, sound: Boolean = true) {
        val r = Mp4Reader(f)
        assertEquals("a plain MP4", listOf("ftyp", "wide", "mdat", "moov"), r.topLevel)
        assertTrue("its length: ${r.movieDuration}", r.movieDuration in 10_000..10_200)
        assertEquals(Fmp4Builder.bytesOf(vs), Fmp4Builder.contents(f, "vide"))
        assertEquals("every keyframe can be sought", 10, r.track("vide")!!.samples.count { it.sync })
        if (sound) assertEquals(Fmp4Builder.bytesOf(au), Fmp4Builder.contents(f, "soun")) else assertNull(r.track("soun"))
    }

    // ------------------------------------------------------------------------------------------------ one list

    @Test(timeout = 60_000) fun aFragmentedStreamIsSavedAsOnePlainMp4() {
        val h = H(fin = null); val snd = T(2, false, 48000, Fmp4Builder.sound())
        val pl = hls(h, "m", Fmp4Builder.init(V, snd)) { Fmp4Builder.fragment(Traf(V, it * 24L * 1001, vs.subList(it * 24, it * 24 + 24)), Traf(snd, it * 47L * 1024, au.subList(it * 47, it * 47 + 47))) }
        val d = h.completed(h.engine.enqueue(StreamSource("${b}m/index.m3u8", pl, null, "Film - 720p")))
        checkFilm(h.out(d)); assertEquals("Film - 720p.mp4", d.name); assertNull(d.note); assertEquals(h.out(d).size.toLong(), d.total)
        assertEquals("nothing to fix on it", listOf(Action.OPEN, Action.SHARE, Action.DELETE), d.actions)
        assertEquals("the init section is asked for once", 1, h.cdn.count("${b}m/init.mp4"))
    }

    @Test(timeout = 60_000) fun aSingleFragmentedFileInRangesAndAnEncryptedOne() {
        val h = H(); val key = ByteArray(16) { it.toByte() }
        val enc = h.completed(h.engine.enqueue(StreamSource("${b}e/index.m3u8", hls(h, "e", Fmp4Builder.init(V), key) { v(it) }, null, "Locked away")))
        checkFilm(h.out(enc), sound = false); assertEquals("This stream has no sound in it.", enc.note)
        val init = Fmp4Builder.init(V); val parts = (0 until 10).map { v(it) }
        h.cdn.files["${b}one.mp4"] = init + parts.reduce { x, y -> x + y }
        val sb = StringBuilder("#EXTM3U\n#EXT-X-VERSION:7\n#EXT-X-TARGETDURATION:1\n#EXT-X-MAP:URI=\"one.mp4\",BYTERANGE=\"${init.size}@0\"\n"); var at = init.size
        for (p in parts) { sb.append("#EXTINF:1.001,\n#EXT-X-BYTERANGE:${p.size}@$at\none.mp4\n"); at += p.size }
        val one = h.completed(h.engine.enqueue(StreamSource("${b}r.m3u8", sb.append("#EXT-X-ENDLIST\n").toString(), null, "Ranges")))
        checkFilm(h.out(one), sound = false); assertEquals("the same file", h.out(enc).size, h.out(one).size)
    }

    @Test(timeout = 60_000) fun aCopyProtectedStreamIsRefusedBeforeAnythingIsSaved() {
        val h = H(); val locked = T(1, true, 24000, Fmp4Builder.picture(type = "encv"), 320, 180)
        val f = h.failed(h.engine.enqueue(StreamSource("${b}d/index.m3u8", hls(h, "d", Fmp4Builder.init(locked)) { v(it, locked) }, null, "Shop film")))
        assertEquals(Reason.DRM, f.reason); assertTrue("no file at all: ${h.left()}", h.left().isEmpty()); assertEquals("no part was fetched", 0, h.cdn.requests.count { it.contains("/d/") && it.contains(".m4s") })
    }

    // ------------------------------------------------------------------------------------------------ picture and sound apart

    @Test(timeout = 60_000) fun pictureAndSoundOfAnyCodecBecomeOneFileWithoutAMerge() {
        for (t in listOf(opus, aac, T(1, false, 48000, Fmp4Builder.sound("ec-3", confBox = "dec3")), T(1, false, 48000, Fmp4Builder.sound("fLaC", confBox = "dfLa")))) for (slots in 1..2) {
            val sinks = FakeSinks(); val h = H(sinks = sinks, fin = Finisher(sinks), config = cfg(active = slots)); h.cdn.chunkDelayMs = 1
            val id = h.engine.enqueue(pair(h, t))
            h.await(id, "listed") { it != null }; assertEquals("one row", 1, h.engine.views().size)
            val d = h.completed(id)
            checkFilm(h.out(d)); assertEquals("Film - 1080p.mp4", d.name)
            assertTrue("Android's muxer is not asked", h.fin!!.merges.isEmpty()); assertEquals("but its reader looks at the file", listOf(d.destUri), h.fin.verified.toList())
            assertEquals("only the film is in the folder", listOf("Film - 1080p.mp4"), h.visible()); assertEquals(listOf("Film - 1080p.mp4"), h.left())
            assertEquals(1, h.engine.views().size); h.eventually("the hidden sound record is gone") { h.store.rows.size == 1 }
            assertEquals(Mp4Reader(h.out(d)).track("soun")!!.entryType, if (t === opus) "Opus" else if (t === aac) "mp4a" else if (t.entry[4] == 'e'.code.toByte()) "ec-3" else "fLaC")
            if (t.entry[4] == 'e'.code.toByte()) assertTrue(d.note, d.note!!.contains("Dolby E-AC-3")) else assertNull(d.note)
        }
    }

    @Test(timeout = 60_000) fun aDashManifestIsSavedWithItsSound() {
        val h = H()
        for (k in 0 until 10) { h.cdn.files["${b}v/$k.m4s"] = v(k); h.cdn.files["${b}a/$k.m4s"] = a(k, opus) }
        h.cdn.files["${b}v/i.mp4"] = Fmp4Builder.init(V); h.cdn.files["${b}a/i.mp4"] = Fmp4Builder.init(opus)
        val mpd = "<MPD type=\"static\" mediaPresentationDuration=\"PT10.01S\"><Period>" + listOf("video" to "v\" width=\"320\" height=\"180\" codecs=\"avc1.42c01e", "audio" to "a\" codecs=\"opus").joinToString("") { (m, r) ->
            "<AdaptationSet mimeType=\"$m/mp4\"><SegmentTemplate timescale=\"1000\" duration=\"1001\" startNumber=\"0\" initialization=\"${m[0]}/i.mp4\" media=\"${m[0]}/${'$'}Number${'$'}.m4s\"/><Representation bandwidth=\"800000\" id=\"$r\"/></AdaptationSet>" } + "</Period></MPD>"
        h.cdn.files["${b}m.mpd"] = mpd.toByteArray()
        val man = Dash.parse(mpd, "${b}m.mpd")!!
        assertEquals("the sheet offers the Opus sound", "a", man.sound!!.id); assertEquals(listOf("v"), man.pictures.map { it.id })
        val d = h.completed(h.engine.enqueue(StreamSource("${b}m.mpd", null, null, "Film", repId = "v", companion = StreamSource("${b}m.mpd", null, null, "Film - sound", repId = "a", ext = "m4a"))))
        checkFilm(h.out(d)); assertEquals(listOf("Film.mp4"), h.left())
    }

    @Test(timeout = 90_000) fun pausedResumedAndKilledTheFileIsTheSame() {
        val h0 = H(); val want = h0.out(h0.completed(h0.engine.enqueue(pair(h0))))
        checkFilm(want)
        for (at in listOf(2, 5, 9)) for (kill in listOf(false, true)) {
            var h = H(config = cfg(conns = 1)); h.cdn.chunkDelayMs = 1
            val src = pair(h)
            // everything from part [at] on is held back, so the download stands still there
            val hold = java.util.concurrent.atomic.AtomicBoolean(true)
            h.cdn.gate = { r -> val n = r.url.substringAfterLast('/').substringBefore('.').toIntOrNull(); while (hold.get() && n != null && n >= at + (if (r.url.contains("/a/")) 1 else 0) && h.exec.isShutdown.not()) Thread.sleep(2); null }
            val id = h.engine.enqueue(src)
            h.await(id, "part $at reached") { (h.engine.view(id)?.done ?: 0) > at * 20_000L }
            Thread.sleep(60)
            if (kill) {                                                                                       // the process ends: a new engine finds the same files and records
                // AH3: as it was at that moment, in another place: the ended engine's threads live on in this JVM and wrote into the very files the new one works with (about 1 run in 300 failed, also before AH3); a real kill ends them
                val old = h
                // the download is held at part [at]: wait until nothing moves any more, so that the copy is one moment
                fun now() = old.sinks.sinks.values.sumOf { it.writes.get() }.toString() + old.store.rows.values.map { "${it.id}:${it.next}:${it.appended}" }.sorted() + old.store.rows.keys.sorted().map { id -> old.store.dir(id).listFiles()?.map { it.name + it.length() }?.sorted() }
                var seen = now(); var still = 0; while (still < 10) { Thread.sleep(20); val n = now(); if (n == seen) still++ else { still = 0; seen = n } }
                val rows = old.store.rows.values.map { it.snapshot() }
                val store = MemStreamStore(); for (r in rows) { store.rows[r.id] = r; old.store.dir(r.id).copyRecursively(store.dir(r.id), overwrite = true) }
                val disk = FakeSinks(); for ((uri, f) in old.sinks.sinks) disk.sinks[uri] = app.kestrel.core.download.FakeSink(f.name, 0, uri).also { it.bytes = f.bytes.copyOf(); it.published = f.published; it.discarded = f.discarded }
                h = H(cdn = FakeCdn().also { it.files.putAll(old.cdn.files) }, sinks = disk, store = store)
                old.exec.shutdownNow(); hold.set(false)                       // only now: the held parts are let go when the executor ends
                h.engine.restore(); h.engine.resumeInterrupted()
            } else { h.engine.pause(id); hold.set(false); h.await(id, "paused") { it?.state == DlState.PAUSED_USER }; Thread.sleep(30); h.engine.resume(id) }
            val d = h.completed(id)
            try { checkFilm(h.out(d)) } catch (e: AssertionError) { throw AssertionError("at $at kill=$kill: ${e.message}", e) }; assertEquals("at $at kill=$kill", listOf("Film - 1080p.mp4"), h.left())
        }
    }

    /** The cause of a silent film after "Retry" (VDL1 h): a failed picture used to throw its sound away. */
    @Test(timeout = 60_000) fun retryAfterAFailureStillHasTheSound() {
        for (broken in listOf("v", "a")) {
            val h = H(); val src = pair(h)
            h.cdn.statusFor["$b$broken/7.m4s"] = 403
            val id = h.engine.enqueue(src)
            val f = h.failed(id); assertTrue("${f.reason}", f.reason != Reason.NONE)
            h.eventually("the sound is still known") { h.store.rows.size == 2 }
            assertTrue(Action.RETRY in f.actions)
            h.cdn.statusFor.clear(); Thread.sleep(30)
            h.engine.resume(id); h.await(id, "tried again") { it?.state != DlState.FAILED }
            val d = h.completed(id); checkFilm(h.out(d)); assertEquals("broken: $broken", listOf("Film - 1080p.mp4"), h.left())
        }
    }

    @Test(timeout = 60_000) fun cancelAndDeleteLeaveNothingBehind() {
        val h = H(); h.cdn.chunkDelayMs = 4
        val id = h.engine.enqueue(pair(h)); h.await(id, "running") { (it?.done ?: 0) > 30_000 }
        h.engine.cancel(id); h.await(id, "gone") { it == null }; h.eventually("no file, no record") { h.left().isEmpty() && h.store.rows.isEmpty() }
        val h2 = H(); h2.cdn.statusFor["${b}v/7.m4s"] = 403
        val i2 = h2.engine.enqueue(pair(h2)); h2.failed(i2); Thread.sleep(50); h2.engine.remove(i2, true)
        h2.eventually("a failed one too: ${h2.left()}") { h2.left().isEmpty() && h2.store.rows.isEmpty() }
    }

    @Test(timeout = 60_000) fun soundThatFitsNoMp4IsSavedNextToThePictureAndTheRowSaysSo() {
        val sinks = FakeSinks(); val h = H(sinks = sinks, fin = Finisher(sinks))
        val src = pair(h); for (k in 0 until 10) h.cdn.files["${b}a/$k.m4s"] = ByteArray(9000) { (it * 7 + k).toByte() }; h.cdn.files["${b}a/init.mp4"] = ByteArray(700) { 5 }
        val id = h.engine.enqueue(src); val d = h.completed(id)
        checkFilm(h.out(d), sound = false)
        assertTrue(d.note, d.note!!.contains("the sound could not be put into it") && d.note!!.contains("Film - sound.m4a"))
        assertEquals("Android's muxer had its try", 1, h.fin!!.merges.size)
        assertEquals(listOf("Film - 1080p.mp4", "Film - sound.m4a"), h.visible()); assertEquals("the sound is a row of its own", 2, h.engine.views().size)
        // the phone app has no use for half a video: it fails, and nothing stays
        val s2 = FakeSinks(); val p = H(cdn = h.cdn, sinks = s2, fin = Finisher(s2), apart = false)
        p.failed(p.engine.enqueue(src)); p.eventually("nothing stays: ${p.left()}") { p.left().isEmpty() }
    }

    // ------------------------------------------------------------------------------------------------ files of older versions

    @Test(timeout = 60_000) fun aVideoOfAnOlderVersionGetsItsLengthOnRequest() {
        val h = H(); val joined = Fmp4Builder.init(V) + (0 until 10).map { v(it) }.reduce { x, y -> x + y }
        fun old(id: Long, name: String, bytes: ByteArray): StreamRec { val s = h.sinks.create(name, "video/mp4", -1, false); s.pwrite(0, bytes, 0, bytes.size); s.publish()
            return StreamRec(id).also { it.state = DlState.COMPLETED; it.name = name; it.nameStem = name.substringBeforeLast('.'); it.mime = "video/mp4"; it.destUri = s.uri; it.total = bytes.size.toLong(); it.appended = it.total; h.store.rows[id] = it } }
        val r = old(1_000_000_005L, "Old film.mp4", joined); val whole = MemOut().let { o -> val m = FragToMp4(o, MemJournal(), {}, 0); m.startFresh(); m.beginSegment(0, false, 0); m.feed(joined, 0, joined.size); m.endSegment(); m.finish(); o.bytes() }
        val ok = old(1_000_000_006L, "Merged.mp4", whole)
        h.engine.restore()
        assertEquals(listOf(Action.OPEN, Action.SHARE, Action.FIX_VIDEO, Action.DELETE), h.engine.view(r.id)!!.actions)
        h.engine.fixVideo(r.id); h.engine.fixVideo(ok.id)
        val d = h.await(r.id, "fixed") { it?.state == DlState.COMPLETED && it.note != null }!!
        assertEquals("Fixed: this video now has its length and can be sought.", d.note); assertEquals("same file", r.destUri, d.destUri); assertEquals(h.out(d).size.toLong(), d.total)
        val m = Mp4Reader(h.out(d)); assertTrue(m.movieDuration in 10_000..10_200); assertEquals(Fmp4Builder.bytesOf(vs), Fmp4Builder.contents(h.out(d), "vide"))
        assertFalse("not offered again", Action.FIX_VIDEO in d.actions)
        val same = h.await(ok.id, "looked at") { it?.note != null }!!
        assertTrue(same.note!!.startsWith("Nothing to fix")); assertArrayEquals(whole, h.out(same))
        assertEquals("nothing was fetched", 0, h.cdn.requests.size)
    }

    @Test(timeout = 60_000) fun aFullTabletWhileFixingLeavesTheOldVideoAsItWas() {
        val h = H(); val joined = Fmp4Builder.init(V) + (0 until 10).map { v(it) }.reduce { x, y -> x + y }
        val s = h.sinks.create("Old film.mp4", "video/mp4", -1, false); s.pwrite(0, joined, 0, joined.size); s.publish(); h.sinks.sinks[s.uri]!!.maxBytes = joined.size + 50L
        h.store.rows[1_000_000_005L] = StreamRec(1_000_000_005L).also { it.state = DlState.COMPLETED; it.name = "Old film.mp4"; it.nameStem = "Old film"; it.mime = "video/mp4"; it.destUri = s.uri; it.total = joined.size.toLong(); it.appended = it.total }
        h.engine.restore(); h.engine.fixVideo(1_000_000_005L)
        val d = h.await(1_000_000_005L, "tried") { it?.state == DlState.COMPLETED && it.note != null }!!
        assertEquals("Could not fix this video: there is not enough free room on the tablet.", d.note); assertArrayEquals(joined, h.out(d)); assertTrue("it can be tried again", Action.FIX_VIDEO in d.actions)
    }

    /** A pair the app had begun before the update: its picture is called "(picture)" and merged at the end, and it is finished that way. */
    @Test(timeout = 60_000) fun aPairBegunByAnOlderVersionIsFinishedTheOldWay() {
        val sinks = FakeSinks(); val fin = Finisher(sinks).also { it.mergeWorks = true }; val h = H(sinks = sinks, fin = fin)
        val src = pair(h); val vi = Fmp4Builder.init(V); val ai = Fmp4Builder.init(opus)
        fun half(id: Long, s: StreamSource, name: String, init: ByteArray, part: (Int) -> ByteArray): StreamRec {
            val sink = sinks.create(name, "video/mp4", -1, false); val had = init + part(0) + part(1); sink.pwrite(0, had, 0, had.size); sink.sync()
            return StreamRec(id).also { it.state = DlState.PAUSED_SYSTEM; it.name = name; it.nameStem = s.nameStem; it.url = s.playlistUrl; it.playlistText = s.playlistText; it.destUri = sink.uri; it.appended = had.size.toLong(); it.next = 2; it.initDone = true; it.mux = MUX_UNDECIDED; it.ext = s.ext; h.store.rows[id] = it }
        }
        val p = half(1_000_000_010L, src, "Film - 1080p (picture).mp4", vi) { v(it) }; val s = half(1_000_000_011L, src.companion!!, "Film - sound.m4a", ai) { a(it, opus) }
        p.companionId = s.id; s.parentId = p.id
        h.engine.restore(); h.engine.resumeInterrupted()
        val d = h.completed(p.id)
        assertEquals(1, fin.merges.size); assertEquals("Film - 1080p.mp4", d.name)
        val pic = sinks.sinks[fin.merges[0].videoUri]!!.bytes; val snd = sinks.sinks[fin.merges[0].audioUri]!!.bytes
        assertEquals("both halves have their index, which the merge reads", Fmp4Builder.bytesOf(vs), Fmp4Builder.contents(pic, "vide")); assertEquals(Fmp4Builder.bytesOf(au), Fmp4Builder.contents(snd, "soun"))
        assertEquals(listOf("Film - 1080p.mp4"), h.left())
    }

    /** A second (or first) format with its own EXT-X-MAP and no EXT-X-DISCONTINUITY, as some servers splice advertisements in: the film before and after it is saved. */
    @Test(timeout = 60_000) fun aSpliceWithoutADiscontinuityTagKeepsTheFilm() {
        val b = "https://cdn.test/s/"; val adV = T(1, true, 24000, Fmp4Builder.picture(w = 640, h = 360, conf = "other"), 640, 360); val pics = Fmp4Builder.samples(60 * 24, 1001, 100, 1, gop = 24)
        for (ad in listOf(0..2, 5..7)) for (tagged in listOf(true, false)) {
            val h = H(); h.cdn.files["${b}film.mp4"] = Fmp4Builder.init(V); h.cdn.files["${b}ad.mp4"] = Fmp4Builder.init(adV)
            val sb = StringBuilder("#EXTM3U\n#EXT-X-VERSION:7\n#EXT-X-TARGETDURATION:1\n")
            for (k in 0 until 60) {
                if (k == 0 || k == ad.first || k == ad.last + 1) { if (tagged && k > 0) sb.append("#EXT-X-DISCONTINUITY\n"); sb.append("#EXT-X-MAP:URI=\"${if (k in ad) "ad" else "film"}.mp4\"\n") }
                h.cdn.files["$b$k.m4s"] = Fmp4Builder.fragment(Traf(if (k in ad) adV else V, k * 24L * 1001, pics.subList(k * 24, k * 24 + 24))); sb.append("#EXTINF:1.001,\n$k.m4s\n")
            }
            val d = h.completed(h.engine.enqueue(StreamSource("${b}x.m3u8", sb.append("#EXT-X-ENDLIST\n").toString(), null, "Film")))
            assertEquals("ad $ad, tagged=$tagged", 57 * 24, Mp4Reader(h.out(d)).track("vide")!!.samples.size)
        }
    }
}
