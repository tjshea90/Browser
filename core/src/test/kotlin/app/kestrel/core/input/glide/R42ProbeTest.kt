package app.kestrel.core.input.glide

import org.junit.Test
import java.util.Random

/**
 * R42 probe (owner 2026-12-01: "i just typed the word in and it typed iv"). Prints what the SHIPPED list says about "iv" and its neighbours and how often a simulated glide of "in" turns into "iv".
 * Only runs with R42_PROBE=1 (so the normal suite stays fast):  R42_PROBE=1 ./gradlew --no-build-cache :core:cleanTest :core:test --tests '*R42ProbeTest*' -i
 */
class R42ProbeTest {
    private val on = System.getenv("R42_PROBE") == "1"
    private val lex by lazy { GlideEval.loadLexicon() }
    private fun ln(w: String): Float { val id = lex.idOf(w); return if (id < 0) Float.NaN else lex.logProb(id) }

    @Test fun whatTheListSaysAboutIv() {
        if (!on) return
        val words = listOf("in", "iv", "on", "is", "if", "it", "id", "ii", "vi", "ix", "xi", "um", "mm", "ck")
        println("R42 unigram ln: " + words.joinToString { "$it=%.2f".format(ln(it)) })
        val inId = lex.idOf("in"); val ivId = lex.idOf("iv")
        val rows = ArrayList<Triple<String, Float, Float>>()
        for (a in 0 until lex.size) {
            val pv = lex.bigramLogProb(a, ivId)
            if (!pv.isNaN()) rows.add(Triple(lex.text(a), pv, lex.bigramLogProb(a, inId)))
        }
        println("R42 words that list 'iv' as a follower: ${rows.size}")
        for (r in rows.sortedByDescending { it.second }.take(40)) println("R42   ${r.first.padEnd(14)} ln P(iv|w)=%.2f  ln P(in|w)=%.2f  ln w=%.2f  followers=${lex.successors(lex.idOf(r.first)).size}".format(r.second, r.third, ln(r.first)))
        // all two-letter words, by weight: the rare ones are the suspects
        val two = (0 until lex.size).filter { lex.length(it) == 2 && lex.text(it).all { c -> c in 'a'..'z' } }.sortedBy { lex.logProb(it) }
        println("R42 two-letter words in the list: ${two.size}; rarest 60: " + two.take(60).joinToString { "${lex.text(it)}(%.1f)".format(lex.logProb(it)) })
    }

    @Test fun inBecomesIvInSimulatedGlides() {
        if (!on) return
        val keys = GlideEval.keysFor(); val ivId = lex.idOf("iv")
        val prevs = ArrayList<String?>(); prevs.add(null)
        val withIv = (0 until lex.size).filter { !lex.bigramLogProb(it, ivId).isNaN() }.sortedByDescending { lex.logProb(it) }.take(12).map { lex.text(it) }
        prevs.addAll(withIv)
        prevs.addAll(listOf("part", "the", "to", "was", "back", "and", "i", "is"))
        for (noise in listOf(SimNoise.NORMAL, SimNoise.SLOPPY)) for (prev in prevs.distinct()) {
            val sim = GestureSim(keys, Random(7)); val dec = GlideDecoder(keys)
            var n = 0; var first = 0; var iv = 0; val others = HashMap<String, Int>()
            repeat(400) {
                val p = sim.path("in", noise) ?: return@repeat
                val c = dec.decode(p.xs, p.ys, p.xs.size, listOf(lex), prev, 3)
                n++; val t = c.firstOrNull()?.text
                if (t == "in") first++ else if (t != null) others.merge(t, 1) { a, b -> a + b }
                if (t == "iv") iv++
            }
            println("R42 glide 'in' after ${prev ?: "(nothing)"} ${noise.name}: n=$n right=$first iv=$iv others=" + others.entries.sortedByDescending { it.value }.take(6).joinToString { "${it.key}:${it.value}" })
        }
    }

