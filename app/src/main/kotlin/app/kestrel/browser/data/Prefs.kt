package app.kestrel.browser.data

import android.content.Context
import android.content.SharedPreferences
import app.kestrel.core.shield.DataSaver
import app.kestrel.core.shield.ShieldSettings
import app.kestrel.core.url.HttpsPolicy

class SearchEngine(val id: String, val name: String, val template: String)

/** Typed wrapper over SharedPreferences. Defaults encode the product stance: private, HTTPS-first, data-frugal. */
class Prefs private constructor(ctx: Context) {
    private val sp: SharedPreferences = ctx.applicationContext.getSharedPreferences("kestrel", Context.MODE_PRIVATE)

    private fun bool(k: String, d: Boolean) = sp.getBoolean(k, d)
    private fun put(k: String, v: Boolean) = sp.edit().putBoolean(k, v).apply()
    private fun put(k: String, v: String) = sp.edit().putString(k, v).apply()
    private fun put(k: String, v: Long) = sp.edit().putLong(k, v).apply()
    private fun put(k: String, v: Int) = sp.edit().putInt(k, v).apply()

    init {
        // AUD4 (ONE time, owner 2026-12-11: "updates ... must update automatically in the background at app launch"): the newest tablet upload had "Look for updates by itself" saved as OFF, which also keeps the
        // launch-time look for a new release (the engine and Mozilla's site fixes ride in the release) from ever running. Turn it on once; the marker means a later OFF by the owner is respected for good.
        if (!sp.getBoolean("aud4_looks_on", false)) sp.edit().putBoolean("aud4_looks_on", true).putBoolean("app_upd_auto", true).apply()
    }

    var searchId: String
        get() = sp.getString("search", ENGINES[0].id) ?: ENGINES[0].id
        set(v) = put("search", v)
    val searchTemplate: String get() = (ENGINES.firstOrNull { it.id == searchId } ?: ENGINES[0]).let { app.kestrel.core.url.SearchLite.template(it.id, it.template, googleLite) }
    /** DX1b (research/DIAG_2026-12-06.md): Google's lighter "Web" results view, OFF by default (an experiment the diagnostics' A/B judges). */
    var googleLite: Boolean get() = bool("google_lite", false); set(v) = put("google_lite", v)

    var httpsMode: HttpsPolicy.Mode
        get() = runCatching { HttpsPolicy.Mode.valueOf(sp.getString("https", "STRICT")!!) }.getOrDefault(HttpsPolicy.Mode.STRICT)
        set(v) = put("https", v.name)
    var shieldAds: Boolean get() = bool("sh_ads", true); set(v) = put("sh_ads", v)
    var shieldCosmetic: Boolean get() = bool("sh_cos", true); set(v) = put("sh_cos", v)
    /** Kestrel G (AW1b): the scriptlets of the lists run in the page (anti-adblock walls, pop-up openers, ad injectors, countdowns). A site with Shields off is exempt. */
    var shieldScripts: Boolean get() = bool("sh_scripts", true); set(v) = put("sh_scripts", v)
    /** Kestrel G (RX3-Y2): skip the ads inside video players (YouTube): mute, speed up, press Skip, close overlays, remove the "ad blockers are not allowed" box. A site with Shields off is exempt. */
    var skipVideoAds: Boolean get() = bool("skip_video_ads", true); set(v) = put("skip_video_ads", v)
    /** YS1: a tap on a video player's progress bar moves the video when the page does not (Kestrel G, seekbar.js). */
    var tapSeek: Boolean get() = bool("tap_seek", true); set(v) = put("tap_seek", v)
    /** BK10 (Kestrel G): a web page that forbids every cache (`no-store`) is made cacheable for Back, so Back shows it at once; never in a private tab, never for mail, banking, payment, sign-in or account pages (background.js). */
    var instantBack: Boolean get() = bool("instant_back", true); set(v) = put("instant_back", v)
    /** RX3-B2: AdGuard Tracking Protection (its tracking sections) and HaGeZi Light as two more block lists: more cookie-sync and tracker requests stopped, a few pages may need Shields off for the site. Default ON (owner 2026-11-14). */
    var extraTrackerLists: Boolean get() = bool("extra_tracker_lists", true); set(v) = put("extra_tracker_lists", v)
    /** Kestrel G: refuse windows and tab redirects the user did not ask for (movie-site spam). A site with Shields off is exempt. */
    var blockPopups: Boolean get() = bool("block_popups", true); set(v) = put("block_popups", v)
    var shieldCookies: Boolean get() = bool("sh_cookies", true); set(v) = put("sh_cookies", v)
    var shieldFingerprint: Boolean get() = bool("sh_fp", true); set(v) = put("sh_fp", v)
    /** Kestrel G: video and social players wait for a tap (EX-10). */
    var shieldEmbeds: Boolean get() = bool("sh_embeds", true); set(v) = put("sh_embeds", v)

    /** OFF by default: the owner's hotspot is unmetered ("no data saving is necessary"); the levels stay as an option. Only a level above OFF makes the app treat a metered network as metered. */
    var dataSaver: DataSaver
        get() = DataSaver.parse(sp.getString("data_saver", "OFF"))
        set(v) { put("data_saver", v.name); app.kestrel.browser.net.NetworkMonitor.setSaver(v != DataSaver.OFF) }

