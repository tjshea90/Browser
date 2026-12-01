package app.kestrel.core.session

/**
 * NAV1 (owner 2026-12-01: "If i click a link or press back or do anything that is meant to load a different page, immediately stop loading the current page and go to the next page as quick as possible"):
 * when does the APP's own navigation (address bar, Home, a menu, Back, Forward, a retry) stop the page in front before it asks the engine for the next one?
 *
 * Why the app has to do it: a load that the app starts (`loadUri`, `goBack`, `goForward`) is opened by the engine's parent process while the old page's own process keeps downloading and running (its late
 * scripts, ad frames and pictures share the 5 Mbit/s hotspot with the new page's first request). A tap on a link in the page is stopped by the page's own content script (content.js, PERF14) because only the
 * page sees that tap before the engine starts the load; the app never sees it until the engine asks "may I load this".
 *
 * The rule is pure (no Android) so it is unit tested.
 */
object LeaveRule {
    /**
     * A Back / Forward step the app issued less than this long ago may still be on its way. The engine counts several quick steps from the page it has not left yet (two presses = two pages back); a stop in
     * between would drop the first step and the second press would go one page too few. So the stop is used for the FIRST step only, never inside a quick series.
     */
    const val HISTORY_STEP_SETTLE_MS = 10_000L

    /** An address typed or chosen: the page in front stops loading when it has a live engine session that is still loading. A page that has finished has nothing to stop. */
    fun stopBeforeAddress(hasSession: Boolean, loading: Boolean): Boolean = hasSession && loading

    /** Back / Forward: the same, except inside a series of quick steps ([sinceLastStepMs] = time since the app issued the previous step in this window; use Long.MAX_VALUE for none). */
    fun stopBeforeHistoryStep(hasSession: Boolean, loading: Boolean, sinceLastStepMs: Long): Boolean =
        hasSession && loading && sinceLastStepMs >= HISTORY_STEP_SETTLE_MS

    /**
     * The engine answers a stop with "this page's load ended without success" ([app.kestrel.core.session] callers log it as a cut-short load). It is the page being LEFT that ended, not the page being asked for:
     * the answer arrives within a moment of our stop, and while it does the next page is already on its way, so the screen must not treat it as "the page finished" (progress line, curtain, preview, visit).
     * True while [sinceStopMs] is inside this window.
     */
    const val STOP_ANSWER_WINDOW_MS = 2_500L
    fun isAnswerToOurStop(success: Boolean, sinceStopMs: Long): Boolean = !success && sinceStopMs in 0..STOP_ANSWER_WINDOW_MS
}
