package app.kestrel.core.input.glide

import java.io.BufferedReader
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer

/**
 * R42-5 (owner 2026-12-01: "File size doesn't matter. Make the apk big if it improves prediction"): a real BACK-OFF n-gram language model over the words of the shipped list.
 *
 * Why: measured on 1 082 words of everyday sentences, the Vertanen and Kristensson mobile-text model (504 M words of forum, Twitter and blog text, CC BY 4.0) used as a TRIGRAM model predicts them
 * 0.92 nats per word better than the keyboard's word-share + pair-share score (-3.93 against -4.85: the right word 2.5 times more likely), while its bigrams alone are worse than ours (-5.31) and
 * merging them into our pair list did nothing (research/R42-glide-prediction-research.md section 9). The gain is two words of context with proper back-off, which the pair list cannot express.
 *
 * Ids are those of the shipped list ([size] is checked when the file is read); a word of the list that the model does not know has no probability here ([known] false: the caller keeps the shipped score).
 * The sentence start is one more context, [start] (= [size]). Probabilities are natural logs in 1/128 nat, like [BinaryLexicon]. Nothing here allocates per lookup.
 *
 * The ARPA rule: P(w | a b) = the listed trigram, else bow(a b) * P(w | b); P(w | b) = the listed bigram, else bow(b) * P(w). A context that is not listed has a back-off weight of 1 (ln 0).
 */
