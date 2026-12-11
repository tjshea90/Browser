package app.kestrel.core.filter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/**
 * SPD1f: the token index is built from the selector bytes with hashed keys. This test keeps the OLD build (Strings, HashMap) as a reference and checks, on the REAL bundled lists, that every
 * generic selector is filed under the same key and that pages get the same CSS. It also prints the two build times (desktop JVM; the tablet is several times slower for both).
 */
class TokenIndexParityTest {
    private fun load(): FilterSet? {
        var d: File? = File("").absoluteFile
        while (d != null) { val f = File(d, "app/src/main/assets/filters/default.kfs"); if (f.isFile) return FilterSetCodec.read(f.readBytes()); d = d.parentFile }
        return null
    }

    /** The pre-SPD1f build, verbatim in its logic: key text -> selector numbers in order. */
    private fun referenceIndex(pool: ByteArray): Map<String, List<Int>> {
        val los = ArrayList<Int>(); val his = ArrayList<Int>()
        var s = 0
        for (i in 0..pool.size) if (i == pool.size || pool[i] == '\n'.code.toByte()) { if (i > s) { los.add(s); his.add(i) }; s = i + 1 }
        val n = los.size
        val keys = arrayOfNulls<List<String>>(n)
        val freq = HashMap<String, Int>(n)
        for (k in 0 until n) {
            val ks = CosmeticTokens.keysOf(String(pool, los[k], his[k] - los[k], Charsets.UTF_8))
            keys[k] = ks
            for (key in ks) freq[key] = (freq[key] ?: 0) + 1
        }
        val lists = HashMap<String, ArrayList<Int>>(freq.size)
        for (k in 0 until n) {
            val ks = keys[k]!!
            if (ks.isEmpty()) continue
            var best = ks[0]; var bestN = freq[best] ?: Int.MAX_VALUE
            for (j in 1 until ks.size) { val c = freq[ks[j]] ?: Int.MAX_VALUE; if (c < bestN) { best = ks[j]; bestN = c } }
            lists.getOrPut(best) { ArrayList(2) }.add(k)
        }
        return lists
    }

    @Test fun theByteBuildFilesEverySelectorLikeTheOldBuildAndPagesGetTheSameCss() {
        val fs = load()
        assumeTrue("default.kfs not found", fs != null)
        fs!!
        val idx = fs.cosmetic
        val t0 = System.nanoTime()
        val ref = referenceIndex(idx.genericPool)
        val refMs = (System.nanoTime() - t0) / 1e6
        val t1 = System.nanoTime()
        idx.warm()
        val newMs = (System.nanoTime() - t1) / 1e6
        println("SPD1f build on the real lists: old (Strings + HashMap) " + "%.1f".format(refMs) + " ms, new (bytes + hashes) " + "%.1f".format(newMs) + " ms; " + idx.debugStats())
        val stats = idx.debugStats()
        assertTrue(stats, stats.contains(" keys=" + ref.size + " "))
        assertTrue(stats, stats.contains(" keyed=" + ref.values.sumOf { it.size } + " "))
        // every key: the same selectors in the same order (the order decides which ones a batch of TOKEN_BATCH_MAX keeps)
        for ((key, list) in ref) assertEquals("key $key", list, idx.debugBucket(key))
        // upper-case and mixed tokens from a page reach the same buckets; a key nobody needs reaches none
        val some = ref.keys.sorted().filterIndexed { i, _ -> i % 997 == 0 }
        for (k in some) assertEquals(idx.genericCssForTokens("p.example", listOf(k), 500), idx.genericCssForTokens("p.example", listOf(k.uppercase()), 500))
        assertEquals(emptyList<Int>(), idx.debugBucket(".spd1f-no-list-names-this-class"))
        assertEquals(ref.keys.sorted().filterIndexed { i, _ -> i % 2500 == 0 }, idx.debugKeys(2500))
    }
}
