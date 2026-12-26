package app.kestrel.core.media

import app.kestrel.core.media.Fmp4Builder.T
import app.kestrel.core.media.Fmp4Builder.Traf
import app.kestrel.core.media.Fmp4Builder.V
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream

/** VDL1: the separate sound of a picture is laid into the picture's own MP4 while both arrive, whatever the sound is and in whatever order the two come. */
class SideTrackTest {
    /** The sound's file as another download writes it: [have] bytes are there. */
    private class Src(var all: ByteArray, override var runs: Int = 1, val marks: LongArray = LongArray(0)) : SideSource {
        var have = 0L
        override var epoch: Any? = "a"
        override val length get() = have
        override fun breaks() = marks.filter { it < have }.toLongArray()
        override fun read(pos: Long, b: ByteArray, off: Int, len: Int): Int { val n = minOf(len.toLong(), have - pos, 30_000L).toInt(); if (n <= 0) return -1; System.arraycopy(all, pos.toInt(), b, off, n); return n }
    }

    private val snd = T(1, false, 48000, Fmp4Builder.sound())
    private val vs = Fmp4Builder.samples(240, 1001, 200, 1, gop = 24, ctsOf = { if (it % 3 == 0) 2002 else if (it % 3 == 1) 4004 else 0 })    // ten seconds in ten parts
    private val au = Fmp4Builder.samples(470, 1024, 40, 2)
    private val vInit = Fmp4Builder.init(V)
    private fun v(k: Int, t0: Long = 0) = Fmp4Builder.fragment(Traf(V, t0 + k * 24L * 1001, vs.subList(k * 24, k * 24 + 24)))
    private fun a(k: Int, t0: Long = 0, t: T = snd) = Fmp4Builder.fragment(Traf(t, t0 + k * 47L * 1024, au.subList(k * 47, k * 47 + 47)))
    private fun sound(t0: Long = 0) = Fmp4Builder.cat(Fmp4Builder.init(snd), *(0 until 10).map { a(it, t0) }.toTypedArray())

    /** Lays [n] picture parts with [src]; [grow] says how much of the sound is there after part k. */
    private fun run(src: Src, parts: List<Pair<ByteArray, Boolean>>, init: ByteArray = vInit, grow: (Int) -> Long): Pair<ByteArray, FragToMp4> {
        val out = MemOut(); val m = FragToMp4(out, MemJournal(), {}, 0, { 0L }, src, parts.count { it.second } + 1); m.startFresh()
        for ((k, p) in parts.withIndex()) { src.have = grow(k).coerceIn(0, src.all.size.toLong()); m.beginSegment(k, p.second, 1000); if (k == 0) m.initSection(init); m.feed(p.first, 0, p.first.size); m.endSegment(); m.checkpoint(k + 1) }
        src.have = src.all.size.toLong()
        m.finish()
        return out.bytes() to m
    }
    private val ten = (0 until 10).map { v(it) to false }

    private fun times(f: ByteArray) = Mp4Reader(f).track("soun")!!.samples.map { it.dts }

    @Test fun theFileIsWholeInWhateverOrderPictureAndSoundArrive() {
        val s = sound()
        val orders = linkedMapOf<String, (Int) -> Long>("all the sound first" to { _ -> s.size.toLong() }, "none until the end" to { _ -> 0L }, "side by side" to { k -> s.size * (k + 1L) / 10 }, "a step behind" to { k -> s.size * (k - 2L) / 10 }, "in odd pieces" to { k -> k * 1777L })
        for ((what, g) in orders) {
            val (f, m) = run(Src(s), ten, grow = g)
            assertEquals("$what: pictures", Fmp4Builder.bytesOf(vs), Fmp4Builder.contents(f, "vide"))
            assertEquals("$what: sound", Fmp4Builder.bytesOf(au), Fmp4Builder.contents(f, "soun"))
            assertEquals("$what: times", (0 until 470).map { it * 1024L }, times(f))
            assertTrue(what, m.sideComplete); assertNull(m.sideProblem); assertEquals(470, m.soundFrames.toInt()); assertEquals("mp4a", m.soundCodec)
            assertTrue("$what: picture and sound lie side by side, not one behind the other", Mp4Reader(f).track("soun")!!.chunkCount >= if (what.startsWith("none")) 1 else 3)
        }
    }

