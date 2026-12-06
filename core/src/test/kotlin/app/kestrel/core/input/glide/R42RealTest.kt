package app.kestrel.core.input.glide

import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.Callable
import java.util.concurrent.Executors

/**
 * R42 (owner 2026-12-01: "it predicts rare strange words that make no sense, for example i just typed the word in and it typed iv"): REAL swipes through the whole shipped pipeline (decoder, trained shape network,
 * CommonGuard) and a count of which RARE words come out first, by length, and for which meant word. Skipped unless REAL_SWIPES=1 and R42_REAL=1. REAL_SWIPES_FILE picks the slice (default build/real-swipes-A.jsonl);
 * R42_FILES=a.jsonl,b.jsonl runs several slices. Never prints a swipe; the data stays in core/build.
 */
class R42RealTest {
    private val keys = GlideEval.keysFor()
    private val lex = GlideEval.loadLexicon()
    private val ev = RealSwipeEval()

    private class Ctx(val dec: GlideDecoder, val resc: ShapeRescorer)
    class Row(val word: String, val key: String, val c: List<GlideCandidate>, val prev: String?, val idx: Int = 0)

    private fun ln(text: String): Float { val id = lex.idOf(text); return if (id < 0) -20f else lex.logProb(id) }

    /** The shipped answer for every swipe of [files]: up to five guesses each. */
    fun run(files: List<File>, lexicon: BinaryLexicon = lex, params: GlideParams = GlideParams.forPitchDp(keys.pitchDp), withNet: Boolean = true, guard: Boolean = true): List<Row> {
        val weights = File("../ime/src/main/assets/glide/swipe_encoder.bin").readBytes()
        val threads = (System.getenv("REAL_THREADS")?.toIntOrNull() ?: Runtime.getRuntime().availableProcessors()).coerceAtLeast(1)
        val pool = Executors.newFixedThreadPool(threads)
        val local = ThreadLocal.withInitial { Ctx(GlideDecoder(keys, params), ShapeRescorer(ShapeNet.load(weights), keys)) }
        val rows = ArrayList<Row>()
        for (f in files) {
            val sw = RealSwipe.read(f, System.getenv("REAL_SWIPES_N")?.toIntOrNull() ?: Int.MAX_VALUE)
            val fit = ev.calibrate(sw); val its = ev.items(sw, fit)
            val base = rows.size + 1000000 * files.indexOf(f)
            val jobs = its.mapIndexed { ii, item -> pool.submit(Callable<Row?> {
                val c = local.get()
                val cs = c.dec.decode(item.xs, item.ys, item.xs.size, listOf(lexicon), item.prev, 40, item.prev2)
                if (cs.isEmpty()) return@Callable null
                var out = if (withNet && item.ts.size >= item.xs.size) (c.resc.rescore(item.xs, item.ys, item.ts, item.xs.size, cs).candidates) else cs
                if (guard) out = CommonGuard.apply(out)
                Row(item.word, item.key, out.take(5), item.prev, base + ii)
            }) }
            rows.addAll(jobs.mapNotNull { it.get() })
        }
        pool.shutdown()
        return rows
    }

    /** The slices to use: build/real-swipes-A.jsonl (offset 0) and -B (offset 150 MB, other donors), fetched when missing (40 MB each). R42_FILES=A,B picks them. */
    fun fetched(): List<File> {
        val want = (System.getenv("R42_FILES") ?: "A").split(',').map { it.trim() }
        return want.map { w ->
            val f = File("build/real-swipes-$w.jsonl")
            if (!f.exists()) println("R42REAL fetched ${RealSwipe.fetch(RealSwipe.DEV_URL, 40_000_000L, f, if (w == "B") 150_000_000L else if (w == "C") 300_000_000L else 0L)} bytes for slice $w")
            f
        }
    }

    private fun ok(c: GlideCandidate, r: Row) = String(GlideLetters.keyOf(c.text)) == r.key

