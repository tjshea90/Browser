package app.kestrel.core.livediag

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CpuClocksTest {
    @Test fun aCpufreqFileIsOnePlainNumberInKilohertz() {
        assertEquals(1_500_000L, CpuClocks.parseKhz("1500000\n"))
        assertEquals(2_000_000L, CpuClocks.parseKhz(" 2000000 "))
        assertNull(CpuClocks.parseKhz(null)); assertNull(CpuClocks.parseKhz("")); assertNull(CpuClocks.parseKhz("\n"))
        assertNull("not a number", CpuClocks.parseKhz("performance"))
        assertNull("zero is not a clock", CpuClocks.parseKhz("0"))
        assertNull("too long to be a clock", CpuClocks.parseKhz("123456789012"))
        assertNull("a minus sign", CpuClocks.parseKhz("-5"))
    }

    @Test fun theBusyLineSaysTheClockOfEveryCoreAndTheTopClock() {
        assertEquals(" | clocks 1500/1500/1500/1500 of 2000 MHz", CpuClocks.line(listOf(1_500_000L, 1_500_000L, 1_500_000L, 1_500_000L), 2_000_000L))
        assertEquals("a core that cannot be read is a question mark", " | clocks 1500/?/600/1500 of 2000 MHz", CpuClocks.line(listOf(1_500_000L, null, 600_000L, 1_500_000L), 2_000_000L))
        assertEquals("the top clock may be unknown", " | clocks 1500/1500 MHz", CpuClocks.line(listOf(1_500_000L, 1_500_000L), null))
    }

    @Test fun whenNothingCanBeReadTheLineSaysSoInsteadOfPrintingQuestionMarks() {
        assertEquals(" | clocks unreadable", CpuClocks.line(listOf(null, null, null, null), 2_000_000L))
        assertEquals(" | clocks unreadable", CpuClocks.line(emptyList(), null))
    }
}
