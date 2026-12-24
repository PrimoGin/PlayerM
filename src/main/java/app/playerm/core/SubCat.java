package app.playerm.core;

import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Tìm phụ đề trên SubtitleCat (theo readerPM SubCat.java, tự đọc HTML thay cho thư viện jsoup). Các hàm chạy chặn. */
public final class SubCat {
    private SubCat() { }

    /** Đổi được để thử với trang giả. */
    public static String host = System.getProperty("playerm.subcat", "https://www.subtitlecat.com");

    public static final class Result {
        public final String title, url, info;
        Result(String t, String u, String i) { title = t; url = u; info = i; }
    }

    public static final class Lang {
        public final String code, label, url;
        Lang(String c, String l, String u) { code = c; label = l; url = u; }
        public boolean vi() { return code.equalsIgnoreCase("vi"); }
    }

    private static final HttpClient HTTP = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NORMAL).connectTimeout(Duration.ofSeconds(15)).build();
    private static final Pattern LINK = Pattern.compile("<a\\b[^>]*?\\bhref\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)')[^>]*>(.*?)</a>", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern FROM = Pattern.compile("translated from ([A-Za-z ()]+?)\\)");
    private static final Pattern DOWNLOADS = Pattern.compile("(\\d+) downloads"), LANGS = Pattern.compile("(\\d+) languages");
    private static final Pattern CODE = Pattern.compile("-([A-Za-z]{2,3}(?:-[A-Za-z]{2,4})?)\\.srt$");
    private static final List<String> ORDER = List.of("vi", "en", "zh-cn", "zh", "zh-tw", "ja", "ko", "th");

    private static byte[] get(String url) throws IOException {
        HttpRequest r = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(30))
                .header("User-Agent", Hls.UA).header("Referer", host + "/").GET().build();
        try {
            HttpResponse<byte[]> x = HTTP.send(r, HttpResponse.BodyHandlers.ofByteArray());
            if (x.statusCode() == 403 || x.statusCode() == 429 || x.statusCode() == 503)
                throw new IOException("SubtitleCat đang chặn hoặc quá tải (lỗi " + x.statusCode() + "), thử lại sau");
            if (x.statusCode() / 100 != 2) throw new IOException("SubtitleCat trả lỗi " + x.statusCode());
            if (x.body().length > 10 * 1024 * 1024) throw new IOException("file quá lớn, không phải phụ đề");
            return x.body();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Đã dừng");
        } catch (java.net.http.HttpTimeoutException e) {
            throw new IOException("SubtitleCat trả lời quá lâu");
        } catch (java.net.ConnectException e) {
            throw new IOException("không nối được SubtitleCat");
        }
    }

    private static String page(String url) throws IOException { return new String(get(url), StandardCharsets.UTF_8); }

    public static List<Result> search(String query) throws IOException {
        return results(page(host + "/index.php?search=" + URLEncoder.encode(query.trim(), StandardCharsets.UTF_8)));
    }

    static List<Result> results(String html) {
        List<Result> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        Matcher m = LINK.matcher(html);
        while (m.find()) {
            String href = unescape(m.group(1) != null ? m.group(1) : m.group(2));
            String low = href.toLowerCase(Locale.ROOT);
            if (!low.endsWith(".html") || !(low.startsWith("subs/") || low.contains("/subs/"))) continue;
            String url = abs(href), title = text(m.group(3));
            if (title.isEmpty() || !seen.add(url)) continue;
            int a = html.lastIndexOf("<tr", m.start()), b = html.indexOf("</tr>", m.end());
            String row = a >= 0 && b > a && b - a < 6000 ? text(html.substring(a, b)) : "";
            List<String> info = new ArrayList<>();
            Matcher x = FROM.matcher(row);
            if (x.find()) info.add("dịch từ " + language(x.group(1).trim()));
            x = DOWNLOADS.matcher(row);
            if (x.find()) info.add(x.group(1) + " lượt tải");
            x = LANGS.matcher(row);
            if (x.find()) info.add(x.group(1) + " ngôn ngữ");
            out.add(new Result(title, url, String.join(" · ", info)));
        }
        return out;
    }

    /** Các tiếng có sẵn file .srt trên trang của một bản phụ đề; Việt, Anh, Trung, Nhật trước. */
    public static List<Lang> languages(String pageUrl) throws IOException { return langs(page(pageUrl)); }

    static List<Lang> langs(String html) {
        List<Lang> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        Matcher m = LINK.matcher(html);
        while (m.find()) {
            String href = unescape(m.group(1) != null ? m.group(1) : m.group(2));
            if (!href.toLowerCase(Locale.ROOT).endsWith(".srt")) continue;
            Matcher c = CODE.matcher(href);
            String code = c.find() ? c.group(1) : "?";
            if (seen.add(code.toLowerCase(Locale.ROOT))) out.add(new Lang(code, label(code), abs(href)));
        }
        out.sort((x, y) -> Integer.compare(rank(x.code), rank(y.code)));
        return out;
    }

    private static int rank(String code) {
        int i = ORDER.indexOf(code.toLowerCase(Locale.ROOT));
        return i < 0 ? ORDER.size() : i;
    }

    static String label(String code) {
        switch (code.toLowerCase(Locale.ROOT)) {
            case "?": return "Bản gốc";
            case "zh": case "zh-cn": return "Tiếng Trung (giản thể)";
            case "zh-tw": return "Tiếng Trung (phồn thể)";
            default:
                Locale vi = Locale.forLanguageTag("vi");
                String n = Locale.forLanguageTag(code).getDisplayLanguage(vi);
                return n.isEmpty() || n.equalsIgnoreCase(code) ? code : n;
        }
    }

    private static String language(String english) {
        for (String c : Locale.getISOLanguages()) {
            Locale l = Locale.forLanguageTag(c);
            if (l.getDisplayLanguage(Locale.ENGLISH).equalsIgnoreCase(english)) return l.getDisplayLanguage(Locale.forLanguageTag("vi")).toLowerCase(Locale.ROOT);
        }
        return english;
    }

    /** Tải bản [l] về [dir], tên file theo mã, không có tên phim. */
    public static File download(Lang l, File dir) throws IOException {
        byte[] d = get(l.url);
        String head = new String(d, 0, Math.min(400, d.length), StandardCharsets.UTF_8).trim();
        if (head.startsWith("<")) throw new IOException("SubtitleCat không trả file phụ đề, thử tiếng khác");
        if (!new String(d, StandardCharsets.UTF_8).contains("-->")) throw new IOException("file tải về không phải phụ đề");
        dir.mkdirs();
        File f = new File(dir, "subtitlecat-" + Integer.toHexString(l.url.hashCode()) + "." + l.code.replaceAll("[^A-Za-z0-9-]", "x") + ".srt");
        Files.write(f.toPath(), d);
        return f;
    }

    private static final Pattern ID = Pattern.compile("(?i)(?<![A-Za-z0-9])([A-Z]{2,6})-?(\\d{3,5})(?![A-Za-z0-9])");
    private static final Pattern JUNK = Pattern.compile("(?i)\\b(19\\d\\d|20\\d\\d|480p|576p|720p|1080p|1440p|2160p|4k|uhd|web|web-?dl|web-?rip|blu-?ray|bd-?rip|br-?rip|hdtv|hd-?rip|dvd-?rip|x26[45]|h\\.?26[45]|hevc|av1|10bit|aac|ac3|dts|remux|proper|repack|vietsub|thuyết minh|lồng tiếng)\\b.*$");

    /** Đoán chữ để tìm từ tên file: mã phim nếu có, không thì tên trước năm / độ nét; phim bộ giữ S01E02. */
    public static String guess(String name) {
        String n = name.replaceAll("\\.[A-Za-z0-9]{2,4}$", "").replaceAll("^\\s*[\\[(][^\\])]{1,40}[\\])]\\s*", "").replaceAll("[._]+", " ").trim();
        Matcher m = ID.matcher(n);
        if (m.find() && !m.group(1).matches("(?i)x|h|dts|aac|ep|web")) return m.group(1).toUpperCase(Locale.ROOT) + "-" + m.group(2);
        Matcher ep = Pattern.compile("(?i)\\bS\\d{1,2}\\s?E\\d{1,3}\\b").matcher(n);
        if (ep.find() && ep.start() > 1) return n.substring(0, ep.end()).replaceAll("\\s+", " ").trim();
        String cut = JUNK.matcher(n).replaceFirst("").replaceAll("[\\[(]\\s*$", "").replaceAll("\\s+", " ").trim();
        return cut.length() >= 2 ? cut : n;
    }

    /** Link đủ, các chữ lạ (dấu cách, ngoặc vuông, chữ có dấu) thành %XX, phần đã là %XX giữ nguyên. */
    static String abs(String href) {
        String u = href.startsWith("http://") || href.startsWith("https://") ? href : host + (href.startsWith("/") ? "" : "/") + href;
        StringBuilder b = new StringBuilder();
        byte[] d = u.getBytes(StandardCharsets.UTF_8);
        for (int i = 0; i < d.length; i++) {
            int c = d[i] & 255;
            boolean hex = c == '%' && i + 2 < d.length && Character.digit(d[i + 1], 16) >= 0 && Character.digit(d[i + 2], 16) >= 0;
            if (hex || c > 32 && c < 127 && "\"<>[]\\^`{|}%#".indexOf(c) < 0) b.append((char) c);
            else b.append(String.format("%%%02X", c));
        }
        return b.toString();
    }

    private static String text(String html) { return unescape(html.replaceAll("(?s)<[^>]*>", " ")).replaceAll("\\s+", " ").trim(); }

    private static String unescape(String s) {
        if (s.indexOf('&') < 0) return s;
        Matcher m = Pattern.compile("&#(x?)([0-9a-fA-F]{1,6});").matcher(s);
        StringBuilder b = new StringBuilder();
        while (m.find()) {
            int c;
            try { c = Integer.parseInt(m.group(2), m.group(1).isEmpty() ? 10 : 16); } catch (NumberFormatException e) { c = ' '; }
            m.appendReplacement(b, Matcher.quoteReplacement(Character.isValidCodePoint(c) ? new String(Character.toChars(c)) : " "));
        }
        m.appendTail(b);
        return b.toString().replace("&nbsp;", " ").replace("&quot;", "\"").replace("&apos;", "'").replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&");
    }
}
