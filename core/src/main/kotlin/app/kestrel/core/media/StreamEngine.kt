package app.kestrel.core.media

import app.kestrel.core.download.Action
import app.kestrel.core.download.Backoff
import app.kestrel.core.download.Clock
import app.kestrel.core.download.Config
import app.kestrel.core.download.DEST_PUBLIC
import app.kestrel.core.download.DlState
import app.kestrel.core.download.DownloadView
import app.kestrel.core.download.FetchException
import app.kestrel.core.download.FetchRequest
import app.kestrel.core.download.FetchResponse
import app.kestrel.core.download.Fetcher
import app.kestrel.core.download.FileNames
import app.kestrel.core.download.Meter
import app.kestrel.core.download.NetGate
import app.kestrel.core.download.RateLimiter
import app.kestrel.core.download.Reason
import app.kestrel.core.download.Sink
import app.kestrel.core.download.SinkException
import app.kestrel.core.download.SinkFactory
import app.kestrel.core.download.Spawner
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.util.BitSet
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.locks.ReentrantLock
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/** What the caller hands to [StreamEngine.enqueue]: one HLS media playlist (the quality the user picked) and how to save it. */
class StreamSource(
    val playlistUrl: String,
    /** The playlist text when the caller has just read it (saves a request); null = the engine fetches it. */
    val playlistText: String?,
    val pageUrl: String?,
    /** File name without extension ("Page title - 720p"); the extension comes from the stream's container. */
    val nameStem: String,
    val headers: Map<String, String> = emptyMap(),
    val fetcher: Int = 0,
    val priv: Boolean = false,
    val meteredOk: Boolean = false,
    val destKind: Int = DEST_PUBLIC,
    /** A size guess for the progress bar before the first segments arrive (bit rate x length), -1 = none. */
    val estimateBytes: Long = -1,
    /** DASH: which Representation of the manifest at [playlistUrl] to download. */
    val repId: String? = null,
    /** Force the file extension (DASH audio: "m4a"); null = from the stream's container. */
    val ext: String? = null,
    /** The sound of this picture, downloaded alongside it as a hidden job and merged into one MP4 at the end (DASH keeps them apart). */
    val companion: StreamSource? = null,
    /** EY-8 (research/REVIEW-EXTERNAL-2.md section 4.5): what the download needs to find its way back when a link is refused. The address the owner picked from (a master playlist or manifest; [playlistUrl] is the chosen quality's own). */
    val masterUrl: String? = null,
    /** The document that asked for it (an embedded player's own page), null when it was the page itself. */
    val frame: String? = null,
    /** The header ladder, best first (the browser's own, the player's page, the web page, the Referer alone, nothing): when a part keeps being refused the engine tries the next set, and the one that works stays. [headers] is the first. */
    val headerSets: List<Map<String, String>> = emptyList(),
    /** When the link was handed over, and when it says it stops working (0 = unknown). */
    val madeAt: Long = 0,
    val expiresAt: Long = 0,
    /** ACC1: the added website account of the tab it comes from; null = the ordinary login. A [companion] carries its own copy. */
    val account: String? = null,
)

/** One stream download as stored (everything needed to carry on after the app was killed: the playlist text is kept, so the segment list is the same on resume). */
class StreamRec(@JvmField val id: Long) {
    @JvmField var state = DlState.QUEUED
    @JvmField var reason = Reason.NONE
    @JvmField var detail = 0
    @JvmField var url = ""
    @JvmField var playlistText: String? = null
    @JvmField var pageUrl: String? = null
    /** The header set in use (one worker may switch it to the next of [headerSets] while a part is refused, so every reader sees the newest). */
    @JvmField @Volatile var headers: Map<String, String> = emptyMap()
    @JvmField var fetcher = 0
    @JvmField var priv = false
    /** ACC1: see [StreamSource.account]. */
    @JvmField var account: String? = null
    @JvmField var meteredOk = false
    @JvmField var nameStem = ""
    @JvmField var name = ""
    @JvmField var mime: String? = null
    @JvmField var destKind = DEST_PUBLIC
    @JvmField var destUri: String? = null
    @JvmField var estimate = -1L
    @JvmField var repId: String? = null
    @JvmField var ext: String? = null
    /** A picture job names its sound job here; a sound job names its picture job in [parentId] and is not listed. */
    @JvmField var companionId = 0L
    @JvmField var parentId = 0L
    /** Bytes of the output written (and flushed) so far, and the index of the next segment to write. */
    @JvmField var appended = 0L
    @JvmField var next = 0
    /** Where each run after a #EXT-X-DISCONTINUITY starts in the output, as "segment index:byte offset;" pairs (only for what has been written): the remuxer needs them to lay the times end to end. */
    @JvmField var breaks = ""
    /** Restarts in a row in which the process ended in the middle of this download before any segment was written (auto-resume stops after 2). */
    @JvmField var crashes = 0
    /** How a transport-stream video is written: [MUX_UNDECIDED] until its first segment was looked at, [MUX_MP4] = straight into an MP4 while downloading, [MUX_RAW] = joined as it is (and converted at the end if possible). */
    @JvmField var mux = MUX_UNDECIDED
    /** One sentence for the row: why the file is what it is (see [DownloadView.note]). */
    @JvmField var note: String? = null
    /** EY-8: what it takes to find the same video again when the link is refused (see [StreamSource]). Old records have none of it and carry on as before. */
    @JvmField var masterUrl: String? = null
    @JvmField var frame: String? = null
    @JvmField var headerSets: List<Map<String, String>> = emptyList()
    /** The rendition's fingerprint (EY-11 fills and compares it); empty until then. */
    @JvmField var fp: String? = null
    @JvmField var madeAt = 0L
    @JvmField var expiresAt = 0L
    @JvmField var initDone = false
    @JvmField var total = -1L
    @JvmField var created = 0L
    @JvmField var updated = 0L
    @JvmField var finished = 0L

    fun snapshot(): StreamRec {
        val r = StreamRec(id)
        r.state = state; r.reason = reason; r.detail = detail; r.url = url; r.playlistText = playlistText; r.pageUrl = pageUrl; r.headers = headers; r.fetcher = fetcher; r.priv = priv; r.account = account
        r.meteredOk = meteredOk; r.nameStem = nameStem; r.name = name; r.mime = mime; r.destKind = destKind; r.destUri = destUri; r.estimate = estimate; r.repId = repId; r.ext = ext; r.companionId = companionId; r.parentId = parentId; r.appended = appended
        r.next = next; r.breaks = breaks; r.crashes = crashes; r.mux = mux; r.note = note; r.initDone = initDone; r.total = total; r.created = created; r.updated = updated; r.finished = finished
        r.masterUrl = masterUrl; r.frame = frame; r.headerSets = headerSets; r.fp = fp; r.madeAt = madeAt; r.expiresAt = expiresAt
        return r
    }
}

const val MUX_UNDECIDED = 0
const val MUX_MP4 = 1
const val MUX_RAW = 2

/**
 * Turns the finished file of a stream into a nicer one (MPEG-TS -> MP4). Runs on the job's supervisor thread while the download shows "Finishing"; it may take a while and may refuse
 * (return null): the stream is then simply kept as it is. The Android layer implements it with MediaExtractor + MediaMuxer.
 */
interface StreamFinisher {
    /**
     * One run of the joined file between two #EXT-X-DISCONTINUITY marks: the bytes [offset, offset + length) and the length the playlist gave it. A discontinuity means the time stamps start over
     * (a new encoder run: spliced-in advertising, a re-joined movie), so each part is read on its own and the times are laid end to end.
     */
    class Part(val offset: Long, val length: Long, val durationMs: Long)
    /** [parts] has more than one entry only when the playlist marked discontinuities; empty = the file is one run. */
    class Joined(val uri: String, val stem: String, val container: String, val size: Long, val priv: Boolean, val destKind: Int, val parts: List<Part> = emptyList()) {
        /** Set by the finisher when it returns null: one plain phrase for why the stream stays a .ts ("there is not enough free room"). */
        @Volatile var declined: String? = null
        /** VDL1: the sound the stream announces ("DTS"), null = none or not known. A converter that finds no sound in it has to decline then: it used to write a silent MP4 and the .ts, which had the sound, was deleted. */
        @Volatile var sound: String? = null
    }
    class Converted(val uri: String, val name: String, val mime: String, val size: Long)
    /** Two finished files of one video (picture and sound, as DASH keeps them) to be made one MP4. */
    class Merge(val videoUri: String, val audioUri: String, val stem: String, val size: Long, val priv: Boolean, val destKind: Int)
    fun convert(j: Joined): Converted?
    fun merge(m: Merge): Converted? = null
    /** Reads a finished MP4 back with the platform's own parser; null = it opened fine (or this finisher cannot check), else a short description of what it could not do. */
    fun verify(uri: String): String? = null
}

/** Where job records and staged segments live. The Android layer keeps them in the app's own folder; tests use a temp folder. */
interface StreamStore {
    fun loadAll(): List<StreamRec>
    fun save(r: StreamRec)
    fun delete(id: Long)
    /** The folder for this job's staged segments (created on demand). */
    fun dir(id: Long): File
}

/**
 * Downloads a segmented stream (HLS) into ONE file: several segments are fetched at once into the app's staging folder, then appended to the output strictly in playlist order (decrypting AES-128
 * on the way), so the final file is the stream, whole. Pause / resume / kill-and-resume work at segment granularity: a finished segment is never fetched twice, a half-fetched one starts over.
 * Same ports, states and notification path as the single-file [app.kestrel.core.download.Engine] (it shows in the same Downloads list). Design: research/VIDEO_DOWNLOADER.md sections 4 and 7.
 *
 * Threads: commands run on [control]; each running job has one supervisor thread (plan, checkpoints, stall watchdog, finish) and up to [Config.maxConnsPerDownload] fetch workers.
 */
