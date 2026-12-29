package app.kestrel.browser.ui

import android.content.Context
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import app.kestrel.browser.data.Accounts
import app.kestrel.browser.R
import app.kestrel.browser.web.ErrorScreen
import app.kestrel.browser.web.Tab
import app.kestrel.core.look.BarMath
import app.kestrel.core.look.Edge
import app.kestrel.core.look.Feature
import app.kestrel.core.look.Layout
import app.kestrel.core.url.UrlParts

/** What the address field and the Home field report. */
interface AddressListener {
    fun onSubmit(text: String)
    fun onUrlFocus(focused: Boolean)
    fun onUrlText(text: String)
}

interface DockListener : AddressListener {
    fun onBack()
    fun onForward()
    fun onHome()
    fun onReloadOrStop()
    fun onShields(anchor: View)
    /** ACC1: the account button: the list of this site's accounts. */
    fun onAccounts() {}
    fun onNewTab()
    fun onTabs()
    /** The download icon: open the list of videos the page offers. */
    fun onDownload()
    fun onMenu(anchor: View)
    /** THM1: a button the owner put on the bar that does what the menu entry of the same name does. */
    fun onFeature(f: Feature) {}
}

/** What the address field shows while it is not being edited: host + path, no scheme / "www." for https, the full URL when insecure. */
fun prettyUrl(url: String): String {
    if (url.isEmpty()) return ""
    val p = UrlParts.parse(url) ?: return url
    // A non-default port is part of the site's identity (https://bank.example:8443 is not https://bank.example): always show it.
    val port = if (p.port > 0 && !(p.scheme == "https" && p.port == 443) && !(p.scheme == "http" && p.port == 80)) ":${p.port}" else ""
    val hostShown = (if (p.host.startsWith("www.")) p.host.substring(4) else p.host) + port
    val rest = (if (p.path == "/") "" else p.path) + (p.query?.let { "?$it" } ?: "")
    return if (p.scheme == "https") hostShown + rest else "${p.scheme}://${p.host}$port${p.path}${p.query?.let { "?$it" } ?: ""}"
}

/**
 * The whole navigation bar, at the BOTTOM of the screen (owner request): in portrait two 56 dp rows - the address row on top, the six big buttons
 * (back, forward, home, new tab, tabs, download, menu) below, each about 80 dp wide - and one row on a wide window. While the address is being typed the activity
 * lifts the dock so the address row sits right above the keyboard (the button row stays behind the keyboard); the page is never resized.
 * On the Home screen the address row is hidden: Home has its own big field.
 *
 * THM1: that is the first look, and what this class builds for it is unchanged. In another look or after "Customize" the [Layout] says which buttons there are, in which order, how high the rows are, whether names stand
 * under them, and whether everything shares one row; when address and buttons are on different edges of the window the buttons live in [strip], which [Bars] places. The same views do the same things everywhere.
 */
class BottomDock(ctx: Context, private var pal: Pal, private val l: DockListener, private var layout: Layout = Looks.layout) : LinearLayout(ctx) {
    private val hairline = View(ctx)
    private val urlRow = LinearLayout(ctx)
    private val actionRow = LinearLayout(ctx)
    private val pill = LinearLayout(ctx)
    /** The address pill inside a frame that also holds its neon glow (a [GlowView] behind it): the pill's edge breathes while you browse. */
    private val pillHolder = FrameLayout(ctx)
    private val pillGlow = GlowView(ctx)

    private val back = actionButton(R.drawable.ic_back, "Back") { l.onBack() }
    private val forward = actionButton(R.drawable.ic_forward, "Forward") { l.onForward() }
    private val home = actionButton(R.drawable.ic_home, "Home") { l.onHome() }
    private val newTab = actionButton(R.drawable.ic_plus, "New tab") { l.onNewTab() }
    private val tabs = TabsButton(ctx, pal.fg).apply { setOnClickListener { l.onTabs() } }
    private val download = DownloadButton(ctx, pal) { l.onDownload() }
    private val menu = DotImageButton(ctx).apply {
        setImageResource(R.drawable.ic_more); contentDescription = "Menu"; scaleType = ImageView.ScaleType.FIT_CENTER
        setPadding(0, ctx.dp(15), 0, ctx.dp(15))
        setOnClickListener { l.onMenu(this) }
    }
    private val mask = ImageView(ctx).apply { setImageResource(R.drawable.ic_mask); contentDescription = "Private tab"; visibility = GONE }
    private val lock = ImageView(ctx)
    val urlField = EditText(ctx)
    private val chip: ShieldChip = ShieldChip(ctx, pal) { l.onShields(chip) }
    /** ACC1: which account the page is signed in with; made when a site first has more than one, so nobody else pays for it. */
    private var account: AccountChip? = null
    private val reload = ImageButton(ctx).apply {
        setImageResource(R.drawable.ic_refresh); contentDescription = "Reload"; scaleType = ImageView.ScaleType.CENTER
        setOnClickListener { l.onReloadOrStop() }
    }
    /** UC1: the Copy button at the right end of the address pill, there only while the bar is pressed. */
    val copyChip: CopyChip by lazy { CopyChip(ctx, pal, urlField) { boundUrl } }
    private var boundUrl = ""
    private val spacer = View(ctx) // fills the middle of the one-row layout while the address pill is hidden (Home)

