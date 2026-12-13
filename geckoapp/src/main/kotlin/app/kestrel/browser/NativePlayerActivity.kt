package app.kestrel.browser

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.media.MediaCodecList
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.mediacodec.MediaCodecUtil
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.upstream.DefaultAllocator
import app.kestrel.browser.data.Prefs
import app.kestrel.browser.diag.Health
import app.kestrel.browser.web.FullscreenTurner
import app.kestrel.browser.web.NativePlayerStats
import app.kestrel.browser.web.PlayerControlsView
import app.kestrel.browser.web.PlayerFactory
import app.kestrel.browser.web.PlayerQuality
import app.kestrel.browser.web.QualitySheet
import app.kestrel.browser.web.VideoGestures
import app.kestrel.core.media.FullscreenTurn
import app.kestrel.core.media.QualityLabel
import app.kestrel.core.media.SiblingQualities
import app.kestrel.core.player.PlayerModel
import app.kestrel.core.player.PlayerRules

/**
 * ANS52i (owner message 52: "Research how to make the video smooth and optimized for the hardware"; research/VIDEO_ACCELERATION.md plan item 6): Kestrel's OWN player for a film whose address the page showed (an HLS playlist or
 * a plain file): Media3 ExoPlayer on a SurfaceView, decoded by the tablet's hardware decoder and shown as its own layer (what Chrome does with a full-screen film and the engine cannot do on Android), with NO page in the
 * picture's way: no page script in the video path, no engine compositor, and while this screen is in front the page behind is stopped by Android itself (its activity is paused).
 *
 * It is a separate screen (its own window) so a turn of the tablet resizes ONE SurfaceView and nothing else (no engine handshake, no page reflow). The controls are the same as in full screen ([PlayerControlsView] and the pure
 * [PlayerModel] of core/player): a tap shows or hides them, a double tap on a side jumps 10 s, the middle plays or pauses; here the commands go to the player instead of to a page.
 * Media3 1.11.1 is the version GeckoView already carries (no new copy rides in the APK). Never for DRM, never for a stream that has no address of its own (an MSE blob): the page's own player stays the fallback.
 *
 * ANS53f (owner message 53, on alpha56: "The video opened Fullscreen in portrait orientation but stretched vertically so the aspect ratio was wrong, but then quickly switched to landscape, even though my tablet was being
 * held in portrait ... It should have played in portrait. There was no option to go from the landscape mode to portrait. Even rotating the tablet didn't change it."): the screen now FOLLOWS THE TABLET from the first
 * moment (no forced landscape for a wide film: the owner holds the tablet the way he wants), a rotate button turns it the other way for good ([FullscreenTurner], the rules of page full screen), the picture is never
 * stretched (the surface is a point until the picture's shape is known, then letterboxed to it). ANS53d: a quality button lists every picture the stream offers (resolution, frame rate, bit rate) and plays the one picked.
 *
 * Started with [launch]; ends with Back or the exit button; sound stops when the screen is left (SND1); a private tab's film is not counted or logged.
 */
