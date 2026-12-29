package app.kestrel.browser.ui

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.StateListDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import app.kestrel.browser.R

/** Colors for the REAPER identity (glossy black + neon blue). The private skin is violet end to end (chrome, accent, progress) so it can never be mistaken for a normal tab. */
class Pal(ctx: Context, val isPrivate: Boolean = false) {
    /** THM1: the colours of the look in force; null in the first look and in private tabs (violet in every look), which keep the values below. */
    private val t: app.kestrel.core.look.Colours? = if (isPrivate || Looks.first) null else Looks.theme.colours
    /** Dark text on a light ground. */
    val light: Boolean = t != null && Looks.theme.light
    val windowBg = t?.windowBg ?: ctx.getColor(R.color.window_bg)
    val chromeBg = t?.chromeBg ?: if (isPrivate) 0xFF0B0716.toInt() else ctx.getColor(R.color.chrome_bg)
    /** Glossy surfaces: a little lighter at the top, fading to near black (drawn once as a gradient, no per-frame cost). */
    val glossTop = if (isPrivate) 0xFF170F2A.toInt() else 0xFF0B1B25.toInt()
    val glossBottom = if (isPrivate) 0xFF05030B.toInt() else 0xFF010305.toInt()
    val fg = t?.fg ?: if (isPrivate) 0xFFF2ECFF.toInt() else ctx.getColor(R.color.chrome_fg)
    val muted = t?.muted ?: if (isPrivate) 0xFFA797C8.toInt() else ctx.getColor(R.color.chrome_fg_muted)
    val pill = t?.pill ?: if (isPrivate) 0xFF1A1230.toInt() else ctx.getColor(R.color.pill_bg)
    val divider = t?.divider ?: if (isPrivate) 0xFF33264F.toInt() else ctx.getColor(R.color.divider)
    val accent = t?.accent ?: if (isPrivate) 0xFFB07CFF.toInt() else ctx.getColor(R.color.accent)
    /** The ice-white-cyan of the brightest glow: glow cores, the active icon. */
    val accentHi = t?.accentHi ?: if (isPrivate) 0xFFD9C2FF.toInt() else 0xFF36E6F2.toInt()
    /** Mid blue for hairlines and large quiet fills. */
    val deep = t?.deep ?: if (isPrivate) 0xFF5B35B8.toInt() else 0xFF0284B0.toInt()
    val accentOn = t?.accentOn ?: if (isPrivate) 0xFF120A22.toInt() else ctx.getColor(R.color.accent_on)
    val danger = t?.danger ?: ctx.getColor(R.color.danger)
    /** Text on a [danger] button. */
    val dangerOn = t?.dangerOn ?: 0xFFFFFFFF.toInt()
    val warn = t?.warn ?: ctx.getColor(R.color.warn)
    val ok = t?.ok ?: ctx.getColor(R.color.ok)
    val card = t?.card ?: if (isPrivate) 0xFF120B22.toInt() else ctx.getColor(R.color.card_bg)
    val scrim = t?.scrim ?: ctx.getColor(R.color.scrim)
    // THM1: grounds that were written into the screens themselves (the tab grid, a picture's place holder, the one-hand panel and its keys); the first look and private tabs keep those very numbers
    val gridBg = t?.windowBg ?: 0xFF000000.toInt()
    val thumbBg = t?.pill ?: 0xFF0A0B0D.toInt()
    val panel = t?.panel ?: 0xF2000000.toInt()
    val panelBubble = t?.panel ?: 0xF0000000.toInt()
    val key = t?.key ?: 0xFF0A1218.toInt()
    val keyBar = t?.key ?: 0xFF0C161D.toInt()
    val keyLetter = t?.key ?: 0xFF0E171E.toInt()
    val keySpecial = t?.keySpecial ?: 0xFF16232C.toInt()
    val keyPicked = t?.keyPicked ?: 0xFF16303A.toInt()
    val badgeInk = t?.accentOn ?: 0xFF000000.toInt()
}

fun Context.dp(v: Int): Int = (v * resources.displayMetrics.density + 0.5f).toInt()
fun Context.dpf(v: Float): Float = v * resources.displayMetrics.density

