package app.kestrel.core.session

import app.kestrel.core.session.HomeRule.Cut
import app.kestrel.core.session.HomeRule.Finish
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** LV1 (owner 2026-12-25): the page behind the Home screen stops at once and is whole when the person comes back to it; a page opened from Home is covered until it is really on the screen. */
class HomeRuleTest {
    @Test fun aFinishedPageIsNotStoppedItOnlyRests() {
        assertEquals(Cut.NONE, HomeRule.onHome(loading = false, asked = false, landed = true, keep = false))
        assertEquals(Cut.NONE, HomeRule.onHome(loading = false, asked = true, landed = false, keep = false))
    }

    @Test fun anAddressTheAppAskedForIsStoppedAndAskedForAgain() {
        assertEquals(Cut.ADDRESS, HomeRule.onHome(loading = true, asked = true, landed = false, keep = false))
        assertEquals("a text field of the page BEFORE it is no reason", Cut.ADDRESS, HomeRule.onHome(loading = true, asked = true, landed = false, keep = true))
        assertEquals(Finish.OPEN, HomeRule.finish(Cut.ADDRESS, seen = true)); assertEquals(Finish.OPEN, HomeRule.finish(Cut.ADDRESS, seen = false))
    }

    @Test fun aPageInTheMiddleOfItsLoadIsStoppedAndLoadedAgainInPlace() {
        assertEquals(Cut.PAGE, HomeRule.onHome(loading = true, asked = false, landed = true, keep = false))
        assertEquals("the person has seen it: the engine keeps its text fields and its place", Finish.RELOAD, HomeRule.finish(Cut.PAGE, seen = true))
        assertEquals("never seen: the page before it is still on the view, so it is opened like a new one", Finish.OPEN, HomeRule.finish(Cut.PAGE, seen = false))
        assertEquals(Finish.NOTHING, HomeRule.finish(Cut.NONE, seen = true))
        assertEquals("only pictures are missing: the page stays and asks for them itself", Finish.NOTHING, HomeRule.finish(Cut.PARTS, seen = true))
    }

    @Test fun whatThePageItselfAskedForIsNotStoppedBeforeItLands() {
        assertEquals("a form may be on its way", Cut.NONE, HomeRule.onHome(loading = true, asked = false, landed = false, keep = false))
        assertEquals("landed behind Home: the rest is loaded for nobody", Cut.PAGE, HomeRule.onLanded(loading = true, keep = false))
        assertEquals("the answer to a form: loading it again would send the form again", Cut.NONE, HomeRule.onLanded(loading = true, keep = true))
        assertEquals("a place inside a finished page", Cut.NONE, HomeRule.onLanded(loading = false, keep = false))
    }

    @Test fun aRefreshOfThePageBehindHomeDoesNotTakeTheNewPagesPlace() {
        assertTrue(HomeRule.pushesIn(waiting = true, direct = false, redirect = false))
        assertFalse("the app's own request", HomeRule.pushesIn(true, true, false)); assertFalse("a server sends the new page on", HomeRule.pushesIn(true, false, true)); assertFalse("the new page is there: its own requests are its own", HomeRule.pushesIn(false, false, false))
    }

    @Test fun homeDoesNotComeBackWhileASecondTryIsOnItsWay() {
        assertTrue("asked again, not begun yet", HomeExit.mayStillCome(askedAt = 1_000, startedAt = 900, now = 1_400))
        assertFalse("it has begun and ended: nothing came", HomeExit.mayStillCome(askedAt = 1_000, startedAt = 1_100, now = 1_400))
        assertFalse("not even begun after a long time", HomeExit.mayStillCome(1_000, 900, 1_000 + HomeExit.AGAIN_MS))
    }

    @Test fun typedTextAPlayingFilmAndTheAnswerToAFormAreNeverStopped() {
        assertTrue(HomeRule.keep(typed = true, media = false, answersForm = false)); assertTrue(HomeRule.keep(false, true, false)); assertTrue(HomeRule.keep(false, false, true)); assertFalse(HomeRule.keep(false, false, false))
        assertEquals(Cut.NONE, HomeRule.onHome(loading = true, asked = false, landed = true, keep = true))
    }

    @Test fun theEnginesOwnSecondTryOfTheAskedAddressIsNotThePageBehindHome() {
        val a = "https://old.example/page?x=1"
        assertTrue("the certificate is made out to the other name", HomeRule.engineRetries("https://www.new.example/", null, "https://new.example", a))
        assertTrue("http on the normal port is closed", HomeRule.engineRetries("https://192.168.1.1/", "", "http://192.168.1.1/", a))
        assertTrue("its own https try failed", HomeRule.engineRetries("http://new.example/p", null, "https://new.example/p", a))
        assertFalse("the page behind Home refreshes itself", HomeRule.engineRetries(a, null, "https://new.example/", a)); assertFalse(HomeRule.engineRetries("$a#top", null, "https://new.example/", a))
        assertFalse("a page asked for it", HomeRule.engineRetries("https://ad.example/", "https://old.example/page", "https://new.example/", a))
        assertTrue("the same site lies behind Home under its other name", HomeRule.engineRetries("https://www.site.example/", null, "https://site.example/", "https://www.site.example/"))
    }

    @Test fun theCoverWaitsForTheNewPageItselfItsPaintAndAFrame() {
        val a = HomeExit()
        assertFalse("a frame of the page behind Home: the engine draws again when Home goes", a.drawn(80)); assertFalse("a late paint of the page behind Home", a.painted(90))
        a.pageStarted(); assertFalse(a.drawn(100)); assertFalse(a.located()); assertTrue(a.landed)
        assertFalse("something to show, but no frame of it yet", a.painted(1_500)); assertFalse(a.framed); assertEquals(HomeExit.FRAME_WAIT_MS, a.frameWaitMs()); assertTrue(a.drawn(1_550))
    }

    @Test fun aFrameFromBeforeThePaintCountsOnlyWhenBothReportsBelongTogether() {
        val a = HomeExit(); a.pageStarted(); a.located()
        assertFalse(a.drawn(1_674)); assertTrue("two reports of the same frame", a.painted(1_676))
        val b = HomeExit(); b.pageStarted(); b.located()
        assertFalse(b.drawn(976)); assertFalse("that frame still held the old page", b.painted(1_041)); assertEquals("the engine may not report another one", HomeExit.LATE_FRAME_MS, b.frameWaitMs()); assertTrue(b.drawn(1_104))
    }

    @Test fun aSecondStartOrAPlaceInsideTheNewPageDoesNotStartTheWaitAgain() {
        val a = HomeExit(); a.pageStarted(); a.located(); assertFalse(a.painted(10)); a.pageStarted(); assertTrue("the paint still counts", a.drawn(20)); assertTrue(a.located())
    }

    @Test fun aPlaceInThePageBehindHomeIsThatPageAndNeedsNoCover() {
        val a = HomeExit(); assertTrue("no load began: the address is a place (#) in the page that is there", a.located()); assertFalse(a.landed)
    }
}
