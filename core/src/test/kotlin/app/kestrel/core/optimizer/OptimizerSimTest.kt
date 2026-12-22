package app.kestrel.core.optimizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random
import kotlin.math.exp

/** A pretend tablet: every configuration has a true effect per experiment, the numbers wobble like the real ones do (seeded, so a test never flakes). */
class World(
    private val effects: Map<String, Double> = emptyMap(),        // experiment id -> true gain on every scored metric (+0.10 = 10 % better)
    private val memDelta: Map<String, Double> = emptyMap(),       // experiment id -> extra MB
    private val compatBreak: Set<String> = emptySet(),            // experiments that make a feature test fail
    private val crashing: Set<String> = emptySet(),               // experiments whose start kills the app
    private val glitch: Set<String> = emptySet(),                 // experiments where the owner would see a drawing fault
    private val noise: Double = 0.05,
    private val flipDefault: String = "false",
    private val drift: Double = 0.0,                              // the whole tablet gets this much slower per measured start (heat, a background job)
    private val fadeAfter: Int = Int.MAX_VALUE,                   // effects vanish from this measured start on (a gain that does not repeat)
    engineValues: Map<String, String> = emptyMap(),               // what the running engine reports for a catalog name (default: a value no arm uses)
    private val seed: Long = 0L,
    private val observedFx: Map<String, Double> = emptyMap(),     // ATV2d: experiment id -> true gain on every OBSERVED (unscored) metric
    private val withObserved: Boolean = false,                    // the daily-browsing pages ran on every start
) {
    val defaults: Map<String, String> = Catalog.all.flatMap { it.changes }.mapNotNull { c -> when (c) { is Change.Flip -> c.name to flipDefault; is Change.Pref -> c.name to "engine-own"; else -> null } }.toMap() + engineValues
    private val base = mapOf(Metrics.SCRIPT to 2000.0, Metrics.LAYOUT to 500.0, Metrics.FPS_CSS to 30.0, Metrics.FPS_BLUR to 25.0, Metrics.FPS_CLIPS to 20.0, Metrics.LATE to 40.0,
        Metrics.SCROLL to 60.0, Metrics.INPUT to 120.0, Metrics.START to 4000.0, Metrics.CPU to 30000.0, Metrics.COMPAT to 25.0, Metrics.MEM to 600.0,
        // ATV3d (catalog 4): the daily-page numbers that are scored now
        Metrics.APP_LOAD to 3400.0, Metrics.APP_RENDER to 184.0, Metrics.APP_TYPE to 29.0, Metrics.RAMP_64 to 29.0, Metrics.CACHE_WARM to 234.0, Metrics.CACHE_304 to 290.0, Metrics.BF_BACK to 241.0)

    fun active(c: Config): List<Experiment> = Catalog.all.filter { e ->
        e.changes.all { ch -> when (ch) {
            is Change.Setting -> c.settings[ch.prefKey] == ch.value
            is Change.Pref -> c.engine[ch.name] == ch.value
            is Change.Flip -> c.engine[ch.name] == (if (defaults[ch.name] == "true") "false" else "true")
        } }
    }.filter { e -> e.changes.any { ch -> !(ch is Change.Setting && BASE_SETTINGS[ch.prefKey] == ch.value) } }

    fun crashes(c: Config) = active(c).any { it.id in crashing }
    fun glitch(id: String) = id in glitch

    fun measure(c: Config, n: Int): Sample {
        val on = active(c)
        val gain = (if (n < fadeAfter) on.sumOf { effects[it.id] ?: 0.0 } else 0.0) - drift * n
        val rng = Random(mix(c.canonical().hashCode().toLong() + seed * 7919, n.toLong()))
        val out = HashMap<String, Double>()
        for (m in Metrics.balanced) {
            val dir = if (m.higherIsBetter) 1.0 else -1.0
            out[m.id] = base.getValue(m.id) * exp(dir * gain + rng.nextGaussian() * noise)
        }
        out[Metrics.COMPAT] = base.getValue(Metrics.COMPAT) - (if (on.any { it.id in compatBreak }) 2 else 0)
        out[Metrics.MEM] = base.getValue(Metrics.MEM) + on.sumOf { memDelta[it.id] ?: 0.0 } + rng.nextGaussian() * 5
        if (withObserved) {
            val og = on.sumOf { observedFx[it.id] ?: 0.0 }
            for (m in Metrics.observed) { val dir = if (m.higherIsBetter) 1.0 else -1.0; out[m.id] = (if (m.id == Metrics.BF_OK) 1.0 else 300.0) * exp(dir * og + rng.nextGaussian() * noise) }
        }
        out["ctx_thermal"] = 0.0; out["ctx_cpu0_mhz"] = 1500.0 - (n % 3) * 100.0                     // context is carried along, never scored
        return Sample(out)
    }

    /** Java's Random gives nearly the same first numbers for neighbouring seeds (n, n+1): two samples of one configuration would then share their noise and the test would measure that, not the tool. Splitmix64 spreads them. */
    private fun mix(a: Long, b: Long): Long {
        var z = a * -7046029254386353131L + b * 7046029254386353131L + -4658895280553007687L
        z = (z xor (z ushr 30)) * -4658895280553007687L; z = (z xor (z ushr 27)) * -7723592293110705685L
        return z xor (z ushr 31)
    }

    companion object { val BASE_SETTINGS = mapOf("draw_trial" to 0, "lab_fps30" to 0, "lab_dither" to 0, "lab_bytecode" to 0, "lab_gcpar" to 0, "scroll_feel" to 1, "limit_clips" to 1) }
}

