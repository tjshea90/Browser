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
    }

    @Test fun whatThePageItselfAskedForIsNotStoppedBeforeItLands() {
        assertEquals("a form may be on its way", Cut.NONE, HomeRule.onHome(loading = true, asked = false, landed = false, keep = false))
        assertEquals("landed behind Home: the rest is loaded for nobody", Cut.PAGE, HomeRule.onLanded(loading = true, keep = false))
        assertEquals("the answer to a form: loading it again would send the form again", Cut.NONE, HomeRule.onLanded(loading = true, keep = true))
        assertEquals("a place inside a finished page", Cut.NONE, HomeRule.onLanded(loading = false, keep = false))
    }

    @Test fun typedTextAPlayingFilmAndTheAnswerToAFormAreNeverStopped() {
        assertTrue(HomeRule.keep(typed = true, media = false, answersForm = false)); assertTrue(HomeRule.keep(false, true, false)); assertTrue(HomeRule.keep(false, false, true)); assertFalse(HomeRule.keep(false, false, false))
        assertEquals(Cut.NONE, HomeRule.onHome(loading = true, asked = false, landed = true, keep = true))
    }

    @Test fun theCoverWaitsForTheNewPageItselfItsPaintAndAFrame() {
        val a = HomeExit()
        assertFalse("a frame of the page behind Home: the engine draws again when Home goes", a.drawn()); assertFalse("a late paint of the page behind Home", a.painted())
        a.pageStarted(); assertFalse(a.drawn()); assertFalse(a.located()); assertTrue(a.landed)
        assertFalse("something to show, but no frame of it yet", a.painted()); assertTrue(a.drawn())
        val b = HomeExit(); b.pageStarted(); b.located(); assertFalse("an empty first frame", b.drawn()); assertTrue(b.painted())
    }

    @Test fun aSecondStartOrAPlaceInsideTheNewPageDoesNotStartTheWaitAgain() {
        val a = HomeExit(); a.pageStarted(); a.located(); assertFalse(a.painted()); a.pageStarted(); assertTrue("the paint still counts", a.drawn()); assertTrue(a.located())
    }

    @Test fun aPlaceInThePageBehindHomeIsThatPageAndNeedsNoCover() {
        val a = HomeExit(); assertTrue("no load began: the address is a place (#) in the page that is there", a.located()); assertFalse(a.landed)
    }
}
