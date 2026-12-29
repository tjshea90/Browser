package app.kestrel.browser.data

import app.kestrel.core.account.SiteAccounts
import android.content.SharedPreferences
import app.kestrel.browser.shield.Shields
import app.kestrel.core.backup.BackupData
import app.kestrel.core.backup.Mark
import app.kestrel.core.backup.TabRef
import app.kestrel.core.backup.Visit
import app.kestrel.core.shield.DataSaver
import app.kestrel.core.url.HttpsPolicy
import java.text.NumberFormat

/**
 * Settings > Back up and restore (owner U1 / AA3-7: "so an uninstall-first loses nothing"): what goes into the file and what comes back. ALL methods that touch the database block on disk: call
 * them from the IO thread. The file format and its checks are core/backup/BackupCodec.
 */
object BackupManager {
    private enum class T { BOOL, INT, STR }
    /** [clean] re-writes a free-text value through its own parser on restore, so a file can only set a well-formed list (a damaged or edited one loses its bad lines, never more). */
    private class Spec(val key: String, val t: T, val min: Int = 0, val max: Int = 0, val oneOf: Set<String>? = null, val clean: ((String) -> String)? = null)

    private val cleanPins: (String) -> String = { app.kestrel.core.home.Pins.encode(app.kestrel.core.home.Pins.decode(it)) }
    private val cleanSites: (String) -> String = { app.kestrel.core.clear.KeepSites.encode(app.kestrel.core.clear.KeepSites.decode(it)) }

