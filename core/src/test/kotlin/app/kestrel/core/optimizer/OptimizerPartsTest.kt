package app.kestrel.core.optimizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val CATALOG_FINGERPRINT = -1104196957

class OptimizerPartsTest {
    private fun sample(scale: Double = 1.0, compat: Double = 25.0, mem: Double = 600.0, ok: Boolean = true): Sample {
        val m = HashMap<String, Double>()
        for (x in Metrics.balanced) m[x.id] = (if (x.higherIsBetter) 100.0 * scale else 100.0 / scale)
        m[Metrics.COMPAT] = compat; m[Metrics.MEM] = mem
        return Sample(m, ok)
    }
    private val metrics = Metrics.balanced

    @Test fun weightsSumToOneForEveryPriority() {
        for (p in Priority.values()) assertEquals(p.name, 1.0, Metrics.forPriority(p).sumOf { it.weight }, 1e-9)
        assertTrue("battery shifts weight to processor time", Metrics.forPriority(Priority.BATTERY).first { it.id == Metrics.CPU }.weight > Metrics.balanced.first { it.id == Metrics.CPU }.weight)
    }

    @Test fun aMetricGainIsSignedByItsDirection() {
        val fps = Metrics.balanced.first { it.id == Metrics.FPS_CLIPS }; val ms = Metrics.balanced.first { it.id == Metrics.SCRIPT }
        assertTrue(fps.gain(30.0, 36.0) > 0); assertTrue(fps.gain(30.0, 24.0) < 0)
        assertTrue(ms.gain(2000.0, 1800.0) > 0); assertTrue(ms.gain(2000.0, 2300.0) < 0)
        assertEquals("a value at zero stays defined", 0.0, Metrics.observed.first { it.id == Metrics.LATE }.gain(0.0, 0.0), 1e-12)
    }

    // ---------------------------------------------------------------- ATV2c statistics (research/AUTOTUNE_V2_VERIFICATION.md section 4)

    @Test fun theTDistributionMatchesTheTables() {
        assertEquals(0.9633, StatsV2.tCdf(2.0, 10.0), 1e-4)
        assertEquals(0.5, StatsV2.tCdf(0.0, 3.0), 1e-12)
        assertEquals(1.0 - StatsV2.tCdf(1.5, 4.0), StatsV2.tCdf(-1.5, 4.0), 1e-12)
        assertEquals(2.776, StatsV2.tQuantile(0.975, 4.0), 1e-3)
        assertEquals(12.706, StatsV2.tQuantile(0.975, 1.0), 1e-2)
        assertEquals(1.960, StatsV2.tQuantile(0.975, 100000.0), 1e-2)
        assertEquals(0.5, StatsV2.betaI(1.0, 1.0, 0.5), 1e-12)
    }

    @Test fun holmStepsDownAndStopsAtTheFirstMiss() {
        assertEquals(setOf("a", "b"), StatsV2.holm(mapOf("a" to 0.001, "b" to 0.012, "c" to 0.04, "d" to 0.5), 0.05))   // 0.001<=0.0125, 0.012<=0.0167, 0.04>0.025
        assertEquals(emptySet<String>(), StatsV2.holm(mapOf("a" to 0.03, "b" to 0.04), 0.05))
        assertEquals(setOf("a"), StatsV2.holm(mapOf("a" to 0.04), 0.05))
    }

    private fun at(x: Sample, t: Double) = Sample(x.values + ("at_s" to t), x.ok)

    @Test fun aStartIsComparedWithTheBaselinesAroundItSoDriftCancels() {
        // the tablet gets 10 % slower between two baselines; a start halfway with no change of its own sits at the interpolation
        val before = at(sample(1.0), 0.0); val after = at(sample(1.0 / 1.10), 100.0); val mid = at(sample(1.0 / Math.sqrt(1.10)), 50.0)
        val per = Judge.perMetric(metrics, before, after, mid)!!
        assertEquals(0.0, Judge.weighted(metrics, per), 2e-3)
        assertTrue("against the first baseline alone it would look worse", Judge.weighted(metrics, Judge.perMetric(metrics, before, null, mid)!!) < -0.04)
    }

