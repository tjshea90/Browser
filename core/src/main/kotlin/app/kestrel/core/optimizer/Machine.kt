package app.kestrel.core.optimizer

/** What the app must do next. Everything else (what the benchmark pages measure, how the restart is done) is the Android side's job. */
sealed class Action {
    /** Put the browser into [config]: write its engine preferences and settings, restart the engine process, and come back. Every measured pass has a start of its own (ATV2c: the unit is one start). */
    class Restart(val config: Config, val why: String) : Action()
    /** Run the benchmark suite once and report it with [RunMachine.onSample]. */
    object Measure : Action()
    /** Show the text page and ask the owner whether anything is missing or covered. [key] goes back in [RunMachine.onAnswer]; the screen never says which setting runs (B8: blind). */
    class Ask(val key: String, val text: String) : Action()
    class Pause(val reason: String) : Action()
    class Finish(val status: Status) : Action()
}

object PlanBuilder {
    private fun cost(e: Experiment) = if (e.restart) 3.0 else 1.6

    /** Experiments in the order they pay off: expected gain per minute, biggest first (a Standard run takes the first 8 that are not settled or pointless). */
    fun order(catalog: List<Experiment>): List<Experiment> = catalog.sortedWith(compareByDescending<Experiment> { it.prior / cost(it) }.thenBy { it.id })

    /** The seeded shuffle of one round (Fisher-Yates written out: the order must be the same on every JVM and every Android version, so a resumed run plans the same round). */
    fun shuffled(ids: List<String>, seed: Long, round: Int): List<String> {
        val r = java.util.Random(seed * 31 + round)
        val l = ids.toMutableList()
        for (i in l.size - 1 downTo 1) { val j = r.nextInt(i + 1); val t = l[i]; l[i] = l[j]; l[j] = t }
        return l
    }

    /** One round: a baseline start after every second tested start and at the end (`E1 E2 BASE E3 E4 BASE`); the run's previous slot is always a baseline, so every tested start has one on each side. */
    fun round(order: List<String>, kind: SlotKind, round: Int, perBase: Int, shamAt: Int?): List<Slot> {
        val out = ArrayList<Slot>(); var since = 0; var bases = 0
        fun base() { out.add(Slot(SlotKind.BASE, null, round, sham = shamAt == bases)); bases++ }
        for (id in order) { out.add(Slot(kind, if (kind == SlotKind.ARM) id else null, round)); since++; if (since == perBase) { base(); since = 0 } }
        if (since > 0) base()
        return out
    }

    fun basesIn(n: Int, perBase: Int) = (n + perBase - 1) / perBase
}

/** A planned restart's real cost is counted from the clock since ATV2c (activeSince); kept for the screen's first estimate. */
const val RESTART_MIN = 0.4

/**
 * The whole decision logic of a run as pure functions on [RunState]: no clock of its own, no files, no Android. The app feeds it events (process start, engine up, a sample, an answer) and does what
 * [next] says; because everything it needs is in the state, a run killed at ANY point resumes to the same decisions (core tests kill and restore it at every step).
 * ATV2c design: research/AUTOTUNE_V2_VERIFICATION.md section 4.
 */
class RunMachine(private val catalog: List<Experiment> = Catalog.all) {
    private fun exp(id: String?) = catalog.firstOrNull { it.id == id }

    /** [later] = ATV5d: arms an earlier run measured only partly: planned after every arm never measured (a Focused run), each group in the usual order. */
    fun start(runId: String, now: Long, mode: RunMode, priority: Priority, base: Config, skip: Set<String>, engineVersion: String, appVersion: String, only: Set<String> = emptySet(), budgetMin: Int = mode.budgetMin, later: Set<String> = emptySet()): RunState {
        val arms = if (mode == RunMode.SNAPSHOT) emptyList() else PlanBuilder.order(catalog.filter { it.id !in skip && it.id !in Catalog.RETIRED && (only.isEmpty() || it.id in only) }).map { it.id }.sortedBy { it in later }
        val s = RunState(runId, now, mode, priority, budgetMin, now xor runId.hashCode().toLong(), base, arms, bootConfig = base, engineVersion = engineVersion, appVersion = appVersion)
        return ev(s, now, "start mode=${mode.name} priority=${priority.name} budget=${budgetMin}min arms=${arms.size} skipped=${skip.size}")
    }

