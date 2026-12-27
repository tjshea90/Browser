package app.kestrel.core.media

import app.kestrel.core.media.Fmp4Builder.A
import app.kestrel.core.media.Fmp4Builder.B
import app.kestrel.core.media.Fmp4Builder.S
import app.kestrel.core.media.Fmp4Builder.T
import app.kestrel.core.media.Fmp4Builder.Traf
import app.kestrel.core.media.Fmp4Builder.V
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream

/** VDL1: the odd shapes two independent reviews of the MP4 writer thought of. Each lost sound or pictures, stretched the film or took minutes before it was put right. */
class OddStreamsTest {
    private class Src(val all: ByteArray, override val runs: Int = 1, val marks: LongArray = LongArray(0)) : SideSource {
        var have = 0L
        override val epoch: Any? = "a"
        override val length get() = have
        override fun breaks() = marks.filter { it < have }.toLongArray()
        override fun read(pos: Long, b: ByteArray, off: Int, len: Int): Int { val n = minOf(len.toLong(), have - pos).toInt(); if (n <= 0) return -1; System.arraycopy(all, pos.toInt(), b, off, n); return n }
    }
    private class Ram(var b: ByteArray) : MediaFile {
        override val length get() = b.size.toLong()
        override fun read(pos: Long, b2: ByteArray, off: Int, len: Int): Int { val n = minOf(len.toLong(), b.size - pos).toInt(); if (n <= 0) return -1; System.arraycopy(b, pos.toInt(), b2, off, n); return n }
        override fun write(pos: Long, b2: ByteArray, off: Int, len: Int) { if (pos + len > b.size) b = b.copyOf((pos + len).toInt()); System.arraycopy(b2, off, b, pos.toInt(), len) }
        override fun sync() {}
        override fun truncate(len: Long) { b = b.copyOf(len.toInt()) }
    }
    private val orders = listOf("sound first", "side by side", "sound last")
    private fun there(order: String, all: ByteArray, k: Int, n: Int): Long = when (order) { "sound first" -> all.size.toLong(); "sound last" -> 0L; else -> all.size * (k + 1L) / n }
    private fun writer(out: MemOut, src: SideSource? = null, runs: Int = 1) = FragToMp4(out, MemJournal(), {}, 0, { 0L }, src, runs).also { it.startFresh() }
    private fun give(m: FragToMp4, k: Int, b: ByteArray, disc: Boolean = false, runMs: Long = 1000, init: ByteArray? = null) { m.beginSegment(k, disc, runMs); if (init != null) m.initSection(init); m.feed(b, 0, b.size); m.endSegment() }
    /** Sound frames that carry their own number. */
    private fun numbered(n: Int, size: Int = 80, from: Int = 0) = (from until from + n).map { S(ByteArray(size) { j -> if (j < 4) ((it shr (6 * j)) and 0x3F).toByte() else 0 }, 1024, 0, true) }
    private fun numberOf(f: ByteArray, at: Long) = (0 until 4).sumOf { (f[at.toInt() + it].toInt() and 0x3F) shl (6 * it) }
    private val snd = T(1, false, 48000, Fmp4Builder.sound())
    private val pic = T(1, true, 24000, V.entry, 320, 180)

    @Test fun soundAloneInLongPiecesOfOneFile() {
        for (frames in listOf(94, 431, 470, 940)) {                                                        // pieces of 2, 9, 10 and 20 seconds
            val n = 4; val au = Fmp4Builder.samples(n * frames, 1024, 30, 2); val init = Fmp4Builder.init(A)
            val body = Fmp4Builder.cat(*(0 until n).map { Fmp4Builder.fragment(Traf(A, it * frames * 1024L, au.subList(it * frames, (it + 1) * frames))) }.toTypedArray())
            val o = MemOut(); val m = writer(o); give(m, 0, body, init = init); m.finish()
            assertEquals("pieces of $frames frames", Fmp4Builder.bytesOf(au), Fmp4Builder.contents(o.bytes(), "soun"))
            val r = Ram(Fmp4Builder.cat(init, body)); assertEquals(Mp4Repair.Outcome.REPAIRED, Mp4Repair.repair(r) { 0L }.outcome)
            assertEquals("put right in place", Fmp4Builder.bytesOf(au), Fmp4Builder.contents(r.b, "soun"))
            assertEquals(n * frames * 1024L * 1000 / 48000, Mp4Reader(r.b).movieDuration, 40)
        }
    }
    private fun assertEquals(want: Long, got: Long, tolerance: Long) = assertTrue("$got, not $want", Math.abs(want - got) <= tolerance)

    @Test fun aStillPictureAtTheEndOfAPieceDoesNotStretchTheFilm() {
        val o = MemOut(); val m = writer(o)
        for (k in 0 until 10) {                                                                            // 4 s each: 15 pictures, one that stands for 3.36 s, and one more just before the border
            val s = (0 until 17).map { i -> S(ByteArray(50 + i), if (i == 15) 80_640 else 960, 0, i == 0) }
            assertEquals(96_000, s.sumOf { it.dur }); give(m, k, Fmp4Builder.fragment(Traf(pic, k * 96_000L, s)), init = if (k == 0) Fmp4Builder.init(pic) else null)
        }
        m.finish(); val r = Mp4Reader(o.bytes()); assertEquals(170, r.track("vide")!!.samples.size); assertEquals(40_000L, r.movieDuration, 60L)
    }