    @Test fun rareFirstChoices() {
        assumeTrue("set REAL_SWIPES=1 R42_REAL=1", System.getenv("REAL_SWIPES") == "1" && System.getenv("R42_REAL") == "1")
        val files = fetched()
        val rows = run(files)
        println("R42REAL ${rows.size} swipes, first ${"%.2f".format(100.0 * rows.count { ok(it.c[0], it) } / rows.size)}% top3 ${"%.2f".format(100.0 * rows.count { r -> r.c.take(3).any { ok(it, r) } } / rows.size)}%")
        // first choices that are rare in the shipped list while the meant word is not
        for (floor in listOf(-11f, -12.5f)) {
            val wrongRare = rows.filter { r -> !ok(r.c[0], r) && ln(r.c[0].text) < floor && ln(r.word) >= floor }
            println("R42REAL wrong first choices rarer than ln $floor with a commoner word meant: ${wrongRare.size} of ${rows.size} (%.2f%%)".format(100.0 * wrongRare.size / rows.size))
            for (len in listOf(2, 3, 4)) { val l = wrongRare.filter { GlideLetters.keyOf(it.c[0].text).size == len }; println("R42REAL   of them ${len}-letter words: ${l.size}: " + l.take(12).joinToString { "${it.word}->${it.c[0].text}(%.1f)".format(ln(it.c[0].text)) }) }
            val bigger = wrongRare.filter { GlideLetters.keyOf(it.c[0].text).size >= 5 }
            println("R42REAL   of them 5+ letters: ${bigger.size}: " + bigger.take(12).joinToString { "${it.word}->${it.c[0].text}(%.1f)".format(ln(it.c[0].text)) })
        }
        // two-letter targets: what do they become
        val short = rows.filter { GlideLetters.keyOf(it.word).size == 2 }
        println("R42REAL two-letter targets: ${short.size}, first right ${"%.1f".format(100.0 * short.count { ok(it.c[0], it) } / short.size)}%")
        val conf = HashMap<String, Int>()
        for (r in short) if (!ok(r.c[0], r)) conf.merge("${r.word}->${r.c[0].text}", 1) { a, b -> a + b }
        println("R42REAL   wrong: " + conf.entries.sortedByDescending { it.value }.take(40).joinToString { "${it.key}:${it.value}" })
        // every first choice of 2 letters that is below ln -11 (whatever was meant)
        val tiny = rows.filter { GlideLetters.keyOf(it.c[0].text).size == 2 && ln(it.c[0].text) < -11f }
        println("R42REAL first choices that are 2-letter words below ln -11: ${tiny.size}: " + tiny.joinToString { "${it.word}->${it.c[0].text}" })
        // how rare is rare among all first choices: histogram
        val bins = intArrayOf(0, 0, 0, 0, 0, 0)
        for (r in rows) { val x = ln(r.c[0].text); bins[if (x >= -6) 0 else if (x >= -8) 1 else if (x >= -10) 2 else if (x >= -12) 3 else if (x >= -14) 4 else 5]++ }
        println("R42REAL first choice by ln: >=-6 ${bins[0]} | -6..-8 ${bins[1]} | -8..-10 ${bins[2]} | -10..-12 ${bins[3]} | -12..-14 ${bins[4]} | < -14 ${bins[5]}")
    }

    /** R42: how often is a RARE first choice right, by word length and by how rare; and the full candidate lines of the wrong rare ones (scores, prior, fit) so the cause can be read. */
    @Test fun precisionOfRareFirsts() {
        assumeTrue("set REAL_SWIPES=1 R42_REAL=1", System.getenv("REAL_SWIPES") == "1" && System.getenv("R42_REAL") == "1")
        val rows = run(fetched())
        val bands = listOf(-9f to -10.5f, -10.5f to -12f, -12f to -13.5f, -13.5f to -30f)
        for ((name, lens) in listOf("2 letters" to 2..2, "3 letters" to 3..3, "4 letters" to 4..4, "5+ letters" to 5..30)) {
            val sb = StringBuilder("R42PREC $name:")
            for ((hi, lo) in bands) {
                val rs = rows.filter { r -> GlideLetters.keyOf(r.c[0].text).size in lens && ln(r.c[0].text) <= hi && ln(r.c[0].text) > lo }
                val right = rs.count { ok(it.c[0], it) }
                sb.append("  ln ${hi}..${lo}: n=${rs.size} right=${right} (${if (rs.isEmpty()) "-" else "%.0f".format(100.0 * right / rs.size)}%%)")
            }
            println(sb)
        }
        // the candidate lines of the wrong first choices below -11 whose meant word is everyday (> -9) and 2-3 letters long
        var shown = 0
        for (r in rows) {
            val f = r.c[0]
            if (ok(f, r) || ln(f.text) >= -11f || ln(r.word) < -9f || GlideLetters.keyOf(f.text).size > 3) continue
            if (shown++ >= 40) break
            println("R42DUMP meant=${r.word}(%.1f) prev=${r.prev}  ".format(ln(r.word)) + r.c.joinToString(" | ") { "${it.text} sc=%.2f pri=%.1f fit=%.2f".format(it.score, it.prior, it.perLetter) })
        }
    }

