package app.kestrel.browser.diag

import android.net.TrafficStats
import android.os.Process
import android.os.SystemClock
import app.kestrel.core.mem.AwayLedger as Ledger

/**
 * AUD1c: the Android side of the sleep measurement (core [Ledger] holds the arithmetic). [left] is called from the activity's onStop, [returned] from onStart; between them the CPU time of the app's MAIN
 * process ([Process.getElapsedCpuTime]; AUD3, Gemini F7: the engine's page process cannot be read on Android 10, `/proc` hides it, so its work is seen only in the network bytes) and the network bytes of every
 * process of the app's uid, the page process included ([TrafficStats]), are read twice. Two reads of a few
 * counters: no thread, no timer, nothing runs while the app is away. Never used for a private tab's address (only numbers are kept).
 */
object AwayLedger {
    private val ledger = Ledger()
    private var leftAt = 0L
    private var cpuAtLeft = 0L
    private var netAtLeft = Ledger.UNKNOWN

    private fun net(): Long {
        val uid = Process.myUid()
        val rx = TrafficStats.getUidRxBytes(uid); val tx = TrafficStats.getUidTxBytes(uid)
        return if (rx < 0 || tx < 0) Ledger.UNKNOWN else rx + tx          // TrafficStats.UNSUPPORTED is -1
    }

    @Synchronized fun left() {
        try { leftAt = SystemClock.elapsedRealtime(); cpuAtLeft = Process.getElapsedCpuTime(); netAtLeft = net() } catch (e: Throwable) { leftAt = 0L }
    }

    @Synchronized fun returned() {
        if (leftAt == 0L) return
        try {
            val away = SystemClock.elapsedRealtime() - leftAt
            leftAt = 0L
            val cpu = Process.getElapsedCpuTime() - cpuAtLeft
            val n = net(); val net = if (n == Ledger.UNKNOWN || netAtLeft == Ledger.UNKNOWN) Ledger.UNKNOWN else (n - netAtLeft).coerceAtLeast(0L)
            ledger.record(away, if (cpu >= 0) cpu else Ledger.UNKNOWN, net)
            if (away >= Ledger.MIN_AWAY_MS) Health.log("life", "away-ledger", ledger.lastNote)
        } catch (e: Throwable) { leftAt = 0L }
    }

    @Synchronized fun line(): String = ledger.line()
    @Synchronized fun numbers(): Map<String, Long> = ledger.numbers()
}
