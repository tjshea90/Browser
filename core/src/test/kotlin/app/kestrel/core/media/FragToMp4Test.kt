package app.kestrel.core.media

import app.kestrel.core.media.Fmp4Builder.A
import app.kestrel.core.media.Fmp4Builder.Base
import app.kestrel.core.media.Fmp4Builder.S
import app.kestrel.core.media.Fmp4Builder.T
import app.kestrel.core.media.Fmp4Builder.Traf
import app.kestrel.core.media.Fmp4Builder.V
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** VDL1: fragmented MP4 (HLS with EXT-X-MAP, DASH) is written as ONE plain MP4: it has its length, a complete index and every sample, whatever way the packager laid it out. */
class FragToMp4Test {
    /** A part of a playlist: its bytes, whether a discontinuity comes before it, how long its run is, the init section named for it. */
    private class P(val b: ByteArray, val disc: Boolean = false, val runMs: Long = 0, val init: ByteArray? = null)

    private class Run(val out: MemOut, val journal: MemJournal, val m: FragToMp4)

    private fun mux(parts: List<P>, piece: Int = 4096, totalMs: Long = 0, side: SideSource? = null, runs: Int = 1, onPart: (Int) -> Unit = {}): Pair<ByteArray, MuxResult> {
        val r = Run(MemOut(), MemJournal(), FragToMp4(MemOut(), MemJournal(), {}, 0))
        val m = FragToMp4(r.out, r.journal, {}, totalMs, { 0L }, side, runs)
        m.startFresh()
        parts.forEachIndexed { i, p -> give(m, i, p, piece); onPart(i) }
        val f = m.finish()
        val b = r.out.bytes()
        assertEquals("the reported length is the file's", b.size.toLong(), f.length)
        return b to f
    }

    private fun give(m: FragToMp4, i: Int, p: P, piece: Int) {
        m.beginSegment(i, p.disc, p.runMs)
        p.init?.let { m.initSection(it) }
        var o = 0
        while (o < p.b.size) { val n = minOf(piece, p.b.size - o); m.feed(p.b, o, n); o += n }
        m.endSegment()
    }

    private val vs = Fmp4Builder.samples(72, 1001, 300, 1, gop = 24, ctsOf = { if (it % 3 == 0) 2002 else if (it % 3 == 1) 4004 else 0 })      // 3 s at 23.976, B-frames
    private val au = Fmp4Builder.samples(141, 1024, 40, 2)                                                                                   // 3 s at 48 kHz
    private fun part(k: Int, vt: Long = k * 24L * 1001, at: Long = k * 47L * 1024, base: Base = Base.MOOF, v: T = V, a: T = A) = Fmp4Builder.fragment(Traf(v, vt, vs.subList(k * 24, k * 24 + 24)), Traf(a, at, au.subList(k * 47, k * 47 + 47)), base = base)
    private val three = listOf(P(part(0), init = Fmp4Builder.init(V, A)), P(part(1)), P(part(2)))

    private fun checkWhole(file: ByteArray, what: String = "") {
        val r = Mp4Reader(file)
        assertEquals("$what a plain file: header, media, index", listOf("ftyp", "wide", "mdat", "moov"), r.topLevel)
        assertEquals("$what pictures", Fmp4Builder.bytesOf(vs), Fmp4Builder.contents(file, "vide"))
        assertEquals("$what sound", Fmp4Builder.bytesOf(au), Fmp4Builder.contents(file, "soun"))
        val v = r.track("vide")!!; val a = r.track("soun")!!
        assertEquals("$what keyframes", vs.map { it.sync }, v.samples.map { it.sync })
        assertEquals("$what shown when", vs.mapIndexed { i, x -> i * 1001L + x.cts }, v.samples.map { it.cts })
        assertEquals("$what decoded when", (0 until 72).map { it * 1001L }, v.samples.map { it.dts })
        assertEquals("$what sound times", (0 until 141).map { it * 1024L }, a.samples.map { it.dts })
        assertTrue("$what the length is there: ${r.movieDuration}", r.movieDuration in 3000..3200)
        assertEquals(24000L, v.timescale); assertEquals(48000L, a.timescale)
    }

