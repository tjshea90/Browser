package app.kestrel.core.session

/**
 * LV1 (owner 2026-12-25: "When I go to the home page, then go to a new page from the home page, it begins to load the last page I went to before the home page. It shouldn't waste any time or internet or flash the
 * prior page at all"; "Any time I ... go to ... the home page ... it should immediately stop loading the prior page. No cpu or internet"): what happens to the page that is under the Home screen.
 *
 * The page is not closed: Back brings it back as it was, with typed text and place (HM1, IB2). It is put to rest: the engine makes it inactive, its timers, drawing and sound stand still (requests that are open and
 * workers go on by themselves: an upload or an answer that is being written ends). What it was still loading is stopped first, because an inactive page goes on loading. What was stopped is remembered ([Cut]), so that the page is whole when the person comes back to it.
 *
 * Pure (no Android), so it is unit tested. research/LV1_LEAVE_STOPS_2026-12-25.md
 */
object HomeRule {
    /** What was stopped when Home was laid over the page. */
    enum class Cut {
        /** Nothing: the page had finished, or it must not be stopped. */
        NONE,
        /** The app had asked for an address and its first bytes had not come yet: it is asked for again. */
        ADDRESS,
        /** The page was there but not finished: it is loaded again. */
        PAGE,
        /** The page was there and only pictures (or adverts) are missing: it is shown as it is and asks for them itself (content.js). */
        PARTS,
    }

    /**
     * [loading]: the tab is still loading. [asked]: the app itself asked for the address that is on its way (typed, a tile, a menu: always a plain request that can be asked for again). [landed]: the page that is loading
     * has taken the place of the one before. [keep]: a stop would lose something that cannot be brought back (see [keep]).
     *
     * A page asked for by the PAGE (a link, a form) that has not landed yet is left alone: it may carry what the person sent. It is judged again when it lands ([onLanded]).
     */
    fun onHome(loading: Boolean, asked: Boolean, landed: Boolean, keep: Boolean): Cut = when {
        !loading -> Cut.NONE
        asked -> Cut.ADDRESS
        landed && !keep -> Cut.PAGE
        else -> Cut.NONE
    }

    /** A page landed while Home is over it (a link was tapped, then Home): the rest of it is not loaded for nobody. */
    fun onLanded(loading: Boolean, keep: Boolean): Cut = if (loading && !keep) Cut.PAGE else Cut.NONE

    /**
     * A page that is loading is not stopped when a stop would cost more than the rest of the load: the person has used a text field of it ([typed]), it plays or has just played something with sound ([media]), or it is
     * the answer to a form the person sent ([answersForm]: loading it again would send the form again). It then only rests: what is open ends by itself and nothing new is started by a timer.
     */
    fun keep(typed: Boolean, media: Boolean, answersForm: Boolean): Boolean = typed || media || answersForm

    /**
     * A page was opened from Home and has not come yet ([waiting]). A request that is neither the app's own ([direct]) nor a server's redirect comes from the page behind Home: its timers are released for that moment, and a refresh of
     * its own that fell due while it rested would take the place of the page the person asked for. It is refused, and the address of the person is asked for again (at most [AGAIN_MAX] times).
     */
    fun pushesIn(waiting: Boolean, direct: Boolean, redirect: Boolean): Boolean = waiting && !direct && !redirect
    const val AGAIN_MAX = 3

    /**
     * ... but the engine also tries another form of the asked address by itself when that one fails: with or without "www." when the certificate is made out to the other name, https when the plain port is closed, http when its
     * own https try failed. No page asked for that one ([trigger] is empty). A page the app opened refreshes itself without a trigger, too: that is the address of the page [behind] Home, and is no such try, unless it is the
     * [asked] address in another form.
     */
    fun engineRetries(uri: String, trigger: String?, asked: String, behind: String): Boolean = trigger.isNullOrEmpty() && (plain(uri) == plain(asked) || plain(uri) != plain(behind))

    /** The address without what those tries change: the scheme, "www.", and what makes no difference ("#...", a "/" at the end). */
    private fun plain(url: String): String = url.substringBefore('#').substringAfter("://").removePrefix("www.").removeSuffix("/")

    /** How a page that was cut is made whole when it is shown again: only a page the person has seen is loaded again in place (its text fields and its place are kept by the engine); else its address is opened like a new one. */
    enum class Finish { NOTHING, RELOAD, OPEN }

    fun finish(cut: Cut, seen: Boolean): Finish = when (cut) {
        Cut.NONE, Cut.PARTS -> Finish.NOTHING
        Cut.ADDRESS -> Finish.OPEN
        Cut.PAGE -> if (seen) Finish.RELOAD else Finish.OPEN
    }
}

/**
 * LV1: a page was opened from the Home screen over another page. The page view still holds the last frame of the page behind Home, so a plain cover in the page colour stays over it until the new page itself is on the
 * screen: it has landed ([located]), it has something to show ([painted]) and a frame with that in it has been drawn ([drawn]). The engine reports a "first frame" also when it only starts to draw again (as it does when
 * Home goes away), and once more after the landing with the old picture still in it (seen on film: the old page for one or two frames, 2026-12-26). So nothing before the landing counts, and a frame from before the paint
 * counts only when the two reports belong together ([SAME_FRAME_MS]: they come by different ways). Each call says whether the cover can go now; [now] = uptime in ms.
 */
class HomeExit {
    var started = false; private set
    var landed = false; private set
    private var paint = false
    private var frameAt = 0L
    private var shown = false

    /** A frame was drawn since the page landed. */
    val framed: Boolean get() = frameAt != 0L

    /** The engine began to load a page. */
    fun pageStarted() { started = true }

    /** The address changed. Without a load before it, it is a place in the page behind Home (#...): that page is the one that was asked for. */
    fun located(): Boolean { if (!started) return true; landed = true; return shown }

    fun painted(now: Long): Boolean { if (!landed) return false; paint = true; if (frameAt != 0L && now - frameAt <= SAME_FRAME_MS) shown = true; return shown }

    fun drawn(now: Long): Boolean { if (!landed) return false; frameAt = now; if (paint) shown = true; return shown }

    /** The page has something to show, but no frame of it has been reported: how long the cover waits for one before it goes all the same. */
    fun frameWaitMs(): Long = if (frameAt != 0L) LATE_FRAME_MS else FRAME_WAIT_MS

    companion object {
        /** The new page has something to show but no frame was reported at all: the cover goes after this time all the same. */
        const val FRAME_WAIT_MS = 500L
        /** ... but there was a frame before it had something to show: the engine may not report another one, and the next frame is a matter of a few screen refreshes. */
        const val LATE_FRAME_MS = 120L
        /** A frame reported at most this long before "something to show" is the frame that shows it. */
        const val SAME_FRAME_MS = 40L
        /** The new page has landed but never says that it has something to show (an empty page). */
        const val PAINT_WAIT_MS = 15_000L
        /** The load ended and no page came (a download, an empty answer, Stop): a moment for a second try of the app itself (https, a direct address) before Home comes back. */
        const val NOTHING_CAME_MS = 300L
        /** An address asked for again has not even begun to load after this time: it does not come. */
        const val AGAIN_MS = 5_000L

        /** The load ended without a page, but the app has asked for an address since ([askedAt] is later than the last start [startedAt]): that one may still come. */
        fun mayStillCome(askedAt: Long, startedAt: Long, now: Long): Boolean = startedAt < askedAt && now - askedAt < AGAIN_MS
    }
}
