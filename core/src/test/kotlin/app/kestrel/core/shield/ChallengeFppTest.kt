package app.kestrel.core.shield

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChallengeFppTest {
    @Test fun theValueIsTheEnginesJsonShape() {
        assertEquals("[{\"firstPartyDomain\":\"*\",\"thirdPartyDomain\":\"cloudflare.com\",\"overrides\":\"-AllTargets\"}]", ChallengeFpp.value())
        assertEquals("privacy.fingerprintingProtection.granularOverrides", ChallengeFpp.PREF)
    }

    @Test fun onlyCheckFramesAreExemptNeverEveryPage() {
        val v = ChallengeFpp.value()
        // "*" may only stand for the PAGE: a "*" frame or a "*" page without a frame would switch FPP off for every site
        assertFalse(v.contains("\"thirdPartyDomain\":\"*\""))
        val entries = Regex("\\{[^}]*\\}").findAll(v).map { it.value }.toList()
        assertEquals(ChallengeFpp.CHECK_FRAME_DOMAINS.size, entries.size)
        for (e in entries) assertTrue("every entry names a check frame: $e", e.contains("\"thirdPartyDomain\":\""))
        for (d in ChallengeFpp.CHECK_FRAME_DOMAINS) {
            assertFalse("base domain, no sub-domain or scheme: $d", d.contains('/') || d.startsWith("challenges.") || d.contains('*'))
            assertEquals("a base domain has exactly one dot here: $d", 1, d.count { it == '.' })
        }
    }

    @Test fun theValueSurvivesTheJsonBalanceCheck() {
        val v = ChallengeFpp.value()
        assertTrue(v.startsWith("[") && v.endsWith("]"))
        assertEquals(0, v.count { it == '"' } % 2)
        assertEquals(v.count { it == '{' }, v.count { it == '}' })
        assertFalse("no whitespace or line breaks for the engine's parser", v.any { it.isWhitespace() })
    }
}