    @Test fun partsBecomeOnePlainMp4WithItsLengthAndIndex() {
        for (piece in listOf(4096, 1, 7, 100_000)) checkWhole(mux(three, piece).first, "pieces of $piece:")
        assertNull(mux(three).second.warning)
    }

    @Test fun everyLayoutARealPackagerUsesGivesTheSameFile() {
        val want = mux(three).first
        val i = Fmp4Builder.init(V, A)
        fun trafs(k: Int) = arrayOf(Traf(V, k * 24L * 1001, vs.subList(k * 24, k * 24 + 24)), Traf(A, k * 47L * 1024, au.subList(k * 47, k * 47 + 47)))
        val styp = Fmp4Builder.box("styp", "msdhmsdh".toByteArray()); val sidx = Fmp4Builder.box("sidx", ByteArray(32)); val emsg = Fmp4Builder.box("emsg", ByteArray(60)); val free = Fmp4Builder.box("free", ByteArray(3))
        val shapes = linkedMapOf(
            "no base (legacy)" to (0..2).map { P(Fmp4Builder.fragment(*trafs(it), base = Base.LEGACY), init = if (it == 0) i else null) },
            "offsets of another file" to (0..2).map { P(Fmp4Builder.fragment(*trafs(it), base = Base.FOREIGN, foreignAt = 5_000_000L * (it + 1)), init = if (it == 0) i else null) },
            "64-bit mdat" to (0..2).map { P(Fmp4Builder.fragment(*trafs(it), bigMdat = true), init = if (it == 0) i else null) },
            "mdat to the end" to (0..2).map { P(Fmp4Builder.fragment(*trafs(it), openMdat = true), init = if (it == 0) i else null) },
            "other boxes around it" to (0..2).map { P(Fmp4Builder.cat(styp, sidx, emsg, Fmp4Builder.fragment(*trafs(it), gapBefore = 5), free), init = if (it == 0) i else null) },
            "the tracks named in every part" to (0..2).map { P(Fmp4Builder.cat(i, Fmp4Builder.fragment(*trafs(it)))) },
            "no times (tfdt)" to (0..2).map { k -> P(Fmp4Builder.fragment(Traf(V, null, vs.subList(k * 24, k * 24 + 24)), Traf(A, null, au.subList(k * 47, k * 47 + 47))), init = if (k == 0) i else null) },
            "one file" to listOf(P(Fmp4Builder.cat(i, part(0), part(1), part(2), Fmp4Builder.box("mfra", ByteArray(20))))),
            "picture and sound in fragments of their own" to (0..2).map { k -> val t = trafs(k); P(Fmp4Builder.cat(Fmp4Builder.fragment(t[0]), Fmp4Builder.fragment(t[1])), init = if (k == 0) i else null) },
            "the clock starts anywhere" to (0..2).map { k -> P(Fmp4Builder.fragment(Traf(V, 900_000_000L + k * 24 * 1001, vs.subList(k * 24, k * 24 + 24)), Traf(A, 1_800_000_000L + k * 47 * 1024, au.subList(k * 47, k * 47 + 47))), init = if (k == 0) i else null) },
        )
        for ((what, parts) in shapes) assertArrayEquals(what, want, mux(parts, 1000).first)
        // sound in front of the picture: the same samples and times, laid the other way round
        checkWhole(mux((0..2).map { k -> val t = trafs(k); P(Fmp4Builder.fragment(t[1], t[0]), init = if (k == 0) i else null) }).first, "sound first:")
        checkWhole(mux((0..2).map { k -> val t = trafs(k); P(Fmp4Builder.cat(Fmp4Builder.fragment(t[1]), Fmp4Builder.fragment(t[0])), init = if (k == 0) i else null) }).first, "sound fragments first:")
    }

    @Test fun aClockThatStartsOverInEveryPartIsLaidEndToEnd() {
        val f = mux((0..2).map { P(part(it, vt = 0, at = 0), init = if (it == 0) Fmp4Builder.init(V, A) else null) }).first
        val r = Mp4Reader(f)
        assertEquals(Fmp4Builder.bytesOf(vs), Fmp4Builder.contents(f, "vide")); assertEquals(Fmp4Builder.bytesOf(au), Fmp4Builder.contents(f, "soun"))
        assertTrue("three seconds, not one: ${r.movieDuration}", r.movieDuration in 3000..3300)
        val v = r.track("vide")!!.samples; for (i in 1 until v.size) assertTrue("times only go forward", v[i].dts > v[i - 1].dts)
    }

