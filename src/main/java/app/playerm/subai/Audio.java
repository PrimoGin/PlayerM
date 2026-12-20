package app.playerm.subai;

import java.io.BufferedReader;
import java.io.DataInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import app.playerm.core.Hls;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Lấy tiếng phim bằng ffmpeg (thay MediaExtractor/MediaCodec của readerPM): 16 kHz, mono, 16 bit, gói 200 ms
 * kèm vị trí trên phim. Âm thanh nhiều kênh (5.1, 7.1) lấy chủ yếu kênh giữa (lời thoại): 0,7·giữa + 0,15·(trái+phải).
 */
public final class Audio {
    private Audio() { }

    public static final int RATE = 16000;
    public static final int CHUNK = RATE / 5;

    /** Một track trong phim. */
    public static final class Track {
        public int index;          // thứ tự trong loại của nó (0:a:N hoặc 0:s:N)
        public String lang = "", title = "", codec = "", layout = "";
        public int channels;
    }

    public static final class Probe {
        public long durationMs = -1;
        public final List<Track> audio = new ArrayList<>(), subs = new ArrayList<>();
    }

    private static final Pattern DUR = Pattern.compile("Duration:\\s*(\\d+):(\\d+):(\\d+)\\.(\\d+)");
    private static final Pattern STREAM = Pattern.compile("Stream #\\d+:\\d+(?:\\[[^]]*])?(?:\\(([^)]*)\\))?:\\s*(Audio|Subtitle|Video|Data|Attachment):\\s*([^,\\s(]+)(.*)");

