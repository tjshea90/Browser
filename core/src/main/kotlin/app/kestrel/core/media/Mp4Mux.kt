package app.kestrel.core.media

import java.util.BitSet

/** Where the muxer puts its bytes: the download's file, addressed by absolute position. [truncate] drops everything after [len] (stale bytes of an earlier, interrupted run). */
interface MuxOut {
    fun write(pos: Long, b: ByteArray, off: Int, len: Int)
    fun truncate(len: Long) {}
}

/** Growable big-endian byte buffer with MP4 box helpers (also used for the journal's variable-length integers). */
internal class Bytes(cap: Int = 256) {
    var a = ByteArray(cap)
    var n = 0

    private fun ensure(k: Int) { if (n + k > a.size) a = a.copyOf(maxOf(a.size * 2, n + k)) }
    fun clear() { n = 0 }
    fun u8(v: Int) { ensure(1); a[n++] = v.toByte() }
    fun u16(v: Int) { u8(v shr 8); u8(v) }
    fun u32(v: Long) { u8((v shr 24).toInt()); u8((v shr 16).toInt()); u8((v shr 8).toInt()); u8(v.toInt()) }
    fun u32(v: Int) = u32(v.toLong() and 0xFFFFFFFFL)
    fun u64(v: Long) { u32(v ushr 32); u32(v and 0xFFFFFFFFL) }
    fun str(s: String) { for (c in s) u8(c.code) }
    fun put(b: ByteArray, off: Int = 0, len: Int = b.size) { ensure(len); System.arraycopy(b, off, a, n, len); n += len }
    fun zeros(k: Int) { ensure(k); java.util.Arrays.fill(a, n, n + k, 0); n += k }
    fun patch32(at: Int, v: Int) { a[at] = (v ushr 24).toByte(); a[at + 1] = (v ushr 16).toByte(); a[at + 2] = (v ushr 8).toByte(); a[at + 3] = v.toByte() }

    inline fun box(type: String, body: () -> Unit) { val at = n; u32(0); str(type); body(); patch32(at, n - at) }
    inline fun fullBox(type: String, version: Int, flags: Int, body: () -> Unit) = box(type) { u8(version); u8(flags shr 16); u8(flags shr 8); u8(flags); body() }

    // variable-length integers for the journal (LEB128; signed values zig-zag coded)
    fun varint(v: Long) { var x = v; while (x and 0x7F.inv().toLong() != 0L) { u8(((x and 0x7F) or 0x80).toInt()); x = x ushr 7 }; u8(x.toInt()) }
    fun zigzag(v: Long) = varint((v shl 1) xor (v shr 63))
}

/** Reads what [Bytes.varint] wrote. */
internal class Reader(private val b: ByteArray, private val end: Int = b.size) {
    var pos = 0
    val more: Boolean get() = pos < end
    fun u8(): Int { check(pos < end) { "journal ends early" }; return b[pos++].toInt() and 0xFF }
    fun varint(): Long { var v = 0L; var shift = 0; while (true) { val x = u8(); v = v or ((x and 0x7F).toLong() shl shift); if (x and 0x80 == 0) return v; shift += 7; check(shift < 70) } }
    fun zigzag(): Long { val z = varint(); return (z ushr 1) xor -(z and 1) }
    fun bytes(n: Int): ByteArray { check(pos + n <= end) { "journal ends early" }; val r = b.copyOfRange(pos, pos + n); pos += n; return r }
}

/**
 * The sound track's codec: [kind] is one of the `Mp4Mux.KIND_*` constants, [config] its own configuration (AAC: the 2-byte AudioSpecificConfig, AC-3: the `dac3` body, E-AC-3: the `dec3` body, MP3: the one
 * byte object type of its `esds`), [frameSamples] how many samples one frame lasts (1024 AAC, 1536 AC-3, 256 x blocks E-AC-3, 1152 or 576 MP3).
 */
class AudioCfg(val kind: Int, val rate: Int, val channels: Int, val config: ByteArray, val frameSamples: Int)

/**
 * VDL1: a track taken over from another MP4 as it is (a fragmented stream's own init section): [entry] is its complete sample entry box (`avc1`, `hvc1`, `mp4a`, `ec-3`, `Opus` ... with everything inside it), [scale] its own
 * clock in ticks per second. [width] / [height] are the 16.16 numbers of its `tkhd`, [matrix] the 36 bytes that turn or flip the picture (null = none), [lang] the packed language of its `mdhd`.
 */
class RawTrack(val entry: ByteArray, val scale: Long, val width: Long = 0, val height: Long = 0, val matrix: ByteArray? = null, val lang: Int = LANG_UND) {
    /** Two tracks are the same format when a player needs nothing new to go from one to the other. */
    fun sameAs(o: RawTrack): Boolean = scale == o.scale && width == o.width && height == o.height && java.util.Arrays.equals(entry, o.entry)
    companion object { const val LANG_UND = 0x55C4 }
}

