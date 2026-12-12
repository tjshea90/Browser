package app.kestrel.browser.web

import android.content.Context
import android.graphics.Color
import android.media.MediaCodecList
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import app.kestrel.browser.NativePlayerActivity
import app.kestrel.browser.diag.Health
import app.kestrel.core.media.InlineBox
import app.kestrel.core.player.GestureMath
import app.kestrel.core.player.PlayerModel
import app.kestrel.core.player.PlayerRules

/**
 * ANS55f (owner message 55: "Can the player be inside the website so the video plays but I still see the website around it?"; research/ANS55_INLINE_PLAYER.md): Kestrel's own player drawn OVER the page's own video box.
 * The same engine as the full-screen screen ([NativePlayerActivity]: Media3 ExoPlayer on a SurfaceView, the tablet's hardware decoder, the same [PlayerModel] and [PlayerControlsView]), but a view in the page area:
 * the picture is a SurfaceView with the media-overlay z-order (above the engine's own surface, below every other view of the window), the controls are Canvas drawing over it, and [InlineHost] moves the whole
 * view as the page scrolls (the engine's compositor says how far, never the page's script). It takes the touches of its box (a tap shows or hides the controls, a double tap on a side jumps 10 s) and gives a
 * drag or a pinch that starts on it to the page, so the page still scrolls. A close x ends it, the full-screen button hands the film to the full-screen screen at the same second.
 *
 * Never started without the person's tap (VideoFlow checks that). A picture that never comes (7 s of playing) or an error before the first picture ends it and the page's own player takes the film.
 * Sound stops when it ends (it is released at once: SND1). A private tab's film is not counted or logged.
 */
class InlinePlayer(ctx: Context) : FrameLayout(ctx), PlayerModel.Host, PlayerControlsView.Listener {
    interface Listener {
        /** The player ended. [fullscreen] = the full-screen button was pressed (the film goes on in the full-screen screen), [failed] = no picture ever came (the page's own player takes the film). */
        fun onEnded(why: String, positionMs: Long, fullscreen: Boolean, failed: Boolean)
        /** A drag or a pinch began on the picture: [e] is the touch in this view's own coordinates, to give to the page (the host moves it into the engine view's). */
        fun toPage(e: MotionEvent)
        /** A finger rested on the picture (a long press, LP1): the download options of the film open, as for a long press on the page's own video. */
        fun onLongPress()
        /** ANS60c: the quality button was pressed: show these rows (the host draws the list over the page area and gives the pick to [pickQuality]); [closeQuality] ends it. */
        fun openQuality(rows: List<QualitySheet.Row>)
        fun closeQuality()
        fun qualityOpen(): Boolean
    }

