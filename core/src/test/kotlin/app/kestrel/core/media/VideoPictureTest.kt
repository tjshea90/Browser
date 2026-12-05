package app.kestrel.core.media

import org.junit.Assert.assertEquals
import org.junit.Test

class VideoPictureTest {
    @Test fun automaticGivesTheSharpPictureToFilmsUpTo30FramesASecondOnly() {
        for (fps in listOf(23.976f, 24f, 25f, 29.97f, 30f)) assertEquals("$fps fps", true, VideoPicture.useTexture(VideoPicture.AUTO, fps))
        for (fps in listOf(50f, 59.94f, 60f)) assertEquals("$fps fps stutters on a TextureView on this GPU (YT Lite: 97 % late)", false, VideoPicture.useTexture(VideoPicture.AUTO, fps))
    }
    @Test fun automaticKeepsTheOldLayerPictureWhenTheFrameRateIsNotKnown() {
        for (fps in listOf(-1f, 0f, Float.NaN)) assertEquals("unknown rate $fps", false, VideoPicture.useTexture(VideoPicture.AUTO, fps))
    }
    @Test fun theOwnersChoiceBeatsTheRule() {
        assertEquals(true, VideoPicture.useTexture(VideoPicture.SHARP, 60f)); assertEquals(true, VideoPicture.useTexture(VideoPicture.SHARP, -1f))
        assertEquals(false, VideoPicture.useTexture(VideoPicture.SMOOTH, 24f))
    }
    @Test fun theOwnRendererIsOnlyEverTheOwnersChoiceAndOnlyWhereItCanBeUsed() {
        // YL3: Automatic never picks it, whatever the frame rate
        for (fps in listOf(-1f, 24f, 30f, 60f)) assertEquals("Automatic at $fps", false, VideoPicture.useOwn(VideoPicture.AUTO, true))
        assertEquals(true, VideoPicture.useOwn(VideoPicture.OWN, true))
        assertEquals("where it cannot be used the choice is not honoured", false, VideoPicture.useOwn(VideoPicture.OWN, false))
        assertEquals(false, VideoPicture.useOwn(VideoPicture.SHARP, true)); assertEquals(false, VideoPicture.useOwn(VideoPicture.SMOOTH, true))
    }
    @Test fun whereTheOwnRendererIsNotUsedTheChoiceFollowsAutomatic() {
        assertEquals(VideoPicture.AUTO, VideoPicture.plainMode(VideoPicture.OWN))
        assertEquals(VideoPicture.SHARP, VideoPicture.plainMode(VideoPicture.SHARP)); assertEquals(VideoPicture.SMOOTH, VideoPicture.plainMode(VideoPicture.SMOOTH))
        assertEquals(VideoPicture.OWN, VideoPicture.LAST)
        assertEquals("YT Lite never ran it on Android 14 or newer", 33, VideoPicture.OWN_MAX_SDK)
    }
}
