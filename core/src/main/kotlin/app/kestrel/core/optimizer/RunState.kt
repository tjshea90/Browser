package app.kestrel.core.optimizer

/** ATV2c: one engine start of the plan: the owner's own settings ([BASE]), one tested setting ([ARM]) or the set being confirmed ([SET]). */
enum class SlotKind { BASE, ARM, SET }
enum class Status { RUNNING, PAUSED, DONE, ABORTED }
/** SCREEN = rounds over the arms; CONFIRM = the winning set on fresh starts; CONFIRM_SINGLE = the best single arm when the set did not repeat. */
enum class Phase { SCREEN, CONFIRM, CONFIRM_SINGLE, END }

/**
 * ATV2c (owner 2026-12-12; B7 in research/AUTOTUNE_V2_VERIFICATION.md): how much a run does.
 * @param maxRounds screening rounds at most; @param budgetMin real active minutes; @param maxArms tests in one run; @param canAsk the owner is there to answer the drawing question
 */
enum class RunMode(val label: String, val maxRounds: Int, val budgetMin: Int, val maxArms: Int, val canAsk: Boolean) {
    SNAPSHOT("Snapshot: measure your settings as they are and change nothing (about 5 minutes)", 0, 10, 0, false),
    // ATV4b (owner 2026-12-12: "I don't want to do the 2 hour test again which is the same things ... only the things not adequately tested already and which may improve the browser the most";
    // research/AUTOTUNE_V4_FOCUS.md section 3): only arms never measured on this tablet (Catalog.MEASURED + the tablet's own history), the 4 best first; baseline 1 + 4 rounds x (4 + 2) + 7 confirmation
    // starts = 32 starts, about 41 minutes at the 1.27 min a start of catalog 4 (daily pages on every start); an arm that cannot reach 2 % stops after round 2, so a run without a winner ends sooner
    // ATV5d: up to 8 rounds within the same 50 minutes (the first Focused run stopped at its 4 rounds after 26 of 50 minutes with 95 % ranges of +-5 %: more pairs = a smaller provable change)
    FOCUSED("Focused: only settings not measured well on this tablet yet, the 4 most promising (about 45 minutes, a few questions)", 8, 50, 4, true),
    // ATV3f: 8 rounds, still capped by the 130 minutes (the first Standard run stopped at its 4 rounds after 46 of 130 minutes with every 95 % range wider than the 2 % keep line)
    STANDARD("Standard: the 8 most promising tests (about 2 hours, a few questions)", 8, 130, 8, true),
    // ATV3f: 12 rounds (was 8): catalog 4 retired five arms, so 8 rounds ended near 4.5 of the 8 hours; more pairs per arm = a smaller provable change, the 480 minutes still cap it
    OVERNIGHT("Overnight: every test, plugged in, no questions (6 to 8 hours)", 12, 480, 999, false),
}

/** [round] 0 = the opening baseline, 1.. screening rounds, [CONFIRM_ROUND] / [CONFIRM_SINGLE_ROUND] the confirmations. [sham] = the drawing question is asked after this BASE start too (false alarms). */
class Slot(val kind: SlotKind, val armId: String?, val round: Int, val sham: Boolean = false) {
    val label: String get() = when (kind) { SlotKind.BASE -> "baseline"; SlotKind.ARM -> armId ?: "?"; SlotKind.SET -> "confirm" }
}

const val CONFIRM_ROUND = 100
const val CONFIRM_SINGLE_ROUND = 101

/**
 * Everything a run knows, and nothing else: written to disk after every step, so a run that is killed, crashes or loses power resumes from exactly here (core RunMachine decides what is next from this
 * alone). [slots] grows one round at a time; [samples] holds at most one sample per slot (one measured pass per engine start). [bootConfig] is what the NEXT engine start must use; [bootMark] is set
 * when a restart was asked for and taken away by the start's sample: a further process start that finds it still set means the previous start died or hung.
 */
