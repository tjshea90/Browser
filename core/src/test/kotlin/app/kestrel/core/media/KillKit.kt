package app.kestrel.core.media

import app.kestrel.core.download.Clock
import app.kestrel.core.download.Config
import app.kestrel.core.download.DlState
import app.kestrel.core.download.DownloadView
import app.kestrel.core.download.FakeNet
import app.kestrel.core.download.Fetcher
import app.kestrel.core.download.Reason
import app.kestrel.core.download.Sink
import app.kestrel.core.download.SinkException
import app.kestrel.core.download.SinkFactory
import app.kestrel.core.media.Fmp4Builder.T
import app.kestrel.core.media.Fmp4Builder.Traf
import app.kestrel.core.media.Fmp4Builder.V
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger

/** VDL1: a "disk" that outlives a process, with files that behave like the tablet's MediaStore files: a handle that was published, discarded or closed is closed (pread = -1, pwrite throws). */
class RFile(val uri: String, val name: String) { @Volatile var bytes = ByteArray(0); @Volatile var published = false; @Volatile var deleted = false; @Volatile var publishes = 0 }
class Disk {
    val files = ConcurrentHashMap<String, RFile>()
    val rows = ConcurrentHashMap<Long, StreamRec>()
    @Volatile var root: File = java.nio.file.Files.createTempDirectory("kestrel-kill").toFile()
    private var starts = 0
    /** The app starts (again): it gets the staging folder as it is now, in another place, so that a thread of the ended process that is still in the middle of a file cannot touch what the new one works with. */
    fun started() { if (starts++ > 0) { val old = root; val n = java.nio.file.Files.createTempDirectory("kestrel-kill").toFile(); old.copyRecursively(n, overwrite = true) { _, _ -> OnErrorAction.SKIP }; root = n; old.deleteRecursively() } }
    val n = AtomicInteger()
    @Volatile var room = Long.MAX_VALUE
    fun visible() = files.values.filter { it.published && !it.deleted }.map { it.name }.sorted()
    fun left() = files.values.filter { !it.deleted }.map { it.name + (if (it.published) "" else " [pending]") }.sorted()
    fun used() = files.values.filter { !it.deleted }.sumOf { it.bytes.size.toLong() }
}

/** One run of the app over [disk]; [kill] = the process ends at once: every later touch of the disk by its threads blocks for ever. */
class Proc(val disk: Disk) : SinkFactory, StreamStore {
    @Volatile var dead = false
    fun kill() { dead = true }
    /** The test is done with it: its threads may end (each would hold its film in memory for the rest of the run). */
    @Volatile var buried = false
    private class Gone : RuntimeException(null, null, false, false)
    /** Kill the process just before its [killAt]-th touch of the disk (0 = never); [ops] counts them. */
    @Volatile var killAt = 0L
    val ops = java.util.concurrent.atomic.AtomicLong()
    val trace = CopyOnWriteArrayList<String>()
    /** At its [actAt]-th touch of the disk something else happens first. */
    @Volatile var actAt = 0L
    @Volatile var act: ((String) -> Unit)? = null
    private fun alive(what: String = "") {
        if (what.isNotEmpty() && !dead) { val n = ops.incrementAndGet(); if (killAt > 0 && n == killAt) { dead = true; trace.add(what) }; if (actAt > 0 && n == actAt) act?.invoke(what) }
        while (dead) { if (buried) throw Gone(); Thread.sleep(20) }
    }
    val handles = CopyOnWriteArrayList<H>()
    fun open() = handles.filter { it.open }.map { it.f.name }
    @Volatile var onPublish: ((RFile) -> Unit)? = null
    @Volatile var onSync: ((RFile) -> Unit)? = null
    @Volatile var onWrite: ((RFile, Long, Int) -> Unit)? = null
    @Volatile var onSave: ((StreamRec) -> Unit)? = null
    @Volatile var onDeleteRow: ((Long) -> Unit)? = null
    val creates = CopyOnWriteArrayList<String>()

