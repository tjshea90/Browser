package app.kestrel.browser

import android.content.Context
import java.io.File

/**
 * The Gecko preference list (assets/gecko-prefs.txt) turned into the YAML config that GeckoRuntimeSettings.Builder.configFilePath reads before the engine starts
 * (research/GECKO_SPEED.md section 1). Rewritten at every start, but only when its content changed.
 */
object GeckoPrefs {
    /**
     * `name = value` lines -> `prefs:` YAML. Blank lines and `#` comments are skipped; a malformed line is skipped (never fatal).
     * [overrides] (the emulator's pref sweep, DEBUG builds only, see [writeConfig]) are `name=value` lines in the same grammar: an override replaces the base line of the same name (a duplicate YAML key would
     * be an error), and the value `-` removes the pref (the engine's own default applies).
     */
    fun yaml(text: String, overrides: List<String> = emptyList()): String {
        val over = LinkedHashMap<String, String>()
        for (raw in overrides) {
            val eq = raw.indexOf('=')
            if (eq <= 0) continue
            over[raw.substring(0, eq).trim()] = raw.substring(eq + 1).trim()
        }
        val sb = StringBuilder("prefs:\n")
        for (raw in text.lineSequence()) {
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("#")) continue
            val eq = line.indexOf('=')
            if (eq <= 0) continue
            val name = line.substring(0, eq).trim()
            if (over.containsKey(name)) continue
            val value = line.substring(eq + 1).trim()
            if (!NAME.matches(name)) continue
            if (valueOk(value)) sb.append("  ").append(name).append(": ").append(value).append('\n')
        }
        for ((name, value) in over) if (value != "-" && NAME.matches(name) && valueOk(value)) sb.append("  ").append(name).append(": ").append(value).append('\n')
        return sb.toString()
    }

    private fun valueOk(value: String): Boolean = value == "true" || value == "false" || INT.matches(value) || (value.length >= 2 && value.startsWith("\"") && value.endsWith("\"") && !value.substring(1, value.length - 1).contains('"'))

    /**
     * The Network lab switches that are ON, as `prefs:` entries: a preference that the engine reads only once is not changed by a live `setGeckoPref` after start-up, so the switches are also
     * part of the config file the engine reads BEFORE it starts (the live path in GeckoEngine.applyLab covers changes while it runs). Off = no line: the engine's own default.
     */
    internal fun labLines(p: app.kestrel.browser.data.Prefs): String = buildString {
        if (p.labBuffer) append("  network.buffer.cache.size: 32768\n")
        if (p.labFontDelay) append("  gfx.downloadable_fonts.fallback_delay: 500\n")
        if (p.labDnsPrefetch && p.dataSaver == app.kestrel.core.shield.DataSaver.OFF) append("  dom.prefetch_dns_for_anchor_https_document: true\n")
        if (p.labFps30) append("  layout.frame_rate: 30\n")      // PERF14: 30 redraws a second at most (the engine's own value is -1: every screen refresh); A/B in the digest: pages' own load timing split by this setting
        if (p.labSpec > 0) { append("  dom.speculation_rules.enabled: true\n"); append("  dom.speculation_rules.prefetch.dry_run: ").append(p.labSpec == 1).append('\n') }
    }

    /**
     * PERF22 (research/LOW_END_PLAYBOOK.md): the engine experiments of the Network lab, in the `name=value` grammar of [yaml]'s overrides (a value that is also in gecko-prefs.txt REPLACES it: a duplicate YAML key would
     * be an error). Off = nothing here: the engine's own value or the one in gecko-prefs.txt. Every name exists in the pinned GeckoView (tools/check-gecko-prefs.sh reads these strings too).
     */
    internal fun labOverrides(p: app.kestrel.browser.data.Prefs): List<String> = buildList {
        if (p.labDither) add("gfx.webrender.dithering=false")                              // no dithering of gradients: less per-pixel work in CPU drawing, a little banding in smooth gradients
        if (p.labBytecode) add("dom.script_loader.bytecode_cache.strategy=-1")              // the compiled form of a script is saved the first time it is seen, not after the second load
        if (p.labGcPar) add("javascript.options.mem.gc_parallel_marking=true")              // the script engine's clean-up marks on more than one thread
        if (p.labJsCache) add("dom.script_loader.experimental.navigation_cache=true")       // SPD2: a script that ran once runs again from memory on the site's next page (the extension must know: [jsCacheRunning])
        addAll(pageProcLines(p.pageProcs))                                                  // CPF1 F2: before the Auto-tune lines, so a run that tests the process count still decides it
        for ((name, value) in app.kestrel.browser.optimizer.OptimizerApply.parseEngine(p.optPrefs)) add("$name=$value")   // OPT1: what an Auto-tune run asked for (only names of its catalog)
        for ((name, value) in app.kestrel.core.gfx.DrawTrial.overrides(p.drawTrial)) add("$name=$value")   // PERF25: names gecko-prefs.txt already sets (the shader precompile at start)
    }

    /**
     * CPF1 F2 (research/CPF1_CLAUDE_PROTON_FREEZE.md): two page processes unless the person chose One. The engine's own selector (MinTabSelector, read in libxul of the pinned AAR) puts a new tab in the process
     * with fewer tabs, so claude.ai loading its thousand modules no longer stops Proton in the other one. No idle spare process is started ahead of time (prelaunch off): the second one starts with the second live tab.
     */
    internal fun pageProcLines(choice: Int): List<String> = buildList {   // (written with add("name=...") so tools/check-gecko-prefs.sh holds both names to the real engine in CI)
        if (choice != 1) { add("dom.ipc.processCount=2"); add("dom.ipc.processPrelaunch.enabled=false") }
    }

    /**
     * PERF7c (owner 2026-11-22, two screenshots: horizontal bands of text missing on claude.ai, the pornhub loading circle cut at the bottom; research/PAINT_GLITCH.md): the shortcuts of the engine's graphics
     * renderer (WebRender) that redraw or upload only PART of a frame or a texture. A driver that gets one of them wrong leaves exactly such bands undrawn. "Safe drawing" turns them off: whole clears, one
     * texture upload at a time, no partial presents. A little more graphics work per frame (the picture is 600 x 973), no change to what a page does. Every name exists in the pinned GeckoView (tools/check-gecko-prefs.sh).
     */
    internal fun drawLines(p: app.kestrel.browser.data.Prefs): String = buildString {
        // HWA1d (Muse G1): a name an Auto-tune run sets is left out here, so the run's value (an override in [labOverrides]) is the only line of that name (a second YAML key would be an error or a coin toss)
        val opt = app.kestrel.browser.optimizer.OptimizerApply.parseEngine(p.optPrefs).keys
        fun line(name: String, value: String) { if (name !in opt) append("  ").append(name).append(": ").append(value).append('\n') }
        // GL2b (owner 2026-11-26, research/PAINT_GLITCH.md): ALWAYS written, whatever the old "Safe drawing" switch says. The alpha108 uploads showed the tablet drawing with the switch OFF = every engine shortcut at its
        // default, the mode that cut text and pictures into bands; nothing measured says the shortcuts buy speed, and they cost nothing while the processor draws.
        line("gfx.webrender.scissored-cache-clears.enabled", "false")
        line("gfx.webrender.batched-texture-uploads", "false")
        line("gfx.webrender.max-partial-present-rects", "0")
        line("gfx.webrender.allow-partial-present-buffer-age", "false")
        // PERF10b: the alpha94 uploads proved the four above reached the engine (engine draw-prefs line) and the bands stayed. Texture uploads through mapped upload buffers (PBO) are the next shortcut that can
        // leave some rows of a glyph or tile not yet written when the page is busy: plain uploads instead (research/PAINT_GLITCH.md, 2026-11-22).
        line("gfx.webrender.pbo-uploads", "false")
        // PERF25: the hardware drawing TRIAL (core DrawTrial): the graphics chip draws with the Mali paths Mozilla's own bugs name switched off. A trial and CPU drawing exclude each other: while a trial runs, Software drawing is not written.
        for ((name, value) in app.kestrel.core.gfx.DrawTrial.lines(p.drawTrial)) line(name, value)
        // PERF10b: CPU drawing (software WebRender). Mozilla's own text-band bug threads name it as the one switch that always removes this fault family; slower, so OFF unless the person turns it on.
        if (app.kestrel.core.gfx.DrawTrial.softwareDrawing(p.labSoft, p.drawTrial)) append("  gfx.webrender.software: true\n")
    }

    /**
     * YL2 (core PageA11y, research/YTLITE_SAME_TABLET_2026-12-03.md section 10): the engine's own accessibility is switched off for this run when no screen reader needs it. GeckoView starts that engine
     * (a second copy of every page for assistive apps, and a message to Android at every focus, text and scroll change) as soon as ANY accessibility service is on; the owner's tablet has two of them. The
     * preference is read once, at the engine's start, from this very config file. Off = no line: the engine decides by itself. AX1c: the line is written whether or not a service is on at the start, because a service
     * switched on later reaches the engine live (research/A11Y_REVIEWS_2026-12-03.md, rows A2 and B5).
     */
    internal fun a11yLines(forceOff: Boolean): String = buildString {
        if (forceOff) append("  accessibility.force_disabled: 1\n")
    }

    @Volatile private var a11yGuarded = false
    @Volatile private var a11yForceOff = false

    /**
     * YL2: ONCE per process, called by GeckoEngine.create at the REAL engine start, just before the config file is written (a process that was started only for a background job never starts the engine, so it must
     * neither set the start mark nor count as a start that did not settle). The rule is core PageA11y.forceOff (the choice in Settings, what Android says about services and screen readers right now); the safety
     * net is PageA11y.atStart: a start with the preference in force leaves [app.kestrel.browser.data.Prefs.a11yStart], the engine's first steady picture takes it away, and two starts in a row that never settled put
     * the choice back to Always on, so the person never meets a browser that will not open because of this preference. Any failure here only means the engine decides by itself.
     */
    fun a11yEngineStarting(ctx: Context, p: app.kestrel.browser.data.Prefs) {
        if (a11yGuarded) return
        a11yGuarded = true
        try {
            val q = app.kestrel.browser.diag.A11yState.quick(ctx)
            val want = app.kestrel.core.a11y.PageA11y.forceOff(p.a11yMode, q.screenReader)      // AX1c: Automatic does not ask which services are on (GeckoView follows Android's accessibility state live)
            val plan = app.kestrel.core.a11y.PageA11y.atStart(want, markLeft = p.a11yStart != 0L, fails = p.a11yFails.toInt())
            if (plan.gaveUp) {
                p.a11yBefore = p.a11yMode      // DSW1a: the browser's message can put this choice back
                p.selfSwitchAt = System.currentTimeMillis()
                p.a11yMode = app.kestrel.core.a11y.PageA11y.ON; p.a11yWhy = app.kestrel.core.a11y.PageA11y.GAVE_UP_NOTE
                app.kestrel.browser.diag.Health.log("engine", "a11y", "gave up: " + app.kestrel.core.a11y.PageA11y.GAVE_UP_NOTE + " (was " + app.kestrel.core.a11y.PageA11y.modeName(p.a11yBefore) + ")")
                app.kestrel.browser.diag.LiveDiag.saveSoon()   // DSW1b
            }
            p.a11yFails = plan.fails.toLong()
            p.a11yStart = if (plan.forceOff) System.currentTimeMillis() else 0L
            a11yForceOff = plan.forceOff
            app.kestrel.browser.diag.A11yState.record(plan.forceOff, plan.gaveUp)
        } catch (e: Throwable) { a11yForceOff = false; try { app.kestrel.browser.diag.Health.log("engine", "a11y-decide-failed", e.javaClass.simpleName) } catch (x: Throwable) { /* never block the engine's start */ } }      // never block the engine's start; AUD7 N14: but say so in Diagnostics
    }

    @Volatile private var trialGuarded = false

    /**
     * VF2d-4c: the drawing mode the engine of THIS process was started with (null until [GeckoEngine] creates the runtime). The engine reads the config once per process, so this stays true until the process ends,
     * whatever Settings says later; Settings compares it with the saved choice ([app.kestrel.core.gfx.DrawGuard.waitingForRestart]).
     */
    @Volatile var startedMode: app.kestrel.core.gfx.DrawGuard.Mode? = null
        private set

    /**
     * VF2e-1: the Settings switches the engine reads only when its process starts, name -> a text of their value (a change of the text = a change of the switch). The names are the ones the person sees in Settings.
     * Not in here: the Network lab switches that GeckoEngine.applyLab (and the video ones of applyVideo) also set live, they apply at once.
     */
    internal fun startOnly(p: app.kestrel.browser.data.Prefs): Map<String, String> = linkedMapOf(
        "How pages are drawn" to (drawLines(p) + app.kestrel.core.gfx.DrawTrial.overrides(p.drawTrial).joinToString(",")),
        "Calmer redrawing" to p.labFps30.toString(),
        "Cheaper gradients" to p.labDither.toString(),
        "Compile scripts on first load" to p.labBytecode.toString(),
        "Parallel script clean-up" to p.labGcPar.toString(),
        "Keep scripts in memory" to p.labJsCache.toString(),   // SPD2: the page processes read it when they start
        "Page processes" to p.pageProcs.toString(),          // CPF1 F2: the process count is read once, when the engine starts
        "Page accessibility" to p.a11yMode.toString(),      // VF2k: read once per process (a11yEngineStarting), so a change waits for a real restart
        "Downloads at the same time" to p.dlActive.toString(),   // DownloadController.init builds its Config once per process
        "Connections per download" to p.dlConns.toString(),
        "Auto-tune settings" to p.optPrefs,
    )

    @Volatile private var startedOnly: Map<String, String>? = null

    /**
     * SPD2: the engine of THIS process was started with the script memory cache on. The Shields extension is told with every page answer (ShieldsBridge.pageConfig, 8th field): a script the engine runs from memory never
     * reaches the blocker, so the extension empties that memory when a site is judged again. It follows what the engine runs with, not the switch, which counts only after a restart.
     */
    @Volatile var jsCacheRunning = false
        private set

    /** The names of the start-only switches changed since this process started its engine (empty before it started). Cheap: a few string builds, no file or engine call. */
    fun changedSinceStart(p: app.kestrel.browser.data.Prefs): List<String> = app.kestrel.core.gfx.StartOnly.changed(startedOnly, startOnly(p))

    /** Called once, right before the first GeckoRuntime.create of the process, after the config file was written from [p]. */
    internal fun noteEngineStarted(p: app.kestrel.browser.data.Prefs) {
        if (startedMode == null) { startedMode = app.kestrel.core.gfx.DrawGuard.mode(p.labSoft, p.drawTrial); startedOnly = startOnly(p) }
        if (p.labJsCache) jsCacheRunning = true
    }

    /**
     * PERF25: once per process, BEFORE the config file is written. A trial start leaves a mark ([app.kestrel.browser.data.Prefs.drawTrialStart]) that the engine's first steady picture takes away; a mark that is still
     * there means the last start with the trial never steadied (the graphics driver killed the app or hung it): the trial switches itself off now, so the person never meets a browser that will not open.
     */
    private fun guardTrial(ctx: Context, p: app.kestrel.browser.data.Prefs) {
        if (trialGuarded) return
        trialGuarded = true
        // GL2b: a tablet found drawing with the plain graphics chip (trial off, Software drawing off: an old setting or an old backup) is moved to the trial with the fixes, once per start.
        // DSW1e (tablet upload 2026-12-12 17:07 UTC: alpha158 started the engine in the PLAIN mode): this used to be skipped while an Auto-tune run was unfinished, a PAUSED one included. A run only writes
        // the trial number (its base), never Software drawing, so a run whose base had the processor (trial 0) plus the person's own choice of the graphics chip (Software drawing off) IS the plain mode, and a
        // paused run writes its base at every start. No run ever means the plain mode (Settings offers only the processor or the chip with the fixes), so it is left during a run too.
        app.kestrel.core.gfx.DrawGuard.leavePlain(p.labSoft, p.drawTrial)?.let { to ->
            val run = autoTuneActive(ctx)
            p.drawTrial = to; p.drawTrialStart = 0L; if (!run) p.drawNote = app.kestrel.core.gfx.DrawGuard.LEFT_PLAIN_NOTE
            app.kestrel.browser.diag.Health.log("engine", "draw-guard", "left plain mode" + (if (run) " (an unfinished Auto-tune run wrote trial 0 while Software drawing was off)" else "") + ": " + app.kestrel.core.gfx.DrawGuard.LEFT_PLAIN_NOTE)
            app.kestrel.browser.diag.LiveDiag.saveSoon()
        }
        val trial = p.drawTrial
        if (trial == 0) { if (p.drawTrialStart != 0L) p.drawTrialStart = 0L; p.drawTrialFails = 0L; return }
        // VF2h (owner 2026-12-05: "every time i restart kestrel, it goes back to processor mode"): ONE start that left its mark is not a failed driver (leaving the app or restarting it takes the mark away now,
        // see BrowserActivity.endStartMarks); two in a row are. The count rides in the saved settings so a kill between the two cannot lose it.
        val plan = app.kestrel.core.gfx.DrawTrial.atStart(trial, markLeft = p.drawTrialStart != 0L, fails = p.drawTrialFails.toInt())
        p.drawTrialFails = plan.fails.toLong()
        if (plan.switchOff) {
            trialSwitchedOff(ctx, p, "two starts in a row with '" + app.kestrel.core.gfx.DrawTrial.label(trial) + "' ended while the app was in front, before the engine had drawn for 15 seconds, so it was switched off")
        } else {
            p.drawTrialStart = System.currentTimeMillis()
            app.kestrel.browser.diag.Health.log("engine", "draw-trial", "start: " + app.kestrel.core.gfx.DrawTrial.label(trial) + (if (plan.fails > 0) " (the last start ended early: " + plan.fails + " in a row)" else ""))
        }
    }

    /**
     * DSW1c: the engine drew a whole test page on the Auto-tune screen, so this start settled, exactly like 15 s of drawing in the browser (BrowserActivity.drawTrialSteadyNow). Before, only the browser screen
     * took the start marks away: a process that showed only the Auto-tune screen (its restarts, the video test, the report) and then ended kept them, and two of those in a row looked like a graphics driver
     * that stops the app from opening.
     */
    internal fun startSettled(p: app.kestrel.browser.data.Prefs, why: String) {
        if (p.drawTrialStart != 0L) { p.drawTrialStart = 0L; p.drawTrialFails = 0L; app.kestrel.browser.diag.Health.log("engine", "draw-trial", "steady: $why") }
        if (p.a11yStart != 0L) { p.a11yStart = 0L; p.a11yFails = 0L; app.kestrel.browser.diag.Health.log("engine", "a11y", "steady: $why") }
    }

    /** An Auto-tune run that still holds the settings (running, or paused in this process with a tested setting on) owns the drawing configuration of its steps. LDR1: a run that waits with the person's settings back owns nothing. */
    internal fun autoTuneActive(ctx: Context): Boolean =
        try { app.kestrel.browser.optimizer.OptimizerStore.load(ctx)?.holdsSettings == true } catch (e: Exception) { false }

    /**
     * GL2b: the hardware trial ends itself (a start that never steadied, an early crash of the page process). It lands on the PROCESSOR (Software drawing on), never on the plain graphics chip: the trial's old
     * fallback was "the setting above", which was the mode that cut text and pictures. During an Auto-tune run only the trial number goes back (the run restores the person's own settings itself).
     */
    internal fun trialSwitchedOff(ctx: Context, p: app.kestrel.browser.data.Prefs, why: String) {
        p.drawTrialWhy = why
        p.drawTrial = 0; p.drawTrialStart = 0L; p.drawTrialFails = 0L
        if (!autoTuneActive(ctx)) {
            p.labSoft = app.kestrel.core.gfx.DrawGuard.TRIAL_FALLBACK_SOFT
            p.drawNote = "the graphics chip stopped drawing steadily ($why); Kestrel draws with the processor until you choose the graphics chip again in Settings"
            p.selfSwitchAt = System.currentTimeMillis()   // DSW1a: the browser tells the person once
        }
        app.kestrel.browser.diag.Health.log("engine", "draw-trial", "reverted: $why" + (if (autoTuneActive(ctx)) " (an Auto-tune run is active: only the trial number went back)" else " (now the processor draws)"))
        app.kestrel.browser.diag.LiveDiag.saveSoon()   // DSW1b: the line that explains a self-switch is never left to the next 25-line flush
    }

    /**
     * Writes filesDir/gecko-config.yaml (if the content differs) and returns its path. [warm] = the config warm-up thread (GeckoEngine.prewarmConfig), which runs BEFORE [a11yEngineStarting] has decided this run's
     * accessibility line: AUD6 (Gemini r3 F8) it used to write the file without the line and the UI thread wrote it back with it a moment later, two writes at every cold start on the owner's tablet (Automatic, no
     * screen reader). Now the warm-up leaves a file alone that differs from it only by that line; the UI thread's call (the real start) writes what this run needs, usually nothing.
     */
    @Synchronized fun writeConfig(ctx: Context, warm: Boolean = false): String { // (the config warm-up thread of GeckoEngine.prewarmConfig and the UI thread both call it)
        val text = try { ctx.assets.open("gecko-prefs.txt").bufferedReader().use { it.readText() } } catch (e: Exception) { app.kestrel.browser.diag.Health.log("engine", "prefs-asset-unreadable", e.javaClass.simpleName); "" }   // AUD7 N14: an empty config was silent
        // DEBUG builds only (the emulator's pref sweep, LAB5b): `setprop debug.kestrel.gp1 "javascript.options.parallel_marking=true"` .. gp8 (one pref per property: a system property holds 91 characters),
        // then a restart. The same grammar as gecko-prefs.txt; `name=-` removes a pref. A release build never reads a property (DebugProps.get answers null).
        val sweep = (1..8).mapNotNull { app.kestrel.browser.diag.DebugProps.get(ctx, "debug.kestrel.gp$it") }
        if (sweep.isNotEmpty()) app.kestrel.browser.diag.Health.log("engine", "sweep", sweep.joinToString(" ; "))
        app.kestrel.browser.optimizer.OptimizerGuard.beforeEngine(ctx)      // OPT1: a run that is active decides the start configuration (and puts the person's own back after a failed start or a closed app)
        guardTrial(ctx, app.kestrel.browser.data.Prefs.get(ctx))     // PERF25: before anything reads the trial number
        val base = yaml(text, sweep + labOverrides(app.kestrel.browser.data.Prefs.get(ctx))) + labLines(app.kestrel.browser.data.Prefs.get(ctx)) + drawLines(app.kestrel.browser.data.Prefs.get(ctx))
        // DEBUG builds only (the emulator rig): `setprop debug.kestrel.moz_log "nsHttp:5,nsSocketTransport:5"` and restart makes Gecko log those modules to files/gecko-moz.log
        // (adb: run-as <package> cat files/gecko-moz.log). The value is restricted to module:level pairs so nothing else can ride into the engine's environment.
        val env = app.kestrel.browser.diag.DebugProps.get(ctx, "debug.kestrel.moz_log")?.takeIf { LOG_SPEC.matches(it) }?.let {
            "env:\n  MOZ_LOG: \"$it\"\n  MOZ_LOG_FILE: \"" + File(ctx.filesDir, "gecko-moz.log").path + "\"\n"
        } ?: ""
        val yaml = base + a11yLines(a11yForceOff) + env
        val f = File(ctx.filesDir, "gecko-config.yaml")
        val old = runCatching { f.readText() }.getOrNull()
        if (old == yaml) return f.path
        if (warm && !a11yGuarded && old == base + a11yLines(!a11yForceOff) + env) return f.path   // AUD6 F8: only the not-yet-decided accessibility line differs: the real start decides and writes
        f.writeText(yaml)
        return f.path
    }

    private val LOG_SPEC = Regex("([A-Za-z0-9_]+:[0-9],?){1,12}")
    private val NAME = Regex("[A-Za-z0-9_.-]+")
    private val INT = Regex("-?[0-9]+")
}
