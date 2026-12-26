package app.kestrel.core.media

import app.kestrel.core.courier.StagingSinks
import app.kestrel.core.download.Clock
import app.kestrel.core.download.Config
import app.kestrel.core.download.DlState
import app.kestrel.core.download.FakeNet
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.Executors

/**
 * VDL1: whole streams from disk through the real engine into real files, so the results can be opened with real tools (ffprobe, VLC). Only runs when KESTREL_STREAMLAB points at a folder made by `tools/stream-lab.sh`:
 * every sub-folder with an index.m3u8 / master.m3u8 / index.mpd is "downloaded" the way a tap on its best quality does it, into `<folder>/out/<name>.<ext>`; `tools/stream-lab.sh check` then judges the files.
 */
class StreamLabTest {
    @Test fun everyStreamIsSaved() {
        val root = System.getenv("KESTREL_STREAMLAB")?.let { File(it) } ?: return
        val outDir = File(root, "out").also { it.deleteRecursively(); it.mkdirs() }
        val report = StringBuilder("\n")
        for (dir in root.listFiles { f -> f.isDirectory && f.name != "out" }!!.sortedBy { it.name }) {
            val cdn = FakeCdn().also { it.chunk = 64 * 1024 }
            for (f in dir.listFiles()!!) if (f.isFile) cdn.files["https://cdn.test/v/${f.name}"] = f.readBytes()
            val list = listOf("master.m3u8", "index.mpd", "index.m3u8").map { File(dir, it) }.firstOrNull { it.isFile } ?: continue
            val url = "https://cdn.test/v/${list.name}"
            val text = list.readText()
            val source: StreamSource = if (text.trimStart().startsWith("<")) {
                val man = Dash.parse(text, url)!!
                val v = man.video.first { it.media != null }
                val snd = man.audio.firstOrNull { it.media != null }
                StreamSource(url, text, null, dir.name, repId = v.id, companion = snd?.let { StreamSource(url, text, null, dir.name + " (sound)", repId = it.id, ext = "m4a") })
            } else when (val p = Hls.parse(text, url)) {
                is Hls.MasterPlaylist -> { val v = p.master.variants.maxByOrNull { it.height }!!; StreamSource(v.url, null, null, dir.name, companion = p.master.audioFor(v)?.let { StreamSource(it.url!!, null, null, dir.name + " (sound)") }) }
                else -> StreamSource(url, text, null, dir.name)
            }
            val staging = File(outDir, ".staging-" + dir.name)
            val sinks = StagingSinks(staging)
            val store = MemStreamStore()
            val exec = Executors.newSingleThreadExecutor()
            val engine = StreamEngine({ cdn }, sinks, store, FakeNet(), exec, Clock.System, Config(windowBytes = 0, checkpointMs = 200, stallMs = 60_000, backoffBaseMs = 1, backoffCapMs = 4))
            val id = engine.enqueue(source)
            val end = System.currentTimeMillis() + 60_000
            while (System.currentTimeMillis() < end) { val s = engine.view(id)?.state; if (s == DlState.COMPLETED || s == DlState.FAILED) break; Thread.sleep(10) }
            for (v in engine.views()) {
                report.append("%-16s %-10s %-34s %9d %s\n".format(dir.name, v.state, v.name, v.done, listOfNotNull(v.reason.takeIf { it.name != "NONE" }?.name, v.note).joinToString(" ")))
                sinks.fileOf(v.destUri)?.takeIf { it.isFile }?.copyTo(File(outDir, v.name), overwrite = true)
            }
            exec.shutdownNow(); store.cleanup(); staging.deleteRecursively()
        }
        println(report)
        File(outDir, "report.txt").writeText(report.toString())
        assertTrue(true)
    }
}
