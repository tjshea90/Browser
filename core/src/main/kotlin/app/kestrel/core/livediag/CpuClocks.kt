package app.kestrel.core.livediag

/**
 * YL1c (2026-12-03): what the four Cortex-A53 cores were RUNNING AT while a process was busy.
 *
 * Why: the owner's heaviest page (claude.ai) keeps the page process's main thread 99-100 % busy for the whole 20 s of a load
 * (research/PROFILE_CLAUDE_AI.md). Two very different causes look the same from outside: a slow chip (the cores already run
 * at their top clock, nothing to tune) or a held-back one (the governor or the heat keeps them low, something to tune or to
 * explain). Until now nothing in the uploads said which. The "cpu busy" line gets the clocks appended, so the digest can say it.
 *
 * Numbers only: a clock in MHz per core and the chip's top clock. A file the tablet does not let an app read gives "?",
 * and when no file can be read at all the line says "clocks unreadable", so the digest can tell "not readable" from "not asked".
 */
object CpuClocks {
    /** The contents of one cpufreq file in kHz ("1500000\n"), or null when it is missing, empty or not a plain positive number. */
    fun parseKhz(text: String?): Long? {
        val t = text?.trim() ?: return null
        if (t.isEmpty() || t.length > 10 || !t.all { it in '0'..'9' }) return null
        val v = t.toLongOrNull() ?: return null
        return if (v in 1..9_999_999) v else null
    }

    /** The part appended to a "cpu busy" line: " | clocks 1500/1500/?/1500 of 2000 MHz", or " | clocks unreadable" when no core could be read. */
    fun line(curKhz: List<Long?>, maxKhz: Long?): String {
        if (curKhz.isEmpty() || curKhz.all { it == null }) return " | clocks unreadable"
        val cur = curKhz.joinToString("/") { if (it == null) "?" else (it / 1000).toString() }
        return " | clocks " + cur + (if (maxKhz != null) " of " + (maxKhz / 1000) else "") + " MHz"
    }
}
