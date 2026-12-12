package app.kestrel.core.optimizer

import kotlin.math.ln

/**
 * OPT1 (research/OPTIMIZER.md): the numbers the benchmark pages and the runner report, and how much each one counts.
 * A metric is `higherIsBetter` (frames a second) or lower is better (milliseconds). [eps] keeps a ratio defined when a value is near zero (late frames: 0 %).
 */
class Metric(val id: String, val label: String, val unit: String, val higherIsBetter: Boolean, val weight: Double, val eps: Double = 1.0) {
    /** The change from [base] to [now] as a signed log ratio: positive = better, whichever direction the metric runs. */
    fun gain(base: Double, now: Double): Double = if (higherIsBetter) ln((now + eps) / (base + eps)) else ln((base + eps) / (now + eps))
}

/** What the owner said matters most (the question before a run). Shifts the weights; the guards never move. */
enum class Priority(val label: String) {
    BALANCED("A bit of everything"), LOADING("Pages loading fast"), SMOOTH("Smooth scrolling, typing and animation"), BATTERY("Battery and heat");
}

object Metrics {
    const val SCRIPT = "script_ms"; const val LAYOUT = "layout_ms"; const val FPS_CSS = "fps_css"; const val FPS_BLUR = "fps_blur"; const val FPS_CLIPS = "fps_clips"
    const val LATE = "late_pct"; const val SCROLL = "scroll_gap_p95"; const val INPUT = "input_p95"; const val START = "start_ms"; const val CPU = "cpu_ms"
    /** Guards: never scored, only compared. */
    const val COMPAT = "compat_pass"; const val MEM = "mem_mb"; const val GL = "gl_ok"

    private fun m(id: String, label: String, unit: String, higher: Boolean, w: Double) = Metric(id, label, unit, higher, w)

    /**
     * The scored metrics with the BALANCED weights (they sum to 1.0). Catalog 4 (ATV3d, research/AUTOTUNE_V3_VERIFICATION.md): picked from the null pairs of the first Standard run (15 pairs). The old
     * score's null-pair spread was 2.73 %, so 4 starts could never prove a 2 % gain; this one's is 0.95 % on the same starts. Out of the score (still recorded, see [observed]): the gradient/blur fps and the
     * scroll hitches (pinned at the ~66 Hz panel / at 17 ms in every start: no signal), the animation fps (two modes, 44 and 65, in baseline and tested starts alike) and late frames (0.2-1.2 %, the
     * noisiest ratio). In: the heavy-web-app, cache, Back and capacity pages (so every start now runs them).
     */
    val balanced: List<Metric> = listOf(
        m(SCRIPT, "Script speed", "ms", false, 0.14), m(LAYOUT, "Page layout", "ms", false, 0.10),
        m(APP_LOAD, "Heavy web app: module graph load", "ms", false, 0.14), m(APP_RENDER, "Heavy web app: long transcript build", "ms", false, 0.07),
        m(APP_TYPE, "Heavy web app: typing wait", "ms", false, 0.08), m(INPUT, "Typing and tap wait", "ms", false, 0.08),
        m(FPS_CLIPS, "Looping clips smoothness (1 of 8 clips plays: the clip limiter)", "fps", true, 0.10), m(RAMP_64, "Capacity: 64 animated tiles", "fps", true, 0.08),
        m(START, "Start of the engine and first page", "ms", false, 0.03), m(CPU, "Processor time used", "ms", false, 0.08),
        m(CACHE_WARM, "Cache: 20 resources warm", "ms", false, 0.04), m(CACHE_304, "Cache: revalidated (304)", "ms", false, 0.03), m(BF_BACK, "Back: time to the page shown again", "ms", false, 0.03),
    )

    private val boost = mapOf(
        Priority.BALANCED to emptyMap<String, Double>(),
        Priority.LOADING to mapOf(SCRIPT to 2.0, LAYOUT to 2.0, APP_LOAD to 2.0, START to 3.0, CACHE_WARM to 2.0, CACHE_304 to 2.0, BF_BACK to 2.0, FPS_CLIPS to 0.5, RAMP_64 to 0.5),
        Priority.SMOOTH to mapOf(FPS_CLIPS to 1.6, RAMP_64 to 1.6, INPUT to 2.0, APP_TYPE to 2.0, APP_RENDER to 1.4, START to 0.5),
        Priority.BATTERY to mapOf(CPU to 6.0, FPS_CLIPS to 0.6, RAMP_64 to 0.6),
    )

    /** The metrics for a priority, weights scaled so they still sum to 1.0. */
    fun forPriority(p: Priority): List<Metric> {
        val b = boost[p].orEmpty()
        val raw = balanced.map { it to it.weight * (b[it.id] ?: 1.0) }
        val sum = raw.sumOf { it.second }
        return raw.map { (m, w) -> Metric(m.id, m.label, m.unit, m.higherIsBetter, w / sum, m.eps) }
    }

    fun byId(list: List<Metric>): Map<String, Metric> = list.associateBy { it.id }

    // ATV2d (B10): the daily-browsing pages, recorded with weight 0 in alpha155. ATV3d (catalog 4) moved app_load, app_render, app_type_p95, cache_warm, cache_304, bf_back and ramp_fps_64 into [balanced]
    // after the first Standard run measured their noise; [observed] keeps the rest (and the four suite metrics that left the score), shown with their paired effect per setting, never deciding anything.
    const val APP_LOAD = "app_load_ms"; const val APP_RENDER = "app_render_ms"; const val APP_TYPE = "app_type_p95"; const val STREAM_LATE = "stream_late_pct"
    const val CACHE_COLD = "cache_cold_ms"; const val CACHE_WARM = "cache_warm_ms"; const val CACHE_304 = "cache_304_ms"; const val BF_OK = "bf_ok"; const val BF_BACK = "bf_back_ms"
    const val FEED_DECODE = "feed_decode_ms"; const val FEED_GAP = "feed_gap_p95"; const val RAMP_CAP = "ramp_cap"; const val RAMP_64 = "ramp_fps_64"

    val observed: List<Metric> = listOf(
        Metric(FPS_CSS, "Animation smoothness (two modes: 44 or 65 fps)", "fps", true, 0.0), Metric(FPS_BLUR, "Gradient and blur smoothness (pinned at the panel)", "fps", true, 0.0),
        Metric(LATE, "Late frames", "%", false, 0.0), Metric(SCROLL, "Scrolling hitches (17 ms in every start)", "ms", false, 0.0),
        Metric(STREAM_LATE, "Heavy web app: late frames while text streams", "%", false, 0.0), Metric(CACHE_COLD, "Cache: 20 resources cold", "ms", false, 0.0),
        Metric(BF_OK, "Back: page restored whole (1) or loaded again (0)", "", true, 0.0, eps = 0.1),
        Metric(FEED_DECODE, "Image feed: first screenful decoded", "ms", false, 0.0), Metric(FEED_GAP, "Image feed: frame gaps while scrolling (p95)", "ms", false, 0.0),
        Metric(RAMP_CAP, "Capacity: animated tiles still at 50 fps", "tiles", true, 0.0),
    )
}
