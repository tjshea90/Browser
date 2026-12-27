package app.kestrel.core.media

/** A finished file that can be read and written anywhere. */
interface MediaFile {
    val length: Long
    /** Reads up to [len] bytes at [pos]; 0 or less = nothing could be read. */
    fun read(pos: Long, b: ByteArray, off: Int, len: Int): Int
    fun write(pos: Long, b: ByteArray, off: Int, len: Int)
    fun sync()
    fun truncate(len: Long) {}
}

/**
 * Gives a fragmented MP4 that is already on the tablet its length and its index, IN PLACE (VDL1, 2026-12-26): a file joined out of a stream's parts by an older version, or one that a site offers in that form. Such a file has a
 * time stamp in every `moof` and nowhere a total, so players show 0:00 and cannot seek.
 *
 * Nothing is copied: the `moof` boxes are read (a few MB of a film), a complete `moov` is appended, and then the header of the old `moov` is turned into the header of ONE `mdat` that reaches up to the new one, which hides all the
 * old boxes. The last step is a single write of 16 bytes after everything else is on disk: interrupted before it, the file is what it was; after it, it is finished.
 */
object Mp4Repair {
    enum class Outcome { /** The file had its index already, or is no MP4. */ NOT_NEEDED, REPAIRED, /** It is fragmented, but nothing could be made of it. */ FAILED, /** It is copy-protected. */ PROTECTED }
    class Result(val outcome: Outcome, val length: Long = -1L)

    private class Top(val type: String, val at: Long, val head: Int, val size: Long)

    /** Is [f] an MP4 whose length and index are missing? Reads a few KB. */
    fun needed(f: MediaFile): Boolean {
        val m = firstMoov(f) ?: return false
        return holds(f, m, "mvex") && moofFollows(f, m.at + m.size)
    }

    fun repair(f: MediaFile, nowMs: () -> Long = { System.currentTimeMillis() }): Result {
        if (!needed(f)) return Result(Outcome.NOT_NEEDED)
        val old = firstMoov(f)!!
        val nothing = object : MuxOut { override fun write(pos: Long, b: ByteArray, off: Int, len: Int) {} }
        val noJournal = object : MuxJournal { override fun append(block: ByteArray) {}; override fun recover(): List<ByteArray> = emptyList(); override fun reset() {} }
        val w = FragToMp4(nothing, noJournal, {}, 0L, nowMs, indexOnly = true)
        w.beginSegment(0, false, 1L)
        // a repair that was cut off left its `moov` at the end: the fragments end where it begins
        val end = lastBoxes(f, old)
        val buf = ByteArray(16 * 1024)
        var pos = 0L
        var fed = 0L
        while (pos < end) {
            val n = f.read(pos, buf, 0, minOf(buf.size.toLong(), end - pos).toInt())
            if (n <= 0) return Result(Outcome.FAILED)
            w.feed(buf, 0, n); pos += n; fed += n
            if (w.init?.drm == true) return Result(Outcome.PROTECTED)
            val media = minOf(w.mediaLeft, end - pos)
            if (media > 0) { w.pass(media); pos += media }
            if (fed > 1L shl 20) { fed = 0; w.forgetJournal() }
        }
        val moov = try { w.index() } catch (e: RuntimeException) { null } ?: return Result(Outcome.FAILED)
        if (w.indexed * 2 < end - old.at - old.size) return Result(Outcome.FAILED)      // most of the media would be hidden for good (damaged, or two different videos joined): better left as it is
        val was = f.length
        try { f.write(end, moov.a, 0, moov.n); f.truncate(end + moov.n); f.sync() }
        catch (e: Exception) { try { f.truncate(was) } catch (x: Exception) { /* what is left behind the last piece does no harm */ }; throw e }      // no room for the index: the file is what it was
        val h = Bytes(16)
        h.u32(1); h.str("mdat"); h.u64(end - old.at)
        f.write(old.at, h.a, 0, 16)
        f.sync()
        return Result(Outcome.REPAIRED, end + moov.n)
    }

    private fun top(f: MediaFile, at: Long): Top? {
        val len = f.length
        if (at + 8 > len) return null
        val b = ByteArray(16)
        val n = f.read(at, b, 0, minOf(16L, len - at).toInt())
        if (n < 8) return null
        var size = Fmp4Demux.u32(b, 0); var head = 8
        if (size == 1L) { if (n < 16) return null; size = (Fmp4Demux.u32(b, 8) shl 32) or Fmp4Demux.u32(b, 12); head = 16 }
        if (size == 0L) size = len - at
        if (size < head || size > len) return null
        for (k in 4 until 8) if (b[k] < 0x20) return null
        return Top(Fmp4Demux.name(b, 4), at, head, size)
    }

    private fun firstMoov(f: MediaFile): Top? {
        var at = 0L
        for (k in 0 until 64) {
            val t = top(f, at) ?: return null
            if (k == 0 && t.type !in STARTS) return null
            if (t.type == "moov") return if (t.size in 16..MAX_MOOV && t.at + t.size <= f.length) t else null
            at += t.size
        }
        return null
    }

    private fun moofFollows(f: MediaFile, from: Long): Boolean { var at = from; for (k in 0 until 64) { val t = top(f, at) ?: return false; if (t.type == "moof") return true; at += t.size }; return false }

    /** Where the stream's own boxes end: at a `moov` that is the very last box of the file and not the first one, else at the end of the file. */
    private fun lastBoxes(f: MediaFile, first: Top): Long {
        var at = first.at + first.size
        while (true) { val t = top(f, at) ?: return f.length; if (t.type == "moov" && at + t.size >= f.length) { if (!holds(f, t, "mvex")) return at }; at += t.size }
    }

    /** Is there a [type] box right inside [t]? Reads the headers of its boxes only (the `moov` of a long film is several MB). */
    private fun holds(f: MediaFile, t: Top, type: String): Boolean {
        var at = t.at + t.head
        val end = t.at + t.size
        for (k in 0 until 256) { if (at + 8 > end) return false; val c = top(f, at) ?: return false; if (c.type == type) return true; at += c.size }
        return false
    }

    private val STARTS = setOf("ftyp", "styp", "moov", "free", "skip", "wide", "sidx")
    private const val MAX_MOOV = 32L shl 20
}