    @Test fun aLongHoleInTheClockIsClosedAndASmallOneKept() {
        val i = Fmp4Builder.init(V, A)
        val big = mux(listOf(P(part(0), init = i), P(part(1, vt = 24_000_000, at = 48_000_000)), P(part(2, vt = 24_000_000 + 24 * 1001, at = 48_000_000 + 47 * 1024)))).first
        assertTrue("a leap of 1000 s nobody announced: ${Mp4Reader(big).movieDuration}", Mp4Reader(big).movieDuration in 3000..3300)
        val small = mux(listOf(P(part(0), init = i), P(part(1, vt = 24 * 1001 + 72_000, at = 47 * 1024 + 144_000)), P(part(2, vt = 48 * 1001 + 72_000, at = 94 * 1024 + 144_000)))).first
        assertTrue("three seconds are missing, and stay visible as a gap: ${Mp4Reader(small).movieDuration}", Mp4Reader(small).movieDuration in 6000..6200)
    }

    // ------------------------------------------------------------------------------------------------ interrupted

    @Test fun killedAnywhereAndResumedTheFileIsTheSame() {
        val i = Fmp4Builder.init(V, A)
        val parts = listOf(P(part(0), init = i, runMs = 2000), P(part(1)), P(part(2)), P(part(0, vt = 0, at = 0), disc = true, runMs = 2000), P(part(1, vt = 24 * 1001, at = 47 * 1024)))
        val want = mux(parts).first
        for (cutAt in 1..parts.size) for (dirty in listOf(false, true)) {
            val out = MemOut(); val j = MemJournal()
            val m1 = FragToMp4(out, j, {}, 0, { 0L }); m1.startFresh()
            for (k in 0 until cutAt) { give(m1, k, parts[k], 999); m1.checkpoint(k + 1) }
            if (dirty && cutAt < parts.size) { m1.beginSegment(cutAt, parts[cutAt].disc, parts[cutAt].runMs); m1.feed(parts[cutAt].b, 0, parts[cutAt].b.size * 2 / 3) }     // killed in the middle of the next one
            val m2 = FragToMp4(out, j, {}, 0, { 0L })
            assertEquals(cutAt, m2.recover())
            for (k in cutAt until parts.size) give(m2, k, P(parts[k].b, parts[k].disc, parts[k].runMs, i), 1234)                        // the caller names the init section again after a restart
            m2.finish()
            assertArrayEquals("cut after part $cutAt, dirty=$dirty", want, out.bytes())
        }
    }

    @Test fun aStreamWhoseTracksAreOnlyNamedInItsFirstPartResumesToo() {
        val parts = listOf(P(Fmp4Builder.cat(Fmp4Builder.init(V, A), part(0))), P(part(1)), P(part(2)))
        val want = mux(parts).first
        val out = MemOut(); val j = MemJournal()
        val m1 = FragToMp4(out, j, {}, 0, { 0L }); m1.startFresh(); give(m1, 0, parts[0], 500); m1.checkpoint(1)
        val m2 = FragToMp4(out, j, {}, 0, { 0L }); assertEquals(1, m2.recover()); give(m2, 1, parts[1], 500); give(m2, 2, parts[2], 500); m2.finish()
        assertArrayEquals(want, out.bytes())
    }

    // ------------------------------------------------------------------------------------------------ runs

    private val adV = T(1, true, 90000, Fmp4Builder.picture(w = 640, h = 360, conf = "other"), 640, 360)
    private val ad = Fmp4Builder.samples(25, 3600, 100, 9, gop = 25)
    private fun adPart(v: T = adV) = Fmp4Builder.fragment(Traf(v, 0, ad), Traf(A, 0, Fmp4Builder.samples(47, 1024, 30, 8)))

