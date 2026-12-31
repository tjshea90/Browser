package app.kestrel.browser.ui

import android.content.Context
import android.content.res.ColorStateList
import android.text.InputType
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import app.kestrel.browser.R
import app.kestrel.core.clear.KeepSites
import app.kestrel.core.filter.Psl

/**
 * CLR1 + CLR2 (owner, 2026-11-28): ONE "Clear browsing data" screen, opened from History (and from Settings), like Brave's: history, cookies and other site data, cached images and files in one go, and
 * - the part Brave / Chrome call "important sites" - a list of the sites to KEEP signed in to (their cookies and site data stay; everything else goes). The list is ticked for the sites the person
 * probably is signed in to (claude.ai, e-mail ...) and for what was kept last time; the person can tick, un-tick and add a site by name.
 * The planning is core [KeepSites]; the engine calls live in the host (research/CLEAR_DATA_KEEP_SITES.md).
 */
class ClearDataPanel(ctx: Context, private val pal: Pal, private val l: Listener) : LinearLayout(ctx) {
    interface Listener {
        /** Kestrel G can clear everything except some sites; a build whose engine cannot says false and the keep list is not shown. */
        val canKeep: Boolean
        /** Asked when the panel opens; [done] may be called from any thread. The list is the planner's ([KeepSites.suggest]). */
        fun loadSites(done: (List<KeepSites.Choice>) -> Unit)
        /** The person pressed "Clear data". [done] gets the sentence to show (any thread). */
        fun clear(request: KeepSites.Request, done: (String) -> Unit)
        fun close()
    }

    private class Box(val row: View, val check: CheckBox)
    private class SiteRow(val site: String, val box: CheckBox)

    private val history = box("Browsing history", "Addresses you visited, page previews and the Back lists of your tabs.", true)
    private val siteData = box("Cookies and other site data", "Signs you out of sites, except the ones you keep below. Saved site storage goes too.", true)
    private val cache = box("Cached images and files", "Frees storage. Pages load a little slower the first time.", true)
    private val permissions = box("Site permissions", "What sites were allowed or blocked (location, camera, notifications ...).", false)

    private val keepHead = label(ctx, "Stay signed in to these sites", 16f, pal.fg, bold = true).apply { includeFontPadding = true }
    private val keepHelp = label(ctx, "", 13f, pal.muted).apply { includeFontPadding = true; setPadding(0, ctx.dp(2), 0, ctx.dp(6)) }
    private val sites = LinearLayout(ctx).apply { orientation = VERTICAL }
    private val addField = EditText(ctx)
    private val status = label(ctx, "", 13f, pal.muted).apply { includeFontPadding = true; gravity = Gravity.CENTER }
    private val go = pillButton(ctx, "Clear data", pal.danger, pal.dangerOn) { press() }
    private val keepBlock = LinearLayout(ctx).apply { orientation = VERTICAL }
    private val rows = ArrayList<SiteRow>()
    private var offered = LinkedHashSet<String>()
    private var busy = false

