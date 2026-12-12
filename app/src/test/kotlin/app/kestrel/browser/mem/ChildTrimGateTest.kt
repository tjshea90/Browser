package app.kestrel.browser.mem

import android.app.ActivityManager
import android.app.Application
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.res.Configuration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** HWA1d-2 (research/HWA1_VERIFICATION_2026-12-11.md, Muse R1): the engine's memory handler in a CHILD process hears only what the core rule passes, with the values the main process saved. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class ChildTrimGateTest {
    private val app: Application get() = RuntimeEnvironment.getApplication()

    private class Engine : ComponentCallbacks2 {
        val trims = ArrayList<Int>(); var low = 0
        override fun onTrimMemory(level: Int) { trims.add(level) }
        override fun onLowMemory() { low++ }
        override fun onConfigurationChanged(newConfig: Configuration) {}
    }

    private fun memory(availMb: Long, low: Boolean) {
        val mi = ActivityManager.MemoryInfo(); mi.availMem = availMb shl 20; mi.lowMemory = low
        shadowOf(app.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).setMemoryInfo(mi)
    }

    @Before fun clean() { app.getSharedPreferences("kestrel", Context.MODE_PRIVATE).edit().clear().commit() }

    @Test fun aFalseAlarmIsHeldAndRealShortagePasses() {
        val gate = ChildTrimGate(app); val engine = Engine()
        val w = gate.wrap(engine)
        memory(500, false)
        (w as ComponentCallbacks2).onTrimMemory(80); w.onTrimMemory(15)
        assertEquals("500 MB free: both are false alarms", emptyList<Int>(), engine.trims)
        memory(300, false); w.onTrimMemory(15)
        memory(600, true); w.onTrimMemory(80)
        assertEquals("too little free, then the system's own flag", listOf(15, 80), engine.trims)
        w.onTrimMemory(20)
        assertEquals("a level the engine ignores passes untouched", listOf(15, 80, 20), engine.trims)
        w.onLowMemory()
        assertEquals("the system's own low-memory call always passes", 1, engine.low)
    }

    @Test fun theMainProcessesSwitchAndKillTimeAreReadAtEverySignal() {
        val gate = ChildTrimGate(app); val engine = Engine()
        val w = gate.wrap(engine) as ComponentCallbacks2
        memory(500, false)
        w.onTrimMemory(80)
        assertEquals(emptyList<Int>(), engine.trims)
        app.getSharedPreferences("kestrel", Context.MODE_PRIVATE).edit().putLong("last_engine_kill_at", System.currentTimeMillis() - 60_000L).commit()
        w.onTrimMemory(80)
        assertEquals("a real engine end a minute ago: everything passes", listOf(80), engine.trims)
        app.getSharedPreferences("kestrel", Context.MODE_PRIVATE).edit().putLong("last_engine_kill_at", 0L).putBoolean("hold_false_trims", false).commit()
        w.onTrimMemory(80)
        assertEquals("the Settings switch off: exactly the old behaviour", listOf(80, 80), engine.trims)
    }

    @Test fun theSameCallbackIsWrappedOnceAndUnwrapsForUnregistering() {
        val gate = ChildTrimGate(app); val engine = Engine()
        val w = gate.wrap(engine)
        assertSame("one wrapper per callback", w, gate.wrap(engine))
        assertSame(w, gate.unwrap(engine))
        assertSame("unknown callbacks unregister as they are", engine, gate.unwrap(engine))
        assertTrue(w is TrimGateContext.Gated)
    }
}
