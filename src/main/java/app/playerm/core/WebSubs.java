package app.playerm.core;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Phụ đề có sẵn của trang web (YouTube…), yt-dlp đã kể trong câu trả lời -J. Lấy: phụ đề người đăng làm, phụ đề máy nghe
 * bằng tiếng gốc, và bản máy dịch sang tiếng Việt. YouTube còn hơn một trăm bản máy dịch khác, không kể ra.
 */
public final class WebSubs {
    private WebSubs() { }

    public static final class Sub {
        public final String lang, label, url, ext;
        public final boolean auto;

        Sub(String lang, String label, String url, String ext, boolean auto) {
            this.lang = lang; this.label = label; this.url = url; this.ext = ext; this.auto = auto;
        }
    }

    public static final class Chapter {
        public final long startMs, endMs;
        public final String title;

        Chapter(long s, long e, String t) { startMs = s; endMs = e; title = t; }
    }

    private static final HttpClient HTTP = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.ALWAYS).connectTimeout(Duration.ofSeconds(15)).build();

    /** Dạng đọc được, dễ dùng nhất trước. json3 của YouTube có giờ sạch; vtt của phụ đề máy nghe thì lặp câu. */
    private static final List<String> EXTS = List.of("json3", "srt", "vtt", "ass", "ssa");

    static List<Sub> subs(JSONObject j) {
        List<Sub> out = new ArrayList<>();
        boolean yt = j.optString("extractor_key").toLowerCase(Locale.ROOT).startsWith("youtube");
        JSONObject man = j.optJSONObject("subtitles"), auto = j.optJSONObject("automatic_captions");
        boolean vi = false;
        if (man != null) for (String l : new java.util.TreeSet<>(man.keySet())) {
            if (l.equals("live_chat")) continue;
            if (l.equals("vi") || l.startsWith("vi-")) vi = true;
            add(out, man.optJSONArray(l), l, "", false);
        }
        if (auto != null) {
            String orig = null;
            for (String l : auto.keySet()) if (l.endsWith("-orig")) orig = l;
            if (orig == null) {
                String l = j.optString("language", "");
                if (auto.has(l)) orig = l;
                else if (auto.length() == 1) orig = auto.keys().next();
            }
            if (orig != null) {
                String l = orig.replaceFirst("-orig$", "");
                add(out, auto.optJSONArray(orig), l, yt ? " (YouTube tự nghe)" : " (máy nghe)", true);
                if (l.equals("vi")) vi = true;
            }
            if (!vi && auto.has("vi")) add(out, auto.optJSONArray("vi"), "vi", yt ? " (YouTube tự dịch)" : " (máy dịch)", true);
        }
        return out;
    }

    private static void add(List<Sub> out, JSONArray a, String lang, String more, boolean auto) {
        if (a == null) return;
        for (String ext : EXTS) for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o == null || !ext.equals(o.optString("ext")) || o.optString("url").isEmpty()) continue;
            // danh sách m3u8 của phụ đề HLS: không phải một file, bỏ
            if (o.optString("protocol").contains("m3u8")) continue;
            out.add(new Sub(lang, name(lang, o.optString("name")) + more, o.optString("url"), ext, auto));
            return;
        }
    }

    private static String name(String lang, String fallback) {
        Locale v = Locale.forLanguageTag("vi"), l = Locale.forLanguageTag(lang.replace('_', '-'));
        String n = l.getDisplayLanguage(v), c = l.getDisplayCountry(v);
        if (n.isEmpty() || n.equalsIgnoreCase(l.getLanguage())) return fallback.isEmpty() ? lang : fallback;
        return n + (c.isEmpty() ? "" : " (" + c + ")");
    }

    static List<Chapter> chapters(JSONObject j) {
        List<Chapter> out = new ArrayList<>();
        JSONArray a = j.optJSONArray("chapters");
        if (a != null) for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o == null) continue;
            long s = Math.round(o.optDouble("start_time", 0) * 1000), e = Math.round(o.optDouble("end_time", 0) * 1000);
            if (e > s) out.add(new Chapter(s, e, o.optString("title", "")));
        }
        return out;
    }

    /** Tải phụ đề [s] về [dir] (đổi json3 thành .srt), trả file. Tên file không có tên phim. Chạy chặn. */
    public static File fetch(Sub s, String page, Map<String, String> headers, File dir) throws IOException {
        dir.mkdirs();
        String ext = s.ext.equals("json3") ? "srt" : s.ext;
        File f = new File(dir, Integer.toHexString((page + "|" + s.lang + "|" + s.auto).hashCode()) + "." + s.lang.replaceAll("[^A-Za-z0-9-]", "_") + "." + ext);
        if (f.isFile() && f.length() > 0 && System.currentTimeMillis() - f.lastModified() < 24 * 3_600_000L) return f;
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(s.url)).timeout(Duration.ofSeconds(40))
                .header("User-Agent", headers.getOrDefault("User-Agent", Hls.UA)).GET();
        if (headers.containsKey("Referer")) b.header("Referer", headers.get("Referer"));
        String body;
        try {
            HttpResponse<byte[]> r = HTTP.send(b.build(), HttpResponse.BodyHandlers.ofByteArray());
            if (r.statusCode() == 429) throw new IOException("trang web đang giới hạn, chờ vài phút rồi thử lại (lỗi 429)");
            if (r.statusCode() / 100 != 2) throw new IOException("trang web trả lỗi " + r.statusCode());
            body = new String(r.body(), StandardCharsets.UTF_8);
        } catch (InterruptedException e) {
            throw new IOException("Đã dừng");
        }
        if (s.ext.equals("json3")) body = json3(body);
        if (body.isBlank()) throw new IOException("phụ đề này rỗng");
        Files.writeString(f.toPath(), body, StandardCharsets.UTF_8);
        return f;
    }

    /** Phụ đề json3 của YouTube thành .srt. Phụ đề máy nghe chồng giờ nhau: câu trước hết khi câu sau bắt đầu. */
    static String json3(String body) throws IOException {
        List<long[]> at = new ArrayList<>();
        List<String> text = new ArrayList<>();
        try {
            JSONArray ev = new JSONObject(body).optJSONArray("events");
            if (ev != null) for (int i = 0; i < ev.length(); i++) {
                JSONObject e = ev.optJSONObject(i);
                JSONArray seg = e == null ? null : e.optJSONArray("segs");
                if (seg == null || e.optInt("aAppend") == 1) continue;
                StringBuilder t = new StringBuilder();
                for (int k = 0; k < seg.length(); k++) { JSONObject o = seg.optJSONObject(k); if (o != null) t.append(o.optString("utf8")); }
                String s = t.toString().replace("\u200b", "").replaceAll("[ \\t]+", " ").replaceAll("\\s*\\n\\s*", "\n").trim();
                if (s.isEmpty()) continue;
                long st = e.optLong("tStartMs"), en = st + Math.max(200, e.optLong("dDurationMs", 2000));
                if (!at.isEmpty() && at.get(at.size() - 1)[1] > st && st > at.get(at.size() - 1)[0]) at.get(at.size() - 1)[1] = st;
                at.add(new long[]{st, en});
                text.add(s);
            }
        } catch (org.json.JSONException e) {
            throw new IOException("không đọc được phụ đề của trang web");
        }
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < text.size(); i++)
            b.append(i + 1).append('\n').append(time(at.get(i)[0])).append(" --> ").append(time(at.get(i)[1])).append('\n').append(text.get(i)).append("\n\n");
        return b.toString();
    }

    private static String time(long ms) {
        return String.format(Locale.ROOT, "%02d:%02d:%02d,%03d", ms / 3_600_000, ms / 60_000 % 60, ms / 1000 % 60, ms % 1000);
    }
}
