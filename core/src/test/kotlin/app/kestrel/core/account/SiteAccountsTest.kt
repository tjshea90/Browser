package app.kestrel.core.account

import app.kestrel.core.session.Session
import app.kestrel.core.session.SessionCodec
import app.kestrel.core.session.TabRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

/** ACC1: the list of accounts, the pages of one tab, which account a page opens in, the saved tab line. */
class SiteAccountsTest {
    private val r = "a11111111111"
    private val g = "b22222222222"
    private val b = "c33333333333"
    private fun three() = SiteAccounts.NONE.add(r, "example.com", "Red", "Home").list.add(g, "example.com", "Green").list.add(b, "example.com", "Blue").list

    // ---------------------------------------------------------------- ids
    @Test fun idsAreRandomValidAndSurviveTheEnginesOwnSpelling() {
        val rnd = Random(4); val seen = HashSet<String>()
        repeat(2000) {
            val id = AccountId.make(rnd); assertTrue(AccountId.valid(id)); assertTrue(seen.add(id))
            // GeckoView: createSafeSessionContextId / retrieveUnsafeSessionContextId
            val safe = String.format("gvctx%x", java.math.BigInteger(id.toByteArray())).lowercase(java.util.Locale.ROOT)
            assertEquals(safe, AccountId.engineContext(id)); assertEquals(id, String(java.math.BigInteger(safe.substring(5), 16).toByteArray()))
        }
        for (bad in listOf(null, "", "1a1111111111", "a1111111111", "a111111111111", "A11111111111", "a1111111111/", "a1111111 111")) assertFalse(AccountId.valid(bad))
    }

    // ---------------------------------------------------------------- the list
    @Test fun oneAccountMeansNoButtonAndNoList() {
        val l = SiteAccounts.NONE
        assertNull(l.buttonName("example.com", null)); assertNull(l.buttonName(null, null)); assertEquals("", l.encode()); assertEquals(1, l.linesFor("example.com").size)
        val t = three(); assertNull("another site keeps its plain address bar", t.buttonName("other.org", null))
    }

    @Test fun addKeepsTheOrderAndTheFirstAccountLeads() {
        val l = three()
        assertEquals(listOf(null to "Home", r to "Red", g to "Green", b to "Blue"), l.linesFor("example.com").map { it.id to it.name })
        assertEquals("Home", l.buttonName("example.com", null)); assertEquals("Green", l.buttonName("example.com", g))
        assertEquals("the sign-in page of another site still says whose it is", "Green", l.buttonName("login.other.org", g))
        assertEquals(listOf(null, g), l.linesFor("other.org", g).map { it.id })
        assertEquals("Account 5", l.suggestName("example.com")); assertEquals("Account 2", l.suggestName("other.org"))
    }

    @Test fun namesAreCheckedAndCleaned() {
        val l = three()
        assertEquals(SiteAccounts.Problem.TAKEN, l.nameProblem("example.com", null, " red ")); assertNull(l.nameProblem("example.com", r, "RED")); assertEquals(SiteAccounts.Problem.EMPTY, l.nameProblem("example.com", r, " \t "))
        assertEquals(SiteAccounts.Problem.TAKEN, l.add("d44444444444", "example.com", "home").problem)
        assertEquals("a b", SiteAccounts.cleanName("  a \n\t b\u0000 ")); assertEquals("ab", SiteAccounts.cleanName("a\u202eb")); assertEquals(24, SiteAccounts.cleanName("x".repeat(80)).length)
        val s = SiteAccounts.cleanName("y".repeat(23) + "\ud83d\ude00"); assertEquals("y".repeat(23), s)
    }

    @Test fun renameTouchesOnlyTheName() {
        val l = three().rename("example.com", g, "Work").list; assertEquals("Work", l.byId(g)!!.name); assertEquals(g, l.added[1].id)
        val f = l.rename("example.com", null, "Mine").list; assertEquals("Mine", f.buttonName("example.com", null)); assertEquals(1, f.firstNames.size)
        assertEquals(SiteAccounts.Problem.TAKEN, f.rename("example.com", r, "mine").problem); assertEquals(SiteAccounts.Problem.UNKNOWN, f.rename("example.com", "d44444444444", "x").problem)
    }

    @Test fun removedIdsAreWipedAndNeverComeBack() {
        val l = three().remove(g); assertNull(l.byId(g)); assertEquals(listOf(g), l.wiping); assertEquals(2, l.added.size)
        assertEquals(SiteAccounts.Problem.UNKNOWN, l.add(g, "example.com", "Again").problem); assertSame(l, l.adopt(g, "example.com"))
        val none = l.remove(r).remove(b); assertTrue(none.isEmpty); assertNull(none.buttonName("example.com", null)); assertTrue(none.firstNames.isEmpty())
        assertEquals(listOf(g, r, b), SiteAccounts.decode(none.encode()).wiping); assertEquals("", none.wiped(listOf(g, r, b)).encode())
    }

