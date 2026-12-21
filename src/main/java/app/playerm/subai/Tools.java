package app.playerm.subai;

import java.io.File;

/** Nơi để các chương trình đi kèm: &lt;home&gt;/ffmpeg, &lt;home&gt;/sherpa, &lt;home&gt;/sherpa-dml; llama-server và yt-dlp tải về &lt;models&gt;. */
public final class Tools {
    private Tools() { }

    static File home = new File(".");
    static final boolean WIN = System.getProperty("os.name", "").toLowerCase().contains("win");

    static String exe(String name) { return WIN ? name + ".exe" : name; }

    /** ffmpeg đi kèm, không có thì dùng ffmpeg trong PATH (khi chạy thử). */
    public static String ffmpeg() {
        File f = new File(new File(home, "ffmpeg"), exe("ffmpeg"));
        return f.isFile() ? f.getAbsolutePath() : "ffmpeg";
    }

    /** Thư mục mô hình (&lt;dữ liệu&gt;/models): SubAI đặt khi mở. */
    static File modelsRoot;

    /**
     * llama-server cho Hy-MT3; null nếu chưa có. Từ build-22: gói "llama-vulkan" tải kèm Hy-MT3 (&lt;models&gt;/llama-vulkan),
     * dùng cho cả card ([gpu]) lẫn CPU (chạy với --device none; bản Vulkan có sẵn phần chạy CPU). Bản cũ còn thư mục
     * llama-vulkan / llama-cpu đi kèm thì vẫn dùng.
     */
    public static File llamaServer(boolean gpu) {
        File f = new File(new File(home, gpu ? "llama-vulkan" : "llama-cpu"), exe("llama-server"));
        if (f.isFile()) return f;
        if (modelsRoot != null) {
            File p = new File(new File(modelsRoot, "llama-vulkan"), exe("llama-server"));
            if (p.isFile() && new File(new File(modelsRoot, "llama-vulkan"), "llama-b12939-bin-win-vulkan-x64.zip.unzipped").isFile()) return p;
        }
        String env = System.getenv("PLAYERM_LLAMA_SERVER");
        if (env != null && new File(env).isFile()) return new File(env);
        return null;
    }

    /** Nghe bằng card (DirectML): PlayerM bật bằng --asr-gpu khi card chọn khác "Chỉ CPU" và có bản sherpa-dml. */
    static boolean asrGpu = false;

    /** Bản sherpa-onnx có DirectML (nghe bằng card) đi kèm không. */
    public static boolean hasSherpaDml() { return new File(new File(home, "sherpa-dml"), exe("sherpa-onnx-jni").replace(".exe", ".dll")).isFile(); }

    /** Thư mục DLL sherpa-onnx dùng cho tiến trình này (một onnxruntime cho cả tiến trình nên chọn lúc mở). */
    public static File sherpaDir() { return new File(home, asrGpu && hasSherpaDml() ? "sherpa-dml" : "sherpa"); }

    /** Provider cho mô hình nghe/lọc nhạc nền: "directml" khi nghe bằng card, không thì "cpu". */
    public static String asrProvider() { return asrGpu && hasSherpaDml() ? "directml" : "cpu"; }
}
