package app.kestrel.browser

import app.kestrel.browser.data.BackupManager
import app.kestrel.browser.data.BrowserDb
import app.kestrel.browser.data.Prefs
import app.kestrel.browser.shield.Shields
import app.kestrel.core.backup.BackupCodec
import app.kestrel.core.backup.BackupData
import app.kestrel.core.backup.Mark
import app.kestrel.core.backup.TabRef
import app.kestrel.core.backup.Visit
import app.kestrel.core.shield.ShieldFlag
import app.kestrel.core.shield.SiteShields
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Settings > Back up and restore on the JVM: what goes into the file and what an install takes back from it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class BackupManagerTest {
    private val ctx get() = RuntimeEnvironment.getApplication()
    private lateinit var db: BrowserDb
    private lateinit var prefs: Prefs

    private fun sp() = Prefs::class.java.getDeclaredField("sp").also { it.isAccessible = true }.get(prefs) as android.content.SharedPreferences

    @Before fun fresh() {
        prefs = Prefs.get(ctx)
        sp().edit().clear().commit()
        db = BrowserDb(ctx)
        db.clearHistory()
        for (b in db.bookmarks()) db.removeBookmark(b.url)
        Shields.init(ctx)
        Shields.clearAll()
    }

    /** Prefs and the site store are process-wide singletons: leave them as the other test classes expect to find them (Google as the search engine, every Shields switch on, nothing saved). */
    @After fun leaveNothingBehind() {
        sp().edit().clear().commit()
        db.clearHistory(); for (b in db.bookmarks()) db.removeBookmark(b.url)
        Shields.clearAll()
    }

    private fun choose() {
        prefs.shieldAds = false; prefs.textZoom = 130; prefs.searchId = Prefs.ENGINES.last().id; prefs.neon = 1; prefs.dlLimitKBps = 500; prefs.clearOnExit = true
        db.addBookmark("https://bm.example/", "Bookmark")
        db.recordVisit("https://h.example/a", "History A"); db.recordVisit("https://h.example/a", "History A")
        Shields.setOverride("site.example", SiteShields(ShieldFlag.ADS, 0))
    }

    @Test fun theChoicesBookmarksHistorySiteShieldsAndTabsAllMakeItIntoTheFile() {
        choose()
        val d = BackupManager.build(db, prefs, listOf(TabRef("https://t.example/", "T")), "Kestrel test", now = 1_700_000_000_000L)
        assertEquals(false, d.settings["sh_ads"]); assertEquals(130L, d.settings["text_zoom"]); assertEquals(1L, d.settings["neon"]); assertEquals(true, d.settings["clear_exit"])
        assertEquals(listOf("https://bm.example/"), d.bookmarks.map { it.url })
        assertEquals(listOf("https://h.example/a"), d.history.map { it.url }); assertEquals(2, d.history[0].visits)
        assertTrue(d.siteShields.startsWith("site.example\t"))
        assertEquals(1, d.tabs.size)
        assertEquals("Kestrel test", d.app)
    }

    @Test fun onlyChoicesThatWereReallyMadeAreCarried_anUntouchedDefaultStaysADefault() {
        prefs.textZoom = 120
        val d = BackupManager.build(db, prefs, emptyList(), "x")
        assertEquals(setOf("text_zoom"), d.settings.keys)
    }

    @Test fun aRestoreOnAFreshInstallBringsEverythingBackAndTheCountsSayWhat() {
        choose()
        val text = BackupCodec.encode(BackupManager.build(db, prefs, listOf(TabRef("https://t.example/", "T")), "x"))
        // an "uninstall first": a new install has nothing
        sp().edit().clear().commit(); db.clearHistory(); for (b in db.bookmarks()) db.removeBookmark(b.url); Shields.clearAll()
        assertEquals(100, prefs.textZoom); assertTrue(prefs.shieldAds); assertTrue(db.bookmarks().isEmpty()); assertNull(Shields.overrideFor("site.example"))
        val c = BackupManager.restore(db, prefs, BackupCodec.decode(text))
        assertEquals(1, c.bookmarks); assertEquals(1, c.history); assertEquals(1, c.sites); assertEquals(1, c.tabs); assertTrue(c.settings >= 6)
        assertFalse(prefs.shieldAds); assertEquals(130, prefs.textZoom); assertEquals(Prefs.ENGINES.last().id, prefs.searchId); assertEquals(1, prefs.neon); assertEquals(500, prefs.dlLimitKBps); assertTrue(prefs.clearOnExit)
        assertEquals(listOf("https://bm.example/"), db.bookmarks().map { it.url })
        assertEquals(2, db.history(10).single { it.url == "https://h.example/a" }.visits)
        assertEquals(SiteShields(ShieldFlag.ADS, 0), Shields.overrideFor("site.example"))
    }

    /** ACC1: the website accounts are in the file by name; they are ADDED to the ones that are here, and ids of removed accounts mean something on this tablet only. */
    @Test fun websiteAccountsAreAddedByARestoreNeverReplaced() {
        val red = "a11111111111"; val blue = "b22222222222"; val site = "shop.example"
        val here = app.kestrel.core.account.SiteAccounts.NONE.add(red, site, "Red", "Mine").list.add(blue, site, "Blue").list
        app.kestrel.browser.data.Accounts.reload(); app.kestrel.browser.data.Accounts.set(ctx, here.remove(blue))
        val file = BackupCodec.encode(BackupManager.build(db, prefs, listOf(TabRef("https://shop.example/", "T"), TabRef("https://shop.example/", "T", red)), "x"))
        assertFalse(file.contains(blue)); val d = BackupCodec.decode(file); assertEquals(listOf("", red), d.tabs.map { it.account })
        sp().edit().clear().commit(); app.kestrel.browser.data.Accounts.reload()
        val green = "c33333333333"; app.kestrel.browser.data.Accounts.set(ctx, app.kestrel.core.account.SiteAccounts.NONE.add(green, site, "Green", "Me").list)
        prefs.restoreBackup(d.settings); prefs.restoreBackup(d.settings)
        assertEquals(listOf("Me", "Green", "Red"), app.kestrel.browser.data.Accounts.get(ctx).linesFor(site).map { it.name })
        prefs.restoreBackup(mapOf("site_accounts" to "A\tnot an id\tx\ty\nrubbish")); assertEquals(2, app.kestrel.browser.data.Accounts.get(ctx).added.size)
        prefs.restoreBackup(mapOf("site_accounts" to 5L)); assertEquals(2, app.kestrel.browser.data.Accounts.get(ctx).added.size)
        sp().edit().clear().commit(); app.kestrel.browser.data.Accounts.reload()
        assertFalse("nobody without accounts gets a new line in the file", BackupCodec.encode(BackupManager.build(db, prefs, emptyList(), "x")).contains("site_accounts"))
    }

    @Test fun restoringTwiceDoesNotDuplicateAndKeepsTheLargerVisitCount() {
        choose()
        val d = BackupCodec.decode(BackupCodec.encode(BackupManager.build(db, prefs, emptyList(), "x")))
        val again = BackupManager.restore(db, prefs, d)
        assertEquals("the bookmark and the history entry already exist", 0, again.bookmarks)
        assertEquals(0, again.history)
        assertEquals(1, db.bookmarks().size); assertEquals(1, db.history(10).size)
        db.recordVisit("https://h.example/a", "History A") // 3 visits now
        BackupManager.restore(db, prefs, d)
        assertEquals("a restore never lowers a count", 3, db.history(10).single().visits)
    }

    @Test fun anExistingBookmarkKeepsItsCurrentTitleAndHistoryTimeNeverGoesBack() {
        db.addBookmark("https://bm.example/", "Mine now")
        val old = BackupData(1L, "x", emptyMap(), "", listOf(Mark("https://bm.example/", "From the file", 5L)), listOf(Visit("https://h.example/", "H", 9, 100L)), emptyList())
        BackupManager.restore(db, prefs, old)
        assertEquals("Mine now", db.bookmarks().single().title)
        db.recordVisit("https://h.example/", "H")
        val last = db.history(10).single().last
        BackupManager.restore(db, prefs, old)
        assertTrue("the later time stays", db.history(10).single().last >= last)
        assertEquals("the larger count wins: 9 from the file, 10 after one more visit", 10, db.history(10).single().visits)
    }

    /** AUD9 K3/K5: Home pins (over 200 characters), the kept-signed-in sites and the Settings rows that were missing all survive a real file; a damaged pin list is cleaned, never trusted. */
    @Test fun pinsKeptSitesAndTheFormerlyMissingRowsSurviveAFile_andADamagedPinListIsCleaned() {
        val pins = (1..5).joinToString("\n") { "Site $it\thttps://www.example$it.com/" + "p".repeat(60) }
        prefs.homePins = pins; prefs.keepSites = "mail.example,bank.example"; prefs.videoPicture = app.kestrel.core.media.VideoPicture.LAST
        prefs.shieldScripts = false; prefs.glideTyping = false; prefs.fullscreenBars = 1; prefs.videoControls = 2
        val file = BackupCodec.encode(BackupManager.build(db, prefs, emptyList(), "x"))
        sp().edit().clear().commit()
        prefs.restoreBackup(BackupCodec.decode(file).settings)
        assertEquals(pins, prefs.homePins); assertEquals("mail.example,bank.example", prefs.keepSites)
        assertEquals(app.kestrel.core.media.VideoPicture.LAST, prefs.videoPicture)
        assertFalse(prefs.shieldScripts); assertFalse(prefs.glideTyping); assertEquals(1, prefs.fullscreenBars); assertEquals(2, prefs.videoControls)

        prefs.restoreBackup(mapOf("home_pins" to "A\thttps://a.example/\nbroken line\nB\tjavascript:alert(1)\nC\thttps://a.example\n" + (1..9).joinToString("\n") { "S$it\thttps://s$it.example/" }))
        val back = app.kestrel.core.home.Pins.decode(prefs.homePins)
        assertEquals(app.kestrel.core.home.Pins.MAX, back.size)
        assertEquals("https://a.example/", back[0].url)
        assertFalse(prefs.homePins.contains("javascript:")); assertFalse(prefs.homePins.contains("broken line"))

        for (k in listOf("sh_scripts", "skip_video_ads", "tap_seek", "instant_back", "extra_tracker_lists", "last_look", "light_motion", "mini_nav_toggle", "glide_typing", "key_haptics",
                "fs_turn2", "fs_bars", "fs_controls", "video_controls", "keep_sites", "keep_sites_off", "home_pins")) assertTrue(k, k in BackupManager.KEYS)
    }

    @Test fun aFileCanNeverSetAnythingOutsideTheListOrOutOfRange() {
        val evil = mapOf<String, Any>(
            "phone_code" to "123456", "phone_mode" to 2L, "eng_ext" to false, "blocked_total" to 5L, "upd_sig" to "x", // keys that are not carried
            "text_zoom" to 99999L, "neon" to -3L, "web_dark" to 7L, "search" to "no-such-engine", "https" to "WHATEVER", "data_saver" to "?", // out of range / not allowed values
            "sh_ads" to "yes", "dl_active" to true, // wrong types
            "net_doh" to false, // fine
        )
        val n = prefs.restoreBackup(evil)
        assertEquals(1, n)
        assertFalse(prefs.dohOn)
        assertEquals(100, prefs.textZoom); assertEquals(2, prefs.neon); assertEquals(0, prefs.webDark)
        assertEquals("", prefs.phoneCode); assertEquals(0, prefs.phoneMode); assertEquals(0L, prefs.blockedTotal)
        assertEquals(Prefs.ENGINES[0].id, prefs.searchId); assertTrue(prefs.shieldAds)
    }

    @Test fun theSwitchesOfTheExternalReviewDefaultToSafeValuesAndSurviveABackup() {
        // an untouched install: the link look-ups and the font fallback (clear gains, small stated cost) on, every other experiment off, the zoom-to-field as the engine has it, double-tap zoom off
        assertTrue(prefs.labDnsPrefetch); assertFalse(prefs.labBuffer); assertTrue(prefs.labFontDelay); assertEquals(0, prefs.labSpec)
        assertFalse(prefs.labWifiBoost); assertFalse(prefs.labHelperUnderVpn); assertFalse(prefs.doubleTapZoom); assertTrue(prefs.inputAutoZoom)
        prefs.labDnsPrefetch = false; prefs.labFontDelay = false; prefs.labSpec = 2; prefs.doubleTapZoom = true; prefs.inputAutoZoom = false; prefs.labHelperUnderVpn = true; prefs.labWifiBoost = true; prefs.shieldEmbeds = false
        val d = BackupManager.build(db, prefs, emptyList(), "x")
        assertEquals(false, d.settings["lab_dns"]); assertEquals(false, d.settings["lab_font"]); assertEquals(2L, d.settings["lab_spec"]); assertEquals(true, d.settings["tap_zoom"]); assertEquals(false, d.settings["input_zoom"])
        assertEquals(true, d.settings["lab_helper_vpn"]); assertEquals(true, d.settings["lab_wifi"])
        assertEquals(false, d.settings["sh_embeds"])
        val text = BackupCodec.encode(d)
        sp().edit().clear().commit()
        BackupManager.restore(db, prefs, BackupCodec.decode(text))
        assertFalse(prefs.labDnsPrefetch); assertFalse(prefs.labFontDelay); assertEquals(2, prefs.labSpec); assertTrue(prefs.doubleTapZoom); assertFalse(prefs.inputAutoZoom); assertTrue(prefs.labHelperUnderVpn); assertTrue(prefs.labWifiBoost); assertFalse(prefs.shieldEmbeds)
        prefs.labSpec = 7
        assertEquals("out of range values are clamped", 2, prefs.labSpec)
    }

    @Test fun theVideoSwitchesDefaultToTheBrowserNormsAndSurviveABackup() {
        // an untouched install: muted autoplay allowed, formats automatic, DRM asks, page animations normal
        assertTrue(prefs.videoMutedAutoplay); assertEquals(0, prefs.videoCodecs); assertEquals(0, prefs.videoDrm); assertFalse(prefs.calmPages); assertFalse("PDF1: a PDF downloads by default", prefs.pdfInPage); assertFalse(prefs.videoFps30); assertEquals(0, prefs.videoCap); assertTrue("ANS53: no video starts or loads by itself, by default", prefs.videoPressToPlay); assertEquals("ANS54e: web videos play in Kestrel's own player by default", 0, prefs.webVideoMode)
        prefs.videoMutedAutoplay = false; prefs.videoCodecs = 1; prefs.videoDrm = 1; prefs.calmPages = true; prefs.pdfInPage = true; prefs.videoFps30 = true; prefs.videoCap = 3; prefs.videoPressToPlay = false; prefs.webVideoMode = 2
        val d = BackupManager.build(db, prefs, emptyList(), "x")
        assertEquals(false, d.settings["vid_muted_auto"]); assertEquals(1L, d.settings["vid_codecs"]); assertEquals(1L, d.settings["vid_drm"]); assertEquals(true, d.settings["calm_pages"]); assertEquals(true, d.settings["pdf_in_page"]); assertEquals(true, d.settings["vid_fps30"]); assertEquals(3L, d.settings["video_cap"]); assertEquals(false, d.settings["vid_press_play"]); assertEquals(2L, d.settings["web_in_kestrel"])
        val text = BackupCodec.encode(d)
        sp().edit().clear().commit()
        BackupManager.restore(db, prefs, BackupCodec.decode(text))
        assertFalse(prefs.videoMutedAutoplay); assertEquals(1, prefs.videoCodecs); assertEquals(1, prefs.videoDrm); assertTrue(prefs.calmPages); assertTrue(prefs.pdfInPage); assertTrue(prefs.videoFps30); assertEquals(3, prefs.videoCap); assertFalse(prefs.videoPressToPlay); assertEquals(2, prefs.webVideoMode)
        prefs.videoCodecs = 9; prefs.videoDrm = 5
        assertEquals("out of range values are clamped", 2, prefs.videoCodecs); assertEquals(1, prefs.videoDrm); prefs.videoCap = 9; assertEquals(4, prefs.videoCap)
    }

    @Test fun theDescriptionIsPlainAndGetsTheGrammarRight() {
        assertEquals("1 bookmark, 1 history entry, 1 setting and 1 open tab", BackupManager.describe(1, 1, 1, 0, 1))
        assertEquals("0 bookmarks, 3,400 history entries, 18 settings, 5 site choices and 6 open tabs", BackupManager.describe(0, 3400, 18, 5, 6))
    }

    @Test fun theFileNameIsDatedAndFriendly() {
        assertEquals("Kestrel backup 2023-11-14.json", BackupManager.fileName(1_699_999_999_000L))
    }

    @Test fun historyInTheFileIsCappedToTheMostRecent() {
        for (i in 0 until BackupManager.HISTORY_LIMIT + 20) db.importHistory(listOf(Visit("https://h.example/$i", "t", 1, 1_000L + i)))
        val d = BackupManager.build(db, prefs, emptyList(), "x")
        assertEquals(BackupManager.HISTORY_LIMIT, d.history.size)
        assertEquals("the newest first", "https://h.example/${BackupManager.HISTORY_LIMIT + 19}", d.history[0].url)
    }

    private fun assertNull(o: Any?) = org.junit.Assert.assertNull(o)

    /** THM1: the look and what was moved in each one come back; a file can only bring a layout that works, and never an unknown look. */
    @Test fun theLookAndTheMovedButtonsAreInTheFileAndADamagedOneCannotBreakTheBars() {
        val tide = app.kestrel.core.look.Themes.TIDE
        val mine = tide.layout.addButton(app.kestrel.core.look.Feature.SHARE).copy(buttons = app.kestrel.core.look.Edge.RIGHT)
        prefs.lookTheme = "tide"; prefs.setLookLayout(tide, mine)
        val text = BackupCodec.encode(BackupManager.build(db, prefs, emptyList(), "x"))
        sp().edit().clear().commit()
        assertEquals(tide.layout, prefs.lookLayout(tide))
        val back = BackupCodec.decode(text)!!
        assertEquals(2, prefs.restoreBackup(back.settings))
        assertEquals("tide", prefs.lookTheme); assertEquals(mine, prefs.lookLayout(tide))
        prefs.restoreBackup(mapOf("look_theme" to "nonsense", "look_l_tide" to "1;bar=address,nothing;b=x", "look_l_other" to "1;"))
        assertEquals("an unknown look is ignored", "tide", prefs.lookTheme)
        assertTrue(app.kestrel.core.look.Feature.MENU in prefs.lookLayout(tide).bar); assertFalse(sp().contains("look_l_other"))
    }
}
