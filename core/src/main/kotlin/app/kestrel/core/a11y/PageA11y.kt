package app.kestrel.core.a11y

/**
 * YL2 (owner 2026-12-03: "if anything has been learned since the last kestrel browser update which can improve the browser in any way, implement it";
 * research/YTLITE_SAME_TABLET_2026-12-03.md sections 8 to 10).
 *
 * THE FACT: GeckoView 161 turns the page engine's accessibility on when Android says that ANY accessibility service is enabled (`AccessibilityManager.isEnabled()`), not only a screen reader. With it on, the
 * engine builds an accessibility tree of every page, and sends Android an event for focus, text and scroll changes (a synchronous call on the screen thread each). The owner's tablet has two such services on
 * (his own apps; touch exploration, which marks a real screen reader, is off): YT Lite measured about 37 / 31 / 8 % of its screen thread going to talking to them while scrolling. Kestrel never set or recorded any of it.
 *
 * THE LEVER: the engine's own preference [PREF] (1 = never start accessibility). It is read at start-up (it comes with the config file the engine reads before it starts), so a change applies at the next start.
 *
 * THE RULE ([forceOff]): Automatic = off unless a screen reader is on at the start (touch exploration is Android's mark of a screen reader and the very flag GeckoView itself calls a screen reader); Always on = the engine's own
 * behaviour; Always off. Pure Kotlin so the rules are tested on the JVM; the Android side only reads what Android says and writes the saved numbers.
 *
 * AX1c (alpha126, research/A11Y_REVIEWS_2026-12-03.md rows A2 and B5): Automatic does NOT ask which services are on. alpha125 wrote the preference only when a service was already on at the start. GeckoView 161 follows Android's
 * accessibility state LIVE (it registers a state listener that calls `toggleNativeAccessibility(isEnabled())` whenever any service is switched on or off), and the preference cannot be changed once the engine has started, so a
 * helper service that came on AFTER the start (a call overlay used only while it is needed, a launcher that sleeps, a service Android restarted) would have started the page accessibility in the middle of a run.
 *
 * THE SAFETY NET ([atStart]): a start with the preference in force leaves a mark that the engine's first steady picture takes away. Two starts in a row that never settled switch the choice to "Always on" by
 * itself (the first start after an install often ends within seconds for reasons of its own, research/DG1_FIRST_RUN_AFTER_INSTALL.md: one is not enough to blame the preference).
 */
object PageA11y {
    const val AUTO = 0
    const val ON = 1
    const val OFF = 2
    const val MAX = 2

    /** The engine's own preference: 1 = accessibility is never started (0 = default, -1 = always on). */
    const val PREF = "accessibility.force_disabled"

    /** A start counts as good once the engine has drawn this long without dying (the same time as the hardware drawing trial). */
    const val STABLE_MS = 15_000L

    /** This many starts in a row with the preference in force that never settled switch the choice to Always on. */
    const val GIVE_UP_AFTER = 2

    val CHOICES = listOf(
        "Automatic (default): off unless a screen reader is on, so the engine has less to do",
        "Always on: Android's own rule, the engine reads pages for any accessibility service",
        "Always off: the least for the engine to do, but no screen reader can read pages",
    )

    fun clamp(mode: Int): Int = mode.coerceIn(AUTO, MAX)

    /** What Android said about accessibility when the app started. [services] is how many are enabled, [anyOn] is `AccessibilityManager.isEnabled()` (true for a service Android does not list too). */
    class Snapshot(
        val anyOn: Boolean,
        val services: Int,
        val screenReader: Boolean,
        /** how many of the services may read the content of a window */
        val windowContent: Int = 0,
        /** how many of the services listen to every kind of event */
        val allEvents: Int = 0,
        /** how many of the services speak or write braille (the usual mark of a reader that is not a helper) */
        val readers: Int = 0,
    ) {
        fun text(): String = if (!anyOn) "no accessibility service is on"
            else "$services accessibility service${if (services == 1) "" else "s"} on (all event types: $allEvents, may read window content: $windowContent, speak or braille: $readers), screen reader (touch exploration): ${if (screenReader) "yes" else "no"}"
    }

    /**
     * Should `accessibility.force_disabled: 1` be in the engine's config for this start? Automatic asks ONLY about a screen reader (see AX1c above): which helper services are on, now or later, does not matter.
     * A screen reader switched on after the start cannot read pages before the next start; the activity tells the person once (BrowserActivity.screenReaderWatch).
     */
    fun forceOff(mode: Int, screenReader: Boolean): Boolean = when (clamp(mode)) {
        OFF -> true
        ON -> false
        else -> !screenReader
    }

