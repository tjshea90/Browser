package app.kestrel.browser.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Shader
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.graphics.drawable.StateListDrawable
import app.kestrel.core.look.Edge
import app.kestrel.core.look.Shape

/**
 * The CERE shape language (docs/DESIGN.md): a rectangle with 45-degree cut corners instead of rounded ones - the cut sits on the top-left and bottom-right
 * by default, like a feather tip. One shape for the address field, the Home field, buttons, tab cards and sheets; nothing else in the app is a pill.
 */
class ChamferDrawable(
    private val fill: Int,
    private val cutPx: Float,
    private val corners: Int = TL or BR,
    private val strokeColor: Int = 0,
    private val strokePx: Float = 0f,
    private val gloss: Boolean = false,
    /** THM1: how much lower than its view the shape is drawn, above and below (the address field of a small bar: the touch area keeps its 44 dp). */
    private val insetY: Float = 0f,
) : Drawable() {
    companion object {
        const val TL = 1; const val TR = 2; const val BR = 4; const val BL = 8
        const val ALL = 15

        /** The outline of [r] with the given corners cut by [cut]; shared with views that draw the shape themselves. */
        fun path(r: RectF, cut: Float, corners: Int, out: Path) {
            if (Looks.theme.shape != Shape.CUT) { round(r, Looks.theme.shape, cut, corners, out); return }        // THM1: the other looks have their own corners
            cut(r, cut, corners, out)
        }

        /** The first look's cut corners, whatever look is in force. */
        fun cut(r: RectF, cut: Float, corners: Int, out: Path) {
            val c = minOf(cut, (r.right - r.left) / 2f, (r.bottom - r.top) / 2f)
            out.reset()
            if (corners and TL != 0) { out.moveTo(r.left, r.top + c); out.lineTo(r.left + c, r.top) } else out.moveTo(r.left, r.top)
            if (corners and TR != 0) { out.lineTo(r.right - c, r.top); out.lineTo(r.right, r.top + c) } else out.lineTo(r.right, r.top)
            if (corners and BR != 0) { out.lineTo(r.right, r.bottom - c); out.lineTo(r.right - c, r.bottom) } else out.lineTo(r.right, r.bottom)
            if (corners and BL != 0) { out.lineTo(r.left + c, r.bottom); out.lineTo(r.left, r.bottom - c) } else out.lineTo(r.left, r.bottom)
            out.close()
        }

        private val radii = FloatArray(8) // UI thread only, like every path here

        /** THM1: the same outline with the round corners of [shape]. The usual pair (top left, bottom right) stands for all four corners; any other set means just those. */
        fun round(r: RectF, shape: Shape, cut: Float, corners: Int, out: Path) {
            val on = if (corners == (TL or BR)) ALL else corners
            val most = minOf(r.right - r.left, r.bottom - r.top) / 2f
            val big = minOf(shape.radius(cut), most)
            val small = if (shape == Shape.LEAF) minOf(cut * 0.4f, most) else big
            fun set(i: Int, v: Float) { radii[i] = v; radii[i + 1] = v }
            set(0, if (on and TL != 0) big else 0f); set(2, if (on and TR != 0) small else 0f); set(4, if (on and BR != 0) big else 0f); set(6, if (on and BL != 0) small else 0f)
            out.reset()
            out.addRoundRect(r, radii, Path.Direction.CW)
        }
    }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val box = RectF()

    private var shine: LinearGradient? = null

    override fun onBoundsChange(b: Rect) {
        val h = strokePx / 2f
        box.set(b.left + h, b.top + h + insetY, b.right - h, b.bottom - h - insetY)
        path(box, cutPx, corners, path)
        // the gloss: a faint white sheen over the top half (glass look), built once per size
        shine = if (gloss && Looks.theme.glow) LinearGradient(0f, box.top, 0f, box.top + box.height() * 0.62f, 0x26FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP) else null
    }

    override fun draw(c: Canvas) {
        if (Color.alpha(fill) != 0) { paint.style = Paint.Style.FILL; paint.color = fill; c.drawPath(path, paint) }
        shine?.let { sh ->
            c.save(); c.clipPath(path)
            paint.style = Paint.Style.FILL; paint.shader = sh
            c.drawRect(box, paint)
            paint.shader = null
            c.restore()
        }
        if (strokePx > 0f && Color.alpha(strokeColor) != 0) {
            paint.style = Paint.Style.STROKE; paint.strokeWidth = strokePx; paint.strokeJoin = Paint.Join.MITER; paint.color = strokeColor
            c.drawPath(path, paint)
        }
    }

    override fun setAlpha(alpha: Int) { paint.alpha = alpha }
    override fun setColorFilter(cf: ColorFilter?) { paint.colorFilter = cf }
    @Suppress("OVERRIDE_DEPRECATION")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

/** [base] moved toward white (dark colours) or black (light colours): the instant pressed state of a filled surface. */
fun pressedShade(base: Int): Int {
    val lum = (0.299 * Color.red(base) + 0.587 * Color.green(base) + 0.114 * Color.blue(base)) / 255.0
    val to = if (lum > 0.5) 0 else 255
    val t = if (lum > 0.5) 0.14f else 0.16f
    fun mix(a: Int) = (a + (to - a) * t).toInt().coerceIn(0, 255)
    return Color.argb(Color.alpha(base), mix(Color.red(base)), mix(Color.green(base)), mix(Color.blue(base)))
}

/** A chamfered surface with an instant pressed state (no animation: the state list swaps drawables at once). */
fun chamferSurface(
    ctx: Context, fill: Int, cutDp: Float = 8f, corners: Int = ChamferDrawable.TL or ChamferDrawable.BR,
    strokeColor: Int = 0, strokeDp: Float = 0f, pressable: Boolean = true, gloss: Boolean = false,
): Drawable {
    val cut = ctx.dpf(cutDp); val sw = ctx.dpf(strokeDp)
    val normal = ChamferDrawable(fill, cut, corners, strokeColor, sw, gloss)
    if (!pressable) return normal
    return StateListDrawable().apply {
        addState(intArrayOf(android.R.attr.state_pressed), ChamferDrawable(pressedShade(fill), cut, corners, strokeColor, sw, gloss))
        addState(intArrayOf(), normal)
        setEnterFadeDuration(0)
        setExitFadeDuration(0)
    }
}

/**
 * Glossy black glass for big surfaces (the dock): a vertical gradient a little lighter at the top, a soft haze of the accent under the top edge and a thin bright
 * edge line. Drawn once from shaders - static, no per-frame cost.
 */
class GlossDrawable(private val top: Int, private val bottom: Int, private val edge: Int, private val hazePx: Float, private val linePx: Float, /** THM1: which edge of the window the bar is on (the bright line faces the page). */ private val at: Edge = Edge.BOTTOM) : Drawable() {
    private val paint = Paint()
    private var body: LinearGradient? = null
    private var haze: LinearGradient? = null

    override fun onBoundsChange(b: Rect) {
        if (at != Edge.BOTTOM) { // the same glass, turned: built as if it lay at 0,0 with its bright line on top
            val h = (if (at == Edge.TOP) b.height() else b.width()).toFloat()
            body = LinearGradient(0f, 0f, 0f, h, top, bottom, Shader.TileMode.CLAMP)
            haze = LinearGradient(0f, 0f, 0f, hazePx, (edge and 0x00FFFFFF) or 0x2A000000, edge and 0x00FFFFFF, Shader.TileMode.CLAMP)
            return
        }
        body = LinearGradient(0f, b.top.toFloat(), 0f, b.bottom.toFloat(), top, bottom, Shader.TileMode.CLAMP)
        haze = LinearGradient(0f, b.top.toFloat(), 0f, b.top + hazePx, (edge and 0x00FFFFFF) or 0x2A000000, edge and 0x00FFFFFF, Shader.TileMode.CLAMP)
    }

    override fun draw(c: Canvas) {
        val b = bounds
        if (at != Edge.BOTTOM) {
            val w = b.width().toFloat(); val h = b.height().toFloat()
            c.save(); c.translate(b.left.toFloat(), b.top.toFloat())
            when (at) { Edge.TOP -> { c.translate(0f, h); c.scale(1f, -1f) }; Edge.LEFT -> { c.translate(w, 0f); c.rotate(90f) }; else -> { c.translate(0f, h); c.rotate(-90f) } }
            val across = if (at == Edge.TOP) w else h; val deep = if (at == Edge.TOP) h else w
            paint.shader = body; c.drawRect(0f, 0f, across, deep, paint)
            paint.shader = haze; c.drawRect(0f, 0f, across, hazePx, paint)
            paint.shader = null; paint.color = (edge and 0x00FFFFFF) or 0x66000000
            c.drawRect(0f, 0f, across, linePx, paint)
            c.restore()
            return
        }
        paint.shader = body; c.drawRect(b, paint)
        paint.shader = haze; c.drawRect(b.left.toFloat(), b.top.toFloat(), b.right.toFloat(), b.top + hazePx, paint)
        paint.shader = null; paint.color = (edge and 0x00FFFFFF) or 0x66000000
        c.drawRect(b.left.toFloat(), b.top.toFloat(), b.right.toFloat(), b.top + linePx, paint)
    }

    override fun setAlpha(alpha: Int) { paint.alpha = alpha }
    override fun setColorFilter(cf: ColorFilter?) { paint.colorFilter = cf }
    @Suppress("OVERRIDE_DEPRECATION")
    override fun getOpacity(): Int = PixelFormat.OPAQUE
}
