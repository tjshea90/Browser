package app.kestrel.core.input.glide

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.BufferedReader
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.StringReader
import java.util.Random

/**
 * R42-5: the back-off language model. Random ARPA models are written as text, turned into a [ContextModel], and every lookup is compared with a NAIVE implementation of the ARPA rule that works on the
 * words themselves (maps keyed by the words, written from the format description, nothing shared with the model's code): P(w | a b) = trigram, else bow(a b) P(w | b); P(w | b) = bigram, else bow(b) P(w).
 */
class ContextModelTest {
    private class Naive(val uni: Map<String, Pair<Double, Double>>, val bi: Map<Pair<String, String>, Pair<Double, Double>>, val tri: Map<Triple<String, String, String>, Double>) {
        fun p2(b: String, w: String): Double = bi[b to w]?.first ?: ((uni[b]?.second ?: 0.0) + uni.getValue(w).first)
        fun p3(a: String, b: String, w: String): Double = tri[Triple(a, b, w)] ?: ((bi[a to b]?.second ?: 0.0) + p2(b, w))
    }

    private class Made(val text: String, val naive: Naive, val words: List<String>)

    /** A random model over [n] words w0..w(n-1) plus "<s>": every word has a unigram, pairs are random, trigrams only continue listed pairs (as in a real ARPA file). */
    private fun random(rnd: Random, n: Int): Made {
        val words = List(n) { "w$it" }
        val uni = LinkedHashMap<String, Pair<Double, Double>>()
        uni["<s>"] = -99.0 to -rnd.nextDouble()
        for (w in words) uni[w] = -(0.5 + rnd.nextDouble() * 4) to -(rnd.nextDouble() * 1.2)
        val bi = LinkedHashMap<Pair<String, String>, Pair<Double, Double>>()
        for (a in listOf("<s>") + words) for (b in words) if (rnd.nextInt(3) == 0) bi[a to b] = -(0.1 + rnd.nextDouble() * 3) to -(rnd.nextDouble() * 1.2)
        val tri = LinkedHashMap<Triple<String, String, String>, Double>()
        for ((k, _) in bi) for (c in words) if (rnd.nextInt(4) == 0) tri[Triple(k.first, k.second, c)] = -(0.05 + rnd.nextDouble() * 2.5)
        val sb = StringBuilder("\n\\data\\\nngram 1=${uni.size}\nngram 2=${bi.size}\nngram 3=${tri.size}\n\n\\1-grams:\n")
        for ((w, v) in uni) sb.append("${v.first}\t$w\t${v.second}\n")
        sb.append("\n\\2-grams:\n"); for ((k, v) in bi) sb.append("${v.first}\t${k.first} ${k.second}\t${v.second}\n")
        sb.append("\n\\3-grams:\n"); for ((k, v) in tri) sb.append("$v\t${k.first} ${k.second} ${k.third}\n")
        sb.append("\n\\end\\\n")
        return Made(sb.toString(), Naive(uni, bi, tri), words)
    }

    private fun build(text: String, ids: Map<String, Int>, size: Int) = ContextModelFile.fromArpa(BufferedReader(StringReader(text)), size) { ids[it] ?: -1 }
    private fun identity(made: Made) = made.words.withIndex().associate { it.value to it.index }

    private val ln10 = Math.log(10.0)
    private val tol = 0.02f      // up to three stored values of 1/128 nat each, rounded

    @Test fun everyLookupMatchesTheNaiveArpaRule() {
        for (seed in 1..25) {
            val rnd = Random(seed.toLong())
            val n = 6 + rnd.nextInt(10)
            val made = random(rnd, n)
            val m = build(made.text, identity(made), n)
            val contexts = listOf("<s>") + made.words
            fun idOf(w: String) = if (w == "<s>") m.start else made.words.indexOf(w)
            for (a in contexts) for (b in made.words) for (w in made.words)
                assertEquals("seed $seed P($w | $a $b)", (made.naive.p3(a, b, w) * ln10).toFloat(), m.lnProb(idOf(a), idOf(b), idOf(w)), tol)
            for (b in contexts) for (w in made.words)
                assertEquals("seed $seed P($w | $b)", (made.naive.p2(b, w) * ln10).toFloat(), m.lnProb(-1, idOf(b), idOf(w)), tol)
            for (w in made.words) assertEquals("seed $seed P($w)", (made.naive.uni.getValue(w).first * ln10).toFloat(), m.lnProb(-1, -1, idOf(w)), tol)
        }
    }

