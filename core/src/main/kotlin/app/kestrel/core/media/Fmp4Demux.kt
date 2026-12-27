package app.kestrel.core.media

/**
 * Reads fragmented MP4 (CMAF / fMP4: the parts of an HLS playlist with EXT-X-MAP, everything DASH calls "mp4", and whole files made of `moof` + `mdat` pairs) as it arrives, in pieces of any size (VDL1, 2026-12-26).
 *
 * Such a stream carries its time stamps in every `moof` and nowhere a total length or an index, so joining its parts gives a file that plays but shows 0:00 and cannot be sought. This reader names every sample
 * (which track, how big, when decoded, when shown, keyframe or not) and hands its bytes through as they come, so that [FragToMp4] can write a plain MP4 with a complete index while it downloads.
 *
 * The first picture track and the first sound track are read; others (subtitles, thumbnails) are ignored. Tolerant of what real packagers do: 64-bit boxes, a `moov` in every part, any order of runs in the `mdat`,
 * `tfhd` offsets counted from a file that is not there, missing `tfdt`. Copy protection (`encv` / `enca`) is only recognised ([Init.drm]).
 */
class Fmp4Demux(private val out: Out, /** The media itself is never needed ([Mp4Repair]): samples that lie before the `moov` count too. */ private val indexing: Boolean = false, /** Parts joined without their borders: after bytes that are no boxes the next fragment is looked for (else the rest of the part is passed over). */ private val joined: Boolean = indexing) {
    interface Out {
        /** A `moov` has been read. */
        fun init(i: Init)
        /** The sample table of one more fragment was added to [f], from [Frag.from] on; its media follows. The times may be rewritten and samples be marked [Frag.drop] here. */
        fun fragment(f: Frag)
        /** Sample [i] begins. (Everything before it has been announced; [Fmp4Demux.flush] writes what is still held back.) */
        fun begin(f: Frag, i: Int)
        /** The next bytes of the samples that are not dropped, in file order. */
        fun bytes(b: ByteArray, off: Int, len: Int)
        /** Sample [i] is complete (its last bytes may still follow in [bytes] before the current [feed] returns). */
        fun end(f: Frag, i: Int)
        /** The sample that has begun last will never be complete. */
        fun cut() {}
    }

    /** One track as the `moov` describes it. [shift]: what its edit list adds to a media time to get the time it is shown (ticks of its own clock). */
    class Track(val id: Long, val raw: RawTrack, val fourcc: String, val shift: Long, internal val defDur: Long, internal val defSize: Long, internal val defFlags: Long)

    /** [fragmented]: the media is (or goes on) in `moof` boxes; false = an ordinary MP4. */
    class Init(val video: Track?, val audio: Track?, val drm: Boolean, val fragmented: Boolean, /** The whole `moov` box (to begin again after a kill). */ val moov: ByteArray)

    /** The samples whose bytes are still to come, in file order. */
    class Frag {
        var n = 0
        /** Where the newest fragment's samples begin. */
        var from = 0
        var audio = BooleanArray(256)
        var off = LongArray(256)
        var size = IntArray(256)
        var dts = LongArray(256)
        var cts = IntArray(256)
        var dur = IntArray(256)
        var sync = BooleanArray(256)
        var drop = BooleanArray(256)

        internal fun add(a: Boolean, o: Long, sz: Int, d: Long, c: Int, du: Int, sy: Boolean) {
            if (n == off.size) { val m = n * 2; audio = audio.copyOf(m); off = off.copyOf(m); size = size.copyOf(m); dts = dts.copyOf(m); cts = cts.copyOf(m); dur = dur.copyOf(m); sync = sync.copyOf(m); drop = drop.copyOf(m) }
            audio[n] = a; off[n] = o; size[n] = sz; dts[n] = d; cts[n] = c; dur[n] = du; sync[n] = sy; drop[n] = false; n++
        }

        /** Runs that do not lie in the order of their boxes: back into file order. */
        internal fun sort(a: Int) {
            var ok = true
            for (i in a + 1 until n) if (off[i] < off[i - 1]) { ok = false; break }
            if (ok) return
            val idx = (a until n).sortedBy { off[it] }
            val c = Frag(); for (i in idx) c.add(audio[i], off[i], size[i], dts[i], cts[i], dur[i], sync[i])
            for (k in 0 until c.n) { val i = a + k; audio[i] = c.audio[k]; off[i] = c.off[k]; size[i] = c.size[k]; dts[i] = c.dts[k]; cts[i] = c.cts[k]; dur[i] = c.dur[k]; sync[i] = c.sync[k] }
        }
    }

