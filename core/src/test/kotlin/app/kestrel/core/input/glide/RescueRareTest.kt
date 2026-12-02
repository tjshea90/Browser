package app.kestrel.core.input.glide

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

/**
 * R42 (owner 2026-12-01: "i just typed the word in and it typed iv"). On 12 703 REAL swipes the shipped decoder gave "iv" for two glides of "in" / "on": the finger had lifted a key and a half beside the "n", the strict pass dropped every
 * word whose fit was worse than [GlideParams.maxPerLetter] ("in" among them) and kept "iv", "inc", "pub"; the relaxed pass, which would have let the language prefer "in" by nine nats, only ran when the strict pass found NOTHING.
 * Now it also runs when the strict answer is itself a rare word ([GlideParams.rescueBelow]).
 */
class RescueRareTest {
    private val lex = GlideEval.loadLexicon()

    private class Path(val xs: FloatArray, val ys: FloatArray)

    /** A straight-pieces glide through the letters of [word] whose LAST point is moved by ([dx], [dy]) key pitches from the last letter's centre: a finger that lifted beside the key it aimed at. */
    private fun glide(keys: GlideKeys, word: String, dx: Float, dy: Float): Path {
        val pts = ArrayList<Pair<Float, Float>>()
        for (i in 0 until word.length - 1) pts.add(keys.cx[word[i] - 'a'] to keys.cy[word[i] - 'a'])
        val last = word.last() - 'a'
        pts.add((keys.cx[last] + dx * keys.pitch) to (keys.cy[last] + dy * keys.pitch))
        val xs = FloatArray(24); val ys = FloatArray(24)
        for (i in 0 until 24) { val t = i / 23f * (pts.size - 1); val a = t.toInt().coerceAtMost(pts.size - 2); val f = t - a; xs[i] = pts[a].first + (pts[a + 1].first - pts[a].first) * f; ys[i] = pts[a].second + (pts[a + 1].second - pts[a].second) * f }
        return Path(xs, ys)
    }

    private fun first(dec: GlideDecoder, p: Path, prev: String? = null) = dec.decode(p.xs, p.ys, p.xs.size, listOf(lex), prev, 5).firstOrNull()?.text

    private fun old(keys: GlideKeys) = GlideDecoder(keys, GlideParams.forPitchDp(keys.pitchDp, rescueBelow = -100f))
    private fun shipped(keys: GlideKeys) = GlideDecoder(keys, GlideParams.forPitchDp(keys.pitchDp))

    @Test fun theRescueIsOnInWhatShips() {
        assertTrue(GlideParams.DEFAULT_RESCUE_BELOW > -50f)
        assertEquals(GlideParams.DEFAULT_RESCUE_BELOW, GlideParams.forPitchDp(40f).rescueBelow, 0f)
    }

    @Test fun anInGlideThatLiftsBesideTheNKeyIsNotTurnedIntoIv() {
        for ((label, keys) in listOf("phone" to GlideEval.keysFor(292f, 161f), "tablet" to GlideEval.keysFor(564f, 272f))) {
            for ((dx, dy) in listOf(-1.5f to 0.5f, -1.5f to 0.75f, -1.75f to 0.75f)) {
                val p = glide(keys, "in", dx, dy)
                assertEquals("$label: without the second look the strict pass gives the rare word (this is the owner's bug, so the test proves something)", "iv", first(old(keys), p))
                assertEquals("$label: the second look gives the word the language prefers", "in", first(shipped(keys), p))
            }
        }
    }

    @Test fun theSameHoldsForOtherShortWords() {
        // every grid point of everyday short words where the second look changes the first word: it must be the meant word, never a rare one, and the old first word must have been rare
        val keys = GlideEval.keysFor(564f, 272f)
        val a = old(keys); val b = shipped(keys)
        var changed = 0; var wrongNow = 0
        for (w in listOf("in", "on", "as", "is", "it", "of", "to", "at", "be", "by", "he", "we", "me", "my", "so", "up", "do", "go", "no", "or", "if", "an")) {
            for (dxi in -8..8) for (dyi in -4..4) {
                val p = glide(keys, w, dxi * 0.25f, dyi * 0.25f)
                val x = a.decode(p.xs, p.ys, 24, listOf(lex), null, 5); val y = b.decode(p.xs, p.ys, 24, listOf(lex), null, 5)
                if (x.isEmpty() || y.isEmpty() || x[0].text == y[0].text) continue
                changed++
                assertTrue("only a RARE strict answer is looked at again: ${x[0].text} (prior ${x[0].prior}) -> ${y[0].text}", x[0].prior < GlideParams.DEFAULT_RESCUE_BELOW)
                if (y[0].text != w && x[0].text == w) wrongNow++
            }
        }
        assertTrue("the grid has cases ($changed)", changed > 50)
        assertEquals("a glide that gave the meant word is never given up for another", 0, wrongNow)
    }

    @Test fun aGlideDrawnClearlyThroughARareWordStillGivesIt() {
        val keys = GlideEval.keysFor(564f, 272f)
        val p = glide(keys, "iv", 0f, 0f)
        assertEquals("a clean glide of the rare word is not taken from the person", "iv", first(shipped(keys), p))
    }

    @Test fun glidesWhoseFirstWordIsNotRareAreNeverChanged() {
        // the second look is only for a rare first word: for everything else the answer is bit for bit the earlier one
        val keys = GlideEval.keysFor()
        val a = old(keys); val b = shipped(keys)
        val sim = GestureSim(keys, Random(5)); val picks = GlideEval.frequencyPick(lex, 400, Random(9))
        var compared = 0
        for (pk in picks) {
            val p = sim.path(lex.text(pk.id), SimNoise.NORMAL) ?: continue
            val x = a.decode(p.xs, p.ys, p.xs.size, listOf(lex), null, 5); val y = b.decode(p.xs, p.ys, p.xs.size, listOf(lex), null, 5)
            if (x.isEmpty() || x[0].prior < GlideParams.DEFAULT_RESCUE_BELOW) continue
            compared++
            assertEquals(x.map { it.text }, y.map { it.text })
            assertFalse(b.lastRescued)
        }
        assertTrue("compared $compared", compared > 300)
    }

    @Test fun theDecoderSaysWhenTheSecondLookChangedTheAnswer() {
        val keys = GlideEval.keysFor(564f, 272f)
        val d = shipped(keys)
        first(d, glide(keys, "in", -1.5f, 0.5f)); assertTrue(d.lastRescued)
        first(d, glide(keys, "the", 0f, 0f)); assertFalse(d.lastRescued)
    }

    @Test fun diagnosticsCountTheRareAnswersAndTheRescues() {
        val st = GlideStats()
        st.onDecoded(10, true); st.onRareFirst(learnedLifted = false); st.onRareFirst(learnedLifted = true); st.onRescued()
        val line = st.line()
        assertTrue(line, line.contains("a rare word came first 2 times (your own use had lifted 1 of them)"))
        assertTrue(line, line.contains("a rare answer replaced by a commoner word the first look had dropped 1 times"))
        assertNotEquals("", line)
    }
}
