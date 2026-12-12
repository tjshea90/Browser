package app.kestrel.core.optimizer

/**
 * ATV2d (B10, research/AUTOTUNE_V2_VERIFICATION.md): what the Auto-tune bench server generates for the daily-browsing pages (pure, so it is tested here; web-tests/bench.test.js serves the same text).
 * [moduleText]: module `i` of app.html's tree of `n` ES modules: it imports 2i+1 and 2i+2, carries a dozen small functions and a data array (about 2 KB to parse), the root writes the result for the page.
 * [cacheBody] / [etag]: cache.html's cacheable resource `k` (about 8 KB, a fixed ETag so a revalidation is a 304).
 */
object BenchGen {
    fun children(i: Int, n: Int): List<Int> = listOf(2 * i + 1, 2 * i + 2).filter { it < n }

    fun moduleText(i: Int, n: Int, sTag: String): String = buildString {
        val kids = children(i, n)
        for ((k, c) in kids.withIndex()) append("import { f as k$k } from './$c.js?n=$n&s=$sTag';\n")
        append("const data$i = [").append((0 until 40).joinToString(",") { ((it * 7919 + i * 104729) % 1000).toString() }).append("];\n")
        for (j in 0 until 12) append("function h$j(x) { let a = x + $j; for (let q = 0; q < 4; q++) a = (a * 31 + data$i[(q + $j) % data$i.length]) % 1000003; return a; }\n")
        append("export function f(x) { let r = ").append((0 until 12).joinToString(" + ") { "h$it(x)" })
        for (k in kids.indices) append(" + k$k(x)")
        append("; return r % 1000003; }\n")
        if (i == 0) append("window.__kbGraph = f(3);\n")
    }

    fun etag(k: Int): String = "\"kb-$k-v1\""

    fun cacheBody(k: Int): String = buildString { append("// cacheable resource $k\n"); while (length < 8192) append("var r${k}_$length = '").append("abcdefghij".repeat(6)).append("';\n") }
}