    inner class H(val f: RFile) : Sink {
        @Volatile var open = true
        override val uri: String get() = f.uri
        override val displayName: String get() = f.name
        override val readable: Boolean get() = true
        override fun pwrite(pos: Long, b: ByteArray, off: Int, len: Int) {
            alive("write ${f.name} @$pos+$len"); onWrite?.invoke(f, pos, len); if (!open) throw SinkException(Reason.STORAGE, "write failed (EBADF)")
            synchronized(f) { val end = pos.toInt() + len; if (end > f.bytes.size) { if (disk.used() + end - f.bytes.size > disk.room) throw SinkException(Reason.NO_SPACE, "full"); f.bytes = f.bytes.copyOf(end) }; System.arraycopy(b, off, f.bytes, pos.toInt(), len) }
        }
        override fun sync() { alive("sync ${f.name}"); onSync?.invoke(f); alive(); if (!open) throw SinkException(Reason.STORAGE, "sync failed (EBADF)") }
        override fun length(): Long { alive(); return if (open) f.bytes.size.toLong() else -1L }
        override fun truncate(len: Long) { alive(); if (open) synchronized(f) { if (len < f.bytes.size) f.bytes = f.bytes.copyOf(len.toInt()) } }
        override fun pread(pos: Long, b: ByteArray, off: Int, len: Int): Int { alive(); if (!open) return -1; return synchronized(f) { val n = minOf(len.toLong(), f.bytes.size - pos).toInt().coerceAtLeast(0); System.arraycopy(f.bytes, pos.toInt(), b, off, n); n } }
        override fun close() { alive(); open = false }
        override fun publish(): String { alive("publish ${f.name}"); onPublish?.invoke(f); alive(); open = false; f.published = true; f.publishes++; return f.uri }
        override fun discard() { alive("discard ${f.name}"); open = false; f.deleted = true }
    }
    override fun create(name: String, mime: String?, total: Long, priv: Boolean): Sink {
        alive("create $name"); creates.add(name)
        var nm = name; var k = 1; while (disk.files.values.any { !it.deleted && it.name == nm }) { nm = name.substringBeforeLast('.') + " (" + k++ + ")." + name.substringAfterLast('.') }     // the provider renames a clash
        val f = RFile("mem://${disk.n.incrementAndGet()}", nm); disk.files[f.uri] = f; return H(f).also { handles.add(it) }
    }
    override fun reopen(uri: String, total: Long): Sink? { alive(); return disk.files[uri]?.takeIf { !it.deleted }?.let { H(it).also { h -> handles.add(h) } } }
    override fun delete(uri: String): Boolean { alive("delete file ${disk.files[uri]?.name}"); val f = disk.files[uri] ?: return false; val was = !f.deleted; f.deleted = true; return was }

    override fun loadAll(): List<StreamRec> { alive(); return disk.rows.values.map { it.snapshot() } }
    override fun save(r: StreamRec) { alive("save ${r.id % 1000}:${r.state}:next=${r.next}"); onSave?.invoke(r); alive(); disk.rows[r.id] = r.snapshot() }
    override fun delete(id: Long) { alive("delete row ${id % 1000}"); disk.rows.remove(id); dir(id).let { d -> d.listFiles()?.forEach { it.delete() }; d.delete() }; onDeleteRow?.invoke(id); alive() }
    override fun dir(id: Long): File { alive(); return File(disk.root, id.toString()).also { it.mkdirs() } }
}