    var init: Init? = null
        private set
    /** The bytes are no MP4 boxes (from here to the end of this part nothing is read), or a box is absurdly big. */
    var garbage = false
        private set

    private val f = Frag()
    private var cur = 0                                // the sample being read
    private var got = 0                                // how much of it has come
    /** Where a track without a `tfdt` goes on: the end of what it had, in its own ticks. */
    var nextVideo = 0L
    var nextAudio = 0L

    private val head = ByteArray(16)
    private var hn = 0; private var need = 8
    private var state = HEAD
    private var left = 0L                              // of the box being skipped, gathered or handed through
    private var type = 0
    private var body = ByteArray(0); private var bn = 0
    private var at = 0L                                // position in this part
    private var boxAt = 0L

    private var low = Long.MAX_VALUE                   // where the first run of the fragments read since the last `mdat` begins (of any track)
    private var named = false                          // one of them names a base that is not its own `moof`
    private var runB: ByteArray? = null; private var runAt = 0; private var runLen = 0

    fun feed(b: ByteArray, off: Int, len: Int) {
        var p = off
        val end = off + len
        while (p < end) {
            when (state) {
                HEAD -> {
                    if (hn == 0) boxAt = at
                    val k = minOf(need - hn, end - p)
                    System.arraycopy(b, p, head, hn, k); hn += k; p += k; at += k
                    if (hn == need) header()
                }
                BODY -> {
                    val k = minOf(left, (end - p).toLong()).toInt()
                    if (bn + k > body.size) body = body.copyOf(minOf(maxOf(body.size.toLong() * 2, (bn + k).toLong()), bn + left).toInt())
                    System.arraycopy(b, p, body, bn, k); bn += k; p += k; at += k; left -= k
                    if (left == 0L) { val t = type; startHead(); if (t == MOOV) moov(bn) else moof(bn); if (body.size > KEEP) body = ByteArray(0) }
                }
                SKIP -> { val k = minOf(left, (end - p).toLong()).toInt(); p += k; at += k; left -= k; if (left == 0L) startHead() }
                DATA -> { val k = minOf(left, (end - p).toLong()).toInt(); media(b, p, k); p += k; left -= k; if (left == 0L) { flush(); cut(); startHead() } }
                else -> p = if (joined) seek(b, p, end) else end                        // DEAD
            }
        }
        flush()
    }

    /** How much of the current `mdat` is still to come; 0 = the next byte is not media. */
    val mediaLeft: Long get() = if (state == DATA) left else 0L

    /** [n] bytes of media (no more than [mediaLeft]) that the caller has not read: their samples are announced as if they had come, without [Out.bytes]. */
    fun pass(n: Long) {
        flush()
        var k = n
        while (k > 0 && cur < f.n) {
            if (got == 0) {
                val so = f.off[cur]
                if (at < so) { val s = minOf(so - at, k); at += s; k -= s; continue }
                if (at > so || f.size[cur] == 0) { cur++; continue }
                out.begin(f, cur)
            }
            val m = minOf((f.size[cur] - got).toLong(), k)
            got += m.toInt(); at += m; k -= m
            if (got == f.size[cur]) { got = 0; val i = cur++; if (!f.drop[i]) out.end(f, i) }
        }
        at += k; left -= n
        if (left == 0L) { cut(); startHead() }
    }

    /** The `mdat` is over in the middle of a sample: that one is lost (it does not go on in the next `mdat`). */
    private fun cut() { if (got != 0) { got = 0; val i = cur++; if (!f.drop[i]) out.cut() } }

    /** A part of the stream is over: a box or sample that was cut off is forgotten, the next part starts with a box. */
    fun endSegment() { flush(); startHead(); at = 0; low = Long.MAX_VALUE; named = false; f.n = 0; f.from = 0; cur = 0; got = 0; garbage = false }

    /** The caller carries on after a kill: what the stream's `moov` said then. */
    fun restoreInit(moov: ByteArray) { feed(moov, 0, moov.size); endSegment() }