class ContextModel internal constructor(
    /** The number of words of the shipped list this model is aligned to. */
    val size: Int,
    private val uniLp: ShortArray,      // [size + 1]; index [size] = the sentence start (never predicted)
    private val uniBow: ShortArray,     // [size + 1]
    private val biOff: IntArray,        // [size + 2]: the bigrams that begin with context c are biOff[c] until biOff[c + 1], sorted by their second word
    private val biId: IntArray,
    private val biLp: ShortArray,
    private val biBow: ShortArray,      // the back-off weight of the pair as a context
    private val triOff: IntArray,       // [bigram count + 1]: the trigrams that continue bigram j, sorted by their third word
    private val triId: IntArray,
    private val triLp: ShortArray,
) {
    /** The context "a sentence starts here". */
    val start: Int get() = size
    val bigramCount: Int get() = biId.size
    val trigramCount: Int get() = triId.size

    /** True when the model has a probability for word [id] (it knew the word). */
    fun known(id: Int): Boolean = id in 0 until size && uniLp[id] != MISSING

    private fun validContext(c: Int): Boolean = c == size || (c in 0 until size && uniLp[c] != MISSING)

    /** ln P(word [id]) alone, or NaN when the model does not know it. */
    fun unigramLn(id: Int): Float = if (known(id)) uniLp[id] / SCALE else Float.NaN

    /** The index of bigram ([a], [b]) in the pair arrays, or -1. */
    private fun bigramIndex(a: Int, b: Int): Int {
        if (a < 0 || a > size) return -1
        var lo = biOff[a]; var hi = biOff[a + 1] - 1
        while (lo <= hi) { val mid = (lo + hi) ushr 1; val v = biId[mid]; if (v < b) lo = mid + 1 else if (v > b) hi = mid - 1 else return mid }
        return -1
    }

    private fun trigramIndex(bigram: Int, c: Int): Int {
        var lo = triOff[bigram]; var hi = triOff[bigram + 1] - 1
        while (lo <= hi) { val mid = (lo + hi) ushr 1; val v = triId[mid]; if (v < c) lo = mid + 1 else if (v > c) hi = mid - 1 else return mid }
        return -1
    }

    /** ln P([id] | [prev]) with back-off to the unigram; [id] must be known, [prev] a valid context. */
    private fun bigramLn(prev: Int, id: Int): Float {
        val j = bigramIndex(prev, id)
        return if (j >= 0) biLp[j] / SCALE else uniBow[prev] / SCALE + uniLp[id] / SCALE
    }

    /**
     * ln P(word [id] | [prev2] [prev]) by back-off. [prev] is the word before (or [start] at the start of a sentence, or -1 when it is unknown: the answer is then the model's unigram), [prev2] the one before
     * that ([start] when [prev] is the first word, -1 when there is none or it is unknown). NaN when the model does not know [id].
     */
    fun lnProb(prev2: Int, prev: Int, id: Int): Float {
        if (!known(id)) return Float.NaN
        if (!validContext(prev)) return uniLp[id] / SCALE
        var bow = 0f
        if (validContext(prev2)) {
            val bi = bigramIndex(prev2, prev)
            if (bi >= 0) {
                val t = trigramIndex(bi, id)
                if (t >= 0) return triLp[t] / SCALE
                bow = biBow[bi] / SCALE
            }
        }
        return bow + bigramLn(prev, id)
    }

    /**
     * The [limit] most likely next words after [prev2] [prev] (best first) with their ln probability, written into [ids] / [lns]: the trigrams that continue the pair and the bigrams that follow [prev]
     * (their probability is back-off weight + bigram). Returns how many were written. For the strip's next-word suggestions; allocates nothing but a small set of the trigram ids.
     */
    fun topFollowers(prev2: Int, prev: Int, limit: Int, ids: IntArray, lns: FloatArray): Int {
        if (limit <= 0 || !validContext(prev)) return 0
        var n = 0
        fun offer(id: Int, ln: Float) {
            if (n == limit && ln <= lns[n - 1]) return
            var k = if (n < limit) n++ else n - 1
            while (k > 0 && lns[k - 1] < ln) { lns[k] = lns[k - 1]; ids[k] = ids[k - 1]; k-- }
            lns[k] = ln; ids[k] = id
        }
        var bow = 0f
        var triFrom = 0; var triTo = 0
        if (validContext(prev2)) {
            val bi = bigramIndex(prev2, prev)
            if (bi >= 0) { bow = biBow[bi] / SCALE; triFrom = triOff[bi]; triTo = triOff[bi + 1] }
        }
        for (t in triFrom until triTo) offer(triId[t], triLp[t] / SCALE)
        for (j in biOff[prev] until biOff[prev + 1]) {
            val id = biId[j]
            if (triTo > triFrom && trigramIndexIn(triFrom, triTo, id) >= 0) continue         // already offered with its trigram probability
            offer(id, bow + biLp[j] / SCALE)
        }
        return n
    }

    private fun trigramIndexIn(from: Int, to: Int, c: Int): Int {
        var lo = from; var hi = to - 1
        while (lo <= hi) { val mid = (lo + hi) ushr 1; val v = triId[mid]; if (v < c) lo = mid + 1 else if (v > c) hi = mid - 1 else return mid }
        return -1
    }

    companion object {
        const val SCALE = 128f
        const val MISSING: Short = Short.MIN_VALUE
        internal const val MAGIC = 0x4B4C4D31   // "KLM1"
    }

    // ------------------------------------------------------------------------------------------------------------ the file
    internal fun write(out: OutputStream) {
        val d = DataOutputStream(out.buffered(1 shl 16))
        d.writeInt(MAGIC); d.writeInt(size); d.writeInt(biId.size); d.writeInt(triId.size)
        writeShorts(d, uniLp); writeShorts(d, uniBow); writeInts(d, biOff); writeInts(d, biId); writeShorts(d, biLp); writeShorts(d, biBow); writeInts(d, triOff); writeInts(d, triId); writeShorts(d, triLp)
        d.flush()
    }

    private fun writeInts(d: DataOutputStream, a: IntArray) { val b = ByteBuffer.allocate(1 shl 16); for (v in a) { if (b.remaining() < 4) { d.write(b.array(), 0, b.position()); b.clear() }; b.putInt(v) }; d.write(b.array(), 0, b.position()) }
    private fun writeShorts(d: DataOutputStream, a: ShortArray) { val b = ByteBuffer.allocate(1 shl 16); for (v in a) { if (b.remaining() < 2) { d.write(b.array(), 0, b.position()); b.clear() }; b.putShort(v) }; d.write(b.array(), 0, b.position()) }
}