/** The app around the machine: restarts take 40 s, a measured pass 60 s, a question 10 s (so the budget behaves like on the tablet). */
class Sim(val world: World, mode: RunMode = RunMode.STANDARD, priority: Priority = Priority.BALANCED, budgetMin: Int? = null, skip: Set<String> = emptySet(), only: Set<String> = emptySet(),
          val base: Config = Config(emptyMap(), World.BASE_SETTINGS), runId: String = "t1") {
    val machine = RunMachine()
    var st: RunState = machine.start(runId, T0, mode, priority, base, skip, "162.0", "0.3.0-alpha155", only, budgetMin ?: mode.budgetMin)
    var samples = 0; var restarts = 0; var asks = 0
    val askedKeys = ArrayList<String>()

    /** Runs to the end. [persist] true = after every step the state goes through its disk text and back (a kill at every possible point). */
    fun run(persist: Boolean = false, maxIter: Int = 200_000): RunState {
        var now = T0
        st = st.copy(bootMark = now)                                                         // the runner's clean restart into the Auto-tune screen
        st = machine.onProcessStart(st, now)
        st = machine.onEngineUp(st, base, world.defaults)
        for (i in 0 until maxIter) {
            if (persist) st = RunStateCodec.decode(RunStateCodec.encode(st))!!
            val (s2, a) = machine.next(st, now); st = s2
            when (a) {
                is Action.Restart -> {
                    restarts++; now += 40_000
                    st = machine.onProcessStart(st, now)                                     // the process the run asked for starts
                    if (world.crashes(a.config)) { now += 30_000; st = machine.onProcessStart(st, now) }   // ... and dies before a sample: the next start finds the mark
                    st = machine.onEngineUp(st, st.bootConfig!!, world.defaults)
                }
                is Action.Measure -> { now += 60_000; st = machine.onSample(st, world.measure(st.running!!, samples++), now) }
                is Action.Ask -> {
                    asks++; askedKeys.add(a.key); now += 10_000
                    val seesFault = when { a.key.startsWith("set:") -> st.confirmIds.any { world.glitch(it) }; a.key.startsWith("sham:") -> false; else -> world.glitch(a.key) }
                    st = machine.onAnswer(st, a.key, !seesFault, now)
                }
                is Action.Pause -> throw AssertionError("unexpected pause: " + a.reason)
                is Action.Finish -> return st
            }
        }
        throw AssertionError("did not finish")
    }

    companion object { const val T0 = 1_700_000_000_000L }
}

class OptimizerSimTest {
    /** ATV5d: 50 tablet minutes at 1.24 min a start (first Focused run) in the Sim's 1.67 min a start. */
    private val TABLET_MIN = 67
    private fun d(s: RunState, id: String) = s.decisions[id]
    private val eight = setOf("clips_free", "gcpar", "stylo2", "dither", "hw1", "wrpaths", "bytecode", "nursery")

    @Test fun aCleanRunFindsTheRealGainsConfirmsThemAndLeavesTheRestAlone() {
        val world = World(effects = mapOf("clips_free" to 0.10, "gcpar" to 0.09, "stylo2" to 0.08, "dither" to -0.12), crashing = setOf("hw1"), compatBreak = setOf("wrpaths"))
        val sim = Sim(world, only = eight)
        val end = sim.run()
        assertEquals(end.note, Status.DONE, end.status)
        for (id in listOf("clips_free", "gcpar", "stylo2")) assertEquals("$id should be kept: ${d(end, id)?.why}", Verdict.ACCEPT, d(end, id)?.verdict)
        assertEquals(d(end, "dither")?.why, Verdict.REJECT, d(end, "dither")?.verdict)
        assertEquals("a feature test that fails rejects it", Verdict.REJECT, d(end, "wrpaths")?.verdict)
        assertEquals("the app died at start: failed, not rejected", Verdict.FAILED, d(end, "hw1")?.verdict)
        for (id in listOf("bytecode", "nursery")) assertTrue("$id has no effect: not kept", d(end, id)?.verdict != Verdict.ACCEPT)
        assertEquals("the set was confirmed on fresh starts", Verdict.ACCEPT, d(end, "confirm")?.verdict)
        assertTrue("several rounds ran: ${end.round}", end.round >= 3)
        assertTrue("a Standard run fits its time: ${end.doneMin}", end.doneMin <= RunMode.STANDARD.budgetMin * 1.15)
        val fin = end.finalConfig!!
        assertEquals("the clip limiter switched off is kept", 0, fin.settings["limit_clips"])
        assertEquals("parallel GC is kept", 1, fin.settings["lab_gcpar"])
        assertEquals("the harmful setting is not in the final configuration", 0, fin.settings["lab_dither"])
        assertTrue("every kept arm has at least three pairs and a 95 % range", listOf("clips_free", "gcpar", "stylo2").all { d(end, it)!!.n >= 3 && !d(end, it)!!.lo.isNaN() })
        assertTrue("every measured pass had an engine start of its own", end.samples.size <= sim.restarts + 1)
    }

