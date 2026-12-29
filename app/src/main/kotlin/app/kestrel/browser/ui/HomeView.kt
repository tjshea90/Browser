package app.kestrel.browser.ui

import android.content.Context
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import app.kestrel.browser.R
import app.kestrel.browser.data.Entry
import app.kestrel.core.look.HomePart

/**
 * The Home screen (owner request): pure black, one large stylized field in the middle. Words search Google, an address opens that address.
 * Nothing else competes with it - a small wordmark above, one faint line of what Shields saved below. The field is a glossy chamfered slab with a
 * neon-blue search block and a soft breathing glow; its edge goes ice-bright while it has focus. It is also the new-tab page.
 */
class HomeView(ctx: Context, private var pal: Pal, private val brand: String, private val l: AddressListener) : FrameLayout(ctx) {
    val field = EditText(ctx)
    private val column = LinearLayout(ctx)
    private val brandIcon = ImageView(ctx)
    private val brandText = label(ctx, wordmark(brand), 15f, pal.fg, bold = true)
    private val badge = label(ctx, "PRIVATE", 11f, pal.accentOn, bold = true)
    private val box = LinearLayout(ctx)
    private val block = ImageView(ctx)
    private val go = ImageButton(ctx)
    private val stats = label(ctx, "", 12f, pal.muted)
    private val hint = label(ctx, "", 13f, pal.muted)
    /** PERF17b: "Continue: <page>" under the search field after a long break (the page that was in front waits for this tap, like Firefox for Android's opening screen). Hidden when there is nothing to continue. */
    private val cont = label(ctx, "", 15f, pal.accentHi, bold = true)
    private var continueText: String? = null
    var onContinue: (() -> Unit)? = null
    val suggest = SuggestionList(ctx, pal, reverse = false) { value -> l.onSubmit(value) }
    /** FAV1a: up to 5 pinned sites under the field (Brave-like tiles); hidden while the suggestion list needs the room. */
    val pins = PinsRow(ctx, pal)
    private var lastFieldFocus = false
    /** Behind everything: the mood of the owner's reaper photo (blue flames from the bottom corners, the scythe's arc). Static. */
    private val backdrop = HomeBackdrop(ctx, pal.accent, pal.deep, pal.accentHi)
    /** The glow around the field (a sibling BEHIND the column, so the layout of the column is untouched); it breathes via [Neon]. */
    private val glow = GlowView(ctx)

