package app.kestrel.core.media

/**
 * TV1 (owner 2026-12-04: "textureview is significantly sharper for videos than surfaceview on my tablet. Should anything be changed in kestrel to default to textureview?").
 *
 * Which kind of view Kestrel's OWN player (full screen and in the page, Media3) draws a film on. Two facts about this tablet pull in opposite directions:
 *  - sharpness: the owner sees a TextureView (the GPU draws the film into the window) as clearly sharper than a SurfaceView (the screen's own layer, scaled by the display hardware);
 *  - smoothness: the YT Lite test on the same tablet (research/YTLITE_SAME_TABLET_2026-12-03.md section 2) measured a TextureView film of 720p60 making the GPU redraw the whole window per frame: 17 times
 *    the window frames, 97 % of them late, about 30 full-window frames a second at best. A film of 30 frames a second or less fits inside that, 50 and 60 do not.
 * So Automatic gives the sharp picture to films that can afford it and the layer picture to the rest. The switch in Settings overrides it either way (the owner's eyes decide, not this rule).
 *
 * ATV2f (owner 2026-12-12: "Textureview looks better on this tablet, but it is probably better to use surfaceview but force opengl rendering, which supposedly keeps the quality of video but is more
 * efficient"): Automatic now tries the own renderer FIRST ([OWN]: the GPU draws every picture, bilinear like a TextureView, onto our own SurfaceView, so the window is not redrawn per picture) wherever it
 * can run, and falls back to the rule above where it cannot or once it has stopped the app ([useOwn] `gaveUp`). research/AUTOTUNE_V2_VERIFICATION.md, last row of section 1.
 */
object VideoPicture {
    const val AUTO = 0
    const val SHARP = 1
    const val SMOOTH = 2
    /**
     * YL3 (the YT Lite app on the same tablet, research/YTLITE_SAME_TABLET_2026-12-03.md section 13): the film is decoded into a SurfaceTexture of ours and the GPU draws every picture, bilinear
     * as a TextureView does, onto an ordinary SurfaceView: the sharp look without the window being redrawn per picture (YT Lite: pixel-identical to the TextureView, 58 of 59 pictures a second of
     * a 60 fps film). Since ATV2f also Automatic's first choice. Where it cannot be used ([ownPossible] false) the choice behaves like Automatic.
     */
    const val OWN = 3
    const val LAST = OWN

    /** The highest frame rate Automatic still gives the sharp picture (a 29.97 or 30 fps film; 25 and 24 below it). Above it a TextureView cannot keep up on this GPU. */
    const val MAX_SHARP_FPS = 30.5f

    /** True = draw on a TextureView. [frameRate] is the film's own (a negative or zero number = not known: the layer picture, the one that has always worked). */
    fun useTexture(mode: Int, frameRate: Float): Boolean = when (mode) {
        SHARP -> true
        SMOOTH -> false
        else -> frameRate > 0f && frameRate <= MAX_SHARP_FPS
    }

    /**
     * Whether the own renderer is the picture: for the choice [OWN], and (ATV2f) for Automatic, only where it can be used (Android 13 or older: YT Lite never ran it on newer; a device without a place for
     * its marker file: no). [gaveUp] = it stopped the app once on this install: Automatic never tries it again (no loop through "back to Automatic"); only the owner's explicit [OWN] choice does.
     */
    fun useOwn(mode: Int, ownPossible: Boolean, gaveUp: Boolean = false): Boolean = when (mode) { OWN -> ownPossible; AUTO -> ownPossible && !gaveUp; else -> false }

    /** The rule for the plain views when the own renderer is not the picture: the choice [OWN] then follows Automatic. */
    fun plainMode(mode: Int): Int = if (mode == OWN) AUTO else mode

    /** For the Settings row and the log: the own renderer's use needs Android 13 or older (SDK 33). */
    const val OWN_MAX_SDK = 33

    fun name(texture: Boolean) = if (texture) "sharp (TextureView)" else "smooth (SurfaceView)"
}
