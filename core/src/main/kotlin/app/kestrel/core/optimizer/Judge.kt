package app.kestrel.core.optimizer

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.sqrt

/**
 * ATV2c (research/AUTOTUNE_V2_VERIFICATION.md section 4): the small statistics Auto-tune v2 needs, written out so the JVM tests can check them (no library: `:core` is pure Kotlin).
 * Student's t distribution through the regularized incomplete beta function (Numerical Recipes 6.4), its quantiles by bisection, and Holm's step-down correction.
 */
object StatsV2 {
    fun mean(xs: List<Double>): Double = if (xs.isEmpty()) 0.0 else xs.sum() / xs.size

    private val cof = doubleArrayOf(76.18009172947146, -86.50532032941677, 24.01409824083091, -1.231739572450155, 0.1208650973866179e-2, -0.5395239384953e-5)
    private fun lnGamma(x: Double): Double {
        var y = x
        val t = x + 5.5
        val tmp = t - (x + 0.5) * ln(t)
        var ser = 1.000000000190015
        for (c in cof) { y += 1.0; ser += c / y }
        return -tmp + ln(2.5066282746310005 * ser / x)
    }

    private fun betaCf(a: Double, b: Double, x: Double): Double {
        val fpMin = 1e-300
        val qab = a + b; val qap = a + 1.0; val qam = a - 1.0
        var c = 1.0
        var d = 1.0 - qab * x / qap
        if (abs(d) < fpMin) d = fpMin
        d = 1.0 / d
        var h = d
        for (m in 1..300) {
            val m2 = 2.0 * m
            var aa = m * (b - m) * x / ((qam + m2) * (a + m2))
            d = 1.0 + aa * d; if (abs(d) < fpMin) d = fpMin
            c = 1.0 + aa / c; if (abs(c) < fpMin) c = fpMin
            d = 1.0 / d; h *= d * c
            aa = -(a + m) * (qab + m) * x / ((a + m2) * (qap + m2))
            d = 1.0 + aa * d; if (abs(d) < fpMin) d = fpMin
            c = 1.0 + aa / c; if (abs(c) < fpMin) c = fpMin
            d = 1.0 / d
            val del = d * c
            h *= del
            if (abs(del - 1.0) < 3e-14) break
        }
        return h
    }

    /** The regularized incomplete beta function I_x(a, b). */
    fun betaI(a: Double, b: Double, x: Double): Double {
        if (x <= 0.0) return 0.0
        if (x >= 1.0) return 1.0
        val bt = exp(lnGamma(a + b) - lnGamma(a) - lnGamma(b) + a * ln(x) + b * ln(1.0 - x))
        return if (x < (a + 1.0) / (a + b + 2.0)) bt * betaCf(a, b, x) / a else 1.0 - bt * betaCf(b, a, 1.0 - x) / b
    }

    /** P(T <= t) for Student's t with [df] degrees of freedom. */
    fun tCdf(t: Double, df: Double): Double {
        if (t.isNaN()) return Double.NaN
        if (t.isInfinite()) return if (t > 0) 1.0 else 0.0
        val tail = 0.5 * betaI(df / 2.0, 0.5, df / (df + t * t))
        return if (t >= 0) 1.0 - tail else tail
    }

    /** The t with P(T <= t) = [p]. */
    fun tQuantile(p: Double, df: Double): Double {
        var lo = -1e4; var hi = 1e4
        repeat(200) { val mid = (lo + hi) / 2; if (tCdf(mid, df) < p) lo = mid else hi = mid }
        return (lo + hi) / 2
    }

    /** Holm's step-down: the ids whose (one-sided) p-values stay significant at family level [alpha] across ALL of [p]. Ties are broken by id so the answer never depends on map order. */
    fun holm(p: Map<String, Double>, alpha: Double): Set<String> {
        val sorted = p.entries.sortedWith(compareBy<Map.Entry<String, Double>> { it.value }.thenBy { it.key })
        val m = sorted.size
        val out = LinkedHashSet<String>()
        for ((k, e) in sorted.withIndex()) { if (e.value <= alpha / (m - k)) out.add(e.key) else break }
        return out
    }
}

/** One start with a tested setting (or the confirmation set) compared with the baseline starts around it. [d] = weighted log gain (+ = better); [perMetric] the same per metric. */
class Paired(val slot: Int, val d: Double, val perMetric: Map<String, Double>)

