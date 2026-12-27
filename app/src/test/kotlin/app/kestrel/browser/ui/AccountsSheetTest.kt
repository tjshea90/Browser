package app.kestrel.browser.ui

import android.app.Activity
import android.app.AlertDialog
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.TextView
import app.kestrel.browser.data.Accounts
import app.kestrel.browser.data.Prefs
import app.kestrel.browser.web.Tab
import app.kestrel.core.account.SiteAccounts
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlertDialog
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowToast

/** ACC1: the button that says which account a page uses, and the list behind it. Made-up site and names. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class AccountsSheetTest {
    private val red = "a11111111111"
    private val blue = "b22222222222"
    private val site = "shop.example"
    private lateinit var a: Activity
    private lateinit var sheet: SheetHost

    private class Host : AccountsSheet.Host {
        val switched = ArrayList<String?>(); val gone = ArrayList<String>(); var changes = 0
        var state: (String?) -> AccountsSheet.PageState = { AccountsSheet.PageState.NONE }
        override fun pageState(account: String?) = state(account)
        override fun switchTo(account: String?) { switched.add(account) }
        override fun removed(id: String) { gone.add(id) }
        override fun changed() { changes++ }
    }
    private val host = Host()

    @Before fun fresh() {
        a = Robolectric.buildActivity(Activity::class.java).setup().get()
        clean()
        sheet = SheetHost(a, Pal(a)); a.setContentView(FrameLayout(a).also { it.addView(sheet, FrameLayout.LayoutParams(-1, -1)) })
    }
    @After fun clean() { Prefs.get(a).siteAccounts = ""; Accounts.reload() }

    private fun three() { Accounts.set(a, SiteAccounts.NONE.add(red, site, "Red", "Mine").list.add(blue, site, "Blue").list) }
    private fun open(current: String? = null) { AccountsSheet(a, Pal(a), sheet, host).show(site, current); ShadowLooper.idleMainLooper() }
    private fun all(v: View = sheet): List<View> = listOf(v) + (if (v is ViewGroup) (0 until v.childCount).flatMap { all(v.getChildAt(it)) } else emptyList())
    private fun texts(v: View = sheet) = all(v).filterIsInstance<TextView>().map { it.text.toString() }.filter { it.isNotEmpty() }
    private fun byDesc(d: String) = all().first { it.contentDescription?.toString() == d }
    private fun dialog(): AlertDialog = ShadowAlertDialog.getLatestAlertDialog()
    private fun fields() = all(dialog().window!!.decorView).filterIsInstance<EditText>()
    private fun press(which: Int) { dialog().getButton(which).performClick(); ShadowLooper.idleMainLooper() }
    private fun dock(url: String, account: String?, w: Int = 600): BottomDock {
        val d = BottomDock(a, Pal(a), object : DockListener {
            override fun onBack() {}; override fun onForward() {}; override fun onHome() {}; override fun onNewTab() {}; override fun onTabs() {}; override fun onDownload() {}
            override fun onReloadOrStop() {}; override fun onShields(anchor: View) {}; override fun onMenu(anchor: View) {}; override fun onSubmit(text: String) {}
            override fun onUrlFocus(focused: Boolean) {}; override fun onUrlText(text: String) {}
            override fun onAccounts() { opened++ }
        })
        a.setContentView(FrameLayout(a).also { it.addView(d, FrameLayout.LayoutParams(-1, -2)) })
        d.bind(tab(url, account), 1, false, false)
        d.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)); d.layout(0, 0, w, d.measuredHeight)
        return d
    }
    private var opened = 0
    private fun tab(url: String, account: String?) = Tab(1).also { it.url = url; it.account = account }
    private fun chip(d: View) = all(d).filterIsInstance<AccountChip>().firstOrNull { it.visibility == View.VISIBLE }

    // ---------------------------------------------------------------- the button
    @Test fun withoutAnAddedAccountTheAddressBarHasNoNewPart() {
        assertNull(chip(dock("https://shop.example/", null)))
        three()
        assertNull("another site", chip(dock("https://other.example/", null)))
        assertNull("the empty page", chip(dock("", null)))
    }

    @Test fun theButtonNamesTheAccountOfThePageAndOpensTheList() {
        three()
        val mine = dock("https://www.shop.example/cart", null)
        assertEquals("Account Mine on www.shop.example. Switch account", chip(mine)!!.contentDescription)
        val d = dock("https://www.shop.example/cart", blue)
        val c = chip(d)!!
        assertEquals("Account Blue on www.shop.example. Switch account", c.contentDescription); assertTrue("Blue" in texts(c))
        assertTrue("a finger's size", c.measuredWidth >= a.dp(44) && c.minimumHeight >= a.dp(44))
        c.performClick(); assertEquals(1, opened)
        d.urlField.requestFocus(); assertNull("typing an address: the whole width is the field's", chip(d))
        d.urlField.clearFocus(); assertNotNull(chip(d))
        d.bind(tab("https://www.shop.example/", red), 1, false, false); assertTrue("Red" in texts(chip(d)!!))
        d.bind(tab("https://www.shop.example/", red), 1, false, true); assertNull("the Home screen", chip(d))
    }

    @Test fun aLongNameLeavesRoomForTheAddress() {
        Accounts.set(a, SiteAccounts.NONE.add(red, site, "W".repeat(SiteAccounts.MAX_NAME), "Mine").list)
        val d = dock("https://www.shop.example/", red, a.dp(360))
        assertTrue("${chip(d)!!.measuredWidth}", chip(d)!!.measuredWidth <= a.dp(72 + 22 + 6 + 14 + 6)); assertTrue(d.urlField.measuredWidth >= a.dp(40))
    }

    // ---------------------------------------------------------------- the list
    @Test fun theListShowsEveryAccountInItsPlaceAndOneTapSwitches() {
        three(); host.state = { when (it) { blue -> AccountsSheet.PageState.FRONT; null -> AccountsSheet.PageState.READY; else -> AccountsSheet.PageState.ASLEEP } }
        open(blue)
        val t = texts()
        assertEquals("Accounts on shop.example", t[0]); assertTrue("Switching doesn't sign anyone out." in t)
        assertEquals(listOf("Mine", "Red", "Blue"), t.filter { it in setOf("Mine", "Red", "Blue") })
        assertEquals(listOf("Ready", "Opens where you left off", "Using now"), t.filter { it in setOf("Ready", "Opens where you left off", "Using now") })
        byDesc("Red, Opens where you left off").performClick()
        assertEquals(listOf<String?>(red), host.switched); assertFalse(sheet.isShowing)
        open(blue); byDesc("Mine, Ready").performClick(); assertEquals(listOf(red, null), host.switched)
        open(blue); byDesc("Blue, Using now").performClick(); assertEquals("the one in use: the list closes, and the app brings its page back when the Home screen lies over it", listOf(red, null, blue), host.switched); assertFalse(sheet.isShowing)
        assertTrue("a switch changes nothing in the list", host.gone.isEmpty() && host.changes == 0 && Accounts.get(a).added.size == 2 && Accounts.get(a).wiping.isEmpty())
    }

    @Test fun theFirstExtraAccountAsksForBothNamesAndThenOpensTheNewOne() {
        open(); assertTrue(texts().any { it.startsWith("Add an account to be signed in to this site more than once") })
        byDesc("Add account").performClick()
        assertEquals(listOf("Account 1", "Account 2"), fields().map { it.text.toString() })
        fields()[0].setText("Mine"); fields()[1].setText(" mine "); press(AlertDialog.BUTTON_POSITIVE)
        assertEquals("You already use that name on this site.", ShadowToast.getTextOfLatestToast()); assertTrue(dialog().isShowing); assertTrue(Accounts.get(a).isEmpty)
        fields()[1].setText(""); press(AlertDialog.BUTTON_POSITIVE); assertEquals("Type a name first.", ShadowToast.getTextOfLatestToast())
        fields()[1].setText("Work"); press(AlertDialog.BUTTON_POSITIVE)
        assertFalse(dialog().isShowing); val l = Accounts.get(a)
        assertEquals(listOf("Mine", "Work"), l.linesFor(site).map { it.name }); assertEquals(listOf<String?>(l.added[0].id), host.switched); assertEquals(1, host.changes)
        assertEquals("Sign in here. Your other accounts stay signed in.", ShadowToast.getTextOfLatestToast())
        Accounts.reload(); assertEquals("it was written down", listOf("Mine", "Work"), Accounts.get(a).linesFor(site).map { it.name })
        open(); byDesc("Add account").performClick(); assertEquals("the next one asks for one name", listOf("Account 3"), fields().map { it.text.toString() })
        press(AlertDialog.BUTTON_NEGATIVE); assertEquals(1, Accounts.get(a).added.size)
    }

    @Test fun renamingKeepsTheLoginAndRemovingAsksFirst() {
        three(); open()
        byDesc("Rename Mine").performClick(); assertEquals("the first account has a name only", "Mine", fields().single().text.toString())
        fields().single().setText("Private"); press(AlertDialog.BUTTON_POSITIVE)
        assertEquals("Private", Accounts.get(a).firstName(site)); assertTrue(host.gone.isEmpty())
        open(); byDesc("Rename or remove Red").performClick()
        org.robolectric.Shadows.shadowOf(dialog()).clickOnItem(1); ShadowLooper.idleMainLooper()
        assertTrue(org.robolectric.Shadows.shadowOf(dialog()).message.toString().contains("Your other accounts stay signed in."))
        press(AlertDialog.BUTTON_NEGATIVE); assertEquals(2, Accounts.get(a).added.size); assertTrue(host.gone.isEmpty())
        open(); byDesc("Rename or remove Red").performClick(); org.robolectric.Shadows.shadowOf(dialog()).clickOnItem(1); ShadowLooper.idleMainLooper(); press(AlertDialog.BUTTON_POSITIVE)
        assertEquals(listOf(red), host.gone); assertEquals(listOf("Private", "Blue"), Accounts.get(a).linesFor(site).map { it.name })
        assertEquals("its data is deleted once more at the next start", listOf(red), Accounts.get(a).wiping.toList())
    }

    @Test fun twentyAccountsFitAndNothingIsCutOff() {
        var l = SiteAccounts.NONE
        for (i in 1 until SiteAccounts.MAX_PER_SITE) l = l.add("a" + "%011d".format(i), site, "Account number $i", "Mine").list
        Accounts.set(a, l); open()
        assertEquals(SiteAccounts.MAX_PER_SITE, all().count { it.contentDescription?.startsWith("Rename") == true }); assertEquals("the first account can't be removed", SiteAccounts.MAX_PER_SITE - 1, all().count { it.contentDescription?.startsWith("Rename or remove") == true })
        byDesc("Add account").performClick(); fields().last().setText("One more"); press(AlertDialog.BUTTON_POSITIVE)
        assertEquals("This site already has 20 accounts. Remove one first.", ShadowToast.getTextOfLatestToast())
    }

    @Test fun theLettersCanBeReadOnEveryColour() {
        fun lum(c: Int): Double { fun f(v: Int): Double { val x = v / 255.0; return if (x <= 0.03928) x / 12.92 else Math.pow((x + 0.055) / 1.055, 2.4) }; return 0.2126 * f(c shr 16 and 255) + 0.7152 * f(c shr 8 and 255) + 0.0722 * f(c and 255) }
        val fg = lum(0xF2F3F5)
        for (c in AccountBadge.COLORS) assertTrue(Integer.toHexString(c), (fg + 0.05) / (lum(c) + 0.05) >= 4.5)
    }

    @Test fun aTabCardAndTheStoreAgreeOnTheName() {
        three()
        assertEquals("Blue", Accounts.shownName(a, "https://shop.example/x", blue)); assertEquals(2, Accounts.place(a, "https://shop.example/x", blue))
        assertEquals("Mine", Accounts.shownName(a, "https://shop.example/x", null)); assertNull(Accounts.shownName(a, "https://other.example/", null))
        assertEquals("on a sign-in page of another site the account is still named", "Red", Accounts.shownName(a, "https://login.example/", red))
        assertTrue(Accounts.known(a, blue, site)); assertTrue("a lost list: the login stays reachable", Accounts.known(a, "c33333333333", site))
        Accounts.set(a, Accounts.get(a).remove(blue)); assertFalse("a removed one does not come back", Accounts.known(a, blue, site))
    }
}
