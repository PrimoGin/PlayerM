package app.playerm.subai;

import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;
import java.util.function.BooleanSupplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Dịch bằng Gemini với khoá AI Studio của Sơn (chuyển từ readerPM Gemini.java). Dùng chuỗi mô hình miễn phí
 * ({@link #PLAN}): mỗi lần một lời gọi, giãn cách theo hạn mức phút, đếm lượt theo từng mô hình theo ngày giờ
 * Thái Bình Dương; mô hình hết lượt thì dùng mô hình kế. Trạng thái lưu ở &lt;dữ liệu&gt;/gemini.json.
 * Khoá do PlayerM gửi sang mỗi phiên (PlayerM giữ khoá mã hoá DPAPI).
 */
public final class Gemini implements Mt {

    private static final String API = "https://generativelanguage.googleapis.com/v1beta/";

    private static final Object[][] PLAN = {
            {"3 5 flash lite", 15, 500},
            {"3 1 flash lite", 15, 500},
            {"3 8 flash", 5, 20},
            {"3 6 flash", 5, 20},
            {"3 flash", 5, 20},
            {"4 hydrogen", 5, 20},
            {"2 5 flash lite", 10, 20},
    };

    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(20)).build();
    private static final Object TURN = new Object();
    private static long lastCall;

    private static File stateFile;

    static void init(File dataDir) { stateFile = new File(dataDir, "gemini.json"); }

    private final String key;

    public Gemini(String key) { this.key = key == null ? "" : key.trim(); }

    @Override public int batch() { return 50; }

    @Override public String name() { return "Gemini"; }

    // ------------------------------------------------------------------ trạng thái (file)

    private static synchronized Map<String, Object> state() {
        try {
            if (stateFile != null && stateFile.isFile())
                return Json.obj(Files.readString(stateFile.toPath(), StandardCharsets.UTF_8));
        } catch (Exception ignored) { }
        return new LinkedHashMap<>();
    }

    private static synchronized void save(Map<String, Object> s) {
        try { if (stateFile != null) Files.writeString(stateFile.toPath(), Json.write(s), StandardCharsets.UTF_8); }
        catch (Exception ignored) { }
    }

    /** Chuỗi mô hình đã tìm cho khoá này (rỗng khi chưa tìm hoặc đã đổi khoá). */
    private List<Map<String, Object>> chain() {
        Map<String, Object> s = state();
        List<Map<String, Object>> out = new ArrayList<>();
        if (!keyTag().equals(Json.str(s, "key", ""))) return out;
        for (Object o : Json.list(s, "chain")) if (o instanceof Map) out.add(cast(o));
        return out;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> cast(Object o) { return (Map<String, Object>) o; }

    /** Đánh dấu khoá (4 ký tự cuối) để biết khi Sơn đổi khoá. */
    private String keyTag() { return key.length() < 8 ? key : key.substring(key.length() - 4); }

    private static String day() {
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT);
        f.setTimeZone(TimeZone.getTimeZone("America/Los_Angeles"));
        return f.format(new Date());
    }

    private static int used(Map<String, Object> s, String id) {
        return day().equals(Json.str(s, "day", "")) ? (int) Json.num(Json.map(s, "n"), id, 0) : 0;
    }

    private static int left(Map<String, Object> s, Map<String, Object> m) {
        String id = Json.str(m, "id", "");
        if (day().equals(Json.str(Json.map(s, "out"), id, ""))) return 0;
        return (int) Math.max(0, Json.num(m, "rpd", 20) - used(s, id));
    }

    private static synchronized void count(String id) {
        Map<String, Object> s = state();
        String d = day();
        if (!d.equals(Json.str(s, "day", ""))) {
            s.put("day", d);
            s.put("n", new LinkedHashMap<String, Object>());
        }
        Map<String, Object> n = Json.map(s, "n");
        if (n == null) { n = new LinkedHashMap<>(); s.put("n", n); }
        n.put(id, Json.num(n, id, 0) + 1);
        save(s);
    }

    private static synchronized void markOut(String id) {
        Map<String, Object> s = state();
        Map<String, Object> o = Json.map(s, "out");
        if (o == null) { o = new LinkedHashMap<>(); s.put("out", o); }
        o.put(id, day());
        save(s);
    }

    /** "Hôm nay 3.5 Flash Lite 12/500 · …" cho trang cài đặt. */
    public String usage() {
        List<Map<String, Object>> ch = chain();
        if (ch.isEmpty()) return "Chưa thử khoá";
        Map<String, Object> s = state();
        StringBuilder b = new StringBuilder("Hôm nay ");
        for (int i = 0; i < ch.size(); i++) {
            Map<String, Object> m = ch.get(i);
            if (i > 0) b.append(" · ");
            b.append(Json.str(m, "label", "")).append(' ').append(used(s, Json.str(m, "id", ""))).append('/').append(Json.num(m, "rpd", 0));
            if (left(s, m) == 0) b.append(" (hết)");
        }
        return b.toString();
    }

    static String core(String name) {
        String n = name.toLowerCase(Locale.ROOT);
        if (n.startsWith("models/")) n = n.substring(7);
        n = n.replaceAll("[^a-z0-9]+", " ").trim();
        if (!n.startsWith("gemini ")) return "";
        n = n.substring(7);
        String prev;
        do {
            prev = n;
            n = n.replaceAll("\\s+(preview|latest|exp|experimental|stable|\\d{2,4})$", "").trim();
        } while (!n.equals(prev));
        return n;
    }

    /** Hỏi Google các mô hình khoá dùng được, dựng chuỗi theo PLAN. Trả tên theo thứ tự. */
    public String pickModel() throws IOException {
        if (key.isEmpty()) throw new Refused("Chưa có khoá Gemini", false, true, 0);
        List<Object> ms = new ArrayList<>();
        String page = "";
        for (int round = 0; round < 10; round++) {
            HttpResponse<String> r = send(HttpRequest.newBuilder(URI.create(API + "models?pageSize=1000"
                    + (page.isEmpty() ? "" : "&pageToken=" + page))).header("x-goog-api-key", key).GET().build());
            if (r.statusCode() / 100 != 2) throw refused(r.statusCode(), r.body(), r.headers().firstValue("Retry-After").orElse(null));
            Map<String, Object> j = Json.obj(r.body());
            ms.addAll(Json.list(j, "models"));
            page = Json.str(j, "nextPageToken", "");
            if (page.isEmpty()) break;
        }
        List<Object> chain = new ArrayList<>();
        StringBuilder names = new StringBuilder();
        for (Object[] want : PLAN) {
            String best = null, bestLabel = null;
            boolean bestPreview = true;
            for (Object o : ms) {
                if (!(o instanceof Map)) continue;
                Map<String, Object> m = cast(o);
                String id = Json.str(m, "name", "");
                String low = id.toLowerCase(Locale.ROOT);
                if (low.contains("tts") || low.contains("image") || low.contains("audio") || low.contains("live") || low.contains("embedding"))
                    continue;
                if (!Json.list(m, "supportedGenerationMethods").contains("generateContent")) continue;
                String disp = Json.str(m, "displayName", "");
                if (!want[0].equals(core(id)) && !want[0].equals(core("gemini " + disp.replaceFirst("(?i)^gemini\\s*", ""))))
                    continue;
                boolean preview = low.contains("preview") || low.contains("exp");
                if (best == null || (bestPreview && !preview)) {
                    best = id.startsWith("models/") ? id.substring(7) : id;
                    bestLabel = disp.isEmpty() ? best : disp;
                    bestPreview = preview;
                }
            }
            if (best == null) continue;
            chain.add(Json.of("id", best, "label", bestLabel, "rpm", want[1], "rpd", want[2]));
            if (names.length() > 0) names.append(" → ");
            names.append(bestLabel);
        }
        if (chain.isEmpty()) throw new IOException("Khoá này không dùng được mô hình Gemini Flash nào trong danh sách");
        synchronized (Gemini.class) {
            Map<String, Object> s = state();
            s.put("key", keyTag());
            s.put("chain", chain);
            save(s);
        }
        return names.toString();
    }

    // ------------------------------------------------------------------ dịch

    private volatile Names names = Names.NONE;

    @Override public void names(Names n) { names = n; }

    @Override
    public String[] translate(List<Item> context, List<String> lines, List<String> spoken, String target, BooleanSupplier stop)
            throws IOException {
        if (key.isEmpty()) throw new Refused("Chưa có khoá Gemini", false, true, 0);
        if (chain().isEmpty()) pickModel();
        String body = request(context, lines, target, names);
        boolean picked = false;
        synchronized (TURN) {
            while (true) {
                if (stop.getAsBoolean()) throw new IOException("Đã dừng");
                Map<String, Object> s = state();
                Map<String, Object> use = null;
                for (Map<String, Object> m : chain()) if (left(s, m) > 0) { use = m; break; }
                if (use == null) throw new Refused("Đã hết lượt gọi Gemini hôm nay (mọi mô hình)", true, false, 0);
                long gap = 60_000L / Math.max(1, Json.num(use, "rpm", 5)) + 300;
                long wait = lastCall + gap - System.currentTimeMillis();
                if (wait > 0) {
                    // tua thì bỏ lúc đang chờ lượt; lời gọi đã gửi thì để xong, vì mỗi lần gọi tốn một lượt trong ngày
                    Net.sleep(wait, stop);
                }
                lastCall = System.currentTimeMillis();
                String id = Json.str(use, "id", "");
                String out;
                try {
                    out = call(id, body);
                } catch (Refused e) {
                    if (e.daily) { markOut(id); continue; }
                    throw e;
                }
                if (out != null) return parse(out, lines.size());
                markOut(id);
                if (picked) continue;
                picked = true;
                pickModel();
            }
        }
    }

    private String call(String model, String body) throws IOException {
        count(model);
        HttpResponse<String> r = send(HttpRequest.newBuilder(URI.create(API + "models/" + model + ":generateContent"))
                .timeout(Duration.ofSeconds(90))
                .header("x-goog-api-key", key)
                .header("Content-Type", "application/json; charset=utf-8")
                .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8)).build());
        if (r.statusCode() == 404) return null;
        if (r.statusCode() / 100 != 2) throw refused(r.statusCode(), r.body(), r.headers().firstValue("Retry-After").orElse(null));
        try {
            Map<String, Object> j = Json.obj(r.body());
            List<Object> cand = Json.list(j, "candidates");
            Map<String, Object> first = cand.isEmpty() ? null : cast(cand.get(0));
            Map<String, Object> content = Json.map(first, "content");
            StringBuilder sb = new StringBuilder();
            for (Object p : Json.list(content, "parts")) {
                Map<String, Object> pm = cast(p);
                if (!Json.bool(pm, "thought", false)) sb.append(Json.str(pm, "text", ""));
            }
            if (sb.length() == 0) {
                String why = Json.str(first, "finishReason", "");
                throw new IOException("Gemini không trả bản dịch" + (why.isEmpty() ? "" : " (" + why + ")"));
            }
            return sb.toString();
        } catch (IOException e) {
            throw e;
        } catch (Exception e) {
            throw new IOException("Gemini trả dữ liệu lạ");
        }
    }

    private static HttpResponse<String> send(HttpRequest req) throws IOException {
        try {
            return HTTP.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (InterruptedException e) {
            throw new IOException("Đã dừng");
        }
    }

    /** Lời dặn chung cho mọi mô hình dịch qua mạng (Gemini, Groq). */
    static String system(String target) {
        String lang = "en".equals(target) ? "English" : "Vietnamese";
        return "You translate film subtitles into natural, spoken " + lang + ". "
                + "The input is JSON: \"context\" holds earlier lines with their translations (for reference only, "
                + "do not return them) and \"lines\" holds the lines to translate, each with an index i. "
                + "The lines come from automatic speech recognition and may contain mistakes or cut sentences: "
                + "use the context to guess what was meant. Keep each translation short like a subtitle, "
                + "keep names as they are"
                + ("vi".equals(target) ? ", and pick Vietnamese pronouns that fit the speakers when the context shows them" : "")
                + ". Return a JSON array with exactly one object {\"i\": index, \"t\": translation} for every input line, "
                + "in the same order, and nothing else." + Names.RULE;
    }

    /** Dữ liệu gửi đi: câu trước (ngữ cảnh) và câu cần dịch, dạng JSON. */
    static String input(List<Item> context, List<String> lines, Names names) {
        List<Object> ctx = new ArrayList<>();
        for (Item it : context) {
            Map<String, Object> o = Json.of("text", it.text);
            if (it.done != null) o.put("translation", it.done);
            ctx.add(o);
        }
        List<Object> ls = new ArrayList<>();
        for (int i = 0; i < lines.size(); i++) ls.add(Json.of("i", i, "text", lines.get(i)));
        Map<String, Object> in = Json.of("context", ctx, "lines", ls);
        List<Object> nm = names.list(lines);
        if (!nm.isEmpty()) in.put("names", nm);
        return Json.write(in);
    }

    private static String request(List<Item> context, List<String> lines, String target, Names names) {
        String sys = system(target);
        String in = input(context, lines, names);
        Map<String, Object> item = Json.of("type", "OBJECT",
                "properties", Json.of("i", Json.of("type", "INTEGER"), "t", Json.of("type", "STRING")),
                "required", List.of("i", "t"));
        Map<String, Object> gen = Json.of("temperature", 0.3, "responseMimeType", "application/json",
                "responseSchema", Json.of("type", "ARRAY", "items", item));
        return Json.write(Json.of(
                "systemInstruction", Json.of("parts", List.of(Json.of("text", sys))),
                "contents", List.of(Json.of("role", "user", "parts", List.of(Json.of("text", in)))),
                "generationConfig", gen));
    }

    static String[] parse(String out, int n) throws IOException {
        String[] res = new String[n];
        for (int i = 0; i < n; i++) res[i] = "";
        try {
            String s = out.trim();
            if (s.startsWith("```")) s = s.replaceAll("^```[a-zA-Z]*\\s*", "").replaceAll("\\s*```$", "");
            List<String> loose = new ArrayList<>();
            for (Object o : (List<?>) Json.parse(s)) {
                if (!(o instanceof Map)) continue;
                Map<String, Object> m = cast(o);
                String t = Json.str(m, "t", "").trim();
                int i = (int) Json.num(m, "i", -1);
                if (i >= 0 && i < n) res[i] = t; else loose.add(t);
            }
            if (!loose.isEmpty() && loose.size() == n) for (int i = 0; i < n; i++) if (res[i].isEmpty()) res[i] = loose.get(i);
            return res;
        } catch (Exception e) {
            throw new IOException("Gemini trả bản dịch không đọc được");
        }
    }

    private static Refused refused(int code, String body, String retryAfter) {
        String msg = "", status = "";
        try {
            Map<String, Object> e = Json.map(Json.obj(body), "error");
            msg = Json.str(e, "message", "");
            status = Json.str(e, "status", "");
        } catch (Exception ignored) { }
        String low = (msg + " " + body).toLowerCase(Locale.ROOT);
        long retry = 0;
        try { if (retryAfter != null) retry = Long.parseLong(retryAfter.trim()) * 1000; } catch (Exception ignored) { }
        Matcher m = Pattern.compile("retry in ([0-9.]+)s").matcher(low);
        if (retry == 0 && m.find()) retry = (long) (Double.parseDouble(m.group(1)) * 1000);
        if (code == 400 && (low.contains("api key not valid") || low.contains("api_key_invalid")))
            return new Refused("Khoá Gemini không đúng", false, true, 0);
        if (code == 401 || code == 403)
            return new Refused("Google từ chối khoá Gemini (" + code + ")" + (msg.isEmpty() ? "" : ": " + msg), false, true, 0);
        if (code == 429 || "RESOURCE_EXHAUSTED".equals(status)) {
            boolean daily = low.contains("perday") || low.contains("per day") || low.contains("requests_per_day")
                    || low.contains("daily") || low.matches("(?s).*limit:\\s*0\\b.*");
            return new Refused(daily ? "Đã hết lượt gọi Gemini hôm nay" : "Gemini đang giới hạn tốc độ, chờ chút",
                    daily, false, retry > 0 ? retry : 30_000);
        }
        return new Refused("Gemini báo lỗi " + code + (msg.isEmpty() ? "" : ": " + msg), false, false, 15_000);
    }
}
