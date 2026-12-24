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
 * Thái Bình Dương; mô hình hết lượt, quá tải hay trả thiếu câu thì mô hình kế dịch thay (HANDOFF mục 47, 48). Trạng thái lưu ở &lt;dữ liệu&gt;/gemini.json.
 * Khoá do PlayerM gửi sang mỗi phiên (PlayerM giữ khoá mã hoá DPAPI).
 */
public final class Gemini implements Mt {

    /** Đổi được để thử với máy chủ giả. */
    static String api = "https://generativelanguage.googleapis.com/v1beta/";

    /**
     * Mô hình miễn phí (lượt/phút, lượt/ngày) theo thứ tự cho đoạn dài: bản dịch hay nhất trước. Thứ tự và hạn mức đo ở
     * readerPM ngày 24/12/2026 (HANDOFF mục 47b). Tên khớp với danh sách Google trả, không viết chết id.
     */
    private static final Object[][] PLAN = {
            {"4 hydrogen", 5, 20},
            {"3 flash", 5, 20},
            {"helium", 5, 20},
            {"3 8 flash", 5, 20},
            {"3 1 flash lite", 15, 500},
            {"3 5 flash lite", 15, 500},
            {"gemma 4 31b", 30, 14_400},
            {"gemma 4 26b", 30, 14_400},
            {"3 6 flash", 5, 20},
            {"2 5 flash lite", 10, 20},
    };

    /** Tăng khi PLAN đổi: chuỗi đã lưu của bản cũ thì hỏi lại Google. */
    private static final int PLAN_V = 3;
    /** Từ chừng này câu thì đáng dùng một trong 20 lượt mỗi ngày của mô hình mạnh; ít hơn thì để bản Lite. */
    private static final int STRONG_LINES = 20;
    /** Gemma chỉ nhận 16.000 token mỗi phút; giữ dưới một chút. */
    private static final long GEMMA_TPM = 14_000;
    /** Một đoạn đổi mô hình nhiều nhất chừng này lần rồi báo lỗi. */
    private static final int MOVES = 4;
    static long quickMs = 40_000, slowMs = 90_000;
    static long gapScale = 100; // phần trăm, để bài thử chạy nhanh

