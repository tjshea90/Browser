package app.kestrel.core.gfx

/**
 * VF2e-1 (owner 2026-12-05, after alpha133: "The graphics chip is definitely faster, but still laggy ... Should i do anything else that can make it smoother or faster"): several Settings switches are read by the
 * engine ONCE, when its process starts (Calmer redrawing, Cheaper gradients, Compile scripts on first load, Parallel script clean-up, Auto-tune's engine settings, How pages are drawn). Their subtitles said "close
 * Kestrel from the recent-apps list and open it again", which does nothing while the keep-ready hold (KR1) keeps the process alive for up to an hour (VF2d-4c, confirmed on the tablet with alpha133). The Android side
 * keeps a name -> value snapshot of those switches taken when the engine started; this object says which of them the person has changed since, so Settings can offer one real restart for all of them.
 * Pure Kotlin: the comparison and the words are tested on the JVM.
 */
object StartOnly {
    /** The names (keys of [now]) whose value differs from the snapshot taken at the engine's start. Empty before the engine has started (nothing to compare with). */
    fun changed(started: Map<String, String>?, now: Map<String, String>): List<String> =
        if (started == null) emptyList() else now.filter { (name, value) -> started[name] != value }.keys.toList()

    /** The sentence under "Restart Kestrel now" in the bar at the bottom of Settings. [names] must not be empty. */
    fun note(names: List<String>): String =
        "Changed and only read when Kestrel starts: " + names.joinToString(", ") + ". Closing the app is not enough while Kestrel keeps pages ready in memory. Tap here: your tabs are saved, " +
            "Kestrel ends completely and opens again (private tabs close, nothing of them is kept)."
}
