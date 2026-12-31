package app.kestrel.browser

import android.annotation.SuppressLint
import android.app.Activity
import android.app.ActivityManager
import android.app.AlertDialog
import android.app.SearchManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentCallbacks2
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.os.SystemClock
import android.provider.Settings
import android.graphics.Rect
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.CheckBox
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import app.kestrel.browser.R
import app.kestrel.browser.web.KestrelGeckoView
import app.kestrel.browser.ui.DiagnosticsView
import app.kestrel.browser.ui.DownloadPopup
import app.kestrel.browser.diag.PrivateGuard
import app.kestrel.browser.diag.Health
import app.kestrel.browser.diag.StartTimeline
import app.kestrel.browser.data.BrowserDb
import app.kestrel.browser.data.DataMeter
import app.kestrel.browser.data.Entry
import app.kestrel.browser.data.Prefs
import app.kestrel.browser.net.ApkInspect
import app.kestrel.browser.net.Downloads
import app.kestrel.browser.net.NetworkMonitor
import app.kestrel.browser.shield.Engine
import app.kestrel.browser.shield.FilterUpdater
import app.kestrel.browser.shield.UpdateJob
import app.kestrel.browser.shield.Shields
import app.kestrel.browser.ui.ErrorView
import app.kestrel.browser.ui.FindBar
import app.kestrel.browser.ui.ClearDataPanel
import app.kestrel.core.clear.ClearDataFlow
import app.kestrel.core.clear.KeepStore
import app.kestrel.browser.ui.ListPanel
import app.kestrel.browser.ui.Bars
import app.kestrel.browser.ui.LookScreen
import app.kestrel.browser.ui.Looks
import app.kestrel.core.look.Edge
import app.kestrel.core.look.Feature
import app.kestrel.browser.ui.MenuItemSpec
import app.kestrel.browser.ui.NewTabPage
import app.kestrel.browser.ui.Pal
import app.kestrel.browser.ui.Neon
import app.kestrel.browser.ui.NeonBar
import app.kestrel.browser.ui.RestoreOverlay
import app.kestrel.browser.ui.SettingsListener
import app.kestrel.browser.ui.SettingsView
import app.kestrel.browser.ui.ShieldsPanel
import app.kestrel.browser.ui.SuggestionList
import app.kestrel.browser.ui.TabGrid
import app.kestrel.browser.ui.DownloadsScreen
import app.kestrel.browser.download.DownloadController
import app.kestrel.browser.download.Notifier
import app.kestrel.browser.download.PageProxy
import app.kestrel.browser.download.PhoneBridge
import app.kestrel.core.courier.PhoneMode
import app.kestrel.core.download.DownloadView
import app.kestrel.core.download.Source
import app.kestrel.browser.ui.UpdatePanel
import app.kestrel.browser.update.UpdateManager
import app.kestrel.browser.update.UpdateNotifier
import app.kestrel.browser.update.UpdateWait
import app.kestrel.browser.ui.LastLook
import app.kestrel.browser.ui.ThumbStore
import app.kestrel.core.session.BackLab
import app.kestrel.core.session.BackScrollRules
import app.kestrel.core.session.AwayRule
import app.kestrel.core.session.HomeExit
import app.kestrel.core.session.HomeRule
import app.kestrel.core.session.LazyStart
import app.kestrel.core.session.LeaveRule
import app.kestrel.core.session.LastLookMeta
import app.kestrel.core.session.LastLookRules
import app.kestrel.browser.ui.BottomDock
import app.kestrel.browser.ui.DockListener
import app.kestrel.browser.ui.HomeView
import app.kestrel.browser.ui.KeyboardProbe
import app.kestrel.browser.ui.SheetHost
import app.kestrel.browser.ui.menuGrid
import app.kestrel.browser.ui.TopSite
import app.kestrel.browser.ui.dp
import app.kestrel.browser.ui.dpf
import app.kestrel.browser.ui.PullChip
import app.kestrel.browser.web.ErrorScreen
import app.kestrel.browser.web.ExternalIntents
import app.kestrel.browser.web.LeftHome
import app.kestrel.browser.web.NavPolicy
import app.kestrel.browser.web.Tab
import app.kestrel.core.session.Session
import app.kestrel.core.session.SessionCodec
import app.kestrel.core.session.TabRecord
import app.kestrel.core.account.AccountPages
import app.kestrel.core.account.AccountRules
import app.kestrel.core.account.SignInFamily
import app.kestrel.core.tabs.LiveBudget
import app.kestrel.browser.data.Accounts
import app.kestrel.browser.data.TabStateStore
import app.kestrel.browser.ui.AccountsSheet
import app.kestrel.browser.web.AccountEngine
import app.kestrel.browser.ui.BackPictures
import app.kestrel.core.url.Nav
import app.kestrel.core.url.Omnibox
import app.kestrel.core.media.MediaNames
import app.kestrel.core.ui.CurtainRule
import app.kestrel.core.ui.ThumbRule
import app.kestrel.core.url.UrlParts
import app.kestrel.browser.web.ShieldsBridge
import app.kestrel.browser.web.TabDelegates
import app.kestrel.browser.web.gecko
import app.kestrel.browser.web.isPrivateTab
import app.kestrel.browser.web.session
import app.kestrel.core.filter.RequestType
import app.kestrel.core.filter.Verdict
import app.kestrel.core.url.HttpsPolicy
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.OrientationController
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSession.ContentDelegate
import org.mozilla.geckoview.GeckoSession.PermissionDelegate
import org.mozilla.geckoview.GeckoSession.PromptDelegate
import org.mozilla.geckoview.GeckoSessionSettings
import org.mozilla.geckoview.GeckoView
import org.mozilla.geckoview.SlowScriptResponse
import org.mozilla.geckoview.StorageController
import java.io.File

private typealias PopupVerdict = app.kestrel.core.guard.PopupGuard.Verdict

/**
 * The browser window: owns the tab list, swaps what is shown (new-tab page / WebView / error screen), and implements everything the
 * per-tab WebView clients need from the UI. [MainActivity] is the normal window; [PrivateActivity] runs in its own process.
 */
open class BrowserActivity : Activity(), DockListener {
    /** True while the SELECTED tab is a private tab (private sessions live in the same window; the engine keeps nothing of them). */
    private val isPrivate get() = current?.isPrivateTab == true
    internal lateinit var prefs: Prefs
    internal lateinit var pal: Pal
    private lateinit var palRegular: Pal
    private lateinit var palPrivate: Pal
    private lateinit var root: FrameLayout
    private lateinit var column: LinearLayout
    private lateinit var dock: BottomDock
    internal lateinit var sheet: SheetHost
    private lateinit var progress: NeonBar
    private lateinit var content: FrameLayout
    private lateinit var home: HomeView
    private lateinit var errorView: ErrorView
    private lateinit var pullChip: PullChip // the pull-down-to-refresh indicator, over the page
    private lateinit var blockedChip: app.kestrel.browser.ui.BlockedChip // AR1: a page was blocked: one very small icon at the bottom middle for one second; a press opens the page in a new tab
    private lateinit var miniNav: app.kestrel.browser.ui.MiniNav          // AR2: the one-hand navigation panel (Back, Home, Forward, an address bar with its own keyboard) at the top right

    private val miniNavListener = object : app.kestrel.browser.ui.MiniNav.Listener {
        override fun navBack() { val t = current; if (t != null && (t.canGoBack || !t.isNewTab || t.showHome || t.parentId != 0L)) handleBack() } // never sends the whole app to the background from this small panel
        override fun navHome() { if (!homeShown()) onHome() }
        override fun navForward() { current?.let { goForward(it) } }
        override fun navSubmit(text: String) { current?.let { navigate(it, text) } }
        override fun navOpenChanged(open: Boolean) { prefs.miniNavOpen = open }
        // glide typing on the mini keyboard (AT1): the switch, the thumb habit it learned, the words typed that the word list lacked, and the names of the sites visited
        override fun navGlideEnabled() = prefs.glideTyping
        override fun navGlideHabit(): FloatArray? = prefs.glideHabit
        override fun navGlideHabitChanged(habit: FloatArray) { prefs.glideHabit = habit }
        override fun navGlideWords(): String = prefs.glideWords
        override fun navGlideWordsChanged(text: String) { prefs.glideWords = text }
        // what the keyboard learned from the person's choices and typing (AU2): one small text file in the app's own storage, never sent anywhere
        private val learnedFile get() = java.io.File(applicationContext.filesDir, "glide_personal.txt")
        override fun navGlideLearned(): String? = try { learnedFile.takeIf { it.exists() }?.readText(Charsets.UTF_8) } catch (e: Exception) { null }
        override fun navGlideLearnedSave(text: String) {
            try {
                val f = learnedFile; val tmp = java.io.File(f.parentFile, f.name + ".tmp")
                if (text.isEmpty()) { f.delete(); return }
                tmp.writeText(text, Charsets.UTF_8); app.kestrel.browser.Io.replaceFile(tmp, f)
            } catch (e: Exception) { /* the next change tries again */ }
        }
        // typing into the page's own text field (AU3)
        override fun navPageField(): app.kestrel.browser.ui.PageField? {
            val t = current ?: return null
            val ses = t.session ?: return null
            if (geckoView.session !== ses || homeShown(t) || t.error != null || !browserInFront() || currentFocus is android.widget.EditText) return null // a field of the browser's own (address bar, find bar) has the keyboard
            return t.gecko.fieldInput?.probe()
        }
        override fun navKeyboardChanged(showing: Boolean) { if (showing) hideKeyboard() } // the system keyboard goes down while the mini one is up
        /**
         * The Swoop keyboard (a separate app, docs/KEYBOARD-LINK.md), owner request 17: Kestrel ALWAYS types through it when it is installed. The panel's bar opens IT, floating over the page, for the page's focused
         * text field or else the address bar; what is typed goes through Android's own input path, so it is learned in Swoop's one memory. Installed but not the chosen keyboard: Android's keyboard choice opens
         * (an app cannot switch keyboards silently). Not installed: a message and Swoop's download page (R44-6: there is no second keyboard).
         */
        override fun navSwoop(open: Boolean): Boolean {
            // R44-6 (owner 2026-12-02: "There shouldn't be two different keyboards at all. The browser always uses swoop"): this always answers true, so the panel's own keyboard never opens. No switch, no fallback.
            val imm = getSystemService(InputMethodManager::class.java) ?: return true
            if (!app.kestrel.browser.SwoopLink.isInstalled(this@BrowserActivity)) {
                // Swoop is not on this device: say so in plain words and open its download page in a new tab (an app cannot install another app silently)
                if (open) {
                    Toast.makeText(this@BrowserActivity, "Kestrel types with the Swoop keyboard. Install Swoop, then tap the keyboard button again.", Toast.LENGTH_LONG).show()
                    val t = newTabInternal(null, false); show(t); navigate(t, "https://github.com/tjshea90/Keyboard/releases/latest")
                    Io.main.post { if (::miniNav.isInitialized) miniNav.swoopNotUp() }
                }
                return true
            }
            if (!open) { hideKeyboard(); return true }
            if (!app.kestrel.browser.SwoopLink.isChosen(this@BrowserActivity)) { app.kestrel.browser.SwoopLink.offerChoice(this@BrowserActivity, imm); Io.main.post { if (::miniNav.isInitialized) miniNav.swoopNotUp() }; return true }       // (the bar must not claim Swoop is up while the person is still choosing it)
            val target: android.view.View
            if (navPageField() != null) { target = geckoView; target.requestFocus(); imm.showSoftInput(target, 0) }
            else { focusUrlBar(); target = activeField }
            for (delay in longArrayOf(300L, 1100L)) target.postDelayed({ app.kestrel.browser.SwoopLink.sendFloat(imm, target) }, delay) // the keyboard must be bound to the field first; asking twice costs nothing (floating twice is floating once)
            return true
        }
        override fun navPrivateTab(): Boolean = current?.isPrivateTab == true
        // where the person put the panel and how big the keyboard is (AV1)
        override fun navKeyHaptics(): Boolean = prefs.keyHaptics
        override fun navGeometry(): IntArray? = prefs.miniGeom
        // MT1: the tab tray of the panel: the tabs of the kind in front (regular with regular, private with private), in the tab grid's order
        override fun navTabs(): List<app.kestrel.browser.ui.NavTab> {
            val priv = current?.isPrivateTab == true
            return frontTabs().filter { it.isPrivateTab == priv }.map { t -> app.kestrel.browser.ui.NavTab(t.id, t.title, (UrlParts.hostOf(t.url) ?: "").removePrefix("www."), if (t.homeOverPage) null else t.thumb, t === current, t.isPrivateTab, if (t.isPrivateTab || t.isNewTab) null else Accounts.shownName(this@BrowserActivity, t.url, t.account)) }
        }
        override fun navSwitchTab(id: Long) { tabs.firstOrNull { it.id == id }?.let { if (it !== current) show(it) } }
        override fun navCloseTab(id: Long) { tabs.firstOrNull { it.id == id }?.let { doCloseTab(it) } }
        override fun navNewTab() { show(newTabInternal(null, isPrivate)) }      // (no system keyboard: the panel opens its own keys on the new tab's address)
        override fun navGeometryChanged(g: IntArray?) { prefs.miniGeom = g }
        override fun navGlideTitles(done: (List<String>) -> Unit) {
            val d = db ?: return
            Io.exec {
                val titles = try { (d.history(300) + d.bookmarks()).map { it.title }.filter { it.isNotBlank() } } catch (ex: Exception) { emptyList() }
                runOnUiThread { done(titles) }
            }
        }
        override fun navGlideHosts(done: (List<String>) -> Unit) {
            val d = db ?: return
            Io.exec {
                val hosts = try { (d.history(300) + d.bookmarks()).mapNotNull { e -> try { java.net.URI(e.url).host } catch (ex: Exception) { null } }.distinct() } catch (ex: Exception) { emptyList() }
                runOnUiThread { done(hosts) }
            }
        }
    }
    /** AU1: the browser itself is in front (no screen, sheet, tab grid or full-screen video over the page): the only time the invisible corner acts. */
    private fun browserInFront(): Boolean =
        !fullscreenOn && tabGrid.visibility != View.VISIBLE && !sheet.isShowing && lookScreen == null && listOf<View?>(downloadsView, diagView, settingsView, listPanel, clearPanel).none { it != null && it.parent === root }

    /**
     * A web page whose scripts can answer: its own long press tells open space from a link, a picture or text (AY2, content.js), so the touch detector below stays out of the way. Home, an error screen, a
     * page the extension does not run in, and a page stuck in a slow script (it cannot answer anything) use the detector.
     */
    private fun pageAnswersLongPress(): Boolean {
        val t = current ?: return false
        if (homeShown(t) || t.error != null || t.session == null) return false
        if (!t.url.startsWith("http://", ignoreCase = true) && !t.url.startsWith("https://", ignoreCase = true)) return false
        if (t.url.substringBefore('#').substringBefore('?').endsWith(".pdf", ignoreCase = true)) return false // the engine's own PDF viewer is not a page the extension runs in
        val slow = t.slowScriptAt
        if (slow != 0L && SystemClock.uptimeMillis() - slow < SLOW_PAGE_MS) return false
        return true
    }

    /**
     * The window point is on something of the app's own that acts on a press or a long press: the open mini panel, Home's search box, its Go button and its suggestions, a button of the error screen.
     * Not open space (AY2): the touch detector leaves it alone.
     */
    private fun ownActionAt(x: Float, y: Float): Boolean {
        if (::miniNav.isInitialized && miniNav.coversWindowPoint(x, y)) return true
        val t = current ?: return false
        if (homeShown(t)) return ownViewAt(home, x, y)
        if (t.error != null) return ownViewAt(errorView, x, y)
        return false
    }

    /** A clickable, long-clickable or editable view below [root] (not [root] itself: Home and the error screen swallow touches as a whole) is under the window point. */
    private fun ownViewAt(root: android.view.ViewGroup, x: Float, y: Float): Boolean {
        val loc = IntArray(2)
        for (i in 0 until root.childCount) {
            val c = root.getChildAt(i)
            if (c.visibility != View.VISIBLE) continue
            c.getLocationInWindow(loc)
            if (x < loc[0] || x >= loc[0] + c.width || y < loc[1] || y >= loc[1] + c.height) continue
            if (c is android.widget.EditText || c.isClickable || c.isLongClickable) return true
            if (c is android.view.ViewGroup && ownViewAt(c, x, y)) return true
        }
        return false
    }

    private val hotCornerHost = object : app.kestrel.browser.ui.HotCorner.Host {
        override fun zone(): IntArray? {
            if (!::miniNav.isInitialized || !miniNav.available || !browserInFront() || pageAnswersLongPress()) return null
            val loc = IntArray(2); content.getLocationInWindow(loc)
            return intArrayOf(loc[0], loc[1], loc[0] + content.width, loc[1] + content.height) // the whole page area: a long press anywhere puts the panel under the finger
        }
        override fun covers(x: Float, y: Float): Boolean = ownActionAt(x, y)
        override fun fired(downTime: Long, x: Float, y: Float) {
            // the page was given the touch-down: tell it the touch is over, so its own long press (context menu, text selection) never starts
            val cancel = android.view.MotionEvent.obtain(downTime, SystemClock.uptimeMillis(), android.view.MotionEvent.ACTION_CANCEL, x, y, 0)
            window.superDispatchTouchEvent(cancel); cancel.recycle()
            root.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
            miniNav.showAt(x, y)
        }
    }

    // ---- a long press on OPEN space of a web page puts the panel under the finger (AY2, owner message 39). The page's own script tells the app that the press was on open space (content.js, message "os");
    // the app remembers where the finger went down.
    private var pressActive = false
    private var pressX = 0f; private var pressY = 0f; private var pressDownTime = 0L; private var pressEndAt = 0L
    private var pressMovedFar = false
    private var pressSwallow = false
    private var pressOnPanel = false // the touch went down on the mini panel: the page never saw it, so no answer from the page can be about it

    /** True while the rest of a touch that showed the panel (AY2) is being kept from the page; the touch's end ends it, and so does the start of the next touch. */
    private fun pressSwallowing(ev: android.view.MotionEvent): Boolean {
        if (ev.actionMasked == android.view.MotionEvent.ACTION_DOWN) pressSwallow = false
        if (!pressSwallow) return false
        if (ev.actionMasked == android.view.MotionEvent.ACTION_UP || ev.actionMasked == android.view.MotionEvent.ACTION_CANCEL) { pressSwallow = false; pressActive = false; pressEndAt = SystemClock.uptimeMillis() }
        return true
    }

    internal fun onOpenSpace(page: String) {
        if (!::miniNav.isInitialized || !miniNav.available || !prefs.miniNavToggle || !browserInFront()) return
        val t = current ?: return
        val h = UrlParts.hostOf(page)
        if (h == null || t.topHost != h) return // the press was on another tab's page
        val now = SystemClock.uptimeMillis()
        if (pressMovedFar || (!pressActive && now - pressEndAt > OPEN_SPACE_FRESH_MS)) { Health.log("panel", "open-space-dropped", "moved=$pressMovedFar active=$pressActive late=${now - pressEndAt}"); return } // not the press that was just made
        if (pressActive) { // the finger is still down: the page's touch is over (nothing is clicked or selected when it lifts), and the rest of it is ours
            val cancel = android.view.MotionEvent.obtain(pressDownTime, now, android.view.MotionEvent.ACTION_CANCEL, pressX, pressY, 0)
            window.superDispatchTouchEvent(cancel); cancel.recycle()
            pressSwallow = true
        }
        root.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
        Health.count("panel.openSpace")
        if (!t.isPrivateTab) Health.log("panel", "open-space") // the lab tells a panel from the video menu by this line
        Health.log("panel", "open-space", "x=${pressX.toInt()} y=${pressY.toInt()} finger=$pressActive")
        miniNav.showAt(pressX, pressY)
    }
    private val hotCorner by lazy { app.kestrel.browser.ui.HotCorner(Io.main, touchSlop.toFloat(), hotCornerHost) }

    private lateinit var restoreOverlay: RestoreOverlay // over the page view while a page whose engine process died comes back (last preview instead of white)
    private var restoringTab: Tab? = null
    // ---- the last look (EY-1, research/REVIEW-EXTERNAL-2.md section 3.3): the page as it was left, sharp, in the first frame of a start while the live page loads under it. It rides on the restoring cover
    // ([restoringTab] is set too, so every way the cover goes away also takes the look down).
    private var lookTab: Tab? = null                // the tab whose saved picture covers the page area
    private var lookMeta: LastLookMeta? = null
    private var lookPaintAt = 0L                    // uptime ms of the live page's first paint (0 = not yet)
    private var lookStopped = false                 // the live page's load ended
    @Volatile private var lookCapturing = false
    private var lastLookAt = 0L                     // uptime ms of the last capture
    private var lookScrollAt = 0L
    private var lookScrollArmed = false
    private val lookCheckTick = Runnable { lookCheck("tick") }
    private val lookNoteShow = Runnable { if (lookTab != null) restoreOverlay.setLookNote("Saved view - still loading") }
    private val lookScrollTimer: Runnable = object : Runnable {
        override fun run() {
            val quiet = SystemClock.uptimeMillis() - lookScrollAt
            if (quiet < LastLookRules.SETTLE_MS) { Io.main.postDelayed(this, LastLookRules.SETTLE_MS - quiet); return }
            lookScrollArmed = false
            captureLook(current, "settled", LastLookRules.SETTLED_MIN_GAP_MS.toLong())   // PERF2: a convenience for the next start: rare, never during a video or Battery Saver
        }
    }
    private val restoreTimeout = Runnable { hideRestoring("timeout") }
    private var lastTrim = 0           // the newest onTrimMemory level and when it came: logged with every process death (the evidence for "why did the page reload")
    private var lastTrimAt = 0L
    private lateinit var findBar: FindBar
    private lateinit var suggestions: SuggestionList
    /** The "Download started" banner and the small download window in the top right (owner message 26, AL2). */
    private lateinit var downloadPopup: DownloadPopup
    private lateinit var tabGrid: TabGrid
    private lateinit var fullscreen: FrameLayout
    private var settingsView: SettingsView? = null
    private var listPanel: ListPanel? = null
    /** CLR1 + CLR2: the one Clear browsing data screen (opened from History and from Settings). */
    private var clearPanel: ClearDataPanel? = null
    private val clearFlow: ClearDataFlow by lazy { buildClearFlow() }

    private val tabs = ArrayList<Tab>()
    internal var current: Tab? = null
        private set
    private val video = app.kestrel.browser.web.VideoFlow(this)
    /** ANS55f (owner message 55): Kestrel's own player inside the page, over the page's video box. Made with the page area (onCreate); VideoFlow starts it, the hooks below end it. */
    internal lateinit var inline: app.kestrel.browser.web.InlineHost
    internal fun nativeFilmFailed() = video.nativeFailed()
    /** Review of the inline player (2026-11-16): a film may only start while the app is in front and nothing lies over the page (a late answer after Home or the power button, or a page script's own question, must start nothing). */
    internal fun pageInFront(): Boolean = onScreenNow && tabGrid.visibility != View.VISIBLE && settingsView?.parent == null && downloadsView?.parent == null && diagView?.parent == null && listPanel?.parent == null && clearPanel?.parent == null && lookScreen == null && !sheet.isShowing
    /** The film inside the page began or ended: the neon glow holds still while it plays (the page's own element is paused, so the engine's media session says nothing). */
    internal fun inlineChanged() { updateNeonBusy() }
    /** The tab's address changed WITHOUT a page load (a single-page site's pushState, a #link): a film that lies over the old content ends. */
    internal fun pageAddressChanged(tab: Tab, url: String) { if (::inline.isInitialized) inline.addressChanged(tab, url) }
    /** ANS55f / LP1: a long press on the film inside the page opens the download options of that film, as a long press on the page's own video does. */
    internal fun inlineLongPress(t: Tab, url: String) = video.longPress(t, url, null) { }

    /** For tests (same module): the selected tab. */
    internal val currentTab: Tab? get() = current
    internal val allTabs: List<Tab> get() = tabs
    private var nextTabId = 1L
    private var db: BrowserDb? = null
    private fun shieldsPanel() = ShieldsPanel(this, pal) { host -> onShieldsChanged(host) } // built per use: it takes the colours of the current (regular or private) skin

    private lateinit var geckoView: KestrelGeckoView
    private var fullscreenOn = false
    /** FS1 (owner message 43): the screen follows the tablet (and the rotate button) while a page is full screen; the picture size comes from what the page told about its playing video. */
    private val fsTurner = app.kestrel.browser.web.FullscreenTurner(this, { prefs.fullscreenTurn }, { current?.gecko?.let { Pair(it.pictureW, it.pictureH) } ?: Pair(0, 0) }, { current?.isPrivateTab == true })
    internal fun fullscreenPictureKnown() { fsTurner.pictureKnown() }
    /** ROT1 (owner message 46): while the screen turns under a full-screen page or a playing video the video is paused, the page area is covered with black, and both are let go once the area is still. */
    private var turnCover: View? = null
    private var onScreenNow = false
    private var turnHint: View? = null
    private lateinit var playerView: app.kestrel.browser.web.PlayerControlsView   // VP1: Kestrel's own full-screen controls (view and controller)
    private lateinit var player: app.kestrel.browser.web.PlayerController
    private lateinit var qualitySheet: app.kestrel.browser.web.QualitySheet   // ANS53d.2: the quality list over the full-screen controls (a page's film: a pick hands it to Kestrel's own player)
    private var pageQualityStartMs = 0L
    private var pageQualityRows: List<app.kestrel.browser.web.QualitySheet.Row> = emptyList()
    private var labTurnWaitOff = false // debug builds only (labIntent "turnwait" off): the lab plays the old rule beside the new one
    private val turnSettler = app.kestrel.browser.web.TurnSettler({ current }, { fullscreenOn }, { turnCover }, { onScreenNow },
        { !labTurnWaitOff && fullscreenOn && fullscreenTab?.gecko?.vpOk == true }, { resyncEngineSize() }, { turnHint }, { turnHolding || turnResizeAwaited },
        { shown -> if (::player.isInitialized) { if (shown) player.turnStarted() else player.turnEnded() } }) // ROT2: a page that reports its viewport says when it has a turn's new size

    // ---- ANS52a (owner message 52: after a turn "the Android symbols at the top such as the battery and wifi symbols were stuck in the middle of the screen and the video was cropped to about the same point for several moments"):
    // when the window turns, the system keeps showing the OLD frames (the portrait buffers, 600 px wide, in the 1024 px wide landscape display: the status bar icons stay where the old right edge was, the video is cut at the old
    // width) until the app's window has drawn its first frame at the new size. GeckoView's own size change (SurfaceView surfaceChanged -> a synchronous compositor resize) blocks the UI thread for 0.9 to 2 s on the tablet
    // (Health: 'ui slow 887 ms', 'ui late-beat 2021 ms' right after 'gecko size 1024x523'), and it ran BEFORE that first frame. So for a turn that gets the cover (a full-screen page or a playing video) the engine's view is held
    // at its old size for the first traversal (the cover and the bars are drawn at the new size at once), and gets its new size right after that frame: the blocking part happens behind the black cover, not in front of the screen.
    private var turnHolding = false           // the engine's view is held at its old size
    private var turnResizeAwaited = false     // ... and its new size has not been laid out yet
    private var turnHoldAt = 0L
    private var turnRootW = 0; private var turnRootH = 0
    private var turnFrameWatch: android.view.ViewTreeObserver.OnDrawListener? = null
    private val turnHoldTimeout = Runnable { releaseGeckoHold("no frame came") }
    private val turnAwaitTimeout = Runnable { turnResizeAwaited = false }

    private fun holdGeckoView() {
        if (turnHolding || !::geckoView.isInitialized || !::root.isInitialized) return
        val lp = geckoView.layoutParams as? FrameLayout.LayoutParams ?: return
        val w = geckoView.width; val h = geckoView.height
        if (w <= 0 || h <= 0 || !geckoView.isAttachedToWindow) return
        turnHolding = true; turnResizeAwaited = true; turnHoldAt = SystemClock.uptimeMillis()
        startFrameWatch()
        lp.width = w; lp.height = h; geckoView.layoutParams = lp
        turnRootW = root.width; turnRootH = root.height
        val vto = root.viewTreeObserver
        if (vto.isAlive) {
            val l = object : android.view.ViewTreeObserver.OnDrawListener {
                override fun onDraw() {
                    if (turnFrameWatch !== this) return
                    if (root.width == turnRootW && root.height == turnRootH) return        // a draw at the old size (an animation): not the turn's frame yet
                    turnFrameWatch = null
                    Io.main.post {                                                          // (a listener is never removed inside its own callback)
                        try { root.viewTreeObserver.removeOnDrawListener(this) } catch (e: Throwable) { /* gone with the window */ }
                        try { turnSettler.firstFrame() } catch (e: Throwable) { Health.log("fullscreen", "first-frame-failed", e.toString().take(80)) }
                        releaseGeckoHold("the first frame at the new size was drawn")
                    }
                }
            }
            turnFrameWatch = l
            vto.addOnDrawListener(l)
        }
        Io.main.removeCallbacks(turnHoldTimeout); Io.main.postDelayed(turnHoldTimeout, app.kestrel.core.media.TurnSettle.HOLD_MAX_MS)
        Io.main.removeCallbacks(turnAwaitTimeout); Io.main.postDelayed(turnAwaitTimeout, app.kestrel.core.media.TurnSettle.HOLD_MAX_MS + 1500L)
        Health.log("fullscreen", "turn-hold", "the engine's view stays ${w}x$h for the first frame of the turn (the cover and the bars are drawn at the new size at once)")
    }

    // ---- ANS52 (research/VIDEO_ACCEL_DEVICE.md section C: which phase of the first frames after a turn is slow, and does the window manager's 2 s freeze timeout fire): FrameMetrics of this window, only from the start of a turn
    // for 8 s, from a helper thread; a line for the first draw of the window and for every frame of 100 ms and over (at most 12 lines per turn), and the worst values for Diagnostics.
    private var frameThread: android.os.HandlerThread? = null   // AUD8 F8: started at the first turn of this screen, ended in onDestroy (it used to live as long as the process: one thread per screen that turned)
    private var frameWatchOn = false
    private var frameWatchLogged = 0
    @Volatile private var slowFrames = 0
    @Volatile private var worstFrameMs = 0L
    @Volatile private var worstLayoutMs = 0L
    @Volatile private var worstDrawMs = 0L
    @Volatile private var worstSyncMs = 0L
    @Volatile private var worstDelayMs = 0L
    private val frameListener = android.view.Window.OnFrameMetricsAvailableListener { _, fm, _ ->
        val first = fm.getMetric(android.view.FrameMetrics.FIRST_DRAW_FRAME) == 1L
        val total = fm.getMetric(android.view.FrameMetrics.TOTAL_DURATION) / 1_000_000L
        if (first || total >= 100L) {
            val layout = fm.getMetric(android.view.FrameMetrics.LAYOUT_MEASURE_DURATION) / 1_000_000L
            val draw = fm.getMetric(android.view.FrameMetrics.DRAW_DURATION) / 1_000_000L
            val sync = fm.getMetric(android.view.FrameMetrics.SYNC_DURATION) / 1_000_000L
            val delay = fm.getMetric(android.view.FrameMetrics.UNKNOWN_DELAY_DURATION) / 1_000_000L
            slowFrames++
            if (total > worstFrameMs) worstFrameMs = total
            if (layout > worstLayoutMs) worstLayoutMs = layout
            if (draw > worstDrawMs) worstDrawMs = draw
            if (sync > worstSyncMs) worstSyncMs = sync
            if (delay > worstDelayMs) worstDelayMs = delay
            if (frameWatchLogged < 12) { frameWatchLogged++; Health.log("fullscreen", "turn-frame", "${if (first) "first draw of the window" else "slow frame"}: total $total ms (layout+measure $layout, draw $draw, sync $sync, waited before it $delay)") }
        }
    }
    private val frameWatchStop = Runnable { stopFrameWatch() }
    private fun startFrameWatch() {
        if (!frameWatchOn) {
            try { val ft = frameThread ?: android.os.HandlerThread("kestrel-frames").also { it.start(); frameThread = it }; window.addOnFrameMetricsAvailableListener(frameListener, android.os.Handler(ft.looper)); frameWatchOn = true; frameWatchLogged = 0 } catch (e: Throwable) { Health.log("fullscreen", "frame-watch-failed", e.toString().take(80)); return }
        }
        Io.main.removeCallbacks(frameWatchStop); Io.main.postDelayed(frameWatchStop, 8000L)
    }
    private fun stopFrameWatch() {
        Io.main.removeCallbacks(frameWatchStop)
        if (!frameWatchOn) return
        try { window.removeOnFrameMetricsAvailableListener(frameListener) } catch (e: Throwable) { /* gone with the window */ }
        frameWatchOn = false
    }

    private fun releaseGeckoHold(why: String) {
        Io.main.removeCallbacks(turnHoldTimeout)
        turnFrameWatch?.let { try { root.viewTreeObserver.removeOnDrawListener(it) } catch (e: Throwable) { /* gone with the window */ }; turnFrameWatch = null }
        if (!turnHolding) return
        turnHolding = false
        val lp = geckoView.layoutParams as? FrameLayout.LayoutParams
        if (lp != null) { lp.width = FrameLayout.LayoutParams.MATCH_PARENT; lp.height = FrameLayout.LayoutParams.MATCH_PARENT; geckoView.layoutParams = lp }
        val vto = geckoView.viewTreeObserver
        if (vto.isAlive) vto.addOnGlobalLayoutListener(object : android.view.ViewTreeObserver.OnGlobalLayoutListener {
            override fun onGlobalLayout() { try { geckoView.viewTreeObserver.removeOnGlobalLayoutListener(this) } catch (e: Throwable) { /* gone */ }; turnResizeAwaited = false }
        }) else turnResizeAwaited = false
        Health.log("fullscreen", "turn-hold-released", "$why, ${SystemClock.uptimeMillis() - turnHoldAt} ms after the turn: the engine's view gets its new size now (behind the cover)")
    }
    private var pendingFilePick: ((List<Uri>) -> Unit)? = null
    private var pendingAndroidPerms: PermissionDelegate.Callback? = null
    private var backCallback: Any? = null
    private var suggestSeq = 0
    @Volatile internal var sessionRestored = false // false until restore() ran: saving earlier could replace the saved session with a one-tab placeholder
    private var linkBeforeRestore: String? = null // AUD10 F1: a link that arrived by onNewIntent before restore() ran; restore() replaces every tab, so it is opened there, after the saved tabs

    private val netListener: () -> Unit = { onNetworkChanged() }
    private val updateListener: () -> Unit = { if (::dock.isInitialized) dock.setMenuDot(UpdateManager.pending()); Io.main.post { maybeShowUpdateNotice() } }
    private var updateNoticeShowing = false
    private var updateFromDialog = false
    private val saveRunnable = Runnable { saveSessionNow() }

    // ================================================================== lifecycle

    /** UPD1: this screen handed over to the "Finishing the update" screen in onCreate and finished at once: nothing was built, so onDestroy and the rest have nothing to undo. */
    private var waitedForInstall = false

    private fun startEarlyThreads() {
        Engine.start(this) // background thread: filter snapshot + Public Suffix List (malware list, per-site Shields)
        GeckoEngine.prewarmConfig(this) // LAB5: SnakeYAML (GeckoView's config reader) is loaded off the UI thread while the activity is being built
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // UPD1 (owner 2026-12-11: "Why does the app always close the first time i open it after an update"): opened while Android is still finishing the install of this very build, which ends
        // with Android stopping every process of the app (its own rule), nothing is started (no engine, no lists, no tabs): a small screen waits and says why (update/UpdateWait).
        val waitForInstall = UpdateWait.needed(this)
        // SPD1b (SP5): moved here from GeckoApp.onCreate so a job-only process start does not load them; before super.onCreate so both threads run while the window is built
        if (!waitForInstall) startEarlyThreads()
        super.onCreate(savedInstanceState)
        if (waitForInstall) {
            if (UpdateWait.open(this)) { waitedForInstall = true; finish(); return }
            startEarlyThreads()       // the waiting screen could not be shown: start as always
        }
        if (!picksWiped) { picksWiped = true; val c0 = applicationContext; Io.exec { app.kestrel.core.prompt.PickStore.wipe(picksRoot(c0, false)); app.kestrel.core.prompt.PickStore.wipe(picksRoot(c0, true)) } }
        // RV8: an activity that is recreated while a full screen had forced an orientation must not start with it (the system keeps the request of the old record)
        if (requestedOrientation != android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED) requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        turnSettler.init(resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE) // ROT1: the first turn counts too
        StartTimeline.activityCreated() // EY-2: the start-up timeline (Diagnostics)
        Health.log("start", "heap", "java heap limit ${Runtime.getRuntime().maxMemory() shr 20} MB, memory class ${getSystemService(ActivityManager::class.java)?.memoryClass ?: -1} MB") // (a lab run died of a 16 MB heap limit: the limit is on record now)
        window.setBackgroundDrawableResource(R.color.window_bg) // the cold-start window showed the shield; from here on it is plain black behind every page and panel
        ProcessLife.uiAlive = true; ProcessLife.cancel()
        ProcessLife.browserScreens++                       // AH3 F1: every way past this line ends in onDestroy, which counts down
        KeepReadyService.holdListener = keepReadyHold      // HWA1d-1: a keep-ready hold also holds the page process (holdPagePriority)
        debugTouch = app.kestrel.browser.web.DebugTouch.attach(this)                // DEBUG builds only: the emulator lab plays a finger path through a broadcast (web/DebugTouch)
        prefs = Prefs.get(this)
        coldStartClear()
        Shields.init(this)
        Looks.load(prefs)                                                          // THM1: which look, and where its bars are
        if (!Looks.first) { setTheme(Looks.style(false)); dressed = true }
        palRegular = Pal(this, false)
        palPrivate = Pal(this, true)
        pal = palRegular
        if (dressed) window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(pal.windowBg))
        paintWindow() // no-ops on Android 15+ (edge-to-edge); the bars follow the skin (see applySkin)
        buildUi()
        if (savedInstanceState == null) { // SP1 (owner message 41): the app's own symbol glows for about 0.4 s over the first frame, after the launch window that shows it; it takes no touch and nothing waits for it
            root.addView(app.kestrel.browser.ui.LaunchLogo(this, debugLogoStretch()) { v -> root.removeView(v) }, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        }
        DownloadController.init(this) // restores interrupted downloads (they come back paused) so the list and the menu are right from the start
        UpdateManager.init(this)
        UpdateNotifier.clearInstalled(this)     // UPD1: "installed, tap to open" is answered once the browser is open
        UpdateManager.addListener(updateListener)
        UpdateManager.beforeInstallScreen = { Health.log("update", "task-back", "before the installer screen"); try { moveTaskToBack(true) } catch (e: Exception) { /* the installer screen still opens */ } }   // ND4: nothing of this app stays behind the installer's dialog
        dock.setMenuDot(UpdateManager.pending())
        installBackHandling()
        NetworkMonitor.addListener(netListener)
        db = BrowserDb.get(this)
        // Start the engine right AFTER the first frame (it takes a moment on this CPU; the native UI is already on screen), pre-launch its content process,
        // then attach the ad/tracker blocking extension to the app's filter engine.
        android.view.Choreographer.getInstance().postFrameCallback {
            StartTimeline.mark("frame")
            Io.main.post {
                if (isFinishing || isDestroyed) return@post   // AUD8 A5: a screen closed before its first frame (an instant Back) must not hand the engine and the extension callbacks of a dead screen AFTER onDestroy took them back; the next screen starts the engine itself (ensureSession)
                Health.log("engine", "runtime-create")
                val burst0 = SystemClock.uptimeMillis() // LAB4b: what each call of this start-up burst costs on the UI thread (the lab and the tablet show a block of about 0.9 s at start)
                val od = object : OrientationController.OrientationDelegate { // FS1: screen.orientation.lock() from a full-screen player
                    override fun onOrientationLock(orientation: Int): GeckoResult<AllowOrDeny>? = GeckoResult.fromValue(if (fsTurner.siteLocked(orientation)) AllowOrDeny.ALLOW else AllowOrDeny.DENY)
                    override fun onOrientationUnlock() { fsTurner.siteUnlocked() }
                }
                orientationDelegate = od   // AUD7 P1-1: the runtime lives as long as the process; onDestroy takes this screen's delegate back so a closed screen is not kept alive by it
                GeckoEngine.runtime(this).orientationController.delegate = od
                val burst1 = SystemClock.uptimeMillis()
                GeckoEngine.executorOrNull() // Firefox's network stack for the download manager (created here on the UI thread)
                val burst2 = SystemClock.uptimeMillis()
                GeckoEngine.warmUp(this)
                val burst3 = SystemClock.uptimeMillis()
                val sb = ShieldsBridge({ prefs }, { p, ac -> tabForPage(p, ac) }, { shieldCountChanged(it) }, { video.seen(it) }, { p, ac, u, w, h, d, l, f, played, el -> video.info(p, ac, u, w, h, d, l, f, played, el) }, { p, ac, kind, u -> Io.main.post { onPopupBlocked(p, ac, kind, u) } }, { o, p, w -> Io.main.post { onWarmLink(o, p, w) } }, { url -> pageIsPrivate(url) }, mediaMaybe = { video.maybe(it) }, mediaGone = { p, ac, docs -> video.gone(p, ac, docs) }, pageScrolled = { p, ac, y -> Io.main.post { tabForPage(p, ac)?.let { lookScrolled(it, y, p) } } }, openSpace = { p -> Io.main.post { onOpenSpace(p) } }, videoBar = { m -> onVideoBar(m) }, labBuild = { labBuild }, labProbe = { m -> onLabProbe(m) }, viewport = { m -> Io.main.post { onPageViewport(m) } }, player = { m -> playerMessage(m) }, backPlace = { p, ac -> backPlaceFor(p, ac) }, frontAccount = { current?.account }, backShown = { p, kept, nt, ts, y, c -> Io.main.post { onBackShown(p, kept, nt, ts, y, c) } }, pageCut = { p, what -> Io.main.post { pageCut(p, what) } }, pageSeen = { pageSeen(it) }, adSkips = { m -> val priv = pageIsPrivate(m.optString("p")); Health.log("ads", "report-in", "w=${m.optString("w")} ads=${m.optInt("a")} ${if (priv) "dropped (private or unknown page)" else "kept"}"); if (!priv) Io.main.post { onAdSkips(m) } }, seekTaps = { m -> if (!pageIsPrivate(m.optString("p"))) Io.main.post { onSeekTaps(m) } else Health.count("seekbar.dropped") }, noStore = { p -> if (!pageIsPrivate(p)) Io.main.post { backLab.noStore(p) } }, noStoreRelaxed = { p -> if (!pageIsPrivate(p)) Io.main.post { backLab.noStoreRelaxed(p) } }, leftPending = { p, n -> if (!pageIsPrivate(p)) Io.main.post { backLab.pending(p, n) } }, formSent = { p -> Io.main.post { formSent(p) } }, videoQuality = { m -> if (!pageIsPrivate(m.optString("p"))) Io.main.post { onVideoQuality(m) } }, scrollGaps = { m -> if (prefs.measureScroll && !pageIsPrivate(m.optString("p"))) Io.main.post { onScrollGaps(m) } }, videoPolicy = { app.kestrel.browser.web.VideoFormats.policy(applicationContext, prefs) }, pictureCap = { app.kestrel.browser.web.VideoFormats.cap(applicationContext, prefs) }, handOver = { m -> video.handOver(m) }, nameClues = { m -> video.nameClues(m) }, pageTiming = { m -> onPageTiming(m) }, videoGate = { m -> onVideoSite(m, 'g') }, videoCodec = { m -> onVideoSite(m, 'c') }, videoError = { m -> onVideoSite(m, 'e') }, typingWait = { m -> onTypingWait(m) }, fileCheck = { m -> onFileCheck(m) }, pageLeft = { p, kept, rs, st -> if (!pageIsPrivate(p)) Io.main.post { backLab.pageHide(p, kept, rs, stopped = st == 1, helped = st == 2); Health.count(if (kept) "back.left.kept" else "back.left.refused"); if (st == 1) Health.count("back.left.stopped") } })
                shieldsBridge = sb   // AUD7 P1-1: onDestroy hands the extension's message port back so the closed screen is not kept alive by it
                ShieldsBridge.install(this, sb)
                val burst4 = SystemClock.uptimeMillis()
                Health.log("engine", "burst", "runtime+orientation=${burst1 - burst0}ms executor=${burst2 - burst1}ms warmUp=${burst3 - burst2}ms shields-install=${burst4 - burst3}ms")
                Health.log("engine", "runtime-ready"); StartTimeline.mark("runtime")
                if (ProcessLife.uiVisible) watchScreenReader(true)      // AX1c: a cold start decides the engine's accessibility HERE, after onStart ran, so the screen reader / service watch (onStart) had nothing to watch yet; alpha125 only began at the next onStart
                Io.main.postDelayed({ if (!isFinishing && !isDestroyed) { GeckoEngine.logDrawPrefs(); app.kestrel.browser.diag.A11yState.logLine(applicationContext, prefs.a11yMode) } }, 20_000)   // PERF8c: what the engine really has for the graphics prefs of Safe drawing (one line in the live diagnostics). YL2: and whether its accessibility is off, with the counts of services behind that
                Io.main.postDelayed({ if (!isFinishing && !isDestroyed) setRecentsLook() }, 1500) // AO3: the icon and colour of this app's card in the Recents list. LAB5: no longer inside the first-frame callback (a 192 px bitmap and a binder call, 5-15 ms before the first picture); nobody opens Recents in the first second and a half
            }
        }
        val firstTab = Tab(nextTabId++)
        tabs.add(firstTab)
        show(firstTab)
        val launch = urlFromIntent(intent)
        if (prefs.preconnect && launch != null && savedInstanceState == null) GeckoEngine.warmOrigin(launch)?.let { GeckoEngine.warmAtStart(it) } // the link that launched the app: its handshakes overlap with the engine starting (EX-2 B)
        if (launch == null || savedInstanceState != null) earlyCover(savedInstanceState == null) // (AUD9 K12: a re-creation ignores its old link) closed on a page, now starting without a link: "Opening <host>" from the first frame, not the Home screen for a moment
        if (openDownloadsAsked(intent, savedInstanceState != null)) Io.main.post { showDownloads() }
        handleUpdateIntent(intent)
        Io.fast {
            val text = try { sessionFile().takeIf { it.isFile }?.readText() } catch (e: Exception) { null }
            val session = SessionCodec.decode(text)
            if (prefs.preconnect && launch == null && session != null) { // the page that was in front loads at once: warm its origin while the engine starts (EX-2 B)
                session.tabs.firstOrNull { it.id == session.selectedId && !it.homeOverPage && it.account == null }?.url?.let { u -> GeckoEngine.warmOrigin(u)?.let { GeckoEngine.warmAtStart(it) } } // not when Home was in front: that page does not load
            }
            // each regular tab's saved engine state (Back stack + scroll position) is read here, off the UI thread; it is parsed only when the tab is opened
            val states = HashMap<Long, String>()
            if (session != null && TabStateStore.useEngine(applicationContext, Flavor.engineVersion)) for (r in session.tabs) TabStateStore.read(applicationContext, r.id)?.let { states[r.id] = it }
            val selThumb = if (launch == null && session != null) ThumbStore.load(applicationContext, session.selectedId, session.tabs.firstOrNull { it.id == session.selectedId }?.url ?: "") else null   // (TP1: only when it was taken for the page the tab is on) // the preview that covers the page area while the saved page loads
            Io.ui { if (!isFinishing && !isDestroyed) restore(session, savedInstanceState, launch, states, selThumb) }
        }
        Io.exec { db?.purge(5000, 90); UpdateJob.schedule(applicationContext); app.kestrel.browser.update.ReleaseCheckJob.schedule(applicationContext) } // after the session read: nothing at launch waits for this
        Io.exec { if (!GeckoPrefs.autoTuneActive(applicationContext)) app.kestrel.browser.optimizer.ProcessRestart.clearFallback(applicationContext) }   // AH3 F26: after the owner's own restart the "restarting Kestrel" notification goes; a running Auto-tune keeps its own
    }

    /**
     * AO3 (owner message 29): the card of this app in Android's Recents list shows its icon and colour. Some Recents screens (Android 10 Go on the tablet) do not draw an adaptive icon from the manifest and show the
     * platform's generic robot tile instead; an icon handed over as a plain picture is drawn by every Recents screen. Drawn once from the same adaptive icon the launcher uses.
     */
    @Suppress("DEPRECATION")
    private fun setRecentsLook() {
        try {
            val icon = getDrawable(R.mipmap.ic_launcher) ?: return
            val size = 192
            val bmp = android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.ARGB_8888)
            icon.setBounds(0, 0, size, size); icon.draw(android.graphics.Canvas(bmp))
            setTaskDescription(android.app.ActivityManager.TaskDescription(applicationInfo.loadLabel(packageManager).toString(), bmp, pal.chromeBg or 0xFF000000.toInt()))
        } catch (e: Throwable) { /* a plain card in Recents is harmless */ }
    }

    override fun onStart() {
        super.onStart()
        app.kestrel.browser.diag.AwayLedger.returned()
        KeepReadyService.stop(this)                    // KR1: the app is back in front: the hold that kept the page ready is over
        holdPagePriority(false)                        // HWA1d-1: and the page process's hint with it (the service's end says so too; this one does not wait for it)
        Io.main.removeCallbacks(strayCheck); Io.main.removeCallbacks(awayLook)
        ProcessLife.uiVisible = true; DownloadController.uiVisibilityChanged()
        downloadPopup.attach(); downloadPopup.resumed()
        val appCtx = applicationContext
        Io.fast { NetworkMonitor.start(appCtx) } // binder calls and the first preferences read: not on the UI thread (start and stop share this lane, so they stay in order)
        Neon.foreground(true)
        watchScreenReader(true)
    }

    // YL2 (core PageA11y): this run's engine accessibility is OFF because no screen reader was on at the start. A screen reader switched on NOW cannot read pages before the next start: the person is told once.
    private val screenReaderWatch = android.view.accessibility.AccessibilityManager.TouchExplorationStateChangeListener { on ->
        if (on && app.kestrel.browser.diag.A11yState.runningOff == true) {
            Health.log("engine", "a11y", "a screen reader was switched on while the engine's accessibility is off; it reads pages after the next start")
            toast("A screen reader is on: close Kestrel from the recent-apps list and open it again, so the screen reader can read pages")
        }
    }
    private var screenReaderWatching = false
    // AX1c (research/A11Y_REVIEWS_2026-12-03.md row B5): how often a helper service is switched on or off while the browser is in front (a count in the live diagnostics, never a name). GeckoView follows the same Android state live;
    // with the preference in force since the start a service switched on LATER must not start the page accessibility, and this line is what the owner's A/B reads next to the engine's own word. At most 6 lines per run.
    private var a11yFlips = 0
    private val a11yStateWatch = android.view.accessibility.AccessibilityManager.AccessibilityStateChangeListener { on ->
        if (++a11yFlips <= 6) Health.log("engine", "a11y", "a service switched ${if (on) "on" else "off"} while the browser runs; engine accessibility ${if (app.kestrel.browser.diag.A11yState.runningOff == true) "stays off (the preference was in force at the start)" else "is left to the engine"}")
    }
    private var a11yStateWatching = false
    private fun watchScreenReader(on: Boolean) {
        try {
            val am = getSystemService(android.content.Context.ACCESSIBILITY_SERVICE) as? android.view.accessibility.AccessibilityManager ?: return
            val decided = app.kestrel.browser.diag.A11yState.runningOff       // null until GeckoEngine.runtime decided the start (a cold start decides it AFTER onStart: see the call in the first-frame block)
            if (on && !screenReaderWatching && decided == true) { am.addTouchExplorationStateChangeListener(screenReaderWatch); screenReaderWatching = true }
            else if (!on && screenReaderWatching) { am.removeTouchExplorationStateChangeListener(screenReaderWatch); screenReaderWatching = false }
            if (on && !a11yStateWatching && decided != null) { am.addAccessibilityStateChangeListener(a11yStateWatch); a11yStateWatching = true }
            else if (!on && a11yStateWatching) { am.removeAccessibilityStateChangeListener(a11yStateWatch); a11yStateWatching = false }
        } catch (e: Throwable) { /* only a hint to the person */ }
    }

    override fun onResume() {
        super.onResume()
        onScreenNow = true
        downloadsKeepOnce = false      // CF2-F1: a chooser that only paused the screen must not keep the list for a later, real leave
        if (kbWatching) { Io.main.removeCallbacks(typingTick); Io.main.post(typingTick) }   // one poll, not two: it ends typing mode itself when no field has focus any more
        fsTurner.resumed()
        Health.log("life", "resume"); Health.startWatchdog(); Health.watchFrames(window); app.kestrel.browser.diag.CpuMeter.start(packageName); app.kestrel.browser.diag.ProcMem.start(applicationContext)
        flushStateWanted = false
        warmFrontOrigin()
        app.kestrel.browser.net.WifiBoost.set(this, prefs.labWifiBoost) // Network lab: Wi-Fi kept out of power save while the browser is on screen (EX-7)
        PageProxy.refresh()                                           // pages through the phone: renew the phone's proxy door now (the app was away; the Wi-Fi may have changed)
        val t = current
        if (t != null && !t.isNewTab && t.session == null) attachContent(t) // hibernated while we were in the background: bring it back
        if (t != null && homeShown(t)) restBehindHome(t) else t?.session?.setActive(true)      // LV1: a page behind Home goes on resting
        refreshNtpIfShown()
        // AUD3 (Gemini F3a, F4a): every delayed start-up job is a NAMED runnable so onStop can take it back (a job posted at the front must not run after the app was left). The two network looks (the
        // lists and the app release) start together AutoUpdate.LISTS_DELAY_MS after the app came to the front, once the network monitor has its answer and not while the page in front is still loading
        // (see launchLooks): the release look used to start at 0 ms, with the first page.
        Io.main.removeCallbacks(updateNoticeRunnable); Io.main.postDelayed(updateNoticeRunnable, 2500) // news the background look found while the app was closed
        Io.main.removeCallbacks(selfSwitchRunnable); Io.main.postDelayed(selfSwitchRunnable, 4000)   // DSW1a: a choice a start safety net changed by itself is told once
        app.kestrel.browser.diag.LiveDiag.setExtraFacts(diagFacts)
        if (!app.kestrel.browser.diag.AutoTuneQuiet.active(applicationContext)) app.kestrel.browser.diag.LiveDiag.onFront(diagSnap)  // ATV2h: not while Auto-tune measures; LD1: 2 minutes after the app is in front, IF the switch is on, a token is saved and the schedule allows (<= 4 a day)
        Io.main.removeCallbacks(launchLooksRunnable); launchLooksDeferred = 0; Io.main.postDelayed(launchLooksRunnable, app.kestrel.core.update.AutoUpdate.LISTS_DELAY_MS); Health.count("looks.armed")   // AUD1f: after start-up (the page the owner opened first comes first), then the lists and site fixes look for news (it was 90 s and only when 30 hours old)
        if (!decodersWarmed) { Io.main.removeCallbacks(decodersWarmRunnable); Io.main.postDelayed(decodersWarmRunnable, 20_000) }     // ANS60d: the first film of a run does not pay for the codec list
        if (!artNoted) { Io.main.removeCallbacks(artNoteRunnable); Io.main.postDelayed(artNoteRunnable, 30_000) }  // LAB5: is this install compiled with the baseline profile yet? (one Health line per run)
        Io.main.removeCallbacks(tidyRunnable); Io.main.postDelayed(tidyRunnable, 25_000); Health.count("tidy.armed") // AO4: old update files, stale cache, closed tabs' pictures; due about once a day and after an update
    }

    private var artNoted = false

    /**
     * LAB5: has Android compiled this install with the baseline profile yet? The profile (assets/dexopt/baseline.prof, from the emulator lab's ART profile) is only turned into machine code by Android's idle-and-charging
     * dexopt (or `cmd package compile -f -m speed-profile`); until then every start runs our code in the interpreter. One Health line per run, read from androidx.profileinstaller's own verifier (its worker thread):
     * `start art profile-code=<0 none, 1 compiled with the profile, 2 waiting for the idle dexopt ...> embedded=<the APK has one> compiled=<yes/no>`. The owner's Diagnostics shows it, so a tablet that never compiles is visible.
     */
    private fun noteArtStatus() {
        if (artNoted || isFinishing || isDestroyed) return
        artNoted = true
        Io.exec { try { Health.log("start", "oat", oatSizes()) } catch (e: Throwable) { Health.log("start", "oat", "unknown: ${e.javaClass.simpleName}") } }
        try {
            val fut = androidx.profileinstaller.ProfileVerifier.getCompilationStatusAsync()
            fut.addListener({
                try {
                    val s = fut.get()
                    Health.log("start", "art", "profile-code=${s.profileInstallResultCode} embedded=${s.appApkHasEmbeddedProfile()} compiled=${if (s.isCompiledWithProfile) "yes" else "no"} waiting=${if (s.hasProfileEnqueuedForCompilation()) "yes" else "no"}")
                } catch (e: Throwable) { Health.log("start", "art", "unknown: ${e.javaClass.simpleName}") }
            }, java.util.concurrent.Executor { r -> Io.exec { r.run() } })
        } catch (e: Throwable) { Health.log("start", "art", "unavailable: ${e.javaClass.simpleName}") }
        try { app.kestrel.browser.update.SpeedUp.afterFirstScreen(applicationContext) } catch (e: Throwable) { Health.log("start", "compile", "unavailable: ${e.javaClass.simpleName}") }   // SPF1: a first install by hand (once per install, else it only looks)
    }

    /**
     * LAB7: what Android compiled for this install = the files in oat/<isa>/ next to the base APK (odex = compiled code, vdex = verified dex, art = app image). With the catch-all profile rule the whole app is compiled
     * while it installs: an odex of roughly 4 times the size of the one the lab's own hot methods gave (about 3 MB on the emulator; 12 MB for everything). Diagnostics line `start oat`; "none" = not compiled yet (the idle
     * dexopt will do it) or the folder is not readable.
     */
    private fun oatSizes(): String {
        val oat = java.io.File(java.io.File(applicationInfo.sourceDir).parentFile ?: return "unknown", "oat")
        val parts = ArrayList<String>()
        oat.listFiles()?.sortedBy { it.name }?.forEach { isa -> isa.listFiles()?.sortedBy { it.name }?.forEach { f -> parts.add("${isa.name}/${f.name}=${f.length() / 1024}KB") } }
        return if (parts.isEmpty()) "none" else parts.joinToString(" ")
    }

    private val tidyRunnable = Runnable { runStorageTidy(false); AccountEngine.wipePending(applicationContext) }

    /** AO4: the storage tidy. Off the UI thread; [force] = the Settings button (always runs, and answers with what it did). */
    private fun runStorageTidy(force: Boolean) {
        val c = applicationContext
        val ids: Set<Long>? = if (sessionRestored) tabs.map { it.id }.toSet() else null // an incomplete tab list would make live tabs look closed
        Io.exec {
            val text = app.kestrel.browser.diag.StorageTidy.runIfDue(c, ids, force)
            if (force) Io.main.post { toast(text?.let { "Storage tidy: $it" } ?: "A tidy is already running") }
        }
    }

    @Volatile private var listRefreshRunning = false   // AUD4 (Muse X6): set on the worker thread, read on the main thread
    private var listRefreshTriedAt: Long   // AUD5 (Muse X6): kept in Prefs, so a process death does not forget the 30 minute pause after a failed look
        get() = prefs.lastListTryMs
        set(v) { prefs.lastListTryMs = v }
    private var launchLooksDeferred = 0
    // AUD3: the start-up jobs of onResume as named runnables, so onStop can cancel them (a job posted when the app came to the front must not run once it was left)
    private val updateNoticeRunnable = Runnable { maybeShowUpdateNotice() }
    private val selfSwitchRunnable = Runnable { maybeShowSelfSwitch() }
    private val decodersWarmRunnable = Runnable { if (!decodersWarmed) { decodersWarmed = true; Io.exec { app.kestrel.browser.web.PlayerFactory.warm() } } }
    private val artNoteRunnable = Runnable { if (!artNoted) noteArtStatus() }
    private val launchLooksRunnable = Runnable { launchLooks() }

    /**
     * The two network looks of a launch (AUD1f, AUD3): the lists and site fixes, and the app release (it carries the engine and Mozilla's site fixes). Nothing starts while the app is not in front (the
     * daily jobs cover that) and nothing competes with the first page on the 5 Mbit hotspot: while the page in front is still loading the look waits, 15 s at a time, at most 8 times.
     */
    private fun launchLooks() {
        if (isFinishing || isDestroyed || !ProcessLife.uiVisible) return
        if (app.kestrel.browser.diag.AutoTuneQuiet.active(applicationContext)) { Health.log("update", "looks-wait", "auto-tune measuring"); return }   // ATV2h
        if (current?.loading == true && launchLooksDeferred < 8) { launchLooksDeferred++; Io.main.postDelayed(launchLooksRunnable, 15_000L); return }
        launchLooksDeferred = 0
        Health.count("looks.ran")   // AUD6 (Muse Z2): the denominator of looks.cancelledByLeave
        // one tiny conditional request (an ETag makes "nothing new" free); NO_INTERNET is only a guess (a hotspot can fail Android's connectivity probe and still work): try
        UpdateManager.maybeAutoCheck(this, prefs.autoUpdateCheck, NetworkMonitor.state != NetworkMonitor.State.OFFLINE)
        maybeRefreshLists()
    }

    /**
     * The ad-blocking and site-fix lists are refreshed every day by a scheduled job (Android defers it on a tablet that sleeps most of the day). AUD1f (owner 2026-12-11: updates "automatically in the background when
     * the app launches"): the app also looks itself, [app.kestrel.core.update.AutoUpdate.LISTS_DELAY_MS] after it came to the front, whenever the last good look is older than 3 hours (it was 30 hours) and no
     * look of the last 30 minutes failed. Every list is a conditional request (a 304 when nothing changed), on a lowest-priority thread; a changed list is compiled and swapped in without a restart.
     */
    private fun maybeRefreshLists() {
        if (isFinishing || isDestroyed || listRefreshRunning || prefs.updatePolicy == 2 || !ProcessLife.uiVisible) return   // AUD6 (Muse X6): its own foreground check, not only its caller's
        val now = System.currentTimeMillis()
        if (!app.kestrel.core.update.AutoUpdate.due(prefs.lastUpdateMs, listRefreshTriedAt, now, app.kestrel.core.update.AutoUpdate.LISTS_GAP_MS) || NetworkMonitor.state == NetworkMonitor.State.OFFLINE) return
        listRefreshRunning = true; listRefreshTriedAt = now
        Thread({
            try { val r = FilterUpdater.run(applicationContext, manual = false); Health.log("update", "lists-at-launch", r.message.take(100)) }
            finally { listRefreshRunning = false }
        }, "kestrel-lists").apply { priority = Thread.MIN_PRIORITY; isDaemon = true }.start()
    }

    override fun onPause() {
        super.onPause()
        if (isFinishing) stopAllLoads()
        onScreenNow = false; turnSettler.abandon(); releaseGeckoHold("the app was left"); turnResizeAwaited = false; stopFrameWatch()
        if (::inline.isInitialized) inline.stop("the app was left")      // ANS55f: SND1: no sound when the app is not in front
        Health.log("life", "pause"); fsTurner.paused()
        app.kestrel.browser.diag.LiveDiag.onBack()                          // LD3: no live-diagnostics check is set again while the app is not in front
        captureLook(current, "pause", LastLookRules.LEAVE_MIN_AGE_MS.toLong()) // EY-1: the page as it is left, before anything else (the read-back is a few hundred ms at most)
        Io.main.removeCallbacks(lookScrollTimer); lookScrollArmed = false   // AUD6 (Muse Z1): the leave picture above supersedes a "scrolling settled" one still waiting (disarmed, so the next scroll arms it again)
        app.kestrel.browser.net.WifiBoost.set(this, false)
        pausedAt = SystemClock.uptimeMillis()
        prefs.lastLeftAt = System.currentTimeMillis()   // PERF17b: only a time; the next start decides from it whether the page in front waits for a tap (core LazyStart)
        flushCounters()
        saveSessionNow()
        // EX-18 (research/REVIEW-EXTERNAL-1.md 9 row 8): ask the front tab for its newest history + scroll state now (GeckoView 144+). The answer arrives on onSessionStateChange and is written at once,
        // so the file is current before Android can kill the process while the app is away. Never for a private tab (nothing of it is ever written).
        current?.takeIf { !it.isPrivateTab }?.session?.let { try { it.flushSessionState(); flushStateWanted = true } catch (e: Throwable) { /* an older engine: the periodic state is all there is */ } }
    }

    @Volatile private var flushStateWanted = false

    /** The engine's answer to the flush asked for in [onPause]: write the sessions file now (UI thread). */
    internal fun stateFlushArrived(t: Tab) {
        if (!flushStateWanted || t !== current) return
        flushStateWanted = false
        saveSessionNow()
    }

    override fun onStop() {
        super.onStop()
        Health.log("life", "stop"); Health.stopWatchdog(); Health.unwatchFrames(window); app.kestrel.browser.diag.CpuMeter.stop(); app.kestrel.browser.diag.ProcMem.stop()
        // AUD3 (Gemini F4a, F6a): what onResume scheduled does not run while the app is away, and the blocked-popup icon does not outlive the screen
        if (Io.main.hasCallbacks(launchLooksRunnable)) {   // AUD5 (Muse Y2): how often a visit is shorter than the 20 s wait (evidence: do the looks ever get to run on short visits?)
            Health.count("looks.cancelledByLeave")
            // AUD6 (Muse Z2): ".due" = the list look would really have run (most leaves fall inside the 3 h gap, where nothing was lost); compare with looks.armed / looks.ran (per process run, like every counter)
            if (app.kestrel.core.update.AutoUpdate.due(prefs.lastUpdateMs, listRefreshTriedAt, System.currentTimeMillis(), app.kestrel.core.update.AutoUpdate.LISTS_GAP_MS)) Health.count("looks.cancelledByLeave.due")
        }
        if (Io.main.hasCallbacks(tidyRunnable)) { Health.count("tidy.cancelledByLeave"); val c = applicationContext; Io.exec { if (app.kestrel.browser.diag.StorageTidy.due(c)) Health.count("tidy.cancelledByLeave.due") } }   // AUD6 Z2 (due asks the package manager: off the UI thread)
        for (r in arrayOf(updateNoticeRunnable, selfSwitchRunnable, decodersWarmRunnable, artNoteRunnable, launchLooksRunnable, tidyRunnable, typingTick, suggestLater, askGoogle)) Io.main.removeCallbacks(r)   // typingTick: no keyboard poll while the app is away (onResume starts it again if a field is still being typed in)
        app.kestrel.browser.net.GoogleSuggestClient.cancel()   // AUD10 F3: no suggestion request leaves after the app was left (the next key arms both timers again)
        if (::blockedChip.isInitialized) blockedChip.hide()
        if (drawTrialSteady != null) drawTrialSteadyNow("left after its first picture")      // PERF25
        else endStartMarks("the app was left before the engine drew a page picture (the Home page has none)")      // VF2h: an ordinary leave is not a failed start
        watchScreenReader(false); ScrollBoost.stop()       // YL2: no helper thread while the app is away
        leftAppAt = SystemClock.uptimeMillis(); restWhenLeft() // stops rendering and the page's timers: saves battery and mobile data (LV1: a page that is still loading finishes first)
        silenceStraysSoon() // SND1
        Io.fast { NetworkMonitor.stop() }
        Neon.foreground(false)
        ProcessLife.uiVisible = false; DownloadController.uiVisibilityChanged()
        if (downloadsView?.parent != null) { if (downloadsKeepOnce) downloadsKeepOnce = false else closeDownloads() }      // CF2-F1: the list does not wait for the person when the app is left (opening or sharing a file from it keeps it once)
        app.kestrel.browser.diag.AwayLedger.left()                  // AUD1c: two counter reads now, two at the return: what the app did while it was away
        keepReadyOnLeave()
    }

    // ---- LV1 (owner 2026-12-25: "If I only switch apps, continue loading pages in the background so that when I switch back to kestrel they are loaded"): the page in front rests when the app is left, but one that is
    // still loading (or has just loaded and may still be fetching its contents) stays awake until it is done; core AwayRule says how long. Never the page behind Home, never one that plays something (SND1).
    private var leftAppAt = 0L
    private val awayLook = Runnable { restWhenLeft() }
    private fun restWhenLeft() {
        Io.main.removeCallbacks(awayLook)
        val t = current ?: return
        val s = t.session ?: return
        val g = t.gecko
        if (g.resting) { s.setActive(false); s.setPriorityHint(GeckoSession.PRIORITY_DEFAULT); return }      // behind Home: at rest already; like every page of a browser that is not in front, its process may be taken when memory is short
        if (g.wakeAtLanding && t.loading && !isFinishing) { Io.main.postDelayed(awayLook, AwayRule.LOOK_MS); return }      // the page opened from Home has not come yet: what lies under it goes on resting
        val now = SystemClock.uptimeMillis()
        fun since(at: Long) = if (at == 0L) Long.MAX_VALUE else now - at
        val awake = !isFinishing && !isChangingConfigurations && t.error == null && !homeShown(t) && NativePlayerActivity.live?.get() == null &&      // (Kestrel's own film screen in front is no app switch: the film has the link for itself)
            AwayRule.stayAwake(t.loading, since(g.loadEndedAt), since(g.locatedAt), now - leftAppAt, g.videoPlaying, lastPressAt > maxOf(g.loadEndedAt, g.locatedAt))
        if (awake) {
            s.setActive(true)      // the engine's own view puts the page to rest when its surface goes (pageSurface): said again, or a page that fetches its contents step by step would stand still
            if (!t.isPrivateTab && now - leftAppAt < AwayRule.LOOK_MS) Health.count("away.finishing")
            Io.main.postDelayed(awayLook, AwayRule.LOOK_MS)
            return
        }
        s.setActive(false)
        if (!t.isPrivateTab && now - leftAppAt >= AwayRule.LOOK_MS) Health.log("nav", "away-rest", "after ${(now - leftAppAt) / 1000} s, loading=${t.loading}")
    }

    /**
     * LV1 (owner 2026-12-25: "If I close the kestrel app completely, I want it to stop loading"): Kestrel is closed for good. Closing the pages alone lets what they load run on until the engine has taken them down or the process ends
     * (lab: 1 to 5 seconds, and new files were still asked for), and Android calls onDestroy only when the next screen is quiet: so everything is stopped first, already with onPause when the screen in front is closed.
     */
    private fun stopAllLoads() {
        for (t in tabs) if (!feedsDownload(t)) try { t.session?.stop() } catch (e: Exception) { /* already gone */ }      // (a download that a page hands over ends as it always did)
    }

    /** The engine's view got ([there]) or lost its surface, and has just made the page active or put it to rest by itself: what the app wants is said again. */
    private fun pageSurface(there: Boolean) {
        val t = current ?: return
        if (there) { if (homeShown(t)) restBehindHome(t) }
        else if (!ProcessLife.uiVisible && !isDestroyed) restWhenLeft()
    }

    /**
     * KR1 (research/DIAG_2026-11-27.md 2.3): the engine's content process was killed 7 times in 17 hours, always while the app was away (Android's memory killer takes cached processes first), each return a
     * 25 to 30 second reload. A quiet foreground service keeps the process out of the cached class for the time chosen in Settings > Appearance; [onStart] ends it. Not when the screen is closing for good,
     * on the Home screen with nothing to keep, or while the system itself says memory is short.
     */
    private fun keepReadyOnLeave() {
        try {
            val choice = prefs.keepReady
            if (choice == app.kestrel.core.mem.KeepReady.OFF) return
            val finishing = isFinishing || isChangingConfigurations
            val hasPage = tabs.any { it.session != null && !it.isNewTab && !it.showHome }
            val low = android.app.ActivityManager.MemoryInfo().also { getSystemService(android.app.ActivityManager::class.java)?.getMemoryInfo(it) }.lowMemory
            if (app.kestrel.core.mem.KeepReady.applies(choice, hasPage, low, finishing)) KeepReadyService.startSoon(this, app.kestrel.core.mem.KeepReady.minutes(choice))      // AUD1a: asked for 2.5 s later on Android 10, dropped if the app returns or is swiped away first
            else Health.log("life", "keep-ready-skip", app.kestrel.core.mem.KeepReady.whyNot(choice, hasPage, low, finishing))
        } catch (e: Throwable) { Health.log("life", "keep-ready-refused", "leave " + e.javaClass.simpleName) }       // a hold is a courtesy: nothing in it may break leaving the app
    }

    /**
     * HWA1d-1 (research/HWA1_VERIFICATION_2026-12-11.md; Gemini C2 / Muse C6): Firefox's own rule gives a tab's process the priority `active || priorityHint`. When the app is left the tab in front is made
     * inactive (onStop), so the engine binds the page process with BIND_WAIVE_PRIORITY and it no longer takes this process's importance: the keep-ready foreground service (KR1) protected only this process, and
     * Android's memory killer still took the page (10 of 13 page kills came while the app was away). For exactly as long as a hold runs, the tab in front asks for PRIORITY_HIGH (the engine then binds it
     * BIND_IMPORTANT); when the hold ends or the app returns it goes back to PRIORITY_DEFAULT. In front nothing changes: an active tab is already in the foreground class.
     */
    private var priorityHeld: GeckoSession? = null
    private val keepReadyHold: (Boolean) -> Unit = { on -> holdPagePriority(on) }
    private fun holdPagePriority(on: Boolean) {
        try {
            priorityHeld?.let { it.setPriorityHint(GeckoSession.PRIORITY_DEFAULT); priorityHeld = null }
            if (!on || ProcessLife.uiVisible || isDestroyed) return
            val s = current?.session ?: return
            s.setPriorityHint(GeckoSession.PRIORITY_HIGH); priorityHeld = s
            Health.count("keepready.pageHeld")
        } catch (e: Throwable) { Health.log("life", "keep-ready-page", "refused " + e.javaClass.simpleName) }      // a hint is a courtesy: nothing in it may break leaving or coming back
    }

    private var lastTouchAt = 0L
    /** ANS54e: when the person last ended a tap (a short touch that did not drag) or pressed a key that plays; 0 = not yet. A page's script can fake the gate's question, not a finger (core WebHandOver.pressWindowMs). */
    @Volatile internal var lastPressAt = 0L
    private var decodersWarmed = false                       // ANS60d: Android's codec list was asked once in the idle time (PlayerFactory.warm)
    /** ANS54e: did this touch end inside the page view (not in the toolbar, a sheet or a menu)? */
    private fun tapInPage(ev: android.view.MotionEvent): Boolean {
        if (!::geckoView.isInitialized || !geckoView.isShown) return false
        if (::inline.isInitialized && inline.sheet.isOpen) return false                                         // ANS60c: a tap on the film's quality list is no tap on the page
        if (::inline.isInitialized && inline.active && inline.covers(ev.rawX, ev.rawY)) return false          // a tap on the film's own buttons is no tap on the page: it must not renew the press window
        val loc = IntArray(2); geckoView.getLocationOnScreen(loc)
        return ev.rawX >= loc[0] && ev.rawX <= loc[0] + geckoView.width && ev.rawY >= loc[1] && ev.rawY <= loc[1] + geckoView.height
    }
    private var downX = 0f
    private var downY = 0f
    private var dragged = false
    private val touchSlop by lazy { android.view.ViewConfiguration.get(this).scaledTouchSlop }
    private val touchRelease = Runnable { Neon.touching(false) }

    // ---- ANS57 (owner message 57; research/ANS57_VLC_GESTURES.md): VLC-style gestures for a film that is full screen IN THE PAGE with Kestrel's controls over the engine: long press then drag = the precise seek, a
    // vertical drag on the left = brightness, on the right = volume. A touch is the page's until it BECOMES a gesture (a tap, a double tap and the controls work as before); then the page is told its touch is over
    // (a cancel) and every event of the gesture is ours.
    private var pageGestures: app.kestrel.browser.web.VideoGestures? = null
    private var pageGestureTouch = false          // this touch began on the picture (not on a control or a sheet): it may become a gesture
    private var pageTouchTaken = false            // it did: the page has had its cancel
    private var pageGestureDownTime = 0L
    private var pageGestureX = 0f
    private var pageGestureY = 0f

    private fun pageGesturesOrNull(): app.kestrel.browser.web.VideoGestures? {
        pageGestures?.let { return it }
        if (!::playerView.isInitialized || !::player.isInitialized) return null
        val g = app.kestrel.browser.web.VideoGestures(this, object : app.kestrel.browser.web.VideoGestures.Surface {
            override val viewWidth: Int get() = playerView.width
            override val viewHeight: Int get() = playerView.height
            override fun positionMs(): Long = player.positionMs()
            override fun lengthMs(): Long = player.lengthMs()
            override fun seekBy(deltaMs: Long) { player.gestureSeek(deltaMs) }
            override fun showInfo(text: String?) { playerView.showInfo(text) }
            override fun showLevel(kind: app.kestrel.core.player.GestureMath.Level, fraction: Float) { playerView.showLevel(kind, fraction) }
            override fun note(event: String, text: String) { player.gestureNote(event, text) }
            override fun haptic() { playerView.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS) }
            override fun gestureChanged(active: Boolean) { if (active) { takePageTouch(); player.gestureBegan() } }
        }, holdFirst = false)
        pageGestures = g
        return g
    }

    /** The page is told that its touch is over (it may have begun a long press or a drag of its own). */
    private fun takePageTouch() {
        if (pageTouchTaken) return
        pageTouchTaken = true
        val c = android.view.MotionEvent.obtain(pageGestureDownTime, SystemClock.uptimeMillis(), android.view.MotionEvent.ACTION_CANCEL, pageGestureX, pageGestureY, 0)
        try { super.dispatchTouchEvent(c) } finally { c.recycle() }
    }

    private fun pageFilmGestureTouch(ev: android.view.MotionEvent): Boolean {
        val a = ev.actionMasked
        if (a == android.view.MotionEvent.ACTION_DOWN) {
            pageTouchTaken = false
            pageGestureTouch = fullscreenOn && ::player.isInitialized && player.active && prefs.videoGestures && !player.controlAt(ev.x, ev.y) && !(::qualitySheet.isInitialized && qualitySheet.isOpen)
            if (pageGestureTouch) pageGestureDownTime = ev.downTime
        }
        if (!pageGestureTouch) return false
        val g = pageGesturesOrNull() ?: run { pageGestureTouch = false; return false }
        pageGestureX = ev.x; pageGestureY = ev.y
        val ours = g.onTouch(ev)
        val ends = a == android.view.MotionEvent.ACTION_UP || a == android.view.MotionEvent.ACTION_CANCEL
        if (ours) takePageTouch()
        if (ours || pageTouchTaken) {
            if (ends) {                                                  // the touch ends here: the glows are let go as after any touch (they were held still when the finger went down)
                pageGestureTouch = false
                lastTouchAt = SystemClock.uptimeMillis(); Io.main.removeCallbacks(touchRelease); Io.main.postDelayed(touchRelease, 350L)
            }
            return true
        }
        if (ends) pageGestureTouch = false
        return false
    }

    /**
     * Holds the neon still while a finger is down and for 1.5 s after a drag (a fling): the page's scrolling
     * must never share frames with our glow. [lastTouchAt] also keeps the post-load preview capture (a GPU read-back) away from a scroll in progress.
     */
    override fun dispatchTouchEvent(ev: android.view.MotionEvent): Boolean {
        // AU1 / AY2: a long press that showed the panel has told the page its touch is over: the page must not see the rest of it
        val cornerOurs = hotCorner.observe(ev)
        val pressOurs = pressSwallowing(ev)
        if (cornerOurs || pressOurs) {
            if (ev.actionMasked == android.view.MotionEvent.ACTION_UP || ev.actionMasked == android.view.MotionEvent.ACTION_CANCEL) { // the touch ends here: the glows are let go as after any touch (they were held still when the finger went down)
                lastTouchAt = SystemClock.uptimeMillis()
                Io.main.removeCallbacks(touchRelease); Io.main.postDelayed(touchRelease, 350L)
            }
            return true
        }
        if (pageFilmGestureTouch(ev)) return true                    // ANS57: a long press + drag, or a vertical drag, on a film in the page's own full screen
        when (ev.actionMasked) {
            android.view.MotionEvent.ACTION_DOWN -> {
                turnSettler.touchedScreen() // ROT1: a finger during a turn is the person taking over: nothing is played for them
                pressOnPanel = ::miniNav.isInitialized && miniNav.coversWindowPoint(ev.x, ev.y)
                pressActive = !pressOnPanel; pressX = ev.x; pressY = ev.y; pressDownTime = ev.downTime; pressMovedFar = false
                if (pressOnPanel) pressEndAt = 0L
                Neon.touching(true)
                lastTouchAt = SystemClock.uptimeMillis()
                downX = ev.x; downY = ev.y; dragged = false
                Io.main.removeCallbacks(touchRelease)
            }
            android.view.MotionEvent.ACTION_POINTER_DOWN -> dragged = true // a pinch is a gesture too
            android.view.MotionEvent.ACTION_MOVE -> {
                if (!dragged && (Math.abs(ev.x - downX) > touchSlop || Math.abs(ev.y - downY) > touchSlop)) { dragged = true; scrollStarted() }      // YL2: the clock readings at the start of a scroll, and the experiment (off by default)
                if (!pressMovedFar && (Math.abs(ev.x - pressX) > touchSlop * 3 || Math.abs(ev.y - pressY) > touchSlop * 3)) pressMovedFar = true
            }
            android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> {
                ScrollBoost.fingerUp()      // YL2: the glide after the finger is still covered for a moment
                pressActive = false; if (!pressOnPanel) pressEndAt = SystemClock.uptimeMillis()
                lastTouchAt = SystemClock.uptimeMillis()
                if (ev.actionMasked == android.view.MotionEvent.ACTION_UP && !dragged && ev.eventTime - ev.downTime <= 700L && tapInPage(ev)) lastPressAt = SystemClock.uptimeMillis()   // a tap on the page: Kestrel's player may take a film over now
                if (fullscreenOn) fsTurner.touched() // FS1: the rotate button shows again for a moment
                // ANS53c (owner message 53: "zero delay"): a short tap on the picture of a full-screen film under Kestrel's controls is answered HERE, on the glass, not after the page's script, the extension and the app have talked
                // (a busy page took seconds); the page still gets the touch and its own message for it is matched by the time of the touch and dropped (PlayerController.appTap)
                if (ev.actionMasked == android.view.MotionEvent.ACTION_UP && fullscreenOn && ::player.isInitialized && player.active && !dragged && !pressOnPanel && ev.eventTime - ev.downTime <= 450L && !player.controlAt(downX, downY)) {
                    val ago = SystemClock.uptimeMillis() - ev.eventTime
                    player.appTap((downX * 1000f / window.decorView.width.coerceAtLeast(1)).toInt(), System.currentTimeMillis() - ago, ago)
                }
                // a swipe may leave a fling running (hold the glow still for it); a plain tap leaves nothing behind, so the glow comes back almost at once
                Io.main.removeCallbacks(touchRelease); Io.main.postDelayed(touchRelease, if (dragged) 1500L else 350L)
            }
        }
        return super.dispatchTouchEvent(ev)
    }

    /** YL2 (core perf/ScrollBoost.kt): a finger began to drag. Never breaks a touch; the experiment runs only while its switch is on, and nothing is recorded while a private tab is in front. */
    private fun scrollStarted() {
        try { ScrollBoost.dragStarted(applicationContext, prefs.labBoost, current?.isPrivateTab == true) } catch (e: Throwable) { /* only a helper */ }
    }

    /** FS1: the screen turned (the tablet, the rotate button, a page's lock): the engine is told so `screen.orientation` and a full-screen video's layout follow. The activity handles the change itself (manifest configChanges). */
    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        val cfgAt = SystemClock.uptimeMillis()
        super.onConfigurationChanged(newConfig)
        val landscape = newConfig.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
        if (::inline.isInitialized) inline.stop("the screen turned")      // ANS55f: the box is somewhere else after a turn
        try { turnSettler.configChanged(landscape); if (turnSettler.turning) holdGeckoView() } catch (e: Throwable) { Health.log("fullscreen", "turn-settler-failed", e.toString().take(80)); try { turnSettler.abandon() } catch (x: Throwable) { /* nothing more to do */ } } // ROT1: pause the video and cover the page BEFORE the engine re-lays out (a failure must never leave the cover up)
        GeckoEngine.runtimeOrNull()?.let { try { it.orientationChanged() } catch (e: Throwable) { Health.log("fullscreen", "orientation-notify-failed", e.toString().take(80)) } }
        Health.log("life", "config", "orientation=${if (landscape) "landscape" else "portrait"} fullscreen=$fullscreenOn" + (SystemClock.uptimeMillis() - cfgAt).let { if (it >= 50L) ", the app's own handling took $it ms" else "" })   // ANS51f
        if (fullscreenOn) { Io.main.removeCallbacks(rehideAfterTurn); Io.main.postDelayed(rehideAfterTurn, 150L) } // FSB1: a turn can bring the bars back on some systems
    }

    // AUD7 P1-1: what this screen hands to objects that live as long as the process (taken back in onDestroy)
    private var orientationDelegate: OrientationController.OrientationDelegate? = null
    private var shieldsBridge: ShieldsBridge? = null
    private val diagFacts: () -> Map<String, Long> = { liveDiagExtraFacts() }
    private val diagSnap: app.kestrel.browser.diag.Snapshot = { liveDiagSnapshot() }

    override fun onDestroy() {
        if (waitedForInstall) { super.onDestroy(); return }      // UPD1: nothing was built
        ProcessLife.browserScreens = maxOf(0, ProcessLife.browserScreens - 1)
        try { dateDialog?.dismiss() } catch (e: Exception) { /* its window is gone */ }; dateDialog = null      // AH3 F30
        // AUD7 P1-1: the engine runtime, the shields extension and LiveDiag outlive this screen (they belong to the process); take back what this screen gave them, only if it is still ours
        // (a new screen may already have put its own in place)
        orientationDelegate?.let { od -> try { GeckoEngine.runtimeOrNull()?.orientationController?.let { oc -> if (oc.delegate === od) oc.delegate = null } } catch (e: Throwable) { /* engine gone */ } }
        orientationDelegate = null
        shieldsBridge?.let { ShieldsBridge.detach(it) }; shieldsBridge = null
        app.kestrel.browser.diag.LiveDiag.letGo(diagFacts, diagSnap)
        if (KeepReadyService.holdListener === keepReadyHold) KeepReadyService.holdListener = null      // HWA1d-1: only if it is still this screen's
        app.kestrel.browser.web.DebugTouch.detach(this, debugTouch); debugTouch = null
        if (::inline.isInitialized) inline.stop("closing")
        try { fsTurner.exit() } catch (e: Exception) { /* RV8: leave the orientation as Android had it */ }
        if (::player.isInitialized) player.fullscreen(false)
        Io.main.removeCallbacks(typingTick); turnSettler.abandon(); releaseGeckoHold("closing"); stopFrameWatch(); frameThread?.quitSafely(); frameThread = null; Io.main.removeCallbacks(turnAwaitTimeout); Io.main.removeCallbacks(strayCheck); Io.main.removeCallbacks(awayLook); Io.main.removeCallbacks(restLook); Io.main.removeCallbacks(barsCheck); Io.main.removeCallbacks(rehideAfterTurn); Io.main.removeCallbacks(vpUndo) // alpha49 review: no timer of ours may fire against a dead activity
        if (::downloadPopup.isInitialized) downloadPopup.detach()
        UpdateManager.removeListener(updateListener)
        kbProbe.detach()
        NetworkMonitor.removeListener(netListener)
        Io.main.removeCallbacks(saveRunnable)
        Io.main.removeCallbacks(lookScrollTimer); Io.main.removeCallbacks(lookCheckTick); Io.main.removeCallbacks(lookNoteShow)
        stopAllLoads()
        for (t in tabs) { try { t.session?.close() } catch (e: Exception) { /* already gone */ }; t.session = null; app.kestrel.browser.diag.PageTimes.forget(t) }      // CF2-F2
        try { privateAnchor?.close() } catch (e: Throwable) { /* gone */ }; privateAnchor = null
        UpdateManager.beforeInstallScreen = null
        super.onDestroy()
        Health.log("life", "destroy", "finishing=$isFinishing config=$isChangingConfigurations")      // ANS58/59: tells a swipe-away from the system taking the screen away (Diagnostics)
        // swiped away (finishing): leave after 2 s unless a download is still running. A screen the SYSTEM destroyed (not finishing, not a turn) is not a quit: the person may be on their way back, so the process stays two
        // minutes (the next onCreate cancels the exit); it used to end itself 2 s later and the way back was a cold start (every tab reloaded, session logins gone)
        if (!isChangingConfigurations) {
            if (isFinishing) KeepReadyService.stop(applicationContext, "closed")      // AUD1a: swiped away / closed: a hold still on its way ends itself after it went foreground, one that exists is stopped (never a stop from the system's task removal)
            ProcessLife.uiAlive = false; ProcessLife.uiVisible = false; ProcessLife.maybeExit(if (isFinishing) 2000L else 120_000L)
        }
    }

    /**
     * "Clear browsing data when the app is closed": there is no Quit button any more (the user swipes the app away, and Android may end the process before any callback runs), so the
     * promise is kept at the next COLD start - the first screen of a new process - before anything is restored. Nothing is cleared when only the screen is re-created.
     */
    private fun coldStartClear() {
        if (ProcessLife.coldStartHandled) return
        ProcessLife.coldStartHandled = true
        if (!prefs.clearOnExit) return
        sessionRestored = false
        val appCtx = applicationContext
        File(filesDir, "session.txt").delete()
        TabStateStore.wipe(this)
        Io.exec { try { BrowserDb.get(appCtx).clearHistory() } catch (e: Exception) { /* ignore */ }; ThumbStore.clearAll(appCtx); LastLook.clearAll(appCtx) }
        Io.main.post { try { clearFlow.clearSiteDataKeepingSaved { } } catch (e: Exception) { /* engine not ready: next time */ } } // CLR1: the sites chosen in Clear browsing data stay signed in
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        Health.log("win", "focus", hasFocus.toString())
        if (hasFocus && ::root.isInitialized) kbProbe.attach(root) // the keyboard probe needs the window token: have it ready before the first keystroke
        if (hasFocus && fullscreenOn && prefs.fullscreenBars == 1) { applyImmersive(true); checkBarsSoon() } // FSB1: a system dialog, the volume panel or Recents may have brought the bars back (only when the person chose Hide): take them away again
    }

    /**
     * DM1 (owner: "the download manager pops up on browser restart or other times"): the tap on a download notification starts the app with "open Downloads" in its intent, and Android keeps that intent
     * on the task and plays it AGAIN when it restarts the activity (after a crash, after the process was taken for memory, from Recents). Only the first delivery is a tap: the flag is taken out of the
     * intent once it has been read, and a replay (saved state, or launched from history) is ignored (core ManagerIntent).
     */
    private fun openDownloadsAsked(i: Intent?, restoredState: Boolean): Boolean {
        if (i == null) return false
        val extra = i.getBooleanExtra(Notifier.EXTRA_OPEN_DOWNLOADS, false)
        if (extra) i.removeExtra(Notifier.EXTRA_OPEN_DOWNLOADS)
        val fromHistory = (i.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0
        val open = app.kestrel.core.download.ManagerIntent.shouldOpen(extra, restoredState, fromHistory)
        if (extra) Health.log("downloads", if (open) "open-by-tap" else "open-ignored", "restored=$restoredState history=$fromHistory")   // DM1: a replay after a restart is told, not acted on
        return open
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val link = urlFromIntent(intent)
        if (link != null) dismissOverlays()      // CF2-F1: a link from another app opens its page in plain sight, not behind a Downloads list (or Settings, grid) left open
        if (openDownloadsAsked(intent, false)) showDownloads()
        handleUpdateIntent(intent)
        labIntent(intent)
        link?.let { if (sessionRestored) openInNewTabOrCurrent(it) else { linkBeforeRestore = it; Health.log("tabs", "link-before-restore", "") } } // AUD10 F1: opened by restore() (it would close the tab it was opened in)
    }

    /**
     * SOAK1 / RX4-E1 (the GitHub emulator lab, tools/emu/soak.py): two things a script cannot do through the screen, and only in a DEBUGGABLE build (a release build ignores the extra):
     * `am start -n <package>/app.kestrel.browser.MainActivity --es kestrel_debug dump` writes the Diagnostics text to files/debug-diag.txt (read with `run-as`); `... closetabs` closes every tab (a fresh one opens).
     */
    private fun labIntent(i: Intent?) {
        if ((applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) == 0) return
        val what = i?.getStringExtra("kestrel_debug") ?: return
        i.removeExtra("kestrel_debug")
        when (what) {
            "dump" -> {
                try { GeckoEngine.readBackPrefs { } } catch (e: Throwable) { /* the engine is not up: the line says "not read yet" */ } // what Diagnostics > Engine prefs would show (screen.orientation lock, Safe Browsing ...)
                Io.main.postDelayed({
                    val text = try { Health.report(this, engineFacts(), 400) } catch (e: Throwable) { "dump failed: $e" }
                    Io.exec { try { java.io.File(filesDir, "debug-diag.txt").writeText(text); Health.log("lab", "dump", "${text.length} bytes") } catch (e: Exception) { Health.log("lab", "dump-failed", e.toString().take(80)) } }
                }, 2500L)
            }
            "clearcache" -> Io.main.post { try { GeckoEngine.runtime(this).storageController.clearData(StorageController.ClearFlags.ALL_CACHES); Health.log("lab", "clearcache", "done") } catch (e: Exception) { Health.log("lab", "clearcache-failed", e.toString().take(80)) } } // LAB2: both Shields passes start from a cold cache
            "bars" -> { val arg = i.getStringExtra("kestrel_arg") ?: ""; i.removeExtra("kestrel_arg"); prefs.fullscreenBars = if (arg == "hide") 1 else 0; Health.log("lab", "bars", if (arg == "hide") "hide" else "keep") } // FB1: the lab plays both settings
            "turnwait" -> { val arg = i.getStringExtra("kestrel_arg") ?: ""; i.removeExtra("kestrel_arg"); labTurnWaitOff = arg == "off"; Health.log("lab", "turnwait", if (labTurnWaitOff) "off (the cover lifts when the view is still: alpha51/52 behaviour)" else "on") } // ROT2: the lab plays a turn with and without the wait for the page
            "jscache" -> { val arg = i.getStringExtra("kestrel_arg") ?: ""; i.removeExtra("kestrel_arg"); prefs.labJsCache = arg == "on"; Health.log("lab", "jscache", (if (prefs.labJsCache) "on" else "off") + " from the next start") } // SPD2: the lab measures the real switch
            "nolook" -> { prefs.lastLook = false; Health.log("lab", "nolook", "last look off") } // LAB2: the emulator's software GL makes the picture read-back stall the UI thread for seconds (an ANR on Yahoo in run 43747605584)
            "measure" -> { prefs.measureScroll = true; Health.log("lab", "measure", "on") } // LAB2: the scroll-gap counters on real pages are on for the whole run
            "shields" -> { // LAB2: "<on|off>|host,host,...": Shields down (or back to the default) for these sites, as if the person had turned the site's Shields switch (compatibility A/B)
                val arg = i.getStringExtra("kestrel_arg") ?: ""; i.removeExtra("kestrel_arg")
                val mode = arg.substringBefore('|'); val hosts = arg.substringAfter('|').split(',').map { it.trim() }.filter { it.isNotEmpty() }
                for (h in hosts) Shields.setOverride(h, if (mode == "off") app.kestrel.core.shield.SiteShields(0, 0).with(app.kestrel.core.shield.ShieldFlag.SHIELDS, false) else app.kestrel.core.shield.SiteShields(0, 0))
                Io.main.post { for (t in tabs) { t.shields = Shields.effective(prefs, t.topHost); syncEngineProtection(t) }; Health.log("lab", "shields", "$mode ${hosts.size} sites") }
            }
            "minipanel" -> { val arg = i.getStringExtra("kestrel_arg") ?: ""; i.removeExtra("kestrel_arg"); Io.main.post { miniNav.setOpen(arg != "0", animate = false); Health.log("lab", "minipanel", "open=${miniNav.isOpen}") } }   // MT1 lab: the one-hand panel on / off
            "minitabs" -> { i.removeExtra("kestrel_arg"); Io.main.post { miniNav.toggleTray(); Health.log("lab", "minitabs", "tray=${miniNav.trayOpen} tabs=${tabs.size}") } }   // MT1 lab: the panel's tab tray
            "previews" -> { i.removeExtra("kestrel_arg"); Io.main.post { Health.log("lab", "previews", previewLine()); for (t in tabs) Health.log("lab", "preview", "tab=${t.id} host=${UrlParts.hostOf(t.url) ?: "-"} has=${t.thumb != null} forPage=${if (t.thumbPage.isEmpty()) "-" else t.thumbPage.substringBefore('/')} ok=${t.thumb == null || t.thumbPage == ThumbRule.pageOf(t.url)}") } }   // TP1 lab
            "trayact" -> { val arg = i.getStringExtra("kestrel_arg") ?: ""; i.removeExtra("kestrel_arg"); Io.main.post {          // MT1 lab: "switch:N" / "close:N" / "new" on the open tab tray
                val ok = miniNav.labTrayAct(arg.substringBefore(':'), arg.substringAfter(':', "0").toIntOrNull() ?: 0)
                Health.log("lab", "trayact", "ok=$ok kind=${arg.substringBefore(':')} tabs=${tabs.size} current=${tabs.indexOf(current)} tray=${miniNav.trayOpen} keys=${miniNav.keyboardShowing}") } }
            "copyurl" -> { i.removeExtra("kestrel_arg"); Io.main.post {                                                          // UC1 lab: press the address bar, tap Copy, compare the clipboard with the tab's address
                val t = current
                dock.urlField.requestFocus()
                Io.main.postDelayed({
                    val vis = dock.copyChip.visibility == View.VISIBLE
                    dock.copyChip.performClick()
                    val clip = getSystemService(ClipboardManager::class.java)?.primaryClip?.getItemAt(0)?.text?.toString() ?: ""
                    Health.log("lab", "copyurl", "visible=$vis exact=${clip == (t?.url ?: "-")} chars=${clip.length}")
                    dock.urlField.clearFocus()
                }, 600) } }
            "opengrid" -> { i.removeExtra("kestrel_arg"); Io.main.post { onTabs() } }   // TP1 lab: the tab grid
            "switchtab" -> { val n = (i.getStringExtra("kestrel_arg") ?: "").toIntOrNull() ?: 0; i.removeExtra("kestrel_arg"); Io.main.post { tabs.getOrNull(n)?.let { hideTabGrid(); show(it) } } }   // TP1 lab: the n-th tab to the front
            "closetabs" -> Io.main.post { for (t in tabs.toList()) doCloseTab(t); Health.log("lab", "closetabs", "tabs=${tabs.size}") }
            "answer" -> { // SOAK1: press a button of the question on screen (debug builds only)
                val yes = i.getStringExtra("kestrel_arg") == "yes"; i.removeExtra("kestrel_arg")
                Io.main.post {
                    val d = labDialog
                    if (d != null && d.isShowing) { Health.log("dialog", "answered", if (yes) "yes" else "no"); d.getButton(if (yes) android.content.DialogInterface.BUTTON_POSITIVE else android.content.DialogInterface.BUTTON_NEGATIVE)?.performClick() }
                    else Health.log("dialog", "none-to-answer")
                }
            }
            "exitfs" -> Io.main.post { Health.log("lab", "exitfs", "fullscreenOn=$fullscreenOn"); try { current?.session?.exitFullScreen() } catch (e: Exception) { Health.log("lab", "exitfs-failed", e.toString().take(80)) } }
            "vfmt" -> { val arg = i.getStringExtra("kestrel_arg") ?: ""; i.removeExtra("kestrel_arg"); val p = arg.split(','); prefs.videoCodecs = (p.getOrNull(0)?.toIntOrNull() ?: 0).coerceIn(0, 2); prefs.videoFps30 = p.getOrNull(1) == "1"; DeviceVideo.labLimits = if (p.getOrNull(2) == "tablet") app.kestrel.core.media.VideoLimits.Limits.decode("2048x1088@522000;2048x1088@522000;2048x1088@244800;-") else null; GeckoEngine.applyVideo(applicationContext, prefs); Health.log("lab", "vfmt", app.kestrel.browser.web.VideoFormats.policy(applicationContext, prefs)) } // ANS52g: the lab plays the owner's two settings and (tablet) the chip limits of the real tablet: the emulator has no hardware decoders
            "webmode" -> { val arg = (i.getStringExtra("kestrel_arg") ?: "").toIntOrNull() ?: 0; i.removeExtra("kestrel_arg"); prefs.webVideoMode = arg; Health.log("lab", "webmode", "mode $arg (0 Kestrel's player whenever it can = the default, 1 only in full screen, 2 the page's own player)") }   // ANS54e lab: where web videos play
            "gesturehold" -> { val arg = i.getStringExtra("kestrel_arg") ?: ""; i.removeExtra("kestrel_arg"); prefs.videoGesturesHold = arg == "1"; Health.log("lab", "gesturehold", "gestures inside the page need a long press: ${prefs.videoGesturesHold}") }   // ANS60a lab: the Settings switch
            "privtab" -> { val u = i.getStringExtra("kestrel_arg") ?: ""; i.removeExtra("kestrel_arg"); Io.main.post { val t = newTabInternal(null, privateTab = true); show(t); navigateTo(t, u); Health.log("lab", "privtab", "a private tab opened tab=${t.id}") } }   // ANS58c lab: a private tab on this address
            "normtab" -> { val u = i.getStringExtra("kestrel_arg") ?: ""; i.removeExtra("kestrel_arg"); Io.main.post { val t = newTabInternal(null, privateTab = false); show(t); navigateTo(t, u); Health.log("lab", "normtab", "a normal tab opened tab=${t.id}") } }
            "webinline" -> { val arg = i.getStringExtra("kestrel_arg") ?: ""; i.removeExtra("kestrel_arg"); prefs.webInline = arg != "0"; Health.log("lab", "webinline", "inside the page: ${prefs.webInline}") }   // ANS55f lab: Settings > Play web videos inside the page
            "handreset" -> { i.removeExtra("kestrel_arg"); NativePlayerActivity.lastUrl = ""; NativePlayerActivity.lastPositionMs = 0L; NativePlayerActivity.lastDurationMs = 0L; NativePlayerActivity.lastStoppedAt = 0L; Health.log("lab", "handreset", "Kestrel's player forgets the clip it played to its end (alpha62's loop breaker: a short clip pressed again within 10 minutes goes to the page; the lab replays the same clips scene after scene)") }
            "fsturn" -> { val arg = (i.getStringExtra("kestrel_arg") ?: "").toIntOrNull() ?: 1; i.removeExtra("kestrel_arg"); prefs.fullscreenTurn = arg; Health.log("lab", "fsturn", "mode $arg (0 automatic, 1 follow the tablet = the default, 2 off)") }   // ANS54e.1 lab: the full-screen turn mode
            "freeze" -> { val ms = ((i.getStringExtra("kestrel_arg") ?: "").toLongOrNull() ?: 6000L).coerceIn(500L, 30000L); i.removeExtra("kestrel_arg"); Health.log("lab", "freeze", "the screen thread will sleep $ms ms on purpose, once the activity is back in front (CR1f: the Last run note must say a freeze, not a crash)"); Io.main.post { try { Thread.sleep(ms) } catch (e: InterruptedException) { /* done */ } } }   // lab only; posted, so the pause / onNewIntent / resume of the `am start` that carries the command are over and the watchdog (which runs only in front) is awake
            "vpress" -> { val arg = i.getStringExtra("kestrel_arg") ?: ""; i.removeExtra("kestrel_arg"); prefs.videoPressToPlay = arg != "0"; GeckoEngine.applyVideo(applicationContext, prefs); Health.log("lab", "vpress", if (prefs.videoPressToPlay) "on: videos start only when pressed" else "off") } // ANS53: the lab plays both settings (the lab turns the rule off for every suite but its own)
            "vcap" -> { val arg = i.getStringExtra("kestrel_arg") ?: ""; i.removeExtra("kestrel_arg"); prefs.videoCap = arg.toIntOrNull() ?: 0; Health.log("lab", "vcap", "mode ${prefs.videoCap} -> ${app.kestrel.browser.web.VideoFormats.cap(applicationContext, prefs)} px") } // ANS52h: the lab plays the picture size cap setting (0 Automatic, 1 off, 2 480p, 3 720p, 4 1080p)
            "nativeplay" -> Io.main.post { current?.let { video.labPlayBest(it) } } // ANS52i: the best row of the sheet in Kestrel's own player
            "pagequality" -> Io.main.post { if (::player.isInitialized) player.pressQuality() }   // ANS53d.2 lab: the Quality button of the full-screen controls
            "pagepick" -> { val n = (i.getStringExtra("kestrel_arg") ?: "").toIntOrNull() ?: 0; i.removeExtra("kestrel_arg"); Io.main.post { pageQualityRows.getOrNull(n)?.let { pagePicked(it) } } }   // ANS53d.2 lab: row n of the open quality list
            "nativeurl" -> { val u = i.getStringExtra("kestrel_arg") ?: ""; val pk = app.kestrel.core.media.QualityLabel.decode(i.getStringExtra("kestrel_pick")); i.removeExtra("kestrel_arg"); i.removeExtra("kestrel_pick"); if (u.startsWith("http://127.0.0.1") || u.startsWith("http://10.0.2.2")) Io.main.post { NativePlayerActivity.launch(this, u, emptyList(), 0L, 720, false, 0, 0, pk) } } // ANS52i lab: an address of the lab server
            "videocopy" -> { val plain = i.getStringExtra("kestrel_arg") == "plain"; i.removeExtra("kestrel_arg"); Io.main.post { current?.let { video.labCopyBest(it, plain) } } }   // DLK1 lab
            "typed" -> { val u = i.getStringExtra("kestrel_arg") ?: ""; i.removeExtra("kestrel_arg"); if (u.startsWith("http://10.0.2.2")) Io.main.post { val t = newTabInternal(null, false); show(t); navigate(t, u) } }   // DLK1 lab: an address of the lab server, as if typed in a new tab
            "videodl" -> Io.main.post { current?.let { video.labDownloadBest(it) } } // SOAK1: "find the video" and one tap on the first row of the Save video sheet
            "apkcheck" -> { // RX4-X1: what the Downloads list would do with this file (a file in the app's own folder: a copy of an installer, a disguised copy, a plain video)
                val name = (i.getStringExtra("kestrel_arg") ?: "").substringAfterLast('/'); i.removeExtra("kestrel_arg")
                Io.exec {
                    val f = java.io.File(filesDir, name)
                    val manifest = ApkInspect.hasManifest(f.path)
                    val info = if (manifest) try { ApkInspect.inspectPath(applicationContext, f.path) } catch (e: Throwable) { null } else null
                    val verdict = info?.let { app.kestrel.core.download.ApkIdentity.verdict(it.pkg, packageName, false) }
                    Health.log("download", "apk-verdict", "file=$name nameCanLie=${app.kestrel.core.download.ApkIdentity.extensionCanLie(name)} manifest=$manifest pkg=${info?.pkg} verdict=$verdict permissions=${info?.permissions?.size}")
                }
            }
        }
    }

    /** A tap on the update notification: open the Updates sheet; "Install" also starts the install (Android then asks for its one confirmation). */
    private fun handleUpdateIntent(i: Intent?) {
        if (i?.getBooleanExtra(UpdateNotifier.EXTRA_OPEN_UPDATES, false) != true) return
        i.removeExtra(UpdateNotifier.EXTRA_OPEN_UPDATES)
        val install = i.getBooleanExtra(UpdateNotifier.EXTRA_INSTALL_UPDATE, false)
        i.removeExtra(UpdateNotifier.EXTRA_INSTALL_UPDATE)
        Io.main.post {
            dismissOverlays() // a full-screen panel (Settings, Downloads...) would otherwise hide the sheet that opens next
            showUpdates()
            if (install && UpdateManager.state.phase == UpdateManager.Phase.READY) UpdateManager.install(this)
        }
    }

    /** Close every full-screen panel and the tab grid (not the page), so whatever opens next is on top and in plain sight. */
    private fun dismissOverlays() {
        if (sheet.isShowing) sheet.dismiss()
        if (downloadsView?.parent != null) closeDownloads()
        if (diagView?.parent != null) closeDiagnostics()
        if (settingsView?.parent != null) closeSettings()
        if (clearPanel?.parent != null) closeClearData()
        if (listPanel?.parent != null) closeList()
        if (tabGrid.visibility == View.VISIBLE) hideTabGrid()
        closeLooks(false)
    }

    @Suppress("DEPRECATION")
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (waitedForInstall) return      // UPD1: nothing was built
        lastTrim = level; lastTrimAt = SystemClock.elapsedRealtime()
        Health.log("mem", "trim", "level=$level ${memFacts()}"); Health.count("mem.trim"); Health.count("mem.trim.$level")
        // 10/15 = RUNNING_LOW/CRITICAL (we are visible); 20 = UI_HIDDEN (the user left: a quick app switch is not a memory fact); 40+ = background; 60+ = we are a prime kill candidate.
        // LiveBudget.afterTrim decides how many tabs stay live from the level AND the memory the kernel reports as available (it used to close every other tab at any level >= 10).
        if (level >= 15) BackPictures.clear() // the system wants memory: the pictures are the first thing to give back
        if (level >= 10) enforceLiveLimit(LiveBudget.afterTrim(level, Health.memAvailableMb(), liveBudget())) // a popup's opener must survive (window.opener): enforceLiveLimit skips those
        if (level >= ComponentCallbacks2.TRIM_MEMORY_MODERATE && !window.decorView.hasWindowFocus()) current?.let { if (!feedsDownload(it) && LiveBudget.mayHibernateInBackground(it.isPrivateTab, if (pausedAt == 0L) 0L else SystemClock.uptimeMillis() - pausedAt, level)) hibernate(it) }   // ANS58c / ANS59: a private tab in front never sleeps, a regular one only after a long absence at the worst trim
    }

    // ================================================================== UI construction

    private fun buildUi() {
        root = FrameLayout(this)
        root.setBackgroundColor(pal.windowBg)
        root.defaultFocusHighlightEnabled = false // clearUrlFocus() parks the focus on this view: without this the framework tints the WHOLE screen with its focus highlight
        Neon.mode = Looks.neon(prefs)
        column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; clipChildren = false } // the neon halo rises from the progress line into the page area
        dock = BottomDock(this, pal, this)
        progress = NeonBar(this, pal.accent, pal.accentHi)
        if (!Looks.theme.glow) progress.setColors(pal.accent, pal.accentHi, pal.divider)
        Neon.pulse(progress.halo, 0.3f, 1f, 3400L)
        content = FrameLayout(this)
        geckoView = KestrelGeckoView(this).apply { setAutofillEnabled(false); privateTab = { current?.isPrivateTab == true } } // no logins are stored; GeckoView's autofill hooks only add window-focus churn (research/FREEZE.md 4.7)
        // ONE GeckoView, attached once and never removed: detaching it pauses/resumes the compositor through synchronous IPC while the keyboard resizes the window,
        // which is the race family behind "the screen stops updating while typing". Tabs swap with setSession; the Home screen and error screens are opaque overlays above it.
        content.addView(geckoView, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        restoreOverlay = RestoreOverlay(this, pal)
        content.addView(restoreOverlay, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)) // above the page, below Home / error screens
        curtain = View(this).apply { setBackgroundColor(pal.windowBg); visibility = View.GONE; importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO }
        content.addView(curtain, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)) // PV1: above the page view, below the restore overlay, Home and the error screens
        pullChip = PullChip(this, pal)
        content.addView(pullChip, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.CENTER_HORIZONTAL))
        inline = app.kestrel.browser.web.InlineHost(this, geckoView)   // ANS55f: above the page, below Home / error screens, the mini panel and every sheet (so they cover it)
        content.addView(inline.view, FrameLayout.LayoutParams(1, 1, Gravity.TOP or Gravity.LEFT))
        content.addView(inline.sheet, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))   // ANS60c: the quality list of the film inside the page, over it
        geckoView.pull = pullListener
        geckoView.pullEnabled = {
            val t = current
            prefs.pullRefresh && t != null && !t.isNewTab && !t.showHome && t.error == null && t.session != null && !fullscreenOn && tabGrid.visibility != View.VISIBLE &&
                !sheet.isShowing && restoreOverlay.visibility != View.VISIBLE
        }
        // The navigation bar is at the BOTTOM (owner request): page on top, a 2 dp load-progress line, then the dock.
        column.addView(content, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        column.addView(progress, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(2)))
        column.addView(dock, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        root.addView(column, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))

        home = HomeView(this, pal, "KESTREL", this)
        home.pins.host = pinHost
        home.onContinue = { continueLazy() }   // PERF17b
        dock.urlField.addTextChangedListener(typingWatcher); home.field.addTextChangedListener(typingWatcher)   // PERF3c: how long a typed character waits for its frame
        errorView = ErrorView(this, pal, errorListener); errorPal = pal
        content.addView(home, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        content.addView(errorView, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        home.visibility = View.GONE
        errorView.visibility = View.GONE
        // above Home and the error screens (so they show there too), below the find bar, sheets and every full screen
        blockedChip = app.kestrel.browser.ui.BlockedChip(this)
        app.kestrel.browser.diag.DebugProps.get(this, "debug.kestrel.chipms")?.toLongOrNull()?.let { blockedChip.lifetimeMs = it.coerceIn(200L, 60_000L) } // emulator rig only: a release build always gets null
        content.addView(blockedChip, FrameLayout.LayoutParams(dp(app.kestrel.browser.ui.BlockedChip.TOUCH_DP), dp(app.kestrel.browser.ui.BlockedChip.TOUCH_DP), Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { bottomMargin = dp(6) })
        miniNav = app.kestrel.browser.ui.MiniNav(this, pal, miniNavListener)
        content.addView(miniNav, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)) // the whole page area, not clickable itself: the panel places itself in it (AV1)
        miniNav.available = prefs.miniNavToggle
        miniNav.setGlideEnabled(prefs.glideTyping)
        miniNav.setOpen(prefs.miniNavOpen, animate = false, notify = false)
        val rotateButton = app.kestrel.browser.web.FullscreenTurner.RotateButton(this) // FS1: shows for a moment after a touch while a page is full screen
        content.addView(rotateButton, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.START or Gravity.CENTER_VERTICAL).apply { leftMargin = dp(12) })
        fsTurner.attachButton(rotateButton)
        // VP1 (owner message 49): Kestrel's own controls for a full-screen video: one view over the engine's, drawn only while a film is full screen (the page script reports it)
        playerView = app.kestrel.browser.web.PlayerControlsView(this).apply { visibility = View.GONE }
        content.addView(playerView, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        qualitySheet = app.kestrel.browser.web.QualitySheet(this).apply {
            listener = object : app.kestrel.browser.web.QualitySheet.Listener {
                override fun onPick(row: app.kestrel.browser.web.QualitySheet.Row) { pagePicked(row) }
                override fun onDismiss() { if (::player.isInitialized) player.pinControls(false) }
            }
        }
        content.addView(qualitySheet, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)) // ANS53d.2: over the controls, under the turn cover
        player = app.kestrel.browser.web.PlayerController(playerView,
            { exitFullscreenFromControls() },
            { shown -> fsTurner.controlledShow(shown) },
            { player.hasPageLevels() || fullscreenTab?.let { video.pageFilm(it) } != null },   // QL1: the page's own quality list first, else the pictures the app knows from a playlist
            { timeS, lengthS -> openPageQuality(timeS, lengthS) },
            { qualitySheet.isOpen })
        fsTurner.ownedByPlayer = { player.active }
        player.onLook = { page, frames, dropped, seconds, w, h -> filmLook(page, frames, dropped, seconds, w, h) }
        player.onFirstReport = { t, d -> fullscreenTab?.let { ft -> if (ft === current && ft.url.isNotEmpty()) video.handOverFullscreen(ft, t, d) } }   // ANS54e: a film that went full screen in the page and was not handed over before moves to Kestrel's own player now
        val cover = FrameLayout(this).apply { setBackgroundColor(0xFF000000.toInt()); visibility = View.GONE; alpha = 0f; isClickable = true; importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO } // ROT1: topmost in the page area; it takes the touch (review of alpha53: the tap that ends a long wait must not reach the page nobody can see)
        // ROT2: a small ring after about a second, so a black screen that waits for the engine does not look frozen
        val ring = android.widget.ProgressBar(this).apply { isIndeterminate = true; visibility = View.GONE; indeterminateTintList = android.content.res.ColorStateList.valueOf(0xFF9A9A9A.toInt()) }
        cover.addView(ring, FrameLayout.LayoutParams(dp(34), dp(34), Gravity.CENTER))
        turnCover = cover; turnHint = ring
        content.addView(cover, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        geckoView.sizeListener = { turnSettler.sizeChanged() }
        geckoView.surfaceListener = { there -> pageSurface(there) }      // LV1
        findBar = makeFindBar(pal)
        root.addView(findBar, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, dp(52))) // find stays at the TOP: the keyboard never covers it
        suggestions = SuggestionList(this, pal, reverse = Looks.layout.address == Edge.BOTTOM) { value -> hideSuggestions(); clearUrlFocus(); current?.let { navigate(it, value) } }.apply { visibility = View.GONE }
        root.addView(suggestions, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM))
        // above the page, below the tab grid, sheets and every full screen: a download that starts shows a banner at the top and a small window of all downloads in the top right
        downloadPopup = makeDownloadPopup()
        root.addView(downloadPopup.view, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        tabGrid = TabGrid(this, pal, { it.isPrivateTab }, object : TabGrid.Listener {
            override fun select(tab: Tab) { hideTabGrid(); show(tab) }
            override fun close(tab: Tab) {
                doCloseTab(tab)
                tabGrid.rebind(frontTabs(), current)
            }
            override fun newTab(privateTab: Boolean) { hideTabGrid(); newTabAndShow(privateTab) }
            override fun closeAll(privateTab: Boolean) {
                val n = frontTabs().count { it.isPrivateTab == privateTab }
                askYesNo(if (privateTab) "Close all private tabs?" else "Close all tabs?", "$n ${if (n == 1) "tab" else "tabs"} will be closed.", "Close", "Cancel") { yes ->
                    if (yes) { for (t in tabs.filter { it.isPrivateTab == privateTab }.sortedBy { it === current }) doCloseTab(t); tabGrid.rebind(frontTabs(), current) }   // the tab in front last: closing it earlier would wake (show) a hibernated tab that is closed a moment later
                }
            }
            override fun dismiss() { hideTabGrid() }
            override fun paneChanged(privateTab: Boolean) { applyPrivacyFlags() }
        }).apply { visibility = View.GONE }
        root.addView(tabGrid, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        sheet = SheetHost(this, pal)
        root.addView(sheet, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        // Downloads / Settings / History / Diagnostics cover every glow: the neon makes no frames while one of them is open (the glows are alpha-stepped at 10 Hz, each step redraws the window)
        root.setOnHierarchyChangeListener(object : ViewGroup.OnHierarchyChangeListener {
            override fun onChildViewAdded(parent: View?, child: View?) { updateNeonCover() }
            override fun onChildViewRemoved(parent: View?, child: View?) { updateNeonCover() }
        })
        fullscreen = FrameLayout(this).apply { setBackgroundColor(0xFF000000.toInt()); visibility = View.GONE; isClickable = true }
        root.addView(fullscreen, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        bars = Bars(root, column, content, progress, dock)       // THM1: the bars where the layout wants them; the first look with nothing moved stays exactly as it was built above
        if (!Looks.untouched) bars.place()
        bars.keepClear(findBar); bars.keepClear(downloadPopup.view)
        setContentView(root)

        // Edge-to-edge safe: Android 15+ draws behind the system bars for targetSdk 35+; Android 10 reports the real insets here.
        // FSB1 (owner message 46, with screenshots): the padding ALWAYS follows the real insets, also while a page is full screen. A system that hides its bars reports zero, so the picture is full-bleed; the
        // owner's tablet KEEPS both bars in full screen, reports their size, and the page is laid out above the navigation bar, so a player's controls are never under it. (alpha48 zeroed the padding while a page
        // was full screen and, on Android 10, also asked for the LAYOUT_* flags: right only where the bars really go away; there the controls sat under the visible navigation bar.)
        root.setOnApplyWindowInsetsListener { v, insets ->
            if (Build.VERSION.SDK_INT >= 30) {
                val bars = insets.getInsets(WindowInsets.Type.systemBars())
                val i = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout() or (if (urlTyping) 0 else WindowInsets.Type.ime()))
                v.setPadding(i.left, i.top, i.right, i.bottom)
                barsSeen(bars.left, bars.top, bars.right, bars.bottom)
                WindowInsets.CONSUMED
            } else {
                @Suppress("DEPRECATION") v.setPadding(insets.systemWindowInsetLeft, insets.systemWindowInsetTop, insets.systemWindowInsetRight, insets.systemWindowInsetBottom)
                @Suppress("DEPRECATION") barsSeen(insets.systemWindowInsetLeft, insets.systemWindowInsetTop, insets.systemWindowInsetRight, insets.systemWindowInsetBottom)
                @Suppress("DEPRECATION") insets.consumeSystemWindowInsets()
            }
        }
    }

    // ================================================================== tabs

    /** The saved session is a few KB: read it here (no thread hop) to know which page the app was on. The tab's preview joins the cover when the restore runs a moment later. */
    private fun earlyCover(freshStart: Boolean) {
        val sel = try {
            sessionFile().takeIf { it.isFile && it.length() < 262_144 }?.readText()?.let { SessionCodec.decode(it) }?.let { s -> s.tabs.firstOrNull { it.id == s.selectedId } ?: s.tabs.lastOrNull() }
        } catch (e: Exception) { null } ?: return
        if (sel.homeOverPage) { Health.log("tabs", "early-cover-skipped", "left on Home"); return } // AQ1: the Home screen is the page that was in front: no picture of the site, no "Opening ..."
        if (!sel.url.startsWith("http")) return
        if (LazyStart.applies(prefs.lazyStart, LazyStart.awayMs(prefs.lastLeftAt, System.currentTimeMillis()), sel.url, false, freshStart, sel.homeOverPage)) { Health.log("tabs", "early-cover-skipped", "lazy start"); return } // PERF17b: the page waits on Home: no picture of it, no "Opening ..."
        Health.log("tabs", "early-cover", UrlParts.hostOf(sel.url) ?: "")
        // EY-1: the page as it was left, sharp, in this very first frame (the read and decode are about 20 ms on this CPU; the start-up timeline's "look" mark says so)
        val look = savedLook(sel.id, sel.url, sel.desktopSite)
        if (look != null) {
            val fallback = "Opening " + (UrlParts.hostOf(sel.url) ?: "page")
            restoreOverlay.showLook(look.bitmap, fallback, onDrawn = { StartTimeline.mark("look"); Health.log("tabs", "look-drawn", "tab=${sel.id} start") })
            lookTab = null; lookMeta = look.meta; lookPending = sel.id; lookPaintAt = 0L; lookStopped = false
            Health.count("look.start"); Health.log("tabs", "look-shown", "tab=${sel.id} ${look.meta.w}x${look.meta.h} y=${look.meta.scrollY}")
            Io.main.removeCallbacks(restoreTimeout); Io.main.postDelayed(restoreTimeout, LastLookRules.CAP_MS.toLong()); Io.main.removeCallbacks(lookNoteShow); Io.main.postDelayed(lookNoteShow, LastLookRules.NOTE_AFTER_MS.toLong())
            return
        }
        restoreOverlay.show(null, "Opening " + (UrlParts.hostOf(sel.url) ?: "page"))
        Io.main.removeCallbacks(restoreTimeout); Io.main.postDelayed(restoreTimeout, 25_000) // never stays for ever, whatever happens to the restore
    }

    /** EY-1: the saved picture for tab [id] when it may be shown for [url] now (same page, engine, appearance, desktop-site choice); null otherwise. Reads and decodes on the calling thread. */
    private fun savedLook(id: Long, url: String, desktop: Boolean, quiet: Boolean = false): LastLook.Look? {
        // EM1k: every "no picture" says WHY (counter look.none.<why> and a `tabs look-none` line; the owner's tablet reported only the plain "Opening <host>" cover, with nothing to tell the cause)
        fun none(why: String): LastLook.Look? { if (!quiet) { Health.count("look.none.$why"); Health.log("tabs", "look-none", "tab=$id why=$why") }; return null }
        if (!prefs.lastLook) return none("off")
        if (!LastLookRules.worthKeeping(url)) return none("not-a-page")
        val appCtx = applicationContext
        val meta = LastLook.meta(appCtx, id) ?: return none("no-file")
        val why = LastLookRules.whyNot(meta, url, Flavor.engineVersion, LastLook.appearance(appCtx, prefs.webDark), prefs.webDark == 1, desktop)
        if (why != null) return none(why)
        return LastLook.load(appCtx, id, meta) ?: none("unreadable")
    }

    /** The tab id the early cover's look belongs to until [restore] has made the tab (then it becomes [lookTab]). */
    private var lookPending = 0L

    /** PERF17b: the tap on "Continue: <page>" on the Home screen of a tab that waited after a long break: the page loads now, like Back from Home does. */
    internal fun continueLazy() {
        val t = current ?: return
        if (!t.lazyStart) return
        t.lazyStart = false; t.showHome = false
        Health.count("lazy.wake"); Health.log("tabs", "lazy-wake", "tab=${t.id}")
        attachContent(t); updateUi(); scheduleSave()
    }

    private fun restore(session: Session?, saved: Bundle?, launchIntent: String?, states: Map<Long, String> = emptyMap(), selThumb: android.graphics.Bitmap? = null) {
        sessionRestored = true // from now on saving cannot clobber the saved session
        AccountEngine.started(applicationContext)                                      // ACC1
        // AUD9 (K12): Android re-creates the activity with the intent that FIRST started it (after it ended the process, or a configuration change): with a saved state and saved tabs that
        // link was already opened last time, so it is not opened again over the tabs (the same rule as openDownloadsAsked). A link tapped while the app was gone has no saved state.
        val first = if (saved != null && session != null && session.tabs.isNotEmpty()) null else launchIntent
        val early = linkBeforeRestore; linkBeforeRestore = null // AUD10 F1: tapped in another app while the saved tabs were still being read
        val launch = first ?: early
        if (session != null && session.tabs.isNotEmpty()) {
            // Replace the placeholder tab. Nothing is loaded here except the selected tab (lazy: no network at startup).
            for (t in tabs.toList()) { try { t.session?.close() } catch (e: Exception) { /* ignore */ }; t.session = null }
            tabs.clear()
            current = null // the placeholder tab is gone and nothing "comes back" from it: show() would otherwise clear the Home flag of the tab that was left on Home (AQ1)
            for (r in session.tabs) {
                if (r.account != null && !Accounts.known(this, r.account!!, siteOf(r.url))) continue            // ACC1: a page of an account that was removed: its login is gone, and the ordinary login must not open it instead
                val t = Tab(r.id)
                t.url = if (r.url == "about:blank") "" else r.url
                t.account = if (t.url.isEmpty()) null else r.account                         // (an empty tab is a new tab: the ordinary login)
                t.group = r.group; t.behind = r.behind
                t.title = r.title
                t.parentId = r.parentId
                t.desktop = r.desktopSite
                t.lastActive = r.lastActiveMillis
                t.showHome = r.homeOverPage && t.url.isNotEmpty() // AQ1: the app was left on the Home screen: it comes back to Home, the page stays this tab's address and loads when Back is pressed
                if (t.url.isNotEmpty()) t.pendingLoad = t.url
                states[r.id]?.let { t.gecko.stateJson = it; t.gecko.stateWrittenUrl = t.url }
                tabs.add(t)
                nextTabId = maxOf(nextTabId, r.id + 1)
            }
            if (tabs.isEmpty()) tabs.add(Tab(nextTabId++))
            AccountPages.repair(tabs, session.selectedId)
            val sel = tabs.firstOrNull { it.id == session.selectedId } ?: AccountPages.frontOf(tabs, tabs.last())
            // Started by a link from another app: the link's page is what the owner wants NOW. Loading the saved page as well would compete with it for the slow link and the one content process
            // (the saved tab stays in the grid and loads when it is opened). The placeholder tab is gone, so nothing may still point at it.
            // PERF17b (owner 2026-11-24, research/LAZY_RESTORE.md): after a break of 4 hours or more (Firefox for Android's rule) the page in front is not loaded: its tab comes back on Home with a Continue line (the AQ1 way)
            val away = LazyStart.awayMs(prefs.lastLeftAt, System.currentTimeMillis())
            if (LazyStart.applies(prefs.lazyStart, away, sel.url, launch != null, saved == null, sel.showHome)) {
                sel.showHome = true; sel.lazyStart = true
                Health.count("lazy.start"); Health.log("tabs", "lazy-start", "tab=${sel.id} away=${LazyStart.describe(away)}")
            }
            // ND1: ThumbStore.load only returns a picture taken for this very page, so the tab owns it WITH its page: without it the live diagnostics counted the tab as a "WRONG preview" (must be 0) and the next address update threw the picture away
            if (launch == null) { if (sel.thumb == null && selThumb != null) { sel.thumb = selThumb; sel.thumbPage = ThumbRule.pageOf(sel.url) }; show(sel) } else current = null
        }
        if (launch != null) openInNewTabOrCurrent(launch)
        if (first != null && early != null && early != first) openInNewTabOrCurrent(early) // both: the newer link ends in front
        if (restoringTab == null) { restoreOverlay.hide(); clearLook() } // the early cover is only for a restore that really covers its page: nothing took over, so it must not stay
    }

    private fun newTabInternal(parent: Tab? = null, privateTab: Boolean = false): Tab {
        val t = Tab(nextTabId++)
        t.gecko.privateTab = privateTab
        if (privateTab) PrivateGuard.setOpen(true)                               // PV1: from this moment no site name goes into the event ring, and the live diagnostics hold back
        t.parentId = parent?.id ?: 0L
        if (!privateTab) t.account = AccountRules.forLink(parent?.account)         // ACC1: a page opened from an account's page is signed in as that account (the engine demands it for a popup)
        tabs.add(t)
        return t
    }

    // ================================================================== ACC1: several accounts of one website (owner 2026-12-27; research/ACC1_SEVERAL_LOGINS_2026-12-27.md)

    /** The tabs the person sees: pages of the same tab that belong to other accounts are behind the one in front (core AccountPages). */
    private fun frontTabs(): List<Tab> = AccountPages.front(tabs)
    internal fun tabsNow(): List<Tab> = tabs

    /** "claude.ai" for any page of claude.ai; null for Home and everything that is not a website. */
    private fun siteOf(url: String): String? = app.kestrel.core.clear.KeepSites.siteOf(app.kestrel.core.filter.Psl.default, url)

    /** [to] (a page of the same tab) comes to the front instead of [from]. [from] is NOT closed and nothing of it is cleared: switching never signs anybody out. It rests like the page of any background tab. */
    private fun bringPage(from: Tab, to: Tab) {
        AccountPages.switched(tabs, from, to)
        show(to)
        Health.count("accounts.switch"); Health.log("accounts", "switch", "pages=${AccountPages.pagesOf(tabs, to).size} live=${to.session != null}")   // (numbers only: no site, no name, no id)
    }

    private fun newPageIn(from: Tab, account: String?): Tab {
        val t = newTabInternal(null, privateTab = false)
        tabs.remove(t); tabs.add(tabs.indexOf(from) + 1, t)
        t.account = account; t.desktop = from.desktop
        AccountPages.join(from, t)
        return t
    }

    /** A tap on an account in the list: this tab shows the site as [account] (null = the first one). A page that is already there comes back as it was left. */
    internal fun switchAccount(account: String?) {
        val from = current ?: return
        if (from.isPrivateTab) return
        if (from.account == account) { if (from.showHome && !from.isNewTab) showPageAgain(from); return }      // chosen on the Home screen that lies over it: its page
        if (account != null && Accounts.get(this).byId(account) == null) { toast("This account isn't there any more"); return }
        val shown = siteOf(from.url); val there = AccountPages.pageOf(tabs, from, account)
        val home = Accounts.get(this).byId(account ?: from.account)?.site                // the site the accounts belong to, when a sign-in page of another site is showing
        val onSite = shown != null && (home == null || shown in SignInFamily.of(home))
        // An added account's page always comes back as it was left, also in the middle of a sign-in on another site: its name is on the button wherever it stands. The first account has no name on other sites: a page of it
        // that wandered off to another website is not what "Account 1 of this site" means, so it opens the site.
        if (there != null && !there.isNewTab && (account != null || siteOf(there.url).let { it != null && it in SignInFamily.of(if (onSite) shown!! else home ?: shown ?: "") })) {
            bringPage(from, there)
            if (there.showHome) showPageAgain(there)
            return
        }
        // the site's start page, not this address: a page inside one account means nothing to the other
        val start = (if (onSite) UrlParts.parse(from.url)?.startPage else home?.let { "https://$it/" }) ?: return
        val to = there ?: newPageIn(from, account)
        bringPage(from, to)
        navigateTo(to, start)
    }

    /**
     * An address the person asked for (typed, a bookmark, a pin, the history) in a tab of an added account. The site itself stays in the account. Another website opens with the ordinary login, or it would look signed out: in a
     * tab of its own, so that the account's page stays as it is (it may be in the middle of something), and Back closes that tab and returns to the page.
     */
    private fun pageForAddress(tab: Tab, url: String): Tab {
        val a = tab.account ?: return tab
        if (AccountRules.forAddress(a, Accounts.get(this).byId(a)?.site, siteOf(tab.url), siteOf(url)) == a) return tab
        val to = newTabInternal(tab, privateTab = false)
        to.account = null
        if (tab === current) show(to)
        return to
    }

    /** The account button of the address bar and the menu line: the accounts of the site in front. */
    private fun showAccounts() {
        val t = current ?: return
        if (t.isPrivateTab) return
        val shown = siteOf(t.url) ?: return
        val site = Accounts.get(this).byId(t.account)?.site ?: shown
        AccountsSheet(this, pal, sheet, object : AccountsSheet.Host {
            override fun pageState(account: String?): AccountsSheet.PageState {
                val c = current ?: return AccountsSheet.PageState.NONE
                val p = AccountPages.pageOf(tabs, c, account)
                return when { p == null || p.isNewTab -> AccountsSheet.PageState.NONE; p === c -> AccountsSheet.PageState.FRONT; p.session != null -> AccountsSheet.PageState.READY; else -> AccountsSheet.PageState.ASLEEP }
            }
            override fun switchTo(account: String?) = switchAccount(account)
            override fun removed(id: String) = accountRemoved(id)
            override fun changed() { AccountEngine.cookieRoom(applicationContext); updateUi() }
        }).show(site, t.account)
    }

    /** The account is gone from the list: its pages close, then the engine deletes its cookies and storage. The engine gives no answer, so it is told once more at the next start (AccountEngine.wipePending). */
    private fun accountRemoved(id: String) {
        val mine = tabs.filter { it.account == id }
        for (t in mine.sortedBy { it === current }) {
            val own = t.group == 0L
            if (own) { val site = siteOf(t.url); if (t === current && site != null) { val url = UrlParts.parse(t.url)?.startPage; val to = newPageIn(t, null); bringPage(t, to); if (url != null) navigateTo(to, url) } }   // the tab in front stays: with the first account
            closePage(t)
        }
        saveSessionNow()
        Io.main.postDelayed({ AccountEngine.wipe(applicationContext, id) }, 1_500L)               // after the engine has let the closed sessions go
        Health.count("accounts.removed"); Health.log("accounts", "removed", "pages=${mine.size}")
        updateUi()
    }

    /** The tab showing a page of this URL's host (the filter-engine bridge only knows page URLs): the selected tab first. */
    /** The tab whose address IS this page (exact, fragment aside); null if none: callers fall back to [tabForPage]. */
    internal fun tabWithUrl(url: String, account: String?): Tab? { val u = url.substringBefore('#'); if (u.isEmpty()) return null; return tabs.firstOrNull { it.url.substringBefore('#') == u && it.account == account } }

    /**
     * A real touch (a tap, a long press on a video) can only come from the tab in front. When another tab holds the same address (the same page open twice, or a restored tab plus the same link opened
     * again) [tabWithUrl] would name the FIRST one in the list, and the long press on the page the owner is looking at was dropped as "not the current tab": no Save video sheet at all.
     */
    private fun tabOfTouch(pageUrl: String, account: String?, kind: String): Tab? =
        if (kind == "tap" || kind == "vmenu") current?.takeIf { it.account == account &&  it.url.substringBefore('#') == pageUrl.substringBefore('#') } else null

    /** True when a private tab shows a page of this address's host (Shields worker thread: a snapshot, never the live list). */
    internal fun pageIsPrivate(url: String): Boolean {
        val h = UrlParts.hostOf(url) ?: return true
        @Suppress("UNNECESSARY_SAFE_CALL", "SENSELESS_COMPARISON")
        return try { tabs.toTypedArray().any { it != null && it.topHost == h && it.isPrivateTab } } catch (e: Exception) { true }
    }

    internal fun tabForPage(url: String, account: String?): Tab? {
        val h = UrlParts.hostOf(url) ?: return null
        current?.takeIf { it.topHost == h && it.account == account }?.let { return it }
        // Called from the Shields worker thread: never iterate the live list (the UI thread may be opening/closing a tab); a stale answer only costs one uncounted block.
        @Suppress("UNNECESSARY_SAFE_CALL", "SENSELESS_COMPARISON")
        return try { tabs.toTypedArray().firstOrNull { it != null && it.topHost == h && it.account == account } } catch (e: Exception) { null }
    }

    /** A new page began in [tab]: what the old page offered to save is no longer on offer (TabDelegates.onPageStart). */
    internal fun pageStarted(tab: Tab, url: String? = null) { if (::inline.isInitialized && inline.tabOrNull === tab) inline.stop("the page changed"); video.clearTab(tab, url); tab.scrollY = 0; tab.gecko.vpOk = false } // (a new page has not told its size yet: the turn wait needs the proof again)

    internal fun newTabAndShow(privateTab: Boolean = false): Tab { val t = newTabInternal(null, privateTab); show(t); focusUrlBar(); return t }

    /** Regular <-> private skin: the whole chrome (dock, Home, progress line, system bars) turns violet in private mode, so it can never be mistaken for a normal tab. */
    private var skinPrivate = false
    private var skinApplied = false
    private fun applySkin() {
        val priv = current?.isPrivateTab == true
        if (skinApplied && priv == skinPrivate) return
        skinApplied = true
        skinPrivate = priv
        GeckoEngine.setFrontPrivate(priv, prefs) // the link look-ups of the Network lab pause while a private tab is in front
        pal = if (priv) palPrivate else palRegular
        if (dressed || !Looks.first) dress(priv)                                   // THM1
        dock.applyPal(pal); home.applyPal(pal); miniNav.applyPal(pal); suggestions.setPal(pal); sheet.applyPal(pal); progress.setColors(pal.accent, pal.accentHi, if (Looks.theme.glow) 0 else pal.divider); restoreOverlay.setPal(pal); pullChip.setPal(pal)
        paintWindow()
    }

    // ================================================================== THM1: the look, the places of the bars, and the screen where both are chosen (owner 2026-12-29; research/THM1_THEMES_CUSTOMIZE_2026-12-29.md)

    private lateinit var bars: Bars
    private var lookScreen: LookScreen? = null
    /** The window wears (or wore) another look than the first one: only then the calls in [dress] are made at all. */
    private var dressed = false
    /** The system bars have dark icons now (a light look in front). */
    private var lightBars = false

    /** The colours of the system bars. A light look: dark icons on them, except while a page is full screen (then both bars are black, as in every other look). */
    private fun paintWindow() {
        val atTop = Looks.layout.address == Edge.TOP || Looks.layout.buttons == Edge.TOP
        val black = pal.light && fullscreenOn
        @Suppress("DEPRECATION") run {
            window.statusBarColor = if (black) 0xFF000000.toInt() else if (skinPrivate || atTop) pal.chromeBg else pal.windowBg
            window.navigationBarColor = if (black) 0xFF000000.toInt() else pal.chromeBg
        }
        if (pal.light) root0()?.setBackgroundColor(if (black) 0xFF000000.toInt() else pal.windowBg)
        val light = pal.light && !black
        if (light == lightBars) return
        lightBars = light
        val dv = window.decorView
        if (Build.VERSION.SDK_INT >= 30) {
            val m = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            window.insetsController?.setSystemBarsAppearance(if (light) m else 0, m)
        } else {
            @Suppress("DEPRECATION") val m = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
            @Suppress("DEPRECATION") run { dv.systemUiVisibility = if (light) dv.systemUiVisibility or m else dv.systemUiVisibility and m.inv() }      // (read-modify-write, see applyImmersive)
        }
    }
    private fun root0(): View? = if (::root.isInitialized) root else null

    /** The window's own ground, and Android's own parts (switches, dialogs) for whatever is built from now on. */
    private fun dress(priv: Boolean) {
        dressed = !Looks.first
        setTheme(Looks.style(priv))
        window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(pal.windowBg))
        root.setBackgroundColor(pal.windowBg)
        if (palRegular.light) { if (listPanel?.parent == null) listPanel = null; if (clearPanel?.parent == null) clearPanel = null; if (diagView?.parent == null) diagView = null }      // light and dark views must not be mixed: built again when opened
    }

    /** The colours of views that keep the ones they were built with. As always they wear the regular colours, also over a private tab; with a light look a private tab gets its own dark ones. */
    private val fixedPal: Pal get() = if (palRegular.light) pal else palRegular
    private lateinit var errorPal: Pal
    private lateinit var findPal: Pal

    private fun makeFindBar(p: Pal): FindBar {
        findPal = p
        return FindBar(this, p, object : FindBar.Listener {
            override fun query(q: String) { findIn(q, false) }
            override fun next(forward: Boolean) { findIn(findBar.input.text.toString(), !forward) }
            override fun close() { closeFind() }
        }).apply { visibility = View.GONE }
    }
    private fun makeDownloadPopup() = DownloadPopup(this, palRegular, object : DownloadPopup.Listener {
        override fun openManager() { showDownloads() }
        override fun confirm(title: String, message: String, yes: String, then: () -> Unit) { askYesNo(title, message, yes, "Keep", { ok -> if (ok) then() }) }
        override fun geometry(): IntArray? = prefs.dlGeom                                   // FD1: the window floats; where it was left and how big
        override fun geometryChanged(g: IntArray?) { prefs.dlGeom = g }
    })

    /** The error screen and the find bar in the colours of now, made again only when those changed (never with the first look). Called right before they are shown. */
    private fun freshErrorView() {
        if (errorPal === fixedPal) return
        val i = content.indexOfChild(errorView); content.removeViewAt(i)
        errorPal = fixedPal; errorView = ErrorView(this, errorPal, errorListener).apply { visibility = View.GONE }
        content.addView(errorView, i, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
    }
    private fun freshFindBar() {
        if (findPal === fixedPal) return
        val i = root.indexOfChild(findBar); bars.forget(findBar); root.removeViewAt(i)
        findBar = makeFindBar(fixedPal)
        root.addView(findBar, i, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, dp(52))); bars.keepClear(findBar)
    }

    /** The owner moved, added or removed something: the bars and Home follow at once. The page view stays where it is in the window's tree; only its room changes. */
    private fun applyLayout() {
        dock.setLayout(Looks.layout); bars.place()
        suggestions.reverse = Looks.layout.address == Edge.BOTTOM
        home.applyLook(); home.applyPal(pal)
        paintWindow(); updateUi()
    }

    /** Another look was picked, or came with a backup: everything that is built takes its colours, shapes and places. Nothing of the page, the tabs or the engine is touched. */
    private fun applyLook() {
        val settingsOpen = settingsView?.parent != null
        for (v in listOf<View?>(settingsView, listPanel, clearPanel, diagView)) if (v != null) detach(v)
        settingsView = null; listPanel = null; clearPanel = null; diagView = null
        palRegular = Pal(this, false); palPrivate = Pal(this, true)
        Neon.mode = Looks.neon(prefs); Neon.refresh()
        skinApplied = false; applySkin()
        applyLayout()
        tabGrid.applyPal(palRegular)
        curtain.setBackgroundColor(pal.windowBg)
        if (errorView.visibility == View.VISIBLE) current?.error?.let { freshErrorView(); errorView.show(it); errorView.visibility = View.VISIBLE }
        val i = root.indexOfChild(downloadPopup.view)
        downloadPopup.detach(); bars.forget(downloadPopup.view); root.removeViewAt(i)
        downloadPopup = makeDownloadPopup()
        root.addView(downloadPopup.view, i, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)); bars.keepClear(downloadPopup.view)
        downloadPopup.suppress(lookScreen != null); downloadPopup.attach()
        if (settingsOpen) showSettings()
        Health.log("look", "applied", lookLine())
    }
    private fun lookLine() = "${Looks.theme.id}, " + (if (Looks.layout == Looks.theme.layout) "as it came" else "changed: ${app.kestrel.core.look.LayoutCodec.encode(Looks.layout)}")

    private val lookHost = object : LookScreen.Host {
        override fun lookPicked() { applyLook(); lookScreen?.recolour(pal) }
        override fun layoutChanged() { applyLayout() }
        override fun closeLooks() { this@BrowserActivity.closeLooks(true) }
    }

    /** Settings > Appearance > Theme and layout. It lies over the page only: the real bars around it are the preview and take no touch while it is open. */
    private fun showLooks() {
        if (lookScreen != null) return
        if (::inline.isInitialized) inline.stop("a screen opened over the page")
        settingsAt = settingsView?.scrollAt ?: 0
        closeSettings(); hideSuggestions(); clearUrlFocus()
        if (findBar.visibility == View.VISIBLE) closeFind()
        downloadPopup.suppress(true); blockedChip.hide()
        dock.editing = true
        val v = LookScreen(this, pal, prefs, lookHost, isPrivate)
        lookScreen = v
        content.addView(v, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        updateUi()
    }

    /** [toSettings]: Back leads to where the screen was opened from. */
    private fun closeLooks(toSettings: Boolean) {
        val v = lookScreen ?: return
        lookScreen = null
        content.removeView(v)
        dock.editing = false
        downloadPopup.suppress(false)
        updateUi()
        if (toSettings) { showSettings(); settingsView?.scrollAt = settingsAt }
    }
    private var settingsAt = 0

    private fun openInNewTabOrCurrent(url: String) {
        val cur = current
        val t = if (cur != null && cur.isNewTab) cur else newTabInternal()
        show(t)
        navigateTo(t, url)
    }

    // PERF15 (owner 2026-11-23: "When i go between tabs it is very laggy and has to reload"): how long a tab switch takes until the engine's first frame of the tab in front, and whether the tab was alive ("live"), asleep ("revive": its session
    // is made again and the page loaded from its history) or new. One `tabs switch-done` line per switch of normal tabs, numbers only.
    private var switchTab: Tab? = null
    private var switchAt = 0L
    private var switchKind = ""
    internal fun switchComposite(tab: Tab) {
        if (tab !== switchTab) return
        val ms = SystemClock.uptimeMillis() - switchAt
        switchTab = null
        if (!tab.isPrivateTab) { Health.count("tabs.switch.$switchKind"); Health.log("tabs", "switch-done", "tab=${tab.id} kind=$switchKind first-frame=${ms}ms") }
    }

    private fun show(tab: Tab) {
        if (fullscreenOn && fullscreenTab !== tab) endFullScreenOf(null, "another tab came to the front")
        val prev = current
        if (prev !== tab && ::blockedChip.isInitialized) blockedChip.hide() // AUD3 (Gemini F6a): the icon belongs to the page that was blocked; it does not stay over another tab (page navigation does NOT hide it: a popup is blocked while its page navigates)
        if (prev != null && prev !== tab && !tab.isNewTab) { switchTab = tab; switchAt = SystemClock.uptimeMillis(); switchKind = if (tab.session == null) "revive" else "live" } else if (prev === tab) { /* the same tab again: not a switch */ }
        if (curtainTab != null && curtainTab !== tab) curtainDown("other-tab")
        AccountPages.toFront(tabs, tab)                                                   // ACC1: of the pages of one tab the shown one is in front
        if (prev != null && prev !== tab) { prev.session?.setActive(false); if (prev.gecko.resting || prev.gecko.wakeAtLanding) prev.session?.setPriorityHint(GeckoSession.PRIORITY_DEFAULT) } // HM1 (owner message 41): a tab that was left on the Home screen comes back as the Home screen (its page stays alive underneath; Back returns to it); only a new address, Back or the Home screen's own search shows the page again
        current = tab
        if (restoringTab != null && restoringTab !== tab) hideRestoring("other-tab") // another tab came to the front: the overlay belonged to the one that died
        tab.lastActive = System.currentTimeMillis()
        applySkin()
        attachContent(tab)
        if (homeShown(tab)) restBehindHome(tab) else tab.session?.setActive(true)      // LV1: the page of a tab that was left on Home goes on resting
        applyPrivacyFlags()
        enforceLiveLimit()
        updateUi()
        scheduleSave()
        syncPageYield()
        if (prev != null && prev !== tab) silenceStraysSoon() // SND1: the tab that was left must not go on making sound
    }

    // ---- SND1 (owner message 45): "Sound should not keep playing if I am not currently on the Kestrel tab."
    // The engine suspends the media of a session that is set inactive (suspendMediaWhenInactive; proven in the emulator lab: the clip's clock stood still while the app was left and the media session said
    // paused). This is the safety net for a video it does NOT suspend: 1.5 s after the app left the screen or another tab came to the front, and at once when the Home screen covers a page, every tab that is not
    // showing its page and still reports a playing video is paused through its media session (a silent video has none and makes no sound).
    private val strayCheck = Runnable { silenceStrays() }
    private var strayPaused = 0
    private var strayLast = "nothing needed pausing yet"

    private fun silenceStraysSoon() { Io.main.removeCallbacks(strayCheck); Io.main.postDelayed(strayCheck, 1500L) }

    private fun silenceStrays() {
        val away = !onScreenNow
        for (t in tabs) {
            if (!t.gecko.videoPlaying || t.session == null) continue // (a tab without a live session has nothing that plays, whatever it last said)
            if (!away && t === current && !homeShown(t)) continue // the page in front, on screen, with nothing over it: it plays
            val ms = t.gecko.mediaSession ?: continue
            val why = if (away) "the app is not on screen" else if (t === current) "the Home screen covers the page" else "another tab is in front"
            try { ms.pause(); strayPaused++; Health.count("sound.pausedAway"); strayLast = "tab ${t.id}: $why"; Health.log("sound", "paused-away", "tab=${t.id} $why") }
            catch (e: Throwable) { Health.log("sound", "pause-failed", e.toString().take(80)) }
        }
    }

    private fun strayLine() = "Sound while the page is not in front: the engine suspends it itself; the app paused $strayPaused video(s) the engine left playing; last: $strayLast"

    /** Private tab in front: no screenshots / recents thumbnail, and no autofill service sees what is typed. */
    private var secureWindow = false

    /** DEBUG builds only (never a release): `adb shell setprop debug.kestrel.logostretch 25` makes the start-up logo flourish 25 times slower, so an emulator screenshot can catch it. 1 in every release. */
    private fun debugLogoStretch(): Float {
        if ((applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) == 0) return 1f
        return try { ((Class.forName("android.os.SystemProperties").getMethod("get", String::class.java).invoke(null, "debug.kestrel.logostretch") as? String)?.toFloatOrNull() ?: 1f).coerceIn(1f, 60f) } catch (e: Throwable) { 1f }
    }

    /** DEBUG builds only (never a release): `adb shell setprop debug.kestrel.nosecure 1` lets screenshots show private tabs, so the private skin can be checked on an emulator. */
    private val debugAllowsScreenshots: Boolean by lazy {
        (applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0 && try {
            Class.forName("android.os.SystemProperties").getMethod("get", String::class.java).invoke(null, "debug.kestrel.nosecure") == "1"
        } catch (e: Throwable) { false }
    }
    private fun applyPrivacyFlags() {
        val priv = (current?.isPrivateTab == true || (tabGrid.visibility == View.VISIBLE && tabGrid.showingPrivate)) && !debugAllowsScreenshots
        if (priv != secureWindow) { // a window flag change relayouts the window: only when the private state flips
            secureWindow = priv
            if (priv) window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE) else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            root.importantForAutofill = if (priv) View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS else View.IMPORTANT_FOR_AUTOFILL_AUTO
        }
    }

    private fun attachContent(tab: Tab) {
        if (::inline.isInitialized && inline.active && (inline.tabOrNull !== tab || homeShown(tab) || tab.error != null)) inline.stop("another page is in front")   // ANS55f
        if (!tab.isNewTab && !(tab.showHome && tab.session == null)) { // AQ1: a tab restored on Home has no engine session yet and gets none until Back: nothing loads behind the Home screen at start
            val s = ensureSession(tab)
            if (geckoView.session !== s) {
                val prevPrivate = geckoView.session?.let { ps -> tabs.firstOrNull { it.session === ps }?.isPrivateTab }   // PV1: whose last frame is still on the page view
                geckoView.releaseSession(); geckoView.setSession(s)
                curtainUp(tab, if (tab.gecko.leftHome != null) CurtainRule.Why.HOME else CurtainRule.needed(tab.gecko.painted, prevPrivate, tab.isPrivateTab))   // FL1a: every swap of the page view hides the old tab's last frame
            } else if (tab.gecko.leftHome != null && curtainTab !== tab) curtainUp(tab, CurtainRule.Why.HOME)      // LV1: back from another tab while the page opened from Home is still on its way
        }
        val homeNow = homeShown(tab)
        if (homeNow) { if (home.visibility != View.VISIBLE) { home.visibility = View.VISIBLE; home.field.setText("") }; refreshNtp() } // Home always starts with an empty field
        else if (home.visibility != View.GONE) { home.visibility = View.GONE; home.hideSuggestions() }
        val e = tab.error
        if (e != null && !homeNow) { freshErrorView(); errorView.show(e); if (errorView.visibility != View.VISIBLE) errorView.visibility = View.VISIBLE }
        else if (errorView.visibility != View.GONE) errorView.visibility = View.GONE
        if (tab.findOpen) freshFindBar()
        findBar.visibility = if (tab.findOpen) View.VISIBLE else View.GONE
    }

    // ANS58c (owner message 58): the engine forgets everything private (cookies, logins) when its LAST private session closes. A private tab is never put to sleep by the memory handling, and ONE hidden private session,
    // the anchor, stays open while any private tab exists: a session that has to be replaced (the page's process was killed while the app was away) can then never be the last one. It loads nothing and is never shown;
    // it closes when the last private tab is gone (the engine then forgets what was private, as before).
    private var privateAnchor: GeckoSession? = null
    private var debugTouch: android.content.BroadcastReceiver? = null
    private fun syncPrivateAnchor() {
        val need = tabs.any { it.isPrivateTab }
        PrivateGuard.setOpen(need)                                                // PV1: the last private tab gone starts the two minutes in which late events are still masked
        if (!need) Shields.endPrivate()                                           // PV1: a Shields change made from a private tab is taken back (it was never saved)
        if (!need) { val c = applicationContext; Io.exec { app.kestrel.core.prompt.PickStore.wipe(picksRoot(c, true)) } }   // PERF14: the copies of files picked in a private tab go with the last private tab
        if (need != GeckoEngine.safeBrowsingPaused) GeckoEngine.pauseSafeBrowsing(need)   // PV1: the engine asks Google about address hashes in a private tab too: not while one exists
        if (need && privateAnchor == null) {
            try {
                val a = GeckoSession(GeckoSessionSettings.Builder().usePrivateMode(true).build())
                a.open(GeckoEngine.runtime(this)); privateAnchor = a
                Health.log("tabs", "private-anchor", "opened: the engine keeps the private logins while a private tab exists")
            } catch (e: Throwable) { Health.log("tabs", "private-anchor-failed", e.toString().take(80)) }
        } else if (!need && privateAnchor != null) {
            try { privateAnchor?.close() } catch (e: Throwable) { /* gone */ }
            privateAnchor = null
            Health.log("tabs", "private-anchor", "closed: the last private tab is gone, the engine forgets what was private")
        }
    }

    private fun createSession(tab: Tab): GeckoSession {
        if (tab.isPrivateTab) syncPrivateAnchor()
        val settings = GeckoSessionSettings.Builder()
            .usePrivateMode(tab.isPrivateTab)
            .useTrackingProtection(true)                       // the engine's own tracking protection; syncEngineProtection() switches it off for sites whose Shields are down
            .suspendMediaWhenInactive(true)
            .userAgentMode(if (tab.desktop) GeckoSessionSettings.USER_AGENT_MODE_DESKTOP else GeckoSessionSettings.USER_AGENT_MODE_MOBILE)
            .viewportMode(if (tab.desktop) GeckoSessionSettings.VIEWPORT_MODE_DESKTOP else GeckoSessionSettings.VIEWPORT_MODE_MOBILE)
            .apply { tab.account?.let { contextId(it) } }  // ACC1: an added account has its own cookies and storage; every other tab is made exactly as before
            .build()
        val s = GeckoSession(settings)
        val d = TabDelegates(this, tab)
        tab.gecko.delegates = d // the session only holds a weak-ish view of its delegates in some versions: keep them alive with the tab
        s.navigationDelegate = d
        s.progressDelegate = d
        s.contentDelegate = d
        s.promptDelegate = d
        s.permissionDelegate = d
        s.contentBlockingDelegate = d
        s.setMediaSessionDelegate(d)   // RX3-S1: whether the page's video plays
        // AU3: the mini keyboard types into the page's own text field: this wrapper keeps the system keyboard down while the mini one is up and tells the panel when a field gains or loses focus
        val input = PageFieldInput(s, s.textInput.delegate, held = { ::miniNav.isInitialized && miniNav.keyboardShowing }, changed = { Io.main.post { if (::miniNav.isInitialized) miniNav.pageFieldChanged() } }, used = { tab.gecko.fieldUsedAt = SystemClock.uptimeMillis() })
        s.textInput.setDelegate(input) // (a setter and getter of different nullability: Kotlin has no property for it)
        tab.gecko.fieldInput = input
        return s
    }

    private fun ensureSession(tab: Tab, cover: Boolean = true): GeckoSession {
        tab.session?.let { return it }
        val s = createSession(tab)
        s.open(GeckoEngine.runtime(this))
        tab.session = s
        tab.gecko.painted = false; tab.gecko.paintedFor = ""            // PV1: a session that has not painted yet needs the curtain when it is shown (EM1k: and it has painted no address yet)
        if (tab === current) StartTimeline.mark("open")
        var state = tab.gecko.state
        if (state == null) tab.gecko.stateJson?.let { state = stateFromDisk(tab, it) } // a tab that was saved by the last run: its Back stack and scroll position come back
        val pending = tab.pendingLoad
        when {
            state != null -> {
                tab.gecko.state = null
                tab.pendingLoad = null
                tab.shields = Shields.effective(prefs, UrlParts.hostOf(tab.url))
                syncEngineProtection(tab)
                s.restoreState(state!!) // brings back the tab's whole history, not just its last page
            }
            pending != null -> {
                tab.pendingLoad = null
                tab.shields = Shields.effective(prefs, UrlParts.hostOf(pending))
                tab.topHost = UrlParts.hostOf(pending)
                syncEngineProtection(tab)
                s.loadUri(pending)
            }
        }
        if (cover && (state != null || pending != null)) coverRevive(tab)
        enforceLiveLimit()
        return s
    }

    /**
     * A tab's page is being loaded again (revived after it was hibernated, or restored at start): until the engine paints, the empty page area shows the tab's last preview
     * (dimmed, with the host) instead of the previous tab's leftover frame or a blank panel. It goes away at the first paint, when the load ends, or after 20 s.
     */
    private fun coverRevive(tab: Tab) {
        if (tab !== current || restoringTab === tab || tab.showHome || tab.error != null || !tab.url.startsWith("http")) return
        showRestoring(tab, false, "Opening " + (UrlParts.hostOf(tab.url) ?: "page"))
    }

    /** Parse a tab's saved engine state (tabstate/<id>.json from the last run); null = unusable, the tab then loads its address as before. */
    private fun stateFromDisk(tab: Tab, json: String): GeckoSession.SessionState? {
        tab.gecko.stateJson = null
        val st = try { GeckoSession.SessionState.fromString(json) } catch (e: Throwable) { null }
        if (st == null) { Health.count("tabstate.unreadable"); return null }
        // only a state whose current page is the page the tab says it shows (session.txt and the state file are written together, but a cut-off can leave them apart)
        val i = st.currentIndex
        val uri = if (i in 0 until st.size) st[i].uri else null
        if (uri == null || withoutUserinfo(uri).substringBefore('#') != withoutUserinfo(tab.url).substringBefore('#')) {
            // DY1e: it happened at most starts of the newest uploads and the line could not say why: where the tab's address sits among the engine's saved pages (-1 = nowhere), and whether the site is the same. No address.
            val want = withoutUserinfo(tab.url).substringBefore('#')
            val at = (0 until st.size).firstOrNull { withoutUserinfo(st[it].uri ?: "").substringBefore('#') == want } ?: -1
            val sameHost = uri != null && UrlParts.hostOf(uri) == UrlParts.hostOf(tab.url)
            Health.count("tabstate.mismatch"); Health.log("tabs", "state-mismatch", "tab=${tab.id} index=$i of ${st.size} tabAddressAt=$at sameSite=$sameHost")
            return null
        }
        Health.count("tabstate.restored"); Health.log("tabs", "state-restored", "tab=${tab.id} entries=${st.size} index=$i")
        tab.gecko.stateWritten = st
        return st
    }

    // ---------------------------------------------------------------- Back / Forward pictures (research/SPEED3.md 6.2)
    // Most Back presses are answered by the engine's own back/forward cache and are instant. A page that forbids caching (webmail, banking, anything with Cache-Control: no-store) or one the
    // cache no longer holds is LOADED again; until it paints, a recent picture of it covers the page area. The picture is taken at the moment the page is left (as the owner last saw it).
    private var lastLeaveShotAt = 0L
    private class BackArm(val tab: Tab, val fromUrl: String, val picture: android.graphics.Bitmap, val savedY: Int)
    private var backTarget: BackArm? = null
    private var backBusyUntil = 0L
    private val backPictureShow = Runnable {
        val b = backTarget ?: return@Runnable
        backTarget = null
        val t = b.tab
        // 150 ms after Back the tab still shows the page it left: the engine has not committed the page Back asked for (its back/forward cache would have, by now), so that page has to be
        // loaded. (Not "is the tab loading": the engine reports the start of a load later than this on a slow CPU.) Its picture covers the page area until it paints.
        val stillThere = BackPictures.keyOf(t.url) == BackPictures.keyOf(b.fromUrl)
        if (t !== current || t.error != null || t.showHome || restoringTab != null || !stillThere) { Health.log("tabs", "back-picture-skipped", "same-page=$stillThere cover=${restoringTab != null}"); return@Runnable }
        Health.count("back.picture"); Health.log("tabs", "back-picture", "tab=${t.id}")
        showRestoring(t, false, "", b.picture, 0x33) // stays until the page is painted AND back at its place (backCheck, 20 s at most): taking it away earlier would show the page the owner just left, or the top of this one
        backCover = BackCover(t, b.savedY)
        // BK10 (owner: "stuck on a picture of the page"): a picture that looks like the page but does not answer looks frozen: a thin line runs along the top edge while the page loads.
        // PERF13 (owner 2026-11-23: "it pauses with a box that says loading, but other browsers can immediately go back"): the line comes after 0.6 s (was 1 s) and the note box with the site name (it said the page was still loading) is gone: the other browsers show the page, not a notice.
        Io.main.removeCallbacks(backWaitLine)
        Io.main.postDelayed(backWaitLine, 600L)
    }
    private val backWaitLine = Runnable { if (backCover != null) restoreOverlay.setWait(true, "") }

    internal fun goBack(t: Tab) { historyStep(t, -1) }
    internal fun goForward(t: Tab) {
        if (t === current && t.showHome && !t.isNewTab && t.session != null && t.canGoForward) openFromHome(t) { historyStep(t, +1) }      // LV1: Forward of the small panel, pressed on the Home screen: that page is shown, not only loaded behind Home
        else historyStep(t, +1)
    }

    private var lastHistoryStepAt = 0L

    /**
     * NAV1 (owner 2026-12-01: "If i click a link or press back or do anything that is meant to load a different page, immediately stop loading the current page and go to the next page as quick as possible"):
     * Back / Forward stop the page that is still loading BEFORE the engine is asked for the other one, so its late scripts, frames and pictures no longer share the hotspot with the page being asked for (and the
     * engine can keep the unfinished page for the way back). Never inside a quick series of presses: the engine counts those from the page it has not left yet, and a stop in between would drop the first step
     * (core [LeaveRule]).
     */
    private fun historyStep(t: Tab, delta: Int) {
        val now = SystemClock.uptimeMillis()
        val stop = LeaveRule.stopBeforeHistoryStep(t.session != null, t.loading, if (lastHistoryStepAt == 0L) Long.MAX_VALUE else now - lastHistoryStepAt)
        lastHistoryStepAt = now
        if (t.gecko.leftHome?.cover?.landed == true) newPageShown(t, "step")      // LV1: the page opened from Home is being left before its first picture: nothing to wait for
        armBackPicture(t, delta)
        if (stop) { noteStopped(t); stopLeaving(t, if (delta < 0) "back" else "forward") }
        if (delta < 0) t.session?.goBack() else t.session?.goForward()
    }

    // ---------------------------------------------------------------- LV1: the page behind the Home screen, and the page opened from there
    // Owner 2026-12-25: "When I go to the home page, then go to a new page from the home page, it begins to load the last page I went to before the home page. It shouldn't waste any time or internet or flash the prior page at
    // all. It should immediately load the new page" and "Any time I ... go to ... the home page ... it should immediately stop loading the prior page. No cpu or internet". Rules: core HomeRule / HomeExit / CurtainRule.HOME.

    /** The address of the last form a page sent (the Shields background page names every page request that is not a plain GET) and when: such an answer is never stopped, loading it again would send the form again. RAM only. */
    private var formSentTo = ""
    private var formSentAt = 0L
    private fun formSent(url: String) { formSentTo = url.substringBefore('#'); formSentAt = SystemClock.uptimeMillis() }

    private fun answersForm(url: String) = formSentTo.isNotEmpty() && formSentTo == url.substringBefore('#') && SystemClock.uptimeMillis() - formSentAt < 600_000L

    private fun keepLoading(t: Tab): Boolean {
        val g = t.gecko
        return HomeRule.keep(typed = g.fieldUsedAt > g.pageStartedAt, media = g.mediaSession != null, answersForm = answersForm(t.url))
    }

    /** The app stops [t]'s page while it is loading: remembered, so that it is made whole when Back brings it back (onBackShown). Not the answer to a form: loading it again would send the form again. */
    private fun noteStopped(t: Tab) {
        val g = t.gecko
        val page = g.landedUrl
        if (g.locatedAt < g.pageStartedAt || !page.startsWith("http") || answersForm(page)) return      // the page that was loading had not landed: nothing of it is on the screen
        if (g.fieldUsedAt > g.pageStartedAt) return      // the person has typed in it: it comes back as it was left, a late script or not (loaded again, an editor of the page's own making would lose the text)
        g.stoppedPages.remove(BackScrollRules.keyOf(page)); g.stoppedPages.add(BackScrollRules.keyOf(page))
        if (g.stoppedPages.size > 12) g.stoppedPages.remove(g.stoppedPages.first())
    }

    private val WHOLE_WORD_MS = 5_000L
    /** The tab's page has loaded to its end. (The engine says so of a kept page that Back shows again, too, a moment before the page itself says that it was left in the middle: onBackShown asks [GeckoTab.wholeKey].) */
    internal fun pageWhole(t: Tab) {
        val g = t.gecko
        if (g.stoppedPages.isEmpty()) return
        val key = BackScrollRules.keyOf(g.landedUrl)
        if (g.stoppedPages.remove(key)) { g.wholeKey = key; g.wholeAt = SystemClock.uptimeMillis() }
    }

    /** The page says what kind of hole our stop left in it when Home was laid over it: only pictures = it is shown again as it is and asks for them itself. */
    private fun pageCut(page: String, what: Int) {
        val t = current ?: return
        if (what == 2) { if (BackScrollRules.keyOf(t.url) == BackScrollRules.keyOf(page)) t.gecko.filledAt = 0L; return }      // its missing pictures have come
        if (what == 1 && t.gecko.resting && t.gecko.cut == HomeRule.Cut.PAGE && BackScrollRules.keyOf(t.url) == BackScrollRules.keyOf(page)) t.gecko.cut = HomeRule.Cut.PARTS
    }

    /** A page that lacks only pictures asks "does the person see me again?" (it has become visible, which happens under the cover of the next page, too): yes only once, after [showPageAgain]. Any thread. */
    @Volatile private var seenAgain = ""
    private fun pageSeen(page: String): Boolean = seenAgain.isNotEmpty() && seenAgain == BackScrollRules.keyOf(page) && run { seenAgain = ""; true }

    /** The engine asks "may this load?": a request of the page behind Home while the page opened from there is on its way is refused, and the person's address is asked for again (the engine has let go of it for the other one). */
    internal fun pushedIn(t: Tab, uri: String, trigger: String?, direct: Boolean, redirect: Boolean): Boolean {
        val left = t.gecko.leftHome ?: return false
        if (left.asked.isEmpty() || !HomeRule.pushesIn(!left.cover.landed, direct, redirect) || HomeRule.engineRetries(uri, trigger, left.asked, left.url)) return false
        if (!t.isPrivateTab) { Health.count("home.pushedIn"); Health.log("nav", "pushed-in", "the page behind Home wanted to load something (${left.askedAgain + 1})") }
        if (left.askedAgain < HomeRule.AGAIN_MAX) {
            left.askedAgain++; left.askedAt = SystemClock.uptimeMillis()
            Io.main.post { if (t.gecko.leftHome === left && !left.cover.landed) { t.loading = true; t.session?.loadUri(left.asked); if (t === current) updateUi() } }
        }
        return true
    }

    private val restLook = Runnable { current?.let { if (homeShown(it)) restBehindHome(it) } }

    /** Home lies over [t]'s page: what it still loads is stopped and the page rests until it is shown again. Its process keeps the rank of a page in front (or Android might take it while Kestrel is being used). */
    private fun restBehindHome(t: Tab) {
        val s = t.session ?: return
        val g = t.gecko
        if (feedsDownload(t)) { Io.main.removeCallbacks(restLook); Io.main.postDelayed(restLook, 15_000L); return }      // the page itself hands a running download over, piece by piece: it goes on until that is done
        when (HomeRule.onHome(t.loading, asked = t.pendingNav != null, landed = g.locatedAt >= g.pageStartedAt, keep = keepLoading(t))) {
            HomeRule.Cut.ADDRESS -> {
                if (g.underHome == null && g.landedUrl.startsWith("http")) g.underHome = LeftHome(g.landedUrl, UrlParts.hostOf(g.landedUrl) ?: "", null, if (BackScrollRules.keyOf(g.landedUrl) in g.stoppedPages) HomeRule.Cut.PAGE else HomeRule.Cut.NONE, 0L)
                g.cut = HomeRule.Cut.ADDRESS; t.pendingNav = null; stopBehindHome(t)
            }
            HomeRule.Cut.PAGE -> { g.cut = HomeRule.Cut.PAGE; noteVisitIfSeen(t); stopBehindHome(t) }
            HomeRule.Cut.NONE, HomeRule.Cut.PARTS ->
                if (g.filledAt != 0L && SystemClock.uptimeMillis() - g.filledAt < 30_000L && g.cut == HomeRule.Cut.NONE && !keepLoading(t)) { g.cut = HomeRule.Cut.PARTS; stopLeaving(t, "home") }      // it was still asking for the pictures it lacked
        }
        if (t === current && ProcessLife.uiVisible) s.setPriorityHint(GeckoSession.PRIORITY_HIGH)
        g.filledAt = 0L; seenAgain = ""
        if (g.wakeAtLanding) { g.wakeAtLanding = false; putToRest(s) } else s.setActive(false)
        if (!g.resting) { g.resting = true; if (!t.isPrivateTab) { Health.count("home.rest"); Health.log("nav", "home-rest", "cut=${g.cut}") } }
    }

    private fun stopBehindHome(t: Tab) {
        noteStopped(t)
        stopLeaving(t, "home")
        t.loading = false; t.progress = 0
        syncPageYield()
    }

    /** A page the person has seen is a visit, also when Home came before its load had ended (it used to end behind Home). */
    private fun noteVisitIfSeen(t: Tab) {
        if (t.isPrivateTab || t.error != null || !t.url.startsWith("http") || t.gecko.paintedFor != t.url) return
        val u = withoutUserinfo(t.url); val ti = t.title
        Io.exec { db?.recordVisit(u, ti) }
    }

    /** The page works again: it is about to be shown, or (Forward, or no Back helper yet) the next page is asked for: the engine keeps a page for Back only when its timers are not stopped at that moment. */
    private fun wakeFromHome(t: Tab) {
        if (!t.gecko.resting) return
        t.gecko.resting = false
        val s = t.session ?: return
        if (t === current) s.setActive(true)
        s.setPriorityHint(GeckoSession.PRIORITY_DEFAULT)
    }

    /** The next page has been asked for from the Home screen: the page behind it goes on resting until that one takes its place. The high rank stays as well: it is the mark by which the Back helper knows the tab in front (parent2.sys.mjs). */
    private fun wakeWhenLanded(t: Tab) {
        if (!t.gecko.resting) return
        t.gecko.resting = false; t.gecko.wakeAtLanding = true; seenAgain = ""
    }

    /** The page that was waited for is here ([landed]), or an error, or the wait is over. A page that lands in a tab the person has left meanwhile finishes loading there, as pages in the background always did. */
    private fun wakeNow(t: Tab, landed: Boolean = false) {
        if (!t.gecko.wakeAtLanding) return
        t.gecko.wakeAtLanding = false
        val s = t.session ?: return
        if (t === current && !homeShown(t)) s.setActive(true) else if (t === current || !landed) putToRest(s)
        if (priorityHeld !== s) s.setPriorityHint(GeckoSession.PRIORITY_DEFAULT)      // (while Kestrel is away the keep-ready hold may have given it the high rank: that one stays until the hold ends)
    }

    /** The engine stops a page's timers when its tab BECOMES inactive: a page that has landed in an inactive tab, or whose timers the Back helper has released, would work on. */
    private fun putToRest(s: GeckoSession) { s.setActive(true); s.setActive(false) }

    /** Back from the Home screen to the page behind it: as it was, and what the stop left out is loaded now. */
    private fun showPageAgain(t: Tab) {
        val finish = if (t.gecko.cut == HomeRule.Cut.PAGE && t.gecko.paintedFor == t.url && NetworkMonitor.state == NetworkMonitor.State.OFFLINE) HomeRule.Finish.NOTHING      // no connection: what is there is better than an error page
            else HomeRule.finish(t.gecko.cut, seen = t.gecko.paintedFor == t.url)
        if (finish == HomeRule.Finish.OPEN) loadUrl(t, t.url, t.upgradedFrom, again = true)
        else {
            if (t.gecko.cut == HomeRule.Cut.PARTS) { val key = BackScrollRules.keyOf(t.url); seenAgain = key; t.gecko.filledAt = SystemClock.uptimeMillis(); t.gecko.stoppedPages.remove(key) }
            t.gecko.cut = HomeRule.Cut.NONE
            t.showHome = false; attachContent(t); wakeFromHome(t)
            if (finish == HomeRule.Finish.RELOAD) { t.loading = true; t.progress = 5; t.session?.reload() }
            updateUi()
        }
        scheduleSave()
    }

    /** Forward from the Home screen over [t]'s page ([step]): the cover comes up before Home goes, so the page behind Home is not seen. It is woken first: here the engine looks whether it can keep the page before the helper could do anything. */
    private fun openFromHome(t: Tab, step: () -> Unit) {
        coverForNewPage(t, behindHome(t))
        t.gecko.cut = HomeRule.Cut.NONE
        t.showHome = false
        attachContent(t)
        wakeFromHome(t)
        step()
    }

    /** The page that is really there under the Home screen of [t]: not the address that was on its way when Home was pressed (the engine still holds the page before it). [again]: that page is not known, and its address is asked for again. */
    private fun behindHome(t: Tab, again: Boolean = false): LeftHome {
        val g = t.gecko
        val under = if (g.cut == HomeRule.Cut.ADDRESS) g.underHome else null
        g.underHome = null
        return if (under != null) LeftHome(under.url, under.title, under.icon, under.cut, SystemClock.uptimeMillis(), error = under.error) else LeftHome(t.url, t.title, t.favicon, g.cut, SystemClock.uptimeMillis(), again, t.error)
    }

    private fun coverForNewPage(t: Tab, left: LeftHome) {
        t.gecko.leftHome = left
        if (restoringTab === t) hideRestoring("new-address")      // "bringing it back" with the old page's picture: that page is not wanted any more
        curtainUp(t, CurtainRule.Why.HOME)
    }

    private fun newPageShown(t: Tab, why: String) {
        t.gecko.leftHome = null
        if (why != "home") wakeNow(t)
        if (t !== curtainTab) return
        if (why != "drawn" && why != "painted" && why != "kept") { curtainDown(why); return }
        // the engine says "drawn" when it hands the picture over; the screen shows it one or two refreshes later, and the old page was still there for that long (film 2026-12-26: 1 of 14, a busy page)
        curtain.postOnAnimation { curtain.postOnAnimation { if (curtainTab === t && curtainWhy == CurtainRule.Why.HOME && t.gecko.leftHome == null) curtainDown(why) } }
    }

    /** The tab's address changed (called for every page that lands and for every place inside a page). */
    internal fun pageLanded(t: Tab) {
        val g = t.gecko
        wakeNow(t, landed = true)
        g.filledAt = 0L      // (the pictures that were asked for again belonged to the page before: Home must not stop a finished page for them)
        g.leftHome?.let { l ->
            val first = !l.cover.landed
            if (l.cover.located()) newPageShown(t, "landed")
            else if (first && t === curtainTab) { Io.main.removeCallbacks(curtainTimeout); Io.main.postDelayed(curtainTimeout, HomeExit.PAINT_WAIT_MS) }
        }
        if (t.loading && g.pageStartedAt < t.pendingNavAt && t.url.contains('#') && t.url.substringBefore('#') == t.prevUrl.substringBefore('#')) { t.loading = false; t.progress = 0; syncPageYield() }      // a place (#...) in the page that is there: nothing loads
        if (g.resting) {
            if (t === current && ProcessLife.uiVisible) t.session?.setPriorityHint(GeckoSession.PRIORITY_HIGH)      // (a page that lands may have a new process)
            val stoppedNow = SystemClock.uptimeMillis() - g.navStopAt < LeaveRule.STOP_ANSWER_WINDOW_MS
            if (t.loading || stoppedNow) t.session?.let { putToRest(it) }      // (stoppedNow: it lands although Home has just stopped it: its timers would go on behind Home)
            if (HomeRule.onLanded(t.loading, keepLoading(t)) == HomeRule.Cut.PAGE) { g.cut = HomeRule.Cut.PAGE; stopBehindHome(t); if (t === current) updateUi() }
            else if (!t.loading && g.cut == HomeRule.Cut.NONE && t.url == g.pageStartUrl && stoppedNow) g.cut = HomeRule.Cut.PAGE      // it landed in the same moment as our stop: nothing of it is there yet
        }
    }

    /** The load ended and no page has landed: it was a download, an empty answer, an address for another app, or Stop was pressed. Home comes back (the person was there), not the page behind it. */
    private fun nothingCame(t: Tab, left: LeftHome) {
        if (t.gecko.leftHome !== left || left.cover.landed || t.loading || t.error != null || !tabs.contains(t)) return
        if (HomeExit.mayStillCome(left.askedAt, t.gecko.pageStartedAt, SystemClock.uptimeMillis())) Io.main.postDelayed({ nothingCame(t, left) }, 500L)      // the app has asked once more (http instead of https, a direct address)
        else backToHome(t, left)
    }

    private fun backToHome(t: Tab, left: LeftHome) {
        t.gecko.leftHome = null
        if (t.loading) { stopLeaving(t, "home"); t.loading = false; t.progress = 0; syncPageYield() }
        t.error = left.error; t.upgradedFrom = null; t.upgradedTo = null
        if (t.gecko.handedAt < left.at) {                          // (the question of a download still needs its address: it puts the page's own back itself, leaveDownloadTab)
            t.pendingNav = null
            t.url = left.url; t.title = left.title; t.favicon = left.icon
        }
        t.topHost = UrlParts.hostOf(left.url); t.shields = Shields.effective(prefs, t.topHost); syncEngineProtection(t)
        t.gecko.cut = left.cut
        t.showHome = true
        if (t === current) attachContent(t)
        if (t === curtainTab) curtainDown("home")
        restBehindHome(t)
        updateUi(); scheduleSave()
    }

    /** NAV1: the engine answered our stop (see TabDelegates.onPageStop). If no page has started 4 s later (nothing was loaded after all), the tab stops showing "loading" the ordinary way. */
    internal fun navStopAnswered(t: Tab) {
        val stamp = t.gecko.navStopAt
        Io.main.postDelayed({
            if (t.gecko.navStopAt == stamp && t.gecko.pageStartedAt < stamp && t.loading && tabs.contains(t)) { t.loading = false; t.progress = 100; pageFinished(t, false); if (t === current) syncPageYield() }
        }, 4_000L)
    }

    /**
     * AUD10 F12: downloads are held to the page rate while the page IN FRONT loads. Only the page events of the tab in front set and cleared that, so a tab switch in the middle of a load, a stop the
     * app asked for, or a failed load left it on until the 30 s backstop. Now the tab in front decides whenever it changes or its load ends this way. (A removeCallbacks + postDelayed; nothing else.)
     */
    internal fun syncPageYield() = app.kestrel.browser.download.DownloadController.pageLoading(current?.loading == true)

    /**
     * NAV1: stops the page in front of [t] (the engine cancels what it still loads) right before the app asks the engine to load or step to another page. The two messages reach the engine in the order they were
     * sent. Counted (`nav.stop.<why>`) and said once per stop so the next upload shows how often it happened; no address is named, a private tab leaves nothing at all.
     */
    internal fun stopLeaving(t: Tab, why: String) {
        val s = t.session ?: return
        try { s.stop() } catch (e: Exception) { return }
        t.gecko.navStopAt = SystemClock.uptimeMillis()
        if (!t.isPrivateTab) { Health.count("nav.stop.$why"); Health.log("nav", "stop-before", "why=$why") }
    }

    private fun armBackPicture(t: Tab, delta: Int) {
        Io.main.removeCallbacks(backPictureShow); backTarget = null
        if (t !== current || t.session == null) return
        val st = t.gecko.state
        if (st == null) { Health.log("tabs", "back-arm", "no state"); return }
        // BK10: the copy of the history must describe the page on screen, or the picture of the wrong page would cover the right one (the engine's copy arrives a moment after a commit)
        if (!BackScrollRules.sameAddress(if (st.currentIndex in 0 until st.size) st[st.currentIndex].uri else null, t.url)) { Health.count("back.stale-state"); Health.log("tabs", "back-arm", "stale state (index ${st.currentIndex} of ${st.size}): no picture"); return }
        val i = st.currentIndex + delta
        if (i !in 0 until st.size) { Health.log("tabs", "back-arm", "index $i of ${st.size}"); return }
        val url = st[i].uri ?: return
        val pic = BackPictures.get(t.id, url)
        val savedY = t.scrollByUrl.get(url)
        val why = if (t.isPrivateTab) "" else backLab.notKeptWhy(url)
        val notKept = why.isNotEmpty()
        Health.log("tabs", "back-arm", "tab=${t.id} to=${if (t.isPrivateTab) "private tab" else UrlParts.hostOf(url)} picture=${pic != null} pictures=${BackPictures.size()} y=${savedY ?: -1} notKept=${why.ifEmpty { "no" }}")
        // a second Back within two seconds: the engine's history index has not moved yet, so the page this one leads to is not known from here - show nothing rather than the wrong picture
        val now = SystemClock.uptimeMillis()
        val rapid = now < backBusyUntil
        backBusyUntil = now + 2_000
        if (rapid) { if (restoringTab === t) hideRestoring("second-back"); return }
        // RX3-BK1: the lab counts the press (never for a private tab). The place itself is answered from the tab's memory when the page asks (backPlaceFor): it does not depend on this press having found its target
        if (!t.isPrivateTab) { backLab.press(now, url, delta > 0, savedY ?: -1); Io.main.removeCallbacks(backLabClose) }
        if (pic == null) return
        backTarget = BackArm(t, t.url, pic, savedY ?: 0)
        Io.main.postDelayed(backPictureShow, BackScrollRules.pictureDelayMs(notKept)) // a cache hit is done by then; a page that has to load shows its picture (at once when the engine cannot have kept it)
    }

    /** A navigation of the page in front is about to start (called before the engine loads [toUrl]): take its picture now, the way it is on screen, for a later Back. */
    internal fun leavingPage(tab: Tab, toUrl: String) {
        // Not required: that the page has finished loading. What is on screen when the user leaves is what Back should show (a page that is still loading, or keeps loading for ever, is the common case on a slow link).
        if (tab !== current || tab.isNewTab || tab.error != null || tab.showHome || !tab.url.startsWith("http")) { Health.log("tabs", "leave-skip", "loading=${tab.loading}"); return }
        if (BackPictures.keyOf(toUrl) == BackPictures.keyOf(tab.url)) return // a reload or a #fragment: the same page
        if (!tab.isPrivateTab) backLab.left(tab.url, tab.loading, tab.media.hasStream()) // RX3-BK2: whether the engine can have kept the page that is being left (still loading, a stream player, no-store)
        val now = SystemClock.uptimeMillis()
        if (now - lastLeaveShotAt < 1500) return // a chain of redirects or quick taps: one picture is enough
        lastLeaveShotAt = now
        Health.log("tabs", "leave-shot", "tab=${tab.id} from=${if (tab.isPrivateTab) "private tab" else UrlParts.hostOf(tab.url)}")
        // NAV1: the engine waits for the app's answer to onLoadRequest before it starts the next page, and the picture is a read-back from the compositor (a call that held the UI thread for seconds on a busy page): the
        // answer goes first and the picture is taken the moment this call has returned (the page on screen is still the old one: the next page cannot paint before its first byte has arrived).
        Io.main.post { captureThumb(tab, forBack = true) }
    }

    // ---------------------------------------------------------------- RX3-Y2: the YouTube ad skipper's numbers (youtube.js reports differences; never an address; private tabs are dropped before)
    private val adSkipStats = app.kestrel.core.media.AdSkipStats()
    /** RX3-G7: the same numbers from the script for video players other than YouTube (players.js sends w = "p"). */
    private val playerSkipStats = app.kestrel.core.media.AdSkipStats("Other players' ads")
    private fun onAdSkips(m: org.json.JSONObject) {
        val others = m.optString("w") == "p"
        (if (others) playerSkipStats else adSkipStats).add(m.optInt("a"), m.optInt("s"), m.optInt("c"), m.optInt("o"), m.optInt("d"), m.optInt("f"), m.optInt("g"), m.optString("r"))
        val tag = if (others) "playerads" else "ytads"
        Health.count("$tag.reports")
        Health.log(tag, "report", "ads=${m.optInt("a")} skipped=${m.optInt("s")} buttons=${m.optInt("c")} overlays=${m.optInt("o")} dialogs=${m.optInt("d")} jumps=${m.optInt("f")} gaveUp=${m.optInt("g")} ${m.optString("r")}".trim())
    }

    // ---------------------------------------------------------------- RX4-M0a: how real videos play (content.js reads getVideoPlaybackQuality every 15 s and sends the DIFFERENCE as numbers; private tabs are dropped before)
    private val videoQuality = app.kestrel.core.media.VideoQuality()
    /** ANS51e: the frames a film shown by Kestrel's own full-screen player showed and dropped (its page script reads `getVideoPlaybackQuality`): the old video finder never sees a film inside a shadow root, and "Real video" said "nothing played yet" for a film of a minute. */
    private fun filmLook(page: String, frames: Int, dropped: Int, seconds: Int, w: Int, h: Int) {
        val host = UrlParts.hostOf(page) ?: return
        videoQuality.add(host, frames, dropped, 0, seconds, w, h, SystemClock.uptimeMillis())
        Health.log("video", "quality", "$host frames=$frames dropped=$dropped corrupt=0 secs=$seconds ${w}x$h (the full-screen player)")
    }
    private fun onVideoQuality(m: org.json.JSONObject) {
        val host = UrlParts.hostOf(m.optString("p")) ?: return
        videoQuality.add(host, m.optInt("t"), m.optInt("d"), m.optInt("c"), m.optInt("s"), m.optInt("w"), m.optInt("h"), SystemClock.uptimeMillis())
        Health.log("video", "quality", "$host frames=${m.optInt("t")} dropped=${m.optInt("d")} corrupt=${m.optInt("c")} secs=${m.optInt("s")} ${m.optInt("w")}x${m.optInt("h")}")
    }

    // ---------------------------------------------------------------- RX4-M0e: the late screen updates of a scroll burst on a real page (only while the Settings switch is on; private tabs are dropped before)
    private val scrollGaps = app.kestrel.core.media.ScrollGaps()
    private fun onScrollGaps(m: org.json.JSONObject) {
        val host = UrlParts.hostOf(m.optString("p")) ?: return
        scrollGaps.add(host, m.optInt("n"), m.optInt("a"), m.optInt("b"), m.optInt("mx"))
        if (labBuild) Health.log("scroll", "burst", "host=$host n=${m.optInt("n")} a=${m.optInt("a")} b=${m.optInt("b")} mx=${m.optInt("mx")}") // the emulator lab reads these per page
    }

    /** LAB2: a DEBUG build (the emulator lab) asks every page for a page-health probe and mirrors it as one Health line. Never in a release build. */
    private val labBuild: Boolean by lazy { (applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0 }
    private fun onLabProbe(m: org.json.JSONObject) {
        if (!labBuild || pageIsPrivate(m.optString("p"))) return
        Health.log("probe", "page", "host=${m.optString("h").take(60)} t=${m.optInt("t")} im=${m.optInt("im")} ib=${m.optInt("ib")} iv=${m.optInt("iv")} fr=${m.optInt("fr")} vd=${m.optInt("vd")} vp=${m.optInt("vp")} h=${m.optInt("hh")} w=${m.optInt("ww")} iw=${m.optInt("iw")} sc=${m.optInt("sc")} nd=${m.optInt("nd")} rs=${m.optInt("rs")} rd=${m.optString("rd")}")
    }

    // ---------------------------------------------------------------- YS1: taps on a video player's bar (seekbar.js reports differences; never an address; private tabs are dropped before)
    private val seekStats = app.kestrel.core.media.SeekStats()
    /** VC1 (owner message 44): what Kestrel's own video bar (videobar.js) did on a page. Worker thread; never for a private tab, numbers only. */
    private fun onVideoBar(m: org.json.JSONObject) {
        if (pageIsPrivate(m.optString("p"))) return
        val e = m.optString("e")
        val a = m.optString("a")
        when (e) {
            "shown" -> Health.count("videobar.shown")
            "own" -> Health.count("videobar.pageHasControls")
            "deco" -> if (a.isNotEmpty()) Health.count("videoclips.deco.$a")      // PERF21: bar = a tap on a decorative clip got no bar; cap / off = a clip parked (too many / out of sight); back = it was played again
            "act" -> if (a.isNotEmpty()) Health.count("videobar.act.$a")
            "turn" -> { Health.count("turn.page.turns"); if (a.isNotEmpty()) Health.count("turn.page.$a") } // FB2: the page paused its videos for a turn of the screen and played them again (or left them: the person touched, or the page started them itself)
            else -> return
        }
        if (e != "deco") Health.log("videobar", e, if (e == "turn") "$a n=${m.optInt("n")}" else a)   // (the decorative-clip numbers are counters only: a page can send a few of them every second)
    }
    // ---- FB4 (owner message 47; lab run 43760546128 on the real engine): GeckoView sizes a page that goes full screen to the DISPLAY (1024 px) at the moment it enters, while the view between the system bars is 947 px, and
    // keeps that size until the view changes size again (a race between the engine's own full-screen resize and the app's relayout: some entries were right, the first one of a run was wrong): the page's own bottom controls were cut
    // off even with the bars kept, and a turn can leave the old height behind (the owner's third screenshot: a 575 px box in a 947 px view). The page (turn.js) tells the viewport it really got; when it is not the view's, the app gives
    // the engine a REAL size change (the view one pixel shorter for 120 ms), up to three times per full screen, and writes down what it saw.
    private var vpChecks = 0
    private var vpMismatches = 0
    private var vpResyncs = 0
    private var vpTries = 0
    private var vpLastResyncAt = 0L
    private var vpLast = "no full-screen page has told its size yet"
    private var vpIdleMatch = 0   // ROT2: the one report a page makes outside full screen: it was the view's size ...
    private var vpIdleMiss = 0    // ... or it was not (such a page is not waited for during a turn)
    private var vpIdleLast = ""
    private val vpUndo = Runnable { (geckoView.layoutParams as? FrameLayout.LayoutParams)?.let { if (it.bottomMargin != 0) { it.bottomMargin = 0; geckoView.layoutParams = it } } }

    /**
     * The tab a page's viewport report came from. Two tabs can hold the same address (lab run 43766649065: the same lab page opened again, a restored tab plus the same link): the FIRST one in the list is the wrong one
     * then, and the report of the full-screen page was credited to it and lost. So: the full-screen tab, else the tab in front, when their address is the page's; else the first tab with that address; else (review of
     * alpha53, a single-page site such as m.youtube.com or finance.yahoo.com: the address the extension knows is the one the page was LOADED with, the tab's address follows pushState, so they differ) the full-screen
     * or front tab of the same host. The report carries at most 300 characters of the address: both sides are cut the same way.
     */
    private fun tabOfReport(pageUrl: String): Tab? {
        val u = pageUrl.substringBefore('#').take(300)
        if (u.isEmpty()) return null
        fun same(t: Tab?) = t != null && t.url.substringBefore('#').take(300) == u
        (if (fullscreenOn) fullscreenTab?.takeIf { same(it) } else null)?.let { return it }
        current?.takeIf { same(it) }?.let { return it }
        tabs.firstOrNull { same(it) }?.let { return it }
        val host = UrlParts.hostOf(u) ?: return null
        fun sameHost(t: Tab?) = t != null && UrlParts.hostOf(t.url) == host
        return (if (fullscreenOn) fullscreenTab?.takeIf { sameHost(it) } else null) ?: current?.takeIf { sameHost(it) }
    }

    /** VP1: the page's report of a full-screen film or a tap on it (a Shields worker thread): the UI thread takes it, the ANSWER (what the controls want done) is read from the controller's queue right now. */
    private fun playerMessage(m: org.json.JSONObject): String {
        if (prefs.fsControls != 0) return "{\"on\":0}"                        // the person chose the page's own controls (Settings): the page script ends its session and gives the page its bar and its taps back
        Io.main.post { if (fullscreenOn && fullscreenTab != null && tabOfReport(m.optString("p")) === fullscreenTab) { player.onMessage(m); filmPicture(m) } }
        return if (::player.isInitialized) player.reply() else "{\"s\":0}"
    }

    /**
     * ANS51b (owner message 51: the tablet's Diagnostics said "full screen starts (video 0x0 ...)" for a film in a shadow root that the old video finder never sees, so Automatic turning did nothing and the owner turned the
     * tablet by hand twice): the film's picture size from the full-screen player's own report (its video element's size, 2.3 s into the full screen on the tablet) is what FS1 needs. Main thread.
     */
    private var filmPictureTold = false          // this full screen has had its first report (reset when a full screen begins: review of alpha56, a second film on the same page must turn too)
    private fun filmPicture(m: org.json.JSONObject) {
        if (m.optString("k") != "vst") return
        val t = fullscreenTab ?: return
        val w = m.optInt("w"); val h = m.optInt("h")
        if (w <= 0 || h <= 0) return
        val first = !filmPictureTold
        filmPictureTold = true
        t.gecko.pictureW = w; t.gecko.pictureH = h; t.gecko.picturePlayed = true      // the film that plays in full screen is the picture that counts (a stream that steps down to a smaller size keeps its shape)
        if (first) {
            if (!t.isPrivateTab) Health.log("fullscreen", "film-picture", "${w}x$h from the full-screen player's report")
            fullscreenPictureKnown()
        }
    }

    internal fun onPageViewport(m: org.json.JSONObject) {
        val tab = tabOfReport(m.optString("p")) ?: return
        val pw = m.optInt("w"); val ph = m.optInt("h")
        val vw = geckoView.width; val vh = geckoView.height
        if (pw <= 0 || ph <= 0 || vw <= 0 || vh <= 0) return
        val matches = Math.abs(pw - vw) <= 3 && Math.abs(ph - vh) <= 3
        // ROT2: the evidence that this page can say when it has a turn's new size: it reports and its viewport is the view's (a page whose viewport never is, in desktop mode or zoomed, is not waited for)
        if (matches) tab.gecko.vpOk = true else if (!turnSettler.turning) tab.gecko.vpOk = false
        val quiet = tab.isPrivateTab                                           // a private tab keeps no counter and no log line of its page (the numbers still drive the turn)
        if (!fullscreenOn || fullscreenTab !== tab) {                          // the rest is for the page that IS full screen
            if (!quiet) { if (matches) vpIdleMatch++ else { vpIdleMiss++; vpIdleLast = "page ${pw}x$ph, view ${vw}x$vh" } }
            return
        }
        if (!quiet) vpChecks++
        turnSettler.pageReported(matches)                                     // ROT2: a turn waits for this (the cover stays until the page has the new size)
        if (matches) {
            if (!quiet && (vpTries > 0 || vpLast.startsWith("no "))) Health.log("fullscreen", "viewport", "right: page ${pw}x$ph, view ${vw}x$vh")
            if (!quiet) vpLast = "right (page ${pw}x$ph = view ${vw}x$vh)"
            vpTries = 0
            return
        }
        if (!quiet) { vpMismatches++; vpLast = "WRONG (page ${pw}x$ph, view ${vw}x$vh)" + (if (turnSettler.turning) " while the screen turns" else "") }
        if (turnSettler.turning) return                                       // ROT2: the engine is still handing the turn's size to the page: the turn waits (and nudges once if it takes long)
        // the race the nudge cures leaves ONE axis wrong (the display height against the view's); a page whose viewport is off on both axes by more than a tenth (desktop mode, a page with no viewport meta: a
        // 980 px wide layout) is not that, and a size change would only flicker (review of alpha53)
        if (Math.abs(pw - vw) > vw / 10 && Math.abs(ph - vh) > vh / 10) { if (!quiet) Health.log("fullscreen", "viewport", "not the display race (both axes off): page ${pw}x$ph, view ${vw}x$vh"); return }
        val now = SystemClock.uptimeMillis()
        if (vpTries >= 3 || now - vpLastResyncAt < 1200L) { if (!quiet) Health.log("fullscreen", "viewport", "still wrong: page ${pw}x$ph, view ${vw}x$vh (tries $vpTries)"); return }
        vpTries++; vpLastResyncAt = now; if (!quiet) vpResyncs++
        if (!quiet) Health.log("fullscreen", "viewport", "mismatch: page ${pw}x$ph, view ${vw}x$vh: the engine is given a real size change (try $vpTries)")
        resyncEngineSize()
    }

    /** The view one pixel shorter for 120 ms, then as it was: the engine takes the size from the view when the view's size really changes. */
    private fun resyncEngineSize() {
        if (turnHolding) return                                                // ANS52a: the view is held at its old size for the turn's first frame; a size change now would be a second one
        val lp = geckoView.layoutParams as? FrameLayout.LayoutParams ?: return
        lp.bottomMargin = 1; geckoView.layoutParams = lp
        Io.main.removeCallbacks(vpUndo); Io.main.postDelayed(vpUndo, 120L)
    }

    private fun viewportLine() = "Full-screen page size (the engine sizes a page that goes full screen to the display; the page tells what it got): $vpChecks checks, $vpMismatches wrong, the engine was given a real size change $vpResyncs times; last: $vpLast; reports outside full screen: $vpIdleMatch were the view's size, $vpIdleMiss were not" + (if (vpIdleLast.isNotEmpty()) " (last: $vpIdleLast)" else "")

    private fun turnPageLine() = "Turning, the page's own pause (every video, also a muted one): ${Health.counter("turn.page.turns")} turns met by pages, videos played again ${Health.counter("turn.page.played")}, left paused ${Health.counter("turn.page.skipped")}, turns with nothing to pause ${Health.counter("turn.page.none")}"
    private fun videoBarLine(): String {
        val mode = listOf("Automatic", "always", "off")[prefs.videoControls]
        val acts = listOf("play", "pause", "seek", "mute", "full").joinToString(", ") { "$it ${Health.counter("videobar.act.$it")}" }
        return "Video controls ($mode): Kestrel's bar shown ${Health.counter("videobar.shown")} times, the page had controls of its own ${Health.counter("videobar.pageHasControls")} times; used: $acts"
    }
    private fun onSeekTaps(m: org.json.JSONObject) {
        seekStats.add(m.optInt("t"), m.optInt("s"), m.optInt("f"), m.optInt("o"), m.optString("r"), m.optInt("u"), m.optString("n"))
        Health.count("seekbar.reports")
        Health.log("seekbar", "report", "taps=${m.optInt("t")} page=${m.optInt("s")} ours=${m.optInt("f")} left=${m.optInt("o")} unknown=${m.optInt("u")} ${m.optString("r")} ${m.optString("n")}".trim())
    }

    // ---------------------------------------------------------------- RX3-BK1 / RX3-BK2: Back keeps the place (research/REVIEW-EXTERNAL-3.md section 3, research/BACK_SCROLL.md)
    /** What every Back / Forward press turned out to be (kept by the engine, loaded again from the cache or the network, time to the first paint, whether the place was reached). UI thread; never fed from a private tab. */
    private val backLab = BackLab { Health.log("back", "press", it) }
    private class BackCover(val tab: Tab, val savedY: Int) { var paintAt = 0L }
    private var backCover: BackCover? = null
    private val backCheckTick = Runnable { backCheck("tick") }
    private val backLabClose = Runnable { backLab.finish(SystemClock.uptimeMillis()) }

    /** The back picture is up and the page painted: it goes once the page is at the place it was left at (1.5 s after the paint at the latest). */
    private fun backPainted(why: String = "paint") {
        val c = backCover ?: return
        if (c.paintAt == 0L) c.paintAt = SystemClock.uptimeMillis()
        backCheck(why)
    }

    private fun backCheck(why: String) {
        val c = backCover ?: return
        val painted = c.paintAt != 0L
        val since = if (painted) SystemClock.uptimeMillis() - c.paintAt else 0L
        if (BackScrollRules.coverGoes(painted, c.savedY, c.tab.scrollY, since)) { hideRestoring("back-$why y=${c.tab.scrollY}/${c.savedY} after=${since}ms"); return }
        if (painted) { Io.main.removeCallbacks(backCheckTick); Io.main.postDelayed(backCheckTick, maxOf(50L, LastLookRules.AFTER_PAINT_MS - since)) } // the engine may paint before it has scrolled: look again at the latest 1500 ms after the paint
    }

    /**
     * A page the engine loaded again for a history move (its content script asks only then) asks where the owner left it (worker thread): the place this tab's memory holds for the page's own address, as text,
     * or "" when it holds none (then the engine's own place stands). It does not depend on the app's copy of the engine's history, which can lag behind a quick Back.
     */
    private fun backPlaceFor(page: String, account: String?): String {
        var y = -1
        try { for (t in tabs.toTypedArray()) { if (t.account != account) continue; val p = t.scrollByUrl.get(page) ?: -1; if (p > 0) { y = p; break } } } catch (e: Exception) { /* the list changed under us: no answer, the engine's own place stands */ }
        if (y > 0) Health.count("back.pull")
        return if (y > 0) y.toString() else ""
    }

    /** The engine committed [url] in the tab (UI thread): the first sighting of the target's address after a press is the lab's "address showed" time. */
    internal fun backLocated(url: String) { if (backLab.openKey() == BackScrollRules.keyOf(url)) backLab.located(SystemClock.uptimeMillis()) }

    /** The content script of the page in front reported a Back / Forward show (UI thread). */
    private fun onBackShown(page: String, kept: Boolean, navType: String, transfer: Long, y: Int, cut: Int) {
        if (kept && cut == 1) current?.let { c ->      // LV1: only pictures were missing: it asks for them itself, now (filledAt: pressing Home stops that, too)
            val key = BackScrollRules.keyOf(page); c.gecko.stoppedPages.remove(key); if (BackScrollRules.keyOf(c.url) == key) c.gecko.filledAt = SystemClock.uptimeMillis()
        }
        if (kept && cut >= 2) current?.let { c ->      // LV1: it was left in the middle: the rest is loaded now, when the app had stopped it (cut 2) or when only half of its text is there (cut 3: never left standing, whoever stopped it)
            val key = BackScrollRules.keyOf(page); val here = BackScrollRules.keyOf(c.url) == key; val stopped = here && (c.gecko.stoppedPages.remove(key) || c.gecko.wholeKey == key && SystemClock.uptimeMillis() - c.gecko.wholeAt < WHOLE_WORD_MS); c.gecko.wholeKey = ""; val go = here && (stopped || cut == 3) && !answersForm(c.url) && NetworkMonitor.state != NetworkMonitor.State.OFFLINE
            Health.log("tabs", "back-unfinished", "tab=${c.id} cut=$cut here=$here stopped=$stopped again=$go"); if (go) c.session?.reload()
        }
        // the engine's cache restored the page: it is up and at its exact place, and a picture put up for it (the guess "cannot have been kept" was wrong) goes at once. A kept page has no first paint to wait for
        if (kept) current?.let { c -> if (c.gecko.leftHome?.cover?.landed == true && BackScrollRules.keyOf(c.url) == BackScrollRules.keyOf(page)) newPageShown(c, "kept") }      // LV1: Forward from Home to a page the engine kept: it has no first paint
        if (kept) backCover?.let { c -> if (BackScrollRules.keyOf(c.tab.url) == BackScrollRules.keyOf(page)) hideRestoring("back-kept") }
        if (backLab.openKey() != BackScrollRules.keyOf(page)) return
        backLab.pageshow(SystemClock.uptimeMillis(), page, kept, navType, transfer, y)
        Io.main.removeCallbacks(backLabClose); Io.main.postDelayed(backLabClose, BackLab.CLOSE_AFTER_MS)
    }

    private fun hasLiveChild(t: Tab) = tabs.any { it.parentId == t.id && it.session != null }

    /** PDL1: this tab's page handed a download over with its own stream (Proton Drive's service worker, a blob: file) and that download is still running: putting the tab to sleep would close the page and cut the file. */
    private fun feedsDownload(t: Tab): Boolean {
        if (t.gecko.handedAt == 0L) return false
        if (DownloadController.handedRunning() || SystemClock.uptimeMillis() - t.gecko.handedAt < 60_000L) return true // a minute of grace: the job starts a moment after the page handed the stream over
        t.gecko.handedAt = 0L
        return false
    }

    private fun detach(v: View) { (v.parent as? ViewGroup)?.removeView(v) }

    private fun updateNeonCover() {
        Neon.covered(listOf<View?>(downloadsView, diagView, settingsView, listPanel, clearPanel).any { it != null && it.parent === root })
    }

    /**
     * How many tabs keep a live engine session right now: follows the memory the kernel reports as available (2 to 8; core LiveBudget, tests in LiveBudgetTest) unless the
     * owner fixed a number in Settings > Tabs kept ready. The old rule was "2 on a low-RAM device", which made every third tab a reload.
     */
    private fun liveBudget(): Int {
        val am = getSystemService(ActivityManager::class.java)
        val mi = ActivityManager.MemoryInfo()
        try { am?.getMemoryInfo(mi) } catch (e: Exception) { /* keep the zeros */ }
        val avail = Health.memAvailableMb().let { if (it >= 0) it else if (mi.availMem > 0) (mi.availMem shr 20).toInt() else -1 }
        return LiveBudget.memoryLimit(avail, am?.isLowRamDevice != false, mi.lowMemory)   // PERF24: the memory rule only (all live tabs); the Settings number limits the regular tabs in enforceLiveLimit
    }

    /** Keep at most [max] live engine sessions: the least recently used others are hibernated (the tab in front and any tab with a live pop-up child never are). */
    private fun enforceLiveLimit(max: Int = liveBudget()) {
        val live = tabs.filter { it.session != null }
        // PERF24: the owner's number limits the REGULAR tabs, the memory rule (max) all live tabs; the cheapest tab to bring back sleeps first, a heavy page last (core LiveBudget.sleepPlan; never a private tab: its logins would go, ANS58c)
        val plan = LiveBudget.sleepPlan(live.map { LiveBudget.SleepCand(it.id, it.lastActive, it === current, hasLiveChild(it) || feedsDownload(it), it.isPrivateTab, it.reloadMs) }, max, LiveBudget.regularCap(prefs.tabsKeptCount))
        var count = live.size
        for (id in plan) {
            val t = live.firstOrNull { it.id == id } ?: continue
            Health.count("tabs.hibernate"); Health.log("tabs", "hibernate", "tab=${t.id} live=$count max=$max regular=${live.count { !it.isPrivateTab }}/${LiveBudget.regularCap(prefs.tabsKeptCount).coerceAtMost(99)} reload=${t.reloadMs}ms avail=${Health.memAvailableMb()}MB")
            hibernate(t)
            count--
        }
    }

    /** Free a tab's engine session but keep what is needed to bring it back (session state with its history, or at least its URL). */
    private fun hibernate(tab: Tab) {
        val s = tab.session ?: return
        if (tab.isPrivateTab) { Health.count("tabs.privateKept"); Health.log("tabs", "private-kept", "a private tab is not put to sleep: the engine would forget its logins"); return }   // ANS58c (owner message 58)
        endFullScreenOf(tab, "the tab was put to sleep")
        if (::inline.isInitialized && inline.tabOrNull === tab) inline.stop("the tab was put to sleep")
        BackPictures.dropTab(tab.id)
        if (geckoView.session === s) geckoView.releaseSession()
        try { s.close() } catch (e: Exception) { /* already gone */ }
        if (addressNotThereYet(tab)) tab.gecko.state = null
        tab.session = null
        if (tab.gecko.state == null && tab.url.isNotEmpty()) tab.pendingLoad = tab.url
    }

    /** LV1: the engine's saved state still describes the page before the one that was asked for. */
    private fun addressNotThereYet(t: Tab) = t.gecko.cut == HomeRule.Cut.ADDRESS || t.gecko.leftHome?.cover?.landed == false

    /** A page opened a window (window.open / target=_blank): a new tab whose session the engine opens itself. */
    internal fun newPopupSession(opener: Tab, uri: String): GeckoSession {
        val t = newTabInternal(opener, opener.isPrivateTab)
        t.url = if (uri.isBlank()) "about:blank" else uri
        t.openerHost = opener.topHost
        val s = createSession(t)
        t.session = s
        t.shields = Shields.effective(prefs, UrlParts.hostOf(t.url)) // the engine loads the new page by itself: its Shields (and Firefox's own protection with them) follow the address it was opened with
        syncEngineProtection(t)
        Io.main.postDelayed({ if (tabs.contains(t)) show(t) }, 60) // after the engine has opened the new session
        return s
    }

    /** The page itself asked to be closed (window.close). */
    internal fun closeTab(tab: Tab) { Io.main.post { closePage(tab) } }

    /** Closes the tab, with the pages of every account that was used in it (ACC1): after that none of them has a process any more. */
    private fun doCloseTab(tab: Tab) {
        if (tab.group != 0L && !tab.behind) for (x in AccountPages.pagesOf(tabs, tab)) if (x !== tab) closePage(x)
        closePage(tab)
    }

    private fun closePage(tab: Tab) {
        val idx = tabs.indexOf(tab)
        if (idx < 0) return
        endFullScreenOf(tab, "the tab was closed")
        video.clearTab(tab)                                                      // RVW1 P7: what the video finder learned for this tab (the playlists' text among it, 0.3-3 MB for a tab that opened "Save video") went with the tab only when the process died
        tabs.removeAt(idx)
        val inTab = AccountPages.closed(tabs, tab)                               // ACC1: another account's page of the same tab takes its place
        app.kestrel.browser.diag.PageTimes.forget(tab)                           // CF2-F2
        syncPrivateAnchor()                                                      // ANS58c: the last private tab is gone: the anchor goes too
        if (tab === restoringTab) hideRestoring("closed")
        if (tab === curtainTab) curtainDown("closed")
        tab.thumb = null
        val appCtx = applicationContext
        BackPictures.dropTab(tab.id)
        Io.exec { ThumbStore.delete(appCtx, tab.id); TabStateStore.delete(appCtx, tab.id); LastLook.delete(appCtx, tab.id) }
        tab.session?.let { s -> if (geckoView.session === s) geckoView.releaseSession(); try { s.close() } catch (e: Exception) { /* ignore */ } }
        tab.session = null
        if (current === tab) {
            val next = inTab ?: tabs.firstOrNull { it.id == tab.parentId } ?: (tabs.getOrNull(idx) ?: tabs.getOrNull(idx - 1))?.let { AccountPages.frontOf(tabs, it) }
            if (next == null) show(newTabInternal()) else show(next)
        } else updateUi()
        scheduleSave()
    }

    private fun showNewTabPage(tab: Tab) {
        endFullScreenOf(tab, "the tab went back to the new tab page")
        if (tab.group != 0L) for (x in AccountPages.pagesOf(tabs, tab)) if (x !== tab) closePage(x)      // ACC1: an emptied tab is a new tab again: one page, the ordinary login
        tab.gecko.stateJson = null; tab.gecko.stateWritten = null; tab.gecko.stateWrittenUrl = null
        val appCtx = applicationContext; val tid = tab.id
        Io.exec { TabStateStore.delete(appCtx, tid); LastLook.delete(appCtx, tid) }
        tab.session?.let { s -> if (geckoView.session === s) geckoView.releaseSession(); try { s.close() } catch (e: Exception) { /* ignore */ } }
        tab.session = null
        if (tab.account != null) { video.clearTab(tab); tab.account = null }     // ACC1: (what was found on the account's page goes with it)
        tab.gecko.state = null
        tab.url = ""; tab.title = ""; tab.error = null; tab.pendingLoad = null; tab.loading = false; tab.progress = 0; tab.showHome = false
        if (current === tab) { attachContent(tab); updateUi() }
        scheduleSave()
    }

    // ================================================================== navigation

    private fun navigate(tab: Tab, input: String) {
        app.kestrel.core.media.CopiedLink.parse(input)?.let { (url, note) -> if (video.openCopied(tab, url, note) { page -> navigateTo(pageForAddress(tab, page), page) }) return }      // DLK1: a link from the copy symbol in Save video
        when (val r = Omnibox.resolve(input, prefs.searchTemplate)) {
            is Nav.Go -> if (r.url == "about:blank") showNewTabPage(tab) else navigateTo(pageForAddress(tab, r.url), r.url)
            is Nav.Search -> navigateTo(pageForAddress(tab, r.url), r.url)
            is Nav.Rejected -> toast(r.reason)
            Nav.Empty -> {}
        }
    }

    private fun navigateTo(tab: Tab, url: String, savedCopy: Boolean = false) {
        // Single choke point for every way a URL reaches a tab (omnibox, links, menus, intents, session): only web pages. Long-press menus feed
        // page-controlled text (javascript:, data:, file:///android_asset/...) in here, which the omnibox allow-list never saw.
        if (!NavPolicy.isWebUrl(url)) { toast("Can't open that kind of address"); return }
        val prep = NavPolicy.prepare(prefs, url, tab)
        loadUrl(tab, prep.url, prep.upgradedFrom, savedCopy)
    }

    /** [savedCopy]: load from the HTTP cache only (the flag is per navigation, so any other navigation clears it). */
    private fun loadUrl(tab: Tab, url: String, upgradedFrom: String?, savedCopy: Boolean = false, again: Boolean = false) {
        val stopOld = LeaveRule.stopBeforeAddress(tab.session != null, tab.loading)   // NAV1: read BEFORE this load marks the tab as loading
        // LV1: opened from the Home screen, or typed while the page opened from there is still on its way: which page is under the cover
        val fromHome = tab === current && tab.showHome
        val waiting = tab.gecko.leftHome
        val left = when {
            tab !== current || tab.session == null -> null
            fromHome -> behindHome(tab, again)
            waiting == null -> null
            waiting.cover.landed -> LeftHome(tab.url, tab.title, tab.favicon, HomeRule.Cut.PAGE, SystemClock.uptimeMillis())
            else -> LeftHome(waiting.url, waiting.title, waiting.icon, waiting.cut, SystemClock.uptimeMillis(), error = waiting.error)
        }
        if (stopOld) noteStopped(tab)
        tab.gecko.cut = HomeRule.Cut.NONE
        tab.savedCopyOnce = savedCopy
        tab.prevUrl = tab.url
        tab.pendingNav = url
        tab.pendingNavAt = SystemClock.uptimeMillis()
        tab.showHome = false
        tab.error = null
        tab.pendingLoad = null
        tab.gecko.state = null
        tab.upgradedFrom = upgradedFrom
        tab.upgradedTo = if (upgradedFrom != null) url else null
        tab.url = url
        tab.title = ""
        tab.favicon = null
        tab.loading = true
        tab.progress = 5
        tab.imagesAllowedOnce = false
        val host = UrlParts.hostOf(url)
        tab.topHost = host
        tab.shields = Shields.effective(prefs, host)
        tab.resetPageCounters()
        video.clearTab(tab, url)
        val s = ensureSession(tab, cover = false) // the address typed now replaces whatever the tab held: no preview of the old page
        syncEngineProtection(tab)
        left?.let { it.asked = url; it.askedAt = SystemClock.uptimeMillis() }
        val askEngine = {
            if (stopOld) stopLeaving(tab, "address")   // NAV1: the page that was still loading stops first; the engine gets both messages in this order
            // LV1: the page behind Home goes on resting until the next one is here (wakeNow), and is kept for Back all the same: the helper releases its timers inside the engine's own load step (child2.sys.mjs). Without the
            // helper (the first seconds of a run) it is woken as before, but only AFTER the load is asked for: a page that is woken before it has its scripts running at the very moment the engine hears of the new address;
            // they are killed there, and such a page is not kept (half of the tries in the lab).
            s.loadUri(url)
            if (tab === current && app.kestrel.browser.web.InstantBack.mode(prefs.instantBack) == 2) wakeWhenLanded(tab) else wakeFromHome(tab)
        }
        val ready = current !== tab || geckoView.session === s
        if (ready) askEngine()                         // LV1: the engine is asked first, the screen follows in the same step (nothing is drawn in between)
        if (left != null && tab.error == null) coverForNewPage(tab, left) else if (fromHome && restoringTab === tab) hideRestoring("new-address")
        if (current === tab) attachContent(tab)
        if (!ready) askEngine()
        updateUi()
    }

    private fun retry(tab: Tab) {
        val target = when (val e = tab.error) {
            is ErrorScreen.Network -> e.failingUrl
            is ErrorScreen.Crashed -> e.url
            is ErrorScreen.HttpsUnavailable -> e.httpUrl
            is ErrorScreen.Dangerous -> e.url
            is ErrorScreen.Ssl -> e.url
            null -> tab.url
        }
        tab.error = null
        tab.cacheFirstOnce = false
        if (target.isNotEmpty()) navigateTo(tab, target) // clears savedCopyOnce via loadUrl
    }

    private fun urlFromIntent(i: Intent?): String? = try { urlFromIntentUnchecked(i) } catch (e: Exception) { null } // exported activity: a hostile extra (bad Parcelable) must not crash it

    private fun urlFromIntentUnchecked(i: Intent?): String? {
        i ?: return null
        return when (i.action) {
            Intent.ACTION_VIEW -> i.dataString?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
            Intent.ACTION_WEB_SEARCH -> i.getStringExtra(SearchManager.QUERY)?.takeIf { it.isNotBlank() }?.let { Omnibox.searchUrl(it, prefs.searchTemplate) }
            Intent.ACTION_SEND -> i.getStringExtra(Intent.EXTRA_TEXT)?.let { text ->
                when (val r = Omnibox.resolve(text.trim().take(2000), prefs.searchTemplate)) { is Nav.Go -> r.url; is Nav.Search -> r.url; else -> null }
            }
            else -> null
        }?.takeIf { it != "about:blank" }
    }

    // ================================================================== toolbar callbacks

    override fun onBack() { if (!handleBack()) moveTaskToBack(true) }
    override fun onForward() { current?.let { goForward(it) } }

    /** Home button: the black Home screen over the current page (the page stays alive underneath; Back returns to it). Tapped again: start typing. */
    override fun onHome() {
        val t = current ?: return
        if (homeShown(t)) { focusUrlBar(); return }
        hideKeyboard()
        t.showHome = true
        attachContent(t)
        silenceStrays() // SND1: the page stays alive underneath the Home screen, but nobody is looking at it: its video must not go on making sound
        t.gecko.underHome = t.gecko.leftHome?.takeIf { !it.cover.landed && t.error == null }      // LV1: the page opened from Home had not come yet: the one behind it is still there
        if (t.gecko.leftHome != null) newPageShown(t, "home")
        restBehindHome(t) // LV1: and it neither loads nor computes
        updateUi()
        scheduleSave() // AQ1: the session file says "on Home" at once, not only when the app next goes to the background
    }

    /** The + button opens a tab of the CURRENT kind: private mode stays private until you pick a regular tab in the tab list. */
    override fun onNewTab() { newTabAndShow(isPrivate) }

    // ---- pull down to refresh (the finger tracking lives in KestrelGeckoView; here: the chip, the arming distance and the reload)
    private var pullArmed = false
    private val pullListener = object : KestrelGeckoView.PullListener {
        override fun pullStart() { pullArmed = false }
        override fun pullMove(dyPx: Float) {
            val arm = pullChip.context.dpf(PULL_ARM_DP)
            val travel = minOf(dyPx * 0.6f, pullChip.context.dpf(PULL_MAX_DP)) // the chip follows at 60 % of the finger: a pull has weight
            val armed = travel >= arm
            if (armed && !pullArmed) pullChip.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
            pullArmed = armed
            pullChip.pull(travel, travel / arm, armed)
        }
        override fun pullEnd(released: Boolean) {
            val fire = released && pullArmed
            pullArmed = false
            pullChip.hide()
            if (fire) pullRefresh()
        }
    }

    /**
     * Menu > Reload without cache (research/DORABY.md): the page AND every file it uses are fetched from the network again. The answer to "this site is half empty here and fine elsewhere" when a stale or
     * damaged cached file (the disk cache keeps files for months) or one bad answer from a CDN is the cause; the Page report in Diagnostics says which file failed.
     */
    private fun reloadFresh() {
        val t = current ?: return
        val s = t.session
        if (s == null || t.error != null) { retry(t); return }
        t.loading = true; updateUi()
        s.reload(org.mozilla.geckoview.GeckoSession.LOAD_FLAGS_BYPASS_CACHE)
        Toast.makeText(this, "Reloading without the cache", Toast.LENGTH_SHORT).show()
    }

    private fun pullRefresh() {
        val t = current ?: return
        Health.log("pull", "refresh", Health.where(t.isPrivateTab, t.url, 60)); Health.count("pull.refresh")
        if (t.error != null) retry(t) else t.session?.reload()
    }

    override fun onReloadOrStop() {
        val t = current ?: return
        if (t.error != null) { retry(t); return }
        val s = t.session ?: return
        if (t.loading) {
            s.stop(); t.loading = false; t.progress = 0; t.pendingNav = null; updateUi()
            t.gecko.leftHome?.let { left -> Io.main.postDelayed({ nothingCame(t, left) }, HomeExit.NOTHING_CAME_MS) }      // LV1: Stop before the page opened from Home has come: Home again
        } else s.reload()
    }

    override fun onShields(anchor: View) {
        val t = current ?: return
        val host = t.topHost ?: UrlParts.hostOf(t.url) ?: return
        hideKeyboard()
        shieldsPanel().showIn(sheet, host, t, prefs.globalShields())
    }

    private fun onShieldsChanged(host: String) {
        for (t in tabs) {
            if ((t.topHost ?: UrlParts.hostOf(t.url)) == host) {
                t.shields = Shields.effective(prefs, host)
                syncEngineProtection(t) // BEFORE the reload: Firefox's own protection follows the site's Shields too
                if (t === current) t.session?.reload()
            }
        }
        updateUi()
    }

    override fun onTabs() {
        hideKeyboard()
        if (::inline.isInitialized) inline.stop("the tab list opened")      // ANS55f
        val cur = current
        tabGrid.visibility = View.VISIBLE
        tabGrid.open(frontTabs(), cur)
        // fresh preview of the page in front (the others keep the one taken when they were last in front); previews of restored tabs come from the cache directory
        if (cur != null) captureThumb(cur)
        if (cur != null && cur.homeOverPage) tabGrid.homePreview(cur, homeSnapshot()) // the tab is on the Home screen: its card shows Home, not the page behind it
        val appCtx = applicationContext
        val missing = frontTabs().filter { it.thumb == null && !it.isPrivateTab && !it.isNewTab }
        if (missing.isNotEmpty()) Io.fast { for (t in missing) { val shownFor = t.url; val b = ThumbStore.load(appCtx, t.id, shownFor); if (b != null) Io.ui { if (t.thumb == null && t.url == shownFor) { t.thumb = b; t.thumbPage = ThumbRule.pageOf(shownFor); t.thumbAt = SystemClock.uptimeMillis(); tabGrid.thumbChanged(t) } } } }
    }

    private fun hideTabGrid() { tabGrid.visibility = View.GONE; applyPrivacyFlags() }

    /** The Home screen drawn into a small picture (about 240 px wide, like the page previews) for the tab grid; null when it is not laid out. Memory only: never written to disk. */
    private fun homeSnapshot(): android.graphics.Bitmap? = try {
        val w = home.width; val h = home.height
        if (w <= 0 || h <= 0 || home.visibility != View.VISIBLE) null else {
            val outW = 240; val scale = outW / w.toFloat(); val outH = (h * scale).toInt().coerceAtLeast(1)
            val b = android.graphics.Bitmap.createBitmap(outW, outH, android.graphics.Bitmap.Config.RGB_565)
            val c = android.graphics.Canvas(b)
            c.drawColor(if (Looks.first) android.graphics.Color.BLACK else pal.windowBg); c.scale(scale, scale); home.draw(c)
            b
        }
    } catch (e: Throwable) { null }

    private var readBackBlockedUntil = 0L

    /**
     * The one place that calls `GeckoView.capturePixels()` (RX4 lab finding: it is a synchronous call into the compositor that held the UI thread for 2 s and, on a starved emulator, for 20 s). The time the call takes
     * is measured; after a slow one nothing is read back for a while ([LastLookRules.readBackBackoffMs]) except for the tab grid ([force]). null = skipped.
     */
    private fun readBack(why: String, force: Boolean = false): GeckoResult<android.graphics.Bitmap>? {
        val t0 = SystemClock.uptimeMillis()
        val priv = current?.isPrivateTab == true // RV9: a private tab keeps no counters and no log lines
        if (!force && t0 < readBackBlockedUntil) { if (!priv) Health.count("look.readBackSkipped"); return null }
        val r = geckoView.capturePixels()
        val took = SystemClock.uptimeMillis() - t0
        if (!priv) { Health.count("look.readBack"); if (took >= 15) Health.log("look", "read-back", "$why ${took}ms") } // LAB4b: lab run 44017705030 measured 38 of them at 1-10 ms (median 2 ms): only the 15 ms and slower ones get a line, all of them are counted
        val back = LastLookRules.readBackBackoffMs(took)
        if (back > 0) { readBackBlockedUntil = t0 + took + back; if (!priv) { Health.count("look.readBackSlow"); Health.log("look", "slow-read-back", "$why took ${took} ms: no more read-backs for ${back / 1000} s") } }
        return r
    }

    /**
     * Snapshot the page in front for the tab grid: a GPU read-back (not a screenshot, so it also works under FLAG_SECURE), scaled down on the IO thread.
     * Only for a page that is really on screen - not the Home screen, an error screen or a page that is still loading.
     */
    private fun captureThumb(tab: Tab, forBack: Boolean = false) {
        if (tab !== current || homeShown(tab) || tab.error != null || tab.session == null || geckoView.session !== tab.session) return
        val appCtx = applicationContext
        val leftUrl = tab.url // the address the picture belongs to (the tab may already show another one when the capture arrives)
        val takenFor = ThumbRule.pageOf(leftUrl)         // TP1: the page this picture is for, and which load it was asked in
        val loadThen = tab.gecko.pageStartedAt
        try {
            (readBack("thumb", force = tabGrid.visibility == View.VISIBLE) ?: return).accept({ full ->
                val lane: (() -> Unit) -> Unit = if (tabGrid.visibility == View.VISIBLE) Io::fast else Io::exec // the grid is open: the user is waiting for this preview
                if (full != null) lane {
                    val both = if (forBack) ThumbStore.shrinkWithPicture(full) else null // one capture, two sizes
                    val small = if (both != null) both.first else ThumbStore.shrink(full)
                    val picture = both?.second
                    if (picture != null) BackPictures.put(tab.id, leftUrl, picture)
                    if (forBack) Health.log("tabs", "leave-shot-done", "picture=${picture != null}")
                    if (small != null) Io.ui {
                        // TP1: kept only if the tab is STILL on the page it was asked for, no new load started meanwhile and the page has settled; otherwise it is another page's picture
                        if (ThumbRule.accept(takenFor, tab.url, loadThen, tab.gecko.pageStartedAt, tab.loading)) {
                            tab.thumb = small; tab.thumbPage = takenFor; tab.thumbAt = SystemClock.uptimeMillis(); ThumbStore.trim(tabs, tab)
                            if (!tab.isPrivateTab) Io.exec { ThumbStore.save(appCtx, tab.id, small, takenFor) }
                            if (tabGrid.visibility == View.VISIBLE) tabGrid.thumbChanged(tab)
                        } else { Health.count("tabs.thumb.dropped"); Health.log("tabs", "thumb-dropped", "tab=${tab.id} moved=${ThumbRule.pageOf(tab.url) != takenFor} loading=${tab.loading}") }
                    }
                }
            }, { _ -> /* the surface was not ready: keep the previous preview */ })
        } catch (e: Throwable) { /* no session attached right now */ }
    }

    override fun onSubmit(text: String) {
        hideSuggestions(); clearUrlFocus()
        current?.let { navigate(it, text) }
    }

    // ---- typing in the address field / the Home field

    /** The Home screen is showing (new tab, or the Home button was pressed): its big field is the one to type in. */
    private fun homeShown(t: Tab? = current): Boolean = t != null && (t.isNewTab || t.showHome)
    /** ANS53e: the Home screen is what the owner sees for this tab (a new tab, or the Home button over a page that is still alive underneath): nothing of that page is on offer then. */
    internal fun onHomeScreen(t: Tab?): Boolean = homeShown(t)
    private val activeField: EditText get() = if (homeShown()) home.field else dock.urlField
    private fun typing(): Boolean = dock.urlField.hasFocus() || home.field.hasFocus()

    /** True while an address field has (or just had) the keyboard: the keyboard's insets must not shrink the page then (API 30+ sends them whatever the soft-input mode). */
    @Volatile private var urlTyping = false

    /** While the address bar is being typed in, the page view must NOT resize under the keyboard (compositor resize while typing = the freeze race); pages keep adjustResize. */
    private fun setUrlTypingMode(on: Boolean) {
        val lp = window.attributes
        val want = if (on) WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING else WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        if ((lp.softInputMode and WindowManager.LayoutParams.SOFT_INPUT_MASK_ADJUST) != want) {
            window.setSoftInputMode((lp.softInputMode and WindowManager.LayoutParams.SOFT_INPUT_MASK_ADJUST.inv()) or want)
            Health.log("win", "typing-mode", on.toString())
            if (!on) flushAddressTyping()
        }
        if (urlTyping != on) { urlTyping = on; if (Build.VERSION.SDK_INT >= 30) root.requestApplyInsets() }
    }

    /**
     * PERF3c (owner 2026-11-22: "typing is very laggy"): the app's side of the typing probe. Address bar and Home field: from every text change to the next frame the UI thread starts; the account is logged once when the typing is over
     * (`win typing-address`). Page fields: how long typed characters waited before the page saw them (the extension's `typ`, numbers only, `win typing-page`). No text, no address, nothing from a private tab.
     */
    private val addressTyping = app.kestrel.core.diag.TypingLatency()
    private val typingWatcher = object : android.text.TextWatcher {
        override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
        override fun afterTextChanged(s: android.text.Editable?) {}
        override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) {
            if (current?.isPrivateTab == true) return
            val t0 = SystemClock.uptimeMillis()
            android.view.Choreographer.getInstance().postFrameCallback { addressTyping.add(SystemClock.uptimeMillis() - t0) }
        }
    }
    private fun flushAddressTyping() { addressTyping.take()?.let { Health.log("win", "typing-address", it) } }
    /**
     * PERF10c (owner 2026-11-22: "I can't attach photos to claude.ai"): what the PAGE received when a file input changed (pagetime.js, checked by background.js): ONE `filepick page-got` line (type and size of the page's File, its first bytes,
     * whether the picture decodes, whether a canvas can draw and re-encode it) and the Diagnostics sentence. Numbers and fixed words only. Never for a private tab, never while one exists (PV1).
     */
    private fun onFileCheck(m: org.json.JSONObject) {
        val page = m.optString("p")
        if (page.isEmpty() || pageIsPrivate(page) || PrivateGuard.active()) return
        val arr = m.optJSONArray("a")
        val files = ArrayList<app.kestrel.core.prompt.FilePickFacts.PageGot>()
        if (arr != null) for (i in 0 until minOf(arr.length(), 3)) arr.optJSONObject(i)?.let { e ->
            files.add(app.kestrel.core.prompt.FilePickFacts.PageGot(e.optString("t"), e.optLong("kb", -1L), e.optString("mg"), e.optInt("dec"), e.optInt("w"), e.optInt("h"), e.optInt("px"), e.optInt("enc"), e.optLong("ek"), e.optLong("ms")))
        }
        Io.main.post {
            val tab = tabForPage(page, ShieldsBridge.account(m)) ?: return@post
            val host = tab.topHost ?: return@post
            if (tab.isPrivateTab || PrivateGuard.active()) return@post
            if (files.isEmpty()) { Health.log("filepick", "page-seen", "host=$host n=${m.optInt("n", 0)} (the page received a file; its test is still running)"); return@post }   // the beacon
            Health.log("filepick", "page-got", app.kestrel.core.prompt.FilePickFacts.pageLine(host, m.optInt("n", files.size), files))
            filePicks.pageGot(app.kestrel.core.prompt.FilePickFacts.pageVerdict(files[0]))
        }
    }

    private fun onTypingWait(m: org.json.JSONObject) {
        val page = m.optString("p")
        if (page.isEmpty() || pageIsPrivate(page) || PrivateGuard.active()) return
        Io.main.post {
            val tab = tabForPage(page, ShieldsBridge.account(m)) ?: return@post
            if (tab.isPrivateTab) return@post
            Health.log("win", "typing-page", "keys=${m.optInt("n")} avg=${m.optInt("a")}ms worst=${m.optInt("m")}ms over150=${m.optInt("o")} frame=${if (m.optInt("f", 1) == 1) "top" else "sub"} resp=${m.optInt("ra", -1)}ms respworst=${m.optInt("rm")}ms resp150=${m.optInt("ro")}")
        }
    }

    private var typingModeSince = 0L
    private var focusedAt = 0L
    private var kbTopScreen = 0 // top edge of the keyboard in screen pixels while it is up, else 0
    private val kbProbe by lazy { KeyboardProbe(this).also { it.onChange = { onKeyboardMoved() } } }

    /** The keyboard's probe window was laid out again (it showed, hid or changed height): look at once instead of waiting for the next poll (EX-11). Only while an address field has (or just had) the keyboard. */
    private var kbWatching = false
    private fun onKeyboardMoved() {
        if (!kbWatching) return
        Io.main.removeCallbacks(typingTick)
        typingTick.run() // re-posts itself
    }

    /** Keyboard top edge in screen pixels, 0 = no keyboard (see [KeyboardProbe]: the window itself cannot tell under adjustNothing). */
    private fun keyboardTop(): Int { kbProbe.attach(root); return kbProbe.topScreen(window) }

    /**
     * Follows the keyboard while a field is typed in and until it is gone again (at most 1.5 s after focus is lost): lifts the dock so the address row sits right above
     * it, keeps the suggestion list and the Home field in view. Back to adjustResize only AFTER the keyboard is gone (else the page shrinks once more under the closing keyboard).
     */
    private var lastKbTop = -1
    private var kbStillTicks = 0
    private val typingTick = object : Runnable {
        override fun run() {
            val focused = typing()
            val top = keyboardTop()
            val up = top > 0
            applyKeyboard(top)
            // every look is a call into the window manager on Android 10: 100 ms while the keyboard moves, 300 ms once it has sat still for a second
            if (top == lastKbTop) kbStillTicks++ else { lastKbTop = top; kbStillTicks = 0 }
            // once the probe has delivered an event on this device the poll is only a safety net (EX-11); until then (and on Android 11+, which has no probe window) the old cadence stays
            val proven = kbProbe.changes > 0
            if (focused) { Io.main.postDelayed(this, if (proven) 1000L else if (kbStillTicks >= 10) 300L else 100L); return }
            if (up && SystemClock.uptimeMillis() - typingModeSince < 1500) { Io.main.postDelayed(this, if (proven) 250L else 80L); return }
            kbWatching = false
            applyKeyboard(0)
            setUrlTypingMode(false)
        }
    }

    /** [topScreen]: the keyboard's top edge in screen pixels, 0 = no keyboard. Moves views with translationY only - nothing is re-laid-out, the page keeps its size. */
    private fun applyKeyboard(topScreen: Int) {
        kbTopScreen = topScreen
        updateNeonBusy()
        val loc = IntArray(2)
        var lift = 0
        if (topScreen > 0 && !homeShown() && Looks.layout.address == Edge.BOTTOM) { // THM1: an address row at the top is never under the keyboard
            column.getLocationOnScreen(loc)
            val bandBottom = loc[1] + column.height - dock.actionRowPx // bottom edge of the address row while the dock is not lifted
            lift = maxOf(0, bandBottom - topScreen)
        }
        if (dock.translationY != -lift.toFloat()) dock.translationY = -lift.toFloat()
        if (topScreen > 0 && homeShown()) { home.getLocationOnScreen(loc); home.onKeyboard(topScreen - loc[1]) } else home.onKeyboard(0)
        positionSuggestions()
    }

    /** The dock's suggestion list sits right on top of the address row; the best match is the row nearest to the bar. */
    private fun positionSuggestions() {
        if (suggestions.visibility != View.VISIBLE) return
        val lp = suggestions.layoutParams as FrameLayout.LayoutParams
        if (lp.leftMargin != bars.leftPx || lp.rightMargin != bars.rightPx) { lp.leftMargin = bars.leftPx; lp.rightMargin = bars.rightPx; suggestions.layoutParams = lp }     // THM1: beside a strip of buttons
        if (Looks.layout.address == Edge.TOP) { // THM1: under the address row; the best match first, as far down as the keyboard leaves room
            val loc = IntArray(2); column.getLocationOnScreen(loc)
            val floor = if (kbTopScreen > 0) minOf(column.height, kbTopScreen - loc[1]) else column.height
            val h = minOf(suggestions.contentHeightPx(), (floor - dock.bottom - dp(12)).coerceAtLeast(dp(56)))
            if (lp.gravity != Gravity.TOP || lp.topMargin != dock.bottom || lp.height != h) { lp.gravity = Gravity.TOP; lp.topMargin = dock.bottom; lp.bottomMargin = 0; lp.height = h; suggestions.layoutParams = lp }
            return
        }
        if (lp.gravity != Gravity.BOTTOM) { lp.gravity = Gravity.BOTTOM; lp.topMargin = 0 }
        val dockTop = dock.top + dock.translationY.toInt() // relative to `column`
        val bottomMargin = (column.height - dockTop).coerceAtLeast(0)
        val h = minOf(suggestions.contentHeightPx(), (dockTop - dp(12)).coerceAtLeast(dp(56)))
        if (lp.bottomMargin != bottomMargin || lp.height != h) { lp.bottomMargin = bottomMargin; lp.height = h; suggestions.layoutParams = lp }
    }

    private fun homeKeyboardTop(): Int {
        if (kbTopScreen <= 0) return 0
        val loc = IntArray(2); home.getLocationOnScreen(loc)
        return kbTopScreen - loc[1]
    }

    override fun onUrlFocus(focused: Boolean) {
        Io.main.removeCallbacks(typingTick)
        if (focused) { kbWatching = true; setUrlTypingMode(true); focusedAt = SystemClock.uptimeMillis(); updateNeonBusy() } else typingModeSince = SystemClock.uptimeMillis()
        Io.main.post(typingTick)
        if (focused) {
            if (!homeShown()) { dock.urlField.setText(dock.fullUrlForEditing(current)); dock.urlField.selectAll() }
        } else {
            hideSuggestions()
            updateUi()
        }
    }

    private val suggestLater = Runnable { runSuggest() }

    override fun onUrlText(text: String) {
        Io.main.removeCallbacks(suggestLater)
        if (text.trim().isEmpty()) runSuggest() else Io.main.postDelayed(suggestLater, 70) // the user is still typing: the database is asked once for a burst of keys
    }

    private fun runSuggest() {
        val text = if (homeShown()) home.field.text.toString() else dock.urlField.text.toString()
        val q = text.trim()
        val toHome = homeShown()
        if (q.isEmpty() || (!toHome && q == current?.url)) { hideSuggestions(); return }
        val seq = ++suggestSeq
        val dbRef = db
        if (sugQ != q || sugToHome != toHome) sugEntries = emptyList()
        sugQ = q; sugToHome = toHome
        // FAV1c: Google's suggestions, never from a private tab, never for an address, only with the Settings switch on. What the cache already has shows at once;
        // the network is asked ~150 ms after typing pauses, on its own thread, and only for the newest text.
        Io.main.removeCallbacks(askGoogle)
        val google = prefs.searchSuggestions && current?.isPrivateTab != true && app.kestrel.core.url.GoogleSuggest.worthAsking(q)
        sugWeb = if (google) app.kestrel.browser.net.GoogleSuggestClient.lookup(q) ?: emptyList() else emptyList()
        if (!google) app.kestrel.browser.net.GoogleSuggestClient.cancel()
        else if (!app.kestrel.browser.net.GoogleSuggestClient.answered(q)) Io.main.postDelayed(askGoogle, 150)
        fun showRows(entries: List<Entry>) {
            if (seq != suggestSeq || !typing()) return
            entries.firstOrNull()?.let { preconnect(it.url) }
            sugEntries = entries
            drawSuggestions()
        }
        if (dbRef == null) { showRows(emptyList()); return }
        Io.fast { val entries = dbRef.suggest(q, 6); Io.ui { showRows(entries) } }
    }

    // FAV1c: what the open suggestion list shows (main thread only): the text, the rows from history and bookmarks, and Google's searches.
    private var sugQ = ""
    private var sugToHome = false
    private var sugEntries: List<Entry> = emptyList()
    private var sugWeb: List<String> = emptyList()

    private fun drawSuggestions() {
        if (!typing()) return
        if (sugToHome) home.bindSuggestions(sugQ, sugEntries, home.suggestionRoom(homeKeyboardTop()), sugWeb)
        else { suggestions.bind(sugQ, sugEntries, sugWeb); suggestions.visibility = View.VISIBLE; positionSuggestions() }
    }

    private val askGoogle = Runnable {
        val q = sugQ
        val seq = suggestSeq
        if (q.isEmpty() || !typing()) return@Runnable
        app.kestrel.browser.net.GoogleSuggestClient.ask(q) { list ->
            if (seq != suggestSeq || sugQ != q || !typing() || current?.isPrivateTab == true) return@ask
            sugWeb = list
            drawSuggestions()
        }
    }

    private val warmPolicy = app.kestrel.core.net.WarmPolicy()
    private var pausedAt = 0L

    /**
     * EX-15 (research/REVIEW-EXTERNAL-1.md 4.2): Gecko closes its idle connections when the app goes to the background, so the first tap after coming back to a page starts with cold connections
     * (DNS, TCP, TLS: 2-3 round trips). After more than a few seconds away, the origin of the page in front is warmed again. Same rules as the typed suggestion: the "Warm up" switch, https only, never a
     * private tab, once per origin per 30 s.
     */
    private fun warmFrontOrigin() {
        val t = current ?: return
        if (pausedAt == 0L || SystemClock.uptimeMillis() - pausedAt < 5_000 || t.isNewTab || t.showHome) return
        preconnect(t.url, app.kestrel.core.net.WarmPolicy.Kind.RESUME)
    }

    /**
     * Opens the connection (DNS, TCP, TLS) to the site the top suggestion names while the owner is still typing, so the page's first bytes do not wait for the handshakes (about 1-3 round trips,
     * a second or more on a hotspot). Sites from history and bookmarks only, https only, never from a private tab, once per host per 30 s; Settings > Network lab can switch it off.
     */
    private fun preconnect(url: String, kind: app.kestrel.core.net.WarmPolicy.Kind = app.kestrel.core.net.WarmPolicy.Kind.SUGGESTION) {
        if (!url.startsWith("https://", true)) return
        val origin = GeckoEngine.warmOrigin(url) ?: return // the origin the page will really use: a suggestion with its own port is warmed on THAT port, not on 443
        if (!warmAllowed(kind, origin, null)) return
        Io.exec { GeckoEngine.speculativeConnect(origin) } // dispatched onto the Gecko thread: the public GeckoWebExecutor call is dropped by GeckoView 160 (EX-2)
    }

    /** The one place that decides whether a connection head start may be asked for (core WarmPolicy, tested): [page] is the address of the page whose script asked, null for the app's own triggers. */
    private fun warmAllowed(kind: app.kestrel.core.net.WarmPolicy.Kind, origin: String?, page: String?): Boolean {
        val front = current
        if (front?.account != null) return false                       // ACC1: a connection opened ahead belongs to the ordinary login: an account's page can't use it
        return warmPolicy.allow(app.kestrel.core.net.WarmPolicy.Ask(kind, origin, enabled = prefs.preconnect, saver = prefs.dataSaver != app.kestrel.core.shield.DataSaver.OFF,
            viaProxy = GeckoEngine.pagesViaProxy, frontPrivate = front?.isPrivateTab == true, pagePrivate = page != null && tabs.any { it.isPrivateTab && it.url == page },
            pageIsFront = page == null || front?.url == page, now = SystemClock.uptimeMillis()))
    }

    /**
     * EX-15 triggers 2 and 3 (research/REVIEW-EXTERNAL-1.md 4.2): the page's own script (extension content.js) names an origin the owner is likely to open next - the link a finger is on, or one of the first
     * three search results. Same rules as every warm-up (WarmPolicy): the Warm-up switch, https only, never a private tab, no Data saver, once per origin per 30 s, a touch only on the page in front.
     */
    private fun onWarmLink(origin: String, page: String, kind: String) {
        val o = GeckoEngine.warmOrigin(origin) ?: return
        val k = if (kind == "result") app.kestrel.core.net.WarmPolicy.Kind.RESULT else app.kestrel.core.net.WarmPolicy.Kind.TOUCH
        if (!warmAllowed(k, o, page)) return
        Io.exec { GeckoEngine.speculativeConnect(o) } // on the Gecko thread: the public call is dropped by GeckoView 160 (EX-2)
    }

    private fun hideSuggestions() {
        suggestSeq++; suggestions.visibility = View.GONE; home.hideSuggestions()
        Io.main.removeCallbacks(askGoogle); app.kestrel.browser.net.GoogleSuggestClient.cancel(); sugWeb = emptyList() // FAV1c: nothing pending once the list is gone
    }
    private fun focusUrlBar() { val f = activeField; f.requestFocus(); getSystemService(InputMethodManager::class.java)?.showSoftInput(f, 0) }
    private fun clearUrlFocus() {
        dock.urlField.clearFocus(); home.field.clearFocus()
        root.isFocusableInTouchMode = true; root.requestFocus() // else the framework hands the focus (and the keyboard) to the other text field
        hideKeyboard()
    }
    private fun hideKeyboard() { getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(root.windowToken, 0) }

    // ---- menu
    private object M { const val REFRESH = 14; const val DIAG = 15; const val NEW = 1; const val PRIVATE = 2; const val FIND = 3; const val SHARE = 4; const val BOOKMARK = 5; const val BOOKMARKS = 6; const val HISTORY = 7
        const val DOWNLOADS = 8; const val UPDATE = 17; const val VIDEO = 18; const val DESKTOP = 9; const val IMAGES = 10; const val PRINT = 11; const val SETTINGS = 12; const val CLOSE_ALL = 16; const val PHONE = 19; const val RELOAD = 20; const val PAINT = 21; const val ACCOUNTS = 22; const val AUTO = 100 }

    override fun onAccounts() = showAccounts()

    override fun onMenu(anchor: View) {
        val t = current
        val items = ArrayList<MenuItemSpec>()
        val updateHot = UpdateManager.pending()
        if (updateHot) items.add(MenuItemSpec(M.UPDATE, "Update available", null, R.drawable.ic_update, accent = true)) // first, so it is noticed
        if (video.available(t)) items.add(MenuItemSpec(M.VIDEO, "Download video", null, R.drawable.ic_download, accent = true)) // the page played something that can be saved
        items.add(MenuItemSpec(M.NEW, "New tab", null, R.drawable.ic_plus))
        items.add(MenuItemSpec(M.PRIVATE, "New private tab", null, R.drawable.ic_mask))
        if (t != null && !t.isNewTab) {
            items.add(MenuItemSpec(M.FIND, "Find in page", null, R.drawable.ic_search))
            items.add(MenuItemSpec(M.SHARE, "Share", null, R.drawable.ic_share))
            if (!isPrivate) items.add(MenuItemSpec(M.BOOKMARK, "Add bookmark", null, R.drawable.ic_star))
            items.add(MenuItemSpec(M.DESKTOP, "Desktop site", t.desktop, R.drawable.ic_desktop))
            if (!isPrivate && t.url.startsWith("http")) items.add(MenuItemSpec(M.ACCOUNTS, "Accounts on this site", null, R.drawable.ic_person))   // ACC1
        }
        if (!isPrivate) { items.add(MenuItemSpec(M.BOOKMARKS, "Bookmarks", null, R.drawable.ic_bookmarks)); items.add(MenuItemSpec(M.HISTORY, "History", null, R.drawable.ic_history)) }
        val dl = DownloadController.counts()
        val dlActive = dl[0] + dl[1]
        items.add(MenuItemSpec(M.DOWNLOADS, if (dlActive > 0) "Downloads ($dlActive active)" else "Downloads", null, R.drawable.ic_download, accent = dlActive > 0))
        // the one switch for "hotspot only, the phone does nothing" (saves the phone's battery); before a phone is paired it leads to the pairing screen
        // closed feature (research/PHONE_OFFLOAD.md section 17): the tile only appears once a phone has been paired; before that Settings is the one place that mentions it
        if (PhoneBridge.paired(this)) {
            val helperOn = PhoneBridge.mode(this) != PhoneMode.OFF
            items.add(MenuItemSpec(M.PHONE, if (helperOn && NetworkMonitor.vpn) "Phone helper: resting (Fast Wi-Fi)" else if (helperOn) "Phone helper: on" else "Phone helper: off", helperOn, R.drawable.ic_phone))
        }
        if (t != null && !t.isNewTab) items.add(MenuItemSpec(M.RELOAD, "Reload without cache", null, R.drawable.ic_refresh))
        if (t != null && !t.isNewTab) items.add(MenuItemSpec(M.REFRESH, "Refresh screen", null, R.drawable.ic_refresh))
        if (t != null && !t.isNewTab) items.add(MenuItemSpec(M.PAINT, "Parts of the page are missing", null, R.drawable.ic_refresh))     // GL2c
        items.add(MenuItemSpec(M.SETTINGS, "Settings", null, R.drawable.ic_settings)) // in private windows too (owner 2026-11-13: it must not disappear there); Back up / Restore decline by themselves in a private window
        items.add(MenuItemSpec(M.DIAG, "Diagnostics", null, R.drawable.ic_pulse))
        if (!updateHot) items.add(MenuItemSpec(M.UPDATE, "Updates", null, R.drawable.ic_update))
        if (frontTabs().size > 1) items.add(MenuItemSpec(M.CLOSE_ALL, "Close all tabs", null, R.drawable.ic_close))
        hideKeyboard()
        val cols = if (resources.displayMetrics.widthPixels >= dp(700)) 3 else 2
        sheet.show(null, menuGrid(this, pal, if (Looks.layout.menuAsBuilt) items else arranged(items), cols) { id -> sheet.dismiss(); onMenuPick(id) })
    }

    /** THM1: the menu as the owner arranged it: the same entries in the chosen order, without the hidden ones; what was taken off the bars comes up here. An update or a video to save still stands first. */
    private fun arranged(items: List<MenuItemSpec>): List<MenuItemSpec> {
        val byFeature = LinkedHashMap<Feature, MenuItemSpec>()
        for (i in items) featureOf(i.id)?.let { byFeature[it] = i }
        for (f in Looks.layout.autoMenu) if (dock.offers(f)) byFeature[f] = MenuItemSpec(M.AUTO + f.ordinal, if (f == Feature.TABS) "Tabs (${frontTabs().count { it.isPrivateTab == isPrivate }})" else f.label, null, BottomDock.icon(f))
        val hot = byFeature.filterValues { it.id == M.VIDEO || (it.id == M.UPDATE && it.accent) }.keys
        return Looks.layout.menuFor(byFeature.keys.toList(), hot).mapNotNull { byFeature[it] }
    }

    private fun featureOf(id: Int): Feature? = when (id) {
        M.NEW -> Feature.NEW_TAB; M.PRIVATE -> Feature.PRIVATE_TAB; M.FIND -> Feature.FIND; M.SHARE -> Feature.SHARE; M.BOOKMARK -> Feature.ADD_BOOKMARK; M.DESKTOP -> Feature.DESKTOP; M.ACCOUNTS -> Feature.ACCOUNTS
        M.BOOKMARKS -> Feature.BOOKMARKS; M.HISTORY -> Feature.HISTORY; M.DOWNLOADS -> Feature.DOWNLOADS; M.PHONE -> Feature.PHONE; M.RELOAD -> Feature.RELOAD_FRESH; M.REFRESH -> Feature.REFRESH_SCREEN
        M.PAINT -> Feature.MISSING_PARTS; M.SETTINGS -> Feature.SETTINGS; M.DIAG -> Feature.DIAGNOSTICS; M.UPDATE -> Feature.UPDATES; M.CLOSE_ALL -> Feature.CLOSE_ALL; M.VIDEO -> Feature.VIDEO
        else -> null
    }

    /** THM1: a button the owner put on the bar: what the menu entry of the same name does. */
    override fun onFeature(f: Feature) {
        when (f) {
            Feature.BACK -> onBack(); Feature.FORWARD -> onForward(); Feature.HOME -> onHome(); Feature.TABS -> onTabs(); Feature.RELOAD -> onReloadOrStop(); Feature.SHIELDS -> onShields(dock)
            Feature.PRIVATE_TAB -> onMenuPick(M.PRIVATE)
            Feature.FIND -> onMenuPick(M.FIND)
            Feature.SHARE -> { hideKeyboard(); onMenuPick(M.SHARE) }
            Feature.ADD_BOOKMARK -> onMenuPick(M.BOOKMARK)
            Feature.DESKTOP -> onMenuPick(M.DESKTOP)
            Feature.BOOKMARKS -> { hideKeyboard(); onMenuPick(M.BOOKMARKS) }
            Feature.HISTORY -> { hideKeyboard(); onMenuPick(M.HISTORY) }
            Feature.DOWNLOADS -> { hideKeyboard(); onMenuPick(M.DOWNLOADS) }
            Feature.SETTINGS -> { hideKeyboard(); onMenuPick(M.SETTINGS) }
            else -> {}
        }
    }

    private fun onMenuPick(id: Int) {
        val t = current
        if (id >= M.AUTO) { onFeature(Feature.values()[id - M.AUTO]); return }
        when (id) {
            M.RELOAD -> reloadFresh()
            M.REFRESH -> refreshScreen("menu")
            M.PAINT -> paintReport()
            M.DIAG -> showDiagnostics()
            M.UPDATE -> showUpdates()
            M.VIDEO -> t?.let { video.show(it) }
            M.NEW -> newTabAndShow()
            M.PRIVATE -> newTabAndShow(true)
            M.FIND -> openFind()
            M.SHARE -> t?.takeIf { !it.isNewTab }?.let { share(it.url) }
            M.BOOKMARK -> t?.takeIf { it.url.isNotEmpty() }?.let { tab ->
                Io.exec { db?.let { d -> if (d.isBookmarked(tab.url)) { d.removeBookmark(tab.url); Io.ui { toast("Bookmark removed") } } else { d.addBookmark(tab.url, tab.title); Io.ui { toast("Bookmark added") } } } }
            }
            M.BOOKMARKS -> showList(true)
            M.HISTORY -> showList(false)
            M.DOWNLOADS -> showDownloads()
            M.PHONE -> if (!PhoneBridge.paired(this)) showSettings() else toast(if (PhoneBridge.toggleHelper(this)) "Phone helper on: downloads, videos and pages use your phone" else "Phone helper off: everything, pages included, goes straight through the hotspot")
            M.DESKTOP -> t?.let { tab ->
                tab.desktop = !tab.desktop
                tab.session?.let { s ->
                    s.settings.userAgentMode = if (tab.desktop) GeckoSessionSettings.USER_AGENT_MODE_DESKTOP else GeckoSessionSettings.USER_AGENT_MODE_MOBILE
                    s.settings.viewportMode = if (tab.desktop) GeckoSessionSettings.VIEWPORT_MODE_DESKTOP else GeckoSessionSettings.VIEWPORT_MODE_MOBILE
                    s.reload()
                }
            }
            M.SETTINGS -> showSettings()
            M.ACCOUNTS -> showAccounts()
            M.CLOSE_ALL -> { for (x in tabs.toList().sortedBy { it === current }) doCloseTab(x) }   // the same per-tab clean-up as one close; the tab in front goes last and, with none left, doCloseTab opens the one new tab
        }
    }

    /**
     * The daily look's news as a dialog (owner request X2): a new app version, a newer browser engine from Mozilla, and a line about the ad-blocking lists, with an Update button that downloads
     * in the background and, once the file is checked, an Install button. Shown once per set of news ([app.kestrel.core.update.UpdatePlan]); never while typing or over a sheet.
     */
    private fun maybeShowUpdateNotice() {
        if (isFinishing || isDestroyed || updateNoticeShowing || !prefs.autoUpdateCheck || !ProcessLife.uiVisible) return   // AUD4 (Muse X4): nothing of this runs, or asks to run again, while the app is away
        val st = UpdateManager.state
        // the owner pressed Update / Install in the dialog and it ran into something (no room, Android's "allow from this source", an error): the Updates sheet explains it and offers the way on
        if (updateFromDialog && (st.phase == UpdateManager.Phase.NEEDS_SPACE || st.phase == UpdateManager.Phase.NEEDS_PERMISSION || st.phase == UpdateManager.Phase.ERROR)) { updateFromDialog = false; if (!sheet.isShowing) showUpdates(); return }
        if (updateFromDialog && (st.phase == UpdateManager.Phase.INSTALLING || st.phase == UpdateManager.Phase.READY)) updateFromDialog = false
        val o = st.offer
        val news = when {
            o != null && st.phase == UpdateManager.Phase.AVAILABLE -> app.kestrel.core.update.UpdatePlan.AppNews(o.tag, o.versionName, app.kestrel.core.update.UpdateLogic.formatSize(o.size), false)
            o != null && st.phase == UpdateManager.Phase.READY -> app.kestrel.core.update.UpdatePlan.AppNews(o.tag, o.versionName, app.kestrel.core.update.UpdateLogic.formatSize(o.size), true)
            else -> null
        }
        if (st.phase != UpdateManager.Phase.AVAILABLE && st.phase != UpdateManager.Phase.READY && st.phase != UpdateManager.Phase.UP_TO_DATE && st.phase != UpdateManager.Phase.IDLE) return
        if (urlTyping || sheet.isShowing || tabGrid.visibility == View.VISIBLE || fullscreenOn) { Io.main.removeCallbacks(updateNoticeRunnable); Io.main.postDelayed(updateNoticeRunnable, 20_000); return }   // AUD4 (Muse X4): the NAMED runnable, so onStop can take it back (an anonymous one could not)
        val notice = app.kestrel.core.update.UpdatePlan.build(Flavor.title, UpdateManager.installedName(this), news, Flavor.engineVersion, UpdateManager.engineNewest(this), updateListsLine(), prefs.updateNoticeKey.ifEmpty { null }) ?: return
        prefs.updateNoticeKey = notice.key
        updateNoticeShowing = true
        val b = AlertDialog.Builder(this).setTitle(notice.title).setMessage(notice.lines.joinToString("\n\n"))
        when (notice.action) {
            app.kestrel.core.update.UpdatePlan.Action.DOWNLOAD -> b
                .setPositiveButton("Update") { _, _ -> updateFromDialog = true; UpdateManager.download(this); toast("Downloading in the background. You get a notification when it is ready to install.") }
                .setNegativeButton("Later", null).setNeutralButton("Details") { _, _ -> showUpdates() }
            app.kestrel.core.update.UpdatePlan.Action.INSTALL -> b
                .setPositiveButton("Install now") { _, _ -> updateFromDialog = true; UpdateManager.install(this) }.setNegativeButton("Later", null)
            app.kestrel.core.update.UpdatePlan.Action.NONE -> b.setPositiveButton("OK", null)
        }
        b.setOnDismissListener { updateNoticeShowing = false }.show()
    }

    /** "Ad-blocking lists: refreshed 3 h ago (99,120 rules)." when the lists were looked at within the last day and a half; otherwise null. */
    private fun updateListsLine(): String? {
        val t = prefs.lastUpdateMs
        if (t == 0L || System.currentTimeMillis() - t > 36L * 3600 * 1000) return null
        val rules = Engine.peek()?.meta?.totalNetwork ?: return null
        val m = (System.currentTimeMillis() - t) / 60_000
        val ago = when { m < 1 -> "just now"; m < 60 -> "$m min ago"; else -> "${m / 60} h ago" }
        return "Ad-blocking lists: refreshed $ago (${"%,d".format(rules)} rules)."
    }

    /** The Updates sheet (GitHub Releases): check, download (asks first on a metered link), install through Android's installer. */
    private fun showUpdates() {
        val panel = UpdatePanel(this, pal, prefs, object : UpdatePanel.Actions {
            override fun openPage(url: String) { sheet.dismiss(); val t = newTabInternal(null, isPrivate); show(t); navigateTo(t, url) }
            override fun download() {
                val o = UpdateManager.state.offer ?: return
                val size = app.kestrel.core.update.UpdateLogic.formatSize(o.size)
                if (NetworkMonitor.metered) askYesNo("Download over a metered connection?", "This update is $size and the connection looks metered (a phone hotspot). Download it now?", "Download", "Not now") { yes -> if (yes) UpdateManager.download(this@BrowserActivity) }
                else UpdateManager.download(this@BrowserActivity)
            }
            override fun openInstallSettings() {
                try { startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName"))) } catch (e: Exception) { toast("Open Settings > Apps > Special access > Install unknown apps") }
            }
            override fun openStorageSettings() {
                try { startActivity(Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS)) } catch (e: Exception) { toast("Open Settings > Storage") }
            }
            override fun clearCache(done: (Long) -> Unit) {
                // the engine's network and image caches (the bulk of the app's cache directory); the bytes that went are measured on the directory a moment later, off the UI thread
                val appCtx = applicationContext
                Io.exec {
                    val before = app.kestrel.browser.diag.StorageInfo.cacheBytes(appCtx)
                    Io.main.post {
                        try { GeckoEngine.runtime(this@BrowserActivity).storageController.clearData(StorageController.ClearFlags.ALL_CACHES) } catch (e: Exception) { Health.log("engine", "clear-cache-failed", e.toString().take(100)) }
                        // the engine moves what it dropped to cache2/doomed and unlinks it only at its next start: give that room back now (a second pass catches a big cache that was still being moved)
                        Io.main.postDelayed({ Io.exec { app.kestrel.browser.diag.StorageInfo.purgeDoomedCache(appCtx); val after = app.kestrel.browser.diag.StorageInfo.cacheBytes(appCtx); Io.main.post { done((before - after).coerceAtLeast(0L)) } } }, 2500)
                        Io.main.postDelayed({ Io.exec { app.kestrel.browser.diag.StorageInfo.purgeDoomedCache(appCtx) } }, 9000)
                    }
                }
            }
            override fun openDownloads() { sheet.dismiss(); showDownloads() }
        })
        sheet.show("Updates", panel)
    }

    private fun share(url: String) {
        val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, url)
        startActivity(Intent.createChooser(i, "Share link"))
    }

    // ================================================================== find / lists / settings panels

    private fun openFind() {
        val t = current ?: return
        t.findOpen = true
        freshFindBar()
        findBar.visibility = View.VISIBLE
        findBar.input.setText("")
        findBar.input.requestFocus()
        getSystemService(InputMethodManager::class.java)?.showSoftInput(findBar.input, 0)
    }

    private fun findIn(q: String, backwards: Boolean) {
        val f = current?.session?.finder ?: return
        if (q.isEmpty()) { f.clear(); findBar.setResult(0, 0); return }
        f.find(q, if (backwards) org.mozilla.geckoview.GeckoSession.FINDER_FIND_BACKWARDS else 0).accept { r -> if (r != null) findBar.setResult(maxOf(r.current - 1, 0), r.total) }
    }

    private fun closeFind() {
        current?.let { it.findOpen = false; it.session?.finder?.clear() }
        findBar.visibility = View.GONE
        hideKeyboard()
    }

    private fun showList(bookmarks: Boolean) {
        if (::inline.isInitialized) inline.stop("a screen opened over the page")      // ANS55f: nothing plays under Settings, the lists or Downloads
        val panel = listPanel ?: ListPanel(this, pal, object : ListPanel.Listener {
            override fun open(url: String) { closeList(); current?.let { navigateTo(pageForAddress(it, url), url) } }
            override fun delete(url: String) { val bm = listIsBookmarks; Io.exec { if (bm) db?.removeBookmark(url) else db?.deleteHistory(url); reloadList() } } // AUD9 (K18): the list shown when the row was deleted, read on the UI thread (a busy IO lane ran it after a switch of lists, and deleted the bookmark of a history row)
            override fun clearData() { showClearData() }
            override fun close() { closeList() }
        }).also { listPanel = it }
        listIsBookmarks = bookmarks
        if (panel.parent == null) root.addView(panel, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        reloadList()
    }

    private var listIsBookmarks = false

    private fun reloadList() {
        val bm = listIsBookmarks
        Io.fast {
            val entries: List<Entry> = if (bm) db?.bookmarks() ?: emptyList() else db?.history(300) ?: emptyList()
            Io.ui { listPanel?.bind(if (bm) "Bookmarks" else "History", entries, !bm, if (bm) "No bookmarks yet. Use the menu → Add bookmark." else "No history.") }
        }
    }

    private fun closeList() { listPanel?.let { detach(it) } }

    private var settingsSkinPrivate = false

    private fun showSettings() {
        if (::inline.isInitialized) inline.stop("a screen opened over the page")      // ANS55f: nothing plays under Settings, the lists or Downloads
        // the colours are fixed when the view is built: Settings now opens in private windows too, so a view built for the other skin is thrown away and built again
        if (settingsView != null && settingsSkinPrivate != skinPrivate) { settingsView?.let { detach(it) }; settingsView = null }
        val v = settingsView ?: SettingsView(this, pal, prefs, settingsListener).also { settingsView = it; settingsSkinPrivate = skinPrivate }
        v.rebuild()
        if (v.parent == null) root.addView(v, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
    }

    private fun closeSettings() { settingsView?.let { detach(it) } }

    // ------------------------------------------------------------------ freeze evidence + manual recovery (research/FREEZE.md 5)
    private var diagView: DiagnosticsView? = null

    /** TP1: how the tab previews stand. A preview belongs to the page it was taken for; a tab whose preview is for another page than its own is the owner's "wrong preview" (must be 0 here). */
    private fun previewLine(): String {
        val withPic = tabs.filter { it.thumb != null }
        val wrong = withPic.count { it.thumbPage != ThumbRule.pageOf(it.url) }
        return "Tab previews: ${tabs.size} tabs, ${withPic.size} with a preview, $wrong for the WRONG page (must be 0); late pictures thrown away because the tab had moved on: ${Health.counter("tabs.thumb.dropped")}"
    }

    /**
     * LD1: the text the live diagnostics send along with the journal: the Diagnostics facts WITHOUT the event ring (the journal already holds the whitelisted events). Built on the UI thread; LiveDiag scrubs every
     * line. Lines that name the page in front are left out while a private tab is in front. AUD8 F9: only the engine's lines are read here; the report itself (it reads the last run's files) is built by the
     * returned function on LiveDiag's worker thread.
     */
    private fun liveDiagSnapshot(): () -> String {
        if (PrivateGuard.active()) return { "" }                                  // PV1: nothing is built for the live diagnostics while a private tab exists (LiveDiag does not ask either)
        val inPrivate = current?.isPrivateTab == true
        val facts = engineFacts(deferDisk = true).filter { !(inPrivate && (it.startsWith("Firefox's own tracking protection, this page") || it.contains("this page"))) }
        val app = applicationContext
        // AUD9 C4: the two facts that read the disk are filled in on the worker, and a private tab opened meanwhile still stops the build
        return { if (PrivateGuard.active()) "" else try { Health.report(app, fillDiskFacts(app, facts), 0) } catch (e: Throwable) { "" } }
    }

    /** AUD9 C4: the stand-ins [engineFacts] leaves for what lives on disk, filled in off the UI thread. */
    private fun fillDiskFacts(ctx: android.content.Context, facts: List<String>): List<String> = facts.map { f ->
        when {
            f.contains(DISK_LOOKS) -> f.replace(DISK_LOOKS, LastLook.count(ctx).toString())
            f == DISK_SCRIPTLETS -> app.kestrel.browser.shield.ScriptletSummary.read(ctx).ifEmpty { "Scriptlets in the lists: no compile report yet (the bundled lists are used until the first update)" }
            else -> f
        }
    }

    /** LD2: numbers only this activity and the player know (screen-update counts, the player's counters, tab counts). No text. Read on the UI thread, only while the live-diagnostics switch is on. */
    /**
     * LD4: one page load's own account of where its time went (pagetime.js, via the extension): ONE `page timing` line in the Health ring, from which the live diagnostics' tables and the digest read. Never for a private tab. The host is
     * the TAB's own site (not what the script says); what the tablet was doing is added here (Shields up or down for the site, the network profile, free memory, the busiest process's CPU, the tab counts).
     */
    private fun onPageTiming(m: org.json.JSONObject) {
        val page = m.optString("p")
        if (page.isEmpty() || pageIsPrivate(page)) return
        Io.main.post {
            val tab = tabForPage(page, ShieldsBridge.account(m)) ?: return@post
            val host = tab.topHost ?: return@post
            if (tab.isPrivateTab) return@post
            val keys = listOf("nt", "dns", "con", "tls", "fb", "ttfb", "fcp", "lcp", "dcl", "load", "rn", "rc", "kb", "r1", "r3", "rsum", "h2", "h1", "h3", "js", "css", "img", "xhr", "oth", "nodes", "scr", "fr", "rd", "hid", "pt", "at")   // (jm, SPD2, goes separately: only a page that had some says it)
            val v = HashMap<String, Long>()
            for (k in keys) v[k] = m.optLong(k, -1L)
            val lm = m.optJSONArray("lm")
            val lag = listOf(lm?.optLong(0, 0L) ?: 0L, lm?.optLong(1, 0L) ?: 0L, lm?.optLong(2, 0L) ?: 0L)
            val sl = ArrayList<app.kestrel.core.livediag.PageTimingLine.Slow>()
            m.optJSONArray("sl")?.let { a -> for (i in 0 until minOf(a.length(), 3)) a.optJSONArray(i)?.let { e -> sl.add(app.kestrel.core.livediag.PageTimingLine.Slow(e.optString(0), e.optString(1), e.optLong(2, 0L))) } }
            val eff = app.kestrel.browser.shield.Shields.effective(prefs, host)
            val avail = try { val mi = android.app.ActivityManager.MemoryInfo(); getSystemService(android.app.ActivityManager::class.java).getMemoryInfo(mi); mi.availMem shr 20 } catch (e: Exception) { -1L }
            val span = maxOf(m.optLong("at", 0L), 5_000L) + 2_000L                 // the CPU over the load itself (readings come every 5 s), not the newest single reading
            val cpuP = app.kestrel.browser.diag.CpuMeter.recentMean("parent", span); val cpuT = app.kestrel.browser.diag.CpuMeter.recentMean("tab", span)
            val ctx = "shields=" + (if (eff.shieldsUp) "up" else "down") + " ads=" + (if (eff.shieldsUp && eff.blockAds) 1 else 0) + " net=" + GeckoEngine.networkProfileCode + " avail=" + avail +
                " cpuP=" + cpuP + " cpuT=" + cpuT + " tabs=" + tabs.count { !it.isPrivateTab } + " live=" + tabs.count { it.session != null && !it.isPrivateTab }
            val fmA = m.optJSONArray("fm")
            val fm = if (fmA != null && fmA.length() == 4) listOf(fmA.optLong(0, 0L), fmA.optLong(1, 0L), fmA.optLong(2, 0L), fmA.optLong(3, 0L)) else null
            Health.log("page", "timing", app.kestrel.core.livediag.PageTimingLine.build(host, v, lag, sl, ctx, fm, m.optInt("ch", 0), m.optLong("chs", -1L), m.optInt("lk", -1), m.optInt("jm", 0)))
        }
    }

    /**
     * VD1 (owner 2026-11-21: "diagnose why Instagram reels don't load and some videos don't load on websites"): what happened to the videos of ONE site, from the extension: the press-to-play gate held / refused something (`g`), the format
     * policy answered no (`c`), a media element failed (`e`). The host is the TAB's own site (not what a script says); a private tab, an unknown page and a sensitive site (mail, bank ...) are dropped before anything is kept or logged
     * (PV1). Kept in [app.kestrel.browser.web.VideoBySite] for the Diagnostics screen and as one `video ...` Health line for the live diagnostics and the digest. Numbers and kinds only: no address, no title.
     */
    private fun onVideoSite(m: org.json.JSONObject, kind: Char) {
        val page = m.optString("p")
        if (page.isEmpty() || pageIsPrivate(page)) return
        Io.main.post {
            val tab = tabForPage(page, ShieldsBridge.account(m)) ?: return@post
            val host = tab.topHost ?: return@post
            if (tab.isPrivateTab || app.kestrel.core.livediag.SensitiveSites.isSensitive(host)) return@post
            val sub = if (m.optInt("f", 1) == 1) "top" else "sub"
            when (kind) {
                'g' -> {
                    val n = m.optJSONArray("n") ?: return@post
                    val held = n.optInt(0); val opened = n.optInt(1); val kept = n.optInt(5); val refused = n.optInt(6)
                    app.kestrel.browser.web.VideoBySite.sites.gate(host, held, opened, kept, refused)
                    Health.log("video", "gate", "$host held=$held kept=$kept refused=$refused opened=$opened frame=$sub rule=" + (if (prefs.videoPressToPlay && !app.kestrel.browser.shield.Shields.effective(prefs, host).autostartVideo) "on" else "off-for-site"))
                }
                'c' -> {
                    val size = m.optInt("s"); val mode = m.optInt("m"); val fps = m.optInt("f"); val last = m.optString("w")
                    app.kestrel.browser.web.VideoBySite.sites.codec(host, size, mode, fps, last)
                    Health.log("video", "codec-no", "$host size=$size mode=$mode fps=$fps last=${last.replace(' ', '_')}")
                }
                else -> {
                    val code = m.optInt("c"); val src = m.optString("s", "none")
                    if (code == 98) { Health.log("video", "calm", "$host ${m.optString("x").take(160)} net=${m.optInt("ns")} ready=${m.optInt("rs")} frame=$sub"); return@post }   // PERF8b: calm.js turned a loading circle of a paused video into a play mark and says what it found (a private tab was dropped above)
                    app.kestrel.browser.web.VideoBySite.sites.error(host, code, src)
                    Health.log("video", "error", "$host code=$code net=${m.optInt("ns")} ready=${m.optInt("rs")} src=$src frame=$sub el=${m.optString("e", "v")}" + (if (code == 99) " paused=${m.optInt("pa")} buf=${m.optInt("b")}" else ""))   // 99 = stuck loading: no error event, no data (videoprobe.js)
                }
            }
        }
    }

    private fun liveDiagExtraFacts(): Map<String, Long> {
        val m = LinkedHashMap<String, Long>()
        m["slowFrames"] = slowFrames.toLong(); m["worstFrameMs"] = worstFrameMs
        val n = app.kestrel.browser.web.NativePlayerStats
        m["plays"] = n.plays.toLong(); m["playErrors"] = n.errors.toLong(); m["framesShown"] = n.framesShown; m["framesDropped"] = n.framesDropped
        m["playStalls"] = n.stalls.toLong(); m["playStalledMs"] = n.stalledMs; m["linkKbps"] = n.linkBps / 1000L; m["decoderHw"] = when (n.decoderHardware) { true -> 1L; false -> 0L; else -> -1L }
        m["tabs"] = tabs.count { !it.isPrivateTab }.toLong(); m["liveTabs"] = tabs.count { it.session != null && !it.isPrivateTab }.toLong()   // PV1: private tabs are not even counted
        // LD4: the numbers behind the Diagnostics screen's long text lines, as numbers: the extension's cost, the CPU, the memory of every process, the start-up marks, the slow-frame counter
        try { ShieldsBridge.stats?.let { st -> m.putAll(app.kestrel.core.livediag.ExtCost.numbers(st.listeners, st.checks, st.totalUs, st.maxUs, st.slow)); m["extLoadMs"] = st.loadMs } } catch (e: Exception) { /* optional */ }
        try { m.putAll(app.kestrel.browser.diag.CpuMeter.numbers()) } catch (e: Exception) { /* optional */ }
        try { m.putAll(app.kestrel.browser.diag.AwayLedger.numbers()) } catch (e: Exception) { /* optional: AUD1c, the app's cpu and network while it was away */ }
        try { m.putAll(ScrollClocks.numbers()); m.putAll(ScrollBoost.numbers()) } catch (e: Exception) { /* optional: YL2, the clock at scroll starts and what the experiment cost */ }
        try { m.putAll(app.kestrel.browser.diag.LastRun.memoryNumbers(applicationContext)) } catch (e: Exception) { /* optional */ }
        try { m.putAll(app.kestrel.browser.diag.StartTimeline.numbers()) } catch (e: Exception) { /* optional */ }
        m["jankFrames"] = Health.counter("frames.jank").toLong()
        return m
    }

    private fun engineFacts(deferDisk: Boolean = false): List<String> {
        val out = ArrayList<String>()
        val ver = try { Class.forName("org.mozilla.geckoview.BuildConfig").getField("MOZ_APP_VERSION").get(null) } catch (e: Exception) { "?" }
        out.addAll(StartTimeline.lines())
        out.add("Last look (the saved picture of the page, EY-1): " + (if (prefs.lastLook) "on" else "off") + ", ${if (deferDisk) DISK_LOOKS else LastLook.count(applicationContext).toString()} stored, shown at start ${Health.counter("look.start")}, shown after a revive ${Health.counter("look.revive")}, taken ${Health.counter("look.saved")}, hidden ${Health.counter("look.hide")}")
        out.add(EngineTrimGate.line(prefs))
        out.add("Decorative page clips (PERF21): " + (if (prefs.limitClips) "limited to 1 playing, on screen only, none while scrolling" else "off: the page plays them as it wants") + "; no bar on a tapped clip ${Health.counter("videoclips.deco.bar")}, parked for being too many ${Health.counter("videoclips.deco.cap")}, parked out of sight ${Health.counter("videoclips.deco.off")}, played again ${Health.counter("videoclips.deco.back")}")
        out.add(KeepReadyService.line(applicationContext, prefs.keepReady))
        out.add(app.kestrel.browser.diag.AwayLedger.line())      // AUD1c: how much the app worked while it was away
        run {   // AUD1f: what updates by itself and where it stands
            val st = UpdateManager.state
            val say = when (st.phase) {
                UpdateManager.Phase.IDLE -> "not looked yet"
                UpdateManager.Phase.CHECKING -> "looking now"
                UpdateManager.Phase.UP_TO_DATE -> "up to date"
                UpdateManager.Phase.AVAILABLE -> "a new version is out (" + (st.offer?.tag ?: "?") + "), not downloaded yet"
                UpdateManager.Phase.DOWNLOADING -> "downloading " + (st.offer?.tag ?: "")
                UpdateManager.Phase.READY -> "downloaded, waiting for the Install tap (" + (st.offer?.tag ?: "?") + ")"
                else -> st.phase.name.lowercase().replace('_', ' ')
            }
            out.add(app.kestrel.core.update.AutoUpdate.line(System.currentTimeMillis(), prefs.lastUpdateMs, st.checkedAt, say, prefs.autoUpdateCheck, prefs.autoUpdateDownload, prefs.updatePolicy))
        }
        out.add(app.kestrel.browser.diag.ProcMem.line())
        out.add("Lazy start after a long break (PERF17b): " + (if (prefs.lazyStart) "on" else "off") + ", rule 4 h; the app was last left " + LazyStart.describe(LazyStart.awayMs(prefs.lastLeftAt, System.currentTimeMillis())) + " ago; waited at start ${Health.counter("lazy.start")}, tapped Continue ${Health.counter("lazy.wake")}")
        out.add(backLab.stats.line())
        out.add(PrivateGuard.line() + (if (GeckoEngine.safeBrowsingPaused) "; the engine's malware / phishing address checks are paused while a private tab exists" else ""))   // PV1
        out.add(previewLine())
        out.add(adSkipStats.line() + if (prefs.skipVideoAds) "" else " (the Settings switch is off)")
        out.add(playerSkipStats.line() + if (prefs.skipVideoAds) "" else " (the Settings switch is off)")
        out.add(seekStats.line() + if (prefs.tapSeek) "" else " (the Settings switch is off)")
        out.add(fsTurner.line())
        out.add(fsBarsLine())
        out.add(turnSettler.line())
        out.add("Frames around turns (FrameMetrics, 8 s from each turn): $slowFrames first draws and frames of 100 ms and over; worst frame $worstFrameMs ms (layout+measure $worstLayoutMs ms, draw $worstDrawMs ms, sync $worstSyncMs ms, waited before it $worstDelayMs ms)")
        out.add("Heat and speed: " + try { val pm = getSystemService(android.os.PowerManager::class.java); "thermal status ${pm.currentThermalStatus} (0 none, 1 light, 2 moderate, 3 severe, 4 critical, 5 emergency, 6 shutdown), sustained-performance mode ${if (pm.isSustainedPerformanceModeSupported) "supported" else "not supported"}, Android Battery Saver ${if (pm.isPowerSaveMode) "ON (it slows the processor: turn it off in Android Settings > Battery if the browser feels laggy)" else "off"}" } catch (e: Throwable) { "not readable" })
        out.add(turnPageLine())
        out.add(viewportLine())
        out.add(player.line())
        out.add(app.kestrel.browser.web.WebHandStats.line(prefs.webVideoMode))   // ANS54e
        out.add(strayLine())
        out.add(videoBarLine())
        if (::player.isInitialized) out.add(player.pageQualityLine())      // QL1
        out.add(videoQuality.line(GeckoEngine.videoPolicyText))
        out.add(app.kestrel.browser.web.NativePlayerStats.line())   // ANS52i
        out.add("Video decoders (what the tablet's own chips declare they can do): " + DeviceVideo.describe(applicationContext))
        out.add(app.kestrel.browser.web.VideoFormats.line(applicationContext, prefs))   // ANS52g: the page script's answers (core/media/VideoLimits) and what it refused
        out.add(app.kestrel.browser.web.VideoFormats.capLine(applicationContext, prefs))   // ANS52h: the picture size cap for HLS pages and what the extension did with playlists
        out.add(app.kestrel.browser.web.VideoBySite.line())   // VD1: which site had its videos held back, refused or failed
        out.add(app.kestrel.browser.web.VideoFormats.gateLine(prefs))   // ANS53a / ANS53b: videos start only when the person presses play   // ANS52: hardware first, with the sizes and frame rates the vendor claims and measured
        out.add(scrollGaps.line(prefs.measureScroll))
        out.add(if (deferDisk) DISK_SCRIPTLETS else app.kestrel.browser.shield.ScriptletSummary.read(applicationContext).ifEmpty { "Scriptlets in the lists: no compile report yet (the bundled lists are used until the first update)" })
        Engine.peek()?.let { fs -> out.add("YouTube scriptlet calls loaded: www.youtube.com " + fs.scriptletsFor("www.youtube.com").size + ", m.youtube.com " + fs.scriptletsFor("m.youtube.com").size) }
        out.add("Engine: GeckoView $ver; live sessions ${tabs.count { it.session != null && !it.isPrivateTab }} of ${tabs.count { !it.isPrivateTab }} tabs (private tabs are not counted or named here; the memory budget keeps up to ${liveBudget()} ready, MemAvailable ${Health.memAvailableMb()} MB, setting ${listOf("automatic", "few", "many")[prefs.tabsKept]}); current ${if (current?.isPrivateTab == true) "a private tab" else (current?.url?.take(60) ?: "-")}")   // PV1: this line goes into the live diagnostics too
        Accounts.get(applicationContext).let { l -> if (!l.isEmpty || l.wiping.isNotEmpty()) out.add("Website accounts (ACC1, numbers only): ${l.added.size} added on ${l.added.map { it.site }.distinct().size} sites; pages of them open ${tabs.count { it.account != null }}, awake ${tabs.count { it.account != null && it.session != null }}, kept behind another account's page ${tabs.count { it.behind }}; removals to finish ${l.wiping.size}; downloads helper: ${app.kestrel.browser.net.AccountJar.statusLine()}") }
        out.add("Network: ${GeckoEngine.networkProfile} (VPN active: ${NetworkMonitor.vpn}, LinkMeter tunnel recognised: ${NetworkMonitor.fastTunnel}, downloads yield to a loading page at ${DownloadController.pageYieldKBps} KB/s)")
        out.add(app.kestrel.browser.download.DownloadService.wifiLockLine() + ". " + app.kestrel.browser.net.WifiBoost.line())
        out.add(DownloadController.windowGapLine())
        out.add(DownloadController.sizeLine())
        out.add(GeckoEngine.prefReadback)
        out.add(GeckoEngine.prefReadback2)
        out.add(GeckoEngine.videoPolicyText)
        out.add(app.kestrel.browser.diag.StorageInfo.text)
        out.add(app.kestrel.browser.diag.StorageInfo.mapText(showSites = tabs.none { it.isPrivateTab })) // ST1c: no site name while a private tab exists
        out.add(app.kestrel.browser.diag.StorageTidy.line(applicationContext))
        out.add(app.kestrel.browser.diag.CpuMeter.line())
        if (::miniNav.isInitialized) { out.add(miniNav.glideLine()); out.add(miniNav.fieldLine()) }
        out.add(ShieldsBridge.statsLine())
        out.add(app.kestrel.browser.web.SiteFixes.statusLine())
        out.add(app.kestrel.browser.web.InstantBack.statusLine())
        out.add(filePicks.line())
        out.add(app.kestrel.browser.diag.LiveDiag.statusLine())    // LD1
        out.add(ShieldsBridge.pageReports.text(System.currentTimeMillis()))
        current?.takeIf { !it.isNewTab }?.let { t -> val b = ArrayList(t.engineBlocks); out.add("Firefox's own tracking protection, this page: " + (if (t.session?.settings?.useTrackingProtection == false) "OFF (Shields are down for this site); " else "on; ") + if (b.isEmpty()) "blocked nothing" else "blocked ${b.size}: " + b.take(12).joinToString("; ") + " (a page that is missing pictures or buttons: switch Shields off for this site from the shield icon)") }
        val animScale = try { android.provider.Settings.Global.getFloat(contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) } catch (e: Exception) { 1f }
        out.add("Look: ${lookLine()}")
        out.add("Neon glow: ${Neon.status()}; system animation scale ${if (animScale == 0f) "off (the glow ignores it)" else "x$animScale"}")
        out.add("Page view: attached=${geckoView.parent != null} session=${geckoView.session != null} windowFocus=${hasWindowFocus()}")
        return out
    }

    private fun showDiagnostics() {
        if (::inline.isInitialized) inline.stop("a screen opened over the page")      // ANS55f: nothing plays under Settings, the lists or Downloads
        GeckoEngine.readBackPrefs { diagView?.refresh() }
        Io.exec { if (DeviceVideo.read(applicationContext, force = true)) GeckoEngine.applyVideo(applicationContext, prefs); app.kestrel.browser.diag.StorageInfo.read(this); app.kestrel.browser.diag.StorageInfo.readMap(this); Io.ui { diagView?.refresh() } }
        val v = diagView ?: DiagnosticsView(this, pal, ::engineFacts, { refreshScreen("diagnostics") }, { closeDiagnostics() }).also { diagView = it }
        if (v.parent == null) root.addView(v, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)) else v.refresh()
    }

    private fun closeDiagnostics() { diagView?.let { detach(it) } }

    /**
     * What switching apps and coming back does to the page, on demand: re-send the focus and keyboard state (R0), toggle the session's active state (R1),
     * then ask GeckoView for a brand-new rendering surface (R2). Logged so a report shows which step cured it.
     */
    /** VF2d-4c: the person's own restart (Settings' bar, DSW1a's put-back); the trampoline kills this process (the keep-ready hold with it), then opens the browser again. */
    private fun restartKestrel(why: String, marksWhy: String) {
        Health.log("life", "restart-now", why)
        endStartMarks(marksWhy)      // VF2h: a restart on purpose, within seconds of the start or not, is not a failed start
        flushCounters(); saveSessionNow()
        current?.takeIf { !it.isPrivateTab }?.session?.let { try { it.flushSessionState(); flushStateWanted = true } catch (e: Throwable) { /* the periodic state is what there is */ } }
        Toast.makeText(this@BrowserActivity, "Restarting Kestrel...", Toast.LENGTH_SHORT).show()
        Io.main.postDelayed({   // the engine answers the state flush within a few hundred ms, and that answer is written on the UI thread
            KeepReadyService.stop(applicationContext, "restart")
            app.kestrel.browser.optimizer.ProcessRestart.restartInto(applicationContext, Intent(this@BrowserActivity, MainActivity::class.java), this@BrowserActivity, "Kestrel")
        }, 900)
    }

    private var selfSwitchShowing = false
    /** DSW1a: closed without an answer: not asked again in this process (the next start asks again). */
    private var selfSwitchLater = false

    /**
     * DSW1a (owner 2026-12-12: "I never changed drawing to the processor"; core SelfSwitch): when a start safety net (or two "parts of the page are missing" taps) changed how pages are drawn or the page
     * accessibility by itself, the browser says so ONCE, with the reason, and offers to put the choices back (one restart). Before, only a line deep in Settings said it, and the tablet ran at half the
     * animation speed for 10 hours unnoticed. Never during an Auto-tune run (the run owns those settings) and never over typing, a sheet, the tab grid, full screen or another dialog.
     */
    private fun maybeShowSelfSwitch() {
        if (isFinishing || isDestroyed || selfSwitchShowing || selfSwitchLater || !ProcessLife.uiVisible || GeckoPrefs.autoTuneActive(applicationContext)) return
        val n = app.kestrel.core.gfx.SelfSwitch.notice(prefs.labSoft, prefs.drawTrial, prefs.drawTrialWhy, prefs.drawNote, prefs.a11yMode, prefs.a11yWhy, prefs.selfSwitchAt, prefs.selfSwitchTold) ?: return
        if (urlTyping || sheet.isShowing || tabGrid.visibility == View.VISIBLE || fullscreenOn || updateNoticeShowing) { Io.main.removeCallbacks(selfSwitchRunnable); Io.main.postDelayed(selfSwitchRunnable, 20_000); return }
        selfSwitchShowing = true
        Health.log("engine", "self-switch-shown", "drawing=${n.drawing} a11y=${n.a11y}")
        var answered = false
        AlertDialog.Builder(this).setTitle(n.title).setMessage(n.lines.joinToString("\n\n"))
            .setPositiveButton("Put my choices back") { _, _ -> answered = true; putBackSelfSwitch(n) }
            .setNegativeButton("Keep it this way") { _, _ -> answered = true; prefs.selfSwitchTold = n.key; Health.log("engine", "self-switch-kept", "drawing=${n.drawing} a11y=${n.a11y}") }
            .setOnDismissListener { selfSwitchShowing = false; if (!answered) selfSwitchLater = true }
            .show()
    }

    private fun putBackSelfSwitch(n: app.kestrel.core.gfx.SelfSwitch.Notice) {
        val b = app.kestrel.core.gfx.SelfSwitch.putBack(n, prefs.a11yBefore)
        if (n.drawing) { prefs.labSoft = b.labSoft; prefs.drawTrial = b.trial; prefs.drawTrialStart = 0L; prefs.drawTrialFails = 0L; prefs.drawTrialWhy = ""; prefs.drawNote = ""; prefs.paintReports = "" }
        b.a11yMode?.let { prefs.a11yMode = it; prefs.a11yStart = 0L; prefs.a11yFails = 0L; prefs.a11yWhy = ""; prefs.a11yBefore = -1 }
        prefs.selfSwitchTold = ""      // nothing is pending now; a later switch has a new time and asks again
        Health.log("engine", "draw-choice", "put back after a self-switch: " + (if (n.drawing) "the graphics chip, trial ${b.trial}" else "drawing unchanged") + "; page accessibility " + (b.a11yMode?.let { app.kestrel.core.a11y.PageA11y.modeName(it) } ?: "unchanged"))
        restartKestrel("the person put back the choices Kestrel had changed by itself", "the person put back the choices Kestrel had changed by itself")
    }

    /**
     * GL2c (owner 2026-11-26: "undrawn cut off pictures and text"; core DrawGuard / PaintReports): one tap says "a part of this page is not drawn". It is written down with the drawing mode in force (so the next
     * review knows which mode lost the part), the screen is redrawn (the existing Refresh screen steps), and a second tap within 3 days while the graphics chip draws moves the tablet to the processor from the
     * next start, the one mode that never left a part of a page undrawn. A private tab's page is never named in the line.
     */
    private fun paintReport() {
        val now = System.currentTimeMillis()
        val t = current
        val mode = app.kestrel.core.gfx.DrawGuard.mode(prefs.labSoft, prefs.drawTrial)
        val list = app.kestrel.core.gfx.PaintReports.add(prefs.paintReports, now)
        prefs.paintReports = list
        val fall = app.kestrel.core.gfx.PaintReports.fallBack(mode, list, now)
        val h = t?.topHost
        val where = if (t != null && !t.isPrivateTab && !h.isNullOrEmpty()) " host=$h" else ""
        Health.log("paint", "report", app.kestrel.core.gfx.PaintReports.logLine(mode, list, now) + where)
        Health.count("paint.report")
        if (fall && !GeckoPrefs.autoTuneActive(applicationContext)) {
            prefs.labSoft = true; prefs.drawTrial = 0; prefs.drawTrialStart = 0L; prefs.drawTrialWhy = ""; prefs.paintReports = ""
            prefs.drawNote = "you reported parts of pages missing twice in 3 days while the graphics chip drew, so Kestrel draws with the processor from the next start"
            prefs.selfSwitchAt = now   // DSW1a
            Health.log("paint", "fallback", "to the processor after " + app.kestrel.core.gfx.PaintReports.LIMIT + " reports in 3 days; was " + mode.label.replace(' ', '-'))
            app.kestrel.browser.diag.LiveDiag.saveSoon()   // DSW1b
        } else refreshScreen("paint-report")
        Toast.makeText(this, app.kestrel.core.gfx.PaintReports.answer(mode, list, now), Toast.LENGTH_LONG).show()
    }

    private fun refreshScreen(why: String) {
        Health.log("user", "refresh-screen", why); Health.count("user.refresh")
        val s = current?.session ?: return
        try {
            s.setFocused(false); s.setFocused(true)
            (getSystemService(INPUT_METHOD_SERVICE) as? android.view.inputmethod.InputMethodManager)?.restartInput(geckoView)
            if (!homeShown()) { s.setActive(false); s.setActive(true) }      // LV1: a page behind Home goes on resting
        } catch (e: Exception) { Health.log("user", "refresh-R0R1-failed", e.toString()) }
        Io.main.postDelayed({ try { geckoView.requestNewSurface() } catch (e: Exception) { Health.log("user", "refresh-R2-failed", e.toString()) } }, 150)
    }

    /** Settings > Back up & restore: what only this activity knows (its tabs and dialogs); the flow itself is shared with the other browser (ui/BackupFlow). */
    private val backupHost = object : app.kestrel.browser.ui.BackupFlow.Host {
        override fun database() = db
        override fun isPrivateWindow() = isPrivate
        override fun tabsForBackup(): List<app.kestrel.core.backup.TabRef> = frontTabs().filter { !it.isPrivateTab && (it.url.startsWith("http://") || it.url.startsWith("https://")) }.map { app.kestrel.core.backup.TabRef(withoutUserinfo(it.url), it.title, it.account ?: "") }   // AH3 F16
        override fun openTabs(refs: List<app.kestrel.core.backup.TabRef>): Int {
            // restored tabs wait like the tabs of a closed session: nothing loads until one is opened (no burst of pages over the hotspot)
            val accounts = Accounts.get(this@BrowserActivity)                          // ACC1: the backup's accounts are in the list by now; a tab of one that isn't there opens with the ordinary login
            fun key(url: String, account: String?) = (account ?: "") + " " + url.substringBefore('#')
            val open = tabs.filter { !it.isPrivateTab }.map { key(it.url, it.account) }.toHashSet()
            var n = 0
            for (r in refs) {
                val account = r.account.takeIf { accounts.byId(it) != null }
                if (!open.add(key(r.url, account))) continue
                val t = Tab(nextTabId++)
                t.account = account
                t.url = r.url; t.title = r.title; t.pendingLoad = r.url
                tabs.add(t); n++
            }
            if (n > 0) { updateUi(); saveSessionNow() }
            return n
        }
        override fun say(message: String) { Toast.makeText(this@BrowserActivity, message, Toast.LENGTH_LONG).show() }
        override fun ask(title: String, message: String, yes: String, no: String, result: (Boolean) -> Unit) { askYesNo(title, message, yes, no, result) }
        override fun afterRestore() {
            // AUD9 (K4): the restored choices take effect now, the same way their Settings rows apply them. The pin cache is dropped FIRST, or Home showed the old pins and the next
            // pin edit saved that stale list over the restored one.
            pinList = null
            AccountEngine.cookieRoom(applicationContext)                                // ACC1: a backup may have brought accounts
            settingsListener.prefsChanged() // Shields of every tab, engine prefs, site fixes, mini panel + glide, Wi-Fi boost, phone proxy, filter-update schedule
            Neon.mode = Looks.neon(prefs); Neon.refresh()
            val wasLook = Looks.theme; val wasLayout = Looks.layout
            Looks.load(prefs); if (Looks.theme !== wasLook || Looks.layout != wasLayout) applyLook()      // THM1
            app.kestrel.browser.download.DownloadController.setSpeedLimit(prefs.dlLimitKBps)
            app.kestrel.browser.download.DownloadController.setYieldToPages(prefs.dlYield)
            app.kestrel.browser.update.ReleaseCheckJob.reschedule(applicationContext)
            settingsView?.rebuild()
            refreshNtpIfShown()
            updateUi()
        }
        override fun appName(): String = Flavor.title + " " + (try { packageManager.getPackageInfo(packageName, 0).versionName } catch (e: Exception) { "?" })
    }
    private val backup by lazy { app.kestrel.browser.ui.BackupFlow(this, backupHost) }

    /** Settings > Export / Import what the keyboard learned (AX1): the file flow is shared with nothing else; the keyboard itself answers what is in it and takes what is in a file. */
    private val keyboardHost = object : app.kestrel.browser.ui.KeyboardFlow.Host {
        override fun isPrivateWindow() = isPrivate
        override fun exportText(done: (String) -> Unit) { if (::miniNav.isInitialized) miniNav.exportLearned(done) else done("") }
        override fun importText(text: String, done: (app.kestrel.core.input.glide.LearnedExport.Summary?) -> Unit) { if (::miniNav.isInitialized) miniNav.importLearned(text, done) else done(null) }
        override fun say(message: String) { Toast.makeText(this@BrowserActivity, message, Toast.LENGTH_LONG).show() }
        override fun ask(title: String, message: String, yes: String, no: String, result: (Boolean) -> Unit) { askYesNo(title, message, yes, no, result) }
    }
    private val keyboardFlow by lazy { app.kestrel.browser.ui.KeyboardFlow(this, keyboardHost) }

    private val settingsListener: SettingsListener = object : SettingsListener {
        override fun openAutoTune() { startActivity(Intent(this@BrowserActivity, app.kestrel.browser.optimizer.OptimizerActivity::class.java)) }
        override fun keepReadyOff() { KeepReadyService.stop(applicationContext, "off") }   // KR1
        override fun drawModeRunning() = GeckoPrefs.startedMode   // VF2d-4c
        override fun restartWaiting() = GeckoPrefs.changedSinceStart(prefs)   // VF2e-1
        override fun restartNow() { restartKestrel("asked in Settings (a setting that is read once per process)", "the person restarted Kestrel from Settings") }   // VF2d-4c
        override fun recordProfile(load: Boolean) { closeSettings(); PageProfiler.start(this@BrowserActivity, current, load) }   // ND1d: only these two Settings buttons start a recording
        override fun closeSettings() { this@BrowserActivity.closeSettings() }
        override fun openLooks() { showLooks() }      // THM1
        override fun prefsChanged() {
            for (t in tabs) { t.shields = Shields.effective(prefs, t.topHost); syncEngineProtection(t) }
            GeckoEngine.applyPrefs(applicationContext)
            app.kestrel.browser.web.SiteFixes.settingsChanged(applicationContext) // NL1: the Settings switch follows at once once the first page has started the timer
            app.kestrel.browser.web.InstantBack.settingsChanged(applicationContext) // IB2
            miniNav.available = prefs.miniNavToggle && !fullscreenOn
            miniNav.setGlideEnabled(prefs.glideTyping)
            app.kestrel.browser.net.WifiBoost.set(this@BrowserActivity, prefs.labWifiBoost) // the Network lab switch takes effect at once (the browser is on screen: this is its Settings)
            app.kestrel.browser.download.PageProxy.refresh()                                // "Keep the phone helper under Fast Wi-Fi" may have changed what applies
            Io.exec { UpdateJob.schedule(applicationContext) } // the update schedule may have changed
        }
        override fun clearBrowsingData() { this@BrowserActivity.showClearData() }
        override fun liveDiagSnapshot(): () -> String = this@BrowserActivity.liveDiagSnapshot()
        override fun lastLookOff() { val c = applicationContext; if (lookTab != null) hideRestoring("look-off"); Io.exec { LastLook.clearAll(c) } }
        override fun tidyStorage() { runStorageTidy(true) }
        override fun forgetGlide() {
            prefs.glideWords = ""; prefs.glideHabit = floatArrayOf(0f, 0f)
            if (::miniNav.isInitialized) miniNav.forgetLearned()
            Io.exec { try { java.io.File(applicationContext.filesDir, "glide_personal.txt").delete() } catch (e: Exception) { } }   // AH3 F15: in both cases (with Swoop the panel has no engine that would empty the file)
            toast("The keyboard forgot what it learned")
        }
        override fun resetDownloadWindow() { prefs.dlGeom = null; if (::downloadPopup.isInitialized) downloadPopup.resetGeometry(); toast("The downloads window is back at the top right") }
        override fun resetMiniGeometry() { prefs.miniGeom = null; if (::miniNav.isInitialized) miniNav.resetGeometry(); toast("The mini keyboard is back under the top right corner") }
        override fun resetSiteShields() { Shields.clearAll(); toast("Per-site Shields reset") }
        override fun backupNow() { backup.backupNow() }
        override fun restoreFromFile() { backup.restoreFromFile() }
        override fun exportKeyboard() { keyboardFlow.exportNow() }
        override fun importKeyboard() { keyboardFlow.importFromFile() }
        override fun handOverToSwoop() { keyboardFlow.handOverToSwoop() }
        override fun updateFiltersNow() {
            toast("Checking the filter lists…")
            // own thread: compiling the lists can take several seconds on this CPU and must not hold up history writes on the IO thread
            Thread({
                val r = FilterUpdater.run(applicationContext, manual = true)
                Io.ui { toast(r.message); settingsView?.rebuild() }
            }, "kestrel-update-now").apply { priority = Thread.MIN_PRIORITY; isDaemon = true }.start()
        }
        override fun resetDataCounter() { DataMeter.reset(prefs) }
        override fun filterStatus(): String {
            val fs = Engine.peek()
            val rules = fs?.meta?.let { it.totalNetwork } ?: 0
            return "${Engine.sourceDescription}: ${"%,d".format(rules)} network rules" + (fs?.queryRuleCount?.takeIf { it > 0 }?.let { ", ${"%,d".format(it)} address-cleaning rules" } ?: "") +
                (if (prefs.lastUpdateMs > 0) "\nLast successful check: ${app.kestrel.core.ui.LocalStamp.format(prefs.lastUpdateMs, java.util.TimeZone.getDefault().getOffset(prefs.lastUpdateMs))}" else "") +
                (if (prefs.lastUpdateNote.isNotEmpty()) "\n${prefs.lastUpdateNote}" else "")
        }
        override fun dataUsed(): String = DataMeter.totalBytes(prefs).let { if (it < 0) "not available on this device" else NewTabPage.fmtBytes(it) }
        override fun aboutLines(): List<Pair<String, String>> = this@BrowserActivity.aboutLines()
    }

    private fun hasPlayServices(): Boolean = try { packageManager.getPackageInfo("com.google.android.gms", 0); true } catch (e: Exception) { false }

    private fun aboutLines(): List<Pair<String, String>> {
        val out = ArrayList<Pair<String, String>>()
        val ver = try { packageManager.getPackageInfo(packageName, 0).versionName } catch (e: Exception) { "?" }
        out.add("Kestrel" to "Version $ver")
        out.add("Browser engine" to "Firefox engine (GeckoView " + Flavor.engineVersion.substringBefore('.').ifEmpty { "?" } + "). Pages are drawn like in current Firefox, independent of this tablet's old Android System WebView. " +
            "The engine is updated by installing a newer Kestrel build.")
        out.add("User agent" to "Chosen by the engine (a current Firefox for Android identity)")
        val am = getSystemService(ActivityManager::class.java)
        val ram = ActivityManager.MemoryInfo().also { am?.getMemoryInfo(it) }.totalMem
        out.add("Device" to "RAM ${"%.1f".format(ram / 1_073_741_824.0)} GB, app memory class ${am?.memoryClass} MB, low-RAM mode: ${am?.isLowRamDevice}")
        out.add("Safe Browsing" to "Firefox's own Safe Browsing works in this browser without Google Play services: the engine keeps Mozilla's and Google's lists of dangerous sites up to date by itself and shows a warning page before a phishing or malware page opens (tested on both companies' test pages in an Android 10 emulator, research/EMU_LAB.md). Kestrel's own blocking lists, which update daily, add to it. Files you save with the download manager are not looked at by the engine's download protection; Kestrel asks before it saves a file a page started by itself and looks inside an installer before it opens it.")
        out.add("Licenses" to "Filter lists: EasyList and EasyPrivacy (GPLv3+ / CC BY-SA 3.0), uBlock Origin filters (GPLv3), Fanboy Cookiemonster (CC BY 3.0 / GPLv3). Public Suffix List (MPL-2.0). Personal, non-commercial use.")
        return out
    }

    // ================================================================== data / state

    /** The part of "clear browsing data" that belongs to the app, not the engine: the history, the saved Back lists, the previews. (Moved out of the old clearBrowsingData: CLR1.) */
    private fun wipeHistoryLocal() {
        val appCtx = applicationContext
        BackPictures.clear()
        Io.main.removeCallbacks(saveRunnable)
        for (t in tabs) { // the saved Back stacks are browsing data too
            val g = t.gecko
            g.stateJson = null; g.stateWritten = null; g.stateWrittenUrl = null
            // AH3 F13: the state in memory (and the engine's own list) held the same addresses, and the next save wrote them back. The page itself stays; a sleeping tab comes back with its address.
            g.state = null
            try { t.session?.purgeHistory() } catch (e: Throwable) { /* a session that is just ending */ }
            if (t.session == null && t.pendingLoad == null && t.error == null && t.url.isNotEmpty()) t.pendingLoad = t.url
        }
        Io.fast { TabStateStore.wipe(appCtx) }      // AH3 F13: the lane the save uses, so the two keep their order
        Io.exec { db?.clearHistory(); ThumbStore.clearAll(appCtx); LastLook.clearAll(appCtx); Io.main.post { if (listPanel?.parent != null) reloadList() } }
        for (t in tabs) t.thumb = null // the previews are page contents too
        scheduleSave()
    }

    private fun buildClearFlow(): ClearDataFlow {
        val appCtx = applicationContext
        val store = object : KeepStore {
            override var kept: Set<String> get() = app.kestrel.core.clear.KeepSites.decode(prefs.keepSites); set(v) { prefs.keepSites = app.kestrel.core.clear.KeepSites.encode(v) }
            override var off: Set<String> get() = app.kestrel.core.clear.KeepSites.decode(prefs.keepSitesOff); set(v) { prefs.keepSitesOff = app.kestrel.core.clear.KeepSites.encode(v) }
        }
        return ClearDataFlow(
            store = store,
            clearer = GeckoSiteClearer { GeckoEngine.runtime(this).storageController },
            profile = { ProfileSites.read(appCtx.filesDir, appCtx.cacheDir) },
            historyVisits = { try { (db ?: BrowserDb.get(appCtx)).visitsByHost() } catch (e: Exception) { emptyMap() } },
            bookmarkHosts = { try { (db ?: BrowserDb.get(appCtx)).bookmarkHosts() } catch (e: Exception) { emptyList() } },
            openHosts = { tabs.filter { !it.isPrivateTab }.mapNotNull { app.kestrel.core.url.UrlParts.hostOf(it.url) } },
            wipeHistory = { wipeHistoryLocal() },
            io = { Io.exec(it) },
            main = { Io.main.post(it) },
            later = { ms, fn -> Io.main.postDelayed(fn, ms) },
            log = { Health.log("storage", "clear-flow", it) }, // layer "storage" is on the live-diagnostics whitelist: counts only, never a site name
        )
    }

    /** CLR1 + CLR2: opens the Clear browsing data screen over whatever is open (History or Settings). */
    private fun showClearData() {
        val panel = clearPanel ?: ClearDataPanel(this, pal, object : ClearDataPanel.Listener {
            override val canKeep: Boolean get() = true
            override fun loadSites(done: (List<app.kestrel.core.clear.KeepSites.Choice>) -> Unit) { clearFlow.loadSites(done) }
            override fun clear(request: app.kestrel.core.clear.KeepSites.Request, done: (String) -> Unit) { clearFlow.perform(request) { msg -> toast(msg); done(msg) } }
            override fun close() { closeClearData() }
        }).also { clearPanel = it }
        if (panel.parent == null) root.addView(panel, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        panel.open()
        updateNeonCover()
    }

    private fun closeClearData() { clearPanel?.let { detach(it) }; updateNeonCover() }

    private fun sessionFile() = File(filesDir, "session.txt")

    /** `https://user:pass@host/` -> `https://host/`: credentials in a URL must not be written to history or the session file (storage is unencrypted). */
    private fun withoutUserinfo(url: String): String = app.kestrel.core.url.UrlParts.withoutUserinfo(url)   // AUD10 F10: the shared copy (core)

    private fun scheduleSave() {
        Io.main.removeCallbacks(saveRunnable)
        Io.main.postDelayed(saveRunnable, 600)
    }

    internal fun saveSessionNow() {
        val keep = tabs.filter { !it.isPrivateTab } // private tabs are never written anywhere
        if (!sessionRestored) return
        if (keep.isEmpty()) { val f0 = sessionFile(); Io.fast { f0.delete() }; return }   // only private tabs are left: the file must not keep listing regular tabs that were closed
        val sel = current?.takeIf { !it.isPrivateTab }?.id ?: AccountPages.frontOf(keep, keep.last()).id
        val records = keep.map { TabRecord(it.id, withoutUserinfo(it.url).ifEmpty { "about:blank" }, it.title, it.lastActive, it.parentId, it.desktop, it.homeOverPage, it.account, it.group, it.behind) }
        val text = SessionCodec.encode(Session(records, sel))
        val f = sessionFile()
        // The engine's own state of each tab (history + scroll position) goes next to the addresses, so a swipe-away or a process kill restores more than the last address.
        // toString() runs here on the UI thread (the state objects belong to it; about 1-3 ms for a typical tab) and only for states that changed since they were last written.
        val appCtx = applicationContext
        val writes = ArrayList<Pair<Long, String>>(); val stale = ArrayList<Long>(); val keepIds = HashSet<Long>()
        for (t in keep) {
            keepIds.add(t.id)
            val g = t.gecko; val st = g.state
            if (st != null) {
                if (st !== g.stateWritten) {
                    val raw = try { st.toString() } catch (e: Throwable) { null }
                    if (raw != null) writes.add(t.id to raw)
                    g.stateWritten = st; g.stateWrittenUrl = t.url
                }
            } else if (g.stateWritten != null && g.stateWrittenUrl != t.url) { stale.add(t.id); g.stateWritten = null } // it shows another page now and the engine has not sent a newer state yet
        }
        Io.fast {   // RVW2 P8: the interactive lane, not the nice-13 one (Io.exec sits in Android's BACKGROUND group, shared with thumbnail saves and the CPU meter): this write is what survives a kill, and onPause may be the last moment
            val tmp = File(f.parentFile, "session.tmp")
            tmp.writeText(text)
            app.kestrel.browser.Io.replaceFile(tmp, f)
            for ((id, raw) in writes) {
                val clean = TabStateStore.sanitize(raw)
                if (clean != null) TabStateStore.write(appCtx, id, clean, Flavor.engineVersion) else TabStateStore.delete(appCtx, id)
            }
            for (id in stale) TabStateStore.delete(appCtx, id)
            TabStateStore.retain(appCtx, keepIds)
        }
    }

    private fun flushCounters() {
        var n = 0L
        for (t in tabs) { val c = t.pendingLifetime.getAndSet(0); if (!t.isPrivateTab) n += c }   // PV1: a private tab's count is dropped, never saved
        if (n > 0) prefs.blockedTotal = prefs.blockedTotal + n
    }

    private fun refreshNtpIfShown() { if (homeShown()) refreshNtp() }

    /** The Home screen has one data-driven line: what Shields blocked so far. */
    private fun refreshNtp() { home.bindStats(prefs.blockedTotal, NetworkMonitor.metered, NetworkMonitor.vpn); bindPins() }

    // ---- FAV1a/b: up to 5 pinned sites on Home (owner 2026-12-17). Stored in one setting (backed up with the rest); icons fetched once and kept as small files.
    // A private tab's Home shows the pins and opens them, but adds, changes and fetches nothing.

    private var pinList: List<app.kestrel.core.home.Pin>? = null
    private fun pins(): List<app.kestrel.core.home.Pin> = pinList ?: app.kestrel.core.home.Pins.decode(prefs.homePins).also { pinList = it }

    private fun bindPins() {
        val list = pins()
        val canEdit = current?.isPrivateTab != true
        home.bindPins(list, app.kestrel.browser.ui.PinIcons.cached(list), canEdit)
        if (list.isNotEmpty()) app.kestrel.browser.ui.PinIcons.ensure(this, list, mayFetch = canEdit) {
            if (isFinishing || isDestroyed) return@ensure
            val now = pins()
            home.bindPins(now, app.kestrel.browser.ui.PinIcons.cached(now), current?.isPrivateTab != true)
        }
    }

    private fun savePins(list: List<app.kestrel.core.home.Pin>) {
        pinList = list
        prefs.homePins = app.kestrel.core.home.Pins.encode(list)
        bindPins()
    }

    private val pinHost = object : app.kestrel.browser.ui.PinsRow.Host {
        override fun onPinOpen(pin: app.kestrel.core.home.Pin) {
            hideSuggestions(); clearUrlFocus()
            current?.let { navigate(it, pin.url) }
        }
        override fun onPinAdd() { if (current?.isPrivateTab != true) editPin(-1) }
        override fun onPinMenu(index: Int, anchor: View) {
            if (current?.isPrivateTab == true) return
            val list = pins()
            if (index !in list.indices) return
            val items = ArrayList<MenuItemSpec>()
            items.add(MenuItemSpec(1, "Edit"))
            if (index > 0) items.add(MenuItemSpec(2, "Move left"))
            if (index < list.size - 1) items.add(MenuItemSpec(3, "Move right"))
            items.add(MenuItemSpec(4, "Remove"))
            app.kestrel.browser.ui.MenuPopup.show(this@BrowserActivity, pal, anchor, items) { id ->
                val now = pins()
                if (index !in now.indices) return@show
                when (id) {
                    1 -> editPin(index)
                    2 -> savePins(app.kestrel.core.home.Pins.move(now, index, -1))
                    3 -> savePins(app.kestrel.core.home.Pins.move(now, index, 1))
                    4 -> {
                        val gone = now[index]
                        val left = app.kestrel.core.home.Pins.remove(now, index)
                        savePins(left)
                        app.kestrel.browser.ui.PinIcons.forget(this@BrowserActivity, gone.url, left)
                    }
                }
            }
        }
    }

    /** Adds a pin ([index] -1) or edits one. A new pin starts from the page under Home, if there is one. The dialog stays open until the address is a web address. */
    private fun editPin(index: Int) {
        if (isFinishing || isDestroyed) return
        val list = pins()
        val old = list.getOrNull(index)
        if (old == null && list.size >= app.kestrel.core.home.Pins.MAX) { toast("You can pin up to ${app.kestrel.core.home.Pins.MAX} sites. Remove one first."); return }
        val t = current
        val under = t?.takeIf { it.showHome && !it.isNewTab && !it.isPrivateTab && app.kestrel.core.home.Pins.isWeb(it.url) }
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(24), dp(8), dp(24), 0) }
        val name = EditText(this).apply { hint = "Name (optional)"; setSingleLine(); setText(old?.title ?: under?.title.orEmpty()) }
        val addr = EditText(this).apply {
            hint = "Address, like youtube.com"; setSingleLine()
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_URI
            setText(old?.url ?: under?.url.orEmpty())
        }
        box.addView(name); box.addView(addr)
        val dlg = AlertDialog.Builder(this).setTitle(if (old == null) "Pin a site" else "Edit pinned site").setView(box)
            .setPositiveButton(if (old == null) "Pin" else "Save", null)
            .setNegativeButton("Cancel", null)
            .create()
        dlg.setOnShowListener {
            dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val typed = addr.text.toString().trim()
                val nav = if (typed.isEmpty()) null else app.kestrel.core.url.Omnibox.resolve(typed, prefs.searchTemplate)
                val url = (nav as? app.kestrel.core.url.Nav.Go)?.url
                if (url == null || !app.kestrel.core.home.Pins.isWeb(url)) { addr.error = "Type a web address, like youtube.com"; return@setOnClickListener }
                val pin = app.kestrel.core.home.Pin(name.text.toString().trim(), url)
                val now = pins()
                val r = if (old == null) app.kestrel.core.home.Pins.add(now, pin) else app.kestrel.core.home.Pins.update(now, now.indexOf(old).takeIf { it >= 0 } ?: index, pin)
                when (r.refused) {
                    app.kestrel.core.home.Pins.Refusal.DUPLICATE -> { addr.error = "That site is already pinned"; return@setOnClickListener }
                    app.kestrel.core.home.Pins.Refusal.FULL -> { toast("You can pin up to ${app.kestrel.core.home.Pins.MAX} sites."); dlg.dismiss(); return@setOnClickListener }
                    app.kestrel.core.home.Pins.Refusal.NOT_WEB -> { addr.error = "Type a web address, like youtube.com"; return@setOnClickListener }
                    null -> {}
                }
                savePins(r.list)
                if (old != null && !app.kestrel.core.home.Pins.same(old.url, url)) app.kestrel.browser.ui.PinIcons.forget(this, old.url, r.list)
                dlg.dismiss()
            }
        }
        dlg.show()
    }

    private var lastVpn = NetworkMonitor.vpn
    private var lastTunnel = NetworkMonitor.fastTunnel

    private fun onNetworkChanged() {
        if (NetworkMonitor.vpn != lastVpn || NetworkMonitor.fastTunnel != lastTunnel) {   // LinkMeter's Fast Wi-Fi came up or went away (its own tunnel is recognised a moment after the VPN itself): DNS, HTTP/3, IPv6 and the download page rate follow it (core/net/NetProfile), the Courier rests or returns
            lastVpn = NetworkMonitor.vpn; lastTunnel = NetworkMonitor.fastTunnel
            GeckoEngine.applyNetwork(prefs)
            PhoneBridge.modeChanged(this)
        }
        val t = current
        if (NetworkMonitor.state == NetworkMonitor.State.ONLINE && t?.error is ErrorScreen.Network) retry(t) // the hotspot is back: reload by itself
        else if (t?.error != null) { if (errorView.visibility != View.VISIBLE) freshErrorView(); errorView.show(t.error!!) }
        refreshNtpIfShown()
    }

    // ================================================================== UI refresh

    // Coalesced: any number of state changes in one burst (progress ticks, title, blocked-count) cost ONE toolbar pass on the next looper turn.
    private var uiPosted = false
    private val uiRunnable = Runnable { uiPosted = false; applyUi() }
    private fun updateUi() { if (!uiPosted) { uiPosted = true; Io.main.post(uiRunnable) } }

    private fun applyUi() {
        val t = current
        if (t != null && t.lazyStart && !t.showHome) t.lazyStart = false                                    // PERF17b: the page is showing (Continue, Back, a new address): nothing waits any more
        if (::home.isInitialized) home.bindContinue(if (t != null && t.lazyStart && t.showHome) LazyStart.label(t.title, t.url) else null)
        val canBack = t?.canGoBack == true || (t != null && (AccountPages.back(tabs, t) != null || t.parentId != 0L && tabs.any { it.id == t.parentId }))
        val priv = t?.isPrivateTab == true
        dock.bind(t, frontTabs().count { it.isPrivateTab == priv }, canBack || (t != null && (!t.isNewTab || t.showHome)), homeShown(t))
        miniNav.sync(canBack || (t != null && (!t.isNewTab || t.showHome)), t?.canGoForward == true, homeShown(t), if (t == null || homeShown(t) || !t.url.startsWith("http")) "" else t.url)
        miniNav.tabsChanged()                                         // MT1: the Tabs button's number and, when the tray is open, its rows
        val p = if (t?.loading == true && !homeShown(t)) t.progress else 0      // LV1: Home has no load of its own
        if (progress.progress != p) progress.progress = p
        updateNeonBusy()
        refreshDownloadButton()
    }

    /**
     * The download icon in the dock (owner request X17): gray while the page in front has nothing to save, neon blue-teal and breathing while it has. Runs on every UI refresh, so the cheap
     * checks come first and a page that has seen no media never builds a list.
     */
    internal fun refreshDownloadButton() {
        val t = current
        val n = if (t == null || homeShown(t) || t.media.isEmpty()) 0 else t.media.usableCount()   // ANS53e: also not on the Home screen (the page behind it is alive, but the owner is not looking at it)
        dock.setDownloadCount(n)
        refreshPlayerQuality()
    }

    /** ANS53d.2: the media list changed or a playlist was read: the Quality button of a full-screen film follows. */
    internal fun refreshPlayerQuality() { if (::player.isInitialized && fullscreenOn) player.refreshQuality() }

    /** ANS53d.2: the Quality button was pressed: the pictures the page's film offers, Automatic first; the position is kept for the hand-over. */
    private fun openPageQuality(timeS: Double, lengthS: Double) {
        if (player.hasPageLevels()) { openPageLevels(); return }
        val t = fullscreenTab ?: return
        val film = video.pageFilm(t) ?: return
        pageQualityStartMs = app.kestrel.core.media.PageQuality.startMs(timeS, lengthS, film.cand.durationMs)
        val rows = ArrayList<app.kestrel.browser.web.QualitySheet.Row>()
        rows.add(app.kestrel.browser.web.QualitySheet.Row("Automatic", "Kestrel's player picks, at most 720p", false, true, null))
        for (r in film.rungs) rows.add(app.kestrel.browser.web.QualitySheet.Row(app.kestrel.core.media.QualityLabel.text(r), "", false, true, r))
        player.pinControls(true)
        pageQualityRows = rows
        qualitySheet.show("Quality", rows, "The film goes on in Kestrel's own player from where it is, in the picture you pick. A smaller picture and a lower frame rate are lighter for this tablet and for the hotspot. Back brings you here again.")
        Health.log("video", "quality-open", "${rows.size} row(s) for the page's film")
    }

    /** QL1: the Quality button for a film whose own player offers a list (YouTube, JW Player, Video.js, hls.js, dash.js, Shaka, <source> lists): the rows are the page's, a pick is passed on to its player and the film goes on. */
    private fun openPageLevels() {
        val sel = player.pageSelectedId()
        val rows = player.pageLevelList().map { lv -> app.kestrel.browser.web.QualitySheet.Row(lv.label, if (lv.id == app.kestrel.core.player.PageLevels.AUTO) "The site's player chooses as the line allows" else "", lv.id == sel, true, lv) }
        player.pinControls(true)
        pageQualityRows = rows
        qualitySheet.show("Quality", rows, "The site's own player switches and the film goes on. A smaller picture is lighter for this tablet and for the hotspot. It can take a few seconds to change.")
        Health.log("video", "quality-open", "${rows.size} row(s) from the page's own player (${player.pageFamily()})")
    }

    /** ANS53d.2: a row was picked: the page's film stops, Kestrel's own player takes it from the same second. */
    private fun pagePicked(row: app.kestrel.browser.web.QualitySheet.Row) {
        val level = row.tag as? app.kestrel.core.player.PageLevels.Level
        if (level != null) {                                                  // QL1: a row of the page's own list: its player switches, nothing else happens
            qualitySheet.dismiss()
            if (player.setPageQuality(level.id)) toast("Quality: ${level.label}")
            return
        }
        val t = fullscreenTab
        val film = t?.let { video.pageFilm(it) }
        qualitySheet.dismiss()
        if (t == null || film == null) return
        player.pausePage()
        video.playPicked(t, film, row.tag as? app.kestrel.core.media.QualityLabel.Rung, pageQualityStartMs)
    }

    /** The dock's download icon was tapped: the list of what the page offers, or a hint when nothing was found yet. */
    override fun onDownload() {
        val t = current ?: return
        if (homeShown(t)) { toast("Open a page with a video first."); return }   // ANS53e: new tab or Home over a page: that page's videos are not on offer
        video.show(t)
    }

    /**
     * The neon holds still while the screen is already changing: a page is loading, or the keyboard is up (or on its way, 1.2 s after a field got focus). A field that
     * merely HAS focus with the keyboard hidden is not typing: that state (new tab, keyboard dismissed with the keyboard's own back key) used to freeze the glow for good.
     */
    private fun updateNeonBusy() {
        val now = SystemClock.uptimeMillis()
        val t = current
        val keyboardComing = typing() && now - focusedAt < 1200
        // a load keeps the glow still only for its first 3 s (parsing, layout, first paint: the CPU-heavy part); a page that keeps loading for a long time on the hotspot is mostly waiting
        if (t?.loading != true) loadSeen = null
        else if (loadSeen !== t) { loadSeen = t; loadSeenAt = now; Io.main.postDelayed({ updateNeonBusy() }, 3100) }
        val heavyLoad = t?.loading == true && now - loadSeenAt < 3000
        Neon.busy(app.kestrel.core.session.NeonRules.busy(heavyLoad, kbTopScreen > 0, keyboardComing, t?.gecko?.videoPlaying == true || (::inline.isInitialized && inline.active)))   // RX3-S1: a playing video holds the glow still too
    }
    /** RX3-S1: the page's video started or stopped; only the tab in front matters for the glow. UI thread (the engine's delegates run there). */
    internal fun videoStateChanged(tab: Tab) { Health.log("neon", "video", "playing=${tab.gecko.videoPlaying} front=${tab === current}"); if (tab === current) updateNeonBusy(); if (!ProcessLife.uiVisible && tab.gecko.videoPlaying) silenceStrays() }      // LV1: a page that finishes loading while the app is away starts no film
    private var loadSeen: Tab? = null
    private var loadSeenAt = 0L

    private var gridRebindPending = false
    internal fun tabChanged(tab: Tab) {
        if (tab === lookTab) lookCheck("tab") // a redirect changes the address: the saved picture then shows another page
        if (tab === current) updateUi()
        // the open tab grid is rebuilt (every card is a handful of views) at most once per turn of the message loop, however many progress / title / address events arrive
        if (tabGrid.visibility == View.VISIBLE && !gridRebindPending) { gridRebindPending = true; Io.main.post { gridRebindPending = false; if (tabGrid.visibility == View.VISIBLE) tabGrid.rebind(frontTabs(), current) } }
    }
    private val countPosted = java.util.concurrent.atomic.AtomicBoolean(false)
    /** A request was blocked (may be called from any thread): the chip refreshes at most 4 times a second, however many requests a page blocks. */
    internal fun shieldCountChanged(tab: Tab) {
        if (tab === current && countPosted.compareAndSet(false, true)) Io.main.postDelayed({ countPosted.set(false); updateUi() }, 250)
    }
    internal fun toast(message: String) { Toast.makeText(this, message, Toast.LENGTH_SHORT).show() }

    /**
     * The pop-up and redirect guard refused something ([kind]: "open" a window, "click" a script's click on a link, "overlay" an invisible link, "form" a form that wanted a new window, "redirect" a jump of this
     * tab to another site). Counted with the page's blocked requests, and a notice offers to open it anyway (the guard cannot know every window the user really wanted). UI thread.
     */
    /** PERF16 (owner 2026-11-24: "Focus future diagnostics on ... privacy and security"): one `sec` line for a security-relevant decision (the host only, never a path; nothing for a private tab). Rate: a few a day. */
    internal fun sec(tab: Tab?, event: String, detail: String) { if (tab != null && !tab.isPrivateTab) Health.log("sec", event, detail) }

    internal fun onPopupBlocked(pageUrl: String, account: String?, kind: String, url: String) {
        // attribution by the exact page address first (several tabs can be on the same host), then by host, then the tab in front
        val tab = (if (pageUrl.isNotEmpty()) tabOfTouch(pageUrl, account, kind) ?: current?.takeIf { it.account == account && it.url.substringBefore('#') == pageUrl.substringBefore('#') } ?: tabWithUrl(pageUrl, account) ?: tabForPage(pageUrl, account) else null) ?: current?.takeIf { it.account == account } ?: return // the same address may be open in several tabs: the one in front is the one the owner tapped in
        if (kind == "tap") { tab.lastTapAt = SystemClock.uptimeMillis(); tab.lastTapHref = url; return } // a real tap in the page, and the link it was on: the jump guard's evidence
        if (kind == "vmenu") { // a long press on a video or audio element, taken by the page script before the site's own player menu could appear (owner request X14)
            if (!tab.isPrivateTab) Health.log("video", "long-press-menu", if (url.startsWith("http", true)) "with its address" else "no address")
            if (tab === current && !isFinishing) video.longPress(tab, url.takeIf { it.startsWith("http", true) }, null) { link -> val t = newTabInternal(tab, tab.isPrivateTab); show(t); navigateTo(t, link) }
            return
        }
        tab.blocked.addAndGet(app.kestrel.core.filter.Category.ANNOYANCE, 1)
        sec(tab, "popup-blocked", "kind=${kind.take(12)} host=${tab.topHost ?: "?"}")
        tab.pendingLifetime.addAndGet(1)
        shieldCountChanged(tab)
        Health.count("guard.$kind")
        if (tab !== current || !ProcessLife.uiVisible) return   // AUD5 (Muse Y5): a block that arrives after the app was left counts, but shows no icon (it would sit there with a stale address on return)
        // AR1: one very small icon at the bottom middle for one second (a second block keeps it and the newest address wins); a press opens the blocked address in a NEW tab, nothing asked.
        // A forced redirect is opened the same way: the page the owner is on stays where it is.
        if (url.startsWith("about:", true)) { Health.log("guard", "no-address", kind); return }   // LDR2: an empty window has no address to open: an icon for it could only open an empty tab
        Health.log("guard", "chip-show", "$kind ${if (tab.isPrivateTab) "private tab" else (UrlParts.hostOf(url) ?: url.take(40))}")   // RVW3 SC7: a private tab's host stays out of the Diagnostics that get pasted
        if (lookScreen != null) return                                            // THM1: nothing of the page behind lies over the look screen
        blockedChip.show(pal, url) { link -> Health.log("guard", "chip-open", if (tab.isPrivateTab) "private tab" else (UrlParts.hostOf(link) ?: link.take(40))); val t = newTabInternal(tab, tab.isPrivateTab); show(t); navigateTo(t, link) }      // (a link of the page: it stays in the page's account)
    }

    /**
     * Should a page that is about to send THIS tab to [uri] be stopped? See [app.kestrel.core.guard.JumpGuard]: only a jump to another site right after a real tap that was not on a link to it.
     * Called on the UI thread from onLoadRequest, before the navigation starts.
     */
    internal fun judgeJump(tab: Tab, uri: String): app.kestrel.core.guard.JumpGuard.Verdict {
        val from = tab.topHost
        val to = UrlParts.hostOf(uri)
        if (!prefs.blockPopups || from == null || to == null || !Shields.effective(prefs, from).shieldsUp) return app.kestrel.core.guard.JumpGuard.Verdict.ALLOW
        val now = SystemClock.uptimeMillis()
        val cross = !app.kestrel.core.filter.Psl.default.isSameSite(from, to)
        val listed = cross && listedAdHost(from, to)
        val signIn = cross && !listed && now - lastTouchAt <= app.kestrel.core.guard.JumpGuard.TAP_WINDOW_MS && (app.kestrel.core.guard.SignIn.isPage(uri, to) || app.kestrel.core.guard.SignIn.isPage(tab.url, from))   // LDR2: to a sign-in or payment page, or back from it
        val v = app.kestrel.core.guard.JumpGuard.decide(
            crossSite = cross,
            touchAgeMs = now - lastTouchAt,
            tapArrived = tab.lastTapAt >= lastTouchAt - 50,
            tapAgeMs = now - tab.lastTapAt,
            tapHref = tab.lastTapHref,
            uri = uri,
            adHost = listed,
            signIn = signIn,
        )
        if (cross) Health.log("guard", "jump-judged", "to=${if (tab.isPrivateTab) "private tab" else to} listed=$listed${if (signIn && !tab.isPrivateTab) " sign-in" else ""} touchAge=${now - lastTouchAt} ms -> $v")   // AUD6 (Gemini r3 F3): PrivateGuard already masks it, but the line asks the tab first like every other
        return v
    }

    /** RX3-G6: is [host] (a destination the page wants to jump to, third-party to [pageHost]) one the block lists name as an ad or tracker host? Host rules only: one hash lookup, no page address, no query. */
    private fun listedAdHost(pageHost: String, host: String): Boolean {
        val fs = app.kestrel.browser.shield.Engine.peek() ?: return false
        return try { app.kestrel.core.filter.Verdict.isBlocked(fs.check("https://$host/", pageHost, app.kestrel.core.filter.RequestType.SCRIPT)) } catch (e: Exception) { false }
    }

    /**
     * A page asks for a NEW window (a link with target=_blank, window.open). The page-side guard (guard-main.js) already refuses what a script opens without a real tap on that very link; this is the second wall
     * for what reaches the engine anyway (an iframe race, the guard not yet in a frame). RX3-G5: it uses the same evidence ([app.kestrel.core.guard.PopupGuard]): the same site, a sign-in / payment page, or a real
     * tap on a link to exactly this address; before, ANY window that came within 2.5 s of ANY touch (the play press) was allowed. The verdict is STOP (the caller shows the blocked-window icon and refuses) or WAIT
     * (the tap report is still on its way through the extension: ask again for at most [app.kestrel.core.guard.PopupGuard.WAIT_MS]). A `$popup` rule of the lists stops it in every case.
     */
    internal fun judgePopup(tab: Tab, uri: String): app.kestrel.core.guard.PopupGuard.Verdict {
        if (!prefs.blockPopups) return PopupVerdict.ALLOW
        val host = tab.topHost
        if (!Shields.effective(prefs, host).shieldsUp) return PopupVerdict.ALLOW
        val to = UrlParts.hostOf(uri) ?: return PopupVerdict.ALLOW
        val fs = Engine.peek()
        if (fs != null && Verdict.isBlocked(fs.check(uri, host, RequestType.POPUP))) return PopupVerdict.STOP
        // (the engine's own "user gesture" flag is false for a window.open inside a tap on some pages, so the app's own record of the last finger touch decides)
        val now = SystemClock.uptimeMillis()
        val same = host != null && app.kestrel.core.filter.Psl.default.isSameSite(host, to)
        val trusted = !same && (app.kestrel.core.guard.PopupGuard.isAuthHost(to) || (host != null && app.kestrel.core.guard.SignIn.isMail(host)) || (app.kestrel.core.guard.SignIn.isPage(uri, to) && !listedAdHost(host ?: "", to)))   // LDR2 (an ad host that calls itself a sign-in page is still an ad host)
        val v = app.kestrel.core.guard.PopupGuard.decide(
            sameSite = same,
            touchAgeMs = now - lastTouchAt,
            tapArrived = tab.lastTapAt >= lastTouchAt - 50,
            tapAgeMs = now - tab.lastTapAt,
            tapHref = tab.lastTapHref,
            uri = uri,
            trusted = trusted,
            guardReady = true,   // the guard is declared in the manifest since RX3-G1: it is in every document from its first script; the app has no per-page signal to ask
        )
        if (trusted && !tab.isPrivateTab) Health.log("guard", "window-judged", "to=$to sign-in or mail touchAge=${now - lastTouchAt} ms -> $v")   // LDR2: rare (a sign-in window, a link in a letter); the next review reads it
        return v
    }

    internal fun errorChanged(tab: Tab) {
        if (tab.error != null && !tab.isPrivateTab) Health.log("page", "error", "host=${UrlParts.hostOf(tab.url) ?: ""} kind=${tab.error?.javaClass?.simpleName}") // SOAK1: the emulator lab counts these
        if (tab === restoringTab && tab.error != null) hideRestoring("error") // the error screen replaces the preview
        if (tab.error != null && tab.gecko.leftHome != null) newPageShown(tab, "error")
        if (tab === current) { attachContent(tab); updateUi() }
    }

    /** LV1: the page opened from Home has ended its load a second ago and has not said that it has something to show: the cover goes, but not before any frame was drawn since it landed (at most 5 s more: a heavy page on a slow tablet). */
    private fun pageEndedUnseen(tab: Tab, left: LeftHome, looks: Int) {
        if (tab.gecko.leftHome !== left) return
        if (left.cover.framed || looks >= 10) newPageShown(tab, "page-stop") else Io.main.postDelayed({ pageEndedUnseen(tab, left, looks + 1) }, HomeExit.FRAME_WAIT_MS)
    }

    internal fun pageFinished(tab: Tab, real: Boolean = true) {
        if (tab === current) StartTimeline.mark("stop")
        if (real && !tab.isPrivateTab && tab.url.startsWith("http")) app.kestrel.browser.web.SiteFixes.afterFirstPage(applicationContext) // NL1: Mozilla's site fixes start 12 s after the first real page, never on the cold-start path
        if (real && tab.url.startsWith("http")) app.kestrel.browser.web.InstantBack.afterFirstPage(applicationContext) // IB2: the helper that lets the engine keep a page with an open request
        flushCounters()
        if (real && tab === restoringTab) {
            // the load ended (a page that never reported its first paint must not keep the preview up). The back cover (RX3-BK2) counts the end of the load as the paint and then still waits for the place: it never goes at the end of the load alone
            if (tab === backCover?.tab) backPainted("stop") else hideRestoring("page-stop")
        }
        val left = tab.gecko.leftHome
        if (real && left != null) {                                 // LV1: a small page has ended before its first frame is drawn; a load that brought no page (a download, an empty answer) brings Home back
            if (left.cover.landed) Io.main.postDelayed({ pageEndedUnseen(tab, left, 0) }, 2 * HomeExit.FRAME_WAIT_MS)
            else Io.main.postDelayed({ nothingCame(tab, left) }, HomeExit.NOTHING_CAME_MS)
        } else if (real && tab === curtainTab && curtainWhy != CurtainRule.Why.HOME) curtainDown("page-stop")   // (HOME: newPageShown has just timed it) FL1a: the curtain now outlasts 3 s (a slow link), so the end of the load must end it too (the old line sat inside the restore-overlay block)
        // A failed or blocked load is not a visit (typos and malware URLs would otherwise fill history and the top sites).
        if (!tab.isPrivateTab && tab.error == null && tab.url.startsWith("http")) { val u = withoutUserinfo(tab.url); val ti = tab.title; Io.exec { db?.recordVisit(u, ti) } }
        scheduleSave()
        if (tab === current) updateUi()
        if (real) Io.main.postDelayed({ if (tab === current && !tab.loading && ProcessLife.uiVisible) captureLook(tab, "page-stop") }, LastLookRules.AFTER_STOP_MS.toLong()) // EY-1: the page as it settled
        // a while after the load: the page has settled, nobody is typing -> take the preview the tab grid will show. Each capture is a GPU read-back + scale + a disk write, so not
        // for quick successive navigations (one per 15 s at most) and later than the first paint (research/HW_SPEED.md H3).
        Io.main.postDelayed({
            val now = SystemClock.uptimeMillis()
            if (tab === current && !tab.loading && ProcessLife.uiVisible && !typing() && tabGrid.visibility != View.VISIBLE && now - tab.thumbAt > 15_000 && now - lastTouchAt > 3_000) captureThumb(tab)   // AUD5 (Muse X4): no GPU read-back for a page that settled after the app was left
        }, 4000)
    }

    /** "trim=15@8s": the newest memory-trim level and how long ago (engine compositor events are logged next to it). */
    internal fun sinceTrim(): String = "trim=$lastTrim@" + (if (lastTrimAt == 0L) "-" else "${(SystemClock.elapsedRealtime() - lastTrimAt) / 1000}s")
    internal fun isCurrentTab(tab: Tab): Boolean = tab === current

    /** Free memory as Android sees it, for the Health log: "avail=412MB thr=150MB low=false trim=15@8s". */
    private fun memFacts(): String {
        return try {
            val mi = ActivityManager.MemoryInfo()
            getSystemService(ActivityManager::class.java)?.getMemoryInfo(mi)
            val ago = if (lastTrimAt == 0L) "-" else "${(SystemClock.elapsedRealtime() - lastTrimAt) / 1000}s"
            "avail=${mi.availMem shr 20}MB thr=${mi.threshold shr 20}MB low=${mi.lowMemory} trim=$lastTrim@$ago"
        } catch (e: Exception) { "mem=?" }
    }

    /**
     * The engine's content process died (Android reclaimed the memory = onKill, or it crashed = onCrash). With one content process every live tab dies together.
     * Recovery: the FIRST death in a quiet period brings the page back where it was (the last session state keeps its history AND scroll position) behind a dimmed
     * preview instead of a white screen; a second death within 15 s reloads the plain URL (the state itself may be the cause); a third shows the error screen.
     */
    // PERF25 (core DrawTrial): a hardware drawing trial start is "steady" after the engine has drawn for DrawTrial.STABLE_MS, or when the app is left after its first picture; then its start mark is taken away.
    private var drawTrialSteady: Runnable? = null
    // YL2 (core PageA11y) uses the same steady moment: a start with the engine's accessibility switched off leaves prefs.a11yStart, taken away here (PageA11y.STABLE_MS = DrawTrial.STABLE_MS).
    internal fun drawTrialComposited() {
        if ((prefs.drawTrialStart == 0L && prefs.a11yStart == 0L) || drawTrialSteady != null) return
        val r = Runnable { drawTrialSteadyNow("drew for ${app.kestrel.core.gfx.DrawTrial.STABLE_MS / 1000} s") }
        drawTrialSteady = r
        Io.main.postDelayed(r, app.kestrel.core.gfx.DrawTrial.STABLE_MS)
    }
    private fun drawTrialSteadyNow(why: String) {
        drawTrialSteady?.let { Io.main.removeCallbacks(it) }
        drawTrialSteady = null
        if (prefs.drawTrialStart != 0L) { prefs.drawTrialStart = 0L; prefs.drawTrialFails = 0L; Health.log("engine", "draw-trial", "steady: " + app.kestrel.core.gfx.DrawTrial.label(prefs.drawTrial) + " " + why) }
        if (prefs.a11yStart != 0L) { prefs.a11yStart = 0L; prefs.a11yFails = 0L; Health.log("engine", "a11y", "steady: the engine ran with its accessibility off and $why") }
    }

    /**
     * VF2h (owner 2026-12-05: "every time i restart kestrel, it goes back to processor mode instead of the graphics chip mode"): the uploads showed the cause. The start marks (the hardware drawing trial's and the
     * page-accessibility one) were taken away only after a first PAGE picture, so a start that ended in an ordinary way before that (the app left on its Home screen, or restarted from Settings within seconds)
     * looked like a failed start, and the next start switched the graphics chip off. An ordinary end is not a failure: the process was still alive and answering when the person left. A hard death in front
     * (a driver or app crash, no onStop) still leaves the marks, and two of those in a row end the trial (core DrawTrial.atStart). The counts are left alone: the next start finds no mark and begins at 0.
     */
    internal fun endStartMarks(why: String) {
        drawTrialSteady?.let { Io.main.removeCallbacks(it) }
        drawTrialSteady = null
        if (prefs.drawTrialStart != 0L) { prefs.drawTrialStart = 0L; Health.log("engine", "draw-trial", "not counted as a failed start: $why") }
        if (prefs.a11yStart != 0L) { prefs.a11yStart = 0L; Health.log("engine", "a11y", "not counted as a failed start: $why") }
    }

    internal fun sessionGone(tab: Tab, crashed: Boolean) {
        // PERF25: a page process that dies soon after the app started, while a hardware drawing trial runs, ends the trial (at the next start): the drawing path is the first suspect.
        if (crashed && app.kestrel.core.gfx.DrawTrial.crashEndsTrial(prefs.drawTrial, SystemClock.elapsedRealtime() - android.os.Process.getStartElapsedRealtime())) {
            GeckoPrefs.trialSwitchedOff(applicationContext, prefs, "the page process crashed within 3 minutes of the start with '" + app.kestrel.core.gfx.DrawTrial.label(prefs.drawTrial) + "', so it is switched off")      // GL2b: lands on the processor, not on the plain graphics chip
        }
        // HWA1d-2 (Gemini R1): only a crash, a kill in front or a kill in spite of the keep-ready hold says memory is short (core TrimGate.killMeansShortage); Android Go's ordinary kill of the cached app does not
        if (!tab.isPrivateTab && app.kestrel.core.mem.TrimGate.killMeansShortage(crashed, !ProcessLife.uiVisible, ProcessLife.keepReady))
            prefs.lastEngineKillAt = System.currentTimeMillis()      // PERF20: for 6 hours after an engine kill every memory signal reaches the engine again (core TrimGate)
        endFullScreenOf(tab, if (crashed) "the page's process crashed" else "the page's process was killed")
        if (::inline.isInitialized && inline.tabOrNull === tab) inline.stop("the page's process went")
        val url = tab.url
        val saved = if (addressNotThereYet(tab)) null else tab.gecko.state
        tab.session?.let { s -> if (geckoView.session === s) geckoView.releaseSession(); try { s.close() } catch (e: Exception) { /* already unusable */ } }
        tab.session = null
        val now = SystemClock.elapsedRealtime()
        val quick = now - tab.lastCrash < 15_000
        tab.crashCount = if (now - tab.lastCrash < 60_000) tab.crashCount + 1 else 1   // AUD10 F8: a page that takes its process down every 20-50 s showed no end; three within a minute -> the crash screen (tap to reload)
        tab.lastCrash = now
        val withState = saved != null && (tab.crashCount <= 1 || !quick)               // the saved Back stack is dropped only after a QUICK second crash, as before
        tab.gecko.state = if (withState) saved else null
        tab.pendingLoad = if (withState) null else url.takeIf { it.startsWith("http") }
        Health.log("gecko", if (crashed) "recover-after-crash" else "recover-after-kill", "n=${tab.crashCount} state=$withState current=${tab === current} ${memFacts()} ${Health.where(tab.isPrivateTab, url, 60)}")
        Health.count(if (withState) "gecko.recover.state" else "gecko.recover.url")
        if (tab === current) {
            if (tab.crashCount >= 3) { tab.error = ErrorScreen.Crashed(url); tab.pendingLoad = null; hideRestoring("crash-loop") }
            else if (!ProcessLife.uiVisible) {
                // The app is in the background: Android took the memory back, and starting a new engine process now (150 MB or more) would only take it from the app the user is in. onResume
                // brings the page back (it already revives a current tab that has no session), behind the same preview.
                Health.count("gecko.reviveDeferred"); Health.log("tabs", "revive-deferred", "tab=${tab.id}")
                return
            }
            else if (url.startsWith("http") && !homeShown(tab)) showRestoring(tab, crashed)      // LV1: not under the Home screen: a page opened from there would show the picture of the one before. Back from Home covers it then (coverRevive)
            attachContent(tab)
            updateUi()
        }
    }

    private fun showRestoring(tab: Tab, crashed: Boolean, message: String? = null, picture: android.graphics.Bitmap? = null, dim: Int = 0xB3, timeoutMs: Long = 20_000) {
        Health.log("tabs", "cover-show", "tab=${tab.id} thumb=${tab.thumb != null} picture=${picture != null}")
        restoringTab = tab
        if (picture == null && lookFor(tab, message ?: if (crashed) "The page stopped - bringing it back" else "Page freed to save memory - bringing it back")) {
            Io.main.removeCallbacks(restoreTimeout); Io.main.postDelayed(restoreTimeout, LastLookRules.CAP_MS.toLong()) // a look is the page itself: it is held as long as the cap says
            return
        }
        val thumb = picture ?: tab.thumb
        restoreOverlay.show(thumb, message ?: if (crashed) "The page stopped - bringing it back" else "Page freed to save memory - bringing it back", dim)
        Io.main.removeCallbacks(restoreTimeout)
        Io.main.postDelayed(restoreTimeout, timeoutMs) // never stay up for ever (a page that never paints, a dead connection)
    }

    // ---- PV1: the curtain over the page view while it is handed to another session (see core CurtainRule)
    private lateinit var curtain: View
    private var curtainTab: Tab? = null
    private var curtainWhy: CurtainRule.Why? = null
    private var curtainWaits = 0
    private val curtainTimeout: Runnable = Runnable {
        val t = curtainTab; val left = t?.gecko?.leftHome
        when {
            // ACC1: a page of another account that is still on its way over a slow line: without the cover the view would show the page of the account that was left, under this account's name (one minute at most)
            t != null && left == null && t.group != 0L && t.loading && !t.gecko.painted && curtainWhy == CurtainRule.Why.UNPAINTED && ++curtainWaits <= 3 -> curtainWait()
            t == null || left == null -> curtainDown("timeout")
            left.cover.landed -> newPageShown(t, "timeout")
            t.loading -> curtainWait()      // LV1: a slow address: the page behind Home stays covered for as long as the new one is on its way
            else -> { nothingCame(t, left); if (t.gecko.leftHome === left) newPageShown(t, "timeout") }
        }
    }
    private fun curtainWait() { Io.main.removeCallbacks(curtainTimeout); Io.main.postDelayed(curtainTimeout, HomeExit.PAINT_WAIT_MS) }
    private fun curtainUp(tab: Tab, why: CurtainRule.Why) {
        if (!::curtain.isInitialized) return
        curtain.setBackgroundColor(pal.windowBg)
        curtainTab = tab; curtainWhy = why; curtainWaits = 0
        curtain.isClickable = why == CurtainRule.Why.HOME      // LV1: a tap on the empty page must not press something on the page that is still under it
        curtain.visibility = View.VISIBLE
        Io.main.removeCallbacks(curtainTimeout); Io.main.postDelayed(curtainTimeout, CurtainRule.timeoutMs(why))
        Health.count("tabs.curtain"); Health.log("tabs", "curtain-up", "tab=${tab.id} why=$why private=${tab.isPrivateTab}")     // (no address)
    }
    internal fun curtainDown(why: String) {
        if (curtainTab == null) return
        Io.main.removeCallbacks(curtainTimeout)
        Health.log("tabs", "curtain-down", "tab=${curtainTab?.id} why=$why")
        curtainTab = null; curtainWhy = null
        curtain.visibility = View.GONE
    }
    /** The view drew a frame of this tab's session: the old tab's picture is gone from it (enough for a live tab; a new one waits for its first paint). */
    internal fun curtainComposite(tab: Tab) { val left = tab.gecko.leftHome; if (left != null) { if (left.cover.drawn(SystemClock.uptimeMillis())) newPageShown(tab, "drawn") } else if (tab === curtainTab && curtainWhy?.let { !CurtainRule.untilPaint(it) } == true) curtainDown("first-composite") }

    private fun hideRestoring(why: String = "") {
        if (restoringTab != null) Health.log("tabs", "cover-hide", "tab=${restoringTab?.id} why=$why")
        Io.main.removeCallbacks(restoreTimeout); Io.main.removeCallbacks(backCheckTick); Io.main.removeCallbacks(backWaitLine); backCover = null
        if (lookTab != null) { Health.count("look.hide"); Health.log("tabs", "look-hide", "tab=${lookTab?.id} why=$why") }
        restoringTab = null
        restoreOverlay.hide()
        clearLook()
    }

    // ---------------------------------------------------------------- the last look (EY-1)

    private fun clearLook() {
        Io.main.removeCallbacks(lookNoteShow); Io.main.removeCallbacks(lookCheckTick)
        lookTab = null; lookMeta = null; lookPending = 0L; lookPaintAt = 0L; lookStopped = false
    }

    /**
     * A saved look is up for [tab]: either the early cover's (put up in the very first frame; the restore has now made its tab) or, for a tab that comes back after being freed or after its process died,
     * the newest saved picture of that page when it matches. [note] is the slim line at the bottom for the second case (the owner is still told the page had to be loaded again).
     */
    private fun lookFor(tab: Tab, note: String): Boolean {
        val pm = lookMeta
        if (restoreOverlay.showingLook && lookPending == tab.id && pm != null && LastLookRules.samePage(pm.url, tab.url)) { lookTab = tab; lookPending = 0L; Health.log("tabs", "look-adopted", "tab=${tab.id}"); return true }
        val look = savedLook(tab.id, tab.url, tab.desktop, quiet = tab.isPrivateTab) ?: return false
        restoreOverlay.showLook(look.bitmap, note, note, onDrawn = { Health.log("tabs", "look-drawn", "tab=${tab.id} revive") })
        lookTab = tab; lookMeta = look.meta; lookPending = 0L; lookPaintAt = 0L; lookStopped = false
        Health.count("look.revive"); Health.log("tabs", "look-shown", "tab=${tab.id} revive ${look.meta.w}x${look.meta.h} y=${look.meta.scrollY}")
        return true
    }

    /** The live page painted: the picture goes once the page is where the picture was (research/REVIEW-EXTERNAL-2.md "Hide rule"). */
    private fun lookPainted() { if (lookPaintAt == 0L) lookPaintAt = SystemClock.uptimeMillis(); lookCheck("paint") }

    private fun lookCheck(why: String) {
        val t = lookTab ?: return; val m = lookMeta ?: return
        if (!LastLookRules.samePage(t.url, m.url)) { hideRestoring("look-other-page"); return } // a redirect: the picture shows another page than the one that is coming
        val painted = lookPaintAt != 0L
        val since = if (painted) SystemClock.uptimeMillis() - lookPaintAt else 0L
        if (LastLookRules.hideNow(painted, m.scrollY, t.scrollY, false, since)) { hideRestoring("look-$why y=${t.scrollY}/${m.scrollY} after=${since}ms"); return }
        if (painted) { Io.main.removeCallbacks(lookCheckTick); Io.main.postDelayed(lookCheckTick, maxOf(50L, LastLookRules.AFTER_PAINT_MS - since)) } // the engine may paint before it has scrolled: look again at the latest 1500 ms after the paint
    }

    /**
     * The page (top frame) says where it is scrolled (UI thread; the page sends it 300 ms after its last scroll and once after its load, so a place the engine restored by itself is reported too). While a look is
     * up this is the live page moving to its place; otherwise it arms the "settled" capture (700 ms after the last scroll in all).
     */
    private fun lookScrolled(tab: Tab, y: Int, page: String) {
        tab.scrollByUrl.put(page, y) // RX3-BK2: where the owner is on this page. The key is the report's OWN address, so a late report of the page that was just left never lands on the next page
        if (!LastLookRules.samePage(page, tab.url)) return // a late report of another page: not the place of the page in front
        tab.scrollY = y
        if (backLab.openKey() == BackScrollRules.keyOf(page)) backLab.scrolled(SystemClock.uptimeMillis(), y) // RX3-BK1
        if (tab !== current) return
        if (backCover?.tab === tab) { backCheck("scroll"); return }
        if (lookTab === tab) { lookCheck("scroll"); return }
        if (!prefs.lastLook) return
        lookScrollAt = SystemClock.uptimeMillis() - LastLookRules.PAGE_DEBOUNCE_MS
        if (!lookScrollArmed) { lookScrollArmed = true; Io.main.postDelayed(lookScrollTimer, (LastLookRules.SETTLE_MS - LastLookRules.PAGE_DEBOUNCE_MS).toLong()) }
    }

    /** Why a picture is NOT taken now (null = take it). Same rules as before EM1k, in the same meaning, only named. */
    private fun powerSaveOn(): Boolean = try { (getSystemService(android.os.PowerManager::class.java))?.isPowerSaveMode == true } catch (e: Exception) { false }

    private fun lookSkip(tab: Tab, why: String, minGapMs: Long): String? = when {
        !prefs.lastLook || tab !== current || tab.isPrivateTab -> "quiet"
        why == "settled" && LastLookRules.settledSkip(tab.gecko.videoPlaying, powerSaveOn()) != null -> LastLookRules.settledSkip(tab.gecko.videoPlaying, powerSaveOn())
        homeShown(tab) -> "home"
        tab.error != null -> "error"
        tab.loading && !LastLookRules.mayTakeWhileLoading(why, tab.gecko.paintedFor, tab.url) -> "loading"
        tab.session == null || geckoView.session !== tab.session -> "no-session"
        restoringTab != null || lookTab != null -> "cover-up"
        lookCapturing -> "busy"
        tabGrid.visibility == View.VISIBLE || sheet.isShowing -> "overlay"
        !LastLookRules.worthKeeping(tab.url) -> "not-a-page"
        why != "pause" && typing() -> "typing" // nobody is typing into the address field (leaving the page is the one moment that is taken whatever is on screen: the Recents screen shows the same)
        SystemClock.uptimeMillis() - lastLookAt < minGapMs -> "gap"
        geckoView.width <= 0 || geckoView.height <= 0 -> "no-size"
        else -> null
    }

    /**
     * Take the page's picture for the next start (a regular tab, a real web page, not loading, nothing over it). [why] names the trigger in the Health list. [minGapMs]: how old the last picture must be.
     * The read-back is the tab grid's own call; the encode and the write are on a worker. Never for a private tab.
     */
    private fun captureLook(tab: Tab?, why: String, minGapMs: Long = LastLookRules.MIN_GAP_MS.toLong()) {
        if (fullscreenOn) return // ANS51g (owner message 51: the tablet's log shows 'tabs look-saved' twice WHILE a film was full screen): the picture read back then is the film's frame, not the page's look, and the read-back and the encode compete with the decoder on a slow tablet
        if (tab == null) return
        if (why != "pause" && !ProcessLife.uiVisible) return   // AUD6 (Muse Z1): nothing but the leave picture is read back while the app is away, whichever timer asks
        val skip = lookSkip(tab, why, minGapMs)
        if (skip != null) {
            // EM1k: the owner's tablet showed the plain "Opening <host>" cover at the next start, with nothing saying whether a picture was ever taken: every skip is counted, and the one that matters most
            // (the moment of leaving) also gets a line. "quiet" (a private tab, the feature off, not the page in front) and "gap" (too soon after the last one) are normal and say nothing.
            if (skip != "quiet" && skip != "gap") { Health.count("look.skip.$skip"); if (why == "pause") Health.log("tabs", "look-skip", "pause why=$skip") }
            return
        }
        lastLookAt = SystemClock.uptimeMillis(); lookCapturing = true
        val appCtx = applicationContext
        val id = tab.id; val url = tab.url; val sy = tab.scrollY; val desktop = tab.desktop
        val appearance = LastLook.appearance(appCtx, prefs.webDark); val dark = prefs.webDark == 1
        val keep = LastLookRules.keep(id, tabs.filter { !it.isPrivateTab && !it.isNewTab }.associate { it.id to it.lastActive })
        try {
            (readBack("look-$why") ?: run { lookCapturing = false; return }).accept({ full ->
                if (full == null) lookCapturing = false
                else Io.exec {
                    try {
                        val ok = LastLook.save(appCtx, id, full, LastLookMeta(url, sy, full.width, full.height, System.currentTimeMillis(), Flavor.engineVersion, appearance, dark, desktop))
                        if (ok) { Health.count("look.saved"); LastLook.retain(appCtx, keep) }
                        Health.log("tabs", "look-saved", "tab=$id why=$why ok=$ok y=$sy")
                    } finally { if (!full.isRecycled) full.recycle(); lookCapturing = false }
                }
            }, { _ -> lookCapturing = false /* the surface was not ready: the previous picture stays */ })
        } catch (e: Throwable) { lookCapturing = false }
    }

    /** The engine painted real content for [tab] (called from ContentDelegate.onFirstContentfulPaint). */
    internal fun firstPaint(tab: Tab) {
        tab.gecko.paintedFor = tab.url // EM1k: this address is on the screen now (the last look may be taken at leaving even if the load never ends)
        val left = tab.gecko.leftHome
        if (left == null) { if (tab === curtainTab) curtainDown("first-paint") }
        else if (left.cover.painted(SystemClock.uptimeMillis())) newPageShown(tab, "painted")
        else if (left.cover.landed) Io.main.postDelayed({ if (tab.gecko.leftHome === left) newPageShown(tab, "painted, no frame") }, left.cover.frameWaitMs())
        if (tab === current) StartTimeline.mark("paint")
        if (backLab.openKey() == BackScrollRules.keyOf(tab.url)) backLab.painted(SystemClock.uptimeMillis()) // RX3-BK1: the press this paint belongs to
        if (tab === restoringTab) { if (tab === lookTab) lookPainted() else if (tab === backCover?.tab) backPainted() else hideRestoring("first-paint") }
    }

    // ================================================================== back handling (works on Android 10 and on 16's predictive back)

    private fun installBackHandling() {
        if (Build.VERSION.SDK_INT >= 33) {
            val cb = android.window.OnBackInvokedCallback { if (!handleBack()) moveTaskToBack(true) }
            backCallback = cb
            onBackInvokedDispatcher.registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, cb)
        }
    }

    /** Debug builds only (the emulator lab): where does a Back key go? */
    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean {
        if (event.action == android.view.KeyEvent.ACTION_DOWN && !typing()) when (event.keyCode) {          // (a keyboard or remote that plays: a press as well, but never a space typed into the address bar)
            android.view.KeyEvent.KEYCODE_ENTER, android.view.KeyEvent.KEYCODE_NUMPAD_ENTER, android.view.KeyEvent.KEYCODE_SPACE, android.view.KeyEvent.KEYCODE_DPAD_CENTER,
            android.view.KeyEvent.KEYCODE_MEDIA_PLAY, android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> lastPressAt = SystemClock.uptimeMillis()
        }
        if (event.keyCode == android.view.KeyEvent.KEYCODE_BACK && event.action == android.view.KeyEvent.ACTION_UP && (applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0)
            Health.log("key", "back-up", "fullscreenOn=$fullscreenOn canceled=${event.isCanceled}")
        return super.dispatchKeyEvent(event)
    }

    // Serves Android 10-12. On Android 13+ (incl. 16's predictive back) the OnBackInvokedCallback registered in installBackHandling() runs instead.
    @SuppressLint("GestureBackNavigation")
    @Deprecated("Used below API 33; API 33+ uses OnBackInvokedCallback")
    override fun onBackPressed() { if (!handleBack()) moveTaskToBack(true) }

    /** @return true if the back press did something. */
    /** The controls' exit button: the same as Back (ask the page, and end it here when the engine does not answer, RV2). */
    /** ANS54e: is [tab] the page that is full screen now? */
    internal fun isFullscreenOf(tab: Tab): Boolean = fullscreenOn && fullscreenTab === tab

    internal fun exitFullscreenFromControls() {
        val ft = fullscreenTab ?: return
        Health.log("fullscreen", "exit-button", "asking the page to leave full screen")
        try { ft.session?.exitFullScreen() } catch (e: Exception) { Health.log("fullscreen", "exit-failed", e.toString().take(80)) }
        Io.main.postDelayed({ if (fullscreenOn && fullscreenTab === ft) endFullScreenOf(ft, "the engine did not answer the exit button") }, 600L)
    }

    private fun handleBack(): Boolean {
        // FS1: Back leaves full screen first, like every video player (it used to go back in the page's history, which only left full screen by leaving the page)
        if (fullscreenOn) {
            if (::qualitySheet.isInitialized && qualitySheet.isOpen) { qualitySheet.dismiss(); return true }   // ANS53d.2: the quality list closes first (Back from it is not "leave full screen")
            val ft = fullscreenTab
            if (ft != null && ft === current && ft.session != null) {
                Health.log("fullscreen", "back-exit", "asking the page to leave full screen")
                try { ft.session?.exitFullScreen() } catch (e: Exception) { Health.log("fullscreen", "exit-failed", e.toString().take(80)) }
                // the engine answers with "full screen ends" within moments; when it does not (a page that refuses, a dying process) Back would do nothing for good: end it here (RV2)
                Io.main.postDelayed({ if (fullscreenOn && fullscreenTab === ft) endFullScreenOf(ft, "the engine did not answer Back") }, 600L)
                return true
            }
            endFullScreenOf(null, "Back: the full-screen page is not in front or has no session") // then Back does its ordinary job
        }
        if (::miniNav.isInitialized && miniNav.onBackPressed()) return true // the small keyboard closes first
        if (sheet.isShowing) { sheet.dismiss(); return true }
        if (downloadsView?.parent != null) { closeDownloads(); return true }
        if (diagView?.parent != null) { closeDiagnostics(); return true }
        if (settingsView?.parent != null) { closeSettings(); return true }
        if (clearPanel?.parent != null) { clearPanel?.onBack(); return true }
        if (listPanel?.parent != null) { closeList(); return true }
        if (tabGrid.visibility == View.VISIBLE) { hideTabGrid(); return true }
        lookScreen?.let { it.onBack(); return true }      // THM1: from the editor to the looks, from the looks to Settings
        if (findBar.visibility == View.VISIBLE) { closeFind(); return true }
        if (suggestions.visibility == View.VISIBLE || home.suggest.visibility == View.VISIBLE || typing()) { hideSuggestions(); clearUrlFocus(); updateUi(); return true }
        if (::inline.isInitialized && inline.backPressed()) return true   // ANS55f: Back closes the film inside the page, after everything that lies over the page (the sheet, the keyboard, the tab list...) and before the page itself goes back
        val t = current ?: return false
        if (t.showHome && !t.isNewTab) { showPageAgain(t); return true } // Home laid over a page: Back returns to the page
        t.gecko.leftHome?.let { if (!it.cover.landed && !it.again && t.error == null) { backToHome(t, it); return true } }      // LV1: the page opened from Home is still on its way: Back is back to Home (the page behind it stays)
        if (t.error != null) {
            if (!(t.canGoBack && t.session != null) && backToAccountPage(t)) return true      // ACC1: the page that failed keeps its message and its Try again button for the next time it is chosen
            t.error = null
            if (t.canGoBack && t.session != null) { attachContent(t); goBack(t) } else if (t.parentId != 0L && tabs.any { it.id == t.parentId }) doCloseTab(t) else showNewTabPage(t)
            return true
        }
        if (t.canGoBack && t.session != null) { goBack(t); return true }
        if (backToAccountPage(t)) return true
        if (t.parentId != 0L && tabs.any { it.id == t.parentId }) { doCloseTab(t); return true }
        if (!t.isNewTab) { showNewTabPage(t); return true }
        return false
    }

    /** ACC1: nothing more to go back to in this account's page: the page that was left for it comes back. */
    private fun backToAccountPage(t: Tab): Boolean {
        val to = AccountPages.back(tabs, t) ?: return false
        AccountPages.wentBack(t, to); show(to)
        return true
    }

    // ================================================================== error screen actions

    private val errorListener = object : ErrorView.Listener {
        override fun retry() { current?.let { this@BrowserActivity.retry(it) } }
        override fun openSavedCopy() {
            val t = current ?: return
            val url = (t.error as? ErrorScreen.Network)?.failingUrl ?: return
            navigateTo(t, url, savedCopy = true)
        }
        override fun backToSafety() {
            val t = current ?: return
            if (!(t.canGoBack && t.session != null) && backToAccountPage(t)) return            // ACC1
            t.error = null
            if (t.canGoBack && t.session != null) { attachContent(t); goBack(t) } else showNewTabPage(t)
        }
        override fun proceedUnsafeSsl(host: String) { current?.let { it.sslBypassHosts.add(host); this@BrowserActivity.retry(it) } }
        override fun continueHttp(httpUrl: String, host: String) { current?.let { it.httpOkHosts.add(host); it.error = null; loadUrl(it, httpUrl, null) } }
        override fun proceedDangerous(url: String, host: String) { current?.let { it.dangerOkHosts.add(host); it.error = null; loadUrl(it, url, null) } }
        override fun openWifiSettings() { try { startActivity(Intent(Settings.ACTION_WIFI_SETTINGS)) } catch (e: Exception) { toast("Open Wi-Fi settings from the tablet's Settings app") } }
    }

    // ================================================================== fullscreen video (the engine draws it; we only get out of its way)

    /** The tab whose page is full screen now (RV2: only an engine "ends" from THIS tab, or the app itself when the page is gone, ends it). */
    private var fullscreenTab: Tab? = null

    /**
     * RV2 (independent review): the page that was full screen is gone or no longer in front (its session was killed, hibernated, closed or replaced): GeckoSession.close() and a dead content process never
     * send "full screen ends", so the dock, the immersive bars and the forced orientation would stay. The app ends it itself ([tab] null = whatever tab it was).
     */
    private fun endFullScreenOf(tab: Tab?, why: String) {
        val ft = fullscreenTab
        if (!fullscreenOn || ft == null || (tab != null && tab !== ft)) return
        Health.log("fullscreen", "ended-by-app", why)
        try { ft.session?.exitFullScreen() } catch (e: Exception) { /* the session is already gone */ }
        fullScreenChanged(ft, false)
    }

    internal fun fullScreenChanged(tab: Tab, on: Boolean) {
        if (!on && fullscreenTab != null && fullscreenTab !== tab) return // the late "ends" of a tab we already left: the full screen of the tab in front goes on
        fullscreenTab = if (on) tab else null
        fullscreenOn = on
        if (on && ::inline.isInitialized) inline.stop("the page went full screen")      // ANS55f
        if (!on) pageGestures?.stop()                                                          // ANS57: the window's brightness is the tablet's again
        miniNav.available = !on && prefs.miniNavToggle
        dock.visibility = if (on) View.GONE else View.VISIBLE
        progress.visibility = if (on) View.GONE else View.VISIBLE
        bars.fullscreen(on); if (on) closeLooks(false); if (pal.light) paintWindow()      // THM1
        applyImmersive(on)
        root.requestApplyInsets() // FSB1: the padding follows the bars: zero while the system hides them, their size while it keeps them
        vpTries = 0; Io.main.removeCallbacks(vpUndo); vpUndo.run() // FB4: a new full screen starts clean (the view is back to its full height)
        player.quiet = fullscreenTab?.isPrivateTab == true || (!on && player.quiet)   // a private tab's full screen is not logged or counted (kept until it has ended)
        player.fullscreen(on, prefs.fsControls == 0)                          // VP1: Kestrel's controls over the film (drawn once the page reports one)
        if (!on) { player.quiet = false; qualitySheet.dismiss() }
        if (on) { filmPictureTold = false; fsTurner.enter(); if (prefs.fullscreenBars == 1) checkBarsSoon() else { fsBarsNote = "kept: Settings > System bars in full-screen video is on Keep (the default); the page is laid out between the bars" ; Health.log("fullscreen", "bars", fsBarsNote) } } else { fsTurner.exit(); Io.main.removeCallbacks(barsCheck) } // FS1: the screen follows the tablet while a page is full screen
    }

    /**
     * FB1 (owner message 47): the system bars are hidden while a page is full screen ONLY when the person chose "Hide" (Settings > System bars in full-screen video); by default they stay and the page is laid out
     * between them, exactly as for every ordinary page, where the dock is never under a bar. alpha48 to alpha50 asked for hidden bars (alpha49 without the layout flags) and on the owner's tablet nothing changed:
     * the tablet's window manager laid the window out over the whole screen for the request while its System UI kept drawing both bars on top, and no inset says so (the insets report the bars as gone).
     * Not asking is the only layout that cannot go wrong. Debug builds only: `setprop debug.kestrel.nohide 1` never asks, whatever the setting.
     */
    private fun applyImmersive(on: Boolean) {
        if (app.kestrel.browser.diag.DebugProps.get(this, "debug.kestrel.nohide") == "1") { Health.log("fullscreen", "bars", "debug switch nohide: the system bars are NOT asked to hide (on=$on)"); return }
        val hide = on && prefs.fullscreenBars == 1
        if (Build.VERSION.SDK_INT >= 30) {
            val c = window.insetsController ?: return
            if (hide) { c.hide(WindowInsets.Type.systemBars()); c.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE } else c.show(WindowInsets.Type.systemBars())
            if (::player.isInitialized) player.setBottomInset(if (hide) navBarPx() else 0)       // VP3, see navBarPx
        } else {
            @Suppress("DEPRECATION")
            // Read-modify-write: assigning a whole new value would also clear the light status/navigation bar flags the theme set (icons invisible afterwards).
            val immersive = View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_FULLSCREEN
            @Suppress("DEPRECATION")
            val older = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN // (alpha48 set these too: cleared if they are still on)
            val dv = window.decorView
            @Suppress("DEPRECATION")
            dv.systemUiVisibility = if (hide) (dv.systemUiVisibility and older.inv()) or immersive else dv.systemUiVisibility and (immersive or older).inv()
            if (::player.isInitialized) player.setBottomInset(if (hide) navBarPx() else 0)       // VP3, see navBarPx
        }
    }

    /**
     * VP3 (owner message 49, on alpha50: "if I pull up the navigation bar, it covers the video controls"): while the system bars are hidden for a full-screen film (Settings > System bars: Hide), a swipe from the
     * bottom edge pulls the navigation bar up OVER the picture, and the controls under it cannot be used. The pulled-up bar is a TRANSIENT one (sticky immersive): Android 10 does not tell the app when it
     * comes (lab run 43776782679: no visibility callback, no inset change; its picture kp-11 shows the bar over the film), so the controls' bottom row always keeps the bar's height free while the bars are hidden.
     * The size is the one the system reports as stable (it stays the same whether the bar shows or not), else the system's dimension, else 48 dp.
     */
    private fun navBarPx(): Int {
        val wi = try { window.decorView.rootWindowInsets } catch (e: Throwable) { null }
        @Suppress("DEPRECATION")
        val fromInsets = if (wi == null) 0 else if (Build.VERSION.SDK_INT >= 30) wi.getInsetsIgnoringVisibility(WindowInsets.Type.navigationBars()).bottom else wi.stableInsetBottom
        if (fromInsets > 0) return fromInsets
        val id = resources.getIdentifier("navigation_bar_height", "dimen", "android")
        return if (id > 0) resources.getDimensionPixelSize(id) else (48 * resources.displayMetrics.density).toInt()
    }

    // ---- FSB1: what the system really did with its bars while a page is full screen (Diagnostics says it, the owner's next screenshot is no longer needed)
    private val fsBars = IntArray(4)                  // left, top, right, bottom of the system bars as the last insets reported them
    private var fsBarsNote = "no full screen yet"
    private var barsRehidden = false
    private val barsCheck = Runnable { checkBars() }
    private val rehideAfterTurn = Runnable { if (fullscreenOn && prefs.fullscreenBars == 1) { applyImmersive(true); checkBarsSoon() } }

    private fun barsSeen(l: Int, t: Int, r: Int, b: Int) { fsBars[0] = l; fsBars[1] = t; fsBars[2] = r; fsBars[3] = b }

    private fun checkBarsSoon() { barsRehidden = false; Io.main.removeCallbacks(barsCheck); Io.main.postDelayed(barsCheck, 700L) }

    /** 700 ms after full screen began: a bar that still takes room is asked to go once more (some systems miss the first request, made while the screen turns); what remains is written down. */
    /**
     * What the system bars take of the window RIGHT NOW. The decor of an Android 10 window pads itself and consumes the insets before they reach [root] (its listener always hears zero there), so the raw
     * insets of the decor view are read: the same source as the keyboard probe. Where they are not available, what the listener last heard.
     */
    private fun systemBarsNow() {
        val wi = try { window.decorView.rootWindowInsets } catch (e: Throwable) { null } ?: return
        if (Build.VERSION.SDK_INT >= 30) { val i = wi.getInsets(WindowInsets.Type.systemBars()); barsSeen(i.left, i.top, i.right, i.bottom) }
        else @Suppress("DEPRECATION") barsSeen(wi.systemWindowInsetLeft, wi.systemWindowInsetTop, wi.systemWindowInsetRight, wi.systemWindowInsetBottom)
    }

    private fun checkBars() {
        if (!fullscreenOn) return
        systemBarsNow()
        val shown = fsBars[0] > 0 || fsBars[1] > 0 || fsBars[2] > 0 || fsBars[3] > 0
        if (shown && !barsRehidden) {
            barsRehidden = true
            Health.log("fullscreen", "bars", "still showing after 700 ms (left ${fsBars[0]} top ${fsBars[1]} right ${fsBars[2]} bottom ${fsBars[3]} px): asked again")
            applyImmersive(true); root.requestApplyInsets()
            Io.main.postDelayed(barsCheck, 1500L)
            return
        }
        fsBarsNote = if (shown) "KEPT by this tablet (left ${fsBars[0]}, top ${fsBars[1]}, right ${fsBars[2]}, bottom ${fsBars[3]} px): the page is laid out inside them, so nothing of a player is under a bar"
                     else "hidden (the picture is full-bleed)"
        Health.log("fullscreen", "bars", fsBarsNote)
    }

    private fun fsBarsLine() = "Full-screen system bars: $fsBarsNote"

    // ================================================================== policy helpers used by the per-tab delegates

    /** Main-frame page on the malware / phishing list: show the warning screen instead (no shouldInterceptRequest in this engine to do it). */
    internal fun dangerousDocument(tab: Tab, url: String): Boolean {
        val fs = Engine.peek() ?: return false // lists still loading at cold start: never hold the UI thread
        val h = UrlParts.hostOf(url) ?: return false
        val s = Shields.effective(prefs, h)
        if (!s.shieldsUp || !s.blockAds || h in tab.dangerOkHosts || fs.isPageAllowed(h)) return false
        val v = fs.check(url, null, RequestType.DOCUMENT)
        if (!Verdict.isBlocked(v)) return false
        tab.loading = false
        tab.error = ErrorScreen.Dangerous(url, h, Verdict.category(v))
        errorChanged(tab)
        return true
    }

    /** Per-page state for the filter engine / Shields chip: which host this page is. */
    internal fun noteMainFrame(tab: Tab, url: String) {
        val h = UrlParts.hostOf(url)
        tab.topHost = h
        tab.mainUrl = url
        tab.shields = Shields.effective(prefs, h)
        syncEngineProtection(tab)
        tab.pageAllowed = h != null && Engine.peek()?.isPageAllowed(h) == true
    }

    /**
     * Firefox's own tracking protection (the engine's Disconnect-list blocking: a second blocker beside ours) follows the site's Shields: it is off while Shields are down for the site or its
     * "Block ads & trackers" switch is off, so a page that protection breaks (doraby.com, owner message 19) can be fixed from the Shields panel without a new release. The per-session flag
     * (GeckoSessionSettings.useTrackingProtection) is applied by the engine to the next request: PROVEN on the emulator with a tracker test entry (flag on: the third-party script is refused and
     * the shield counts it; flag off: it loads), research/TABLET_DIAG_2026-11-13.md section 2. Called BEFORE every load starts and before the panel reloads. Debug builds: `setprop debug.kestrel.notp 1` forces it off.
     */
    internal fun syncEngineProtection(tab: Tab) {
        val st = tab.session?.settings ?: return
        val on = tab.shields.let { it.shieldsUp && it.blockAds } && app.kestrel.browser.diag.DebugProps.get(this, "debug.kestrel.notp") != "1"
        if (st.useTrackingProtection != on) {
            st.useTrackingProtection = on
            Health.log("engine", "etp", "${if (tab.isPrivateTab) "private tab" else (tab.topHost ?: "?")} ${if (on) "on" else "off"}")   // PV1: a private tab's site is never named
        }
    }

    /** The https:// we chose ourselves does not work: load http:// (UPGRADE mode) or ask (STRICT). */
    internal fun httpsUnavailable(tab: Tab, httpsUrl: String): Boolean {
        val httpUrl = tab.upgradedFrom ?: HttpsPolicy.downgradeOf(httpsUrl) ?: return false
        val h = UrlParts.hostOf(httpUrl) ?: return false
        sec(tab, "https-unavailable", "host=$h mode=${Shields.effective(prefs, h).https.name.lowercase()}")
        tab.upgradedTo = null
        if (Shields.effective(prefs, h).https == HttpsPolicy.Mode.UPGRADE) {
            tab.httpOkHosts.add(h)
            loadInTab(tab, httpUrl)
        } else {
            tab.loading = false
            tab.error = ErrorScreen.HttpsUnavailable(httpUrl, h)
            errorChanged(tab)
        }
        return true
    }

    internal fun loadInTab(tab: Tab, url: String) {
        val stopOld = LeaveRule.stopBeforeAddress(tab.session != null, tab.loading)   // NAV1: the address was swapped for another one (https upgrade, a fallback): the page still loading stops first
        tab.gecko.leftHome?.let { it.asked = url; it.askedAt = SystemClock.uptimeMillis() }      // LV1: Home does not come back while this one is on its way
        Io.main.post { if (stopOld) stopLeaving(tab, "swap"); tab.session?.loadUri(url) }
    }

    // ================================================================== files, permissions

    /** ATT1: what the file chooser has done (Diagnostics). */
    internal val filePicks = app.kestrel.core.prompt.FilePickStats()

    private fun pickerCanHandle(i: Intent): Boolean = try { packageManager.queryIntentActivities(i, 0).isNotEmpty() } catch (e: Exception) { true }   // (a check that cannot be made must not stop the picker)

    /** ATT1: a page asked for a whole folder (`webkitdirectory`): Kestrel attaches files only. The page is answered at once instead of being left waiting. */
    internal fun refuseFolder() {
        filePicks.asked("a whole folder"); filePicks.folder()
        Health.log("filepick", "folder-refused", "the page asked for a whole folder")
        toast("This page asked for a whole folder. Kestrel can attach files only.")
    }

    internal fun pickFiles(mimeTypes: Array<String>?, multiple: Boolean, done: (List<Uri>) -> Unit) {
        pendingFilePick?.invoke(emptyList())
        pendingFilePick = done
        val sweepCtx = applicationContext; Io.exec { app.kestrel.core.prompt.PickStore.sweep(picksRoot(sweepCtx, false), 6L * 3_600_000L, System.currentTimeMillis()) }   // PERF14: copies older than 6 hours
        val types = app.kestrel.core.prompt.FilePickRules.mimeTypes(mimeTypes)
        filePicks.asked((if (multiple) "several files" else "one file") + ", " + (if (types == null) "no filter" else "${types.size} kind(s)"))
        Health.log("filepick", "asked", "multiple=$multiple accept=${mimeTypes?.size ?: 0} filter=${types?.size ?: 0}")
        fun intentFor(action: String): Intent {
            val i = Intent(action).addCategory(Intent.CATEGORY_OPENABLE).setType(if (types != null && types.size == 1) types[0] else "*/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE, multiple)
            if (types != null && types.size > 1) i.putExtra(Intent.EXTRA_MIME_TYPES, types.toTypedArray())
            return i
        }
        val get = intentFor(Intent.ACTION_GET_CONTENT)
        val open = intentFor(Intent.ACTION_OPEN_DOCUMENT)
        val viaGet = pickerCanHandle(get)
        if (!viaGet && !pickerCanHandle(open)) {
            // nothing on this device can choose a file: say so (it used to open an empty chooser, or nothing, and the page waited for ever)
            filePicks.noPicker(); Health.log("filepick", "no-handler", "neither GET_CONTENT nor OPEN_DOCUMENT has an app")
            pendingFilePick = null
            toast("No app on this tablet can pick a file. Install a file manager.")
            done(emptyList())
            return
        }
        val how = if (viaGet) "GET_CONTENT" else "OPEN_DOCUMENT"
        try {
            startActivityForResult(if (viaGet) Intent.createChooser(get, "Choose file") else open, REQ_FILE)
            filePicks.opened(how); Health.log("filepick", "opened", how)
        } catch (e: Exception) {
            filePicks.failed(e.toString()); Health.log("filepick", "open-failed", e.toString().take(100))
            pendingFilePick = null
            toast("Could not open the file picker.")
            done(emptyList())
        }
    }

    @Deprecated("framework callback")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == NativePlayerActivity.REQ_PAGE_FILM) { if (resultCode == NativePlayerActivity.RESULT_FAILED) video.nativeFailed(); return }   // ANS54e: Kestrel's own player could not start a web page's film
        if (backup.onResult(requestCode, resultCode, data)) return
        if (keyboardFlow.onResult(requestCode, resultCode, data)) return
        if (requestCode == REQ_FILE) {
            val cb = pendingFilePick
            pendingFilePick = null
            val uris = ArrayList<Uri>()
            if (resultCode == RESULT_OK && data != null) {
                data.data?.let { uris.add(it) }
                val clip = data.clipData
                if (clip != null) for (k in 0 until clip.itemCount) clip.getItemAt(k).uri?.let { uris.add(it) }
            }
            // content:// only: a rogue picker app could answer with file:///data/data/<this app>/... and the page would upload the browser's own files
            val given = uris.filter { it.scheme == "content" }.distinct()
            filePicks.result(given.size, resultCode); Health.log("filepick", "result", "code=$resultCode files=${given.size} dropped=${uris.size - given.size} answered=${cb != null}")
            if (given.isNotEmpty() && current?.isPrivateTab != true && !PrivateGuard.active()) { val look = given.take(3); Io.exec { for (u in look) pickedFacts(u) } }   // IMG1: what Android sees in the file (never a name; nothing while a private tab exists)
            if (given.isEmpty() || cb == null) { cb?.invoke(given); return }
            // PERF14 (owner 2026-11-23: "Photos still won't attach to claude website"; research/ATTACH_ROOT_CAUSE.md): the engine turns a picked content address into a RAW PATH and opens it itself, which Android 10 and later forbid
            // without the storage permission: the page got a File it could not read. So the file is copied (with the grant the picker gave for exactly this file) into the app's own cache and the engine is given the copy.
            val priv = current?.isPrivateTab == true
            val appCtx = applicationContext
            Io.exec {
                val copies = ArrayList<Uri>()
                for (u in given.take(MAX_PICKS)) copyPick(appCtx, u, priv)?.let { copies.add(it) }
                Io.main.post { cb.invoke(copies) }          // nothing copied = the prompt is dismissed (TabDelegates), never left waiting
            }
        }
    }

    /** PERF14: where the copies of picked files live (never shown to a page by name), and who may keep them how long: see research/ATTACH_ROOT_CAUSE.md. */
    private fun picksRoot(ctx: android.content.Context, priv: Boolean) = java.io.File(ctx.cacheDir, if (priv) "picks-private" else "picks")

    /** One picked file copied into the app's own cache, off the UI thread. Returns the copy's file:// address, or null (the reason is in the Health line; no file name is ever logged, nothing at all for a private tab). */
    private fun copyPick(ctx: android.content.Context, u: Uri, priv: Boolean): Uri? {
        val t0 = SystemClock.uptimeMillis()
        val say = !priv && !PrivateGuard.active()
        try {
            val cr = ctx.contentResolver
            var name: String? = null; var size = -1L
            cr.query(u, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME, android.provider.OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val ni = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME); if (ni >= 0 && !c.isNull(ni)) name = c.getString(ni)
                    val si = c.getColumnIndex(android.provider.OpenableColumns.SIZE); if (si >= 0 && !c.isNull(si)) size = c.getLong(si)
                }
            }
            val root = picksRoot(ctx, priv)
            root.mkdirs()
            if (size > app.kestrel.core.prompt.PickStore.MAX_BYTES) { if (say) Health.log("filepick", "copy-failed", "too big"); Io.main.post { toast("That file is too big to attach.") }; return null }
            if (size > 0 && ctx.cacheDir.usableSpace < size + (64L shl 20)) { if (say) Health.log("filepick", "copy-failed", "no room"); Io.main.post { toast("Not enough free storage to attach that file.") }; return null }
            val id = java.util.UUID.randomUUID().toString().replace("-", "").take(16)
            val file = cr.openInputStream(u)?.use { app.kestrel.core.prompt.PickStore.copy(root, id, it, name, cr.getType(u)) }
            if (file == null) { if (say) Health.log("filepick", "copy-failed", "no copy"); Io.main.post { toast("Could not read that file.") }; return null }
            if (say) Health.log("filepick", "copied", "kb=${(file.length() + 1023) / 1024} ms=${SystemClock.uptimeMillis() - t0}")
            return Uri.fromFile(file)
        } catch (e: Exception) {
            if (say) Health.log("filepick", "copy-failed", e.javaClass.simpleName)
            Io.main.post { toast("Could not read that file.") }
            return null
        }
    }

    /**
     * IMG1 (owner 2026-11-21: "I'm trying to upload screenshots to claude and it says can't process images"): what a picked file looks like to Android, off the UI thread: the type, the size, whether the picture's header can be read, whether the name has an
     * extension and how much room the cache has (the engine copies the file there for the page). One `filepick picked` line and the Diagnostics sentence; no name, no path (core FilePickFacts). Opening the file also proves the picker's permission still holds.
     */
    private fun pickedFacts(u: Uri) {
        try {
            val cr = contentResolver
            var bytes = -1L; var ext = false
            cr.query(u, arrayOf(android.provider.OpenableColumns.SIZE, android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val si = c.getColumnIndex(android.provider.OpenableColumns.SIZE); if (si >= 0 && !c.isNull(si)) bytes = c.getLong(si)
                    val ni = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME); if (ni >= 0 && !c.isNull(ni)) ext = c.getString(ni).let { n -> n.lastIndexOf('.') in 1 until n.length - 1 }
                }
            }
            val type = cr.getType(u) ?: ""
            var w = 0; var h = 0
            if (type.isEmpty() || type.startsWith("image/")) cr.openInputStream(u)?.use { st ->
                val o = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                android.graphics.BitmapFactory.decodeStream(st, null, o); w = maxOf(o.outWidth, 0); h = maxOf(o.outHeight, 0)
            }
            val f = app.kestrel.core.prompt.FilePickFacts.Picked(type, bytes, w, h, ext, cacheDir.usableSpace shr 20)
            filePicks.picked(app.kestrel.core.prompt.FilePickFacts.verdict(f))
            Health.log("filepick", "picked", app.kestrel.core.prompt.FilePickFacts.logLine(f))
        } catch (e: Exception) {
            filePicks.picked("Android could not open the picked file (" + e.javaClass.simpleName + "): the picker or its permission is the problem, not the page")
            Health.log("filepick", "picked-failed", e.javaClass.simpleName)
        }
    }

    internal fun requestAndroidPermissions(perms: Array<out String>, cb: PermissionDelegate.Callback) {
        val missing = perms.filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isEmpty()) { cb.grant(); return }
        pendingAndroidPerms?.reject()
        pendingAndroidPerms = cb
        requestPermissions(missing.toTypedArray(), REQ_PERM)
    }

    @Deprecated("framework callback")
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_PERM) {
            val cb = pendingAndroidPerms
            pendingAndroidPerms = null
            if (grantResults.isNotEmpty() && grantResults.all { it == PackageManager.PERMISSION_GRANTED }) cb?.grant() else cb?.reject()
        }
    }

    // ================================================================== dialogs

    internal fun askYesNo(title: String, message: String, yes: String, no: String, result: (Boolean) -> Unit) {
        if (isFinishing || isDestroyed) { result(false); return }
        var answered = false
        val dlg = AlertDialog.Builder(this).setTitle(title).setMessage(message)
            .setPositiveButton(yes) { _, _ -> if (!answered) { answered = true; result(true) } }
            .setNegativeButton(no) { _, _ -> if (!answered) { answered = true; result(false) } }
            .setOnCancelListener { if (!answered) { answered = true; result(false) } }
            .show()
        if ((applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0) { // the emulator lab reads the question and answers it (uiautomator cannot see this window while the page animates)
            labDialog = dlg
            Health.log("dialog", "shown", "title=${title.take(70)} | ${message.replace('\n', ' ').take(260)} | $yes/$no")
        }
    }

    private var labDialog: AlertDialog? = null

    /** JS dialogs: origin shown, only for the visible tab, and a "stop this page" checkbox after the third one. */
    internal fun jsDialog(tab: Tab, url: String, message: String, input: String?, hasCancel: Boolean, onOk: (String?) -> Unit, onCancel: () -> Unit): Boolean {
        if (tab.dialogsSuppressed || isFinishing || isDestroyed || tab !== current) { onCancel(); return true }
        tab.dialogCount++
        val host = UrlParts.hostOf(url) ?: url
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(24), dp(8), dp(24), 0) }
        box.addView(TextView(this).apply { text = if (message.length > 2000) message.take(2000) + "…" else message; textSize = 16f; setTextColor(pal.fg) })
        var field: EditText? = null
        if (input != null) { field = EditText(this).apply { setText(input); setSingleLine() }; box.addView(field) }
        var stop: CheckBox? = null
        if (tab.dialogCount >= 3) { stop = CheckBox(this).apply { text = "Stop this page from showing more dialogs"; setTextColor(pal.muted) }; box.addView(stop) }
        var answered = false
        val b = AlertDialog.Builder(this).setTitle("$host says").setView(box)
            .setPositiveButton("OK") { _, _ -> if (!answered) { answered = true; if (stop?.isChecked == true) tab.dialogsSuppressed = true; onOk(field?.text?.toString()) } }
            .setOnCancelListener { if (!answered) { answered = true; onCancel() } }
        if (hasCancel) b.setNegativeButton("Cancel") { _, _ -> if (!answered) { answered = true; if (stop?.isChecked == true) tab.dialogsSuppressed = true; onCancel() } }
        b.show()
        return true
    }

    internal fun askAuth(host: String, realm: String, onOk: (String, String) -> Unit, onCancel: () -> Unit) {
        if (isFinishing || isDestroyed) { onCancel(); return }
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(24), dp(8), dp(24), 0) }
        val user = EditText(this).apply { hint = "Username"; setSingleLine() }
        val pass = EditText(this).apply { hint = "Password"; setSingleLine(); inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD }
        box.addView(user); box.addView(pass)
        var answered = false
        AlertDialog.Builder(this).setTitle("Sign in to $host").setMessage(realm.ifBlank { null }).setView(box)
            .setPositiveButton("Sign in") { _, _ -> if (!answered) { answered = true; onOk(user.text.toString(), pass.text.toString()) } }
            .setNegativeButton("Cancel") { _, _ -> if (!answered) { answered = true; onCancel() } }
            .setOnCancelListener { if (!answered) { answered = true; onCancel() } }
            .show()
    }

    /** `<select>` menus and option lists (the engine hands us the choices; option groups are flattened). */
    internal fun showChoice(choices: Array<PromptDelegate.ChoicePrompt.Choice>, multiple: Boolean, onPick: (Array<PromptDelegate.ChoicePrompt.Choice>) -> Unit, onCancel: () -> Unit) {
        if (isFinishing || isDestroyed) { onCancel(); return }
        val flat = ArrayList<PromptDelegate.ChoicePrompt.Choice>()
        fun add(c: PromptDelegate.ChoicePrompt.Choice) {
            val sub = c.items
            if (sub != null) sub.forEach { add(it) } else if (!c.separator) flat.add(c)
        }
        choices.forEach { add(it) }
        val labels = flat.map { it.label ?: "" }.toTypedArray()
        var answered = false
        val b = AlertDialog.Builder(this).setOnCancelListener { if (!answered) { answered = true; onCancel() } }
        if (multiple) {
            val checked = BooleanArray(flat.size) { flat[it].selected }
            b.setMultiChoiceItems(labels, checked) { _, i, on -> checked[i] = on }
                .setPositiveButton("OK") { _, _ -> if (!answered) { answered = true; onPick(flat.filterIndexed { i, _ -> checked[i] }.toTypedArray()) } }
                .setNegativeButton("Cancel") { _, _ -> if (!answered) { answered = true; onCancel() } }
        } else {
            b.setItems(labels) { _, i -> if (!answered) { answered = true; onPick(arrayOf(flat[i])) } }
        }
        b.show()
    }

    private var dateDialog: android.app.Dialog? = null

    /**
     * AH3 F30: a page's date, time, date-and-time or month field, asked with Android's own dialogs (there was no answer at all, so a tap on such a field did nothing). [min] / [max] / [value] are the page's texts
     * (core [app.kestrel.core.prompt.DateField] reads them; what it cannot read counts as "not given"). [done] gets the text for the page, or null for cancel, exactly once.
     */
    internal fun askDateTime(tab: Tab, kind: app.kestrel.core.prompt.DateField.Kind, value: String?, min: String?, max: String?, done: (String?) -> Unit): () -> Unit {
        var answered = false
        fun answer(s: String?) { if (!answered) { answered = true; dateDialog = null; done(s) } }
        if (isFinishing || isDestroyed || tab !== current || homeShown(tab)) { answer(null); return {} }
        val f = app.kestrel.core.prompt.DateField
        val start = f.parse(kind, value) ?: java.time.LocalDateTime.now()
        fun open(d: android.app.Dialog, onGone: () -> Unit) { d.setOnDismissListener { onGone() }; dateDialog = d; try { d.show() } catch (e: Exception) { answer(null) } }
        fun askTime(day: java.time.LocalDate?) {
            var picked = false
            open(android.app.TimePickerDialog(this, { _, h, m -> picked = true; answer(f.text(kind, day ?: start.toLocalDate(), h, m)) }, start.hour, start.minute, android.text.format.DateFormat.is24HourFormat(this))) { if (!picked) answer(null) }
        }
        if (kind == app.kestrel.core.prompt.DateField.Kind.TIME) askTime(null)
        else {
            var picked = false
            val d = android.app.DatePickerDialog(this, { _, y, m, day ->
                picked = true
                val date = java.time.LocalDate.of(y, m + 1, day)
                if (kind == app.kestrel.core.prompt.DateField.Kind.DATETIME) askTime(date) else answer(f.text(kind, date, 0, 0))
            }, start.year, start.monthValue - 1, start.dayOfMonth)
            try {
                val zone = java.time.ZoneId.systemDefault()
                fun ms(t: java.time.LocalDate) = t.atStartOfDay(zone).toInstant().toEpochMilli()
                val lo = f.parse(kind, min)?.toLocalDate(); val hi = f.parse(kind, max)?.let { f.lastDay(kind, it.toLocalDate()) }
                if (lo == null || hi == null || !lo.isAfter(hi)) { lo?.let { d.datePicker.minDate = ms(it) }; hi?.let { d.datePicker.maxDate = ms(it) } }
            } catch (e: Exception) { /* a limit the dialog refuses: the page checks its own limits anyway */ }
            open(d) { if (!picked) answer(null) }
        }
        return { if (!answered) { try { dateDialog?.dismiss() } catch (e: Exception) { /* its window is gone */ }; answer(null) } }
    }

    /**
     * A script on a page has been running for a long time (AY1, owner message 39: "I see this prompt ... too much. Automatically have the browser wait without showing a prompt. If it is waiting too long I
     * will close the tab myself"): the answer is always WAIT and nothing is shown. The engine asks again after the next interval if the script is still busy, and every answer is counted for Diagnostics
     * (`gecko.slowScript.waited`) so a page that keeps the engine busy is visible there.
     */
    internal fun askSlowScript(tab: Tab): GeckoResult<SlowScriptResponse> {
        tab.slowScriptAt = SystemClock.uptimeMillis()
        val n = Health.count("gecko.slowScript.waited")
        if (n == 1 || n % 20 == 0) Health.log("gecko", "slow-script-waited", "n=$n " + (if (tab.isPrivateTab) "private tab" else tab.url.take(60)))
        return GeckoResult.fromValue(SlowScriptResponse.CONTINUE)
    }

    // ================================================================== downloads, external links, long-press

    internal fun download(tab: Tab, url: String, userAgent: String?, contentDisposition: String?, mime: String?, length: Long, nameOverride: String? = null, headers: Map<String, String>? = null, redirected: Boolean = false) {
        val name = nameOverride ?: Downloads.fileName(url, contentDisposition, mime)
        val account = tab.account                                                                    // ACC1: the login the page has NOW: the question below can stand while the tab goes elsewhere
        val limit = prefs.dataSaver.confirmDownloadBytes(NetworkMonitor.metered)
        val big = limit >= 0 && (length < 0 || length >= limit)
        val risky = Downloads.isRisky(name, mime)
        val cleartext = url.startsWith("http://", ignoreCase = true) // on a hotspot the carrier can read or change an unencrypted download
        // RX4-X2: a download nobody tapped (a timer clicking a hidden link, a redirect to a file) asks first; the owner's own address and own buttons never count as "by itself"
        val now = SystemClock.uptimeMillis()
        val guard = app.kestrel.core.download.DownloadGuardRules.Input(
            touchAgeMs = if (lastTouchAt == 0L) Long.MAX_VALUE else now - lastTouchAt, ownerNavigation = tab.pendingNav != null && now - tab.pendingNavAt < 15_000L, risky = risky, big = big, cleartext = cleartext,
            fromBlob = url.startsWith("blob:", ignoreCase = true), ownRequest = nameOverride != null || headers != null, declinedAgoMs = autoDownloadDeclinedAt[declineKey(tab, url)]?.let { now - it } ?: Long.MAX_VALUE,
            touchToPageStartMs = if (tab.gecko.pageStartedAt == 0L || lastTouchAt == 0L) Long.MIN_VALUE else tab.gecko.pageStartedAt - lastTouchAt, pageItself = url == tab.gecko.pageStartUrl || redirected) // RV4: a tapped link that redirects to the file (a release asset, a drive link) is still the page's own link
        when (app.kestrel.core.download.DownloadGuardRules.decide(guard)) {
            app.kestrel.core.download.DownloadGuardRules.Verdict.GO -> { startDownload(url, userAgent, contentDisposition, mime, tab, account, nameOverride, headers); leaveDownloadTab(tab); return }
            app.kestrel.core.download.DownloadGuardRules.Verdict.REFUSE_QUIETLY -> {
                if (!tab.isPrivateTab) { Health.count("download.autoRefused"); Health.log("download", "auto-refused", UrlParts.hostOf(url) ?: "") }
                app.kestrel.browser.net.HandedOver.streams.drop(url, account) // PDL1: nobody will read the engine's stream of this file
                toast("Blocked another download this page started by itself"); leaveDownloadTab(tab); return
            }
            app.kestrel.core.download.DownloadGuardRules.Verdict.ASK -> { /* the question below */ }
        }
        val byItself = app.kestrel.core.download.DownloadGuardRules.byItself(guard)
        if (byItself && !tab.isPrivateTab) { Health.count("download.autoAsked"); Health.log("download", "auto-asked", "${UrlParts.hostOf(url) ?: ""} age=${if (guard.touchAgeMs == Long.MAX_VALUE) -1 else guard.touchAgeMs}ms") }
        val size = if (length >= 0) NewTabPage.fmtBytes(length) else "unknown size"
        val msg = buildString {
            val note = app.kestrel.core.download.DownloadGuardRules.note(guard)
            if (note.isNotEmpty()) append(note).append("\n\n")
            append(name).append("\nFrom: ").append(UrlParts.hostOf(url) ?: "unknown site").append("\nSize: ").append(size)
            if (cleartext) append("\n\nThis download is not encrypted: your mobile carrier or anyone on the network could read or change the file.")
            if (big) append("\n\nYou're on a metered connection (your phone's hotspot). This may use a lot of mobile data.")
            if (risky) append("\n\nThis type of file can install software or run code. Only continue if you trust the site.")
        }
        // RV7: one such question per tab at a time: a page that fires file after file would stack a dialog for each; while one is open the rest are refused quietly
        if (byItself) {
            if (!autoQuestionTabs.add(tab.id)) { Health.count("download.autoRefused"); app.kestrel.browser.net.HandedOver.streams.drop(url, account); toast("Blocked another download this page started by itself"); leaveDownloadTab(tab); return }
        }
        askYesNo(if (byItself) "A page started a download" else "Download this file?", msg, "Download", "Cancel", { ok ->
            if (byItself) autoQuestionTabs.remove(tab.id)
            if (ok) startDownload(url, userAgent, contentDisposition, mime, tab, account, nameOverride, headers)
            else {
                app.kestrel.browser.net.HandedOver.streams.drop(url, account) // PDL1: declined: the engine's stream of the file is let go (the page sees its download cancelled)
                if (byItself) autoDownloadDeclinedAt[declineKey(tab, url)] = SystemClock.uptimeMillis() // the next self-started downloads of this SITE in this tab are refused quietly for a minute
            }
            leaveDownloadTab(tab)
        })
    }

    /** RV7: the decline is remembered per tab AND site (the next site opened in the tab starts clean); the tabs that have a "page started a download" question open now. */
    private val autoDownloadDeclinedAt = HashMap<String, Long>()
    private val autoQuestionTabs = HashSet<Long>()
    private fun declineKey(tab: Tab, url: String) = "${tab.id}|${UrlParts.hostOf(url) ?: ""}"

    /** A tab whose only "page" was the download link has nothing to show: back to the page it came from, to Home, or closed when a page opened it. */
    private fun leaveDownloadTab(tab: Tab) {
        if (tab.pendingNav == null || !tabs.contains(tab)) return // a link on a real page: that page is still there
        tab.pendingNav = null
        tab.loading = false; tab.progress = 0
        when {
            tab.prevUrl.isNotEmpty() -> { tab.url = tab.prevUrl; updateUi() }
            tab.behind -> closePage(tab)                                                             // ACC1: only this account's page, not the tab
            tab === current && backToAccountPage(tab) -> closePage(tab)
            tab.parentId != 0L && tabs.any { it.id == tab.parentId } -> doCloseTab(tab)
            else -> showNewTabPage(tab)
        }
    }

    private fun startDownload(url: String, ua: String?, cd: String?, mime: String?, tab: Tab, account: String?, nameOverride: String? = null, given: Map<String, String>? = null) {
        val go = {
            // Referer = the page's ORIGIN only (never the full URL: it can carry tokens / search terms); a video file found by the sniffer brings the headers its player used (a server that checks "who is asking")
            val headers = HashMap<String, String>()
            if (given != null) headers.putAll(given)
            else UrlParts.parse(tab.url)?.let { headers["Referer"] = "${it.scheme}://${it.hostForAuthority}/" }
            // a video named like a release, or one whose own name says nothing on a page that names the episode, is saved as "Ozark S02E05.mp4" (owner message 26, AL6); every other file keeps the server's name
            val raw = nameOverride ?: Downloads.fileName(url, cd, mime)
            val named = if (nameOverride == null) MediaNames.friendlyFileName(raw, mime, tab.title, tab.url, UrlParts.hostOf(tab.url) ?: "", tab.nameClues) else raw
            // PDL1: a download the engine handed over with its own stream starts from it when only it can make the file (a service worker's stream, blob:), or asks the site first and keeps the stream as a fallback
            val kind = app.kestrel.browser.net.HandedOver.kindFor(url, account)
            val onId: ((Long) -> Unit)? = when (kind) {
                app.kestrel.core.download.FETCHER_ONE_SHOT -> { id -> DownloadController.startNow(this, id) }                                                       // the page waits with its stream: no place in a queue behind other files
                app.kestrel.core.download.FETCHER_HANDED -> { id -> if (DownloadController.isPhoneRow(id)) app.kestrel.browser.net.HandedOver.streams.drop(url, account) } // the phone took the download over: the stream is not needed
                else -> null
            }
            DownloadController.enqueue(this, Source(url, tab.url.takeIf { it.isNotEmpty() }, named, mime, headers, fetcher = kind, priv = tab.isPrivateTab, meteredOk = true, nameFixed = nameOverride != null || named != raw, account = account), onId)
            askNotificationPermissionOnce() // the banner at the top says "Download started" (DownloadPopup); no toast any more
        }
        if (tab.isPrivateTab) askYesNo("Download from a private tab?", "The file is saved in your Downloads folder and stays there after you close the private tab. Kestrel keeps no record of it.", "Download", "Cancel", { ok -> if (ok) go() else app.kestrel.browser.net.HandedOver.streams.drop(url, account) })
        else go()
    }

    private var askedNotifications = false
    /** Android 13+: the progress notification needs the user's OK once. The downloads run either way (the service is visible in the task manager). */
    internal fun askNotificationPermissionOnce() {
        if (askedNotifications || Build.VERSION.SDK_INT < 33) return
        askedNotifications = true
        if (checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 77)
    }

    // ---- the Downloads screen

    private var downloadsView: DownloadsScreen? = null

    private fun showDownloads() {
        if (::inline.isInitialized) inline.stop("a screen opened over the page")      // ANS55f: nothing plays under Settings, the lists or Downloads
        if (downloadsView?.parent != null) return
        hideKeyboard()
        val v = DownloadsScreen(this, pal, object : DownloadsScreen.Listener {
            override fun open(v: DownloadView) { openDownload(v) }
            override fun share(v: DownloadView) { shareDownload(v) }
            override fun confirm(title: String, message: String, yes: String, then: () -> Unit) { askYesNo(title, message, yes, "Keep", { ok -> if (ok) then() }) }
            override fun close() { closeDownloads() }
        })
        downloadsView = v
        root.addView(v, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        downloadPopup.suppress(true) // the full list is open: the small window would only repeat it
    }

    private var downloadsKeepOnce = false      // CF2-F1: set just before a file is opened or shared from the list, so coming back finds the list
    private fun closeDownloads() { downloadsView?.let { root.removeView(it) }; downloadsView = null; if (::downloadPopup.isInitialized) downloadPopup.suppress(lookScreen != null) }

    private val inspecting = HashSet<Long>() // downloads whose file is being looked into before it opens (RV6)

    private fun openDownload(v: DownloadView) {
        val uri = v.destUri ?: run { toast("The file is not available"); return }
        val go = {
            downloadsKeepOnce = true
            try { startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse(uri), v.mime ?: "*/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)) }
            catch (e: Exception) { downloadsKeepOnce = false; toast("No app on this tablet can open this file") }
        }
        val installerMaybe = v.name.endsWith(".apk", true) || v.name.endsWith(".xapk", true) || v.mime == "application/vnd.android.package-archive" || app.kestrel.core.download.ApkIdentity.extensionCanLie(v.name)
        val risky = Downloads.isRisky(v.name, v.mime)
        if (!installerMaybe) {
            if (risky) askYesNo("Open this file?", "${v.name} can install software or run code. Only open it if you trust where it came from.", "Open", "Cancel", { ok -> if (ok) go() }) else go()
            return
        }
        // RX4-X1: look inside before anything opens: what is it, and does it pretend to be Kestrel? (IO thread: the signature check of a big file takes a moment)
        val appCtx = applicationContext
        // RV6: the user-awaited lane (Io.exec is the one nice-13 thread of the tidy-up and the picture saves), and one look at a time per file: a second tap while it reads must not start the player twice
        if (!inspecting.add(v.id)) return
        Io.fast {
            val info = try { ApkInspect.read(appCtx, Uri.parse(uri)) } catch (e: Throwable) { null }
            Io.ui {
                inspecting.remove(v.id)
                if (info == null) {
                    if (risky) askYesNo("Open this file?", "${v.name} can install software or run code. Only open it if you trust where it came from.", "Open", "Cancel", { ok -> if (ok) go() }) else go()
                    return@ui
                }
                val offer = UpdateManager.state.offer
                // RV3: a page controls a file's name and size (Content-Disposition, Content-Length: both are public on the release), so they prove nothing. What a page cannot set is WHERE the file was saved:
                // only the Updates screen asks the download manager for the app-private place.
                val fromUpdater = offer != null && v.kind == app.kestrel.core.download.DEST_APP_PRIVATE && v.name == offer.apkName
                when (app.kestrel.core.download.ApkIdentity.verdict(info.pkg, packageName, fromUpdater)) {
                    app.kestrel.core.download.ApkIdentity.Verdict.OWN_UPDATE_OK -> go()
                    app.kestrel.core.download.ApkIdentity.Verdict.REFUSE_LOOKALIKE -> {
                        if (!v.priv) { Health.count("download.lookalikeRefused"); Health.log("download", "lookalike-refused", info.pkg) } // RV9: nothing kept for a private download
                        askYesNo(app.kestrel.core.download.ApkIdentity.LOOKALIKE_TITLE, app.kestrel.core.download.ApkIdentity.LOOKALIKE_TEXT, "Delete the file", "Leave it", { del -> if (del) DownloadController.remove(v.id, true) })
                    }
                    app.kestrel.core.download.ApkIdentity.Verdict.SHOW_FACTS -> {
                        val words = app.kestrel.core.download.ApkIdentity.dangerousWords(info.permissions)
                        askYesNo("Open this app installer?", app.kestrel.core.download.ApkIdentity.facts(info.label, info.pkg, info.permissions.size, words, info.installedLabel, info.sameSigner), "Open", "Cancel", { ok -> if (ok) go() })
                    }
                }
            }
        }
    }

    private fun shareDownload(v: DownloadView) {
        val uri = v.destUri ?: run { toast("The file is not available"); return }
        val i = Intent(Intent.ACTION_SEND).setType(v.mime ?: "*/*").putExtra(Intent.EXTRA_STREAM, Uri.parse(uri)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        downloadsKeepOnce = true
        try { startActivity(Intent.createChooser(i, "Share file")) } catch (e: Exception) { downloadsKeepOnce = false; toast("Nothing to share with") }
    }

    internal fun externalLaunch(tab: Tab, url: String, userGesture: Boolean): Boolean {
        if (!userGesture) return true // a page cannot launch apps on its own (redirect / script): ignored, and not even parsed
        val plan = ExternalIntents.plan(this, url)
        if (plan == null) { toast("Blocked a link that isn't a web page"); return true }
        val go = {
            try { startActivity(plan.intent) } catch (e: Exception) {
                val fb = plan.fallbackUrl
                if (fb != null) navigateTo(tab, fb) else toast("No app can open this link")
            }
        }
        if (!plan.needsConfirm) { go(); return true }
        val host = UrlParts.hostOf(tab.url) ?: "This page"
        askYesNo("Open ${plan.appLabel ?: "another app"}?", "$host wants to leave the browser and open an app.", "Open", "Cancel", { ok -> if (ok) go() })
        return true
    }

    internal fun longPress(tab: Tab, el: ContentDelegate.ContextElement) {
        val link = el.linkUri
        val src = el.srcUri
        when {
            el.type == ContentDelegate.ContextElement.TYPE_VIDEO || el.type == ContentDelegate.ContextElement.TYPE_AUDIO ->
                video.longPress(tab, src, link) { url -> val t = newTabInternal(tab, tab.isPrivateTab); show(t); navigateTo(t, url) }
            link != null -> linkMenu(tab, link, if (el.type == ContentDelegate.ContextElement.TYPE_IMAGE) src else null)
            el.type == ContentDelegate.ContextElement.TYPE_IMAGE && src != null -> imageMenu(tab, src)
        }
    }

    private fun linkMenu(tab: Tab, url: String, imageUrl: String? = null) {
        val labels = ArrayList<String>(); val acts = ArrayList<() -> Unit>()
        val web = NavPolicy.isWebUrl(url)
        if (web) { labels.add("Open in new tab"); acts.add { openInBackground(tab, url) } }
        if (web && !tab.isPrivateTab) { labels.add("Open in private tab"); acts.add { val t = newTabInternal(null, privateTab = true); show(t); navigateTo(t, url) } }
        labels.add("Copy link address"); acts.add { copy(url) }
        labels.add("Share link"); acts.add { share(url) }
        if (imageUrl != null && NavPolicy.isWebUrl(imageUrl)) { labels.add("Download image"); acts.add { startDownload(imageUrl, null, null, null, tab, tab.account) } }
        if (video.available(tab)) { labels.add("Download video from this page"); acts.add { video.show(tab) } }
        AlertDialog.Builder(this).setTitle(url.take(80)).setItems(labels.toTypedArray()) { _, i -> acts[i]() }.show()
    }

    /**
     * "Open in new tab" from a long-press: the page loads in a tab BEHIND the one in front and the foreground stays exactly where it is (owner 2026-11-13). The new tab is a regular session that is
     * told it is not visible (less memory, the engine still loads it); it counts as recently used so the live-tab limit hibernates an older tab first, never this one and never the tab in front.
     */
    private fun openInBackground(from: Tab, url: String) {
        val t = newTabInternal(from, from.isPrivateTab) // a private tab opens a private tab: it lives in the same window kind
        t.lastActive = System.currentTimeMillis()
        navigateTo(t, url)                              // creates the session and loads; attachContent() runs only for the tab in front, so the view does not change
        t.session?.setActive(false)
        enforceLiveLimit()
        updateUi()                                      // the tab counter in the dock
        scheduleSave()
        toast("Opened in a new tab")
    }

    private fun imageMenu(tab: Tab, url: String) {
        val web = NavPolicy.isWebUrl(url)
        val labels = ArrayList<String>(); val acts = ArrayList<() -> Unit>()
        if (web) {
            labels.add("Open image in new tab"); acts.add { val t = newTabInternal(tab, tab.isPrivateTab); show(t); navigateTo(t, url) }
            labels.add("Download image"); acts.add { startDownload(url, null, null, null, tab, tab.account) }
        }
        labels.add("Copy image address"); acts.add { copy(url) } // a data: image can only be copied, never opened or downloaded from here
        if (video.available(tab)) { labels.add("Download video from this page"); acts.add { video.show(tab) } }
        AlertDialog.Builder(this).setTitle(url.take(80)).setItems(labels.toTypedArray()) { _, i -> acts[i]() }.show()
    }

    /** True when it is in the clipboard ([said] is shown then). */
    internal fun copyText(text: String, said: String = "Copied"): Boolean = copy(text, said)

    private fun copy(text: String, said: String = "Copied"): Boolean {
        // AH3 F38: "Copied" only when the clipboard took it
        val ok = try { getSystemService(ClipboardManager::class.java)?.let { it.setPrimaryClip(ClipData.newPlainText("link", text)); true } ?: false } catch (e: Exception) { false }
        toast(if (ok) said else "Could not copy")
        return ok
    }

    companion object {
        /** AUD9 C4: stand-ins in the live-diagnostics facts for what is read from disk on the worker. */
        private const val DISK_LOOKS = "\u0001looks\u0001"
        private const val DISK_SCRIPTLETS = "\u0001scriptlets\u0001"
        private const val REQ_FILE = 1001
        private const val MAX_PICKS = 30   // PERF14: files copied for one attach
        @Volatile private var picksWiped = false   // PERF14: the copies of picked files are removed once per process start (an Activity re-created by a turn of the screen must not take away a file the page is about to upload)
        private const val REQ_PERM = 1002
        private const val PULL_ARM_DP = 64f // chip travel at which letting go reloads (about 107 dp of finger travel)
        private const val PULL_MAX_DP = 84f
        /** A page that said a script has been running a long time cannot answer a long press: the touch detector takes over (AY2). The engine asks again every 20 s while the script runs, so a stuck page keeps this fresh, and a page whose script finished is normal again after this long. */
        private const val SLOW_PAGE_MS = 30_000L
        /** A long press that the page reports this long after the finger lifted is still the press that was just made (the page's answer takes a moment on a slow page). */
        private const val OPEN_SPACE_FRESH_MS = 2_000L
    }
}
