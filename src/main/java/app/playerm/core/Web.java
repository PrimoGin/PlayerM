package app.playerm.core;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * Link web: link video trực tiếp (.mp4, .mkv, .m3u8…) dùng luôn; link trang (YouTube, trang phim) thì hỏi yt-dlp đi kèm
 * (cùng thư mục có deno.exe để yt-dlp giải đố JavaScript của YouTube) lấy link video, link tiếng riêng (nếu có) và
 * header cần gửi. Chạy chặn: gọi ở luồng nền.
 */
public final class Web {
    private Web() { }

    public static final class Resolved {
        public String video = "", audio = "", title = "";
        public final Map<String, String> headers = new LinkedHashMap<>();
        /** Luồng HLS (.m3u8): video / tiếng. */
        public boolean hls, audioHls;
        public long durationSec;
        /** yt-dlp đã lấy (link trang), hay link video trực tiếp. */
        public boolean viaYtdlp;
        /** Phụ đề và chương trang web có sẵn. */
        public List<WebSubs.Sub> subs = List.of();
        public List<WebSubs.Chapter> chapters = List.of();
        public long at = System.currentTimeMillis();
    }

    private static final HttpClient HTTP = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.ALWAYS).connectTimeout(Duration.ofSeconds(15)).build();

    private static final String[] MEDIA = {".mp4", ".mkv", ".webm", ".mov", ".m4v", ".avi", ".flv", ".ts", ".m3u8",
            ".mp3", ".m4a", ".aac", ".flac", ".ogg", ".opus", ".wav", ".mpd"};

    private static boolean mediaPath(String url) {
        String p = url.toLowerCase(Locale.ROOT).replaceAll("[?#].*$", "");
        for (String e : MEDIA) if (p.endsWith(e)) return true;
        return url.toLowerCase(Locale.ROOT).contains(".m3u8");
    }

    public static String nameOf(String url) {
        try {
            String p = URI.create(url).getPath();
            String n = p == null ? "" : p.substring(p.lastIndexOf('/') + 1);
            n = java.net.URLDecoder.decode(n, StandardCharsets.UTF_8);
            if (!n.isEmpty()) return n;
            return URI.create(url).getHost();
        } catch (Exception e) {
            return url;
        }
    }

    /** Link là trang web cần yt-dlp mà chưa có yt-dlp (PlayerM tải gói "ytdlp" rồi gọi lại). */
    public static final class NeedYtdlp extends IOException {
        public NeedYtdlp() { super("link này là trang web, không phải link video; chưa có yt-dlp"); }
    }

    /** Link [url] → link phát được. [ytdlp]: đường dẫn yt-dlp.exe (null nếu chưa có). */
    public static Resolved resolve(String url, Map<String, String> headers, File ytdlp) throws IOException {
        Resolved r = new Resolved();
        if (headers != null) r.headers.putAll(headers);
        String u = url.trim();
        if (mediaPath(u) || looksLikeMedia(u, r.headers)) {
            r.video = u;
            r.title = nameOf(u);
            r.hls = Hls.isHls(u, r.headers);
            return r;
        }
        if (ytdlp == null || !ytdlp.isFile()) throw new NeedYtdlp();
        return ytdlp(u, ytdlp, r);
    }

    /** Đọc thử vài KB: Content-Type video/audio/mpegurl, hay #EXTM3U. */
    private static boolean looksLikeMedia(String url, Map<String, String> headers) {
        if (!(url.startsWith("http://") || url.startsWith("https://"))) return true;
        try {
            HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(20))
                    .header("Range", "bytes=0-4095").header("User-Agent", headers.getOrDefault("User-Agent", Hls.UA)).GET();
            for (Map.Entry<String, String> h : headers.entrySet())
                if (!h.getKey().equalsIgnoreCase("user-agent")) try { b.header(h.getKey(), h.getValue()); } catch (Exception ignored) { }
            HttpResponse<InputStream> r = HTTP.send(b.build(), HttpResponse.BodyHandlers.ofInputStream());
            String ct = r.headers().firstValue("Content-Type").orElse("").toLowerCase(Locale.ROOT);
            byte[] head;
            try (InputStream in = r.body()) { head = in.readNBytes(4096); }
            if (ct.startsWith("video/") || ct.startsWith("audio/") || ct.contains("mpegurl") || ct.contains("octet-stream")) return true;
            return new String(head, StandardCharsets.UTF_8).trim().startsWith("#EXTM3U");
        } catch (Exception e) {
            return false;
        }
    }

    private static Resolved ytdlp(String url, File exe, Resolved r) throws IOException {
        List<String> cmd = new ArrayList<>(List.of(exe.getAbsolutePath(), "-J", "--no-playlist", "--no-warnings",
                "--no-progress", "-f", "bv*[height<=1080]+ba/b[height<=1080]/b"));
        File deno = new File(exe.getParentFile(), "deno.exe");
        if (deno.isFile()) { cmd.add("--js-runtimes"); cmd.add("deno:" + deno.getAbsolutePath()); }
        if (r.headers.containsKey("Referer")) { cmd.add("--referer"); cmd.add(r.headers.get("Referer")); }
        cmd.add(url);
        Process p = new ProcessBuilder(cmd).directory(exe.getParentFile()).start();
        ByteArrayOutputStream err = new ByteArrayOutputStream();
        Thread et = new Thread(() -> { try { p.getErrorStream().transferTo(err); } catch (IOException ignored) { } });
        et.setDaemon(true);
        et.start();
        byte[] out;
        try (InputStream in = p.getInputStream()) { out = in.readAllBytes(); }
        try {
            if (!p.waitFor(120, TimeUnit.SECONDS)) { p.destroyForcibly(); throw new IOException("yt-dlp chạy quá lâu"); }
            et.join(2000);
        } catch (InterruptedException e) {
            p.destroyForcibly();
            throw new IOException("Đã dừng");
        }
        if (p.exitValue() != 0 || out.length == 0) {
            String e = err.toString(StandardCharsets.UTF_8).trim();
            String last = e.lines().filter(l -> l.startsWith("ERROR")).reduce((a, b) -> b).orElse(e.lines().reduce((a, b) -> b).orElse(""));
            throw new IOException("yt-dlp không lấy được video" + (last.isEmpty() ? "" : ": " + last.replaceFirst("^ERROR:\\s*", "")));
        }
        JSONObject j = new JSONObject(new String(out, StandardCharsets.UTF_8));
        r.viaYtdlp = true;
        r.title = j.optString("title", nameOf(url));
        r.durationSec = (long) j.optDouble("duration", 0);
        r.subs = WebSubs.subs(j);
        r.chapters = WebSubs.chapters(j);
        JSONObject hh = j.optJSONObject("http_headers");
        JSONArray rf = j.optJSONArray("requested_formats");
        if (rf != null && rf.length() > 0) {
            for (int i = 0; i < rf.length(); i++) {
                JSONObject f = rf.getJSONObject(i);
                boolean audioOnly = "none".equals(f.optString("vcodec"));
                boolean hls = f.optString("protocol").contains("m3u8");
                if (audioOnly) { r.audio = f.optString("url"); r.audioHls = hls; }
                else { r.video = f.optString("url"); r.hls = hls; }
                JSONObject fh = f.optJSONObject("http_headers");
                if (fh != null) hh = fh;
            }
            if (r.video.isEmpty()) { r.video = r.audio; r.hls = r.audioHls; r.audio = ""; }
        } else {
            r.video = j.optString("url");
            r.hls = j.optString("protocol").contains("m3u8");
        }
        if (hh != null) for (String k : hh.keySet()) {
            if (k.equalsIgnoreCase("Accept") || k.equalsIgnoreCase("Sec-Fetch-Mode") || k.equalsIgnoreCase("Accept-Language")) continue;
            r.headers.put(k, hh.optString(k));
        }
        if (r.video.isEmpty()) throw new IOException("yt-dlp không trả link video");
        return r;
    }
}
