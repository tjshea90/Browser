package app.kestrel.browser.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.text.TextPaint
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import app.kestrel.browser.R
import app.kestrel.core.home.Pin
import app.kestrel.core.home.Pins

/**
 * FAV1a (owner 2026-12-17): the pinned sites under the Home search field, drawn like Brave's new-tab favorites: a row of round tiles with the
 * site's icon (or a coloured letter) and a short name under each. One tap opens the site; a long press offers Edit / Move / Remove; the last tile
 * is "+" while fewer than 5 are pinned. Each tile is ONE plain View that draws itself (a circle, a picture or a letter, one line of text): no
 * nested layouts, no animation, nothing redrawn unless the pins change, so Home opens and types exactly as fast as before.
 */
class PinsRow(ctx: Context, private var pal: Pal) : LinearLayout(ctx) {
    interface Host {
        fun onPinOpen(pin: Pin)
        fun onPinAdd()
        fun onPinMenu(index: Int, anchor: View)
    }

    var host: Host? = null
    private var pins: List<Pin> = emptyList()
    private var icons: Map<String, Bitmap> = emptyMap()
    private var canEdit = true
    private var built = false

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_HORIZONTAL
    }

    /** True when the row has something to show (pins, or the "+" tile). */
    val hasContent: Boolean get() = pins.isNotEmpty() || canEdit

    /** Rebuilds the tiles only when something they show changed (Home is shown often; the same pins cost nothing). */
    fun bind(pins: List<Pin>, icons: Map<String, Bitmap>, canEdit: Boolean) {
        if (built && pins == this.pins && canEdit == this.canEdit && sameIcons(icons)) return
        this.pins = pins; this.icons = icons; this.canEdit = canEdit; built = true
        removeAllViews()
        pins.forEachIndexed { i, p ->
            addView(PinTile(context, pal, p.label, p.letter, LETTER_COLORS[p.colorSlot % LETTER_COLORS.size], icons[Pins.iconKey(p.url)], add = false).apply {
                setOnClickListener { host?.onPinOpen(p) }
                if (canEdit) setOnLongClickListener { v -> host?.onPinMenu(i, v); true }
            })
        }
        if (canEdit && pins.size < Pins.MAX) {
            addView(PinTile(context, pal, "Add", "+", 0, null, add = true).apply { setOnClickListener { host?.onPinAdd() } })
        }
    }

    /** Tiles share the width: 76 dp each at most, narrower on a narrow window so six tiles (5 pins and "+") never run off the edge. */
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val n = childCount
        if (n > 0 && MeasureSpec.getMode(widthMeasureSpec) != MeasureSpec.UNSPECIFIED) {
            val each = minOf((TILE_W_DP * resources.displayMetrics.density + 0.5f).toInt(), MeasureSpec.getSize(widthMeasureSpec) / n)
            for (i in 0 until n) { val lp = getChildAt(i).layoutParams; if (lp.width != each) lp.width = each }
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    private fun sameIcons(other: Map<String, Bitmap>): Boolean {
        if (other.size != icons.size) return false
        for ((k, v) in other) if (icons[k] !== v) return false
        return true
    }

    fun setPal(p: Pal) {
        if (p === pal) return
        pal = p
        built = false
        bind(pins, icons, canEdit)
    }

    companion object {
        /** Letter tiles: deep, saturated colours a white letter reads well on, a different one per site (core Pin.colorSlot). */
        val LETTER_COLORS = intArrayOf(
            0xFF1E6FD9.toInt(), 0xFF00897B.toInt(), 0xFF8E24AA.toInt(), 0xFFD84315.toInt(),
            0xFF2E7D32.toInt(), 0xFF3949AB.toInt(), 0xFFC2185B.toInt(), 0xFF00838F.toInt(),
        )
        const val TILE_W_DP = 76
        const val CIRCLE_DP = 52
        const val ICON_DP = 30
    }
}

/** One tile: a 52 dp circle with the icon (on a light disc, so dark icons read on the black Home), or the letter on its colour, and the name under it. */
@SuppressLint("ViewConstructor")
private class PinTile(ctx: Context, private val pal: Pal, private val name: String, private val letter: String, private val letterColor: Int,
                      private val icon: Bitmap?, private val add: Boolean) : View(ctx) {
    private val d = ctx.resources.displayMetrics.density
    private val circle = PinsRow.CIRCLE_DP * d
    private val top = 4 * d
    private val gap = 7 * d
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.5f * d }
    private val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val letterPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER; isFakeBoldText = true
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 20f, ctx.resources.displayMetrics)
    }
    private val namePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 12f, ctx.resources.displayMetrics)
    }
    private val plus = if (add) ctx.getDrawable(R.drawable.ic_plus)?.mutate() else null
    private val src = Rect()
    private val dst = RectF()
    private var shownName: CharSequence = name

    init {
        isClickable = true
        isFocusable = true
        contentDescription = if (add) "Pin a site to Home" else name
        background = ripple(pal.fg, null, 14 * d)
        namePaint.color = pal.fg
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = if (MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.EXACTLY) MeasureSpec.getSize(widthMeasureSpec) else (PinsRow.TILE_W_DP * d + 0.5f).toInt()
        val fm = namePaint.fontMetrics
        val h = (top + circle + gap + (fm.descent - fm.ascent) + 6 * d + 0.5f).toInt()
        setMeasuredDimension(w, h)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        shownName = TextUtils.ellipsize(name, namePaint, w - 8 * d, TextUtils.TruncateAt.END)
    }

    override fun onDraw(canvas: Canvas) {
        val cx = width / 2f
        val cy = top + circle / 2f
        val r = circle / 2f
        when {
            add -> {
                fill.color = pal.pill; canvas.drawCircle(cx, cy, r, fill)
                ring.color = pal.deep; canvas.drawCircle(cx, cy, r - ring.strokeWidth / 2f, ring)
                plus?.let { p ->
                    val s = (24 * d).toInt()
                    p.setBounds((cx - s / 2f).toInt(), (cy - s / 2f).toInt(), (cx + s / 2f).toInt(), (cy + s / 2f).toInt())
                    p.setTint(pal.accent); p.draw(canvas)
                }
            }
            icon != null -> {
                fill.color = if (pal.light) pal.pill else 0xFFF1F4F7.toInt(); canvas.drawCircle(cx, cy, r, fill)
                val s = PinsRow.ICON_DP * d
                val bw = icon.width.toFloat(); val bh = icon.height.toFloat()
                val k = s / maxOf(bw, bh)
                val iw = bw * k; val ih = bh * k
                src.set(0, 0, icon.width, icon.height)
                dst.set(cx - iw / 2f, cy - ih / 2f, cx + iw / 2f, cy + ih / 2f)
                canvas.drawBitmap(icon, src, dst, bmpPaint)
            }
            else -> {
                fill.color = letterColor; canvas.drawCircle(cx, cy, r, fill)
                letterPaint.color = 0xFFFFFFFF.toInt()
                val fm = letterPaint.fontMetrics
                canvas.drawText(letter, cx, cy - (fm.ascent + fm.descent) / 2f, letterPaint)
            }
        }
        val nfm = namePaint.fontMetrics
        canvas.drawText(shownName, 0, shownName.length, cx, top + circle + gap - nfm.ascent, namePaint)
    }
}
