package app.kestrel.browser.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.text.TextUtils
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import app.kestrel.browser.R
import app.kestrel.browser.data.Prefs
import app.kestrel.core.look.BarMath
import app.kestrel.core.look.BarSize
import app.kestrel.core.look.Edge
import app.kestrel.core.look.Feature
import app.kestrel.core.look.HomePart
import app.kestrel.core.look.Layout
import app.kestrel.core.look.Shape
import app.kestrel.core.look.Theme
import app.kestrel.core.look.Themes

/**
 * THM1 (owner 2026-12-29: "come up with 3-5 styles that I can select from" and "allow me to move features of the browser around, add or remove features, etc."): Settings > Appearance > Theme and layout.
 * It lies over the PAGE only, so the browser's real bars stay in view around it and every tap shows on them at once: they are the preview. First the looks, then "Customize" for the look in use.
 * Built when it is opened and dropped when it is closed; nothing here runs while the browser is used.
 */
@SuppressLint("ViewConstructor")
class LookScreen(ctx: Context, private var pal: Pal, private val prefs: Prefs, private val host: Host, /** Opened over a private tab: it keeps its own colours. */ private val privateTab: Boolean = false) : LinearLayout(ctx) {
    interface Host {
        /** Another look was picked: colours, shapes and places of the whole browser follow. The host gives this screen its new colours with [recolour]. */
        fun lookPicked()
        /** A button, a menu entry or a part of Home was moved, added or removed. */
        fun layoutChanged()
        fun closeLooks()
    }

    private enum class Page { LOOKS, CUSTOMIZE }
    private enum class Part { BARS, MENU, HOME }
    private var page = Page.LOOKS
    private var part = Part.BARS
    /** What "Undo" brings back after a reset; null = nothing to undo. */
    private var undo: (() -> Unit)? = null

    private val header = LinearLayout(ctx)
    private val title = label(ctx, "", 20f, pal.fg, bold = true)
    private val scroll = ScrollView(ctx)
    private val body = LinearLayout(ctx)
    private val footer = LinearLayout(ctx)

    init {
        orientation = VERTICAL
        isClickable = true // touches never reach the page underneath
        header.orientation = HORIZONTAL; header.gravity = Gravity.CENTER_VERTICAL; header.setPadding(ctx.dp(4), 0, ctx.dp(8), 0)
        addView(header, LayoutParams(LayoutParams.MATCH_PARENT, ctx.dp(56)))
        body.orientation = VERTICAL
        scroll.addView(body); scroll.isFillViewport = true
        addView(scroll, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
        footer.orientation = VERTICAL
        addView(footer, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        build()
    }

    /** Back: from the editor to the looks, from the looks out. */
    fun onBack() { if (page == Page.CUSTOMIZE) { page = Page.LOOKS; undo = null; build(); scroll.scrollTo(0, 0) } else host.closeLooks() }

    /** The browser has a new look: this screen wears it too and stays where it was scrolled to. */
    fun recolour(p: Pal) { pal = p; build() }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) { super.onConfigurationChanged(newConfig); post { if (isAttachedToWindow) build() } }       // turned: more or fewer columns, other room in one row

    private fun build() {
        val ctx = context
        setBackgroundColor(pal.windowBg)
        header.setBackgroundColor(pal.chromeBg); header.removeAllViews()
        header.addView(iconButton(ctx, R.drawable.ic_back, "Back", pal.fg, 48) { onBack() })
        title.text = if (page == Page.LOOKS) "Theme and layout" else "Customize ${Looks.theme.title}"
        title.setTextColor(pal.fg); title.maxLines = 1; title.ellipsize = TextUtils.TruncateAt.END
        header.addView(title, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = ctx.dp(8) })
        val back = undo
        if (back != null) header.addView(textButton(ctx, "Undo", pal.accent) { undo = null; back() })
        else if (page == Page.CUSTOMIZE) header.addView(textButton(ctx, "Reset", if (Looks.layout == Looks.theme.layout) pal.muted else pal.accent) { resetLook() })
        else if (!Looks.untouched || changedAnywhere()) header.addView(textButton(ctx, "Reset all", pal.accent) { resetAll() })
        body.removeAllViews(); footer.removeAllViews()
        if (page == Page.LOOKS) buildLooks() else buildCustomize()
    }

