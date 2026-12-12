package app.kestrel.browser.mem

import android.app.ActivityManager
import android.content.ComponentCallbacks
import android.content.Context
import android.os.SystemClock
import app.kestrel.core.mem.TrimGate
import java.util.ArrayDeque
import java.util.WeakHashMap

/**
 * HWA1d-2 (Muse R1, research/HWA1_VERIFICATION_2026-12-11.md): the memory gate of PERF20 for the engine's CHILD processes (the page process, the graphics process, ...).
 *
 * GeckoView 162 registers a memory handler (`MemoryController`, from `GeckoThread.maybeRegisterMemoryController`) on the Application of EVERY engine process, and Android sends each process its own
 * onTrimMemory. The runtime's own handler in the main process goes through [TrimGateContext]; the ones in the child processes went straight to the engine, so the page process dropped its decoded pictures,
 * frozen Back pages and compiled scripts on every false alarm. Every child process creates this app's Application, and the engine registers through it: the Application hands each callback registered in a child
 * process to [wrap], which puts the same core rule ([TrimGate.decide]) in front of it.
 *
 * A child process writes nothing (no counters, no log): it only reads two values the main process saves (the Settings switch and the time of the last engine end that showed real shortage), fresh at every signal.
 * Anything unexpected passes the signal on, as before. onLowMemory and configuration changes always pass.
 */
class ChildTrimGate(private val ctx: Context) : TrimGateContext.Gate {
    private val heldAt = ArrayDeque<Long>()
    private val wrapped = WeakHashMap<ComponentCallbacks, ComponentCallbacks>()

    fun wrap(callback: ComponentCallbacks): ComponentCallbacks = synchronized(wrapped) { wrapped.getOrPut(callback) { TrimGateContext.Gated(callback, this) } }
    fun unwrap(callback: ComponentCallbacks): ComponentCallbacks = synchronized(wrapped) { wrapped.remove(callback) } ?: callback

    @Suppress("DEPRECATION")
    override fun forward(level: Int): Boolean {
        try {
            if (!TrimGate.engineReacts(level)) return true
            val now = SystemClock.uptimeMillis()
            synchronized(heldAt) { while (heldAt.isNotEmpty() && now - heldAt.first() > TrimGate.SAFETY_WINDOW_MS) heldAt.removeFirst() }
            val mi = ActivityManager.MemoryInfo()
            (ctx.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager)?.getMemoryInfo(mi) ?: return true
            // MODE_MULTI_PROCESS: the main process writes these; without it this long-lived process would keep the values it read first
            val sp = ctx.getSharedPreferences("kestrel", Context.MODE_MULTI_PROCESS)
            val killAt = sp.getLong("last_engine_kill_at", 0L)
            val since = if (killAt <= 0L) Long.MAX_VALUE else (System.currentTimeMillis() - killAt).coerceAtLeast(0L)
            val held = synchronized(heldAt) { heldAt.size }
            val v = TrimGate.decide(sp.getBoolean("hold_false_trims", true), level, mi.availMem shr 20, mi.lowMemory, since, held)
            if (!v.forward) synchronized(heldAt) { heldAt.addLast(now) }
            return v.forward
        } catch (e: Throwable) {
            return true          // anything unexpected: the engine hears everything, as before
        }
    }
}