    private fun ev(s: RunState, now: Long, text: String): RunState {
        val at = if (now > 0 && s.startedAt > 0) ((now - s.startedAt) / 1000).toString() else "-"
        return s.copy(events = (s.events + "$at|$text").takeLast(600))
    }

    // ---------------------------------------------------------------------------------------------------------------- events

    /**
     * A NEW app process started (the guard calls this before the engine exists); the answer's [RunState.bootConfig] is what the engine must start with.
     *  - a start the run asked for (the mark is set) is normal the first time;
     *  - a second process start while the mark is still set means the previous one never produced a sample: that start FAILED (a tested setting is marked failed; after it a baseline start is put in
     *    to prove the tablet is fine again) and this start uses the owner's own settings; two such failures in a row stop the run;
     *  - a start with NO restart asked for means the app was closed or died in the middle of a run: the run PAUSES and the browser starts with the person's own settings (never a test setting);
     *  - a paused or stopped run always boots with the owner's own settings; a finished one leaves the settings as the run applied them.
     */
    fun onProcessStart(s: RunState, now: Long = 0L): RunState {
        if (s.status == Status.DONE) return s
        if (s.status != Status.RUNNING) return s.copy(bootConfig = s.base, running = null, activeSince = 0L)
        if (s.bootMark == 0L) return ev(s.copy(status = Status.PAUSED, note = "the app was closed in the middle of the run", bootConfig = s.base, running = null, activeSince = 0L), now, "pause: the app was closed")
        if (s.bootStarts == 0) return s.copy(bootStarts = 1, running = null)
        val f = s.failures + 1
        var t = s.copy(failedStarts = s.failedStarts + 1)
        val slot = t.slots.getOrNull(t.cursor)
        if (slot != null) t = when (slot.kind) {
            SlotKind.BASE -> ev(t.copy(note = "a start with your own settings did not finish"), now, "a baseline start did not finish: it is tried again")
            SlotKind.ARM -> insertBase(final(t, slot.armId!!, Decision(Verdict.FAILED, 0.0, Judge.MEW, 0.0, "the app died or hung while starting with this setting"), now).copy(cursor = t.cursor + 1))
            SlotKind.SET -> t.copy(decisions = t.decisions + (confirmKey(t) to Decision(Verdict.FAILED, 0.0, Judge.MEW, 0.0, "the app died or hung while starting with these settings")), cursor = t.cursor + 1).let { ev(it, now, "the confirmation start died") }
        }
        t = t.copy(bootConfig = s.base, running = null, bootMark = 0L, bootStarts = 0, failures = f)
        return if (f >= 2) ev(t.copy(status = Status.ABORTED, note = "two starts in a row failed: the tablet is not stable enough to test, nothing was changed"), now, "abort: two failed starts in a row") else t
    }

    /**
     * LDR1: what the start guard does with a run when a process starts: the state to keep and the configuration to write into the app's settings; [write] null = touch nothing. A paused or stopped run gives the
     * person's settings back once, at the first start after the pause; from then on they are the person's again, and what they change is not undone by the next start.
     */
    class BootPlan(val state: RunState, val write: Config?)
    fun bootPlan(s: RunState, now: Long = 0L): BootPlan {
        if (!s.holdsSettings) return BootPlan(s, null)
        val after = onProcessStart(s, now)
        return BootPlan(after, after.bootConfig ?: after.base)
    }

    /** After a failed tested start the next start is a baseline: it shows whether the tablet itself is fine (two failures in a row stop the run). */
    private fun insertBase(s: RunState): RunState {
        if (s.slots.getOrNull(s.cursor)?.kind == SlotKind.BASE) return s
        val r = s.slots.getOrNull(s.cursor - 1)?.round ?: s.round
        return s.copy(slots = s.slots.take(s.cursor) + Slot(SlotKind.BASE, null, r) + s.slots.drop(s.cursor))
    }

    /** The engine is up with [actual] (the app read its settings back) and [values] are what the RUNNING engine reports for the names the catalog can change (B2): the first reading of the run wins (taken with the owner's own settings). */
    fun onEngineUp(s: RunState, actual: Config, values: Map<String, String>): RunState = s.copy(running = actual, defaults = values + s.defaults)