    @Test fun anAdvertisementOfAnotherFormatIsLeftOutInFrontAndInTheMiddle() {
        val i = Fmp4Builder.init(V, A); val ia = Fmp4Builder.init(adV, A)
        val (mid, w) = mux(listOf(P(part(0), init = i, runMs = 1000), P(adPart(), disc = true, runMs = 1000, init = ia), P(part(1), disc = true, runMs = 2000, init = i), P(part(2))), totalMs = 4000)
        assertEquals(Fmp4Builder.bytesOf(vs), Fmp4Builder.contents(mid, "vide")); assertEquals(Fmp4Builder.bytesOf(au), Fmp4Builder.contents(mid, "soun"))
        assertTrue("the row says so: ${w.warning}", w.warning!!.startsWith("1 part of the stream"))
        val front = mux(listOf(P(adPart(), runMs = 1000, init = ia), P(part(0), disc = true, runMs = 3000, init = i), P(part(1)), P(part(2)))).first
        assertEquals("the film is the longer run: it replaces the advertisement before it", Fmp4Builder.bytesOf(vs), Fmp4Builder.contents(front, "vide"))
        assertEquals(320, Mp4Reader(front).track("vide")!!.width)
    }

    @Test fun runsOfTheSameFormatJoinWhateverTheirClocksAndBitRates() {
        fun btrt(n: Int) = Fmp4Builder.box("btrt", Fmp4Builder.B().u32(0).u32(n).u32(n).bytes)
        val v2 = T(1, true, 90000, Fmp4Builder.picture(extra = btrt(77)), 320, 180, elst = listOf(0L to 7500L))                      // another clock, another bit rate, the same decoder setup
        val v1 = T(1, true, 24000, Fmp4Builder.picture(extra = btrt(55)), 320, 180, elst = V.elst)
        val s2 = Fmp4Builder.samples(24, 3750, 200, 5, gop = 24, ctsOf = { 7500 })
        val f = mux(listOf(P(part(0, v = v1), init = Fmp4Builder.init(v1, A), runMs = 1000), P(Fmp4Builder.fragment(Traf(v2, 0, s2), Traf(A, 0, au.subList(47, 94))), disc = true, runMs = 1000, init = Fmp4Builder.init(v2, A)))).first
        assertEquals(Fmp4Builder.bytesOf(vs.subList(0, 24) + s2), Fmp4Builder.contents(f, "vide"))
        val r = Mp4Reader(f); val v = r.track("vide")!!
        assertEquals("ticks of the first run's clock", 1000L, v.samples[25].dts - v.samples[24].dts); assertEquals(2000L, v.samples[24].cts - v.samples[24].dts)
        assertTrue(r.movieDuration in 2000..2150)
    }

    // ------------------------------------------------------------------------------------------------ keyframes and offsets

    @Test fun aPackagerThatMarksAllOrNoPicturesAsKeyframesStillSeeks() {
        for (sync in listOf(true, false)) {
            val l = vs.map { S(it.data, it.dur, it.cts, sync) }
            val f = mux((0..2).map { k -> P(Fmp4Builder.fragment(Traf(V, k * 24L * 1001, l.subList(k * 24, k * 24 + 24))), init = if (k == 0) Fmp4Builder.init(V) else null) }).first
            val keys = Mp4Reader(f).track("vide")!!.samples.withIndex().filter { it.value.sync }.map { it.index }
            assertEquals("marked=$sync", if (sync) listOf(0, 24, 48) else listOf(0), keys)
        }
    }

    @Test fun picturesBeforeTheFirstKeyframeAreDropped() {
        val l = Fmp4Builder.samples(24, 1001, 80, 3, gop = 24, from = 20)                                 // the first keyframe is the fifth picture
        val f = mux(listOf(P(Fmp4Builder.fragment(Traf(V, 0, l)), init = Fmp4Builder.init(V)))).first
        assertEquals(Fmp4Builder.bytesOf(l.drop(4)), Fmp4Builder.contents(f, "vide"))
        assertTrue(Mp4Reader(f).track("vide")!!.samples[0].sync)
    }