    /** 0 = follow page / system, 1 = force dark pages, 2 = never. */
    var webDark: Int get() = sp.getInt("web_dark", 0); set(v) = put("web_dark", v)
    var textZoom: Int get() = sp.getInt("text_zoom", 100); set(v) = put("text_zoom", v.coerceIn(50, 200))
    /** The blue neon glow around the dock, the Home field and the selected tab: 0 off, 1 steady, 2 subtle pulse (default). */
    var neon: Int get() = sp.getInt("neon", 2); set(v) = put("neon", v.coerceIn(0, 2))
    /** THM1: the look of the browser (core/look Themes; "" = the first look) and, for each look, where its bars and buttons are (LayoutCodec text; nothing saved = the look's own layout). */
    var lookTheme: String get() = sp.getString("look_theme", "") ?: ""; set(v) = put("look_theme", v)
    fun lookLayout(t: app.kestrel.core.look.Theme): app.kestrel.core.look.Layout = app.kestrel.core.look.LayoutCodec.decode(try { sp.getString(LOOK_LAYOUT + t.id, null) } catch (e: ClassCastException) { null }, t.layout)
    fun setLookLayout(t: app.kestrel.core.look.Theme, l: app.kestrel.core.look.Layout) {
        if (l == t.layout) sp.edit().remove(LOOK_LAYOUT + t.id).apply() else put(LOOK_LAYOUT + t.id, app.kestrel.core.look.LayoutCodec.encode(l))
    }
    /** Gecko build: how far ahead of the finger the page is pre-drawn. 0 = the engine's own values, 1 = wider margin + shorter touch wait, 2 = also slower top fling speed. */
    var scrollFeel: Int get() = sp.getInt("scroll_feel", 1); set(v) = put("scroll_feel", v.coerceIn(0, 2))
    /** Gecko build: how many tabs keep their page loaded in memory (Back and switching stay instant): 0 = automatic (follows the free memory), 1 = few (2), 2 = many (6). */
    var tabsKept: Int get() = sp.getInt("tabs_kept", 0); set(v) = put("tabs_kept", v.coerceIn(0, 2))
    /** [tabsKept] as the number LiveBudget wants: 0 = automatic. */
    val tabsKeptCount: Int get() = when (tabsKept) { 1 -> 2; 2 -> 6; else -> 0 }
    /** CPF1 F2 (owner 2026-12-13: "At times the entire browser stopped responding ... it stopped drawing pages like proton"; research/CPF1_CLAUDE_PROTON_FREEZE.md): Gecko build, how many page processes the engine may use.
     *  0 = two (default: a new tab goes to the emptier one, so a page that keeps one busy - claude.ai loading its app - no longer freezes the tabs in the other), 1 = one (least memory, the old behaviour). Read when the engine starts. */
    var pageProcs: Int get() = sp.getInt("page_procs", 0).coerceIn(0, 1); set(v) = put("page_procs", v.coerceIn(0, 1))
    /** Network experiments (Kestrel G, Settings > Network lab): encrypted DNS through Cloudflare (on = private; off = the system resolver, which can be quicker on a hotspot) and HTTP/3 over UDP. Both on by default. */
    var dohOn: Boolean get() = bool("net_doh", true); set(v) = put("net_doh", v)
    var http3On: Boolean get() = bool("net_h3", true); set(v) = put("net_h3", v)
    /** Warm up the connection (DNS, TCP, TLS) to the site the owner is about to open, so its first bytes do not wait for the handshakes: the top address-bar suggestion (history and bookmarks only), the page in front after a few seconds away, a link a finger is on, the first search results. https only, never in a private tab, never with Data saver. */
    var preconnect: Boolean get() = bool("net_preconnect", true); set(v) = put("net_preconnect", v)

    /** Downloads (Settings > Downloads): one speed limit for all of them in KB/s (0 = none), how many run at once (1-3, default 2) and connections per download (0 = automatic, else 1-3). The last two apply the next time the browser starts. */
    /** Downloads slow down while the page in front loads (so the page gets the link). On by default. */
    var dlYield: Boolean get() = bool("dl_yield", true); set(v) = put("dl_yield", v)
    var dlLimitKBps: Int get() = sp.getInt("dl_limit_kbps", 0); set(v) = put("dl_limit_kbps", v.coerceAtLeast(0))
    var dlActive: Int get() = sp.getInt("dl_active", 2).coerceIn(1, 3); set(v) = put("dl_active", v.coerceIn(1, 3))
    var dlConns: Int get() = sp.getInt("dl_conns", 0).coerceIn(0, 3); set(v) = put("dl_conns", v.coerceIn(0, 3))
    /** Download on my phone (Settings > Downloads, research/PHONE_OFFLOAD.md): 0 off, 1 use the phone when it answers, 2 always wait for it. */
    var phoneMode: Int get() = sp.getInt("phone_mode", 0).coerceIn(0, 2); set(v) = put("phone_mode", v.coerceIn(0, 2))
    /** The pairing code the Courier app on the phone shows (16 characters, typed once); empty = not paired. It is the key to the phone link: private to this app (no backup). */
    var phoneCode: String get() = sp.getString("phone_code", "") ?: ""; set(v) = put("phone_code", v)
    var phonePort: Int get() = sp.getInt("phone_port", app.kestrel.core.courier.CourierPorts.API).coerceIn(1024, 65535); set(v) = put("phone_port", v.coerceIn(1024, 65535))
    /** Pages through the phone (research/SPEED2.md): while the phone helper is on, https page loads use the Courier's proxy on the phone (its own connection, not the capped hotspot). OFF by default (closed work, SPEED3.md). */
    var pagesViaPhone: Boolean get() = sp.getBoolean("pages_via_phone", false); set(v) = put("pages_via_phone", v)