    /** Hands over the bytes that were held back to be written in one piece. */
    fun flush() { val b = runB; val n = runLen; runLen = 0; runB = null; if (n > 0) out.bytes(b!!, runAt, n) }

    /** The last eight bytes passed in [seek]. */
    private var last8 = 0L
    /** On to the next box that can begin a fragment (or a new `moov`); returns where to read on. */
    private fun seek(b: ByteArray, from: Int, end: Int): Int {
        var p = from
        while (p < end) {
            last8 = (last8 shl 8) or (b[p++].toLong() and 0xFF); at++
            val t = last8.toInt()
            if ((t == MOOF || t == MOOV) && (last8 ushr 32) in 16L..MAX_TABLE) {
                for (k in 0 until 8) head[k] = (last8 ushr (56 - 8 * k)).toByte()
                hn = 8; need = 8; boxAt = at - 8; f.n = 0; f.from = 0; cur = 0; got = 0; low = Long.MAX_VALUE; named = false
                state = HEAD; header(); return p
            }
        }
        return p
    }
    private fun lost() { state = DEAD; garbage = true; last8 = (u32(head, need - 8) shl 32) or u32(head, need - 4) }

    private fun startHead() { state = HEAD; hn = 0; need = 8 }

    private fun header() {
        val size32 = u32(head, 0)
        if (size32 == 1L && need == 8) { need = 16; return }
        type = u32(head, 4).toInt()
        val size = if (need == 16) (u32(head, 8) shl 32) or u32(head, 12) else size32
        val toEnd = size32 == 0L
        if ((!toEnd && (size < need || size > MAX_BOX || joined && size > MAX_TABLE && type != MDAT && type != FREE && type != SKIPB)) || !plausible(head)) { lost(); return }   // (four characters of text read as a size are 150 MB or more)
        left = if (toEnd) Long.MAX_VALUE else size - need
        when (type) {
            MOOV, MOOF -> {
                if (left > MAX_TABLE) { if (toEnd) state = SKIP else lost(); return }
                bn = 0; if (body.size < minOf(left, KEEP.toLong())) body = ByteArray(minOf(left, KEEP.toLong()).toInt())
                state = BODY
                if (left == 0L) startHead()
            }
            MDAT -> { state = DATA; beginData(); if (left == 0L) startHead() }
            else -> { state = SKIP; if (left == 0L) startHead() }                    // ftyp, styp, sidx, emsg, prft, free, mfra ...
        }
    }

    /** Fragments whose offsets are counted from somewhere else (the packager's own file): their runs lie one after the other in the `mdat` that follows. */
    private fun beginData() {
        val lo = low; val odd = named; low = Long.MAX_VALUE; named = false
        if (cur >= f.n || got != 0 || lo == Long.MAX_VALUE || lo == at) return
        var sum = 0L
        for (i in cur until f.n) sum += f.size[i]
        if (odd || lo < at || (lo - at >= left && sum <= left)) for (i in cur until f.n) f.off[i] += at - lo          // everything by the same distance: what lies between the runs (another track) stays between them
    }

    private fun media(b: ByteArray, p0: Int, k: Int) {
        var p = p0
        val lim = p0 + k
        while (p < lim) {
            if (cur >= f.n) { flush(); at += lim - p; return }
            if (got == 0) {
                val so = f.off[cur]
                if (at < so) { flush(); val s = minOf(so - at, (lim - p).toLong()).toInt(); p += s; at += s; continue }
                if (at > so || f.size[cur] == 0) { cur++; continue }                    // its bytes are behind us; or it has none (the picture before it is simply held longer)
                out.begin(f, cur)
            }
            val n = minOf(f.size[cur] - got, lim - p)
            if (!f.drop[cur]) { if (runLen == 0) { runB = b; runAt = p }; runLen += n } else flush()
            got += n; p += n; at += n
            if (got == f.size[cur]) { got = 0; val i = cur++; if (!f.drop[i]) out.end(f, i) }
        }
    }

    // ================================================================================================ moov