    @Test fun theEstimateHasAFloorSoThreeLuckyAgreeingPairsProveNothingSmall() {
        val e = Judge.estimate(listOf(0.010, 0.010, 0.010), 0.0)!!
        assertEquals(Judge.D_FLOOR, e.sEff, 1e-12)
        assertTrue("1 % with a 1.2 % floor on three pairs is not significant", e.p > 0.05)
        val big = Judge.estimate(listOf(0.10, 0.11, 0.09, 0.10), 0.02)!!
        assertTrue(big.p < 0.005 && big.lo > 0 && big.gain > 0.09)
        assertTrue("the null pairs raise the floor", Judge.estimate(listOf(0.01, 0.01, 0.01), 0.05)!!.sEff >= 0.0375 - 1e-12)
        assertTrue("an MDE is reported", Judge.estimate(listOf(0.0, 0.01, -0.01), 0.0)!!.mdePct > 0.02)
    }

    @Test fun theRoundPatternPutsABaselineAfterEverySecondStartAndTheShuffleIsSeeded() {
        val r = PlanBuilder.round(listOf("a", "b", "c", "d", "e"), SlotKind.ARM, 1, 2, 1)
        assertEquals(listOf("ARM", "ARM", "BASE", "ARM", "ARM", "BASE", "ARM", "BASE"), r.map { it.kind.name })
        assertEquals("the sham is the second baseline", listOf(false, true, false), r.filter { it.kind == SlotKind.BASE }.map { it.sham })
        val ids = (1..10).map { "x$it" }
        assertEquals(PlanBuilder.shuffled(ids, 42L, 3), PlanBuilder.shuffled(ids, 42L, 3))
        assertTrue(PlanBuilder.shuffled(ids, 42L, 3) != PlanBuilder.shuffled(ids, 42L, 4))
        assertEquals(ids.toSet(), PlanBuilder.shuffled(ids, 7L, 1).toSet())
    }

    @Test fun theModesAreWhatTheOwnerWasPromised() {
        assertEquals(0, RunMode.SNAPSHOT.maxRounds); assertFalse(RunMode.SNAPSHOT.canAsk)
        assertEquals(8, RunMode.STANDARD.maxArms); assertTrue(RunMode.STANDARD.budgetMin in 100..150); assertTrue(RunMode.STANDARD.canAsk)
        assertTrue(RunMode.OVERNIGHT.budgetMin in 360..480); assertFalse("nobody answers questions at night", RunMode.OVERNIGHT.canAsk)
    }

    @Test fun configsCompareAsText() {
        val a = Config(mapOf("x.y" to "1", "a.b" to "true"), mapOf("zz_live_key" to 0))     // a key that is not an experiment's boot setting: every catalog setting now needs a restart
        assertEquals(a, Config.parse(a.canonical()))
        assertEquals("p:a.b=true;p:x.y=1;s:zz_live_key=0", a.canonical())
        assertEquals("p:a.b=true;p:x.y=1", a.enginePart())
        assertEquals(Config(), Config.parse(""))
    }

    @Test fun aFlipTakesTheOppositeOfTheEnginesOwnValueAndNeedsOne() {
        val base = Config()
        val flip = listOf<Change>(Change.Flip("gfx.webrender.paths"))
        assertEquals("true", base.with(flip, mapOf("gfx.webrender.paths" to "false"))!!.engine["gfx.webrender.paths"])
        assertEquals("false", base.with(flip, mapOf("gfx.webrender.paths" to "true"))!!.engine["gfx.webrender.paths"])
        assertNull("no readable default: the experiment cannot be set up", base.with(flip, emptyMap()))
    }

