package app.kestrel.browser.web

import android.os.Build
import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.TextureView
import android.view.View
import android.widget.FrameLayout
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.mediacodec.MediaCodecAdapter
import app.kestrel.core.media.VideoPicture
import java.io.File

/**
 * TV1 (owner 2026-12-04: a TextureView picture is "significantly sharper" than a SurfaceView on his tablet): the ONE place that decides which kind of view Kestrel's own player (full screen
 * [app.kestrel.browser.NativePlayerActivity] and in the page [InlinePlayer]) draws a film on. The rule is core's [VideoPicture] (research/TV1_TEXTURE_VS_SURFACE.md): Automatic = sharp for films
 * of 30 frames a second or less, the screen's own layer above that, because a TextureView film of 60 fps made this GPU late on 97 % of the window frames (YT Lite, same tablet).
 *
 * A film starts on a SurfaceView (the picture that has always worked); when the player knows the film's frame rate ([choose], called from the size and track callbacks) the view is swapped once for a
 * TextureView if the rule says so, in the same place with the same layout, and swapped back when a quality change brings a film above 30 fps. Main thread only. The GeckoView's own surface is never touched.
 *
 * YL3 (the YT Lite app, same tablet): the fourth choice [VideoPicture.OWN] puts the film on [GlPicture], our own renderer: ExoPlayer decodes into ITS surface and it draws every picture onto the Surface of
 * the SurfaceView this class already has, so the picture is as sharp as a TextureView's while the window is not redrawn per picture. It is only started by that choice, only where [VideoPicture.OWN_MAX_SDK]
 * allows, never when [dir] (where its marker file goes) is null; any failure puts the film on the plain SurfaceView ([glFailed]); an app stop while it starts is found by the marker on the next run
 * ([GlPicture.crashedBefore]) and [modeReset] records that Automatic must never try it again (ATV2f: Automatic tries it first since the owner asked for "surfaceview but force opengl rendering").
 */
