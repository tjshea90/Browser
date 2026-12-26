package app.kestrel.core.session

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** LV1 (owner 2026-12-25: "If I only switch apps, continue loading pages in the background so that when I switch back to kestrel they are loaded"). */
class AwayRuleTest {
    private val never = Long.MAX_VALUE
    private fun awake(loading: Boolean = false, ended: Long = never, landed: Long = never, away: Long = 0L, media: Boolean = false, pressed: Boolean = false) = AwayRule.stayAwake(loading, ended, landed, away, media, pressed)

    @Test fun aPageThatIsLoadingStaysAwakeUntilItIsDone() {
        assertTrue(awake(loading = true)); assertTrue(awake(loading = true, away = 60_000L)); assertTrue("the person tapped it while it loaded", awake(loading = true, pressed = true))
    }

    @Test fun aPageThatHasJustLoadedMayFillItself() {
        assertTrue(awake(ended = 0L, landed = 3_000L)); assertTrue(awake(ended = AwayRule.SETTLE_MS - 1, landed = 40_000L)); assertTrue("a chat opened inside a page: no load, only a new address", awake(ended = 600_000L, landed = 500L))
        assertFalse(awake(ended = AwayRule.SETTLE_MS, landed = AwayRule.SETTLE_MS))
    }

    @Test fun aPageThatWasReadForAWhileRestsAtOnceAsBefore() {
        assertFalse(awake(ended = 60_000L, landed = 62_000L)); assertFalse("a tab with nothing loaded", awake())
    }

    @Test fun nothingRunsForEver() {
        assertTrue(awake(loading = true, away = AwayRule.CAP_MS - 1)); assertFalse("a page that never ends", awake(loading = true, away = AwayRule.CAP_MS))
        assertTrue("two minutes at the most", AwayRule.CAP_MS <= 120_000L)
    }

    @Test fun soundEndsWhenTheAppIsLeft() {
        assertFalse(awake(loading = true, media = true)); assertFalse(awake(ended = 100L, media = true)); assertFalse("a finished page the person has just tapped may have begun to play", awake(ended = 4_000L, landed = 5_000L, pressed = true))
    }
}