    @Test fun ivAsAFirstWord() {
        if (!on) return
        val ivId = lex.idOf("iv"); val inId = lex.idOf("in")
        val sIv = lex.successors(ivId)
        println("R42 'iv' lists ${sIv.size} followers: " + sIv.take(30).joinToString { "${lex.text(it)}(%.2f)".format(lex.bigramLogProb(ivId, it)) })
        val sIn = lex.successors(inId)
        println("R42 'in' lists ${sIn.size} followers")
        // the next words for which a revision in -> iv would have looked better than the word on screen (the alpha17 rule: no weight at all)
        val rows = ArrayList<String>()
        for (n in sIv) {
            val pIv = lex.bigramLogProb(ivId, n); val pIn = lex.bigramLogProb(inId, n)
            rows.add("${lex.text(n)}: ln P(next|iv)=%.2f  ln P(next|in)=%.2f  gain for iv=%.2f".format(pIv, pIn, (if (pIn.isNaN()) Float.NaN else pIv - pIn)))
        }
        for (r in rows.take(40)) println("R42   $r")
        // how many words have a listed follower list of 1..3 words, and what their pair weights look like
        var one = 0; var few = 0; var total = 0; var strong = 0
        for (a in 0 until lex.size) { val s = lex.successors(a); if (s.isEmpty()) continue; total++; if (s.size == 1) one++ ; if (s.size <= 3) few++ ; if (s.size <= 3 && s.any { lex.bigramLogProb(a, it) > -0.7f }) strong++ }
        println("R42 words with listed followers: $total; exactly one follower: $one; at most three: $few; of those with a pair above ln -0.7 (50%): $strong")
        val ranks = (0 until lex.size).filter { lex.successors(it).isNotEmpty() }.sortedBy { lex.logProb(it) }
        fun band(lo: Float, hi: Float): String { val ws = ranks.filter { lex.logProb(it) in lo..hi }; if (ws.isEmpty()) return "none"; val sz = ws.map { lex.successors(it).size }.sorted(); return "n=${ws.size} median followers ${sz[sz.size/2]}, share with 1 follower %.0f%%".format(100.0 * sz.count { it == 1 } / sz.size) }
        println("R42 followers by the first word's weight: ln<-14: ${band(-30f,-14f)} | -14..-12: ${band(-14f,-12f)} | -12..-10: ${band(-12f,-10f)} | -10..-8: ${band(-10f,-8f)} | -8..-6: ${band(-8f,-6f)} | > -6: ${band(-6f,0f)}")
    }

    @Test fun endBetweenNAndV() {
        if (!on) return
        val keys = GlideEval.keysFor(564f, 272f)       // the owner's tablet in portrait
        val k = { c: Char -> c - 'a' }
        val off = GlideDecoder(keys, GlideParams.forPitchDp(keys.pitchDp)); val on = GlideDecoder(keys, GlideParams.forPitchDp(keys.pitchDp, rescueBelow = -11f))
        for (word in listOf("in" to 'n', "on" to 'n', "as" to 's')) for (f in 0..8) {
            val a = word.first[0]; val b = word.second
            val ax = keys.cx[k(a)]; val ay = keys.cy[k(a)]
            // the finger goes from key a towards the key two keys further along the bottom row (v for n, d for s) and lifts [f]/8 of the way from the right key to that one
            val bx0 = keys.cx[k(b)]; val by0 = keys.cy[k(b)]
            val farX = if (b == 'n') keys.cx[k('v')] else keys.cx[k('d')]; val farY = if (b == 'n') keys.cy[k('v')] else keys.cy[k('d')]
            val ex = bx0 + (farX - bx0) * f / 8f; val ey = by0 + (farY - by0) * f / 8f
            val xs = FloatArray(24) { ax + (ex - ax) * it / 23f }; val ys = FloatArray(24) { ay + (ey - ay) * it / 23f }
            val a0 = off.decode(xs, ys, 24, listOf(lex), null, 5); val a1 = on.decode(xs, ys, 24, listOf(lex), null, 5)
            println("R42END ${word.first} lift ${f}/8 of the way to the far key: shipped -> ${a0.take(3).joinToString { "${it.text}(%.1f)".format(it.score) }} | rescue -> ${a1.take(3).joinToString { "${it.text}(%.1f)".format(it.score) }} rescued=${on.lastRescued}")
        }
    }

