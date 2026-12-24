package app.playerm.subai;

import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/** Mã ngôn ngữ (theo readerPM AutoSub). */
public final class Langs {
    private Langs() { }

    /** Tiếng SenseVoice giữ được khi đã khoá ngôn ngữ phim. */
    public static final Set<String> SV = new HashSet<>(Arrays.asList("zh", "en", "ja", "ko", "yue"));
    /** Tiếng Parakeet nghe được (danh sách của NVIDIA). */
    public static final Set<String> PK = new HashSet<>(Arrays.asList(
            "bg", "hr", "cs", "da", "nl", "en", "et", "fi", "fr", "de", "el", "hu", "it", "lv", "lt", "mt", "pl",
            "pt", "ro", "sk", "sl", "es", "sv", "ru", "uk"));

    /**
     * Mã hai chữ (en, fr, vi…) từ nhãn track: mã ("fre", "fra", "fr-FR") hoặc tên ("French", "Tiếng Pháp",
     * "Track 2 - [English]"). "" khi không phải tiếng mô hình nào biết.
     */
    public static String iso2(String tag) {
        if (tag == null) return "";
        String t = tag.trim().toLowerCase(Locale.ROOT).replace('_', '-');
        if (t.isEmpty() || t.equals("und")) return "";
        Set<String> all = new LinkedHashSet<>(PK);
        all.addAll(SV);
        all.add("vi");
        all.addAll(NANO);
        if (t.matches("[a-z]{2,3}(-.*)?")) {
            String b = t.contains("-") ? t.substring(0, t.indexOf('-')) : t;
            switch (b) {
                case "fre": b = "fra"; break;
                case "ger": b = "deu"; break;
                case "dut": b = "nld"; break;
                case "gre": b = "ell"; break;
                case "cze": b = "ces"; break;
                case "rum": b = "ron"; break;
                case "slo": b = "slk"; break;
                case "chi": b = "zho"; break;
                default: break;
            }
            if (b.length() == 2) return all.contains(b) ? b : "";
            for (String c : all) {
                try {
                    if (Locale.forLanguageTag(c).getISO3Language().equals(b)) return c;
                } catch (Exception ignored) { }
            }
            if (b.equals("cmn")) return "zh";
            return "";
        }
        for (String c : all) {
            Locale l = Locale.forLanguageTag(c);
            String en = l.getDisplayLanguage(Locale.ENGLISH).toLowerCase(Locale.ROOT);
            String vi = l.getDisplayLanguage(Locale.forLanguageTag("vi")).toLowerCase(Locale.ROOT);
            if (!en.isEmpty() && Pattern.compile("\\b" + Pattern.quote(en) + "\\b").matcher(t).find()) return c;
            if (!vi.isEmpty() && !vi.equals(c) && t.contains(vi)) return c;
        }
        return "";
    }

    /** Tiếng Cohere Transcribe 2.0 Nano nghe được. */
    public static final Set<String> NANO = new HashSet<>(Arrays.asList(
            "vi", "en", "ja", "ko", "zh", "fr", "de", "es", "it", "pt", "nl", "pl", "el", "ar"));

    /** Đoán tiếng theo chữ viết: ja, ko, zh, vi; "" khi không chắc (chữ Latin khác). */
    public static String script(String t) {
        if (t == null) return "";
        int kana = 0, han = 0, hangul = 0, viet = 0;
        for (int i = 0; i < t.length(); i++) {
            char c = t.charAt(i);
            if (c >= 0x3040 && c <= 0x30FF && c != 0x30FB && c != 0x30FC) kana++;
            else if (c >= 0x3400 && c <= 0x9FFF) han++;
            else if (c >= 0xAC00 && c <= 0xD7A3) hangul++;
            else if (c >= 0x1EA0 && c <= 0x1EF9 || "ăđơưĂĐƠƯ".indexOf(c) >= 0) viet++;
        }
        if (hangul > 0 && hangul >= kana + han) return "ko";
        if (kana > 0) return "ja";
        if (han > 0) return "zh";
        return viet > 0 ? "vi" : "";
    }

    /** Tiếng của một lô câu: theo mô hình nghe ([spoken], phần đông), không có thì theo chữ viết. */
    public static String of(java.util.List<String> lines, java.util.List<String> spoken) {
        java.util.Map<String, Integer> votes = new java.util.HashMap<>();
        if (spoken != null) for (String s : spoken) if (s != null && !s.isEmpty() && !"auto".equals(s)) votes.merge(s, 1, Integer::sum);
        String best = "";
        int n = 0;
        for (java.util.Map.Entry<String, Integer> e : votes.entrySet()) if (e.getValue() > n) { n = e.getValue(); best = e.getKey(); }
        return !best.isEmpty() ? best : script(String.join(" ", lines));
    }

    /** Tên tiếng Việt của một mã ("en" → "tiếng Anh"). */
    public static String name(String l) {
        if (l == null) l = "";
        switch (l) {
            case "zh": return "tiếng Trung";
            case "en": return "tiếng Anh";
            case "ja": return "tiếng Nhật";
            case "ko": return "tiếng Hàn";
            case "yue": return "tiếng Quảng Đông";
            case "vi": return "tiếng Việt";
            case "": case "auto": return "tự nhận";
            default:
                String n = Locale.forLanguageTag(l).getDisplayLanguage(Locale.forLanguageTag("vi"));
                return n == null || n.isEmpty() || n.equals(l) ? l : n.startsWith("Tiếng ") ? "t" + n.substring(1) : n;
        }
    }
}