    var pullRefresh: Boolean get() = bool("pull_refresh", true); set(v) = put("pull_refresh", v)
    // ---- Network lab additions of the external review (research/REVIEW-EXTERNAL-1.md). Since alpha26 the two with a clear gain and a small stated cost are ON (link look-ups, font fallback); the others stay OFF until measured with Diagnostics
    /** EX-6: let Firefox look up the hosts of the links on https pages before they are tapped (engine default: off for https pages). ON by default since alpha26; never with Data saver, never while a private tab is in front. */
    var labDnsPrefetch: Boolean get() = bool("lab_dns", true); set(v) = put("lab_dns", v)
    /** NL1 (research/REVIEW_2026-11-22_NEWLEVERS.md): start Mozilla's per-site compatibility fixes (Kestrel G only) a few seconds after the first page of a run has loaded. ON by default; off stops them. */
    var siteFixes: Boolean get() = bool("site_fixes", true); set(v) = put("site_fixes", v)
    /** EX-16: network.buffer.cache.size 32768 instead of GeckoView's 16384 (half as many buffer hand-offs per megabyte at Fast Wi-Fi speeds). */
    var labBuffer: Boolean get() = bool("lab_buf", false); set(v) = put("lab_buf", v)
    /** EX-16: text in a web font shows after 0.5 s in the fallback font instead of staying invisible for up to 3 s. ON by default since alpha26 (readable text sooner on a slow link; the page may jump a little when the font arrives). */
    var labFontDelay: Boolean get() = bool("lab_font", true); set(v) = put("lab_font", v)
    /** PERF7c: the old "Safe drawing" switch. GL2b: no longer in Settings and no longer read by the engine config: the shortcut switches are ALWAYS written (GeckoPrefs.drawLines), because OFF was the mode that cut text and pictures. The key stays so old backups still restore. */
    var labDraw: Boolean get() = bool("lab_draw", true); set(v) = put("lab_draw", v)
    /** PERF10b (owner 2026-11-22: still bands of text undrawn with Safe drawing on): "Software drawing" (default OFF): the engine draws the page with the processor instead of the graphics chip (gfx.webrender.software); no graphics driver can corrupt it, it costs speed on four slow cores. Read when the engine starts. */
    var labSoft: Boolean get() = bool("lab_soft", false); set(v) = put("lab_soft", v)
    /**
     * PERF25 (research/BRAVE_SMOOTH.md): "Hardware drawing trial" of the Network lab. 0 = off (what runs now: the processor draws, or the engine's own default when Software drawing is off), 1 = the graphics chip draws
     * with the Mali fixes (core DrawTrial), 2 = the same without the renderer's helper process. Applies at the next start. [drawTrialStart] is the time a trial start began and is taken away once the engine has drawn
     * for 15 seconds (or the app is left after its first picture): if it is still there at the next start, that start never steadied and the trial switches itself off ([drawTrialWhy] keeps the reason for the Diagnostics).
     */
    /** VF2f-1 (owner 2026-12-05: "Make the graphics card the default"): with nothing saved the graphics chip with the fixes (trial 1) is the mode, not the plain chip that the start used to move away from. An older install that saved the processor choice (lab_soft on) but no trial number keeps the processor. */
    var drawTrial: Int get() = (if (sp.contains("draw_trial")) sp.getInt("draw_trial", 0) else if (sp.getBoolean("lab_soft", false)) 0 else 1).coerceIn(0, 1); set(v) = put("draw_trial", v.coerceIn(0, 1))   // trial 2 was measured on the tablet (3.5x the processor time, WebGL broken) and is gone; a saved 2 reads as 1
    var drawTrialStart: Long get() = sp.getLong("draw_trial_start", 0L); set(v) = put("draw_trial_start", v)
    /** VF2h: the starts in a row that left [drawTrialStart] (core DrawTrial.atStart: two switch the trial off). Taken to 0 by a steady start, an ordinary leave, a restart and a choice in Settings. */
    var drawTrialFails: Long get() = sp.getLong("draw_trial_fails", 0L); set(v) = put("draw_trial_fails", v)
    var drawTrialWhy: String get() = sp.getString("draw_trial_why", "") ?: ""; set(v) = put("draw_trial_why", v)
    /** GL2b (core DrawGuard): the sentence Settings shows when Kestrel itself changed how pages are drawn (left the plain graphics-chip mode, fell back to the processor after reports). Empty = nothing changed by itself. */
    var drawNote: String get() = sp.getString("draw_note", "") ?: ""; set(v) = put("draw_note", v)
    /** GL2c (core PaintReports): times (epoch ms, comma separated, oldest first) of the "Parts of the page are missing" taps of the last 3 days. */
    var paintReports: String get() = sp.getString("paint_reports", "") ?: ""; set(v) = put("paint_reports", v)
    /**
     * YL2 (core PageA11y, research/YTLITE_SAME_TABLET_2026-12-03.md section 10): "Page accessibility (screen readers)". 0 = Automatic (the engine's accessibility is switched off while no screen reader is on), 1 = Always on
     * (the engine's own rule: on for ANY accessibility service), 2 = Always off. Applies at the next start. [a11yStart] is the time of a start that put the engine's preference in force; the engine's first steady picture
     * (15 s of drawing, or the app left after its first picture) takes it away. [a11yFails] counts the starts in a row that left it (two switch the choice to Always on by themselves; [a11yWhy] keeps the sentence for Settings).
     */
    var a11yMode: Int get() = sp.getInt("a11y_mode", 0).coerceIn(0, 2); set(v) = put("a11y_mode", v.coerceIn(0, 2))
    var a11yStart: Long get() = sp.getLong("a11y_start", 0L); set(v) = put("a11y_start", v)
    var a11yFails: Long get() = sp.getLong("a11y_fails", 0L); set(v) = put("a11y_fails", v)
    var a11yWhy: String get() = sp.getString("a11y_why", "") ?: ""; set(v) = put("a11y_why", v)
    /** DSW1a: the accessibility choice saved at the moment the safety net put it back to Always on (-1 = no switch, or one by an older version): the browser's message puts it back. */
    var a11yBefore: Int get() = sp.getInt("a11y_before", -1); set(v) = put("a11y_before", v)
    /** DSW1a (core SelfSwitch): the key of the last self-switch the person answered in the browser's message: the same switch is never asked about twice. */
    var selfSwitchTold: String get() = sp.getString("self_switch_told", "") ?: ""; set(v) = put("self_switch_told", v)
    /** DSW1a: when a start safety net (or the paint-report fall back) last changed a choice by itself (epoch ms; 0 = before alpha159): part of the message's key, so a later switch with the same reason asks again. */
    var selfSwitchAt: Long get() = sp.getLong("self_switch_at", 0L); set(v) = put("self_switch_at", v)
    /**
     * DSW1c: takes both start marks away and WAITS for the disk (commit, not apply): called right before the process ends on purpose (ProcessRestart, ProcessLife's own exit), where an apply that had not
     * reached the disk yet would leave the mark behind and the next start would count an ordinary end as a start that never settled (two of those switch the graphics chip off).
     */
    fun endStartMarksNow(onlyThisProcess: Boolean = false) {
        try {
            // [onlyThisProcess]: a process that never started the engine (a daily job) must not wipe the mark an EARLIER start left: that mark is the evidence of a start that did not settle
            val since = if (!onlyThisProcess) 0L else System.currentTimeMillis() - (android.os.SystemClock.elapsedRealtime() - android.os.Process.getStartElapsedRealtime()) - 2_000L
            val e = sp.edit()
            if (sp.getLong("draw_trial_start", 0L).let { it != 0L && it >= since }) e.putLong("draw_trial_start", 0L)
            if (sp.getLong("a11y_start", 0L).let { it != 0L && it >= since }) e.putLong("a11y_start", 0L)
            e.commit()
        } catch (e: Exception) { /* the end matters more */ }
    }
    /**
     * OPT1 (research/OPTIMIZER.md, Auto-tune): the engine preferences a run asked for, `name=value` per line (only names of core Catalog; written into the engine's start-up config by GeckoPrefs.labOverrides),
     * and typed access to the app settings the catalog can change, by key. Nothing outside the catalog's keys can be read or written through [optGet] / [optSet].
     */
    var optPrefs: String get() = sp.getString("opt_prefs", "") ?: ""; set(v) = put("opt_prefs", v)
    fun optGet(key: String): Int? = when (key) {
        "draw_trial" -> drawTrial; "scroll_feel" -> scrollFeel
        "lab_fps30" -> if (labFps30) 1 else 0; "lab_dither" -> if (labDither) 1 else 0; "lab_bytecode" -> if (labBytecode) 1 else 0; "lab_gcpar" -> if (labGcPar) 1 else 0
        "limit_clips" -> if (limitClips) 1 else 0
        else -> null
    }
    fun optSet(key: String, v: Int): Boolean {
        when (key) {
            "draw_trial" -> drawTrial = v; "scroll_feel" -> scrollFeel = v
            "lab_fps30" -> labFps30 = v != 0; "lab_dither" -> labDither = v != 0; "lab_bytecode" -> labBytecode = v != 0; "lab_gcpar" -> labGcPar = v != 0
            "limit_clips" -> limitClips = v != 0
            else -> return false
        }
        return true
    }
    /** PERF14 (owner 2026-11-23: "is there a way to speed up page loading"): "Calmer redrawing" (default OFF): the engine redraws a page at most 30 times a second (layout.frame_rate) instead of 60, which halves the drawing work of pages that animate while they load; read when the engine starts. */
    var labFps30: Boolean get() = bool("lab_fps30", false); set(v) = put("lab_fps30", v)
    /** PERF22 (research/LOW_END_PLAYBOOK.md): three engine experiments, all OFF; applied at the next start; every upload carries them, the digest's SETTING A/B compares page loads with and without. */
    var labDither: Boolean get() = bool("lab_dither", false); set(v) = put("lab_dither", v)
    var labBytecode: Boolean get() = bool("lab_bytecode", false); set(v) = put("lab_bytecode", v)
    var labGcPar: Boolean get() = bool("lab_gcpar", false); set(v) = put("lab_gcpar", v)
    /** SPD2 (owner 2026-12-22; research/SPD2_SPEED_CLAIMS_2026-12-22.md): "Keep scripts in memory" (default OFF): the engine's own memory cache for scripts, which Mozilla has not released yet; read when the engine starts. */
    var labJsCache: Boolean get() = bool("lab_jscache", false); set(v) = put("lab_jscache", v)
    /** YL2 (core perf/ScrollBoost.kt): "Keep the processor fast while scrolling" (default OFF): one lowest-priority thread holds the cores' shared clock up while a finger drags a page and for the glide after it. Read at every scroll start (no restart). */
    var labBoost: Boolean get() = bool("lab_boost", false); set(v) = put("lab_boost", v)
    /** EX-12: speculation rules (a site's own "fetch the next page early" hints): 0 off, 1 dry run (candidates recorded, nothing fetched), 2 on. A pre-release engine feature. */
    var labSpec: Int get() = sp.getInt("lab_spec", 0); set(v) = put("lab_spec", v.coerceIn(0, 2))
    /** EX-14: while LinkMeter's Fast Wi-Fi is on, ask websites for WebP / JPEG / PNG instead of AVIF (cheaper to decode on this CPU when bytes are cheap; image.http.accept on the USER branch, cleared when the profile ends). OFF: the owner's Decode lab numbers (AVIF 108 ms vs WebP 50 ms vs JPEG 27 ms per picture, research/EX_RESULTS.md) say AVIF still wins on the 5 Mbit/s hotspot; the lab page was removed afterwards (research/DIAG_TOOLS.md). */
    var labNoAvif: Boolean get() = bool("lab_noavif", false); set(v) = put("lab_noavif", v)
    /** EX-7: hold the Wi-Fi out of power save while Kestrel is on screen (lower, steadier round-trip time; costs battery). */
    var labWifiBoost: Boolean get() = bool("lab_wifi", false); set(v) = put("lab_wifi", v)
    /** EX-5: under LinkMeter's Fast Wi-Fi keep the phone helper (downloads and pages through the Courier) instead of resting it. */
    var labHelperUnderVpn: Boolean get() = bool("lab_helper_vpn", false); set(v) = put("lab_helper_vpn", v)

