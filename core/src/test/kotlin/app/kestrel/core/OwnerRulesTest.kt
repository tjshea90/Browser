package app.kestrel.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Standing rules the owner gave that live in code the JVM tests cannot run (the engine module has no unit-test source set): each one is pinned by reading the source, so a later edit that quietly undoes
 * a rule fails here. The text of the rule is the owner's own.
 */
class OwnerRulesTest {
    private fun source(path: String): String {
        val f = listOf(path, "../$path").map { File(it) }.firstOrNull { it.exists() } ?: throw IllegalStateException("$path not found (run from the repository root or core/)")
        return f.readText()
    }

    /** The text of the function that starts at [signature]: up to the line that closes it (a line holding only the closing brace at the same indent). */
    private fun body(text: String, signature: String): String {
        val start = text.indexOf(signature)
        assertTrue("$signature exists", start >= 0)
        val indent = text.lastIndexOf('\n', start).let { text.substring(it + 1, start).takeWhile { c -> c == ' ' }.length }
        val close = "\n" + " ".repeat(indent) + "}\n"
        val end = text.indexOf(close, start)
        assertTrue("the end of $signature", end > start)
        return text.substring(start, end + close.length)
    }

    // AY1, owner message 39: "I see this prompt ... too much. Automatically have the browser wait without showing a prompt. If it is waiting too long I will close the tab myself."
    @Test fun aSlowScriptIsWaitedForWithoutAnyPrompt() {
        val act = source("geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt")
        val fn = body(act, "internal fun askSlowScript(")
        assertTrue(fn, fn.contains("SlowScriptResponse.CONTINUE"))
        for (banned in listOf("askYesNo", "AlertDialog", "SlowScriptResponse.STOP", "Toast", "show(")) assertFalse("a slow script must never ask the person ($banned): $fn", fn.contains(banned))
        val delegate = source("geckoapp/src/main/kotlin/app/kestrel/browser/web/TabDelegates.kt")
        assertTrue("the engine's question goes straight to that answer", delegate.contains("override fun onSlowScript(session: GeckoSession, scriptFileName: String): GeckoResult<SlowScriptResponse>? = a.askSlowScript(tab)"))
    }

    // AY2, owner message 39: "long press anywhere in the browser and it will show up under where I long pressed, but only if I am long pressing an open space. If I'm long pressing a link, give me the options for that link, not the navigation panel."
    @Test fun aLongPressOnOpenSpaceShowsThePanelUnderTheFingerAndALinkKeepsItsOwnMenu() {
        val act = source("geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt")
        val zone = body(act, "override fun zone(): IntArray? {")
        assertFalse("the detector's zone is the whole page area, not a square in the corner: $zone", zone.contains("SIZE_DP"))
        assertTrue("the detector stands aside for a page that can answer for itself: $zone", zone.contains("pageAnswersLongPress()"))
        val fired = body(act, "override fun fired(downTime: Long, x: Float, y: Float) {")
        assertTrue("the panel comes under the finger: $fired", fired.contains("miniNav.showAt(x, y)"))
        assertFalse("and nothing toggles it any more: $fired", fired.contains("toggle"))
        val open = body(act, "internal fun onOpenSpace(page: String) {")
        assertTrue(open, open.contains("miniNav.showAt(pressX, pressY)"))
        val content = source("geckoapp/src/main/assets/kestrel-shields/content.js")
        for (kind in listOf("'A'", "IMG", "VIDEO", "INPUT", "TEXTAREA", "BUTTON", "isContentEditable", "cursor === 'pointer'")) assertTrue("content.js must treat $kind as not open space", content.contains(kind))
        assertTrue("a link keeps the app's own menu: the press on a link never reaches the panel", content.contains("if (interactive(els[i])) return;"))
    }

    // AY4, owner message 39: "Make the navigation panel a floating panel which I can move around easily by long pressing it and dragging it around"
    @Test fun thePanelFloatsWhereItIsPutAndALongPressPicksItUp() {
        val nav = source("app/src/main/kotlin/app/kestrel/browser/ui/MiniNav.kt")
        val finish = body(nav, "private fun finish(ev: MotionEvent) {")
        assertFalse("no snapping back to the corner when it is let go: $finish", finish.contains("dock()") || finish.contains("SNAP"))
        assertFalse("no snap distance any more", nav.contains("SNAP_DP"))
        val pick = body(nav, "private fun pickUp(at: Long) {")
        assertTrue(pick, pick.contains("mode = DRAG_MOVE"))
        assertTrue("the panel is picked up by a long press on anything that is not a key", nav.contains("ZONE_BODY -> if (!onKeys(ev.x, ev.y)) armPick(ev)"))
    }

    // MN1 / MN2, owner message 41: "it doesn't close anymore. I should be able to long press again above where it is on the screen and close it. Also ... if I long press and drag the panel, a large x icon appears
    // at the bottom of the screen and if I drag it into the x, it closes the panel and hides it until I long press somewhere to open it again"
    @Test fun thePanelClosesByALongPressAboveItAndByDraggingItIntoALargeXAtTheBottom() {
        val nav = source("app/src/main/kotlin/app/kestrel/browser/ui/MiniNav.kt")
        val show = body(nav, "fun showAt(xWin: Float, yWin: Float) {")
        assertTrue("a long press above the open panel closes it: $show", show.contains("val above = isAbovePanel(yWin)") && show.contains("if (above) { setOpen(false, true); return }"))
        val zone = body(nav, "internal fun zoneAt(x: Float, y: Float): Int {")
        assertTrue("only points inside the panel are the panel's (the page gets everything above it): $zone", zone.contains("if (x < 0f || y < 0f || x > w || y > h) return ZONE_NONE"))
        val finish = body(nav, "private fun finish(ev: MotionEvent) {")
        assertTrue("letting go over the X closes and hides the panel: $finish", finish.contains("val dropped = m == DRAG_MOVE && ev.actionMasked == MotionEvent.ACTION_UP && closeTarget.hot") && finish.contains("setOpen(false, animate = false)"))
        assertTrue("a cancelled touch never closes it (only ACTION_UP counts)", !finish.contains("ACTION_CANCEL"))
        val pick = body(nav, "private fun pickUp(at: Long) {")
        assertTrue("the X shows the moment the panel is picked up: $pick", pick.contains("showCloseTarget(true)"))
        assertTrue("the X is large", Regex("""const val CLOSE_SIZE_DP = (\d+)""").find(nav)!!.groupValues[1].toInt() >= 64)
        assertTrue("the X takes no touch of its own", nav.contains("init { isClickable = false; importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO }"))
    }

    // HM1, owner message 41, item 1: "I just pressed the home button to put a tab on the home screen, switched tabs to a different tab, then came back to the tab ... but instead of the home screen it loaded the site I was on
    // before the home screen. Since I was on the home screen last on this tab, it should have loaded the home screen."
    @Test fun aTabThatWasLeftOnTheHomeScreenComesBackAsTheHomeScreen() {
        val a = source("geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt")
        val show = body(a, "private fun show(tab: Tab) {")
        assertFalse("switching to a tab never clears its Home screen: $show", show.contains("showHome = false"))
        assertTrue("the Home button still puts the Home screen over the page", body(a, "override fun onHome() {").contains("t.showHome = true"))
    }

