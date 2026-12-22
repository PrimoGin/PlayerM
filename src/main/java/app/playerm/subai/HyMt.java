package app.playerm.subai;

import java.io.File;
import java.io.IOException;
import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;

/**
 * Dịch trên máy bằng Hy-MT3 qua llama-server đi kèm (chạy nền, gọi HTTP 127.0.0.1). Lời nhắc, cách gửi nhiều câu
 * bằng dấu "|||", câu nền (3 câu trước) và kiểm câu hỏng giữ y như readerPM LocalMt.java.
 * Có card đồ hoạ thì thử bản Vulkan trước (đưa cả mô hình lên card), lỗi thì dùng bản CPU.
 * Rảnh 2 phút (10 phút khi phim còn mở phụ đề AI) thì tắt llama-server để trả bộ nhớ.
 */
public final class HyMt implements Mt {

    private static final String SEP = "|||";
    private static final int BACKGROUND = 3;
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    private static final Object LOCK = new Object();
    private static Process proc;
    private static int port;
    private static String modelPath = "";
    private static boolean onGpu;
    /** Đang chạy trên gì: "NVIDIA GeForce RTX 2060 (CUDA)", "… (Vulkan)" hoặc "CPU". */
    private static volatile String device = "";
    private static long lastUse;
    private static Thread idle;
    private static volatile double secPerLine;

    private final File model;
    /** auto = có card thì dùng, lỗi thì CPU · on = chỉ card (lỗi thì báo) · off = chỉ CPU. */
    private final String gpuMode;
    /** Thư mục gói "llama-cuda" khi đã tải, không thì null. */
    private final File cudaDir;
    private static String modeKey = "";

    /** Card Sơn chọn: "auto" (card rời mạnh nhất), "cpu", hoặc tên card như llama-server báo. */
    private final String gpuCard;

    /** Số phiên đang mở có dùng Hy-MT3: còn thì giữ llama-server 10 phút khi rảnh (tạm dừng phim khỏi phải mở lại). */
    private static final java.util.concurrent.atomic.AtomicInteger USERS = new java.util.concurrent.atomic.AtomicInteger();
    private boolean using = true;

    public HyMt(File model, String gpuMode, File cudaDir, String gpuCard) {
        this.model = model;
        this.gpuCard = gpuCard == null || gpuCard.isEmpty() ? "auto" : gpuCard;
        String gm = gpuMode == null || gpuMode.isEmpty() ? "auto" : gpuMode;
        this.gpuMode = "cpu".equals(this.gpuCard) ? "off" : gm;
        this.cudaDir = cudaDir;
        USERS.incrementAndGet();
    }

    public static String device() { return device; }

    /** Thư mục dữ liệu SubAI (cạnh subai.log): llama-server.log và bộ nhớ đệm CUDA nằm ở đây (Server đặt). */
    static File dataDir;

    /** Bộ nhớ đệm CUDA: &lt;thư mục mô hình&gt;\\cuda-cache. */
    static File cacheDir() { return new File(Tools.modelsRoot, "cuda-cache"); }

    /** Bản trước để cuda-cache trong thư mục dữ liệu: chuyển sang thư mục mô hình (khác ổ thì xoá, chỉ là bộ đệm). */
    static void moveOldCache() {
        if (dataDir == null || Tools.modelsRoot == null) return;
        moveOldCache(new File(dataDir, "cuda-cache"));
        // vừa bật portable: mô hình vẫn ở <dữ liệu cũ>\\models, bộ đệm cũ nằm cạnh nó (chỉ đụng khi đúng là thư mục PlayerM)
        File near = Tools.modelsRoot.getAbsoluteFile().getParentFile();
        if (near != null && new File(near, "settings.json").isFile()) moveOldCache(new File(near, "cuda-cache"));
    }

    private static void moveOldCache(File old) {
        File now = cacheDir();
        try {
            if (!old.isDirectory() || old.getCanonicalFile().equals(now.getCanonicalFile())) return;
            if (!now.exists()) {
                now.getParentFile().mkdirs();
                if (old.renameTo(now)) return;
            }
            deleteTree(old);
        } catch (Exception e) {
            Log.w("không dọn được cuda-cache cũ: " + e);
        }
    }

    private static void deleteTree(File f) {
        File[] c = f.listFiles();
        if (c != null) for (File x : c) deleteTree(x);
        f.delete();
    }

