package app.kestrel.core.optimizer

import kotlin.math.exp

/** What the run says about itself: plain words for the screen, the JSON of the whole run, and the lines that remember what was settled. */
object OptReport {
    fun title(id: String): String = Catalog.byId(id)?.title ?: when (id) { "confirm" -> "All proven changes together, on fresh starts"; "confirm_single" -> "The best single change, on fresh starts"; "baseline" -> "Baseline"; else -> id }

    fun verdictWord(v: Verdict) = when (v) {
        Verdict.ACCEPT -> "KEPT"; Verdict.REJECT -> "dropped (worse or unsafe)"; Verdict.INCONCLUSIVE -> "no clear difference"; Verdict.FAILED -> "could not be tested"
    }

    /** The confirmation round that kept the final settings, or null. */
    private fun keptRound(s: RunState): Int? = when {
        s.decisions["confirm_single"]?.verdict == Verdict.ACCEPT -> CONFIRM_SINGLE_ROUND
        s.decisions["confirm"]?.verdict == Verdict.ACCEPT -> CONFIRM_ROUND
        else -> null
    }

    /** How the final settings did on the FRESH confirmation starts, per metric, as a signed fraction (+ = better). */
    fun effects(s: RunState): List<Pair<Metric, Double>> {
        val r = keptRound(s) ?: return emptyList()
        val pairs = Judge.pairsForSet(s, r)
        if (pairs.isEmpty()) return emptyList()
        return s.metrics.mapNotNull { m -> val l = pairs.mapNotNull { it.perMetric[m.id] }; if (l.isEmpty()) null else m to (exp(StatsV2.mean(l)) - 1.0) }
    }

    fun headline(s: RunState): String {
        val kept = s.accepted.size
        return when (s.status) {
            Status.DONE -> if (s.mode == RunMode.SNAPSHOT) "Auto-tune snapshot finished: your settings were measured and nothing was changed."
                           else if (s.finalConfig == null || s.finalConfig == s.base) "Auto-tune finished: nothing was proven better, your settings stay as they are."
                           else "Auto-tune finished: ${kept} change${if (kept == 1) "" else "s"} proven better twice (in the tests and again on fresh starts) and applied."
            Status.ABORTED -> "Auto-tune stopped: ${s.note.ifEmpty { "it could not finish" }}. Your settings are as they were."
            Status.PAUSED -> "Auto-tune is paused: ${s.note.ifEmpty { "waiting for you" }}."
            Status.RUNNING -> "Auto-tune is running."
        }
    }

    /** The lines of the report screen. */
    fun words(s: RunState): List<String> {
        val out = ArrayList<String>()
        out.add(headline(s))
        if (s.finalNote.isNotEmpty()) out.add(s.finalNote.replaceFirstChar { it.uppercase() } + ".")
        val fx = effects(s)
        if (fx.isNotEmpty() && s.finalConfig != null && s.finalConfig != s.base) {
            out.add("")
            out.add("What changed, measured on fresh starts (new settings against your own):")
            for ((m, g) in fx.sortedByDescending { it.second }) out.add("  " + m.label + ": " + (if (g >= 0) "+" else "") + String.format(java.util.Locale.US, "%.0f", g * 100) + " %")
        }
        val tested = s.arms.filter { s.decisions.containsKey(it) }
        if (tested.isNotEmpty()) {
            out.add("")
            out.add("Every test:")
            for (id in tested) { val d = s.decisions.getValue(id); out.add("  " + title(id) + ": " + verdictWord(d.verdict) + " - " + d.why + (s.stops[id]?.let { " (stopped early: $it)" } ?: "")) }
            for (k in listOf("confirm", "confirm_single")) s.decisions[k]?.let { out.add("  " + title(k) + ": " + verdictWord(it.verdict) + " - " + it.why) }
        }
        val nulls = Judge.nullPairs(s)
        out.add("")
        out.add("The tablet's own wobble between two starts with the same settings: about " + Judge.pct(if (nulls.size >= 2) exp(Stats.stdev(nulls)) - 1.0 else Double.NaN).replace("NaN %", "unknown (too few starts)") +
            " (${s.baselineSamples.size} starts with your own settings). A change is kept only when it is at least ${(Judge.MEW * 100).toInt()} % better, still proven after a correction for testing ${s.armsTested.size} settings at once, and better again on fresh starts.")
        val shams = s.answers.filterKeys { it.startsWith("sham:") }
        if (shams.isNotEmpty()) out.add("Your answers on starts with your own settings (a fairness check): ${shams.values.count { !it }} of ${shams.size} said something looked wrong.")
        return out
    }

    private fun js(x: String): String {
        val b = StringBuilder("\"")
        for (c in x) when { c == '"' -> b.append("\\\""); c == '\\' -> b.append("\\\\"); c == '\n' -> b.append("\\n"); c == '\r' -> {}; c < ' ' -> b.append(' '); else -> b.append(c) }
        return b.append('"').toString()
    }
    private fun num(d: Double) = if (d.isNaN() || d.isInfinite()) "null" else java.lang.Double.toString(d)
    /** Free text, scrubbed of any address or token (ATV2g: the file goes to an AI agent and the private repository). */
    private fun jt(x: String) = js(Scrub.text(x))

