package app.kestrel.core.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PinsTest {
    private val yt = Pin("", "https://www.youtube.com/")
    private val wiki = Pin("Wiki", "https://en.wikipedia.org/wiki/Main_Page")

    @Test fun encodeDecodeRoundTripAndTitlesCannotSplitARecord() {
        val list = listOf(Pin("A\tb\nc", "https://a.example/x"), wiki)
        val back = Pins.decode(Pins.encode(list))
        assertEquals(listOf(Pin("A b c", "https://a.example/x"), wiki), back)
    }

    @Test fun decodeDropsBadLinesNonWebAddressesRepeatsAndKeepsFive() {
        val text = listOf("x\tjavascript:alert(1)", "nolinebreak", "y\tfile:///sdcard", "a\thttps://a.example", "a2\thttps://A.example/", "b\thttps://b.example",
            "c\thttps://c.example", "d\thttps://d.example", "e\thttps://e.example", "f\thttps://f.example").joinToString("\n")
        val l = Pins.decode(text)
        assertEquals(listOf("https://a.example", "https://b.example", "https://c.example", "https://d.example", "https://e.example"), l.map { it.url })
        assertEquals(emptyList<Pin>(), Pins.decode(null))
    }

    @Test fun addRefusesTheSixthANonWebAddressAndARepeat() {
        var l = emptyList<Pin>()
        for (c in "abcde") { val r = Pins.add(l, Pin("", "https://$c.example")); assertNull(r.refused); l = r.list }
        assertEquals(Pins.Refusal.FULL, Pins.add(l, Pin("", "https://f.example")).refused)
        assertEquals(Pins.Refusal.NOT_WEB, Pins.add(emptyList(), Pin("", "javascript:void(0)")).refused)
        assertEquals(Pins.Refusal.DUPLICATE, Pins.add(listOf(yt), Pin("", "https://www.YouTube.com")).refused)
    }

    @Test fun updateMoveAndRemove() {
        val l = listOf(yt, wiki, Pin("", "https://c.example"))
        assertEquals(Pins.Refusal.DUPLICATE, Pins.update(l, 0, Pin("x", wiki.url)).refused)
        assertEquals("Tube", Pins.update(l, 0, Pin("Tube", yt.url)).list[0].title) // its own address again is fine
        assertEquals(listOf(wiki, yt, l[2]), Pins.move(l, 1, -1))
        assertEquals(l, Pins.move(l, 0, -1))
        assertEquals(l, Pins.move(l, 2, +1))
        assertEquals(listOf(yt, l[2]), Pins.remove(l, 1))
        assertEquals(l, Pins.remove(l, 7))
    }

    @Test fun labelLetterColourAndIconPlaces() {
        assertEquals("youtube.com", yt.label)
        assertEquals("Wiki", wiki.label)
        assertEquals("Y", yt.letter)
        assertEquals("E", Pin("", "https://m.espn.com").letter)
        assertEquals(yt.colorSlot, Pin("other", "https://www.youtube.com/watch").colorSlot)
        assertEquals(listOf("https://en.wikipedia.org/apple-touch-icon.png", "https://en.wikipedia.org/favicon.ico"), Pins.iconCandidates(wiki.url))
        assertEquals(listOf("http://router.local:8080/apple-touch-icon.png", "http://router.local:8080/favicon.ico"), Pins.iconCandidates("http://router.local:8080/x"))
        assertEquals(Pins.iconKey("https://www.youtube.com/a"), Pins.iconKey("https://youtube.com/b"))
    }

    /** AUD10 F7: the scheme check does not depend on the phone's language (Turkish lowercases "I" to a dotless i). */
    @Test fun schemeCheckIgnoresTheDefaultLocale() {
        val old = java.util.Locale.getDefault()
        try {
            java.util.Locale.setDefault(java.util.Locale("tr", "TR"))
            org.junit.Assert.assertTrue(Pins.isWeb("HTTPS://EXAMPLE.COM/"))
            org.junit.Assert.assertTrue(Pins.isWeb("HTTP://IBM.COM/"))
            org.junit.Assert.assertFalse(Pins.isWeb("FILE:///sdcard/x"))
        } finally { java.util.Locale.setDefault(old) }
    }
}
