package app.playerm.core;

import java.io.ByteArrayOutputStream;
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
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.crypto.Cipher;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Đọc luồng HLS (.m3u8) theo bài học readerPM (HANDOFF mục 15a, 15b): đọc playlist, tải đoạn giữ đủ header của trang
 * (Referer, User-Agent, Cookie), giải mã AES-128, cắt "đầu giả" (ảnh PNG/JPEG gắn trước dữ liệu MPEG-TS) bằng
 * {@link #tsStart}. Dùng chung cho proxy HLS của PlayerM (để VLC phát được) và cho SubAI (đọc trước tiếng).
 */
public final class Hls {
    private Hls() { }

    private static final HttpClient HTTP = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.ALWAYS).connectTimeout(Duration.ofSeconds(15)).build();

    /** User-Agent mặc định khi trang không cho. */
    public static final String UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Safari/537.36";

    // ------------------------------------------------------------------ playlist

    public static final class Variant {
        public final String uri;
        public final long bandwidth;
        public final String audioGroup;
        Variant(String uri, long bandwidth, String audioGroup) { this.uri = uri; this.bandwidth = bandwidth; this.audioGroup = audioGroup; }
    }

    public static final class Rendition {
        public final String type, group, uri, lang, name;
        public final boolean isDefault;
        Rendition(String type, String group, String uri, String lang, String name, boolean isDefault) {
            this.type = type; this.group = group; this.uri = uri; this.lang = lang; this.name = name; this.isDefault = isDefault;
        }
    }

    public static final class Key {
        public final String method, uri;
        public final byte[] iv;
        Key(String method, String uri, byte[] iv) { this.method = method; this.uri = uri; this.iv = iv; }
    }

    public static final class Segment {
        public final String uri;
        public final double dur;
        public final long seq, rangeLen, rangeOff;
        public final Key key;
        public final boolean discontinuity;
        /** Giờ bắt đầu trong luồng (ms), cộng dồn #EXTINF. */
        public final long startMs;
        Segment(String uri, double dur, long seq, long rangeLen, long rangeOff, Key key, boolean disc, long startMs) {
            this.uri = uri; this.dur = dur; this.seq = seq; this.rangeLen = rangeLen; this.rangeOff = rangeOff;
            this.key = key; this.discontinuity = disc; this.startMs = startMs;
        }
    }

    /** Một playlist đã đọc: playlist chính (có biến thể) hoặc playlist đoạn. */
    public static final class Playlist {
        public final String url, text;
        public final List<Variant> variants = new ArrayList<>();
        public final List<Rendition> media = new ArrayList<>();
        public final List<Segment> segments = new ArrayList<>();
        /** Đoạn init của fMP4 (#EXT-X-MAP), null nếu là TS. */
        public String mapUri;
        public long mapLen = -1, mapOff = 0;
        public long mediaSeq, targetDuration;
        public boolean ended;

        Playlist(String url, String text) { this.url = url; this.text = text; }

        public boolean isMaster() { return !variants.isEmpty(); }

        public long durationMs() {
            if (segments.isEmpty()) return 0;
            Segment s = segments.get(segments.size() - 1);
            return s.startMs + (long) (s.dur * 1000);
        }

        /** Đoạn chứa thời điểm [ms] (đoạn đầu nếu trước, đoạn cuối nếu sau). */
        public int indexAt(long ms) {
            for (int i = 0; i < segments.size(); i++) {
                Segment s = segments.get(i);
                if (ms < s.startMs + (long) (s.dur * 1000)) return i;
            }
            return Math.max(0, segments.size() - 1);
        }
    }

    public static String resolve(String base, String ref) {
        try { return URI.create(base).resolve(ref.trim().replace(" ", "%20")).toString(); }
        catch (Exception e) { return ref.trim(); }
    }

    private static final Pattern ATTR = Pattern.compile("([A-Z0-9-]+)=(\"[^\"]*\"|[^,]*)");

    static Map<String, String> attrs(String line) {
        Map<String, String> m = new LinkedHashMap<>();
        int c = line.indexOf(':');
        Matcher x = ATTR.matcher(c < 0 ? "" : line.substring(c + 1));
        while (x.find()) {
            String v = x.group(2);
            if (v.startsWith("\"") && v.endsWith("\"") && v.length() >= 2) v = v.substring(1, v.length() - 1);
            m.put(x.group(1), v);
        }
        return m;
    }

    static byte[] hex(String s) {
        String h = s.startsWith("0x") || s.startsWith("0X") ? s.substring(2) : s;
        if (h.length() % 2 == 1) h = "0" + h;
        byte[] out = new byte[16];
        byte[] raw = new byte[h.length() / 2];
        for (int i = 0; i < raw.length; i++) raw[i] = (byte) Integer.parseInt(h.substring(i * 2, i * 2 + 2), 16);
        System.arraycopy(raw, Math.max(0, raw.length - 16), out, Math.max(0, 16 - raw.length), Math.min(16, raw.length));
        return out;
    }

    public static Playlist parse(String url, String text) {
        Playlist p = new Playlist(url, text);
        String[] ls = text.replace("\r", "").split("\n");
        double dur = 0;
        long rangeLen = -1, rangeOff = 0, nextOff = 0;
        Key key = null;
        boolean disc = false;
        long t = 0;
        long seq = 0;
        boolean seqSet = false;
        String pendingVariant = null;
        long bw = 0;
        String audio = null;
        for (String raw : ls) {
            String l = raw.trim();
            if (l.isEmpty()) continue;
            if (l.startsWith("#EXT-X-STREAM-INF")) {
                Map<String, String> a = attrs(l);
                try { bw = Long.parseLong(a.getOrDefault("BANDWIDTH", "0")); } catch (Exception e) { bw = 0; }
                audio = a.get("AUDIO");
                pendingVariant = "x";
            } else if (l.startsWith("#EXT-X-MEDIA:")) {
                Map<String, String> a = attrs(l);
                String u = a.get("URI");
                p.media.add(new Rendition(a.getOrDefault("TYPE", ""), a.getOrDefault("GROUP-ID", ""),
                        u == null ? null : resolve(url, u), a.getOrDefault("LANGUAGE", ""), a.getOrDefault("NAME", ""),
                        "YES".equalsIgnoreCase(a.get("DEFAULT"))));
            } else if (l.startsWith("#EXT-X-MEDIA-SEQUENCE")) {
                try { p.mediaSeq = Long.parseLong(l.substring(l.indexOf(':') + 1).trim()); seq = p.mediaSeq; seqSet = true; } catch (Exception ignored) { }
            } else if (l.startsWith("#EXT-X-TARGETDURATION")) {
                try { p.targetDuration = Long.parseLong(l.substring(l.indexOf(':') + 1).trim()); } catch (Exception ignored) { }
            } else if (l.startsWith("#EXT-X-ENDLIST")) {
                p.ended = true;
            } else if (l.startsWith("#EXT-X-DISCONTINUITY") && !l.startsWith("#EXT-X-DISCONTINUITY-SEQUENCE")) {
                disc = true;
            } else if (l.startsWith("#EXT-X-KEY")) {
                Map<String, String> a = attrs(l);
                String m = a.getOrDefault("METHOD", "NONE");
                key = "NONE".equalsIgnoreCase(m) ? null
                        : new Key(m.toUpperCase(Locale.ROOT), a.containsKey("URI") ? resolve(url, a.get("URI")) : null,
                        a.containsKey("IV") ? hex(a.get("IV")) : null);
            } else if (l.startsWith("#EXT-X-MAP")) {
                Map<String, String> a = attrs(l);
                if (a.containsKey("URI")) p.mapUri = resolve(url, a.get("URI"));
                String br = a.get("BYTERANGE");
                if (br != null) {
                    String[] q = br.split("@");
                    p.mapLen = Long.parseLong(q[0].trim());
                    p.mapOff = q.length > 1 ? Long.parseLong(q[1].trim()) : 0;
                }
            } else if (l.startsWith("#EXTINF")) {
                String v = l.substring(l.indexOf(':') + 1);
                int c = v.indexOf(',');
                try { dur = Double.parseDouble((c < 0 ? v : v.substring(0, c)).trim()); } catch (Exception e) { dur = 0; }
            } else if (l.startsWith("#EXT-X-BYTERANGE")) {
                String[] q = l.substring(l.indexOf(':') + 1).trim().split("@");
                rangeLen = Long.parseLong(q[0].trim());
                rangeOff = q.length > 1 ? Long.parseLong(q[1].trim()) : nextOff;
            } else if (!l.startsWith("#")) {
                if (pendingVariant != null) {
                    p.variants.add(new Variant(resolve(url, l), bw, audio));
                    pendingVariant = null;
                    continue;
                }
                p.segments.add(new Segment(resolve(url, l), dur, seq++, rangeLen, rangeOff, key, disc, t));
                t += (long) (dur * 1000);
                if (rangeLen >= 0) nextOff = rangeOff + rangeLen;
                rangeLen = -1;
                dur = 0;
                disc = false;
            }
        }
        if (!seqSet) p.mediaSeq = 0;
        return p;
    }

    // ------------------------------------------------------------------ mạng

    private static HttpRequest.Builder req(String url, Map<String, String> headers) {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(40));
        boolean ua = false;
        if (headers != null) for (Map.Entry<String, String> h : headers.entrySet()) {
            String k = h.getKey();
            if (k == null || h.getValue() == null || h.getValue().isEmpty()) continue;
            String lk = k.toLowerCase(Locale.ROOT);
            if (lk.equals("host") || lk.equals("connection") || lk.equals("content-length") || lk.equals("range")) continue;
            if (lk.equals("user-agent")) ua = true;
            try { b.header(k, h.getValue()); } catch (IllegalArgumentException ignored) { }
        }
        if (!ua) b.header("User-Agent", UA);
        return b;
    }

    public static byte[] fetch(String url, Map<String, String> headers, long off, long len) throws IOException {
        HttpRequest.Builder b = req(url, headers).GET();
        if (len >= 0) b.header("Range", "bytes=" + off + "-" + (off + len - 1));
        try {
            HttpResponse<InputStream> r = HTTP.send(b.build(), HttpResponse.BodyHandlers.ofInputStream());
            if (r.statusCode() / 100 != 2) {
                r.body().close();
                throw new IOException("máy chủ trả " + r.statusCode() + " cho " + shortUrl(url));
            }
            try (InputStream in = r.body()) {
                ByteArrayOutputStream o = new ByteArrayOutputStream();
                in.transferTo(o);
                byte[] d = o.toByteArray();
                // máy chủ bỏ qua Range: tự cắt
                if (len >= 0 && r.statusCode() == 200 && d.length > len) {
                    byte[] x = new byte[(int) len];
                    System.arraycopy(d, (int) Math.min(off, d.length - len), x, 0, (int) len);
                    return x;
                }
                return d;
            }
        } catch (InterruptedException e) {
            throw new IOException("Đã dừng");
        }
    }

    public static String fetchText(String url, Map<String, String> headers) throws IOException {
        return new String(fetch(url, headers, 0, -1), StandardCharsets.UTF_8);
    }

    public static Playlist load(String url, Map<String, String> headers) throws IOException {
        return parse(url, fetchText(url, headers));
    }

    static String shortUrl(String u) {
        String s = u.replaceAll("\\?.*$", "");
        return s.length() > 80 ? "…" + s.substring(s.length() - 80) : s;
    }

    /** Link có phải HLS không: đuôi .m3u8, hoặc đọc thử thấy #EXTM3U / Content-Type mpegurl. */
    public static boolean isHls(String url, Map<String, String> headers) {
        String low = url.toLowerCase(Locale.ROOT);
        if (low.contains(".m3u8")) return true;
        if (!(low.startsWith("http://") || low.startsWith("https://"))) return false;
        try {
            HttpResponse<InputStream> r = HTTP.send(req(url, headers).header("Range", "bytes=0-4095").GET().build(),
                    HttpResponse.BodyHandlers.ofInputStream());
            String ct = r.headers().firstValue("Content-Type").orElse("").toLowerCase(Locale.ROOT);
            byte[] head;
            try (InputStream in = r.body()) { head = in.readNBytes(4096); }
            if (ct.contains("mpegurl")) return true;
            return new String(head, StandardCharsets.UTF_8).trim().startsWith("#EXTM3U");
        } catch (Exception e) {
            return false;
        }
    }

    // ------------------------------------------------------------------ đoạn

    private static final Map<String, byte[]> KEYS = new ConcurrentHashMap<>();

    /** Tải một đoạn, giải mã nếu có khoá, cắt đầu giả. fMP4 ([fmp4]) thì không cắt. */
    public static byte[] segment(Playlist p, Segment s, Map<String, String> headers) throws IOException {
        byte[] d = fetch(s.uri, headers, s.rangeOff, s.rangeLen);
        if (s.key != null && "AES-128".equals(s.key.method) && s.key.uri != null) {
            byte[] k = KEYS.get(s.key.uri);
            if (k == null) {
                k = fetch(s.key.uri, headers, 0, -1);
                if (k.length != 16) throw new IOException("khoá giải mã HLS không đủ 16 byte");
                KEYS.put(s.key.uri, k);
            }
            byte[] iv = s.key.iv;
            if (iv == null) {
                iv = new byte[16];
                long n = s.seq;
                for (int i = 15; i >= 8; i--) { iv[i] = (byte) (n & 0xff); n >>= 8; }
            }
            try {
                Cipher c = Cipher.getInstance("AES/CBC/PKCS5Padding");
                c.init(Cipher.DECRYPT_MODE, new SecretKeySpec(k, "AES"), new IvParameterSpec(iv));
                d = c.doFinal(d);
            } catch (Exception e) {
                throw new IOException("không giải mã được đoạn HLS: " + e.getMessage());
            }
        }
        if (p.mapUri != null) return d;
        int o = tsStart(d);
        if (o <= 0) return d;
        byte[] x = new byte[d.length - o];
        System.arraycopy(d, o, x, 0, x.length);
        return x;
    }

    public static byte[] init(Playlist p, Map<String, String> headers) throws IOException {
        if (p.mapUri == null) return null;
        return fetch(p.mapUri, headers, p.mapOff, p.mapLen);
    }

    /**
     * Chỗ bắt đầu thật của MPEG-TS: byte đồng bộ 0x47 lặp mỗi 188 byte. Đoạn bình thường → 0; đoạn có đầu giả (ảnh)
     * → offset sau phần giả; không thấy → 0 (không phải TS, để nguyên). Theo readerPM HlsGrab.tsStart.
     */
    public static int tsStart(byte[] d) {
        if (d.length > 188 && d[0] == 0x47 && d[188] == 0x47) return 0;
        int lim = Math.min(d.length - 377, picture(d) ? 4 * 1024 * 1024 : 64 * 1024);
        for (int o = 0; o < lim; o++)
            if (d[o] == 0x47 && d[o + 188] == 0x47 && d[o + 376] == 0x47 && (o + 564 >= d.length || d[o + 564] == 0x47)) return o;
        return 0;
    }

    /** Đầu là ảnh thật (PNG, JPEG, GIF, WebP): ảnh có thể to, tìm xa hơn. */
    private static boolean picture(byte[] d) {
        if (d.length < 4) return false;
        int a = d[0] & 255, b = d[1] & 255, c = d[2] & 255, e = d[3] & 255;
        return a == 0x89 && b == 'P' && c == 'N' && e == 'G' || a == 0xFF && b == 0xD8 && c == 0xFF
                || a == 'G' && b == 'I' && c == 'F' && e == '8' || a == 'R' && b == 'I' && c == 'F' && e == 'F';
    }

    /** Playlist đoạn để đọc tiếng: playlist chỉ tiếng (#EXT-X-MEDIA TYPE=AUDIO) nếu có, không thì biến thể nhẹ nhất. */
    public static Playlist forAudio(String url, Map<String, String> headers) throws IOException {
        Playlist p = load(url, headers);
        if (!p.isMaster()) return p;
        Rendition aud = null;
        for (Rendition r : p.media) if ("AUDIO".equals(r.type) && r.uri != null && (aud == null || r.isDefault)) aud = r;
        if (aud != null) return load(aud.uri, headers);
        Variant best = null;
        for (Variant v : p.variants) if (best == null || (v.bandwidth > 0 && v.bandwidth < best.bandwidth)) best = v;
        return load(best.uri, headers);
    }
}
