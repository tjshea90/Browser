package app.kestrel.core.optimizer

/**
 * ATV2e (owner 2026-12-12: "Textureview looks better on this tablet, but it is probably better to use surfaceview but force opengl rendering"; B12): one measured case of the video lab: Kestrel's own player
 * plays a bundled clip ([clipFps] frames a second, 1280x720 H.264) with one picture path for a fixed window. [path] is what really drew (TextureView, SurfaceView or the own GL renderer on a SurfaceView).
 * Decoder numbers are Media3's DecoderCounters (deltas over the window); window numbers come from Android's FrameMetrics (frames the APP window drew and how many took longer than one or two 60 Hz frames:
 * a TextureView makes the window redraw for every film picture, a SurfaceView does not); [cpuPct] is the app's processor time in % of one core.
 */
class VideoLabRow(
    val clipFps: Int, val asked: String, val path: String, val seconds: Double, val rendered: Int, val dropped: Int, val skipped: Int, val maxConsecutiveDropped: Int,
    val windowFrames: Int, val windowLate17: Int, val windowLate33: Int, val cpuPct: Double, val note: String,
) {
    /** Pictures shown per second of the window. */
    val shownFps: Double get() = if (seconds > 0) rendered / seconds else 0.0
}

object VideoLabReport {
    private fun f1(x: Double) = String.format(java.util.Locale.US, "%.1f", x)

    fun markdown(rows: List<VideoLabRow>, skippedWhy: String = ""): String = buildString {
        append("Kestrel's own player, bundled 1280x720 H.264 clips (a synthetic test picture, looped), muted, each picture path measured for a fixed window after 2 s of settling. ")
        append("`shown/s` = pictures the decoder rendered per second; `dropped` = pictures the player dropped as too late; `window` = frames the app window itself drew (a TextureView redraws the window for every picture); ")
        append("`late>16.7` / `late>33` = window frames that took longer than one / two 60 Hz frames; `cpu` = app processor time in % of one core. Sharpness is NOT measured (a SurfaceView is scaled by the display hardware after any buffer the app can read).\n\n")
        if (skippedWhy.isNotEmpty()) append("Not run: ").append(Scrub.text(skippedWhy)).append("\n\n")
        if (rows.isEmpty()) return@buildString
        append("| clip | asked | drew with | shown/s | dropped | max in a row | skipped | window frames | late>16.7 | late>33 | cpu % | note |\n")
        append("| -: | :- | :- | -: | -: | -: | -: | -: | -: | -: | -: | :- |\n")
        for (r in rows) append("| ${r.clipFps} fps | ${r.asked} | ${r.path} | ${f1(r.shownFps)} | ${r.dropped} | ${r.maxConsecutiveDropped} | ${r.skipped} | ${r.windowFrames} | ${r.windowLate17} | ${r.windowLate33} | ${f1(r.cpuPct)} | ${Scrub.text(r.note).replace('|', '/')} |\n")
    }

    private fun js(x: String) = "\"" + Scrub.text(x).replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", " ") + "\""
    private fun num(d: Double) = if (d.isNaN() || d.isInfinite()) "null" else java.lang.Double.toString(d)

    /** The rows as a JSON array (the run's JSON carries it as `videoLab`). */
    fun json(rows: List<VideoLabRow>): String = rows.joinToString(",", "[", "]") { r ->
        "{\"clipFps\":${r.clipFps},\"asked\":${js(r.asked)},\"path\":${js(r.path)},\"seconds\":${num(r.seconds)},\"rendered\":${r.rendered},\"dropped\":${r.dropped},\"skipped\":${r.skipped},\"maxConsecutiveDropped\":${r.maxConsecutiveDropped}," +
            "\"windowFrames\":${r.windowFrames},\"windowLate17\":${r.windowLate17},\"windowLate33\":${r.windowLate33},\"cpuPct\":${num(r.cpuPct)},\"shownFps\":${num(r.shownFps)},\"note\":${js(r.note)}}"
    }
}
