package app.kestrel.core.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CurtainRuleTest {
    @Test fun aSessionThatHasNotPaintedYetAlwaysGetsTheCurtain() {
        assertEquals(CurtainRule.Why.UNPAINTED, CurtainRule.needed(newPainted = false, prevPrivate = false, newPrivate = true))   // the owner's case: a new private tab over a regular tab's last frame
        assertEquals(CurtainRule.Why.UNPAINTED, CurtainRule.needed(false, true, false))
        assertEquals(CurtainRule.Why.UNPAINTED, CurtainRule.needed(false, null, false))
        assertEquals(CurtainRule.Why.UNPAINTED, CurtainRule.needed(false, false, false))
    }

    @Test fun aLiveTabComingBackAlsoGetsTheCurtainBecauseTheOldTabsLastFrameIsOnTheView() {
        assertEquals("FL1a: a live tab of the same kind used to get none: the flash of the last site", CurtainRule.Why.SWAPPED, CurtainRule.needed(true, false, false))
        assertEquals(CurtainRule.Why.SWAPPED, CurtainRule.needed(true, true, true)); assertEquals(CurtainRule.Why.SWAPPED, CurtainRule.needed(true, null, true))
        assertEquals("a private tab's last frame must never be seen on a regular tab", CurtainRule.Why.KIND_CHANGED, CurtainRule.needed(true, true, false))
        assertEquals(CurtainRule.Why.KIND_CHANGED, CurtainRule.needed(true, false, true))
    }

    @Test fun aPageOpenedFromTheHomeScreenIsCoveredUntilItIsPainted() {
        assertTrue("LV1: the view still holds the page that was behind Home", CurtainRule.untilPaint(CurtainRule.Why.HOME)); assertTrue(CurtainRule.timeoutMs(CurtainRule.Why.HOME) >= 10_000L)
    }

    @Test fun anUnpaintedSessionWaitsForItsFirstPaintALiveOneOnlyForItsFirstFrame() {
        assertTrue(CurtainRule.untilPaint(CurtainRule.Why.UNPAINTED)); assertFalse(CurtainRule.untilPaint(CurtainRule.Why.KIND_CHANGED)); assertFalse(CurtainRule.untilPaint(CurtainRule.Why.SWAPPED))
        assertTrue(CurtainRule.timeoutMs(CurtainRule.Why.UNPAINTED) > CurtainRule.timeoutMs(CurtainRule.Why.KIND_CHANGED))
        assertTrue("FL1a: the 3 s cap revealed the old tab's frame on a slow hotspot (51 of 89 curtains in the live uploads)", CurtainRule.timeoutMs(CurtainRule.Why.UNPAINTED) >= 10_000L)
    }
}
