package app.kestrel.core.media

/**
 * TV1 (owner 2026-12-04: "textureview is significantly sharper for videos than surfaceview on my tablet. Should anything be changed in kestrel to default to textureview?").
 *
 * Which kind of view Kestrel's OWN player (full screen and in the page, Media3) draws a film on. Two facts about this tablet pull in opposite directions:
 *  - sharpness: the owner sees a TextureView (the GPU draws the film into the window) as clearly sharper than a SurfaceView (the screen's own layer, scaled by the display hardware);
 *  - smoothness: the YT Lite test on the same tablet (research/YTLITE_SAME_TABLET_2026-12-03.md section 2) measured a TextureView film of 720p60 making the GPU redraw the whole window per frame: 17 times
 *    the window frames, 97 % of them late, about 30 full-window frames a second at best. A film of 30 frames a second or less fits inside that, 50 and 60 do not.
 * So Automatic gives the sharp picture to films that can afford it and the layer picture to the rest. The switch in Settings overrides it either way (the owner's eyes decide, not this rule).
 */
object VideoPicture {
    const val AUTO = 0
    const val SHARP = 1
    const val SMOOTH = 2

    /** The highest frame rate Automatic still gives the sharp picture (a 29.97 or 30 fps film; 25 and 24 below it). Above it a TextureView cannot keep up on this GPU. */
    const val MAX_SHARP_FPS = 30.5f

    /** True = draw on a TextureView. [frameRate] is the film's own (a negative or zero number = not known: the layer picture, the one that has always worked). */
    fun useTexture(mode: Int, frameRate: Float): Boolean = when (mode) {
        SHARP -> true
        SMOOTH -> false
        else -> frameRate > 0f && frameRate <= MAX_SHARP_FPS
    }

    fun name(texture: Boolean) = if (texture) "sharp (TextureView)" else "smooth (SurfaceView)"
}
