package app.playerm.subai;

import com.sun.net.httpserver.HttpServer;
import java.io.File;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;

/** Thử Gemini.java, Groq.java với máy chủ giả trên máy (không cần khoá, không ra mạng). Cách chạy: HANDOFF mục 48. */
public class MtTest {
    static final List<String> calls = new ArrayList<>(), bodies = new ArrayList<>();
    interface Reply { Object[] of(String model, String body, int n); } // {mã, thân}
    static Reply reply;
    static int ok, bad;

    static void check(String name, boolean good, Object got) {
        if (good) ok++; else bad++;
        System.out.println((good ? "ĐẠT  " : "HỎNG ") + name + (good ? "" : " -> " + got));
    }

    static String wrap(String text) {
        return Json.write(Json.of("candidates", List.of(Json.of("content", Json.of("parts", List.of(Json.of("text", text)))))));
    }

    static String all(int n) {
        List<Object> r = new ArrayList<>();
        for (int i = 0; i < n; i++) r.add(Json.of("i", i, "t", "câu " + i));
        return Json.write(r);
    }

    static int count(String body) {
        String in = body.replace("\\\"", "\"");
        int n = 0;
        while (in.contains("\"i\":" + n + ",")) n++;
        return n;
    }

    static List<String> lines(int n) {
        List<String> l = new ArrayList<>();
        for (int i = 0; i < n; i++) l.add("Line number " + i);
        return l;
    }

    static File dir;

    static Gemini fresh() throws Exception {
        for (String f : new String[]{"gemini.json", "groq.json"}) new File(dir, f).delete();
        for (String f : new String[]{"COOL", "LAST"}) { var x = Gemini.class.getDeclaredField(f); x.setAccessible(true); ((Map<?, ?>) x.get(null)).clear(); }
        for (String f : new String[]{"NO_THINK", "NO_SCHEMA"}) { var x = Gemini.class.getDeclaredField(f); x.setAccessible(true); ((Set<?>) x.get(null)).clear(); }
        calls.clear(); bodies.clear();
        return new Gemini("khoa-gia-1234");
    }

    static String[] go(Mt g, int n) throws Exception {
        return g.translate(List.of(), lines(n), Collections.nCopies(n, "en"), "vi", () -> false);
    }

    static Map<String, Object> state() throws Exception { return Json.obj(Files.readString(new File(dir, "gemini.json").toPath())); }

    public static void main(String[] a) throws Exception {
        dir = Files.createTempDirectory("mttest").toFile();
        Gemini.init(dir); Groq.init(dir);
        String[] ids = {"gemini-2.5-flash-lite", "gemini-3-flash-preview", "gemini-3.1-flash-lite", "gemini-3.5-flash-lite", "gemini-3.6-flash",
                "gemini-3.8-flash", "gemini-4-hydrogen", "gemini-helium", "gemma-4-31b-it", "gemma-4-26b-a4b-it", "gemini-3.8-flash-tts"};
        HttpServer s = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        s.setExecutor(java.util.concurrent.Executors.newCachedThreadPool());
        s.createContext("/", ex -> {
            String p = ex.getRequestURI().getPath(), body = new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8), out;
            int code = 200;
            if (p.endsWith("/models")) {
                List<Object> ms = new ArrayList<>();
                for (String id : ids) ms.add(Json.of("name", "models/" + id, "displayName", "", "supportedGenerationMethods", List.of("generateContent")));
                out = Json.write(Json.of("models", ms));
            } else {
                String m = p.endsWith("chat") ? Json.str(Json.obj(body), "model", "") : p.substring(p.lastIndexOf('/') + 1).replace(":generateContent", "");
                synchronized (calls) { calls.add(m); bodies.add(body); }
                Object[] r = reply.of(m, body, count(body));
                code = (int) r[0]; out = (String) r[1];
            }
            byte[] b = out.getBytes(StandardCharsets.UTF_8);
            try { ex.sendResponseHeaders(code, b.length); ex.getResponseBody().write(b); ex.close(); } catch (Exception ignored) { }
        });
        s.start();
        String base = "http://127.0.0.1:" + s.getAddress().getPort() + "/";
        Gemini.api = base; Groq.api = base + "chat";
        Gemini.gapScale = 0; Gemini.quickMs = 1500; Gemini.slowMs = 1500; Groq.gapMs = 0;