    private inline fun boxes(b: ByteArray, from: Int, to: Int, visit: (Int, Int, Int) -> Unit) {
        var p = from
        while (p + 8 <= to) {
            var size = u32(b, p); var h = 8
            if (size == 1L) { if (p + 16 > to) return; size = (u32(b, p + 8) shl 32) or u32(b, p + 12); h = 16 }
            if (size == 0L) size = (to - p).toLong()
            if (size < h || size > to - p) return
            visit(u32(b, p + 4).toInt(), p + h, p + size.toInt())
            p += size.toInt()
        }
    }

    private class RawTrak { var id = 0L; var handler = 0; var scale = 0L; var lang = RawTrack.LANG_UND; var w = 0L; var h = 0L; var matrix: ByteArray? = null; var entry: ByteArray? = null; var drm = false; var mediaTime = 0L; var empty = 0L; var samples = 0L; var stbl = 0; var stblEnd = 0 }
    private class Trex(val dur: Long, val size: Long, val flags: Long)

    private fun moov(n: Int) {
        val b = body
        var movieScale = 0L
        var mvex = false
        val traks = ArrayList<RawTrak>()
        val trex = HashMap<Long, Trex>()
        boxes(b, 0, n) { t, s, e ->
            when (t) {
                MVHD -> if (e - s >= 24) movieScale = if (b[s].toInt() == 1) u32(b, s + 20) else u32(b, s + 12)
                TRAK -> trak(b, s, e)?.let { traks.add(it) }
                MVEX -> { mvex = true; boxes(b, s, e) { t2, s2, e2 -> if (t2 == TREX && e2 - s2 >= 24) trex[u32(b, s2 + 4)] = Trex(u32(b, s2 + 12), u32(b, s2 + 16), u32(b, s2 + 20)) } }
            }
        }
        fun track(r: RawTrak): Track {
            val x = trex[r.id]
            val shift = (if (r.empty > 0 && movieScale > 0) Mp4Mux.rescale(r.empty, movieScale, r.scale) else 0L) - r.mediaTime
            return Track(r.id, RawTrack(r.entry!!, r.scale, r.w, r.h, r.matrix, r.lang), name(r.entry!!, 4), shift, x?.dur ?: 0L, x?.size ?: 0L, x?.flags ?: 0L)
        }
        val v = traks.firstOrNull { it.handler == VIDE && it.entry != null && it.scale > 0 && name(it.entry!!, 4) !in STILLS }
        val a = traks.firstOrNull { it.handler == SOUN && it.entry != null && it.scale > 0 }
        val whole = ByteArray(n + 8); val h = Bytes(8); h.u32(n + 8); h.str("moov"); System.arraycopy(h.a, 0, whole, 0, 8); System.arraycopy(b, 0, whole, 8, n)
        val i = Init(v?.let { track(it) }, a?.let { track(it) }, listOfNotNull(v, a).any { it.drm }, mvex || listOfNotNull(v, a).all { it.samples == 0L }, whole)
        init = i
        out.init(i)
        if (!mvex || listOfNotNull(v, a).all { it.samples == 0L }) return
        // the first piece of the file is indexed the ordinary way, the rest follows in `moof` boxes
        if (cur >= f.n) { f.n = 0; cur = 0; got = 0 }
        f.from = f.n
        if (v != null) nextVideo = table(b, v, false)
        if (a != null) nextAudio = table(b, a, true)
        if (f.n == f.from) return
        f.sort(f.from)
        out.fragment(f)
        if (indexing) while (cur < f.n && f.off[cur] < boxAt) { val k = cur++; if (f.size[k] > 0) { out.begin(f, k); if (!f.drop[k]) out.end(f, k) } }
    }

