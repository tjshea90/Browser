package app.kestrel.core.media

/** Where a picture's separate sound comes from: the file that its own, hidden download is still writing (the parts joined as they came). */
interface SideSource {
    /** A new value means that the file was started over: it is read again from its beginning. */
    val epoch: Any?
    /** Bytes that are in the file for good. */
    val length: Long
    /** How many runs (separated by #EXT-X-DISCONTINUITY) the whole sound has; -1 = not known (yet). */
    val runs: Int
    /** The offsets at which a run after a discontinuity begins, ascending (those written so far). */
    fun breaks(): LongArray
    /** Reads up to [len] bytes at [pos]; 0 or less = nothing could be read. */
    fun read(pos: Long, b: ByteArray, off: Int, len: Int): Int
}

/**
 * The sound of a picture whose stream keeps it apart (an HLS audio group, any DASH stream), laid into the picture's MP4 WHILE both are downloaded (VDL1, 2026-12-26). It used to be merged at the end by Android's own muxer, which
 * takes only AAC, needs room for the whole film once more, and when it refused left a silent video next to a sound file.
 *
 * The picture's writer ([FragToMp4], [TsToMp4]) tells it where every run of the picture lies on the file's timeline ([runBegins], [placed]) and calls [pump] every few seconds; it reads what the sound's download has written so
 * far, whatever that is (fragmented MP4 with any codec, a transport stream, or bare AAC / AC-3 / E-AC-3 / MP3 frames with Apple's time stamps), and gives [mux] the frames up to that point.
 *
 * Both streams of one video count time on one clock, so a frame goes where the picture of its time is; two clocks more than ten seconds apart have nothing to do with each other and are laid start on start. Run n of the sound belongs to
 * run n of the picture; when a run of the picture is left out (an advertisement of another format), its sound is too.
 */