/**
 * Writes a plain (progressive, not fragmented) MP4 while the samples are still arriving: `ftyp`, a `wide`+`mdat` header that is patched at the end, the samples in arrival order, and the
 * `moov` with all sample tables after them. Local files do not need the `moov` in front, and a progressive file scrubs and shares everywhere (a fragmented one does not).
 *
 * One picture track (H.264 or H.265, 90 kHz) and optionally one sound track (AAC, AC-3, E-AC-3 or MP3; time scale = its sample rate). VDL1: either track may instead be a [RawTrack] (any codec, its own clock), and a file
 * with sound only is possible. Everything it does to its tables is also recorded in a small journal ([drainJournal]) in
 * the exact order it happened, so a fresh muxer can be brought to the same state with [replay] after the process was killed (the samples are already in the file).
 * [mark] / [rollback] cut the tables and the write position back to an earlier point (an advertisement run that turned out not to belong in the file).
 */
class Mp4Mux(private val out: MuxOut, private val nowMs: () -> Long = { System.currentTimeMillis() }) {
    /** A point the muxer can go back to. Taking one closes the current chunk. */
    class Mark(val pos: Long, val v: Int, val a: Int, val c: Int, val aEnd: Long)

    var pos = HEADER_END
        private set
    private var writing = true

    // picture track: size, decode time (90 kHz, on the muxer's own timeline), composition offset, sync flag
    private var vSize = IntArray(2048)
    private var vDts = LongArray(2048)
    private var vCts = IntArray(2048)
    private val vSync = BitSet()
    var videoCount = 0
        private set
    var width = 0
        private set
    var height = 0
        private set
    private var avcC: ByteArray? = null      // the codec configuration of the picture track: `avcC` for H.264, `hvcC` for H.265
    private var hevc = false
    /** Ticks per second of the picture track (90000 for a transport stream, the stream's own for a [RawTrack]). */
    var videoScale = 90000L
        private set
    private var vRaw: RawTrack? = null

    // sound track: size and duration per frame (1024 ticks of the sample rate; a gap in the stream lengthens the frame before it)
    private var aSize = IntArray(2048)
    private var aDur = IntArray(2048)
    var audioCount = 0
        private set
    private var aFirstTick = 0L
    private var aEndTick = 0L
    private var asc: ByteArray? = null
    private var aKind = KIND_AAC
    private var aFrame = AAC_FRAME
    var sampleRate = 0
        private set
    private var channels = 0
    /** Ticks per second of the sound track: its sample rate, or a [RawTrack]'s own clock. */
    var audioScale = 0L
        private set
    private var aRaw: RawTrack? = null

    // chunks: runs of samples of one track that are contiguous in the file
    private var cOff = LongArray(1024)
    private var cTrack = ByteArray(1024)
    private var cSamples = IntArray(1024)
    private var cCount = 0
    private var open = false
    private var openTrack = 0

    private val journal = Bytes(1024)

    /** The decode time of the last picture (90 kHz) and the nominal length of a picture; the glue uses them to place the next run. */
    val lastVideoDts: Long get() = if (videoCount > 0) vDts[videoCount - 1] else 0L
    val videoDuration: Int get() = lastVideoDuration()
    /** How long the very last picture is shown, where the stream says it (0 = as long as the one before it). */
    var lastLength = 0L
    /** End of the sound track in 90 kHz ticks (0 without sound). */
    val audioEnd90k: Long get() = if (sampleRate > 0 && audioCount > 0) aEndTick * 90000L / sampleRate else 0L
    val hasAudioConfig: Boolean get() = (asc != null && sampleRate > 0) || aRaw != null
    /** The sound track's sample entry type, "" without sound. */
    val soundCodec: String get() = if (audioCount == 0) "" else aRaw?.let { Fmp4Demux.name(it.entry, 4) } ?: when (aKind) { KIND_AC3 -> "ac-3"; KIND_EAC3 -> "ec-3"; else -> "mp4a" }
    val hasVideoConfig: Boolean get() = avcC != null || vRaw != null
    /** Where everything kept so far ends, in ticks of the picture track's clock (of the sound's when there is no picture). */
    val endTick: Long get() = when {
        videoCount == 0 -> if (audioCount > 0) aEndTick else 0L
        audioCount == 0 || audioScale <= 0 -> lastVideoDts + videoDuration
        else -> maxOf(lastVideoDts + videoDuration, rescale(aEndTick, audioScale, videoScale))
    }
    /** Where the next sound frame would start, in sample-rate ticks. */
    val audioEndTick: Long get() = aEndTick

    /** Writes the file header; a muxer rebuilt by [replay] must not (the header is in the file already). */
    fun start() {
        val h = Bytes(HEADER_END.toInt())
        h.box("ftyp") { h.str("isom"); h.u32(512); h.str("isom"); h.str("iso2"); h.str("avc1"); h.str("mp41") }
        h.u32(8); h.str("wide")
        h.u32(0); h.str("mdat")
        check(h.n.toLong() == HEADER_END)
        out.write(0, h.a, 0, h.n)
    }

