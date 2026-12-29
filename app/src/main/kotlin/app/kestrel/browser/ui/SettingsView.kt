package app.kestrel.browser.ui

import android.app.AlertDialog
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import app.kestrel.browser.R
import app.kestrel.browser.data.Prefs
import app.kestrel.core.shield.DataSaver
import app.kestrel.core.url.HttpsPolicy

interface SettingsListener {
    /** THM1: Settings > Appearance > Theme and layout (Kestrel G): the looks and the editor for bars, menu and Home. */
    fun openLooks() {}
    /** OPT1: Settings > Auto-tune (Kestrel G): open the automatic optimizer screen. */
    fun openAutoTune() {}
    /** KR1: the person turned "Keep the page ready when I leave" off: a hold that is running ends now. */
    fun keepReadyOff() {}
    /** ND1d: Settings > Live diagnostics > the two recording buttons (Kestrel G): [load] true = reload the page in front and record its load, false = record 25 seconds of what the person does now. */
    fun recordProfile(load: Boolean) {}
    /** VF2d-4c: the drawing mode the engine of this process was started with, null before it started or in a build without such an engine. */
    fun drawModeRunning(): app.kestrel.core.gfx.DrawGuard.Mode? = null
    /** VF2e-1: the names of the switches changed since the engine started that it reads only at its start (see core StartOnly); empty = nothing waits for a restart. */
    fun restartWaiting(): List<String> = emptyList()
    /** VF2d-4c: save the tabs, end the whole process (the keep-ready hold included) and open Kestrel again, so a setting that is only read at process start applies. */
    fun restartNow() {}
    fun closeSettings()
    fun prefsChanged()
    fun clearBrowsingData()
    /** The "Show the last page right away" switch went off: delete the saved pictures. */
    fun lastLookOff() {}
    /** Settings > "Tidy storage now" (AO4): run the storage tidy now and say what it freed. */
    fun tidyStorage() {}
    /** Settings > "Forget what the keyboard learned" (AU2): the glide keyboard's own words, word habits and thumb habit are deleted. */
    fun forgetGlide() {}
    /** Settings > "Export / Import what the keyboard learned" (AX1): a plain-text file of the words, word habits, corrections and glide shapes the keyboard learned, to take to another keyboard. */
    fun exportKeyboard() {}
    fun importKeyboard() {}
    /** Settings > "Send what the keyboard learned to Swoop" (owner request 17): one explicit hand-over of the mini keyboard's memory to the Swoop app. */
    fun handOverToSwoop() {}
    fun resetMiniGeometry() {}
    /** Settings > "Reset the downloads window" (FD1): the small download window goes back to the top right corner at its first size. */
    fun resetDownloadWindow() {}
    fun resetSiteShields()
    fun updateFiltersNow()
    fun resetDataCounter()
    fun filterStatus(): String
    fun dataUsed(): String
    fun aboutLines(): List<Pair<String, String>>
    /** Settings > Back up & restore (owner AA3-7): write the backup file now / pick a backup file to bring back. */
    fun backupNow() {}
    fun restoreFromFile() {}
    /** Settings > Live diagnostics > Send now (LD1): the Diagnostics text as it is now (called on the UI thread); the caller scrubs every line before anything is stored or sent. */
    fun liveDiagSnapshot(): () -> String = { "" }   // AUD8 F9: called on the UI thread, the returned builder runs on the worker
}

/** Settings: plain scrolling rows, no AndroidX preference library. */
class SettingsView(private val ctx: Context, private val pal: Pal, private val prefs: Prefs, private val l: SettingsListener) : LinearLayout(ctx) {
    private val body = LinearLayout(ctx)
    private val scroller = ScrollView(ctx)
    /** THM1: how far down the list is: coming back from the look screen it stands where it was, also when it was built again in new colours. */
    var scrollAt: Int get() = scroller.scrollY; set(v) { scroller.post { scroller.scrollTo(0, v) } }
    /** VF2e-1: always on screen under the list (not inside it, so it is there whatever the scroll position) while a switch that is read only at the engine's start has been changed: ONE real restart for all of them. */
    private val restartBar = LinearLayout(ctx).apply { orientation = VERTICAL; visibility = GONE }
    /** The titles of the sections, in order, as the last [rebuild] listed them (tests and [openAll]). */
    private val titles = ArrayList<String>()

    companion object {
        /**
         * ND1 (owner 2026-11-27: "Use the newest diagnostics and improve the browser as much as possible"): the newest upload caught the UI thread blocked for 2.4 s while Settings opened (`ui STALL 2360ms`:
         * about 130 rows with long explanations, every one of them built and measured on the UI thread of a 4 x Cortex-A53 tablet, on every open and on every [rebuild] after a switch). A section's rows are now
         * built only while the section is open: Settings opens with the headers only (a few dozen views), a tap on a header builds that one section (about ten rows), and the choice is remembered until the app
         * is closed. The rows themselves, their texts and what they do are unchanged.
         */
        private val OPEN = HashSet<String>()

        /** Tests: start from the first-run state (every section closed). */
        internal fun forgetOpenSections() { OPEN.clear() }
    }