    /** R42: the two real swipes whose first choice was "iv" (meant: in / on): where did the finger go down, where did it lift, what does each word cost on that path. */
    @Test fun whyIv() {
        assumeTrue("set REAL_SWIPES=1 R42_REAL=1", System.getenv("REAL_SWIPES") == "1" && System.getenv("R42_REAL") == "1")
        val dec = GlideDecoder(keys, GlideParams.forPitchDp(keys.pitchDp))
        fun nearest(x: Float, y: Float): String { var b = 0; var bd = Float.MAX_VALUE; for (k in 0 until 26) { val d = (x - keys.cx[k]) * (x - keys.cx[k]) + (y - keys.cy[k]) * (y - keys.cy[k]); if (d < bd) { bd = d; b = k } }; return "${'a' + b}(%.2f pitch)".format(Math.sqrt(bd.toDouble()) / keys.pitch) }
        var found = 0
        for (f in fetched()) {
            val sw = RealSwipe.read(f); val fit = ev.calibrate(sw)
            for (item in ev.items(sw, fit)) {
                if (item.word != "in" && item.word != "on") continue
                val cs = dec.decode(item.xs, item.ys, item.xs.size, listOf(lex), item.prev, 40)
                if (cs.isEmpty() || cs[0].text != "iv") continue
                found++
                println("R42IV meant=${item.word} prev=${item.prev} points=${item.xs.size} start=${nearest(item.xs.first(), item.ys.first())} end=${nearest(item.xs.last(), item.ys.last())} relaxed=${dec.lastRelaxed} lm=%.2f".format(dec.lastLm))
                println("R42IV   candidates: " + cs.take(6).joinToString(" | ") { "${it.text} sc=%.2f cost=%.2f pri=%.1f".format(it.score, it.cost, it.prior) })
                val strict = dec.decode(item.xs, item.ys, item.xs.size, listOf(lex), item.prev, 40, relax = false)
                println("R42IV   strict pass found ${strict.size}: " + strict.take(5).joinToString { it.text })
                for (w in listOf("in", "on", "iv")) { val id = lex.idOf(w); println("R42IV   $w: " + dec.debugTrace(lex, id) + "  cost=%.2f".format(dec.debugCost(lex, id))) }
                val xs = item.xs; val ys = item.ys
                println("R42IV   path (pitch units from the first point): " + (0 until xs.size step maxOf(1, xs.size / 8)).joinToString { "(%.1f,%.1f)".format((xs[it] - xs[0]) / keys.pitch, (ys[it] - ys[0]) / keys.pitch) })
            }
        }
        println("R42IV swipes with first choice iv: $found")
    }

