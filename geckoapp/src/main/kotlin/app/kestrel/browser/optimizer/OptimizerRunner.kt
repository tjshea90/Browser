package app.kestrel.browser.optimizer

import android.app.Activity
import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.os.Process
import android.os.SystemClock
import android.system.Os
import android.system.OsConstants
import app.kestrel.browser.Flavor
import app.kestrel.browser.Io
import app.kestrel.browser.data.Prefs
import app.kestrel.browser.diag.Health
import app.kestrel.browser.diag.LiveDiag
import app.kestrel.browser.diag.PrivateGuard
import app.kestrel.browser.GeckoEngine
import app.kestrel.core.optimizer.Action
import app.kestrel.core.optimizer.Catalog
import app.kestrel.core.optimizer.Config
import app.kestrel.core.optimizer.Metrics
import app.kestrel.core.optimizer.OptReport
import app.kestrel.core.optimizer.Priority
import app.kestrel.core.optimizer.RunMachine
import app.kestrel.core.optimizer.RunMode
import app.kestrel.core.optimizer.RunState
import app.kestrel.core.optimizer.Sample
import app.kestrel.core.optimizer.Status
import org.mozilla.geckoview.GeckoPreferenceController
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoView
import org.mozilla.geckoview.PanZoomController
import org.mozilla.geckoview.ScreenLength
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import app.kestrel.browser.update.UpdateManager
import app.kestrel.core.optimizer.VideoLabRow
import app.kestrel.core.optimizer.VideoLabReport
import java.util.TimeZone

/**
 * OPT1 (research/OPTIMIZER.md): carries out what the pure run machine (core RunMachine) says, one step at a time, and writes the state to disk before and after each. It owns the engine session the
 * benchmark pages run in. Everything it measures goes to the machine as a [Sample]; every decision is the machine's, so this class has no judgement in it, only plumbing: restart, apply, measure, ask.
 */
class OptimizerRunner(private val act: Activity, private val view: GeckoView, private val ui: Ui) {
    interface Ui {
        fun status(title: String, detail: String, done: Double, total: Double)
        fun ask(text: String, yes: String, no: String, answer: (Boolean) -> Unit)
        fun paused(reason: String)
        fun report(lines: List<String>, canUndo: Boolean, restartNeeded: Boolean)
        /** [focused] = ATV4b: in words, what a Focused run would test now (read before the start screen shows) */
        fun preflight(last: List<String>?, focused: String)
        fun say(text: String)
    }

    private val ctx = act.applicationContext
    private val prefs = Prefs.get(ctx)
    private val machine = RunMachine()
    private val server = BenchServer(ctx)
    private var session: GeckoSession? = null
    @Volatile private var lastTitle = ""      // the benchmark pages put what they are doing into their title: when one never answers, this says where it stopped
    private var state: RunState? = null
    private var generation = 0                     // a stop or a pause bumps it: a suite thread that sees another number throws its sample away
    private var seq = 0
    private var currentPage = ""
    private var scrollPulses = 0
    private var startMs = -1.0
    /** measured passes in THIS process (ATV2c B4: start_ms belongs to the first one only; with one pass per start it is always 0, the field proves it) */
    private var passesThisProcess = 0
    private var firstPaintAt = 0L
    @Volatile private var pageDied = false
    private var engineUp = false
    /** True from the moment a restart is asked for: the screen going away is then part of the restart, and must not be saved as "the person left" (the new process would find a paused run). */
    @Volatile private var restarting = false

    // ---------------------------------------------------------------------------------------------------- entry points

    /** The activity is up: continue a run, show a paused one, or show the start screen (with the last report, if any). */
    fun begin() {
        server.start()
        openSession()
        val st = OptimizerStore.load(ctx)
        state = st
        when {
            st == null -> ui.preflight(OptimizerStore.last(ctx)?.let { OptReport.words(it) }, focusedPreview())
            st.status == Status.RUNNING -> engineReady()
            st.status == Status.PAUSED -> ui.paused(st.note)
            else -> finish(st.status)
        }
    }

    /** ATV5g: true while pages are drawn with the processor (the start screen offers the way back to the graphics chip). */
    fun processorDraws(): Boolean = app.kestrel.core.gfx.DrawGuard.mode(prefs.labSoft, prefs.drawTrial) == app.kestrel.core.gfx.DrawGuard.Mode.PROCESSOR

    /**
     * ATV5g (owner 2026-12-12, after the first Focused run drew with the processor: "This test used to be very smooth on all settings but now it is laggy"): the owner's tap puts Kestrel's default drawing back,
     * exactly as Settings > How pages are drawn > the graphics chip does; the run's own clean restart (or the next start) applies it. Never done without the tap.
     */
    fun useChip() {
        val (soft, trial) = app.kestrel.core.gfx.DrawGuard.valuesOf(1)
        prefs.labSoft = soft; prefs.drawTrial = trial; prefs.drawTrialStart = 0L; prefs.drawTrialFails = 0L; prefs.drawTrialWhy = ""; prefs.drawNote = ""
        Health.log("engine", "draw-choice", "set on the Auto-tune screen: the graphics chip, trial $trial")
        ui.preflight(OptimizerStore.last(ctx)?.let { OptReport.words(it) }, focusedPreview())
    }

