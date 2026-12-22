package app.playerm.subai;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.TimeUnit;

/**
 * Phụ đề AI của PikPak (chuyển từ readerPM AiSubtitle). PlayerM hỏi PikPak địa chỉ máy chủ (node) và token rồi
 * gửi sang; SubAI đọc tiếng phim bằng ffmpeg (16 kHz mono) đi trước hình một chút (tối đa 20 giây, vì PikPak tính
 * hạn mức theo thời lượng tiếng gửi lên) và gửi qua websocket: mỗi gói = 2 byte độ dài đầu (big-endian) +
 * JSON {"position_ms": …} + PCM little-endian. Máy chủ trả "tokens" (start_ms/end_ms theo phim, is_final,
 * translation_status), "quota" và "error".
 */
final class PikPakLive {

    private static final long AHEAD = 20_000;

    private final Session s;
    private final String wsUrl, token, gcid, fileId, mediaId, target;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).build();

    private volatile WebSocket ws;
    private volatile boolean open, started, closed;
    private int retries;
    private Audio.Reader reader;
    private Audio.Track track;
    private volatile long gen;
    private long lastSendAt;

    private static final class Line {
        long start, end;
        final StringBuilder text = new StringBuilder();
        String tr;
    }
    private final List<Line> lines = new ArrayList<>();
    private String pending = "";
    private long pendingStart;
    private final StringBuilder msg = new StringBuilder();

    private volatile int quotaUsage, quotaLimit;
    private volatile String quotaReset = "", error = "";

    PikPakLive(Session s, Map<String, Object> o) {
        this.s = s;
        Map<String, Object> node = Json.map(o, "node");
        wsUrl = Json.str(node, "url", Json.str(o, "wsUrl", ""));
        token = Json.str(o, "token", "");
        gcid = Json.str(o, "gcid", "");
        fileId = Json.str(o, "fileId", "");
        String mid = Json.str(o, "mediaId", "");
        mediaId = mid.isEmpty() ? gcid : mid;
        target = Json.str(o, "target", "");
        readQuota(Json.map(node, "quota"));
    }

    void start() {
        if (wsUrl.isEmpty()) { error = "PikPak không trả địa chỉ Phụ đề AI"; return; }
        Thread t = new Thread(() -> {
            try {
                Audio.Probe p = Audio.probe(s.url);
                track = Audio.pick(p, Json.str(s.opts, "audioLang", ""), (int) Json.num(s.opts, "audioIndex", -1));
            } catch (Exception e) {
                Log.w("PikPak AI: không dò được track tiếng: " + e.getMessage());
            }
            connect();
            keepAlive();
        }, "pikpak-ai");
        t.setDaemon(true);
        t.start();
    }

    private void connect() {
        if (closed) return;
        try {
            ws = http.newWebSocketBuilder().header("Authorization", "Bearer " + token)
                    .connectTimeout(Duration.ofSeconds(20))
                    .buildAsync(URI.create(wsUrl), listener).get(30, TimeUnit.SECONDS);
            open = true;
            retries = 0;
            startReader(s.posMs);
        } catch (Exception e) {
            String m = e.getCause() != null ? e.getCause().getMessage() : e.getMessage();
            if (m != null && (m.contains("401") || m.contains("403"))) { error = "PikPak từ chối Phụ đề AI"; return; }
            retry(m);
        }
    }

    private void retry(String why) {
        open = false;
        started = false;
        if (closed) return;
        if (retries++ < 5) {
            try { Thread.sleep(1500L * retries); } catch (InterruptedException ignored) { return; }
            connect();
        } else {
            error = "Mất kết nối Phụ đề AI: " + why;
        }
    }

    private void keepAlive() {
        while (!closed) {
            try { Thread.sleep(1000); } catch (InterruptedException e) { return; }
            if (open && System.currentTimeMillis() - lastSendAt > 5000) {
                sendText("{\"type\":\"keepalive\"}");
                lastSendAt = System.currentTimeMillis();
            }
        }
    }

    private synchronized void sendText(String t) {
        WebSocket w = ws;
        if (w == null || !open) return;
        try { w.sendText(t, true).get(10, TimeUnit.SECONDS); } catch (Exception ignored) { }
    }

    private synchronized void sendBinary(byte[] b) {
        WebSocket w = ws;
        if (w == null || !open) return;
        try { w.sendBinary(ByteBuffer.wrap(b), true).get(20, TimeUnit.SECONDS); } catch (Exception ignored) { }
    }

    private void sendStart() {
        Map<String, Object> j = Json.of("type", "start", "gcid", gcid, "media_id", mediaId, "file_id", fileId,
                "audio_format", "pcm_s16le", "sample_rate", Audio.RATE, "num_channels", 1,
                "enable_endpoint_detection", false, "enable_language_identification", true);
        if (!target.isEmpty()) j.put("target_language", target);
        sendText(Json.write(j));
        started = true;
    }

    // ------------------------------------------------------------------ tiếng

    private synchronized void startReader(long from) {
        if (reader != null) reader.stop();
        long g = ++gen;
        try {
            reader = new Audio.Reader(s.url, from, track, new Audio.Sink() {
                @Override public void chunk(short[] pcm, int n, long pos) throws InterruptedException {
                    if (closed || g != gen) throw new InterruptedException();
                    while (!closed && g == gen && pos - s.posMs > AHEAD) Thread.sleep(200);
                    if (closed || g != gen) throw new InterruptedException();
                    if (!open) return;
                    if (!started) sendStart();
                    byte[] head = ("{\"position_ms\":" + Math.max(0, pos) + "}").getBytes(StandardCharsets.UTF_8);
                    ByteBuffer b = ByteBuffer.allocate(2 + head.length + n * 2);
                    b.order(ByteOrder.BIG_ENDIAN).putShort((short) head.length).put(head);
                    b.order(ByteOrder.LITTLE_ENDIAN);
                    for (int i = 0; i < n; i++) b.putShort(pcm[i]);
                    sendBinary(b.array());
                    lastSendAt = System.currentTimeMillis();
                }

                @Override public void end(boolean complete) { }
            });
        } catch (Exception e) {
            error = "không đọc được tiếng phim: " + e.getMessage();
        }
    }

    void position(long ms, boolean seek) {
        if (!seek || closed) return;
        if (started) sendText("{\"type\":\"seek\"}");
        Thread t = new Thread(() -> startReader(ms), "pikpak-ai-tua");
        t.setDaemon(true);
        t.start();
    }

    void close() {
        closed = true;
        if (reader != null) reader.stop();
        if (started) sendText("{\"type\":\"stop\"}");
        WebSocket w = ws;
        if (w != null) try { w.sendClose(WebSocket.NORMAL_CLOSURE, "").get(3, TimeUnit.SECONDS); } catch (Exception ignored) { }
        open = false;
    }

    // ------------------------------------------------------------------ máy chủ trả

    private final WebSocket.Listener listener = new WebSocket.Listener() {
        @Override public CompletionStage<?> onText(WebSocket w, CharSequence data, boolean last) {
            msg.append(data);
            if (last) {
                String t = msg.toString();
                msg.setLength(0);
                try { handle(Json.obj(t)); } catch (Exception ignored) { }
            }
            w.request(1);
            return null;
        }

        @Override public CompletionStage<?> onClose(WebSocket w, int code, String reason) {
            open = false;
            started = false;
            if (!closed) new Thread(() -> retry("đóng " + code)).start();
            return null;
        }

        @Override public void onError(WebSocket w, Throwable e) {
            open = false;
            started = false;
            if (!closed) new Thread(() -> retry(e.getMessage())).start();
        }
    };

    private void handle(Map<String, Object> j) {
        String type = Json.str(j, "type", "");
        if ("quota".equals(type)) { readQuota(Json.map(j, "quota")); return; }
        if ("error".equals(type) || (j.containsKey("error") && !"tokens".equals(type))) {
            String key = Json.str(j, "error", ""), desc = Json.str(j, "error_description", "");
            error = errorText(key, desc);
            s.note(error);
            if ("quota_exceeded".equals(key) || key.startsWith("vip")) close();
            return;
        }
        if ("stop".equals(type)) { started = false; return; }
        if (!"tokens".equals(type)) return;
        boolean translate = !target.isEmpty();
        StringBuilder fin = new StringBuilder(), finTr = new StringBuilder(), non = new StringBuilder();
        long fs = Long.MAX_VALUE, fe = -1, ts = Long.MAX_VALUE, ns = Long.MAX_VALUE;
        for (Object o : Json.list(j, "tokens")) {
            if (!(o instanceof Map)) continue;
            @SuppressWarnings("unchecked") Map<String, Object> t = (Map<String, Object>) o;
            String text = Json.str(t, "text", "");
            if (text.isEmpty() || "<fin>".equals(text) || "<end>".equals(text)) continue;
            boolean isTr = "translation".equals(Json.str(t, "translation_status", ""));
            long st = Json.num(t, "start_ms", -1), en = Json.num(t, "end_ms", -1);
            if (Json.bool(t, "is_final", false)) {
                if (isTr) {
                    if (translate) { finTr.append(text); if (st >= 0) ts = Math.min(ts, st); }
                } else {
                    fin.append(text);
                    if (st >= 0) fs = Math.min(fs, st);
                    if (en >= 0) fe = Math.max(fe, en);
                }
            } else if (!isTr) {
                non.append(text);
                if (st >= 0) ns = Math.min(ns, st);
            }
        }
        synchronized (this) {
            long now = s.posMs;
            if (fin.length() > 0) {
                if (fs == Long.MAX_VALUE) fs = lastEnd() >= 0 ? lastEnd() : now;
                if (fe < fs) fe = fs + 1500;
                addFinal(fin.toString(), fs, fe);
            }
            if (finTr.length() > 0) {
                Line l = at(ts == Long.MAX_VALUE ? lastEnd() - 1 : ts);
                if (l != null) l.tr = (l.tr == null ? "" : l.tr + " ") + finTr.toString().trim();
            }
            pending = non.toString();
            pendingStart = ns == Long.MAX_VALUE ? (lastEnd() >= 0 ? lastEnd() : now) : ns;
        }
    }

    private long lastEnd() { return lines.isEmpty() ? -1 : lines.get(lines.size() - 1).end; }

    private Line at(long ms) {
        for (int i = lines.size() - 1; i >= 0; i--) if (lines.get(i).start <= ms + 300) return lines.get(i);
        return lines.isEmpty() ? null : lines.get(lines.size() - 1);
    }

    private void addFinal(String text, long st, long en) {
        Line last = lines.isEmpty() ? null : lines.get(lines.size() - 1);
        if (last != null && st >= last.start && st - last.end < 1200 && last.text.length() < 60 && !endsSentence(last.text)) {
            last.text.append(text);
            last.end = Math.max(last.end, en);
        } else {
            Line l = new Line();
            l.start = st;
            l.end = en;
            l.text.append(text.replaceAll("^\\s+", ""));
            int i = lines.size();
            while (i > 0 && lines.get(i - 1).start > st) i--;
            lines.add(i, l);
            if (lines.size() > 3000) lines.remove(0);
        }
    }

    private static boolean endsSentence(CharSequence t) {
        String x = t.toString().trim();
        if (x.isEmpty()) return false;
        char c = x.charAt(x.length() - 1);
        return c == '.' || c == '?' || c == '!' || c == '。' || c == '？' || c == '！' || c == '…';
    }

    synchronized long rev() {
        long h = lines.size();
        for (Line l : lines) h = h * 31 + l.start + l.text.length() + (l.tr == null ? 0 : 7 + l.tr.hashCode());
        return h * 31 + pending.length();
    }

    synchronized List<Object> cues(long from, long to) {
        List<Object> out = new ArrayList<>();
        for (Line l : lines) {
            if (l.end < from || l.start > to) continue;
            Map<String, Object> o = Json.of("s", l.start, "e", l.end, "t", l.text.toString().trim());
            if (l.tr != null) o.put("tr", l.tr);
            out.add(o);
        }
        if (!pending.isEmpty() && pendingStart <= to)
            out.add(Json.of("s", pendingStart, "e", pendingStart + 3000, "t", pending.trim(), "partial", true));
        return out;
    }

    private void readQuota(Map<String, Object> q) {
        if (q == null) return;
        quotaUsage = (int) Json.num(q, "usage", quotaUsage);
        quotaLimit = (int) Json.num(q, "limit", quotaLimit);
        quotaReset = Json.str(q, "next_reset_time", quotaReset);
        if (Json.bool(q, "exceeded", false)) error = errorText("quota_exceeded", "");
    }

    synchronized Map<String, Object> status() {
        String q = "";
        if (quotaLimit > 0) {
            int left = Math.max(0, 100 - (int) Math.round(quotaUsage * 100.0 / quotaLimit));
            q = "Còn " + left + "% hạn mức (" + Math.max(0, quotaLimit - quotaUsage) / 60 + " / " + quotaLimit / 60 + " phút)"
                    + (quotaReset.isEmpty() ? "" : " · làm mới " + shortTime(quotaReset));
        }
        String text = "Phụ đề AI PikPak" + (open ? "" : " · đang nối") + (q.isEmpty() ? "" : " · " + q);
        return Json.of("id", s.id, "mode", Session.PIKPAK, "text", text, "error", error, "note", "",
                "lines", lines.size(), "translated", 0, "heardTo", -1L, "duration", -1L, "srt", "", "translating", false);
    }

    private static String shortTime(String iso) {
        try {
            String d = iso.substring(0, 10), t = iso.length() >= 16 ? iso.substring(11, 16) : "";
            String[] p = d.split("-");
            return p[2] + "/" + p[1] + (t.isEmpty() ? "" : " " + t);
        } catch (Exception e) { return iso; }
    }

    static String errorText(String key, String desc) {
        String k = key == null ? "" : key.toLowerCase(Locale.ROOT);
        if (k.contains("vip_required")) return "Phụ đề AI chỉ dành cho tài khoản PikPak Premium";
        if (k.contains("vip_service_unavailable")) return "Phụ đề AI của PikPak đang tạm ngừng, thử lại sau";
        if (k.contains("quota_exceeded")) return "Đã dùng hết hạn mức Phụ đề AI của PikPak";
        return "Phụ đề AI: " + (desc == null || desc.isEmpty() ? key : desc);
    }
}