    @Test fun anEveryStepKillAndRestoreGivesTheSameRun() {
        val world = World(effects = mapOf("clips_free" to 0.10, "gcpar" to 0.09, "dither" to -0.12), crashing = setOf("wrpaths"))
        val a = Sim(world, only = eight).run(persist = false)
        val b = Sim(world, only = eight).run(persist = true)
        assertEquals(a.decisions.keys, b.decisions.keys)
        for (k in a.decisions.keys) { assertEquals(k, a.decisions[k]!!.verdict, b.decisions[k]!!.verdict); assertEquals(k, a.decisions[k]!!.gain, b.decisions[k]!!.gain, 1e-12) }
        assertEquals(a.finalConfig, b.finalConfig)
        assertEquals(a.slots.map { it.kind.name + it.armId + it.round }, b.slots.map { it.kind.name + it.armId + it.round })
    }

    /** The point of v2 (Muse, P): with no real effect anywhere, a run of every test must (almost) never change a setting. */
    @Test fun noRealEffectsMeansNothingIsChanged() {
        var screenAccepts = 0; var changed = 0
        for (seed in 1..12) {
            val end = Sim(World(noise = 0.05 + 0.002 * seed, seed = seed.toLong()), mode = RunMode.OVERNIGHT, runId = "null$seed").run()
            screenAccepts += end.decisions.filterKeys { Catalog.byId(it) != null }.values.count { it.verdict == Verdict.ACCEPT || it.why.contains("in the screening") }
            if (end.finalConfig != end.base) changed++
            assertTrue("a real overnight run: ${end.armsTested.size} arms, ${end.round} rounds, ${end.doneMin.toInt()} min", end.armsTested.size >= 15 && end.round >= 3 && end.doneMin in 300.0..560.0)
        }
        assertTrue("12 runs of every test with no effect: $screenAccepts screening wins (limit 2)", screenAccepts <= 2)
        assertEquals("no run changed a setting", 0, changed)
    }

    /** A tablet that slows down all evening (heat): the baselines around each start cancel it; no setting looks better or worse because it ran later. */
    @Test fun aDriftingTabletIsNotMistakenForAnEffect() {
        val end = Sim(World(noise = 0.03, drift = 0.004), only = eight).run()
        assertTrue("no arm proven better or worse by drift: " + end.decisions.filter { it.value.verdict == Verdict.ACCEPT || it.value.verdict == Verdict.REJECT }.keys, end.decisions.filterKeys { Catalog.byId(it) != null }.values.none { it.verdict == Verdict.ACCEPT || it.verdict == Verdict.REJECT })
    }

    @Test fun aSmallRealGainIsStillFoundWhenTheTabletIsQuiet() {
        val end = Sim(World(effects = mapOf("stylo2" to 0.05), noise = 0.02), only = setOf("stylo2", "clips_free", "gcpar")).run()
        assertEquals(end.decisions["stylo2"]!!.why, Verdict.ACCEPT, end.decisions["stylo2"]!!.verdict)
        assertEquals("p:layout.css.stylo-threads=2", end.finalConfig!!.enginePart().split(';').first { it.contains("stylo") })
    }

    @Test fun aClearWinStopsEarlyAndANoEffectArmIsToldTheSmallestChangeItCouldSee() {
        val end = Sim(World(effects = mapOf("gcpar" to 0.30), noise = 0.03), only = setOf("gcpar", "bytecode", "nursery")).run()
        assertTrue("a 30 % gain stops early: ${end.stops}", end.stops["gcpar"]?.contains("clearly better") == true)
        assertTrue(d(end, "bytecode")!!.why.contains("smallest change"))
        assertFalse(d(end, "bytecode")!!.mde.isNaN())
    }

    @Test fun theDrawingQuestionIsBlindAskedWhateverTheScoreAndAGlitchFailsIt() {
        val base = Config(emptyMap(), World.BASE_SETTINGS + ("draw_trial" to 1))
        val sim = Sim(World(effects = mapOf("wr_partial" to 0.0, "wr_pbo" to 0.20), glitch = setOf("wr_pbo")), base = base, only = setOf("wr_partial", "wr_pbo", "gcpar"))
        val end = sim.run()
        assertTrue("asked about the arm with no gain too", "wr_partial" in sim.askedKeys)
        assertTrue("a sham question on a baseline start", sim.askedKeys.any { it.startsWith("sham:") })
        assertEquals("a glitch the owner saw fails the experiment", Verdict.FAILED, d(end, "wr_pbo")?.verdict)
        val st = sim.st
        val armSlot = st.slots.indexOfFirst { it.kind == SlotKind.ARM && it.armId == "wr_pbo" }
        assertFalse("the screen does not name a drawing test while it is asked about", sim.machine.publicLabel(st, armSlot).contains(Catalog.byId("wr_pbo")!!.title))
    }

