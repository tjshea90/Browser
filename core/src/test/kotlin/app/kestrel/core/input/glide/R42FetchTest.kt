package app.kestrel.core.input.glide

import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * R42 scratch (REAL_SWIPES=1 R42_FETCH=<url> R42_FETCH_TO=build/x.bin): downloads ONE public research file to a git-ignored folder under core/build and prints what is in its first bytes.
 * Test-side only; nothing is committed. Used to look at the Vertanen mobile-text language models (CC BY 4.0) before deciding whether they can serve as word-pair data.
 */
class R42FetchTest {
    @Test fun fetch() {
        val url = System.getenv("R42_FETCH") ?: return
        assumeTrue(System.getenv("REAL_SWIPES") == "1")
        val to = File(System.getenv("R42_FETCH_TO") ?: "build/r42-fetch.bin")
        to.parentFile?.mkdirs()
        var cur = url
        var c: HttpURLConnection
        var hops = 0
        while (true) {
            c = URL(cur).openConnection() as HttpURLConnection
            c.connectTimeout = 30_000; c.readTimeout = 120_000; c.instanceFollowRedirects = false
            c.setRequestProperty("User-Agent", System.getenv("R42_UA") ?: "swoop-eval")
            val code = c.responseCode
            println("R42FETCH $cur -> HTTP $code type=${c.contentType} length=${c.contentLengthLong}")
            if (code in 300..399 && hops++ < 6) { cur = URL(URL(cur), c.getHeaderField("Location")).toString(); c.disconnect(); continue }
            if (code != 200) { val err = (c.errorStream?.readBytes() ?: ByteArray(0)); to.writeBytes(err); println("R42FETCH error body saved (${err.size} bytes)"); }
            check(code == 200) { "HTTP $code" }
            break
        }
        c.inputStream.use { i -> to.outputStream().use { o -> i.copyTo(o) } }
        c.disconnect()
        val head = to.inputStream().use { i -> val b = ByteArray(600); val n = i.read(b); b.copyOf(maxOf(n, 0)) }
        println("R42FETCH saved ${to.length()} bytes to ${to.path}")
        println("R42FETCH first bytes hex: " + head.take(16).joinToString(" ") { "%02x".format(it) })
        println("R42FETCH first bytes text: " + String(head, Charsets.ISO_8859_1).map { if (it.code in 32..126 || it == '\n') it else '.' }.joinToString("").take(500).replace("\n", "\\n"))
    }
}
