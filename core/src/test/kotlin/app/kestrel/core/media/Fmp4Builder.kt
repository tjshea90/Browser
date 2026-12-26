package app.kestrel.core.media

/** Builds fragmented MP4 by hand (it shares no code with the reader under test): the shapes real packagers use, with samples of known bytes. */
object Fmp4Builder {
    class S(val data: ByteArray, val dur: Int, val cts: Int = 0, val sync: Boolean = true)
    class T(val id: Int, val video: Boolean, val scale: Int, val entry: ByteArray, val w: Int = 0, val h: Int = 0, val elst: List<Pair<Long, Long>> = emptyList(), val lang: Int = 0x15C7)
    /** One `traf`: [time] null = no `tfdt`. */
    class Traf(val t: T, val time: Long?, val samples: List<S>)

    class B { val o = java.io.ByteArrayOutputStream()
        fun u8(v: Int) = apply { o.write(v) }
        fun u16(v: Int) = u8(v shr 8).u8(v)
        fun u32(v: Long) = u8((v shr 24).toInt()).u8((v shr 16).toInt()).u8((v shr 8).toInt()).u8(v.toInt())
        fun u32(v: Int) = u32(v.toLong() and 0xFFFFFFFFL)
        fun u64(v: Long) = u32(v ushr 32).u32(v and 0xFFFFFFFFL)
        fun s(x: String) = apply { for (c in x) o.write(c.code) }
        fun put(b: ByteArray) = apply { o.write(b) }
        fun z(n: Int) = apply { for (i in 0 until n) o.write(0) }
        val bytes: ByteArray get() = o.toByteArray() }
    fun box(type: String, body: ByteArray): ByteArray = B().u32(body.size + 8).s(type).put(body).bytes
    fun full(type: String, v: Int, flags: Int, body: ByteArray): ByteArray = box(type, B().u8(v).u8(flags shr 16).u8(flags shr 8).u8(flags).put(body).bytes)
    fun cat(vararg p: ByteArray): ByteArray = B().also { b -> p.forEach { b.put(it) } }.bytes

    /** A picture's sample entry with a made-up configuration box. */
    fun picture(type: String = "avc1", w: Int = 320, h: Int = 180, conf: String = "conf-A", confBox: String = "avcC", extra: ByteArray = ByteArray(0)): ByteArray =
        box(type, cat(B().z(6).u16(1).z(16).u16(w).u16(h).u32(0x00480000).u32(0x00480000).u32(0).u16(1).z(32).u16(24).u16(0xFFFF).bytes, box(confBox, conf.toByteArray()), extra))
    fun sound(type: String = "mp4a", rate: Int = 48000, ch: Int = 2, conf: String = "dops", confBox: String = "dOps", extra: ByteArray = ByteArray(0)): ByteArray =
        box(type, cat(B().z(6).u16(1).z(8).u16(ch).u16(16).z(4).u32(rate.toLong() shl 16).bytes, box(confBox, conf.toByteArray()), extra))

    /** Its media begins two frames before it is shown and its edit list says so (B-frames, as ffmpeg and Shaka write it). */
    val V = T(1, true, 24000, picture(), 320, 180, elst = listOf(0L to 2002L))
    val A = T(2, false, 48000, sound())

    fun init(vararg ts: T, trexDur: Int = 0, samplesInMoov: Boolean = false): ByteArray = cat(box("ftyp", B().s("iso6").u32(0).s("iso6").s("cmfc").bytes), moov(*ts, trexDur = trexDur))
    fun moov(vararg ts: T, trexDur: Int = 0): ByteArray {
        val m = B().put(full("mvhd", 0, 0, B().z(8).u32(1000).u32(0).u32(0x00010000).u16(0x100).z(10).put(matrix()).z(24).u32(9).bytes))
        for (t in ts) {
            val stbl = cat(full("stsd", 0, 0, B().u32(1).put(t.entry).bytes), full("stts", 0, 0, B().u32(0).bytes), full("stsc", 0, 0, B().u32(0).bytes), full("stsz", 0, 0, B().u32(0).u32(0).bytes), full("stco", 0, 0, B().u32(0).bytes))
            val mdia = cat(full("mdhd", 0, 0, B().z(8).u32(t.scale).u32(0).u16(t.lang).u16(0).bytes), full("hdlr", 0, 0, B().u32(0).s(if (t.video) "vide" else "soun").z(12).s("x").u8(0).bytes), box("minf", box("stbl", stbl)))
            val e = if (t.elst.isEmpty()) ByteArray(0) else box("edts", full("elst", 0, 0, B().u32(t.elst.size).also { b -> for ((d, mt) in t.elst) b.u32(d).u32(mt).u32(0x10000) }.bytes))
            m.put(box("trak", cat(full("tkhd", 0, 7, B().z(8).u32(t.id).u32(0).u32(0).z(8).z(8).put(matrix()).u32(t.w.toLong() shl 16).u32(t.h.toLong() shl 16).bytes), e, box("mdia", mdia))))
        }
        m.put(box("mvex", cat(*ts.map { full("trex", 0, 0, B().u32(it.id).u32(1).u32(trexDur).u32(0).u32(0).bytes) }.toTypedArray())))
        return box("moov", m.bytes)
    }
    private fun matrix() = B().u32(0x00010000).z(12).u32(0x00010000).z(12).u32(0x40000000).bytes