data class RunState(
    val runId: String, val startedAt: Long, val mode: RunMode, val priority: Priority, val budgetMin: Int, val seed: Long, val base: Config, val arms: List<String>,
    val slots: List<Slot> = emptyList(), val cursor: Int = 0, val round: Int = 0, val phase: Phase = Phase.SCREEN,
    val samples: Map<Int, Sample> = emptyMap(),
    val active: List<String> = emptyList(), val stops: Map<String, String> = emptyMap(),
    val decisions: Map<String, Decision> = emptyMap(),
    val answers: Map<String, Boolean> = emptyMap(),
    val defaults: Map<String, String> = emptyMap(),
    val bootConfig: Config? = null, val running: Config? = null, val bootMark: Long = 0L, val bootStarts: Int = 0, val failures: Int = 0, val failedStarts: Int = 0,
    val status: Status = Status.RUNNING, val note: String = "",
    val accepted: List<String> = emptyList(), val confirmIds: List<String> = emptyList(), val finalConfig: Config? = null, val finalNote: String = "",
    val doneMin: Double = 0.0, val activeSince: Long = 0L, val engineVersion: String = "", val appVersion: String = "", val catalogVersion: Int = Catalog.VERSION,
    val events: List<String> = emptyList(),
) {
    val metrics: List<Metric> get() = Metrics.forPriority(priority)
    /**
     * LDR1 (owner 2026-12-21, live diagnostics 2026-12-13 to 12-21): do the app's settings still hold what this run put there? [bootConfig] is always what the settings hold: every place that writes a
     * configuration saves it here first. A running run owns them; a paused or stopped one only until the person's own ([base]) are back. Before, a PAUSED run counted as owning them for as long as it existed:
     * the start guard wrote its nine-day-old [base] over the person's settings at every start, cleared the start safety marks each time, and kept the "Kestrel changed a setting by itself" message away.
     */
    val holdsSettings: Boolean get() = when (status) {
        Status.RUNNING -> true
        Status.DONE -> false
        Status.PAUSED, Status.ABORTED -> bootConfig?.canonical().orEmpty() != base.canonical()
    }
    /** Engine starts so far (measured or failed). */
    val startsDone: Int get() = samples.size + failedStarts
    /** Real minutes one start has cost so far (restart, warm-up, the suite, questions); 1.8 until two starts have shown it. */
    val minPerStart: Double get() = if (startsDone >= 2 && doneMin > 0) doneMin / startsDone else 1.8
    /** Arms that got at least one start in this run. */
    val armsTested: List<String> get() = arms.filter { a -> slots.any { it.kind == SlotKind.ARM && it.armId == a } }
    val baselineSamples: List<Sample> get() = slots.indices.filter { slots[it].kind == SlotKind.BASE }.mapNotNull { samples[it] }.filter { it.ok }
    /** About how long the rest takes: the planned starts left, the rounds still possible and a confirmation, never more than the budget left. */
    val remainingEstMin: Double get() {
        if (status == Status.DONE || status == Status.ABORTED) return 0.0
        val planned = (slots.size - cursor).coerceAtLeast(0)
        val k = if (round == 0) minOf(arms.size, mode.maxArms) else active.size
        val future = if (phase == Phase.SCREEN) (mode.maxRounds - round).coerceAtLeast(0) * (k * 3 / 2 + 1) + (if (mode == RunMode.SNAPSHOT) (3 - slots.size).coerceAtLeast(0) else 6) else 0
        return ((planned + future) * minPerStart).coerceAtMost((budgetMin - doneMin).coerceAtLeast(0.0) + planned * minPerStart)
    }
}

/** The on-disk text of a run: one line per fact, `|`-separated, text fields cleaned of `|` and line breaks. Reading is forgiving (unknown lines are ignored). A version 1 file (Auto-tune before ATV2) is read as a stopped run. */
object RunStateCodec {
    const val VERSION = 2
    private fun clean(s: String) = s.replace('|', '/').replace('\n', ' ').replace('\r', ' ')
    private fun num(d: Double) = java.lang.Double.toString(d)

