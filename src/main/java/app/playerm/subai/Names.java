package app.playerm.subai;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Bảng tên riêng khi dịch (HANDOFF mục 40): tên trong tiếng gốc → cách viết trong bản dịch. Chỉ gửi những tên có mặt
 * trong lô đang dịch, nên bảng dài cũng không làm chậm. Thử với Hy-MT3 thật: không có bảng thì một tên dịch mỗi lúc một
 * kiểu, có bảng thì đúng hết.
 */
final class Names {
    static final Names NONE = new Names(new LinkedHashMap<>());

    /** Nhiều nhất bấy nhiêu tên cho một lô (Hy-MT3 chỉ có 3072 token cho cả lời nhắc và bản dịch). */
    private static final int MAX = 12;

    private final Map<String, String> map;

    private Names(Map<String, String> m) { map = m; }

    static Names of(Map<String, Object> m) {
        if (m == null || m.isEmpty()) return NONE;
        Map<String, String> r = new LinkedHashMap<>();
        for (Map.Entry<String, Object> e : m.entrySet()) {
            String a = one(e.getKey()), b = one(String.valueOf(e.getValue()));
            if (!a.isEmpty() && !b.isEmpty()) r.put(a, b);
        }
        return r.isEmpty() ? NONE : new Names(r);
    }

    /** Một dòng, không có dấu ngăn câu của Hy-MT3. */
    private static String one(String s) { return s == null ? "" : s.replace("|||", " ").replaceAll("\\s+", " ").trim(); }

    boolean isEmpty() { return map.isEmpty(); }

    Map<String, Object> json() { return new LinkedHashMap<>(map); }

    /** Các tên có trong [lines], tên dài trước (để "Lâm Uyển Nhi" đứng trước "Uyển Nhi"). */
    Map<String, String> in(Collection<String> lines) {
        List<String> hit = new ArrayList<>();
        for (String name : map.keySet()) for (String l : lines) if (has(l, name)) { hit.add(name); break; }
        hit.sort((a, b) -> b.length() - a.length());
        Map<String, String> r = new LinkedHashMap<>();
        for (String n : hit) { if (r.size() >= MAX) break; r.put(n, map.get(n)); }
        return r;
    }

    /** Các tên mới thêm, bỏ đi hay đổi cách viết so với [old]: câu có tên này phải dịch lại. */
    Names changedFrom(Names old) {
        Map<String, String> r = new LinkedHashMap<>();
        for (Map.Entry<String, String> e : map.entrySet()) if (!e.getValue().equals(old.map.get(e.getKey()))) r.put(e.getKey(), e.getValue());
        for (Map.Entry<String, String> e : old.map.entrySet()) if (!map.containsKey(e.getKey())) r.put(e.getKey(), e.getValue());
        return r.isEmpty() ? NONE : new Names(r);
    }

    /** [text] có tên [name] không (không phân biệt hoa thường). Chữ có dấu cách giữa các từ thì phải đúng cả từ. */
    static boolean has(String text, String name) {
        String t = text.toLowerCase(Locale.ROOT), n = name.toLowerCase(Locale.ROOT);
        if (n.isEmpty()) return false;
        for (int at = t.indexOf(n); at >= 0; at = t.indexOf(n, at + 1)) {
            int end = at + n.length();
            boolean left = at == 0 || !spaced(n.charAt(0)) || !Character.isLetterOrDigit(t.charAt(at - 1));
            boolean right = end == t.length() || !spaced(n.charAt(n.length() - 1)) || !Character.isLetterOrDigit(t.charAt(end));
            if (left && right) return true;
        }
        return false;
    }

    /** Chữ của tiếng viết cách từng từ. Trung, Nhật viết liền; Hàn gắn trợ từ ngay sau tên; Thái cũng viết liền. */
    private static boolean spaced(char c) {
        Character.UnicodeScript u = Character.UnicodeScript.of(c);
        return Character.isLetterOrDigit(c) && u != Character.UnicodeScript.HAN && u != Character.UnicodeScript.HIRAGANA
                && u != Character.UnicodeScript.KATAKANA && u != Character.UnicodeScript.HANGUL && u != Character.UnicodeScript.THAI
                && c != 'ー';
    }

    /** Đoạn đứng đầu lời nhắc Hy-MT3 (kiểu "can thiệp thuật ngữ" của Tencent); rỗng nếu [lines] không có tên nào. */
    String hyMt(Collection<String> lines, boolean zh) {
        Map<String, String> m = in(lines);
        if (m.isEmpty()) return "";
        StringBuilder b = new StringBuilder(zh ? "参考下面的翻译：" : "Refer to the following translations:");
        for (Map.Entry<String, String> e : m.entrySet())
            b.append('\n').append(e.getKey()).append(zh ? " 翻译成 " : " is translated as ").append(e.getValue());
        return b.append("\n\n").toString();
    }

    /** Danh sách cho mô hình nhận JSON (Gemini, Groq, máy chủ AI). */
    List<Object> list(Collection<String> lines) {
        List<Object> r = new ArrayList<>();
        for (Map.Entry<String, String> e : in(lines).entrySet()) r.add(Json.of("name", e.getKey(), "write", e.getValue()));
        return r;
    }

    /** Câu dặn đi kèm [list]. */
    static final String RULE = " When the input has \"names\", each entry gives a name and the exact way to write it: always write it that way, whatever is said above about names.";
}
