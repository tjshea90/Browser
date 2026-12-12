package app.kestrel.core.optimizer

import kotlin.math.exp

/**
 * ATV2g (owner 2026-12-12: "I want it to produce a very comprehensive file for ai agents to review and improve the browser"; B13 in research/AUTOTUNE_V2_VERIFICATION.md).
 * Every run writes two files: the whole run as JSON ([OptReport.json], every start with its numbers and the tablet's state, every decision with its interval, the events) and this brief: a Markdown text an
 * AI agent (or the owner) reads first. It explains the method, puts every number in a table, names the repository files a reviewer would change, and ends with a ready prompt.
 * Only device facts and benchmark numbers: no page address, title, text, cookie, account or host of the owner's browsing exists in a run, and [Scrub] removes any address or token from free text.
 */
object Scrub {
    private val url = Regex("[A-Za-z][A-Za-z0-9+.-]{1,15}://[^\\s\"'<>|]+")
    private val email = Regex("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}")
    private val hex = Regex("\\b[0-9a-fA-F]{16,}\\b")
    /** Free text with any address, mail address or long hex token (the benchmark server's key) replaced. */
    fun text(s: String): String = hex.replace(email.replace(url.replace(s, "[address]"), "[mail]"), "[token]")
}

object AiBrief {
    /** What each number is, where it comes from, which way is better: an agent cannot guess these. */
    val metricHelp: Map<String, String> = linkedMapOf(
        Metrics.SCRIPT to "js.html: a fixed script workload (strings, arrays, objects, regular expressions, JSON), each part 3 times, median, summed. ms, lower is better.",
        Metrics.LAYOUT to "layout.html: style and layout of a large generated document, forced several times. ms, lower is better.",
        Metrics.FPS_CSS to "anim.html: frames a second the page's own animation frames reach while CSS transforms animate. Capped by the panel (about 66.3 Hz on this tablet); NOT SCORED since catalog 4: it falls into a 2/3-rate mode (about 44) in random starts. Higher is better.",
        Metrics.FPS_BLUR to "anim.html: the same with gradients and a blur filter (the drawing cost). NOT SCORED since catalog 4: pinned at the panel rate in every start. Higher is better.",
        Metrics.FPS_CLIPS to "anim.html: the same with a strip of 8 small looping video clips; with the clip limiter on (Kestrel's default) ONE clip plays and 7 show their poster (`clips_playing`). Higher is better.",
        Metrics.LATE to "anim.html: the share of frame gaps over 50 ms across the animation tests, in %. NOT SCORED since catalog 4 (0.2-1.2 %: one frame moves it by 15 %). Lower is better.",
        Metrics.SCROLL to "scroll.html: the 95th percentile gap between frames while the ENGINE scrolls a long page (pan-zoom scrollBy pulses from the app). NOT SCORED since catalog 4: 17 ms (one frame) in every start. ms, lower is better.",
        Metrics.INPUT to "input.html: the 95th percentile wait from a typed character to the next frame (synthetic input events, so the engine's own input path is only partly covered; moves in whole frames, 32 ms in most starts). ms, lower is better.",
        Metrics.START to "The engine process start to the first contentful paint of the warm-up page (one value per engine start). ms, lower is better.",
        Metrics.CPU to "Processor time of ALL app processes (parent, page, GPU) over the whole suite, from /proc. ms, lower is better.",
        Metrics.COMPAT to "compat.html: web features that work (a guard: never scored, a drop rejects a setting).",
        Metrics.MEM to "PSS of all app processes in MB at the end of the suite (a guard against extra memory; ctx_pss_* split it by process kind).",
        Metrics.GL to "gl.html: WebGL works, 1 or 0 (a guard).",
        // ATV2d: the daily-browsing pages; ATV3d (catalog 4) scores app_load, app_render, app_type_p95, cache_warm, cache_304, bf_back and ramp_fps_64, the rest is recorded only
        Metrics.APP_LOAD to "app.html: load of a generated tree of small ES modules (240 on the tablet) through one module script, the start shape of a heavy chat web app. ms, lower is better.",
        Metrics.APP_RENDER to "app.html: build and lay out a 300-message transcript with code blocks. ms, lower is better.",
        Metrics.APP_TYPE to "app.html: 95th percentile wait from a typed character to the next frame, in a field under the long transcript. ms, lower is better.",
        Metrics.STREAM_LATE to "app.html (recorded, not scored): share of frame gaps over 50 ms while text streams into the last message and the view follows it. %, lower is better.",
        Metrics.CACHE_COLD to "cache.html (recorded, not scored): 20 x 8 KB from a cacheable route, first time this start. ms, lower is better.",
        Metrics.CACHE_WARM to "cache.html: the same 20 again, from the engine's cache. ms, lower is better.",
        Metrics.CACHE_304 to "cache.html: the same 20 with revalidation (ETag, 304, no body). ms, lower is better.",
        Metrics.BF_OK to "cache.html (recorded, not scored): Back to the page restored it whole from the back-forward cache (1) or loaded it again (0).",
        Metrics.BF_BACK to "cache.html: from leaving the page to it being shown again after Back. ms, lower is better.",
        Metrics.FEED_DECODE to "feed.html (recorded, not scored): the first 4 of 40 JPEG pictures decoded (the page makes them itself). ms, lower is better.",
        Metrics.FEED_GAP to "feed.html (recorded, not scored): 95th percentile frame gap while the ENGINE scrolls the picture feed. ms, lower is better.",
        Metrics.RAMP_CAP to "ramp.html (recorded, not scored): the most animated tiles (8, 16, ... 512) that still ran at 50 fps with under 5 % late frames; capacity above the panel's ceiling (only 8 or 16 on this tablet: too coarse to score). Higher is better.",
        Metrics.RAMP_64 to "ramp.html: frames a second with 64 animated tiles (under the panel rate, so it shows the drawing capacity). Higher is better.",
    )