/** What the pairs of one arm say. Everything in log units except [gain]/[loPct]/[hiPct]/[mdePct] (fractions: +0.05 = 5 % better). */
class Estimate(val n: Int, val mean: Double, val sd: Double, val sEff: Double, val se: Double, val p: Double, val lo: Double, val hi: Double, val lo99: Double, val hi99: Double, val mde: Double) {
    val gain: Double get() = exp(mean) - 1.0
    val loPct: Double get() = exp(lo) - 1.0
    val hiPct: Double get() = exp(hi) - 1.0
    val mdePct: Double get() = exp(mde) - 1.0
}

/**
 * ATV2c: how v2 turns starts into verdicts. The unit is one engine start; a start with a tested setting is paired with the baseline starts right before and after it (interpolated by time in log space, so
 * a tablet that warms up or slows down over the hour cancels out); the pair's number is the weighted log gain over the scored metrics.
 */
object Judge {
    /** The minimum worthwhile effect: a change that is less than 2 % better is not worth changing a setting for. */
    const val MEW = 0.02
    val MEW_LOG: Double = ln(1.0 + MEW)
    /** The spread of pair numbers never counts as less than this (three pairs can agree by luck). */
    const val D_FLOOR = 0.012
    const val ALPHA = 0.05
    /** Early stop as a clear win (one-sided p): strict, because the final Holm still counts the arm. */
    const val EARLY_P = 0.005
    /** Confirmation on fresh starts: kept when better with one-sided p under this. */
    const val CONFIRM_P = 0.10
    const val MAX_SINGLE_LOSS = 0.20
    const val MIN_PAIRS_ACCEPT = 3

    fun at(s: Sample): Double = s.values["at_s"] ?: 0.0

    /** Per-metric gain of [c] against the interpolation of [before] and [after] (either may be missing: then the other alone). Null = no usable baseline. */
    fun perMetric(metrics: List<Metric>, before: Sample?, after: Sample?, c: Sample): Map<String, Double>? {
        if (before == null && after == null) return null
        val w = if (before != null && after != null) { val span = at(after) - at(before); if (span > 0) ((at(c) - at(before)) / span).coerceIn(0.0, 1.0) else 0.5 } else if (before != null) 0.0 else 1.0
        val out = LinkedHashMap<String, Double>()
        for (m in metrics) {
            val cv = c.values[m.id] ?: continue
            val bv = before?.values?.get(m.id); val av = after?.values?.get(m.id)
            val g = when {
                bv != null && av != null -> (1 - w) * m.gain(bv, cv) + w * m.gain(av, cv)
                bv != null -> m.gain(bv, cv)
                av != null -> m.gain(av, cv)
                else -> continue
            }
            out[m.id] = g
        }
        return out.ifEmpty { null }
    }

    fun weighted(metrics: List<Metric>, per: Map<String, Double>): Double {
        val used = metrics.filter { it.id in per }
        val ws = used.sumOf { it.weight }
        return if (ws <= 0.0) 0.0 else used.sumOf { it.weight * per.getValue(it.id) } / ws
    }

    private fun okBase(s: RunState, j: Int) = s.slots[j].kind == SlotKind.BASE && s.samples[j]?.ok == true

    /** The ok baseline starts right before and right after slot [i] (never [i] itself). */
    fun neighbours(s: RunState, i: Int): kotlin.Pair<Int?, Int?> {
        var b: Int? = null; var a: Int? = null
        for (j in i - 1 downTo 0) if (okBase(s, j)) { b = j; break }
        for (j in i + 1 until s.slots.size) if (okBase(s, j)) { a = j; break }
        return b to a
    }

    fun paired(s: RunState, i: Int): Paired? {
        val c = s.samples[i]?.takeIf { it.ok } ?: return null
        val (b, a) = neighbours(s, i)
        val per = perMetric(s.metrics, b?.let { s.samples[it] }, a?.let { s.samples[it] }, c) ?: return null
        return Paired(i, weighted(s.metrics, per), per)
    }

    /** Pairs of an arm: only starts that have a baseline AFTER them too, so a pair is never judged on one side while the round is still running. */
    fun pairsFor(s: RunState, armId: String): List<Paired> = s.slots.indices.filter { s.slots[it].kind == SlotKind.ARM && s.slots[it].armId == armId && neighbours(s, it).second != null }.mapNotNull { paired(s, it) }

