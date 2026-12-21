package app.playerm.subai;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

/**
 * Nhớ mô hình nào từng làm văng SubAI khi chạy trên card (DirectML) để lần sau nghe bằng CPU (HANDOFF mục 25).
 * Lỗi văng nằm trong thư viện C++ (onnxruntime) nên Java không bắt được: trước khi mở một mô hình trên card, SubAI ghi
 * file đánh dấu &lt;dữ liệu&gt;/card-open-&lt;gói&gt;.txt, nghe xong câu đầu thì xoá. SubAI mở lại mà còn file đó
 * nghĩa là lần trước đã văng giữa chừng: ghi gói vào card-bad.json. Mỗi mục gắn với card đã chọn và bản sherpa-dml,
 * nên đổi card hay có bản sherpa-dml mới thì thử lại card. Đo tốc độ nghe chạy được trên card thì cũng xoá mục.
 */
final class CardGuard {
    private CardGuard() { }

    private static File data;

    /** Card đã chọn + bản sherpa-dml: một mục "văng" chỉ đúng với đúng cặp này. */
    static String key() { return key(System.getenv("PLAYERM_DML_ADAPTER")); }

    /** Như {@link #key()} nhưng với card nêu rõ (đo tốc độ chọn card riêng, SubAI có thể đang nghe bằng CPU). */
    static String key(String card) {
        String ver = "";
        try {
            File v = new File(new File(Tools.home, "sherpa-dml"), "VERSION.txt");
            if (v.isFile()) ver = Files.readString(v.toPath(), StandardCharsets.UTF_8).trim();
        } catch (Exception ignored) { }
        return (card == null || card.isEmpty() ? "auto" : card) + " | " + ver;
    }

    private static File badFile() { return new File(data, "card-bad.json"); }

    private static File marker(String pack) { return new File(data, "card-open-" + pack.replaceAll("[^A-Za-z0-9._-]", "_") + ".txt"); }

    /** Lúc SubAI mở: file đánh dấu còn sót = lần trước văng khi mở/nghe trên card. */
    static synchronized void startup(File dataDir) {
        data = dataDir;
        File[] fs = dataDir.listFiles((d, n) -> n.startsWith("card-open-") && n.endsWith(".txt"));
        if (fs == null) return;
        for (File f : fs) {
            try {
                String[] t = Files.readString(f.toPath(), StandardCharsets.UTF_8).split("\n", 2);
                String pack = t[0].trim();
                String k = t.length > 1 ? t[1].trim() : "";
                if (!pack.isEmpty()) {
                    add(pack, k);
                    Log.w(pack + " làm văng SubAI khi chạy trên card lần trước (" + k + "): từ giờ nghe bằng CPU");
                }
            } catch (Exception ignored) { }
            f.delete();
        }
    }

    private static List<Object> list() {
        try {
            if (badFile().isFile()) return new ArrayList<>(Json.list(Json.obj(Files.readString(badFile().toPath(), StandardCharsets.UTF_8)), "bad"));
        } catch (Exception ignored) { }
        return new ArrayList<>();
    }

    private static void save(List<Object> l) {
        try { Files.writeString(badFile().toPath(), Json.write(Json.of("bad", l)), StandardCharsets.UTF_8); } catch (Exception ignored) { }
    }

    private static synchronized void add(String pack, String k) {
        if (data == null) return;
        List<Object> l = list();
        String e = pack + " || " + k;
        if (!l.contains(e)) { l.add(e); save(l); }
    }

    /** Gói [pack] từng làm văng với card và bản sherpa-dml hiện tại. */
    static synchronized boolean isBad(String pack) {
        return data != null && list().contains(pack + " || " + key());
    }

    /** Đo tốc độ: card [card] làm văng tiến trình đo. */
    static void markBad(String pack, String card) { add(pack, key(card)); }

    /** Đo tốc độ: card chạy được, bỏ mục "văng" (nếu có). */
    static synchronized void clear(String pack, String card) {
        if (data == null) return;
        List<Object> l = list();
        if (l.remove(pack + " || " + key(card))) save(l);
    }

    /** Sắp mở [pack] trên card (phiên phụ đề thật): ghi file đánh dấu. */
    static synchronized void opening(String pack) {
        if (data == null) return;
        try { Files.writeString(marker(pack).toPath(), pack + "\n" + key(), StandardCharsets.UTF_8); } catch (Exception ignored) { }
    }

    /** Mở và nghe câu đầu trên card xong (hoặc đã về CPU): xoá file đánh dấu. */
    static synchronized void done(String pack) {
        if (data == null) return;
        marker(pack).delete();
    }
}