    @Test fun theCatalogIsSaneAndNeverTouchesPrivacyOrSecurity() {
        val ids = Catalog.all.map { it.id }
        assertEquals("ids are unique", ids.size, ids.toSet().size)
        for (e in Catalog.all) { assertTrue(e.id + " has changes", e.changes.isNotEmpty()); for (c in e.changes) assertTrue("${e.id}: ${c.key} is allowed", Catalog.isAllowed(c)) }
        for (bad in listOf("privacy.trackingprotection.enabled", "network.trr.mode", "network.dns.disableIPv6", "security.tls.version.min", "network.cookie.cookieBehavior", "privacy.resistFingerprinting",
            "dom.security.https_only_mode", "geo.enabled", "datareporting.healthreport.uploadEnabled", "browser.safebrowsing.malware.enabled"))
            assertFalse("$bad must be refused", Catalog.isAllowed(Change.Pref(bad, "false")))
        assertTrue(Catalog.isAllowed(Change.Pref("layout.css.stylo-threads", "2")))
        assertEquals("every app-setting key is typed", Catalog.settingKeys().keys, Catalog.all.flatMap { it.settingChanges() }.map { it.prefKey }.toSet())
        assertTrue("the hardware trial is an app setting the DrawTrial rule understands", Catalog.byId("hw1")!!.changes.any { it is Change.Setting && it.prefKey == "draw_trial" && it.value == 1 })
        assertTrue("only experiments that change the drawing ask the owner about glitches", Catalog.all.filter { it.askGlitch }.all { it.group == Group.DRAW })
    }

    @Test fun theOrderPutsTheBiggestExpectedGainFirstAndRetiredOnesNeverRun() {
        assertEquals("hardware first: the biggest expected gain", "hw1", PlanBuilder.order(Catalog.all).first().id)
        val st = RunMachine().start("r", 1L, RunMode.OVERNIGHT, Priority.BALANCED, Config(), emptySet(), "162.0", "x")
        assertTrue(st.arms.none { it in Catalog.RETIRED })
        for (id in Catalog.RETIRED) assertTrue("$id stays in the catalog (its old results still have a title)", Catalog.byId(id) != null)
    }

    /** B3 (Muse): the catalog's content is pinned next to its version. Changed an experiment? Raise Catalog.VERSION and put the new fingerprint here (the history then re-tests everything). */
    @Test fun theCatalogVersionMovesWithItsContent() {
        assertEquals("Catalog changed: raise Catalog.VERSION and update this pin", 4 to CATALOG_FINGERPRINT, Catalog.VERSION to Catalog.fingerprint())
    }

    /** ATV2a / B11: the two pinned no-ops are retired; the new arms exist, are allowed and are in the names tools/check-gecko-prefs.sh checks. */
    @Test fun atv2TheNoOpsAreRetiredAndTheNewArmsAreThere() {
        assertTrue("nocaptchaobs" in Catalog.RETIRED && "noformfill" in Catalog.RETIRED)
        for (id in listOf("wr_batched", "wr_tiles512", "imgcache", "memcache32", "bfcache4", "stylo1", "noprelaunch")) {      // dp_expiry: retired in ATV5c
            val e = Catalog.byId(id)!!
            assertTrue(id, e.id !in Catalog.RETIRED && e.restart && e.changes.all { Catalog.isAllowed(it) })
        }
        assertTrue(Catalog.byId("wr_batched")!!.hardwareOnly)
        assertTrue("the new names are checked against the engine", Catalog.engineNames().containsAll(listOf("gfx.webrender.batched-texture-uploads", "gfx.webrender.picture-tile-width", "apz.displayport_expiry_ms", "dom.ipc.processPrelaunch.enabled")))
    }

    /** BRV2 (research/BRAVE_SMOOTH.md section 7): the optimized shader variants (Mozilla's default) are tested alone, only while the chip draws, one engine start, with the glitch question. */
    @Test fun brv2TheOptimizedDrawingProgramsAreTestedAlone() {
        val e = Catalog.byId("wr_optshaders")!!
        assertTrue(e.hardwareOnly && e.askGlitch && e.restart && e.group == Group.DRAW && e.id !in Catalog.RETIRED)
        val c = e.changes.single() as Change.Pref
        assertEquals("gfx.webrender.use-optimized-shaders", c.name); assertEquals("true", c.value)
        assertTrue("the name is allowed", Catalog.isAllowed(c))
    }

