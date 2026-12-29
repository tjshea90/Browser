package app.kestrel.browser

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import app.kestrel.browser.R
import app.kestrel.browser.data.Entry
import app.kestrel.browser.data.Prefs
import app.kestrel.browser.ui.*
import app.kestrel.browser.web.ErrorScreen
import app.kestrel.browser.web.Tab
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Duration

/** THM1: pictures and view trees of the browser's own screens, at the owner's tablet's size. Compiles against alpha175 and against the new code: the two folders are compared byte by byte. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [29], qualifiers = "w564dp-h916dp-port-170dpi", fontScale = 1.2f)
class ShotsTest {
    private val look = System.getProperty("shotlook") ?: ""
    private val out = File((System.getProperty("shots") ?: "/tmp/shots") + (if (look.isEmpty()) "" else "/$look")).apply { mkdirs() }
    private lateinit var a: Activity
    private val W = 600; private val H = 973

    private fun setUp() {
        val c = Robolectric.buildActivity(Activity::class.java)
        val st = Class.forName("app.kestrel.browser.R\$style").getField("Theme_Kestrel").getInt(null)
        c.get().setTheme(st)
        a = c.setup().get()
        if (look.isNotEmpty()) { // the new code only
            val looks = Class.forName("app.kestrel.browser.ui.Looks"); val inst = looks.getField("INSTANCE").get(null)
            looks.getMethod("forTest", String::class.java, Activity::class.java).invoke(inst, look, a)
        }
        if (Neon.mode != Neon.OFF) Neon.mode = Neon.STATIC
        if (Wisps.cached == null) Wisps.cached = Wisps.mask()
    }
    private fun idle() = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(300))

    private fun tree(v: View, sb: StringBuilder, depth: Int) {
        sb.append("  ".repeat(depth)).append(v.javaClass.simpleName).append(' ').append(v.left).append(',').append(v.top).append(' ').append(v.width).append('x').append(v.height)
            .append(" vis=").append(v.visibility).append(" cl=").append(v.isClickable).append(" en=").append(v.isEnabled).append(" a=").append(v.alpha).append(" pad=").append(v.paddingLeft).append('/').append(v.paddingTop).append('/').append(v.paddingRight).append('/').append(v.paddingBottom)
            .append(" d=").append(v.contentDescription ?: "").append(if (v is TextView) " t=" + v.text + " c=" + Integer.toHexString(v.currentTextColor) + " s=" + v.textSize else "").append('\n')
        if (v is ViewGroup) for (i in 0 until v.childCount) tree(v.getChildAt(i), sb, depth + 1)
    }

    private fun shot(name: String, v: View, w: Int = W, h: Int = H, wrap: Boolean = false) {
        val f = FrameLayout(a); a.setContentView(f)
        (v.parent as? ViewGroup)?.removeView(v)
        f.addView(v, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, if (wrap) FrameLayout.LayoutParams.WRAP_CONTENT else FrameLayout.LayoutParams.MATCH_PARENT))
        fun lay() { f.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)); f.layout(0, 0, w, h) }
        lay(); idle(); lay(); idle(); lay()
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(b); c.drawColor(0xFF808080.toInt()); f.draw(c)
        File(out, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val sb = StringBuilder(); tree(v, sb, 0); File(out, "$name.txt").writeText(sb.toString())
        f.removeAllViews()
    }

    private val dockL = object : DockListener {
        override fun onSubmit(text: String) {} ; override fun onUrlFocus(focused: Boolean) {} ; override fun onUrlText(text: String) {}
        override fun onBack() {} ; override fun onForward() {} ; override fun onHome() {} ; override fun onReloadOrStop() {} ; override fun onShields(anchor: View) {}
        override fun onNewTab() {} ; override fun onTabs() {} ; override fun onDownload() {} ; override fun onMenu(anchor: View) {}
    }
    private fun page(id: Long = 1, url: String = "https://en.wikipedia.org/wiki/Common_kestrel", title: String = "Common kestrel - Wikipedia") = Tab(id).apply { this.url = url; this.title = title; canGoBack = true; blocked.set(0, 12) }

    private fun dock(priv: Boolean, tab: Tab, n: Int, home: Boolean, dl: Int = 0, dot: Boolean = false): BottomDock {
        val d = BottomDock(a, Pal(a, false), dockL)
        if (priv) d.applyPal(Pal(a, true))
        d.bind(tab, n, true, home); d.setDownloadCount(dl); d.setMenuDot(dot); return d
    }
    /** The bars around an empty page, as the activity stacks them (the new code places them through Bars). */
    private fun browser(name: String, priv: Boolean, tab: Tab, home: Boolean, dl: Int = 0, dot: Boolean = false, w: Int = W, h: Int = H) {
        val root = FrameLayout(a); val col = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; clipChildren = false }
        val pal = Pal(a, priv)
        root.setBackgroundColor(pal.windowBg)
        val content = FrameLayout(a)
        val d = dock(priv, tab, 7, home, dl, dot)
        val bar = NeonBar(a, pal.accent, pal.accentHi); bar.progress = if (home) 0 else 40; Neon.pulse(bar.halo, 0.3f, 1f, 3400L)
        if (home) { val hv = HomeView(a, pal, "KESTREL", dockL); hv.applyPal(pal); hv.bindStats(12345, false); hv.bindPins(pins, emptyMap(), !priv); content.addView(hv, FrameLayout.LayoutParams(-1, -1)) }
        else content.addView(View(a).apply { setBackgroundColor(0xFFF3F1EC.toInt()) }, FrameLayout.LayoutParams(-1, -1))
        col.addView(content, LinearLayout.LayoutParams(-1, 0, 1f)); col.addView(bar, LinearLayout.LayoutParams(-1, a.dp(2))); col.addView(d, LinearLayout.LayoutParams(-1, -2))
        root.addView(col, FrameLayout.LayoutParams(-1, -1))
        if (look.isNotEmpty()) Class.forName("app.kestrel.browser.ui.Looks").let { it.getMethod("barsForTest", FrameLayout::class.java, LinearLayout::class.java, View::class.java, NeonBar::class.java, BottomDock::class.java).invoke(it.getField("INSTANCE").get(null), root, col, content, bar, d) }
        shot(name, root, w, h)
    }
    private val pins get() = listOf("https://news.example/" to "News", "https://en.wikipedia.org/" to "Wikipedia", "https://maps.example/" to "Maps").map { app.kestrel.core.home.Pin(it.second, it.first) }

    @Test fun bars() {
        setUp()
        browser("bars-page", false, page(), false, dl = 2, dot = true)
        browser("bars-private", true, page(), false)
        browser("bars-http", false, page(url = "http://plain.example/a/b?c=d").apply { loading = true }, false)
        browser("bars-wide", false, page(), false, w = 1088, h = 520)
        browser("bars-wide-private", true, page(), false, w = 1088, h = 520)
        browser("bars-split", false, page(), false, w = 330, h = 900)
        browser("home", false, Tab(1), true)
        browser("home-private", true, Tab(1), true)
        browser("home-wide", false, Tab(1), true, w = 1088, h = 520)
    }

    @Test fun sheets() {
        setUp()
        for (priv in listOf(false, true)) {
            val s = if (priv) "-private" else ""; val pal = Pal(a, priv)
            val items = listOf(MenuItemSpec(17, "Update available", null, R.drawable.ic_update, accent = true), MenuItemSpec(1, "New tab", null, R.drawable.ic_plus), MenuItemSpec(2, "New private tab", null, R.drawable.ic_mask), MenuItemSpec(3, "Find in page", null, R.drawable.ic_search), MenuItemSpec(9, "Desktop site", true, R.drawable.ic_desktop), MenuItemSpec(12, "Settings", null, R.drawable.ic_settings), MenuItemSpec(15, "Diagnostics", null, R.drawable.ic_pulse))
            shot("menu$s", SheetHost(a, pal).also { it.show(null, menuGrid(a, pal, items, 2) {}) })
            shot("shields$s", SheetHost(a, pal).also { sh -> ShieldsPanel(a, pal) {}.showIn(sh, "en.wikipedia.org", page(), app.kestrel.core.shield.ShieldSettings()) })
            shot("find$s", FindBar(a, pal, object : FindBar.Listener { override fun query(q: String) {} ; override fun next(forward: Boolean) {} ; override fun close() {} }).also { it.input.setText("kestrel"); it.setResult(1, 9) }, h = 60)
            shot("suggest$s", SuggestionList(a, pal, reverse = true) {}.also { it.bind("wiki", listOf(Entry("https://en.wikipedia.org/", "Wikipedia", 1, 1), Entry("https://wiki.example/", "A wiki", 1, 1)), listOf("wikipedia", "wikihow")) }, h = 420)
            shot("error$s", ErrorView(a, pal, object : ErrorView.Listener { override fun retry() {} ; override fun openSavedCopy() {} ; override fun backToSafety() {} ; override fun proceedUnsafeSsl(host: String) {} ; override fun continueHttp(httpUrl: String, host: String) {} ; override fun proceedDangerous(url: String, host: String) {} ; override fun openWifiSettings() {} }).also { it.show(ErrorScreen.Ssl("https://bad.example/", "bad.example", "The certificate has expired.", "Someone")) })
            shot("restore$s", RestoreOverlay(a, pal).also { it.show(null, "Opening example.org") })
            shot("pull$s", FrameLayout(a).also { f -> f.setBackgroundColor(0xFFF3F1EC.toInt()); val p = PullChip(a, pal); f.addView(p, FrameLayout.LayoutParams(-2, -2)); p.pull(200f, 1f, false) }, h = 200)
            shot("list$s", ListPanel(a, pal, object : ListPanel.Listener { override fun open(url: String) {} ; override fun delete(url: String) {} ; override fun clearData() {} ; override fun close() {} }).also { it.bind("History", listOf(Entry("https://en.wikipedia.org/", "Wikipedia", 1, 1), Entry("https://maps.example/x", "Maps", 1, 1)), true, "") })
        }
    }

    @Test fun grid() {
        setUp()
        val tabs = listOf(page(1), page(2, "https://news.example/today", "News of today"), Tab(3), page(4, "https://maps.example/", "Maps").apply { showHome = true }, page(5, "https://private.example/", "A private page"))
        fun g(sel: Int) = TabGrid(a, Pal(a, false), { it.id == 5L }, object : TabGrid.Listener { override fun select(tab: Tab) {} ; override fun close(tab: Tab) {} ; override fun newTab(privateTab: Boolean) {} ; override fun closeAll(privateTab: Boolean) {} ; override fun dismiss() {} ; override fun paneChanged(privateTab: Boolean) {} }).also { it.open(tabs, tabs[sel]) }
        shot("grid", g(0)); shot("grid-private", g(4)); shot("grid-wide", g(1), 1088, 520)
    }

    @Test fun panels() {
        setUp()
        app.kestrel.browser.Flavor.hasMiniNav = true; app.kestrel.browser.Flavor.hasScrollFeel = true; app.kestrel.browser.Flavor.hasPullRefresh = true
        SettingsView.forgetOpenSections()
        val sl = object : SettingsListener { override fun closeSettings() {} ; override fun prefsChanged() {} ; override fun clearBrowsingData() {} ; override fun resetSiteShields() {} ; override fun updateFiltersNow() {} ; override fun resetDataCounter() {} ; override fun filterStatus() = "ok" ; override fun dataUsed() = "1 MB" ; override fun aboutLines() = listOf("Kestrel" to "test") }
        shot("settings", SettingsView(a, Pal(a, false), Prefs.get(a), sl))
        val v = SettingsView(a, Pal(a, false), Prefs.get(a), sl)
        fun tap(x: View): Boolean { if (x is TextView && x.text.toString().equals("Search", true) ) { var p: View? = x; while (p != null && !p.hasOnClickListeners()) p = p.parent as? View; p?.performClick(); return true }; if (x is ViewGroup) for (i in 0 until x.childCount) if (tap(x.getChildAt(i))) return true; return false }
        tap(v)
        shot("settings-search", v)
        SettingsView.forgetOpenSections()
        val nav = MiniNav(a, Pal(a, false), object : MiniNav.Listener { override fun navBack() {} ; override fun navHome() {} ; override fun navForward() {} ; override fun navSubmit(text: String) {} ; override fun navOpenChanged(open: Boolean) {} })
        nav.setOpen(true, animate = false)
        shot("mininav", FrameLayout(a).also { it.setBackgroundColor(0xFFF3F1EC.toInt()); it.addView(nav, FrameLayout.LayoutParams(-1, -1)) })
        val pop = DownloadPopup(a, Pal(a, false), object : DownloadPopup.Listener { override fun openManager() {} ; override fun confirm(title: String, message: String, yes: String, then: () -> Unit) {} })
        shot("popup", FrameLayout(a).also { it.setBackgroundColor(0xFFF3F1EC.toInt()); it.addView(pop.view, FrameLayout.LayoutParams(-1, -1)); DownloadPopup::class.java.declaredMethods.first { m -> m.name.startsWith("showForTest") && !m.name.contains("default") }.invoke(pop, 3) })
        shot("clear", ClearDataPanel(a, Pal(a, false), object : ClearDataPanel.Listener { override val canKeep = true ; override fun loadSites(done: (List<app.kestrel.core.clear.KeepSites.Choice>) -> Unit) { done(emptyList()) } ; override fun clear(request: app.kestrel.core.clear.KeepSites.Request, done: (String) -> Unit) {} ; override fun close() {} }))
        shot("downloads", DownloadsScreen(a, Pal(a, false), object : DownloadsScreen.Listener { override fun open(v: app.kestrel.core.download.DownloadView) {} ; override fun share(v: app.kestrel.core.download.DownloadView) {} ; override fun confirm(title: String, message: String, yes: String, then: () -> Unit) {} ; override fun close() {} }))
        shot("downloadbar", DownloadBar(a, Pal(a, false), textSp = 11f, cutDp = 5f).also { it.fraction = 0.4f; it.text = "12 of 30 MB" }, h = 30)
    }
}
