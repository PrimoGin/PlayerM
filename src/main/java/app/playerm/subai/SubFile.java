package app.playerm.subai;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Đọc phụ đề có sẵn (SRT, WebVTT, ASS/SSA) từ file, link hoặc lấy ra khỏi file phim bằng ffmpeg (theo readerPM). */
public final class SubFile {
    private SubFile() { }

    public static final class Cue {
        public final long start, end;
        public final String text;
        public Cue(long start, long end, String text) { this.start = start; this.end = end; this.text = text; }
    }

    private static final long MAX_BYTES = 8L * 1024 * 1024;
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.ALWAYS).connectTimeout(Duration.ofSeconds(15)).build();

    /** Phụ đề ở file trên máy / ổ mạng (đường dẫn Windows) hoặc link http(s). */
    public static List<Cue> load(String where) throws IOException {
        return parse(decode(read(where)));
    }

    /** Phụ đề chữ thứ [index] (0:s:N) bên trong file phim, ffmpeg chuyển sang SRT. */
    public static List<Cue> extract(String video, int index) throws IOException {
        List<String> cmd = new ArrayList<>(List.of(Tools.ffmpeg(), "-hide_banner", "-nostdin", "-loglevel", "error"));
        Audio.netOptions(cmd, video);
        cmd.addAll(List.of("-i", video, "-map", "0:s:" + index, "-f", "srt", "pipe:1"));
        Process p = new ProcessBuilder(cmd).redirectError(ProcessBuilder.Redirect.PIPE).start();
        ByteArrayOutputStream err = new ByteArrayOutputStream();
        Thread et = new Thread(() -> { try { p.getErrorStream().transferTo(err); } catch (IOException ignored) { } });
        et.setDaemon(true);
        et.start();
        byte[] out;
        try (InputStream in = p.getInputStream()) {
            out = in.readAllBytes();
        }
        try {
            if (!p.waitFor(10, TimeUnit.MINUTES)) { p.destroyForcibly(); throw new IOException("lấy phụ đề quá lâu"); }
            et.join(2000);
        } catch (InterruptedException e) {
            p.destroyForcibly();
            throw new IOException("Đã dừng");
        }
        if (p.exitValue() != 0 || out.length == 0) {
            String e = err.toString(StandardCharsets.UTF_8).trim();
            if (e.toLowerCase(Locale.ROOT).contains("bitmap") || e.contains("Subtitle encoding currently only possible from text"))
                throw new IOException("phụ đề này là hình ảnh (PGS/VobSub), không đọc chữ được");
            throw new IOException("không lấy được phụ đề trong phim" + (e.isEmpty() ? "" : ": " + e.lines().reduce((a, b) -> b).orElse("")));
        }
        return parse(decode(out));
    }

    private static byte[] read(String where) throws IOException {
        if (where.startsWith("http://") || where.startsWith("https://")) {
            try {
                HttpResponse<InputStream> r = HTTP.send(HttpRequest.newBuilder(URI.create(where)).timeout(Duration.ofSeconds(60))
                        .header("User-Agent", "PlayerM").GET().build(), HttpResponse.BodyHandlers.ofInputStream());
                if (r.statusCode() / 100 != 2) throw new IOException("tải phụ đề lỗi " + r.statusCode());
                try (InputStream in = r.body()) {
                    byte[] d = in.readNBytes((int) MAX_BYTES + 1);
                    if (d.length > MAX_BYTES) throw new IOException("file phụ đề quá lớn");
                    return d;
                }
            } catch (InterruptedException e) {
                throw new IOException("Đã dừng");
            }
        }
        File f = where.startsWith("file:") ? new File(URI.create(where)) : new File(where);
        if (f.length() > MAX_BYTES) throw new IOException("file phụ đề quá lớn");
        return Files.readAllBytes(f.toPath());
    }

    /** UTF-8 (có hoặc không BOM), UTF-16 có BOM, không thì GB18030 (file tiếng Trung cũ). */
    public static String decode(byte[] d) {
        if (d.length >= 3 && (d[0] & 0xff) == 0xef && (d[1] & 0xff) == 0xbb && (d[2] & 0xff) == 0xbf)
            return new String(d, 3, d.length - 3, StandardCharsets.UTF_8);
        if (d.length >= 2 && (d[0] & 0xff) == 0xff && (d[1] & 0xff) == 0xfe)
            return new String(d, 2, d.length - 2, StandardCharsets.UTF_16LE);
        if (d.length >= 2 && (d[0] & 0xff) == 0xfe && (d[1] & 0xff) == 0xff)
            return new String(d, 2, d.length - 2, StandardCharsets.UTF_16BE);
        try {
            return StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(d)).toString();
        } catch (CharacterCodingException e) {
            try {
                return new String(d, Charset.forName("GB18030"));
            } catch (Exception e2) {
                return new String(d, StandardCharsets.ISO_8859_1);
            }
        }
    }

    private static final Pattern TIME = Pattern.compile(
            "((?:\\d+:)?\\d{1,2}:\\d{1,2}[,.]\\d{1,3})\\s*-->\\s*((?:\\d+:)?\\d{1,2}:\\d{1,2}[,.]\\d{1,3})");

    public static List<Cue> parse(String text) {
        String t = text.replace("\r\n", "\n").replace('\r', '\n');
        List<Cue> out = t.contains("[Events]") && t.contains("Dialogue:") ? parseAss(t) : parseSrt(t);
        out.sort((a, b) -> Long.compare(a.start, b.start));
        return out;
    }

    private static List<Cue> parseSrt(String t) {
        List<Cue> out = new ArrayList<>();
        String[] ls = t.split("\n");
        for (int i = 0; i < ls.length; i++) {
            Matcher m = TIME.matcher(ls[i]);
            if (!m.find()) continue;
            long s = time(m.group(1)), e = time(m.group(2));
            StringBuilder b = new StringBuilder();
            int j = i + 1;
            for (; j < ls.length && !ls[j].trim().isEmpty(); j++) {
                if (TIME.matcher(ls[j]).find()) break;
                b.append(b.length() == 0 ? "" : " ").append(ls[j].trim());
            }
            i = j - 1;
            String x = clean(b.toString());
            if (s >= 0 && e > s && !x.isEmpty()) out.add(new Cue(s, e, x));
        }
        return out;
    }

    private static List<Cue> parseAss(String t) {
        List<Cue> out = new ArrayList<>();
        int iStart = 1, iEnd = 2, iText = 9, fields = 10;
        boolean events = false;
        for (String line : t.split("\n")) {
            String l = line.trim();
            if (l.startsWith("[")) { events = l.equalsIgnoreCase("[Events]"); continue; }
            if (!events) continue;
            if (l.regionMatches(true, 0, "Format:", 0, 7)) {
                String[] f = l.substring(7).split(",");
                fields = f.length;
                for (int k = 0; k < f.length; k++) {
                    String n = f[k].trim().toLowerCase(Locale.ROOT);
                    if (n.equals("start")) iStart = k;
                    else if (n.equals("end")) iEnd = k;
                    else if (n.equals("text")) iText = k;
                }
                continue;
            }
            if (!l.regionMatches(true, 0, "Dialogue:", 0, 9)) continue;
            String[] p = l.substring(9).split(",", fields);
            if (p.length <= Math.max(iText, Math.max(iStart, iEnd))) continue;
            long s = time(p[iStart].trim()), e = time(p[iEnd].trim());
            String x = p[iText].replaceAll("\\{[^}]*}", "").replace("\\N", " ").replace("\\n", " ").replace("\\h", " ");
            x = clean(x);
            if (s >= 0 && e > s && !x.isEmpty()) out.add(new Cue(s, e, x));
        }
        List<Cue> one = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (Cue q : out) if (seen.add(q.start + "|" + q.end + "|" + q.text)) one.add(q);
        return one;
    }

    /** "01:02:03,456", "02:03.456", "0:02:03.45" → ms; -1 khi không đọc được. */
    static long time(String s) {
        try {
            String[] p = s.trim().split(":");
            String last = p[p.length - 1];
            int dot = Math.max(last.indexOf(','), last.indexOf('.'));
            long sec = Long.parseLong(dot < 0 ? last : last.substring(0, dot));
            long ms = 0;
            if (dot >= 0) {
                String f = last.substring(dot + 1);
                if (f.length() > 3) f = f.substring(0, 3);
                ms = Long.parseLong(f);
                for (int k = f.length(); k < 3; k++) ms *= 10;
            }
            long min = p.length >= 2 ? Long.parseLong(p[p.length - 2].trim()) : 0;
            long h = p.length >= 3 ? Long.parseLong(p[p.length - 3].trim()) : 0;
            return ((h * 60 + min) * 60 + sec) * 1000 + ms;
        } catch (Exception e) {
            return -1;
        }
    }

    private static String clean(String s) {
        return s.replaceAll("<[^>]{0,200}>", "").replaceAll("\\{\\\\[^}]*}", "").replace("&nbsp;", " ")
                .replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">").replaceAll("\\s+", " ").trim();
    }

    public static String srtTime(long ms) {
        ms = Math.max(0, ms);
        return String.format(Locale.ROOT, "%02d:%02d:%02d,%03d", ms / 3_600_000, ms / 60_000 % 60, ms / 1000 % 60, ms % 1000);
    }
}