    // ---- Video (research/VIDEO_AUDIT.md, owner message 18)
    /** Muted videos may start by themselves, as in every other browser (a site's player shows its loading symbol until that muted start happens, so refusing it leaves the symbol up). Sound without a tap stays blocked. ON. */
    var videoMutedAutoplay: Boolean get() = bool("vid_muted_auto", true); set(v) = put("vid_muted_auto", v)
    /** ANS53a / ANS53b (owner message 53: "Never, on any site, ever, anywhere in the app, automatically load a video and start playing it" and "No data should ever be used downloading or buffering videos on web sites unless I press play"): no video loads or starts before the person presses it (kestrel-shields/gate-main.js, the engine's autoplay and preload preferences, no autoplay permission). ON; the switch is the way out for a site that breaks. While it is on [videoMutedAutoplay] does nothing. */
    var videoPressToPlay: Boolean get() = bool("vid_press_play", true); set(v) = put("vid_press_play", v)
    /** ANS54e (owner message 54: "I want the web video players to use this"): where a film of a web page plays: 0 = in Kestrel's own player whenever it can (default), 1 = there only in full screen, 2 = in the page's own player (core/media/WebHandOver). */
    var webVideoMode: Int get() = app.kestrel.core.media.WebHandOver.cleanMode(sp.getInt("web_in_kestrel", app.kestrel.core.media.WebHandOver.ALWAYS)); set(v) = put("web_in_kestrel", app.kestrel.core.media.WebHandOver.cleanMode(v))
    /** ANS55f (owner message 55): a film Kestrel's own player takes over from a page plays INSIDE the page, over the page's own video box (default), instead of in the full-screen player. */
    var webInline: Boolean get() = bool("web_inline", true); set(v) = put("web_inline", v)
    /** ANS57 (owner message 57): VLC-style touch gestures in Kestrel's own players: long press then drag = precise seek, a vertical drag on the left = brightness, on the right = volume (default on). */
    var videoGestures: Boolean get() = bool("video_gestures", true); set(v) = put("video_gestures", v)
    /** ANS60a (owner message 60: "make the seek, brightness, and volume gestures in the video player work without a long press"): false (default) = no long press anywhere; true = inside the page a plain drag scrolls the page and the gestures need the long press first (the alpha60 rule). */
    var videoGesturesHold: Boolean get() = bool("video_gestures_hold", false); set(v) = put("video_gestures_hold", v)
    /** ANS60c (owner message 60: the quality list in the regular player size): the picture class the person picked in the player INSIDE the page (0 = none: Automatic, at most 480p in a small box); kept apart from the full-screen player's pick. */
    var inlineMaxH: Int get() = sp.getInt("inline_max_h", 0).coerceIn(0, 2160); set(v) = put("inline_max_h", v.coerceIn(0, 2160))
    /** Protected video (Widevine DRM, Netflix-style players): 0 ask each time a site wants it (only when the device has Widevine), 1 never. */
    var videoDrm: Int get() = sp.getInt("vid_drm", 0).coerceIn(0, 1); set(v) = put("vid_drm", v.coerceIn(0, 1))
    /** Which codecs a site is offered: 0 automatic (not one that would run in software on this device), 1 H.264 only, 2 everything the engine can decode (core/media/VideoPolicy). */
    var videoCodecs: Int get() = sp.getInt("vid_codecs", 0).coerceIn(0, 2); set(v) = put("vid_codecs", v.coerceIn(0, 2))
    /** ANS52g: sites are told "no" to any video with a stated frame rate above 30 (the page-side policy, codec-main.js / core/media/VideoLimits): half the pictures to decode and draw on a slow tablet and half the data. OFF by default: the tablet's own decoder limits (Automatic above) already apply, this is the owner's A/B switch. */
    var videoFps30: Boolean get() = bool("vid_fps30", false); set(v) = put("vid_fps30", v)
    /** ANS52h: the picture size cap for HLS pages (core/media/PictureCap): 0 Automatic (no picture bigger than the screen can show, with a little to spare), 1 off, 2 480p, 3 720p, 4 1080p. A master playlist is answered without the rungs above it. */
    var videoCap: Int get() = sp.getInt("video_cap", 0).coerceIn(0, 4); set(v) = put("video_cap", v.coerceIn(0, 4))
    /** ANS53d: the picture class (shorter side in pixels: 480, 720, 1080) the owner picked last in Kestrel's own player; 0 = Automatic. The next film starts at no more than that. */
    var nativeMaxH: Int get() = sp.getInt("native_max_h", 0).coerceIn(0, 4320); set(v) = put("native_max_h", v.coerceIn(0, 4320))
    /** FS1 (owner message 43): how the screen turns while a page shows a video full screen: 0 follow the tablet (also with auto-rotate off) and turn a wide video sideways when the tablet is held upright, 1 follow the tablet only, 2 only what a site asks for (core/media/FullscreenTurn). */
    /** ANS54e.1 (owner messages 53 and 54: "even though I was holding my tablet in portrait orientation and didn't rotate it"): the key is `fs_turn2` and the default is FOLLOW THE TABLET, so nobody keeps the old default "a wide video turns the screen sideways by itself" in a saved value (the old key `fs_turn` is not read any more); Automatic stays one tap away in Settings. */
    var fullscreenTurn: Int get() = app.kestrel.core.media.FullscreenTurn.cleanMode(sp.getInt("fs_turn2", app.kestrel.core.media.FullscreenTurn.MODE_FOLLOW)); set(v) = put("fs_turn2", app.kestrel.core.media.FullscreenTurn.cleanMode(v))
    /** FB1 (owner message 47): what a full-screen page does with the system bars: 0 keep them (the page is laid out between the status bar and the navigation bar, nothing of a player is ever under them; the default: the owner's tablet kept drawing both bars over a page that had asked for them to go), 1 hide them (the picture fills the screen; only where the system really hides them). */
    var fullscreenBars: Int get() = sp.getInt("fs_bars", 0).coerceIn(0, 1); set(v) = put("fs_bars", v.coerceIn(0, 1))
    /** VP1 (owner message 49): 0 = Kestrel's own controls over a full-screen video (the default), 1 = the page's own controls. */
    var fsControls: Int get() = sp.getInt("fs_controls", 0).coerceIn(0, 1); set(v) = put("fs_controls", v.coerceIn(0, 1))
    /** TV1 (owner 2026-12-04: TextureView is "significantly sharper" than SurfaceView on his tablet): the picture of Kestrel's own player. 0 = Automatic (sharp up to 30 frames a second, the smooth layer above), 1 = always sharp, 2 = always smooth, 3 = YL3 the own renderer (sharp without redrawing the window, experimental). core/media/VideoPicture. */
    var videoPicture: Int get() = sp.getInt("vid_picture", 0).coerceIn(0, app.kestrel.core.media.VideoPicture.LAST); set(v) = put("vid_picture", v.coerceIn(0, app.kestrel.core.media.VideoPicture.LAST))
    /** ATV2f: the own GL renderer stopped the app once on this install: Automatic never tries it again (core VideoPicture.useOwn gaveUp); picking it by hand in Settings clears this. */
    var vidOwnGaveUp: Boolean get() = bool("vid_own_gave_up", false); set(v) = put("vid_own_gave_up", v)
    /** PDF1 (owner 2026-12-04: a statement from api.apexclearing.com "just hung" in Kestrel G and "automatically downloads" in Brave): OFF (default) = a PDF is downloaded like in Brave and Chrome on Android; ON = the engine's own PDF viewer (pdf.js) shows it in the page, which is heavy for this tablet. Kestrel G only (the system WebView has no viewer and always downloads). */
    var pdfInPage: Boolean get() = bool("pdf_in_page", false); set(v) = put("pdf_in_page", v)
    /** Calm pages: sites see "reduce motion" and GIFs play once (the owner's "have no animations", now for pages too). OFF since alpha27: a site that hides its loading symbol from an animation, or whose reduce-motion style leaves one frozen, kept it on screen. */
    var calmPages: Boolean get() = bool("calm_pages", false); set(v) = put("calm_pages", v)
    /** RX4-M0e: count the late screen updates while a real page scrolls (a frame callback that runs only during a scroll) and show the totals in Diagnostics. OFF: nothing runs. */
    var measureScroll: Boolean get() = bool("measure_scroll", false); set(v) = put("measure_scroll", v)
    /** VC1 (owner message 44): Kestrel's own video bar for videos that have no controls: 0 automatic (only where the page shows none), 1 always, 2 off. */
    var videoControls: Int get() = sp.getInt("video_controls", 0).let { if (it in 0..2) it else 0 }; set(v) = put("video_controls", if (v in 0..2) v else 0)

