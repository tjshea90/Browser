package app.kestrel.core.session

/**
 * LV1 (owner 2026-12-25: "If I close the kestrel app completely, I want it to stop loading. If I only switch apps, continue loading pages in the background so that when I switch back to kestrel they are loaded"):
 * the page in front is put to rest when the app is left (battery, data), and the engine then stops its timers and workers. A page that is still loading would come to a stand in the middle, so it stays awake until it has
 * finished and a little longer: many pages fetch their contents only after the engine calls them loaded. Pure, so it is unit tested.
 */
object AwayRule {
    /** How long after the end of its load, or after its address changed without a load, a page may still be filling itself. */
    const val SETTLE_MS = 10_000L
    /** Never longer than this after the app was left: a page that never ends must not run for hours. */
    const val CAP_MS = 120_000L
    /** How often the page is looked at while it stays awake. */
    const val LOOK_MS = 2_000L

    /**
     * May the page in front stay awake? [sinceEndedMs] / [sinceLandedMs]: since its last load ended and since its address last changed (Long.MAX_VALUE = never). [awayMs]: since the app was left. [media]: it plays
     * something: it rests at once, no sound goes on when the app is left (SND1). [pressed]: the person tapped the page after that: a finished page that was used may have been made to play something, so it rests as before.
     */
    fun stayAwake(loading: Boolean, sinceEndedMs: Long, sinceLandedMs: Long, awayMs: Long, media: Boolean, pressed: Boolean): Boolean =
        !media && awayMs < CAP_MS && (loading || (!pressed && minOf(sinceEndedMs, sinceLandedMs) < SETTLE_MS))
}