    fun encode(s: RunState): String = buildString {
        fun line(vararg f: Any?) { append(f.joinToString("|") { clean(it?.toString() ?: "") }).append('\n') }
        line("v", VERSION); line("run", s.runId); line("started", s.startedAt); line("mode", s.mode.name); line("priority", s.priority.name); line("budget", s.budgetMin); line("seed", s.seed)
        line("base", s.base.canonical()); line("arms", s.arms.joinToString(",")); line("cursor", s.cursor); line("round", s.round); line("phase", s.phase.name)
        line("active", s.active.joinToString(",")); line("confirm", s.confirmIds.joinToString(","))
        line("bootConfig", s.bootConfig?.canonical()); line("running", s.running?.canonical()); line("bootMark", s.bootMark); line("bootStarts", s.bootStarts); line("failures", s.failures); line("failedStarts", s.failedStarts)
        line("status", s.status.name); line("note", s.note); line("accepted", s.accepted.joinToString(",")); line("final", s.finalConfig?.canonical()); line("finalNote", s.finalNote)
        line("doneMin", num(s.doneMin)); line("activeSince", s.activeSince); line("engine", s.engineVersion); line("app", s.appVersion); line("catalog", s.catalogVersion)
        for (sl in s.slots) line("slot", sl.kind.name, sl.armId ?: "", sl.round, if (sl.sham) 1 else 0)
        for ((i, x) in s.samples.toSortedMap()) line("sample", i, if (x.ok) 1 else 0, x.note, x.values.toSortedMap().entries.joinToString(",") { it.key + "=" + num(it.value) })
        for ((id, d) in s.decisions.toSortedMap()) line("dec", id, d.verdict.name, num(d.gain), num(d.threshold), num(d.noise), d.why, d.n, num(d.lo), num(d.hi), num(d.p), num(d.mde))
        for ((id, a) in s.answers.toSortedMap()) line("ans", id, if (a) 1 else 0)
        for ((k, v) in s.defaults.toSortedMap()) line("def", k, v)
        for ((k, v) in s.stops.toSortedMap()) line("stop", k, v)
        for (e in s.events) line("ev", e)
    }

    private fun list(f: List<String>, i: Int) = f.getOrElse(i) { "" }.split(',').filter { it.isNotEmpty() }