    /** Where the frames of the film's sound lie against where they belong. */
    private fun checkSound(what: String, f: ByteArray, want: Map<Int, Long>, missing: Int = 0) {
        val t = Mp4Reader(f).track("soun")!!; var foreign = 0; var off = 0; val seen = HashSet<Int>()
        for (s in t.samples) { val id = numberOf(f, s.offset); val w = want[id]; if (w == null) foreign++ else { assertTrue("$what: $id twice", seen.add(id)); if (Math.abs(s.dts - w) > 48 * 60) off++ } }
        assertEquals("$what: sound that does not belong there", 0, foreign); assertEquals("$what: not in its place", 0, off)
        assertTrue("$what: ${want.size - seen.size} frames missing", want.size - seen.size <= missing)
    }

    @Test fun aClockThatStartsOverWithoutASignWithSeparateSound() {
        val n = 40; val au = numbered(n * 47); val picture = Fmp4Builder.samples(24, 1003, 60, 1, gop = 24)
        val want = au.indices.associateWith { it * 1024L }
        for ((what, start) in linkedMapOf<String, (Int) -> Int>("once" to { k -> if (k < 20) k else k - 20 }, "every ten seconds" to { k -> k % 10 }, "in every part" to { _ -> 0 })) for (order in orders) {
            val s = Fmp4Builder.cat(Fmp4Builder.init(snd), *(0 until n).map { Fmp4Builder.fragment(Traf(snd, start(it) * 47L * 1024, au.subList(it * 47, it * 47 + 47))) }.toTypedArray())
            val src = Src(s); val o = MemOut(); val m = writer(o, src)
            for (k in 0 until n) { src.have = there(order, s, k, n); give(m, k, Fmp4Builder.fragment(Traf(pic, start(k) * 24L * 1003, picture)), init = if (k == 0) Fmp4Builder.init(pic) else null) }
            src.have = s.size.toLong(); m.finish()
            assertTrue("$what, $order", m.sideComplete); checkSound("the clock starts over $what, $order", o.bytes(), want)
        }
    }

    private fun adts(id: Int, payload: Int = 121): ByteArray { val n = payload + 7; return byteArrayOf(0xFF.toByte(), 0xF1.toByte(), (0x40 or (3 shl 2)).toByte(), (0x80 or (n shr 11)).toByte(), (n shr 3).toByte(), (((n and 7) shl 5) or 0x1F).toByte(), 0xFC.toByte()) + numbered(1, payload, id)[0].data }
    private fun id3(pts: Long): ByteArray { val body = "com.apple.streaming.transportStreamTimestamp".toByteArray() + 0 + ByteArray(8) { (pts shr (56 - 8 * it)).toByte() }; val frame = "PRIV".toByteArray() + byteArrayOf(0, 0, 0, body.size.toByte(), 0, 0) + body; return "ID3".toByteArray() + byteArrayOf(4, 0, 0, 0, 0, 0, frame.size.toByte()) + frame }

    /** [runs]: seconds, and whether the picture of the run is the film's. [payload]: the size of a sound frame in a run. */
    private fun packed(runs: List<Pair<Int, Boolean>>, order: String, payload: (Int) -> Int = { 121 }) {
        val adV = T(1, true, 24000, Fmp4Builder.picture(w = 640, h = 360, conf = "other"), 640, 360)
        val o = ByteArrayOutputStream(); val marks = ArrayList<Long>(); val ends = ArrayList<Long>(); val part = ArrayList<Pair<Int, Int>>(); val want = HashMap<Int, Long>(); var id = 0; var start = 0L
        for ((r, q) in runs.withIndex()) {
            if (r > 0) marks.add(o.size().toLong()); var f = 0
            for (k in 0 until q.first) { val upto = ((k + 1) * 24L * 1001 * 2 / 1024).toInt(); o.write(id3(f * 1920L)); while (f < upto) { id++; if (q.second) want[id] = start + f * 1024L; o.write(adts(id, payload(r))); f++ }; ends.add(o.size().toLong()); part.add(r to k) }
            if (q.second) start += q.first * 24L * 1001 * 2
        }
        val src = Src(o.toByteArray(), runs.size, marks.toLongArray()); val out = MemOut(); val m = writer(out, src, runs.size)
        for ((p, x) in part.withIndex()) {
            val (r, k) = x; val t = if (runs[r].second) V else adV; src.have = when (order) { "sound first" -> src.all.size.toLong(); "sound last" -> 0L; else -> ends[p] }
            give(m, p, Fmp4Builder.fragment(Traf(t, k * 24L * 1001, Fmp4Builder.samples(24, 1001, 60, p, gop = 24))), k == 0 && r > 0, runs[r].first * 1001L, if (k == 0) Fmp4Builder.init(t) else null)
        }
        src.have = src.all.size.toLong(); m.finish(); checkSound("bare sound frames, runs $runs, $order", out.bytes(), want, missing = 2)
    }
    @Test fun shortStretchesOfBareSoundFrames() {
        for (order in orders) for (runs in listOf(listOf(1 to true, 16 to true, 1 to true, 16 to true), listOf(16 to true, 1 to false, 16 to true), listOf(1 to false, 16 to true, 10 to false, 16 to true), listOf(3 to false, 16 to true, 10 to false, 16 to true))) packed(runs, order)
        packed(listOf(130 to true, 60 to true), "side by side") { if (it == 0) 760 else 121 }              // more than 4 MB, and then a stretch that comes in small parts
    }