    /** The picture is H.264: [avcConfig] is the `avcC` body. */
    fun setVideo(w: Int, h: Int, avcConfig: ByteArray) {
        width = w; height = h; avcC = avcConfig; hevc = false; vRaw = null; videoScale = 90000L
        journal.u8(E_CFGV); journal.varint(w.toLong()); journal.varint(h.toLong()); journal.varint(avcConfig.size.toLong()); journal.put(avcConfig)
    }

    /** The picture is H.265: [hvcConfig] is the `hvcC` body (sample entry `hvc1`; the parameter sets live there, not in the samples). */
    fun setVideoHevc(w: Int, h: Int, hvcConfig: ByteArray) {
        width = w; height = h; avcC = hvcConfig; hevc = true; vRaw = null; videoScale = 90000L
        journal.u8(E_CFGV2); journal.u8(1); journal.varint(w.toLong()); journal.varint(h.toLong()); journal.varint(hvcConfig.size.toLong()); journal.put(hvcConfig)
    }

    /** The sound is AAC: [config] is its AudioSpecificConfig. */
    fun setAudio(config: ByteArray, rate: Int, channelCount: Int) = setAudio(AudioCfg(KIND_AAC, rate, channelCount, config, AAC_FRAME))

    fun setAudio(c: AudioCfg) {
        asc = c.config; sampleRate = c.rate; channels = c.channels; aKind = c.kind; aFrame = c.frameSamples; aRaw = null; audioScale = c.rate.toLong()
        if (c.kind == KIND_AAC && c.frameSamples == AAC_FRAME) { journal.u8(E_CFGA); journal.varint(c.rate.toLong()); journal.varint(c.channels.toLong()); journal.varint(c.config.size.toLong()); journal.put(c.config) }
        else { journal.u8(E_CFGA2); journal.u8(c.kind); journal.varint(c.frameSamples.toLong()); journal.varint(c.rate.toLong()); journal.varint(c.channels.toLong()); journal.varint(c.config.size.toLong()); journal.put(c.config) }
    }

    /** VDL1: the picture track as another MP4 describes it; the times given to [addVideo] are then ticks of its own clock. */
    fun setVideoRaw(t: RawTrack) { applyVideoRaw(t); journal.u8(E_RAWV); rawToJournal(t) }

    /** VDL1: the sound track as another MP4 describes it; frames then come with their own lengths ([addAudioTimed]). */
    fun setAudioRaw(t: RawTrack) { applyAudioRaw(t); journal.u8(E_RAWA); rawToJournal(t) }

    private fun applyVideoRaw(t: RawTrack) { vRaw = t; avcC = null; hevc = false; width = (t.width shr 16).toInt(); height = (t.height shr 16).toInt(); videoScale = t.scale }
    private fun applyAudioRaw(t: RawTrack) { aRaw = t; asc = null; sampleRate = 0; channels = 0; audioScale = t.scale }

    private fun rawToJournal(t: RawTrack) {
        journal.varint(t.scale); journal.varint(t.width); journal.varint(t.height); journal.varint(t.lang.toLong())
        journal.varint((t.matrix?.size ?: 0).toLong()); t.matrix?.let { journal.put(it) }
        journal.varint(t.entry.size.toLong()); journal.put(t.entry)
    }
    private fun rawFromJournal(r: Reader): RawTrack {
        val scale = r.varint(); val w = r.varint(); val h = r.varint(); val lang = r.varint().toInt()
        val m = r.varint().toInt().let { if (it > 0) r.bytes(it) else null }
        return RawTrack(r.bytes(r.varint().toInt()), scale, w, h, m, lang)
    }

    fun addVideo(b: ByteArray, off: Int, len: Int, dts: Long, cts: Int, sync: Boolean) {
        require(len > 0)
        if (writing) out.write(pos, b, off, len)
        val prev = if (videoCount > 0) vDts[videoCount - 1] else 0L
        applyVideo(len, dts, cts, sync)
        journal.u8(E_V); journal.varint((len.toLong() shl 1) or (if (sync) 1L else 0L)); journal.zigzag(dts - prev); journal.zigzag(cts.toLong())
    }

    /** [n] sound frames (one sample each), [sizes] long, laid end to end in `b[off until off+total]`; [startTick] is the stream time of the first in sample-rate ticks. */
    fun addAudio(b: ByteArray, off: Int, total: Int, sizes: IntArray, n: Int, startTick: Long) {
        require(n > 0 && sampleRate > 0)
        if (writing) out.write(pos, b, off, total)
        val before = aEndTick
        applyAudio(sizes, n, total, startTick)
        journal.u8(E_A); journal.zigzag(startTick - (if (audioCount > n) before else 0L)); journal.varint(n.toLong()); for (i in 0 until n) journal.varint(sizes[i].toLong())
    }