    private fun pct(x: Double) = if (x.isNaN()) "-" else Judge.signed(x)

    /** ATV3c (R1 4.2): the value a change really tested. A flip is printed as the value it resolved to against the engine's own value read at the run's start, never as "the opposite". */
    fun testedText(c: Change, defaults: Map<String, String>): String = when (c) {
        is Change.Pref -> "`${c.name}=${c.value}`"
        is Change.Flip -> when (val d = defaults[c.name]) { "true" -> "`${c.name}=false` (the engine's own value is true)"; "false" -> "`${c.name}=true` (the engine's own value is false)"; else -> "`${c.name}`: not set up (the engine's own value could not be read)" }
        is Change.Setting -> "`s:${c.prefKey}=${c.value}`"
    }

    /** ATV2d: per tested setting, the mean paired log gain and the pair count of every observed (unscored) metric its starts carry. */
    fun observedEffects(s: RunState): Map<String, Map<String, kotlin.Pair<Double, Int>>> {
        val out = LinkedHashMap<String, Map<String, kotlin.Pair<Double, Int>>>()
        for (id in s.arms.filter { it in s.decisions }) {
            val acc = LinkedHashMap<String, MutableList<Double>>()
            for (i in s.slots.indices) {
                if (s.slots[i].kind != SlotKind.ARM || s.slots[i].armId != id) continue
                val c = s.samples[i]?.takeIf { it.ok } ?: continue
                val (b, a) = Judge.neighbours(s, i)
                val per = Judge.perMetric(Metrics.observed, b?.let { s.samples[it] }, a?.let { s.samples[it] }, c) ?: continue
                for ((k, v) in per) if (!v.isNaN() && !v.isInfinite()) acc.getOrPut(k) { ArrayList() }.add(v)
            }
            if (acc.isNotEmpty()) out[id] = acc.mapValues { (_, v) -> v.average() to v.size }
        }
        return out
    }
    private fun f1(x: Double) = if (x.isNaN()) "-" else String.format(java.util.Locale.US, "%.1f", x)
    private fun cell(s: String) = Scrub.text(s).replace('|', '/').replace('\n', ' ')

