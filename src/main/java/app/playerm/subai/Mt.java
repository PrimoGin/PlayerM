package app.playerm.subai;

import java.io.IOException;
import java.util.List;
import java.util.function.BooleanSupplier;

/** Bộ dịch phụ đề: Gemini, Hy-MT3 (llama-server đi kèm) hoặc máy chủ AI trên máy (chuẩn OpenAI). */
public interface Mt {

    /** Một câu đã hiện cùng bản dịch, gửi kèm làm ngữ cảnh. */
    final class Item {
        public final String text;
        public final String done;
        public Item(String text, String done) { this.text = text; this.done = done; }
    }

    /** Không dịch được nữa (thiếu mô hình, không chạy được bộ dịch): phụ đề hiện tiếng gốc. */
    class Fatal extends IOException {
        public Fatal(String m) { super(m); }
    }

    /** Bị từ chối: daily = hết lượt hôm nay, badKey = khoá sai, retryMs = nên chờ bao lâu. */
    class Refused extends IOException {
        public final boolean daily, badKey;
        public final long retryMs;
        /** Mã HTTP (0 = không có) và máy chủ đang quá tải (5xx). */
        public int code;
        public boolean busy;
        public Refused(String m, boolean daily, boolean badKey, long retryMs) {
            super(m);
            this.daily = daily;
            this.badKey = badKey;
            this.retryMs = retryMs;
        }
    }

    /**
     * Dịch [lines] sang [target] ("vi" hoặc "en"). [spoken]: tiếng của từng câu theo mô hình nghe (có thể rỗng).
     * Trả một bản dịch cho mỗi câu ("" = để trống, null = bộ dịch bỏ sót câu này, nên hỏi lại). Chạy chặn trên luồng gọi.
     */
    String[] translate(List<Item> context, List<String> lines, List<String> spoken, String target, BooleanSupplier stop)
            throws IOException;

    /** Nhận từng câu ngay khi dịch xong (vị trí trong lô, bản dịch); có thể gọi lại cho cùng một câu khi có bản tốt hơn. */
    interface Each { void done(int index, String tr); }

    /** Như trên, báo từng câu ngay khi xong. Bộ dịch chỉ trả cả lô một lần thì bỏ qua [each]. */
    default String[] translate(List<Item> context, List<String> lines, List<String> spoken, String target,
                               BooleanSupplier stop, Each each) throws IOException {
        return translate(context, lines, spoken, target, stop);
    }

    /** Bảng tên riêng của phim (gọi trước khi dịch). */
    default void names(Names n) { }

    /** Chuẩn bị trước khi có câu đầu tiên (Hy-MT3: mở mô hình). */
    default void warm() throws IOException { }

    /** Số câu của lô đầu khi hình đang chờ (mới bật, vừa tua): lô nhỏ thì xong sớm. */
    default int urgentBatch() { return Math.min(batch(), 8); }

    /** Số câu mỗi lần gửi. */
    int batch();

    /** Tên để hiện ("Gemini", "Hy-MT3 trên máy"…). */
    String name();

    /** Dịch trước tối đa bao xa so với hình (ms); Long.MAX_VALUE = không giới hạn. */
    default long aheadLimitMs() { return Long.MAX_VALUE; }

    default void close() { }
}