    @Test fun aWordTheModelDoesNotKnowHasNoProbabilityAndIsNoContext() {
        val made = random(Random(5), 8)
        // the list has 9 words: the model's w0 w1 w2 are ids 0 1 2, its w3 is not in the list (dropped), w4..w7 are ids 3..6, and the list's words 7 and 8 are ones the model never saw
        val ids = mapOf("w0" to 0, "w1" to 1, "w2" to 2, "w4" to 3, "w5" to 4, "w6" to 5, "w7" to 6)
        val m = build(made.text, ids, 9)
        assertFalse(m.known(7)); assertFalse(m.known(8)); assertFalse(m.known(-1)); assertFalse(m.known(9))
        for (id in 0..6) assertTrue(m.known(id))
        assertTrue(m.lnProb(0, 1, 7).isNaN())
        // a context the model does not know falls back to the word's own probability
        assertEquals(m.unigramLn(1), m.lnProb(0, 7, 1), 1e-6f)
        assertEquals(m.unigramLn(1), m.lnProb(0, -1, 1), 1e-6f)
        // n-grams through the dropped word w3 are gone: nothing breaks
        for (a in -1..9) for (b in -1..9) for (w in 0..6) m.lnProb(a, b, w)
    }

    @Test fun theFileRoundTripsAndRefusesTheWrongListOrDamage() {
        val made = random(Random(9), 12)
        val m = build(made.text, identity(made), 12)
        val bytes = ByteArrayOutputStream().also { ContextModelFile.write(m, it) }.toByteArray()
        val r = ContextModelFile.read(ByteArrayInputStream(bytes), 12); assertNotNull(r)
        assertEquals(m.bigramCount, r!!.bigramCount); assertEquals(m.trigramCount, r.trigramCount)
        assertTrue(m.bigramCount > 10 && m.trigramCount > 10)
        for (a in -1..12) for (b in -1..12) for (w in 0 until 12) {
            val x = m.lnProb(a, b, w); val y = r.lnProb(a, b, w)
            assertTrue("($a $b $w) $x $y", x == y)
        }
        assertNull("a list of another size", ContextModelFile.read(ByteArrayInputStream(bytes), 13))
        assertNull("damaged magic", ContextModelFile.read(ByteArrayInputStream(bytes.copyOf().also { it[0] = 0 }), 12))
        assertNull("cut short", ContextModelFile.read(ByteArrayInputStream(bytes.copyOf(bytes.size / 2)), 12))
    }

    @Test fun theBestFollowersAreTheOnesABruteForceFinds() {
        for (seed in 1..15) {
            val rnd = Random(100L + seed); val n = 12 + rnd.nextInt(8)
            val made = random(rnd, n)
            val m = build(made.text, identity(made), n)
            fun name(i: Int) = if (i == n) "<s>" else if (i >= 0) made.words[i] else null
            for (a in -1..n) for (b in 0..n) {
                val ids = IntArray(5); val lns = FloatArray(5)
                val k = m.topFollowers(a, b, 5, ids, lns)
                // the words with an entry: a bigram after b, or a trigram after the pair
                val bn = name(b)!!; val an = name(a)
                val listed = (0 until n).filter { w -> made.naive.bi.containsKey(bn to made.words[w]) || (an != null && made.naive.tri.containsKey(Triple(an, bn, made.words[w]))) }
                val expected = listed.map { m.lnProb(a, b, it) }.sortedDescending().take(5)
                assertEquals("seed $seed ($a $b): how many", expected.size, k)
                for (i in 0 until k) {
                    assertEquals("seed $seed ($a $b): score $i", expected[i], lns[i], 1e-6f)
                    assertEquals("an offered score is the model's score of that word", m.lnProb(a, b, ids[i]), lns[i], 1e-6f)
                }
            }
        }
    }

    @Test fun theSentenceStartIsAContext() {
        val text = "\\data\\\nngram 1=4\nngram 2=2\nngram 3=1\n\n\\1-grams:\n-99\t<s>\t-0.3\n-1.0\thello\t-0.2\n-1.2\tthere\t-0.1\n-1.5\tworld\t-0.0\n\n\\2-grams:\n-0.1\t<s> hello\t-0.4\n-0.3\thello world\t-0.0\n\n\\3-grams:\n-0.05\t<s> hello world\n\n\\end\\\n"
        val ids = mapOf("hello" to 0, "there" to 1, "world" to 2)
        val m = build(text, ids, 3)
        assertEquals("P(hello | <s>): the listed pair", -0.1 * ln10, m.lnProb(-1, m.start, 0).toDouble(), 0.01)
        assertEquals("P(world | <s> hello): the listed trigram", -0.05 * ln10, m.lnProb(m.start, 0, 2).toDouble(), 0.01)
        // P(there | <s> hello): no trigram, so bow(<s> hello) = -0.4, then P(there | hello): no pair, so bow(hello) = -0.2 plus P(there) = -1.2
        assertEquals((-0.4 - 0.2 - 1.2) * ln10, m.lnProb(m.start, 0, 1).toDouble(), 0.02)
        // the words that can follow a sentence start
        val ids2 = IntArray(3); val lns = FloatArray(3)
        assertEquals(1, m.topFollowers(-1, m.start, 3, ids2, lns)); assertEquals(0, ids2[0])
    }
}