    /** [addAudio] for frames that say how long they last ([durs], ticks of the sound track's clock): the sound of another MP4. */
    fun addAudioTimed(b: ByteArray, off: Int, total: Int, sizes: IntArray, durs: IntArray, n: Int, startTick: Long) {
        require(n > 0 && audioScale > 0)
        if (writing) out.write(pos, b, off, total)
        val before = aEndTick
        applyAudio(sizes, n, total, startTick, durs)
        journal.u8(E_AT); journal.zigzag(startTick - (if (audioCount > n) before else 0L)); journal.varint(n.toLong())
        var last = -1
        for (i in 0 until n) { val same = durs[i] == last; journal.varint((sizes[i].toLong() shl 1) or (if (same) 1L else 0L)); if (!same) { journal.varint(durs[i].toLong()); last = durs[i] } }
    }

    // VDL1: a fragmented MP4's media goes through in the pieces it arrives in, without being gathered sample by sample: [put] writes, [videoDone] / [audioDone] tell the tables which sample the next bytes were.
    private var ahead = 0L                            // bytes put and not yet named (negative while samples are named before their piece is written)

    fun put(b: ByteArray, off: Int, len: Int) { if (writing) out.write(pos + ahead, b, off, len); ahead += len }
    fun videoDone(len: Int, dts: Long, cts: Int, sync: Boolean) { val w = writing; writing = false; try { addVideo(NOTHING, 0, len, dts, cts, sync) } finally { writing = w }; ahead -= len }
    fun audioDone(sizes: IntArray, durs: IntArray, n: Int, total: Int, startTick: Long) { val w = writing; writing = false; try { addAudioTimed(NOTHING, 0, total, sizes, durs, n, startTick) } finally { writing = w }; ahead -= total }
    /** Bytes put for a sample that never became whole are forgotten: the next ones go over them. */
    fun forgetPut() { ahead = 0 }

    /** VDL1 (repairing a finished file, [Mp4Repair]): the samples that follow are already in the file, at [p]; only the tables learn about them. */
    fun indexAt(p: Long) { writing = false; if (p != pos) { open = false; pos = p } }

    fun closeChunk() { open = false; journal.u8(E_CLOSE) }

    fun mark(): Mark { closeChunk(); return Mark(pos, videoCount, audioCount, cCount, aEndTick) }

    fun rollback(m: Mark) {
        applyRollback(m.pos, m.v, m.a, m.c, m.aEnd)
        journal.u8(E_ROLLBACK); journal.varint(m.pos); journal.varint(m.v.toLong()); journal.varint(m.a.toLong()); journal.varint(m.c.toLong()); journal.zigzag(m.aEnd)
    }

    /** The table changes since the last call, in order, ready to be appended to the journal file. */
    fun drainJournal(): ByteArray { val r = journal.a.copyOf(journal.n); journal.clear(); return r }

    /** Re-applies what [drainJournal] returned (in the same order); the file is not written. */
    fun replay(events: ByteArray) {
        val r = Reader(events)
        writing = false
        try {
            var prevDts = if (videoCount > 0) vDts[videoCount - 1] else 0L
            while (r.more) {
                when (val e = r.u8()) {
                    E_V -> {
                        val sz = r.varint(); val dts = prevDts + r.zigzag(); val cts = r.zigzag().toInt()
                        applyVideo((sz ushr 1).toInt(), dts, cts, sz and 1L == 1L); prevDts = dts
                    }
                    E_A -> {
                        val start = r.zigzag(); val n = r.varint().toInt()
                        val sizes = IntArray(n); var total = 0
                        for (i in 0 until n) { sizes[i] = r.varint().toInt(); total += sizes[i] }
                        applyAudio(sizes, n, total, (if (audioCount > 0) aEndTick else 0L) + start)
                    }
                    E_AT -> {
                        val start = r.zigzag(); val n = r.varint().toInt()
                        val sizes = IntArray(n); val durs = IntArray(n); var total = 0; var last = -1
                        for (i in 0 until n) { val v = r.varint(); sizes[i] = (v ushr 1).toInt(); if (v and 1L == 0L) last = r.varint().toInt(); durs[i] = last; total += sizes[i] }
                        applyAudio(sizes, n, total, (if (audioCount > 0) aEndTick else 0L) + start, durs)
                    }
                    E_RAWV -> applyVideoRaw(rawFromJournal(r))
                    E_RAWA -> applyAudioRaw(rawFromJournal(r))
                    E_CLOSE -> open = false
                    E_ROLLBACK -> {
                        val p = r.varint(); val v = r.varint().toInt(); val a = r.varint().toInt(); val c = r.varint().toInt(); val ae = r.zigzag()
                        applyRollback(p, v, a, c, ae); prevDts = if (videoCount > 0) vDts[videoCount - 1] else 0L
                    }
                    E_CFGV -> { val w = r.varint().toInt(); val h = r.varint().toInt(); val l = r.varint().toInt(); width = w; height = h; avcC = r.bytes(l); hevc = false; vRaw = null; videoScale = 90000L }
                    E_CFGV2 -> { val codec = r.u8(); val w = r.varint().toInt(); val h = r.varint().toInt(); val l = r.varint().toInt(); width = w; height = h; avcC = r.bytes(l); hevc = codec == 1; vRaw = null; videoScale = 90000L }
                    E_CFGA -> { val rate = r.varint().toInt(); val ch = r.varint().toInt(); val l = r.varint().toInt(); sampleRate = rate; channels = ch; asc = r.bytes(l); aKind = KIND_AAC; aFrame = AAC_FRAME; aRaw = null; audioScale = rate.toLong() }
                    E_CFGA2 -> { val kind = r.u8(); val fs = r.varint().toInt(); val rate = r.varint().toInt(); val ch = r.varint().toInt(); val l = r.varint().toInt(); sampleRate = rate; channels = ch; asc = r.bytes(l); aKind = kind; aFrame = fs; aRaw = null; audioScale = rate.toLong() }
                    else -> error("unknown journal event $e")
                }
            }
        } finally { writing = true }
    }