fun roundedBg(color: Int, radiusPx: Float, strokeColor: Int = 0, strokePx: Int = 0): GradientDrawable =
    GradientDrawable().apply {
        setColor(color)
        cornerRadius = radiusPx
        if (strokePx > 0) setStroke(strokePx, strokeColor)
    }

/** Touch feedback WITHOUT animation (the owner wants everything instant): the pressed state shows a flat overlay at once and is gone at once. */
fun ripple(color: Int, content: Drawable?, radiusPx: Float = 0f): Drawable {
    val tint = (color and 0x00FFFFFF) or 0x33000000
    fun overlay(): Drawable = if (radiusPx > 0f) roundedBg(tint, radiusPx) else ColorDrawable(tint)
    val states = StateListDrawable().apply {
        addState(intArrayOf(android.R.attr.state_pressed), overlay())
        addState(intArrayOf(), ColorDrawable(0))
        setEnterFadeDuration(0)
        setExitFadeDuration(0)
    }
    return if (content == null) states else LayerDrawable(arrayOf(content, states))
}

fun label(ctx: Context, text: CharSequence, sizeSp: Float, color: Int, bold: Boolean = false): TextView =
    TextView(ctx).apply {
        this.text = text
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
        setTextColor(color)
        if (bold) setTypeface(typeface, Typeface.BOLD)
        includeFontPadding = false
    }

/** Toolbar-style icon button with accessible label and ripple. */
fun iconButton(ctx: Context, icon: Int, description: String, tint: Int, sizeDp: Int = 44, onClick: () -> Unit): ImageButton =
    ImageButton(ctx).apply {
        setImageResource(icon)
        setColorFilter(tint)
        contentDescription = description
        scaleType = ImageView.ScaleType.CENTER
        background = ripple(tint, null, 0f)
        layoutParams = LinearLayout.LayoutParams(ctx.dp(sizeDp), ctx.dp(sizeDp))
        val pad = ctx.dp((sizeDp - 24) / 2)
        setPadding(pad, pad, pad, pad)
        setOnClickListener { onClick() }
    }

/** A filled chamfered button (the primary action of a screen or dialog). 48dp tall, instant pressed state. */
fun pillButton(ctx: Context, text: String, bg: Int, fg: Int, onClick: () -> Unit): TextView =
    label(ctx, text, 16f, fg, bold = true).apply {
        gravity = Gravity.CENTER
        minHeight = ctx.dp(48)
        minimumWidth = ctx.dp(96)
        setPadding(ctx.dp(22), ctx.dp(10), ctx.dp(22), ctx.dp(10))
        background = chamferSurface(ctx, bg, 9f, gloss = true)
        isClickable = true
        isFocusable = true
        setOnClickListener { onClick() }
    }

/** A quiet chamfered button with an outline (secondary action). */
fun outlineButton(ctx: Context, text: String, fill: Int, stroke: Int, fg: Int, onClick: () -> Unit): TextView =
    label(ctx, text, 16f, fg, bold = true).apply {
        gravity = Gravity.CENTER
        minHeight = ctx.dp(48)
        minimumWidth = ctx.dp(96)
        setPadding(ctx.dp(22), ctx.dp(10), ctx.dp(22), ctx.dp(10))
        background = chamferSurface(ctx, fill, 9f, strokeColor = stroke, strokeDp = 1.5f)
        isClickable = true
        isFocusable = true
        setOnClickListener { onClick() }
    }

fun textButton(ctx: Context, text: String, fg: Int, onClick: () -> Unit): TextView =
    label(ctx, text, 16f, fg, bold = true).apply {
        gravity = Gravity.CENTER
        minHeight = ctx.dp(48)
        setPadding(ctx.dp(16), ctx.dp(10), ctx.dp(16), ctx.dp(10))
        background = ripple(fg, null, 0f)
        isClickable = true
        isFocusable = true
        setOnClickListener { onClick() }
    }

/** Thin load-progress bar (2dp) drawn in the accent color. */
class ProgressLine(ctx: Context, color: Int) : View(ctx) {
    private val paint = Paint().apply { this.color = color }
    fun setColor(c: Int) { if (paint.color != c) { paint.color = c; invalidate() } }
    var progress = 0
        set(v) { if (field != v) { field = v; visibility = if (v in 1..99) VISIBLE else INVISIBLE; invalidate() } }

