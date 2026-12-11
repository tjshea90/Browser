package app.kestrel.core.filter

import app.kestrel.core.Kestrel
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.util.zip.CRC32
import java.util.zip.CheckedOutputStream

/**
 * Binary `.kfs` format for a compiled [FilterSet]. Loading is a handful of bulk array copies (no parsing), so a cold start
 * on the tablet costs milliseconds, not the seconds that re-parsing 150k list lines would.
 *
 * Layout: magic "KFS1" | version | createdAt | list names | counters | arrays... | (version 3: the `$removeparam` rules) | CRC32 (8 bytes) of everything before it.
 * [read] verifies the CRC AND the structural invariants the matcher relies on, so a damaged file can never produce an
 * out-of-bounds read later on a WebView thread — it fails here, and the caller falls back to the previous/bundled set.
 */
object FilterSetCodec {
    private const val MAGIC = 0x4B465331 // "KFS1"

    /** @param version the format to write; only the current one is ever used outside tests (an older one lets the tests prove old files still load) */
    internal fun write(fs: FilterSet, version: Int): ByteArray = writeVersion(fs, version)

    fun write(fs: FilterSet): ByteArray = writeVersion(fs, Kestrel.FILTER_FORMAT_VERSION)

    /**
     * AUD8 F4: the same bytes as [write], streamed into [out] through one small buffer: the file of a whole set (6.8 MB for the bundled lists) is never held in memory, where [write] held it three times
     * over (the growing buffer, its copy, the copy with the checksum) next to the old and the new set on a 128 MB heap. [out] is flushed, not closed.
     */
    fun writeTo(fs: FilterSet, out: OutputStream) {
        val crc = CRC32()
        val d = DataOutputStream(BufferedOutputStream(CheckedOutputStream(out, crc), 64 * 1024))
        writeBody(fs, Kestrel.FILTER_FORMAT_VERSION, d, ByteBuffer.allocate(CHUNK))
        d.flush()
        out.write(ByteBuffer.allocate(8).putLong(crc.value).array())   // the checksum of everything before it, big-endian as ByteBuffer.putLong writes it in [writeVersion]
        out.flush()
    }

    private const val CHUNK = 64 * 1024

    private fun writeVersion(fs: FilterSet, version: Int): ByteArray {
        val bos = ByteArrayOutputStream(1 shl 20)
        val d = DataOutputStream(bos)
        writeBody(fs, version, d, ByteBuffer.allocate(CHUNK))
        d.flush()

        val body = bos.toByteArray()
        val crc = CRC32().also { it.update(body, 0, body.size) }.value
        val out = ByteBuffer.allocate(body.size + 8)
        out.put(body); out.putLong(crc)
        return out.array()
    }

    private fun writeBody(fs: FilterSet, version: Int, d: DataOutputStream, buf: ByteBuffer) {
        d.writeInt(MAGIC)
        d.writeInt(version)
        d.writeLong(fs.meta.createdAtMillis)
        d.writeInt(fs.meta.lists.size)
        for (n in fs.meta.lists) d.writeUTF(n)
        d.writeInt(fs.meta.cosmeticSite)

        longs(d, fs.hosts.hashes, buf); ints(d, fs.hosts.flags, buf)
        longs(d, fs.hostExceptions.hashes, buf); ints(d, fs.hostExceptions.flags, buf)
        longs(d, fs.siteHash, buf); ints(d, fs.siteFlags, buf)

        val p = fs.patterns
        d.writeInt(p.count)
        bytes(d, p.patBytes); ints(d, p.patOff, buf); ints(d, p.meta, buf); ints(d, p.dom, buf); longs(d, p.domPool, buf)
        ints(d, p.tabKey, buf); ints(d, p.tabStart, buf); ints(d, p.tabLen, buf); ints(d, p.ruleIds, buf)
        ints(d, p.gramKey, buf); ints(d, p.gramStart, buf); ints(d, p.gramLen, buf); ints(d, p.gramRuleIds, buf); ints(d, p.noToken, buf)

        val c = fs.cosmetic
        longs(d, c.siteHash, buf); ints(d, c.siteOff, buf); bytes(d, c.sitePool)
        longs(d, c.excHash, buf); ints(d, c.excOff, buf); bytes(d, c.excPool)
        bytes(d, c.genericPool); d.writeInt(c.genericCount); bytes(d, c.genericExcPool)
        if (version >= 3) bytes(d, fs.query.pool())
    }