    // ------------------------------------------------------------------ the looks

    private fun buildLooks() {
        val ctx = context
        body.addView(note("Pick a theme. It changes colours, shapes and where the bars are, never what the buttons do."))
        if (privateTab) body.addView(note("You are in a private tab: private tabs keep their own violet colours in every theme. You see the new colours in your other tabs."))
        val wide = resources.configuration.screenWidthDp >= 840
        var row: LinearLayout? = null
        for ((i, t) in Themes.ALL.withIndex()) {
            val c = card(t)
            if (!wide) { body.addView(c, side(6)); continue }
            if (i % 2 == 0) { row = LinearLayout(ctx).also { body.addView(it, side(6)) } }
            row!!.addView(c, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply { if (i % 2 == 0) marginEnd = ctx.dp(12) })
            if (i == Themes.ALL.size - 1 && i % 2 == 0) row.addView(View(ctx), LayoutParams(0, 1, 1f))
        }
        body.addView(View(ctx), LayoutParams(1, ctx.dp(10)))
        footer.setBackgroundColor(pal.chromeBg)
        footer.addView(pillButton(ctx, "Customize ${Looks.theme.title}", pal.accent, pal.accentOn) { page = Page.CUSTOMIZE; part = Part.BARS; undo = null; build(); scroll.scrollTo(0, 0) },
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply { setMargins(ctx.dp(16), ctx.dp(8), ctx.dp(16), ctx.dp(8)) })
    }

