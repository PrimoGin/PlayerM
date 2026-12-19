package app.playerm.subai;

import java.io.File;
import java.io.FileWriter;
import java.io.PrintWriter;
import java.text.SimpleDateFormat;
import java.util.Date;

/** Nhật ký của SubAI: &lt;dữ liệu&gt;/subai.log (giữ tối đa ~2 MB), cũng in ra stderr. */
public final class Log {
    private Log() { }

    private static File file;

    static synchronized void init(File dataDir) {
        file = new File(dataDir, "subai.log");
        if (file.length() > 2_000_000) file.delete();
    }

    public static void i(String m) { write("I", m); }

    public static void w(String m) { write("W", m); }

    private static synchronized void write(String level, String m) {
        String line = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date()) + " " + level + " " + m;
        System.err.println(line);
        if (file == null) return;
        try (PrintWriter p = new PrintWriter(new FileWriter(file, java.nio.charset.StandardCharsets.UTF_8, true))) {
            p.println(line);
        } catch (Exception ignored) { }
    }
}
