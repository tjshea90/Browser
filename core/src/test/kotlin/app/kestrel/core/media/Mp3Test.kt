package app.kestrel.core.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** AH3 F23: a damaged sound frame is no frame, not a crash. */
class Mp3Test {
    @Test fun theReservedRateIndexIsNoFrame() {
        val good = byteArrayOf(0xFF.toByte(), 0xFB.toByte(), 0x90.toByte(), 0x00)   // MPEG-1 layer III, 128 kbit/s, 44.1 kHz
        assertEquals(417, Mp3.frameSize(good, 0, 4))
        for (version in listOf(0xFB, 0xF3, 0xE3)) {
            val bad = byteArrayOf(0xFF.toByte(), version.toByte(), 0x9C.toByte(), 0x00)
            assertEquals(-1, Mp3.frameSize(bad, 0, 4))
            assertTrue(Mp3.frames(bad, 0, 4).isEmpty())
            assertNull(Mp3.info(bad, 0, 4))
        }
    }
}
