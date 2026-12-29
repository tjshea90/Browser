package app.kestrel.browser

/** Facts about the engine build that shared UI text must get right. The WebView build keeps the defaults; the Gecko build sets them at startup. */
object Flavor {
    /** The engine encrypts DNS lookups itself (DNS over HTTPS), so Settings must not tell the user to configure Private DNS system-wide. */
    @JvmField var secureDnsBuiltIn = false

    /** Which GitHub Releases belong to THIS app: tags start with this ("kestrel-v" = Kestrel on the WebView, "kestrel-g-v" = Kestrel G). Used by the in-app updater. */
    @JvmField var updateTagPrefix = "kestrel-v"

    /** The app's name as shown in the updater ("Kestrel" for the Firefox-engine build, "Kestrel" on the WebView build: the WebView app's launcher label is "Kestrel Light" so the two can sit side by side). */
    @JvmField var title = "Kestrel"

    /** THM1: the browser can wear another look and its bars can be moved (Kestrel G): Settings shows "Theme and layout". */
    @JvmField var hasLooks = false

    /** The engine has the "Scroll feel" prefs (Gecko build only): Settings shows the row. */
    @JvmField var hasScrollFeel = false

    /** The engine keeps tabs live by a memory budget (Gecko build): Settings shows the "Tabs kept ready" row. */
    @JvmField var hasTabBudget = false
    /** CPF1 F2: the engine can run its pages in two processes (Settings > Appearance > Page processes). */
    @JvmField var hasPageProcs = false

    /** The engine view reports pull-down gestures (Gecko build only): Settings shows the "Pull down to refresh" row. */
    @JvmField var hasPullRefresh = false


    /** Video and social embeds can wait for a tap (Gecko build only: the built-in extension does it): Shields and Settings show the "Embeds wait for a tap" switch. */
    @JvmField var hasEmbedWait = false

    /** Kestrel G: the engine's cookie and fingerprint protection are engine-wide (fixed when it starts, or one global switch), so the per-site cookie and fingerprint rows and the global cookie row would do nothing: they are hidden. */
    @JvmField var shieldsEngineWide = false

    /** The pop-up and forced-redirect guard runs in the Gecko extension only (Gecko build): Settings shows its switch. */
    @JvmField var hasPopupGuard = false

    /** The one-hand mini navigation panel (top right) exists in the Gecko build: Settings shows its switch. */
    @JvmField var hasMiniNav = false
    /** Kestrel G: the page-world scriptlets of the filter lists (AW1b). */
    @JvmField var hasScriptlets = false
    /** Kestrel G (RX3-Y2): the built-in ad skipper for video players (YouTube first): Settings shows its switch. */
    @JvmField var hasAdSkipper = false
    /** Kestrel G (YS1): a tap on a video player's progress bar moves the video when the page does not (seekbar.js): Settings shows its switch. */
    @JvmField var hasTapSeek = false
    /** Kestrel G (BK10): Back is instant for pages that forbid caching (background.js): Settings shows the "Instant Back" switch. */
    @JvmField var hasInstantBack = false
    /** Kestrel G (LD1): the live diagnostics for Claude (diag/LiveDiag): Settings shows its section. */
    @JvmField var hasLiveDiag = false
    /** Kestrel G (FS1): the screen turns with the tablet while a video is full screen, and a small rotate button shows there: Settings shows the "Turn the screen for full-screen video" choice. */
    @JvmField var hasFullscreenTurn = false
    /** Kestrel G (PDF1): the engine has its own PDF viewer, so Settings > Downloads offers "Open PDF files in the page" (the system WebView has none and always downloads). */
    @JvmField var hasPdfViewer = false
    /** AIHUB F7: the build runs the download engine / the phone helper; the system-WebView build has neither, so Settings hides both sections. */
    @JvmField var hasDownloadEngine = false
    @JvmField var hasPhoneHelper = false
    /** Kestrel G (VC1): a video that has no controls of its own gets Kestrel's bar (videobar.js): Settings shows the "Video controls" choice. */
    @JvmField var hasVideoBar = false

    /** The browser engine bundled in this build ("160.0", empty on the WebView build, whose engine is the system's) and where Mozilla lists the newest one; the daily look tells the owner when a newer one exists. */
    @JvmField var engineVersion = ""
    @JvmField var engineMetaUrl = ""

    /** The engine's network switches (DNS over HTTPS, HTTP/3) can be changed live (Gecko build): Settings shows the "Network lab" rows. */
    @JvmField var hasNetworkLab = false
    /** OPT1: the Auto-tune screen exists (Kestrel G only: it drives the Firefox engine). */
    @JvmField var hasAutoTune = false
    /** KR1: Kestrel G can keep the page ready (a foreground service) while the app is away: Settings shows the "Keep the page ready when I leave" choice. */
    @JvmField var hasKeepReady = false
}
