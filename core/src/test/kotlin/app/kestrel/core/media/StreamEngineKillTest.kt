package app.kestrel.core.media

import app.kestrel.core.download.Action
import app.kestrel.core.download.DlState
import app.kestrel.core.download.Reason
import app.kestrel.core.media.Fmp4Builder.T
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** VDL1: whatever happens at whatever moment (the app is ended, Cancel, Pause, a full disk, a sound file that is gone), a film with separate sound ends whole or not at all, and nothing is fetched twice or left behind. */
class StreamEngineKillTest {
    private val apps = java.util.concurrent.CopyOnWriteArrayList<App>()
    @After fun cleanup() { for (a in apps) a.bury(); apps.clear() }
    private fun app(disk: Disk = Disk(), cdn: Cdn2 = Cdn2(), conns: Int = 1, active: Int = 2, ckpt: Long = 0, converts: Boolean = false) = App(disk, cdn, conns = conns, active = active, ckpt = ckpt, fin = { FinB(it, converts) }).also { apps.add(it) }
    private val film = "top=[ftyp, wide, mdat, moov] ms=10052 pictures=240 sound=470"
    private val one = listOf("Film - 1080p.mp4")

    /** Every touch of the disk is a moment to die at; the last ones (index, publishing, clearing the sound away) are all tried, the earlier ones in steps. */
    private fun moments(total: Long): List<Long> = ((1L..total step 7) + (maxOf(1L, total - 24)..total)).distinct()
    private fun whole(src: (Cdn2) -> StreamSource, active: Int = 2): Long { val h = app(active = active); val id = h.engine.enqueue(src(h.cdn)); h.done(id); h.idle(); return h.proc.ops.get() }

    private fun endedAnywhere(src: (Cdn2) -> StreamSource, active: Int = 2) {
        val total = whole(src, active); val bad = ArrayList<String>(); var late = 0
        for (k in moments(total)) {
            cleanup(); val h = app(active = active); h.proc.killAt = k; val id = h.engine.enqueue(src(h.cdn))
            val end = System.currentTimeMillis() + 10_000
            while (!h.proc.dead && System.currentTimeMillis() < end && !(h.disk.rows[id]?.state == DlState.COMPLETED && h.engine.threadsAlive() == 0)) Thread.sleep(1)
            if (!h.proc.dead) continue
            Thread.sleep(3); h.exec.shutdownNow()
            // (ended before the picture and its sound had both been written down: a download that had not begun)
            val began = h.disk.rows[id]?.let { r -> r.companionId == 0L && r.state == DlState.COMPLETED || h.disk.rows.size == 2 } ?: false
            // (or in the moment between the making of a file and the note of it: the picture's, or its sound's, which begins at the same time on another thread; Android clears such an unpublished file away)
            val unnoted = h.disk.files.values.any { f -> !f.deleted && h.disk.rows.values.none { it.destUri == f.uri } }
            if (!began || unnoted && h.disk.rows.values.any { it.destUri == null && it.state != DlState.COMPLETED }) continue
            val allIn = h.disk.rows.values.all { it.next == 10 }                                              // every part is written down as being in the file: from here on nothing may be asked for again
            val before = h.cdn.requests.size; val at = h.proc.trace.firstOrNull(); if (allIn) late++
            val h2 = app(h.disk, h.cdn, active = active).start()
            try {
                val d = h2.done(id); h2.idle(); val f = Pairs.film(h2.bytes(d)); val again = h.cdn.requests.size - before
                if (f != film) bad.add("$at: $f note=${d.note}")
                if (h2.disk.left() != one || h2.disk.rows.size != 1) bad.add("$at: left ${h2.disk.left()} ${h2.rows()}")
                if (allIn && again > 0) bad.add("$at: $again parts fetched again: ${h.cdn.requests.drop(before)}")
            } catch (e: Throwable) { bad.add("$at: ${e.message?.take(200)}") }
        }
        assertEquals("$total moments", "", bad.joinToString("\n")); assertTrue("the last moments were among them ($late)", late >= 5)
    }

    @Test(timeout = 180_000) fun endedAtAnyMomentTheFilmIsStillWholeAndNothingIsFetchedTwice() = endedAnywhere({ Pairs.pair(it) })
    @Test(timeout = 180_000) fun alsoWithOneDownloadAtATime() = endedAnywhere({ Pairs.pair(it, sound = Pairs.aac) }, active = 1)