class StreamEngine(
    private val fetchers: (Int) -> Fetcher?,
    private val sinks: SinkFactory,
    private val store: StreamStore,
    private val net: NetGate,
    private val control: Executor,
    private val clock: Clock = Clock.System,
    private val cfg: Config = Config(),
    private val spawner: Spawner = Spawner { name, task -> Thread(task, name).also { it.isDaemon = true; it.start() } },
    private val finisher: StreamFinisher? = null,
    /** Where unexpected failures are written down (the Android layer: logcat); the engine itself only turns them into a failed download. */
    private val log: (String, Throwable?) -> Unit = { _, _ -> },
    /** The first id handed out (the Android layer keeps these apart from the single-file engine's). */
    private val idBase: Long = 1_000_000_000L,
    /** The one speed limit of the whole app (shared with the single-file engine); 0 = none. */
    private val limiter: RateLimiter = RateLimiter(clock),
    /**
     * What happens when picture and sound (DASH) cannot be made one MP4: true (the browser) = both stay as two downloads the owner can see; false (the phone app, which works for a tablet and has
     * no row of its own for the sound) = everything is thrown away and the job fails, so the tablet does the download itself instead of receiving a picture without its sound.
     */
    private val keepApartOnMergeFailure: Boolean = true,
) {
    interface Listener { fun onChanged(id: Long) }

    private class Stopped : RuntimeException(null, null, false, false)
    /** RX3-D1: a part ran out of tries at the transport level and no byte arrived for a while: the whole download waits ([doTick] looks again with a growing pause). */
    private class Outage : RuntimeException(null, null, false, false)
    /** [restartRaw]: not a failure of the download but of the MP4 writer: the job starts over the old way (joined .ts, converted at the end if possible). */
    private class Failed(val reason: Reason, val detail: Int = 0, val restartRaw: Boolean = false, val why: String? = null) : RuntimeException(why, null, false, false)
    /** The MP4 writer broke in the middle of a segment (a bug, or data it cannot handle). */
    private class MuxBroken(why: String, cause: Throwable?) : RuntimeException(why, cause, false, false)

    private inner class Job(val rec: StreamRec) {
        @Volatile var autoResume = false   // the last run ended in the middle of this download: carry on by itself ([resumeInterrupted])
        @Volatile var stop = false
        @Volatile var stopState: DlState? = null
        @Volatile var failure: Failed? = null
        var media: Hls.Media? = null
        val staged = BitSet()
        val claimed = BitSet()
        /** Segments nobody fetched because the MP4 writer is leaving their run out (an advertisement of another format): they only move the output's pointer. */
        val skipped = BitSet()
        /** RX3-V5: "Left out 1:30 of advertising (2 breaks)" when the playlist's own markers or a foreign run were left out before they were fetched; joined to the row's note when the download finishes. */
        @Volatile var adNote: String? = null
        var stagedBytes = 0L
        var stagedCount = 0
        val inflight = AtomicLong()
        var written = 0L
        var sink: Sink? = null
        val meter = Meter()
        var alive = 0
        val responses = CopyOnWriteArrayList<FetchResponse>()
        val drain = ReentrantLock()
        val keys = HashMap<Int, ByteArray>()
        @Volatile var finalUrl: String? = null         // RVW1 V10: where the playlist read by [fetchSmall] came from after redirects
        val keysByUrl = HashMap<String, ByteArray>()   // RVW1 V1: the same key address named by many tags is fetched once
        @Volatile var lastBytesAt = 0L
        /** RX3-D1: some byte of this download arrived since this job object exists; with [StreamRec.next] and the staged parts it says "this is not a fresh download from a dead host". */
        @Volatile var gotBytes = false
        /** RX3-D1: the download is waiting out an outage: since when (0 = no outage), how many looks it has had, and when to look again. A byte arriving clears them. */
        @Volatile var outage = false
        @Volatile var outageSince = 0L
        @Volatile var outageProbes = 0
        @Volatile var resumeAt = 0L
        var lastCkpt = 0L
        var running = false             // a supervisor thread exists for this job
        /** AUD9 (K2): a picture whose bytes are all in and that only waits for its own sound job: it moves no bytes, so it does not hold one of the "at the same time" slots (with 1 slot, or another download in the second, the sound could otherwise never start). Written under lock. */
        var waitingForSound = false
        var restartAfterStop = false
        var wipeAfterStop = false
        var base = 0L                   // bytes already on the tablet when this run started (output + staged segments)
        var mux: StreamMux? = null      // the MP4 being written while the segments arrive ([MUX_MP4] jobs only)
        /** VDL1: this picture's own MP4 takes the sound of its hidden job in while both are downloaded (no merge at the end). */
        @Volatile var side = false
        var sideBytes = 0L              // bytes of the output that are that sound (counted when it was downloaded)
        var curMap = -1                 // which initialization section ([Hls.Media.inits]) the output was given last
        @Volatile var muxDirty = false  // the muxer was in the middle of a segment when something failed: its state may not be checkpointed
        var lastMuxCkpt = 0L
        @Volatile var forceRaw = false  // the MP4 writer failed once for this job: do it the old way
        @Volatile var converting = false // "Make MP4" is working on this finished download (shown as Finishing; the stored record stays COMPLETED)
        /** Workers that are trying a refused part again (guarded by [lock]): every other worker waits before it claims anything new (one connection while the server is being asked again, EY-7). */
        var recovering = 0
    }

    private val lock = Any()
    private val jobs = LinkedHashMap<Long, Job>()
    private val nextId = AtomicLong(idBase)
    private val nextPrivId = AtomicLong(-idBase)
    private val listeners = CopyOnWriteArrayList<Listener>()
    private val rnd = java.util.Random()

    fun addListener(l: Listener) { listeners.add(l) }
    private fun changed(id: Long) { for (l in listeners) try { l.onChanged(id) } catch (e: Exception) { /* a listener must not break the engine */ } }

    fun owns(id: Long): Boolean = id >= idBase || id <= -idBase

    // ================================================================================================ public API

    /** Load what the last run left behind (call once, before anything else). Interrupted jobs come back PAUSED_SYSTEM: never started by themselves. */
    fun restore() {
        val recs = store.loadAll()
        val save = ArrayList<StreamRec>()      // written after the lock is given back ([saveLock] is always taken first)
        synchronized(lock) {
            var max = idBase - 1
            for (r in recs) {
                if (r.id > max) max = r.id
                if (r.state == DlState.CANCELED) { dropLeftover(r); store.delete(r.id); continue } // a cancel that was cut off half way: neither the output nor the staging may outlive it
                val wanted = r.state == DlState.QUEUED || r.state.active || r.state == DlState.WAITING_NETWORK || r.state == DlState.PAUSED_SYSTEM
                val unclean = r.state.active // the process ended while it was working
                if (!r.state.terminal && r.state != DlState.PAUSED_USER) r.state = DlState.PAUSED_SYSTEM
                if (unclean) r.crashes++
                jobs[r.id] = Job(r).also { it.autoResume = wanted && r.crashes <= 2 }
            }
            // a sound that its picture does not name any more is in the finished file already: the app was closed between saving that row and clearing the sound away
            for (j in jobs.values.toList()) if (j.rec.parentId != 0L && jobs[j.rec.parentId]?.let { it.rec.companionId != j.rec.id } == true) { dropLeftover(j.rec); store.delete(j.rec.id); jobs.remove(j.rec.id) }
            // a sound job whose picture job is gone is an ordinary download; a picture job whose sound job is gone has no companion
            for (j in jobs.values) {
                if (j.rec.parentId != 0L && !jobs.containsKey(j.rec.parentId)) {
                    j.rec.parentId = 0L; save.add(j.rec)
                    if (j.rec.state == DlState.COMPLETED) try { publishSound(j) } catch (e: Exception) { /* the row can still be deleted */ }   // a sound job's file is not published while it has a picture
                }
                if (j.rec.companionId != 0L && !jobs.containsKey(j.rec.companionId)) { j.rec.companionId = 0L; save.add(j.rec) }
            }
            nextId.set(max + 1)
        }
        for (r in save) persist(r)
    }

    /** After [restore]: stream downloads the last run was in the middle of carry on by themselves; paused ones stay paused; a download whose restarts keep ending the process before a segment is written is left for a tap. */
    fun resumeInterrupted() = control.execute {
        val ids = synchronized(lock) { jobs.values.filter { it.autoResume && it.rec.parentId == 0L && it.rec.state == DlState.PAUSED_SYSTEM }.map { it.rec.id } }
        for (id in ids) {
            synchronized(lock) { jobs[id]?.autoResume = false }
            for (job in get(id)?.let { family(it) } ?: continue) if (synchronized(lock) { job.rec.state.let { it == DlState.PAUSED_SYSTEM || it == DlState.PAUSED_USER } }) requeue(job, wipe = false)
        }
    }

    fun enqueue(s: StreamSource): Long {
        val id = if (s.priv) nextPrivId.getAndDecrement() else nextId.getAndIncrement()
        val cid = if (s.companion != null) (if (s.priv) nextPrivId.getAndDecrement() else nextId.getAndIncrement()) else 0L
        control.execute {
            val r = newRec(id, s)
            r.companionId = cid
            persist(r)
            synchronized(lock) { jobs[id] = Job(r) }
            val c = s.companion
            if (c != null) { val cr = newRec(cid, c); cr.parentId = id; persist(cr); synchronized(lock) { jobs[cid] = Job(cr) } }
            changed(id)
            startQueued()
        }
        return id
    }

    private fun newRec(id: Long, s: StreamSource): StreamRec {
        val r = StreamRec(id)
        r.url = s.playlistUrl; r.playlistText = s.playlistText; r.pageUrl = s.pageUrl; r.headers = s.headers; r.fetcher = s.fetcher; r.priv = s.priv; r.account = s.account; r.meteredOk = s.meteredOk
        r.nameStem = FileNames.sanitize(s.nameStem.ifBlank { "video" }); r.name = r.nameStem; r.destKind = s.destKind; r.estimate = s.estimateBytes; r.repId = s.repId; r.ext = s.ext
        r.masterUrl = s.masterUrl; r.frame = s.frame; r.headerSets = s.headerSets; r.madeAt = if (s.madeAt > 0) s.madeAt else clock.now(); r.expiresAt = s.expiresAt
        r.created = clock.now(); r.updated = r.created
        if (!(s.playlistUrl.startsWith("http://", true) || s.playlistUrl.startsWith("https://", true))) { r.state = DlState.FAILED; r.reason = Reason.BAD_URL; r.finished = r.created }
        return r
    }

    /** The job and, when it has one, its hidden sound job: what the user sees as one download. */
    private fun family(job: Job): List<Job> = synchronized(lock) { listOfNotNull(job, job.rec.companionId.takeIf { it != 0L }?.let { jobs[it] }) }

    fun pause(id: Long) = control.execute {
        for (job in get(id)?.let { family(it) } ?: return@execute) {
            pauseOne(job)
        }
    }

    fun resume(id: Long) = control.execute {
        val all = get(id)?.let { family(it) } ?: return@execute
        // a sound that failed goes first: its picture, started before it, could still see the failure and stop again
        for (job in if (synchronized(lock) { all.last().rec.state == DlState.FAILED }) all.asReversed() else all) {
            val st = synchronized(lock) { job.rec.state }
            if (st == DlState.PAUSED_USER || st == DlState.PAUSED_SYSTEM || st == DlState.WAITING_NETWORK || st == DlState.FAILED || (st.active && job.stop)) requeue(job, wipe = false)
        }
    }

    /** Start again from nothing (a failed or stale job): staged segments and the partial output go. */
    fun restart(id: Long) = control.execute { for (job in get(id)?.let { family(it) } ?: return@execute) requeue(job, wipe = true) }

    fun cancel(id: Long) = control.execute {
        for (job in get(id)?.let { family(it) } ?: return@execute) {
            val st = synchronized(lock) { job.rec.state }
            if (st.terminal && st != DlState.CANCELED) { if (job.rec.parentId != 0L || job.rec.companionId != 0L) finishCancel(job); continue }
            if (synchronized(lock) { job.running }) requestStop(job, DlState.CANCELED) else finishCancel(job)
        }
    }

    /**
     * "Make MP4" on a finished stream that was kept as a .ts (a download from an older version, or a stream the MP4 writer could not take at the time): the file is read once through the MP4
     * writer into a new .mp4 and the .ts goes when that worked. The row shows "Finishing" meanwhile; the stored record stays COMPLETED, so a kill in the middle loses nothing.
     */
    fun makeMp4(id: Long) = control.execute {
        val job = get(id) ?: return@execute
        val rec = job.rec
        val ok = synchronized(lock) { rec.state == DlState.COMPLETED && !job.converting && rec.mux != MUX_MP4 && rec.destUri != null && rec.name.endsWith(".ts", true) && rec.companionId == 0L && rec.parentId == 0L }
        if (!ok) return@execute                                                    // (a download that has just completed may still be in its last bookkeeping step: that does not matter, the state says it is finished)
        synchronized(lock) { job.converting = true }
        changed(id)
        try { spawner.spawn("mp4-$id") { convertFinished(job) } }
        catch (e: Throwable) { synchronized(lock) { job.converting = false }; changed(id) }
    }

    private fun convertFinished(job: Job) {
        val rec = job.rec
        var out: Sink? = null
        var src0: Sink? = null                                                       // AUD9 R3-08: the .ts reopened for reading is closed (it held a descriptor until GC)
        var note: String? = null
        var swapped = false
        try {
            val uri = synchronized(lock) { rec.destUri } ?: return
            val src = sinks.reopen(uri, -1).also { src0 = it }
            if (src == null) { note = "Could not make an MP4: the .ts file is not there any more."; return }
            val size = src.length()
            if (size <= 0 || !src.readable) { note = "Could not make an MP4: this file cannot be read back."; return }
            val head = ByteArray(minOf(size, 384L * 1024).toInt())
            if (readFully(src, 0, head) < head.size) { note = "Could not make an MP4: the .ts file could not be read."; return }
            val why = TsToMp4.probe(head, 0, head.size)
            if (why != null) {                                                   // the MP4 writer cannot take it: the platform converter may (H.265, for one)
                val f = finisher
                val j = StreamFinisher.Joined(uri, rec.nameStem, "ts", size, rec.priv, rec.destKind, emptyList())
                j.sound = TsToMp4.soundOf(head, 0, head.size)
                try { src.close() } catch (e: Exception) { /* ignore */ }; src0 = null       // the platform converter opens the file itself
                val c = if (f != null) try { f.convert(j) } catch (e: Throwable) { log("convert failed", e); null } else null
                if (c == null) { note = "Could not make an MP4: ${j.declined ?: why}."; return }
                swap(job, uri, c.uri, c.name, c.mime, c.size, null); swapped = true
                return
            }
            val name = FileNames.sanitize(rec.nameStem + ".mp4")
            val o = sinks.create(name, "video/mp4", -1, rec.priv, rec.destKind).also { out = it }
            val sink = o
            val adapter = object : MuxOut {
                override fun write(pos: Long, b: ByteArray, off: Int, len: Int) = sink.pwrite(pos, b, off, len)
                override fun truncate(len: Long) = sink.truncate(len)
            }
            val noJournal = object : MuxJournal { override fun append(block: ByteArray) {}; override fun recover(): List<ByteArray> = emptyList(); override fun reset() {} }
            val m = TsToMp4(adapter, noJournal, { sink.sync() }, size, unitsAreMs = false)
            m.startFresh()
            // the runs between #EXT-X-DISCONTINUITY marks, as recorded while it downloaded; their weight is their length in bytes (the playlist is gone)
            val starts = ArrayList<Long>(); starts.add(0L)
            for (e in synchronized(lock) { rec.breaks }.split(';')) { val o2 = e.substringAfter(':', "").toLongOrNull() ?: continue; if (o2 > starts.last() && o2 < size) starts.add(o2) }
            val buf = ByteArray(64 * 1024)
            for ((k, from) in starts.withIndex()) {
                val to = if (k + 1 < starts.size) starts[k + 1] else size
                m.beginSegment(k, k > 0, to - from)
                var p = from
                while (p < to) {
                    val n = src.pread(p, buf, 0, minOf(buf.size.toLong(), to - p).toInt())
                    if (n <= 0) throw IOException("short read at $p")
                    m.feed(buf, 0, n); p += n
                }
                m.endSegment()
            }
            val fin = m.finish()
            sink.sync()
            val newUri = sink.publish() ?: throw SinkException(Reason.STORAGE, "no uri")
            out = null
            try { src.close() } catch (e: Exception) { /* ignore */ }; src0 = null       // before the swap deletes the .ts
            swap(job, uri, newUri, sink.displayName ?: name, "video/mp4", fin.length, fin.warning); swapped = true
        } catch (e: MuxException) { note = "Could not make an MP4: ${e.message}."
        } catch (e: SinkException) { note = if (e.reason == Reason.NO_SPACE || e.reason == Reason.STORAGE) "Could not make an MP4: there is not enough free room on the tablet." else "Could not make an MP4." ; log("make mp4: the output failed", e)
        } catch (e: Throwable) { note = "Could not make an MP4."; log("make mp4 failed", e)
        } finally {
            try { out?.discard() } catch (e: Exception) { /* ignore */ }
            try { src0?.close() } catch (e: Exception) { /* ignore */ }
            synchronized(lock) { job.converting = false; if (!swapped && note != null) rec.note = note; rec.updated = clock.now() }
            persist(rec)
            changed(rec.id)
        }
    }

    private fun swap(job: Job, oldUri: String, newUri: String, name: String, mime: String, size: Long, warning: String?) {
        val rec = job.rec
        synchronized(lock) { rec.destUri = newUri; rec.name = name; rec.mime = mime; rec.total = size; rec.appended = size; rec.mux = MUX_MP4; rec.breaks = ""; rec.note = warning }
        try { sinks.delete(oldUri) } catch (e: Exception) { /* the .ts stays next to the .mp4: harmless */ }
    }

    private fun readFully(sink: Sink, pos: Long, b: ByteArray): Int {
        var p = 0
        while (p < b.size) { val n = sink.pread(pos + p, b, p, b.size - p); if (n <= 0) break; p += n }
        return p
    }

    fun remove(id: Long, deleteFile: Boolean) = control.execute {
        val first = get(id) ?: return@execute
        val st = synchronized(lock) { first.rec.state }
        if (!st.terminal && st != DlState.PAUSED_USER && st != DlState.PAUSED_SYSTEM) return@execute
        dropSound(first.rec)
        removeOne(first, deleteFile)
    }

    /** The hidden sound job of a picture that goes for good goes with it. */
    private fun dropSound(rec: StreamRec) {
        val comp = synchronized(lock) { if (rec.companionId != 0L) jobs[rec.companionId] else null } ?: return
        if (synchronized(lock) { comp.running && !comp.rec.state.terminal }) requestStop(comp, DlState.CANCELED) else finishCancel(comp)   // (a sound that has just ended is over although its thread still runs)
    }

    private fun removeOne(job: Job, deleteFile: Boolean) {
        val rec = job.rec
        val st = synchronized(lock) { rec.state }
        if (!st.terminal && st != DlState.PAUSED_USER && st != DlState.PAUSED_SYSTEM) return
        val uri = synchronized(lock) { rec.destUri }
        if (uri != null && (deleteFile || st != DlState.COMPLETED)) try { sinks.delete(uri) } catch (e: Exception) { /* already gone */ }
        wipeStaging(job)
        dropRow(rec)
        changed(rec.id)
    }

    /** "Clear" forgets finished rows: a completed save keeps its file, a failed (or still listed cancelled) one takes its unfinished output and its staging with it. */
    fun clearFinished() = control.execute {
        for (j in snapshotJobs()) {
            val st = synchronized(lock) { j.rec.state }
            if (j.rec.parentId == 0L && (st == DlState.COMPLETED || st == DlState.FAILED || st == DlState.CANCELED)) {
                dropSound(j.rec)
                if (st != DlState.COMPLETED) dropLeftover(j.rec)
                wipeStaging(j); dropRow(j.rec); changed(j.rec.id)
            }
        }
    }

    /** Delete the unfinished output a row still points at, and the staging folder of a row that has no job in memory. Never throws. */
    private fun dropLeftover(rec: StreamRec) {
        val uri = synchronized(lock) { rec.destUri }
        if (uri != null) try { sinks.delete(uri) } catch (e: Exception) { /* already gone */ }
        try { val d = store.dir(rec.id); d.listFiles()?.forEach { it.delete() }; d.delete() } catch (e: Exception) { /* ignore */ }
    }

    fun pauseAll() = control.execute { for (j in snapshotJobs()) pauseOne(j) }
    private fun pauseOne(job: Job, to: DlState = DlState.PAUSED_USER) {
        val waits = synchronized(lock) { (job.rec.state == DlState.QUEUED || (job.rec.state == DlState.WAITING_NETWORK && !job.running)).also { if (it) { job.rec.state = to; job.resumeAt = 0L; if (job.restartAfterStop) { job.restartAfterStop = false; job.stopState = to } } } }
        if (waits) { persist(job.rec); changed(job.rec.id) } else if (synchronized(lock) { job.rec.state.let { it.active || it == DlState.WAITING_NETWORK } }) requestStop(job, to)
    }
    fun resumeAll() = control.execute { for (j in snapshotJobs()) if (synchronized(lock) { jobs[j.rec.parentId]?.rec?.state != DlState.FAILED && j.rec.state.let { it == DlState.PAUSED_USER || it == DlState.PAUSED_SYSTEM || it == DlState.WAITING_NETWORK } }) requeue(j, wipe = false) }
    /** AH3 F6: the ones that only wait stop too (a queued one used to take the place of the first that stopped); all of them carry on through [resumeInterrupted]. */
    fun pauseAllSystem() = control.execute { for (j in snapshotJobs()) pauseOne(j, DlState.PAUSED_SYSTEM) }

    /** RX3-D1: called about once a second by the download service: an outage that has lasted long enough looks again, one that lasted half an hour ends as STALLED (the staged parts stay, Retry continues). */
    fun tick() = control.execute { doTick() }
    private fun doTick() {
        val now = clock.now()
        for (j in snapshotJobs()) {
            if (synchronized(lock) { j.rec.state } != DlState.WAITING_NETWORK) continue
            val at = synchronized(lock) { j.resumeAt }
            if (at == 0L) continue                                                        // waiting because the network is off: onNetwork brings it back
            val gaveUp = synchronized(lock) { j.outageSince != 0L && now - j.outageSince >= cfg.outageGiveUpMs }
            if (gaveUp) {
                synchronized(lock) { j.resumeAt = 0L; j.outageSince = 0L; j.outageProbes = 0; j.rec.state = DlState.FAILED; j.rec.reason = Reason.STALLED; j.rec.detail = 0; j.rec.finished = now; j.rec.updated = now }
                persist(j.rec); changed(j.rec.id)
            } else if (net.online && now >= at) { synchronized(lock) { j.resumeAt = 0L }; requeue(j, wipe = false) }
        }
    }

    /** The network changed ([NetGate.online] has the new value). */
    fun onNetwork() = control.execute {
        for (j in snapshotJobs()) {
            val st = synchronized(lock) { j.rec.state }
            if (!net.online) { if (st.active) requestStop(j, DlState.WAITING_NETWORK) }
            else if (st == DlState.WAITING_NETWORK) requeue(j, wipe = false)
        }
    }

    fun views(): List<DownloadView> = synchronized(lock) { jobs.values.filter { it.rec.parentId == 0L }.map { view(it) } }
    fun view(id: Long): DownloadView? = synchronized(lock) { jobs[id]?.let { view(it) } }
    /** AUD9 R3-05: threads still working for a stream (supervisors, fetch workers, a "Make MP4"). A restart of the phone app waits for 0 before the next run opens the same files. */
    fun threadsAlive(): Int = synchronized(lock) { jobs.values.sumOf { it.alive + (if (it.running) 1 else 0) + (if (it.converting) 1 else 0) } }

    fun needsService(): Boolean = synchronized(lock) { jobs.values.any { val s = it.rec.state; s == DlState.QUEUED || s.active || s == DlState.WAITING_NETWORK || it.converting } }
    fun counts(): IntArray = synchronized(lock) {
        var running = 0; var queued = 0; var paused = 0
        for (j in jobs.values) if (j.rec.parentId == 0L) when (if (j.converting) DlState.VERIFYING else j.rec.state) { DlState.RUNNING, DlState.STARTING, DlState.VERIFYING -> running++; DlState.QUEUED -> queued++; DlState.PAUSED_USER, DlState.PAUSED_SYSTEM, DlState.WAITING_NETWORK -> paused++; else -> {} }
        intArrayOf(running, queued, paused)
    }

    // ================================================================================================ control thread

    private fun get(id: Long): Job? = synchronized(lock) { jobs[id] }
    private fun snapshotJobs(): List<Job> = synchronized(lock) { jobs.values.toList() }
    /** Ids of jobs that were removed on purpose (a pair's merged-away sound, a cancelled or cleared download): a late checkpoint of such a job must not write its row back. Ids are never reused. */
    private val dropped = HashSet<Long>()

    /**
     * AH3 F5: one record is written at a time. The copy was taken under [lock] but saved outside it, from the control thread and the segment writers at once, through one temporary file per download: a torn or an older
     * record could win. Order: always [saveLock], then [lock]; never call [persist] or [dropRow] while holding [lock].
     */
    private val saveLock = Any()

    private fun persist(r: StreamRec): Unit = synchronized(saveLock) {
        if (r.priv) return
        // AUD9 (K16): the copy is taken under the lock the segment writer holds while it moves `next` and `appended`, so a saved record never pairs one with the other's old value
        val snap = synchronized(lock) { if (r.id in dropped) null else r.snapshot() } ?: return
        try { store.save(snap) } catch (e: Exception) { /* the next checkpoint retries */ }
    }

    /** The job and its stored record go together. */
    private fun dropRow(rec: StreamRec) = synchronized(saveLock) {
        synchronized(lock) { jobs.remove(rec.id); dropped.add(rec.id) }
        if (!rec.priv) store.delete(rec.id)
    }

    private fun startQueued() {
        val go = ArrayList<Job>()
        synchronized(lock) {
            var active = jobs.values.count { it.rec.state.active && !it.waitingForSound }
            for (j in jobs.values.sortedBy { it.rec.created }) {
                if (active >= cfg.maxActive) break
                if (j.rec.state == DlState.QUEUED && !j.running && j.stopState == null) { j.rec.state = DlState.STARTING; j.running = true; go.add(j); active++ }
            }
        }
        for (j in go) { changed(j.rec.id); spawn(j) }
    }

    private fun requeue(job: Job, wipe: Boolean) {
        val busy: Boolean
        synchronized(lock) {
            job.rec.reason = Reason.NONE; job.rec.detail = 0
            busy = job.running
            if (!busy && wipe) resetProgress(job)
            job.rec.state = DlState.QUEUED
            if (busy) { job.restartAfterStop = true; job.wipeAfterStop = wipe; job.stop = true }
        }
        if (!busy && wipe) { wipeStaging(job); persist(job.rec) }
        changed(job.rec.id)
        if (!busy) startQueued()
    }

    private fun resetProgress(job: Job) {
        val r = job.rec
        try { job.sink?.discard() } catch (e: Exception) { /* ignore */ }
        if (job.sink == null) r.destUri?.let { try { sinks.delete(it) } catch (e: Exception) { /* ignore */ } }
        job.sink = null; job.media = null; job.staged.clear(); job.claimed.clear(); job.stagedBytes = 0; job.stagedCount = 0; job.inflight.set(0); job.written = 0; job.keys.clear()
        job.mux = null; job.muxDirty = false; job.side = false; job.sideBytes = 0; job.curMap = -1
        r.destUri = null; r.appended = 0; r.next = 0; r.breaks = ""; r.initDone = false; r.total = -1; r.mux = MUX_UNDECIDED; r.note = null
    }

    private fun requestStop(job: Job, to: DlState) {
        synchronized(lock) {
            if (!job.running) return
            job.stopState = to; job.stop = true
            for (resp in job.responses) try { resp.abort() } catch (e: Exception) { /* ignore */ }
        }
    }

    private fun finishCancel(job: Job) {
        val rec = job.rec
        val uri = synchronized(lock) { rec.destUri }
        try { job.sink?.discard() } catch (e: Exception) { /* ignore */ }
        if (job.sink == null && uri != null) try { sinks.delete(uri) } catch (e: Exception) { /* ignore */ }
        wipeStaging(job)
        dropRow(rec)
        changed(rec.id)
    }

    private fun wipeStaging(job: Job) {
        try { val d = store.dir(job.rec.id); d.listFiles()?.forEach { it.delete() }; d.delete() } catch (e: Exception) { /* ignore */ }
    }

    // ================================================================================================ the supervisor (one thread per running job)

    private fun spawn(job: Job) {
        try { spawner.spawn("stream-${job.rec.id}") { supervise(job) } }
        catch (e: Throwable) { synchronized(lock) { job.running = false; job.rec.state = DlState.FAILED; job.rec.reason = Reason.STORAGE }; persist(job.rec); changed(job.rec.id) }
    }

    private fun supervise(job: Job) {
        val rec = job.rec
        var outcome: DlState = DlState.RUNNING
        try {
            prepare(job)
            if (job.stop) throw Stopped()
            synchronized(lock) { rec.state = DlState.RUNNING; job.lastBytesAt = clock.now(); job.lastCkpt = clock.now(); job.meter.reset() }
            changed(rec.id)
            val n = synchronized(lock) { job.media!!.segments.size }
            drain(job, synchronized(lock) { job.media!! })                       // segments already staged (the first one was fetched to look at it; an earlier run left others) are appended before anything else: a stream whose segments are ALL staged has no worker that would do it
            val workers = ArrayList<Thread>()
            val want = maxOf(1, minOf(if (rec.parentId != 0L) minOf(2, cfg.maxConnsPerDownload) else cfg.maxConnsPerDownload, n - rec.next))
            for (i in 0 until want) { synchronized(lock) { job.alive++ }; workers.add(spawner.spawn("stream-${rec.id}-w$i") { try { worker(job) } finally { synchronized(lock) { job.alive-- } } }) }
            while (true) {
                val alive = synchronized(lock) { job.alive }
                if (alive == 0) break
                try { Thread.sleep(250) } catch (e: InterruptedException) { /* woken to look again */ }
                val now = clock.now()
                if (job.failure == null && !job.stop && now - job.lastBytesAt > cfg.stallMs && alive > 0) { // no bytes for a long time: cut the sockets, the workers retry
                    job.lastBytesAt = now
                    for (resp in job.responses) try { resp.abort() } catch (e: Exception) { /* ignore */ }
                }
                if (now - job.lastCkpt >= cfg.checkpointMs && !job.stop) checkpoint(job)
                companionFailure(job)?.let { f -> synchronized(lock) { if (job.failure == null) job.failure = f; job.stop = true; for (r in job.responses) try { r.abort() } catch (e: Exception) { /* ignore */ } } }
                changed(rec.id)
            }
            job.failure?.let { throw it }
            if (job.stop) throw Stopped()
            outcome = finish(job)
        } catch (e: Stopped) {
            outcome = synchronized(lock) { if (job.restartAfterStop) DlState.QUEUED else job.stopState ?: DlState.PAUSED_SYSTEM }
        } catch (e: Failed) {
            if (e.restartRaw) {                                                 // the MP4 writer gave up: start this download over the old way, nothing is lost but the time
                outcome = DlState.QUEUED
                synchronized(lock) { job.forceRaw = true; job.restartAfterStop = true; job.wipeAfterStop = true }
                log("stream ${rec.id}: the MP4 writer failed (${e.why}), starting over as a .ts", null)
            } else {
                outcome = DlState.FAILED
                synchronized(lock) { rec.reason = e.reason; rec.detail = e.detail }
                log("stream ${rec.id} failed: ${e.reason} ${e.detail}", null)
            }
        } catch (e: MuxBroken) {
            outcome = DlState.QUEUED
            synchronized(lock) { job.forceRaw = true; job.restartAfterStop = true; job.wipeAfterStop = true }
            log("stream ${rec.id}: the MP4 writer failed, starting over as a .ts", e)
        } catch (e: SinkException) {
            outcome = DlState.FAILED
            synchronized(lock) { rec.reason = e.reason }
            log("stream ${rec.id}: the output failed (${e.reason})", e)
        } catch (e: Throwable) {
            outcome = DlState.FAILED
            synchronized(lock) { rec.reason = Reason.STORAGE }
            log("stream ${rec.id}: unexpected failure", e)
        }
        settle(job, outcome)
    }

    /** The job's supervisor is done: record where it ended, free what is not needed, and look at the queue. */
    private fun settle(job: Job, ended: DlState) {
        val rec = job.rec
        var outcome = ended
        // a stopped job keeps its progress: flush the output so the checkpoint is true (and, for an MP4 being written, the journal too, unless the muxer was cut off in the middle of a segment: then the last checkpoint stands)
        if (outcome != DlState.COMPLETED && outcome != DlState.CANCELED) {
            val m = job.mux
            if (m != null && !job.muxDirty && !job.wipeAfterStop) try { job.drain.lock(); try { m.checkpoint(synchronized(lock) { rec.next }) } finally { job.drain.unlock() } } catch (e: Exception) { /* the last checkpoint still stands */ }
            else try { job.sink?.sync() } catch (e: Exception) { /* the last checkpoint still stands */ }
        }
        if (outcome != DlState.COMPLETED) job.mux = null                    // a new muxer is rebuilt from the journal when the job runs again
        control.execute {
            synchronized(lock) {
                // what was asked for while the job was stopping (its last sync can take a second) counts too
                if (outcome == DlState.COMPLETED) { if (rec.parentId != 0L && !jobs.containsKey(rec.parentId)) outcome = DlState.CANCELED }     // a hidden sound that was done just when its picture was cancelled
                else if (job.stopState == DlState.CANCELED) outcome = DlState.CANCELED
                else if (job.restartAfterStop && outcome != DlState.CANCELED) { outcome = DlState.QUEUED; rec.reason = Reason.NONE; rec.detail = 0 }
                else if (outcome == DlState.WAITING_NETWORK && !job.outage && net.online) outcome = DlState.QUEUED      // the network came back while it was stopping
                job.running = false; job.stop = false; job.stopState = null; job.failure = null; job.restartAfterStop = false
            }
            if (outcome == DlState.CANCELED || (outcome == DlState.FAILED && !keepApartOnMergeFailure)) { dropSound(rec); synchronized(lock) { rec.companionId = 0L } }
            // VDL1: a picture that failed (a link that ran out, no room, a long outage) can be tried again, and its sound has to be there then: it stops and waits. It used to be thrown away, and "Retry" saved a silent video.
            else if (outcome == DlState.FAILED && rec.companionId != 0L) synchronized(lock) { jobs[rec.companionId] }?.let { comp ->
                if (synchronized(lock) { comp.running }) requestStop(comp, DlState.PAUSED_SYSTEM)
                else if (synchronized(lock) { comp.rec.state == DlState.QUEUED || comp.rec.state == DlState.WAITING_NETWORK }) { synchronized(lock) { comp.rec.state = DlState.PAUSED_SYSTEM }; persist(comp.rec) }
            }
            when (outcome) {
                DlState.CANCELED -> { finishCancel(job); startQueued(); return@execute }
                DlState.COMPLETED -> {}
                DlState.QUEUED -> {
                    val wipe = synchronized(lock) { val w = job.wipeAfterStop; job.wipeAfterStop = false; rec.state = DlState.QUEUED; w }
                    if (wipe) { synchronized(lock) { resetProgress(job) }; wipeStaging(job) }
                }
                else -> synchronized(lock) {
                    rec.state = outcome; if (outcome == DlState.FAILED) rec.finished = clock.now()
                    if (outcome == DlState.WAITING_NETWORK && job.outage) {          // RX3-D1: look again after a growing pause (10 s doubling to 60 s), give up after 30 minutes without a byte
                        val now = clock.now()
                        if (job.outageSince == 0L) job.outageSince = now
                        job.outageProbes++
                        job.resumeAt = now + Backoff.delayMs(job.outageProbes - 1, cfg.outageBaseMs, cfg.outageCapMs, 0L, rnd)
                    }
                    job.outage = false
                }
            }
            synchronized(lock) { rec.updated = clock.now() }
            persist(rec)
            changed(rec.id)
            startQueued()
        }
    }

    /** Read the playlist, make the plan, open (or reopen) the output, find what an earlier run already staged, and write the init section. */
    private fun prepare(job: Job) {
        val rec = job.rec
        val fetcher = fetchers(rec.fetcher) ?: fetchers(0) ?: throw Failed(Reason.NETWORK)
        if (synchronized(lock) { job.media == null }) {
            var text = synchronized(lock) { rec.playlistText }
            if (text == null) {
                if (!net.online) throw Stopped().also { synchronized(lock) { job.stopState = DlState.WAITING_NETWORK } }
                text = readText(job, fetcher, rec.url)
            }
            val base = if (rec.playlistText == null) job.finalUrl ?: rec.url else rec.url   // RVW1 V10: relative addresses resolve against where a playlist we read ourselves came from
            val media: Hls.Media = if (text.trimStart('\uFEFF', ' ', '\n', '\r', '\t').startsWith("<")) {
                val man = Dash.parse(text, base) ?: throw Failed(Reason.BAD_PLAYLIST)
                when (man.problem) { Hls.Problem.LIVE -> throw Failed(Reason.LIVE); Hls.Problem.DRM -> throw Failed(Reason.DRM); Hls.Problem.UNSUPPORTED -> throw Failed(Reason.UNSUPPORTED); else -> {} }
                val rep = man.reps.firstOrNull { it.id == (rec.repId ?: it.id) } ?: throw Failed(Reason.BAD_PLAYLIST)
                rep.media ?: throw Failed(Reason.UNSUPPORTED)
            } else (Hls.parse(text, base) as? Hls.MediaPlaylist ?: throw Failed(Reason.BAD_PLAYLIST)).media
            when (media.problem) {
                Hls.Problem.LIVE -> throw Failed(Reason.LIVE)
                Hls.Problem.DRM -> throw Failed(Reason.DRM)
                Hls.Problem.SAMPLE_AES, Hls.Problem.UNSUPPORTED -> throw Failed(Reason.UNSUPPORTED)
                Hls.Problem.EMPTY -> throw Failed(Reason.BAD_PLAYLIST)
                null -> {}
            }
            // RX3-V5: advertising the playlist itself gives away (its own markers, a run from another source) is never fetched: the set of skipped segments is filled before the first request
            val ads = AdRuns.find(media)
            val effective = AdRuns.withBreaks(media, ads)
            synchronized(lock) {
                job.media = effective
                job.adNote = AdRuns.note(ads)
                for (r in ads.ranges) job.skipped.set(r.first, r.last + 1)
                rec.playlistText = text
                if (effective.exactBytes >= 0) rec.estimate = effective.exactBytes
            }
        }
        val media = synchronized(lock) { job.media!! }
        val dir = store.dir(rec.id)
        if (media.container == "ts" && rec.ext == null || media.container == "mp4" || media.container == "m4a") decideMux(job, media, fetcher, dir)
        // a pair begun by an older version ("... (picture).mp4") is finished the way it was begun
        job.side = synchronized(lock) { rec.mux == MUX_MP4 && rec.companionId != 0L && jobs.containsKey(rec.companionId) && !(rec.destUri != null && rec.name.contains(PICTURE_HALF)) }
        if (job.side) soundThere(synchronized(lock) { jobs[rec.companionId] })
        // the output
        var sink: Sink? = null
        val uri = synchronized(lock) { rec.destUri }
        if (uri != null) sink = try { sinks.reopen(uri, -1) } catch (e: Exception) { null }
        var reopened = false
        if (sink == null) {
            synchronized(lock) { rec.appended = 0; rec.next = 0; rec.breaks = ""; rec.initDone = false; job.written = 0; rec.destUri = null } // the output is gone: the pointer starts over (staged segments are still good)
            applyName(job, media)                                                 // AH3 F11: only for a new file: a resumed one keeps the name the storage gave it ("film (1).mp4")
            sink = sinks.create(rec.name, rec.mime, -1, rec.priv, rec.destKind)
            synchronized(lock) { rec.destUri = sink.uri; sink.displayName?.let { rec.name = it } }
        } else { reopened = true; synchronized(lock) { job.written = rec.appended } }
        if (synchronized(lock) { rec.mux } == MUX_MP4) startMux(job, media, sink, dir, reopened)
        scanStaged(job, media, dir) // what an earlier run left in the staging folder
        synchronized(lock) { job.sink = sink }
        persist(rec)
        // fragmented MP4 that is joined as it comes: the init section comes first (the MP4 writer is given it with the first segment that needs it)
        if (synchronized(lock) { rec.mux } != MUX_MP4 && media.inits.isNotEmpty()) {
            val first = synchronized(lock) { if (rec.next > 0) rec.next - 1 else job.skipped.nextClearBit(0) }.coerceAtMost(media.segments.size - 1)
            job.curMap = media.segments[first].map
            if (!synchronized(lock) { rec.initDone }) {
                val b = initBytes(job, media, job.curMap, dir)
                sink.pwrite(synchronized(lock) { job.written }, b, 0, b.size)
                synchronized(lock) { job.written += b.size; rec.initDone = true; rec.appended = job.written }
            }
        }
        synchronized(lock) { job.base = job.written - job.sideBytes + job.stagedBytes; job.inflight.set(0) }
    }

    /** An initialization section (EXT-X-MAP), decrypted; fetched once and kept with the staged segments until the download is over (a playlist may come back to it, and a restarted download needs it again). */
    private fun initBytes(job: Job, media: Hls.Media, k: Int, dir: File): ByteArray {
        val init = media.inits[k.coerceIn(0, media.inits.size - 1)]
        val f = File(dir, "init-$k.seg")
        if (!f.isFile) {
            if (!net.online) throw Stopped().also { synchronized(lock) { job.stopState = DlState.WAITING_NETWORK } }
            val fetcher = fetchers(job.rec.fetcher) ?: fetchers(0) ?: throw Failed(Reason.NETWORK)
            val raw = File(dir, "init-$k.raw")
            fetchTo(job, fetcher, init.url, init.from, if (init.len >= 0) init.from + init.len - 1 else -1, raw, count = false)
            if (raw.length() > MAX_INIT) throw Failed(Reason.UNSUPPORTED)
            if (init.key >= 0 && init.key < media.keys.size) decryptInit(job, media, init, raw)   // RVW2 V11
            if (!raw.renameTo(f)) throw SinkException(Reason.STORAGE, "could not keep the init section")
        }
        return try { f.readBytes() } catch (e: IOException) { throw SinkException(Reason.STORAGE, "could not read the init section", e) }
    }

    /**
     * RVW2 V11: an EXT-X-KEY before the EXT-X-MAP encrypts the initialization section too (AES-128, the tag's IV; RFC 8216 4.3.2.5). It was written to the file as it came, so the saved fMP4 began with cipher text and no
     * player could open it. An init section is small (a few KB): it is decrypted in memory and the file replaced. A section that is not a multiple of 16 bytes is left as it is (not encrypted after all).
     */
    private fun decryptInit(job: Job, media: Hls.Media, init: Hls.Init, f: File) {
        if (f.length() <= 0 || f.length() > 4L * 1024 * 1024 || f.length() % 16 != 0L) return
        val key = keyBytes(job, media, init.key)
        val iv = media.keys[init.key].iv ?: Hls.sequenceIv(media.segments.firstOrNull()?.seq ?: 0L)
        val plain = try {
            val c = Cipher.getInstance("AES/CBC/PKCS5Padding")
            c.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(iv))
            c.doFinal(f.readBytes())
        } catch (e: Exception) { throw Failed(Reason.UNSUPPORTED) }
        f.writeBytes(plain)
    }

    /** The file of a finished hidden sound is not published: Android clears such files away after about a week, and a file manager can delete it. Then the sound is fetched again. */
    private fun soundThere(c: Job?) {
        if (c == null || !synchronized(lock) { c.rec.state == DlState.COMPLETED && c.sink == null && !c.running }) return
        val s = synchronized(lock) { c.rec.destUri }?.let { try { sinks.reopen(it, -1) } catch (e: Exception) { null } }
        synchronized(lock) { if (s != null) c.sink = s else { resetProgress(c); c.rec.state = DlState.QUEUED } }
        if (s == null) { persist(c.rec); control.execute { startQueued() } }
    }

    private fun applyName(job: Job, media: Hls.Media) {
        val rec = job.rec
        synchronized(lock) {
            val ext = rec.ext ?: (if (rec.mux == MUX_MP4 && media.container == "ts") "mp4" else media.container)
            rec.name = FileNames.sanitize((if (rec.companionId != 0L && !job.side) rec.nameStem + " (picture)" else rec.nameStem) + "." + ext) // the picture half of a pair that is merged at the end is a stepping stone: the merged file gets the clean name
            rec.mime = when (ext) { "mp4" -> "video/mp4"; "webm" -> "video/webm"; "aac" -> "audio/aac"; "mp3" -> "audio/mpeg"; "m4a" -> "audio/mp4"; else -> "video/mp2t" }
        }
    }

    /**
     * A video is written straight into a plain MP4 while it downloads: a transport stream when its first segment holds H.264 or H.265 (and sound an MP4 can hold, or none), fragmented MP4 whatever its codecs. No joined file, no
     * second copy, no wait at the end. Anything else (or a download that already began the old way) keeps the joined path; for a transport stream the row's note says why.
     */
    private fun decideMux(job: Job, media: Hls.Media, fetcher: Fetcher, dir: File) {
        val rec = job.rec
        val ts = media.container == "ts"
        if (synchronized(lock) { rec.parentId != 0L }) {
            if (media.inits.isNotEmpty() && synchronized(lock) { rec.mux == MUX_UNDECIDED }) { val h = initBytes(job, media, media.segments[synchronized(lock) { job.skipped.nextClearBit(0) }.coerceAtMost(media.segments.size - 1)].map, dir); if (FragToMp4.probe(h, 0, h.size).init?.drm == true) throw Failed(Reason.DRM) }
            synchronized(lock) { if (rec.mux == MUX_UNDECIDED) rec.mux = MUX_RAW }; return
        }   // a hidden sound job: the picture's writer reads it as it comes ([SideTrack])
        if (synchronized(lock) { rec.mux != MUX_UNDECIDED || job.forceRaw }) {
            if (job.forceRaw) synchronized(lock) { rec.mux = MUX_RAW; if (ts) rec.note = "Kept as a .ts file because the MP4 writer could not handle this stream." }
            return
        }
        if ((ts && !cfg.directMp4) || synchronized(lock) { rec.next > 0 || rec.destUri != null }) { synchronized(lock) { rec.mux = MUX_RAW }; return }   // a download from an older version, or the switch is off
        val idx = synchronized(lock) { job.skipped.nextClearBit(0) }.let { if (it < media.segments.size) it else 0 }
        val seg = media.segments[idx]
        val why: String? = if (ts) {
            try { headOf(job, media, idx, fetcher, dir).let { TsToMp4.probe(it, 0, it.size) } } catch (e: IOException) { "the first part of the stream could not be read back" }
        } else {
            val head = try { if (media.inits.isNotEmpty()) initBytes(job, media, seg.map, dir) else headOf(job, media, idx, fetcher, dir) } catch (e: IOException) { ByteArray(0) }
            val p = FragToMp4.probe(head, 0, head.size)
            if (p.init?.drm == true) throw Failed(Reason.DRM)                      // the site's player gets its keys elsewhere: a file of it could never be played, so nothing is saved
            p.problem
        }
        synchronized(lock) {
            if (why == null) { rec.mux = MUX_MP4; rec.note = null }
            else { rec.mux = MUX_RAW; if (ts) rec.note = "Kept as a .ts file because $why." }
        }
        if (why != null) log("stream ${rec.id}: joined as it comes: $why", null)
        persist(rec)
    }

    /** The first bytes of segment [idx], decrypted: of its staged file (fetched now if need be), or, when the whole video is ONE segment, of a small request of its own (the segment itself is then fetched with its progress shown). */
    private fun headOf(job: Job, media: Hls.Media, idx: Int, fetcher: Fetcher, dir: File): ByteArray {
        val seg = media.segments[idx]
        val ts = media.container == "ts"
        var f = File(dir, "$idx.seg")
        val whole = !ts && media.segments.size == 1 && seg.key < 0 && !f.isFile
        if (whole) f = File(dir, "head.seg")
        if (!f.isFile) {
            if (!net.online) throw Stopped().also { synchronized(lock) { job.stopState = DlState.WAITING_NETWORK } }
            if (whole) { val from = maxOf(0L, seg.from); fetchTo(job, fetcher, seg.url, from, from + PROBE_BYTES - 1, f, count = false) }
            else fetchTo(job, fetcher, seg.url, seg.from, if (seg.len >= 0) seg.from + seg.len - 1 else -1, f, count = true)
        }
        val n = minOf(f.length(), PROBE_BYTES).toInt()
        val buf = ByteArray(n)
        FileInputStream(f).use { input -> var p = 0; while (p < n) { val r = input.read(buf, p, n - p); if (r < 0) break; p += r } }
        val skip = if (seg.key >= 0) SegmentPrefix.imageLength(buf, n, ts = false) else SegmentPrefix.length(buf, n, ts = ts) // a picture header in front of the part (a part named ".jpg"): not media
        if (seg.key < 0) return buf.copyOfRange(skip, n)
        val c = Cipher.getInstance("AES/CBC/NoPadding")
        try { c.init(Cipher.DECRYPT_MODE, SecretKeySpec(keyBytes(job, media, seg.key), "AES"), IvParameterSpec(media.keys[seg.key].iv ?: Hls.sequenceIv(seg.seq))) } catch (e: Exception) { if (e is Failed || e is Stopped) throw e; throw Failed(Reason.UNSUPPORTED) }
        return c.update(buf, skip, (n - skip) and 15.inv()) ?: ByteArray(0)
    }

    /** MP4 mode: the muxer over the output, its journal next to the staged segments; a restarted job is brought back to its last checkpoint. */
    private fun startMux(job: Job, media: Hls.Media, sink: Sink, dir: File, reopened: Boolean) {
        val rec = job.rec
        val out = object : MuxOut {
            override fun write(pos: Long, b: ByteArray, off: Int, len: Int) = sink.pwrite(pos, b, off, len)
            override fun truncate(len: Long) = sink.truncate(len)
        }
        val side = if (job.side) synchronized(lock) { jobs[rec.companionId] }?.let { CompanionSound(it) } else null
        val journal = FileMuxJournal(File(dir, "mux.jnl"))
        fun writer(): StreamMux = if (media.container == "ts") TsToMp4(out, journal, { sink.sync() }, media.durationMs, side = side, pictureRuns = runsOf(job, media))
                                  else FragToMp4(out, journal, { sink.sync() }, media.durationMs, side = side, pictureRuns = runsOf(job, media))
        var m = writer()
        val next = if (reopened) m.recover() else null
        if (next == null) { if (reopened) m = writer(); m.startFresh(); synchronized(lock) { rec.next = 0; rec.appended = m.position; job.written = m.position; rec.breaks = "" } }
        else synchronized(lock) { rec.next = next; rec.appended = m.position; job.written = m.position }  // the journal knows better than the saved record: it is written first
        job.mux = m; job.muxDirty = false; job.lastMuxCkpt = clock.now(); job.curMap = -1
        synchronized(lock) { job.sideBytes = m.sideBytes }
    }

    /** How many runs (separated by #EXT-X-DISCONTINUITY) of a playlist are downloaded. */
    private fun runsOf(job: Job, media: Hls.Media): Int = synchronized(lock) {
        var n = 0; var first = true
        for (i in media.segments.indices) { if (job.skipped.get(i)) continue; if (first || media.segments[i].discontinuity) n++; first = false }
        n
    }

    /** The bytes a picture's hidden sound job has written so far ([SideSource]). Its file is not published while it has a picture, so it stays open here; after a restart it is opened again. */
    private inner class CompanionSound(private val comp: Job) : SideSource {
        private var seenBreaks = ""; private var offsets = LongArray(0)
        private fun done() = comp.rec.state == DlState.COMPLETED
        override val epoch: Any? get() = synchronized(lock) { comp.rec.destUri }
        override val length: Long get() = synchronized(lock) { if (done()) comp.rec.appended else if (comp.sink != null) comp.written else 0L }
        override val runs: Int get() = synchronized(lock) { val m = comp.media; if (m != null) runsOf(comp, m) else if (done()) comp.rec.breaks.count { it == ';' } + 1 else -1 }
        override fun breaks(): LongArray {
            val b = synchronized(lock) { comp.rec.breaks }
            if (b !== seenBreaks) { seenBreaks = b; offsets = b.split(';').mapNotNull { it.substringAfter(':', "").toLongOrNull() }.toLongArray() }
            return offsets
        }
        override fun read(pos: Long, b: ByteArray, off: Int, len: Int): Int {
            var s = synchronized(lock) { comp.sink }
            if (s == null) {
                val uri = synchronized(lock) { if (done()) comp.rec.destUri else null } ?: return -1
                s = try { sinks.reopen(uri, -1) } catch (e: Exception) { null } ?: return -1
                synchronized(lock) { if (comp.sink == null) comp.sink = s }
            }
            return try { s.pread(pos, b, off, len) } catch (e: Exception) { -1 }
        }
    }

    private fun scanStaged(job: Job, media: Hls.Media, dir: File) = synchronized(lock) {
        job.staged.clear(); job.claimed.clear(); job.stagedBytes = 0; job.stagedCount = 0
        for (i in job.rec.next until media.segments.size) {
            val f = File(dir, "$i.seg")
            if (f.isFile) { job.staged.set(i); job.stagedBytes += f.length(); job.stagedCount++ } else File(dir, "$i.part").let { pf -> if (pf.length() < RESUME_MIN) pf.delete() }   // RVW2 V4: a big part is kept: the next try continues it
        }
    }

    private fun readText(job: Job, fetcher: Fetcher, url: String): String = fetchSmall(job, fetcher, url, 8 * 1024 * 1024, Reason.BAD_PLAYLIST).toString(Charsets.UTF_8)

    /**
     * RVW1 V1 (research/REVIEW_2026-11-20_DOWNLOAD.md): a playlist or an AES key is read with the patience a segment has. It used to be ONE try: only the lowest-quality variant arrives with its text, so every other
     * variant, every separate-audio rendition and every key started with a read of its own, and a single reset, timeout, 429 or 5xx failed the whole job (a FetchException is no IOException and a Retry is no Failed, so
     * both fell through to "Could not write the file"). Refusals that cannot get better (TLS, a bad or local address, 4xx) fail at once with their own reason; the rest are tried [MAX_TRIES] times with the segment back-off
     * and the server's own Retry-After (bounded). [limit] is the most a good answer can be: more than that fails with [tooBig] without being kept.
     */
    private fun fetchSmall(job: Job, fetcher: Fetcher, url: String, limit: Int, tooBig: Reason): ByteArray {
        var tries = 0
        while (true) {
            if (job.stop) throw Stopped()
            var resp: FetchResponse? = null
            try {
                resp = open(job, fetcher, FetchRequest(url, -1, -1, null, job.rec.headers, priv = job.rec.priv, account = job.rec.account))
                if (resp.status !in 200..299) throw statusFailure(resp.status, resp)
                job.finalUrl = resp.finalUrl.takeIf { it.isNotEmpty() }
                val body = resp.body ?: throw Failed(Reason.BAD_PLAYLIST)
                val out = java.io.ByteArrayOutputStream()
                val buf = ByteArray(minOf(16 * 1024, limit + 1))
                while (true) { if (job.stop) throw Stopped(); val r = body.read(buf); if (r < 0) break; out.write(buf, 0, r); if (out.size() > limit) throw Failed(tooBig) }
                return out.toByteArray()
            } catch (e: FetchException) {
                if (job.stop) throw Stopped()
                when (e.kind) {
                    FetchException.Kind.TLS -> throw Failed(Reason.TLS)
                    FetchException.Kind.LOCAL_NET -> throw Failed(Reason.LOCAL_NET)
                    FetchException.Kind.INSECURE_REDIRECT -> throw Failed(Reason.INSECURE_REDIRECT)
                    FetchException.Kind.BAD_URL -> throw Failed(Reason.BAD_URL)
                    FetchException.Kind.ACCOUNT_GONE -> throw Failed(Reason.ACCOUNT_GONE)
                    else -> {}
                }
                if (++tries >= MAX_TRIES) throw Failed(Reason.NETWORK)
                backoff(job, tries)
            } catch (e: Retry) {
                if (job.stop) throw Stopped()
                if (++tries >= MAX_TRIES) throw Failed(if (e.status > 0) Reason.HTTP else Reason.NETWORK, e.status)
                backoff(job, tries, e.retryAfterMs)
            } catch (e: IOException) {
                if (job.stop) throw Stopped()
                if (++tries >= MAX_TRIES) throw Failed(Reason.NETWORK)
                backoff(job, tries)
            } finally { if (resp != null) { job.responses.remove(resp); try { resp.close() } catch (e: Exception) { /* ignore */ } } }
        }
    }

    private fun finish(job: Job): DlState {
        val rec = job.rec
        synchronized(lock) { rec.state = DlState.VERIFYING }
        changed(rec.id)
        val sink = job.sink ?: throw SinkException(Reason.STORAGE, "no file")
        if (synchronized(lock) { rec.next != job.media!!.segments.size }) throw SinkException(Reason.STORAGE, "stream incomplete")
        val mux = job.mux
        val comp: Job? = synchronized(lock) { if (rec.companionId != 0L) jobs[rec.companionId] else null }
        val side = mux != null && comp != null && job.side                       // the sound goes into this file: the rest of it is laid in before the index is written
        if (side) waitForSound(job, comp!!)
        if (mux != null) {                                                      // the MP4 is already in the file: only its index (the moov) is left to write
            try { mux.checkpoint(synchronized(lock) { rec.next }) } catch (e: IOException) { /* the last checkpoint still stands */ }   // a kill from here on costs no second download
            try { val fin = mux.finish(); synchronized(lock) { job.written = fin.length; rec.note = fin.warning } }
            catch (e: MuxException) { job.muxDirty = true; throw Failed(Reason.UNSUPPORTED, 0, restartRaw = true, why = e.message) }
            catch (e: RuntimeException) { job.muxDirty = true; throw Failed(Reason.UNSUPPORTED, 0, restartRaw = true, why = e.toString()) }
            job.mux = null
        }
        val sounds = side && mux!!.soundFrames > 0 && mux.sideComplete
        sink.sync()
        if (rec.parentId != 0L) { if (synchronized(lock) { jobs.containsKey(rec.parentId) }) return hiddenDone(job); synchronized(lock) { job.stopState = DlState.CANCELED }; throw Stopped() }   // its picture was cancelled meanwhile
        // a picture whose sound is a job of its own waits for it before anything is published
        if (comp != null && !side) waitForSound(job, comp)
        val media = synchronized(lock) { job.media!! }
        val fragmented = media.container == "mp4" || media.container == "m4a"
        val tsSound = if (mux == null && media.container == "ts" && finisher != null && sink.readable) ByteArray(minOf(PROBE_BYTES, maxOf(0L, job.written)).toInt()).let { h -> TsToMp4.soundOf(h, 0, readFully(sink, 0, h)) } else null
        if (mux == null && fragmented) addIndex(job, sink)
        if (synchronized(lock) { job.stopState == DlState.CANCELED }) throw Stopped()     // cancelled while the index was written: its sound is gone already, so what is here may lack the end of it
        val uri = sink.publish()
        synchronized(lock) { rec.destUri = uri ?: rec.destUri; job.sink = null }
        if (mux != null && mux.pictures > 0) {                                                 // what the file is like when that matters to the owner
            val say = when {
                comp == null && mux.soundFrames == 0 -> "This stream has no sound in it."
                mux.soundCodec in DOLBY -> "Its sound is ${StreamTracks.fourccName(mux.soundCodec)}: if a player stays silent, open the video in VLC."
                else -> null
            }
            if (say != null) synchronized(lock) { rec.note = listOfNotNull(rec.note, say).joinToString(" ") }
        }
        if (mux != null && mux.pictures > 0 && (comp == null || sounds) && finisher != null && uri != null) {     // the MP4 was written by our own code: ask Android's parser whether it opens it (recorded in Diagnostics; the row says so when it does not)
            val problem = try { finisher.verify(uri) } catch (e: Throwable) { null }
            if (problem != null) synchronized(lock) { rec.note = listOfNotNull(rec.note, "Android's own video reader could not open the finished file ($problem); other players may still play it.").joinToString(" ") }
        }
        var converted: StreamFinisher.Converted? = null
        if (!sounds && comp != null) {
            // picture + sound -> one MP4 (if the muxer says no, both files stay as they are: the sound is shown as a download of its own)
            val audioUri = publishSound(comp)
            if (finisher != null && uri != null && audioUri != null)
                converted = try { finisher.merge(StreamFinisher.Merge(uri, audioUri, rec.nameStem, job.written + synchronized(lock) { comp.written }, rec.priv, rec.destKind)) } catch (e: Throwable) { log("merge failed", e); null }
            if (converted != null) {
                try { sinks.delete(uri!!) } catch (e: Exception) { /* ignore */ }
                try { sinks.delete(audioUri!!) } catch (e: Exception) { /* ignore */ }
                dropCompanion(comp)
            } else if (keepApartOnMergeFailure) {
                synchronized(lock) {
                    comp.rec.parentId = 0L; comp.rec.updated = clock.now()
                    val why = mux?.sideProblem?.let { " (it is $it)" } ?: ""
                    rec.note = listOfNotNull(rec.note, (if (mux != null && mux.soundFrames > 0) "Part of the sound is missing in this video: the sound could not all be put into it; it is saved whole next to it as" else "This video has no sound of its own: the sound could not be put into it$why and is saved next to it as") + " \"${comp.rec.name}\".").joinToString(" ")
                }
                persist(comp.rec); changed(comp.rec.id)
            }
        } else if (comp == null && finisher != null && uri != null && media.container == "ts" && !job.stop && mux == null && synchronized(lock) { rec.mux } != MUX_MP4) {
            // MPEG-TS plays badly in most apps: make an MP4 of it (the .ts stays if anything goes wrong). Runs between discontinuities are handed over as parts; a stream that has
            // discontinuities but whose runs were not recorded (a download started by an older version) is left as it is, because its times cannot be laid end to end.
            val parts = partsOf(rec.breaks, media.segments, job.written)
            if (media.discontinuities == 0 || parts.size > 1) {
                val j = StreamFinisher.Joined(uri, rec.nameStem, media.container, job.written, rec.priv, rec.destKind, parts)
                j.sound = tsSound
                converted = try { finisher.convert(j) } catch (e: Throwable) { log("convert failed", e); j.declined = "the conversion failed"; null }
                if (converted == null) synchronized(lock) { if (rec.note == null) rec.note = "Kept as a .ts file: ${j.declined ?: "it could not be converted to MP4"}." }   // the MP4 writer's own reason (set when it looked at the first segment) says more than the platform's
            } else synchronized(lock) { rec.note = "Kept as a .ts file: this download began before the MP4 writer existed and its parts were not recorded." }
            if (converted != null) { synchronized(lock) { rec.note = null }; try { sinks.delete(uri) } catch (e: Exception) { /* the .ts stays next to the .mp4: harmless */ } }
        }
        if (comp != null && !sounds && converted == null && !keepApartOnMergeFailure) {
            if (uri != null) try { sinks.delete(uri) } catch (e: Exception) { /* ignore */ }
            synchronized(lock) { rec.destUri = null }
            throw Failed(Reason.UNSUPPORTED, why = "picture and sound could not be made one file")           // the sound job goes with it (settle)
        }
        synchronized(lock) {
            if (converted != null) { rec.destUri = converted.uri; rec.name = converted.name; rec.mime = converted.mime; job.written = converted.size }
            job.adNote?.let { rec.note = listOfNotNull(it, rec.note).joinToString(" ") }
            rec.total = job.written; rec.appended = job.written
            if (rec.parentId == 0L) noteSize(rec.estimate, rec.total)
            rec.state = DlState.COMPLETED; rec.reason = Reason.NONE; rec.detail = 0; rec.finished = clock.now(); rec.updated = rec.finished
            rec.headers = emptyMap(); rec.playlistText = null
            rec.headerSets = emptyList(); rec.masterUrl = null; rec.frame = null; rec.fp = null // a finished download keeps no address of its source and no header of the site it came from
            rec.companionId = 0L // the sound is in the file, or stays a download of its own
            if (fragmented || converted != null) rec.mux = MUX_MP4 // it has its length and index (or nothing can give it any): [Action.FIX_VIDEO] is for files of older versions
        }
        persist(rec)                                                            // first of all: from here on the film is a finished download, whatever happens to the rest
        if (sounds) {
            val s = synchronized(lock) { val x = comp!!.sink; comp.sink = null; x }
            try { if (s != null) s.discard() else synchronized(lock) { comp!!.rec.destUri }?.let { sinks.delete(it) } } catch (e: Exception) { /* a leftover sound file: harmless */ }
            dropCompanion(comp!!)
        }
        wipeStaging(job)
        return DlState.COMPLETED
    }

    /** The picture's bytes are all in: it gives up its place in the queue and waits until its sound is there too. */
    private fun waitForSound(job: Job, comp: Job) {
        synchronized(lock) { job.waitingForSound = true }
        control.execute { startQueued() }                                       // the slot this picture held goes to its sound (or whatever waits)
        try { awaitCompanion(job, comp) } finally { synchronized(lock) { job.waitingForSound = false } }
    }

    /** A hidden sound job is done: its file is not shown to anybody (the picture's writer reads it, or [publishSound] turns it into a download of its own), so it stays unpublished and open. */
    private fun hiddenDone(job: Job): DlState {
        val rec = job.rec
        synchronized(lock) {
            rec.total = job.written; rec.appended = job.written
            rec.state = DlState.COMPLETED; rec.reason = Reason.NONE; rec.detail = 0; rec.finished = clock.now(); rec.updated = rec.finished   // (its address and headers stay until the film is done: [soundThere])
        }
        wipeStaging(job)
        return DlState.COMPLETED
    }

    /** The finished file of a sound job becomes an ordinary file (it could not be laid into its picture): it gets its length and index and is published. Returns its address. */
    private fun publishSound(comp: Job): String? {
        val rec = comp.rec
        val uri = synchronized(lock) { rec.destUri }
        val s = synchronized(lock) { val x = comp.sink; comp.sink = null; x } ?: (if (uri != null) try { sinks.reopen(uri, -1) } catch (e: Exception) { null } else null) ?: return uri
        if (rec.name.endsWith(".mp4", true) || rec.name.endsWith(".m4a", true)) addIndex(comp, s)
        val out = try { s.publish() } catch (e: SinkException) { log("the sound could not be published", e); null } ?: uri
        synchronized(lock) { rec.destUri = out; rec.total = maxOf(rec.total, comp.written); rec.mux = MUX_MP4; rec.headers = emptyMap(); rec.playlistText = null; rec.headerSets = emptyList(); rec.masterUrl = null; rec.frame = null; rec.fp = null }
        persist(rec)
        return out
    }

    /** VDL1: fragmented MP4 that was joined as it came (begun by an older version, or something the MP4 writer could not take) gets its length and index in place. */
    private fun addIndex(job: Job, sink: Sink) {
        if (!sink.readable) return
        val r = try { Mp4Repair.repair(fileOf(sink)) } catch (e: SinkException) { log("the index could not be added", e); return } catch (e: RuntimeException) { log("the index could not be added", e); return }
        when (r.outcome) {
            Mp4Repair.Outcome.REPAIRED -> synchronized(lock) { job.written = r.length }
            Mp4Repair.Outcome.PROTECTED -> throw Failed(Reason.DRM)
            Mp4Repair.Outcome.FAILED -> synchronized(lock) { job.rec.note = "This video is made of pieces and could not be given an index: a player may not show its length." }
            Mp4Repair.Outcome.NOT_NEEDED -> {}
        }
    }

    private fun fileOf(sink: Sink) = object : MediaFile {
        override val length: Long get() = sink.length()
        override fun read(pos: Long, b: ByteArray, off: Int, len: Int): Int = sink.pread(pos, b, off, len)
        override fun write(pos: Long, b: ByteArray, off: Int, len: Int) = sink.pwrite(pos, b, off, len)
        override fun sync() = sink.sync()
        override fun truncate(len: Long) = sink.truncate(len)
    }

    /**
     * VDL1, "Fix length" on a finished video: one that an older version saved in pieces shows 0:00 in a player and cannot be sought. Its index is written behind it, in place: no second copy, nothing is fetched, a few seconds. The
     * row shows "Finishing" meanwhile; the stored record stays COMPLETED, and a kill in the middle leaves the file as it was ([Mp4Repair]).
     */
    fun fixVideo(id: Long) = control.execute {
        val job = get(id) ?: return@execute
        val rec = job.rec
        if (!synchronized(lock) { rec.state == DlState.COMPLETED && !job.converting && fixable(rec) }) return@execute
        synchronized(lock) { job.converting = true }
        changed(id)
        try { spawner.spawn("fix-$id") { fixFinished(job) } }
        catch (e: Throwable) { synchronized(lock) { job.converting = false }; changed(id) }
    }

    private fun fixable(r: StreamRec): Boolean = r.mux != MUX_MP4 && r.destUri != null && r.parentId == 0L && (r.name.endsWith(".mp4", true) || r.name.endsWith(".m4a", true))

    private fun fixFinished(job: Job) {
        val rec = job.rec
        var note: String?
        var s: Sink? = null
        try {
            s = synchronized(lock) { rec.destUri }?.let { sinks.reopen(it, -1) }
            if (s == null || !s.readable) note = "Could not fix this video: the file is not there any more, or Kestrel may not change it."
            else {
                val r = Mp4Repair.repair(fileOf(s))
                note = when (r.outcome) {
                    Mp4Repair.Outcome.REPAIRED -> "Fixed: this video now has its length and can be sought."
                    Mp4Repair.Outcome.NOT_NEEDED -> "Nothing to fix: this video has its length already."
                    Mp4Repair.Outcome.PROTECTED -> "Could not fix this video: it is copy-protected."
                    Mp4Repair.Outcome.FAILED -> "Could not fix this video: its pieces could not be read."
                }
                synchronized(lock) { rec.mux = MUX_MP4; if (r.length > 0) { rec.total = r.length; rec.appended = r.length } }
                if (r.outcome == Mp4Repair.Outcome.REPAIRED) try { val done = s; s = null; done.publish() } catch (e: Exception) { /* the file is fixed: only the tablet's media list keeps its old length */ }   // published again: Android reads the file anew, so other apps see its length too
            }
        } catch (e: SinkException) { note = if (e.reason == Reason.NO_SPACE) "Could not fix this video: there is not enough free room on the tablet." else "Could not fix this video: it could not be written."; log("fix video failed", e)
        } catch (e: Throwable) { note = "Could not fix this video."; log("fix video failed", e)
        } finally {
            try { s?.close() } catch (e: Exception) { /* ignore */ }
        }
        synchronized(lock) { job.converting = false; rec.note = note; rec.updated = clock.now() }
        persist(rec)
        changed(rec.id)
    }

    /** Wait (in the supervisor's own thread) until the sound job has finished; its failure is this job's failure. */
    private fun awaitCompanion(job: Job, comp: Job) {
        while (true) {
            if (job.stop) throw Stopped()
            val st = synchronized(lock) { comp.rec.state }
            when (st) {
                DlState.COMPLETED -> return
                DlState.FAILED -> throw Failed(synchronized(lock) { comp.rec.reason }, synchronized(lock) { comp.rec.detail })
                DlState.CANCELED -> throw Failed(Reason.STORAGE)
                DlState.PAUSED_SYSTEM, DlState.PAUSED_USER -> control.execute { if (!job.stop && synchronized(lock) { comp.rec.state }.let { it == DlState.PAUSED_SYSTEM || it == DlState.PAUSED_USER }) requeue(comp, wipe = false) }   // left behind when this picture failed and was tried again
                else -> {}
            }
            if (synchronized(lock) { !jobs.containsKey(comp.rec.id) }) throw Failed(Reason.STORAGE)
            try { Thread.sleep(200) } catch (e: InterruptedException) { /* look again */ }
        }
    }

    /** The sound job failed or vanished while the picture still downloads: the picture job fails with the same reason. */
    private fun companionFailure(job: Job): Failed? {
        val cid = job.rec.companionId
        if (cid == 0L) return null
        val c = synchronized(lock) { jobs[cid] } ?: return null
        return synchronized(lock) { if (c.rec.state == DlState.FAILED) Failed(c.rec.reason, c.rec.detail) else null }
    }

    /** The merge made the sound's own file unnecessary: its job and record go. */
    private fun dropCompanion(comp: Job) {
        wipeStaging(comp)
        dropRow(comp.rec)
        changed(comp.rec.id)
    }

    private fun checkpoint(job: Job) {
        val rec = job.rec
        try { job.sink?.sync() } catch (e: SinkException) { return } // only what is on disk may be claimed
        synchronized(lock) { rec.appended = job.written; rec.updated = clock.now(); job.lastCkpt = clock.now() }
        persist(rec)
    }

    // ================================================================================================ workers

    private fun worker(job: Job) {
        val rec = job.rec
        val fetcher = fetchers(rec.fetcher) ?: fetchers(0) ?: return
        val media = synchronized(lock) { job.media!! }
        val dir = store.dir(rec.id)
        try {
            while (!job.stop && job.failure == null) {
                while (!job.stop && job.failure == null && synchronized(lock) { job.recovering } > 0) pause(job, 100) // another worker is asking the server again for a refused part: no new request meanwhile
                if (job.stop || job.failure != null) break
                val idx = claim(job, media.segments.size) ?: break
                if (idx == WAIT) { pause(job, 100); continue }   // RVW1 V13: the read-ahead is full: look again in a moment (the segment everybody waits for is being fetched)
                try {
                    val seg = media.segments[idx]
                    fetchTo(job, fetcher, seg.url, seg.from, if (seg.len >= 0) seg.from + seg.len - 1 else -1, File(dir, "$idx.seg"), count = true)
                    synchronized(lock) { job.staged.set(idx); job.stagedCount++; job.stagedBytes += File(dir, "$idx.seg").length(); job.claimed.clear(idx) }
                    drain(job, media)
                } catch (e: RuntimeException) {
                    synchronized(lock) { job.claimed.clear(idx) }
                    throw e
                }
            }
        } catch (e: Stopped) { /* the supervisor knows */
        } catch (e: Outage) { synchronized(lock) { if (job.failure == null && !job.stop) { job.outage = true; job.stopState = DlState.WAITING_NETWORK; job.stop = true; for (r in job.responses) try { r.abort() } catch (x: Exception) { /* ignore */ } } }
        } catch (e: Failed) { synchronized(lock) { if (job.failure == null) job.failure = e; job.stop = true; for (r in job.responses) try { r.abort() } catch (x: Exception) { /* ignore */ } }
        } catch (e: MuxBroken) { synchronized(lock) { if (job.failure == null) job.failure = Failed(Reason.UNSUPPORTED, 0, restartRaw = true, why = e.cause?.toString() ?: e.message); job.stop = true; for (r in job.responses) try { r.abort() } catch (x: Exception) { /* ignore */ } }
        } catch (e: SinkException) { synchronized(lock) { if (job.failure == null) job.failure = Failed(e.reason); job.stop = true }
        } catch (e: Throwable) { synchronized(lock) { if (job.failure == null) job.failure = Failed(Reason.STORAGE); job.stop = true } }
    }

    /** The lowest segment nobody has and nobody is fetching: in order, so the output can grow as soon as the first ones are in. */
    private fun claim(job: Job, n: Int): Int? = synchronized(lock) {
        var i = job.rec.next
        // RVW1 V13: no further than [READ_AHEAD] segments past the one the output waits for. While that one sat in its back-off the other workers carried on to the END of the stream (staging up to the whole video next to
        // the output: twice the disk, on a tablet with little of it). When everything inside the reach is staged or taken but more is wanted, the answer is [WAIT], not "nothing left".
        val reach = minOf(n.toLong(), i.toLong() + READ_AHEAD).toInt()
        while (i < reach) { if (!job.staged.get(i) && !job.claimed.get(i) && !job.skipped.get(i)) { job.claimed.set(i); return i }; i++ }
        if (reach < n) WAIT else null
    }

    /** Append every staged segment from the output's position onward, in order. One worker does it at a time; the others carry on fetching. */
    private fun drain(job: Job, media: Hls.Media) {
        while (true) {
            if (!job.drain.tryLock()) return
            try { while (appendNext(job, media)) { /* keep going while the next one is there */ }; muxCheckpointIfDue(job) } finally { job.drain.unlock() }
            if (!nextReady(job, media)) return // else one arrived between the last look and the unlock
        }
    }

    /** MP4 mode: every few seconds (between two segments, under the drain lock) the output is synced and the journal gets a block, so a killed download carries on from here. */
    private fun muxCheckpointIfDue(job: Job) {
        val m = job.mux ?: return
        val now = clock.now()
        if (job.muxDirty || now - job.lastMuxCkpt < cfg.checkpointMs) return
        job.lastMuxCkpt = now
        try { m.checkpoint(synchronized(lock) { job.rec.next }) }
        catch (e: IOException) { throw SinkException(Reason.STORAGE, "the MP4 journal could not be written", e) }
    }

    private fun nextReady(job: Job, media: Hls.Media): Boolean = synchronized(lock) { !job.stop && job.rec.next < media.segments.size && (job.staged.get(job.rec.next) || job.skipped.get(job.rec.next)) }

    private fun appendNext(job: Job, media: Hls.Media): Boolean {
        val rec = job.rec
        val idx: Int
        synchronized(lock) {
            idx = rec.next
            if (job.stop || idx >= media.segments.size) return false
            if (!job.staged.get(idx)) {
                if (!job.skipped.get(idx)) return false
                rec.next = idx + 1; return true                          // never fetched: the MP4 writer leaves this run out, only the pointer moves
            }
        }
        val seg = media.segments[idx]
        val sink = job.sink ?: return false
        val mux = job.mux
        val f = File(store.dir(rec.id), "$idx.seg")
        val size = f.length()
        var written = synchronized(lock) { job.written }
        val startedAt = written
        val initB = if (media.inits.isNotEmpty() && seg.map != job.curMap) initBytes(job, media, seg.map, store.dir(rec.id)) else null   // (asked for before the writer is touched: it may fail or be stopped)
        // where the (decrypted) bytes go: into the output as they are, or through the MP4 writer
        val emit: (ByteArray, Int, Int) -> Unit = if (mux != null) { b, o, n -> mux.feed(b, o, n) } else { b, o, n -> sink.pwrite(written, b, o, n); written += n }
        try {
            mux?.beginSegment(idx, seg.discontinuity, runMs(media, idx))
            if (initB != null) { if (mux != null) mux.initSection(initB) else emit(initB, 0, initB.size); job.curMap = seg.map }
            FileInputStream(f).use { input ->
                val buf = ByteArray(64 * 1024)
                var skip = prefixSkip(f, seg.key >= 0, media.container).toLong()
                while (skip > 0) { val k = input.skip(skip); if (k <= 0) break; skip -= k } // a picture header (or other garbage) in front of the part is not media
                if (seg.key >= 0) {
                    val key = keyBytes(job, media, seg.key)
                    val iv = media.keys[seg.key].iv ?: Hls.sequenceIv(seg.seq)
                    val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
                    try { cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(iv)) } catch (e: Exception) { throw Failed(Reason.UNSUPPORTED) }
                    while (true) {
                        val r = input.read(buf); if (r < 0) break
                        val out = cipher.update(buf, 0, r) ?: continue
                        if (out.isNotEmpty()) emit(out, 0, out.size)
                    }
                    val tail = try { cipher.doFinal() } catch (e: Exception) { throw Failed(Reason.UNSUPPORTED) } // wrong key or damaged segment
                    if (tail.isNotEmpty()) emit(tail, 0, tail.size)
                } else {
                    while (true) { val r = input.read(buf); if (r < 0) break; emit(buf, 0, r) }
                }
            }
            if (mux != null) { mux.endSegment(); written = mux.position; if (mux.leavingRunOut) skipRestOfRun(job, media, idx) }
        } catch (e: IOException) { if (mux != null) job.muxDirty = true; throw SinkException(Reason.STORAGE, "could not read a staged segment", e) }
        catch (e: SinkException) { if (mux != null) job.muxDirty = true; throw e }
        catch (e: Failed) { if (mux != null) job.muxDirty = true; throw e }
        catch (e: Stopped) { if (mux != null) job.muxDirty = true; throw e }
        catch (e: RuntimeException) { if (mux != null) { job.muxDirty = true; throw MuxBroken("the MP4 writer failed in segment $idx", e) }; throw e }
        synchronized(lock) {
            job.written = written; rec.next = idx + 1; rec.appended = written; rec.crashes = 0
            if (mux != null) job.sideBytes = mux.sideBytes
            if (mux == null && seg.discontinuity && job.skipped.nextClearBit(0) < idx) rec.breaks += "$idx:$startedAt;"      // (what comes first in the file begins no second run: advertising in front of it was never fetched)
            job.stagedBytes -= size; job.stagedCount--; job.staged.clear(idx)
        }
        f.delete()
        return true
    }

    /**
     * The MP4 writer judged the run [idx] belongs to (after its first segment) and is leaving it out: the rest of that run, up to the next #EXT-X-DISCONTINUITY, is not worth fetching. Segments that are
     * already being fetched or are staged are left alone (they are appended and thrown away as before); a download that is resumed after a kill fetches them again (the muxer's journal knows the run is out).
     */
    private fun skipRestOfRun(job: Job, media: Hls.Media, idx: Int) = synchronized(lock) {
        var i = idx + 1
        while (i < media.segments.size && !begins(media, i)) { if (!job.staged.get(i) && !job.claimed.get(i)) job.skipped.set(i); i++ }
    }

    /** The playing time of the run that segment [idx] begins (it runs up to the next #EXT-X-DISCONTINUITY); 0 for a segment inside a run. */
    private fun runMs(media: Hls.Media, idx: Int): Long {
        if (!begins(media, idx)) return 0L
        var t = 0L; var i = idx
        do { t += media.segments[i].durationMs; i++ } while (i < media.segments.size && !begins(media, i))
        return t
    }
    /** A stretch begins at a discontinuity, and where the playlist names another init section without one. */
    private fun begins(media: Hls.Media, i: Int): Boolean = i == 0 || media.segments[i].discontinuity || media.segments[i].map != media.segments[i - 1].map

    private fun keyBytes(job: Job, media: Hls.Media, ki: Int): ByteArray {
        synchronized(lock) { job.keys[ki]?.let { return it } }
        val url = media.keys[ki].url
        // RVW1 V1: a playlist that repeats the same EXT-X-KEY before every segment names ONE key many times: it is asked for once (each tag used to be a serial request inside the drain lock, each one fatal on failure)
        synchronized(lock) { job.keysByUrl[url]?.let { job.keys[ki] = it; return it } }
        val fetcher = fetchers(job.rec.fetcher) ?: fetchers(0) ?: throw Failed(Reason.NETWORK)
        // RVW1 S5: at most 17 bytes are ever kept (an AES-128 key is exactly 16; a bigger answer is a licence server's, or an endless body that a malicious playlist points at)
        val b = fetchSmall(job, fetcher, url, 16, Reason.UNSUPPORTED)
        if (b.size != 16) throw Failed(Reason.UNSUPPORTED)
        synchronized(lock) { job.keys[ki] = b; job.keysByUrl[url] = b }
        return b
    }

    // ---- one segment: fetched into [dest] (".part" first, renamed when whole), retried with back-off

    /** One part's run of refusals (EY-7, EY-8): how often it was asked for again, whether this worker holds the "asking again" place, and where the header ladder stands. */
    private class Refusals {
        var again = 0                      // refusals answered with a short wait and the same headers (rung L0)
        var holding = false                // this worker counts in [Job.recovering]: the others wait
        var rung = 0                       // the next set of the header ladder to try (rung L1)
        var laddered = false               // every set of the ladder was tried for this part
        var first: Map<String, String>? = null // the set in use when the ladder was entered (what a failed ladder goes back to)
        var mine: Map<String, String>? = null  // the set this worker switched to last
    }

    private fun fetchTo(job: Job, fetcher: Fetcher, url: String, from: Long, toInclusive: Long, dest: File, count: Boolean) {
        val ref = Refusals()
        try {
            fetchLoop(job, fetcher, url, from, toInclusive, dest, count, ref)
            val won = ref.mine
            if (won != null && job.rec.headers === won) { log("stream ${job.rec.id}: the part was refused with the first headers and came in with the next set of the ladder; it stays", null); persist(job.rec) }
        } catch (e: RuntimeException) {
            headersBack(job, ref) // whatever ended this part (a stop, another failure): a set that was only being tried does not stay
            throw e
        } finally { if (ref.holding) synchronized(lock) { job.recovering-- } }
    }

    private fun fetchLoop(job: Job, fetcher: Fetcher, url: String, from: Long, toInclusive: Long, dest: File, count: Boolean, ref: Refusals) {
        val part = File(dest.parentFile, dest.name.removeSuffix(".seg") + ".part")
        var tries = 0
        while (true) {
            if (job.stop) throw Stopped()
            if (!net.online) { synchronized(lock) { if (job.stopState == null) job.stopState = DlState.WAITING_NETWORK; job.stop = true }; throw Stopped() }
            val ctr = LongArray(1)
            try {
                // RVW2 V4: a part of unknown length that already holds a megabyte or more (a single-file DASH stream, a big segment) is CONTINUED where it stopped, not started over at byte 0 after a reset, a pause or a kill:
                // the next request asks for `bytes=<have>-` (a server that ignores it sends everything: the first <have> bytes are skipped). Parts with a known byte range, and small ones, start afresh as before.
                val have = if (from < 0 && toInclusive < 0 && part.isFile && part.length() >= RESUME_MIN) part.length() else 0L
                FileOutputStream(part, have > 0).use { out -> readInto(job, fetcher, url, from, toInclusive, out, count, ctr, have) }
                // a web page where a video part should be (an expired or blocked link that answers 200): never let its text into the video
                if (looksLikeHtmlFile(part)) { part.delete(); if (count) job.inflight.addAndGet(-ctr[0]); throw Failed(Reason.BAD_CONTENT) }
                if (!part.renameTo(dest)) throw Failed(Reason.STORAGE)
                return
            } catch (e: FetchException) {
                if (count) job.inflight.addAndGet(-ctr[0])
                if (job.stop) throw Stopped()
                when (e.kind) {
                    FetchException.Kind.TLS -> throw Failed(Reason.TLS)
                    FetchException.Kind.LOCAL_NET -> throw Failed(Reason.LOCAL_NET)
                    FetchException.Kind.INSECURE_REDIRECT -> throw Failed(Reason.INSECURE_REDIRECT)
                    FetchException.Kind.BAD_URL -> throw Failed(Reason.BAD_URL)
                    FetchException.Kind.ACCOUNT_GONE -> throw Failed(Reason.ACCOUNT_GONE)
                    else -> {}
                }
                if (++tries >= MAX_TRIES) { exhausted(job); tries = 0 }
                backoff(job, tries)
            } catch (e: Retry) {
                if (count) job.inflight.addAndGet(-ctr[0])
                if (job.stop) throw Stopped()
                if (++tries >= MAX_TRIES) { if (e.status > 0) throw Failed(Reason.HTTP, e.status); exhausted(job); tries = 0 }
                backoff(job, tries, e.retryAfterMs)
            } catch (e: Denied) {
                if (count) job.inflight.addAndGet(-ctr[0])
                if (job.stop) throw Stopped()
                if (e.sent !== job.rec.headers) continue // another worker found headers that work while this request was on its way: ask again with them, nothing is used up
                if (!ref.holding) { ref.holding = true; synchronized(lock) { job.recovering++ } }
                // Two rungs, in the order that fits what is known. L1 (EY-8): the same part with the next set of the header ladder (a server that wants the player's address and was given the page's); the set that works stays
                // for the whole download. L0 (EY-7): a refused part is a hiccup (an edge that is not in sync, a token that allows few connections) until it has been refused again and again: ask again after a short, jittered
                // wait; every other worker waits meanwhile. With nothing of the download in yet the headers are the likelier cause (ladder first); once parts came in an expiry or a hiccup is (waits first).
                if (!partsFetched(job) && !ref.laddered) {
                    if (nextHeaders(job, ref)) continue
                    ref.laddered = true; headersBack(job, ref)
                }
                if (ref.again < cfg.denyDelaysMs.size) {
                    val base = cfg.denyDelaysMs[ref.again++]
                    pause(job, maxOf(base, e.retryAfterMs.coerceAtMost(30_000L)) + rnd.nextInt((base / 5).toInt() + 1))
                    continue
                }
                if (!ref.laddered) { if (nextHeaders(job, ref)) continue; ref.laddered = true }
                headersBack(job, ref)
                throw Failed(if (e.status == 404) Reason.HTTP else Reason.LINK_EXPIRED, e.status) // the last try is over: the link counts as expired
            } catch (e: IOException) {
                if (count) job.inflight.addAndGet(-ctr[0])
                if (job.stop) throw Stopped()
                if (e is java.io.FileNotFoundException || e.message?.contains("ENOSPC") == true || e.message?.contains("No space") == true) throw Failed(Reason.NO_SPACE)
                if (++tries >= MAX_TRIES) { exhausted(job); tries = 0 }
                backoff(job, tries)
            }
        }
    }

    /**
     * RX3-D1: a part used up its tries without any HTTP answer (a reset, a timeout, no route). A download that never got a byte fails fast (a typo in the address, a dead host); one that did and whose
     * bytes stopped for [Config.outageQuietMs] WAITS ([Outage]: the hotspot lost its upstream, the tablet still sees the hotspot, so the network gate stays "online"); while other parts still bring bytes
     * this part just gets another round.
     */
    private fun exhausted(job: Job) {
        val had = synchronized(lock) { job.rec.next > 0 || job.stagedCount > 0 || job.gotBytes }
        if (!had) throw Failed(Reason.NETWORK)
        if (clock.now() - job.lastBytesAt >= cfg.outageQuietMs) throw Outage()
    }

    /** Bytes in front of a part's media that are not media (a tiny picture a server wrote before a transport stream, see [SegmentPrefix]); looks at the first 4 KB only. */
    private fun prefixSkip(f: File, encrypted: Boolean, container: String): Int = try {
        FileInputStream(f).use { i ->
            val b = ByteArray(SegmentPrefix.HEAD); var p = 0
            while (p < b.size) { val r = i.read(b, p, b.size - p); if (r < 0) break; p += r }
            if (encrypted) SegmentPrefix.imageLength(b, p, ts = false) else SegmentPrefix.length(b, p, ts = container == "ts")
        }
    } catch (e: IOException) { 0 }

    private fun looksLikeHtmlFile(f: File): Boolean = try {
        FileInputStream(f).use { i -> val b = ByteArray(512); val n = i.read(b); n > 0 && app.kestrel.core.download.ContentSniff.looksLikeHtml(b, 0, n) }
    } catch (e: IOException) { false }

    private class Retry(val status: Int, val retryAfterMs: Long = 0) : RuntimeException(null, null, false, false)

    /** A refused part: 401 / 403 / 410, and 404 once other parts of this download came in (the address was right, the edge or the token is not). */
    private class Denied(val status: Int, val sent: Map<String, String>, val retryAfterMs: Long = 0) : RuntimeException(null, null, false, false)

    /** After a ladder that found nothing: back to the set the download started with (unless somebody else has found a working one meanwhile). */
    private fun headersBack(job: Job, ref: Refusals) {
        val back = ref.first ?: return
        synchronized(lock) { if (job.rec.headers === ref.mine) job.rec.headers = back }
    }

    /** Switches the download to the next set of its header ladder that has not been tried for this part (the one in use was just refused). False when the ladder is used up. */
    private fun nextHeaders(job: Job, ref: Refusals): Boolean = synchronized(lock) {
        val sets = job.rec.headerSets
        if (ref.first == null) ref.first = job.rec.headers
        while (ref.rung < sets.size) {
            val set = sets[ref.rung++]
            if (set == ref.first || set == job.rec.headers) continue
            ref.mine = set; job.rec.headers = set
            return true
        }
        false
    }

    private fun backoff(job: Job, tries: Int, minMs: Long = 0) = pause(job, maxOf(minMs, minOf(cfg.backoffCapMs, cfg.backoffBaseMs shl minOf(tries - 1, 10))) + rnd.nextInt(250))

    /** Sleeps [ms] (looking at [Job.stop] every 100 ms); throws [Stopped] when the job was stopped meanwhile. */
    private fun pause(job: Job, ms: Long) {
        val end = clock.now() + ms
        while (clock.now() < end) { if (job.stop) throw Stopped(); try { Thread.sleep(minOf(100L, maxOf(1L, end - clock.now()))) } catch (e: InterruptedException) { /* look again */ } }
    }

    /** Streams one segment (in bounded windows when the fetcher wants them, resuming after a short reply) into [out]; [ctr] counts the bytes added to the progress. */
    private fun readInto(job: Job, fetcher: Fetcher, url: String, from: Long, toInclusive: Long, out: FileOutputStream, count: Boolean, ctr: LongArray, startPos: Long = 0L) {
        val window = fetcher.windowBytes
        val known = from >= 0 && toInclusive >= 0
        val segLen = if (known) toInclusive - from + 1 else -1L
        var pos = startPos                             // bytes of this segment stored so far (RVW2 V4: those of an earlier try included)
        while (true) {
            val rf: Long; val rt: Long
            when {
                known -> { rf = from + pos; rt = if (window > 0) minOf(toInclusive, rf + window - 1) else toInclusive }
                window > 0 -> { rf = pos; rt = pos + window - 1 }
                else -> { rf = if (pos > 0) pos else -1; rt = -1 }   // RVW2 V4: a continued part asks for the rest
            }
            val sent = job.rec.headers
            val resp = open(job, fetcher, FetchRequest(url, rf, rt, null, sent, priv = job.rec.priv, account = job.rec.account))
            var got = 0L; var total = -1L; var whole = false
            try {
                val st = resp.status
                if (st == 416 && pos > 0) return          // asked past the end: the segment is whole
                if (st != 200 && st != 206) throw partFailure(job, st, resp, sent)
                whole = st == 200
                if (st == 206) total = totalOf(resp.header("Content-Range"))
                val body = resp.body ?: throw FetchException(FetchException.Kind.PROTOCOL, "no body")
                var skip = if (whole && rf > 0) rf else 0L // a server that ignored Range sent everything: drop what is before the part we asked for
                // RVW1 V2: and stop after it ONLY when the part's own end is known (a byte-range part: its last byte). The request's end `rt` is just the end of this WINDOW: a segment of unknown length asked for in windows
                // (the Gecko fetcher asks for 4 MiB at a time) that a PHP / worker proxy answered with a plain 200 was cut at the window, renamed, appended and shown as a finished video with no error.
                var limit = if (whole && known) toInclusive - maxOf(rf, 0L) + 1 else Long.MAX_VALUE
                val buf = ByteArray(32 * 1024)
                while (limit > 0) {
                    if (job.stop) throw Stopped()
                    val r = body.read(buf)
                    if (r < 0) break
                    limiter.acquire(r) { job.stop }                // Settings > Downloads > Speed limit
                    if (job.stop) throw Stopped()
                    var off = 0; var len = r
                    if (skip > 0) { val s = minOf(skip, len.toLong()).toInt(); skip -= s; off += s; len -= s }
                    if (len > limit) len = limit.toInt()
                    if (len > 0) {
                        out.write(buf, off, len); got += len; limit -= len
                        if (count) { job.inflight.addAndGet(len.toLong()); ctr[0] += len; job.meter.add(len, clock.now()); job.lastBytesAt = clock.now(); job.gotBytes = true; if (job.outageProbes != 0) { job.outageSince = 0L; job.outageProbes = 0; job.resumeAt = 0L } }
                    }
                }
            } finally { job.responses.remove(resp); try { resp.close() } catch (e: Exception) { /* ignore */ } }
            pos += got
            if (whole || rf < 0) return                   // a full reply (or a plain GET) is everything there is
            if (known && pos >= segLen) return
            if (total >= 0 && rf + got >= total) return   // reached the end of the resource
            if (got == 0L) return
            if (!known && got < window) return            // a short window: that was the end
        }
    }

    private fun open(job: Job, fetcher: Fetcher, req: FetchRequest): FetchResponse {
        val resp = fetcher.open(req)
        job.responses.add(resp)
        if (job.stop) { job.responses.remove(resp); try { resp.abort(); resp.close() } catch (e: Exception) { /* ignore */ }; throw Stopped() }
        return resp
    }

    /** The answer to a PART of a stream: refusals are tried again first ([Denied]); everything else is judged as before ([statusFailure]). */
    private fun partFailure(job: Job, status: Int, resp: FetchResponse?, sent: Map<String, String>): RuntimeException =
        if (status == 401 || status == 403 || status == 410 || (status == 404 && partsFetched(job)))
            Denied(status, sent, retryAfterOf(resp))
        else statusFailure(status, resp)

    /** True once any part of this download came in (in this run or an earlier one): a refusal after that is more likely an edge hiccup or an expiry than a wrong address. */
    private fun partsFetched(job: Job): Boolean = synchronized(lock) { job.stagedCount > 0 || job.rec.next > 0 || job.written > 0 }

    /** RVW1 V12: the server's Retry-After as milliseconds: seconds or an HTTP date, never more than 10 minutes (`Retry-After: 3600` used to stall a worker for an hour, and a date was read as 0). */
    private fun retryAfterOf(resp: FetchResponse?): Long = app.kestrel.core.download.HttpSemantics.retryAfterMs(resp?.header("Retry-After"), clock.now()) ?: 0L

    private fun statusFailure(status: Int, resp: FetchResponse? = null): RuntimeException = when {
        status == 401 || status == 403 || status == 410 -> Failed(Reason.LINK_EXPIRED, status)
        status == 404 || status in 400..499 && status != 408 && status != 429 -> Failed(Reason.HTTP, status)
        else -> Retry(status, retryAfterOf(resp))
    }

    private fun totalOf(contentRange: String?): Long = contentRange?.substringAfterLast('/')?.trim()?.toLongOrNull() ?: -1L

    /** How much of the video the complete segments cover (appended ones and the ones waiting in staging), in milliseconds. */
    private fun doneMs(job: Job, media: Hls.Media): Long {
        val segs = media.segments
        var ms = 0L
        val next = job.rec.next.coerceIn(0, segs.size)
        for (i in 0 until next) ms += segs[i].durationMs
        var i = job.staged.nextSetBit(next)
        while (i in 0 until segs.size) { ms += segs[i].durationMs; i = job.staged.nextSetBit(i + 1) }
        return ms
    }

    // ---- how right the figure shown at the start was (Diagnostics): the last few finished downloads, no names

    private val sizeNotes = java.util.ArrayDeque<String>()
    private var sizeCount = 0

    private fun noteSize(estimate: Long, actual: Long) {
        if (estimate <= 0 || actual <= 0) return
        val pct = Math.round((estimate - actual) * 100.0 / actual)
        synchronized(sizeNotes) {
            sizeCount++
            sizeNotes.addLast("#$sizeCount shown ${app.kestrel.core.update.UpdateLogic.formatSize(estimate)}, finished ${app.kestrel.core.update.UpdateLogic.formatSize(actual)} (${if (pct > 0) "+" else ""}$pct%)")
            while (sizeNotes.size > 8) sizeNotes.removeFirst()
        }
    }

    /** One Diagnostics sentence: the size the list showed before each recent stream download against what the file came to. */
    fun sizeReport(): String = synchronized(sizeNotes) { if (sizeNotes.isEmpty()) "no stream download has finished yet this run" else sizeNotes.joinToString("; ") }

    // ================================================================================================ views

    private fun view(job: Job): DownloadView {
        val r = job.rec
        val now = clock.now()
        val running = r.state == DlState.RUNNING
        val media = job.media
        val n = media?.segments?.size ?: 0
        val fetched = when {
            r.state == DlState.COMPLETED -> r.total
            r.state.active -> job.base + job.inflight.get().coerceAtLeast(0)
            else -> job.written - job.sideBytes + job.stagedBytes
        }
        var total: Long
        var estimated = false
        val have = r.next + job.stagedCount
        when {
            r.state == DlState.COMPLETED -> total = r.total
            media != null && media.exactBytes >= 0 -> total = media.exactBytes
            // what the segments that are COMPLETE (appended or staged) weigh per second of video, times the whole length (bytes of half-fetched segments would make the guess jump up and down), blended
            // with the figure shown at the start until a share of the video is in (AO2: by length, not by count: the last segment is short; and the first guess is only a playlist's declared rate)
            media != null && n > 0 && have >= 2 -> { total = SizeEstimate.running(r.estimate, job.written - job.sideBytes + job.stagedBytes, doneMs(job, media), media.durationMs); estimated = true }
            r.estimate > 0 -> { total = r.estimate; estimated = true }
            else -> total = -1
        }
        if (total in 0 until fetched) total = fetched
        val speed = if (running) job.meter.bytesPerSec(now).toLong() else 0L
        val eta = if (running && speed > 0 && total > 0) (total - fetched).coerceAtLeast(0) / speed else -1L
        val st = if (job.converting) DlState.VERIFYING else r.state
        val actions: List<Action> = when (st) {
            DlState.QUEUED, DlState.STARTING -> listOf(Action.CANCEL)
            DlState.RUNNING, DlState.WAITING_NETWORK -> listOf(Action.PAUSE, Action.CANCEL)
            DlState.PAUSED_USER, DlState.PAUSED_SYSTEM -> listOf(Action.RESUME, Action.CANCEL)
            DlState.NEEDS_DECISION -> listOf(Action.RESTART, Action.CANCEL)
            DlState.VERIFYING -> emptyList()
            DlState.FAILED -> listOf(Action.RETRY, Action.DELETE)
            DlState.COMPLETED -> if (r.mux != MUX_MP4 && r.name.endsWith(".ts", true) && r.destUri != null && r.companionId == 0L && r.parentId == 0L) listOf(Action.OPEN, Action.SHARE, Action.MAKE_MP4, Action.DELETE)
                                 else if (fixable(r)) listOf(Action.OPEN, Action.SHARE, Action.FIX_VIDEO, Action.DELETE) else listOf(Action.OPEN, Action.SHARE, Action.DELETE)
            DlState.CANCELED -> emptyList()
        }
        val host = try { java.net.URI(r.url).host } catch (e: Exception) { null }
        val comp = if (r.companionId != 0L && r.state != DlState.COMPLETED) jobs[r.companionId] else null
        if (comp != null) { // one row for picture + sound: sizes, speed and connections add up
            val cv = view(comp)
            val sumTotal = if (total >= 0 && cv.total >= 0) total + cv.total else -1L
            return DownloadView(r.id, r.state, r.reason, r.detail, r.name, r.mime, host, sumTotal, fetched + cv.done, speed + cv.bytesPerSec,
                if (running && speed + cv.bytesPerSec > 0 && sumTotal > 0) (sumTotal - fetched - cv.done).coerceAtLeast(0) / (speed + cv.bytesPerSec) else -1L, job.alive + cv.connections, r.priv, r.destUri, r.created, r.updated, actions, r.destKind, estimated || cv.estimated, r.note)
        }
        return DownloadView(r.id, st, r.reason, r.detail, r.name, r.mime, host, total, fetched, speed, eta, job.alive, r.priv, r.destUri, r.created, r.updated, actions, r.destKind, estimated, r.note)
    }

    companion object {
        private const val MAX_TRIES = 6
        private const val READ_AHEAD = 16     // RVW1 V13
        private const val RESUME_MIN = 1L shl 20   // RVW2 V4: a part of this size or more is continued, not restarted
        private const val PROBE_BYTES = 384L * 1024
        private const val MAX_INIT = 4L * 1024 * 1024
        private const val PICTURE_HALF = " (picture)."
        private val DOLBY = setOf("ac-3", "ec-3", "ac-4")
        private const val WAIT = -2            // RVW1 V13: [claim] says "nothing to take right now"

        /**
         * The runs of a joined file between discontinuities, from the "index:offset;" pairs the engine kept while appending ([StreamRec.breaks]): the byte range and the playlist's own length of each.
         * Empty when the stream has no (recorded) discontinuity. Pairs that do not fit the file or are out of order are ignored.
         */
        internal fun partsOf(breaks: String, segments: List<Hls.Seg>, total: Long): List<StreamFinisher.Part> {
            val idx = ArrayList<Int>(); val off = ArrayList<Long>()
            idx.add(0); off.add(0L)
            for (e in breaks.split(';')) {
                if (e.isEmpty()) continue
                val i = e.substringBefore(':').toIntOrNull() ?: continue
                val o = e.substringAfter(':', "").toLongOrNull() ?: continue
                if (i > idx.last() && i < segments.size && o > off.last() && o < total) { idx.add(i); off.add(o) }
            }
            if (idx.size < 2) return emptyList()
            return idx.indices.map { k ->
                val endIdx = if (k + 1 < idx.size) idx[k + 1] else segments.size
                val endOff = if (k + 1 < idx.size) off[k + 1] else total
                var ms = 0L
                for (i in idx[k] until endIdx) ms += segments[i].durationMs
                StreamFinisher.Part(off[k], endOff - off[k], ms)
            }
        }
    }
}
