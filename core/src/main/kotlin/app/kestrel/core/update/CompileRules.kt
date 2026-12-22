package app.kestrel.core.update

/**
 * SPF1 (owner 2026-12-22: "do the profile on install so they run as fast as possible immediately after installing"): when does the app ask Android to compile it?
 *
 * An update from inside the app is compiled WHILE it installs ([DexMetadata]) and Android 16 and newer compile any install from `assets/art-profile/baseline.prof` in the APK. What is left is an APK that was
 * installed by hand on Android 9 to 11 (the tablet): that one ran in the interpreter until Android's idle-and-charging job. Pure rules; the Android side is app/.../update/SpeedUp.kt.
 */
object CompileRules {
    /** Only these take the profile format in the APK, from the app itself (Android 12 and newer refuse the request or need another format). */
    const val MIN_SDK = 28
    const val MAX_SDK = 30
    const val TRIES = 3

    /**
     * Once per install. [installedAt] = Android's time of this install, [doneFor] = the install known to be compiled, [triedFor] and [tries] = the install it was tried for and how often (counted BEFORE the try,
     * so nothing can repeat for ever).
     */
    fun due(sdk: Int, debuggable: Boolean, installedAt: Long, doneFor: Long, triedFor: Long, tries: Int): Boolean =
        sdk in MIN_SDK..MAX_SDK && !debuggable && installedAt > 0L && doneFor != installedAt && !(triedFor == installedAt && tries >= TRIES)

    /** Android keeps a small file for the machine code even when nothing is compiled (a few percent of the dex); a compiled app's is about as big as the dex or bigger. */
    fun compiled(machineCodeBytes: Long, dexBytes: Long): Boolean = dexBytes > 0L && machineCodeBytes > dexBytes / 2
}
