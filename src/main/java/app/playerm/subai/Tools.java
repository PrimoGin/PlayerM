package app.playerm.subai;

import java.io.File;

/** Nơi để các chương trình đi kèm: &lt;home&gt;/ffmpeg, &lt;home&gt;/sherpa, &lt;home&gt;/llama-cpu, &lt;home&gt;/llama-vulkan. */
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

    /** llama-server: bản card đồ hoạ (Vulkan) hoặc bản CPU; null nếu không có. */
    public static File llamaServer(boolean gpu) {
        File f = new File(new File(home, gpu ? "llama-vulkan" : "llama-cpu"), exe("llama-server"));
        if (f.isFile()) return f;
        String env = System.getenv("PLAYERM_LLAMA_SERVER");
        if (env != null && new File(env).isFile()) return new File(env);
        return null;
    }

    public static File sherpaDir() { return new File(home, "sherpa"); }
}
