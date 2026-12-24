package app.playerm.subai;

/** Nhận ra chữ SenseVoice bịa từ nhạc nền, tiếng động (luật của bản iPhone, tìm ra ngày 23/12/2026). */
final class HeardText {

    private HeardText() { }

    /** Chữ bịa: chỉ có "The." hay "I"; hoặc phim đã giữ tiếng Nhật, Trung, Hàn ({@code held}) mà ra một hai từ chữ khác. */
    static boolean noise(String text, String held) {
        String letters = letters(text);
        String low = letters.toLowerCase(java.util.Locale.ROOT);
        if (low.equals("the") || low.equals("i")) return true;
        boolean ja = "ja".equals(held);
        if (!ja && !"zh".equals(held) && !"ko".equals(held) && !"yue".equals(held)) return false;
        if (ja && letters.codePointCount(0, letters.length()) <= 1) return true;
        return letters.codePoints().noneMatch(c -> asian(c) || Character.isDigit(c)) && words(text) <= 2;
    }

    /** Câu đủ rõ để tính là phim nói {@code lang}: câu ngắn hay bị đoán nhầm tiếng. */
    static boolean sure(String text, String lang) {
        if (text == null || lang == null) return false;
        switch (lang) {
            case "en": return words(text) >= 3;
            case "ja": return text.trim().length() >= 3 && text.codePoints().anyMatch(c -> c >= 0x3041 && c <= 0x30FA);
            default: return letters(text).length() >= 2;
        }
    }

    private static int words(String t) {
        String s = t == null ? "" : t.trim();
        return s.isEmpty() ? 0 : s.split("\\s+").length;
    }

    private static String letters(String t) {
        StringBuilder b = new StringBuilder();
        if (t != null) t.codePoints().filter(Character::isLetterOrDigit).forEach(b::appendCodePoint);
        return b.toString();
    }

    private static boolean asian(int c) {
        return c >= 0x3000 && c <= 0x30FF || c >= 0x3400 && c <= 0x4DBF || c >= 0x4E00 && c <= 0x9FFF
                || c >= 0xAC00 && c <= 0xD7A3 || c >= 0x1100 && c <= 0x11FF || c >= 0x3130 && c <= 0x318F
                || c >= 0xF900 && c <= 0xFAFF || c >= 0xFF01 && c <= 0xFF9F;
    }
}
