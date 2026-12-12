package app.kestrel.core.optimizer

/**
 * One thing an experiment changes: an engine preference (`name` and a value; [FLIP] means "the opposite of the engine's own boolean value", read back at run time, for names whose default is compiled
 * into the engine and not written anywhere) or an app setting (a Prefs key with an Int value).
 */
sealed class Change {
    abstract val key: String
    class Pref(val name: String, val value: String) : Change() { override val key get() = name }
    class Flip(val name: String) : Change() { override val key get() = name }
    class Setting(val prefKey: String, val value: Int, val bool: Boolean = false) : Change() { override val key get() = prefKey }
}

enum class Group(val label: String) { DRAW("Drawing"), SCRIPT("Scripts"), CPU("Processor use"), UI("Scrolling and clips"), MEMORY("Memory") }

/**
 * @param id stable name (logs, history, the digest)
 * @param restart true = an engine preference read at start, so the engine process is restarted for it
 * @param hardwareOnly only meaningful while the graphics chip draws (the hardware trial was accepted)
 * @param askGlitch after measuring, the owner is shown the text page and asked whether anything is missing (only for experiments that change how the page is drawn)
 * @param prior how much it is expected to help (0..1), used only to order the plan (cost-aware: expected gain per minute)
 * @param memLimitMb the most extra memory the experiment may use and still be kept
 */
class Experiment(
    val id: String, val title: String, val why: String, val group: Group, val changes: List<Change>,
    val restart: Boolean, val prior: Double, val hardwareOnly: Boolean = false, val askGlitch: Boolean = false, val memLimitMb: Int = 60, val needsSoftware: Boolean = false,
) {
    fun engineChanges(): List<Change> = changes.filter { it !is Change.Setting }
    fun settingChanges(): List<Change.Setting> = changes.filterIsInstance<Change.Setting>()
}

object Catalog {
    /** Bumped whenever the list changes: the history only trusts results of the same catalog version. */
    const val VERSION = 4          // 4 (ATV3, alpha156): a new BALANCED score (daily pages scored, pinned/bimodal metrics out), flips made explicit, five arms retired, priors re-ranked. 3 (ATV2, alpha155): statistics v2 (one start = one sample, paired, Holm, confirmation), 6 arms added in alpha153/154 and 8 in ATV2, two pinned no-ops retired. 2 (alpha108): the clip test plays its clips

    /**
     * B3 (Muse): what the catalog holds, as one number. OptimizerPartsTest pins it next to [VERSION]: a change to any experiment fails that test until VERSION is raised too (alpha153 and alpha154
     * changed the catalog and VERSION stayed 2, so the history trusted results of a different catalog).
     */
    fun fingerprint(): Int = all.joinToString("\n") { e -> e.id + "|" + e.restart + "|" + e.hardwareOnly + "|" + e.needsSoftware + "|" + e.askGlitch + "|" + e.memLimitMb + "|" + e.changes.joinToString(",") { c -> when (c) { is Change.Pref -> "p:${c.name}=${c.value}"; is Change.Flip -> "f:${c.name}"; is Change.Setting -> "s:${c.prefKey}=${c.value}" } } }.hashCode()

