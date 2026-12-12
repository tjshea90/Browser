package app.kestrel.core.livediag

/**
 * One suggested change, in the words Settings uses. [key] / [value] are set when one tap can make the change (a switch or a choice in the app's own preferences, only those in [Advisor.APPLICABLE]); null when it is
 * advice the person has to act on (close tabs, pair the phone). [why] always carries the numbers it rests on.
 */
class Advice(val id: String, val severity: Int, val where: String, val setting: String, val now: String, val change: String, val key: String?, val value: Any?, val why: String) {
    fun text(): String = if (key != null) "Settings > $where > $setting: change $now to $change. Why: $why" else "$where > $setting: $change. Why: $why"
}

/**
 * LD2b: the rules that turn what the tablet measured into "change THIS setting to THAT". Pure: the app gives it the settings the owner really changed (key -> value as text), the event histogram and the site table of
 * [DiagStats], and a map of plain numbers about the device and the last playback. It never sees a page, an address or a name. Every rule needs enough evidence (a count or a size) before it speaks, and says its numbers,
 * so a suggestion can be judged and a wrong one found. Defaults are those of Prefs; a setting the owner never touched is read as its default.
 */
object Advisor {
    /** The only keys a suggestion may change by itself, with their allowed values (type: B = boolean, I = int range). The app refuses anything else. */
    class Allowed(val bool: Boolean, val min: Int = 0, val max: Int = 0)
    val APPLICABLE: Map<String, Allowed> = mapOf(
        "tabs_kept" to Allowed(false, 0, 2), "keep_ready" to Allowed(false, 0, 3), "neon" to Allowed(false, 0, 2), "scroll_feel" to Allowed(false, 0, 2), "instant_back" to Allowed(true),
        "pages_via_phone" to Allowed(true), "vid_fps30" to Allowed(true), "video_cap" to Allowed(false, 0, 4), "net_h3" to Allowed(true), "lab_fps30" to Allowed(true),
    )

    fun canApply(key: String, value: Any?): Boolean {
        val a = APPLICABLE[key] ?: return false
        return if (a.bool) value is Boolean else value is Number && value.toLong() in a.min.toLong()..a.max.toLong()
    }

    private val TABS = listOf("Automatic", "Few (2)", "Many (6)")
    private val NEON = listOf("Off", "Steady", "Subtle pulse")
    private val FEEL = listOf("Standard", "Smoother", "Smoothest")
    private val CAP = listOf("Automatic", "Off (whatever the site offers)", "At most 480p", "At most 720p", "At most 1080p")

