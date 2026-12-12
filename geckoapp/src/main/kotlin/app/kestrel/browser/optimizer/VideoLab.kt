package app.kestrel.browser.optimizer

import android.app.Activity
import android.graphics.Color
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.view.FrameMetrics
import android.view.Gravity
import android.view.ViewGroup
import android.view.Window
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.analytics.AnalyticsListener
import app.kestrel.browser.Io
import app.kestrel.browser.data.Prefs
import app.kestrel.browser.diag.Health
import app.kestrel.browser.web.PictureSurface
import app.kestrel.browser.web.PlayerFactory
import app.kestrel.core.media.VideoPicture
import app.kestrel.core.optimizer.VideoLabRow

/**
 * ATV2e (owner 2026-12-12: "Textureview looks better on this tablet, but it is probably better to use surfaceview but force opengl rendering"; research/AUTOTUNE_V2_VERIFICATION.md B12): at the end of every
 * Auto-tune run Kestrel's OWN player plays a bundled 30 and 60 fps clip with each picture path (TextureView, plain SurfaceView, the own GL renderer on a SurfaceView where it can run) through the same
 * [PictureSurface] and [PlayerFactory] the real players use, and records what each path cost: pictures shown and dropped, the app window's own frames and late frames (FrameMetrics), the app's processor time.
 * Main thread only; one case after the other; about 90 seconds. A crash of the own renderer is caught by its marker file like in the real players (then Automatic gives it up and the lab skips it).
 */
@OptIn(UnstableApi::class)
class VideoLab(private val act: Activity, private val parent: FrameLayout, private val server: BenchServer, private val cpuTicks: () -> Long, private val ticksPerSecond: Long) {
    private class Case(val clip: Int, val mode: Int, val asked: String)

    private val prefs = Prefs.get(act.applicationContext)
    private val rows = ArrayList<VideoLabRow>()
    private var cases: List<Case> = emptyList()
    private var stopped = false
    var skipNote = ""; private set

    fun stop() { stopped = true }

    fun run(done: (List<VideoLabRow>) -> Unit) {
        val ownOk = Build.VERSION.SDK_INT <= VideoPicture.OWN_MAX_SDK && !prefs.vidOwnGaveUp
        if (!ownOk) skipNote = if (prefs.vidOwnGaveUp) "the own GL renderer stopped the app once on this tablet, so it is not tried again" else "the own GL renderer needs Android 13 or older"
        cases = listOf(30, 60).flatMap { fps -> listOfNotNull(Case(fps, VideoPicture.SHARP, "TextureView"), Case(fps, VideoPicture.SMOOTH, "SurfaceView"), if (ownOk) Case(fps, VideoPicture.OWN, "own GL on SurfaceView") else null) }
        next(0, done)
    }

    private fun next(i: Int, done: (List<VideoLabRow>) -> Unit) {
        if (stopped || i >= cases.size) { done(rows.toList()); return }
        try { one(cases[i]) { r -> rows.add(r); Health.log("opt", "videolab", "${r.clipFps}fps ${r.asked}: ${r.path} shown=${"%.1f".format(r.shownFps)} dropped=${r.dropped} window=${r.windowFrames} late17=${r.windowLate17} cpu=${"%.0f".format(r.cpuPct)}% ${r.note}"); Io.main.postDelayed({ next(i + 1, done) }, 600) } }
        catch (e: Exception) { rows.add(VideoLabRow(cases[i].clip, cases[i].asked, "-", 0.0, 0, 0, 0, 0, 0, 0, 0, 0.0, "the case could not start: ${e.javaClass.simpleName}")); Io.main.postDelayed({ next(i + 1, done) }, 600) }
    }

