package app.kestrel.core.input.glide

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.BufferedReader
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.StringReader
import java.util.concurrent.Executor

/**
 * R42-5: the language model in use. Where it knows the word and a word stands before it, its ln P(word | the two words before) replaces the shipped list's word share and pair share in the strip's score
 * ([Suggester.contextLogP]) and in the decoder's prior; what the person wrote stays on top; with no word before, or no model, nothing changes (the weight rule [CorrectionGuard] is calibrated on that score).
 */
class ContextModelIntegrationTest {
    private val ln10 = Math.log(10.0)
    private val words = listOf("say", "hello", "world", "there", "the", "from", "form", "again")
    private fun list() = LexiconFile.read(LexiconFile.build(
        words.mapIndexed { i, w -> LexiconFile.Entry(w, 1_000_000_000L - i * 50_000_000L) },
        listOf(LexiconFile.Pair("hello", "there", 5_000L), LexiconFile.Pair("from", "the", 900L))))

    /** A tiny model: "say hello world" is a trigram, "hello again" a bigram, "<s> hello" starts sentences. */
    private val arpa = """
\data\
ngram 1=9
ngram 2=4
ngram 3=1

\1-grams:
-99	<s>	-0.2
-1.0	say	-0.1
-1.5	hello	-0.2
-1.6	world	-0.0
-1.7	there	-0.0
-1.2	the	-0.0
-2.0	from	-0.0
-3.5	form	-0.0
-2.2	again	-0.0

\2-grams:
-0.4	<s> hello	-0.3
-0.2	say hello	-0.5
-0.3	hello again	-0.0
-0.2	hello world	-0.0

\3-grams:
-0.1	say hello world

\end\
"""
    private fun model(lex: BinaryLexicon) = ContextModelFile.fromArpa(BufferedReader(StringReader(arpa)), lex.size) { w -> lex.idOf(w).takeIf { it >= 0 && lex.text(it) == w } ?: -1 }
    private fun withModel(): BinaryLexicon { val l = list(); l.context = model(l); return l }

    @Test fun theStripScoreIsTheModelsWhenNothingIsLearned() {
        val l = withModel()
        // P(world | say hello): the listed trigram
        assertEquals(-0.1 * ln10, Suggester.contextLogP(l, null, "world", "hello", "say").toDouble(), 0.03)
        // P(again | say hello): no trigram, so bow(say hello) = -0.5, then the pair "hello again" = -0.3
        assertEquals((-0.5 - 0.3) * ln10, Suggester.contextLogP(l, null, "again", "hello", "say").toDouble(), 0.03)
        // the first word after a sentence start: prev2 missing means "hello" began the sentence: P(there | <s> hello) = bow(<s> hello) -0.3, then there is no pair hello there in the model: bow(hello) -0.2 + P(there) -1.7
        assertEquals((-0.3 - 0.2 - 1.7) * ln10, Suggester.contextLogP(l, null, "there", "hello", null).toDouble(), 0.03)
        // the shipped list alone knew "hello there" as a pair and gave it a big share: that is what the model replaced
        val plain = list()
        assertTrue("the shipped score of hello there was much higher: ${Suggester.contextLogP(plain, null, "there", "hello", "say")}", Suggester.contextLogP(plain, null, "there", "hello", "say") > Suggester.contextLogP(l, null, "there", "hello", "say") + 1f)
    }

    @Test fun withNoWordBeforeTheShippedScoreStaysBecauseTheWeightRuleIsCalibratedOnIt() {
        val a = list(); val b = withModel()
        for (w in words) assertEquals(w, Suggester.contextLogP(a, null, w, null, null), Suggester.contextLogP(b, null, w, null, null), 1e-6f)
    }

    @Test fun aWordTheModelDoesNotKnowKeepsTheShippedScore() {
        val l = list()
        val arpaWithout = arpa.replace("-3.5\tform\t-0.0\n", "").replace("ngram 1=9", "ngram 1=8")
        l.context = ContextModelFile.fromArpa(BufferedReader(StringReader(arpaWithout)), l.size) { w -> l.idOf(w).takeIf { it >= 0 && l.text(it) == w } ?: -1 }
        val plain = list()
        assertEquals(Suggester.contextLogP(plain, null, "form", "hello", "say"), Suggester.contextLogP(l, null, "form", "hello", "say"), 1e-6f)
    }

    @Test fun whatThePersonWroteStaysOnTopOfTheModel() {
        val l = withModel()
        val pm = PersonalModel(); repeat(6) { pm.add("hello", "there", 1f, "say") }
        val without = Suggester.contextLogP(l, null, "there", "hello", "say")
        val with = Suggester.contextLogP(l, pm, "there", "hello", "say")
        assertTrue("six uses lift it: $without -> $with", with > without + 2f)
        // and a person who wrote nothing of this word changes nothing about the model's own words
        assertEquals(Suggester.contextLogP(l, null, "world", "hello", "say"), Suggester.contextLogP(l, PersonalModel(), "world", "hello", "say"), 1e-6f)
    }