        Reply good = (m, b, n) -> new Object[]{200, wrap(all(n))};
        reply = good;
        Gemini g = fresh();
        String[] r = go(g, 30);
        check("30 câu: Hydrogen, đủ câu", calls.equals(List.of("gemini-4-hydrogen")) && r[29].equals("câu 29"), calls);
        check("thinking low cho Hydrogen, nhiệt độ 0,15", bodies.get(0).contains("\"thinkingLevel\":\"low\"") && bodies.get(0).contains("0.15"), bodies);
        List<String> chain = new ArrayList<>();
        for (Object o : Json.list(state(), "chain")) chain.add(Json.str((Map<String, Object>) o, "id", ""));
        check("chuỗi đúng thứ tự, có Gemma, bỏ bản TTS", chain.equals(List.of("gemini-4-hydrogen", "gemini-3-flash-preview", "gemini-helium", "gemini-3.8-flash",
                "gemini-3.1-flash-lite", "gemini-3.5-flash-lite", "gemma-4-31b-it", "gemma-4-26b-a4b-it", "gemini-3.6-flash", "gemini-2.5-flash-lite")), chain);
        calls.clear(); go(g, 5);
        check("5 câu: bản Lite", calls.equals(List.of("gemini-3.1-flash-lite")), calls);

        g = fresh();
        reply = (m, b, n) -> m.contains("hydrogen") ? new Object[]{200, wrap("[]")} : good.of(m, b, n);
        r = go(g, 30);
        check("danh sách rỗng: đổi mô hình, không mất câu", calls.size() == 2 && r[0].equals("câu 0"), calls);
        calls.clear(); go(g, 30);
        check("mô hình vừa hỏng được nghỉ", calls.equals(List.of("gemini-3-flash-preview")), calls);

        g = fresh();
        reply = (m, b, n) -> m.contains("hydrogen") ? new Object[]{503, "{\"error\":{\"message\":\"overloaded\",\"status\":\"UNAVAILABLE\"}}"} : good.of(m, b, n);
        r = go(g, 30);
        check("503: đổi mô hình, không trừ lượt", r[3].equals("câu 3") && Json.num(Json.map(state(), "n"), "gemini-4-hydrogen", -1) == 0, state());

        g = fresh();
        reply = (m, b, n) -> { String w = all(n); return new Object[]{200, wrap(w.substring(0, w.length() * 7 / 10))}; };
        r = go(g, 30);
        int none = 0; for (String x : r) if (x == null) none++;
        check("trả lời bị cắt: giữ câu đọc được, câu thiếu là null", calls.size() == 1 && r[0].equals("câu 0") && none > 3 && none < 15, none);

        g = fresh();
        reply = (m, b, n) -> b.contains("thinkingConfig") ? new Object[]{400, "{\"error\":{\"message\":\"Thinking level is not supported\",\"status\":\"INVALID_ARGUMENT\"}}"} : good.of(m, b, n);
        r = go(g, 30); int c1 = calls.size(); go(g, 30);
        check("400 vì phần nghĩ: gửi lại không kèm, nhớ cho lần sau", c1 == 2 && calls.size() == 3 && r[1].equals("câu 1"), calls);

        g = fresh();
        reply = (m, b, n) -> { if (m.contains("hydrogen")) try { Thread.sleep(3000); } catch (InterruptedException ignored) { } return good.of(m, b, n); };
        long t0 = System.currentTimeMillis(); r = go(g, 30);
        check("quá giờ: đổi mô hình", r[0].equals("câu 0") && System.currentTimeMillis() - t0 < 2800 && calls.size() == 2, calls);