    private fun one(c: Case, done: (VideoLabRow) -> Unit) {
        val box = FrameLayout(act).apply { setBackgroundColor(Color.BLACK) }
        parent.addView(box, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        val notes = ArrayList<String>()
        box.addView(android.widget.TextView(act).apply { text = "Video test ${cases.indexOf(c) + 1} of ${cases.size}: ${c.clip} pictures a second, ${c.asked}"; setTextColor(Color.WHITE); textSize = 14f; setPadding(24, 16, 24, 16) },
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.START))
        val pic = PictureSurface(box, false, { c.mode }, act.applicationContext.filesDir,
            { prefs.vidOwnGaveUp = true; if (prefs.videoPicture == VideoPicture.OWN) prefs.videoPicture = VideoPicture.AUTO }, { line -> synchronized(notes) { notes.add(line) } }) { prefs.vidOwnGaveUp }
        val w = parent.width.coerceAtLeast(320); val h = w * 9 / 16
        box.addView(pic.view, FrameLayout.LayoutParams(w, h, Gravity.CENTER))
        val built = PlayerFactory.create(act.applicationContext, server.file("lab${c.clip}.mp4"), emptyList(), pic)
        val p = built.player
        var firstFrame = false; var finished = false
        // window frames, counted on a thread of their own while [measuring]
        val ht = HandlerThread("videolab-frames").apply { start() }
        val measuring = java.util.concurrent.atomic.AtomicBoolean(false)
        var frames = 0; var late17 = 0; var late33 = 0
        val fm = Window.OnFrameMetricsAvailableListener { _, m, _ -> if (measuring.get()) { val ns = m.getMetric(FrameMetrics.TOTAL_DURATION); synchronized(this) { frames++; if (ns > 16_700_000L) late17++; if (ns > 33_300_000L) late33++ } } }
        try { act.window.addOnFrameMetricsAvailableListener(fm, Handler(ht.looper)) } catch (e: Exception) { notes.add("no frame metrics") }
        fun end(note: String, r0: IntArray?, cpu0: Long, t0: Long) {
            if (finished) return
            finished = true
            measuring.set(false)
            val dc = p.videoDecoderCounters?.also { it.ensureUpdated() }
            val secs = (android.os.SystemClock.elapsedRealtime() - t0) / 1000.0
            val path = if (pic.own) "own GL on SurfaceView" else if (pic.sharp) "TextureView" else "SurfaceView"
            val cpuPct = if (secs > 0) (cpuTicks() - cpu0).toDouble() / ticksPerSecond / secs * 100.0 else 0.0
            try { act.window.removeOnFrameMetricsAvailableListener(fm) } catch (e: Exception) { /* gone */ }
            ht.quitSafely()
            try { pic.release() } catch (e: Exception) { /* released */ }
            try { p.release() } catch (e: Exception) { /* released */ }
            parent.removeView(box)
            val own = synchronized(notes) { notes.filter { it.contains("own renderer") || it.contains("stopped") }.joinToString("; ") }
            val row = if (r0 == null || dc == null) VideoLabRow(c.clip, c.asked, path, secs, 0, 0, 0, 0, 0, 0, 0, cpuPct, note.ifEmpty { "no picture" } + (if (own.isNotEmpty()) "; $own" else ""))
                else synchronized(this) { VideoLabRow(c.clip, c.asked, path, secs, dc.renderedOutputBufferCount - r0[0], dc.droppedBufferCount - r0[1], dc.skippedOutputBufferCount - r0[2], dc.maxConsecutiveDroppedBufferCount, frames, late17, late33, cpuPct, (note + (if (own.isNotEmpty()) "; $own" else "")).trim().trimStart(';').trim()) }
            done(row)
        }
        p.addListener(object : Player.Listener {
            override fun onVideoSizeChanged(size: VideoSize) { pic.choose(p) }
            override fun onTracksChanged(tracks: Tracks) { pic.choose(p) }
            override fun onPlayerError(error: PlaybackException) { end("player error ${error.errorCodeName}", null, cpuTicks(), android.os.SystemClock.elapsedRealtime()) }
        })
        p.addAnalyticsListener(object : AnalyticsListener {
            override fun onRenderedFirstFrame(eventTime: AnalyticsListener.EventTime, output: Any, renderTimeMs: Long) {
                if (firstFrame) return
                firstFrame = true
                // 2 s to settle (the view swap once the frame rate is known, the codec warming up), then an 8 s window
                Io.main.postDelayed({
                    if (finished) return@postDelayed
                    val dc = p.videoDecoderCounters?.also { it.ensureUpdated() }
                    val r0 = dc?.let { intArrayOf(it.renderedOutputBufferCount, it.droppedBufferCount, it.skippedOutputBufferCount) }
                    val cpu0 = cpuTicks(); val t0 = android.os.SystemClock.elapsedRealtime()
                    synchronized(this@VideoLab) { frames = 0; late17 = 0; late33 = 0 }
                    measuring.set(true)
                    Io.main.postDelayed({ end("", r0, cpu0, t0) }, 8_000)
                }, 2_000)
            }
        })
        p.repeatMode = Player.REPEAT_MODE_ONE
        p.volume = 0f
        p.setMediaSource(built.source)
        pic.bind(p)
        p.prepare()
        p.playWhenReady = true
        Io.main.postDelayed({ if (!firstFrame) end("no picture within 10 s", null, cpuTicks(), android.os.SystemClock.elapsedRealtime()) }, 10_000)
    }
}