    private fun card(t: Theme): View {
        val ctx = context
        val on = t === Looks.theme
        val r = LinearLayout(ctx).apply {
            orientation = HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(ctx.dp(12), ctx.dp(10), ctx.dp(14), ctx.dp(10))
            background = chamferSurface(ctx, pal.card, 12f, strokeColor = if (on) pal.accent else pal.divider, strokeDp = if (on) 2.5f else 1f)
            isClickable = true; isFocusable = true
            contentDescription = "${t.title}${if (on) ", in use" else ""}. ${t.about}"
            setOnClickListener { pick(t) }
        }
        r.addView(LookPicture(ctx, t, prefs.lookLayout(t)), LayoutParams(ctx.dp(74), ctx.dp(112)).apply { marginEnd = ctx.dp(16) })
        val words = LinearLayout(ctx).apply { orientation = VERTICAL; importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS }
        val top = LinearLayout(ctx).apply { gravity = Gravity.CENTER_VERTICAL }
        top.addView(label(ctx, t.title, 17f, pal.fg, bold = true).apply { includeFontPadding = true })
        if (on) {
            top.addView(ImageView(ctx).apply { setImageResource(R.drawable.ic_check); setColorFilter(pal.accent) }, LayoutParams(ctx.dp(20), ctx.dp(20)).apply { marginStart = ctx.dp(10); marginEnd = ctx.dp(4) })
            top.addView(label(ctx, "In use", 13f, pal.accent, bold = true).apply { includeFontPadding = true })
        }
        words.addView(top)
        words.addView(label(ctx, t.about, 13f, pal.muted).apply { includeFontPadding = true; setPadding(0, ctx.dp(4), 0, 0) })
        r.addView(words, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        return r
    }

    private fun pick(t: Theme) {
        if (t === Looks.theme) return
        undo = null
        Looks.pick(prefs, t); host.lookPicked()
    }

    private fun changedAnywhere() = Themes.ALL.any { prefs.lookLayout(it) != it.layout }

    /** One tap: the first look, and every look as it came. One more tap (Undo) takes it back. */
    private fun resetAll() {
        val was = Looks.theme; val layouts = Themes.ALL.map { it to prefs.lookLayout(it) }
        for (t in Themes.ALL) prefs.setLookLayout(t, t.layout)
        undo = { for ((t, l) in layouts) prefs.setLookLayout(t, l); Looks.pick(prefs, was); host.lookPicked() }
        Looks.pick(prefs, Themes.DEFAULT); host.lookPicked()
    }

    /** One tap: this look as it came, with Undo. */
    private fun resetLook() {
        val was = Looks.layout
        if (was == Looks.theme.layout) return
        undo = { change(was) }
        Looks.change(prefs, Looks.theme.layout); host.layoutChanged(); build()
    }

    // ------------------------------------------------------------------ the editor

    private fun change(l: Layout) { Looks.change(prefs, l); host.layoutChanged(); build() }
    private fun edit(l: Layout) { undo = null; change(l) }

    private fun buildCustomize() {
        val ctx = context
        body.addView(segments("Customize", listOf("Bars", "Menu", "Home"), part.ordinal) { part = Part.values()[it]; build(); scroll.scrollTo(0, 0) }, side(8))
        when (part) { Part.BARS -> bars(); Part.MENU -> menu(); Part.HOME -> homeParts() }
        body.addView(View(ctx), LayoutParams(1, ctx.dp(24)))
    }

    private fun bars() {
        val l = Looks.layout
        val w = resources.configuration.screenWidthDp
        body.addView(note("The browser's own bars are the preview: every change shows on them at once."))
        head("Address bar")
        body.addView(segments("Address bar", listOf("Top", "Bottom"), if (l.address == Edge.TOP) 0 else 1) { edit(Looks.layout.copy(address = if (it == 0) Edge.TOP else Edge.BOTTOM)) }, side(2))
        head("Buttons")
        val edges = listOf(Edge.TOP, Edge.BOTTOM, Edge.LEFT, Edge.RIGHT)
        body.addView(segments("Buttons", listOf("Top", "Bottom", "Left", "Right"), edges.indexOf(l.buttons)) { edit(Looks.layout.copy(buttons = edges[it])) }, side(2))
        head("Size")
        body.addView(segments("Size", listOf("Small", "Normal", "Large"), l.size.ordinal) { edit(Looks.layout.copy(size = BarSize.values()[it])) }, side(2))
        body.addView(View(context), LayoutParams(1, context.dp(6)))
        if (l.address == l.buttons) {
            val fits = (w - 16 - BarMath.MIN_ADDRESS_DP) / BarMath.TIGHT_DP
            val why = when {
                w >= BarMath.WIDE_DP -> "On a wide screen, like now, they always share one row. Held upright they do when this is on."
                l.oneRow && BarMath.stack(l, w) != BarMath.Stack.ONE_ROW -> "Too many buttons for one row here: it fits up to $fits. Until then they use two rows."
                else -> "The address and the buttons share one row, up to $fits buttons on this screen."
            }
            toggle("Everything in one row", why, l.oneRow) { edit(Looks.layout.copy(oneRow = it)) }
        }
        toggle("Names under the buttons", if (l.names && !BarMath.namesShown(l, w)) "There is no room for names while everything shares one row." else null, l.names) { edit(Looks.layout.copy(names = it)) }

        head("Buttons on the bar")
        body.addView(note("Hold the handle and drag to move a button, or tap the handle. The Menu button always stays."))
        val list = MoveList(context, scroll)
        l.bar.forEachIndexed { i, f ->
            val end: View? = if (f == Feature.ADDRESS || f == Feature.MENU) null else iconButton(context, R.drawable.ic_close, "Take ${f.label} off the bar", pal.danger, 48) { edit(Looks.layout.removeButton(f)) }
            list.add(moveRow(f, if (f == Feature.ADDRESS) "Its place when everything shares one row" else null, i, l.bar.size, end, { Looks.layout.moveButton(i, it) }, list))
        }
        body.addView(list, side(2))
        val more = l.addable
        if (more.isNotEmpty()) {
            head("Add a button")
            if (!l.canAdd()) body.addView(note("The bar is full (${Layout.MAX_BUTTONS} buttons). Take one off first."))
            else grid(more) { f -> edit(Looks.layout.addButton(f)) }
        }
        head("Inside the address bar")
        toggle("Shields", "Blocked ads, and this site's switches", Feature.SHIELDS in l.inAddress) { edit(Looks.layout.showInAddress(Feature.SHIELDS, it)) }
        toggle("Reload", null, Feature.RELOAD in l.inAddress) { edit(Looks.layout.showInAddress(Feature.RELOAD, it)) }
        body.addView(note("What you take off the bars is never lost: Back, Forward, Home, Tabs, Reload and Shields then show up in the menu by themselves."))
    }

    private fun menu() {
        val l = Looks.layout
        body.addView(note("Hold the handle and drag to move an entry, or tap the handle. Switch off what you don't need. Settings always stays. Entries show only where they make sense, as before (Find in page needs a page)."))
        val list = MoveList(context, scroll)
        l.menu.forEachIndexed { i, f ->
            val end: View? = if (f == Feature.SETTINGS) null else Switch(context).apply {
                isChecked = f !in l.menuOff; contentDescription = "Show ${f.label} in the menu"; minimumHeight = context.dp(48); setPadding(context.dp(8), 0, context.dp(8), 0)
                setOnCheckedChangeListener { _, on -> edit(Looks.layout.showInMenu(f, on)) }
            }
            list.add(moveRow(f, null, i, l.menu.size, end, { Looks.layout.moveMenu(i, it) }, list))
        }
        body.addView(list, side(2))
        val auto = l.autoMenu
        body.addView(note(if (auto.isEmpty()) "Back, Forward, Home, Tabs, Reload and Shields show up here by themselves when you take them off the bars." else "Also in the menu now, because they are on no bar: ${auto.joinToString(", ") { it.label }}."))
    }

    private fun homeParts() {
        val l = Looks.layout
        body.addView(note("The search field always stays."))
        toggle("Logo and name", null, l.shows(HomePart.BRAND)) { edit(Looks.layout.showOnHome(HomePart.BRAND, it)) }
        toggle("Pinned sites", "They are kept while they are hidden", l.shows(HomePart.PINS)) { edit(Looks.layout.showOnHome(HomePart.PINS, it)) }
        toggle("Blocked ads line", "It also says when Fast Wi-Fi or a metered connection is on", l.shows(HomePart.BLOCKED)) { edit(Looks.layout.showOnHome(HomePart.BLOCKED, it)) }
        if (Looks.theme.glow) toggle("Blue flames in the background", null, l.shows(HomePart.ART)) { edit(Looks.layout.showOnHome(HomePart.ART, it)) }
    }

    // ------------------------------------------------------------------ pieces

    private fun side(v: Int) = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply { setMargins(context.dp(16), context.dp(v), context.dp(16), context.dp(v)) }
    private fun note(t: String): View = label(context, t, 13f, pal.muted).apply { includeFontPadding = true; setPadding(context.dp(16), context.dp(8), context.dp(16), context.dp(6)) }
    private fun head(t: String) { body.addView(label(context, t.uppercase(), 12f, pal.accent, bold = true).apply { includeFontPadding = true; setPadding(context.dp(16), context.dp(16), context.dp(16), context.dp(6)) }) }

    private fun toggle(text: String, sub: String?, on: Boolean, change: (Boolean) -> Unit) {
        val ctx = context
        val r = LinearLayout(ctx).apply { orientation = HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; minimumHeight = ctx.dp(52); setPadding(ctx.dp(16), ctx.dp(6), ctx.dp(16), ctx.dp(6)); background = ripple(pal.fg, null, 0f); isClickable = true }
        val words = LinearLayout(ctx).apply { orientation = VERTICAL }
        words.addView(label(ctx, text, 16f, pal.fg).apply { includeFontPadding = true })
        if (sub != null) words.addView(label(ctx, sub, 13f, pal.muted).apply { includeFontPadding = true; setPadding(0, ctx.dp(2), 0, 0) })
        r.addView(words, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        val sw = Switch(ctx).apply { isChecked = on; contentDescription = text; setOnCheckedChangeListener { _, c -> change(c) } }
        r.addView(sw, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { marginStart = ctx.dp(12) })
        r.setOnClickListener { sw.toggle() }
        body.addView(r, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
    }

    /** A row of equal buttons, one of them on. */
    private fun segments(what: String, names: List<String>, on: Int, pick: (Int) -> Unit): View {
        val ctx = context
        val r = LinearLayout(ctx).apply { orientation = HORIZONTAL; isBaselineAligned = false }
        names.forEachIndexed { i, n ->
            r.addView(label(ctx, n, 15f, if (i == on) pal.accentOn else pal.fg, bold = i == on).apply {
                gravity = Gravity.CENTER; setSingleLine(); ellipsize = TextUtils.TruncateAt.END; isClickable = true; isFocusable = true; isSelected = i == on
                background = if (i == on) chamferSurface(ctx, pal.accent, 9f) else chamferSurface(ctx, pal.pill, 9f, strokeColor = pal.divider, strokeDp = 1f)
                contentDescription = "$what: $n" + if (i == on) ", chosen" else ""
                setOnClickListener { if (i != on) pick(i) }
            }, LayoutParams(0, ctx.dp(48), 1f).apply { if (i > 0) marginStart = ctx.dp(8) })
        }
        return r
    }

    /** The features that can still be added, as tiles with a plus. */
    private fun grid(l: List<Feature>, add: (Feature) -> Unit) {
        val ctx = context
        val cols = if (resources.configuration.screenWidthDp >= 700) 3 else 2
        for (chunk in l.chunked(cols)) {
            val r = LinearLayout(ctx)
            for (c in 0 until cols) {
                val f = chunk.getOrNull(c)
                val lp = LayoutParams(0, ctx.dp(52), 1f).apply { if (c > 0) marginStart = ctx.dp(8) }
                if (f == null) { r.addView(View(ctx), lp); continue }
                r.addView(LinearLayout(ctx).apply {
                    gravity = Gravity.CENTER_VERTICAL; setPadding(ctx.dp(12), 0, ctx.dp(8), 0); isClickable = true; isFocusable = true
                    background = chamferSurface(ctx, pal.pill, 9f, strokeColor = pal.divider, strokeDp = 1f)
                    contentDescription = "Add ${f.label} to the bar"
                    addView(ImageView(ctx).apply { setImageResource(BottomDock.icon(f)); setColorFilter(pal.fg) }, LayoutParams(ctx.dp(22), ctx.dp(22)).apply { marginEnd = ctx.dp(10) })
                    addView(label(ctx, f.label, 15f, pal.fg).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END; includeFontPadding = true }, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
                    addView(ImageView(ctx).apply { setImageResource(R.drawable.ic_plus); setColorFilter(pal.accent) }, LayoutParams(ctx.dp(20), ctx.dp(20)))
                    setOnClickListener { add(f) }
                }, lp)
            }
            body.addView(r, side(4))
        }
    }

    /** One line of a list that can be put in another order. */
    private fun moveRow(f: Feature, sub: String?, i: Int, n: Int, end: View?, moved: (Int) -> Layout, list: MoveList): View {
        val ctx = context
        val r = LinearLayout(ctx).apply { orientation = HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setBackgroundColor(pal.card) }
        fun move(to: Int) { // the list is built again: a screen reader hears where it went and stays on the same handle
            edit(moved(to)); announceForAccessibility("${f.label} is at place ${to + 1} of $n")
            val h = body.findViewWithTag<View>(f); post { h?.performAccessibilityAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null) }
        }
        val handle = Handle(ctx, pal.muted).apply {
            tag = f
            contentDescription = "Move ${f.label}, place ${i + 1} of $n"
            setOnClickListener { v ->
                val items = ArrayList<MenuItemSpec>()
                if (i > 0) { items.add(MenuItemSpec(0, "To the top")); items.add(MenuItemSpec(1, "One up")) }
                if (i < n - 1) { items.add(MenuItemSpec(2, "One down")); items.add(MenuItemSpec(3, "To the end")) }
                MenuPopup.show(ctx, pal, v, items) { id -> move(when (id) { 0 -> 0; 1 -> i - 1; 2 -> i + 1; else -> n - 1 }) }
            }
        }
        r.addView(handle, LayoutParams(ctx.dp(48), LayoutParams.MATCH_PARENT))
        list.dragBy(handle, r) { to -> if (to != i) move(to) }
        r.addView(ImageView(ctx).apply { setImageResource(BottomDock.icon(f)); setColorFilter(if (f == Feature.ADDRESS) pal.accent else pal.fg) }, LayoutParams(ctx.dp(22), ctx.dp(22)).apply { marginStart = ctx.dp(4); marginEnd = ctx.dp(14) })
        val words = LinearLayout(ctx).apply { orientation = VERTICAL }
        words.addView(label(ctx, f.label, 16f, pal.fg).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END; includeFontPadding = true })
        if (sub != null) words.addView(label(ctx, sub, 12f, pal.muted).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END; includeFontPadding = true })
        r.addView(words, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        if (end != null) r.addView(end) else r.addView(ImageView(ctx).apply { setImageResource(R.drawable.ic_lock); setColorFilter(pal.muted); scaleType = ImageView.ScaleType.CENTER; contentDescription = "Always there"; if (f == Feature.ADDRESS) visibility = INVISIBLE }, LayoutParams(ctx.dp(48), ctx.dp(48)))
        return r
    }

    /** Three short lines: what is held to drag a line. */
    private class Handle(ctx: Context, color: Int) : View(ctx) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color; strokeWidth = ctx.dpf(2f); strokeCap = Paint.Cap.ROUND }
        init { isFocusable = true }
        override fun onDraw(c: Canvas) { val cx = width / 2f; val w = context.dpf(8f); for (k in -1..1) { val y = height / 2f + k * context.dpf(5.5f); c.drawLine(cx - w, y, cx + w, y, paint) } }
    }

    // tests
    internal fun openCustomizeForTest(tab: Int = 0) { page = Page.CUSTOMIZE; part = Part.values()[tab]; build() }
    internal val customizing: Boolean get() = page == Page.CUSTOMIZE
}