    fun onSample(s: RunState, sample: Sample, now: Long): RunState {
        if (s.cursor >= s.slots.size || s.samples.containsKey(s.cursor)) return s
        val at = if (s.startedAt > 0 && now > 0) (now - s.startedAt) / 1000.0 else s.cursor.toDouble()
        val x = Sample(sample.values + ("at_s" to at), sample.ok, sample.note)
        val add = if (s.activeSince > 0 && now > s.activeSince) (now - s.activeSince) / 60_000.0 else 0.0
        return s.copy(samples = s.samples + (s.cursor to x), bootMark = 0L, bootStarts = 0, failures = if (sample.ok) 0 else s.failures, doneMin = s.doneMin + add, activeSince = if (now > 0) now else s.activeSince)
    }

    fun onAnswer(s: RunState, key: String, ok: Boolean, now: Long = 0L): RunState {
        var t = ev(s.copy(answers = s.answers + (key to ok)), now, "answer $key=${if (ok) "looks right" else "something wrong"}")
        if (!ok && exp(key) != null) t = final(t, key, Decision(Verdict.FAILED, 0.0, Judge.MEW, 0.0, "you saw something wrong on the screen"), now)
        return t
    }

    /** The engine did not run with the wanted preferences (read back after the start): the setting could not be tested. */
    fun onMismatch(s: RunState, why: String, now: Long = 0L): RunState {
        val slot = s.slots.getOrNull(s.cursor) ?: return s.copy(note = why)
        return when (slot.kind) {
            SlotKind.ARM -> final(s, slot.armId!!, Decision(Verdict.FAILED, 0.0, Judge.MEW, 0.0, why), now).copy(cursor = s.cursor + 1, running = null)
            SlotKind.SET -> ev(s.copy(decisions = s.decisions + (confirmKey(s) to Decision(Verdict.FAILED, 0.0, Judge.MEW, 0.0, why)), cursor = s.cursor + 1, running = null), now, "confirmation: $why")
            SlotKind.BASE -> ev(s.copy(note = why), now, "baseline: $why")
        }
    }

    fun onPause(s: RunState, reason: String, now: Long = 0L): RunState = if (s.status == Status.RUNNING) ev(s.copy(status = Status.PAUSED, note = reason, activeSince = 0L), now, "pause: $reason") else s
    /**
     * Continue a paused run. LDR1: [current] = the person's settings right now. Once they were put back after the pause ([RunState.holdsSettings] is false) the person may have changed them; the run's
     * measurements then belong to other settings, and going on would put the old ones back: the run ends and the person's settings stay.
     * A run whose process ended while it waited (running is unknown) goes on with a start of its own: the mark of the start it was paused in made the machine read "the settings did not hold" and write the setting off as failed.
     */
    fun onResume(s: RunState, now: Long = 0L, current: Config? = null): RunState = when {
        s.status != Status.PAUSED -> s
        current != null && !s.holdsSettings && !s.base.stillIn(current) -> onAbort(s, SETTINGS_CHANGED, now)
        else -> ev(s.copy(status = Status.RUNNING, note = "", activeSince = 0L, bootMark = if (s.running == null) 0L else s.bootMark, bootStarts = if (s.running == null) 0 else s.bootStarts), now, "resume")
    }
    fun onAbort(s: RunState, reason: String, now: Long = 0L): RunState = if (s.status == Status.RUNNING || s.status == Status.PAUSED) ev(s.copy(status = Status.ABORTED, note = reason), now, "abort: $reason") else s

    // ---------------------------------------------------------------------------------------------------------------- what is next

