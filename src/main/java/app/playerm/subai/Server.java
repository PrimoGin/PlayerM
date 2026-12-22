package app.playerm.subai;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * SubAI: chương trình riêng lo phụ đề AI cho PlayerM, nói chuyện qua HTTP trên 127.0.0.1.
 *
 * <pre>
 * java -cp "app\*" app.playerm.subai.Server --data %LOCALAPPDATA%\PlayerM --home &lt;thư mục subai đi kèm&gt; [--watch-stdin]
 * </pre>
 *
 * Mở cổng ngẫu nhiên, in một dòng "SUBAI &lt;cổng&gt; &lt;mã&gt;" ra stdout (và ghi &lt;data&gt;/subai.json); mọi yêu cầu
 * phải có header X-SubAI-Token = mã đó. Với --watch-stdin: PlayerM đóng (stdin hết) thì SubAI tự tắt.
 *
 * <p>Đường dẫn:
 * GET /health · GET /models · POST /models/{download,cancel,delete,addPack,removePack} ·
 * POST /connections (PlayerM gửi danh sách kết nối máy chủ AI) · POST /connections/test ·
 * POST /gemini/check · GET /probe?url= ·
 * POST /session · POST /session/position · GET /session/cues?id=&amp;from=&amp;to= · POST /session/close ·
 * POST /bench/start · GET /bench · POST /bench/cancel (đo tốc độ nghe card / CPU)
 */
public final class Server {

    public static final String VERSION = "1";

    private final File data;
    private final Models models;
    private final String token;
    private final Map<String, Session> sessions = new ConcurrentHashMap<>();
    private final AtomicInteger seq = new AtomicInteger();
    private volatile List<OpenAi.Conn> conns = new ArrayList<>();
    private HttpServer http;

    /** Thư mục mô hình Sơn chọn (--models), null = &lt;dữ liệu&gt;/models. */
    static File modelsArg;

    Server(File data) {
        this.data = data;
        data.mkdirs();
        Log.init(data);
        CardGuard.startup(data);
        Gemini.init(data);
        Groq.init(data);
        models = new Models(data, modelsArg);
        Tools.modelsRoot = models.root();
        HyMt.dataDir = data;
        HyMt.moveOldCache();
        HyMt.killLeftovers(models.root());
        byte[] b = new byte[18];
        new SecureRandom().nextBytes(b);
        StringBuilder t = new StringBuilder();
        for (byte x : b) t.append(String.format("%02x", x));
        token = t.toString();
    }

    Models models() { return models; }

    File dataDir() { return data; }

    File cacheDir() {
        File d = new File(data, "cache");
        d.mkdirs();
        return d;
    }

    File subsDir() {
        File d = new File(data, "subs");
        d.mkdirs();
        return d;
    }

    OpenAi.Conn conn(String id) {
        for (OpenAi.Conn c : conns) if (c.id.equals(id)) return c;
        return null;
    }

    // ------------------------------------------------------------------ chạy