    // ---- the state changes, shared by the live calls and the replay

    private fun applyVideo(len: Int, dts: Long, cts: Int, sync: Boolean) {
        if (videoCount == vSize.size) { val n = videoCount * 2; vSize = vSize.copyOf(n); vDts = vDts.copyOf(n); vCts = vCts.copyOf(n) }
        vSize[videoCount] = len; vDts[videoCount] = dts; vCts[videoCount] = cts
        if (sync) vSync.set(videoCount)
        videoCount++
        chunk(0, 1, len)
    }

    private fun applyAudio(sizes: IntArray, n: Int, total: Int, startTick: Long, durs: IntArray? = null) {
        if (audioCount == 0) { aFirstTick = startTick; aEndTick = startTick }
        else {
            val gap = startTick - aEndTick
            if (gap > audioScale / 20) { aDur[audioCount - 1] += gap.toInt(); aEndTick = startTick }     // a real gap in the stream: the frame before it is held that much longer
        }
        for (i in 0 until n) {
            if (audioCount == aSize.size) { val m = audioCount * 2; aSize = aSize.copyOf(m); aDur = aDur.copyOf(m) }
            val d = if (durs != null) durs[i] else aFrame
            aSize[audioCount] = sizes[i]; aDur[audioCount] = d; audioCount++
            aEndTick += d
        }
        chunk(1, n, total)
    }

    private fun applyRollback(p: Long, v: Int, a: Int, c: Int, aEnd: Long) {
        if (v < videoCount) vSync.clear(v, videoCount)
        videoCount = v; audioCount = a; cCount = c; pos = p; aEndTick = aEnd; open = false
    }

    private fun chunk(track: Int, samples: Int, bytes: Int) {
        if (!(open && openTrack == track)) {
            if (cCount == cOff.size) { val m = cCount * 2; cOff = cOff.copyOf(m); cTrack = cTrack.copyOf(m); cSamples = cSamples.copyOf(m) }
            cOff[cCount] = pos; cTrack[cCount] = track.toByte(); cSamples[cCount] = 0; cCount++
            open = true; openTrack = track
        }
        cSamples[cCount - 1] += samples
        pos += bytes
    }

    private fun lastVideoDuration(): Int = when {
        lastLength in 1..Int.MAX_VALUE -> lastLength.toInt()
        videoCount >= 2 -> (vDts[videoCount - 1] - vDts[videoCount - 2]).coerceIn(1L, minOf(5 * videoScale, Int.MAX_VALUE.toLong())).toInt()
        else -> maxOf(1L, videoScale / 30).toInt()
    }

    /**
     * Ends the file: the `moov` goes after the samples, the `mdat` header in front is patched with the real size, and anything left over from an interrupted earlier run beyond the end is cut
     * off. Returns the file's length. Needs at least one picture, or (a file with sound only) one sound frame.
     */
    fun finish(): Long {
        val moov = moov()
        val mdatEnd = pos
        out.write(mdatEnd, moov.a, 0, moov.n)
        val mdatBox = mdatEnd - (HEADER_END - 8)
        val h = Bytes(16)
        if (mdatBox <= 0xFFFFFFFFL) {
            h.u32(mdatBox); h.str("mdat")
            out.write(HEADER_END - 8, h.a, 0, 8)
        } else {                                                                // more than 4 GB: the `wide` box makes room for the 64-bit size
            h.u32(1); h.str("mdat"); h.u64(mdatEnd - (HEADER_END - 16))
            out.write(HEADER_END - 16, h.a, 0, 16)
        }
        val total = mdatEnd + moov.n
        out.truncate(total)
        return total
    }

