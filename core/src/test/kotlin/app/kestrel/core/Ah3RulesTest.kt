package app.kestrel.core

import app.kestrel.core.backup.BackupCodec
import app.kestrel.core.clear.KeepSites
import app.kestrel.core.courier.JsonStreamStore
import app.kestrel.core.download.DlState
import app.kestrel.core.download.ProbeRead
import app.kestrel.core.livediag.DiagScrub
import app.kestrel.core.livediag.PrivateScrub
import app.kestrel.core.media.StreamRec
import app.kestrel.core.prompt.DateField
import app.kestrel.core.session.Session
import app.kestrel.core.session.SessionCodec
import app.kestrel.core.session.TabRecord
import app.kestrel.core.url.UrlParts
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.InputStream
import java.time.LocalDate

/** AH3 (research/AIHUB_AUDIT_2026-12-31.md): F9, F12, F14, F16, F17, F30, F36. */
class Ah3RulesTest {
    @get:Rule val tmp = TemporaryFolder()

    // ---- F9
    /** One byte a call, one second each. */
    private class Drip(val size: Int, val clock: LongArray) : InputStream() {
        var given = 0
        override fun read(): Int = throw UnsupportedOperationException()
        override fun read(b: ByteArray, off: Int, len: Int): Int { clock[0] += 1000L; if (given >= size) return -1; b[off] = (given++ and 0x7f).toByte(); return 1 }
    }

    @Test fun aServerThatSendsAByteASecondEndsAtTheTimeLimit() {
        val t = longArrayOf(0); val d = Drip(100_000, t)
        assertNull(ProbeRead.all(d, 1_000_000, 25_000) { t[0] }); assertTrue("${d.given}", d.given in 25..27)
        val t2 = longArrayOf(0); val d2 = Drip(100_000, t2)
        assertEquals("what came is kept", d2.let { ProbeRead.part(it, 0, 4096, 25_000) { t2[0] }!!.size }, d2.given); assertTrue(d2.given in 25..27)
        val t3 = longArrayOf(0)
        assertEquals(10, ProbeRead.all(Drip(10, t3), 100, 25_000) { t3[0] }!!.size)
    }

    @Test fun aServerThatIgnoresRangeIsNotReadThroughToAFarPlace() {
        val body = object : InputStream() { var asked = 0; override fun read(): Int { asked++; return 1 }; override fun read(b: ByteArray, off: Int, len: Int): Int { asked++; return len } }
        assertNull(ProbeRead.part(body, 50L * 1024 * 1024, 4096, 25_000)); assertEquals("not one read", 0, body.asked)
        val bytes = ByteArray(200_000) { (it % 251).toByte() }
        assertArrayEquals(bytes.copyOfRange(100_000, 104_096), ProbeRead.part(bytes.inputStream(), 100_000, 4096, 25_000))
        assertNull(ProbeRead.all(ByteArray(101).inputStream(), 100, 25_000)); assertNull(ProbeRead.all(ByteArray(0).inputStream(), 100, 25_000))
    }

    // ---- F12
    private fun tab(id: Long, url: String = "https://e.example/$id", last: Long = id, group: Long = 0L) = TabRecord(id, url, "t", last, 0, false, group = group)
    private fun again(s: Session) = SessionCodec.decode(SessionCodec.encode(s))!!

    @Test fun aLongAddressComesBackAndAnEndlessOneCostsOnlyItself() {
        val long = "https://e.example/?q=" + "a".repeat(5_000); val endless = "https://e.example/?q=" + "a".repeat(20_000)
        assertEquals(listOf(1L, 2L), again(Session(listOf(tab(1, long), tab(2), tab(3, endless)), 1)).tabs.map { it.id })
        assertEquals(long, again(Session(listOf(tab(1, long)), 1)).tabs[0].url)
        assertEquals("the backup file has the same limit", SessionCodec.MAX_URL, BackupCodec.MAX_URL)
    }

    @Test fun withTooManyTabsTheOpenOneAndTheLastUsedStayInTheirOrder() {
        val n = SessionCodec.MAX_TABS + 20L
        val back = again(Session((1..n).map { tab(it, last = if (it == n) 0 else 1_000 - it) }, n))
        assertEquals(SessionCodec.MAX_TABS, back.tabs.size); assertEquals(n, back.selectedId)
        assertEquals((1L until SessionCodec.MAX_TABS).toList() + n, back.tabs.map { it.id })
    }

    @Test fun thePagesOfOneTabAreKeptOrLeftOutTogether() {
        val max = SessionCodec.MAX_TABS
        val many = (1L until max).map { tab(it, last = 5_000 - it) } + listOf(tab(900, last = 10, group = 7), tab(901, last = 11, group = 7))
        val ids = again(Session(many, 1)).tabs.map { it.id }
        assertEquals("only one place was left: neither page of the pair", 0, ids.count { it >= 900 })
        assertEquals("the open one brings its other page", 2, again(Session(many, 901)).tabs.count { it.id >= 900 })
    }

