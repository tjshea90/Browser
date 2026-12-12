package app.kestrel.core.optimizer

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.sqrt

/** One pass of the whole benchmark suite: every number it produced. [ok] false = a page failed or timed out (its numbers are missing, the sample cannot be trusted). */
class Sample(val values: Map<String, Double>, val ok: Boolean = true, val note: String = "")

enum class Verdict { ACCEPT, REJECT, INCONCLUSIVE, FAILED }

/**
 * ATV2c: a verdict with the numbers behind it.
 * @param gain the fractional improvement the pairs show (+0.08 = 8 % better, whichever way each metric runs)
 * @param threshold the smallest change worth keeping ([Judge.MEW])
 * @param noise the spread of the pair numbers used (log units, never below [Judge.D_FLOOR])
 * @param n pairs (starts) behind it; [lo]..[hi] the 95 % range of the gain (fractions); [p] one-sided p-value of "better"; [mde] the smallest gain this many pairs could have shown (80 % power)
 */
class Decision(val verdict: Verdict, val gain: Double, val threshold: Double, val noise: Double, val why: String, val n: Int = 0, val lo: Double = Double.NaN, val hi: Double = Double.NaN, val p: Double = Double.NaN, val mde: Double = Double.NaN)

object Stats {
    fun stdev(xs: List<Double>): Double {
        if (xs.size < 2) return 0.0
        val m = xs.sum() / xs.size
        return sqrt(xs.sumOf { (it - m) * (it - m) } / (xs.size - 1))
    }
    fun median(xs: List<Double>): Double {
        if (xs.isEmpty()) return 0.0
        val s = xs.sorted(); val n = s.size
        return if (n % 2 == 1) s[n / 2] else (s[n / 2 - 1] + s[n / 2]) / 2.0
    }
    /** Median absolute deviation scaled to a standard deviation (1.4826), the noise measure that one odd sample cannot ruin. */
    fun madSigma(xs: List<Double>): Double {
        if (xs.size < 2) return 0.0
        val m = median(xs)
        return 1.4826 * median(xs.map { abs(it - m) })
    }
}