    @Test fun killedAnywhereTheSoundIsNeitherLostNorDoubled() {
        val s = sound()
        val g = { k: Int -> s.size * (k + 1L) / 10 }
        val want = run(Src(s), ten, grow = g).first
        for (cut in 1..9) {
            val out = MemOut(); val j = MemJournal(); val src = Src(s)
            fun part(m: FragToMp4, k: Int) { src.have = g(k); m.beginSegment(k, false, 1000); if (k == 0 || k == cut) m.initSection(vInit); m.feed(ten[k].first, 0, ten[k].first.size); m.endSegment(); m.checkpoint(k + 1) }
            val m1 = FragToMp4(out, j, {}, 0, { 0L }, src, 1); m1.startFresh(); for (k in 0 until cut) part(m1, k)
            m1.beginSegment(cut, false, 1000); m1.feed(ten[cut].first, 0, 3000)                                 // killed in the middle of a part
            val m2 = FragToMp4(out, j, {}, 0, { 0L }, src, 1); assertEquals(cut, m2.recover())
            for (k in cut until 10) part(m2, k)
            src.have = s.size.toLong(); m2.finish()
            assertArrayEquals("cut at $cut", want, out.bytes())
        }
    }

    @Test fun oneClockForBothKeepsThemTogetherAndTwoClocksStartTogether() {
        // both count from the same day zero: the sound starts half a second later than the picture, and does so in the file
        val v0 = 900_000L * 24000; val a0 = 900_000L * 48000 + 24_000
        val same = run(Src(sound(a0)), (0 until 10).map { v(it, v0) to false }) { Long.MAX_VALUE }.first
        val wait = Mp4Reader(same).track("soun")!!.edits.first()
        assertEquals("half a second of silence first", -1L, wait.mediaTime); assertTrue("${wait.duration}", wait.duration in 495..505)
        // the picture counts from zero, the sound from somewhere else: nothing to do with each other
        val other = run(Src(sound(77_000_000)), ten) { Long.MAX_VALUE }.first
        assertEquals((0 until 470).map { it * 1024L }, times(other)); assertTrue(Mp4Reader(other).track("soun")!!.edits.none { it.mediaTime == -1L })
    }

    @Test fun soundFromBeforeThePictureIsLeftOutAndLongSoundIsKept() {
        // a playlist whose sound begins a second earlier: what is over before the first picture is shown is not kept
        val early = run(Src(sound(0)), (0 until 9).map { v(it, 24000L) to false }) { Long.MAX_VALUE }.first
        val n = Mp4Reader(early).track("soun")!!.samples.size
        assertTrue("$n", n in 422..424)
    }

    @Test fun anAdvertisementLeftOutOfThePictureIsLeftOutOfTheSound() {
        val adV = T(1, true, 24000, Fmp4Builder.picture(w = 640, h = 360, conf = "other"), 640, 360)
        val adS = Fmp4Builder.samples(48, 500, 100, 9, gop = 48); val adA = Fmp4Builder.samples(47, 1024, 33, 7)
        val adPart = Fmp4Builder.cat(Fmp4Builder.init(adV), Fmp4Builder.fragment(Traf(adV, 0, adS)))
        // film, advertisement, film: three runs on both sides
        val s1 = Fmp4Builder.cat(Fmp4Builder.init(snd), a(0), a(1), a(2)); val s2 = Fmp4Builder.cat(Fmp4Builder.init(snd), Fmp4Builder.fragment(Traf(snd, 0, adA))); val s3 = Fmp4Builder.cat(Fmp4Builder.init(snd), *(3 until 10).map { a(it) }.toTypedArray())
        val src = Src(Fmp4Builder.cat(s1, s2, s3), runs = 3, marks = longArrayOf(s1.size.toLong(), (s1.size + s2.size).toLong()))
        val parts = (0..2).map { v(it) to false } + listOf(adPart to true) + (3 until 10).mapIndexed { i, k -> Fmp4Builder.cat(vInit, v(k)) to (i == 0) }
        for (g in listOf<(Int) -> Long>({ _ -> Long.MAX_VALUE }, { _ -> 0L }, { k -> src.all.size * (k + 1L) / 11 })) {
            src.epoch = Any()
            val f = run(src, parts, grow = g).first
            assertEquals(Fmp4Builder.bytesOf(vs), Fmp4Builder.contents(f, "vide"))
            val got = Fmp4Builder.contents(f, "soun"); val want = Fmp4Builder.bytesOf(au)
            assertTrue("no sound of the advertisement", got.none { it in Fmp4Builder.bytesOf(adA) })
            assertTrue("all of the film's (one frame may go at the seam): ${got.size}", got.size in 468..470 && want.containsAll(got))
            val t = times(f); for (i in 1 until t.size) assertTrue("at the seam: ${t[i - 1]} ${t[i]}", t[i] - t[i - 1] in 1024..2100)
        }
    }

    @Test fun runsThatCannotBeCountedTogetherAreLaidEndToEnd() {
        // the sound has no discontinuities although the picture has: one clock of its own, start on start
        val f = run(Src(sound(), runs = 1), (0 until 10).map { (if (it == 5) Fmp4Builder.cat(vInit, v(it, 5_000_000)) else v(it, if (it > 5) 5_000_000 else 0)) to (it == 5) }) { Long.MAX_VALUE }.first
        assertEquals(Fmp4Builder.bytesOf(au), Fmp4Builder.contents(f, "soun"))
    }

