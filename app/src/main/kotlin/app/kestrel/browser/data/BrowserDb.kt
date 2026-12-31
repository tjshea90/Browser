package app.kestrel.browser.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import app.kestrel.core.url.UrlParts

class Entry(val url: String, val title: String, val visits: Int = 0, val last: Long = 0)

/**
 * History + bookmarks in the framework SQLite (no Room). ALL methods block on disk: call them from the IO thread only.
 * History is capped (rows and age) so it can never grow unbounded on a small device.
 */
class BrowserDb(ctx: Context) : SQLiteOpenHelper(ctx.applicationContext, "browser.db", null, 1) {

    private val owner: Context = ctx.applicationContext

    companion object {
        @Volatile private var inst: BrowserDb? = null
        /**
         * AUD10 F13: ONE helper (one connection pool, one set of file handles) per process. Every activity made its own and never closed it; with the keep-ready hold a process can see
         * several activities, and two helpers opening the file at once raced on the first open (see onCreate). Keyed on the application context, so a test with a new context gets a new one.
         * Never closed: it lives as long as the process. The constructor stays for tests.
         */
        @JvmStatic fun get(ctx: Context): BrowserDb {
            val a = ctx.applicationContext
            inst?.takeIf { it.owner === a }?.let { return it }
            return synchronized(this) { inst?.takeIf { it.owner === a } ?: BrowserDb(a).also { inst = it } }
        }
        private fun clean(url: String): String = UrlParts.withoutUserinfo(url)   // AUD10 F10: no user:pass@ in a bookmark
    }

    override fun onConfigure(db: SQLiteDatabase) {
        // write-ahead log: a visit being recorded after every page no longer makes the address bar's suggestions wait for the disk (two fsyncs less per write, readers never block)
        db.enableWriteAheadLogging()
        try { db.rawQuery("PRAGMA synchronous=NORMAL", null).close() } catch (e: Exception) { /* the default only costs a little speed */ }
    }

