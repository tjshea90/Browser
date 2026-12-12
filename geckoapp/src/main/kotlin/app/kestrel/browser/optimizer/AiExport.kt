package app.kestrel.browser.optimizer

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import app.kestrel.browser.diag.Health

/**
 * ATV2g (owner 2026-12-12: "a very comprehensive file for ai agents to review and improve the browser"): the run's JSON and its AI brief land in Downloads/Kestrel (MediaStore: no storage permission on
 * Android 10 and later, the owner finds them in the Files app) and can be shared to any app. The content is device facts and benchmark numbers only (core AiBrief, Scrub).
 */
object AiExport {
    private const val FOLDER = "Kestrel"
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("optimizer_export", Context.MODE_PRIVATE)

    /** Writes both files (call off the screen thread). Returns a short line for the owner. */
    fun save(ctx: Context, runId: String, json: String, brief: String): String {
        val a = write(ctx, "kestrel-autotune-$runId.json", "application/json", json)
        val b = write(ctx, "kestrel-autotune-$runId.md", "text/markdown", brief)
        if (a == null || b == null) return "The AI report could not be saved to Downloads (it stays inside Kestrel; Share still works from there)."
        prefs(ctx).edit().putString("json", a.toString()).putString("md", b.toString()).putString("run", runId).apply()
        Health.log("opt", "export", "saved to Downloads/$FOLDER")
        return "The AI report is in Downloads/$FOLDER (kestrel-autotune-$runId.md and .json)."
    }

    private fun write(ctx: Context, name: String, mime: String, text: String): Uri? = try {
        val r = ctx.contentResolver
        val v = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name); put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/" + FOLDER); put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = r.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v)
        if (uri != null) {
            r.openOutputStream(uri)?.use { it.write(text.toByteArray(Charsets.UTF_8)) }
            r.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
        }
        uri
    } catch (e: Exception) { Health.log("opt", "export-failed", e.toString().take(120)); null }

    /** The share sheet with both files of the last run (saved first if they are not in Downloads yet). Null = nothing to share. */
    fun shareIntent(ctx: Context): Intent? {
        val p = prefs(ctx)
        val last = OptimizerStore.last(ctx) ?: return null
        if (p.getString("run", "") != last.runId) {
            val json = OptimizerStore.lastJson(ctx) ?: return null; val md = OptimizerStore.lastBrief(ctx) ?: return null
            save(ctx, last.runId, json, md)
        }
        val uris = listOfNotNull(p.getString("md", null), p.getString("json", null)).map { Uri.parse(it) }
        if (uris.isEmpty()) return null
        val send = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = "text/*"; putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris)); putExtra(Intent.EXTRA_SUBJECT, "Kestrel Auto-tune report ${last.runId}")
            putExtra(Intent.EXTRA_TEXT, "Kestrel Auto-tune report for AI review (read the .md first, the .json has every number)."); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(send, "Share the Auto-tune report").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
}