    /** What the app should do now (and the state, with rounds planned and verdicts reached along the way). Safe to call again after any interruption. */
    fun next(s0: RunState, now: Long): kotlin.Pair<RunState, Action> {
        var s = s0
        if (s.status == Status.RUNNING && s.activeSince == 0L && now > 0) s = s.copy(activeSince = now)
        for (guard in 0 until 2000) {
            when (s.status) { Status.ABORTED -> return s to Action.Finish(Status.ABORTED); Status.DONE -> return s to Action.Finish(Status.DONE); Status.PAUSED -> return s to Action.Pause(s.note); else -> {} }
            if (s.cursor >= s.slots.size) { s = planMore(s, now); continue }
            val slot = s.slots[s.cursor]
            if (slot.kind == SlotKind.ARM && slot.armId !in s.active) { s = s.copy(cursor = s.cursor + 1); continue }          // ended by a guard earlier in this round
            if (slot.kind == SlotKind.SET && s.decisions[confirmKey(s)]?.verdict == Verdict.FAILED) { s = s.copy(cursor = s.cursor + 1); continue }
            val want = configFor(s, slot)
            if (want == null) {
                s = if (slot.kind == SlotKind.ARM) final(s, slot.armId!!, Decision(Verdict.FAILED, 0.0, Judge.MEW, 0.0, "the engine's own value of that setting could not be read"), now).copy(cursor = s.cursor + 1)
                    else s.copy(decisions = s.decisions + (confirmKey(s) to Decision(Verdict.FAILED, 0.0, Judge.MEW, 0.0, "the engine's own value of a setting could not be read")), cursor = s.cursor + 1)
                continue
            }
            val sample = s.samples[s.cursor]
            if (sample == null) {
                val running = s.running
                if (s.bootMark != 0L && s.bootStarts >= 1 && running != null && running != want) { s = onMismatch(s, "the settings did not hold after the restart", now); if (slot.kind == SlotKind.BASE) s = s.copy(status = Status.ABORTED, note = "your own settings did not hold after a restart: nothing was changed"); continue }
                // ATV2c: a measured pass needs a start of its own (bootMark: this process came from the restart asked for this slot)
                if (s.bootMark == 0L || running == null || running != want)
                    return s.copy(bootConfig = want, running = null, bootMark = now.coerceAtLeast(1L), bootStarts = 0) to Action.Restart(want, "the next start runs " + publicLabel(s, s.cursor))
                return s to Action.Measure
            }
            val q = question(s, s.cursor)
            if (q != null && q !in s.answers) return s to Action.Ask(q, GLITCH_TEXT)
            s = afterSlot(s, now)
        }
        return s.copy(status = Status.ABORTED, note = "internal loop guard") to Action.Finish(Status.ABORTED)
    }

    // ---------------------------------------------------------------------------------------------------------------- pieces

    private fun confirmKey(s: RunState) = if (s.phase == Phase.CONFIRM_SINGLE) "confirm_single" else "confirm"
    private fun confirmRound(s: RunState) = if (s.phase == Phase.CONFIRM_SINGLE) CONFIRM_SINGLE_ROUND else CONFIRM_ROUND

    /** What the screen may say about a start: drawing tests and baselines are not named (the owner's answer to the drawing question stays blind). */
    fun publicLabel(s: RunState, i: Int): String {
        val slot = s.slots.getOrNull(i) ?: return "the end of the run"
        return when (slot.kind) {
            SlotKind.SET -> "the kept changes together (a fresh check)"
            SlotKind.BASE -> if (s.mode.canAsk && s.phase == Phase.SCREEN && slot.round == 1) "a drawing test or your own settings (not named, so your answer stays fair)" else "your own settings (the reference)"
            SlotKind.ARM -> exp(slot.armId)?.let { e -> if (e.askGlitch && s.mode.canAsk && slot.round == 1) "a drawing test or your own settings (not named, so your answer stays fair)" else e.title } ?: "?"
        }
    }

    /** The question to ask after the start at [i], if any: the FIRST start of a drawing test (whatever it scored), the sham baseline of a round, the first start of a confirmation that holds a drawing test. */
    private fun question(s: RunState, i: Int): String? {
        if (!s.mode.canAsk) return null
        val slot = s.slots[i]
        if (s.samples[i]?.ok != true) return null
        return when (slot.kind) {
            SlotKind.ARM -> exp(slot.armId)?.takeIf { e -> e.askGlitch && s.slots.indices.first { s.slots[it].kind == SlotKind.ARM && s.slots[it].armId == e.id && s.samples[it]?.ok == true } == i }?.id
            SlotKind.BASE -> if (slot.sham) "sham:$i" else null
            SlotKind.SET -> if (s.confirmIds.any { exp(it)?.askGlitch == true } && s.slots.indices.first { s.slots[it].kind == SlotKind.SET && s.slots[it].round == slot.round } == i) "set:${slot.round}" else null
        }
    }

    private fun afterSlot(s: RunState, now: Long): RunState {
        val slot = s.slots[s.cursor]
        val x = s.samples[s.cursor]!!
        var t = s
        if (!x.ok) when (slot.kind) {
            SlotKind.ARM -> t = final(t, slot.armId!!, Decision(Verdict.FAILED, 0.0, Judge.MEW, 0.0, "a benchmark page failed: " + x.note.ifEmpty { "no reason given" }), now)
            SlotKind.SET -> t = t.copy(decisions = t.decisions + (confirmKey(t) to Decision(Verdict.FAILED, 0.0, Judge.MEW, 0.0, "a benchmark page failed: " + x.note.ifEmpty { "no reason given" })))
            SlotKind.BASE -> t = ev(t, now, "a baseline start had a failed page: it is left out")
        }
        return t.copy(cursor = t.cursor + 1, running = null)
    }

