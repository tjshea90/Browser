package app.kestrel.core.media

/** Frames of an elementary sound stream, whatever its codec: where each one's MP4 sample lies in the bytes, and what the first says the MP4 has to know. [type] is the transport-stream type of the codec. */
object SoundEs {
    class Frames(val offs: IntArray, val lens: IntArray)

    const val AAC = 0x0F
    const val AC3 = 0x81
    const val EAC3 = 0x87
    const val MPEG1 = 0x03
    const val MPEG2 = 0x04
    val SUPPORTED = intArrayOf(AAC, AC3, EAC3, MPEG1, MPEG2)

    /** The whole frames in `b[off until off+len]`, or null when there is none (or the codec is not one of [SUPPORTED]). */
    fun frames(type: Int, b: ByteArray, off: Int, len: Int): Frames? = when (type) {
        AAC -> Adts.frames(b, off, len).let { f -> if (f.isEmpty()) null else Frames(IntArray(f.size) { f[it].payloadOffset }, IntArray(f.size) { f[it].payloadLength }) }
        AC3 -> of(Ac3.frames(b, off, len))
        EAC3 -> of(Eac3.frames(b, off, len))
        MPEG1, MPEG2 -> of(Mp3.frames(b, off, len))
        else -> null
    }

    /** The sound track's configuration from the first frame at [off] (its header included), or null when it cannot be read. */
    fun config(type: Int, b: ByteArray, off: Int, end: Int): AudioCfg? = when (type) {
        AAC -> Adts.config(b, off, end - off)?.let { AudioCfg(Mp4Mux.KIND_AAC, it.sampleRate, it.channels, it.asc, Mp4Mux.AAC_FRAME) }
        AC3 -> Ac3.info(b, off, end)?.let { AudioCfg(Mp4Mux.KIND_AC3, it.sampleRate, it.channels, it.config, it.frameSamples) }
        EAC3 -> Eac3.info(b, off, end)?.let { AudioCfg(Mp4Mux.KIND_EAC3, it.sampleRate, it.channels, it.config, it.frameSamples) }
        MPEG1, MPEG2 -> Mp3.info(b, off, end)?.let { AudioCfg(Mp4Mux.KIND_MP3, it.sampleRate, it.channels, it.config, it.frameSamples) }
        else -> null
    }

    private fun of(f: List<AFrame>): Frames? = if (f.isEmpty()) null else Frames(IntArray(f.size) { f[it].offset }, IntArray(f.size) { f[it].length })
}
