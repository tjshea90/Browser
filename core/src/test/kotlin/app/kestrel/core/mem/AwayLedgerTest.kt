package app.kestrel.core.mem

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AwayLedgerTest {
    private val min = 60_000L

    @Test fun aQuietHourIsQuiet() {
        val l = AwayLedger()
        l.record(60 * min, cpuDeltaMs = 20_000, netDeltaBytes = 400_000)      // 333 ms a minute, 6.7 KB a minute
        assertEquals(1, l.absences); assertEquals(0, l.busy)
        assertTrue(l.lastNote.endsWith("quiet"))
        assertEquals(333L, l.worstCpuPerMin)
    }

    @Test fun aChattyHeldPageIsCountedBusy() {
        val l = AwayLedger()
        l.record(10 * min, cpuDeltaMs = 60_000, netDeltaBytes = 100_000)       // 6000 ms a minute = 10 % of a core
        assertEquals(1, l.busy); assertTrue(l.lastNote.endsWith("BUSY"))
        val n = AwayLedger()
        n.record(10 * min, cpuDeltaMs = 1_000, netDeltaBytes = 5_000_000)      // 500 KB a minute
        assertEquals(1, n.busy)
    }

    @Test fun anAbsenceUnder30SecondsSaysNothingAboutSleep() {
        val l = AwayLedger()
        l.record(29_000, 5_000, 900_000)
        assertEquals(0, l.absences); assertEquals(0L, l.awayMs)
        assertTrue(l.line().contains("no absence"))
    }

    @Test fun anUnknownReadingIsNotCountedAsZeroWork() {
        val l = AwayLedger()
        l.record(5 * min, AwayLedger.UNKNOWN, AwayLedger.UNKNOWN)
        assertEquals(1, l.absences); assertEquals(0L, l.cpuMs); assertEquals(0L, l.netBytes); assertEquals(0, l.busy)
        assertTrue(l.lastNote.contains("cpu unknown") && l.lastNote.contains("network unknown"))
    }

    @Test fun totalsAndTheWorstAbsenceAddUp() {
        val l = AwayLedger()
        l.record(10 * min, 6_000, 600_000); l.record(20 * min, 40_000, 200_000)
        assertEquals(2, l.absences); assertEquals(30 * min, l.awayMs); assertEquals(46_000L, l.cpuMs); assertEquals(800_000L, l.netBytes)
        assertEquals(2_000L, l.worstCpuPerMin); assertEquals(60_000L, l.worstNetPerMin)
        assertEquals(1, l.busy)        // 2000 ms a minute is over the 1800 line; 60 KB a minute is not
        val n = l.numbers()
        assertEquals(2L, n["awayAbsences"]); assertEquals(800L, n["awayNetKb"]); assertEquals(1L, n["awayBusy"])
        assertFalse("nothing in the numbers names a site", n.keys.any { it.contains("host") || it.contains("url") })
    }
}
