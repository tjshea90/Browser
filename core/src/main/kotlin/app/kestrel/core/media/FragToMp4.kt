package app.kestrel.core.media

/** What came out of a writer: the file's length and one sentence for the row when something is missing. */
class MuxResult(val length: Long, val warning: String?)

/**
 * A writer that makes ONE plain MP4 out of the parts of a stream while they are downloaded: [TsToMp4] for transport streams, [FragToMp4] for fragmented MP4. The caller gives it the parts in order ([beginSegment], [feed],
 * [endSegment]), calls [checkpoint] now and then between two parts and [finish] at the end; after a kill [recover] names the part to go on with.
 */
interface StreamMux {
    /** Bytes written to the output so far (the `moov` follows at [finish]). */
    val position: Long
    /** True while the rest of a run is being left out (its format is not the main one): the caller need not fetch what remains of it. */
    val leavingRunOut: Boolean
    /** Sound frames in the file so far (0 at the end = the file is silent). */
    val soundFrames: Int
    val pictures: Int
    /** The sound track's sample entry ("mp4a", "ac-3", "ec-3", "Opus" ...), "" without one. */
    val soundCodec: String
    /** Why nothing could be made of the sound the stream keeps in a playlist of its own ([SideSource]), or null. */
    val sideProblem: String? get() = null
    /** All of that sound was read and laid into the file (asked after [finish]). */
    val sideComplete: Boolean get() = false
    /** How many bytes of the output are that sound (they were counted when it was downloaded). */
    val sideBytes: Long get() = 0L
    fun startFresh()
    fun recover(): Int?
    /** The stream's initialization section (EXT-X-MAP) that applies from here on; only fragmented MP4 has one. */
    fun initSection(b: ByteArray) {}
    fun beginSegment(index: Int, discontinuity: Boolean, runMs: Long)
    fun feed(b: ByteArray, off: Int, len: Int)
    fun endSegment()
    fun checkpoint(next: Int)
    fun finish(): MuxResult
}

/**
 * Makes a plain MP4 (one `moov` with a complete index: it shows its length, seeks everywhere and opens in every player) out of a FRAGMENTED one while it is downloaded (VDL1, 2026-12-26). The parts used to be joined as they
 * came, and such a file has no length and no index: players showed 0:00 and could not seek.
 *
 * Nothing is decoded and nothing is gathered in memory but the sample tables: the media bytes go from the part to the file in the pieces they are read in. The tracks are taken over as the stream describes them, so any codec
 * an MP4 can hold is fine (H.264, H.265, AV1, VP9; AAC, AC-3, E-AC-3, Opus, FLAC). Time stamps are put on one timeline, runs after #EXT-X-DISCONTINUITY one after the other, and a run of another format is left out (or, when
 * it is the longer one, replaces what came before it), exactly like [TsToMp4]. [side] is the sound of a picture whose sound lives in a playlist of its own.
 */