    // IF NOT EXISTS: in write-ahead mode two helper instances opening the file at the same moment can both see version 0 and both run this (the second must find the tables there)
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS history(url TEXT PRIMARY KEY, title TEXT NOT NULL DEFAULT '', host TEXT NOT NULL DEFAULT '', visits INTEGER NOT NULL DEFAULT 1, last INTEGER NOT NULL)")
        db.execSQL("CREATE INDEX IF NOT EXISTS history_last ON history(last DESC)")
        db.execSQL("CREATE INDEX IF NOT EXISTS history_host ON history(host)")
        db.execSQL("CREATE TABLE IF NOT EXISTS bookmarks(url TEXT PRIMARY KEY, title TEXT NOT NULL DEFAULT '', added INTEGER NOT NULL)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {}

    // ---- history

    fun recordVisit(url: String, title: String) {
        if (!(url.startsWith("http://") || url.startsWith("https://")) || url.length > 2048) return
        val host = UrlParts.hostOf(url) ?: ""
        val now = System.currentTimeMillis()
        val db = writableDatabase
        val cv = ContentValues().apply { put("url", url); put("title", title.take(200)); put("host", host); put("visits", 1); put("last", now) }
        if (db.insertWithOnConflict("history", null, cv, SQLiteDatabase.CONFLICT_IGNORE) == -1L) {
            db.execSQL(
                "UPDATE history SET visits = visits + 1, last = ?, title = CASE WHEN ? != '' THEN ? ELSE title END WHERE url = ?",
                arrayOf<Any>(now, title.take(200), title.take(200), url),
            )
        }
    }

    fun history(limit: Int): List<Entry> = query("SELECT url, title, visits, last FROM history ORDER BY last DESC LIMIT ?", limit.toString())

    fun deleteHistory(url: String) { writableDatabase.delete("history", "url = ?", arrayOf(url)) }
    fun clearHistory() { writableDatabase.delete("history", null, null) }

    /** Keep at most [maxRows] rows and nothing older than [maxAgeDays]. */
    fun purge(maxRows: Int, maxAgeDays: Int) {
        val db = writableDatabase
        db.delete("history", "last < ?", arrayOf((System.currentTimeMillis() - maxAgeDays * 86_400_000L).toString()))
        db.execSQL("DELETE FROM history WHERE url NOT IN (SELECT url FROM history ORDER BY last DESC LIMIT ?)", arrayOf<Any>(maxRows))
    }

    /** Most-visited sites as (host, https://host/). */
    fun topSites(limit: Int): List<Pair<String, String>> {
        val out = ArrayList<Pair<String, String>>()
        readableDatabase.rawQuery(
            "SELECT host, SUM(visits) v FROM history WHERE host != '' GROUP BY host ORDER BY v DESC, MAX(last) DESC LIMIT ?", arrayOf(limit.toString()),
        ).use { c -> while (c.moveToNext()) out.add(c.getString(0) to "https://${c.getString(0)}/") }
        return out
    }

    /** CLR1: how many times each host was opened (every host in the history, not only the top ones): the planner of "keep these sites when clearing" ranks sites with it. */
    fun visitsByHost(): Map<String, Int> {
        val out = HashMap<String, Int>()
        readableDatabase.rawQuery("SELECT host, SUM(visits) FROM history WHERE host != '' GROUP BY host", null).use { c -> while (c.moveToNext()) out[c.getString(0)] = c.getInt(1) }
        return out
    }

    /** CLR1: the hosts of the bookmarked pages. */
    fun bookmarkHosts(): List<String> {
        val out = ArrayList<String>()
        readableDatabase.rawQuery("SELECT url FROM bookmarks", null).use { c -> while (c.moveToNext()) UrlParts.hostOf(c.getString(0))?.let { out.add(it) } }
        return out
    }

    /** Omnibox suggestions from bookmarks first, then history. */
    fun suggest(q: String, limit: Int): List<Entry> {
        val like = "%" + q.replace("%", "").replace("_", "") + "%"
        val out = ArrayList<Entry>()
        out += query("SELECT url, title, 0, added FROM bookmarks WHERE url LIKE ? OR title LIKE ? ORDER BY added DESC LIMIT ?", like, like, limit.toString())
        if (out.size < limit) {
            out += query("SELECT url, title, visits, last FROM history WHERE url LIKE ? OR title LIKE ? ORDER BY visits DESC, last DESC LIMIT ?", like, like, limit.toString())   // AH3 F25: the full limit, as some rows are bookmarks again
        }
        return out.distinctBy { it.url }.take(limit)
    }

    // ---- bookmarks

    fun bookmarks(): List<Entry> = query("SELECT url, title, 0, added FROM bookmarks ORDER BY added DESC")
    fun isBookmarked(url: String): Boolean = readableDatabase.rawQuery("SELECT 1 FROM bookmarks WHERE url = ? OR url = ?", arrayOf(clean(url), url)).use { it.moveToFirst() }   // (an older row may still hold the raw address)

    fun addBookmark(url: String, title: String) {
        val cv = ContentValues().apply { put("url", clean(url)); put("title", title.take(200)); put("added", System.currentTimeMillis()) }
        writableDatabase.insertWithOnConflict("bookmarks", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun removeBookmark(url: String) { writableDatabase.delete("bookmarks", "url = ? OR url = ?", arrayOf(clean(url), url)) }

    // ---- backup (Settings > Back up and restore): the addresses were checked by BackupCodec

    /** Adds the bookmarks that are not there yet (one that exists keeps its current title). Returns how many were added. */
    fun importBookmarks(items: List<app.kestrel.core.backup.Mark>): Int {
        val db = writableDatabase; var n = 0
        db.beginTransaction()
        try {
            val now = System.currentTimeMillis()
            for (m in items) {
                val cv = ContentValues().apply { put("url", clean(m.url)); put("title", m.title.take(200)); put("added", if (m.added > 0) m.added else now) }
                if (db.insertWithOnConflict("bookmarks", null, cv, SQLiteDatabase.CONFLICT_IGNORE) != -1L) n++
            }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
        return n
    }

    /** Adds history entries; an entry that exists keeps the larger visit count and the later time. Returns how many were new. */
    fun importHistory(items: List<app.kestrel.core.backup.Visit>): Int {
        val db = writableDatabase; var n = 0
        db.beginTransaction()
        try {
            val now = System.currentTimeMillis()
            for (v in items) {
                val url = UrlParts.withoutUserinfo(v.url)                          // AH3 F16: a name and password in an address of an old backup are not brought back
                val last = if (v.last in 1..now) v.last else now
                val cv = ContentValues().apply { put("url", url); put("title", v.title.take(200)); put("host", UrlParts.hostOf(url) ?: ""); put("visits", v.visits.coerceAtLeast(1)); put("last", last) }
                if (db.insertWithOnConflict("history", null, cv, SQLiteDatabase.CONFLICT_IGNORE) != -1L) n++
                else db.execSQL("UPDATE history SET visits = MAX(visits, ?), last = MAX(last, ?) WHERE url = ?", arrayOf<Any>(v.visits.coerceAtLeast(1), last, url))
            }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
        return n
    }

    private fun query(sql: String, vararg args: String): List<Entry> {
        val out = ArrayList<Entry>()
        readableDatabase.rawQuery(sql, args).use { c -> while (c.moveToNext()) out.add(Entry(c.getString(0), c.getString(1) ?: "", c.getInt(2), c.getLong(3))) }
        return out
    }
}
