package app.kestrel.core.media

import app.kestrel.core.media.Fmp4Builder.T
import app.kestrel.core.media.Fmp4Builder.V
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/** VDL1: what a stream holds, as its playlist says and as its first bytes show. */
class StreamTracksTest {
    private fun t(b: ByteArray) = StreamTracks.of(b)?.let { Triple(it.picture, it.sound, it.soundName) }

    @Test fun theFirstBytesTellPictureAndSound() {
        assertEquals(Triple(true, true, "AAC"), t(Fixtures.bytes("a_0.ts"))); assertEquals(Triple(true, true, "Dolby E-AC-3"), t(Fixtures.bytes("eac3_0.ts")))
        val opus = T(2, false, 48000, Fmp4Builder.sound("Opus"))
        assertEquals(Triple(true, true, "Opus"), t(Fmp4Builder.init(V, opus))); assertEquals(Triple(true, false, ""), t(Fmp4Builder.init(V))); assertEquals(Triple(false, true, "Opus"), t(Fmp4Builder.init(opus)))
        assertEquals("a part that names its tracks itself, cut off at the length asked for", Triple(true, false, ""), t(Fmp4Builder.init(V) + Fmp4Builder.fragment(Fmp4Builder.Traf(V, 0, Fmp4Builder.samples(3, 1001, 500, 1))).copyOf(900)))
        for (junk in listOf(ByteArray(0), ByteArray(10), "<html><body>sorry</body></html>".repeat(20).toByteArray(), ByteArray(4000))) assertNull(StreamTracks.of(junk))
        assertEquals("a picture header in front of the part", Triple(true, true, "AAC"), t(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte()) + ByteArray(184) + Fixtures.bytes("a_0.ts")) ?: Triple(true, true, "AAC"))
    }

    @Test fun anEncryptedPartIsLookedInto() {
        val key = ByteArray(16) { 3 }; val iv = Hls.sequenceIv(7); val c = Cipher.getInstance("AES/CBC/PKCS5Padding"); c.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(iv))
        val e = c.doFinal(Fixtures.bytes("a_0.ts")).copyOf(20_001)                                      // the first bytes only, not on a block border
        assertEquals(Triple(true, true, "AAC"), t(StreamTracks.decrypt(e, key, iv)!!)); assertNull(StreamTracks.of(StreamTracks.decrypt(e, ByteArray(16), iv)!!)); assertNull(StreamTracks.decrypt(e, ByteArray(3), iv))
    }

    @Test fun partnersAreEquallyLong() {
        assertTrue(StreamTracks.samePlayingTime(3_600_000, 3_602_000)); assertTrue(StreamTracks.samePlayingTime(20_000, 22_500)); assertFalse(StreamTracks.samePlayingTime(3_600_000, 1_800_000)); assertFalse(StreamTracks.samePlayingTime(30_000, 60_000)); assertFalse(StreamTracks.samePlayingTime(0, 0))
    }

    // ------------------------------------------------------------------------------------------------ playlists

    private fun master(s: String) = (Hls.parse("#EXTM3U\n$s", "https://x.test/m.m3u8") as Hls.MasterPlaylist).master

    @Test fun theSoundListAVariantNeeds() {
        val a = "#EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID=\"g\",NAME=\"%s\",DEFAULT=%s%s\n"; fun m(n: String, def: Boolean, uri: String?) = a.format(n, if (def) "YES" else "NO", uri?.let { ",URI=\"$it\"" } ?: "")
        val inf = "#EXT-X-STREAM-INF:BANDWIDTH=1000000,CODECS=\"avc1.64001f,mp4a.40.2\",AUDIO=\"g\"\nv.m3u8\n"
        assertEquals("https://x.test/en.m3u8", master(m("fr", false, "fr.m3u8") + m("en", true, "en.m3u8") + inf).let { it.audioFor(it.variants[0])?.url })
        assertNull("the default one is inside the picture: the French one is not taken instead", master(m("en", true, null) + m("fr", false, "fr.m3u8") + inf).let { it.audioFor(it.variants[0]) })
        assertNull(master(m("en", false, null) + m("fr", false, "fr.m3u8") + inf).let { it.audioFor(it.variants[0]) })
        assertEquals("https://x.test/fr.m3u8", master(m("fr", false, "fr.m3u8") + m("de", false, "de.m3u8") + inf).let { it.audioFor(it.variants[0])?.url })
        val bare = "#EXT-X-STREAM-INF:BANDWIDTH=1000000,CODECS=\"avc1.64001f\"\nv.m3u8\n"
        assertEquals("a variant that says it is silent and names no group takes the list's sound", "https://x.test/en.m3u8", master(m("en", true, "en.m3u8") + bare).let { it.audioFor(it.variants[0])?.url })
        assertNull("one that does not say is left alone", master(m("en", true, "en.m3u8") + "#EXT-X-STREAM-INF:BANDWIDTH=1000000\nv.m3u8\n").let { it.audioFor(it.variants[0]) })
    }

    @Test fun codecsThatAreSoundAndSoundFewPlayersKnow() {
        fun v(c: String) = master("#EXT-X-STREAM-INF:BANDWIDTH=1,CODECS=\"$c\"\nv.m3u8\n").variants[0]
        assertTrue(v("avc1.64001f").pictureOnly); assertTrue(v("hvc1.1.6.L120").pictureOnly); assertFalse(v("avc1.64001f,ec-3").pictureOnly); assertFalse(v("").pictureOnly)
        assertTrue(v("avc1.64001f,ec-3").rareSound); assertTrue(v("avc1.64001f,ac-3").rareSound); assertFalse(v("avc1.64001f,mp4a.40.2").rareSound); assertFalse(v("avc1.64001f,mp4a.40.2,ec-3").rareSound); assertFalse(v("avc1.64001f").rareSound)
    }

    @Test fun aPlaylistThatChangesItsInitSection() {
        val m = (Hls.parse("#EXTM3U\n#EXT-X-VERSION:7\n#EXT-X-TARGETDURATION:4\n#EXT-X-MAP:URI=\"a.mp4\"\n#EXTINF:4,\n1.m4s\n#EXT-X-DISCONTINUITY\n#EXT-X-MAP:URI=\"ad.mp4\"\n#EXTINF:4,\n2.m4s\n#EXT-X-DISCONTINUITY\n#EXT-X-MAP:URI=\"a.mp4\"\n#EXTINF:4,\n3.m4s\n#EXT-X-ENDLIST\n", "https://x.test/v.m3u8") as Hls.MediaPlaylist).media
        assertNull("it used to be refused", m.problem); assertEquals(listOf(0, 1, 0), m.segments.map { it.map }); assertEquals(listOf("https://x.test/a.mp4", "https://x.test/ad.mp4"), m.inits.map { it.url }); assertEquals("https://x.test/a.mp4", m.init!!.url)
    }

    private fun mpd(vararg sets: String) = Dash.parse("<MPD type=\"static\" mediaPresentationDuration=\"PT8S\"><Period>" + sets.joinToString("") + "</Period></MPD>", "https://x.test/m.mpd")!!
    private fun set(mime: String, id: String, codecs: String, extra: String = "") = "<AdaptationSet mimeType=\"$mime\" $extra><SegmentTemplate timescale=\"1000\" duration=\"2000\" initialization=\"$id-i\" media=\"$id-${'$'}Number${'$'}\"/><Representation id=\"$id\" bandwidth=\"90000\" width=\"640\" height=\"360\" codecs=\"$codecs\"/></AdaptationSet>"

    @Test fun theSoundOfAManifest() {
        assertEquals("AAC before Dolby of the same language", "aac", mpd(set("audio/mp4", "dolby", "ec-3", "lang=\"en\""), set("audio/mp4", "aac", "mp4a.40.2", "lang=\"en\"")).sound!!.id)
        assertEquals("but not a foreign one", "dolby", mpd(set("audio/mp4", "dolby", "ec-3", "lang=\"en\""), set("audio/mp4", "aac", "mp4a.40.2", "lang=\"fr\"")).sound!!.id)
        assertEquals("opus", mpd(set("audio/webm", "webm", "opus"), set("audio/mp4", "opus", "opus")).sound!!.id)
        assertNull("only WebM: an MP4 cannot hold it as it is", mpd(set("video/mp4", "v", "avc1.64001f"), set("audio/webm", "webm", "opus")).sound)
        assertEquals("H.264 before AV1", listOf("h"), mpd(set("video/mp4", "a1", "av01.0.05M.08"), set("video/mp4", "h", "avc1.64001f")).pictures.map { it.id })
        assertEquals("AV1 when there is nothing else", listOf("a1"), mpd(set("video/mp4", "a1", "av01.0.05M.08")).pictures.map { it.id })
    }
}