    /** A verdict that ends an arm for this run (a guard, a failure, the owner's answer): it leaves the rounds at once. */
    private fun final(s: RunState, id: String, d: Decision, now: Long): RunState =
        ev(s.copy(decisions = s.decisions + (id to d), active = s.active - id), now, "end $id ${d.verdict.name}: ${d.why}")

    private fun skipped(why: String) = Decision(Verdict.INCONCLUSIVE, 0.0, Judge.MEW, 0.0, "skipped: $why")

    private fun skipReason(s: RunState, e: Experiment): String? {
        val hardwareNow = (s.base.settings["draw_trial"] ?: 0) > 0
        if (e.needsSoftware && hardwareNow) return "it is for processor drawing and hardware drawing is on"
        if (e.hardwareOnly && !hardwareNow) return "it is for hardware drawing, which is off"
        // B2 (Muse): compared with what the engine REALLY runs (read back at this run's first start), not only with the run's own settings: an arm that changes nothing is noise that could be "kept"
        if (e.changes.all { c -> when (c) { is Change.Setting -> s.base.settings[c.prefKey] == c.value; is Change.Pref -> (s.base.engine[c.name] ?: s.defaults[c.name]) == c.value; is Change.Flip -> false } })
            return "the engine already runs it this way"
        return null
    }

    private fun configFor(s: RunState, slot: Slot): Config? = when (slot.kind) {
        SlotKind.BASE -> s.base
        SlotKind.ARM -> s.base.with(exp(slot.armId)!!.changes, s.defaults)
        SlotKind.SET -> s.base.with(s.confirmIds.mapNotNull { exp(it) }.flatMap { it.changes }, s.defaults)
    }

    /** The cursor reached the end of the planned starts: plan the next round, end the screening, or judge the confirmation. */
    private fun planMore(s: RunState, now: Long): RunState {
        if (s.slots.isEmpty()) return ev(s.copy(slots = listOf(Slot(SlotKind.BASE, null, 0))), now, "plan: the opening baseline start")
        return when (s.phase) {
            Phase.SCREEN -> {
                if (s.mode == RunMode.SNAPSHOT) {
                    if (s.slots.size < 3) return s.copy(slots = s.slots + Slot(SlotKind.BASE, null, 0))
                    return done(s.copy(finalConfig = s.base, finalNote = "a snapshot: your settings were measured three times and nothing was changed"), now)
                }
                var t = if (s.round == 0) chooseArms(s, now) else roundEnd(s, now)
                if (t.active.isNotEmpty() && t.round < t.mode.maxRounds) {
                    val r = t.round + 1
                    val order = PlanBuilder.shuffled(t.active, t.seed, r)
                    val bases = PlanBuilder.basesIn(order.size, 2)
                    val asks = t.mode.canAsk && order.any { id -> exp(id)?.askGlitch == true && t.slots.none { it.kind == SlotKind.ARM && it.armId == id } }
                    val sham = if (asks) java.util.Random(t.seed * 31 + r + 7).nextInt(bases) else null
                    val plan = PlanBuilder.round(order, SlotKind.ARM, r, 2, sham)
                    if (t.doneMin + plan.size * t.minPerStart + 7 * t.minPerStart <= t.budgetMin)
                        return ev(t.copy(slots = t.slots + plan, round = r), now, "plan: round $r of ${t.mode.maxRounds}, ${order.size} tests: ${order.joinToString(",")}" + (if (sham != null) ", a sham question after baseline ${sham + 1}" else ""))
                    t = ev(t, now, "plan: no time for round $r")
                }
                screenEnd(t, now)
            }
            Phase.CONFIRM, Phase.CONFIRM_SINGLE -> confirmEnd(s, now)
            Phase.END -> done(s, now)
        }
    }

