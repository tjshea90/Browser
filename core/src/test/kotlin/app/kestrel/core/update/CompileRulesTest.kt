package app.kestrel.core.update

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** SPF1: compiled once per install, three tries at most, only on Android 9 to 11, never a debug build. */
class CompileRulesTest {
    private val now = 1_000_000L

    @Test fun oncePerInstall() {
        assertTrue(CompileRules.due(29, false, now, -1, -1, 0))
        assertTrue("an update is due again", CompileRules.due(29, false, now, now - 5, now - 5, 3))
        assertFalse(CompileRules.due(29, false, now, now, now, 1))
    }

    @Test fun threeTriesAtMost() {
        assertTrue(CompileRules.due(29, false, now, -1, now, 2))
        assertFalse(CompileRules.due(29, false, now, -1, now, 3))
    }

    @Test fun onlyWhereAndroidTakesItFromAnApp() {
        for (sdk in intArrayOf(27, 31, 34, 36, 37)) assertFalse("sdk $sdk", CompileRules.due(sdk, false, now, -1, -1, 0))
        assertFalse("a debug build", CompileRules.due(29, true, now, -1, -1, 0))
        assertFalse("install time not known", CompileRules.due(29, false, 0, -1, -1, 0))
    }

    @Test fun aSmallFileIsNotMachineCode() {
        assertFalse(CompileRules.compiled(158L shl 10, 3_841_776))
        assertTrue(CompileRules.compiled(12L shl 20, 3_841_776))
        assertFalse(CompileRules.compiled(0, 3_841_776))
        assertFalse(CompileRules.compiled(100, 0))
    }
}
