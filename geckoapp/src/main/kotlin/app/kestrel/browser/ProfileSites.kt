package app.kestrel.browser

import android.database.sqlite.SQLiteDatabase
import app.kestrel.core.clear.KeepSites
import java.io.File

/**
 * CLR1: which sites does the engine hold data for? GeckoView cannot list them, but the engine keeps them in its profile folder (read only here, by the app that owns it):
 * `storage/default/<origin>/` has one folder per site with local storage / IndexedDB / cache storage, and `cookies.sqlite` has the cookies. Only host names, cookie NAMES and whether a cookie lasts are read:
 * never a cookie value. Everything is best effort: an engine update that moves a file only means a shorter list (the host says so in the Health line and the history / tab sites still count).
 * research/CLEAR_DATA_KEEP_SITES.md
 */
object ProfileSites {
    class Found(val storageFolders: List<String>, val cookies: List<KeepSites.CookieRow>, val profiles: Int, val cookiesRead: Boolean) {
        fun line(): String = "profiles=$profiles storage=${storageFolders.size} cookies=${cookies.size} cookiesRead=$cookiesRead"
    }

    /** The folders under [filesDir] that look like an engine profile (they hold `cookies.sqlite` or `storage/default`), at most 3 levels down. */
    fun profileDirs(filesDir: File): List<File> {
        val out = ArrayList<File>()
        fun walk(d: File, depth: Int) {
            if (depth > 3) return
            val kids = try { d.listFiles() } catch (e: SecurityException) { null } ?: return
            if (File(d, "cookies.sqlite").isFile || File(d, "storage/default").isDirectory) { out.add(d); return }
            for (k in kids) if (k.isDirectory) walk(k, depth + 1)
        }
        walk(filesDir, 0)
        return out
    }

    fun read(filesDir: File, scratch: File, nowSec: Long = System.currentTimeMillis() / 1000): Found {
        val profiles = profileDirs(filesDir)
        val folders = ArrayList<String>()
        val cookies = ArrayList<KeepSites.CookieRow>()
        var read = false
        for (p in profiles) {
            try { File(p, "storage/default").list()?.let { folders.addAll(it) } } catch (e: SecurityException) { /* a shorter list */ }
            val c = readCookies(File(p, "cookies.sqlite"), scratch, nowSec)
            if (c != null) { cookies.addAll(c); read = true }
        }
        return Found(folders, cookies, profiles.size, read)
    }

    /**
     * The cookie store is copied (with its write-ahead log) into [scratch] and the COPY is opened, so the engine's own file is never locked or touched; the copy is deleted again at once.
     * A persistent cookie is one that lasts more than a day (a session cookie is not a stored sign-in).
     */
    fun readCookies(db: File, scratch: File, nowSec: Long): List<KeepSites.CookieRow>? {
        if (!db.isFile) return null
        val dir = File(scratch, "keep-sites")
        try {
            dir.mkdirs()
            dir.listFiles()?.forEach { it.delete() } // a copy left behind by an earlier run that was cut off
            val copy = File(dir, "c.sqlite")
            db.copyTo(copy, overwrite = true)
            for (ext in listOf("-wal", "-shm")) { val side = File(db.path + ext); if (side.isFile) side.copyTo(File(dir, "c.sqlite$ext"), overwrite = true) }
            val out = ArrayList<KeepSites.CookieRow>()
            val sql = SQLiteDatabase.openDatabase(copy.path, null, SQLiteDatabase.OPEN_READONLY)
            try {
                sql.rawQuery("SELECT host, name, expiry, originAttributes FROM moz_cookies", null).use { c ->
                    while (c.moveToNext()) {
                        val host = c.getString(0) ?: continue
                        val name = c.getString(1) ?: ""
                        var exp = c.getLong(2)
                        if (exp > 100_000_000_000L) exp /= 1000L // newer engines store milliseconds
                        val attrs = c.getString(3) ?: ""
                        out.add(KeepSites.CookieRow(host, name, persistent = exp > nowSec + 86_400L, partitioned = attrs.contains("partitionKey=")))
                    }
                }
            } finally { sql.close() }
            return out
        } catch (e: Exception) {
            return null
        } finally {
            try { dir.listFiles()?.forEach { it.delete() }; dir.delete() } catch (e: Exception) { /* the next run removes it */ }
        }
    }
}