    /** THM1: how the bars are stacked now; [wide] = everything shares one row. */
    private var stack = BarMath.Stack.TWO_ROWS
    private val wide: Boolean get() = stack == BarMath.Stack.ONE_ROW
    /** THM1: one row on a window that is not wide: the address takes the whole row while it is typed in. */
    private var tight = false
    /** THM1: the buttons when they are on another edge than the address (made the first time a layout asks for it). */
    var strip: ButtonStrip? = null
        private set
    /** THM1: the other features that were put on the bar; a button is made the first time a layout asks for it. */
    private val extras = LinkedHashMap<Feature, ImageButton>()
    /** THM1: told when the rows were stacked differently (the height of the bars changed). */
    var onStacked: (() -> Unit)? = null
    /** THM1: while the owner customizes the bars they show what a page would show and take no touch. */
    var editing = false
        set(v) { if (field != v) { field = v; strip?.asleep = v; sleep(v); shown = null; applyVisibility() } }
    private var homeMode = false
    private var privateSkin = pal.isPrivate

    /** Height (px) of the part of the dock that must stay visible above the keyboard while typing: the address row in portrait, the whole row on a wide window. */
    val typingBandPx: Int get() = if (wide) context.dp(BarMath.addressDp(layout)) + 1 else context.dp(BarMath.addressDp(layout))
    val actionRowPx: Int get() = if (stack == BarMath.Stack.TWO_ROWS) context.dp(BarMath.buttonBarDp(layout, 0)) else 0

