package app.kestrel.core.media

/**
 * YL3 (research/YTLITE_SAME_TABLET_2026-12-03.md section 13): the timing rule of the paced release of Kestrel's own renderer (geckoapp web/GlPicture, web/EvenRelease), ported from YT Lite 1.15.0 where it
 * lifted the own renderer from 90 % to 99-100 % of the released pictures at 60 fps on this tablet. Each picture of a fast film is held back until [LEAD_MS] before its time and then released WITH its time.
 * Pure Kotlin (no Android imports) so the arithmetic is tested here; the thread and the codec calls are in geckoapp.
 */
object PacedRelease {
    /** how long before its own time a picture is handed to the renderer (the display's three buffers hold about 1.2 pictures of that) */
    const val LEAD_MS = 32L
    const val LEAD_NS = LEAD_MS * 1_000_000L

    /** a film this fast (frames a second) or more is paced: 50, 59.94 and 60 qualify, 30 and 29.97 never do; an unknown rate (zero or negative) never */
    const val MIN_FPS = 48f
    fun eligible(fps: Float): Boolean = fps >= MIN_FPS

    /** under this much to wait there is nothing to hold: the picture goes as the stock renderer would send it */
    const val MIN_HOLD_NS = 2_000_000L

    /** pictures held back at once, at most: the decoder needs free buffers to go on decoding */
    const val MAX_HELD = 4

    /**
     * How long to hold a picture whose release time (Media3's, on System.nanoTime's clock) is [targetNs] when it is [nowNs], so that it goes [leadNs] before that time.
     * Null: not worth holding (under [MIN_HOLD_NS] to wait, or no lead).
     */
    fun holdForLeadNs(targetNs: Long, nowNs: Long, leadNs: Long): Long? {
        if (leadNs <= 0L) return null
        val wait = targetNs - leadNs - nowNs
        return if (wait >= MIN_HOLD_NS) wait else null
    }

    /** a moment [holdNs] from now on the uptime clock, rounded to the nearest millisecond */
    fun uptimeAt(uptimeNowMs: Long, holdNs: Long): Long = uptimeNowMs + (holdNs + 500_000L) / 1_000_000L
}