    init {
        orientation = VERTICAL
        setBackgroundColor(pal.windowBg)
        isClickable = true
        val header = LinearLayout(ctx).apply { orientation = HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setBackgroundColor(pal.chromeBg); setPadding(ctx.dp(4), 0, ctx.dp(8), 0) }
        header.addView(iconButton(ctx, R.drawable.ic_back, "Back", pal.fg) { l.closeSettings() })
        header.addView(label(ctx, "Settings", 20f, pal.fg, bold = true).apply { setPadding(ctx.dp(8), 0, 0, 0) })
        addView(header, LayoutParams(LayoutParams.MATCH_PARENT, ctx.dp(56)))
        body.orientation = VERTICAL
        addView(scroller.apply { addView(body); isFillViewport = true }, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
        addView(restartBar, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        rebuild()
    }

    /** VF2e-1: shows or hides the restart bar from what the engine says has changed since it started. Called after every rebuild and every switch. */
    private fun refreshRestartBar() {
        restartBar.removeAllViews()
        val names = l.restartWaiting()
        restartBar.visibility = if (names.isEmpty()) GONE else VISIBLE
        if (names.isEmpty()) return
        restartBar.setBackgroundColor(pal.chromeBg)
        restartBar.addView(View(ctx).apply { setBackgroundColor(pal.divider) }, LayoutParams(LayoutParams.MATCH_PARENT, 1))
        val row = LinearLayout(ctx).apply { orientation = VERTICAL; setPadding(ctx.dp(16), ctx.dp(10), ctx.dp(16), ctx.dp(10)); minimumHeight = ctx.dp(56); isClickable = true; background = ripple(pal.fg, null, 0f) }
        row.addView(label(ctx, "Restart Kestrel now", 16f, pal.fg).apply { includeFontPadding = true })
        row.addView(label(ctx, app.kestrel.core.gfx.StartOnly.note(names), 13f, pal.muted).apply { setPadding(0, ctx.dp(2), 0, 0); includeFontPadding = true })
        row.setOnClickListener { l.restartNow() }
        restartBar.addView(row, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
    }

    fun rebuild() {
        refreshRestartBar()
        body.removeAllViews()
        card = null
        titles.clear()
        section("Search") {
            choice("Search engine", Prefs.ENGINES.map { it.name }, Prefs.ENGINES.indexOfFirst { it.id == prefs.searchId }.coerceAtLeast(0)) { prefs.searchId = Prefs.ENGINES[it].id }
            toggle("Search suggestions from Google", "On (default): as you type words in the search field, Google's suggestions show under it (type comp, see computer, composition notebook...). Tap one to search it. Only what you typed is sent, after a short pause in typing; never an address you are typing, never in a private tab. Off: only your history and bookmarks are suggested.", prefs.searchSuggestions) { prefs.searchSuggestions = it }
            toggle("Lighter Google results (experiment)", "Off (default): Google's usual results page. On: Google's \"Web\" view (links only: no AI overview, answer boxes or carousels), a much lighter page for this tablet. Only Google, only searches you type here. Try it for a day, then Send now in Live diagnostics: the numbers say if it helps.", prefs.googleLite) { prefs.googleLite = it }
        }

        section("Privacy & security (defaults for every site)") {
            choice("HTTPS", listOf("Off", "Upgrade when possible", "Strict: warn before plain HTTP"), prefs.httpsMode.ordinal) { prefs.httpsMode = HttpsPolicy.Mode.values()[it] }
            toggle("Block ads & trackers", "Network blocking with EasyList, EasyPrivacy and uBlock lists", prefs.shieldAds) { prefs.shieldAds = it }
            toggle("Hide ad spaces & cookie banners", null, prefs.shieldCosmetic) { prefs.shieldCosmetic = it }
            if (app.kestrel.browser.Flavor.hasScriptlets) toggle("Fix ad and anti-adblock scripts", "Runs the small fixes the blocking lists have for a site inside the page, before its own scripts: they stop pop-up openers, \"turn off your ad blocker\" walls, ad injectors and countdown timers, and they cut the ad parts out of what some video players and feeds receive. A blocked ad file is also answered with a harmless empty one, so a player that waits for its ad code starts the video. The sites' own terms may forbid this, and a few players may then play less smoothly. Turn it off if a site breaks, or switch Shields off for that one site.", prefs.shieldScripts) { prefs.shieldScripts = it }
            if (app.kestrel.browser.Flavor.hasAdSkipper) toggle("Skip ads inside video players (YouTube and others)", "While an ad plays inside a video, mutes it, speeds it up, presses its Skip button and closes banner ads over it, then puts the sound back; it also removes YouTube's \"ad blockers are not allowed\" box. YouTube's terms forbid this: YouTube may show warnings or limit playback, more likely when you are signed in. Turn it off if a video misbehaves. A site with Shields off is exempt.", prefs.skipVideoAds) { prefs.skipVideoAds = it }
            if (app.kestrel.browser.Flavor.hasTapSeek) toggle("Tap the video bar to jump", "Tap the bar under a video (the red line on YouTube) or slide along it and the video jumps to that place, like in other browsers. Kestrel only does it when the page itself did not jump the video, so a player that works is never overruled; it stays out of live streams, ads, volume sliders and hidden controls. Turn it off if a video player misbehaves.", prefs.tapSeek) { prefs.tapSeek = it }
            if (app.kestrel.browser.Flavor.hasVideoBar) choice("Video controls", listOf("Automatic (default): tap a video that has no controls and Kestrel shows its own bar: play, pause, seek, mute, full screen", "Always: tap any video and the bar shows, also on players that have their own controls", "Off: never"), prefs.videoControls) { prefs.videoControls = it; l.prefsChanged() }
            if (app.kestrel.browser.Flavor.hasEmbedWait) toggle("Embeds wait for a tap", "Video and social players inside a page (YouTube, Vimeo, Facebook, Instagram...) show a tap-to-load box instead of starting by themselves: pages open faster. Each site can override it in its Shields panel.", prefs.shieldEmbeds) { prefs.shieldEmbeds = it }
            if (app.kestrel.browser.Flavor.hasInstantBack) toggle("Instant Back", "On (default): a page that tells the browser not to keep it (feeds, chat sites, dashboards) is kept anyway, so Back shows it at once instead of loading it again over the hotspot behind a picture. Every normal visit still asks the site for the newest page; only Back and Forward use the kept copy. Never in a private tab, and never for mail, banking, payment, sign-in or account pages. Clear browsing data removes the copies. It also makes Back faster on ordinary pages: when you tap a link, the page you leave stops downloading what it had not finished (late ad and tracker files you never saw), so the engine can keep the page itself for Back; pictures that were still arriving may be missing when you come back. Off: Back loads those pages again.", prefs.instantBack) { prefs.instantBack = it }
            if (app.kestrel.browser.Flavor.hasPopupGuard) toggle("Block pop-ups & forced redirects", "Refuses new tabs and page jumps you did not ask for, such as the ad tab a video site opens when you press play. A small icon shows at the bottom for two seconds: tap it to open the page in a new tab", prefs.blockPopups) { prefs.blockPopups = it }
            if (!app.kestrel.browser.Flavor.shieldsEngineWide) toggle("Block cross-site cookies", null, prefs.shieldCookies) { prefs.shieldCookies = it }   // Kestrel G: the engine isolates cross-site cookies itself, always
            toggle("Block fingerprinting", if (app.kestrel.browser.Flavor.shieldsEngineWide) "Applies to every site in normal tabs, from the next page you open. Private tabs always have it on" else null, prefs.shieldFingerprint) { prefs.shieldFingerprint = it }
            toggle("Clear browsing data when the app is closed", "Cookies, cache, history and saved site settings and your open tabs, the next time it opens after you swipe it away", prefs.clearOnExit) { prefs.clearOnExit = it }
            toggle("Limit looping page clips", "Many pages play a row of small silent looping clips as decoration. Each playing clip makes the whole page slower to draw on this tablet. With this on, such a clip plays only while it is on screen, one at a time (the most visible one), and none while you scroll; the others show their picture and start again when there is room. No video bar is ever drawn over them either way. Off: the page plays them as it wants.", prefs.limitClips) { prefs.limitClips = it }
            toggle("Keep the engine's memory when it is not short", "Android tells the browser about low memory even when 350 MB or more are free (this tablet does it every time you leave the app). The page engine then throws away its picture caches, its frozen Back pages and the compiled script code of the pages you use, which makes them slower again. With this on, those signals are held while plenty of memory is free and passed on when it is short or the engine was ended in the last 6 hours. Off: every signal reaches the engine, as in older versions.", prefs.holdFalseTrims) { prefs.holdFalseTrims = it }
            toggle("After a long break, wait with the last page", "When you open the browser four hours or more after you left it, it starts on Home with a Continue line and loads the last page only when you tap it (Firefox for Android does the same). A heavy page costs this tablet many seconds at every start. Off: the last page loads at once, whatever the break.", prefs.lazyStart) { prefs.lazyStart = it }
            toggle("Show the last page right away", "When the browser opens it shows a picture of the page you left, sharp, while the real page loads under it. The picture stays on this tablet. Turn this off and the pictures are deleted.", prefs.lastLook) { prefs.lastLook = it; if (!it) l.lastLookOff() }
            button("Clear browsing data now", "History, cookies, cache and permissions. You choose the sites to stay signed in to.") { l.clearBrowsingData() }
            button("Tidy storage now", "Deletes old update files and installers, cache older than 3 weeks, old crash reports, stopped downloads older than 2 weeks and pictures of closed tabs. It also happens by itself about once a day. Nothing you are using is touched.") { l.tidyStorage() }
            if (app.kestrel.browser.Flavor.hasMiniNav) button("Export what the old mini keyboard learned", "The browser now types only with Swoop; this is the memory of the small keyboard it had before. Saves one plain-text file in Downloads with those words, word pairs, corrections and glide shapes, to take to another keyboard. Do it before you uninstall Kestrel: the memory is deleted with the app. The file lists words you typed: keep it private.") { l.exportKeyboard() }
            if (app.kestrel.browser.Flavor.hasMiniNav) button("Import what the old mini keyboard learned", "Pick such a file from Downloads. It is added to the old mini keyboard's memory (so it can be handed to Swoop); the same file twice changes nothing.") { l.importKeyboard() }
            if (app.kestrel.browser.Flavor.hasMiniNav && app.kestrel.browser.SwoopLink.isInstalled(ctx)) button("Send what the old mini keyboard learned to Swoop", "One tap hands the words, word pairs and corrections the old mini keyboard learned to your Swoop keyboard. Swoop shows what is in it and adds it only when you tap Import. From now on Kestrel types with Swoop itself, so there is nothing more to send.") { l.handOverToSwoop() }
            if (app.kestrel.browser.Flavor.hasMiniNav) button("Forget what the old mini keyboard learned", "The browser now types only with Swoop. The old mini keyboard's memory (your words, glide shapes and thumb habit from before) is still on this tablet; this deletes all of it.") { confirm("Forget what the old mini keyboard learned?", "Your own words, word habits, glide shapes and thumb habit for glide typing will be deleted.", "Forget") { l.forgetGlide() } }
            button("Reset per-site Shields", "Forget the choices you made in the Shields panel") { confirm("Reset per-site Shields?", "Every site goes back to the defaults above.", "Reset") { l.resetSiteShields() } }
        }

        section("Data saver (off: this hotspot is unmetered)") {
            choice("Level", listOf("Off (recommended: no data limit)", "Standard: confirm big downloads, no autoplay", "Strict: no images until tapped, no web fonts"), prefs.dataSaver.ordinal) { prefs.dataSaver = DataSaver.values()[it]; l.prefsChanged() }
            info("Data used by this browser", l.dataUsed())
            button("Reset data counter", null) { l.resetDataCounter(); rebuild() }
        }

        if (app.kestrel.browser.Flavor.hasDownloadEngine) section("Downloads") {
            val limits = listOf(0, 2048, 1024, 500, 250)
            choice("Speed limit (all downloads together)", listOf("No limit", "2 MB/s", "1 MB/s", "500 KB/s", "250 KB/s"), limits.indexOf(prefs.dlLimitKBps).let { if (it < 0) 0 else it }) {
                prefs.dlLimitKBps = limits[it]; app.kestrel.browser.download.DownloadController.setSpeedLimit(limits[it])
            }
            toggle("Slow downloads while a page loads or a video plays", "Downloads drop to about 150 KB/s while the page you are looking at is loading, and to about 250 KB/s while Kestrel's own player plays a video (about 1 MB/s for both while LinkMeter's Fast Wi-Fi is on, which has room for both), then speed up again: pages open faster and films do not stall during a big download", prefs.dlYield) { prefs.dlYield = it; app.kestrel.browser.download.DownloadController.setYieldToPages(it) }
            info("Why a limit", "A phone hotspot has one radio: a big download that takes all of it makes browsing crawl. A limit leaves room for the page you are reading; it also saves data when a download is not urgent.")
            if (app.kestrel.browser.Flavor.hasPdfViewer) toggle("Open PDF files in the page", "Off (default): a PDF is downloaded, as Chrome and Brave do on a phone; open it from Downloads with any PDF app. On: the browser's own PDF viewer shows it in the tab, which can take a long time and a lot of memory on this tablet (a bank or broker statement may never finish).", prefs.pdfInPage) { prefs.pdfInPage = it; l.prefsChanged() }
            choice("Downloads at the same time", listOf("1", "2 (default)", "3"), prefs.dlActive - 1) { prefs.dlActive = it + 1 }
            choice("Connections per download", listOf("Automatic (recommended)", "1", "2", "3"), prefs.dlConns) { prefs.dlConns = it }
            info("When it applies", "The speed limit changes at once. The other two apply the next time the browser starts.")
        }

        if (app.kestrel.browser.Flavor.hasPhoneHelper) section("Phone helper (Kestrel Courier: off by default, finished work)") {
            app.kestrel.browser.download.PageProxy.refresh()                    // fresh numbers from the phone for the next time this screen is built (only while this section is shown)
            info("When you need it", "Not with LinkMeter's Fast Wi-Fi: while a VPN is on, this helper rests by itself (a second relay on top of it only adds a hop). It is for the normal hotspot, where the phone's own connection is faster than the capped hotspot.")
            info("What it does", "Your phone downloads the file over its own connection and sends it to this tablet over the hotspot wifi when it has it. The download looks and works the same here, with live progress. You need the small Kestrel Courier app on the phone, with the hotspot on.")
            // ONE switch for everything (the main menu has the same one): off = downloads, videos and pages all go through the hotspot only; on = all of it. The fine choices exist only while it is on.
            toggle("Phone helper", "One switch for everything the phone does for this tablet: downloads, videos and pages. Off: nothing goes through the phone. The main menu has the same switch once a phone is paired.", app.kestrel.browser.download.PhoneBridge.masterOn(ctx)) { on ->
                if (on && !app.kestrel.browser.download.PhoneBridge.paired(ctx)) { rebuild(); pairDialog(thenOn = true) } // it cannot be on without a phone: pair first, then it comes on
                else { app.kestrel.browser.download.PhoneBridge.setMaster(ctx, on); rebuild() }
            }
            if (app.kestrel.browser.download.PhoneBridge.masterOn(ctx)) {
                choice("Downloads and videos", listOf("When the phone is there", "Always: wait for the phone"), (prefs.phoneMode - 1).coerceIn(0, 1)) { prefs.phoneMode = it + 1; app.kestrel.browser.download.PhoneBridge.modeChanged(ctx) }
                toggle("Load pages through the phone", "Pages are fetched by the phone with its own connection, which the carrier does not slow down like the hotspot. Needs Kestrel Courier 0.1.0-alpha3 or newer on the phone. If the phone stops answering, pages load directly by themselves.", prefs.pagesViaPhone) { prefs.pagesViaPhone = it; app.kestrel.browser.download.PageProxy.refresh(); rebuild() }
                info("Pages", app.kestrel.browser.download.PageProxy.line(ctx))
            }
            button("Pair with the phone", if (app.kestrel.browser.download.PhoneBridge.paired(ctx)) "Paired. Tap to type another code or to forget this one." else "Type the code the Courier app shows") { pairDialog() }
            button("Test the phone link", "Measures the wifi to the phone, the phone's internet and this tablet's internet, and says whether it is worth it (uses about 40 MB)") { linkTest() }
            info("Phone link", app.kestrel.browser.download.PhoneBridge.statusLine(ctx))
            info("Good to know", "The phone's data plan pays for these downloads, and the phone works harder (battery, heat). Private tabs' downloads and app updates are always done by the tablet itself; pages in private tabs also go through the phone (it sees which sites, not what you read). If the phone cannot do a download (or a video it cannot convert), the tablet does it and the row says why.")
        }

        section("Appearance") {
            if (app.kestrel.browser.Flavor.hasLooks) button("Theme and layout: ${Looks.theme.title}", "Pick a look for the whole browser, move the bars, and choose which buttons, menu entries and parts of the Home screen you want and where") { l.openLooks() }     // THM1
            if (Looks.theme.glow) {
            choice("Neon glow", listOf("Off", "Steady", "Subtle pulse"), prefs.neon) { prefs.neon = it; app.kestrel.browser.ui.Neon.mode = it; app.kestrel.browser.ui.Neon.refresh(); rebuild() }
            info("The glow right now", app.kestrel.browser.ui.Neon.status().replaceFirstChar { it.uppercase() })
            }
            if (app.kestrel.browser.Flavor.hasScrollFeel) {
                choice("Scroll feel", listOf("Standard (Firefox's own)", "Smoother (default): pre-draws about twice the screen around your finger, answers touches sooner", "Smoothest: pre-draws even more (more memory), lower top fling speed"), prefs.scrollFeel) {
                    prefs.scrollFeel = it; l.prefsChanged()
                }
            }
            if (app.kestrel.browser.Flavor.hasTabBudget) {
                choice("Tabs kept ready", listOf("Automatic (default): as many as the free memory allows (2 to 8), so switching tabs and Back stay instant", "Few (2): least memory; the others load again when you open them", "Many (6): more tabs stay ready; Android may then close the browser sooner when memory runs out"), prefs.tabsKept) {
                    prefs.tabsKept = it; l.prefsChanged()
                }
            }
            if (app.kestrel.browser.Flavor.hasPageProcs) {   // CPF1 F2 (research/CPF1_CLAUDE_PROTON_FREEZE.md)
                choice("Page processes", listOf("Two (default): tabs are shared between two page processes, so a page that keeps one busy (claude.ai loading, a heavy site) does not freeze the tabs in the other. A little more memory while two or more tabs are open", "One: least memory; every tab waits while one page is busy (the old way)"), prefs.pageProcs) {
                    prefs.pageProcs = it; l.prefsChanged()
                }
            }
            if (app.kestrel.browser.Flavor.hasKeepReady) {
                choice("Keep the page ready when I leave", listOf("Off: Android may take the page's memory a few minutes after you leave, and it loads again when you come back", "15 minutes", "1 hour (default): while you are in another app or the screen is off, Kestrel holds one quiet notification so Android takes other things first and the page, with what you typed, is still there when you come back (heavy pages like claude.ai need 25 to 30 seconds to load again). It uses the page's memory meanwhile", "3 hours"), prefs.keepReady) {
                    prefs.keepReady = it; l.prefsChanged()
                    if (it == 0) l.keepReadyOff()
                }
            }
            if (app.kestrel.browser.Flavor.hasScrollFeel) {
                toggle("Double-tap to zoom", "Off (default): a tap opens a link at once. On: double-tap a page to zoom in, but on pages wider than the screen (Desktop site) every tap then waits about a quarter of a second. Pinching always works.", prefs.doubleTapZoom) { prefs.doubleTapZoom = it; l.prefsChanged() }
                toggle("Zoom to the text box you tap", "On (default): the page zooms to a text box when you tap it. Turn it off if typing starts slowly: small boxes then stay small until you pinch.", prefs.inputAutoZoom) { prefs.inputAutoZoom = it; l.prefsChanged() }
            }
            if (app.kestrel.browser.Flavor.hasMiniNav) toggle("Mini navigation panel (long press open space)", "Long press an open spot on a page (not a link, a picture, a video, a button, a field or text) and a small black floating panel appears under your finger, with Back, Home, Forward and an address bar with its own small keyboard, so the browser can be used with one hand wherever it is comfortable. A long press on a link still gives the link's own options. Long press the panel itself (not its keys) and drag to carry it anywhere; it stays where you put it. To close it: long press an open spot ABOVE the panel, or tap the little bar on top of it, or carry it (long press, then drag) onto the large X that appears at the bottom of the screen. It stays hidden until you long press an open spot again. Slide your finger sideways on the space key to move the text cursor. Turn this off to give every long press back to the page.", prefs.miniNavToggle) { prefs.miniNavToggle = it; l.prefsChanged() }
            if (app.kestrel.browser.Flavor.hasMiniNav) button("Reset the downloads window", "The small downloads window floats: press its title bar or long press it and drag to move it anywhere, drag the mark at its bottom left corner to make it bigger or smaller, double tap that mark to put it back. This puts it back at the top right at its first size.") { l.resetDownloadWindow() }
            if (app.kestrel.browser.Flavor.hasMiniNav) button("Reset the navigation panel's position", "Long press the panel and drag to move it anywhere (or drag the small bar on top of it). This puts it back under the top right corner. The keyboard itself is always Swoop's: its size and look are set in Swoop.") { l.resetMiniGeometry() }
            if (app.kestrel.browser.Flavor.hasPullRefresh) toggle("Pull down to refresh", "Drag a page down from its top edge to reload it", prefs.pullRefresh) { prefs.pullRefresh = it }
            choice("Dark pages", listOf("Automatic", "Always", "Never"), prefs.webDark) { prefs.webDark = it }
            choice("Text size", listOf("75%", "100%", "125%", "150%", "175%", "200%"), listOf(75, 100, 125, 150, 175, 200).indexOfFirst { it >= prefs.textZoom }.let { if (it < 0) 1 else it }) {
                prefs.textZoom = listOf(75, 100, 125, 150, 175, 200)[it]
            }
        }

        if (app.kestrel.browser.Flavor.hasNetworkLab) {
            section("Video & page animation") {
                toggle("Videos start only when I press play", "On (default): no video on any site loads, buffers or starts until you press play on it, and only the picture the site shows for it is downloaded, so a page with videos costs no video data. Off: sites may start and preload their videos as other browsers let them (it uses your data); only for a site that stops working with this on.", prefs.videoPressToPlay) { prefs.videoPressToPlay = it; l.prefsChanged() }
                choice("Web videos play in", listOf("Kestrel's own player (default): a film on a web page that Kestrel's player can play (a file, or a stream with a playlist address) plays THERE when you press play: smooth on this tablet, follows how you hold it, has the quality list; Back returns to the page. A film it cannot play (YouTube-style players) plays in the page. Works while Videos start only when I press play (above) is on", "Kestrel's own player, only in full screen: the page's own player until you go full screen", "The page's own player: Kestrel takes nothing over (the Save video sheet still has Play in Kestrel's player)"), prefs.webVideoMode) { prefs.webVideoMode = it; l.prefsChanged() }
                toggle("Play web videos inside the page", "On (default): the film plays over the page's own video box, with the page around it; it follows the page when you scroll, and only the full-screen button opens the full-screen player. A film that cannot be placed there (one inside an embedded frame, for example) keeps playing in the page's own player: Kestrel never opens full screen by itself. Off: it always opens full screen. Works while Web videos play in (above) is not the page's own player", prefs.webInline) { prefs.webInline = it }
                toggle("Video gestures", "On (default), like VLC, no long press needed: drag sideways on the film to go forward or back (the farther you drag, the bigger the jump; drag also up or down for a finer step; the film moves when you let go); drag up or down on the left side for brightness and on the right side for volume. A double tap on a side jumps 10 seconds and puts the controls away. In the player inside the page a vertical drag that starts in the middle strip (or on the page around the film) still scrolls the page", prefs.videoGestures) { prefs.videoGestures = it }
                toggle("Gestures inside the page need a long press", "Off (default): in the player inside the page, dragging on the film seeks and changes the brightness and volume at once. On: a plain drag on the film scrolls the page as it did in alpha60, and the gestures start only after you rest a finger on the film for a moment. Works while Video gestures (above) is on", prefs.videoGesturesHold) { prefs.videoGesturesHold = it }
                choice("Video formats offered to sites", listOf("Automatic (default): a site is never offered a format above what this tablet's chips play in hardware (VP9 above 1080p at 30 frames a second, for instance), so it sends one they can play; a format with no chip here (AV1) is not offered at all", "H.264 only: the smoothest and the most compatible; more data on a slow link", "Everything the engine can decode: least data, but VP9 and AV1 can run in software and stutter"), prefs.videoCodecs) { prefs.videoCodecs = it; l.prefsChanged() }
                choice("Picture size from sites", listOf("Automatic (default): no bigger than this screen can show (a stream's 1080p rung is not offered on this tablet: sites' players pick it by default, and it takes more than twice the work of 720p for no sharper picture here)", "Off: whatever the site offers", "At most 480p", "At most 720p", "At most 1080p"), prefs.videoCap) { prefs.videoCap = it; l.prefsChanged() }
                toggle("At most 30 frames a second", "Off (default). On: sites are told this tablet plays no video above 30 frames a second, so a 60 frame video comes at 30: half the pictures to decode and draw, and half the data. It acts on pages you open next (within a minute), not on a video that already plays.", prefs.videoFps30) { prefs.videoFps30 = it; l.prefsChanged() }
                if (app.kestrel.browser.Flavor.hasFullscreenTurn) choice("Picture of Kestrel's own player", listOf("Automatic (default): the graphics chip draws each picture of the film onto a screen layer of its own (Android 13 or older), as sharp as the sharper picture while the window is not redrawn for every picture, so a 60 frame film stays smooth. Where that cannot run, or if it ever stopped the app, the sharper picture for films up to 30 frames a second and the smoother one above that" + (if (prefs.vidOwnGaveUp) " (it stopped the app once on this tablet, so Automatic no longer tries it)" else ""), "Always sharper: the GPU draws the film into the window; 50 and 60 frame films can stutter", "Always smoother: the screen draws the film as its own layer; a little softer", "Always the graphics chip on its own layer (Android 13 or older): the first choice of Automatic, tried even after it once stopped the app; if it fails Kestrel goes back to the smoother picture by itself"), prefs.videoPicture) { prefs.videoPicture = it; if (it == app.kestrel.core.media.VideoPicture.OWN) prefs.vidOwnGaveUp = false; l.prefsChanged() }
                choice("Protected video (DRM)", listOf("Ask when a site wants it (default; only if this tablet supports it)", "Never"), prefs.videoDrm) { prefs.videoDrm = it; l.prefsChanged() }
                if (app.kestrel.browser.Flavor.hasFullscreenTurn) choice("Turn the screen for full-screen video", listOf("Automatic: turn the tablet or press the rotate button and the picture turns, also when Android's rotation lock is on; and a wide video held upright starts sideways by itself", "Follow the tablet (default): the screen turns when you turn the tablet or press the rotate button, also when Android's rotation lock is on; it never turns by itself", "Off: only what a site asks for itself"), prefs.fullscreenTurn) { prefs.fullscreenTurn = it; l.prefsChanged() }
                if (app.kestrel.browser.Flavor.hasFullscreenTurn) choice("System bars in full-screen video", listOf("Keep (default): the status bar and the navigation bar stay on screen and the video fills the space between them, so a player's controls are never under a bar", "Hide: the picture fills the whole screen. Only for a tablet that really hides its bars: some keep drawing them over the player's controls, then use Keep"), prefs.fullscreenBars) { prefs.fullscreenBars = it; l.prefsChanged() }
                if (app.kestrel.browser.Flavor.hasFullscreenTurn) choice("Full-screen video controls", listOf("Kestrel's (default): tap the picture to show or hide the controls, double-tap a side to jump 10 seconds, the middle to play or pause; the site's own play bar is put away while they show (its ad buttons stay, but caption or quality buttons that sit in that bar go with it: choose the page's own to have them); they are never under a system bar and never laid out late by the page", "The page's own: whatever the site draws (Kestrel adds nothing in full screen)"), prefs.fsControls) { prefs.fsControls = it; l.prefsChanged() }
                toggle("Measure scrolling on real pages", "Off (default). On: while you scroll a page, Kestrel counts how many screen updates came late and shows the totals in Diagnostics (\"Real scrolling\"). Turn it on for a day, scroll as usual, then copy Diagnostics to send it. It does work only while a page is scrolling.", prefs.measureScroll) { prefs.measureScroll = it; l.prefsChanged() }
                toggle("Calm pages", "Sites are told you prefer less motion, animated GIF pictures play once and a scroll a page asks to be smooth jumps at once. Off (default): pages animate and scroll smoothly, as in Firefox and Brave; some sites use animation to hide their loading symbol, so with this on it can stay on screen.", prefs.calmPages) { prefs.calmPages = it; l.prefsChanged() }
                toggle("Lighter motion (experiment)", "Every fade-in, slide-in and spinner of a page ends within a millisecond: the picture changes at once instead of over a few hundred milliseconds. A page that animates all the time (the film site's recordings show about 30 transitions and 70 animations in 15 seconds of scrolling) costs the tablet a redraw of the page for each step of them. A spinner may stand still and a menu appear at once; the page works as before. The page's own scripts are not touched. Off by default. Applies to the next page you open.", prefs.lightMotion) { prefs.lightMotion = it; l.prefsChanged() }
            }
        }

        if (app.kestrel.browser.Flavor.hasPullRefresh) {
            section("App updates") {
                toggle("Look for updates by itself", "Every time the app opens (at most every 3 hours) and once a day in the background: one tiny request", prefs.autoUpdateCheck) { prefs.autoUpdateCheck = it; app.kestrel.browser.update.ReleaseCheckJob.reschedule(ctx) }
                toggle("Download updates in the background", "On by default. The new app (it carries the Firefox engine, the ad-blocking fixes and the site fixes) is fetched by itself; you only tap Install. Uses the download service, so it continues with the screen off; about 92 MB per release", prefs.autoUpdateDownload) { prefs.autoUpdateDownload = it }
                toggle("Install by itself when Android allows", "Android 12 and newer only; Android 10 always shows its own Install screen, so you get a notification to tap", prefs.autoUpdateInstall) { prefs.autoUpdateInstall = it }
            }
        }

        section("Filter lists") {
            info("Status", l.filterStatus())
            button("Update now", "Downloads only what changed (usually a few MB at most)") { l.updateFiltersNow() }
            toggle("Extra tracker lists", "Adds AdGuard Tracking Protection and HaGeZi Light to the blocking lists: more cookie-sync and tracker requests are stopped (about 3 MB more to download the first time, a little more memory). A page that stops working: turn Shields off for that site. Switching it starts the update now.", prefs.extraTrackerLists) { prefs.extraTrackerLists = it; l.updateFiltersNow() }
            choice("Ad-blocking lists: update", listOf("Every day (recommended)", "Every week", "Only when I tap Update"), prefs.updatePolicy) { prefs.updatePolicy = it }
            toggle("Only on unmetered networks", "A hotspot counts as metered, so leave this off if you want updates over it", prefs.updateUnmeteredOnly) { prefs.updateUnmeteredOnly = it }
        }

        if (app.kestrel.browser.Flavor.hasAutoTune) {
            section("Auto-tune") {
                button("Auto-tune: find the best settings for this tablet", "Starts Kestrel again and again with your settings or with one speed setting changed, measures every start with fixed test pages and keeps a setting only when it is proven better and better again on fresh starts. Snapshot (about 5 minutes, changes nothing), Standard (about 2 hours) or Overnight (on the charger). You can pause or stop, and your own settings come back; if anything goes wrong, close Kestrel and open it again: it starts with your own settings. Every run writes a full report for an AI helper (saved in Downloads, and sent to your private repository if diagnostics sending is on).") { l.openAutoTune() }
                // ATV2h (Muse B9): what Auto-tune applied, read from the one place it writes engine settings (Undo is on the Auto-tune screen; a result belongs to one engine version, so it is not in the backup)
                info("What Auto-tune applied", prefs.optPrefs.lines().filter { it.contains('=') }.map { it.trim().replace("=", " = ") }.ifEmpty { listOf("no engine setting: the engine runs Kestrel's own settings") }.joinToString("\n"))
            }
        }

        if (app.kestrel.browser.Flavor.hasNetworkLab) {
            section("Network lab (for slow pages)") {
                info("Right now", app.kestrel.core.net.NetProfile.effective(app.kestrel.browser.download.PhoneBridge.profileInput(ctx)).text + if (app.kestrel.browser.net.NetworkMonitor.vpn) " Your switches below come back when the VPN goes away." else "")
                info("How to use it", "Change ONE switch, load the same site twice, then open Diagnostics > Page loads and compare the times. Keep what is faster.")
                toggle("Encrypted DNS (DNS over HTTPS)", "On: your carrier cannot read or rewrite which sites you look up. Off: the tablet's own DNS, which can be quicker on a hotspot", prefs.dohOn) { prefs.dohOn = it; l.prefsChanged() }
                toggle("Warm up connections", "Opens the connection to a site a moment before you open it, which saves about a second on a slow link: the top address-bar suggestion (a site you visited before), the first search results, a link while your finger is on it. A few KB each; the site sees a connection from your phone's address even if you then do not open it. Never in private tabs, never with Data saver.", prefs.preconnect) { prefs.preconnect = it }
                toggle("HTTP/3 (QUIC)", "Off can help when the hotspot's carrier slows down UDP traffic; sites then use HTTP/2", prefs.http3On) { prefs.http3On = it; l.prefsChanged() }
                toggle("Look up links ahead", "Firefox looks up the web addresses of the links on a page before you tap one, so a tap saves one lookup (maybe 50 to 150 ms). The DNS server also sees addresses of links you never tap. On by default; off while Data saver is on and while a private tab is in front.", prefs.labDnsPrefetch) { prefs.labDnsPrefetch = it; l.prefsChanged() }
                toggle("Site fixes from Mozilla", "Applies Firefox's own fixes for sites that break in other browsers (hundreds of sites: banners that say your browser is unsupported, phone pages that open as desktop pages, broken sign-in scripts). Starts a few seconds after the first page has loaded and adds about the memory of one small extension. Takes effect at once. Kestrel G only.", prefs.siteFixes) { prefs.siteFixes = it; l.prefsChanged() }
                toggle("Bigger network buffer", "Passes the downloaded bytes on in bigger pieces. Helps a fast link (Fast Wi-Fi) a little; no effect on the slow hotspot.", prefs.labBuffer) { prefs.labBuffer = it; l.prefsChanged() }
                toggle("Show text sooner while a web font loads", "Text in a web font appears after half a second in a plain font instead of staying invisible for up to 3 seconds, then swaps. Pages may jump a little when the font arrives. On by default.", prefs.labFontDelay) { prefs.labFontDelay = it; l.prefsChanged() }
                // GL2b (owner 2026-11-26: undrawn cut-off pictures and text): ONE choice instead of Safe drawing + Software drawing + trial. The mode that cut text (graphics chip with the engine's own shortcuts) cannot be picked.
                choice("How pages are drawn", listOf("The processor: slower, never leaves a part of a page undrawn", "The graphics chip, with fixes (default): about twice as many pictures a second, and nothing cut off or undrawn on the owner's tablet so far"), app.kestrel.core.gfx.DrawGuard.choiceOf(prefs.labSoft, prefs.drawTrial)) {
                    val (soft, trial) = app.kestrel.core.gfx.DrawGuard.valuesOf(it)
                    prefs.labSoft = soft; prefs.drawTrial = trial; prefs.drawTrialStart = 0L; prefs.drawTrialFails = 0L; prefs.drawTrialWhy = ""; prefs.drawNote = ""; l.prefsChanged()
                    // ATV5b (2026-12-12: the tablet changed from the graphics chip to the processor between two Auto-tune runs and no log said who): every change made here is in the diagnostics
                    app.kestrel.browser.diag.Health.log("engine", "draw-choice", "set in Settings: " + (if (soft) "the processor" else "the graphics chip, trial $trial"))
                    rebuild()   // VF2d-4c: the "Drawing right now" line and the restart button follow the choice
                }
                // VF2d-4c (owner 2026-12-04: "I think the notification which keeps pages alive in memory kept kestrel from restarting"): the engine reads this once per process
                val drawRunning = l.drawModeRunning()
                app.kestrel.core.gfx.DrawGuard.runningNote(drawRunning, prefs.labSoft, prefs.drawTrial)?.let { info("Drawing right now", it) }
                if (prefs.drawNote.isNotEmpty()) info("Kestrel changed this by itself", prefs.drawNote.replaceFirstChar { it.uppercase() } + ".")
                else if (prefs.drawTrialWhy.isNotEmpty()) info("The graphics chip switched itself off", prefs.drawTrialWhy.replaceFirstChar { it.uppercase() } + ".")
                info("About drawing", "The graphics chip with the fixes is the default (owner, 2026-12-05: it scrolled and drew about twice as smoothly in the recordings and nothing was cut off). With the processor every page is drawn by the four slow cores: no graphics-driver fault can leave a part of a page undrawn, but pages draw about 6 pictures a second after they load, typing and scrolling wait for it, and a heavy page shows its first picture after 15 seconds instead of 2. Brave and Chrome draw on the graphics chip. This tablet's graphics driver once left bands of text and pictures undrawn when the engine used its own drawing shortcuts, so with the graphics chip Kestrel always turns those shortcuts off, plus the two Mali paths Mozilla's bug reports name. If parts of a page are still missing, open the menu and tap Parts of the page are missing: the second report within 3 days switches Kestrel to the processor by itself. If Kestrel cannot start with the graphics chip, it switches itself to the processor. Takes effect the next time Kestrel starts (the Restart Kestrel now bar appears at the bottom; closing the app is not enough while Kestrel keeps pages ready). Every upload records the mode and the reports.")
                // YL2 (core PageA11y, research/YTLITE_SAME_TABLET_2026-12-03.md): the engine's own accessibility (a second copy of every page for assistive apps) is on for ANY accessibility service; Automatic leaves it off unless a screen reader is on
                choice("Page accessibility (screen readers)", app.kestrel.core.a11y.PageA11y.CHOICES, prefs.a11yMode) { prefs.a11yMode = it; prefs.a11yFails = 0L; prefs.a11yWhy = ""; prefs.a11yBefore = -1; app.kestrel.browser.diag.Health.log("engine", "a11y-choice", "set in Settings: " + app.kestrel.core.a11y.PageA11y.modeName(it)); rebuild() }
                val a11ySnap = app.kestrel.browser.diag.A11yState.read(ctx)
                info("Page accessibility, right now", app.kestrel.core.a11y.PageA11y.settingsNote(prefs.a11yMode, a11ySnap, app.kestrel.browser.diag.A11yState.runningOff == true))
                // VF2k (owner 2026-12-05: "it keeps showing i have 1 accessibility service on"): which one it is (its label, on this screen only) and the way to Android's own switch for it
                app.kestrel.core.a11y.PageA11y.servicesNote(a11ySnap, app.kestrel.browser.diag.A11yState.names(ctx), app.kestrel.browser.diag.A11yState.runningOff == true)?.let { info("Which accessibility service", it) }
                if (a11ySnap.anyOn) button("Open Android's accessibility settings", "Where an accessibility service is switched off. Kestrel cannot do it for you.") {
                    try { ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (e: Exception) { /* a tablet without that screen */ }
                }
                if (prefs.a11yWhy.isNotEmpty()) info("Kestrel changed this by itself", prefs.a11yWhy.replaceFirstChar { it.uppercase() } + ".")
                info("About page accessibility", app.kestrel.core.a11y.PageA11y.ABOUT)
                toggle("Calmer redrawing (experimental)","The engine redraws a page at most 30 times a second instead of 60. Pages that animate while they load (spinners, skeleton blocks, moving banners) cost the tablet half the drawing work, which leaves more of it for the page's own loading, most of all with Software drawing on. Scrolling and video are not limited. Off by default, and best left off: on this tablet Auto-tune measured it twice as a loss (animations 53 % less smooth) and typing waited 43 % longer, while page loads were not clearly faster. Takes effect when Kestrel starts (the Restart Kestrel now bar appears at the bottom after you change it).", prefs.labFps30) { prefs.labFps30 = it; l.prefsChanged() }
                toggle("Cheaper gradients (experiment)", "The page is drawn without the fine dither that hides banding in smooth gradients. Less work for the processor on pages with big gradients and glows (marketing pages), a little visible banding. Off by default. Takes effect the next time Kestrel starts (the Restart Kestrel now bar appears at the bottom; closing the app is not enough while Kestrel keeps pages ready). Every upload records it, so the report compares page times with and without.", prefs.labDither) { prefs.labDither = it; l.prefsChanged() }
                toggle("Compile scripts on first load (experiment)", "The engine saves the compiled form of a page's scripts the first time it sees them instead of after the second visit, so the second visit of a heavy page skips compiling. Costs a little work and disk space on the first visit. Off by default. Takes effect when Kestrel starts (the Restart Kestrel now bar appears at the bottom after you change it).", prefs.labBytecode) { prefs.labBytecode = it; l.prefsChanged() }
                toggle("Parallel script clean-up (experiment)", "The script engine's memory clean-up may use more than one processor core. Fewer pauses on script-heavy pages if a core is free, none if all four are busy. Off by default. Takes effect when Kestrel starts (the Restart Kestrel now bar appears at the bottom after you change it).", prefs.labGcPar) { prefs.labGcPar = it; l.prefsChanged() }
                toggle("Keep scripts in memory (experiment)", "A script that ran on one page of a site runs again from memory on the site's next page or reload, so the page asks for almost nothing. In the emulator test a page of about 300 scripts was ready in under a third of the time on a repeat visit; a first visit gains nothing. Memory use did not grow there, and the engine lets go of the scripts when memory runs short. Off by default because Mozilla still keeps this feature out of its normal Firefox releases, and the engine Kestrel carries has two small faults in it: a site that preloads its scripts can be told that a preload failed although it worked, and a script from memory skips one check of which sites may use it. If a site misbehaves, turn this off first. Blocking keeps working: the memory is emptied when Shields go up for a site and when the lists change. Takes effect when Kestrel starts (the Restart Kestrel now bar appears at the bottom after you change it). Every upload records it, so the report compares page times with and without.", prefs.labJsCache) { prefs.labJsCache = it; l.prefsChanged() }
                toggle("Keep the processor fast while scrolling (experiment)", "Off by default. On: while a finger drags a page, and for the moment it keeps gliding, one idle-priority helper keeps the tablet's four cores at their top speed, which the tablet otherwise raises only after a scroll has begun. YT Lite's own lists missed 7.8 % of their screen updates at the speed the tablet chose and 2.5 % with it held (a scroll driven by the program, not a finger, and not in a browser: nobody has measured this one yet). Costs battery and heat while you scroll; it stops by itself after 40 seconds, under Android's battery saver, when the tablet is warm and when the app is away. Takes effect at once. Every upload carries the clock at the start of scrolls, so the next report compares it with and without.", prefs.labBoost) { prefs.labBoost = it }
                choice("Fetch the next page early (experimental)",listOf("Off", "Dry run: only note what would be fetched", "On: sites that ask for it get their next page fetched when you press down"), prefs.labSpec) { prefs.labSpec = it; l.prefsChanged() }
                toggle("No AVIF pictures on Fast Wi-Fi", "While LinkMeter's Fast Wi-Fi is on, websites are asked for WebP or JPEG pictures instead of AVIF: bigger files, but far less decoding work for this tablet's processor. Turn it on if pictures seem slow to appear on Fast Wi-Fi. No effect without Fast Wi-Fi.", prefs.labNoAvif) { prefs.labNoAvif = it; l.prefsChanged() }
                toggle("Keep Wi-Fi awake while Kestrel is open", "The tablet's Wi-Fi stays out of power save while the browser is on screen, so the first tap after a pause is not slowed by a sleeping radio. Uses more battery.", prefs.labWifiBoost) { prefs.labWifiBoost = it; l.prefsChanged() }
                toggle("Keep the phone helper under Fast Wi-Fi", "While LinkMeter's Fast Wi-Fi is on, the phone helper (Kestrel Courier) normally rests. On: it keeps working as set above, so you can compare page times and download speed through the helper with the VPN's. Needs the Courier running on the phone.", prefs.labHelperUnderVpn) { prefs.labHelperUnderVpn = it; l.prefsChanged() }
            }
        }

        section("Secure DNS") {
            if (app.kestrel.browser.Flavor.secureDnsBuiltIn) info("Encrypted DNS", "While \"Encrypted DNS\" in the Network lab is on (it is by default), this browser encrypts its DNS lookups itself (DNS over HTTPS through Cloudflare, so the mobile carrier cannot read or tamper with them) and quietly falls back to the tablet's normal DNS if that service cannot be reached; with the switch off it always uses the tablet's DNS. On a phone hotspot that fallback is the carrier's DNS, which can read the names you look up, and nothing tells you when it happens. For the strictest protection also set Private DNS for the whole tablet: Settings → Network & internet → Advanced → Private DNS, for example dns.quad9.net.")
            else info("Private DNS", "This browser cannot encrypt DNS lookups by itself. For that, set it for the whole tablet: Settings → Network & internet → Advanced → Private DNS (for example dns.quad9.net or dns.adguard-dns.eu).")
        }

        if (app.kestrel.browser.Flavor.hasLiveDiag) liveDiagSection()

        section("Back up & restore") {
            info("What it keeps", "Bookmarks, history, your settings, the per-site Shields choices and your open tabs. Not cookies, logins or private tabs.")
            button("Back up now", "Saves one file in Downloads. Do this before you uninstall Kestrel; Downloads is not erased with the app") { l.backupNow() }
            button("Restore from a backup file", "Pick the file in Downloads. Bookmarks, history and tabs are added; settings are replaced") { l.restoreFromFile() }
        }

        section("About") {
            for ((k, v) in l.aboutLines()) info(k, v)
        }
        val pad = View(ctx); body.addView(pad, LayoutParams(1, ctx.dp(32)))
    }

    // ------------------------------------------------------------------ row builders

    /** The card the rows of the current section go into (a section is one chamfered card, like the rows of the Downloads screen and the tiles of the menu); null before the first section. */
    private var card: LinearLayout? = null

    /**
     * One collapsible section: a tappable header (the title and a chevron) and a card with the rows. [rows] runs only while the section is open (at once when it was open before, else at the first tap), so a
     * closed section costs two views. Open or closed is remembered in [OPEN] and survives [rebuild] and a closed and reopened Settings. An instant change, no animation (owner rule).
     */
    private fun section(text: String, rows: () -> Unit) {
        titles.add(text)
        val chevron = Chevron(ctx, pal.accent)
        val head = LinearLayout(ctx).apply {
            orientation = HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            minimumHeight = ctx.dp(52)
            setPadding(ctx.dp(20), ctx.dp(12), ctx.dp(18), ctx.dp(6))
            isClickable = true; isFocusable = true
            background = ripple(pal.fg, null, 0f)
        }
        head.addView(label(ctx, text.uppercase(), 12f, pal.accent, bold = true).apply { includeFontPadding = true }, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        head.addView(chevron, LayoutParams(ctx.dp(24), ctx.dp(24)))
        val c = LinearLayout(ctx).apply {
            orientation = VERTICAL
            setPadding(0, ctx.dp(6), 0, ctx.dp(6))
            background = ChamferDrawable(pal.card, ctx.dpf(14f), ChamferDrawable.TL or ChamferDrawable.BR, pal.divider, ctx.dpf(1f))
        }
        var built = false
        fun fill() {
            if (built) return
            built = true
            val outer = card
            card = c
            try { rows() } finally { card = outer }
        }
        fun show(open: Boolean) {
            chevron.open = open
            head.contentDescription = text + (if (open) ", open" else ", closed") + ". Tap to " + (if (open) "close" else "open") + "."
            c.visibility = if (open) View.VISIBLE else View.GONE
        }
        head.setOnClickListener {
            val nowOpen = text !in OPEN
            if (nowOpen) { OPEN.add(text); fill() } else OPEN.remove(text)
            show(nowOpen)
        }
        body.addView(head, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        body.addView(c, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply { marginStart = ctx.dp(12); marginEnd = ctx.dp(12) })
        val isOpen = text in OPEN
        if (isOpen) fill()
        show(isOpen)
    }

    /** Opens every section (tests; a later "open all" could use it too). */
    internal fun openAll() { OPEN.addAll(titles); rebuild() }
    internal fun openSection(title: String) { OPEN.add(title); rebuild() }
    internal fun closeAll() { OPEN.clear(); rebuild() }
    internal fun sectionTitles(): List<String> = titles.toList()

    /** The small arrow at the end of a section header: down = closed, up = open. Drawn, not a font glyph, so no font lookup happens while Settings opens. */
    private class Chevron(ctx: Context, color: Int) : View(ctx) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color; style = Paint.Style.STROKE; strokeWidth = ctx.dpf(2.2f); strokeCap = Paint.Cap.ROUND }
        private val arm = ctx.dpf(5.5f)
        var open: Boolean = false
            set(v) { if (field != v) { field = v; invalidate() } }
        override fun onDraw(canvas: Canvas) {
            val cx = width / 2f; val cy = height / 2f; val half = arm / 2f
            if (open) { canvas.drawLine(cx - arm, cy + half, cx, cy - half, paint); canvas.drawLine(cx, cy - half, cx + arm, cy + half, paint) }
            else { canvas.drawLine(cx - arm, cy - half, cx, cy + half, paint); canvas.drawLine(cx, cy + half, cx + arm, cy - half, paint) }
        }
    }

    private fun rowBase(title: String, subtitle: String?): Pair<LinearLayout, LinearLayout> {
        val r = LinearLayout(ctx).apply { orientation = HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(ctx.dp(16), ctx.dp(10), ctx.dp(14), ctx.dp(10)); minimumHeight = ctx.dp(56) }
        val t = LinearLayout(ctx).apply { orientation = VERTICAL }
        t.addView(label(ctx, title, 16f, pal.fg).apply { includeFontPadding = true })
        if (!subtitle.isNullOrEmpty()) t.addView(label(ctx, subtitle, 13f, pal.muted).apply { setPadding(0, ctx.dp(2), 0, 0); includeFontPadding = true })
        r.addView(t, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        val c = card
        if (c == null) body.addView(r, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        else {
            if (c.childCount > 0) c.addView(View(ctx).apply { setBackgroundColor(pal.divider) }, LayoutParams(LayoutParams.MATCH_PARENT, 1).apply { marginStart = ctx.dp(16); marginEnd = ctx.dp(16) })
            c.addView(r, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        }
        return r to t
    }

    private fun toggle(title: String, subtitle: String?, value: Boolean, set: (Boolean) -> Unit) {
        val (row, _) = rowBase(title, subtitle)
        val sw = Switch(ctx).apply { isChecked = value }
        row.addView(sw)
        row.background = ripple(pal.fg, null, 0f)
        row.isClickable = true
        row.setOnClickListener { sw.toggle() }
        sw.setOnCheckedChangeListener { _, c -> set(c); l.prefsChanged(); refreshRestartBar() }
    }

    private fun choice(title: String, options: List<String>, selected: Int, set: (Int) -> Unit) {
        val (row, text) = rowBase(title, null)
        val valueView = label(ctx, options.getOrElse(selected) { "" }, 13f, pal.muted).apply { setPadding(0, ctx.dp(2), 0, 0); includeFontPadding = true }
        text.addView(valueView)
        row.background = ripple(pal.fg, null, 0f)
        row.isClickable = true
        row.setOnClickListener {
            AlertDialog.Builder(ctx).setTitle(title).setSingleChoiceItems(options.toTypedArray(), selected) { d, which ->
                d.dismiss(); set(which); l.prefsChanged(); rebuild()
            }.setNegativeButton("Cancel", null).show()
        }
    }

    private fun button(title: String, subtitle: String?, onClick: () -> Unit) {
        val (row, _) = rowBase(title, subtitle)
        row.background = ripple(pal.fg, null, 0f)
        row.isClickable = true
        row.setOnClickListener { onClick() }
    }

    private fun info(title: String, value: String) {
        val (row, _) = rowBase(title, value)
        row.setOnLongClickListener { true }
    }

    /**
     * LD1 (owner 2026-11-21): the live diagnostics for Claude. ONE master switch; off = nothing recorded, nothing kept, nothing sent. The plain-words rules are on the rows themselves so the owner can read what is
     * and is never sent without leaving Settings. The token is the owner's own GitHub token for the one private repository (typed here once; never in the APK, the repo or a backup).
     */
    private fun liveDiagSection() {
        val ld = app.kestrel.browser.diag.LiveDiag
        section("Live diagnostics (for Claude)") {
            toggle("Live diagnostics", "On: while you browse, the browser notes crashes, freezes, slow page loads, pages that do not work and video problems, and sends a small scrubbed file to your PRIVATE GitHub repository at most 4 times a day, so Claude can fix what really goes wrong on this tablet. Off: nothing is recorded, what was kept is erased now, and nothing is ever sent.", ld.isEnabled()) { ld.setEnabled(it); rebuild() }
            info("What is never recorded or sent", "Passwords, anything you type, cookies, page text, page titles, file or video names, card numbers, e-mail addresses, phone numbers, tokens. Web addresses are cut down to the site name (never the path or what follows it). Banking, health, mail, government and sign-in sites are not named at all. Private tabs are never named. Nothing is sent without the token below, and nothing is sent unless the repository is private.")
            info("Status", ld.statusLine())
            if (!ld.isEnabled()) return@section
            val advice = ld.advice()
            if (advice.isEmpty()) info("Suggested changes", "None right now. The tablet adds up the crashes, slow pages and video problems it has seen and suggests a setting here when the numbers show one.")
            for (a in advice) {
                if (a.key != null) button("Suggested: " + a.setting + ", " + a.now + " to " + a.change, a.why + ". Tap to change it (" + a.where + ").") { if (ld.applyAdvice(a)) l.prefsChanged(); rebuild() }
                else info("Suggested: " + a.where + " > " + a.setting, a.change + ". " + a.why + ".")
            }
            button("GitHub token", if (ld.hasToken()) "Saved on this tablet only. Tap to replace it or forget it." else "Required for sending. Tap to type it (one time).") { liveDiagTokenDialog() }
            if (ld.hasToken()) button("Send now", "Sends what is waiting to the private repository right away (normally it sends by itself, at most 4 times a day, while you use the browser)") { liveDiagSendNow() }
            if (ld.hasToken()) {
                button("Record a profile of this page", "Reloads the page in front once and records the first ${app.kestrel.core.livediag.ProfileRule.LOAD_MAX_MS / 1000} seconds of its load, what the engine spends its time on, then sends the recording to your PRIVATE repository, so Claude can see why a heavy page is slow (claude.ai first). It holds the addresses of the page's own files and the names of its scripts; no passwords, nothing you type, no cookies. Not for private tabs, and not for sign-in, bank, mail or other sensitive sites. The page is slower while it records.") { l.recordProfile(true) }
                button("Record ${app.kestrel.core.livediag.ProfileRule.NOW_MS / 1000} seconds of what I do now", "Records the page in front without reloading it, for ${app.kestrel.core.livediag.ProfileRule.NOW_MS / 1000} seconds: type in it or scroll it while it records, to find out why typing or scrolling lags. Same rules, same destination.") { l.recordProfile(false) }
            }
            button("Erase what is stored here", "Deletes the events kept on the tablet that have not been sent yet. What was already sent stays in your private repository until you delete it there.") { ld.erase(); rebuild() }
        }
    }

    private fun liveDiagTokenDialog() {
        val ld = app.kestrel.browser.diag.LiveDiag
        val input = android.widget.EditText(ctx).apply { hint = "github_pat_..."; setSingleLine(); inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD }
        val b = AlertDialog.Builder(ctx).setTitle("GitHub token").setView(input)
            .setMessage("On github.com: Settings > Developer settings > Fine-grained tokens > Generate. Repository access: only " + app.kestrel.browser.diag.LiveDiag.REPO + ". Permission: Contents = Read and write. Nothing else. Paste it here once. It stays in this app's private storage; it is not in backups and never shown again.")
            .setPositiveButton("Save") { _, _ ->
                if (ld.saveToken(input.text.toString())) rebuild()
                else AlertDialog.Builder(ctx).setTitle("That is not a GitHub token").setMessage("A fine-grained token starts with github_pat_ and is one long word with no spaces. Copy it again from GitHub.").setPositiveButton("OK", null).show()
            }.setNegativeButton("Cancel", null)
        if (ld.hasToken()) b.setNeutralButton("Forget the token") { _, _ -> ld.forgetToken(); rebuild() }
        b.show()
    }

    private fun liveDiagSendNow() {
        val wait = AlertDialog.Builder(ctx).setTitle("Sending").setMessage("This takes a few seconds. Please keep the hotspot on. You can close this; the result still shows.").setCancelable(true).show()   // AUD10 F16: Back closes it (screenGone handles a dismissed dialog)
        app.kestrel.browser.diag.LiveDiag.sendNow({ l.liveDiagSnapshot() }) { text ->
            app.kestrel.browser.Io.main.post { if (screenGone(wait)) return@post; AlertDialog.Builder(ctx).setTitle("Live diagnostics").setMessage(text).setPositiveButton("OK", null).show(); rebuild() }
        }
    }

    private fun pairDialog(thenOn: Boolean = false) {
        val bridge = app.kestrel.browser.download.PhoneBridge
        val input = android.widget.EditText(ctx).apply { hint = "ABCD-EFGH-JKLM-NPQR"; setSingleLine(); inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS or android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS; setPadding(ctx.dp(20), ctx.dp(12), ctx.dp(20), ctx.dp(12)) }
        val b = AlertDialog.Builder(ctx).setTitle("Pairing code").setMessage("Open Kestrel Courier on your phone. It shows 16 letters and numbers. Type them here once.").setView(input)
            .setPositiveButton("Pair") { _, _ ->
                if (bridge.savePairing(ctx, input.text.toString())) { if (thenOn) bridge.setMaster(ctx, true); rebuild() }
                else AlertDialog.Builder(ctx).setTitle("That is not a code").setMessage("The code has 16 letters and numbers, like ABCD-EFGH-JKLM-NPQR. The letters I and O and the digits 0 and 1 are never used. Check the phone's screen and try again.").setPositiveButton("OK", null).show()
            }.setNegativeButton("Cancel", null)
        if (bridge.paired(ctx)) b.setNeutralButton("Forget the phone") { _, _ -> bridge.forgetPairing(ctx); rebuild() }
        b.show()
    }

    private fun linkTest() {
        val bridge = app.kestrel.browser.download.PhoneBridge
        val wait = AlertDialog.Builder(ctx).setTitle("Testing the phone link").setMessage("This takes up to half a minute. Please keep the hotspot on. You can close this; the result still shows.").setCancelable(true).show()
        bridge.testLink(ctx) { report, error ->
            if (screenGone(wait)) return@testLink
            AlertDialog.Builder(ctx).setTitle(if (report != null) "Phone link" else "No test").setMessage(if (report != null) bridge.describe(report) else error).setPositiveButton("OK", null).show()
            rebuild()
        }
    }

    /**
     * AUD9 (K11): a result that arrives seconds later closes the "please wait" box, then shows the answer; when Android has meanwhile closed the screen behind it (a download keeps the
     * process alive), show() threw BadTokenException and ended the app. True = the screen is gone, nothing more is shown (the upload or test itself has finished anyway).
     */
    private fun screenGone(wait: android.app.Dialog): Boolean {
        try { wait.dismiss() } catch (e: RuntimeException) { /* its window is already gone */ }
        val a = ctx as? android.app.Activity ?: return false
        return a.isFinishing || a.isDestroyed
    }

    /** [yes] names what the button does (AUD9 K22: "Forget" and "Reset" questions used to offer a "Clear" button). */
    private fun confirm(title: String, message: String, yes: String = "Clear", ok: () -> Unit) {
        AlertDialog.Builder(ctx).setTitle(title).setMessage(message)
            .setPositiveButton(yes) { _, _ -> ok() }.setNegativeButton("Cancel", null).show()
    }
}
