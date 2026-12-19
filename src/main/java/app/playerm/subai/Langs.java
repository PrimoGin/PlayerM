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