    @Test fun overnightNeverAsksAndNeverKeepsADrawingChange() {
        val base = Config(emptyMap(), World.BASE_SETTINGS + ("draw_trial" to 1))
        val sim = Sim(World(effects = mapOf("wr_pbo" to 0.15, "gcpar" to 0.10), noise = 0.03), mode = RunMode.OVERNIGHT, base = base, only = setOf("wr_pbo", "gcpar"))
        val end = sim.run()
        assertEquals(0, sim.asks)
        assertEquals(Verdict.INCONCLUSIVE, d(end, "wr_pbo")?.verdict)
        assertTrue(d(end, "wr_pbo")!!.why.contains("Standard run"))
        assertEquals(Verdict.ACCEPT, d(end, "gcpar")?.verdict)
    }

    @Test fun aGainThatDoesNotRepeatOnFreshStartsIsNotApplied() {
        // the effect is there for the screening (3 rounds of 3 arms = 15 measured starts and the opening baseline) and gone for the confirmation
        val end = Sim(World(effects = mapOf("gcpar" to 0.10, "clips_free" to 0.10), noise = 0.02, fadeAfter = 16), only = setOf("gcpar", "clips_free", "nursery"), mode = RunMode.STANDARD).run()
        assertEquals(end.base, end.finalConfig)
        assertTrue("the screening winners are not remembered as settled: " + end.decisions, OptReport.settledLines(end).none { it.startsWith("gcpar|ACCEPT") || it.startsWith("scroll0|ACCEPT") })
        assertTrue(end.finalNote.contains("fresh starts"))
    }

    @Test fun twoConflictingVariantsNeverEndUpTogether() {
        // catalog 4 retired the scroll-feel pair (the bench cannot see scroll feel); the style-thread pair is the conflicting pair left
        val end = Sim(World(effects = mapOf("clips_free" to 0.1, "stylo1" to 0.08, "stylo2" to 0.09)), only = setOf("clips_free", "stylo1", "stylo2")).run()
        assertTrue("only one style-thread count is applied", end.accepted.count { it == "stylo1" || it == "stylo2" } <= 1)
    }

    @Test fun extraMemoryBeyondTheLimitRejectsAFastSetting() {
        val end = Sim(World(effects = mapOf("proc2" to 0.2), memDelta = mapOf("proc2" to 200.0)), only = setOf("proc2", "gcpar")).run()
        assertEquals(Verdict.REJECT, d(end, "proc2")?.verdict)
        assertTrue(d(end, "proc2")!!.why.contains("memory"))
    }

    @Test fun twoFailedStartsInARowStopTheRunAndRestoreTheBase() {
        val world = World(crashing = Catalog.all.map { it.id }.toSet())
        val end = Sim(world, only = eight).run()
        assertTrue(end.status == Status.DONE || end.status == Status.ABORTED)
        if (end.status == Status.ABORTED) assertEquals(Config(emptyMap(), World.BASE_SETTINGS), end.bootConfig)
        assertEquals(end.base, end.finalConfig ?: end.base)
    }

    @Test fun aFailedTestStartIsFollowedByABaselineStart() {
        val sim = Sim(World(crashing = setOf("gcpar")), only = setOf("gcpar", "clips_free", "nursery", "bytecode"))
        val end = sim.run()
        assertEquals(Verdict.FAILED, d(end, "gcpar")?.verdict)
        val i = end.slots.indexOfFirst { it.kind == SlotKind.ARM && it.armId == "gcpar" }
        assertEquals(SlotKind.BASE, end.slots[i + 1].kind)
        assertEquals(Status.DONE, end.status)
    }

    @Test fun theTimeBudgetLeavesTheRestForTheNextRun() {
        val end = Sim(World(effects = mapOf("clips_free" to 0.1)), budgetMin = 45).run()
        assertEquals(Status.DONE, end.status)
        assertTrue("some experiments were left for next time", end.decisions.values.count { it.why.startsWith("skipped: out of time") } >= 3)
        assertTrue("the real minutes stayed near the budget: ${end.doneMin}", end.doneMin <= 45 * 1.2)
    }

    @Test fun aStandardRunTestsTheEightMostPromisingAndSaysSoForTheRest() {
        val end = Sim(World()).run()
        assertEquals(8, end.armsTested.size)
        assertTrue(end.decisions.values.any { it.why.contains("most promising") })
    }

    @Test fun anArmTheEngineAlreadyRunsIsSkippedNotMeasured() {
        val end = Sim(World(engineValues = mapOf("layout.css.stylo-threads" to "2")), only = setOf("stylo2", "gcpar")).run()
        assertTrue(d(end, "stylo2")!!.why.contains("already runs"))
        assertFalse(end.slots.any { it.armId == "stylo2" })
    }

    @Test fun aSnapshotMeasuresThreeStartsAndChangesNothing() {
        val sim = Sim(World(), mode = RunMode.SNAPSHOT)
        val end = sim.run()
        assertEquals(Status.DONE, end.status)
        assertEquals(3, end.samples.size); assertTrue(end.slots.all { it.kind == SlotKind.BASE })
        assertEquals(end.base, end.finalConfig); assertEquals(0, sim.asks)
        assertTrue(OptReport.headline(end).contains("snapshot"))
    }

    @Test fun anExperimentSettledEarlierIsNotRepeated() {
        val end = Sim(World(), skip = setOf("clips_free", "hw1")).run()
        assertFalse(end.slots.any { it.armId == "clips_free" || it.armId == "hw1" })
        assertFalse(end.arms.any { it in Catalog.RETIRED })
    }

