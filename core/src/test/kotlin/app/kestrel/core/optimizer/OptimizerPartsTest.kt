package app.kestrel.core.optimizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OptimizerPartsTest {
    private fun sample(scale: Double = 1.0, compat: Double = 25.0, mem: Double = 600.0, ok: Boolean = true): Sample {
        val m = HashMap<String, Double>()
        for (x in Metrics.balanced) m[x.id] = (if (x.higherIsBetter) 100.0 * scale else 100.0 / scale)
        m[Metrics.COMPAT] = compat; m[Metrics.MEM] = mem
        return Sample(m, ok)
    }
    private fun Sample.withGl(v: Double) = Sample(values + (Metrics.GL to v), ok)
    private val noisy = listOf(sample(1.00), sample(1.01), sample(0.99), sample(1.02), sample(0.98), sample(1.0))
    private val metrics = Metrics.balanced

    @Test fun weightsSumToOneForEveryPriority() {
        for (p in Priority.values()) assertEquals(p.name, 1.0, Metrics.forPriority(p).sumOf { it.weight }, 1e-9)
        assertTrue("battery shifts weight to processor time", Metrics.forPriority(Priority.BATTERY).first { it.id == Metrics.CPU }.weight > Metrics.balanced.first { it.id == Metrics.CPU }.weight)
    }

    @Test fun aMetricGainIsSignedByItsDirection() {
        val fps = Metrics.balanced.first { it.id == Metrics.FPS_CSS }; val ms = Metrics.balanced.first { it.id == Metrics.SCRIPT }
        assertTrue(fps.gain(30.0, 36.0) > 0); assertTrue(fps.gain(30.0, 24.0) < 0)
        assertTrue(ms.gain(2000.0, 1800.0) > 0); assertTrue(ms.gain(2000.0, 2300.0) < 0)
        assertEquals("a value at zero stays defined", 0.0, Metrics.balanced.first { it.id == Metrics.LATE }.gain(0.0, 0.0), 1e-12)
    }

    @Test fun aClearGainIsAcceptedACleatLossRejectedASmallWobbleIsLeftAlone() {
        assertEquals(Verdict.ACCEPT, Decider.decide(noisy, listOf(sample(1.10), sample(1.11)), metrics, Guards()).verdict)
        assertEquals(Verdict.REJECT, Decider.decide(noisy, listOf(sample(0.90), sample(0.91)), metrics, Guards()).verdict)
        assertEquals(Verdict.INCONCLUSIVE, Decider.decide(noisy, listOf(sample(1.012), sample(1.008)), metrics, Guards()).verdict)
    }

    @Test fun theGuardsHoldWhateverTheScore() {
        assertEquals("a feature test that stopped passing", Verdict.REJECT, Decider.decide(noisy, listOf(sample(1.2, compat = 24.0), sample(1.2, compat = 24.0)), metrics, Guards()).verdict)
        assertEquals("WebGL that stopped working", Verdict.REJECT, Decider.decide(listOf(sample(1.00).withGl(1.0), sample(1.01).withGl(1.0), sample(0.99).withGl(1.0)), listOf(sample(1.2).withGl(0.0), sample(1.2).withGl(0.0)), metrics, Guards()).verdict)
        assertEquals("memory over the limit", Verdict.REJECT, Decider.decide(noisy, listOf(sample(1.2, mem = 700.0), sample(1.2, mem = 700.0)), metrics, Guards(maxMemMb = 60.0)).verdict)
        assertEquals("memory under a higher limit", Verdict.ACCEPT, Decider.decide(noisy, listOf(sample(1.2, mem = 700.0), sample(1.2, mem = 700.0)), metrics, Guards(maxMemMb = 140.0)).verdict)
        assertEquals("a failed page", Verdict.FAILED, Decider.decide(noisy, listOf(sample(1.2), sample(1.2, ok = false)), metrics, Guards()).verdict)
        assertEquals("the owner saw a fault", Verdict.FAILED, Decider.decide(noisy, listOf(sample(1.2), sample(1.2)), metrics, Guards(), ownerOk = false).verdict)
        val oneBad = Sample(sample(1.15).values + (Metrics.INPUT to 100.0 * 1.6), true)
        assertEquals("one thing much worse even if the total is better", Verdict.REJECT, Decider.decide(noisy, listOf(oneBad, oneBad), metrics, Guards()).verdict)
    }

    @Test fun oneOddSampleCannotRejectASettingButASteadyLossStill() {
        // the first real run: processor time 13060 ms once and 7770 ms the next time, against 7210 ms in the baselines (gcsmall was rejected for it)
        fun cpu(v: Double) = Sample(sample().values + (Metrics.CPU to v), true)
        val base = listOf(cpu(7200.0), cpu(7250.0), cpu(7150.0), cpu(7230.0))
        assertTrue("one outlier is not a rejection", Decider.decide(base, listOf(cpu(13060.0), cpu(7770.0)), metrics, Guards()).verdict != Verdict.REJECT)
        assertEquals("a loss in every sample is", Verdict.REJECT, Decider.decide(base, listOf(cpu(25400.0), cpu(25010.0)), metrics, Guards()).verdict)
    }

    @Test fun aRetiredExperimentExistsInTheCatalogAndIsLeftOutOfAPlan() {
        assertTrue(Catalog.RETIRED.isNotEmpty() && Catalog.RETIRED.all { Catalog.byId(it) != null })
        val steps = PlanBuilder.build(Catalog.all, Catalog.RETIRED)
        assertTrue("hw2 is not planned", steps.none { it.experimentId == "hw2" })
    }

    @Test fun tooFewBaselinesCannotJudge() {
        assertEquals(Verdict.INCONCLUSIVE, Decider.decide(listOf(sample()), listOf(sample(1.3)), metrics, Guards()).verdict)
    }

    @Test fun aNoisyTabletRaisesTheBarAndAQuietOneLowersIt() {
        val loud = listOf(sample(1.0), sample(1.25), sample(0.8), sample(1.15), sample(0.85), sample(1.0))
        assertTrue(Decider.noise(loud, metrics) > Decider.noise(noisy, metrics) * 3)
        assertEquals("a 6 % gain is lost in that noise", Verdict.INCONCLUSIVE, Decider.decide(loud, listOf(sample(1.06), sample(1.06)), metrics, Guards()).verdict)
    }

    @Test fun aBorderlineResultAsksForOneMoreSample() {
        val thr = Decider.threshold(noisy, 2, metrics)
        val borderline = listOf(sample(1.0 + thr * 1.2), sample(1.0 + thr * 1.2))
        assertTrue(Decider.borderline(noisy, borderline, metrics))
        assertFalse(Decider.borderline(noisy, listOf(sample(1.3), sample(1.3)), metrics))
        assertFalse(Decider.borderline(noisy, listOf(sample(1.0), sample(1.0)), metrics))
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

    @Test fun thePlanOpensAndClosesWithBaselinesAndSpreadsThemThrough() {
        val steps = PlanBuilder.build(Catalog.all)
        assertEquals(StepKind.BASELINE, steps.first().kind); assertEquals(2, steps.first().samples)
        assertEquals(StepKind.BASELINE, steps.last().kind); assertEquals(StepKind.COMBINED, steps[steps.size - 2].kind)
        assertEquals(Catalog.all.size, steps.count { it.kind == StepKind.EXPERIMENT })
        assertTrue("baselines also sit between the experiments (drift)", steps.count { it.kind == StepKind.BASELINE } >= 4)
        assertTrue("it fits an evening (the real plan: retired experiments are never planned)", PlanBuilder.build(Catalog.all, Catalog.RETIRED).sumOf { it.estMin } in 40.0..120.0)
        assertEquals("hardware first: the biggest expected gain", "hw1", steps.first { it.kind == StepKind.EXPERIMENT }.experimentId)
    }

    /** BRV2 (research/BRAVE_SMOOTH.md section 7): the optimized shader variants (Mozilla's default) are tested alone, only while the chip draws, one engine start, with the glitch question. */
    @Test fun brv2TheOptimizedDrawingProgramsAreTestedAlone() {
        val e = Catalog.byId("wr_optshaders")!!
        assertTrue(e.hardwareOnly && e.askGlitch && e.restart && e.group == Group.DRAW && e.id !in Catalog.RETIRED)
        val c = e.changes.single() as Change.Pref
        assertEquals("gfx.webrender.use-optimized-shaders", c.name); assertEquals("true", c.value)
        assertTrue("the name is allowed", Catalog.isAllowed(c))
        assertTrue("the plan still fits an evening", PlanBuilder.build(Catalog.all, Catalog.RETIRED).sumOf { it.estMin } in 40.0..120.0)
    }

    /** HWA1d (research/HWA1_VERIFICATION_2026-12-11.md): the backwards-labelled compiler test is retired and replaced; the five graphics-chip tests run only while the chip draws, one engine start each, with the glitch question. */
    @Test fun hwa1dTheCompilerTestIsFixedAndTheGraphicsChipTestsAskAboutGlitches() {
        assertTrue("jitoff measured the opposite of its title", "jitoff" in Catalog.RETIRED)
        val jit3 = Catalog.byId("jit3")!!
        val c = jit3.changes.single() as Change.Pref
        assertEquals("javascript.options.baselinejit.offthread_compilation_strategy", c.name); assertEquals("3", c.value)
        for (id in listOf("shaders_lazy", "shaders_disk", "wr_partial", "wr_pbo", "wr_scissor")) {
            val e = Catalog.byId(id)!!
            assertTrue(id, e.hardwareOnly && e.askGlitch && e.restart && e.group == Group.DRAW && id !in Catalog.RETIRED)
        }
        assertEquals(listOf("gfx.webrender.max-partial-present-rects", "gfx.webrender.allow-partial-present-buffer-age"), Catalog.byId("wr_partial")!!.changes.map { it.key })
        assertTrue("the texture-upload name is the one exact exception to the privacy words", Catalog.isAllowed(Change.Pref("gfx.webrender.pbo-uploads", "true")) && !Catalog.isAllowed(Change.Pref("toolkit.telemetry.upload", "true")) && !Catalog.isAllowed(Change.Pref("gfx.webrender.pbo-uploads.telemetry", "true")))
    }
}