    /**
     * The choices a backup carries, and the only keys a backup may set (a file is untrusted: any other key, a wrong type, or a value out of range is ignored). Not in it, on purpose: the phone helper's
     * pairing code and choices (re-pair on the new install), counters, update bookkeeping, and the engine switches meant for debugging.
     */
    private val SPECS: List<Spec> = listOf(
        Spec("search", T.STR, oneOf = Prefs.ENGINES.map { it.id }.toSet()),
        Spec("https", T.STR, oneOf = HttpsPolicy.Mode.values().map { it.name }.toSet()),
        Spec("sh_ads", T.BOOL), Spec("sh_cos", T.BOOL), Spec("block_popups", T.BOOL), Spec("sh_cookies", T.BOOL), Spec("sh_fp", T.BOOL), Spec("sh_embeds", T.BOOL),
        Spec("data_saver", T.STR, oneOf = DataSaver.values().map { it.name }.toSet()),
        Spec("web_dark", T.INT, 0, 2), Spec("text_zoom", T.INT, 50, 200), Spec("neon", T.INT, 0, 2), Spec("scroll_feel", T.INT, 0, 2), Spec("tabs_kept", T.INT, 0, 2), Spec("page_procs", T.INT, 0, 1), Spec("keep_ready", T.INT, 0, 3), Spec("a11y_mode", T.INT, 0, 2),
        Spec("net_doh", T.BOOL), Spec("net_h3", T.BOOL), Spec("net_preconnect", T.BOOL),
        Spec("dl_yield", T.BOOL), Spec("dl_limit_kbps", T.INT, 0, 1_000_000), Spec("dl_active", T.INT, 1, 3), Spec("dl_conns", T.INT, 0, 3),
        Spec("pull_refresh", T.BOOL), Spec("google_suggest", T.BOOL), Spec("home_pins", T.STR, clean = cleanPins), Spec("clear_exit", T.BOOL), Spec("tap_zoom", T.BOOL), Spec("input_zoom", T.BOOL), Spec("google_lite", T.BOOL),
        Spec("pdf_in_page", T.BOOL), Spec("vid_picture", T.INT, 0, app.kestrel.core.media.VideoPicture.LAST), Spec("lab_dns", T.BOOL), Spec("lab_noavif", T.BOOL), Spec("lab_buf", T.BOOL), Spec("lab_font", T.BOOL), Spec("lab_draw", T.BOOL), Spec("lab_soft", T.BOOL), Spec("draw_trial", T.INT, 0, 2), Spec("lab_fps30", T.BOOL), Spec("lab_dither", T.BOOL), Spec("lab_bytecode", T.BOOL), Spec("lab_gcpar", T.BOOL), Spec("lab_jscache", T.BOOL), Spec("lab_boost", T.BOOL), Spec("lazy_start", T.BOOL), Spec("limit_clips", T.BOOL), Spec("hold_false_trims", T.BOOL), Spec("site_fixes", T.BOOL), Spec("lab_spec", T.INT, 0, 2), Spec("lab_wifi", T.BOOL), Spec("lab_helper_vpn", T.BOOL), Spec("vid_muted_auto", T.BOOL), Spec("vid_drm", T.INT, 0, 1), Spec("vid_codecs", T.INT, 0, 2), Spec("vid_fps30", T.BOOL), Spec("vid_press_play", T.BOOL), Spec("web_in_kestrel", T.INT, 0, 2), Spec("web_inline", T.BOOL), Spec("video_gestures", T.BOOL), Spec("video_gestures_hold", T.BOOL), Spec("inline_max_h", T.INT, 0, 2160), Spec("video_cap", T.INT, 0, 4), Spec("native_max_h", T.INT, 0, 4320), Spec("calm_pages", T.BOOL),
        Spec("upd_policy", T.INT, 0, 2), Spec("upd_unmetered", T.BOOL), Spec("app_upd_auto", T.BOOL), Spec("app_upd_dl", T.BOOL), Spec("app_upd_inst", T.BOOL),
        // AUD9 (K5): ordinary Settings rows that were missing, so a restore silently put them back to their defaults; ranges are the ones Prefs coerces to.
        Spec("sh_scripts", T.BOOL), Spec("skip_video_ads", T.BOOL), Spec("tap_seek", T.BOOL), Spec("instant_back", T.BOOL), Spec("extra_tracker_lists", T.BOOL),
        Spec("last_look", T.BOOL), Spec("light_motion", T.BOOL), Spec("mini_nav_toggle", T.BOOL), Spec("glide_typing", T.BOOL), Spec("key_haptics", T.BOOL),
        Spec("fs_turn2", T.INT, 0, app.kestrel.core.media.FullscreenTurn.MODES - 1), Spec("fs_bars", T.INT, 0, 1), Spec("fs_controls", T.INT, 0, 1), Spec("video_controls", T.INT, 0, 2),
        Spec("keep_sites", T.STR, clean = cleanSites), Spec("keep_sites_off", T.STR, clean = cleanSites),
        Spec("look_theme", T.STR, oneOf = app.kestrel.core.look.Themes.ALL.map { it.id }.toSet()),      // THM1: the look, and what was moved in each one
        *app.kestrel.core.look.Themes.ALL.map { t -> Spec(Prefs.LOOK_LAYOUT + t.id, T.STR, clean = { v -> app.kestrel.core.look.LayoutCodec.encode(app.kestrel.core.look.LayoutCodec.decode(v, t.layout)) }) }.toTypedArray(),
        Spec(Accounts.KEY, T.STR),                                       // ACC1: names and sites of the owner's accounts (their logins are not in a backup, as before); written and read in its own way below
    )

    /** ACC1: without the ids of removed accounts, which mean something on this tablet only; null = no accounts, nothing to write. */
    private fun accountsForFile(v: String): String? { val l = SiteAccounts.decode(v); return if (l.isEmpty) null else l.wiped(l.wiping).encode() }

    /** Every key a backup may carry (for the test that checks Settings rows are covered). */
    internal val KEYS: Set<String> get() = SPECS.map { it.key }.toSet()

    /** The choices that were really made (a default nobody touched stays a default on the new install), as the file carries them. */
    fun settingsSnapshot(sp: SharedPreferences): Map<String, Any> {
        val all = sp.all
        val out = LinkedHashMap<String, Any>()
        for (s in SPECS) {
            val v = all[s.key] ?: continue
            val ok: Any? = when (s.t) {
                T.BOOL -> v as? Boolean
                T.INT -> (v as? Number)?.toLong()?.takeIf { it in s.min..s.max }
                T.STR -> (v as? String)?.takeIf { s.oneOf == null || it in s.oneOf }?.let { if (s.key == Accounts.KEY) accountsForFile(it) else it }
            }
            if (ok != null) out[s.key] = ok
        }
        return out
    }