/** A list of equal lines that can be dragged into another order by a handle. The lines step aside at once (no animation); near an edge of the screen the page scrolls along. */
@SuppressLint("ViewConstructor", "ClickableViewAccessibility")
internal class MoveList(ctx: Context, private val scroll: ScrollView) : LinearLayout(ctx) {
    private val rowPx = ctx.dp(ROW_DP)
    private val slop = ViewConfiguration.get(ctx).scaledTouchSlop
    private var dragged: View? = null
    private var from = 0; private var to = 0
    private var fingerY = 0f; private var grabY = 0f

    init { orientation = VERTICAL }

    fun add(row: View) = addView(row, LayoutParams(LayoutParams.MATCH_PARENT, rowPx - context.dp(2)).apply { bottomMargin = context.dp(2) })

    fun dragBy(handle: View, row: View, dropped: (Int) -> Unit) {
        var downX = 0f; var downY = 0f
        handle.setOnTouchListener { v, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { downX = e.rawX; downY = e.rawY; v.parent.requestDisallowInterceptTouchEvent(true); true }
                MotionEvent.ACTION_MOVE -> {
                    if (dragged == null && Math.hypot((e.rawX - downX).toDouble(), (e.rawY - downY).toDouble()) > slop) start(row, downY)
                    if (dragged === row) { fingerY = e.rawY; follow() }
                    true
                }
                MotionEvent.ACTION_UP -> { if (dragged === row) { val t = to; end(); dropped(t) } else if (dragged == null) v.performClick(); true }
                MotionEvent.ACTION_CANCEL -> { if (dragged === row) end(); true }
                else -> true
            }
        }
    }

    private fun start(row: View, rawY: Float) {
        dragged = row; from = indexOfChild(row); to = from
        val at = IntArray(2); getLocationOnScreen(at)
        grabY = rawY - (at[1] + row.top)
        row.elevation = context.dpf(8f)
        row.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        postOnAnimation(edge)
    }

    private fun follow() {
        val row = dragged ?: return
        val at = IntArray(2); getLocationOnScreen(at)
        val top = (fingerY - at[1] - grabY).coerceIn(0f, ((childCount - 1) * rowPx).toFloat())
        row.translationY = top - row.top
        to = ((top + rowPx / 2f) / rowPx).toInt().coerceIn(0, childCount - 1)
        for (i in 0 until childCount) { val v = getChildAt(i); if (v !== row) v.translationY = when { i in (from + 1)..to -> -rowPx.toFloat(); i in to until from -> rowPx.toFloat(); else -> 0f } }
    }

    /** While a line is held near the top or the bottom of the visible part, the page moves under it. Ends with the drag. */
    private val edge = object : Runnable {
        override fun run() {
            if (dragged == null) return
            val at = IntArray(2); scroll.getLocationOnScreen(at)
            val y = fingerY - at[1]; val zone = context.dpf(56f)
            val step = when { fingerY == 0f -> 0; y < zone -> -context.dp(7); y > scroll.height - zone -> context.dp(7); else -> 0 }
            if (step != 0) { val was = scroll.scrollY; scroll.scrollBy(0, step); if (scroll.scrollY != was) follow() }
            postOnAnimation(this)
        }
    }

    private fun end() {
        removeCallbacks(edge)
        for (i in 0 until childCount) getChildAt(i).translationY = 0f
        dragged?.elevation = 0f; dragged = null; fingerY = 0f
    }

    override fun onDetachedFromWindow() { super.onDetachedFromWindow(); end() }

    companion object { const val ROW_DP = 54 }
}

