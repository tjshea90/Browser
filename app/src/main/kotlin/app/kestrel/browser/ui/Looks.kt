package app.kestrel.browser.ui

import android.app.Activity
import android.content.Context
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import app.kestrel.browser.R
import app.kestrel.browser.data.Prefs
import app.kestrel.core.look.Edge
import app.kestrel.core.look.Layout
import app.kestrel.core.look.Shape
import app.kestrel.core.look.Theme
import app.kestrel.core.look.Themes

/**
 * THM1 (owner 2026-12-29: "Simply add new themes and customization settings ... themes should only change style, and not any functionality or speed of the browser"): the look in force and where its bars are. UI thread only.
 * Reading it is a field read; nothing here runs by itself, listens to anything or draws. With the first look ([first]) every screen takes the very same path, colours and numbers as before this class existed.
 * The WebView build never loads a choice: it always has the first look.
 */
object Looks {
    var theme: Theme = Themes.DEFAULT
        private set
    var layout: Layout = Themes.DEFAULT.layout
        private set

    /** The look since the first version. */
    val first: Boolean get() = theme === Themes.KESTREL

    /** The first look with nothing moved: the bars are left exactly as they were always built. */
    val untouched: Boolean get() = first && layout == Themes.KESTREL.layout

    /** Read what was chosen, once at the start of the window. Whatever is wrong with the saved text, the browser opens: with the look's own layout, or the first look. */
    fun load(prefs: Prefs) {
        try { theme = Themes.of(prefs.lookTheme); layout = prefs.lookLayout(theme) } catch (e: Throwable) { theme = Themes.DEFAULT; layout = theme.layout }
    }

    fun pick(prefs: Prefs, t: Theme) { prefs.lookTheme = t.id; theme = t; layout = prefs.lookLayout(t) }
    fun change(prefs: Prefs, l: Layout) { layout = l.fixed(); prefs.setLookLayout(theme, layout) }

    /** The glow setting as this look allows it: only the first look has one, the others never start a pulse. */
    fun neon(prefs: Prefs): Int = if (theme.glow) prefs.neon else Neon.OFF

    /** Android's own parts (switches, dialogs, the text cursor) in this look. Private tabs over a light look keep the dark one: their palette is dark. */
    fun style(priv: Boolean): Int = when (theme.id) {
        "daylight" -> if (priv) R.style.Theme_Kestrel else R.style.Theme_Kestrel_Daylight
        "graphite" -> R.style.Theme_Kestrel_Graphite
        "ember" -> R.style.Theme_Kestrel_Ember
        "tide" -> R.style.Theme_Kestrel_Tide
        else -> R.style.Theme_Kestrel
    }

    /** Corners for a shape that sits at an end or at the top of something: [cut] for the first look's cut corners, [round] (all corners that touch the outside) for the rounded ones. */
    fun corners(cut: Int, round: Int): Int = if (theme.shape == Shape.CUT) cut else round

    /** The ground of a bar on [edge]: the dock's glass in the first look, one flat colour with a hairline toward the page in the others. */
    fun barGround(ctx: Context, pal: Pal, edge: Edge): Drawable =
        if (theme.glow) GlossDrawable(pal.glossTop, pal.glossBottom, pal.accent, ctx.dpf(26f), ctx.dpf(1f), edge)
        else FlatBar(pal.chromeBg, pal.divider, maxOf(1f, ctx.dpf(1f)), edge)

    // ---- tests (the picture bench): a look without preferences, and the bars around a page as the browser places them
    @JvmStatic internal var testBars: Bars? = null
    fun forTest(id: String, a: Activity?) { set(Themes.of(id)); if (a != null && !first) a.setTheme(style(false)); if (!theme.glow) Neon.mode = Neon.OFF }
    internal fun set(t: Theme, l: Layout = t.layout) { theme = t; layout = l.fixed() }
    fun barsForTest(root: FrameLayout, column: LinearLayout, content: View, progress: NeonBar, dock: BottomDock) { testBars = Bars(root, column, content, progress, dock).also { it.place() } }
}

/** A bar's flat ground with a hairline on the side of the page. Two rectangles, no shader. */
internal class FlatBar(private val fill: Int, private val line: Int, private val linePx: Float, private val edge: Edge) : Drawable() {
    private val paint = Paint()
    override fun draw(c: Canvas) {
        val b = bounds; val l = b.left.toFloat(); val t = b.top.toFloat(); val r = b.right.toFloat(); val bt = b.bottom.toFloat()
        paint.color = fill; c.drawRect(b, paint)
        paint.color = line
        when (edge) {
            Edge.BOTTOM -> c.drawRect(l, t, r, t + linePx, paint)
            Edge.TOP -> c.drawRect(l, bt - linePx, r, bt, paint)
            Edge.LEFT -> c.drawRect(r - linePx, t, r, bt, paint)
            Edge.RIGHT -> c.drawRect(l, t, l + linePx, bt, paint)
        }
    }
    override fun setAlpha(alpha: Int) { paint.alpha = alpha }
    override fun setColorFilter(cf: ColorFilter?) { paint.colorFilter = cf }
    @Suppress("OVERRIDE_DEPRECATION")
    override fun getOpacity(): Int = PixelFormat.OPAQUE
}