    fun advise(s: Map<String, String>, kinds: Map<String, Long>, sites: List<SiteStat>, f: Map<String, Long>): List<Advice> {
        fun i(k: String, d: Int) = s[k]?.toIntOrNull() ?: d
        fun b(k: String, d: Boolean) = s[k]?.let { it == "true" } ?: d
        fun n(k: String) = kinds[k] ?: 0L
        fun v(k: String) = f[k] ?: 0L
        fun mb(x: Long) = x.toString() + " MB"
        fun sec(ms: Long) = (ms / 100) / 10.0
        val out = ArrayList<Advice>()

        // PERF2 (owner 2026-11-21: "everything is running laggy including typing and YouTube"; both uploads of that day say powerSave=1): Android's Battery Saver slows the processor and background work; nothing in the browser can make up for it
        if (v("powerSave") == 1L) out.add(Advice("battery-saver", 3, "Android Settings > Battery", "Battery Saver", "on", "turn it off while you use the tablet",
            null, null, "Android's Battery Saver was on when this was sent: it slows the processor (this tablet has four slow cores already) and holds background work back, which shows as lag in typing, scrolling and video, whatever the browser does"))

        // memory: the engine was killed or crashed
        // ND1 (research/DIAG_2026-11-27.md): the diagnostics showed 10 of 11 engine kills happened while the app was in the BACKGROUND (Android takes cached processes first): closing tabs does little for those, keeping the
        // page ready does. Builds from alpha110 say where the app was (`gecko kill-away` / `gecko kill-front`); older kills are counted as "in front" (the old behaviour of this rule) because nothing says otherwise.
        val killAway = n("gecko kill-away"); val killFront = n("gecko kill-front")
        val unsaid = (n("gecko onKill") - killAway - killFront).coerceAtLeast(0L)
        val kills = killFront + unsaid + n("gecko onCrash")
        val tk = i("tabs_kept", 0)
        val kr = i("keep_ready", 2)
        if (killAway >= 2 && kr == 0) out.add(Advice("kills-away", 3, "Appearance", "Keep the page ready when I leave", "off", "1 hour", "keep_ready", 2,
            "the page engine was ended $killAway times while Kestrel was in the background (Android takes background apps first, and every return loads the page again); keeping it ready holds the page while you are away"))
        if (kills >= 2 && tk != 1) out.add(Advice("kills-tabs", 3, "Appearance", "Tabs kept ready", TABS[tk.coerceIn(0, 2)], TABS[1], "tabs_kept", 1,
            "the page engine was killed or crashed $kills times in the last week (on a 2 GB tablet that is usually memory); fewer tabs kept ready leave it more room"))
        if (kills >= 4 && tk == 1) out.add(Advice("kills-close", 3, "Everyday use", "Open tabs", "", "close the tabs you are not using", null, null,
            "the engine was killed or crashed $kills times even with Few (2) tabs kept ready: memory is the limit"))
        val hib = n("tabs hibernate")
        if (tk == 1 && kills == 0L && hib >= 12 && v("ramAvailMb") >= 450) out.add(Advice("hibernate-auto", 1, "Appearance", "Tabs kept ready", TABS[1], TABS[0], "tabs_kept", 0,
            "tabs were put to sleep $hib times in the last week with no engine kill, and about ${mb(v("ramAvailMb"))} of memory is free: Automatic keeps more tabs ready, so switching stays instant"))

        // slow and failing pages
        // LD4: a slow load is one of three different problems, and only one of them is cured by a faster link. The page's own timing (core DiagStats, `page timing` lines) says which:
        //  - busy page: the page was too busy to answer for 40 % or more of the load (lagPct): its own scripts keep the four slow cores busy; the link is not the problem;
        //  - blocker-heavy page: the Shields' judging (average microseconds per request from the extension, times the page's request count) is 8 % or more of the load and 1.5 s or more.
        val busy = sites.filter { it.timed >= 2 && it.lagPct >= 40 && it.medianDoneMs >= 8_000 && !it.site.startsWith("<") }
        for (x in busy.sortedByDescending { it.medianDoneMs }.take(2))
            out.add(Advice("busy-" + x.site, 1, "Everyday use", "Pages like " + x.site, "", "no setting makes this page's own scripts faster; a faster link will not help",
                null, null, "${x.site}: the page was too busy to answer for ${x.lagPct} % of its load (median ${sec(x.medianDoneMs)} s, ${x.avgReqs} requests); close other tabs and wait for the tablet's own work (see the page timing lines)"))
        val reqCalls = v("extReqCalls"); val reqUs = v("extReqUs")
        if (reqCalls >= 200 && reqUs > 0) {
            val perReq = reqUs / reqCalls
            for (x in sites.filter { it.timed >= 2 && it.avgReqs >= 300 && it.medianDoneMs >= 8_000 && !it.site.startsWith("<") }.sortedByDescending { it.avgReqs }.take(2)) {
                val cost = x.avgReqs.toLong() * perReq / 1000                      // milliseconds the blocker holds the engine's main thread for one load of this site
                if (cost >= 1500 && cost * 100 >= x.medianDoneMs * 8)
                    out.add(Advice("shields-heavy-" + x.site, 1, "The shield button in the address bar", "Shields for " + x.site, "on", "turn Shields off for this site and reload (it loses ad and tracker blocking there)",
                        null, null, "${x.site} makes about ${x.avgReqs} requests and the blocker judges each in about ${perReq / 100 / 10.0} ms: roughly ${sec(cost)} s of a ${sec(x.medianDoneMs)} s load"))
            }
        }
        val slow = sites.filter { it.loads >= 3 && it.medianDoneMs >= 12_000 && !it.site.startsWith("<") && !(it.timed >= 2 && it.lagPct >= 40) }   // a busy page is not helped by the phone's connection
        if (slow.size >= 2) {
            val worst = slow.maxByOrNull { it.medianDoneMs }!!
            val why = "${slow.size} sites took 12 s or more to finish loading (slowest: ${worst.site}, median ${sec(worst.medianDoneMs)} s over ${worst.loads} loads); the phone fetches pages with its own connection, which the carrier does not cap"
            if (v("phonePaired") == 1L && !b("pages_via_phone", false)) out.add(Advice("slow-phone", 2, "Phone helper", "Load pages through the phone", "off", "on", "pages_via_phone", true, why))
            else if (v("phonePaired") != 1L && !b("pages_via_phone", false)) out.add(Advice("slow-pair", 1, "Phone helper", "Pair with the phone", "", "pair Kestrel Courier on the phone, then turn on Load pages through the phone", null, null, why))
        }
        val total = sites.sumOf { it.loads }; val failed = sites.sumOf { it.failed }
        if (total >= 12 && failed * 4 >= total && b("net_h3", true)) out.add(Advice("h3-off", 2, "Network lab (for slow pages)", "HTTP/3 (QUIC)", "on", "off", "net_h3", false,
            "$failed of $total page loads failed; a carrier hotspot that slows UDP breaks HTTP/3 first, and sites then use HTTP/2"))
        for (x in sites.filter { it.loads >= 3 && it.failed * 2 >= it.loads && !it.site.startsWith("<") }.sortedByDescending { it.failed }.take(3))
            out.add(Advice("site-fails-" + x.site, 2, "The shield button in the address bar", "Shields for " + x.site, "on", "turn Shields off for this site and reload", null, null,
                "${x.site} failed ${x.failed} of ${x.loads} loads; a blocking rule may be breaking it (turn it off for that site only)"))

        // smoothness
        val slowFrames = v("slowFrames"); val worstFrame = v("worstFrameMs"); val neon = i("neon", 2)
        if ((slowFrames >= 40 || worstFrame >= 400) && neon == 2) out.add(Advice("jank-neon", 2, "Appearance", "Neon glow", NEON[2], NEON[1], "neon", 1, "$slowFrames slow screen updates, the worst $worstFrame ms; the pulsing glow is an animation the weak CPU also has to draw"))
        else if (worstFrame >= 600 && neon == 1) out.add(Advice("jank-neon-off", 1, "Appearance", "Neon glow", NEON[1], NEON[0], "neon", 0, "the worst screen update took $worstFrame ms with the glow on"))
        if (slowFrames >= 40 && i("scroll_feel", 1) == 2) out.add(Advice("jank-feel", 1, "Appearance", "Scroll feel", FEEL[2], FEEL[1], "scroll_feel", 1, "$slowFrames slow screen updates; Smoothest pre-draws more and uses more memory"))

        // HWA1 G1 (research/HWA1_AUDIT_2026-12-11.md): Calmer redrawing holds the 60-a-second screen to 30 pictures, so the graphics chip is left half idle. Measured on this tablet: Auto-tune rejected it twice
        // (score -29.8 % and -13.7 %, animations 53 % less smooth, research/VF3_LAG_AFTER_ALPHA131.md section 10) and typing waited 43 % longer (research/OPT4_ACTIONS.md); page loads with it on and off were mixed.
        // The evidence is the tablet's own earlier measurement, so the rule speaks as soon as the switch is on. Low severity: it is a lab switch the owner chose.
        if (b("lab_fps30", false)) out.add(Advice("calm-redraw-on", 1, "Network lab (for slow pages)", "Calmer redrawing (experimental)", "on", "off", "lab_fps30", false,
            "it holds the screen to 30 pictures a second instead of 60; on this tablet Auto-tune measured it twice as a loss (scores 30 % and 14 % lower, animations 53 % less smooth) and typing waited 43 % longer, while page loads were not clearly faster; takes effect after Restart Kestrel now"))

        // video
        val shown = v("framesShown"); val dropped = v("framesDropped")
        if (shown >= 600 && dropped * 20 >= shown && !b("vid_fps30", false)) out.add(Advice("video-drops", 2, "Video & page animation", "At most 30 frames a second", "off", "on", "vid_fps30", true,
            "Kestrel's player dropped $dropped of ${shown + dropped} frames (${dropped * 100 / (shown + dropped)} %); 30 frames a second is half the work for the decoder and the screen"))
        val stalls = v("playStalls"); val cap = i("video_cap", 0)
        if (stalls >= 3 && v("plays") >= 1 && cap != 2) out.add(Advice("video-stalls", 2, "Video & page animation", "Picture size from sites", CAP[cap.coerceIn(0, 4)], CAP[2], "video_cap", 2,
            "the player waited for the network $stalls times (${v("playStalledMs") / 1000} s in all) on a link of about ${(v("linkKbps") + 50) / 100 / 10.0} Mbit/s; a smaller picture needs less of it"))

        // back and forward
        if (!b("instant_back", true) && n("tabs back-picture") >= 6) out.add(Advice("back-off", 2, "Privacy & security", "Instant Back", "off", "on", "instant_back", true,
            "Back showed a waiting picture ${n("tabs back-picture")} times; Instant Back keeps those pages so Back is immediate"))

        // PERF16 (owner: "Focus future diagnostics on ... privacy and security"): the browser refuses a bad certificate and never proceeds by itself; three or more refusals in a week are almost always the
        // tablet's clock (Android 10 Go tablets with no network time lose it) or the hotspot's own sign-in page in the way, not an attack, and the person can fix both.
        val certs = n("sec cert-error")
        if (certs >= 3) out.add(Advice("cert-errors", 2, "Android Settings > Date & time", "Date and time", "", "check that the date and time are right, and that the hotspot has no sign-in page waiting",
            null, null, "the browser refused $certs insecure connections (certificate errors) in the last week and, as always, did not go on: a wrong date or a hotspot sign-in page breaks secure connections for every site"))

        // housekeeping
        if (v("storageFreeMb") in 1..599) out.add(Advice("storage-low", 2, "Privacy & security", "Tidy storage now", "", "tap it", null, null,
            "only ${mb(v("storageFreeMb"))} of storage is free; Android refuses to install an update below about 1 GB"))
        if (v("filterAgeDays") >= 10) out.add(Advice("filters-old", 1, "Filter lists", "Update now", "", "tap it", null, null, "the blocking lists are ${v("filterAgeDays")} days old"))
        if (v("liveFailsInRow") >= 3) out.add(Advice("diag-token", 1, "Live diagnostics (for Claude)", "GitHub token", "", "paste a new token", null, null, "GitHub refused the last ${v("liveFailsInRow")} sends; the token may have expired"))

        return out.sortedByDescending { it.severity }.take(8)
    }
}