    /** @throws IllegalArgumentException if the data is truncated, corrupt or from another format version */
    fun read(data: ByteArray): FilterSet = read(ByteBuffer.wrap(data))

    /**
     * AUD9 C6: the same as [read] for a stored file, through a read-only memory-mapped view: the pages are the file's own (Android can drop and re-read them), so no second copy of the
     * whole file (about 7 MB) sits in the Java heap beside the set built from it. The file must be replaced by a rename, never rewritten in place (every writer here does that).
     * @throws IllegalArgumentException if the file is truncated, corrupt or from another format version
     */
    fun read(file: java.io.File): FilterSet = java.io.RandomAccessFile(file, "r").use { raf ->
        val len = raf.length()
        require(len in 17L..Int.MAX_VALUE.toLong()) { "too short" }
        read(raf.channel.map(java.nio.channels.FileChannel.MapMode.READ_ONLY, 0L, len))
    }

    private fun read(all: ByteBuffer): FilterSet {
        val size = all.limit()
        require(size > 16) { "too short" }
        val crcStored = all.getLong(size - 8)
        val crc = CRC32().also { it.update(all.duplicate().also { d -> d.position(0); d.limit(size - 8) }) }.value
        require(crc == crcStored) { "checksum mismatch" }

        val b = all.duplicate(); b.position(0); b.limit(size - 8)
        require(b.int == MAGIC) { "bad magic" }
        val version = b.int
        require(version == 2 || version == Kestrel.FILTER_FORMAT_VERSION) { "unsupported format version" } // 2: written before $removeparam rules, still loads (no query rules)
        val created = b.long
        val nLists = b.int
        require(nLists in 0..1000) { "bad list count" }
        val names = ArrayList<String>(nLists)
        repeat(nLists) { names.add(utf(b)) }
        val cosmeticSite = b.int

        val hosts = HostTable(rLongs(b), rInts(b))
        val excs = HostTable(rLongs(b), rInts(b))
        val siteHash = rLongs(b); val siteFlags = rInts(b)

        val count = b.int
        val pat = PatternTable(
            count, rBytes(b), rInts(b), rInts(b), rInts(b), rLongs(b),
            rInts(b), rInts(b), rInts(b), rInts(b),
            rInts(b), rInts(b), rInts(b), rInts(b), rInts(b),
        )
        val cos = CosmeticIndex(
            rLongs(b), rInts(b), rBytes(b), rLongs(b), rInts(b), rBytes(b), rBytes(b), b.int, rBytes(b),
        )
        val query = if (version >= 3) QueryRules.fromPool(rBytes(b)) else QueryRules.EMPTY
        validate(hosts, excs, siteHash, siteFlags, pat, cos)
        val meta = FilterMeta(created, names, hosts.hashes.size, excs.hashes.size, pat.count, siteHash.size, cosmeticSite, cos.genericCount)
        return FilterSet(hosts, excs, siteHash, siteFlags, pat, cos, meta, query)
    }

    // ------------------------------------------------------------------ validation

    private fun validate(h: HostTable, e: HostTable, sh: LongArray, sf: IntArray, p: PatternTable, c: CosmeticIndex) {
        require(h.hashes.size == h.flags.size && e.hashes.size == e.flags.size && sh.size == sf.size) { "table size mismatch" }
        requireSorted(h.hashes); requireSorted(e.hashes); requireSorted(sh); requireSorted(c.siteHash); requireSorted(c.excHash)
        require(p.count >= 0 && p.patOff.size == p.count + 1 && p.meta.size == p.count && p.dom.size == p.count) { "pattern arrays" }
        require(p.patOff[0] == 0 && p.patOff[p.count] == p.patBytes.size) { "pattern offsets" }
        for (i in 0 until p.count) require(p.patOff[i] <= p.patOff[i + 1]) { "pattern offsets not monotonic" }
        validateIndex(p.tabKey, p.tabStart, p.tabLen, p.ruleIds, p.count)
        validateIndex(p.gramKey, p.gramStart, p.gramLen, p.gramRuleIds, p.count)
        for (id in p.noToken) require(id in 0 until p.count) { "no-token id" }
        for (i in 0 until p.count) {
            val d = p.dom[i]
            if (d == 0) continue
            val off = d - 1
            require(off >= 0 && off + 2 <= p.domPool.size) { "domain offset" }
            val ni = p.domPool[off]; val ne = p.domPool[off + 1]
            require(ni >= 0 && ne >= 0 && off + 2 + ni + ne <= p.domPool.size) { "domain counts" }
        }
        validateGroups(c.siteHash.size, c.siteOff, c.sitePool.size)
        validateGroups(c.excHash.size, c.excOff, c.excPool.size)
        require(c.genericCount >= 0) { "generic count" }
    }