    fun decode(text: String): RunState? {
        var runId = ""; var started = 0L; var mode = RunMode.STANDARD; var priority = Priority.BALANCED; var budget = 0; var seed = 0L; var base = Config(); var arms = emptyList<String>()
        var cursor = 0; var round = 0; var phase = Phase.SCREEN; var active = emptyList<String>(); var confirm = emptyList<String>()
        var bootConfig: Config? = null; var running: Config? = null; var bootMark = 0L; var bootStarts = 0; var failures = 0; var failedStarts = 0
        var status = Status.RUNNING; var note = ""; var accepted = emptyList<String>(); var finalConfig: Config? = null; var finalNote = ""; var doneMin = 0.0; var activeSince = 0L; var engine = ""; var app = ""; var catalog = 0
        val slots = ArrayList<Slot>(); val samples = HashMap<Int, Sample>(); val decisions = LinkedHashMap<String, Decision>(); val answers = LinkedHashMap<String, Boolean>(); val defaults = LinkedHashMap<String, String>()
        val stops = LinkedHashMap<String, String>(); val events = ArrayList<String>()
        var version = 0
        for (raw in text.lineSequence()) {
            if (raw.isEmpty()) continue
            val f = raw.split('|')
            fun d(i: Int) = f.getOrNull(i)?.toDoubleOrNull() ?: 0.0
            fun dn(i: Int) = f.getOrNull(i)?.toDoubleOrNull() ?: Double.NaN
            try {
                when (f[0]) {
                    "v" -> version = f[1].toInt()
                    "run" -> runId = f[1]; "started" -> started = f[1].toLong()
                    "mode" -> mode = RunMode.values().firstOrNull { it.name == f[1] } ?: RunMode.STANDARD
                    "priority" -> priority = Priority.values().firstOrNull { it.name == f[1] } ?: Priority.BALANCED
                    "budget" -> budget = f[1].toInt(); "seed" -> seed = f[1].toLong(); "base" -> base = Config.parse(f.getOrElse(1) { "" }); "arms" -> arms = list(f, 1)
                    "cursor" -> cursor = f[1].toInt(); "round" -> round = f[1].toInt(); "phase" -> phase = Phase.values().firstOrNull { it.name == f[1] } ?: Phase.SCREEN
                    "active" -> active = list(f, 1); "confirm" -> confirm = list(f, 1)
                    "bootConfig" -> bootConfig = f.getOrNull(1)?.takeIf { it.isNotEmpty() }?.let { Config.parse(it) }
                    "running" -> running = f.getOrNull(1)?.takeIf { it.isNotEmpty() }?.let { Config.parse(it) }
                    "bootMark" -> bootMark = f[1].toLong(); "bootStarts" -> bootStarts = f[1].toInt(); "failures" -> failures = f[1].toInt(); "failedStarts" -> failedStarts = f[1].toInt()
                    "status" -> status = Status.values().firstOrNull { it.name == f[1] } ?: Status.PAUSED
                    "note" -> note = f.getOrElse(1) { "" }; "accepted" -> accepted = list(f, 1)
                    "final" -> finalConfig = f.getOrNull(1)?.takeIf { it.isNotEmpty() }?.let { Config.parse(it) }
                    "finalNote" -> finalNote = f.getOrElse(1) { "" }; "doneMin" -> doneMin = d(1); "activeSince" -> activeSince = f[1].toLong()
                    "engine" -> engine = f.getOrElse(1) { "" }; "app" -> app = f.getOrElse(1) { "" }; "catalog" -> catalog = f[1].toInt()
                    "slot" -> slots.add(Slot(SlotKind.valueOf(f[1]), f[2].ifEmpty { null }, f[3].toInt(), f.getOrElse(4) { "0" } == "1"))
                    "sample" -> {
                        val m = HashMap<String, Double>()
                        for (kv in f.getOrElse(4) { "" }.split(',')) { val e = kv.indexOf('='); if (e > 0) kv.substring(e + 1).toDoubleOrNull()?.let { m[kv.substring(0, e)] = it } }
                        samples[f[1].toInt()] = Sample(m, f[2] == "1", f.getOrElse(3) { "" })
                    }
                    "dec" -> decisions[f[1]] = Decision(Verdict.valueOf(f[2]), d(3), d(4), d(5), f.getOrElse(6) { "" }, f.getOrNull(7)?.toIntOrNull() ?: 0, dn(8), dn(9), dn(10), dn(11))
                    "ans" -> answers[f[1]] = f[2] == "1"
                    "def" -> defaults[f[1]] = f.getOrElse(2) { "" }
                    "stop" -> stops[f[1]] = f.getOrElse(2) { "" }
                    "ev" -> events.add(f.drop(1).joinToString("|"))
                }
            } catch (e: Exception) { /* a line this version cannot read is skipped, the rest is kept */ }
        }
        if (version < 1 || runId.isEmpty()) return null
        // an Auto-tune run of the first version (before ATV2) cannot be continued by this one: it is closed as stopped, and the next start uses the owner's own settings
        if (version < VERSION) return RunState(runId, started, RunMode.STANDARD, priority, budget, 0L, base, emptyList(), status = if (status == Status.DONE) Status.DONE else Status.ABORTED,
            note = if (status == Status.DONE) "" else "a run of the older Auto-tune cannot be continued by this version: nothing was changed", bootConfig = null /* LDR1: not known what the settings hold: the next start puts [base] back, once */, finalConfig = if (status == Status.DONE) finalConfig else null,
            finalNote = finalNote, engineVersion = engine, appVersion = app, catalogVersion = catalog)
        return RunState(runId, started, mode, priority, budget, seed, base, arms, slots, cursor, round, phase, samples, active, stops, decisions, answers, defaults,
            bootConfig, running, bootMark, bootStarts, failures, failedStarts, status, note, accepted, confirm, finalConfig, finalNote, doneMin, activeSince, engine, app, catalog, events)
    }
}
