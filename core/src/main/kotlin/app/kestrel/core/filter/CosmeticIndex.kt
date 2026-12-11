package app.kestrel.core.filter

/**
 * Element-hiding rules, compact: per-domain selector groups in a sorted-hash table backed by one byte pool each, plus the
 * generic selectors. All selectors passed [CosmeticSelectors.accept] at build time.
 */
internal class CosmeticIndex(
    @JvmField val siteHash: LongArray, // sorted, unique
    @JvmField val siteOff: IntArray, // siteHash.size + 1 offsets into sitePool
    @JvmField val sitePool: ByteArray, // selectors of one domain joined by '\n' (UTF-8)
    @JvmField val excHash: LongArray,
    @JvmField val excOff: IntArray,
    @JvmField val excPool: ByteArray,
    @JvmField val genericPool: ByteArray,
    @JvmField val genericCount: Int,
    @JvmField val genericExcPool: ByteArray,
) {
    val isEmpty: Boolean get() = siteHash.isEmpty() && genericCount == 0

    @Volatile private var genericCssCache: String? = null

    /**
     * @param tokenMode D2 (the Firefox build's extension): the generic selectors that name a class or an id are NOT part of this CSS; the page sends the classes and ids it has ([genericCssForTokens])
     * and only the selectors that can match are injected. This CSS then carries the site's own rules, the generic selectors that name neither (attribute selectors, tags: at most [genericLimit]), and
     * the [TOKEN_MARKER] that tells the page script to start sending tokens.
     */
    fun cssFor(host: String, includeGeneric: Boolean, genericLimit: Int, tokenMode: Boolean = false, scriptlets: Boolean = false): String {
        val domainExc = domainExceptions(host)
        val sb = StringBuilder()
        val site = group(host, siteHash, siteOff, sitePool)
        if (tokenMode && includeGeneric && genericCount > 0 && tokens().groupCount > 0) sb.append(TOKEN_MARKER)
        val siteRules = CosmeticFixes.filter(host, if (domainExc.isEmpty()) site else site.filter { it !in domainExc })   // PERF2a: a few list rules that break a site's own layout are dropped for that site
        if (tokenMode && siteRules.any { ProceduralRules.isStored(it) }) sb.append(ProceduralRules.MARKER) // the page script asks for the procedural rules of this host (AD1b-4)
        if (tokenMode && scriptlets) { // AW1b: the calls for the page-world library ride in a comment right after the markers (the page script cuts it out before injecting the CSS)
            val payload = ScriptletRules.payload(scriptletsOf(siteRules, domainExc))
            if (payload.isNotEmpty()) sb.append(ScriptletRules.MARKER_START).append(payload).append(ScriptletRules.MARKER_END)
        }
        sb.append(CosmeticSelectors.toCss(siteRules, 1))
        if (includeGeneric && genericCount > 0 && tokenMode) {
            sb.append(looseCss(genericLimit, globalExceptions() + domainExc))
        } else if (includeGeneric && genericCount > 0) {
            if (domainExc.isEmpty() && genericLimit == DEFAULT_GENERIC_LIMIT) {
                var c = genericCssCache
                if (c == null) { c = buildGeneric(genericLimit, globalExceptions()); genericCssCache = c }
                sb.append(c)
            } else {
                sb.append(buildGeneric(genericLimit, globalExceptions() + domainExc))
            }
        }
        return sb.toString()
    }

    /** The scriptlet calls of [host] in stored form ([ScriptletRules]), minus the ones a `#@#+js(...)` rule excepts; none at all when the site has `#@#+js()`. */
    fun scriptletsFor(host: String): List<String> {
        val domainExc = domainExceptions(host)
        return scriptletsOf(group(host, siteHash, siteOff, sitePool), domainExc)
    }

    private fun scriptletsOf(siteRules: List<String>, domainExc: Set<String>): List<String> {
        if (ScriptletRules.ALL_STORED in domainExc) return emptyList()
        var out: ArrayList<String>? = null
        for (s in siteRules) if (ScriptletRules.isStored(s) && s !in domainExc && s != ScriptletRules.ALL_STORED) {
            val o = out ?: ArrayList<String>(4).also { out = it }
            if (s !in o) o.add(s)
        }
        return out ?: emptyList()
    }

    /** The procedural rules of [host] (stored form without the leading marker character), minus the ones a `#@#` rule excepts. */
    fun proceduralFor(host: String): List<String> {
        val domainExc = domainExceptions(host)
        val out = ArrayList<String>(4)
        for (s in group(host, siteHash, siteOff, sitePool)) if (ProceduralRules.isStored(s) && s !in domainExc) out.add(s.substring(1))
        return out
    }

    private fun buildGeneric(limit: Int, exc: Set<String>): String {
        val all = decode(genericPool, 0, genericPool.size)
        val picked = ArrayList<String>(minOf(limit, all.size))
        for (s in all) {
            if (picked.size >= limit) break
            if (s !in exc) picked.add(s)
        }
        return CosmeticSelectors.toCss(picked, GENERIC_CHUNK)
    }

    // ------------------------------------------------------------------ D2: the generic selectors by the class / id they need

    /**
     * The generic selectors as lines of [genericPool] ([lo]..[hi]), filed under the rarest class/id each one requires; [loose] = those that name no class or id at all (or are selector lists).
     * SPD1f (REVIEW_2026-11-21_SPEED SP6): the keys are 64-bit hashes of the lower-cased ".class" / "#id" text in a primitive open-addressing table ([LongSlots]), not a HashMap of Strings. The
     * build reads the selector BYTES directly (no String per selector, no boxed counters) and the index holds no per-key objects: the cold-start build of ~29,000 selectors costs a fraction of the
     * old 0.3-0.6 s of tablet CPU and about 30,000 fewer live objects. A hash collision can only file two keys together (a page then gets a few more candidate selectors, which the browser
     * still matches), never withhold one. Which key a selector is filed under is exactly the old rule (the rarest key, the first one on a tie: RealCosmeticTokenIndexTest parity).
     */
    private class TokenIndex(val lo: IntArray, val hi: IntArray, val groups: LongSlots, val groupStart: IntArray, val groupLen: IntArray, val ids: IntArray, val loose: IntArray, val looseTag: IntArray) {
        val groupCount: Int get() = groupStart.size
    }
    @Volatile private var tokenIndex: TokenIndex? = null
    @Volatile private var looseCssCache: String? = null

    /** Built once, on first use (about 30,000 short selectors); [warm] lets the app pay for it before the first page asks. */
    private fun tokens(): TokenIndex {
        tokenIndex?.let { return it }
        synchronized(this) {
            tokenIndex?.let { return it }
            val t = buildTokens(genericPool, genericCount)
            tokenIndex = t
            return t
        }
    }

    /** Builds the token index now (start-up warm-up), so the first page does not wait for it. */
    fun warm() { if (genericCount > 0) tokens() }

    /** Every [step]-th key of the index (tests: real keys to build a page from). Rebuilds the key TEXT from the selectors (the index keeps only hashes): test use only. */
    fun debugKeys(step: Int): List<String> {
        val t = tokens()
        val keys = HashSet<String>()
        for (k in t.lo.indices) for (key in CosmeticTokens.keysOf(String(genericPool, t.lo[k], t.hi[k] - t.lo[k], Charsets.UTF_8))) if (t.groups.get(keyHash(key)) >= 0) keys.add(key)
        return keys.sorted().filterIndexed { i, _ -> i % step == 0 }
    }

    /** The selector numbers (lines of the generic pool) filed under [token] (".class" / "#id", any case), in order; empty when none. Tests only (SPD1f parity). */
    internal fun debugBucket(token: String): List<Int> {
        val key = CosmeticTokens.normalise(token) ?: return emptyList()
        val t = tokens(); val g = t.groups.get(keyHash(key))
        if (g < 0) return emptyList()
        return (t.groupStart[g] until t.groupStart[g] + t.groupLen[g]).map { t.ids[it] }
    }

    /** One line of numbers about the token index (tests and Diagnostics): how many generic selectors, how many are filed under a token, the biggest bucket. */
    fun debugStats(): String {
        if (genericCount == 0) return "generic=0"
        val t = tokens()
        var biggest = 0
        for (l in t.groupLen) if (l > biggest) biggest = l
        return "generic=" + t.lo.size + " keyed=" + t.ids.size + " keys=" + t.groupCount + " loose=" + t.loose.size + " (tag-led, injected up front: " + t.looseTag.size + ") biggestBucket=" + biggest
    }

    private fun looseCss(limit: Int, exc: Set<String>): String {
        val cached = looseCssCache
        if (cached != null && exc.isEmpty() && limit == DEFAULT_GENERIC_LIMIT) return cached
        val t = tokens()
        val picked = ArrayList<String>(minOf(limit, t.looseTag.size))
        for (k in t.looseTag) {
            if (picked.size >= limit) break
            val sel = String(genericPool, t.lo[k], t.hi[k] - t.lo[k], Charsets.UTF_8)
            if (sel !in exc) picked.add(sel)
        }
        val css = CosmeticSelectors.toCss(picked, GENERIC_CHUNK)
        if (exc.isEmpty() && limit == DEFAULT_GENERIC_LIMIT) looseCssCache = css
        return css
    }

    /**
     * CSS for the generic selectors that can match a page holding the classes and ids in [pageTokens] (".class" / "#id", any case; anything else is ignored), minus the selectors a `#@#` rule
     * excepts for [host], at most [max] selectors.
     */
    fun genericCssForTokens(host: String, pageTokens: Collection<String>, max: Int): String {
        if (genericCount == 0 || pageTokens.isEmpty()) return ""
        val t = tokens()
        val exc = globalExceptions() + domainExceptions(host)
        val picked = LinkedHashSet<Int>()
        for (raw in pageTokens) {
            val key = CosmeticTokens.normalise(raw) ?: continue
            val g = t.groups.get(keyHash(key))
            if (g < 0) continue
            val from = t.groupStart[g]
            for (i in from until from + t.groupLen[g]) { picked.add(t.ids[i]); if (picked.size >= max) break }
            if (picked.size >= max) break
        }
        if (picked.isEmpty()) return ""
        val out = ArrayList<String>(picked.size)
        for (k in picked) {
            val sel = String(genericPool, t.lo[k], t.hi[k] - t.lo[k], Charsets.UTF_8)
            if (sel !in exc) out.add(sel)
        }
        return CosmeticSelectors.toCss(out, GENERIC_CHUNK)
    }

    private fun globalExceptions(): Set<String> =
        if (genericExcPool.isEmpty()) emptySet() else decode(genericExcPool, 0, genericExcPool.size).toHashSet()

    private fun domainExceptions(host: String): Set<String> {
        if (excHash.isEmpty()) return emptySet()
        val l = group(host, excHash, excOff, excPool)
        return if (l.isEmpty()) emptySet() else l.toHashSet()
    }

    /** The hashes a host's rules are filed under: the host and every parent (`a.b.com`, `b.com`, `com`), then its entity keys (AW1d): `www.site.*` and `site.*` for `www.site.co.uk`, whatever the public suffix. */
    private fun hostKeys(host: String): LongArray {
        val base = FilterSet.suffixHashes(host)
        val keys = entityKeys(host) ?: return base
        return base + keys
    }

    private fun group(host: String, hashes: LongArray, offs: IntArray, pool: ByteArray): List<String> {
        if (hashes.isEmpty()) return emptyList()
        var out: ArrayList<String>? = null
        for (h in hostKeys(host)) {
            val i = Hash.firstIndexOf(hashes, h)
            if (i < 0) continue
            val l = decode(pool, offs[i], offs[i + 1])
            if (out == null) out = ArrayList(l) else out.addAll(l)
        }
        return out ?: emptyList()
    }

    companion object {
        /** `www.site.*` and `site.*` for `www.site.co.uk` (the labels before the public suffix, each suffix of them followed by `.*`), hashed like the entity entries of the lists; null for an address that has no public suffix (an IP). */
        internal fun entityKeys(host: String, psl: Psl = Psl.default): LongArray? {
            if (host.isEmpty() || host.indexOf(':') >= 0) return null
            var allNumeric = true
            for (c in host) if (c != '.' && c !in '0'..'9') { allNumeric = false; break }
            if (allNumeric) return null
            val site = psl.siteOf(host) ?: return null
            val dot = site.indexOf('.')
            if (dot <= 0) return null
            val prefixEnd = host.length - (site.length - dot - 1) - 1 // host without ".<public suffix>"
            if (prefixEnd <= 0 || prefixEnd > host.length) return null
            val out = ArrayList<Long>(3)
            var start = 0
            while (true) {
                out.add(Hash.h64(host.substring(start, prefixEnd) + ".*"))
                val d = host.indexOf('.', start)
                if (d < 0 || d + 1 >= prefixEnd) break
                start = d + 1
            }
            return out.toLongArray()
        }

        // ------------------------------------------------------------------ SPD1f: the token index build, on bytes

        /** FNV-1a 64 over the characters of a key (".class" / "#id", already lower-cased), then a final mix. The byte scan below hashes the same characters, so both sides agree. */
        internal fun keyHash(key: String): Long {
            var h = FNV_OFFSET
            for (c in key) h = (h xor c.code.toLong()) * FNV_PRIME
            return mix(h)
        }
        private const val FNV_OFFSET = -0x340d631b7bdddcdbL
        private const val FNV_PRIME = 0x100000001b3L
        private fun mix(x: Long): Long { var z = x; z = (z xor (z ushr 33)) * -0xae502812aa7333L; z = (z xor (z ushr 33)) * -0x3b314601e57a13adL; return z xor (z ushr 33) }

        private fun identByte(b: Int): Boolean = (b in 'a'.code..'z'.code) || (b in 'A'.code..'Z'.code) || (b in '0'.code..'9'.code) || b == '-'.code || b == '_'.code

        /**
         * The keys of the selector in pool[lo, hi) as hashes, appended to [out] (deduplicated, in order); returns false when it is a selector LIST (then nothing counts). The same rules as
         * [CosmeticTokens.keysOf] (quotes, [...] and (...) hide tokens); a line with a byte >= 0x80 goes through keysOf itself so Unicode lower-casing stays exactly the same.
         */
        private fun keysOfBytes(pool: ByteArray, lo: Int, hi: Int, out: LongList): Boolean {
            val mark = out.size
            for (i in lo until hi) if (pool[i] < 0) {
                for (key in CosmeticTokens.keysOf(String(pool, lo, hi - lo, Charsets.UTF_8))) out.addUnique(keyHash(key), mark)
                return true // keysOf already returned nothing for a selector list
            }
            var br = 0; var par = 0; var quote = 0
            var i = lo
            while (i < hi) {
                val c = pool[i].toInt()
                if (quote != 0) { if (c == quote) quote = 0; i++; continue }
                when (c) {
                    '"'.code, '\''.code -> quote = c
                    '['.code -> br++
                    ']'.code -> if (br > 0) br--
                    '('.code -> par++
                    ')'.code -> if (par > 0) par--
                    ','.code -> if (br == 0 && par == 0) { out.size = mark; return false }
                    '.'.code, '#'.code -> if (br == 0 && par == 0) {
                        var j = i + 1
                        while (j < hi && identByte(pool[j].toInt())) j++
                        if (j > i + 1 && j - i - 1 <= CosmeticTokens.MAX_LEN) {
                            var h = (FNV_OFFSET xor c.toLong()) * FNV_PRIME
                            for (m in i + 1 until j) { var b = pool[m].toInt(); if (b in 'A'.code..'Z'.code) b += 32; h = (h xor b.toLong()) * FNV_PRIME }
                            out.addUnique(mix(h), mark)
                        }
                        i = j - 1
                    }
                }
                i++
            }
            return true
        }

        private fun buildTokens(pool: ByteArray, genericCount: Int): TokenIndex {
            val los = IntList(genericCount + 16); val his = IntList(genericCount + 16)
            var s = 0
            for (i in 0..pool.size) {
                if (i == pool.size || pool[i] == '\n'.code.toByte()) { if (i > s) { los.add(s); his.add(i) }; s = i + 1 }
            }
            val n = los.size
            // pass 1: every selector's keys (flat), and how many selectors need each key
            val keys = LongList(n * 2)
            val keyOff = IntArray(n + 1)
            val freq = LongSlots(n)
            for (k in 0 until n) {
                val mark = keys.size
                keysOfBytes(pool, los.a[k], his.a[k], keys)
                keyOff[k + 1] = keys.size
                for (q in mark until keys.size) freq.add(keys.a[q], 1)
            }
            // pass 2: each keyed selector under its rarest key (first on a tie); the rest are loose
            val best = LongArray(n)
            val loose = IntList(64); val looseTag = IntList(64)
            val groups = LongSlots(n)
            var keyed = 0
            for (k in 0 until n) {
                val a = keyOff[k]; val b = keyOff[k + 1]
                if (a == b) {
                    loose.add(k)
                    // led by a tag name (`a[href^=...]`, `ins[...]`): the browser tests only elements of that tag. Led by `[` / `*` / `:` it would be tested against EVERY element of EVERY page: not injected up front
                    val c = pool[los.a[k]].toInt().toChar()
                    if (c != '[' && c != '*' && c != ':') looseTag.add(k)
                    continue
                }
                var bh = keys.a[a]; var bn = freq.get(bh)
                for (q in a + 1 until b) { val f = freq.get(keys.a[q]); if (f < bn) { bh = keys.a[q]; bn = f } }
                best[k] = bh
                groups.add(bh, 1) // counts per group first; replaced by the group number below
                keyed++
            }
            // pass 3: groups as start/length into one ids array, selectors in their original order within a group
            val gCount = groups.count
            val groupLen = IntArray(gCount); val groupStart = IntArray(gCount)
            val slotGroup = groups.renumber() // value of every key becomes its group number 0..gCount-1; returns the old counts by group
            var at = 0
            for (g in 0 until gCount) { groupStart[g] = at; at += slotGroup[g] }
            val ids = IntArray(keyed)
            for (k in 0 until n) {
                if (keyOff[k] == keyOff[k + 1]) continue
                val g = groups.get(best[k])
                ids[groupStart[g] + groupLen[g]] = k
                groupLen[g]++
            }
            return TokenIndex(los.toArray(), his.toArray(), groups, groupStart, groupLen, ids, loose.toArray(), looseTag.toArray())
        }

        const val DEFAULT_GENERIC_LIMIT = 1200
        private const val GENERIC_CHUNK = 10
        /** The first thing in the CSS of a page that should send its classes and ids (a CSS comment: harmless to a browser that does not know it). */
        const val TOKEN_MARKER = "/*kg*/"
        /** The most generic selectors injected for one batch of tokens. */
        const val TOKEN_BATCH_MAX = 500

        val EMPTY = CosmeticIndex(LongArray(0), IntArray(1), ByteArray(0), LongArray(0), IntArray(1), ByteArray(0), ByteArray(0), 0, ByteArray(0))

        fun decode(pool: ByteArray, from: Int, to: Int): List<String> {
            if (to <= from) return emptyList()
            return String(pool, from, to - from, Charsets.UTF_8).split('\n').filter { it.isNotEmpty() }
        }
    }
}