    @Test fun aClosedAppPausesTheRunAndBootsWithTheOwnersSettings() {
        val m = RunMachine()
        val base = Config(emptyMap(), World.BASE_SETTINGS)
        var s = m.start("r", 1L, RunMode.STANDARD, Priority.BALANCED, base, emptySet(), "162.0", "x").copy(bootMark = 5L)
        s = m.onProcessStart(s, 5L); s = m.onEngineUp(s, base, emptyMap())
        val (s2, a) = m.next(s, 10L); s = s2
        assertTrue(a is Action.Measure)
        s = m.onSample(s, Sample(mapOf(Metrics.SCRIPT to 1.0)), 70_000L)
        val after = m.onProcessStart(s, 80_000L)                      // no restart was asked for: the app was closed
        assertEquals(Status.PAUSED, after.status)
        assertEquals(base, after.bootConfig)
        assertTrue(after.note.contains("closed"))
        assertEquals("the closed time is not counted", 0L, after.activeSince)
        val back = m.onResume(after)
        assertEquals(Status.RUNNING, back.status)
        val (_, a2) = m.next(m.onEngineUp(back, base, emptyMap()), 9_000_000L)
        assertTrue("after a resume the next pass gets a fresh start", a2 is Action.Restart)
    }

    @Test fun theStateTextRoundTripsExactly() {
        val sim = Sim(World(effects = mapOf("clips_free" to 0.1)), only = eight)
        val end = sim.run()
        val text = RunStateCodec.encode(end)
        val back = RunStateCodec.decode(text)
        assertNotNull(back)
        assertEquals(text, RunStateCodec.encode(back!!))
        assertEquals(end.finalConfig, back.finalConfig)
        assertEquals(end.accepted, back.accepted)
        assertTrue(end.events.size > 10)
    }

    @Test fun aRunOfTheOldVersionIsClosedAndBootsTheOwnersSettings() {
        val old = "v|1\nrun|20261201-1\nstarted|5\npriority|BALANCED\nbudget|75\nbase|s:scroll_feel=1\ncursor|3\nstatus|RUNNING\nstep|BASELINE||2|2.6\n"
        val s = RunStateCodec.decode(old)!!
        assertEquals(Status.ABORTED, s.status)
        val plan = RunMachine().bootPlan(s)
        assertEquals("what the settings hold is not known: the owner's go back, once", Config.parse("s:scroll_feel=1"), plan.write)
        assertEquals(Status.ABORTED, plan.state.status)
        assertEquals(null, RunMachine().bootPlan(plan.state).write)
    }

    /** A run paused while a tested setting is on, exactly as the app leaves it (through its disk text). */
    private fun pausedInATest(m: RunMachine, base: Config): RunState {
        var s = m.start("r", 1L, RunMode.STANDARD, Priority.BALANCED, base, emptySet(), "162.0", "x", only = setOf("dither")).copy(bootMark = 5L)
        s = m.onEngineUp(m.onProcessStart(s, 5L), base, emptyMap())
        for (i in 0 until 50) {
            val (s2, a) = m.next(s, 10L + i); s = s2
            when (a) {
                is Action.Restart -> { assertEquals("the state always says what the settings hold", a.config, s.bootConfig); s = m.onEngineUp(m.onProcessStart(s, 20L + i), a.config, emptyMap()); if (a.config != base) return RunStateCodec.decode(RunStateCodec.encode(m.onPause(s, "you left the app", 30L)))!! }
                is Action.Measure -> s = m.onSample(s, Sample(mapOf(Metrics.SCRIPT to 1.0)), 20L + i)
                else -> throw AssertionError("unexpected " + a.javaClass.simpleName)
            }
        }
        throw AssertionError("no tested setting was started")
    }

    /** LDR1 (owner 2026-12-21, live diagnostics): a run paused on 2026-12-12 wrote its old settings over the owner's at EVERY start for nine days. */
    @Test fun ldr1APausedRunGivesTheSettingsBackOnceAndNeverTouchesThemAgain() {
        val m = RunMachine(); val base = Config(emptyMap(), World.BASE_SETTINGS)
        val paused = pausedInATest(m, base)
        assertEquals(Status.PAUSED, paused.status)
        assertTrue("a tested setting is still in the app's settings: the run owns them", paused.holdsSettings && paused.bootConfig != base)
        val first = m.bootPlan(paused, 100L)
        assertEquals("the first start after the pause puts the owner's settings back", base, first.write)
        val kept = RunStateCodec.decode(RunStateCodec.encode(first.state))!!
        assertEquals(Status.PAUSED, kept.status); assertFalse(kept.holdsSettings)
        for (i in 1..30) { val p = m.bootPlan(kept, 100L + i); assertEquals("start $i writes nothing", null, p.write); assertEquals(RunStateCodec.encode(kept), RunStateCodec.encode(p.state)) }
        // the run as it stands on the owner's tablet (paused, its settings already back): not touched even once more
        assertFalse(RunStateCodec.decode("v|2\nrun|r\nstarted|5\nmode|FOCUSED\nbase|s:draw_trial=0;s:lab_fps30=0\nbootConfig|s:draw_trial=0;s:lab_fps30=0\nstatus|PAUSED\n")!!.holdsSettings)
        assertTrue("a run whose settings are not known gives them back", RunStateCodec.decode("v|2\nrun|r\nstarted|5\nbase|s:draw_trial=0\nstatus|PAUSED\n")!!.holdsSettings)
    }