    /** Đang mở llama-server: chữ cho PlayerM hiện ("đang mở trên card…"), rỗng = không mở (HANDOFF mục 28). */
    private static volatile String opening = "";

    /** Hy-MT3 đang chạy bằng CPU (chưa mở thì coi như không). */
    public static boolean onCpu() { return proc != null && proc.isAlive() && !onGpu; }

    @Override public int batch() { return 8; }

    @Override public String name() {
        String o = opening;
        if (!o.isEmpty()) return "Hy-MT3 trên máy · " + o;
        return "Hy-MT3 trên máy" + (device.isEmpty() ? "" : " · " + device);
    }

    /** Hy-MT3 dịch trước tối đa 10 phút so với hình (như readerPM). */
    @Override public long aheadLimitMs() { return 10 * 60_000L; }

    public static double secondsPerLine() { return secPerLine; }

    // ------------------------------------------------------------------ llama-server

    private String key() { return model.getAbsolutePath() + "|" + gpuMode + "|" + gpuCard + "|" + (cudaDir != null); }

    /** Kiểu chạy mà phiên mới nhất muốn: llama-server đang mở dở cho kiểu khác thì bỏ, không bắt phiên mới chờ. */
    private static volatile String want = "";

    /**
     * Đổi phim giữa lúc đang mở thì vẫn mở cho xong để phim sau dùng tiếp (phiên mới chờ ở LOCK). Trước đây lần ngắt đó bị
     * coi là "CUDA không chạy" nên cả buổi chạy bằng Vulkan (Sơn gặp 22/12, HANDOFF mục 41).
     */
    private void ensureServer() throws IOException {
        boolean was = Thread.interrupted();
        try {
            was |= openServer();
        } finally {
            opening = "";
            if (was || Thread.interrupted()) Thread.currentThread().interrupt();
        }
    }

    /** true = luồng này bị ngắt trong lúc mở (nơi gọi tự dừng ở bước sau). */
    private boolean openServer() throws IOException {
        String key = key();
        if (proc != null && proc.isAlive() && modeKey.equals(key)) return false;
        stopServer();
        if (!model.isFile()) throw new Fatal("chưa tải Hy-MT3");
        // thứ tự thử: CUDA (gói tải thêm) → Vulkan (đi kèm) → CPU
        List<Object[]> tries = new ArrayList<>();
        if (!"off".equals(gpuMode)) {
            if (cudaDir != null) {
                File exe = new File(cudaDir, Tools.exe("llama-server"));
                if (exe.isFile()) tries.add(new Object[]{exe, "CUDA"});
            }
            File vk = Tools.llamaServer(true);
            if (vk != null) tries.add(new Object[]{vk, "Vulkan"});
        }
        if (!"on".equals(gpuMode)) {
            File cpu = Tools.llamaServer(false);
            if (cpu != null) tries.add(new Object[]{cpu, "CPU"});
        }
        IOException last = null;
        boolean cut = false;
        for (Object[] t : tries) {
            File exe = (File) t[0];
            String kind = (String) t[1];
            try {
                String[] pick = "CPU".equals(kind) ? null : pickDevice(exe, gpuCard);
                if (!"CPU".equals(kind) && pick == null)
                    throw new IOException("auto".equals(gpuCard) ? "không thấy card đồ hoạ nào cho " + kind : kind + " không thấy card " + gpuCard);
                opening = "CPU".equals(kind) ? "đang mở bằng CPU…"
                        : "đang mở trên card (" + kind + ")… lần đầu có thể mất vài phút";
                cut |= start(exe, pick == null ? null : pick[0], kind, key);
                String dev = "CPU".equals(kind) ? "" : gpuName(kind);
                if (dev != null && pick != null) dev = pick[1];
                if (!"CPU".equals(kind) && dev == null) throw new IOException("llama-server " + kind + " không đưa được mô hình lên card");
                onGpu = !"CPU".equals(kind);
                device = onGpu ? dev + " (" + kind + ")" : "CPU";
                modeKey = key;
                opening = "";
                Log.i("Hy-MT3 chạy bằng " + device);
                return cut;
            } catch (Net.Stopped e) {
                Log.i("thôi mở llama-server " + kind + ": đã chọn kiểu chạy khác");
                stopServer();
                throw e;
            } catch (IOException e) {
                last = e;
                Log.w("llama-server " + kind + " không chạy: " + e.getMessage());
                stopServer();
            }
        }
        opening = "";
        if ("on".equals(gpuMode))
            throw new Fatal("không chạy được Hy-MT3 trên card đồ hoạ" + (last == null ? "" : ": " + last.getMessage())
                    + " (chọn \"Tự động\" hoặc \"Chỉ CPU\")");
        throw new Fatal(last == null ? "chưa tải llama-server (mở Mô hình, bấm Tải ở Hy-MT3)" : "không mở được Hy-MT3: " + last.getMessage());
    }

