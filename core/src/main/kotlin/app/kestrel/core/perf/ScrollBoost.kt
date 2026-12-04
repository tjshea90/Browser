package app.kestrel.core.perf

/**
 * YL2 (owner 2026-12-03: "if anything has been learned since the last kestrel browser update which can improve the browser in any way, implement it";
 * research/YTLITE_SAME_TABLET_2026-12-03.md sections 8 to 10).
 *
 * WHAT WAS LEARNED (YT Lite, the same tablet): the four Cortex-A53 cores share ONE clock, and the governor raises it only after the load has been there for a while, so a scroll that starts from a quiet tablet starts
 * at the lowest clock. YT Lite's fast flicks missed 7.8 % of the screen updates at the clock the tablet chose (about 1230 MHz on average) and 2.5 % while one lowest-priority thread kept the clock at the top (2001 MHz).
 * NOT measured with a finger (a real finger may get the maker's own touch boost, which a program-driven scroll never gets) and NOT measured in a browser (Firefox scrolls on its own threads).
 *
 * WHAT THE BROWSER DOES: (1) always: two clock readings per scroll start (at the first move and 300 ms later; at most one scroll in 4 s, 80 a run) go into the diagnostics ([ScrollClockStats]), split by whether the experiment was on,
 * so the next upload says whether the clock lags at the start of a scroll on this tablet in this browser; (2) only when the person turns the experiment ON: [ScrollBoostRule] decides when one lowest-priority thread runs.
 */
object ScrollBoostRule {
    /** After a finger that dragged lets go the page keeps gliding: the boost stays this long (the same 1.5 s the neon glow waits). */
    const val FLING_MS = 1_500L

    /** One boost never runs longer than this: a finger held on the glass, or a flag that was never cleared, cannot keep a core spinning. */
    const val CAP_MS = 40_000L

    /** How often the spinning thread asks whether Android's battery saver or the heat forbids it (a call to another process: never on the screen thread). */
    const val ASK_MS = 2_000L

    /** From this thermal status (PowerManager.THERMAL_STATUS_MODERATE) on, the tablet is warm enough that the boost is not run. */
    const val THERMAL_STOP = 2

    /** Should the thread run NOW? [since] = when this boost began (0 = no scroll in progress), [lastActive] = the last drag move or the moment the finger lifted, [constrained] = battery saver or heat. */
    fun wanted(enabled: Boolean, now: Long, since: Long, fingerDown: Boolean, lastActive: Long, constrained: Boolean): Boolean {
        if (!enabled || constrained || since <= 0L) return false
        if (now - since >= CAP_MS) return false
        return fingerDown || now - lastActive <= FLING_MS
    }

    fun constrained(powerSave: Boolean, thermalStatus: Int): Boolean = powerSave || thermalStatus >= THERMAL_STOP
}

/**
 * The clock readings at scroll starts, kept as sums (no list grows): per group (the experiment off / on) how many scrolls, the sum of the clock at the first move and 300 ms later, and how many started under 60 % of
 * the top clock. Words and numbers for the Health line and the upload; every number is a plain MHz or a count. Not thread-safe: the caller holds a lock.
 */
class ScrollClockStats {
    class Group {
        var n = 0
        var startKhz = 0L
        var laterKhz = 0L
        var slowStarts = 0

        fun startMhz(): Long = if (n == 0) 0L else startKhz / n / 1000
        fun laterMhz(): Long = if (n == 0) 0L else laterKhz / n / 1000
    }

    val off = Group()
    val on = Group()
    var topKhz = 0L
        private set

    fun total(): Int = off.n + on.n

    /** One scroll: the fastest core's clock at the first move and 300 ms later, and the chip's top clock (all kHz). Readings that make no sense (zero, above the top clock by half) are dropped. */
    fun add(boost: Boolean, startKhz: Long, laterKhz: Long, top: Long): Boolean {
        if (startKhz <= 0L || laterKhz <= 0L || top <= 0L || startKhz > top + top / 2 || laterKhz > top + top / 2) return false
        val g = if (boost) on else off
        g.n++; g.startKhz += startKhz; g.laterKhz += laterKhz
        if (startKhz * 100 < top * SLOW_PCT) g.slowStarts++
        if (top > topKhz) topKhz = top
        return true
    }

    /** The numbers that ride in an upload (device facts): MHz, counts. Empty groups write nothing. */
    fun numbers(): Map<String, Long> {
        val out = LinkedHashMap<String, Long>()
        if (off.n > 0) { out["scrollClkN"] = off.n.toLong(); out["scrollClkStart"] = off.startMhz(); out["scrollClkLater"] = off.laterMhz(); out["scrollClkSlow"] = off.slowStarts.toLong() }
        if (on.n > 0) { out["scrollClkOnN"] = on.n.toLong(); out["scrollClkOnStart"] = on.startMhz(); out["scrollClkOnLater"] = on.laterMhz(); out["scrollClkOnSlow"] = on.slowStarts.toLong() }
        if (topKhz > 0L) out["scrollClkTop"] = topKhz / 1000
        return out
    }

    /** One line for Diagnostics and the uploads, plain words. Says only what was read. */
    fun line(): String {
        if (total() == 0) return "no scroll start was read yet"
        fun part(name: String, g: Group): String = if (g.n == 0) "" else
            "$name: ${g.n} scroll${if (g.n == 1) "" else "s"}, the clock at the first move ${g.startMhz()} MHz on average (${g.slowStarts} of them under $SLOW_PCT % of the top clock), 300 ms later ${g.laterMhz()} MHz"
        return listOf(part("experiment off", off), part("experiment on", on)).filter { it.isNotEmpty() }.joinToString("; ") + (if (topKhz > 0L) "; the chip's top clock is ${topKhz / 1000} MHz" else "")
    }

    companion object {
        /** A scroll that starts under this share of the top clock counts as a slow start. */
        const val SLOW_PCT = 60
    }
}