    @Test fun ldr1ContinueAfterTheOwnerChangedSettingsEndsTheRunAndKeepsTheirs() {
        val m = RunMachine(); val base = Config(emptyMap(), World.BASE_SETTINGS)
        val back = m.bootPlan(pausedInATest(m, base), 100L).state
        val same = m.onResume(back, 200L, base)
        assertEquals(Status.RUNNING, same.status); assertTrue("a running run owns the settings", same.holdsSettings)
        assertEquals("a setting only a newer version knows is no change", Status.RUNNING, m.onResume(back, 200L, Config(emptyMap(), World.BASE_SETTINGS + ("page_procs" to 2))).status)
        for (now in listOf(Config(emptyMap(), World.BASE_SETTINGS + ("lab_fps30" to 1)), Config(mapOf("layout.css.stylo-threads" to "2"), World.BASE_SETTINGS))) {
            val end = m.onResume(back, 200L, now)
            assertEquals(Status.ABORTED, end.status); assertFalse("nothing is written over the owner's settings", end.holdsSettings)
            assertTrue(OptReport.headline(end), OptReport.headline(end).contains("your settings changed while it was paused"))
        }
        // paused and continued in the same process: the tested setting is still on, so the settings are the run's and nothing can be compared
        assertEquals(Status.RUNNING, m.onResume(pausedInATest(m, base), 200L, Config(emptyMap(), World.BASE_SETTINGS + ("lab_dither" to 1))).status)
    }

    /** The screen says "nothing is lost": a test cut short by leaving the app is run again after Continue, not written off as failed. */
    @Test fun ldr1ATestCutShortByThePauseIsRunAgainAfterContinue() {
        val m = RunMachine(); val base = Config(emptyMap(), World.BASE_SETTINGS); val paused = pausedInATest(m, base)
        val later = m.onEngineUp(m.onResume(m.bootPlan(paused, 100L).state, 200L, base), base, emptyMap())      // the app was opened again since: the owner's settings run now
        val (s, a) = m.next(later, 201L)
        assertTrue("the tested setting gets a start of its own: $a", a is Action.Restart && a.config != base)
        assertEquals("and no verdict yet", null, s.decisions["dither"])
        // Continue in the same process, a moment after the pause: the tested setting still runs, it is measured without another restart (as before)
        assertTrue(m.next(m.onResume(paused, 200L, paused.bootConfig), 201L).second is Action.Measure)
    }

    @Test fun ldr1ARunStoppedWithATestedSettingOnGivesTheSettingsBack() {
        val m = RunMachine(); val base = Config(emptyMap(), World.BASE_SETTINGS)
        val stopped = m.onAbort(pausedInATest(m, base), "you stopped it", 90L)
        assertTrue(stopped.holdsSettings)
        val plan = m.bootPlan(stopped, 100L)
        assertEquals(base, plan.write); assertFalse(plan.state.holdsSettings)
    }

    @Test fun anUnreadableStateIsNoRun() {
        assertEquals(null, RunStateCodec.decode(""))
        assertEquals(null, RunStateCodec.decode("garbage\nmore garbage"))
    }

    @Test fun theReportAndTheJsonSayWhatHappened() {
        val end = Sim(World(effects = mapOf("clips_free" to 0.1, "gcpar" to 0.08)), only = setOf("clips_free", "gcpar", "nursery")).run()
        val words = OptReport.words(end).joinToString("\n")
        assertTrue(words, words.contains("fresh starts") && words.contains("95 % range") && words.contains("wobble"))
        val json = OptReport.json(end, mapOf("model" to "x"), emptyMap())
        for (k in listOf("\"version\":2", "\"starts\":[", "\"events\":[", "\"nullPairs\":[", "\"engineValues\":{", "\"lo\":")) assertTrue(k, json.contains(k))
        java.io.File("build/autotune-sample-v2.json").writeText(json)          // tools/optimizer_digest.py and tools/autotune_brief.py are tried on this file (never committed: build/)
        val brief = AiBrief.markdown(end, mapOf("model" to "x"), mapOf("Video lab" to "| mode | fps |\n| own | 59 |"))
        java.io.File("build/autotune-sample-v2.md").writeText(brief)
        for (k in listOf("## 1. Result", "## 2. Every tested setting", "## 3. The tablet during the run", "## 4. How the numbers were made", "## 7. Ready prompt", "## Video lab", "`ctx_", "`clips_free`", "`confirm`")) assertTrue(k, brief.contains(k))
        for (id in end.decisions.keys.filter { Catalog.byId(it) != null }) assertTrue("$id is in the brief", brief.contains("`$id`"))
    }