    /** Kestrel G: double-tap to zoom a page. OFF by default: while it is allowed, Firefox holds every tap on a page wider than the screen (Desktop site, no viewport tag) for about a quarter of a second to see whether a second tap follows (research/REVIEW-EXTERNAL-1.md 3.1, EX-3). Pinch zoom is separate and always works. */
    var doubleTapZoom: Boolean get() = bool("tap_zoom", false); set(v) = put("tap_zoom", v)
    /** Kestrel G: zoom the page to a text box that gets focus (the engine's default, so ON). OFF removes an animated zoom + repaint at the moment typing starts (EX-8, an A/B for the typing lag). */
    var inputAutoZoom: Boolean get() = bool("input_zoom", true); set(v) = put("input_zoom", v)
    /** FAV1c (owner 2026-12-17 asked for them): Google's search suggestions under the search field while typing words (never an address being typed, never in a private tab). A few hundred bytes per pause in typing. */
    var searchSuggestions: Boolean get() = bool("google_suggest", true); set(v) = put("google_suggest", v)
    /** FAV1a (owner 2026-12-17): the sites pinned under the Home search field, at most 5 (core Pins.encode/decode). */
    /** ACC1: the owner's website accounts (names and sites: private, never logged or sent); only [Accounts] reads and writes it. */
    var siteAccounts: String get() = sp.getString("site_accounts", "") ?: ""; set(v) = if (v.isEmpty()) sp.edit().remove("site_accounts").apply() else put("site_accounts", v)
    var homePins: String get() = sp.getString("home_pins", "") ?: ""; set(v) = put("home_pins", v)
    /** CLR1: the sites kept signed in when browsing data is cleared (registrable domains, a comma list; core KeepSites.encode/decode) and the sites the planner ticked that the person un-ticked. */
    var keepSites: String get() = sp.getString("keep_sites", "") ?: ""; set(v) = put("keep_sites", v)
    var keepSitesOff: String get() = sp.getString("keep_sites_off", "") ?: ""; set(v) = put("keep_sites_off", v)
    var clearOnExit: Boolean get() = bool("clear_exit", false); set(v) = put("clear_exit", v)
    /** EY-1: the browser opens showing a sharp picture of the page that was left, while the live page loads under it. Pictures stay on the tablet; switching this off deletes them. */
    var lastLook: Boolean get() = bool("last_look", true); set(v) = put("last_look", v)
    /** PERF17b: after a break of 4 hours or more the page that was in front waits for a tap on the Home screen (Firefox for Android does the same); off = it loads at once at every start. */
    var lazyStart: Boolean get() = bool("lazy_start", true); set(v) = put("lazy_start", v)
    /** KR1: how long Kestrel G keeps the page ready while the app is away (core KeepReady: 0 off, 1 15 minutes, 2 one hour, 3 three hours). */
    var keepReady: Int get() = app.kestrel.core.mem.KeepReady.valid(sp.getInt("keep_ready", app.kestrel.core.mem.KeepReady.DEFAULT)); set(v) = put("keep_ready", app.kestrel.core.mem.KeepReady.valid(v))
    /** PERF21: a page's decorative clips (silent, looping, no controls) play only while on screen and at most two at a time (decoclips.js); off = the page plays them as it wants. */
    var limitClips: Boolean get() = bool("limit_clips", true); set(v) = put("limit_clips", v)
    /** VF2g: "Lighter motion (experiment)": the page's CSS transitions and animations end within a millisecond (content.js `lighten`, flag 8192 of the page answer). Off by default; applies to the next page. */
    var lightMotion: Boolean get() = bool("light_motion", false); set(v) = put("light_motion", v)
    /** PERF20: hold Android's "critical memory" signals while plenty of memory is free, so the engine keeps its warm caches and compiled script code (core TrimGate); off = every signal reaches the engine, as before. */
    var holdFalseTrims: Boolean get() = bool("hold_false_trims", true); set(v) = put("hold_false_trims", v)
    /** PERF20: when the page engine was last killed or crashed (wall clock, ms; 0 = never): for 6 hours after it every memory signal is passed on. */
    var lastEngineKillAt: Long get() = sp.getLong("last_engine_kill_at", 0L); set(v) = put("last_engine_kill_at", v)
    /** PERF17b: when the app was last left (wall clock, ms; 0 = never). A time only, no page, no address; written whenever the app goes to the background. */
    var lastLeftAt: Long get() = sp.getLong("last_left_at", 0L); set(v) = put("last_left_at", v)
    /** AR2: the one-hand mini navigation panel at the top right is shown (its toggle remembers the choice). */
    var miniNavOpen: Boolean get() = bool("mini_nav_open", false); set(v) = put("mini_nav_open", v)
    /** AR2: the small toggle for that panel is on screen at all (Settings can remove it from the page's top right corner). */
    var miniNavToggle: Boolean get() = bool("mini_nav_toggle", true); set(v) = put("mini_nav_toggle", v)
    /** AT1: glide typing on the mini keyboard (slide over the letters of a word instead of tapping each one). */
    var glideTyping: Boolean get() = bool("glide_typing", true); set(v) = put("glide_typing", v)
    /** A short tick on every key of the mini keyboard (the system's touch feedback still applies). */
    var keyHaptics: Boolean get() = bool("key_haptics", true); set(v) = put("key_haptics", v)
    /** The panel's bar opens the Swoop keyboard (the owner's own keyboard app, floating over the page) when Swoop is the chosen keyboard (docs/KEYBOARD-LINK.md); off = always the panel's own small keyboard. */
    /** AV1: where the person put the mini panel and how big the keyboard is (distance from the right edge, from the top, keyboard width, height of the keys, in dp); null = docked at the first size. */
    var miniGeom: IntArray?
        get() = sp.getString("mini_geom", null)?.split(',')?.mapNotNull { it.trim().toIntOrNull() }?.takeIf { it.size == 4 }?.toIntArray()
        set(v) { if (v == null || v.size != 4) sp.edit().remove("mini_geom").apply() else put("mini_geom", v.joinToString(",")) }
    /** FD1: where the person put the small download window and how big it is (gap to the right edge, gap to the top, width, height of the list, in dp); null = its first place and size. */
    var dlGeom: IntArray?
        get() = sp.getString("dl_geom", null)?.split(',')?.mapNotNull { it.trim().toIntOrNull() }?.takeIf { it.size == 4 }?.toIntArray()
        set(v) { if (v == null || v.size != 4) sp.edit().remove("dl_geom").apply() else put("dl_geom", v.joinToString(",")) }
    /** AT1: how this thumb lands beside the key it aims at (in key pitches, x then y), learned from the words that were kept. */
    var glideHabit: FloatArray
        get() {
            val h = floatArrayOf(sp.getFloat("glide_bx", 0f), sp.getFloat("glide_by", 0f))
            val plane = sp.getString("glide_touch", "") ?: ""
            if (plane.isEmpty()) return h
            val t = plane.split(',').mapNotNull { it.toFloatOrNull() }.filter { it.isFinite() }                    // R20d: where the thumb lands on each part of the keyboard (the touch plane), after the two habit numbers
            return if (t.size == app.kestrel.core.input.glide.TouchField.SIZE) h + t.toFloatArray() else h
        }
        set(v) {
            if (v.size == 2) sp.edit().putFloat("glide_bx", v[0]).putFloat("glide_by", v[1]).remove("glide_touch").apply()   // two numbers = no plane (a reset, or an old engine)
            else if (v.size == 2 + app.kestrel.core.input.glide.TouchField.SIZE && v.all { it.isFinite() }) sp.edit().putFloat("glide_bx", v[0]).putFloat("glide_by", v[1]).putString("glide_touch", v.drop(2).joinToString(",")).apply()
        }
    /** AT1: words typed letter by letter that the word list does not have ("word count" per line), so they can be glided next time. */
    var glideWords: String get() = sp.getString("glide_words", "") ?: ""; set(v) = put("glide_words", v)

