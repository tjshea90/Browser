package app.kestrel.core.diag

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CheckSpreadTest {
    @Test fun middleAnd95thBuckets() {
        val s = CheckSpread.describe("60,30,5,3,1,1,0")
        assertTrue(s, s.startsWith("check times: 60 / 30 / 5 / 3 / 1 / 1 / 0 under"))
        assertTrue(s, s.contains("half of the checks took under 50 us"))
        assertTrue(s, s.contains("95 in 100 took under 250 us"))
    }

    @Test fun slowTail() {
        assertTrue(CheckSpread.describe("0,0,0,0,0,1,9").endsWith("95 in 100 took over 2000 us"))
    }

    @Test fun nothingUsable() {
        assertEquals("", CheckSpread.describe(""))
        assertEquals("", CheckSpread.describe("1,2,3"))
        assertEquals("", CheckSpread.describe("0,0,0,0,0,0,0"))
        assertEquals("", CheckSpread.describe("a,0,0,0,0,0,0"))
    }
}