    var host: Listener? = null
    private val main = Handler(Looper.getMainLooper())
    private val recovery = PlayerRecovery(main) { e, t -> say(e, t) }     // RVW3 PB1: a link that drops in the middle of a film is tried again, the film does not end
    private val pic = PictureSurface(this, true, { app.kestrel.browser.data.Prefs.get(ctx.applicationContext).videoPicture }, ctx.applicationContext.filesDir, { app.kestrel.browser.data.Prefs.get(ctx.applicationContext).let { pp -> pp.vidOwnGaveUp = true; if (pp.videoPicture == app.kestrel.core.media.VideoPicture.OWN) pp.videoPicture = app.kestrel.core.media.VideoPicture.AUTO } }, { say("picture", it) }) { app.kestrel.browser.data.Prefs.get(ctx.applicationContext).vidOwnGaveUp }   // TV1: a SurfaceView above the engine's own surface, or a TextureView for a film that can afford the sharper picture
    private val controls = PlayerControlsView(ctx).apply { inline = true }
    private var player: ExoPlayer? = null
    private var quality: PlayerQuality? = null            // ANS60c: the quality list (the same rules as the full-screen player's)
    private var meter: PlaybackMeter? = null              // ANS60d: what the playback really did (start-up, waits, link speed), one line per film
    private val model = PlayerModel(this)
    private var priv = false
    var url = ""; private set
    /** PERF5b: the other qualities of the film that plays (kept until the host has been told that it ended: the full-screen screen carries them on). */
    var altsPlaying: List<app.kestrel.core.media.SiblingQualities.Alt> = emptyList(); private set
    private var built: PlayerFactory.Built? = null
    private var ack = 0
    private var muted = false
    private var startedAt = 0L
    private var firstPictureAt = 0L
    private var playingSince = 0L
    private var picW = 0
    private var picH = 0
    private var pixelRatio = 1f
    private var pausedByEdge = false
    private var downX = 0f
    private var downY = 0f
    private var downT = 0L
    private var passing = false
    private var downCopy: MotionEvent? = null
    private var longFired = false
    // ANS57 + ANS60a (owner messages 57 and 60): VLC-style gestures with NO long press: a sideways drag on the film seeks, a vertical drag at its left / right side changes the brightness / volume, and a vertical drag that begins
    // in its middle strip is the PAGE's (it scrolls; so does a drag on the page around the film). Settings > "Gestures inside the page need a long press" brings the older rule back (a plain drag is the page's, gestures need the rest first).
    private var gestures: VideoGestures? = null
    private fun gesturesOrNull(): VideoGestures? {
        val prefs = app.kestrel.browser.data.Prefs.get(context.applicationContext)
        if (!prefs.videoGestures) return null
        gestures?.let { return it }
        val a = context as? android.app.Activity ?: return null
        val g = VideoGestures(a, object : VideoGestures.Surface {
            override val viewWidth: Int get() = this@InlinePlayer.width
            override val viewHeight: Int get() = this@InlinePlayer.height
            override fun positionMs(): Long = this@InlinePlayer.positionMs
            override fun lengthMs(): Long { val p = player ?: return 0L; if (p.isCurrentMediaItemLive) return 0L; val d = p.duration; return if (d == C.TIME_UNSET || d <= 0L) 0L else d }
            override fun tap(xFraction: Double) { model.onTap((xFraction * 1000).toInt()); flush() }
            override fun seekBy(deltaMs: Long) { model.skip(deltaMs / 1000.0); flush(); say("gesture-seek", "the precise seek moved the film by ${deltaMs / 1000} s") }
            override fun showInfo(text: String?) { controls.showInfo(text) }
            override fun showLevel(kind: GestureMath.Level, fraction: Float) { controls.showLevel(kind, fraction) }
            override fun note(event: String, text: String) { say(event, text) }
            override fun haptic() { performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS) }
            override fun gestureChanged(active: Boolean) { if (active) { model.gestureBegan() } }
            override fun passThrough() { startPass() }
            override fun longHold() { if (!longFired) { longFired = true; performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS); say("long-press", "a finger rested on the picture: the download options"); host?.onLongPress() } }
        }, holdFirst = prefs.videoGesturesHold, middlePasses = true, edgeDp = 6f)
        gestures = g
        return g
    }
    private val density = resources.displayMetrics.density
    private val longPressRun = Runnable { if (!passing && player != null && !longFired) { longFired = true; performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS); say("long-press", "a finger rested on the picture: the download options"); host?.onLongPress() } }

    val active: Boolean get() = player != null
    val positionMs: Long get() = try { player?.currentPosition?.coerceAtLeast(0L) ?: 0L } catch (e: Throwable) { 0L }

    private val controlsTick = Runnable { model.controlsTimer(); flush() }
    private val ticker = object : Runnable {
        override fun run() {
            sample()
            player?.let { pl -> if (pl.playWhenReady && pl.playbackState != Player.STATE_ENDED && pl.playbackState != Player.STATE_IDLE) app.kestrel.browser.download.DownloadController.filmPlaying() }   // RVW3 PB3
            if (player != null) main.postDelayed(this, if (model.shown) 250L else 1000L)
        }
    }

    init {
        setBackgroundColor(Color.BLACK)
        visibility = View.GONE
        isClickable = true                         // the touches of its box are its own: a tap that reached the page's own (paused) element would start the page's player again
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        addView(pic.view, LayoutParams(1, 1, Gravity.CENTER))               // a point until the shape of the picture is known (fit()): a surface that fills the box first would show a stretched frame
        addView(controls, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        controls.listener = this
        addOnLayoutChangeListener { _, l, t, r, b, ol, ot, orr, ob -> if (r - l != orr - ol || b - t != ob - ot) fit() }
    }

    private fun say(event: String, text: String) { if (!priv) Health.log("inline", event, text) }

    /** FL1b (owner 2026-11-30: "a flash of the last video which was playing when I load a new video"): the one surface is re-used for every film and keeps the size of the last picture; back to a point until the next film's shape is known. */
    private fun shrinkSurface() {
        val lp = pic.view.layoutParams as? LayoutParams ?: return
        if (lp.width != 1 || lp.height != 1) { lp.width = 1; lp.height = 1; lp.gravity = Gravity.CENTER; pic.view.layoutParams = lp }
        picW = 0; picH = 0
    }

    // ---------------------------------------------------------------------------------------- start / stop

    /** Starts [url] over [box] (view pixels), [startMs] in. false = could not start (the caller uses the full-screen screen). [capH]: the tallest picture to choose (the box is small: 480 is plenty). */
    fun start(url: String, headerLines: List<String>, startMs: Long, priv: Boolean, box: InlineBox.Rect, capH: Int, alts: List<app.kestrel.core.media.SiblingQualities.Alt> = emptyList()): Boolean {
        if (player != null) stop("a new film")
        this.url = url; this.priv = priv
        ack = 0; muted = false; firstPictureAt = 0L; playingSince = 0L; picW = 0; picH = 0; pixelRatio = 1f; pausedByEdge = false; passing = false
        gestures = null                                                            // (the rules are read from Settings again for every film)
        startedAt = SystemClock.uptimeMillis()
        place(box)
        shrinkSurface()                                                            // FL1b: the last film's picture size must not be what the next film's first frame is drawn into
        var p: ExoPlayer? = null
        try {
            val built = PlayerFactory.create(context, url, headerLines, pic)
            this.built = built
            p = built.player
            val prefs = app.kestrel.browser.data.Prefs.get(context.applicationContext)
            val q = PlayerQuality(priv, { prefs.inlineMaxH }, { prefs.inlineMaxH = it }, { e, t -> say(e, t) }, { a -> switchSource(a) })       // (the person's own pick inside the page is remembered apart from the full-screen player's)
            quality = q
            q.begin(p, capH, null, false)                                                                            // Automatic, at most capH (480 in a small box) unless the person picked a size before
            val first = q.setAlts(alts, url)                                                                         // PERF5b: a film given as one list per quality starts with the biggest that fits the cap (480 in a box)
            altsPlaying = q.alts
            if (first != null) this.url = first.url
            controls.showQuality = false
            p.addListener(object : Player.Listener {
                override fun onPlaybackStateChanged(state: Int) { if (state == Player.STATE_READY) recovery.onReady(); sample() }
                override fun onPlayerError(error: PlaybackException) {
                    if (!priv) { NativePlayerStats.errors++; NativePlayerStats.last = "error ${error.errorCodeName}" }
                    say("error", "${error.errorCodeName}: ${error.message.orEmpty().take(120)}")
                    sample()
                    if (firstPictureAt == 0L) stop("failed before the first picture", failed = true)         // ANS54e rule: the page's own player takes the film
                    else if (recovery.onError(built.player, error)) sample()                                              // RVW3 PB1: the ring, not "stopped", while a try waits
                }
                override fun onVideoSizeChanged(size: VideoSize) {
                    if (size.width > 0 && size.height > 0) {
                        picW = size.width; picH = size.height; pixelRatio = if (size.pixelWidthHeightRatio > 0f) size.pixelWidthHeightRatio else 1f
                        if (!priv) { NativePlayerStats.width = picW; NativePlayerStats.height = picH }
                        fit()
                    }
                    pic.choose(p)                                                                                  // TV1: the film's frame rate is known now
                }
                override fun onTracksChanged(tracks: androidx.media3.common.Tracks) { controls.showQuality = q.onTracks(p, tracks); pic.choose(p) }       // one picture only (a plain file): no button
            })
            meter = PlaybackMeter(priv) { e, t -> say(e, t) }.also { p.addAnalyticsListener(it) }
            p.addAnalyticsListener(object : AnalyticsListener {
                override fun onVideoDecoderInitialized(eventTime: AnalyticsListener.EventTime, decoderName: String, initializedTimestampMs: Long, initializationDurationMs: Long) {
                    val hw = try { MediaCodecList(MediaCodecList.ALL_CODECS).codecInfos.firstOrNull { it.name == decoderName }?.isHardwareAccelerated } catch (e: Throwable) { null }
                    if (!priv) { NativePlayerStats.decoder = decoderName; NativePlayerStats.decoderHardware = hw }
                    say("decoder", "$decoderName ${when (hw) { true -> "(hardware)"; false -> "(software)"; else -> "" }}, ready in $initializationDurationMs ms")
                }
                override fun onDroppedVideoFrames(eventTime: AnalyticsListener.EventTime, droppedFrames: Int, elapsedMs: Long) { if (!priv) NativePlayerStats.framesDropped += droppedFrames }
                override fun onRenderedFirstFrame(eventTime: AnalyticsListener.EventTime, output: Any, renderTimeMs: Long) {
                    if (firstPictureAt == 0L) {
                        firstPictureAt = SystemClock.uptimeMillis()
                        built.settled.set(true)                                // RVW3 PB1: from now on a failed load is retried longer (PlayerFactory)
                        val ms = firstPictureAt - startedAt
                        if (!priv) NativePlayerStats.firstPictureMs = ms
                        say("first-picture", "the first picture came $ms ms after the start")
                    }
                }
            })
            pic.bind(p)
            p.setMediaSource(if (first != null) built.newSource(first.url) else built.source)
            if (startMs > 0L) p.seekTo(startMs)
            p.prepare()
            p.playWhenReady = true
        } catch (e: Throwable) {
            say("failed", "the player could not start: ${e.javaClass.simpleName}")
            try { pic.release() } catch (x: Throwable) { /* gone */ }
            try { p?.release() } catch (x: Throwable) { /* gone */ }
            return false
        }
        player = p
        NativePlayerStats.firstPictureMs = -1L
        if (!priv) { NativePlayerStats.plays++; NativePlayerStats.last = "playing inside the page"; WebHandStats.inline++ }
        keepScreenOn = true
        visibility = View.VISIBLE
        model.start(true)
        controls.update(model.view())
        main.post(ticker)
        say("start", "Kestrel's own player started inside the page (${if (PlayerFactory.isHls(url)) "HLS" else "a file"}) over ${box} from ${startMs / 1000} s")
        return true
    }

    /** Ends the film: released at once (no sound, no decoder). [fullscreen] and [failed] go to the host with the position, which is also kept for "press again continues" (RAM only, never a private tab's). */
    fun stop(why: String, fullscreen: Boolean = false, failed: Boolean = false) {
        val p = player ?: return
        player = null
        quality = null; controls.showQuality = false
        main.removeCallbacks(ticker); main.removeCallbacks(controlsTick); main.removeCallbacks(longPressRun); recovery.stop(); app.kestrel.browser.download.DownloadController.filmStopped()
        gestures?.stop()                                                           // ANS57: a gesture in progress ends, the window's brightness is the tablet's again
        var pos = 0L
        try { meter?.finish(p) } catch (e: Throwable) { /* gone */ }
        meter = null
        try {
            pos = p.currentPosition.coerceAtLeast(0L)
            val dc = p.videoDecoderCounters
            if (!priv) NativePlayerStats.framesShown += (dc?.renderedOutputBufferCount ?: 0).toLong(); if (!priv) NativePlayerStats.playedMs += pos
            NativePlayerActivity.lastPositionMs = pos
            if (priv) { NativePlayerActivity.lastUrl = ""; NativePlayerActivity.lastAlts = emptyList() } else { NativePlayerActivity.lastUrl = url; NativePlayerActivity.lastAlts = altsPlaying.map { it.url }; NativePlayerActivity.lastDurationMs = p.duration.let { d -> if (d == C.TIME_UNSET || d < 0L) 0L else d }; NativePlayerActivity.lastStoppedAt = SystemClock.uptimeMillis() }
            if (!priv) NativePlayerStats.last = "ended inside the page after ${(SystemClock.uptimeMillis() - startedAt) / 1000} s"
        } catch (e: Throwable) { /* gone */ }
        try { pic.release() } catch (e: Throwable) { /* gone */ }                // YL3: the own renderer (if it was the picture) is let go before the player is
        try { p.clearVideoSurface() } catch (e: Throwable) { /* gone */ }          // FL1b: nothing of this film stays on the surface for the next one
        try { p.release() } catch (e: Throwable) { /* gone */ }
        shrinkSurface()
        model.stop()
        keepScreenOn = false
        visibility = View.GONE
        downCopy?.recycle(); downCopy = null; passing = false
        say("stop", "$why (at ${pos / 1000} s)")
        host?.onEnded(why, pos, fullscreen, failed)
        url = ""; altsPlaying = emptyList(); built = null
    }

    // ---------------------------------------------------------------------------------------- where it sits

    /** The box (view pixels, in the page area) the whole view covers; the picture is letterboxed inside it. */
    fun place(box: InlineBox.Rect) {
        val lp = (layoutParams as? FrameLayout.LayoutParams) ?: FrameLayout.LayoutParams(box.w, box.h, Gravity.TOP or Gravity.LEFT)
        if (lp.width != box.w || lp.height != box.h || lp.gravity != (Gravity.TOP or Gravity.LEFT)) { lp.width = box.w; lp.height = box.h; lp.gravity = Gravity.TOP or Gravity.LEFT; layoutParams = lp }
        translationX = box.l.toFloat(); translationY = box.t.toFloat()
    }

    /** The page scrolled: the same box, somewhere else (no layout, only the place changes). */
    fun move(box: InlineBox.Rect) { translationX = box.l.toFloat(); translationY = box.t.toFloat() }

    /** What the box's place in the view asks of the film: keep playing, pause (most of it is out of view), or end it (all of it is). */
    fun edge(e: InlineBox.Edge) {
        val p = player ?: return
        when (e) {
            InlineBox.Edge.PLAY -> if (pausedByEdge) { pausedByEdge = false; try { p.play() } catch (x: Throwable) { /* gone */ }; say("edge", "back in view: playing again") }
            InlineBox.Edge.PAUSE -> if (!pausedByEdge && p.playWhenReady) { pausedByEdge = true; try { p.pause() } catch (x: Throwable) { /* gone */ }; say("edge", "mostly out of view: paused") }
            InlineBox.Edge.STOP -> stop("scrolled out of view")
        }
    }

    /** The picture in the middle of the box at its own shape (black bars around it); the controls fill the whole box. */
    private fun fit() {
        val w = width; val h = height
        if (w <= 0 || h <= 0 || picW <= 0 || picH <= 0) return
        val r = InlineBox.letterbox(InlineBox.Rect(0, 0, w, h), picW, picH, pixelRatio) ?: return
        val lp = pic.view.layoutParams as FrameLayout.LayoutParams
        if (lp.width != r.w || lp.height != r.h) { lp.width = r.w.coerceAtLeast(1); lp.height = r.h.coerceAtLeast(1); lp.gravity = Gravity.CENTER; pic.view.layoutParams = lp }
    }

    // ---------------------------------------------------------------------------------------- state -> the controls

    private fun sample() {
        val p = player ?: return
        // ANS55 rule: the clock runs and no picture ever came = a stream with nothing to show: 7 s of playing without a first frame and the page's own player takes the film back
        if (firstPictureAt == 0L && p.isPlaying) {
            val now = SystemClock.uptimeMillis()
            if (playingSince == 0L) playingSince = now
            else if (now - playingSince > 7_000L) { playingSince = 0L; say("failed", "no picture: the clock ran for 7 s and no picture came (a stream with no video)"); stop("no picture", failed = true); return }
        } else if (!p.isPlaying) playingSince = 0L
        val state = p.playbackState
        val dur = p.duration
        val live = p.isCurrentMediaItemLive
        val lengthS = if (live) -2.0 else if (dur == C.TIME_UNSET || dur <= 0L) -1.0 else dur / 1000.0
        val size = p.videoSize
        model.onSample(PlayerModel.Sample(
            timeS = p.currentPosition / 1000.0, lengthS = lengthS, bufferedS = p.bufferedPosition / 1000.0,
            paused = !p.playWhenReady, ended = state == Player.STATE_ENDED, muted = muted, volume = if (muted) 0 else 100, rate = p.playbackParameters.speed.toDouble(),
            ready = when (state) { Player.STATE_READY, Player.STATE_ENDED -> 4; Player.STATE_BUFFERING -> 2; else -> 0 }, mse = false, live = live,
            width = size.width, height = size.height, atMs = SystemClock.uptimeMillis(), ack = ack, error = p.playerError != null && !recovery.pending))
        controls.update(model.view())
    }

    private fun flush() { for (c in model.drain()) apply(c) }

    private fun apply(c: PlayerModel.Cmd) {
        val p = player ?: return
        try {
            when (c.a) {
                "play" -> { if (p.playbackState == Player.STATE_ENDED) p.seekTo(0L); pausedByEdge = false; recovery.playPressed(p); p.play() }    // RVW3 PB1: Play after an error prepares again
                "pause" -> { pausedByEdge = false; p.pause() }
                "seek" -> p.seekTo((c.t * 1000).toLong().coerceAtLeast(0L))
                "skip" -> {
                    val dur = p.duration
                    var to = (p.currentPosition + (c.d * 1000).toLong()).coerceAtLeast(0L)
                    if (dur != C.TIME_UNSET && dur > 0L) to = to.coerceAtMost(dur)
                    p.seekTo(to)
                }
                "mute" -> { muted = c.on; p.volume = if (muted) 0f else 1f }
                "rate" -> p.setPlaybackSpeed(c.r.toFloat())
            }
        } catch (e: Throwable) { say("cmd-failed", "${c.a}: ${e.javaClass.simpleName}") }
        ack = c.id
        sample()
    }

    // ---------------------------------------------------------------------------------------- PlayerModel.Host

    override fun now() = SystemClock.uptimeMillis()
    override fun scheduleControls(ms: Long) { main.removeCallbacks(controlsTick); main.postDelayed(controlsTick, ms) }
    override fun cancelControls() { main.removeCallbacks(controlsTick) }
    override fun applyControls(shown: Boolean, animate: Boolean) {
        controls.show(shown, animate)
        if (!priv) { val b = controls.buttonCentres(); say(if (shown) "shown" else "hidden", if (shown) "close at ${b[0]},${b[1]} full screen at ${b[2]},${b[3]} (screen pixels), quality at ${b[4]},${b[5]}" else "at once") }
    }
    override fun changed() { controls.update(model.view()) }
    override fun feedback(zone: PlayerRules.Zone, burst: Int) { controls.flash(zone, burst) }
    override fun log(event: String, text: String) { say(event, text) }

    // ---------------------------------------------------------------------------------------- PlayerControlsView.Listener

    override fun onPlayPause() { model.playPause(); flush() }
    override fun onSkip(forward: Boolean) { model.skipButton(forward); flush() }
    override fun onMute() { model.mute(); flush() }
    override fun onExit() { stop("the close button") }
    override fun onSeek(fraction: Double) { model.seekFraction(fraction); flush() }
    override fun onPin(on: Boolean) { model.pin(on) }
    override fun onFullscreen() { stop("the full-screen button", fullscreen = true) }
    /** ANS60c (owner message 60): the quality list in the regular player size. */
    override fun onQuality() {
        val p = player ?: return; val q = quality ?: return
        if (host?.qualityOpen() == true) { host?.closeQuality(); return }
        val rows = q.rows(p)
        if (rows.isEmpty()) return
        model.pin(true)
        host?.openQuality(rows)
        say("quality-open", "${rows.size} row(s)")
    }
    /** PERF8a: the film's other lists became known after the start: the quality button shows now. UI thread. */
    fun offerAlts(list: List<app.kestrel.core.media.SiblingQualities.Alt>) {
        val q = quality ?: return
        if (q.updateAlts(list)) { altsPlaying = q.alts; controls.showQuality = true }
    }

    /** PERF5b: another list of the same film (another quality): same second, same play state. */
    private fun switchSource(a: app.kestrel.core.media.SiblingQualities.Alt) {
        val p = player ?: return; val b = built ?: return
        val at = p.currentPosition.coerceAtLeast(0L); val was = p.playWhenReady
        url = a.url
        p.setMediaSource(b.newSource(a.url), at)
        p.prepare()
        p.playWhenReady = was
    }

    /** A row of the list was picked (the host's sheet says so): that picture, and the list closes. */
    fun pickQuality(row: QualitySheet.Row) { val p = player ?: return; quality?.pick(p, row); host?.closeQuality() }
    /** The list closed (a pick, the x, a tap outside, Back, the end of the film). */
    fun qualityClosed() { if (player != null) { model.pin(false); say("quality-closed", "the list closed") } }

    // ---------------------------------------------------------------------------------------- touch

    /** A tap on the picture (anything the controls themselves did not take): the model decides show / hide / double-tap seek. A drag or a second finger goes to the page, which scrolls (or zooms) as if nothing lay over it. */
    override fun onTouchEvent(e: MotionEvent): Boolean {
        val g = gesturesOrNull()
        if (g != null) return onGestureTouch(g, e)
        val slop = 12f * density
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { downX = e.x; downY = e.y; downT = e.eventTime; passing = false; longFired = false; downCopy?.recycle(); downCopy = MotionEvent.obtain(e); main.removeCallbacks(longPressRun); main.postDelayed(longPressRun, android.view.ViewConfiguration.getLongPressTimeout().toLong()) }
            MotionEvent.ACTION_MOVE -> if (!passing && !longFired && (Math.abs(e.x - downX) > slop || Math.abs(e.y - downY) > slop)) startPass()
            MotionEvent.ACTION_POINTER_DOWN -> if (!passing) startPass()
        }
        if (passing) {
            host?.toPage(e)
            if (e.actionMasked == MotionEvent.ACTION_UP || e.actionMasked == MotionEvent.ACTION_CANCEL) { passing = false }
        } else if (e.actionMasked == MotionEvent.ACTION_UP) {
            main.removeCallbacks(longPressRun)
            if (!longFired && e.eventTime - downT <= 450L && Math.abs(e.x - downX) <= slop && Math.abs(e.y - downY) <= slop && width > 0) { model.onTap((e.x * 1000f / width).toInt()); flush() }
            downCopy?.recycle(); downCopy = null
        } else if (e.actionMasked == MotionEvent.ACTION_CANCEL) { main.removeCallbacks(longPressRun); downCopy?.recycle(); downCopy = null }
        return true
    }

    /** ANS57 + ANS60a: the touch through the gesture rules: a tap is the controls', a sideways drag seeks, a vertical drag at a side is the brightness / volume, a vertical drag in the middle strip is the page's (it scrolls; with the long-press-first setting every plain drag is), a second finger is the page's (it zooms). */
    private fun onGestureTouch(g: VideoGestures, e: MotionEvent): Boolean {
        if (passing) {
            host?.toPage(e)
            if (e.actionMasked == MotionEvent.ACTION_UP || e.actionMasked == MotionEvent.ACTION_CANCEL) { passing = false; downCopy?.recycle(); downCopy = null }
            return true
        }
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { longFired = false; downCopy?.recycle(); downCopy = MotionEvent.obtain(e); g.onTouch(e) }
            MotionEvent.ACTION_POINTER_DOWN -> { if (g.active) g.onTouch(e) else { g.onTouch(e); startPass(); host?.toPage(e) } }
            else -> {
                g.onTouch(e)
                if (passing) host?.toPage(e)                                              // (the move that made the touch the page's is the page's first)
                if (e.actionMasked == MotionEvent.ACTION_UP || e.actionMasked == MotionEvent.ACTION_CANCEL) { if (!passing) { downCopy?.recycle(); downCopy = null } else passing = false }
            }
        }
        return true
    }

    private fun startPass() {
        passing = true
        main.removeCallbacks(longPressRun)
        gestures?.abandon()                                                        // (the page has the finger now: no hint, no rest timer of ours)
        downCopy?.let { host?.toPage(it); it.recycle() }                   // the page never saw the finger go down: it is told now, then it gets every move
        downCopy = null
    }

    override fun onDetachedFromWindow() { if (player != null) stop("the view left the window"); super.onDetachedFromWindow() }
}