/** The "KLM1" file (big-endian) and the code that makes it from an ARPA text model; tested together in ContextModelTest. */
object ContextModelFile {
    /** Reads the file from [input] straight into the arrays (the bytes are never held twice). Null when it is damaged or was made for a list of another size than [expectedSize]. */
    fun read(input: InputStream, expectedSize: Int): ContextModel? = try {
        val d = DataInputStream(input.buffered(1 shl 16))
        if (d.readInt() != ContextModel.MAGIC) null else {
            val n = d.readInt(); val nBi = d.readInt(); val nTri = d.readInt()
            if (n != expectedSize || nBi < 0 || nTri < 0) null else {
                val uniLp = readShorts(d, n + 1); val uniBow = readShorts(d, n + 1)
                val biOff = readInts(d, n + 2); val biId = readInts(d, nBi); val biLp = readShorts(d, nBi); val biBow = readShorts(d, nBi)
                val triOff = readInts(d, nBi + 1); val triId = readInts(d, nTri); val triLp = readShorts(d, nTri)
                if (biOff[n + 1] != nBi || triOff[nBi] != nTri) null else ContextModel(n, uniLp, uniBow, biOff, biId, biLp, biBow, triOff, triId, triLp)
            }
        }
    } catch (e: Exception) { null }

    private fun readInts(d: DataInputStream, n: Int): IntArray {
        val out = IntArray(n); val buf = ByteArray(1 shl 16); var i = 0
        while (i < n) { val m = minOf(n - i, buf.size / 4); d.readFully(buf, 0, m * 4); ByteBuffer.wrap(buf, 0, m * 4).asIntBuffer().get(out, i, m); i += m }
        return out
    }

    private fun readShorts(d: DataInputStream, n: Int): ShortArray {
        val out = ShortArray(n); val buf = ByteArray(1 shl 16); var i = 0
        while (i < n) { val m = minOf(n - i, buf.size / 2); d.readFully(buf, 0, m * 2); ByteBuffer.wrap(buf, 0, m * 2).asShortBuffer().get(out, i, m); i += m }
        return out
    }

    fun write(m: ContextModel, out: OutputStream) = m.write(out)

    private const val LN10 = 2.302585092994046

    private fun q(log10: Double): Short = Math.round(log10 * LN10 * ContextModel.SCALE).coerceIn((Short.MIN_VALUE + 1).toLong(), Short.MAX_VALUE.toLong()).toShort()