    /** What the start does after the safety net has looked: [forceOff] = write the preference, [fails] = the starts in a row that never settled (kept for the next start), [gaveUp] = switch the choice to Always on. */
    class StartPlan(val forceOff: Boolean, val fails: Int, val gaveUp: Boolean)

    /**
     * [want] = [forceOff] for this start, [markLeft] = the previous start put its mark and the engine never took it away (it never settled), [fails] = the count kept by the previous start.
     * A start that does not use the preference tests nothing about it: the count starts again.
     */
    fun atStart(want: Boolean, markLeft: Boolean, fails: Int): StartPlan {
        val f = if (markLeft) fails.coerceAtLeast(0) + 1 else 0
        if (want && f >= GIVE_UP_AFTER) return StartPlan(forceOff = false, fails = 0, gaveUp = true)
        return StartPlan(forceOff = want, fails = if (want) f else 0, gaveUp = false)
    }

    /** The sentence Settings shows when the safety net switched the choice by itself. */
    const val GAVE_UP_NOTE = "two starts in a row with the engine's accessibility switched off did not settle, so it was put back to Always on (the engine decides by itself again)"

    /** The engine's state for the upload and the digest: "off" = switched off by Kestrel for this run, "on" = a service is on and the engine reads pages for it, "none" = no service was on. */
    fun engineState(anyOn: Boolean, forcedOff: Boolean): String = when {
        forcedOff -> "off"
        anyOn -> "on"
        else -> "none"
    }

    /** One line for Diagnostics (`engine a11y`) and the uploads. No names: only counts and the choice. */
    fun healthText(mode: Int, snap: Snapshot, forcedOff: Boolean, gaveUp: Boolean): String =
        "mode=${modeName(mode)} ${snap.text()} -> engine accessibility ${engineState(snap.anyOn, forcedOff).let { if (it == "off") "OFF ($PREF=1)" else if (it == "on") "ON (a service is on)" else "not needed" }}" +
            if (gaveUp) " | $GAVE_UP_NOTE" else ""

    fun modeName(mode: Int): String = when (clamp(mode)) { OFF -> "off"; ON -> "on"; else -> "auto" }

    /** The sentence under the Settings choice: what is true right now and when it takes effect. */
    fun settingsNote(mode: Int, snap: Snapshot, runningOff: Boolean): String {
        val would = forceOff(mode, snap.screenReader)
        val now = if (runningOff) "The engine started with its accessibility off." else if (snap.anyOn) "The engine started with its accessibility on." else "The engine started without the switch (no service is on right now)."
        val next = if (would != runningOff) " Takes effect the next time Kestrel starts: the Restart Kestrel now bar at the bottom of Settings does it (closing the app is not enough while Kestrel keeps pages ready)." else ""
        return "Right now: ${snap.text()}. $now$next"
    }

    /**
     * VF2k (owner 2026-12-05: "it keeps showing i have 1 accessibility service on"): which service it is and what it costs, in plain words, for the Settings screen ONLY. [names] are the labels Android gives the enabled services; they are
     * shown on the tablet and never logged, never uploaded and never written to a file (the live diagnostics carry counts, see [healthText]). Null when no service is on.
     */
    fun servicesNote(snap: Snapshot, names: List<String>, runningOff: Boolean): String? {
        if (!snap.anyOn || snap.services <= 0) return null
        val shown = names.map { it.trim().take(48) }.filter { it.isNotEmpty() }.take(4)
        val which = if (shown.isEmpty()) "" else ": " + shown.joinToString(", ") + (if (snap.services > shown.size) " and " + (snap.services - shown.size) + " more" else "")
        val cost = if (runningOff) "Kestrel's page engine ignores it (it started with its accessibility off), so it costs the pages nothing."
            else "Kestrel's page engine is reading every page for it right now, which costs processor time; Always off above stops that."
        return "Android reports ${snap.services} accessibility service${if (snap.services == 1) "" else "s"} switched on$which. It is not part of Kestrel, and Kestrel cannot switch it off. $cost To remove it altogether, switch it off in Android's own accessibility settings (the button below)."
    }

    /** Settings text under the choice: why it exists, in plain words. */
    const val ABOUT = "Firefox's engine builds a second copy of every page for assistive apps (an accessibility tree) as soon as ANY accessibility service is switched on, not only a screen reader: a launcher helper, a floating button or an automation app is enough. " +
        "On this tablet's four slow cores that copy costs processor time on every page load and every scroll, and every change sends Android a message. Automatic leaves it off unless a screen reader (Android's touch exploration) is on when Kestrel starts, " +
        "so a screen reader keeps working and a helper service does not slow the pages, even one that is switched on later. Pick Always on if you use Voice Access, Switch Access or an app that must read the text of a page. The apps' own screens stay readable either way. Kestrel G only."
}