    init {
        isClickable = true // swallow touches: the page underneath must never receive them
        isFocusableInTouchMode = false

        field.apply {
            setSingleLine()
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            background = null
            setPadding(ctx.dp(16), 0, ctx.dp(4), 0)
            setSelectAllOnFocus(true)
            isSaveEnabled = false
            gravity = Gravity.CENTER_VERTICAL
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            privateImeOptions = app.kestrel.browser.SwoopLink.OMNIBOX_OPTION
            setOnEditorActionListener { _, id, ev ->
                if (id == EditorInfo.IME_ACTION_GO || (ev != null && ev.keyCode == KeyEvent.KEYCODE_ENTER && ev.action == KeyEvent.ACTION_DOWN)) {
                    l.onSubmit(text.toString()); true
                } else false
            }
            setOnFocusChangeListener { _, focused -> lastFieldFocus = focused; paintBox(); showContinue(); l.onUrlFocus(focused) }
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun afterTextChanged(s: Editable?) {
                    go.visibility = if (s.isNullOrEmpty()) GONE else VISIBLE
                    if (hasFocus()) l.onUrlText(s?.toString() ?: "")
                }
            })
        }
        block.apply { setImageResource(R.drawable.ic_search); scaleType = ImageView.ScaleType.CENTER; contentDescription = "Search" }
        go.apply {
            setImageResource(R.drawable.ic_forward); scaleType = ImageView.ScaleType.CENTER; contentDescription = "Go"; visibility = GONE
            setOnClickListener { l.onSubmit(field.text.toString()) }
        }
        box.apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(ctx.dp(2), ctx.dp(2), ctx.dp(2), ctx.dp(2))
            addView(block, LinearLayout.LayoutParams(ctx.dp(64), LinearLayout.LayoutParams.MATCH_PARENT))
            addView(field, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f))
            addView(go, LinearLayout.LayoutParams(ctx.dp(56), LinearLayout.LayoutParams.MATCH_PARENT))
        }
        paintName()
        badge.letterSpacing = 0.16f
        badge.setPadding(ctx.dp(8), ctx.dp(3), ctx.dp(8), ctx.dp(3))
        val brandRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(brandIcon, LinearLayout.LayoutParams(ctx.dp(BRAND_DP), ctx.dp(BRAND_DP)).apply { marginEnd = ctx.dp(8) })
            addView(brandText)
            addView(badge, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginStart = ctx.dp(12) })
        }
        column.orientation = LinearLayout.VERTICAL
        column.gravity = Gravity.CENTER_HORIZONTAL
        column.addView(brandRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, ctx.dp(BRAND_DP)))
        column.addView(box, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, ctx.dp(FIELD_DP)).apply { topMargin = ctx.dp(GAP_DP) })
        pins.visibility = GONE
        column.addView(pins, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = ctx.dp(PINS_GAP_DP) })
        cont.apply {
            gravity = Gravity.CENTER
            setSingleLine(); ellipsize = android.text.TextUtils.TruncateAt.END
            setPadding(ctx.dp(18), ctx.dp(12), ctx.dp(18), ctx.dp(12))
            minimumHeight = ctx.dp(48)                                   // a finger-sized target
            visibility = GONE
            isClickable = true
            setOnClickListener { onContinue?.invoke() }
        }
        column.addView(cont, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = ctx.dp(10) })
        column.addView(hint, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = ctx.dp(14) })
        suggest.visibility = GONE
        column.addView(suggest, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = ctx.dp(10) })
        addView(backdrop, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(glow, LayoutParams(0, 0, Gravity.TOP or Gravity.START))
        addView(column, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.CENTER_HORIZONTAL))
        addView(stats, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { bottomMargin = ctx.dp(22) })
        tint()
        Neon.pulse(glow, 0.3f, 1f, 3400L)
    }

    fun applyPal(p: Pal) { pal = p; tint() }

    /** THM1: the app's symbol in the look's own colour: its lights and darks stay, the hue is the accent's. */
    private fun inAccent(c: Int): android.graphics.ColorFilter {
        fun row(v: Int): FloatArray { val k = v / 255f * 1.55f; return floatArrayOf(0.30f * k, 0.59f * k, 0.11f * k, 0f, 0f) }
        return android.graphics.ColorMatrixColorFilter(row((c shr 16) and 255) + row((c shr 8) and 255) + row(c and 255) + floatArrayOf(0f, 0f, 0f, 1f, 0f))
    }

    /** THM1: the first look writes the name in spaced capitals, the others as a plain word. */
    private fun wordmark(s: String) = if (Looks.theme.spacedName) s else s.lowercase().replaceFirstChar { it.uppercase() }
    private fun paintName() { brandText.letterSpacing = if (Looks.theme.spacedName) 0.28f else 0f; brandText.setTextSize(TypedValue.COMPLEX_UNIT_SP, if (Looks.theme.spacedName) 15f else 21f) }

    /** THM1: another look, or other parts of Home shown: colours follow with [applyPal]. */
    fun applyLook() {
        brandText.text = wordmark(brand); paintName()
        placedW = -1; requestLayout()
        showPins()
    }

    /** PERF17b: the Continue line's text, or null to hide it. Hidden too while the search field has the keyboard (the suggestions need the room). */
    fun bindContinue(text: String?) { if (continueText != text) { continueText = text; cont.text = text ?: "" }; showContinue() }
    private fun showContinue() { val v = if (continueText != null && !lastFieldFocus) VISIBLE else GONE; if (cont.visibility != v) cont.visibility = v }

    private fun tint() {
        setBackgroundColor(pal.windowBg)
        // SP1 (owner message 41): the brand mark is the app's own symbol (the shield with the falcon of the icon in the app drawer), not a flat shield; the private Home keeps a small violet shield so the two cannot be mistaken
        if (pal.isPrivate) { brandIcon.setImageResource(R.drawable.ic_shield); brandIcon.setColorFilter(pal.accent); brandIcon.setPadding(context.dp(10), context.dp(10), context.dp(10), context.dp(10)) }
        else { brandIcon.setImageResource(R.drawable.ic_launcher_foreground); if (Looks.first) brandIcon.clearColorFilter() else brandIcon.colorFilter = inAccent(pal.accent); brandIcon.setPadding(0, 0, 0, 0) }
        brandText.setTextColor(pal.fg)
        // THM1: the name can be hidden (its room stays, so the field does not jump); a private Home always says what it is. The flames belong to the first look; hidden = their mask is never built.
        val showName = pal.isPrivate || Looks.layout.shows(HomePart.BRAND)
        brandIcon.visibility = if (showName) VISIBLE else INVISIBLE; brandText.visibility = brandIcon.visibility
        backdrop.visibility = if (Looks.theme.glow && Looks.layout.shows(HomePart.ART)) VISIBLE else GONE
        stats.visibility = if (Looks.layout.shows(HomePart.BLOCKED)) VISIBLE else GONE
        badge.setTextColor(pal.accentOn)
        badge.background = ChamferDrawable(pal.accent, context.dpf(5f), ChamferDrawable.TL or ChamferDrawable.BR)
        badge.visibility = if (pal.isPrivate) VISIBLE else GONE
        field.setTextColor(pal.fg)
        field.setHintTextColor(pal.muted)
        field.hint = if (pal.isPrivate) "Search privately or type a URL" else "Search or type a URL" // AUD9 (K21): Settings offers other engines; the address bar's own hint is neutral too
        field.imeOptions = EditorInfo.IME_ACTION_GO or EditorInfo.IME_FLAG_NO_EXTRACT_UI or (if (pal.isPrivate) EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING else 0)
        block.background = ChamferDrawable(pal.accent, context.dpf(15f), Looks.corners(ChamferDrawable.TL, ChamferDrawable.TL or ChamferDrawable.BL))
        block.setColorFilter(pal.accentOn)
        go.setColorFilter(pal.accent)
        go.background = ripple(pal.fg, null, 0f)
        stats.setTextColor(pal.muted)
        hint.setTextColor(pal.muted)
        cont.setTextColor(pal.accentHi)
        cont.background = ripple(pal.fg, null, context.dpf(12f))
        hint.text = if (pal.isPrivate) "Private tabs leave no history, cookies or cache on this device" else ""
        hint.visibility = if (pal.isPrivate) VISIBLE else GONE
        suggest.setPal(pal)
        pins.setPal(pal)
        backdrop.setColors(pal.accent, pal.deep, pal.accentHi)
        glow.background = NeonGlowDrawable(pal.accent, context.dpf(FIELD_CUT_DP), ChamferDrawable.TL or ChamferDrawable.BR, context.dpf(GLOW_DP.toFloat()), coreColor = pal.accentHi, coreWidthPx = context.dpf(1.8f))
        paintBox()
    }

    private fun paintBox() {
        val ctx = context
        box.background = ChamferDrawable(pal.pill, ctx.dpf(FIELD_CUT_DP), ChamferDrawable.TL or ChamferDrawable.BR,
            if (lastFieldFocus) pal.accentHi else pal.deep, ctx.dpf(if (lastFieldFocus) 2f else 1.5f), gloss = true)
    }

    /** A faint line under everything: what Shields did (the only "stat" on Home). */
    private var statsKey: String? = null
    fun bindStats(blocked: Long, metered: Boolean, fastWifi: Boolean = false) {
        val key = "$blocked/$metered/$fastWifi"                    // AUD10 F15: Home refreshes often; the line is rebuilt (a NumberFormat and a re-layout) only when what it says changed
        if (key == statsKey && stats.text.isNotEmpty()) return
        statsKey = key
        val n = java.text.NumberFormat.getIntegerInstance().format(blocked)
        stats.text = (if (blocked > 0) "$n ads & trackers blocked" else "Shields are on") + (if (metered) "  ·  metered connection" else "") + (if (fastWifi) "  ·  Fast Wi-Fi" else "")
    }

    fun bindSuggestions(typed: String, entries: List<Entry>, maxHeightPx: Int, web: List<String> = emptyList()) {
        suggest.bind(typed, entries, web)
        suggest.layoutParams = (suggest.layoutParams as LinearLayout.LayoutParams).also { it.height = minOf(suggest.contentHeightPx(), maxHeightPx) }
        suggest.visibility = VISIBLE
        showPins()
    }

    fun hideSuggestions() { suggest.visibility = GONE; showPins() }

    /** FAV1a: fills the pinned-site row ([canEdit] false on the private Home: its pins open, but none is added or changed there). */
    fun bindPins(list: List<app.kestrel.core.home.Pin>, icons: Map<String, android.graphics.Bitmap>, canEdit: Boolean) { pins.bind(list, icons, canEdit); showPins() }
    private fun showPins() { val v = if (pins.hasContent && suggest.visibility != VISIBLE && Looks.layout.shows(HomePart.PINS)) VISIBLE else GONE; if (pins.visibility != v) pins.visibility = v }

    private var placedW = -1
    private var placedH = -1

    /**
     * Sizes the column and the glow BEFORE the children are measured, in the same pass (not from onSizeChanged + requestLayout: a layout request made while a layout pass
     * is running was dropped after a rotation - the field kept its portrait width in landscape). The field sits slightly above the middle of the screen, and never
     * moves when the suggestion list appears below it.
     */
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val h = MeasureSpec.getSize(heightMeasureSpec)
        if (w != placedW || h != placedH) { placedW = w; placedH = h; placeColumn(w, h) }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    private fun placeColumn(w: Int, h: Int) {
        val ctx = context
        val contentH = ctx.dp(BRAND_DP + GAP_DP + FIELD_DP)
        val top = ((h * Looks.theme.homeAt) - contentH / 2f).toInt().coerceAtLeast(ctx.dp(24))
        val sideMax = ctx.dp(MAX_W_DP)
        val side = maxOf(ctx.dp(20), (w - sideMax) / 2)
        (column.layoutParams as LayoutParams).let { it.topMargin = top; it.leftMargin = side; it.rightMargin = side }
        val g = ctx.dp(GLOW_DP)
        (glow.layoutParams as LayoutParams).let {
            it.width = w - 2 * side + 2 * g; it.height = ctx.dp(FIELD_DP) + 2 * g
            it.leftMargin = side - g; it.topMargin = top + ctx.dp(BRAND_DP + GAP_DP) - g
        }
    }

    /**
     * The keyboard covers the bottom of the screen from [keyboardTop] (px in this view's coordinates; <= 0 = no keyboard). The page is never resized for it, so
     * the field slides up instead: to the top of the screen while the keyboard is up, so the suggestions below it have room.
     */
    fun onKeyboard(keyboardTop: Int) {
        val ctx = context
        if (keyboardTop <= 0 || keyboardTop >= height) { column.translationY = 0f; glow.translationY = 0f; return }
        val top = (column.layoutParams as LayoutParams).topMargin
        // room for the wordmark (and its PRIVATE badge) above the field while the visible area is tall enough; on a short window only the field matters
        val keepBrand = keyboardTop > ctx.dp(400)
        val anchor = if (keepBrand) top else top + ctx.dp(BRAND_DP + GAP_DP)
        column.translationY = -(anchor - ctx.dp(16)).coerceAtLeast(0).toFloat()
        glow.translationY = column.translationY
    }

    /** Pixels between the field and the keyboard (or the bottom edge): the room the suggestion list may use. */
    fun suggestionRoom(keyboardTop: Int): Int {
        val ctx = context
        val bottom = if (keyboardTop in 1 until height) keyboardTop else height
        val fieldBottomShifted = (column.layoutParams as LayoutParams).topMargin + ctx.dp(BRAND_DP + GAP_DP + FIELD_DP) + column.translationY.toInt()
        return (bottom - fieldBottomShifted - ctx.dp(24)).coerceAtLeast(ctx.dp(56))
    }

    companion object {
        /** The brand mark's box: the symbol's 108 dp canvas is half empty (its safe zone), so 44 dp shows the artwork at about 28 dp. */
        const val BRAND_DP = 44
        const val FIELD_DP = 72
        const val GAP_DP = 26
        const val PINS_GAP_DP = 22
        const val MAX_W_DP = 560
        const val GLOW_DP = 10
        const val FIELD_CUT_DP = 18f
    }
}
