package app.kestrel.core.mem

/**
 * AUD1c (owner 2026-12-11: "make sure kestrel properly sleeps when it is not in use and does not waste cpu ram or battery when not in use"). The app now measures its own sleep, so a leak shows in the numbers
 * instead of in a guess: for every absence of the screen (the app left, then back) the Android side reads the CPU time of the app's MAIN process and the network bytes of the whole app (the engine's page process included) at the
 * leave and at the return and hands the differences to this ledger. A short absence (under [MIN_AWAY_MS]) says nothing about sleep and is not counted.
 *
 * Verdicts are first guesses to be tuned from real uploads: a held page is allowed some work (its throttled timers, a chat socket), so "busy" starts at 3 % of ONE core or 300 KB a minute.
 */
class AwayLedger {
    companion object {
        const val MIN_AWAY_MS = 30_000L
        /** CPU milliseconds per minute away above which an absence counts as busy (1800 ms a minute = 3 % of one core). */
        const val BUSY_CPU_MS_PER_MIN = 1_800L
        /** Network bytes per minute away above which an absence counts as busy. */
        const val BUSY_NET_BYTES_PER_MIN = 300_000L
        /** A reading the system could not give (TrafficStats says -1). */
        const val UNKNOWN = -1L
    }

    var absences = 0; private set
    var awayMs = 0L; private set
    var cpuMs = 0L; private set
    var netBytes = 0L; private set
    var busy = 0; private set
    var worstCpuPerMin = 0L; private set
    var worstNetPerMin = 0L; private set
    var lastNote = "no absence of 30 s or more yet"; private set

    /** Adds one absence. [cpuDeltaMs] and [netDeltaBytes] may be [UNKNOWN] (not counted, but the absence is). */
    fun record(awayMs: Long, cpuDeltaMs: Long, netDeltaBytes: Long) {
        if (awayMs < MIN_AWAY_MS) return
        absences++
        this.awayMs += awayMs
        val minutes = awayMs / 60_000.0
        val cpuPerMin = if (cpuDeltaMs >= 0) (cpuDeltaMs / minutes).toLong() else UNKNOWN
        val netPerMin = if (netDeltaBytes >= 0) (netDeltaBytes / minutes).toLong() else UNKNOWN
        if (cpuDeltaMs >= 0) { cpuMs += cpuDeltaMs; if (cpuPerMin > worstCpuPerMin) worstCpuPerMin = cpuPerMin }
        if (netDeltaBytes >= 0) { netBytes += netDeltaBytes; if (netPerMin > worstNetPerMin) worstNetPerMin = netPerMin }
        val isBusy = cpuPerMin > BUSY_CPU_MS_PER_MIN || netPerMin > BUSY_NET_BYTES_PER_MIN
        if (isBusy) busy++
        lastNote = (awayMs / 1000).toString() + " s away: main-process cpu " + (if (cpuDeltaMs >= 0) "$cpuDeltaMs ms ($cpuPerMin ms a minute)" else "unknown") +
            ", network " + (if (netDeltaBytes >= 0) "${netDeltaBytes / 1000} KB (${netPerMin / 1000} KB a minute)" else "unknown") + (if (isBusy) " -> BUSY" else " -> quiet")
    }

    /** One line for the Diagnostics screen. */
    fun line(): String =
        if (absences == 0) "Sleep while away (AUD1c): $lastNote"
        else "Sleep while away (AUD1c): $absences absence(s) of 30 s or more, ${awayMs / 60_000} min in all; the main process's own cpu ${cpuMs} ms in them (the page process cannot be read on Android 10: its work shows only as network, see research/DIAG_2026-11-27.md) (${if (awayMs > 0) cpuMs * 60_000L / awayMs else 0} ms a minute, worst ${worstCpuPerMin}), " +
            "network ${netBytes / 1000} KB (${if (awayMs > 0) netBytes * 60_000L / awayMs / 1000 else 0} KB a minute, worst ${worstNetPerMin / 1000}); busy absences $busy (above ${BUSY_CPU_MS_PER_MIN} ms cpu or ${BUSY_NET_BYTES_PER_MIN / 1000} KB a minute); last: $lastNote"

    /** The numbers for the live diagnostics upload (counts and totals only: nothing names a site). */
    fun numbers(): Map<String, Long> = mapOf(
        "awayAbsences" to absences.toLong(), "awayMs" to awayMs, "awayCpuMs" to cpuMs, "awayNetKb" to netBytes / 1000,
        "awayBusy" to busy.toLong(), "awayWorstCpuPerMin" to worstCpuPerMin, "awayWorstNetKbPerMin" to worstNetPerMin / 1000,
    )
}