    /**
     * The brief. [device] = facts from the Android side; [sections] = extra titled Markdown blocks (the video lab, the background jobs that were held); both are scrubbed.
     */
    fun markdown(s: RunState, device: Map<String, String>, sections: Map<String, String> = emptyMap()): String = buildString {
        fun l(x: String = "") { append(x).append('\n') }
        l("# Kestrel Auto-tune report for AI review: run ${s.runId}")
        l()
        l("Kestrel G is a private Android browser built on GeckoView ${s.engineVersion} for ONE tablet (MediaTek MT8168B, Mali-G52, Android 10 Go, 2 GB RAM, 32-bit, 600x973 at 170 dpi). This file and the JSON next to it")
        l("(`kind: kestrel-autotune`, `version: 2`) are written by the app's Auto-tune at the end of every run. Read this brief first; every number in it is also in the JSON.")
        l()
        l("## 1. Result")
        l()
        l("- " + cell(OptReport.headline(s)))
        if (s.finalNote.isNotEmpty()) l("- " + cell(s.finalNote))
        l("- Mode: **${s.mode.name}** (${cell(s.mode.label)}); priority: ${s.priority.name}; app ${s.appVersion}; engine ${s.engineVersion}; catalog v${s.catalogVersion}")
        l("- Real active time: ${s.doneMin.toInt()} of ${s.budgetMin} min; ${s.startsDone} engine starts (${s.failedStarts} failed); screening rounds: ${s.round}; status ${s.status.name}${if (s.note.isNotEmpty()) " (" + cell(s.note) + ")" else ""}")
        val mdes = s.decisions.values.filter { it.n > 0 && !it.mde.isNaN() }.map { it.mde }
        if (mdes.isNotEmpty()) l("- Smallest change these starts could prove: ${Judge.pct(mdes.min())} to ${Judge.pct(mdes.max())} (80 % power); the keep line is ${(Judge.MEW * 100).toInt()} %.${if (mdes.min() > Judge.MEW) " No setting had enough starts to prove a gain of the keep line: INCONCLUSIVE here means \"not measurable in this run\", not \"no effect\"." else ""}")
        val plugged = s.samples.values.mapNotNull { it.values["ctx_plugged"] }
        if (plugged.isNotEmpty() && plugged.any { it < 0.5 }) l("- WARNING: ${plugged.count { it < 0.5 }} of ${plugged.size} starts ran on battery: clocks and heat can drift more than on the charger.")
        // ATV5g (owner 2026-12-12: "This test used to be very smooth on all settings but now it is laggy"): the run drew with the processor, not Kestrel's default graphics chip
        if (device["draw_mode"] == "processor") l("- WARNING: pages were drawn with the PROCESSOR (Settings > Network lab > How pages are drawn), not Kestrel's default graphics chip: on this tablet the animation pages run at about half the rate (2026-12-12: CSS animation 33 against 64 a second, 8 moving tiles 40 against 67) and the graphics-chip settings cannot be tested.")
        l("- Settings before: `${s.base.canonical().ifEmpty { "(Kestrel's own)" }}`")
        l("- Settings after:  `${(s.finalConfig ?: s.base).canonical().ifEmpty { "(Kestrel's own)" }}`")
        val fx = OptReport.effects(s)
        if (fx.isNotEmpty()) {
            l()
            l("Per-metric effect of the kept settings on the FRESH confirmation starts (+ = better):")
            l()
            l("| metric | effect |"); l("| :- | -: |")
            for ((m, g) in fx) l("| ${m.label} (`${m.id}`) | ${pct(g)} |")
        }
        l()
        l("## 2. Every tested setting")
        l()
        l("gain = geometric mean of the paired weighted gains (+ = better); range = 95 % t interval; p = one-sided p-value of \"better\" before the Holm correction; MDE = smallest gain these starts could have shown at 80 % power.")
        l()
        l("| id | setting | group | verdict | gain | 95 % range | starts | p | MDE | why |")
        l("| :- | :- | :- | :- | -: | :- | -: | -: | -: | :- |")
        val ids = s.arms.filter { it in s.decisions } + listOf("confirm", "confirm_single").filter { it in s.decisions }
        for (id in ids) {
            val d = s.decisions.getValue(id); val e = Catalog.byId(id)
            l("| `$id` | ${cell(OptReport.title(id))} | ${e?.group?.label ?: "-"} | ${d.verdict.name} | ${if (d.n > 0) pct(d.gain) else "-"} | ${if (d.lo.isNaN()) "-" else pct(d.lo) + " .. " + pct(d.hi)} | ${d.n} | ${if (d.p.isNaN()) "-" else String.format(java.util.Locale.US, "%.4f", d.p)} | ${if (d.mde.isNaN()) "-" else Judge.pct(d.mde)} | ${cell(d.why + (s.stops[id]?.let { "; stopped early: $it" } ?: ""))} |")
        }
        val obs = observedEffects(s)
        if (obs.isNotEmpty()) {
            l()
            l("Recorded, not scored (they moved no decision): mean paired effect per tested setting, + = better, (n) = pairs:")
            l()
            val ids2 = Metrics.observed.filter { m -> obs.values.any { m.id in it } }
            l("| id | " + ids2.joinToString(" | ") { "`${it.id}`" } + " |"); l("| :- |" + ids2.joinToString("") { " -: |" })
            for ((id, per) in obs) l("| `$id` | " + ids2.joinToString(" | ") { m -> per[m.id]?.let { (g, n) -> "${pct(exp(g) - 1)} ($n)" } ?: "-" } + " |")
        }
        l()
        l("What each tested setting changes (engine preference names are GeckoView ${s.engineVersion}'s; `s:` keys are app settings):")
        l()
        for (id in s.arms.filter { it in s.decisions }) {
            val e = Catalog.byId(id) ?: continue
            l("- `$id`: " + e.changes.joinToString(", ") { c -> testedText(c, s.defaults) } + ". " + cell(e.why))
        }
        l()
        l("## 3. The tablet during the run")
        l()
        val nulls = Judge.nullPairs(s)
        l("- Wobble between two starts with the SAME settings (null pairs: each inner baseline start against the baselines around it): ${nulls.size} pairs, sd ${if (nulls.size >= 2) Judge.pct(exp(Stats.stdev(nulls)) - 1) else "unknown"}.")
        val base = s.baselineSamples
        l("- Baseline starts (the owner's own settings): ${base.size}. Per metric: median, lowest, highest:")
        l()
        l("| metric | median | lowest | highest | what it is |"); l("| :- | -: | -: | -: | :- |")
        for ((id, help) in metricHelp) {
            val v = base.mapNotNull { it.values[id] }.filter { !it.isNaN() }
            if (v.isEmpty()) continue
            l("| `$id` | ${f1(Stats.median(v))} | ${f1(v.min())} | ${f1(v.max())} | ${cell(help)} |")
        }
        val all = s.samples.values.filter { it.ok }
        val ctxKeys = all.flatMap { it.values.keys }.filter { it.startsWith("ctx_") }.toSortedSet()
        if (ctxKeys.isNotEmpty()) {
            l()
            l("Context of every measured start (`ctx_*` in the JSON; never scored): lowest, median, highest over all ${all.size} starts:")
            l()
            l("| context | lowest | median | highest |"); l("| :- | -: | -: | -: |")
            for (k in ctxKeys) { val v = all.mapNotNull { it.values[k] }; if (v.isNotEmpty()) l("| `$k` | ${f1(v.min())} | ${f1(Stats.median(v))} | ${f1(v.max())} |") }
        }
        l()
        l("Device: " + device.entries.joinToString(", ") { "${it.key}=${cell(it.value)}" })
        if (s.defaults.isNotEmpty()) {
            l()
            l("What the RUNNING engine reported at the first start for every name the catalog can change (read through GeckoPreferenceController; an arm whose change equals this is skipped):")
            l()
            for ((k, v) in s.defaults.toSortedMap()) l("- `$k` = `${cell(v)}`")
        }
        val answers = s.answers
        if (answers.isNotEmpty()) {
            l()
            l("Owner's answers to \"is any text cut off, missing or covered?\" (true = looks right; `sham:N` = asked after a start with the owner's OWN settings, a false-alarm check; the screen never named the setting):")
            l()
            for ((k, v) in answers.toSortedMap()) l("- `$k` = $v")
        }
        for ((title, body) in sections) { l(); l("## " + cell(title)); l(); l(Scrub.text(body)) }
        l()
        l("## 4. How the numbers were made (so you can judge them)")
        l()
        l("- One sample = one engine START: the app restarts its process into the configuration, loads a warm-up page (not measured), then runs the suite once (js, layout, anim, scroll, input, compat, WebGL). Pages are served by the app on 127.0.0.1 (no network; every page and module `Cache-Control: no-store`, except cache.html's resources, cacheable on purpose under an address new for every start).")
        l("- Daily-browsing pages (app, cache, feed, ramp) run on EVERY start, AFTER the suite pages and after memory, processor time and the context (`ctx_*`) are read, so they never tilt the memory guard. Since catalog 4 seven of their numbers are scored (see the weights below); the rest are recorded only. `daily_s` / `daily_cpu_ms` = their time and processor cost. A start whose daily pages failed is scored on the suite numbers alone.")
        l("- Plan: an opening baseline start, then rounds: the tested settings in a seeded shuffle with a baseline start after every second one and at the end. A tested start is compared with the baseline starts before and after it, interpolated by time in log space (drift cancels).")
        l("- Pair number d = weighted mean of the per-metric log gains (weights for priority ${s.priority.name}: " + s.metrics.joinToString(", ") { "`${it.id}` ${String.format(java.util.Locale.US, "%.2f", it.weight)}" } + ").")
        l("- Per setting: mean of d, t interval with the spread floored at ${Judge.D_FLOOR} and at 0.75 x the null-pair sd. Kept in the screening only if: Holm-corrected (family alpha ${Judge.ALPHA}, one-sided) AND gain >= ${(Judge.MEW * 100).toInt()} % AND >= ${Judge.MIN_PAIRS_ACCEPT} starts AND (a drawing setting) the owner said the page looks right. Early stop: p < ${Judge.EARLY_P}; futility: 95 % upper bound under ${(Judge.MEW * 100).toInt()} %.")
        l("- Guards that reject whatever the score: a feature test that passed fails, WebGL stops, memory over the setting's limit, one metric > ${(Judge.MAX_SINGLE_LOSS * 100).toInt()} % worse in every start, a start that died, a setting that did not reach the engine.")
        l("- The winners together are then measured again on FRESH starts (3 pairs) and applied only if better again (one-sided p < ${Judge.CONFIRM_P}); the number quoted is that confirmation, not the screening (winner's curse). If the set fails, the best single setting gets its own confirmation.")
        l("- Known limits: the panel (about 66.3 Hz) caps the fps metrics, so a setting can show a loss there but hardly a gain; input events are synthetic; nothing here measures the network, the hotspot, real sites, signed-in apps or Back/forward caching; page video is not measured (Kestrel's own player has its own lab when it runs).")
        l()
        l("## 5. Where to change things (repository tjshea90/Browser)")
        l()
        l("- `geckoapp/src/main/assets/gecko-prefs.txt`: the engine preferences Kestrel G pins for this tablet (YAML of GeckoView's runtime settings).")
        l("- `core/src/main/kotlin/app/kestrel/core/optimizer/Catalog.kt`: Auto-tune's tested settings (a change needs `Catalog.VERSION` + the fingerprint pin in `OptimizerPartsTest`; names must exist in the pinned engine, `tools/check-gecko-prefs.sh`).")
        l("- `core/.../optimizer/Judge.kt`, `Machine.kt`: the statistics and the run; `geckoapp/.../optimizer/OptimizerRunner.kt` and `geckoapp/src/main/assets/bench/*.html`: what is measured.")
        l("- `research/AUTOTUNE_V2_VERIFICATION.md`: what earlier reviews claimed and what was verified; `research/OPTIMIZER.md`: the first version and the real runs.")
        l()
        l("## 6. Questions for the reviewer")
        l()
        l("1. Which kept or nearly-kept settings should become Kestrel's default in `gecko-prefs.txt`, and which should be retired from the catalog? Use the ranges and MDEs, not only the gains.")
        l("2. Does the context table (heat, clocks, battery temperature, free memory) explain any outlier or a trend over the run?")
        l("3. Which settings were not testable (FAILED, skipped, too few starts) and why? What would make them testable?")
        l("4. Which engine preferences NOT in the catalog are worth a test on this hardware? Give the exact GeckoView ${s.engineVersion} name, the value, why, and how a benchmark page would show its effect.")
        l("5. Is a benchmark page or metric misleading on this device (for example a cap, a synthetic input path)? Propose a concrete change.")
        l()
        l("## 7. Ready prompt")
        l()
        l("```")
        l("You are reviewing an Auto-tune run of Kestrel G (GeckoView ${s.engineVersion}) on a MediaTek MT8168B tablet with Android 10 Go and 2 GB RAM. Attached: this brief and the run's JSON")
        l("(kind kestrel-autotune, version 2). Do not assume any claim is right: check it against the numbers. Answer the five questions of section 6, quote the numbers you rely on,")
        l("separate what the data proves from what you suspect, and give each proposed change as an exact preference name and value or an exact file and edit.")
        l("```")
        l()
        l("Privacy: this file holds only device facts and benchmark numbers from the app's own test pages. No address, title or text of any page the owner visited, no cookie, account, history or search term exists in a run; private tabs block a run entirely.")
    }
}