    fun pairsForSet(s: RunState, round: Int): List<Paired> = s.slots.indices.filter { s.slots[it].kind == SlotKind.SET && s.slots[it].round == round && neighbours(s, it).second != null }.mapNotNull { paired(s, it) }

    /** Null pairs: every inner baseline start against the baselines around it. What "no change at all" looks like on this tablet this run. */
    fun nullPairs(s: RunState): List<Double> = s.slots.indices.filter { okBase(s, it) }.mapNotNull { i -> val (b, a) = neighbours(s, i); if (b != null && a != null) paired(s, i)?.d else null }

    fun nullSd(s: RunState): Double = nullPairs(s).let { if (it.size >= 2) Stats.stdev(it) else 0.0 }

    fun estimate(ds: List<Double>, nullSd: Double): Estimate? {
        val n = ds.size
        if (n == 0) return null
        val mean = StatsV2.mean(ds)
        val sd = if (n >= 2) Stats.stdev(ds) else 0.0
        val sEff = max(max(sd, D_FLOOR), 0.75 * nullSd)
        val se = sEff / sqrt(n.toDouble())
        val df = max(1, n - 1).toDouble()
        val p = 1.0 - StatsV2.tCdf(mean / se, df)
        val q95 = StatsV2.tQuantile(0.975, df); val q99 = StatsV2.tQuantile(0.995, df)
        val mde = (StatsV2.tQuantile(0.95, df) + StatsV2.tQuantile(0.80, df)) * se
        return Estimate(n, mean, sd, sEff, se, p, mean - q95 * se, mean + q95 * se, mean - q99 * se, mean + q99 * se, mde)
    }

    /**
     * The guards: a feature test that passed before fails, WebGL stops, too much extra memory, or one scored metric worse by more than 20 % in EVERY pair. Null = no guard broken. [cand] are the start
     * samples of the arm (or set), [pairs] their pairs.
     */
    fun guard(s: RunState, cand: List<Sample>, pairs: List<Paired>, maxMemMb: Double): Decision? {
        val ok = cand.filter { it.ok }
        if (ok.size < 2) return null
        val base = s.slots.indices.filter { okBase(s, it) }.mapNotNull { s.samples[it] }
        if (base.isEmpty()) return null
        fun med(l: List<Sample>, id: String): Double? = l.mapNotNull { it.values[id] }.takeIf { it.isNotEmpty() }?.let { Stats.median(it) }
        val cb = med(base, Metrics.COMPAT); val cc = med(ok, Metrics.COMPAT)
        if (cb != null && cc != null && cc < cb) return Decision(Verdict.REJECT, 0.0, MEW, 0.0, "a feature test that passed before fails (${cc.toInt()} of ${cb.toInt()})", ok.size)
        val gb = med(base, Metrics.GL); val gc = med(ok, Metrics.GL)
        if (gb != null && gc != null && gc < gb) return Decision(Verdict.REJECT, 0.0, MEW, 0.0, "WebGL worked before and does not with this setting", ok.size)
        val mb = med(base, Metrics.MEM); val mc = med(ok, Metrics.MEM)
        if (mb != null && mc != null && mc - mb > maxMemMb) return Decision(Verdict.REJECT, 0.0, MEW, 0.0, "it uses ${(mc - mb).toInt()} MB more memory (limit ${maxMemMb.toInt()})", ok.size)
        if (pairs.size >= 2) {
            val worst = s.metrics.mapNotNull { m -> val l = pairs.mapNotNull { it.perMetric[m.id] }.map { 1.0 - exp(it) }; if (l.size == pairs.size) m to l.min() else null }.maxByOrNull { it.second }
            if (worst != null && worst.second > MAX_SINGLE_LOSS) return Decision(Verdict.REJECT, 0.0, MEW, 0.0, "it makes '${worst.first.label}' ${(worst.second * 100).toInt()} % worse in every start", ok.size)
        }
        return null
    }

    fun pct(x: Double): String = String.format(java.util.Locale.US, "%.1f %%", x * 100)
    fun signed(x: Double): String = (if (x >= 0) "+" else "") + pct(x)
}