    /** Mô hình đang quá tải hoặc không trả bản dịch: để yên tới lúc này. */
    private static final Map<String, Long> COOL = new java.util.concurrent.ConcurrentHashMap<>();
    /** Mô hình không nhận phần "nghĩ" / phần khuôn JSON (báo lỗi 400): gửi không kèm phần đó từ lần sau. */
    private static final java.util.Set<String> NO_THINK = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private static final java.util.Set<String> NO_SCHEMA = java.util.concurrent.ConcurrentHashMap.newKeySet();
    /** Lần gọi gần nhất của từng mô hình: nhịp mỗi phút tính riêng, đổi mô hình thì khỏi chờ nhịp của mô hình cũ. */
    private static final Map<String, Long> LAST = new java.util.concurrent.ConcurrentHashMap<>();

    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(20)).build();
    private static final Object TURN = new Object();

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

    /** Google quá tải thì lượt đó không tính vào hạn mức ngày. */
    private static synchronized void uncount(String id) {
        Map<String, Object> s = state();
        Map<String, Object> n = Json.map(s, "n");
        if (n == null || Json.num(n, id, 0) <= 0) return;
        n.put(id, Json.num(n, id, 0) - 1);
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
        StringBuilder b = new StringBuilder(lastLabel.isEmpty() ? "Hôm nay " : "Đang dùng " + lastLabel + ". Hôm nay ");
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
        if (n.startsWith("gemini ")) n = n.substring(7);
        else if (!n.startsWith("gemma ")) return "";
        String prev;
        do {
            prev = n;
            n = n.replaceAll("\\s+(preview|latest|exp|experimental|stable|\\d{2,4})$", "").trim();
        } while (!n.equals(prev));
        // "gemma 4 26b a4b it" -> "gemma 4 26b"
        if (n.startsWith("gemma ")) n = n.replaceAll("^(gemma \\S+ \\S+).*$", "$1");
        return n;
    }

    /** Hỏi Google các mô hình khoá dùng được, dựng chuỗi theo PLAN. Trả tên theo thứ tự. */
    public String pickModel() throws IOException {
        if (key.isEmpty()) throw new Refused("Chưa có khoá Gemini", false, true, 0);
        List<Object> ms = new ArrayList<>();
        String page = "";
        for (int round = 0; round < 10; round++) {
            HttpResponse<String> r = send(HttpRequest.newBuilder(URI.create(api + "models?pageSize=1000"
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
            s.put("plan_v", PLAN_V);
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
        else if (Json.num(state(), "plan_v", 0) != PLAN_V) {
            // bản mới có thêm mô hình: hỏi lại danh sách; hỏi không được thì tạm dùng chuỗi cũ
            try { pickModel(); } catch (Refused e) { if (e.badKey) throw e; } catch (IOException ignored) { }
        }
        return batch(context, lines, Langs.of(lines, spoken), target, stop);
    }

    private String[] batch(List<Item> context, List<String> lines, String src, String target, BooleanSupplier stop) throws IOException {
        String in = input(context, lines, names), sys = system(target, src);
        int n = lines.size();
        String[] keep = null; // câu đã có từ lần trả lời thiếu, để không mất khi đổi mô hình
        boolean picked = false;
        int moves = 0;
        synchronized (TURN) {
            while (true) {
                if (stop.getAsBoolean()) throw new Net.Stopped(keep);
                Map<String, Object> use = pick(n);
                if (use == null) {
                    if (keep != null) return keep;
                    throw new Refused("Đã hết lượt gọi Gemini hôm nay (mọi mô hình)", true, false, 0);
                }
                String id = Json.str(use, "id", "");
                long gap = 60_000L / Math.max(1, Json.num(use, "rpm", 5)) + 300;
                if (gemma(id)) gap = Math.max(gap, tokens(sys + in) * 2L * 60_000L / GEMMA_TPM); // trả về cũng cỡ gửi đi
                long wait = LAST.getOrDefault(id, 0L) + gap * gapScale / 100 - System.currentTimeMillis();
                // tua thì bỏ lúc đang chờ lượt; lời gọi đã gửi thì để xong, vì mỗi lần gọi tốn một lượt trong ngày
                if (wait > 0) Net.sleep(wait, stop);
                LAST.put(id, System.currentTimeMillis());
                String out;
                IOException why;
                long rest;
                try {
                    out = call(id, sys, in);
                    if (out == null) {
                        // mô hình không còn: hỏi lại danh sách, một lần
                        markOut(id);
                        if (!picked) { picked = true; pickModel(); }
                        continue;
                    }
                    String[] tr = parse(out, n);
                    keep = keep == null ? tr : merge(keep, tr);
                    int got = 0;
                    for (String t : keep) if (t != null && !t.isEmpty()) got++;
                    if (got * 2 >= n) { lastLabel = Json.str(use, "label", id); return keep; }
                    // mã 200 mà danh sách rỗng hay thiếu quá nửa: coi như hỏng, không thì mất câu dịch
                    why = new IOException("Gemini trả thiếu bản dịch");
                    rest = 10 * 60_000;
                    if (n < FEW) {
                        // chỉ còn vài câu hỏi lại: nhiều khi tại câu, không tại mô hình. Nghỉ ngắn, Session hỏi lại vài lần rồi thôi
                        COOL.put(id, System.currentTimeMillis() + 60_000);
                        return keep;
                    }
                } catch (Refused e) {
                    if (e.badKey) throw e;
                    if (e.daily) { markOut(id); continue; }
                    why = e;
                    rest = Math.max(e.busy ? 5 * 60_000 : 60_000, e.retryMs);
                } catch (Net.Stopped e) {
                    throw e;
                } catch (Blocked e) {
                    // Google chặn vì nội dung: mô hình khác của Google cũng vậy. Chia đôi để chỉ mất đúng câu bị chặn
                    Log.w("Gemini " + id + ": " + e.getMessage() + ", " + n + " câu");
                    if (n == 1) return new String[]{""};
                    int half = n / 2;
                    String[] a = batch(context, lines.subList(0, half), src, target, stop), b;
                    String[] all = java.util.Arrays.copyOf(a, n);
                    try {
                        b = batch(context, lines.subList(half, n), src, target, stop);
                    } catch (Net.Stopped x) {
                        if (x.done != null) System.arraycopy(x.done, 0, all, half, x.done.length);
                        throw new Net.Stopped(all);
                    }
                    System.arraycopy(b, 0, all, half, b.length);
                    return all;
                } catch (java.net.http.HttpTimeoutException | NoAnswer e) {
                    why = e instanceof NoAnswer ? e : new IOException("Gemini trả lời quá lâu");
                    rest = 10 * 60_000;
                }
                COOL.put(id, System.currentTimeMillis() + rest);
                Log.w("Gemini " + id + ": " + why.getMessage() + ", đổi mô hình");
                if (++moves > MOVES) {
                    if (keep != null) return keep; // còn hơn không: câu thiếu sẽ được hỏi lại
                    throw why;
                }
            }
        }
    }

    private static String[] merge(String[] a, String[] b) {
        String[] r = a.clone();
        for (int i = 0; i < r.length; i++) if ((r[i] == null || r[i].isEmpty()) && b[i] != null) r[i] = b[i];
        return r;
    }

    private static final int FEW = 4;
    private static final java.util.Set<String> BLOCKS = java.util.Set.of("SAFETY", "PROHIBITED_CONTENT", "BLOCKLIST", "RECITATION", "SPII", "OTHER");

    /** Google không dịch đoạn này vì nội dung. */
    private static final class Blocked extends IOException {
        Blocked(String why) { super("Google không dịch đoạn này (" + why + ")"); }
    }

    /** Mô hình trả lời mà không có bản dịch. */
    private static final class NoAnswer extends IOException {
        NoAnswer(String m) { super(m); }
    }

    private static boolean gemma(String id) { return id.toLowerCase(Locale.ROOT).contains("gemma"); }

    /** Thứ tự cho đoạn ngắn: Lite, rồi các bản 20 lượt mỗi ngày, Gemma sau cùng (20 đến 60 giây một lần gọi). */
    private static int small(String id) { return id.toLowerCase(Locale.ROOT).contains("lite") ? 0 : gemma(id) ? 2 : 1; }

    /** Mô hình cho đoạn [n] câu; mọi mô hình đều đang nghỉ thì lấy cái sắp hết nghỉ nhất; null = hết lượt cả. */
    private Map<String, Object> pick(int n) {
        Map<String, Object> s = state(), best = null, soon = null;
        long now = System.currentTimeMillis(), soonAt = Long.MAX_VALUE;
        for (Map<String, Object> m : chain()) {
            if (left(s, m) <= 0) continue;
            String id = Json.str(m, "id", "");
            long until = COOL.getOrDefault(id, 0L);
            if (until > now) {
                if (until < soonAt) { soonAt = until; soon = m; }
                continue;
            }
            if (n >= STRONG_LINES) return m;
            if (best == null || small(id) < small(Json.str(best, "id", ""))) best = m;
        }
        return best != null ? best : soon;
    }

    /** Mô hình dịch đoạn gần nhất, để hiện. */
    private static volatile String lastLabel = "";

    /** Ước lượng số token: chữ Trung, Nhật, Hàn mỗi chữ một; chữ khác ba chữ một. */
    static int tokens(String s) {
        int cjk = 0;
        for (int i = 0; i < s.length(); i++) if (s.charAt(i) >= 0x2E80) cjk++;
        return cjk + (s.length() - cjk) / 3;
    }

    /** null = mô hình không còn (404). Phần "nghĩ" hay khuôn JSON bị chê thì bỏ đúng phần đó, gửi lại một lần. */
    private String call(String model, String sys, String in) throws IOException {
        for (int again = 0; ; again++) {
            boolean think = !NO_THINK.contains(model), schema = !NO_SCHEMA.contains(model);
            try {
                return post(model, request(sys, in, think ? thinking(model) : null, schema));
            } catch (Refused e) {
                String m = e.code == 400 && e.getMessage() != null ? e.getMessage().toLowerCase(Locale.ROOT) : "";
                if (again < 2 && think && m.contains("thinking")) NO_THINK.add(model);
                else if (again < 2 && schema && (m.contains("schema") || m.contains("json mode") || m.contains("mime"))) NO_SCHEMA.add(model);
                else throw e;
            }
        }
    }

    /** Dịch phụ đề không cần nghĩ, nghĩ thì chậm: xin mức thấp nhất mà mô hình đó nhận. null = không gửi gì. */
    static Map<String, Object> thinking(String id) {
        String m = id.toLowerCase(Locale.ROOT);
        if (m.contains("gemini-2.")) return Json.of("thinkingBudget", 0);
        if (m.contains("gemma-4") || m.contains("helium")) return Json.of("thinkingLevel", "minimal");
        // 3.8 Flash và Gemini 4 không nhận "minimal"
        if (m.contains("gemini-3.8")) return Json.of("thinkingLevel", "low");
        if (m.contains("gemini-3")) return Json.of("thinkingLevel", "minimal");
        if (m.matches(".*gemini-[4-9].*")) return Json.of("thinkingLevel", "low");
        return null;
    }

    private String post(String model, String body) throws IOException {
        count(model);
        HttpResponse<String> r = send(HttpRequest.newBuilder(URI.create(api + "models/" + model + ":generateContent"))
                .timeout(Duration.ofMillis(gemma(model) ? slowMs : quickMs))
                .header("x-goog-api-key", key)
                .header("Content-Type", "application/json; charset=utf-8")
                .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8)).build());
        if (r.statusCode() >= 500) uncount(model);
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
                String why = Json.str(first, "finishReason", Json.str(Json.map(j, "promptFeedback"), "blockReason", ""));
                if (BLOCKS.contains(why)) throw new Blocked(why);
                throw new NoAnswer("Gemini không trả bản dịch" + (why.isEmpty() ? "" : " (" + why + ")"));
            }
            return sb.toString();
        } catch (IOException e) {
            throw e;
        } catch (Exception e) {
            throw new NoAnswer("Gemini trả dữ liệu lạ");
        }
    }

    private static HttpResponse<String> send(HttpRequest req) throws IOException {
        try {
            return HTTP.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (InterruptedException e) {
            throw new IOException("Đã dừng");
        }
    }

    /** Lời dặn chung cho mọi mô hình dịch qua mạng (Gemini, Groq). [src]: tiếng phim, để biết cách viết tên riêng. */
    static String system(String target, String src) {
        String lang = "en".equals(target) ? "English" : "Vietnamese";
        String how;
        if ("vi".equals(target) && ("zh".equals(src) || "yue".equals(src)))
            how = "write Chinese names of people, places, sects, martial arts moves and treasures in their Sino-Vietnamese "
                    + "(Hán-Việt) reading with capitals, e.g. 李逍遥 -> Lý Tiêu Dao, 峨眉派 -> phái Nga Mi, never in Pinyin; "
                    + "translate idioms and lines of poetry by their meaning (a well-known Hán-Việt idiom may stay as it is)";
        else if ("ja".equals(src))
            how = "write Japanese names in romaji (e.g. Tanaka Yuki), never translate their meaning, and leave out "
                    + "honorifics like -san or -chan unless they matter";
        else how = "keep names as they are";
        return "You translate film subtitles into natural, spoken " + lang + ". "
                + "The input is JSON: \"context\" holds earlier lines with their translations (for reference only, "
                + "do not return them) and \"lines\" holds the lines to translate, each with an index i. "
                + "The lines come from automatic speech recognition and may contain mistakes or cut sentences: "
                + "use the context to guess what was meant. Keep each translation short like a subtitle, "
                + how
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

    private static String request(String sys, String in, Map<String, Object> think, boolean schema) {
        Map<String, Object> gen = Json.of("temperature", 0.15);
        if (schema) {
            Map<String, Object> item = Json.of("type", "OBJECT",
                    "properties", Json.of("i", Json.of("type", "INTEGER"), "t", Json.of("type", "STRING")),
                    "required", List.of("i", "t"));
            gen.put("responseMimeType", "application/json");
            gen.put("responseSchema", Json.of("type", "ARRAY", "items", item));
        }
        if (think != null) gen.put("thinkingConfig", think);
        return Json.write(Json.of(
                "systemInstruction", Json.of("parts", List.of(Json.of("text", sys))),
                "contents", List.of(Json.of("role", "user", "parts", List.of(Json.of("text", in)))),
                "generationConfig", gen));
    }

    /** Câu nào mô hình không trả thì để null (Session hỏi lại), không phải "" (đã dịch, để trống). */
    static String[] parse(String out, int n) throws IOException {
        String[] res = new String[n];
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
            if (loose.size() == n) for (int i = 0; i < n; i++) if (res[i] == null) res[i] = loose.get(i);
            return res;
        } catch (Exception e) {
            String[] part = salvage(out, n);
            if (part != null) return part;
            throw new NoAnswer("Bản dịch trả về không đọc được");
        }
    }

    private static final Pattern PAIR = Pattern.compile("\\{\\s*\"i\"\\s*:\\s*(\\d+)\\s*,\\s*\"t\"\\s*:\\s*(\"(?:[^\"\\\\]|\\\\.)*\")");

    /** Câu trả lời bị cắt giữa chừng: giữ các cặp {"i", "t"} còn nguyên; null khi không đọc được cặp nào. */
    static String[] salvage(String out, int n) {
        String[] res = new String[n];
        int got = 0;
        Matcher m = PAIR.matcher(out);
        while (m.find()) {
            try {
                int i = Integer.parseInt(m.group(1));
                if (i < 0 || i >= n || res[i] != null) continue;
                res[i] = Json.str(Json.obj("{\"t\":" + m.group(2) + "}"), "t", "").trim();
                got++;
            } catch (Exception ignored) { }
        }
        return got == 0 ? null : res;
    }

    private static Refused refused(int code, String body, String retryAfter) {
        Refused x = refused0(code, body, retryAfter);
        x.code = code;
        x.busy = code >= 500;
        return x;
    }

    private static Refused refused0(int code, String body, String retryAfter) {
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
