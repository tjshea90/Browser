package app.kestrel.browser.ui

import android.app.AlertDialog
import android.content.Context
import android.graphics.Paint
import android.graphics.Typeface
import android.text.InputFilter
import android.text.InputType
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Toast
import app.kestrel.browser.R
import app.kestrel.browser.data.Accounts
import app.kestrel.core.account.AccountId
import app.kestrel.core.account.SiteAccounts
import java.security.SecureRandom

/** The mark of an account: the first letter of its name on a small tile. The colour goes by the account's place in the list and never stands alone: the name is always next to it. */
class AccountBadge(ctx: Context) : View(ctx) {
    private var letter = "?"
    private val bg = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFF2F3F5.toInt(); textAlign = Paint.Align.CENTER; typeface = Typeface.DEFAULT_BOLD }
    private val shape = android.graphics.Path()
    private val box = android.graphics.RectF()

    fun set(name: String, place: Int): AccountBadge {
        letter = if (name.isEmpty()) "?" else name.substring(0, Character.charCount(name.codePointAt(0))).uppercase()
        bg.color = COLORS[place.coerceAtLeast(0) % COLORS.size]
        invalidate(); return this
    }

    override fun onDraw(c: android.graphics.Canvas) {
        box.set(0f, 0f, width.toFloat(), height.toFloat())
        ChamferDrawable.path(box, height * 0.28f, ChamferDrawable.TL or ChamferDrawable.BR, shape)
        c.drawPath(shape, bg)
        fg.textSize = height * 0.56f
        c.drawText(letter, width / 2f, height / 2f - (fg.descent() + fg.ascent()) / 2f, fg)
    }

    companion object {
        /** Told apart at a glance and dark enough for the light letter (contrast 4.5 and more); no violet, that is the private skin's. */
        val COLORS = intArrayOf(0xFF1F5FA8.toInt(), 0xFFA23B22.toInt(), 0xFF1D6B43.toInt(), 0xFF7A5A00.toInt(), 0xFF9A2B5C.toInt(), 0xFF1B6673.toInt())
    }
}

/** ACC1: which account the page in front is signed in with; a tap opens the list. Only there when a site has more than one account (or the page belongs to an added one): otherwise the address bar looks as it always did. */
class AccountChip(ctx: Context, private var pal: Pal, onClick: () -> Unit) : LinearLayout(ctx) {
    private val badge = AccountBadge(ctx)
    private val name = label(ctx, "", 13f, pal.fg, bold = true).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END; includeFontPadding = true; setPadding(ctx.dp(6), 0, 0, 0) }

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        minimumWidth = ctx.dp(48); minimumHeight = ctx.dp(44)
        setPadding(ctx.dp(6), 0, ctx.dp(8), 0)
        badge.importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO; name.importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        addView(badge, LayoutParams(ctx.dp(22), ctx.dp(22))); addView(name)
        isClickable = true; isFocusable = true
        setOnClickListener { onClick() }
        visibility = GONE
        setPal(pal)
    }

    fun setPal(p: Pal) { pal = p; background = ripple(p.fg, null, 0f); name.setTextColor(p.fg) }

    /** 0 = the badge alone (THM1: a narrow bar that holds everything in one row). */
    fun setMaxNameDp(dp: Int) { name.maxWidth = context.dp(dp); name.visibility = if (dp > 0) VISIBLE else GONE }

    fun bind(account: String, place: Int, site: String) {
        name.text = account; badge.set(account, place)
        contentDescription = "Account $account on $site. Switch account"
    }
}

/**
 * ACC1 (owner 2026-12-27: "Make a clean, easy gui to switch between logged in accounts on the same website"): the list of a site's accounts in the sheet at the bottom. One tap on a line switches; the lines never change places.
 * Kestrel cannot know whether a website takes an account for signed in, so the list never says "signed in" or "signed out". No name or site is logged.
 */
class AccountsSheet(private val ctx: Context, private val pal: Pal, private val sheet: SheetHost, private val host: Host) {
    enum class PageState { /** in front */ FRONT, /** in this tab and awake */ READY, /** in this tab, put to sleep */ ASLEEP, /** not open in this tab */ NONE }

