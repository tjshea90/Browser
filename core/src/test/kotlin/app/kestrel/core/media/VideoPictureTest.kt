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
    @Test fun atv2fAutomaticTriesTheOwnRendererFirstOnlyWhereItCanBeUsedAndNeverAfterItStoppedTheApp() {
        // ATV2f (owner 2026-12-12: a SurfaceView with the GPU drawing every picture): Automatic picks it whatever the frame rate, where it can run
        assertEquals(true, VideoPicture.useOwn(VideoPicture.AUTO, true))
        assertEquals("not where it cannot be used", false, VideoPicture.useOwn(VideoPicture.AUTO, false))
        assertEquals("never again by Automatic after it stopped the app once", false, VideoPicture.useOwn(VideoPicture.AUTO, true, gaveUp = true))
        assertEquals("the owner's explicit choice still tries it", true, VideoPicture.useOwn(VideoPicture.OWN, true, gaveUp = true))
        assertEquals("the owner's explicit plain choices never get it", false, VideoPicture.useOwn(VideoPicture.SHARP, true) || VideoPicture.useOwn(VideoPicture.SMOOTH, true))
    }
    @Test fun theOwnRendererIsOnlyUsedWhereItCanBeUsed() {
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