    /** After the opening baseline (the engine's values are known now): which arms this run tests. Pointless ones are skipped (B2), a Standard run takes the 8 most promising, and only as many as three rounds and a confirmation fit into the time. */
    private fun chooseArms(s: RunState, now: Long): RunState {
        var dec = s.decisions
        val eligible = ArrayList<String>()
        for (id in s.arms) {
            val e = exp(id) ?: continue
            val r = skipReason(s, e)
            if (r != null) dec = dec + (id to skipped(r)) else eligible.add(id)
        }
        val chosen = eligible.take(s.mode.maxArms).toMutableList()
        for (id in eligible.drop(s.mode.maxArms)) dec = dec + (id to skipped("not among this run's ${s.mode.maxArms} most promising tests: the next run or an Overnight run tests it"))
        val rounds = minOf(3, s.mode.maxRounds).coerceAtLeast(1)
        fun cost(k: Int) = (rounds * (k + PlanBuilder.basesIn(k, 2)) + 7) * s.minPerStart
        while (chosen.isNotEmpty() && s.doneMin + cost(chosen.size) > s.budgetMin) { val out = chosen.removeAt(chosen.size - 1); dec = dec + (out to skipped("out of time: it waits for the next run")) }
        return ev(s.copy(decisions = dec, active = chosen), now, "chosen: ${chosen.joinToString(",").ifEmpty { "none" }}; skipped ${s.arms.size - chosen.size}")
    }

    /** The end of a screening round: guards, then the stopping rules for every arm with at least three pairs (clear win, clear loss, cannot reach the smallest worthwhile gain). */
    private fun roundEnd(s: RunState, now: Long): RunState {
        var t = s
        val nullSd = Judge.nullSd(s)
        for (id in s.active) {
            val e = exp(id) ?: continue
            val pairs = Judge.pairsFor(t, id)
            val g = Judge.guard(t, armSamples(t, id), pairs, e.memLimitMb.toDouble())
            if (g != null) { t = final(t, id, g, now); continue }
            val est = Judge.estimate(pairs.map { it.d }, nullSd) ?: continue
            if (est.n < Judge.MIN_PAIRS_ACCEPT) continue
            val why = when {
                est.p < Judge.EARLY_P && est.gain >= Judge.MEW -> "clearly better after ${est.n} starts"
                est.hi99 < 0 -> "clearly worse after ${est.n} starts"
                t.round * 2 >= t.mode.maxRounds && est.hi < Judge.MEW_LOG -> "cannot reach a ${(Judge.MEW * 100).toInt()} % gain (best case ${Judge.pct(est.hiPct)} after ${est.n} starts)"
                else -> null
            }
            if (why != null) t = ev(t.copy(active = t.active - id, stops = t.stops + (id to why)), now, "stop $id: $why")
        }
        return t
    }

    private fun armSamples(s: RunState, id: String) = s.slots.indices.filter { s.slots[it].kind == SlotKind.ARM && s.slots[it].armId == id }.mapNotNull { s.samples[it] }

