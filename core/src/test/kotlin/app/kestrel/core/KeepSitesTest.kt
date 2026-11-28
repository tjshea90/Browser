package app.kestrel.core

import app.kestrel.core.clear.KeepSites
import app.kestrel.core.clear.KeepSites.Evidence
import app.kestrel.core.filter.Psl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** CLR1: the planning behind "clear my browsing data but keep me signed in to my important sites" (research/CLEAR_DATA_KEEP_SITES.md). */
class KeepSitesTest {
    private val psl = Psl.FALLBACK

    @Test fun anythingTheOwnerTypesOrTheEngineReportsBecomesTheRegistrableDomain() {
        assertEquals("claude.ai", KeepSites.siteOf(psl, " Claude.AI "))
        assertEquals("claude.ai", KeepSites.siteOf(psl, "https://claude.ai/chat/abc?x=1#y"))
        assertEquals("google.com", KeepSites.siteOf(psl, "https://Mail.Google.com/mail/u/0/"))
        assertEquals("google.com", KeepSites.siteOf(psl, ".google.com"))
        assertEquals("example.co.uk", KeepSites.siteOf(psl, "www.example.co.uk"))
        assertEquals("example.com", KeepSites.siteOf(psl, "https://user:pw@www.example.com:8443/path"))
        assertEquals("example.com", KeepSites.siteOf(psl, "www.example.com:8080"))
        assertEquals("localhost", KeepSites.siteOf(psl, "http://localhost:8002/"))
    }

    @Test fun thingsThatAreNotSitesGiveNothing() {
        for (s in listOf("", "   ", "about:blank", "file:///sdcard/x.html", "mailto:a@b.com", "javascript:alert(1)", "chrome://settings", "http://[::1]/", "co.uk", "has space.com", "ex_ample.com", "exämple.com"))
            assertNull("[$s]", KeepSites.siteOf(psl, s))
    }

    @Test fun keepingOneSiteOfAGroupKeepsTheGroupSoTheLoginSurvives() {
        val p = KeepSites.protect(psl, listOf("https://mail.google.com/"))
        assertTrue("google.com" in p); assertTrue("youtube.com" in p)
        assertFalse("example.com" in p)
        val c = KeepSites.protect(psl, listOf("claude.ai"))
        assertTrue("anthropic.com" in c)
        assertEquals(setOf("example.com"), KeepSites.protect(psl, listOf("www.example.com")))
        assertTrue(KeepSites.protect(psl, listOf("junk is not a site", "")).isEmpty())
    }

    @Test fun everythingThatIsNotKeptIsClearedOnceByItsRegistrableDomain() {
        val keep = KeepSites.protect(psl, listOf("claude.ai"))
        val hosts = listOf("claude.ai", "www.claude.ai", "api.anthropic.com", "tracker.example.net", "cdn.example.net", "a.b.example.co.uk", "localhost", "doubleclick.net", "about:blank")
        val out = KeepSites.sitesToClear(psl, hosts, keep)
        assertEquals(listOf("doubleclick.net", "example.co.uk", "example.net", "localhost"), out)
    }

    @Test fun withNothingKeptEverySiteIsCleared() {
        assertEquals(listOf("a.com", "b.com"), KeepSites.sitesToClear(psl, listOf("x.a.com", "a.com", "b.com"), emptySet()))
    }

    @Test fun theEngineStorageFoldersNameTheirHosts() {
        assertEquals(listOf("claude.ai"), KeepSites.hostsOfStorageFolder("https+++claude.ai"))
        assertEquals(listOf("www.google.com"), KeepSites.hostsOfStorageFolder("http+++www.google.com"))
        assertEquals(listOf("localhost"), KeepSites.hostsOfStorageFolder("http+++localhost+8002"))
        // a third party kept inside a page: the embedded host AND the page it sits in (clearing the page's site clears the partition too)
        assertEquals(listOf("js.hcaptcha.com", "claude.ai"), KeepSites.hostsOfStorageFolder("https+++js.hcaptcha.com^partitionKey=%28https%2Cclaude.ai%29"))
        assertEquals(listOf("claude.ai"), KeepSites.hostsOfStorageFolder("https+++claude.ai^userContextId=2"))
        for (s in listOf("moz-extension+++0f0d-uuid", "file++++sdcard+x", "about+home", ".metadata-v2", "ls-archive.sqlite", "https+++[::1]", "")) assertTrue("[$s]", KeepSites.hostsOfStorageFolder(s).isEmpty())
    }

