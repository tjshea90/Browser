package app.kestrel.browser.web

import org.mozilla.geckoview.GeckoSession

/** Gecko half of a tab (the shared [Tab] only has an opaque `engineData` slot). */
class GeckoTabData {
    var session: GeckoSession? = null
    var state: GeckoSession.SessionState? = null // updated by ProgressDelegate.onSessionStateChange; used to bring a hibernated tab back
    var privateTab = false
    /** ACC1: the added account this page is signed in with (core AccountId = the engine's session context); null = the first account of every site, the ordinary login. Set before the session is made and never changed after. */
    @JvmField var account: String? = null
    var stateJson: String? = null // the saved state read from tabstate/<id>.json at start; parsed only when the tab is opened (a tab nobody opens costs nothing)
    var stateWritten: GeckoSession.SessionState? = null // the state object whose text is in tabstate/<id>.json now (the same object is not written twice)
    var stateWrittenUrl: String? = null // the address the tab showed when that file was written: a different address with no newer state = the file is out of date
    var delegates: TabDelegates? = null
    /** RX3-S1: the page's video is playing (the engine's media session said PLAY and has not said pause / stop / end since): the neon glow holds still meanwhile. UI thread. */
    var videoPlaying = false
    /** ROT1: the engine's media session of this page while it is active (it exists only for AUDIBLE media), so the app can pause the video while the screen turns. UI thread. */
    var mediaSession: org.mozilla.geckoview.MediaSession? = null
    /** ROT2: this page runs `turn.js`, tells its viewport (`vpt`) and the last report was the view's size: after a turn its next report can say when it has the new size. A page whose viewport is never the view's
     *  (desktop mode, zoomed) is not waited for. A new session forgets it. UI thread. */
    var vpOk = false
    /** FS1: the picture size (pixels) of the video that plays on this page, as its element reported it ([picturePlayed] = from an element that really played); 0 = not known. A new page forgets it ([VideoFlow.clearTab]). */
    var pictureW = 0
    /** RX4-X2: when (uptime ms) and with which address the page's navigation began: a touch BEFORE it is the tap that opened the page, not a touch of the page. */
    var pageStartedAt = 0L
    /** NAV1: when (uptime ms) the app itself stopped this tab's page because it was about to ask the engine for another one (address bar, Back, Forward): the engine's "that load ended" answer belongs to that stop. */
    @JvmField var navStopAt = 0L
    /** NAV1: when (uptime ms) the engine asked the app "may I load this?" for this tab's own window (a tap on a link, a script): the gap to the engine's page start is how long the next page took to begin. 0 = none pending. */
    @JvmField var loadRequestAt = 0L
    var loadErrorAt = 0L          // PERF12: when the engine last reported a real load error for this tab (onLoadError): a load that stops WITHOUT one was cut short (a redirect, a tap on a link, Stop), not failed
    /** PV1: this tab's current session has painted a page of its own (set at the first contentful paint, cleared when a session is made): a live tab coming back needs no curtain over the page view. */
    @JvmField var painted = false
    /** EM1k: the address of the page the engine last painted (first contentful paint); the "last look" of a page that is still loading is taken only when it matches the tab's address now. In memory only. */
    @JvmField var paintedFor = ""
    var pageStartUrl = ""
    /** LV1: the page is under the Home screen and the engine has put it to rest (its timers, drawing and sound stand still). */
    @JvmField var resting = false
    /** LV1: the next page was asked for from the Home screen while this one lay at rest: the tab is made active when that page is here (BrowserActivity.wakeNow), so that the old one goes on resting until then. */
    @JvmField var wakeAtLanding = false
    /** LV1: Home was pressed while an address was on its way ([cut] = ADDRESS): the page that is still there under it. */
    @JvmField var underHome: LeftHome? = null
    /** LV1: when (uptime ms) the page was shown again and began to ask for its missing pictures; 0 = they have come. */
    @JvmField var filledAt = 0L
    /** LV1: what was stopped when Home was laid over the page (core HomeRule): made good when the page is shown again. */
    @JvmField var cut = app.kestrel.core.session.HomeRule.Cut.NONE
    /** LV1: the pages of this tab (their addresses, RAM only) that the app stopped while they were loading: one that comes back from the engine's kept pages with something missing is loaded again. */
    @JvmField val stoppedPages = LinkedHashSet<String>()
    /** The page that was struck off [stoppedPages] last because the engine said that it had loaded to its end, and when: the engine says that of a page it has KEPT, too, the moment Back shows it again, before the page can say what it lacks. */
    @JvmField var wholeKey = ""
    @JvmField var wholeAt = 0L
    /** LV1: a page was opened from the Home screen and is not on the screen yet. */
    @JvmField var leftHome: LeftHome? = null
    /** LV1: when (uptime ms) the tab's address last changed (a page landed, or moved inside itself), when its last load ended, and when the page last asked for the keyboard (the person used a text field). */
    @JvmField var locatedAt = 0L
    /** LV1: the address of the page that is there (the last one that landed), whatever has been asked for since. */
    @JvmField var landedUrl = ""
    @JvmField var loadEndedAt = 0L
    @JvmField var fieldUsedAt = 0L
    /** PDL1: when (uptime ms) this page handed a download over with its own stream (a service worker, a blob: file): while that download runs the tab is not put to sleep, or the file would be cut. */
    var handedAt = 0L
    var pictureH = 0
    /** ANS54e: Kestrel's own player failed on a film of this page (before its first picture): until this uptime the page's own player plays its films (no second hand-over). */
    @Volatile var handOverOffUntil = 0L
    var picturePlayed = false
    var fieldInput: app.kestrel.browser.PageFieldInput? = null // AU3: sees the page's text field gain and lose focus; the mini keyboard types through it
}

/** LV1: the page that was behind Home when another one was opened from there ([url], [title], [icon], [cut]: [error]: put back when the new page does not come), and the cover's own state. [again]: Back from Home to an address that had been stopped.
 * [asked], [askedAt]: the address the app last asked the engine for and when (uptime ms); [askedAgain]: how often because the page behind Home had pushed in. */
class LeftHome(val url: String, val title: String, val icon: android.graphics.Bitmap?, val cut: app.kestrel.core.session.HomeRule.Cut, val at: Long, val again: Boolean = false, val error: ErrorScreen? = null) {
    val cover = app.kestrel.core.session.HomeExit()
    @JvmField var asked = ""
    @JvmField var askedAt = 0L
    @JvmField var askedAgain = 0
}

internal val Tab.gecko: GeckoTabData get() = (engineData as? GeckoTabData) ?: GeckoTabData().also { engineData = it }
internal var Tab.session: GeckoSession?
    get() = gecko.session
    // a session that is closed, hibernated or replaced sends no "deactivated": what it said about its media ("playing", the MediaSession object) must go with it (alpha49 review: otherwise a turn of the screen
    // covered a page with no video, "paused" a dead session and counted it, and the old session stayed reachable from the tab)
    set(v) { val g = gecko; if (v == null || v !== g.session) { g.videoPlaying = false; g.mediaSession = null; g.vpOk = false; g.resting = false; g.cut = app.kestrel.core.session.HomeRule.Cut.NONE; g.leftHome = null; g.wakeAtLanding = false; g.underHome = null; g.filledAt = 0L; g.landedUrl = ""; g.stoppedPages.clear(); g.wholeKey = "" }; g.session = v }
internal val Tab.isPrivateTab: Boolean get() = gecko.privateTab