    /** 0 weekly, 1 monthly, 2 manual. */
    var updatePolicy: Int get() = sp.getInt("upd_policy", 0); set(v) = put("upd_policy", v)
    var updateUnmeteredOnly: Boolean get() = bool("upd_unmetered", false); set(v) = put("upd_unmetered", v)
    var lastUpdateMs: Long get() = sp.getLong("upd_last", 0L); set(v) = put("upd_last", v)
    /** AUD5 (Muse X6): when the app last BEGAN a look at the ad-block lists (good or not); [app.kestrel.core.update.AutoUpdate.due] keeps a failed look from being repeated for 30 minutes, also across a process death. */
    var lastListTryMs: Long get() = sp.getLong("upd_list_try", 0L); set(v) = put("upd_list_try", v)
    var updateJobSig: String get() = sp.getString("upd_sig", "") ?: ""; set(v) = put("upd_sig", v)
    /** Look for a new app release (GitHub Releases) once a day, when the app opens. Off = only the "Check now" button. */
    var autoUpdateCheck: Boolean get() = bool("app_upd_auto", true); set(v) = put("app_upd_auto", v)
    /**
     * Download a new release by itself (in the download service, screen off is fine) as soon as it is found. ON by default since AUD1f (owner 2026-12-11: "make any updates available for the engine and ad blocking
     * and compatibility already in the app automatically update in the background when the app launches"; the engine and Mozilla's site fixes ride inside the app's own release). It was OFF (owner request X2: a dialog
     * with an Update button first) while the hotspot was metered; since 2026-11-12 it is not. A saved choice is kept: only a tablet that never touched the switch gets the new default.
     */
    var autoUpdateDownload: Boolean get() = bool("app_upd_dl", true); set(v) = put("app_upd_dl", v)
    /** Which set of update news the dialog showed last (see UpdatePlan.Notice.key): the same news is not shown twice. */
    var updateNoticeKey: String get() = sp.getString("upd_notice_key", "") ?: ""; set(v) = put("upd_notice_key", v)
    /** Start the installer by itself when the update is ready and Android allows it without a prompt (API 31+; Android 10 always asks). */
    var autoUpdateInstall: Boolean get() = bool("app_upd_inst", true); set(v) = put("app_upd_inst", v)
    var lastUpdateNote: String get() = sp.getString("upd_note", "") ?: ""; set(v) = put("upd_note", v)

