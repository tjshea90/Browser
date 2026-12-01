package app.kestrel.core.session

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** NAV1 (owner 2026-12-01: "immediately stop loading the current page and go to the next page as quick as possible"): when the app's own navigation stops the page in front first. */
class LeaveRuleTest {
    @Test fun anAddressStopsAPageThatIsStillLoading() {
        assertTrue(LeaveRule.stopBeforeAddress(hasSession = true, loading = true))
    }

    @Test fun aPageThatHasFinishedOrNeverHadASessionHasNothingToStop() {
        assertFalse(LeaveRule.stopBeforeAddress(hasSession = true, loading = false))
        assertFalse(LeaveRule.stopBeforeAddress(hasSession = false, loading = true))
        assertFalse(LeaveRule.stopBeforeHistoryStep(hasSession = true, loading = false, sinceLastStepMs = Long.MAX_VALUE))
        assertFalse(LeaveRule.stopBeforeHistoryStep(hasSession = false, loading = true, sinceLastStepMs = Long.MAX_VALUE))
    }

    @Test fun theFirstBackPressOnALoadingPageStops() {
        assertTrue(LeaveRule.stopBeforeHistoryStep(hasSession = true, loading = true, sinceLastStepMs = Long.MAX_VALUE))
        assertTrue(LeaveRule.stopBeforeHistoryStep(hasSession = true, loading = true, sinceLastStepMs = LeaveRule.HISTORY_STEP_SETTLE_MS))
    }

    @Test fun aQuickSeriesOfBackPressesIsNeverCutByAStop() {
        // two quick presses count from the page not left yet; a stop between them would drop the first step and the second would go one page too few
        assertFalse(LeaveRule.stopBeforeHistoryStep(hasSession = true, loading = true, sinceLastStepMs = 0L))
        assertFalse(LeaveRule.stopBeforeHistoryStep(hasSession = true, loading = true, sinceLastStepMs = 1_500L))
        assertFalse(LeaveRule.stopBeforeHistoryStep(hasSession = true, loading = true, sinceLastStepMs = LeaveRule.HISTORY_STEP_SETTLE_MS - 1))
    }

    @Test fun theEnginesAnswerToOurStopIsToldApartFromAPageThatFinished() {
        assertTrue(LeaveRule.isAnswerToOurStop(success = false, sinceStopMs = 40L))
        assertTrue(LeaveRule.isAnswerToOurStop(success = false, sinceStopMs = LeaveRule.STOP_ANSWER_WINDOW_MS))
        assertFalse("a load that finished fine is a finished page", LeaveRule.isAnswerToOurStop(success = true, sinceStopMs = 40L))
        assertFalse("too late: that is another load's end", LeaveRule.isAnswerToOurStop(success = false, sinceStopMs = LeaveRule.STOP_ANSWER_WINDOW_MS + 1))
        assertFalse("no stop was ever made", LeaveRule.isAnswerToOurStop(success = false, sinceStopMs = -1L))
    }
}