class NativePlayerActivity : Activity(), PlayerModel.Host, PlayerControlsView.Listener {
    private val main = Handler(Looper.getMainLooper())
    private val recovery = app.kestrel.browser.web.PlayerRecovery(main) { e, t -> say(e, t) }     // RVW3 PB1: a link that drops in the middle of a film is tried again, the film does not end
    private lateinit var stage: FrameLayout
    private lateinit var pic: app.kestrel.browser.web.PictureSurface   // TV1: a SurfaceView, or a TextureView for a film that can afford the sharper picture (core VideoPicture)
    private lateinit var controls: PlayerControlsView
    private var player: ExoPlayer? = null
    private var built: PlayerFactory.Built? = null                  // PERF5b: kept to build the source of another quality of the film
    private val model = PlayerModel(this)
    private var priv = false
    private var shownUrl = ""                    // the film this screen plays (kept in lastUrl when it ends, for core WebHandOver.resumeMs)
    private var ack = 0
    private var muted = false
    private var startedAt = 0L
    private var firstPictureAt = 0L
    private var playingSince = 0L                              // ANS55: since when the clock runs with no first picture (a list of the sound or of subtitles plays on and shows nothing)
    private var picW = 0
    private var picH = 0
    private var pixelRatio = 1f
    private var ended = false
    private var downX = 0f
    private var downY = 0f
    private var downT = 0L
    private var framesAtStart = 0L
    private lateinit var turner: FullscreenTurner
    private lateinit var sheet: QualitySheet
    private lateinit var gestures: VideoGestures                      // ANS57: VLC-style gestures (long press + drag = precise seek, vertical drags = brightness / volume)
    private var gesturesOn = true
    private var debugTouch: android.content.BroadcastReceiver? = null
    private var fromPage = false                              // ANS54e: started for a film of a web page: a failure before the first picture goes back to the page (RESULT_FAILED)
    private lateinit var quality: PlayerQuality                    // ANS53d / ANS60c: the quality list (shared with the player inside the page)
    private var meter: app.kestrel.browser.web.PlaybackMeter? = null     // ANS60d: what the playback really did (start-up, waits, link speed), one line per film

    private val controlsTick = Runnable { model.controlsTimer(); flush() }
    private val ticker = object : Runnable {
        override fun run() {
            sample()
            player?.let { pl -> if (pl.playWhenReady && pl.playbackState != Player.STATE_ENDED && pl.playbackState != Player.STATE_IDLE) app.kestrel.browser.download.DownloadController.filmPlaying() }   // RVW3 PB3
            main.postDelayed(this, if (model.shown) 250L else 1000L)
        }
    }

