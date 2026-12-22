package app.playerm.subai;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;

/**
 * "Extension" kiểu 2: nối tới máy chủ AI đang chạy trên máy theo chuẩn OpenAI (Ollama, LM Studio, llama-server,
 * whisper server, speaches…). Dịch qua /v1/chat/completions; nghe qua /v1/audio/transcriptions.
 */
public final class OpenAi {
    private OpenAi() { }

    /** Một kết nối do Sơn khai báo trong trang mô hình. */
    public static final class Conn {
        public final String id, title, kind, baseUrl, model, apiKey;

        public Conn(Map<String, Object> m) {
            id = Json.str(m, "id", "");
            title = Json.str(m, "title", id);
            kind = Json.str(m, "kind", "mt");
            String b = Json.str(m, "baseUrl", "http://127.0.0.1:11434").trim();
            while (b.endsWith("/")) b = b.substring(0, b.length() - 1);
            if (b.endsWith("/v1")) b = b.substring(0, b.length() - 3);
            baseUrl = b;
            model = Json.str(m, "model", "");
            apiKey = Json.str(m, "apiKey", "");
        }
    }

    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    private static HttpRequest.Builder req(Conn c, String path) {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(c.baseUrl + path)).timeout(Duration.ofMinutes(5));
        if (!c.apiKey.isEmpty()) b.header("Authorization", "Bearer " + c.apiKey);
        return b;
    }

    /** Thử kết nối: trả danh sách mô hình máy chủ báo (/v1/models). */
    public static List<String> models(Conn c) throws IOException {
        try {
            HttpResponse<String> r = HTTP.send(req(c, "/v1/models").timeout(Duration.ofSeconds(10)).GET().build(),
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (r.statusCode() / 100 != 2) throw new IOException("Máy chủ trả " + r.statusCode());
            List<String> out = new ArrayList<>();
            for (Object o : Json.list(Json.obj(r.body()), "data")) {
                if (o instanceof Map) out.add(Json.str(cast(o), "id", ""));
            }
            return out;
        } catch (InterruptedException e) {
            throw new IOException("Đã dừng");
        } catch (IOException e) {
            throw new IOException("Không nối được " + c.baseUrl + ": " + (e.getMessage() == null ? e.toString() : e.getMessage()));
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> cast(Object o) { return (Map<String, Object>) o; }

    // ------------------------------------------------------------------ dịch

    public static final class Translator implements Mt {
        private final Conn c;

        public Translator(Conn c) { this.c = c; }

        @Override public int batch() { return 20; }

        @Override public String name() { return c.title.isEmpty() ? "máy chủ AI" : c.title; }

        private volatile Names names = Names.NONE;

        @Override public void names(Names n) { names = n; }

        @Override
        public String[] translate(List<Item> context, List<String> lines, List<String> spoken, String target, BooleanSupplier stop)
                throws IOException {
            String lang = "en".equals(target) ? "English" : "Vietnamese";
            String sys = "You translate film subtitles into natural, spoken " + lang + ". The user sends JSON: "
                    + "\"context\" holds earlier lines with their translations (reference only, do not return them), "
                    + "\"lines\" holds the lines to translate, each with an index i. Keep each translation short like a "
                    + "subtitle and keep names. Answer with only a JSON array of objects {\"i\": index, \"t\": translation}, "
                    + "one per input line, in the same order." + Names.RULE;
            List<Object> ctx = new ArrayList<>();
            for (Item it : context) ctx.add(Json.of("text", it.text, "translation", it.done == null ? "" : it.done));
            List<Object> ls = new ArrayList<>();
            for (int i = 0; i < lines.size(); i++) ls.add(Json.of("i", i, "text", lines.get(i)));
            Map<String, Object> in = Json.of("context", ctx, "lines", ls);
            List<Object> nm = names.list(lines);
            if (!nm.isEmpty()) in.put("names", nm);
            Map<String, Object> body = Json.of("model", c.model, "temperature", 0.3, "stream", false,
                    "messages", List.of(Json.of("role", "system", "content", sys),
                            Json.of("role", "user", "content", Json.write(in))));
            if (stop.getAsBoolean()) throw new IOException("Đã dừng");
            try {
                HttpResponse<String> r = Net.send(HTTP, req(c, "/v1/chat/completions").header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(Json.write(body), StandardCharsets.UTF_8)).build(),
                        HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8), stop);
                if (r.statusCode() / 100 != 2) throw new IOException(name() + " trả " + r.statusCode());
                List<Object> ch = Json.list(Json.obj(r.body()), "choices");
                if (ch.isEmpty()) throw new IOException(name() + " không trả bản dịch");
                String out = Json.str(Json.map(cast(ch.get(0)), "message"), "content", "");
                // một số mô hình "nghĩ" trước: bỏ phần <think>…</think>
                out = out.replaceAll("(?s)<think>.*?</think>", "").trim();
                int a = out.indexOf('['), z = out.lastIndexOf(']');
                if (a >= 0 && z > a) out = out.substring(a, z + 1);
                return Gemini.parse(out, lines.size());
            } catch (InterruptedException e) {
                throw new IOException("Đã dừng");
            }
        }
    }

    // ------------------------------------------------------------------ nghe

    /** Gửi một câu (16 kHz mono) tới /v1/audio/transcriptions, trả chữ. */
    public static String transcribe(Conn c, float[] samples, String lang) throws IOException {
        byte[] wav = wav(samples);
        String boundary = "----playerm" + System.nanoTime();
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        part(b, boundary, "model", c.model.isEmpty() ? "whisper-1" : c.model);
        part(b, boundary, "response_format", "json");
        if (lang != null && !lang.isEmpty() && !"auto".equals(lang)) part(b, boundary, "language", lang);
        b.writeBytes(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"cau.wav\"\r\n"
                + "Content-Type: audio/wav\r\n\r\n").getBytes(StandardCharsets.UTF_8));
        b.writeBytes(wav);
        b.writeBytes(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
        try {
            HttpResponse<String> r = HTTP.send(req(c, "/v1/audio/transcriptions")
                    .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                    .POST(HttpRequest.BodyPublishers.ofByteArray(b.toByteArray())).build(),
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (r.statusCode() / 100 != 2) throw new IOException(c.title + " trả " + r.statusCode());
            return Json.str(Json.obj(r.body()), "text", "").trim();
        } catch (InterruptedException e) {
            throw new IOException("Đã dừng");
        }
    }

    private static void part(ByteArrayOutputStream b, String boundary, String name, String value) {
        b.writeBytes(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"" + name + "\"\r\n\r\n" + value + "\r\n")
                .getBytes(StandardCharsets.UTF_8));
    }

    static byte[] wav(float[] x) {
        int n = x.length;
        ByteBuffer b = ByteBuffer.allocate(44 + n * 2).order(ByteOrder.LITTLE_ENDIAN);
        b.put("RIFF".getBytes(StandardCharsets.US_ASCII)).putInt(36 + n * 2).put("WAVE".getBytes(StandardCharsets.US_ASCII));
        b.put("fmt ".getBytes(StandardCharsets.US_ASCII)).putInt(16).putShort((short) 1).putShort((short) 1)
                .putInt(Audio.RATE).putInt(Audio.RATE * 2).putShort((short) 2).putShort((short) 16);
        b.put("data".getBytes(StandardCharsets.US_ASCII)).putInt(n * 2);
        for (float v : x) b.putShort((short) Math.max(Short.MIN_VALUE, Math.min(Short.MAX_VALUE, Math.round(v * 32767f))));
        return b.array();
    }
}