    init {
        orientation = VERTICAL
        urlField.apply {
            setSingleLine()
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            background = null
            setPadding(0, 0, 0, 0)
            setSelectAllOnFocus(true)
            isSaveEnabled = false
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            privateImeOptions = app.kestrel.browser.SwoopLink.OMNIBOX_OPTION      // owner request 17: the Swoop keyboard gives this box its browser layout and still learns
            layoutParams = LayoutParams(0, LayoutParams.MATCH_PARENT, 1f)
            setOnEditorActionListener { _, id, ev ->
                if (id == EditorInfo.IME_ACTION_GO || (ev != null && ev.keyCode == KeyEvent.KEYCODE_ENTER && ev.action == KeyEvent.ACTION_DOWN)) {
                    l.onSubmit(text.toString()); true
                } else false
            }
            setOnFocusChangeListener { _, focused -> paintPill(focused); if (tight) applyVisibility(); l.onUrlFocus(focused); copyChip.refresh(); if (focused) account?.visibility = GONE else shown?.let { showAccount(it) } }
            addOnLayoutChangeListener { _, l, _, r, _, ol, _, or2, _ -> if (tight && r - l != or2 - ol) post(fitAgain) }     // THM1: the name is cut to the room it has
            setOnClickListener { copyChip.refresh() }                // a press on the bar that already has focus (the keyboard was put away): the button is there again
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun afterTextChanged(s: Editable?) { if (hasFocus()) l.onUrlText(s?.toString() ?: ""); copyChip.refresh() }
            })
        }
        pill.apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(ctx.dp(12), 0, ctx.dp(2), 0)
        }
        mask.layoutParams = LayoutParams(ctx.dp(22), ctx.dp(22)).apply { marginEnd = ctx.dp(8) }
        lock.layoutParams = LayoutParams(ctx.dp(20), ctx.dp(20)).apply { marginEnd = ctx.dp(10) }
        reload.layoutParams = LayoutParams(ctx.dp(46), ctx.dp(46))
        pill.addView(mask); pill.addView(lock); pill.addView(urlField)
        pill.addView(copyChip, LayoutParams(LayoutParams.WRAP_CONTENT, ctx.dp(30)).apply { marginStart = ctx.dp(6); marginEnd = ctx.dp(4) })
        pill.addView(chip); pill.addView(reload)
        pillHolder.clipChildren = false
        pillHolder.addView(pillGlow, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        pillHolder.addView(pill, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, ctx.dp(44), Gravity.CENTER).apply { marginStart = ctx.dp(GLOW_DP); marginEnd = ctx.dp(GLOW_DP) })
        Neon.pulse(pillGlow, 0.3f, 1f, 3400L)
        urlRow.apply { orientation = HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(ctx.dp(10), 0, ctx.dp(10), 0) }
        actionRow.apply { orientation = HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        addView(hairline, LayoutParams(LayoutParams.MATCH_PARENT, 1))
        layoutFor(if (layout.address != layout.buttons) BarMath.Stack.APART else BarMath.Stack.TWO_ROWS, 0)
        tint()
    }

    private fun actionButton(icon: Int, desc: String, click: () -> Unit): ImageButton = ImageButton(context).apply {
        setImageResource(icon)
        contentDescription = desc
        scaleType = ImageView.ScaleType.FIT_CENTER
        setPadding(0, context.dp(15), 0, context.dp(15))
        setOnClickListener { click() }
    }

    private fun button(f: Feature): View = when (f) {
        Feature.BACK -> back; Feature.FORWARD -> forward; Feature.HOME -> home; Feature.NEW_TAB -> newTab; Feature.TABS -> tabs; Feature.VIDEO -> download; Feature.MENU -> menu
        else -> extras.getOrPut(f) { extra(f) }
    }

    /** THM1: a button for a feature that is not on the bar by default. */
    private fun extra(f: Feature): ImageButton {
        lateinit var b: ImageButton
        b = actionButton(icon(f), f.label) { when (f) { Feature.RELOAD -> l.onReloadOrStop(); Feature.SHIELDS -> l.onShields(b); else -> l.onFeature(f) } }
        b.setColorFilter(pal.fg); b.background = ripple(pal.fg, null, 0f)
        shown = null                                                     // the next bind sets whether it can be pressed
        return b
    }

    /** One place in a bar: the button itself, or the button with its name under it. */
    private fun cell(f: Feature, heightDp: Int, named: Boolean): View {
        val v = button(f)
        val ctx = context
        val top = ctx.dp(if (named) maxOf(6, (heightDp - ICON_DP - 20) / 2) else maxOf(0, (heightDp - ICON_DP) / 2))
        val bottom = maxOf(0, ctx.dp(heightDp) - ctx.dp(ICON_DP) - top)
        val shift = if (named) (top - bottom) / 2f else 0f
        when (v) {
            tabs -> tabs.shiftPx = shift
            download -> download.setIconRoom(top, if (named) bottom else top)
            else -> { v.setPadding(0, top, 0, if (named) bottom else top); (v as? DotImageButton)?.shiftPx = shift }
        }
        if (!named) return v
        return FrameLayout(ctx).apply {
            clipChildren = false
            addView(v, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
            // the name takes no touch of its own (the button under it gets it) and is not read out (the button says what it is)
            addView(label(ctx, f.short, 11f, pal.muted).apply {
                gravity = Gravity.CENTER; maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END; importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO; tag = NAME
            }, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM).apply { bottomMargin = ctx.dp(maxOf(4, (heightDp - ICON_DP - 20) / 2 - 1)) })
        }
    }

    /** Portrait: [address row] over [equal buttons]. Wide: one row [back forward home | address | new tabs menu]. THM1: or the address row alone, the buttons in [strip]. */
    private fun layoutFor(now: BarMath.Stack, widthDp: Int) {
        stack = now
        tight = now == BarMath.Stack.ONE_ROW && widthDp < WIDE_DP
        urlRow.removeAllViews(); actionRow.removeAllViews(); strip?.clear()
        // children are re-parented below; remove from any previous parent first
        for (v in listOf<View>(back, forward, home, newTab, tabs, download, menu, pillHolder, spacer, urlRow, actionRow) + extras.values) (v.parent as? android.view.ViewGroup)?.removeView(v)
        while (childCount > 1) removeViewAt(1)
        val rowH = context.dp(BarMath.addressDp(layout))
        val named = BarMath.namesShown(layout, widthDp)
        val barDp = BarMath.buttonBarDp(layout, widthDp)
        val barH = context.dp(barDp)
        (pill.layoutParams as FrameLayout.LayoutParams).height = context.dp(maxOf(44, layout.size.dp - 12))                   // drawn as high as its glow, touched on at least 44 dp (paintPill)
        if (tight != packed) pack(tight)
        when (now) {
            BarMath.Stack.TWO_ROWS -> {
                urlRow.addView(pillHolder, LayoutParams(0, rowH, 1f).apply { marginStart = -context.dp(GLOW_DP); marginEnd = -context.dp(GLOW_DP) })
                addView(urlRow, LayoutParams(LayoutParams.MATCH_PARENT, rowH))
                for (f in layout.barButtons) actionRow.addView(cell(f, barDp, named), LayoutParams(0, barH, 1f))
                addView(actionRow, LayoutParams(LayoutParams.MATCH_PARENT, barH))
            }
            BarMath.Stack.ONE_ROW -> {
                val w = context.dp(BarMath.oneRowButtonDp(layout, widthDp))
                for (f in layout.beforeAddress) actionRow.addView(cell(f, barDp, named), LayoutParams(w, barH))
                actionRow.addView(pillHolder, LayoutParams(0, rowH, 1f).apply { marginStart = context.dp(6) - context.dp(GLOW_DP); marginEnd = context.dp(6) - context.dp(GLOW_DP) })
                actionRow.addView(spacer, LayoutParams(0, 1, 1f))
                for (f in layout.afterAddress) actionRow.addView(cell(f, barDp, named), LayoutParams(w, barH))
                addView(actionRow, LayoutParams(LayoutParams.MATCH_PARENT, barH))
            }
            BarMath.Stack.APART -> {
                urlRow.addView(pillHolder, LayoutParams(0, rowH, 1f).apply { marginStart = -context.dp(GLOW_DP); marginEnd = -context.dp(GLOW_DP) })
                addView(urlRow, LayoutParams(LayoutParams.MATCH_PARENT, rowH))
                val s = strip ?: ButtonStrip(context).also { strip = it; it.asleep = editing }
                s.fill(layout, layout.barButtons) { f, dp -> cell(f, dp, named && dp >= NAMED_MIN_DP) }
                s.background = Looks.barGround(context, pal, layout.buttons)
            }
        }
        applyVisibility()
    }

    override fun onMeasure(w: Int, h: Int) {
        val px = MeasureSpec.getSize(w)
        val widthDp = if (px >= context.dp(WIDE_DP)) maxOf(WIDE_DP, (px / resources.displayMetrics.density).toInt()) else minOf(WIDE_DP - 1, (px / resources.displayMetrics.density).toInt())
        lastWidthDp = widthDp
        val now = BarMath.stack(layout, widthDp)
        if (now != stack || tight != (now == BarMath.Stack.ONE_ROW && widthDp < WIDE_DP)) { layoutFor(now, widthDp); onStacked?.invoke() }
        super.onMeasure(w, h)
    }
    private var lastWidthDp = 0

    /** THM1: other buttons, another order, another place. Called outside a layout pass (the owner changed something); the state of every button follows with the next [bind]. */
    fun setLayout(n: Layout) {
        layout = n
        shown = null
        layoutFor(BarMath.stack(n, lastWidthDp), lastWidthDp)
        if (n.address == n.buttons) strip?.clear()
        tint()
    }

    /** Set BOTH layouts' states every time: the pill keeps the visibility the wide layout gave it, so rotating landscape -> portrait on Home left an empty address row once a page opened. */
    private fun applyVisibility() {
        val home = homeMode && !editing
        if (wide) { pillHolder.visibility = if (home) GONE else VISIBLE; spacer.visibility = if (home) VISIBLE else GONE; urlRow.visibility = VISIBLE }
        else { urlRow.visibility = if (home) GONE else VISIBLE; pillHolder.visibility = VISIBLE; spacer.visibility = GONE }
        hairline.visibility = if (stack == BarMath.Stack.APART && home) GONE else VISIBLE                             // no address row, no line: the page has the whole height
        if (tight || typingWide) { // the address takes the whole narrow row while it is typed in
            typingWide = tight && urlField.hasFocus()
            for (i in 0 until actionRow.childCount) { val v = actionRow.getChildAt(i); if (v !== pillHolder && v !== spacer) v.visibility = if (typingWide) GONE else VISIBLE }
        }
    }
    private var typingWide = false

    // ---- THM1: the address in a narrow bar that holds everything in one row
    private var packed = false
    /** Smaller text and tighter gaps, the shield without its number (it is in the Shields panel, and read out): so the site's name has room. */
    private fun pack(on: Boolean) {
        packed = on
        val ctx = context
        urlField.setTextSize(TypedValue.COMPLEX_UNIT_SP, if (on) 14f else 16f)
        pill.setPadding(ctx.dp(if (on) 9 else 12), 0, ctx.dp(if (on) 0 else 2), 0)
        (lock.layoutParams as LayoutParams).let { it.width = ctx.dp(if (on) 16 else 20); it.height = it.width; it.marginEnd = ctx.dp(if (on) 6 else 10) }
        (mask.layoutParams as LayoutParams).let { it.width = ctx.dp(if (on) 18 else 22); it.height = it.width; it.marginEnd = ctx.dp(if (on) 5 else 8) }
        (reload.layoutParams as LayoutParams).width = ctx.dp(if (on) 44 else 46)
        chip.setCompact(on)
        account?.setMaxNameDp(accountDp())
        shown = null
        post(fitAgain)                                                     // turned: the address has another room now, and nothing else may refresh the bar
    }

    /** What the field shows at rest: host and path; in a narrow one-row bar the site's name alone. The END of a name says whose site it is, so one that is too long loses its beginning, never its end. */
    private fun restText(url: String): String {
        val p = if (tight) UrlParts.parse(url) else null
        if (p == null || p.host.isEmpty()) return prettyUrl(url)
        val name = prettyUrl(p.scheme + "://" + p.host + (if (p.port > 0) ":${p.port}" else "") + "/").removePrefix("http://").removeSuffix("/")
        val room = urlField.width - 2
        if (room <= 0 || urlField.paint.measureText(name) <= room) return name
        var i = 1
        while (i < name.length - 4 && urlField.paint.measureText("\u2026" + name.substring(i)) > room) i++
        return "\u2026" + name.substring(i)
    }
    private val fitAgain = Runnable { if (!urlField.hasFocus()) { val t = restText(boundUrl); if (urlField.text.toString() != t) urlField.setText(t) } }


    /** Re-colour everything for the regular or the private skin. */
    fun applyPal(p: Pal) {
        pal = p
        privateSkin = p.isPrivate
        tint()
        shown = null
    }

    private fun tint() {
        background = Looks.barGround(context, pal, layout.address)
        strip?.let { it.background = Looks.barGround(context, pal, layout.buttons); it.paintNames(pal.muted) }
        for (i in 0 until actionRow.childCount) actionRow.getChildAt(i).findViewWithTag<android.widget.TextView>(NAME)?.setTextColor(pal.muted)
        for (b in extras.values) { b.setColorFilter(pal.fg); b.background = ripple(pal.fg, null, 0f) }
        hairline.setBackgroundColor(0)
        for (b in listOf(back, forward, home, newTab, menu)) { b.setColorFilter(pal.fg); b.background = ripple(pal.fg, null, 0f) }
        tabs.setPalette(pal.fg, pal.accent)
        download.setPal(pal)
        reload.setColorFilter(pal.fg); reload.background = ripple(pal.fg, null, 0f)
        mask.setColorFilter(pal.accent)
        menu.dotColor = pal.accent
        chip.setPal(pal)
        copyChip.setPal(pal)
        account?.setPal(pal)
        urlField.setTextColor(pal.fg)
        urlField.setHintTextColor(pal.muted)
        urlField.hint = if (pal.isPrivate) "Private: search or type address" else "Search or type address"
        urlField.imeOptions = EditorInfo.IME_ACTION_GO or EditorInfo.IME_FLAG_NO_EXTRACT_UI or (if (pal.isPrivate) EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING else 0)
        lock.setColorFilter(pal.muted)
        paintPill(urlField.hasFocus())
    }

    private fun paintPillGlow() {
        pillGlow.background = NeonGlowDrawable(pal.accent, context.dpf(10f), ChamferDrawable.TL or ChamferDrawable.BR, context.dpf(GLOW_DP.toFloat()), coreColor = pal.accentHi, coreWidthPx = context.dpf(1.4f))
    }

    private fun paintPill(focused: Boolean) {
        paintPillGlow()
        pill.background = ChamferDrawable(pal.pill, context.dpf(10f), ChamferDrawable.TL or ChamferDrawable.BR,
            if (focused) pal.accent else pal.divider, if (focused) context.dpf(2f) else context.dpf(1f), gloss = true, insetY = maxOf(0, 44 - (layout.size.dp - 12)) * resources.displayMetrics.density / 2f)
    }

    /** Everything bind() shows. When nothing changed since the last call the dock is left alone (no setImageResource / setText / relayout on the UI thread). */
    private data class Shown(
        val tabCount: Int, val canGoBack: Boolean, val canGoForward: Boolean, val loading: Boolean, val shieldsUp: Boolean, val blocked: Int,
        val noTab: Boolean, val urlText: String, val urlFocused: Boolean, val errorKind: Int, val secure: Boolean, val home: Boolean, val priv: Boolean,
        val account: String? = null, val accountPlace: Int = 0, val accountSite: String = "",
        val desktop: Boolean = false,
    )
    private var shown: Shown? = null

    /** [tabCount]: the tabs of the CURRENT mode (regular or private). [homeShown]: the Home screen covers the page. */
    fun bind(tab: Tab?, tabCount: Int, canGoBack: Boolean, homeShown: Boolean) {
        val accountName = if (tab == null || tab.isNewTab || privateSkin) null else Accounts.shownName(context, tab.url, tab.account)      // ACC1: two field reads while there is no added account
        boundUrl = tab?.url ?: ""
        val now = Shown(
            tabCount, canGoBack, tab?.canGoForward == true, tab?.loading == true, tab?.shields?.shieldsUp ?: true, tab?.blockedTotal() ?: 0,
            tab == null, prettyUrl(tab?.url ?: ""), urlField.hasFocus(),
            when { tab?.error == null -> 0; tab.error is ErrorScreen.Network -> 1; else -> 2 }, tab?.url?.startsWith("https://") == true, homeShown, privateSkin,
            accountName, if (accountName == null) 0 else Accounts.place(context, tab!!.url, tab.account), if (accountName == null) "" else UrlParts.hostOf(tab!!.url) ?: "",
            extras.isNotEmpty() && tab?.desktop == true,
        )
        if (now == shown) return
        shown = now
        if (homeShown != homeMode) { homeMode = homeShown; applyVisibility() }
        tabs.count = tabCount
        tabs.privateDot = privateSkin
        back.isEnabled = canGoBack
        back.alpha = if (canGoBack) 1f else 0.35f
        forward.isEnabled = tab?.canGoForward == true && !homeShown
        forward.alpha = if (forward.isEnabled) 1f else 0.35f
        home.setColorFilter(if (homeShown) pal.accent else pal.fg)
        val loading = tab?.loading == true
        reload.setImageResource(if (loading) R.drawable.ic_close else R.drawable.ic_refresh)
        reload.contentDescription = if (loading) "Stop loading" else "Reload"
        val noPage = tab == null || tab.isNewTab
        pageThere = !noPage && !homeShown
        chip.bind(tab?.shields?.shieldsUp ?: true, tab?.blockedTotal() ?: 0)
        chip.visibility = if (noPage || Feature.SHIELDS !in layout.inAddress) GONE else VISIBLE
        reload.visibility = if (noPage || Feature.RELOAD !in layout.inAddress) GONE else VISIBLE
        if (extras.isNotEmpty()) bindExtras(now, noPage || homeShown)
        mask.visibility = if (privateSkin) VISIBLE else GONE
        showAccount(now)
        if (!urlField.hasFocus()) urlField.setText(restText(tab?.url ?: ""))
        val url = tab?.url ?: ""
        when {
            noPage -> { lock.setImageResource(R.drawable.ic_search); lock.setColorFilter(pal.muted) }
            tab!!.error != null && tab.error !is ErrorScreen.Network -> { lock.setImageResource(R.drawable.ic_warning); lock.setColorFilter(pal.danger) }
            url.startsWith("https://") -> { lock.setImageResource(R.drawable.ic_lock); lock.setColorFilter(pal.muted) }
            else -> { lock.setImageResource(R.drawable.ic_warning); lock.setColorFilter(pal.danger) }
        }
        lock.contentDescription = if (url.startsWith("https://")) "Secure connection" else "Connection is not secure"
    }

    private var pageThere = false
    /** THM1: is there something for [f] to do now? (For the menu, when it is on no bar.) */
    fun offers(f: Feature): Boolean = when (f) { Feature.BACK -> back.isEnabled; Feature.FORWARD -> forward.isEnabled; Feature.RELOAD, Feature.SHIELDS -> pageThere; else -> true }

    /** THM1: the added buttons follow the rules of the menu: what needs a page is dim without one, what a private tab does not offer is dim there. */
    private fun bindExtras(s: Shown, noPage: Boolean) {
        for ((f, b) in extras) {
            val on = when (f) {
                Feature.RELOAD, Feature.SHIELDS, Feature.FIND, Feature.SHARE, Feature.DESKTOP -> !noPage
                Feature.ADD_BOOKMARK -> !noPage && !s.priv
                Feature.BOOKMARKS, Feature.HISTORY -> !s.priv
                else -> true
            }
            b.isEnabled = on; b.alpha = if (on) 1f else 0.35f
            when (f) {
                Feature.RELOAD -> { b.setImageResource(if (s.loading) R.drawable.ic_close else R.drawable.ic_refresh); b.contentDescription = if (s.loading) "Stop loading" else "Reload" }
                Feature.SHIELDS -> { b.setColorFilter(if (s.shieldsUp) pal.accent else pal.muted); b.contentDescription = if (s.shieldsUp) "Shields on, ${s.blocked} blocked on this page" else "Shields off for this site" }
                Feature.DESKTOP -> { b.setColorFilter(if (s.desktop) pal.accent else pal.fg); b.contentDescription = if (s.desktop) "Desktop site, on" else "Desktop site" }
                else -> {}
            }
        }
    }

    private fun accountDp(): Int = if (tight) 0 else if (wide) 140 else if (resources.configuration.screenWidthDp < 480) 72 else 96

    private fun showAccount(s: Shown) {
        val name = s.account
        if (name == null || (s.home && !editing) || urlField.hasFocus()) { account?.visibility = GONE; return }
        val a = account ?: AccountChip(context, pal) { l.onAccounts() }.also { account = it; pill.addView(it, pill.indexOfChild(urlField), LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT).apply { marginEnd = context.dp(6) }) }
        a.setMaxNameDp(accountDp())
        a.bind(name, s.accountPlace, s.accountSite)
        a.visibility = VISIBLE
    }

    fun fullUrlForEditing(tab: Tab?): String = tab?.url ?: ""

    /** The download icon: how many videos / sounds the page in front offers (0 = gray, more = neon blue-teal with a breathing glow). */
    fun setDownloadCount(n: Int) = download.setCount(n)

    /** An accent dot on the menu button: an app update is waiting. */
    fun setMenuDot(on: Boolean) { menu.dot = on }

    companion object {
        const val GLOW_DP = 6
        const val ROW_DP = 56
        const val WIDE_DP = BarMath.WIDE_DP
        private const val ICON_DP = 26
        private const val NAMED_MIN_DP = 56
        internal const val NAME = "name"

        /** The picture of a feature, the same one its menu entry has. */
        fun icon(f: Feature): Int = when (f) {
            Feature.BACK -> R.drawable.ic_back; Feature.FORWARD -> R.drawable.ic_forward; Feature.HOME -> R.drawable.ic_home; Feature.NEW_TAB -> R.drawable.ic_plus; Feature.TABS -> R.drawable.ic_tabs
            Feature.VIDEO -> R.drawable.ic_download; Feature.MENU -> R.drawable.ic_more; Feature.RELOAD, Feature.RELOAD_FRESH, Feature.REFRESH_SCREEN, Feature.MISSING_PARTS -> R.drawable.ic_refresh
            Feature.SHIELDS -> R.drawable.ic_shield; Feature.PRIVATE_TAB -> R.drawable.ic_mask; Feature.FIND, Feature.ADDRESS -> R.drawable.ic_search; Feature.SHARE -> R.drawable.ic_share
            Feature.ADD_BOOKMARK -> R.drawable.ic_star; Feature.DESKTOP -> R.drawable.ic_desktop; Feature.BOOKMARKS -> R.drawable.ic_bookmarks; Feature.HISTORY -> R.drawable.ic_history
            Feature.DOWNLOADS -> R.drawable.ic_folder; Feature.SETTINGS -> R.drawable.ic_settings; Feature.ACCOUNTS -> R.drawable.ic_person; Feature.PHONE -> R.drawable.ic_phone
            Feature.DIAGNOSTICS -> R.drawable.ic_pulse; Feature.UPDATES -> R.drawable.ic_update; Feature.CLOSE_ALL -> R.drawable.ic_close
        }
    }

    override fun onInterceptTouchEvent(ev: android.view.MotionEvent): Boolean = editing || super.onInterceptTouchEvent(ev)
    @android.annotation.SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(ev: android.view.MotionEvent): Boolean = editing || super.onTouchEvent(ev)
}