    /** The samples of an ordinary sample table; returns where the track ends. */
    private fun table(b: ByteArray, r: RawTrak, audio: Boolean): Long {
        var tts = -1; var tte = 0; var cts = -1; var cte = 0; var scs = -1; var szs = -1; var sze = 0; var cos = -1; var coe = 0; var co64 = false; var sss = -1; var sse = 0; var sce = 0
        boxes(b, r.stbl, r.stblEnd) { t, s, e ->
            when (t) { STTS -> { tts = s; tte = e }; CTTS -> { cts = s; cte = e }; STSC -> { scs = s; sce = e }; STSZ -> { szs = s; sze = e }; STCO -> { cos = s; coe = e }; CO64 -> { cos = s; coe = e; co64 = true }; STSS -> { sss = s; sse = e } }
        }
        if (tts < 0 || scs < 0 || szs < 0 || cos < 0 || sze - szs < 12) return 0L
        val fixed = u32(b, szs + 4); val n = minOf(u32(b, szs + 8), MAX_SAMPLES.toLong()).toInt()
        val chunks = u32(b, cos + 4); val scn = u32(b, scs + 4)
        var time = 0L
        var tp = tts + 8; var tLeft = 0L; var tDur = 0L
        var cp = cts + 8; var cLeft = 0L; var cOff = 0
        var sp = sss + 8; var nextSync = if (sss >= 0 && sp + 4 <= sse) u32(b, sp) else -1L
        var k = 0; var chunk = 1L; var sc = 0L; var per = 0L
        while (k < n && chunk <= chunks && f.n < MAX_SAMPLES) {
            while (sc < scn && scs + 8 + sc * 12 + 12 <= sce && u32(b, scs + 8 + (sc * 12).toInt()) <= chunk) { per = u32(b, scs + 8 + (sc * 12).toInt() + 4); sc++ }
            val at = if (co64) (cos + 8 + (chunk - 1) * 8).toInt() else (cos + 8 + (chunk - 1) * 4).toInt()
            if (at + (if (co64) 8 else 4) > coe || per == 0L) break
            var o = if (co64) (u32(b, at) shl 32) or u32(b, at + 4) else u32(b, at)
            var j = 0L
            while (j < per && k < n && f.n < MAX_SAMPLES) {
                val size = if (fixed != 0L) fixed else { val p = szs + 12 + k * 4; if (p + 4 > sze) return time; u32(b, p) }
                if (size > MAX_SAMPLE) return time
                while (tLeft == 0L && tp + 8 <= tte) { tLeft = u32(b, tp); tDur = u32(b, tp + 4); tp += 8 }
                if (cts >= 0) while (cLeft == 0L && cp + 8 <= cte) { cLeft = u32(b, cp); cOff = u32(b, cp + 4).toInt(); cp += 8 }
                val sync = sss < 0 || nextSync == k + 1L
                if (sss >= 0 && nextSync == k + 1L) { sp += 4; nextSync = if (sp + 4 <= sse) u32(b, sp) else -1L }
                f.add(audio, o, size.toInt(), time, cOff, tDur.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(), sync)
                time += tDur; o += size; if (tLeft > 0) tLeft--; if (cLeft > 0) { cLeft--; if (cLeft == 0L) cOff = if (cp + 8 <= cte) cOff else 0 }
                k++; j++
            }
            chunk++
        }
        return time
    }

    private fun trak(b: ByteArray, from: Int, to: Int): RawTrak? {
        val r = RawTrak()
        boxes(b, from, to) { t, s, e ->
            when (t) {
                TKHD -> if (e - s >= 84) {
                    val v1 = b[s].toInt() == 1
                    if (!v1 || e - s >= 96) {
                        r.id = u32(b, s + (if (v1) 20 else 12))
                        r.matrix = b.copyOfRange(e - 44, e - 8); r.w = u32(b, e - 8); r.h = u32(b, e - 4)
                    }
                }
                EDTS -> boxes(b, s, e) { t2, s2, e2 ->
                    if (t2 == ELST && e2 - s2 >= 8) {
                        val v1 = b[s2].toInt() == 1; val step = if (v1) 20 else 12
                        var p = s2 + 8
                        for (k in 0 until u32(b, s2 + 4)) {
                            if (p + step > e2) break
                            val dur = if (v1) (u32(b, p) shl 32) or u32(b, p + 4) else u32(b, p)
                            val mt = if (v1) (u32(b, p + 8) shl 32) or u32(b, p + 12) else u32(b, p + 4).toInt().toLong()
                            if (mt >= 0) { r.mediaTime = mt; break }
                            r.empty += dur; p += step
                        }
                    }
                }
                MDIA -> boxes(b, s, e) { t2, s2, e2 ->
                    when (t2) {
                        MDHD -> if (e2 - s2 >= 22) { val v1 = b[s2].toInt() == 1; if (!v1 || e2 - s2 >= 34) { r.scale = u32(b, s2 + (if (v1) 20 else 12)); r.lang = u16(b, s2 + (if (v1) 32 else 20)) } }
                        HDLR -> if (e2 - s2 >= 12) r.handler = u32(b, s2 + 8).toInt()
                        MINF -> boxes(b, s2, e2) { t3, s3, e3 ->
                            if (t3 == STBL) { r.stbl = s3; r.stblEnd = e3; boxes(b, s3, e3) { t4, s4, e4 ->
                                when (t4) {
                                    STSD -> {
                                        var first = true
                                        boxes(b, s4 + 8, e4) { t5, s5, e5 ->
                                            if (first) { r.entry = b.copyOfRange(s5 - 8, e5); first = false }
                                            if (t5 == ENCV || t5 == ENCA) r.drm = true
                                        }
                                    }
                                    STSZ, STZ2 -> if (e4 - s4 >= 12) r.samples = u32(b, s4 + 8)
                                }
                            } }
                        }
                    }
                }
            }
        }
        return if (r.handler != 0) r else null
    }