    @Test fun theNextWordsComeFromTheModel() {
        val l = withModel()
        val after = Suggester.suggest(l, null, null, "", "hello", "say", 3).words
        assertEquals("the trigram's word first: $after", "world", after.first())
        assertTrue("the pair's word is offered: $after", "again" in after)
        val start = Suggester.suggest(l, null, null, "", null, null, 3).words
        assertTrue("a sentence starts with hello in this model: $start", "hello" in start.map { it.lowercase() })
    }

    @Test fun theCompletionsPreferTheWordTheContextExpects() {
        val l = withModel()
        // "wor" -> world only; "f" has from and form: after "say hello" neither is listed, the model's unigram decides (from is far likelier)
        assertEquals("world", Suggester.suggest(l, null, null, "wor", "hello", "say", 3).words.first())
        assertEquals("from", Suggester.suggest(l, null, null, "f", "hello", "say", 3).words.first())
    }

    @Test fun theDecodersRevisionScoreUsesTheModel() {
        val l = withModel()
        val dec = GlideDecoder(GlideEval.keysFor(), GlideParams())
        // ln P(world | say hello) = -0.1: the decoder's prior mixes the word share and the pair share, which are both the model's: exactly the model's
        assertEquals(-0.1 * ln10, dec.nextLnProb(listOf(l), "hello", "world", "say").toDouble(), 0.03)
        val plain = list()
        val old = GlideDecoder(GlideEval.keysFor(), GlideParams()).nextLnProb(listOf(plain), "hello", "world", "say")
        assertTrue("without the model the number is another one: $old", Math.abs(old - (-0.1 * ln10).toFloat()) > 0.5f)
    }

    // ------------------------------------------------------------------------------------------------ the engine loads the file (or safely does not)
    private fun bytesOfModel(lex: BinaryLexicon): ByteArray = ByteArrayOutputStream().also { ContextModelFile.write(model(lex), it) }.toByteArray()

    private fun engineWith(listBytes: ByteArray, context: (() -> java.io.InputStream?)): GlideTyping {
        val e = GlideTyping({ listBytes }, Executor { it.run() }, loadContext = context)
        e.prepare(GlideEval.keysFor(), null, null)
        e.stats.onDecoded(1, true)
        return e
    }

    private val listBytes = LexiconFile.build(words.mapIndexed { i, w -> LexiconFile.Entry(w, 1_000_000_000L - i * 50_000_000L) }, emptyList())

    @Test fun theEngineLoadsTheModelFileAndSaysSo() {
        val bytes = bytesOfModel(LexiconFile.read(listBytes))
        val e = engineWith(listBytes) { ByteArrayInputStream(bytes) }
        assertTrue(e.ready)
        assertTrue(e.stats.line(), e.stats.line().contains("language model with"))
        assertEquals(-0.1 * ln10, e.contextLn("world", "hello", "say")!!.toDouble(), 0.03)
    }

    @Test fun withTooLittleMemoryFreeTheModelIsNotReadAndDiagnosticsSayWhy() {
        val bytes = bytesOfModel(LexiconFile.read(listBytes))
        val e = GlideTyping({ listBytes }, Executor { it.run() }, loadContext = { ByteArrayInputStream(bytes) }, contextMinFree = Long.MAX_VALUE)
        e.prepare(GlideEval.keysFor(), null, null); e.stats.onDecoded(1, true)
        assertTrue(e.ready)
        assertFalse(e.stats.line(), e.stats.line().contains("language model with"))
        assertTrue(e.stats.line(), e.stats.line().contains("language model NOT loaded: only"))
    }

    @Test fun noFileADamagedFileOrAFileForAnotherListIsNoModel() {
        val good = bytesOfModel(LexiconFile.read(listBytes))
        for ((label, open) in listOf<Pair<String, () -> java.io.InputStream?>>(
            "missing" to { null },
            "garbage" to { ByteArrayInputStream(ByteArray(500) { 7 }) },
            "cut short" to { ByteArrayInputStream(good.copyOf(good.size / 2)) },
            "throws" to { throw java.io.IOException("no such asset") },
        )) {
            val e = engineWith(listBytes, open)
            assertTrue("$label: the engine is ready", e.ready)
            assertFalse("$label: no model", e.stats.line().contains("language model with"))
        }
        // a model made for a longer list does not fit this one
        val other = LexiconFile.build((words + "extra").mapIndexed { i, w -> LexiconFile.Entry(w, 1_000_000_000L - i * 50_000_000L) }, emptyList())
        val foreign = bytesOfModel(LexiconFile.read(other))
        val e = engineWith(listBytes) { ByteArrayInputStream(foreign) }
        assertFalse(e.stats.line().contains("language model with"))
        assertNull(null)
    }
}