    override fun onDraw(c: Canvas) {
        c.drawRect(0f, 0f, width * progress / 100f, height.toFloat(), paint)
    }
}

/** The "N tabs" button: a chamfered square outline with the count inside (no bitmap assets, themed by color). A private-mode dot sits on its corner. */
class TabsButton(ctx: Context, color: Int) : View(ctx) {
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = ctx.dpf(2f); strokeJoin = Paint.Join.MITER; this.color = color
    }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER; textSize = ctx.dpf(13f); typeface = Typeface.DEFAULT_BOLD; this.color = color
    }
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG)
    private val box = RectF()
    private val outline = android.graphics.Path()
    var count = 1
        set(v) { if (field != v) { field = v; contentDescription = "Tabs, $v open"; invalidate() } }
    /** THM1: how far the drawing sits above the middle (a bar with names under its buttons). */
    var shiftPx = 0f
        set(v) { if (field != v) { field = v; invalidate() } }
    /** True in the private skin: a filled dot marks the button (the number then counts private tabs). */
    var privateDot = false
        set(v) { if (field != v) { field = v; invalidate() } }

    init {
        background = ripple(color, null, 0f)
        isClickable = true
        isFocusable = true
        contentDescription = "Tabs, 1 open"
    }

    fun setPalette(fg: Int, accent: Int) {
        stroke.color = fg; text.color = fg; dot.color = accent
        background = ripple(fg, null, 0f)
        invalidate()
    }

    override fun onDraw(c: Canvas) {
        val s = context.dpf(24f)
        val l = (width - s) / 2f
        val t = (height - s) / 2f + shiftPx
        box.set(l, t, l + s, t + s)
        ChamferDrawable.path(box, context.dpf(6f), ChamferDrawable.TL or ChamferDrawable.BR, outline)
        c.drawPath(outline, stroke)
        val label = if (count > 99) ":D" else count.toString()
        c.drawText(label, width / 2f, height / 2f + shiftPx - (text.descent() + text.ascent()) / 2f, text)
        if (privateDot) c.drawCircle(box.right, box.top, context.dpf(5f), dot)
    }
}

/** Shield icon + blocked-count for the current page; tapping opens the Shields panel. */
class ShieldChip(ctx: Context, private var pal: Pal, onClick: () -> Unit) : LinearLayout(ctx) {
    private val icon = ImageView(ctx).apply {
        setImageResource(R.drawable.ic_shield)
        layoutParams = LayoutParams(ctx.dp(22), ctx.dp(22))
    }
    private val count = label(ctx, "", 12f, pal.fg, bold = true).apply { setPadding(ctx.dp(3), 0, 0, 0) }

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER
        minimumWidth = ctx.dp(44)
        minimumHeight = ctx.dp(44)
        setPadding(ctx.dp(8), 0, ctx.dp(8), 0)
        addView(icon); addView(count)
        background = ripple(pal.fg, null, 0f)
        isClickable = true
        isFocusable = true
        setOnClickListener { onClick() }
    }

    /** THM1: the shield alone, without the number (a narrow bar with everything in one row). */
    fun setCompact(on: Boolean) {
        count.visibility = if (on) GONE else VISIBLE
        minimumWidth = context.dp(if (on) 36 else 44)
        setPadding(context.dp(if (on) 6 else 8), 0, context.dp(if (on) 6 else 8), 0)
    }

    private var lastUp = true
    private var lastBlocked = 0

    /** Skin change (regular <-> private): repaint with the new palette. */
    fun setPal(p: Pal) {
        pal = p
        background = ripple(p.fg, null, 0f)
        bind(lastUp, lastBlocked)
    }

    fun bind(shieldsUp: Boolean, blocked: Int) {
        lastUp = shieldsUp; lastBlocked = blocked
        icon.setColorFilter(if (shieldsUp) pal.accent else pal.muted)
        count.text = if (blocked > 0) (if (blocked > 999) "999+" else blocked.toString()) else ""
        count.setTextColor(if (shieldsUp) pal.fg else pal.muted)
        contentDescription = if (shieldsUp) "Shields on, $blocked blocked on this page" else "Shields off for this site"
    }
}