    @Test fun theStreamsOwnEditListKeepsPictureAndSoundTogether() {
        // ffmpeg's way: the picture's media begins two frames before it is shown, the sound with one frame of priming
        val v = T(1, true, 24000, Fmp4Builder.picture(), 320, 180, elst = listOf(0L to 2002L)); val a = T(2, false, 48000, Fmp4Builder.sound(), elst = listOf(0L to 1024L))
        val r = Mp4Reader(mux(listOf(P(part(0, v = v, a = a), init = Fmp4Builder.init(v, a)))).first)
        assertEquals("the priming frame is over before the first picture is shown: not in the file", 46, r.track("soun")!!.samples.size)
        assertTrue("no wait in front of the sound: ${r.track("soun")!!.edits.map { it.mediaTime }}", r.track("soun")!!.edits.none { it.mediaTime == -1L })
        assertEquals(listOf(2002L), r.track("vide")!!.edits.map { it.mediaTime })
        // a delay the packager wrote (an empty edit) stays
        val late = T(2, false, 48000, Fmp4Builder.sound(), elst = listOf(500L to -1L, 0L to 0L))
        val r2 = Mp4Reader(mux(listOf(P(part(0, a = late), init = Fmp4Builder.init(V, late)))).first)
        val wait = r2.track("soun")!!.edits.first(); assertEquals(-1L, wait.mediaTime); assertTrue("about half a second minus the picture's own delay: ${wait.duration}", wait.duration in 330..510)
    }

    @Test fun negativeOffsetsStayNegative() {
        val l = Fmp4Builder.samples(24, 1001, 80, 3, gop = 24, ctsOf = { if (it % 3 == 0) 0 else if (it % 3 == 1) 1001 else -1001 })
        val r = Mp4Reader(mux(listOf(P(Fmp4Builder.fragment(Traf(V, 0, l)), init = Fmp4Builder.init(V)))).first)
        assertEquals(l.mapIndexed { i, x -> i * 1001L + x.cts }, r.track("vide")!!.samples.map { it.cts })
    }

    // ------------------------------------------------------------------------------------------------ odd and broken input

    @Test fun soundOnly() {
        val f = mux((0..2).map { k -> P(Fmp4Builder.fragment(Traf(A, k * 47L * 1024, au.subList(k * 47, k * 47 + 47))), init = if (k == 0) Fmp4Builder.init(A) else null) }).first
        assertEquals(Fmp4Builder.bytesOf(au), Fmp4Builder.contents(f, "soun")); assertTrue(Mp4Reader(f).movieDuration in 3000..3010)
    }

    @Test fun aClockThatRunsOver32BitsKeepsItsLength() {
        val fast = T(1, true, 10_000_000, Fmp4Builder.picture(), 320, 180)                                // the 10 MHz clock of Microsoft's packagers: full after seven minutes
        val l = Fmp4Builder.samples(600, 10_000_000, 50, 4, gop = 1)                                     // a picture every second, ten minutes
        val f = mux(listOf(P(Fmp4Builder.fragment(Traf(fast, 0, l)), init = Fmp4Builder.init(fast)))).first
        val r = Mp4Reader(f); assertEquals(600_000L, r.movieDuration); assertEquals(6_000_000_000L, r.track("vide")!!.mediaDuration)
    }

    @Test fun garbageAndCutOffPartsCostOnlyThemselves() {
        val i = Fmp4Builder.init(V, A)
        val html = "<html><body>Too many requests</body></html>".repeat(40).toByteArray()
        val f = mux(listOf(P(part(0), init = i), P(html), P(ByteArray(0)), P(part(1)), P(part(2)))).first
        assertEquals(Fmp4Builder.bytesOf(vs), Fmp4Builder.contents(f, "vide"))
        val cut = part(1).let { it.copyOf(it.size - 700) }                                                // the last sound frames and nothing else are lost
        val g = mux(listOf(P(part(0), init = i), P(cut), P(part(2)))).first
        assertEquals(Fmp4Builder.bytesOf(vs), Fmp4Builder.contents(g, "vide"))
        assertTrue(Mp4Reader(g).track("soun")!!.samples.size in 110..140)
        try { mux(listOf(P(html), P(html))); fail("nothing playable") } catch (e: MuxException) { /* the caller goes another way */ }
    }