    public static void main(String[] args) throws Exception {
        File data = new File(System.getProperty("user.home"), ".playerm");
        boolean watch = false, check = false;
        int port = 0;
        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--data": data = new File(args[++i]); break;
                case "--home": Tools.home = new File(args[++i]); break;
                case "--port": port = Integer.parseInt(args[++i]); break;
                case "--watch-stdin": watch = true; break;
                case "--asr-gpu": Tools.asrGpu = true; break;
                case "--models": modelsArg = new File(args[++i]); break;
                case "--check": check = true; break;
                default: break;
            }
        }
        if (check) {
            // CI thử bản đóng gói: lớp có đủ, HttpServer có, DLL sherpa-onnx nạp được, có ffmpeg và llama-server
            HttpServer.class.getName();
            if (Server.class.getResource("/subai/catalog.json") == null) throw new IllegalStateException("thiếu catalog.json");
            // bộ Java rút gọn (build.gradle.kts modules): thiếu module chạy ngầm thì báo ngay ở CI
            for (String mod : new String[]{"java.desktop", "java.net.http", "java.naming", "java.sql", "jdk.httpserver",
                    "jdk.unsupported", "jdk.crypto.ec", "jdk.localedata", "jdk.charsets"})
                if (ModuleLayer.boot().findModule(mod).isEmpty()) throw new IllegalStateException("bộ Java thiếu module " + mod);
            Asr.loadNative();
            System.out.println("SubAI OK · ffmpeg " + Tools.ffmpeg() + " · llama " + Tools.llamaServer(false) + " / " + Tools.llamaServer(true));
            return;
        }
        Server s = new Server(data);
        s.serve(port);
        if (watch) {
            Thread w = new Thread(() -> {
                try (InputStream in = System.in) {
                    while (in.read() >= 0) { /* PlayerM còn mở */ }
                } catch (IOException ignored) { }
                Log.i("PlayerM đã đóng, SubAI tắt");
                s.shutdown();
                System.exit(0);
            }, "subai-stdin");
            w.setDaemon(true);
            w.start();
        }
        Runtime.getRuntime().addShutdownHook(new Thread(s::shutdown));
    }

    void serve(int port) throws IOException {
        http = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), port), 32);
        http.setExecutor(Executors.newCachedThreadPool(r -> {
            Thread t = new Thread(r, "subai-http");
            t.setDaemon(true);
            return t;
        }));
        http.createContext("/", this::handle);
        http.start();
        int p = http.getAddress().getPort();
        Files.writeString(new File(data, "subai.json").toPath(),
                Json.write(Json.of("port", p, "pid", ProcessHandle.current().pid(), "version", VERSION)), StandardCharsets.UTF_8);
        System.out.println("SUBAI " + p + " " + token);
        System.out.flush();
        Log.i("SubAI mở cổng " + p + " · dữ liệu " + data.getAbsolutePath() + " · chương trình đi kèm " + Tools.home.getAbsolutePath());
        Thread reaper = new Thread(this::reap, "subai-don");
        reaper.setDaemon(true);
        reaper.start();
    }

    void shutdown() {
        for (Session s : sessions.values()) { s.close(); s.save(); }
        sessions.clear();
        HyMt.stopServer();
        if (http != null) http.stop(0);
    }

    /** Phiên PlayerM không hỏi tới quá 2 phút (PlayerM treo hoặc quên đóng) thì đóng. */
    private void reap() {
        while (true) {
            try { Thread.sleep(15_000); } catch (InterruptedException e) { return; }
            long now = System.currentTimeMillis();
            for (Session s : sessions.values()) {
                if (now - s.lastTouch > 120_000) {
                    Log.i("đóng phiên " + s.id + " (PlayerM không hỏi tới)");
                    s.close();
                    sessions.remove(s.id);
                }
            }
        }
    }

    // ------------------------------------------------------------------ HTTP

    private void handle(HttpExchange ex) throws IOException {
        try {
            if (!token.equals(ex.getRequestHeaders().getFirst("X-SubAI-Token"))) {
                reply(ex, 403, Json.of("error", "sai mã"));
                return;
            }
            String path = ex.getRequestURI().getPath();
            Map<String, String> q = query(ex.getRequestURI().getRawQuery());
            Map<String, Object> body = "POST".equals(ex.getRequestMethod()) ? readBody(ex) : new HashMap<>();
            reply(ex, 200, route(path, q, body));
        } catch (IllegalArgumentException e) {
            reply(ex, 400, Json.of("error", e.getMessage()));
        } catch (Exception e) {
            Log.w("lỗi xử lý " + ex.getRequestURI() + ": " + e);
            reply(ex, 500, Json.of("error", e.getMessage() == null ? e.toString() : e.getMessage()));
        }
    }

    @SuppressWarnings("unchecked")
    private Object route(String path, Map<String, String> q, Map<String, Object> b) throws Exception {
        switch (path) {
            case "/health":
                return Json.of("ok", true, "version", VERSION, "sessions", sessions.size(),
                        "ffmpeg", Tools.ffmpeg(), "sherpa", Tools.sherpaDir().isDirectory(),
                        "llamaCpu", Tools.llamaServer(false) != null, "llamaGpu", Tools.llamaServer(true) != null,
                        "device", HyMt.device(), "asr", Tools.asrProvider(), "sherpaDml", Tools.hasSherpaDml(),
                        "asrRunning", Asr.running);
            case "/gpu": {
                // card đồ hoạ thấy được, theo bản Vulkan đi kèm (đủ mọi hãng) và bản CUDA nếu đã tải (chỉ NVIDIA)
                List<Object> out = new ArrayList<>();
                Models.Pack cuda = models.get("llama-cuda");
                File cexe = cuda != null && models.ready(cuda.id) ? new File(models.dir(cuda), Tools.exe("llama-server")) : null;
                java.util.Set<String> seen = new java.util.HashSet<>();
                for (File exe : new File[]{Tools.llamaServer(true), cexe}) {
                    if (exe == null || !exe.isFile()) continue;
                    for (HyMt.Dev d : HyMt.listDevices(exe)) {
                        if (!seen.add(d.name)) continue;
                        out.add(Json.of("name", d.name, "mib", d.mib, "vendor", HyMt.vendor(d.name),
                                "discrete", HyMt.rank(d.name) >= 3, "id", d.id));
                    }
                }
                // luôn thêm card theo Windows (gói CUDA chỉ thấy NVIDIA; chưa tải llama thì không có danh sách nào):
                // card nghe tiếng (DirectML) chọn được cả Intel lẫn NVIDIA
                for (HyMt.Dev d : HyMt.windowsCards()) {
                    boolean dup = false;
                    for (String n : seen) if (n.equalsIgnoreCase(d.name)) { dup = true; break; }
                    if (dup) continue;
                    seen.add(d.name);
                    out.add(Json.of("name", d.name, "mib", d.mib, "vendor", HyMt.vendor(d.name),
                            "discrete", HyMt.rank(d.name) >= 3, "id", d.id));
                }
                String[] best = Tools.llamaServer(true) == null ? null : HyMt.pickDevice(Tools.llamaServer(true), "auto");
                return Json.of("devices", out, "running", HyMt.device(), "auto", best == null ? "" : best[1],
                        "cuda", cexe != null, "asrGpu", Tools.asrGpu, "sherpaDml", Tools.hasSherpaDml(),
                        "asrRunning", Asr.running);
            }
            case "/bench/start": Bench.start(this, b); return ok();
            case "/bench": return Bench.status();
            case "/bench/cancel": Bench.cancel(); return ok();
            case "/models":
                return Json.of("packs", models.describe(), "folder", models.root().getAbsolutePath());
            case "/models/download": models.download(need(b, "id")); return ok();
            case "/models/cancel": models.cancel(need(b, "id")); return ok();
            case "/models/delete": models.delete(need(b, "id")); return ok();
            case "/models/addPack": return Json.of("ok", true, "id", models.addUserPack(need(b, "json")));
            case "/models/removePack": models.removeUserPack(need(b, "id")); return ok();
            case "/connections": {
                List<OpenAi.Conn> list = new ArrayList<>();
                for (Object o : Json.list(b, "list")) if (o instanceof Map) list.add(new OpenAi.Conn((Map<String, Object>) o));
                conns = list;
                return ok();
            }
            case "/connections/test": {
                OpenAi.Conn c = new OpenAi.Conn(Json.map(b, "conn") == null ? b : Json.map(b, "conn"));
                return Json.of("ok", true, "models", OpenAi.models(c));
            }
            case "/gemini/check": {
                Gemini g = new Gemini(need(b, "key"));
                String chain = g.pickModel();
                return Json.of("ok", true, "chain", chain, "usage", g.usage());
            }
            case "/groq/check": {
                List<String> ms = Groq.models(need(b, "key"));
                return Json.of("ok", true, "models", ms, "usage", new Groq("", "").usage());
            }
            case "/gemini/usage":
                return Json.of("usage", new Gemini(Json.str(b, "key", q.getOrDefault("key", ""))).usage());
            case "/probe": {
                Audio.Probe p = Audio.probe(needQ(q, "url"));
                List<Object> au = new ArrayList<>(), su = new ArrayList<>();
                for (Audio.Track t : p.audio)
                    au.add(Json.of("index", t.index, "lang", t.lang, "title", t.title, "codec", t.codec, "channels", t.channels));
                for (Audio.Track t : p.subs)
                    su.add(Json.of("index", t.index, "lang", t.lang, "title", t.title, "codec", t.codec,
                            "text", !t.codec.matches("(?i)hdmv_pgs_subtitle|pgssub|dvd_subtitle|dvb_subtitle|xsub")));
                return Json.of("duration", p.durationMs, "audio", au, "subs", su);
            }
            case "/session": {
                String id = "s" + seq.incrementAndGet();
                Session s = new Session(this, id, b);
                sessions.put(id, s);
                s.start();
                Log.i("mở phiên " + id + " · " + s.mode + " · " + s.title);
                return Json.of("ok", true, "id", id);
            }
            case "/session/position": {
                Session s = session(Json.str(b, "id", ""));
                s.position(Json.num(b, "ms", 0), Json.bool(b, "seek", false));
                return ok();
            }
            case "/session/cues": {
                Session s = session(needQ(q, "id"));
                s.playing = "1".equals(q.get("playing"));
                long pos = Long.parseLong(q.getOrDefault("pos", "-1"));
                if (pos >= 0) s.position(pos, "1".equals(q.get("seek")));
                else s.lastTouch = System.currentTimeMillis();
                long from = Long.parseLong(q.getOrDefault("from", "0"));
                long to = Long.parseLong(q.getOrDefault("to", String.valueOf(from + 60_000)));
                Map<String, Object> st = s.status();
                return Json.of("cues", s.cues(from, to), "status", st, "note", s.takeNote());
            }
            case "/session/all": {
                // cả danh sách câu cho cột "Danh sách câu"; không đổi từ lần trước thì trả rỗng cho nhẹ
                Session s = session(needQ(q, "id"));
                long rev = s.rev();
                if (String.valueOf(rev).equals(q.get("rev"))) return Json.of("rev", rev, "same", true);
                return Json.of("rev", rev, "cues", s.cues(0, Long.MAX_VALUE / 2));
            }
            case "/session/close": {
                Session s = sessions.remove(Json.str(b, "id", ""));
                if (s != null) s.close();
                return ok();
            }
            default:
                throw new IllegalArgumentException("không có đường dẫn " + path);
        }
    }

    private Session session(String id) {
        Session s = sessions.get(id);
        if (s == null) throw new IllegalArgumentException("không còn phiên " + id);
        return s;
    }

    private static Map<String, Object> ok() { return Json.of("ok", true); }

    private static String need(Map<String, Object> b, String k) {
        String v = Json.str(b, k, "");
        if (v.isEmpty()) throw new IllegalArgumentException("thiếu " + k);
        return v;
    }

    private static String needQ(Map<String, String> q, String k) {
        String v = q.get(k);
        if (v == null || v.isEmpty()) throw new IllegalArgumentException("thiếu " + k);
        return v;
    }

    private static Map<String, String> query(String raw) {
        Map<String, String> m = new LinkedHashMap<>();
        if (raw == null) return m;
        for (String kv : raw.split("&")) {
            int i = kv.indexOf('=');
            if (i <= 0) continue;
            m.put(URLDecoder.decode(kv.substring(0, i), StandardCharsets.UTF_8), URLDecoder.decode(kv.substring(i + 1), StandardCharsets.UTF_8));
        }
        return m;
    }

    private static Map<String, Object> readBody(HttpExchange ex) throws IOException {
        byte[] d;
        try (InputStream in = ex.getRequestBody()) { d = in.readNBytes(4 * 1024 * 1024); }
        if (d.length == 0) return new HashMap<>();
        return Json.obj(new String(d, StandardCharsets.UTF_8));
    }

    private static void reply(HttpExchange ex, int code, Object body) throws IOException {
        byte[] d = Json.write(body).getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        ex.sendResponseHeaders(code, d.length);
        try (OutputStream o = ex.getResponseBody()) { o.write(d); }
    }
}
