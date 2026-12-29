package app.kestrel.browser.ui

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.Switch
import android.widget.TextView
import app.kestrel.browser.R
import app.kestrel.browser.data.Prefs
import app.kestrel.browser.web.Tab
import app.kestrel.core.look.BarSize
import app.kestrel.core.look.Edge
import app.kestrel.core.look.Feature
import app.kestrel.core.look.HomePart
import app.kestrel.core.look.Layout
import app.kestrel.core.look.Themes
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Duration

/**
 * THM1 (owner 2026-12-29): the looks and the editor on the real views, at the owner's tablet's size: every button is there, can be hit and does its own thing in every look and in customized layouts, upright and sideways;
 * the page view is never taken out of its parent; choices are saved, survive damage, and one tap puts everything back. With -Dshots=DIR the screens are also written as pictures.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [29], qualifiers = "w564dp-h916dp-port-170dpi", fontScale = 1.2f)
class LooksTest {
    private lateinit var a: Activity
    private lateinit var prefs: Prefs
    private val did = ArrayList<String>()
    private val W = 600; private val H = 973

    private val dockL = object : DockListener {
        override fun onSubmit(text: String) { did += "submit" } ; override fun onUrlFocus(focused: Boolean) {} ; override fun onUrlText(text: String) {}
        override fun onBack() { did += "back" } ; override fun onForward() { did += "fwd" } ; override fun onHome() { did += "home" } ; override fun onReloadOrStop() { did += "reload" } ; override fun onShields(anchor: View) { did += "shields" }
        override fun onNewTab() { did += "new" } ; override fun onTabs() { did += "tabs" } ; override fun onDownload() { did += "video" } ; override fun onMenu(anchor: View) { did += "menu" }
        override fun onFeature(f: Feature) { did += f.code }
    }

    @Before fun setUp() {
        val c = Robolectric.buildActivity(Activity::class.java); c.get().setTheme(R.style.Theme_Kestrel); a = c.setup().get()
        prefs = Prefs.get(a)
        prefs.lookTheme = ""; for (t in Themes.ALL) prefs.setLookLayout(t, t.layout)
        Looks.load(prefs)
    }
    @After fun back() { Looks.set(Themes.DEFAULT); Neon.mode = Neon.PULSE }

    private fun idle(ms: Long = 300) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))
    private fun page() = Tab(1).apply { url = "https://en.wikipedia.org/wiki/Common_kestrel"; title = "Common kestrel"; canGoBack = true; canGoForward = true; blocked.set(0, 12) }

    /** The window as the browser stacks it, with a plain view for the page. */
    private inner class Window(val w: Int = W, val h: Int = H) {
        val frame = FrameLayout(a)
        val root = FrameLayout(a)
        val column = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; clipChildren = false }
        val content = FrameLayout(a)
        val pageView = View(a).apply { setBackgroundColor(0xFFF3F1EC.toInt()) }
        var pageDetached = 0
        val pal = Pal(a, false)
        val dock = BottomDock(a, pal, dockL)
        val line = NeonBar(a, pal.accent, pal.accentHi).apply { if (!Looks.theme.glow) setColors(pal.accent, pal.accentHi, pal.divider) }
        val bars: Bars
        init {
            pageView.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener { override fun onViewAttachedToWindow(v: View) {} ; override fun onViewDetachedFromWindow(v: View) { pageDetached++ } })
            root.setBackgroundColor(pal.windowBg)
            content.addView(pageView, FrameLayout.LayoutParams(-1, -1))
            column.addView(content, LinearLayout.LayoutParams(-1, 0, 1f)); column.addView(line, LinearLayout.LayoutParams(-1, a.dp(2))); column.addView(dock, LinearLayout.LayoutParams(-1, -2))
            root.addView(column, FrameLayout.LayoutParams(-1, -1))
            bars = Bars(root, column, content, line, dock); bars.place()
            frame.addView(root, FrameLayout.LayoutParams(-1, -1)); a.setContentView(frame); root.isFocusableInTouchMode = true; root.requestFocus()
            dock.bind(page(), 7, true, false); lay()
        }
        fun lay(w: Int = this.w, h: Int = this.h) { frame.layoutParams = frame.layoutParams.also { it.width = w; it.height = h } /* the activity's own layout passes keep this size */; repeat(3) { frame.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)); frame.layout(0, 0, w, h); idle(50) } }
        fun apply(l: Layout) { Looks.set(Looks.theme, l); dock.setLayout(Looks.layout); bars.place(); dock.bind(page(), 7, true, false); lay() }
        fun save(name: String) { val dir = System.getProperty("shots") ?: return; val b = Bitmap.createBitmap(frame.width, frame.height, Bitmap.Config.ARGB_8888); frame.draw(Canvas(b)); File(dir).mkdirs(); File(dir, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        fun buttons(): List<View> { val out = ArrayList<View>(); fun walk(v: View) { if (v.visibility != View.VISIBLE) return; if (v.isClickable && v !is android.widget.EditText && v.contentDescription != null) out += v; if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i)) }; walk(dock); dock.strip?.takeIf { it.parent != null }?.let { walk(it) }; return out }
        fun at(v: View): IntArray { val p = IntArray(2); v.getLocationInWindow(p); val f = IntArray(2); frame.getLocationInWindow(f); return intArrayOf(p[0] - f[0], p[1] - f[1]) }
        /** A real touch in the middle of [v], through the whole window: what is on top gets it. */
        fun tap(v: View) { val p = at(v); touch(p[0] + v.width / 2f, p[1] + v.height / 2f) }
        fun touch(x: Float, y: Float) { val t = SystemClock.uptimeMillis(); for (act in intArrayOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) { val e = MotionEvent.obtain(t, t + 20, act, x, y, 0); frame.dispatchTouchEvent(e); e.recycle() }; idle(100) }
        fun find(desc: String): View? { fun walk(v: View): View? { if (v.contentDescription?.toString()?.startsWith(desc) == true) return v; if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))?.let { return it }; return null }; return walk(frame) }
    }

    private val names = mapOf("back" to "Back", "fwd" to "Forward", "home" to "Home", "new" to "New tab", "tabs" to "Tabs", "video" to "Download video", "menu" to "Menu", "reload" to "Reload", "shields" to "Shields")

    /** Every button of the layout is on the screen, big enough, on nobody else's place, and a touch on it does its own thing and nothing else. */
    private fun check(what: String, win: Window, l: Layout, least: Int = 44) {
        val want = (l.barButtons.map { it.code } + l.inAddress.map { it.code })
        val seen = HashMap<String, View>()
        for (v in win.buttons()) {
            did.clear(); win.tap(v)
            assertEquals("$what: one touch on '${v.contentDescription}' does one thing", 1, did.size)
            seen[did[0]] = v
            assertTrue("$what: '${v.contentDescription}' is ${v.width}x${v.height}", v.width >= a.dp(least) && v.height >= a.dp(least))
            val p = win.at(v); assertTrue("$what: '${v.contentDescription}' is on the screen", p[0] >= 0 && p[1] >= 0 && p[0] + v.width <= win.frame.width && p[1] + v.height <= win.frame.height)
        }
        assertEquals("$what: all there, none twice", want.sorted(), seen.keys.sorted())
        for ((code, v) in seen) names[code]?.let { assertTrue("$what: $code is called ${v.contentDescription}", v.contentDescription.toString().startsWith(it)) }
        assertEquals("$what: the page view stayed where it was", 0, win.pageDetached)
        assertTrue("$what: the address field can be used", win.dock.urlField.isShown && win.dock.urlField.width >= a.dp(80))
        assertTrue("$what: the page keeps most of the window", win.pageView.width * win.pageView.height > win.frame.width * win.frame.height * 0.55)
    }

    @Test fun everyLookHasEveryButtonUprightSidewaysAndInASplitScreen() {
        for (t in Themes.ALL) {
            Looks.set(t)
            for ((n, size) in mapOf("upright" to intArrayOf(W, H), "sideways" to intArrayOf(1024, 520), "split" to intArrayOf(400, 973))) { val w = Window(size[0], size[1]); check("${t.id} $n", w, t.layout, if (n == "upright") 44 else 40); w.save("look-${t.id}-$n") }
        }
    }

    @Test fun turningTheTabletKeepsEveryButton() {
        for (t in Themes.ALL) { Looks.set(t); val w = Window(); val up = w.dock.urlField.text.toString()
            repeat(3) {
                w.lay(1024, 520); check("${t.id} turned", w, t.layout, 40); assertEquals("${t.id} sideways: the whole address, though nothing refreshed the bar", "en.wikipedia.org/wiki/Common_kestrel", w.dock.urlField.text.toString().also { w.lay(1024, 520) })
                w.lay(W, H); check("${t.id} turned back", w, t.layout); assertEquals(up, w.dock.urlField.text.toString())
            } }
    }

    @Test fun customizedBarsInEveryPlace() {
        val lots = Layout().addButton(Feature.SHARE).addButton(Feature.FIND).addButton(Feature.DOWNLOADS)
        for (t in Themes.ALL) {
            Looks.set(t)
            val w = Window()
            for (adr in listOf(Edge.TOP, Edge.BOTTOM)) for (btn in Edge.values()) for (names in listOf(false, true)) for (size in listOf(BarSize.SMALL, BarSize.LARGE)) {
                w.apply(lots.copy(address = adr, buttons = btn, names = names, size = size, oneRow = names))
                check("${t.id} $adr $btn names=$names $size", w, Looks.layout, 40)
            }
            w.apply(Layout(address = Edge.BOTTOM, buttons = Edge.RIGHT).removeButton(Feature.HOME).showInAddress(Feature.SHIELDS, false)); check("${t.id} fewer", w, Looks.layout)
            w.apply(Layout().copy(bar = listOf(Feature.MENU, Feature.ADDRESS))); check("${t.id} only the menu", w, Looks.layout)
            w.apply(t.layout); check("${t.id} as it came", w, t.layout)
        }
    }

    /** The keyboard up while the tablet is held sideways, or a small split screen: a side strip still shows every button, the Menu above all. */
    @Test fun aLowWindowKeepsEveryButtonOfASideStrip() {
        val w = Window(1024, 520)
        val full = Layout(address = Edge.TOP, buttons = Edge.LEFT, names = true).addButton(Feature.SHARE).addButton(Feature.FIND).addButton(Feature.DOWNLOADS)
        for (l in listOf(full, full.copy(names = false), Themes.TIDE.layout)) for (h in listOf(520, 330, 270)) {
            w.apply(l); w.lay(1024, h)
            val seen = HashSet<String>(); for (v in w.buttons()) if (isIn(v, w.dock.strip!!)) { did.clear(); w.tap(v); seen += did; val p = w.at(v); assertTrue("$h: ${v.contentDescription} at ${p[1]}+${v.height}", p[1] >= 0 && p[1] + v.height <= h) }
            assertEquals("$h px high", Looks.layout.barButtons.map { it.code }.toSet(), seen)
        }
    }

    @Test fun theBarsStandWhereTheLayoutSays() {
        val w = Window()
        fun top(v: View) = w.at(v)[1]
        assertTrue(top(w.dock) > top(w.content)); assertNull("no strip in the first look", w.dock.strip)
        w.apply(Layout(address = Edge.TOP, buttons = Edge.LEFT))
        assertEquals(0, top(w.dock)); val s = w.dock.strip!!; assertEquals(0, w.at(s)[0]); assertEquals(s.width, w.at(w.content)[0]); assertEquals(H, s.height); assertEquals("what lies over the page keeps clear of the strip", s.width, w.bars.leftPx)
        w.apply(Layout(address = Edge.TOP, buttons = Edge.BOTTOM)); assertEquals(H, top(w.dock.strip!!) + w.dock.strip!!.height); assertEquals(0, w.at(w.content)[0])
        w.apply(Layout(address = Edge.BOTTOM, buttons = Edge.TOP)); assertEquals(0, top(w.dock.strip!!)); assertEquals(H, top(w.dock) + w.dock.height)
        val over = View(a); w.root.addView(over, FrameLayout.LayoutParams(-1, -1)); w.bars.keepClear(over)
        assertTrue((over.layoutParams as FrameLayout.LayoutParams).topMargin >= w.dock.strip!!.height)
        w.bars.fullscreen(true); w.lay(); assertEquals(View.GONE, w.dock.strip!!.visibility); w.bars.fullscreen(false); w.lay(); check("after full screen", w, Looks.layout)
        w.apply(Layout(address = Edge.TOP, buttons = Edge.RIGHT)); w.bars.fullscreen(true); w.lay(); assertEquals("a full-screen page has the whole width", W, w.content.width); w.bars.fullscreen(false); w.lay()
        assertTrue(w.content.width < W); w.apply(Layout()); assertNull(w.dock.strip!!.parent); assertEquals(W, w.content.width); assertEquals(0, (over.layoutParams as FrameLayout.LayoutParams).topMargin)
        assertEquals("the page view was never taken out", 0, w.pageDetached)
    }

    @Test fun onHomeTheAddressRowIsAwayInEveryLook() {
        for (t in Themes.ALL) {
            Looks.set(t); val w = Window()
            w.dock.bind(page(), 7, true, true); w.lay()
            assertFalse(t.id, w.dock.urlField.isShown); assertEquals("${t.id}: the buttons stay", t.layout.barButtons.size, w.buttons().size)
            w.dock.bind(page(), 7, true, false); w.lay(); check("${t.id} back from Home", w, t.layout)
        }
    }

    @Test fun inANarrowRowTheAddressTakesTheWholeRowWhileItIsTyped() {
        Looks.set(Themes.DAYLIGHT); val w = Window()
        val rest = w.dock.urlField.width
        assertEquals("en.wikipedia.org", w.dock.urlField.text.toString())
        w.dock.urlField.requestFocus(); w.lay()
        assertTrue("$rest -> ${w.dock.urlField.width}", w.dock.urlField.width > rest * 2)
        w.dock.urlField.clearFocus(); a.window.decorView.requestFocus(); w.root.isFocusableInTouchMode = true; w.root.requestFocus(); w.lay()
        check("after typing", w, Looks.layout)
        w.dock.bind(page(), 7, true, false); w.lay()
        // a long name loses its beginning, never the end that says whose site it is
        w.dock.bind(page().apply { url = "https://login.paypal.com.a-very-long-name.evil.example/x" }, 7, true, false); w.lay()
        val t = w.dock.urlField.text.toString(); assertTrue(t, t.startsWith("\u2026") && t.endsWith("evil.example"))
        w.dock.bind(page().apply { url = "http://a.example:8080/" }, 7, true, false); w.lay(); assertEquals("a.example:8080", w.dock.urlField.text.toString())
        w.lay(1024, 520); assertTrue("sideways there is room for all of it: ${w.dock.urlField.text}", w.dock.urlField.width > a.dp(400))
    }

    @Test fun addedButtonsFollowTheMenusRules() {
        val w = Window()
        w.apply(Layout().removeButton(Feature.VIDEO).addButton(Feature.ADD_BOOKMARK).addButton(Feature.HISTORY).addButton(Feature.FIND).addButton(Feature.SETTINGS))
        fun on(d: String) = w.find(d)!!.isEnabled
        assertTrue(on("Add bookmark") && on("History") && on("Find in page") && on("Settings"))
        w.dock.bind(Tab(2), 7, false, true); assertFalse(on("Add bookmark")); assertTrue(on("History")); assertFalse(on("Find in page")); assertTrue(on("Settings"))
        w.dock.applyPal(Pal(a, true)); w.dock.bind(page(), 1, true, false); assertFalse("a private tab offers no history", on("History")); assertFalse(on("Add bookmark")); assertTrue(on("Find in page"))
    }

    @Test fun choicesAreSavedPerLookAndSurviveDamage() {
        Looks.pick(prefs, Themes.TIDE); Looks.change(prefs, Looks.layout.addButton(Feature.SHARE).copy(buttons = Edge.RIGHT))
        Looks.pick(prefs, Themes.EMBER); assertEquals("each look keeps its own changes", Themes.EMBER.layout, Looks.layout)
        Looks.set(Themes.DEFAULT); Looks.load(prefs); assertSame(Themes.EMBER, Looks.theme)
        Looks.pick(prefs, Themes.TIDE); assertEquals(Edge.RIGHT, Looks.layout.buttons); assertTrue(Feature.SHARE in Looks.layout.bar)
        val sp = Prefs::class.java.getDeclaredField("sp").also { it.isAccessible = true }.get(prefs) as android.content.SharedPreferences // the one this Prefs was made with (it outlives a test's own app)
        sp.edit().putString("look_l_tide", "1;a=\u0000;;bar=;b=???").commit(); Looks.load(prefs); assertEquals("damaged: the look's own layout", Themes.TIDE.layout, Looks.layout)
        sp.edit().putInt("look_l_tide", 7).commit(); Looks.load(prefs); assertEquals(Themes.TIDE.layout, Looks.layout)
        sp.edit().putString("look_theme", "gone").commit(); Looks.load(prefs); assertTrue(Looks.untouched)
        sp.edit().putInt("look_theme", 3).commit(); Looks.load(prefs); assertTrue("not even text: the first look", Looks.untouched)
        sp.edit().remove("look_theme").remove("look_l_tide").commit()
        Looks.pick(prefs, Themes.KESTREL); Looks.change(prefs, Layout()); assertFalse("nothing changed = nothing saved", sp.contains("look_l_kestrel"))
    }

    @Test fun coloursOfAndroidsOwnPartsAreTheLooks() {
        for (t in Themes.ALL) {
            Looks.set(t); val th = a.resources.newTheme(); th.applyStyle(Looks.style(false), true)
            fun c(attr: Int): Int { val v = android.util.TypedValue(); assertTrue(th.resolveAttribute(attr, v, true)); return if (v.resourceId != 0) a.getColor(v.resourceId) else v.data }
            assertEquals(t.id, t.colours.accent, c(android.R.attr.colorAccent)); assertEquals(t.id, t.colours.fg, c(android.R.attr.textColorPrimary)); assertEquals(t.id, t.colours.muted, c(android.R.attr.textColorSecondary))
        }
        Looks.set(Themes.DAYLIGHT); assertEquals("private tabs are dark: dark dialogs", R.style.Theme_Kestrel, Looks.style(true))
        val p = Pal(a, false); val k = Themes.KESTREL.colours; Looks.set(Themes.KESTREL); val first = Pal(a, false)
        assertEquals("the picker's numbers of the first look are the app's", listOf(first.windowBg, first.chromeBg, first.fg, first.muted, first.pill, first.divider, first.accent, first.accentHi, first.deep, first.accentOn, first.danger, first.warn, first.ok, first.card, first.scrim, first.panel, first.key, first.keySpecial, first.keyPicked),
            listOf(k.windowBg, k.chromeBg, k.fg, k.muted, k.pill, k.divider, k.accent, k.accentHi, k.deep, k.accentOn, k.danger, k.warn, k.ok, k.card, k.scrim, k.panel, k.key, k.keySpecial, k.keyPicked))
        assertTrue(p.light); assertFalse(first.light)
        for (t in Themes.ALL) { Looks.set(t); val v = Pal(a, true); assertEquals("${t.id}: private tabs stay violet", 0xFFB07CFF.toInt(), v.accent); assertEquals(0xFF0B0716.toInt(), v.chromeBg); assertFalse(v.light) }
    }

    @Test fun onlyTheFirstLookGlows() {
        for (t in Themes.ALL) {
            Looks.set(t); prefs.neon = 2; Neon.mode = Looks.neon(prefs)
            assertEquals(t.id, if (t === Themes.KESTREL) Neon.PULSE else Neon.OFF, Neon.mode)
            val hv = HomeView(a, Pal(a), "KESTREL", dockL)
            var shown = 0; for (i in 0 until hv.childCount) if (hv.getChildAt(i) is HomeBackdrop && hv.getChildAt(i).visibility == View.VISIBLE) shown++
            assertEquals("${t.id}: the flames are the first look's", if (t === Themes.KESTREL) 1 else 0, shown)
        }
    }

    // ---- the screen

    private inner class Screen(val win: Window = Window()) {
        var closed = 0; var picks = 0; var changes = 0
        lateinit var s: LookScreen
        init {
            win.dock.editing = true
            s = LookScreen(a, Pal(a), prefs, object : LookScreen.Host {
                override fun lookPicked() { picks++; val p = Pal(a); win.dock.applyPal(p); win.line.setColors(p.accent, p.accentHi, if (Looks.theme.glow) 0 else p.divider); layoutChanged(); s.recolour(p) }
                override fun layoutChanged() { changes++; win.dock.setLayout(Looks.layout); win.bars.place(); win.dock.bind(page(), 7, true, false); win.lay() }
                override fun closeLooks() { closed++ }
            })
            win.content.addView(s, FrameLayout.LayoutParams(-1, -1)); win.lay()
        }
        fun tap(d: String) { val v = win.find(d); assertNotNull("there is a '$d'", v); show(v!!); win.tap(v); win.lay() }
        fun tapText(t: String) { val v = text(t); assertNotNull("there is a '$t'", v); show(v!!); win.tap(v); win.lay() }
        fun text(t: String): TextView? { fun walk(v: View): TextView? { if (v is TextView && v.text.toString().equals(t, true)) return v; if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))?.let { return it }; return null }; return walk(s) }
        fun show(v: View) { val r = android.graphics.Rect(0, 0, v.width, v.height); v.requestRectangleOnScreen(r, true); win.lay() }
    }

    @Test fun pickingALookChangesTheRealBarsAtOnceAndResetAllPutsEverythingBack() {
        val x = Screen(); x.win.save("screen-looks")
        for (t in Themes.ALL.drop(1)) {
            x.tap(t.title); assertSame(t, Looks.theme); assertEquals(t.id, prefs.lookTheme); assertEquals(t.id, t.layout, Looks.layout)
            assertTrue("${t.id} is marked", x.win.find("${t.title}, in use") != null); x.win.save("screen-looks-${t.id}")
            did.clear(); for (b in x.win.buttons()) if (!isIn(b, x.s)) x.win.tap(b); assertEquals("the bars take no touch while they are the preview", emptyList<String>(), did)
        }
        x.tapText("Reset all"); assertTrue(Looks.untouched); assertEquals("kestrel", prefs.lookTheme)
        x.tapText("Undo"); assertSame(Themes.TIDE, Looks.theme)
        x.tap("Back"); assertEquals(1, x.closed); assertEquals(0, x.win.pageDetached)
    }

    /** Held sideways the five stand in two columns: every one of them can be seen and picked. */
    @Test @Config(qualifiers = "w963dp-h500dp-land-170dpi") fun sidewaysEveryThemeCanBePicked() {
        val x = Screen(Window(1024, 520)); x.win.save("screen-looks-wide")
        for (t in Themes.ALL.reversed()) { val v = x.win.find(t.title)!!; assertTrue("${t.id}: ${v.width}x${v.height}", v.height >= a.dp(100) && v.width >= a.dp(300)); x.tap(t.title); assertSame(t, Looks.theme) }
        x.s.openCustomizeForTest(0); x.win.lay(); x.win.save("screen-custom-wide")
    }

    private fun isIn(v: View, p: View): Boolean { var q: Any? = v; while (q is View) { if (q === p) return true; q = q.parent }; return false }

    @Test fun theEditorMovesAddsRemovesAndResets() {
        val x = Screen()
        x.tapText("Customize Kestrel"); assertTrue(x.s.customizing); x.win.save("screen-custom-bars")
        x.tap("Add Share to the bar"); assertTrue(Feature.SHARE in Looks.layout.bar); assertNotNull("it is on the real bar", x.win.buttons().firstOrNull { it.contentDescription == "Share" })
        x.tap("Take Home off the bar"); assertFalse(Feature.HOME in Looks.layout.bar); assertNull(x.win.find("Take Menu off the bar")); assertNull(x.win.find("Take Address bar off the bar"))
        x.tap("Buttons: Left"); assertEquals(Edge.LEFT, Looks.layout.buttons); assertTrue(x.win.dock.strip!!.isShown); x.win.save("screen-custom-left")
        val saved = Looks.layout; Looks.set(Themes.DEFAULT); Looks.load(prefs); assertEquals("saved at every change", saved, Looks.layout)
        x.tapText("Reset"); assertEquals(Themes.KESTREL.layout, Looks.layout); assertTrue(Looks.untouched)
        x.tapText("Undo"); assertEquals(saved, Looks.layout)
        assertEquals("a screen reader is not offered the bars that are only the preview", View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS, x.win.dock.strip!!.importantForAccessibility)
        x.tap("Customize: Menu"); x.win.save("screen-custom-menu")
        val sw = x.win.find("Show Share in the menu") as Switch; x.show(sw); sw.toggle(); x.win.lay(); assertTrue(Feature.SHARE in Looks.layout.menuOff); assertNull("Settings cannot be switched off", x.win.find("Show Settings in the menu"))
        x.tap("Customize: Home"); x.win.save("screen-custom-home"); x.tapText("Pinned sites"); assertFalse(Looks.layout.shows(HomePart.PINS))
        x.s.onBack(); assertFalse(x.s.customizing); assertEquals(0, x.closed); x.s.onBack(); assertEquals(1, x.closed)
    }

    @Test fun aLineIsDraggedByItsHandleAndCanBeMovedWithoutDragging() {
        val x = Screen(); x.s.openCustomizeForTest(1); x.win.lay()
        val h = x.win.find("Move New private tab, place 2 of")!!; val p = x.win.at(h); val row = a.dp(MoveList.ROW_DP).toFloat()
        val t0 = SystemClock.uptimeMillis(); val cx = p[0] + h.width / 2f; val cy = p[1] + h.height / 2f
        fun ev(act: Int, dy: Float, dt: Long) { val e = MotionEvent.obtain(t0, t0 + dt, act, cx, cy + dy, 0); x.win.frame.dispatchTouchEvent(e); e.recycle() }
        ev(MotionEvent.ACTION_DOWN, 0f, 0); for (i in 1..12) ev(MotionEvent.ACTION_MOVE, row * 3 * i / 12f, 16L * i); x.win.save("screen-dragging"); ev(MotionEvent.ACTION_UP, row * 3, 220); idle(50); x.win.lay()
        assertEquals("three places down", 4, Looks.layout.menu.indexOf(Feature.PRIVATE_TAB)); assertEquals(Feature.MENU_ORDER.toSet(), Looks.layout.menu.toSet())
        assertEquals("a cancelled drag changes nothing", Looks.layout, Looks.layout.also { val g = x.win.find("Move Share, place")!!; val q = x.win.at(g); val t = SystemClock.uptimeMillis(); for ((act, dy) in listOf(MotionEvent.ACTION_DOWN to 0f, MotionEvent.ACTION_MOVE to row * 2, MotionEvent.ACTION_CANCEL to row * 2)) { val e = MotionEvent.obtain(t, t + 10, act, q[0] + 10f, q[1] + 20f + dy, 0); x.win.frame.dispatchTouchEvent(e); e.recycle() } })
        idle(50)
        x.win.find("Move Settings, place")!!.performClick(); idle(50); assertNotNull("a tap on the handle offers to move it", shadowOf(androidApp()).latestPopupWindow)
    }
    private fun androidApp(): android.app.Application = org.robolectric.RuntimeEnvironment.getApplication()
}
