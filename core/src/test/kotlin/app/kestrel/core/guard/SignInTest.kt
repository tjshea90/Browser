package app.kestrel.core.guard

import app.kestrel.core.url.UrlParts
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** LDR2 (owner's diagnostics of 2026-12-29): the guard stopped "Continue with ..." buttons and the way back from the sign-in page as if they were ad jumps. What counts as a sign-in or payment page, for both walls. */
class SignInTest {
    private fun page(uri: String) = SignIn.isPage(uri, UrlParts.hostOf(uri) ?: "")

    @Test fun aHostThatSaysItIsASignInOrPaymentPageIsOne() {
        for (u in listOf("https://accounts.google.com/o/oauth2/v2/auth?x=1", "https://auth.openai.com/authorize", "https://login.yahoo.com/", "https://account.example.com/x", "https://signin.aws.amazon.com/", "https://auth.eu.example.co.uk/login",
            "https://checkout.example.com/pay/1", "https://billing.example.com/", "https://pay.example.com/i/1", "https://sso.example.org/", "https://tenant.us.auth0.com/u/login", "https://company.okta.com/app", "https://github.com/login/oauth/authorize"))
            assertTrue(u, page(u))
    }

    @Test fun anOAuthOrSamlRequestIsOneWhateverTheHostIsCalled() {
        assertTrue(page("https://gitlab.com/oauth/authorize?client_id=abc&redirect_uri=https%3A%2F%2Fapp.example%2Fcb&response_type=code"))
        assertTrue("the order of the parameters does not matter", page("https://www.example.com/dialog?response_type=code&scope=a&client_id=abc"))
        assertTrue(page("https://idp-host.example/sso?SAMLRequest=fZJ"))
        assertTrue("Supabase", page("https://abcdefgh.supabase.co/auth/v1/authorize?provider=google&redirect_to=https%3A%2F%2Fapp.example"))
        assertTrue("Firebase", page("https://project.firebaseapp.com/__/auth/handler?apiKey=1&authType=signInViaPopup"))
        assertFalse(page("https://ads.example/x/auth/v1/authorize?a=1"))
        assertFalse("one parameter alone says nothing", page("https://www.example.com/?client_id=abc"))
        assertFalse("not in the fragment", page("https://www.example.com/#client_id=abc&redirect_uri=x"))
        assertFalse("a sign-in request is always encrypted", page("http://www.example.com/a?client_id=abc&redirect_uri=x"))
        assertFalse("inside another address (a redirector's parameter) it is not this page's own", page("https://ads.example/r?u=https%3A%2F%2Fx.example%2Fa%3Fclient_id%3Dabc%26redirect_uri%3Dy"))
    }

    @Test fun ordinaryAndAdAddressesAreNot() {
        for (u in listOf("https://ads.adnetwork.example/landing", "https://news.example/login", "https://login.com/", "https://loginads.example.com/", "https://my-login.example.com/", "https://site.login.com/", "https://www.example.com/signup?aff=1",
            "https://play.example.com/", "https://id.movies.example/", "https://secure.adnetwork.example/", "https://payday.example.com/"))
            assertFalse(u, page(u))
    }

    @Test fun mailOnTheWebIsKnownByNameOnly() {
        for (h in listOf("mail.google.com", "outlook.live.com", "outlook.office.com", "outlook.office365.com", "mail.yahoo.com", "mail.proton.me", "www.icloud.com")) assertTrue(h, SignIn.isMail(h))
        for (h in listOf("google.com", "mail.example.com", "outlook.live.com.example.com", "mailxgoogle.com", "outlook.com")) assertFalse(h, SignIn.isMail(h))
    }

    @Test fun aVeryLongAddressIsJudgedAtOnce() {
        val long = "https://www.example.com/a?" + (1..4000).joinToString("&") { "k$it=client_i${it}response" }
        val again = "https://www.example.com/a?" + "&client_id=".repeat(20_000)                     // the shape that costs the most: a page can make an address of any length (the fresh review measured 18 s without the cut)
        val t0 = System.nanoTime()
        assertFalse(page(again)); assertFalse(page("https://www.example.com/a?" + "&redirect_uri=".repeat(20_000)))
        assertFalse(page(long)); assertTrue(page("https://www.example.com/a?client_id=1&redirect_uri=2&" + "s=x&".repeat(20_000))); assertFalse(page("https://" + "a.".repeat(120) + "example/"))
        assertTrue("took ${(System.nanoTime() - t0) / 1_000_000} ms", System.nanoTime() - t0 < 1_000_000_000L)
    }

    @Test fun theKotlinRulesEqualTheOnesInThePageGuard() {
        val js = File("../geckoapp/src/main/assets/kestrel-shields/guard-main.js")
        assertTrue("run from the core module: ${js.absolutePath}", js.isFile)
        val lines = js.readLines()
        for ((name, source) in listOf("LOGIN" to SignIn.LOGIN_SOURCE, "ASKS" to SignIn.ASKS_SOURCE, "MAIL" to SignIn.MAIL_SOURCE)) {
            val line = lines.first { it.trimStart().startsWith("var $name = /") }
            assertEquals("guard-main.js $name and SignIn.${name}_SOURCE must stay equal", line.substringAfter("var $name = /").substringBeforeLast("/;"), source)
        }
        assertTrue("both read only the beginning of an address", lines.any { it.contains("ASKS.test(abs.slice(0, ${SignIn.READ}))") })
        assertTrue("the page guard gives a late window as long as the app does", lines.any { it.trim() == "var LATE_MS = ${PopupGuard.LATE_WINDOW_MS};" })
    }
}
