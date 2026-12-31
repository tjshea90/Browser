package app.kestrel.core.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** DLK1: the note behind a copied video link. The owner's server reads the same text (tools/vps/aihub/movies/fetch.py, read_note): the examples here and its tests say the same. */
class CopiedLinkTest {
    private val url = "https://cdn.example/v/720.m3u8?e=17&sig=Zz%3D%2Fq"
    private val headers = mapOf("Referer" to "https://player.example/", "Origin" to "https://player.example")

    @Test fun theAddressInFrontIsExactlyTheSites() {
        for (u in listOf(url, "http://cdn.example:8080/a b.mp4".replace(" ", "%20"), "https://cdn.example/x.mp4#t=3", "https://cdn.example/x.mp4?" + "a=%2F&".repeat(600))) {
            val s = CopiedLink.build(u, headers, "https://film.example/w/7", "The Film", null, 5400, MediaKind.HLS)
            assertTrue(s.startsWith(u + "#kestrel=1&")); assertEquals(u, CopiedLink.parse(s)!!.first)
            assertEquals("a browser or a downloader sends nothing of the note", u.substringBefore('#'), s.substringBefore('#'))
        }
    }

    @Test fun theNoteComesBackWhole() {
        val s = CopiedLink.build(url, headers, "https://film.example/watch?v=7&s=2", "Der Film: \u00C4rger & mehr (2026) 100%", "https://cdn.example/snd.m3u8?x=1&y=2", 5400, MediaKind.HLS)
        val n = CopiedLink.parse(s)!!.second
        assertEquals(headers, n.headers); assertEquals("https://film.example/watch?v=7&s=2", n.page); assertEquals("Der Film: \u00C4rger & mehr (2026) 100%", n.title)
        assertEquals("https://cdn.example/snd.m3u8?x=1&y=2", n.sound); assertEquals(5400L, n.seconds); assertEquals(MediaKind.HLS, n.kind)
        assertFalse("one line, no blanks, safe to paste anywhere", s.any { it <= ' ' || it.code > 126 })
        assertEquals("https://cdn.example/v/720.m3u8?e=17&sig=Zz%3D%2Fq#kestrel=1&ref=https%3A%2F%2Fplayer.example%2F&org=https%3A%2F%2Fplayer.example&page=https%3A%2F%2Ffilm.example%2Fw%2F7&t=The+Film&d=61&k=file",
            CopiedLink.build(url, headers, "https://film.example/w/7", "The Film", null, 61, MediaKind.FILE))
    }

    @Test fun onlyTheSiteOfTheRefererIsKeptAndOnlyWhatIsKnown() {
        val s = CopiedLink.build(url, mapOf("Referer" to "https://player.example/embed/7?ticket=abc", "Origin" to "null", "Cookie" to "sid=1", "Authorization" to "Bearer x"), "", "", "blob:https://x/1", 0, null)
        assertEquals("$url#kestrel=1&ref=https%3A%2F%2Fplayer.example%2F", s)
        val bare = CopiedLink.build(url, emptyMap(), "about:blank", " ", null, 0, null)
        assertEquals("nothing was known: an ordinary link", url, bare)
    }

    @Test fun aPageAddressLosesSignInsAndTickets() {
        val f = CopiedLink::pageAddress
        assertEquals("https://film.example/w/7", f("https://user:pw@film.example/w/7#top"))
        assertEquals("https://film.example/", f("https://film.example"))
        assertEquals("https://film.example:8443/w?id=7&s=1&e=2&key_id=3", f("https://film.example:8443/w?id=7&token=abc&s=1&access_token=x&e=2&sid=9&auth_key=1&key_id=3&PHPSESSID=q&X-Amz-Signature=5"))
        assertEquals("https://film.example/w?id=7", f("https://film.example/w?id=7&q9=" + "a1".repeat(25)))
        assertEquals("https://film.example/w;x?q=the+long+winded+search+for+a+film+from+1987", f("https://film.example/w;x?q=the+long+winded+search+for+a+film+from+1987"))
        assertEquals("https://film.example/w", f("https://film.example/w;jsessionid=AB12"))
        for (bad in listOf("", "about:blank", "javascript:alert(1)", "file:///x", "https://film.example/" + "a".repeat(3000))) assertEquals(bad.take(20), "", f(bad))
    }

    @Test fun aStrangersNoteIsCheckedAgain() {
        assertNull(CopiedLink.parse(url)); assertNull(CopiedLink.parse("$url#chapter=2")); assertNull(CopiedLink.parse("javascript:alert(1)#kestrel=1&ref=x")); assertNull(CopiedLink.parse("https://a b/#kestrel=1&k=hls"))
        val n = CopiedLink.parse("$url#kestrel=1&ref=file%3A%2F%2F%2Fetc&org=x&page=javascript%3A1&snd=data%3A1&d=-5&k=exe&t=%zz&ref=https%3A%2F%2Flate.example%2F")!!.second
        assertEquals(emptyMap<String, String>(), n.headers); assertEquals("", n.page); assertEquals("", n.sound); assertEquals("", n.title); assertEquals(0L, n.seconds); assertNull(n.kind)
        val inj = CopiedLink.parse("$url#kestrel=1&ref=https%3A%2F%2Fa.example%2F%0D%0AX%3A1&page=https%3A%2F%2Fa.example%2F%0Ax")!!.second
        assertFalse(inj.referer.any { it < ' ' }); assertEquals("", inj.page)
    }
}