    /** Applies the keys of [m] that pass the checks; returns how many were applied. Everything else in the map is ignored. */
    fun applySettings(sp: SharedPreferences, m: Map<String, Any>): Int {
        val e = sp.edit(); var n = 0
        for (s in SPECS) {
            val v = m[s.key] ?: continue
            when (s.t) {
                T.BOOL -> if (v is Boolean) { e.putBoolean(s.key, v); n++ }
                T.INT -> if (v is Number && v.toLong() in s.min..s.max) { e.putInt(s.key, v.toInt()); n++ }
                T.STR -> if (v is String && s.key == Accounts.KEY) { e.putString(s.key, SiteAccounts.decode(sp.getString(s.key, "")).merge(SiteAccounts.decode(v)).encode()); n++ }   // added to the accounts that are here, never in their place
                    else if (v is String && (s.oneOf == null || v in s.oneOf)) { e.putString(s.key, s.clean?.invoke(v) ?: v); n++ }
            }
        }
        e.apply()
        Accounts.reload()
        return n
    }

    /** Collects a backup: bookmarks, the most recent history, the choices, the per-site Shields and [tabs] (the caller leaves private tabs out). Blocks on disk. */
    fun build(db: BrowserDb, prefs: Prefs, tabs: List<TabRef>, appName: String, now: Long = System.currentTimeMillis()): BackupData {
        val marks = db.bookmarks().map { Mark(it.url, it.title, it.last) }
        val visits = db.history(HISTORY_LIMIT).map { Visit(it.url, it.title, it.visits, it.last) }
        return BackupData(now, appName, prefs.backupSnapshot(), Shields.exportText(), marks, visits, tabs)
    }

    /** What a restore added or applied, for the confirmation line. */
    class Counts(val bookmarks: Int, val history: Int, val settings: Int, val sites: Int, val tabs: Int)

    /** Brings [d] back, except the tabs (the activity opens those): bookmarks and history are added to what is there, the choices and per-site Shields are set from the backup. Blocks on disk. */
    fun restore(db: BrowserDb, prefs: Prefs, d: BackupData): Counts {
        val b = db.importBookmarks(d.bookmarks)
        val h = db.importHistory(d.history)
        val s = prefs.restoreBackup(d.settings)
        val sites = if (d.siteShields.isNotEmpty()) Shields.importText(d.siteShields) else 0
        return Counts(b, h, s, sites, d.tabs.size)
    }

    /** "12 bookmarks, 3,400 history entries, 18 choices, 5 site choices and 6 tabs" - what a file holds, for the question before a restore and the line after a backup. */
    fun describe(d: BackupData): String = describe(d.bookmarks.size, d.history.size, d.settings.size, siteCount(d.siteShields), d.tabs.size)

    fun describe(bookmarks: Int, history: Int, settings: Int, sites: Int, tabs: Int): String {
        val nf = NumberFormat.getIntegerInstance()
        fun part(n: Int, one: String, many: String) = if (n == 1) "1 $one" else "${nf.format(n)} $many"
        val parts = ArrayList<String>()
        parts += part(bookmarks, "bookmark", "bookmarks")
        parts += part(history, "history entry", "history entries")
        parts += part(settings, "setting", "settings")
        if (sites > 0) parts += part(sites, "site choice", "site choices")
        parts += part(tabs, "open tab", "open tabs")
        return if (parts.size <= 1) parts.joinToString() else parts.dropLast(1).joinToString(", ") + " and " + parts.last()
    }

    private fun siteCount(text: String): Int = if (text.isEmpty()) 0 else app.kestrel.core.shield.SiteShieldStore.decode(text).size()

    /** How many of the most recent history entries a backup carries (the database itself keeps more). */
    const val HISTORY_LIMIT = 5000

    /** The file name offered when saving: "Kestrel backup 2026-11-12.json". */
    fun fileName(now: Long = System.currentTimeMillis()): String {
        val f = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
        return "Kestrel backup " + f.format(java.util.Date(now)) + ".json"
    }
}