    /** R42: [name] variants of the decoder on the same real swipes: first / top-3 (all words and everyday words), glides changed against the shipped decoder (mended / spoiled), rare wrong firsts, time. */
    @Test fun compareVariants() {
        assumeTrue("set REAL_SWIPES=1 R42_REAL=1", System.getenv("REAL_SWIPES") == "1" && System.getenv("R42_REAL") == "1")
        val files = fetched()
        val top = (0 until lex.size).sortedByDescending { lex.logProb(it) }.take(5000).map { lex.text(it) }.toHashSet()
        // R42_VARIANTS = comma list of rescueBelow values ("1" = off); the first is the baseline the others are compared with
        val wanted = (System.getenv("R42_VARIANTS") ?: "1,-12.5,-11,-9.5").split(',').map { it.trim() }
        val pitch = keys.pitchDp
        var base: Map<Int, Row>? = null
        for (spec in wanted) {
            // a spec is "rescue" (a number) or "key=value;key=value" with keys rescue, uni (1 = rareByUnigram), lmMin, lmMax, rareW, rareFloor
            val kv = if (spec.contains('=')) spec.split(';').associate { it.substringBefore('=') to it.substringAfter('=').toFloat() } else mapOf("rescue" to spec.toFloat())
            val r = kv["rescue"] ?: -11f
            val t0 = System.nanoTime()
            val rows = run(files, params = GlideParams.forPitchDp(pitch, rescueBelow = if (r > 0f) -100f else r, rareByUnigram = (kv["uni"] ?: 0f) > 0f, lmMin = kv["lmMin"] ?: 0.45f, lmMax = kv["lmMax"] ?: 1.2f, rareW = kv["rareW"] ?: 1.0f, rareFloor = kv["rareFloor"] ?: Rarity.FLOOR))
            val secs = (System.nanoTime() - t0) / 1e9
            val everyday = rows.filter { it.word in top }
            fun pct(n: Int, d: Int) = if (d == 0) 0.0 else 100.0 * n / d
            val wrongRare11 = rows.count { !ok(it.c[0], it) && ln(it.c[0].text) < -11f && ln(it.word) >= -11f }
            val wrongRare125 = rows.count { !ok(it.c[0], it) && ln(it.c[0].text) < -12.5f && ln(it.word) >= -12.5f }
            var mended = 0; var spoiled = 0; var changed = 0
            val b = base
            if (b != null) for (x in rows) { val y = b[x.idx] ?: continue; if (y.c[0].text != x.c[0].text) { changed++; if (ok(x.c[0], x) && !ok(y.c[0], y)) mended++ else if (!ok(x.c[0], x) && ok(y.c[0], y)) spoiled++ } }
            println("R42VAR rescueBelow=${if (r > 0f) "off" else r.toString()}: n=${rows.size} first %.2f%% top3 %.2f%% | everyday n=${everyday.size} first %.2f%% top3 %.2f%% | wrong rare first (<-11) $wrongRare11 (<-12.5) $wrongRare125 | vs shipped: changed $changed mended $mended spoiled $spoiled | %.0f s".format(
                pct(rows.count { ok(it.c[0], it) }, rows.size), pct(rows.count { x -> x.c.take(3).any { ok(it, x) } }, rows.size),
                pct(everyday.count { ok(it.c[0], it) }, everyday.size), pct(everyday.count { x -> x.c.take(3).any { ok(it, x) } }, everyday.size), secs))
            System.getenv("R42_DUMPWRONG")?.let { f -> java.io.File(f).writeText(rows.filter { !ok(it.c[0], it) && ln(it.c[0].text) < -12.5f && ln(it.word) >= -12.5f }.joinToString("\n") { "${it.idx}\t${it.word}\t${it.c[0].text}\t%.1f\t%.1f\t${it.prev}".format(ln(it.c[0].text), ln(it.word)) }) }
            if (base == null) base = rows.associateBy { it.idx }
        }
    }

    /** R42: [CommonGuard] gap / margin grid on the pipeline WITH a chosen rescue level (R42_RESCUE, default -11), for all words and everyday words: how many first choices flip, mended and spoiled. */
    @Test fun guardGrid() {
        assumeTrue("set REAL_SWIPES=1 R42_REAL=1", System.getenv("REAL_SWIPES") == "1" && System.getenv("R42_REAL") == "1")
        val rescue = System.getenv("R42_RESCUE")?.toFloat() ?: -11f
        val rows = run(fetched(), params = GlideParams.forPitchDp(keys.pitchDp, rescueBelow = rescue), guard = false)
        val top = (0 until lex.size).sortedByDescending { lex.logProb(it) }.take(5000).map { lex.text(it) }.toHashSet()
        println("R42GRID rescue=$rescue n=${rows.size} unguarded first %.2f%%".format(100.0 * rows.count { ok(it.c[0], it) } / rows.size))
        for (scope in listOf("all", "everyday")) {
            val rs = if (scope == "all") rows else rows.filter { it.word in top }
            println("R42GRID $scope n=${rs.size} unguarded first %.2f%% top3 %.2f%%".format(100.0 * rs.count { ok(it.c[0], it) } / rs.size, 100.0 * rs.count { r -> r.c.take(3).any { ok(it, r) } } / rs.size))
            for (g in listOf(3f, 4f, 5f, 6f, 8f)) {
                val line = StringBuilder("R42GRID $scope G=$g:")
                for (m in listOf(2f, 3f, 5f, 8f, 12f)) {
                    var mended = 0; var spoiled = 0; var flips = 0
                    for (r in rs) { val g2 = CommonGuard.apply(r.c, g, m); if (g2[0] !== r.c[0]) { flips++; if (ok(g2[0], r)) { if (!ok(r.c[0], r)) mended++ } else if (ok(r.c[0], r)) spoiled++ } }
                    line.append("  M=$m flips=$flips +$mended -$spoiled (net ${mended - spoiled})")
                }
                println(line)
            }
        }
    }
}