    private static File logFile;

    /**
     * Mô hình có lên card không: llama-server mới không in "offloaded N/N layers" ở mức log mặc định, nên chỉ coi là
     * hỏng khi nhật ký nói rõ 0 lớp lên card; còn lại tin vào --device đã chọn (sai card thì llama-server không mở).
     */
    private static String gpuName(String kind) {
        try {
            String log = java.nio.file.Files.readString(logFile.toPath(), StandardCharsets.UTF_8);
            if (log.matches("(?s).*offloaded 0/\\d+ layers to GPU.*")) return null;
            return "card đồ hoạ";
        } catch (Exception e) {
            return "card đồ hoạ";
        }
    }

    /** Một card llama-server thấy: mã ("Vulkan1", "CUDA0"), tên, bộ nhớ (MiB). */
    static final class Dev {
        final String id, name;
        final long mib;
        Dev(String id, String name, long mib) { this.id = id; this.name = name; this.mib = mib; }
    }

    private static final Map<String, List<Dev>> DEVICES = new java.util.concurrent.ConcurrentHashMap<>();

    /** Các card theo "llama-server --list-devices" (nhớ lại theo từng bản llama-server). */
    static List<Dev> listDevices(File exe) {
        List<Dev> cached = DEVICES.get(exe.getAbsolutePath());
        if (cached != null) return cached;
        List<Dev> out = new ArrayList<>();
        try {
            Process p = new ProcessBuilder(exe.getAbsolutePath(), "--list-devices").directory(exe.getParentFile())
                    .redirectErrorStream(true).start();
            String txt = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            try { p.waitFor(30, java.util.concurrent.TimeUnit.SECONDS); }
            catch (InterruptedException e) { Thread.currentThread().interrupt(); } // đã đọc xong chữ, vẫn dùng được
            java.util.regex.Matcher m = java.util.regex.Pattern
                    .compile("(?m)^\\s*([A-Za-z]+\\d+):\\s*(.+?)\\s*\\((\\d+) MiB").matcher(txt);
            while (m.find()) out.add(new Dev(m.group(1), m.group(2).trim(), Long.parseLong(m.group(3))));
            Log.i("llama-server --list-devices (" + exe.getParentFile().getName() + "): " + txt.replace('\n', ' ').trim());
            DEVICES.put(exe.getAbsolutePath(), out);
        } catch (Exception e) {
            Log.w("không liệt kê được card: " + e.getMessage());
        }
        return out;
    }

    private static volatile List<Dev> windowsCards;

    /**
     * Card theo Windows (khi chưa tải llama-server, ví dụ chưa dùng Hy-MT3 mà muốn nghe tiếng bằng card): tên và bộ nhớ
     * riêng trong registry của trình điều khiển màn hình (HardwareInformation.qwMemorySize, không bị giới hạn 4 GB như
     * Win32_VideoController). Tên giống tên DirectML/llama-server báo ("NVIDIA GeForce RTX 2060").
     */
    static List<Dev> windowsCards() {
        List<Dev> cached = windowsCards;
        if (cached != null) return cached;
        List<Dev> out = new ArrayList<>();
        if (!Tools.WIN) return out;
        try {
            String ps = "Get-ItemProperty 'HKLM:\\SYSTEM\\CurrentControlSet\\Control\\Class\\{4d36e968-e325-11ce-bfc1-08002be10318}\\0*' "
                    + "-ErrorAction SilentlyContinue | Where-Object { $_.DriverDesc } | ForEach-Object { "
                    + "$_.DriverDesc + '|' + $_.'HardwareInformation.qwMemorySize' }";
            Process p = new ProcessBuilder("powershell", "-NoProfile", "-NonInteractive", "-Command", ps)
                    .redirectErrorStream(true).start();
            String txt = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            p.waitFor(20, java.util.concurrent.TimeUnit.SECONDS);
            java.util.Set<String> seen = new java.util.HashSet<>();
            int i = 0;
            for (String line : txt.split("\\r?\\n")) {
                int bar = line.lastIndexOf('|');
                if (bar <= 0) continue;
                String name = line.substring(0, bar).trim();
                if (name.isEmpty() || rank(name) == 0 || !seen.add(name)) continue;
                long mib = 0;
                try { mib = Long.parseLong(line.substring(bar + 1).trim()) / (1024 * 1024); } catch (NumberFormatException ignored) { }
                out.add(new Dev("Win" + (i++), name, mib));
            }
            Log.i("card theo Windows: " + txt.replace('\n', ' ').trim());
        } catch (Exception e) {
            Log.w("không đọc được danh sách card của Windows: " + e.getMessage());
        }
        windowsCards = out;
        return out;
    }

