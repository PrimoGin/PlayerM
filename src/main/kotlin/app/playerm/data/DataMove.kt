package app.playerm.data

import org.json.JSONObject
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * Chuyển dữ liệu PlayerM giữa %LOCALAPPDATA%\PlayerM và thư mục `data` cạnh PlayerM.exe (portable, HANDOFF mục 29).
 * Bấm trong Cài đặt chỉ ghi dấu `import-from.txt` (đường thư mục cũ) vào thư mục mới; lần mở PlayerM sau, trước khi
 * đọc Cài đặt, [importIfAsked] chép cài đặt, khoá, nas.json, ảnh nhỏ… sang. **Không chép mô hình và cuda-cache**
 * (nặng): nếu đang dùng thư mục mô hình mặc định của chỗ cũ thì Cài đặt trỏ `modelsDir` về đó, mô hình vẫn dùng được;
 * muốn chuyển mô hình thì dùng "Đổi thư mục…" như thường. Bản cũ để nguyên (không xoá), hỏng giữa chừng không mất gì.
 */
object DataMove {
    const val MARK = "import-from.txt"
    private val SKIP = setOf("models", "cuda-cache", "subai.pid", MARK, "turn-off.txt")

    /** Bật portable: tạo `data` cạnh PlayerM.exe, ghi dấu để lần mở sau chép từ LOCALAPPDATA. */
    fun enablePortable(): String {
        val p = AppDirs.portableDir ?: return "Chỉ bật được khi chạy bản PlayerM portable."
        p.mkdirs()
        File(p, "turn-off.txt").delete()
        if (!p.isDirectory || !p.canWrite()) return "Không ghi được vào ${p.absolutePath} (thư mục app chỉ đọc?)."
        try {
            File(p, MARK).writeText(AppDirs.base.absolutePath, Charsets.UTF_8)
        } catch (e: Exception) {
            return "Không ghi được vào ${p.absolutePath}: ${e.message ?: e}"
        }
        return "Đã chuẩn bị. Đóng rồi mở lại PlayerM: dữ liệu sẽ chép sang ${p.absolutePath}."
    }

    /** Tắt portable: ghi dấu để lần mở sau chép `data` về LOCALAPPDATA; `data` để nguyên, có `turn-off.txt`. */
    fun disablePortable(): String {
        val p = AppDirs.portableDir ?: return "Không phải bản portable."
        val local = AppDirs.localDir.apply { mkdirs() }
        try {
            File(local, MARK).writeText(p.absolutePath, Charsets.UTF_8)
            File(p, "turn-off.txt").writeText("PlayerM: tắt lưu dữ liệu trong thư mục app", Charsets.UTF_8)
        } catch (e: Exception) {
            return "Không ghi được: ${e.message ?: e}"
        }
        return "Đã chuẩn bị. Đóng rồi mở lại PlayerM: dữ liệu sẽ chép về ${local.absolutePath}."
    }

    /** Số file không chép được ở lần chuyển vừa rồi (0 = đủ, hoặc không có chuyển); Main báo cho Sơn. */
    var failed = 0
        private set
    var from: String = ""
        private set

    /** Chạy lúc mở app (AppDirs.init), trước khi Settings đọc settings.json. */
    fun importIfAsked(base: File) {
        val mark = File(base, MARK)
        if (!mark.isFile) return
        val from = File(runCatching { mark.readText(Charsets.UTF_8).trim() }.getOrDefault(""))
        this.from = from.path
        try {
            if (from.isDirectory && from.canonicalFile != base.canonicalFile) {
                for (f in from.listFiles() ?: emptyArray()) {
                    if (f.name in SKIP || f.name.endsWith(".log")) continue
                    copyTree(f, File(base, f.name))
                }
                // mô hình ở thư mục mặc định của chỗ cũ: trỏ Cài đặt về đó để khỏi tải lại
                val sf = File(base, "settings.json")
                val o = runCatching { JSONObject(sf.readText(Charsets.UTF_8)) }.getOrDefault(JSONObject())
                val oldModels = File(from, "models")
                if (o.optString("modelsDir").isBlank() && oldModels.isDirectory && !(oldModels.list()?.isEmpty() ?: true)) {
                    o.put("modelsDir", oldModels.absolutePath)
                    sf.writeText(o.toString(2), Charsets.UTF_8)
                }
            }
        } catch (_: Exception) {
            // chép dở: bản cũ vẫn còn nguyên; lần sau bấm lại
        } finally {
            mark.delete()
        }
    }

    private fun copyTree(src: File, dst: File) {
        if (src.isDirectory) {
            dst.mkdirs()
            for (c in src.listFiles() ?: emptyArray()) copyTree(c, File(dst, c.name))
        } else {
            dst.parentFile?.mkdirs()
            // một file bị khoá thì bỏ qua file đó, chép tiếp phần còn lại
            try {
                Files.copy(src.toPath(), dst.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.COPY_ATTRIBUTES)
            } catch (_: Exception) {
                failed++
            }
        }
    }
}