    // ---- moov

    /** The `moov` box for everything in the tables. */
    internal fun moov(): Bytes {
        check(if (videoCount > 0) hasVideoConfig else audioCount > 0 && hasAudioConfig) { "no picture" }
        return buildMoov()
    }

    private fun ms(ticks: Long, scale: Long): Long = (ticks * 1000L + scale / 2) / scale

    private fun buildMoov(): Bytes {
        val m = Bytes(64 * 1024 + videoCount * 12 + audioCount * 10)
        val hasVideo = videoCount > 0
        val hasAudio = audioCount > 0 && hasAudioConfig
        val vs = videoScale; val als = audioScale
        val vFirst = if (hasVideo) vDts[0] else 0L
        val vMediaDur = if (hasVideo) vDts[videoCount - 1] - vFirst + lastVideoDuration() else 0L
        // Composition span of the pictures on the media timeline (0 = the first sample's decode time): B-frames are SHOWN after they are decoded, so the first picture shown is not at 0 and the last
        // one ends after the last decode time. The edit list must start at the first shown picture and end after the last, or a player cuts frames off.
        var vMinCt = Long.MAX_VALUE; var vCtEnd = 0L
        for (i in 0 until videoCount) {
            val dur = if (i < videoCount - 1) vDts[i + 1] - vDts[i] else lastVideoDuration().toLong()
            val ct = vDts[i] - vFirst + vCts[i]
            if (ct < vMinCt) vMinCt = ct
            if (ct + dur > vCtEnd) vCtEnd = ct + dur
        }
        if (vMinCt < 0) vMinCt = 0                                                 // an edit list cannot start before the media does
        // everything below counts in ticks of the picture track's clock (of the sound's own when there is no picture)
        val cs = if (hasVideo) vs else als
        val aFirstC = if (hasAudio) rescale(aFirstTick, als, cs) else Long.MAX_VALUE
        val aMediaDur = if (hasAudio) aEndTick - aFirstTick else 0L
        val p0 = if (hasVideo) minOf(vFirst + vMinCt, aFirstC) else aFirstC      // presentation zero: the earliest thing that is shown or heard
        val vStart = if (hasVideo) vFirst + vMinCt - p0 else 0L                   // how long after zero the first picture is shown
        val vEditDur = if (hasVideo) ms(vCtEnd - vMinCt, vs) else 0L
        val vTrackDur = ms(vStart, cs) + vEditDur
        val aStart = if (hasAudio) aFirstC - p0 else 0L
        val aEditDur = if (hasAudio) ms(aMediaDur, als) else 0L
        val aTrackDur = if (hasAudio) ms(aStart, cs) + aEditDur else 0L
        val movieDur = maxOf(vTrackDur, aTrackDur)
        val created = nowMs() / 1000 + 2082844800L
        val aId = if (hasVideo) 2 else 1

        m.box("moov") {
            m.fullBox("mvhd", 0, 0) {
                m.u32(created); m.u32(created); m.u32(1000); m.u32(movieDur)
                m.u32(0x00010000); m.u16(0x0100); m.zeros(10); matrix(m); m.zeros(24); m.u32(if (hasAudio) aId + 1 else 2)
            }
            if (hasVideo) m.box("trak") {
                m.fullBox("tkhd", 0, 7) {
                    m.u32(created); m.u32(created); m.u32(1); m.u32(0); m.u32(vTrackDur)
                    m.zeros(8); m.u16(0); m.u16(0); m.u16(0); m.u16(0)
                    vRaw?.matrix?.let { m.put(it) } ?: matrix(m)
                    m.u32(vRaw?.width ?: (width.toLong() shl 16)); m.u32(vRaw?.height ?: (height.toLong() shl 16))
                }
                edits(m, vStart, vMinCt, vEditDur, cs)
                m.box("mdia") {
                    mdhd(m, created, vs, vMediaDur, vRaw?.lang ?: RawTrack.LANG_UND)
                    handler(m, "vide", "VideoHandler")
                    m.box("minf") {
                        m.fullBox("vmhd", 0, 1) { m.zeros(8) }
                        dinf(m)
                        m.box("stbl") { videoTables(m) }
                    }
                }
            }
            if (hasAudio) m.box("trak") {
                m.fullBox("tkhd", 0, 7) {
                    m.u32(created); m.u32(created); m.u32(aId); m.u32(0); m.u32(aTrackDur)
                    m.zeros(8); m.u16(0); m.u16(0); m.u16(0x0100); m.u16(0); matrix(m); m.u32(0); m.u32(0)
                }
                edits(m, aStart, 0L, aEditDur, cs)
                m.box("mdia") {
                    mdhd(m, created, als, aMediaDur, aRaw?.lang ?: RawTrack.LANG_UND)
                    handler(m, "soun", "SoundHandler")
                    m.box("minf") {
                        m.fullBox("smhd", 0, 0) { m.zeros(4) }
                        dinf(m)
                        m.box("stbl") { audioTables(m, aMediaDur) }
                    }
                }
            }
        }
        return m
    }