/** SPD1f: growable primitive lists (no boxing) for the token index build. */
internal class IntList(cap: Int) {
    var a = IntArray(maxOf(4, cap)); var size = 0
    fun add(v: Int) { if (size == a.size) a = a.copyOf(a.size * 2); a[size++] = v }
    fun toArray(): IntArray = a.copyOf(size)
}

internal class LongList(cap: Int) {
    var a = LongArray(maxOf(4, cap)); var size = 0
    /** Adds [v] unless it is already among the entries from [from] on (a selector has only a few keys: a linear look is cheapest). */
    fun addUnique(v: Long, from: Int) {
        for (i in from until size) if (a[i] == v) return
        if (size == a.size) a = a.copyOf(a.size * 2)
        a[size++] = v
    }
}

/** SPD1f: an open-addressing map Long -> Int (linear probing, power-of-two capacity); [get] answers -1 for a missing key. Never shrinks. */
internal class LongSlots(expected: Int) {
    private var keys: LongArray
    private var vals: IntArray
    private var used: BooleanArray
    var count = 0
        private set

    init {
        var cap = 16
        while (cap < expected * 2) cap = cap shl 1
        keys = LongArray(cap); vals = IntArray(cap); used = BooleanArray(cap)
    }

    private fun slot(k: Long): Int = ((k xor (k ushr 32)).toInt()) and (keys.size - 1)

    fun get(k: Long): Int {
        var i = slot(k)
        while (used[i]) { if (keys[i] == k) return vals[i]; i = (i + 1) and (keys.size - 1) }
        return -1
    }

    /** Adds [d] to the value of [k] (0 when new). */
    fun add(k: Long, d: Int) {
        if ((count + 1) * 2 > keys.size) grow()
        var i = slot(k)
        while (used[i]) { if (keys[i] == k) { vals[i] += d; return }; i = (i + 1) and (keys.size - 1) }
        used[i] = true; keys[i] = k; vals[i] = d; count++
    }

    /** Gives every key a number 0..count-1 (in slot order) as its new value; returns the old values by that number. */
    fun renumber(): IntArray {
        val old = IntArray(count)
        var g = 0
        for (i in keys.indices) if (used[i]) { old[g] = vals[i]; vals[i] = g; g++ }
        return old
    }

    private fun grow() {
        val ok = keys; val ov = vals; val ou = used
        keys = LongArray(ok.size * 2); vals = IntArray(ok.size * 2); used = BooleanArray(ok.size * 2); count = 0
        for (i in ok.indices) if (ou[i]) add(ok[i], ov[i])
    }
}