    /** Hãng card để hiện: NVIDIA, AMD, Intel (tích hợp hoặc Arc), khác. */
    static String vendor(String name) {
        String n = name.toLowerCase(java.util.Locale.ROOT);
        if (n.contains("nvidia") || n.contains("geforce") || n.contains("quadro")) return "NVIDIA";
        if (n.contains("amd") || n.contains("radeon")) return "AMD";
        if (n.contains("intel")) return rank(name) >= 3 ? "Intel Arc" : "Intel tích hợp";
        return "khác";
    }

    /**
     * Card để chạy: [wanted] = "auto" → card rời trước (NVIDIA, AMD Radeon RX, Intel Arc); card tích hợp (Intel
     * Iris/UHD) báo cả RAM máy nên không so bộ nhớ được; cùng hạng thì nhiều bộ nhớ hơn. Tên card → đúng card đó.
     * {mã, tên}; null khi không có.
     */
    static String[] pickDevice(File exe, String wanted) {
        Dev best = null;
        long bestScore = -1;
        for (Dev d : listDevices(exe)) {
            if (!"auto".equals(wanted)) {
                if (d.name.equalsIgnoreCase(wanted)) return new String[]{d.id, d.name};
                continue;
            }
            long score = rank(d.name) * 1_000_000L + Math.min(999_999L, d.mib);
            if (rank(d.name) > 0 && score > bestScore) { bestScore = score; best = d; }
        }
        return best == null ? null : new String[]{best.id, best.name};
    }

    /** Hạng card: 3 = card rời NVIDIA/AMD/Intel Arc, 1 = card tích hợp hoặc ảo, 2 = không rõ. */
    static int rank(String name) {
        String n = name.toLowerCase(java.util.Locale.ROOT);
        if (n.contains("llvmpipe") || n.contains("basic render") || n.contains("swiftshader")) return 0;
        if (n.contains("nvidia") || n.contains("geforce") || n.contains("quadro") || n.contains("rtx")) return 3;
        if (n.contains("radeon rx") || n.contains("radeon pro") || n.matches(".*\\barc\\b.*a\\d{3}.*") || n.contains("arc(tm) a")) return 3;
        if (n.contains("intel") || n.contains("iris") || n.contains("uhd") || n.contains("radeon(tm) graphics")
                || n.contains("radeon graphics") || n.contains("vega")) return 1;
        return 2;
    }