internal class SideTrack(
    private val mux: Mp4Mux,
    private val src: SideSource,
    /** How many runs the picture has. */
    private val pictureRuns: Int,
) {
    /** Where one stretch of the picture lies: run [run], first shown at [shown] of its own clock, which is [at] on the file's timeline; [kept] = false: it is not in the file. All in ticks of the picture track. */
    private class Place(val run: Int, val shown: Long, val at: Long, val kept: Boolean)

    private val places = ArrayList<Place>()
    private var pRun = -1                              // the picture's current run

    // ---- saved with the picture's journal
    /** Frames taken out of the sound's file so far, used or not. */
    private var taken = 0L
    /** The format in the file ([key] of the run that set it). */
    private var cfgKey: String? = null
    /** What is added to the sound's times of run [shiftRun] (ticks of the sound track). */
    private var shiftRun = -1
    private var shift = 0L
    private var shiftPlace = -1L
    private var lostMs = 0L

    // ---- the sound's file as read so far (after a kill it is read again from its beginning, [taken] frames are passed over)
    private var epoch: Any? = null
    private var pos = 0L
    private var seen = 0L
    private var sRun = 0
    private var runHasFrames = false
    private var runDead = false                        // nothing can be made of this run: its bytes are passed over
    private var parser: Parser? = null
    private val buf = ByteArray(64 * 1024)
    private var runFirst = NONE
    private var runAt = 0L                             // where this run begins in the file

    // ---- frames read and not yet used: they all belong to one run
    private var qb = ByteArray(96 * 1024); private var qbn = 0
    private var qn = 0; private var qi = 0
    private var qOff = IntArray(256); private var qSize = IntArray(256); private var qDur = IntArray(256); private var qTime = LongArray(256)

    /** Every byte of the sound's file has been read, and something of it is in the picture's file. */
    val complete: Boolean get() {
        if (pos < src.length || mux.audioCount == 0) return false
        val laid = mux.audioEndTick * 1000 / mux.audioScale; val may = maxOf(3000L, laid / 50)                  // a few frames more or less at the borders are normal
        val over = laid - (mux.lastVideoDts + mux.videoDuration) * 1000 / mux.videoScale                        // sound that goes on long after the picture lies in the wrong place
        return lostMs + missedMs <= may && over <= may && passed <= src.length / 50
    }
    /** Sound that has no picture or that was taken for a repeat (ms, saved); bytes nothing could be made of. */
    private var missedMs = 0L
    private var passed = 0L
    private var againTicks = 0L
    private fun ms(from: Int, to: Int, scale: Long): Long { var d = 0L; for (i in from until to) d += qDur[i]; return d * 1000 / scale }
    /** Bytes of sound laid into the file. */
    var bytes = 0L
        private set

    private var trouble: String? = null
    /** Why nothing could be made of the sound ("DTS sound"), or null. */
    val problem: String? get() = if (seen == 0L) trouble else null
    /** One sentence for the row when some of the sound could not go into the file. */
    fun warning(): String? = if (lostMs > 1000) "About ${(lostMs + 500) / 1000} s of the sound are in another format and were left out." else null

    // ================================================================================================ what the picture says

    fun runBegins() { pRun++ }

    /** The picture of the current run that is shown at [shown] (its own clock) is at [at] on the file's timeline. */
    fun placed(shown: Long, at: Long) { places.add(Place(pRun, shown, at, true)) }
    /** The current run, from [shown] on, is not in the file. */
    fun leftOut(shown: Long) { places.add(Place(pRun, shown, 0L, false)) }
    /** Everything before the current run has just been taken out of the file again. */
    fun startOver() { for (i in places.indices) if (places[i].run <= pRun) places[i] = Place(places[i].run, places[i].shown, 0L, false); shiftRun = -1; bytes = 0 }

    // ================================================================================================ journal

    fun write(b: Bytes) {
        b.varint(taken); b.varint((pRun + 1).toLong()); b.varint((shiftRun + 1).toLong()); b.zigzag(shift); b.zigzag(shiftPlace); b.varint(lostMs); b.varint(missedMs); b.varint(bytes)
        val k = cfgKey?.toByteArray(Charsets.UTF_8); b.varint(if (k == null) 0L else k.size + 1L); if (k != null) b.put(k)
        b.varint(places.size.toLong())
        for (p in places) { b.varint(p.run.toLong()); b.zigzag(p.shown); b.zigzag(p.at); b.u8(if (p.kept) 1 else 0) }
    }

    fun read(r: Reader) {
        taken = r.varint(); pRun = r.varint().toInt() - 1; shiftRun = r.varint().toInt() - 1; shift = r.zigzag(); shiftPlace = r.zigzag(); lostMs = r.varint(); missedMs = r.varint(); bytes = r.varint()
        val kl = r.varint().toInt(); cfgKey = if (kl == 0) null else String(r.bytes(kl - 1), Charsets.UTF_8)
        places.clear()
        for (i in 0 until r.varint().toInt()) { val run = r.varint().toInt(); val s = r.zigzag(); val a = r.zigzag(); places.add(Place(run, s, a, r.u8() == 1)) }
    }

    // ================================================================================================ laying it in

    /** Runs of sound and picture that cannot be told apart by counting: the sound is one piece, laid start on start. */
    private val loose: Boolean get() = src.runs.let { it > 0 && it != pictureRuns }

    /** Lays the sound up to [limit] (ticks of the picture track on the file's timeline) into the file, as far as it is there. [all] = the picture is complete: everything that is left. */
    fun pump(limit: Long, all: Boolean) {
        if (src.epoch != epoch) { epoch = src.epoch; pos = 0; seen = 0; sRun = 0; runHasFrames = false; runDead = false; parser = null; runFirst = NONE; runAt = 0; passed = 0; qn = 0; qi = 0; qbn = 0 }
        while (true) {
            if (qi >= qn && !fill(all)) return
            if (seen < taken) { val k = minOf(taken - seen, (qn - qi).toLong()).toInt(); if (k == 0) continue; qi += k; seen += k; continue }
            if (qi >= qn) continue
            if (!lay(limit, all)) return
        }
    }

    /** One round over the waiting frames; false = nothing more can be laid for now. */
    private fun lay(limit: Long, all: Boolean): Boolean {
        val p = parser!!
        val run = if (loose) 0 else sRun
        val t0 = qTime[qi]
        val place = placeOf(run, toMain(t0, p.scale))
        if (place == null) {
            if (pRun <= run && !all) return false                                   // the picture is not that far yet
            missedMs += ms(qi, qn, p.scale); drop(qn - qi); return true
        }
        if (!place.kept) {                                                          // only as far as the picture was left out
            val back = nextPlace(run, place); var k = qi + 1
            if (back != null) while (k < qn && toMain(qTime[k], p.scale) < back.shown) k++ else k = qn
            drop(k - qi); return true
        }
        // the format: the first run that is used sets it; a run of another one cannot go into the same track
        val key = p.key!!
        if (mux.audioCount == 0) { if (key != cfgKey) { p.configure(mux); cfgKey = key } }
        else if (key != cfgKey) { var d = 0L; for (i in qi until qn) d += qDur[i]; lostMs += d * 1000 / p.scale; drop(qn - qi); return true }
        val a = mux.audioScale
        val id = place.shown xor (place.run.toLong() shl 48)
        if (shiftRun != sRun || shiftPlace != id) {
            val first = toMain(runFirst, p.scale)
            var far = first - places.first { it.run == place.run }.shown
            // two transport streams of one clock whose 33 bits ran over in one of them only
            val wrap = if (mux.videoScale == 90000L) (Math.round(far.toDouble() / WRAP) * WRAP.toLong()) else 0L
            far -= wrap
            shift = when {
                loose && sRun > 0 && mux.audioCount > 0 -> mux.audioEndTick - scaled(t0, p.scale, a)
                p.clock && Math.abs(far) <= 10 * mux.videoScale -> FragToMp4.round(place.at - place.shown - wrap, mux.videoScale, a)
                else -> FragToMp4.round(place.at, mux.videoScale, a) - scaled(runFirst, p.scale, a)
            }
            shiftRun = sRun; shiftPlace = id
        }
        val shownFrom = FragToMp4.round(place.at, mux.videoScale, a)
        val stop = if (all) Long.MAX_VALUE else FragToMp4.round(limit, mux.videoScale, a)
        val next = nextPlace(run, place)
        var from = -1; var sum = 0; var start = 0L; var end = if (mux.audioCount > 0) mux.audioEndTick else NONE
        var i = qi
        var more = true; var again = 0L
        while (i < qn) {
            val t = scaled(qTime[i], p.scale, a) + shift
            if (t >= stop) { more = false; break }
            if (next != null && i > qi && toMain(qTime[i], p.scale) >= next.shown) break      // the next stretch of the picture has its own place
            val d = if (p.scale == a) qDur[i].toLong() else maxOf(1L, scaled(qDur[i].toLong(), p.scale, a))
            if (t + d <= shownFrom || end != NONE && t + d / 2 < end) { if (end != NONE) again += qDur[i]; flush(from, i, sum, start); from = -1; i++; continue }     // over before the picture begins, or there already
            if (from >= 0 && t - end > a / 100) { flush(from, i, sum, start); from = -1 }                                          // a gap
            if (from < 0) { from = i; sum = 0; start = t }
            sum += qSize[i]; end = (if (from == i) t else end) + d; i++
        }
        flush(from, i, sum, start)
        againTicks += again * 1000000 / p.scale; if (againTicks >= 1000) { missedMs += againTicks / 1000; againTicks %= 1000 }
        val used = i - qi
        qi = i; taken += used; seen += used
        while (places.size > 1 && places[0].run < run) places.removeAt(0)
        return more
    }

    private fun flush(from: Int, to: Int, total: Int, start: Long) {
        if (from < 0 || to <= from) return
        bytes += total
        val n = to - from
        val sizes = qSize.copyOfRange(from, to)
        val p = parser!!
        if (p.timed) {
            val durs = qDur.copyOfRange(from, to)
            if (p.scale != mux.audioScale) for (k in 0 until n) durs[k] = maxOf(1L, scaled(durs[k].toLong(), p.scale, mux.audioScale)).toInt()
            mux.addAudioTimed(qb, qOff[from], total, sizes, durs, n, start)
        } else mux.addAudio(qb, qOff[from], total, sizes, n, start)
    }

    private fun drop(n: Int) { qi += n; taken += n; seen += n }

    private fun placeOf(run: Int, t: Long): Place? {
        var best: Place? = null
        for (p in places) if (p.run == run && (best == null || p.shown <= t + mux.videoScale / 2)) best = p
        return best
    }
    private fun nextPlace(run: Int, after: Place): Place? { var hit = false; for (p in places) { if (hit && p.run == run) return p; if (p === after) hit = true }; return null }

    private fun toMain(t: Long, scale: Long): Long = FragToMp4.round(t, scale, mux.videoScale)
    private fun scaled(t: Long, from: Long, to: Long): Long = FragToMp4.round(t, from, to)

    // ================================================================================================ reading it

    /** Reads on until there are frames waiting; false = the file has no more for now. */
    private fun fill(all: Boolean): Boolean {
        while (true) {
            // the frames are used up: what is left in the buffer is the beginning of one that is not whole
            if (qn > 0) { val keep = parser?.openBytes ?: 0; if (keep > 0) System.arraycopy(qb, qbn - keep, qb, 0, keep); qbn = keep; qn = 0; qi = 0 }
            val len = src.length
            val br = src.breaks()
            val edge = if (sRun < br.size) br[sRun] else Long.MAX_VALUE                 // (every border counts, also after a run that gave no frame)
            if (pos >= edge) { parser?.end(); if (qn > 0) return true; sRun++; runAt = edge; runHasFrames = false; runDead = false; parser = parser?.nextRun(); runFirst = NONE; continue }
            if (pos >= len) { if (all && !runDead) { parser?.end(); if (qn > 0) return true }; return false }
            if (runDead) { val to = minOf(edge, len); passed += to - pos; pos = to; continue }
            val n = src.read(pos, buf, 0, minOf(buf.size.toLong(), len - pos, edge - pos).toInt())
            if (n <= 0) return false
            if (parser == null) { parser = sniff(buf, n); if (parser == null) { dead("a sound format this app does not know"); continue } }
            pos += n
            parser!!.feed(buf, n)
            if (qn > 0) return true
            val t = parser!!.trouble ?: (if (!runHasFrames && pos - runAt > GIVE_UP) "sound that cannot be read" else null)
            if (t != null) dead(t)
        }
    }

    private fun dead(why: String) { trouble = why; runDead = true; runHasFrames = true; parser = null }

    private fun sniff(b: ByteArray, n: Int): Parser? = when {
        Fmp4Demux.looksLike(b, n) -> Frag()
        n >= 1 && b[0].toInt() == 0x47 && (n < 189 || b[188].toInt() == 0x47) -> Ts()
        else -> {
            val at = id3(b, 0, n).let { if (it.size > 0) it.size else 0 }
            bareType(b, at, n)?.let { Bare(it) }
        }
    }

    /** One frame is complete: its bytes are the [size] ones before the open rest in [qb]. */
    private fun frame(off: Int, size: Int, time: Long, dur: Int) {
        if (qn == qOff.size) { val m = qn * 2; qOff = qOff.copyOf(m); qSize = qSize.copyOf(m); qDur = qDur.copyOf(m); qTime = qTime.copyOf(m) }
        if (runFirst == NONE) runFirst = time
        qOff[qn] = off; qSize[qn] = size; qDur[qn] = dur; qTime[qn] = time; qn++
        runHasFrames = true
    }
    private fun put(b: ByteArray, off: Int, len: Int) { if (qbn + len > qb.size) qb = qb.copyOf(maxOf(qb.size * 2, qbn + len)); System.arraycopy(b, off, qb, qbn, len); qbn += len }

    private abstract inner class Parser {
        /** Ticks per second of the times it gives, and whether every frame says how long it lasts (else all last the same). */
        var scale = 0L
        var timed = false
        var key: String? = null
        var trouble: String? = null
        /** False for bare frames without time stamps: they begin with the picture. */
        open val clock: Boolean get() = true
        /** Bytes at the end of [qb] that belong to a frame that is not whole yet. */
        open val openBytes: Int get() = 0
        private var fix = 0L
        private var due = NONE
        abstract fun feed(b: ByteArray, n: Int)
        open fun end() {}
        /** The reader for the run after this one; null = look at its first bytes again. */
        open fun nextRun(): Parser? = null
        protected fun freshClock() { fix = 0; due = NONE }
        abstract fun configure(m: Mp4Mux)
        /** A stream time put right: a clock that starts over, or leaps, in the middle of a run (nobody tagged it) goes on where it was. */
        protected fun steady(t: Long, partBegins: Boolean): Long {
            if (due != NONE && partBegins && (t + fix < due - scale / 4 || t + fix > due + 10 * scale)) fix = due - t
            return t + fix
        }
        protected fun ends(t: Long) { due = t }
        protected fun next(): Long = if (due == NONE) 0L else due
    }

    /** Bare or transport-stream frames of one of the codecs [SoundEs] knows; times in samples. */
    private abstract inner class Es : Parser() {
        protected var cfg: AudioCfg? = null
        /** Takes the whole frames at [off]; [open] = more bytes will follow, so a frame at the very end may still get a part of its own (E-AC-3) and waits. Returns how many bytes were used. */
        protected fun frames(type: Int, b: ByteArray, off: Int, len: Int, pts: Long, open: Boolean = false): Int {
            var f = SoundEs.frames(type, b, off, len) ?: return 0
            if (open && type == SoundEs.EAC3 && f.offs.size > 1 && f.offs.last() + f.lens.last() + WINDOW / 4 > off + len) f = SoundEs.Frames(f.offs.copyOf(f.offs.size - 1), f.lens.copyOf(f.lens.size - 1))
            val c = cfg ?: SoundEs.config(type, b, off, off + len)?.also { cfg = it; scale = it.rate.toLong(); key = "k${it.kind}:${it.rate}:${it.channels}:" + it.config.joinToString(",") } ?: return 0
            var t = if (pts >= 0) steady(FragToMp4.round(pts, 90000L, scale), true) else next()
            var last = off
            for (i in f.offs.indices) { val o = qbn; put(b, f.offs[i], f.lens[i]); frame(o, f.lens[i], t, c.frameSamples); t += c.frameSamples; last = f.offs[i] + f.lens[i] }
            ends(t)
            return last - off
        }
        override fun configure(m: Mp4Mux) = m.setAudio(cfg!!)
    }

    private inner class Ts : Es(), TsDemux.Out {
        private val d = TsDemux(this)
        override fun feed(b: ByteArray, n: Int) {
            d.feed(b, 0, n)
            if (d.problem != null) trouble = "sound that is ${d.problem}"
            else if (d.programKnown && d.audioType !in SoundEs.SUPPORTED) trouble = if (d.audioType == 0) "no sound" else TsToMp4.audioName(d.audioType) + " sound"
        }
        override fun end() = d.endSegment()
        override fun video(es: ByteArray, len: Int, pts: Long, dts: Long) {}
        override fun audio(es: ByteArray, len: Int, pts: Long) { frames(d.audioType, es, 0, len, pts) }
    }

    private inner class Bare(private val type: Int) : Es() {
        private var c = ByteArray(80 * 1024); private var cn = 0
        private var stamp = -1L
        override var clock = false
        override fun feed(b: ByteArray, n: Int) {
            if (cn + n > c.size) c = c.copyOf(maxOf(c.size * 2, cn + n))
            System.arraycopy(b, 0, c, cn, n); cn += n
            scan(false)
        }
        override fun end() { scan(true); cn = 0 }
        private fun scan(last: Boolean) {
            var p = 0
            while (p < cn) {
                if (!last && cn - p < WINDOW) break                               // enough for a few frames of any codec: the rest waits for more
                val tag = id3(c, p, cn)
                if (tag.size > 0) { if (p + tag.size > cn && !last) break; if (tag.stamp >= 0) { stamp = tag.stamp; clock = true }; p += tag.size; continue }
                val used = frames(type, c, p, cn - p, stamp, open = !last)
                if (used > 0) { p += used; stamp = -1 } else p++
            }
            if (p > 0) { if (p < cn) System.arraycopy(c, p, c, 0, cn - p); cn = maxOf(0, cn - p) }
        }
    }

    private inner class Frag : Parser(), Fmp4Demux.Out {
        private val d = Fmp4Demux(this, joined = true)
        private var raw: RawTrack? = null
        private var begun = 0
        private var open = false
        init { timed = true }
        override val openBytes: Int get() = if (open) qbn - begun else 0
        override fun feed(b: ByteArray, n: Int) { if (open) begun = 0; d.feed(b, 0, n); if (d.garbage && !runHasFrames) trouble = "damaged sound" }
        override fun init(i: Fmp4Demux.Init) {
            val a = i.audio
            if (i.drm) { trouble = "sound that is copy-protected"; return }
            if (a == null) { trouble = "no sound"; return }
            if (raw == null || !runHasFrames) { raw = a.raw; scale = a.raw.scale; key = FragToMp4.entryKey(a.raw) }
        }
        override fun fragment(f: Fmp4Demux.Frag) {
            val a = d.init?.audio
            var begins = true
            for (k in f.from until f.n) {
                if (!f.audio[k] || a == null || raw == null) { f.drop[k] = true; continue }
                if (a.raw.scale != scale) { f.dts[k] = FragToMp4.round(f.dts[k], a.raw.scale, scale); f.dur[k] = maxOf(1L, FragToMp4.round(f.dur[k].toLong(), a.raw.scale, scale)).toInt() }
                f.dts[k] = steady(f.dts[k] + a.shift, begins); begins = false
                ends(f.dts[k] + f.dur[k])
            }
        }
        override fun begin(f: Fmp4Demux.Frag, i: Int) { if (f.drop[i]) return; d.flush(); if (open) qbn = begun; begun = qbn; open = true }
        override fun bytes(b: ByteArray, off: Int, len: Int) = put(b, off, len)
        override fun end(f: Fmp4Demux.Frag, i: Int) { d.flush(); frame(begun, f.size[i], f.dts[i], f.dur[i]); open = false }
        override fun cut() { if (open) { qbn = begun; open = false } }
        override fun nextRun(): Parser? { d.endSegment(); freshClock(); return this }
        override fun configure(m: Mp4Mux) = m.setAudioRaw(raw!!)
    }

    companion object {
        private const val NONE = Long.MIN_VALUE
        private const val GIVE_UP = 4L shl 20
        private const val WINDOW = 16 * 1024
        private const val WRAP = 8589934592.0             // 2^33

        private class Tag(val size: Int, val stamp: Long)
        private val NO_TAG = Tag(0, -1)

        /** An ID3v2 tag at [p]: its length, and the 90 kHz time stamp Apple's packed audio carries in it (-1 = none). */
        private fun id3(b: ByteArray, p: Int, n: Int): Tag {
            if (p + 10 > n || b[p] != 'I'.code.toByte() || b[p + 1] != 'D'.code.toByte() || b[p + 2] != '3'.code.toByte()) return NO_TAG
            fun synch(o: Int) = ((b[o].toInt() and 0x7F) shl 21) or ((b[o + 1].toInt() and 0x7F) shl 14) or ((b[o + 2].toInt() and 0x7F) shl 7) or (b[o + 3].toInt() and 0x7F)
            val size = 10 + synch(p + 6) + (if (b[p + 5].toInt() and 0x10 != 0) 10 else 0)
            var stamp = -1L
            var q = p + 10
            val end = minOf(n, p + size)
            while (q + 10 <= end && b[q].toInt() != 0) {
                val len = synch(q + 4)
                if (len <= 0) break
                if (Fmp4Demux.name(b, q) == "PRIV" && q + 10 + len <= end) {
                    var o = q + 10; val fe = q + 10 + len
                    while (o < fe && b[o].toInt() != 0) o++
                    if (o + 9 <= fe && String(b, q + 10, o - q - 10, Charsets.ISO_8859_1) == "com.apple.streaming.transportStreamTimestamp") {
                        var v = 0L; for (k in 1..8) v = (v shl 8) or (b[o + k].toLong() and 0xFF)
                        stamp = v and 0x1FFFFFFFFL
                    }
                }
                q += 10 + len
            }
            return Tag(size, stamp)
        }

        private fun bareType(b: ByteArray, from: Int, n: Int): Int? {
            for (p in from until minOf(n - 8, from + 4096)) {
                val x = b[p].toInt() and 0xFF; val y = b[p + 1].toInt() and 0xFF
                if (x == 0xFF && (y and 0xF6) == 0xF0) { if (Adts.frames(b, p, n - p).size >= 2 && Adts.config(b, p, n - p) != null) return SoundEs.AAC }
                else if (x == 0x0B && y == 0x77) { if (Ac3.info(b, p, n) != null) return SoundEs.AC3; if (Eac3.info(b, p, n) != null) return SoundEs.EAC3 }
                else if (x == 0xFF && (y and 0xE0) == 0xE0) { if (Mp3.frames(b, p, n - p).size >= 2) return SoundEs.MPEG1 }
            }
            return null
        }
    }
}