    @Test fun cookieHostsLoseTheLeadingDot() {
        assertEquals("claude.ai", KeepSites.hostOfCookie(".claude.ai"))
        assertEquals("www.example.com", KeepSites.hostOfCookie(" www.EXAMPLE.com "))
        assertNull(KeepSites.hostOfCookie(""))
        assertNull(KeepSites.hostOfCookie("[::1]"))
    }

    @Test fun signInCookieNamesAreRecognisedAndPlainOnesAreNot() {
        for (n in listOf("sessionKey", "sessionid", "SID", "__Secure-ssid", "auth_token", "access_token", "JWT", "remember_me", "connect.sid", "PHPSESSID", "__Host-session", "logged_in", "sso")) assertTrue(n, KeepSites.looksLikeLogin(n))
        for (n in listOf("_ga", "NID", "IDE", "theme", "lang", "cf_clearance", "consent", "insid3", "")) assertFalse(n, KeepSites.looksLikeLogin(n))
    }

    @Test fun theListPutsSignedInSitesFirstAndTicksThem() {
        val ev = listOf(
            Evidence("claude.ai", visits = 71, loginCookie = true, hasData = true),
            Evidence("proton.me", visits = 6, loginCookie = true, hasData = true),
            Evidence("example.com", visits = 1, hasData = true),
            Evidence("doubleclick.net", loginCookie = true, hasData = true),   // a tracker's cookie that looks like a sign-in, but the person never opened it
            Evidence("news.example", visits = 40, hasData = true),            // opened a lot, no sign-in cookie
            Evidence("bank.example", visits = 3, bookmarked = true, loginCookie = true),
        )
        val out = KeepSites.suggest(ev, kept = emptySet(), off = emptySet())
        assertEquals("claude.ai", out[0].site)
        val ticked = out.filter { it.ticked }.map { it.site }.toSet()
        assertEquals(setOf("claude.ai", "proton.me", "news.example", "bank.example"), ticked)
        assertFalse("a tracker the person never opened is listed but never ticked", out.first { it.site == "doubleclick.net" }.ticked)
        assertFalse(out.first { it.site == "example.com" }.ticked)
        assertEquals("You look signed in here", out.first { it.site == "claude.ai" }.note)
    }

    @Test fun whatWasKeptLastTimeIsTickedAndNeverLostFromTheList() {
        val out = KeepSites.suggest(listOf(Evidence("claude.ai", visits = 3, hasData = true)), kept = setOf("claude.ai", "old-mail.example"), off = emptySet())
        assertEquals(listOf("claude.ai", "old-mail.example"), out.map { it.site })
        assertTrue(out.all { it.ticked })
        assertEquals("Kept last time", out[0].note)
    }

    @Test fun aSiteTheOwnerUntickedIsNotTickedByThePlannerAgain() {
        val ev = listOf(Evidence("proton.me", visits = 6, loginCookie = true, hasData = true))
        assertTrue(KeepSites.suggest(ev, emptySet(), emptySet())[0].ticked)
        assertFalse(KeepSites.suggest(ev, emptySet(), setOf("proton.me"))[0].ticked)
    }

    @Test fun theListIsBoundedAndThePlannerTicksAtMostTwelve() {
        val ev = (1..80).map { Evidence("site$it.example", visits = 30, loginCookie = true, hasData = true) }
        val out = KeepSites.suggest(ev, emptySet(), emptySet())
        assertEquals(40, out.size)
        assertEquals(12, out.count { it.ticked })
    }