    @Test(timeout = 180_000) fun cancelledAtAnyMomentNothingStays() {
        val total = whole({ Pairs.pair(it) }); val bad = ArrayList<String>()
        for (slow in listOf(0L, 60L)) for (k in moments(total)) {
            cleanup(); val h = app(); val s = Pairs.pair(h.cdn); var id = 0L; var at = ""
            h.proc.actAt = k; h.proc.act = { w -> at = w; h.engine.cancel(id); Thread.sleep(slow) }
            id = h.engine.enqueue(s)
            val end = System.currentTimeMillis() + 8000; while (at.isEmpty() && System.currentTimeMillis() < end && h.disk.rows[id]?.state != DlState.COMPLETED) Thread.sleep(1)
            if (at.isEmpty()) continue
            h.until("gone or done at $at") { h.engine.view(id).let { it == null || it.state == DlState.COMPLETED } }; h.idle(); h.idle()
            val d = h.engine.view(id)
            if (d == null) { if (h.disk.left().isNotEmpty() || h.disk.rows.isNotEmpty()) bad.add("$at slow=$slow: ${h.disk.left()} ${h.rows()}") }
            else if (Pairs.film(h.bytes(d)) != film || h.disk.left() != one) bad.add("$at slow=$slow: not cancelled and ${Pairs.film(h.bytes(d))} ${h.disk.left()}")
        }
        assertEquals("", bad.joinToString("\n"))
    }

    @Test(timeout = 60_000) fun aPairThatWasPausedAndResumedBeforeTheAppEndedDoesNotHang() {
        val h = app(active = 1); h.cdn.stall = { it.contains("/v/5") }
        val id = h.engine.enqueue(Pairs.pair(h.cdn)); h.until("the picture stands at its sixth part") { h.cdn.requests.any { it.startsWith("v/5") } }
        h.engine.pause(id); h.await(id, "paused") { it?.state == DlState.PAUSED_USER }; h.idle(); h.engine.resume(id); h.await(id, "goes on") { it?.state == DlState.RUNNING }; Thread.sleep(60)
        h.kill(); h.cdn.stall = { false }
        val h2 = app(h.disk, h.cdn, active = 1).start(); val d = h2.done(id); h2.idle()
        assertEquals(film, Pairs.film(h2.bytes(d))); assertFalse("nothing keeps the tablet awake", h2.engine.needsService())
    }

    @Test(timeout = 60_000) fun theHiddenSoundOfAFailedFilmDoesNotDownloadByItself() {
        val h = app(); h.cdn.status = { if (it.contains("/v/3")) 403 else null }; h.cdn.stall = { it.contains("/a/4") }
        val id = h.engine.enqueue(Pairs.pair(h.cdn)); h.failed(id); h.idle(); h.kill(); h.cdn.stall = { false }; h.cdn.requests.clear()
        val h2 = app(h.disk, h.cdn).start(); h2.engine.resumeAll(); Thread.sleep(250)
        assertEquals(emptyList<String>(), h2.cdn.requests.toList())
        h.cdn.status = { null }; h2.engine.resume(id); h2.await(id, "tried again") { it?.state != DlState.FAILED }
        assertEquals("but Retry brings the whole film", film, Pairs.film(h2.bytes(h2.done(id)))); h2.idle(); assertEquals(one, h2.disk.left())
    }

    @Test(timeout = 60_000) fun aSoundFileThatIsGoneIsFetchedAgain() {
        val h = app(); h.cdn.stall = { it.contains("/v/5") }
        val id = h.engine.enqueue(Pairs.pair(h.cdn)); h.until("the sound is in") { h.disk.rows[id + 1]?.state == DlState.COMPLETED }
        h.engine.pause(id); h.await(id, "paused") { it?.state == DlState.PAUSED_USER }; h.idle(); h.kill()
        h.disk.files.values.first { it.name.contains("sound") }.deleted = true                                // Android cleared it away after a week, or a file manager did
        h.cdn.stall = { false }; val h2 = app(h.disk, h.cdn).start(); h2.engine.resume(id)
        val d = h2.done(id); h2.idle(); assertEquals(film, Pairs.film(h2.bytes(d))); assertEquals(one, h2.disk.left()); assertEquals(null, d.note)
    }