    @Test fun aSoundThatStartsOverIsReadAgain() {
        val s = sound(); val src = Src(s)
        val out = MemOut(); val m = FragToMp4(out, MemJournal(), {}, 0, { 0L }, src, 1); m.startFresh()
        for (k in 0 until 10) {
            if (k == 4) { src.epoch = "b"; src.have = 0 } else src.have = s.size * (k + 1L) / 10
            m.beginSegment(k, false, 1000); if (k == 0) m.initSection(vInit); m.feed(ten[k].first, 0, ten[k].first.size); m.endSegment()
        }
        src.have = s.size.toLong(); m.finish()
        assertEquals(Fmp4Builder.bytesOf(au), Fmp4Builder.contents(out.bytes(), "soun"))
    }

    // ------------------------------------------------------------------------------------------------ the kinds of sound

    private fun ts(vararg n: String) = n.map { Fixtures.bytes(it) }.reduce { a, b -> a + b }
    /** What the transport-stream writer makes of the same sound when it lies inside the picture. */
    private fun reference(vararg n: String): ByteArray { val o = MemOut(); val m = TsToMp4(o, MemJournal(), {}, 0); m.startFresh(); n.forEachIndexed { i, x -> m.beginSegment(i, false, 0); val b = Fixtures.bytes(x); m.feed(b, 0, b.size); m.endSegment() }; m.finish(); return o.bytes() }

    @Test fun soundInATransportStreamWhateverItsCodec() {
        for (names in listOf(arrayOf("a_0.ts", "a_1.ts", "a_2.ts"), arrayOf("ac3_0.ts", "ac3_1.ts"), arrayOf("eac3_0.ts", "eac3_1.ts"), arrayOf("mp3_0.ts", "mp3_1.ts"))) {
            val want = reference(*names)
            // the picture of the same stream, its own sound struck out of the program table, plus the same stream again as the sound's download
            val src = Src(ts(*names)); src.have = src.all.size.toLong()
            val out = MemOut(); val m = TsToMp4(out, MemJournal(), {}, 0, side = src, pictureRuns = 1); m.startFresh()
            names.forEachIndexed { i, x -> m.beginSegment(i, false, 0); val b = silent(Fixtures.bytes(x)); m.feed(b, 0, b.size); m.endSegment() }
            m.finish()
            val f = out.bytes(); val r = Mp4Reader(f).track("soun"); val w = Mp4Reader(want).track("soun")!!
            assertTrue("${names[0]}: ${m.sideProblem}", r != null)
            assertEquals("${names[0]} codec", w.entryType, r!!.entryType); assertEquals("${names[0]} rate", w.rate to w.channels, r.rate to r.channels)
            assertEquals("${names[0]} pictures", Fmp4Builder.contents(want, "vide"), Fmp4Builder.contents(f, "vide"))
            // the first frame is over exactly when the first picture is shown (a_0) and stays out; the stream's own sound keeps it, one frame late
            val skip = w.samples.size - r.samples.size
            assertTrue("${names[0]}: $skip frames left out at the start", skip in 0..1)
            assertEquals("${names[0]} frames", Fmp4Builder.contents(want, "soun").drop(skip), Fmp4Builder.contents(f, "soun"))
            assertEquals("${names[0]} times", w.samples.dropLast(skip).map { it.dts }, r.samples.map { it.dts })
        }
    }

    /** The same transport stream without its sound: every packet of the sound's PID becomes a null packet, and the program table names it as private data nobody knows. */
    private fun silent(b: ByteArray): ByteArray {
        val c = b.copyOf(); var apid = -1
        for (p in 0 until c.size - 187 step 188) {
            val pid = ((c[p + 1].toInt() and 0x1F) shl 8) or (c[p + 2].toInt() and 0xFF)
            var q = p + 4; if (c[p + 3].toInt() and 0x20 != 0) q += 1 + (c[q].toInt() and 0xFF)
            if (c[p + 1].toInt() and 0x40 != 0 && q < p + 180) { q += 1 + (c[q].toInt() and 0xFF)
                if (c[q].toInt() == 2 && pid != 0 && pid < 0x1FFF && pid !in 1..15) {                                         // the program table
                    val len = ((c[q + 1].toInt() and 0x0F) shl 8) or (c[q + 2].toInt() and 0xFF); var e = q + 12 + (((c[q + 10].toInt() and 0x0F) shl 8) or (c[q + 11].toInt() and 0xFF)); val end = q + 3 + len - 4
                    while (e + 5 <= end) { val t = c[e].toInt() and 0xFF; val ep = ((c[e + 1].toInt() and 0x1F) shl 8) or (c[e + 2].toInt() and 0xFF); if (t in intArrayOf(0x0F, 0x03, 0x04, 0x81, 0x87)) { apid = ep; c[e] = 0xE0.toByte() }; e += 5 + (((c[e + 3].toInt() and 0x0F) shl 8) or (c[e + 4].toInt() and 0xFF)) }
                    val crc = crc32(c, q, end); for (k in 0 until 4) c[end + k] = (crc ushr (24 - 8 * k)).toByte()
                }
            }
            if (pid == apid) { c[p + 1] = 0x1F; c[p + 2] = 0xFF.toByte(); c[p + 3] = 0x10 }
        }
        check(apid > 0) { "no sound in the fixture" }
        return c
    }
    private fun crc32(b: ByteArray, from: Int, to: Int): Int { var c = -1; for (i in from until to) { c = c xor (b[i].toInt() shl 24); for (k in 0 until 8) c = if (c < 0) (c shl 1) xor 0x04C11DB7 else c shl 1 }; return c }