    /** HWA1d (research/HWA1_VERIFICATION_2026-12-11.md): the backwards-labelled compiler test is retired and replaced; the five graphics-chip tests run only while the chip draws, one engine start each, with the glitch question. */
    /** ATV3b (research/AUTOTUNE_V3_VERIFICATION.md claim 2): the arm's own engine value wins over what an app setting implies (alpha155 failed wr_optshaders on its own correct value). */
    @Test fun atv3bTheVerifierExpectsTheArmsValueNotTheDrawTrialsGuess() {
        val arm = Config(mapOf("gfx.webrender.use-optimized-shaders" to "true"), mapOf("draw_trial" to 1)).expectedEngine()
        assertEquals("true", arm["gfx.webrender.use-optimized-shaders"])
        val base = Config(emptyMap(), mapOf("draw_trial" to 1, "lab_dither" to 1)).expectedEngine()
        assertEquals("false", base["gfx.webrender.use-optimized-shaders"]); assertEquals("false", base["gfx.webrender.dithering"])
        val wr = Catalog.byId("wr_optshaders")!!
        val c = Config(emptyMap(), mapOf("draw_trial" to 1)).with(wr.changes, emptyMap())!!
        assertEquals("the real arm, built the way a run builds it", "true", c.expectedEngine()["gfx.webrender.use-optimized-shaders"])
    }

    /** ATV3c/g: no active arm is a flip any more (a flip's title said the opposite of what ran), five measured no-gain arms are retired, and a flip is printed as the value it really tested. */
    @Test fun atv3cTheCatalogSaysWhatItTestsAndRetiresWhatTheBenchCannotSee() {
        val active = Catalog.all.filter { it.id !in Catalog.RETIRED }
        assertTrue("no active flip: " + active.filter { e -> e.changes.any { it is Change.Flip } }.map { it.id }, active.none { e -> e.changes.any { it is Change.Flip } })
        for (id in listOf("defer_decode", "gcsmall", "scroll0", "scroll2", "shaders_lazy")) assertTrue(id, id in Catalog.RETIRED)
        assertEquals("false", (Catalog.byId("wrpaths")!!.changes.single() as Change.Pref).value)
        assertEquals("`image.decode.defer_if_not_visible=false` (the engine's own value is true)", AiBrief.testedText(Change.Flip("image.decode.defer_if_not_visible"), mapOf("image.decode.defer_if_not_visible" to "true")))
        val first = PlanBuilder.order(active).map { it.id }.filter { it !in setOf("hw1", "bytecode", "dither", "gcpar") }.take(5)
        assertEquals("the arm that never ran comes first, then the untested script and drawing arms", listOf("wr_optshaders", "jit3", "shaders_disk", "wr_batched", "wr_pbo"), first)
    }

    /** ATV3d: the score holds no metric that was pinned or two-moded in the first Standard run, sums to 1 for every priority, and the brief says how small a change the run could prove. */
    @Test fun atv3dTheScoreLeavesOutWhatHasNoSignal() {
        val ids = Metrics.balanced.map { it.id }.toSet()
        for (dead in listOf(Metrics.FPS_BLUR, Metrics.SCROLL, Metrics.FPS_CSS, Metrics.LATE)) { assertFalse(dead, dead in ids); assertTrue(dead, Metrics.observed.any { it.id == dead }) }
        for (live in listOf(Metrics.APP_LOAD, Metrics.APP_RENDER, Metrics.APP_TYPE, Metrics.RAMP_64, Metrics.CACHE_WARM)) assertTrue(live, live in ids)
        assertTrue("scored and observed never overlap", Metrics.observed.none { it.id in ids })
        for (p in Priority.values()) assertEquals(p.name, 1.0, Metrics.forPriority(p).sumOf { it.weight }, 1e-9)
        assertEquals(1.0, Metrics.balanced.sumOf { it.weight }, 1e-9)
        assertEquals("Standard may run 8 rounds (its 130 minutes still cap it)", 8, RunMode.STANDARD.maxRounds)
    }

    @Test fun hwa1dTheCompilerTestIsFixedAndTheGraphicsChipTestsAskAboutGlitches() {
        assertTrue("jitoff measured the opposite of its title", "jitoff" in Catalog.RETIRED)
        val jit3 = Catalog.byId("jit3")!!
        val c = jit3.changes.single() as Change.Pref
        assertEquals("javascript.options.baselinejit.offthread_compilation_strategy", c.name); assertEquals("3", c.value)
        assertTrue("shaders_lazy retired in catalog 4 (ATV3: -0.1 %, no upside)", "shaders_lazy" in Catalog.RETIRED)
        for (id in listOf("shaders_disk", "wr_partial", "wr_pbo", "wr_scissor")) {
            val e = Catalog.byId(id)!!
            assertTrue(id, e.hardwareOnly && e.askGlitch && e.restart && e.group == Group.DRAW && id !in Catalog.RETIRED)
        }
        assertEquals(listOf("gfx.webrender.max-partial-present-rects", "gfx.webrender.allow-partial-present-buffer-age"), Catalog.byId("wr_partial")!!.changes.map { it.key })
        assertTrue("the texture-upload names are the exact exceptions to the privacy words", Catalog.isAllowed(Change.Pref("gfx.webrender.pbo-uploads", "true")) && Catalog.isAllowed(Change.Pref("gfx.webrender.batched-texture-uploads", "true")) && !Catalog.isAllowed(Change.Pref("toolkit.telemetry.upload", "true")) && !Catalog.isAllowed(Change.Pref("gfx.webrender.pbo-uploads.telemetry", "true")))
    }

