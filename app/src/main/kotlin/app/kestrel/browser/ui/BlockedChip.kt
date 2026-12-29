package app.kestrel.browser.ui

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import app.kestrel.browser.R

/**
 * A page the guard refused, shown as ONE small icon at the bottom middle for a short time (AR1, owner message 32: "instead of the notification on the bottom, put a very small icon in the bottom middle that is not
 * distracting that symbolizes a page blocked, and have it disappear in one second. If I press the icon before it disappears, it still open the blocked page in a new tab without any further prompts").
 *
 * AUD1d (owner 2026-12-11: "Make the icon slightly larger and make it stay available twice as long"): the icon is [ICON_DP] = 36 dp (it was 28 dp) and stays [LIFETIME_MS] = 2 seconds (it was 1); the part that takes
 * a press is [TOUCH_DP] = 52 dp (it was 44 dp) so a thumb can still hit it. A second block inside those seconds keeps the icon up for another full [LIFETIME_MS] and the NEWEST address
 * is the one a press opens. No fade, no sheet, no question: a press opens the address in a new tab through [onOpen] and the icon is gone. An address the browser cannot open (no http / https address, for
 * example an empty window) still shows the icon, so the owner knows something was stopped, and a press just dismisses it.
 */
class BlockedChip(ctx: Context) : FrameLayout(ctx) {
    private val bubble = ImageView(ctx)
    private val handler = Handler(Looper.getMainLooper())
    private val hideLater = Runnable { hide() }
    private var target: String? = null
    private var onOpen: ((String) -> Unit)? = null

    /** How long the icon stays; [LIFETIME_MS] always, except that the emulator rig (debug builds only, `debug.kestrel.chipms`) stretches it so a screenshot and a slow tap can catch it. */
    internal var lifetimeMs = LIFETIME_MS

    init {
        visibility = GONE
        isClickable = true
        contentDescription = "A page was blocked. Tap to open it in a new tab."
        accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE   // AUD4 (Muse X10): a screen reader says it once when the icon appears; sighted use is unchanged
        elevation = ctx.dpf(4f)
        bubble.setImageResource(R.drawable.ic_page_blocked)
        bubble.scaleType = ImageView.ScaleType.CENTER_INSIDE
        val pad = ctx.dp(6)
        bubble.setPadding(pad, pad, pad, pad)
        addView(bubble, LayoutParams(ctx.dp(ICON_DP), ctx.dp(ICON_DP), Gravity.CENTER))
        setOnClickListener { open() }
    }

    /** The address a press would open now (null when there is none). */
    val pendingUrl: String? get() = target

    val showing: Boolean get() = visibility == VISIBLE

    /** Shows the icon for [LIFETIME_MS] more; [url] (http / https only, else null) is what a press opens, through [onOpen]. */
    fun show(pal: Pal, url: String?, onOpen: (String) -> Unit) {
        handler.removeCallbacks(hideLater)
        bubble.background = roundedBg(if (pal.light) pal.panel else 0xCC000000.toInt(), context.dpf(ICON_DP / 2f), pal.deep, context.dp(1))
        bubble.setColorFilter(pal.muted)
        target = url?.takeIf { it.startsWith("http://", true) || it.startsWith("https://", true) }
        this.onOpen = onOpen
        visibility = VISIBLE
        handler.postDelayed(hideLater, lifetimeMs)
    }

    override fun onDetachedFromWindow() { hide(); super.onDetachedFromWindow() } // AUD3 (Gemini F6c): no timer holding a view that left the screen; AUD6 (Muse Y5): and no address or action left behind either

    fun hide() {
        handler.removeCallbacks(hideLater)
        visibility = GONE
        target = null
        onOpen = null
    }

    private fun open() {
        val u = target; val f = onOpen
        hide()
        if (u != null) f?.invoke(u)
    }

    companion object {
        /** How long the icon stays after the latest block (AUD1d: twice the old 1000 ms). */
        const val LIFETIME_MS = 2000L
        /** The size of the round icon, in dp (AUD1d: slightly larger than the old 28 dp). */
        const val ICON_DP = 36
        /** The size of the part that takes a press, in dp (the icon itself is smaller). */
        const val TOUCH_DP = 52
    }
}
