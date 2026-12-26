package app.kestrel.core.media
import org.junit.Test
import java.io.File
class FragLabTmp {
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