    /**
     * Experiments that were measured on the owner's tablet and are dropped for good (never planned, not even by 'test everything again'):
     * hw2 (hardware drawing without the helper process): 3.5 times the processor time (25 s against 7 s per pass) and WebGL stopped working (first real run, 2026-11-25).
     * fps30 (calmer redrawing, 30 a second): REJECTED in both real runs (-29.8 % on 2026-11-25, -13.7 % on 2026-11-28: "gradient and blur smoothness 53 % worse"); the digest said "drop for good" (ND7).
     * fontations (Rust font reader): the engine we ship (161) has no readable `gfx.font_rendering.fontations.enabled`, so its step FAILED on 2026-11-28 ("the engine's own value of that setting could not be read") and can never run (ND7).
     * jitoff: its title said "off the main thread" but strategy 0 is the opposite: the engine's own list says 0 "disables OMT baseline compilation entirely" (StaticPrefList.yaml; Muse C3 / Gemini C3, HWA1d). Its old results
     * measured that opposite; jit3 tests the real idea.
     * nocaptchaobs, noformfill (ATV2a, Muse B2): they set exactly what gecko-prefs.txt already pins (captchadetection.actor.enabled, signon.rememberSignons, browser.formfill.enable = false): pure noise draws that
     * could have been "kept". The run now also reads back what the engine runs and skips any such arm by itself.
     * ATV3 (research/AUTOTUNE_V3_VERIFICATION.md, first Standard run 2026-12-12 041754, both outside reviews agree):
     * defer_decode: a FLIP of `image.decode.defer_if_not_visible`, whose engine value is already true, so it tested the OPPOSITE of its title (decoding hidden pictures); the engine's own true stays.
     * gcsmall: -2.5 % (95 % range -7.2..+2.3), scripts and processor time worse, 1-5 MB less memory: the expected trade on a slow processor, not worth testing for speed.
     * scroll0, scroll2: the bench's scroll hitches are 17 ms in every start: it cannot see scroll feel (blank edges are not measured). The Settings choice stays the owner's.
     * shaders_lazy: -0.1 %, the tightest arm of the run; compiling the drawing programs at start stays (no upside, first-page jank risk unmeasured).
     * ATV5c (first Focused run 2026-12-12 151558, research/AUTOTUNE_V5_FOCUSED_RUN1.md): dp_expiry FAILED ("apz.displayport_expiry_ms is 180000, wanted 15000"): the Scroll feel the owner uses (Smoother)
     * already keeps the pre-drawn edges for 180 s and GeckoEngine.applyScrollFeel sets that LIVE at every engine start, over the run's value; the arm's 15 s would be SHORTER than what Kestrel does.
     */
    val RETIRED: Set<String> = setOf("hw2", "fps30", "fontations", "jitoff", "nocaptchaobs", "noformfill", "defer_decode", "gcsmall", "scroll0", "scroll2", "shaders_lazy", "dp_expiry")

    /**
     * ATV4b (owner 2026-12-12; research/AUTOTUNE_V4_FOCUS.md section 2): arms that the owner's own runs on this tablet already MEASURED (2025-11-25, 11-28, 12-12 Snapshot + Standard), every
     * result inside the noise: a Focused run never plans them (Standard and Overnight still may). bytecode -1.0/+0.6 %, dither -1.3/-0.2 %, gcpar -2.3 %, nursery -1.1/-0.8 %, proc2 -0.4/+3.3 %,
     * stylo2 -3.0/-0.2/+1.1 %, wrpaths +0.8/0.0 %, wrpaths_swgl +0.4 % (processor drawing only), wr_partial +0.4 %, clips_free +0.5 %, hw1 = the owner's own setting since 2026-12-05.
     * ATV5d: wr_tiles512 -2.1 % (95 % range -4.6..+0.5 %, stopped: cannot reach 2 %) in the first Focused run (2026-12-12 151558; its tablet history line has no upper bound yet).
     * Arms measured from now on are remembered by the tablet itself ([OptReport.measuredIds]).
     */
    val MEASURED: Set<String> = setOf("bytecode", "dither", "gcpar", "nursery", "proc2", "stylo2", "wrpaths", "wrpaths_swgl", "wr_partial", "clips_free", "hw1", "wr_tiles512")

    /** ATV4b: what one arm changes, as one number (the tablet's history remembers an arm as measured only for exactly these changes: a later catalog that changes its value makes it new again). */
    fun armHash(e: Experiment): Int = e.changes.joinToString(",") { c -> when (c) { is Change.Pref -> "p:${c.name}=${c.value}"; is Change.Flip -> "f:${c.name}"; is Change.Setting -> "s:${c.prefKey}=${c.value}" } }.hashCode()

    private fun p(n: String, v: String) = Change.Pref(n, v)

