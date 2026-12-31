package app.kestrel.browser.ui

import android.animation.ValueAnimator
import android.app.Activity
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import app.kestrel.core.input.BackspaceRepeat
import app.kestrel.core.input.glide.GlideTyping
import app.kestrel.core.input.glide.LexiconFile
import java.util.concurrent.Executor
import android.widget.FrameLayout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

/** The one-hand mini navigation panel (AR2): toggle and slide, the buttons, the bar, the small keyboard, the light-up. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class MiniNavTest {
    private class Rec : MiniNav.Listener {
        val calls = ArrayList<String>()
        val opened = ArrayList<Boolean>()
        override fun navBack() { calls.add("back") }
        override fun navHome() { calls.add("home") }
        override fun navForward() { calls.add("forward") }
        override fun navSubmit(text: String) { calls.add("go:$text") }
        override fun navOpenChanged(open: Boolean) { opened.add(open) }
        val habits = ArrayList<FloatArray>(); val savedWords = ArrayList<String>()
        override fun navGlideHabitChanged(habit: FloatArray) { habits.add(habit); this.habit = habit }
        override fun navGlideWordsChanged(text: String) { savedWords.add(text); wordsText = text }
        override fun navGlideHosts(done: (List<String>) -> Unit) { done(listOf("www.doraby.com", "pelisjuanita.com", "10.0.2.2")) }
        var titles: List<String> = emptyList()
        override fun navGlideTitles(done: (List<String>) -> Unit) { done(titles) }
        var geom: IntArray? = null; var geomSaves = 0
        override fun navGeometry(): IntArray? = geom
        override fun navGeometryChanged(g: IntArray?) { geom = g; geomSaves++ }
        var field: PageField? = null; var privateTab = false; val keyboard = ArrayList<Boolean>()
        override fun navPageField(): PageField? = field
        override fun navKeyboardChanged(showing: Boolean) { keyboard.add(showing) }
        override fun navPrivateTab() = privateTab
        var swoop = false; val swoopCalls = ArrayList<Boolean>()
        override fun navSwoop(open: Boolean): Boolean { swoopCalls.add(open); return swoop }
        var learnedText: String? = null; var wordsText = ""; var habit: FloatArray? = null
        override fun navGlideLearned(): String? = learnedText
        override fun navGlideLearnedSave(text: String) { learnedText = text.ifEmpty { null } }
        override fun navGlideWords(): String = wordsText
        override fun navGlideHabit(): FloatArray? = habit
    }

    /** A text field of a web page as the panel sees it: what is put in, taken off or pressed ends up in [text] and [log]. */
    private class FakeField(override var identity: Int = 1, override val password: Boolean = false, override val enterSubmits: Boolean = true, override val privateTab: Boolean = false, start: String = "") : PageField {
        val text = StringBuilder(start); val log = ArrayList<String>()
        override val label = "test"
        override fun insert(text: String) { this.text.append(text); log.add("+$text") }
        override fun deleteBefore(count: Int) { this.text.setLength(maxOf(0, this.text.length - count)); log.add("-$count") }
        override fun enter() { log.add("enter") }
        var moved = 0
        override fun moveCursor(delta: Int) { moved += delta; log.add("cursor$delta") }
    }

    private lateinit var activity: Activity
    private lateinit var frame: FrameLayout
    private lateinit var nav: MiniNav
    private val rec = Rec()
    private fun idle(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))

    @Before fun setUp() {
        activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        frame = FrameLayout(activity)
        activity.setContentView(frame)
        nav = MiniNav(activity, Pal(activity), rec)
        frame.addView(nav, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)) // like the activity: the whole page area
        relayout()
    }

    /** The system's "Animator duration scale" (developer options) for this process: hidden API, so by reflection; the owner runs with it at 0. */
    private fun animatorScale(v: Float) {
        try { ValueAnimator::class.java.getMethod("setDurationScale", Float::class.javaPrimitiveType).invoke(null, v) } catch (e: Exception) { throw AssertionError("cannot set the animator scale: $e") }
    }

    @After fun resetAnimatorScale() { animatorScale(1f) }

    private fun relayout() {
        frame.measure(View.MeasureSpec.makeMeasureSpec(600, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(900, View.MeasureSpec.EXACTLY))
        frame.layout(0, 0, 600, 900)
    }

    /** The slide's clock and frames, stepped by hand (Robolectric's own Choreographer jumps the clock). */
    private var now = 1000L
    private var pending: Runnable? = null
    private fun stepBy(ms: Long) { now += ms; val r = pending ?: return; pending = null; r.run() }
    private fun manualSlide() { nav.clock = { now }; nav.nextFrame = { pending = it } }

    @Test fun theToggleSlidesThePanelDownAndBackUpOnItsOwnClock() {
        animatorScale(0f) // the owner runs with animations OFF: a system animator would jump to its end at once
        manualSlide()
        assertFalse(nav.isOpen); assertFalse(nav.panelShownForTest)
        nav.pressToggleForTest()
        assertTrue(nav.isOpen); assertTrue(nav.panelShownForTest)
        val hidden = nav.panelOffsetForTest
        assertTrue("starts above the screen ($hidden)", hidden < 0f)
        stepBy(0); assertEquals("first frame: still hidden", hidden, nav.panelOffsetForTest, 0.5f)
        stepBy(60); val a = nav.panelOffsetForTest
        assertTrue("on its way ($a between $hidden and 0)", a > hidden && a < 0f)
        stepBy(60); val b = nav.panelOffsetForTest
        assertTrue("further on ($b after $a)", b > a && b < 0f)
        stepBy(200); assertEquals("arrived", 0f, nav.panelOffsetForTest, 0.5f)
        assertNull("no more frames wanted", pending)
        assertEquals(listOf(true), rec.opened)
        nav.pressToggleForTest()
        stepBy(0); stepBy(80); assertTrue("sliding back up", nav.panelOffsetForTest < 0f && nav.panelShownForTest)
        stepBy(200); assertFalse("hidden again", nav.panelShownForTest)
        assertEquals(listOf(true, false), rec.opened)
    }

    @Test fun theSlideHasItsOwnClockWhateverAndroidsAnimationScaleIs() {
        animatorScale(0f)
        nav.pressToggleForTest() // the real Choreographer this time
        assertTrue("a frame is wanted: the slide is not skipped when animations are off", nav.panelShownForTest && nav.panelOffsetForTest < 0f)
        idle(600)
        assertEquals(0f, nav.panelOffsetForTest, 0.5f)
    }

    @Test fun startingOpenOrClosedNeedsNoAnimation() {
        nav.setOpen(true, animate = false, notify = false)
        assertTrue(nav.isOpen && nav.panelShownForTest); assertEquals(0f, nav.panelOffsetForTest, 0f)
        assertTrue("restoring the remembered state is not a new choice", rec.opened.isEmpty())
        nav.setOpen(false, animate = false, notify = false)
        assertFalse(nav.panelShownForTest)
    }

    @Test fun theThreeButtonsDoWhatTheDockButtonsDo() {
        nav.setOpen(true, animate = false); relayout()
        nav.tapNavForTest("back"); nav.tapNavForTest("home"); nav.tapNavForTest("forward")
        assertEquals(listOf("back", "home", "forward"), rec.calls)
    }

    @Test fun aPressedButtonLightsUpForAMomentOnly() {
        nav.setOpen(true, animate = false); relayout()
        assertFalse(nav.backLit())
        nav.tapNavForTest("back")
        assertTrue("lit at once", nav.backLit())
        idle(100); assertTrue("still lit a moment later", nav.backLit())
        idle(60); assertFalse("and gone: a flash, not a state", nav.backLit())
        assertEquals(130L, MiniNav.FLASH_MS)
    }

    @Test fun buttonsDimWhereThereIsNothingToGoBackOrForwardTo() {
        nav.sync(canBack = false, canForward = false, homeShown = false, address = "")
        assertTrue(nav.backDim() && nav.forwardDim() && !nav.homeActive())
        nav.sync(canBack = true, canForward = true, homeShown = true, address = "https://a.example/")
        assertFalse(nav.backDim() || nav.forwardDim()); assertTrue(nav.homeActive())
    }

    @Test fun theBarSelectsTheWholeAddressAndOpensTheKeyboardAndTheFirstKeyReplacesIt() {
        nav.setOpen(true, animate = false); relayout()
        nav.sync(true, false, false, "https://doraby.com/movie/")
        assertEquals("what shows while the keyboard is shut: the address, tidied", "doraby.com/movie", nav.barTextForTest)
        nav.pressBarForTest()
        assertTrue(nav.keyboardShowing); assertTrue("everything selected", nav.selectedForTest)
        assertEquals("https://doraby.com/movie/", nav.barTextForTest)
        for (k in listOf("n", "e", "w")) assertTrue(nav.pressKeyForTest(k))
        assertEquals("new", nav.barTextForTest); assertFalse(nav.selectedForTest)
        assertTrue(nav.pressKeyForTest(".com")); assertEquals("new.com", nav.barTextForTest)
        assertTrue(nav.pressKeyForTest("⌫")); assertEquals("new.co", nav.barTextForTest)
        assertTrue(nav.pressKeyForTest("m")); assertTrue(nav.pressKeyForTest("Go"))
        assertEquals(listOf("go:new.com"), rec.calls)
        assertFalse("Go closes the keyboard", nav.keyboardShowing)
    }

    @Test fun shiftAndTheSymbolPage() {
        nav.setOpen(true, animate = false); relayout()
        nav.pressBarForTest()
        assertTrue(nav.pressKeyForTest("⇧")); assertTrue("the keys are upper case now", nav.pressKeyForTest("Q"))
        assertTrue(nav.pressKeyForTest("123")); assertTrue(nav.pressKeyForTest("7")); assertTrue("a digit keeps the symbols page", nav.pressKeyForTest("?"))
        assertTrue("one special character and the letters are back at once (Swoop M5, like Gboard)", nav.pressKeyForTest("q"))
        assertTrue(nav.pressKeyForTest("123")); assertTrue(nav.pressKeyForTest("abc")); assertTrue("abc still goes back by hand", nav.pressKeyForTest("w"))
        assertEquals("Q7?qw", nav.barTextForTest)
    }

    @Test fun theBackKeyClosesTheKeyboardBeforeAnythingElse() {
        nav.setOpen(true, animate = false); relayout()
        assertFalse("nothing to close yet", nav.onBackPressed())
        nav.pressBarForTest(); assertTrue(nav.keyboardShowing)
        assertTrue(nav.onBackPressed()); assertFalse(nav.keyboardShowing)
        assertFalse(nav.onBackPressed())
    }

    @Test fun withSwoopTheBarOpensTheFloatingSystemKeyboardInsteadOfTheOwnKeysAndAnotherTapPutsItAway() {
        rec.swoop = true
        nav.setOpen(true, animate = false); relayout()
        nav.pressBarForTest(); relayout()
        assertTrue(nav.swoopUp); assertFalse("the panel's own keys stay away", nav.keyboardShowing); assertEquals(listOf(true), rec.swoopCalls)
        assertEquals("Typing with the Swoop keyboard. Tap to put it away.", nav.barDescriptionForTest)
        nav.pressBarForTest(); assertFalse(nav.swoopUp); assertEquals(listOf(true, false), rec.swoopCalls)
        nav.pressBarForTest(); assertTrue("and again", nav.swoopUp)
        nav.setOpen(false, animate = false); assertFalse("hiding the panel puts Swoop away", nav.swoopUp); assertEquals(false, rec.swoopCalls.last())
    }

    /** Owner request 17: Swoop installed but not yet chosen: the activity asks Android to let the person choose it and then says so; the bar must not claim that Swoop is up. */
    @Test fun whileThePersonIsStillChoosingSwoopTheBarDoesNotClaimItIsUp() {
        rec.swoop = true
        nav.setOpen(true, animate = false); nav.pressBarForTest()
        assertTrue(nav.swoopUp)
        nav.swoopNotUp()
        assertFalse(nav.swoopUp); assertEquals("Address. Tap to type a new one.", nav.barDescriptionForTest)
        nav.pressBarForTest(); assertTrue("one tap opens it once Swoop is chosen", nav.swoopUp)
    }

    @Test fun whenSwoopIsNotTheChosenKeyboardTheBarOpensTheOwnKeysAsBefore() {
        rec.swoop = false
        nav.setOpen(true, animate = false); relayout()
        nav.pressBarForTest(); relayout()
        assertTrue(nav.keyboardShowing); assertFalse(nav.swoopUp); assertEquals("asked once, said no", listOf(true), rec.swoopCalls)
        nav.pressBarForTest(); assertFalse(nav.keyboardShowing)
    }

    @Test fun backIsNotSwallowedForSwoopBecauseAndroidClosesItsKeyboardFirst() {
        rec.swoop = true
        nav.setOpen(true, animate = false); relayout(); nav.pressBarForTest(); assertTrue(nav.swoopUp)
        assertFalse(nav.onBackPressed()); assertFalse("the panel forgets Swoop was up", nav.swoopUp)
        assertEquals("Address. Tap to type a new one.", nav.barDescriptionForTest)   // AH3 F32
    }

    @Test fun pressingTheBarAgainClosesTheKeyboardAndHidingThePanelDoesToo() {
        nav.setOpen(true, animate = false); relayout()
        nav.pressBarForTest(); nav.pressBarForTest(); assertFalse(nav.keyboardShowing)
        nav.pressBarForTest(); assertTrue(nav.keyboardShowing)
        nav.setOpen(false, animate = false)
        assertFalse("a hidden panel has no keyboard up", nav.keyboardShowing)
    }

    @Test fun anEmptyBarOpensWithNothingSelectedAndGoWithNothingTypedDoesNothing() {
        nav.setOpen(true, animate = false); relayout()
        nav.sync(false, false, true, "")
        nav.pressBarForTest()
        assertFalse(nav.selectedForTest)
        nav.pressKeyForTest("Go")
        assertTrue(rec.calls.isEmpty()); assertTrue(nav.keyboardShowing)
    }

    @Test fun whenTheFeatureIsUnavailableNothingShows() {
        nav.available = false
        assertEquals(View.GONE, nav.visibility)
        nav.available = true
        assertEquals(View.VISIBLE, nav.visibility)
    }

    @Test fun theBarDoesNotCatchTouchesOutsideItsViews() {
        // the panel is small and sits in the corner; the rest of MiniNav's area must stay the page's
        assertFalse("MiniNav itself is not clickable", nav.isClickable)
    }

    // ------------------------------------------------------------------ glide typing (AT1e)

    private val glideBytes = LexiconFile.build(
        listOf("hello" to 500L, "help" to 800L, "held" to 300L, "hell" to 300L, "world" to 900L, "word" to 1200L, "the" to 9000L, "she" to 2000L, "good" to 2000L, "to" to 7000L, "go" to 2500L)
            .map { LexiconFile.Entry(it.first, it.second) },
        emptyList(),
    )

    private fun openGlideKeyboard() {
        nav.glideFactory = { GlideTyping({ glideBytes }, Executor { it.run() }) }
        nav.setGlideEnabled(true)
        nav.setOpen(true, animate = false); relayout()
        nav.pressBarForTest(); relayout(); idle(50)
    }

    /** A finger path over the letters of [word]: straight from key centre to key centre, a touch every few pixels. */
    private fun fingerPath(word: String): List<Pair<Float, Float>> {
        val centres = ArrayList<Pair<Float, Float>>()
        for (ch in word) { val c = nav.keyCenterForTest(ch.toString()) ?: error("no key $ch"); if (centres.isEmpty() || centres.last() != c) centres.add(c) }
        val out = ArrayList<Pair<Float, Float>>(); out.add(centres[0])
        for (i in 1 until centres.size) {
            val (ax, ay) = centres[i - 1]; val (bx, by) = centres[i]
            val steps = Math.max(2, (Math.hypot((bx - ax).toDouble(), (by - ay).toDouble()) / 4).toInt())
            for (s in 1..steps) out.add(ax + (bx - ax) * s / steps to ay + (by - ay) * s / steps)
        }
        return out
    }

    private fun glideWord(word: String) {
        val pts = fingerPath(word)
        nav.touchKeysForTest(MotionEvent.ACTION_DOWN, pts.first().first, pts.first().second)
        for (p in pts.drop(1).dropLast(1)) nav.touchKeysForTest(MotionEvent.ACTION_MOVE, p.first, p.second)
        nav.touchKeysForTest(MotionEvent.ACTION_UP, pts.last().first, pts.last().second)
        idle(20)
    }

    private fun tapKey(label: String, dx: Float = 0f) {
        val (x, y) = nav.keyCenterForTest(label)!!
        nav.touchKeysForTest(MotionEvent.ACTION_DOWN, x, y)
        if (dx != 0f) nav.touchKeysForTest(MotionEvent.ACTION_MOVE, x + dx / 2, y)
        nav.touchKeysForTest(MotionEvent.ACTION_UP, x + dx, y)
        idle(20)
    }

    @Test fun aGlideTypesTheWordWithASpaceAndShowsTheOtherGuessesAboveTheKeys() {
        openGlideKeyboard()
        assertEquals(Math.round(161f * 1f) + 30, nav.keysHeightForTest) // the strip adds its height
        glideWord("hello")
        assertEquals("hello ", nav.barTextForTest)
        assertEquals("hello", nav.candidatesForTest.firstOrNull())
        assertTrue(nav.candidatesForTest.size in 2..3)
    }

    @Test fun theFirstGlideReplacesTheSelectedAddressAndTheNextOnesFollowIt() {
        nav.sync(true, false, false, "https://doraby.com/movie/")
        openGlideKeyboard()
        assertTrue(nav.selectedForTest)
        glideWord("world")
        assertEquals("world ", nav.barTextForTest)
        glideWord("hello")
        assertEquals("world hello ", nav.barTextForTest)
    }

    @Test fun aPlainTapStillTypesALetterAndSoDoesATapThatDriftsALittle() {
        openGlideKeyboard()
        tapKey("h"); assertEquals("h", nav.barTextForTest)
        tapKey("e", dx = 3f); assertEquals("a drift inside the key is still the key that was pressed", "he", nav.barTextForTest)
        assertTrue("no glide happened: no guesses", nav.candidatesForTest.isEmpty())
    }

    @Test fun aGlideAfterTypedLettersStartsANewWord() {
        openGlideKeyboard()
        tapKey("a")
        glideWord("world")
        assertEquals("a world ", nav.barTextForTest)
    }

    @Test fun oneBackspaceRightAfterAGlideRemovesTheWholeWordAndIsCounted() {
        openGlideKeyboard()
        glideWord("hello"); glideWord("world")
        assertTrue(nav.pressKeyForTest("⌫"))
        assertEquals("hello ", nav.barTextForTest)
        assertTrue("the guesses go with the word", nav.candidatesForTest.isEmpty())
        assertTrue(nav.glideLine(), nav.glideLine().contains("deleted right away 1"))
        assertTrue(nav.pressKeyForTest("⌫"))
        assertEquals("hello", nav.barTextForTest) // now a letter at a time
    }

    @Test fun aDeletedWordThatComesUpFirstAgainOnARetryGoesToSecondPlace() {
        openGlideKeyboard()
        glideWord("hello")
        assertEquals("hello", nav.candidatesForTest.first())
        nav.pressKeyForTest("\u232b")                 // it was wrong for this person ...
        assertEquals("", nav.barTextForTest)
        glideWord("hello")                             // ... and they glide it once more: the same word again is not what they want
        val strip = nav.candidatesForTest
        assertTrue("the next guess leads: $strip", strip.size >= 2 && strip[0] != "hello")
        assertEquals("the deleted word stays in the strip, second", "hello", strip[1])
        assertEquals("${strip[0]} ", nav.barTextForTest)
        assertTrue(nav.glideLine(), nav.glideLine().contains("went to second place 1 times"))
        val (x, y) = nav.chipCenterForTest(1)!!        // they did mean it after all: one tap brings it back
        nav.touchKeysForTest(MotionEvent.ACTION_DOWN, x, y); nav.touchKeysForTest(MotionEvent.ACTION_UP, x, y); idle(20)
        assertEquals("hello ", nav.barTextForTest)
    }

    @Test fun aGlideLongAfterTheDeletionOrOfAnotherWordIsNotARetry() {
        openGlideKeyboard()
        glideWord("hello"); nav.pressKeyForTest("\u232b")
        idle(MiniNav.RETRY_MS + 500)                   // much later: a new thought
        glideWord("hello")
        assertEquals("hello", nav.candidatesForTest.first()); assertEquals("hello ", nav.barTextForTest)
        nav.pressKeyForTest("\u232b")
        glideWord("world")                             // another word right after a deletion: nothing to demote
        assertEquals("world", nav.candidatesForTest.first())
        assertFalse(nav.glideLine(), nav.glideLine().contains("second place"))
    }

    @Test fun aGuessInTheStripReplacesTheWordAndIsCounted() {
        openGlideKeyboard()
        glideWord("word")
        val second = nav.candidatesForTest.getOrNull(1)
        // the path of "word" can also be "world": whichever the second guess is, tapping it swaps the word
        assertNotNull("a second guess", second)
        val (cx, cy) = nav.chipCenterForTest(1)!!
        nav.touchKeysForTest(MotionEvent.ACTION_DOWN, cx, cy); nav.touchKeysForTest(MotionEvent.ACTION_UP, cx, cy); idle(20)
        assertEquals("$second ", nav.barTextForTest)
        assertEquals(second, nav.candidatesForTest.first()) // the picked one leads the strip now
        assertTrue(nav.glideLine(), nav.glideLine().contains("another candidate picked 1"))
    }

    @Test fun aPathThatFitsNoWordStillTypesTheClosestOneNeverNoWordFits() {   // owner R19d: a glide always answers
        openGlideKeyboard()
        val (px, py) = nav.keyCenterForTest("p")!!; val (mx, my) = nav.keyCenterForTest("z")!!
        nav.touchKeysForTest(MotionEvent.ACTION_DOWN, px, py)
        for (s in 1..20) nav.touchKeysForTest(MotionEvent.ACTION_MOVE, px + (mx - px) * s / 20, py + (my - py) * s / 20)
        nav.touchKeysForTest(MotionEvent.ACTION_UP, mx, my); idle(20)
        assertTrue("the closest word is typed, with its space: '${nav.barTextForTest}'", nav.barTextForTest.endsWith(" ") && nav.barTextForTest.trim().isNotEmpty())
        assertTrue("and the strip has guesses to pick from", nav.candidatesForTest.isNotEmpty())
    }

    @Test fun withGlideTypingOffThereIsNoStripAndTheKeysBehaveAsBefore() {
        nav.setGlideEnabled(false)
        nav.setOpen(true, animate = false); relayout(); nav.pressBarForTest(); relayout()
        assertEquals(161, nav.keysHeightForTest)
        val (hx, hy) = nav.keyCenterForTest("h")!!; val (ox, oy) = nav.keyCenterForTest("o")!!
        nav.touchKeysForTest(MotionEvent.ACTION_DOWN, hx, hy); nav.touchKeysForTest(MotionEvent.ACTION_MOVE, ox, oy); nav.touchKeysForTest(MotionEvent.ACTION_UP, ox, oy)
        assertEquals("the keyboard behaves as before: the key the finger lifts on", "o", nav.barTextForTest)
        assertTrue(nav.candidatesForTest.isEmpty())
        assertTrue(nav.glideLine().contains("off"))
    }

    @Test fun wordsTypedLetterByLetterAreRememberedAfterGoButKnownOnesAreNot() {
        openGlideKeyboard()
        for (ch in "kestrel") tapKey(ch.toString())
        nav.pressKeyForTest("Go")
        idle(50)
        assertTrue("saved: ${rec.savedWords}", rec.savedWords.isNotEmpty() && rec.savedWords.last().contains("kestrel"))
    }

    @Test fun theLineForDiagnosticsSaysWhenItWasNotUsed() {
        assertTrue(nav.glideLine().contains("off"))
        openGlideKeyboard()
        assertTrue(nav.glideLine().contains("word list") || nav.glideLine().contains("not used yet"))
    }

    // ------------------------------------------------------------------ typing into the page's own text field (AU3)

    private fun openKeyboardWith(f: PageField?, glide: Boolean = false) {
        rec.field = f
        if (glide) { nav.glideFactory = { GlideTyping({ glideBytes }, Executor { it.run() }) }; nav.setGlideEnabled(true) }
        nav.setOpen(true, animate = false); relayout()
        nav.pressBarForTest(); relayout(); idle(50)
    }

    @Test fun withAFieldFocusedTheKeysTypeIntoItAndNotIntoTheAddressBar() {
        nav.sync(true, false, false, "https://www.example.com/")
        val f = FakeField()
        openKeyboardWith(f)
        assertTrue(nav.typesIntoPage)
        assertEquals("the address is not selected and not in the bar", "", nav.barTextForTest)
        assertFalse(nav.selectedForTest)
        nav.pressKeyForTest("h"); nav.pressKeyForTest("i")
        assertEquals("hi", f.text.toString()); assertEquals("hi", nav.barTextForTest)
        assertTrue("nothing is searched or opened", rec.calls.none { it.startsWith("go:") })
        assertEquals("the system keyboard is told to stay down", listOf(true), rec.keyboard)
    }

    @Test fun goPressesEnterInTheFieldAndAOneLineFieldClosesTheKeyboard() {
        val f = FakeField(); openKeyboardWith(f)
        nav.pressKeyForTest("h"); nav.pressKeyForTest("i"); nav.pressKeyForTest("Go")
        assertEquals(listOf("+h", "+i", "enter"), f.log)
        assertFalse("a field whose Enter submits closes the keyboard", nav.keyboardShowing)
        assertTrue("and nothing was searched", rec.calls.none { it.startsWith("go:") })
        assertEquals(listOf(true, false), rec.keyboard)
    }

    @Test fun goWithNothingTypedStillPressesEnterInTheField() {
        val f = FakeField(); openKeyboardWith(f)
        nav.pressKeyForTest("Go")
        assertEquals(listOf("enter"), f.log)
    }

    @Test fun aTextAreaKeepsTheKeyboardOpenForTheNextLine() {
        val f = FakeField(enterSubmits = false); openKeyboardWith(f)
        nav.pressKeyForTest("a"); nav.pressKeyForTest("Go"); nav.pressKeyForTest("b")
        assertEquals(listOf("+a", "enter", "+b"), f.log)
        assertTrue(nav.keyboardShowing); assertEquals("a new line starts from an empty text", "b", nav.barTextForTest)
    }

    @Test fun backspaceTakesOffWhatWasTypedAndThenTheFieldsOwnText() {
        val f = FakeField(start = "abc"); openKeyboardWith(f)
        nav.pressKeyForTest("⌫")  // nothing typed here: the field's own text goes
        assertEquals("ab", f.text.toString())
        nav.pressKeyForTest("x"); nav.pressKeyForTest("⌫")
        assertEquals("ab", f.text.toString()); assertEquals(listOf("-1", "+x", "-1"), f.log)
    }

    @Test fun aGlideGoesIntoTheFieldWithItsSpacesAndOneBackspaceTakesTheWholeWord() {
        val f = FakeField(); openKeyboardWith(f, glide = true)
        glideWord("hello")
        assertEquals("hello ", f.text.toString()); assertEquals("hello ", nav.barTextForTest)
        glideWord("world")
        assertEquals("hello world ", f.text.toString())
        nav.pressKeyForTest("⌫")
        assertEquals("one Backspace takes the whole glided word", "hello ", f.text.toString())
    }

    @Test fun aGuessFromTheStripReplacesTheWordInTheField() {
        val f = FakeField(); openKeyboardWith(f, glide = true)
        glideWord("hello")
        val second = nav.candidatesForTest[1]
        val (x, y) = nav.chipCenterForTest(1)!!
        nav.touchKeysForTest(MotionEvent.ACTION_DOWN, x, y); nav.touchKeysForTest(MotionEvent.ACTION_UP, x, y)
        assertEquals("$second ", f.text.toString()); assertEquals("$second ", nav.barTextForTest)
    }

    @Test fun aPasswordFieldShowsDotsAndIsNeverLearnedFromAndHasNoGlideStrip() {
        val f = FakeField(password = true); openKeyboardWith(f, glide = true)
        for (ch in "secret") nav.pressKeyForTest(ch.toString())
        assertEquals("secret", f.text.toString())
        assertEquals("\u2022\u2022\u2022\u2022\u2022\u2022", nav.barTextForTest)
        nav.pressKeyForTest("Go"); idle(50)
        assertTrue("nothing learned from a password: ${rec.savedWords}", rec.savedWords.isEmpty())
    }

    @Test fun nothingIsLearnedInAPrivateTabNeitherInAFieldNorInTheAddressBar() {
        rec.privateTab = true
        val f = FakeField(); openKeyboardWith(f, glide = true)
        for (ch in "kestrel") nav.pressKeyForTest(ch.toString())
        nav.pressKeyForTest("Go"); idle(50)
        assertTrue("field: ${rec.savedWords}", rec.savedWords.isEmpty())
        rec.field = null; nav.pressBarForTest(); idle(20)
        for (ch in "kestrel") nav.pressKeyForTest(ch.toString())
        nav.pressKeyForTest("Go"); idle(50)
        assertTrue("address: ${rec.savedWords}", rec.savedWords.isEmpty())
    }

    // KPV1 (owner 2026-11-28: "never learn anything for the keyboard when i am actively using a private tab ... like gboard incognito"): the moment the words are handed to the memory must not decide it

    @Test fun aTextTypedInAPrivateTabIsNotLearnedEvenWhenARegularTabIsInFrontWhenItIsHandedOver() {
        rec.privateTab = true
        rec.field = null; nav.pressBarForTest(); idle(20)
        for (ch in "kestrel") nav.pressKeyForTest(ch.toString())
        rec.privateTab = false            // the person moved to a regular tab before pressing Go (the tab tray, the corner panel)
        nav.pressKeyForTest("Go"); idle(50)
        assertTrue("learned from a private tab: ${rec.savedWords}", rec.savedWords.isEmpty())
        assertNull("nothing about the thumb or the shape either", rec.habit)
    }

    @Test fun aTextTypedInAPrivateFieldIsNotLearnedWhenTheKeyboardClosesInARegularTab() {
        rec.privateTab = true
        val f = FakeField(); openKeyboardWith(f, glide = true)
        for (ch in "kestrel") nav.pressKeyForTest(ch.toString())
        rec.privateTab = false
        nav.closeKeyboard(); idle(50)
        assertTrue("learned from a private tab: ${rec.savedWords}", rec.savedWords.isEmpty())
    }

    @Test fun theNextTextInARegularTabIsLearnedAgainSoPrivateUseIsNotSticky() {
        rec.privateTab = true
        rec.field = null; nav.pressBarForTest(); idle(20)
        for (ch in "kestrel") nav.pressKeyForTest(ch.toString())
        nav.pressKeyForTest("Go"); idle(50)
        assertTrue(rec.savedWords.isEmpty())
        rec.privateTab = false
        val f = FakeField(); openKeyboardWith(f, glide = true)
        for (ch in "kestrel") nav.pressKeyForTest(ch.toString())
        nav.closeKeyboard(); idle(50)
        assertTrue("a regular tab learns as before: ${rec.savedWords}", rec.savedWords.isNotEmpty() && rec.savedWords.last().contains("kestrel"))
    }

    @Test fun theStripSaysNothingIsLearnedOnlyWhileAPrivateTabIsInUse() {
        rec.privateTab = false
        val f = FakeField(); openKeyboardWith(f)
        assertFalse(nav.privateNow())
        rec.privateTab = true
        assertTrue(nav.privateNow())
        rec.privateTab = false
        nav.closeKeyboard(); idle(20)
        assertFalse(nav.privateNow())
    }

    @Test fun wordsTypedIntoAFieldAreRememberedWhenTheKeyboardClosesAndNotCountedTwiceAfterGo() {
        val f = FakeField(); openKeyboardWith(f, glide = true)
        for (ch in "kestrel") nav.pressKeyForTest(ch.toString())
        nav.closeKeyboard(); idle(50)
        assertTrue("saved: ${rec.savedWords}", rec.savedWords.isNotEmpty() && rec.savedWords.last().contains("kestrel"))
        val n = rec.savedWords.size
        rec.field = FakeField(); nav.pressBarForTest(); idle(20)
        for (ch in "kestrel") nav.pressKeyForTest(ch.toString())
        nav.pressKeyForTest("Go"); idle(50)      // Go learns, then the keyboard closes: the same text is not handed over again
        assertTrue("a second round counted once: ${rec.savedWords.size} vs $n", rec.savedWords.size - n <= 1)
    }

    @Test fun whenTheFieldGoesAwayTheBarIsTheAddressBarAgain() {
        nav.sync(true, false, false, "https://www.example.com/")
        val f = FakeField(); openKeyboardWith(f)
        nav.pressKeyForTest("a"); nav.pressKeyForTest("b")
        rec.field = null; nav.pageFieldChanged()
        assertFalse(nav.typesIntoPage)
        assertEquals("the address is selected again", "https://www.example.com/", nav.barTextForTest)
        assertTrue(nav.selectedForTest)
        nav.pressKeyForTest("c")
        assertEquals("ab", f.text.toString()); assertEquals("c", nav.barTextForTest)
    }

    @Test fun anotherFieldStartsFromAnEmptyText() {
        val one = FakeField(identity = 1); openKeyboardWith(one)
        nav.pressKeyForTest("a"); nav.pressKeyForTest("b")
        val two = FakeField(identity = 2); rec.field = two
        nav.pressKeyForTest("c")
        assertEquals("ab", one.text.toString()); assertEquals("c", two.text.toString()); assertEquals("c", nav.barTextForTest)
    }

    @Test fun aFieldThatGetsFocusWhileTheKeyboardIsOpenTakesTheKeys() {
        nav.sync(true, false, false, "https://www.example.com/")
        openKeyboardWith(null)
        assertFalse(nav.typesIntoPage); assertTrue(nav.selectedForTest)
        val f = FakeField(); rec.field = f; nav.pageFieldChanged()
        assertTrue(nav.typesIntoPage); assertFalse(nav.selectedForTest); assertEquals("", nav.barTextForTest)
        nav.pressKeyForTest("x")
        assertEquals("x", f.text.toString())
    }

    @Test fun withoutAFieldTheBarBehavesExactlyAsBefore() {
        nav.sync(true, false, false, "https://www.example.com/")
        openKeyboardWith(null)
        assertFalse(nav.typesIntoPage); assertTrue(nav.selectedForTest)
        nav.pressKeyForTest("k"); nav.pressKeyForTest("Go")
        assertEquals(listOf("go:k"), rec.calls.filter { it.startsWith("go:") })
    }

    @Test fun theBarSaysWhereTheKeysGo() {
        openKeyboardWith(FakeField())
        assertTrue(nav.barDescriptionForTest, nav.barDescriptionForTest.contains("text field of the page"))
        nav.closeKeyboard()
        assertTrue(nav.barDescriptionForTest.contains("Address"))
    }

    @Test fun theLineForDiagnosticsCountsFieldAndAddressOpeningsAndWhatWasSent() {
        assertTrue(nav.fieldLine(), nav.fieldLine().contains("not opened yet"))
        val f = FakeField(); openKeyboardWith(f)
        nav.pressKeyForTest("h"); nav.pressKeyForTest("i"); nav.pressKeyForTest("Go")
        val line = nav.fieldLine()
        assertTrue(line, line.contains("opened 1 times with a page field focused") && line.contains("2 characters sent") && line.contains("Enter pressed 1 times") && line.contains("last: test") && line.contains("0 times for the address bar"))
        rec.field = null; nav.pressBarForTest(); idle(20)
        assertTrue(nav.fieldLine(), nav.fieldLine().contains("1 times for the address bar"))
    }

    @Test fun aGuessThePersonPickedCountsOnceItIsKeptAndNotWhenTheyDeleteItRightAway() {
        openGlideKeyboard()
        glideWord("hello")
        val (x, y) = nav.chipCenterForTest(1)!!
        nav.touchKeysForTest(MotionEvent.ACTION_DOWN, x, y); nav.touchKeysForTest(MotionEvent.ACTION_UP, x, y)
        assertFalse("picked, but not yet kept: nothing learned so far: ${nav.glideLine()}", nav.glideLine().contains("learned"))
        nav.pressKeyForTest("\u232b")   // Backspace right after the pick: it was wrong too
        nav.closeKeyboard(); idle(20)
        assertFalse("a picked word that was deleted at once is not learned: ${nav.glideLine()}", nav.glideLine().contains("learned"))
    }

    @Test fun aGuessThePersonPickedIsLearnedWhenTheyCarryOnTyping() {
        openGlideKeyboard()
        glideWord("hello")
        val (x, y) = nav.chipCenterForTest(1)!!
        nav.touchKeysForTest(MotionEvent.ACTION_DOWN, x, y); nav.touchKeysForTest(MotionEvent.ACTION_UP, x, y)
        glideWord("world")               // carrying on keeps the picked word
        nav.closeKeyboard(); idle(20)
        assertTrue("the kept words were learned: ${nav.glideLine()}", nav.glideLine().contains("learned 2 words"))
    }

    // ------------------------------------------------------------------ the space key slides the text cursor (AY3, owner message 39)

    /** A finger that goes down on the space key, slides [dxDp] sideways in a few steps and lifts. */
    private fun slideSpace(dxDp: Float, steps: Int = 6) {
        val (x, y) = nav.keyCenterForTest("space")!!
        val dx = dxDp * d
        nav.touchKeysForTest(MotionEvent.ACTION_DOWN, x, y)
        for (i in 1..steps) nav.touchKeysForTest(MotionEvent.ACTION_MOVE, x + dx * i / steps, y)
        nav.touchKeysForTest(MotionEvent.ACTION_UP, x + dx, y)
        idle(20)
    }

    @Test fun slidingOverTheSpaceKeyMovesTheCursorInTheAddressBarAndTypesNoSpace() {
        openKeyboardWith(null)
        for (ch in "hello") nav.pressKeyForTest(ch.toString())
        assertEquals(5, nav.cursorForTest)
        slideSpace(-34f) // about three characters to the left (one step is 11 dp, the slide starts after 10 dp)
        assertEquals("no space was typed", "hello", nav.barTextForTest)
        assertTrue("the cursor moved left: ${nav.cursorForTest}", nav.cursorForTest in 1..3)
        val at = nav.cursorForTest
        nav.pressKeyForTest("x")
        assertEquals("typing goes in at the cursor", "hello".substring(0, at) + "x" + "hello".substring(at), nav.barTextForTest)
        slideSpace(120f)
        assertEquals("a long slide to the right stops at the end", nav.barTextForTest.length, nav.cursorForTest)
    }

    @Test fun aTapOnTheSpaceKeyStillTypesASpaceAndSoDoesATinyWiggle() {
        openKeyboardWith(null)
        nav.pressKeyForTest("a")
        val (x, y) = nav.keyCenterForTest("space")!!
        nav.touchKeysForTest(MotionEvent.ACTION_DOWN, x, y); nav.touchKeysForTest(MotionEvent.ACTION_UP, x, y); idle(20)
        assertEquals("a ", nav.barTextForTest)
        nav.touchKeysForTest(MotionEvent.ACTION_DOWN, x, y); nav.touchKeysForTest(MotionEvent.ACTION_MOVE, x + 4f * d, y); nav.touchKeysForTest(MotionEvent.ACTION_UP, x + 5f * d, y); idle(20)
        assertEquals("a wiggle under the slide distance is still a space", "a  ", nav.barTextForTest)
        assertEquals(3, nav.cursorForTest)
    }

    @Test fun slidingOverTheSpaceKeyMovesThePagesOwnCaretAndTheNextLettersGoThere() {
        val f = FakeField(); openKeyboardWith(f)
        nav.pressKeyForTest("a"); nav.pressKeyForTest("b")
        slideSpace(-30f)
        assertTrue("the page's caret moved left: ${f.log}", f.moved in -3..-1)
        assertTrue("nothing was typed by the slide: ${f.log}", f.log.none { it == "+ " } && f.log.take(2) == listOf("+a", "+b"))
        assertEquals("the bar starts from an empty text again", "", nav.barTextForTest)
        nav.pressKeyForTest("c")
        assertEquals("c", nav.barTextForTest); assertEquals("+c", f.log.last())
        slideSpace(40f)
        assertTrue("and right again: ${f.moved}", f.moved > -3)
    }

    @Test fun theSlideOnTheSymbolsPageAndWithAGlideShownWorksToo() {
        openGlideKeyboard()
        glideWord("hello")                                // a word in the bar, with the guesses above the keys
        slideSpace(-25f)
        assertTrue("the guesses go away when the cursor moves", nav.candidatesForTest.isEmpty())
        assertEquals("hello ", nav.barTextForTest)
        nav.pressKeyForTest("\u232b")                    // Backspace now takes ONE character (the glide is no longer the last thing)
        assertTrue(nav.barTextForTest, nav.barTextForTest.length == "hello ".length - 1)
    }

    // ------------------------------------------------------------------ the shape of a glide is learned (AX1, owner message 38)

    private fun exportText(): String { var t = ""; nav.exportLearned { t = it }; return t }
    private fun shapeLines(text: String) = text.lines().filter { it.startsWith("s ") }

    @Test fun aKeptGlideIsRememberedWithItsShapeAndGoesIntoTheExportFile() {
        openGlideKeyboard()
        glideWord("hello")
        nav.closeKeyboard(); idle(20) // the word stays: its shape is learned
        val text = exportText()
        assertTrue(text, text.startsWith("KESTREL-KEYBOARD-LEARNING 1\n"))
        assertTrue(text, shapeLines(text).any { it.startsWith("s hello 1.00 ") })
        assertTrue(nav.glideLine(), nav.glideLine().contains("1 glide shapes of 1 words remembered"))
    }

    // ------------------------------------------------------------------ R40-6: ONE learning rule with Swoop (core GlideLearning)

    // counts in the proportions and at the scale of the real list (about 3e11): "ave" is about 20 000 times rarer than "and", the rarity at which a kept glide teaches almost nothing
    private val rareBytes = LexiconFile.build(
        listOf("the" to 120_000_000_000L, "and" to 60_000_000_000L, "ave" to 3_000_000L, "ace" to 2_000_000L).map { LexiconFile.Entry(it.first, it.second) },
        emptyList(),
    )

    @Test fun aKeptGlideOfARareLookAlikeIsLearnedOnlyLightlyLikeInSwoop() {
        nav.glideFactory = { GlideTyping({ rareBytes }, Executor { it.run() }) }
        nav.setGlideEnabled(true); nav.setOpen(true, animate = false); relayout(); nav.pressBarForTest(); relayout(); idle(50)
        glideWord("ave")
        assertEquals("precondition: the glide gives ave", "ave", nav.candidatesForTest.first())
        nav.closeKeyboard(); idle(20)                                    // the word stays
        val w = app.kestrel.core.input.glide.LearnedExport.read(exportText())!!.model.weightOf("ave")
        assertTrue("a kept rare look-alike teaches a light lesson, never a full use (the loop that made ave, access and yo grow): $w", w < 0.5f)
    }

    @Test fun aGuessPickedFromTheStripKeepsTheShapeUnderThePickedWord() {
        openGlideKeyboard()
        glideWord("hello")
        val picked = nav.candidatesForTest[1]
        val (x, y) = nav.chipCenterForTest(1)!!
        nav.touchKeysForTest(MotionEvent.ACTION_DOWN, x, y); nav.touchKeysForTest(MotionEvent.ACTION_UP, x, y)
        glideWord("world")               // carrying on keeps the picked word
        nav.closeKeyboard(); idle(20)
        val lines = shapeLines(exportText())
        assertTrue("the picked word's shape counts three times: $lines", lines.any { it.startsWith("s $picked 3.00 ") })
        assertFalse("the guess that was not wanted has none: $lines", lines.any { it.startsWith("s hello ") })
    }

    @Test fun aDeletedGlideAndTheWordTypedLetterByLetterInItsPlaceKeepTheShape() {
        openGlideKeyboard()
        glideWord("world")
        nav.pressKeyForTest("\u232b")                    // it was wrong ...
        for (ch in "world") nav.pressKeyForTest(ch.toString())   // ... and this is what they meant, typed
        nav.pressKeyForTest("space"); idle(20)
        val lines = shapeLines(exportText())
        assertTrue("$lines", lines.any { it.startsWith("s world 3.00 ") })
    }

    @Test fun aDifferentWordTypedAfterADeletionIsNotWhatTheDeletedGlideMeant() {
        openGlideKeyboard()
        glideWord("world")
        nav.pressKeyForTest("\u232b")
        for (ch in "good") nav.pressKeyForTest(ch.toString())
        nav.pressKeyForTest("space"); idle(20)
        assertTrue(shapeLines(exportText()).toString(), shapeLines(exportText()).isEmpty())
    }

    @Test fun twoLettersAreNeededAndOnlyTheFirstWordCountsAndNotMuchLater() {
        openGlideKeyboard()
        glideWord("world"); nav.pressKeyForTest("\u232b")
        nav.pressKeyForTest("w"); nav.pressKeyForTest("space")    // one letter is not a word
        for (ch in "world") nav.pressKeyForTest(ch.toString())
        nav.pressKeyForTest("space"); idle(20)
        assertTrue("the watch ended at the first space", shapeLines(exportText()).isEmpty())
        glideWord("world"); nav.pressKeyForTest("\u232b")
        idle(MiniNav.RETYPE_MS + 1000)
        for (ch in "world") nav.pressKeyForTest(ch.toString())
        nav.pressKeyForTest("space"); idle(20)
        assertTrue("much later it is a new thought", shapeLines(exportText()).isEmpty())
    }

    @Test fun nothingAboutTheShapeIsLearnedInAPrivateTab() {
        rec.privateTab = true
        openGlideKeyboard()
        glideWord("hello"); glideWord("world"); nav.closeKeyboard(); idle(20)
        assertTrue(shapeLines(exportText()).toString(), shapeLines(exportText()).isEmpty())
    }

    @Test fun forgettingWipesTheShapesAndAnImportBringsThemBack() {
        openGlideKeyboard()
        glideWord("hello"); nav.closeKeyboard(); idle(20)
        val file = exportText()
        assertTrue(shapeLines(file).isNotEmpty())
        nav.forgetLearned(); idle(20)
        assertTrue(shapeLines(exportText()).isEmpty())
        var summary: app.kestrel.core.input.glide.LearnedExport.Summary? = null
        nav.importLearned(file) { summary = it }; idle(50)
        assertNotNull(summary)
        assertTrue(shapeLines(exportText()).any { it.startsWith("s hello ") })
        var bad: app.kestrel.core.input.glide.LearnedExport.Summary? = summary
        nav.importLearned("not an export") { bad = it }
        assertNull(bad)
    }

    @Test fun exportAndImportWorkWithoutOpeningTheKeyboardThisRun() {
        // the keyboard was never opened: the saved files are read and written directly
        val a = app.kestrel.core.input.glide.PersonalModel(); a.add(null, "hello", 4f)
        rec.learnedText = a.serialize(); rec.wordsText = "doraby 3"; rec.habit = floatArrayOf(0.1f, 0.2f)
        val out = exportText()
        val back = app.kestrel.core.input.glide.LearnedExport.read(out)!!
        assertEquals(4f, back.model.weightOf("hello"), 0.01f); assertEquals(0.1f, back.habit!![0], 0.001f); assertEquals(listOf("doraby" to 3), back.ownWords)
        rec.learnedText = null; rec.wordsText = ""; rec.habit = null
        var summary: app.kestrel.core.input.glide.LearnedExport.Summary? = null
        nav.importLearned(out) { summary = it }
        assertNotNull(summary)
        assertEquals(4f, app.kestrel.core.input.glide.PersonalModel.parse(rec.learnedText!!).weightOf("hello"), 0.01f)
        assertTrue(rec.wordsText, rec.wordsText.contains("doraby")); assertEquals(0.1f, rec.habit!![0], 0.001f)
    }

    // ------------------------------------------------------------------ resize and detach (AV1)

    private val d: Float get() = activity.resources.displayMetrics.density

    /** A finger that goes down, moves in [steps] steps and lifts: through the real dispatch of the page area, as the activity hands it on. */
    private fun dragFromTo(x0: Float, y0: Float, x1: Float, y1: Float, steps: Int = 8, startAt: Long = SystemClock.uptimeMillis()): Boolean {
        val down = nav.dispatchTouchEvent(MotionEvent.obtain(startAt, startAt, MotionEvent.ACTION_DOWN, x0, y0, 0))
        for (i in 1..steps) nav.dispatchTouchEvent(MotionEvent.obtain(startAt, startAt + i * 16L, MotionEvent.ACTION_MOVE, x0 + (x1 - x0) * i / steps, y0 + (y1 - y0) * i / steps, 0))
        nav.dispatchTouchEvent(MotionEvent.obtain(startAt, startAt + (steps + 1) * 16L, MotionEvent.ACTION_UP, x1, y1, 0))
        relayout()
        return down
    }

    private fun gripPoint(): Pair<Float, Float> { val o = nav.outlineForTest(); return (o[0] + o[2]) / 2f to o[1] - MiniNav.BAND_DP * d / 2f }
    private fun cornerPoint(right: Boolean, bottom: Boolean): Pair<Float, Float> { val o = nav.outlineForTest(); return (if (right) o[2] - 2f else o[0] + 2f) to (if (bottom) o[3] - 2f else o[1] + 2f) }
    private fun openPanel() { nav.setOpen(true, animate = false); relayout() }

    @Test fun thePanelStartsDockedUnderTheCornerWhereItAlwaysWas() {
        openPanel()
        val o = nav.outlineForTest()
        assertEquals("6 dp from the right edge", 600f - 6f * d, o[2].toFloat(), 1.5f)
        assertEquals("under the 72 dp square of the corner", 72f * d, o[1].toFloat(), 1.5f)
        assertFalse(nav.isDetached); assertFalse(nav.isResized)
    }

    @Test fun theFrameInsideTheOutlineIsStillSixDpAfterTheColoursAreApplied() {
        openPanel()
        assertEquals(6, nav.frameForTest())
        nav.applyPal(Pal(activity)) // setting the background again must not take the frame away (it did once: the background's inset replaced the padding)
        assertEquals(6, nav.frameForTest())
    }

    @Test fun theGripMovesThePanelAndItIsSavedAndTheKeyboardOpensWhereItWasLeft() {
        openPanel()
        val (gx, gy) = gripPoint()
        assertEquals("a touch on the grip is the panel's", MiniNav.ZONE_GRIP_FOR_TEST, nav.zoneForTest(gx, gy))
        dragFromTo(gx, gy, gx - 150f * d, gy + 260f * d)
        val g = nav.geometryForTest()
        assertEquals("150 dp further from the right edge", 6f + 150f, g[0], 3f); assertEquals("260 dp lower", 72f + 260f, g[1], 3f)
        assertTrue(nav.isDetached)
        assertTrue("saved: ${rec.geom?.toList()}", rec.geom != null && Math.abs(rec.geom!![0] - 156) <= 3 && Math.abs(rec.geom!![1] - 332) <= 3)
        val o = nav.outlineForTest()
        assertEquals(600f - 156f * d, o[2].toFloat(), 4f); assertEquals(332f * d, o[1].toFloat(), 4f)
        nav.pressBarForTest(); relayout()
        val k = nav.outlineForTest()
        assertEquals("the keyboard grows to the left and down from the same right edge and top", o[2].toFloat(), k[2].toFloat(), 2f); assertEquals(o[1].toFloat(), k[1].toFloat(), 2f)
        assertTrue("wider than the closed panel", k[2] - k[0] > o[2] - o[0])
    }

    @Test fun thePanelCannotBeDraggedOffTheScreen() {
        openPanel()
        val (gx, gy) = gripPoint()
        dragFromTo(gx, gy, gx + 2000f, gy - 2000f)
        var o = nav.outlineForTest()
        assertTrue("right edge inside (${o.toList()})", o[2] <= 600 && o[0] >= 0 && o[1] >= 0)
        val (hx, hy) = gripPoint()
        dragFromTo(hx, hy, hx - 3000f, hy + 5000f)
        o = nav.outlineForTest()
        assertTrue("left and bottom edges inside (${o.toList()})", o[0] >= 0 && o[3] <= 900 && o[2] <= 600)
    }

    // ------------------------------------------------------------------ a floating panel, picked up by a long press (AY4, owner message 39) and shown under the finger (AY2)

    private fun ev(down: Long, at: Long, action: Int, x: Float, y: Float): MotionEvent = MotionEvent.obtain(down, at, action, x, y, 0)

    /** A finger that goes down at (x, y), stays there for [holdMs] by the events' own clock, moves to (x1, y1) in steps and lifts. */
    private fun holdAndDrag(x: Float, y: Float, holdMs: Long, x1: Float, y1: Float, steps: Int = 6, startAt: Long = SystemClock.uptimeMillis()) {
        nav.dispatchTouchEvent(ev(startAt, startAt, MotionEvent.ACTION_DOWN, x, y))
        nav.dispatchTouchEvent(ev(startAt, startAt + holdMs, MotionEvent.ACTION_MOVE, x, y))   // still there: by the clock of the events the long press has happened (the timer need not have run)
        for (i in 1..steps) nav.dispatchTouchEvent(ev(startAt, startAt + holdMs + i * 16L, MotionEvent.ACTION_MOVE, x + (x1 - x) * i / steps, y + (y1 - y) * i / steps))
        nav.dispatchTouchEvent(ev(startAt, startAt + holdMs + (steps + 1) * 16L, MotionEvent.ACTION_UP, x1, y1))
        relayout()
    }

    @Test fun droppingTheGripNearTheCornerKeepsThePanelWhereItWasPutAndIsNotSnappedBack() {
        openPanel()
        val (gx, gy) = gripPoint()
        dragFromTo(gx, gy, gx - 20f * d, gy + 15f * d)
        assertTrue("floating: close to the corner it still stays where it was put", nav.isDetached)
        assertTrue("saved: ${rec.geom?.toList()}", rec.geom != null && Math.abs(rec.geom!![0] - 26) <= 3 && Math.abs(rec.geom!![1] - 87) <= 3)
        assertTrue("a drag does not close it", nav.isOpen)
    }

    @Test fun aTapOnTheGripClosesThePanel() {
        openPanel()
        val (gx, gy) = gripPoint()
        val t0 = SystemClock.uptimeMillis()
        nav.dispatchTouchEvent(ev(t0, t0, MotionEvent.ACTION_DOWN, gx, gy)); nav.dispatchTouchEvent(ev(t0, t0 + 50, MotionEvent.ACTION_UP, gx, gy))
        assertFalse("a tap on the grip closes it", nav.isOpen)
        assertEquals(listOf(true, false), rec.opened)
        idle(400); assertFalse("and it slid away", nav.panelShownForTest)
    }

    @Test fun aLongPressOnThePanelPicksItUpAndTheFingerCarriesItAndItStaysWhereItIsPut() {
        openPanel()
        val (bx, by) = nav.barPointForTest()
        holdAndDrag(bx, by, 450L, bx - 30f * d, by + 25f * d)
        val g = nav.geometryForTest()
        assertEquals("30 dp further from the right edge", 6f + 30f, g[0], 3f); assertEquals("25 dp lower", 72f + 25f, g[1], 3f)
        assertTrue("it floats: not snapped back to the corner", nav.isDetached)
        assertTrue("saved: ${rec.geom?.toList()}", rec.geom != null && Math.abs(rec.geom!![0] - 36) <= 3 && Math.abs(rec.geom!![1] - 97) <= 3)
        assertFalse("put down again: not lit", nav.liftedForTest)
        assertFalse("the bar under the finger was not pressed: no keyboard", nav.keyboardShowing)
        assertTrue("still open", nav.isOpen)
    }

    @Test fun aLongPressOnAButtonPicksUpInsteadOfPressingItAndAShortTapStillPressesIt() {
        openPanel()
        val (x, y) = nav.buttonPointForTest("back")
        holdAndDrag(x, y, 450L, x - 40f * d, y + 40f * d)
        assertTrue("no Back: ${rec.calls}", rec.calls.isEmpty()); assertTrue(nav.isDetached)
        val (x2, y2) = nav.buttonPointForTest("back")
        val t = SystemClock.uptimeMillis()
        nav.dispatchTouchEvent(ev(t, t, MotionEvent.ACTION_DOWN, x2, y2)); nav.dispatchTouchEvent(ev(t, t + 60, MotionEvent.ACTION_UP, x2, y2))
        assertEquals("a short tap acts as ever", listOf("back"), rec.calls)
    }

    @Test fun aLongPressThatNeverMovesLightsTheOutlineAndDoesNothingElse() {
        openPanel()
        val (x, y) = nav.buttonPointForTest("home")
        val t = SystemClock.uptimeMillis()
        nav.dispatchTouchEvent(ev(t, t, MotionEvent.ACTION_DOWN, x, y)); nav.dispatchTouchEvent(ev(t, t + 450, MotionEvent.ACTION_MOVE, x, y))
        assertTrue("in the finger", nav.liftedForTest)
        nav.dispatchTouchEvent(ev(t, t + 520, MotionEvent.ACTION_UP, x, y))
        assertFalse(nav.liftedForTest); assertTrue("Home was not pressed: ${rec.calls}", rec.calls.isEmpty()); assertFalse("and the panel did not move", nav.isDetached)
    }

    @Test fun aFingerThatMovesBeforeTheLongPressTimeIsNeverAPickUpNotEvenWhenTheTimerWouldHaveRun() {
        openPanel()
        val (x, y) = nav.barPointForTest()
        dragFromTo(x, y, x - 80f * d, y + 80f * d)
        assertFalse("the bar is not a grip: a quick drag across it moves nothing", nav.isDetached)
        idle(MiniNav.PICK_MS + 200)
        assertFalse("and the waiting timer was taken away", nav.liftedForTest); assertFalse(nav.isDetached)
    }

    @Test fun theTimerPicksThePanelUpWhileTheFingerIsStillDown() {
        openPanel()
        val (x, y) = nav.barPointForTest()
        val t = SystemClock.uptimeMillis()
        nav.dispatchTouchEvent(ev(t, t, MotionEvent.ACTION_DOWN, x, y))
        assertFalse("not yet", nav.liftedForTest)
        idle(MiniNav.PICK_MS + 60)
        assertTrue("the timer picked it up", nav.liftedForTest)
        nav.dispatchTouchEvent(ev(t, t + 520, MotionEvent.ACTION_MOVE, x - 50f * d, y + 10f * d)); nav.dispatchTouchEvent(ev(t, t + 540, MotionEvent.ACTION_UP, x - 50f * d, y + 10f * d)); relayout()
        assertEquals("carried 50 dp to the left", 6f + 50f, nav.geometryForTest()[0], 3f); assertFalse(nav.liftedForTest)
    }

    @Test fun aLongPressOnTheKeysIsTheKeysOwnAndNeverPicksThePanelUp() {
        openPanel(); nav.pressBarForTest(); relayout()
        val (x, y) = nav.keyPointForTest("q")!!
        val t = SystemClock.uptimeMillis()
        nav.dispatchTouchEvent(ev(t, t, MotionEvent.ACTION_DOWN, x, y))
        idle(MiniNav.HOLD_MS + MiniNav.PICK_MS + 100)
        assertFalse("not picked up", nav.liftedForTest)
        relayout() // idling the looper lets the test window lay the views out again: the finger is still on the same key
        val (x2, y2) = nav.keyPointForTest("q")!!
        nav.dispatchTouchEvent(ev(t, t + 1000, MotionEvent.ACTION_UP, x2, y2))
        assertFalse(nav.isDetached)
        assertEquals("the key's own long press: the digit on it", "1", nav.barTextForTest)
    }

    @Test fun withTheKeyboardOpenTheButtonsAndTheBarStillPickThePanelUp() {
        openPanel(); nav.pressBarForTest(); relayout()
        val (x, y) = nav.buttonPointForTest("forward")
        holdAndDrag(x, y, 450L, x - 60f * d, y + 90f * d)
        assertTrue(nav.isDetached); assertTrue("the keyboard stays open while it is carried", nav.keyboardShowing)
        val o = nav.outlineForTest()
        assertTrue("inside the page: ${o.toList()}", o[0] >= 0 && o[2] <= 600 && o[1] >= 0 && o[3] <= 900)
    }

    @Test fun aSecondFingerEndsTheWaitForALongPress() {
        openPanel()
        val (x, y) = nav.barPointForTest()
        val t = SystemClock.uptimeMillis()
        nav.dispatchTouchEvent(ev(t, t, MotionEvent.ACTION_DOWN, x, y))
        nav.dispatchTouchEvent(ev(t, t + 100, MotionEvent.ACTION_POINTER_DOWN, x, y))
        idle(MiniNav.PICK_MS + 200)
        assertFalse(nav.liftedForTest)
    }

    @Test fun showAtPutsThePanelUnderTheFingerAndKeepsItInsideThePage() {
        val loc = IntArray(2); nav.getLocationInWindow(loc)
        nav.showAt(loc[0] + 300f, loc[1] + 200f); relayout()
        assertTrue(nav.isOpen); assertTrue(nav.panelShownForTest); assertEquals("no slide: it is just there", 0f, nav.panelOffsetForTest, 0.5f)
        val o = nav.outlineForTest()
        assertEquals("centred on the finger", 300f, (o[0] + o[2]) / 2f, 4f)
        assertEquals("a little below it", 200f + MiniNav.SHOW_BELOW_DP * d, o[1].toFloat(), 4f)
        assertTrue("remembered: ${rec.geom?.toList()}", rec.geom != null)
        nav.showAt(loc[0] + 5f, loc[1] + 890f); relayout()
        val e = nav.outlineForTest()
        assertTrue("bottom left: still inside the page ${e.toList()}", e[0] >= 0 && e[2] <= 600 && e[1] >= 0 && e[3] <= 900)
        nav.setOpen(false, animate = false)                                      // (a long press ABOVE the open panel closes it now - owner message 41 - so the top right is tried from closed)
        nav.showAt(loc[0] + 598f, loc[1] + 2f); relayout()
        val f = nav.outlineForTest()
        assertTrue("top right: still inside the page ${f.toList()}", f[0] >= 0 && f[2] <= 600 && f[1] >= 0 && f[3] <= 900)
        assertEquals("shown, then closed by hand, then shown again", listOf(true, false, true), rec.opened)
    }

    @Test fun showAtWhileItIsOpenMovesItThereAndTheKeyboardStaysOpen() {
        openPanel(); nav.pressBarForTest(); relayout()
        val loc = IntArray(2); nav.getLocationInWindow(loc)
        nav.showAt(loc[0] + 280f, loc[1] + 300f); relayout()
        assertTrue(nav.keyboardShowing); assertTrue(nav.isOpen)
        val o = nav.outlineForTest()
        assertEquals("centred on the finger (the wide panel)", 280f, (o[0] + o[2]) / 2f, 6f)
        assertTrue("moved: ${o.toList()}", nav.isDetached)
    }

    // ------------------------------------------------------------------ closing the panel (owner message 41): a long press above it, a forgiving tap on the grip, and a large X at the bottom while it is carried

    @Test fun aPointStraightAboveOrBesideThePanelIsThePagesNotThePanels() {
        // the bug behind "it doesn't close anymore": the grip zone had no upper limit, so everything above the panel within 56 dp of its centre line counted as the panel, and the page never got the press
        val loc = IntArray(2); nav.getLocationInWindow(loc)
        nav.showAt(loc[0] + 300f, loc[1] + 400f); relayout()
        val o = nav.outlineForTest(); val cx = (o[0] + o[2]) / 2f
        assertTrue("the panel itself is the panel's", nav.coversWindowPoint(cx, (o[1] + o[3]) / 2f))
        assertTrue("so is its grip, in the band just above the outline", nav.coversWindowPoint(cx, o[1] - 6f * d))
        assertFalse("100 dp straight above it: the page's", nav.coversWindowPoint(cx, o[1] - 100f * d))
        assertFalse("20 dp above its top edge, above the band: the page's", nav.coversWindowPoint(cx, o[1] - 20f * d - MiniNav.BAND_DP * d))
        assertFalse("far above, level with its left edge: the page's", nav.coversWindowPoint(o[0] + 10f, loc[1] + 40f))
        assertFalse("beside it: the page's", nav.coversWindowPoint(o[0] - 40f * d, (o[1] + o[3]) / 2f))
        assertFalse("below it: the page's", nav.coversWindowPoint(cx, o[3] + 40f * d))
    }

    @Test fun aLongPressOnOpenSpaceAboveTheOpenPanelClosesItAndOneBesideOrBelowItStillMovesIt() {
        val loc = IntArray(2); nav.getLocationInWindow(loc)
        nav.showAt(loc[0] + 300f, loc[1] + 400f); relayout()
        assertTrue(nav.isOpen)
        nav.showAt(loc[0] + 120f, loc[1] + 700f); relayout()                   // below it: it moves there, as before
        assertTrue("below: it moved and stays open", nav.isOpen)
        assertEquals(700f + MiniNav.SHOW_BELOW_DP * d, nav.outlineForTest()[1].toFloat(), 4f)
        val top = nav.outlineForTest()[1]
        nav.showAt(loc[0] + 300f, top + 4f); relayout()                         // just below its top edge (on the panel's own row): moves, never closes
        assertTrue(nav.isOpen)
        val top2 = nav.outlineForTest()[1]
        nav.showAt(loc[0] + 450f, top2 - 40f * d); relayout()                    // ABOVE its top edge: the second long press closes it
        assertFalse("above the panel: closed", nav.isOpen)
        assertEquals(listOf(true, false), rec.opened)
        nav.showAt(loc[0] + 450f, loc[1] + 300f); relayout()                    // and a long press on open space opens it again
        assertTrue(nav.isOpen); assertEquals(listOf(true, false, true), rec.opened)
    }

    @Test fun aLongPressAboveThePanelWithItsKeyboardOpenClosesBothAndAClosedPanelIsNeverClosedAgain() {
        val loc = IntArray(2); nav.getLocationInWindow(loc)
        nav.showAt(loc[0] + 300f, loc[1] + 500f); relayout(); nav.pressBarForTest(); relayout()
        assertTrue(nav.keyboardShowing)
        nav.showAt(loc[0] + 300f, loc[1] + 200f); relayout()
        assertFalse(nav.isOpen); assertFalse("the keyboard went with it", nav.keyboardShowing)
        nav.setOpen(false, animate = false)                                      // already closed: a long press above where nothing is just opens it
        nav.showAt(loc[0] + 300f, loc[1] + 200f); relayout()
        assertTrue(nav.isOpen)
    }

    @Test fun aSlowTapWithALittleDriftOnTheGripStillClosesThePanelButADragDoesNot() {
        openPanel()
        val (gx, gy) = gripPoint()
        val t0 = SystemClock.uptimeMillis()
        nav.dispatchTouchEvent(ev(t0, t0, MotionEvent.ACTION_DOWN, gx, gy))
        nav.dispatchTouchEvent(ev(t0, t0 + 200, MotionEvent.ACTION_MOVE, gx + 7f * d, gy + 3f * d))   // a thumb drifts a few dp on a small target
        nav.dispatchTouchEvent(ev(t0, t0 + 450, MotionEvent.ACTION_UP, gx + 7f * d, gy + 3f * d))
        assertFalse("a slow tap closes it", nav.isOpen)
        openPanel()
        val (hx, hy) = gripPoint()
        val t1 = SystemClock.uptimeMillis()
        nav.dispatchTouchEvent(ev(t1, t1, MotionEvent.ACTION_DOWN, hx, hy))
        nav.dispatchTouchEvent(ev(t1, t1 + 200, MotionEvent.ACTION_MOVE, hx - 30f * d, hy + 20f * d))
        nav.dispatchTouchEvent(ev(t1, t1 + 450, MotionEvent.ACTION_UP, hx - 30f * d, hy + 20f * d))
        assertTrue("a drag of 30 dp is a drag, not a tap", nav.isOpen)
    }

    /** A finger that goes down at (x, y) on the panel, stays for the long press (by the events' own clock) and is carried to (x1, y1) without lifting. Returns the touch's start time. */
    private fun carry(x: Float, y: Float, x1: Float = x, y1: Float = y, steps: Int = 6): Long {
        val t = SystemClock.uptimeMillis()
        nav.dispatchTouchEvent(ev(t, t, MotionEvent.ACTION_DOWN, x, y))
        nav.dispatchTouchEvent(ev(t, t + 450, MotionEvent.ACTION_MOVE, x, y))
        for (i in 1..steps) nav.dispatchTouchEvent(ev(t, t + 450 + i * 16L, MotionEvent.ACTION_MOVE, x + (x1 - x) * i / steps, y + (y1 - y) * i / steps))
        return t
    }
    private fun liftAt(t: Long, x: Float, y: Float) { nav.dispatchTouchEvent(ev(t, t + 700, MotionEvent.ACTION_UP, x, y)); relayout() }

    @Test fun whileThePanelIsCarriedALargeXShowsAtTheBottomAndLettingGoOverItClosesAndHidesThePanel() {
        openPanel()
        val (bx, by) = nav.barPointForTest()
        assertFalse("no X before a carry", nav.closeTargetShownForTest)
        val t = carry(bx, by)
        assertTrue("the X is there while the panel is in the finger", nav.closeTargetShownForTest)
        val (cx, cy) = nav.closeTargetCenterForTest()
        assertTrue("at the bottom of the page area and centred ($cx, $cy)", cy > 900f * 0.7f && Math.abs(cx - 300f) < 3f)
        assertTrue("large: at least 64 dp", nav.closeTargetSizeForTest >= 64f * d)
        assertFalse("not lit while the finger is elsewhere", nav.closeTargetHotForTest)
        nav.dispatchTouchEvent(ev(t, t + 600, MotionEvent.ACTION_MOVE, cx, cy))
        assertTrue("the finger is over it: it lights", nav.closeTargetHotForTest)
        liftAt(t, cx, cy)
        assertFalse("let go over the X: closed", nav.isOpen); assertFalse("and hidden at once, not slid up the page", nav.panelShownForTest)
        assertFalse("the X went away", nav.closeTargetShownForTest)
        assertEquals(listOf(true, false), rec.opened)
        val loc = IntArray(2); nav.getLocationInWindow(loc)
        nav.showAt(loc[0] + 200f, loc[1] + 300f); relayout()
        assertTrue("a long press on open space brings it back", nav.isOpen)
    }

    @Test fun lettingGoAnywhereElseKeepsThePanelWhereItWasPutAndTheXGoesAway() {
        openPanel()
        val (bx, by) = nav.barPointForTest()
        val t = carry(bx, by, bx - 80f * d, by + 120f * d)
        assertTrue(nav.closeTargetShownForTest); assertFalse(nav.closeTargetHotForTest)
        liftAt(t, bx - 80f * d, by + 120f * d)
        assertTrue("still open where it was put", nav.isOpen); assertTrue(nav.panelShownForTest)
        assertFalse("the X is gone", nav.closeTargetShownForTest)
        assertTrue(nav.isDetached)
    }

    @Test fun theGripDragShowsTheXToo_aTapDoesNot_andAFingerThatLeavesTheXUnlightsIt() {
        openPanel()
        val (gx, gy) = gripPoint()
        val t0 = SystemClock.uptimeMillis()
        nav.dispatchTouchEvent(ev(t0, t0, MotionEvent.ACTION_DOWN, gx, gy))
        assertFalse("a touch on the grip is not a carry yet: no X", nav.closeTargetShownForTest)
        nav.dispatchTouchEvent(ev(t0, t0 + 40, MotionEvent.ACTION_MOVE, gx - 40f * d, gy + 30f * d))
        assertTrue("dragged by the grip: the X is there", nav.closeTargetShownForTest)
        val (cx, cy) = nav.closeTargetCenterForTest()
        nav.dispatchTouchEvent(ev(t0, t0 + 80, MotionEvent.ACTION_MOVE, cx, cy)); assertTrue(nav.closeTargetHotForTest)
        nav.dispatchTouchEvent(ev(t0, t0 + 120, MotionEvent.ACTION_MOVE, cx - 150f * d, cy - 200f * d)); assertFalse("moved off: not lit", nav.closeTargetHotForTest)
        nav.dispatchTouchEvent(ev(t0, t0 + 160, MotionEvent.ACTION_UP, cx - 150f * d, cy - 200f * d)); relayout()
        assertTrue(nav.isOpen); assertFalse(nav.closeTargetShownForTest)
    }

    @Test fun aCancelledTouchNeverClosesThePanelThroughTheX() {
        openPanel()
        val (bx, by) = nav.barPointForTest()
        val t = carry(bx, by)
        val (cx, cy) = nav.closeTargetCenterForTest()
        nav.dispatchTouchEvent(ev(t, t + 600, MotionEvent.ACTION_MOVE, cx, cy)); assertTrue(nav.closeTargetHotForTest)
        nav.dispatchTouchEvent(ev(t, t + 650, MotionEvent.ACTION_CANCEL, cx, cy)); relayout()
        assertTrue("the system took the touch away: nothing was decided", nav.isOpen); assertFalse(nav.closeTargetShownForTest)
    }

    @Test fun aCornerDragResizesTheKeyboardAndItKeepsTypingAndGliding() {
        openGlideKeyboard(); relayout()
        val before = nav.keysSizeForTest()
        val (cx, cy) = cornerPoint(right = false, bottom = true)
        assertEquals("the bottom left corner", MiniNav.ZONE_CORNER_FOR_TEST + 2, nav.zoneForTest(cx - 6f, cy + 6f))
        dragFromTo(cx - 6f, cy + 6f, cx - 6f - 60f * d, cy + 6f + 40f * d)
        val after = nav.keysSizeForTest()
        assertEquals("60 dp wider (the left edge moved, the right edge stayed)", before[0] + 60f * d, after[0].toFloat(), 3f)
        assertEquals("40 dp taller", before[1] + 40f * d, after[1].toFloat(), 3f)
        assertTrue("saved: ${rec.geom?.toList()}", rec.geom != null && Math.abs(rec.geom!![2] - 364) <= 3 && Math.abs(rec.geom!![3] - 201) <= 3)
        assertTrue(nav.isResized); assertFalse("a corner drag does not move the panel", nav.isDetached)
        idle(50)
        glideWord("hello")
        assertEquals("the decoder took the new key positions: the glide types the word", "hello ", nav.barTextForTest)
        nav.pressKeyForTest("w"); assertEquals("hello w", nav.barTextForTest)
    }

    @Test fun theRightCornersMoveTheRightEdgeAndTheTopCornersTheTop() {
        openPanel(); nav.pressBarForTest(); relayout()
        val o0 = nav.outlineForTest()
        val (cx, cy) = cornerPoint(right = true, bottom = false)
        dragFromTo(cx + 6f, cy - 6f, cx + 6f - 30f * d, cy - 6f + 30f * d)   // the top right corner dragged in and down: narrower and shorter from the top
        val o1 = nav.outlineForTest()
        assertEquals("the right edge moved in by 30", o0[2] - 30f * d, o1[2].toFloat(), 3f); assertEquals("the left edge stayed", o0[0].toFloat(), o1[0].toFloat(), 3f)
        assertEquals("the top moved down by 30", o0[1] + 30f * d, o1[1].toFloat(), 3f); assertEquals("the bottom stayed", o0[3].toFloat(), o1[3].toFloat(), 4f)
    }

    @Test fun theKeyboardKeepsAUsableSizeWhateverTheFingerDoes() {
        openPanel(); nav.pressBarForTest(); relayout()
        var (cx, cy) = cornerPoint(right = false, bottom = true)
        dragFromTo(cx - 6f, cy + 6f, cx - 6f + 3000f, cy + 6f - 3000f)         // crushed
        var k = nav.geometryForTest()
        assertTrue("not smaller than the minimum: ${k.toList()}", k[2] >= MiniNav.MIN_KEYS_W_DP && k[3] >= MiniNav.MIN_KEYS_H_DP)
        cx = nav.outlineForTest()[0].toFloat(); cy = nav.outlineForTest()[3].toFloat()
        dragFromTo(cx - 6f, cy + 6f, cx - 6f - 3000f, cy + 6f + 3000f)         // stretched
        k = nav.geometryForTest(); val o = nav.outlineForTest()
        assertTrue("on screen and not past the maximum: ${k.toList()} ${o.toList()}", k[2] <= MiniNav.MAX_KEYS_W_DP && k[3] <= MiniNav.MAX_KEYS_H_DP && o[0] >= 0 && o[3] <= 900)
    }

    @Test fun cornersCanOnlyBeGrabbedWhileTheKeyboardIsOpenAndTheBandIsThePages() {
        openPanel()
        val (cx, cy) = cornerPoint(right = true, bottom = true)
        assertEquals("closed keyboard: the corner is just the panel's frame", 1, nav.zoneForTest(cx - 2f, cy - 2f))
        val o = nav.outlineForTest()
        assertEquals("the transparent band away from the grip and the corners belongs to the page", 0, nav.zoneForTest(o[0] + 20f, o[1] - 8f))
        val t0 = SystemClock.uptimeMillis()
        assertFalse("and a touch there is not taken", nav.dispatchTouchEvent(MotionEvent.obtain(t0, t0, MotionEvent.ACTION_DOWN, o[0] + 20f, o[1] - 8f, 0)))
        nav.pressBarForTest(); relayout()
        val (kx, ky) = cornerPoint(right = true, bottom = true)
        assertEquals("open keyboard: the bottom right corner can be grabbed", MiniNav.ZONE_CORNER_FOR_TEST + 3, nav.zoneForTest(kx + 8f, ky + 8f))
        assertEquals("but the Go key just inside the frame is a key", 1, nav.zoneForTest(kx - 14f * d, ky - 14f * d))
    }

    @Test fun resetPutsThePanelBackInTheCornerAtTheFirstSize() {
        openPanel(); nav.pressBarForTest(); relayout()
        val (gx, gy) = gripPoint(); dragFromTo(gx, gy, gx - 100f * d, gy + 200f * d)
        val (cx, cy) = cornerPoint(right = false, bottom = true); dragFromTo(cx - 6f, cy + 6f, cx - 6f - 40f * d, cy + 6f + 30f * d)
        assertTrue(nav.isDetached && nav.isResized)
        nav.resetGeometry(); relayout()
        assertFalse(nav.isDetached); assertFalse(nav.isResized); assertNull(rec.geom)
        assertEquals(600f - 6f * d, nav.outlineForTest()[2].toFloat(), 2f)
    }

    @Test fun whereThePanelWasLeftIsRememberedAcrossStarts() {
        val rec2 = Rec(); rec2.geom = intArrayOf(120, 250, 280, 140)
        val nav2 = MiniNav(activity, Pal(activity), rec2)
        frame.addView(nav2, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)); relayout()
        nav2.setOpen(true, animate = false); relayout()
        assertTrue(nav2.isDetached && nav2.isResized)
        assertEquals(floatArrayOf(120f, 250f, 280f, 140f).toList(), nav2.geometryForTest().toList())
    }

    // ------------------------------------------------------------------ learning from corrections, titles and smart spacing (AV2, AV3)

    @Test fun aGuessThePersonPickedIsRememberedAsACorrectionOnceItIsKept() {
        openGlideKeyboard()
        glideWord("hello")
        val (x, y) = nav.chipCenterForTest(1)!!
        nav.touchKeysForTest(MotionEvent.ACTION_DOWN, x, y); nav.touchKeysForTest(MotionEvent.ACTION_UP, x, y)
        assertFalse("not yet kept: ${nav.glideLine()}", nav.glideLine().contains("corrections"))
        glideWord("world")                          // carrying on keeps the picked word
        nav.closeKeyboard(); idle(20)
        assertTrue("one correction (the keyboard guessed hello, they meant the other): ${nav.glideLine()}", nav.glideLine().contains("1 corrections"))
    }

    @Test fun aDeletedGuessAndADifferentWordAfterItIsAlsoACorrection() {
        openGlideKeyboard()
        glideWord("hello"); nav.pressKeyForTest("\u232b")
        glideWord("world")
        nav.closeKeyboard(); idle(20)
        assertTrue(nav.glideLine(), nav.glideLine().contains("1 corrections"))
    }

    @Test fun theWordsOfVisitedPageTitlesCanBeGlided() {
        rec.titles = listOf("Zorgon Returns (2024) - watch online", "Zorgon Returns - Doraby")
        openGlideKeyboard(); idle(50)
        glideWord("zorgon")
        assertEquals("a name that is on no list but was on a page you visited", "zorgon ", nav.barTextForTest)
    }

    @Test fun aGlideThenDotComIsOneAddress() {
        openGlideKeyboard()
        glideWord("hello")
        assertTrue(nav.pressKeyForTest(".com"))
        assertEquals("hello.com", nav.barTextForTest)
    }

    @Test fun aLiveGuessShowsInTheStripWhileTheFingerIsStillGliding() {
        openGlideKeyboard()
        val pts = fingerPath("hello")
        nav.touchKeysForTest(MotionEvent.ACTION_DOWN, pts.first().first, pts.first().second)
        for ((i, q) in pts.subList(1, pts.size - 1).withIndex()) {
            nav.touchKeysForTest(MotionEvent.ACTION_MOVE, q.first, q.second)
            if (i % 5 == 4) idle(150)                                         // time passes while the finger moves on: a live guess is asked for now and then
        }
        idle(150)
        nav.touchKeysForTest(MotionEvent.ACTION_MOVE, pts[pts.size - 2].first, pts[pts.size - 2].second) // one more touch: the path so far is (nearly) the whole word
        idle(50)
        assertTrue("before the lift the strip already shows guesses: ${nav.candidatesForTest}", nav.candidatesForTest.isNotEmpty())
        assertEquals("but nothing is typed yet", "", nav.barTextForTest.trim().let { if (it.startsWith("http")) "" else it })
        nav.touchKeysForTest(MotionEvent.ACTION_UP, pts.last().first, pts.last().second); idle(20)
        assertEquals("hello ", nav.barTextForTest)
        assertTrue(nav.glideLine(), nav.glideLine().contains("live preview") && nav.glideLine().contains("word shown"))
    }

    // ------------------------------------------------------------------ polish: held digits, caps lock, the page-field row, the key preview (AV3b)

    private fun openPlainKeyboard() { nav.setOpen(true, animate = false); relayout(); nav.pressBarForTest(); relayout(); idle(50) }

    @Test fun holdingATopRowLetterTypesItsDigitAndATapStillTypesTheLetter() {
        openPlainKeyboard()
        val (x, y) = nav.keyCenterForTest("q")!!
        nav.touchKeysForTest(MotionEvent.ACTION_DOWN, x, y); idle(600)
        assertEquals("the digit shows large above the key while it is held", "1", nav.bubbleForTest)
        nav.touchKeysForTest(MotionEvent.ACTION_UP, x, y); idle(20)
        assertEquals("1", nav.barTextForTest); assertNull(nav.bubbleForTest)
        tapKey("w"); assertEquals("1w", nav.barTextForTest)
    }

    @Test fun theKeyUnderTheFingerShowsLargeAboveItUntilTheFingerLifts() {
        openPlainKeyboard()
        val (x, y) = nav.keyCenterForTest("h")!!
        nav.touchKeysForTest(MotionEvent.ACTION_DOWN, x, y)
        assertEquals("h", nav.bubbleForTest)
        nav.touchKeysForTest(MotionEvent.ACTION_UP, x, y)
        assertNull(nav.bubbleForTest)
    }

    @Test fun aSlowGlideFromATopRowLetterIsAGlideNotAHold() {
        openGlideKeyboard()
        val pts = fingerPath("hello")
        nav.touchKeysForTest(MotionEvent.ACTION_DOWN, pts.first().first, pts.first().second)
        idle(600) // held on "h" (no digit on that row) and then glided: still a glide
        for (p in pts.drop(1).dropLast(1)) nav.touchKeysForTest(MotionEvent.ACTION_MOVE, p.first, p.second)
        nav.touchKeysForTest(MotionEvent.ACTION_UP, pts.last().first, pts.last().second); idle(20)
        assertEquals("hello ", nav.barTextForTest)
    }

    @Test fun twoQuickTapsOnShiftLockCapsAndATapUnlocksIt() {
        openPlainKeyboard(); idle(10)
        assertTrue(nav.pressKeyForTest("\u21e7")); assertFalse(nav.shiftLockForTest)
        assertTrue(nav.pressKeyForTest("\u21e7")); assertTrue("two quick taps: caps lock", nav.shiftLockForTest)
        nav.pressKeyForTest("A"); nav.pressKeyForTest("B")
        assertEquals("AB", nav.barTextForTest)
        assertTrue(nav.pressKeyForTest("\u21e7")); assertFalse(nav.shiftLockForTest)
        nav.pressKeyForTest("c"); assertEquals("ABc", nav.barTextForTest)
    }

    @Test fun inAPageFieldTheLettersPageHasACommaAnApostropheAndAQuestionMark() {
        val f = FakeField(); openKeyboardWith(f)
        assertTrue(nav.pressKeyForTest(",")); assertTrue(nav.pressKeyForTest("'")); assertTrue(nav.pressKeyForTest("?"))
        assertEquals(",'?", f.text.toString())
        assertFalse("and no .com there", nav.pressKeyForTest(".com"))
        nav.closeKeyboard()
        openKeyboardWith(null)
        assertTrue("in the address bar the slash and .com are back", nav.pressKeyForTest("/") && nav.pressKeyForTest(".com"))
    }

    // ------------------------------------------------------------------ the updates of the Swoop keyboard (R22)

    private val pairBytes = LexiconFile.build(
        listOf("hello" to 500L, "help" to 800L, "held" to 300L, "hell" to 300L, "world" to 900L, "word" to 1200L, "the" to 9000L, "she" to 2000L, "good" to 2000L, "to" to 7000L, "go" to 2500L)
            .map { LexiconFile.Entry(it.first, it.second) },
        listOf(LexiconFile.Pair("hello", "world", 400L)),
    )

    private fun openPairKeyboard(f: PageField?) {
        rec.field = f
        nav.glideFactory = { GlideTyping({ pairBytes }, Executor { it.run() }) }; nav.setGlideEnabled(true)
        nav.setOpen(true, animate = false); relayout()
        nav.pressBarForTest(); relayout(); idle(50)
    }

    @Test fun afterAGlideInAPageFieldTheMiddleBoxPredictsTheNextWordAndOneTapAddsIt() {
        val f = FakeField(); openPairKeyboard(f)
        glideWord("hello"); idle(100)
        assertEquals("hello ", f.text.toString())
        val c = nav.candidatesForTest
        assertEquals("three boxes: $c", 3, c.size); assertEquals("the middle box is the predicted next word: $c", "world", c[1])
        val (x, y) = nav.chipCenterForTest(1)!!
        nav.touchKeysForTest(MotionEvent.ACTION_DOWN, x, y); nav.touchKeysForTest(MotionEvent.ACTION_UP, x, y); idle(20)
        assertEquals("hello world ", f.text.toString())
        assertTrue("the next word is not a glide: the strip is empty again", nav.candidatesForTest.isEmpty())
    }

    @Test fun inTheAddressBarTheStripAfterAGlideStaysThePlainGuesses() {
        openPairKeyboard(null)
        glideWord("hello"); idle(100)
        val c = nav.candidatesForTest
        assertEquals("hello", c.first()); assertTrue("no blank box and no predicted word in the address bar: $c", c.none { it.isEmpty() } && "world" !in c)
    }

    @Test fun aWordGlidedAfterAFullStopInAPageFieldStartsASentence() {
        val f = FakeField(); openPairKeyboard(f)
        glideWord("hello"); nav.pressKeyForTest("."); idle(20)
        glideWord("good"); idle(100)
        assertTrue("capital after a full stop: ${f.text}", f.text.toString().endsWith("Good "))
    }

    @Test fun anAddressIsNeverCapitalisedOrSpaced() {
        openPairKeyboard(null)
        assertTrue(nav.pressKeyForTest("a") && nav.pressKeyForTest(".") && nav.pressKeyForTest("c"))
        assertFalse("the address bar has none of the sentence habits: ${nav.barTextForTest}", nav.barTextForTest.contains(' ') || nav.barTextForTest.any { it.isUpperCase() })
    }

    @Test fun aHeldBackspaceInAPageFieldSpeedsUpAndThenTakesWholeWords() {   // owner R23a
        val f = FakeField(); openPairKeyboard(f)
        for (c in "hello big world today") { if (c == ' ') nav.pressKeyForTest("space") else nav.pressKeyForTest(c.toString()) }
        assertEquals("hello big world today", f.text.toString())
        val (x, y) = nav.keyCenterForTest("\u232B")!!
        nav.touchKeysForTest(MotionEvent.ACTION_DOWN, x, y)
        assertEquals("one character at once", "hello big world toda", f.text.toString())
        idle(1500)
        val letters = f.text.toString()
        assertTrue("held: letters go, faster and faster: '$letters'", letters.length < 18)
        idle(BackspaceRepeat.WORDS_AFTER_MS + 1500)
        nav.touchKeysForTest(MotionEvent.ACTION_UP, x, y); idle(20)
        assertTrue("after the long hold whole words went: '${f.text}'", f.text.toString().length < letters.length && (f.text.isEmpty() || f.text.toString().endsWith(" ")))
    }
}