    // ================================================================================================ moof

    private fun moof(n: Int) {
        val i = init ?: return
        val b = body
        if (cur >= f.n) { f.n = 0; cur = 0; got = 0 }
        f.from = f.n
        var room = MAX_SAMPLES                                                    // samples this box may announce, of all tracks together
        var prevEnd = boxAt                                                      // the old rule for a `traf` that names no base: right after the data of the one before it
        boxes(b, 0, n) { t, s, e ->
            if (t == TRAF) {
                var trk: Track? = null; var audio = false
                var base = boxAt; var dur = 0L; var size = 0L; var flags = 0L
                var time = -1L; var seen = false; var o = boxAt
                boxes(b, s, e) { t2, s2, e2 ->
                    val fl = if (e2 - s2 >= 4) (u32(b, s2) and 0xFFFFFF).toInt() else 0
                    when (t2) {
                        TFHD -> if (e2 - s2 >= 8) {
                            val id = u32(b, s2 + 4)
                            trk = when (id) { i.video?.id -> i.video; i.audio?.id -> { audio = true; i.audio }; else -> null }
                            trk.let { tr ->                                          // (also for a track nobody wants: where its run lies tells where the others do)
                                if (tr != null) { dur = tr.defDur; size = tr.defSize; flags = tr.defFlags }
                                var p = s2 + 8
                                fun has(k: Int) = p + k <= e2
                                var explicit = -1L
                                if (fl and 0x1 != 0 && has(8)) { explicit = (u32(b, p) shl 32) or u32(b, p + 4); p += 8; if (explicit != boxAt) named = true }
                                if (fl and 0x2 != 0) p += 4
                                if (fl and 0x8 != 0 && has(4)) { dur = u32(b, p); p += 4 }
                                if (fl and 0x10 != 0 && has(4)) { size = u32(b, p); p += 4 }
                                if (fl and 0x20 != 0 && has(4)) { flags = u32(b, p); p += 4 }
                                base = if (explicit >= 0) explicit else if (fl and 0x20000 != 0) boxAt else prevEnd
                                o = base
                            }
                        }
                        TFDT -> if (e2 - s2 >= 8) time = if (b[s2].toInt() == 1 && e2 - s2 >= 12) (u32(b, s2 + 4) shl 32) or u32(b, s2 + 8) else u32(b, s2 + 4)
                        TRUN -> {
                            val tr = trk
                            if (e2 - s2 >= 8) {
                                if (!seen) { seen = true; if (time < 0) time = if (audio) nextAudio else nextVideo }
                                val count = minOf(u32(b, s2 + 4), room.toLong())
                                var p = s2 + 8
                                if (fl and 0x1 != 0 && p + 4 <= e2) { o = base + u32(b, p).toInt(); p += 4 }
                                if (count > 0) low = minOf(low, o)
                                var first = -1L
                                if (fl and 0x4 != 0 && p + 4 <= e2) { first = u32(b, p); p += 4 }
                                val step = (if (fl and 0x100 != 0) 4 else 0) + (if (fl and 0x200 != 0) 4 else 0) + (if (fl and 0x400 != 0) 4 else 0) + (if (fl and 0x800 != 0) 4 else 0)
                                var k = 0L
                                if (tr == null && fl and 0x200 == 0) { if (size <= MAX_SAMPLE) o += u32(b, s2 + 4) * size }       // samples of one size in a track nobody wants: no need to go through them
                                else while (k < count && p + step <= e2 && f.n < MAX_SAMPLES) {
                                    room--
                                    var d = dur; var sz = size; var sf = if (k == 0L && first >= 0) first else flags; var c = 0
                                    if (fl and 0x100 != 0) { d = u32(b, p); p += 4 }
                                    if (fl and 0x200 != 0) { sz = u32(b, p); p += 4 }
                                    if (fl and 0x400 != 0) { sf = u32(b, p); p += 4 }
                                    if (fl and 0x800 != 0) { c = u32(b, p).toInt(); p += 4 }
                                    if (sz > MAX_SAMPLE) { f.n = f.from; return }
                                    if (tr != null) f.add(audio, o, sz.toInt(), time, c, d.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(), sf and 0x10000L == 0L)
                                    time += d; o += sz; k++
                                }
                                prevEnd = o
                                if (tr != null) { if (audio) nextAudio = time else nextVideo = time }
                            }
                        }
                    }
                }
            }
        }
        if (f.n > f.from) { f.sort(f.from); out.fragment(f) }
    }

