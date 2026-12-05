package app.kestrel.browser.web

import android.os.Handler
import android.os.HandlerThread
import android.os.Process
import android.os.SystemClock
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.mediacodec.MediaCodecAdapter
import app.kestrel.core.media.PacedRelease

/**
 * The paced release of the own renderer ([GlPicture]) for a 60 fps video: each picture is held back until [LEAD_MS] before its time and released WITH its time.
 *
 * Why (the 1.11.0 report, the Android 10 source it was read against, and the 1.12.0 report that proved it): the renderer's thread needs about 14 ms of every
 * 16.7 ms to take a picture from the decoder, draw it and hand it to the screen, and a SurfaceTexture's queue REPLACES a picture that nobody has taken yet. Media3
 * hands a picture over 40 to 50 ms early, which only crowds the display's three buffers and the thread's queue (the renderer drew 51 to 52 of 59 pictures a
 * second). Held until 32 ms before its time, the picture meets a thread that is ready for it: 58 of 59 pictures a second, 0 dropped, 99 to 100 % of the released
 * ones drawn. The picture is released WITH its time (releaseOutputBuffer(index, time)), so the renderer still stamps it for the right refresh.
 *
 * Safety: the held pictures are cancelled (under the lock the release takes) whenever the codec is flushed, a seek happens, or the codec is released;
 * a release that still finds the codec changed is swallowed; five of those in ten seconds turn the whole thing off for the rest of the process.
 * Only used while the own renderer is the video's output and the video is [MIN_FPS] or faster. (Ported from YT Lite 1.15.0, which also had a second mode for the
 * TextureView and a ladder with a processor hold and a half-rate rung above this; its reports showed they bought nothing, so they were not ported.)
 * Kestrel wraps the CODEC (see [PacedAdapterFactory]) instead of replacing the video renderer, so the stock renderer is untouched.
 */
@UnstableApi
internal class EvenRelease {
    companion object {
        const val LEAD_MS = PacedRelease.LEAD_MS
        const val LEAD_NS = PacedRelease.LEAD_NS
        const val MIN_FPS = PacedRelease.MIN_FPS
        fun eligible(fps: Float): Boolean = PacedRelease.eligible(fps)
        private const val STRIKES_MAX = 5
        private const val STRIKE_WINDOW_MS = 10_000L
    }

    private val lock = Any()
    private var generation = 0
    @Volatile var broken = false
        private set
    private var strikes = 0
    private var strikeSince = 0L
    private var pending = 0
    private var thread: HandlerThread? = null
    private var handler: Handler? = null
    /** how many pictures were held back and handed over late, on time, since the process began; for the report */
    @Volatile var heldTotal = 0L
        private set
    @Volatile var sentAsStock = 0L
        private set
    /** why it switched itself off ("" = it did not) */
    @Volatile var offWhy = ""
        private set

    private fun looper(): Handler? {
        handler?.let { return it }
        return synchronized(lock) {
            handler ?: runCatching {
                val t = HandlerThread("even-release", Process.THREAD_PRIORITY_DISPLAY)
                t.start()
                thread = t
                Handler(t.looper).also { handler = it }
            }.getOrNull()
        }
    }

    /** the picture [index] of [codec], due at [targetNs]: held back until [LEAD_MS] before it and sent with the time, or sent now exactly as the stock renderer would (see [holdForLeadNs]) */
    fun release(codec: MediaCodecAdapter, index: Int, targetNs: Long) {
        val now = System.nanoTime()
        val hold = if (broken) null else PacedRelease.holdForLeadNs(targetNs, now, LEAD_NS)
        val h = if (hold == null) null else looper()
        val mine: Int
        val room: Boolean
        synchronized(lock) { mine = generation; room = pending < PacedRelease.MAX_HELD; if (room && h != null && hold != null) pending++ }
        if (hold == null || h == null || !room) { sentAsStock++; codec.releaseOutputBuffer(index, targetNs); return }
        heldTotal++
        h.postAtTime({ fire(codec, index, mine, targetNs) }, PacedRelease.uptimeAt(SystemClock.uptimeMillis(), hold))
    }

    private fun fire(codec: MediaCodecAdapter, index: Int, mine: Int, stampNs: Long) {
        synchronized(lock) {
            if (mine != generation) return
            if (pending > 0) pending--
            try {
                codec.releaseOutputBuffer(index, stampNs)
            } catch (e: RuntimeException) {
                // the codec was flushed, stopped or released between the cancel and this call (a stale index); a run of them means it is not working here
                val now = SystemClock.elapsedRealtime()
                if (now - strikeSince > STRIKE_WINDOW_MS) { strikeSince = now; strikes = 0 }
                if (++strikes >= STRIKES_MAX) { broken = true; offWhy = e.javaClass.simpleName }
            }
        }
    }

    /** the codec was flushed (a seek, a new surface that needs one) or released: nothing held may be sent after this returns */
    fun cancel() {
        synchronized(lock) {
            generation++
            pending = 0
            handler?.removeCallbacksAndMessages(null)
        }
    }

    /** for the report: how many pictures were held back / sent as the stock renderer does */
    fun summary(): String = "held $heldTotal, sent as stock $sentAsStock" + if (broken) ", switched off after errors ($offWhy)" else ""
}

/**
 * the codec, except that a timed release goes through [EvenRelease] while [on] says so (asked for every picture: the own renderer may have gone since the adapter was made); everything
 * else is the codec's own. Nothing held back may reach a codec that has been flushed (a seek, a new surface that needs one) or released, so both cancel what is held first.
 */
@UnstableApi
internal class EvenAdapter(private val d: MediaCodecAdapter, private val even: EvenRelease, private val on: () -> Boolean = { true }) : MediaCodecAdapter by d {
    override fun releaseOutputBuffer(index: Int, renderTimeStampNs: Long) {
        if (on()) even.release(d, index, renderTimeStampNs) else d.releaseOutputBuffer(index, renderTimeStampNs)
    }
    override fun flush() { even.cancel(); d.flush() }
    override fun release() { even.cancel(); d.release() }
    override fun registerOnBufferAvailableListener(listener: MediaCodecAdapter.OnBufferAvailableListener): Boolean = d.registerOnBufferAvailableListener(listener)
}

/**
 * The codec factory of a film that may be shown by the own renderer ([GlPicture]): wraps the stock factory's codec in an [EvenAdapter] when the film is fast enough ([EvenRelease.eligible]) and
 * tells [onNewCodec] every time a codec is made (the old one has been drained and released by then and the new one has released no picture yet: the moment for the renderer's fresh texture,
 * see GlPicture.newTexture). The stock video renderer is NOT replaced (YT Lite replaced it; here the renderer stays Media3's own, so nothing changes for a film that is not paced).
 */
@UnstableApi
internal class PacedAdapterFactory(
    private val inner: MediaCodecAdapter.Factory,
    private val even: EvenRelease,
    private val ownOn: () -> Boolean,
    private val onNewCodec: () -> Unit,
) : MediaCodecAdapter.Factory {
    override fun createAdapter(configuration: MediaCodecAdapter.Configuration): MediaCodecAdapter {
        val a = inner.createAdapter(configuration)
        runCatching { if (ownOn()) onNewCodec() }
        return if (!even.broken && EvenRelease.eligible(configuration.format.frameRate)) EvenAdapter(a, even, ownOn) else a
    }
}