    interface Host {
        fun pageState(account: String?): PageState
        fun switchTo(account: String?)
        /** The account is off the list: close its pages and delete its data. */
        fun removed(id: String)
        fun changed()
    }

    fun show(site: String, current: String?) {
        val list = Accounts.get(ctx); val lines = list.linesFor(site, current); val single = lines.size == 1
        val col = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL; setPadding(0, 0, 0, ctx.dp(12)) }
        col.addView(label(ctx, if (single) "Add an account to be signed in to this site more than once. Each account keeps its own sign-in." else "Switching doesn't sign anyone out.", 13f, pal.muted).apply {
            includeFontPadding = true; setPadding(ctx.dp(20), 0, ctx.dp(20), ctx.dp(8)) })
        var here: View? = null
        lines.forEachIndexed { i, l -> val r = row(site, l, i, host.pageState(l.id), l.id == current, single); if (l.id == current) here = r; col.addView(r, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)) }
        col.addView(LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; minimumHeight = ctx.dp(56); setPadding(ctx.dp(20), 0, ctx.dp(16), 0)
            background = ripple(pal.fg, null, 0f); isClickable = true; isFocusable = true; contentDescription = "Add account"
            addView(ImageView(ctx).apply { setImageResource(R.drawable.ic_plus); setColorFilter(pal.accent) }, LinearLayout.LayoutParams(ctx.dp(24), ctx.dp(24)).apply { marginStart = ctx.dp(4); marginEnd = ctx.dp(20) })
            addView(label(ctx, "Add account", 16f, pal.accent, bold = true).apply { includeFontPadding = true })
            setOnClickListener { addDialog(site) }
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        sheet.show("Accounts on $site", col)
        here?.let { v -> if (lines.size > 6) v.post { v.requestRectangleOnScreen(android.graphics.Rect(0, 0, v.width, v.height), true) } }      // a long list opens where the current account is
    }

    private fun row(site: String, l: SiteAccounts.Line, place: Int, state: PageState, current: Boolean, single: Boolean): View {
        val r = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; minimumHeight = ctx.dp(56) }
        val main = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; minimumHeight = ctx.dp(56); setPadding(ctx.dp(20), ctx.dp(6), ctx.dp(8), ctx.dp(6)); background = ripple(pal.fg, null, 0f); isClickable = true; isFocusable = true }
        main.addView(AccountBadge(ctx).set(l.name, place).apply { importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO }, LinearLayout.LayoutParams(ctx.dp(32), ctx.dp(32)).apply { marginEnd = ctx.dp(16) })
        val text = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        text.addView(label(ctx, l.name, 16f, pal.fg, bold = current).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END; includeFontPadding = true })
        val sub = when (state) { PageState.FRONT -> "Using now"; PageState.READY -> "Ready"; PageState.ASLEEP -> "Opens where you left off"; PageState.NONE -> "" }
        if (sub.isNotEmpty()) text.addView(label(ctx, sub, 12f, if (current) pal.accent else pal.muted).apply { includeFontPadding = true })
        main.addView(text, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        if (current) main.addView(ImageView(ctx).apply { setImageResource(R.drawable.ic_check); setColorFilter(pal.accent) }, LinearLayout.LayoutParams(ctx.dp(22), ctx.dp(22)))
        main.isSelected = current
        main.contentDescription = l.name + (if (sub.isNotEmpty()) ", $sub" else "")
        main.setOnClickListener { sheet.dismiss(); host.switchTo(l.id) }              // (the one in use too: on the Home screen it brings its page back, anywhere else nothing happens)
        r.addView(main, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        if (!single) r.addView(iconButton(ctx, R.drawable.ic_more, (if (l.id == null) "Rename " else "Rename or remove ") + l.name, pal.muted, 48) { more(site, l) }, LinearLayout.LayoutParams(ctx.dp(48), ctx.dp(48)).apply { marginEnd = ctx.dp(8) })
        return r
    }

    private fun more(site: String, l: SiteAccounts.Line) {
        if (l.id == null) { renameDialog(site, l); return }                      // the first account is the ordinary login: it has a name, but it can't be removed
        AlertDialog.Builder(ctx).setTitle(l.name).setItems(arrayOf("Rename", "Remove account")) { _, i -> if (i == 0) renameDialog(site, l) else removeDialog(site, l) }.show()
    }

    private fun field(text: String, hintText: String) = EditText(ctx).apply {
        setSingleLine(); inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        filters = arrayOf(InputFilter.LengthFilter(SiteAccounts.MAX_NAME)); hint = hintText; contentDescription = hintText; setText(text); setSelectAllOnFocus(true)
        importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
    }

    private fun addDialog(site: String) {
        val list = Accounts.get(ctx); val first = list.addedFor(site).isEmpty()
        val col = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL; setPadding(ctx.dp(24), ctx.dp(8), ctx.dp(24), 0) }
        fun caption(s: String) = col.addView(label(ctx, s, 13f, pal.muted).apply { includeFontPadding = true; setPadding(0, ctx.dp(10), 0, 0) })
        val now = if (first) { caption("Name for the account you use now"); field(list.firstName(site), "Name for the account you use now").also { col.addView(it) } } else null
        caption("Name for the new account"); val fresh = field(list.suggestName(site), "Name for the new account"); col.addView(fresh)
        ask("Add account", col, "Add") {
            val id = AccountId.make(SecureRandom()); val c = Accounts.get(ctx).add(id, site, fresh.text.toString(), now?.text?.toString())
            if (c.problem == null) { Accounts.set(ctx, c.list); sheet.dismiss(); host.changed(); host.switchTo(id); say("Sign in here. Your other accounts stay signed in.") }
            c.problem
        }
    }

    private fun renameDialog(site: String, l: SiteAccounts.Line) {
        val col = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL; setPadding(ctx.dp(24), ctx.dp(8), ctx.dp(24), 0) }
        val f = field(l.name, "Name"); col.addView(f)
        ask("Rename account", col, "Save") {
            val c = Accounts.get(ctx).rename(site, l.id, f.text.toString())
            if (c.problem == null) { Accounts.set(ctx, c.list); sheet.dismiss(); host.changed() }
            c.problem
        }
    }

    private fun removeDialog(site: String, l: SiteAccounts.Line) {
        val id = l.id ?: return; val home = Accounts.get(ctx).byId(id)?.site ?: site
        AlertDialog.Builder(ctx).setTitle("Remove ${l.name}?")
            .setMessage("This closes its open pages, signs ${l.name} out on this tablet and deletes what $home saved for it here. The account itself isn't deleted. Your other accounts stay signed in.")
            .setPositiveButton("Remove") { _, _ -> Accounts.set(ctx, Accounts.get(ctx).remove(id)); sheet.dismiss(); host.removed(id); host.changed() }
            .setNegativeButton("Keep", null).show()
    }

    /** A dialog that stays open, with the reason, when the name can't be used. */
    private fun ask(title: String, body: View, yes: String, act: () -> SiteAccounts.Problem?) {
        val d = AlertDialog.Builder(ctx).setTitle(title).setView(body).setPositiveButton(yes, null).setNegativeButton("Cancel", null).create()
        d.window?.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE)
        d.show()
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {              // (set right after show(): there is no moment in which the button only closes the dialog)
            when (act()) {
                null -> d.dismiss()
                SiteAccounts.Problem.EMPTY -> say("Type a name first.")
                SiteAccounts.Problem.TAKEN -> say("You already use that name on this site.")
                SiteAccounts.Problem.FULL -> say("This site already has ${SiteAccounts.MAX_PER_SITE} accounts. Remove one first.")
                SiteAccounts.Problem.UNKNOWN -> { say("This account isn't there any more."); d.dismiss() }
            }
        }
    }

    private fun say(s: String) = Toast.makeText(ctx, s, Toast.LENGTH_LONG).show()
}