/** A look as a small drawing of the browser: its colours, its corners and where its bars are (as the owner left them). A few rectangles, drawn once; no picture file. */
@SuppressLint("ViewConstructor")
internal class LookPicture(ctx: Context, private val t: Theme, private val l: Layout) : View(ctx) {
    private val d = ctx.resources.displayMetrics.density
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1f * d }
    private val r = RectF()
    private val path = Path()

    init { importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO }

    private fun shape(x0: Float, y0: Float, x1: Float, y1: Float, cut: Float) {
        r.set(x0, y0, x1, y1)
        if (t.shape == Shape.CUT) ChamferDrawable.cut(r, cut, ChamferDrawable.TL or ChamferDrawable.BR, path) else ChamferDrawable.round(r, t.shape, cut, ChamferDrawable.TL or ChamferDrawable.BR, path)
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat(); val k = t.colours
        path.reset(); r.set(0f, 0f, w, h); path.addRoundRect(r, 6 * d, 6 * d, Path.Direction.CW)
        c.save(); c.clipPath(path)
        fill.color = 0xFFF1EFEA.toInt(); c.drawRect(0f, 0f, w, h, fill)
        // a page: a heading, a picture, lines
        val bar = when (l.size) { BarSize.SMALL -> 11f; BarSize.NORMAL -> 13f; BarSize.LARGE -> 15f } * d
        val thick = bar + if (l.names) 4 * d else 0f
        val wide = l.address == l.buttons && l.oneRow
        var x0 = 0f; var y0 = 0f; var x1 = w; var y1 = h
        fun ground(a: Float, b: Float, e: Float, f: Float) { fill.color = k.chromeBg; c.drawRect(a, b, e, f, fill) }
        when (l.buttons) { Edge.LEFT -> { ground(0f, 0f, thick, h); x0 = thick }; Edge.RIGHT -> { ground(w - thick, 0f, w, h); x1 = w - thick }; else -> {} }
        val addressAtTop = l.address == Edge.TOP
        val barsTop = (if (addressAtTop) bar else 0f) + (if (l.buttons == Edge.TOP && !(wide && addressAtTop)) thick else 0f)
        val barsBottom = (if (!addressAtTop) bar else 0f) + (if (l.buttons == Edge.BOTTOM && !(wide && !addressAtTop)) thick else 0f)
        y0 = barsTop; y1 = h - barsBottom
        ground(x0, 0f, x1, y0); ground(x0, y1, x1, h)
        fill.color = 0xFFC9C6BF.toInt()
        val px = x0 + 7 * d; val pw = x1 - x0 - 14 * d
        c.drawRect(px, y0 + 8 * d, px + pw * 0.7f, y0 + 12 * d, fill)
        fill.color = 0xFFDCD9D2.toInt(); c.drawRect(px, y0 + 17 * d, px + pw, y0 + 40 * d, fill)
        for (i in 0 until 4) if (y0 + (46 + i * 6) * d < y1 - 6 * d) c.drawRect(px, y0 + (46 + i * 6) * d, px + pw * (if (i == 3) 0.55f else 1f), y0 + (48.5f + i * 6) * d, fill)
        // the load line, and the glow of the first look
        val lineY = if (addressAtTop) barsTop else y1
        fill.color = k.accent; c.drawRect(x0, lineY - 0.8f * d, x1, lineY + 0.8f * d, fill)
        // the address and the buttons
        val n = l.barButtons.size
        fun dot(x: Float, y: Float, i: Int) { fill.color = if (i == n - 2 || i == 2) k.accent else k.fg; c.drawCircle(x, y, 1.5f * d, fill); if (l.names) { fill.color = k.muted; c.drawRect(x - 2.4f * d, y + 3.4f * d, x + 2.4f * d, y + 4.4f * d, fill) } }
        fun address(a: Float, b: Float, y: Float) {
            shape(a, y - bar / 2 + 2 * d, b, y + bar / 2 - 2 * d, 3 * d)
            fill.color = k.pill; c.drawPath(path, fill); edge.color = if (t.glow) k.accent else k.divider; c.drawPath(path, edge)
            fill.color = k.muted; c.drawRect(a + 5 * d, y - 0.8f * d, a + 5 * d + (b - a) * 0.4f, y + 0.8f * d, fill)
        }
        val addressY = if (addressAtTop) (if (l.buttons == Edge.TOP && !wide && l.address != l.buttons) thick else 0f) + bar / 2 else if (l.buttons == Edge.BOTTOM && !wide) h - thick - bar / 2 else h - bar / 2
        if (wide) {
            val before = l.beforeAddress.size; val gap = 6.2f * d
            for (i in 0 until before) dot(x0 + gap * (i + 0.7f), addressY, i)
            val after = l.afterAddress.size
            for (i in 0 until after) dot(x1 - gap * (after - i - 0.3f), addressY, before + i)
            address(x0 + gap * (before + 0.4f), x1 - gap * (after + 0.4f), addressY)
        } else {
            address(x0 + 4 * d, x1 - 4 * d, addressY)
            val lift = if (l.names) 2 * d else 0f
            when (l.buttons) {
                Edge.TOP, Edge.BOTTOM -> { val y = (if (l.buttons == Edge.BOTTOM) h - thick / 2 else if (addressAtTop) bar + thick / 2 else thick / 2) - lift; for (i in 0 until n) dot(w * (i + 0.5f) / n, y, i) }
                else -> { val x = if (l.buttons == Edge.LEFT) thick / 2 else w - thick / 2; val s = minOf(11 * d, h / n); val y = h / 2 - s * (n - 1) / 2; for (i in 0 until n) dot(x, y + s * i - lift, i) }
            }
        }
        c.restore()
        edge.color = k.divider; r.set(edge.strokeWidth / 2, edge.strokeWidth / 2, w - edge.strokeWidth / 2, h - edge.strokeWidth / 2); c.drawRoundRect(r, 6 * d, 6 * d, edge)
    }
}
