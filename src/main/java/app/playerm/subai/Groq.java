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
 * Dịch bằng Groq (chuyển từ readerPM Groq.java, Sơn 20/12): API chuẩn OpenAI, khoá miễn phí của Sơn do PlayerM gửi
 * theo phiên. Mô hình mặc định openai/gpt-oss-120b. Free tier ~30 lần/phút: giãn 2,5 giây. Hết lượt trong ngày thì
 * ghi vào &lt;dữ liệu&gt;/groq.json để không gọi nữa tới hôm sau (giờ UTC).
 */
public final class Groq implements Mt {

    static final String API = "https://api.groq.com/openai/v1/chat/completions";
    public static final String DEFAULT_MODEL = "openai/gpt-oss-120b";
    private static final long GAP_MS = 2_500;
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).build();
    private static final Object TURN = new Object();
    private static long lastCall;
    private static File stateFile;

    static void init(File dataDir) { stateFile = new File(dataDir, "groq.json"); }

    private final String key, model;

    public Groq(String key, String model) {
        this.key = key == null ? "" : key.trim();
        this.model = model == null || model.trim().isEmpty() ? DEFAULT_MODEL : model.trim();
    }

    @Override public int batch() { return 30; }

    @Override public String name() { return "Groq · " + model; }

    // ------------------------------------------------------------------ đếm lượt

    private static String day() {
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT);
        f.setTimeZone(TimeZone.getTimeZone("UTC"));
        return f.format(new Date());
    }

    private static synchronized Map<String, Object> state() {
        try {
            if (stateFile != null && stateFile.isFile()) return Json.obj(Files.readString(stateFile.toPath(), StandardCharsets.UTF_8));
        } catch (Exception ignored) { }
        return new LinkedHashMap<>();
    }

    private static synchronized void put(String k, Object v) {
        Map<String, Object> s = state();
        s.put(k, v);
        try { if (stateFile != null) Files.writeString(stateFile.toPath(), Json.write(s), StandardCharsets.UTF_8); }
        catch (Exception ignored) { }
    }

    public static boolean outToday() { return day().equals(Json.str(state(), "out", "")); }

    public static int usedToday() {
        Map<String, Object> s = state();
        return day().equals(Json.str(s, "usedDay", "")) ? (int) Json.num(s, "used", 0) : 0;
    }

    private static synchronized void count() {
        int n = usedToday();
        put("usedDay", day());
        put("used", n + 1);
    }

    public String usage() { return "Groq hôm nay: " + usedToday() + " lần" + (outToday() ? " (hết lượt)" : ""); }

    // ------------------------------------------------------------------ dịch

    private volatile Names names = Names.NONE;

    @Override public void names(Names n) { names = n; }

    @Override
    public String[] translate(List<Item> context, List<String> lines, List<String> spoken, String target, BooleanSupplier stop)
            throws IOException {
        if (key.isEmpty()) throw new Refused("Chưa có khoá Groq", false, true, 0);
        if (outToday()) throw new Refused("Đã hết lượt gọi Groq hôm nay", true, false, 0);
        Map<String, Object> body = Json.of("model", model, "temperature", 0.2,
                "messages", List.of(
                        Json.of("role", "system", "content", Gemini.system(target)
                                + " Wrap the array as {\"items\": [...]} so the reply is one JSON object."),
                        Json.of("role", "user", "content", Gemini.input(context, lines, names))),
                "response_format", Json.of("type", "json_object"));
        // gpt-oss và các mô hình "nghĩ": nghĩ ít nhất có thể
        if (model.contains("gpt-oss")) body.put("reasoning_effort", "low");
        else if (model.contains("qwen3")) body.put("reasoning_effort", "none");
        synchronized (TURN) {
            long wait = lastCall + GAP_MS - System.currentTimeMillis();
            if (wait > 0) {
                Net.sleep(wait, stop);
            }
            if (stop.getAsBoolean()) throw new IOException("Đã dừng");
            lastCall = System.currentTimeMillis();
            String out;
            try {
                out = post(body, stop);
            } catch (Refused e) {
                // vài mô hình không nhận response_format hay reasoning_effort: gửi lại một lần không có chúng
                String m = e.getMessage() == null ? "" : e.getMessage().toLowerCase(Locale.ROOT);
                if (!e.daily && !e.badKey && (m.contains("response_format") || m.contains("json") || m.contains("reasoning"))) {
                    body.remove("response_format");
                    body.remove("reasoning_effort");
                    out = post(body, stop);
                } else throw e;
            }
            return parse(out, lines.size());
        }
    }

    private String post(Map<String, Object> body, BooleanSupplier stop) throws IOException {
        count();
        try {
            HttpResponse<String> r = Net.send(HTTP, HttpRequest.newBuilder(URI.create(API)).timeout(Duration.ofSeconds(90))
                    .header("Authorization", "Bearer " + key).header("Content-Type", "application/json; charset=utf-8")
                    .POST(HttpRequest.BodyPublishers.ofString(Json.write(body), StandardCharsets.UTF_8)).build(),
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8), stop);
            if (r.statusCode() / 100 != 2) throw refused(r.statusCode(), r.body(), r.headers().firstValue("Retry-After").orElse(null));
            List<Object> ch = Json.list(Json.obj(r.body()), "choices");
            if (ch.isEmpty()) throw new IOException("Groq không trả bản dịch");
            @SuppressWarnings("unchecked") Map<String, Object> first = (Map<String, Object>) ch.get(0);
            String text = Json.str(Json.map(first, "message"), "content", "");
            if (text.isEmpty()) throw new IOException("Groq không trả bản dịch");
            return text;
        } catch (InterruptedException e) {
            throw new IOException("Đã dừng");
        }
    }

    /** {"items": [...]} (đã dặn), mảng trần, hoặc mảng nằm dưới khoá khác. */
    @SuppressWarnings("unchecked")
    private static String[] parse(String out, int n) throws IOException {
        String s = out.trim();
        if (s.startsWith("```")) s = s.replaceAll("^```[a-zA-Z]*\\s*", "").replaceAll("\\s*```$", "");
        try {
            if (s.startsWith("{")) {
                Map<String, Object> o = Json.obj(s);
                Object a = o.get("items");
                if (!(a instanceof List)) for (Object v : o.values()) if (v instanceof List) { a = v; break; }
                if (a instanceof List) return Gemini.parse(Json.write(a), n);
            }
        } catch (Exception ignored) { }
        return Gemini.parse(s, n);
    }

    private static Refused refused(int code, String body, String retryAfter) {
        String msg = "";
        try { msg = Json.str(Json.map(Json.obj(body), "error"), "message", ""); } catch (Exception ignored) { }
        String low = (msg + " " + body).toLowerCase(Locale.ROOT);
        long retry = 0;
        try { if (retryAfter != null) retry = (long) (Double.parseDouble(retryAfter.trim()) * 1000); } catch (Exception ignored) { }
        Matcher m = Pattern.compile("try again in (?:(\\d+)m)?([0-9.]+)s").matcher(low);
        if (retry == 0 && m.find())
            retry = (m.group(1) != null ? Long.parseLong(m.group(1)) * 60_000 : 0) + (long) (Double.parseDouble(m.group(2)) * 1000);
        if (code == 401 || code == 403)
            return new Refused("Groq từ chối khoá (" + code + ")" + (msg.isEmpty() ? "" : ": " + msg), false, true, 0);
        if (code == 429) {
            boolean daily = low.contains("per day") || low.contains("(rpd)") || low.contains("(tpd)") || retry > 15 * 60_000;
            if (daily) put("out", day());
            return new Refused(daily ? "Đã hết lượt gọi Groq hôm nay" : "Groq đang giới hạn tốc độ, chờ chút",
                    daily, false, retry > 0 ? retry : 20_000);
        }
        return new Refused("Groq báo lỗi " + code + (msg.isEmpty() ? "" : ": " + msg), false, false, 15_000);
    }

    /** Thử khoá: trả danh sách mô hình chat Groq cho dùng. */
    public static List<String> models(String key) throws IOException {
        try {
            HttpResponse<String> r = HTTP.send(HttpRequest.newBuilder(URI.create("https://api.groq.com/openai/v1/models"))
                    .timeout(Duration.ofSeconds(20)).header("Authorization", "Bearer " + key).GET().build(),
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (r.statusCode() / 100 != 2) throw refused(r.statusCode(), r.body(), null);
            List<String> out = new java.util.ArrayList<>();
            for (Object o : Json.list(Json.obj(r.body()), "data")) {
                @SuppressWarnings("unchecked") Map<String, Object> m = (Map<String, Object>) o;
                String id = Json.str(m, "id", "");
                String low = id.toLowerCase(Locale.ROOT);
                if (low.contains("whisper") || low.contains("tts") || low.contains("guard") || low.contains("orpheus")) continue;
                out.add(id);
            }
            java.util.Collections.sort(out);
            return out;
        } catch (InterruptedException e) {
            throw new IOException("Đã dừng");
        }
    }
}