    /** ATV2g: the files go to an AI agent and the private repository: no address, mail address or the benchmark server's key survives in free text; preference names do. */
    @Test fun theReportScrubsAddressesAndTokensButKeepsPreferenceNames() {
        val t = Scrub.text("js timed out at http://127.0.0.1:40931/0a1b2c3d4e5f6a7b8c/js.html?n=3 for someone@example.com; token 0a1b2c3d4e5f6a7b8c; javascript.options.mem.gc_high_frequency_small_heap_growth=120")
        assertFalse(t, t.contains("127.0.0.1") || t.contains("0a1b2c3d4e5f6a7b8c") || t.contains("example.com"))
        assertTrue(t, t.contains("javascript.options.mem.gc_high_frequency_small_heap_growth=120") && t.contains("[address]") && t.contains("[mail]") && t.contains("[token]"))
    }

    /** ATV2d: the daily-browsing numbers are recorded and shown per setting, and NEVER move a decision: a real scored gain with a big loss on the unscored pages is still kept. */
    @Test fun observedPagesAreShownButNeverDecide() {
        val world = World(effects = mapOf("clips_free" to 0.10), observedFx = mapOf("clips_free" to -0.5, "gcpar" to 0.3), withObserved = true)
        val end = Sim(world, only = setOf("clips_free", "gcpar", "stylo2")).run()
        assertEquals(end.note, Status.DONE, end.status)
        assertEquals("a scored gain is kept whatever the unscored pages say: ${d(end, "clips_free")?.why}", Verdict.ACCEPT, d(end, "clips_free")?.verdict)
        assertTrue("an unscored gain alone is never kept", d(end, "gcpar")?.verdict != Verdict.ACCEPT)
        val fx = AiBrief.observedEffects(end)
        val load = fx["clips_free"]?.get(Metrics.FEED_DECODE); assertNotNull(load)
        assertTrue("the loss shows: ${load!!.first}", exp(load.first) - 1 < -0.3 && load.second >= 3)
        val md = AiBrief.markdown(end, mapOf("model" to "x"))
        assertTrue(md.contains("Recorded, not scored (they moved no decision)") && md.contains("| `clips_free` |") && md.contains("`feed_decode_ms`"))
        val json = OptReport.json(end, mapOf("model" to "x"), emptyMap())
        assertTrue(json.contains("\"observed\":[\"fps_css\"") && json.contains("\"ramp_cap\":"))
    }

    /** ATV4b (owner 2026-12-12: "only the things not adequately tested already and which may improve the browser the most"): a Focused run plans only never-measured arms, the 4 best first, and fits its time. */
    @Test fun atv4bAFocusedRunTestsOnlyNeverMeasuredArmsBestFirstAndFitsItsTime() {
        val hw = Config(emptyMap(), World.BASE_SETTINGS + ("draw_trial" to 1))
        val skip = OptReport.focusedSkip(emptyList())
        val sim = Sim(World(), mode = RunMode.FOCUSED, base = hw, skip = skip)
        val end = sim.run()
        assertEquals(Status.DONE, end.status)
        assertTrue("never a measured or retired arm: " + end.armsTested, end.armsTested.none { it in Catalog.MEASURED || it in Catalog.RETIRED })
        assertTrue("at most 4 tests: " + end.armsTested, end.armsTested.size in 1..4)
        val chosen = end.events.first { it.contains("|chosen: ") }.substringAfter("chosen: ").substringBefore(";").split(",")
        val expected = OptReport.focusedPlan(skip + Catalog.RETIRED, true).map { it.id }.filter { d(end, it)?.why?.contains("already runs") != true }.take(4)
        assertEquals("the most promising never-measured arms, in order", expected, chosen)
        assertTrue("the run asks the drawing question (the owner is there)", sim.asks > 0)
        assertTrue("about 45 minutes, never far past its 50: ${end.doneMin}", end.doneMin <= RunMode.FOCUSED.budgetMin * 1.15)
        assertTrue(RunMode.FOCUSED.budgetMin < RunMode.STANDARD.budgetMin)
    }