    /** Apple's packed audio: an ID3 tag with the time stamp, then bare frames. */
    private fun packed(names: List<String>, tag: Boolean): ByteArray {
        val o = ByteArrayOutputStream()
        for (n in names) {
            var first = true
            val d = TsDemux(object : TsDemux.Out {
                override fun video(es: ByteArray, len: Int, pts: Long, dts: Long) {}
                override fun audio(es: ByteArray, len: Int, pts: Long) {
                    if (first && tag) { val owner = "com.apple.streaming.transportStreamTimestamp".toByteArray() + 0; val body = owner + ByteArray(8) { (pts shr (56 - 8 * it)).toByte() }
                        val frame = "PRIV".toByteArray() + byteArrayOf(0, 0, 0, body.size.toByte(), 0, 0) + body
                        o.write("ID3".toByteArray() + byteArrayOf(4, 0, 0, 0, 0, 0, frame.size.toByte())); o.write(frame) }
                    first = false
                    o.write(es, 0, len)
                }
            })
            val b = Fixtures.bytes(n); d.feed(b, 0, b.size); d.endSegment()
        }
        return o.toByteArray()
    }

    @Test fun bareSoundFramesWithAndWithoutTimeStamps() {
        for (names in listOf(listOf("a_0.ts", "a_1.ts", "a_2.ts"), listOf("ac3_0.ts", "ac3_1.ts"), listOf("eac3_0.ts", "eac3_1.ts"), listOf("mp3_0.ts", "mp3_1.ts"))) {
            val want = Mp4Reader(reference(*names.toTypedArray())).track("soun")!!
            for (tag in listOf(true, false)) for (step in listOf(Long.MAX_VALUE, 5_000L)) {
                val src = Src(packed(names, tag))
                val out = MemOut(); val m = TsToMp4(out, MemJournal(), {}, 0, side = src, pictureRuns = 1); m.startFresh()
                names.forEachIndexed { i, x -> src.have = minOf(src.all.size.toLong(), if (step == Long.MAX_VALUE) step else step * i); m.beginSegment(i, false, 0); val b = silent(Fixtures.bytes(x)); m.feed(b, 0, b.size); m.endSegment(); m.checkpoint(i + 1) }
                src.have = src.all.size.toLong(); m.finish()
                val r = Mp4Reader(out.bytes()).track("soun")!!
                val what = "${names[0]} tag=$tag step=$step"
                assertEquals(what, want.entryType, r.entryType)
                val skip = want.samples.size - r.samples.size
                assertTrue("$what: ${r.samples.size} of ${want.samples.size}", skip in (if (tag) 0 else -3)..1)
                if (tag) assertEquals(what, want.samples.drop(skip).map { it.size }, r.samples.map { it.size })
            }
        }
    }

    @Test fun soundThatCannotBeReadIsNamedAndThePictureIsStillWhole() {
        val locked = T(1, false, 48000, Fmp4Builder.sound(type = "enca"))
        val cases = linkedMapOf("copy-protected" to Fmp4Builder.cat(Fmp4Builder.init(locked), a(0, t = locked)), "does not know" to ByteArray(200_000) { (it * 7).toByte() }, "no sound" to Fmp4Builder.cat(vInit, v(0)))
        for ((word, bytes) in cases) {
            val (f, m) = run(Src(bytes), ten) { Long.MAX_VALUE }
            assertFalse(m.sideComplete); assertTrue("$word: ${m.sideProblem}", m.sideProblem!!.contains(word)); assertEquals(0, m.soundFrames.toInt())
            assertEquals(Fmp4Builder.bytesOf(vs), Fmp4Builder.contents(f, "vide")); assertNull(Mp4Reader(f).track("soun"))
        }
    }
}
