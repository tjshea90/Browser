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
}