    val all: List<Experiment> = listOf(
        Experiment("hw1", "Hardware drawing (graphics chip, Mali fixes)", "Browsers that draw on the graphics chip are far smoother than processor drawing; Mozilla's Mali bug reports name two engine paths this switches off.", Group.DRAW,
            listOf(Change.Setting("draw_trial", 1)), restart = true, prior = 0.9, askGlitch = true, memLimitMb = 80),
        Experiment("hw2", "Hardware drawing, no helper process", "The same, with the renderer inside the main process and no compile-everything at start.", Group.DRAW,
            listOf(Change.Setting("draw_trial", 2)), restart = true, prior = 0.5, askGlitch = true, memLimitMb = 80),
        Experiment("fps30", "Calmer redrawing (30 a second)", "Half the drawing work for animated pages.", Group.DRAW, listOf(Change.Setting("lab_fps30", 1, true)), restart = true, prior = 0.5),
        Experiment("dither", "Cheaper gradients", "No dithering of gradients: less work per pixel when the processor draws.", Group.DRAW, listOf(Change.Setting("lab_dither", 1, true)), restart = true, prior = 0.3),
        // ATV3c: the two path switches were FLIPS; the engine reads true for both on this tablet (run 2026-12-12), so a flip tested "off" under a title that said "new path drawing". Now explicit and titled by what is set.
        Experiment("wrpaths", "WebRender's own path drawing off", "Firefox 161's own path drawing is on in this engine; this tests the older way of drawing shapes and outlines.", Group.DRAW, listOf(p("gfx.webrender.paths", "false")), restart = true, prior = 0.15, askGlitch = true),
        Experiment("wrpaths_swgl", "WebRender's own path drawing off in the processor renderer", "The software-renderer switch of the same feature, off.", Group.DRAW, listOf(p("gfx.webrender.paths.swgl", "false")), restart = true, prior = 0.15, needsSoftware = true),
        Experiment("fontations", "Rust font reader (161)", "Firefox 161's font reader: possibly cheaper text layout.", Group.DRAW, listOf(Change.Flip("gfx.font_rendering.fontations.enabled")), restart = true, prior = 0.15),
        Experiment("defer_decode", "No decoding of hidden pictures (161)", "Pictures that are not on screen are not decoded: less work and memory while scrolling.", Group.DRAW, listOf(Change.Flip("image.decode.defer_if_not_visible")), restart = true, prior = 0.3),
        // HWA1d (Gemini G1/G2, Muse G1/G3, own audit G2/G3): what the graphics-chip mode switches off or pays at every start, one at a time, only while the chip draws, each with the glitch question (bands of
        // missing text were the reason for all of them). GeckoPrefs.drawLines leaves out every name an Auto-tune run sets, so a value here is never a second YAML key.
        Experiment("shaders_lazy", "Drawing programs compiled when needed", "The graphics chip's programs are compiled when a page first needs them, not all of them at every start (nothing is kept between starts with the fixes).", Group.DRAW,
            listOf(p("gfx.webrender.precache-shaders", "false")), restart = true, prior = 0.3, hardwareOnly = true, askGlitch = true),
        Experiment("shaders_disk", "Keep the compiled drawing programs", "The graphics chip's compiled programs are saved and used again at the next start (one of the three Mali fixes switched this off).", Group.DRAW,
            listOf(p("gfx.webrender.program-binary-disk", "true")), restart = true, prior = 0.38, hardwareOnly = true, askGlitch = true),
        Experiment("wr_partial", "Redraw only what changed", "The graphics chip redraws only the changed part of the screen (a caret, a spinner) instead of all of it.", Group.DRAW,
            listOf(p("gfx.webrender.max-partial-present-rects", "1"), p("gfx.webrender.allow-partial-present-buffer-age", "true")), restart = true, prior = 0.3, hardwareOnly = true, askGlitch = true),
        Experiment("wr_pbo", "Picture uploads through upload buffers", "Pictures and text reach the graphics chip without the drawing thread waiting for each upload.", Group.DRAW,
            listOf(p("gfx.webrender.pbo-uploads", "true")), restart = true, prior = 0.34, hardwareOnly = true, askGlitch = true),
        Experiment("wr_scissor", "Clear only the changed part of a cache", "The graphics chip clears only the changed part of a drawing cache.", Group.DRAW,
            listOf(p("gfx.webrender.scissored-cache-clears.enabled", "true")), restart = true, prior = 0.26, hardwareOnly = true, askGlitch = true),
        // BRV2 (owner 2026-12-12: "Brave browser runs claude.ai sites much smoother"; research/BRAVE_SMOOTH.md section 7): Mozilla's own default is the OPTIMIZED shader variants (blocked only on Mali-T6xx,
        // bug 1689064); the graphics-chip mode switched them off together with two other paths as a guess against the bands, and no run ever tested that switch alone. The unoptimized ones cost the chip more per pixel.
        Experiment("wr_optshaders", "Optimized drawing programs", "The graphics chip uses Mozilla's optimized versions of its drawing programs (Firefox's own default); one of the three Mali fixes switched them off as a guess against the bands of missing text.", Group.DRAW,
            listOf(p("gfx.webrender.use-optimized-shaders", "true")), restart = true, prior = 0.5, hardwareOnly = true, askGlitch = true),
        Experiment("bytecode", "Compile scripts on first sight", "The compiled form of a script is saved the first time, not the second.", Group.SCRIPT, listOf(Change.Setting("lab_bytecode", 1, true)), restart = true, prior = 0.3),
        Experiment("gcpar", "Parallel script clean-up", "The script engine's memory clean-up may use more than one core.", Group.SCRIPT, listOf(Change.Setting("lab_gcpar", 1, true)), restart = true, prior = 0.3),
        Experiment("gcsmall", "Small-device script memory growth", "Mozilla's own growth factors for devices with under 512 MB: less memory held, more clean-up work.", Group.SCRIPT,
            listOf(p("javascript.options.mem.gc_high_frequency_small_heap_growth", "120"), p("javascript.options.mem.gc_high_frequency_large_heap_growth", "110"), p("javascript.options.mem.gc_low_frequency_heap_growth", "110")), restart = true, prior = 0.25),
        Experiment("nursery", "Smaller script nursery", "A smaller young-object area: less memory, more frequent small clean-ups.", Group.SCRIPT, listOf(p("javascript.options.mem.nursery.max_kb", "16384")), restart = true, prior = 0.2),
        Experiment("jitoff", "No off-thread first-level compiling (strategy 0, retired)", "The opposite of its old title: strategy 0 keeps the first-level compiler on the main thread.", Group.SCRIPT, listOf(p("javascript.options.baselinejit.offthread_compilation_strategy", "0")), restart = true, prior = 0.15),
        // HWA1d (research/HWA1_VERIFICATION_2026-12-11.md): the engine's own default is 2 (ahead of time only); 3 also compiles on a helper core when a running script needs it
        Experiment("jit3", "Compile scripts off the main thread (strategy 3)", "The first-level compiler also works on a helper core when a running script needs it, not only ahead of time.", Group.SCRIPT, listOf(p("javascript.options.baselinejit.offthread_compilation_strategy", "3")), restart = true, prior = 0.4),
        Experiment("stylo2", "Two style threads", "Fewer threads fighting for four slow cores.", Group.CPU, listOf(p("layout.css.stylo-threads", "2")), restart = true, prior = 0.3),
        Experiment("nocaptchaobs", "No captcha-frame watchers", "A Mozilla observer that only feeds counters runs inside every captcha and bot-check frame.", Group.CPU, listOf(p("captchadetection.actor.enabled", "false")), restart = true, prior = 0.25),
        Experiment("noformfill", "No password and form-history work", "Kestrel keeps no logins; the engine's per-keystroke form work is not needed.", Group.CPU, listOf(p("signon.rememberSignons", "false"), p("browser.formfill.enable", "false")), restart = true, prior = 0.2),
        // EVERY experiment starts in a fresh engine process (lab v12: after the first LIVE setting change of a run no benchmark page ever loaded again on the emulator; the engine applies the scroll feel itself when it starts)
        Experiment("scroll0", "Scroll feel: Standard", "The least pre-drawing: less memory and drawing work per scroll.", Group.UI, listOf(Change.Setting("scroll_feel", 0)), restart = true, prior = 0.4),
        Experiment("scroll2", "Scroll feel: Smoothest", "The most pre-drawing: fewer blank edges while scrolling.", Group.UI, listOf(Change.Setting("scroll_feel", 2)), restart = true, prior = 0.3, memLimitMb = 80),
        Experiment("clips_free", "No limit on looping clips", "Page clips play as the page wants (the limiter is switched off).", Group.UI, listOf(Change.Setting("limit_clips", 0, true)), restart = true, prior = 0.1),
        Experiment("proc2", "Second content process", "A second page process for the engine: more memory, possibly less waiting.", Group.MEMORY, listOf(p("dom.ipc.processCount", "2")), restart = true, prior = 0.2, memLimitMb = 140),
        // ATV2 B11 (research/AUTOTUNE_V2_VERIFICATION.md: Muse B1/C4, Gemini; every name FOUND in GeckoView 162 and held by tools/check-gecko-prefs.sh). An arm whose value the engine already runs is skipped by the run itself.
        Experiment("wr_batched", "Batched picture uploads", "The graphics chip gets many small pictures in one upload instead of one by one (one of the Mali fixes switched this off).", Group.DRAW,
            listOf(p("gfx.webrender.batched-texture-uploads", "true")), restart = true, prior = 0.34, hardwareOnly = true, askGlitch = true),
        Experiment("wr_tiles512", "Smaller picture-cache tiles", "The page is cached in 512-pixel tiles instead of the engine's own size: less redrawn when a small part changes.", Group.DRAW,
            listOf(p("gfx.webrender.picture-tile-width", "512"), p("gfx.webrender.picture-tile-height", "512")), restart = true, prior = 0.26, askGlitch = true),
        Experiment("dp_expiry", "Keep the pre-drawn edges for 15 s", "The area drawn around the screen for scrolling is kept for 15 seconds after the page stops moving, so a scroll back is not drawn again.", Group.UI,
            listOf(p("apz.displayport_expiry_ms", "15000")), restart = true, prior = 0.28),
        Experiment("imgcache", "Larger decoded-picture cache", "More decoded pictures kept (a twelfth of the memory instead of a twentieth) and only half of them thrown away when memory runs short.", Group.MEMORY,
            listOf(p("image.mem.surfacecache.size_factor", "12"), p("image.mem.surfacecache.discard_factor", "2")), restart = true, prior = 0.15, memLimitMb = 100),
        Experiment("memcache32", "Smaller page memory cache (32 MB)", "Half of Kestrel's 64 MB memory cache for page files: less memory held, more read from the disk cache.", Group.MEMORY,
            listOf(p("browser.cache.memory.capacity", "32768")), restart = true, prior = 0.22),
        Experiment("bfcache4", "Four pages kept for Back", "Four recent pages stay ready in memory for the Back button instead of six.", Group.MEMORY,
            listOf(p("browser.sessionhistory.max_total_viewers", "4")), restart = true, prior = 0.1),
        Experiment("stylo1", "One style thread", "Page styles are worked out on one thread: no thread pool fighting the page for four slow cores.", Group.CPU,
            listOf(p("layout.css.stylo-threads", "1")), restart = true, prior = 0.25),
        Experiment("noprelaunch", "No spare page process", "The engine does not start a spare page process ahead of time: less memory, a slower first page in a new process.", Group.MEMORY,
            listOf(p("dom.ipc.processPrelaunch.enabled", "false")), restart = true, prior = 0.2),
    )

