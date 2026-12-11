package app.kestrel.core.diag

/**
 * AUD9 A2: how the extension's blocking checks spread over time buckets (the `hg` field of its stats message: seven counts for under 50, 100, 250, 500, 1000 and 2000 microseconds,
 * and over 2000), told for Diagnostics with the bucket that holds the middle check and the one that holds the 95th in a hundred. Numbers only; nothing is decided from it here.
 */
object CheckSpread {
    private val EDGES = intArrayOf(50, 100, 250, 500, 1000, 2000)

    /** Empty when [hg] is not seven whole numbers or holds no check. */
    fun describe(hg: String): String {
        val n = hg.split(',').map { it.trim().toLongOrNull() ?: return "" }
        if (n.size != 7 || n.any { it < 0 }) return ""
        val total = n.sum()
        if (total <= 0L) return ""
        return "check times: " + n.joinToString(" / ") + " under 50 / 100 / 250 / 500 / 1000 / 2000 us and over; half of the checks took " + bucket(n, total, 50) + ", 95 in 100 took " + bucket(n, total, 95)
    }

    private fun bucket(n: List<Long>, total: Long, pct: Int): String {
        var seen = 0L
        for (i in n.indices) {
            seen += n[i]
            if (seen * 100 >= total * pct) return if (i < EDGES.size) "under ${EDGES[i]} us" else "over 2000 us"
        }
        return "over 2000 us"
    }
}