    /** The whole run as one JSON object (the private repo and the AI report): every start with its numbers and context, every decision with its interval, the events. [device] and [extra] come from the Android side, [raw] = ready JSON values (the video lab). */
    fun json(s: RunState, device: Map<String, String>, extra: Map<String, String>, raw: Map<String, String> = emptyMap()): String {
        val b = StringBuilder("{")
        b.append("\"kind\":\"kestrel-autotune\",\"version\":2,\"run\":").append(js(s.runId)).append(",\"startedAt\":").append(s.startedAt)
        b.append(",\"status\":").append(js(s.status.name)).append(",\"note\":").append(jt(s.note)).append(",\"mode\":").append(js(s.mode.name)).append(",\"priority\":").append(js(s.priority.name))
        b.append(",\"engine\":").append(js(s.engineVersion)).append(",\"app\":").append(js(s.appVersion)).append(",\"catalog\":").append(s.catalogVersion).append(",\"budgetMin\":").append(s.budgetMin)
        b.append(",\"doneMin\":").append(num(s.doneMin)).append(",\"seed\":").append(s.seed).append(",\"rounds\":").append(s.round)
        b.append(",\"base\":").append(js(s.base.canonical())).append(",\"final\":").append(js(s.finalConfig?.canonical() ?: "")).append(",\"finalNote\":").append(jt(s.finalNote))
        b.append(",\"accepted\":[").append(s.accepted.joinToString(",") { js(it) }).append("]")
        b.append(",\"stats\":{\"mew\":").append(num(Judge.MEW)).append(",\"alpha\":").append(num(Judge.ALPHA)).append(",\"dFloor\":").append(num(Judge.D_FLOOR)).append(",\"earlyP\":").append(num(Judge.EARLY_P))
            .append(",\"confirmP\":").append(num(Judge.CONFIRM_P)).append(",\"nullPairs\":[").append(Judge.nullPairs(s).joinToString(",") { num(it) }).append("]}")
        b.append(",\"weights\":{").append(s.metrics.joinToString(",") { js(it.id) + ":" + num(it.weight) }).append("}")
        b.append(",\"observed\":[").append(Metrics.observed.joinToString(",") { js(it.id) }).append("]")   // ATV2d: recorded, never scored
        b.append(",\"device\":{").append(device.entries.joinToString(",") { js(it.key) + ":" + jt(it.value) }).append("}")
        b.append(",\"extra\":{").append(extra.entries.joinToString(",") { js(it.key) + ":" + jt(it.value) }).append("}")
        b.append(",\"answers\":{").append(s.answers.entries.joinToString(",") { js(it.key) + ":" + it.value }).append("}")
        b.append(",\"engineValues\":{").append(s.defaults.toSortedMap().entries.joinToString(",") { js(it.key) + ":" + js(it.value) }).append("}")
        b.append(",\"stops\":{").append(s.stops.entries.joinToString(",") { js(it.key) + ":" + jt(it.value) }).append("}")
        b.append(",\"decisions\":[").append(s.decisions.entries.joinToString(",") { (id, d) ->
            "{\"id\":" + js(id) + ",\"title\":" + js(title(id)) + ",\"verdict\":" + js(d.verdict.name) + ",\"gain\":" + num(d.gain) + ",\"lo\":" + num(d.lo) + ",\"hi\":" + num(d.hi) + ",\"p\":" + num(d.p) +
                ",\"mde\":" + num(d.mde) + ",\"n\":" + d.n + ",\"noise\":" + num(d.noise) + ",\"why\":" + jt(d.why) +
                // ATV3c: what the arm really set, flips resolved against the engine's own values (alpha155 printed only the arm's title, and a flip's title said the opposite of what ran)
                (Catalog.byId(id)?.let { e -> ",\"tested\":[" + e.changes.joinToString(",") { c -> js(AiBrief.testedText(c, s.defaults).replace("`", "")) } + "]" } ?: "") + "}" }).append("]")
        b.append(",\"starts\":[")
        b.append(s.slots.withIndex().joinToString(",") { (i, sl) ->
            val x = s.samples[i]
            val pr = if (sl.kind == SlotKind.BASE) null else Judge.paired(s, i)
            "{\"i\":" + i + ",\"kind\":" + js(sl.kind.name) + ",\"id\":" + js(sl.armId ?: "") + ",\"round\":" + sl.round + ",\"sham\":" + sl.sham +
                (if (pr != null) ",\"d\":" + num(pr.d) else "") +
                (if (x == null) ",\"measured\":false" else ",\"ok\":" + x.ok + ",\"note\":" + jt(x.note) + ",\"m\":{" + x.values.toSortedMap().entries.joinToString(",") { js(it.key) + ":" + num(it.value) } + "}") + "}" })
        b.append("]")
        b.append(",\"events\":[").append(s.events.joinToString(",") { jt(it) }).append("]")
        for ((k, v) in raw) b.append(",").append(js(k)).append(":").append(v)          // ready JSON from the Android side (ATV2e: "videoLab")
        b.append("}")
        return b.toString()
    }