    // ---- F14
    @Test fun everyKeptSiteIsOnTheListHoweverManyThereAre() {
        val kept = (1..45).map { "kept$it.example" }.toSet()
        val out = KeepSites.suggest((1..80).map { KeepSites.Evidence("site$it.example", visits = 30, loginCookie = true, hasData = true) }, kept, emptySet())
        assertTrue(out.map { it.site }.containsAll(kept)); assertTrue(out.filter { it.site in kept }.all { it.ticked })
    }

    // ---- F16
    @Test fun aNameAndPasswordBeforeTheSiteAreTakenOutAndTheSiteStaysTheSame() {
        assertEquals("https://b.example/x", UrlParts.withoutUserinfo("https://user:secret@b.example/x"))
        val odd = "https://a.example\\@b.example/"
        assertEquals("the browser reads this as a page of a.example", "a.example", UrlParts.hostOf(odd))
        assertEquals("a.example", UrlParts.hostOf(UrlParts.withoutUserinfo(odd)))
    }

    // ---- F17
    @Test fun aSiteWhoseNameBeginsLikeCodeIsStillASite() {
        assertEquals("from app.slack.com ok", DiagScrub.line("from app.slack.com/client/T1/C2 ok"))
        assertEquals("from news.example.org ok", DiagScrub.line("from news.example.org:8080/some/path?x=1 ok"))
        assertEquals("port alone stays", "to news.example.org:443", DiagScrub.line("to news.example.org:443"))
        for (h in listOf("app.slack.com", "java.com", "android.com", "app.slack.com/client/T1", "sun.example.org")) assertEquals(h, "open <site> now", PrivateScrub.line("open $h now"))
        val code = "at org.mozilla.gecko.GeckoThread and java.lang.IllegalStateException in app.kestrel.browser.gecko"
        assertEquals(code, DiagScrub.line(code)); assertEquals(code, PrivateScrub.line(code))
    }

    // ---- F30
    @Test fun aDateFieldIsReadAndAnsweredInTheFormThePageUses() {
        val k = DateField.Kind.DATETIME; val d = LocalDate.of(2027, 2, 3)
        assertEquals("2027-02-03", DateField.text(DateField.Kind.DATE, d, 9, 5)); assertEquals("09:05", DateField.text(DateField.Kind.TIME, d, 9, 5))
        assertEquals("2027-02-03T09:05", DateField.text(k, d, 9, 5)); assertEquals("2027-02", DateField.text(DateField.Kind.MONTH, d, 9, 5))
        for (kind in DateField.Kind.values()) {
            val t = DateField.text(kind, d, 9, 5); val m = DateField.parse(kind, t)!!
            assertEquals(t, DateField.text(kind, m.toLocalDate(), m.hour, m.minute))
            for (bad in listOf(null, "", "x", "2027-13-40", "25:99")) assertNull("$kind $bad", DateField.parse(kind, bad))
        }
        val old = java.util.Locale.getDefault()
        try { java.util.Locale.setDefault(java.util.Locale.forLanguageTag("ar-EG")); assertEquals("2027-02-03T09:05", DateField.text(k, d, 9, 5)) } finally { java.util.Locale.setDefault(old) }
        assertEquals(LocalDate.of(2028, 2, 29), DateField.lastDay(DateField.Kind.MONTH, LocalDate.of(2028, 2, 1))); assertEquals(d, DateField.lastDay(DateField.Kind.DATE, d))
    }

    // ---- F36
    @Test fun anUnchangedPlaylistIsWrittenOnceAndAChangedOneAgain() {
        val dir = tmp.newFolder("streams"); val st = JsonStreamStore(dir)
        val text = "#EXTM3U " + "a".repeat(1000)
        val r = StreamRec(1_000_000_001L).also { it.url = "https://cdn.test/a.m3u8"; it.state = DlState.RUNNING; it.playlistText = text }
        st.save(r)
        val f = dir.walkTopDown().first { it.isFile && it.readText() == text }
        f.writeText("b".repeat(text.length))                                            // a mark: a second write would remove it
        st.save(r); st.save(r.snapshot()); assertEquals("not written again", 'b', f.readText()[0])
        r.playlistText = "#EXTM3U " + "c".repeat(1000)                                   // as long as before
        st.save(r); assertEquals(r.playlistText, f.readText())
        f.delete(); st.save(r); assertEquals("a lost file comes back", r.playlistText, f.readText())
        assertEquals(r.playlistText, JsonStreamStore(dir).loadAll().single().playlistText)
    }
}
