package app.playerm.data

import org.json.JSONArray
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * Đổi thư mục mô hình (hộp Mô hình, HANDOFF mục 25): tắt SubAI (để nó và llama-server nhả file), chuyển các thư mục
 * gói đã tải sang thư mục mới nếu Sơn chọn "Chuyển sang", rồi ghi Cài đặt. Chỉ đụng tới thư mục của các gói SubAI
 * biết (và packs/), nên thư mục Sơn chọn có file khác cũng không bị xoá. Cùng ổ thì đổi chỗ (nhanh); khác ổ thì chép
 * hết, kiểm cỡ, rồi mới xoá bản cũ, nên dừng giữa chừng bản cũ vẫn còn.
 */
object ModelsMove {

    /** Thư mục [a] nằm trong [b] (hoặc trùng). */
    fun inside(a: File, b: File): Boolean {
        val x = a.canonicalFile.toPath()
        val y = b.canonicalFile.toPath()
        return x.startsWith(y)
    }

    /** Tên các thư mục gói hiện có trong thư mục mô hình (hỏi SubAI trước khi tắt nó). */
    fun packDirs(): List<String> {
        val a = try {
            SubAi.get("/models", 30).optJSONArray("packs") ?: JSONArray()
        } catch (e: Exception) {
            throw IOException("không hỏi được danh sách mô hình (${e.message ?: e}); chọn \"Để nguyên\" hoặc thử lại", e)
        }
        return (0 until a.length()).map { a.getJSONObject(it).optString("id") }.filter { it.isNotEmpty() } + "packs" + "cuda-cache"
    }

    /**
     * Đổi sang [to] ("" hoặc thư mục mặc định = về mặc định). [move]: chuyển gói cũ sang. [progress]: chữ báo tiến độ.
     * Trả câu báo kết quả.
     */
    fun change(to: File, move: Boolean, progress: (String) -> Unit): String {
        val from = AppDirs.models()
        if (from.canonicalFile == to.canonicalFile) return "Đang dùng thư mục này rồi."
        if (inside(to, from) || inside(from, to)) throw IOException("thư mục mới không được nằm trong thư mục cũ hay ngược lại")
        to.mkdirs()
        if (!to.isDirectory || !to.canWrite()) throw IOException("không ghi được vào ${to.absolutePath}")
        val names = if (move) packDirs() else emptyList()
        progress("Đang tắt phần nghe tiếng…")
        SubAi.hold = true
        try {
            SubAi.stop()
            Thread.sleep(1500)
            return moveAndSave(from, to, move, names, progress)
        } finally {
            SubAi.hold = false
        }
    }

    private fun moveAndSave(from: File, to: File, move: Boolean, names: List<String>, progress: (String) -> Unit): String {
        var moved = 0
        if (move) {
            val entries = names.map { File(from, it) }.filter { it.exists() }
            val total = entries.sumOf { size(it) }.coerceAtLeast(1)
            var done = 0L
            // kiểm trước khi đụng vào gì, để lúc trả lại không xoá nhầm thư mục sẵn có của Sơn
            for (src in entries) if (File(to, src.name).exists()) {
                throw IOException("thư mục mới đã có ${src.name}; chọn thư mục khác hoặc xoá nó trước")
            }
            val renamedList = ArrayList<File>()
            try {
                for (src in entries) {
                    val dst = File(to, src.name)
                    // cùng ổ: đổi chỗ một lần
                    val renamed = runCatching { Files.move(src.toPath(), dst.toPath(), StandardCopyOption.ATOMIC_MOVE); true }.getOrDefault(false)
                    if (renamed) {
                        renamedList += src
                        progress("Đã chuyển ${src.name}")
                    } else {
                        copyTree(src, dst) { n ->
                            done += n
                            progress("Đang chuyển mô hình: ${done * 100 / total}% (${humanSize(done)} / ${humanSize(total)})")
                        }
                        if (size(dst) != size(src)) throw IOException("chép ${src.name} chưa đủ (bản cũ vẫn còn)")
                    }
                    moved++
                }
            } catch (e: Exception) {
                // hỏng giữa chừng: trả các gói đã đổi chỗ về thư mục cũ, bỏ bản chép dở; Cài đặt chưa đổi
                for (src in renamedList) runCatching { Files.move(File(to, src.name).toPath(), src.toPath(), StandardCopyOption.ATOMIC_MOVE) }
                for (src in entries) if (src !in renamedList && src.exists()) File(to, src.name).deleteRecursively()
                throw e
            }
            // chép đủ cả rồi mới xoá bản cũ
            for (src in entries) if (src.exists()) src.deleteRecursively()
        }
        Settings.putString("modelsDir", if (to.canonicalFile == AppDirs.defaultModels.canonicalFile) "" else to.absolutePath)
        return when {
            move -> "Đã chuyển $moved gói sang ${to.absolutePath}"
            else -> "Đã đổi sang ${to.absolutePath}. Mô hình cũ vẫn ở ${from.absolutePath} (tải lại khi cần, bản cũ anh tự xoá)."
        }
    }

    private fun size(f: File): Long = if (f.isDirectory) (f.listFiles() ?: emptyArray()).sumOf { size(it) } else f.length()

    private fun copyTree(src: File, dst: File, step: (Long) -> Unit) {
        if (src.isDirectory) {
            dst.mkdirs()
            for (c in src.listFiles() ?: emptyArray()) copyTree(c, File(dst, c.name), step)
            return
        }
        src.inputStream().use { input ->
            dst.outputStream().use { out ->
                val buf = ByteArray(1 shl 20)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    step(n.toLong())
                }
            }
        }
    }
}
