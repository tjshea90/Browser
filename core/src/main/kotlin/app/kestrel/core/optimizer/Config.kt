package app.kestrel.core.optimizer

/**
 * A configuration the optimizer can put the browser into: engine preferences (written into the engine's start-up config, so changing one means a restart) and app settings (Prefs keys, applied at once).
 * The canonical text is one line (`p:name=value;s:key=n;...`, sorted) so two configurations compare as strings and a run can save it.
 */
class Config(val engine: Map<String, String> = emptyMap(), val settings: Map<String, Int> = emptyMap()) {
    fun canonical(): String = (engine.toSortedMap().map { "p:${it.key}=${it.value}" } + settings.toSortedMap().map { "s:${it.key}=${it.value}" }).joinToString(";")
    /** Only the part that needs an engine restart to change: engine preferences and the app settings the engine reads at its start. */
    fun enginePart(): String = (engine.toSortedMap().map { "p:${it.key}=${it.value}" } + settings.toSortedMap().filterKeys { it in BOOT_SETTINGS }.map { "s:${it.key}=${it.value}" }).joinToString(";")
    /** The settings that apply at once. */
    fun livePart(): String = settings.toSortedMap().filterKeys { it !in BOOT_SETTINGS }.map { "s:${it.key}=${it.value}" }.joinToString(";")
    /** LDR1: does [now] (the settings as they are) still say the same for everything THIS configuration names? A name only [now] has (a setting a newer catalog knows) does not count. */
    fun stillIn(now: Config): Boolean = engine == now.engine && settings.all { (k, v) -> now.settings[k] == v }
    override fun equals(other: Any?) = other is Config && other.canonical() == canonical()
    override fun hashCode() = canonical().hashCode()
    override fun toString() = canonical().ifEmpty { "(no changes)" }

    /**
     * This configuration with [changes] on top. A FLIP takes the opposite of the engine's own value from [defaults] (name to "true" / "false", read from the running engine); with no usable default
     * the experiment cannot be set up and the answer is null.
     */
    fun with(changes: List<Change>, defaults: Map<String, String>): Config? {
        val e = engine.toMutableMap(); val s = settings.toMutableMap()
        for (c in changes) when (c) {
            is Change.Pref -> e[c.name] = c.value
            is Change.Flip -> e[c.name] = when (defaults[c.name]) { "true" -> "false"; "false" -> "true"; else -> return null }
            is Change.Setting -> s[c.prefKey] = c.value
        }
        return Config(e, s)
    }

    /**
     * ATV3b (research/AUTOTUNE_V3_VERIFICATION.md claim 2): what the running engine must report for this configuration, by name (booleans and numbers as the engine reports them). The app settings'
     * implied values come FIRST and the configuration's own engine values LAST, so an arm that sets a name an app setting also implies wins: alpha155 wrote the graphics-chip trial's
     * `use-optimized-shaders=false` over the wr_optshaders arm's `true`, and that arm FAILED as "did not reach the engine" although it had.
     */
    fun expectedEngine(): Map<String, String> {
        val m = LinkedHashMap<String, String>()
        if ((settings["draw_trial"] ?: 0) > 0) m["gfx.webrender.use-optimized-shaders"] = "false"
        if (settings["lab_fps30"] == 1) m["layout.frame_rate"] = "30"
        if (settings["lab_dither"] == 1) m["gfx.webrender.dithering"] = "false"
        if (settings["lab_bytecode"] == 1) m["dom.script_loader.bytecode_cache.strategy"] = "-1"
        if (settings["lab_gcpar"] == 1) m["javascript.options.mem.gc_parallel_marking"] = "true"
        m.putAll(engine)
        return m
    }

    companion object {
        private val BOOT_SETTINGS: Set<String> by lazy { Catalog.restartSettingKeys() }
        fun parse(text: String): Config {
            val e = HashMap<String, String>(); val s = HashMap<String, Int>()
            for (part in text.split(';')) {
                if (part.length < 3) continue
                val eq = part.indexOf('=', 2); if (eq < 0) continue
                val k = part.substring(2, eq); val v = part.substring(eq + 1)
                when {
                    part.startsWith("p:") -> e[k] = v
                    part.startsWith("s:") -> v.toIntOrNull()?.let { s[k] = it }
                }
            }
            return Config(e, s)
        }
    }
}
