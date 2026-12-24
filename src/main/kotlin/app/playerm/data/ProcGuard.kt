package app.playerm.data

import com.sun.jna.Library
import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.WString
import java.io.File

/**
 * Tiến trình con của PlayerM không được sống sót sau PlayerM (HANDOFF mục 26). Trước đây SubAI văng (lỗi trong DLL)
 * thì không kịp tắt llama-server; PlayerM bị tắt ngang thì SubAI còn chạy. Chúng giữ file nên Sơn không xoá được thư
 * mục cũ, và giữ VRAM.
 *
 * - [adopt]: cho SubAI vào một Job Object của Windows có cờ KILL_ON_JOB_CLOSE. Mọi tiến trình SubAI mở sau đó
 *   (llama-server, tiến trình đo tốc độ) cũng vào job. PlayerM giữ handle của job; PlayerM thoát kiểu gì (đóng, văng,
 *   bị tắt trong Task Manager) thì Windows đóng handle và tắt cả cây. Chỉ SubAI vào job, PlayerM thì không, để trình
 *   duyệt hay Explorer PlayerM mở không bị tắt theo.
 * - [cleanLeftovers]: lúc mở PlayerM, tắt SubAI cũ (theo subai.pid) và llama-server cũ (exe nằm trong thư mục mô hình)
 *   còn sót từ bản trước.
 */
object ProcGuard {
    @Suppress("FunctionName")
    private interface K32 : Library {
        fun CreateJobObjectW(sa: Pointer?, name: WString?): Pointer?
        fun SetInformationJobObject(job: Pointer, cls: Int, info: Pointer, size: Int): Boolean
        fun OpenProcess(access: Int, inherit: Boolean, pid: Int): Pointer?
        fun AssignProcessToJobObject(job: Pointer, process: Pointer): Boolean
        fun SetPriorityClass(process: Pointer, cls: Int): Boolean
        fun CloseHandle(h: Pointer): Boolean
        fun TerminateProcess(process: Pointer, code: Int): Boolean
    }

    private val k32: K32? by lazy {
        if (!System.getProperty("os.name").lowercase().contains("win")) null
        else runCatching { Native.load("kernel32", K32::class.java) }.getOrNull()
    }

    /** Job dùng suốt đời PlayerM (không đóng: đóng là tắt cả cây). */
    private val job: Pointer? by lazy {
        val k = k32 ?: return@lazy null
        val j = k.CreateJobObjectW(null, null) ?: return@lazy null
        // JOBOBJECT_EXTENDED_LIMIT_INFORMATION (x64, 144 byte); LimitFlags ở byte 16
        val info = Memory(144).apply { clear(); setInt(16, 0x2000) } // JOB_OBJECT_LIMIT_KILL_ON_JOB_CLOSE
        if (!k.SetInformationJobObject(j, 9, info, 144)) { k.CloseHandle(j); return@lazy null } // JobObjectExtendedLimitInformation
        j
    }

    /** Cho tiến trình [p] (SubAI) vào job. Không được (không phải Windows…) thì thôi, vẫn chạy như cũ. */
    fun adopt(p: Process) {
        runCatching {
            val k = k32 ?: return
            // PROCESS_TERMINATE | PROCESS_SET_QUOTA | PROCESS_SET_INFORMATION
            val h = k.OpenProcess(0x0001 or 0x0100 or 0x0200, false, p.pid().toInt()) ?: return
            // dưới mức thường một bậc: máy bận thì phim được chạy trước, SubAI nghe và dịch bằng phần còn lại.
            // Tiến trình con (ffmpeg, llama-server) tự theo mức này.
            k.SetPriorityClass(h, 0x4000) // BELOW_NORMAL_PRIORITY_CLASS
            job?.let { k.AssignProcessToJobObject(it, h) }
            k.CloseHandle(h)
        }
    }

    /** Tắt ngay chính PlayerM, không chạy phần dọn của các DLL (phần đó cũng có thể kẹt). Trước đó phải lưu xong mọi thứ. */
    fun killSelf() {
        runCatching { k32?.TerminateProcess(Pointer.createConstant(-1L), 0) } // -1 = tiến trình này
        Runtime.getRuntime().halt(0)
    }

    private fun pidFile(): File = File(AppDirs.base, "subai.pid")

    /** Ghi pid của SubAI đang chạy (để lần mở sau dọn nếu nó còn sót). */
    fun remember(p: Process) {
        runCatching { pidFile().writeText(p.pid().toString()) }
    }

    fun forget() {
        runCatching { pidFile().delete() }
    }

    /** Tắt SubAI và llama-server cũ còn sót (gọi trước khi mở SubAI lần đầu). */
    fun cleanLeftovers() {
        runCatching {
            val pid = pidFile().takeIf { it.isFile }?.readText()?.trim()?.toLongOrNull()
            if (pid != null && pid != ProcessHandle.current().pid()) {
                ProcessHandle.of(pid).ifPresent { h ->
                    val exe = h.info().command().orElse("").lowercase()
                    // pid có thể đã được Windows cấp lại cho chương trình khác: chỉ tắt nếu là java của PlayerM
                    if (exe.endsWith("java.exe") || exe.endsWith("javaw.exe") || exe.endsWith("/java")) kill(h)
                }
            }
            forget()
        }
        runCatching {
            val roots = listOf(AppDirs.models(), AppDirs.defaultModels).map { it.canonicalPath.lowercase() + File.separator }
            ProcessHandle.allProcesses().forEach { h ->
                val exe = h.info().command().orElse("")
                val name = File(exe).name.lowercase()
                if ((name == "llama-server.exe" || name == "llama-server") &&
                    roots.any { File(exe).canonicalPath.lowercase().startsWith(it) }
                ) kill(h)
            }
        }
    }

    private fun kill(h: ProcessHandle) {
        h.descendants().forEach { runCatching { it.destroyForcibly() } }
        h.destroyForcibly()
    }
}