    /** Đọc thông tin phim (ffmpeg -i). */
    public static Probe probe(String url) throws IOException {
        if (HLS.contains(url)) return probeHls(url);
        List<String> cmd = new ArrayList<>(List.of(Tools.ffmpeg(), "-hide_banner", "-nostdin"));
        netOptions(cmd, url);
        cmd.add("-i");
        cmd.add(url);
        Process p = new ProcessBuilder(cmd).redirectErrorStream(true).start();
        Probe out = new Probe();
        Track cur = null;
        try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                Matcher d = DUR.matcher(line);
                if (d.find() && out.durationMs < 0) {
                    out.durationMs = ((Long.parseLong(d.group(1)) * 60 + Long.parseLong(d.group(2))) * 60
                            + Long.parseLong(d.group(3))) * 1000 + Long.parseLong((d.group(4) + "00").substring(0, 3));
                }
                Matcher m = STREAM.matcher(line);
                if (m.find()) {
                    String kind = m.group(2);
                    cur = null;
                    if (kind.equals("Audio") || kind.equals("Subtitle")) {
                        Track t = new Track();
                        t.lang = m.group(1) == null ? "" : m.group(1);
                        t.codec = m.group(3);
                        if (kind.equals("Audio")) {
                            String[] f = m.group(4).split(",");
                            for (String x : f) {
                                String s = x.trim();
                                if (s.matches("mono|stereo|2\\.1|3\\.0.*|4\\.0|quad.*|5\\.0.*|5\\.1.*|6\\.1.*|7\\.1.*|\\d+ channels")) {
                                    t.layout = s;
                                    break;
                                }
                            }
                            t.channels = channels(t.layout);
                            t.index = out.audio.size();
                            out.audio.add(t);
                        } else {
                            t.index = out.subs.size();
                            out.subs.add(t);
                        }
                        cur = t;
                    }
                    continue;
                }
                if (cur != null) {
                    String s = line.trim();
                    if (s.startsWith("title") && s.contains(":") && cur.title.isEmpty())
                        cur.title = s.substring(s.indexOf(':') + 1).trim();
                }
            }
        }
        try { p.waitFor(20, TimeUnit.SECONDS); } catch (InterruptedException ignored) { }
        p.destroyForcibly();
        if (out.durationMs < 0 && out.audio.isEmpty()) throw new IOException("ffmpeg không đọc được phim này");
        return out;
    }

    static int channels(String layout) {
        if (layout == null || layout.isEmpty()) return 2;
        if (layout.equals("mono")) return 1;
        if (layout.equals("stereo")) return 2;
        if (layout.startsWith("2.1") || layout.startsWith("3.0")) return 3;
        if (layout.startsWith("4.0") || layout.startsWith("quad")) return 4;
        if (layout.startsWith("5.0")) return 5;
        if (layout.startsWith("5.1")) return 6;
        if (layout.startsWith("6.1")) return 7;
        if (layout.startsWith("7.1")) return 8;
        Matcher m = Pattern.compile("(\\d+) channels").matcher(layout);
        return m.find() ? Integer.parseInt(m.group(1)) : 2;
    }

    /** Phim trên mạng: nối lại khi đứt, gửi User-Agent như trình duyệt (link PikPak). */
    /** Header của trang cho từng link (Referer, Cookie, User-Agent), PlayerM gửi theo phiên. */
    static final Map<String, Map<String, String>> HEADERS = new ConcurrentHashMap<>();
    /** Link đã biết là HLS (.m3u8): đọc tiếng theo mục 15b, không qua ffmpeg -ss. */
    static final Set<String> HLS = ConcurrentHashMap.newKeySet();

    static void netOptions(List<String> cmd, String url) {
        if (url.startsWith("http://") || url.startsWith("https://")) {
            Map<String, String> h = HEADERS.getOrDefault(url, Map.of());
            String ua = Hls.UA;
            StringBuilder hs = new StringBuilder();
            for (Map.Entry<String, String> e : h.entrySet()) {
                if (e.getKey().equalsIgnoreCase("user-agent")) { ua = e.getValue(); continue; }
                hs.append(e.getKey()).append(": ").append(e.getValue()).append("\r\n");
            }
            cmd.addAll(List.of("-reconnect", "1", "-reconnect_streamed", "1", "-reconnect_delay_max", "5", "-user_agent", ua));
            if (hs.length() > 0) { cmd.add("-headers"); cmd.add(hs.toString()); }
        }
    }

    /** Đọc thông tin luồng HLS từ playlist (ffmpeg không đọc được luồng có đầu giả). */
    private static Probe probeHls(String url) throws IOException {
        Hls.Playlist p = Hls.forAudio(url, HEADERS.getOrDefault(url, Map.of()));
        Probe out = new Probe();
        out.durationMs = p.ended ? p.durationMs() : -1;
        Track t = new Track();
        t.index = 0;
        t.channels = 2;
        t.codec = p.mapUri != null ? "fmp4" : "ts";
        out.audio.add(t);
        return out;
    }

    /** Nhận tiếng: mỗi gói 200 ms (hoặc ít hơn ở cuối) kèm vị trí ms; eos = hết tiếng. */
    public interface Sink {
        void chunk(short[] pcm, int n, long posMs) throws InterruptedException;
        void end(boolean complete);
    }

    /** Một lần đọc tiếng chạy trên luồng riêng; stop() để dừng. */
    public static final class Reader {
        private final Process proc;
        private final Thread thread;
        private volatile boolean stopped;
        public final long fromMs;

        public Reader(String url, long fromMs, Track track, Sink sink) throws IOException {
            if (HLS.contains(url)) {
                // HLS (mục 15b): tự đọc playlist, tìm đoạn chứa thời điểm cần, ghi lần lượt các đoạn (đã giải mã,
                // cắt đầu giả) vào stdin của ffmpeg. Giờ của câu = giờ bắt đầu đoạn đầu + số mẫu đã đọc.
                Map<String, String> h = HEADERS.getOrDefault(url, Map.of());
                Hls.Playlist pl = Hls.forAudio(url, h);
                int idx = pl.indexAt(Math.max(0, fromMs));
                this.fromMs = pl.segments.isEmpty() ? 0 : pl.segments.get(idx).startMs;
                List<String> cmd = new ArrayList<>(List.of(Tools.ffmpeg(), "-hide_banner", "-loglevel", "error",
                        "-i", "pipe:0", "-vn", "-sn", "-dn", "-map", "0:a:0?", "-ac", "1", "-ar", String.valueOf(RATE),
                        "-f", "s16le", "-acodec", "pcm_s16le", "pipe:1"));
                proc = new ProcessBuilder(cmd).redirectError(ProcessBuilder.Redirect.DISCARD).start();
                Thread w = new Thread(() -> feed(pl, idx, h), "hls-doc");
                w.setDaemon(true);
                w.start();
                thread = new Thread(() -> pump(sink), "ffmpeg-doc");
                thread.setDaemon(true);
                thread.start();
                return;
            }
            this.fromMs = Math.max(0, fromMs);
            List<String> cmd = new ArrayList<>(List.of(Tools.ffmpeg(), "-hide_banner", "-nostdin", "-loglevel", "error"));
            netOptions(cmd, url);
            if (this.fromMs > 0) {
                cmd.add("-ss");
                cmd.add(String.format(java.util.Locale.ROOT, "%.3f", this.fromMs / 1000.0));
            }
            cmd.addAll(List.of("-i", url, "-vn", "-sn", "-dn"));
            cmd.addAll(List.of("-map", "0:a:" + (track == null ? 0 : track.index)));
            int ch = track == null ? 2 : track.channels;
            if (ch >= 3 && track.layout.matches("(3\\.0|4\\.0|5\\.0|5\\.1|6\\.1|7\\.1).*")) {
                // giọng nói nằm ở kênh giữa; nhạc và tiếng động ở các kênh còn lại
                cmd.addAll(List.of("-af", "pan=mono|c0=0.7*FC+0.15*FL+0.15*FR"));
            } else {
                cmd.addAll(List.of("-ac", "1"));
            }
            cmd.addAll(List.of("-ar", String.valueOf(RATE), "-f", "s16le", "-acodec", "pcm_s16le", "pipe:1"));
            proc = new ProcessBuilder(cmd).redirectError(ProcessBuilder.Redirect.DISCARD).start();
            thread = new Thread(() -> pump(sink), "ffmpeg-doc");
            thread.setDaemon(true);
            thread.start();
        }

        private void feed(Hls.Playlist pl, int from, Map<String, String> h) {
            try (java.io.OutputStream o = proc.getOutputStream()) {
                byte[] init = Hls.init(pl, h);
                if (init != null) o.write(init);
                for (int i = from; i < pl.segments.size() && !stopped; i++) {
                    byte[] d = null;
                    for (int t = 0; t < 4 && d == null && !stopped; t++) {
                        try { d = Hls.segment(pl, pl.segments.get(i), h); }
                        catch (IOException e) {
                            Log.w("HLS: đoạn " + i + " lỗi (" + e.getMessage() + "), thử lại");
                            try { Thread.sleep(1500L * (t + 1)); } catch (InterruptedException ie) { return; }
                        }
                    }
                    if (d == null) break;
                    o.write(d);
                }
            } catch (IOException e) {
                if (!stopped) Log.w("HLS: " + e.getMessage());
            }
        }

        private void pump(Sink sink) {
            boolean complete = false;
            try (InputStream in = new DataInputStream(proc.getInputStream())) {
                byte[] b = new byte[CHUNK * 2];
                long samples = 0;
                while (!stopped) {
                    int got = 0;
                    while (got < b.length) {
                        int n = in.read(b, got, b.length - got);
                        if (n < 0) break;
                        got += n;
                    }
                    int frames = got / 2;
                    if (frames > 0) {
                        short[] pcm = new short[frames];
                        for (int i = 0; i < frames; i++) pcm[i] = (short) ((b[2 * i] & 0xff) | (b[2 * i + 1] << 8));
                        sink.chunk(pcm, frames, fromMs + samples * 1000 / RATE);
                        samples += frames;
                    }
                    if (got < b.length) {
                        if (got >= 0 && !stopped) complete = true;
                        throw new EOFException();
                    }
                }
            } catch (EOFException ignored) {
            } catch (InterruptedException ignored) {
                stopped = true;
            } catch (IOException e) {
                if (!stopped) Log.w("ffmpeg đọc lỗi: " + e.getMessage());
            } finally {
                if (!stopped && complete) {
                    // ffmpeg trả mã lỗi: chưa đọc hết phim
                    try {
                        if (!proc.waitFor(10, java.util.concurrent.TimeUnit.SECONDS) || proc.exitValue() != 0) complete = false;
                    } catch (InterruptedException e) {
                        complete = false;
                    }
                }
                proc.destroyForcibly();
                sink.end(complete && !stopped);
            }
        }

        public void stop() {
            stopped = true;
            proc.destroyForcibly();
            thread.interrupt();
        }

        public boolean alive() { return thread.isAlive(); }
    }

    /** Chọn track âm thanh: khớp ngôn ngữ nếu chỉ một track khớp, không thì theo thứ tự, không thì track đầu. */
    public static Track pick(Probe p, String lang, int index) {
        if (p.audio.isEmpty()) return null;
        String want = Langs.iso2(lang);
        if (!want.isEmpty()) {
            Track hit = null;
            int n = 0;
            for (Track t : p.audio) if (Langs.iso2(t.lang).equals(want) || Langs.iso2(t.title).equals(want)) { hit = t; n++; }
            if (n == 1) return hit;
        }
        if (index >= 0 && index < p.audio.size()) return p.audio.get(index);
        return p.audio.get(0);
    }
}
