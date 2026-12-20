package app.playerm.data

import app.playerm.core.Nas
import app.playerm.core.NasFs
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpHandler
import com.sun.net.httpserver.HttpServer
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/**
 * Máy chủ HTTP nội bộ (127.0.0.1) để VLC phát file trên NAS (SMB, WebDAV, FTP) như một link thường.
 * Hỗ trợ Range để tua. Giống cách readerPM làm cho trình phát trên điện thoại.
 */
object StreamServer {
    private class Target(val nasId: String, val path: String) {
        @Volatile var size: Long = -2
    }

    private val targets = ConcurrentHashMap<String, Target>()

    private val server: HttpServer by lazy {
        HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0).apply {
            createContext("/s/", HttpHandler { ex -> handle(ex) })
            createContext("/hls/", HttpHandler { ex -> app.playerm.core.HlsProxy.handle(ex) })
            executor = Executors.newCachedThreadPool { r -> Thread(r, "playerm-stream").apply { isDaemon = true } }
            start()
        }
    }

    fun url(nasId: String, path: String): String {
        val token = UUID.randomUUID().toString().replace("-", "")
        targets[token] = Target(nasId, path)
        val name = URLEncoder.encode(path.substringAfterLast('/'), StandardCharsets.UTF_8).replace("+", "%20")
        return "http://127.0.0.1:${server.address.port}/s/$token/$name"
    }

    /** Luồng HLS qua proxy (HANDOFF mục 15a): VLC phát được cả luồng có đầu giả, khoá AES, cần Referer/Cookie. */
    fun hls(url: String, headers: Map<String, String>): String =
        "http://127.0.0.1:${server.address.port}" + app.playerm.core.HlsProxy.register(url, headers)

    private fun handle(ex: HttpExchange) {
        try {
            val token = ex.requestURI.path.removePrefix("/s/").substringBefore('/')
            val t = targets[token]
            val n = t?.let { Nas.get(it.nasId) }
            if (t == null || n == null) {
                ex.sendResponseHeaders(404, -1)
                return
            }
            if (t.size == -2L) t.size = try { NasFs.size(n, t.path) } catch (e: Exception) { -1L }
            val size = t.size
            val h = ex.responseHeaders
            h.add("Content-Type", mime(t.path))
            h.add("Accept-Ranges", "bytes")

            var start = 0L
            var end = size - 1
            var partial = false
            val range = ex.requestHeaders.getFirst("Range")
            if (range != null && range.startsWith("bytes=") && size > 0) {
                val spec = range.removePrefix("bytes=").substringBefore(',').trim()
                val a = spec.substringBefore('-')
                val b = spec.substringAfter('-', "")
                if (a.isEmpty()) {
                    start = (size - (b.toLongOrNull() ?: 0L)).coerceAtLeast(0L)
                } else {
                    start = a.toLongOrNull() ?: 0L
                    if (b.isNotEmpty()) end = minOf(b.toLongOrNull() ?: end, size - 1)
                }
                if (start >= size) {
                    h.add("Content-Range", "bytes */$size")
                    ex.sendResponseHeaders(416, -1)
                    return
                }
                partial = true
                h.add("Content-Range", "bytes $start-$end/$size")
            }
            val len = if (size > 0) end - start + 1 else 0L
            val code = if (partial) 206 else 200
            if (ex.requestMethod.equals("HEAD", ignoreCase = true)) {
                if (size > 0) h.add("Content-Length", len.toString())
                ex.sendResponseHeaders(code, -1)
                return
            }
            ex.sendResponseHeaders(code, if (size > 0) len else 0)
            NasFs.open(n, t.path, start).use { input ->
                ex.responseBody.use { out -> copy(input, out, if (size > 0) len else Long.MAX_VALUE) }
            }
        } catch (e: IOException) {
            // VLC đóng kết nối khi tua: bình thường.
        } catch (e: Exception) {
            // bỏ qua
        } finally {
            ex.close()
        }
    }

    private fun copy(input: InputStream, out: OutputStream, limit: Long) {
        val buf = ByteArray(256 * 1024)
        var left = limit
        while (left > 0) {
            val r = input.read(buf, 0, minOf(buf.size.toLong(), left).toInt())
            if (r < 0) break
            out.write(buf, 0, r)
            left -= r
        }
    }

    private fun mime(path: String) = when (path.substringAfterLast('.', "").lowercase()) {
        "mp4", "m4v" -> "video/mp4"
        "mkv" -> "video/x-matroska"
        "webm" -> "video/webm"
        "avi" -> "video/x-msvideo"
        "mov" -> "video/quicktime"
        "ts", "m2ts", "mts" -> "video/mp2t"
        "mp3" -> "audio/mpeg"
        else -> "application/octet-stream"
    }
}
