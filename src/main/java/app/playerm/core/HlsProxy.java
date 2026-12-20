package app.playerm.core;

import com.sun.net.httpserver.HttpExchange;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Proxy HLS trên 127.0.0.1 cho VLC (HANDOFF mục 15a): VLC mở /hls/&lt;id&gt;/index.m3u8; proxy tải playlist gốc (giữ
 * Referer, User-Agent, Cookie của trang), viết lại mọi playlist con và đoạn thành đường dẫn của proxy, bỏ #EXT-X-KEY
 * (proxy đã giải mã), mỗi đoạn: tải → giải mã → cắt đầu giả → trả video/mp2t. Làm chung cho mọi luồng HLS.
 * Tải trước 3 đoạn kế tiếp cho mượt. Playlist chưa có #EXT-X-ENDLIST (phát trực tiếp) thì tải lại mỗi lần VLC hỏi.
 */
public final class HlsProxy {
    private HlsProxy() { }

    private static final class Stream {
        final String url;
        final Map<String, String> headers;
        final Map<String, Hls.Playlist> lists = new ConcurrentHashMap<>();
        /** Khoá playlist → URL gốc của nó. */
        final Map<String, String> urls = new ConcurrentHashMap<>();
        final Map<String, CompletableFuture<byte[]>> cache = new LinkedHashMap<String, CompletableFuture<byte[]>>(16, 0.75f, true) {
            @Override protected boolean removeEldestEntry(Map.Entry<String, CompletableFuture<byte[]>> e) { return size() > 8; }
        };
        Stream(String url, Map<String, String> headers) { this.url = url; this.headers = headers; }
    }

    private static final Map<String, Stream> STREAMS = new ConcurrentHashMap<>();
    private static final ExecutorService POOL = Executors.newFixedThreadPool(4, r -> {
        Thread t = new Thread(r, "playerm-hls");
        t.setDaemon(true);
        return t;
    });

    /** Đăng ký một luồng; trả đường dẫn tương đối "/hls/&lt;id&gt;/index.m3u8". */
    public static String register(String url, Map<String, String> headers) {
        String id = UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        Stream s = new Stream(url, headers == null ? Map.of() : headers);
        s.urls.put("m", url);
        STREAMS.put(id, s);
        return "/hls/" + id + "/index.m3u8";
    }

    public static void handle(HttpExchange ex) {
        try {
            String[] p = ex.getRequestURI().getPath().split("/");
            // ["", "hls", id, kind, ...]
            Stream s = p.length > 3 ? STREAMS.get(p[2]) : null;
            if (s == null) { send(ex, 404, "text/plain", new byte[0]); return; }
            switch (p[3]) {
                case "index.m3u8": playlist(ex, s, "m"); break;
                case "p": playlist(ex, s, p[4].replace(".m3u8", "")); break;
                case "s": segment(ex, s, p[4], Long.parseLong(p[5].replace(".ts", "").replace(".m4s", ""))); break;
                case "i": init(ex, s, p[4].replace(".mp4", "")); break;
                default: send(ex, 404, "text/plain", new byte[0]);
            }
        } catch (IOException e) {
            try { send(ex, 502, "text/plain", ("Lỗi tải HLS: " + e.getMessage()).getBytes(StandardCharsets.UTF_8)); } catch (IOException ignored) { }
        } catch (Exception e) {
            try { send(ex, 500, "text/plain", new byte[0]); } catch (IOException ignored) { }
        } finally {
            ex.close();
        }
    }

    private static Hls.Playlist get(Stream s, String key, boolean fresh) throws IOException {
        Hls.Playlist pl = s.lists.get(key);
        if (pl == null || (fresh && !pl.ended && !pl.isMaster())) {
            String u = s.urls.get(key);
            if (u == null) throw new IOException("không có playlist " + key);
            pl = Hls.load(u, s.headers);
            s.lists.put(key, pl);
        }
        return pl;
    }

