package app.playerm.data

import java.io.File
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import kotlin.concurrent.thread

/**
 * Một PlayerM duy nhất (HANDOFF mục 30): mở bằng PlayerM / nhấp đúp file khi PlayerM đang chạy thì gửi đường dẫn sang
 * cửa sổ đang mở (cổng TCP cố định trên 127.0.0.1) rồi thoát, không mở cửa sổ thứ hai. Chỉ nhận đường dẫn file/thư
 * mục có thật trên máy.
 */
object SingleInstance {
    private const val PORT = 47613
    private const val HELLO = "PLAYERM1"
    private var server: ServerSocket? = null

    /** Có PlayerM khác đang chạy thì đưa [paths] cho nó và trả true (bản này thoát). */
    fun handOff(paths: List<String>): Boolean {
        val s = try {
            ServerSocket().apply { bind(InetSocketAddress(InetAddress.getLoopbackAddress(), PORT), 8) }
        } catch (_: Exception) {
            null
        }
        if (s != null) {
            server = s
            return false
        }
        allowForeground()
        return try {
            Socket().use { c ->
                c.connect(InetSocketAddress(InetAddress.getLoopbackAddress(), PORT), 1500)
                c.getOutputStream().bufferedWriter(Charsets.UTF_8).apply {
                    write(HELLO); write("\n")
                    for (p in paths) { write(p); write("\n") }
                    flush()
                }
                c.shutdownOutput()
                c.soTimeout = 6000
                // đợi bên kia nhận xong; không trả lời (đang treo, hay chương trình khác giữ cổng) thì cứ mở bình thường
                if (c.getInputStream().read() != 1) throw java.io.IOException("bên kia không nhận")
            }
            true
        } catch (_: Exception) {
            false // cổng bị chiếm bởi chương trình khác: cứ mở bình thường
        }
    }

    @Suppress("FunctionName")
    private interface U32 : com.sun.jna.win32.StdCallLibrary {
        fun AllowSetForegroundWindow(pid: Int): Boolean
    }

    /** Bản vừa được Explorer mở có quyền lên trước; chuyển quyền đó cho bản đang chạy, để nó nhận luôn bàn phím. */
    private fun allowForeground() {
        if (!System.getProperty("os.name").lowercase().contains("win")) return
        runCatching { com.sun.jna.Native.load("user32", U32::class.java).AllowSetForegroundWindow(-1) } // ASFW_ANY
    }

    /** Bắt đầu đóng PlayerM: thả cổng ngay, để đóng rồi mở lại liền thì bản mới tự mở chứ không gửi sang bản đang tắt. */
    fun release() {
        runCatching { server?.close() }
        server = null
    }

    /** Nghe PlayerM mở sau gửi sang; [onOpen] chạy ở luồng nghe (danh sách rỗng = chỉ đưa cửa sổ lên trước). */
    fun listen(onOpen: (List<File>) -> Unit) {
        val s = server ?: return
        thread(isDaemon = true, name = "playerm-single") {
            while (!s.isClosed) {
                val c = try { s.accept() } catch (_: Exception) { break }
                try {
                    c.use {
                        c.soTimeout = 3000
                        // không dùng readLines(): nó đóng luôn kết nối, không trả lời được và mất file vừa nhận
                        val lines = c.getInputStream().bufferedReader(Charsets.UTF_8).lineSequence().toList()
                        if (lines.firstOrNull() == HELLO) {
                            c.getOutputStream().write(1)
                            onOpen(lines.drop(1).filter { it.isNotBlank() }.map { File(it) }.filter { it.exists() })
                        }
                    }
                } catch (_: Exception) { }
            }
        }
    }
}