    /** The screening is over: one verdict per tested arm, Holm across all of them, the conflict-free winners go to a confirmation on fresh starts. */
    private fun screenEnd(s: RunState, now: Long): RunState {
        var dec = s.decisions
        val nullSd = Judge.nullSd(s)
        val ests = LinkedHashMap<String, Estimate>()
        for (id in s.armsTested) {
            if (dec[id]?.verdict == Verdict.FAILED || dec[id]?.verdict == Verdict.REJECT) continue
            val e = exp(id) ?: continue
            val pairs = Judge.pairsFor(s, id)
            val g = Judge.guard(s, armSamples(s, id), pairs, e.memLimitMb.toDouble())
            if (g != null) { dec = dec + (id to g); continue }
            val est = Judge.estimate(pairs.map { it.d }, nullSd)
            if (est == null) { dec = dec + (id to Decision(Verdict.FAILED, 0.0, Judge.MEW, 0.0, "no start with it could be compared")); continue }
            ests[id] = est
        }
        val holm = StatsV2.holm(ests.filterValues { it.n >= 2 }.mapValues { it.value.p }, Judge.ALPHA)
        for ((id, est) in ests) {
            val e = exp(id)!!
            val range = "95 % range ${Judge.signed(est.loPct)} to ${Judge.signed(est.hiPct)}, ${est.n} starts"
            val d = when {
                est.n < 2 -> Decision(Verdict.INCONCLUSIVE, est.gain, Judge.MEW, est.sEff, "only ${est.n} start could be compared: not proven, left as it was", est.n, est.loPct, est.hiPct, est.p, est.mdePct)
                id in holm && est.gain >= Judge.MEW && est.n >= Judge.MIN_PAIRS_ACCEPT && e.askGlitch && !s.mode.canAsk ->
                    Decision(Verdict.INCONCLUSIVE, est.gain, Judge.MEW, est.sEff, "better by ${Judge.pct(est.gain)} ($range), but it changes how pages are drawn and nobody could be asked whether the page looks right overnight: test it in a Standard run", est.n, est.loPct, est.hiPct, est.p, est.mdePct)
                id in holm && est.gain >= Judge.MEW && est.n >= Judge.MIN_PAIRS_ACCEPT && e.askGlitch && s.answers[id] != true ->
                    Decision(Verdict.INCONCLUSIVE, est.gain, Judge.MEW, est.sEff, "better by ${Judge.pct(est.gain)} ($range), but your answer about the drawing is missing: not kept", est.n, est.loPct, est.hiPct, est.p, est.mdePct)
                id in holm && est.gain >= Judge.MEW && est.n >= Judge.MIN_PAIRS_ACCEPT ->
                    Decision(Verdict.ACCEPT, est.gain, Judge.MEW, est.sEff, "better by ${Judge.pct(est.gain)} ($range; proven after the correction for ${ests.size} tests)", est.n, est.loPct, est.hiPct, est.p, est.mdePct)
                est.hi < 0 -> Decision(Verdict.REJECT, est.gain, Judge.MEW, est.sEff, "worse by ${Judge.pct(-est.gain)} ($range)", est.n, est.loPct, est.hiPct, est.p, est.mdePct)
                else -> Decision(Verdict.INCONCLUSIVE, est.gain, Judge.MEW, est.sEff, "${if (est.gain >= 0) "better" else "worse"} by ${Judge.pct(kotlin.math.abs(est.gain))} ($range): not proven, left as it was; the smallest change these starts could show is about ${Judge.pct(est.mdePct)}", est.n, est.loPct, est.hiPct, est.p, est.mdePct)
            }
            dec = dec + (id to d)
        }
        // the winners, best first, never two that change the same thing, never processor-only drawing next to hardware drawing
        val ranked = dec.entries.filter { it.value.verdict == Verdict.ACCEPT }.sortedWith(compareByDescending<Map.Entry<String, Decision>> { it.value.gain }.thenBy { it.key }).mapNotNull { exp(it.key) }
        val claimed = HashSet<String>(); val chosen = ArrayList<String>()
        val hardware = ranked.any { it.id == "hw1" || it.id == "hw2" }
        for (e in ranked) {
            if (e.needsSoftware && hardware) continue
            if (e.changes.any { it.key in claimed }) continue
            chosen.add(e.id); e.changes.forEach { claimed.add(it.key) }
        }
        var t = ev(s.copy(decisions = dec, accepted = chosen, active = emptyList()), now, "screening done: proven ${chosen.joinToString(",").ifEmpty { "none" }}")
        if (chosen.isEmpty()) return done(t.copy(finalConfig = t.base, finalNote = "nothing was proven better: your settings stay as they are"), now)
        if (t.doneMin + 7 * t.minPerStart > t.budgetMin * 1.15) return done(unconfirm(t, chosen, "proven in the screening, but no time was left to check it on fresh starts").copy(finalConfig = t.base,
            finalNote = "${chosen.size} change${if (chosen.size == 1) "" else "s"} looked better but there was no time left to check ${if (chosen.size == 1) "it" else "them"} on fresh starts: nothing was changed; the next run checks ${if (chosen.size == 1) "it" else "them"} first"), now)
        t = startConfirm(t, Phase.CONFIRM, chosen, now)
        return t
    }

    private fun startConfirm(s: RunState, phase: Phase, ids: List<String>, now: Long): RunState {
        val r = if (phase == Phase.CONFIRM) CONFIRM_ROUND else CONFIRM_SINGLE_ROUND
        val sham = if (s.mode.canAsk && ids.any { exp(it)?.askGlitch == true }) java.util.Random(s.seed * 31 + r + 7).nextInt(3) else null
        val plan = PlanBuilder.round(listOf("set", "set", "set"), SlotKind.SET, r, 1, sham)
        return ev(s.copy(phase = phase, confirmIds = ids, slots = s.slots + plan), now, "confirm on fresh starts: ${ids.joinToString(",")}")
    }