    @Test fun scanForRescueCases() {
        if (!on) return
        for ((label, pitchW, pitchH) in listOf(Triple("phone 292x161", 292f, 161f), Triple("tablet 564x272", 564f, 272f))) {
            val keys = GlideEval.keysFor(pitchW, pitchH)
            val off = GlideDecoder(keys, GlideParams.forPitchDp(keys.pitchDp, rescueBelow = -100f)); val on = GlideDecoder(keys, GlideParams.forPitchDp(keys.pitchDp, rescueBelow = -11f))
            var shown = 0; var cases = 0; var mended = 0; var spoiled = 0
            val words = listOf("in", "on", "as", "is", "it", "of", "to", "at", "be", "by", "he", "we", "me", "my", "so", "up", "do", "go", "no", "or", "if", "an", "and", "the", "for", "but", "was", "his", "can", "not", "you")
            for (w in words) {
                val k0 = w[0] - 'a'; val k1 = w.last() - 'a'
                for (dxi in -10..10) for (dyi in -6..6) {
                    val ex = keys.cx[k1] + dxi * 0.25f * keys.pitch; val ey = keys.cy[k1] + dyi * 0.25f * keys.pitch
                    val xs = FloatArray(24); val ys = FloatArray(24)
                    // through the middle letters too, so longer words get their shape: straight pieces key to key, the last piece ends at (ex, ey)
                    val pts = ArrayList<Pair<Float, Float>>(); for (ci in 0 until w.length - 1) pts.add(keys.cx[w[ci] - 'a'] to keys.cy[w[ci] - 'a']); pts.add(ex to ey)
                    for (i in 0 until 24) { val t = i / 23f * (pts.size - 1); val a = t.toInt().coerceAtMost(pts.size - 2); val f = t - a; xs[i] = pts[a].first + (pts[a + 1].first - pts[a].first) * f; ys[i] = pts[a].second + (pts[a + 1].second - pts[a].second) * f }
                    val a0 = off.decode(xs, ys, 24, listOf(lex), null, 5); val a1 = on.decode(xs, ys, 24, listOf(lex), null, 5)
                    if (a0.isEmpty() || a1.isEmpty() || a0[0].text == a1[0].text) continue
                    cases++; if (a1[0].text == w && a0[0].text != w) mended++ else if (a0[0].text == w && a1[0].text != w) spoiled++
                    if (shown < 6 && a1[0].text == w) { shown++; println("R42SCAN $label meant=$w end offset (${dxi * 0.25f},${dyi * 0.25f}) pitches: strict -> ${a0.take(3).joinToString { "${it.text}(%.1f,pri %.1f)".format(it.score, it.prior) }} | rescue -> ${a1.take(3).joinToString { "${it.text}(%.1f)".format(it.score) }}") }
                }
            }
            println("R42SCAN $label: grid points where the rescue changed the first word: $cases, mended $mended, spoiled $spoiled")
        }
    }