    @Test fun probeTellsWhatItIs() {
        val ok = Fmp4Builder.init(V, A)
        assertNull(FragToMp4.probe(ok, 0, ok.size).problem)
        val locked = Fmp4Builder.init(T(1, true, 24000, Fmp4Builder.picture(type = "encv"), 320, 180), A)
        assertTrue(FragToMp4.probe(locked, 0, locked.size).init!!.drm)
        val lockedSound = Fmp4Builder.init(V, T(2, false, 48000, Fmp4Builder.sound(type = "enca")))
        assertTrue(FragToMp4.probe(lockedSound, 0, lockedSound.size).init!!.drm)
        val ts = Fixtures.bytes("a_0.ts"); assertNotNull(FragToMp4.probe(ts, 0, ts.size).problem)
        val cut = ok.copyOf(ok.size - 50); assertNotNull(FragToMp4.probe(cut, 0, cut.size).problem)
        val plain = MemOut().also { o -> val m = TsToMp4(o, MemJournal(), {}, 0); m.startFresh(); m.beginSegment(0, false, 0); val b = Fixtures.bytes("a_0.ts"); m.feed(b, 0, b.size); m.endSegment(); m.finish() }.bytes()
        assertNotNull("an ordinary MP4 is not made of parts", FragToMp4.probe(plain, 0, minOf(plain.size, 65536)).problem)
    }

    @Test fun twoTracksAreTheSameWhenOnlyBitRatesDiffer() {
        val esds = { rate: Int, asc: Int -> Fmp4Builder.box("esds", Fmp4Builder.B().u32(0).u8(3).u8(0x80).u8(0x80).u8(0x80).u8(34).u16(2).u8(0).u8(4).u8(0x80).u8(0x80).u8(0x80).u8(20).u8(0x40).u8(0x15).u8(0).u16(0).u32(rate).u32(rate).u8(5).u8(0x80).u8(0x80).u8(0x80).u8(2).u16(asc).u8(6).u8(1).u8(2).bytes) }
        fun entry(e: ByteArray) = RawTrack(Fmp4Builder.box("mp4a", Fmp4Builder.cat(Fmp4Builder.B().z(6).u16(1).z(8).u16(2).u16(16).z(4).u32(48000L shl 16).bytes, e)), 48000)
        assertEquals(FragToMp4.entryKey(entry(esds(96000, 0x1190))), FragToMp4.entryKey(entry(esds(128000, 0x1190))))
        assertFalse(FragToMp4.entryKey(entry(esds(96000, 0x1190))) == FragToMp4.entryKey(entry(esds(96000, 0x1210))))
    }

    // ------------------------------------------------------------------------------------------------ in place

    private class Ram(var b: ByteArray, var failAt: Int = -1) : MediaFile {
        var writes = 0
        override val length get() = b.size.toLong()
        override fun read(pos: Long, b2: ByteArray, off: Int, len: Int): Int { val n = minOf(len.toLong(), b.size - pos).toInt(); if (n <= 0) return -1; System.arraycopy(b, pos.toInt(), b2, off, n); return n }
        override fun write(pos: Long, b2: ByteArray, off: Int, len: Int) { if (writes++ == failAt) throw IllegalStateException("killed"); if (pos + len > b.size) b = b.copyOf((pos + len).toInt()); System.arraycopy(b2, off, b, pos.toInt(), len) }
        override fun sync() {}
        override fun truncate(len: Long) { b = b.copyOf(len.toInt()) }
    }

    @Test fun aFileJoinedByAnOlderVersionGetsItsLengthInPlace() {
        val joined = Fmp4Builder.cat(Fmp4Builder.init(V, A), part(0), part(1), part(2))
        val r = Ram(joined.copyOf())
        val x = Mp4Repair.repair(r) { 0L }
        assertEquals(Mp4Repair.Outcome.REPAIRED, x.outcome); assertEquals(r.b.size.toLong(), x.length)
        val m = Mp4Reader(r.b)
        assertEquals("header, one block of media that hides the old boxes, the index", listOf("ftyp", "mdat", "moov"), m.topLevel)
        assertEquals(Fmp4Builder.bytesOf(vs), Fmp4Builder.contents(r.b, "vide")); assertEquals(Fmp4Builder.bytesOf(au), Fmp4Builder.contents(r.b, "soun"))
        assertTrue(m.movieDuration in 3000..3200)
        assertEquals("the media itself was not touched", 0, (16 + 24 until joined.size).count { it > Fmp4Builder.init(V, A).size && joined[it] != r.b[it] })
        assertEquals("a second time there is nothing to do", Mp4Repair.Outcome.NOT_NEEDED, Mp4Repair.repair(Ram(r.b.copyOf())).outcome)
    }