    /** Arms proven in the screening that the confirmation did not keep: their verdict goes back to "not proven" (the history must not remember them as settled). */
    private fun unconfirm(s: RunState, ids: List<String>, why: String): RunState =
        s.copy(decisions = s.decisions + ids.mapNotNull { id -> s.decisions[id]?.let { d -> id to Decision(Verdict.INCONCLUSIVE, d.gain, d.threshold, d.noise, "${d.why.substringBefore(" (")} in the screening, $why", d.n, d.lo, d.hi, d.p, d.mde) } })

    /** The confirmation round is measured: keep the set only if it is better again on these FRESH starts (the screening number is not used: winner's curse). */
    private fun confirmEnd(s: RunState, now: Long): RunState {
        val key = confirmKey(s)
        val round = confirmRound(s)
        val pairs = Judge.pairsForSet(s, round)
        val cand = s.slots.indices.filter { s.slots[it].kind == SlotKind.SET && s.slots[it].round == round }.mapNotNull { s.samples[it] }
        val memLimit = s.confirmIds.sumOf { exp(it)?.memLimitMb ?: 60 }.coerceAtMost(200).toDouble()
        val est = Judge.estimate(pairs.map { it.d }, Judge.nullSd(s))
        val d: Decision = s.decisions[key]?.takeIf { it.verdict == Verdict.FAILED }
            ?: s.answers["set:$round"]?.takeIf { !it }?.let { Decision(Verdict.FAILED, 0.0, Judge.MEW, 0.0, "you saw something wrong on the screen with these settings") }
            ?: Judge.guard(s, cand, pairs, memLimit)
            ?: when {
                est == null || est.n < 2 -> Decision(Verdict.INCONCLUSIVE, est?.gain ?: 0.0, Judge.MEW, est?.sEff ?: 0.0, "too few fresh starts could be compared", est?.n ?: 0)
                est.mean > 0 && est.p < Judge.CONFIRM_P -> Decision(Verdict.ACCEPT, est.gain, Judge.MEW, est.sEff, "better by ${Judge.pct(est.gain)} again on ${est.n} fresh starts (95 % range ${Judge.signed(est.loPct)} to ${Judge.signed(est.hiPct)})", est.n, est.loPct, est.hiPct, est.p, est.mdePct)
                else -> Decision(Verdict.INCONCLUSIVE, est.gain, Judge.MEW, est.sEff, "on ${est.n} fresh starts it was ${if (est.gain >= 0) "better" else "worse"} by only ${Judge.pct(kotlin.math.abs(est.gain))} (95 % range ${Judge.signed(est.loPct)} to ${Judge.signed(est.hiPct)}): the screening gain did not repeat", est.n, est.loPct, est.hiPct, est.p, est.mdePct)
            }
        var t = ev(s.copy(decisions = s.decisions + (key to d)), now, "$key ${d.verdict.name}: ${d.why}")
        val ids = s.confirmIds
        if (d.verdict == Verdict.ACCEPT) {
            val cfg = t.base.with(ids.mapNotNull { exp(it) }.flatMap { it.changes }, t.defaults)
            if (cfg != null) {
                val others = t.accepted - ids.toSet()
                if (others.isNotEmpty()) t = unconfirm(t, others, "not kept: together with the others it did not repeat")
                val what = if (ids.size == 1) "'${exp(ids[0])?.title ?: ids[0]}'" else "all ${ids.size} proven changes together"
                return done(t.copy(accepted = ids, finalConfig = cfg, finalNote = "$what: ${d.why}"), now)
            }
        }
        if (s.phase == Phase.CONFIRM && ids.size > 1 && t.doneMin + 7 * t.minPerStart <= t.budgetMin * 1.15)
            return startConfirm(t, Phase.CONFIRM_SINGLE, listOf(ids[0]), now)
        t = unconfirm(t, t.accepted, "the gain did not repeat on fresh starts")
        return done(t.copy(accepted = emptyList(), finalConfig = t.base, finalNote = "what looked better did not hold up on fresh starts (${d.why}): nothing was changed"), now)
    }

    private fun done(s: RunState, now: Long): RunState = ev(s.copy(status = Status.DONE, phase = Phase.END, note = "", finalConfig = s.finalConfig ?: s.base), now, "done: ${s.finalNote}")

    companion object {
        /** LDR1: the reason on the report screen when Continue finds other settings than the run was measured with. */
        const val SETTINGS_CHANGED = "your settings changed while it was paused, so its measurements no longer fit them (start a new run)"
        const val GLITCH_TEXT = "Look at the screen. Is any text cut off, missing or covered by a block, or does anything look wrong?"
    }
}