    private fun say(event: String, text: String) { if (!priv) Health.log("native", event, text) }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        live = java.lang.ref.WeakReference(this)
        installBackCallback()
        val i = intent
        val url = i.getStringExtra(EXTRA_URL).orEmpty()
        priv = i.getBooleanExtra(EXTRA_PRIVATE, false)
        fromPage = i.getBooleanExtra(EXTRA_FROM_PAGE, false)
        shownUrl = url
        NativePlayerStats.active = true
        picW = i.getIntExtra(EXTRA_W, 0); picH = i.getIntExtra(EXTRA_H, 0)
        if (url.isEmpty()) { finish(); return }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (priv) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)      // AIHUB F3: a private film is not in the Recents thumbnail or a screenshot
        val prefs = Prefs.get(applicationContext)
        if (prefs.fullscreenBars == 1) hideBars()
        turner = FullscreenTurner(this, { FullscreenTurn.MODE_FOLLOW }, { Pair(picW, picH) }, { priv }).also { it.ownedByPlayer = { true } }   // ANS53f: always follow the tablet; the rotate button is drawn by the controls
        turner.enter()

        stage = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        pic = app.kestrel.browser.web.PictureSurface(stage, false, { Prefs.get(applicationContext).videoPicture }, applicationContext.filesDir, { Prefs.get(applicationContext).let { pp -> pp.vidOwnGaveUp = true; if (pp.videoPicture == app.kestrel.core.media.VideoPicture.OWN) pp.videoPicture = app.kestrel.core.media.VideoPicture.AUTO } }, { say("picture", it) }) { Prefs.get(applicationContext).vidOwnGaveUp }
        stage.addView(pic.view, FrameLayout.LayoutParams(1, 1, Gravity.CENTER))              // ANS53f: a point until the shape of the picture is known (fit()): a surface that fills the screen first stretches the first frames
        controls = PlayerControlsView(this).apply { listener = this@NativePlayerActivity; showRotate = true }
        stage.addView(controls, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        sheet = QualitySheet(this).apply { listener = object : QualitySheet.Listener { override fun onPick(row: QualitySheet.Row) { pickQuality(row) } override fun onDismiss() { model.pin(false) } } }
        stage.addView(sheet, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        gesturesOn = prefs.videoGestures
        gestures = VideoGestures(this, object : VideoGestures.Surface {
            override val viewWidth: Int get() = stage.width
            override val viewHeight: Int get() = stage.height
            override fun positionMs(): Long = try { player?.currentPosition?.coerceAtLeast(0L) ?: 0L } catch (e: Throwable) { 0L }
            override fun lengthMs(): Long { val p = player ?: return 0L; if (p.isCurrentMediaItemLive) return 0L; val d = p.duration; return if (d == C.TIME_UNSET || d <= 0L) 0L else d }
            override fun tap(xFraction: Double) { model.onTap((xFraction * 1000).toInt()); flush() }
            override fun seekBy(deltaMs: Long) { model.skip(deltaMs / 1000.0); flush(); say("gesture-seek", "the precise seek moved the film by ${deltaMs / 1000} s") }
            override fun showInfo(text: String?) { controls.showInfo(text) }
            override fun showLevel(kind: app.kestrel.core.player.GestureMath.Level, fraction: Float) { controls.showLevel(kind, fraction) }
            override fun note(event: String, text: String) { say(event, text) }
            override fun haptic() { stage.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS) }
            override fun gestureChanged(active: Boolean) { if (active) { model.gestureBegan() } }
        }, holdFirst = false)
        stage.setOnTouchListener { v, e -> if (gesturesOn) { gestures.onTouch(e); true } else onStageTouch(v, e) }
        stage.addOnLayoutChangeListener { _, l, t, r, bt, ol, ot, orr, ob -> if (r - l != orr - ol || bt - t != ob - ot) fit() }
        setContentView(stage)
        debugTouch = app.kestrel.browser.web.DebugTouch.attach(this)             // DEBUG builds only (the emulator lab plays a finger path through a broadcast)

        try { buildPlayer(url, i.getStringArrayExtra(EXTRA_HEADERS)?.toList().orEmpty(), i.getLongExtra(EXTRA_START_MS, 0L), i.getIntExtra(EXTRA_MAX_H, 720), QualityLabel.decode(i.getStringExtra(EXTRA_PICK)), i.getBooleanExtra(EXTRA_AUTO, false), SiblingQualities.decode(i.getStringExtra(EXTRA_ALTS))) }
        catch (e: Throwable) { fail("the player could not start: ${e.javaClass.simpleName}"); return }
        startedAt = SystemClock.uptimeMillis()
        NativePlayerStats.firstPictureMs = -1L
        if (!priv) { NativePlayerStats.plays++; NativePlayerStats.last = "playing" }
        model.start(true)
        controls.visibility = View.VISIBLE
        controls.update(model.view())
        main.removeCallbacks(ticker); main.post(ticker)
        say("start", "Kestrel's own player started (${if (url.contains(".m3u8", true)) "HLS" else "a file"})")
    }

    // ---------------------------------------------------------------------------------------- the player

    private fun buildPlayer(url: String, headerLines: List<String>, startMs: Long, maxH: Int, pick: QualityLabel.Rung?, auto: Boolean, alts: List<SiblingQualities.Alt> = emptyList()) {
        val built = PlayerFactory.create(this, url, headerLines, pic)             // ANS55f: shared with the player inside the page
        this.built = built
        val p = built.player
        quality = PlayerQuality(priv, { Prefs.get(applicationContext).nativeMaxH }, { Prefs.get(applicationContext).nativeMaxH = it }, { e, t -> say(e, t) }, { a -> switchSource(a) })
        quality.begin(p, maxH, pick, auto)             // the picture size to start with (remembered pick, the page's list, or maxH) and the cap of Automatic
        val source = quality.setAlts(alts, url)?.let { built.newSource(it.url) } ?: built.source          // PERF5b: a film the site gives as one list per quality starts with the biggest one that fits the cap
        p.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_ENDED) { ended = true }
                if (state == Player.STATE_READY) recovery.onReady()
                sample()
            }
            override fun onPlayerError(error: PlaybackException) {
                if (!priv) { NativePlayerStats.errors++; NativePlayerStats.last = "error ${error.errorCodeName}" }
                say("error", "${error.errorCodeName}: ${error.message.orEmpty().take(120)}")
                sample()
                if (fromPage && firstPictureAt == 0L) { setResult(RESULT_FAILED); say("back-to-page", "failed before the first picture: the page's own player takes over"); finish() }   // ANS54e
                else if (firstPictureAt != 0L && recovery.onError(p, error)) sample()          // RVW3 PB1: the ring, not "stopped", while a try waits
            }
            override fun onVideoSizeChanged(size: VideoSize) {
                if (size.width > 0 && size.height > 0) {
                    picW = size.width; picH = size.height; pixelRatio = if (size.pixelWidthHeightRatio > 0f) size.pixelWidthHeightRatio else 1f
                    if (!priv) { NativePlayerStats.width = picW; NativePlayerStats.height = picH }
                    fit()                                              // (ANS53f: no turning to landscape here any more: the screen follows the tablet)
                }
                pic.choose(p)                                          // TV1: the film's frame rate is known now

            }
            override fun onTracksChanged(tracks: Tracks) { controls.showQuality = quality.onTracks(p, tracks); pic.choose(p) }          // one picture only (a plain file): nothing to choose, no button
        })
        meter = app.kestrel.browser.web.PlaybackMeter(priv) { e, t -> say(e, t) }.also { p.addAnalyticsListener(it) }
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
                    built.settled.set(true)                                    // RVW3 PB1: from now on a failed load is retried longer (PlayerFactory)
                    val ms = firstPictureAt - startedAt
                    if (!priv) NativePlayerStats.firstPictureMs = ms
                    say("first-picture", "the first picture came $ms ms after the start")
                }
            }
        })
        pic.bind(p)
        p.setMediaSource(source)
        if (startMs > 0L) p.seekTo(startMs)
        p.prepare()
        p.playWhenReady = true
        player = p
    }

    /** PERF5b: another list of the same film (another quality): same second, same play state; the new list starts from the buffer's end of the old one. */
    private fun switchSource(a: SiblingQualities.Alt) {
        val p = player ?: return; val b = built ?: return
        val at = p.currentPosition.coerceAtLeast(0L); val was = p.playWhenReady
        p.setMediaSource(b.newSource(a.url), at)
        p.prepare()
        p.playWhenReady = was
    }

    // ---------------------------------------------------------------------------------------- ANS53d: the quality list (the rules are PlayerQuality's)

    private fun qualityRows(): List<QualitySheet.Row> { val p = player ?: return emptyList(); return quality.rows(p) }

    private fun openQuality() {
        val rows = qualityRows()
        if (rows.isEmpty()) return
        model.pin(true)
        sheet.show("Quality", rows, "Kestrel remembers your pick for the next films. A smaller picture and a lower frame rate are lighter for this tablet and for the hotspot.")
        say("quality-open", "${rows.size} row(s)")
    }

    private fun pickQuality(row: QualitySheet.Row) {
        val p = player ?: return
        quality.pick(p, row)
        sheet.dismiss()
    }

    private fun fail(why: String) {
        if (!priv) { NativePlayerStats.errors++; NativePlayerStats.last = why }
        say("failed", why)
        if (fromPage) setResult(RESULT_FAILED)
        finish()
    }

    // ---------------------------------------------------------------------------------------- state -> the controls

    private fun sample() {
        val p = player ?: return
        // ANS55 (owner message 55: Yahoo's film showed its time and a black picture): the clock runs and no picture ever came = a stream with nothing to show (a sound or subtitles list was handed over), not a film for
        // this screen. 7 s of playing without a first frame (the player may join a slow picture up to 5 s late) and the page's own player takes the film back.
        if (fromPage && firstPictureAt == 0L && p.isPlaying) {
            val now = SystemClock.uptimeMillis()
            if (playingSince == 0L) playingSince = now
            else if (now - playingSince > 7_000L) { playingSince = 0L; fail("no picture: the clock ran for 7 s and no picture came (a stream with no video)"); return }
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

    /** The commands the controls made, carried out on the player; the next sample says which was the last one done. */
    private fun flush() {
        for (c in model.drain()) apply(c)
    }

    private fun apply(c: PlayerModel.Cmd) {
        val p = player ?: return
        try {
            when (c.a) {
                "play" -> { if (p.playbackState == Player.STATE_ENDED) p.seekTo(0L); ended = false; recovery.playPressed(p); p.play() }    // RVW3 PB1: Play after an error prepares again (play() alone does nothing on an idle player)
                "pause" -> p.pause()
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
        say("cmd", c.json())
        sample()
    }

    // ---------------------------------------------------------------------------------------- PlayerModel.Host

    override fun now() = SystemClock.uptimeMillis()
    override fun scheduleControls(ms: Long) { main.removeCallbacks(controlsTick); main.postDelayed(controlsTick, ms) }
    override fun cancelControls() { main.removeCallbacks(controlsTick) }
    override fun applyControls(shown: Boolean, animate: Boolean) { say(if (shown) "shown" else "hidden", if (animate) "fade" else "at once"); controls.show(shown, animate) }
    override fun changed() { controls.update(model.view()) }
    override fun feedback(zone: PlayerRules.Zone, burst: Int) { controls.flash(zone, burst) }
    override fun log(event: String, text: String) { say(event, text) }

    // ---------------------------------------------------------------------------------------- PlayerControlsView.Listener

    override fun onPlayPause() { model.playPause(); flush() }
    override fun onSkip(forward: Boolean) { model.skipButton(forward); flush() }
    override fun onMute() { model.mute(); flush() }
    override fun onExit() { finish() }
    override fun onSeek(fraction: Double) { model.seekFraction(fraction); flush() }
    override fun onPin(on: Boolean) { model.pin(on) }
    override fun onRotate() { turner.rotatePressed(); if (!priv) NativePlayerStats.rotates++; say("rotate", "the rotate button") }
    override fun onQuality() { if (sheet.isOpen) sheet.dismiss() else openQuality() }

    /** A tap on the picture (anything the controls themselves did not take): the model decides show / hide / double-tap seek. */
    private fun onStageTouch(v: View, e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { downX = e.x; downY = e.y; downT = e.eventTime }
            MotionEvent.ACTION_UP -> {
                val slop = 14f * resources.displayMetrics.density
                if (e.eventTime - downT <= 450L && Math.abs(e.x - downX) <= slop && Math.abs(e.y - downY) <= slop && v.width > 0) {
                    model.onTap((e.x * 1000f / v.width).toInt()); flush()
                }
            }
        }
        return true
    }

    // ---------------------------------------------------------------------------------------- the screen

    /** The picture in the middle of the screen at its own shape (black bars around it); the controls fill the whole screen. */
    private fun fit() {
        if (!::stage.isInitialized || !::pic.isInitialized) return
        val w = stage.width; val h = stage.height
        if (w <= 0 || h <= 0 || picW <= 0 || picH <= 0) return                  // (shape unknown: the surface stays a point)
        val pw = picW * pixelRatio
        val scale = Math.min(w / pw, h / picH.toFloat())
        val lp = pic.view.layoutParams as FrameLayout.LayoutParams
        val nw = (pw * scale).toInt().coerceAtLeast(1); val nh = (picH * scale).toInt().coerceAtLeast(1)
        if (lp.width != nw || lp.height != nh) { lp.width = nw; lp.height = nh; lp.gravity = Gravity.CENTER; pic.view.layoutParams = lp }
    }

    @Suppress("DEPRECATION")
    private fun hideBars() {
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
    }

    override fun onConfigurationChanged(c: Configuration) {
        super.onConfigurationChanged(c)
        say("config", "orientation=${if (c.orientation == Configuration.ORIENTATION_LANDSCAPE) "landscape" else "portrait"}")
        fit()
    }

    /** DEBUG builds only (the emulator lab drives the screen without finger coordinates): `am start --activity-single-top -n .../NativePlayerActivity --es kestrel_debug qopen|qpick|rotate [--es kestrel_arg N]` (a finger path: web/DebugTouch, a broadcast). */
    override fun onNewIntent(i: Intent) {
        super.onNewIntent(i)
        if ((applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) == 0) return
        val what = i.getStringExtra("kestrel_debug") ?: return
        val n = (i.getStringExtra("kestrel_arg") ?: "").toIntOrNull() ?: 0
        when (what) {
            "qopen" -> openQuality()
            "qpick" -> { val rows = qualityRows(); if (n in rows.indices) pickQuality(rows[n]) else say("quality-failed", "no row $n of ${rows.size}") }
            "rotate" -> onRotate()
        }
    }

    override fun onBackPressed() { if (::sheet.isInitialized && sheet.isOpen) sheet.dismiss() else super.onBackPressed() }

    private var backCb: android.window.OnBackInvokedCallback? = null

    /**
     * ANS60f (review of alpha61): on Android 13+ with targetSdk 36 the framework no longer calls [onBackPressed], so Back left the player at once even with the quality list open (BrowserActivity registered
     * its callback long ago, see installBackHandling). Same rule as [onBackPressed]: the list closes first, then the player. Below API 33 [onBackPressed] still serves. Not testable on the Android 10 lab.
     */
    private fun installBackCallback() {
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            val cb = android.window.OnBackInvokedCallback { if (::sheet.isInitialized && sheet.isOpen) sheet.dismiss() else finish() }
            backCb = cb
            onBackInvokedDispatcher.registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, cb)
        }
    }

    override fun onResume() {
        super.onResume(); if (::turner.isInitialized) turner.resumed()
        if (player != null) { main.removeCallbacks(ticker); main.post(ticker) }   // AUD7 P2-1: the sampler stopped in onPause starts again (never twice)
    }

    // ---------------------------------------------------------------------------------------- the end

    override fun onPause() {
        // SND1: no sound when the screen is not in front
        try { player?.pause() } catch (e: Throwable) { /* gone */ }
        if (::turner.isInitialized) turner.paused()
        sample()
        main.removeCallbacks(ticker)   // AUD7 P2-1: the 1 s sampler kept waking the CPU while the paused player sat in the background
        super.onPause()
    }

    /** PERF8a: the address of the list that plays now ("" before the player is up). */
    fun currentFilmUrl(): String = if (::quality.isInitialized) quality.currentUrl else ""

    /** PERF8a: the film's other lists became known after the start (the finder read them a moment later): the quality button shows now. UI thread. */
    fun offerAlts(list: List<SiblingQualities.Alt>) {
        if (!::quality.isInitialized || !::controls.isInitialized) return
        if (quality.updateAlts(list)) controls.showQuality = true
    }

    override fun onDestroy() {
        if (live?.get() === this) live = null
        if (android.os.Build.VERSION.SDK_INT >= 33) backCb?.let { try { onBackInvokedDispatcher.unregisterOnBackInvokedCallback(it) } catch (e: Throwable) { /* already gone */ } }
        app.kestrel.browser.web.DebugTouch.detach(this, debugTouch); debugTouch = null
        main.removeCallbacks(ticker); main.removeCallbacks(controlsTick); recovery.stop(); app.kestrel.browser.download.DownloadController.filmStopped()
        if (::gestures.isInitialized) gestures.stop()                          // ANS57: the window's brightness is the tablet's again
        val p = player
        player = null
        if (p != null) {
            try { meter?.finish(p) } catch (e: Throwable) { /* gone */ }
            try {
                val dc = p.videoDecoderCounters
                if (!priv) { NativePlayerStats.framesShown += (dc?.renderedOutputBufferCount ?: 0).toLong(); NativePlayerStats.playedMs += p.currentPosition.coerceAtLeast(0L) }
                lastPositionMs = p.currentPosition.coerceAtLeast(0L)
                if (priv) { lastUrl = ""; lastAlts = emptyList() } else { lastUrl = shownUrl; lastAlts = if (::quality.isInitialized) quality.alts.map { it.url } else emptyList(); lastDurationMs = p.duration.let { d -> if (d == C.TIME_UNSET || d < 0L) 0L else d }; lastStoppedAt = SystemClock.uptimeMillis() }   // (RAM only, never for a private tab)
                if (!priv) NativePlayerStats.last = "ended after ${(SystemClock.uptimeMillis() - startedAt) / 1000} s"
            } catch (e: Throwable) { /* gone */ }
            try { if (::pic.isInitialized) pic.release() } catch (e: Throwable) { /* gone */ }      // YL3: the own renderer (if it was the picture) is let go before the player is
            try { p.release() } catch (e: Throwable) { /* gone */ }
        }
        model.stop()
        if (::turner.isInitialized) turner.exit()
        say("stop", "Kestrel's own player ended")
        NativePlayerStats.active = false
        NativePlayerStats.launchedAt = 0L
        super.onDestroy()
    }

    companion object {
        const val EXTRA_URL = "u"
        const val EXTRA_HEADERS = "h"          // "Name: value" lines
        const val EXTRA_START_MS = "s"
        const val EXTRA_MAX_H = "mh"           // the tallest picture to choose (the stream's own quality list is filtered to it)
        const val EXTRA_PRIVATE = "p"
        const val EXTRA_PICK = "pq"            // ANS53d.2: the picture picked in the page's quality list, QualityLabel.encode
        const val EXTRA_ALTS = "al"            // PERF5b: the other qualities of the film, SiblingQualities.encode
        const val EXTRA_AUTO = "au"            // ANS53d.2: Automatic picked in that list (the remembered cap is forgotten)
        const val EXTRA_W = "w"
        const val EXTRA_FROM_PAGE = "fp"        // ANS54e: started for a film of a web page (the result says whether it failed)
        const val RESULT_FAILED = 7001
        const val REQ_PAGE_FILM = 1003
        const val EXTRA_H = "hh"

        /** Where the last play stopped (for a page that wants to continue from there). */
        @Volatile var lastPositionMs = 0L
        /** The film Kestrel's own player showed last (never a private tab's), how long it is and when it ended: a page film pressed again continues from where it stopped (core WebHandOver.resumeMs). */
        @Volatile var lastUrl = ""
        /** PERF5b: every list (quality) of the film that played last: pressing play again on ANY of them continues where the person stopped (VideoFlow.lastFor). RAM only, never a private tab's. */
        @Volatile var lastAlts: List<String> = emptyList()
        /** PERF8a: the screen that is up (VideoFlow offers it the film's other lists when the finder has read them). */
        @Volatile var live: java.lang.ref.WeakReference<NativePlayerActivity>? = null
        @Volatile var lastDurationMs = 0L
        @Volatile var lastStoppedAt = 0L

        fun launch(from: Context, url: String, headers: List<String>, startMs: Long, maxH: Int, priv: Boolean, w: Int, h: Int, pick: QualityLabel.Rung? = null, auto: Boolean = false, fromPage: Boolean = false, alts: List<SiblingQualities.Alt> = emptyList()) {
            val i = Intent(from, NativePlayerActivity::class.java).putExtra(EXTRA_URL, url).putExtra(EXTRA_HEADERS, headers.toTypedArray()).putExtra(EXTRA_START_MS, startMs)
                .putExtra(EXTRA_MAX_H, maxH).putExtra(EXTRA_PRIVATE, priv).putExtra(EXTRA_W, w).putExtra(EXTRA_H, h)
            if (pick != null) i.putExtra(EXTRA_PICK, QualityLabel.encode(pick))
            if (auto) i.putExtra(EXTRA_AUTO, true)
            if (alts.size >= 2) i.putExtra(EXTRA_ALTS, SiblingQualities.encode(alts))
            NativePlayerStats.launchedAt = SystemClock.uptimeMillis(); NativePlayerStats.launchedUrl = if (priv) "" else url
            if (fromPage && from is Activity) { i.putExtra(EXTRA_FROM_PAGE, true); from.startActivityForResult(i, REQ_PAGE_FILM) } else from.startActivity(i)
        }
    }
}