        g = fresh();
        reply = (m, b, n) -> new Object[]{429, "{\"error\":{\"message\":\"quota\",\"status\":\"RESOURCE_EXHAUSTED\",\"details\":[{\"violations\":[{\"quotaId\":\"GenerateRequestsPerDayPerProject\"}]}]}}"};
        try { go(g, 30); check("hết lượt mọi mô hình thì báo daily", false, "không ném lỗi"); }
        catch (Mt.Refused e) { check("hết lượt mọi mô hình thì báo daily", e.daily && calls.size() == 10, calls); }

        g = fresh();
        reply = (m, b, n) -> new Object[]{500, "{}"};
        try { go(g, 30); check("hỏng cả: dừng sau 4 lần đổi", false, ""); }
        catch (java.io.IOException e) { check("hỏng cả: dừng sau 4 lần đổi", calls.size() == 5 && new HashSet<>(calls).size() == 5, calls); }

        g = fresh();
        reply = (m, b, n) -> new Object[]{400, "{\"error\":{\"message\":\"API key not valid\",\"status\":\"INVALID_ARGUMENT\",\"details\":[{\"reason\":\"API_KEY_INVALID\"}]}}"};
        try { go(g, 30); check("khoá sai: báo ngay", false, ""); }
        catch (Mt.Refused e) { check("khoá sai: báo ngay", e.badKey && calls.size() == 1, calls); }

        g = fresh();
        reply = (m, b, n) -> b.contains("Line number 17\\") || b.contains("Line number 17\"")
                ? new Object[]{200, "{\"promptFeedback\":{\"blockReason\":\"PROHIBITED_CONTENT\"}}"} : good.of(m, b, n);
        r = go(g, 30); none = 0; for (String x : r) if (x == null || x.isEmpty()) none++;
        check("bị chặn vì một câu: chỉ mất câu đó", none == 1 && r[17].isEmpty() && calls.size() <= 12, none + " " + calls);

        g = fresh();
        reply = (m, b, n) -> new Object[]{200, wrap("[]")};
        r = go(g, 2);
        check("hai câu mà không trả: không đổi hết mô hình", calls.size() == 1 && r[0] == null, calls);

        // chuỗi lưu của bản cũ: hỏi lại danh sách, giữ số lượt đã đếm
        g = fresh(); reply = good; go(g, 30);
        Map<String, Object> st = state(); st.remove("plan_v"); st.put("chain", List.of(Json.of("id", "gemini-3.5-flash-lite", "label", "cũ", "rpm", 15, "rpd", 500)));
        Files.writeString(new File(dir, "gemini.json").toPath(), Json.write(st)); calls.clear(); go(g, 30);
        check("chuỗi bản cũ được hỏi lại", calls.equals(List.of("gemini-4-hydrogen")) && Json.num(Json.map(state(), "n"), "gemini-4-hydrogen", 0) == 2, state());

        check("lời dặn: phim Trung có Hán-Việt", Gemini.system("vi", "zh").contains("Lý Tiêu Dao") && !Gemini.system("vi", "ja").contains("Lý Tiêu Dao")
                && Gemini.system("vi", "ja").contains("romaji") && Gemini.system("vi", "en").contains("keep names as they are"), "");
        check("đoán tiếng theo chữ", Langs.of(List.of("你好吗"), List.of("")).equals("zh") && Langs.of(List.of("これは何"), null).equals("ja")
                && Langs.of(List.of("안녕"), null).equals("ko") && Langs.of(List.of("Hello"), List.of("en")).equals("en"), "");

        // Groq
        fresh();
        reply = (m, b, n) -> new Object[]{200, Json.write(Json.of("choices", List.of(Json.of("message", Json.of("content", all(n)))), "usage", Json.of("total_tokens", 100)))};
        r = go(new Groq("gsk_gia", "llama-3.3-70b-versatile"), 30);
        check("Groq: tên mô hình đã tắt thì về mặc định", calls.equals(List.of("openai/gpt-oss-120b")) && r[29].equals("câu 29"), calls);
        System.out.println("Đạt " + ok + "/" + (ok + bad));
        System.exit(bad == 0 ? 0 : 1);
    }
}
