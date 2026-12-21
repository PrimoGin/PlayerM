package app.playerm.data

import app.playerm.core.PikPakApi
import app.playerm.core.Secret
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

private const val OFF = "turn-off.txt"

/**
 * Thư mục dữ liệu: %LOCALAPPDATA%\PlayerM, hoặc **portable**: thư mục `data` cạnh PlayerM.exe (có `data` và không có
 * `data\turn-off.txt`). Bật/tắt portable trong Cài đặt (HANDOFF mục 29): chỉ ghi dấu, lần mở sau mới chép dữ liệu
 * (lúc đó chưa có gì đang mở file).
 */
object AppDirs {
    /** Thư mục bản portable (chứa PlayerM.exe, app\, runtime\); null khi chạy thử từ Gradle. */
    val appRoot: File? = System.getProperty("compose.application.resources.dir")?.let { File(it).absoluteFile.parentFile?.parentFile }

    /** Thư mục `data` cạnh PlayerM.exe. */
    val portableDir: File? = appRoot?.let { File(it, "data") }

    /** %LOCALAPPDATA%\PlayerM. */
    val localDir: File = File(System.getenv("LOCALAPPDATA")?.takeIf { it.isNotBlank() } ?: System.getProperty("user.home"), "PlayerM")

    val portable: Boolean = portableDir != null && portableDir.isDirectory && !File(portableDir, OFF).exists()

    val base: File = (if (portable) portableDir!! else localDir).apply { mkdirs() }

    init {
        // phần lõi Java (nas.json) đọc thư mục dữ liệu qua thuộc tính này
        System.setProperty("playerm.data", base.absolutePath)
        // tắt portable thì thư mục data để nguyên (có turn-off.txt): mô hình có thể vẫn nằm trong data\models
        DataMove.importIfAsked(base)
    }

    /** Thư mục mô hình mặc định: <dữ liệu>/models. */
    val defaultModels: File get() = File(base, "models")

    /** Thư mục mô hình đang dùng: Sơn chọn trong hộp Mô hình (Cài đặt "modelsDir"), không thì mặc định. */
    fun models(): File = Settings.string("modelsDir").takeIf { it.isNotBlank() }?.let { File(it) } ?: defaultModels
}

/** Cài đặt chung, lưu ở settings.json. Giá trị bí mật mã hoá bằng DPAPI. */
object Settings {
    private val file = File(AppDirs.base, "settings.json")
    private val o: JSONObject = try {
        if (file.exists()) JSONObject(file.readText(Charsets.UTF_8)) else JSONObject()
    } catch (e: Exception) {
        JSONObject()
    }

    @Synchronized
    private fun save() {
        try { file.writeText(o.toString(2), Charsets.UTF_8) } catch (_: Exception) { }
    }

    @Synchronized
    fun folders(): List<String> {
        val a = o.optJSONArray("folders") ?: return defaultFolders()
        return (0 until a.length()).map { a.getString(it) }
    }

    @Synchronized
    fun setFolders(list: List<String>) {
        o.put("folders", JSONArray(list))
        save()
    }

    private fun defaultFolders(): List<String> =
        listOf(File(System.getProperty("user.home"), "Videos"))
            .filter { it.isDirectory }
            .map { it.absolutePath }

    var volume: Int
        @Synchronized get() = o.optInt("volume", 100)
        @Synchronized set(v) { o.put("volume", v); save() }

    @Synchronized
    fun string(key: String): String = o.optString(key, "")

    @Synchronized
    fun putString(key: String, value: String) { o.put(key, value); save() }

    fun secret(key: String): String = Secret.dec(string(key))

    fun putSecret(key: String, value: String) = putString(key, if (value.isEmpty()) "" else Secret.enc(value))

    /** Vị trí xem dở (ms) theo khoá của video. */
    @Synchronized
    fun resume(key: String?): Long = if (key == null) 0L else o.optJSONObject("resume")?.optLong(key, 0L) ?: 0L

    @Synchronized
    fun setResume(key: String, ms: Long) {
        val r = o.optJSONObject("resume") ?: JSONObject().also { o.put("resume", it) }
        r.put(key, ms)
        if (r.length() > 300) r.keys().asSequence().firstOrNull()?.let { r.remove(it) }
        save()
    }

    @Synchronized
    fun removeResume(key: String?) {
        if (key == null) return
        if (o.optJSONObject("resume")?.remove(key) != null) save()
    }
}

/** Kho của PikPakApi (token, tên đăng nhập…): cả file mã hoá bằng DPAPI. */
object PikPakStore : PikPakApi.Store {
    private val file = File(AppDirs.base, "pikpak.dat")
    private val o: JSONObject = try {
        if (!file.exists()) JSONObject()
        else Secret.dec(file.readText(Charsets.UTF_8)).let { if (it.isEmpty()) JSONObject() else JSONObject(it) }
    } catch (e: Exception) {
        JSONObject()
    }

    @Synchronized
    override fun get(key: String): String? = if (o.has(key)) o.optString(key) else null

    @Synchronized
    override fun put(key: String, value: String) {
        o.put(key, value)
        val enc = Secret.enc(o.toString())
        if (enc.isNotEmpty()) try { file.writeText(enc, Charsets.UTF_8) } catch (_: Exception) { }
    }
}

object Services {
    val pikpak: PikPakApi by lazy { PikPakApi(PikPakStore) }
}
