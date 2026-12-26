package app.kestrel.core.media
import org.junit.Test
import java.io.File
class FragLabTmp {
    class Growing(val whole: ByteArray, val breaks: LongArray = LongArray(0), override val runs: Int = 1) : SideSource {
        override var length = 0L
        override var epoch: Any? = 1
        override fun breaks() = breaks
        override fun read(pos: Long, b: ByteArray, off: Int, len: Int): Int { val n = minOf(len.toLong(), length - pos).toInt(); if (n <= 0) return -1; System.arraycopy(whole, pos.toInt(), b, off, n); return n }
    }
    /** Folders p_NAME (picture: init.mp4, N.seg, side.bin = the joined sound, kind.txt = ts|mp4). */
    @Test fun sides() {
        val dir = System.getenv("SIDELAB") ?: return
        for (d in File(dir).listFiles()!!.filter { it.isDirectory }.sorted()) for (mode in listOf("slow", "whole", "late")) {
            val g = Growing(File(d, "side.bin").readBytes())
            if (mode == "whole") g.length = g.whole.size.toLong()
            val out = MemOut()
            val ts = File(d, "0.seg").readBytes()[0].toInt() == 0x47
            val m: StreamMux = if (ts) TsToMp4(out, MemJournal(), {}, 0L, side = g) else FragToMp4(out, MemJournal(), {}, 0L, side = g)
            m.startFresh()
            val init = File(d, "init.mp4")
            val segs = d.listFiles()!!.filter { it.name.endsWith(".seg") }.sortedBy { it.name.substringBefore('.').toInt() }
            segs.forEachIndexed { i, f ->
                m.beginSegment(i, false, 0L)
                if (i == 0 && init.isFile) m.initSection(init.readBytes())
                val b = f.readBytes(); var p = 0
                while (p < b.size) { val n = minOf(5000 + (p % 777), b.size - p); m.feed(b, p, n); p += n }
                m.endSegment()
                if (mode == "slow") g.length = g.whole.size.toLong() * (i + 1) / (segs.size + 2)
            }
            g.length = g.whole.size.toLong()
            try { val r = m.finish(); File(dir, d.name + "." + mode + ".mp4").writeBytes(out.bytes()); println("${d.name} $mode: ${r.length} ${r.warning} sound=${m.soundFrames} ${m.sideProblem}") } catch (e: Exception) { println("${d.name}: $e") }
        }
    }

    class Ram(var b: ByteArray) : MediaFile {
        var reads = 0L
        override val length get() = b.size.toLong()
        override fun read(pos: Long, b2: ByteArray, off: Int, len: Int): Int { val n = minOf(len.toLong(), b.size - pos).toInt(); if (n <= 0) return -1; System.arraycopy(b, pos.toInt(), b2, off, n); reads += n; return n }
        override fun write(pos: Long, b2: ByteArray, off: Int, len: Int) { if (pos + len > b.size) b = b.copyOf((pos + len).toInt()); System.arraycopy(b2, off, b, pos.toInt(), len) }
        override fun sync() {}
        override fun truncate(len: Long) { b = b.copyOf(len.toInt()) }
    }
    /** Joined files (../ref/NAME.mp4) repaired in place into ../fix/NAME.mp4. */
    @Test fun repair() {
        val dir = System.getenv("FIXLAB") ?: return
        val out = File(dir, "../fix").also { it.mkdirs() }
        for (f in File(dir).listFiles()!!.filter { it.name.endsWith(".mp4") }.sorted()) {
            val r = Ram(f.readBytes()); val n0 = r.length
            val x = Mp4Repair.repair(r); val again = Mp4Repair.repair(Ram(r.b.copyOf()))
            File(out, f.name).writeBytes(r.b)
            println("${f.name}: ${x.outcome} $n0 -> ${x.length} read ${r.reads}; again ${again.outcome}")
        }
    }

    @Test fun run() {
        val dir = System.getenv("FRAGLAB") ?: return
        for (d in File(dir).listFiles()!!.filter { it.isDirectory }.sorted()) {
            val out = MemOut()
            val m = FragToMp4(out, MemJournal(), {}, 0L)
            m.startFresh()
            val init = File(d, "init.mp4")
            val segs = d.listFiles()!!.filter { it.name.endsWith(".seg") }.sortedBy { it.name.substringBefore('.').toInt() }
            segs.forEachIndexed { i, f ->
                m.beginSegment(i, false, 0L)
                if (i == 0 && init.isFile) m.initSection(init.readBytes())
                val b = f.readBytes(); var p = 0
                while (p < b.size) { val n = minOf(5000 + (p % 777), b.size - p); m.feed(b, p, n); p += n }
                m.endSegment()
            }
            try { val r = m.finish(); File(dir, d.name + ".mp4").writeBytes(out.bytes()); println("${d.name}: ${r.length} ${r.warning} sound=${m.soundFrames}") } catch (e: Exception) { println("${d.name}: $e") }
        }
    }
}