    /** ATV4b: the tablet remembers what a run MEASURED (pairs and the arm's own changes), never a mere skip, and a Focused run then moves on to the next arms. */
    @Test fun atv4bWhatARunMeasuredIsRememberedAndTheNextFocusedRunMovesOn() {
        val hw = Config(emptyMap(), World.BASE_SETTINGS + ("draw_trial" to 1))
        // a quiet tablet (the arms settle as "cannot reach 2 %"); TABLET_MIN: the Sim's start takes 1.67 min, the tablet's 1.24 (first Focused run: 26 min, 21 starts), so 67 Sim minutes stand for its 50
        val first = Sim(World(noise = 0.006), mode = RunMode.FOCUSED, base = hw, skip = OptReport.focusedSkip(emptyList()), budgetMin = TABLET_MIN).run()
        val lines = OptReport.settledLines(first)
        assertTrue("no line for an arm that was only skipped: $lines", lines.none { l -> val f = l.split('|'); f[1] == "INCONCLUSIVE" && f[4] == "0" })
        val measured = OptReport.measuredIds(lines)
        assertTrue("every line carries pairs, the arm's hash and its upper bound: $lines", lines.all { it.split('|').size == 7 })
        assertTrue("adequately measured arms are remembered: $measured / ${first.armsTested}", measured.isNotEmpty() && measured.all { it in first.armsTested })
        val second = Sim(World(), mode = RunMode.FOCUSED, base = hw, skip = OptReport.focusedSkip(lines), runId = "t2", budgetMin = TABLET_MIN).run()
        assertTrue("the second Focused run tests other arms: ${second.armsTested} after $measured", second.armsTested.none { it in measured })
        // an old four-field line still settles (ACCEPT/REJECT) but is not "measured"; a line whose arm changed since is not "measured" either
        val e = Catalog.byId("jit3")!!
        assertEquals(setOf("jit3"), OptReport.settledIds(listOf("jit3|REJECT|162.0|${Catalog.VERSION}"), "162.0", Catalog.VERSION))
        assertTrue(OptReport.measuredIds(listOf("jit3|REJECT|162.0|${Catalog.VERSION}")).isEmpty())
        val h = Catalog.armHash(e)
        // ATV5d: measured ADEQUATELY = it cannot reach the 2 % keep line, or a rejection with pairs, or 8 pairs; a wide range after 4 pairs is only partly measured (tested again after the new arms)
        assertEquals(setOf("jit3"), OptReport.measuredIds(listOf("jit3|INCONCLUSIVE|162.0|4|4|$h|0.0050")))
        assertEquals(setOf("jit3"), OptReport.measuredIds(listOf("jit3|REJECT|162.0|4|4|$h|0.0100")))
        assertEquals(setOf("jit3"), OptReport.measuredIds(listOf("jit3|INCONCLUSIVE|162.0|4|8|$h")))
        assertTrue(OptReport.measuredIds(listOf("jit3|INCONCLUSIVE|162.0|4|4|$h|0.0490")).isEmpty())
        assertTrue("an alpha157 line (no upper bound) with 4 pairs is partly measured", OptReport.measuredIds(listOf("jit3|INCONCLUSIVE|162.0|4|4|$h")).isEmpty())
        assertEquals(setOf("jit3"), OptReport.partialIds(listOf("jit3|INCONCLUSIVE|162.0|4|4|$h", "stylo1|INCONCLUSIVE|162.0|4|4|${Catalog.armHash(Catalog.byId("stylo1")!!)}|0.0010")))
        assertTrue(OptReport.measuredIds(listOf("jit3|INCONCLUSIVE|162.0|4|4|${h + 1}|0.0050", "jit3|INCONCLUSIVE|162.0|4|2|$h|0.0050")).isEmpty())
    }

    /** ATV5d: a Focused run plans the arms never measured first and the partly measured ones after them, and uses more rounds than its old 4 when the time allows. */
    @Test fun atv5dNeverMeasuredFirstThenThePartlyMeasuredAndTheBudgetIsUsed() {
        val proc = Config(emptyMap(), World.BASE_SETTINGS)          // the processor draws (draw_trial 0), as on the owner's tablet in the first Focused run
        val history = listOf("jit3|INCONCLUSIVE|162.0|4|4|${Catalog.armHash(Catalog.byId("jit3")!!)}", "stylo1|INCONCLUSIVE|162.0|4|4|${Catalog.armHash(Catalog.byId("stylo1")!!)}")
        val skip = OptReport.focusedSkip(history) + Catalog.RETIRED
        val later = OptReport.partialIds(history)
        assertEquals(setOf("jit3", "stylo1"), later)
        val plan = OptReport.focusedPlan(skip, false, later).map { it.id }
        assertEquals("the four never-measured memory arms, then the two partly measured", listOf("memcache32", "noprelaunch", "imgcache", "bfcache4", "jit3", "stylo1"), plan)
        val st = RunMachine().start("f", Sim.T0, RunMode.FOCUSED, Priority.BALANCED, proc, skip, "162.0", "x", later = later)
        assertEquals(plan, st.arms.filter { Catalog.byId(it)?.hardwareOnly != true })
        assertEquals("five graphics-chip arms wait while the processor draws", setOf("wr_optshaders", "shaders_disk", "wr_batched", "wr_pbo", "wr_scissor"), OptReport.waitingForChip(skip).map { it.id }.toSet())
        val end = Sim(World(effects = mapOf("memcache32" to 0.01)), mode = RunMode.FOCUSED, base = proc, skip = skip, budgetMin = TABLET_MIN).run()
        assertTrue("more than the old 4 rounds when the time allows: round ${end.round}", end.round > 4 || end.armsTested.all { end.stops.containsKey(it) })
        assertTrue("within the budget: ${end.doneMin}", end.doneMin <= TABLET_MIN * 1.15)
    }

    /** ATV5g (owner 2026-12-12: "This test used to be very smooth on all settings but now it is laggy"): a run drawn with the processor says so at the top of the brief; one drawn by the graphics chip does not. */
    @Test fun atv5gTheBriefWarnsWhenTheProcessorDrew() {
        val end = Sim(World(), mode = RunMode.SNAPSHOT).run()
        val proc = AiBrief.markdown(end, mapOf("draw_mode" to "processor"))
        assertTrue(proc.contains("WARNING: pages were drawn with the PROCESSOR") && proc.contains("33 against 64"))
        assertFalse(AiBrief.markdown(end, mapOf("draw_mode" to "graphics chip (trial 1)")).contains("drawn with the PROCESSOR"))
    }
}
