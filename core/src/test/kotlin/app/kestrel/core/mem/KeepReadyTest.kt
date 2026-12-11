package app.kestrel.core.mem

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KeepReadyTest {
    @Test fun theChoicesMeanWhatSettingsSays() {
        assertEquals(0, KeepReady.minutes(KeepReady.OFF)); assertEquals(15, KeepReady.minutes(KeepReady.QUARTER)); assertEquals(60, KeepReady.minutes(KeepReady.HOUR)); assertEquals(180, KeepReady.minutes(KeepReady.LONG))
        assertEquals(60 * 60_000L, KeepReady.millis(KeepReady.HOUR))
        assertEquals("a saved number from a newer or broken backup stays inside the choices", 180, KeepReady.minutes(99)); assertEquals(0, KeepReady.minutes(-4))
        assertEquals("off", KeepReady.words(0)); assertEquals("15 minutes", KeepReady.words(1)); assertEquals("1 hour", KeepReady.words(2)); assertEquals("3 hours", KeepReady.words(3))
    }

    @Test fun oneHourIsTheDefaultBecauseTheOwnersKillsCame15To69MinutesAfterLeaving() {
        assertEquals(KeepReady.HOUR, KeepReady.DEFAULT)
        for (afterLeaving in listOf(15, 33, 44, 47, 62, 69)) if (afterLeaving < 60) assertFalse("a return within the hour finds the page: $afterLeaving min", KeepReady.expired(KeepReady.DEFAULT, afterLeaving * 60_000L))
        assertTrue(KeepReady.expired(KeepReady.DEFAULT, 60 * 60_000L)); assertFalse(KeepReady.expired(KeepReady.OFF, 10 * 60 * 60_000L))
    }

    @Test fun itHoldsOnlyForARealPageWhenMemoryIsNotShortAndTheScreenIsNotClosing() {
        assertTrue(KeepReady.applies(KeepReady.HOUR, hasPage = true, lowMemory = false, finishing = false))
        assertFalse("off", KeepReady.applies(KeepReady.OFF, true, false, false))
        assertFalse("nothing to keep on the Home screen", KeepReady.applies(KeepReady.HOUR, false, false, false))
        assertFalse("the system itself says memory is short: the tablet needs the room more", KeepReady.applies(KeepReady.HOUR, true, true, false))
        assertFalse("the person closed the screen", KeepReady.applies(KeepReady.HOUR, true, false, true))
    }

    @Test fun whyNotNamesTheFirstReasonAndIsEmptyWhenItHolds() {
        assertEquals("", KeepReady.whyNot(2, true, false, false))
        assertEquals("off", KeepReady.whyNot(0, true, false, false)); assertEquals("closing", KeepReady.whyNot(2, true, false, true))
        assertEquals("no page", KeepReady.whyNot(2, false, false, false)); assertEquals("memory short", KeepReady.whyNot(2, true, true, false))
    }

    @Test fun aStopIsSentOnlyToAServiceThatExistsBecauseAndroid8To11CrashesTheAppOtherwise() {
        // leave and return within a moment: startForegroundService() was called, the system has not created the service yet
        assertEquals(KeepReady.StopStep.LET_IT_END_ITSELF, KeepReady.stopStep(requested = true, created = false))
        // the service exists (onCreate went foreground): stopping it is allowed
        assertEquals(KeepReady.StopStep.STOP_SERVICE, KeepReady.stopStep(requested = true, created = true))
        assertEquals(KeepReady.StopStep.STOP_SERVICE, KeepReady.stopStep(requested = false, created = true))
        // nothing was started: nothing to do (every onStart of the activity asks)
        assertEquals(KeepReady.StopStep.NOTHING, KeepReady.stopStep(requested = false, created = false))
    }

    @Test fun aud1aOnAndroid10And11TheHoldWaitsAfterTheLeaveBecauseASwipeAwayComes100MsAfterTheStop() {
        // owner's upload 2026-12-10: stop, destroy(finishing) 98 ms apart; a hold started inside that moment crashed the app (RemoteServiceException ... did not then call Service.startForeground())
        assertTrue("Android 10", KeepReady.startDelayMs(29) >= 2_000L); assertTrue("Android 11", KeepReady.startDelayMs(30) >= 2_000L)
        assertTrue("longer than the 98 ms of the swipe and than the ~200 ms between pause and stop", KeepReady.START_DELAY_MS > 1_000L)
        assertEquals("Android 12 and newer: a start from the background is refused anyway, so only the moment of leaving works", 0L, KeepReady.startDelayMs(31)); assertEquals(0L, KeepReady.startDelayMs(36))
        assertTrue("short enough that a normal Home press still gets its hold before Android picks a victim", KeepReady.START_DELAY_MS <= 5_000L)
    }
}
