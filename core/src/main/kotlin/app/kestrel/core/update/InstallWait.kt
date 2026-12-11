package app.kestrel.core.update

/**
 * UPD1 (owner 2026-12-11: "Why does the app always close the first time i open it after an update"; research/UPD1_CLOSE_AFTER_UPDATE.md).
 *
 * When the person taps Install, Android replaces the app and then keeps working on it for 10 to 40 s on the tablet (it compiles the whole app: LAB7, the owner's choice of a
 * longer install for a faster browser). An app opened in that time runs the new build already, but when Android is done it stops every process of the package
 * (its "package removed, replacing" step; no app can refuse it). The tablet's own notes show it for every update since alpha75: the first start ends 12 to 41 s after the install,
 * always with this app's own install session still committed at 90 %.
 *
 * This rule says whether a start falls in that time, from what the system's installer reports about this app's own sessions. Pure, so the JVM tests pin it.
 */
object InstallWait {
    /**
     * Android's progress of a committed session: 0.8 = the file is written and Android waits for the person's Install tap (a session the person never answered stays there for days:
     * the tablet keeps one), 0.9 = the package manager has the install (it compiles the app), then the session ends. Only the second means "the install is being finished now".
     */
    const val INSTALLING = 0.85f
    /** A start this long after the build's install time is never inside the install: a session left behind must not hold the app. */
    const val WINDOW_MS = 5L * 60_000L
    /** The waiting screen opens the browser after this long whatever the installer says (the longest finish seen on the tablet is 41 s). */
    const val GIVE_UP_MS = 120_000L

    /** What the system's installer says about one of this app's own sessions. */
    class Session(val committed: Boolean, val progress: Float)

    /** True when Android is still finishing the install of the build that is running now: [installedAtMs] = this build's install time (PackageInfo.lastUpdateTime). */
    fun finishing(nowMs: Long, installedAtMs: Long, sessions: List<Session>): Boolean {
        if (installedAtMs <= 0L) return false
        val since = nowMs - installedAtMs
        if (since !in -60_000L..WINDOW_MS) return false          // a clock that was set back a little still counts; a day-old install never does
        return sessions.any { it.committed && it.progress >= INSTALLING }
    }

    /** The waiting screen, once a second: keep waiting, or open the browser (the install is done and Android did not stop the app, or it has waited long enough). */
    fun keepWaiting(nowMs: Long, installedAtMs: Long, sessions: List<Session>, waitedMs: Long): Boolean =
        waitedMs < GIVE_UP_MS && finishing(nowMs, installedAtMs, sessions)
}
