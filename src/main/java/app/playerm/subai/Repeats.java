package app.playerm.subai;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Dọn chữ lặp mô hình nghe hay bịa ra (nhạc, tiếng thở, la hét): "ああああああ" → "ああ", "はい、はい、はい、はい、はい。" → "はい、はい。",
 * "no no no no no" → "no no". Lặp từ 4 lần mới đụng tới, để lại 2; số thì không bao giờ (HANDOFF mục 54).
 */
final class Repeats {
    private Repeats() { }

    private static final int TIMES = 4, KEEP = 2, LONGEST = 16;
    private static final String HAN_NUMBERS = "〇零一二三四五六七八九十百千万億";

    static String tidy(String text) {
        if (text == null || text.length() < TIMES) return text;
        // chữ Latin kéo dài trong một từ ("aaaaaah") và dấu lặp ("〜〜〜〜〜")
        String t = text.replaceAll("(\\p{IsLatin})\\1{4,}", "$1$1$1").replaceAll("([〜～~ー!！?？…・])\\1{3,}", "$1$1");
        // mẩu chữ: một chữ Nhật, Trung, Hàn, hoặc cả một từ của tiếng khác. start/end là chỗ trong t
        List<String> w = new ArrayList<>();
        List<int[]> at = new ArrayList<>();
        for (int i = 0; i < t.length(); ) {
            int c = t.codePointAt(i), n = Character.charCount(c);
            if (!Character.isLetterOrDigit(c)) { i += n; continue; }
            int j = i + n;
            if (cjk(c)) {
                // dấu đục, dấu tròn rời đi cùng chữ đứng trước
                while (j < t.length() && t.charAt(j) >= '\u3099' && t.charAt(j) <= '\u309C') j++;
            } else {
                while (j < t.length()) {
                    int d = t.codePointAt(j);
                    boolean in = Character.isLetterOrDigit(d) && !cjk(d) || Character.getType(d) == Character.NON_SPACING_MARK || d == '\'' || d == '’';
                    if (!in) break;
                    j += Character.charCount(d);
                }
            }
            String s = t.substring(i, j).toLowerCase(Locale.ROOT);
            boolean number = s.codePoints().anyMatch(d -> Character.isDigit(d) || HAN_NUMBERS.indexOf(d) >= 0);
            w.add(number ? "#" + w.size() : s);
            at.add(new int[]{i, j});
            i = j;
        }
        // có dấu câu sau mẩu này không: "気持ちいい、いい、いい" là lời thật, không phải một chữ い lặp sáu lần
        boolean[] gap = new boolean[w.size()];
        for (int i = 0; i + 1 < w.size(); i++)
            gap[i] = cjk(w.get(i).codePointAt(0)) && !t.substring(at.get(i)[1], at.get(i + 1)[0]).isBlank();
        StringBuilder out = new StringBuilder();
        int from = 0;
        for (int i = 0; i < w.size(); ) {
            int[] r = run(w, gap, i);
            if (r == null) { i++; continue; }
            int keepTo = at.get(i + KEEP * r[0] - 1)[1], end = at.get(i + r[1] * r[0] - 1)[1];
            out.append(t, from, keepTo);
            from = end;
            i += r[1] * r[0];
        }
        return out.append(t.substring(from)).toString();
    }

    /** Cụm ngắn nhất bắt đầu ở [i] lặp liền nhau từ TIMES lần: {số mẩu, số lần}. */
    private static int[] run(List<String> w, boolean[] gap, int i) {
        for (int p = 1; p <= LONGEST && i + p * TIMES <= w.size(); p++) {
            int k = i + p;
            while (k < w.size() && w.get(k).equals(w.get(k - p)) && (k == i + p || gap[k - 1] == gap[k - 1 - p])) k++;
            int n = (k - i) / p;
            if (n >= TIMES) return new int[]{p, n};
        }
        return null;
    }

    private static boolean cjk(int c) {
        if (c == 'ー') return true;
        Character.UnicodeScript u = Character.UnicodeScript.of(c);
        return u == Character.UnicodeScript.HAN || u == Character.UnicodeScript.HIRAGANA || u == Character.UnicodeScript.KATAKANA || u == Character.UnicodeScript.HANGUL;
    }
}
