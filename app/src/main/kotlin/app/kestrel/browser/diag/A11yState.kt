package app.kestrel.browser.diag

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import app.kestrel.browser.Io
import app.kestrel.core.a11y.PageA11y

/**
 * YL2 (research/YTLITE_SAME_TABLET_2026-12-03.md sections 8 to 10): what Android says about accessibility services, as COUNTS (never a service's name or id: the repository and the uploads must not carry the
 * owner's own helper apps), and what this process's engine start decided. The rules are core [PageA11y] (tested on the JVM); `GeckoPrefs.guardA11y` calls [quick] once per process before the engine's config is
 * written and [record]s what it decided.
 */
object A11yState {
    /** null = this process has no engine accessibility decision (the WebView build, or before the config was written); true = the engine's accessibility is switched off for this run. */
    @Volatile var runningOff: Boolean? = null
        private set

    /** The safety net put the choice back to Always on at this start (see [PageA11y.atStart]). */
    @Volatile var gaveUp = false
        private set

    fun record(off: Boolean, gaveUp: Boolean) { runningOff = off; this.gaveUp = gaveUp }

    /** The two flags a start decision needs. Both are kept inside the AccessibilityManager itself (no call to another process), so this is safe on the UI thread while the engine starts. */
    class Quick(val anyOn: Boolean, val screenReader: Boolean)

    fun quick(ctx: Context): Quick = try {
        val am = ctx.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
        Quick(am?.isEnabled == true, am?.isTouchExplorationEnabled == true)
    } catch (e: Throwable) { Quick(false, false) }

    @Volatile private var cached: PageA11y.Snapshot? = null
    @Volatile private var cachedAt = 0L
    /** VF2k: the labels of the enabled services, kept next to [cached] (same 10 s). For the Settings screen ONLY: never log them, never send them (source guard in OwnerRulesTest). */
    @Volatile private var cachedNames: List<String> = emptyList()

    /**
     * The detail for Diagnostics and Settings, as counts: how many services are on, how many may read a window's content, listen to every kind of event, or speak / write braille. One question to the system
     * (a call to another process) at most every 10 seconds; the Settings screen and the diagnostics line are the only callers.
     */
    fun read(ctx: Context): PageA11y.Snapshot {
        val now = SystemClock.elapsedRealtime()
        cached?.let { if (now - cachedAt < 10_000L) return it }
        val snap = try {
            val am = ctx.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
            if (am == null) PageA11y.Snapshot(false, 0, false) else {
                val list = am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK) ?: emptyList()
                var content = 0; var events = 0; var readers = 0
                val labels = ArrayList<String>()
                for (s in list) {
                    try { s.resolveInfo?.loadLabel(ctx.packageManager)?.toString()?.let { labels.add(it) } } catch (e: Throwable) { /* a service without a label is counted, not named */ }
                    if (s.capabilities and AccessibilityServiceInfo.CAPABILITY_CAN_RETRIEVE_WINDOW_CONTENT != 0) content++
                    if (s.eventTypes == AccessibilityEvent.TYPES_ALL_MASK) events++
                    if (s.feedbackType and (AccessibilityServiceInfo.FEEDBACK_SPOKEN or AccessibilityServiceInfo.FEEDBACK_BRAILLE) != 0) readers++
                }
                cachedNames = labels
                PageA11y.Snapshot(am.isEnabled, list.size, am.isTouchExplorationEnabled, content, events, readers)
            }
        } catch (e: Throwable) { PageA11y.Snapshot(false, 0, false) }
        cached = snap; cachedAt = now
        return snap
    }

    /** VF2k: the labels of the services that are on, for the Settings screen only (see [cachedNames]). Call [read] first or let this do it. */
    fun names(ctx: Context): List<String> { read(ctx); return cachedNames }

    /** The word for the upload and the digest ("off", "on" or "none"); null where this process makes no such decision. */
    fun engineWord(ctx: Context): String? {
        val off = runningOff ?: return null
        return PageA11y.engineState(quick(ctx).anyOn, off)
    }

    /** One `engine a11y` line for Diagnostics and the uploads (counts and the choice, no names). Off the UI thread: the system question is asked on the IO lane. */
    fun logLine(ctx: Context, mode: Int) {
        val off = runningOff ?: return
        val app = ctx.applicationContext
        Io.exec { try { Health.log("engine", "a11y", PageA11y.healthText(mode, read(app), off, gaveUp)) } catch (e: Throwable) { /* a diagnostics line never breaks the browser */ } }
    }
}