    /** ATV2e: the video lab table names every case, scrubs notes, and its JSON array has one object per row with the numbers an agent compares. */
    @Test fun videoLabReportIsATableAndAJsonArray() {
        val rows = listOf(
            VideoLabRow(30, "TextureView", "TextureView", 8.0, 240, 0, 0, 0, 480, 12, 1, 31.5, ""),
            VideoLabRow(60, "SurfaceView", "SurfaceView", 8.0, 420, 60, 0, 4, 40, 0, 0, 18.25, "see https://example.com/x?q=secret"),
            VideoLabRow(60, "own GL on SurfaceView", "own GL on SurfaceView", 0.0, 0, 0, 0, 0, 0, 0, 0, 0.0, "no picture within 10 s"),
        )
        val md = VideoLabReport.markdown(rows, "")
        assertEquals("a header, a rule and one line per case", 2 + rows.size, md.lines().count { it.startsWith("| ") })
        assertTrue(md.contains("| 30 fps | TextureView | TextureView | 30.0 | 0 |") && md.contains("| 60 fps | SurfaceView | SurfaceView | 52.5 | 60 | 4 |"))
        assertFalse("an address in a note is scrubbed", md.contains("example.com") || md.contains("secret"))
        val js = VideoLabReport.json(rows)
        assertTrue(js.startsWith("[{") && js.endsWith("}]") && js.split("\"clipFps\"").size == 4)
        assertTrue(js.contains("\"shownFps\":52.5") && js.contains("\"cpuPct\":18.25") && !js.contains("example.com"))
        assertTrue("a skipped lab says why and draws no table", VideoLabReport.markdown(emptyList(), "the own GL renderer needs Android 13 or older").let { it.contains("Not run: the own GL") && !it.contains("| clip |") })
    }

    /** ATV2d: app.html's module tree reaches every module exactly once, each module is a real parse cost, only the root reports; the cache resource is 8 KB with a stable ETag. */
    @Test fun benchGenMakesATreeOfModulesAndACacheableResource() {
        val n = 240
        val imported = IntArray(n)
        for (i in 0 until n) {
            val t = BenchGen.moduleText(i, n, "7")
            val imps = Regex("from '\\./(\\d+)\\.js\\?n=240&s=7'").findAll(t).map { it.groupValues[1].toInt() }.toList()
            assertEquals(BenchGen.children(i, n), imps)
            for (c in imps) imported[c]++
            assertTrue("module $i is about 2 KB: ${t.length}", t.length in 1500..4000)
            assertEquals("only the root writes the result", i == 0, t.contains("window.__kbGraph"))
            assertTrue(t.contains("export function f(x)"))
        }
        assertEquals("the root is imported by nobody", 0, imported[0])
        assertTrue("every other module exactly once", (1 until n).all { imported[it] == 1 })
        val b = BenchGen.cacheBody(3)
        assertTrue(b.length in 8192..8400 && b.startsWith("// cacheable resource 3"))
        assertEquals("\"kb-3-v1\"", BenchGen.etag(3))
        assertTrue("observed metrics never carry weight", Metrics.observed.all { it.weight == 0.0 } && Metrics.observed.none { o -> Metrics.balanced.any { it.id == o.id } })
    }