    /** The media header; a track whose length does not fit 32 bits (a 10 MHz clock runs over after 7 minutes) gets the 64-bit form. */
    private fun mdhd(m: Bytes, created: Long, scale: Long, dur: Long, lang: Int) {
        if (dur <= 0xFFFFFFFFL) m.fullBox("mdhd", 0, 0) { m.u32(created); m.u32(created); m.u32(scale); m.u32(dur); m.u16(lang); m.u16(0) }
        else m.fullBox("mdhd", 1, 0) { m.u64(created); m.u64(created); m.u32(scale); m.u64(dur); m.u16(lang); m.u16(0) }
    }

    private fun matrix(m: Bytes) { m.u32(0x00010000); m.u32(0); m.u32(0); m.u32(0); m.u32(0x00010000); m.u32(0); m.u32(0); m.u32(0); m.u32(0x40000000) }

    /**
     * `edts`/`elst` in the form ffmpeg writes: an empty edit of [lead] ticks ([scale] per second) while the track is silent / still (it starts after the earliest sample of the file), then the media from
     * [mediaTime] (the composition time of the first picture shown: the B-frame delay) for [mainMs] milliseconds. Omitted when both are zero.
     */
    private fun edits(m: Bytes, lead: Long, mediaTime: Long, mainMs: Long, scale: Long) {
        val leadMs = ms(lead, scale)
        if (leadMs == 0L && mediaTime == 0L) return
        m.box("edts") {
            m.fullBox("elst", 0, 0) {
                m.u32(if (leadMs > 0) 2 else 1)
                if (leadMs > 0) { m.u32(leadMs); m.u32(-1); m.u16(1); m.u16(0) }
                m.u32(mainMs); m.u32(mediaTime); m.u16(1); m.u16(0)
            }
        }
    }

    private fun handler(m: Bytes, type: String, name: String) {
        m.fullBox("hdlr", 0, 0) { m.u32(0); m.str(type); m.zeros(12); m.str(name); m.u8(0) }
    }

    private fun dinf(m: Bytes) {
        m.box("dinf") { m.fullBox("dref", 0, 0) { m.u32(1); m.fullBox("url ", 0, 1) {} } }
    }

    private fun videoTables(m: Bytes) {
        val raw = vRaw
        if (raw != null) m.fullBox("stsd", 0, 0) { m.u32(1); m.put(raw.entry) }
        else m.fullBox("stsd", 0, 0) {
            m.u32(1)
            m.box(if (hevc) "hvc1" else "avc1") {
                m.zeros(6); m.u16(1); m.zeros(16); m.u16(width); m.u16(height); m.u32(0x00480000); m.u32(0x00480000); m.u32(0); m.u16(1); m.zeros(32); m.u16(0x0018); m.u16(0xFFFF)
                m.box(if (hevc) "hvcC" else "avcC") { m.put(avcC!!) }
            }
        }
        // decoding times, run-length coded
        val lastDur = lastVideoDuration().toLong()
        runs(m, "stts", videoCount) { i -> if (i < videoCount - 1) vDts[i + 1] - vDts[i] else lastDur }
        // composition offsets (omitted when every picture is shown at its decode time)
        var any = false; var neg = false
        for (i in 0 until videoCount) { if (vCts[i] != 0) any = true; if (vCts[i] < 0) neg = true }
        if (any) runs(m, "ctts", videoCount, version = if (neg) 1 else 0) { i -> vCts[i].toLong() }
        // sync samples (omitted when all are)
        val syncs = vSync.cardinality()
        if (syncs in 1 until videoCount) m.fullBox("stss", 0, 0) { m.u32(syncs); var i = vSync.nextSetBit(0); while (i >= 0) { m.u32(i + 1); i = vSync.nextSetBit(i + 1) } }
        chunkTables(m, 0)
        m.fullBox("stsz", 0, 0) { m.u32(0); m.u32(videoCount); for (i in 0 until videoCount) m.u32(vSize[i]) }
    }

