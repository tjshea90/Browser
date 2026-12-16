package app.kestrel.core.shield

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChallengeFppTest {
    // the engine's own checks (Firefox FingerprintingWebCompatService): an entry that fails them is skipped without a word
    private val overridesRx = Regex("^[+-][A-Za-z]+(?:,[+-][A-Za-z]+)*$")
    private val domainRx = Regex("^(\\*|(?:(?!-)[A-Za-z0-9-]{1,63}(?<!-)\\.)+(?:[A-Za-z]{2,63}|xn--[A-Za-z0-9-]{1,59}))$")
    private val entryRx = Regex("\\{\"firstPartyDomain\":\"([^\"]*)\",\"thirdPartyDomain\":\"([^\"]*)\",\"overrides\":\"([^\"]*)\"\\}")

    @Test fun theValueIsTheEnginesJsonShape() {
        assertEquals("[{\"firstPartyDomain\":\"*\",\"thirdPartyDomain\":\"cloudflare.com\",\"overrides\":\"-AllTargets\"}]", ChallengeFpp.value())
        assertEquals("privacy.fingerprintingProtection.granularOverrides", ChallengeFpp.PREF)
        assertEquals("privacy.baselineFingerprintingProtection.granularOverrides", ChallengeFpp.BASELINE_PREF)
    }

    @Test fun everyEntryPassesTheEnginesOwnChecks() {
        val v = ChallengeFpp.value()
        assertTrue(v.startsWith("[") && v.endsWith("]"))
        val entries = entryRx.findAll(v).toList()
        assertEquals(ChallengeFpp.CHECK_FRAME_DOMAINS.size, entries.size)
        assertEquals("nothing but the entries between the brackets", v, entries.joinToString(",", "[", "]") { it.value })
        for (e in entries) {
            val (first, third, over) = e.destructured
            assertTrue(first, domainRx.matches(first)); assertTrue(third, domainRx.matches(third)); assertTrue(over, overridesRx.matches(over))
            assertFalse("both \"*\" is refused by the engine", first == "*" && third == "*")
        }
    }

    @Test fun onlyCheckFramesAreExemptNeverEveryPage() {
        val v = ChallengeFpp.value()
        // "*" may only stand for the PAGE, and every entry names a check frame: a page-only entry with "*" would switch FPP off for every site
        assertFalse(v.contains("\"thirdPartyDomain\":\"*\""))
        for (e in entryRx.findAll(v)) assertEquals("*", e.groupValues[1])
        for (d in ChallengeFpp.CHECK_FRAME_DOMAINS) assertFalse("a base domain, no scheme or path: $d", d.contains('/') || d.contains('*') || d.startsWith("challenges."))
    }
}