class App(val disk: Disk = Disk(), val cdn: Cdn2 = Cdn2(), conns: Int = 3, active: Int = 2, fin: ((Proc) -> StreamFinisher)? = null, apart: Boolean = true, val clock: Clock = Clock.System, cfg: Config? = null, ckpt: Long = 20) {
    init { disk.started() }
    val proc = Proc(disk)
    val net = FakeNet()
    val exec: java.util.concurrent.ExecutorService = java.util.concurrent.ThreadPoolExecutor(1, 1, 0L, java.util.concurrent.TimeUnit.SECONDS, java.util.concurrent.LinkedBlockingQueue(), { r -> Thread(r, "kill-control").also { it.isDaemon = true } }, java.util.concurrent.ThreadPoolExecutor.DiscardPolicy())
    fun bury() { proc.buried = true; proc.dead = true; exec.shutdownNow(); cdn.stall = { false }; disk.root.deleteRecursively() }
    val logs = CopyOnWriteArrayList<String>()
    val finisher = fin?.invoke(proc)
    val config = cfg ?: Config(maxActive = active, maxConnsPerDownload = conns, maxConnsTotal = 6, windowBytes = 0, checkpointMs = ckpt, stallMs = 60_000, backoffBaseMs = 1, backoffCapMs = 4, denyDelaysMs = listOf(1L, 2L))
    val engine = StreamEngine({ cdn }, proc, proc, net, exec, clock, config, finisher = finisher, keepApartOnMergeFailure = apart, log = { m, t -> logs.add(m + (if (t != null) " [$t]" else "")) })
    fun start(): App { engine.restore(); engine.resumeInterrupted(); return this }
    fun kill() { proc.kill(); exec.shutdownNow() }
    fun await(id: Long, what: String, ms: Long = 20_000, p: (DownloadView?) -> Boolean): DownloadView? {
        val end = System.currentTimeMillis() + ms
        while (System.currentTimeMillis() < end) { val v = engine.view(id); if (p(v)) return v; Thread.sleep(3) }
        throw AssertionError("timeout waiting for $what; last=${engine.view(id)?.state} ${engine.view(id)?.reason} rows=${rows()} logs=$logs")
    }
    fun rows() = disk.rows.values.sortedBy { it.id }.map { "${it.id}:${it.state}:next=${it.next}:comp=${it.companionId}:parent=${it.parentId}:mux=${it.mux}:${it.name}" }
    fun done(id: Long) = await(id, "completion") { if (it?.state == DlState.FAILED) throw AssertionError("failed: ${it.reason} ${it.detail} logs=$logs"); it?.state == DlState.COMPLETED }!!
    fun failed(id: Long) = await(id, "failure") { it?.state == DlState.FAILED }!!
    fun until(what: String, ms: Long = 10_000, cond: () -> Boolean) { val end = System.currentTimeMillis() + ms; while (System.currentTimeMillis() < end) { if (cond()) return; Thread.sleep(3) }; throw AssertionError("timeout waiting for $what; rows=${rows()} files=${disk.left()} logs=$logs") }
    fun bytes(v: DownloadView) = disk.files[v.destUri]!!.bytes
    fun idle() { until("idle") { engine.threadsAlive() == 0 }; exec.submit { }.get() }
}

/** A CDN whose answers can stand still (and be aborted there), per address. */
class Cdn2 : Fetcher {
    val files = ConcurrentHashMap<String, ByteArray>()
    val requests = CopyOnWriteArrayList<String>()
    @Volatile var status: (String) -> Int? = { null }
    /** True = the body of this address does not come (yet); an abort ends the wait. */
    @Volatile var stall: (String) -> Boolean = { false }
    @Volatile var reset: (String) -> Boolean = { false }
    @Volatile var delayMs = 0L
    @Volatile var chunk = 8192
    val sent = java.util.concurrent.atomic.AtomicLong()
    override fun open(req: app.kestrel.core.download.FetchRequest): app.kestrel.core.download.FetchResponse {
        requests.add(req.url.substringAfter("/s/") + (if (req.from >= 0) " ${req.from}-${req.toInclusive}" else ""))
        if (reset(req.url)) throw app.kestrel.core.download.FetchException(app.kestrel.core.download.FetchException.Kind.RESET, "reset")
        val st = status(req.url); val d = files[req.url]
        if (st != null || d == null) return R(st ?: 404, req.url, emptyMap(), ByteArray(0), 0, 0)
        if (req.from >= 0) { if (req.from >= d.size) return R(416, req.url, emptyMap(), ByteArray(0), 0, 0); val last = if (req.toInclusive >= 0) minOf(req.toInclusive, d.size - 1L) else d.size - 1L; return R(206, req.url, mapOf("Content-Range" to "bytes ${req.from}-$last/${d.size}"), d, req.from.toInt(), (last + 1).toInt()) }
        return R(200, req.url, emptyMap(), d, 0, d.size)
    }
    inner class R(override val status: Int, override val finalUrl: String, val h: Map<String, String>, val d: ByteArray, var p: Int, val end: Int) : app.kestrel.core.download.FetchResponse {
        @Volatile var aborted = false
        override fun header(name: String): String? = h.entries.firstOrNull { it.key.equals(name, true) }?.value
        override val body = object : java.io.InputStream() {
            override fun read(): Int = throw UnsupportedOperationException()
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                while (stall(finalUrl) && !aborted) Thread.sleep(2)
                if (delayMs > 0) Thread.sleep(delayMs)
                if (aborted) throw java.io.IOException("aborted")
                if (p >= end) return -1
                val n = minOf(len, end - p, chunk); System.arraycopy(d, p, b, off, n); p += n; sent.addAndGet(n.toLong()); return n
            }
        }
        override fun abort() { aborted = true }
        override fun close() {}
    }
}

