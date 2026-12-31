package app.kestrel.core.download

import java.io.ByteArrayOutputStream
import java.io.InputStream

/**
 * AH3 F9: the read loops of the finder's own look-ups (a playlist, a piece of a media file). They all run on one thread, so each has an end: a server that sends a byte now and then never hits the socket's
 * own read timeout and used to block every look-up behind it.
 */
object ProbeRead {
    /** A server that ignores Range sends the file from its start; no more than this is read only to be thrown away. */
    const val MAX_SKIP = 1024L * 1024

    private fun nowMs() = System.nanoTime() / 1_000_000L

    /** The whole body; null when it is empty, longer than [max] bytes, or not there after [ms]. */
    fun all(body: InputStream, max: Int, ms: Long, now: () -> Long = ::nowMs): ByteArray? {
        val until = now() + ms
        val out = ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        while (true) {
            val n = body.read(buf); if (n < 0) break
            out.write(buf, 0, n)
            if (out.size() > max || now() > until) return null
        }
        return if (out.size() > 0) out.toByteArray() else null
    }

    /** At most [want] bytes after the first [skip] ones; what arrived within [ms] is kept. Null when there is nothing (also when more than [MAX_SKIP] bytes would have to be skipped: nothing is read then). */
    fun part(body: InputStream, skip: Long, want: Int, ms: Long, now: () -> Long = ::nowMs): ByteArray? {
        if (skip > MAX_SKIP) return null
        val until = now() + ms
        val out = ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        var left = skip
        while (out.size() < want) {
            val n = body.read(buf); if (n < 0) break
            val s = minOf(left, n.toLong()).toInt(); left -= s
            if (n > s) out.write(buf, s, minOf(n - s, want - out.size()))
            if (now() > until) break
        }
        return if (out.size() > 0) out.toByteArray() else null
    }
}