    /**
     * `id|VERDICT|engine|catalog|pairs|armHash|hi` for every experiment the run measured or decided: what the next run may skip. ATV4b added pairs and armHash, ATV5d the 95 % upper bound `hi`
     * (a fraction, `-` when none); older lines have fewer fields and still count for [settledIds]. An arm that was only skipped (no pairs and no verdict) writes no line, so it never replaces what an
     * earlier run measured.
     */
    fun settledLines(s: RunState): List<String> = s.decisions.mapNotNull { (id, d) ->
        val e = Catalog.byId(id) ?: return@mapNotNull null
        val hi = if (d.hi.isNaN()) "-" else String.format(java.util.Locale.US, "%.4f", d.hi)
        if (d.n <= 0 && d.verdict == Verdict.INCONCLUSIVE) null else "$id|${d.verdict.name}|${s.engineVersion}|${s.catalogVersion}|${d.n}|${Catalog.armHash(e)}|$hi"
    }

    /** ATV4b: pairs an earlier run must have measured before its upper bound counts. */
    const val MIN_MEASURED_PAIRS = 3

    /** ATV5d: pairs that count as measured whatever the range (about two Focused runs of one arm). */
    const val ENOUGH_PAIRS = 8

    private class Hist(val id: String, val pairs: Int, val hi: Double?)

    private fun hist(lines: List<String>): List<Hist> = lines.mapNotNull { l ->
        val f = l.split('|'); val e = Catalog.byId(f[0]) ?: return@mapNotNull null
        if (f.size < 6 || f[5] != Catalog.armHash(e).toString()) return@mapNotNull null
        Hist(f[0], f[4].toIntOrNull() ?: 0, f.getOrNull(6)?.toDoubleOrNull())
    }

    /**
     * ATV4b / ATV5d (owner: "only the things not adequately tested already"): arms an earlier run on this tablet measured ADEQUATELY with exactly the changes the catalog has now (any verdict, any
     * engine): at least [MIN_MEASURED_PAIRS] pairs whose 95 % upper bound is under the 2 % keep line (it cannot be worth keeping), a REJECT with pairs, or [ENOUGH_PAIRS] pairs.
     */
    fun measuredIds(lines: List<String>): Set<String> {
        val rejected = lines.mapNotNull { l -> val f = l.split('|'); if (f.size >= 6 && f[1] == "REJECT" && (f[4].toIntOrNull() ?: 0) > 0) f[0] else null }.toSet()
        return hist(lines).filter { h -> h.pairs >= ENOUGH_PAIRS || (h.pairs >= MIN_MEASURED_PAIRS && (h.id in rejected || (h.hi != null && h.hi < Judge.MEW))) }.map { it.id }.toSet()
    }

    /** ATV5d: arms an earlier run measured only partly (pairs, but not [measuredIds]): a Focused run tests them after the arms never measured. */
    fun partialIds(lines: List<String>): Set<String> = hist(lines).filter { it.pairs > 0 }.map { it.id }.toSet() - measuredIds(lines)

    /** ATV4b: what a Focused run leaves out besides the settled and retired arms: measured by the owner's earlier runs ([Catalog.MEASURED]) or by this tablet's own history. */
    fun focusedSkip(lines: List<String>): Set<String> = Catalog.MEASURED + measuredIds(lines)

    /**
     * ATV4b: the arms a Focused run would test, best first (never measured before [later], the partly measured), for the screen before the start. The engine's own values are read only at the
     * run's first start, so an arm the engine already runs may still give its place to the next one there (RunMachine.chooseArms).
     */
    fun focusedPlan(skip: Set<String>, hardwareDrawing: Boolean, later: Set<String> = emptySet()): List<Experiment> = PlanBuilder.order(Catalog.all.filter { e ->
        e.id !in skip && e.id !in Catalog.RETIRED && !(e.hardwareOnly && !hardwareDrawing) && !(e.needsSoftware && hardwareDrawing)
    }).sortedBy { it.id in later }

    /** ATV5b: arms a Focused run could test only while the graphics chip draws (the tablet draws with the processor now). */
    fun waitingForChip(skip: Set<String>): List<Experiment> = Catalog.all.filter { e -> e.hardwareOnly && e.id !in skip && e.id !in Catalog.RETIRED }

    /** Experiments proven (kept or dropped) for this engine and catalog: not repeated unless the person asks for everything again. */
    fun settledIds(lines: List<String>, engineVersion: String, catalogVersion: Int): Set<String> =
        lines.mapNotNull { l -> val f = l.split('|'); if (f.size >= 4 && f[2] == engineVersion && f[3] == catalogVersion.toString() && (f[1] == "ACCEPT" || f[1] == "REJECT")) f[0] else null }.toSet()
}
