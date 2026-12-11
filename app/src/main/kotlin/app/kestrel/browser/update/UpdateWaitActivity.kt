package app.kestrel.browser.update

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import app.kestrel.browser.ProcessLife
import app.kestrel.browser.R
import app.kestrel.browser.diag.Health
import app.kestrel.core.update.InstallWait

/**
 * UPD1 (research/UPD1_CLOSE_AFTER_UPDATE.md): shown instead of the browser when it is opened while Android is still finishing the install of this very build ([UpdateWait]).
 * Nothing of the browser runs: Android stops every process of the app when it is done (its own rule for an update), so a page, the engine or the tabs started now would be thrown away,
 * and the tablet's cores are busy compiling the app. The screen says so in plain words and counts the seconds; it opens the browser by itself when the install has ended and Android
 * did not stop the app (newer Android versions, or a wrong guess), or after two minutes. "Open Kestrel now anyway" does it at once.
 */
class UpdateWaitActivity : Activity() {
    private val main = Handler(Looper.getMainLooper())
    private val tick = Runnable { step() }
    private var t0 = 0L
    private var installedAt = 0L
    private var handedOver = false
    private var started = false
    private lateinit var line: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ProcessLife.uiAlive = true; ProcessLife.cancel()
        t0 = SystemClock.elapsedRealtime()
        installedAt = UpdateManager.installedAt(this)
        window.setBackgroundDrawableResource(R.color.window_bg)
        val d = resources.displayMetrics.density
        fun px(v: Int) = (v * d).toInt()
        fun text(s: String, sp: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
            text = s; textSize = sp; setTextColor(color); setLineSpacing(0f, 1.15f); setPadding(0, px(6), 0, px(6))
            if (bold) typeface = Typeface.DEFAULT_BOLD
        }
        val version = UpdateManager.installedName(this).let { if (it.isEmpty()) "Kestrel" else "Kestrel $it" }
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_VERTICAL; setPadding(px(28), px(32), px(28), px(32)) }
        col.addView(text("Finishing the update", 22f, Color.WHITE, bold = true))
        col.addView(text("Android is still installing $version. It compiles the whole app during the install so that pages run faster afterwards; " +
            "on this tablet that takes about half a minute after the Install tap.", 16f, BODY))
        col.addView(text("When Android is done, it closes Kestrel once. That is Android's own rule for every app update, and nothing is lost: your tabs were not opened yet. " +
            "Then tap the notification \"$version is installed\", or the Kestrel icon.", 16f, BODY))
        line = text("", 15f, LINE); col.addView(line)
        col.addView(Button(this).apply { text = "Open Kestrel now anyway"; isAllCaps = false; setOnClickListener { proceed("tapped") } },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = px(16) })
        setContentView(ScrollView(this).apply { isFillViewport = true; addView(col, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)) })
    }

    // AUD7 N6b: the once-a-second look runs only while this screen is in front (it used to go on behind another app); onStart also takes the first look
    override fun onStart() { super.onStart(); started = true; if (!handedOver) { main.removeCallbacks(tick); step() } }
    override fun onStop() { started = false; main.removeCallbacks(tick); super.onStop() }

    /** Once a second: still installing (count on), or go on into the browser. Two small system calls a second, only while this screen is up. */
    private fun step() {
        if (handedOver || isFinishing) return
        val waited = SystemClock.elapsedRealtime() - t0
        val now = System.currentTimeMillis()
        if (!InstallWait.keepWaiting(now, installedAt, UpdateManager.sessionStates(this), waited)) { proceed(if (waited >= InstallWait.GIVE_UP_MS) "gave-up" else "done"); return }
        line.text = "Android has been at it for ${maxOf(0L, (now - installedAt) / 1000)} s."
        main.postDelayed(tick, 1000L)
    }

    private fun proceed(how: String) {
        if (handedOver) return
        handedOver = true
        main.removeCallbacks(tick)
        Health.log("life", "update-wait-done", "how=$how after ${(SystemClock.elapsedRealtime() - t0) / 1000} s")
        @Suppress("DEPRECATION")
        val orig = if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(UpdateWait.EXTRA_ORIGINAL, Intent::class.java) else intent.getParcelableExtra<Intent>(UpdateWait.EXTRA_ORIGINAL)
        val next = if (orig != null) Intent(orig) else packageManager.getLaunchIntentForPackage(packageName)
        try { if (next != null) startActivity(next.putExtra(UpdateWait.EXTRA_WAITED, true)) else handedOver = false } catch (e: Exception) { handedOver = false }
        // AUD7 N6a: this screen closes only when the browser really started; otherwise it stays with its button (closing it left nothing on screen and the process ended)
        if (handedOver) finish() else {
            line.text = "Kestrel could not be opened from here. Tap the button again, or the Kestrel icon."; Health.log("life", "update-wait-open-failed", "how=$how")
            // AUD8 A8: a failed tap came while the install was still running: keep looking once a second, so the screen still goes on by itself when Android is done (a failed automatic try is not repeated every second)
            if (how == "tapped" && started) { main.removeCallbacks(tick); main.postDelayed(tick, 1000L) }
        }
    }

    override fun onDestroy() {
        main.removeCallbacks(tick)
        if (!handedOver) { ProcessLife.uiAlive = false; ProcessLife.maybeExit(2000L) }     // left with Back: nothing of the app is needed (the browser that took over keeps the process alive itself)
        super.onDestroy()
    }

    private companion object {
        const val BODY = 0xFFD6D6D6.toInt()
        const val LINE = 0xFF8EC5FF.toInt()
    }
}
