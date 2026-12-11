package app.kestrel.browser.ui

import android.os.Looper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

/** The two-second icon for a blocked page (AR1; AUD1d: twice as long and slightly larger, owner 2026-12-11). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class BlockedChipTest {
    private val ctx get() = RuntimeEnvironment.getApplication()
    private val pal by lazy { Pal(ctx) }
    private fun idle(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))

    @Test fun theIconStaysForTwoSecondsAfterTheBlockAndThenGoes() {
        val chip = BlockedChip(ctx)
        assertFalse(chip.showing)
        chip.show(pal, "https://spam.example/x") {}
        assertTrue(chip.showing)
        idle(1900); assertTrue("still there before the two seconds are up", chip.showing)
        idle(150); assertFalse("gone after two seconds", chip.showing)
        assertNull(chip.pendingUrl)
    }

    @Test fun aSecondBlockInsideTheSecondKeepsTheIconAndTheNewestAddressWins() {
        val chip = BlockedChip(ctx); val opened = ArrayList<String>()
        chip.show(pal, "https://one.example/") { opened.add(it) }
        idle(1500)
        chip.show(pal, "https://two.example/") { opened.add(it) }
        idle(1500); assertTrue("1.5 s after the second block: the clock started again", chip.showing)
        assertEquals("https://two.example/", chip.pendingUrl)
        chip.performClick()
        assertEquals(listOf("https://two.example/"), opened)
        assertFalse(chip.showing)
    }

    @Test fun aPressOpensTheAddressOnceAndTheIconIsGone() {
        val chip = BlockedChip(ctx); val opened = ArrayList<String>()
        chip.show(pal, "https://spam.example/ad?x=1") { opened.add(it) }
        chip.performClick()
        assertEquals(listOf("https://spam.example/ad?x=1"), opened)
        assertFalse(chip.showing)
        chip.performClick()
        idle(2500)
        assertEquals("a second press (or the old timer) opens nothing more", 1, opened.size)
    }

    @Test fun anAddressThatCannotBeOpenedStillShowsTheIconButOpensNothing() {
        val chip = BlockedChip(ctx); val opened = ArrayList<String>()
        chip.show(pal, "javascript:alert(1)") { opened.add(it) }
        assertTrue(chip.showing); assertNull(chip.pendingUrl)
        chip.performClick()
        assertTrue(opened.isEmpty()); assertFalse(chip.showing)
        chip.show(pal, null) { opened.add(it) }
        assertTrue(chip.showing); chip.performClick(); assertTrue(opened.isEmpty())
    }

    @Test fun theWholeLifeIsTwoSecondsAndTheIconIsSlightlyLargerThanTheOldOne() {
        assertEquals("AUD1d: twice the old 1000 ms", 2000L, BlockedChip.LIFETIME_MS)
        assertTrue("AUD1d: larger than the old 28 dp, still small (not more than about 40 % bigger)", BlockedChip.ICON_DP > 28 && BlockedChip.ICON_DP <= 40)
        assertTrue("the part that takes a press is bigger than the icon, and than the old 44 dp", BlockedChip.TOUCH_DP > BlockedChip.ICON_DP && BlockedChip.TOUCH_DP > 44)
    }

    @Test fun theIconViewIsTheNewSize() {
        val chip = BlockedChip(ctx)
        val bubble = chip.getChildAt(0)
        val d = ctx.resources.displayMetrics.density
        assertEquals((BlockedChip.ICON_DP * d).toInt(), (bubble.layoutParams as android.widget.FrameLayout.LayoutParams).width)
    }
    @Test fun aScreenReaderIsToldOnceWhenTheIconAppears() {   // AUD4 (Muse X10)
        val chip = BlockedChip(ctx)
        assertEquals(android.view.View.ACCESSIBILITY_LIVE_REGION_POLITE, chip.accessibilityLiveRegion)
        assertTrue(chip.contentDescription.toString().startsWith("A page was blocked"))
    }
}
