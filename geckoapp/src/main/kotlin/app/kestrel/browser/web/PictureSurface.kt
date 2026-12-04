package app.kestrel.browser.web

import android.view.SurfaceView
import android.view.TextureView
import android.view.View
import android.widget.FrameLayout
import androidx.media3.exoplayer.ExoPlayer
import app.kestrel.core.media.VideoPicture

/**
 * TV1 (owner 2026-12-04: a TextureView picture is "significantly sharper" than a SurfaceView on his tablet): the ONE place that decides which kind of view Kestrel's own player (full screen
 * [app.kestrel.browser.NativePlayerActivity] and in the page [InlinePlayer]) draws a film on. The rule is core's [VideoPicture] (research/TV1_TEXTURE_VS_SURFACE.md): Automatic = sharp for films
 * of 30 frames a second or less, the screen's own layer above that, because a TextureView film of 60 fps made this GPU late on 97 % of the window frames (YT Lite, same tablet).
 *
 * A film starts on a SurfaceView (the picture that has always worked); when the player knows the film's frame rate ([choose], called from the size and track callbacks) the view is swapped once for a
 * TextureView if the rule says so, in the same place with the same layout, and swapped back when a quality change brings a film above 30 fps. Main thread only. The GeckoView's own surface is never touched.
 */
class PictureSurface(private val parent: FrameLayout, private val mediaOverlay: Boolean, private val mode: () -> Int, private val log: (String) -> Unit) {
    var view: View = make(false)
        private set
    val sharp: Boolean get() = view is TextureView

    private fun make(texture: Boolean): View =
        if (texture) TextureView(parent.context) else SurfaceView(parent.context).apply { if (this@PictureSurface.mediaOverlay) setZOrderMediaOverlay(true) } // mediaOverlay: above the engine's own surface, below the window's own views

    private fun put(p: ExoPlayer, v: View) { if (v is TextureView) p.setVideoTextureView(v) else p.setVideoSurfaceView(v as SurfaceView) }

    /** Gives the player the current view (the start of a film). */
    fun bind(p: ExoPlayer) = put(p, view)

    /** The film's frame rate is known (or changed): swap the view if the rule now says the other kind. A film without a frame rate stays where it is. */
    fun choose(p: ExoPlayer) {
        val fps = p.videoFormat?.frameRate ?: return
        val want = VideoPicture.useTexture(mode(), fps)
        if (want == sharp) return
        val old = view
        val at = parent.indexOfChild(old)
        if (at < 0) return
        val lp = FrameLayout.LayoutParams(old.layoutParams as FrameLayout.LayoutParams)
        val next = make(want)
        parent.addView(next, at, lp)
        parent.removeView(old)
        view = next
        put(p, next)
        log("picture: ${VideoPicture.name(want)} at ${if (fps > 0f) "$fps fps" else "unknown fps"}")
    }
}