    // YS1, owner message 42: "I want the seek bar for videos inside the browser to act like other browsers and video player apps-- if I press a spot on the video player bar, it should jump the video to that part of the bar."
    @Test fun aTapOnAPlayersBarJumpsTheVideoUnlessThePageDidItAndTheOwnerCanSwitchItOff() {
        val manifest = source("geckoapp/src/main/assets/kestrel-shields/manifest.json")
        val entry = Regex("""\{[^{}]*"seekbar\.js"[^{}]*\}""").find(manifest)?.value ?: ""
        assertTrue("seekbar.js runs in every http(s) page and frame from document start: $entry", entry.contains("\"all_frames\": true") && entry.contains("document_start") && entry.contains("https://*/*"))
        assertFalse("and on YouTube too (it is the owner's case): $entry", entry.contains("youtube"))          // (ANS58: the human-check hosts are excluded from every script; a video site never is)
        val js = source("geckoapp/src/main/assets/kestrel-shields/seekbar.js")
        for (banned in listOf("preventDefault", "stopPropagation", "stopImmediatePropagation", "dispatchEvent", ".click(", "fastSeek")) assertFalse("the script never cancels, stops or fakes a page event ($banned)", js.contains(banned))
        assertTrue("the video is moved only after the app said yes", body(js, "function settle(d, x) {").contains("askApp(function (yes) {") && js.contains("r.seek === true"))
        assertTrue("and never while the page already moved it", body(js, "function settle(d, x) {").contains("pageMoved(d)"))
        val bridge = source("geckoapp/src/main/kotlin/app/kestrel/browser/web/ShieldsBridge.kt")
        val flags = bridge.lines().first { it.contains("val guard = ") }
        assertTrue("flag 16 follows only the Settings switch (a site with Shields off keeps tap-to-seek): $flags", flags.contains("or (if (prefs().tapSeek) 16 else 0)"))
        assertTrue("the extension relays the numbers", source("geckoapp/src/main/assets/kestrel-shields/background.js").contains("m.k !== 'sbk'") && bridge.contains("\"sbk\" -> { seekTaps(m); \"\" }"))
        assertTrue("the switch is on by default", source("app/src/main/kotlin/app/kestrel/browser/data/Prefs.kt").contains("""var tapSeek: Boolean get() = bool("tap_seek", true)"""))
        assertTrue("Settings has the row", source("app/src/main/kotlin/app/kestrel/browser/ui/SettingsView.kt").contains("""toggle("Tap the video bar to jump""""))
        assertTrue("Diagnostics shows the numbers", source("geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt").contains("out.add(seekStats.line()"))
    }

    // AY3, owner message 39: "make the navigation panel keyboard space key able to move the text cursor if I press and hold it then move my finger left or right, just like other keyboard apps do"
    @Test fun theSpaceKeyMovesTheTextCursorWhenSlid() {
        val nav = source("app/src/main/kotlin/app/kestrel/browser/ui/MiniNav.kt")
        assertTrue(nav.contains("keys.onCursor = { n -> cursorSlid(n) }"))
        val slid = body(nav, "private fun cursorSlid(delta: Int) {")
        assertTrue("the address bar's cursor and the page field's caret both move: $slid", slid.contains("model.moveCursor") && slid.contains("moveCursor(delta)"))
    }
    // VC1 + LP1, owner message 44: "I played a video on finance.yahoo.com in Kestrel, and the player had no controls at all ... Anywhere I can start a video in the browser, I should be able to control it ... the
    // download options should come up for videos when I long press them instead of the floating notification panel." The player is a shadow-root web component: every video feature has to look INSIDE shadow roots.
    @Test fun aVideoWithNoControlsGetsKestrelsBarAndALongPressOnAVideoIsTheVideoMenuNotThePanel() {
        val dir = "geckoapp/src/main/assets/kestrel-shields/"
        val manifest = source(dir + "manifest.json")
        assertTrue("vfind.js loads before content.js, and videobar.js is declared", manifest.indexOf("\"vfind.js\"") in 0 until manifest.indexOf("\"content.js\"") && manifest.contains("\"videobar.js\""))
        val content = source(dir + "content.js")
        assertTrue("the video-menu long press finds a video inside a shadow root", content.contains("if (!media && window.KestrelVF) media = window.KestrelVF.at(e.clientX, e.clientY);"))
        assertTrue("the open-space (panel) long press never fires on a video, wherever it hides", content.contains("if (window.KestrelVF && window.KestrelVF.at(e.clientX, e.clientY)) return;"))
        assertTrue("a long press inside a frame asks the page above before it reports open space", content.contains("k: 'ft', t: 'lp'"))
        val vfind = source(dir + "vfind.js")
        assertTrue("shadow roots, closed ones too", vfind.contains("openOrClosedShadowRoot") && vfind.contains("collect(sr, vids, budget, 1, 'video')"))
        val bar = source(dir + "videobar.js")
        assertTrue("the bar is judged after a tap and only when the app allows it", bar.contains("r.vb === true") && bar.contains("T = { judge: 450"))
        assertTrue("the bar is built with DOM calls and CSSOM only (a page's content-security-policy cannot block it)", !bar.contains("innerHTML") && !bar.contains("<style") && bar.contains("style.cssText"))
        val bg = source(dir + "background.js")
        assertTrue("the page-config answer carries the Settings choice", bg.contains("vb: (f & 64) !== 0, vba: (f & 128) !== 0"))
        assertTrue("frames are relayed to the top frame", bg.contains("m.k !== 'ft'") && bg.contains("k: 'ftq'"))
        val bridge = source("geckoapp/src/main/kotlin/app/kestrel/browser/web/ShieldsBridge.kt")
        assertTrue("flags 64 (Automatic or Always) and 128 (Always) follow ONLY the Settings row", bridge.contains("(if (prefs().videoControls != 2) 64 else 0) or (if (prefs().videoControls == 1) 128 else 0)"))
        assertTrue("the Settings row exists", source("app/src/main/kotlin/app/kestrel/browser/ui/SettingsView.kt").contains("choice(\"Video controls\""))
        val act = source("geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt")
        assertTrue("a private tab leaves no trace of the bar", body(act, "private fun onVideoBar(m: org.json.JSONObject) {").contains("if (pageIsPrivate(m.optString(\"p\"))) return"))
    }

    // FS1, owner message 43: "make it so if I watch videos in full screen, then rotate the tablet or press a rotate button, the video switches to landscape mode just like regular video player apps."
    @Test fun fullScreenVideoTurnsWithTheTabletAndTheRotateButton() {
        val act = source("geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt")
        val fs = body(act, "internal fun fullScreenChanged(tab: Tab, on: Boolean) {")
        assertTrue(fs, fs.contains("fsTurner.enter()") && fs.contains("fsTurner.exit()"))
        // RV2 (independent review): the page that was full screen can vanish without the engine saying so (session closed, killed, hibernated, replaced): the app ends the full screen itself, and Back forces the exit
        val ends = body(act, "private fun endFullScreenOf(tab: Tab?, why: String) {")
        assertTrue(ends, ends.contains("fullScreenChanged(ft, false)"))
        for (spot in listOf("private fun hibernate(tab: Tab) {", "private fun closePage(tab: Tab) {", "private fun showNewTabPage(tab: Tab) {", "internal fun sessionGone(tab: Tab, crashed: Boolean) {", "private fun show(tab: Tab) {"))
            assertTrue("$spot ends a full screen of its tab", body(act, spot).contains("endFullScreenOf("))
        assertTrue("Back forces the exit when the engine does not answer", body(act, "private fun handleBack(): Boolean {").contains("endFullScreenOf(ft, \"the engine did not answer Back\")"))
        assertTrue("a page's screen.orientation.lock() has somebody who answers it", act.contains("OrientationController.OrientationDelegate") && act.contains("fsTurner.siteLocked(orientation)") && act.contains("fsTurner.siteUnlocked()"))
        assertTrue("a finger lifted in full screen shows the rotate button", act.contains("if (fullscreenOn) fsTurner.touched()"))
        assertTrue("Back leaves full screen before anything else", body(act, "private fun handleBack(): Boolean {").lines().drop(1).first { it.isNotBlank() && !it.trim().startsWith("//") }.contains("if (fullscreenOn)"))
        assertTrue("Diagnostics shows the numbers", act.contains("out.add(fsTurner.line())"))
        val turner = source("geckoapp/src/main/kotlin/app/kestrel/browser/web/FullscreenTurner.kt")
        assertTrue("the turner really asks Android to turn the screen", turner.contains("a.requestedOrientation = o"))
        assertTrue("and puts back what it was when full screen ends", body(turner, "    fun exit() {").contains("setRequested(saved"))
        val rule = source("core/src/main/kotlin/app/kestrel/core/media/FullscreenTurn.kt")
        assertTrue("the screen follows the sensor, whatever Android's rotation lock says", rule.contains("Plan(FULL_SENSOR, false)") && rule.contains("const val FULL_SENSOR = 10"))
        assertTrue("Settings has the choice", source("app/src/main/kotlin/app/kestrel/browser/ui/SettingsView.kt").contains("""choice("Turn the screen for full-screen video""""))
        assertTrue("it follows the tablet by default and never turns the screen by itself (owner messages 53 and 54)", source("app/src/main/kotlin/app/kestrel/browser/data/Prefs.kt").contains("""sp.getInt("fs_turn2", app.kestrel.core.media.FullscreenTurn.MODE_FOLLOW)"""))
        assertFalse("the manifest never pins the screen: the page, the person and the rotate button decide", source("geckoapp/src/main/AndroidManifest.xml").contains("screenOrientation"))
    }

    // FSB1 / ROT1, owner message 46 (3 screenshots): "the controls in full screen get covered up by the Android bottom navigation bar", "when I rotate the tablet ... it is laggy and glitchy. It may benefit from
    // pausing the video shortly until the orientation is set", "I don't see any video player controls in full screen landscape mode". The tablet KEEPS both system bars in full screen and alpha48 laid the page
    // out under them (root padding zeroed while a page is full screen + the LAYOUT_* flags on Android 10).
    @Test fun aFullScreenPageIsNeverLaidOutUnderASystemBarThatIsStillShowing() {
        val act = source("geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt")
        val listener = act.substringAfter("root.setOnApplyWindowInsetsListener { v, insets ->").take(1400)
        assertFalse("the padding follows the real insets also in full screen: no zeroing for fullscreenOn ($listener)", listener.contains("fullscreenOn"))
        assertTrue("the insets listener tells what the system did with its bars", listener.contains("barsSeen("))
        val immersive = body(act, "private fun applyImmersive(on: Boolean) {")
        assertTrue(immersive, immersive.contains("val immersive = View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_FULLSCREEN\n"))
        assertFalse("no layout flags are ASKED for (they put the window under the bars whether or not the system hides them)", immersive.contains("dv.systemUiVisibility or older") || immersive.contains("or immersive or older"))
        assertTrue("the flags of an older build are cleared", immersive.contains("and older.inv()"))
        assertTrue("a system dialog or Recents may bring the bars back: they are asked to go again when the window has focus (only when the person chose Hide)", body(act, "override fun onWindowFocusChanged(hasFocus: Boolean) {").contains("if (hasFocus && fullscreenOn && prefs.fullscreenBars == 1) { applyImmersive(true)"))
        assertTrue("and after a turn", body(act, "override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {").contains("rehideAfterTurn") && act.contains("private val rehideAfterTurn = Runnable { if (fullscreenOn && prefs.fullscreenBars == 1) { applyImmersive(true)"))
        val check = body(act, "private fun checkBars() {")
        assertTrue("a bar that still takes room is asked once more and what remains is written down", check.contains("barsRehidden") && check.contains("fsBarsNote"))
        assertTrue("the bars are read from the decor's raw insets (an Android 10 decor consumes them before the root's listener: alpha49 review)", check.contains("systemBarsNow()") && body(act, "private fun systemBarsNow() {").contains("window.decorView.rootWindowInsets"))
        assertTrue("Diagnostics says what the system did with its bars", act.contains("out.add(fsBarsLine())"))
        assertTrue("a debug switch plays a tablet that keeps its bars (the emulator lab)", act.contains("debug.kestrel.nohide"))
    }

    @Test fun theVideoIsPausedAndThePageCoveredWhileTheScreenTurnsAndLetGoWhenItIsStill() {
        val act = source("geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt")
        val config = body(act, "override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {")
        assertTrue("the turn is met BEFORE the engine is told", config.indexOf("turnSettler.configChanged(landscape)") in 0 until config.indexOf("orientationChanged()"))
        assertTrue("the app leaving the screen lets everything go without playing", body(act, "override fun onPause() {").contains("turnSettler.abandon()"))
        assertTrue("a finger during a turn is the person taking over", act.contains("turnSettler.touchedScreen()"))
        assertTrue("the page area's size changes keep the turn going", act.contains("geckoView.sizeListener = { turnSettler.sizeChanged() }"))
        assertTrue("Diagnostics shows the numbers", act.contains("out.add(turnSettler.line())"))
        val settler = source("geckoapp/src/main/kotlin/app/kestrel/browser/web/TurnSettler.kt")
        val machine = source("core/src/main/kotlin/app/kestrel/core/media/TurnSettleMachine.kt")
        assertTrue("the video is paused through the engine's media session", settler.contains("ms.pause()") && machine.contains("TurnSettle.pauseIt("))
        assertTrue("it is played again only by the rule: we paused it, nobody touched, the same tab is in front, the app is on screen", machine.contains("TurnSettle.resumeIt(pausedByUs = true"))
        assertTrue("the cover is black and fades out", settler.contains("TurnSettle.FADE_MS"))
        assertTrue("a tab without a live session has nothing that plays", settler.contains("it.session != null && it.gecko.videoPlaying"))
        assertTrue("the activity going away lets the turn and its timers go", body(act, "override fun onDestroy() {").let { it.contains("turnSettler.abandon()") && it.contains("removeCallbacks(strayCheck)") && it.contains("removeCallbacks(barsCheck)") })
        assertTrue("a closed or replaced session forgets its media state", source("geckoapp/src/main/kotlin/app/kestrel/browser/web/GeckoTab.kt").contains("g.videoPlaying = false; g.mediaSession = null"))
        val delegate = source("geckoapp/src/main/kotlin/app/kestrel/browser/web/TabDelegates.kt")
        assertTrue("the delegate keeps the media session of the tab", delegate.contains("tab.gecko.mediaSession = mediaSession") && delegate.contains("tab.gecko.mediaSession = null"))
    }

    // FB1, owner message 47: "The controls are still under Android navigation bar. There are no controls in full screen ... Make the controls available for both orientations and never underneath the Android navigation bar".
    // alpha48 - alpha50 asked the system to hide its bars and nothing changed on the tablet (its window manager laid the window out over the whole screen for the request while its System UI kept drawing the bars):
    // by default the app does not ask, the page stays between the bars.
    @Test fun aFullScreenPageKeepsTheSystemBarsAndStaysBetweenThemUnlessThePersonChoseHide() {
        val act = source("geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt")
        val immersive = body(act, "private fun applyImmersive(on: Boolean) {")
        assertTrue("the bars are asked to go only for the choice Hide", immersive.contains("val hide = on && prefs.fullscreenBars == 1"))
        assertTrue("both API paths follow it", immersive.contains("if (hide) { c.hide(WindowInsets.Type.systemBars())") && immersive.contains("= if (hide) (dv.systemUiVisibility and older.inv()) or immersive else"))
        assertTrue("the default is Keep", source("app/src/main/kotlin/app/kestrel/browser/data/Prefs.kt").contains("""sp.getInt("fs_bars", 0).coerceIn(0, 1)"""))
        assertTrue("Settings has the row", source("app/src/main/kotlin/app/kestrel/browser/ui/SettingsView.kt").contains("""choice("System bars in full-screen video""""))
        assertTrue("the lab can play both choices", act.contains("\"bars\" -> { val arg"))
        assertTrue("Diagnostics says which one is on", body(act, "internal fun fullScreenChanged(tab: Tab, on: Boolean) {").contains("Settings > System bars in full-screen video is on Keep"))
    }

    // FB2 / FB3, owner message 47: "The video didn't pause when switching orientation ... for a few seconds the video is the wrong size ... Make it pause the video and properly set up the size and orientation smoothly then resume."
    // The engine opens a media session only for audible media, so the app's own pause (alpha49) never touched the muted Yahoo video: the PAGE pauses every video (turn.js, every frame).
    @Test fun theVideosOfAPageArePausedForATurnWhetherOrNotTheyMakeSound() {
        val dir = "geckoapp/src/main/assets/kestrel-shields/"
        val manifest = source(dir + "manifest.json")
        assertTrue("turn.js runs in every frame after vfind.js", manifest.contains("\"turn.js\"") && manifest.lastIndexOf("\"vfind.js\"", manifest.indexOf("\"turn.js\"")) in 0 until manifest.lastIndexOf("\"videobar.js\"", manifest.indexOf("\"turn.js\"")) && manifest.lastIndexOf("\"videobar.js\"", manifest.indexOf("\"turn.js\"")) < manifest.indexOf("\"turn.js\""))
        val turn = source(dir + "turn.js")
        assertTrue("every video, also inside shadow roots", turn.contains("VF.all('video')"))
        assertTrue("paused when the shape of the window flips, not for a keyboard", turn.contains("if (now === landscape) return;") && turn.contains("vids[i].pause()"))
        assertTrue("one more resize once it is still, then play what we paused", turn.contains("window.dispatchEvent(new Event('resize'))") && turn.contains("var p = v.play();"))
        assertTrue("a touch is the person taking over", turn.contains("e.isTrusted) state.touched = true"))
        assertTrue("never started when it was not paused by us / the page started it itself", turn.contains("s.touched || !v.isConnected || !v.paused || v.ended"))
        assertTrue("the numbers reach the app as vbk 'turn'", source(dir + "background.js").contains("m.e === 'turn'") && source("geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt").contains("\"turn\" -> { Health.count(\"turn.page.turns\")"))
    }

    // FB4: the engine sizes a page that goes full screen to the display, not to the view (lab run 43760546128): the page tells the viewport it got, the app corrects it.
    @Test fun aFullScreenPageThatGotTheWrongViewportIsGivenARealSizeChange() {
        val dir = "geckoapp/src/main/assets/kestrel-shields/"
        val turn = source(dir + "turn.js")
        assertTrue("the top frame tells its viewport in device pixels, only in full screen", turn.contains("k: 'vpt'") && turn.contains("if (!document.fullscreenElement) return;") && turn.contains("window.innerHeight * dpr"))
        assertTrue("and relayed by the background page with clamped numbers", source(dir + "background.js").contains("m.k !== 'vpt'") && source(dir + "background.js").contains("sender.frameId !== 0"))
        val act = source("geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt")
        val fn = body(act, "internal fun onPageViewport(m: org.json.JSONObject) {")
        assertTrue(fn, fn.contains("tabOfReport(m.optString(\"p\")) ?: return") && fn.contains("fullscreenTab !== tab") && fn.contains("vpTries >= 3") && fn.contains("resyncEngineSize()"))
        assertTrue("the real size change is the view one pixel shorter, then back", body(act, "private fun resyncEngineSize() {").contains("lp.bottomMargin = 1") && act.contains("it.bottomMargin = 0"))
        assertTrue("a new full screen starts clean and the activity going away cancels it", body(act, "internal fun fullScreenChanged(tab: Tab, on: Boolean) {").contains("vpUndo.run()") && body(act, "override fun onDestroy() {").contains("removeCallbacks(vpUndo)"))
        assertTrue("Diagnostics says it", act.contains("out.add(viewportLine())"))
        assertTrue("the bridge passes it on", source("geckoapp/src/main/kotlin/app/kestrel/browser/web/ShieldsBridge.kt").contains("\"vpt\" -> { viewport(m); \"\" }"))
    }

    // VP1, owner message 49: "each time I tap the screen it should toggle playback controls shown or hidden ... controls easily accessible". Kestrel's own full-screen controls: the pieces that must stay connected.
    @Test fun kestrelsOwnFullScreenControlsAreConnectedFromThePageToTheScreen() {
        val dir = "geckoapp/src/main/assets/kestrel-shields/"
        val vp = source(dir + "player.js")
        assertTrue("taps on the picture are told to the app and kept from the page, the page's own buttons (skip ad, captions) are not", vp.contains("e.stopImmediatePropagation()") && vp.contains("send({ k: 'vtap'") && vp.contains("return CTRL.test(nameOf(el)) ? 'film' : 'page'") && !vp.contains("|skip|"))
        assertTrue("it only runs when the app says so and only while a film is full screen", vp.contains("r.kp === true") && vp.contains("document.addEventListener('fullscreenchange', onFullscreen, true)"))
        assertTrue("the manifest loads it after vfind.js", source(dir + "manifest.json").let { it.indexOf("\"player.js\"") > it.lastIndexOf("\"vfind.js\"") })
        val bg = source(dir + "background.js")
        assertTrue("the background relays the film's state and the taps and answers with the app's JSON, and the guard answer carries kp", bg.contains("m.k !== 'vst' && m.k !== 'vtap'") && bg.contains("kp: (f & 512) !== 0") && bg.contains("JSON.parse(r)"))
        val bridge = source("geckoapp/src/main/kotlin/app/kestrel/browser/web/ShieldsBridge.kt")
        assertTrue("flag 512 follows the Settings row and the messages reach the player", bridge.contains("prefs().fsControls == 0) 512") && bridge.contains("\"vst\", \"vtap\" -> player(m)"))
        val act = source("geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt")
        assertTrue("full screen arms the controller; the report of a film begins it; the cover hides it", act.contains("player.fullscreen(on, prefs.fsControls == 0)") && act.contains("player.turnStarted()") && act.contains("fsTurner.ownedByPlayer = { player.active }"))
        assertTrue("only the page that IS full screen drives the controls", act.contains("tabOfReport(m.optString(\"p\")) === fullscreenTab"))
        val ctl = source("geckoapp/src/main/kotlin/app/kestrel/browser/web/PlayerController.kt")
        assertTrue("nothing is drawn until a film reports, and a page that stops reporting takes the controls away", ctl.contains("if (m.optString(\"k\") != \"vst\") return; begin()") && ctl.contains("PlayerRules.pageGone("))
        // lab run 43776782679 (second press on the big button asked "pause" again): the relay put the page ADDRESS into `p` over the film's paused flag, so the app read every film as "not paused". The paused flag is `pa`
        // in everything the app gets, `p` is the address, and the number of the last carried-out command is `ak` all the way to the model.
        assertTrue("the relay names the paused flag pa, keeps ak, and leaves p for the address", bg.contains("pa: m.p === 1 ? 1 : 0") && bg.contains("ak: n(m.ak, 0, 2000000000)") && bg.contains("o.p = String(page).slice(0, 300)"))
        assertTrue("the controller reads pa (never p: that is the address) and ak", ctl.contains("m.optInt(\"pa\") == 1") && ctl.contains("m.optInt(\"ak\", 0)") && !ctl.contains("optInt(\"p\")"))
        assertTrue("the page script sends ak and numbers the commands it carried out", vp.contains("ak: S ? S.ack | 0 : 0") && vp.contains("if (c.i > s.ack) s.ack = c.i | 0;"))
        assertTrue("the app tells the page whether the controls own the film (a), and a page that is refused four times in a row gives its bar and its taps back", ctl.contains(",\\\"a\\\":") && vp.contains("++s.refused >= C.giveUp"))
        val vb = source(dir + "videobar.js")
        assertTrue("the injected bar draws nothing while Kestrel's controls own the film", vb.contains("if (kpOwns()) { if (bar) hide(); return; }") && vb.contains("if (kpOwns()) return;"))
        assertTrue("the pref defaults to Kestrel's", source("app/src/main/kotlin/app/kestrel/browser/data/Prefs.kt").contains("sp.getInt(\"fs_controls\", 0)"))
    }

    // ROT3 (found in lab run 43763822027, 2026-11-15): handing a one-time turn back to the tablet the instant the raw sensor shows the new position made the screen turn to the position Android still believed in
    // (a portrait flash, then landscape 0.45 s later: two engine re-layouts for one turn of the owner's hand). The hand-back waits until the tablet has stayed that way for a moment.
    @Test fun aOneTimeTurnIsHandedBackOnlyAfterTheTabletHasStayedInItsPositionForAMoment() {
        val f = source("geckoapp/src/main/kotlin/app/kestrel/browser/web/FullscreenTurner.kt")
        val moved = body(f, "private fun moved(degrees: Int) {")
        assertTrue(moved, moved.contains("Io.main.postDelayed(releaseNow, RELEASE_SETTLE_MS)") && moved.contains("else cancelRelease()") && !moved.contains("apply(base()"))
        val rel = body(f, "private fun releaseIfStillHeld() {")
        assertTrue(rel, rel.contains("FullscreenTurn.release(requested, posture)") && rel.contains("apply(base(), false,"))
        assertTrue("leaving full screen and the app going away cancel it", body(f, "fun exit() {").contains("cancelRelease()") && f.contains("fun paused() { cancelRelease(); stopSensor() }"))
        assertTrue("about half a second, long enough for Android's own rotation sensing", f.contains("const val RELEASE_SETTLE_MS = 650L"))
    }

    // ROT2, owner message 48: two screenshots of a page still laid out for the OLD orientation a few seconds after a turn. The cover and the pause of a turn wait until the full-screen page says it HAS the view's new size.
    @Test fun aTurnUnderAFullScreenPageWaitsForThePageToHaveTheNewSize() {
        val act = source("geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt")
        val fn = body(act, "internal fun onPageViewport(m: org.json.JSONObject) {")
        assertTrue(fn, fn.contains("if (matches) tab.gecko.vpOk = true") && fn.contains("turnSettler.pageReported(matches)") && fn.contains("if (turnSettler.turning) return"))
        assertTrue("a page can confirm a turn when it is full screen, reports and its viewport is the view's", act.contains("{ !labTurnWaitOff && fullscreenOn && fullscreenTab?.gecko?.vpOk == true }"))
        assertTrue("the nudge the turn asks for is the real size change of FB4, and the ring is a view of the cover", act.contains("{ resyncEngineSize() }, { turnHint }") && act.contains("turnCover = cover; turnHint = ring"))
        val machine = source("core/src/main/kotlin/app/kestrel/core/media/TurnSettleMachine.kt")
        assertTrue(machine.contains("TurnSettle.settled(n - lastChangeAt, n - startedAt, expects, confirmed)") && machine.contains("fun pageReported(matchesView: Boolean)"))
        assertTrue("a size change takes a confirmation back", machine.contains("fun sizeChanged() { if (active) { lastChangeAt = h.now(); confirmed = false } }"))
        val turn = source("geckoapp/src/main/assets/kestrel-shields/turn.js")
        assertTrue("the top frame says its viewport once soon after the page is up", turn.contains("if (TOP) setTimeout(function () { try { sendViewport(document.fullscreenElement ? 1 : 0); }"))
        assertTrue("a new session forgets that the page reports", source("geckoapp/src/main/kotlin/app/kestrel/browser/web/GeckoTab.kt").contains("g.vpOk = false"))
        val pick = body(act, "private fun tabOfReport(pageUrl: String): Tab? {")
        assertTrue("two tabs with the same address: the full-screen tab, then the tab in front, before the first one in the list", pick.indexOf("fullscreenTab?.takeIf { same(it) }") in 0 until pick.indexOf("current?.takeIf { same(it) }") && pick.indexOf("current?.takeIf { same(it) }") < pick.indexOf("tabs.firstOrNull { same(it) }"))
        assertTrue("a single-page site (the tab's address follows pushState, the page's is the one it loaded with): the same host", pick.contains("fun sameHost(t: Tab?)") && pick.indexOf("tabs.firstOrNull { same(it) }") < pick.indexOf("sameHost(it)") && pick.contains(".take(300)"))
        assertTrue("a new page has not told its size yet", act.contains("tab.gecko.vpOk = false } // (a new page has not told its size yet"))
    }

    // SND1, owner message 45: "Sound should not keep playing if I am not currently on the Kestrel tab." The engine suspends the media of an inactive session (proven in the emulator lab); the app adds a safety net.
    @Test fun aVideoThatIsNotShownDoesNotGoOnMakingSound() {
        val act = source("geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt")
        assertTrue("every session is created with suspendMediaWhenInactive", act.contains(".suspendMediaWhenInactive(true)"))
        assertTrue("the app leaving the screen sets the page inactive and starts the safety net", body(act, "override fun onStop() {").let { it.contains("restWhenLeft()") && it.contains("silenceStraysSoon()") } && body(act, "private fun restWhenLeft() {").contains("s.setActive(false)"))
        assertTrue("a tab switch starts the safety net", body(act, "private fun show(tab: Tab) {").contains("silenceStraysSoon()"))
        assertTrue("the Home screen over a playing page pauses it at once", body(act, "override fun onHome() {").contains("silenceStrays()"))
        val net = body(act, "private fun silenceStrays() {")
        assertTrue(net, net.contains("ms.pause()") && net.contains("t.gecko.videoPlaying") && net.contains("!homeShown(t)"))
        assertTrue("coming back to the app cancels the check", body(act, "override fun onStart() {").contains("removeCallbacks(strayCheck)"))
        assertTrue("Diagnostics shows the numbers", act.contains("out.add(strayLine())"))
    }

    // the second independent review of the video bar (research/REVIEW_ALPHA48.md addendum)
    @Test fun theVideoBarScriptsKeepTheirReviewFixes() {
        val dir = "geckoapp/src/main/assets/kestrel-shields/"
        val bar = source(dir + "videobar.js")
        val vfind = source(dir + "vfind.js")
        val content = source(dir + "content.js")
        val bg = source(dir + "background.js")
        assertFalse("RW7: a page cannot name a layer 'the bar'", bar.contains("data-kestrel-bar") || content.contains("data-kestrel-bar"))
        assertTrue("RW7: the bar is known by identity", bar.contains("api.isBar = function (el) { return !!bar && el === bar.host; }") && content.contains("window.KestrelVB.isBar(e.target)"))
        assertTrue("RW7: a script's own pointer events are nobody's touch", bar.contains("window.addEventListener('pointerdown', function (e) {\n      if (!e.isTrusted) return;"))
        assertTrue("RW5: a tap is shorter than the engine's long press", bar.contains("tap: 450"))
        assertTrue("RW1: a video that is not in the stack of elements under the finger counts only under a bare layer", vfind.contains("if (els.length && bare(els[0]))"))
        assertTrue("RW6: two frames of one size are ambiguous", vfind.contains("if (mine.length !== 1) return null;"))
        assertTrue("RW2: a full-screen web component's host gets the bar inside its shadow tree", bar.contains("return VF.rootOf(fe) || fe;"))
        assertTrue("RW4: the frame sends the video menu itself and only while the panel was not told", content.contains("if (told) return;") && bg.contains("r.src.length <= 2000"))
        assertTrue("RW11: an answer that did not come is not kept", bar.contains("done({ on: false, always: false }, false)"))
    }

    /** ANS51 (owner message 51: the real tablet's Diagnostics of alpha55): what was changed because of those numbers stays changed. */
    @Test fun theNumbersOfTheTabletsDiagnosticsAreActedOn() {
        val act = source("geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt")
        val dir = "geckoapp/src/main/assets/kestrel-shields/"
        // b: the entry said "video 0x0" for a film in a shadow root, so automatic turning did nothing: the player's own report tells the picture
        val msg = body(act, "private fun playerMessage(m: org.json.JSONObject): String {")
        assertTrue(msg, msg.contains("player.onMessage(m); filmPicture(m)"))
        val fp = body(act, "private fun filmPicture(m: org.json.JSONObject) {")
        assertTrue(fp, fp.contains("t.gecko.pictureW = w; t.gecko.pictureH = h; t.gecko.picturePlayed = true") && fp.contains("fullscreenPictureKnown()") && fp.contains("m.optString(\"k\") != \"vst\""))
        // c: a silent page is counted and its late first word is measured (the line said "0 ms, 0 turns measured")
        val machine = source("core/src/main/kotlin/app/kestrel/core/media/TurnSettleMachine.kt")
        assertTrue(machine.contains("if (!active) { lateWord(); return }") && machine.contains("silent++; lateFrom = startedAt") && machine.contains("silent pages: "))
        assertTrue("the silent limit is 6 s (owner message 52: a stale layout after 3 s) and the nudge waits 2.5 s", source("core/src/main/kotlin/app/kestrel/core/media/TurnSettle.kt").let { it.contains("const val SILENT_MS = 6000L") && it.contains("const val NUDGE_AFTER_MS = 2500L") })
        assertTrue("only a page that SPOKE with a wrong size is nudged (ANS52)", machine.contains("if (expects && heard > 0 && !confirmed && !nudged && TurnSettle.nudgeDue(n - lastChangeAt))"))
        // d: a page that is only busy does not end the session (it did three times in 160 s and every restart popped the controls up)
        val pc = source("geckoapp/src/main/kotlin/app/kestrel/browser/web/PlayerController.kt")
        assertTrue(pc.contains("PlayerRules.pageGone(SystemClock.uptimeMillis() - lastReportAt)") && !pc.contains("SILENT_END_MS"))
        // e: stalls, the script's own cost and the film's frames travel from the page to Diagnostics and to "Real video"
        val vp = source(dir + "player.js")
        assertTrue(vp.contains("m.lt = Math.round(s.late); s.late = 0;") && vp.contains("m.pc = Math.round(mono() - t0);") && vp.contains("function mono() { try { return performance.now();") && vp.contains("if (document.hidden) return;") && vp.contains("tf: tf, df: df") && vp.contains("getVideoPlaybackQuality"))
        assertTrue(source(dir + "background.js").contains("lt: n(m.lt, 0, 60000), pc: n(m.pc, 0, 60000), tf: n(m.tf, 0, 2000000000), df: n(m.df, 0, 2000000000), sh: m.sh === 1 ? 1 : 0"))
        assertTrue(pc.contains("health.onReport(m.optInt(\"lt\"), m.optInt(\"pc\"), m.optInt(\"tf\", -1), m.optInt(\"df\", -1)") && pc.contains("${'$'}{health.line()}") && pc.contains("if (quiet) return"))
        assertTrue("the frames reach the Real video line", act.contains("player.onLook = { page, frames, dropped, seconds, w, h -> filmLook(page, frames, dropped, seconds, w, h) }") && act.contains("videoQuality.add(host, frames, dropped, 0, seconds, w, h"))
        // ANS52a: the engine's view is held at its old size for the first frame of a turn that gets the cover, and released right after that frame (the blocking resize then happens behind the cover)
        assertTrue(body(act, "override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {").contains("if (turnSettler.turning) holdGeckoView()"))
        val hold = body(act, "private fun holdGeckoView() {")
        assertTrue(hold, hold.contains("lp.width = w; lp.height = h; geckoView.layoutParams = lp") && hold.contains("addOnDrawListener(l)") && hold.contains("turnSettler.firstFrame()") && hold.contains("TurnSettle.HOLD_MAX_MS"))
        val rel = body(act, "private fun releaseGeckoHold(why: String) {")
        assertTrue(rel, rel.contains("lp.width = FrameLayout.LayoutParams.MATCH_PARENT; lp.height = FrameLayout.LayoutParams.MATCH_PARENT") && rel.contains("addOnGlobalLayoutListener"))
        assertTrue("the cover stays while the view waits for its size", act.contains("{ turnHolding || turnResizeAwaited }"))
        assertTrue("a leave of the app and the closing give the view its size back", act.contains("releaseGeckoHold(\"the app was left\")") && act.contains("releaseGeckoHold(\"closing\")"))
        assertTrue("the 1 px resync does not add a second size change while the view is held", body(act, "private fun resyncEngineSize() {").contains("if (turnHolding) return"))
        assertTrue(source("core/src/main/kotlin/app/kestrel/core/media/TurnSettleMachine.kt").contains("if (h.resizePending()) lastChangeAt = n"))
        // review of alpha56: a second film on the same page turns too (the first report of EVERY full screen), a private tab's film size is never written down, only a film in a shadow tree adds to Real video, the page gives up on an app that does not answer only after SECONDS of it
        assertTrue(act.contains("val first = !filmPictureTold") && act.contains("if (on) { filmPictureTold = false; fsTurner.enter();"))
        assertTrue(source("geckoapp/src/main/kotlin/app/kestrel/browser/web/FullscreenTurner.kt").let { it.contains("private val isPrivate: () -> Boolean") && it.contains("video ${'$'}{shape(w, h)}") && it.contains("became known (${'$'}{shape(w, h)})") } && act.contains("{ current?.isPrivateTab == true })"))
        assertTrue(pc.contains("if (lookShadow) onLook(") && pc.contains("lookShadow = m.optInt(\"sh\") == 1"))
        assertTrue(source("core/src/main/kotlin/app/kestrel/core/player/FilmHealth.kt").contains("if (df > MAX_FPS * maxOf(1L, dt / 1000L) + 60L) return"))
        assertTrue(vp.contains("mono() - s.refusedAt >= C.giveUpMs") && vp.contains("giveUpMs: 8000"))
        // g: no page look is read back while a page is full screen (the tablet's log: two 'look-saved' during a film; the read-back competes with the decoder and saves the film's frame as the page's look)
        assertTrue(body(act, "private fun captureLook(tab: Tab?, why: String, minGapMs: Long = LastLookRules.MIN_GAP_MS.toLong()) {").contains("if (fullscreenOn) return"))
        // f: how long the app's own part and the engine's part of a turn take is written down
        assertTrue(source("geckoapp/src/main/kotlin/app/kestrel/browser/web/KestrelGeckoView.kt").let { it.contains("override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int)") && it.contains("the engine view's own layout") } && act.contains("the app's own handling took"))
    }

    /** ANS52i (owner message 52): Kestrel's own player is offered only for what it can play, never touches DRM or a stream without an address, keeps its memory small and its sound off when the screen is left. */
    @Test fun kestrelsOwnPlayerIsOfferedOnlyForWhatItCanPlayAndStaysSmall() {
        val flow = source("geckoapp/src/main/kotlin/app/kestrel/browser/web/VideoFlow.kt")
        val target = body(flow, "private fun nativeTarget(choice: VideoPanel.Choice): NativeTarget? {")
        assertTrue(target, target.contains("t.kind != MediaKind.FILE || t.audioOnly") && target.contains("c.kind != MediaKind.HLS || t.audioOnly") && !target.contains("MediaKind.DASH"))
        assertTrue("the sheet's second button comes only from the build that can play", flow.contains("override fun canPlay(choice: VideoPanel.Choice): Boolean = nativeTarget(choice) != null"))
        assertTrue(source("app/src/main/kotlin/app/kestrel/browser/ui/VideoPanel.kt").contains("fun canPlay(choice: Choice): Boolean = false"))
        val player = source("geckoapp/src/main/kotlin/app/kestrel/browser/NativePlayerActivity.kt")
        val factory = source("geckoapp/src/main/kotlin/app/kestrel/browser/web/PlayerFactory.kt")   // ANS55f: the ExoPlayer is built in ONE place now, for the full-screen screen and the player inside the page
        val playerAndFactory = player + factory
        assertTrue("hardware decoders first, no software extension decoders", source("geckoapp/src/main/kotlin/app/kestrel/browser/web/PlayerFactory.kt").let { it.contains("it.hardwareAccelerated && !it.softwareOnly") && it.contains("EXTENSION_RENDERER_MODE_OFF") } && player.contains("PlayerFactory.create(this, url, headerLines"))
        assertTrue("small buffers: 15 to 30 s, 16 MiB at most (the app heap class is 128 MB)", playerAndFactory.contains("setBufferDurationsMs(15_000, 30_000, 1_500, 3_000)") && playerAndFactory.contains("setTargetBufferBytes(16 * 1024 * 1024)"))
        assertTrue("sound off when the screen is left, audio focus and headphones handled", player.contains("override fun onPause() {") && player.contains("player?.pause()") && playerAndFactory.contains("AudioAttributes.DEFAULT, true") && playerAndFactory.contains("setHandleAudioBecomingNoisy(true)"))
        assertTrue("a private tab's film is not counted or logged", player.contains("private fun say(event: String, text: String) { if (!priv) Health.log") && player.contains("if (!priv) { NativePlayerStats.plays++"))
        val manifest = source("geckoapp/src/main/AndroidManifest.xml")
        assertTrue("its own window, not exported, handles the turn itself", manifest.contains("android:name=\".NativePlayerActivity\"") && manifest.substringAfter("android:name=\".NativePlayerActivity\"").substringBefore("/>").let { it.contains("android:exported=\"false\"") && it.contains("orientation|screenSize") })
        assertTrue("Media3 is the version the engine carries", source("geckoapp/build.gradle.kts").contains("val media3Version = \"1.11.1\""))
    }

    /** ANS52g (owner message 52, "optimized for the hardware"): the engine's preferences cannot hide VP9 on the tablet, so the PAGE answers "no" for what the settings and the chips rule out; a policy that is not known is never applied. */
    @Test fun theVideoFormatPolicyIsEnforcedInThePageAndFollowsTheSettings() {
        val dir = "geckoapp/src/main/assets/kestrel-shields/"
        val manifest = source(dir + "manifest.json")
        assertTrue("declared (not registered at run time) in the page's own world, every frame, from the first script", manifest.substringAfter("\"codec-main.js\"").substringBefore("}").let { it.contains("\"world\": \"MAIN\"") && it.contains("\"all_frames\": true") && it.contains("\"run_at\": \"document_start\"") })
        val js = source(dir + "codec-main.js")
        assertTrue("the three questions a player asks are answered by the policy", js.contains("replace(MediaSource, 'isTypeSupported'") && js.contains("replace(HTMLMediaElement.prototype, 'canPlayType'") && js.contains("replace(MediaCapabilities.prototype, 'decodingInfo'"))
        assertTrue("a policy that is not known is never applied, and a question without a size is never refused for its size", js.contains("typeof t === 'string' && policy") && js.contains("if (!(w > 0 && h > 0)) return false;"))
        assertTrue("the isolated world's copy does nothing", js.contains("typeof browser !== 'undefined' && browser && browser.runtime"))
        val content = source(dir + "content.js")
        assertTrue("the content script hands over what the app said and relays only checked numbers, ten at most", content.contains("typeof r.cx === 'string'") && content.contains("cReports >= 10") && content.contains("p.length !== 5"))
        val bg = source(dir + "background.js")
        assertTrue("the policy rides in the fifth field of the page answer and comes back as cx; an older app keeps the last one", bg.contains("if (parts.length > 4) codecCfg =") && bg.contains("cx: codecCfg") && bg.contains("vx: vcxText()"))
        val bridge = source("geckoapp/src/main/kotlin/app/kestrel/browser/web/ShieldsBridge.kt")
        assertTrue("every page answer carries the policy", bridge.contains("\":\" + guard + \":\" + videoPolicy()"))
        val act = source("geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt")
        assertTrue("the activity builds it from the two Settings rows and the device's limits, and Diagnostics shows it", act.contains("videoPolicy = { app.kestrel.browser.web.VideoFormats.policy(applicationContext, prefs) }") && act.contains("app.kestrel.browser.web.VideoFormats.line(applicationContext, prefs)"))
        assertTrue("the limits come from the hardware decoders only, and the probe also runs when only the limits are missing", source("geckoapp/src/main/kotlin/app/kestrel/browser/DeviceVideo.kt").contains("it.mime == mime && it.hardware") && source("geckoapp/src/main/kotlin/app/kestrel/browser/GeckoEngine.kt").contains("DeviceVideo.hardware(ctx) == null || DeviceVideo.limits(ctx) == null"))
        val settings = source("app/src/main/kotlin/app/kestrel/browser/ui/SettingsView.kt")
        assertTrue("both rows exist: the formats row (Automatic by default) and the 30 frames switch (off by default)", settings.contains("choice(\"Video formats offered to sites\"") && settings.contains("toggle(\"At most 30 frames a second\"") && source("app/src/main/kotlin/app/kestrel/browser/data/Prefs.kt").contains("bool(\"vid_fps30\", false)"))
    }

    /** ANS52h (owner message 52): the Yahoo film's page picked the 1920 x 1080 rung on a 973 x 600 screen. The extension takes the rungs above a cap out of HLS MASTER playlists and nothing else, and a doubt is never the page's problem. */
    @Test fun thePictureSizeCapOnlyTouchesMasterPlaylistsAndNeverBreaksThePage() {
        val dir = "geckoapp/src/main/assets/kestrel-shields/"
        val bg = source(dir + "background.js")
        assertTrue("narrow and blocking: only addresses that name a .m3u8 are held, only a 200 GET from a tab, only while the app's cap is on", bg.contains("urls: ['http://*/*.m3u8*', 'https://*/*.m3u8*']") && bg.contains("}, ['blocking', 'responseHeaders']);") && bg.contains("if (!(hlsCap > 0) || d.statusCode !== 200 || d.method !== 'GET' || d.tabId < 0) return {};"))
        assertTrue("any doubt hands the bytes over as they came: not text, too big, no master list, a stream error, a throw", bg.contains("{ fatal: true }") && bg.contains("hls.notText++; hlsWrite(f, chunks); f.close(); return;") && bg.contains("var HLS_MAX_BYTES = 524288;") && bg.contains("f.onerror = function () { hls.err++; try { f.disconnect(); }"))
        assertTrue("the cap is the sixth field of the page answer, and nonsense means off", bg.contains("if (parts.length > 5) { var hc = parseInt(parts[5], 10); hlsCap = (hc >= 320 && hc <= 20000) ? hc : 0; }"))
        val manifest = source(dir + "manifest.json")
        assertTrue("the pure rewrite is loaded before the background page that uses it", manifest.indexOf("\"hlscap.js\"") in 1 until manifest.indexOf("\"background.js\""))
        val cap = source(dir + "hlscap.js")
        assertTrue("only a master playlist, the smallest rungs always stay, a rung without a size stays", cap.contains("text.indexOf(STREAM_INF) < 0) return null") && cap.contains("r.size > limit && r.size > floor") && cap.contains("return (a > 0 && b > 0) ? Math.max(a, b) : 0;"))
        assertTrue("every page answer carries the cap after the video policy", source("geckoapp/src/main/kotlin/app/kestrel/browser/web/ShieldsBridge.kt").contains("videoPolicy() + \":\" + pictureCap()"))
        assertTrue("the activity tells the extension what the setting and the screen make of it", source("geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt").let { it.contains("pictureCap = { app.kestrel.browser.web.VideoFormats.cap(applicationContext, prefs) }") && it.contains("VideoFormats.capLine(applicationContext, prefs)") })
        assertTrue("the setting is Automatic by default and has its row", source("app/src/main/kotlin/app/kestrel/browser/data/Prefs.kt").contains("sp.getInt(\"video_cap\", 0).coerceIn(0, 4)") && source("app/src/main/kotlin/app/kestrel/browser/ui/SettingsView.kt").contains("choice(\"Picture size from sites\""))
    }

    /** ANS53a-f (owner message 53, on alpha56): nothing starts or loads before a press, the controls are instant, the download button follows the page in front, Kestrel's own player follows the tablet and lists its pictures. */
    @Test fun ownerMessage53IsActedOn() {
        val dir = "geckoapp/src/main/assets/kestrel-shields/"
        // a, b: the gate
        val manifest = source(dir + "manifest.json")
        assertTrue("declared in the page's own world, every frame, from the first script", manifest.substringAfter("\"gate-main.js\"").substringBefore("}").let { it.contains("\"world\": \"MAIN\"") && it.contains("\"all_frames\": true") && it.contains("\"run_at\": \"document_start\"") })
        val gate = source(dir + "gate-main.js")
        assertTrue("a MediaSource source is held, play() without an activation is refused like the engine would, preload is none, autoplay is not applied", gate.contains("isBlob(v)") && gate.contains("NotAllowedError") && gate.contains("s.call(this, 'none')") && gate.contains("openEl(this, 'play')"))
        assertTrue("a real tap on the picture and Kestrel's own controls open an element; a stream is never held", gate.contains("pressAt(e.clientX, e.clientY, tg)") && gate.contains("OPEN_EVENT") && gate.contains("r.open = true"))
        assertTrue("closed until the content script says the rule is off", gate.contains("var on = true;") && gate.contains("d === '0'"))
        for (f in listOf("content.js", "videobar.js", "player.js")) assertTrue("$f tells the gate before its own play()", source(dir + f).contains("gate("))
        assertTrue("the content script hands over the rule (gt) and relays seven checked numbers", source(dir + "content.js").let { it.contains("r.gt === false") && it.contains("p.length !== 7") && it.contains("k: 'vgt'") })
        assertTrue("the background page reads flag 1024 and counts what was held", source(dir + "background.js").let { it.contains("gt: !told || (f & 1024) !== 0") && it.contains("vg: vgtText()") })
        val bridge = source("geckoapp/src/main/kotlin/app/kestrel/browser/web/ShieldsBridge.kt")
        assertTrue("flag 1024 follows the Settings switch, with one exception: a site the person allowed to start its videos by itself (VD1, Shields panel)", bridge.contains("val pressToPlay = prefs().videoPressToPlay && !s.autostartVideo") && bridge.contains("(if (pressToPlay) 1024 else 0)"))
        assertTrue("the engine is told: autoplay 5, preload none", source("geckoapp/src/main/kotlin/app/kestrel/browser/GeckoEngine.kt").let { it.contains("triInt(\"media.autoplay.default\", if (prefs.videoPressToPlay) 5 else null)") && it.contains("triInt(\"media.preload.default\"") && it.contains("triInt(\"media.preload.auto\"") })
        assertTrue("a muted start is refused too while the rule is on (except on a site the person allowed, VD1)", source("geckoapp/src/main/kotlin/app/kestrel/browser/web/TabDelegates.kt").contains("if (siteOk || (!a.prefs.videoPressToPlay && a.prefs.videoMutedAutoplay)) PermissionDelegate.ContentPermission.VALUE_ALLOW else PermissionDelegate.ContentPermission.VALUE_DENY"))
        assertTrue("on by default, with its switch", source("app/src/main/kotlin/app/kestrel/browser/data/Prefs.kt").contains("bool(\"vid_press_play\", true)") && source("app/src/main/kotlin/app/kestrel/browser/ui/SettingsView.kt").contains("toggle(\"Videos start only when I press play\""))
        // c: instant controls
        val tap = source("core/src/main/kotlin/app/kestrel/core/player/TapMachine.kt")
        assertTrue("a tap toggles at once: no timer in the tap machine", !tap.contains("schedule") && tap.contains("        h.single()\n"))
        assertTrue("and without a fade", source("core/src/main/kotlin/app/kestrel/core/player/ControlsMachine.kt").contains("if (shown) hide(false) else show(hideAfterMs, false)"))
        val act = source("geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt")
        assertTrue("the activity answers a tap on the glass itself", act.contains("player.appTap((downX * 1000f / window.decorView.width.coerceAtLeast(1)).toInt()"))
        val ctl = source("geckoapp/src/main/kotlin/app/kestrel/browser/web/PlayerController.kt")
        assertTrue("the page's copy of that tap is matched by the time of the touch and dropped, a tap on a page button is put back", ctl.contains("matchesAppTap(ts)") && ctl.contains("model.undoTap(prevShown)"))
        assertTrue("the page script names the time of the touch and the taps on its own buttons", source(dir + "player.js").let { it.contains("ts: e ? stamp(e) : 0") && it.contains("pg: 1") })
        // e: the download button
        assertTrue("the button, the sheet and the menu entry ignore a page under the Home screen", body(act, "internal fun refreshDownloadButton() {").contains("homeShown(t)") && body(act, "override fun onDownload() {").contains("homeShown(t)") && source("geckoapp/src/main/kotlin/app/kestrel/browser/web/VideoFlow.kt").contains("!a.onHomeScreen(t)"))
        // f, d: Kestrel's own player
        val np = source("geckoapp/src/main/kotlin/app/kestrel/browser/NativePlayerActivity.kt")
        assertTrue("it follows the tablet (no forced landscape), has the rotate button and a surface that is a point until the shape is known", np.contains("FullscreenTurner(this, { FullscreenTurn.MODE_FOLLOW }") && !np.contains("SENSOR_LANDSCAPE") && np.contains("FrameLayout.LayoutParams(1, 1, Gravity.CENTER)") && np.contains("showRotate = true") && np.contains("override fun onRotate() { turner.rotatePressed()"))
        val pq = source("geckoapp/src/main/kotlin/app/kestrel/browser/web/PlayerQuality.kt")
        assertTrue("it lists every picture of the stream and carries the pick out as a track override, remembered (one class, PlayerQuality, for the full-screen player and the player inside the page: ANS60c)",
            pq.contains("TrackSelectionOverride(") && pq.contains("remember(cls)") && pq.contains("return distinct >= 2") && np.contains("controls.showQuality = quality.onTracks(p, tracks)") && np.contains("Prefs.get(applicationContext).nativeMaxH = it"))
        // the independent review of the gate (research/ANS53_GATE_REVIEW.md)
        assertTrue("only VIDEO is gated (a music player's next track must play), only a MediaSource's blob: address is held, a stream gets its autoplay back", gate.contains("x.nodeName === 'VIDEO'") && !gate.contains("'AUDIO'") && gate.contains("defMethod(URL, 'createObjectURL'") && gate.contains("openEl(this, 'stream')"))
        assertTrue("a tap opens the video it landed on or in, a tap on the player counts 30 s, a gesture 1.2 s although the activation was used up, a play() before the app's answer waits for it", gate.contains("sameBox(el, target)") && gate.contains("pressedRecently(this)") && gate.contains("lastGesture < 1200") && gate.contains("else if (!told)"))
        assertTrue("an app that did not answer leaves the gate closed", source(dir + "background.js").contains("gt: !told || (f & 1024) !== 0"))
        // lab run 43812820865: the rule OFF must give the page's own autoplay back; the lab drives the player screen through a DEBUG-only exported activity, the release stays closed
        assertTrue("the rule off gives the page's autoplay back (markup and script)", gate.contains("why === 'off' || why === 'stream'") && gate.contains("dAutoplay.set.call(el, true)"))
        val mainManifest = source("geckoapp/src/main/AndroidManifest.xml")
        val npDecl = mainManifest.substring(mainManifest.indexOf("android:name=\".NativePlayerActivity\""), mainManifest.indexOf("android:name=\".NativePlayerActivity\"") + 500)
        assertTrue("the release manifest keeps the player screen closed to other apps", npDecl.contains("android:exported=\"false\""))
        assertTrue("only the DEBUG variant opens it (the lab's am start)", source("geckoapp/src/debug/AndroidManifest.xml").let { it.contains("app.kestrel.browser.NativePlayerActivity") && it.contains("android:exported=\"true\"") })
        // d.2: the page's own full-screen controls get the list too (a hand-over: the page's player cannot be told to change its picture)
        val flow = source("geckoapp/src/main/kotlin/app/kestrel/browser/web/VideoFlow.kt")
        assertTrue("the pictures come from the film's master playlist and a pick starts Kestrel's own player at the page's second with that picture", flow.contains("PageQuality.rungs(master.variants)") && flow.contains("fun pageFilm(tab: Tab): PageFilm?") && flow.contains("NativePlayerActivity.launch(a, c.url, headers, startMs, 720, tab.isPrivateTab, tab.gecko.pictureW, tab.gecko.pictureH, rung, rung == null)"))
        assertTrue("the controls draw the button only while the film offers a choice, and tell the activity where the film is", ctl.contains("view.showQuality = qualityAvailable()") && ctl.contains("override fun onQuality()") && ctl.contains("qualityPressed(v.timeS, v.lengthS)"))
        assertTrue("the activity opens the list over the controls, closes it first on Back, and a tap on the sheet is not a tap on the picture", act.contains("qualitySheet.show(\"Quality\"") && act.contains("if (::qualitySheet.isInitialized && qualitySheet.isOpen) { qualitySheet.dismiss(); return true }") && ctl.contains("fun controlAt(wx: Float, wy: Float): Boolean = sheetOpen() ||"))
        assertTrue("a pick from the page's list wins over the remembered cap and is matched against what the stream really offers", source("geckoapp/src/main/kotlin/app/kestrel/browser/web/PlayerQuality.kt").let { it.contains("pick != null -> QualityLabel.pClass(pick.w, pick.h)") && it.contains("QualityLabel.nearest(w, rowsNow.map { it.first })") } && np.contains("fun launch(from: Context, url: String, headers: List<String>, startMs: Long, maxH: Int, priv: Boolean, w: Int, h: Int, pick: QualityLabel.Rung? = null, auto: Boolean = false, fromPage: Boolean = false, alts: List<SiblingQualities.Alt> = emptyList())"))
    }

    // ANS55f (owner message 55: "Can the player be inside the website so the video plays but I still see the website around it?"): Kestrel's own player over the page's own video box (research/ANS55_INLINE_PLAYER.md)
    @Test fun ownerMessage55TheFilmPlaysInsideThePage() {
        val flow = source("geckoapp/src/main/kotlin/app/kestrel/browser/web/VideoFlow.kt")
        val host = source("geckoapp/src/main/kotlin/app/kestrel/browser/web/InlineHost.kt")
        val view = source("geckoapp/src/main/kotlin/app/kestrel/browser/web/InlinePlayer.kt")
        val act = source("geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt")
        val shields = "geckoapp/src/main/assets/kestrel-shields/"
        val gate = source(shields + "gate-main.js"); val content = source(shields + "content.js"); val bg = source(shields + "background.js")
        val box = source("core/src/main/kotlin/app/kestrel/core/media/InlineBox.kt")
        assertTrue("the film starts inside the page ONLY through the hand-over, after the person's tap (the press check comes first), never for a playlist that came late or a page that went full screen",
            flow.indexOf("a.inline.start(") > flow.indexOf("if (!pressed) return decline(") && flow.contains("if (inlineOnly && why != WebHandOver.Why.LATE) geometry?.let") && flow.contains("val inlineOnly = a.prefs.webInline && why != WebHandOver.Why.FULLSCREEN"))   // VF1: the same rule, now also the only way the inline player is reached
        assertTrue("the person's setting decides: Settings > Play web videos inside the page, on by default, saved with the backup",
            source("app/src/main/kotlin/app/kestrel/browser/data/Prefs.kt").contains("bool(\"web_inline\", true)") && source("app/src/main/kotlin/app/kestrel/browser/ui/SettingsView.kt").contains("Play web videos inside the page")
                && source("app/src/main/kotlin/app/kestrel/browser/data/BackupManager.kt").contains("Spec(\"web_inline\", T.BOOL)") && flow.contains("val inlineOnly = a.prefs.webInline && why"))
        assertTrue("the page's box comes from the gate and is checked twice (the content script's ranges, the background page's top-frame flag); a box in a frame, under a fixed or sticky ancestor or in a scroller of its own is never placed",
            gate.contains("function geomOf(el)") && gate.contains("cs.position === 'fixed' || cs.position === 'sticky'") && content.contains("function geo(a)") && bg.contains("tp: sender.frameId === 0 ? 1 : 0") && flow.contains("m.optInt(\"tp\") != 1") && box.contains("!p.follows"))
        assertTrue("the overlay follows the page by the engine's compositor (CompositorScrollDelegate), never by a message of the page's script (a busy page would lag)",
            host.contains("GeckoSession.CompositorScrollDelegate") && host.contains("InlineBox.Track(") && !host.contains("pageScrolled") && !view.contains("runtime.sendMessage"))
        assertTrue("the picture is a media-overlay SurfaceView (above the engine's own surface, below the window's views) and never stretched",
            view.contains("PictureSurface(this, true,") && source("geckoapp/src/main/kotlin/app/kestrel/browser/web/PictureSurface.kt").contains("setZOrderMediaOverlay(true)") && view.contains("InlineBox.letterbox(") && view.contains("a point until the shape of the picture is known"))
        assertTrue("a drag or a second finger that starts on the picture goes to the page (it scrolls or zooms as if nothing lay over it); a short tap is the controls'",
            view.contains("private fun startPass()") && view.contains("ACTION_POINTER_DOWN -> if (!passing) startPass()") && host.contains("engine.dispatchTouchEvent(c)") && view.contains("model.onTap("))
        for (why in listOf("inline.backPressed()", "inline.stop(\"the app was left\")", "inline.stop(\"the screen turned\")", "inline.stop(\"another page is in front\")", "inline.stop(\"the page changed\")", "inline.stop(\"the tab list opened\")", "inline.stop(\"the page went full screen\")", "inline.stop(\"closing\")"))
            assertTrue("every way the page stops being what the person sees ends the film: $why", act.contains(why))
        assertTrue("a pinch, a scroll that cannot be followed or a box scrolled out of view ends the film, a box mostly out of view pauses it",
            host.contains("the page was pinched") && view.contains("stop(\"scrolled out of view\")") && view.contains("mostly out of view: paused") && box.contains("Math.abs(zoom - zoomRef) > zoomRef * 0.03"))
        assertTrue("a private tab's film is not logged or counted by the inline player",
            view.contains("private fun say(event: String, text: String) { if (!priv) Health.log") && view.contains("if (!priv) { NativePlayerStats.plays++") && host.contains("if (!p) { WebHandStats.lastInlineEnd = why"))
        assertTrue("no picture for 7 s, or an error before the first picture, gives the film back to the page's own player",
            view.contains("> 7_000L") && view.contains("stop(\"no picture\", failed = true)") && view.contains("stop(\"failed before the first picture\", failed = true)") && host.contains("a.nativeFilmFailed()"))
        assertTrue("the full-screen button hands the same second to the full-screen player; the film that is up is not started twice; a new film replaces the old one",
            host.contains("NativePlayerActivity.launch(a, u, h, positionMs") && flow.contains("a.inline.url == d.url") && host.contains("if (view.active) view.stop(\"a new film\")"))
        assertTrue("the film is released at once when it ends (no sound after it) and its place is kept for 'pressed again continues'", view.contains("try { p.release() }") && view.contains("NativePlayerActivity.lastPositionMs = pos"))
        assertTrue("Diagnostics counts the films inside the page", source("geckoapp/src/main/kotlin/app/kestrel/browser/web/WebHandStats.kt").contains("inside the page: \$inline film(s)"))
    }

    // ANS55f review (2026-11-16, ship-code-reviewer): what the independent review of the inline player found, pinned
    @Test fun theFilmInsideThePageStartsOnlyWhileThePageIsInFrontAndEndsWhenItsAddressChanges() {
        val flow = source("geckoapp/src/main/kotlin/app/kestrel/browser/web/VideoFlow.kt")
        val act = source("geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt")
        val host = source("geckoapp/src/main/kotlin/app/kestrel/browser/web/InlineHost.kt")
        assertTrue("a film starts (inside the page or full screen) only while the app is in front and nothing lies over the page: a late answer after Home or a page script's own question starts nothing",
            flow.contains("if (!a.pageInFront()) return decline(") && act.contains("internal fun pageInFront(): Boolean = onScreenNow && tabGrid.visibility != View.VISIBLE") && act.contains("!sheet.isShowing"))
        assertTrue("a tap on the film's own buttons does not renew the 15 s press window", act.contains("inline.active && inline.covers(ev.rawX, ev.rawY)) return false"))
        assertTrue("an address change without a page load (pushState, #link) ends the film; so does a killed or hibernated page process",
            host.contains("fun addressChanged(") && source("geckoapp/src/main/kotlin/app/kestrel/browser/web/TabDelegates.kt").contains("a.pageAddressChanged(tab, url)") && act.contains("inline.stop(\"the page's process went\")") && act.contains("inline.stop(\"the tab was put to sleep\")"))
        assertTrue("the neon glow holds still while the film plays inside the page", act.contains("inline.active)))") && host.contains("a.inlineChanged()"))
    }

    // ANS58c (owner message 58: "When I logged in, switched to a different app and came back to Kestrel, it reloaded the page and I was logged out", in a private tab)
    @Test fun aPrivateTabIsNeverPutToSleepByTheMemoryHandlingAndAnAnchorSessionKeepsThePrivateLogins() {
        val act = source("geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt")
        val rules = source("core/src/main/kotlin/app/kestrel/core/tabs/LiveBudget.kt")
        assertTrue("the rule: never a private tab, by the budget or because the app was left", rules.contains("fun mayHibernate(isCurrent: Boolean, hasLiveChild: Boolean, isPrivate: Boolean): Boolean = !isCurrent && !hasLiveChild && !isPrivate") && rules.contains("fun mayHibernateInBackground(isPrivate: Boolean, awayMs: Long, level: Int): Boolean = !isPrivate && level >= TRIM_COMPLETE && awayMs >= AWAY_BEFORE_SLEEP_MS"))
        assertTrue("hibernate itself refuses a private tab, the live limit and the trim handler ask the rule", act.contains("if (tab.isPrivateTab) { Health.count(\"tabs.privateKept\")") && act.contains("LiveBudget.sleepPlan(") && rules.contains("val pool = live.filter { mayHibernate(it.isCurrent, it.hasLiveChild, it.isPrivate) }") && act.contains("LiveBudget.mayHibernateInBackground(it.isPrivateTab, if (pausedAt == 0L) 0L else SystemClock.uptimeMillis() - pausedAt, level)"))
        assertTrue("one hidden private session stays open while any private tab exists (a replaced session is never the last one: the engine forgets private logins then) and goes with the last private tab",
            act.contains("private var privateAnchor: GeckoSession? = null") && act.contains("private fun syncPrivateAnchor()") && act.contains("if (tab.isPrivateTab) syncPrivateAnchor()") && act.contains("syncPrivateAnchor()                                                      // ANS58c") && act.contains("try { privateAnchor?.close() }"))
    }

    // ANS58a/b (owner message 58): none of our scripts runs inside a human-check frame (Cloudflare Turnstile and the like)
    @Test fun ourScriptsDoNotRunInsideTheHumanCheckFrames() {
        val manifest = source("geckoapp/src/main/assets/kestrel-shields/manifest.json")
        val blocks = Regex("\"matches\": \\[\\s*\"http://\\*/\\*\",\\s*\"https://\\*/\\*\"\\s*\\],\\s*\"exclude_matches\": \\[([^\\]]*)\\]").findAll(manifest).toList()
        assertTrue("every content script for the web has an exclude list (8 blocks): ${blocks.size}", blocks.size >= 8)
        for (b in blocks) for (h in listOf("https://challenges.cloudflare.com/*", "https://*.hcaptcha.com/*", "https://www.google.com/recaptcha/*", "https://*.arkoselabs.com/*", "https://*.captcha-delivery.com/*"))
            assertTrue("the exclude list names $h", b.groupValues[1].contains(h))
    }

    // ANS57 (owner message 57: VLC-style gestures; research/ANS57_VLC_GESTURES.md)
    @Test fun ownerMessage57VlcStyleGestures() {
        val math = source("core/src/main/kotlin/app/kestrel/core/player/PlayerGestures.kt")
        assertTrue("VLC's numbers: 3 s base + 10 min at 8 cm on the fourth power, 1 cm dead zone, steep = more than 2, 5 % to begin a vertical drag, 1.25 of the range, left 3/7 brightness, right 3/7 volume",
            math.contains("SEEK_BASE_MS = 3000.0") && math.contains("SEEK_SCALE_MS = 600000.0") && math.contains("SEEK_REF_CM = 8.0") && math.contains(".pow(4)") && math.contains("SEEK_MIN_CM = 1.0") && math.contains("STEEP = 2.0") &&
                math.contains("VERTICAL_START = 0.05") && math.contains("LEVEL_FACTOR = 1.25") && math.contains("LEFT_END = 3.0 / 7.0") && math.contains("RIGHT_START = 4.0 / 7.0"))
        assertTrue("the film is moved only when the finger lets go; ANS60a (owner message 60: 'work without a long press'): a drag decides by its direction at once, the rest (350 ms) only shows a hint, the middle strip is the page's inside the page, the long press first is an option",
            math.contains("seekCommit(jump)") && math.contains("HOLD_MS = 350L") && math.contains("private fun decide(") && math.contains("cfg.middlePasses") && math.contains("val holdFirst: Boolean = false") && !math.contains("sideways without the long press: nothing"))
        assertTrue("ANS60b (owner message 60): the hint follows the side: brightness / volume at the sides (slide up or down), seek in the middle (slide left or right), in the owner's words",
            math.contains("Slide up or down for brightness") && math.contains("Slide up or down for volume") && math.contains("Slide left or right to seek") && source("geckoapp/src/main/kotlin/app/kestrel/browser/web/VideoGestures.kt").let { it.contains("GestureMath.hintText(hint)") && !it.contains("HINT =") })
        val model = source("core/src/main/kotlin/app/kestrel/core/player/PlayerModel.kt")
        assertTrue("a double tap on a side seeks AND puts the controls away (the owner: I'm not selecting video controls); the skip buttons do not", model.contains("controls.seekGesture(); h.feedback(zone, burst)") && source("core/src/main/kotlin/app/kestrel/core/player/ControlsMachine.kt").contains("fun seekGesture()"))
        val np = source("geckoapp/src/main/kotlin/app/kestrel/browser/NativePlayerActivity.kt"); val ip = source("geckoapp/src/main/kotlin/app/kestrel/browser/web/InlinePlayer.kt")
        val act = source("geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt"); val vg = source("geckoapp/src/main/kotlin/app/kestrel/browser/web/VideoGestures.kt"); val lv = source("geckoapp/src/main/kotlin/app/kestrel/browser/web/VideoLevels.kt")
        assertTrue("the full-screen player, the player inside the page (hold first: a plain drag scrolls the page) and the page's own full screen all use the one engine",
            np.contains("VideoGestures(this") && np.contains("holdFirst = false") && ip.contains("holdFirst = prefs.videoGesturesHold") && ip.contains("middlePasses = true") && act.contains("if (pageFilmGestureTouch(ev)) return true") && act.contains("holdFirst = false)"))
        assertTrue("the page's own full screen: the page is told its touch is over (a cancel) when a gesture begins, a finger on a control or a sheet is never a gesture, the neon glows are let go",
            act.contains("private fun takePageTouch()") && act.contains("ACTION_CANCEL, pageGestureX, pageGestureY, 0)") && act.contains("!player.controlAt(ev.x, ev.y)") && act.contains("Io.main.postDelayed(touchRelease, 350L)"))
        assertTrue("volume = the music stream, brightness = the window of the activity; both given back when the film ends",
            lv.contains("AudioManager.STREAM_MUSIC") && lv.contains("lp.screenBrightness = f.coerceIn(0.01f, 1f)") && lv.contains("BRIGHTNESS_OVERRIDE_NONE") && vg.contains("levels.restore()") &&
                np.contains("gestures.stop()") && ip.contains("gestures?.stop()") && act.contains("pageGestures?.stop()"))
        assertTrue("a setting switches them off (Settings > Video gestures, on by default, in the backup) and another brings the long press back inside the page (off by default, in the backup)",
            source("app/src/main/kotlin/app/kestrel/browser/data/Prefs.kt").contains("bool(\"video_gestures\", true)") && source("app/src/main/kotlin/app/kestrel/browser/ui/SettingsView.kt").contains("toggle(\"Video gestures\"") &&
                source("app/src/main/kotlin/app/kestrel/browser/data/BackupManager.kt").contains("Spec(\"video_gestures\", T.BOOL)") && np.contains("gesturesOn = prefs.videoGestures") &&
                source("app/src/main/kotlin/app/kestrel/browser/data/Prefs.kt").contains("bool(\"video_gestures_hold\", false)") && source("app/src/main/kotlin/app/kestrel/browser/ui/SettingsView.kt").contains("toggle(\"Gestures inside the page need a long press\"") &&
                source("app/src/main/kotlin/app/kestrel/browser/data/BackupManager.kt").contains("Spec(\"video_gestures_hold\", T.BOOL)"))
        assertTrue("what the gestures show: VLC's text (+0:25 (1:23:45) x0.3), a level bar with its icon and percentage, in the one controls view",
            source("geckoapp/src/main/kotlin/app/kestrel/browser/web/PlayerControlsView.kt").let { it.contains("fun showInfo(text: String?)") && it.contains("fun showLevel(kind: GestureMath.Level, fraction: Float)") && it.contains("drawSunIcon") })
    }

    // ANS60c (owner message 60: "put the video quality controls in the regular player size when it is not in full screen. Right now I can only select quality in full screen.")
    @Test fun ownerMessage60QualityInTheRegularPlayerSize() {
        val ip = source("geckoapp/src/main/kotlin/app/kestrel/browser/web/InlinePlayer.kt"); val host = source("geckoapp/src/main/kotlin/app/kestrel/browser/web/InlineHost.kt")
        val pc = source("geckoapp/src/main/kotlin/app/kestrel/browser/web/PlayerControlsView.kt"); val act = source("geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt")
        assertTrue("the player inside the page has the quality list: the same PlayerQuality rules, a button that shows when the stream offers more than one picture, the pick remembered apart from the full-screen player's",
            ip.contains("PlayerQuality(priv, { prefs.inlineMaxH }, { prefs.inlineMaxH = it }") && ip.contains("controls.showQuality = q.onTracks(p, tracks)") && ip.contains("override fun onQuality()") && ip.contains("fun pickQuality(row: QualitySheet.Row)") &&
                source("app/src/main/kotlin/app/kestrel/browser/data/Prefs.kt").contains("sp.getInt(\"inline_max_h\", 0)") && source("app/src/main/kotlin/app/kestrel/browser/data/BackupManager.kt").contains("Spec(\"inline_max_h\", T.INT, 0, 2160)"))
        assertTrue("the controls draw and hit-test the quality button inside the page too (left of the full-screen button), no longer only in full screen",
            pc.contains("if (showQuality) { drawDisc(c, quality, pressed == Hit.QUALITY)") && pc.contains("showQuality && inside(quality, dp(8f)) -> Hit.QUALITY") && pc.contains("if (inline) quality.offset(") && !pc.contains("showQuality && !inline"))
        assertTrue("the list is drawn over the page area above the film (the box is too small), Back closes it before the film, a film that ends closes it, a tap on it is no tap on the page",
            host.contains("val sheet = QualitySheet(a)") && host.contains("if (sheet.isOpen) { sheet.dismiss(); return true }") && host.contains("sheet.dismiss()                                                    // (a list of a film that is gone)") &&
                act.contains("content.addView(inline.sheet,") && act.contains("inline.sheet.isOpen) return false"))
    }

    @Test fun ownerMessage54IsActedOn() {
        val dir = "geckoapp/src/main/assets/kestrel-shields/"
        // the screen never turns by itself by default; the options box has an x
        val prefs = source("app/src/main/kotlin/app/kestrel/browser/data/Prefs.kt")
        assertTrue("follow the tablet is the default of the full-screen turn mode, under a new key", prefs.contains("sp.getInt(\"fs_turn2\", app.kestrel.core.media.FullscreenTurn.MODE_FOLLOW)"))
        assertTrue("the quality box has an x that closes it", source("geckoapp/src/main/kotlin/app/kestrel/browser/web/QualitySheet.kt").let { it.contains("\\u2715") && it.contains("setOnClickListener { dismiss() }") })
        // web videos play in Kestrel's own player: setting, flag, protocol
        assertTrue("a setting with its row, on (Kestrel's player) by default", prefs.contains("sp.getInt(\"web_in_kestrel\", app.kestrel.core.media.WebHandOver.ALWAYS)") && source("app/src/main/kotlin/app/kestrel/browser/ui/SettingsView.kt").contains("choice(\"Web videos play in\""))
        val bridge = source("geckoapp/src/main/kotlin/app/kestrel/browser/web/ShieldsBridge.kt")
        assertTrue("flag 2048 follows the setting and the press-to-play rule; the question is answered on the UI thread", bridge.contains("2048 else 0") && bridge.contains("early.optString(\"k\") == \"vh\"") && bridge.contains("Io.ui { val ok = try { handOver(early) }"))
        val gate = source(dir + "gate-main.js")
        assertTrue("the gate asks before a press starts a film: the play() of a press on the player, a play button over the picture, the engine's own controls, Kestrel's bar; no answer in 700 ms = the page plays", gate.contains("ASK_EVENT") && gate.contains("function askPlay(el, args)") && gate.contains("}, 700)") && gate.contains("function playLike(t, el)") && gate.contains("ask(el, 'kestrel'"))
        assertTrue("a yes keeps the element closed and interrupts the page's play() (AbortError); a late yes still pauses", gate.contains("'AbortError'") && gate.contains("if (!finishAsk(q, yes) && yes) {"))
        val content = source(dir + "content.js")
        assertTrue("the content script checks the question (address http(s), numbers, a few dozen per document) and relays it as vhand", content.contains("k: 'vhand'") && content.contains("asked >= 60") && content.contains("/^https?:\\/\\//i.test(q.s)"))
        assertTrue("the background page adds the page and the frame and answers {h: 0|1} (anything else is no)", source(dir + "background.js").let { it.contains("m.k !== 'vhand'") && it.contains("k: 'vh'") && it.contains("ho: told && (f & 2048) !== 0") })
        // the app: the decision is core's, the start is VideoFlow's, a failure goes back to the page
        val flow = source("geckoapp/src/main/kotlin/app/kestrel/browser/web/VideoFlow.kt")
        assertTrue("VideoFlow decides with the pure rules, never twice, never for a tab that is not in front", flow.contains("WebHandOver.decide(mode, why, el, known)") && flow.contains("knownIn(tab, frame)") && flow.contains("NativePlayerStats.active || now - NativePlayerStats.launchedAt < 3000L") && flow.contains("tab !== a.current"))
        assertTrue("a film that went full screen in the page moves over at its first report; a playlist that comes late within the late window (20 s since PERF6b) of a refused press too", flow.contains("fun handOverFullscreen(") && flow.contains("private fun lateHandOver(") && flow.contains("SystemClock.uptimeMillis() - r.at > WebHandOver.LATE_WINDOW_MS") && flow.contains("WebHandOver.keepForLate(el, why, mode)") && source("geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt").contains("player.onFirstReport = { t, d -> fullscreenTab?.let"))
        val np = source("geckoapp/src/main/kotlin/app/kestrel/browser/NativePlayerActivity.kt")
        assertTrue("Kestrel's player ends with RESULT_FAILED when it fails before its first picture, and the browser leaves that page to its own player for two minutes", np.contains("if (fromPage && firstPictureAt == 0L) { setResult(RESULT_FAILED)") && flow.contains("handOverOffUntil = SystemClock.uptimeMillis() + 120_000L") && source("geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt").contains("NativePlayerActivity.RESULT_FAILED) video.nativeFailed()"))
        assertTrue("Diagnostics has its line", source("geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt").contains("WebHandStats.line(prefs.webVideoMode)"))
        // the engine's own controls start a film with no tap event reaching the page (lab run 43826954106): the trusted play event of the element is the press; a film pressed again continues where the person stopped
        assertTrue("the gate treats the engine's own play event as the press (closed element with controls: open + ask; handed over before + a tap behind it: ask again; the page's own play() is the replacement's)", gate.contains("function nativePlay(el, ev)") && gate.contains("el.addEventListener('play', function (ev) { nativePlay(el, ev); }, true)") && gate.contains("r.viaPlay = dnow.call(Date)") && gate.contains("again = r.open && r.yesAt > 0"))
        assertTrue("a hand-over needs a tap of the person a few seconds before: a page's script can fake the gate's question, not a finger", flow.contains("a.lastPressAt != 0L && now - a.lastPressAt <= WebHandOver.pressWindowMs(why)") && flow.contains("if (!pressed) return decline(tab, \"no tap of the person just before\")") && source("geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt").let { it.contains("tapInPage(ev)) lastPressAt = SystemClock.uptimeMillis()") && it.contains("KEYCODE_MEDIA_PLAY_PAUSE -> lastPressAt = SystemClock.uptimeMillis()") })
        // the review of the hand-over code (2026-11-16): a faked question, a button that is no play button, a late yes, a bar that never asked, a press that is used up
        assertTrue("a question the page's script could have faked is relayed only while a person touched the document (user activation or our own trusted listeners)", content.contains("function touched()") && content.contains("navigator.userActivation") && content.contains("|| !touched()) return;"))
        assertTrue("only a play control asks first (a word play in its label, class or id, or a button that says Play): Mute, Share and Get started over the picture do not", gate.contains("function playWord(s)") && !gate.contains("if (n.nodeName === 'BUTTON' || (n.getAttribute && n.getAttribute('role') === 'button')) return true;"))
        assertTrue("Kestrel's own bar asks whenever the film is not playing; a late yes counts for the next press; after a yes the page's play() is interrupted until the person presses again; a held script source waits for the answer", gate.contains("if (hand && el.paused && dnow.call(Date) >= r2.noUntil) ask(el, 'kestrel'") && gate.contains("rl.yesAt = dnow.call(Date); rl.noUntil = 0;") && gate.contains("lastTap.t <= r.yesAt + 400") && gate.contains("if (!r.open && hand && r.hasSrc && fresh)"))
        assertTrue("the tap is used up by a launch, a failure frees the 3 s repeat guard and the failure window is tested first, a refused press belongs to its page, private tabs keep nothing", flow.contains("a.lastPressAt = 0L") && flow.indexOf("now < tab.gecko.handOverOffUntil") < flow.indexOf("NativePlayerStats.active || now - NativePlayerStats.launchedAt < 3000L") && flow.contains("NativePlayerStats.launchedAt = 0L") && flow.contains("r.page != tab.url.substringBefore('#')") && flow.contains("&& !tab.isPrivateTab) Refused(") && flow.contains("if (lastRefused?.tabId == tab.id) lastRefused = null") && np.contains("NativePlayerStats.launchedUrl = if (priv) \"\" else url"))
        // owner message 55 (Yahoo: the time ran, the picture stayed black; the other video resumed the black one): a master list is the film, never a rendition list; no picture = back to the page
        val coreHand = source("core/src/main/kotlin/app/kestrel/core/media/WebHandOver.kt")
        assertTrue("the film of a frame is a MASTER list (the newest film-length one); a bare list only when it is the only one and never a late one", coreHand.contains("internal fun filmOf(known: List<Known>, why: Why)") && coreHand.contains("val masters = hls.filter { it.master }") && coreHand.contains("maxWithOrNull(compareBy<Known>({ it.seenAt }") && coreHand.contains("hls.size == 1 && why != Why.LATE"))
        assertTrue("the app tells the rules which lists are masters (read as one, or named master before it is read) and when the page asked last", flow.contains("it.master || (!it.looked && WebHandOver.looksLikeMaster(it.url)), it.lastSeenAt") && flow.contains("c.master = true") && flow.contains("if (why != WebHandOver.Why.LATE) lastRefused"))
        assertTrue("a film that plays 7 s with no first picture goes back to the page", np.contains("now - playingSince > 7_000L") && np.contains("fail(\"no picture:"))
        assertTrue("a film pressed again continues where Kestrel's player stopped (RAM only, never for a private tab)", flow.contains("WebHandOver.resumeMs(d.startMs, d.url, lastFor(d.url)") && flow.contains("if (tab.isPrivateTab) d.startMs") && np.contains("if (priv) { lastUrl = \"\"; lastAlts = emptyList() } else { lastUrl = shownUrl"))
    }

    /** ANS61 (owner message 61: "it played an advertisement video and I couldn't get to the real video"): no advertisement goes to Kestrel's player, and a clip it played to its end is not handed over a second time. */
    @Test fun noAdvertisementIsHandedToKestrelsPlayerAndNoClipForEver() {
        val shields = "geckoapp/src/main/assets/kestrel-shields/"
        val gate = source(shields + "gate-main.js"); val content = source(shields + "content.js"); val bg = source(shields + "background.js")
        assertTrue("the gate tells the app when the page's player is in an ad state (class names only) and the question carries it as `a`", gate.contains("function adNow(el)") && gate.contains("'jw-flag-ads'") && gate.contains("'vjs-ad-playing'") && gate.contains("'ima-ad-container'") && gate.contains("a: adNow(el) ? 1 : 0"))
        assertTrue("content.js and background.js pass the bit on as 0 or 1 only", content.contains("a: q.a === 1 ? 1 : 0") && bg.contains("a: m.a === 1 ? 1 : 0"))
        val flow = source("geckoapp/src/main/kotlin/app/kestrel/browser/web/VideoFlow.kt")
        assertTrue("the app reads the bit into the element, asks the finder about the file, and breaks the loop with the clip Kestrel's player played to its end", flow.contains("m.optInt(\"a\") == 1)") && flow.contains("tab.media.find(d.url)?.decoy == true") && flow.contains("WebHandOver.playedThrough(d.url, lastFor(d.url)"))
        val core = source("core/src/main/kotlin/app/kestrel/core/media/WebHandOver.kt")
        assertTrue("the pure rule: an ad state or an ad address is never handed over (the long film of the frame is, when known), a short list under an ad state is the ad", core.contains("val adLike = el.ad || looksLikeAdAddress(direct.url)") && core.contains("adLike -> null") && core.contains("if (el.ad && !filmLong) null"))
    }

    // LAB5 (owner message 2026-11-17T06:42Z: "ultra fast, snappy, and lightweight"): what the emulator lab MEASURED stays (research/LAB5_*.md); a later session must not undo it by accident
    @Test fun lab5MeasuredPackagingProfileAndPrefsStay() {
        val gradle = source("geckoapp/build.gradle.kts")
        assertTrue("omni.ja is stored uncompressed unless -PomniStored=false (pack run: warm start -11 %, memory -28 MB), the native libraries stay extracted unless -PlibsInApk=true (no gain, +65 MB download)",
            gradle.contains("val omniStored = (findProperty(\"omniStored\") as String?) != \"false\"") && gradle.contains("if (omniStored) noCompress += \"ja\"") && gradle.contains("val libsInApk = (findProperty(\"libsInApk\") as String?) == \"true\""))
        val verify = source("tools/verify-apk.sh")
        assertTrue("the APK gate fails a deflated omni.ja and a missing or tiny baseline profile", verify.contains("assets/omni.ja is DEFLATED") && verify.contains("assets/dexopt/baseline.prof") && verify.contains("-ge 2500"))
        val prof = source("geckoapp/src/main/baseline-prof.txt")
        assertTrue("the baseline profile (from the lab's real ART profile) holds thousands of rules of this app, the engine's Java and the player", prof.lineSequence().count { it.isNotBlank() } > 8000 && prof.contains("Lapp/kestrel/browser/BrowserActivity;") && prof.contains("Lorg/mozilla/geckoview/GeckoSession;"))
        assertTrue("no comment lines in the rule file (profgen does not promise to accept them)", prof.lineSequence().none { it.startsWith("#") })
        val prefs = source("geckoapp/src/main/assets/gecko-prefs.txt")
        assertTrue("config v11 (v12 since BRV2): the captcha telemetry actor, the login and the form-history machinery are off (nothing is stored; autofill is off in the GeckoView)",
            prefs.contains("kestrel.config.version = 12") && prefs.contains("captchadetection.actor.enabled = false") && prefs.contains("signon.rememberSignons = false") && prefs.contains("browser.formfill.enable = false"))
        assertTrue("ST1 (owner 2026-12-02: Kestrel is over 1 GB): the HTTP disk cache follows the free space (the engine's smart size, capped at 512 MB on Android); a fixed capacity line pinned it at 500 MB on a tablet with 0.5-3 GB free",
            prefs.lineSequence().none { it.trim().startsWith("browser.cache.disk.capacity") || it.trim().startsWith("browser.cache.disk.smart_size.enabled") })
        val manifest = source("geckoapp/src/main/assets/kestrel-shields/manifest.json")
        assertTrue("the manifest has no duplicate exclude_matches key in one entry (the players.js entry had two: JSON kept the last and the script ran inside human-check frames)",
            Regex("\"exclude_matches\": \\[[^\\]]*\\],\\s*\"exclude_matches\"").find(manifest) == null)
        val bg = source("geckoapp/src/main/assets/kestrel-shields/background.js")
        assertEquals("the background script registers ONE runtime.onMessage listener (the browser clones every message once per registered listener)", 1, Regex("browser\\.runtime\\.onMessage\\.addListener\\(").findAll(bg).count())
        val storage = source("app/src/main/kotlin/app/kestrel/browser/diag/StorageInfo.kt")
        assertTrue("the cold-start cache purge does not walk cache2/entries (10-40k files)", storage.contains("d.name == \"entries\" && d.parentFile?.name == \"cache2\""))
    }

    /** PERF5b (owner 2026-11-22: "with the kestrel player running it there is no video quality selection at all"): a site that gives one list per quality (pornhub) gets a quality list in Kestrel's player, in both screens. */
    @Test fun perf5bKestrelsPlayerOffersTheOtherQualitiesOfTheSameFilm() {
        val flow = source("geckoapp/src/main/kotlin/app/kestrel/browser/web/VideoFlow.kt")
        assertTrue("the hand-over, the inline player and the sheet's play all pass the film's other lists", flow.contains("private fun siblingsOf(tab: Tab, url: String)") && flow.contains("a.inline.start(tab, d.url, headers, startMs, placed.first, placed.second, alts)") && flow.contains("fromPage = true, alts = alts)") && flow.contains("siblingsOf(tab, target.url)"))
        val pq = source("geckoapp/src/main/kotlin/app/kestrel/browser/web/PlayerQuality.kt")
        assertTrue("the quality button shows for several lists, the rows are Automatic + one per quality, a pick swaps the list", pq.contains("return distinct >= 2 || alts.size >= 2") && pq.contains("private fun altRows()") && pq.contains("switchTo?.invoke(a)") && pq.contains("SiblingQualities.startFor(alts, capH)"))
        assertTrue("the full-screen screen and the player inside the page start with the quality that fits the cap and swap the source at the same second", source("geckoapp/src/main/kotlin/app/kestrel/browser/NativePlayerActivity.kt").contains("quality.setAlts(alts, url)") && source("geckoapp/src/main/kotlin/app/kestrel/browser/web/InlinePlayer.kt").contains("q.setAlts(alts, url)") && source("geckoapp/src/main/kotlin/app/kestrel/browser/web/PlayerFactory.kt").contains("val newSource: (String) -> MediaSource"))
        assertTrue("the lines of the qualities are written only for a person's own tab (PlayerQuality.say is silent for a private tab)", source("geckoapp/src/main/kotlin/app/kestrel/browser/web/InlinePlayer.kt").contains("private fun say(event: String, text: String) { if (!priv) Health.log"))
    }

    /** PERF8 (owner 2026-11-22, after alpha92): the quality list reaches a player that started before the film's other lists were known, a declined press reads the playlists at once, a stuck circle of a paused video is calmed and reported, and the graphics prefs are logged. */
    @Test fun perf8LateQualityListCalmedCircleAndGraphicsPrefLine() {
        val flow = source("geckoapp/src/main/kotlin/app/kestrel/browser/web/VideoFlow.kt")
        assertTrue("the finder offers the film's lists to the player that is up, after every look, for this tab only", flow.contains("private fun offerSiblings(tab: Tab)") && flow.contains("offerSiblings(t)") && flow.contains("if (tab !== a.current) return") && flow.contains("full.offerAlts(l)") && flow.contains("a.inline.view.offerAlts(l)"))
        assertTrue("a declined press that waits for its film reads the playlists now, and a pass reads up to six", flow.contains("lookAsap(tab)") && flow.contains("streamsToLook(LOOKS_PER_PAGE)"))
        val pq = source("geckoapp/src/main/kotlin/app/kestrel/browser/web/PlayerQuality.kt")
        assertTrue("lists found late are taken in only when the one that plays is among them (the same film)", pq.contains("fun updateAlts(list: List<SiblingQualities.Alt>): Boolean") && pq.contains("list.none { it.url == currentUrl }"))
        assertTrue("both players have offerAlts and the full-screen screen keeps a weak reference to itself", source("geckoapp/src/main/kotlin/app/kestrel/browser/NativePlayerActivity.kt").contains("fun offerAlts(list: List<SiblingQualities.Alt>)") && source("geckoapp/src/main/kotlin/app/kestrel/browser/NativePlayerActivity.kt").contains("live = java.lang.ref.WeakReference(this)") && source("geckoapp/src/main/kotlin/app/kestrel/browser/web/InlinePlayer.kt").contains("fun offerAlts("))
        val manifest = source("geckoapp/src/main/assets/kestrel-shields/manifest.json")
        assertTrue("calm.js runs in every frame at document_idle with the same exclusions as the other page scripts", manifest.contains("\"calm.js\"") && manifest.substringAfter("\"calm.js\"").substringBefore("}").contains("\"document_idle\""))
        val calm = source("geckoapp/src/main/assets/kestrel-shields/calm.js")
        assertTrue("it only touches a PAUSED, never played video of 240x135 or more without controls, and only an infinite animation, and it is taken off when the video plays", calm.contains("!v.paused || v.ended || v.controls || v.currentTime > 1") && calm.contains("r.width < 240 || r.height < 135") && calm.contains("ct.iterations !== Infinity") && calm.contains("document.addEventListener('playing', function () { uncalm(); }, true)"))
        assertTrue("its report is ASCII, cut to 160, only with code 98, logged by the app for a person's own tab only", source("geckoapp/src/main/assets/kestrel-shields/background.js").contains("+m.c === 98 ? String(m.x || '').replace(") && source("geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt").contains("if (code == 98) { Health.log(\"video\", \"calm\"") && source("geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt").contains("if (tab.isPrivateTab || app.kestrel.core.livediag.SensitiveSites.isSensitive(host)) return@post"))
        assertTrue("the engine's graphics prefs are logged once after the start", source("geckoapp/src/main/kotlin/app/kestrel/browser/GeckoEngine.kt").contains("fun logDrawPrefs()") && source("geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt").contains("GeckoEngine.logDrawPrefs()"))
    }

    /** PERF9 (owner 2026-11-22: "I pressed play again and it did the loading animation for about 1 second then stopped and it never played"): a tap that hits no control of a held script player asks Kestrel's player first, and the calm mark is labelled as a play button. */
    @Test fun perf9ATapOnAHeldScriptPlayersPictureAsksFirstAndTheCalmMarkIsAPlayButton() {
        val gate = source("geckoapp/src/main/assets/kestrel-shields/gate-main.js")
        assertTrue("a tap on a held script player (a MediaSource or no source, not a loop, not on a control) asks the app first", gate.contains("else if (hand && !el.controls && el.paused && !el.loop && (rec(el).hasSrc || !(el.currentSrc || el.src)) && !interactive(target, el)) {") && gate.contains("function interactive(t, el)"))
        val calm = source("geckoapp/src/main/assets/kestrel-shields/calm.js")
        assertTrue("the mark says Play video and is a button, and what the page had is put back", calm.contains("t.setAttribute('aria-label', 'Play video'); t.setAttribute('role', 'button');") && calm.contains("if (c.label === null) c.el.removeAttribute('aria-label')"))
        assertTrue("the new gate test has its own file (handover.test.js is near the 60 s limit)", java.io.File("../web-tests/handover2.test.js").exists() || java.io.File("web-tests/handover2.test.js").exists())
    }

    /** PERF7c (owner 2026-11-22, screenshots of bands of text left undrawn on claude.ai and a cut loading circle) + GL2b (owner 2026-11-26: "undrawn cut off pictures and text"): the engine's partial-update shortcuts are ALWAYS written, the old Safe drawing switch is gone from Settings. */
    @Test fun perf7TheGraphicsShortcutsAreAlwaysOffAndTheSafeDrawingSwitchIsGone() {
        val gp = source("geckoapp/src/main/kotlin/app/kestrel/browser/GeckoPrefs.kt")
        for (name in listOf("line(\"gfx.webrender.scissored-cache-clears.enabled\", \"false\")", "line(\"gfx.webrender.batched-texture-uploads\", \"false\")", "line(\"gfx.webrender.max-partial-present-rects\", \"0\")", "line(\"gfx.webrender.allow-partial-present-buffer-age\", \"false\")", "line(\"gfx.webrender.pbo-uploads\", \"false\")"))
            assertTrue("drawLines writes $name", gp.contains(name))
        // HWA1d (Muse G1): the one exception is a name the owner's own Auto-tune run is testing (its value is then the only line of that name)
        assertTrue("only an Auto-tune name is left out", gp.contains("val opt = app.kestrel.browser.optimizer.OptimizerApply.parseEngine(p.optPrefs).keys") && gp.contains("fun line(name: String, value: String) { if (name !in opt) append("))
        assertTrue("the config file gets them", gp.contains("+ drawLines(app.kestrel.browser.data.Prefs.get(ctx))"))
        assertTrue("GL2b: whatever the old switch says (alpha108 ran with it OFF = the mode that cut text and pictures)", !gp.contains("if (p.labDraw)") && !gp.contains("p.labDraw"))
        assertTrue("the old key stays so a backup still restores", source("app/src/main/kotlin/app/kestrel/browser/data/BackupManager.kt").contains("Spec(\"lab_draw\", T.BOOL)"))
        assertTrue("the switch left Settings (one choice replaced it)", !source("app/src/main/kotlin/app/kestrel/browser/ui/SettingsView.kt").contains("toggle(\"Safe drawing\""))
        assertTrue("the pref check reads the names GeckoPrefs.kt writes", source("tools/check-gecko-prefs.sh").contains("GeckoPrefs.kt"))
    }

    /** LAB7 (owner: "If there is a way to make the install and updates take even longer, but the browser run faster, do it."): Android compiles an app at install only the methods its profile marks HOT. */
    @Test fun lab7WholeAppIsCompiledAtInstall() {
        val prof = source("geckoapp/src/main/baseline-prof.txt")
        val rule = "HL**;->**(**)**"
        assertEquals("the profile file ends with the ONE catch-all rule that marks every method hot (measured: 2553 of 14996 methods were hot without it; compile 2 s on the emulator, 13 MB of compiled code, no start-up regression)", rule, prof.lineSequence().filter { it.isNotBlank() }.last())
        assertEquals("exactly one copy of the rule", 1, prof.lineSequence().count { it == rule })
        assertTrue("the rule has no S flag and no P flag: the start-up and post-start-up flags of the lab's rules must keep ordering the compiled code (a method named by several rules gets the union)", !rule.startsWith("HS") && !rule.startsWith("HP"))
        assertTrue("the regeneration tool keeps the rule", source("tools/profile-to-baseline.py").contains("CATCH_ALL = '$rule'"))
        assertTrue("the lab's variant tool names the same rule", source("tools/emu/profvariant.py").contains("WILDCARD = \"$rule\""))
        val gate = source("tools/check-profile-coverage.sh")
        assertTrue("the release gate reads the profile R8 wrote and fails when the rule does not expand", gate.contains("minifyReleaseWithR8/baseline-prof.txt") && gate.contains("MIN_PCT") && gate.contains(rule))
        assertTrue("the release workflow runs that gate right after the release build", source(".github/workflows/android.yml").contains("bash tools/check-profile-coverage.sh"))
        assertTrue("Diagnostics says what Android compiled for this install (line `start oat`: the sizes of odex / vdex / art), so the owner can send proof from the tablet", source("geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt").contains("Health.log(\"start\", \"oat\", oatSizes())"))
    }
    /** CR1 (owner: "The app crashed when i went to youtube ... i'm just concerned that it crashed in the first place. Investigate."): Android 10 gives no exit reason, so how the last run ended is kept on disk. */
    @Test fun cr1TheLastRunNoteIsWiredIntoTheRealStartAndEnd() {
        assertTrue("the UI process starts the note before anything else can end it", source("geckoapp/src/main/kotlin/app/kestrel/browser/GeckoApp.kt").contains("diag.LastRun.begin(this)"))
        assertTrue("every Health line the note wants goes through the one filter", source("app/src/main/kotlin/app/kestrel/browser/diag/Health.kt").contains("if (LastRun.wants(layer, event)) LastRun.note(layer, event, line)"))
        assertTrue("an end on purpose is written before the process is killed", source("app/src/main/kotlin/app/kestrel/browser/ProcessLife.kt").contains("LastRun.markExit()"))
        assertTrue("Diagnostics carries the lines", source("app/src/main/kotlin/app/kestrel/browser/diag/Health.kt").contains("LastRun.reportLines(ctx)"))
        val lr = source("app/src/main/kotlin/app/kestrel/browser/diag/LastRun.kt")
        assertTrue("only notable events are kept: no touch, frame or scroll line", lr.contains("\"life\" -> true") && lr.contains("event == \"trim\"") && !lr.contains("\"touch\""))
        assertTrue("no timer of its own (the tablet's rules: no background work)", !lr.contains("Timer(") && !lr.contains("scheduleAtFixedRate") && !lr.contains("AlarmManager"))
        val pt = source("geckoapp/src/main/kotlin/app/kestrel/browser/web/TabDelegates.kt")
        assertTrue("page lines come from PageTimes, which is told whether the tab is private (and then keeps nothing)", pt.contains("PageTimes.start(tab, url, tab.isPrivateTab)"))
    }
    /** DM1 (owner: "the download manager pops up on browser restart or other times, the download manager shouldn't pop up by itself unless there is a new download"). */
    @Test fun dm1TheDownloadsPanelOnlyComesUpForANewDownloadOrARealTap() {
        val act = source("geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt")
        assertTrue("the open-Downloads flag of a notification is read through the one rule, never straight from the intent", !act.contains("getBooleanExtra(Notifier.EXTRA_OPEN_DOWNLOADS, false) == true") && act.contains("openDownloadsAsked(intent, savedInstanceState != null)") && act.contains("openDownloadsAsked(intent, false)"))
        assertTrue("the flag is taken out of the intent once read (it stays on the task and Android plays it again after a restart)", act.contains("i.removeExtra(Notifier.EXTRA_OPEN_DOWNLOADS)") && act.contains("FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY"))
        val pop = source("app/src/main/kotlin/app/kestrel/browser/ui/DownloadPopup.kt")
        assertTrue("the small window waits until the last run's rows are read before it decides what is old news", pop.contains("if (!DownloadController.restored) return") && pop.contains("if (!tracker.began) tracker.begin("))
        assertTrue("its memory is the process's, not the window's", pop.contains("DownloadController.mini") && !pop.contains("MiniTracker()"))
        val ctl = source("app/src/main/kotlin/app/kestrel/browser/download/DownloadController.kt")
        assertTrue("restored turns true after the interrupted downloads were carried on", ctl.indexOf("e.resumeInterrupted()") in 0 until ctl.indexOf("restored = true"))
        assertTrue("only the person's Resume / Retry / Restart can bring an old row into the window", ctl.contains("fun resume(ctx: Context, id: Long) { mini.requested(id)") && ctl.contains("fun restart(ctx: Context, id: Long) { mini.requested(id)"))
    }
    /** CF2-F1/F2/F3 (AI Hub audit 0.1.1): the Downloads list does not wait behind a link or after the app was left; closed tabs leave the page-time maps; the private stream wipe is off the UI thread. */
    @Test fun cf2TheDownloadsListClosesOnALinkAndOnLeavingAndStaleTabsAreForgotten() {
        val act = source("geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt")
        val ni = act.substring(act.indexOf("override fun onNewIntent"), act.indexOf("private fun labIntent").takeIf { it > 0 } ?: act.length)
        assertTrue("a link intent closes the open panels before it opens", ni.indexOf("dismissOverlays()") in 0 until ni.indexOf("openInNewTabOrCurrent"))
        assertTrue("the notification rule is untouched", ni.contains("if (openDownloadsAsked(intent, false)) showDownloads()"))
        val stop = act.indexOf("ProcessLife.uiVisible = false; DownloadController.uiVisibilityChanged()")
        assertTrue("onStop closes the list after the popup was told the screen is gone, unless a file was just opened or shared", stop > 0 && act.indexOf("if (downloadsKeepOnce) downloadsKeepOnce = false else closeDownloads()", stop) in stop..(stop + 400))
        assertTrue("the keep flag is set only where a file goes to another app, and cleared on resume", act.split("downloadsKeepOnce = true").size == 3 && act.contains("downloadsKeepOnce = false      // CF2-F1"))
        assertTrue("a closed tab and a destroyed screen forget the tab's page-time entries", act.split("PageTimes.forget(").size == 3)
        val pt = source("app/src/main/kotlin/app/kestrel/browser/diag/PageTimes.kt")
        assertTrue("forget clears the three maps and the loop watch", pt.contains("fun forget(key: Any) { open.remove(key); late.remove(key); since.remove(key); loop.forget(key) }"))
        val ctl = source("app/src/main/kotlin/app/kestrel/browser/download/DownloadController.kt")
        assertTrue("the private stream wipe runs first on the downloads thread, not at construction", !ctl.contains("it.wipePrivate()") && ctl.indexOf("store.wipePrivate()") in ctl.indexOf("control.execute {")..(ctl.indexOf("control.execute {") + 80))
    }
    /** QL1 (owner: "When i put YouTube video in full screen, it doesn't let me choose the video quality. I want to be able to choose the video quality on as many sites and videos as possible"). */
    @Test fun ql1TheFullScreenQualityButtonComesFromThePagesOwnPlayerToo() {
        val man = source("geckoapp/src/main/assets/kestrel-shields/manifest.json")
        assertTrue("the page-world hook runs at document start in the MAIN world next to the codec policy, the adapters before player.js", man.contains("\"codec-main.js\",\n        \"quality-main.js\"") && man.contains("\"turn.js\",\n        \"quality.js\",\n        \"player.js\""))
        val pj = source("geckoapp/src/main/assets/kestrel-shields/player.js")
        assertTrue("the report carries the list, the pick and the family; the app's command ql reaches the adapter", pj.contains("m.q = qi.q") && pj.contains("m.qc = qi.c") && pj.contains("case 'ql':") && pj.contains("s.qa.set(c.q)"))
        val q = source("geckoapp/src/main/assets/kestrel-shields/quality.js")
        assertTrue("the families the owner's sites need: YouTube first, then the player libraries and <source> lists", listOf("ytAdapter", "jwAdapter", "vjsAdapter", "hlsAdapter", "dashAdapter", "shakaAdapter", "srcAdapter").all { q.contains(it) } && q.indexOf("ytAdapter, jwAdapter") > 0)
        assertTrue("the page's text is cut short before it leaves the page", q.contains("MAXLABEL = 22") && q.contains("MAXID = 24"))
        val pc = source("geckoapp/src/main/kotlin/app/kestrel/browser/web/PlayerController.kt")
        assertTrue("the list is cleaned by the core rules and a pick can only name a row of the held list", pc.contains("PageLevels.clean(raw)") && pc.contains("PageLevels.valid(id, pageLevels)"))
        val act = source("geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt")
        assertTrue("the Quality button shows for the page's own list as well as for a known playlist, and the page's list is opened first", act.contains("player.hasPageLevels() || fullscreenTab?.let { video.pageFilm(it) } != null") && act.contains("if (player.hasPageLevels()) { openPageLevels(); return }"))
    }
    /** FD1 (owner: "make the download manager float and be resizeable and moved around the screen just like the keyboard"). */
    @Test fun fd1TheDownloadWindowFloatsAndIsRememberedLikeTheKeyboardPanel() {
        val pop = source("app/src/main/kotlin/app/kestrel/browser/ui/DownloadPopup.kt")
        assertTrue("the window is moved by the finger, picked up by a long press and resized from a corner through the shared geometry rules", pop.contains("FloatBox.moved(") && pop.contains("FloatBox.resizedFromBottomLeft(") && pop.contains("PICK_MS") && pop.contains("fun resetGeometry()"))
        assertTrue("where it was left is kept in the preferences and read back", source("geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt").contains("prefs.dlGeom") && source("app/src/main/kotlin/app/kestrel/browser/data/Prefs.kt").contains("\"dl_geom\""))
        assertTrue("Settings can put it back", source("app/src/main/kotlin/app/kestrel/browser/ui/SettingsView.kt").contains("Reset the downloads window"))
        assertTrue("the frame it floats in lets every touch through where the window is not", pop.contains("val view = FrameLayout(ctx)") && !pop.contains("view.isClickable"))
    }
    @Test fun ownerBackButtonRequestIsActedOn() {
        // BK10 (owner 2026-11-21: "The back button needs to be improved. Sometimes ... it takes a long time to load while it is stuck on a picture of the page ... Caching sites for instant reloading may be the answer")
        val bg = source("geckoapp/src/main/assets/kestrel-shields/background.js")
        assertTrue("the extension relaxes no-store for main pages only, in blocking mode, and only when the app says so", bg.contains("types: ['main_frame']") && bg.contains("if (!bkMode || d.method !== 'GET'") && bg.contains("bkMode = parts[6] === '1'"))
        assertTrue("never in a private tab, never with a name or password in the address, never where no-store is a safety rule", bg.contains("if (d.incognito) return {}") && bg.contains("u.username || u.password || bkSensitive(u)"))
        val bridge = source("geckoapp/src/main/kotlin/app/kestrel/browser/web/ShieldsBridge.kt")
        assertTrue("the page answer carries the switch as its seventh field", bridge.contains("""pictureCap() + ":" + InstantBack.mode(prefs().instantBack)"""))
        assertTrue("SPD2: and what the engine of this process was started with (not the switch, which counts after a restart) as its eighth", bridge.contains("""InstantBack.mode(prefs().instantBack) + ":" + (if (app.kestrel.browser.GeckoPrefs.jsCacheRunning) 1 else 0)"""))
        val prefs = source("app/src/main/kotlin/app/kestrel/browser/data/Prefs.kt")
        assertTrue("on by default, as the owner asked for caching", prefs.contains("""bool("instant_back", true)"""))
        assertTrue("the owner can turn it off", source("app/src/main/kotlin/app/kestrel/browser/ui/SettingsView.kt").contains("toggle(\"Instant Back\""))
        assertTrue("eight pictures of the pages left, not four", source("app/src/main/kotlin/app/kestrel/browser/ui/BackPictures.kt").contains("const val MAX = 8"))
        val act = source("geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt")
        assertTrue("PERF13: a Back picture that waits shows a thin loading line after 0.6 s and NO note box (owner: it pauses with a box that says loading), and the line goes with the picture", act.contains("postDelayed(backWaitLine, 600L)") && act.contains("removeCallbacks(backWaitLine)") && !act.contains("Still loading") && !act.contains("backWaitNote"))
    }

    /** PERF10 (owner 2026-11-22, after alpha94: "still chopping off paint ... I can't attach photos to claude.ai ... all files permission ... does not show as an option"). */
    @Test fun perf10PaintSwitchPermissionRowAndThePageSideAttachProbe() {
        val prefs = source("app/src/main/kotlin/app/kestrel/browser/data/Prefs.kt")
        assertTrue("Software drawing is a switch that defaults to OFF", prefs.contains("var labSoft: Boolean get() = bool(\"lab_soft\", false)"))
        val gp = source("geckoapp/src/main/kotlin/app/kestrel/browser/GeckoPrefs.kt")
        assertTrue("it writes the engine's CPU-drawing pref only when switched on and no hardware trial runs (PERF25)", gp.contains("if (app.kestrel.core.gfx.DrawTrial.softwareDrawing(p.labSoft, p.drawTrial)) append(\"  gfx.webrender.software: true\\n\")"))
        assertTrue("it is in Settings (GL2b: as the first answer of the one drawing choice) and in a backup", source("app/src/main/kotlin/app/kestrel/browser/ui/SettingsView.kt").contains("choice(\"How pages are drawn\"") && source("app/src/main/kotlin/app/kestrel/browser/data/BackupManager.kt").contains("Spec(\"lab_soft\", T.BOOL)"))
        val man = source("geckoapp/src/main/AndroidManifest.xml")
        assertTrue("PERF14: no storage permission is declared any more: the picked file is COPIED into the app's own cache, so the engine never needs a raw path into shared storage (research/ATTACH_ROOT_CAUSE.md)", !man.contains("READ_EXTERNAL_STORAGE") && !man.contains("READ_MEDIA") && !man.contains("MANAGE_EXTERNAL_STORAGE"))
        val pt = source("geckoapp/src/main/assets/kestrel-shields/pagetime.js")
        assertTrue("the attach probe runs from the top page script, changes of a file input that has files only, at most 4 per page and 3 files", pt.contains("t.type).toLowerCase() !== 'file'") && pt.contains("FCN >= 4") && pt.contains("Math.min(fl.length, 3)") && pt.contains("k: 'fc'"))
        assertTrue("it never sends a name or a path", !pt.contains("f.name") && !pt.contains("webkitRelativePath") && !pt.contains("getAsFile"))
        val bg = source("geckoapp/src/main/assets/kestrel-shields/background.js")
        assertTrue("the background page checks it and only the top frame of a tab may send it", bg.contains("if (m.k === 'fc')") && bg.contains("sender.frameId !== 0") && bg.contains("fcMg[fcE.mg] === 1"))
        val act = source("geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt")
        assertTrue("the app logs it for a normal tab only and never while a private tab exists", act.contains("private fun onFileCheck(") && act.contains("if (page.isEmpty() || pageIsPrivate(page) || PrivateGuard.active()) return\n        val arr = m.optJSONArray(\"a\")") && act.contains("Health.log(\"filepick\", \"page-got\""))
        assertTrue("the bridge routes it", source("geckoapp/src/main/kotlin/app/kestrel/browser/web/ShieldsBridge.kt").contains("\"fc\" -> { fileCheck(m); \"\" }"))
    }

    /** PERF14 (owner 2026-11-23: "Photos still won't attach to claude website"): the engine opens the RAW PATH of a picked content address; Android 10 and later refuse it without the storage permission. The app copies the file into its own cache and gives the engine the copy. */
    @Test fun perf14APickedFileIsCopiedIntoTheAppsOwnCacheBeforeTheEngineGetsIt() {
        val act = source("geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt")
        assertTrue("the result handler copies each picked content address and answers with the copies", act.contains("for (u in given.take(MAX_PICKS)) copyPick(appCtx, u, priv)?.let { copies.add(it) }") && act.contains("Io.main.post { cb.invoke(copies) }") && act.contains("Uri.fromFile(file)"))
        assertTrue("the copy goes through the core store with the grant of the picker (openInputStream of the content address)", act.contains("cr.openInputStream(u)?.use { app.kestrel.core.prompt.PickStore.copy(root, id, it, name, cr.getType(u)) }"))
        assertTrue("only content addresses are ever copied (a rogue picker cannot name a file of the app)", act.contains("val given = uris.filter { it.scheme == \"content\" }.distinct()"))
        assertTrue("private picks live apart and go with the last private tab; every copy goes at the start of the process; old ones after 6 hours", act.contains("\"picks-private\" else \"picks\"") && act.contains("PickStore.wipe(picksRoot(c, true))") && act.contains("if (!picksWiped)") && act.contains("6L * 3_600_000L"))
        assertTrue("nothing about a file name or a private tab goes into a log line", !Regex("Health\\.log\\(\"filepick\", \"copied\"[^\\n]*(name|display)").containsMatchIn(act))
        assertTrue("the engine is given file:// answers by TabDelegates unchanged", source("geckoapp/src/main/kotlin/app/kestrel/browser/web/TabDelegates.kt").contains("r.complete(prompt.confirm(a, uris.toTypedArray()))"))
    }

    /** PERF14 (owner 2026-11-23: "Back still takes a long time ... I was already on the page and it was already loaded"): the engine keeps a page for Back only when it has finished loading, so a plain link tap stops the unfinished loads of the page being left. */
    @Test fun perf14ALinkTapStopsTheUnfinishedLoadsOfThePageBeingLeftSoTheEngineCanKeepIt() {
        val c = source("geckoapp/src/main/assets/kestrel-shields/content.js")
        assertTrue("it runs in the bubble phase after the page's own handlers and only for a real person's plain tap", c.contains("window.addEventListener('click', function (e) {") && c.contains("e.isTrusted !== true || e.defaultPrevented || e.button !== 0 || e.ctrlKey || e.metaKey || e.shiftKey || e.altKey"))
        assertTrue("only for an ordinary link to another web page, never while media plays, once per page, and only with Instant Back on", c.contains("if (!stopOnLeave || didStop") && c.contains("a.hasAttribute('download')") && c.contains("u.protocol !== 'http:' && u.protocol !== 'https:'") && c.contains("document.querySelectorAll('video, audio')") && c.contains("window.stop();"))
        assertTrue("the answer comes from the background page's Instant Back mode", source("geckoapp/src/main/assets/kestrel-shields/background.js").contains("m.k !== 'bkm'") && source("geckoapp/src/main/assets/kestrel-shields/background.js").contains("return Promise.resolve(bkMode);"))
        assertTrue("the leaving page reports whether it was stopped, and the Back line says +stop", c.contains("st: didStop ? 1 : (helped ? 2 : 0)") && source("core/src/main/kotlin/app/kestrel/core/session/BackLab.kt").contains("(if (stopped) \"+stop\" else if (helped) \"+helper\" else \"\")"))
        assertTrue("it is explained in Settings > Instant Back", source("app/src/main/kotlin/app/kestrel/browser/ui/SettingsView.kt").contains("stops downloading what it had not finished"))
        assertTrue("the leave-stop web tests have their own file", java.io.File("../web-tests/leavestop.test.js").exists() || java.io.File("web-tests/leavestop.test.js").exists())
    }

    /**
     * NAV1 (owner 2026-12-01: "If i click a link or press back or do anything that is meant to load a different page, immediately stop loading the current page and go to the next page as quick as possible"):
     * every load the APP starts stops the page that is still loading first, in the order stop then load; the page's own taps (links, forms) are stopped by content.js; the app NEVER calls stop from the engine's
     * "may I load this" answer (a stop there would cancel the next page too).
     */
    @Test fun nav1TheAppStopsTheLoadingPageBeforeItAsksForAnotherOne() {
        val act = source("geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt")
        val load = act.substring(act.indexOf("private fun loadUrl(tab: Tab"), act.indexOf("private fun retry(tab: Tab)"))
        assertTrue("the address load reads the loading state BEFORE it marks the tab as loading, and stops before it loads", load.indexOf("LeaveRule.stopBeforeAddress(tab.session != null, tab.loading)") in 0 until load.indexOf("tab.loading = true") &&
            load.indexOf("if (stopOld) stopLeaving(tab, \"address\")") in 0 until load.indexOf("s.loadUri(url)"))
        val step = act.substring(act.indexOf("private fun historyStep(t: Tab, delta: Int)"), act.indexOf("internal fun navStopAnswered"))
        assertTrue("Back and Forward stop first (never inside a quick series: core LeaveRule), then step", step.contains("LeaveRule.stopBeforeHistoryStep(") && step.indexOf("stopLeaving(t,") in 0 until step.indexOf("t.session?.goBack()") && step.contains("t.session?.goForward()"))
        assertTrue("the https swap stops first too", act.contains("Io.main.post { if (stopOld) stopLeaving(tab, \"swap\"); tab.session?.loadUri(url) }"))
        assertTrue("the stop is the engine's own, counted by reason and noted once; a private tab leaves nothing", act.contains("try { s.stop() } catch (e: Exception) { return }") && act.contains("if (!t.isPrivateTab) { Health.count(\"nav.stop.\$why\"); Health.log(\"nav\", \"stop-before\", \"why=\$why\") }"))
        assertTrue("the leave picture is taken after the answer to the engine, not before it", act.contains("Io.main.post { captureThumb(tab, forBack = true) }"))
        val td = source("geckoapp/src/main/kotlin/app/kestrel/browser/web/TabDelegates.kt")
        assertTrue("the engine's answer to OUR stop does not run the end-of-page work, and a watchdog ends 'loading' if no page starts", td.contains("if (app.kestrel.core.session.LeaveRule.isAnswerToOurStop(success, android.os.SystemClock.uptimeMillis() - tab.gecko.navStopAt) && !(tab.gecko.leftHome != null && tab.gecko.pageStartedAt > tab.gecko.navStopAt)) {") && td.contains("else a.navStopAnswered(tab)") && act.contains("t.gecko.pageStartedAt < stamp && t.loading"))
        assertTrue("NEVER a stop from the engine's load request (it would cancel the next page as well)", !td.contains("stopLeaving(") && !Regex("""session\.stop\(\)""").containsMatchIn(td))
        assertTrue("how long the next page took to start is measured (a number, no address, no private tab)", td.contains("Health.log(\"nav\", \"ask-to-start\"") && td.contains("if (asked != 0L && !tab.isPrivateTab)"))
        val c = source("geckoapp/src/main/assets/kestrel-shields/content.js")
        assertTrue("the page's own stop is ON until the app says otherwise and a form the person sends stops too", c.contains("var stopOnLeave = true, didStop = false;") && c.contains("window.addEventListener('submit', function (e) {") && c.contains("e.isTrusted !== true || e.defaultPrevented"))
        assertTrue("the web tests for it exist", java.io.File("../web-tests/leavestop.test.js").readText().contains("NAV1: a form the person sends stops") || java.io.File("web-tests/leavestop.test.js").readText().contains("NAV1: a form the person sends stops"))
    }

    /**
     * LV1 (owner 2026-12-25 23:41Z / 23:46Z / 23:48Z): "When I go to the home page, then go to a new page from the home page, it begins to load the last page I went to before the home page ... It should immediately load the new page";
     * "Any time I press back, go to a new page or the home page, or exit kestrel, it should immediately stop loading the prior page. No cpu or internet"; "If I only switch apps, continue loading pages in the background".
     */
    @Test fun lv1ThePageBehindHomeRestsAndAPageOpenedFromHomeIsCovered() {
        val act = source("geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt")
        assertTrue("Home: the page behind it is put to rest at once", body(act, "override fun onHome() {").contains("restBehindHome(t)"))
        val rest = body(act, "private fun restBehindHome(t: Tab) {")
        assertTrue("what it still loads is stopped BEFORE it rests (an inactive page goes on loading), and its process keeps its rank", rest.indexOf("stopBehindHome(t)") in 0 until rest.indexOf("s.setActive(false)") && rest.indexOf("PRIORITY_HIGH") in 0 until rest.indexOf("s.setActive(false)"))
        assertTrue("a page that hands a running download over goes on", rest.contains("if (feedsDownload(t))"))
        assertTrue("coming back to the app, or to a tab that was left on Home, does not wake the page behind Home", body(act, "override fun onResume() {").contains("if (t != null && homeShown(t)) restBehindHome(t) else t?.session?.setActive(true)") && body(act, "private fun show(tab: Tab) {").contains("if (homeShown(tab)) restBehindHome(tab) else tab.session?.setActive(true)"))
        val load = act.substring(act.indexOf("private fun loadUrl(tab: Tab"), act.indexOf("private fun retry(tab: Tab)"))
        assertTrue("the cover is up before Home goes away", load.indexOf("coverForNewPage(tab, left)") in 0 until load.indexOf("attachContent(tab)"))
        assertTrue("the page behind Home goes on resting until the next one is here; the engine keeps it for Back because the Back helper releases its timers inside the engine's own load step (without the helper it is woken right AFTER the address is asked for)",
            load.indexOf("s.loadUri(url)") in 0 until load.indexOf("== 2) wakeWhenLanded(tab) else wakeFromHome(tab)") &&
                source("geckoapp/src/main/assets/kestrel-back/child2.sys.mjs").let { it.indexOf("if (event.type === 'beforeunload') this.wake();") in 0 until it.indexOf("!this.parsed") && it.contains("utils.resumeTimeouts()") && it.contains("'KestrelBack:Rest'") })
        assertTrue("... and then the tab becomes active: by the helper when the engine changes the pages (not with the answer: the old page would run again before the engine has decided to keep it), and by the app when it has landed, failed or never comes", act.contains("internal fun pageLanded(t: Tab) {\n        val g = t.gecko\n        wakeNow(t, landed = true)") && body(act, "private fun newPageShown(t: Tab, why: String) {").contains("wakeNow(t)") &&
            rest.contains("if (g.wakeAtLanding) { g.wakeAtLanding = false; putToRest(s) } else s.setActive(false)") && source("geckoapp/src/main/assets/kestrel-back/parent2.sys.mjs").let { it.contains("view.docShellIsActive = true") && it.contains("view.addEventListener('DidChangeBrowserRemoteness', now)") })
        assertTrue("the engine is asked for the new page before the cover and the views are touched", load.indexOf("if (ready) askEngine()") in 0 until load.indexOf("coverForNewPage(tab, left)"))
        assertTrue("every page the app stops in the middle is remembered and made whole when it comes back", load.contains("if (stopOld) noteStopped(tab)") && body(act, "private fun stopBehindHome(t: Tab) {").contains("noteStopped(t)") && act.contains("c.gecko.stoppedPages.remove(key) || c.gecko.wholeKey == key"))
        assertTrue("the engine's view wakes and rests the page by itself when its surface comes and goes: the app says again what it wants", act.contains("geckoView.surfaceListener = { there -> pageSurface(there) }") && body(act, "private fun pageSurface(there: Boolean) {").let { it.contains("if (homeShown(t)) restBehindHome(t)") && it.contains("restWhenLeft()") })
        assertTrue("Kestrel closed completely: every page is stopped before it is closed, and already with onPause", body(act, "override fun onPause() {").contains("if (isFinishing) stopAllLoads()") && body(act, "override fun onDestroy() {").let { it.indexOf("stopAllLoads()") in 0 until it.indexOf("t.session?.close()") } && body(act, "private fun stopAllLoads() {").contains("t.session?.stop()"))
        assertTrue("... a page that finishes loading while another app is in front is kept awake", body(act, "private fun restWhenLeft() {").contains("s.setActive(true)"))
        assertTrue("a refresh of the page behind Home does not take the place of the page the person asked for", source("geckoapp/src/main/kotlin/app/kestrel/browser/web/TabDelegates.kt").contains("a.pushedIn(tab, request.uri, request.triggerUri, request.isDirectNavigation, request.isRedirect)) return GeckoResult.fromValue(deny)"))
        assertTrue("the 'bringing it back' picture never comes up under the Home screen", act.contains("else if (url.startsWith(\"http\") && !homeShown(tab)) showRestoring(tab, crashed)"))
        val back = body(act, "private fun handleBack(): Boolean {")
        assertTrue("Back from Home shows the page again, and Back while the page opened from Home is on its way is back to Home", back.contains("if (t.showHome && !t.isNewTab) { showPageAgain(t); return true }") && back.contains("backToHome(t, it); return true"))
        assertTrue("leaving the app: a loading page finishes first, never one that plays, never the page behind Home", body(act, "private fun restWhenLeft() {").let { it.contains("AwayRule.stayAwake(t.loading") && it.contains("g.videoPlaying") && it.contains("!homeShown(t)") && it.contains("NativePlayerActivity.live?.get() == null") })
        assertTrue("... and it is looked at no more when the app is back or gone", body(act, "override fun onStart() {").contains("removeCallbacks(awayLook)") && body(act, "override fun onDestroy() {").contains("removeCallbacks(awayLook)"))
        assertTrue("the answer to a form is named by the background page (only when it is not a plain GET) and is never logged", source("geckoapp/src/main/assets/kestrel-shields/background.js").contains("if (d.method && d.method !== 'GET') send({ k: 'form'") && !Regex("Health\\.log\\([^\n]*formSentTo").containsMatchIn(act))
    }

    /** PERF12 (owner 2026-11-23: "Look at the latest diagnostics and see if anything can be improved"): cut-short loads, loops, the quieter journal, the attach beacon, the extension version. */
    @Test fun perf12TheDiagnosticsSayWhatReallyHappened() {
        val td = source("geckoapp/src/main/kotlin/app/kestrel/browser/web/TabDelegates.kt")
        assertTrue("a load that ends without success and without an engine load error is cut short, not failed", td.contains("val cut = !success && tab.error == null && tab.gecko.loadErrorAt < tab.gecko.pageStartedAt") && td.contains("tab.gecko.loadErrorAt = android.os.SystemClock.uptimeMillis()"))
        assertTrue("the live diagnostics do not count `cut=1` as a failure", source("core/src/main/kotlin/app/kestrel/core/livediag/DiagStats.kt").contains("m.groupValues[5] != \"1\""))
        assertTrue("the old consumers still see ok=false", source("app/src/main/kotlin/app/kestrel/browser/diag/PageTimes.kt").contains("ok=\$ok\" + (if (!ok && cut) \" cut=1\" else \"\")"))
        assertTrue("a loop of one site in one tab is named (normal tabs only: PageTimes.start returns before it for a private tab)", source("app/src/main/kotlin/app/kestrel/browser/diag/PageTimes.kt").contains("loop.hit(key, host, l.startedAt, restedMs = ") && source("app/src/main/kotlin/app/kestrel/browser/diag/PageTimes.kt").indexOf("if (priv) { open.remove(key); since.remove(key); return }") in 1 until source("app/src/main/kotlin/app/kestrel/browser/diag/PageTimes.kt").indexOf("loop.hit(key"))
        assertTrue("the extension version the engine runs is logged against the one wanted", source("geckoapp/src/main/kotlin/app/kestrel/browser/web/ShieldsBridge.kt").contains("\"ext-version\", \"installed=\${ext.metaData.version} wanted=1.0.\${bridge.salt}\""))
        assertTrue("the attach beacon is sent before the test and logged as page-seen", source("geckoapp/src/main/assets/kestrel-shields/pagetime.js").contains("{ k: 'fc', n: fl.length, a: [] }") && source("geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt").contains("Health.log(\"filepick\", \"page-seen\""))
    }

    /** PERF16 (owner 2026-11-23: "Focus future diagnostics on speed of app, page loading speed, video playback, page compatibility, and privacy and security"): security decisions are told in `sec` lines, for normal tabs only. */
    @Test fun perf16SecurityDecisionsAreToldInSecLinesForNormalTabsOnly() {
        val act = source("geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt")
        assertTrue("one helper, nothing for a private tab", act.contains("internal fun sec(tab: Tab?, event: String, detail: String) { if (tab != null && !tab.isPrivateTab) Health.log(\"sec\", event, detail) }"))
        assertTrue("pop-ups, https fallbacks", act.contains("sec(tab, \"popup-blocked\"") && act.contains("sec(tab, \"https-unavailable\""))
        val td = source("geckoapp/src/main/kotlin/app/kestrel/browser/web/TabDelegates.kt")
        assertTrue("https upgrades, certificate errors, permission questions (not the autoplay ones)", td.contains("a.sec(tab, \"https-upgraded\"") && td.contains("a.sec(tab, \"cert-error\"") && td.contains("a.sec(tab, \"perm-asked\"") && td.contains("perm.permission != PermissionDelegate.PERMISSION_AUTOPLAY_INAUDIBLE"))
        assertTrue("the sec layer reaches the live diagnostics and is never thinned", source("core/src/main/kotlin/app/kestrel/core/livediag/DiagScrub.kt").contains("\"win\", \"sec\",") && source("core/src/main/kotlin/app/kestrel/core/livediag/DiagJournal.kt").contains("|^sec |"))
        assertTrue("the digest starts with the focus report", source("tools/diag_digest.py").contains("def focus_report(batches):") && source("tools/diag_digest.py").contains("    focus_report(batches)\n"))
    }

    /** PERF17 (owner 2026-11-24: "Do the lazy restore fix if it is logical and what major browsers do. ... Animations on websites are laggy ... Cloudflare tests for anti bots are extremely slow"). */
    @Test fun perf17LazyStartAfterALongBreakAndTheMeasuresForAnimationsAndBotChecks() {
        val act = source("geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt")
        assertTrue("the time the app was left is stamped when it pauses (a time only)", act.contains("prefs.lastLeftAt = System.currentTimeMillis()"))
        val restore = body(act, "    private fun restore(session: Session?, saved: Bundle?,")
        assertTrue("restore asks the rule with: the switch, the break, the address, started-by-link, fresh start, left-on-Home", restore.contains("LazyStart.applies(prefs.lazyStart, away, sel.url, launch != null, saved == null, sel.showHome)"))
        assertTrue("a waiting tab uses the Home path (AQ1): no engine session, nothing loads", restore.contains("sel.showHome = true; sel.lazyStart = true"))
        assertTrue("the start-up cover is skipped for it", act.contains("LazyStart.applies(prefs.lazyStart, LazyStart.awayMs(prefs.lastLeftAt, System.currentTimeMillis()), sel.url, false, freshStart, sel.homeOverPage)") && act.contains("\"early-cover-skipped\", \"lazy start\""))
        assertTrue("the Continue line is bound from the UI refresh and the flag is cleared once the page shows", act.contains("home.bindContinue(if (t != null && t.lazyStart && t.showHome) LazyStart.label(t.title, t.url) else null)") && act.contains("if (t != null && t.lazyStart && !t.showHome) t.lazyStart = false"))
        assertTrue("the tap loads the page like Back from Home does", body(act, "    internal fun continueLazy() {").contains("t.lazyStart = false; t.showHome = false") && act.contains("home.onContinue = { continueLazy() }"))
        assertTrue("Settings can turn it off", source("app/src/main/kotlin/app/kestrel/browser/ui/SettingsView.kt").contains("prefs.lazyStart) { prefs.lazyStart = it }"))
        assertTrue("on by default", source("app/src/main/kotlin/app/kestrel/browser/data/Prefs.kt").contains("var lazyStart: Boolean get() = bool(\"lazy_start\", true)"))
        val pt = source("geckoapp/src/main/assets/kestrel-shields/pagetime.js")
        assertTrue("the frame window is one 2.5 s sample after the load and skipped for a hidden page", pt.contains("document.hidden) return;") && pt.contains(">= 2500") && pt.contains("setTimeout(cadence, 100)"))
        assertTrue("the bot-check marker looks at the title and the check's own elements, never at the jsd script every protected site loads", pt.contains("just a moment|attention required") && pt.contains("challenge-stage") && !pt.contains("script[src*=\"/cdn-cgi/challenge-platform"))
        assertTrue("the numbers reach the live diagnostics line", act.contains("PageTimingLine.build(host, v, lag, sl, ctx, fm, m.optInt(\"ch\", 0), m.optLong(\"chs\", -1L), m.optInt(\"lk\", -1), m.optInt(\"jm\", 0))") && source("core/src/main/kotlin/app/kestrel/core/livediag/PageTimingLine.kt").contains("\" fm=\""))
    }

    /** PERF20 (owner 2026-11-24: "as fast as possible utilizing as much ram as possible for speed within reason for a low ram tablet"). */
    @Test fun perf20TheEngineHearsAndroidsMemorySignalsOnlyThroughTheGate() {
        val eng = source("geckoapp/src/main/kotlin/app/kestrel/browser/GeckoEngine.kt")
        assertTrue("the runtime is created with the gating context", eng.contains("GeckoRuntime.create(EngineTrimGate.install(ctx), settings)"))
        val gate = source("geckoapp/src/main/kotlin/app/kestrel/browser/EngineTrimGate.kt")
        assertTrue("one place decides, with the core rule", gate.contains("TrimGate.decide(prefs.holdFalseTrims, level, avail, mi.lowMemory, since, heldAt.size)"))
        assertTrue("anything unexpected passes the signal on, as before", gate.contains("return true          // anything unexpected"))
        val ctx = source("app/src/main/kotlin/app/kestrel/browser/mem/TrimGateContext.kt")
        assertTrue("the system's own low-memory call is never held", ctx.contains("override fun onLowMemory() { inner.onLowMemory() }"))
        assertTrue("an engine kill is stamped so signals pass for 6 hours", source("geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt").contains("prefs.lastEngineKillAt = System.currentTimeMillis()"))
        assertTrue("on by default, with a Settings switch", source("app/src/main/kotlin/app/kestrel/browser/data/Prefs.kt").contains("var holdFalseTrims: Boolean get() = bool(\"hold_false_trims\", true)") && source("app/src/main/kotlin/app/kestrel/browser/ui/SettingsView.kt").contains("prefs.holdFalseTrims) { prefs.holdFalseTrims = it }"))
    }

    /**
     * HWA1d (owner 2026-12-11: "Consider the attached audits in addition to your findings. Do not assume they are correct. Review and implement all findings you agree with"; research/HWA1_VERIFICATION_2026-12-11.md).
     * GeckoView 162 registers a second memory handler on the real Application in every engine process unless low-memory detection is off; the gate must stand in front of all of them. And the engine waives the
     * page process's priority once no tab is active, so a keep-ready hold must also ask PRIORITY_HIGH for the tab in front, for exactly the time of the hold.
     */
    @Test fun hwa1dTheMemoryGateReachesEveryEngineProcessAndKeepReadyHoldsThePageProcess() {
        val eng = source("geckoapp/src/main/kotlin/app/kestrel/browser/GeckoEngine.kt")
        assertTrue("the engine's second, ungated handler of the main process is not registered", eng.contains(".lowMemoryDetection(false)") && !eng.contains(".lowMemoryDetection(true)"))
        assertTrue("the gated runtime handler stays", eng.contains("GeckoRuntime.create(EngineTrimGate.install(ctx), settings)"))
        val app = source("geckoapp/src/main/kotlin/app/kestrel/browser/GeckoApp.kt")
        assertTrue("child processes gate what the engine registers on the Application", app.contains("if (getProcessName() != packageName) childGate = app.kestrel.browser.mem.ChildTrimGate(this)") &&
            app.contains("override fun registerComponentCallbacks(callback: ComponentCallbacks?)") && app.contains("g.wrap(callback)") && app.contains("g.unwrap(callback)"))
        val child = source("app/src/main/kotlin/app/kestrel/browser/mem/ChildTrimGate.kt")
        assertTrue("the same core rule, and anything unexpected passes", child.contains("TrimGate.decide(") && child.contains("return true          // anything unexpected"))
        assertTrue("a child process writes nothing", !child.contains("Health.") && !child.contains(".edit()"))
        val act = source("geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt")
        assertTrue("only a kill that shows real shortage opens the 6 hours", act.contains("TrimGate.killMeansShortage(crashed, !ProcessLife.uiVisible, ProcessLife.keepReady)"))
        assertTrue("the tab in front is held high only while the hold runs", act.contains("s.setPriorityHint(GeckoSession.PRIORITY_HIGH); priorityHeld = s") && act.contains("if (!on || ProcessLife.uiVisible || isDestroyed) return"))
        assertTrue("and let go at the return", act.contains("holdPagePriority(false)") && act.contains("KeepReadyService.holdListener = keepReadyHold"))
        val kr = source("geckoapp/src/main/kotlin/app/kestrel/browser/KeepReadyService.kt")
        assertTrue("the service says when a hold really runs and when it ends", kr.contains("tell(true)") && kr.contains("tell(false)") && kr.indexOf("tell(true)") > kr.indexOf("handler.postDelayed(timeout, minutes * 60_000L)"))
    }

    /** PERF21 (owner 2026-11-24: "The animations on this page are very laggy and make the entire site laggy. They also each have a play button, which is incorrect for in site animations"). */
    @Test fun perf21DecorativeClipsGetNoBarAndPlayOnlyOnScreenTwoAtATime() {
        val dir = "geckoapp/src/main/assets/kestrel-shields/"
        val vf = source(dir + "vfind.js")
        assertTrue("one definition of a decorative clip: silent, looping, no controls of its own", vf.contains("v.loop && (v.muted || v.defaultMuted) && !v.controls") && vf.contains("decorative: decorative"))
        assertTrue("the bar is never drawn over one", source(dir + "videobar.js").contains("if (VF.decorative && VF.decorative(v)) { if (!late) report('deco', 'bar'); return; }"))
        val dc = source(dir + "decoclips.js")
        assertTrue("one at a time (alpha103 uploads: two still dropped 40 to 99 % of their frames) and none while the page scrolls", dc.contains("max: 1") && dc.contains("scrollMs: 450") && dc.contains("function hold(v)"))
        assertTrue("only clips that already play are governed, and only after the app said so", dc.contains("r.dc === true") && dc.contains("window.addEventListener('playing'"))
        assertTrue("a page that fights it is left alone", dc.contains("list.length > T.tries") && dc.contains("free.set(v, 1)"))
        assertTrue("it is declared in the manifest like the other video scripts", source(dir + "manifest.json").contains("\"decoclips.js\""))
        assertTrue("the flag reaches the page and the Settings row turns it off", source(dir + "background.js").contains("dc: told && (f & 4096) !== 0") && source("geckoapp/src/main/kotlin/app/kestrel/browser/web/ShieldsBridge.kt").contains("or (if (prefs().limitClips) 4096 else 0)") && source("app/src/main/kotlin/app/kestrel/browser/ui/SettingsView.kt").contains("prefs.limitClips) { prefs.limitClips = it }"))
        assertTrue("on by default", source("app/src/main/kotlin/app/kestrel/browser/data/Prefs.kt").contains("var limitClips: Boolean get() = bool(\"limit_clips\", true)"))
    }

    /** PERF22 (owner 2026-11-24: "do even more deep research ... best possible speed ... low ram and weak cpus ... my hardware ... Android 10 go"; research/LOW_END_PLAYBOOK.md): three engine experiments, all OFF by default, reversible, recorded in uploads. */
    @Test fun perf22ThreeEngineExperimentsAreOffByDefaultAndGoThroughTheOverrideGrammar() {
        val prefs = source("app/src/main/kotlin/app/kestrel/browser/data/Prefs.kt")
        for ((fn, key) in listOf("labDither" to "lab_dither", "labBytecode" to "lab_bytecode", "labGcPar" to "lab_gcpar"))
            assertTrue("$fn is a switch that defaults to OFF", prefs.contains("var $fn: Boolean get() = bool(\"$key\", false)"))
        val gp = source("geckoapp/src/main/kotlin/app/kestrel/browser/GeckoPrefs.kt")
        assertTrue("an experiment that is also in gecko-prefs.txt REPLACES its line (no duplicate YAML key)", gp.contains("yaml(text, sweep + labOverrides(app.kestrel.browser.data.Prefs.get(ctx)))"))
        assertTrue(gp.contains("if (p.labDither) add(\"gfx.webrender.dithering=false\")") && gp.contains("if (p.labBytecode) add(\"dom.script_loader.bytecode_cache.strategy=-1\")") && gp.contains("if (p.labGcPar) add(\"javascript.options.mem.gc_parallel_marking=true\")"))
        val sv = source("app/src/main/kotlin/app/kestrel/browser/ui/SettingsView.kt")
        assertTrue("all three are in Settings", sv.contains("prefs.labDither) { prefs.labDither = it") && sv.contains("prefs.labBytecode) { prefs.labBytecode = it") && sv.contains("prefs.labGcPar) { prefs.labGcPar = it"))
        val bk = source("app/src/main/kotlin/app/kestrel/browser/data/BackupManager.kt")
        assertTrue("and in a backup", bk.contains("Spec(\"lab_dither\", T.BOOL)") && bk.contains("Spec(\"lab_bytecode\", T.BOOL)") && bk.contains("Spec(\"lab_gcpar\", T.BOOL)"))
        assertTrue("the report script compares page loads by them", source("tools/diag_digest.py").contains("'lab_dither', 'lab_bytecode', 'lab_gcpar'"))
    }

    /**
     * SPD2 (owner 2026-12-22: "Research and verify your claims, and if they are worth building, build them into a new release now. Be very careful not to cause regressions in the browser or break or slow anything down.
     * The goal of this browser is speed first."; research/SPD2_SPEED_CLAIMS_2026-12-22.md): the engine's script memory cache is a switch, OFF by default, and never runs without the ad blocker knowing.
     */
    @Test fun spd2KeepScriptsInMemoryIsOffByDefaultAndTheBlockerAlwaysKnows() {
        assertTrue("OFF by default", source("app/src/main/kotlin/app/kestrel/browser/data/Prefs.kt").contains("var labJsCache: Boolean get() = bool(\"lab_jscache\", false)"))
        val gp = source("geckoapp/src/main/kotlin/app/kestrel/browser/GeckoPrefs.kt")
        assertTrue("the engine reads it at its start, like the other experiments", gp.contains("if (p.labJsCache) add(\"dom.script_loader.experimental.navigation_cache=true\")"))
        assertTrue("Settings asks for the restart it needs", gp.substringAfter("internal fun startOnly(").substringBefore("@Volatile private var startedOnly").contains("p.labJsCache"))
        assertTrue("what the blocker is told follows the engine that runs, and is set once per process", gp.substringAfter("internal fun noteEngineStarted(").substringBefore("\n    }").contains("if (p.labJsCache) jsCacheRunning = true") && gp.split("jsCacheRunning = ").size == 3)
        assertFalse("the shipped preference file does not switch it on behind the blocker's back", source("geckoapp/src/main/assets/gecko-prefs.txt").contains("navigation_cache"))
        assertFalse("nor does an Auto-tune experiment", source("core/src/main/kotlin/app/kestrel/core/optimizer/Catalog.kt").contains("navigation_cache"))
        val bg = source("geckoapp/src/main/assets/kestrel-shields/background.js")
        assertTrue("without the app's word nothing of it runs", bg.contains("var jc = 0;") && bg.contains("if (jc !== 1 || !docHost || !topHost) return;") && bg.contains("w = jc === 1 ? jcHold(d) : null;"))
        assertTrue("an unjudged page is remembered, a judged one empties the engine's memory first, and so do new lists", bg.contains("if (jc === 1) { jcAnswer(host, mode);") && bg.contains("browser.webRequest.handlerBehaviorChanged()") && bg.contains("if (jc === 1) jcEmpty('lists');"))
        assertTrue("in Settings, with what it gives and what can go wrong", source("app/src/main/kotlin/app/kestrel/browser/ui/SettingsView.kt").let { it.contains("prefs.labJsCache) { prefs.labJsCache = it") && it.contains("If a site misbehaves, turn this off first") && it.contains("two small faults") })
        assertTrue("and in a backup", source("app/src/main/kotlin/app/kestrel/browser/data/BackupManager.kt").contains("Spec(\"lab_jscache\", T.BOOL)"))
        assertTrue("the report compares page loads by it and says what came from memory", source("tools/diag_digest.py").let { it.contains("'lab_jscache'") && it.contains("SCRIPTS FROM MEMORY") })
    }

    /** PERF24 (owner 2026-11-24: "Switching between tabs has to reload sites and this is slow"): the Settings number limits the REGULAR tabs, private tabs do not count against it, the cheapest tab to bring back sleeps first. */
    @Test fun perf24TheTabSleepRuleCountsRegularTabsAgainstTheSettingAndSparesTheHeavyOnes() {
        val act = source("geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt")
        val enforce = body(act, "    private fun enforceLiveLimit(max: Int = liveBudget()) {")
        assertTrue("one plan decides: total from memory, regular from the Settings number", enforce.contains("LiveBudget.sleepPlan(") && enforce.contains("max, LiveBudget.regularCap(prefs.tabsKeptCount))") && enforce.contains("it.reloadMs"))
        assertTrue("the memory rule no longer lets a fixed Settings number override it", act.contains("LiveBudget.memoryLimit(avail, am?.isLowRamDevice != false, mi.lowMemory)"))
        assertTrue("the tab remembers what its last load cost", source("app/src/main/kotlin/app/kestrel/browser/web/Tab.kt").contains("var reloadMs = 0L") && source("geckoapp/src/main/kotlin/app/kestrel/browser/web/TabDelegates.kt").contains("if (success && tookMs > 0L) tab.reloadMs = tookMs"))
        assertTrue("a private tab is still never put to sleep", source("core/src/main/kotlin/app/kestrel/core/tabs/LiveBudget.kt").contains("fun mayHibernate(isCurrent: Boolean, hasLiveChild: Boolean, isPrivate: Boolean): Boolean = !isCurrent && !hasLiveChild && !isPrivate"))
    }

    /** BRV2 (owner 2026-12-12: "Brave browser runs claude.ai sites much smoother"; research/BRAVE_SMOOTH.md section 7): the engine's smooth-scroll check reads only general.smoothScroll, so a fixed false made every
     *  scroll a PAGE asks to be smooth jump. It now follows Calm pages: on = false (no page motion), off = the engine's own default; Diagnostics reads it back. */
    @Test fun brv2SmoothScrollingFollowsCalmPagesInsteadOfBeingFixedOff() {
        val prefs = source("geckoapp/src/main/assets/gecko-prefs.txt")
        assertTrue("no fixed general.smoothScroll line in the config file", prefs.lineSequence().none { it.trim().startsWith("general.smoothScroll") })
        val engine = source("geckoapp/src/main/kotlin/app/kestrel/browser/GeckoEngine.kt")
        val calm = engine.substringAfter("if (prefs.calmPages) {").substringBefore("\n    }")
        val on = calm.substringBefore("} else {"); val off = calm.substringAfter("} else {")
        assertTrue("Calm pages on: smooth scrolling off", on.contains("setGeckoPref(\"general.smoothScroll\", false, u)"))
        assertTrue("Calm pages off: the engine's own default", off.contains("clearGeckoUserPref(\"general.smoothScroll\")"))
        assertTrue("Diagnostics reads it back", engine.contains("\"image.animation_mode\", \"general.smoothScroll\""))
        assertTrue("Settings says what Calm pages does to scrolling", source("app/src/main/kotlin/app/kestrel/browser/ui/SettingsView.kt").contains("a scroll a page asks to be smooth jumps at once"))
    }

    /** PERF25 (owner 2026-11-24: "When i go to the parlayapi site in brave browser, it is smooth"; research/BRAVE_SMOOTH.md): a hardware drawing TRIAL that can never trap the person in a browser that will not start. */
    @Test fun perf25TheHardwareDrawingTrialIsTheDefaultSinceVF2fExcludesCpuDrawingAndSwitchesItselfOff() {
        val prefs = source("app/src/main/kotlin/app/kestrel/browser/data/Prefs.kt")
        assertTrue("VF2f-1 (owner 2026-12-05: Make the graphics card the default): with nothing saved the trial is ON (the graphics chip with the fixes), an older install that saved only the processor choice keeps the processor, and it stays limited to 0..1 (trial 2 was measured on the tablet in the first Auto-tune run: 3.5x the processor time and WebGL broken, so it is gone; a saved 2 reads as 1)", prefs.contains("var drawTrial: Int get() = (if (sp.contains(\"draw_trial\")) sp.getInt(\"draw_trial\", 0) else if (sp.getBoolean(\"lab_soft\", false)) 0 else 1).coerceIn(0, 1); set(v) = put(\"draw_trial\", v.coerceIn(0, 1))") && prefs.contains("var labSoft: Boolean get() = bool(\"lab_soft\", false)"))
        val gp = source("geckoapp/src/main/kotlin/app/kestrel/browser/GeckoPrefs.kt")
        assertTrue("its engine prefs come from the pure rule, and CPU drawing is not written while a trial runs", gp.contains("DrawTrial.lines(p.drawTrial)") && gp.contains("DrawTrial.overrides(p.drawTrial)") && gp.contains("DrawTrial.softwareDrawing(p.labSoft, p.drawTrial)"))
        assertTrue("the start guard runs before the config is written, once per process", gp.indexOf("guardTrial(ctx, app.kestrel.browser.data.Prefs.get(ctx))") in 1 until gp.indexOf("val base = yaml(text, sweep") && gp.contains("if (trialGuarded) return") && gp.contains("DrawTrial.atStart(trial, markLeft = p.drawTrialStart != 0L, fails = p.drawTrialFails.toInt())") && !gp.contains("startFailed"))
        val act = source("geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt")
        assertTrue("a steady start takes the mark away (after the steady time, or when the app is left after its first picture) and an early page-process crash ends the trial", act.contains("DrawTrial.STABLE_MS") && act.contains("drawTrialSteadyNow(\"left after its first picture\")") && act.contains("DrawTrial.crashEndsTrial(prefs.drawTrial"))
        assertTrue("the first picture of the engine starts the steady timer", source("geckoapp/src/main/kotlin/app/kestrel/browser/web/TabDelegates.kt").contains("a.drawTrialComposited()"))
        assertTrue("it is in Settings (GL2b: as the second answer of the one drawing choice) and in a backup", source("app/src/main/kotlin/app/kestrel/browser/ui/SettingsView.kt").contains("DrawGuard.valuesOf(it)") && source("app/src/main/kotlin/app/kestrel/browser/data/BackupManager.kt").contains("Spec(\"draw_trial\", T.INT, 0, 2)"))
        assertTrue("the Diagnostics read-back names the trial's prefs", source("geckoapp/src/main/kotlin/app/kestrel/browser/GeckoEngine.kt").contains("gfx.webrender.use-optimized-shaders") && source("geckoapp/src/main/kotlin/app/kestrel/browser/GeckoEngine.kt").contains("gfx.webrender.draw-calls-for-texture-copy"))
        assertTrue("the digest compares page loads with and without the trial", source("tools/diag_digest.py").contains("'draw_trial'") && source("tools/diag_digest.py").contains("hardware trial"))
    }

    /** VF2k (owner 2026-12-05: "it keeps showing i have 1 accessibility service on"): the label of an accessibility service is the owner's own data: on the Settings screen only, never in a log line, an upload or a file. */
    @Test fun vf2kAccessibilityServiceNamesStayOnTheSettingsScreen() {
        for (dir in listOf("app/src/main", "app/src/webview", "geckoapp/src/main")) for ((path, code) in codeUnder(dir)) {
            if (path.endsWith("A11yState.kt") || path.endsWith("SettingsView.kt")) continue
            assertFalse("$path asks for the service names: only the Settings screen may", code.contains("A11yState.names(") || code.contains("PageA11y.servicesNote("))
        }
        val state = source("app/src/main/kotlin/app/kestrel/browser/diag/A11yState.kt")
        assertFalse("the diagnostics line and the engine decision never see a name", body(state, "fun logLine(ctx: Context, mode: Int)").contains("cachedNames") || body(state, "fun logLine(ctx: Context, mode: Int)").contains("names("))
        val core = source("core/src/main/kotlin/app/kestrel/core/a11y/PageA11y.kt")
        assertFalse("healthText (the diagnostics line) takes no names", body(core, "fun healthText(").contains("names"))
        val settings = source("app/src/main/kotlin/app/kestrel/browser/ui/SettingsView.kt")
        assertTrue("the Settings screen shows the sentence and a way to Android's own switch", settings.contains("PageA11y.servicesNote(a11ySnap, app.kestrel.browser.diag.A11yState.names(ctx)") && settings.contains("Settings.ACTION_ACCESSIBILITY_SETTINGS"))
        assertTrue("a change of the choice is a start-only change: the restart bar knows it", source("geckoapp/src/main/kotlin/app/kestrel/browser/GeckoPrefs.kt").contains("\"Page accessibility\" to p.a11yMode.toString()"))
    }

    /**
     * VF2h (owner 2026-12-05: "every time i restart kestrel, it goes back to processor mode instead of the graphics chip mode, even though graphics says it is the default mode"): the uploads of that day showed the cause.
     * The start mark of the drawing trial was taken away only after a first PAGE picture, so a start that ended in an ordinary way before that (left on the Home screen, restarted from Settings) read as a failed start
     * at the next start and wrote the processor. An ordinary end must never count; a hard death in front still can, and only twice in a row.
     */
    @Test fun vf2hAnOrdinaryLeaveOrRestartIsNeverAFailedStartOfTheDrawingTrial() {
        val act = source("geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt")
        val stop = body(act, "override fun onStop()")
        assertTrue("leaving the app takes BOTH start marks away even when no page picture was ever drawn (the Home screen has none)",
            stop.contains("if (drawTrialSteady != null) drawTrialSteadyNow(\"left after its first picture\")") && stop.contains("else endStartMarks("))
        val ends = body(act, "internal fun endStartMarks(why: String)")
        assertTrue("it clears the trial's mark and the page-accessibility mark and the pending steady timer", ends.contains("prefs.drawTrialStart = 0L") && ends.contains("prefs.a11yStart = 0L") && ends.contains("removeCallbacks(it)"))
        // DSW1a: the button's body moved to restartKestrel (the self-switch message's put-back restarts the same way)
        assertTrue("the person's Restart Kestrel now button takes the marks away before the process is ended", act.contains("override fun restartNow() { restartKestrel(") && body(act, "private fun restartKestrel(").contains("endStartMarks("))
        assertTrue("every deliberate restart (Auto-tune too) clears them inside the trampoline call, on disk before the kill (DSW1c)", source("geckoapp/src/main/kotlin/app/kestrel/browser/optimizer/ProcessRestart.kt").contains("Prefs.get(ctx).endStartMarksNow()"))
        assertTrue("a steady start and a choice in Settings reset the count of starts in a row",
            act.contains("prefs.drawTrialStart = 0L; prefs.drawTrialFails = 0L") && source("app/src/main/kotlin/app/kestrel/browser/ui/SettingsView.kt").contains("prefs.drawTrialStart = 0L; prefs.drawTrialFails = 0L"))
        assertTrue("the count is a saved number, so a kill between two starts cannot lose it", source("app/src/main/kotlin/app/kestrel/browser/data/Prefs.kt").contains("var drawTrialFails: Long get() = sp.getLong(\"draw_trial_fails\", 0L)"))
        assertEquals("two starts in a row, the same number as the page-accessibility guard", app.kestrel.core.a11y.PageA11y.GIVE_UP_AFTER, app.kestrel.core.gfx.DrawTrial.GIVE_UP_AFTER)
    }

    /** OPT1 (owner 2026-11-24: "an automated system ... that tries all different experiments and settings ... finds the best speed"; research/OPTIMIZER.md): the wiring that makes Auto-tune safe. */
    @Test fun opt1AutoTuneIsWiredSoThatNoRunCanLeaveTheOwnerInABrokenOrTestSetting() {
        val gp = source("geckoapp/src/main/kotlin/app/kestrel/browser/GeckoPrefs.kt")
        assertTrue("the run's start guard runs before the engine config is built and before the trial guard", gp.indexOf("OptimizerGuard.beforeEngine(ctx)") in 1 until gp.indexOf("guardTrial(ctx, app.kestrel.browser.data.Prefs.get(ctx))") && gp.contains("parseEngine(p.optPrefs)"))
        val guard = source("geckoapp/src/main/kotlin/app/kestrel/browser/optimizer/OptimizerGuard.kt")
        assertTrue("the guard asks the pure machine and writes the configuration it returns", guard.contains("RunMachine().bootPlan(st, System.currentTimeMillis())") && guard.contains("OptimizerApply.write(Prefs.get(ctx), cfg)") && guard.contains("val cfg = plan.write ?: return"))
        assertTrue("LDR1: the settings are on the disk before the run says they are back", guard.indexOf("OptimizerApply.write(") < guard.indexOf("endStartMarksNow()") && guard.indexOf("endStartMarksNow()") < guard.indexOf("OptimizerStore.save(ctx, after)"))
        val apply = source("geckoapp/src/main/kotlin/app/kestrel/browser/optimizer/OptimizerApply.kt")
        assertTrue("only catalog names and keys can be written", apply.contains("it in Catalog.engineNames()") && apply.contains("k in Catalog.settingKeys()") && apply.contains("n in allowed"))
        val machine = source("core/src/main/kotlin/app/kestrel/core/optimizer/Machine.kt")
        assertTrue("a closed app pauses the run and boots with the person's own settings; a start that never produced a sample fails the step", machine.contains("the app was closed in the middle of the run") && machine.contains("the app died or hung while starting with this setting") && machine.contains("two starts in a row failed"))
        val runner = source("geckoapp/src/main/kotlin/app/kestrel/browser/optimizer/OptimizerRunner.kt")
        assertTrue("the run never starts with a private tab open, and the upload only goes with the owner's switch and token and never while one is open", runner.contains("PrivateGuard.active()") && runner.contains("!LiveDiag.isEnabled() || !LiveDiag.hasToken()") && source("app/src/main/kotlin/app/kestrel/browser/diag/LiveDiag.kt").substringAfter("fun sendFile(").substringBefore("private class Extras").contains("PrivateGuard.active()"))
        assertTrue("it stops for a low battery, heat and Battery Saver instead of measuring badly", runner.contains("isPowerSaveMode") && runner.contains("THERMAL_STATUS_SEVERE") && runner.contains("the battery is at"))
        assertTrue("the benchmark server is loopback only and takes the token first", source("geckoapp/src/main/kotlin/app/kestrel/browser/optimizer/BenchServer.kt").contains("InetAddress.getByName(\"127.0.0.1\")") && source("geckoapp/src/main/kotlin/app/kestrel/browser/optimizer/BenchServer.kt").contains("parts[0] != token"))
        val man = source("geckoapp/src/main/AndroidManifest.xml")
        assertTrue("the screen and the restart trampoline are declared, the trampoline in its own process and not exported", man.contains(".optimizer.OptimizerActivity") && man.contains(".optimizer.RestartActivity") && man.contains("android:process=\":restart\""))
        assertTrue("Settings has the row (Kestrel G only) and the activity opens it", source("app/src/main/kotlin/app/kestrel/browser/ui/SettingsView.kt").contains("Flavor.hasAutoTune") && source("geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt").contains("override fun openAutoTune()"))
        val gate = source("geckoapp/src/main/assets/kestrel-shields/gate-main.js")
        assertTrue("pages on the loopback address (the benchmark pages) are not gated: they cost no mobile data", gate.contains("location.hostname === '127.0.0.1'") && gate.contains("if (LOCAL) d = '0';"))
        assertTrue("the digest for Claude exists", source("tools/optimizer_digest.py").contains("kestrel-autotune"))
        assertTrue("the optimizer's engine names are checked against the pinned engine", source("tools/check-gecko-prefs.sh").contains("Auto-tune experiment names it"))
    }

    /** ATV2b (owner 2026-12-12, research/AUTOTUNE_V2_VERIFICATION.md B2/B4/B5/B9 and the Muse report's P0 list): the honesty fixes stay in. */
    @Test fun atv2bAutoTuneMeasuresHonestly() {
        val runner = source("geckoapp/src/main/kotlin/app/kestrel/browser/optimizer/OptimizerRunner.kt")
        assertTrue("a paused run re-checks the private-tab rule before it continues", runner.substringAfter("fun cont()").substringBefore("fun pause(").contains("PrivateGuard.active()"))
        assertTrue("the running engine's value of EVERY catalog name is read back (the no-op check)", runner.contains("val catalogNames = Catalog.engineNames()") && runner.contains("machine.onEngineUp(state ?: st, actual, values)"))
        assertTrue("start_ms only in the first pass of a process, with the pass index", runner.contains("if (startMs > 0 && passesThisProcess == 0) metrics[Metrics.START] = startMs") && runner.contains("metrics[\"ctx_start_idx\"]"))
        assertTrue("every pass carries the tablet's state (heat, battery, clocks, free memory, memory by process)", listOf("ctx_thermal", "ctx_battery_c", "scaling_cur_freq", "ctx_avail_mb", "ctx_pss_").all { runner.contains(it) })
        assertTrue("an Overnight run only runs on the charger", runner.contains("an Overnight run only runs on the charger"))
        val machine = source("core/src/main/kotlin/app/kestrel/core/optimizer/Machine.kt")
        assertTrue("an arm the engine already runs is skipped, compared with the READ-BACK value", machine.contains("(s.base.engine[c.name] ?: s.defaults[c.name]) == c.value") && machine.contains("the engine already runs it this way"))
        assertTrue("every measured pass has an engine start of its own", machine.contains("if (s.bootMark == 0L || running == null || running != want)"))
        assertTrue("the budget counts real active minutes", machine.contains("(now - s.activeSince) / 60_000.0"))
        val settings = source("app/src/main/kotlin/app/kestrel/browser/ui/SettingsView.kt")
        assertFalse("the stale subtitle is gone", settings.contains("not yet run on a real tablet"))
        assertTrue("Settings shows what Auto-tune applied", settings.contains("info(\"What Auto-tune applied\""))
    }

    /** ATV2g (owner 2026-12-12: "a very comprehensive file for ai agents"): the AI report is written for every run, scrubbed, saved to Downloads (never while a private tab is open) and sent only to the private repository. */
    @Test fun atv2gTheAiReportIsWrittenScrubbedAndKeptPrivate() {
        val runner = source("geckoapp/src/main/kotlin/app/kestrel/browser/optimizer/OptimizerRunner.kt")
        assertTrue("every finished run writes the brief next to the JSON", runner.contains("app.kestrel.core.optimizer.AiBrief.markdown(st, device, sections)") && runner.contains("OptimizerStore.archive(ctx, st, json, brief)"))
        assertTrue("Downloads only without a private tab", runner.contains("if (!PrivateGuard.active()) Io.exec { val msg = AiExport.save(ctx, st.runId, json, brief)"))
        assertTrue("uploads go through LiveDiag.sendFile (private repo, owner's switch and token)", runner.contains("LiveDiag.sendFile(\"optimizer/v2/\$day/\$time-\$run.json\", json)") && runner.contains("LiveDiag.sendFile(\"optimizer/v2/\$day/\$time-\$run.md\", brief)"))
        val report = source("core/src/main/kotlin/app/kestrel/core/optimizer/Report.kt")
        assertTrue("free text in the JSON is scrubbed", report.contains("private fun jt(x: String) = js(Scrub.text(x))") && report.contains("\"why\\\":\" + jt(d.why)"))
        assertTrue("the brief scrubs its cells", source("core/src/main/kotlin/app/kestrel/core/optimizer/AiBrief.kt").contains("private fun cell(s: String) = Scrub.text(s)"))
        assertTrue("the export uses MediaStore Downloads (no storage permission)", source("geckoapp/src/main/kotlin/app/kestrel/browser/optimizer/AiExport.kt").contains("MediaStore.Downloads.EXTERNAL_CONTENT_URI"))
        assertTrue("a checker for the pair exists", source("tools/autotune_brief.py").contains("def check(j, md)"))
    }

    /** ATV2e (owner 2026-12-12: "Textureview looks better on this tablet, but it is probably better to use surfaceview but force opengl rendering"): every finished run measures the picture paths with the REAL player parts, and never retries what stopped the app. */
    @Test fun atv2eTheVideoLabMeasuresEveryPicturePathWithTheRealPlayer() {
        val lab = source("geckoapp/src/main/kotlin/app/kestrel/browser/optimizer/VideoLab.kt")
        assertTrue("the same picture surface and player factory as the real players", lab.contains("PictureSurface(box, false, { c.mode }") && lab.contains("PlayerFactory.create(act.applicationContext, server.file(\"lab\${c.clip}.mp4\")"))
        assertTrue("TextureView, SurfaceView and the own GL renderer, at 30 and 60 fps", lab.contains("VideoPicture.SHARP") && lab.contains("VideoPicture.SMOOTH") && lab.contains("VideoPicture.OWN") && lab.contains("listOf(30, 60)"))
        assertTrue("the own renderer is skipped once it gave up, and a crash in the lab makes it give up like in the real players", lab.contains("!prefs.vidOwnGaveUp") && lab.contains("{ prefs.vidOwnGaveUp = true;"))
        assertTrue("dropped pictures from the decoder counters, late window frames from FrameMetrics", lab.contains("dc.droppedBufferCount - r0[1]") && lab.contains("FrameMetrics.TOTAL_DURATION"))
        val runner = source("geckoapp/src/main/kotlin/app/kestrel/browser/optimizer/OptimizerRunner.kt")
        assertTrue("only a DONE run, once per run, skipped after an app stop in the middle", runner.contains("if (status == Status.DONE && labRows == null && lab == null)") && runner.contains("lp.getString(\"started\", \"\") == st.runId && lp.getString(\"ended\", \"\") != st.runId"))
        assertTrue("the rows go into both the brief and the JSON", runner.contains("sections[\"Video lab\"] = VideoLabReport.markdown(") && runner.contains("mapOf(\"videoLab\" to VideoLabReport.json(labRows))"))
        for (c in listOf("lab30.mp4", "lab60.mp4")) assertTrue("bundled clip $c", listOf("geckoapp/src/main/assets/bench/$c", "../geckoapp/src/main/assets/bench/$c").map { File(it) }.firstOrNull { it.exists() }?.length() ?: 0L in 100_000L..2_000_000L)
    }

    /** ATV2h: the app's own background work waits while Auto-tune measures (the daily jobs, the looks at launch, the diagnostics upload), and a run does not start over an update download. */
    @Test fun atv2hBackgroundWorkWaitsWhileAutoTuneMeasures() {
        assertTrue(source("app/src/main/kotlin/app/kestrel/browser/shield/UpdateJob.kt").contains("if (app.kestrel.browser.diag.AutoTuneQuiet.active(applicationContext))"))
        assertTrue(source("app/src/main/kotlin/app/kestrel/browser/update/ReleaseCheckJob.kt").contains("if (AutoTuneQuiet.active(app))"))
        val act = source("geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt")
        assertTrue("diagnostics and the launch looks", act.contains("if (!app.kestrel.browser.diag.AutoTuneQuiet.active(applicationContext)) app.kestrel.browser.diag.LiveDiag.onFront(diagSnap)") && body(act, "private fun launchLooks()").contains("AutoTuneQuiet.active(applicationContext)"))
        assertTrue("no start over an update download", source("geckoapp/src/main/kotlin/app/kestrel/browser/optimizer/OptimizerRunner.kt").contains("UpdateManager.state.phase == UpdateManager.Phase.DOWNLOADING"))
    }

    /** ATV2d (B10): the daily-browsing pages run after the scored pages AND after memory and processor time are read (they can never tilt a guard), on baseline starts (every start Overnight), and score nothing. */
    @Test fun atv2dDailyPagesAreRecordedAfterTheGuardsAndNeverScored() {
        val runner = source("geckoapp/src/main/kotlin/app/kestrel/browser/optimizer/OptimizerRunner.kt")
        val mem = runner.indexOf("metrics[Metrics.MEM] = kinds.values.sum()"); val daily = runner.indexOf("if (ok && withDaily && !wedged)")
        assertTrue("memory and processor first, then the daily pages", mem in 1 until daily)
        // ATV3e (owner's review 2026-12-12, research/AUTOTUNE_V3_VERIFICATION.md claim 8): every start runs them now (the score uses seven of their numbers), still never in the emulator's quick run
        assertTrue("every start, never in the emulator's quick run", runner.contains("val withDaily = !fastPages()   // ATV3e"))
        val ctx = runner.indexOf("metrics.putAll(context())")
        assertTrue("the context is read before the daily pages, at the same point of every start", ctx in mem until daily)
        assertTrue("a daily page that fails is a note, never a failed sample", !runner.substring(daily, runner.indexOf("metrics[\"daily_cpu_ms\"]")).contains("ok = false"))
        val metrics = source("core/src/main/kotlin/app/kestrel/core/optimizer/Metrics.kt")
        assertTrue("the unscored rest keeps weight 0", metrics.contains("val observed: List<Metric>") && !metrics.substring(metrics.indexOf("val observed")).contains("APP_LOAD"))
        assertTrue("ATV3b: the verifier is the core one, the arm's values last", runner.contains("val verify = actual.expectedEngine()") && !runner.contains("fun verifyList("))
        val server = source("geckoapp/src/main/kotlin/app/kestrel/browser/optimizer/BenchServer.kt")
        assertTrue("only cache.html and its pair may be cached; everything else stays no-store", server.contains("cache = if (name == \"cache.html\" || name == \"cache2.html\") \"private, max-age=0\" else \"no-store\""))
    }

    /** GL2 (owner 2026-11-26: "Today i saw undrawn cut off pictures and text"; research/PAINT_GLITCH.md section 2026-11-26): the plain graphics-chip mode cannot be reached, a failed trial lands on the processor, the report button exists. */
    @Test fun gl2ThePlainGraphicsChipModeIsUnreachableAndTheReportButtonFallsBackToTheProcessor() {
        val gp = source("geckoapp/src/main/kotlin/app/kestrel/browser/GeckoPrefs.kt")
        // DSW1e: also while an Auto-tune run is unfinished (a paused run's base trial 0 + the person's Software drawing off was the plain mode on the tablet, 2026-12-12 17:05 UTC)
        assertTrue("a start moves the plain mode to the trial with the fixes, during an Auto-tune run too", gp.contains("        app.kestrel.core.gfx.DrawGuard.leavePlain(p.labSoft, p.drawTrial)?.let { to ->") && !gp.contains("if (!autoTuneActive(ctx)) app.kestrel.core.gfx.DrawGuard.leavePlain"))
        assertTrue("a trial that switches itself off lands on the processor", gp.contains("fun trialSwitchedOff(") && gp.contains("p.labSoft = app.kestrel.core.gfx.DrawGuard.TRIAL_FALLBACK_SOFT"))
        val act = source("geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt")
        assertTrue("the early crash of the page process uses the same fallback", act.contains("GeckoPrefs.trialSwitchedOff(applicationContext, prefs,"))
        assertTrue("the menu has the report tile and the handler counts, logs the mode and falls back", act.contains("MenuItemSpec(M.PAINT, \"Parts of the page are missing\"") && act.contains("M.PAINT -> paintReport()") && act.contains("PaintReports.fallBack(mode, list, now)") && act.contains("Health.log(\"paint\", \"report\""))
        assertTrue("the report line names the page only outside a private tab", act.contains("t != null && !t.isPrivateTab && !h.isNullOrEmpty()"))
        val set = source("app/src/main/kotlin/app/kestrel/browser/ui/SettingsView.kt")
        assertTrue("Settings has ONE drawing choice, and says when Kestrel changed it by itself", set.contains("choice(\"How pages are drawn\"") && set.contains("info(\"Kestrel changed this by itself\"") && !set.contains("choice(\"Hardware drawing trial"))
    }

    /** ND1 / KR1 (owner 2026-11-27: "Use the newest diagnostics and improve the browser as much as possible"; research/DIAG_2026-11-27.md): the page stays ready while the app is away, Settings builds only open sections, a restored preview keeps its page. */
    /** PDF1 (owner 2026-12-04: a statement from a broker's server "just hung" in Kestrel G and downloaded by itself in Brave): a PDF downloads unless the owner asked for the engine's viewer. */
    @Test fun pdf1APdfDownloadsLikeBraveUnlessTheOwnerAsksForTheViewerInThePage() {
        val engine = source("geckoapp/src/main/kotlin/app/kestrel/browser/GeckoEngine.kt")
        assertTrue("the engine's PDF viewer is switched off unless Settings says so (pdfjs.disabled true by default, cleared when pdfInPage is on)", engine.contains("tri(\"pdfjs.disabled\", if (prefs.pdfInPage) null else true)"))
        assertTrue("it is applied at every start and on every Settings change (applyVideo runs from both)", engine.contains("applyVideo(ctx, prefs)") && engine.contains("fun applyPrefs"))
        assertTrue("Diagnostics reads the pref back, so a wrong name or type shows", engine.contains("\"pdfjs.disabled\", \"ui.prefersReducedMotion\""))
        val prefs = source("app/src/main/kotlin/app/kestrel/browser/data/Prefs.kt")
        assertTrue("default OFF (download)", prefs.contains("var pdfInPage: Boolean get() = bool(\"pdf_in_page\", false)"))
        assertTrue("the Settings switch exists only in Kestrel G and is in the Downloads section", source("app/src/main/kotlin/app/kestrel/browser/ui/SettingsView.kt").substringAfter("section(\"Downloads\")").substringBefore("section(\"Phone helper").contains("if (app.kestrel.browser.Flavor.hasPdfViewer) toggle(\"Open PDF files in the page\""))
        val del = source("geckoapp/src/main/kotlin/app/kestrel/browser/web/TabDelegates.kt").substringAfter("override fun onExternalResponse").substringBefore("override fun onSlowScript")
        assertTrue("the hand-over leaves a log line with the site, type and wait (no address) and none for a private tab", del.contains("if (!tab.isPrivateTab) Health.log(\"download\", \"handed\"") && !del.substringAfter("Health.log(\"download\", \"handed\"").substringBefore("\n").contains("address}"))
    }

    /** VF1 (owner 2026-12-04: a film that plays in the page at the first press opened Kestrel's FULL-SCREEN player at the second play): Kestrel's player never opens full screen by itself while "Play web videos inside the page" is on. */
    @Test fun vf1KestrelsPlayerNeverOpensFullScreenByItselfWhenItCannotBePlacedInThePage() {
        val flow = source("geckoapp/src/main/kotlin/app/kestrel/browser/web/VideoFlow.kt")
        val start = flow.substringAfter("private fun start(tab: Tab, why: WebHandOver.Why").substringBefore("/** A page film went full screen in the page and was not handed over before")
        assertTrue("with the setting on, only a person's full screen (the page film went full screen, the page is full screen) or the setting off may open the full-screen player", start.contains("val inlineOnly = a.prefs.webInline && why != WebHandOver.Why.FULLSCREEN && !a.isFullscreenOf(tab)"))
        assertTrue("a film that cannot be placed (frame, no box, late playlist) is declined BEFORE the page's media is paused, so the page's own player goes on in the page",
            start.contains("if (inlineOnly && placed == null) {") && start.indexOf("if (inlineOnly && placed == null) {") < start.indexOf("tab.gecko.mediaSession?.pause()") && start.contains("return decline(tab, \"the film cannot be placed inside the page"))
        assertTrue("an inline player that fails to start gives the page its film back and declines (no full-screen launch)", start.contains("tab.gecko.mediaSession?.play()") && start.contains("the inline player did not start: the page's own player plays it there"))
        val launches = Regex("NativePlayerActivity\\.launch\\(").findAll(start).count()
        assertTrue("exactly one full-screen launch is left in start(), and it comes after the inline-only decline", launches == 1 && start.indexOf("NativePlayerActivity.launch(") > start.indexOf("if (inlineOnly && placed == null) {"))
        assertFalse("the old 'not-inline ... full-screen player' fallback is gone", start.contains("\"not-inline\""))
    }

    @Test fun vf1dAFilmInAFrameIsPlacedByTheExtensionJoiningTheFrameBoxWithTheFramesPlaceInTheTopPage() {
        val flow = source("geckoapp/src/main/kotlin/app/kestrel/browser/web/VideoFlow.kt")
        val page = flow.substringAfter("private fun pageOf(").substringBefore("private fun decline(")
        assertTrue("the app takes a box from the top document (tp) or one the extension joined for a frame (fb), nothing else", page.contains("m.optInt(\"tp\") != 1 && m.optInt(\"fb\") != 1"))
        val bg = source("geckoapp/src/main/assets/kestrel-shields/background.js")
        assertTrue("the background page asks the TOP frame (frameId 0) where the frame's content box is, and only for a frame", bg.contains("sender.frameId !== 0 && o.g") && bg.contains("{ k: 'fbox', u:") && bg.contains("{ frameId: 0 }"))
        assertTrue("a failed or empty answer leaves no box and no fb: the page's own player plays", bg.contains("o.g = null; o.fb = 0; return ask();") && bg.contains("o.fb = o.g ? 1 : 0;"))
        assertTrue("the film must lie inside the frame's box", bg.contains("fg[0] + w > t[2] + 2"))
        val content = source("geckoapp/src/main/assets/kestrel-shields/content.js")
        assertTrue("only a frame the top page holds itself is placed, and a frame that scrolls does not follow the page", content.contains("if (window.parent !== window.top) gg = null;") && content.contains("gg[10] = 1"))
        assertTrue("only the top frame answers fbox, and it answers nothing for a transformed, hidden or ambiguous frame", content.contains("if (window === window.top) {") && content.contains("k !== 'fbox'") && content.contains("resolve({ b: null })") && content.contains("hits === 1 ? hit"))
        assertFalse("no web page can ask: the answer goes only through the extension channel, never a DOM event", content.substringAfter("m.k !== 'fbox'").substringBefore("the frame's own part").contains("CustomEvent"))
    }

    @Test fun vf2aAnAdFileTheBlockListsNameIsNeverHandedToKestrelsPlayerAndAHeldAutoplayAdIsLetGoSoThePageSeesItFail() {
        val flow = source("geckoapp/src/main/kotlin/app/kestrel/browser/web/VideoFlow.kt")
        val start = flow.substringAfter("private fun start(").substringBefore("lastRefused = null\n        if (a.inline.active && a.inline.url == d.url)")
        assertTrue("the hand-over declines a file Shields would cancel for the page", start.contains("listedFile(tab, d.url) ->") && start.contains("return decline(tab, adWhy)"))
        val fn = flow.substringAfter("private fun listedFile(").substringBefore("private fun start(")
        assertTrue("same engine and same conditions as a request of the page: Shields up, ads blocked, site not allow-listed, a media request", fn.contains("s.shieldsUp && s.blockAds && !fs.isPageAllowed(pageHost)") && fn.contains("RequestType.MEDIA") && fn.contains("Verdict.isBlocked"))
        assertTrue("a failing check never blocks a film", fn.contains("catch (e: Exception) { false }"))
        val gate = source("geckoapp/src/main/assets/kestrel-shields/gate-main.js")
        assertTrue("only a video the page meant to start by itself (autoplay held back), an http(s) address, 40 questions a document", gate.contains("!r.hasAutoplay || adqLeft <= 0") && gate.contains("/^https?:\\/\\//i.test(u)") && gate.contains("adqLeft = 40"))
        assertTrue("a yes opens the element and gives the page's autoplay back; nothing opens on a no or on an unknown number", gate.contains("if (d[1] !== '1' || !on) return;") && gate.contains("openEl(el, 'listed'); giveAutoplay(el, r);") && gate.contains("if (!el) return;"))
        assertTrue("a muted autoplay video laid exactly over another player-sized video of the page counts as an advertisement for the hand-over (a site's own pre-roll that no class names)", gate.contains("function overlaysFilm(el)") && gate.contains("return overlaysFilm(el);") && gate.contains("!r.autoplay || !el.muted"))
        val content = source("geckoapp/src/main/assets/kestrel-shields/content.js")
        assertTrue("the content script checks the address and rations the questions; the answer carries only the gate's own number", content.contains("adqAsked >= 40") && content.contains("browser.runtime.sendMessage({ k: 'adq', u: q.u })") && content.contains("detail: id + '|1'"))
        val bg = source("geckoapp/src/main/assets/kestrel-shields/background.js")
        val adq = bg.substringAfter("m.k !== 'adq'").substringBefore("VF1d: the film's box inside the frame")
        assertTrue("the background page answers {b: 1} only when the engine is on for the site and the lists cancel a MEDIA request of that page; any failure is {b: 0}", adq.contains("mode !== MODE_ON || engine === null || engineOff") && adq.contains("engine.check(url, host, E.typeMask('media'))") && adq.contains("(v & 1) !== 0") && adq.contains("fail closed"))
    }

    @Test fun nd1KeepReadyIsQuietEndsWhenTheAppReturnsAndNeverKeepsAClosedAppAlive() {
        val svc = source("geckoapp/src/main/kotlin/app/kestrel/browser/KeepReadyService.kt")
        assertTrue("one quiet foreground service, answered with startForeground, never restarted by Android", svc.contains("startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE) else startForeground(ID, n)") && svc.contains("return START_NOT_STICKY") && svc.contains("NotificationManager.IMPORTANCE_MIN"))
        assertTrue("a refusal to go foreground (or any failure on leaving) never takes the browser down", svc.contains("private fun promoteSafely(") && svc.contains("if (!promoteSafely(60)) return") && source("geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt").contains("keep-ready-refused\", \"leave \""))
        assertTrue("it sends nothing and holds no wake lock, no Wi-Fi lock and no network", !svc.contains("WakeLock") && !svc.contains("WifiLock") && !svc.contains("HttpURLConnection") && !svc.contains("Socket("))
        assertTrue("the notification says nothing about any page and is hidden on the lock screen; it has a Let go button", svc.contains("VISIBILITY_SECRET") && svc.contains("\"Let go\"") && !svc.contains("tab.url"))
        assertTrue("it ends by itself after the chosen time and lets the process go when nothing is on screen", svc.contains("handler.postDelayed(timeout, minutes * 60_000L)") && svc.contains("if (!ProcessLife.uiAlive) ProcessLife.maybeExit()"))
        val man = source("geckoapp/src/main/AndroidManifest.xml")
        assertTrue("the manifest names the service", man.contains("android:name=\".KeepReadyService\""))
        val keepReadyEntry = man.substringAfter("android:name=\".KeepReadyService\"").substringBefore("</service>")
        assertTrue("declared, not exported, special use with its subtype", keepReadyEntry.contains("android:exported=\"false\"") && keepReadyEntry.contains("android:foregroundServiceType=\"specialUse\"") && man.contains("PROPERTY_SPECIAL_USE_FGS_SUBTYPE") && man.contains("FOREGROUND_SERVICE_SPECIAL_USE"))
        // KH1 (owner 2026-12-04: after the Launcher's Back to custom launcher tile "the kestrel notification which keeps web pages alive stays in the notification panel"): Android's default for a service is stopWithTask=FALSE (a removed task does not stop it),
        // which the old comment here had backwards. The hold must end with its task, and only this one service is switched (the download service is not touched).
        // AUD1a (owner paste 2026-12-11, the crash of 2026-12-10 17:52:34 "startForegroundService() did not then call startForeground()"): stopWithTask="true" let the SYSTEM bring the service down with its swiped-away task a few ms after the start;
        // now the service ends ITSELF (onTaskRemoved, after it went foreground) and the activity's onDestroy asks KeepReadyService.stop
        assertTrue("AUD1a: stopWithTask is false (the system never stops this service with its task) and the service ends itself in onTaskRemoved", keepReadyEntry.contains("android:stopWithTask=\"false\"") && svc.contains("override fun onTaskRemoved(") && svc.substringAfter("override fun onTaskRemoved(").substringBefore("override fun onBind").contains("stopSelf()"))
        assertEquals("KH1: exactly one service in the manifest sets stopWithTask (KeepReadyService)", 1L, Regex("android:stopWithTask=").findAll(man).count().toLong())
        assertFalse("KH1: nothing tells the next reader the default is true", man.contains("is left at its default, true") || svc.contains("keeps the default `stopWithTask`"))
        val life = source("app/src/main/kotlin/app/kestrel/browser/ProcessLife.kt")
        assertTrue("a hold keeps the process while it runs, so the person's pause is not read as a quit, and ends with it", life.contains("if (keepReady) return"))
        val act = source("geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt")
        assertTrue("the app ends the hold when it comes back and starts it only when leaving, not while it is closing", act.contains("KeepReadyService.stop(this)") && act.contains("keepReadyOnLeave()") && act.contains("isFinishing || isChangingConfigurations") && act.contains("KeepReady.applies(choice, hasPage, low, finishing)"))
        val del = source("geckoapp/src/main/kotlin/app/kestrel/browser/web/TabDelegates.kt")
        assertTrue("every engine kill says whether the app was away and whether the hold ran (the digest's KILLS section)", del.contains("gecko.kill.away") && del.contains("gecko.kill.front") && del.contains("\"kill-away\"") && del.contains("\"kill-front\""))
        val set = source("app/src/main/kotlin/app/kestrel/browser/ui/SettingsView.kt")
        assertTrue("Settings has the choice (Kestrel G only) and turning it off ends a running hold", set.contains("Flavor.hasKeepReady") && set.contains("choice(\"Keep the page ready when I leave\"") && set.contains("l.keepReadyOff()"))
        assertTrue("one hour is the default and the choice is in a backup", source("core/src/main/kotlin/app/kestrel/core/mem/KeepReady.kt").contains("const val DEFAULT = HOUR") && source("app/src/main/kotlin/app/kestrel/browser/data/BackupManager.kt").contains("Spec(\"keep_ready\", T.INT, 0, 3)"))
    }

    @Test fun nd3KeepReadyNeverStopsAServiceThatStillOwesItsStartForeground() {
        // the alpha111 run of 2026-11-27 07:09 crashed with RemoteServiceException "Context.startForegroundService() did not then call Service.startForeground()": stopService() came before the system had created the service
        val svc = source("geckoapp/src/main/kotlin/app/kestrel/browser/KeepReadyService.kt")
        val stop = svc.substring(svc.indexOf("fun stop(ctx: Context"), svc.indexOf("fun line(ctx: Context"))
        assertTrue("stop() asks the rule what to do and calls stopService only for a service that exists", stop.contains("KeepReady.stopStep(requested, ProcessLife.keepReady)") && Regex("STOP_SERVICE -> \\{[^\\n]*stopService\\(").containsMatchIn(stop))
        assertEquals("stopService( is called once in the whole service file", 1, Regex("stopService\\(").findAll(svc).count())
        val cmd = svc.substring(svc.indexOf("override fun onStartCommand"), svc.indexOf("/** Go foreground;"))
        assertTrue("a start whose stop came first goes foreground (promoteSafely) and only then ends itself", cmd.indexOf("promoteSafely(minutes)") in 0 until cmd.indexOf("if (!requested)") && cmd.contains("stopSelf()"))
        assertTrue("when the real notification cannot be built a plain one keeps the startForeground contract before stopping", svc.contains("plainest notification") && svc.indexOf("plainest notification") < svc.indexOf("try { stopSelf() } catch (x: Throwable)"))
    }

    @Test fun aud1aKeepReadyIsAskedForAfterTheLeaveAndNeverInTheMomentTheTaskIsSweptAway() {
        // the tablet's own upload of 2026-12-10: life pause, life stop, life destroy finishing=true within 100 ms (a swipe-away in Recents) and the hold's startForegroundService() inside that moment -> the 17:52:34 crash
        val svc = source("geckoapp/src/main/kotlin/app/kestrel/browser/KeepReadyService.kt")
        val act = source("geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt")
        assertTrue("the activity asks startSoon (not start) when it is left", act.contains("KeepReadyService.startSoon(this,") && !Regex("KeepReadyService\\.start\\(").containsMatchIn(act))
        assertTrue("startSoon waits KeepReady.startDelayMs and only starts while the app is still away and its screen exists", svc.contains("KeepReady.startDelayMs(Build.VERSION.SDK_INT)") && svc.contains("if (!ProcessLife.uiVisible && ProcessLife.uiAlive) start(app, minutes)"))
        assertTrue("coming back (stop) first drops an ask that has not started anything", svc.substringAfter("fun stop(ctx: Context").substringBefore("when (KeepReady.stopStep").contains("if (cancelPending()) return"))
        val destroy = act.substringAfter("override fun onDestroy()")
        assertTrue("the activity's onDestroy ends the hold when the screen is finishing (a task swept away), before the process exit is planned", destroy.contains("if (isFinishing) KeepReadyService.stop(applicationContext, \"closed\")") && destroy.indexOf("KeepReadyService.stop(applicationContext, \"closed\")") < destroy.indexOf("ProcessLife.maybeExit(if (isFinishing)"))
        assertTrue("an ask that never ran is counted for the Diagnostics line", svc.contains("Health.count(\"keepready.cancelled\")"))
    }

    @Test fun aud3WhatTheFrontOfTheAppSchedulesIsTakenBackWhenItIsLeftAndTheLooksWaitForThePage() {
        // Gemini's report (research/AUD3_GEMINI_VERIFICATION_2026-12-11.md), the parts the code proved: F3a, F4a, F4b, F6a, F6c
        val act = source("geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt")
        val resume = act.substringAfter("override fun onResume()").substringBefore("    private fun noteArtStatus()")
        assertFalse("the release look no longer starts at 0 ms with the first page", Regex("UpdateManager\\.maybeAutoCheck").findAll(resume).any())
        assertTrue("one named runnable starts the lists look and the release look after the delay", resume.contains("Io.main.postDelayed(launchLooksRunnable, app.kestrel.core.update.AutoUpdate.LISTS_DELAY_MS)"))
        val looks = act.substringAfter("private fun launchLooks()").substringBefore("private fun maybeRefreshLists()")
        assertTrue("nothing starts while the app is not in front", looks.contains("!ProcessLife.uiVisible"))
        assertTrue("the looks wait while the page in front is loading", looks.contains("current?.loading == true") && looks.contains("launchLooksDeferred < 8"))
        assertTrue("both looks are made there", looks.contains("UpdateManager.maybeAutoCheck(") && looks.contains("maybeRefreshLists()"))
        val stop = act.substringAfter("override fun onStop()").substringBefore("override fun onDestroy()")
        for (r in listOf("updateNoticeRunnable", "decodersWarmRunnable", "artNoteRunnable", "launchLooksRunnable", "tidyRunnable")) assertTrue("onStop takes $r back", stop.contains(r))
        assertTrue("the blocked-popup icon goes with the screen", stop.contains("blockedChip.hide()"))
        val show = act.substringAfter("    private fun show(tab: Tab) {").substringBefore("applySkin()")
        assertTrue("another tab in front hides the icon", show.contains("blockedChip.hide()"))
        assertFalse("page navigation must NOT hide it (a popup is blocked while its page navigates)", source("geckoapp/src/main/kotlin/app/kestrel/browser/web/TabDelegates.kt").contains("blockedChip.hide()"))
        assertTrue("the icon's own timer ends with its view (AUD6 Y5: through hide(), which also drops the address)", source("app/src/main/kotlin/app/kestrel/browser/ui/BlockedChip.kt").let { c -> c.contains("override fun onDetachedFromWindow() { hide();") && c.substringAfter("fun hide() {").substringBefore("}").contains("handler.removeCallbacks(hideLater)") })
        assertTrue("the daily list job leaves with its process like the release job", source("app/src/main/kotlin/app/kestrel/browser/shield/UpdateJob.kt").contains("ProcessLife.maybeExit(3000)"))
    }

    @Test fun aud4TheUpdateNoticeNeverRepostsItselfWhereOnStopCannotReachItAndTheLooksAreOnForTheOwner() {
        // Muse's report (research/AUD4_MUSE_VERIFICATION_2026-12-11.md), the parts the code proved: X4, X6, X10, X11, and the saved OFF found in the newest upload
        val act = source("geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt")
        val notice = act.substringAfter("    private fun maybeShowUpdateNotice() {").substringBefore("val notice = ")
        assertTrue("nothing is shown or asked for again while the app is away", notice.contains("!ProcessLife.uiVisible"))
        assertTrue("the wait while typing / a sheet / the grid / full screen reposts the NAMED runnable (onStop takes that back)", notice.contains("Io.main.postDelayed(updateNoticeRunnable, 20_000)") && notice.contains("Io.main.removeCallbacks(updateNoticeRunnable)"))
        assertFalse("no anonymous repost that onStop cannot cancel", act.contains("postDelayed({ maybeShowUpdateNotice() }"))
        assertTrue("the flag the worker thread writes and the main thread reads is volatile", act.contains("@Volatile private var listRefreshRunning"))
        assertTrue("the icon announces itself to a screen reader once", source("app/src/main/kotlin/app/kestrel/browser/ui/BlockedChip.kt").contains("ACCESSIBILITY_LIVE_REGION_POLITE"))
        val tidy = source("app/src/main/kotlin/app/kestrel/browser/diag/StorageTidy.kt")
        assertTrue("a clock set back never stalls the tidy", tidy.contains("since < 0L"))
        assertTrue("the scratch-folder prune never follows a link and holds its cap inside a folder", tidy.contains("Files.isSymbolicLink") && tidy.contains("++seen > 20_000"))
        val prefs = source("app/src/main/kotlin/app/kestrel/browser/data/Prefs.kt")
        assertTrue("the saved OFF of 'Look for updates by itself' is turned on ONCE (a marker keeps a later OFF)", prefs.contains("aud4_looks_on") && prefs.contains("putBoolean(\"app_upd_auto\", true)"))
    }

    @Test fun aud5TheFollowUpAuditsProvenPartsTwoThreadsCannotStartTwoLoadersNothingCapturesWhileAwayAndAFailedLookIsRememberedAcrossARestart() {
        // the two follow-up reports on alpha145 (research/AUD5_FOLLOWUP_VERIFICATION_2026-12-11.md): Gemini A1, Muse X4 / Y2 / Y5 / X6, the ledger wording
        val eng = source("app/src/main/kotlin/app/kestrel/browser/shield/Engine.kt")
        assertTrue("the loader is started by exactly one of two possible callers (screen, list updater)", eng.contains("AtomicBoolean(false)") && eng.contains("if (!started.compareAndSet(false, true)) return"))
        val act = source("geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt")
        assertTrue("a page that settles after the app was left is not read back (page-stop look)", act.contains("captureLook(tab, \"page-stop\")") && act.contains("!tab.loading && ProcessLife.uiVisible) captureLook(tab, \"page-stop\")"))
        assertTrue("... nor thumbnailed", act.contains("ProcessLife.uiVisible && !typing() && tabGrid.visibility != View.VISIBLE && now - tab.thumbAt > 15_000"))
        val popup = act.substringAfter("Health.count(\"guard.\$kind\")").substringBefore("blockedChip.show(")
        assertTrue("a block that arrives while the app is away shows no icon", popup.contains("if (tab !== current || !ProcessLife.uiVisible) return"))
        val stop = act.substringAfter("override fun onStop()").substringBefore("override fun onDestroy()")
        assertTrue("a visit shorter than the wait is counted, so the numbers can show whether the looks ever starve", stop.contains("looks.cancelledByLeave") && stop.contains("hasCallbacks(launchLooksRunnable)"))
        assertTrue("the pause after a failed list look is kept in Prefs", act.contains("get() = prefs.lastListTryMs") && source("app/src/main/kotlin/app/kestrel/browser/data/Prefs.kt").contains("var lastListTryMs"))
        val um = source("app/src/main/kotlin/app/kestrel/browser/update/UpdateManager.kt")
        assertTrue("... and after a failed release look", um.contains("getLong(\"auto_try\", 0L)") && um.contains("putLong(\"auto_try\", now)"))
        assertTrue("the per-absence note says whose CPU it is", source("core/src/main/kotlin/app/kestrel/core/mem/AwayLedger.kt").contains("s away: main-process cpu "))
    }

    @Test fun aot2EveryInAppUpdateCarriesItsWholeAppProfileAlsoWhenStorageIsLow() {
        // AOT2 (owner 2026-12-11: "every new update fully compiles the app on Android so that it runs as fast as possible"; research/AOT2_FULL_COMPILE_EVERY_UPDATE.md): the .dm is the only way an
        // app makes Android compile it during the install; alpha143 went without it on the low-storage path and its first run's engine took 7.4 s instead of about 1 s
        val inst = body(source("app/src/main/kotlin/app/kestrel/browser/update/UpdateManager.kt"), "fun install(ctx: Context) {")
        assertTrue("the profile file rides along on every install, the low-storage one too", inst.contains("val dm = ensureDm(app, offer)") && !inst.contains("if (dropOwnCopy) null"))
        assertTrue("how the update was installed goes into the run's own note", inst.contains("Health.log(\"life\", \"install-start\", \"dm=\$dmWhy\""))
        assertTrue("... before the commit (the old process ends with the install)", inst.indexOf("\"install-start\"") in 0 until inst.indexOf("session.commit("))
        assertTrue("the profile still marks every method (LAB7)", source("geckoapp/src/main/baseline-prof.txt").trimEnd().endsWith("HL**;->**(**)**"))
        assertTrue("the digest says per build whether Android compiled it", source("tools/diag_digest.py").contains("def compiled_at_install(batches):"))
    }

    @Test fun upd1TheAppOpenedWhileAndroidStillFinishesItsInstallStartsNothingAndSaysWhy() {
        // UPD1 (owner 2026-12-11: "Why does the app always close the first time i open it after an update"; research/UPD1_CLOSE_AFTER_UPDATE.md): Android stops every process of the app when
        // its install is done; a start inside that time must not start the engine, the lists or the tabs, must say why, and a notice says when the new version is ready
        val act = source("geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt")
        val create = body(act, "override fun onCreate(savedInstanceState: Bundle?)")
        assertTrue("the wait is decided first, before the engine or the lists start", create.indexOf("val waitForInstall = UpdateWait.needed(this)") in 0 until create.indexOf("startEarlyThreads()"))
        assertTrue("waiting: the waiting screen, finish, nothing built", create.contains("if (UpdateWait.open(this)) { waitedForInstall = true; finish(); return }"))
        assertTrue("the waiting screen could not be shown: the browser starts as always", create.contains("startEarlyThreads()       // the waiting screen could not be shown"))
        assertTrue("onDestroy of a screen that built nothing undoes nothing", body(act, "override fun onDestroy() {").substringAfter("override fun onDestroy() {").trimStart().startsWith("if (waitedForInstall) { super.onDestroy(); return }"))
        assertTrue("the browser's start answers the 'installed' notice", create.contains("UpdateNotifier.clearInstalled(this)"))
        val rule = source("core/src/main/kotlin/app/kestrel/core/update/InstallWait.kt")
        assertTrue("80 % (waiting for the Install tap) is not an install; 90 % is", rule.contains("const val INSTALLING = 0.85f") && rule.contains("it.committed && it.progress >= INSTALLING"))
        assertTrue("never for a build installed more than 5 min ago, never longer than 2 min", rule.contains("const val WINDOW_MS = 5L * 60_000L") && rule.contains("const val GIVE_UP_MS = 120_000L"))
        val wait = source("app/src/main/kotlin/app/kestrel/browser/update/UpdateWait.kt")
        assertTrue("an ordinary start pays one file date, no system call", wait.contains("if (apk > 0L && now - apk > APK_AGE_MS) false"))
        assertTrue("in doubt the browser starts", wait.contains("} catch (e: Throwable) { false }"))
        assertTrue("never waits twice", wait.contains("if (a.intent?.getBooleanExtra(EXTRA_WAITED, false) == true) false"))
        val screen = source("app/src/main/kotlin/app/kestrel/browser/update/UpdateWaitActivity.kt")
        assertTrue("the screen goes on by itself when the install is over or after two minutes", screen.contains("if (!InstallWait.keepWaiting(now, installedAt, UpdateManager.sessionStates(this), waited))"))
        assertTrue("the screen says why in plain words", screen.contains("That is Android's own rule for every app update"))
        val man = source("geckoapp/src/main/AndroidManifest.xml")
        assertTrue("the waiting screen is declared, not exported", man.contains("android:name=\".update.UpdateWaitActivity\"") && man.substringAfter(".update.UpdateWaitActivity").substringBefore("/>").contains("android:exported=\"false\""))
        assertTrue("Android's own 'replaced' word reaches the second messenger", man.contains("android:name=\".update.UpdatedReceiver\"") && man.contains("android.intent.action.MY_PACKAGE_REPLACED"))
        assertTrue("the installer's success posts the notice", source("app/src/main/kotlin/app/kestrel/browser/update/InstallResultReceiver.kt").contains("UpdateManager.announceInstalled(ctx, \"installer\")"))
        val um = source("app/src/main/kotlin/app/kestrel/browser/update/UpdateManager.kt")
        val ann = body(um, "fun announceInstalled(ctx: Context, how: String) {")
        assertTrue("once per build, only for an update this app installed itself", ann.contains("val ours = s.getLong(\"installing_code\", -1L) == code || s.getString(\"offer\", null)?.let { offerFromJson(it) }?.versionCode == code") && ann.contains("if (code <= 0L || !ours || s.getLong(\"announced_code\", -1L) == code) return"))
        assertTrue("no notice while a screen of the app is open", ann.contains("if (screen) return"))
        assertTrue("the install records which build it installs, before the commit", body(um, "fun install(ctx: Context) {").let { it.indexOf("putLong(\"installing_code\", offer.versionCode)") in 0 until it.indexOf("session.commit(") })
        assertTrue("the next report calls a waited run expected", source("app/src/main/kotlin/app/kestrel/browser/diag/LastRun.kt").contains("waitedForInstall -> \"Last run waited on the"))
    }

    @Test fun aud6TheAlpha146AuditsProvenPartsPrivateJumpLineOneConfigWriteNoLookWhileAwayHonestCountersAndQuietRetries() {
        // the two reports on alpha146 (research/AUD6_VERIFICATION_2026-12-11.md): Gemini r3 F3 / F8, Muse Z1 / Y7 / Z2 / X6 / Z5 / Z6 / Z8 / Y5 (the JS fixes F1 / F2 / F4 / F5b have their own web tests)
        val act = source("geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt")
        val jump = act.substringAfter("internal fun judgeJump(").substringBefore("private fun listedAdHost(")
        assertTrue("F3: the jump line of a private tab names no site (it asks the tab, not only the safety net)", jump.contains("\"to=\${if (tab.isPrivateTab) \"private tab\" else to}"))
        val gp = source("geckoapp/src/main/kotlin/app/kestrel/browser/GeckoPrefs.kt")
        assertTrue("F8: the warm-up does not rewrite a file that differs only by the accessibility line the real start decides", gp.contains("fun writeConfig(ctx: Context, warm: Boolean = false)") && gp.contains("if (warm && !a11yGuarded && old == base + a11yLines(!a11yForceOff) + env) return f.path"))
        assertTrue("... and the warm-up says it is the warm-up", source("geckoapp/src/main/kotlin/app/kestrel/browser/GeckoEngine.kt").contains("GeckoPrefs.writeConfig(appContext, warm = true)"))
        val look = act.substringAfter("private fun captureLook(").substringBefore("val skip = lookSkip(")
        assertTrue("Z1: nothing but the leave picture is read back while the app is away", look.contains("if (why != \"pause\" && !ProcessLife.uiVisible) return"))
        val pause = act.substringAfter("override fun onPause()").substringBefore("override fun onStop()")
        assertTrue("Z1: leaving disarms a waiting 'settled' picture (and resets the flag, or scrolling would never arm it again)", pause.contains("Io.main.removeCallbacks(lookScrollTimer); lookScrollArmed = false"))
        val kr = source("geckoapp/src/main/kotlin/app/kestrel/browser/KeepReadyService.kt").substringAfter("override fun onStartCommand(").substringBefore("private fun promoteSafely(")
        assertTrue("Y7: held= counts from the period that runs", kr.contains("handler.postDelayed(timeout, minutes * 60_000L)") && kr.contains("startedAt = SystemClock.elapsedRealtime()"))
        val stop = act.substringAfter("override fun onStop()").substringBefore("override fun onDestroy()")
        assertTrue("Z2: a leave that cost a DUE look is counted apart, with a denominator", stop.contains("looks.cancelledByLeave.due") && stop.contains("tidy.cancelledByLeave.due") && act.contains("Health.count(\"looks.armed\")") && act.contains("Health.count(\"looks.ran\")"))
        assertTrue("X6: the list look checks the front itself", act.substringAfter("private fun maybeRefreshLists()").substringBefore("Thread({").contains("!ProcessLife.uiVisible) return"))
        assertTrue("Z5: a loader thread Android could not create does not block later starts", source("app/src/main/kotlin/app/kestrel/browser/shield/Engine.kt").contains("catch (t: Throwable) { started.set(false)"))
        val job = source("app/src/main/kotlin/app/kestrel/browser/update/ReleaseCheckJob.kt")
        assertTrue("Z6: the daily release job waits for a slow look and a stopped job takes its wait back", job.contains("if (UpdateManager.busy() && ++rounds < 4)") && job.substringAfter("override fun onStopJob(").contains("main.removeCallbacks(it)"))
        val fu = source("app/src/main/kotlin/app/kestrel/browser/shield/FilterUpdater.kt")
        assertTrue("Z8: a refused set is not compiled again from the same sources for a while; a change or Update now tries at once", fu.contains("REJECT_BACKOFF_MS = 6L * 3600_000L") && fu.contains("if (changed > 0 || setBefore != setNow) rejected.delete()") && fu.contains("if (!manual && rejectedAt > 0L"))
        assertTrue("Y5: a chip that leaves the window keeps no address", source("app/src/main/kotlin/app/kestrel/browser/ui/BlockedChip.kt").contains("override fun onDetachedFromWindow() { hide();"))
    }

    @Test fun nd4TheAppStepsOutOfTheWayBeforeTheInstallerScreenSoNothingIsRestartedBehindItAndKilledAgain() {
        // owner 2026-11-27 "The app still crashes after update": the first start after an update died 13 to 34 s after the install in 27 of 27 updates (research/DG1_FIRST_RUN_AFTER_INSTALL.md section 4)
        val um = source("app/src/main/kotlin/app/kestrel/browser/update/UpdateManager.kt")
        assertTrue("the hook exists and the sessions line exists", um.contains("@Volatile var beforeInstallScreen: (() -> Unit)? = null") && um.contains("fun sessionsLine(ctx: Context): String"))
        val rx = source("app/src/main/kotlin/app/kestrel/browser/update/InstallResultReceiver.kt")
        val i = rx.indexOf("UpdateManager.stepOutOfTheWayOfTheInstaller()")
        assertTrue("the receiver starts the installer screen FIRST and only then steps out of the way (an app that has stepped back first may not be allowed to start the screen on Android 10), and logs every result", i > 0 && i > rx.indexOf("ctx.startActivity(confirm") && rx.contains("\"install-result\""))
        assertTrue("the step out is delayed by half a second, after the dialog is up", um.contains("fun stepOutOfTheWayOfTheInstaller()") && um.contains("postDelayed({ try { hook() }") && um.contains("500L"))
        val act = source("geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt")
        assertTrue("the screen in front sets the hook to moveTaskToBack and clears it when it is destroyed", act.contains("UpdateManager.beforeInstallScreen = {") && act.contains("moveTaskToBack(true)") && act.contains("UpdateManager.beforeInstallScreen = null"))
        assertTrue("every note of the first 90 s says whether an install was still running", source("app/src/main/kotlin/app/kestrel/browser/diag/LastRun.kt").contains("inst{"))
    }

    @Test fun nd1SettingsBuildsOnlyTheSectionsThatAreOpenAndTheDateNeedsNoLocale() {
        val set = source("app/src/main/kotlin/app/kestrel/browser/ui/SettingsView.kt")
        assertTrue("a section's rows run only while it is open", set.contains("private fun section(text: String, rows: () -> Unit)") && set.contains("if (isOpen) fill()") && set.contains("val nowOpen = text !in OPEN"))
        assertTrue("no row is built outside a section (every section call carries its rows)", !Regex("""^\s+section\("[^"]+"\)\s*$""", RegexOption.MULTILINE).containsMatchIn(set))
        for (path in listOf("geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt", "app/src/webview/kotlin/app/kestrel/browser/BrowserActivity.kt")) {
            val a = source(path)
            assertTrue("$path: the filter status date is plain arithmetic, not the phone's locale patterns (830 ms the first time per run)", a.contains("LocalStamp.format(prefs.lastUpdateMs") && !a.contains("DateFormat.getDateTimeInstance"))
        }
        val gecko = source("geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt")
        assertTrue("the restored preview of the selected tab owns its page (else the diagnostics count it as wrong and the next address update drops it)", gecko.contains("sel.thumb = selThumb; sel.thumbPage = ThumbRule.pageOf(sel.url)"))
    }

    /** ND1d / ND1e (owner 2026-11-27; research/DIAG_2026-11-27.md section 4): a page can be recorded with the engine's profiler, only by the two Settings buttons, never in or beside a private tab, only with the owner's switch and token; every process's memory is read. */
    @Test fun nd1dTheProfileRecorderStartsOnlyFromTheTwoSettingsButtonsAndAsksTheRuleFirst() {
        val pp = source("geckoapp/src/main/kotlin/app/kestrel/browser/PageProfiler.kt")
        assertTrue("the rule is asked before the engine's profiler is started, and with the private-tab facts", pp.indexOf("ProfileRule.whyNot(") in 0 until pp.indexOf("ProfilerController.startProfiler(") && pp.contains("tab?.isPrivateTab == true, PrivateGuard.active()"))
        assertTrue("it samples only the rule's threads and features (no native stack walking), never a wildcard", pp.contains("startProfiler(ProfileRule.threads(load), ProfileRule.FEATURES)") && !pp.contains("stackwalk"))
        assertTrue("a private tab that appeared while it recorded throws the recording away BEFORE anything is written or sent", pp.indexOf("if (PrivateGuard.active()) { Health.count(\"profile.discarded\")") in 0 until pp.indexOf("profile-last.json.gz") && pp.indexOf("profile.discarded") in 0 until pp.indexOf("LiveDiag.sendProfile("))
        assertTrue("the recording goes only through the live-diagnostics channel (switch, token, private repository, no private tab)", pp.contains("LiveDiag.sendProfile(") && !pp.contains("HttpURLConnection") && !pp.contains("api.github.com"))
        val callers = listOf("geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt", "geckoapp/src/main/kotlin/app/kestrel/browser/web/TabDelegates.kt", "geckoapp/src/main/kotlin/app/kestrel/browser/GeckoEngine.kt").map { source(it) }
        assertEquals("PageProfiler.start( appears once outside its own file: the Settings listener", 1, callers.sumOf { Regex("PageProfiler\\.start\\(").findAll(it).count() })
        assertTrue("and that is the recordProfile button handler", callers[0].contains("override fun recordProfile(load: Boolean) { closeSettings(); PageProfiler.start(this@BrowserActivity, current, load) }"))
        val ld = source("app/src/main/kotlin/app/kestrel/browser/diag/LiveDiag.kt")
        val send = ld.substring(ld.indexOf("fun sendProfile("), ld.indexOf("private class Extras("))
        assertTrue("sendProfile has the same gates as the diagnostics upload: switch, token, a private repository, no private tab (asked again before the bytes go)", send.contains("!enabled || token.isEmpty()") && send.contains("RepoState.PRIVATE -> {}") && send.contains("PrivateGuard.active()") && send.indexOf("PrivateGuard.active()", send.indexOf("RepoState.ERROR")) > 0)
        val set = source("app/src/main/kotlin/app/kestrel/browser/ui/SettingsView.kt")
        assertTrue("the two buttons are in the live-diagnostics section and only with a token", set.contains("button(\"Record a profile of this page\"") && set.contains("button(\"Record \${app.kestrel.core.livediag.ProfileRule.NOW_MS / 1000} seconds of what I do now\"") && set.indexOf("if (ld.hasToken()) {\n                button(\"Record a profile") > 0)
        assertTrue("the reader for Claude exists and is tested by the handoff self-test", source("tools/profile_digest.py").contains("ProfilerController.stopProfiler()") && source("tools/test_handoff.sh").contains("test_profile_digest.py"))
    }

    @Test fun nd1ePerProcessMemoryAndTheRunQueueAreRead() {
        val pm = source("app/src/main/kotlin/app/kestrel/browser/diag/ProcMem.kt")
        assertTrue("the system's own memory service is asked (the page process is hidden from /proc on Android 10), on the IO lane, one reading a minute, only while the app is in front", pm.contains("getProcessMemoryInfo") && pm.contains("Io.exec") && pm.contains("EVERY_MS = 60_000L") && !pm.contains("/proc/"))
        val act = source("geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt")
        assertTrue("it runs with the CPU meter: started when the app comes to the front, stopped when it goes", act.contains("CpuMeter.start(packageName); app.kestrel.browser.diag.ProcMem.start(applicationContext)") && act.contains("CpuMeter.stop(); app.kestrel.browser.diag.ProcMem.stop()"))
        assertTrue("its numbers join the live-diagnostics device facts", source("app/src/main/kotlin/app/kestrel/browser/diag/LastRun.kt").contains("ProcMem.numbers()"))
        assertTrue("the busy moments carry the system run queue", source("app/src/main/kotlin/app/kestrel/browser/diag/CpuMeter.kt").contains("/proc/loadavg") && source("app/src/main/kotlin/app/kestrel/browser/diag/CpuMeter.kt").contains("+ sysLoad()"))
    }

    /** Every Kotlin file under [dir] (from the repository root or from core/), comments taken out, as path to code: a guard must not trip on a sentence that explains why something is NOT used. */
    private fun codeUnder(dir: String): List<Pair<String, String>> {
        val root = listOf(dir, "../$dir").map { File(it) }.firstOrNull { it.isDirectory } ?: throw IllegalStateException("$dir not found (run from the repository root or core/)")
        return root.walkTopDown().filter { it.isFile && it.extension == "kt" }
            .map { f -> f.path to f.readText().replace(Regex("/\\*[\\s\\S]*?\\*/"), " ").replace(Regex("(?m)(^|\\s)//[^\\n]*"), " ") }.toList()
    }

    // YL1d (owner request 2026-12-03, research/YTLITE_SAME_TABLET_2026-12-03.md): YT Lite measured two things on THIS tablet that must not be undone by a later edit.
    // (1) A TextureView picture made the GPU redraw the whole window for every video frame: 17 times the window frames and 31 times the slow ones of the same film on a SurfaceView (the screen composes a SurfaceView as its own layer).
    // (2) Asking MediaCodec for asynchronous queueing gained nothing here (0.0 % dropped frames both ways); Media3 itself turns it on only from Android 12. Both stay out until a tablet run says otherwise.
    @Test fun yl1dTheFilmStaysOnASurfaceViewAndTheCodecIsNeverForcedIntoAsynchronousQueueing() {
        assertTrue("the guard really reads the app code, not an empty folder", codeUnder("app/src/main").size > 20 && codeUnder("geckoapp/src/main").size > 20)
        for (dir in listOf("app/src/main", "app/src/webview", "geckoapp/src/main")) {
            val files = codeUnder(dir)
            assertTrue("$dir has Kotlin files to read", files.isNotEmpty())
            for ((path, code) in files) {
                // TV1 (owner 2026-12-04: a TextureView is clearly sharper on his tablet): a TextureView exists in ONE file, PictureSurface, which only core's frame-rate rule or the owner's switch can reach; the whole engine view never moves to one
                // YL3: the own renderer's two files only TALK about it in their comments (they draw on a SurfaceView's surface through EGL); they may not make or bind one
                // ATV2e: the video lab NAMES the paths it measures; it reaches a TextureView only through PictureSurface (the forced mode), never makes or binds one itself
                if (path.endsWith("GlPicture.kt") || path.endsWith("EvenRelease.kt") || path.endsWith("optimizer/VideoLab.kt")) assertFalse("$path makes or binds a TextureView", code.contains("TextureView(") || code.contains("setVideoTextureView"))
                else if (!path.endsWith("PictureSurface.kt")) assertFalse("$path uses TextureView: only web/PictureSurface may (it is gated by core VideoPicture: a 60 fps film on a TextureView made this GPU late on 97 % of the window frames, research/TV1_TEXTURE_VS_SURFACE.md)", code.contains("TextureView"))
                assertFalse("$path moves the engine view to a TextureView (BACKEND_TEXTURE_VIEW composites every pixel of the whole page twice; the owner's sharpness finding is about films only)", code.contains("BACKEND_TEXTURE_VIEW"))
                assertFalse("$path forces asynchronous MediaCodec queueing (measured no gain on this tablet, research/YTLITE_SAME_TABLET_2026-12-03.md; Media3 enables it by default only from API 31)", code.contains("forceEnableMediaCodecAsynchronousQueueing"))
            }
        }
        val ps = source("geckoapp/src/main/kotlin/app/kestrel/browser/web/PictureSurface.kt")
        assertTrue("a film starts on a SurfaceView and is swapped only by the core rule", ps.contains("var view: View = make(false)") && ps.contains("VideoPicture.useTexture(VideoPicture.plainMode(mode()), fps)") && ps.contains("val fps = p.videoFormat?.frameRate ?: return"))
        assertTrue("the full-screen player draws through PictureSurface and asks again when the frame rate is known", source("geckoapp/src/main/kotlin/app/kestrel/browser/NativePlayerActivity.kt").let { it.contains("pic.bind(p)") && it.contains("pic.choose(p)") && !it.contains("setVideoSurfaceView") })
        assertTrue("the inline player draws through PictureSurface and asks again when the frame rate is known", source("geckoapp/src/main/kotlin/app/kestrel/browser/web/InlinePlayer.kt").let { it.contains("pic.bind(p)") && it.contains("pic.choose(p)") && !it.contains("setVideoSurfaceView") })
        assertTrue("Automatic never gives a TextureView to a film above 30 fps or of unknown rate, and the owner's choice is a setting that defaults to Automatic", source("core/src/main/kotlin/app/kestrel/core/media/VideoPicture.kt").contains("else -> frameRate > 0f && frameRate <= MAX_SHARP_FPS") && source("app/src/main/kotlin/app/kestrel/browser/data/Prefs.kt").contains("sp.getInt(\"vid_picture\", 0)"))
    }

    // YL3 (owner 2026-12-05) made the own renderer (ported from YT Lite 1.15.0) an opt-in fourth picture choice. ATV2f (owner 2026-12-12, TASKS.md ATV2f, supersedes YL3's "never Automatic"): "Textureview looks better on this tablet,
    // but it is probably better to use surfaceview but force opengl rendering": Automatic now tries it FIRST where it can be used. It must stay reachable only through PictureSurface, an app stop inside it must make
    // Automatic give it up for good on this install (a flag the owner's explicit choice clears), and the film's stock renderers factory must stay untouched when it is not wanted.
    @Test fun atv2fAutomaticTriesTheOwnRendererFirstAndGivesItUpForGoodAfterAnAppStop() {
        val vp = source("core/src/main/kotlin/app/kestrel/core/media/VideoPicture.kt")
        assertTrue("the choice OWN, and Automatic unless it gave up, give the own renderer, both only where it can be used", vp.contains("fun useOwn(mode: Int, ownPossible: Boolean, gaveUp: Boolean = false): Boolean = when (mode) { OWN -> ownPossible; AUTO -> ownPossible && !gaveUp; else -> false }"))
        val pr = source("app/src/main/kotlin/app/kestrel/browser/data/Prefs.kt")
        assertTrue("the pref default stays Automatic and the give-up flag starts off", pr.contains("sp.getInt(\"vid_picture\", 0)") && pr.contains("bool(\"vid_own_gave_up\", false)"))
        val ps = source("geckoapp/src/main/kotlin/app/kestrel/browser/web/PictureSurface.kt")
        assertTrue("PictureSurface starts it only through the core rule with the give-up flag, behind the marker check, and records the app stop", ps.contains("VideoPicture.useOwn(mode(), dir != null && !glBroken && Build.VERSION.SDK_INT <= VideoPicture.OWN_MAX_SDK, gaveUp())") && ps.contains("GlPicture.crashedBefore(d)") && ps.contains("modeReset()"))
        assertTrue("the first view is always a SurfaceView, so Automatic can start the own renderer before the frame rate is known", ps.contains("var view: View = make(false)") && ps.contains("val v = view as? SurfaceView ?: return false"))
        assertTrue("a failure puts the film on the plain SurfaceView", ps.contains("private fun glFailed") && ps.contains("setVideoSurfaceView(sv)"))
        for (path in listOf("geckoapp/src/main/kotlin/app/kestrel/browser/NativePlayerActivity.kt", "geckoapp/src/main/kotlin/app/kestrel/browser/web/InlinePlayer.kt")) {
            val c = source(path)
            assertTrue("$path: an app stop inside the renderer sets the give-up flag (and an explicit OWN choice goes back to Automatic), and the flag is read for every film", c.contains("pp.vidOwnGaveUp = true; if (pp.videoPicture == app.kestrel.core.media.VideoPicture.OWN) pp.videoPicture = app.kestrel.core.media.VideoPicture.AUTO") && c.contains(".vidOwnGaveUp }"))
        }
        assertTrue("picking the own renderer by hand in Settings clears the give-up flag", source("app/src/main/kotlin/app/kestrel/browser/ui/SettingsView.kt").contains("if (it == app.kestrel.core.media.VideoPicture.OWN) prefs.vidOwnGaveUp = false"))
        for ((path, code) in codeUnder("app/src/main") + codeUnder("geckoapp/src/main")) {
            if (path.endsWith("GlPicture.kt") || path.endsWith("PictureSurface.kt")) continue
            assertFalse("$path makes the own renderer: only web/PictureSurface may", code.contains("GlPicture("))
        }
        val pf = source("geckoapp/src/main/kotlin/app/kestrel/browser/web/PlayerFactory.kt")
        assertTrue("without a PictureSurface (or when it says no) the codec factory is the stock one", pf.contains("if (pic == null) DefaultRenderersFactory(ctx)") && pf.contains("pic.pacing(stock) ?: stock"))
        assertTrue("both players give PlayerFactory their picture surface and let the renderer go before the player", source("geckoapp/src/main/kotlin/app/kestrel/browser/NativePlayerActivity.kt").let { it.contains("PlayerFactory.create(this, url, headerLines, pic)") && it.contains("pic.release()") } &&
            source("geckoapp/src/main/kotlin/app/kestrel/browser/web/InlinePlayer.kt").let { it.contains("PlayerFactory.create(context, url, headerLines, pic)") && it.contains("pic.release()") })
        val gl = source("geckoapp/src/main/kotlin/app/kestrel/browser/web/GlPicture.kt")
        assertTrue("the renderer keeps its marker file around the risky moments and its failure counter", gl.contains("glpicture.trying") && gl.contains("FAILS_MAX = 3") && gl.contains("fun crashedBefore"))
    }

    // YL2 (owner request 2026-12-03: "if anything has been learned since the last kestrel browser update which can improve the browser in any way, implement it"; research/YTLITE_SAME_TABLET_2026-12-03.md sections 8 to 12).
    // (1) The engine's own accessibility is switched off by ONE preference, written by ONE place, from ONE rule the JVM tests run (core PageA11y), behind a start guard that gives up by itself.
    @Test fun yl2PageAccessibilityIsOnePreferenceFromOneRuleBehindAGuardThatGivesUp() {
        val gp = source("geckoapp/src/main/kotlin/app/kestrel/browser/GeckoPrefs.kt")
        assertTrue("the preference is the one the research note names, written in the form tools/check-gecko-prefs.sh reads", gp.contains("append(\"  accessibility.force_disabled: 1\\n\")") && app.kestrel.core.a11y.PageA11y.PREF == "accessibility.force_disabled")
        assertTrue("the rule is core PageA11y.forceOff and the safety net is PageA11y.atStart; AX1c: Automatic does not ask which services are on (GeckoView follows Android's accessibility state live, so a service switched on after the start would otherwise start the engine's accessibility)",
            gp.contains("PageA11y.forceOff(p.a11yMode, q.screenReader)") && !gp.contains("forceOff(p.a11yMode, q.anyOn") && gp.contains("PageA11y.atStart(want, markLeft = p.a11yStart != 0L"))
        val ge = source("geckoapp/src/main/kotlin/app/kestrel/browser/GeckoEngine.kt")
        assertTrue("the guard runs once per process, at the REAL engine start, before the config file is written", gp.contains("fun a11yEngineStarting(ctx: Context, p: app.kestrel.browser.data.Prefs)") && gp.contains("if (a11yGuarded) return") &&
            ge.indexOf("GeckoPrefs.a11yEngineStarting(ctx, prefs)") in 1 until ge.indexOf(".configFilePath(GeckoPrefs.writeConfig(ctx))"))
        assertFalse("a process that never starts the engine (a background job, the config warm-up on every start) must not set the start mark or count as a start that did not settle",
            gp.contains("guardA11y(") || body(gp, "@Synchronized fun writeConfig").contains("a11yEngineStarting") || body(ge, "fun prewarmConfig(ctx: Context)").contains("a11yEngineStarting"))
        assertTrue("the preference is written only from the guarded decision, and a run of the optimizer does not trip the guard between two steps", gp.contains("a11yLines(a11yForceOff)") && gp.contains("if (plan.gaveUp)") &&
            source("geckoapp/src/main/kotlin/app/kestrel/browser/optimizer/OptimizerApply.kt").contains("p.a11yStart = 0L; p.a11yFails = 0L"))
        for (dir in listOf("app/src/main", "app/src/webview", "geckoapp/src/main")) for ((path, code) in codeUnder(dir)) {
            if (!path.endsWith("GeckoPrefs.kt") && !path.endsWith("GeckoEngine.kt"))
                assertFalse("$path names the accessibility preference: only GeckoPrefs writes it (GeckoEngine only reads it back)", code.contains("force_disabled"))
            assertFalse("$path forces the engine's accessibility on or off through GeckoView's own switch", code.contains("setForceEnabled(") || code.contains("SessionAccessibility.Settings"))
        }
        val act = source("geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt")
        assertEquals("the start mark is taken away at the same moment as the hardware drawing trial's", app.kestrel.core.gfx.DrawTrial.STABLE_MS, app.kestrel.core.a11y.PageA11y.STABLE_MS)
        assertTrue("a steady start takes the accessibility mark away and a new screen reader is told about", act.contains("prefs.a11yStart != 0L) { prefs.a11yStart = 0L; prefs.a11yFails = 0L") && act.contains("A screen reader is on: close Kestrel"))
        assertTrue("AX1c: on a cold start the engine decides AFTER onStart, so the watch starts again once the runtime is ready (alpha125 began only at the next onStart); a helper service flipping is logged as a count, never a name",
            act.contains("if (ProcessLife.uiVisible) watchScreenReader(true)") && act.contains("addAccessibilityStateChangeListener(a11yStateWatch)") && act.contains("if (++a11yFlips <= 6)") &&
                act.indexOf("Health.log(\"engine\", \"runtime-ready\")") in 1 until act.indexOf("if (ProcessLife.uiVisible) watchScreenReader(true)"))
        assertTrue("the choice is automatic by default and is in a backup", source("app/src/main/kotlin/app/kestrel/browser/data/Prefs.kt").contains("sp.getInt(\"a11y_mode\", 0)") && source("app/src/main/kotlin/app/kestrel/browser/data/BackupManager.kt").contains("Spec(\"a11y_mode\", T.INT, 0, 2)"))
        assertTrue("the engine's state rides in every upload as a word", source("app/src/main/kotlin/app/kestrel/browser/diag/LiveDiag.kt").contains("out[\"a11y_engine\"] = it"))
    }

    // (2) The clock readings at scroll starts are evidence only; the experiment behind them is OFF by default, runs at the lowest priority, is bounded, asks about battery saver and heat OFF the screen thread, and never runs while the app is away.
    @Test fun yl2TheScrollExperimentIsOffByDefaultLowestPriorityBoundedAndNeverOnTheScreenThread() {
        assertTrue("off by default and in a backup", source("app/src/main/kotlin/app/kestrel/browser/data/Prefs.kt").contains("bool(\"lab_boost\", false)") && source("app/src/main/kotlin/app/kestrel/browser/data/BackupManager.kt").contains("Spec(\"lab_boost\", T.BOOL)"))
        val sb = source("geckoapp/src/main/kotlin/app/kestrel/browser/ScrollBoost.kt")
        assertTrue("no thread starts unless the switch is on", sb.indexOf("if (!experiment) return") in 1 until sb.indexOf("start(ctx.applicationContext)"))
        assertTrue("lowest priority, a daemon thread, a failed start swallowed and counted", sb.contains("Process.THREAD_PRIORITY_LOWEST") && sb.contains("t.isDaemon = true") && sb.contains("scrollboost.startFailed"))
        assertTrue("battery saver and heat are asked inside the thread, never on the screen thread", sb.indexOf("pm?.isPowerSaveMode") > sb.indexOf("private fun spin("))
        assertTrue("the thread's work is bounded by the core rule (cap, glide, constraint)", sb.contains("ScrollBoostRule.wanted(on, now, since, down, lastActive, constrained)") && app.kestrel.core.perf.ScrollBoostRule.CAP_MS <= 60_000L)
        val act = source("geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt")
        assertTrue("it is stopped when the app leaves the screen, and the finger lifting is told to it", act.contains("ScrollBoost.stop()") && act.contains("ScrollBoost.fingerUp()"))
        assertTrue("nothing is recorded while a private tab is in front", act.contains("ScrollBoost.dragStarted(applicationContext, prefs.labBoost, current?.isPrivateTab == true)") && sb.contains("if (!privateTab) ScrollClocks.scrollStarted(experiment, now)"))
        assertTrue("the readings are rate-limited and bounded", sb.contains("MIN_GAP_MS = 4_000L") && sb.contains("MAX_SAMPLES = 80"))
    }

    /** VF2d-4c (owner 2026-12-04: "I think the notification which keeps pages alive in memory kept kestrel from restarting"): the drawing choice is read once per process, so Settings says what runs and restarts for real. */
    @Test fun theDrawingChoiceHasARealRestartButton() {
        val engine = source("geckoapp/src/main/kotlin/app/kestrel/browser/GeckoEngine.kt")
        assertTrue("the mode is noted once, after the config was written and right before the runtime is created", engine.indexOf("GeckoPrefs.writeConfig(ctx)") in 1 until engine.indexOf("GeckoPrefs.noteEngineStarted(prefs)") && engine.indexOf("GeckoPrefs.noteEngineStarted(prefs)") in 1 until engine.indexOf("GeckoRuntime.create(EngineTrimGate.install(ctx), settings)"))
        val gp = source("geckoapp/src/main/kotlin/app/kestrel/browser/GeckoPrefs.kt")
        assertTrue("only the first start of a process sets it (a later create cannot move what the engine really read)", gp.contains("if (startedMode == null) { startedMode = app.kestrel.core.gfx.DrawGuard.mode(p.labSoft, p.drawTrial); startedOnly = startOnly(p) }"))
        val ui = source("app/src/main/kotlin/app/kestrel/browser/ui/SettingsView.kt")
        assertTrue("Settings shows the running drawing mode", ui.contains("DrawGuard.runningNote(drawRunning, prefs.labSoft, prefs.drawTrial)"))
        assertTrue("one restart bar under the list (not inside it), shown only while a start-only switch has changed, refreshed after every rebuild and every switch (VF2e-1)", ui.contains("addView(restartBar,") && ui.contains("val names = l.restartWaiting()") && ui.contains("label(ctx, \"Restart Kestrel now\"") && ui.contains("row.setOnClickListener { l.restartNow() }") && ui.contains("fun rebuild() {\n        refreshRestartBar()") && ui.contains("l.prefsChanged(); refreshRestartBar()"))
        assertTrue("no start-only subtitle still sends the person to the recent-apps list", !ui.contains("close it from the recent-apps list"))
        val gp2 = source("geckoapp/src/main/kotlin/app/kestrel/browser/GeckoPrefs.kt")
        val startOnly = gp2.substringAfter("internal fun startOnly(").substringBefore("@Volatile private var startedOnly")
        assertTrue("the start-only list holds the draw choice and the experiments the engine reads once, not the ones that also apply live", listOf("How pages are drawn", "p.labFps30", "p.labDither", "p.labBytecode", "p.labGcPar", "p.optPrefs").all { startOnly.contains(it) } && !startOnly.contains("labBuffer") && !startOnly.contains("labFontDelay") && !startOnly.contains("labSpec") && !startOnly.contains("labDnsPrefetch"))
        assertTrue("the snapshot is taken once, with the mode", gp2.contains("startedOnly = startOnly(p)") && source("geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt").contains("override fun restartWaiting() = GeckoPrefs.changedSinceStart(prefs)"))
        val act = source("geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt")
        assertTrue("the Settings button restarts through the one restart function (DSW1a)", act.substringAfter("override fun restartNow()").substringBefore("override fun closeSettings()").contains("restartKestrel("))
        val fn = act.substringAfter("private fun restartKestrel(").substringBefore("private var selfSwitchShowing")
        assertTrue("the tabs are saved first, the keep-ready hold is ended and the whole process restarts into the browser", fn.indexOf("saveSessionNow()") in 1 until fn.indexOf("ProcessRestart.restartInto(") && fn.contains("KeepReadyService.stop(") && fn.contains("MainActivity::class.java"))
        assertTrue("a private tab's state is never asked for", fn.contains("current?.takeIf { !it.isPrivateTab }"))
        assertTrue("the person's own restart has its own wording in the way-back notification", source("geckoapp/src/main/kotlin/app/kestrel/browser/optimizer/ProcessRestart.kt").contains("setContentTitle(\"\$who is restarting Kestrel\")"))
    }

    /** AI Hub audit 2026-12-14: the small fixes of that audit stay in place (session file, private counters, close-all order, keyboard poll, restart bar). */
    @Test fun auditFixesOfTheAiHubStayInPlace() {
        val act = source("geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt")
        val save = body(act, "internal fun saveSessionNow() {")
        assertTrue("with only private tabs left the session file is deleted, not left listing closed regular tabs", save.contains("if (!sessionRestored) return") && save.contains("if (keep.isEmpty()) {") && save.contains("f0.delete()"))
        assertTrue("a private tab's blocked count is never added to the saved total", body(act, "private fun flushCounters() {").contains("if (!t.isPrivateTab) n += c"))
        assertTrue("both close-all paths close the tab in front last, through doCloseTab", act.contains(".sortedBy { it === current }) doCloseTab(t)") && act.contains("M.CLOSE_ALL -> { for (x in tabs.toList().sortedBy { it === current }) doCloseTab(x) }"))
        assertTrue("the keyboard poll stops when the app is left and restarts once on return", act.contains("tidyRunnable, typingTick, suggestLater, askGoogle)) Io.main.removeCallbacks(r)") && act.contains("if (kbWatching) { Io.main.removeCallbacks(typingTick); Io.main.post(typingTick) }"))
        assertTrue("the restore waits for a live screen", act.contains("if (!isFinishing && !isDestroyed) restore(session, savedInstanceState, launch, states, selThumb)"))
        val gp = source("geckoapp/src/main/kotlin/app/kestrel/browser/GeckoPrefs.kt").substringAfter("internal fun startOnly(").substringBefore("@Volatile private var startedOnly")
        assertTrue("the two download switches are read once per process, so a change shows the restart bar", gp.contains("\"Downloads at the same time\"") && gp.contains("\"Connections per download\""))
        val eng = source("geckoapp/src/main/kotlin/app/kestrel/browser/GeckoEngine.kt")
        assertTrue("Block fingerprinting drives the engine for normal tabs (default ON in Prefs), private tabs stay on, and the setter runs only when the value changed", eng.contains("setFingerprintingProtection(prefs.shieldFingerprint)") && eng.contains("if (prefs.shieldFingerprint != fppApplied)") && eng.contains("setFingerprintingProtectionPrivateBrowsing(true)") && source("app/src/main/kotlin/app/kestrel/browser/data/Prefs.kt").contains("bool(\"sh_fp\", true)"))
        assertTrue("the switches that do nothing in Kestrel G are hidden there", source("geckoapp/src/main/kotlin/app/kestrel/browser/GeckoApp.kt").contains("Flavor.shieldsEngineWide = true") && source("app/src/main/kotlin/app/kestrel/browser/ui/ShieldsPanel.kt").contains("if (app.kestrel.browser.Flavor.shieldsEngineWide) null else Spec(ShieldFlag.COOKIES") && source("app/src/main/kotlin/app/kestrel/browser/ui/SettingsView.kt").contains("if (!app.kestrel.browser.Flavor.shieldsEngineWide) toggle(\"Block cross-site cookies\""))
        assertTrue("the selected tab card is swiped through its clickable card", source("app/src/main/kotlin/app/kestrel/browser/ui/TabGrid.kt").contains("outer.setOnTouchListener(SwipeToClose(ctx, wrap)"))
    }

    /** VF2g (owner 2026-12-05: the film site lags with no film started, an ordinary page does not): the "Lighter motion (experiment)" switch reaches the page and nothing else, and is off by default. */
    @Test fun lighterMotionIsAnOffByDefaultCssSwitchOnly() {
        val prefs = source("app/src/main/kotlin/app/kestrel/browser/data/Prefs.kt")
        assertTrue("off by default", prefs.contains("var lightMotion: Boolean get() = bool(\"light_motion\", false)"))
        val bridge = source("geckoapp/src/main/kotlin/app/kestrel/browser/web/ShieldsBridge.kt")
        assertTrue("flag 8192 follows only that switch", bridge.contains("(if (prefs().lightMotion) 8192 else 0)"))
        val bg = source("geckoapp/src/main/assets/kestrel-shields/background.js")
        assertTrue("the guard answer carries it, closed until the app has answered", bg.contains("lm: told && (f & 8192) !== 0"))
        val content = source("geckoapp/src/main/assets/kestrel-shields/content.js")
        val fn = content.substringAfter("function lighten() {").substringBefore("browser.runtime.sendMessage({ k: 'guard'")
        assertTrue("it is a style rule only: durations of one millisecond so transitionend and animationend still fire, no display, visibility or opacity rule, no script", fn.contains("transition-duration:1ms!important") && fn.contains("animation-duration:1ms!important") && !fn.contains("display:") && !fn.contains("visibility:") && !fn.contains("opacity:") && !fn.contains("Element.prototype"))
        assertTrue("and runs only when the answer says so", content.contains("if (r && r.lm === true) lighten();"))
        val ui = source("app/src/main/kotlin/app/kestrel/browser/ui/SettingsView.kt")
        assertTrue("the switch is in Settings and says it is an experiment", ui.contains("toggle(\"Lighter motion (experiment)\"") && ui.contains("prefs.lightMotion = it"))
    }

    // DX1b (owner 2026-12-06: "see if anything can be improved or made faster"): Google results are 29 % of the page loads; the lighter "Web" view is an OPT-IN experiment, never a silent change to the owner's Google search.
    @Test fun lighterGoogleResultsAreAnOffByDefaultSwitchThatOnlyTouchesTheGoogleTemplate() {
        val prefs = source("app/src/main/kotlin/app/kestrel/browser/data/Prefs.kt")
        assertTrue("off by default", prefs.contains("var googleLite: Boolean get() = bool(\"google_lite\", false)"))
        assertTrue("the search template is the ONE place the rule is applied, through the pure core rule", prefs.contains("app.kestrel.core.url.SearchLite.template(it.id, it.template, googleLite)"))
        assertTrue("the engine list is unchanged: Google stays the first and default engine", prefs.contains("SearchEngine(\"google\", \"Google\", \"https://www.google.com/search?q=%s\")"))
        val ui = source("app/src/main/kotlin/app/kestrel/browser/ui/SettingsView.kt")
        assertTrue("the switch is in Settings > Search and says it is an experiment", ui.contains("toggle(\"Lighter Google results (experiment)\"") && ui.contains("prefs.googleLite = it"))
        val rule = source("core/src/main/kotlin/app/kestrel/core/url/SearchLite.kt")
        assertTrue("only the Google engine is ever changed", rule.contains("if (!on || engineId != \"google\") return template"))
        val digest = source("tools/diag_digest.py")
        assertTrue("the digest A/B watches the switch", digest.contains("'google_lite'"))
    }

    @Test fun spd1bTheFilterEngineIsNotLoadedForAJobOnlyProcessStart() {
        // SPD1b (research/REVIEW_2026-11-21_SPEED.md SP5): the daily jobs start the process through GeckoApp.onCreate; loading the 6.8 MB list there cost seconds of CPU for nothing
        val app = source("geckoapp/src/main/kotlin/app/kestrel/browser/GeckoApp.kt")
        assertFalse("GeckoApp does not load the filter engine", app.contains("Engine.start("))
        assertFalse("GeckoApp does not warm the engine config", app.contains("prewarmConfig("))
        val actSrc = source("geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt")
        val create = body(actSrc, "override fun onCreate(savedInstanceState: Bundle?)")
        val early = body(actSrc, "private fun startEarlyThreads() {")      // UPD1 moved the two calls into one helper (the "Finishing the update" wait starts neither)
        assertTrue("the browser starts the engine and warms the config", early.contains("Engine.start(this)") && early.contains("GeckoEngine.prewarmConfig(this)"))
        assertTrue("... before super.onCreate on every ordinary start", create.indexOf("if (!waitForInstall) startEarlyThreads()") in 0 until create.indexOf("super.onCreate("))
        val upd = source("app/src/main/kotlin/app/kestrel/browser/shield/FilterUpdater.kt")
        assertTrue("a compile in a job-only process loads the active set first (sanity check needs its counts)", upd.contains("Engine.peek() ?: Engine.awaitLoaded(ctx,"))
    }

    @Test fun spd1cTheHomeBackdropMaskIsBuiltOnlyWhenHomeIsShown() {
        // SPD1c (research/REVIEW_2026-11-21_SPEED.md SP4): attaching the GONE Home view at every cold start must not start the mask thread
        val neon = source("app/src/main/kotlin/app/kestrel/browser/ui/Neon.kt")
        val backdrop = neon.substring(neon.indexOf("class HomeBackdrop("), neon.indexOf("object Wisps"))
        assertFalse("no work at attach time", backdrop.contains("override fun onAttachedToWindow()"))
        assertTrue("the mask starts when the view is really visible", body(backdrop, "override fun onVisibilityAggregated(isVisible: Boolean)").contains("if (isVisible) ensureMask()"))
        assertTrue("the mask is kept for the process", neon.contains("Wisps.cached = m"))
    }
    @Test fun cpf1TwoPageProcessesUnlessThePersonChoseOne() {
        // CPF1 F2 (owner 2026-12-13: "At times the entire browser stopped responding ... it stopped drawing pages like proton"; research/CPF1_CLAUDE_PROTON_FREEZE.md): one page process for every tab let claude.ai's load freeze Proton
        val gp = source("geckoapp/src/main/kotlin/app/kestrel/browser/GeckoPrefs.kt")
        val lines = body(gp, "internal fun pageProcLines(choice: Int): List<String> = buildList {")
        assertTrue("Two = the engine may use two page processes and starts no idle spare; One = no line (gecko-prefs.txt keeps 1)", lines.contains("if (choice != 1) { add(\"dom.ipc.processCount=2\"); add(\"dom.ipc.processPrelaunch.enabled=false\") }"))
        assertTrue("the engine's own file still says 1 for the One choice", source("geckoapp/src/main/assets/gecko-prefs.txt").contains("dom.ipc.processCount = 1"))
        val over = gp.substringAfter("internal fun labOverrides(").substringBefore("internal fun drawLines(")
        assertTrue("the lines are engine overrides", over.contains("addAll(pageProcLines(p.pageProcs))"))
        assertTrue("... written BEFORE the Auto-tune lines, so a run that tests the process count still decides it", over.indexOf("pageProcLines") in 0 until over.indexOf("OptimizerApply.parseEngine"))
        assertTrue("a change waits for a real restart: the restart bar knows it", gp.contains("\"Page processes\" to p.pageProcs.toString()"))
        val prefs = source("app/src/main/kotlin/app/kestrel/browser/data/Prefs.kt")
        assertTrue("default Two (0)", prefs.contains("sp.getInt(\"page_procs\", 0)"))
        val settings = source("app/src/main/kotlin/app/kestrel/browser/ui/SettingsView.kt")
        assertTrue("Settings > Appearance offers the choice in the Gecko build only", settings.contains("if (app.kestrel.browser.Flavor.hasPageProcs) {") && settings.contains("choice(\"Page processes\""))
        assertTrue("the Gecko build switches the choice on", source("geckoapp/src/main/kotlin/app/kestrel/browser/GeckoApp.kt").contains("Flavor.hasPageProcs = true"))
        val mem = source("app/src/main/kotlin/app/kestrel/browser/diag/ProcMem.kt")
        assertTrue("two page processes are added up, not the last one read", mem.contains("now.merge(n, mb) { a, b -> a + b }") && mem.contains("out[\"tabProcs\"]"))
        assertTrue("the pref name is checked against the real engine in CI", source("geckoapp/src/main/assets/gecko-prefs.txt").contains("dom.ipc.processCount") && source("tools/check-gecko-prefs.sh").contains("GeckoPrefs.kt"))
    }

    // ---- LDR2 (owner 2026-12-29: "Review the newest kestrel browser diagnostics"; research/LDR2_DIAG_REVIEW_2026-12-29.md)
    @Test fun ldr2ASignInMayPassTheGuardButNeverAHostTheAdListsName() {
        val act = source("geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt")
        val popup = act.substringAfter("internal fun judgePopup(").substringBefore("internal fun errorChanged(")
        assertTrue("a new window: a listed ad host that calls itself a sign-in page is still an ad host", popup.contains("SignIn.isPage(uri, to) && !listedAdHost("))
        val jump = act.substringAfter("internal fun judgeJump(").substringBefore("private fun listedAdHost(")
        assertTrue("a jump of the tab: the same", jump.contains("val signIn = cross && !listed &&"))
        val load = source("geckoapp/src/main/kotlin/app/kestrel/browser/web/TabDelegates.kt").substringAfter("private fun decideLoad(").substringBefore("override fun onNewSession(")
        assertTrue("a new window whose address is changed never takes the place of the page that opened it", load.contains("if (prep.url != url && request.target == NavigationDelegate.TARGET_WINDOW_CURRENT) {"))
    }
}
