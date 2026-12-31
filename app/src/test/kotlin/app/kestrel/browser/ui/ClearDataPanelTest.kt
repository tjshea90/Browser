package app.kestrel.browser.ui

import android.app.Activity
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import app.kestrel.browser.data.Entry
import app.kestrel.core.clear.KeepSites
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** CLR1 + CLR2: the Clear browsing data screen (History's "Clear data" button opens it): four boxes, the sites to keep, "Add a site", one Clear button. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class ClearDataPanelTest {
    private class Host(override val canKeep: Boolean = true, var list: List<KeepSites.Choice> = emptyList()) : ClearDataPanel.Listener {
        var loads = 0; var cleared: KeepSites.Request? = null; var closed = 0; var answer: ((String) -> Unit)? = null
        override fun loadSites(done: (List<KeepSites.Choice>) -> Unit) { loads++; done(list) }
        override fun clear(request: KeepSites.Request, done: (String) -> Unit) { cleared = request; answer = done }
        override fun close() { closed++ }
    }

    private lateinit var activity: Activity
    @Before fun setUp() { activity = Robolectric.buildActivity(Activity::class.java).setup().get() }

    private fun panel(h: Host): ClearDataPanel {
        val p = ClearDataPanel(activity, Pal(activity), h)
        activity.setContentView(p)
        p.measure(View.MeasureSpec.makeMeasureSpec(600, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(900, View.MeasureSpec.EXACTLY)); p.layout(0, 0, 600, 900)
        p.open(); org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        return p
    }

    private fun all(v: View, out: ArrayList<View> = ArrayList()): ArrayList<View> { out.add(v); if (v is ViewGroup) for (i in 0 until v.childCount) all(v.getChildAt(i), out); return out }
    private fun texts(p: View) = all(p).filterIsInstance<TextView>().filter { it !is EditText }.map { it.text.toString() }
    private fun button(p: View, startsWith: String) = all(p).filterIsInstance<TextView>().first { it.isClickable && it.text.toString().startsWith(startsWith) }
    private fun siteRow(p: View, site: String): View = all(p).filterIsInstance<TextView>().first { it.text.toString() == site }.parent.parent as View
    private fun checkOf(row: View) = all(row).filterIsInstance<CheckBox>().first()

    @Test fun theOneScreenHasTheFourThingsToClearAndHistoryCookiesAndCacheAreTickedForYou() {
        val p = panel(Host())
        val t = texts(p)
        for (s in listOf("Clear browsing data", "Browsing history", "Cookies and other site data", "Cached images and files", "Site permissions", "Stay signed in to these sites")) assertTrue("$s in $t", s in t)
        val req = p.request()
        assertTrue(req.history && req.siteData && req.cache); assertFalse(req.permissions)
    }

    @Test fun theSitesToKeepComeFromTheHostTickedAsSuggestedAndTheCountIsOnTheButton() {
        val h = Host(list = listOf(KeepSites.Choice("claude.ai", "You look signed in here", true, 60), KeepSites.Choice("example.com", "Opened 3 times", false, 4)))
        val p = panel(h)
        assertEquals(1, h.loads)
        assertTrue(checkOf(siteRow(p, "claude.ai")).isChecked)
        assertFalse(checkOf(siteRow(p, "example.com")).isChecked)
        assertEquals(setOf("claude.ai"), p.request().keep)
        assertNotNull(button(p, "Clear data, keep 1 site"))
        siteRow(p, "example.com").performClick()
        assertEquals(setOf("claude.ai", "example.com"), p.request().keep)
        assertNotNull(button(p, "Clear data, keep 2 sites"))
        siteRow(p, "claude.ai").performClick()
        assertEquals(setOf("example.com"), p.request().keep)
        assertEquals("every site the list showed is offered, ticked or not", setOf("claude.ai", "example.com"), p.request().offered)
    }

    @Test fun addingAListedSiteTicksItAndTheCountFollows() {   // AH3 F32
        val p = panel(Host(list = listOf(KeepSites.Choice("example.com", "Opened 3 times", false, 4))))
        all(p).filterIsInstance<EditText>().first().setText("example.com")
        button(p, "Add").performClick()
        assertEquals(setOf("example.com"), p.request().keep)
        assertNotNull(button(p, "Clear data, keep 1 site"))
    }

    @Test fun aSiteTypedInIsAddedTickedAndNormalised() {
        val p = panel(Host())
        val field = all(p).filterIsInstance<EditText>().first()
        field.setText("https://Mail.Proton.me/inbox")
        button(p, "Add").performClick()
        assertEquals(setOf("proton.me"), p.request().keep)
        assertTrue("proton.me" in texts(p))
        field.setText("not a site!!")
        button(p, "Add").performClick()
        assertEquals(setOf("proton.me"), p.request().keep)
        assertTrue("That is not a site name." in texts(p))
        field.setText("proton.me")
        button(p, "Add").performClick()
        assertEquals("the same site twice is one row", 1, texts(p).count { it == "proton.me" })
    }

    @Test fun pressingClearSendsWhatTheBoxesSayOnceAndClosesWhenTheHostAnswers() {
        val h = Host(list = listOf(KeepSites.Choice("claude.ai", "x", true, 60)))
        val p = panel(h)
        all(p).filterIsInstance<CheckBox>().first().performClick() // the first box is "Browsing history": click toggles through the row
        button(p, "Clear data").performClick()
        button(p, "Clear data").performClick()
        val r = h.cleared!!
        assertEquals(setOf("claude.ai"), r.keep)
        assertTrue(r.siteData && r.cache); assertFalse("the history box was un-ticked", r.history)
        assertEquals("a second press while it works does nothing", 0, h.closed)
        h.answer!!("Cleared: cookies")
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        assertEquals(1, h.closed)
        assertTrue("Cleared: cookies" in texts(p))
    }

    @Test fun nothingTickedClearsNothingAndSaysSo() {
        val h = Host()
        val p = panel(h)
        for (title in listOf("Browsing history", "Cookies and other site data", "Cached images and files")) {
            val row = all(p).filterIsInstance<TextView>().first { it.text.toString() == title }.parent.parent as View
            row.performClick()
        }
        button(p, "Clear data").performClick()
        assertEquals(null, h.cleared)
        assertTrue("Tick at least one thing to clear." in texts(p))
    }

    @Test fun aBuildThatCannotKeepSitesShowsNoKeepList() {
        val h = Host(canKeep = false, list = listOf(KeepSites.Choice("claude.ai", "x", true, 60)))
        val p = panel(h)
        assertEquals(0, h.loads)
        val head = all(p).filterIsInstance<TextView>().first { it.text.toString() == "Stay signed in to these sites" }
        assertFalse("no keep list in a build whose engine cannot keep sites", head.isShown)
        assertTrue(p.request().keep.isEmpty())
    }

    @Test fun historyHasAClearDataButtonThatOpensTheScreen() {
        var opened = 0
        val list = ListPanel(activity, Pal(activity), object : ListPanel.Listener {
            override fun open(url: String) {}
            override fun delete(url: String) {}
            override fun clearData() { opened++ }
            override fun close() {}
        })
        list.bind("History", emptyList<Entry>(), true, "No history.")
        val b = all(list).filterIsInstance<TextView>().first { it.text.toString() == "Clear data" }
        assertTrue("the button is there even with no history rows: cookies and the cache can still be cleared", b.visibility == View.VISIBLE)
        b.performClick()
        assertEquals(1, opened)
        list.bind("Bookmarks", emptyList<Entry>(), false, "No bookmarks yet.")
        assertEquals(View.GONE, all(list).filterIsInstance<TextView>().first { it.text.toString() == "Clear data" }.visibility)
    }
}