    var blockedTotal: Long get() = sp.getLong("blocked_total", 0L); set(v) = put("blocked_total", v)
    var dataBaseline: Long get() = sp.getLong("data_base", 0L); set(v) = put("data_base", v)
    var dataBaselineBoot: Long get() = sp.getLong("data_base_boot", 0L); set(v) = put("data_base_boot", v)
    var dataAccumulated: Long get() = sp.getLong("data_acc", 0L); set(v) = put("data_acc", v)

    /** Settings > Back up and restore: the choices that were really made, and taking a backup's choices back (only the keys BackupManager allows, each checked). */
    fun backupSnapshot(): Map<String, Any> = BackupManager.settingsSnapshot(sp)
    fun restoreBackup(m: Map<String, Any>): Int {
        val n = BackupManager.applySettings(sp, m)
        app.kestrel.browser.net.NetworkMonitor.setSaver(dataSaver != DataSaver.OFF) // the one choice that is also held in memory
        return n
    }

    fun globalShields() = ShieldSettings(
        shieldsUp = true, blockAds = shieldAds, cosmetic = shieldCosmetic, https = httpsMode,
        blockThirdPartyCookies = shieldCookies, blockFingerprinting = shieldFingerprint, blockScripts = false, waitEmbeds = shieldEmbeds,
    )

    companion object {
        @Volatile private var inst: Prefs? = null
        internal const val LOOK_LAYOUT = "look_l_"
        fun get(ctx: Context): Prefs = inst ?: synchronized(this) { inst ?: Prefs(ctx).also { inst = it } }

        /** The FIRST entry is the default: anything typed in the address bar that is not an address is searched on Google (owner's requirement). */
        val ENGINES = listOf(
            SearchEngine("google", "Google", "https://www.google.com/search?q=%s"),
            SearchEngine("brave", "Brave Search", "https://search.brave.com/search?q=%s"),
            SearchEngine("ddg", "DuckDuckGo", "https://duckduckgo.com/?q=%s"),
            SearchEngine("startpage", "Startpage", "https://www.startpage.com/do/search?q=%s"),
            SearchEngine("qwant", "Qwant", "https://www.qwant.com/?q=%s"),
            SearchEngine("mojeek", "Mojeek", "https://www.mojeek.com/search?q=%s"),
            SearchEngine("ecosia", "Ecosia", "https://www.ecosia.org/search?q=%s"),
            SearchEngine("bing", "Bing", "https://www.bing.com/search?q=%s"),
        )
    }
}