    @Test fun aRepairThatIsCutOffLeavesTheFileAsItWasAndCanBeDoneAgain() {
        val joined = Fmp4Builder.cat(Fmp4Builder.init(V, A), part(0), part(1), part(2))
        val a = Ram(joined.copyOf(), failAt = 0)
        try { Mp4Repair.repair(a) { 0L }; fail() } catch (e: IllegalStateException) { }
        assertArrayEquals("no room for the index: untouched", joined, a.b)
        val b = Ram(joined.copyOf(), failAt = 1)                                                            // the index is written, the last step is not
        try { Mp4Repair.repair(b) { 0L }; fail() } catch (e: IllegalStateException) { }
        assertArrayEquals("what a player reads first is still the old file", joined, b.b.copyOf(joined.size))
        val c = Ram(b.b.copyOf()); assertEquals(Mp4Repair.Outcome.REPAIRED, Mp4Repair.repair(c) { 0L }.outcome)
        val whole = Ram(joined.copyOf()); Mp4Repair.repair(whole) { 0L }
        assertArrayEquals("and the second try gives exactly the file of an undisturbed one", whole.b, c.b)
    }

    @Test fun otherFilesAreLeftAlone() {
        val ts = Fixtures.bytes("a_0.ts")
        val plain = mux(three).first
        for (f in listOf(ts, plain, ByteArray(0), ByteArray(5), "RIFFxxxxWEBP".toByteArray(), Fmp4Builder.init(V, A))) {
            val r = Ram(f.copyOf()); assertEquals(Mp4Repair.Outcome.NOT_NEEDED, Mp4Repair.repair(r).outcome); assertArrayEquals(f, r.b); assertEquals(0, r.writes)
        }
        val v = T(1, true, 24000, Fmp4Builder.picture(type = "encv"), 320, 180)
        val locked = Ram(Fmp4Builder.cat(Fmp4Builder.init(v), Fmp4Builder.fragment(Traf(v, 0, vs))))
        assertEquals(Mp4Repair.Outcome.PROTECTED, Mp4Repair.repair(locked).outcome); assertEquals(0, locked.writes)
    }

    /** A two and a half hour film in one go: how much memory its tables take, and that writing the index is quick. */
    @Test(timeout = 60_000) fun aLongFilmStaysSmallInMemory() {
        val nul = object : MuxOut { override fun write(pos: Long, b: ByteArray, off: Int, len: Int) {} }
        val m = FragToMp4(nul, MemJournal(), {}, 0, { 0L }); m.startFresh()
        val v = Fmp4Builder.samples(96, 1001, 60, 1, gop = 96, ctsOf = { if (it % 2 == 0) 2002 else 1001 }); val a = Fmp4Builder.samples(188, 1024, 20, 2)
        val init = Fmp4Builder.init(V, A)
        val parts = 2250                                                                                  // 4 s each
        val one = Fmp4Builder.fragment(Traf(V, 0, v), Traf(A, 0, a))
        // the times are patched in place: tfdt is the only thing that differs from part to part
        val at = ArrayList<Int>(); for (p in 0 until one.size - 4) if (one[p] == 't'.code.toByte() && one[p + 1] == 'f'.code.toByte() && one[p + 2] == 'd'.code.toByte() && one[p + 3] == 't'.code.toByte()) at.add(p + 8)
        assertEquals(2, at.size)
        fun put(o: Int, x: Long) { for (k in 0 until 8) one[o + k] = (x shr (56 - 8 * k)).toByte() }
        System.gc(); val before = Runtime.getRuntime().let { it.totalMemory() - it.freeMemory() }
        val t0 = System.nanoTime()
        for (k in 0 until parts) { put(at[0], k * 96L * 1001); put(at[1], k * 188L * 1024); m.beginSegment(k, false, 0); if (k == 0) m.initSection(init); m.feed(one, 0, one.size); m.endSegment(); if (k % 10 == 0) m.checkpoint(k + 1) }
        System.gc(); val used = Runtime.getRuntime().let { it.totalMemory() - it.freeMemory() } - before
        val t1 = System.nanoTime()
        val r = m.finish()
        println("long film: ${parts * 96} pictures, ${parts * 188} sound frames, tables ${used / 1024} KB, fed in ${(t1 - t0) / 1_000_000} ms, index in ${(System.nanoTime() - t1) / 1_000_000} ms, length ${r.length}")
        assertTrue("tables and journal of a 2.5 hour film: ${used / 1024} KB", used < 24L shl 20)
    }
}
