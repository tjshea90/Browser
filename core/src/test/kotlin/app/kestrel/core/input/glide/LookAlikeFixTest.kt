package app.kestrel.core.input.glide

import app.kestrel.core.input.editor.Rig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.Executor

/**
 * R33 safety net, pinned on hand-made readings (R42: the presenter test of the same path stopped being able to guarantee that "and" is NOT one of the decoder's readings of a glide of "ave", because the second look
 * at a rare answer now lets common look-alikes into the readings, which is its purpose). A tapped word that the decoder did NOT offer for this glide still replaces the glided word, never stands behind it, when it is
 * spelled like it and far likelier here ([GlideSession.looksLikeFix]).
 */
class LookAlikeFixTest {
    private val keys = GlideEval.keysFor(564f, 160f)
    private val bytes = LexiconFile.build(
        listOf("the" to 240_000_000_000L, "and" to 10_000_000_000L, "ave" to 4_000_000L, "ace" to 1_500_000L, "age" to 1_500_000L, "world" to 8_000_000_000L).map { LexiconFile.Entry(it.first, it.second) },
        emptyList()
    )
    private fun cand(text: String, score: Float) = GlideCandidate(text, score, 0.2f, 0f, text.length)

    private inner class Env {
        val rig = Rig("")
        val engine = GlideTyping({ bytes }, Executor { it.run() }, savePersonal = { })
        val s = GlideSession(rig.c, { engine }, { 1_000L }, { })
        init { engine.prepare(keys, null, null); assertTrue(engine.ready); s.ui = object : GlideSession.Ui { override fun showCandidates(words: List<String>) {}; override fun clearCandidates() {}; override fun showNoWord() {} } }
        fun glide(vararg c: GlideCandidate) { val (p2, p) = s.context(); s.onDecoded(GlideResult(c.toList(), 1, true, 1.0f, emptyList()), p, p2); rig.sync(); rig.check() }
    }

    @Test fun aWordTheDecoderDidNotOfferButSpelledLikeTheGlidedOneAndFarLikelierIsItsCorrection() {
        val e = Env()
        e.glide(cand("ave", 5.0f), cand("ace", 4.9f), cand("age", 4.8f))      // the readings: "and" is not one of them
        assertEquals("ave ", e.rig.text)
        assertFalse("precondition: and is not one of the glide's readings", e.s.isGlideGuess("and"))
        assertTrue("spelled like ave and about 60 times likelier here", e.s.looksLikeFix("and"))
        assertTrue(e.s.replaceLookalike("and"))
        assertEquals("replaced, not added behind", "and ", e.rig.text)
    }

    @Test fun aWordThatIsNotSpelledLikeTheGlidedOneIsTheNextWordNotAFix() {
        val e = Env()
        e.glide(cand("ave", 5.0f), cand("ace", 4.9f), cand("age", 4.8f))
        assertFalse("world is likelier but looks nothing like ave", e.s.looksLikeFix("world"))
        assertFalse(e.s.replaceLookalike("world"))
        assertEquals("ave ", e.rig.text)
    }

    @Test fun aCommonGlidedWordIsNeverTakenAsWrong() {
        val e = Env()
        e.glide(cand("and", 5.0f), cand("ace", 4.9f))                          // (ave is not one of the readings: a reading always counts as "this is what I meant")
        assertFalse("ave is spelled like and, but it is far RARER: no fix", e.s.looksLikeFix("ave"))
    }
}
