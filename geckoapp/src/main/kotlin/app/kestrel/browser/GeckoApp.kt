package app.kestrel.browser

import android.app.Application
import android.content.ComponentCallbacks

class GeckoApp : Application() {
    /** HWA1d-2 (research/HWA1_VERIFICATION_2026-12-11.md): set in the engine's child processes only. The engine registers its memory handler there through this Application; the gate stands in front of it. */
    private var childGate: app.kestrel.browser.mem.ChildTrimGate? = null

    override fun registerComponentCallbacks(callback: ComponentCallbacks?) {
        val g = childGate
        super.registerComponentCallbacks(if (callback != null && g != null) g.wrap(callback) else callback)
    }

    override fun unregisterComponentCallbacks(callback: ComponentCallbacks?) {
        val g = childGate
        super.unregisterComponentCallbacks(if (callback != null && g != null) g.unwrap(callback) else callback)
    }

    override fun onCreate() {
        super.onCreate()
        if (getProcessName() != packageName) childGate = app.kestrel.browser.mem.ChildTrimGate(this)      // before the engine's own start in this process (the service is bound after onCreate)
        // LAB5 (research/LAB5_STARTUP.md row 1): ask for the preference files the first screen reads NOW. Android parses a file on its own thread from the first request, so the XML is read while the activity is being built
        // instead of the UI thread waiting for the rest of it inside onCreate (kestrel = the settings, kestrel_update = the update check, kestrel_video = the decoder list). Only the UI process: the engine's child processes never read them.
        if (getProcessName() == packageName) for (n in arrayOf("kestrel", "kestrel_update", "kestrel_video")) getSharedPreferences(n, MODE_PRIVATE)
        app.kestrel.browser.diag.Health.mirror = (applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0
        Flavor.secureDnsBuiltIn = true
        Flavor.updateTagPrefix = "kestrel-g-v"
        Flavor.title = "Kestrel"
        Flavor.hasScrollFeel = true
        Flavor.hasEmbedWait = true
        Flavor.hasTabBudget = true
        Flavor.hasPageProcs = true    // CPF1 F2
        Flavor.hasPullRefresh = true
        Flavor.hasPopupGuard = true
        Flavor.shieldsEngineWide = true
        Flavor.hasMiniNav = true
        Flavor.hasLooks = true        // THM1
        Flavor.hasScriptlets = true
        Flavor.hasAdSkipper = true
        Flavor.hasTapSeek = true
        Flavor.hasInstantBack = true
        Flavor.hasLiveDiag = true
        Flavor.hasFullscreenTurn = true
        Flavor.hasVideoBar = true
        Flavor.hasPdfViewer = true    // PDF1
        Flavor.hasDownloadEngine = true; Flavor.hasPhoneHelper = true   // AIHUB F7
        Flavor.hasKeepReady = true    // KR1
        Flavor.hasNetworkLab = true
        Flavor.hasAutoTune = true    // OPT1: ON in alpha107 as an EXPERIMENT (the emulator lab proved the start, the first restart and the benchmark pages, but its own graphics froze at the later restarts, so a full run was only ever proved by unit tests; the real tablet is the test)
        Flavor.engineVersion = try { Class.forName("org.mozilla.geckoview.BuildConfig").getField("MOZ_APP_VERSION").get(null) as? String ?: "" } catch (e: Throwable) { "" }
        Flavor.engineMetaUrl = "https://maven.mozilla.org/maven2/org/mozilla/geckoview/geckoview-armeabi-v7a/maven-metadata.xml"
        // Every Firefox child process (content, GPU, socket...) creates this Application too: only the UI process may load the 4 MB filter set.
        if (getProcessName() == packageName) {
            val gecko = app.kestrel.browser.net.GeckoFetcher(app.kestrel.browser.download.UrlConnectionFetcher())
            app.kestrel.browser.download.DownloadController.setFetcher(1, gecko)
            // PDL1: the same network stack, with the engine's own stream of a handed-over download as the fallback / the only source (core HandedFetcher)
            app.kestrel.browser.download.DownloadController.setFetcher(app.kestrel.core.download.FETCHER_HANDED, app.kestrel.core.download.HandedFetcher(gecko, app.kestrel.browser.net.HandedOver.streams, note = { app.kestrel.browser.diag.Health.count("download.handed.$it") }))
            app.kestrel.browser.download.DownloadController.setFetcher(app.kestrel.core.download.FETCHER_ONE_SHOT, app.kestrel.core.download.HandedFetcher(gecko, app.kestrel.browser.net.HandedOver.streams, onlyHanded = true, note = { app.kestrel.browser.diag.Health.count("download.handed.$it") }))
        }
        if (getProcessName() == packageName) app.kestrel.browser.diag.CrashNote.install(this) // AX2: an uncaught exception leaves a note the next Diagnostics shows
        if (getProcessName() == packageName) app.kestrel.browser.diag.LastRun.begin(this) // CR1: reads how the last run ended (IO thread) and starts this run's note
        if (getProcessName() == packageName) app.kestrel.browser.Io.exec { app.kestrel.browser.diag.CrashNote.scrubEngineReports(this) } // PV1: the engine's crash dumps (page memory) and the page address in their details do not stay on disk
        if (getProcessName() == packageName) app.kestrel.browser.diag.LiveDiag.init(this) // LD1: the owner's switch is read here; off = nothing is recorded
        if (getProcessName() == packageName) app.kestrel.browser.diag.StartTimeline.appCreated()
        if (getProcessName() == packageName) ProcessLife.init(this)
        // SPD1b (REVIEW_2026-11-21_SPEED SP5): the filter engine (6.8 MB list, PSL, cosmetic index) and the SnakeYAML warm-up are NOT started here any more. This Application is also
        // created for the daily ReleaseCheckJob / UpdateJob, an install result or a restarted download service, where nobody needs them: that cost 5-15 s of tablet CPU and pushed the
        // browser's own pages out of the file cache. BrowserActivity.onCreate starts both as its first line (about 100 ms later, still before buildUi); FilterUpdater starts the engine
        // only when it really compiles a new set.
    }
}