    @Test(timeout = 60_000) fun onlyTheSoundIsCopyProtected() {
        val h = app(); val id = h.engine.enqueue(Pairs.pair(h.cdn, T(1, false, 48000, Fmp4Builder.sound("enca"))))
        assertEquals(Reason.DRM, h.failed(id).reason); h.idle(); assertEquals("no silent film is left", emptyList<String>(), h.disk.visible())
    }

    @Test(timeout = 60_000) fun aFileThatAndroidConvertedNeedsNoFixing() {
        val h = app(converts = true); val sb = StringBuilder("#EXTM3U\n#EXT-X-TARGETDURATION:4\n")
        for (k in 0 until 3) { h.cdn.files["${Pairs.B}t/$k.ts"] = ByteArray(188 * 50) { if (it % 188 == 0) 0x47 else 7 }; sb.append("#EXTINF:4.0,\n$k.ts\n") }
        val d = h.done(h.engine.enqueue(StreamSource("${Pairs.B}t/i.m3u8", sb.append("#EXT-X-ENDLIST\n").toString(), null, "Clip")))
        assertEquals("Clip.mp4", d.name); assertEquals(null, d.note); assertFalse(Action.FIX_VIDEO in d.actions)
    }

    @Test(timeout = 60_000) fun aPrivatePairLeavesNoRecordAndNoOpenFile() {
        val h = app(); val id = h.engine.enqueue(Pairs.pair(h.cdn, priv = true)); val d = h.done(id); h.idle()
        assertEquals(film, Pairs.film(h.bytes(d))); assertTrue(h.disk.rows.isEmpty()); assertEquals(one, h.disk.left()); assertEquals(emptyList<String>(), h.proc.open())
    }

    /** Advertising that both lists name (here in front of the film and once inside it) is not fetched; the sound stays with its picture, also when the app was ended on the way. */
    @Test(timeout = 60_000) fun advertisingInFrontAndSeparateSound() {
        val names = HashMap<List<Byte>, Int>(); Fmp4Builder.bytesOf(Pairs.au).forEachIndexed { i, x -> names[x] = i }
        for (ads in listOf(setOf(0, 1), setOf(0, 1, 5), setOf(5), setOf(0, 1, 2, 8))) for (ended in listOf(false, true)) for (sound in listOf(Pairs.opus, Pairs.aac)) {
            val tag = { k: Int -> (if (k in ads && k - 1 !in ads) "#EXT-X-CUE-OUT:${generateSequence(k) { it + 1 }.takeWhile { it in ads }.count()}.0\n" else if (k !in ads && k - 1 in ads) "#EXT-X-CUE-IN\n" else "") }
            val h = app(); h.cdn.stall = { ended && it.contains("/v/") && (Pairs.num(it) ?: 0) >= 6 }; val id = h.engine.enqueue(Pairs.pair(h.cdn, sound = sound, tag = tag)); var g = h
            if (ended) { h.until("the sound is in") { h.disk.rows[id + 1]?.state == DlState.COMPLETED }; h.kill(); h.exec.shutdownNow(); val c = Cdn2(); c.files.putAll(h.cdn.files); g = app(h.disk, c).start() }
            val f = g.bytes(g.done(id)); g.idle(); val r = Mp4Reader(f); val say = "advertising $ads, ended=$ended, ${if (sound === Pairs.aac) "AAC" else "Opus"}"
            assertEquals(say, (10 - ads.size) * 24, r.track("vide")!!.samples.size); val a = r.track("soun"); assertTrue("$say: there is sound", a != null)
            val got = Fmp4Builder.contents(f, "soun").map { names[it]!! }; assertTrue("$say: ${got.size} frames", got.size in (10 - ads.size) * 47 - 6..(10 - ads.size) * 47); assertEquals(one, g.disk.left())
            for ((k, i) in got.withIndex()) { val part = i / 47; assertTrue("$say: sound of an advertisement", part !in ads); val want = i * 1024L - ads.count { it < part } * 48048L; assertTrue("$say: frame $i at ${a!!.samples[k].dts}, not $want", Math.abs(a.samples[k].dts - want) < 48 * 60) }
        }
    }
}