@OptIn(UnstableApi::class)
class PictureSurface(
    private val parent: FrameLayout,
    private val mediaOverlay: Boolean,
    private val mode: () -> Int,
    private val dir: File?,
    private val modeReset: () -> Unit,
    private val log: (String) -> Unit,
    /** ATV2f: the own renderer stopped the app once on this install (Automatic never tries it again; the owner's explicit OWN choice still does) */
    private val gaveUp: () -> Boolean = { false },
) {
    private companion object { val sharedEven = EvenRelease() }

    /** the window of the SurfaceView while it has one (main thread); the own renderer draws into it */
    private var window: Surface? = null
    private val windowCallback = object : SurfaceHolder.Callback {
        override fun surfaceCreated(holder: SurfaceHolder) { window = holder.surface; gl?.setWindow(window, false) }
        override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) { window = holder.surface; gl?.setWindow(window, false); gl?.redraw() }
        // (the system wants the surface let go of when this returns: the renderer waits, at most 0.4 s, until it has)
        override fun surfaceDestroyed(holder: SurfaceHolder) { window = null; gl?.setWindow(null, true) }
    }

    var view: View = make(false)
        private set
    val sharp: Boolean get() = view is TextureView

    /** the own renderer is the film's output now (read on the player's thread by the codec factory) */
    @Volatile var own = false
        private set
    /** (main thread; read by the codec factory on the player's thread) */
    @Volatile private var gl: GlPicture? = null
    private var glBroken = false
    private var player: ExoPlayer? = null
    // (one for the whole process, like YT Lite: it owns a thread that starts only when a fast film is first paced and is never needed twice)
    private val even get() = sharedEven

    private fun make(texture: Boolean): View =
        if (texture) TextureView(parent.context)
        else SurfaceView(parent.context).apply {
            if (this@PictureSurface.mediaOverlay) setZOrderMediaOverlay(true)   // mediaOverlay: above the engine's own surface, below the window's own views
            holder.addCallback(windowCallback)
        }

    private fun put(p: ExoPlayer, v: View) { if (v is TextureView) p.setVideoTextureView(v) else p.setVideoSurfaceView(v as SurfaceView) }

    /** whether the choice says "own renderer" AND it can be used here (Android 13 or older, a marker place, not given up on in this run) */
    private fun wantOwn(): Boolean = VideoPicture.useOwn(mode(), dir != null && !glBroken && Build.VERSION.SDK_INT <= VideoPicture.OWN_MAX_SDK, gaveUp())

    /**
     * The codec factory for [PlayerFactory.create] when this film may be shown by the own renderer: [inner] (the stock one) wrapped so that fast films' pictures are released a little before their
     * time and every new codec gets a fresh texture. Null = nothing to change (the choice is not "own renderer" or it cannot be used): the stock factory stays. Asked BEFORE the player is built; the
     * wrapper only acts while [own] is on.
     */
    @UnstableApi
    internal fun pacing(inner: MediaCodecAdapter.Factory): MediaCodecAdapter.Factory? =
        if (!wantOwn()) null else PacedAdapterFactory(inner, even, { own }) { gl?.newTexture() }

    /** Gives the player the current view (the start of a film). */
    fun bind(p: ExoPlayer) {
        player = p
        if (wantOwn() && startOwn(p)) return
        put(p, view)
    }

    private fun startOwn(p: ExoPlayer): Boolean {
        val d = dir ?: return false
        val v = view as? SurfaceView ?: return false
        if (GlPicture.crashedBefore(d)) {
            glBroken = true
            modeReset()
            log("picture: the own renderer stopped the app on an earlier run: Automatic will not try it again on this install")
            return false
        }
        val g = gl ?: GlPicture(d) { r, why -> if (r === gl) glFailed(why) }.also { gl = it; it.start() }
        // the start (an EGL context, a shader) takes some 30 to 100 ms on this tablet: the film waits for it rather than start on another surface and be moved
        if (!g.awaitReady(1_200)) { glFailed(g.failure ?: "the renderer was not ready in 1.2 s"); return false }
        val out = g.decoderSurface ?: return false
        p.setVideoSurface(out)
        own = true
        window?.takeIf { it.isValid }?.let { g.setWindow(it, false) }
        log("picture: own renderer (sharp, the window is not redrawn per picture) on ${v.javaClass.simpleName}")
        return true
    }

    /** the renderer stopped working (told on the main thread): the film goes on a plain SurfaceView of ours from here on */
    private fun glFailed(why: String) {
        val g = gl ?: return
        gl = null
        glBroken = true
        val was = own
        own = false
        player?.let { p -> if (was) g.decoderSurface?.let { runCatching { p.clearVideoSurface(it) } } }
        g.release()
        (view as? SurfaceView)?.let { sv -> player?.let { p -> runCatching { p.setVideoSurfaceView(sv) } } }
        log("picture: the own renderer stopped ($why): the plain SurfaceView now")
    }

    /** The film is over (call BEFORE the player is released): the renderer's thread and GL context are let go, its numbers go to the log. */
    fun release() {
        val g = gl ?: return
        gl = null
        val was = own
        own = false
        runCatching { log("picture: own renderer, " + g.stats.summary(android.os.SystemClock.elapsedRealtime(), player?.videoFormat?.frameRate ?: 0f) + "; paced release: " + even.summary()) }
        player?.let { p -> if (was) g.decoderSurface?.let { runCatching { p.clearVideoSurface(it) } } }
        g.release()
    }

    /** The film's frame rate is known (or changed): swap the view if the rule now says the other kind. A film without a frame rate stays where it is. */
    fun choose(p: ExoPlayer) {
        if (own) return                                  // the own renderer's SurfaceView is the picture; nothing to swap
        val fps = p.videoFormat?.frameRate ?: return
        val want = VideoPicture.useTexture(VideoPicture.plainMode(mode()), fps)
        if (want == sharp) return
        val old = view
        val at = parent.indexOfChild(old)
        if (at < 0) return
        val lp = FrameLayout.LayoutParams(old.layoutParams as FrameLayout.LayoutParams)
        val next = make(want)
        (old as? SurfaceView)?.holder?.removeCallback(windowCallback); window = null
        parent.addView(next, at, lp)
        parent.removeView(old)
        view = next
        put(p, next)
        log("picture: ${VideoPicture.name(want)} at ${if (fps > 0f) "$fps fps" else "unknown fps"}")
    }
}