class FragToMp4(
    out: MuxOut,
    private val journal: MuxJournal,
    /** Makes everything written to the output durable; called before each journal block, so the journal never claims more than the file holds. */
    private val syncOut: () -> Unit,
    /** The whole playlist's playing time (for the "part of the stream could be saved" warning); 0 = unknown. */
    private val totalMs: Long,
    nowMs: () -> Long = { System.currentTimeMillis() },
    side: SideSource? = null,
    /** How many runs (separated by #EXT-X-DISCONTINUITY) the playlist has; only needed with [side]. */
    pictureRuns: Int = 1,
    /** The stream is a finished file and stays where it is: only its samples' places are noted ([Mp4Repair]). */
    private val indexOnly: Boolean = false,
) : StreamMux, Fmp4Demux.Out {
    private val mux = Mp4Mux(out, nowMs)
    private val sound = side?.let { SideTrack(mux, it, pictureRuns) }
    private val demux = Fmp4Demux(this, indexOnly)

    override val leavingRunOut: Boolean get() = skipping
    override val position: Long get() = mux.pos
    override val soundFrames: Int get() = mux.audioCount
    override val pictures: Int get() = mux.videoCount
    override val soundCodec: String get() = mux.soundCodec
    override val sideProblem: String? get() = sound?.problem
    override val sideComplete: Boolean get() = sound?.complete ?: false
    override val sideBytes: Long get() = sound?.bytes ?: 0L

    // ---- state of the whole stream (saved in every journal block)
    private var mainKey: String? = null
    private var keptMs = 0L
    private var droppedRuns = 0
    private var droppedMs = 0L
    private var skipping = false                      // the rest of a left-out run
    private var hasVideo = false                      // the main format has a picture track

    // ---- state of the current run
    private var recovered = false
    /** After a kill: the length of a run none of whose parts could be read so far (it is still to be judged). */
    private var openMs = 0L
    private var curRunMs = 0L
    private var resolved = false                      // format compared with the main one
    private var videoStarted = false
    /** Where media time 0 of this run lands on the file's timeline ([Mp4Mux.videoScale] ticks; the sound's when there is no picture). Saved, so a resume carries on seamlessly. */
    private var deltaValid = false
    private var delta = 0L
    private var runStart = 0L
    /** When the first picture of this run is shown: sound that is over by then is not wanted. */
    private var firstShown = NONE
    private var newPart = false
    /** How long the stretch lasts that begins with this part's init section (0 = none begins). */
    private var partMs = 0L
    /** Bytes of media that got a place in the index ([indexOnly]). */
    internal var indexed = 0L
        private set
    /** The format of the current run ([keyOf] its init section). */
    private var runKey: String? = null
    /** Which tracks this run has shown so far, and what is added to its sound's times when the sound's clock restarts by itself (saved with the rest). */
    private var vSeen = false
    private var aSeen = false
    private var aFix = 0L
    private var restoring = false
    /** The `moov` that is in the journal. */
    private var savedMoov: ByteArray? = null
    /** When the last picture is over, by the length its own fragment gives it (a slide may be shown for minutes). */
    private var vEnd = 0L

    // sound frames whose bytes are written but which are not in the tables yet (one entry for many frames)
    private var aN = 0; private var aTotal = 0; private var aPos = 0L; private var aStart = 0L; private var aEnd = 0L
    private var aSizes = IntArray(256); private var aDurs = IntArray(256)

    // ================================================================================================ lifecycle

    override fun startFresh() { journal.reset(); mux.start() }

    override fun recover(): Int? {
        val blocks = journal.recover()
        if (blocks.isEmpty()) return null
        return try {
            var last: ByteArray? = null; var moov: ByteArray? = null
            for (blk in blocks) {
                val r = Reader(blk)
                val n = r.varint().toInt()
                mux.replay(r.bytes(n))
                val ml = r.varint().toInt(); if (ml > 0) moov = r.bytes(ml)
                last = blk.copyOfRange(r.pos, blk.size)
            }
            val next = readState(Reader(last!!), moov)
            savedMoov = demux.init?.moov
            recovered = true
            next
        } catch (e: RuntimeException) { null }
    }

    override fun initSection(b: ByteArray) { demux.feed(b, 0, b.size); demux.endSegment() }

    override fun beginSegment(index: Int, discontinuity: Boolean, runMs: Long) {
        val resume = recovered && !discontinuity && index != 0
        if (index == 0 || discontinuity || recovered) {
            startRun(if (resume) openMs else runMs, resume)
            if (!resume) sound?.runBegins()
            recovered = false
            partMs = 0
        } else partMs = runMs                                                      // another init section follows, without a discontinuity tag
        newPart = true
    }

    override fun feed(b: ByteArray, off: Int, len: Int) = demux.feed(b, off, len)

    override fun endSegment() { demux.endSegment(); flushSound(); mux.forgetPut() }

    override fun checkpoint(next: Int) {
        syncOut()
        val ev = mux.drainJournal()
        val blk = Bytes(ev.size + 256)
        blk.varint(ev.size.toLong()); blk.put(ev)
        val m = demux.init?.moov?.takeIf { it !== savedMoov }                       // once, not in every block: it may hold a cover picture. (A stream that names no init section keeps its `moov` in its first part, which is gone after a kill)
        blk.varint(m?.size?.toLong() ?: 0L); if (m != null) blk.put(m)
        writeState(blk, next)
        journal.append(blk.a.copyOf(blk.n))
        if (m != null) savedMoov = m
    }

    override fun finish(): MuxResult {
        if (mux.videoCount > 0) sound?.pump(0L, all = true)
        if (mux.videoCount == 0 && (hasVideo || mux.audioCount == 0)) throw MuxException("nothing playable could be read from the stream")
        if (mux.videoCount > 0) mux.lastLength = vEnd - mux.lastVideoDts
        val total = mux.finish()                                                  // (the journal stays: a kill before the finished row is saved goes on from it)
        val warn = when {
            droppedRuns > 0 -> "$droppedRuns part${if (droppedRuns > 1) "s" else ""} of the stream (about ${(droppedMs + 500) / 1000} s) use a different picture or sound format and were left out."
            totalMs > 0 && keptMs * 2 < totalMs -> "Only part of the stream could be saved."
            else -> sound?.warning()
        }
        return MuxResult(total, warn)
    }

    private fun writeState(b: Bytes, next: Int) {
        b.varint(next.toLong())
        val k = mainKey?.toByteArray(Charsets.UTF_8)
        b.varint(if (k == null) 0L else k.size + 1L); if (k != null) b.put(k)
        b.varint(keptMs); b.varint(droppedRuns.toLong()); b.varint(droppedMs)
        b.u8((if (skipping) 1 else 0) or (if (deltaValid) 2 else 0) or (if (hasVideo) 4 else 0) or (if (videoStarted) 8 else 0))
        b.zigzag(delta); b.zigzag(aFix); b.zigzag(vEnd); b.varint(if (resolved || skipping) 0L else curRunMs); b.zigzag(demux.nextVideo); b.zigzag(demux.nextAudio)
        sound?.write(b)
    }

    private fun readState(r: Reader, moov: ByteArray?): Int {
        val next = r.varint().toInt()
        val kl = r.varint().toInt()
        mainKey = if (kl == 0) null else String(r.bytes(kl - 1), Charsets.UTF_8)
        keptMs = r.varint(); droppedRuns = r.varint().toInt(); droppedMs = r.varint()
        val f = r.u8()
        skipping = f and 1 != 0; deltaValid = f and 2 != 0; hasVideo = f and 4 != 0; videoStarted = f and 8 != 0
        delta = r.zigzag(); aFix = r.zigzag(); vEnd = r.zigzag(); openMs = r.varint(); val nv = r.zigzag(); val na = r.zigzag()
        restoring = true
        try { if (moov != null) demux.restoreInit(moov) } finally { restoring = false }
        runKey = demux.init?.let { key(it) }
        demux.nextVideo = nv; demux.nextAudio = na
        sound?.read(r)
        return next
    }

    // ================================================================================================ runs

    private fun startRun(runMs: Long, resumed: Boolean) {
        flushSound()
        curRunMs = runMs
        resolved = false
        firstShown = if (resumed && videoStarted) ANY else NONE
        vSeen = resumed && mux.videoCount > 0; aSeen = resumed && mux.audioCount > 0
        if (!resumed) { skipping = false; deltaValid = false; videoStarted = false; aFix = 0; demux.nextVideo = 0; demux.nextAudio = 0; mux.closeChunk() }
    }

    override fun init(i: Fmp4Demux.Init) {
        if (restoring) return
        // the same tracks again (some servers put them into every part): nothing changes. Other ones in the middle of a run: a splice nobody tagged, judged as a run of its own
        val k = key(i)
        val changed = runKey != null && k != runKey
        runKey = k
        val ms = partMs; partMs = 0
        if (changed && (resolved || skipping)) startRun(ms, resumed = false)
        else if (skipping) droppedMs += ms else if (resolved) keptMs += ms          // the same format goes on
    }

    /** Compares this run's format with the main one and either lets its samples through, drops the run, or (a longer different run) replaces everything kept so far. */
    private fun resolve() {
        val i = demux.init ?: return
        resolved = true
        val key = key(i).let { if (sound == null && it == "$mainKey|-") mainKey!! else it }              // (begun with separate sound whose job is gone now: the same picture)
        val supported = !i.drm && (i.video != null || i.audio != null && sound == null)
        val first = mainKey == null
        if (!first && key == mainKey) { if (!deltaValid) runStart = mux.endTick; keptMs += curRunMs; return }
        val replace = !first && supported && curRunMs > keptMs
        if (!supported || (!first && !replace)) { skipping = true; droppedRuns++; droppedMs += curRunMs; return }
        if (replace) { mux.rollback(INIT); sound?.startOver(); droppedRuns++; droppedMs += keptMs; keptMs = 0; deltaValid = false; vEnd = 0 }
        i.video?.let { mux.setVideoRaw(it.raw) }
        if (sound == null) i.audio?.let { mux.setAudioRaw(it.raw) }
        hasVideo = i.video != null
        mainKey = key
        runStart = 0
        keptMs += curRunMs
    }

    private fun key(i: Fmp4Demux.Init): String = if (sound == null) keyOf(i) else i.video?.let { entryKey(it.raw) } ?: "-"

    /** A picture (sound) time of this run in ticks of the file's own picture (sound) clock. A run may count in another clock than the first one did. */
    private fun vt(t: Long): Long { val v = demux.init!!.video!!; return Mp4Mux.rescale(t, v.raw.scale, mux.videoScale) }
    private fun at(t: Long): Long { val a = demux.init!!.audio!!; return Mp4Mux.rescale(t, a.raw.scale, mux.audioScale) }
    private val mainScale: Long get() = if (hasVideo) mux.videoScale else mux.audioScale
    private fun soundToMain(t: Long): Long = Mp4Mux.rescale(t, mux.audioScale, mainScale)
    private fun mainToSound(t: Long): Long = round(t, mainScale, mux.audioScale)

    // ================================================================================================ samples

    override fun fragment(f: Fmp4Demux.Frag) {
        flushSound()
        val i = demux.init!!
        if (!resolved && !skipping) {
            resolve()
            if (skipping && sound != null) sound.leftOut((f.from until f.n).firstOrNull { !f.audio[it] }?.let { Mp4Mux.rescale(f.dts[it] + f.cts[it] + i.video!!.shift, i.video.raw.scale, mux.videoScale) } ?: 0L)
        }
        if (skipping || !resolved) { for (k in f.from until f.n) f.drop[k] = true; return }
        if (sound != null) { for (k in f.from until f.n) if (f.audio[k]) f.drop[k] = true; if ((f.from until f.n).none { !f.audio[it] }) return }
        var v0 = -1; var a0 = -1; var syncs = 0; var pics = 0
        for (k in f.from until f.n) if (f.audio[k]) { if (a0 < 0 && !f.drop[k]) a0 = k } else { if (v0 < 0) v0 = k; pics++; if (f.sync[k]) syncs++ }
        // which pictures one can seek to: a packager that marks all or none of them says nothing, and then a fragment starts with one
        if (v0 >= 0 && ((syncs == pics && pics >= ALL_SYNC_MIN) || (syncs == 0 && !videoStarted))) for (k in f.from until f.n) if (!f.audio[k]) f.sync[k] = k == v0
        // leading pictures that need one the stream does not have are of no use
        if (v0 >= 0 && !videoStarted) {
            videoStarted = true
            while (v0 < f.n && (f.audio[v0] || !f.sync[v0])) { if (!f.audio[v0]) f.drop[v0] = true; v0++ }
        }
        val vShift = i.video?.shift ?: 0L; val aShift = i.audio?.shift ?: 0L
        // where on the file's timeline: the run's first sample goes to the end of what is there; a clock that jumps (no tag in the playlist) is a new run too
        val tv = if (v0 >= 0) vt(f.dts[v0] + vShift) else 0L
        val ta = if (a0 >= 0) at(f.dts[a0] + aShift) else 0L
        val lead = if (v0 >= 0) tv else soundToMain(ta)
        val back = if (newPart) mainScale / 4 else mainScale
        newPart = false
        var place = !deltaValid
        if (!deltaValid) { delta = runStart - lead; deltaValid = true; aFix = 0 }
        else {
            val end = mux.endTick
            val own = if (v0 >= 0) (if (vSeen) mux.lastVideoDts else NONE) else if (aSeen) soundToMain(mux.audioEndTick) else NONE
            val t = lead + delta + (if (v0 >= 0) 0L else soundToMain(aFix))
            if (t > maxOf(end, vEnd) + JUMP_S * mainScale || t < (if (own != NONE) own - back else end - JUMP_S * mainScale)) { delta = end - lead; aFix = 0 }
        }
        if (v0 >= 0) {
            vSeen = true
            val shown = tv + vt(f.cts[v0].toLong())
            if (firstShown == NONE) firstShown = shown + delta
            if (place) sound?.placed(shown, shown + delta)
        }
        if (a0 >= 0) {
            // the sound's clock restarts and the picture's does not: the sound goes on where it was
            if (v0 >= 0 && aSeen) {
                val t = ta + mainToSound(delta) + aFix; val ref = mux.audioEndTick
                if (t < ref - mainToSound(back) || soundToMain(t) > tv + delta + JUMP_S * mainScale) aFix += ref - t
            }
            aSeen = true
        }
        val aDelta = mainToSound(delta) + aFix
        for (k in f.from until f.n) {
            if (f.audio[k]) { if (a0 >= 0) f.dts[k] = at(f.dts[k] + aShift) + aDelta; if (i.audio!!.raw.scale != mux.audioScale) f.dur[k] = maxOf(1L, at(f.dur[k].toLong())).toInt() }
            else { f.dts[k] = vt(f.dts[k] + vShift) + delta; if (i.video!!.raw.scale != mux.videoScale) { f.cts[k] = vt(f.cts[k].toLong()).toInt(); f.dur[k] = vt(f.dur[k].toLong()).toInt() } }
        }
    }

    override fun begin(f: Fmp4Demux.Frag, i: Int) {
        if (f.drop[i]) return
        if (!f.audio[i]) {
            flushSound()
            if (sound != null && mux.videoCount > 0) {                              // every few seconds of picture: the separate sound up to here
                val step = SIDE_S * mux.videoScale; val t = f.dts[i]
                if (Math.floorDiv(t, step) != Math.floorDiv(mux.lastVideoDts, step)) { demux.flush(); sound.pump(t, all = false) }
            }
            return
        }
        // a sound frame that is over before the first picture is shown, or that repeats what the file already has, is not wanted
        val end = if (aN > 0) aEnd else if (mux.audioCount > 0) mux.audioEndTick else NONE
        val t = f.dts[i]
        if (firstShown != NONE && soundToMain(t + f.dur[i]) <= firstShown || end != NONE && t + f.dur[i] / 2 < end) { f.drop[i] = true; flushSound() }
    }

    override fun bytes(b: ByteArray, off: Int, len: Int) { if (!indexOnly) mux.put(b, off, len) }

    override fun cut() { flushSound(); mux.forgetPut() }

    override fun end(f: Fmp4Demux.Frag, i: Int) {
        if (!f.audio[i]) {
            var d = f.dts[i]; val shown = d + f.cts[i]
            if (mux.videoCount > 0 && d <= mux.lastVideoDts) d = mux.lastVideoDts + 1
            if (indexOnly) { mux.indexAt(f.off[i]); indexed += f.size[i] }
            mux.videoDone(f.size[i], d, (shown - d).coerceIn(Int.MIN_VALUE.toLong(), Int.MAX_VALUE.toLong()).toInt(), f.sync[i])
            vEnd = f.dts[i] + f.dur[i]
            return
        }
        val t = f.dts[i]
        if (aN > 0 && Math.abs(t - aEnd) > mux.audioScale / 100) flushSound()       // a gap: a new entry
        if (indexOnly && aN > 0 && f.off[i] != aPos + aTotal) flushSound()
        if (aN == 0) { aStart = t; aEnd = t; aPos = f.off[i] }
        if (aN == aSizes.size) { aSizes = aSizes.copyOf(aN * 2); aDurs = aDurs.copyOf(aN * 2) }
        aSizes[aN] = f.size[i]; aDurs[aN] = f.dur[i]; aN++; aTotal += f.size[i]; aEnd += f.dur[i]
        if (aN >= MAX_BATCH) flushSound()
    }

    private fun flushSound() {
        if (aN == 0) return
        val n = aN; val t = aTotal
        aN = 0; aTotal = 0
        if (indexOnly) { mux.indexAt(aPos); indexed += t }
        mux.audioDone(aSizes, aDurs, n, t, aStart)
    }

    // ---- [Mp4Repair]: the whole file is one part, its media is never read

    internal val mediaLeft: Long get() = demux.mediaLeft
    internal fun pass(n: Long) = demux.pass(n)
    internal val init: Fmp4Demux.Init? get() = demux.init
    /** The new `moov`; null = nothing playable was found. [mux]'s journal is not used here and would only take memory. */
    internal fun index(): Bytes? { demux.endSegment(); flushSound(); forgetJournal(); return if (mux.videoCount == 0 && (hasVideo || mux.audioCount == 0)) null else mux.moov() }
    internal fun forgetJournal() { mux.drainJournal() }

    companion object {
        private val INIT = Mp4Mux.Mark(Mp4Mux.HEADER_END, 0, 0, 0, 0L)
        private const val NONE = Long.MIN_VALUE
        private const val ANY = Long.MIN_VALUE + 1        // no limit
        private const val JUMP_S = 10L
        private const val SIDE_S = 2L
        private const val MAX_BATCH = 4096
        private const val ALL_SYNC_MIN = 8

        /** [Mp4Mux.rescale], to the nearest tick. */
        internal fun round(t: Long, from: Long, to: Long): Long {
            if (from == to || from <= 0) return t
            val r = t % from * to
            return t / from * to + (r + (if (r >= 0) from / 2 else -(from / 2))) / from
        }

        /** What makes two runs the same format: both tracks' sample entries without the parts that only describe bit rates. */
        internal fun keyOf(i: Fmp4Demux.Init): String = (i.video?.let { entryKey(it.raw) } ?: "-") + "|" + (i.audio?.let { entryKey(it.raw) } ?: "-")

        internal fun entryKey(t: RawTrack): String {
            val b = t.entry
            val type = Fmp4Demux.name(b, 4)
            val s = StringBuilder(type)
            // the fixed part of a sample entry: 8 (box) + 8 (reserved, data reference), then 70 bytes for a picture or 20 / 36 / 56 for sound; the boxes follow
            val picture = t.width != 0L || type in PICTURES
            var p = if (picture) 86 else 36 + (if (b.size >= 18) when (Fmp4Demux.u16(b, 16)) { 1 -> 16; 2 -> 36; else -> 0 } else 0)
            if (p > b.size) return s.append(hex(b, 8, b.size)).toString()
            if (picture) s.append(hex(b, 32, 36)) else s.append(hex(b, 24, 26)).append(hex(b, 32, 34))        // width and height; channels and rate
            while (p + 8 <= b.size) {
                val n = Fmp4Demux.u32(b, p)
                if (n < 8 || n > b.size - p) break
                val bt = Fmp4Demux.name(b, p + 4)
                when (bt) {
                    "btrt", "pasp", "colr", "fiel", "clap" -> {}
                    "esds" -> s.append(bt).append(esds(b, p + 12, p + n.toInt()))
                    else -> s.append(bt).append(hex(b, p + 8, p + n.toInt()))
                }
                p += n.toInt()
            }
            return s.toString()
        }

        /** The object type and the decoder's own configuration out of an `esds` body (its bit rates differ from part to part). */
        private fun esds(b: ByteArray, from: Int, to: Int): String {
            var p = from
            val s = StringBuilder()
            while (p + 2 <= to) {
                val tag = b[p++].toInt() and 0xFF
                var len = 0
                for (k in 0 until 4) { if (p >= to) return s.toString(); val x = b[p++].toInt() and 0xFF; len = (len shl 7) or (x and 0x7F); if (x and 0x80 == 0) break }
                when (tag) {
                    3 -> { if (p + 3 > to) return s.toString(); val f = b[p + 2].toInt(); p += 3; if (f and 0x80 != 0) p += 2; if (f and 0x40 != 0 && p < to) p += 1 + (b[p].toInt() and 0xFF); if (f and 0x20 != 0) p += 2 }
                    4 -> { if (p + 13 > to) return s.toString(); s.append(hex(b, p, p + 1)); p += 13 }
                    5 -> { s.append(hex(b, p, minOf(to, p + len))); return s.toString() }
                    else -> p += len
                }
            }
            return s.toString()
        }

        private val PICTURES = setOf("avc1", "avc3", "hvc1", "hev1", "vp08", "vp09", "av01", "dvh1", "dvhe", "encv")
        private fun hex(b: ByteArray, from: Int, to: Int): String { val s = StringBuilder(maxOf(0, to - from) * 2); for (k in from until to) { val x = b[k].toInt(); s.append(Character.forDigit((x shr 4) and 15, 16)).append(Character.forDigit(x and 15, 16)) }; return s.toString() }

        /** Looks at the start of a stream (its init section, or its first part) and says what stands against a plain MP4: null = nothing. */
        fun probe(b: ByteArray, off: Int, len: Int): Probe {
            if (!Fmp4Demux.looksLike(b.copyOfRange(off, off + minOf(len, 16)), minOf(len, 16))) return Probe(null, "the first part of the stream is not an MP4")
            val d = Fmp4Demux(object : Fmp4Demux.Out {
                override fun init(i: Fmp4Demux.Init) { throw Enough() }                 // the first `moov` says it all: no sample table is gone through for a look
                override fun fragment(f: Fmp4Demux.Frag) {}
                override fun begin(f: Fmp4Demux.Frag, i: Int) {}
                override fun bytes(b: ByteArray, off: Int, len: Int) {}
                override fun end(f: Fmp4Demux.Frag, i: Int) {}
            })
            try { d.feed(b, off, len) } catch (e: Enough) { /* found */ } catch (e: RuntimeException) { return Probe(null, "the first part of the stream could not be read") }
            val i = d.init ?: return Probe(null, "the first part of the stream does not describe its tracks")
            return Probe(i, when {
                i.drm -> "the stream is copy-protected"
                i.video == null && i.audio == null -> "the stream has neither a picture nor sound"
                !i.fragmented -> "the stream is not made of parts"
                else -> null
            })
        }
    }

    class Probe(val init: Fmp4Demux.Init?, val problem: String?)
    private class Enough : RuntimeException(null, null, false, false)
}