    private static void playlist(HttpExchange ex, Stream s, String key) throws IOException {
        Hls.Playlist pl = get(s, key, true);
        StringBuilder out = new StringBuilder();
        String[] ls = pl.text.replace("\r", "").split("\n");
        if (pl.isMaster()) {
            int v = 0;
            boolean nextIsVariant = false;
            int r = 0;
            for (String raw : ls) {
                String l = raw.trim();
                if (l.isEmpty()) continue;
                if (l.startsWith("#EXT-X-STREAM-INF")) { nextIsVariant = true; out.append(l).append('\n'); continue; }
                if (l.startsWith("#EXT-X-MEDIA:") && l.contains("URI=\"")) {
                    String k = "r" + r;
                    String u = Hls.attrs(l).get("URI");
                    s.urls.put(k, Hls.resolve(pl.url, u));
                    out.append(l.replaceFirst("URI=\"[^\"]*\"", "URI=\"p/" + k + ".m3u8\"")).append('\n');
                    r++;
                    continue;
                }
                if (l.startsWith("#EXT-X-I-FRAME-STREAM-INF") || l.startsWith("#EXT-X-SESSION-KEY")) continue;
                if (!l.startsWith("#") && nextIsVariant) {
                    String k = "v" + v++;
                    s.urls.put(k, Hls.resolve(pl.url, l));
                    out.append("p/").append(k).append(".m3u8\n");
                    nextIsVariant = false;
                    continue;
                }
                out.append(l).append('\n');
            }
        } else {
            String base = "m".equals(key) ? "" : "../";
            boolean fmp4 = pl.mapUri != null;
            int segIdx = 0;
            for (String raw : ls) {
                String l = raw.trim();
                if (l.isEmpty()) continue;
                if (l.startsWith("#EXT-X-KEY") || l.startsWith("#EXT-X-BYTERANGE")) continue;
                if (l.startsWith("#EXT-X-MAP")) { out.append("#EXT-X-MAP:URI=\"").append(base).append("i/").append(key).append(".mp4\"\n"); continue; }
                if (!l.startsWith("#")) {
                    Hls.Segment sg = pl.segments.get(Math.min(segIdx++, pl.segments.size() - 1));
                    out.append(base).append("s/").append(key).append('/').append(sg.seq).append(fmp4 ? ".m4s" : ".ts").append('\n');
                    continue;
                }
                out.append(l).append('\n');
            }
        }
        send(ex, 200, "application/vnd.apple.mpegurl", out.toString().getBytes(StandardCharsets.UTF_8));
    }

    private static CompletableFuture<byte[]> load(Stream s, String key, Hls.Playlist pl, Hls.Segment sg) {
        String ck = key + "/" + sg.seq;
        synchronized (s.cache) {
            CompletableFuture<byte[]> f = s.cache.get(ck);
            if (f != null && !f.isCompletedExceptionally()) return f;
            f = CompletableFuture.supplyAsync(() -> {
                try {
                    return Hls.segment(pl, sg, s.headers);
                } catch (IOException e) {
                    throw new java.util.concurrent.CompletionException(e);
                }
            }, POOL);
            s.cache.put(ck, f);
            return f;
        }
    }

    private static void segment(HttpExchange ex, Stream s, String key, long seq) throws IOException {
        Hls.Playlist pl = get(s, key, false);
        int idx = -1;
        for (int i = 0; i < pl.segments.size(); i++) if (pl.segments.get(i).seq == seq) { idx = i; break; }
        if (idx < 0) {
            pl = get(s, key, true);
            for (int i = 0; i < pl.segments.size(); i++) if (pl.segments.get(i).seq == seq) { idx = i; break; }
        }
        if (idx < 0) { send(ex, 404, "text/plain", new byte[0]); return; }
        CompletableFuture<byte[]> f = load(s, key, pl, pl.segments.get(idx));
        // tải trước 3 đoạn kế
        for (int k = 1; k <= 3 && idx + k < pl.segments.size(); k++) load(s, key, pl, pl.segments.get(idx + k));
        byte[] d;
        try {
            d = f.get();
        } catch (Exception e) {
            synchronized (s.cache) { s.cache.remove(key + "/" + seq); }
            Throwable c = e.getCause() != null && e.getCause().getCause() != null ? e.getCause().getCause() : e.getCause();
            throw new IOException(c == null ? e.toString() : c.getMessage());
        }
        send(ex, 200, pl.mapUri != null ? "video/iso.segment" : "video/mp2t", d);
    }

    private static void init(HttpExchange ex, Stream s, String key) throws IOException {
        Hls.Playlist pl = get(s, key, false);
        byte[] d = Hls.init(pl, s.headers);
        send(ex, 200, "video/mp4", d == null ? new byte[0] : d);
    }

    private static void send(HttpExchange ex, int code, String type, byte[] body) throws IOException {
        ex.getResponseHeaders().set("Content-Type", type);
        ex.getResponseHeaders().set("Access-Control-Allow-Origin", "*");
        if ("HEAD".equalsIgnoreCase(ex.getRequestMethod())) {
            ex.sendResponseHeaders(code, -1);
            return;
        }
        ex.sendResponseHeaders(code, body.length == 0 ? -1 : body.length);
        if (body.length > 0) try (OutputStream o = ex.getResponseBody()) { o.write(body); }
    }

    /** Bỏ các luồng cũ (giữ [keep] luồng gần nhất). */
    public static void trim(int keep) {
        if (STREAMS.size() <= keep) return;
        List<String> ids = new ArrayList<>(STREAMS.keySet());
        for (int i = 0; i < ids.size() - keep; i++) STREAMS.remove(ids.get(i));
    }
}