    enum class Base { MOOF, /** neither flag nor offset: the old rule, each traf follows the one before */ LEGACY, /** absolute offsets of the packager's own file */ FOREIGN }

    /** `moof` + `mdat`. The runs lie in the `mdat` in the order of [trafs]. */
    fun fragment(vararg trafs: Traf, base: Base = Base.MOOF, foreignAt: Long = 5_000_000, bigMdat: Boolean = false, openMdat: Boolean = false, flags: Boolean = true, gapBefore: Int = 0): ByteArray {
        fun moof(size: Int): ByteArray {
            val head = if (bigMdat) 16 else 8
            var off = size + head + gapBefore
            val b = B().put(full("mfhd", 0, 0, B().u32(1).bytes))
            for ((k, tr) in trafs.withIndex()) {
                val tfhd = when (base) {
                    Base.MOOF -> full("tfhd", 0, 0x20000, B().u32(tr.t.id).bytes)
                    Base.LEGACY -> full("tfhd", 0, 0, B().u32(tr.t.id).bytes)
                    Base.FOREIGN -> full("tfhd", 0, 0x1, B().u32(tr.t.id).u64(foreignAt).bytes)
                }
                val tfdt = tr.time?.let { full("tfdt", 1, 0, B().u64(it).bytes) } ?: ByteArray(0)
                val withOffset = base != Base.LEGACY || k == 0
                val fl = 0x100 or 0x200 or 0x800 or (if (withOffset) 1 else 0) or (if (flags) 0x400 else 0)
                val r = B().u32(tr.samples.size); if (withOffset) r.u32(off)
                for (s in tr.samples) { r.u32(s.dur).u32(s.data.size); if (flags) r.u32(if (s.sync) 0x02000000 else 0x01010000); r.u32(s.cts) }
                b.put(box("traf", cat(tfhd, tfdt, full("trun", 1, fl, r.bytes))))
                off += tr.samples.sumOf { it.data.size }
            }
            return box("moof", b.bytes)
        }
        val size = moof(0).size
        val m = moof(size)
        check(m.size == size)
        val body = B().z(gapBefore).also { b -> for (t in trafs) for (s in t.samples) b.put(s.data) }.bytes
        val mdat = when { openMdat -> cat(B().u32(0).s("mdat").bytes, body); bigMdat -> cat(B().u32(1).s("mdat").u64(body.size + 16L).bytes, body); else -> box("mdat", body) }
        return cat(m, mdat)
    }

    /** [n] samples of [size]-ish bytes whose content names them. */
    fun samples(n: Int, dur: Int, size: Int, tag: Int, gop: Int = 1, ctsOf: (Int) -> Int = { 0 }, from: Int = 0): List<S> = (0 until n).map { i -> val k = from + i; S(ByteArray(size + (k * 37) % 23) { j -> (tag * 31 + k * 7 + j).toByte() }, dur, ctsOf(k), k % gop == 0) }

    /** The bytes of a finished file's track, sample by sample, as an independent reader finds them. */
    fun contents(file: ByteArray, type: String): List<List<Byte>> = Mp4Reader(file).track(type)!!.samples.map { s -> file.copyOfRange(s.offset.toInt(), s.offset.toInt() + s.size).toList() }
    fun bytesOf(l: List<S>): List<List<Byte>> = l.map { it.data.toList() }
}
