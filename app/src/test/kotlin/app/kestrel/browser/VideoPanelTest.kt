package app.kestrel.browser

import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import app.kestrel.browser.ui.Pal
import app.kestrel.browser.ui.VideoPanel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** The "Save video" sheet: the source's name shown (tap to rename), one chosen format, one Download button, small files tucked away. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class VideoPanelTest {
    private val ctx: Context get() = RuntimeEnvironment.getApplication()
    private val downloads = ArrayList<Pair<String, String>>()

    private fun panel() = VideoPanel(ctx, Pal(ctx, false), object : VideoPanel.Listener { override fun download(choice: VideoPanel.Choice, stem: String) { downloads.add(choice.id to stem) } })

    private fun all(v: View, out: MutableList<View> = ArrayList()): List<View> { out.add(v); if (v is ViewGroup) for (i in 0 until v.childCount) all(v.getChildAt(i), out); return out }
    private fun texts(p: View): List<String> = all(p).filterIsInstance<TextView>().map { it.text.toString() }.filter { it.isNotEmpty() }
    private fun byText(p: View, startsWith: String): View = all(p).first { it is TextView && it.text.toString().startsWith(startsWith) }
    private fun clickAncestor(v: View) { var x: View? = v; while (x != null && !x.isClickable) x = x.parent as? View; assertNotNull("something clickable around '${(v as? TextView)?.text}'", x); x!!.performClick() }

    private fun choice(id: String, title: String, detail: String, stem: String, ext: String = "mp4", badge: String? = null) = VideoPanel.Choice(id, title, detail, stem, ext, id, badge = badge)

    private val rows = listOf(
        choice("f|1080", "1080p", "MP4  ·  148 MB  ·  2:31", "Holiday_Clip_1080p", badge = "THIS VIDEO"),
        choice("f|720", "720p", "MP4  ·  82 MB  ·  2:31", "Holiday_Clip_720p"),
        choice("f|aud", "Audio only", "M4A  ·  3 MB", "Holiday_Clip", ext = "m4a"),
    )
    private val other = listOf(choice("f|trk", "Video file", "MP4  ·  300 KB", "get", badge = null), choice("f|ad", "Video file", "MP4  ·  2 MB", "pre"))
    private fun model(extras: List<Pair<String, () -> Unit>> = emptyList()) = VideoPanel.Model("Great Holiday - site.example", rows, other, null, null, extras, sizeText = { c -> if (c.id == "f|1080") "148 MB" else "82 MB" })

    @Test fun showsTheSourcesNameTheBestFormatChosenAndOneDownloadButton() {
        val p = panel(); p.show(model())
        val t = texts(p)
        assertTrue(t.contains("Holiday_Clip_1080p.mp4")); assertTrue(t.contains("RENAME")); assertTrue(t.contains("1080p")); assertTrue(t.contains("THIS VIDEO"))
        assertTrue("the size is on the button", t.any { it.startsWith("Download") && it.contains("148 MB") })
    }

    @Test fun smallFilesAreTuckedAwayUntilAskedFor() {
        val p = panel(); p.show(model())
        assertFalse("closed: its rows are not there", texts(p).any { it.contains("300 KB") })
        clickAncestor(byText(p, "▸  Other files on this page (2)"))
        assertTrue("open now", texts(p).any { it.contains("300 KB") })
        assertTrue(texts(p).any { it.startsWith("▾  Other files") })
    }

    @Test fun choosingAnotherFormatChangesTheNameAndTheButtonAndDownloadUsesIt() {
        val p = panel(); p.show(model())
        clickAncestor(byText(p, "720p"))
        val t = texts(p)
        assertTrue(t.contains("Holiday_Clip_720p.mp4")); assertTrue(t.any { it.startsWith("Download") && it.contains("82 MB") })
        clickAncestor(byText(p, "Download"))
        assertEquals(listOf("f|720" to "Holiday_Clip_720p"), downloads)
    }

    @Test fun theChoiceSurvivesTheSheetBeingRedrawn() {
        val p = panel(); p.show(model())
        clickAncestor(byText(p, "720p"))
        p.show(model()) // a stream's quality list arrived: the sheet is redrawn with the same rows
        assertTrue(texts(p).contains("Holiday_Clip_720p.mp4"))
        // a row that disappears falls back to the first one
        p.show(VideoPanel.Model("x", rows.filter { it.id != "f|720" }, emptyList()))
        assertTrue(texts(p).contains("Holiday_Clip_1080p.mp4"))
    }

    @Test fun extraButtonsAreThereAndWork() {
        var copied = 0
        val p = panel(); p.show(model(listOf("Copy video address" to { copied++ })))
        clickAncestor(byText(p, "Copy video address"))
        assertEquals(1, copied)
    }

    // ---- AH3 F38 (W1, owner: "a copy symbol next to each resolution video source")
    private val copies = ArrayList<String>()
    private fun copyPanel(address: (VideoPanel.Choice) -> String?) = VideoPanel(ctx, Pal(ctx, false), object : VideoPanel.Listener {
        override fun download(choice: VideoPanel.Choice, stem: String) { downloads.add(choice.id to stem) }
        override fun copyAddress(choice: VideoPanel.Choice): String? = address(choice)
        override fun copy(choice: VideoPanel.Choice) { copies.add(address(choice)!!) }
        override fun copyPlain(choice: VideoPanel.Choice) { copies.add("plain " + address(choice)!!) }
    })
    private fun copyButtons(p: View) = all(p).filter { it.contentDescription?.startsWith("Copy link, ") == true }

    @Test fun everyVideoHasItsOwnCopyButtonAndTheRestOfTheSheetIsUntouched() {
        val p = copyPanel { "https://cdn.example/${it.id}.mp4" }; p.show(model())
        assertEquals(listOf("Copy link, 1080p", "Copy link, 720p", "Copy link, Audio only"), copyButtons(p).map { it.contentDescription.toString() })
        val before = texts(p)
        copyButtons(p)[1].performClick()
        assertEquals(listOf("https://cdn.example/f|720.mp4"), copies)
        assertEquals("the chosen quality, the name and the buttons stay", before, texts(p)); assertTrue(texts(p).contains("Holiday_Clip_1080p.mp4"))
        assertTrue("nothing is downloaded", downloads.isEmpty())
        clickAncestor(byText(p, "Download")); assertEquals(listOf("f|1080" to "Holiday_Clip_1080p"), downloads)
        clickAncestor(byText(p, "▸  Other files on this page (2)")); assertEquals("the small files too", 5, copyButtons(p).size)
    }

    @Test fun aRowWithoutAnAddressHasNoCopyButton() {
        val p = copyPanel { if (it.id == "f|720") null else "https://cdn.example/x" }; p.show(model())
        assertEquals(listOf("Copy link, 1080p", "Copy link, Audio only"), copyButtons(p).map { it.contentDescription.toString() })
        val plain = panel(); plain.show(model()); assertEquals("a listener that knows no addresses: the sheet as it was", 0, copyButtons(plain).size)
    }

    @Test fun aVideoThatCannotBeSavedCanStillBeCopied() {
        val p = copyPanel { "https://cdn.example/live.m3u8" }
        p.show(VideoPanel.Model("x", listOf(VideoPanel.Choice("l", "Live", "cannot be saved", "live", "mp4", "l", enabled = false)), emptyList()))
        copyButtons(p).single().performClick(); assertEquals(listOf("https://cdn.example/live.m3u8"), copies)
    }

    @Test fun holdingTheSymbolGivesThePlainLink() {
        val p = copyPanel { "https://cdn.example/${it.id}.mp4" }; p.show(model())
        assertTrue("the press is used up: no click follows it", copyButtons(p)[1].performLongClick())
        assertEquals(listOf("plain https://cdn.example/f|720.mp4"), copies); assertTrue(downloads.isEmpty())
        copyButtons(p)[1].performClick(); assertEquals("https://cdn.example/f|720.mp4", copies.last())
    }

    @Test fun theLinkIsHandedOverExactlyAsItIs() {
        val link = "https://cdn.example/v/720.mp4?a=1&b=%2F&sig=" + "Zz%3D".repeat(900) + "#t=3"
        val p = copyPanel { link }; p.show(model()); copyButtons(p)[0].performClick()
        assertEquals(link, copies.single())
        val flow = java.io.File("../geckoapp/src/main/kotlin/app/kestrel/browser/web/VideoFlow.kt").readText()
        val body = flow.substringAfter("private fun copyLink(").substringBefore("\n    }")
        assertTrue("the plain address as it is", body.contains("a.copyText(link, ")); assertFalse("the log line has the length, never the address", Regex("Health\\.log\\(.*\\\$link[^.]").containsMatchIn(body)); assertTrue(body.contains("if (!tab.isPrivateTab) Health.log"))
    }

    @Test fun anEmptySheetDoesNotOfferADownload() {
        val p = panel(); p.show(VideoPanel.Model("x", emptyList(), emptyList(), busy = "Reading the quality list…"))
        val b = byText(p, "Download")
        assertFalse(b.isEnabled)
        assertTrue(texts(p).contains("Reading the quality list…"))
    }
}
