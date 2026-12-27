package app.kestrel.core.media

import app.kestrel.core.download.DlState
import app.kestrel.core.media.Fmp4Builder.S
import app.kestrel.core.media.Fmp4Builder.T
import app.kestrel.core.media.Fmp4Builder.Traf
import app.kestrel.core.media.Fmp4Builder.V
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Random

/** VDL1: films put together at random (advertising both lists name, stretches of another format, one clock or one per stretch, sound as fragments or bare AAC, the app ended on the way): pictures and sound of the film are all there, in their place, and nothing else. */
class StreamEnginePairsTest {
    private val adV = T(1, true, 24000, Fmp4Builder.picture(w = 640, h = 360, conf = "other"), 640, 360)
    private fun num(id: Int, size: Int) = ByteArray(size) { j -> if (j < 4) ((id shr (6 * j)) and 0x3F).toByte() else 0 }
    private fun numberOf(f: ByteArray, at: Long) = (0 until 4).sumOf { (f[at.toInt() + it].toInt() and 0x3F) shl (6 * it) }
    private fun adts(id: Int): ByteArray { val n = 128; return byteArrayOf(0xFF.toByte(), 0xF1.toByte(), (0x40 or (3 shl 2)).toByte(), (0x80 or (n shr 11)).toByte(), (n shr 3).toByte(), (((n and 7) shl 5) or 0x1F).toByte(), 0xFC.toByte()) + num(id, 121) }
    private fun id3(pts: Long): ByteArray { val body = "com.apple.streaming.transportStreamTimestamp".toByteArray() + 0 + ByteArray(8) { (pts shr (56 - 8 * it)).toByte() }; val frame = "PRIV".toByteArray() + byteArrayOf(0, 0, 0, body.size.toByte(), 0, 0) + body; return "ID3".toByteArray() + byteArrayOf(4, 0, 0, 0, 0, 0, frame.size.toByte()) + frame }
    @Test(timeout = 180_000) fun filmsPutTogetherAtRandomKeepTheirSound() {
        var n = 0; val say = ArrayList<String>(); val B = Pairs.B
        val from = (System.getenv("KESTREL_PAIRS") ?: "1").toInt()
        for (seed in from until from + 40) { val r = Random(seed.toLong() * -7046029254386353131L xor 0x5DEECE66DL)
            // runs: 'F' film, 'C' advertising named by both lists, 'O' other format
            val runs = ArrayList<Pair<Char, Int>>(); val q = 1 + r.nextInt(5); for (i in 0 until q) runs.add(listOf('F', 'C', 'O', 'F')[r.nextInt(4)] to 1 + r.nextInt(4)); runs.add(r.nextInt(runs.size + 1), 'F' to 10 + r.nextInt(6))
            val packed = r.nextInt(3) == 0; val own = r.nextBoolean(); val snd = if (r.nextBoolean()) Pairs.aac else Pairs.opus; val apartLen = r.nextInt(3) == 0
            val cdn = Cdn2(); cdn.files["${B}v/film.mp4"] = Fmp4Builder.init(V); cdn.files["${B}v/ad.mp4"] = Fmp4Builder.init(adV); cdn.files["${B}a/init.mp4"] = Fmp4Builder.init(snd)
            val vp = StringBuilder("#EXTM3U\n#EXT-X-VERSION:7\n#EXT-X-TARGETDURATION:2\n"); val ap = StringBuilder(vp); if (!packed) ap.append("#EXT-X-MAP:URI=\"init.mp4\"\n")
            var main = ' '; var keptS = 0; val keep = BooleanArray(runs.size); for ((u, x) in runs.withIndex()) { if (x.first == 'C') continue; if (main == ' ' || x.first == main) { main = x.first; keep[u] = true; keptS += x.second } else if (x.second > keptS) { java.util.Arrays.fill(keep, false); keep[u] = true; main = x.first; keptS = x.second } }
            var k = 0; var sf = 0; val want = HashMap<Int, Long>(); var film = 0L; var pics = 0; var clock = 0
            for ((u, run) in runs.withIndex()) { val (kind, len) = run; val local0 = if (own) 0 else clock
                if (u > 0) { vp.append("#EXT-X-DISCONTINUITY\n"); ap.append("#EXT-X-DISCONTINUITY\n") }
                vp.append("#EXT-X-MAP:URI=\"${if (kind == 'O') "ad" else "film"}.mp4\"\n"); if (kind == 'C') { vp.append("#EXT-X-CUE-OUT:${len * 1.002 + 0.05}\n"); ap.append("#EXT-X-CUE-OUT:${len * 1.002 + 0.05}\n") }
                var f = 0; val base = local0 * 47L * 1024
                for (j in 0 until len) {
                    val s = (0 until 24).map { S(ByteArray(60 + it), 1002, 0, it == 0) }                       // 24 x 1002 / 24000 = 1.002 s, 47 x 1024 / 48000 = 1.0027 s
                    cdn.files["${B}v/$k.m4s"] = Fmp4Builder.fragment(Traf(if (kind == 'O') adV else V, (local0 + j) * 24L * 1002, s)); vp.append("#EXTINF:1.002,\n$k.m4s\n")
                    val au = (0 until 47).map { val id = ++sf; if (keep[u]) want[id] = film + (f + it) * 1024L; id }
                    cdn.files["${B}a/$k.${if (packed) "aac" else "m4s"}"] = if (packed) id3((base + f * 1024L) * 90000 / 48000) + au.map { adts(it) }.reduce { x, y -> x + y } else Fmp4Builder.fragment(Traf(snd, base + f * 1024L, au.map { S(num(it, 90), 1024, 0, true) }))
                    ap.append("#EXTINF:1.002,\n$k.${if (packed) "aac" else "m4s"}\n"); f += 47; k++
                }
                if (kind == 'C') { vp.append("#EXT-X-CUE-IN\n"); ap.append("#EXT-X-CUE-IN\n") }
                if (keep[u]) { film += len * 24L * 1002 * 2; pics += len * 24 }; clock += len
            }
            vp.append("#EXT-X-ENDLIST\n"); ap.append("#EXT-X-ENDLIST\n")
            val src = StreamSource("${B}v/index.m3u8", vp.toString(), null, "Film", companion = StreamSource("${B}a/index.m3u8", ap.toString(), null, "Film (sound)", ext = if (packed) "aac" else "m4a"))
            val h = App(cdn = cdn, conns = 1 + r.nextInt(3), active = 1 + r.nextInt(2), ckpt = 0, fin = { FinB(it) }); h.cdn.delayMs = r.nextInt(2).toLong(); if (r.nextBoolean()) h.proc.killAt = 6L + r.nextInt(120)
            val what = "seed $seed ${runs.joinToString("") { "${it.first}${it.second} " }}packed=$packed own=$own kill=${h.proc.killAt}"; var g = h
            try {
                val id = h.engine.enqueue(src); val end = System.currentTimeMillis() + 20_000
                while (!h.proc.dead && System.currentTimeMillis() < end && !(h.disk.rows[id]?.state == DlState.COMPLETED && h.engine.threadsAlive() == 0)) Thread.sleep(1)
                if (h.proc.dead) { Thread.sleep(3); if (h.disk.rows[id]?.let { it.state == DlState.COMPLETED || h.disk.rows.size == 2 && it.destUri != null } != true) { h.bury(); continue }     // (it had not really begun)
                   ; val c = Cdn2(); c.files.putAll(cdn.files); g = App(h.disk, c, conns = 2, active = 2, ckpt = 0, fin = { FinB(it) }).start() }
                val d = g.done(id); g.idle(); val f = g.bytes(d); val m = Mp4Reader(f); val sn = m.track("soun")?.samples.orEmpty(); var off = 0; var foreign = 0; val seen = HashSet<Int>()
                for (s in sn) { val i = numberOf(f, s.offset); val w = want[i]; if (w == null) foreign++ else { seen.add(i); if (Math.abs(s.dts - w) > 48 * 90) off++ } }
                val p = ArrayList<String>(); if (m.track("vide")!!.samples.size != pics) p.add("pictures ${m.track("vide")!!.samples.size} of $pics"); if (off > 0) p.add("$off out of place"); if (foreign > 2 * runs.size) p.add("$foreign foreign"); if (want.size - seen.size > 3 * runs.size) p.add("${want.size - seen.size} of ${want.size} missing"); if (g.disk.left().size != 1) p.add("left ${g.disk.left()}")
                n++; if (p.isNotEmpty()) { say.add("$what: $p note=${d.note}") }
            } catch (e: Throwable) { n++; say.add("$what: ${e.message?.take(300)}") }
            h.bury(); if (g !== h) g.bury()
        }
        assertEquals("$n films", "", say.joinToString("\n"))
    }
}