    @Test fun aDamagedPartOfTheSoundCostsOnlyItself() {
        val n = 40; val au = numbered(47 * n); val want = au.indices.associateWith { it * 1024L }; val html = "<!DOCTYPE html><html><head><title>429 Too Many Requests</title></head><body>slow down</body></html>".toByteArray()
        for ((what, bad) in linkedMapOf<String, (ByteArray) -> ByteArray>("zeros behind it" to { p -> p + ByteArray(16) }, "its end is missing" to { p -> p.copyOf(p.size - 30) }, "a web page" to { _ -> html }, "nothing" to { _ -> ByteArray(0) })) for (order in orders) {
            val s = Fmp4Builder.cat(Fmp4Builder.init(snd), *(0 until n).map { k -> Fmp4Builder.fragment(Traf(snd, k * 47L * 1024, au.subList(k * 47, k * 47 + 47))).let { if (k == 5) bad(it) else it } }.toTypedArray())
            val src = Src(s); val o = MemOut(); val m = writer(o, src)
            for (k in 0 until n) { src.have = there(order, s, k, n); give(m, k, Fmp4Builder.fragment(Traf(pic, k * 24064L, Fmp4Builder.samples(24, 1003, 60, k, gop = 24))), init = if (k == 0) Fmp4Builder.init(pic) else null) }
            src.have = s.size.toLong(); m.finish(); checkSound("$what, $order", o.bytes(), want, missing = 47)
        }
    }

    /** `moof` with runs of [count] samples that say nothing about them: 60 bytes that announce four thousand million pictures. */
    private fun bomb(track: Int, count: Long, runs: Int): ByteArray {
        val tf = B().put(Fmp4Builder.full("tfhd", 0, 0x20018, B().u32(track).u32(1).u32(1).bytes)).put(Fmp4Builder.full("tfdt", 1, 0, B().u64(0).bytes))
        for (k in 0 until runs) tf.put(Fmp4Builder.full("trun", 0, 0, B().u32(count).bytes))
        return Fmp4Builder.box("moof", Fmp4Builder.cat(Fmp4Builder.full("mfhd", 0, 0, B().u32(1).bytes), Fmp4Builder.box("traf", tf.bytes)))
    }
    @Test(timeout = 20_000) fun aSmallHostileFileCostsNoTimeAndNoMemory() {
        for (track in listOf(1, 2, 9)) for (runs in listOf(1, 5)) {
            val m = writer(MemOut()); val t = System.nanoTime(); give(m, 0, bomb(track, 0xFFFFFFFFL, runs), init = Fmp4Builder.init(V, A)); m.checkpoint(1)
            assertTrue("took ${(System.nanoTime() - t) / 1_000_000} ms", System.nanoTime() - t < 2_000_000_000L)
        }
    }

    @Test fun whatCanOnlyBeHalfPutRightIsLeftAsItWas() {
        val vs = Fmp4Builder.samples(240, 1000, 300, 1, gop = 24); val other = T(1, true, 24000, Fmp4Builder.picture(w = 640, h = 360, conf = "other"), 640, 360)
        fun parts(t: T, r: IntRange) = Fmp4Builder.cat(*r.map { Fmp4Builder.fragment(Traf(t, it * 24000L, vs.subList(it * 24, it * 24 + 24))) }.toTypedArray())
        val f = Fmp4Builder.cat(Fmp4Builder.init(pic), parts(pic, 0..1), Fmp4Builder.moov(other), parts(other, 2..9))       // two seconds of one format, eight of another, glued together
        val r = Ram(f.copyOf()); assertEquals(Mp4Repair.Outcome.FAILED, Mp4Repair.repair(r) { 0L }.outcome); assertArrayEquals(f, r.b)
        val rubbish = Ram(Fmp4Builder.cat(Fmp4Builder.init(pic), parts(pic, 0..1), "<html>busy</html>".toByteArray(), parts(pic, 2..9)))
        assertEquals("rubbish between two pieces is stepped over", Mp4Repair.Outcome.REPAIRED, Mp4Repair.repair(rubbish) { 0L }.outcome); assertEquals(240, Mp4Reader(rubbish.b).track("vide")!!.samples.size)
    }
}