/** THM1: a bar that is only the preview: no touch (its own onInterceptTouchEvent), no key, and a screen reader does not offer it. */
private fun LinearLayout.sleep(on: Boolean) {
    importantForAccessibility = if (on) View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS else View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
    descendantFocusability = if (on) ViewGroup.FOCUS_BLOCK_DESCENDANTS else ViewGroup.FOCUS_BEFORE_DESCENDANTS
}

/** THM1: the buttons on an edge of their own: a row at the top or the bottom, or a column down one side of the window. The buttons share its length evenly. */
class ButtonStrip(ctx: Context) : LinearLayout(ctx) {
    private var layout: Layout? = null
    private var make: ((Feature, Int) -> View)? = null
    private var features: List<Feature> = emptyList()
    private var cellDp = 0
    /** While the owner customizes the bars they take no touch. */
    var asleep = false
        set(v) { field = v; sleep(v) }
    val side: Boolean get() = layout?.let { it.buttons == Edge.LEFT || it.buttons == Edge.RIGHT } == true

    init { gravity = Gravity.CENTER; clipChildren = false; clipToPadding = false }

    fun clear() { removeNamed(); features = emptyList(); layout = null; make = null; cellDp = 0 }

    /** The buttons themselves go back to being nobody's child, so the next layout can take them. */
    private fun removeNamed() { for (i in 0 until childCount) (getChildAt(i) as? FrameLayout)?.takeIf { it.findViewWithTag<View>(BottomDock.NAME) != null }?.removeAllViews(); removeAllViews() }