    companion object {
        private const val HEAD = 0; private const val BODY = 1; private const val SKIP = 2; private const val DATA = 3; private const val DEAD = 4
        private const val KEEP = 1 shl 18
        private const val MAX_TABLE = 32L shl 20
        private const val MAX_BOX = 1L shl 42
        private const val MAX_SAMPLE = 64L shl 20
        private const val MAX_SAMPLES = 1 shl 20                                 // of one piece of the stream: six hours of sound
        private val STILLS = setOf("jpeg", "png ", "mjpa", "mjpb")

        private fun cc(s: String): Int = (s[0].code shl 24) or (s[1].code shl 16) or (s[2].code shl 8) or s[3].code
        private val MOOV = cc("moov"); private val MOOF = cc("moof"); private val MDAT = cc("mdat"); private val FREE = cc("free"); private val SKIPB = cc("skip"); private val MVHD = cc("mvhd"); private val TRAK = cc("trak"); private val MVEX = cc("mvex"); private val TREX = cc("trex")
        private val TKHD = cc("tkhd"); private val EDTS = cc("edts"); private val ELST = cc("elst"); private val MDIA = cc("mdia"); private val MDHD = cc("mdhd"); private val HDLR = cc("hdlr"); private val MINF = cc("minf")
        private val STBL = cc("stbl"); private val STSD = cc("stsd"); private val STSZ = cc("stsz"); private val STZ2 = cc("stz2"); private val ENCV = cc("encv"); private val ENCA = cc("enca")
        private val STTS = cc("stts"); private val CTTS = cc("ctts"); private val STSC = cc("stsc"); private val STCO = cc("stco"); private val CO64 = cc("co64"); private val STSS = cc("stss")
        private val TRAF = cc("traf"); private val TFHD = cc("tfhd"); private val TFDT = cc("tfdt"); private val TRUN = cc("trun"); private val VIDE = cc("vide"); private val SOUN = cc("soun")

        internal fun u16(b: ByteArray, i: Int): Int = ((b[i].toInt() and 0xFF) shl 8) or (b[i + 1].toInt() and 0xFF)
        internal fun u32(b: ByteArray, i: Int): Long = ((b[i].toLong() and 0xFF) shl 24) or ((b[i + 1].toLong() and 0xFF) shl 16) or ((b[i + 2].toLong() and 0xFF) shl 8) or (b[i + 3].toLong() and 0xFF)
        internal fun name(b: ByteArray, i: Int): String { val c = CharArray(4); for (k in 0 until 4) c[k] = (b[i + k].toInt() and 0xFF).toChar(); return String(c) }
        /** A box type is four printable characters (or Apple's copyright sign). */
        private fun plausible(h: ByteArray): Boolean { for (k in 4 until 8) { val c = h[k].toInt() and 0xFF; if (c < 0x20 || (c > 0x7E && c != 0xA9)) return false }; return true }

        /** Does [b] begin like a part or a file of fragmented MP4? */
        fun looksLike(b: ByteArray, len: Int): Boolean = len >= 8 && name(b, 4) in setOf("ftyp", "styp", "moov", "moof", "sidx", "emsg", "prft") && u32(b, 0).let { it == 1L || it >= 8 }
    }
}
