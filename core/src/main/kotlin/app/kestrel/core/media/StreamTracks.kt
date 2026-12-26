package app.kestrel.core.media

import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * What the first bytes of a stream say it holds (VDL1): a page's player often asks for the picture and the sound of one video in two lists of their own, and when only those were seen (the list that names both was built by a
 * script) nothing tells that one of them is silent. The video sheet asks here, pairs the two, and says so when a picture has no sound.
 */
object StreamTracks {
    /** [sound]: the codec's plain name when there is sound ("AAC", "Dolby E-AC-3"), "" when it is not known by name. */
    class Tracks(val picture: Boolean, val sound: Boolean, val soundName: String = "")

    /** Enough of a segment to meet its program table; an init section is smaller. */
    const val HEAD = 96 * 1024

    /** Null = these bytes do not tell. */
    fun of(b: ByteArray, n: Int = b.size): Tracks? {
        val skip = SegmentPrefix.length(b, n, ts = true).let { if (it > 0) it else SegmentPrefix.imageLength(b, n, ts = false) }
        val len = n - skip
        if (len < 16) return null
        val h = if (skip == 0 && n == b.size) b else b.copyOfRange(skip, n)
        if (Fmp4Demux.looksLike(h, len)) {
            val i = FragToMp4.probe(h, 0, len).init ?: return null
            return Tracks(i.video != null, i.audio != null, i.audio?.let { fourccName(it.fourcc) }.orEmpty())
        }
        if (h[0].toInt() == 0x47) {
            val d = TsDemux(object : TsDemux.Out {
                override fun video(es: ByteArray, len: Int, pts: Long, dts: Long) {}
                override fun audio(es: ByteArray, len: Int, pts: Long) {}
            })
            try { d.feed(h, 0, len) } catch (e: RuntimeException) { return null }
            return if (!d.programKnown) null else Tracks(d.videoType != 0, d.audioType != 0, when (d.audioType) { 0 -> ""; SoundEs.AAC -> "AAC"; SoundEs.AC3 -> fourccName("ac-3"); SoundEs.EAC3 -> fourccName("ec-3"); else -> TsToMp4.audioName(d.audioType) })
        }
        if (h[0] == 'I'.code.toByte() && h[1] == 'D'.code.toByte() && h[2] == '3'.code.toByte()) return Tracks(false, true)
        if (Adts.frames(h, 0, len).size >= 2) return Tracks(false, true, "AAC")
        return null
    }

    /** The start of an AES-128 segment in the clear (whole blocks only); null when the key does not fit. */
    fun decrypt(b: ByteArray, key: ByteArray, iv: ByteArray): ByteArray? = try {
        val c = Cipher.getInstance("AES/CBC/NoPadding")
        c.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(iv))
        c.doFinal(b, 0, b.size and 15.inv())
    } catch (e: Exception) { null }

    /** "ec-3" -> "Dolby E-AC-3". */
    fun fourccName(c: String): String = when (c) { "mp4a" -> "AAC"; "ac-3" -> "Dolby AC-3"; "ec-3" -> "Dolby E-AC-3"; "ac-4" -> "Dolby AC-4"; "Opus" -> "Opus"; "fLaC" -> "FLAC"; "alac" -> "ALAC"; "dtsc", "dtsh", "dtsl", "dtse", "dtsx" -> "DTS"; else -> "" }

    /** One stream's list of sound as a partner for a silent picture: equally long (within 2 % or 3 seconds). */
    fun samePlayingTime(aMs: Long, bMs: Long): Boolean = aMs > 0 && bMs > 0 && Math.abs(aMs - bMs) <= maxOf(3_000L, maxOf(aMs, bMs) / 50)
}