    fun fill(l: Layout, f: List<Feature>, cell: (Feature, Int) -> View) {
        removeNamed()
        layout = l; features = f; make = cell
        if (side) { orientation = VERTICAL; cellDp = 0; build(if (cellDp == 0) l.size.dp else cellDp) }
        else {
            orientation = HORIZONTAL
            val dp = BarMath.buttonBarDp(l, 0)
            for (x in f) addView(cell(x, dp), LayoutParams(0, context.dp(dp), 1f))
        }
        requestLayout()
    }

    private fun build(dp: Int) {
        if (dp == cellDp) return
        removeNamed()
        cellDp = dp
        val m = make ?: return
        for (x in features) addView(m(x, dp), LayoutParams(LayoutParams.MATCH_PARENT, context.dp(dp)))
    }

    /** A side strip divides the height it gets (upright, sideways, split screen) before its children are measured, in the same pass. */
    override fun onMeasure(w: Int, h: Int) {
        val l = layout
        if (l != null && side) build(BarMath.sideButtonDp(l, (MeasureSpec.getSize(h) / resources.displayMetrics.density).toInt()))
        super.onMeasure(w, h)
    }

    fun paintNames(color: Int) { for (i in 0 until childCount) getChildAt(i).findViewWithTag<android.widget.TextView>(BottomDock.NAME)?.setTextColor(color) }

    override fun onInterceptTouchEvent(ev: android.view.MotionEvent): Boolean = asleep || super.onInterceptTouchEvent(ev)
    @android.annotation.SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(ev: android.view.MotionEvent): Boolean = asleep || super.onTouchEvent(ev)
}

/** An ImageButton with an optional accent dot at its top-right (e.g. "an update is waiting" on the menu button). */
class DotImageButton(ctx: Context) : ImageButton(ctx) {
    private val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    var dotColor = 0
    /** THM1: how far the icon sits above the middle (names under the buttons): the dot goes with it. */
    var shiftPx = 0f
        set(v) { if (field != v) { field = v; invalidate() } }
    var dot = false
        set(v) { if (field != v) { field = v; invalidate() } }

    override fun onDraw(c: android.graphics.Canvas) {
        super.onDraw(c)
        if (dot) { paint.color = dotColor; c.drawCircle(width / 2f + context.dpf(10f), height / 2f + shiftPx - context.dpf(11f), context.dpf(5f), paint) }
    }
}