    fun byId(id: String): Experiment? = all.firstOrNull { it.id == id }

    /** App settings that the engine reads only when it starts (the experiment says `restart`): changing one needs a new engine process, like an engine preference does. */
    fun restartSettingKeys(): Set<String> = all.filter { it.restart }.flatMap { it.settingChanges() }.map { it.prefKey }.toSet()

    /** Every app setting key the catalog can change, with whether it is stored as a boolean (the runner needs the type to write it). */
    fun settingKeys(): Map<String, Boolean> = all.flatMap { it.settingChanges() }.associate { it.prefKey to it.bool }

    /**
     * Names and key patterns an experiment may never touch (privacy, security, anything that sends data). A catalog test holds every change to this list, so a later edit cannot slip one in.
     */
    private val denied = Regex("(shield|tracking|trackingprotection|https|upgrade|fingerprint|resistfingerprinting|cookie|cert|security|sandbox|trr|doh|dns|safebrowsing|permission|telemetry|geo|webrtc|referrer|proxy|ech|tls|ssl|pkcs|privacy|private|datareporting|healthreport|upload|crash|collect|consent|report)", RegexOption.IGNORE_CASE)

    /** Exact names a word of [denied] catches by accident: `upload` is there for telemetry uploads, these are the graphics chip's texture upload paths (HWA1d wr_pbo, ATV2 wr_batched). Nothing else, never a pattern. */
    private val notPrivacy = setOf("gfx.webrender.pbo-uploads", "gfx.webrender.batched-texture-uploads")

    fun isAllowed(c: Change): Boolean = c.key in notPrivacy || !denied.containsMatchIn(c.key)

    /** Every engine preference name the catalog can write or flip (read by tools/check-gecko-prefs.sh: each must exist in the pinned engine). */
    fun engineNames(): List<String> = all.flatMap { e -> e.changes.mapNotNull { c -> when (c) { is Change.Pref -> c.name; is Change.Flip -> c.name; is Change.Setting -> null } } }.distinct()
}