    /** ATV4b (owner 2026-12-12): what a Focused run would test now, in words, for the start screen (the engine's own values are read at the first start: an arm it already runs gives its place to the next). */
    private fun focusedPreview(): String = try {
        val history = OptimizerStore.history(ctx)
        val left = OptReport.focusedSkip(history)
        val skip = OptReport.settledIds(history, Flavor.engineVersion, Catalog.VERSION) + Catalog.RETIRED + left
        val chip = prefs.drawTrial > 0
        val plan = OptReport.focusedPlan(skip, chip, OptReport.partialIds(history))
        // ATV5b: while the processor draws, the graphics-chip arms cannot run: the screen says how many wait and where the switch is
        val waiting = if (chip) 0 else OptReport.waitingForChip(skip).size
        val chipNote = if (waiting > 0) " $waiting more can only be tested while the graphics chip draws; Kestrel draws with the processor now (about half the animation speed on this tablet)." else ""
        if (plan.isEmpty()) "Focused: every setting that can run now has been measured well on this tablet. Standard or Overnight tests the closest ones again.$chipNote"
        else {
            val first = plan.take(RunMode.FOCUSED.maxArms)
            "A Focused run tests settings not measured well on this tablet yet, the most promising first: " + first.joinToString("; ") { it.title } + "." +
                (if (plan.size > first.size) " ${plan.size - first.size} more wait for the next Focused runs." else "") + " Left out because they were measured well before: ${left.size}." + chipNote
        }
    } catch (e: Exception) { "" }

