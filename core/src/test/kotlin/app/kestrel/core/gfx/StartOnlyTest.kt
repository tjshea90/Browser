package app.kestrel.core.gfx

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** VF2e-1: which start-only switches changed since the engine started (the restart bar of Settings). */
class StartOnlyTest {
    private val started = mapOf("How pages are drawn" to "chip", "Calmer redrawing" to "false", "Cheaper gradients" to "false")

    @Test fun nothingToCompareBeforeTheEngineStarted() {
        assertEquals(emptyList<String>(), StartOnly.changed(null, started))
    }

    @Test fun anUnchangedSnapshotWaitsForNothing() {
        assertEquals(emptyList<String>(), StartOnly.changed(started, started))
    }

    @Test fun onlyTheSwitchesThatDifferAreNamed() {
        val now = started + ("Calmer redrawing" to "true") + ("How pages are drawn" to "processor")
        assertEquals(listOf("How pages are drawn", "Calmer redrawing"), StartOnly.changed(started, now))
    }

    @Test fun aSwitchBackToItsRunningValueNoLongerWaits() {
        val flipped = started + ("Cheaper gradients" to "true")
        assertEquals(listOf("Cheaper gradients"), StartOnly.changed(started, flipped))
        assertEquals(emptyList<String>(), StartOnly.changed(started, flipped + ("Cheaper gradients" to "false")))
    }

    @Test fun aSwitchThatDidNotExistAtStartCountsAsChanged() {
        assertEquals(listOf("Parallel script clean-up"), StartOnly.changed(started, started + ("Parallel script clean-up" to "true")))
    }

    @Test fun theNoteNamesWhatChangedAndSaysClosingIsNotEnough() {
        val n = StartOnly.note(listOf("Calmer redrawing", "Cheaper gradients"))
        assertTrue(n, n.contains("Calmer redrawing, Cheaper gradients") && n.contains("not enough") && n.contains("private tabs close"))
    }
}