    @Test fun limitOfTwentyPerSite() {
        var l = SiteAccounts.NONE; val rnd = Random(1)
        for (i in 2..20) { val c = l.add(AccountId.make(rnd), "example.com", "Account $i"); assertNull(c.problem); l = c.list }
        assertEquals(20, l.linesFor("example.com").size); assertEquals(SiteAccounts.Problem.FULL, l.add(AccountId.make(rnd), "example.com", "One more").problem); assertNull(l.add(AccountId.make(rnd), "other.org", "x").problem)
    }

    @Test fun sitesThatShareASignInShareTheAccounts() {
        val l = SiteAccounts.NONE.add(r, "google.com", "Work", "Me").list
        assertEquals("Work", l.linesFor("youtube.com")[1].name); assertEquals("Me", l.buttonName("youtube.com", null)); assertEquals(SiteAccounts.Problem.TAKEN, l.add(g, "youtube.com", "work").problem)
    }

    @Test fun storedAndReadBackAndDamageCostsOneLine() {
        val l = three().rename("example.com", r, "R\u00e9d % 09").list.remove(b); val s = l.encode(); val d = SiteAccounts.decode(s)
        assertEquals(l.added, d.added); assertEquals(l.firstNames, d.firstNames); assertEquals(l.wiping, d.wiping)
        assertEquals(1, SiteAccounts.decode(s.replace("A\t$r", "A\tzzz")).added.size)
        for (bad in listOf(null, "", "x", "KACCOUNTS 2\nA\t$r\texample.com\tx", "KACCOUNTS 1\nA\nF\nW\n\t\t\t\nA\t$r\tEX AMPLE\tx")) assertTrue(SiteAccounts.decode(bad).isEmpty)
        val rnd = Random(7); repeat(3000) { val c = s.toCharArray(); repeat(3) { c[rnd.nextInt(c.size)] = rnd.nextInt(200).toChar() }; SiteAccounts.decode(String(c)) }
    }

    @Test fun aLostListIsTakenInAgainFromTheSavedTabs() {
        val l = SiteAccounts.NONE.adopt(r, "example.com"); assertEquals("Account 2", l.byId(r)!!.name); assertEquals("Account 3", l.adopt(g, "example.com").byId(g)!!.name); assertSame(l, l.adopt("nonsense", "example.com")); assertSame(l, l.adopt(g, null))
    }

    @Test fun aBackupAddsWhatIsMissingAndChangesNothing() {
        val here = SiteAccounts.NONE.add(r, "example.com", "Mine", "Here").list; val m = here.merge(three())
        assertEquals(listOf("Here", "Mine", "Green", "Blue"), m.linesFor("example.com").map { it.name }); assertEquals(m.added, m.merge(three()).added)
        assertEquals(three().linesFor("example.com"), SiteAccounts.NONE.merge(three()).linesFor("example.com")); assertNull(here.remove(r).merge(three()).byId(r))
    }

    // ---------------------------------------------------------------- the pages of one tab
    private class P(override val id: Long, override var account: String? = null) : AccountPage { override var group = 0L; override var behind = false; override var backTo = 0L }
    private fun MutableList<P>.go(from: P, account: String?): P {
        val to = AccountPages.pageOf(this, from, account) ?: P((maxOf { it.id }) + 1, account).also { AccountPages.join(from, it); add(it) }
        AccountPages.switched(this, from, to); AccountPages.toFront(this, to); return to
    }

    @Test fun switchingKeepsOneTabAndEveryPage() {
        val home = P(1); val other = P(2); val all = mutableListOf(home, other)
        val red = all.go(home, r); val green = all.go(red, g); assertEquals(4, all.size); assertEquals("the tab keeps its place", listOf(green, other), AccountPages.front(all))
        assertSame("the page that was left is there again", home, all.go(green, null)); assertSame(red, all.go(home, r)); assertEquals(4, all.size)
        assertEquals(listOf(red, other), AccountPages.front(all)); assertSame(red, AccountPages.frontOf(all, home)); assertSame(other, AccountPages.frontOf(all, other)); assertEquals(0L, other.group)
    }

    @Test fun backWalksTheTrailOnceAndEnds() {
        val home = P(1); val all = mutableListOf(home); val red = all.go(home, r); val green = all.go(red, g); all.go(green, r)
        var at = red; val seen = ArrayList<P>(); while (true) { val n = AccountPages.back(all, at) ?: break; AccountPages.wentBack(at, n); AccountPages.toFront(all, n); seen.add(n); at = n }
        assertEquals(listOf(green, home), seen)
    }