    private fun audioTables(m: Bytes, mediaDur: Long) {
        val raw = aRaw
        if (raw != null) m.fullBox("stsd", 0, 0) { m.u32(1); m.put(raw.entry) }
        else m.fullBox("stsd", 0, 0) {
            m.u32(1)
            val entry = when (aKind) { KIND_AC3 -> "ac-3"; KIND_EAC3 -> "ec-3"; else -> "mp4a" }
            m.box(entry) {
                m.zeros(6); m.u16(1); m.zeros(8); m.u16(channels); m.u16(16); m.u16(0); m.u16(0); m.u32(sampleRate.toLong() shl 16)
                val cfg = asc!!
                when (aKind) {
                    KIND_AC3 -> m.box("dac3") { m.put(cfg) }
                    KIND_EAC3 -> m.box("dec3") { m.put(cfg) }
                    else -> m.fullBox("esds", 0, 0) {
                        var bytes = 0L; for (i in 0 until audioCount) bytes += aSize[i]
                        val bitrate = if (mediaDur > 0) (bytes * 8L * sampleRate / mediaDur) else 0L
                        if (aKind == KIND_MP3) {                                      // no DecoderSpecificInfo: the object type (0x6B MPEG-1 audio, 0x69 MPEG-2) says everything
                            m.u8(0x03); m.u8(3 + 2 + 13 + 3); m.u16(2); m.u8(0)
                            m.u8(0x04); m.u8(13); m.u8(cfg[0].toInt()); m.u8(0x15); m.u8(0); m.u16(0); m.u32(bitrate); m.u32(bitrate)
                        } else {
                            m.u8(0x03); m.u8(3 + 2 + (13 + 2 + cfg.size) + 3); m.u16(2); m.u8(0)
                            m.u8(0x04); m.u8(13 + 2 + cfg.size); m.u8(0x40); m.u8(0x15); m.u8(0); m.u16(0); m.u32(bitrate); m.u32(bitrate)
                            m.u8(0x05); m.u8(cfg.size); m.put(cfg)
                        }
                        m.u8(0x06); m.u8(1); m.u8(2)
                    }
                }
            }
        }
        runs(m, "stts", audioCount) { i -> aDur[i].toLong() }
        chunkTables(m, 1)
        m.fullBox("stsz", 0, 0) { m.u32(0); m.u32(audioCount); for (i in 0 until audioCount) m.u32(aSize[i]) }
    }

    /** A run-length coded table of (count, value) pairs: `stts` and `ctts`. */
    private inline fun runs(m: Bytes, type: String, n: Int, version: Int = 0, value: (Int) -> Long) {
        var entries = 0
        var i = 0
        while (i < n) { val v = value(i); var j = i + 1; while (j < n && value(j) == v) j++; entries++; i = j }
        m.fullBox(type, version, 0) {
            m.u32(entries)
            i = 0
            while (i < n) { val v = value(i); var j = i + 1; while (j < n && value(j) == v) j++; m.u32(j - i); m.u32(v.toInt()); i = j }
        }
    }

    /** `stsc` (samples per chunk) and `stco` / `co64` (where each chunk starts) of one track. */
    private fun chunkTables(m: Bytes, track: Int) {
        var chunks = 0; var maxOff = 0L
        for (c in 0 until cCount) if (cTrack[c].toInt() == track) { chunks++; if (cOff[c] > maxOff) maxOff = cOff[c] }
        var entries = 0; var last = -1; var idx = 0
        for (c in 0 until cCount) if (cTrack[c].toInt() == track) { idx++; if (cSamples[c] != last) { entries++; last = cSamples[c] } }
        m.fullBox("stsc", 0, 0) {
            m.u32(entries); last = -1; idx = 0
            for (c in 0 until cCount) if (cTrack[c].toInt() == track) { idx++; if (cSamples[c] != last) { m.u32(idx); m.u32(cSamples[c]); m.u32(1); last = cSamples[c] } }
        }
        if (maxOff <= 0xFFFFFFFFL) m.fullBox("stco", 0, 0) { m.u32(chunks); for (c in 0 until cCount) if (cTrack[c].toInt() == track) m.u32(cOff[c]) }
        else m.fullBox("co64", 0, 0) { m.u32(chunks); for (c in 0 until cCount) if (cTrack[c].toInt() == track) m.u64(cOff[c]) }
    }

    companion object {
        /** `ftyp` (32 bytes) + `wide` (8) + the `mdat` header (8): the samples start here. */
        const val HEADER_END = 48L
        const val AAC_FRAME = 1024
        const val KIND_AAC = 0
        const val KIND_AC3 = 1
        const val KIND_EAC3 = 2
        const val KIND_MP3 = 3
        private val NOTHING = ByteArray(0)
        private const val E_V = 1
        private const val E_A = 2
        private const val E_CLOSE = 3
        private const val E_ROLLBACK = 4
        private const val E_CFGV = 5
        private const val E_CFGA = 6
        private const val E_CFGV2 = 7                 // picture config with its codec (H.265): older journals only know E_CFGV
        private const val E_CFGA2 = 8                 // sound config with its kind and frame length (AC-3, E-AC-3, MP3)
        private const val E_RAWV = 9                  // VDL1: a [RawTrack] picture / sound, and sound frames with their own lengths
        private const val E_RAWA = 10
        private const val E_AT = 11

        /** [t] ticks of a clock with [from] ticks per second, in ticks of one with [to]: `t * to / from`, whole seconds kept apart so that no clock overflows. */
        internal fun rescale(t: Long, from: Long, to: Long): Long = if (from == to || from <= 0) t else t / from * to + t % from * to / from
    }
}