    init {
        orientation = VERTICAL
        setBackgroundColor(pal.windowBg)
        isClickable = true
        val header = LinearLayout(ctx).apply { orientation = HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setBackgroundColor(pal.chromeBg); setPadding(ctx.dp(4), 0, ctx.dp(8), 0) }
        header.addView(iconButton(ctx, R.drawable.ic_back, "Back", pal.fg) { if (!busy) l.close() })
        header.addView(label(ctx, "Clear browsing data", 20f, pal.fg, bold = true).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END; includeFontPadding = true },
            LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = ctx.dp(8) })
        addView(header, LayoutParams(LayoutParams.MATCH_PARENT, ctx.dp(56)))

        val body = LinearLayout(ctx).apply { orientation = VERTICAL; setPadding(ctx.dp(8), ctx.dp(8), ctx.dp(8), ctx.dp(16)) }
        for (b in listOf(history, siteData, cache, permissions)) body.addView(b.row, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        body.addView(label(ctx, "Time range: everything. Bookmarks, downloads and Settings are kept.", 12f, pal.muted).apply { includeFontPadding = true; setPadding(ctx.dp(8), ctx.dp(8), ctx.dp(8), 0) })

        keepBlock.setPadding(ctx.dp(8), ctx.dp(16), ctx.dp(8), 0)
        keepBlock.addView(keepHead)
        keepBlock.addView(keepHelp)
        keepBlock.addView(sites, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        keepBlock.addView(addRow(), LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply { topMargin = ctx.dp(8) })
        body.addView(keepBlock, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        val scroll = ScrollView(ctx).apply { isVerticalScrollBarEnabled = false; addView(body, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)) }
        addView(scroll, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))

        val bar = LinearLayout(ctx).apply { orientation = VERTICAL; setBackgroundColor(pal.chromeBg); setPadding(ctx.dp(16), ctx.dp(8), ctx.dp(16), ctx.dp(10)) }
        bar.addView(status, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        bar.addView(go, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply { topMargin = ctx.dp(4) })
        addView(bar, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        siteData.check.setOnCheckedChangeListener { _, _ -> refreshKeepBlock() }
        permissions.check.setOnCheckedChangeListener { _, _ -> refreshKeepBlock() }
        keepBlock.visibility = if (l.canKeep) VISIBLE else GONE
        refreshKeepBlock()
    }

    /** Called when the panel is put on screen: asks the host for the list again (what was kept and what the engine holds can have changed). */
    fun open() {
        busy = false; go.isEnabled = true; go.alpha = 1f; status.text = ""
        if (!l.canKeep) return
        sites.removeAllViews(); rows.clear(); offered = LinkedHashSet()
        sites.addView(label(context, "Looking for your sites ...", 14f, pal.muted).apply { includeFontPadding = true; setPadding(context.dp(8), context.dp(8), 0, context.dp(8)) })
        l.loadSites { list -> post { showSites(list) } }
    }

    private fun showSites(list: List<KeepSites.Choice>) {
        sites.removeAllViews(); rows.clear(); offered = LinkedHashSet()
        if (list.isEmpty()) sites.addView(label(context, "No sites with saved data yet. Add one below to keep it next time.", 14f, pal.muted).apply { includeFontPadding = true; setPadding(context.dp(8), context.dp(8), 0, context.dp(8)) })
        val accounts = app.kestrel.browser.data.Accounts.get(context)                          // ACC1: a kept site keeps every account of it
        for (c in list) { val n = accounts.addedFor(c.site).size; addSite(c.site, if (n == 0) c.note else "${c.note} · ${n + 1} accounts", c.ticked); offered.add(c.site) }
        refreshKeepBlock()
    }

    private fun addSite(site: String, note: String, ticked: Boolean) {
        if (rows.any { it.site == site }) { rows.first { it.site == site }.box.isChecked = true; refreshKeepBlock(); return }   // AH3 F32: the count on the button follows the tick
        val row = LinearLayout(context).apply { orientation = HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; minimumHeight = context.dp(52); setPadding(context.dp(8), context.dp(4), context.dp(8), context.dp(4)) }
        val cb = CheckBox(context).apply { isChecked = ticked; buttonTintList = ColorStateList.valueOf(pal.accent); isClickable = false; isFocusable = false }
        val text = LinearLayout(context).apply { orientation = VERTICAL }
        text.addView(label(context, site, 16f, pal.fg).apply { includeFontPadding = true; maxLines = 1; ellipsize = TextUtils.TruncateAt.END })
        text.addView(label(context, note, 12f, pal.muted).apply { includeFontPadding = true; maxLines = 1; ellipsize = TextUtils.TruncateAt.END })
        row.addView(cb, LayoutParams(context.dp(40), context.dp(40)))
        row.addView(text, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = context.dp(6) })
        row.background = ripple(pal.fg, null, 0f)
        row.isClickable = true
        row.setOnClickListener { cb.toggle(); refreshKeepBlock() }
        sites.addView(row, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        rows.add(SiteRow(site, cb))
        refreshKeepBlock()
    }

    private fun addRow(): View {
        val r = LinearLayout(context).apply { orientation = HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        addField.apply {
            hint = "Add a site, for example claude.ai"
            setHintTextColor(pal.muted); setTextColor(pal.fg); textSize = 15f
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            // what is typed here names a site the person uses: a private skin keeps the keyboard from learning it, like every other field of a private tab (PV1)
            imeOptions = EditorInfo.IME_ACTION_DONE or EditorInfo.IME_FLAG_NO_EXTRACT_UI or (if (pal.isPrivate) EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING else 0)
            setSingleLine(); background = roundedBg(pal.pill, context.dpf(8f), pal.divider, 1)
            setPadding(context.dp(12), context.dp(8), context.dp(12), context.dp(8))
            setOnEditorActionListener { _, _, _ -> addTyped(); true }
        }
        r.addView(addField, LayoutParams(0, context.dp(44), 1f))
        r.addView(textButton(context, "Add", pal.accent) { addTyped() })
        return r
    }

    private fun addTyped() {
        val site = KeepSites.siteOf(Psl.default, addField.text.toString())
        if (site == null) { status.text = "That is not a site name."; return }
        status.text = ""
        addSite(site, "Added by you", true)
        addField.setText("")
    }

    private fun refreshKeepBlock() {
        val on = siteData.check.isChecked || permissions.check.isChecked
        keepHelp.text = if (on) "Ticked sites keep their cookies and site data, so you stay signed in. Every other site is cleared."
        else "Tick the box \"Cookies and other site data\" above to choose sites to keep."
        keepHelp.alpha = 1f
        sites.alpha = if (on) 1f else 0.4f
        val n = rows.count { it.box.isChecked }
        go.text = if (n > 0 && on && l.canKeep) "Clear data, keep $n ${if (n == 1) "site" else "sites"}" else "Clear data"
    }

    /** What the boxes say now (also used by the tests). */
    fun request(): KeepSites.Request = KeepSites.Request(history.check.isChecked, siteData.check.isChecked, cache.check.isChecked, permissions.check.isChecked,
        if (l.canKeep) rows.filter { it.box.isChecked }.map { it.site }.toCollection(LinkedHashSet()) else emptySet(), offered)

    private fun press() {
        if (busy) return
        val req = request()
        if (req.nothing) { status.text = "Tick at least one thing to clear."; return }
        busy = true; go.alpha = 0.5f; go.isEnabled = false
        status.text = "Clearing ..."
        l.clear(req) { msg -> post { status.text = msg; l.close() } }
    }

    private fun box(title: String, sub: String, on: Boolean): Box {
        val row = LinearLayout(ctx()).apply { orientation = HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; minimumHeight = ctx().dp(60); setPadding(ctx().dp(8), ctx().dp(6), ctx().dp(8), ctx().dp(6)) }
        val cb = CheckBox(ctx()).apply { isChecked = on; buttonTintList = ColorStateList.valueOf(pal.accent); isClickable = false; isFocusable = false }
        val t = LinearLayout(ctx()).apply { orientation = VERTICAL }
        t.addView(label(ctx(), title, 16f, pal.fg).apply { includeFontPadding = true })
        t.addView(label(ctx(), sub, 13f, pal.muted).apply { includeFontPadding = true; setPadding(0, ctx().dp(2), 0, 0) })
        row.addView(cb, LayoutParams(ctx().dp(40), ctx().dp(40)))
        row.addView(t, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = ctx().dp(6) })
        row.background = ripple(pal.fg, null, 0f)
        row.isClickable = true
        row.setOnClickListener { cb.toggle() }
        return Box(row, cb)
    }

    private fun ctx(): Context = context

    /** Back pressed while the panel is up: closes it, unless a clear is running. */
    fun onBack(): Boolean { if (busy) return true; l.close(); return true }

}
