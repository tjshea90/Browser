package app.kestrel.browser.web

import app.kestrel.browser.diag.Health
import app.kestrel.browser.BrowserActivity
import app.kestrel.browser.shield.Shields
import app.kestrel.core.filter.Category
import app.kestrel.core.guard.JumpGuard
import app.kestrel.core.url.RedirectUnwrapper
import app.kestrel.core.url.UrlParts
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.ContentBlocking
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSession.ContentDelegate
import org.mozilla.geckoview.GeckoSession.NavigationDelegate
import org.mozilla.geckoview.GeckoSession.PermissionDelegate
import org.mozilla.geckoview.GeckoSession.ProgressDelegate
import org.mozilla.geckoview.SlowScriptResponse
import org.mozilla.geckoview.GeckoSession.PromptDelegate
import org.mozilla.geckoview.WebRequestError
import org.mozilla.geckoview.WebResponse

/**
 * Everything the Firefox engine tells us about ONE tab, translated into the shared [Tab] model, the shared native screens (error, prompts) and
 * Kestrel's own policies (HTTPS-first, tracking-parameter stripping, redirector unwrapping, malware pages, external links). The WebView build does
 * the same job in BrowserWebViewClient / BrowserChromeClient.
 */
class TabDelegates(private val a: BrowserActivity, private val tab: Tab) :
    NavigationDelegate, ProgressDelegate, ContentDelegate, PromptDelegate, PermissionDelegate, ContentBlocking.Delegate, org.mozilla.geckoview.MediaSession.Delegate {

    // ---- RX3-S1: the engine's media session says whether the page's video plays; the neon glow holds still while it does (BrowserActivity.updateNeonBusy)
    private fun media(e: app.kestrel.core.session.NeonRules.MediaEvent) { val now = app.kestrel.core.session.NeonRules.videoAfter(tab.gecko.videoPlaying, e); if (now != tab.gecko.videoPlaying) { tab.gecko.videoPlaying = now; a.videoStateChanged(tab) } }
    override fun onActivated(session: GeckoSession, mediaSession: org.mozilla.geckoview.MediaSession) { tab.gecko.mediaSession = mediaSession; media(app.kestrel.core.session.NeonRules.MediaEvent.ACTIVATED) } // ROT1: kept so the app can pause it while the screen turns
    override fun onPlay(session: GeckoSession, mediaSession: org.mozilla.geckoview.MediaSession) { tab.gecko.mediaSession = mediaSession; media(app.kestrel.core.session.NeonRules.MediaEvent.PLAY) }
    override fun onPause(session: GeckoSession, mediaSession: org.mozilla.geckoview.MediaSession) = media(app.kestrel.core.session.NeonRules.MediaEvent.PAUSE)
    override fun onStop(session: GeckoSession, mediaSession: org.mozilla.geckoview.MediaSession) = media(app.kestrel.core.session.NeonRules.MediaEvent.STOP)
    override fun onDeactivated(session: GeckoSession, mediaSession: org.mozilla.geckoview.MediaSession) { tab.gecko.mediaSession = null; media(app.kestrel.core.session.NeonRules.MediaEvent.DEACTIVATED) }


    private val allow = AllowOrDeny.ALLOW
    private val deny = AllowOrDeny.DENY

    // ------------------------------------------------------------------ navigation

    override fun onLocationChange(session: GeckoSession, url: String?, perms: MutableList<PermissionDelegate.ContentPermission>, hasUserGesture: Boolean) {
        // Only COMMITTED pages reach the address bar. Engine-internal pages (about:neterror, our blank error backdrop) never do.
        if (url == null || url.startsWith("about:") || url.startsWith("data:")) return
        tab.url = url
        a.pageAddressChanged(tab, url)   // the film inside the page ends when the address changes without a page load (pushState / #link)
        a.backLocated(url) // RX3-BK1: when the Back target's address was committed
        tab.pendingNav = null
        val host = UrlParts.hostOf(url)
        tab.topHost = host
        tab.mainUrl = url
        tab.gecko.locatedAt = android.os.SystemClock.uptimeMillis(); tab.gecko.landedUrl = url
        tab.shields = Shields.effective(a.prefs, host)
        // The upgraded page is up: a later flaky reload is a network problem, not "this site has no HTTPS".
        if (tab.error == null) { tab.upgradedFrom = null; tab.upgradedTo = null }
        a.pageLanded(tab)   // LV1
        a.tabChanged(tab)
    }

    override fun onCanGoBack(session: GeckoSession, canGoBack: Boolean) { tab.canGoBack = canGoBack; a.tabChanged(tab) }
    override fun onCanGoForward(session: GeckoSession, canGoForward: Boolean) { tab.canGoForward = canGoForward; a.tabChanged(tab) }

    override fun onLoadRequest(session: GeckoSession, request: NavigationDelegate.LoadRequest): GeckoResult<AllowOrDeny>? {
        val lower = request.uri.lowercase()
        val web = lower.startsWith("http://") || lower.startsWith("https://")
        if (web && request.target == NavigationDelegate.TARGET_WINDOW_CURRENT && a.pushedIn(tab, request.uri, request.triggerUri, request.isDirectNavigation, request.isRedirect)) return GeckoResult.fromValue(deny)      // LV1
        // Pop-up and forced-redirect guard. A window nobody tapped for, or a tab jump to another site right after a tap that was not on a link to it, is refused BEFORE it starts
        // (nothing of the page's state is disturbed). The tap report comes through the extension and can arrive a moment after this request: the jump then waits for it, at most JumpGuard.WAIT_MS.
        if (web && request.target == NavigationDelegate.TARGET_WINDOW_NEW) {
            when (a.judgePopup(tab, request.uri)) {
                app.kestrel.core.guard.PopupGuard.Verdict.STOP -> { app.kestrel.browser.diag.Health.log("guard", "app-wall", "stopped a new window to ${if (tab.isPrivateTab) "private tab" else (app.kestrel.core.url.UrlParts.hostOf(request.uri) ?: "?")}"); a.onPopupBlocked(tab.url, tab.account, "open", request.uri); return GeckoResult.fromValue(deny) }
                app.kestrel.core.guard.PopupGuard.Verdict.WAIT -> return waitForPopupTap(session, request)
                app.kestrel.core.guard.PopupGuard.Verdict.ALLOW -> {}
            }
        }
        if (web && request.target == NavigationDelegate.TARGET_WINDOW_CURRENT && !request.isDirectNavigation && !request.isRedirect) {
            when (a.judgeJump(tab, request.uri)) {
                JumpGuard.Verdict.STOP -> { app.kestrel.browser.diag.Health.log("guard", "app-wall", "stopped a jump to ${if (tab.isPrivateTab) "private tab" else (app.kestrel.core.url.UrlParts.hostOf(request.uri) ?: "?")}"); a.onPopupBlocked(tab.url, tab.account, "redirect", request.uri); return GeckoResult.fromValue(deny) }
                JumpGuard.Verdict.WAIT -> return waitForTap(session, request)
                JumpGuard.Verdict.ALLOW -> {}
            }
        }
        return decideLoad(session, request)
    }

    /** RX3-G5: holds a NEW window until the tap report that would explain it has arrived (at most [app.kestrel.core.guard.PopupGuard.WAIT_MS]); no report by then = no evidence = the window is refused. */
    private fun waitForPopupTap(session: GeckoSession, request: NavigationDelegate.LoadRequest): GeckoResult<AllowOrDeny> {
        val result = GeckoResult<AllowOrDeny>()
        val started = android.os.SystemClock.uptimeMillis()
        val poll = object : Runnable {
            override fun run() {
                val v = a.judgePopup(tab, request.uri)
                val timedOut = android.os.SystemClock.uptimeMillis() - started >= app.kestrel.core.guard.PopupGuard.WAIT_MS
                when {
                    v == app.kestrel.core.guard.PopupGuard.Verdict.WAIT && !timedOut -> app.kestrel.browser.Io.main.postDelayed(this, 15)
                    v == app.kestrel.core.guard.PopupGuard.Verdict.ALLOW -> decideLoad(session, request).accept({ r -> result.complete(r) }, { _ -> result.complete(allow) })
                    else -> { app.kestrel.browser.diag.Health.log("guard", "app-wall", "stopped a new window to ${if (tab.isPrivateTab) "private tab" else (app.kestrel.core.url.UrlParts.hostOf(request.uri) ?: "?")} (no tap report in time)"); a.onPopupBlocked(tab.url, tab.account, "open", request.uri); result.complete(deny) }
                }
            }
        }
        app.kestrel.browser.Io.main.postDelayed(poll, 15)
        return result
    }

    /** Holds a navigation until the tap report that explains it has arrived (or [JumpGuard.WAIT_MS] passed), then applies the normal rules. */
    private fun waitForTap(session: GeckoSession, request: NavigationDelegate.LoadRequest): GeckoResult<AllowOrDeny> {
        val result = GeckoResult<AllowOrDeny>()
        val started = android.os.SystemClock.uptimeMillis()
        val poll = object : Runnable {
            override fun run() {
                val v = a.judgeJump(tab, request.uri)
                val timedOut = android.os.SystemClock.uptimeMillis() - started >= JumpGuard.WAIT_MS
                when {
                    v == JumpGuard.Verdict.STOP -> { a.onPopupBlocked(tab.url, tab.account, "redirect", request.uri); result.complete(deny) }
                    v == JumpGuard.Verdict.WAIT && !timedOut -> app.kestrel.browser.Io.main.postDelayed(this, 15)
                    else -> decideLoad(session, request).accept({ r -> result.complete(r) }, { _ -> result.complete(allow) }) // no evidence either way: the jump goes ahead
                }
            }
        }
        app.kestrel.browser.Io.main.postDelayed(poll, 15)
        return result
    }

    private fun decideLoad(session: GeckoSession, request: NavigationDelegate.LoadRequest): GeckoResult<AllowOrDeny> {
        val url = request.uri
        val lower = url.lowercase()
        if (lower.startsWith("http://") || lower.startsWith("https://")) {
            val host = UrlParts.hostOf(url)
            val s = Shields.effective(a.prefs, host)
            var next = url
            if (s.shieldsUp && s.blockAds) RedirectUnwrapper.unwrap(next)?.let { next = it }
            val prep = NavPolicy.prepare(a.prefs, next, tab)
            // LDR2: only for a load of THIS tab. A new window whose address is changed (a utm_ parameter taken out, http made https, a google.com/url wrapper opened) used to be refused and loaded in the tab that asked for it, in
            // place of its page (a letter's link took the mailbox away). It opens now, and the first load of the new tab comes through here again and is changed there.
            if (prep.url != url && request.target == NavigationDelegate.TARGET_WINDOW_CURRENT) {
                // A server answering https://x/ with a redirect back to http://x/ would loop forever (upgrade -> redirect -> upgrade ...).
                val up = tab.upgradedTo
                if (request.isRedirect && up != null && prep.upgradedFrom != null && UrlParts.hostOf(up) == host) { a.httpsUnavailable(tab, up); return GeckoResult.fromValue(deny) }
                tab.upgradedFrom = prep.upgradedFrom
                tab.upgradedTo = if (prep.upgradedFrom != null) prep.url else null
                if (prep.upgradedFrom != null) a.sec(tab, "https-upgraded", "host=${UrlParts.hostOf(prep.url) ?: "?"}")
                a.loadInTab(tab, prep.url)
                return GeckoResult.fromValue(deny)
            }
            if (request.target == NavigationDelegate.TARGET_WINDOW_CURRENT && a.dangerousDocument(tab, url)) return GeckoResult.fromValue(deny)
            if (request.target == NavigationDelegate.TARGET_WINDOW_CURRENT) { a.leavingPage(tab, url); a.noteMainFrame(tab, url); tab.gecko.loadRequestAt = android.os.SystemClock.uptimeMillis() }
            return GeckoResult.fromValue(allow)
        }
        // about:, blob:, data:, javascript:, view-source: and the engine's own schemes are the engine's business; everything else (mailto:,
        // tel:, intent:, market:, custom app schemes) is an external-app request that only a real tap may start.
        if (lower.startsWith("about:") || lower.startsWith("blob:") || lower.startsWith("data:") || lower.startsWith("javascript:") ||
            lower.startsWith("resource:") || lower.startsWith("moz-extension:") || lower.startsWith("view-source:")) return GeckoResult.fromValue(allow)
        a.externalLaunch(tab, url, request.hasUserGesture)
        return GeckoResult.fromValue(deny)
    }

    override fun onNewSession(session: GeckoSession, uri: String): GeckoResult<GeckoSession>? = GeckoResult.fromValue(a.newPopupSession(tab, uri))

    override fun onLoadError(session: GeckoSession, uri: String?, error: WebRequestError): GeckoResult<String>? {
        if (a.isCurrentTab(tab)) app.kestrel.browser.download.DownloadController.pageLoading(false) // AUD10 F12: a failed load no longer holds the downloads back (the error page's own start re-arms it)
        val failing = uri ?: tab.url
        val host = UrlParts.hostOf(failing) ?: ""
        tab.gecko.loadErrorAt = android.os.SystemClock.uptimeMillis()
        tab.loading = false
        tab.progress = 0
        when (error.code) {
            WebRequestError.ERROR_SECURITY_SSL, WebRequestError.ERROR_SECURITY_BAD_CERT, WebRequestError.ERROR_BAD_HSTS_CERT -> {
                a.sec(tab, "cert-error", "host=$host code=${error.code}")
                // Certificate problems: the engine's own page knows the details and implements "accept the risk" correctly; show it.
                val up = tab.upgradedTo
                if (up != null && UrlParts.hostOf(up) == host && a.httpsUnavailable(tab, up)) return GeckoResult.fromValue(BLANK)
                return null
            }
            WebRequestError.ERROR_HTTPS_ONLY -> tab.error = ErrorScreen.HttpsUnavailable(failing, host)
            WebRequestError.ERROR_SAFEBROWSING_MALWARE_URI, WebRequestError.ERROR_SAFEBROWSING_PHISHING_URI,
            WebRequestError.ERROR_SAFEBROWSING_HARMFUL_URI, WebRequestError.ERROR_SAFEBROWSING_UNWANTED_URI -> {
                if (!tab.isPrivateTab) { Health.count("safebrowsing.engineBlocks"); Health.log("page", "safebrowsing", "host=$host code=${error.code}") } // RX4-X3: the ENGINE's own protection said no (not Kestrel's list)
                tab.error = ErrorScreen.Dangerous(failing, host, Category.MALWARE)
            }
            WebRequestError.ERROR_CONTENT_CRASHED -> tab.error = ErrorScreen.Crashed(failing)
            else -> {
                val code = webViewCode(error.code)
                // https:// we chose ourselves did not work (and the hotspot itself is fine): fall back (UPGRADE) or ask (STRICT).
                val up = tab.upgradedTo
                if (tab.savedCopyOnce) { tab.savedCopyOnce = false; a.toast("No saved copy of this page") }
                else if (up != null && UrlParts.hostOf(up) == host && (code == ERROR_CONNECT || code == ERROR_TIMEOUT || code == ERROR_IO) &&
                    app.kestrel.browser.net.NetworkMonitor.state != app.kestrel.browser.net.NetworkMonitor.State.OFFLINE && a.httpsUnavailable(tab, up)) return GeckoResult.fromValue(BLANK)
                tab.error = ErrorScreen.Network(failing, code, "Firefox engine error ${error.code}")
            }
        }
        a.errorChanged(tab)
        return GeckoResult.fromValue(BLANK) // an empty page behind our native error screen
    }

    // ------------------------------------------------------------------ progress

    private var lastStartUrl = "" // the address of the load that started last: a new session first loads about:blank, and that load ending is not "the page is ready"

    override fun onPageStart(session: GeckoSession, url: String) {
        lastStartUrl = url
        tab.gecko.leftHome?.cover?.pageStarted()   // LV1
        tab.gecko.pageStartedAt = android.os.SystemClock.uptimeMillis(); tab.gecko.pageStartUrl = url // RX4-X2
        // NAV1: how long the next page took to START after the engine asked the app (a tap on a link): the part of "I tapped and nothing happened" that the app and the engine's own busy page cause. A number only; no address; nothing for a private tab.
        val asked = tab.gecko.loadRequestAt; tab.gecko.loadRequestAt = 0L
        if (asked != 0L && !tab.isPrivateTab) { val gap = tab.gecko.pageStartedAt - asked; if (gap in 0..20_000L) { Health.count("nav.askToStart"); Health.log("nav", "ask-to-start", "$gap ms") } }
        if (a.isCurrentTab(tab)) app.kestrel.browser.download.DownloadController.pageLoading(true) // downloads step aside while this page loads
        app.kestrel.browser.diag.PageTimes.start(tab, url, tab.isPrivateTab)
        app.kestrel.browser.PageProfiler.pageStarted(tab)                       // ND1d
        tab.loading = true
        tab.progress = maxOf(tab.progress, 5)
        tab.resetPageCounters()
        a.pageStarted(tab, url) // a new page: what the old one played is no longer on offer (VS2: unless it is the same page again)
        tab.dialogCount = 0
        tab.slowScriptAt = 0L
        tab.dialogsSuppressed = false
        // A new real navigation clears a previous error screen (but not the blank backdrop we load behind one).
        if (tab.error != null && !url.startsWith("data:") && !url.startsWith("about:")) { tab.error = null; a.errorChanged(tab) }
        a.tabChanged(tab)
    }

    override fun onPageStop(session: GeckoSession, success: Boolean) {
        // PERF12 (owner 2026-11-23: "see if anything can be improved"; the digest said 19 of 44 amazon and 15 of 37 google loads "failed"): a load that ends WITHOUT success and WITHOUT an engine load error was cut short
        // (a redirect hop, a tap on a result, Stop): it is said as `ok=false cut=1` and is not counted as a failed load by the live diagnostics (which then no longer advise "turn Shields off" for a tracking redirect).
        val cut = !success && tab.error == null && tab.gecko.loadErrorAt < tab.gecko.pageStartedAt
        val tookMs = app.kestrel.browser.diag.PageTimes.stop(tab, (0 until 4).sumOf { tab.blocked.get(it) }, success, cut)
        app.kestrel.browser.PageProfiler.pageStopped(a.applicationContext, tab)   // ND1d
        if (success && tookMs > 0L) tab.reloadMs = tookMs      // PERF24: what it costs to bring this tab back after it slept
        // NAV1: this is the engine's answer to the stop the APP made right before it asked for another page (address bar, Back, Forward): the page that ended is the one being LEFT. The page being asked for is
        // already on its way, so the screen keeps showing "loading" (no full progress line, no visit written for the new address, no curtain or preview ended early). A watchdog ends it if no page ever starts.
        // (LV1: a page opened from Home that began after the stop is not the one that was stopped: its end counts, or an empty answer would leave the cover up)
        if (app.kestrel.core.session.LeaveRule.isAnswerToOurStop(success, android.os.SystemClock.uptimeMillis() - tab.gecko.navStopAt) && !(tab.gecko.leftHome != null && tab.gecko.pageStartedAt > tab.gecko.navStopAt)) {
            if (tab.gecko.resting) { tab.loading = false; tab.progress = 0; a.tabChanged(tab) } else a.navStopAnswered(tab)      // LV1: behind Home no other page follows the stop
            return
        }
        tab.gecko.loadEndedAt = android.os.SystemClock.uptimeMillis()
        if (success && !lastStartUrl.startsWith("about:")) { tab.gecko.cut = app.kestrel.core.session.HomeRule.Cut.NONE; a.pageWhole(tab) }   // LV1: it was done before our stop reached it
        tab.loading = false
        tab.progress = 100
        tab.savedCopyOnce = false
        if (a.isCurrentTab(tab)) app.kestrel.browser.download.DownloadController.pageLoading(false)
        a.pageFinished(tab, !lastStartUrl.startsWith("about:"))
    }

    override fun onProgressChange(session: GeckoSession, progress: Int) {
        val before = tab.progress
        tab.progress = progress
        // the progress line is redrawn in steps of 3 %: a page load fires this many times, and each used to run the whole UI refresh
        if (progress >= 100 || progress <= 5 || progress < before || progress / 3 != before / 3) a.tabChanged(tab)
    }

    override fun onSessionStateChange(session: GeckoSession, sessionState: GeckoSession.SessionState) { tab.gecko.state = sessionState; a.stateFlushArrived(tab) }

    // ------------------------------------------------------------------ content

    override fun onTitleChange(session: GeckoSession, title: String?) { tab.title = title ?: ""; a.tabChanged(tab) }
    override fun onCloseRequest(session: GeckoSession) { a.closeTab(tab) }
    override fun onFullScreen(session: GeckoSession, fullScreen: Boolean) { a.fullScreenChanged(tab, fullScreen) }
    override fun onContextMenu(session: GeckoSession, screenX: Int, screenY: Int, element: ContentDelegate.ContextElement) { a.longPress(tab, element) }
    override fun onCrash(session: GeckoSession) { Health.log("gecko", "onCrash", Health.where(tab.isPrivateTab, tab.url, 80)); Health.count("gecko.crash"); a.sessionGone(tab, true); scrubCrashReports() }
    override fun onFirstComposite(session: GeckoSession) { if (a.isCurrentTab(tab)) { Health.log("gecko", "first-composite", a.sinceTrim()); Health.count("gecko.firstComposite"); a.curtainComposite(tab); a.switchComposite(tab); a.drawTrialComposited() } } // a repeat without a navigation = the compositor restarted
    override fun onPaintStatusReset(session: GeckoSession) { if (a.isCurrentTab(tab)) { Health.log("gecko", "paint-reset", a.sinceTrim()); Health.count("gecko.paintReset") } }
    override fun onFirstContentfulPaint(session: GeckoSession) { tab.gecko.painted = true; app.kestrel.browser.diag.PageTimes.paint(tab); a.firstPaint(tab) } // a page that is coming back after its process died: take the preview down
    override fun onKill(session: GeckoSession) {
        Health.log("gecko", "onKill", Health.where(tab.isPrivateTab, tab.url, 80)); Health.count("gecko.kill")
        // KR1: was the app away (the memory killer takes cached processes) and was the keep-ready service holding the process? The digest's KILLS section and the advisor read these.
        val away = !app.kestrel.browser.ProcessLife.uiVisible; val held = app.kestrel.browser.ProcessLife.keepReady
        Health.count(if (away) "gecko.kill.away" else "gecko.kill.front"); if (away && held) Health.count("gecko.kill.away.held")
        Health.log("gecko", if (away) "kill-away" else "kill-front", "held=$held")      // two event names: the live-diagnostics histogram (and so the advisor) counts event kinds
        a.sessionGone(tab, false); scrubCrashReports() }

    /** PV1: the engine writes its crash report a moment after the crash: a few seconds later its memory dump is deleted and its details are cut to the ones Diagnostics reads. */
    private fun scrubCrashReports() { val c = a.applicationContext; app.kestrel.browser.Io.main.postDelayed({ app.kestrel.browser.Io.exec { app.kestrel.browser.diag.CrashNote.scrubEngineReports(c) } }, 15_000L) }

    override fun onExternalResponse(session: GeckoSession, response: WebResponse) {
        val h = response.headers
        fun header(n: String): String? = h.entries.firstOrNull { it.key.equals(n, ignoreCase = true) }?.value
        val length = header("Content-Length")?.toLongOrNull() ?: -1L
        // The channel starts suspended and resumes on the first read: not reading costs no data. The download manager makes its own (Range-capable, resumable) request through the same
        // network stack, with the same cookies. PDL1: the engine's own stream is KEPT for a few minutes for the files that request cannot get (Proton Drive's service worker stream, a
        // blob: file: the second request gets the site's web page); the manager closes it unused when its own request works, and a declined question drops it.
        val address = app.kestrel.browser.net.HandedOver.offer(response, tab.isPrivateTab, tab.account)
        tab.gecko.handedAt = android.os.SystemClock.uptimeMillis()
        // PDF1: the log never said when a page handed a file over (82 uploads, no download line), so a statement that "just hung" could not be placed. Site name, type, size and how long the page waited; never the address; nothing for a private tab.
        if (!tab.isPrivateTab) Health.log("download", "handed", "host=${app.kestrel.core.url.UrlParts.hostOf(address) ?: "?"} status=${response.statusCode} type=${header("Content-Type")?.substringBefore(';')?.trim() ?: "?"} len=$length attachment=${header("Content-Disposition")?.contains("attachment", true) == true} waited=${if (tab.gecko.pageStartedAt > 0L) tab.gecko.handedAt - tab.gecko.pageStartedAt else -1L}ms")
        app.kestrel.browser.Io.main.postDelayed({ app.kestrel.browser.Io.exec { app.kestrel.browser.net.HandedOver.streams.sweep() } }, app.kestrel.core.download.Handed.MAX_AGE_MS + 5_000L)
        a.download(tab, address, null, header("Content-Disposition"), header("Content-Type")?.substringBefore(';')?.trim(), length, redirected = response.redirected)
    }

    override fun onSlowScript(session: GeckoSession, scriptFileName: String): GeckoResult<SlowScriptResponse>? = a.askSlowScript(tab)

    // ------------------------------------------------------------------ shields counters (engine-side tracking protection)

    override fun onContentBlocked(session: GeckoSession, event: ContentBlocking.BlockEvent) {
        val c = event.antiTrackingCategory
        if (event.isBlocking && tab.engineBlocks.size < 30) { // the evidence for "this page is half empty": WHICH file the engine's own protection refused, and under which category
            val u = event.uri.substringAfter("://").let { x -> val q = x.indexOf('?'); (if (q >= 0) x.substring(0, q + 1) + ".." else x).take(110) }
            tab.engineBlocks.add("$u [${app.kestrel.core.shield.EtpCategories.names(c)}]")
        }
        val category = if ((c and ContentBlocking.AntiTracking.AD) != 0) Category.ADS else Category.PRIVACY
        tab.blocked.incrementAndGet(category)
        tab.pendingLifetime.incrementAndGet()
        a.shieldCountChanged(tab)
    }

    // ------------------------------------------------------------------ prompts (JS dialogs, forms, files, pop-ups)

    override fun onAlertPrompt(session: GeckoSession, prompt: PromptDelegate.AlertPrompt): GeckoResult<PromptDelegate.PromptResponse>? {
        val r = GeckoResult<PromptDelegate.PromptResponse>()
        a.jsDialog(tab, tab.url, prompt.message ?: "", null, false, { r.complete(prompt.dismiss()) }, { r.complete(prompt.dismiss()) })
        return r
    }

    override fun onButtonPrompt(session: GeckoSession, prompt: PromptDelegate.ButtonPrompt): GeckoResult<PromptDelegate.PromptResponse>? {
        val r = GeckoResult<PromptDelegate.PromptResponse>()
        a.jsDialog(tab, tab.url, prompt.message ?: "", null, true,
            { r.complete(prompt.confirm(PromptDelegate.ButtonPrompt.Type.POSITIVE)) }, { r.complete(prompt.confirm(PromptDelegate.ButtonPrompt.Type.NEGATIVE)) })
        return r
    }

    override fun onTextPrompt(session: GeckoSession, prompt: PromptDelegate.TextPrompt): GeckoResult<PromptDelegate.PromptResponse>? {
        val r = GeckoResult<PromptDelegate.PromptResponse>()
        a.jsDialog(tab, tab.url, prompt.message ?: "", prompt.defaultValue ?: "", true, { r.complete(prompt.confirm(it ?: "")) }, { r.complete(prompt.dismiss()) })
        return r
    }

    override fun onBeforeUnloadPrompt(session: GeckoSession, prompt: PromptDelegate.BeforeUnloadPrompt): GeckoResult<PromptDelegate.PromptResponse>? =
        GeckoResult.fromValue(prompt.confirm(allow)) // never trap the user on a page

    override fun onRepostConfirmPrompt(session: GeckoSession, prompt: PromptDelegate.RepostConfirmPrompt): GeckoResult<PromptDelegate.PromptResponse>? {
        val r = GeckoResult<PromptDelegate.PromptResponse>()
        a.askYesNo("Resend form data?", "Reloading will send the information you entered again.", "Resend", "Cancel") { ok -> r.complete(prompt.confirm(if (ok) allow else deny)) }
        return r
    }

    override fun onPopupPrompt(session: GeckoSession, prompt: PromptDelegate.PopupPrompt): GeckoResult<PromptDelegate.PromptResponse>? {
        a.onPopupBlocked(tab.url, tab.account, "open", prompt.targetUri ?: "") // AR1: the small icon, not a toast (and the page is counted with the other blocked pop-ups)
        return GeckoResult.fromValue(prompt.confirm(deny))
    }

    override fun onAuthPrompt(session: GeckoSession, prompt: PromptDelegate.AuthPrompt): GeckoResult<PromptDelegate.PromptResponse>? {
        val r = GeckoResult<PromptDelegate.PromptResponse>()
        // RVW2 S2: the dialog names the server that ASKED (the request's own address), not the page the tab happens to be on: a link or a picture of another site can answer 401 with a bank-like realm
        val who = app.kestrel.core.url.AuthNames.label(prompt.authOptions.uri, tab.url)
        a.askAuth(who.host, who.note + (prompt.message ?: ""), { u, p -> r.complete(prompt.confirm(u, p)) }, { r.complete(prompt.dismiss()) })
        return r
    }

    override fun onChoicePrompt(session: GeckoSession, prompt: PromptDelegate.ChoicePrompt): GeckoResult<PromptDelegate.PromptResponse>? {
        val r = GeckoResult<PromptDelegate.PromptResponse>()
        a.showChoice(prompt.choices, prompt.type == PromptDelegate.ChoicePrompt.Type.MULTIPLE, { picked -> r.complete(prompt.confirm(picked)) }, { r.complete(prompt.dismiss()) })
        return r
    }

    /** AH3 F30: date, time, date-and-time and month fields (a week field stays without a dialog: Android has none). */
    override fun onDateTimePrompt(session: GeckoSession, prompt: PromptDelegate.DateTimePrompt): GeckoResult<PromptDelegate.PromptResponse>? {
        val kind = when (prompt.type) {
            PromptDelegate.DateTimePrompt.Type.DATE -> app.kestrel.core.prompt.DateField.Kind.DATE
            PromptDelegate.DateTimePrompt.Type.TIME -> app.kestrel.core.prompt.DateField.Kind.TIME
            PromptDelegate.DateTimePrompt.Type.DATETIME_LOCAL -> app.kestrel.core.prompt.DateField.Kind.DATETIME
            PromptDelegate.DateTimePrompt.Type.MONTH -> app.kestrel.core.prompt.DateField.Kind.MONTH
            else -> return null
        }
        val r = GeckoResult<PromptDelegate.PromptResponse>()
        val close = a.askDateTime(tab, kind, prompt.defaultValue, prompt.minValue, prompt.maxValue) { v -> if (!prompt.isComplete) r.complete(if (v != null) prompt.confirm(v) else prompt.dismiss()) }
        prompt.delegate = object : PromptDelegate.PromptInstanceDelegate { override fun onPromptDismiss(p: PromptDelegate.BasePrompt) { close() } }      // the page took its field away while the dialog was open
        return r
    }

    override fun onFilePrompt(session: GeckoSession, prompt: PromptDelegate.FilePrompt): GeckoResult<PromptDelegate.PromptResponse>? {
        val r = GeckoResult<PromptDelegate.PromptResponse>()
        if (prompt.type == PromptDelegate.FilePrompt.Type.FOLDER) { a.refuseFolder(); r.complete(prompt.dismiss()); return r }   // ATT1: a whole-folder ask is answered at once
        a.pickFiles(prompt.mimeTypes, prompt.type == PromptDelegate.FilePrompt.Type.MULTIPLE) { uris ->
            if (uris.isNotEmpty()) tab.gecko.fieldUsedAt = android.os.SystemClock.uptimeMillis()      // LV1: files handed to the page count like typed text: it is not stopped behind Home while it sends them
            if (uris.isEmpty()) r.complete(prompt.dismiss()) else r.complete(prompt.confirm(a, uris.toTypedArray()))
        }
        return r
    }

    // ------------------------------------------------------------------ permissions

    override fun onAndroidPermissionsRequest(session: GeckoSession, permissions: Array<out String>?, callback: PermissionDelegate.Callback) {
        a.requestAndroidPermissions(permissions ?: emptyArray(), callback)
    }

    override fun onContentPermissionRequest(session: GeckoSession, perm: PermissionDelegate.ContentPermission): GeckoResult<Int>? {
        val r = GeckoResult<Int>()
        // Video first (research/VIDEO_AUDIT.md): the engine asks the app whenever a page starts a video by itself. Refusing the MUTED ones (until alpha26) left every player that starts muted
        // waiting for a "playing" event that never came, so its loading symbol stayed on top of the video; the emulator showed it: muted autoplay and a muted script play() were refused (NotAllowedError).
        // Muted start = allowed (as in every browser; Settings > Video turns it off); a start WITH sound and no tap stays refused (a tap always works).
        // PERF16: a page's question for a permission is a security fact; the autoplay questions of video pages are the video gate's business (they come by the dozen) and are not repeated here
        if (perm.permission != PermissionDelegate.PERMISSION_AUTOPLAY_INAUDIBLE && perm.permission != PermissionDelegate.PERMISSION_AUTOPLAY_AUDIBLE)
            a.sec(tab, "perm-asked", "kind=${when (perm.permission) { PermissionDelegate.PERMISSION_GEOLOCATION -> "location"; PermissionDelegate.PERMISSION_MEDIA_KEY_SYSTEM_ACCESS -> "drm"; else -> "other" }} host=${UrlParts.hostOf(perm.uri) ?: "?"}")
        when (perm.permission) {
            // ANS53a (owner message 53: "Never, on any site, ever, anywhere in the app, automatically load a video and start playing it"): with the rule on (the default) a muted start is refused too; the old Settings row only counts with the rule off
            PermissionDelegate.PERMISSION_AUTOPLAY_INAUDIBLE -> {
                // VD1: a site the person allowed to start its videos by themselves (Shields panel) gets a muted start (the page-side gate is open there too); every other site follows the rule as before
                val siteOk = Shields.effective(a.prefs, UrlParts.hostOf(perm.uri)).autostartVideo
                return GeckoResult.fromValue(if (siteOk || (!a.prefs.videoPressToPlay && a.prefs.videoMutedAutoplay)) PermissionDelegate.ContentPermission.VALUE_ALLOW else PermissionDelegate.ContentPermission.VALUE_DENY)
            }
            PermissionDelegate.PERMISSION_AUTOPLAY_AUDIBLE -> return GeckoResult.fromValue(PermissionDelegate.ContentPermission.VALUE_DENY)
            PermissionDelegate.PERMISSION_MEDIA_KEY_SYSTEM_ACCESS -> {
                // Protected video (Widevine through Android's own MediaDrm): only when the device has it and the owner has not turned it off; asked per request because it identifies the tablet to the site's licence server.
                if (a.prefs.videoDrm != 0 || !app.kestrel.browser.DeviceVideo.widevineAvailable()) return GeckoResult.fromValue(PermissionDelegate.ContentPermission.VALUE_DENY)
                val drmHost = UrlParts.hostOf(perm.uri) ?: perm.uri; val drmKey = drmHost + (tab.account?.let { " $it" } ?: "")   // ACC1: each account of the site is asked about once
                // a site the owner already allowed in a normal tab during this run is not asked again (a player asks once per video); private tabs never remember
                if (!perm.privateMode && drmAllowed.contains(drmKey)) return GeckoResult.fromValue(PermissionDelegate.ContentPermission.VALUE_ALLOW)
                a.askYesNo("$drmHost wants to play protected video", "Protected (DRM) video needs a code that identifies this tablet to the site's licence server. Only allow this on sites you trust.", "Allow", "Block") { ok ->
                    if (ok && !perm.privateMode) drmAllowed.add(drmKey)
                    r.complete(if (ok) PermissionDelegate.ContentPermission.VALUE_ALLOW else PermissionDelegate.ContentPermission.VALUE_DENY)
                }
                return r
            }
        }
        // Only location is worth asking about here. Notifications, persistent storage, tracking/storage-access and local-network
        // requests are refused: they are bloat, data drains or privacy leaks on this device.
        if (perm.permission != PermissionDelegate.PERMISSION_GEOLOCATION) return GeckoResult.fromValue(PermissionDelegate.ContentPermission.VALUE_DENY)
        val host = UrlParts.hostOf(perm.uri) ?: perm.uri
        a.askYesNo("$host wants to know your location", "Only allow this if you trust the site.", "Allow", "Block") { ok ->
            r.complete(if (ok) PermissionDelegate.ContentPermission.VALUE_ALLOW else PermissionDelegate.ContentPermission.VALUE_DENY)
        }
        return r
    }

    override fun onMediaPermissionRequest(
        session: GeckoSession, uri: String, video: Array<out PermissionDelegate.MediaSource>?, audio: Array<out PermissionDelegate.MediaSource>?,
        callback: PermissionDelegate.MediaCallback,
    ) {
        val what = listOfNotNull(if (!video.isNullOrEmpty()) "camera" else null, if (!audio.isNullOrEmpty()) "microphone" else null)
        if (what.isEmpty()) { callback.reject(); return }
        val host = UrlParts.hostOf(uri) ?: uri
        a.askYesNo("$host wants to use your ${what.joinToString(" and ")}", "Only allow this if you trust the site.", "Allow", "Block") { ok ->
            if (ok) callback.grant(video?.firstOrNull(), audio?.firstOrNull()) else callback.reject()
        }
    }

    private companion object {
        /** Sites whose protected-video request the owner allowed in a normal tab since the app started (memory only). */
        val drmAllowed: MutableSet<String> = java.util.Collections.synchronizedSet(HashSet())
        const val BLANK = "data:text/html;charset=utf-8,%3Chtml%3E%3Cbody%20style%3D%22background%3A%23121212%22%3E%3C%2Fbody%3E%3C%2Fhtml%3E"
        // the WebViewClient.ERROR_* values the shared ErrorView understands
        const val ERROR_HOST_LOOKUP = -2
        const val ERROR_CONNECT = -6
        const val ERROR_IO = -7
        const val ERROR_TIMEOUT = -8
        const val ERROR_REDIRECT_LOOP = -9
        const val ERROR_UNSUPPORTED_SCHEME = -10
        const val ERROR_BAD_URL = -12
        const val ERROR_UNKNOWN = -1

        fun webViewCode(code: Int): Int = when (code) {
            WebRequestError.ERROR_UNKNOWN_HOST -> ERROR_HOST_LOOKUP
            WebRequestError.ERROR_NET_TIMEOUT -> ERROR_TIMEOUT
            WebRequestError.ERROR_CONNECTION_REFUSED, WebRequestError.ERROR_PORT_BLOCKED -> ERROR_CONNECT
            WebRequestError.ERROR_NET_INTERRUPT, WebRequestError.ERROR_NET_RESET, WebRequestError.ERROR_OFFLINE -> ERROR_IO
            WebRequestError.ERROR_REDIRECT_LOOP -> ERROR_REDIRECT_LOOP
            WebRequestError.ERROR_UNKNOWN_PROTOCOL -> ERROR_UNSUPPORTED_SCHEME
            WebRequestError.ERROR_MALFORMED_URI -> ERROR_BAD_URL
            else -> ERROR_UNKNOWN
        }
    }
}