    /** R42-5: what a candidate list costs to hold: file size, read time and the heap it keeps (R42_KLX=<file>, R42_PROBE=1). The tablet has 2 GB of RAM and no largeHeap: the file may be big, the heap must stay small. */
    @Test fun loadCostOfACandidateList() {
        if (!on) return
        val path = System.getenv("R42_KLX") ?: return
        val bytes = java.io.File(path).readBytes()
        fun used(): Long { repeat(3) { System.gc() }; val r = Runtime.getRuntime(); return r.totalMemory() - r.freeMemory() }
        val before = used()
        var best = Long.MAX_VALUE; var held: BinaryLexicon? = null
        repeat(5) { val t0 = System.nanoTime(); held = LexiconFile.read(bytes); best = minOf(best, System.nanoTime() - t0) }
        val l = held!!
        // the file bytes themselves are not kept by the app once read (the asset stream is closed), so count only what the lexicon holds
        val keep = used() - before - bytes.size
        println("R42LOAD ${java.io.File(path).name}: file %.2f MB, words ${l.size}, pairs ${l.bigramCount}, read %.0f ms (best of 5, desktop JVM), heap held about %.1f MB".format(bytes.size / 1e6, best / 1e6, keep / 1e6))
    }

    /**
     * R42-5: how likely does THIS list make each word of the everyday sentences ([EvalCorpus], hand-written, no licence), given the one or two words before it: the strip's own score ([Suggester.contextLogP], no personal model).
     * R42_PROBE=1 R42_DUMP=<file prefix>; the list is the shipped one or GLIDE_KLX. Writes <prefix>.sentences (one per line) and <prefix>.ours.tsv (sentence, position, word, ln p; -30 = not in the list).
     */
    @Test fun dumpEvalLogProbs() {
        if (!on) return
        val prefix = System.getenv("R42_DUMP") ?: return
        val sentences = EvalCorpus.sentences
        java.io.File("$prefix.sentences").writeText(sentences.joinToString("\n") { it.joinToString(" ") } + "\n")
        val sb = StringBuilder()
        for ((si, s) in sentences.withIndex()) for ((i, w) in s.withIndex()) {
            val prev = if (i >= 1) s[i - 1] else null; val prev2 = if (i >= 2) s[i - 2] else null
            sb.append("$si\t$i\t$w\t%.4f\n".format(Suggester.contextLogP(lex, null, w, prev, prev2)))
        }
        java.io.File("$prefix.ours.tsv").writeText(sb.toString())
        println("R42DUMP wrote ${sentences.size} sentences, ${sentences.sumOf { it.size }} words to $prefix")
    }

    /** R42-5: the context model file on the everyday sentences (R42_PROBE=1 R42_KLM=<en.klm>): mean ln p per word at position 2 or later for the words both the list and the model know. The Python check says about -3.93. */
    @Test fun contextModelOnEverydaySentences() {
        if (!on) return
        val path = System.getenv("R42_KLM") ?: return
        val m = java.io.FileInputStream(path).use { ContextModelFile.read(it, lex.size) } ?: error("the model does not fit this list")
        var sum = 0.0; var n = 0; var sumOurs = 0.0
        for (s in EvalCorpus.sentences) for ((i, w) in s.withIndex()) {
            if (i < 1) continue
            val id = lex.idOf(w).takeIf { it >= 0 && lex.text(it) == w } ?: continue
            if (!m.known(id)) continue
            val prev = lex.idOf(s[i - 1]).takeIf { it >= 0 && lex.text(it) == s[i - 1] } ?: -1
            val prev2 = if (i >= 2) (lex.idOf(s[i - 2]).takeIf { it >= 0 && lex.text(it) == s[i - 2] } ?: -1) else m.start
            sum += m.lnProb(prev2, prev, id); sumOurs += Suggester.contextLogP(lex, null, w, s[i - 1], if (i >= 2) s[i - 2] else null); n++
        }
        println("R42KLM words $n: model %.3f, keyboard %.3f (bigrams ${m.bigramCount}, trigrams ${m.trigramCount})".format(sum / n, sumOurs / n))
    }