    /** [quick] = the emulator lab's short run (debuggable builds only): two experiments, fast pages. */
    fun startRun(mode: RunMode, priority: Priority, retestAll: Boolean, quick: Boolean = false) {
        if (PrivateGuard.active()) { ui.say("Close your private tabs first: Auto-tune never runs while one is open."); return }
        if (mode == RunMode.OVERNIGHT && !charging()) { ui.say("Plug the tablet in first: an Overnight run only runs on the charger."); return }
        // ATV2h: an update that is downloading or being installed would share the processor, the disk and the hotspot with the first measured starts
        if (UpdateManager.busy() || UpdateManager.state.phase == UpdateManager.Phase.DOWNLOADING) { ui.say("Kestrel is downloading or installing an update. Start Auto-tune when it is done."); return }
        val base = OptimizerApply.snapshot(prefs)
        val history = OptimizerStore.history(ctx)
        val settled = (if (retestAll) emptySet() else OptReport.settledIds(history, Flavor.engineVersion, Catalog.VERSION)) + Catalog.RETIRED
        // ATV4b: a Focused run leaves out everything already measured on this tablet (the owner's earlier runs and this tablet's own history), whatever "test everything again" says
        val skip = if (mode == RunMode.FOCUSED) settled + OptReport.focusedSkip(history) else settled
        val later = if (mode == RunMode.FOCUSED) OptReport.partialIds(history) else emptySet()   // ATV5d: never measured first, then the partly measured
        if (mode == RunMode.FOCUSED && OptReport.focusedPlan(skip, prefs.drawTrial > 0).isEmpty()) { ui.say("Every setting has been measured on this tablet at least once. Choose Standard or Overnight to test the closest ones again."); return }
        val runId = (if (quick) "q-" else "") + SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date())
        state = machine.start(runId, System.currentTimeMillis(), mode, priority, base, skip, Flavor.engineVersion, appVersion(), if (quick) setOf("scroll0", "gcpar") else emptySet(), later = later)
        persist(); Health.log("opt", "start", "run=$runId mode=$mode priority=$priority skip=${skip.size}")
        // a CLEAN process for the run: the browser's own tabs and pages must not share the tablet's 2 GB with the benchmarks, so the first step is a planned restart into this screen alone
        state = state!!.copy(bootMark = System.currentTimeMillis(), bootStarts = 0, running = null, bootConfig = base)
        persist()
        ui.say("Restarting Kestrel for a clean start. Your tabs come back afterwards.")
        restartQuietly(Intent(ctx, OptimizerActivity::class.java).putExtra("resume", true))
    }

    /** Continue a paused run. ATV2b (Muse): the private-tab rule is checked again here, not only at the start (a private tab opened while the run was paused). */
    fun cont() {
        val st = state ?: return
        if (PrivateGuard.active()) { ui.say("Close your private tabs first: Auto-tune never runs while one is open."); return }
        if (st.mode == RunMode.OVERNIGHT && !charging()) { ui.say("Plug the tablet in first: an Overnight run only runs on the charger."); return }
        val next = machine.onResume(st, System.currentTimeMillis(), OptimizerApply.snapshot(prefs)); state = next; persist()
        if (next.status == Status.ABORTED) finish(Status.ABORTED) else engineReady()        // LDR1: the settings were changed while it waited: the run ends, the settings stay
    }

    /** The person left the app or pressed pause: nothing is lost, the run waits. */
    fun pause(reason: String) {
        lab?.let { it.stop(); labStopNote = "the video test was cut short: $reason" }
        val st = state ?: return
        if (restarting || st.status != Status.RUNNING) return
        generation++
        state = machine.onPause(st, reason, System.currentTimeMillis()); persist(); Health.log("opt", "pause", reason)
        ui.paused(reason)
    }

    fun stop() {
        // the run itself is already DONE while the video test plays: Stop only ends the test, the report follows with what it has
        lab?.let { it.stop(); labStopNote = "you stopped the video test"; return }
        val st = state ?: return
        generation++
        state = machine.onAbort(st, "you stopped it", System.currentTimeMillis()); persist(); finish(Status.ABORTED)
    }

    fun undo() {
        val last = OptimizerStore.last(ctx) ?: return
        OptimizerApply.write(prefs, last.base)
        ui.say("Your earlier settings are back. Restarting Kestrel to apply them.")
        restartIntoBrowser()
    }

    fun sendLast() {
        val json = OptimizerStore.lastJson(ctx) ?: return ui.say("There is nothing to send yet.")
        upload(json, OptimizerStore.lastBrief(ctx), force = true)
    }

    /** ATV2g: the share sheet with the AI brief and the JSON of the last run. */
    fun shareLast() {
        Io.exec {
            val i = try { AiExport.shareIntent(ctx) } catch (e: Exception) { null }
            Io.main.post { if (i == null) ui.say("There is no report to share yet.") else try { act.startActivity(i) } catch (e: Exception) { ui.say("No app can take the report.") } }
        }
    }

    /**
     * Every restart ends the process with a kill. Lab v13: the FIRST restart (from a screen that draws nothing) always came back, the second one (from this screen, the page view still drawing) was followed by the death of the emulator's
     * whole Android system about 100 s later (DeadSystemException; the screen thread sat inside a native draw call): a kill in the middle of GPU drawing leaves the emulator's graphics stuck. So the page view is taken away
     * and the session closed first, and the kill comes a moment later, when nothing is being drawn. A real device does not mind either way.
     */
    private fun restartQuietly(target: Intent) {
        restarting = true
        Io.main.post { try { view.visibility = android.view.View.GONE; view.releaseSession(); session?.close(); session = null } catch (e: Exception) { /* closing anyway */ } }
        Io.main.postDelayed({ ProcessRestart.restartInto(ctx, target, act) }, 1800)
    }

    fun restartIntoBrowser() { restartQuietly(Intent(ctx, app.kestrel.browser.MainActivity::class.java)) }

    fun close() { lab?.stop(); generation++; server.stop(); try { view.releaseSession() } catch (e: Exception) { /* none */ }; try { session?.close() } catch (e: Exception) { /* closed */ }; session = null }

    // ---------------------------------------------------------------------------------------------------- the engine session

    private fun openSession() {
        val s = GeckoSession(org.mozilla.geckoview.GeckoSessionSettings.Builder().usePrivateMode(false).useTrackingProtection(true).build())
        s.contentDelegate = object : GeckoSession.ContentDelegate {
            override fun onTitleChange(session: GeckoSession, title: String?) {
                lastTitle = title ?: ""
                if ((title == "bench-ready scroll" && currentPage == "scroll") || (title == "bench-ready feed" && currentPage == "feed")) startScroll()
                if (title != null && title.startsWith("bench-done")) scrollPulses = 0
            }
            override fun onCrash(session: GeckoSession) { pageDied("the page process crashed") }
            override fun onKill(session: GeckoSession) { pageDied("the page process was ended by the system") }
            override fun onFirstContentfulPaint(session: GeckoSession) { if (firstPaintAt == 0L) firstPaintAt = SystemClock.elapsedRealtime() }
        }
        s.promptDelegate = object : GeckoSession.PromptDelegate {}
        // the person's press-to-play rule makes the engine ask before any video starts by itself (and refuses): on THIS screen the pages are the app's own benchmark pages on the loopback address, whose looping clips must play or the clip test measures
        // nothing (first real run: clips_playing was 0 in all 37 samples). Muted starts are allowed here, everything else a page may ask for is refused.
        s.permissionDelegate = object : GeckoSession.PermissionDelegate {
            override fun onContentPermissionRequest(session: GeckoSession, perm: GeckoSession.PermissionDelegate.ContentPermission): org.mozilla.geckoview.GeckoResult<Int>? =
                org.mozilla.geckoview.GeckoResult.fromValue(if (perm.permission == GeckoSession.PermissionDelegate.PERMISSION_AUTOPLAY_INAUDIBLE) GeckoSession.PermissionDelegate.ContentPermission.VALUE_ALLOW else GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY)
        }
        s.open(GeckoEngine.runtime(ctx))
        view.setSession(s)
        session = s
        // an inactive GeckoSession is a page nobody can see: the engine stops its animation frames, so every animation page of the suite ran into its time limit (found by lab opt v4); the browser does the same in BrowserActivity
        try { s.setActive(true) } catch (e: Exception) { /* closed again */ }
    }

    /** The screen is in front again (also after a restart): the page must be one the engine treats as visible. */
    fun activate() { try { session?.setActive(true); session?.setFocused(true) } catch (e: Exception) { /* none */ } }

    private fun pageDied(why: String) {
        Health.log("opt", "page-died", why); pageDied = true
        Io.main.post { try { view.releaseSession(); session?.close() } catch (e: Exception) { /* gone */ }; openSession() }
        server.fail(currentPage, seq, why)
    }

    // ---------------------------------------------------------------------------------------------------- start of a process

    /** The engine of THIS process runs with what the guard wrote. Read what it really runs with, tell the machine, and go on. */
    private fun engineReady() {
        val st = state ?: return
        if (st.status != Status.RUNNING) return
        ProcessRestart.clearFallback(ctx)
        val actual = OptimizerApply.snapshot(prefs)
        // B2 (Muse): what the RUNNING engine has for every name the catalog can change (the machine skips an arm that would change nothing, and a flip needs the engine's own value); the first reading of a run is taken with the owner's own settings
        val catalogNames = Catalog.engineNames()
        val verify = actual.expectedEngine()   // ATV3b: the arm's own values win over what an app setting implies
        val names = (catalogNames + verify.keys).distinct()
        Io.main.post {
            try {
                GeckoPreferenceController.getGeckoPrefs(names).accept({ list ->
                    val got = HashMap<String, String>(); list?.forEach { got[it.pref] = it.value?.toString() ?: "" }
                    val values = catalogNames.filter { it !in actual.engine }.mapNotNull { n -> got[n]?.takeIf { it.isNotEmpty() }?.let { n to it } }.toMap()
                    var s = machine.onEngineUp(state ?: st, actual, values)
                    val bad = verify.entries.firstOrNull { got[it.key] != null && got[it.key] != it.value }
                    if (bad != null) s = machine.onMismatch(s, "the setting did not reach the engine (${bad.key} is ${got[bad.key]}, wanted ${bad.value})", System.currentTimeMillis())
                    state = s; persist(); engineUp = true; warmUpThenLoop()
                }, { e -> Health.log("opt", "read-prefs-failed", e.toString().take(100)); state = machine.onEngineUp(state ?: st, actual, emptyMap()); persist(); engineUp = true; warmUpThenLoop() })
            } catch (e: Exception) { Health.log("opt", "read-prefs-failed", e.toString().take(100)); state = machine.onEngineUp(state ?: st, actual, emptyMap()); persist(); engineUp = true; warmUpThenLoop() }
        }
    }

    /** The first page of a process also installs the extension and warms the engine: it is loaded, waited for, and not measured (its time is the start time of this process). */
    private fun warmUpThenLoop() {
        val bridge = app.kestrel.browser.web.ShieldsBridge(prefs = { prefs }, tabForPage = { _, _ -> null }, blockedOnTab = { })
        try { app.kestrel.browser.web.ShieldsBridge.install(ctx, bridge) } catch (e: Exception) { Health.log("opt", "shields-install-failed", e.toString().take(100)) }
        if (startMs < 0) {
            firstPaintAt = 0L; currentPage = "text"; seq++
            session?.loadUri(server.url("text", seq))
            val born = Process.getStartElapsedRealtime()
            val deadline = SystemClock.elapsedRealtime() + 20_000
            val poll = object : Runnable { override fun run() {
                if (firstPaintAt != 0L) { startMs = (firstPaintAt - born).toDouble(); Io.main.postDelayed({ loop() }, 3500) }
                else if (SystemClock.elapsedRealtime() > deadline) { startMs = (SystemClock.elapsedRealtime() - born).toDouble(); loop() }
                else Io.main.postDelayed(this, 250)
            } }
            Io.main.postDelayed(poll, 250)
        } else loop()
    }

    // ---------------------------------------------------------------------------------------------------- the loop

    private fun persist() { state?.let { OptimizerStore.save(ctx, it) } }

    private fun loop() {
        val st0 = state ?: return
        val (st1, action) = machine.next(st0, System.currentTimeMillis())
        state = st1; persist(); showStatus(st1, action)
        when (action) {
            is Action.Restart -> { Health.log("opt", "restart", action.why.take(140)); OptimizerApply.write(prefs, action.config); persist(); restartQuietly(Intent(ctx, OptimizerActivity::class.java).putExtra("resume", true)) }
            is Action.Measure -> measure()
            is Action.Ask -> ask(action)
            is Action.Pause -> ui.paused(action.reason)
            is Action.Finish -> finish(action.status)
        }
    }

    private fun applyLive() { try { GeckoEngine.applyScrollFeel(prefs.scrollFeel) } catch (e: Exception) { /* the next page start picks it up */ } }

    private fun showStatus(st: RunState, a: Action) {
        val what = when (a) {
            is Action.Restart -> "Restarting the engine for the next start"
            is Action.Measure -> "Measuring"
            is Action.Ask -> "Asking you"
            else -> "Working"
        }
        val phase = when (st.phase.name) { "SCREEN" -> if (st.mode == RunMode.SNAPSHOT) "Snapshot" else "Round ${st.round} of ${st.mode.maxRounds}"; "CONFIRM", "CONFIRM_SINGLE" -> "Fresh check"; else -> "Finishing" }
        val left = st.remainingEstMin.toInt()
        val plug = if (st.mode == RunMode.OVERNIGHT) "Leave the tablet on the charger with the screen on; Kestrel needs to stay in front." else "Leave the tablet plugged in and the screen on; Kestrel needs to stay in front."
        ui.status("$phase, start ${st.cursor + 1}: ${machine.publicLabel(st, st.cursor)}", "$what. About $left min left. $plug", st.startsDone.toDouble(), (st.startsDone + left / st.minPerStart.coerceAtLeast(0.5)).coerceAtLeast(1.0))
    }

    /** Battery, heat and Battery Saver: a reason to wait is a pause, never a stop. */
    private fun pauseReason(): String? {
        try {
            val bm = ctx.getSystemService(BatteryManager::class.java)
            val pct = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: 100
            val charging = ctx.registerReceiver(null, android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED))?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)?.let { it != 0 } ?: false
            if (!charging && pct < 20) return "the battery is at $pct % and not charging: plug the tablet in and continue"
            if (!charging && state?.mode == RunMode.OVERNIGHT) return "an Overnight run only runs on the charger: plug the tablet in and continue"
            val pm = ctx.getSystemService(PowerManager::class.java)
            if (pm != null && pm.isPowerSaveMode) return "Battery Saver is on and slows the tablet: turn it off and continue"
            if (Build.VERSION.SDK_INT >= 29 && pm != null && pm.currentThermalStatus >= PowerManager.THERMAL_STATUS_SEVERE) return "the tablet is hot: let it cool and continue"
        } catch (e: Exception) { /* no reading: carry on */ }
        return null
    }

    // ---------------------------------------------------------------------------------------------------- ask the owner

    private fun ask(a: Action.Ask) {
        currentPage = "text"; seq++
        session?.loadUri(server.url("text", seq))
        Io.main.postDelayed({ ui.ask(a.text, "Everything looks right", "Something is wrong") { ok -> val st = state ?: return@ask; state = machine.onAnswer(st, a.key, ok, System.currentTimeMillis()); persist(); Health.log("opt", "answer", "${a.key}=$ok"); loop() } }, 2500)
    }

    // ---------------------------------------------------------------------------------------------------- the benchmark suite

    private fun fastPages() = state?.runId?.startsWith("q-") == true

    private val pages = listOf("js", "layout", "anim", "scroll", "input", "compat")
    /**
     * ATV2d (B10): the daily-browsing pages (a heavy web app's module graph and transcript, cache and Back, an image feed, a capacity ramp). Recorded, NOT scored (Metrics.observed): their noise on the
     * tablet is not known yet. They run after the scored pages, after the memory and processor numbers are taken (so they can never tilt a guard), on every BASELINE start, and in an Overnight run on
     * every start (then the brief shows their paired effect per setting). A failure or a hang is a note, never a failed sample.
     */
    private val dailyPages = listOf("app", "cache", "feed", "ramp")
    private val limits = mapOf("js" to 150_000L, "layout" to 90_000L, "anim" to 90_000L, "scroll" to 120_000L, "input" to 90_000L, "compat" to 60_000L, "gl" to 25_000L, "app" to 70_000L, "cache" to 40_000L, "feed" to 70_000L, "ramp" to 60_000L)
    /** Pages that may fail without spoiling the sample: WebGL on its own page (a machine whose drawing path is broken wedges the page process there). */
    private val optionalPages = setOf("gl")

    // A page that never answers has wedged the engine's page process (lab v8: ending the helper processes by hand did NOT bring it back, loads never started again). The only recovery that is proved is the whole-process restart the run already
    // uses between experiments: a sample that saw a wedged page tells the machine "the engine is not running" and the next step starts in a fresh process.

    private fun measure() {
        val gen = generation
        pageDied = false
        // WebGL on its own page. NOT in the emulator lab's quick run (lab v8-v11: creating a WebGL context there wedges the emulator's drawing for good, the app's screen thread sits inside a native draw call and the emulator's system
        // follows, the run is lost). On a real device it runs, and once it has hung in a run it is skipped for the rest of that run (one restart is enough to learn it).
        val runId = state?.runId ?: ""
        val glPrefs = ctx.getSharedPreferences("optimizer_run", Context.MODE_PRIVATE)
        val withGl = !fastPages() && glPrefs.getString("gl_hung_run", "") != runId
        val withDaily = !fastPages()   // ATV3e: every start (the score uses the daily pages since catalog 4; ~26 s a start on the tablet)
        Thread({
            // binder calls (battery, process list) stay OFF the screen thread: a system service that answers late must never freeze the run (lab v5: the screen thread went silent right after the second sample)
            val why = pauseReason()
            if (why != null) { Io.main.post { if (gen == generation) pause(why) }; return@Thread }
            val cpu0 = cpuTicks(); val t0 = SystemClock.elapsedRealtime()
            Health.log("opt", "view", "${view.width}x${view.height} shown=${view.isShown} attached=${view.isAttachedToWindow} windowFocus=${act.hasWindowFocus()}")
            val metrics = HashMap<String, Double>(); val notes = StringBuilder(); var ok = true; var wedged = false
            for (p in (if (withGl) pages + "gl" else pages)) {
                if (gen != generation) return@Thread
                val my = synchronized(this) { ++seq }
                Io.main.post { currentPage = p; scrollPulses = 0; val ss = session; Health.log("opt", "load", "$p session=${ss != null}"); ss?.loadUri(server.url(p, my, if (fastPages()) "&fast=1&lab=1" else "")) }
                val pageT0 = SystemClock.elapsedRealtime()
                val r = server.await(p, my, if (fastPages()) minOf(limits.getValue(p), 40_000L) else limits.getValue(p))
                if (gen != generation) return@Thread
                Health.log("opt", "page", "$p ${if (r == null) "timed out (last title: ${lastTitle.take(40)})" else if (r.err.isNotEmpty()) "error " + r.err.take(80) else "ok"} in ${(SystemClock.elapsedRealtime() - pageT0) / 1000}s")
                if (gen != generation) return@Thread
                val optional = p in optionalPages
                when {
                    r == null -> { if (optional) { metrics[Metrics.GL] = 0.0; notes.append("webgl hung; "); glPrefs.edit().putString("gl_hung_run", runId).apply() } else { ok = false; notes.append("$p timed out; ") }; wedged = true; Health.log("opt", "wedged", "$p never answered: the engine restarts before the next sample") }
                    r.err.isNotEmpty() -> { if (optional) { metrics[Metrics.GL] = 0.0; notes.append("webgl: ${r.err.take(40)}; ") } else { ok = false; notes.append("$p: ${r.err}; ") } }
                    else -> { metrics.putAll(r.m); if (r.note.isNotEmpty()) notes.append(r.note).append("; "); if (!startSettled) { startSettled = true; app.kestrel.browser.GeckoPrefs.startSettled(prefs, "the Auto-tune screen drew a test page") } }   // DSW1c
                }
                if (!ok) break
            }
            val cpuMs = ((cpuTicks() - cpu0) * 1000.0 / ticksPerSecond())
            if (ok) {
                metrics[Metrics.CPU] = cpuMs
                // B4 (Muse): the start time belongs to the start, so only the first pass of a process carries it (v2 measures one pass per start; the index proves it)
                if (startMs > 0 && passesThisProcess == 0) metrics[Metrics.START] = startMs
                val kinds = pssByKind(); metrics[Metrics.MEM] = kinds.values.sum(); for ((k, v) in kinds) metrics["ctx_pss_$k"] = v
                metrics["suite_s"] = (SystemClock.elapsedRealtime() - t0) / 1000.0
            }
            // ATV3e (R1 4.5): the context is read right after the scored pages, before the daily pages, so it is taken at the same point of every start
            metrics["ctx_start_idx"] = passesThisProcess.toDouble()
            metrics.putAll(context())
            if (ok && withDaily && !wedged) {
                val cpuD = cpuTicks(); val tD = SystemClock.elapsedRealtime()
                for (p in dailyPages) {
                    if (gen != generation) return@Thread
                    val my = synchronized(this) { ++seq }
                    Io.main.post { currentPage = p; scrollPulses = 0; Health.log("opt", "load", p); session?.loadUri(server.url(p, my)) }
                    val pageT0 = SystemClock.elapsedRealtime()
                    val r = server.await(p, my, limits.getValue(p))
                    if (gen != generation) return@Thread
                    Health.log("opt", "page", "$p ${if (r == null) "timed out (last title: ${lastTitle.take(40)})" else if (r.err.isNotEmpty()) "error " + r.err.take(80) else "ok"} in ${(SystemClock.elapsedRealtime() - pageT0) / 1000}s")
                    when {
                        r == null -> { notes.append("$p hung; "); wedged = true; break }   // a hung page: the next start is a fresh process anyway
                        r.err.isNotEmpty() -> notes.append("$p: ${r.err.take(60)}; ")
                        else -> { metrics.putAll(r.m); if (r.note.isNotEmpty()) notes.append(r.note).append("; ") }
                    }
                }
                metrics["daily_cpu_ms"] = (cpuTicks() - cpuD) * 1000.0 / ticksPerSecond(); metrics["daily_s"] = (SystemClock.elapsedRealtime() - tD) / 1000.0
            }
            val sample = Sample(metrics, ok, notes.toString().trim().take(200)); val wedgedNow = wedged
            Io.main.post {
                if (gen != generation) return@post
                val st = state ?: return@post
                passesThisProcess++
                state = machine.onSample(st, sample, System.currentTimeMillis()).let { if (wedgedNow) it.copy(running = null) else it }; persist()
                Health.log("opt", "sample", "ok=$ok step=${st.cursor} ${metrics.entries.take(6).joinToString(" ") { it.key + "=" + String.format(Locale.US, "%.1f", it.value) }} ${sample.note}")
                loop()
            }
        }, "bench-suite").apply { isDaemon = true; start() }
    }

    private fun startScroll() {
        scrollPulses = 0
        val pulse = object : Runnable { override fun run() {
            if ((currentPage != "scroll" && currentPage != "feed") || scrollPulses >= 14) return
            scrollPulses++
            try { view.panZoomController.scrollBy(ScreenLength.zero(), ScreenLength.fromVisualViewportHeight(0.9), PanZoomController.SCROLL_BEHAVIOR_SMOOTH) } catch (e: Exception) { return }
            Io.main.postDelayed(this, 380)
        } }
        Io.main.postDelayed(pulse, 400)
    }

    // ---------------------------------------------------------------------------------------------------- what the app itself used

    private fun appPids(): List<Int> {
        val am = ctx.getSystemService(ActivityManager::class.java) ?: return listOf(Process.myPid())
        val pkg = ctx.packageName
        return am.runningAppProcesses.orEmpty().filter { (it.processName == pkg || it.processName.startsWith("$pkg:")) && !it.processName.endsWith(":restart") }.map { it.pid }
    }
    private fun ticksPerSecond(): Long = try { Os.sysconf(OsConstants._SC_CLK_TCK) } catch (e: Exception) { 100L }
    private fun cpuTicks(): Long {
        var sum = 0L
        for (pid in appPids()) try {
            val f = File("/proc/$pid/stat").readText(); val rest = f.substring(f.lastIndexOf(')') + 2).split(' ')
            sum += (rest.getOrNull(11)?.toLongOrNull() ?: 0L) + (rest.getOrNull(12)?.toLongOrNull() ?: 0L)
        } catch (e: Exception) { /* a process that just ended */ }
        return sum
    }
    /** PSS in MB by process kind (parent, tab = the page processes, gpu, other): B5, the page process is invisible to everything else on Android 10. */
    private fun pssByKind(): Map<String, Double> {
        val am = ctx.getSystemService(ActivityManager::class.java) ?: return emptyMap()
        val pkg = ctx.packageName
        val procs = am.runningAppProcesses.orEmpty().filter { (it.processName == pkg || it.processName.startsWith("$pkg:")) && !it.processName.endsWith(":restart") }
        return try {
            val info = am.getProcessMemoryInfo(procs.map { it.pid }.toIntArray())
            val out = LinkedHashMap<String, Double>()
            for ((i, p) in procs.withIndex()) {
                val k = app.kestrel.browser.diag.CpuMeter.short(p.processName).let { n -> when { n == "parent" -> "parent"; n.startsWith("tab") -> "tab"; n.startsWith("gpu") -> "gpu"; else -> "other" } }
                out[k] = (out[k] ?: 0.0) + (info.getOrNull(i)?.totalPss ?: 0) / 1024.0
            }
            out
        } catch (e: Exception) { emptyMap() }
    }

    private fun charging(): Boolean = try { (ctx.registerReceiver(null, android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED))?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0 } catch (e: Exception) { false }

    private fun readKhz(path: String): Double? = try { File(path).readText().trim().toDoubleOrNull()?.let { it / 1000.0 } } catch (e: Exception) { null }

    /**
     * B5 (Muse, Gemini, P): the state of the tablet at the end of every pass, as `ctx_*` numbers next to the metrics (never scored): heat, battery, charger, Battery Saver, the four core clocks (MHz), free
     * memory, the app heap, how long the run and this engine start have been going. The AI report reads them to tell a setting's effect from a hot or busy tablet. Device facts only, nothing about pages.
     */
    private fun context(): Map<String, Double> {
        val m = LinkedHashMap<String, Double>()
        try {
            val pm = ctx.getSystemService(PowerManager::class.java)
            if (Build.VERSION.SDK_INT >= 29 && pm != null) m["ctx_thermal"] = pm.currentThermalStatus.toDouble()
            if (pm != null) m["ctx_power_save"] = if (pm.isPowerSaveMode) 1.0 else 0.0
        } catch (e: Exception) { /* none */ }
        try {
            val b = ctx.registerReceiver(null, android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            if (b != null) {
                val lvl = b.getIntExtra(BatteryManager.EXTRA_LEVEL, -1); val scale = b.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
                if (lvl >= 0 && scale > 0) m["ctx_battery_pct"] = 100.0 * lvl / scale
                b.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE).takeIf { it != Int.MIN_VALUE }?.let { m["ctx_battery_c"] = it / 10.0 }
                m["ctx_plugged"] = if (b.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0) 1.0 else 0.0
            }
        } catch (e: Exception) { /* none */ }
        for (i in 0 until Runtime.getRuntime().availableProcessors().coerceAtMost(8)) readKhz("/sys/devices/system/cpu/cpu$i/cpufreq/scaling_cur_freq")?.let { m["ctx_cpu${i}_mhz"] = it }
        try {
            val am = ctx.getSystemService(ActivityManager::class.java); val mi = ActivityManager.MemoryInfo(); am?.getMemoryInfo(mi)
            if (am != null) { m["ctx_avail_mb"] = mi.availMem / 1048576.0; m["ctx_low_memory"] = if (mi.lowMemory) 1.0 else 0.0 }
        } catch (e: Exception) { /* none */ }
        val rt = Runtime.getRuntime(); m["ctx_heap_mb"] = (rt.totalMemory() - rt.freeMemory()) / 1048576.0
        state?.let { st -> m["ctx_run_s"] = (System.currentTimeMillis() - st.startedAt) / 1000.0 }
        m["ctx_engine_s"] = (SystemClock.elapsedRealtime() - Process.getStartElapsedRealtime()) / 1000.0
        return m
    }

    // ---------------------------------------------------------------------------------------------------- the end

    // ATV2e: the video lab runs once a run is DONE, before the report is written; [labRows] null = not run yet
    private var lab: VideoLab? = null
    private var labStopNote = ""

    private fun labPrefs() = ctx.getSharedPreferences("optimizer_lab", android.content.Context.MODE_PRIVATE)

    /** ATV2e: plays the bundled clips through every picture path, then calls [finish] again with the rows. False = the lab is skipped (the report says why in [labNote]). */
    private fun runLab(st: RunState, status: Status): Boolean {
        val parent = view.parent as? android.widget.FrameLayout ?: return false
        val lp = labPrefs()
        // an app stop (or a crash) in the middle of the lab: the next start finds the run still DONE and the lab started but not ended, and does not try it again
        if (lp.getString("started", "") == st.runId && lp.getString("ended", "") != st.runId) { labSkipped = "the video test stopped the app last time, so it was skipped"; return false }
        lp.edit().putString("started", st.runId).commit()
        try { session?.loadUri("about:blank") } catch (e: Exception) { /* nothing showing */ }
        labStopNote = ""
        ui.status("Video test: which picture path plays video best", "Kestrel's own player plays a short test film several ways (about 90 seconds). Leave the screen on.", 0.97, 1.0)
        val l = VideoLab(act, parent, server, { cpuTicks() }, ticksPerSecond())
        lab = l
        l.run { rows ->
            lab = null
            lp.edit().putString("ended", st.runId).apply()
            finish(status, rows, listOf(l.skipNote, labStopNote).filter { it.isNotEmpty() }.joinToString("; "))
        }
        return true
    }
    private var labSkipped = ""
    /** DSW1c: this process has taken its start marks away (once is enough). */
    @Volatile private var startSettled = false

    private fun finish(status: Status, labRows: List<VideoLabRow>? = null, labNote: String = "") {
        val st = state ?: return
        if (status == Status.DONE && labRows == null && lab == null) { labSkipped = ""; if (runLab(st, status)) return }
        if (lab != null) return
        val sections = LinkedHashMap<String, String>()
        if (status == Status.DONE) sections["Video lab"] = VideoLabReport.markdown(labRows ?: emptyList(), listOf(labNote, labSkipped).filter { it.isNotEmpty() }.joinToString("; ").ifEmpty { if (labRows == null) "the video test did not run" else "" })
        val finalCfg = if (status == Status.DONE) (st.finalConfig ?: st.base) else st.base
        // LDR1: a run that was paused gave the settings back at the next start; what they hold now is the person's own (they may have changed them since), so stopping it changes nothing
        val alreadyBack = status == Status.ABORTED && !st.holdsSettings
        if (!alreadyBack) { OptimizerApply.write(prefs, finalCfg); applyLive() }
        val device = deviceFacts()
        val json = OptReport.json(st, device, mapOf("answers" to st.answers.entries.joinToString(",") { it.key + "=" + it.value }), if (labRows != null) mapOf("videoLab" to VideoLabReport.json(labRows)) else emptyMap())
        val brief = app.kestrel.core.optimizer.AiBrief.markdown(st, device, sections)
        OptimizerStore.archive(ctx, st, json, brief)
        // ATV2g: the AI report goes to Downloads/Kestrel by itself (never while a private tab is open: the owner's rule is that nothing is saved then; Share saves it later)
        if (!PrivateGuard.active()) Io.exec { val msg = AiExport.save(ctx, st.runId, json, brief); Io.main.post { ui.say(msg) } }
        OptimizerStore.clearActive(ctx)
        Health.log("opt", "finish", "status=$status " + (if (alreadyBack) "settings already back, left as they are" else "final=${finalCfg.canonical().take(160)}"))
        val restartNeeded = !alreadyBack && finalCfg.enginePart() != (st.running?.enginePart() ?: "")
        state = null
        upload(json, brief, force = false)
        ui.report(OptReport.words(st), canUndo = finalCfg != st.base, restartNeeded = restartNeeded)
    }

    private fun upload(json: String, brief: String?, force: Boolean) {
        if (!LiveDiag.isEnabled() || !LiveDiag.hasToken()) { if (force) ui.say("Diagnostics sending is off or has no token (Settings > Diagnostics): the results stay on this tablet."); return }
        val run = OptimizerStore.last(ctx)?.runId ?: "run"
        val day = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date())
        val time = SimpleDateFormat("HHmmss", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date())
        // ATV2g: version 2 runs live under optimizer/v2/ (tools/optimizer_digest.py reads both), the brief next to its JSON
        LiveDiag.sendFile("optimizer/v2/$day/$time-$run.json", json) { msg -> Io.main.post { ui.say(msg) } }
        if (brief != null) LiveDiag.sendFile("optimizer/v2/$day/$time-$run.md", brief) { msg -> if (!msg.startsWith("Sent")) Io.main.post { ui.say(msg) } }
    }

    private fun deviceFacts(): Map<String, String> {
        val m = LinkedHashMap<String, String>()
        val am = ctx.getSystemService(ActivityManager::class.java); val mi = ActivityManager.MemoryInfo(); am?.getMemoryInfo(mi)
        m["model"] = Build.MODEL ?: "?"; m["hardware"] = Build.HARDWARE ?: "?"; m["sdk"] = Build.VERSION.SDK_INT.toString(); m["cores"] = Runtime.getRuntime().availableProcessors().toString()
        m["abi"] = Build.SUPPORTED_ABIS.joinToString("/"); m["heap_class_mb"] = (ctx.getSystemService(ActivityManager::class.java)?.memoryClass ?: 0).toString()
        m["screen"] = ctx.resources.displayMetrics.let { "${it.widthPixels}x${it.heightPixels}@${it.densityDpi}dpi" }; m["font_scale"] = ctx.resources.configuration.fontScale.toString()
        readKhz("/sys/devices/system/cpu/cpu0/cpufreq/cpuinfo_max_freq")?.let { m["cpu_max_mhz"] = it.toInt().toString() }
        m["draw_mode"] = if ((prefs.drawTrial) > 0) "graphics chip (trial ${prefs.drawTrial})" else "processor"
        // ATV4c (research/AUTOTUNE_V4_FOCUS.md section 4): the panel's refresh rate and every display mode it offers; a 60 Hz mode would let a 30 or 60 a second film play evenly (the panel runs at about 66 Hz)
        try {
            val d = ctx.getSystemService(android.hardware.display.DisplayManager::class.java)?.getDisplay(android.view.Display.DEFAULT_DISPLAY)
            if (d != null) {
                m["refresh_hz"] = String.format(Locale.US, "%.2f", d.refreshRate)
                m["display_modes"] = d.supportedModes.joinToString(" ") { mo -> "${mo.physicalWidth}x${mo.physicalHeight}@" + String.format(Locale.US, "%.2f", mo.refreshRate) }.ifEmpty { "-" }
            }
        } catch (e: Exception) { /* none */ }
        m["ram_mb"] = (mi.totalMem / 1048576).toString(); m["avail_mb"] = (mi.availMem / 1048576).toString(); m["lowram"] = (am?.isLowRamDevice == true).toString()
        try { val pm = ctx.getSystemService(PowerManager::class.java); m["power_save"] = (pm?.isPowerSaveMode == true).toString(); if (Build.VERSION.SDK_INT >= 29) m["thermal"] = (pm?.currentThermalStatus ?: -1).toString() } catch (e: Exception) { /* none */ }
        try { val b = ctx.registerReceiver(null, android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED)); m["battery_pct"] = (b?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1).toString(); m["plugged"] = ((b?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0).toString() } catch (e: Exception) { /* none */ }
        return m
    }

    private fun appVersion(): String = try { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "" } catch (e: Exception) { "" }
}
