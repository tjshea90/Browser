package app.kestrel.core.ui

/**
 * PV1 (owner 2026-11-18: "I just opened a new private tab, and once i began to load a site, an old regular tab website i visited flashed. It should have only shown the private tab home page transition to the
 * page i typed in"): the browser has ONE page view for all tabs, and it keeps showing the last frame of the tab that used it before until the new tab's session has drawn its own. So whenever the page view is
 * handed to another session, a plain curtain in the page background covers it until that session has painted: the old tab's picture is never seen, and a private tab never shows a regular tab's page (or the
 * other way round).
 */
object CurtainRule {
    /** HOME (LV1): the same session, but a page was opened from the Home screen: the view still holds the page that was behind Home (core HomeExit says when the cover goes). */
    enum class Why { UNPAINTED, KIND_CHANGED, SWAPPED, HOME }

    /**
     * [newPainted]: the session being shown has already painted a page of its own (a live tab coming back). [prevPrivate]: whether the tab whose picture is still on the view was private (null = unknown or gone).
     * FL1a (owner 2026-11-30: "many times I see a flash of the last site loaded when I go to a new site in a different tab"): this is only asked when the view is handed to a DIFFERENT session, and then the
     * old session's last frame is on the view until the new one has drawn, whatever the kind of tab: so there is always a reason (SWAPPED for a live tab of the same kind, which used to get none). The
     * live uploads showed 51 of 89 curtains ended by the old 3 s timeout (a slow hotspot: the first paint takes longer), which uncovered the old tab's frame.
     */
    fun needed(newPainted: Boolean, prevPrivate: Boolean?, newPrivate: Boolean): Why = when {
        !newPainted -> Why.UNPAINTED
        prevPrivate != null && prevPrivate != newPrivate -> Why.KIND_CHANGED
        else -> Why.SWAPPED
    }

    /** An unpainted session keeps the curtain until its first contentful paint (or the end of its load); a live one only until its first frame is drawn on the view. */
    fun untilPaint(why: Why): Boolean = why == Why.UNPAINTED || why == Why.HOME
    /** The cap only guards against a page that never reports. An unpainted session waits for its paint far beyond the old 3 s: a slow link must show the plain page colour, never the old tab's frame. */
    fun timeoutMs(why: Why): Long = if (untilPaint(why)) 15_000L else 1_500L
}