    /** R42-5: what the model thinks of words that are rare in the shipped list (R42_PROBE=1 R42_KLM=<en.klm>): ln P(word) alone, shipped against model. */
    @Test fun modelUnigramsOfSuspects() {
        if (!on) return
        val path = System.getenv("R42_KLM") ?: return
        val m = java.io.FileInputStream(path).use { ContextModelFile.read(it, lex.size) } ?: error("no fit")
        val suspects = listOf("in", "iv", "on", "as", "ad", "ave", "fur", "yo", "maggie", "access", "age", "our", "out", "and", "the", "to", "md", "ny", "fa", "ai", "du", "il", "th", "ii", "wad", "abs", "eh", "mao", "bud", "pip", "bot", "ooh")
        println("R42UNI " + suspects.joinToString("  ") { w -> val id = lex.idOf(w); if (id < 0) "$w:-" else "$w:%.1f/%s".format(lex.logProb(id), if (m.known(id)) "%.1f".format(m.unigramLn(id)) else "n/a" ) })
        // how many words are much commoner for the model than for the shipped list, and the other way
        var up = 0; var down = 0; var n = 0
        for (id in 0 until lex.size) if (m.known(id)) { n++; val d = m.unigramLn(id) - lex.logProb(id); if (d > 3f) up++; if (d < -3f) down++ }
        println("R42UNI of $n words both know: model more than 3 nats HIGHER than shipped: $up, LOWER: $down")
        val ups = (0 until lex.size).filter { m.known(it) && lex.logProb(it) < -12.5f && m.unigramLn(it) > -10f }.sortedByDescending { m.unigramLn(it) - lex.logProb(it) }
        println("R42UNI rare in the shipped list (< -12.5) but above -10 for the model: ${ups.size}; the biggest jumps: " + ups.take(60).joinToString(" ") { "${lex.text(it)}(%.1f->%.1f)".format(lex.logProb(it), m.unigramLn(it)) })
    }

    /** R42-5: what the language model costs on the device: read time and the heap it keeps (R42_PROBE=1 R42_MODEL_COST=1). The tablet has 2 GB RAM and no largeHeap; the file may be big, the heap must stay small. */
    @Test fun loadCostOfTheModel() {
        if (!on || System.getenv("R42_MODEL_COST") != "1") return
        val file = java.io.File(GlideEval.findAsset().parentFile, "en.klm")
        fun used(): Long { repeat(3) { System.gc() }; val r = Runtime.getRuntime(); return r.totalMemory() - r.freeMemory() }
        val size = lex.size          // (the word list and the shared test copy of the model are loaded here, BEFORE the first reading)
        val before = used()
        var best = Long.MAX_VALUE; var held: ContextModel? = null
        repeat(3) { held = null; val t0 = System.nanoTime(); held = file.inputStream().use { ContextModelFile.read(it, size) }; best = minOf(best, System.nanoTime() - t0) }
        val after = used()
        val m = held!!
        println("R42MODEL ${file.name}: file %.1f MB, read %.0f ms (best of 3, desktop JVM, from the page cache), heap held about %.1f MB (bigrams ${m.bigramCount}, trigrams ${m.trigramCount})".format(file.length() / 1e6, best / 1e6, (after - before) / 1e6))
        // a lookup costs: 100 000 random (prev2, prev, word) lookups
        val rnd = java.util.Random(1); val n = lex.size
        var sink = 0f; val t0 = System.nanoTime()
        repeat(100_000) { sink += m.lnProb(rnd.nextInt(n), rnd.nextInt(n), rnd.nextInt(n)).let { if (it.isNaN()) 0f else it } }
        println("R42MODEL 100000 random lookups: %.0f ms (sink %.0f)".format((System.nanoTime() - t0) / 1e6, sink))
        val ids = IntArray(48); val lns = FloatArray(48)
        val t1 = System.nanoTime(); repeat(2_000) { m.topFollowers(rnd.nextInt(n), rnd.nextInt(n), 48, ids, lns) }
        println("R42MODEL 2000 next-word lookups (top 48): %.0f ms".format((System.nanoTime() - t1) / 1e6))
    }
}
