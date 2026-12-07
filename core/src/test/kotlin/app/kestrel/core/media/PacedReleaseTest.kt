package app.kestrel.core.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** YL3: the arithmetic of the paced release, ported with its test from YT Lite 1.15.0 (the thread and the codec are only seen on the tablet). */
class PacedReleaseTest {
    private val ms = 1_000_000L

    @Test fun theMomentIsRoundedToTheNearestMillisecond() {
        assertEquals(1_028L, PacedRelease.uptimeAt(1_000L, 28_300_000L))
        assertEquals(1_029L, PacedRelease.uptimeAt(1_000L, 28_500_000L))
    }

    @Test fun atMostAFewPicturesAreHeldAtOnce() {
        assertEquals(4, PacedRelease.MAX_HELD)
    }

    @Test fun aPictureIsHeldUntilTheLeadBeforeItsTime() {
        // handed over 45 ms before its time, lead 32 ms: held 13 ms
        assertEquals(13 * ms, PacedRelease.holdForLeadNs(targetNs = 1_000 * ms + 45 * ms, nowNs = 1_000 * ms, leadNs = 32 * ms))
        // 40 ms before its time: 8 ms
        assertEquals(8 * ms, PacedRelease.holdForLeadNs(targetNs = 1_000 * ms + 40 * ms, nowNs = 1_000 * ms, leadNs = 32 * ms))
        assertEquals(32 * ms, PacedRelease.LEAD_NS)
    }

    @Test fun aPictureThatIsAlreadyCloseEnoughGoesAtOnce() {
        assertNull(PacedRelease.holdForLeadNs(targetNs = 1_000 * ms + 33 * ms, nowNs = 1_000 * ms, leadNs = 32 * ms))     // 1 ms to hold: not worth it
        assertNull(PacedRelease.holdForLeadNs(targetNs = 1_000 * ms + 20 * ms, nowNs = 1_000 * ms, leadNs = 32 * ms))     // closer than the lead already
        assertNull(PacedRelease.holdForLeadNs(targetNs = 900 * ms, nowNs = 1_000 * ms, leadNs = 32 * ms))                 // late
        assertNull("no lead, no hold", PacedRelease.holdForLeadNs(targetNs = 2_000 * ms, nowNs = 1_000 * ms, leadNs = 0))
        assertNull(PacedRelease.holdForLeadNs(targetNs = 2_000 * ms, nowNs = 1_000 * ms, leadNs = -1))
    }

    @Test fun everyPictureGoesTheSameDistanceBeforeItsTimeWhateverItsEarlyRelease() {
        // pictures that Media3 would hand over 41, 44 and 49 ms early all go 32 ms before their time
        for (early in listOf(41L, 44L, 49L)) {
            val hold = PacedRelease.holdForLeadNs(targetNs = 5_000 * ms + early * ms, nowNs = 5_000 * ms, leadNs = 32 * ms)!!
            assertEquals(32 * ms, (early * ms) - hold)
        }
    }

    @Test fun onlyFastVideosArePaced() {
        assertTrue(PacedRelease.eligible(60f))
        assertTrue(PacedRelease.eligible(59.94f))
        assertTrue(PacedRelease.eligible(50f))
        assertFalse(PacedRelease.eligible(30f))
        assertFalse(PacedRelease.eligible(29.97f))
        assertFalse(PacedRelease.eligible(0f))
    }
}