    /** true = bị ngắt trong lúc chờ mở. */
    private boolean start(File exe, String gpuDevice, String kind, String key) throws IOException {
        boolean useGpu = gpuDevice != null;
        int p;
        try (ServerSocket s = new ServerSocket(0, 1, java.net.InetAddress.getLoopbackAddress())) { p = s.getLocalPort(); }
        int threads = Math.max(2, Math.min(8, Runtime.getRuntime().availableProcessors() / 2));
        List<String> cmd = new ArrayList<>(List.of(exe.getAbsolutePath(),
                "-m", model.getAbsolutePath(),
                "--host", "127.0.0.1", "--port", String.valueOf(p),
                "-c", "3072", "-t", String.valueOf(threads),
                "-ngl", useGpu ? "99" : "0"));
        if (useGpu) { cmd.add("--device"); cmd.add(gpuDevice); }
        else { cmd.add("--device"); cmd.add("none"); }
        // nhật ký cạnh subai.log (trước đây ghi vào thư mục cha của thư mục mô hình: đổi thư mục mô hình là lạc chỗ)
        File log = new File(dataDir != null ? dataDir : model.getParentFile().getParentFile().getParentFile(), "llama-server.log");
        logFile = log;
        ProcessBuilder pb = new ProcessBuilder(cmd).directory(exe.getParentFile())
                .redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.to(log));
        if ("CUDA".equals(kind)) {
            // Bản llama.cpp CUDA 12.4 không có mã dựng sẵn cho RTX 20 (sm_75): driver dịch lại lúc mở (~2 phút) và lưu
            // vào bộ nhớ đệm mặc định 256 MB, đầy thì xoá bớt. Cho nó 4 GB riêng trong thư mục dữ liệu PlayerM để chỉ
            // chậm lần đầu (HANDOFF mục 27a, 28). Không tự xoá.
            // trong thư mục mô hình (Sơn đổi được sang ổ khác; đổi thư mục mô hình là chuyển theo), HANDOFF mục 29
            File cache = cacheDir();
            cache.mkdirs();
            pb.environment().put("CUDA_CACHE_PATH", cache.getAbsolutePath());
            pb.environment().put("CUDA_CACHE_MAXSIZE", "4294967296");
        }
        Process pr = pb.start();
        proc = pr;
        port = p;
        modelPath = model.getAbsolutePath();
        // CUDA lần đầu: driver dịch mã cho card, đã đo 2 phút 8 giây trên RTX 2060; để dư kẻo hụt mất
        long until = System.currentTimeMillis() + ("CUDA".equals(kind) ? 360_000 : 180_000);
        boolean cut = false;
        while (System.currentTimeMillis() < until) {
            if (!key.equals(want)) throw new Net.Stopped();
            if (!pr.isAlive()) throw new IOException("llama-server dừng (mã " + pr.exitValue() + ", xem llama-server.log)");
            try {
                HttpResponse<String> r = HTTP.send(HttpRequest.newBuilder(URI.create(base() + "/health"))
                        .timeout(Duration.ofSeconds(3)).GET().build(), HttpResponse.BodyHandlers.ofString());
                if (r.statusCode() == 200) {
                    Log.i("llama-server sẵn sàng (" + (useGpu ? kind + " " + gpuDevice : "CPU") + ", cổng " + p + ")");
                    watchIdle();
                    return cut;
                }
            } catch (IOException ignored) {
            } catch (InterruptedException e) {
                cut = true;
            }
            try { Thread.sleep(500); } catch (InterruptedException e) { cut = true; }
        }
        throw new IOException("llama-server mở quá lâu");
    }

    private static String base() { return "http://127.0.0.1:" + port; }

    /**
     * Lúc SubAI mở: tắt llama-server còn sót (exe nằm trong thư mục mô hình) từ SubAI trước đã văng mà không kịp tắt
     * nó (HANDOFF mục 26). Chỉ có một SubAI chạy, nên llama-server nào trong thư mục này lúc đó cũng là đồ sót.
     */
    static void killLeftovers(File modelsRoot) {
        try {
            String root = modelsRoot.getCanonicalPath().toLowerCase() + File.separator;
            ProcessHandle.allProcesses().forEach(h -> {
                String exe = h.info().command().orElse("");
                String name = new File(exe).getName().toLowerCase();
                if (!name.equals("llama-server.exe") && !name.equals("llama-server")) return;
                try {
                    if (!new File(exe).getCanonicalPath().toLowerCase().startsWith(root)) return;
                } catch (IOException e) {
                    return;
                }
                Log.w("tắt llama-server còn sót từ lần trước (pid " + h.pid() + ")");
                h.destroyForcibly();
            });
        } catch (Exception ignored) { }
    }

    public static void stopServer() {
        synchronized (LOCK) {
            if (proc != null) {
                proc.destroy();
                try { if (!proc.waitFor(3, java.util.concurrent.TimeUnit.SECONDS)) proc.destroyForcibly(); }
                catch (InterruptedException ignored) { proc.destroyForcibly(); }
            }
            proc = null;
            modelPath = "";
            modeKey = "";
        }
    }

    private static void watchIdle() {
        if (idle != null) return;
        Thread t = new Thread(() -> {
            try {
                while (true) {
                    Thread.sleep(30_000);
                    synchronized (LOCK) {
                        if (proc == null) { idle = null; return; }
                        if (System.currentTimeMillis() - lastUse > (USERS.get() > 0 ? 600_000 : 120_000)) {
                            stopServer();
                            idle = null;
                            return;
                        }
                    }
                }
            } catch (InterruptedException ignored) {
                idle = null;
            }
        }, "hymt-idle");
        t.setDaemon(true);
        idle = t;
        t.start();
    }

    // ------------------------------------------------------------------ dịch

    @Override
    public String[] translate(List<Item> context, List<String> lines, List<String> spoken, String target, BooleanSupplier stop)
            throws IOException {
        return translate(context, lines, spoken, target, stop, (i, t) -> { });
    }

    /** Mở llama-server trước khi có câu đầu (chạy song song với bộ nghe). */
    @Override public void warm() throws IOException {
        want = key();
        synchronized (LOCK) {
            ensureServer();
            lastUse = System.currentTimeMillis();
        }
    }

    private volatile Names names = Names.NONE;

    @Override public void names(Names n) { names = n; }

    @Override
    public String[] translate(List<Item> context, List<String> lines, List<String> spoken, String target, BooleanSupplier stop,
                              Each each) throws IOException {
        want = key();
        synchronized (LOCK) {
            check(stop);
            ensureServer();
            lastUse = System.currentTimeMillis();
            long t0 = System.currentTimeMillis();
            int n = lines.size();
            String[] out = new String[n];
            for (int pass = 0; pass < 2; pass++) {
                List<Integer> idx = new ArrayList<>();
                for (int i = 0; i < n; i++)
                    if (isChinese(lines.get(i), i < spoken.size() ? spoken.get(i) : "") == (pass == 0)) idx.add(i);
                if (idx.isEmpty()) continue;
                boolean zh = pass == 0;
                String bg = background(context, zh);
                final Names nm = names;
                List<String> some = new ArrayList<>();
                for (int i : idx) some.add(lines.get(i));
                if (idx.size() > 1) {
                    StringBuilder src = new StringBuilder();
                    for (int i : idx) src.append(src.length() == 0 ? "" : "\n" + SEP + "\n").append(oneLine(lines.get(i)));
                    // từng câu báo ra ngay khi mô hình viết xong dấu "|||" sau nó; cuối lô đếm đủ số câu mới là bản chắc
                    String r = run(nm.hyMt(some, zh) + prompt(src.toString(), target, zh, true, bg), 64 + src.length() * 2, 0.7f, stop, (k, row) -> {
                        if (k >= idx.size()) return;
                        String t = one(row);
                        if (!bad(oneLine(lines.get(idx.get(k))), t)) each.done(idx.get(k), t);
                    });
                    String[] rows = r.split(java.util.regex.Pattern.quote(SEP), -1);
                    if (rows.length == idx.size())
                        for (int k = 0; k < rows.length; k++) {
                            out[idx.get(k)] = one(rows[k]);
                            if (!bad(oneLine(lines.get(idx.get(k))), out[idx.get(k)])) each.done(idx.get(k), out[idx.get(k)]);
                        }
                } else if (!bg.isEmpty()) {
                    int i = idx.get(0);
                    String src = oneLine(lines.get(i));
                    out[i] = one(run(nm.hyMt(some, zh) + prompt(src, target, zh, false, bg), 32 + src.length() * 3, 0f, stop, null));
                }
                for (int i : idx) {
                    String src = oneLine(lines.get(i));
                    if (out[i] != null && !bad(src, out[i])) continue;
                    String t;
                    try {
                        t = one(run(nm.hyMt(List.of(src), zh) + prompt(src, target, zh, false, ""), 32 + src.length() * 3, 0f, stop, null));
                    } catch (Net.Stopped e) {
                        // bị ngắt lúc dịch lại vài câu hỏng: các câu tốt của lô vẫn giữ, khỏi dịch lại từ đầu
                        for (int j = 0; j < n; j++) if (out[j] != null && bad(oneLine(lines.get(j)), out[j])) out[j] = null;
                        throw new Net.Stopped(out);
                    }
                    out[i] = bad(src, t) ? "" : t;
                    each.done(i, out[i]);
                }
            }
            double per = (System.currentTimeMillis() - t0) / 1000.0 / Math.max(1, n);
            secPerLine = secPerLine <= 0 ? per : secPerLine * 0.7 + per * 0.3;
            lastUse = System.currentTimeMillis();
            return out;
        }
    }

    private static void check(BooleanSupplier stop) throws IOException {
        if (stop.getAsBoolean()) throw new Net.Stopped();
    }

    /** Nhận từng đoạn giữa hai dấu "|||" ngay khi mô hình viết xong đoạn đó. */
    private interface Row { void done(int k, String text); }

    /**
     * Một lần sinh chữ theo khuôn chat của Hy-MT; temp 0,7 với thông số của Tencent, hoặc 0 = chắc nhất.
     * Đọc theo dòng chảy (stream): báo từng câu qua [row], và [stop] thì ngắt kết nối, llama-server thôi viết ngay.
     */
    private String run(String user, int maxTokens, float temp, BooleanSupplier stop, Row row) throws IOException {
        String prompt = "<｜hy_begin▁of▁sentence｜><｜hy_User｜>" + user + "<｜hy_Assistant｜>";
        try {
            // lời nhắc tự mang token mở đầu: tách token không thêm token đặc biệt, đọc các token đặc biệt trong chữ
            HttpResponse<String> tr = Net.send(HTTP, HttpRequest.newBuilder(URI.create(base() + "/tokenize"))
                    .timeout(Duration.ofSeconds(30)).header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(Json.write(Json.of(
                            "content", prompt, "add_special", false, "parse_special", true)), StandardCharsets.UTF_8))
                    .build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8), stop);
            if (tr.statusCode() != 200) throw new IOException("llama-server /tokenize trả " + tr.statusCode());
            List<Object> toks = Json.list(Json.obj(tr.body()), "tokens");
            Map<String, Object> body = Json.of(
                    "prompt", toks, "n_predict", Math.min(1500, maxTokens),
                    "temperature", temp, "top_k", 20, "top_p", 0.6, "repeat_penalty", 1.05,
                    "seed", (int) (System.nanoTime() & 0x7fffffff), "cache_prompt", false, "stream", true);
            HttpResponse<java.io.InputStream> r = Net.send(HTTP, HttpRequest.newBuilder(URI.create(base() + "/completion"))
                    .timeout(Duration.ofMinutes(5)).header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(Json.write(body), StandardCharsets.UTF_8))
                    .build(), HttpResponse.BodyHandlers.ofInputStream(), stop);
            StringBuilder out = new StringBuilder();
            boolean finished = false;
            int k = 0, from = 0;
            // đóng luồng đọc (cả khi bỏ giữa chừng) là đóng kết nối
            try (java.io.BufferedReader in = new java.io.BufferedReader(new java.io.InputStreamReader(r.body(), StandardCharsets.UTF_8))) {
                if (r.statusCode() != 200) throw new IOException("llama-server /completion trả " + r.statusCode());
                String line;
                while ((line = in.readLine()) != null) {
                    check(stop);
                    if (line.startsWith("error:")) throw new IOException("llama-server: " + line.substring(6).trim());
                    if (!line.startsWith("data:")) continue;
                    String d = line.substring(5).trim();
                    if (d.isEmpty() || d.equals("[DONE]")) continue;
                    Map<String, Object> o = Json.obj(d);
                    out.append(Json.str(o, "content", ""));
                    if (row != null) for (int at; (at = out.indexOf(SEP, from)) >= 0; from = at + SEP.length())
                        row.done(k++, out.substring(from, at));
                    if (Json.bool(o, "stop", false)) { finished = true; break; }
                }
            }
            check(stop);
            if (!finished) throw new IOException("llama-server ngắt giữa chừng");
            return out.toString().trim();
        } catch (InterruptedException e) {
            throw new Net.Stopped();
        }
    }

    private static String background(List<Item> context, boolean zh) {
        if (context == null || context.isEmpty()) return "";
        StringBuilder b = new StringBuilder(zh ? "前面的台词（原文 → 译文）：" : "The lines just before (original → translation):");
        int from = Math.max(0, context.size() - BACKGROUND);
        int n = 0;
        for (int i = from; i < context.size(); i++) {
            Item it = context.get(i);
            if (it.done == null || it.done.isEmpty()) continue;
            b.append('\n').append(oneLine(it.text)).append(" → ").append(oneLine(it.done));
            n++;
        }
        return n == 0 ? "" : b.toString();
    }

    static String prompt(String src, String target, boolean zh, boolean several, String bg) {
        boolean en = "en".equals(target);
        boolean withBg = bg != null && !bg.isEmpty();
        if (zh) {
            String lang = en ? "英语" : "越南语";
            String keep = "\n你必须在译文中保留等量的分隔符，绝对不可遗漏、转义或翻译该符号，并注意分隔符的位置。";
            if (withBg)
                return "【背景信息】\n" + bg + "\n\n请结合背景信息将以下文本" + (several ? "准确" : "") + "翻译为" + lang + "。"
                        + (several ? keep : "注意只需要输出翻译后的结果，不要额外解释。") + "\n\n【待翻译文本】\n" + src;
            return several
                    ? "请将以下文本准确翻译为" + lang + "。" + keep + "\n\n" + src
                    : "将以下文本翻译为" + lang + "，注意只需要输出翻译后的结果，不要额外解释：\n\n" + src;
        }
        String lang = en ? "English" : "Vietnamese";
        String keep = "\nYou must retain the exact same number of delimiters in the translation. Strictly do not omit, "
                + "escape, or translate these symbols, and pay close attention to their placement.";
        if (withBg)
            return "[Background Information]\n" + bg + "\n\nPlease " + (several ? "accurately " : "") + "translate the "
                    + "following text into " + lang + ", taking the provided background information into consideration."
                    + (several ? keep : " Only output the translated result without any additional explanation.")
                    + "\n\n[Source Text]\n" + src;
        return several
                ? "Please accurately translate the following text into " + lang + "." + keep + "\n\n" + src
                : "Translate the following text into " + lang + ". Note that you should only output the translated "
                    + "result without any additional explanation:\n\n" + src;
    }

    static boolean isChinese(String text, String spoken) {
        String sp = spoken == null ? "" : spoken.toLowerCase(java.util.Locale.ROOT);
        if (sp.equals("zh") || sp.equals("yue")) return true;
        if (!sp.isEmpty()) return false;
        boolean han = false;
        for (int i = 0; i < text.length(); i++) {
            Character.UnicodeScript u = Character.UnicodeScript.of(text.charAt(i));
            if (u == Character.UnicodeScript.HIRAGANA || u == Character.UnicodeScript.KATAKANA) return false;
            if (u == Character.UnicodeScript.HAN) han = true;
        }
        return han;
    }

    /** Bản dịch hỏng rõ ràng: rỗng, dài bất thường, còn chữ Hán/kana/Hangul, hoặc chép y câu gốc (câu từ 3 từ). */
    public static boolean bad(String src, String tr) {
        if (tr == null || tr.trim().isEmpty()) return true;
        for (int i = 0; i < tr.length(); i++) {
            Character.UnicodeScript u = Character.UnicodeScript.of(tr.charAt(i));
            if (u == Character.UnicodeScript.HAN || u == Character.UnicodeScript.HIRAGANA
                    || u == Character.UnicodeScript.KATAKANA || u == Character.UnicodeScript.HANGUL) return true;
        }
        // dài bất thường: mô hình dịch luôn cả câu hướng dẫn trong lời nhắc vào phụ đề
        boolean cjk = false;
        for (int i = 0; i < src.length() && !cjk; i++) cjk = Character.isIdeographic(src.charAt(i))
                || Character.UnicodeScript.of(src.charAt(i)) == Character.UnicodeScript.HANGUL
                || Character.UnicodeScript.of(src.charAt(i)) == Character.UnicodeScript.HIRAGANA
                || Character.UnicodeScript.of(src.charAt(i)) == Character.UnicodeScript.KATAKANA;
        if (tr.length() > src.trim().length() * (cjk ? 9 : 3) + 40) return true;
        String a = letters(src), b = letters(tr);
        return !a.isEmpty() && a.equals(b) && src.trim().split("\\s+").length >= 3;
    }

    private static String letters(String s) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) if (Character.isLetterOrDigit(s.charAt(i))) b.append(Character.toLowerCase(s.charAt(i)));
        return b.toString();
    }

    static String oneLine(String s) { return s == null ? "" : s.replace('\n', ' ').replace('\r', ' ').replace(SEP, " ").trim(); }

    /**
     * Một câu dịch trên một dòng. Câu gốc gửi đi không bao giờ có dòng trống, nên bản dịch có dòng trống là mô hình
     * đã dịch cả câu hướng dẫn đứng trước (hay gặp khi câu đầu là "Please…"): chỉ lấy đoạn cuối.
     */
    static String one(String s) {
        String t = s.trim();
        int at = Math.max(t.lastIndexOf("\n\n"), t.lastIndexOf("\n \n"));
        if (at >= 0) t = t.substring(at).trim();
        return clean(t.replace('\n', ' '));
    }

    private static String clean(String s) {
        String t = s.replaceAll("<｜[^｜]*｜>", "").trim();
        if (t.length() > 1 && (t.startsWith("\"") && t.endsWith("\"") || t.startsWith("“") && t.endsWith("”")))
            t = t.substring(1, t.length() - 1).trim();
        return t;
    }

    @Override public void close() { if (using) { using = false; USERS.decrementAndGet(); } }
}
