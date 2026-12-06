package app.kestrel.core.url

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** DX1b: the opt-in "Web results" view of Google's results page (research/DIAG_2026-12-06.md). */
class SearchLiteTest {
    private val google = "https://www.google.com/search?q=%s"

    @Test fun offLeavesEveryTemplateUntouched() {
        assertEquals(google, SearchLite.template("google", google, false))
        assertEquals("https://duckduckgo.com/?q=%s", SearchLite.template("ddg", "https://duckduckgo.com/?q=%s", false))
    }

    @Test fun onAddsGoogleWebViewToGoogleOnly() {
        assertEquals("https://www.google.com/search?q=%s&udm=14", SearchLite.template("google", google, true))
        for (id in listOf("brave", "ddg", "startpage", "qwant", "mojeek", "ecosia", "bing")) {
            val t = "https://example.test/search?q=%s"
            assertEquals("engine $id is never touched", t, SearchLite.template(id, t, true))
        }
    }

    @Test fun anExistingViewChoiceIsKeptAndTheRuleIsIdempotent() {
        val own = "https://www.google.com/search?q=%s&udm=2"
        assertEquals(own, SearchLite.template("google", own, true))
        val once = SearchLite.template("google", google, true)
        assertEquals(once, SearchLite.template("google", once, true))
    }

    @Test fun aTemplateWithoutAQueryStringGetsAQuestionMark() {
        assertEquals("https://g.test/s/%s?udm=14", SearchLite.template("google", "https://g.test/s/%s", true))
    }

    @Test fun theTypedWordsStayEncodedAndTheViewParameterRidesAlong() {
        val url = Omnibox.searchUrl("cats & dogs", SearchLite.template("google", google, true))
        assertEquals("https://www.google.com/search?q=cats+%26+dogs&udm=14", url)
        assertTrue("the query cannot smuggle a second parameter", !url.substringAfter("q=").substringBefore("&udm=14").contains("&"))
    }
}
