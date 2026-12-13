package app.kestrel.browser

import app.kestrel.browser.web.TimedHosts
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** AIHUB F2: a "continue anyway" tap expires, and an SSL one covers only the same kind of error. */
class TimedHostsTest {
    @Test fun expiresAfterTenMinutes() {
        var t = 1_000L
        val h = TimedHosts { t }
        h.add("a.example")
        assertTrue("a.example" in h)
        t += TimedHosts.LIFE_MS - 1
        assertTrue("a.example" in h)
        t += 2
        assertFalse("a.example" in h)
    }

    @Test fun tagMustMatch() {
        val h = TimedHosts { 5L }
        h.add("b.example", "3")
        assertTrue(h.contains("b.example", "3"))
        assertFalse(h.contains("b.example", "4"))
    }
}
