package app.kestrel.core.update

/**
 * AUD1f (owner 2026-12-11: "make any updates available for the engine and ad blocking and compatibility already in the app automatically update in the background when the app launches").
 *
 * What updates by itself, and how often it LOOKS (every look is a conditional request: an unchanged answer is a 304 with headers only, so a look costs a few hundred bytes on the hotspot):
 *  - the ad-blocking and site-fix lists (uBlock Origin, EasyList and the rest): a look when the app comes to the front and the last good one is older than [LISTS_GAP_MS], [LISTS_DELAY_MS] after it
 *    came to the front (the page the person opened comes first); plus the daily background job;
 *  - the app itself, which CARRIES the browser engine (GeckoView) and Mozilla's site fixes (webcompat): a look under the same rule ([RELEASE_GAP_MS]), and a new release is downloaded in the background by
 *    itself (Settings > "Download updates in the background", now on by default) so only Android's own Install tap is left (Android 12 and newer install without it).
 * Before this the look came once a day (lists: 30 hours), so a release or a list fix sat unseen for most of a day.
 *
 * A failed look is tried again no sooner than [RETRY_GAP_MS] (a flaky hotspot must not be asked every time the app comes to the front).
 */
object AutoUpdate {
    const val RELEASE_GAP_MS = 3L * 3600_000L
    const val LISTS_GAP_MS = 3L * 3600_000L
    const val RETRY_GAP_MS = 30L * 60_000L
    const val LISTS_DELAY_MS = 20_000L

    /** Is a look due? [lastOkMs]: when the last look that worked ended (0 = never); [lastTryMs]: when the last look of any kind began (0 = never, this process). A clock that went backwards counts as "long ago". */
    fun due(lastOkMs: Long, lastTryMs: Long, nowMs: Long, gapMs: Long): Boolean {
        val sinceOk = if (lastOkMs <= 0L || nowMs < lastOkMs) Long.MAX_VALUE else nowMs - lastOkMs
        val sinceTry = if (lastTryMs <= 0L || nowMs < lastTryMs) Long.MAX_VALUE else nowMs - lastTryMs
        return sinceOk >= gapMs && sinceTry >= RETRY_GAP_MS
    }
}