    @Test fun aSiteWithNoDataAndNoVisitsIsNotOffered() {
        assertTrue(KeepSites.suggest(listOf(Evidence("empty.example")), emptySet(), emptySet()).isEmpty())
    }

    @Test fun evidenceJoinsHistoryBookmarksCookiesAndStorageBySite() {
        val cookies = listOf(
            KeepSites.CookieRow(".claude.ai", "sessionKey", persistent = true, partitioned = false),
            KeepSites.CookieRow("claude.ai", "theme", persistent = true, partitioned = false),
            KeepSites.CookieRow(".hcaptcha.com", "hmt_id", persistent = true, partitioned = true),
            KeepSites.CookieRow(".doubleclick.net", "auth_token", persistent = true, partitioned = false),
            KeepSites.CookieRow(".example.com", "sessionid", persistent = false, partitioned = false), // lasts only for the session: not proof of a sign-in the person would keep
        )
        val ev = KeepSites.evidence(psl, mapOf("claude.ai" to 60, "www.claude.ai" to 11, "example.com" to 2), listOf("proton.me"), cookies, listOf("claude.ai", "mail.proton.me"))
            .associateBy { it.site }
        assertEquals(71, ev.getValue("claude.ai").visits)
        assertTrue(ev.getValue("claude.ai").loginCookie)
        assertTrue(ev.getValue("proton.me").bookmarked)
        assertTrue(ev.getValue("proton.me").hasData)
        assertFalse("a partitioned third-party cookie is no sign-in", ev.getValue("hcaptcha.com").loginCookie)
        assertTrue("a tracker's cookie is evidence only; suggest() never ticks it because the person never opened it", ev.getValue("doubleclick.net").loginCookie)
        assertFalse(ev.getValue("example.com").loginCookie)
        val shown = KeepSites.suggest(ev.values, emptySet(), emptySet())
        assertFalse(shown.first { it.site == "doubleclick.net" }.ticked)
        assertTrue(shown.first { it.site == "claude.ai" }.ticked)
    }

    @Test fun theHostsTheEngineHoldsDataForComeFromItsFolders() {
        val hosts = KeepSites.hostsOf(listOf("https+++claude.ai", "https+++js.hcaptcha.com^partitionKey=%28https%2Cclaude.ai%29", "moz-extension+++x"), listOf(KeepSites.CookieRow(".tracker.example.net", "id", true, false)))
        assertEquals(listOf("claude.ai", "js.hcaptcha.com", "tracker.example.net"), hosts)
    }

    @Test fun afterAClearTheKeptAndUntickedSitesAreRemembered() {
        val (kept, off) = KeepSites.remember(oldKept = setOf("a.com", "z.com"), oldOff = setOf("n.com"), offered = setOf("a.com", "b.com", "n.com"), ticked = setOf("b.com", "typed.com"))
        assertEquals("z.com was not on the list shown, so it stays kept; a.com was un-ticked", setOf("z.com", "b.com", "typed.com"), kept)
        assertEquals(setOf("a.com", "n.com"), off)
        assertEquals(setOf("a.com", "b.com"), KeepSites.decode(KeepSites.encode(listOf("a.com", "b.com"))))
        assertTrue(KeepSites.decode(null).isEmpty()); assertTrue(KeepSites.decode("  ").isEmpty())
    }

    @Test fun aRequestThatTicksNothingIsNothingAndKeepingNeedsSiteData() {
        assertTrue(KeepSites.Request(false, false, false, false, emptySet(), emptySet()).nothing)
        assertFalse(KeepSites.Request(true, false, false, false, setOf("a.com"), emptySet()).keepsSites)
        assertTrue(KeepSites.Request(false, true, false, false, setOf("a.com"), emptySet()).keepsSites)
        assertFalse(KeepSites.Request(false, true, false, false, emptySet(), emptySet()).keepsSites)
    }
}