    /** The probe loop only terminates if the table has an empty slot; bucket ranges and ids must be in bounds. */
    private fun validateIndex(key: IntArray, start: IntArray, len: IntArray, ids: IntArray, count: Int) {
        val cap = key.size
        require(cap >= 16 && (cap and (cap - 1)) == 0 && start.size == cap && len.size == cap) { "index table shape" }
        var anyEmpty = false
        for (i in 0 until cap) {
            val l = len[i]
            if (l == 0) { anyEmpty = true; continue }
            require(l > 0 && start[i] >= 0 && start[i].toLong() + l <= ids.size) { "bucket range" }
        }
        require(anyEmpty) { "index table has no empty slot (probe would not terminate)" }
        for (id in ids) require(id in 0 until count) { "rule id out of range" }
    }

    private fun validateGroups(n: Int, offs: IntArray, poolSize: Int) {
        require(offs.size == n + 1 && offs[0] == 0 && offs[n] == poolSize) { "cosmetic offsets" }
        for (i in 0 until n) require(offs[i] <= offs[i + 1]) { "cosmetic offsets not monotonic" }
    }

    private fun requireSorted(a: LongArray) {
        for (i in 1 until a.size) require(a[i - 1] <= a[i]) { "table not sorted" }
    }

    // ------------------------------------------------------------------ primitives

    // AUD8 F4: through one reused buffer (big-endian, as before), not a copy of the whole array
    private fun longs(d: DataOutputStream, a: LongArray, buf: ByteBuffer) {
        d.writeInt(a.size)
        val per = buf.capacity() / 8
        var i = 0
        while (i < a.size) {
            val n = minOf(per, a.size - i)
            buf.clear(); buf.asLongBuffer().put(a, i, n)
            d.write(buf.array(), 0, n * 8)
            i += n
        }
    }

    private fun ints(d: DataOutputStream, a: IntArray, buf: ByteBuffer) {
        d.writeInt(a.size)
        val per = buf.capacity() / 4
        var i = 0
        while (i < a.size) {
            val n = minOf(per, a.size - i)
            buf.clear(); buf.asIntBuffer().put(a, i, n)
            d.write(buf.array(), 0, n * 4)
            i += n
        }
    }

    private fun bytes(d: DataOutputStream, a: ByteArray) {
        d.writeInt(a.size)
        d.write(a)
    }

    private fun rLongs(b: ByteBuffer): LongArray {
        val n = b.int
        require(n >= 0 && n.toLong() * 8 <= b.remaining()) { "bad long array length" }
        val a = LongArray(n)
        b.asLongBuffer().get(a)
        b.position(b.position() + n * 8)
        return a
    }

    private fun rInts(b: ByteBuffer): IntArray {
        val n = b.int
        require(n >= 0 && n.toLong() * 4 <= b.remaining()) { "bad int array length" }
        val a = IntArray(n)
        b.asIntBuffer().get(a)
        b.position(b.position() + n * 4)
        return a
    }

    private fun rBytes(b: ByteBuffer): ByteArray {
        val n = b.int
        require(n >= 0 && n <= b.remaining()) { "bad byte array length" }
        val a = ByteArray(n)
        b.get(a)
        return a
    }

    private fun utf(b: ByteBuffer): String {
        val n = b.short.toInt() and 0xFFFF
        require(n <= b.remaining()) { "bad string length" }
        val a = ByteArray(n)
        b.get(a)
        return String(a, Charsets.UTF_8)
    }
}