    /** ATV4b: the measured list holds only real, active arms, and what is left for a Focused run starts with the arms the owner's runs never measured. */
    @Test fun atv4bTheMeasuredListIsRealAndLeavesTheNeverMeasuredArmsFirst() {
        assertTrue(Catalog.MEASURED.all { Catalog.byId(it) != null && it !in Catalog.RETIRED })
        val plan = OptReport.focusedPlan(Catalog.MEASURED + Catalog.RETIRED, true).map { it.id }
        assertEquals(listOf("wr_optshaders", "jit3", "shaders_disk", "wr_batched"), plan.take(4))
        assertEquals("11 arms are left (ATV5: dp_expiry retired, wr_tiles512 measured by the first Focused run)", 11, plan.size)
        assertTrue("processor drawing leaves out the graphics-chip arms", OptReport.focusedPlan(Catalog.MEASURED + Catalog.RETIRED, false).none { it.hardwareOnly })
        assertEquals("the hash is the arm's changes, not its title", Catalog.armHash(Catalog.byId("stylo1")!!), Catalog.armHash(Experiment("x", "y", "z", Group.CPU, listOf(Change.Pref("layout.css.stylo-threads", "1")), true, 0.1)))
    }

    /** ATV4c (owner 2026-12-12: "one of the video tests is not as smooth"): on the owner's own alpha155 numbers the brief names video test 4 (60 a second, TextureView) and says what the lab cannot see. */
    @Test fun atv4cTheBriefNamesTheLeastSmoothVideoTest() {
        val rows = listOf(
            VideoLabRow(30, "TextureView", "TextureView", 8.0, 240, 0, 0, 0, 240, 40, 0, 50.5, ""),
            VideoLabRow(30, "SurfaceView", "SurfaceView", 8.0, 240, 0, 0, 0, 0, 0, 0, 19.5, ""),
            VideoLabRow(30, "own GL on SurfaceView", "own GL on SurfaceView", 8.0, 241, 0, 0, 0, 0, 0, 0, 39.5, ""),
            VideoLabRow(60, "TextureView", "TextureView", 8.004, 481, 0, 0, 0, 425, 231, 2, 74.3, ""),
            VideoLabRow(60, "SurfaceView", "SurfaceView", 8.0, 480, 0, 0, 0, 0, 0, 0, 26.75, ""),
            VideoLabRow(60, "own GL on SurfaceView", "own GL on SurfaceView", 8.003, 481, 0, 0, 0, 0, 0, 0, 62.7, ""),
        )
        val s = VideoLabReport.leastSmooth(rows)
        assertTrue(s, s.startsWith("Least smooth by these numbers: video test 4 of 6 (60 a second, TextureView): about 53 of 60 pictures a second"))
        assertTrue(s, s.contains("231 of those frames") && s.contains("65 Hz") && s.contains("no 60 Hz mode"))
        assertTrue(VideoLabReport.markdown(rows).contains("video test 4 of 6"))
        assertTrue(VideoLabReport.leastSmooth(rows.filter { it.path != "TextureView" }).startsWith("Least smooth: none by these numbers"))
        assertTrue(VideoLabReport.leastSmooth(emptyList()).startsWith("Least smooth: no test"))
    }

    /**
     * ATV5c (first Focused run: dp_expiry FAILED, "apz.displayport_expiry_ms is 180000, wanted 15000"): an engine preference the app itself sets LIVE (setGeckoPref at every engine start, e.g. the
     * Scroll feel) overwrites what a run wrote into the config file, so no active arm may change one of those names.
     */
    @Test fun atv5cNoActiveArmChangesAPreferenceTheAppSetsLive() {
        assertTrue("dp_expiry" in Catalog.RETIRED)
        val root = listOf(java.io.File("../geckoapp/src/main/kotlin"), java.io.File("geckoapp/src/main/kotlin")).first { it.isDirectory }
        val live = root.walkTopDown().filter { it.isFile && it.name.endsWith(".kt") }.flatMap { f -> Regex("setGeckoPref\\(\"([a-z0-9_.\\-]+)\"").findAll(f.readText()).map { it.groupValues[1] } }.toSet()
        assertTrue("the scan finds the live names: $live", "apz.displayport_expiry_ms" in live)
        val clash = Catalog.all.filter { it.id !in Catalog.RETIRED }.flatMap { e -> e.engineChanges().map { e.id to it.key } }.filter { it.second in live }
        assertTrue("arms whose value the app overwrites live: $clash", clash.isEmpty())
    }
}
