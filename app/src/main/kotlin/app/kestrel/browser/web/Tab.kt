package app.kestrel.browser.web

import android.graphics.Bitmap
import android.os.Bundle
import android.webkit.WebView
import app.kestrel.core.media.MediaList
import app.kestrel.core.shield.ShieldSettings
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicIntegerArray
import java.util.concurrent.atomic.AtomicLong

/** What the native error screen should say. Shown over the page area while [Tab.error] is set. */
sealed class ErrorScreen {
    class Network(val failingUrl: String, val code: Int, val description: String) : ErrorScreen()
    class Ssl(val url: String, val host: String, val summary: String, val issuer: String) : ErrorScreen()
    class HttpsUnavailable(val httpUrl: String, val host: String) : ErrorScreen()
    class Dangerous(val url: String, val host: String, val category: Int) : ErrorScreen()
    class Crashed(val url: String) : ErrorScreen()
}

/**
 * One browser tab. UI-thread state is plain; the few fields read by WebView IO threads inside shouldInterceptRequest
 * ([topHost], [shields], [pageAllowed], counters) are volatile/atomic.
 */
class Tab(override val id: Long) : app.kestrel.core.account.AccountPage {
    // ---- ACC1 (Kestrel G; the WebView build never sets them): which login this page has and which pages are one tab on the screen (core AccountPages)
    /** The added account this page is signed in with; null = the ordinary login (every tab, until the owner adds an account). Set before the engine session is made, never while there is one. */
    override var account: String? = null
    override var group = 0L
    override var behind = false
    override var backTo = 0L
    // ---- UI-thread state
    /** "" = new-tab page. TP1: a new PAGE (not just a #fragment) takes the preview of the old one away at once: the grid shows the site's card until a picture of THIS page exists. */
    var url: String = ""
        set(v) {
            field = v
            if ((thumb != null || thumbPage.isNotEmpty()) && thumbPage != app.kestrel.core.ui.ThumbRule.pageOf(v)) { thumb = null; thumbAt = 0L; thumbPage = "" }
        }
    var title: String = ""
    var webView: WebView? = null // WebView build only
    var engineData: Any? = null // Gecko build only: its per-tab session state (this shared class must not name Gecko types)
    var savedState: Bundle? = null // WebView state while hibernated
    var progress = 0
    var loading = false
    var canGoBack = false
    var canGoForward = false
    var parentId = 0L
    var desktop = false
    var lastActive = System.currentTimeMillis()
    var favicon: Bitmap? = null
    var error: ErrorScreen? = null
    var pendingLoad: String? = null // restored from the session but not loaded yet (lazy: no network at startup)
    var reloadMs = 0L // PERF24: how long the page's last successful load took to finish (ms; 0 = unknown): a tab that is expensive to bring back is the last one put to sleep (core LiveBudget.sleepPlan)
    var lazyStart = false // PERF17b: the app started after a long break: this tab waits on the Home screen for the Continue tap (its page is not loaded); cleared when the page is shown
    var cacheFirstOnce = false // next load prefers the HTTP cache (restoring / hibernated tabs cost no data)
    var injectToken = 0 // per-page-load random token naming the page-side idempotence marker (0 = nothing injected yet); see ScriptInjector
    var savedCopyOnce = false // next load may ONLY use the HTTP cache ("Open saved copy" on the hotspot-has-no-internet page)
    @Volatile var isFreshPopup = false // opened by a page: its first navigation is checked against $popup rules (AH3 F33: the request thread reads it)
    @Volatile var openerHost: String? = null
    var upgradedFrom: String? = null // http URL we rewrote to https (needed for the strict fallback screen)
    var upgradedTo: String? = null
    var crashCount = 0
    var lastCrash = 0L
    var imagesAllowedOnce = false // STRICT data saver: user tapped "Load images" for this page
    val sslBypassHosts = TimedHosts()      // AIHUB F2: a "proceed anyway" tap lasts 10 minutes, it is not for the rest of the tab's life
    val httpOkHosts = TimedHosts()
    val dangerOkHosts = TimedHosts()
    var lastSslTag = ""                    // AIHUB F2: error type of the warning the person last saw; a different error on the same host is not covered by the tap
    var findOpen = false
    var pendingNav: String? = null // an address WE asked the engine to load that has not committed yet (a download never commits)
    /** RV5: when [pendingNav] was set (uptime ms): the excuse "the owner just navigated" for a download that nobody tapped lasts 15 s, not for as long as the old page lives. */
    @JvmField var pendingNavAt = 0L
    var prevUrl = ""               // what the tab showed before that
    var showHome = false // the Home screen is laid over this tab's page (the Home button); the page's session stays alive underneath
    var thumb: Bitmap? = null // small snapshot of the page for the tab grid (RGB_565, about 240 px wide); never written to disk for a private tab
    var thumbAt = 0L // uptime millis of that snapshot
    /** TP1: the page ([app.kestrel.core.ui.ThumbRule.pageOf]) the preview in [thumb] was taken for; "" = no preview. */
    var thumbPage = ""
    var scrollY = 0 // where the page is scrolled, as the engine last said (Gecko build; the last look keeps it with the picture); UI thread
    /** RX3-BK2: where each page of this tab was when the owner left it (CSS px as the page reports them; RAM only, dies with the tab, never written to disk); thread-safe (the bridge's worker thread reads it too). */
    val scrollByUrl = app.kestrel.core.session.ScrollMemory()
    /** When the engine last said a script of this page has been running for a long time (AY1: waited for without asking); 0 = never on this page. A page stuck like that cannot answer a long press, the touch detector does. */
    @Volatile var slowScriptAt = 0L
    var dialogCount = 0 // JS alert/confirm/prompt count for this page load (spam guard)
    var dialogsSuppressed = false
    /** Videos, audio files and stream playlists this page has loaded (Gecko build: filled by the Shields extension's sniffer); cleared when a new page starts. UI thread only. */
    val media = MediaList()
    /** NM1: what this page says about WHICH video is on (the episode its list marks, the show's name): names.js tells it, a new page forgets it. UI thread only. */
    var nameClues: app.kestrel.core.media.NameClues? = null