object Pairs {
    val aac = T(1, false, 48000, Fmp4Builder.sound("mp4a", conf = "esds?", confBox = "wave"))
    val opus = T(1, false, 48000, Fmp4Builder.sound("Opus"))
    val vs = Fmp4Builder.samples(240, 1001, 900, 1, gop = 24, ctsOf = { if (it % 3 == 0) 2002 else if (it % 3 == 1) 4004 else 0 })
    val au = Fmp4Builder.samples(470, 1024, 120, 2)
    fun v(k: Int, t: T = V) = Fmp4Builder.fragment(Traf(t, k * 24L * 1001, vs.subList(k * 24, k * 24 + 24)))
    fun a(k: Int, t: T = opus) = Fmp4Builder.fragment(Traf(t, k * 47L * 1024, au.subList(k * 47, k * 47 + 47)))
    const val B = "https://cdn.test/s/"
    fun hls(cdn: Cdn2, dir: String, init: ByteArray, n: Int = 10, ext: String = "m4s", tag: (Int) -> String = { "" }, parts: (Int) -> ByteArray): String {
        cdn.files["$B$dir/init.mp4"] = init
        val sb = StringBuilder("#EXTM3U\n#EXT-X-VERSION:7\n#EXT-X-TARGETDURATION:1\n#EXT-X-MEDIA-SEQUENCE:0\n#EXT-X-MAP:URI=\"init.mp4\"\n")
        for (k in 0 until n) { cdn.files["$B$dir/$k.$ext"] = parts(k); sb.append(tag(k)).append("#EXTINF:1.001,\n$k.$ext\n") }
        return sb.append("#EXT-X-ENDLIST\n").toString()
    }
    fun pair(cdn: Cdn2, sound: T = opus, priv: Boolean = false, tag: (Int) -> String = { "" }): StreamSource {
        val vp = hls(cdn, "v", Fmp4Builder.init(V), tag = tag) { v(it) }; val ap = hls(cdn, "a", Fmp4Builder.init(sound), tag = tag) { a(it, sound) }
        return StreamSource("${B}v/index.m3u8", vp, "https://site.test/watch", "Film - 1080p", priv = priv, companion = StreamSource("${B}a/index.m3u8", ap, "https://site.test/watch", "Film - 1080p (sound)", ext = "m4a", priv = priv))
    }
    /** What is in a finished film: "pictures/sound frames", and whether they are all there. */
    fun film(f: ByteArray): String = try { val r = Mp4Reader(f); "top=${r.topLevel} ms=${r.movieDuration} pictures=${r.track("vide")?.samples?.size} sound=${r.track("soun")?.samples?.size}" } catch (e: Throwable) { "unreadable: $e size=${f.size}" }
    fun num(url: String) = url.substringAfterLast('/').substringBefore('.').toIntOrNull()
}

class FinB(val p: Proc, val converts: Boolean = false, @Volatile var merges: Boolean = false) : StreamFinisher {
    @Volatile var onVerify: ((String) -> Unit)? = null
    val mergeCalls = java.util.concurrent.CopyOnWriteArrayList<StreamFinisher.Merge>()
    override fun convert(j: StreamFinisher.Joined): StreamFinisher.Converted? { if (!converts) return null; val s = p.create(j.stem + ".mp4", "video/mp4", -1, j.priv); s.pwrite(0, ByteArray(9), 0, 9); return StreamFinisher.Converted(s.publish()!!, j.stem + ".mp4", "video/mp4", 9) }
    override fun merge(m: StreamFinisher.Merge): StreamFinisher.Converted? { mergeCalls.add(m); if (!merges) return null; val s = p.create(m.stem + ".mp4", "video/mp4", -1, m.priv); s.pwrite(0, ByteArray(9), 0, 9); return StreamFinisher.Converted(s.publish()!!, m.stem + ".mp4", "video/mp4", 9) }
    override fun verify(uri: String): String? { onVerify?.invoke(uri); return null }
}