    @Test fun randomSwitchesNeverLoseAPageAndBackAlwaysEnds() {
        val rnd = Random(3); val who = listOf(null, r, g, b)
        repeat(300) {
            val first = P(1); val all = mutableListOf(first); var at = first
            repeat(40) {
                when (rnd.nextInt(10)) {
                    in 0..6 -> at = all.go(at, who[rnd.nextInt(4)])
                    7 -> AccountPages.back(all, at)?.let { n -> AccountPages.wentBack(at, n); AccountPages.toFront(all, n); at = n }
                    8 -> { val x = all[rnd.nextInt(all.size)]; if (x !== at) { all.remove(x); assertNull(AccountPages.closed(all, x)) } }
                    else -> if (all.size > 1) { all.remove(at); at = AccountPages.closed(all, at)!! }
                }
                assertEquals(listOf(at), AccountPages.front(all)); assertEquals(all.size, all.map { it.account }.toSet().size); if (all.size == 1) assertEquals(0L, at.group)
                var n = 0; var p: P? = at; val bt = all.associateWith { it.backTo }; while (p != null) { val q = AccountPages.back(all, p); if (q != null) AccountPages.wentBack(p, q); p = q; assertTrue(n++ <= all.size) }; bt.forEach { (k, v) -> k.backTo = v }
            }
        }
    }

    @Test fun restoredTabsAreRepaired() {
        fun p(id: Long, a: String?, group: Long, behind: Boolean) = P(id, a).also { it.group = group; it.behind = behind }
        val all = listOf(p(1, null, 1, true), p(2, r, 1, true), p(3, r, 1, false), p(4, null, 9, true), p(5, null, 0, true), p(6, g, 6, false), p(7, b, 6, false))
        AccountPages.repair(all, 2)
        assertEquals("two pages of one account: the second is a tab of its own; the selected page leads; a lone page is an ordinary tab", listOf(2L, 3L, 4L, 5L, 6L), AccountPages.front(all).map { it.id })
        assertEquals(listOf(1L, 1L, 0L, 0L, 0L, 6L, 6L), all.map { it.group })
    }

    // ---------------------------------------------------------------- where a page opens
    @Test fun linksStayAndOtherSitesOpenWithTheOrdinaryLogin() {
        assertEquals(r, AccountRules.forLink(r)); assertNull(AccountRules.forLink(null))
        assertEquals(r, AccountRules.forAddress(r, "example.com", "example.com", "example.com")); assertNull(AccountRules.forAddress(r, "example.com", "example.com", "other.org"))
        assertEquals("a sign-in on another site: its own pages stay", r, AccountRules.forAddress(r, "example.com", "login.org", "login.org")); assertEquals(r, AccountRules.forAddress(r, "example.com", "login.org", "example.com"))
        assertEquals(r, AccountRules.forAddress(r, "google.com", "google.com", "youtube.com")); assertNull(AccountRules.forAddress(null, null, "example.com", "example.com"))
    }

    // ---------------------------------------------------------------- the saved tab line
    @Test fun aTabWithoutAnAccountIsWrittenExactlyAsBefore() {
        val t = Session(listOf(TabRecord(3, "https://example.com/", "T", 5, 0, true, true), TabRecord(4, "https://example.com/", "T", 5, 3, false)), 3)
        assertEquals("KSESSION 1 3\n3\t5\t0\t1H\thttps://example.com/\tT\n4\t5\t3\t0\thttps://example.com/\tT\n", SessionCodec.encode(t))
    }

    @Test fun accountsAndGroupsSurviveAndAnOlderAppStillReadsTheTab() {
        val t = listOf(TabRecord(3, "https://example.com/", "T", 5, 0, true, true, null, 3, true), TabRecord(4, "https://example.com/", "T", 5, 0, false, false, r, 3, false), TabRecord(5, "https://example.com/", "T", 5, 0, false, true, b))
        val s = SessionCodec.encode(Session(t, 4)); assertEquals(t, SessionCodec.decode(s)!!.tabs)
        for ((l, rec) in s.trim().split('\n').drop(1).zip(t)) { val f = l.split('\t'); assertEquals(6, f.size); assertEquals(rec.desktopSite, f[3].startsWith("1")); assertEquals(rec.homeOverPage, f[3].contains('H')) }
        val d = SessionCodec.decode(s.replace("@$r", "@bad"))!!.tabs[1]; assertNull(d.account); assertNotNull(d)
    }
}
