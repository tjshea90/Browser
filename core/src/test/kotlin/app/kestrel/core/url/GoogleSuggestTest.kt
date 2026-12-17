package app.kestrel.core.url

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GoogleSuggestTest {
    @Test fun readsGooglesAnswerInOrderWithoutTheTypedTextAndCapped() {
        val json = """["comp",["comp","computer","Computer","composition notebook","computer science degree","compass","comparison","compound interest calculator"],[],{"google:suggesttype":["QUERY"]}]"""
        assertEquals(listOf("computer", "composition notebook", "computer science degree", "compass", "comparison"), GoogleSuggest.parse(json, "comp"))
    }

    @Test fun escapesAndUnicodeAreDecoded() {
        val json = "[\"caf\",[\"caf\\u00e9 near me\",\"say \\\"hi\\\"\",\"a\\/b\"]]"
        assertEquals(listOf("café near me", "say \"hi\"", "a/b"), GoogleSuggest.parse(json, "caf"))
    }

    @Test fun damagedOrEmptyAnswersAreNone() {
        assertEquals(emptyList<String>(), GoogleSuggest.parse("", "x"))
        assertEquals(emptyList<String>(), GoogleSuggest.parse("<html>sorry</html>", "x"))
        assertEquals(emptyList<String>(), GoogleSuggest.parse("[\"x\",[]]", "x"))
        assertEquals(emptyList<String>(), GoogleSuggest.parse("[\"x\",[\"bad\\u12\"]]", "x"))
        assertEquals(listOf("xa"), GoogleSuggest.parse("[\"x\",[\"xa\",\"xb", "x")) // cut off mid-answer: what was whole is kept
    }

    @Test fun theAddressIsGooglesFirefoxEndpointAndRefusesEmptyOrHugeText() {
        assertEquals("https://suggestqueries.google.com/complete/search?client=firefox&ie=utf-8&oe=utf-8&hl=en&q=comp+notebook%26", GoogleSuggest.url(" comp notebook& "))
        assertNull(GoogleSuggest.url("   "))
        assertNull(GoogleSuggest.url("a".repeat(GoogleSuggest.MAX_QUERY + 1)))
    }

    @Test fun addressesBeingTypedAreNotSentToGoogle() {
        assertTrue(GoogleSuggest.worthAsking("comp"))
        assertTrue(GoogleSuggest.worthAsking("how to fix 3.5 mm jack"))
        assertFalse(GoogleSuggest.worthAsking("youtube.com"))
        assertFalse(GoogleSuggest.worthAsking("https://exa"))
        assertFalse(GoogleSuggest.worthAsking("www.goo"))
        assertFalse(GoogleSuggest.worthAsking("192.168.1.1/admin"))
        assertFalse(GoogleSuggest.worthAsking(""))
    }
}
