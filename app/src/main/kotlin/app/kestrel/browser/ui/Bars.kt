package app.kestrel.browser.ui

import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import app.kestrel.core.look.BarMath
import app.kestrel.core.look.Edge
import app.kestrel.core.look.Layout

/**
 * THM1: puts the bars around the page: the dock (address, and the buttons when they share its edge), the load line next to it, and the button strip when the buttons have an edge of their own. The page view itself is
 * NEVER taken out of the window or given another parent (that is the race family behind "the screen stops updating"): only the bars move around it, and a side strip is a margin of the column.
 * With the first look and nothing moved, [place] changes nothing: the window is what buildUi made of it.
 */
class Bars(private val root: FrameLayout, private val column: LinearLayout, private val page: View, private val line: NeonBar, private val dock: BottomDock) {
    private var placed: Layout = Layout()       // what buildUi builds: address and buttons at the bottom
    private var fullscreen = false
    /** Views that lie over the page (find bar, download window): they keep clear of bars at the top and at the sides. */
    private val over = ArrayList<View>()

    init { dock.onStacked = { root.post { clearOverlays() } } }

    /** The side strip's width when there is one, for whatever lies over the page. */
    var leftPx = 0; private set
    var rightPx = 0; private set

    fun keepClear(v: View) { over.add(v); clearOverlays() }
    fun forget(v: View) { over.remove(v) }

    fun place(l: Layout = Looks.layout) {
        val strip = dock.strip
        if (l == placed && (l.address == l.buttons || strip?.parent != null)) { finish(l); return }
        // the address and the load line, on their side of the page
        if (l.address != placed.address) {
            column.removeView(dock); column.removeView(line)
            val lineLp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, root.context.dp(2)); val dockLp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            val at = column.indexOfChild(page)
            if (l.address == Edge.TOP) { column.addView(dock, at, dockLp); column.addView(line, at + 1, lineLp) }
            else { column.addView(line, at + 1, lineLp); column.addView(dock, at + 2, dockLp) }
            dock.translationY = 0f
        }
        line.setPageBelow(l.address == Edge.TOP)
        // the buttons on their own edge
        (strip?.parent as? ViewGroup)?.removeView(strip)
        if (strip != null && l.address != l.buttons) {
            val thick = root.context.dp(BarMath.buttonBarDp(l, 0) + if (l.buttons == Edge.LEFT || l.buttons == Edge.RIGHT) SIDE_EXTRA_DP else 0)
            when (l.buttons) {
                Edge.TOP -> column.addView(strip, 0, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, thick))
                Edge.BOTTOM -> column.addView(strip, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, thick))
                else -> root.addView(strip, root.indexOfChild(column) + 1, FrameLayout.LayoutParams(thick, FrameLayout.LayoutParams.MATCH_PARENT, if (l.buttons == Edge.LEFT) Gravity.LEFT else Gravity.RIGHT))
            }
        }
        strip?.visibility = if (fullscreen) View.GONE else View.VISIBLE
        placed = l
        finish(l)
    }

    private fun finish(l: Layout) {
        val side = if (dock.strip?.parent === root) (dock.strip!!.layoutParams as FrameLayout.LayoutParams).width else 0
        leftPx = if (l.buttons == Edge.LEFT) side else 0
        rightPx = if (l.buttons == Edge.RIGHT) side else 0
        margins()
        clearOverlays()
    }

    /** A page that is full screen has the whole window. The dock and the line are hidden by the activity, as always; the strip and its room here. */
    fun fullscreen(on: Boolean) {
        fullscreen = on
        dock.strip?.let { if (it.parent != null) it.visibility = if (on) View.GONE else View.VISIBLE }
        margins()
    }

    private fun margins() {
        val lp = column.layoutParams as FrameLayout.LayoutParams
        val l = if (fullscreen) 0 else leftPx; val r = if (fullscreen) 0 else rightPx
        if (lp.leftMargin != l || lp.rightMargin != r) { lp.leftMargin = l; lp.rightMargin = r; column.layoutParams = lp }
    }

    /** The height of the bars above the page while a page is in front (on Home the address row is hidden: what lies over the page then sits a little lower than it must). */
    val topPx: Int get() {
        val ctx = root.context; val l = placed
        var dp = 0
        if (l.address == Edge.TOP) {
            val w = widthDp()
            dp += when (BarMath.stack(l, w)) { BarMath.Stack.TWO_ROWS -> BarMath.addressDp(l) + BarMath.buttonBarDp(l, w); BarMath.Stack.ONE_ROW -> BarMath.buttonBarDp(l, w); BarMath.Stack.APART -> BarMath.addressDp(l) } + 2
        }
        if (l.buttons == Edge.TOP && l.address != Edge.TOP) dp += BarMath.buttonBarDp(l, 0)
        return if (dp == 0) 0 else ctx.dp(dp) + 1
    }

    private fun widthDp(): Int { val px = if (column.width > 0) column.width else root.resources.displayMetrics.widthPixels; return (px / root.resources.displayMetrics.density).toInt() }

    private fun clearOverlays() {
        val top = topPx
        for (v in over) {
            val lp = v.layoutParams as? FrameLayout.LayoutParams ?: continue
            if (lp.topMargin != top || lp.leftMargin != leftPx || lp.rightMargin != rightPx) { lp.topMargin = top; lp.leftMargin = leftPx; lp.rightMargin = rightPx; v.layoutParams = lp }
        }
    }

    companion object { const val SIDE_EXTRA_DP = 4 }
}