    val isNewTab: Boolean get() = url.isEmpty() && pendingLoad == null
    val displayTitle: String get() = if (title.isNotBlank()) title else if (url.isEmpty()) "New tab" else url

    /** The Home button's Home screen is in front of this tab's page (a blank new tab is not this: it has no page behind it). */
    val homeOverPage: Boolean get() = showHome && !isNewTab

    /** What the tab switcher and the tab list call this tab: "Home" while Home is laid over its page (owner: the switcher kept showing the last web site), "New tab" for a blank tab, else the page title. */
    val cardTitle: String get() = if (isNewTab) "New tab" else if (showHome) "Home" else displayTitle

    // ---- shared with WebView IO threads
    @Volatile @JvmField var topHost: String? = null
    @Volatile @JvmField var mainUrl: String? = null // URL of the most recent main-frame request (to tell main-frame SSL errors from subresource ones)
    @Volatile @JvmField var shields: ShieldSettings = ShieldSettings()
    @Volatile @JvmField var pageAllowed = false
    /** The last real tap the page reported (pop-up and redirect guard): when (uptime millis) and the link it was on ("" = not on a link). */
    @Volatile @JvmField var lastTapAt = 0L
    @Volatile @JvmField var lastTapHref = ""
    @JvmField val blocked = AtomicIntegerArray(4) // per Category, this page
    @JvmField val pendingLifetime = AtomicLong(0) // blocked since last flush to preferences
    @JvmField val shieldDirty = AtomicBoolean(false)

    fun blockedTotal(): Int { var n = 0; for (i in 0 until 4) n += blocked.get(i); return n }
    /** What Firefox's own tracking protection blocked on this page, as "host/path [category]" lines (at most 30; Diagnostics shows them; cleared with the counters at every new page). */
    @JvmField val engineBlocks: MutableList<String> = java.util.Collections.synchronizedList(ArrayList())
    fun resetPageCounters() { for (i in 0 until 4) blocked.set(i, 0); engineBlocks.clear() }
}


/** AIHUB F2: hosts the person chose to continue to, each with a 10 minute life and an optional tag (the kind of SSL error) that must match. */
class TimedHosts(private val now: () -> Long = { System.currentTimeMillis() }) {
    private val until = HashMap<String, Long>()
    private val tags = HashMap<String, String>()
    @Synchronized fun add(host: String, tag: String = "") { until[host] = now() + LIFE_MS; tags[host] = tag }   // AH3 F33: the request thread and the UI thread share the two maps
    @Synchronized operator fun contains(host: String): Boolean = contains(host, null)
    @Synchronized fun contains(host: String, tag: String?): Boolean {
        val u = until[host] ?: return false
        if (now() > u) { until.remove(host); tags.remove(host); return false }
        return tag == null || tags[host] == tag
    }
    @Synchronized fun clear() { until.clear(); tags.clear() }
    companion object { const val LIFE_MS = 10 * 60 * 1000L }
}