    /**
     * Makes the model from the text of an ARPA file ([arpa]: "\data\", "\1-grams:" ... "\3-grams:", log10 probabilities and back-off weights). [idOf] gives the id in the shipped list of a model word
     * (-1 = not in the list: its n-grams are dropped); [size] is the number of words of the list. "<s>" is the sentence start; "</s>" and "<unk>" are skipped. Words of the list the model lacks stay unknown.
     */
    fun fromArpa(arpa: BufferedReader, size: Int, frequencyLn: ((Int) -> Float)? = null, idOf: (String) -> Int): ContextModel {
        val start = size
        val uniLp = ShortArray(size + 1) { ContextModel.MISSING }; val uniBow = ShortArray(size + 1)
        var sec = 0
        // bigrams, as they arrive: the first word, then (second word, lp, bow) packed so that a row sorts by its second word
        var bFirst = IntArray(1 shl 16); var bPack = LongArray(1 shl 16); var nB = 0
        var tPack = LongArray(1 shl 16); var nT = 0
        var biOff = IntArray(0); var biId = IntArray(0); var biLp = ShortArray(0); var biBow = ShortArray(0)
        fun finishBigrams() {
            biOff = IntArray(size + 2)
            for (i in 0 until nB) biOff[bFirst[i] + 1]++
            for (c in 0..size) biOff[c + 1] += biOff[c]
            val fill = biOff.copyOf(); val sorted = LongArray(nB)
            for (i in 0 until nB) sorted[fill[bFirst[i]]++] = bPack[i]
            for (c in 0..size) java.util.Arrays.sort(sorted, biOff[c], biOff[c + 1])
            biId = IntArray(nB); biLp = ShortArray(nB); biBow = ShortArray(nB)
            for (i in 0 until nB) { val p = sorted[i]; biId[i] = (p ushr 32).toInt(); biLp[i] = ((p ushr 16) and 0xFFFF).toShort(); biBow[i] = (p and 0xFFFF).toShort() }
            bFirst = IntArray(0); bPack = LongArray(0)
        }
        fun bigramIndex(a: Int, b: Int): Int {
            var lo = biOff[a]; var hi = biOff[a + 1] - 1
            while (lo <= hi) { val mid = (lo + hi) ushr 1; val v = biId[mid]; if (v < b) lo = mid + 1 else if (v > b) hi = mid - 1 else return mid }
            return -1
        }
        fun idOfWord(w: String): Int = if (w == "<s>") start else if (w == "</s>" || w == "<unk>") -1 else idOf(w)
        while (true) {
            val line = arpa.readLine() ?: break
            if (line.startsWith("\\")) {
                sec = when { line.startsWith("\\1-grams") -> 1; line.startsWith("\\2-grams") -> 2; line.startsWith("\\3-grams") -> { finishBigrams(); 3 }; else -> 0 }
                if (line.startsWith("\\end")) break
                continue
            }
            if (sec == 0 || line.isEmpty()) continue
            val p = line.split('\t'); if (p.size < 2) continue
            val lp = p[0].toDoubleOrNull() ?: continue; val bow = if (p.size > 2) p[2].toDoubleOrNull() ?: 0.0 else 0.0
            val w = p[1].split(' ')
            when (sec) {
                1 -> { val id = idOfWord(w[0]); if (id in 0..size) { if (id < size) uniLp[id] = q(lp); uniBow[id] = q(bow) } }
                2 -> if (w.size == 2) {
                    val a = idOfWord(w[0]); val b = idOfWord(w[1])
                    if (a in 0..size && b in 0 until size) {
                        if (nB == bFirst.size) { bFirst = bFirst.copyOf(nB * 2); bPack = bPack.copyOf(nB * 2) }
                        bFirst[nB] = a; bPack[nB] = (b.toLong() shl 32) or ((q(lp).toLong() and 0xFFFF) shl 16) or (q(bow).toLong() and 0xFFFF); nB++
                    }
                }
                3 -> if (w.size == 3) {
                    val a = idOfWord(w[0]); val b = idOfWord(w[1]); val c = idOfWord(w[2])
                    if (a in 0..size && b in 0 until size && c in 0 until size) {
                        val bi = bigramIndex(a, b)
                        if (bi >= 0) {
                            if (nT == tPack.size) tPack = tPack.copyOf(nT * 2)
                            tPack[nT++] = (bi.toLong() shl 34) or (c.toLong() shl 16) or (q(lp).toLong() and 0xFFFF)
                        }
                    }
                }
            }
        }
        if (biOff.isEmpty()) finishBigrams()
        if (frequencyLn != null) {
            // R42-5: the model's unigrams are Kneser-Ney CONTINUATION probabilities (how many different words come before a word), the right thing inside its own interpolation but a poor stand-in for how often a word is
            // used: a rare token that follows many different words looks nearly as likely as a common one, so look-alike glide candidates were no longer told apart by frequency. Where the model backs off to the
            // unigram, use the list's frequency instead, renormalised over the words the model knows (so the back-off weights still add up to about one).
            var z = 0.0
            for (id in 0 until size) if (uniLp[id] != ContextModel.MISSING) z += Math.exp(frequencyLn(id).toDouble())
            val lz = Math.log(z)
            for (id in 0 until size) if (uniLp[id] != ContextModel.MISSING) uniLp[id] = Math.round((frequencyLn(id) - lz) * ContextModel.SCALE).coerceIn((Short.MIN_VALUE + 1).toLong(), Short.MAX_VALUE.toLong()).toShort()
        }
        java.util.Arrays.sort(tPack, 0, nT)
        val triOff = IntArray(nB + 1); val triId = IntArray(nT); val triLp = ShortArray(nT)
        for (i in 0 until nT) { val p = tPack[i]; triOff[(p ushr 34).toInt() + 1]++; triId[i] = ((p ushr 16) and 0x3FFFF).toInt(); triLp[i] = (p and 0xFFFF).toShort() }
        for (j in 0 until nB) triOff[j + 1] += triOff[j]
        return ContextModel(size, uniLp, uniBow, biOff, biId, biLp, biBow, triOff, triId, triLp)
    }
}
